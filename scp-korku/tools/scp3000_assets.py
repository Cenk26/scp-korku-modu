"""SCP-3000 (Anantashesha): deri ve kafa dokuları, hendek ve hasar JSON'ları. generate_assets.py çağırır."""
import os
import random

import scp3000_people
import scp3000_props
import scp3000_skin
from scp1861_textures import rgba

JELLY = (214, 192, 118)
JELLY_L = (238, 224, 160)
JELLY_D = (168, 140, 78)
JELLY_DD = (120, 96, 52)


def jelly_blob(seed=909):
    """Y-909 öbeği: sarımsı, bulanık jöle; içinde koyu kabarcıklar, üstünde parlak benekler. 16 x 16."""
    rnd = random.Random(seed)
    px = []
    for y in range(16):
        row = []
        for x in range(16):
            j = rnd.random()
            c = JELLY if j > 0.3 else JELLY_D
            if j > 0.93:
                c = JELLY_L
            elif j < 0.06:
                c = JELLY_DD
            row.append(rgba(c))
        px.append(row)
    for _ in range(5):
        bx, by = rnd.randrange(1, 15), rnd.randrange(1, 15)
        px[by][bx] = rgba(JELLY_DD)
        px[by - 1][bx] = rgba(JELLY_L)
    return px


SPLASH_SHAPE = [
    "................",
    "........ccc.....",
    "........cCc.....",
    "........ggg.....",
    ".......g..g.....",
    ".....ggl..gg....",
    "....gwJJJJJJg...",
    "...gwJJJJdJJJg..",
    "...gJJJJJJJJJg..",
    "...gJdJJJJJdJg..",
    "...gJJJJdJJJJg..",
    "....gJJJJJJdg...",
    ".....gdJJJdg....",
    "......ggggg.....",
    "................",
    "................",
]


def bottle(jelly=None, splash=False):
    """Şişedeki Y-909: yuvarlak gövdeli cam şişe, ağzında mantar, içi koyu sarı, bulanık sıvı. 16 x 16.
    jelly: (açık, asıl, koyu) başka sıvı rengi; splash: kısa boyunlu, atılan şişe."""
    light, mid, dark = jelly or (JELLY_L, JELLY, JELLY_D)
    shape = SPLASH_SHAPE if splash else [
        "................",
        "......cccc......",
        "......cCCc......",
        ".......gg.......",
        "......g..g......",
        "......g..g......",
        ".....gwJJlg.....",
        "....gJJJJJJg....",
        "...gwJJJdJJJg...",
        "...gJJJJJJJdg...",
        "...gJJdJJJJJg...",
        "...gJJJJJdJJg...",
        "....gdJJJJdg....",
        ".....gggggg.....",
        "................",
        "................",
    ]
    colors = {"c": rgba((112, 78, 46)), "C": rgba((146, 104, 64)), "g": rgba((196, 214, 222)), "w": rgba((240, 236, 200)),
              "l": rgba(light), "J": rgba(mid), "d": rgba(dark), ".": (0, 0, 0, 0)}
    return [[colors[ch] for ch in row] for row in shape]


def generate(assets, data, write_png, write_json):
    tex = os.path.join(assets, "textures")
    scp3000_skin.generate(tex, write_png)

    # gövdenin görünmez çarpışma bloğu: modeli yok, yalnızca kırılma parçacığı
    write_json(os.path.join(assets, "blockstates", "scp3000_flesh.json"), {"variants": {
        "waterlogged=true": {"model": "scpkorku:block/scp3000_flesh"},
        "waterlogged=false": {"model": "scpkorku:block/scp3000_flesh"}}})
    write_json(os.path.join(assets, "models", "block", "scp3000_flesh.json"), {"textures": {"particle": "minecraft:block/water_still"}})

    # Y-909: tok başın sızdırdığı jöle öbeği (bloğu) ve jölenin kendisi (eşya)
    write_png(os.path.join(tex, "block", "y909_blob.png"), 16, 16, jelly_blob())
    write_png(os.path.join(tex, "item", "y909_bottle.png"), 16, 16, bottle())
    write_json(os.path.join(assets, "blockstates", "y909_blob.json"), {"variants": {
        "waterlogged=true": {"model": "scpkorku:block/y909_blob"},
        "waterlogged=false": {"model": "scpkorku:block/y909_blob"}}})
    write_json(os.path.join(assets, "models", "block", "y909_blob.json"), {
        "textures": {"jelly": "scpkorku:block/y909_blob", "particle": "scpkorku:block/y909_blob"},
        "elements": [
            {"from": [2, 0, 2], "to": [14, 3, 14], "faces": {f: {"uv": [2, 2, 14, 14] if f in ("up", "down") else [2, 13, 14, 16],
                                                                 "texture": "#jelly"} for f in ("up", "down", "north", "south", "west", "east")}},
            {"from": [4, 3, 5], "to": [11, 5, 12], "faces": {f: {"uv": [4, 5, 11, 12] if f in ("up", "down") else [4, 11, 11, 13],
                                                                 "texture": "#jelly"} for f in ("up", "down", "north", "south", "west", "east")}},
        ]})
    write_json(os.path.join(assets, "models", "item", "y909_bottle.json"),
               {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:item/y909_bottle"}})

    # hafıza silici iksir ve atılanı: süt gibi solgun, mora çalan sıvı
    milk = ((236, 230, 240), (206, 196, 216), (166, 152, 184))
    for name, splash in (("amnestic", False), ("splash_amnestic", True)):
        write_png(os.path.join(tex, "item", name + ".png"), 16, 16, bottle(milk, splash))
        write_json(os.path.join(assets, "models", "item", name + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "scpkorku:item/" + name}})

    # anılardaki insanlar ve dekor
    scp3000_people.generate(assets, write_png)
    scp3000_props.generate(assets, write_png, write_json)

    d = os.path.join(data, "scpkorku")
    # hiç yaşamadığın anılar: boş, düz bir boyut; sahneleri MemoryScenes kurar. Sıcak, solgun bir öğleden sonra.
    write_json(os.path.join(d, "dimension_type", "scp3000_memory.json"), {
        "ambient_light": 0.25, "bed_works": False, "coordinate_scale": 1.0, "effects": "minecraft:overworld", "fixed_time": 10500,
        "has_ceiling": False, "has_raids": False, "has_skylight": True, "height": 256, "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 256, "min_y": 0, "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0, "natural": False,
        "piglin_safe": False, "respawn_anchor_works": False, "ultrawarm": False})
    write_json(os.path.join(d, "dimension", "scp3000_memory.json"), {
        "type": "scpkorku:scp3000_memory",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "scpkorku:scp3000_memory", "features": False, "lakes": False, "layers": [], "structure_overrides": []}}})
    write_json(os.path.join(d, "worldgen", "biome", "scp3000_memory.json"), {
        "carvers": {}, "downfall": 0.0, "features": [], "has_precipitation": False, "spawn_costs": {}, "spawners": {}, "temperature": 0.8,
        "effects": {"fog_color": 0xE4D6BC, "sky_color": 0xD9C9A8, "water_color": 0x6E9AA4, "water_fog_color": 0x4E6E74,
                    "grass_color": 0xA8A870, "foliage_color": 0x98985E}})
    # hendek: bütün üst dünya biyomlarına en son adımda eklenen tek bir feature
    write_json(os.path.join(d, "worldgen", "configured_feature", "scp3000_trench.json"), {"type": "scpkorku:scp3000_trench", "config": {}})
    write_json(os.path.join(d, "worldgen", "placed_feature", "scp3000_trench.json"), {"feature": "scpkorku:scp3000_trench", "placement": []})
    write_json(os.path.join(d, "forge", "biome_modifier", "scp3000_trench.json"), {
        "type": "forge:add_features", "biomes": "#minecraft:is_overworld",
        "features": "scpkorku:scp3000_trench", "step": "top_layer_modification"})
    write_json(os.path.join(d, "damage_type", "scp3000.json"),
               {"exhaustion": 0.0, "message_id": "scpkorku.scp3000", "scaling": "never"})
    write_json(os.path.join(d, "damage_type", "scp3000_raw.json"),
               {"exhaustion": 0.0, "message_id": "scpkorku.scp3000.raw", "scaling": "never"})
