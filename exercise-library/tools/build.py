"""Build the Fit exercise library from selection/*.txt plus the CC0 illustration set.

Usage:
    python -I tools/build.py <cache_dir>

Reads the hand-written Chinese selection files, looks each exercise up in
hitmanrepo/open-exercise-illustrations (pinned commit), downloads its frames
into <cache_dir>, shrinks them to WebP and writes exercises.json, both into the
app's assets (app/src/main/assets/library/). Also writes preview-data.js for
preview.html. Needs Pillow.
"""

import json
import re
import sys
import urllib.request
from io import BytesIO
from pathlib import Path

from PIL import Image

REPO = "hitmanrepo/open-exercise-illustrations"
COMMIT = "2786aefa4b36a08faeca8114e0d1eb0af3ef6732"
RAW = f"https://raw.githubusercontent.com/{REPO}/{COMMIT}/"

MAX_WIDTH = 640
WEBP_QUALITY = 72

ROOT = Path(__file__).resolve().parent.parent
# What the app ships: exercises.json + images/, read by ExerciseLibrary.kt.
OUT = ROOT.parent / "app" / "src" / "main" / "assets" / "library"
# The exercises' English names, for the app in English (exerciseTerm in Language.kt).
ENGLISH_NAMES = ROOT.parent / "app/src/main/java/com/gymlog/app/data/library/EnglishExercises.kt"
# And in Italian, from italian.txt ("id | nome").
ITALIAN_SOURCE = ROOT / "italian.txt"
ITALIAN_NAMES = ROOT.parent / "app/src/main/java/com/gymlog/app/data/library/ItalianExercises.kt"
# Image paths in preview-data.js are relative to OUT; preview.html prefixes them with this.
PREVIEW_IMAGE_BASE = "../app/src/main/assets/library/"

MUSCLES_ZH = {
    "chest": "胸大肌", "back": "背部", "lats": "背阔肌", "traps": "斜方肌",
    "lower_back": "下背", "shoulders": "三角肌", "biceps": "肱二头肌",
    "triceps": "肱三头肌", "forearms": "前臂", "core": "腹肌",
    "obliques": "腹斜肌", "glutes": "臀肌", "quads": "股四头肌",
    "hamstrings": "腘绳肌", "calves": "小腿", "tibialis": "胫骨前肌",
    "neck": "颈部",
}

EQUIPMENT_ZH = {
    "ab-wheel": "健腹轮", "cardio-machine": "有氧器械", "dumbbell": "哑铃",
    "bench": "平凳", "machine": "固定器械", "roman-chair": "罗马椅",
    "backpack": "背包", "band": "弹力带", "mini-band": "迷你弹力带",
    "barbell": "杠铃", "battle-ropes": "战绳", "plyo-box": "跳箱",
    "cable": "龙门架", "step": "台阶", "captains-chair": "举腿架",
    "incline-bench": "上斜凳", "pull-up-bar": "单杠", "decline-bench": "下斜凳",
    "parallel-bars": "双杠", "post": "立柱", "doorway": "门框",
    "preacher-bench": "牧师凳", "ez-bar": "曲杆", "squat-rack": "深蹲架",
    "foam-roller": "泡沫轴", "glute-ham-developer": "GHD 训练椅", "wall": "墙",
    "jump-rope": "跳绳", "kettlebell": "壶铃", "parallettes": "俯卧撑架",
    "landmine": "地雷管", "medicine-ball": "药球", "anchor": "固定点",
    "plate": "杠铃片", "towel": "毛巾", "smith-machine": "史密斯机",
    "stability-ball": "瑜伽球", "suspension-trainer": "悬挂训练带",
    "table": "桌子", "trap-bar": "六角杠", "wrist-roller": "腕力卷轴",
}

# Single-image "hold" frames are usually timed holds; these ones are counted in reps.
NOT_TIMED = {"dumbbell-side-bend"}


def parse_selection(paths):
    categories, exercises, current = [], [], None
    for path in paths:
        for lineno, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            line = raw.strip()
            where = f"{path.name}:{lineno}"
            if not line or (line.startswith("#") and not line.startswith("## ")):
                continue
            if line.startswith("## "):
                key, name = line[3:].split(maxsplit=1)
                categories.append({"key": key, "name": name})
                current = None
                continue
            if line.startswith("@ "):
                key, *values = line[2:].split()
                if current is None or key not in {"equipment", "primary", "secondary", "kind", "diagram"}:
                    sys.exit(f"{where}: unknown property {line}")
                if key == "diagram" and values in ([], ["hold"], ["start", "mid", "end"]):
                    current["diagram"] = values or ["start", "end"]
                elif key == "kind" and values in (["strength"], ["timed"], ["cardio"]):
                    current["overrides"]["kind"] = values[0]
                elif key in ("equipment", "primary", "secondary") and values:
                    field = key if key == "equipment" else key + "Muscles"
                    current["overrides"][field] = [] if values == ["-"] else values
                else:
                    sys.exit(f"{where}: invalid property {line}")
                continue
            if line.startswith("- ") or line.startswith("! ") or line.startswith("= "):
                if current is None:
                    sys.exit(f"{where}: step/tip/alias before any exercise")
                if line[0] == "=":
                    current["aliases"] += [a.strip() for a in re.split(r"[、,，]", line[2:]) if a.strip()]
                else:
                    current["steps" if line[0] == "-" else "tips"].append(line[2:].strip())
                continue
            # Variants inherit metadata. An explicit @ diagram gives them their own frames.
            m = re.fullmatch(r"([a-z0-9-]+)(?:\s*<\s*([a-z0-9-]+))?\s*\|\s*([^|]+?)(?:\s*\|\s*(.+))?", line)
            if not m:
                sys.exit(f"{where}: cannot parse line: {line}")
            if not categories:
                sys.exit(f"{where}: exercise before any category")
            if m.group(2) and not m.group(4):
                sys.exit(f"{where}: a variant needs an English name: {line}")
            current = {"id": m.group(1), "parent": m.group(2), "name": m.group(3).strip(),
                       "nameEn": (m.group(4) or "").strip(), "category": categories[-1]["key"],
                       "steps": [], "tips": [], "aliases": [], "overrides": {}, "diagram": False}
            exercises.append(current)
    return categories, exercises


def fetch(url, cache: Path) -> bytes:
    if cache.exists():
        return cache.read_bytes()
    with urllib.request.urlopen(url, timeout=60) as r:
        data = r.read()
    cache.parent.mkdir(parents=True, exist_ok=True)
    cache.write_bytes(data)
    return data


def to_webp(data: bytes, out: Path):
    im = Image.open(BytesIO(data)).convert("RGB")
    if im.width > MAX_WIDTH:
        im = im.resize((MAX_WIDTH, round(im.height * MAX_WIDTH / im.width)), Image.LANCZOS)
    out.parent.mkdir(parents=True, exist_ok=True)
    im.save(out, "WEBP", quality=WEBP_QUALITY, method=6)


def write_english_names(exercises):
    lines = ["、".join([ex["name"], *ex.get("aliases", [])]) + " = " + ex["nameEn"] for ex in exercises]
    ENGLISH_NAMES.write_text(
        "package com.gymlog.app.data.library\n\n"
        "/** The library's exercises, with the other names for them, in English. Written by exercise-library/tools/build.py. */\n"
        'internal const val ENGLISH_EXERCISES = """\n' + "\n".join(lines) + '\n"""\n', encoding="utf-8")


def write_italian_names(exercises):
    italian = {}
    for line in ITALIAN_SOURCE.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            ex_id, name = (x.strip() for x in line.split("|"))
            italian[ex_id] = name
    missing = [ex["id"] for ex in exercises if ex["id"] not in italian]
    if missing:
        sys.exit(f"italian.txt has no name for {missing}")
    lines = ["、".join([ex["name"], *ex.get("aliases", [])]) + " = " + italian[ex["id"]] for ex in exercises]
    ITALIAN_NAMES.write_text(
        "package com.gymlog.app.data.library\n\n"
        "/** The library's exercises, with the other names for them, in Italian. Written by exercise-library/tools/build.py. */\n"
        'internal const val ITALIAN_EXERCISES = """\n' + "\n".join(lines) + '\n"""\n', encoding="utf-8")


def diagram_frames(ex):
    paths = [f"images/{ex['id']}/{frame}.webp" for frame in ex["diagram"]]
    tool = "variants/index.cjs" if ex["parent"] else "diagrams.cjs"
    for path in paths:
        if not (OUT / path).is_file():
            sys.exit(f"Missing {path}. Run node tools/{tool} first.")
    return paths


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    cache = Path(sys.argv[1])
    meta = json.loads(fetch(RAW + "exercises.json", cache / "exercises.json"))
    by_id = {e["id"]: e for e in meta["exercises"]}
    # The illustration set's own variants: no frames of their own, drawn with another exercise's ("imageOf").
    variant_by_id = {v["id"]: v for v in meta.get("variants", [])}

    categories, selected = parse_selection(sorted((ROOT / "selection").glob("*.txt")))

    problems = []
    seen = set()
    ids = {ex["id"] for ex in selected}
    for ex in selected:
        if ex["id"] in seen:
            problems.append(f"duplicate id {ex['id']}")
        seen.add(ex["id"])
        if ex["diagram"] and not ex["parent"]:
            if not ex["nameEn"] or not {"primaryMuscles", "equipment"} <= ex["overrides"].keys():
                problems.append(f"{ex['id']}: incomplete local illustration metadata")
        elif ex["parent"]:
            if ex["parent"] not in ids:
                problems.append(f"{ex['id']}: parent {ex['parent']} is not in the selection")
            if ex["id"] in by_id or variant_by_id.get(ex["id"], {}).get("imageOf", ex["parent"]) != ex["parent"]:
                problems.append(f"{ex['id']}: our variant reuses an id from the illustration set")
        elif ex["id"] not in by_id and ex["id"] not in variant_by_id:
            problems.append(f"unknown id {ex['id']}")
        if not 2 <= len(ex["steps"]) <= 6:
            problems.append(f"{ex['id']}: {len(ex['steps'])} steps")
        if not ex["tips"]:
            problems.append(f"{ex['id']}: no tip")
    # An alias must find exactly one exercise and never shadow another exercise's name.
    names = {ex["name"] for ex in selected}
    if len(names) != len(selected):
        problems.append("duplicate Chinese name")
    alias_owner = {}
    for ex in selected:
        for a in ex["aliases"]:
            if a in names:
                problems.append(f"{ex['id']}: alias {a} is another exercise's name")
            if a in alias_owner and alias_owner[a] != ex["id"]:
                problems.append(f"alias {a} on both {alias_owner[a]} and {ex['id']}")
            alias_owner[a] = ex["id"]
    if problems:
        sys.exit("\n".join(problems))

    images_dir = OUT / "images"
    built = {}
    for ex in (e for e in selected if not e["parent"]):
        if ex["diagram"]:
            frames = diagram_frames(ex)
            built[ex["id"]] = dict(
                id=ex["id"], name=ex["name"], nameEn=ex["nameEn"], category=ex["category"],
                kind="cardio" if ex["category"] == "cardio" else "strength",
                steps=ex["steps"], tips=ex["tips"], images=frames, diagram=True,
                secondaryMuscles=[])
            built[ex["id"]].update(ex["overrides"])
            continue
        src = by_id.get(ex["id"])
        if src is None:
            src = variant_by_id[ex["id"]]
            drawn = by_id[src["imageOf"]]
        else:
            drawn = src
        unknown = [m for m in src["muscles"]["primary"] + src["muscles"]["secondary"] if m not in MUSCLES_ZH]
        unknown += [q for q in src["equipment"] if q not in EQUIPMENT_ZH]
        if unknown:
            sys.exit(f"{ex['id']}: no translation for {unknown}")

        frames = []
        for frame in drawn["frames"]:
            rel = drawn["images"][frame]
            target = images_dir / ex["id"] / f"{frame}.webp"
            if not target.exists():
                to_webp(fetch(RAW + rel, cache / rel), target)
            frames.append(f"images/{ex['id']}/{frame}.webp")

        if ex["category"] == "cardio":
            kind = "cardio"
        elif drawn["frames"] == ["hold"] and ex["id"] not in NOT_TIMED:
            kind = "timed"
        else:
            kind = "strength"

        built[ex["id"]] = {
            "id": ex["id"],
            "name": ex["name"],
            "nameEn": src["name"],
            "category": ex["category"],
            "kind": kind,
            "equipment": [EQUIPMENT_ZH[q] for q in src["equipment"]] or ["徒手"],
            "primaryMuscles": [MUSCLES_ZH[m] for m in src["muscles"]["primary"]],
            "secondaryMuscles": [MUSCLES_ZH[m] for m in src["muscles"]["secondary"]],
            "steps": ex["steps"],
            "tips": ex["tips"],
            "images": frames,
        }
        built[ex["id"]].update(ex["overrides"])
        if "imageOf" in src:
            built[ex["id"]]["imageOf"] = src["imageOf"]
    # Keep inherited equipment and muscle groups even for variants with their own drawings.
    for ex in (e for e in selected if e["parent"]):
        parent = built[ex["parent"]]
        built[ex["id"]] = dict(parent, id=ex["id"], name=ex["name"], nameEn=ex["nameEn"], category=ex["category"],
                               steps=ex["steps"], tips=ex["tips"])
        if ex["diagram"]:
            built[ex["id"]].update(diagram=True, images=diagram_frames(ex))
            built[ex["id"]].pop("imageOf", None)
        else:
            built[ex["id"]]["imageOf"] = ex["parent"]
        built[ex["id"]].update(ex["overrides"])
    out = []
    for ex in selected:
        entry = built[ex["id"]]
        if not entry["primaryMuscles"] or set(entry["primaryMuscles"]) & set(entry["secondaryMuscles"]):
            sys.exit(f"{ex['id']}: missing or overlapping muscle roles")
        if ex["aliases"]:
            entry["aliases"] = ex["aliases"]
        out.append(entry)

    doc = {
        "version": 1,
        "imageSource": {
            "repo": f"https://github.com/{REPO}",
            "commit": COMMIT,
            "license": "CC0-1.0",
        },
        "categories": categories,
        "exercises": out,
    }
    (OUT / "exercises.json").write_text(
        json.dumps(doc, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    write_english_names(out)
    write_italian_names(out)
    # Keep Android's native catalogue separate from the web CORE snapshot (lianji-names.json). The flags
    # are the page's (FITLIB): b for a lift on a barbell, t for a hold logged by time.
    group = {c["key"]: c["name"] for c in categories}
    def flags(e):
        return ("b" if {"杠铃", "六角杠"} & set(e["equipment"]) else "") + ("t" if e["kind"] == "timed" else "")
    index = ["|".join([e["id"], group[e["category"]], flags(e), e["name"], *e.get("aliases", [])])
             for e in out if e["category"] not in ("stretch", "cardio")]
    (OUT / "names.txt").write_text("\n".join(index) + "\n", encoding="utf-8")
    # preview.html loads this instead of exercises.json, because browsers block
    # fetch() of local files opened with file://.
    variants = [e["id"] for e in selected if e["parent"] and e["diagram"]]
    preview = dict(doc, imageBase=PREVIEW_IMAGE_BASE, illustratedVariants=variants)
    (ROOT / "preview-data.js").write_text(
        "window.FIT_EXERCISES = " + json.dumps(preview, ensure_ascii=False)
        + ";\n", encoding="utf-8")

    # Drop images of exercises that are no longer selected.
    keep = {ex["id"] for ex in out}
    for d in images_dir.iterdir():
        if d.is_dir() and d.name not in keep:
            for f in d.iterdir():
                f.unlink()
            d.rmdir()

    counts = {}
    for ex in out:
        counts[ex["category"]] = counts.get(ex["category"], 0) + 1
    size = sum(f.stat().st_size for f in images_dir.rglob("*.webp"))
    print(f"{len(out)} exercises, {sum(len(e['images']) for e in out)} images, {size / 1e6:.1f} MB")
    print(", ".join(f"{c['name']} {counts.get(c['key'], 0)}" for c in categories))


if __name__ == "__main__":
    main()
