"""Build the offline CC BY-SA model. See NOTICE.md for attribution.

python -m pip install DracoPy==2.2.0 numpy scipy
python tools/pack_anatomy.py path/to/anatomy.glb

Input: https://github.com/tiralonghipol/free-muscles/blob/605dd1ca351421ad874a03f673a2a3f915ab254e/public/anatomy.glb
The input is pinned so a new mesh name/transform cannot silently change a region.
"""
import hashlib
import json
from pathlib import Path
import struct
import sys

import DracoPy
import numpy as np
from scipy.spatial.transform import Rotation


LABELS = {
    "chest-upper": ["Clavicular head of pectoralis major muscle"],
    "chest-middle": ["Sternocostal head of pectoralis major muscle"],
    "chest-lower": ["Abdominal part of pectoralis major muscle"],
    "delt-front": ["Clavicular part of deltoid muscle"],
    "delt-side": ["Acromial part of deltoid muscle"],
    "delt-rear": ["Scapular spinal part of deltoid muscle"],
    "cuff-external": ["Infraspinatus muscle", "Teres minor muscle"],
    "cuff-internal": ["Subscapularis muscle"],
    # In this pinned GLB, the mesh named Ascending sits at the neck (y=1.48 m)
    # and Descending below the scapulae (y=1.31 m). Map by geometry.
    "trap-upper": ["Ascending part of trapezius muscle"],
    "trap-middle": ["Transverse part of trapezius muscle"],
    "trap-lower": ["Descending part of trapezius muscle"],
    "upper-back": ["Rhomboid major muscle", "Rhomboid minor muscle"],
    "lats": ["Latissimus dorsi muscle"],
    "biceps-long": ["Long head of biceps brachii"],
    "biceps-short": ["Short head of biceps brachii"],
    "triceps-long": ["Long head of triceps brachii"],
    "triceps-lateral": ["Lateral head of triceps brachii"],
    "triceps-medial": ["Medial head of triceps brachii"],
    "forearm-flex": [
        "Flexor carpi radialis", "Humeral head of flexor carpi ulnaris",
        "Ulnar head of flexor carpi ulnaris", "Palmaris longus muscle",
        "Flexor digitorum profundus", "Humero-ulnar head of flexor digitorum superficialis",
        "Radial head of flexor digitorum superficialis", "Flexor pollicis longus",
    ],
    "forearm-extend": [
        "Extensor carpi radialis brevis", "Extensor carpi radialis longus",
        "Humeral head of extensor carpi ulnaris", "Ulnar head of extensor carpi ulnaris",
        "Extensor digitorum", "Extensor digiti minimi", "Extensor indicis",
        "Extensor pollicis brevis", "Extensor pollicis longus",
    ],
    "brachioradialis": ["Brachioradialis muscle"],
    "abs": ["Rectus abdominis muscle"],
    "obliques": ["External abdominal oblique muscle", "Internal abdominal oblique muscle"],
    "glute-max": ["Gluteus maximus muscle"],
    "glute-med": ["Gluteus medius muscle"],
    "glute-min": ["Gluteus minimus muscle"],
    "quad-rectus": ["Rectus femoris muscle"],
    "quad-lateral": ["Vastus lateralis muscle"],
    "quad-medial": ["Vastus medialis muscle"],
    "quad-deep": ["Vastus intermedius muscle"],
    "ham-long": ["Long head of biceps femoris"],
    "ham-short": ["Short head of biceps femoris"],
    "ham-semi-t": ["Semitendinosus muscle"],
    "ham-semi-m": ["Semimembranosus muscle"],
    "gastrocnemius": ["Medial head of gastrocnemius", "Lateral head of gastrocnemius"],
    "soleus": ["Soleus muscle"],
    "tibialis": ["Tibialis anterior muscle"],
}
GROUPS = {"lower back": "lower-back", "adductors": "adductors"}


def pack(source, dest):
    raw = source.read_bytes()
    if hashlib.sha256(raw).hexdigest() != "f2100ae79cd7fc1d759248b7bbe928a461f93087b1a53a964edc47837d821c67":
        raise ValueError("Unexpected Free Muscle model")
    end = 20 + struct.unpack_from("<I", raw, 12)[0]
    doc = json.loads(raw[20:end])
    regions = {name: key for key, names in LABELS.items() for name in names}
    batches = {key: [] for key in ["bone", "context", *LABELS, *GROUPS.values()]}
    seen = set()
    for node in doc["nodes"]:
        mesh = doc["meshes"][node["mesh"]]["primitives"][0]
        view = mesh["extensions"]["KHR_draco_mesh_compression"]["bufferView"]
        buf = doc["bufferViews"][view]
        offset = end + 8 + buf.get("byteOffset", 0)
        decoded = DracoPy.decode(raw[offset:offset + buf["byteLength"]])
        info = node["extras"]
        seen.add(info["label"])
        key = regions.get(info["label"], GROUPS.get(info.get("group"), "context"))
        if info["kind"] == "bone":
            key = "bone"
        rotation = Rotation.from_quat(node.get("rotation", [0, 0, 0, 1])).as_matrix()
        transform = rotation @ np.diag(node.get("scale", [1, 1, 1]))
        xyz = decoded.points @ transform.T + node.get("translation", [0, 0, 0])
        normals = decoded.normals @ np.linalg.inv(transform)
        faces = decoded.faces if np.linalg.det(transform) > 0 else decoded.faces[:, ::-1]
        batches[key].append((xyz, normals, faces))
    assert seen.issuperset(regions)
    # Center at the origin and use the body's half height as one unit. One indexed
    # draw for the whole body, plus a contiguous range for each selectable part.
    all_points = np.concatenate([p for batch in batches.values() for p, _, _ in batch])
    center = (all_points.max(0) + all_points.min(0)) / 2
    radius = np.ptp(all_points[:, 1]) / 2
    vertices, indices = bytearray(), bytearray()
    ranges = {}
    for i, (key, batch) in enumerate(batches.items()):
        start = len(indices) // 4
        points = []
        for xyz, normals, faces in batch:
            p = (xyz - center) / radius
            points.append(p)
            indices.extend((faces + len(vertices) // 10).astype("<u4").tobytes())
            # 3 signed shorts, 3 signed bytes and an unsigned region index.
            v = np.empty((len(xyz), 10), dtype=np.uint8)
            v[:, :6] = np.rint(p * 32767).astype("<i2").view(np.uint8)
            v[:, 6:9] = np.rint(normals * 127).astype(np.int8)
            v[:, 9] = i
            vertices.extend(v.tobytes())
        y = np.concatenate(points)[:, 1]
        ranges[key] = [start, len(indices) // 4 - start, round(float(y.min() + y.max()) / 2, 4)]
    header = json.dumps(dict(regions=ranges, vertexBytes=len(vertices)), separators=(",", ":")).encode()
    header += b" " * (-len(header) % 4)
    dest.write_bytes(struct.pack("<I", len(header)) + header + vertices + indices)
    print(f"{len(ranges) - 2} regions, {len(vertices) // 10} vertices, {len(indices) // 12} triangles")


if __name__ == "__main__":
    pack(Path(sys.argv[1]), Path(__file__).resolve().parents[1] / "app/src/main/assets/body/anatomy.bin")
