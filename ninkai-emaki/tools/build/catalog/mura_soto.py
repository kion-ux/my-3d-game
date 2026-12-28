"""小さな村の外まわり。勧請縄の村口・広場の御神木・庄屋屋敷・鎮守・棚田と稲田・畑・火の見・道端の小物と杉。"""
import math

from nkb import Canvas, Face, Room, S, gable, hip, irimoya, merge, pal, skirt, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint

from .homura_machiya import base, ring
from .homura_soto import kakashi
from .mura_ie import ALL, hosu, kamado, niwatsuchi, shibagaki, tawara, walls

K = "ninkai:"


def tsuchi(x, z, seed=0):
    q = vnoise(x * .3, seed, z * .3, 4) + hash01(x, 1, z + seed) * .3
    return "ninkai:michi_tsuchi" if q > .34 else "coarse_dirt" if q > .22 else "ninkai:tamajari"


def sugi(c, x, y, z, h=13, seed=0, big=False):
    """杉。まっすぐな幹に、下へ垂れる枝を段々に。big=2x2 の古木"""
    w = 1 if big else 0
    for i in range(w + 1):
        for k in range(w + 1):
            c.fill(x + i, y, z + k, x + i, y + h - 2 - (i + k) * 3, z + k, "spruce_log[axis=y]")
    if big:
        for i, k, a in ((-1, 0, "x"), (2, 1, "x"), (0, -1, "z"), (1, 2, "z")):
            if hash01(x + i, seed, z + k) < .85:
                c.set(x + i, y, z + k, f"spruce_wood[axis={a}]")
    cx, cz = x + w / 2, z + w / 2
    y0 = max(3, round(h * (.34 if big else .26)))
    R = (4.2 if big else 2.7) * (h / (19 if big else 13)) ** .5
    leaf = {}
    for j in range(y0, h + 2):
        t = (j - y0) / (h + 1 - y0)
        r = max(R * (1 - t) ** .82 * (1.0 if j % 3 == 0 else .74 if j % 3 == 1 else .56) + .45, 1.6 if j < h - 1 else 1.05 if j < h else .75 + w * .1)
        for i in range(-6, 7):
            for k in range(-6, 7):
                px, pz = x + i, z + k
                d = math.hypot(px - cx, pz - cz)
                if d <= r - .5 * hash01(px, y + j, pz + seed):
                    leaf[px, y + j, pz] = 1
                    if j % 3 == 0 and d > r - 1.3 and hash01(px, y + j, pz + seed + 5) < .55:
                        leaf[px, y + j - 1, pz] = 1
    for p in sorted(leaf):
        if not c.solid(*p):
            c.set(*p, "spruce_leaves[persistent=true]")


def noki_hokora(c, x0, x1, z, P, y=0, roof="yane_itabuki"):
    """道端の小さな覆屋。奥の壁と二本の柱、板葺きの片流れではなく切妻。(x0..x1) 幅、z=奥、前へ2マス"""
    for x in (x0, x1):
        c.fill(x, y, z, x, y + 1, z, P.s("post", axis="y")); c.fill(x, y, z + 1, x, y + 1, z + 1, P.s("post", axis="y"))
    c.fill(x0 + 1, y, z, x1 - 1, y + 1, z, P["siding"])
    c.fill(x0, y + 2, z, x1, y + 2, z, P.s("post", axis="x")); c.fill(x0, y + 2, z + 1, x1, y + 2, z + 1, P.s("post", axis="x"))
    gable((x0 - 1, z - 1, x1 + 1, z + 2), y + 3, "L", "x").place(c, roof)


# ---------------------------------------------------------------- 村口
@blueprint("mura/iriguchi", roles=["gate"])
def iriguchi():
    """村口。杉の古木二本のあいだに勧請縄を渡す。左に六地蔵の覆屋、右に道祖神と道標、番の若い衆"""
    c = Canvas(seed=201)
    P = pal("nouson")
    for x in range(-10, 11):
        for z in range(-3, 5):
            if abs(x) <= 2:
                c.set(x, -1, z, "ninkai:michi_tsuchi")
            elif hash01(x, 2, z) < .42 or abs(x) < 9:
                c.set(x, -1, z, "moss_block" if vnoise(x * .4, 3, z * .4) > .56 else "grass_block")
    # 縄を渡す丸太の門。二本の柱と貫、上に笠木
    for s in (-1, 1):
        c.set(s * 4, -1, 0, P["stone"]); c.set(s * 4, 0, 0, "ninkai:futobashira_nemaki"); c.fill(s * 4, 1, 0, s * 4, 7, 0, "ninkai:futobashira")
        c.set(s * 5, 0, 0, "ninkai:hashira[axis=y]"); c.set(s * 5, 1, 0, "ninkai:hashira[axis=y]"); c.set(s * 5, 2, 0, "ninkai:hashira[axis=x]")
        for z in (1, -1):
            c.set(s * 4, 4, z, "ninkai:hashira[axis=z]"); c.set(s * 4, 3, z, P.furn("chouchin")[0])
    for x in range(-3, 4):
        c.set(x, 6, 0, P.s("post", axis="x")); c.set(x, 5, 0, "ninkai:shimenawa_dai[facing=south]")
    c.fill(-6, 8, 0, 6, 8, 0, P.s("pillar", axis="x"))
    for x in range(-6, 7):                                          # 笠木の上に茅の小屋根
        c.set(x, 9, 0, "ninkai:yane_furukaya_mune[axis=x,pair=none]")
        for z, f in ((1, "north"), (-1, "south")):
            c.set(x, 8, z, f"ninkai:yane_furukaya_noki[facing={f},half=bottom,shape=straight]")
    for x in (-6, 6):
        c.set(x, 9, 0, "ninkai:yane_furukaya_oni[facing=%s,pair=none]" % ("west" if x < 0 else "east"))
    sugi(c, -9, 0, -2, 19, 3, True); sugi(c, 8, 0, -3, 17, 8, True)
    # 六地蔵
    c.fill(-9, -1, 2, -5, -1, 3, P["stone"])
    noki_hokora(c, -10, -4, 2, P)
    c.fill(-9, 0, 2, -5, 0, 2, P["siding"])
    for i, x in enumerate((-9, -8, -7, -6, -5)):
        c.set(x, 0, 3, "ninkai:jizou[facing=south]")
    c.set(-7, 1, 3, "air")
    # 道祖神と道標、腰掛けの丸太、水場
    c.set(5, 0, 3, "ninkai:michishirube[facing=south]"); c.set(7, -1, 3, P["stone"]); c.set(7, 0, 3, "ninkai:dousojin[facing=south]")
    c.set(6, 0, 3, "potted_fern"); c.set(8, 0, 3, "ninkai:oki_dourou[facing=south,lit=true]")
    c.set(-3, 0, 3, "ninkai:roji_andon[facing=south,lit=true]"); c.set(3, 0, 3, "ninkai:roji_andon[facing=south,lit=true]")
    c.set(6, 0, 1, K + "koshikake[facing=south]"); c.set(7, 0, 1, K + "koshikake[facing=south]"); c.mark("seat", 6, 0, 1, face="south")
    for x in range(-10, 11):
        for z in range(-3, 5):
            if abs(x) > 3 and not (x < -3 and z > 1) and c.get(x, 0, z) is None and c.get(x, -1, z) and c.get(x, -1, z).id in ("moss_block", "grass_block") and hash01(x, 7, z) < .5:
                c.set(x, 0, z, "fern" if hash01(x, 8, z) < .5 else "moss_carpet" if hash01(x, 8, z) < .7 else "short_grass")
    c.npc(3, 0, 2, "guard", "south"); c.mark("ogamu", -7, 0, 5, face="north"); c.mark("rope", -4, 5, 1); c.mark("rope", 4, 5, 1)
    c.meta.update(lot=(-10, -3, 10, 4), door=10, eyes=[("day", (-5, 1.7, 15), (0, 5, 0)), ("jizou", (-4.5, 1.6, 7), (-7, .6, 3)), ("night", (4, 1.7, 13), (-1, 3.6, 0))])
    return c


# ---------------------------------------------------------------- 広場
@blueprint("mura/hiroba", foundation="none", clear=False)
def hiroba():
    """村の辻。注連縄を巻いた大欅と、その根方の腰掛け。井戸、高札、干し場、夜に囲む焚き火"""
    W, D, m = 21, 19, 10
    c = Canvas(seed=202)
    P = pal("nouson", roof="yane_itabuki")
    for x in range(W):
        for z in range(D):
            e = min(x, W - 1 - x, z, D - 1 - z)
            q = vnoise(x * .28, 6, z * .28, 2) + hash01(x, 1, z) * .28
            c.set(x, -1, z, "grass_block" if e == 0 and q < .62 and abs(x - m) > 2 and abs(z - D // 2) > 2 else tsuchi(x, z, 4))
    # 大欅
    tx, tz = 4, 4
    for x in range(tx - 2, tx + 4):
        for z in range(tz - 2, tz + 4):
            dx, dz = max(tx - x, x - tx - 1, 0), max(tz - z, z - tz - 1, 0)
            if dx + dz <= 1 or (dx, dz) == (1, 1):
                c.set(x, 0, z, "moss_block" if hash01(x, 2, z) < .55 else "grass_block")
            elif max(dx, dz) == 2 and dx + dz < 4:
                c.set(x, 0, z, "ninkai:ishigaki_slab[type=bottom]" if hash01(x, 3, z) < .3 else "ninkai:ishigaki")
    yard.ki(c, tx, 1, tz, "keyaki", 7, 5.6, 63, big=True)
    for x, z, f in ((tx - 1, tz, "west"), (tx - 1, tz + 1, "west"), (tx + 2, tz, "east"), (tx + 2, tz + 1, "east"), (tx, tz - 1, "north"), (tx + 1, tz - 1, "north"), (tx, tz + 2, "south"), (tx + 1, tz + 2, "south")):
        if not c.solid(x, 3, z):
            c.set(x, 3, z, f"ninkai:shimenawa[facing={f}]")
    c.set(tx + 3, 0, tz, "ninkai:shikiishi_slab[type=bottom]"); c.set(tx + 3, 0, tz + 1, "ninkai:shikiishi_slab[type=bottom]")
    for x in (3, 4, 5, 6):
        c.set(x, 0, 8, K + "koshikake[facing=south]")
    c.mark("seat", 4, 0, 8, face="south"); c.mark("seat", 6, 0, 8, face="south"); c.mark("ogamu", 5, 0, 9, face="north")
    # 井戸
    c.fill(14, -1, 2, 18, -1, 6, P["stone"]); yard.ido(c, 15, 0, 3, P)
    c.set(14, 0, 5, "ninkai:oke[facing=west]"); c.set(18, 0, 6, "ninkai:mizu_oke[facing=south]"); c.set(18, 0, 3, "ninkai:mizugame[facing=east]"); c.mark("mizu", 16, 0, 7, face="north")
    # 高札
    yard.kousatsu(c, 2, 0, 13, P)
    # 焚き火の輪。丸太の腰掛け
    fx, fz = 16, 13
    for x in range(fx - 1, fx + 2):
        for z in range(fz - 1, fz + 2):
            c.set(x, -1, z, "ninkai:tamajari")
    c.set(fx, 0, fz, "ninkai:takibi[lit=true]"); c.set(fx, -1, fz, P["stone"])
    for x, z, a in ((fx - 3, fz, "east"), (fx - 3, fz + 1, "east"), (fx - 3, fz - 1, "east"), (fx, fz + 3, "north"), (fx + 1, fz + 3, "north"), (fx + 3, fz - 1, "west"), (fx + 3, fz, "west")):
        c.set(x, 0, z, K + f"koshikake[facing={a}]")
    c.mark("seat", fx - 3, 0, fz, face="east"); c.mark("seat", fx, 0, fz + 3, face="north"); c.mark("seat", fx + 3, 0, fz - 1, face="west")
    # 干し場
    for x in (12, 13, 14, 15):
        c.set(x, 0, 9, "ninkai:hasa[facing=south]")
    c.set(17, 0, 9, "ninkai:ume_zaru[facing=south]"); c.set(18, 0, 9, "ninkai:ume_zaru[facing=east]"); c.set(18, 0, 10, "ninkai:seoi_kago[facing=west]")
    for x, z in ((8, 2), (12, 16), (1, 11), (19, 8)):
        c.set(x, 0, z, P.furn("roji")[0])
    for x, z in ((8, 7), (12, 12)):
        for i, k in enumerate(P.furn("kagaribi")):
            c.set(x, i, z, k)
    c.mark("asobu", m, 0, 11); c.mark("asobu", 8, 0, 14)
    c.npc(7, 0, 12, "villager", "north"); c.npc(12, 0, 7, "villager", "east"); c.npc(m, 0, 13, "okami", "south")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=m, eyes=[("day", (18, 3.4, 24), (7, 3, 6)), ("night", (9, 1.7, 21), (15, 1, 11)), ("day ue", (22, 14, 25), (9, 0, 8))])
    return c


# ---------------------------------------------------------------- 庄屋屋敷
@blueprint("mura/shouya", roles=["satoosa"], clear=True)
def shouya():
    """庄屋屋敷。長屋門をくぐると松の前庭、茅の大屋根に瓦の庇を回した母屋、なまこ壁の蔵、裏に竹むら"""
    W, D = 29, 27
    c = Canvas(seed=203)
    P = pal("nouson", walls="tsuchi", stone="uchikomi")
    KU = pal("nouson", walls="shiro", stone="uchikomi", roof="yane_sumi")
    # --- 母屋: x 5..21, z 3..12
    a0, a1, d0, d1 = 5, 21, 3, 12
    base(c, a0, d0, a1, d1, P, (a0 + 1, d0 + 1, a0 + 5, d1 - 1))
    c.fill(a0 + 6, 0, d0, a1, 0, d1, P["stone"])
    f = Face(c, "south", a0, a1, d1, P)
    f.draw(5, ["w" * 17, "|hhhhh|hhhh|hhhh|", "|w   w|RRRR|RRRR|", "|K   K|SSSS|SSSS|", "|b   b|SSSS|SSSS|", "|b   b|oooo|oooo|"])
    Face(c, "north", a0, a1, d0, P).draw(5, ["w" * 17, "|hhhh|hhhh|hhhhh|", "|wwww|wwww|wwwww|", "|wRRw|wKKw|wwwww|", "|bbbb|bbbb|bbbbb|", "|oooo|oooo|ooooo|"])
    for o, at, mid in (("east", a1, "|KKK|wwww|"), ("west", a0, "|wKKw|wRR|"[::1])):
        Face(c, o, d0, d1, at, P).draw(5, ["w" * 10, "|hhh|hhhh|" if o == "east" else "|hhhh|hhh|", "|www|wwww|" if o == "east" else "|wwww|www|", mid, "|bbb|bbbb|" if o == "east" else "|bbbb|bbb|", "|ooo|oooo|" if o == "east" else "|oooo|ooo|"])
    skirt((a0 - 2, d0 - 2, a1 + 2, d1 + 2), 5, 3, "LL", ALL).place(c, KU["roof"])            # 瓦の庇
    for x in range(a0, a1 + 1):
        for z in range(d0, d1 + 1):
            if x in (a0, a1) or z in (d0, d1):
                c.set(x, 6, z, P["wall"] if not (x in (a0, a1) and z in (d0, d1)) else P.s("pillar", axis="y"))
    tri = []
    r = irimoya((a0 - 2, d0 - 2, a1 + 2, d1 + 2), 7, "LSSSSSS", "x", 3, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(a0, d0, a1, d1), 7, P["wall"])
    c.air(a0 + 1, 0, d0 + 1, a1 - 1, 5, d1 - 1)
    c.fill(a0 + 1, 6, d0 + 1, a1 - 1, 6, d1 - 1, P["ceiling"])
    # 間取り: 土間(吹き抜けの梁)・囲炉裏の間・座敷(庄屋)・奥の寝間
    i0 = a0 + 6
    c.fill(i0, 0, d0 + 1, a1 - 1, 0, d1 - 1, P["itanoma"], axis="x"); c.fill(i0 + 5, 0, d0 + 5, a1 - 1, 0, d1 - 1, P["tatami"], facing="south", part="single")
    for x in (i0, i0 + 5):
        for z in (d0 + 4, d1 - 1) if x == i0 else (d0 + 4,):
            c.fill(x, 1, z, x, 5, z, P.s("pillar", axis="y"))
    c.fill(i0, 4, d0 + 1, i0, 4, d1 - 1, P.s("pillar", axis="z"), only="empty"); c.fill(a0 + 1, 4, d0 + 4, a1 - 1, 4, d0 + 4, P.s("pillar", axis="x"), only="empty")
    c.fill(i0, 5, d0 + 1, i0, 5, d1 - 1, P["wall"], only="empty"); c.fill(i0 + 1, 5, d0 + 4, a1 - 1, 5, d0 + 4, P["wall"], only="empty")
    fs = Face(c, "south", i0 + 1, a1 - 1, d0 + 4, P)                                       # 奥の寝間との襖。一枚は開けてある
    fs.draw(3, ["hhhh|hhhh", "FFFF|FFFF", "FFFF|FFFF"]); fs.rect(2, 1, 2, 2, "air")
    for z in range(d0 + 5, d1):
        if z != d1 - 2:
            c.set(i0 + 5, 3, z, P.s("post", axis="z"))
    c.fill(a0 + 1, 0, d0 + 6, a0 + 1, 0, d0 + 6, "barrel[facing=east]")
    kamado(c, a0 + 1, 0, d0 + 1, "south", 3); c.set(a0 + 4, 0, d0 + 1, "ninkai:mizugame[facing=south]"); c.set(a0 + 5, 0, d0 + 1, "ninkai:oke[facing=south]")
    tawara(c, a0 + 1, d0 + 4, "x", n=3); c.set(a0 + 1, 0, d1 - 1, "ninkai:usu[facing=east]")
    for z in (d0 + 5, d0 + 6, d0 + 7):
        c.set(i0 - 1, 0, z, "ninkai:shikiishi_slab[type=bottom]")
    Room(c, i0 + 1, d0 + 5, i0 + 4, d1 - 1, 1, 3, P).irori(i0 + 2, d0 + 6)
    zk = Room(c, i0 + 6, d0 + 5, a1 - 1, d1 - 1, 1, 3, P)
    zk.put(a1 - 1, d0 + 5, ["tansu", "ikebana"], facing="west"); zk.put(a1 - 1, d0 + 6, "hondana", facing="west"); c.set(a1 - 1, 1, d0 + 7, P.furn("tansu")[0], facing="west"); c.set(a1 - 1, 2, d0 + 7, P.furn("rousoku")[0])
    c.set(i0 + 7, 1, d0 + 7, P.furn("zabuton")[0]); c.set(i0 + 6, 1, d0 + 6, "ninkai:andon[lit=true]")
    c.set(a0 + 3, 4, d0 + 3, P.furn("tsuri")[0]); c.set(a0 + 3, 5, d0 + 3, P.s("post", axis="x")); c.set(a0 + 3, 3, d0 + 6, P.furn("tsuri")[0]); c.set(a0 + 3, 4, d0 + 6, P.s("post", axis="x")); c.set(a0 + 3, 5, d0 + 6, P.s("post", axis="x"))
    ne = Room(c, i0 + 1, d0 + 1, a1 - 1, d0 + 3, 1, 3, P); ne.put(a1 - 1, d0 + 1, ["tansu", "tsubo"], facing="west")
    c.set(i0 + 1, 1, d0 + 1, P.furn("tansu")[0], facing="south"); c.set(i0 + 1, 2, d0 + 1, P.furn("rousoku")[0]); c.loot(i0 + 2, 1, d0 + 1, "ninkai:chests/machiya", "barrel", "south")
    c.fill(i0 + 4, 1, d0 + 1, i0 + 5, 1, d0 + 2, "white_carpet"); c.set(i0 + 3, 3, d0 + 2, P.furn("tsuri")[0]); c.fill(i0 + 1, 4, d0 + 2, a1 - 1, 4, d0 + 2, P.s("post", axis="x"), only="empty")
    f.door(2, 0, 3, open=(1,))
    yard.engawa(c, "south", i0, a1, d1 + 1, P, y=0, stone=(4,))
    f.posts((0, 6, 11, 16), 0, 3, d=2, role="post"); f.beam(0, 16, 4, d=2); f.lanterns((1, 5, 8, 13), 3, d=2); f.beam(7, 10, 4, d=1); hosu(f, (7, 8, 9, 10), 3, (1, 1, 0, 1))
    c.npc(i0 + 7, 1, d0 + 8, "satoosa", "south"); c.npc(a0 + 3, 0, d0 + 3, "cook", "north"); c.npc(a0 + 4, 0, d1 + 3, "okami", "south")
    # --- 蔵: x 23..28, z 2..8 なまこの腰に白壁
    k0, k1, q0, q1 = 23, 28, 3, 9
    base(c, k0, q0, k1, q1, KU); c.fill(k0 + 1, 0, q0 + 1, k1 - 1, 0, q1 - 1, KU["itanoma"], axis="x"); c.frame(k0, 0, q0, k1, 0, q1, KU["stone"])
    for x in range(k0, k1 + 1):
        for z in range(q0, q1 + 1):
            if x in (k0, k1) or z in (q0, q1):
                for y in (1, 2):
                    c.set(x, y, z, "ninkai:namako_kabe")
                for y in (3, 4, 5):
                    c.set(x, y, z, "ninkai:shikkui")
    for z in (q0, q1):
        c.fill(k0, 6, z, k1, 6, z, "ninkai:shikkui")
    for x in (k0, k1):
        c.fill(x, 6, q0, x, 6, q1, "ninkai:shikkui")
    g = Face(c, "south", k0, k1, q1, KU)
    g.rect(2, 1, 3, 2, "air"); c.set(k0 + 2, 0, q1, KU["stone"]); g.door(2, 1, 2, role="amado", open=(0,)); c.set(k0 + 2, 0, q1 + 1, "ninkai:shikiishi_stairs[facing=north,half=bottom,shape=straight]"); c.set(k0 + 3, 0, q1 + 1, "ninkai:shikiishi_stairs[facing=north,half=bottom,shape=straight]")
    g.set(2, 5, "ninkai:mushiko_mado", facing="out"); g.set(3, 5, "ninkai:mushiko_mado", facing="out")
    kr = gable((k0 - 1, q0 - 1, k1 + 1, q1 + 1), 7, "SSSS", "z").place(c, KU["roof"]); kr.gable_wall(c, ring(k0, q0, k1, q1), 7, "ninkai:shikkui")
    c.air(k0 + 1, 1, q0 + 1, k1 - 1, 5, q1 - 1); c.fill(k0 + 1, 6, q0 + 1, k1 - 1, 6, q1 - 1, KU["ceiling"])
    tawara(c, k1 - 1, q0 + 1, "x", y=1, n=4); tawara(c, k0 + 1, q0 + 1, "x", y=1, n=3); c.loot(k0 + 2, 1, q0 + 1, "ninkai:chests/kura", "barrel", "south"); c.set(k0 + 2, 2, q0 + 1, "barrel[facing=south]"); c.set(k0 + 3, 1, q0 + 1, "barrel[facing=south]")
    c.set(k0 + 1, 1, q1 - 1, "barrel[facing=east]"); c.set(k0 + 2, 5, q0 + 3, KU.furn("tsuri")[0])
    # --- 長屋門: z 21..25, x 0..28。真ん中に通り(幅5)
    t0, t1, m = 21, 25, 13
    N = pal("nouson", walls="tsuchi", stone="uchikomi", roof="yane_kogecha")
    for a, b in ((0, m - 3), (m + 3, W - 1)):
        base(c, a, t0, b, t1, N)
        c.fill(a + 1, -1, t0 + 1, b - 1, -1, t1 - 1, N["doma"])
        n = b - a + 1
        row = lambda ch: "|" + ch * (n - 2) + "|"
        s = Face(c, "south", a, b, t1, N)
        s.draw(4, ["w" * n, row("h"), "|w" + "K" * 3 + "w" * (n - 10) + "K" * 3 + "w|" if n >= 11 else row("w"), row("B"), row("o")])
        Face(c, "north", a, b, t0, N).draw(4, ["w" * n, row("h"), row("w"), row("B"), row("o")])
        Face(c, "east", t0, t1, b, N).draw(4, ["wwwww", "|hhh|", "|www|", "|BBB|", "|ooo|"]); Face(c, "west", t0, t1, a, N).draw(4, ["wwwww", "|hhh|", "|www|", "|BBB|", "|ooo|"])
    for x in (m - 3, m + 3):
        for z in (t0, 23, t1):
            c.fill(x, 0, z, x, 4, z, "ninkai:futobashira"); c.set(x, 0, z, "ninkai:futobashira_nemaki")
    for z in (t0, 23, t1):
        c.fill(m - 2, 4, z, m + 2, 4, z, N.s("pillar", axis="x"))
    gr = gable((-1, t0 - 2, W, t1 + 2), 5, "LLSS"[:4], "x").place(c, N["roof"]); gr.gable_wall(c, [(x, z) for x in (0, W - 1) for z in range(t0, t1 + 1)], 5, N["wall"])
    c.fill(0, 5, t0, W - 1, 5, t0, N["wall"], only="empty"); c.fill(0, 5, t1, W - 1, 5, t1, N["wall"], only="empty")
    c.fill(1, 5, t0 + 1, W - 2, 5, t1 - 1, N["ceiling"], only="empty")
    c.air(1, 0, t0 + 1, m - 4, 4, t1 - 1); c.air(m + 4, 0, t0 + 1, W - 2, 4, t1 - 1)
    for s_ in (-1, 1):                                                                       # 内へ開いた大扉
        for z in (22, 21):
            for y in range(0, 4):
                c.set(m + s_ * 2, y, z, "ninkai:monpi", facing="west" if s_ > 0 else "east")
    c.set(m, 3, t1, "ninkai:oochouchin"); 
    Face(c, "north", 0, m - 3, t0, N).door(4, 0, 2, open=(1,)); Face(c, "north", m + 3, W - 1, t0, N).door(4, 0, 2, open=(0,))
    # 左の部屋=若い衆の寝所、右=農具と馬の飼葉
    c.fill(1, -1, 22, 4, -1, 24, N["itanoma"], axis="x"); c.fill(1, 0, 22, 2, 0, 23, "white_carpet"); c.set(1, 0, 24, N.furn("tansu")[0], facing="north"); c.set(1, 1, 24, N.furn("rousoku")[0]); c.set(9, 0, 24, "barrel[facing=north]"); c.set(9, 0, 22, "ninkai:oke[facing=west]")
    c.set(5, 3, 23, N.furn("tsuri")[0]); c.fill(1, 4, 23, 9, 4, 23, N.s("pillar", axis="x")); c.fill(17, 4, 23, 27, 4, 23, N.s("pillar", axis="x")); c.set(22, 3, 23, N.furn("tsuri")[0])
    c.set(27, 0, 22, "ninkai:warataba[axis=y]"); c.set(27, 1, 22, "ninkai:warataba[axis=x]"); c.set(27, 0, 23, "ninkai:warataba[axis=z]"); c.set(17, 0, 24, "ninkai:nougu[facing=north]"); c.set(18, 0, 24, "ninkai:nougu[facing=north]"); c.set(25, 0, 24, "ninkai:usu[facing=north]"); c.set(24, 0, 24, "barrel[facing=north]")
    c.npc(m - 2, 0, 27, "guard", "south")
    for x in (m - 4, m + 4):
        c.set(x, 0, t1 + 1, N.furn("roji")[0])
    # --- 塀と前庭
    H = pal("nouson", walls="tsuchi", stone="nozura", roof="yane_kogecha")
    yard.hei(c, "west", 1, t0 - 1, 0, H, h=3, kind="ita"); yard.hei(c, "east", 11, t0 - 1, W - 1, H, h=3, kind="ita"); yard.hei(c, "north", 0, W - 1, 0, H, h=3, kind="ita")
    c.fill(W - 1, -1, 1, W - 1, -1, 2, H["stone"]); c.fill(W - 1, 0, 1, W - 1, 1, 2, "ninkai:shitamiita"); c.fill(W - 1, 0, 10, W - 1, 1, 10, "ninkai:shitamiita"); c.set(W - 1, -1, 10, H["stone"])
    for z in range(d1 + 3, t0):                                                              # 門から玄関への敷石
        x = m - round((t0 - z) * 5 / (t0 - d1 - 3))
        for dx in (0, 1):
            c.set(x + dx - 1, -1, z, "ninkai:shikiishi" if hash01(x + dx, 3, z) < .6 else "ninkai:ishidatami")
    for z in range(t0, t1 + 3):
        for x in range(m - 2, m + 3):
            c.set(x, -1, z, "ninkai:ishidatami" if abs(x - m) < 2 else "ninkai:shikiishi")
    niwatsuchi(c, 1, 1, W - 2, t0 - 1, seed=11)
    # 池と松
    for x in range(17, 27):
        for z in range(14, 20):
            e = ((x - 22) / 3.4) ** 2 + ((z - 16.8) / 2.0) ** 2 + (hash01(x, 5, z) - .5) * .2
            if e < 1:
                c.set(x, -2, z, "ninkai:tamajari"); c.set(x, -1, z, "water")
                if .35 < e < .75 and hash01(x, 6, z) < .3:
                    c.set(x, 0, z, "lily_pad")
            elif e < 1.9:
                c.set(x, -1, z, "ninkai:ishigaki" if hash01(x, 7, z) < .5 else "moss_block")
                if hash01(x, 8, z) < .22:
                    c.set(x, 0, z, "ninkai:ishigaki_slab[type=bottom]" if hash01(x, 9, z) < .5 else "fern")
    yard.matsu(c, 26, 0, 14, 6, 4, lean=(-1, 0)); yard.matsu(c, 17, 0, 19, 4, 7, lean=(1, 0)); yard.tourou(c, 18, 0, 15, P)
    c.set(25, 0, 19, "azalea_leaves[persistent=true]"); c.set(26, 0, 19, "flowering_azalea_leaves[persistent=true]"); c.set(16, 0, 15, "azalea_leaves[persistent=true]")
    # 井戸と干し物、薪
    yard.ido(c, 1, 0, 15, pal("nouson", roof="yane_itabuki")); c.set(4, 0, 16, "ninkai:mizu_oke[facing=east]"); c.mark("mizu", 4, 0, 17, face="west")
    c.set(1, 0, 8, "ninkai:komedawara[axis=y]"); yard.maki(c, "west", 4, 9, a0 - 1, P)
    for x in (4, 5, 6):
        c.set(x, 0, 19, "ninkai:ume_zaru[facing=south]") if x != 5 else c.set(x, 0, 19, "ninkai:seoi_kago[facing=south]")
    yard.kemuridashi(c, r, a0 + 3, d0 + 4, P)
    c.mark("seat", i0 + 7, 1, d1 + 1, face="south"); c.mark("asobu", 10, 0, 18)
    c.meta.update(lot=(0, 0, W - 1, 27), door=m, cuts=[5], sealed=[(1, 5, t0, W - 2, 9, t1), (a0 + 1, 7, d0 + 1, a1 - 1, 14, d1 - 1), (k0 + 1, 7, q0 + 1, k1 - 1, 12, q1 - 1)],
                  eyes=[("day mon", (8, 2, 37), (14, 4, 23)), ("day niwa", (24.5, 3.2, 20.4), (9, 4.2, 8)), ("night niwa", (14, 1.7, 20), (12, 4, 8)), ("zashiki", (12, 2.7, 11.2), (19, 1.6, 8)), ("doma", (9.5, 1.7, 11), (6, 1.4, 4)), ("day ue", (36, 20, 40), (13, 2, 13))])
    return c


# ---------------------------------------------------------------- 鎮守
@blueprint("mura/chinju", roles=["yashiro"], clear=True)
def chinju():
    """村の鎮守。白木の鳥居から苔の石段を上り、杉木立の中に古茅の小さな社。狛犬、絵馬、鈴、神楽の太鼓"""
    c = Canvas(seed=204)
    P = pal("nouson", stone="nozura")
    W, D, m = 17, 25, 8
    F = 3                                                            # 社の壇の高さ
    top = lambda x, z: max(0, min(F, round(F - max(0, z - 9.5) * .52 + 1.1 * (vnoise(x * .3, 4, z * .3, 6) - .5) - max(0, abs(x - m) - 6) * .9)))
    for x in range(W):                                               # 森の盛り土
        for z in range(D):
            h = top(x, z)
            for y in range(-1, h):
                c.set(x, y, z, "dirt" if y < h - 1 else ("moss_block" if vnoise(x * .35, 7, z * .35) > .5 else "podzol" if hash01(x, 1, z) < .3 else "grass_block"))
    # 参道と石段
    for z in range(D - 1, 9, -1):
        y = max(0, min(F, F - (z - 10) // 2)) if z < 16 else 0
        for x in (m - 1, m, m + 1):
            for k in range(-1, F + 5):
                c.set(x, k, z, "dirt" if k < y - 1 else "air" if k >= y else None)
            if z < 16 and (z - 10) % 2 == 0 and y > 0:
                c.set(x, y - 1, z, "ninkai:ishidatami_koke")
            elif z < 16 and y > 0:
                c.set(x, y - 1, z, "ninkai:ishidatami_koke")
                c.set(x, y - 1, z + 1, "ninkai:ishidatami_koke_stairs[facing=north,half=bottom,shape=straight]") if y - 1 >= 0 else None
            if y == 0:
                c.set(x, -1, z, "ninkai:ishidatami_koke" if hash01(x, 3, z) < .6 else "ninkai:ishidatami")
    for k in range(F):                                               # 段を置き直す: 奥から一段ずつ下りる
        z = 10 + k * 2
        for x in (m - 1, m, m + 1):
            for zz in (z, z + 1):
                for y in range(F - 1 - k, F + 5):
                    c.set(x, y, zz, "air")
                c.set(x, F - 2 - k, zz, "ninkai:ishidatami_koke") if F - 2 - k >= -1 else None
            c.set(x, F - 1 - k, z, "ninkai:ishidatami_koke_stairs[facing=north,half=bottom,shape=straight]")
        for x in (m - 2, m + 2):
            for zz in (z, z + 1):
                c.fill(x, -1, zz, x, F - 1 - k, zz, P["stone"])
                for y in range(F - k, F + 4):
                    c.set(x, y, zz, "air")
    # 鳥居(白木)
    z = D - 3
    for s in (-1, 1):
        c.set(m + s * 3, -1, z, P["stone"]); c.set(m + s * 3, 0, z, "ninkai:futobashira_nemaki"); c.fill(m + s * 3, 1, z, m + s * 3, 5, z, "ninkai:futobashira")
    for x in range(m - 2, m + 3):
        c.set(x, 4, z, "ninkai:hashira[axis=x]"); c.set(x, 3, z, "ninkai:shimenawa_dai[facing=south]")
        c.set(x, 5, z, "air")
    c.set(m - 4, 4, z, "ninkai:hashira[axis=x]"); c.set(m + 4, 4, z, "ninkai:hashira[axis=x]"); c.set(m, 5, z, "ninkai:hashira[axis=y]")
    c.fill(m - 5, 6, z, m + 5, 6, z, P.s("pillar", axis="x"))
    for x in range(m - 5, m + 6):
        c.set(x, 7, z, "ninkai:yane_furukaya_mune[axis=x,pair=none]")
    # 壇
    yard.ishigaki(c, 2, 1, 14, 9, -1, F - 1, P, sides=("south", "east", "west", "north"), core="dirt", top="ninkai:tamajari")
    for x in range(2, 15):
        for zz in range(1, 10):
            if x in (2, 14) or zz in (1, 9):
                c.set(x, F - 1, zz, "ninkai:shikiishi")
                if not (zz == 9 and abs(x - m) <= 1):
                    c.set(x, F, zz, P["stone_wall"] if (x + zz) % 3 == 0 or (x in (2, 14) and zz in (1, 9)) else "ninkai:rankan")
    for zz in range(6, 10):
        for x in (m - 1, m, m + 1):
            c.set(x, F - 1, zz, "ninkai:ishidatami_koke")
    for s, i in ((-1, "un"), (1, "a")):
        c.set(m + s * 3, F, 8, "ninkai:daiza[facing=south]"); c.set(m + s * 3, F + 1, 8, f"ninkai:komainu_{i}[facing=south]")
    # 社
    a0, a1, b0, b1, h = m - 2, m + 2, 2, 5, F + 1
    c.fill(a0, F, b0, a1, F, b1, P["stone"])
    for o, p0, p1, at in (("south", a0, a1, b1), ("north", a0, a1, b0), ("east", b0, b1, a1), ("west", b0, b1, a0)):
        g = Face(c, o, p0, p1, at, P)
        g.draw(h + 3, ["=" * g.n, "|" + "h" * (g.n - 2) + "|", "|" + "B" * (g.n - 2) + "|", "|" + "B" * (g.n - 2) + "|"])
    f = Face(c, "south", a0, a1, b1, P)
    for u in (1, 2, 3):
        for y in (h, h + 1):
            f.set(u, y, "ninkai:koushi_mado[facing=south]")
    for x in (a0 - 1, a1 + 1):
        for zz in range(b0, b1 + 1):
            c.set(x, F, zz, P["engawa"], type="top", axis="x")
    for x in range(a0 - 1, a1 + 2):
        c.set(x, F, b1 + 1, P["engawa"], type="top", axis="z")
    for x in (m - 1, m, m + 1):
        c.set(x, F, b1 + 2, "ninkai:shikiishi_slab[type=bottom]")
    for x in (m - 2, m + 2):
        c.fill(x, F, b1 + 2, x, h + 2, b1 + 2, P.s("pillar", axis="y"))
    c.fill(m - 2, h + 3, b1 + 2, m + 2, h + 3, b1 + 2, P.s("pillar", axis="x"))
    main = gable((a0 - 2, b0 - 2, a1 + 2, b1 + 2), h + 3, "LSSS", "x"); kou = gable((m - 3, b1, m + 3, b1 + 4), h + 3, "LSS", "z")
    r = merge(main, kou).place(c, "yane_furukaya")
    for x in (m - 1, m + 1):                                         # 向拝の棟が母屋の斜面に当たる所
        c.set(x, 9, 5, "ninkai:yane_furukaya[facing=north,shape=straight]")
    r.gable_wall(c, ring(a0, b0, a1, b1) + [(x, b1 + 2) for x in range(m - 1, m + 2)], h + 4, P["siding"])
    c.set(m, F, b1 + 2, "ninkai:saisenbako[facing=south]"); c.set(m, h + 2, b1 + 2, "ninkai:suzuo[facing=south,part=1]"); c.set(m, h + 1, b1 + 2, "ninkai:suzuo[facing=south,part=0]")
    for x in (m - 1, m + 1):
        c.set(x, h + 2, b1 + 2, "ninkai:shimenawa[facing=south]")
    c.set(m - 2, h + 2, b1 + 3, P.furn("chouchin")[0]); c.set(m + 2, h + 2, b1 + 3, P.furn("chouchin")[0]); c.set(m - 2, h + 3, b1 + 3, P.s("pillar", axis="z")); c.set(m + 2, h + 3, b1 + 3, P.s("pillar", axis="z"))
    c.set(12, F, 4, "ninkai:taiko[facing=west]"); c.set(12, F, 6, "ninkai:emakake[facing=west]"); c.set(12, F, 7, "ninkai:emakake[facing=west]")
    c.set(4, F, 4, "ninkai:komedawara[axis=y]"); c.set(4, F, 5, "ninkai:komedawara[axis=y]"); c.set(4, F, 7, "ninkai:mizugame[facing=east]")
    # 杉木立と灯籠、石仏
    for x, zz, hh, sd, big in ((1, 14, 17, 2, True), (14, 13, 18, 5, True), (2, 20, 13, 7, False), (15, 19, 14, 9, False), (0, 6, 14, 12, False), (16, 6, 13, 15, False)):
        sugi(c, x, top(x, zz), zz, hh, sd, big)
    for x in (m - 1 - 3, m + 1 + 3):
        for zz in (17,):
            for y in range(0, 4):
                if c.get(x, y, zz) and c.get(x, y, zz).id != "air":
                    c.set(x, y, zz, "air")
            c.set(x, -1, zz, P["stone"]); yard.tourou(c, x, 0, zz, P)
    for x in range(W):
        for zz in range(D):
            y = top(x, zz)
            if c.get(x, y, zz) is None and c.get(x, y - 1, zz) and c.get(x, y - 1, zz).id in ("moss_block", "grass_block", "podzol") and hash01(x, 6, zz) < .46:
                k = hash01(x, 7, zz); c.set(x, y, zz, "fern" if k < .5 else "moss_carpet" if k < .8 else "fern" if k < .85 else "short_grass")
    c.set(m + 3, 0, D - 2, "ninkai:roji_andon[facing=south,lit=true]"); c.set(m - 3, 0, D - 2, "ninkai:roji_andon[facing=south,lit=true]")
    c.npc(m - 1, 0, 18, "villager", "north"); c.mark("ogamu", m, F, 8, face="north"); c.mark("ogamu", m, 0, 20, face="north")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=m, sealed=[(a0 + 1, F + 1, b0 + 1, a1 - 1, h + 7, b1 - 1)], eyes=[("day", (8.5, 1.8, 31), (8.5, 3.6, 10)), ("day yashiro", (11, 5.2, 12.5), (7.8, 5.6, 4)), ("night", (8.5, 1.7, 21), (8.5, 4.2, 6)), ("day ue", (24, 18, 34), (8, 3, 9))])
    return c


# ---------------------------------------------------------------- 田
def kawazu(c, x, z):
    """石積みの畦の縁。ところどころ草"""
    c.set(x, 0, z, "short_grass") if hash01(x, 12, z) < .22 else None


@blueprint("mura/tanada", clear=True)
def tanada():
    """棚田。石積みで奥へ三段に上がる曲がった畦、水の張られた田に植えたばかりの苗。上の田から樋で水が落ちる。脇に石の段々"""
    c = Canvas(seed=205)
    P = pal("nouson")
    W, D = 25, 21
    lim = lambda x: (13.6 + 1.7 * math.sin(x * .30 + .6), 7.2 + 1.4 * math.sin(x * .37 + 2.2))
    lv = lambda x, z: (0 if z > lim(x)[0] else 1 if z > lim(x)[1] else 2) * 2
    wall = lambda x, y, z: "ninkai:ishigaki" if hash01(x, y + 3, z) < .82 else "mossy_cobblestone"
    for x in range(W):
        for z in range(D):
            y = lv(x, z) - 1
            near = [lv(x + a, z + b) - 1 if 0 <= x + a < W and 0 <= z + b < D else -9 for a in (-1, 0, 1) for b in (-1, 0, 1)]
            lip = min(near) < y or x in (0, W - 1) or z in (0, D - 1)
            for k in range(-2, y):
                c.set(x, k, z, wall(x, k, z) if lip and k >= -1 else "dirt")
            if lip:
                q = hash01(x, 2, z)
                c.set(x, y, z, "grass_block" if q < .62 else wall(x, y, z) if q < .84 else "ninkai:michi_tsuchi")
                if y == -1:
                    c.set(x, y, z, "ninkai:michi_tsuchi" if q < .7 else "grass_block")
                elif hash01(x, 12, z) < .16:
                    c.set(x, y + 1, z, "short_grass" if hash01(x, 13, z) < .7 else "azure_bluet")
            else:
                c.set(x, y - 1, z, "ninkai:michi_tsuchi" if y == -1 else "mud"); c.set(x, y, z, "water")
                if x % 2 == 0 and hash01(x, 4, z) < .94:
                    c.set(x, y, z, "ninkai:nae[waterlogged=true]")
    for z in range(1, D - 1):                                        # 畦道で分ける
        x = 14 if z > lim(14)[0] else 8 if z > lim(8)[1] else 15
        y = lv(x, z) - 1
        c.set(x, y, z, "ninkai:michi_tsuchi"); c.set(x, y - 1, z, "dirt"); c.set(x, y + 1, z, None)
    for k, i in ((0, 0), (1, 1)):                                    # 左の端の石段。畦から畦へ上がる
        z = max(zz for zz in range(D) if lv(2, zz) == 2 * k + 2)
        for x in (1, 2):
            for j in (0, 1):
                zz = z + 2 - j
                c.set(x, 2 * k + j, zz, "ninkai:shikiishi_stairs[facing=north,half=bottom,shape=straight]")
                for y in range(-1, 2 * k + j):
                    c.set(x, y, zz, "ninkai:ishigaki")
                c.set(x, 2 * k + j + 1, zz, None)
            for zz in (z + 3, z, z - 1):
                yy = lv(x, zz) - 1
                c.set(x, yy, zz, "ninkai:michi_tsuchi"); c.set(x, yy + 1, zz, None)
    for x, k in ((19, 1), (6, 0)):                                   # 樋: 上の田の縁を切り、竹の筒を下の田へ
        z = max(zz for zz in range(D) if lv(x, zz) == 2 * k + 2)
        c.set(x, 2 * k + 1, z, "ninkai:hashira[axis=z]"); c.set(x, 2 * k + 1, z + 1, "ninkai:hashira[axis=z]"); c.set(x, 2 * k + 2, z, None)
    kakashi(c, 14, 0, 17)
    c.set(0, 0, D - 1, "ninkai:oki_dourou[facing=south,lit=true]"); c.set(W - 1, 0, D - 1, "ninkai:jizou[facing=south]"); c.set(3, 0, D - 1, "ninkai:seoi_kago[facing=south]")
    c.npc(14, 0, 15, "hyakushou", "west"); c.npc(8, 2, 9, "hyakushou", "south")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=12, eyes=[("day", (27, 10, 30), (11, 1, 8)), ("day naka", (18, 2.6, 23), (10, 1.6, 7))])
    return c


@blueprint("mura/inada", clear=True)
def inada():
    """実りの田。黄金の稲、刈り終えた半分には稲架が並び、藁束と案山子。隅の休み場に茶の盆"""
    c = Canvas(seed=206)
    P = pal("nouson")
    W, D = 21, 15
    for x in range(W):
        for z in range(D):
            aze = x in (0, W - 1) or z in (0, D - 1) or x == 11
            c.set(x, -2, z, "dirt")
            if aze:
                c.set(x, -1, z, "ninkai:michi_tsuchi" if hash01(x, 1, z) < .6 else "grass_block")
                if hash01(x, 9, z) < .14 and c.get(x, -1, z).id == "grass_block":
                    c.set(x, 0, z, "short_grass")
            elif x < 11:
                c.set(x, -1, z, "farmland[moisture=7]" if hash01(x, 1, z) < .5 else "mud"); c.set(x, 0, z, "ninkai:inaho")
            else:
                c.set(x, -1, z, "coarse_dirt" if hash01(x, 1, z) < .5 else "mud" if hash01(x, 1, z) < .7 else "ninkai:michi_tsuchi")
    for z in (3, 6, 9):
        for x in range(12, 19):
            c.set(x, 0, z, "ninkai:hasa[facing=south]")
    kakashi(c, 5, 0, 6)
    for x, z, a in ((13, 11, "x"), (14, 11, "z"), (19, 5, "z")):
        c.set(x, 0, z, f"ninkai:warataba[axis={a}]")
    c.set(14, 1, 11, "ninkai:warataba[axis=x]"); c.set(16, 0, 12, "ninkai:komedawara[axis=x]"); c.set(16, 0, 11, "ninkai:komedawara[axis=x]")
    c.set(18, 0, 12, K + "koshikake[facing=south]"); c.set(19, 0, 12, K + "koshikake[facing=south]"); c.mark("seat", 18, 0, 12, face="south"); c.set(11, 0, D - 1, "ninkai:jizou[facing=south]"); c.set(W - 1, 0, D - 1, P.furn("roji")[0]); c.set(0, 0, D - 1, "ninkai:oki_dourou[facing=south,lit=true]")
    c.npc(11, 0, 9, "hyakushou", "west"); c.npc(15, 0, 7, "hyakushou", "north")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=11, eyes=[("day", (23, 7, 24), (9, 0, 6)), ("day naka", (12, 1.7, 14), (4, .6, 4))])
    return c


# ---------------------------------------------------------------- 畑
@blueprint("mura/hatake", clear=True)
def hatake():
    """村の畑。大根と蕪と瓜の畝、梅の木、低い柴垣、肥の桶"""
    c = Canvas(seed=207)
    P = pal("nouson")
    W, D = 15, 12
    crops = ["carrots", "potatoes", "beetroots", "carrots", "potatoes"]
    for x in range(W):
        for z in range(D):
            c.set(x, -2, z, "dirt"); c.set(x, -1, z, "ninkai:michi_tsuchi" if hash01(x, 1, z) < .6 else "grass_block" if min(x, W - 1 - x, z, D - 1 - z) == 0 else "coarse_dirt")
    for i, x in enumerate((2, 4, 6, 8, 10)):
        for z in range(2, D - 2):
            c.set(x, -1, z, "farmland[moisture=7]"); k = crops[i]
            c.set(x, 0, z, f"{k}[age={max(1, int(hash01(x, 4, z) * (4 if k == 'beetroots' else 8)))}]")
    for z in (3, 6, 9):
        c.set(12, -1, z, "farmland[moisture=7]"); c.set(12, 0, z, "pumpkin_stem[age=7]"); c.set(13, 0, z, "pumpkin" if z != 6 else "melon")
    c.set(3, -1, 5, "water"); c.set(3, -2, 5, "ninkai:tamajari"); c.set(9, -1, 5, "water"); c.set(9, -2, 5, "ninkai:tamajari"); c.set(12, -1, 7, "water"); c.set(12, -2, 7, "ninkai:tamajari")
    shibagaki(c, "north", 0, W - 1, 0); shibagaki(c, "west", 1, D - 2, 0); shibagaki(c, "east", 1, D - 2, W - 1); shibagaki(c, "south", 0, 5, D - 1); shibagaki(c, "south", 9, W - 1, D - 1)
    yard.ki(c, 12, 0, 1, "ume", 3, 2.3, 9); c.set(12, -1, 1, "grass_block")
    c.set(1, 0, 1, "ninkai:oke[facing=south]"); c.set(2, 0, 1, "composter[level=7]"); c.set(1, 0, D - 2, "ninkai:seoi_kago[facing=south]"); c.set(9, 0, D - 2, "ninkai:oki_dourou[facing=south,lit=true]")
    c.npc(7, 0, 6, "hyakushou", "west")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=7, eyes=[("day", (17, 6, 21), (6, 0, 5))])
    return c


# ---------------------------------------------------------------- 火の見
@blueprint("mura/hinomi", roles=["yagura"])
def hinomi():
    """火の見梯子。四本の丸太を寄せて組み、上に板屋根と半鐘。下に水桶と鳶口"""
    c = Canvas(seed=208)
    P = pal("nouson")
    c.fill(0, -1, 0, 4, -1, 4, "ninkai:michi_tsuchi"); H = 11
    for x in (0, 4):
        for z in (0, 4):
            c.set(x, -1, z, P["stone"]); c.fill(x, 0, z, x, 4, z, P.s("post", axis="y"))
    for y in (4,):
        for q in range(1, 4):
            for z in (0, 4):
                c.set(q, y, z, P.s("post", axis="x"))
            for x in (0, 4):
                c.set(x, y, q, P.s("post", axis="z"))
    for x in (1, 3):
        for z in (1, 3):
            c.fill(x, 5, z, x, H + 3, z, P.s("post", axis="y")); c.set(x, 4, z, P.s("pillar", axis="y"))
    c.fill(2, 4, 1, 2, 4, 1, P.s("post", axis="x")); c.set(2, 4, 3, P.s("post", axis="x")); c.set(1, 4, 2, P.s("post", axis="z")); c.set(3, 4, 2, P.s("post", axis="z"))
    c.set(2, 8, 1, P.s("post", axis="x")); c.set(1, 8, 2, P.s("post", axis="z")); c.set(3, 8, 2, P.s("post", axis="z"))
    c.fill(2, 0, 1, 2, H - 1, 1, P.s("post", axis="y"))
    for x in range(0, 5):                                            # 見張り台
        for z in range(0, 5):
            c.set(x, H, z, "spruce_slab[type=top]")
            if x in (0, 4) or z in (0, 4):
                c.set(x, H + 1, z, "ninkai:rankan")
    for x in (1, 3):
        for z in (1, 3):
            c.set(x, H, z, P.s("pillar", axis="y"))
    for y in range(0, H + 1):
        c.set(2, y, 2, "ladder[facing=south]")
    c.set(2, H, 1, P.s("pillar", axis="x"))
    for z in (1, 3):
        c.fill(1, H + 4, z, 3, H + 4, z, P.s("pillar", axis="x"))
    c.set(2, H + 4, 2, P.s("pillar", axis="z")); c.set(1, H + 4, 2, P.s("pillar", axis="z")); c.set(3, H + 4, 2, P.s("pillar", axis="z"))
    hip((-1, -1, 5, 5), H + 5, "LLS").place(c, "yane_itabuki")
    c.set(2, H + 3, 2, "ninkai:hanshou")
    for x, z in ((0, 2), (0, 3)):
        c.set(x, 0, z, "ninkai:mizu_oke[facing=west]")
    c.set(4, 0, 2, "barrel[facing=up]"); c.set(4, 1, 2, "ninkai:oke[facing=east]"); c.set(3, 0, 5, P.furn("roji")[0])
    c.npc(1, 0, 6, "guard", "south")
    c.meta.update(lot=(0, 0, 4, 5), door=2, eyes=[("day", (12, 5, 18), (2, 8, 2)), ("day ue", (6.5, H + 4, 9), (2, H + 2, 2))])
    return c


# ---------------------------------------------------------------- 道端の小物・木
P = pal("nouson")


def small(name, *cells, **meta):
    def f():
        c = Canvas()
        for x, y, z, s in cells:
            c.set(x, y, z, s)
        return c
    return blueprint("mura/" + name, foundation="none", **meta)(f)


def tree(name, f, r=1):
    def g():
        c = Canvas()
        f(c)
        c.meta.update(lot=(0, 0, r - 1, r - 1), door=0)
        return c
    return blueprint("mura/ki_" + name, foundation="none", soft=True, clear=False)(g)


ROJI, OKI = P.furn("roji")[0], "ninkai:oki_dourou[facing=south,lit=true]"
small("michi_akari", (0, 0, 0, ROJI))
small("michi_akari2", (0, 0, 0, "ninkai:hashira[axis=y]"), (0, 1, 0, "ninkai:hashira[axis=y]"), (0, 2, 0, "ninkai:hashira[axis=x]"), (0, 3, 0, OKI))
small("michi_jizou", (0, 0, 0, "ninkai:jizou[facing=south]"), (1, 0, 0, "potted_dandelion"))
small("michi_dousojin", (0, 0, 0, "ninkai:dousojin[facing=south]"), (1, 0, 0, OKI), (-1, 0, 0, "fern"))
small("michi_shirube", (0, 0, 0, "ninkai:michishirube[facing=south]"))
small("michi_hasa", *((x, 0, 0, "ninkai:hasa[facing=south]") for x in range(3)))
small("michi_oke", (0, 0, 0, "ninkai:mizu_oke[facing=south]"), (1, 0, 0, "ninkai:oke[facing=south]"))
small("michi_tawara", (0, 0, 0, "ninkai:komedawara[axis=x]"), (0, 0, 1, "ninkai:komedawara[axis=x]"), (1, 0, 0, "ninkai:seoi_kago[facing=south]"))
small("michi_ume", (0, 0, 0, "ninkai:ume_zaru[facing=south]"), (1, 0, 0, "ninkai:ume_zaru[facing=east]"), (0, 0, 1, "ninkai:oke[facing=south]"))
small("michi_maki", (0, 0, 0, "oak_log[axis=z]"), (1, 0, 0, "spruce_log[axis=z]"), (2, 0, 0, "oak_log[axis=z]"), (0, 1, 0, "stripped_oak_log[axis=z]"), (1, 1, 0, "oak_log[axis=z]"))
small("michi_usu", (0, 0, 0, "ninkai:usu[facing=south]"), (1, 0, 0, "ninkai:mizugame[facing=south]"))
small("michi_koshikake", (0, 0, 0, K + "koshikake[facing=south]"), (1, 0, 0, K + "koshikake[facing=south]"), (2, 0, 0, "potted_fern"))
tree("sugi1", lambda c: sugi(c, 0, 0, 0, 13, 1))
tree("sugi2", lambda c: sugi(c, 0, 0, 0, 16, 4))
tree("sugi3", lambda c: sugi(c, 0, 0, 0, 20, 6, True), 2)
tree("keyaki1", lambda c: yard.ki(c, 0, 0, 0, "keyaki", 5, 3.8, 22))
tree("keyaki2", lambda c: yard.ki(c, 0, 0, 0, "keyaki", 6, 4.4, 47, big=True), 2)
tree("ume1", lambda c: yard.ki(c, 0, 0, 0, "ume", 3, 2.4, 13))
tree("ume2", lambda c: yard.ki(c, 0, 0, 0, "ume", 3, 2.8, 27))


def take(name, n, seed):
    def f():
        c = Canvas(seed=seed)
        for i in range(n):
            x, z = round((hash01(i, 1, seed) - .5) * 5), round((hash01(i, 2, seed) - .5) * 5)
            h = 7 + int(hash01(i, 3, seed) * 6)
            for y in range(h):
                c.set(x, y, z, "bamboo[age=1,stage=1,leaves=%s]" % ("large" if y >= h - 2 else "small" if y == h - 3 else "none"))
            c.set(x, -1, z, "podzol")
        c.meta.update(lot=(-1, -1, 1, 1), door=0)
        return c
    return blueprint("mura/" + name, foundation="none", soft=True, clear=False)(f)


take("take1", 11, 15)
