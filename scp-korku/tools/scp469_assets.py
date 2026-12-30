"""SCP-469 (Çok Kanatlı Melek): kanat ve tüy dokuları, Yankısız Panel, susturulmuş çan ve JSON dosyaları. generate_assets.py çağırır."""
import os
import random

from scp1861_textures import CLEAR, Noise, rgba

# Hepsi vanilla gibi: düşük çözünürlük, az sayıda renk, yumuşak geçiş yok. Sıra açıktan koyuya.
SKIN = ((233, 224, 214), (219, 207, 198), (202, 187, 181), (178, 160, 158), (146, 125, 129), (104, 84, 90))
PLUME = ((255, 253, 247), (242, 237, 228), (224, 217, 206), (199, 191, 181), (163, 154, 148))
FOAM = ((88, 88, 97), (68, 68, 76), (49, 49, 56), (33, 33, 38), (20, 20, 24))
CLOTH = ((222, 212, 188), (202, 191, 165), (178, 166, 140), (150, 138, 114))
ROPE = ((146, 106, 62), (110, 78, 44))
LASH, MOUTH, GOLD, BLOOD = (58, 42, 46), (36, 14, 16), (255, 214, 92), (122, 30, 28)


def tone(palette, level):
    return rgba(palette[max(0, min(len(palette) - 1, int(round(level))))])


def blank(w, h):
    return [[CLEAR] * w for _ in range(h)]


def picture(rows, colors):
    """Harflerle çizilmiş küçük resim; nokta saydamdır."""
    return [[CLEAR if c == "." else rgba(colors[c]) for c in row] for row in rows]


# ---------------------------------------------------------------- melek
class Skin:
    """Bedenin küpleri. Yerler client/AngelBody.java içindeki Box'larla aynı; yüzler vanilla modellerindeki gibi açılır."""

    def __init__(self, size=128):
        self.px, self.noise = blank(size, size), Noise(469)

    def box(self, u, v, w, h, d, paint):
        """paint(yüz, x, y, genişlik, yükseklik): koyuluk düzeyi ya da doğrudan renk. Yüzler: right front left back top bottom."""
        for face, x0, y0, fw, fh in (("right", u, v + d, d, h), ("front", u + d, v + d, w, h), ("left", u + d + w, v + d, d, h),
                                     ("back", u + d * 2 + w, v + d, w, h), ("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d)):
            for y in range(fh):
                for x in range(fw):
                    got = paint(face, x, y, fw, fh)
                    if not isinstance(got, tuple):
                        n = self.noise.fractal(x0 + x, y0 + y, 3)  # iki üç piksellik öbekler
                        got += (n > 0.60) * 0.9 - (n < 0.36) * 0.9 + 0.6 * (face in ("right", "left")) + 0.8 * (face == "bottom")
                        self.px[y0 + y][x0 + x] = tone(SKIN, got)
                    else:
                        self.px[y0 + y][x0 + x] = rgba(got)


def head(face, x, y, w, h):
    m = min(x, w - 1 - x)  # iki yan simetrik
    if face != "front":
        return 1 + (y > 5) * 0.7 if face != "back" else 1.3
    if y == 4 and m in (1, 2):
        return LASH  # kapalı gözler
    if m == 1 and y > 4:
        return SKIN[5] if y == 5 else SKIN[4]  # yılların gözyaşı izi
    if y == 6 and m == 3:
        return SKIN[5]  # ağız
    if y in (3, 5) and m in (1, 2):
        return 3.6 if y == 3 else 3  # çukur
    if m == 3 and y in (4, 5):
        return 1 if y == 4 else 2.4  # burun
    if m == 0 and y > 4:
        return 3  # çökük yanak
    return 0.8 + (y == 7) * 1.2


def chest(face, x, y, w, h):
    if face in ("top", "bottom"):
        return 1.4
    m = min(x, w - 1 - x)
    if face == "back":
        if x == w // 2:
            return 3 if y % 2 else 1.5
        if 1 <= m <= 3 and 1 <= y <= 5:
            return 3.4 if y == 5 or m == 3 and y > 2 else 0.4  # kürek kemikleri
        return 1.6 + (y in (6, 8)) * 1.3
    if y in (3, 5, 7):
        return 3.2 if not (face == "front" and m >= 4) else 2.2  # kaburgalar
    if face == "front":
        if y == 0:
            return 0.2 if m < 4 else 3  # köprücük kemiği
        if m == 5:
            return 2.6
    return 0.8


def belly(face, x, y, w, h):
    m = min(x, w - 1 - x)
    if face == "back":
        return 3 if x == w // 2 and y % 2 else 1.5
    if face == "front":
        return 3.8 if m == 3 and y == 5 else 2.6 if m >= 2 and y > 0 else 1.8 + (y == 0) * 1.4
    return 1.8 + (y == 0) * 1.2


def pelvis(face, x, y, w, h):
    m = min(x, w - 1 - x)
    if face == "back":
        return 3 if x in (3, 4) and y % 2 else 1.6
    return 0.4 if face == "front" and y == 1 and m < 3 else 1.6 + (y > 4) * 1.2


def bone(knob, bruised=0):
    """Kol ve bacak: uçları (eklem) kızarık, {@code bruised} satırdan sonrası morarmış."""
    def paint(face, x, y, w, h):
        if face in ("top", "bottom"):
            return 2
        level = 1.0 + (x == w - 1) * 0.7
        if knob == "low" and y >= h - 3 or knob == "high" and y < 2:
            return (206, 172, 164) if y % 2 or x else (188, 148, 144)
        if x == 1 and 4 <= y % 9 <= 6 and face == "front":
            return (176, 172, 186)  # ince derinin altındaki damar
        return level + max(0, y - (h - bruised)) * 0.55
    return paint


def down(px, x0, y0, w, h, k):
    """Bedendeki küçük tüy: sade, ucu koyu; üst üste binince kiremit gibi görünür."""
    for y in range(h):
        for x in range(w):
            if y == 0 and x in (0, w - 1) or y == 1 and x == (0 if k == 1 else w):
                continue
            level = 2.2 if y == 0 or y == 1 and x in (0, w - 1) else 0.2 + (x >= w // 2) * 0.8
            px[y0 + y][x0 + x] = tone(PLUME, level + (y > 4) * 0.7 + (y > 6) * 0.8 + ((x + y + k) % 5 == 0) * 0.6)


def quill(px, x0, y0, w, h, rnd):
    """Ucu üstte yassı tüy: ortada sap, iki yanında tel tel uçlar; bir yanı loş."""
    mid = w // 2
    for y in range(h):
        reach = min(mid, (y + 1) // 2 if y < 4 else mid)
        for x in range(w):
            off = x - mid
            if abs(off) > reach or (abs(off) == mid and y > 2 and mid > 1 and rnd.random() < 0.10):
                continue  # uçta sivrilir, kenarı yer yer kopuk
            level = 2.4 if off == 0 else (0.0 if off < 0 else 1.0) + (abs(off) == mid) * 0.8 + ((y + abs(off)) % 6 == 0) * 0.7
            level += 1.2 * max(0, y - h * 0.72) / (h * 0.28) + (y == 0) * 1.0
            px[y0 + y][x0 + x] = tone(PLUME, level)


def lone(px, x0, y0):
    """5x20 tek tüy; sapının dibi çıplak. Uçan tüy, sürükleyen bağ ve ekranı kapatan kanatlar bunu kullanır."""
    quill(px, x0, y0, 5, 20, random.Random(3))
    for y in range(15, 20):
        for x in range(5):
            if x != 2:
                px[y0 + y][x0 + x] = tone(PLUME, 2) if y < 17 and x in (1, 3) else CLEAR
        px[y0 + y][x0 + 2] = rgba((201, 188, 160))


def atlas():
    """128x128, bir piksel bir model pikseli."""
    s, rnd = Skin(), random.Random(469)
    s.box(0, 0, 8, 8, 8, head)
    s.box(32, 0, 3, 5, 3, lambda f, x, y, w, h: 2 + (x == 1) * 0.8)
    s.box(0, 16, 11, 9, 6, chest)
    s.box(36, 16, 7, 8, 4, belly)
    s.box(36, 28, 8, 7, 5, pelvis)
    s.box(0, 32, 3, 14, 3, bone("low"))
    s.box(12, 32, 3, 13, 3, bone("high", 5))
    s.box(0, 50, 4, 19, 4, bone("low"))
    s.box(16, 50, 3, 18, 3, bone("high", 5))
    s.box(28, 50, 4, 7, 2, lambda f, x, y, w, h: 3 + (y > 4) + (f == "front" and y > 4 and x % 2) * 1.2)
    s.box(28, 60, 5, 3, 2, lambda f, x, y, w, h: 3 + (x % 2) * 0.6)
    s.box(44, 60, 1, 3, 1, lambda f, x, y, w, h: 3.4 + (y == 2) * 1.2)
    s.box(50, 60, 1, 2, 1, lambda f, x, y, w, h: 0.4)
    s.box(56, 50, 2, 16, 2, lambda f, x, y, w, h: PLUME[2] if (x + y) % 3 else PLUME[3])
    px = s.px
    for k in range(3):
        quill(px, 64 + k * 8, 0, 7, 60, rnd)
        quill(px, 88 + k * 6, 0, 5, 40, rnd)
        down(px, 106 + k * 5, 0, 4, 12, k)
    lone(px, 88, 48)
    for y in range(4):
        px[y][60:64] = [rgba((255, 255, 255))] * 4
    # açık gözler (iki yana ikişer piksel), ağzın içi, kan
    px[20][108:115] = [rgba(c) for c in ((236, 160, 48), GOLD, GOLD, (236, 160, 48), MOUTH, MOUTH, BLOOD)]
    px[21][108:114] = [rgba(c) for c in (GOLD, (255, 246, 200), (255, 246, 200), GOLD, (74, 24, 28), (74, 24, 28))]
    return px


# ---------------------------------------------------------------- küçük resimler
WHITES = {"a": PLUME[0], "b": PLUME[1], "c": PLUME[2], "d": PLUME[3], "e": PLUME[4], "s": (201, 188, 160)}
ITEM = picture((
    "................",
    "............cb..",
    "..........cbaab.",
    ".........baadac.",
    "........baadabc.",
    ".......baadabbd.",
    "......caadabbc..",
    "......badabbcd..",
    ".....baadabbc...",
    ".....badabbd....",
    "....cadbbcd.....",
    "....cdccd.......",
    "...ds.d.........",
    "..s.............",
    ".s..............",
    "................"), WHITES)
SHED = picture((
    "................",
    ".b..............",
    ".cab............",
    "..bdab..........",
    "...cadb.........",
    "....bbdac....b..",
    "......cbds..ab..",
    ".........ss.bd..",
    "...........bad..",
    "..c........bdc..",
    "...........ds...",
    "...........s....",
    ".....cbbabb.....",
    "...cbaadddds....",
    "....bbbc....s...",
    "................"), WHITES)
DRIFT = [picture(rows, WHITES) for rows in ((
    "........", ".....cb.", "...cbab.", "..babdc.", ".cabdc..", ".bdcc...", "s.......", "........"), (
    "...c....", "..bab...", "..badc..", "..badb..", "...bdc..", "...cd...", "....s...", "....s..."), (
    "........", "........", ".cbbc...", "caaabbc.", ".cddddss", "..cbbc..", "........", "........"))]


def panel(size=16):
    """Yankısız Panel: dört karede ikişer köpük kama; komşu karelerin yönü birbirine dik."""
    rnd, cell, px = random.Random(5), size // 2, []
    for y in range(size):
        row = []
        for x in range(size):
            u, v = x % cell, y % cell
            across, along = (u, v) if (x // cell + y // cell) % 2 == 0 else (v, u)
            level = (0, 1, 2, 4)[across % 4]
            if along == cell - 1:
                level += 1
            row.append(tone(FOAM, level + (rnd.random() < 0.16)))
        px.append(row)
    return px


def cloth(size=16):
    """Çana sarılmış bez: çapraz katlar, iki sıra ip."""
    rnd, px = random.Random(8), []
    for y in range(size):
        row = []
        for x in range(size):
            if y in (3, 11):
                row.append(rgba(ROPE[(x + y) % 3 == 0]))
            else:
                fold = (x + y * 2) % 7
                row.append(tone(CLOTH, (fold in (0, 1)) * 1.0 + (fold == 2) * 2 + (y in (4, 12)) * 1.2 + (rnd.random() < 0.12)))
        px.append(row)
    return px


# ---------------------------------------------------------------- dosyalar
def generate(assets, data, write_png, write_json):
    tex, d = os.path.join(assets, "textures"), os.path.join(data, "scpkorku")
    write_png(os.path.join(tex, "entity", "angel.png"), 128, 128, atlas())
    for i in range(3):
        write_png(os.path.join(tex, "particle", "white_feather_%d.png" % i), 8, 8, DRIFT[i])
    write_json(os.path.join(assets, "particles", "white_feather.json"), {"textures": ["scpkorku:white_feather_%d" % i for i in range(3)]})
    write_png(os.path.join(tex, "block", "angel_feather.png"), 16, 16, SHED)
    write_png(os.path.join(tex, "item", "angel_feather.png"), 16, 16, ITEM)
    write_png(os.path.join(tex, "block", "anechoic_panel.png"), 16, 16, panel())
    write_png(os.path.join(tex, "block", "muffled_bell.png"), 16, 16, cloth())

    state = lambda name, v: write_json(os.path.join(assets, "blockstates", name + ".json"), {"variants": v})
    model = lambda kind, name, v: write_json(os.path.join(assets, "models", kind, name + ".json"), v)
    state("anechoic_panel", {"": {"model": "scpkorku:block/anechoic_panel"}})
    model("block", "anechoic_panel", {"parent": "minecraft:block/cube_all", "textures": {"all": "scpkorku:block/anechoic_panel"}})
    model("item", "anechoic_panel", {"parent": "scpkorku:block/anechoic_panel"})
    # rastgele döner: aynı tüyler yan yana tekrar etmesin
    state("angel_feather", {"": [dict({"model": "scpkorku:block/angel_feather"}, **({"y": r} if r else {})) for r in (0, 90, 180, 270)]})
    flat = {"from": [0, 0.3, 0], "to": [16, 0.3, 16], "shade": False, "faces": {
        "up": {"uv": [0, 0, 16, 16], "texture": "#f"}, "down": {"uv": [0, 16, 16, 0], "texture": "#f"}}}
    model("block", "angel_feather", {"ambientocclusion": False, "render_type": "minecraft:cutout",
                                     "textures": {"f": "scpkorku:block/angel_feather", "particle": "scpkorku:block/angel_feather"}, "elements": [flat]})
    model("item", "angel_feather", {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:item/angel_feather"}})
    box = lambda a, b, uv: {"from": a, "to": b, "faces": dict(
        {s: {"uv": uv, "texture": "#c"} for s in ("north", "south", "east", "west")},
        up={"uv": [2, 2, 14, 14], "texture": "#c"}, down={"uv": [2, 2, 14, 14], "texture": "#c"})}
    state("muffled_bell", {"facing=" + f: dict({"model": "scpkorku:block/muffled_bell"}, **({"y": r} if r else {}))
                           for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))})
    model("block", "muffled_bell", {"parent": "minecraft:block/block", "textures": {"c": "scpkorku:block/muffled_bell", "particle": "scpkorku:block/muffled_bell"},
                                    "elements": [box([3.5, 0, 3.5], [12.5, 3, 12.5], [2, 11, 11, 14]), box([4.5, 3, 4.5], [11.5, 11, 11.5], [4, 0, 11, 8]),
                                                 box([5.5, 11, 5.5], [10.5, 13, 10.5], [5, 8, 10, 10]), box([7, 13, 7], [9.5, 15.5, 9.5], [0, 0, 2.5, 2.5])]})

    survives = [{"condition": "minecraft:survives_explosion"}]
    drops = lambda name, item: write_json(os.path.join(d, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": item}], "conditions": survives}]})
    drops("anechoic_panel", "scpkorku:anechoic_panel")
    drops("angel_feather", "scpkorku:angel_feather")
    drops("muffled_bell", "minecraft:bell")
    write_json(os.path.join(d, "recipes", "anechoic_panel.json"), {
        "type": "minecraft:crafting_shaped", "category": "building", "pattern": ["SSS", "SCS", "SSS"],
        "key": {"S": {"tag": "minecraft:sand"}, "C": {"tag": "minecraft:coals"}},
        "result": {"item": "scpkorku:anechoic_panel", "count": 8}})
    # Sessiz odanın duvarı; adımı ve titreşimi de yutar (sculk için de geçerli)
    write_json(os.path.join(d, "tags", "blocks", "anechoic.json"), {"replace": False, "values": ["scpkorku:anechoic_panel"]})
    for tag in ("dampens_vibrations", "occludes_vibration_signals"):
        write_json(os.path.join(data, "minecraft", "tags", "blocks", tag + ".json"), {"replace": False, "values": ["scpkorku:anechoic_panel"]})
    write_json(os.path.join(d, "damage_type", "scp469.json"), {"exhaustion": 0.0, "message_id": "scpkorku.scp469", "scaling": "never"})

    # Çancının kulübesi: yalnız uzun ağaçların olduğu iki biyomda; onlar zaten seyrek
    write_json(os.path.join(d, "tags", "worldgen", "biome", "has_structure", "fallen_angel.json"), {"replace": False, "values": [
        "minecraft:old_growth_pine_taiga", "minecraft:old_growth_spruce_taiga"]})
    write_json(os.path.join(d, "worldgen", "structure", "fallen_angel.json"), {
        "type": "scpkorku:fallen_angel", "biomes": "#scpkorku:has_structure/fallen_angel", "step": "top_layer_modification",
        "spawn_overrides": {}, "terrain_adaptation": "none"})  # en son: ağaçlar yerindeyken gövdeleri kalksın
    write_json(os.path.join(d, "worldgen", "structure_set", "fallen_angels.json"), {
        "structures": [{"structure": "scpkorku:fallen_angel", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 16, "separation": 6, "salt": 46900469,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 8}}})
    item = lambda name, lo, hi, w=1: {"type": "minecraft:item", "name": name, "weight": w, "functions": [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}
    write_json(os.path.join(d, "loot_tables", "chests", "angel_camp.json"), {"type": "minecraft:chest", "pools": [
        {"rolls": 1, "entries": [item("scpkorku:anechoic_panel", 9, 14)]},
        {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": [
            item("minecraft:bread", 1, 3, 3), item("minecraft:paper", 2, 6, 3), item("minecraft:charcoal", 1, 4, 3),
            item("minecraft:gray_wool", 1, 4, 2), item("minecraft:candle", 1, 2, 2), item("minecraft:ink_sac", 1, 2, 1)]}]})
