"""SCP-3000'in anılarının dekoru: eşyalar (memory_prop) ve duvar, zemin kaplamaları (memory_wall).
scp3000_assets.py çağırır. Adlar scp3000/MemoryPropBlock.Kind ve MemoryWallBlock.Kind ile aynı.
Eşyanın önü kuzeye (-z) bakar; duvara asılanların arkası z = 16'dadır. Bir model en çok -16..32 arasında olabilir."""
import os
import random

N = 32


def tex(fn, seed, w=N, h=N, grain=0.04):
    rnd = random.Random(seed)
    out = []
    for y in range(h):
        row = []
        for x in range(w):
            c = fn(x, y, rnd)
            if c is None:
                row.append((0, 0, 0, 0))
                continue
            k = rnd.uniform(1 - grain, 1 + grain)
            row.append((*(max(0, min(255, int(v * k))) for v in c[:3]), 255))
        out.append(row)
    return out


def m(c, k):
    return tuple(v * k for v in c)


def lerp(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def wood(c, seed, planks=0):
    rnd = random.Random(seed)
    lines = [rnd.uniform(0.86, 1.1) for _ in range(N)]
    shift = [rnd.randrange(N) for _ in range(8)]

    def at(x, y, r):
        k = lines[(y + (1 if (x + shift[y // 8 % 8]) % 17 < 5 else 0)) % N]
        if planks:
            if y % planks == 0:
                k *= 0.66
            if (x + shift[y // planks % 8]) % N == 0:
                k *= 0.7
            k *= 0.94 + 0.05 * (y // planks % 3)
        return m(c, k)
    return at


def cloth(c, fold=0):
    return lambda x, y, r: m(c, (0.982 if (x + y) % 2 else 1.012) * (1 if not fold else 0.78 + 0.3 * abs(((x % fold) / fold) * 2 - 1)))


def metal(c):
    return lambda x, y, r: m(c, 1.18 if x % 16 == 5 else 0.96 + 0.03 * (y % 3))


def damask(base, ink):
    def at(x, y, r):
        u, v = x % 16 - 7.5, (y + (8 if x // 16 % 2 else 0)) % 16 - 7.5
        a = abs(u)
        motif = a + abs(v) * 0.7 < 5 and (a + abs(v)) % 3 < 1.6 or a < 1 and abs(v) < 7
        return ink if motif else m(base, 0.97 if x % 2 else 1.0)
    return at


def stripes(a, b, thin):
    return lambda x, y, r: thin if x % 16 in (0, 7) else a if x % 16 < 8 else b


def tiles(c, n, grout, alt=None):
    def at(x, y, r):
        if x % n == 0 or y % n == 0:
            return grout
        base = alt if alt and (x // n + y // n) % 2 else c
        return m(base, 1.07 if x % n == 1 or y % n == 1 else 0.93 if x % n == n - 1 or y % n == n - 1 else 1.0)
    return at


def parquet(c):
    def at(x, y, r):
        bx, by = x // 16, y // 16
        across = (bx + by) % 2
        i, j = (y % 16, x % 16) if across else (x % 16, y % 16)
        k = (0.9, 1.04, 0.97, 1.1)[i // 4 % 4] * (0.72 if i % 4 == 0 or j == 0 else 1.0)
        return m(c, k * (0.97 if (j * 3 + i) % 5 == 0 else 1.0))
    return at


def rug(field, border, ink):
    """96 x 96."""
    def at(x, y, r):
        if y in (0, 1, 94, 95) and x % 3 == 0:
            return m(ink, 1.1)          # saçak
        a, b = min(x, 95 - x), min(y, 95 - y)
        e = min(a, b) // 2
        if e < 1:
            return m(border, 0.8)
        if e < 5:
            return ink if (x + y) % 4 == 0 else border
        if e < 6:
            return ink
        d = abs(x - 47.5) + abs(y - 47.5)
        if d < 26:
            return border if d % 8 < 4 else ink if d % 8 < 6 else field
        return ink if (a % 12 - 5) ** 2 + (b % 12 - 5) ** 2 < 5 else m(border, 1.2) if (a + b) % 24 == 0 else field
    return at


def kilim(a, b, c):
    def at(x, y, r):
        d = abs((x % 16) - 7.5) + abs((y % 16) - 7.5)
        return a if d < 3 else b if d < 6 else c if d < 8 else m(a, 0.7)
    return at


def board(x, y, r):
    """Kara tahta: tebeşir izleri, silinmiş yazılar. 96 x 64."""
    c = lerp((38, 62, 52), (70, 92, 82), max(0, 0.45 - 0.02 * abs((x * 0.4 + y) % 40 - 20)) * 0.9)
    for line, (y0, x0, x1) in enumerate(((12, 10, 56), (22, 10, 70), (32, 10, 48), (44, 58, 86))):
        if x0 <= x < x1 and (x // 9) % 4 != 3:
            wave = y0 + ((x * 7 + line * 5) % 5) - 2
            if y in (wave, wave + (x % 3 == 0)):
                return (222, 226, 214)
        if line == 1 and y == 27 and 10 <= x < 66:
            return (170, 184, 172)
    return c


def world_map(x, y, r):
    if x < 2 or y < 2 or x > 93 or y > 61:
        return (92, 66, 44)
    land = [(22, 20, 11, 9), (30, 42, 6, 11), (52, 18, 9, 7), (54, 36, 8, 11), (70, 20, 15, 10), (80, 46, 7, 5)]
    for cx, cy, rx, ry in land:
        q = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((x * 13 + y * 7) % 10) * 0.03
        if q < 1:
            return ((186, 158, 98), (168, 142, 92), (150, 150, 96))[(cx + x // 6) % 3]
    return (150, 134, 104) if x % 16 == 0 or y % 16 == 0 else (152, 170, 164)


def clock(x, y, r):
    d = ((x - 15.5) ** 2 + (y - 15.5) ** 2) ** 0.5
    if d > 15.5:
        return None
    if d > 13:
        return (74, 50, 34)
    if 10.5 < d < 12.5 and (abs(x - 15.5) < 1 or abs(y - 15.5) < 1):
        return (30, 26, 24)
    if abs(x - 15.5) < 1 and 5 < y < 16 or abs(y - 15.5 - (x - 15.5) * 0.4) < 0.9 and 15 < x < 23:
        return (28, 24, 24)
    return (236, 228, 206)


def portrait(x, y, r):
    """Çerçevede yüzü silinmiş biri."""
    if x < 3 or y < 3 or x > 28 or y > 28:
        return (150, 112, 58) if (x + y) % 3 else (110, 78, 40)
    if ((x - 15.5) / 5.2) ** 2 + ((y - 13) / 6.5) ** 2 < 1:
        return lerp((206, 176, 146), (168, 138, 112), abs(x - 14) / 7)
    if y > 18 and abs(x - 15.5) < 4 + (y - 18) * 0.9:
        return (52, 42, 40)
    return lerp((96, 84, 62), (58, 50, 40), y / 32)


def screen(x, y, r):
    if x < 2 or y < 2 or x > 29 or y > 29:
        return (52, 58, 56)
    beat = 15 + {8: -3, 9: -9, 10: 7, 11: -2, 21: -3, 22: -9, 23: 7, 24: -2}.get(x, 0)
    return (120, 240, 150) if abs(y - beat) < 1.6 else (12, 34, 22) if x % 5 and y % 5 else (20, 50, 34)


def radio(x, y, r):
    if x < 1 or y < 1 or x > 30 or y > 30:
        return (72, 44, 26)
    if y < 20 and 3 < x < 28 and y > 3:
        return (150, 122, 78) if (x + y) % 2 else (112, 88, 54)
    if 22 <= y <= 24 and 4 < x < 27:
        return (244, 214, 130) if x % 4 else (120, 80, 40)
    if y in (27, 28, 29) and x in (6, 7, 8, 23, 24, 25):
        return (210, 180, 110)
    return (112, 70, 40)


def flowers(petal, heart):
    """Yaprakların arasına serpilmiş, üst üste binen güller; doku kenarında kesilmeden tekrarlar."""
    rnd = random.Random(str(petal))
    buds = [(rnd.randrange(N), rnd.randrange(N), rnd.uniform(2.6, 4.4), rnd.uniform(0.86, 1.06)) for _ in range(26)]

    def at(x, y, r):
        out = m((70, 92, 52), 0.72 + 0.09 * ((x * 5 + y * 3) % 7))
        for bx, by, size, k in buds:
            u, v = min(abs(x - bx), N - abs(x - bx)), min(abs(y - by), N - abs(y - by))
            d = (u * u + v * v) ** 0.5
            if d < size:
                out = heart if d < 0.9 else m(petal, k * (0.72 if d > size - 0.9 else 0.9 if int(d) % 2 else 1.06))
        return out
    return at


def leaves(x, y, r):
    k = (x * 5 + y * 3) % 7
    return m((78, 100, 56), 0.72 + 0.09 * k)


def books(x, y, r):
    if y % 16 in (0, 1):
        return (86, 58, 36)
    b = x // 4
    c = ((126, 44, 38), (52, 74, 96), (150, 122, 70), (62, 84, 56), (92, 58, 84), (178, 160, 126), (44, 42, 50), (140, 82, 46))[(b * 5 + y // 16 * 3) % 8]
    if y % 16 < 3 + b % 3:
        return (40, 28, 20)
    return m(c, 0.75 if x % 4 == 3 else 1.25 if y % 16 in (6, 12) else 1.0)


def food(x, y, r):
    return ((170, 104, 52), (196, 150, 74), (120, 60, 36), (96, 116, 52))[(x // 3 + y // 3 * 2) % 4]


def lace(x, y, r):
    if y > 24 and (x % 8 - 3.5) ** 2 + (y - 24) ** 2 > 22:
        return None
    return None if (x % 4 == 1 and y % 4 == 1 and y > 14) else (236, 230, 214)


def window_glow(x, y, r):
    return lerp((255, 248, 222), (238, 220, 176), y / 32)


def night(x, y, r):
    return (200, 204, 214) if r.random() < 0.006 else lerp((18, 22, 38), (30, 34, 52), y / 32)


def snowy_window(x, y, r):
    """Gece, dışarıda kar."""
    pile = 24 + (x * 7 % 5 > 2) + abs(x - 16) // -6
    if y > pile:
        return (206, 214, 228)
    return (188, 198, 216) if r.random() < 0.045 else lerp((26, 32, 54), (52, 60, 88), y / 32)


def ember(x, y, r):
    return (255, 178, 70) if r.random() < 0.3 else (224, 96, 30) if (x // 3 + y // 2) % 2 else (120, 34, 18)


# malzeme -> (çizim, genişlik, yükseklik)
MATERIALS = {
    "wood_light": wood((186, 142, 92), 1), "wood": wood((132, 88, 54), 2), "wood_dark": wood((82, 52, 36), 3), "wood_red": wood((116, 56, 38), 4),
    "wood_white": wood((226, 218, 200), 5), "iron": metal((58, 58, 62)), "steel": metal((168, 174, 178)), "brass": metal((186, 146, 72)),
    "enamel": lambda x, y, r: (232, 232, 224), "green_paint": lambda x, y, r: m((108, 132, 112), 0.9 if y % 16 == 0 else 1), "black": lambda x, y, r: (26, 24, 26),
    "white_cloth": cloth((236, 230, 216)), "sheet": cloth((226, 230, 228), 16), "blanket": cloth((142, 160, 164), 16), "cream_drape": cloth((226, 208, 170), 8),
    "rose_drape": cloth((186, 128, 120), 8), "red_velvet": cloth((132, 26, 32), 8), "red_plush": cloth((140, 34, 38)), "green_plush": cloth((62, 88, 66)),
    "hospital_drape": cloth((170, 196, 186), 8), "satin": cloth((236, 226, 210), 8), "stripe_red": stripes((206, 74, 58), (236, 226, 204), (206, 74, 58)),
    "stripe_blue": stripes((96, 134, 156), (236, 228, 208), (96, 134, 156)), "kilim": kilim((168, 54, 42), (214, 180, 116), (52, 66, 88)),
    "leather": lambda x, y, r: m((122, 78, 46), 0.7 if y % 16 in (0, 15) else 1.0), "paper": lambda x, y, r: (120, 112, 100) if y % 4 == 2 and 3 < x < 28 else (236, 230, 212),
    "porcelain": lambda x, y, r: (92, 116, 150) if min(x % 16, 15 - x % 16, y % 16, 15 - y % 16) == 1 else (240, 238, 230), "food": food, "cream": lambda x, y, r: (246, 236, 216) if y % 8 else (232, 190, 178),
    "glow": lambda x, y, r: (255, 232, 176), "flame": lambda x, y, r: (255, 214, 110) if y > 10 else (255, 160, 60), "white_glow": lambda x, y, r: (250, 252, 246),
    "roses_white": flowers((238, 232, 218), (222, 196, 120)), "roses_red": flowers((168, 40, 48), (92, 18, 26)), "leaves": leaves, "books": books, "lace": lace,
    "glass": lambda x, y, r: (226, 238, 234) if x in (0, 1, 30, 31) or y in (0, 1, 30, 31) or 0 <= x - (24 - y) < 4 else None, "patchwork": lambda x, y, r: m(((206, 158, 150), (150, 174, 184), (226, 214, 186), (176, 188, 150))[(x // 8 * 3 + y // 8) % 4], 0.8 if x % 8 == 0 or y % 8 == 0 else 1.0),
    "paint_white": lambda x, y, r: m((236, 230, 216), 0.985 + 0.02 * (y % 5 == 0)), "roast": lambda x, y, r: m((158, 92, 46), 0.8 if (x + y * 2) % 9 == 0 else 1.0 + 0.12 * (y % 7 == 2)), "greens": lambda x, y, r: (104, 132, 62) if (x // 2 + y // 2) % 2 else (84, 112, 50), "potato": lambda x, y, r: m((222, 184, 108), 0.92 if (x + y) % 5 == 0 else 1.0), "wine": lambda x, y, r: (120, 24, 38), "sand": lambda x, y, r: (222, 204, 156), "teddy": cloth((160, 112, 66)),
    "toy_red": lambda x, y, r: (198, 72, 58), "toy_blue": lambda x, y, r: (88, 128, 160), "toy_yellow": lambda x, y, r: (226, 186, 90), "bone": lambda x, y, r: (222, 212, 190),
    "clock": clock, "portrait": portrait, "screen": screen, "radio": radio, "ember": ember, "window_glow": window_glow, "night": night, "snowy": snowy_window,
    "board": (board, 96, 64), "map": (world_map, 96, 64),
    "rug_red": (rug((142, 40, 38), (92, 30, 34), (214, 178, 112)), 96, 96), "rug_blue": (rug((62, 84, 104), (44, 54, 76), (216, 196, 146)), 96, 96),
}
FULL = {"clock", "portrait", "screen", "radio", "ember", "window_glow", "night", "snowy", "board", "map", "lace", "glass", "rug_red", "rug_blue"}   # her yüzde dokunun tamamı

WALLS = {
    "bookcase": books,
    "wallpaper_green": damask((142, 156, 122), (116, 132, 100)), "wallpaper_rose": damask((206, 172, 150), (182, 138, 120)),
    "wallpaper_blue": stripes((168, 186, 190), (190, 204, 202), (222, 214, 190)), "wallpaper_ochre": damask((198, 164, 108), (170, 130, 78)),
    "wainscot": lambda x, y, r: m((226, 216, 194), 0.72 if y in (0, 3, 28) or x % 16 in (0, 2, 13) and 3 < y < 28 else 1.08 if y in (1, 29) else 1.0),
    "wainscot_dark": lambda x, y, r: m((96, 62, 42), 0.62 if y in (0, 3, 28) or x % 16 in (0, 2, 13) and 3 < y < 28 else 1.2 if y in (1, 29) else 1.0),
    "plaster": lambda x, y, r: m((226, 212, 182), 0.96 + 0.03 * ((x * 3 + y * 7) % 13 == 0)), "plaster_white": lambda x, y, r: (232, 228, 216),
    "school_paint": lambda x, y, r: (70, 90, 72) if y == 0 else m((128, 150, 126), 0.97 + 0.02 * (x % 9 == 0)),
    "clinic_tile": tiles((206, 220, 212), 8, (168, 184, 178)), "clinic_floor": tiles((196, 206, 200), 16, (150, 160, 156), (166, 184, 178)),
    "check_floor": tiles((222, 212, 190), 16, (120, 108, 96), (86, 72, 66)), "parquet": parquet((172, 116, 68)), "floor_dark": wood((104, 66, 42), 9, 8), "floor_light": wood((190, 150, 104), 10, 8),
    "stage_floor": wood((146, 98, 62), 11, 8), "stone": lambda x, y, r: m((186, 176, 158), 0.7 if y % 16 == 0 or (x + (16 if y // 16 % 2 else 0)) % 32 == 0 else 0.96 + 0.05 * ((x * 7 + y * 3) % 11 == 0)),
    "train_panel": lambda x, y, r: m((140, 88, 50), 0.66 if x in (0, 31) or y in (2, 29) and 2 <= x <= 29 or x in (2, 29) and 2 <= y <= 29 else 1.12 if y == 3 or x == 3 else 1.0),
    "ceiling": lambda x, y, r: m((236, 230, 212), 0.9 if x in (0, 31) or y in (0, 31) else 1.0), "beams": lambda x, y, r: m((92, 60, 40), 0.7 if y % 16 in (0, 9) else 1.0) if y % 16 < 10 else (206, 190, 158),
    "school_base": lambda x, y, r: m((122, 143, 120), 0.8 if y > 28 else 0.97 + 0.02 * (x % 9 == 0)), "red_carpet": cloth((128, 30, 34)), "night": night, "velvet": cloth((112, 22, 28), 8),
}


def candle(x, y, z, h=4):
    return [(x, y, z, x + 1.1, y + h, z + 1.1, "paint_white"), (x + 0.3, y + h, z + 0.3, x + 0.8, y + h + 1.4, z + 0.8, "flame")]


def legs(x0, z0, x1, z1, h, mat, t=1.5):
    return [(x, 0, z, x + t, h, z + t, mat) for x in (x0, x1 - t) for z in (z0, z1 - t)]


def ring(cx, cy, r, z0, z1, mats, n=12, size=4.5):
    import math
    out = []
    for i in range(n):
        a = i / n * 2 * math.pi
        x, y = cx + r * math.cos(a), cy + r * math.sin(a)
        out.append((x - size / 2, y - size / 2, z0 + (i % 2) * 0.4, x + size / 2, y + size / 2, z1, mats[i % len(mats)]))
    return out


def props():
    p = {}
    # ---- okul
    p["desk"] = legs(0.5, 4, 15.5, 14, 11, "iron", 1.2) + [(0, 11, 3, 16, 12.2, 15, "wood_light"), (0.8, 8, 4.5, 15.2, 8.6, 14, "wood"), (0.6, 8, 3.6, 15.4, 11, 4.2, "wood_light"),
                 (2, 12.2, 6, 8, 12.9, 13, "paper"), (10, 12.2, 5, 13, 12.8, 5.8, "toy_red"), (13.4, 12.2, 10, 14.6, 13.2, 11.2, "black")]
    p["bench"] = legs(1, 3, 15, 12, 5, "iron", 1.2) + [(0, 5, 2, 16, 6, 12, "wood_light"), (0, 9, 12, 16, 13.5, 13, "wood_light"), (1, 6, 12.2, 2.2, 9, 13, "iron"), (13.8, 6, 12.2, 15, 9, 13, "iron")]
    p["teacher_desk"] = [(-8, 12, 1, 24, 13.2, 15, "wood_dark"), (-7, 0, 2, 0, 12, 14, "wood"), (16, 0, 2, 23, 12, 14, "wood"), (0, 5, 12, 16, 12, 13, "wood"),
                         (-6, 1, 1.6, -1, 4.5, 2, "wood_light"), (-6, 5, 1.6, -1, 8.3, 2, "wood_light"), (17, 1, 1.6, 22, 4.5, 2, "wood_light"), (17, 5, 1.6, 22, 8.3, 2, "wood_light"),
                         (-3, 13.2, 4, 3, 14.8, 9, "toy_red"), (-2.6, 14.8, 4.4, 2.8, 16.2, 9, "toy_blue"), (9, 13.2, 5, 16, 13.6, 11, "paper")]
    p["globe"] = [(4, 0, 4, 12, 1, 12, "wood_dark"), (7.4, 1, 7.4, 8.6, 3, 8.6, "brass"), (4, 3, 4, 12, 11, 12, "map"), (3, 4.2, 5, 13, 9.8, 11, "map"), (5, 4.2, 3, 11, 9.8, 13, "map"), (7.6, 2.6, 7.6, 8.4, 12.4, 8.4, "brass")]
    p["board"] = [(-16, 1, 14.8, 32, 29, 15.9, "wood"), (-14.5, 2.5, 14.6, 30.5, 27.5, 14.8, "wood", {"north": "board"}), (-15, 0, 12.6, 31, 1, 15.9, "wood_light"), (-9, 1, 13, -5, 2.6, 15, "white_cloth"), (10, 1, 13.4, 13, 1.6, 14, "cream"), (15, 1, 13.2, 17, 1.6, 13.8, "toy_yellow")]
    p["map"] = [(-7, 0, 15.4, 23, 20, 15.9, "wood", {"north": "map"}), (-8, 20, 14.8, 24, 21.2, 16, "wood_dark"), (-8, -1.2, 14.8, 24, 0, 16, "wood_dark")]
    p["clock"] = [(2, 2, 14.2, 14, 14, 16, "wood_dark", {"north": "clock"})]
    p["portrait"] = [(1, 0, 15, 15, 16, 16, "wood_dark", {"north": "portrait"})]
    p["radiator"] = [(x, 1.5, 11.5, x + 1.8, 12, 15, "enamel") for x in (0.3, 2.9, 5.5, 8.1, 10.7, 13.3)] + [(0, 2.5, 12.6, 16, 3.6, 14, "enamel"), (0, 10, 12.6, 16, 11, 14, "enamel")]
    # ---- pencereler ve perdeler
    p["window_day"] = [(0, 0, 13, 16, 1, 16, "paint_white"), (0, 15, 14, 16, 16, 16, "paint_white"), (0, 0, 14, 1, 16, 16, "paint_white"), (15, 0, 14, 16, 16, 16, "paint_white"), (7.5, 1, 14.4, 8.5, 15, 15.6, "paint_white"), (1, 7.5, 14.4, 15, 8.5, 15.6, "paint_white")]
    p["window_night"] = p["window_day"] + [(1, 1, 15.2, 15, 15, 15.6, "snowy")]
    p["window_lit"] = p["window_day"] + [(1, 1, 15.2, 15, 15, 15.6, "window_glow")]
    for name, mat in (("curtain", "cream_drape"), ("curtain_rose", "rose_drape"), ("curtain_stage", "red_velvet"), ("curtain_clinic", "hospital_drape")):
        p[name] = [(x, 0, 12.6 + (i % 2) * 1.2, x + 2.9, 16, 14.4 + (i % 2) * 1.2, mat) for i, x in enumerate((0, 2.6, 5.2, 7.8, 10.4, 13.1))]
    p["valance"] = [(-1, 10, 11.6, 17, 16, 15, "red_velvet"), (0, 8, 12, 5, 10, 14.6, "red_velvet"), (5.6, 7.4, 12, 10.4, 10, 14.6, "red_velvet"), (11, 8, 12, 16, 10, 14.6, "red_velvet"), (-1, 9.6, 11.4, 17, 10.4, 11.6, "brass")]
    # ---- bebek odası
    bars = [(x, 1, 0.2, x + 0.9, 13, 1.1, "paint_white") for x in (0.4, 3.1, 5.8, 8.6, 11.3, 14.2)]
    p["crib_side"] = bars + [(-0.2, 12.6, 0, 16.2, 14, 1.4, "paint_white"), (-0.2, 0, 0, 16.2, 1.2, 1.4, "paint_white")]
    p["crib_corner"] = p["crib_side"] + [(0.2, 1, z, 1.1, 13, z + 0.9, "paint_white") for z in (3.1, 5.8, 8.6, 11.3, 14.2)] + [(0, 12.6, 0, 1.4, 14, 16.2, "paint_white"), (0, 0, 0, 1.4, 1.2, 16.2, "paint_white"), (-0.3, 0, -0.3, 1.9, 16, 1.9, "paint_white")]
    p["mattress"] = [(0, 0, 0, 16, 3, 16, "white_cloth")]
    p["quilt"] = [(0, 0, 0, 16, 3, 16, "white_cloth"), (0, 3, 1, 16, 4.2, 15, "patchwork"), (4, 4.2, 4, 12, 4.9, 13, "patchwork")]
    p["mobile"] = [(7.7, 8, 7.7, 8.3, 16, 8.3, "white_cloth"), (0, 7.4, 7.6, 16, 8.2, 8.4, "wood_light"), (7.6, 7.4, 0, 8.4, 8.2, 16, "wood_light")] + \
                  [q for i, (x, z) in enumerate(((0.6, 8), (15.4, 8), (8, 0.6), (8, 15.4))) for q in ((x - 0.15, 3.4 - i % 2, z - 0.15, x + 0.15, 7.4, z + 0.15, "white_cloth"),
                   (x - 1.6, 1 - i % 2, z - 0.7, x + 1.6, 3.6 - i % 2, z + 0.7, ("toy_yellow", "toy_blue", "toy_red", "bone")[i]), (x - 0.7, 0.2 - i % 2, z - 0.6, x + 0.7, 4.4 - i % 2, z + 0.6, ("toy_yellow", "toy_blue", "toy_red", "bone")[i]))]
    p["rocking_horse"] = [(3, 0, -1, 4.2, 1.4, 17, "wood_red"), (11.8, 0, -1, 13, 1.4, 17, "wood_red"), (3.4, 1.4, 3, 4.8, 8, 4.6, "wood_light"), (11.2, 1.4, 3, 12.6, 8, 4.6, "wood_light"), (3.4, 1.4, 11.4, 4.8, 8, 13, "wood_light"), (11.2, 1.4, 11.4, 12.6, 8, 13, "wood_light"),
                          (4, 7.6, 2, 12, 12.4, 14, "wood_light"), (4.6, 12.4, 5.4, 11.4, 13.4, 11, "red_plush"), (5.8, 11, -0.6, 10.2, 18.6, 3.2, "wood_light"), (6, 15.4, -5, 10, 18.8, 0, "wood_light"), (7.2, 12, 2.8, 8.8, 20, 4.4, "white_cloth"), (7, 6, 14, 9, 11.6, 15.2, "white_cloth")]
    p["teddy"] = [(5, 0, 6, 11, 6, 11, "teddy"), (5.4, 6, 6, 10.6, 11, 10.8, "teddy"), (4.6, 10, 7.4, 6.4, 12, 9, "teddy"), (9.6, 10, 7.4, 11.4, 12, 9, "teddy"), (6.8, 6.8, 5, 9.2, 8.6, 6, "bone"), (3.4, 2, 6.6, 5, 5.4, 9, "teddy"), (11, 2, 6.6, 12.6, 5.4, 9, "teddy"), (5, 0, 3, 7.4, 2.2, 6, "teddy"), (8.6, 0, 3, 11, 2.2, 6, "teddy"), (6.2, 9, 5.8, 7, 9.8, 6, "black"), (9, 9, 5.8, 9.8, 9.8, 6, "black")]
    p["dresser"] = [(0, 1, 5, 32, 15, 16, "paint_white"), (-0.5, 15, 4.4, 32.5, 16, 16, "paint_white")] + [q for x in (1, 16.6) for y in (2, 6.4, 10.8) for q in ((x, y, 4.5, x + 14.2, y + 3.8, 5, "paint_white"), (x + 6.2, y + 1.5, 4, x + 8, y + 2.4, 4.5, "brass"))] + \
                   [(3, 16, 8, 5, 19, 10, "toy_red"), (5.2, 16, 8.6, 7.2, 18, 10.6, "toy_blue"), (24, 16, 8, 28, 17, 12, "brass"), (25.6, 17, 9.6, 26.4, 21, 10.4, "brass"), (22.6, 21, 6.6, 29.4, 26, 13.4, "glow")]
    # ---- cenaze
    p["coffin"] = legs(-1, -14, 17, 30, 6, "wood_dark", 2) + [(-3, 6, -15, 19, 7.4, 31, "wood_dark"), (-3, 7.4, -15, -1.6, 14, 31, "wood_red"), (17.6, 7.4, -15, 19, 14, 31, "wood_red"), (-3, 7.4, -15, 19, 14, -13.6, "wood_red"), (-3, 7.4, 29.6, 19, 14, 31, "wood_red"),
                   (-1.6, 7.4, -13.6, 17.6, 9, 29.6, "satin"), (-1.5, 9, -13.5, -0.9, 14.4, 29.5, "satin"), (16.9, 9, -13.5, 17.5, 14.4, 29.5, "satin")] + [(x, 9.4, z, x + 0.8, 10.6, z + 5, "brass") for x in (-3.8, 19) for z in (-9, 5, 19)]
    p["coffin_lid"] = [(-1, -1, 13.6, 17, 31, 15, "wood_red"), (0.6, 2, 13, 15.4, 28, 13.6, "wood_dark"), (7.2, 10, 12.4, 8.8, 24, 13, "brass"), (4.4, 18, 12.4, 11.6, 19.6, 13, "brass")]
    p["wreath"] = [(7.2, 0, 13, 8.8, 20, 14.4, "wood_dark"), (2, 0, 9, 3.4, 12, 10.4, "wood_dark"), (12.6, 0, 9, 14, 12, 10.4, "wood_dark")] + ring(8, 17, 7.2, 9.6, 13, ("roses_white", "leaves", "leaves")) + [(6.6, 4, 8.8, 9.4, 12, 9.6, "white_cloth")]
    p["candelabra"] = [(4, 0, 4, 12, 1.4, 12, "brass"), (7.2, 1.4, 7.2, 8.8, 20, 8.8, "brass"), (5.8, 9, 5.8, 10.2, 10.4, 10.2, "brass"), (1.4, 18, 7.4, 14.6, 19, 8.6, "brass")] + [q for x in (1.2, 7.3, 13.4) for q in candle(x, 20 if x == 7.3 else 19, 7.3, 5)]
    p["bouquet"] = [(5.4, 0, 5.4, 10.6, 8, 10.6, "porcelain"), (3, 8, 3, 13, 13, 13, "roses_white"), (5, 12.6, 5, 11, 16, 11, "roses_white"), (1.6, 7.4, 5, 14.4, 10.4, 11, "leaves"), (5, 7.4, 1.6, 11, 10.4, 14.4, "leaves")]
    p["pew"] = [(0, 6, 3, 16, 7.4, 13.4, "wood_dark"), (0, 7.4, 12.4, 16, 17, 14, "wood_dark"), (0, 16.6, 11.8, 16, 18, 14.6, "wood_red"), (0, 0, 11, 16, 6, 12.4, "wood_dark")]
    p["pew_end"] = p["pew"] + [(-0.8, 0, 2.4, 0.6, 12, 14.4, "wood_red"), (-0.9, 12, 1.8, 0.7, 13.4, 14.4, "wood_red"), (-0.8, 12, 11.4, 0.6, 18.8, 15, "wood_red")]
    # ---- sofra
    p["chair"] = legs(3, 3, 13, 13, 6, "wood_dark", 1.4) + [(2.4, 6, 2.4, 13.6, 7.2, 13.6, "wood"), (3, 7.2, 3, 13, 7.8, 13, "red_plush"), (2.6, 7.2, 12, 4, 20, 13.4, "wood_dark"), (12, 7.2, 12, 13.4, 20, 13.4, "wood_dark"), (4, 15, 12.2, 12, 19, 13.2, "wood"), (4, 10, 12.2, 12, 12, 13.2, "wood")]
    top = [(0, 11, 0, 16, 12, 16, "white_cloth")]
    sides = [(-0.4, 6.4, 0, 0, 12, 16, "lace"), (16, 6.4, 0, 16.4, 12, 16, "lace")]

    def cover(x, z, side):
        q = 1 if side > 0 else -1
        return [(x - 2.6, 12, z - 2.6, x + 2.6, 12.5, z + 2.6, "porcelain"), (x - 1.6, 12.5, z - 1.6, x + 0.2, 13.2, z + 1.4, "roast"), (x + 0.3, 12.5, z - 1.5, x + 1.7, 13, z - 0.1, "greens"), (x + 0.3, 12.5, z + 0.1, x + 1.6, 13.1, z + 1.5, "potato"), (x - 1.8, 12, z + 3.2, x + 1.8, 12.3, z + 3.7, "steel"), (x - 1.8, 12, z - 3.8, x + 1.8, 12.3, z - 3.3, "steel"),
                (x + q * 3.2 - 0.6, 12, z + 2.6, x + q * 3.2 + 0.6, 14.4, z + 3.8, "glass"), (x + q * 3.2 - 0.5, 12.8, z + 2.7, x + q * 3.2 + 0.5, 14, z + 3.7, "wine")]
    p["table_set"] = top + sides + cover(3.2, 8, 1) + cover(12.8, 8, -1)
    p["table_roast"] = top + sides + [(4.4, 12, 1.4, 11.6, 12.6, 14.6, "porcelain"), (5.4, 12.6, 3, 10.6, 15.4, 12, "roast"), (6, 15.4, 4, 10, 16.4, 11, "roast"), (4.8, 12.6, 3.4, 5.4, 13.6, 10, "potato"), (10.6, 12.6, 3.4, 11.2, 13.6, 10, "potato"), (4.8, 12.6, 10.6, 11.2, 13.4, 13.6, "leaves"), (5.6, 13, 1.8, 6.8, 14.4, 4.4, "bone"), (9.2, 13, 1.8, 10.4, 14.4, 4.4, "bone")] + candle(1, 12, 2, 5) + candle(13.6, 12, 12.6, 5)
    p["table_end"] = top + sides + [(0, 6.4, -0.4, 16, 12, 0, "lace"), (0.6, 0, 1, 2.4, 11, 2.8, "wood_dark"), (13.6, 0, 1, 15.4, 11, 2.8, "wood_dark"), (5.4, 12, 3.4, 10.6, 12.5, 8.6, "porcelain"), (6.4, 12.5, 4.4, 8.1, 13.2, 7.4, "roast"), (8.3, 12.5, 4.4, 9.6, 13, 5.8, "greens"), (8.3, 12.5, 6, 9.6, 13.1, 7.4, "potato"), (11.4, 12, 5, 11.9, 12.3, 9, "steel"), (4.2, 12, 5, 4.7, 12.3, 9, "steel"), (11.8, 12, 1.8, 13, 14.4, 3, "glass")]
    p["pendant"] = [(7.7, 8, 7.7, 8.3, 16, 8.3, "brass"), (2, 1, 2, 14, 2.4, 14, "rose_drape"), (3.4, 2.4, 3.4, 12.6, 5.4, 12.6, "rose_drape"), (5.4, 5.4, 5.4, 10.6, 8, 10.6, "rose_drape"), (4, 0.6, 4, 12, 1.2, 12, "glow")]
    p["cabinet"] = [(0, 0, 6, 32, 13, 16, "wood_dark"), (-0.6, 13, 5, 32.6, 14.4, 16, "wood"), (0.6, 14.4, 9, 31.4, 31, 16, "wood_dark"), (-0.4, 30.4, 8, 32.4, 32, 16, "wood"), (1, 1.4, 5.5, 15.4, 12, 6, "wood"), (16.6, 1.4, 5.5, 31, 12, 6, "wood"),
                    (2, 16, 8.6, 30, 29, 9, "black"), (2, 22, 8, 30, 22.8, 9.4, "wood")] + [(x, y, 8.2, x + 4.4, y + 4.6, 8.7, "porcelain") for y in (16.2, 23) for x in (3.4, 9.8, 17.6, 24)] + [(14, 6, 5, 15, 8, 5.5, "brass"), (17, 6, 5, 18, 8, 5.5, "brass")]
    # ---- kumsal
    p["umbrella"] = [(7.4, 0, 7.4, 8.6, 30, 8.6, "wood_light"), (-12, 24, -12, 28, 25.2, 28, "stripe_red"), (-8, 25.2, -8, 24, 27, 24, "stripe_red"), (-3, 27, -3, 19, 28.8, 19, "stripe_red"), (3, 28.8, 3, 13, 30.4, 13, "stripe_red"), (7.2, 30.4, 7.2, 8.8, 32, 8.8, "wood_light"),
                     (-12, 22.6, -12, 28, 24, -11.6, "lace"), (-12, 22.6, 27.6, 28, 24, 28, "lace"), (-12, 22.6, -12, -11.6, 24, 28, "lace"), (27.6, 22.6, -12, 28, 24, 28, "lace")]
    p["towel"] = [(1, 0, -8, 15, 0.5, 24, "stripe_blue"), (3, 0.5, 18, 13, 2.4, 23, "white_cloth")]
    p["basket"] = [(3, 0, 4, 13, 6, 12, "leather"), (2.6, 6, 3.6, 13.4, 7, 12.4, "wood_light"), (7.4, 7, 7.4, 8.6, 11, 8.6, "wood_light"), (4, 6.4, 5, 8, 8, 11, "stripe_red"), (10, 6, 6, 11.4, 11, 7.4, "leaves")]
    p["boat"] = [(1, 0, -14, 15, 1.4, 30, "wood_dark"), (-1.6, 1, -13, 0.4, 8, 28, "enamel"), (15.6, 1, -13, 17.6, 8, 28, "enamel"), (0, 1, 28, 16, 8, 30, "enamel"), (1, 1, -15.4, 15, 9, -13, "enamel"), (4, 3, -16, 12, 10.6, -15, "enamel"), (-2, 8, -14, 0.6, 9.2, 30, "toy_blue"), (15.4, 8, -14, 18, 9.2, 30, "toy_blue"),
                 (0, 5, -2, 16, 6.2, 2, "wood"), (0, 5, 14, 16, 6.2, 18, "wood"), (3, 6.4, -9, 4.2, 7.6, 27, "wood_light"), (11, 6.4, -9, 12.2, 7.6, 27, "wood_light")]
    p["sandcastle"] = [(1, 0, 1, 15, 3, 15, "sand"), (2, 3, 2, 6, 9, 6, "sand"), (10, 3, 2, 14, 7.4, 6, "sand"), (2, 3, 10, 6, 7, 14, "sand"), (9.4, 3, 9.4, 14, 10, 14, "sand"), (11.4, 10, 11.4, 11.8, 14, 11.8, "wood_light"), (11.8, 11.8, 11.4, 14.4, 14, 11.7, "toy_red"), (-3, 0, 6, 0, 4, 9, "toy_blue")]
    # ---- hastane
    p["hospital_bed"] = [(-2, 6, -14, 18, 8, 32, "steel"), (-1.4, 8, -13, 17.4, 11, 32, "sheet"), (-2, 11, -13.4, 18, 12.6, 22, "blanket"), (2.6, 12.6, -11, 7.4, 16.4, -6, "blanket"), (8.6, 12.6, -11, 13.4, 16.4, -6, "blanket"), (3, 12.6, -6, 7.2, 14.4, 20, "blanket"), (8.8, 12.6, -6, 13, 14.4, 20, "blanket"),
                         (-2, 0, -15, -0.6, 19, -13.6, "steel"), (16.6, 0, -15, 18, 19, -13.6, "steel"), (-2, 18, -15, 18, 19.4, -13.6, "steel")] + [(x, 9, -14.8, x + 1, 18, -13.8, "steel") for x in (2, 5.6, 9.4, 13)] + \
                        [(x, y, -6, x + 1, y + 1, 16, "steel") for x in (-3, 18) for y in (13, 16)] + [(x, 8, z, x + 1, 17, z + 1, "steel") for x in (-3, 18) for z in (-6, 15)]
    p["iv_stand"] = [(3, 0, 7.4, 13, 1, 8.6, "steel"), (7.4, 0, 3, 8.6, 1, 13, "steel"), (7.6, 1, 7.6, 8.4, 30, 8.4, "steel"), (4, 29.4, 7.6, 12, 30.2, 8.4, "steel"), (3.4, 22, 6.8, 6.8, 29, 9.2, "glass"), (3.6, 22.2, 7, 6.6, 25, 9, "wine"), (9.4, 23, 6.8, 12.4, 29, 9.2, "glass"), (4.9, 10, 7.8, 5.3, 22, 8.2, "wine")]
    p["monitor"] = [(3, 0, 4, 13, 1.4, 14, "steel"), (7, 1.4, 8, 9, 12, 10, "steel"), (1.6, 12, 4, 14.4, 23, 13, "enamel", {"north": "screen"}), (1, 11.4, 3.4, 15, 12.2, 13.4, "steel"), (2.6, 9, 5, 13.4, 11.4, 12, "enamel"), (4, 9.8, 4.6, 5, 10.8, 5, "toy_red"), (6, 9.8, 4.6, 7, 10.8, 5, "toy_yellow")]
    p["surgical_lamp"] = [(7.2, 10, 7.2, 8.8, 16, 8.8, "steel"), (-2, 6, -2, 18, 9, 18, "enamel"), (1, 9, 1, 15, 10.6, 15, "enamel")] + [(x, 5.2, z, x + 4.6, 6, z + 4.6, "white_glow") for x, z in ((5.7, 5.7), (-0.4, 5.7), (11.8, 5.7), (5.7, -0.4), (5.7, 11.8), (0.8, 0.8), (10.8, 10.8), (0.8, 10.8), (10.8, 0.8))]
    p["tray"] = legs(2, 3, 14, 13, 13, "steel", 0.9) + [(1, 13, 2, 15, 13.8, 14, "steel"), (2, 13.8, 3, 14, 14.1, 13, "hospital_drape"), (3, 14.1, 4, 3.7, 14.6, 11, "steel"), (5, 14.1, 4, 5.6, 14.6, 10, "steel"), (7, 14.1, 4, 8.4, 14.6, 11, "steel"), (10, 14.1, 5, 13.4, 16, 9, "steel"), (10.4, 15.6, 5.4, 13, 16.1, 8.6, "wine")]
    # ---- tren
    p["train_seat"] = [(0, 0, 4, 16, 4, 15, "wood_dark"), (0, 4, 2.6, 16, 7.6, 14, "green_plush"), (0, 7.6, 11.6, 16, 21, 15.4, "green_plush"), (0.6, 20, 11, 15.4, 24, 15.4, "green_plush"), (2, 19.6, 10.8, 14, 24.4, 11, "lace"), (0, 24, 11.4, 16, 25, 16, "wood")]
    p["luggage_rack"] = [(0, 4, 4, 16, 4.6, 5, "brass"), (0, 4, 15, 16, 4.6, 16, "brass"), (0, 6.6, 3.6, 16, 7.2, 4.2, "brass")] + [(0, 4, z, 16, 4.4, z + 0.5, "brass") for z in (7, 9.4, 11.8)] + [(x, 4, 3.6, x + 0.8, 8, 16, "brass") for x in (0, 15.2)] + [(1.6, 4.6, 5, 10, 10.6, 14, "leather"), (5, 10.6, 4.8, 6.6, 11.4, 6, "brass"), (10.8, 4.6, 6, 14.8, 9, 13, "kilim")]
    p["train_window"] = [(0, 0, 14, 16, 2, 16, "wood_dark"), (0, 0, 14.4, 1.2, 16, 16, "wood_dark"), (14.8, 0, 14.4, 16, 16, 16, "wood_dark"), (0, 1.6, 12.6, 16, 2.6, 15, "wood"), (1.2, 11, 14.4, 14.8, 11.6, 15, "brass")]
    p["train_window_top"] = [(0, 14, 14, 16, 16, 16, "wood_dark"), (0, 0, 14.4, 1.2, 16, 16, "wood_dark"), (14.8, 0, 14.4, 16, 16, 16, "wood_dark"), (12, -9, 13, 15.6, 14, 14.2, "rose_drape"), (0, 13, 12.6, 16, 14, 14.4, "brass")]
    p["train_window_top_r"] = p["train_window_top"][:3] + [(0.4, -9, 13, 4, 14, 14.2, "rose_drape"), (0, 13, 12.6, 16, 14, 14.4, "brass")]
    p["train_table"] = [(2, 10, 0, 14, 11, 16, "wood"), (7, 0, 12, 9, 10, 14, "brass"), (6, 11, 9.6, 10, 11.8, 13.6, "brass"), (7.6, 11.8, 11.2, 8.4, 15, 12, "brass"), (5, 15, 8.6, 11, 19, 14.6, "glow"), (3.4, 11, 2, 7.4, 11.3, 7, "paper"), (10, 11, 3, 12.6, 13.4, 5.6, "porcelain")]
    p["train_door"] = [(0, 0, 14, 16, 32, 16, "wood"), (2, 14, 13.6, 14, 29, 14, "glass"), (2, 2, 13.6, 14, 12, 14, "wood_dark"), (13, 11.6, 12.6, 14.4, 15, 13.6, "brass")]
    # ---- sahne
    p["theatre_seat"] = [(1, 0, 4, 2.4, 9, 13, "wood_dark"), (13.6, 0, 4, 15, 9, 13, "wood_dark"), (2.4, 4, 2.6, 13.6, 6.8, 12, "red_plush"), (2, 6, 11.4, 14, 19, 14, "red_plush"), (1.6, 18.6, 11, 14.4, 20, 14.4, "brass"), (0.8, 9, 3.4, 2.8, 10, 13, "red_plush"), (13.2, 9, 3.4, 15.2, 10, 13, "red_plush")]
    p["footlight"] = [(1, 0, 6, 15, 1, 13, "iron"), (2, 1, 11, 14, 4.6, 12.4, "brass"), (3, 1, 8, 6, 3.6, 10.6, "glow"), (6.8, 1, 8, 9.8, 3.6, 10.6, "glow"), (10.6, 1, 8, 13.4, 3.6, 10.6, "glow")]
    p["microphone"] = [(4, 0, 4, 12, 1, 12, "iron"), (7.6, 1, 7.6, 8.4, 19, 8.4, "steel"), (6.4, 19, 6.6, 9.6, 23.4, 9.4, "steel"), (6.2, 20.4, 6.4, 9.8, 21.2, 9.6, "iron")]
    p["chandelier"] = [(7.6, 12, 7.6, 8.4, 32, 8.4, "brass"), (5, 9, 5, 11, 12, 11, "brass"), (-8, 6, 7.4, 24, 7.2, 8.6, "brass"), (7.4, 6, -8, 8.6, 7.2, 24, "brass"), (6.6, 2, 6.6, 9.4, 9, 9.4, "glass")] + [q for x, z in ((-8, 7.3), (22.6, 7.3), (7.3, -8), (7.3, 22.6), (0, 7.3), (14.6, 7.3), (7.3, 0), (7.3, 14.6)) for q in candle(x, 7.2, z, 3.4) + [(x + 0.3, 3, z + 0.3, x + 1.1, 6, z + 1.1, "glass")]]
    # ---- soba başı
    p["stove"] = legs(2, 3, 14, 14, 3, "iron", 1.6) + [(1, 3, 2, 15, 16, 15, "iron"), (0.4, 15.4, 1.4, 15.6, 17, 15.6, "iron"), (4, 5, 1.2, 12, 11.4, 2, "iron", {"north": "ember"}), (3.4, 4.4, 1.6, 12.6, 12, 2.2, "steel"), (12, 7.4, 0.6, 13, 9, 1.4, "brass"),
                   (3, 17, 3, 9, 21.6, 9, "enamel"), (4.4, 21.6, 4.4, 7.6, 22.6, 7.6, "enamel"), (5.4, 22.6, 5.4, 6.6, 23.6, 6.6, "black"), (9, 18.4, 5.2, 11.4, 19.8, 6.8, "enamel"), (2.6, 20, 5.4, 3, 25, 6.6, "iron"), (9, 20, 5.4, 9.4, 25, 6.6, "iron"), (2.6, 24.6, 5.4, 9.4, 25.4, 6.6, "iron")]
    p["stove_pipe"] = [(6, 0, 9, 11, 16, 14, "iron"), (5.6, 7, 8.6, 11.4, 8.4, 14.4, "steel")]
    p["divan"] = [(0, 0, 3, 16, 4, 16, "wood_dark"), (0, 4, 2, 16, 7.4, 16, "kilim"), (0, 1, 1.8, 16, 4.4, 2.2, "lace"), (0.8, 7.4, 11.4, 7.6, 15, 15.4, "red_plush"), (8.4, 7.4, 11.4, 15.2, 15, 15.4, "kilim")]
    p["radio"] = legs(1, 3, 15, 15, 9, "wood_dark") + [(0, 9, 2, 16, 10.4, 16, "wood_dark"), (1, 10.4, 3, 15, 10.7, 15, "lace"), (2, 10.7, 5, 14, 19.6, 13, "wood_red", {"north": "radio"}), (3.6, 19.6, 6, 12.4, 19.9, 12, "lace"), (6, 19.9, 7.6, 9, 23, 10.6, "porcelain")]
    p["tapestry"] = [(-14, 0, 15.3, 30, 26, 16, "kilim"), (-15, 26, 14.8, 31, 27, 16, "wood_dark")]
    p["shelf_lamp"] = [(3, 6, 8, 13, 7, 16, "wood_dark"), (5.4, 7, 9.4, 10.6, 9.4, 14.6, "brass"), (6, 9.4, 10, 10, 15, 14, "glow"), (6.8, 15, 10.8, 9.2, 19, 13.2, "glass")]
    # ---- düğün
    p["arch"] = [(-15, 0, 6, -12, 28, 10, "paint_white"), (28, 0, 6, 31, 28, 10, "paint_white"), (-15, 28, 6, 31, 31, 10, "paint_white")] + [(x, y, 4, x + 6, y + 6, 12, k) for i, (x, y) in enumerate(((-16, 26), (-10, 27), (-4, 26), (2, 27), (8, 26), (14, 27), (20, 26), (26, 25), (-16, 19), (26, 19), (-16, 12), (26, 11), (-15.5, 5), (26, 4))) for k in (("roses_white", "leaves", "roses_red")[i % 3],)]
    p["string_lights"] = [(x, 10 + abs(x + 1 - 8) * 0.55, 7.8, x + 2, 10.4 + abs(x + 1 - 8) * 0.55, 8.2, "iron") for x in range(0, 16, 2)] + [(x, 7.4 + abs(x - 8) * 0.5, 7.2, x + 1.6, 9.6 + abs(x - 8) * 0.5, 8.8, "glow") for x in (1, 7, 13)]
    p["cake"] = [(0, 0, 0, 16, 11.6, 16, "white_cloth"), (-0.5, 11.6, -0.5, 16.5, 12.4, 16.5, "white_cloth"), (2, 12.4, 2, 14, 17, 14, "cream"), (4, 17, 4, 12, 21, 12, "cream"), (6, 21, 6, 10, 24.4, 10, "cream"), (7, 24.4, 7.4, 7.9, 27, 8.4, "black"), (8.1, 24.4, 7.4, 9, 27, 8.4, "white_cloth")] + [(x, 16.6, z, x + 2, 18.2, z + 2, "roses_red") for x, z in ((2, 2), (12, 2), (2, 12), (12, 12), (7, 1.6))]
    p["gramophone"] = legs(3, 3, 13, 13, 11, "wood_dark") + [(2, 11, 2, 14, 16, 14, "wood_red"), (3, 16, 3, 13, 16.6, 13, "black"), (6.6, 16.6, 6.6, 9.4, 16.8, 9.4, "toy_red"), (11.4, 16.6, 11.4, 12.8, 21, 12.8, "brass"), (9, 20, 9, 13, 24, 13, "brass"), (6.6, 21, 5.6, 13.4, 28, 9.4, "brass"), (4.4, 19, 2.6, 15.6, 30, 5.6, "brass"), (5.6, 20.2, 2.4, 14.4, 28.8, 2.7, "black"), (14, 13, 7.4, 16.4, 13.8, 8.2, "steel")]
    p["party_table"] = [(1, 0, 1, 15, 11, 15, "white_cloth"), (-1, 11, -1, 17, 12, 17, "white_cloth"), (6.6, 12, 6.6, 9.4, 16, 9.4, "porcelain"), (5, 16, 5, 11, 20, 11, "roses_red")] + [q for x, z in ((2, 2), (13, 3), (3, 13), (12.6, 12.6)) for q in ((x - 0.4, 12, z - 0.4, x + 0.4, 14, z + 0.4, "glass"), (x - 0.9, 14, z - 0.9, x + 0.9, 16.4, z + 0.9, "toy_yellow"))]
    # halılar: 3 x 3 blok, zeminin (bir alt bloğun) üstüne serilir; eşyalar üstünde durabilir
    for name in ("rug_red", "rug_blue"):
        p[name] = [(0, 0, 0, 16, 16, 16, "wood"), (-16, 16, -16, 32, 16.5, 32, name)]
    return p


FACES = {"north": (0, 1), "south": (0, 1), "west": (2, 1), "east": (2, 1), "up": (0, 2), "down": (0, 2)}


def model(boxes):
    used, elements = {}, []
    for i, e in enumerate(boxes):
        # Model en çok -16..32 arasında olabilir: küçük taşmalar kırpılır.
        lo, hi, mat, over = [max(-16, n) for n in e[:3]], [min(32, n) for n in e[3:6]], e[6], e[7] if len(e) > 7 else {}
        assert all(lo[a] < hi[a] for a in range(3)), e
        faces = {}
        for f, (a, b) in FACES.items():
            t = over.get(f, mat)
            used[t] = "scpkorku:block/memory/" + t
            w, h = min(16.0, hi[a] - lo[a]), min(16.0, hi[b] - lo[b])
            # parçalar aynı yeri göstermesin diye dokunun başka başka köşelerinden alınır
            u, v = ((i * 5) % 16, (i * 3) % 16)
            u, v = min(u, 16 - w), min(v, 16 - h)
            uv = [0, 0, 16, 16] if t in FULL and (t != "map" or w > 10) else [round(n, 2) for n in (u, v, u + w, v + h)]
            faces[f] = {"uv": uv, "texture": "#" + t}
        el = {"from": [round(n, 2) for n in lo], "to": [round(n, 2) for n in hi], "faces": faces}
        if mat in ("glow", "flame", "white_glow", "ember"):
            el["shade"] = False
        elements.append(el)
    used["particle"] = "scpkorku:block/memory/" + boxes[0][6]
    return {"ambientocclusion": True, "render_type": "minecraft:cutout", "textures": used, "elements": elements}


def generate(assets, write_png, write_json):
    tdir = os.path.join(assets, "textures", "block", "memory")
    for i, (name, t) in enumerate(MATERIALS.items()):
        fn, w, h = t if isinstance(t, tuple) else (t, N, N)
        write_png(os.path.join(tdir, name + ".png"), w, h, tex(fn, 700 + i, w, h, 0.0 if name in ("glow", "white_glow", "window_glow") else 0.035))
    variants = {}
    for name, boxes in props().items():
        write_json(os.path.join(assets, "models", "block", "memory", name + ".json"), model(boxes))
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            variants[f"facing={f},kind={name}"] = {"model": "scpkorku:block/memory/" + name, **({"y": y} if y else {})}
    write_json(os.path.join(assets, "blockstates", "memory_prop.json"), {"variants": variants})
    variants = {}
    for i, (name, fn) in enumerate(WALLS.items()):
        write_png(os.path.join(tdir, "wall_" + name + ".png"), N, N, tex(fn, 900 + i))
        write_json(os.path.join(assets, "models", "block", "memory", "wall_" + name + ".json"),
                   {"parent": "minecraft:block/cube_all", "textures": {"all": "scpkorku:block/memory/wall_" + name}})
        variants["kind=" + name] = {"model": "scpkorku:block/memory/wall_" + name}
    write_json(os.path.join(assets, "blockstates", "memory_wall.json"), {"variants": variants})


if __name__ == "__main__":
    print(", ".join(k.upper() for k in props()))
    print(", ".join(k.upper() for k in WALLS))
    for k, v in props().items():
        model(v)
