"""試験用の雛形(ゲームの配置を確かめる最小の家)。"""
from nkb import Canvas
from nkb.catalog import blueprint


def house(w, d, h, wall, roof, roles=()):
    c = Canvas()
    c.fill(0, -1, 0, w - 1, -1, d - 1, "cobblestone")
    c.fill(0, 0, 0, w - 1, h - 1, d - 1, wall)
    c.air(1, 0, 1, w - 2, h - 1, d - 2, keep=False)
    for x in (0, w - 1):
        for z in (0, d - 1):
            c.fill(x, 0, z, x, h - 1, z, "spruce_log[axis=y]")
    n = (d + 1) // 2
    for i in range(n + 1):
        for z, f in ((-1 + i, "south"), (d - i, "north")):
            for x in range(-1, w + 1):
                c.set(x, h + i, z, roof + "_stairs", facing=f)
            if 0 <= z < d:
                c.fill(0, h, z, 0, h + i - 1, z, wall); c.fill(w - 1, h, z, w - 1, h + i - 1, z, wall)
    m = w // 2
    c.air(m, 0, d - 1, m, 1, d - 1, keep=False)
    c.set(m, 2, d, "lantern[hanging=true]")
    c.set(1, 1, 1, "lantern")
    for x in (1, w - 2):
        c.mark("rope", x, h - 1, d)
    c.npc(m, 0, d // 2, "villager")
    c.loot(1, 0, 1, "minecraft:chests/village/village_plains_house", facing="south")
    c.meta = {"door": m, "lot": (0, 0, w - 1, d - 1), "roles": list(roles)}
    return c


blueprint("dev/house_a")(lambda: house(9, 9, 5, "white_terracotta", "deepslate_tile"))
blueprint("dev/house_b")(lambda: house(7, 11, 7, "birch_planks", "warped", ["shop"]))
blueprint("dev/house_c")(lambda: house(13, 10, 4, "mud_bricks", "red_nether_brick", ["inn"]))
blueprint("dev/hall")(lambda: house(25, 19, 9, "white_terracotta", "red_nether_brick", ["satoosa"]))


@blueprint("dev/gate")
def gate():
    c = Canvas()
    for x in (-5, 5):
        c.fill(x, -1, 0, x, 7, 1, "red_terracotta")
    c.fill(-7, 8, 0, 7, 8, 1, "red_terracotta")
    c.meta = {"lot": (-6, 0, 6, 1), "door": 0}
    return c


@blueprint("dev/wall")
def wall():
    c = Canvas()
    c.fill(0, -1, 0, 0, 2, 0, "white_terracotta"); c.set(0, 3, 0, "deepslate_tile_slab")
    return c


@blueprint("dev/post")
def post():
    c = Canvas()
    c.fill(0, -1, 0, 0, 3, 0, "spruce_log"); c.set(0, 4, 0, "deepslate_tile_slab")
    return c


@blueprint("dev/tree", foundation="none", soft=True)
def tree():
    c = Canvas()
    c.fill(0, -1, 0, 0, 5, 0, "cherry_log")
    c.ellipsoid(0, 7, 0, 4, 2.6, 4, "cherry_leaves[persistent=true]", noise=.7, only="empty")
    c.meta = {"lot": (0, 0, 0, 0), "door": 0}
    return c


@blueprint("dev/barrel", foundation="none")
def barrel():
    c = Canvas()
    c.set(0, 0, 0, "barrel[facing=up]"); c.set(1, 0, 0, "composter")
    return c


@blueprint("dev/well", foundation="none")
def well():
    c = Canvas()
    c.fill(0, 0, 0, 2, 0, 2, "cobblestone"); c.set(1, 0, 1, "water")
    for x in (0, 2):
        c.fill(x, 1, 1, x, 2, 1, "spruce_fence")
    c.fill(0, 3, 0, 2, 3, 2, "spruce_slab")
    return c


@blueprint("dev/room")
def room():
    c = Canvas()
    c.fill(-7, -1, -7, 7, 6, 7, "deepslate_tiles"); c.air(-6, 0, -6, 6, 5, 6, keep=False)
    c.set(0, 0, 0, "lantern"); c.set(5, 0, 5, "lantern"); c.set(-5, 0, -5, "lantern")
    c.loot(-5, 0, 5, "minecraft:chests/simple_dungeon")
    c.meta = {"lot": (-7, -7, 7, 7), "door": 0}
    return c


@blueprint("dev/hut")
def hut():
    c = Canvas()
    c.fill(-4, -1, -4, 4, -1, 4, "stone_bricks")
    for x in (-4, 4):
        for z in (-4, 4):
            c.fill(x, 0, z, x, 3, z, "spruce_log")
    c.fill(-5, 4, -5, 5, 4, 5, "spruce_slab")
    return c
