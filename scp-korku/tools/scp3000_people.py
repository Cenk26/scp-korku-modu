"""SCP-3000'in anılarındaki insanların dokuları: dönemine göre giyinmiş, yüzleri silinmiş tanımadık insanlar.
scp3000_assets.py çağırır. Bölgeler client/MemoryPersonModel ile aynı: 128 x 64 birim, birim başına 2 piksel."""
import os
import random

W, H, S = 256, 128, 2
# parça: (u, v, genişlik, boy, derinlik), MemoryPersonModel ile aynı
PARTS = {
    "head": (0, 0, 8, 8, 8), "hair": (32, 0, 8, 8, 8), "brim": (64, 0, 12, 1, 12), "crown": (64, 13, 8, 4, 8),
    "body": (0, 16, 8, 12, 4), "coat": (24, 16, 8, 12, 4), "arm": (48, 16, 4, 6, 4), "hand": (48, 26, 4, 6, 4),
    "leg": (0, 32, 4, 6, 4), "shin": (16, 32, 4, 6, 4), "skirt": (32, 36, 8, 9, 4), "lap": (0, 42, 4, 6, 4),
    "bun": (16, 42, 4, 4, 3), "tail": (16, 49, 3, 8, 2), "back": (96, 13, 8, 6, 2), "beard": (96, 21, 8, 4, 1),
    "veil": (96, 29, 9, 13, 1), "shoe": (0, 52, 4, 2, 5),
}

SKINS = {"pale": (224, 188, 160), "fair": (214, 172, 140), "tan": (190, 142, 108), "olive": (172, 128, 96), "brown": (128, 88, 64), "wan": (206, 196, 184)}
HAIRS = {"black": (34, 28, 28), "dark": (58, 42, 32), "brown": (92, 62, 42), "red": (134, 72, 42), "blond": (182, 146, 92), "grey": (150, 146, 140), "white": (214, 210, 202)}


def mul(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


class Sheet:
    def __init__(self, name):
        self.px = [[(0, 0, 0, 0)] * W for _ in range(H)]
        self.rnd = random.Random(name)

    def face(self, part, side):
        u, v, w, h, d = (n * S for n in PARTS[part])
        return {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
                "backside": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}[side]

    def paint(self, part, side, fn):
        """fn(x, y, w, h) -> renk, None (dokunma) ya da "clear"."""
        x0, y0, w, h = self.face(part, side)
        for y in range(h):
            for x in range(w):
                c = fn(x, y, w, h)
                if c == "clear":
                    self.px[y0 + y][x0 + x] = (0, 0, 0, 0)
                elif c is not None:
                    self.px[y0 + y][x0 + x] = (*c[:3], 255)

    def cloth(self, part, color, top=1.06, bottom=0.84, pattern=None, sides=("right", "front", "left", "backside", "top", "bottom"), rows=None):
        """Kumaş: yukarıdan aşağı koyulaşır, kenarları gölgeli, birkaç kıvrımlı. rows: yalnız bu satırlar (piksel)."""
        r = self.rnd
        for side in sides:
            _, _, w, h = self.face(part, side)
            folds = {r.randrange(w): r.choice((0.88, 0.92, 1.07)) for _ in range(max(1, w // 5))}
            shade = {"right": 0.94, "left": 0.94, "backside": 0.97, "top": 1.05, "bottom": 0.72}.get(side, 1.0)

            def at(x, y, w, h, side=side, folds=folds, shade=shade):
                if rows and side not in ("top", "bottom") and not rows[0] <= y < rows[1]:
                    return None
                if rows and side in ("top", "bottom") and not (side == "top" and rows[0] == 0):
                    return None
                c = pattern(x, y, side) if pattern else None
                c = c or color
                k = shade * (top + (bottom - top) * y / max(1, h - 1)) * folds.get(x, 1.0) * r.uniform(0.965, 1.035)
                if side not in ("top", "bottom") and x in (0, w - 1):
                    k *= 0.9
                return mul(c, k)
            self.paint(part, side, at)

    def skin(self, tone):
        for p in ("head", "hand", "body", "arm", "leg", "shin", "lap"):
            self.cloth(p, tone, 1.03, 0.92)

    def head(self, tone, hair, length=8, fringe=3, part=None, bald=False, glasses=False, brow=True):
        """Yüz, parmakla ovulmuş eski bir fotoğraf gibi: göz çukurları ve ağız yalnız birer gölge, yana doğru bulaşmış."""
        r = self.rnd
        rows = [r.uniform(-0.6, 0.6) for _ in range(16)]

        def face(x, y, w, h):
            dx = x + rows[y] * 1.6
            k = 1.04 - 0.012 * y - 0.006 * (dx - 7.5) ** 2 * 0.35
            for cx in (4.2, 10.8):
                q = ((dx - cx) / 2.5) ** 2 + ((y - 7.4) / 1.7) ** 2
                if q < 1.6:
                    k *= 0.62 + 0.24 * q
            if 7 <= x <= 8 and 7 <= y <= 10:
                k *= 1.07
            if y == 11 and 6 <= x <= 9:
                k *= 0.86
            if y in (12, 13):
                q = abs(dx - 7.5) / 3.6
                if q < 1:
                    k *= (0.8 if y == 12 else 0.92) + 0.12 * q
            c = mul(tone, k * r.uniform(0.975, 1.025))
            # ovulmuş yerde kâğıdın sarısı
            if r.random() < 0.10 and y > 4:
                c = mix(c, (236, 220, 186), 0.28)
            return c
        self.paint("head", "front", face)
        # kulak
        for side in ("right", "left"):
            self.paint("head", side, lambda x, y, w, h: mul(tone, 0.86) if 7 <= x <= 9 and 7 <= y <= 10 else None)
        strands = [r.uniform(0.82, 1.14) for _ in range(64)]

        def strand(x, y, h=16):
            return mul(hair, strands[x % 64] * (1.12 - 0.3 * y / h) * r.uniform(0.95, 1.05))
        if bald:
            for side in ("right", "left", "backside"):
                self.paint("head", side, lambda x, y, w, h, side=side: strand(x, y) if 5 <= y <= 11 and (side == "backside" or (x > 9 if side == "right" else x < 6)) else None)
            return
        # saç dibi (başın kendisinde) ve üst katman
        self.paint("head", "top", lambda x, y, w, h: strand(x, 1))
        self.paint("hair", "top", lambda x, y, w, h: strand(x, 1) if part is None or x != part else mul(hair, 0.62))
        self.paint("head", "backside", lambda x, y, w, h: strand(x, y) if y < 13 else None)
        cut = length * S

        def side_hair(x, y, w, h, front_right):
            depth = x if front_right else w - 1 - x      # 0 ense, w-1 yüz tarafı
            edge = cut if depth < 9 else min(cut, 9 if depth < 13 else 6)
            return strand(x, y) if y < edge - (x * 5 % 4 == 0) else "clear"
        self.paint("hair", "right", lambda x, y, w, h: side_hair(x, y, w, h, True))
        self.paint("hair", "left", lambda x, y, w, h: side_hair(x, y, w, h, False))
        self.paint("hair", "backside", lambda x, y, w, h: strand(x, y) if y < cut - (x * 5 % 3 == 0) else "clear")

        def bangs(x, y, w, h):
            f = fringe * S
            if part is not None:
                f = min(f + 3, int(f - 2 + abs(x - part) * 0.55))
            if y < f - (x * 5 % 3 == 0):
                return strand(x, y)
            if cut > 12 and (x < 2 or x > w - 3):
                return strand(x, y)
            return "clear"
        self.paint("hair", "front", bangs)
        if brow:
            self.paint("head", "front", lambda x, y, w, h: mix(mul(tone, 0.9), hair, 0.35) if y == 5 and x in (2, 3, 4, 5, 10, 11, 12, 13) else None)
        if glasses:
            self.glasses()
        for p in ("bun", "tail", "back", "beard"):
            for side in ("right", "front", "left", "backside", "top", "bottom"):
                self.paint(p, side, lambda x, y, w, h: strand(x + 3, y, h))

    def glasses(self):
        rim = (40, 34, 30)

        def at(x, y, w, h):
            if y in (6, 9) and x in (2, 3, 4, 5, 10, 11, 12, 13) or y in (7, 8) and x in (1, 6, 9, 14) or y == 7 and x in (7, 8):
                return rim
            if y in (7, 8) and x in (2, 3, 4, 5, 10, 11, 12, 13):
                return (226, 226, 214) if (x + y) % 4 else (246, 246, 238)
            return None
        self.paint("hair", "front", at)
        self.paint("hair", "right", lambda x, y, w, h: rim if y == 7 and x > 7 else None)
        self.paint("hair", "left", lambda x, y, w, h: rim if y == 7 and x < 8 else None)

    def shoes(self, color):
        self.cloth("shoe", color, 1.15, 0.75)

    def sleeves(self, color, pattern=None, long=True, cuff=None, part="arm"):
        self.cloth("arm", color, 1.04, 0.92, pattern)
        if long:
            self.cloth("hand", color, 0.95, 0.88, pattern, rows=(0, 8))
            if cuff:
                self.cloth("hand", cuff, 1, 1, sides=("right", "front", "left", "backside"), rows=(7, 9))

    def trousers(self, color, pattern=None):
        for p in ("leg", "shin"):
            self.cloth(p, color, 1.0, 0.88, pattern)
        # ütü izi
        for p in ("leg", "shin"):
            self.paint(p, "front", lambda x, y, w, h: mul(color, 1.14) if x == 4 else None)

    def skirt(self, color, pattern=None, stockings=None):
        self.cloth("skirt", color, 1.02, 0.78, pattern)
        self.cloth("lap", color, 1.02, 0.86, pattern)
        self.cloth("leg", stockings or color, 0.95, 0.9)
        if stockings:
            self.cloth("shin", stockings, 1.0, 0.92)
        w = self.face("skirt", "front")[2]
        for side in ("front", "backside", "right", "left"):
            self.paint("skirt", side, lambda x, y, w, h: mul(color, 0.7 + 0.1 * (y < 4)) if x % 5 == 2 and y > 2 and pattern is None else None)

    def jacket(self, color, shirt, tie=None, pattern=None, vest=None):
        """Ceket: yakaları, düğmesi, cebi; içinde gömlek ve kravat."""
        self.cloth("body", vest or shirt, 1.0, 0.9)
        self.cloth("coat", color, 1.05, 0.86, pattern)
        dark = mul(color, 0.68)

        def front(x, y, w, h):
            v = max(0, 5 - y // 2)          # açıklığın yarı genişliği
            c = abs(x - 7.5)
            if y < 11 and c < v:
                if tie and c < (1.2 if y != 1 else 1.8):
                    return mul(tie, 1.1 - 0.02 * y)
                return mul(shirt if y < 8 or not vest else vest, 1.0 - 0.01 * y)
            if y < 12 and v <= c < v + 1.6:
                return mul(color, 1.2)
            if 7 <= x <= 7 and y >= 11:
                return dark
            if x == 9 and y in (12, 16):
                return (24, 20, 18)
            if y == 15 and (1 <= x <= 4 or 11 <= x <= 14):
                return dark
            if y == 6 and 11 <= x <= 13:
                return (230, 226, 214)
            return None
        self.paint("coat", "front", front)
        self.paint("coat", "backside", lambda x, y, w, h: dark if x == 7 and y > 15 else mul(color, 1.18) if y < 2 and 3 < x < 12 else None)

    def buttons(self, part, x, ys, color):
        self.paint(part, "front", lambda px, py, w, h: color if px in (x, x + 1) and py in ys else None)

    def collar(self, part, color, depth=4):
        self.paint(part, "front", lambda x, y, w, h: mul(color, 1.0 - 0.05 * y) if y < depth and abs(x - 7.5) > y * 0.7 and 1 < x < 14 else mul(color, 0.72) if y == depth and 2 < x < 13 else None)
        self.paint(part, "backside", lambda x, y, w, h: color if y < 3 and 1 < x < 14 else None)


def floral(base, a, b, seed):
    rnd = random.Random(seed)
    dots = [(rnd.randrange(16), rnd.randrange(24), rnd.choice((a, b))) for _ in range(17)]

    def at(x, y, side):
        for dx, dy, c in dots:
            if abs(x - dx) + abs(y - dy) <= 1:
                return mul(c, 0.8) if (x, y) == (dx, dy) else c
        return base
    return at


def stripes(a, b, n=4, vertical=False):
    return lambda x, y, side: a if ((x if vertical else y) // n) % 2 else b


def tweed(base):
    return lambda x, y, side: mul(base, 0.84) if (x + y) % 4 == 0 else mul(base, 1.12) if (x - y) % 5 == 0 else base


def plaid(base, line):
    return lambda x, y, side: mix(base, line, 0.55) if x % 6 == 1 or y % 6 == 2 else base


WHITE, CREAM, BLACK, NAVY = (232, 228, 218), (222, 208, 178), (34, 32, 36), (42, 50, 78)


def smock(s, tone, hair, girl, **kw):
    """Siyah önlük, beyaz yaka."""
    s.skin(tone)
    s.head(tone, hair, **kw)
    c = (38, 38, 46)
    s.cloth("body", c)
    s.cloth("coat", c, 1.1, 0.86)
    s.collar("coat", (240, 238, 230), 5)
    s.buttons("coat", 7, (8, 12, 16, 20), (206, 202, 190))
    s.sleeves(c)
    s.paint("coat", "front", lambda x, y, w, h: (150, 40, 40) if girl and y in (4, 5) and 6 <= x <= 9 else None)
    if girl:
        s.skirt(c, stockings=(226, 224, 216))
    else:
        s.trousers((70, 72, 80))
        s.cloth("skirt", c, 1.0, 0.8)
        s.cloth("lap", c, 1.0, 0.86)
    s.shoes((30, 26, 24))


def suit(s, tone, hair, color, shirt=WHITE, tie=None, pattern=None, vest=None, trousers=None, **kw):
    s.skin(tone)
    s.head(tone, hair, **kw)
    s.jacket(color, shirt, tie, pattern, vest)
    s.sleeves(color, pattern, cuff=shirt)
    s.trousers(trousers or color, pattern if not trousers else None)
    s.shoes((32, 24, 20))


def dress(s, tone, hair, color, pattern=None, long=True, stockings=None, apron=None, belt=None, **kw):
    s.skin(tone)
    s.head(tone, hair, **kw)
    s.cloth("body", color, pattern=pattern)
    s.cloth("coat", color, pattern=pattern)
    s.paint("coat", "front", lambda x, y, w, h: mul(tone, 0.97) if y < 4 and abs(x - 7.5) < 4 - y else None)
    s.sleeves(color, pattern, long)
    s.skirt(color, pattern, stockings)
    if belt:
        for side in ("front", "backside", "right", "left"):
            s.paint("coat", side, lambda x, y, w, h: belt if y in (18, 19) else None)
    if apron:
        s.paint("coat", "front", lambda x, y, w, h: mul(apron, 1.0 - 0.008 * y) if y > 7 and 3 <= x <= 12 or y <= 7 and x in (4, 11) else None)
        s.paint("skirt", "front", lambda x, y, w, h: mul(apron, 0.96 - 0.012 * y) if 2 <= x <= 13 and y < 14 else None)
    s.shoes((44, 30, 26))


def scarf(s, color, pattern=None):
    """Baş örtüsü: saçın üst katmanını kaplar, yüzün çevresinde kalır."""
    s.cloth("hair", color, 1.06, 0.86, pattern)
    s.paint("hair", "front", lambda x, y, w, h: "clear" if y > 3 and 2 <= x <= 13 and y < 15 else None)
    s.cloth("back", color, 0.95, 0.8, pattern)


def hat(s, color, band):
    s.cloth("brim", color, 1.0, 0.9)
    s.cloth("crown", color, 1.08, 0.9)
    for side in ("front", "backside", "right", "left"):
        s.paint("crown", side, lambda x, y, w, h: band if y >= h - 3 else None)


def coat(s, color, pattern=None, belt=None, double=False):
    """Palto: gövdeyi ve bacakların üstünü örter (etek parçası paltonun eteği olur)."""
    s.cloth("coat", color, pattern=pattern)
    s.sleeves(color, pattern)
    s.cloth("skirt", color, 0.98, 0.78, pattern)
    s.cloth("lap", color, 0.98, 0.86, pattern)
    s.paint("coat", "front", lambda x, y, w, h: mul(color, 1.2) if y < 9 and 1.5 < abs(x - 7.5) < 6 - y * 0.4 else mul(color, 0.66) if x == 8 and y > 6 else None)
    s.paint("skirt", "front", lambda x, y, w, h: mul(color, 0.6) if x == 8 else None)
    for x in (5, 11) if double else (6,):
        s.buttons("coat", x, (9, 13, 17), (28, 24, 20))
    if belt:
        for side in ("front", "backside", "right", "left"):
            s.paint("coat", side, lambda x, y, w, h: belt if y in (19, 20) else None)


def cap(s, color, badge=None):
    s.cloth("crown", color, 1.1, 0.95)
    s.cloth("brim", mul(color, 0.5))
    if badge:
        s.paint("crown", "front", lambda x, y, w, h: badge if 6 <= x <= 9 and 2 <= y <= 5 else None)


def surgeon(s, tone, color):
    s.skin(tone)
    s.head(tone, HAIRS["dark"], length=3, fringe=1)
    s.cloth("hair", color, 1.05, 0.95, rows=(0, 7))
    s.paint("hair", "front", lambda x, y, w, h: mul(color, 1.0 - 0.02 * (y % 3)) if y >= 9 else "clear" if y >= 6 else None)
    for side in ("right", "left"):
        s.paint("hair", side, lambda x, y, w, h, side=side: "clear" if y >= 7 and not (y in (9, 13)) else mul(color, 0.9) if y in (9, 13) else None)
    s.paint("hair", "backside", lambda x, y, w, h: "clear" if y >= 9 else None)
    dress_like(s, color)
    s.cloth("hand", (206, 204, 190), 1.05, 0.95)          # eldiven
    s.paint("coat", "front", lambda x, y, w, h: mix(color, (96, 26, 24), 0.75) if (x - 9) ** 2 / 9 + (y - 15) ** 2 / 14 < 1 and (x * 5 + y * 3) % 7 else None)
    s.shoes((210, 210, 204))


def dress_like(s, color):
    s.cloth("body", color)
    s.cloth("coat", color)
    s.sleeves(color)
    s.trousers(mul(color, 0.92))
    s.cloth("skirt", color, 0.98, 0.82)
    s.cloth("lap", color, 0.98, 0.86)


def people():
    """ad -> Sheet; adlar MemoryPersonEntity.Look ile aynı."""
    out = {}

    def new(name):
        out[name] = Sheet(name)
        return out[name]
    K, A = SKINS, HAIRS
    # okul
    suit(new("teacher"), K["fair"], A["grey"], (104, 84, 62), WHITE, (96, 34, 34), tweed((104, 84, 62)), trousers=(66, 58, 52), length=5, fringe=2, part=4, glasses=True)
    smock(new("boy1"), K["fair"], A["brown"], False, length=4, fringe=3)
    smock(new("boy2"), K["olive"], A["black"], False, length=3, fringe=2)
    smock(new("boy3"), K["pale"], A["blond"], False, length=4, fringe=3, part=10)
    smock(new("girl1"), K["pale"], A["dark"], True, length=7, fringe=4)
    smock(new("girl2"), K["tan"], A["black"], True, length=5, fringe=3, part=7)
    smock(new("girl3"), K["fair"], A["red"], True, length=5, fringe=3, part=7)
    # beşik
    m = new("mother")
    dress(m, K["pale"], A["dark"], (196, 158, 160), floral((198, 164, 164), (156, 84, 92), (232, 216, 206), 3), length=8, fringe=3, part=6, stockings=K["pale"])
    f = new("father")
    suit(f, K["fair"], A["dark"], CREAM, CREAM, trousers=(84, 72, 60), length=4, fringe=2, part=11)
    f.cloth("coat", CREAM, pattern=stripes(CREAM, (206, 190, 158), 2, True))
    f.collar("coat", WHITE, 3)
    for side in ("front", "backside"):
        f.paint("coat", side, lambda x, y, w, h: (92, 52, 38) if x in (3, 4, 11, 12) and y > 1 else None)
    # cenaze
    suit(new("mourner1"), K["fair"], A["dark"], BLACK, WHITE, (20, 18, 20), length=4, fringe=2, part=5)
    h = new("mourner2")
    suit(h, K["olive"], A["grey"], (40, 36, 38), WHITE, (18, 16, 18), length=5, fringe=1)
    hat(h, (32, 30, 32), (16, 14, 16))
    w = new("mourner3")
    dress(w, K["pale"], A["brown"], (30, 28, 34), stockings=(48, 42, 46), length=8, fringe=3, part=9, belt=(16, 14, 18))
    w = new("mourner4")
    dress(w, K["tan"], A["grey"], (36, 32, 38), stockings=(40, 36, 38), length=8, fringe=2)
    scarf(w, (24, 22, 28), lambda x, y, side: (70, 66, 76) if (x * 3 + y * 5) % 13 == 0 else None)
    w = new("mourner5")
    dress(w, K["fair"], A["blond"], (32, 30, 36), stockings=(36, 32, 36), length=7, fringe=2)
    hat(w, (28, 26, 30), (92, 88, 92))
    # sofra
    suit(new("dad"), K["fair"], A["brown"], (74, 86, 64), WHITE, (110, 72, 40), vest=(74, 86, 64), trousers=(82, 70, 56), length=4, fringe=2, part=4)
    dress(new("mom"), K["pale"], A["red"], (92, 116, 122), floral((96, 120, 126), (222, 206, 170), (58, 76, 84), 8), apron=(228, 220, 204), stockings=K["pale"], length=7, fringe=3, part=8)
    g = new("grandpa")
    suit(g, K["tan"], A["white"], (112, 84, 58), CREAM, None, stripes((112, 84, 58), (98, 72, 50), 3), trousers=(74, 66, 60), length=4, bald=True)
    g.paint("beard", "front", lambda x, y, w, h: "clear" if y > 5 and (x < 3 or x > 12) else None)
    # kel başın çevresindeki saç: beyaz sakalın dokusu
    for side in ("front", "right", "left", "backside", "top", "bottom"):
        g.paint("beard", side, lambda x, y, w, h: mul(A["white"], 1.0 - 0.03 * y - 0.06 * (x % 3)) if y < 6 or 3 <= x <= 12 else "clear")
    n = new("grandma")
    dress(n, K["fair"], A["white"], (86, 66, 84), floral((88, 68, 88), (150, 122, 142), (60, 46, 62), 12), stockings=(96, 82, 76), length=5, fringe=2, part=7, glasses=True)
    shawl = (150, 138, 120)
    for side in ("front", "backside", "right", "left"):
        n.paint("coat", side, lambda x, y, w, h: mul(shawl, 1.05 - 0.02 * y - 0.09 * ((x + y) % 3 == 0)) if y < 9 and not (side == "front" and abs(x - 7.5) < 1.5 + y * 0.35) else None)
    n.cloth("arm", shawl, 1.0, 0.85, lambda x, y, side: mul(shawl, 0.9) if (x + y) % 3 == 0 else None)
    k = new("kid")
    suit(k, K["pale"], A["blond"], (164, 60, 48), length=5, fringe=4, trousers=(64, 74, 100))
    k.cloth("coat", (164, 60, 48), pattern=stripes((164, 60, 48), (224, 208, 176), 4))
    k.sleeves((164, 60, 48), stripes((164, 60, 48), (224, 208, 176), 4))
    # kumsal
    a = new("shore1")
    suit(a, K["tan"], A["dark"], WHITE, WHITE, trousers=(196, 178, 142), length=4, fringe=2, part=10)
    a.cloth("coat", WHITE)
    a.collar("coat", WHITE, 4)
    a.buttons("coat", 7, (7, 11, 15, 19), (170, 160, 140))
    a.sleeves(WHITE, long=False)
    hat(a, (214, 188, 132), (92, 52, 40))
    a = new("shore2")
    dress(a, K["tan"], A["brown"], (218, 200, 160), stripes((226, 214, 186), (150, 172, 178), 3, True), long=False, length=8, fringe=3, part=6)
    a.cloth("shin", K["tan"])
    hat(a, (222, 198, 144), (150, 172, 178))
    a = new("shore3")
    dress(a, K["pale"], A["red"], (180, 92, 80), floral((186, 98, 84), (236, 216, 184), (140, 60, 56), 21), long=False, length=8, fringe=3)
    a.cloth("shin", K["pale"])
    a = new("shore4")
    suit(a, K["olive"], A["black"], (98, 120, 134), WHITE, trousers=(120, 108, 88), length=4, fringe=2)
    a.cloth("coat", (98, 120, 134), pattern=stripes((98, 120, 134), (222, 218, 204), 3))
    a.sleeves((98, 120, 134), stripes((98, 120, 134), (222, 218, 204), 3), long=False)
    # hastane
    surgeon(new("surgeon1"), K["wan"], (112, 148, 138))
    surgeon(new("surgeon2"), K["fair"], (104, 138, 132))
    n = new("nurse")
    dress(n, K["pale"], A["dark"], (222, 226, 224), stockings=(228, 226, 220), length=6, fringe=2, part=8, belt=(120, 140, 160))
    n.cloth("crown", (236, 238, 234))
    n.paint("crown", "front", lambda x, y, w, h: (160, 40, 40) if (x in (7, 8) and 1 <= y <= 6) or (y in (3, 4) and 5 <= x <= 10) else None)
    # tren
    c = new("conductor")
    suit(c, K["fair"], A["grey"], NAVY, WHITE, (20, 20, 28), length=4, fringe=1)
    c.buttons("coat", 5, (12, 16, 20), (206, 170, 84))
    c.buttons("coat", 10, (12, 16, 20), (206, 170, 84))
    cap(c, NAVY, (206, 170, 84))
    t = new("traveller1")
    suit(t, K["wan"], A["black"], (128, 112, 84), WHITE, (60, 50, 50), trousers=(60, 56, 54), length=4, fringe=1)
    coat(t, (132, 116, 88), belt=(92, 76, 54), double=True)
    hat(t, (92, 80, 62), (44, 36, 30))
    t = new("traveller2")
    dress(t, K["fair"], A["brown"], (110, 48, 50), stockings=(70, 58, 56), length=7, fringe=3)
    coat(t, (112, 50, 52), plaid((112, 50, 52), (190, 150, 110)))
    scarf(t, (186, 164, 126), lambda x, y, side: (150, 70, 60) if x % 7 == 2 or y % 7 == 3 else None)
    t = new("soldier")
    suit(t, K["olive"], A["dark"], (92, 90, 66), (120, 116, 90), None, trousers=(86, 84, 62), length=3, fringe=1)
    coat(t, (92, 90, 66), belt=(60, 42, 28))
    cap(t, (84, 82, 58), (180, 150, 80))
    # sahne ve düğün
    suit(new("formal1"), K["fair"], A["black"], (28, 28, 34), WHITE, (24, 22, 26), length=4, fringe=2, part=5)
    suit(new("formal2"), K["olive"], A["grey"], (64, 58, 66), WHITE, (120, 40, 48), length=5, fringe=2, glasses=True)
    suit(new("formal3"), K["brown"], A["black"], (62, 46, 40), CREAM, (170, 134, 70), vest=(120, 96, 60), length=3, fringe=1)
    dress(new("gown1"), K["pale"], A["dark"], (112, 34, 44), long=False, length=8, fringe=3, part=6, stockings=(160, 130, 118), belt=(196, 164, 96))
    dress(new("gown2"), K["tan"], A["black"], (46, 84, 80), long=False, length=6, fringe=3, stockings=(140, 112, 94), belt=(206, 190, 150))
    dress(new("gown3"), K["fair"], A["blond"], (176, 150, 108), floral((178, 152, 110), (214, 196, 158), (138, 110, 76), 31), long=False, length=7, fringe=3, part=9)
    b = new("bride")
    lace = lambda x, y, side: (232, 226, 216) if (x + y) % 6 == 0 or (x - y) % 6 == 0 else (250, 247, 240)
    dress(b, K["fair"], A["dark"], (238, 234, 226), lace, length=8, fringe=3, part=7, stockings=(236, 232, 224), belt=(214, 200, 176))
    b.skirt((240, 236, 228), lace, (236, 232, 224))
    b.cloth("shin", (238, 234, 226), pattern=lace)
    for side in ("front", "backside", "right", "left"):
        b.paint("veil", side, lambda x, y, w, h: (246, 244, 238) if (x + y) % 2 == 0 or y < 3 or y > h - 3 or x in (0, w - 1) else "clear")
    b.paint("hair", "top", lambda x, y, w, h: (246, 244, 236) if (x + y) % 3 else (206, 196, 180))
    # duvak başın iki yanından omuzlara iner
    for side in ("right", "left"):
        b.paint("hair", side, lambda x, y, w, h, side=side: ((246, 244, 238) if (x + y) % 3 else (216, 210, 202)) if (x if side == "right" else w - 1 - x) < 8 else None)
    b.paint("back", "backside", lambda x, y, w, h: (244, 241, 234))
    b.shoes((236, 232, 224))
    return out


def generate(assets, write_png):
    for name, sheet in people().items():
        write_png(os.path.join(assets, "textures", "entity", "memory", name + ".png"), W, H, sheet.px)


if __name__ == "__main__":
    print(" ".join(people()))
