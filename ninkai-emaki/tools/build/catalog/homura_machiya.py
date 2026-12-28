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
    f.lanterns((1, 2, 3, 5, 6, 7, 9, 10, 11), 2, d=2)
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
    yard.maki(c, "west", 2, 6, -1, P); c.set(-1, 0, 7, P.furn("oke")[0])     # 暮らしの跡: 薪・水桶・鉢・煙出し
    c.set(13, 0, 8, P.furn("mizugame")[0]); c.set(13, 0, 7, "barrel[facing=up]"); c.set(13, 1, 7, P.furn("bonsai")[0])
    c.set(0, 0, 13, P.furn("take_hachi")[0]); c.set(4, 0, 13, P.furn("ikebana")[0])
    yard.kemuridashi(c, r, 2, 2, P)
    c.mark("seat", 10, 1, 14, face="south"); c.mark("seat", 9, 1, 14, face="south"); c.mark("seat", 12, 1, 16, face="north")
    c.meta.update(lot=(0, 0, 12, 16), door=2, cuts=[4], eyes=[("hall", (11.3, 2.7, 8.3), (4, 1.6, 4.5)), ("day street", (3.5, 1.62, 19), (7.5, 2.6, 9))])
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
    f.lanterns((1, 3, 5, 7, 9, 11), 2, d=2)
    f.lanterns((2, 6, 10), 7, d=1)
    c.set(8, 0, D + 3, "barrel[facing=up]"); c.set(8, 1, D + 3, P.furn("ikebana")[0]); c.set(0, 0, D + 3, P.furn("take_hachi")[0])     # 鉢・裏の薪・染めの物干し
    yard.maki(c, "north", 4, 9, -1, P)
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
    c.loot(9, 5, 1, "ninkai:chests/mise", "barrel", "south")
    c.mark("rope", 1, 6, D + 1); c.mark("rope", W - 1, 6, D + 1)
    c.set(W - 2, 0, -1, "ninkai:shikiishi_slab[type=bottom]")
    c.meta.update(lot=(0, 0, W, D + 1), door=2, cuts=[4, 8], eyes=[("shop", (2.2, 1.62, 11.6), (6.5, 1.7, 4.5)), ("day street", (-1.5, 1.62, 21), (7, 3.4, 12)), ("loom", (1.4, 6.6, 9.5), (10, 5.4, 11.5))])
    return c


@blueprint("homura/kura_no_ie", roles=["house"])
def kura_no_ie():
    """蔵のある家。妻を通りへ向けた二階家(二階の縁に高欄)と、渡り廊下でつながる海鼠壁の土蔵。東の庭は塀と木戸で囲う"""
    c = Canvas(seed=31)
    P = pal("homura", accent="gray")
    X, D = 8, 13
    base(c, 0, 0, X, D, P, (1, 9, 7, 12))
    c.fill(0, 0, 0, X, 0, 8, P["stone"])
    # --- 母屋の壁
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["=========", "|hhhhhhh|", "|KK|   ||", "|KK|   ||", "|bb|   ||"])
    f.door(4, 0, 3, open=(1,))
    g = Face(c, "south", 0, X, D - 1, P)                          # 二階の正面は1マス引っ込む(前は縁)
    g.draw(8, ["=========", "|hhhhhhh|", "|SSSSSSS|", "|SSSSSSS|"])
    n = Face(c, "north", 0, X, 0, P)
    n.draw(8, ["=========", "|hhh|hhh|", "|pKp|pKp|", "|BBB|BBB|", "=========", "|hhh|hhh|", "|pRp|pRp|", "|bbb|bbb|", "|ooo|ooo|"])
    n.door(6, 1, 1)
    rows = ["==============", "|hhhh|hhh|hhh|", "|wwww|pKp|www|", "|BBBB|BBB|BBB|", "==============", "|hhhh|hhh|hhh|", "|wKKw|pRp|www|", "|bbbb|bbb|bbb|", "|oooo|ooo|ooo|"]
    e = Face(c, "east", 0, D, X, P); e.draw(8, rows)              # 左が z=12
    w = Face(c, "west", 0, D, 0, P); w.draw(8, rows)
    for x in (0, X):                                              # 二階の縁の側は手摺
        c.fill(x, 5, D, x, 7, D, "air"); c.set(x, 4, D, P.s("pillar", axis="x"))
        c.fill(x, 5, D, x, 7, D, P.s("post", axis="y"))
    c.fill(1, 4, D, X - 1, 4, D, P["engawa"], type="top", axis="z")
    c.fill(1, 5, D, X - 1, 5, D, P["rail"])
    c.fill(0, 8, D, X, 8, D, P.s("pillar", axis="x"))
    tri = []
    r = gable((-2, -1, X + 2, D + 2), 8, "LLSSSS", "z").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, X, D), 9, P["wall"])
    f.eave(-1, X + 1, 3, 3, "LL")
    # 妻の意匠: 梁・束・格子窓・懸魚がわりの組物
    for z, o in ((D, "south"), (0, "north")):
        q = Face(c, o, 0, X, z, P)
        q.draw(11, ["   ===   ", "  hCCCh  "])
    f.lanterns((2, 4, 6), 2, d=2)
    f.lanterns((1, 3, 5, 7), 7, d=0)                              # 二階の縁の提灯
    yard.maki(c, "north", 4, 7, -1, P); c.set(3, 0, -1, P.furn("oke")[0]); c.set(-1, 0, 11, "barrel[facing=up]"); c.set(-1, 0, 10, P.furn("tawara")[0])
    yard.kemuridashi(c, r, 1, 3, P)
    c.set(1, 0, D + 1, P.furn("shiba")[0]); c.set(2, 0, D + 1, P.furn("ume")[0])
    # --- 一階
    c.fill(1, 0, 1, 7, 0, 8, P["itanoma"], axis="z")
    c.fill(1, 4, 1, 7, 4, D - 1, P["itanoma"], axis="z")
    Face(c, "south", 1, 7, 4, P).draw(3, ["hhhhhhh", "wffwwww", "wffwwww"])
    c.air(1, 0, 1, 7, 3, D - 1)
    yard.hakokaidan(c, [(7, 8), (7, 7), (7, 6), (7, 5)], 1, "north", P)
    c.air(7, 4, 6, 7, 4, 7, keep=False)
    for x in (3, 4, 5):
        c.set(x, 0, 9, "ninkai:shikiishi_slab[type=bottom]")
    Room(c, 1, 5, 6, 8, 1, 3, P).irori(3, 6)
    kit = Room(c, 1, 1, 7, 3, 1, 3, P)
    e.door(D - 2, 1, 1); kit.scan()
    kit.kitchen("north")
    gen = Room(c, 1, 9, 7, D - 1, 0, 4, P)
    gen.along("east", [["hako", "bonsai"], "hako"]); gen.along("west", [None, ["tansu", "ikebana"]]); gen.lamp(4, 11, drop=1)
    c.npc(4, 1, 8, "villager", "south")
    # --- 二階: 表の座敷、階段の間、寝間
    Face(c, "south", 1, 7, 8, P).draw(7, ["hhhhhhh", "wwFFFww", "wwFFFww"])
    Face(c, "south", 1, 7, 4, P).draw(7, ["hhhhhhh", "wwffwww", "wwffwww"])
    c.fill(1, 8, 1, 7, 8, D - 2, P["ceiling"])
    c.air(1, 5, 1, 7, 7, D - 2)
    for z in (5, 6, 7):
        if z > 5:
            c.set(6, 5, z, P["rail"])
    Room(c, 1, 9, 7, D - 2, 5, 3, P).tatami(toko="west")
    mid = Room(c, 1, 5, 5, 7, 5, 3, P)
    mid.along("west", ["hondana", "zen", ["tansu", "bonsai"]]); mid.lamp(3, 6)
    Room(c, 1, 1, 7, 3, 5, 3, P).bedroom(3).loot("ninkai:chests/machiya")
    # --- 土蔵: 石の腰、海鼠壁、漆喰、観音開きの代わりの板戸
    x0, z0, x1, z1 = 11, 1, 17, 7
    base(c, x0, z0, x1, z1, P)
    c.fill(x0, 0, z0, x1, 0, z1, P["stone"])
    c.frame(x0, 1, z0, x1, 2, z1, P["namako"]); c.frame(x0, 3, z0, x1, 8, z1, P["plain"])
    c.air(x0 + 1, 1, z0 + 1, x1 - 1, 7, z1 - 1, keep=False)
    c.fill(x0 + 1, 0, z0 + 1, x1 - 1, 0, z1 - 1, P["itanoma"], axis="x")
    c.fill(x0 + 1, 4, z0 + 1, x1 - 1, 4, z1 - 1, P["itanoma"], axis="x")
    kr = gable((x0 - 1, z0 - 1, x1 + 1, z1 + 1), 8, "LLSS", "z").place(c, P["roof"])
    kr.gable_wall(c, ring(x0, z0, x1, z1), 8, P["plain"])
    for o, z in (("south", z1), ("north", z0)):
        k = Face(c, o, x0, x1, z, P)
        for u in (2, 3, 4):                                       # 二階の小窓: 庇と、開いた厚い戸
            k.set(u, 6, P.s("mushiko", facing="out", lit=u == 3))
        k.set(1, 6, "ninkai:shikkui_wall", 1); k.set(5, 6, "ninkai:shikkui_wall", 1)
        for u in range(1, 6):
            k.set(u, 7, S(P["plain"] + "_slab", type="bottom"), 1)
    k = Face(c, "south", x0, x1, z1, P)
    k.door(3, 1, 1, "amado"); k.set(3, 0, P["stone"])
    k.rect(2, 1, 2, 3, "ninkai:shikkui"); k.rect(4, 1, 4, 3, "ninkai:shikkui"); k.set(3, 3, "ninkai:shikkui")
    k.eave(2, 4, 4, 2, "LL")
    k.set(3, 0, "ninkai:shikiishi_slab[type=bottom]", 1)
    ku = Room(c, x0 + 1, z0 + 1, x1 - 1, z1 - 1, 1, 3, P)
    # 渡り廊下
    c.fill(9, -1, 1, 10, -1, 3, P["stone"]); c.fill(9, 0, 1, 10, 0, 3, P["engawa"], type="double", axis="x")
    for z in (1, 3):
        for x in (9, 10):
            c.set(x, 1, z, P["board"]); c.set(x, 2, z, P.s("koushi", facing="north" if z == 1 else "south", lit=False)); c.set(x, 3, z, P["wall"])
    c.fill(9, 1, 2, 10, 3, 2, "air")
    gable((9, 0, 10, 4), 4, "LL", "x").place(c, P["roof"]); c.fill(9, 4, 2, 10, 4, 2, P["ceiling"])
    Face(c, "west", 1, 7, x0, P).door(1, 1, 1, "amado")
    c.set(9, 3, 2, P.furn("chouchin")[0])
    ku.scan(); ku.storage("ninkai:chests/kura")
    for y in range(1, 5):                                         # 蔵の梯子
        c.set(x0 + 1, y, z1 - 1, "ladder[facing=north]")
    up = Room(c, x0 + 1, z0 + 1, x1 - 1, z1 - 1, 5, 3, P)
    up.doors.add((x0 + 1, z1 - 2)); up.doors.add((x0 + 1, z1 - 1))
    up.storage(fill=.6)
    c.fill(x0 + 1, 8, z0 + 1, x1 - 1, 8, z1 - 1, P["ceiling"], only="empty")
    # --- 庭と塀
    yard.hei(c, "south", 9, 17, D, P, ends=True)
    yard.hei(c, "east", 8, D - 1, 17, P, ends=False)
    for x in (10, 11, 12):                                        # 木戸
        c.fill(x, 0, D, x, 2, D, "air")
    c.fill(9, 0, D, 9, 3, D, P.s("pillar", axis="y")); c.fill(13, 0, D, 13, 3, D, P.s("pillar", axis="y"))
    c.fill(9, 3, D, 13, 3, D, P.s("pillar", axis="x"))
    Face(c, "south", 9, 13, D, P).door(1, 0, 3, "koushido", open=(1,))
    gable((8, D - 1, 14, D + 1), 4, "L", "x").place(c, P["roof"])
    yard.niwa(c, 9, 8, 16, D - 1, -1, P, seed=4, keep=((10, 12), (11, 12), (12, 12), (11, 11), (14, 8), (13, 8), (15, 8), (9, 8), (9, 9), (9, 10)))
    for p in ((11, 12), (11, 11), (11, 10), (12, 9), (13, 9), (14, 8)):
        c.set(p[0], 0, p[1], "ninkai:tobiishi")
    yard.matsu(c, 16, 0, 10, 5, lean=(-1, 0))
    yard.tourou(c, 9, 0, 9, P)
    c.meta.update(lot=(0, 0, 17, D), door=5, cuts=[4, 8], eyes=[("day garden", (12.5, 1.7, 11.6), (13.2, 3, 4)), ("irori", (6.4, 2.7, 8.7), (1.5, 1.4, 5)), ("kura", (16.4, 2.6, 6.4), (12, 1.6, 2)), ("zashiki", (7.6, 6.7, 11.6), (1, 5.4, 9.5)), ("day street", (3, 1.62, 22), (8, 4, 10))])
    return c


@blueprint("homura/tsuji_no_ie", roles=["shop", "meshi"])
def tsuji_no_ie():
    """辻の飯屋「赤提灯」。二つの通りに向いた角の家。朱の瓦、ぐるりと回る庇、二階は貸し座敷"""
    c = Canvas(seed=41)
    P = pal("homura", noren="ai", roof="yane_shu", accent="brown")
    N = 10
    base(c, 0, 0, N, N, P, (1, 1, 9, 9))
    for o, at in (("south", N), ("east", N)):                     # 表の二面: 戸口と格子
        f = Face(c, o, 0, N, at, P)
        if o == "south":
            f.draw(4, ["wwwwwwwwwww", "|hhhh|RRRR|", "|KKKK|    |", "|KKKK|    |", "|BBBB|    |"])
            f.door(6, 0, 4, open=(1, 2))
        else:
            f.draw(4, ["wwwwwwwwwww", "|RRRR|hhhh|", "|    |KKKK|", "|    |KKKK|", "|    |BBBB|"])
            f.door(1, 0, 4, open=(1, 2))
        for u in (range(6, 10) if o == "south" else range(1, 5)):
            f.set(u, 2, P.s("noren", facing="out"), 1)
        f.beam(0, N, 3, d=1, type="bottom")
        f.lanterns((1, 3, 7, 9) if o == "south" else (9, 7, 3, 1), 3, d=2)     # 軒に並ぶ提灯
    for o, at in (("north", 0), ("west", 0)):
        f = Face(c, o, 0, N, at, P)
        f.draw(4, ["wwwwwwwwwww", "|hhhh|hhhh|", "|wKKw|wRRw|", "|BBBB|BBBB|", "|oooo|oooo|"])
    skirt((-2, -2, N + 2, N + 2), 4, 3, "LLL", ("south", "east", "north", "west")).place(c, P["roof"])
    # 二階(1マス引っ込む)
    for o, at in (("south", 9), ("east", 9), ("north", 1), ("west", 1)):
        f = Face(c, o, 1, 9, at, P)
        front = o in ("south", "east")
        f.draw(8, ["wwwwwwwww", "|SSS|SSS|" if o == "south" else "|SSS|wSS|" if front else "|hhh|hhh|", "|SSS|SSS|" if o == "south" else "|SSS|wSS|" if front else "|wKw|wKw|", "|BBB|BBB|"])
    tri = []
    r = irimoya((-1, -1, N + 1, N + 1), 8, "LLLSSS", "x", 3, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(1, 1, 9, 9), 8, P["wall"])
    # 一階: 土間の飯台、小上がり、板場
    c.air(1, 0, 1, 9, 3, 9)
    c.fill(1, 4, 1, 9, 4, 9, P["itanoma"], axis="x")
    yard.hakokaidan(c, [(9, 2), (8, 2), (7, 2), (6, 2), (5, 2)], 0, "west", P)
    c.air(6, 4, 2, 7, 4, 2, keep=False)
    for x, h in ((9, 1), (8, 1), (7, 2), (6, 3), (5, 3)):
        c.fill(x, 0, 1, x, h - 1, 1, "barrel[facing=up]")
    c.set(5, 4, 2, "spruce_stairs[facing=west,half=bottom,shape=straight]")
    c.fill(1, 0, 6, 3, 0, 9, P["itanoma"], axis="z")               # 小上がり
    ag = Room(c, 1, 6, 3, 9, 1, 3, P); ag.doors = {(3, 7), (3, 8)}; ag.tatami()
    c.set(4, 0, 7, "ninkai:shikiishi_slab[type=bottom]"); c.set(4, 0, 8, "ninkai:shikiishi_slab[type=bottom]")
    c.fill(3, 0, 5, 3, 3, 5, P.s("pillar", axis="y")); c.fill(1, 3, 5, 2, 3, 5, P["wall_h"])
    it = Room(c, 1, 1, 4, 4, 0, 4, P); it.doors = {(4, 3)}
    it.along("west", ["kama_dai", "kama", "kama", "mizugame"]); it.along("north", [None, "sagyoudai", ["hako", "tsubo"]])
    for p, s in (((1, 1, 2), "cauldron"), ((1, 1, 3), "flower_pot")):
        c.set(*p, s)
    for x, z in ((4, 5), (5, 5), (5, 4)):                         # 板場の台
        c.set(x, 0, z, "spruce_planks")
    c.set(4, 1, 5, P.furn("rousoku")[0]); c.set(5, 1, 5, "flower_pot"); c.set(5, 1, 4, "potted_bamboo")
    it.lamp(3, 3, drop=1)
    c.npc(3, 0, 3, "cook", "south", shop="meshi")
    do = Room(c, 5, 3, 9, 9, 0, 4, P)
    for x, z in ((7, 5), (8, 5), (6, 8), (7, 8)):
        do.put(x, z, S("spruce_trapdoor[half=top,open=false,facing=north]"))
        c.set(x, 1, z, P.furn("rousoku")[0] if (x + z) % 3 == 0 else "flower_pot" if x == 7 else "air")
    for x, z in ((7, 4), (8, 4), (7, 6), (8, 6), (6, 7), (7, 7), (6, 9), (7, 9)):
        do.put(x, z, "spruce_slab[type=bottom]")
    do.lamp(7, 5, drop=1); do.lamp(7, 8, drop=1)
    c.npc(9, 0, 6, "villager", "west")
    # 二階: 廊下と座敷二つ
    Face(c, "south", 2, 8, 4, P).draw(7, ["hhhhhhh", "wFFwKKw", "wFFwwww"])
    c.fill(2, 8, 2, 8, 8, 8, P["ceiling"])
    c.air(2, 5, 2, 8, 7, 8)
    for x in (5, 6, 7):
        c.set(x, 5, 3, P["rail"])
    Room(c, 2, 5, 8, 8, 5, 3, P).tatami(toko="west")
    Face(c, "south", 0, N, N, P).kanban(5, 3, "meshi", d=2); Face(c, "east", 0, N, N, P).kanban(5, 3, "meshi", d=2)
    for p in ((-1, 0, 9), (-1, 0, 8), (-1, 1, 9), (0, 0, 11), (1, 0, 11)):  # 酒樽
        c.set(*p, "barrel[facing=up]")
    c.set(1, 1, 11, P.furn("bonsai")[0]); c.set(3, 0, 11, P.furn("take_hachi")[0]); yard.maki(c, "north", 2, 7, -1, P)
    for z in (2, 3, 4):                                           # 待つ客の縁台
        c.set(11, 0, z, "spruce_slab[type=bottom]"); c.mark("seat", 11, 0, z, face="east")
    ro = Room(c, 2, 2, 8, 3, 5, 3, P)
    ro.put(2, 2, ["tansu", "bonsai"], facing="south"); ro.lamp(3, 2); ro.loot("ninkai:chests/machiya")
    c.meta.update(lot=(0, 0, N, N), door=7, cuts=[4, 8], eyes=[("eatery", (9.4, 1.62, 9.3), (3, 1.2, 2)), ("day street", (17, 1.62, 18), (6, 4, 6)), ("zashiki", (8.4, 6.6, 8.5), (3, 5.5, 5))])
    return c
