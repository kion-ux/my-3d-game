"""焔ノ里の商店。どれも正面は南へ開き、床は道と同じ高さ。客は土間から勘定台ごしに主と話す。軒の上に、商いを一目で伝える大看板を載せる。"""
from nkb import Canvas, Face, Room, S, gable, pal, skirt, yard
from nkb.catalog import blueprint

from .homura_machiya import base, ring


def tana(c, id, cells, facing):
    for x, y, z in cells:
        c.set(x, y, z, f"ninkai:{id}[facing={facing}]")


def dai(c, xs, z, cloth="brown"):
    """勘定台: 上付きの半ブロックに裂を敷く"""
    for x in xs:
        c.set(x, 0, z, "spruce_slab[type=top]")
        if cloth:
            c.set(x, 1, z, S(cloth + "_carpet"))


def chouba(c, xs, at):
    """帳場: 半段上げた板の間。背の低い主も、勘定台の向こうに胸から上が見える。主の立つ at の床は、置く時に dan の印が塞ぐ"""
    for x in xs:
        for z in (2, 3):
            if (x, z) != (at, 3):
                c.set(x, 0, z, "spruce_slab[type=bottom]")


def mise(seed, noren, W, D, P, upper=True, floor="stone"):
    """店の箱。間口 0..W、奥行 0..D。表は柱だけで開け、軒から上は低い二階(物置)"""
    c = Canvas(seed=seed)
    base(c, 0, 0, W, D, P, (1, 1, W - 1, D - 1))
    top = 7 if upper else 4
    for o, a1, at in (("north", W, 0), ("east", D, W), ("west", D, 0)):
        g = Face(c, o, 0, a1, at, P)
        m = g.n - 2
        rows = ["=" * g.n, "|" + "h" * m + "|", "|" + "p" * m + "|", "|" + "B" * m + "|", "|" + "o" * m + "|"]
        g.draw(4, rows)
        if upper:
            g.draw(top, ["w" * g.n, "|" + "h" * m + "|", "|" + "BB".center(m, "B") + "|"])
    c.air(1, 0, 1, W - 1, 3, D)
    c.fill(1, 4, 1, W - 1, 4, D - 1, P["ceiling"])
    r = gable((-1, -1, W + 1, D + 1), top, "LL" if W > 8 else "LL", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, W, D), top + 1, P["wall"])
    return c, r


@blueprint("homura/makimonoya", roles=["shop", "makimono"])
def makimonoya():
    """巻物屋。紫の暖簾。軒の上に、金の軸を付けた大巻物の看板。壁いっぱいの巻物棚と、脚立の要る高さまで積んだ塔"""
    P = pal("homura", accent="purple")
    W, D = 8, 9
    c, r = mise(51, "makimono", W, D, P)
    f = Face(c, "south", 0, W, D, P)
    f.draw(7, ["wwwwwwwww", "|CCC|CCC|", "|BBB|BBB|", "=========", "|   |   |", "|   |   |", "|   |   |", "|   |   |"])
    f.beam(0, W, 3, d=1, type="bottom")
    f.eave(-1, W + 1, 4, 2, "LL")
    for u in (1, 2, 3):
        f.set(u, 2, "ninkai:noren_makimono", 1, facing="out")
    f.lanterns((0, 4), 2, d=1)
    f.kanban(8, 3, "makimono", d=2)
    # 見世棚: 通りへ向けた巻物
    for u in (5, 6, 7):
        f.set(u, 0, "ninkai:makimono_dana", 0, facing="out")
    c.set(5, 1, D, S("purple_carpet")); c.set(6, 1, D, "ninkai:andon"); c.set(7, 1, D, S("purple_carpet"))
    c.set(4, 6, D + 1, "ninkai:oo_kanban_makimono[facing=south]")
    # 中
    c.fill(1, -1, 1, W - 1, -1, 3, P["itanoma"], axis="x")
    chouba(c, range(1, W), 4); dai(c, range(2, W), 4, "purple")
    c.set(6, 1, 4, "ninkai:andon_maru")
    tana(c, "makimono_dana", [(x, y, 1) for x in range(1, W) for y in range(0, 4) if not (x == 4 and y > 1)], "south")
    tana(c, "makimono_dana", [(7, y, z) for y in range(0, 3) for z in (6, 7)], "west")
    tana(c, "makimono_dana", [(1, y, 3) for y in (0, 1, 2)], "east")
    c.npc(4, 0, 3, "shopkeeper", "south", shop="makimono", dan="spruce_slab")
    c.set(4, 3, 6, P.furn("chouchin")[0]); c.set(4, 3, 3, P.furn("chouchin")[0])
    c.set(8, 0, D + 1, "barrel[facing=up]"); c.set(8, 1, D + 1, P.furn("bonsai")[0])
    yard.maki(c, "north", 2, 5, -1, P)
    c.mark("rope", 1, 6, D + 1)
    c.meta.update(lot=(0, 0, W, D + 1), door=2, cuts=[4], sealed=[(1, 5, 1, W - 1, 6, D - 1), (1, 0, 1, W - 1, 3, 4)], eyes=[("shop", (2.2, 1.62, 8.6), (4.6, 1.3, 2)), ("day street", (-2.5, 1.62, 17), (5, 3.0, 8)), ("front", (4.5, 1.7, 17), (4.5, 3.2, 8))])
    return c


def omise(c, f, W, n, at, id, lamps, P, y=3):
    """表の決まり: 差し鴨居・庇・暖簾(at から n 枚)・提灯・袖看板"""
    f.beam(0, W, y, d=1, type="bottom")
    f.eave(-1, W + 1, y + 1, 2, "LL")
    for u in range(at, at + n):
        f.set(u, y - 1, "ninkai:noren_" + id, 1, facing="out")
    f.lanterns(lamps, y - 1, d=1)


@blueprint("homura/bukiya", roles=["shop", "buki"])
def bukiya():
    """武器屋。黒い焼杉の平屋に、炉の煙出し。左が火床と金床の土間、右が刀架を背にした勘定台。軒の上に人の倍ある大太刀の看板"""
    P = pal("homura", accent="red")
    W, D = 10, 9
    c = Canvas(seed=52)
    base(c, 0, 0, W, D, P, (1, 1, W - 1, D - 1), core="cobblestone")
    for o, a1, at in (("north", W, 0), ("east", D, W), ("west", D, 0)):
        g = Face(c, o, 0, a1, at, P)
        m = g.n - 2
        g.draw(6, ["=" * g.n, "|" + "h" * m + "|", "|" + "p" * m + "|", "|" + "y" * m + "|", "|" + "y" * m + "|", "|" + "y" * m + "|", "|" + "o" * m + "|"])
    c.air(1, 0, 1, W - 1, 5, D)
    f = Face(c, "south", 0, W, D, P)
    f.draw(6, ["===========", "|ppppppppp|", "|ppppppppp|", "===========", "|   |     |", "|   |     |", "|   |     |"])
    omise(c, f, W, 5, 5, "buki", (0, 4, 10), P)
    f.kanban(10, 3, "buki", d=2)
    r = gable((-1, -1, W + 1, D + 1), 6, "LL", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, W, D), 7, P["wall"])
    c.fill(1, 3, 6, W - 1, 3, 6, P.s("beam", axis="x"))
    # 火床の土間(左)
    c.fill(1, -1, 1, 3, -1, D - 1, "ninkai:shikiishi")
    c.set(1, 0, 2, "blast_furnace[facing=south,lit=true]"); c.set(2, 0, 2, "mud_bricks"); c.set(3, 0, 2, "blast_furnace[facing=south,lit=true]")
    c.fill(1, 0, 1, 3, 4, 1, "mud_bricks"); c.set(2, 1, 2, "campfire[lit=true]"); c.set(1, 1, 2, "mud_brick_wall"); c.set(3, 1, 2, "mud_brick_wall")
    c.fill(1, 3, 2, 3, 3, 2, "mud_bricks"); c.fill(1, 4, 2, 3, 5, 2, "mud_bricks"); c.fill(1, 5, 1, 3, 5, 1, "mud_bricks"); c.set(1, 2, 2, "mud_brick_wall"); c.set(3, 2, 2, "mud_brick_wall")
    c.set(2, 0, 5, "anvil[facing=east]"); c.set(1, 0, 4, "water_cauldron[level=3]"); c.set(1, 0, 6, P.furn("toishi")[0]); c.set(1, 0, 7, "barrel[facing=up]"); c.set(1, 1, 7, "ninkai:teshoku[lit=true]")
    c.fill(4, 0, 1, 4, 5, 3, P["wall"]); c.set(4, 0, 3, P.s("pillar", axis="y")); c.fill(4, 1, 3, 4, 5, 3, P.s("pillar", axis="y"))
    # 勘定台と刀架(右)
    c.fill(5, -1, 1, W - 1, -1, 3, P["itanoma"], axis="x")
    chouba(c, range(5, W), 7); dai(c, range(5, W), 4, "red")
    c.set(9, 1, 4, "ninkai:andon")
    tana(c, "buki_dana", [(x, y, 1) for x in range(5, W) for y in range(0, 4) if not (x == 7 and y > 1)], "south")
    tana(c, "buki_dana", [(9, y, z) for y in range(0, 3) for z in (6, 7)], "west")
    c.fill(5, 4, 1, W - 1, 5, 1, P["plain"])
    c.set(4, 0, 5, "ninkai:buki_dana[facing=south]"); c.set(4, 1, 5, S("red_carpet"))
    c.npc(7, 0, 3, "shopkeeper", "south", shop="buki", dan="spruce_slab")
    c.set(7, 3, 7, P.furn("chouchin")[0]); c.fill(1, 4, 7, W - 1, 4, 7, P.s("beam", axis="x"))
    yard.kemuridashi(c, r, 2, 2, P)
    c.set(5, 5, D + 1, "ninkai:oo_kanban_buki[facing=south]")
    yard.maki(c, "west", 2, 6, -1, P); c.set(0, 0, D + 1, "barrel[facing=up]"); c.set(0, 1, D + 1, P.furn("take_hachi")[0])
    c.meta.update(lot=(-1, 0, W, D + 1), door=2, cuts=[4], sealed=[(1, 4, 4, W - 1, 6, D - 1)], eyes=[("shop", (6.0, 1.62, 8.6), (7.2, 1.3, 2)), ("fire", (3.4, 1.62, 8.4), (2.2, 1.0, 2)), ("day street", (-3, 1.62, 18), (6, 3.2, 8)), ("front", (5.5, 1.7, 18), (5.5, 3.0, 8))])
    return c


@blueprint("homura/douguya", roles=["shop", "dougu"])
def douguya():
    """道具屋。間口の狭い二階家。藍の暖簾をくぐると、天井まで小引出しの箪笥。二階の手摺りから鉤縄の大看板"""
    P = pal("homura", accent="blue", walls="ainezu")
    W, D = 6, 10
    c, r = mise(53, "dougu", W, D, P)
    f = Face(c, "south", 0, W, D, P)
    f.draw(7, ["wwwwwww", "|C|C|C|", "|B|B|B|", "=======", "|     |", "|     |", "|     |", "|     |"])
    omise(c, f, W, 3, 1, "dougu", (0, 4), P)
    f.kanban(6, 3, "dougu", d=2)
    f.set(5, 0, "ninkai:dougu_dana", 0, facing="out"); f.set(4, 0, "ninkai:dougu_dana", 0, facing="out")
    c.set(5, 1, D, "ninkai:andon"); c.set(4, 1, D, S("blue_carpet"))
    c.set(3, 6, D + 1, "ninkai:oo_kanban_dougu[facing=south]")
    c.fill(1, -1, 1, W - 1, -1, 3, P["itanoma"], axis="x")
    chouba(c, range(1, W), 3); dai(c, range(2, W), 4, "blue")
    c.set(5, 1, 4, "ninkai:andon_maru")
    tana(c, "dougu_dana", [(x, y, 1) for x in range(1, W) for y in range(0, 4) if not (x == 3 and y > 1)], "south")
    tana(c, "dougu_dana", [(1, y, 3) for y in (0, 1, 2)], "east")
    tana(c, "dougu_dana", [(5, y, z) for y in range(0, 3) for z in (6, 7)], "west")
    c.set(1, 0, 6, "barrel[facing=up]"); c.set(1, 1, 6, "ninkai:teshoku[lit=true]"); c.set(1, 0, 7, P.furn("tawara")[0])
    c.npc(3, 0, 3, "shopkeeper", "south", shop="dougu", dan="spruce_slab")
    c.set(3, 3, 7, P.furn("chouchin")[0]); c.set(3, 3, 3, P.furn("chouchin")[0])
    c.set(0, 0, D + 1, "barrel[facing=up]"); c.set(0, 1, D + 1, P.furn("take_hachi")[0])
    yard.maki(c, "north", 1, 3, -1, P)
    c.meta.update(lot=(0, 0, W, D + 1), door=2, cuts=[4], sealed=[(1, 5, 1, W - 1, 6, D - 1), (1, 0, 1, W - 1, 3, 4)], eyes=[("shop", (2.4, 1.62, 9.6), (3.6, 1.3, 2)), ("day street", (-3, 1.62, 18), (4, 3.2, 9)), ("front", (3.5, 1.7, 18), (3.5, 3.4, 9))])
    return c


@blueprint("homura/yorozuya", roles=["shop", "yorozu"])
def yorozuya():
    """よろず屋。間口いっぱいを開け放ち、樽・俵・籠を往来まで並べる。福瓢の大看板"""
    P = pal("homura", accent="yellow", walls="tsuchi")
    W, D = 10, 8
    c, r = mise(54, "yorozu", W, D, P)
    f = Face(c, "south", 0, W, D, P)
    f.draw(7, ["wwwwwwwwwww", "|RRR|h|RRR|", "|bbb|p|bbb|", "===========", "|         |", "|         |", "|         |", "|         |"])
    omise(c, f, W, 5, 3, "yorozu", (0, 2, 8), P)
    f.kanban(10, 3, "yorozu", d=2)
    c.set(5, 6, D + 1, "ninkai:oo_kanban_yorozu[facing=south]")
    c.fill(1, -1, 1, W - 1, -1, 3, P["itanoma"], axis="x")
    chouba(c, range(1, W), 6); dai(c, range(4, 9), 4, "yellow"); c.set(2, 0, 4, "ninkai:yorozu_dana[facing=south]"); c.set(3, 0, 4, "ninkai:yorozu_dana[facing=south]")
    c.set(2, 1, 4, P.furn("tsubo")[0]); c.set(3, 1, 4, "ninkai:andon")
    tana(c, "yorozu_dana", [(x, y, 1) for x in range(1, W) for y in range(0, 4) if not (x == 6 and y > 1)], "south")
    tana(c, "yorozu_dana", [(9, y, z) for y in range(0, 3) for z in (3, 5, 6)], "west")
    tana(c, "yorozu_dana", [(1, y, z) for y in range(0, 3) for z in (5, 6)], "east")
    c.npc(6, 0, 3, "shopkeeper", "south", shop="yorozu", dan="spruce_slab")
    # 往来の見世棚
    for x, s, t in ((1, "barrel[facing=up]", P.furn("take_hachi")[0]), (2, "ninkai:yorozu_dana[facing=south]", "yellow_carpet"), (8, "ninkai:warataba[axis=x]", "ninkai:teshoku[lit=true]"), (9, "ninkai:yorozu_dana[facing=south]", "orange_carpet")):
        c.set(x, 0, D, s); c.set(x, 1, D, t)
    for x, s in ((0, "ninkai:warataba[axis=z]"), (9, "barrel[facing=south]"), (10, "composter[level=6]")):
        c.set(x, 0, D + 1, s)
    c.set(0, 1, D + 1, "pumpkin"); c.set(9, 1, D + 1, "melon")
    for x in (3, 6, 8):
        c.set(x, 3, 6, P.furn("chouchin")[0])
    c.set(5, 3, 3, P.furn("chouchin")[0])
    yard.maki(c, "north", 2, 7, -1, P)
    c.mark("cat", 4, 0, 6)
    c.meta.update(lot=(0, 0, W, D + 1), door=5, cuts=[4], sealed=[(1, 5, 1, W - 1, 6, D - 1), (1, 0, 1, W - 1, 3, 4)], eyes=[("shop", (4.6, 1.62, 8.0), (6.2, 1.3, 2)), ("day street", (-3, 1.62, 17), (6, 3.0, 8)), ("front", (5.5, 1.7, 17), (5.5, 3.2, 8))])
    return c


@blueprint("homura/kusuriya", roles=["shop", "kusuri"])
def kusuriya():
    """薬屋。萌黄の暖簾に白壁。百味箪笥を背に、薬研を碾く主。軒先で薬草を干す"""
    P = pal("homura", accent="green")
    W, D = 8, 8
    c, r = mise(55, "kusuri", W, D, P)
    f = Face(c, "south", 0, W, D, P)
    f.draw(7, ["wwwwwwwww", "|vCCCCCv|", "|vBBBBBv|", "=========", "|   |RRR|", "|   |RRR|", "|   |BBB|", "|   |ooo|"])
    omise(c, f, W, 3, 1, "kusuri", (0, 4), P)
    f.kanban(8, 3, "kusuri", d=2)
    c.set(4, 6, D + 1, "ninkai:oo_kanban_kusuri[facing=south]")
    c.fill(1, -1, 1, W - 1, -1, 3, P["itanoma"], axis="x")
    chouba(c, range(1, W), 4); dai(c, range(2, W), 4, "green")
    c.set(6, 1, 4, "ninkai:andon")
    tana(c, "kusuri_dana", [(x, y, 1) for x in range(1, W) for y in range(0, 4) if not (x == 4 and y > 1)], "south")
    tana(c, "kusuri_dana", [(1, y, 3) for y in (0, 1, 2)], "east")
    tana(c, "kusuri_dana", [(7, y, 6) for y in range(0, 3)], "west")
    c.set(7, 0, 7, "water_cauldron[level=2]")
    c.set(6, 0, 7, "barrel[facing=up]"); c.set(6, 1, 7, P.furn("ikebana")[0])
    c.npc(4, 0, 3, "shopkeeper", "south", shop="kusuri", dan="spruce_slab")
    c.set(4, 3, 6, P.furn("chouchin")[0]); c.set(4, 3, 3, P.furn("chouchin")[0])
    for x, p in ((5, "potted_fern"), (6, "potted_azalea_bush"), (7, "potted_red_mushroom")):
        c.set(x, 0, D + 1, "barrel[facing=south]"); c.set(x, 1, D + 1, p)
    yard.maki(c, "north", 2, 4, -1, P)
    c.meta.update(lot=(0, 0, W, D + 1), door=2, cuts=[4], sealed=[(1, 5, 1, W - 1, 6, D - 1), (1, 0, 1, W - 1, 3, 4)], eyes=[("shop", (2.2, 1.62, 7.6), (4.6, 1.3, 2)), ("day street", (-2.5, 1.62, 16), (5, 3.0, 8)), ("front", (4.5, 1.7, 16), (4.5, 3.2, 8))])
    return c


@blueprint("homura/yatai", roles=["shop", "yatai"])
def yatai():
    """夜市の屋台三つ: 団子・行商の小間物・くじと巻物。間に縁台を置き、竹竿に渡した提灯で結ぶ"""
    P = pal("homura")
    W, D = 19, 4
    c = Canvas(seed=56)
    c.fill(0, -1, 0, W, -1, D, P["path"])
    for x, id, cl, goods in ((1, "chaya", "orange", "chaya"), (8, "gyoushou", "red", "gyoushou"), (15, "makimono", "purple", "makimono")):
        for i in (0, 3):
            for j in (0, 2):
                c.fill(x + i, 0, j, x + i, 2, j, "spruce_fence")
        for i in (1, 2):
            c.set(x + i, 0, 2, "spruce_slab[type=top]"); c.set(x + i, 1, 2, S(cl + "_carpet"))
        c.fill(x, 3, 2, x + 3, 3, 2, P.slab("bottom")); c.fill(x, 3, 0, x + 3, 3, 0, P.slab("bottom"))
        for i in (1, 2):
            c.set(x + i, 2, 2, f"ninkai:noren_{id}[facing=south]")
        gable((x - 1, -1, x + 4, 3), 3, "L", "x").place(c, "yane_sumi" if goods == "makimono" else "yane_wara")
        c.npc(x + 1, 0, 1, "shopkeeper", "south", shop=goods)
        for i in (-1, 4):
            c.set(x + i, 2, 2, P.furn("chouchin")[0])
    c.set(1, 0, 1, "smoker[facing=east,lit=true]"); c.set(4, 0, 1, "barrel[facing=up]"); c.set(4, 1, 1, P.furn("tsubo")[0])
    c.set(11, 0, 1, "ninkai:yorozu_dana[facing=west]"); c.set(8, 0, 1, "barrel[facing=up]"); c.set(8, 1, 1, "ninkai:teshoku[lit=true]")
    c.set(18, 0, 1, "ninkai:makimono_dana[facing=west]"); c.set(18, 1, 1, "ninkai:makimono_dana[facing=west]"); c.set(15, 0, 1, "barrel[facing=up]"); c.set(15, 1, 1, "ninkai:teshoku[lit=true]")
    yard.endai(c, "south", 5, 7, 4, P); yard.endai(c, "south", 12, 14, 4, P)
    c.meta.update(lot=(0, 0, W, D), door=9, cuts=[2], eyes=[("day street", (-1, 1.62, 12), (9, 1.4, 1)), ("front", (10, 1.7, 14), (10, 1.8, 1))])
    return c
