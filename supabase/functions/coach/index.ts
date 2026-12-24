// 练迹's AI: the coach chat, weekly review, training plan, quick entry and food estimates.
// The answer streams back as plain text. Two request forms:
//   { task, today, images, ... }  the page and the App send only what to do (see "tasks" below); the
//                                 prompt is built here from the user's own data, with lianji-core.js.
//   { input, images, tier, json } the older form, a finished prompt from the page; still forwarded as is.
//
// Provider: DeepSeek when the secret DEEPSEEK_API_KEY is set, otherwise Claude (ANTHROPIC_API_KEY).
// The keys live only here, as Supabase secrets; the page never sees them.
//
// Only signed-in users of this project can call it: the function asks Supabase Auth who the
// bearer token belongs to, so it works whether or not the dashboard's "Verify JWT" is on.
// With the secret COACH_ALLOWED_USERS (user ids, separated by commas or spaces) only those users may;
// anyone else gets 403 owner_only, and the App tells them to use their own key. Unset: every user.
import Anthropic from "npm:@anthropic-ai/sdk";
// The page's shared rules, copied from 网页版/fitness-tracker.html by 网页版/lianji-web/sync_core.py.
import { lianjiCore } from "./lianji-core.js";

const ANTHROPIC_KEY = Deno.env.get("ANTHROPIC_API_KEY");
const DEEPSEEK_KEY = Deno.env.get("DEEPSEEK_API_KEY");
const SUPABASE_URL = Deno.env.get("SUPABASE_URL");

const MAX_INPUT_CHARS = 400_000;
const MAX_IMAGES = 4;
const TRUNCATED = "\n\n（回答太长，被截断了。）";
const DECLINED = "\n\n（这个请求没有得到回答，换个说法试试。）";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const enc = new TextEncoder();

function fail(status: number, error: string, message = error) {
  return new Response(JSON.stringify({ error, message }), {
    status,
    headers: { ...cors, "Content-Type": "application/json" },
  });
}

type ImageIn = { data?: string };
type Turn = { role: "user" | "assistant"; content: string };

function toTurns(input: unknown): Turn[] | null {
  const raw: { role?: unknown; content?: unknown }[] =
    typeof input === "string" ? [{ role: "user", content: input }] : Array.isArray(input) ? input : [];
  const turns = raw
    .filter((t) => (t?.role === "user" || t?.role === "assistant") && typeof t.content === "string" && t.content.trim())
    .map((t) => ({ role: t.role as Turn["role"], content: t.content as string }));
  return turns.length && turns[turns.length - 1].role === "user" ? turns : null;
}

const apikeyOf = (req: Request) => req.headers.get("apikey") ?? Deno.env.get("SUPABASE_ANON_KEY") ?? "";

// The caller's user id, "" when Auth gave none, or null when they are not signed in.
async function signedInUser(req: Request): Promise<string | null> {
  const auth = req.headers.get("authorization") ?? "";
  const apikey = apikeyOf(req);
  if (!SUPABASE_URL || !auth.startsWith("Bearer ") || !apikey) return null;
  try {
    const r = await fetch(`${SUPABASE_URL}/auth/v1/user`, { headers: { Authorization: auth, apikey } });
    if (!r.ok) return null;
    const user = await r.json().catch(() => null);
    return typeof user?.id === "string" ? user.id : "";
  } catch {
    return null;
  }
}

// COACH_ALLOWED_USERS as a set, or null when it is unset or empty (everyone signed in may ask).
// Read on every request, so changing the secret needs nothing else.
function allowedUsers(): Set<string> | null {
  const ids = (Deno.env.get("COACH_ALLOWED_USERS") ?? "").split(/[\s,]+/).filter(Boolean);
  return ids.length ? new Set(ids) : null;
}

// A plain-text response fed by `produce`; `cancel` runs when the page stops reading.
function streamText(produce: (emit: (t: string) => void) => Promise<void>, cancel: () => void): Response {
  const out = new ReadableStream<Uint8Array>({
    async start(ctrl) {
      try {
        await produce((t) => {
          if (t) ctrl.enqueue(enc.encode(t));
        });
        ctrl.close();
      } catch (err) {
        try {
          ctrl.error(err);
        } catch { /* already cancelled */ }
      }
    },
    cancel,
  });
  return new Response(out, {
    headers: { ...cors, "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-cache" },
  });
}

// ---------- DeepSeek (OpenAI-compatible chat completions) ----------

const DEEPSEEK_URL = "https://api.deepseek.com/chat/completions";

// The page's 快速 / 标准 / 深入 choice. Only deepseek-flash can read photos.
function deepseekPlan(tier: string, hasImages: boolean): { model: string; effort: "none" | "low" | "high" } {
  if (tier === "quick") return { model: "deepseek-flash", effort: "none" };
  if (tier === "complex") return { model: hasImages ? "deepseek-flash" : "deepseek-v4-pro", effort: "high" };
  return { model: "deepseek-flash", effort: "low" };
}

async function viaDeepSeek(turns: Turn[], images: ImageIn[], tier: string): Promise<Response> {
  const plan = deepseekPlan(tier, images.length > 0);
  const thinking = plan.effort !== "none";
  const messages: { role: string; content: unknown }[] = turns.map((t) => ({ role: t.role, content: t.content }));
  if (images.length) {
    // Images go with the last user turn, before its text.
    messages[messages.length - 1].content = [
      ...images.map((img) => ({ type: "image_url", image_url: { url: `data:image/jpeg;base64,${img.data}` } })),
      { type: "text", text: turns[turns.length - 1].content },
    ];
  }

  const abort = new AbortController();
  let res: Response;
  try {
    res = await fetch(DEEPSEEK_URL, {
      method: "POST",
      signal: abort.signal,
      headers: { Authorization: `Bearer ${DEEPSEEK_KEY}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: plan.model,
        messages,
        stream: true,
        max_tokens: thinking ? 64000 : 16000,
        thinking: { type: thinking ? "enabled" : "disabled" },
        ...(thinking ? { reasoning_effort: plan.effort } : {}),
      }),
    });
  } catch (err) {
    return fail(502, "network", String(err));
  }
  if (!res.ok) {
    const msg = await res.text().catch(() => "");
    if (res.status === 401) return fail(500, "not_declared", "the DeepSeek API key was rejected");
    if (res.status === 402) return fail(402, "no_balance", msg);
    if (res.status === 429) return fail(429, "rate_limited", msg);
    if (res.status === 400 || res.status === 422) return fail(400, "bad_request", msg);
    return fail(502, "upstream_error", msg);
  }

  const reader = res.body!.pipeThrough(new TextDecoderStream()).getReader();
  return streamText(async (emit) => {
    let buf = "";
    let finish = "";
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      buf += value;
      for (let i = buf.indexOf("\n"); i >= 0; i = buf.indexOf("\n")) {
        const line = buf.slice(0, i).trim();
        buf = buf.slice(i + 1);
        // Skips blank lines, ": keep-alive" comments and the closing "data: [DONE]".
        if (!line.startsWith("data:")) continue;
        const data = line.slice(5).trim();
        if (data === "[DONE]") continue;
        let chunk;
        try {
          chunk = JSON.parse(data);
        } catch {
          continue;
        }
        if (chunk.error) throw new Error(chunk.error.message ?? "DeepSeek stream error");
        const choice = chunk.choices?.[0];
        // delta.reasoning_content is the model's thinking; only the answer is shown.
        if (choice?.delta?.content) emit(choice.delta.content);
        if (choice?.finish_reason) finish = choice.finish_reason;
      }
    }
    if (finish === "length") emit(TRUNCATED);
    else if (finish === "content_filter") emit(DECLINED);
    else if (finish === "insufficient_system_resource") emit("\n\n（DeepSeek 服务繁忙，回答没写完，稍后再试。）");
  }, () => abort.abort());
}

// ---------- Claude ----------

const CLAUDE_MODEL = "claude-opus-5-5";
// The page's 快速 / 标准 / 深入 choice: the same model, thinking less or more.
const CLAUDE_EFFORT: Record<string, "low" | "medium" | "high"> = { quick: "low", default: "medium", complex: "high" };

async function viaClaude(turns: Turn[], images: ImageIn[], tier: string, json: boolean): Promise<Response> {
  const client = new Anthropic({ apiKey: ANTHROPIC_KEY });
  const messages: Anthropic.Beta.BetaMessageParam[] = turns.map((t) => ({ role: t.role, content: t.content }));
  if (images.length) {
    // Images go with the last user turn, before its text.
    messages[messages.length - 1].content = [
      ...images.map((img) => ({
        type: "image" as const,
        source: { type: "base64" as const, media_type: "image/jpeg" as const, data: String(img.data) },
      })),
      { type: "text" as const, text: turns[turns.length - 1].content },
    ];
  }

  const stream = client.beta.messages.stream({
    model: CLAUDE_MODEL,
    max_tokens: json ? 16000 : 32000,
    output_config: { effort: CLAUDE_EFFORT[tier] ?? "medium" },
    // If a safety classifier declines, the API retries on a suitable model within the same call.
    betas: ["server-side-fallback-2026-07-01"],
    fallbacks: "default",
    messages,
  });

  // Wait for the first event so an API error can still become a proper HTTP status.
  const events = stream[Symbol.asyncIterator]();
  let first: IteratorResult<Anthropic.Beta.BetaRawMessageStreamEvent>;
  try {
    first = await events.next();
  } catch (err) {
    if (err instanceof Anthropic.RateLimitError) return fail(429, "rate_limited");
    if (err instanceof Anthropic.AuthenticationError) return fail(500, "not_declared", "the Claude API key was rejected");
    if (err instanceof Anthropic.BadRequestError) {
      return /credit balance/i.test(err.message) ? fail(402, "no_balance", err.message) : fail(400, "bad_request", err.message);
    }
    if (err instanceof Anthropic.APIError) return fail(502, "upstream_error", err.message);
    return fail(502, "network", String(err));
  }

  const text = (ev: Anthropic.Beta.BetaRawMessageStreamEvent) =>
    ev.type === "content_block_delta" && ev.delta.type === "text_delta" ? ev.delta.text : "";

  return streamText(async (emit) => {
    if (!first.done) {
      emit(text(first.value));
      for (let r = await events.next(); !r.done; r = await events.next()) emit(text(r.value));
    }
    const final = await stream.finalMessage();
    if (final.stop_reason === "refusal") emit(DECLINED);
    else if (final.stop_reason === "max_tokens") emit(TRUNCATED);
  }, () => stream.abort());
}

// ---------- tasks: the prompt is built here, from the user's own data ----------
//
//   chat    { history: [{role, content}, ...] ending with the question, tier }
//   review  {}                        the weekly review
//   plan    {}                        7 days of training for the App, as JSON
//   food    { text } and/or a photo   food items with kcal and macros, as JSON
//   parse   { text } and/or a photo   a workout or body measurement to log, as JSON
// Every task also sends today (the user's YYYY-MM-DD; this server runs in UTC). With dryRun: true the
// function returns the prompt it built as JSON instead of asking the AI (see cloud.js checkTask).

class DataError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

type Row = Record<string, unknown>;

// Reads with the caller's own token, so the database's row rules return only their rows. The queries,
// filters and paging are the web page's (cloud.js loadAll), so rows come back in the same order.
async function readRows(req: Request, table: string, query: string, paged = true): Promise<Row[]> {
  const headers = { Authorization: req.headers.get("authorization") ?? "", apikey: apikeyOf(req), Accept: "application/json" };
  const out: Row[] = [];
  for (let from = 0; ; from += 1000) {
    const page = paged ? `&offset=${from}&limit=1000` : "";
    const r = await fetch(`${SUPABASE_URL}/rest/v1/${table}?select=*${query}${page}`, { headers });
    if (!r.ok) throw new DataError(r.status, `${table}: ${await r.text().catch(() => "")}`);
    const rows: Row[] = await r.json();
    out.push(...rows);
    if (!paged || rows.length < 1000) return out;
  }
}

async function loadRows(req: Request) {
  const live = "&deleted=eq.false";
  const [exercises, plans, sessions, sets, meals, body, profiles, notes] = await Promise.all([
    readRows(req, "exercises", ""),
    readRows(req, "plans", live),
    readRows(req, "sessions", live),
    readRows(req, "sets", live),
    readRows(req, "meal_items", live),
    readRows(req, "body_logs", live),
    readRows(req, "profiles", "&limit=1", false),
    readRows(req, "coach_notes", live + "&order=created_at.desc&limit=1", false),
  ]);
  const byId = (rows: Row[]) => new Map(rows.map((r) => [r.id, r]));
  return {
    exercises: byId(exercises), plans: byId(plans), sessions: byId(sessions), sets: byId(sets), meals: byId(meals),
    body: new Map(body.map((r) => [r.date, r])), profile: profiles[0] ?? null, advice: notes[0] ?? null,
  };
}

// The user's own date. Any time zone is within a day of UTC; anything else falls back to UTC's date.
function userToday(v: unknown): string {
  const utc = new Date().toISOString().slice(0, 10);
  if (typeof v !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(v)) return utc;
  return Math.abs(Date.parse(v) - Date.parse(utc)) <= 86_400_000 ? v : utc;
}

type TaskBody = { task: string; text?: unknown; history?: unknown; tier?: unknown; today?: unknown };
type Built = { input: unknown; json: boolean; tier?: string };

async function buildTask(req: Request, body: TaskBody, hasImg: boolean): Promise<Built | null> {
  const data: Row = { workouts: [], body: [], meals: [], profile: {}, advice: null };
  const today = userToday(body.today);
  // deno-lint-ignore no-explicit-any
  const core: any = lianjiCore({
    workouts: () => data.workouts, body: () => data.body, meals: () => data.meals,
    profile: () => data.profile, advice: () => data.advice, today: () => today,
  });
  const spec = Object.hasOwn(core.AI_TASKS, body.task) ? core.AI_TASKS[body.task] : null;
  if (!spec) return null;
  if (spec.data) {
    const docs = core.rowsToDocs(await loadRows(req));
    // The page keeps the two settings documents without their ids.
    const setting = (id: string) => {
      const d = docs.settings.find((x: Row) => x.id === id);
      if (!d) return null;
      const { id: _id, ...rest } = d;
      return rest;
    };
    Object.assign(data, { workouts: docs.workouts, body: docs.body, meals: docs.meals, profile: setting("profile") ?? {}, advice: setting("advice") });
  }
  return core.taskInput(body.task, { text: body.text, history: body.history, tier: body.tier, hasImg });
}

// ---------- entry ----------

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail(405, "method_not_allowed");
  const user = await signedInUser(req);
  if (user === null) return fail(401, "session_expired");
  const allowed = allowedUsers();
  if (allowed && !allowed.has(user)) return fail(403, "owner_only", "the server AI is only for its owner; use your own key in the App");
  if (!DEEPSEEK_KEY && !ANTHROPIC_KEY) return fail(500, "not_declared", "set DEEPSEEK_API_KEY or ANTHROPIC_API_KEY");

  let body: { input?: unknown; images?: ImageIn[]; tier?: string; json?: boolean; task?: unknown; dryRun?: boolean };
  try {
    body = await req.json();
  } catch {
    return fail(400, "bad_request");
  }
  const images = (Array.isArray(body.images) ? body.images : []).filter((i) => typeof i?.data === "string");
  if (images.length > MAX_IMAGES || images.some((i) => i.data!.length > 7_000_000)) return fail(413, "image_rejected");

  let input: unknown = body.input, tier = body.tier ?? "default", json = !!body.json;
  if (typeof body.task === "string") {
    const t = body as TaskBody;
    if (JSON.stringify([t.text ?? "", t.history ?? []]).length > MAX_INPUT_CHARS) return fail(413, "prompt_too_large");
    let built: Built | null;
    try {
      built = await buildTask(req, t, images.length > 0);
    } catch (err) {
      if (err instanceof DataError && err.status === 401) return fail(401, "session_expired");
      return fail(502, "data_unavailable", String(err));
    }
    if (!built) return fail(400, "bad_request", "unknown task");
    if (body.dryRun) {
      return new Response(JSON.stringify(built), { headers: { ...cors, "Content-Type": "application/json" } });
    }
    ({ input, json } = built);
    tier = built.tier ?? "default";
  }
  if (JSON.stringify(input ?? "").length > MAX_INPUT_CHARS) return fail(413, "prompt_too_large");
  const turns = toTurns(input);
  if (!turns) return fail(400, "bad_request", "input must end with a user turn");

  return DEEPSEEK_KEY ? viaDeepSeek(turns, images, tier) : viaClaude(turns, images, tier, json);
});
