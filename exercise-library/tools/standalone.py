"""Build the file:// exercise preview with the app's offline 3D viewer and classifications.

Run :app:testDebugUnitTest first. Optional first argument is the app build folder.
"""
import base64
import json
import re
import sys
from pathlib import Path

lib = Path(__file__).resolve().parents[1]
app = lib.parent / "app"
reports = (Path(sys.argv[1]) if len(sys.argv) > 1 else app / "build") / "reports/library"
assets = app / "src/main/assets"


def read(path):
    return path.read_text(encoding="utf-8-sig")


def encode(path):
    return base64.b64encode(path.read_bytes()).decode("ascii")


def build():
    data = json.loads(read(assets / "library/exercises.json"))
    preview = json.loads(read(lib / "preview-data.js").split("=", 1)[1].strip().rstrip(";"))
    if preview["exercises"] != data["exercises"]:
        raise ValueError("Re-run tools/build.py to refresh the library preview")
    data["illustratedVariants"] = preview["illustratedVariants"]
    data["parts"] = json.loads(read(reports / "parts.json"))
    data["targets"] = json.loads(read(reports / "targets.json"))
    source = read(app / "src/main/java/com/gymlog/app/data/muscles/MuscleParts.kt")
    data["posterior"] = re.findall(r'MusclePart\("([^"]+)", "[^"]+", true,', source)
    if set(data["targets"]) != {e["id"] for e in data["exercises"]}:
        raise ValueError("Re-run :app:testDebugUnitTest to refresh the catalogue")
    frames = {p for e in data["exercises"] for p in e["images"]}
    data["images"] = {p: encode(assets / "library" / p) for p in sorted(frames)}
    # No Android bridge or network fetches in this self-contained document. Only the local, bundled viewer runs in the frame.
    script = read(assets / "body/viewer.js")
    start = script.index('    const response = await fetch("anatomy.bin"')
    end = script.index("    const length =", start)
    binary = encode(assets / "body/anatomy.bin")
    inline = f'    const data = Uint8Array.from(atob("{binary}"), c=>c.charCodeAt(0)).buffer;\n'
    data["model"] = (
        '<!doctype html><meta charset="utf-8"><style>body{margin:0;overflow:hidden}'
        'canvas{display:block;touch-action:none}</style><canvas></canvas><script>'
        + script[:start] + inline + script[end:] + "</script>"
    )
    template = read(lib / "preview.html")
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
    html = template.replace('<script src="preview-data.js"></script>',
                            "<script>window.FIT_EXERCISES=" + payload + ";</script>")
    target = Path(sys.argv[2]) if len(sys.argv) > 2 else lib / "standalone.html"
    target.write_text(html, encoding="utf-8")
    print(f"{len(data['exercises'])} exercises, {len(frames)} images, {len(data['parts'])} parts")


if __name__ == "__main__":
    build()
