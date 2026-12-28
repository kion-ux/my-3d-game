"""焔ノ里の広場。27x25。真ん中に里の紋の敷石、縁に縁石と雨落ちの溝、四隅に桜の大木・井戸・高札場・屋台、紋を囲む辻行灯。

広場の両脇(x の端)は町家の戸口、前後(z の端)の真ん中は大通りなので、縁から2マスと中央の筋には何も置かない。
"""
import math

from nkb import Canvas, S, pal, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint

W, D = 27, 25
CX, CZ = 13, 12


def crest(c, cx, cz, y, sato):
    """里の紋の敷石 7x7。(cx,cz)=真ん中。南に立つ人が読む向き"""
    for u in range(7):
        for v in range(7):
            c.set(cx + u - 3, y, cz + v - 3, f"ninkai:mon_ishi_{sato}[facing=south,u={u},v={v}]")


def paving(c, sato):
    pale, flag, moss, jari = "ninkai:shikiishi", "ninkai:ishidatami", "ninkai:ishidatami_koke", "ninkai:tamajari"
    for x in range(W):
        for z in range(D):
            dx, dz = x - CX, z - CZ
            d, e = math.hypot(dx, dz), min(x, W - 1 - x, z, D - 1 - z)
            old = vnoise(x * .3, 3, z * .3) + max(0, (d - 9) * .045)                          # 隅ほど苔むす
            s = moss if old > .82 or old > .62 and hash01(x, 1, z) < .5 else flag
            if d > 13 and vnoise(x * .4, 8, z * .4) > .56:
                s = jari                                                                      # 敷石の抜けた所は玉砂利
            if min(abs(dx), abs(dz)) == 0 or 7.6 <= d < 8.6:
                s = pale                                                                      # 四方へ伸びる筋と、紋を囲む輪
            if min(abs(dx), abs(dz)) == 2 and d > 8.4:
                s = moss if hash01(x, 5, z) < .25 else pale                     # 筋の縁
            c.set(x, -1, z, s)
    crest(c, CX, CZ, -1, sato)
    # 縁石と雨落ちの溝。戸口と通りの口は石の蓋
    for x in range(W):
        for z in range(D):
            e = min(x, W - 1 - x, z, D - 1 - z)
            if e == 0:
                c.set(x, -1, z, pale)
            elif e == 1:
                side = z if x in (1, W - 2) else x
                mouth = z in (1, D - 2) and abs(x - CX) <= 5
                lid = mouth or (side % 6 in (0, 1)) or (x in (1, W - 2) and z in (1, D - 2))
                c.set(x, -1, z, pale if lid else moss + "_slab[type=bottom]")
                if not lid:
                    c.set(x, -2, z, "ninkai:ishigaki")


@blueprint("homura/hiroba", foundation="none", clear=False)
def hiroba():
    c = Canvas(seed=71)
    P = pal("homura")
    paving(c, "homura")
    # 北西: 桜の大木。石の縁に緋毛氈の腰掛け
    tx, tz = 5, 5
    for x in range(tx - 1, tx + 3):
        for z in range(tz - 1, tz + 3):
            corner = x in (tx - 1, tx + 2) and z in (tz - 1, tz + 2)
            if not corner:
                c.set(x, 0, z, "moss_block" if hash01(x, 2, z) < .6 else "grass_block")
    for x, z in [(x, z) for x in range(tx - 2, tx + 4) for z in range(tz - 2, tz + 4)]:
        ex, ez = max(tx - 1 - x, x - tx - 2, 0), max(tz - 1 - z, z - tz - 2, 0)
        corner = x in (tx - 1, tx + 2) and z in (tz - 1, tz + 2)
        if corner or (ex + ez == 1 and not (x in (tx - 1, tx + 2) or z in (tz - 1, tz + 2))):
            c.set(x, 0, z, "ninkai:ishigaki")
    logs, leaf = yard.ki(c, tx, 1, tz, "sakura", 6, 5.2, 41, big=True)
    for x, z, s in ((4, 6, "fern"), (7, 4, "ninkai:oki_dourou[lit=true]"), (6, 7, "azure_bluet")):
        if not c.solid(x, 1, z) and c.solid(x, 0, z):
            c.set(x, 1, z, s)
    yard.endai(c, "south", 4, 7, 9, P); yard.endai(c, "east", 4, 6, 9, P)
    for x in range(2, 13):
        for z in range(2, 13):
            if not c.solid(x, 0, z) and c.get(x, -1, z) and "slab" not in c.get(x, -1, z).id and hash01(x, 7, z) < .55 - .05 * math.hypot(x - 5, z - 5):
                c.set(x, 0, z, "pink_petals", facing=("north", "east", "south", "west")[int(hash01(x, 8, z) * 4)], flower_amount=1 + int(hash01(x, 9, z) * 3))
    # 北東: 井戸
    c.fill(18, -1, 3, 23, -1, 8, "ninkai:shikiishi")
    yard.ido(c, 19, 0, 4, P)
    c.set(22, 0, 7, P.furn("oke")[0]); c.set(18, 0, 7, "barrel[facing=up]"); c.set(18, 1, 7, "potted_fern"); c.set(23, 0, 4, P.furn("mizugame")[0])
    # 南西: 高札場。南東: 屋台2つ
    yard.kousatsu(c, 3, 0, 18, P)
    yard.yatai(c, 20, 0, 18, P, "dango", "shu")
    c.set(18, 0, 20, "spruce_trapdoor[facing=south,half=top,open=false]"); c.set(18, 1, 20, "red_carpet")
    c.set(18, 0, 19, "spruce_trapdoor[facing=south,half=top,open=false]"); c.set(18, 1, 19, "red_carpet")
    # 灯り: 紋を囲む辻行灯4本、通りの口に石灯籠
    for x, z, f in ((8, 8, "south"), (18, 9, "south"), (8, 16, "south"), (18, 16, "south")):
        for i in (0, 1, 2):
            c.set(x, i, z, f"ninkai:tsuji_andon[facing={f},part={i},lit=true]")
    for x, z in ((8, 1), (18, 1), (8, D - 2), (18, D - 2)):
        c.set(x, -1, z, "ninkai:shikiishi")
        yard.tourou(c, x, 0, z, P)
    c.mark("seat", 5, 1, 9, face="south"); c.mark("seat", 6, 1, 9, face="south"); c.mark("seat", 18, 1, 20, face="east")
    c.mark("kaimono", 18, 0, 21, face="east"); c.mark("asobu", CX, 0, 19)
    c.npc(11, 0, 19, "villager", "north"); c.npc(6, 0, 21, "villager", "north")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=CX, cuts=[2], eyes=[("day a", (13.5, 1.62, 26), (13, 1.5, 6)), ("night b", (24, 1.62, 22), (9, 2, 8)), ("day c", (22, 12, 27), (13, 0, 11))])
    return c
