"""SCP-3000'in derisi ve kafası: çok yaşlı, midye ve yosun kaplı, yaralı (kullanıcının seçtiği "kadim" tasarım).
scp3000_assets.py çağırır. Kafa bölgeleri Scp3000HeadModel, gövdeninki Scp3000BodyView ile aynı: 128 x 64, blok başına
4 piksel, boyuna dikişsiz; yan 0-36 (alttan sırta), sırt 36-64, karın 64-92, yüzgeç 92-100, kuyruk ucu 100-128."""
import os
import random

from scp1861_textures import rgba

CLEAR = (0, 0, 0, 0)


def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def k(c, f):
    return tuple(max(0, min(255, v * f)) for v in c)


class Veins:
    """Dallanan ince çizgiler (damar, çatlak, yara). Boyuna dikişsiz."""

    def __init__(self, seed, w, h, count, length, wander=0.6):
        rnd = random.Random(seed)
        self.d = {}
        for _ in range(count):
            x, y = rnd.randrange(w), rnd.randrange(h)
            dx, dy = rnd.choice((-1, 0, 1)), rnd.choice((-1, 1))
            for i in range(rnd.randrange(length // 2, length)):
                self.d[(x % w, y % h)] = 1.0 - i / length
                if rnd.random() < wander:
                    dx = max(-1, min(1, dx + rnd.choice((-1, 1))))
                if rnd.random() < 0.6:
                    x += dx
                if dx == 0 or rnd.random() < 0.7:
                    y += dy

    def at(self, x, y):
        return self.d.get((x, y), 0.0)


def noise(seed, w, h):
    rnd = random.Random(seed)
    return [[rnd.random() for _ in range(w)] for _ in range(h)]


def body(color, back, belly, fin, seed):
    """color(x, y, jit) yan rengi."""
    j = noise(seed, 128, 64)
    px = [[CLEAR] * 128 for _ in range(64)]
    for y in range(64):
        for x in range(128):
            if x < 36:
                # alttan sırta: karın, yan, sırt
                c = belly(x, y, j[y][x]) if x < 5 else mix(belly(x, y, j[y][x]), color(x, y, j[y][x]), min(1.0, (x - 4) / 5)) if x < 9 else color(x, y, j[y][x])
            elif x < 64:
                c = back(x, y, j[y][x])
            elif x < 92:
                c = belly(x, y, j[y][x])
            elif x < 100:
                c = fin(x - 92, y, j[y][x])
            else:
                c = color(x, y, j[y][x])
            px[y][x] = c if c == CLEAR else rgba(c)
    return px


class Head:
    def __init__(self, skin, seed):
        self.j = noise(seed, 128, 128)
        self.px = [[rgba(skin(x, y, self.j[y][x])) for x in range(128)] for y in range(128)]
        self.glow = [[CLEAR] * 128 for _ in range(128)]

    def fill(self, x0, y0, x1, y1, at):
        for y in range(y0, y1):
            for x in range(x0, x1):
                c = at(x - x0, y - y0, self.j[y][x])
                self.px[y][x] = c if c == CLEAR else rgba(c)

    def shine(self, x0, y0, x1, y1, at):
        for y in range(y0, y1):
            for x in range(x0, x1):
                c = at(x - x0, y - y0)
                if c:
                    self.glow[y][x] = tuple(int(v) for v in c) + (255,)

    def mouth(self, a, b, belly, skull, snout, jaw):
        """Kutuların (g, y, d) alt yüzleri ağzın tavanı, çenenin üstü tabanı."""
        flesh = lambda x, y, j: b if y % 3 == 0 or (x + y) % 7 == 0 else a
        (w, h, d), (sw, sh, sd), (jw, jh, jd) = skull, snout, jaw
        self.fill(d + w, 0, d + w * 2, d, flesh)
        self.fill(sd + sw, 26, sd + sw * 2, 26 + sd, flesh)
        self.fill(jd, 41, jd + jw, 41 + jd, flesh)
        self.fill(jd + jw, 41, jd + jw * 2, 41 + jd, belly)


def kadim():
    scars, cracks = Veins(21, 128, 64, 9, 46, 0.25), Veins(22, 128, 64, 34, 16)
    rnd = random.Random(23)
    shells = [(rnd.randrange(8, 64), rnd.randrange(64), rnd.choice((1.6, 2.2, 3.0))) for _ in range(46)]
    moss = [(rnd.randrange(14, 64), rnd.randrange(64), rnd.uniform(3, 7)) for _ in range(16)]

    def near(items, x, y, wrap):
        best = 9.0
        for sx, sy, r in items:
            dy = abs(y - sy)
            best = min(best, (abs(x - sx) ** 2 + min(dy, wrap - dy) ** 2) ** 0.5 / r)
        return best

    def shell(d, j):
        return (38, 36, 32) if d < 0.35 else (206, 198, 178) if d < 0.75 else (150, 142, 124)

    def make(sc, cr, sh, mo, wrap, lit=1.0):
        def skin(x, y, j):
            c = k((88, 86, 78), lit * (0.84 if j < 0.22 else 1.1 if j > 0.88 else 1.0))
            c = mix(c, (66, 66, 62), 0.6 * (((x // 3) * 3 + (y // 5) * 5) % 4 == 0))
            if cr.at(x, y) > 0:
                c = (44, 43, 40)
            if near(mo, x, y, wrap) + j * 0.5 < 1.0:
                c = (62, 84, 44) if j > 0.45 else (46, 66, 36)
            if sc.at(x, y) > 0:
                c = (168, 146, 134)
            d = near(sh, x, y, wrap)
            return shell(d, j) if d < 1.0 else c
        return skin

    side = make(scars, cracks, shells, moss, 64)
    fin = lambda x, y, j: CLEAR if x > 3 + (y * 7 % 5) else (58, 72, 46) if j > 0.5 else (52, 52, 46)
    skin = body(side, make(scars, cracks, shells, moss, 64, 0.92), lambda x, y, j: k((132, 124, 106), 0.88 if j < 0.3 else 1.0), fin, 24)
    hs = [(rnd.randrange(128), rnd.randrange(66), rnd.choice((1.4, 2.0))) for _ in range(30)]
    h = Head(make(Veins(25, 128, 128, 12, 30, 0.25), Veins(26, 128, 128, 46, 14), hs, [(rnd.randrange(128), rnd.randrange(66), 4) for _ in range(9)], 128), 27)
    h.mouth((92, 52, 50), (60, 34, 34), lambda x, y, j: (132, 124, 106), (16, 7, 18), (13, 6, 7), (15, 5, 19))
    h.fill(70, 0, 94, 12, lambda x, y, j: (58, 72, 46) if j > 0.5 else (52, 52, 46))
    h.fill(100, 0, 106, 7, lambda x, y, j: (150, 132, 88) if j < 0.3 or y > 4 else (186, 170, 122))
    h.fill(108, 0, 116, 4, lambda x, y, j: (20, 16, 10) if (x % 2, y % 2) == (1, 1) else (226, 178, 84))
    h.fill(116, 0, 120, 3, lambda x, y, j: (186, 170, 122))
    h.fill(70, 32, 86, 39, lambda x, y, j: (66, 64, 58) if j < 0.6 else (84, 82, 74))
    h.fill(0, 70, 5, 77, lambda x, y, j: (196, 150, 140))
    h.fill(20, 70, 36, 77, lambda x, y, j: (40, 38, 34) if y < 4 and x % 4 in (1, 2) and y in (1, 2) else (212, 204, 184) if j > 0.35 else (164, 154, 134))
    h.fill(44, 68, 53, 85, lambda x, y, j: CLEAR if (x % 4) == 3 or y > 8 and x % 2 or j < 0.12 else (70, 98, 48) if j > 0.5 else (48, 72, 38))
    h.fill(70, 44, 74, 57, lambda x, y, j: (104, 74, 46) if j > 0.4 else (82, 56, 34))
    h.fill(76, 44, 84, 47, lambda x, y, j: (128, 78, 48) if j > 0.5 else (98, 92, 86))
    h.fill(86, 44, 103, 55, lambda x, y, j: CLEAR if (x + y) % 2 else (124, 82, 56))
    h.fill(100, 8, 110, 16, lambda x, y, j: (96, 34, 34) if x in (0, 9) or y == 7 else (60, 58, 52))
    h.fill(70, 18, 98, 30, lambda x, y, j: (128, 84, 80) if (x * 3 + y) % 5 else (98, 60, 60))
    h.shine(108, 0, 116, 4, lambda x, y: None if (x % 2, y % 2) == (1, 1) else (214, 150, 60))
    return skin, h.px, h.glow


def generate(tex, write_png):
    skin, head, eyes = kadim()
    base = os.path.join(tex, "entity", "scp3000_")
    write_png(base + "skin.png", 128, 64, skin)
    write_png(base + "head.png", 128, 128, head)
    write_png(base + "head_eyes.png", 128, 128, eyes)
