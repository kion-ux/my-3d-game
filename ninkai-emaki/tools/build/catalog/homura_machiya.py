"""焔ノ里の町家。茶屋・呉服屋・蔵のある家・辻の飯屋。どれも正面は南。床は地面より1段高い(y=1 を歩く)、土間は地面の高さ(y=0)。"""
from nkb import Canvas, Face, Room, S, gable, irimoya, pal, skirt, yard
from nkb.catalog import blueprint


def base(c, x0, z0, x1, z1, P, doma=None, core="cobblestone"):
    """床下: 根石の輪と詰め物。doma=(x0,z0,x1,z1) は土間"""
    c.fill(x0, -1, z0, x1, -1, z1, core)
    c.frame(x0, -1, z0, x1, -1, z1, P["stone"])
    if doma:
        c.fill(doma[0], -1, doma[1], doma[2], -1, doma[3], P["doma"])


def ring(x0, z0, x1, z1):
    return [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if x in (x0, x1) or z in (z0, z1)]


@blueprint("homura/chaya", roles=["chaya"])
def chaya():
    """茶屋「灯庵」。茅葺きの入母屋、前は縁側と縁台。左が土間と台所、右が囲炉裏の広間、奥が座敷"""
    c = Canvas(seed=11)
    P = pal("homura", walls="tsuchi", noren="kaki", roof="yane_wara")
    base(c, 0, 0, 12, 9, P, (1, 1, 3, 8))
    c.fill(4, 0, 0, 12, 0, 9, P["stone"])
    f = Face(c, "south", 0, 12, 9, P)
    f.draw(4, ["wwwwwwwwwwwww", "|RRR|hhh|hhh|", "|   |SSS|SSS|", "|   |SSS|SSS|", "|   |ooo|ooo|"])
    n = Face(c, "north", 0, 12, 0, P)
    n.draw(4, ["wwwwwwwwwwwww", "|hhh|hhh|hhh|", "|pRp|pRp|wRw|", "|bbb|bbb|bbb|", "|ooo|ooo|ooo|"])
    n.door(9, 0, 1)
    n.set(9, 2, P.s("renji", facing="out", lit=True))
    e = Face(c, "east", 0, 9, 12, P)              # 左が z=9
    e.draw(4, ["wwwwwwwwww", "|wwww|hhh|", "|pppp|pRp|", "|pppp|bbb|", "|oooo|ooo|"])
    e.maru(1, 1, 3); e.rect(4, 1, 4, 3, P["plain"])
    w = Face(c, "west", 0, 9, 0, P)
    w.draw(4, ["wwwwwwwwww", "|hhh|hhhh|", "|pRp|pKKp|", "|bbb|bbbb|", "|ooo|oooo|"])
    tri = []
    r = irimoya((-2, -2, 14, 12), 4, "LLLLSSS", "x", 4, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(0, 0, 12, 9), 4, P["wall"])
    # 縁側・柱・のれん・提灯
    yard.engawa(c, "south", 4, 12, 10, P, y=0)
    for x in (6, 10):
        c.set(x, 0, 11, "ninkai:shikiishi_slab[type=bottom]")
    f.posts((0, 4, 8, 12), 0, 2, d=2, role="post")
    f.beam(0, 12, 3, d=2)
    f.beam(0, 4, 3, d=1)
    for u in (1, 2, 3):
        f.set(u, 2, P.s("noren", facing="out"), 1)
    f.door(1, 0, 3, open=(1,))
    f.lanterns((2, 6, 10), 2, d=2)
    f.kanban(4, 3, "cha", d=3)
    # 中
    Face(c, "south", 5, 11, 4, P).draw(3, ["hhhhhhh", "|FFFFF|", "|FFFFF|"])
    c.fill(5, 0, 1, 11, 0, 8, P["itanoma"], axis="x")
    for z in (4, 9):
        c.fill(4, 1, z, 4, 3, z, P.s("pillar", axis="y"))
    c.fill(4, 0, 1, 4, 0, 8, P["itanoma"], axis="z")
    c.fill(4, 1, 1, 4, 3, 3, P["wall"])
    c.fill(3, 0, 5, 3, 0, 8, "ninkai:shikiishi_slab[type=bottom]")
    c.air(1, 0, 1, 11, 3, 8)
    c.fill(1, 4, 1, 11, 4, 8, P["ceiling"])
    kit = Room(c, 1, 1, 3, 4, 0, 4, P)
    kit.along("north", ["kama_dai", "kama", "mizugame"]); kit.along("west", ["oke", None, "sagyoudai"])
    kit.lamp(2, 3)
    c.npc(2, 0, 2, "chaya", "south", shop="chaya")
    hall = Room(c, 5, 5, 11, 8, 1, 3, P)
    hall.irori(6, 7, shelves=False)
    hall.put(9, 6, "zen"); hall.put(10, 6, "zen")
    for x, z in ((9, 5), (10, 7), (9, 7)):
        c.put(x, 1, z, P.furn("zabuton")[0])
    hall.along("east", [["tansu", "ikebana"]]); hall.lamp(9, 6)
    Room(c, 5, 1, 11, 3, 1, 3, P).tatami(toko="east")
    # 外: 縁台と野点傘
    yard.kasa(c, 11, 0, 15, P)
    yard.endai(c, "south", 9, 10, 14, P); yard.endai(c, "north", 12, 13, 16, P)
    c.mark("seat", 10, 1, 14); c.mark("seat", 9, 1, 14)
    c.meta.update(lot=(0, 0, 12, 12), door=2, cuts=[4], eyes=[("hall", (11.3, 2.7, 8.3), (4, 1.6, 4.5)), ("day street", (3.5, 1.62, 19), (7.5, 2.6, 9))])
    return c


@blueprint("homura/gofukuya", roles=["shop", "gofuku"])
def gofukuya():
    """呉服屋「緋扇屋」。二階は漆喰で塗り込めた虫籠窓、両脇に卯建。一階は通りへ開いた店と帳場、奥に座敷と台所、二階は織り場と住まい"""
    c = Canvas(seed=21)
    P = pal("homura", noren="shu")
    W, D = 12, 12
    base(c, 0, 0, W, D, P, (1, 9, 11, 11))
    c.fill(0, 0, 0, W, 0, 8, P["stone"])
    f = Face(c, "south", 0, W, D, P)
    f.draw(8, ["ppppppppppppp", "pCCCpCCCpCCCp", "pCCCpCCCpCCCp", "ppppppppppppp", "=============", "|hhh|hhh|hhh|", "|   |   |KKK|", "|   |   |KKK|", "|   |   |ooo|"])
    n = Face(c, "north", 0, W, 0, P)
    n.draw(8, ["wwwwwwwwwwwww", "|hhh|hhh|hhh|", "|pKp|pKp|pKp|", "|BBB|BBB|BBB|", "=============", "|hhh|hhh|hhh|", "|pRp|pRp|pRp|", "|BBB|BBB|BBB|", "|ooo|ooo|ooo|"])
    n.door(2, 1, 1)
    side = ["=============", "|hhh|hhh|hhh|", "|www|wRw|www|", "|BBB|BBB|BBB|", "|ooo|ooo|ooo|"]
    for d, at in (("east", W), ("west", 0)):
        s = Face(c, d, 0, D, at, P)
        s.draw(8, ["wwwwwwwwwwwww", "|hhh|hhh|hhh|", "|www|pKp|www|", "|BBB|BBB|BBB|"] + side)
    r = gable((-1, -2, W + 1, D + 2), 8, "L", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, W, D), 9, P["wall"])
    f.eave(-1, W + 1, 4, 3)
    for u in (0, W):                                              # 卯建
        f.rect(u, 6, u, 7, P["plain"], d=1)
        f.set(u, 5, P["plain"], 1)
    for x in (0, W):                                              # 妻: 束と小窓
        c.fill(x, 9, 6, x, 11, 6, P.s("pillar", axis="y")); c.fill(x, 9, 2, x, 9, 10, P.s("pillar", axis="z"))
        c.set(x, 10, 5, P["wall_h"]); c.set(x, 10, 7, P["wall_h"])
    # 店先: 長い水引のれん・入口のれん・ばったり床几・提灯
    f.beam(0, W, 3, d=1, type="top")
    f.posts((0, 4, 8, 12), 0, 2, d=2, role="post")
    f.beam(0, W, 3, d=2, type="bottom")
    for u in range(1, 8):
        if u != 4:
            f.set(u, 2, P.s("noren", facing="out"), 1)
    f.door(1, 0, 3, open=(1,))
    for u in (5, 6, 7):
        f.set(u, 0, P.slab("top", "spruce"), 0)
        f.set(u, 1, S(("red", "brown", "white")[u - 5] + "_carpet"), 0)
        f.set(u, 0, P.slab("top", "spruce"), 1)
        f.set(u, 1, S(("light_gray", "red", "brown")[u - 5] + "_carpet"), 1)
    f.lanterns((2, 10), 2, d=2)
    f.kanban(8, 3, "gofuku", d=3)
    f.set(9, 0, P["board"], 1); f.set(10, 0, P["board"], 1); f.set(11, 0, P["board"], 1)
    # 一階の間取り
    c.fill(1, 0, 1, 11, 0, 8, P["itanoma"], axis="x")
    c.fill(1, 4, 1, 11, 4, 11, P["ceiling"])
    Face(c, "south", 1, 11, 4, P).draw(3, ["hhh|hhh|hhh", "wff|wwwwdww", "wff|wwwwdww"])
    c.fill(8, 1, 1, 8, 3, 3, P["wall"])
    c.air(1, 0, 1, 11, 3, 11)
    for x in (2, 3, 6, 7):
        c.set(x, 0, 9, "ninkai:shikiishi_slab[type=bottom]")
    c.fill(10, 1, 5, 10, 3, 7, P["wall"])
    yard.hakokaidan(c, [(11, 9), (11, 8), (11, 7), (11, 6), (11, 5)], 0, "north", P)
    c.fill(10, 1, 8, 10, 3, 8, P.s("pillar", axis="y"))
    mise = Room(c, 1, 5, 9, 8, 1, 3, P)
    mise.mats()
    mise.shelf("north", "gofuku"); mise.shelf("west", "gofuku", cells=[(1, 7), (1, 6)])
    mise.put(8, 6, "zen"); mise.put(8, 5, "hondana", facing="south")
    c.npc(7, 1, 6, "shopkeeper", "south", shop="gofuku")
    for x, k in ((4, "ninkai:noren_kaki"), (5, "ninkai:noren_murasaki"), (6, "ninkai:noren_matsu")):      # 反物を掛けて見せる
        c.set(x, 3, 8, k, facing="south")
    mise.lamp(5, 6)
    doma = Room(c, 1, 9, 10, 11, 0, 4, P)
    doma.put(9, 11, ["hako", "ikebana"]); doma.put(10, 11, "hako")
    doma.lamp(3, 10, drop=1); doma.lamp(8, 10, drop=1)
    Room(c, 1, 1, 7, 3, 1, 3, P).tatami(toko="west")
    Room(c, 9, 1, 11, 3, 1, 3, P).kitchen("east")
    # 二階
    c.fill(1, 4, 5, 10, 4, 8, P["ceiling"])
    fl = lambda x0, z0, x1, z1: [c.set(x, 4, z, P["itanoma"], axis="x") for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if not (x == 11 and 5 <= z <= 7)]
    fl(1, 1, 11, 11)
    c.air(11, 4, 6, 11, 4, 7, keep=False)
    c.set(11, 4, 5, "spruce_stairs[facing=north,half=bottom,shape=straight]")
    Face(c, "south", 1, 11, 8, P).draw(7, ["hhhhhhhhhhh", "wwfffwwwdww", "wwfffwwwdww"])
    Face(c, "south", 1, 7, 4, P).draw(7, ["hhhhhhh", "wwFFFww", "wwFFFww"])
    Face(c, "east", 1, 7, 8, P).draw(7, ["hhhhhhh", "wffwffw", "wffwffw"])
    c.fill(1, 8, 1, 11, 8, 11, P["ceiling"])
    c.air(1, 5, 1, 11, 7, 11)
    for z in (5, 6, 7):
        c.set(10, 5, z, P["rail"])
    Room(c, 1, 9, 11, 11, 5, 3, P).workshop("hata")
    Room(c, 1, 5, 7, 7, 5, 3, P).tatami(toko="west")
    Room(c, 1, 1, 7, 3, 5, 3, P).bedroom()
    ro = Room(c, 9, 1, 11, 4, 5, 3, P)
    ro.along("north", [["tansu", "tansu"], ["tansu", "tsubo"], "hako"]); ro.lamp(10, 3)
    c.npc(4, 5, 10, "weaver", "north")
    c.loot(9, 5, 1, "ninkai:chests/machiya", "barrel", "south")
    c.mark("rope", 1, 6, D + 1); c.mark("rope", W - 1, 6, D + 1)
    c.set(W - 2, 0, -1, "ninkai:shikiishi_slab[type=bottom]")
    c.meta.update(lot=(0, 0, W, D + 1), door=2, cuts=[4, 8], eyes=[("shop", (2.2, 1.62, 11.6), (6.5, 1.7, 4.5)), ("day street", (-1.5, 1.62, 21), (7, 3.4, 12)), ("loom", (1.4, 6.6, 9.5), (10, 5.4, 11.5))])
    return c
