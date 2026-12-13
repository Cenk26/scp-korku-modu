"""SCP-1861 dokuları: kanlı yağmur, sıçrayan damla, dalgıç ve denizaltı. generate_assets.py çağırır."""
import math
import random

CLEAR = (0, 0, 0, 0)


# ---------------------------------------------------------------- yapı taşları
def clamp(v, lo=0.0, hi=1.0):
    return max(lo, min(hi, v))


def mix(a, b, t):
    t = clamp(t)
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def shade(c, k):
    return tuple(v * k for v in c)


def rgba(c, a=255):
    return tuple(int(clamp(v, 0, 255)) for v in c[:3]) + (a,)


class Noise:
    """Yumuşak leke gürültüsü, 0-1. period verilirse o aralıkta dikişsiz tekrarlar."""

    def __init__(self, seed):
        rnd = random.Random(seed)
        self.v = [rnd.random() for _ in range(4096)]

    def _at(self, x, y, px, py):
        if px:
            x %= px
        if py:
            y %= py
        return self.v[(x * 73 + y * 1231 + x * y * 7) & 4095]

    def smooth(self, x, y, size, px=0, py=0):
        x, y = x / size, y / size
        px, py = round(px / size), round(py / size)
        x0, y0 = math.floor(x), math.floor(y)
        fx, fy = x - x0, y - y0
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = self._at(x0, y0, px, py) * (1 - fx) + self._at(x0 + 1, y0, px, py) * fx
        b = self._at(x0, y0 + 1, px, py) * (1 - fx) + self._at(x0 + 1, y0 + 1, px, py) * fx
        return a * (1 - fy) + b * fy

    def fractal(self, x, y, size, px=0, py=0):
        return (self.smooth(x, y, size, px, py) * 0.55 + self.smooth(x + 64, y, size / 2, px, py) * 0.3
                + self.smooth(x, y + 64, size / 4, px, py) * 0.15)


# ---------------------------------------------------------------- yağmur
def blood_rain(w=64, h=256):
    """Açık renkli damla izleri; rengi oyun verir (sıradan yağmurdan kırmızıya geçebilsin diye)."""
    rnd = random.Random(1861)
    px = [[CLEAR] * w for _ in range(h)]
    for _ in range(42):
        x, y0, length = rnd.randrange(w), rnd.randrange(h), rnd.randint(10, 34)
        wide = rnd.random() < 0.25
        top = rnd.randint(70, 165)
        for i in range(length):
            y = (y0 + i) % h
            a = int(top * (i / length) ** 0.8)  # kuyruğu silik, ucu iri
            v = 205 + int(50 * i / length)
            for k in range(2 if wide else 1):
                xx = (x + k) % w
                if a > px[y][xx][3]:
                    px[y][xx] = (v, v, v, a)
    return px


def splash(kind):
    grids = ["........|........|........|...d....|..drd...|..rRr...|...r....|........",
             "........|........|..d.....|.drd....|..r..d..|....drd.|.....r..|........",
             "........|........|........|........|.d...d..|.r.d.r..|..rRr...|...r....",
             "........|........|........|...dd...|..drrd..|..rRRr..|...rr...|........"]
    pal = {"d": (74, 6, 10, 255), "r": (124, 10, 16, 255), "R": (168, 26, 30, 255)}
    return [[pal.get(c, CLEAR) for c in row] for row in grids[kind].split("|")]


# ---------------------------------------------------------------- dalgıç (128 birim, 256 piksel)
S = 2
N1, N2 = Noise(1), Noise(2)


def copper(x, y, w, h, gx, gy):
    """Kararmış bakır; kenarlarda ve altta yeşil pas."""
    n = N1.fractal(gx, gy, 7)
    c = mix((118, 70, 38), (168, 108, 62), n)
    edge = min(x, y, w - 1 - x, h - 1 - y)
    if edge == 0:
        c = shade(c, 0.62)
    elif edge == 1:
        c = shade(c, 1.14)
    green = clamp((N2.fractal(gx, gy, 6) - 0.5) * 3.2 + (y / max(1, h - 1) - 0.55) * 0.7)
    return mix(c, (72, 112, 94), green * 0.75)


def canvas(x, y, w, h, gx, gy):
    """Islak, kirli kanvas: dikey kıvrımlar, alta doğru koyulaşan ıslaklık, kan lekeleri."""
    fold = math.sin(gx * 0.9 + N1.smooth(gx, gy, 9) * 6) * 0.5 + 0.5
    c = mix((86, 82, 62), (128, 121, 92), fold * 0.6 + N1.fractal(gx, gy, 4) * 0.5)
    if (gx + gy) % 2 == 0:
        c = shade(c, 0.95)  # dokuma
    c = shade(c, 1.0 - 0.28 * y / max(1, h - 1))
    stain = clamp((N2.fractal(gx, gy * 0.6, 8) - 0.56) * 5)
    c = mix(c, (78, 24, 20), stain * 0.7)
    if x in (0, w - 1):
        c = shade(c, 0.8)
    return c


def lead(x, y, w, h, gx, gy):
    c = mix((62, 64, 68), (96, 98, 100), N1.fractal(gx, gy, 5))
    edge = min(x, y, w - 1 - x, h - 1 - y)
    if edge == 0:
        c = shade(c, 0.6)
    elif edge == 1 and (x == 1 or y == 1):
        c = shade(c, 1.25)
    return c


def leather(x, y, w, h, gx, gy):
    c = mix((44, 34, 27), (70, 53, 40), N1.fractal(gx, gy, 4))
    return shade(c, 0.75) if min(x, w - 1 - x) == 0 else c


def rubber(x, y, w, h, gx, gy):
    c = mix((26, 25, 26), (44, 42, 42), N1.fractal(gx, gy, 3))
    return shade(c, 0.6) if y % 3 == 0 else c


def window(x, y, w, h, gx, gy):
    """Yuvarlak lomboz: pirinç çerçeve, içeride bulanık kırmızı su, içi görünmez."""
    cx, cy = (w - 1) / 2, (h - 1) / 2
    d = math.hypot(x - cx, y - cy) / (min(w, h) / 2)
    if d > 0.79:
        c = mix((126, 92, 48), (176, 136, 76), N1.fractal(gx, gy, 3))
        if d > 1.02:
            c = shade(c, 0.72)
        return c
    level = cy * 0.55 + math.sin(x * 1.3) * 0.5  # giysinin içindeki su seviyesi
    c = (9, 8, 10) if y < level else mix((44, 10, 12), (14, 5, 7), (y - level) / h * 1.6)
    if abs(x - cx * 0.6) + abs(y - cy * 0.55) < 1.1:
        c = (146, 156, 160)  # camdaki parıltı
    return shade(c, 0.6) if d > 0.66 else c


def rivets(inner, step=6, inset=1, color=(196, 148, 92)):
    def paint(x, y, w, h, gx, gy):
        c = inner(x, y, w, h, gx, gy)
        if y in (inset, h - 1 - inset) and x % step == step // 2:
            return color
        if y in (inset + 1, h - inset) and x % step == step // 2:
            return shade(c, 0.6)
        return c
    return paint


def barred(inner):
    """Yan lombozun önündeki demir kafes."""
    def paint(x, y, w, h, gx, gy):
        c = inner(x, y, w, h, gx, gy)
        return (96, 70, 38) if x in (w // 2, ) or y in (h // 2, ) else c
    return paint


def box(px, u, v, w, h, d, paint, faces=None):
    """Minecraft kutu açılımı. faces: yüze özel boya (front, back, left, right, top, bottom)."""
    faces = faces or {}
    layout = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
              "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
    dim = {"top": 1.08, "bottom": 0.7, "right": 0.92, "left": 0.92}
    for name, (fu, fv, fw, fh) in layout.items():
        p = faces.get(name, paint)
        W, H = fw * S, fh * S
        for y in range(H):
            for x in range(W):
                gx, gy = fu * S + x, fv * S + y
                px[gy][gx] = rgba(shade(p(x, y, W, H, gx, gy), dim.get(name, 1.0)))


def boot(x, y, w, h, gx, gy):
    return lead(x, y, w, h, gx, gy) if y >= h - 2 else leather(x, y, w, h, gx, gy)


def cap(x, y, w, h, gx, gy):
    """Çizmenin pirinç burnu."""
    return copper(x, y, w, h, gx, gy) if y < h - 2 else lead(x, y, w, h, gx, gy)


def belt(x, y, w, h, gx, gy):
    c = leather(x, y, w, h, gx, gy)
    return lead(x % 6, y, 6, h, gx, gy) if x % 8 > 1 else c


def weight(x, y, w, h, gx, gy):
    c = lead(x, y, w, h, gx, gy)
    return shade(c, 0.55) if 2 <= y <= 5 and x in (w // 2 - 1, w // 2) else c


def diver():
    px = [[CLEAR] * (128 * S) for _ in range(128 * S)]
    riveted = rivets(copper)
    box(px, 0, 0, 9, 7, 7, copper)
    box(px, 32, 0, 7, 9, 7, copper)
    box(px, 60, 0, 7, 7, 9, copper)
    box(px, 92, 0, 5, 5, 1, copper, {"front": window})
    box(px, 104, 0, 1, 4, 4, copper, {"right": barred(window)})
    box(px, 92, 8, 2, 2, 2, copper)
    box(px, 100, 8, 2, 6, 2, rubber)
    box(px, 0, 16, 9, 2, 9, rivets(copper, 4, 1))
    box(px, 36, 16, 10, 5, 7, riveted)
    box(px, 0, 30, 8, 9, 5, canvas)
    box(px, 70, 16, 5, 4, 1, weight)
    box(px, 36, 30, 9, 2, 6, belt)
    box(px, 0, 46, 4, 9, 4, canvas)
    box(px, 32, 46, 5, 1, 5, copper)
    box(px, 16, 46, 4, 4, 4, leather)
    box(px, 0, 60, 4, 9, 4, canvas)
    box(px, 16, 60, 5, 3, 6, boot, {"front": cap})
    return px


# ---------------------------------------------------------------- giysiden dökülenler
def remains():
    """128x128. Üst yarı: göz küresi (enlem-boylam, ortası gözbebeği). Alt yarı: diş kutuları."""
    size = 128
    px = [[CLEAR] * size for _ in range(size)]
    veins = Noise(1864)
    for y in range(64):
        for x in range(size):
            lat, lon = (y + 0.5) / 64 * math.pi, ((x + 0.5) / size - 0.5) * math.tau
            a = math.degrees(math.acos(clamp(math.sin(lat) * math.cos(lon), -1, 1)))  # gözbebeğinden uzaklık
            turn = math.atan2(math.cos(lat), math.sin(lat) * math.sin(lon))
            c = mix((226, 219, 205), (196, 178, 158), N1.fractal(x, y, 14))
            # Kılcal damarlar arkaya doğru kalınlaşır.
            line = abs(veins.fractal(turn * 9 + 40, a * 0.10, 2.2) - 0.5)
            reach = clamp((a - 32) / 80)
            if line < 0.02 + 0.07 * reach:
                c = mix(c, (150, 26, 22), 0.35 + 0.55 * reach)
            c = mix(c, (128, 24, 22), clamp((a - 128) / 26))
            if a > 160:
                c = mix((92, 20, 18), (150, 60, 48), N1.fractal(x, y, 3))  # kopmuş sinir
            if a < 31:
                c = mix((92, 116, 124), (150, 164, 160), veins.fractal(turn * 14, a * 0.06, 1.2))
                if a > 26:
                    c = shade(c, 0.45)
                if a < 15:
                    c = (10, 8, 9)
            if math.hypot(x - size * 0.5 - 5, y - 26) < 2.4:
                c = (240, 244, 244)  # ıslak parıltı
            px[y][x] = rgba(c)

    def enamel(x, y, w, h, gx, gy):
        c = mix((226, 214, 178), (196, 170, 118), N1.fractal(gx, gy, 5))
        return mix(c, (120, 40, 30), 0.5) if y > h * 0.8 else c

    def root(x, y, w, h, gx, gy):
        return mix((188, 150, 104), (132, 48, 36), clamp(y / h + 0.3 * N1.fractal(gx, gy, 3)))

    box(px, 0, 32, 2, 2, 2, enamel)
    box(px, 8, 32, 1, 2, 1, root)
    return px


# ---------------------------------------------------------------- gözsüz bedenler
def drowned_skin(x, y, w, h, gx, gy):
    """Suda beklemiş ten: soluk, yeşile çalan, altından mor damarlar geçen."""
    c = mix((128, 140, 128), (172, 178, 160), N1.fractal(gx, gy, 6))
    vein = abs(N2.smooth(gx, gy, 5) - 0.5)
    if vein < 0.035:
        c = mix(c, (92, 88, 108), 0.45)
    return mix(c, (74, 96, 78), clamp((N2.fractal(gx + 40, gy, 7) - 0.6) * 3))


def faceless(nose=False):
    """Yüz: gözlerin ve ağzın yeri belli belirsiz çukur, üstü dümdüz deri."""
    def paint(x, y, w, h, gx, gy):
        c = drowned_skin(x, y, w, h, gx, gy)
        u, v = (x + 0.5) / w, (y + 0.5) / h
        for ex in (0.27, 0.73):
            d = math.hypot((u - ex) / 0.17, (v - 0.50) / 0.13)
            c = shade(c, 1.0 - 0.34 * clamp(1.15 - d))
        c = shade(c, 1.0 - 0.14 * clamp(1.0 - math.hypot((u - 0.5) / 0.26, (v - 0.80) / 0.06)))
        return c
    return paint


def weeds(x, y, w, h, gx, gy):
    """Yosun tutmuş saç: aşağı sarkan ıslak tutamlar."""
    c = mix((20, 26, 22), (48, 58, 42), N1.smooth(gx, gy * 0.3, 2))
    return shade(c, 1.15) if int(N2.smooth(gx, 0, 1) * 10) % 3 == 0 else c


def scalp(x, y, w, h, gx, gy):
    """Başın yanları ve arkası: saç tutam tutam biter."""
    end = h * (0.45 + 0.5 * N2.smooth(gx, 3, 2))
    return weeds(x, y, w, h, gx, gy) if y < end else drowned_skin(x, y, w, h, gx, gy)


def brow(nose=False):
    face = faceless(nose)
    def paint(x, y, w, h, gx, gy):
        return weeds(x, y, w, h, gx, gy) if y < h * (0.14 + 0.16 * N2.smooth(gx, 9, 2)) else face(x, y, w, h, gx, gy)
    return paint


def cloth(dark, light, button=False, hem=0):
    """Çürümüş kumaş: delikler, yosun, altta saçaklar."""
    def paint(x, y, w, h, gx, gy):
        c = mix(dark, light, N1.fractal(gx, gy, 5))
        if (x + y) % 2:
            c = shade(c, 0.94)
        c = mix(c, (58, 78, 52), clamp((N2.fractal(gx, gy, 7) - 0.55) * 4) * 0.7)
        if button and x in (w // 2 - 1, w // 2) and y % 5 == 2 and y < h - 4:
            return (150, 120, 66) if x == w // 2 - 1 else (96, 74, 40)
        if button and x == w // 2 + 1:
            c = shade(c, 0.6)
        if hem and y >= h - 1 - hem * N2.smooth(gx, 5, 1.5):
            return drowned_skin(x, y, w, h, gx, gy)
        return c
    return paint


def body_sailor():
    """Oyuncu kaplaması yerleşiminde: mürettebattan biri."""
    px = [[CLEAR] * (64 * S) for _ in range(64 * S)]
    coat, trousers = cloth((24, 30, 42), (48, 56, 70), hem=3), cloth((40, 38, 34), (70, 66, 56), hem=7)
    box(px, 0, 0, 8, 8, 8, scalp, {"front": brow(), "top": weeds, "bottom": drowned_skin})
    box(px, 16, 16, 8, 12, 4, coat, {"front": cloth((24, 30, 42), (48, 56, 70), button=True)})
    for u, v in ((40, 16), (32, 48)):
        box(px, u, v, 4, 12, 4, cloth((24, 30, 42), (48, 56, 70), hem=9), {"bottom": drowned_skin})
    for u, v in ((0, 16), (16, 48)):
        box(px, u, v, 4, 12, 4, trousers, {"bottom": drowned_skin})
    return px


def body_villager():
    """Köylü kaplaması yerleşiminde."""
    px = [[CLEAR] * (64 * S) for _ in range(64 * S)]
    robe = cloth((58, 42, 32), (98, 74, 54))
    box(px, 0, 0, 8, 10, 8, drowned_skin, {"front": faceless(True)})
    box(px, 24, 0, 2, 4, 2, drowned_skin)
    box(px, 16, 20, 8, 12, 6, robe)
    box(px, 0, 38, 8, 20, 6, cloth((58, 42, 32), (98, 74, 54), hem=5))
    box(px, 44, 22, 4, 8, 4, robe)
    box(px, 40, 38, 8, 4, 4, robe)
    box(px, 0, 22, 4, 12, 4, cloth((44, 38, 34), (74, 64, 54), hem=6))
    return px


# ---------------------------------------------------------------- denizaltı (256 x 256, 32 piksel = 1 blok)
LETTERS = {
    "H": "X...X|X...X|X...X|XXXXX|X...X|X...X|X...X", "M": "X...X|XX.XX|X.X.X|X.X.X|X...X|X...X|X...X",
    "S": ".XXXX|X....|X....|.XXX.|....X|....X|XXXX.", "W": "X...X|X...X|X...X|X.X.X|X.X.X|XX.XX|X...X",
    "I": ".XXX.|..X..|..X..|..X..|..X..|..X..|.XXX.", "N": "X...X|XX..X|X.X.X|X..XX|X...X|X...X|X...X",
    "T": "XXXXX|..X..|..X..|..X..|..X..|..X..|..X..", "E": "XXXXX|X....|X....|XXXX.|X....|X....|XXXXX",
    "R": "XXXX.|X...X|X...X|XXXX.|X.X..|X..X.|X...X", " ": ".....|.....|.....|.....|.....|.....|.....",
}
PN, RN = Noise(11), Noise(12)


def steel(gx, gy, px=0, py=0):
    return mix((46, 50, 52), (74, 79, 80), PN.fractal(gx, gy, 16, px, py))


def rust(c, gx, gy, amount, px=0, py=0):
    r = clamp((RN.fractal(gx, gy, 16, px, py) - 0.62 + amount) * 4)
    return mix(c, mix((72, 38, 24), (102, 58, 34), PN.smooth(gx, gy, 4, px, py)), r * 0.85)


def hull_pixel(x, y):
    """y: 0 sırt, 128 karina. Su çizgisi 55 dolayında; altı yosunlu ve midyeli."""
    c = steel(x, y, 128)
    streak = RN.smooth(x, 0, 4, 128) * clamp(y / 50)  # yukarıdan akan pas
    c = rust(c, x, y, 0.10 + streak * 0.12, 128)
    if x % 32 == 0 or y % 32 == 8:
        c = shade(c, 0.55)  # saç birleşimi
    elif x % 32 == 1 or y % 32 == 9:
        c = shade(c, 1.15)
    if (x % 32 in (3, 30) and y % 5 == 0) or (y % 32 in (5, 12) and x % 5 == 0):
        c = shade(c, 1.4)  # perçin
    wet = clamp((y - 50 + PN.smooth(x, 5, 8, 128) * 8) / 8)
    c = mix(c, (30, 40, 30), wet * 0.65)
    weed = clamp((PN.fractal(x + 40, y, 8, 128) - 0.5) * 5) * wet
    c = mix(c, (44, 62, 34), weed * 0.8)
    if wet > 0.6 and PN.v[(x // 2 * 31 + y // 2 * 977) & 4095] > 0.988:
        c = (148, 142, 122)  # midye
    return c


def deck_pixel(x, y):
    """Ahşap ızgara güverte."""
    plank = y // 5
    c = mix((58, 48, 38), (88, 74, 56), PN.fractal(x * 0.4 + plank * 37, y * 3, 8) * 0.7 + PN.v[plank * 13 & 4095] * 0.3)
    if y % 5 == 0:
        return shade(c, 0.28)
    if x in (12, 13, 50, 51) and y % 5 == 2:
        return (36, 32, 30)
    return rust(c, x, y, -0.02)


def tower_text(px, text, cx, y0):
    x = cx - len(text) * 6 // 2
    for ch in text:
        for j, row in enumerate(LETTERS[ch].split("|")):
            for i, cell in enumerate(row):
                if cell != "X":
                    continue
                gx, gy = x + i, y0 + j
                worn = RN.smooth(gx, gy, 3)
                if worn > 0.1:
                    old = px[gy][gx]
                    px[gy][gx] = rgba(mix(old, (196, 188, 164), 0.7 + worn * 0.3))
        x += 6


def submarine():
    px = [[CLEAR] * 256 for _ in range(256)]
    for y in range(128):
        for x in range(128):
            px[y][x] = rgba(hull_pixel(x, y))
    for y in range(64):
        for x in range(64):
            px[y][128 + x] = rgba(deck_pixel(x, y))
            c = rust(steel(x, y, 64, 64), x, y, 0.08, 64, 64)
            if x % 16 == 8 and y % 16 == 8:
                c = shade(c, 1.35)
            if x % 32 == 0 or y % 32 == 0:
                c = shade(c, 0.75)
            px[64 + y][128 + x] = rgba(c)
            # kapak: yuvarlak, çevresi cıvatalı
            d = math.hypot(x - 31.5, y - 31.5)
            a = math.atan2(y - 31.5, x - 31.5) % (math.pi / 6)
            c = rust(steel(x + 70, y, 64, 64), x, y, 0.14)
            if 24 < d < 26 or 12 < d < 13:
                c = shade(c, 0.5)
            elif 27 < d < 30 and abs(a - math.pi / 12) < 0.06:
                c = (150, 112, 66)
            px[64 + y][192 + x] = rgba(c)
    for y in range(32):
        for x in range(32):
            c = mix((112, 82, 40), (172, 132, 68), PN.fractal(x, y, 8, 32))
            px[y][192 + x] = rgba(mix(c, (70, 108, 90), clamp((RN.fractal(x, y, 8) - 0.55) * 4) * 0.7))
            d = math.hypot(x - 15.5, y - 15.5) / 16
            px[y][224 + x] = rgba(mix((255, 244, 206), (236, 176, 92), d * d))
    # kule duvarı: 0-61 kıç, 61-128 iskele düzlüğü, 128-189 baş, 189-256 sancak düzlüğü
    for y in range(80):
        for x in range(256):
            c = rust(steel(x, y + 300, 256), x, y, 0.06 + RN.smooth(x, 0, 4, 256) * 0.1 * clamp(y / 40), 256)
            if x % 32 == 0 or y == 40:
                c = shade(c, 0.6)
            if y in (4, 37, 43) and x % 6 == 0:
                c = shade(c, 1.4)
            px[128 + y][x] = rgba(shade(c, 1.0 - 0.2 * y / 80))
    # gemi adı iki yanda, iki satır
    for cx in (95, 222):
        tower_text(px, "HMS", cx, 128 + 12)
        tower_text(px, "WINTERS", cx, 128 + 22)
        tower_text(px, "HEIMER", cx, 128 + 46)
    return px
