"""Modun dokularını (PNG) ve JSON dosyalarını üretir.  Çalıştır:  python tools/generate_assets.py"""
import json
import os
import random
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "scpkorku")
DATA = os.path.join(ROOT, "data")


# ---------------------------------------------------------------- PNG
def write_png(path, w, h, pixels):
    """pixels: list of rows, each a list of (r,g,b,a)."""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in pixels)

    def chunk(tag, data):
        c = tag + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


CLEAR = (0, 0, 0, 0)


def from_grid(grid, palette):
    rows = []
    for line in grid:
        assert len(line) == len(grid[0]), line
        rows.append([palette.get(ch, CLEAR) for ch in line])
    return rows


def blank(w, h):
    return [[CLEAR] * w for _ in range(h)]


# ---------------------------------------------------------------- Kırmızı Buz bloğu
def red_ice(size=16, alpha=232, seed=9):
    """Biraz mat Kırmızı Buz: daha az saydam, parlak çizgiler daha soluk ve seyrek."""
    rnd = random.Random(seed)
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            n = rnd.random()
            px[y][x] = (150 + int(n * 22), 16 + int(n * 12), 26 + int(n * 10), alpha)
    # soluk çapraz çizgiler
    for start in range(3, size, 11):
        for i in range(size):
            x, y = (start + i) % size, i
            if rnd.random() < 0.55:
                px[y][x] = (192, 58, 70, alpha)
    # koyu çatlaklar
    for _ in range(3 * (size // 16) ** 2):
        x, y = rnd.randrange(size), rnd.randrange(size)
        for _ in range(5):
            px[y][x] = (98, 8, 18, min(255, alpha + 10))
            x = (x + rnd.choice((-1, 0, 1))) % size
            y = (y + 1) % size
    return px


ICICLE = [
    "...dRrrrrRd.dRd.",
    "...dRrrrrRd.dRd.",
    "....dRrrrd...Rd.",
    "....dRrrrd...d..",
    "....dRrrd.......",
    ".....dRrd.......",
    ".....dRrd.......",
    ".....dRd........",
    ".....dRd........",
    "......d.........",
    "......d.........",
    "................",
    "................",
    "................",
    "................",
    "................",
]
ICICLE_PAL = {"r": (160, 24, 36, 235), "R": (194, 60, 72, 235), "d": (110, 10, 22, 240)}


def cooler_side():
    px = blank(16, 16)
    frame, edge = (128, 132, 138, 255), (78, 82, 88, 255)
    for y in range(16):
        for x in range(16):
            px[y][x] = edge if x in (0, 15) or y in (0, 15) else frame
    for y in range(3, 13):  # soğutma ızgarası
        for x in range(3, 13):
            px[y][x] = (124, 196, 232, 255) if y % 2 == 1 else (36, 56, 74, 255)
    px[1][13] = px[1][12] = (96, 232, 255, 255)  # çalışıyor ışığı
    return px


def cooler_top():
    """Üst yüz: düz metal panel, köşelerde perçin."""
    px = blank(16, 16)
    frame, edge, rivet = (128, 132, 138, 255), (78, 82, 88, 255), (176, 180, 186, 255)
    for y in range(16):
        for x in range(16):
            px[y][x] = edge if x in (0, 15) or y in (0, 15) else frame
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[y][x] = rivet
    for x in range(3, 13):
        px[7][x] = px[8][x] = (110, 114, 120, 255)
    return px


FAN_FRAMES = 8


def cooler_front():
    """Ön yüz: dönen pervane. 8 kareli animasyon şeridi (16x128)."""
    import math
    frame, edge = (128, 132, 138, 255), (78, 82, 88, 255)
    blade_col, dark, hub = (172, 218, 242, 255), (44, 64, 84, 255), (96, 100, 106, 255)
    strip = []
    for f in range(FAN_FRAMES):
        offset = f * (math.pi / 2) / FAN_FRAMES  # 4 kanat: desen 90 derecede bir tekrarlar
        px = blank(16, 16)
        for y in range(16):
            for x in range(16):
                px[y][x] = edge if x in (0, 15) or y in (0, 15) else frame
                dx, dy = x - 7.5, y - 7.5
                d = math.hypot(dx, dy)
                if d <= 6.2:
                    a = (math.atan2(dy, dx) + offset) % (2 * math.pi)
                    blade = int(a / (2 * math.pi) * 8) % 2 == 0
                    px[y][x] = hub if d <= 1.5 else (blade_col if blade else dark)
                elif d <= 7.0:
                    px[y][x] = edge
        strip.extend(px)
    return strip


# ---------------------------------------------------------------- Eşyalar
GAS_MASK = [
    "................",
    "....gggggggg....",
    "...gGGGGGGGGg...",
    "..gGGGGGGGGGGg..",
    ".sgGkkkGGkkkGgs.",
    ".sgkllLkklLlkgs.",
    ".sgklllkklllkgs.",
    "..gGkkkGGkkkGg..",
    "..gGGGGkkGGGGg..",
    "...gGGkffkGGg...",
    "....gkfFFfkg....",
    ".....kfFFfk.....",
    ".....kfFFfk.....",
    ".....kffffk.....",
    "......kkkk......",
    "................",
]
GAS_MASK_PAL = {
    "k": (28, 28, 32, 255), "g": (66, 68, 74, 255), "G": (104, 107, 115, 255),
    "l": (140, 190, 200, 255), "L": (225, 248, 252, 255),
    "f": (86, 92, 56, 255), "F": (128, 134, 82, 255), "s": (52, 40, 30, 255),
}

BOOTS = [
    "................",
    "................",
    "................",
    "................",
    ".dyyd....dyyd...",
    ".dYyd....dYyd...",
    ".dYyd....dYyd...",
    ".dyyd....dyyd...",
    ".dYyd....dYyd...",
    ".dYyyd...dYyyd..",
    ".dYyyyd..dYyyyd.",
    ".dyyyyd..dyyyyd.",
    ".bbbbbb..bbbbbb.",
    "................",
    "................",
    "................",
]
BOOTS_PAL = {"y": (222, 188, 40, 255), "Y": (248, 222, 96, 255), "d": (150, 120, 18, 255), "b": (34, 34, 36, 255)}

JAR_EMPTY = [
    "................",
    "................",
    ".....iIIIIi.....",
    ".....iiiiii.....",
    ".....oooooo.....",
    "....oooooooo....",
    "....owccccco....",
    "....owccccco....",
    "....occcccco....",
    "....owccccco....",
    "....owccccco....",
    "....occcccco....",
    "....occcccco....",
    "....oooooooo....",
    "................",
    "................",
]
JAR_FILLED = [
    "................",
    "................",
    ".....iIIIIi.....",
    ".....iiiiii.....",
    ".....oooooo.....",
    "....oooooooo....",
    "....owccccco....",
    "....owccccco....",
    "....owRrrrro....",
    "....owrrrrro....",
    "....orRrrrro....",
    "....orrrrRro....",
    "....orrrrrro....",
    "....oooooooo....",
    "................",
    "................",
]
JAR_PAL = {
    "i": (150, 150, 156, 255), "I": (212, 212, 218, 255), "o": (110, 140, 152, 255),
    "w": (226, 244, 248, 230), "c": (200, 226, 236, 80),
    "r": (176, 18, 34, 255), "R": (236, 92, 104, 255),
}

def snowflake_icon():
    """18x18 efekt simgesi: kırmızı kar tanesi."""
    px = blank(18, 18)
    c, dark, light = 9, (110, 6, 18, 255), (236, 70, 84, 255)
    pts = set()
    for d in range(-7, 8):
        pts.update({(c + d, c), (c, c + d)})
    for d in range(-5, 6):
        pts.update({(c + d, c + d), (c + d, c - d)})
    for (bx, by) in ((c, c - 5), (c, c + 5), (c - 5, c), (c + 5, c)):
        for k in (-1, 1):
            if bx == c:
                pts.add((bx + k, by + (-1 if by < c else 1)))
            else:
                pts.add((bx + (-1 if bx < c else 1), by + k))
    for (x, y) in pts:
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + ox, y + oy
            if 0 <= nx < 18 and 0 <= ny < 18 and (nx, ny) not in pts:
                px[ny][nx] = dark
    for (x, y) in pts:
        if 0 <= x < 18 and 0 <= y < 18:
            px[y][x] = light
    return px


def armor_layer_1():
    """64x32 zırh dokusu: kafa = gaz maskesi, bacak altı = sarı çizme."""
    px = blank(64, 32)
    hood, hood_d = (66, 68, 74, 255), (44, 46, 50, 255)

    def fill(x0, y0, w, h, col):
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                px[y][x] = col

    # kafa küpü (8x8x8): üst, alt, sağ, ön, sol, arka
    fill(8, 0, 8, 8, hood)
    fill(16, 0, 8, 8, hood_d)
    fill(0, 8, 8, 8, hood)
    fill(16, 8, 8, 8, hood)
    fill(24, 8, 8, 8, hood_d)
    for x in (0, 16):  # yan kayışlar
        fill(x, 11, 8, 1, (52, 40, 30, 255))
    face = [
        "gggggggg",
        "gkkggkkg",
        "kLlkklLk",
        "kllkkllk",
        "gkkggkkg",
        "ggkffkgg",
        "gkfFFfkg",
        "gkffffkg",
    ]
    fp = {"g": hood, "k": (28, 28, 32, 255), "l": (140, 190, 200, 255), "L": (225, 248, 252, 255),
          "f": (86, 92, 56, 255), "F": (128, 134, 82, 255)}
    for y, line in enumerate(face):
        for x, ch in enumerate(line):
            px[8 + y][8 + x] = fp[ch]

    # bacak (4x12x4), UV (0,16). Çizme = alt 6 sıra + taban.
    yellow, yellow_l, sole = (222, 188, 40, 255), (248, 222, 96, 255), (34, 34, 36, 255)
    fill(8, 16, 4, 4, sole)  # alt yüz
    for x0 in (0, 4, 8, 12):  # sağ, ön, sol, arka
        fill(x0, 26, 4, 5, yellow)
        fill(x0, 26, 4, 1, yellow_l)
        fill(x0, 31, 4, 1, sole)
    return px


# ---------------------------------------------------------------- Ölüm ekranı (dosya masası)
def clamp(v):
    return max(0, min(255, int(v)))


def tile_noise(size, cell_x, cell_y, rnd):
    """Kenarları birleşen yumuşak gürültü, 0..1."""
    cols, rows = size // cell_x, size // cell_y
    grid = [[rnd.random() for _ in range(cols)] for _ in range(rows)]
    out = []
    for y in range(size):
        gy, fy = divmod(y / cell_y, 1)
        fy = fy * fy * (3 - 2 * fy)
        a, b = grid[int(gy) % rows], grid[(int(gy) + 1) % rows]
        row = []
        for x in range(size):
            gx, fx = divmod(x / cell_x, 1)
            fx = fx * fx * (3 - 2 * fx)
            i, j = int(gx) % cols, (int(gx) + 1) % cols
            row.append((a[i] * (1 - fx) + a[j] * fx) * (1 - fy) + (b[i] * (1 - fx) + b[j] * fx) * fy)
        out.append(row)
    return out


def desk(size=256, plank=32):
    """Eski, koyu ahşap sorgu masası. Döşenebilir."""
    rnd = random.Random(173)
    broad, grain = tile_noise(size, 64, 4, rnd), tile_noise(size, 32, 1, rnd)
    shade = [rnd.uniform(-9, 9) for _ in range(size // plank)]
    joint = [rnd.randrange(size) for _ in range(size // plank)]
    px = blank(size, size)
    for y in range(size):
        p, ly = divmod(y, plank)
        for x in range(size):
            v = 58 + shade[p] + (broad[y][x] - 0.5) * 26 + (grain[y][x] - 0.5) * 16
            if ly == 0 or x == joint[p]:
                v *= 0.45
            elif ly == 1:
                v *= 1.15
            px[y][x] = (clamp(v * 1.22), clamp(v * 0.82), clamp(v * 0.56), 255)
    for _ in range(26):  # çizikler
        x, y = rnd.randrange(size), rnd.randrange(size)
        for _ in range(rnd.randrange(6, 26)):
            r, g, b, a = px[y][x]
            px[y][x] = (clamp(r * 1.3), clamp(g * 1.3), clamp(b * 1.3), a)
            x = (x + 1) % size
            y = (y + (1 if rnd.random() < 0.25 else 0)) % size
    return px


def paper(base, stain, seed, size=128):
    """Hafif lekeli kağıt/karton. Döşenebilir."""
    rnd = random.Random(seed)
    cloud, fiber = tile_noise(size, 32, 32, rnd), tile_noise(size, 4, 2, rnd)
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            t = max(0.0, cloud[y][x] - 0.45) * 0.9
            n = (fiber[y][x] - 0.5) * 10 + rnd.uniform(-2, 2)
            px[y][x] = tuple(clamp(base[i] * (1 - t) + stain[i] * t + n) for i in range(3)) + (255,)
    return px


def light_pool(size=256):
    """Lambanın masaya düşen soluk ışığı: ortada hafif sarı, kenarlara doğru karanlık."""
    rnd = random.Random(1)
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            dx, dy = (x / (size - 1) - 0.5) / 0.56, (y / (size - 1) - 0.48) / 0.72
            d = (dx * dx + dy * dy) ** 0.5
            s = max(0.0, min(1.0, (d - 0.30) / 0.78))
            dark = 0.10 + 0.87 * (s * s * (3 - 2 * s))
            warm = 0.13 * max(0.0, 1 - d)
            a = 1 - (1 - warm) * (1 - dark)
            k = warm * (1 - dark) / a
            px[y][x] = (clamp(255 * k), clamp(196 * k), clamp(112 * k), clamp(a * 255 + rnd.random()))
    return px


def lamp():
    """Masanın üstünde sarkan sac lamba, alt şeridi ampul ışığı. 64x32."""
    px = blank(64, 32)
    for y in range(0, 10):  # kablo
        px[y][31] = px[y][32] = (16, 16, 18, 255)
    for y in range(8, 24):  # başlık
        half = 5 if y < 12 else 5 + (y - 11) * 2
        for x in range(32 - half, 32 + half):
            t = (x - (32 - half)) / (2 * half)
            v = 1.35 - abs(t - 0.32) * 1.5
            edge = y == 23 or x in (32 - half, 31 + half)
            px[y][x] = (clamp(30 * v), clamp(52 * v), clamp(44 * v), 255) if not edge else (14, 22, 20, 255)
    return px


def lamp_glow():
    """Lamba yanarken başlığın altında görünen ampul ve ışıltı. 64x32."""
    px = blank(64, 32)
    for y in range(22, 32):
        for x in range(64):
            d = (((x - 31.5) / 24) ** 2 + ((y - 23) / 8.5) ** 2) ** 0.5
            if d < 1:
                px[y][x] = (255, 224, 150, clamp(200 * (1 - d) ** 1.4))
    for y in range(24, 28):
        for x in range(28, 36):
            if not (y == 27 and x in (28, 35)):
                px[y][x] = (255, 246, 214, 255)
    return px


def coffee_ring(size=48):
    rnd = random.Random(44)
    noise = tile_noise(size, 8, 8, rnd)
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            d = ((x - 23.5) ** 2 + (y - 23.5) ** 2) ** 0.5
            ring = max(0.0, 1 - abs(d - 19) / 2.2)
            if ring > 0:
                px[y][x] = (58, 32, 14, clamp(95 * ring * (0.35 + noise[y][x])))
            elif d < 19:
                px[y][x] = (58, 32, 14, 14)
    return px


PAPER_CLIP = [
    "..ssss..",
    ".sS..Ss.",
    "sS....Ss",
    "s......s",
    "s..ss..s",
    "s.sS.s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s.s",
    "s.s..s..",
    "s.s..s..",
    "s.s..s..",
    "s.Ss.s..",
    "Ss..sS..",
    ".ssss...",
]
PAPER_CLIP_PAL = {"s": (150, 154, 162, 255), "S": (206, 210, 218, 255)}


# ---------------------------------------------------------------- JSON
def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def main():
    tex = os.path.join(ASSETS, "textures")
    write_png(os.path.join(tex, "block", "red_ice.png"), 16, 16, red_ice())
    write_png(os.path.join(tex, "item", "gas_mask.png"), 16, 16, from_grid(GAS_MASK, GAS_MASK_PAL))
    write_png(os.path.join(tex, "item", "hazmat_boots.png"), 16, 16, from_grid(BOOTS, BOOTS_PAL))
    write_png(os.path.join(tex, "item", "sample_container.png"), 16, 16, from_grid(JAR_EMPTY, JAR_PAL))
    write_png(os.path.join(tex, "item", "filled_sample_container.png"), 16, 16, from_grid(JAR_FILLED, JAR_PAL))
    write_png(os.path.join(tex, "block", "red_ice_icicle.png"), 16, 16, from_grid(ICICLE, ICICLE_PAL))
    write_png(os.path.join(tex, "block", "cooler_side.png"), 16, 16, cooler_side())
    write_png(os.path.join(tex, "block", "cooler_top.png"), 16, 16, cooler_top())
    write_png(os.path.join(tex, "block", "cooler_front.png"), 16, 16 * FAN_FRAMES, cooler_front())
    write_json(os.path.join(tex, "block", "cooler_front.png.mcmeta"), {"animation": {"frametime": 1}})
    write_png(os.path.join(tex, "entity", "frozen_statue_ice.png"), 64, 64, red_ice(size=64, alpha=120, seed=10))
    write_png(os.path.join(tex, "mob_effect", "red_ice_infection.png"), 18, 18, snowflake_icon())
    write_png(os.path.join(tex, "models", "armor", "hazmat_layer_1.png"), 64, 32, armor_layer_1())
    write_png(os.path.join(tex, "models", "armor", "hazmat_layer_2.png"), 64, 32, blank(64, 32))

    # ölüm ekranı (photo_*.png dosyalarını tools/prepare_photo.ps1 hazırlar)
    gui = os.path.join(tex, "gui", "dossier")
    write_png(os.path.join(gui, "desk.png"), 256, 256, desk())
    write_png(os.path.join(gui, "paper.png"), 128, 128, paper((222, 212, 186), (176, 150, 104), 5))
    write_png(os.path.join(gui, "folder.png"), 128, 128, paper((176, 142, 88), (128, 94, 50), 6))
    write_png(os.path.join(gui, "light.png"), 256, 256, light_pool())
    write_png(os.path.join(gui, "lamp.png"), 64, 32, lamp())
    write_png(os.path.join(gui, "lamp_glow.png"), 64, 32, lamp_glow())
    write_png(os.path.join(gui, "coffee_ring.png"), 48, 48, coffee_ring())
    write_png(os.path.join(gui, "paper_clip.png"), 8, 20, from_grid(PAPER_CLIP, PAPER_CLIP_PAL))

    # blok modeli
    write_json(os.path.join(ASSETS, "blockstates", "red_ice.json"), {"variants": {"": {"model": "scpkorku:block/red_ice"}}})
    write_json(os.path.join(ASSETS, "models", "block", "red_ice.json"), {
        "parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent",
        "textures": {"all": "scpkorku:block/red_ice"}})
    write_json(os.path.join(ASSETS, "models", "item", "red_ice.json"), {"parent": "scpkorku:block/red_ice"})
    for item in ("gas_mask", "hazmat_boots", "sample_container", "filled_sample_container"):
        write_json(os.path.join(ASSETS, "models", "item", item + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:item/" + item}})

    # sarkıt: çapraz (cross) model
    write_json(os.path.join(ASSETS, "blockstates", "red_ice_icicle.json"), {"variants": {"": {"model": "scpkorku:block/red_ice_icicle"}}})
    write_json(os.path.join(ASSETS, "models", "block", "red_ice_icicle.json"), {
        "parent": "minecraft:block/cross", "render_type": "minecraft:translucent",
        "textures": {"cross": "scpkorku:block/red_ice_icicle"}})
    write_json(os.path.join(ASSETS, "models", "item", "red_ice_icicle.json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:block/red_ice_icicle"}})

    # soğutucu
    write_json(os.path.join(ASSETS, "blockstates", "cooler.json"), {"variants": {
        "facing=north": {"model": "scpkorku:block/cooler"},
        "facing=east": {"model": "scpkorku:block/cooler", "y": 90},
        "facing=south": {"model": "scpkorku:block/cooler", "y": 180},
        "facing=west": {"model": "scpkorku:block/cooler", "y": 270}}})
    write_json(os.path.join(ASSETS, "models", "block", "cooler.json"), {
        "parent": "minecraft:block/orientable",
        "textures": {"top": "scpkorku:block/cooler_top", "front": "scpkorku:block/cooler_front", "side": "scpkorku:block/cooler_side"}})
    write_json(os.path.join(ASSETS, "models", "item", "cooler.json"), {"parent": "scpkorku:block/cooler"})

    d = os.path.join(DATA, "scpkorku")
    write_json(os.path.join(d, "loot_tables", "blocks", "cooler.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "scpkorku:cooler"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    write_json(os.path.join(DATA, "minecraft", "tags", "blocks", "mineable", "pickaxe.json"),
               {"replace": False, "values": ["scpkorku:cooler"]})
    # hasar türü + ölüm mesajı
    write_json(os.path.join(d, "damage_type", "red_ice.json"),
               {"exhaustion": 0.0, "message_id": "scpkorku.red_ice", "scaling": "never", "effects": "freezing"})
    for tag in ("bypasses_armor", "no_knockback"):
        write_json(os.path.join(DATA, "minecraft", "tags", "damage_type", tag + ".json"),
                   {"replace": False, "values": ["scpkorku:red_ice"]})

    # tarifler
    r = os.path.join(d, "recipes")
    write_json(os.path.join(r, "gas_mask.json"), {
        "type": "minecraft:crafting_shaped", "category": "equipment",
        "pattern": ["LIL", "GCG"],
        "key": {"L": {"item": "minecraft:leather"}, "I": {"item": "minecraft:iron_ingot"},
                "G": {"item": "minecraft:glass_pane"}, "C": {"tag": "minecraft:coals"}},
        "result": {"item": "scpkorku:gas_mask"}})
    write_json(os.path.join(r, "hazmat_boots.json"), {
        "type": "minecraft:crafting_shaped", "category": "equipment",
        "pattern": ["L L", "S S"],
        "key": {"L": {"item": "minecraft:leather"}, "S": {"item": "minecraft:slime_ball"}},
        "result": {"item": "scpkorku:hazmat_boots"}})
    write_json(os.path.join(r, "sample_container.json"), {
        "type": "minecraft:crafting_shaped", "category": "misc",
        "pattern": ["GIG", "G G", "GGG"],
        "key": {"G": {"item": "minecraft:glass"}, "I": {"item": "minecraft:iron_ingot"}},
        "result": {"item": "scpkorku:sample_container", "count": 2}})
    write_json(os.path.join(r, "cooler.json"), {
        "type": "minecraft:crafting_shaped", "category": "building",
        "pattern": ["III", "IPI", "IRI"],
        "key": {"I": {"item": "minecraft:iron_ingot"}, "P": {"item": "minecraft:packed_ice"},
                "R": {"item": "minecraft:redstone"}},
        "result": {"item": "scpkorku:cooler"}})

    # dünya oluşumu: yalnızca buzul/kar biyomlarında, mağara girişlerinde (konumu RedIceFeature bulur)
    write_json(os.path.join(d, "worldgen", "configured_feature", "red_ice_patch.json"),
               {"type": "scpkorku:red_ice_patch", "config": {}})
    write_json(os.path.join(d, "worldgen", "placed_feature", "red_ice_patch.json"), {
        "feature": "scpkorku:red_ice_patch",
        "placement": [{"type": "minecraft:rarity_filter", "chance": 6}]})
    write_json(os.path.join(d, "forge", "biome_modifier", "add_red_ice_patch.json"), {
        "type": "forge:add_features",
        "biomes": ["minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga",
                   "minecraft:snowy_slopes", "minecraft:grove", "minecraft:frozen_peaks",
                   "minecraft:jagged_peaks", "minecraft:frozen_river", "minecraft:snowy_beach"],
        "features": "scpkorku:red_ice_patch", "step": "top_layer_modification"})
    print("ok")


if __name__ == "__main__":
    main()
