"""Modun dokularını (PNG) ve JSON dosyalarını üretir.  Çalıştır:  python tools/generate_assets.py"""
import json
import os
import random
import struct
import zlib

import scp1861_interior
import scp1861_textures
import scp469_assets
import scp3000_assets
import scp990_assets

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


# ---------------------------------------------------------------- SCP-575 kemik kalıntısı
BONE_HI, BONE, BONE_SH = (246, 240, 222, 255), (224, 214, 188, 255), (182, 168, 138, 255)
BONE_LINE, BONE_BREAK = (84, 72, 56, 255), (150, 126, 94, 255)


def bone_remains():
    """Yere saçılmış kemik parçaları: kırık bir uzun kemik, parmak kemiği, eklem topuzu, kıymıklar. Arası saydam.
    Cutout ile çizilir: yarı saydam piksel yok. Alt satır boş kalır (halı modelinin kenarları görünmesin).
    # = kemik (dış çizgi ve gölge kendiliğinden), x = kırık uç / delik, , ve : = çizgisiz kırıntı."""
    grid = [
        "................",
        "..#.#......##...",
        ".####.....####..",
        "..###......##...",
        "...###.....##...",
        "....##....####..",
        ".....##.........",
        "......##........",
        ".......##.....,.",
        "........#x......",
        ".,...:...x......",
        ".....##....##...",
        "..####....#x##..",
        ".##....#...##...",
        "................",
        "................",
    ]
    filled = lambda x, y: 0 <= x < 16 and 0 <= y < 16 and grid[y][x] in "#x"
    px = blank(16, 16)
    for y in range(16):
        for x in range(16):
            ch = grid[y][x]
            if ch == "#":  # ışık üstten: üst kenar parlak, alt kenar gölgeli; dikey parçada sol/sağ
                up, dn, lf, rt = (not filled(x, y - 1), not filled(x, y + 1), not filled(x - 1, y), not filled(x + 1, y))
                px[y][x] = (BONE_HI if up and not dn else BONE_SH if dn and not up else
                            BONE_HI if lf and not rt else BONE_SH if rt and not lf else BONE)
            elif ch == "x":
                px[y][x] = BONE_BREAK
            elif ch in ",:":
                px[y][x] = BONE_SH if ch == "," else BONE_HI
            elif any(filled(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[y][x] = BONE_LINE
    return px


def evidence_papers():
    """Yerde ya da masada duran belge (kanıt): sararmış bir dosya kapağı, üstünde yazılı iki kâğıt, köşede kurumuş leke.
    Arası saydam (cutout). F = dosya kapağı, P = kâğıt, - = yazı satırı, r = kırmızı damga, s = leke."""
    grid = [
        "................",
        ".FFFFFFFFFF.....",
        ".FPPPPPPPPPPP...",
        ".FP-------PPP...",
        ".FPPPPPPPPPPP...",
        ".FP--------PP...",
        ".FPPPPPPPPPPPPP.",
        ".FP------PPPPPP.",
        ".FPPPPPP-------.",
        ".FP-----PPPPPPP.",
        ".FFFFFPPP------.",
        "......PPPPPrrPP.",
        "......PP----rPP.",
        "......PPPPPPPPs.",
        "......PPPPPPPss.",
        "................",
    ]
    pal = {"F": (176, 142, 88, 255), "P": (226, 219, 200, 255), "-": (120, 114, 104, 255), "r": (150, 36, 32, 255),
           "s": (96, 56, 40, 255)}
    px = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if grid[y][x] in pal:
                c = pal[grid[y][x]]
                # kâğıt üst üste: alt sayfa biraz daha koyu
                if grid[y][x] == "P" and x >= 13 and y < 6:
                    c = (206, 199, 180, 255)
                px[y][x] = c
    return px


# ---------------------------------------------------------------- SCP-575 kalsiyum sıvası
def calcium_plaster(seed=576):
    """Kireç beyazı sıva: tebeşirimsi, hafif dalgalı lekeler; yay çizen mala izleri ve seyrek gri benekler.
    Kalsitten sıcak ve daha aydınlık (gri lekeleri yok), kemik bloğundan beyaz (sarı oluğu yok). Döşenince birleşir."""
    rnd = random.Random(seed)
    noise = [[rnd.uniform(-1, 1) for _ in range(16)] for _ in range(16)]
    val = [[0.0] * 16 for _ in range(16)]
    for y in range(16):  # yumuşak lekeler: gürültünün kenarları saran bulanığı
        for x in range(16):
            val[y][x] = 10 * sum(noise[(y + j) % 16][(x + i) % 16] for i in (-1, 0, 1) for j in (-1, 0, 1)) / 9
            val[y][x] += rnd.uniform(-2.5, 2.5)
    # mala izleri: hafif yay çizen sürtmeler; üstü parlak, alt kenarı ince gölge (döşeyince taşar, sarar)
    for (x0, length, y0, bend) in ((0, 12, 4, 2.0), (7, 12, 10, -2.0), (-4, 8, 14, 1.0)):
        for i in range(length):
            f = (i / (length - 1)) * 2 - 1
            x, y = (x0 + i) % 16, int(round(y0 + bend * (f * f - 1)))
            edge = 0.5 if i in (0, length - 1) else 1.0  # uçlarda solar
            val[(y - 1) % 16][x] += 6 * edge
            val[y % 16][x] += 10 * edge
            val[(y + 1) % 16][x] -= 19 * edge
            val[(y + 2) % 16][x] -= 5 * edge
    for _ in range(10):  # gri benekler
        x, y = rnd.randrange(16), rnd.randrange(16)
        val[y][x] -= rnd.choice((16, 20, 26))
    for _ in range(3):  # küçük gözenek
        x, y = rnd.randrange(16), rnd.randrange(16)
        val[y][x] -= 40
    clamp = lambda v: max(0, min(255, int(v)))
    return [[(clamp(233 + val[y][x]), clamp(230 + val[y][x]), clamp(221 + val[y][x] * 1.05), 255)
             for x in range(16)] for y in range(16)]


# ---------------------------------------------------------------- Ölüm ekranı (dosya masası)
# Masa, dosya, sekme ve ataç: tools/render_dossier.ps1. Fotoğraflar: tools/prepare_photo.ps1.
LIGHT_STOPS = [(0.0, (255, 238, 208)), (0.30, (226, 190, 142)), (0.56, (126, 90, 54)),
               (0.80, (32, 22, 16)), (1.0, (5, 5, 8))]


def light_map(w=480, h=270):
    """Görünmeyen bir lambanın soluk ışığı. Sahneyle çarpılır: beyaz = aydınlık, siyah = karanlık."""
    rnd = random.Random(1)
    px = blank(w, h)
    for y in range(h):
        for x in range(w):
            dx, dy = (x / (w - 1) - 0.50) / 0.64, (y / (h - 1) - 0.47) / 0.82
            d = min(1.0, (dx * dx + dy * dy) ** 0.5)
            for (d0, c0), (d1, c1) in zip(LIGHT_STOPS, LIGHT_STOPS[1:]):
                if d <= d1:
                    f = (d - d0) / (d1 - d0)
                    n = rnd.random()  # renk basamakları görünmesin
                    px[y][x] = tuple(max(0, min(255, int(c0[i] + (c1[i] - c0[i]) * f + n))) for i in range(3)) + (255,)
                    break
    return px


def soft_shadow(size=64, margin=12):
    """Fotoğrafların altındaki yumuşak gölge."""
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            e = min(1.0, min(x, y, size - 1 - x, size - 1 - y) / margin)
            ex = min(1.0, min(x, size - 1 - x) / margin) * min(1.0, min(y, size - 1 - y) / margin)
            s = min(e, ex)
            px[y][x] = (0, 0, 0, int(165 * s * s * (3 - 2 * s)))
    return px


# ---------------------------------------------------------------- Vaka panosu bloğu
def case_board(size=32, seed=17, notes=True):
    """Duvardaki mantar pano: ahşap çerçeve, iğnelenmiş kağıtlar ve fotoğraflar, aralarında kırmızı ip.
    notes=False: bulunduğu haliyle, üzerinde yalnız karakolun notu."""
    rnd = random.Random(seed)
    px = blank(size, size)
    for y in range(size):
        for x in range(size):
            n = rnd.randint(-14, 14)
            px[y][x] = (150 + n, 108 + n, 66 + n // 2, 255)
            if rnd.random() < 0.08:
                px[y][x] = (104, 70, 40, 255)
            e = min(x, y, size - 1 - x, size - 1 - y)
            if e < 2:
                n = rnd.randint(-6, 6)
                px[y][x] = (74 + n, 46 + n, 26 + n, 255) if e == 0 else (98 + n, 64 + n, 38 + n, 255)
            elif e == 2:
                px[y][x] = tuple(int(c * 0.62) for c in px[y][x][:3]) + (255,)

    def paper(x0, y0, w, h, photo=False):
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                px[y][x] = (222, 212, 188, 255)
                if photo and 0 < x - x0 < w - 1 and 0 < y - y0 < h - 2:
                    px[y][x] = (34 + rnd.randint(0, 22),) * 3 + (255,)
                elif not photo and y - y0 > 1 and (y - y0) % 2 == 0 and 0 < x - x0 < w - 1 and rnd.random() < 0.8:
                    px[y][x] = (112, 102, 88, 255)
            if y0 + h < size - 2:
                px[y0 + h][min(size - 3, x0 + (y - y0) % w)] = (84, 58, 34, 255)

    if not notes:
        paper(12, 10, 9, 10)
        px[10][16] = (228, 60, 48, 255)
        return px
    paper(4, 4, 8, 8, True)
    paper(4, 18, 8, 9, True)
    paper(15, 5, 6, 8)
    paper(16, 17, 7, 9)
    paper(24, 9, 5, 9)

    def rope(x0, y0, x1, y1):
        steps = max(abs(x1 - x0), abs(y1 - y0))
        for i in range(steps + 1):
            px[round(y0 + (y1 - y0) * i / steps)][round(x0 + (x1 - x0) * i / steps)] = (160, 26, 22, 255)

    rope(8, 4, 18, 5)
    rope(8, 4, 19, 17)
    rope(18, 5, 26, 9)
    rope(19, 17, 26, 9)
    for x, y in ((8, 4), (8, 18), (18, 5), (19, 17), (26, 9)):
        px[y][x] = (228, 60, 48, 255)
    return px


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
    write_png(os.path.join(tex, "block", "bone_remains.png"), 16, 16, bone_remains())
    write_png(os.path.join(tex, "block", "calcium_plaster.png"), 16, 16, calcium_plaster())

    # ölüm ekranı (diğer görselleri render_dossier.ps1 ve prepare_photo.ps1 hazırlar)
    gui = os.path.join(tex, "gui", "dossier")
    write_png(os.path.join(gui, "light.png"), 480, 270, light_map())
    write_png(os.path.join(gui, "shadow.png"), 64, 64, soft_shadow())
    for name, oversample in (("typewriter", 16 / 3), ("typewriter_title", 32 / 3)):
        write_json(os.path.join(ASSETS, "font", name + ".json"), {"providers": [
            {"type": "ttf", "file": "scpkorku:courier_prime_bold.ttf", "size": 11.0, "oversample": oversample, "shift": [0.0, 0.0]},
            {"type": "reference", "id": "minecraft:default"}]})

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
               {"replace": False, "values": ["scpkorku:cooler", "scpkorku:calcium_plaster"]})
    # hasar türü + ölüm mesajı
    write_json(os.path.join(d, "damage_type", "red_ice.json"),
               {"exhaustion": 0.0, "message_id": "scpkorku.red_ice", "scaling": "never", "effects": "freezing"})
    write_json(os.path.join(d, "damage_type", "predatory_darkness.json"),
               {"exhaustion": 0.1, "message_id": "scpkorku.predatory_darkness", "scaling": "never"})
    for tag in ("bypasses_armor", "no_knockback"):
        write_json(os.path.join(DATA, "minecraft", "tags", "damage_type", tag + ".json"),
                   {"replace": False, "values": ["scpkorku:red_ice", "scpkorku:scp1861_drown", "scpkorku:scp1861_dissolve", "scpkorku:scp1861_lost", "scpkorku:scp1861_dried", "scpkorku:scp469", "scpkorku:scp3000", "scpkorku:scp3000_raw"]})
    write_json(os.path.join(DATA, "minecraft", "tags", "damage_type", "bypasses_invulnerability.json"),
               {"replace": False, "values": ["scpkorku:scp1861_dissolve", "scpkorku:scp1861_lost", "scpkorku:scp1861_dried", "scpkorku:scp469", "scpkorku:scp3000", "scpkorku:scp3000_raw"]})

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

    red_ice_cave(d)
    scp575(d)
    casefile(tex, d)
    scp1861(tex)
    scp469_assets.generate(ASSETS, DATA, write_png, write_json)
    scp3000_assets.generate(ASSETS, DATA, write_png, write_json)
    scp990_assets.generate(ASSETS, DATA, write_png, write_json)
    print("ok")


def casefile(tex, d):
    """Vaka panosu bloğu ve panonun bulunduğu harap karakol. Pano ekranının görselleri: render_dossier.ps1."""
    write_png(os.path.join(tex, "block", "case_board.png"), 32, 32, case_board())
    write_png(os.path.join(tex, "block", "case_board_empty.png"), 32, 32, case_board(notes=False))
    # kanıt belgesi: sağ tıklanınca okunur; rastgele döner
    write_png(os.path.join(tex, "block", "evidence.png"), 16, 16, evidence_papers())
    write_json(os.path.join(ASSETS, "blockstates", "evidence.json"), {"variants": {"": [
        {"model": "scpkorku:block/evidence", "y": rot} if rot else {"model": "scpkorku:block/evidence"} for rot in (0, 90, 180, 270)]}})
    write_json(os.path.join(ASSETS, "models", "block", "evidence.json"), {
        "parent": "minecraft:block/carpet", "render_type": "minecraft:cutout",
        "textures": {"wool": "scpkorku:block/evidence", "particle": "scpkorku:block/evidence"}})
    write_json(os.path.join(ASSETS, "blockstates", "case_board.json"), {"variants": {
        "facing=%s,notes=%s" % (f, n): dict({"model": "scpkorku:block/case_board" + suffix}, **({"y": y} if y else {}))
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
        for n, suffix in (("true", ""), ("false", "_empty"))}})
    write_json(os.path.join(ASSETS, "models", "block", "case_board_empty.json"), {
        "parent": "scpkorku:block/case_board", "textures": {"board": "scpkorku:block/case_board_empty"}})
    face = {"texture": "#board", "uv": [0, 0, 16, 16]}
    edge = {"texture": "#board", "uv": [0, 0, 16, 1]}
    write_json(os.path.join(ASSETS, "models", "block", "case_board.json"), {
        "parent": "minecraft:block/block",
        "textures": {"board": "scpkorku:block/case_board", "particle": "minecraft:block/spruce_planks"},
        "elements": [{"from": [0, 0, 15], "to": [16, 16, 16], "faces": {
            "north": face, "south": dict(face, cullface="south"),
            "up": edge, "down": edge, "east": dict(edge, rotation=90), "west": dict(edge, rotation=90)}}]})
    write_json(os.path.join(ASSETS, "models", "item", "case_board.json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:block/case_board_empty"}})
    write_json(os.path.join(d, "loot_tables", "blocks", "case_board.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "scpkorku:case_board"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    write_json(os.path.join(DATA, "minecraft", "tags", "blocks", "mineable", "axe.json"),
               {"replace": False, "values": ["scpkorku:case_board"]})

    # Başarımlar: koşulları oyunda kendiliğinden oluşmaz, CaseFiles verir. Muhafaza başarımları alınana dek gizlidir
    # (SCP'nin adını önceden açık etmesin). Yeni dal: listeye (kimlik, simge) ekle, metinleri dil dosyalarına yaz.
    def advancement(name, icon, frame, **extra):
        key = "advancement.scpkorku.case." + name
        out = {"display": dict({"icon": {"item": icon}, "title": {"translate": key}, "description": {"translate": key + ".desc"},
                                "frame": frame}, **extra.pop("display")), "criteria": {"done": {"trigger": "minecraft:impossible"}}}
        write_json(os.path.join(d, "advancements", "case", name + ".json"), dict(extra, **out))
    advancement("root", "scpkorku:case_board", "task", display={
        "background": "minecraft:textures/block/deepslate_tiles.png", "show_toast": False, "announce_to_chat": False})
    for scp, icon in (("scp575", "scpkorku:calcium_plaster"), ("scp469", "scpkorku:anechoic_panel")):
        advancement(scp, icon, "goal", parent="scpkorku:case/root", display={"hidden": True, "announce_to_chat": True})

    # tesis: vaka odasındaki fıçıda tesis defteri (metni dil dosyalarında) ve biraz malzeme
    book = {"title": "Facility log", "author": "\u2588\u2588\u2588\u2588\u2588", "generation": 2,
            "pages": [json.dumps({"translate": "book.scpkorku.facility.%d" % i}) for i in range(1, 6)],
            "display": {"Name": json.dumps({"translate": "book.scpkorku.facility", "italic": False})}}
    snbt = lambda v: ("{" + ",".join(k + ":" + snbt(x) for k, x in v.items()) + "}" if isinstance(v, dict) else
                      "[" + ",".join(map(snbt, v)) + "]" if isinstance(v, list) else
                      str(v) if isinstance(v, int) else "'" + v + "'")
    count = lambda lo, hi: [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    item = lambda name, w, lo, hi: {"type": "minecraft:item", "name": name, "weight": w, "functions": count(lo, hi)}
    log = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:written_book",
                                    "functions": [{"function": "minecraft:set_nbt", "tag": snbt(book)}]}]}
    supplies = [
        {"rolls": 1, "entries": [item("scpkorku:calcium_plaster", 1, 5, 9)]},  # hücrenin gediklerine yetsin
        {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": [ item("minecraft:torch", 3, 2, 6), item("minecraft:bone", 3, 1, 4),
            item("minecraft:bread", 3, 1, 3), item("minecraft:paper", 2, 1, 5), item("minecraft:iron_ingot", 2, 1, 3),
            item("minecraft:redstone", 2, 1, 4), item("minecraft:lantern", 1, 1, 1)]}]
    write_json(os.path.join(d, "loot_tables", "chests", "facility.json"), {"type": "minecraft:chest", "pools": [log] + supplies})
    write_json(os.path.join(d, "loot_tables", "chests", "facility_supplies.json"), {"type": "minecraft:chest", "pools": supplies})
    write_json(os.path.join(d, "worldgen", "structure", "facility.json"), {
        "type": "scpkorku:facility", "biomes": "#scpkorku:has_structure/facility", "step": "top_layer_modification",
        "spawn_overrides": {}, "terrain_adaptation": "beard_thin"})  # en son: yer altına mağara süsü sızmasın
    write_json(os.path.join(d, "worldgen", "structure_set", "facilities.json"), {
        "structures": [{"structure": "scpkorku:facility", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 16, "separation": 8, "salt": 57518610,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 10}}})  # köyün içine kurulmasın
    # vanilla'nın kendi yerleşimi + "tesisin dışında" süzgeci: lav gölü ve zindan binanın içine oluşmasın
    place = lambda kind, **kw: dict({"type": "minecraft:" + kind}, **kw)
    anywhere = place("height_range", height=place("uniform", min_inclusive={"absolute": 0}, max_inclusive={"below_top": 0}))
    outside = {"type": "scpkorku:outside_facility"}
    for name, feature, placement in (
            ("lake_lava_surface", "lake_lava", [place("rarity_filter", chance=200), place("in_square"),
                place("heightmap", heightmap="WORLD_SURFACE_WG"), place("biome"), outside]),
            ("lake_lava_underground", "lake_lava", [place("rarity_filter", chance=9), place("in_square"), anywhere,
                place("environment_scan", direction_of_search="down", max_steps=32, target_condition=place("all_of", predicates=[
                    place("not", predicate=place("matching_blocks", blocks="minecraft:air")),
                    place("inside_world_bounds", offset=[0, -5, 0])])),
                place("surface_relative_threshold_filter", heightmap="OCEAN_FLOOR_WG", max_inclusive=-5), place("biome"), outside]),
            ("monster_room", "monster_room", [place("count", count=10), place("in_square"), anywhere, place("biome"), outside]),
            # komşu chunk'tan taşan jeot ve sarkıt öbekleri de yer altındaki odalara girmesin
            ("amethyst_geode", "amethyst_geode", [place("rarity_filter", chance=24), place("in_square"), place("height_range",
                height=place("uniform", min_inclusive={"above_bottom": 6}, max_inclusive={"absolute": 30})), place("biome"), outside]),
            ("dripstone_cluster", "dripstone_cluster", [place("count", count={"type": "minecraft:uniform", "value": {"min_inclusive": 48, "max_inclusive": 96}}),
                place("in_square"), place("height_range", height=place("uniform", min_inclusive={"above_bottom": 0}, max_inclusive={"absolute": 256})),
                place("biome"), outside]),
            ("large_dripstone", "large_dripstone", [place("count", count={"type": "minecraft:uniform", "value": {"min_inclusive": 10, "max_inclusive": 48}}),
                place("in_square"), place("height_range", height=place("uniform", min_inclusive={"above_bottom": 0}, max_inclusive={"absolute": 256})),
                place("biome"), outside])):
        write_json(os.path.join(DATA, "minecraft", "worldgen", "placed_feature", name + ".json"),
                   {"feature": "minecraft:" + feature, "placement": placement})
    write_json(os.path.join(d, "tags", "worldgen", "biome", "has_structure", "facility.json"), {"replace": False, "values": [
        "#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_hill", "#minecraft:is_savanna", "minecraft:plains",
        "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:meadow", "minecraft:cherry_grove", "minecraft:desert"]})


def scp1861(tex):
    """SCP-1861 (HMS Wintersheimer'ın Mürettebatı): kanlı yağmur, dalgıç, denizaltı."""
    write_png(os.path.join(tex, "environment", "blood_rain.png"), 64, 256, scp1861_textures.blood_rain())
    write_png(os.path.join(tex, "entity", "diver.png"), 256, 256, scp1861_textures.diver())
    for body in ("sailor", "villager"):
        px = getattr(scp1861_textures, "body_" + body)()
        write_png(os.path.join(tex, "entity", "body_" + body + ".png"), len(px[0]), len(px), px)
    write_png(os.path.join(tex, "entity", "submarine.png"), 256, 256, scp1861_textures.submarine())
    write_png(os.path.join(tex, "entity", "remains.png"), 128, 128, scp1861_textures.remains())
    for i in range(4):
        write_png(os.path.join(tex, "particle", "blood_splash_%d.png" % i), 8, 8, scp1861_textures.splash(i))
    write_json(os.path.join(ASSETS, "particles", "blood_splash.json"),
               {"textures": ["scpkorku:blood_splash_%d" % i for i in range(4)]})
    scp1861_interior.generate(ASSETS, DATA, write_png, write_json, from_grid)


def red_ice_cave(d):
    """SCP-009'un doğal oluşumu: karlı biyomların altında kırmızı buz mağarası; yakındaki köy ve iglolarda günlük."""
    write_json(os.path.join(d, "tags", "worldgen", "biome", "has_structure", "red_ice_cave.json"), {"replace": False, "values": [
        "minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga", "minecraft:snowy_slopes",
        "minecraft:grove", "minecraft:frozen_peaks", "minecraft:jagged_peaks"]})
    # En son adımda konur: sonradan gelen maden, lav ya da su kaynağı buzu bozmasın
    write_json(os.path.join(d, "worldgen", "structure", "red_ice_cave.json"), {
        "type": "scpkorku:red_ice_cave", "biomes": "#scpkorku:has_structure/red_ice_cave",
        "spawn_overrides": {}, "step": "top_layer_modification", "terrain_adaptation": "none"})
    # spacing: bu kadar chunk'lık her karede bir aday yer. Köylerin içine açılmaz.
    write_json(os.path.join(d, "worldgen", "structure_set", "red_ice_caves.json"), {
        "structures": [{"structure": "scpkorku:red_ice_cave", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 28, "separation": 12, "salt": 90090009,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 6}}})
    write_json(os.path.join(d, "loot_modifiers", "red_ice_diary.json"), {"type": "scpkorku:red_ice_diary", "conditions": []})
    write_json(os.path.join(DATA, "forge", "loot_modifiers", "global_loot_modifiers.json"),
               {"replace": False, "entries": ["scpkorku:red_ice_diary"]})


def scp575(d):
    """SCP-575 (Yırtıcı Karanlık): kemik kalıntısı ve kalsiyum sıvası blokları, yapı ve ışık etiketleri."""
    # rastgele döndürülür: yan yana birikince aynı kemik deseni tekrar etmesin
    write_json(os.path.join(ASSETS, "blockstates", "bone_remains.json"), {"variants": {"": [
        {"model": "scpkorku:block/bone_remains", "y": rot} if rot else {"model": "scpkorku:block/bone_remains"}
        for rot in (0, 90, 180, 270)]}})
    write_json(os.path.join(ASSETS, "models", "block", "bone_remains.json"), {
        "parent": "minecraft:block/carpet", "render_type": "minecraft:cutout",
        "textures": {"wool": "scpkorku:block/bone_remains", "particle": "scpkorku:block/bone_remains"}})
    write_json(os.path.join(ASSETS, "models", "item", "bone_remains.json"), {"parent": "scpkorku:block/bone_remains"})
    write_json(os.path.join(d, "loot_tables", "blocks", "bone_remains.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:bone_meal"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # kalsiyum sıvası: ucuz kalsiyum bloğu (bir kemik -> 3 kemik tozu -> 24 blok)
    write_json(os.path.join(ASSETS, "blockstates", "calcium_plaster.json"), {"variants": {"": {"model": "scpkorku:block/calcium_plaster"}}})
    write_json(os.path.join(ASSETS, "models", "block", "calcium_plaster.json"), {
        "parent": "minecraft:block/cube_all", "textures": {"all": "scpkorku:block/calcium_plaster"}})
    write_json(os.path.join(ASSETS, "models", "item", "calcium_plaster.json"), {"parent": "scpkorku:block/calcium_plaster"})
    write_json(os.path.join(d, "loot_tables", "blocks", "calcium_plaster.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "scpkorku:calcium_plaster"}],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    for name, filler in (("calcium_plaster", "minecraft:gravel"), ("calcium_plaster_from_cobblestone", "minecraft:cobblestone")):
        write_json(os.path.join(d, "recipes", name + ".json"), {
            "type": "minecraft:crafting_shaped", "category": "building", "group": "scpkorku:calcium_plaster",
            "pattern": ["FFF", "FBF", "FFF"],
            "key": {"F": {"item": filler}, "B": {"item": "minecraft:bone_meal"}},
            "result": {"item": "scpkorku:calcium_plaster", "count": 8}})
    # üstüne basınca kendi sesi (çatırtı) çıksın
    write_json(os.path.join(DATA, "minecraft", "tags", "blocks", "inside_step_sound_blocks.json"),
               {"replace": False, "values": ["scpkorku:bone_remains"]})

    # Sesler (scp575.*) elle yazılan sounds.json'da: vanilla ses olaylarına bağlanır, altyazıları kendine özgü.

    # Ortaya çıktığı yapılar: insan yapıları. Maden ocakları bilerek dışarıda (çok yaygın).
    opt = lambda i: {"id": i, "required": False}
    write_json(os.path.join(d, "tags", "worldgen", "structure", "scp575_haunts.json"), {"replace": False, "values": [
        opt("#minecraft:village"), opt("minecraft:mansion"), opt("minecraft:stronghold"), opt("minecraft:ancient_city"),
        opt("minecraft:igloo"), opt("minecraft:pillager_outpost"), opt("minecraft:trail_ruins"),
        opt("minecraft:desert_pyramid"), opt("minecraft:jungle_pyramid"), opt("minecraft:swamp_hut"),
        opt("scpkorku:facility")]})
    # Kalsiyum: karanlık içinden geçemez, kapanın duvarı olur
    write_json(os.path.join(d, "tags", "blocks", "scp575_calcium.json"), {"replace": False, "values": [
        "minecraft:bone_block", "minecraft:calcite", "scpkorku:calcium_plaster"]})
    # Kararmış ışık: asıl blok BlockEntityRenderer ile karanlık çizilir; model yalnız kırılma parçacığı için
    write_json(os.path.join(ASSETS, "blockstates", "darkened_light.json"), {"variants": {"": {"model": "scpkorku:block/darkened_light"}}})
    write_json(os.path.join(ASSETS, "models", "block", "darkened_light.json"), {"textures": {"particle": "minecraft:block/black_concrete"}})
    write_json(os.path.join(ASSETS, "models", "item", "darkened_light.json"), {"parent": "minecraft:builtin/entity"})
    # Kenardan söndürdüğü ışıklar: zayıflar hep söner (yok olur), güçlüler her denemede %25 ve kırılmaz, kararır
    write_json(os.path.join(d, "tags", "blocks", "scp575_weak_lights.json"), {"replace": False, "values": [
        "minecraft:torch", "minecraft:wall_torch", "minecraft:soul_torch", "minecraft:soul_wall_torch",
        "#minecraft:candles", "minecraft:campfire", "minecraft:soul_campfire", "minecraft:jack_o_lantern"]})
    write_json(os.path.join(d, "tags", "blocks", "scp575_strong_lights.json"), {"replace": False, "values": [
        "minecraft:lantern", "minecraft:soul_lantern", "minecraft:glowstone", "minecraft:sea_lantern",
        "minecraft:shroomlight", "minecraft:ochre_froglight", "minecraft:verdant_froglight",
        "minecraft:pearlescent_froglight", "minecraft:redstone_lamp", "minecraft:end_rod", "minecraft:sea_pickle",
        "minecraft:glow_lichen", "scpkorku:darkened_light"]})


if __name__ == "__main__":
    main()
