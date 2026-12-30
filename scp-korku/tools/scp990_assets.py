"""SCP-990 (Rüya Adam): tepe manzarasının blokları, gökyüzü, 990'ın dokusu ve rüya boyutu. generate_assets.py çağırır."""
import math
import os
import random

from scp1861_textures import rgba

CLEAR = (0, 0, 0, 0)


def lerp(a, b, k):
    return tuple(x + (y - x) * k for x, y in zip(a, b))


def noisy(rnd, c, amount):
    j = 1 + (rnd.random() - 0.5) * amount
    return rgba(tuple(max(0, min(255, v * j)) for v in c[:3]))


# ---------------------------------------------------------------- blok dokuları

WOOD = (112, 74, 52)
WOOD_D = (78, 49, 36)
WOOD_L = (142, 100, 70)
IRON = (44, 46, 48)
IRON_L = (72, 74, 76)
CARVE = (46, 26, 20)

# Bankın sırtına kazınmış kalpler ve harfler (resimdeki gibi), 48 x 8
CARVING = [
    "................................................",
    "....##.##.......#..#......##.##.........#...#...",
    "...#######.....#....#....#..#..#..#.#...#...#...",
    "...#######..#..#....#....#.....#...#....##.##...",
    "....#####..###.#.##.#.....#...#...#.#....#.#....",
    ".....###....#...#..#.......#.#...........#.#....",
    "......#.....................#.............#.....",
    "................................................",
]


def bench_wood(seed=990, carved=False):
    """Eski, boyası dökülmüş tahta: 48 x 16. Üst yarı yüz, alt yarı (kazılı olanda da) düz tahta."""
    rnd = random.Random(seed)
    px = []
    streak = [rnd.random() for _ in range(16)]
    for y in range(16):
        row = []
        for x in range(48):
            grain = streak[y] * 0.5 + 0.5 * math.sin(x * 0.21 + y * 2.3 + math.sin(x * 0.07) * 2)
            c = lerp(WOOD_D, WOOD_L, 0.30 + 0.28 * grain)
            if y % 8 == 7:
                c = lerp(c, WOOD_D, 0.7)
            elif y % 8 == 0:
                c = lerp(c, WOOD_L, 0.4)
            if rnd.random() < 0.05:
                c = lerp(c, (30, 20, 18), 0.5)
            if carved and y < 8 and CARVING[y][x] == "#":
                c = CARVE
            row.append(noisy(rnd, c, 0.12))
        px.append(row)
    return px


def iron(seed=1):
    rnd = random.Random(seed)
    return [[noisy(rnd, (96, 58, 38) if rnd.random() < 0.06 else IRON_L if (x + y) % 9 == 0 else IRON, 0.18) for x in range(16)] for y in range(16)]


def glass_lamp(seed=2):
    rnd = random.Random(seed)
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            d = math.hypot(x - 7.5, y - 8.5) / 10
            row.append(noisy(rnd, lerp((255, 244, 206), (246, 190, 104), min(1, d)), 0.03))
        px.append(row)
    return px


def paper(seed=3):
    """Katlanmış gazete: başlık, sütunlar, karanlık bir fotoğraf."""
    rnd = random.Random(seed)
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            c = (196, 186, 160)
            if y in (1, 2) and 1 <= x <= 14:
                c = (52, 48, 44) if rnd.random() < 0.75 else c
            elif 4 <= y <= 9 and 1 <= x <= 7:
                c = (84, 78, 70) if y < 7 else (58, 54, 50)
            elif y >= 4 and y % 2 == 0 and x not in (0, 8, 15):
                c = (128, 120, 106) if rnd.random() < 0.8 else c
            row.append(noisy(rnd, c, 0.06))
        px.append(row)
    return px


def pavers(seed=4):
    """Parkın eski parke taşları: şaşırtmalı küçük taşlar, aralarında toprak ve yosun."""
    rnd = random.Random(seed)
    tone = {}
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            r = y // 4
            cx = (x + (2 if r % 2 else 0)) % 16 // 4
            if y % 4 == 3 or (x + (2 if r % 2 else 0)) % 4 == 3:
                c = (66, 60, 44) if rnd.random() < 0.7 else (72, 78, 46)
            else:
                base = tone.setdefault((r, cx), rnd.uniform(0.82, 1.12))
                c = tuple(v * base for v in (124, 116, 106))
                if y % 4 == 0:
                    c = lerp(c, (168, 158, 142), 0.25)
            row.append(noisy(rnd, c, 0.08))
        px.append(row)
    return px


def litter(seed=5):
    """Yere dökülmüş kuru yapraklar."""
    rnd = random.Random(seed)
    px = [[CLEAR] * 16 for _ in range(16)]
    for _ in range(15):
        x, y = rnd.randrange(16), rnd.randrange(16)
        c = rnd.choice([(150, 92, 40), (122, 66, 32), (168, 118, 52), (96, 58, 34)])
        for dx, dy in rnd.choice([((0, 0), (1, 0), (0, 1)), ((0, 0), (1, 1), (1, 0)), ((0, 0), (0, 1)), ((0, 0), (1, 0))]):
            px[(y + dy) % 16][(x + dx) % 16] = noisy(rnd, c, 0.25)
    return px


def bin_mesh(seed=6):
    rnd = random.Random(seed)
    return [[noisy(rnd, (52, 66, 54) if x % 4 in (0, 1) else (32, 40, 34), 0.15) if y not in (1, 14) else noisy(rnd, (70, 84, 70), 0.1)
             for x in range(16)] for y in range(16)]


def roof(seed=7):
    """Kiremit: üst üste binen kırmızı-kahve sıralar."""
    rnd = random.Random(seed)
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            shift = 2 if (y // 4) % 2 else 0
            c = lerp((132, 62, 44), (164, 88, 58), rnd.random() * 0.6)
            if y % 4 == 3:
                c = (78, 36, 30)
            elif (x + shift) % 4 == 3:
                c = (100, 48, 36)
            row.append(noisy(rnd, c, 0.12))
        px.append(row)
    return px


FACADES = {
    # ad: (duvar, derz, pencere pervazı, derz düzeni)
    "panel": ((142, 136, 124), (106, 100, 92), (168, 162, 148), "panel"),
    "plaster": ((186, 164, 128), (160, 138, 106), (214, 200, 168), "plaster"),
    "brick": ((122, 74, 58), (86, 54, 46), (160, 132, 108), "brick"),
    "tower": ((58, 60, 66), (40, 42, 48), (86, 88, 94), "tower"),
}


def window_cells(name):
    """Pencerelerin yerleri (x0, x1, y0, y1): kat başına iki pencere; kulede boydan boya cam."""
    if name == "tower":
        return [(1, 7, 3, 13), (9, 15, 3, 13)]
    if name == "plaster":
        return [(3, 6, 4, 11), (10, 13, 4, 11)]
    return [(2, 7, 4, 11), (9, 14, 4, 11)]


def facade(name, seed, windows=True, balcony=False):
    rnd = random.Random(seed)
    wall, joint, frame, kind = FACADES[name]
    cells = window_cells(name) if windows else []
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            c = wall
            if kind == "panel" and (y == 15 or x == 15):
                c = joint
            elif kind == "brick" and (y % 3 == 2 or (x + (3 if (y // 3) % 2 else 0)) % 6 == 5):
                c = joint
            elif kind == "tower" and (x in (0, 8) or y in (0, 1, 14, 15)):
                c = joint if y in (0, 15) else wall
            elif kind == "plaster" and rnd.random() < 0.12:
                c = joint
            if kind == "panel" and rnd.random() < 0.05:
                c = lerp(c, (84, 74, 62), 0.6)  # yağmur izi
            for x0, x1, y0, y1 in cells:
                if x0 - 1 <= x <= x1 and y0 - 1 <= y <= y1:
                    c = frame if kind != "tower" else joint
                if x0 <= x < x1 and y0 <= y < y1:
                    c = lerp((34, 40, 50), (92, 88, 84), max(0, (x - x0 + (y1 - y)) / 14 - 0.15))
                    if kind != "tower" and x == (x0 + x1) // 2:
                        c = frame
            if balcony and y >= 11:
                c = (104, 98, 92) if y == 11 else (78, 92, 96) if x % 3 else (60, 70, 74)
            row.append(noisy(rnd, c, 0.07))
        px.append(row)
    return px


def lit(name, which, seed):
    """Yalnızca yanan pencereler (ışıyan katman). which: 1 sol, 2 sağ, 3 ikisi."""
    rnd = random.Random(seed)
    px = [[CLEAR] * 16 for _ in range(16)]
    for i, (x0, x1, y0, y1) in enumerate(window_cells(name)):
        if not which & (1 << i):
            continue
        warm = rnd.choice([(255, 206, 120), (255, 186, 92), (250, 222, 160)])
        curtain = rnd.random() < 0.5
        for y in range(y0, y1):
            for x in range(x0, x1):
                if name != "tower" and x == (x0 + x1) // 2:
                    continue
                c = lerp(warm, (190, 108, 48), (y - y0) / (y1 - y0) * 0.6)
                if curtain and x in (x0, x1 - 1):
                    c = lerp(c, (150, 60, 40), 0.55)
                px[y][x] = noisy(rnd, c, 0.05)
    return px


def beacon(frames=16):
    """Direk ve bacaların tepesindeki kırmızı uyarı ışığı: ağır ağır yanıp söner."""
    px = []
    for f in range(frames):
        k = max(0.12, math.sin(math.pi * f / frames) ** 3)
        for y in range(16):
            for_row = []
            for x in range(16):
                d = max(abs(x - 7.5), abs(y - 7.5)) / 7.5
                for_row.append(rgba(lerp((70, 8, 6), lerp((255, 70, 40), (190, 20, 14), d), k)))
            px.append(for_row)
    return px


# ---------------------------------------------------------------- gökyüzü

SKY_W, SKY_H = 1024, 320  # 360 derece x (-20 .. 92) derece
ELEV0, ELEV1 = -20.0, 92.0
HAZE = (212, 164, 112)
SUN_AZ = -20.0  # kuzeye göre derece (eksi: batı)


class Noise:
    """Yatayda dikişsiz değer gürültüsü."""

    def __init__(self, seed, cells_x, cells_y):
        rnd = random.Random(seed)
        self.w, self.h = cells_x, cells_y
        self.g = [[rnd.random() for _ in range(cells_x)] for _ in range(cells_y + 2)]

    def row(self, v, width):
        """v satırında (0..h) bütün genişlik."""
        y = min(int(v), self.h)
        f = v - y
        f = f * f * (3 - 2 * f)
        a, b = self.g[y], self.g[y + 1]
        line = [p + (q - p) * f for p, q in zip(a, b)]
        out = []
        for x in range(width):
            u = x * self.w / width
            i = int(u)
            t = u - i
            t = t * t * (3 - 2 * t)
            p, q = line[i], line[(i + 1) % self.w]
            out.append(p + (q - p) * t)
        return out


def _sky_gradient(e):
    stops = [(-20, HAZE), (0, HAZE), (6, (206, 152, 100)), (16, (168, 114, 80)), (32, (112, 78, 64)), (55, (62, 48, 50)), (92, (32, 28, 36))]
    for (a, ca), (b, cb) in zip(stops, stops[1:]):
        if e <= b:
            return lerp(ca, cb, (e - a) / (b - a))
    return stops[-1][1]


BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]


def _quant(c, x, y, step=7):
    d = (BAYER[y % 4][x % 4] / 16 - 0.5) * step
    return tuple(max(0, min(255, int((v + d) / step + 0.5) * step)) for v in c)


def sky():
    """Tozlu bir gün batımı; ufukta puslu tepeler. Resimdeki gibi: aşağısı parlak, yukarısı kahverengi karanlık."""
    ridges = []
    for i, (base, amp, cells, k) in enumerate(((3.6, 2.6, 26, 0.80), (1.6, 2.2, 44, 0.58), (-0.6, 1.8, 70, 0.38))):
        a, b = Noise(40 + i, cells, 1).row(0, SKY_W), Noise(50 + i, cells * 4, 1).row(0, SKY_W)
        ridges.append(([base + amp * (p * 0.75 + q * 0.25) - amp * 0.5 for p, q in zip(a, b)], lerp((58, 40, 40), HAZE, k)))
    px = []
    for y in range(SKY_H):
        e = ELEV1 - (y + 0.5) * (ELEV1 - ELEV0) / SKY_H
        grad = _sky_gradient(e)
        row = []
        for x in range(SKY_W):
            az = (x + 0.5) * 360.0 / SKY_W - 180.0
            d2 = ((az - SUN_AZ) * 0.55) ** 2 + (e - 8) ** 2
            glow = math.exp(-d2 / 520.0)
            c = lerp(grad, (255, 214, 150), glow * 0.75)
            for line, color in ridges:
                if e < line[x]:
                    c = lerp(lerp(color, HAZE, max(0.0, min(1.0, (1.5 - e) / 5.5))), (255, 214, 150), glow * 0.22)
            if e < -4.5:
                c = HAZE
            row.append(_quant(c, x, y) + (255,))
        px.append(row)
    return px


def clouds():
    """Ağır, kirli bulutlar; alt kenarları güneşten kızıl. Ufka yakın sıklaşır, başucunda dağılır. Yatayda döner."""
    octaves = [(Noise(70, 14, 9), 9, 0.52), (Noise(71, 34, 22), 22, 0.27), (Noise(72, 84, 52), 52, 0.14), (Noise(73, 200, 110), 110, 0.07)]
    rows = []
    for y in range(SKY_H + 5):
        total = [0.0] * SKY_W
        for n, cells, k in octaves:
            line = n.row(min(y / SKY_H, 1.0) * cells, SKY_W)
            total = [t + v * k for t, v in zip(total, line)]
        rows.append(total)
    px = []
    for y in range(SKY_H):
        e = ELEV1 - (y + 0.5) * (ELEV1 - ELEV0) / SKY_H
        cover = 0.50 + 0.10 * max(0, (e - 40) / 50) + (0.10 if e < 4 else 0)
        fade = max(0.0, min(1.0, (e - 3) / 7)) * max(0.0, min(1.0, (84 - e) / 22))
        row = []
        for x in range(SKY_W):
            v = rows[y][x]
            thick = (v - cover) * 7
            if thick <= 0 or fade <= 0:
                row.append(CLEAR)
                continue
            under = max(0.0, min(1.0, (v - rows[min(y + 4, SKY_H + 4)][x]) * 16 + 0.25))  # altı açıksa ışık alır
            low = max(0.0, min(1.0, 1 - e / 48))
            c = lerp((74, 54, 52), (44, 36, 42), max(0, min(1, e / 60)))
            c = lerp(c, lerp((158, 88, 60), (244, 170, 104), low), under * (0.35 + 0.55 * low))
            alpha = int(min(1.0, thick) * fade * 5 + 0.5) / 5
            row.append(_quant(c, x, y) + (int(alpha * 225),) if alpha > 0 else CLEAR)
        px.append(row)
    return px


# ---------------------------------------------------------------- 990

SUIT = (50, 48, 54)
SUIT_D = (32, 31, 37)
SUIT_L = (70, 67, 72)
SHIRT = (196, 190, 176)
TIE = (92, 26, 28)
SKIN = (182, 154, 134)
SKIN_D = (122, 96, 84)
HAT = (56, 46, 42)
HAT_L = (76, 64, 56)
BAND = (24, 20, 22)


def man(shade=False, seed=991):
    """990 ve (shade) arkadaki yüzü olmayan karaltısı. 128 x 64; bölgeler DreamManModel ile aynı."""
    rnd = random.Random(seed)
    px = [[CLEAR] * 128 for _ in range(64)]

    def box(u, v, w, h, d, at):
        """Kutu açılımı; at(yüz, x, y) rengi verir. Yüzler: top bottom right front left back."""
        faces = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
                 "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
        for name, (fx, fy, fw, fh) in faces.items():
            for y in range(fh):
                for x in range(fw):
                    c = at(name, x, y)
                    if c is None:
                        continue
                    if shade:
                        c = lerp(c, (10, 9, 12), 0.72)
                    px[fy + y][fx + x] = noisy(rnd, c, 0.07)

    def suit(x, y, k=1.0):
        c = SUIT_L if x % 3 == 1 else SUIT  # ince çizgili kumaş
        return tuple(v * k for v in c)

    def head(f, x, y):
        hair = (44, 36, 32)
        if f == "top":
            return hair
        if f == "bottom":
            return SKIN_D
        if f == "front":
            dark = 0.50 if y < 3 else 0.62 if y == 3 else 0.74 if y == 4 else 0.92 if y == 5 else 1.0
            c = tuple(v * dark for v in SKIN)
            if shade:
                return (26, 24, 28)
            if y == 3 and x in (1, 2, 5, 6):
                c = (52, 38, 34)  # kaş
            if y == 4 and x in (1, 2, 5, 6):
                c = (20, 16, 18)  # göz çukuru
            if x in (3, 4) and y == 5:
                c = lerp(SKIN, (214, 184, 160), 0.6) if x == 3 else SKIN_D  # burun
            if y == 6 and 2 <= x <= 5:
                c = (104, 70, 64)
            if y == 7:
                c = lerp(SKIN, SKIN_D, 0.45)
            if x in (0, 7) and y >= 4:
                c = lerp(c, SKIN_D, 0.5)
            return c
        if f == "back":
            return hair if y < 6 else SKIN_D
        side = 7 - x if f == "right" else x  # 0: yüze yakın
        if y < 4 or (y < 6 and side > 3):
            return hair
        if y in (4, 5) and side == 3:
            return lerp(SKIN, SKIN_D, 0.7)  # kulak
        return lerp(SKIN, SKIN_D, 0.4)

    def body(f, x, y):
        if f == "front":
            half = abs(x - 3.5)
            if half < 1 and y < 8:
                return TIE if y > 0 else (118, 36, 36)
            if half < 2.2 - y * 0.22 and y < 8:
                return SHIRT
            if half < 3.4 - y * 0.24 and y < 8:
                return SUIT_D  # yaka
            if y in (8, 10) and x == 4:
                return (120, 108, 92)  # düğme
            if x == 6 and y == 3:
                return SHIRT  # mendil
        if f == "top":
            return SHIRT if 2 <= x <= 5 and y >= 2 else SUIT
        return suit(x, y, 0.9 if f in ("left", "right") else 1.0)

    def limb(f, x, y):
        return suit(x, y, 0.92 if f in ("left", "right") else 1.0) if f not in ("top", "bottom") else SUIT_D

    def forearm(f, x, y):
        if f == "bottom" or y >= 5:
            return SKIN if x % 2 else lerp(SKIN, SKIN_D, 0.35)
        if y == 4:
            return SHIRT
        return limb(f, x, y)

    def shoe(f, x, y):
        return (64, 44, 36) if f == "top" and y < 2 else (30, 22, 20)

    def felt(f, x, y):
        edge = f == "top" and (x in (0, 12) or y in (0, 12))
        return HAT_L if edge or rnd.random() < 0.10 else HAT

    def crown(f, x, y):
        if f in ("top", "bottom"):
            return SUIT_D if x == 4 and 1 < y < 7 else HAT  # tepesindeki çukur
        return BAND if y >= 3 else HAT_L if y == 0 else HAT

    box(0, 0, 8, 8, 8, head)
    box(0, 16, 13, 1, 13, felt)
    box(0, 30, 9, 5, 9, crown)
    box(64, 0, 8, 12, 4, body)
    box(64, 16, 8, 6, 4, lambda f, x, y: None if f in ("top", "bottom") else SUIT_D if f == "front" and x in (3, 4) else suit(x, y))
    box(96, 0, 4, 6, 4, limb)
    box(112, 0, 4, 6, 4, forearm)
    box(96, 12, 4, 6, 4, limb)
    box(112, 12, 4, 6, 4, limb)
    box(96, 24, 4, 2, 6, shoe)
    box(36, 32, 1, 1, 3, lambda f, x, y: (206, 200, 186))  # sigara
    box(36, 38, 4, 1, 1, lambda f, x, y: (16, 8, 10))  # açılan ağız
    return px


def eyes():
    """Şapkanın gölgesinde iki soluk nokta (ışıyan katman)."""
    px = [[CLEAR] * 128 for _ in range(64)]
    px[12][8 + 2] = px[12][8 + 5] = (232, 236, 240, 255)
    return px


# ---------------------------------------------------------------- modeller

SIDES = ("north", "south", "west", "east", "up", "down")


def cube(x0, y0, z0, x1, y1, z1, tex, uv=None, faces=SIDES, glow=False):
    """Kutu; uv verilmezse kendi konumundan alınır (0-16 arasına sarılır)."""
    out = {}
    for f in faces:
        if uv and f in uv:
            box = uv[f]
        else:
            w = {"north": x1 - x0, "south": x1 - x0, "west": z1 - z0, "east": z1 - z0}.get(f, x1 - x0)
            h = z1 - z0 if f in ("up", "down") else y1 - y0
            u = (z0 if f in ("west", "east") else x0) % 16
            v = z0 % 16 if f in ("up", "down") else (16 - y1) % 16
            u, v = min(u, max(0, 16 - w)), min(v, max(0, 16 - h))
            box = [u, v, min(16, u + w), min(16, v + h)]
        out[f] = {"uv": [round(b, 3) for b in box], "texture": tex}
    e = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": out}
    if glow:
        e["shade"] = False
        e["forge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
    return e


def bench_part(part):
    """Kuzeye bakan bankın üçte biri (0 batı ucu, 1 orta, 2 doğu ucu). Tahtaların dokusu üç parçaya yayılır."""
    u0, u1 = part * 16 / 3, (part + 1) * 16 / 3
    els = []

    def plank(y0, z0, y1, z1, tex, v0):
        long = [u0, v0, u1, v0 + 8]
        flip = [16 - u1, v0, 16 - u0, v0 + 8]
        els.append(cube(0, y0, z0, 16, y1, z1, tex, {"north": flip, "south": long, "up": long, "down": long,
                                                    "west": [0, v0, 1, v0 + 8], "east": [15, v0, 16, v0 + 8]}))

    for z in (1.5, 5.25, 9.0):
        plank(7.5, z, 8.5, z + 3.25, "#wood", 8)
    plank(10.5, 13.5, 14.5, 14.75, "#carved", 0)
    plank(15.5, 13.9, 19.5, 15.1, "#wood", 0)
    if part != 1:
        x = 1.5 if part == 0 else 12.5
        els += [cube(x, 0, 2, x + 2, 7.5, 3.5, "#iron"), cube(x, 0, 12.5, x + 2, 19, 14, "#iron"),
                cube(x, 6.5, 2, x + 2, 7.5, 13.5, "#iron"), cube(x, 0, 1, x + 2, 1, 5, "#iron"), cube(x, 0, 11.5, x + 2, 1, 15.5, "#iron"),
                cube(x, 12, 2.5, x + 2, 13, 13.5, "#iron"), cube(x + 0.25, 8.5, 2.5, x + 1.75, 12, 3.75, "#iron")]
    else:
        # iki kişinin arasında unutulmuş bir gazete
        els.append(cube(7.5, 8.5, 4, 14, 9.0, 11.5, "#paper", {"up": [0, 0, 16, 16], "down": [0, 0, 16, 16]}))
        els.append(cube(8, 9.0, 4.3, 13.6, 9.3, 11, "#paper", {"up": [0, 0, 16, 16]}))
    return {"textures": {"wood": "scpkorku:block/dream_bench", "carved": "scpkorku:block/dream_bench_carved", "iron": "scpkorku:block/dream_iron",
                         "paper": "scpkorku:block/dream_paper", "particle": "scpkorku:block/dream_bench"}, "elements": els}


def lamp_part(part):
    els = []
    if part == 0:
        els = [cube(5, 0, 5, 11, 2, 11, "#iron"), cube(6, 2, 6, 10, 6, 10, "#iron"), cube(7, 6, 7, 9, 16, 9, "#iron")]
    elif part == 1:
        els = [cube(7, 0, 7, 9, 16, 9, "#iron"), cube(6.5, 11, 6.5, 9.5, 12, 9.5, "#iron")]
    else:
        els = [cube(7, 0, 7, 9, 3, 9, "#iron"), cube(5.5, 3, 5.5, 10.5, 4, 10.5, "#iron"),
               cube(6, 4, 6, 10, 10, 10, "#glass", glow=True),
               cube(4.5, 10, 4.5, 11.5, 11, 11.5, "#iron"), cube(6, 11, 6, 10, 12.5, 10, "#iron"), cube(7.5, 12.5, 7.5, 8.5, 14, 8.5, "#iron")]
        for x, z in ((5.5, 5.5), (10, 5.5), (5.5, 10), (10, 10)):
            els.append(cube(x, 4, z, x + 0.5, 10, z + 0.5, "#iron"))
    return {"textures": {"iron": "scpkorku:block/dream_iron", "glass": "scpkorku:block/dream_lamp", "particle": "scpkorku:block/dream_iron"},
            "elements": els}


def rail():
    """Uçurumun kenarındaki alçak demir korkuluk; doğu-batı yönünde uzanır."""
    els = [cube(0, 13, 7.25, 16, 14, 8.75, "#iron"), cube(0, 4, 7.5, 16, 5, 8.5, "#iron"), cube(7, 0, 7, 9, 15.5, 9, "#iron")]
    els += [cube(x, 5, 7.75, x + 0.75, 13, 8.5, "#iron") for x in (1.5, 4.25, 11, 13.75)]
    return {"textures": {"iron": "scpkorku:block/dream_iron", "particle": "scpkorku:block/dream_iron"}, "elements": els}


def bin_model():
    return {"textures": {"mesh": "scpkorku:block/dream_bin", "iron": "scpkorku:block/dream_iron", "particle": "scpkorku:block/dream_bin"},
            "elements": [cube(4, 1, 4, 12, 12, 12, "#mesh"), cube(3.5, 12, 3.5, 12.5, 13, 12.5, "#iron"), cube(7, 0, 12, 9, 15, 13, "#iron")]}


def facade_model(name, look):
    """Bakış (look): 0 karanlık, 1-3 yanan pencereler, 4 sağır duvar, 5 balkon."""
    tex = {"wall": "scpkorku:block/dream_%s%s" % (name, {4: "_blank", 5: "_balcony"}.get(look, "")),
           "end": "scpkorku:block/dream_%s_blank" % name, "particle": "#wall"}
    sides = ("north", "south", "west", "east")
    full = {f: {"uv": [0, 0, 16, 16], "texture": "#wall" if f in sides else "#end", "cullface": f} for f in SIDES}
    model = {"parent": "minecraft:block/block", "textures": tex, "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": full}]}
    if 1 <= look <= 3:
        tex["lit"] = "scpkorku:block/dream_%s_lit%d" % (name, look)
        model["render_type"] = "minecraft:cutout_mipped"
        model["elements"].append({"from": [0, 0, 0], "to": [16, 16, 16], "shade": False,
                                  "forge_data": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False},
                                  "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#lit", "cullface": f} for f in sides}})
    return model


def generate(assets, data, write_png, write_json):
    tex = os.path.join(assets, "textures")

    def block(name, px):
        write_png(os.path.join(tex, "block", name + ".png"), len(px[0]), len(px), px)

    block("dream_bench", bench_wood())
    block("dream_bench_carved", bench_wood(seed=992, carved=True))
    block("dream_iron", iron())
    block("dream_lamp", glass_lamp())
    block("dream_paper", paper())
    block("dream_path", pavers())
    block("dream_litter", litter())
    block("dream_bin", bin_mesh())
    block("dream_roof", roof())
    block("dream_beacon", beacon())
    write_json(os.path.join(tex, "block", "dream_beacon.png.mcmeta"), {"animation": {"frametime": 3, "interpolate": True}})
    for i, name in enumerate(FACADES):
        block("dream_" + name, facade(name, 20 + i))
        block("dream_%s_blank" % name, facade(name, 30 + i, windows=False))
        block("dream_%s_balcony" % name, facade(name, 20 + i, balcony=True))
        for which in (1, 2, 3):
            block("dream_%s_lit%d" % (name, which), lit(name, which, 40 + i * 4 + which))
    env = os.path.join(tex, "environment")
    write_png(os.path.join(env, "dream_sky.png"), SKY_W, SKY_H, sky())
    write_png(os.path.join(env, "dream_clouds.png"), SKY_W, SKY_H, clouds())
    write_png(os.path.join(tex, "entity", "scp990.png"), 128, 64, man())
    write_png(os.path.join(tex, "entity", "scp990_shade.png"), 128, 64, man(shade=True))
    write_png(os.path.join(tex, "entity", "scp990_eyes.png"), 128, 64, eyes())

    def model(name, m):
        write_json(os.path.join(assets, "models", "block", name + ".json"), m)

    def states(name, variants):
        write_json(os.path.join(assets, "blockstates", name + ".json"), {"variants": variants})

    ref = lambda n, **k: dict({"model": "scpkorku:block/" + n}, **k)
    for part in range(3):
        model("dream_bench_%d" % part, bench_part(part))
        model("dream_lamp_%d" % part, lamp_part(part))
    states("dream_bench", {"part=%d" % p: ref("dream_bench_%d" % p) for p in range(3)})
    states("dream_lamp", {"part=%d" % p: ref("dream_lamp_%d" % p) for p in range(3)})
    model("dream_rail", rail())
    states("dream_rail", {"": ref("dream_rail")})
    model("dream_bin", bin_model())
    states("dream_bin", {"": ref("dream_bin")})
    model("dream_path", {"parent": "minecraft:block/cube_all", "textures": {"all": "scpkorku:block/dream_path"}})
    states("dream_path", {"": ref("dream_path")})
    model("dream_beacon", {"textures": {"all": "scpkorku:block/dream_beacon", "particle": "#all"}, "elements": [cube(4, 0, 4, 12, 9, 12, "#all", glow=True)]})
    states("dream_beacon", {"": ref("dream_beacon")})
    model("dream_litter", {"render_type": "minecraft:cutout", "ambientocclusion": False,
                           "textures": {"all": "scpkorku:block/dream_litter", "particle": "#all"},
                           "elements": [{"from": [0, 0.3, 0], "to": [16, 0.3, 16], "faces": {
                               "up": {"uv": [0, 0, 16, 16], "texture": "#all"}, "down": {"uv": [0, 0, 16, 16], "texture": "#all"}}}]})
    states("dream_litter", {"": [ref("dream_litter", y=r) if r else ref("dream_litter") for r in (0, 90, 180, 270)]})
    model("dream_roof", {"parent": "minecraft:block/stairs", "textures": {k: "scpkorku:block/dream_roof" for k in ("bottom", "top", "side")}})
    states("dream_roof", {"facing=" + f: ref("dream_roof", y=r, uvlock=True) if r else ref("dream_roof")
                          for f, r in (("east", 0), ("south", 90), ("west", 180), ("north", 270))})
    for name in FACADES:
        for look in range(6):
            model("dream_%s_%d" % (name, look), facade_model(name, look))
        states("dream_" + name, {"look=%d" % l: ref("dream_%s_%d" % (name, l)) for l in range(6)})

    d = os.path.join(data, "scpkorku")
    write_json(os.path.join(d, "dimension_type", "scp990_dream.json"), {
        "ambient_light": 0.0, "bed_works": False, "coordinate_scale": 1.0, "effects": "scpkorku:scp990_dream", "fixed_time": 12000,
        "has_ceiling": False, "has_raids": False, "has_skylight": True, "height": 192, "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 192, "min_y": 0, "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0, "natural": False,
        "piglin_safe": False, "respawn_anchor_works": False, "ultrawarm": False})
    # Tepeyi ve şehri DreamGenerator kurar (bkz. Overlook).
    write_json(os.path.join(d, "dimension", "scp990_dream.json"), {
        "type": "scpkorku:scp990_dream",
        "generator": {"type": "scpkorku:scp990_dream", "biome_source": {"type": "minecraft:fixed", "biome": "scpkorku:scp990_dream"}}})
    write_json(os.path.join(d, "worldgen", "biome", "scp990_dream.json"), {
        "carvers": {}, "downfall": 0.0, "features": [], "has_precipitation": False, "spawn_costs": {}, "spawners": {}, "temperature": 0.8,
        "effects": {"fog_color": 0xD4A470, "sky_color": 0xA87250, "water_color": 0x6A5A48, "water_fog_color": 0x3A3028,
                    "grass_color": 0x8A7A40, "foliage_color": 0x7E5E30}})
