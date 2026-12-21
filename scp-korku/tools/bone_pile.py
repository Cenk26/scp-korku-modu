"""SCP-575'in büyük kemik yığını (kullanıcı, 2026-12-21: eski SCP-575 dosya fotoğrafındaki gibi; yuvayı belli eder).

3x3 bloğa yayılan bir yığın: her blok (PART 0-8) yığının bir parçası. Taban kemik tozu ve kırıntıdan basamaklı bir
tepe, üstünde rastgele yatan uzun kemikler ve kafatasları. Tohum sabit: her çalıştırmada aynı model çıkar.
Yazdıkları: iki doku (bone_pile_dust, bone_pile_skull), 9 blok modeli, blockstate, eşya modeli, ganimet tablosu.
generate_assets.py'den ayrı (o, elle düzenlenmiş dokuları ezer).

Kullanım (scp-korku klasöründe):  py -3 tools/bone_pile.py
"""
import json
import math
import os
import random
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "scpkorku")
DATA = os.path.join(ROOT, "data", "scpkorku")

BONE_HI, BONE, BONE_SH = (246, 240, 222, 255), (224, 214, 188, 255), (182, 168, 138, 255)
BONE_DK, GAP, SOCKET = (150, 136, 108, 255), (62, 54, 44, 255), (28, 22, 18, 255)

# Yığının biçimi: merkez (24, 24) piksel, 48x48 piksellik alan; tepe 21 piksel. Java'daki çarpışma da aynı formülü kullanır.
PEAK, RADIUS = 21.0, 25.0


def height(gx, gz):
    r = math.hypot(gx - 24, gz - 24)
    return 0.0 if r >= RADIUS else PEAK * (1 - (r / RADIUS) ** 1.7)


def write_png(path, w, h, pixels):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in pixels)

    def chunk(tag, data):
        c = tag + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)


def dust():
    """Sıkışmış kemik kırıntısı: aralarında koyu boşluklar olan küçük kemik parçaları."""
    rnd = random.Random(575)
    px = [[GAP] * 16 for _ in range(16)]
    for _ in range(26):
        x, y = rnd.randrange(16), rnd.randrange(16)
        horizontal = rnd.random() < 0.5
        for i in range(rnd.choice((1, 2, 2, 3))):
            xx, yy = (x + i) % 16, y if horizontal else (y + i) % 16
            px[yy][xx] = rnd.choice((BONE, BONE, BONE_SH, BONE_HI))
    for _ in range(18):
        px[rnd.randrange(16)][rnd.randrange(16)] = BONE_DK
    return px


def skull():
    """Sol üst 8x8: kafatasının yüzü (göz çukurları, burun boşluğu, dişler). Sağ üst: yan ve üst; alt: çene altı."""
    face = [
        "SHHHHHHS",
        "HHHHHHHB",
        "BOOHHOOB",
        "BOOHHOOS",
        "BHHONHHS",
        "SBHHHHBS",
        "STBTBTBS",
        "SSTSTSSS",
    ]
    pal = {"H": BONE_HI, "B": BONE, "S": BONE_SH, "O": SOCKET, "N": GAP, "T": BONE}
    px = [[BONE_SH] * 16 for _ in range(16)]
    for y, row in enumerate(face):
        for x, ch in enumerate(row):
            px[y][x] = pal[ch]
    rnd = random.Random(1575)
    for y in range(8):
        for x in range(8, 16):
            px[y][x] = BONE_HI if y < 2 else BONE if rnd.random() < 0.75 else BONE_SH
    for i in range(5):  # yandaki çatlak
        px[2 + i][10 + i // 2] = BONE_DK
    for y in range(8, 16):
        for x in range(16):
            px[y][x] = BONE_SH if rnd.random() < 0.7 else BONE_DK
    return px


def element(frm, to, faces, rotation=None):
    e = {"from": [round(v, 2) for v in frm], "to": [round(v, 2) for v in to], "faces": faces}
    if rotation:
        e["rotation"] = rotation
    return e


def box_faces(tex, uv=None):
    return {d: ({"texture": tex, "uv": uv} if uv else {"texture": tex}) for d in ("north", "south", "east", "west", "up", "down")}


def build():
    rnd = random.Random(5750)
    parts = [[] for _ in range(9)]
    noise = {(i, j): rnd.uniform(-1.0, 1.0) for i in range(12) for j in range(12)}
    # Taban: 4x4 piksellik basamaklar
    for ci in range(12):
        for cj in range(12):
            gx, gz = ci * 4, cj * 4
            h = height(gx + 2, gz + 2)
            if h <= 0.4:
                continue
            h = max(1.0, round(h + noise[(ci, cj)]))
            part = (gx // 16) * 3 + gz // 16
            lx, lz = gx % 16, gz % 16
            parts[part].append(element((lx, 0, lz), (lx + 4, h, lz + 4), box_faces("#dust")))
    # Uzun kemikler: tepeye yakın daha sık
    for _ in range(46):
        while True:
            gx, gz = rnd.uniform(4, 44), rnd.uniform(4, 44)
            if height(gx, gz) > 1.5 and rnd.random() < 0.35 + height(gx, gz) / PEAK:
                break
        part = (int(gx) // 16) * 3 + int(gz) // 16
        lx, lz, y = gx - (int(gx) // 16) * 16, gz - (int(gz) // 16) * 16, max(0.5, height(gx, gz) - 1.0)
        length, t = rnd.uniform(6, 11), rnd.choice((1.5, 2.0, 2.0))
        axis, angle = rnd.choice((("y", 0), ("y", 22.5), ("y", -22.5), ("y", 45), ("y", -45), ("x", 22.5), ("z", -22.5)))
        rot = {"origin": [round(lx, 2), round(y, 2), round(lz, 2)], "axis": axis, "angle": angle} if angle else None
        shaft = {d: {"texture": "#bone", "uv": [0, 0, 16, t * 2]} for d in ("north", "south", "up", "down")}
        shaft.update({d: {"texture": "#bone_end", "uv": [6, 6, 6 + t, 6 + t]} for d in ("east", "west")})
        parts[part].append(element((lx - length / 2, y, lz - t / 2), (lx + length / 2, y + t, lz + t / 2), shaft, rot))
        for end in (-1, 1):  # eklem topuzları
            ex = lx + end * length / 2
            parts[part].append(element((ex - 1.5, y - 0.5, lz - 1.5), (ex + 1.5, y + t + 0.5, lz + 1.5), box_faces("#bone_end", [4, 4, 8, 8]), rot))
    # Kafatasları: yüzü kimi yukarı, kimi yana bakar
    for _ in range(7):
        while True:
            gx, gz = rnd.uniform(8, 40), rnd.uniform(8, 40)
            if height(gx, gz) > 4:
                break
        part = (int(gx) // 16) * 3 + int(gz) // 16
        lx, lz, y = gx - (int(gx) // 16) * 16, gz - (int(gz) // 16) * 16, height(gx, gz) - 1.5
        faces = {d: {"texture": "#skull", "uv": [8, 0, 16, 8]} for d in ("north", "south", "east", "west", "up")}
        faces["down"] = {"texture": "#skull", "uv": [0, 8, 16, 16]}
        faces[rnd.choice(("north", "south", "east", "west"))] = {"texture": "#skull", "uv": [0, 0, 8, 8]}
        rot = {"origin": [round(lx, 2), round(y, 2), round(lz, 2)], "axis": "y", "angle": rnd.choice((0, 22.5, -22.5, 45, -45))}
        parts[part].append(element((lx - 2.5, y, lz - 2.5), (lx + 2.5, y + 4.5, lz + 2.5), faces, rot if rot["angle"] else None))
    return parts


def main():
    write_png(os.path.join(ASSETS, "textures", "block", "bone_pile_dust.png"), 16, 16, dust())
    write_png(os.path.join(ASSETS, "textures", "block", "bone_pile_skull.png"), 16, 16, skull())
    textures = {"dust": "scpkorku:block/bone_pile_dust", "skull": "scpkorku:block/bone_pile_skull",
                "bone": "minecraft:block/bone_block_side", "bone_end": "minecraft:block/bone_block_top",
                "particle": "scpkorku:block/bone_pile_dust"}
    for i, elements in enumerate(build()):
        write_json(os.path.join(ASSETS, "models", "block", f"bone_pile_{i}.json"),
                   {"render_type": "minecraft:cutout", "ambientocclusion": True, "textures": textures, "elements": elements})
    write_json(os.path.join(ASSETS, "blockstates", "bone_pile.json"),
               {"variants": {f"part={i}": {"model": f"scpkorku:block/bone_pile_{i}"} for i in range(9)}})
    write_json(os.path.join(ASSETS, "models", "item", "bone_pile.json"), {
        "parent": "scpkorku:block/bone_pile_4",
        "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.55, 0.55, 0.55]},
                    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
                    "fixed": {"scale": [0.5, 0.5, 0.5]},
                    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]}}})
    write_json(os.path.join(DATA, "loot_tables", "blocks", "bone_pile.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:item", "name": "minecraft:bone",
                                "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 3, "max": 7}}]}]},
                  {"rolls": 1, "conditions": [{"condition": "minecraft:random_chance", "chance": 0.25}],
                   "entries": [{"type": "minecraft:item", "name": "minecraft:skeleton_skull"}]}]})
    print("bone_pile: 2 doku, 9 model, blockstate, eşya modeli, ganimet tablosu")


if __name__ == "__main__":
    main()
