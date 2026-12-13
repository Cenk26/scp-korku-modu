"""SCP-1861, denizaltının içi: blok dokuları, modeller, başlığın camı, boyut dosyaları. generate_assets.py çağırır."""
import math
import os
import random

from scp1861_textures import CLEAR, Noise, clamp, mix, rgba, shade

P, Q = Noise(21), Noise(22)
N = 32


def image(w, h, paint):
    return [[rgba(paint(x, y)) if paint(x, y) else CLEAR for x in range(w)] for y in range(h)]


# ---------------------------------------------------------------- yüzeyler
def paintwork(x, y, seed=0, wear=0.0):
    """Kirli, kabarmış eski boya; altından pas çıkar. Dikişsiz döner."""
    c = mix((98, 110, 94), (130, 140, 116), P.fractal(x + seed * 37, y + seed * 11, 16, N if not seed else 0, N if not seed else 0))
    flake = clamp((Q.fractal(x + seed * 53, y + seed * 29, 8) - 0.60 + wear) * 7)
    c = mix(c, mix((74, 44, 30), (116, 66, 40), P.smooth(x, y, 3)), flake)
    run = clamp(Q.smooth(x + seed * 17, 0, 3) - 0.62) * 2.2 * (y / N)  # aşağı akan pas
    return mix(c, (70, 38, 26), run)


def rivet(c, x, y, spots):
    for rx, ry in spots:
        d = math.hypot(x - rx, y - ry)
        if d < 1.5:
            return shade(c, 1.35 if x + y < rx + ry else 0.7)
        if d < 2.3 and y >= ry:
            return shade(c, 0.72)
    return c


def wall(seed):
    edge = [(3.5, 3.5), (3.5, 14), (3.5, 24.5), (28.5, 3.5), (28.5, 14), (28.5, 24.5)]

    def paint(x, y):
        c = paintwork(x, y, seed, 0.05 * seed)
        if x in (0, 31) or y in (0, 31):
            c = shade(c, 0.55)
        elif x == 1 or y == 1:
            c = shade(c, 1.14)
        return rivet(c, x, y, edge)
    return image(N, N, paint)


def bulkhead():
    def paint(x, y):
        c = rust(mix((58, 62, 63), (86, 91, 90), P.fractal(x, y, 16, N, N)), x, y, 0.06)
        if y % 16 in (0, 15) or x % 16 in (0, 15):
            c = shade(c, 0.6)
        return rivet(c, x, y, [(8 + 16 * i, 4 + 16 * j) for i in range(2) for j in range(2)] + [(8 + 16 * i, 12 + 16 * j) for i in range(2) for j in range(2)])
    return image(N, N, paint)


def rust(c, x, y, amount):
    return mix(c, mix((66, 36, 24), (104, 60, 36), P.smooth(x, y, 4, N, N)), clamp((Q.fractal(x, y, 16, N, N) - 0.6 + amount) * 4) * 0.85)


def floor():
    """Baklava desenli sac; oluklarında kara su."""
    def paint(x, y):
        c = rust(mix((58, 58, 56), (82, 80, 76), P.fractal(x, y, 16, N, N)), x, y, 0.08)
        u, v = (x + y) % 8, (x - y) % 8
        if (x // 8 + y // 8) % 2 == 0 and u in (3, 4) and 1 <= v <= 6:
            c = shade(c, 1.45 if u == 3 else 1.15)
        elif (x // 8 + y // 8) % 2 == 1 and v in (3, 4) and 1 <= u <= 6:
            c = shade(c, 1.45 if v == 3 else 1.15)
        c = mix(c, (20, 12, 11), clamp((Q.fractal(x + 9, y + 5, 16, N, N) - 0.5) * 3) * 0.7)
        return shade(c, 0.5) if x == 0 or y == 0 else c
    return image(N, N, paint)


def porthole():
    """Dışarıda kan karışmış su; camın ardında bir şey varmış gibi."""
    base = wall(3)

    def paint(x, y):
        d = math.hypot(x - 15.5, y - 15.5)
        if d > 13.2:
            return base[y][x][:3]
        if d > 9.2:
            c = mix((112, 82, 44), (166, 126, 70), P.fractal(x, y, 6))
            c = mix(c, (66, 98, 82), clamp((Q.fractal(x, y, 5) - 0.52) * 4) * 0.7)
            a = math.atan2(y - 15.5, x - 15.5) % (math.pi / 4)
            if abs(a - math.pi / 8) < 0.11 and 10.4 < d < 12.2:
                return (196, 158, 96)
            return shade(c, 0.6 if d > 12.4 or d < 9.9 else 1.0)
        deep = mix((44, 10, 12), (9, 4, 7), clamp(d / 9 + (y - 12) * 0.03))
        # solgun bir yüz: gözü ve ağzı yok
        face = clamp(1.25 - math.hypot((x - 17) / 3.6, (y - 17) / 5.0)) * 0.5
        deep = mix(deep, (118, 96, 90), face)
        if abs((x - 11) + (y - 10) * 0.8) < 1.0 and d < 7.5:
            deep = mix(deep, (150, 150, 150), 0.35)
        return deep
    return image(N, N, paint)


def gauges():
    base = wall(4)
    dials = [(10, 11, 7.2, 2.3), (23.5, 9.5, 5.2, 0.4), (22, 23, 6.6, 4.2)]

    def paint(x, y):
        for cx, cy, r, needle in dials:
            dx, dy = x - cx, y - cy
            d = math.hypot(dx, dy)
            if d > r + 0.4:
                continue
            if d > r - 1.2:
                return mix((104, 76, 40), (170, 130, 74), P.smooth(x, y, 3))
            c = mix((176, 168, 138), (128, 112, 82), Q.smooth(x, y, 4))
            a = math.atan2(dy, dx)
            if d > r - 2.6 and abs((a % (math.pi / 4)) - math.pi / 8) > 0.28:
                return (44, 38, 30)
            along = dx * math.cos(needle) + dy * math.sin(needle)
            if abs(dx * math.sin(needle) - dy * math.cos(needle)) < 0.75 and -1 < along < r - 2:
                return (132, 18, 18)
            return c
        return base[y][x][:3]
    return image(N, N, paint)


def lamp(lit):
    """Sol yarı cam, sağ yarı demir."""
    def paint(x, y):
        if x < 8:
            if lit:
                return mix((255, 226, 168), (226, 142, 66), math.hypot(x - 3.5, y - 5) / 8)
            return mix((58, 46, 38), (30, 24, 22), P.smooth(x, y, 3))
        return rust(mix((52, 52, 50), (78, 77, 72), P.fractal(x, y, 5)), x, y, 0.05)
    return image(16, 16, paint)


def pipes():
    """Üst yarı bakır boru, alt yarı boyalı demir; uzunluğuna yuvarlak gölgeli."""
    def paint(x, y):
        k = math.sin(math.pi * ((y % 16) + 0.5) / 16)
        if y < 16:
            c = mix((96, 58, 34), (150, 96, 56), P.fractal(x, y, 8, N))
            c = mix(c, (66, 106, 90), clamp((Q.fractal(x, y, 8, N) - 0.5) * 4) * 0.8)
        else:
            c = rust(mix((70, 60, 52), (92, 80, 66), P.fractal(x, y, 8, N)), x, y, 0.14)
        return shade(c, 0.45 + 0.75 * k)
    return image(N, N, paint)


def iron():
    return image(16, 16, lambda x, y: rust(mix((48, 48, 47), (72, 71, 68), P.fractal(x, y, 8, 16, 16)), x, y, 0.1))


def hatch(size=64):
    """Yuvarlak, cıvatalı, kaburgalı kapak."""
    mid = (size - 1) / 2

    def paint(x, y):
        d = math.hypot(x - mid, y - mid) / mid
        a = math.atan2(y - mid, x - mid)
        c = rust(mix((50, 54, 55), (78, 82, 82), P.fractal(x, y, 16)), x // 2, y // 2, 0.12)
        if d > 0.97:
            return shade(c, 0.4)
        if 0.80 < d:
            if abs((a % (math.pi / 6)) - math.pi / 12) < 0.055 and 0.85 < d < 0.93:
                return (150, 116, 70)
            return shade(c, 1.1)
        if 0.75 < d:
            return shade(c, 0.35)
        if 0.36 < d < 0.40:
            return shade(c, 0.5)
        if d > 0.4 and abs((a % (math.pi / 3)) - math.pi / 6) < 0.05 / max(d, 0.2):
            return shade(c, 1.3)
        return shade(c, 0.95 - 0.1 * (y - mid) / mid)
    return image(size, size, paint)


def canvas():
    """Küflü ranza şiltesi."""
    def paint(x, y):
        c = mix((92, 86, 66), (126, 116, 88), P.fractal(x, y, 8, N, N))
        c = shade(c, 0.93) if (x + y) % 2 else c
        c = mix(c, (58, 22, 18), clamp((Q.fractal(x + 3, y + 8, 16, N, N) - 0.56) * 5) * 0.8)
        return shade(c, 0.6) if x % 16 == 0 else c
    return image(N, N, paint)


SUIT = ["................",
        ".....bbbbbb.....",
        "....bBBBBBBb....",
        "....bBggggBb....",
        "....bBgkkgBb....",
        "....bBggggBb....",
        ".....bbbbbb.....",
        "...dCCbBBbCCd...",
        "..dCCcCbbCcCCd..",
        "..dCcdCCCCdcCd..",
        "..dCcdCcCcdcCd..",
        "..bBbdllllLbBb..",
        ".....dCccCd.....",
        ".....dCddCd.....",
        ".....dCddCd.....",
        "....kkk..kkk...."]
SUIT_PAL = {"b": (92, 56, 30, 255), "B": (168, 110, 62, 255), "g": (122, 96, 56, 255), "k": (22, 14, 16, 255),
            "d": (62, 58, 44, 255), "C": (130, 122, 92, 255), "c": (98, 92, 70, 255), "l": (74, 74, 78, 255), "L": (98, 98, 102, 255)}


def helmet_view(w=480, h=270):
    """Başlığın içinden görünüş: yuvarlak cam, pirinç çerçeve, kenarda buğu ve damlalar."""
    rnd = random.Random(1861)
    drops = [(rnd.uniform(60, w - 60), rnd.uniform(20, h - 20), rnd.uniform(1.6, 3.6)) for _ in range(34)]
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            dx, dy = (x - w / 2) / (w * 0.475), (y - h / 2) / (h * 0.52)
            d = (abs(dx) ** 2.6 + abs(dy) ** 2.6) ** (1 / 2.6)
            if d > 1.0:
                # pirinç çerçeve, dışarı doğru karanlık
                k = clamp((d - 1.0) / 0.10)
                c = mix((74, 52, 28), (12, 9, 7), k)
                c = shade(c, 0.6 + 0.7 * P.smooth(x, y, 12))
                if d < 1.018:
                    c = (24, 17, 10)
                row.append(rgba(c, 255))
                continue
            edge = clamp((d - 0.74) / 0.26)
            a = 205 * edge ** 2.2
            fog = 46 * clamp((d - 0.55) / 0.4) * P.fractal(x, y, 40)
            c = mix((10, 8, 7), (120, 128, 122), fog / max(1.0, a + fog))
            for ox, oy, r in drops:
                q = math.hypot(x - ox, (y - oy) * 0.8)
                if q < r and d > 0.55:
                    # camdaki su damlası: altı koyu, kenarında soluk parıltı
                    c, a, fog = ((150, 156, 150), 62 * q / r, 0) if y < oy else ((16, 10, 10), 70 * q / r, 0)
            row.append(rgba(c, int(clamp(a + fog, 0, 235))))
        px.append(row)
    return px


# ---------------------------------------------------------------- modeller
def cube(a, b, faces, **extra):
    return dict({"from": a, "to": b, "faces": faces}, **extra)


def same(tex, uv=None, names=("north", "south", "east", "west", "up", "down")):
    return {n: ({"texture": tex, "uv": uv} if uv else {"texture": tex}) for n in names}


def along(tex, v0, v1):
    """x boyunca uzanan boru: dokunun v0-v1 şeridi dört yanını sarar."""
    f = {"uv": [0, v0, 16, v1], "texture": tex}
    return {"north": f, "south": f, "up": f, "down": f}


def pipe_model():
    return {"parent": "block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
            "textures": {"p": "scpkorku:block/sub_pipes", "i": "scpkorku:block/sub_iron", "particle": "scpkorku:block/sub_pipes"},
            "elements": [
                cube([0, 11, 12], [16, 15, 15], along("#p", 0, 8)), cube([0, 12, 11], [16, 14, 16], along("#p", 0, 8)),
                cube([0, 6, 13], [16, 9, 15], along("#p", 8, 16)), cube([0, 6.5, 12.5], [16, 8.5, 15.5], along("#p", 8, 16)),
                cube([7, 10.5, 10.5], [9, 15.5, 16], same("#p", [0, 1, 2, 7])),
                cube([2, 5, 12], [3, 16, 16], same("#i", [0, 0, 1, 11]))]}


def ladder_model():
    iron_ = same("#i", [0, 0, 2, 16])
    els = [cube([2, 0, 13], [4, 16, 15], iron_), cube([12, 0, 13], [14, 16, 15], iron_)]
    els += [cube([4, y, 13.5], [12, y + 1, 14.5], same("#i", [0, 4, 8, 5])) for y in (2, 6, 10, 14)]
    return {"parent": "block/block", "render_type": "minecraft:cutout", "textures": {"i": "scpkorku:block/sub_iron", "particle": "scpkorku:block/sub_iron"}, "elements": els}


def hatch_model():
    """Üç blok enindeki yuvarlak kapak ve el çarkı, tek bloktan taşarak çizilir."""
    r = 22
    els = []
    for hx, hy in ((22, 9), (19, 14), (14, 19), (9, 22)):
        x0, x1, y0, y1 = 8 - hx, 8 + hx, 8 - hy, 8 + hy
        uv = [(r - hx) / (2 * r) * 16, (r - hy) / (2 * r) * 16, (r + hx) / (2 * r) * 16, (r + hy) / (2 * r) * 16]
        side = same("#i", [0, 0, 16, 3], ("east", "west", "up", "down"))
        els.append(cube([x0, y0, 13], [x1, y1, 16], dict({"north": {"uv": uv, "texture": "#h"}}, **side)))
    wheel = same("#i")
    for a, b in (([1, 2, 10], [2, 14, 11]), ([14, 2, 10], [15, 14, 11]), ([2, 1, 10], [14, 2, 11]), ([2, 14, 10], [14, 15, 11]),
                 ([2, 7.5, 10], [14, 8.5, 11]), ([7.5, 2, 10], [8.5, 14, 11]), ([7, 7, 10], [9, 9, 13])):
        els.append(cube(a, b, wheel))
    return {"parent": "block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
            "textures": {"h": "scpkorku:block/sub_hatch", "i": "scpkorku:block/sub_iron", "particle": "scpkorku:block/sub_iron"}, "elements": els}


def lamp_model(lit):
    glass = cube([6, 10, 6], [10, 14, 10], same("#l", [0, 0, 8, 10]))
    if lit:
        glass["forge_data"] = {"block_light": 15, "sky_light": 15}
        glass["shade"] = False
    els = [cube([4.5, 14, 4.5], [11.5, 16, 11.5], same("#l", [8, 0, 16, 4])), glass]
    metal = same("#l", [9, 0, 10, 6])
    # kafes: dört köşede ince teller, altta ve ortada halka
    e, f = 5.4, 10.6
    for a, b in [([x, 9.4, z], [x + 0.4, 14, z + 0.4]) for x in (e, f - 0.4) for z in (e, f - 0.4)] + [
            r for y in (9.4, 11.8) for r in (([e, y, e], [f, y + 0.4, e + 0.4]), ([e, y, f - 0.4], [f, y + 0.4, f]),
                                             ([e, y, e], [e + 0.4, y + 0.4, f]), ([f - 0.4, y, e], [f, y + 0.4, f]))]:
        els.append(cube(a, b, metal))
    name = "scpkorku:block/sub_lamp" + ("" if lit else "_off")
    return {"parent": "block/block", "render_type": "minecraft:cutout", "textures": {"l": name, "particle": name}, "elements": els}


def bunk_model():
    return {"parent": "block/block", "textures": {"c": "scpkorku:block/sub_canvas", "i": "scpkorku:block/sub_iron", "particle": "scpkorku:block/sub_canvas"},
            "elements": [
                cube([0, 3, 1.5], [16, 7, 16], {"up": {"texture": "#c", "uv": [0, 0, 16, 14.5]}, "north": {"texture": "#c", "uv": [0, 0, 16, 4]},
                                               "down": {"texture": "#c"}}),
                cube([0, 1.5, 0], [16, 4.5, 1.5], same("#i", [0, 0, 16, 3])),
                cube([0, 1.5, 1.5], [16, 3, 16], {"down": {"texture": "#i"}})]}


FACINGS = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}, "down": {"x": 90}, "up": {"x": 270}}


def generate(assets, data, write_png, write_json, from_grid):
    block = os.path.join(assets, "textures", "block")
    for name, px in {"sub_wall": wall(0), "sub_wall_2": wall(1), "sub_wall_3": wall(2), "sub_bulkhead": bulkhead(), "sub_floor": floor(),
                     "sub_porthole": porthole(), "sub_gauges": gauges(), "sub_lamp": lamp(True), "sub_lamp_off": lamp(False),
                     "sub_pipes": pipes(), "sub_iron": iron(), "sub_hatch": hatch(), "sub_canvas": canvas()}.items():
        write_png(os.path.join(block, name + ".png"), len(px[0]), len(px), px)
    write_png(os.path.join(assets, "textures", "item", "diving_suit.png"), 16, 16, from_grid(SUIT, SUIT_PAL))
    view = helmet_view()
    write_png(os.path.join(assets, "textures", "gui", "helmet_view.png"), len(view[0]), len(view), view)

    states, models = os.path.join(assets, "blockstates"), os.path.join(assets, "models", "block")
    model = lambda n: {"model": "scpkorku:block/" + n}
    for n in ("sub_wall", "sub_wall_2", "sub_wall_3", "sub_bulkhead", "sub_floor", "sub_porthole", "sub_gauges"):
        write_json(os.path.join(models, n + ".json"), {"parent": "minecraft:block/cube_all", "textures": {"all": "scpkorku:block/" + n}})
    write_json(os.path.join(states, "sub_wall.json"), {"variants": {"": [
        dict(model("sub_wall"), weight=3), dict(model("sub_wall_2"), weight=2), model("sub_wall_3")]}})
    for n in ("sub_bulkhead", "sub_floor", "sub_porthole", "sub_gauges"):
        write_json(os.path.join(states, n + ".json"), {"variants": {"": model(n)}})
    for n, m in {"sub_pipes": pipe_model(), "sub_ladder": ladder_model(), "sub_hatch": hatch_model(), "sub_bunk": bunk_model()}.items():
        write_json(os.path.join(models, n + ".json"), m)
        write_json(os.path.join(states, n + ".json"), {"variants": {"facing=" + f: dict(model(n), **rot) for f, rot in FACINGS.items()}})
    write_json(os.path.join(models, "sub_lamp.json"), lamp_model(True))
    write_json(os.path.join(models, "sub_lamp_off.json"), lamp_model(False))
    write_json(os.path.join(states, "sub_lamp.json"), {"variants": {"lit=true": model("sub_lamp"), "lit=false": model("sub_lamp_off")}})
    write_json(os.path.join(models, "sub_flood.json"), {"textures": {"particle": "minecraft:block/water_still"}})
    write_json(os.path.join(states, "sub_flood.json"), {"variants": {"": model("sub_flood")}})
    write_json(os.path.join(assets, "models", "item", "diving_suit.json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:item/diving_suit"}})

    # boyut: boşluk; koridoru Voyage kurar
    d = os.path.join(data, "scpkorku")
    write_json(os.path.join(d, "dimension_type", "scp1861_submarine.json"), {
        "ambient_light": 0.0, "bed_works": False, "coordinate_scale": 1.0, "effects": "scpkorku:scp1861_submarine", "fixed_time": 18000,
        "has_ceiling": True, "has_raids": False, "has_skylight": False, "height": 64, "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 64, "min_y": 0, "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0, "natural": False,
        "piglin_safe": False, "respawn_anchor_works": False, "ultrawarm": False})
    write_json(os.path.join(d, "dimension", "scp1861_submarine.json"), {
        "type": "scpkorku:scp1861_submarine",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "scpkorku:scp1861_submarine", "features": False, "lakes": False, "layers": [], "structure_overrides": []}}})
    write_json(os.path.join(d, "worldgen", "biome", "scp1861_submarine.json"), {
        "carvers": {}, "downfall": 0.5, "features": [], "has_precipitation": False, "spawn_costs": {}, "spawners": {}, "temperature": 0.5,
        "effects": {"fog_color": 0x0A0505, "sky_color": 0, "water_color": 0x7A3A30, "water_fog_color": 0x160606}})
    # su dünyası: boş gelir, içini Depths üst dünyadan kopyalar
    write_json(os.path.join(d, "dimension_type", "scp1861_depths.json"), {
        "ambient_light": 0.0, "bed_works": False, "coordinate_scale": 1.0, "effects": "scpkorku:scp1861_depths", "fixed_time": 18000,
        "has_ceiling": False, "has_raids": False, "has_skylight": False, "height": 384, "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 384, "min_y": -64, "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0, "natural": False,
        "piglin_safe": False, "respawn_anchor_works": False, "ultrawarm": False})
    write_json(os.path.join(d, "dimension", "scp1861_depths.json"), {
        "type": "scpkorku:scp1861_depths",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "scpkorku:scp1861_depths", "features": False, "lakes": False, "layers": [], "structure_overrides": []}}})
    write_json(os.path.join(d, "worldgen", "biome", "scp1861_depths.json"), {
        "carvers": {}, "downfall": 0.5, "features": [], "has_precipitation": False, "spawn_costs": {}, "spawners": {}, "temperature": 0.5,
        "effects": {"fog_color": 0x030A0A, "sky_color": 0, "water_color": 0x2C4A46, "water_fog_color": 0x04100F, "grass_color": 0x4E6A50,
                    "foliage_color": 0x43604C, "particle": {"options": {"type": "minecraft:white_ash"}, "probability": 0.012}}})
    for kind in ("dissolve", "lost", "dried"):
        write_json(os.path.join(d, "damage_type", "scp1861_" + kind + ".json"),
                   {"exhaustion": 0.0, "message_id": "scpkorku.scp1861." + kind, "scaling": "never", "effects": "drowning"})
    write_json(os.path.join(d, "damage_type", "scp1861_drown.json"),
               {"exhaustion": 0.0, "message_id": "scpkorku.scp1861", "scaling": "never", "effects": "drowning"})
