// Tests the coach function under Node 22 or later (it strips the TypeScript types itself), with Deno, the
// database, DeepSeek and the Anthropic SDK stubbed. Nothing leaves this computer.
//     node supabase/functions/coach/test.mjs
//
// Checks that
//   - each task's prompt is exactly the one the web page builds from the same cloud rows: the page side
//     runs in Europe/Rome (the user's zone), the function in UTC (as on Supabase);
//   - the older { input } form is still forwarded as before;
//   - tiers pick the right DeepSeek model, and errors become the codes the page knows.
// The data are the fictional fixtures in app/src/test/resources/golden/expected.json (made by
// 网页版/core-tests), turned into the rows the App syncs.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const CORE_URL = pathToFileURL(path.join(HERE, 'lianji-core.js')).href;
const GOLDEN = path.join(HERE, '..', '..', '..', 'app', 'src', 'test', 'resources', 'golden', 'expected.json');
const { lianjiCore } = await import(CORE_URL);

// ---------------------------------------------------------------- the function, with its imports swapped
const code = fs.readFileSync(path.join(HERE, 'index.ts'), 'utf8')
  .replace(/^import Anthropic from "npm:@anthropic-ai\/sdk";$/m, 'const Anthropic = globalThis.__Anthropic;')
  .replace(/^import \{ lianjiCore \} from "\.\/lianji-core\.js";$/m, `import { lianjiCore } from ${JSON.stringify(CORE_URL)};`);
if (code.includes('npm:') || code.includes('"./lianji-core.js"')) throw new Error('could not swap the imports in index.ts');
const tmp = path.join(os.tmpdir(), `coach-under-test-${process.pid}.ts`);
fs.writeFileSync(tmp, code);

const env = { SUPABASE_URL: 'https://proj.supabase.co', DEEPSEEK_API_KEY: 'ds-test' };
let handler;
globalThis.Deno = { env: { get: (k) => env[k] }, serve: (h) => { handler = h; } };
globalThis.__Anthropic = class { constructor() { throw new Error('the Claude path should not run'); } };

// ---------------------------------------------------------------- stubbed network
let db = {};          // table -> rows
let dbStatus = 200;   // what the database answers
let scenario = {};    // DeepSeek: { status, chunks } in, { sent, auth } out
let reads = [];       // database URLs the function asked for

function dbAnswer(url, opts) {
  reads.push(url);
  if (dbStatus !== 200) return new Response('{"message":"x"}', { status: dbStatus });
  if (opts.headers.Authorization !== 'Bearer good' || !opts.headers.apikey) return new Response('[]', { status: 401 });
  const u = new URL(url), table = u.pathname.split('/').pop(), q = u.searchParams;
  let rows = (db[table] || []).slice();
  if (q.get('select') !== '*') throw new Error('unexpected select ' + url);
  if (q.get('deleted') === 'eq.false') rows = rows.filter((r) => r.deleted === false);
  if (q.get('order') === 'created_at.desc') rows.sort((a, b) => (a.created_at < b.created_at ? 1 : -1));
  const from = +(q.get('offset') || 0), n = q.has('limit') ? +q.get('limit') : rows.length;
  return new Response(JSON.stringify(rows.slice(from, from + n)), { status: 200, headers: { 'Content-Type': 'application/json' } });
}

globalThis.fetch = async (url, opts = {}) => {
  if (url.endsWith('/auth/v1/user')) {
    const good = opts.headers.Authorization === 'Bearer good';
    return new Response(good ? JSON.stringify({ id: 'u-1', aud: 'authenticated' }) : '{"message":"bad jwt"}', { status: good ? 200 : 401 });
  }
  if (url.startsWith('https://proj.supabase.co/rest/v1/')) return dbAnswer(url, opts);
  if (url === 'https://api.deepseek.com/chat/completions') {
    scenario.sent = JSON.parse(opts.body);
    scenario.auth = opts.headers.Authorization;
    if (scenario.status && scenario.status !== 200) return new Response('{"error":{"message":"x"}}', { status: scenario.status });
    const chunks = scenario.chunks || streamOK();
    return new Response(new ReadableStream({
      start(c) { for (const ch of chunks) c.enqueue(new TextEncoder().encode(ch)); c.close(); },
    }), { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
  }
  throw new Error('unexpected fetch ' + url);
};

// The fixtures' "today" is 2026-11-27, and the function accepts the page's date only within a day of
// its own clock, so the clock is fixed at noon UTC that day.
const RealDate = Date, NOON = RealDate.parse('2026-11-27T12:00:00Z');
globalThis.Date = class extends RealDate {
  constructor(...a) { super(...(a.length ? a : [NOON])); }
  static now() { return NOON; }
};

process.env.TZ = 'UTC';
await import(pathToFileURL(tmp).href);
fs.unlinkSync(tmp);

const sse = (o) => 'data: ' + JSON.stringify(o) + '\n\n';
const delta = (d, finish = null) => sse({ choices: [{ index: 0, delta: d, finish_reason: finish }] });
function streamOK(finish = 'stop') {
  const all = ': keep-alive\n\n' + delta({ reasoning_content: '先想想…' }) + delta({ content: '卧推' })
    + ': keep-alive\n\n' + delta({ content: '110×3，' }) + delta({ content: '很好。' }, finish) + 'data: [DONE]\n\n';
  // Split at awkward places, including inside a multibyte character's line.
  return [all.slice(0, 7), all.slice(7, 60), all.slice(60, 61), all.slice(61, 150), all.slice(150)];
}

async function call(body, auth = 'Bearer good') {
  const req = new Request('https://proj.supabase.co/functions/v1/coach', {
    method: 'POST', headers: { Authorization: auth, apikey: 'sb_publishable_x', 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  const res = await handler(req);
  return { status: res.status, text: await res.text() };
}

const results = [];
const check = (name, ok, extra = '') => results.push(`${ok ? 'PASS' : 'FAIL'}  ${name}${extra && !ok ? '\n      ' + extra : ''}`);

// ---------------------------------------------------------------- fixtures -> the rows the App syncs
const lib = lianjiCore({ workouts: () => [], body: () => [], meals: () => [], profile: () => ({}) });
const UID = 'u-1';

function toRows(fx, { advice = null, oldMeals = 0 } = {}) {
  const exercises = new Map(), sessions = [], sets = [];
  const ex = (type, name) => {
    const k = type + '|' + name;
    if (!exercises.has(k)) {
      // An old short name (卧推) gets no library id here, so it reads back as itself; with one it would
      // read back as the library's name (杠铃卧推), as it does in the cloud.
      let libId = (type === 'CARDIO' ? lib.LJ2FIT_CARDIO : lib.LJ2FIT)[name] ?? null;
      if (type !== 'CARDIO' && libId && lib.FIT2LJ[libId] !== name) libId = null;
      exercises.set(k, { id: 'e-' + exercises.size, user_id: UID, name, type, library_id: libId, cardio_fixed_dimension: null,
        fixed_value: null, deleted: false, client_modified_at: 1 });
    }
    return exercises.get(k);
  };
  fx.workouts.forEach((w, wi) => {
    // Every third session has all its sets at one time, like the rows moved over from the old page.
    const tie = wi % 3 === 0, base = w.createdAt ?? 1_700_000_000_000 + wi;
    sessions.push({ id: w.id, user_id: UID, date: w.date, status: 'COMPLETED', started_at: new Date(base).toISOString(),
      completed_at: null, title: w.title || null, notes: w.notes || null, duration_min: w.duration ?? null, rpe: w.rpe ?? null,
      source: w.src === 'fit' ? 'fit' : null, plan_id: null, deleted: false, client_modified_at: base });
    let n = 0;
    const set = (exRow, i, o) => sets.push({ id: `s-${w.id}-${n++}`, user_id: UID, session_id: w.id, exercise_id: exRow.id, set_number: i + 1,
      status: 'DONE', weight_kg: null, reps: null, rpe: null, distance_m: null, duration_sec: null, speed_kmh: null, incline_pct: null,
      avg_hr: null, kcal: null, deleted: false, client_modified_at: tie ? base : base + 1000 * n, ...o });
    (w.exercises || []).forEach((e) => {
      const er = ex('WEIGHT', e.name);
      e.sets.forEach((s, i) => set(er, i, { weight_kg: s.w, reps: s.r, rpe: s.rpe ?? null }));
    });
    (w.cardio || []).forEach((c, i) => set(ex('CARDIO', c.type), i, {
      duration_sec: c.min != null ? Math.round(c.min * 60) : null, distance_m: c.km != null ? Math.round(c.km * 1000) : null,
      speed_kmh: c.speed ?? null, incline_pct: c.incline ?? null, avg_hr: c.hr ?? null, kcal: c.kcal ?? null,
    }));
  });
  // A deleted session and a set still being logged: neither may reach the prompt.
  if (sessions.length) {
    sessions.push({ ...sessions[0], id: 'gone', deleted: true });
    sets.push({ ...sets[0], id: 'pending', status: 'PENDING', weight_kg: 999 });
  }
  const meal_items = fx.meals.flatMap((d) => d.items.map((it) => ({ id: it.id, user_id: UID, date: d.date, meal: it.meal, name: it.name,
    unit: it.unit || null, qty: it.qty, kcal: it.kcal, protein_g: it.p, carbs_g: it.c, fat_g: it.f, src: it.src || null,
    deleted: false, client_modified_at: it.t })));
  // Old meals, enough for the reads to need several pages.
  for (let i = 0; i < oldMeals; i++) {
    meal_items.push({ id: 'old-' + i, user_id: UID, date: '2020-01-' + String(1 + (i % 28)).padStart(2, '0'), meal: '午餐', name: '米饭',
      unit: '1 碗', qty: 1, kcal: 174, protein_g: 3.9, carbs_g: 38.9, fat_g: 0.5, src: 'manual', deleted: false, client_modified_at: i });
  }
  const body_logs = fx.body.map((b) => ({ user_id: UID, date: b.date, weight_kg: b.weight ?? null, body_fat_pct: b.bodyFat ?? null,
    waist_cm: b.waist ?? null, steps: b.steps ?? null, notes: b.notes || null, deleted: false, client_modified_at: 1 }));
  const p = fx.profile;
  const profiles = Object.keys(p).length ? [{ user_id: UID, sex: p.sex || null, age: p.age ?? null, height_cm: p.height ?? null,
    goal: p.goal || null, level: p.level || null, days_per_week: p.days ?? null, activity: p.activity || null,
    equipment: p.equipment || null, injuries: p.injuries || null, notes: p.notes || null, deleted: false, client_modified_at: 1 }] : [];
  const coach_notes = advice ? [
    { id: 'n-old', user_id: UID, text: '更早的点评', created_at: '2026-11-01T08:00:00.000Z', deleted: false, client_modified_at: 1 },
    { id: 'n-new', user_id: UID, text: advice, created_at: '2026-11-24T08:00:00.000Z', deleted: false, client_modified_at: 2 },
    { id: 'n-del', user_id: UID, text: '删掉的点评', created_at: '2026-11-26T08:00:00.000Z', deleted: true, client_modified_at: 3 },
  ] : [];
  return { exercises: [...exercises.values()], plans: [], sessions, sets, meal_items, body_logs, profiles, coach_notes };
}

/** What the web page holds after it reads these rows: cloud.js loadAll, rowsToDocs, then the page's db listeners. */
function pageCore(rows, today) {
  const live = (t) => rows[t].filter((r) => r.deleted === false);
  const byId = (list) => new Map(list.map((r) => [r.id, r]));
  const notes = live('coach_notes').sort((a, b) => (a.created_at < b.created_at ? 1 : -1));
  const raw = { exercises: byId(rows.exercises), plans: byId(live('plans')), sessions: byId(live('sessions')), sets: byId(live('sets')),
    meals: byId(live('meal_items')), body: new Map(live('body_logs').map((r) => [r.date, r])), profile: rows.profiles[0] || null,
    advice: notes[0] || null };
  const S = {};
  const core = lianjiCore({ workouts: () => S.workouts, body: () => S.body, meals: () => S.meals, profile: () => S.profile,
    advice: () => S.advice, today: () => today });
  const docs = core.rowsToDocs(raw);
  const plain = (list) => list.map(({ id, ...rest }) => ({ ...rest, id }));
  const setting = (id) => { const d = docs.settings.find((x) => x.id === id); if (!d) return null; const { id: _, ...rest } = d; return rest; };
  Object.assign(S, { workouts: plain(docs.workouts), body: plain(docs.body), meals: plain(docs.meals), profile: setting('profile') || {}, advice: setting('advice') });
  return core;
}

/** The DeepSeek messages the old function would have sent for this prompt. */
function messagesFor(input, images = []) {
  const turns = typeof input === 'string' ? [{ role: 'user', content: input }] : input;
  const msgs = turns.map((t) => ({ role: t.role, content: t.content }));
  if (images.length) {
    msgs[msgs.length - 1].content = [...images.map((im) => ({ type: 'image_url', image_url: { url: `data:image/jpeg;base64,${im.data}` } })),
      { type: 'text', text: turns[turns.length - 1].content }];
  }
  return msgs;
}

function firstDiff(a, b) {
  let i = 0;
  while (i < a.length && a[i] === b[i]) i++;
  return `at ${i}: function ${JSON.stringify(a.slice(i, i + 60))} / page ${JSON.stringify(b.slice(i, i + 60))}`;
}

// ---------------------------------------------------------------- 1. every task, every fixture: same prompt as the page
const golden = JSON.parse(fs.readFileSync(GOLDEN, 'utf8'));
const IMG = [{ data: 'QUJD' }];
const history = [
  { role: 'user', content: '卧推卡在 110 了怎么办' }, { role: 'assistant', content: '先看看你最近的组数。' },
  { role: 'user', content: '每周练两次胸' },
];
const TASKS = [
  ['chat', { history, tier: 'default' }, []],
  ['chat', { history: [{ role: 'assistant', content: '你好' }, ...history], tier: 'complex' }, []],
  ['review', {}, []],
  ['plan', {}, []],
  ['food', { text: '一碗牛肉面，加一个卤蛋' }, []],
  ['food', { text: '' }, IMG],
  ['parse', { text: '深蹲 100kg 5x5，体重 80.2' }, []],
  ['parse', { text: '' }, IMG],
];

for (const g of golden.fixtures) {
  const fx = g.input;
  db = toRows(fx, { advice: fx.name === 'cutting' ? '上周训练量偏高，减一点腿。' : null, oldMeals: fx.name === 'bulking' ? 2300 : 0 });
  process.env.TZ = 'Europe/Rome';
  const page = pageCore(db, fx.today);
  const want = TASKS.map(([task, p, images]) => page.taskInput(task, { ...p, hasImg: images.length > 0 }));
  // The page's documents from rows must give the same prompts as the fixture's own documents.
  const direct = lianjiCore({ workouts: () => fx.workouts, body: () => fx.body, meals: () => fx.meals, profile: () => fx.profile,
    advice: () => (fx.name === 'cutting' ? { text: '上周训练量偏高，减一点腿。' } : null), today: () => fx.today });
  const odd = TASKS.findIndex(([task, p, images], i) => JSON.stringify(direct.taskInput(task, { ...p, hasImg: images.length > 0 })) !== JSON.stringify(want[i]));
  check(`${fx.name}: rows read back give the fixture's prompts`, odd < 0, odd < 0 ? '' : TASKS[odd][0] + ' ' + firstDiff(
    JSON.stringify(want[odd]), JSON.stringify(direct.taskInput(TASKS[odd][0], { ...TASKS[odd][1], hasImg: TASKS[odd][2].length > 0 }))));

  process.env.TZ = 'UTC';
  for (let i = 0; i < TASKS.length; i++) {
    const [task, p, images] = TASKS[i];
    const label = `${fx.name}: ${task}${images.length ? ' + photo' : ''}${p.tier && p.tier !== 'default' ? ' ' + p.tier : ''}`;
    scenario = {};
    reads = [];
    const r = await call({ task, ...p, today: fx.today, images });
    const a = JSON.stringify(scenario.sent && scenario.sent.messages), b = JSON.stringify(messagesFor(want[i].input, images));
    check(`${label}: same prompt as the page`, r.status === 200 && a === b, r.status !== 200 ? r.status + ' ' + r.text : firstDiff(a || '', b));
    const usesData = task === 'chat' || task === 'review' || task === 'plan';
    check(`${label}: ${usesData ? 'reads the data' : 'reads no data'}`, usesData ? reads.length >= 8 : reads.length === 0, reads.join(' '));
  }
  if (fx.name === 'bulking') {
    scenario = {};
    reads = [];
    await call({ task: 'review', today: fx.today });
    const pages = reads.filter((u) => u.includes('/meal_items?'));
    check('reads past 1000 rows in pages, like the page', pages.length === 3 && pages[2].endsWith('&offset=2000&limit=1000'), pages.join(' '));
    check('same queries as the page', reads.some((u) => u.endsWith('/rest/v1/exercises?select=*&offset=0&limit=1000'))
      && reads.some((u) => u.endsWith('/rest/v1/sets?select=*&deleted=eq.false&offset=0&limit=1000'))
      && reads.some((u) => u.endsWith('/rest/v1/profiles?select=*&limit=1'))
      && reads.some((u) => u.endsWith('/rest/v1/coach_notes?select=*&deleted=eq.false&order=created_at.desc&limit=1')), reads.join('\n'));
  }
}

// ---------------------------------------------------------------- 2. task details
db = toRows(golden.fixtures.find((g) => g.input.name === 'cutting').input, { advice: '上周训练量偏高，减一点腿。' });
const cutToday = golden.fixtures.find((g) => g.input.name === 'cutting').input.today;

scenario = {};
let r = await call({ task: 'plan', today: cutToday });
check('plan includes the latest review, not a deleted one', scenario.sent.messages[0].content.includes('【最近一次 AI 周点评】\n上周训练量偏高，减一点腿。')
  && !scenario.sent.messages[0].content.includes('删掉的点评'));

scenario = {};
await call({ task: 'chat', history, tier: 'quick', today: cutToday });
check('chat: rules and context first, then the turns', scenario.sent.messages.map((m) => m.role).join() === 'user,user,assistant,user'
  && scenario.sent.messages[0].content.endsWith('以上是我的资料和记录，下面是我的问题。') && scenario.sent.messages[3].content === '每周练两次胸');
check('chat quick -> flash, thinking off', scenario.sent.model === 'deepseek-flash' && scenario.sent.thinking.type === 'disabled');
scenario = {};
await call({ task: 'chat', history, tier: 'complex', today: cutToday });
check('chat complex -> v4-pro high', scenario.sent.model === 'deepseek-v4-pro' && scenario.sent.reasoning_effort === 'high');
scenario = {};
await call({ task: 'chat', history, tier: 'nonsense', today: cutToday });
check('chat unknown tier -> standard', scenario.sent.model === 'deepseek-flash' && scenario.sent.reasoning_effort === 'low');

scenario = {};
await call({ task: 'parse', text: '卧推 100x5', today: cutToday });
check('parse text -> quick', scenario.sent.thinking.type === 'disabled');
scenario = {};
await call({ task: 'parse', text: '', images: IMG, today: cutToday });
check('parse photo -> standard, image before text', scenario.sent.reasoning_effort === 'low'
  && scenario.sent.messages[0].content[0].type === 'image_url' && scenario.sent.messages[0].content[1].text.includes('（只有图片）'));
scenario = {};
await call({ task: 'food', text: '一碗面', today: cutToday });
check('food -> standard', scenario.sent.reasoning_effort === 'low' && scenario.sent.messages[0].content.includes('今天是 2026-11-27（周五）'));

scenario = {};
r = await call({ task: 'food', text: '一碗面', today: '2026-11-25' });
check('a date more than a day from UTC falls back to UTC', !scenario.sent.messages[0].content.includes('2026-11-25'));
scenario = {};
r = await call({ task: 'food', text: '一碗面', today: 'yesterday' });
check('a malformed date falls back to UTC', r.status === 200 && !scenario.sent.messages[0].content.includes('yesterday'));

scenario = {};
r = await call({ task: 'review', today: cutToday, dryRun: true });
const dry = JSON.parse(r.text);
check('dry run returns the prompt, asks no AI', r.status === 200 && !scenario.sent && typeof dry.input === 'string'
  && dry.input.includes('【用户资料】') && dry.json === false);

r = await call({ task: 'nope', today: cutToday });
check('unknown task -> 400', r.status === 400 && r.text.includes('unknown task'));
r = await call({ task: 'chat', history: [{ role: 'user', content: 'x'.repeat(400_001) }], today: cutToday });
check('huge chat -> 413', r.status === 413 && r.text.includes('prompt_too_large'));
dbStatus = 401;
r = await call({ task: 'review', today: cutToday });
check('database says 401 -> session_expired', r.status === 401 && r.text.includes('session_expired'));
dbStatus = 500;
r = await call({ task: 'review', today: cutToday });
check('database fails -> 502 data_unavailable', r.status === 502 && r.text.includes('data_unavailable'));
dbStatus = 200;
r = await call({ task: 'review', today: cutToday }, 'Bearer sb_publishable_x');
check('task without sign-in -> 401, no data read', r.status === 401 && r.text.includes('session_expired'));

// Only the users in COACH_ALLOWED_USERS, when it is set (the signed-in user here is u-1).
env.COACH_ALLOWED_USERS = 'u-9, u-1';
scenario = {};
r = await call({ task: 'food', text: '一碗面', today: cutToday });
check('allow-list: a listed user is answered', r.status === 200 && !!scenario.sent);
env.COACH_ALLOWED_USERS = 'u-2';
scenario = {};
reads = [];
r = await call({ task: 'review', today: cutToday });
check('allow-list: anyone else -> 403 owner_only, no data read, no AI asked',
  r.status === 403 && JSON.parse(r.text).error === 'owner_only' && reads.length === 0 && !scenario.sent);
r = await call({ input: 'hi' });
check('allow-list: the older form too', r.status === 403 && r.text.includes('owner_only'));
r = await call({ task: 'review', today: cutToday }, 'Bearer sb_publishable_x');
check('allow-list: signed out is still 401 session_expired', r.status === 401 && r.text.includes('session_expired'));
env.COACH_ALLOWED_USERS = ' , ';
scenario = {};
r = await call({ task: 'food', text: '一碗面', today: cutToday });
check('allow-list: empty means everyone', r.status === 200 && !!scenario.sent);
delete env.COACH_ALLOWED_USERS;

// ---------------------------------------------------------------- 3. the older { input } form, unchanged
r = await call({ input: 'hi' }, 'Bearer sb_publishable_x');
check('unauthenticated -> 401 session_expired', r.status === 401 && r.text.includes('session_expired'));

scenario = { chunks: streamOK() };
reads = [];
r = await call({ input: [{ role: 'user', content: '看看我的卧推' }, { role: 'assistant', content: '好' }, { role: 'user', content: '继续' }], tier: 'default' });
check('old form: default -> flash + low thinking', scenario.sent.model === 'deepseek-flash' && scenario.sent.reasoning_effort === 'low'
  && scenario.sent.thinking.type === 'enabled' && scenario.sent.stream === true && scenario.sent.max_tokens === 64000);
check('old form: streams the answer only', r.status === 200 && r.text === '卧推110×3，很好。', JSON.stringify(r.text));
check('old form: turns kept in order, no data read', scenario.sent.messages.map((m) => m.role).join(',') === 'user,assistant,user' && reads.length === 0);
check('bearer key sent', scenario.auth === 'Bearer ds-test');

scenario = { chunks: streamOK() };
r = await call({ input: '这顿饭多少卡', images: [{ data: 'QUJD' }], tier: 'quick', json: true });
const last = scenario.sent.messages.at(-1).content;
check('old form: quick + photo -> flash, thinking off', scenario.sent.model === 'deepseek-flash' && scenario.sent.thinking.type === 'disabled'
  && !('reasoning_effort' in scenario.sent) && scenario.sent.max_tokens === 16000);
check('old form: image as data URL before text', Array.isArray(last) && last[0].type === 'image_url'
  && last[0].image_url.url === 'data:image/jpeg;base64,QUJD' && last[1].type === 'text' && last[1].text === '这顿饭多少卡');

scenario = { chunks: streamOK() };
await call({ input: '周总结', tier: 'complex' });
check('old form: complex -> v4-pro high', scenario.sent.model === 'deepseek-v4-pro' && scenario.sent.reasoning_effort === 'high');
scenario = { chunks: streamOK() };
await call({ input: '周总结', images: [{ data: 'QUJD' }], tier: 'complex' });
check('old form: complex + photo -> flash high', scenario.sent.model === 'deepseek-flash' && scenario.sent.reasoning_effort === 'high');

for (const [st, want, code] of [[402, 402, 'no_balance'], [401, 500, 'not_declared'], [429, 429, 'rate_limited'], [503, 502, 'upstream_error']]) {
  scenario = { status: st };
  r = await call({ input: 'x' });
  check(`DeepSeek ${st} -> ${want} ${code}`, r.status === want && r.text.includes(code), r.status + ' ' + r.text);
}
scenario = { chunks: streamOK('length') };
r = await call({ input: 'x' });
check('finish length -> truncation notice', r.text.endsWith('（回答太长，被截断了。）'), JSON.stringify(r.text));
r = await call({ input: [{ role: 'assistant', content: 'x' }] });
check('input not ending with a question -> 400', r.status === 400);

console.log(results.join('\n'));
const failed = results.filter((l) => l.startsWith('FAIL')).length;
console.log(`\n${results.length - failed} passed, ${failed} failed`);
if (failed) process.exit(1);
