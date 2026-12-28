"""小さな村の家々。茅葺きの農家・曲り家・板葺きの家・庄屋・納屋・水車小屋・よろず屋。正面はどれも南。土壁に太い柱、軒に干し物、土間と囲炉裏。"""
from nkb import Canvas, Face, Room, S, gable, hip, irimoya, merge, pal, skirt, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint

from .homura_machiya import base, ring

ALL = ("south", "east", "north", "west")
HOSHI = ("ninkai:hoshi_daikon", "ninkai:hoshi_gaki", "ninkai:hoshi_kibi", "ninkai:hoshi_tougarashi")


# ---------------------------------------------------------------- 部品
def hosu(f, us, y, kinds, d=1):
    """軒下へ干し物を並べて吊るす。kinds=HOSHI の番号の並び"""
    for i, u in enumerate(us):
        f.set(u, y, HOSHI[kinds[i % len(kinds)]], d, facing="out")


def tawara(c, x, z, axis="x", y=0, n=3):
    """俵の山。n=一番下の数。axis=俵の寝る向き"""
    s = f"ninkai:komedawara[axis={axis}]"
    for k in range(n):
        for i in range(n - k):
            q = i + (k + 1) // 2
            c.set(x + (0 if axis == "x" else q), y + k, z + (q if axis == "x" else 0), s)


def kamado(c, x, y, z, d, n=2, P=None):
    """土のかまど。n 口。d=焚き口の向き。(x,z) から right 方向へ並ぶ"""
    for i in range(n):
        c.set(x + i, y, z, S("smoker", facing=d, lit=True)); c.set(x + i, y + 1, z, "cauldron" if i % 2 == 0 else "flower_pot")


def niwatsuchi(c, x0, z0, x1, z1, y=-1, seed=0, keep=()):
    """踏み固めた庭。ふちほど草と小石が混じる"""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, z) in keep or c.get(x, y, z) is not None:
                continue
            e = min(x - x0, x1 - x, z - z0, z1 - z)
            q = vnoise(x * .3, seed, z * .3, 4) + hash01(x, 1, z + seed) * .35 - (.35 if e == 0 else .12 if e == 1 else 0)
            c.set(x, y, z, "ninkai:michi_tsuchi" if q > .25 else "coarse_dirt" if q > .12 else "grass_block")


def shibagaki(c, side, a0, a1, at, y=0):
    """柴垣。side=表の向き。a0..a1 の並び、at=もう一方の座標"""
    for a in range(a0, a1 + 1):
        x, z = (a, at) if side in ("north", "south") else (at, a)
        c.set(x, y, z, f"ninkai:shibagaki[facing={side}]")


def ishioki(c, r, x0, x1, faces=("north", "south"), every=2):
    """板葺きの屋根に置いた押さえ木と重し石。緩い屋根の上半分の段の上へ、一段おきに横一列"""
    rows = {}
    for (x, y, z), s in list(c.b.items()):
        if x0 <= x <= x1 and s is not None and getattr(s, "id", "").endswith("_yuru") and s["half"] == "top" and s["facing"] in ("north", "south") and s["shape"] in (None, "straight"):
            rows.setdefault((y, z), []).append((x, "south" if s["facing"] == "north" else "north"))
    for i, ((y, z), l) in enumerate(sorted(rows.items())):
        for x, f in l:
            if c.get(x, y + 1, z) is None:
                c.set(x, y + 1, z, f"ninkai:yane_ishi[facing={f}]")


def walls(c, X, D, P, rows_n, rows_ew, y=4):
    Face(c, "north", 0, X, 0, P).draw(y, rows_n)
    for o, at in (("east", X), ("west", 0)):
        Face(c, o, 0, D, at, P).draw(y, rows_ew)


# ---------------------------------------------------------------- 農家
@blueprint("mura/nouka", roles=["house"])
def nouka():
    """茅葺きの直屋。右に土間、左に囲炉裏の間と奥の座敷。軒いっぱいの干し大根、庭に臼と梅干しの笊"""
    c = Canvas(seed=101)
    P = pal("nouson")
    X, D = 13, 9
    base(c, 0, 0, X, D, P, (9, 1, X - 1, D - 1))
    c.fill(0, 0, 0, 8, 0, D, P["stone"])
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["wwwwwwwwwwwwww", "|hhh|hhh|hhhh|", "|SSS|SSS|w  w|", "|SSS|SSS|w  w|", "|ooo|ooo|b  b|"])
    walls(c, X, D, P, ["wwwwwwwwwwwwww", "|hhhh|hhh|hhh|", "|wwRR|wKw|wKw|", "|bbbb|bbb|bbb|", "|oooo|ooo|ooo|"], ["wwwwwwwwww", "|hhhhhhhh|", "|wwKwwKww|", "|bbbbbbbb|", "|oooooooo|"])
    tri = []
    r = irimoya((-2, -2, X + 2, D + 2), 4, "LLSSSSS", "x", 4, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(0, 0, X, D), 4, P["wall"])
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(1, 0, 1, 7, 0, D - 1, P["itanoma"], axis="x"); c.fill(8, 0, 1, 8, 0, D - 1, P["itanoma"], axis="z")
    for z in (1, 4, D - 1):                                        # 大黒柱と、土間境の柱
        c.fill(8, 1, z, 8, 3, z, P.s("pillar", axis="y"))
    c.fill(1, 3, 4, X - 1, 3, 4, P.s("pillar", axis="x"), only="empty")
    Face(c, "south", 1, 7, 4, P).draw(2, ["www|FFF", "www|FFF"])
    c.fill(1, 4, 1, 8, 4, 3, P["ceiling"])                          # 座敷だけ天井。囲炉裏と土間は屋根裏まで吹き抜け
    f.door(10, 0, 2, open=(1,))
    # 縁側と軒
    yard.engawa(c, "south", 0, 8, D + 1, P, y=0, stone=(2, 6))
    f.posts((0, 4, 8), 0, 2, d=2, role="post"); f.beam(0, X, 3, d=2); f.posts((13,), 0, 2, d=2, role="post")
    f.beam(0, X, 3, d=1, type="top")
    hosu(f, (1, 2, 3), 2, (0,)); hosu(f, (5, 6, 7), 2, (1,))
    f.lanterns((9,), 2, d=2)
    # 中
    za = Room(c, 1, 1, 7, 3, 1, 3, P); za.tatami(toko="west", lamp=True)
    ir = Room(c, 1, 5, 7, D - 1, 1, 3, P); ir.irori(4, 6)
    do = Room(c, 9, 1, X - 1, D - 1, 0, 4, P)
    kamado(c, 9, 0, 1, "south", 2)
    c.set(11, 0, 1, P.furn("mizugame")[0]); c.set(12, 0, 1, P.furn("sagyoudai")[0]); c.set(12, 1, 1, P.furn("tsubo")[0])
    tawara(c, 12, 3, "x", n=2); c.set(12, 0, 6, P.furn("oke")[0]); c.set(12, 0, 7, "ninkai:seoi_kago[facing=west]")
    c.set(10, 3, 5, P.furn("tsuri")[0]); c.set(10, 3, 4, P.s("pillar", axis="x")); c.set(9, 0, 5, "ninkai:shikiishi_slab[type=bottom]"); c.set(9, 0, 6, "ninkai:shikiishi_slab[type=bottom]")
    c.set(11, 2, 1, "ninkai:hoshi_tougarashi[facing=south]") if c.solid(11, 3, 1) else None
    yard.kemuridashi(c, r, 9, 3, P)
    c.npc(10, 0, 3, "villager", "north"); c.npc(6, 1, 6, "villager", "west")
    # 外: 薪、農具、蓑笠、臼、笊
    yard.maki(c, "west", 2, 7, -1, P); e = Face(c, "east", 0, D, X, P)
    e.set(2, 0, "ninkai:nougu", 1, facing="out"); e.set(4, 1, "ninkai:mino_kasa", 1, facing="out"); c.set(X + 1, 0, 2, "barrel[facing=up]"); c.set(X + 1, 0, 1, P.furn("oke")[0])
    niwatsuchi(c, 0, D + 1, X, D + 5, seed=3)
    c.set(1, 0, D + 4, "ninkai:ume_zaru[facing=south]"); c.set(3, 0, D + 4, "ninkai:ume_zaru[facing=south]"); c.set(12, 0, D + 3, "ninkai:usu[facing=west]")
    c.set(6, 0, D + 5, P.furn("roji")[0])
    c.npc(2, 0, D + 3, "hyakushou", "south"); c.mark("seat", 5, 1, D + 1, face="south"); c.mark("seat", 3, 1, D + 1, face="south")
    c.meta.update(lot=(0, 0, X, D + 5), door=10, cuts=[4], eyes=[("day niwa", (12.5, 1.9, 21), (5.5, 2.6, 8)), ("irori", (7.6, 2.8, 8.3), (3, 1.6, 4.6)), ("doma", (10.2, 1.62, 8), (11, 1.2, 1)), ("night", (3, 1.8, 18), (8, 2.4, 9))])
    return c


@blueprint("mura/magariya", roles=["house"])
def magariya():
    """曲り家。母屋から手前へ折れた棟が馬屋。人と馬がひとつ屋根の下で冬を越す"""
    c = Canvas(seed=102)
    P = pal("nouson", accent="green")
    X, D, W = 15, 8, 5                                             # 母屋の幅と奥行、馬屋の幅
    Z = 15                                                         # 馬屋の先
    base(c, 0, 0, X, D, P, (W + 1, 1, 9, D - 1)); base(c, 0, D, W, Z, P, (1, D, W - 1, Z - 1))
    c.fill(10, 0, 0, X, 0, D, P["stone"])
    f = Face(c, "south", W, X, D, P)
    f.draw(4, ["wwwwwwwwwww", "|hhhh|hhhh|", "|w  w|SSSS|", "|w  w|SSSS|", "|b  b|oooo|"])
    Face(c, "north", 0, X, 0, P).draw(4, ["w" * 16, "|hhhh|hhhh|hhhh|", "|wRRw|wKKw|wwww|", "|bbbb|bbbb|bbbb|", "|oooo|oooo|oooo|"])
    Face(c, "east", 0, D, X, P).draw(4, ["wwwwwwwww", "|hhhhhhh|", "|wwKKKww|", "|bbbbbbb|", "|ooooooo|"])
    Face(c, "west", 0, Z, 0, P).draw(4, ["w" * 16, "|hhhhhhh|hhhhhh|", "|wwKKKww|wRRRRw|", "|bbbbbbb|bbbbbb|", "|ooooooo|oooooo|"])
    g = Face(c, "south", 0, W, Z, P)
    g.draw(4, ["wwwwww", "|hhhh|", "|w  w|", "|w  w|", "|b  b|"])
    e = Face(c, "east", D, Z, W, P)                                 # 馬屋の東の面(庭に面する)
    e.draw(4, ["wwwwwwww", "|hhhhhh|", "|w    w|", "|wBBBBw|", "|oBBBBo|"])
    c.fill(W, 0, D, W, 4, D, P.s("pillar", axis="y"))
    main = gable((-2, -2, X + 2, D + 2), 4, "LLSSSS", "x")
    wing = gable((-2, 4, W + 2, Z + 2), 4, "LLSS", "z")
    r = merge(main, wing).place(c, P["roof"])
    for x in (2, 3):                                               # 馬屋の棟は母屋の斜面に突き当たって止まる
        c.set(x, 7, 6, "ninkai:%s[facing=north,shape=straight]" % P["roof"])
    tri = ring(0, 0, X, D) + [(x, Z) for x in range(W + 1)]
    r.gable_wall(c, tri, 4, P["wall"])
    c.air(1, 0, 1, X - 1, 3, D - 1); c.air(1, 0, D, W - 1, 3, Z - 1)
    c.fill(1, 4, D + 1, W - 1, 4, Z - 1, P["ceiling"])
    c.fill(10, 0, 1, X - 1, 0, D - 1, P["itanoma"], axis="x"); c.fill(10, 1, 1, 10, 3, 1, P.s("pillar", axis="y")); c.fill(10, 1, D - 1, 10, 3, D - 1, P.s("pillar", axis="y"))
    c.fill(1, 3, 4, X - 1, 3, 4, P.s("pillar", axis="x"), only="empty"); c.fill(W, 3, 1, W, 3, D - 1, P.s("pillar", axis="z"), only="empty")
    f.door(2, 0, 2, open=(1,))
    # 馬屋: 藁を敷いた床と飼い葉桶。土間とは柵で仕切る
    for x in range(1, W):
        for z in range(D + 1, Z):
            c.set(x, -1, z, "ninkai:michi_tsuchi" if hash01(x, 2, z) < .4 else "ninkai:warataba[axis=%s]" % ("x" if hash01(x, 3, z) < .5 else "z"))
    c.fill(1, -1, 1, W, -1, D - 1, P["doma"])
    for x in (1, 4):
        c.set(x, 0, D, "spruce_fence")
    c.set(1, 1, D, "spruce_fence"); c.set(4, 1, D, "spruce_fence")
    c.set(1, 0, Z - 2, "ninkai:oke[facing=east]"); c.set(1, 0, Z - 3, "ninkai:warataba[axis=y]"); c.set(1, 0, D + 2, "ninkai:mizu_oke[facing=east]")
    g.door(2, 0, 1); c.set(3, 0, Z, "spruce_fence"); c.set(3, 1, Z, "spruce_fence")      # 格子戸と馬栓棒。閉めてあるので馬は出ない
    c.set(3, 3, D + 3, P.furn("tsuri")[0]); c.npc(3, 0, D + 4, "uma", "south")
    # 土間と台所
    kamado(c, 6, 0, 1, "south", 2); c.set(8, 0, 1, P.furn("mizugame")[0]); c.set(9, 0, 1, P.furn("oke")[0])
    tawara(c, 1, 1, "x", n=3); c.set(1, 0, 6, "barrel[facing=east]"); c.set(1, 1, 6, P.furn("tsubo")[0]); c.set(4, 0, 1, "ninkai:usu[facing=south]")
    c.set(7, 2, 4, P.furn("tsuri")[0]); c.set(3, 2, 4, P.furn("tsuri")[0]); c.set(9, 0, 4, "ninkai:shikiishi_slab[type=bottom]"); c.set(9, 0, 5, "ninkai:shikiishi_slab[type=bottom]")
    Room(c, 10, 1, X - 1, D - 1, 1, 3, P).irori(12, 4)
    yard.kemuridashi(c, r, 7, 3, P)
    c.npc(8, 0, 4, "villager", "south"); c.npc(13, 1, 6, "villager", "west")
    # 縁側と庭
    yard.engawa(c, "south", 10, X, D + 1, P, y=0, stone=(2,))
    f.beam(0, 10, 3, d=1, type="top"); f.posts((5, 10), 0, 2, d=2, role="post"); f.beam(0, 10, 3, d=2)
    hosu(f, (6, 7, 8, 9), 2, (2, 3, 2, 3)); f.lanterns((4,), 2, d=2)
    niwatsuchi(c, W + 1, D + 1, X, Z, seed=5)
    c.set(9, 0, Z - 1, "ninkai:hasa[facing=south]"); c.set(10, 0, Z - 1, "ninkai:hasa[facing=south]"); c.set(11, 0, Z - 1, "ninkai:hasa[facing=south]"); c.set(12, 0, Z - 1, "ninkai:hasa[facing=south]")
    c.set(6, 0, D + 3, "ninkai:nougu[facing=east]"); c.set(6, 1, D + 5, "ninkai:mino_kasa[facing=east]"); c.set(6, 0, D + 5, "barrel[facing=up]") ; c.set(6, 1, D + 5, P.furn("tsubo")[0])
    yard.maki(c, "north", 2, 8, -1, P); c.set(X + 1, 0, 3, "ninkai:mizu_oke[facing=east]"); c.set(X + 1, 0, 5, "ninkai:seoi_kago[facing=east]"); c.set(14, 0, Z, P.furn("roji")[0])
    c.npc(10, 0, D + 3, "hyakushou", "south"); c.mark("seat", 12, 1, D + 1, face="south"); c.mark("asobu", 9, 0, D + 4)
    c.meta.update(lot=(0, 0, X, Z), door=7, cuts=[4], eyes=[("day niwa", (17, 2.2, 23), (6.5, 2.8, 7)), ("umaya", (3, 1.7, 4), (3, .8, 13)), ("irori", (14.2, 2.7, 1.8), (11.5, 1.2, 5)), ("night", (13, 1.8, 19), (7, 2.4, 9))])
    return c


@blueprint("mura/itaya", roles=["house"])
def itaya():
    """石を載せた板葺きの家。低い屋根、深い軒。軒下は薪と漬物樽でいっぱい"""
    c = Canvas(seed=103)
    P = pal("nouson", roof="yane_itabuki", walls="tsuchi")
    X, D = 10, 8
    base(c, 0, 0, X, D, P, (1, 1, 4, D - 1))
    c.fill(5, 0, 0, X, 0, D, P["stone"])
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["wwwwwwwwwww", "|hhhh|hhhh|", "|w  w|SSSS|", "|B  B|SSSS|", "|B  B|oooo|"])
    walls(c, X, D, P, ["wwwwwwwwwww", "|hhhh|hhhh|", "|wKKw|wRRw|", "|BBBB|BBBB|", "|BBBB|oooo|"], ["wwwwwwwww", "|hhhhhhh|", "|wwKKKww|", "|BBBBBBB|", "|ooooooo|"])
    r = gable((-1, -2, X + 1, D + 2), 4, "LLLLLL", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, X, D), 4, P["wall"])
    ishioki(c, r, -1, X + 1)
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(5, 0, 1, X - 1, 0, D - 1, P["itanoma"], axis="x"); c.fill(1, 4, 1, X - 1, 4, D - 1, P["ceiling"])
    for z in (1, D - 1):
        c.fill(5, 1, z, 5, 3, z, P.s("pillar", axis="y"))
    f.door(2, 0, 2, open=(0,)); f.beam(0, X, 3, d=1, type="top")
    yard.engawa(c, "south", 5, X, D + 1, P, y=0, stone=(2,))
    f.lanterns((1,), 2, d=2); f.beam(0, X, 3, d=2); hosu(f, (6, 7, 8, 9), 2, (1, 0, 1, 0))
    kamado(c, 1, 0, 1, "south", 2); c.set(3, 0, 1, P.furn("mizugame")[0]); c.set(4, 0, 1, P.furn("sagyoudai")[0]); c.set(1, 0, 4, "barrel[facing=east]"); c.set(1, 0, 5, "barrel[facing=up]"); c.set(1, 1, 5, P.furn("tsubo")[0]); c.set(1, 0, 6, P.furn("oke")[0])
    c.set(3, 3, 4, P.furn("tsuri")[0]); c.set(4, 0, 4, "ninkai:shikiishi_slab[type=bottom]"); c.set(4, 0, 5, "ninkai:shikiishi_slab[type=bottom]")
    Room(c, 5, 1, X - 1, D - 1, 1, 3, P).irori(7, 4)
    c.npc(3, 0, 3, "villager", "south")
    yard.maki(c, "east", 1, 6, X + 1, P); yard.maki(c, "north", 1, 5, -1, P); c.set(-1, 0, 6, "barrel[facing=up]"); c.set(-1, 0, 5, "barrel[facing=up]"); c.set(-1, 1, 5, P["stone_slab"] + "[type=bottom]"); c.set(-1, 0, 3, "ninkai:nougu[facing=west]")
    c.set(0, 0, D + 2, "ninkai:seoi_kago[facing=south]"); c.mark("seat", 8, 1, D + 1, face="south")
    yard.kemuridashi(c, r, 2, 3, P)
    c.meta.update(lot=(0, 0, X, D + 2), door=2, cuts=[4], eyes=[("day michi", (13, 2.4, 16), (5, 2.4, 7)), ("naka", (9.3, 2.7, 7.3), (3, 1, 2)), ("night", (0, 1.8, 15), (5, 2.2, 8))])
    return c


@blueprint("mura/naya", roles=["naya"])
def naya():
    """納屋。壁は二方だけ。俵の山、干し草、大八車、農具。二階は藁の置き場"""
    c = Canvas(seed=104)
    P = pal("nouson", roof="yane_furukaya")
    X, D = 11, 8
    c.fill(0, -1, 0, X, -1, D, "ninkai:michi_tsuchi"); c.frame(0, -1, 0, X, -1, D, P["stone"])
    for x in (0, 5, X):
        for z in (0, D):
            c.fill(x, 0, z, x, 3, z, P.s("pillar", axis="y"))
    Face(c, "north", 0, X, 0, P).draw(3, ["|BBBB|BBBBB|"] * 4)
    for o, at in (("east", X), ("west", 0)):
        g = Face(c, o, 0, D, at, P)
        g.draw(3, ["|BBBBBBB|"] * 4)
    for z in (0, D):
        c.fill(0, 4, z, X, 4, z, P.s("pillar", axis="x"))
    for x in (0, 5, X):
        c.fill(x, 4, 1, x, 4, D - 1, P.s("pillar", axis="z"))
    r = hip((-2, -2, X + 2, D + 2), 5, "LLSSSS").place(c, P["roof"])
    c.air(1, 0, 1, X - 1, 3, D)
    for x in (0, 5, X):
        c.fill(x, 0, D, x, 3, D, P.s("pillar", axis="y"))
    for x in range(1, 5):                                          # 中二階の藁
        for z in range(1, 5):
            c.set(x, 4, z, "spruce_slab[type=top]")
            if hash01(x, 5, z) < .8 and z < 4:
                c.set(x, 5, z, "ninkai:warataba[axis=%s]" % ("x" if hash01(x, 6, z) < .5 else "z"))
    c.set(4, 4, 4, "air")
    for y in range(0, 5):
        c.set(4, y, 4, "ladder[facing=west]"); c.set(5, y, 4, P.s("pillar", axis="y"))
    tawara(c, 10, 1, "x", n=4); tawara(c, 9, 1, "x", n=3); c.set(1, 0, 1, "ninkai:warataba[axis=y]"); c.set(2, 0, 1, "ninkai:warataba[axis=x]"); c.set(1, 1, 1, "ninkai:warataba[axis=z]")
    c.set(1, 0, 3, "ninkai:nougu[facing=east]"); c.set(1, 0, 5, "ninkai:usu[facing=east]"); c.set(6, 0, 1, "barrel[facing=south]"); c.set(6, 1, 1, "barrel[facing=up]"); c.loot(7, 0, 1, "ninkai:chests/kura", "barrel", "south")
    c.set(5, 3, 2, P.furn("tsuri")[0]); c.set(5, 3, 6, P.furn("tsuri")[0])
    f = Face(c, "south", 0, X, D, P)
    hosu(f, (1, 2, 3, 4), 3, (2, 0, 2, 0), d=0); hosu(f, (6, 7, 8, 9, 10), 3, (3, 2, 3, 1, 3), d=0)
    c.set(-1, 0, 2, "ninkai:komedawara[axis=y]"); c.set(X + 1, 0, 5, "barrel[facing=up]")
    c.npc(4, 0, 6, "hyakushou", "south")
    c.meta.update(lot=(0, 0, X, D), door=7, eyes=[("day", (12.5, 2.4, 15), (5, 2, 3)), ("night", (3, 1.7, 13), (6, 1.6, 2))])
    return c


@blueprint("mura/yorozuya", roles=["shop", "yorozu"])
def yorozuya():
    """峠のよろず屋。土間に荒物と菓子の台、軒に草鞋と笠。旅人の縁台と、隣で煮える甘酒"""
    c = Canvas(seed=105)
    P = pal("nouson", noren="ninkai:noren_yorozu", walls="tsuchi")
    X, D = 11, 8
    base(c, 0, 0, X, D, P, (1, 1, X - 1, D - 1))
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["wwwwwwwwwwww", "|hhhhhhh|hh|", "|       |Kw|", "|       |Kw|", "|       |bb|"])
    walls(c, X, D, P, ["wwwwwwwwwwww", "|hhhhh|hhhh|", "|wwwww|wRRw|", "|bbbbb|bbbb|", "|ooooo|oooo|"], ["wwwwwwwww", "|hhhhhhh|", "|wwKKKww|", "|bbbbbbb|", "|ooooooo|"])
    tri = []
    r = irimoya((-2, -2, X + 2, D + 2), 4, "LLSSSS", "x", 3, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(0, 0, X, D), 4, P["wall"])
    c.air(1, 0, 1, X - 1, 3, D - 1); c.fill(1, 4, 1, X - 1, 4, D - 1, P["ceiling"])
    f.beam(0, X, 3, d=1, type="top"); f.posts((0, 4, 8, 11), 0, 2, d=2, role="post"); f.beam(0, X, 3, d=2)
    for u in (3, 4, 5):
        f.set(u, 2, P.s("noren", facing="out"), 1)
    f.lanterns((1, 7, 9), 2, d=2); f.set(10, 2, "ninkai:hoshi_gaki", 1, facing="out"); f.set(2, 2, "ninkai:hoshi_kibi", 1, facing="out"); f.set(6, 2, "ninkai:hoshi_tougarashi", 1, facing="out")
    # 店: 奥に棚、台を挟んで店番
    for x in range(1, 8):
        for y in (0, 1):
            c.set(x, y, 1, "ninkai:yorozu_dana[facing=south]" if x % 3 else "ninkai:dougu_dana[facing=south]")
        c.set(x, 2, 1, "spruce_trapdoor[facing=south,half=bottom,open=false]") if x % 2 else None
    for x in range(1, 6):
        c.set(x, 0, 4, S("barrel", facing="south") if x % 2 else S("spruce_planks"))
        c.set(x, 1, 4, ("white_carpet", "flower_pot", "brown_carpet", "ninkai:andon[lit=true]", "red_carpet")[x - 1])
    c.npc(3, 0, 3, "shopkeeper", "south", shop="yorozu")
    c.set(1, 0, 6, "ninkai:komedawara[axis=y]"); c.set(1, 0, 7, "ninkai:oke[facing=east]"); c.set(1, 1, 6, "potted_fern")
    c.fill(8, 0, 4, 8, 3, 7, P["wall"]); c.fill(8, 0, 4, 8, 3, 4, P.s("pillar", axis="y"))      # 甘酒を煮る隅
    kamado(c, 9, 0, 1, "south", 2); c.set(10, 0, 3, P.furn("mizugame")[0]); c.set(10, 0, 5, "barrel[facing=west]"); c.set(10, 0, 6, "ninkai:komedawara[axis=x]"); c.set(9, 3, 4, P.furn("tsuri")[0])
    c.set(3, 3, 3, P.furn("tsuri")[0]); c.set(5, 3, 6, P.furn("tsuri")[0]); c.npc(9, 0, 3, "cook", "north")
    f.set(8, 2, "ninkai:oo_kanban_yorozu", 1, facing="out")
    # 表
    niwatsuchi(c, 0, D + 1, X, D + 5, seed=7)
    yard.kasa(c, 10, 0, D + 4, P); yard.endai(c, "south", 7, 8, D + 4, P)
    c.set(1, 0, D + 3, "ninkai:mizu_oke[facing=south]"); c.set(0, 0, D + 3, "barrel[facing=up]"); c.set(0, 1, D + 3, P.furn("ikebana")[0]); c.set(X, 0, D + 1, "ninkai:komedawara[axis=y]")
    c.mark("kaimono", 3, 0, 6, face="north"); c.mark("seat", 8, 1, D + 4, face="south"); c.mark("seat", 7, 1, D + 4, face="south")
    yard.maki(c, "west", 2, 6, -1, P); c.set(X + 1, 1, 4, "ninkai:mino_kasa[facing=east]"); c.set(X + 1, 0, 6, P.furn("oke")[0])
    c.meta.update(lot=(0, 0, X, D + 5), door=4, cuts=[4], eyes=[("day michi", (13.5, 2, 20), (5, 2.4, 8)), ("mise", (6.4, 1.62, 7.4), (3, 1.2, 2)), ("night", (1.5, 1.7, 18), (5.5, 2.4, 8))])
    return c


# ---------------------------------------------------------------- 水車小屋
@blueprint("mura/suisha", roles=["suisha"], clear=True)
def suisha():
    """水車小屋。山から引いた懸樋が輪を回し、中では杵が米を搗く。堰と淀み、芹の生えた水路"""
    c = Canvas(seed=106)
    P = pal("nouson")
    X, Z = 16, 13
    x0, x1, z0, z1 = 6, 13, 1, 8                                    # 小屋。西の壁に輪が掛かる
    base(c, x0, z0, x1, z1, P, (x0 + 1, z0 + 1, x1 - 1, z1 - 1))
    f = Face(c, "south", x0, x1, z1, P)
    f.draw(4, ["wwwwwwww", "|hhhhhh|", "|wK  Kw|", "|wK  Kw|", "|BB  BB|"])
    Face(c, "north", x0, x1, z0, P).draw(4, ["wwwwwwww", "|hhhhhh|", "|wwRRww|", "|BBBBBB|", "|oooooo|"])
    Face(c, "east", z0, z1, x1, P).draw(4, ["wwwwwwww", "|hhhhhh|", "|wwKKww|", "|BBBBBB|", "|oooooo|"])
    Face(c, "west", z0, z1, x0, P).draw(4, ["wwwwwwww", "|hhhhhh|", "|BBBBBB|", "|BBBBBB|", "|oooooo|"])
    tri = []
    r = irimoya((x0 - 2, z0 - 2, x1 + 2, z1 + 2), 5, "LLSSS", "z", 3, tri)
    for z in (z0, z1):
        c.fill(x0, 5, z, x1, 5, z, P.s("pillar", axis="x"))
    for x in (x0, x1):
        c.fill(x, 5, z0 + 1, x, 5, z1 - 1, P.s("pillar", axis="z"))
    r = irimoya((x0 - 2, z0 - 2, x1 + 2, z1 + 2), 6, "LLSSS", "z", 3, []).place(c, P["roof"])
    r.gable_wall(c, ring(x0, z0, x1, z1), 6, P["wall"])
    c.air(x0 + 1, 0, z0 + 1, x1 - 1, 5, z1 - 1)
    # 水路: 北から来て輪の下を抜け、南へ
    for z in range(0, Z + 1):
        for x in range(1, x0):
            if x in (2, 3, 4):
                c.set(x, -2, z, "ninkai:tamajari"); c.set(x, -1, z, "water"); c.set(x, -3, z, "stone")
                if hash01(x, 4, z) < .22 and not 3 <= z <= 8:
                    c.set(x, -1, z, "ninkai:nae[waterlogged=true]" if x != 3 else "water")
            elif x == 1:
                c.set(x, -1, z, P["stone"]); c.set(x, -2, z, P["stone"])
            else:
                c.set(x, -1, z, P["stone"]); c.set(x, -2, z, P["stone"])
    # 輪: 軸は西の壁から。水面まで届く
    c.set(5, 2, 5, "ninkai:suisha[facing=west]") ; c.set(3, 2, 5, "air")
    wz = 5
    for y in range(-1, 3):                                          # 外側の軸受けの柱
        c.set(1, y, wz, P.s("pillar", axis="y"))
    c.set(1, 2, wz, P.s("pillar", axis="y")); c.set(2, 2, wz, "ninkai:hashira[axis=x]"); c.set(3, 2, wz, "ninkai:hashira[axis=x]"); c.set(4, 2, wz, "ninkai:hashira[axis=x]")
    # 懸樋: 北の岩から輪の上へ
    for z in range(-1, 4):
        c.set(4, 5, z, "stripped_spruce_log[axis=z]" if z < 0 else "ninkai:hashira[axis=z]")
    for z in (0, 3):
        c.fill(4, -1 if z else 0, z, 4, 4, z, P.s("post", axis="y"))
    # 中: 臼と搗き杵、米袋
    c.fill(7, 2, 5, 9, 2, 5, P.s("post", axis="x"))
    c.set(10, 0, 5, "ninkai:usu[facing=west]"); c.set(10, 0, 4, "ninkai:usu[facing=west]") ; c.fill(10, 2, 5, 10, 3, 5, "ninkai:hashira[axis=y]"); c.fill(10, 2, 4, 10, 4, 4, "ninkai:hashira[axis=y]")
    c.fill(7, 5, 4, 12, 5, 4, P.s("pillar", axis="x")); c.fill(7, 5, 5, 12, 5, 5, P.s("pillar", axis="x")); c.fill(7, 4, 5, 12, 4, 5, "ninkai:hashira[axis=x]")
    c.fill(7, 0, 5, 7, 1, 5, P.s("pillar", axis="y"))
    tawara(c, 12, 2, "x", n=3); c.set(7, 0, 2, "barrel[facing=south]"); c.loot(8, 0, 2, "ninkai:chests/machiya", "barrel", "south"); c.set(7, 1, 2, P.furn("oke")[0]); c.set(12, 0, 7, P.furn("oke")[0]); c.set(7, 0, 7, "ninkai:seoi_kago[facing=east]")
    c.set(9, 4, 6, P.furn("tsuri")[0]); c.set(9, 5, 6, P.s("post", axis="x")); c.set(9, 4, 3, P.furn("tsuri")[0]); c.set(9, 5, 3, P.s("post", axis="x"))
    c.npc(9, 0, 6, "hyakushou", "north")
    f.door(3, 0, 2, open=(0,)); f.beam(0, 7, 4, d=1, type="top"); hosu(f, (0, 1, 6, 7), 3, (0, 2, 2, 0)); c.set(x0 + 2, 4, z1 + 1, P.s("pillar", axis="x")); c.set(x0 + 5, 4, z1 + 1, P.s("pillar", axis="x")); f.lanterns((2, 5), 3, d=1)
    # 庭と洗い場
    niwatsuchi(c, x0, z1 + 1, X, Z, seed=9); niwatsuchi(c, x1 + 1, 0, X, z1, seed=9); niwatsuchi(c, x0, 0, x1, 0, seed=9); niwatsuchi(c, 0, 0, 0, Z, seed=8)
    for x in range(1, 6):                                           # 水路に板橋
        c.set(x, 0, Z - 1, "spruce_slab[type=bottom]"); c.set(x, 0, Z, "spruce_slab[type=bottom]")
    c.set(5, 0, 10, "ninkai:shikiishi_slab[type=bottom]"); c.set(6, 0, 10, "ninkai:oke[facing=south]"); c.set(15, 0, 10, "ninkai:hasa[facing=west]"); c.set(15, 0, 11, "ninkai:hasa[facing=west]"); c.set(15, 0, 9, "ninkai:hasa[facing=west]")
    c.set(14, 0, 4, "ninkai:mizu_oke[facing=east]"); c.set(14, 0, 2, "barrel[facing=up]"); c.set(12, 0, Z, P.furn("roji")[0])
    c.mark("mizu", 5, 1, 10, face="west"); c.mark("asobu", 10, 0, 11)
    c.meta.update(lot=(0, 0, X, Z), door=9, cuts=[5], eyes=[("day mizu", (-2.5, 2.6, 15.5), (5, 2.2, 5)), ("naka", (11.6, 1.7, 7.4), (8, 1.4, 4)), ("night", (4, 1.8, 18), (8, 2.6, 6)), ("day wa", (-3, 1.8, 2), (5, 2.2, 5.5))])
    return c
