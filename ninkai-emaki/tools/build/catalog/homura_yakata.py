"""焔ノ里の奥。里長の館「朱鷺ノ館」と、その背に切り立つ灯籠壁。大通りの突き当たりに、石垣の上で里を見下ろす。

灯籠壁: 岩の崖に棚を刻み、千の灯籠を据えた里の名所。崖の上から滝が落ち、館の裏の池へ注ぐ。
"""
import math

from nkb import Canvas, Face, Room, S, gable, irimoya, merge, pal, skirt, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint
from nkb.connect import ochitsuki

from .homura_machiya import ring
from .homura_mise import tana

ALL = ("south", "east", "north", "west")
SHU, NEMAKI = "ninkai:futobashira_shu", "ninkai:futobashira_nemaki"
XL, XR, Z0, Z1 = -13, 47, -36, 24                                   # 敷地: x=-13..47、z=-36..24。崖は z<=-6 と、両脇の腕
B = 4                                                              # 石垣の高さ(館の床の段)


TIER, RISE = 2.7, 6                                                # 岩棚の奥行きと段の高さ


def gake(x, z):
    """崖の高さ。館の背で六段に切り立ち、両肩がいちばん高い。両腕を前へ伸ばして壇を抱き、裏は岩尾根になって地面へ下りる"""
    dx = abs(x - 17)
    b = -6 + max(0., dx - 17.5) * 1.15 - z                          # 崖の面からの奥行き
    if b < 0:
        return 0
    b += 1.7 * (vnoise(x * .23, 1, z * .1, 3) - .5) + 1. * (vnoise(x * .6, 4, 0, 6) - .5)
    tier = min(5, max(0, b) // TIER)
    h = 8 + tier * RISE + 2.4 * (vnoise(x * .17, 9, z * .17, 5) - .5)
    if tier >= 3:
        h += (tier - 2) * 2.4 * math.exp(-((dx - 14) / 5.5) ** 2)     # 両肩
    back = max(0, -23 - z)                                           # 裏の尾根
    h -= back * (2.6 + 1.1 * vnoise(x * .16, 3, 0, 8)) + (back > 0) * 3 * (vnoise(x * .22, 3, z * .22, 9) - .5)
    k = min(1, max(0, (30.5 - dx) / 14.5))
    return int(max(0, h * (.05 + .95 * k * k * (3 - 2 * k))))


def cliff(c, P):
    """灯籠壁。六段の岩棚に灯籠が並ぶ。真ん中を滝が落ち、その上に朱の鳥居と桜"""
    xs, zs = range(XL, XR + 1), range(Z0, 11)
    top = {(x, z): gake(x, z) for x in xs for z in zs}
    lip = (17, 18)
    zt = -20                                                         # 滝の落ち口の奥行き
    strata = ["stone", "andesite", "stone", "tuff", "stone", "andesite", "mossy_cobblestone"]
    side4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
    dan = lambda x, z: 1 <= x <= 33 and z > -6                       # 館の壇と池の場所

    def stone(x, y, z):
        v = vnoise(x * .11, y * .42, z * .11, 11) * 7 + (hash01(x, y, z, 2) - .5) * 1.6
        return strata[int(max(0, min(6, v)))]
    for (x, z), h in top.items():
        if h <= 0 or dan(x, z):
            continue
        near = [top.get((x + a, z + b), 0) for a, b in side4]
        for y in range(-1, h):
            c.set(x, y, z, stone(x, y, z))
        steep = h - min(near) > 3
        g = vnoise(x * .3, 5, z * .3, 9)
        c.set(x, h, z, stone(x, h, z) if steep and g < .52 else "moss_block" if g < .44 else "grass_block")
        if not steep and hash01(x, 4, z) < .26 and max(near) <= h + 1:
            c.set(x, h + 1, z, "fern" if hash01(x, 5, z) < .5 else "short_grass")
        elif steep and h - min(near) > 4 and hash01(x, 6, z) < .5:   # 岩肌の割れ目に苔と蔦
            c.set(x, h - 2, z, "moss_block") if hash01(x, 7, z) < .5 else None
    # --- 滝: 真ん中を彫り、上の池から落とす
    y1 = min(top[x, zt - 1] for x in lip) - 1
    for x in range(lip[0] - 1, lip[1] + 2):
        for z in range(zt - 2, -5):
            for y in range(0, 60):
                if x in lip:
                    c.set(x, y, z, "air" if z > zt + 1 or y > y1 else c.get(x, y, z))
        if x in lip:
            for y in range(-1, y1):
                c.set(x, y, zt, stone(x, y, zt)); c.set(x, y, zt + 1, "ninkai:ishigaki" if y % 5 else "mossy_cobblestone")
                c.set(x, y, zt + 2, "water[level=8]" if y < y1 - 1 else "water[level=1]")
            for z in range(zt - 2, zt + 2):
                c.set(x, y1, z, "water"); c.set(x, y1 - 1, z, "ninkai:ishigaki")
            for y in range(-1, y1 + 1):
                c.set(x, y, zt - 3, stone(x, y, zt - 3)) if not c.solid(x, y, zt - 3) else None
        else:                                                        # 滝の両岸。前へ出るほど低く崩れる
            for y in range(0, y1 + 1):
                for z in range(zt - 2, -5):
                    if y <= y1 - max(0, z - zt - 1) * 3.0 + 2 * (vnoise(y * .3, z * .4, x, 4) - .5) and not c.solid(x, y, z):
                        c.set(x, y, z, stone(x, y, z + 3))
    for x in lip:                                                    # 足元の流れ。池まで岩床を走る
        for z in range(zt + 2, -5):
            c.set(x, 0, z, "water"); c.set(x, -1, z, "ninkai:tamajari")
    # --- 灯籠: 岩棚の縁に沿って据え、面には龕(がん)を彫る
    lights = 0
    for x in range(XL + 4, XR - 3):
        if lip[0] - 2 <= x <= lip[1] + 2:
            continue
        col = [(z, top[x, z]) for z in range(10, zt - 4, -1) if top[x, z] > 2 and not dan(x, z)]
        for (z, h), (zf, hf) in zip(col[1:], col):
            if h - hf < 3:
                continue
            q, k = hash01(x, h, 7), hash01(x, h, 8)                  # 棚の縁(手前の段)。その奥が次の岩の面
            if q < .72 and not c.solid(x, hf + 2, zf):
                if k < .34:
                    for i, s in enumerate(P.furn("tourou")):
                        c.set(x, hf + 1 + i, zf, s)
                elif k < .72:
                    c.set(x, hf + 1, zf, "ninkai:oki_dourou[facing=south,lit=true]")
                else:
                    c.set(x, hf + 1, zf, "ninkai:roji_andon[facing=south,lit=true]")
                c.set(x, hf, zf, "ninkai:shikiishi" if k < .5 else "ninkai:ishidatami_koke")
                lights += 1
            if h - hf >= 5 and hash01(x, h, 9) < .5 and not c.solid(x, hf + 5, zf):  # 岩から突き出した朱の腕木に、大提灯を吊る
                big = hash01(x, h, 10) < .5
                c.set(x, hf + 5, zf, "ninkai:hashira_shu[axis=z]")
                c.set(x, hf + 4, zf, ("ninkai:chouchin_dai_homura" if big else "ninkai:chouchin_dai_aka" if hash01(x, h, 11) < .5 else "ninkai:chouchin_homura") + "[face=ceiling,facing=south,lit=true]")
                lights += 1
            elif h - hf >= 4 and hash01(x, h, 12) < .7:                # 岩をくり抜いた龕に、小さな灯り
                c.set(x, hf + 3, z, "ninkai:chouchin_ko_aka[face=ceiling,facing=south,lit=true]"); lights += 1
        if col and hash01(x, 1, 3) < .66:                             # 一番下の面
            z, h = col[0]
            if h > 4 and not c.solid(x, 3, z + 1):
                c.set(x, 3, z, "ninkai:oki_dourou[facing=south,lit=true]"); c.set(x, 2, z, "ninkai:ishigaki_kirikomi"); lights += 1
    c.meta["lights"] = lights
    # --- 崖の上: 滝の落ち口に朱の大鳥居、両脇に桜と松
    z = zt - 1
    y = max(max(top[x, z] for x in (14, 21)), y1 + 1) + 1
    for x in range(13, 23):
        for dz in (-1, 0, 1):
            if x not in lip:
                for yy in range(top[x, z + dz], y):
                    c.set(x, yy, z + dz, "ninkai:ishigaki")
                c.set(x, y - 1, z + dz, "ninkai:shikiishi")
                c.air(x, y, z + dz, x, y + 6, z + dz)
    for x in (14, 21):
        c.fill(x, y, z, x, y + 5, z, "ninkai:torii_dai_hashira")
    for x in range(15, 21):
        c.set(x, y + 4, z, "ninkai:torii_dai_nuki[facing=south]"); c.set(x, y + 3, z, "ninkai:shimenawa_dai[facing=south]")
    for x in range(13, 23):
        c.set(x, y + 6, z, "ninkai:torii_dai_kasagi[facing=south]")
    for x in (13, 22):
        for i, s in enumerate(P.furn("kagaribi")):
            c.set(x, y + i, z + 1, s)
    c.meta["torii"] = (17, y, z)
    for x, dz, kind, h, r, sd in ((5, -22, "sakura", 4, 4.6, 8), (30, -22, "sakura", 4, 4.8, 19), (-5, -8, "sakura", 3, 3.6, 5), (39, -7, "sakura", 3, 3.6, 12), (10, -25, "keyaki", 5, 4.4, 23), (25, -26, "sakura", 5, 4.6, 17),
                                  (-2, -18, "keyaki", 4, 3.8, 9), (37, -19, "keyaki", 4, 3.8, 21), (17, -28, "keyaki", 4, 4.2, 40), (1, -27, "sakura", 3, 3.6, 33), (34, -28, "sakura", 3, 3.6, 35)):
        yard.ki(c, x, top[x, dz] + 1, dz, kind, h, r, sd)
        c.set(x, top[x, dz], dz, "grass_block")
    for x, dz, sd, lean in ((11, -14, 2, (0, 1)), (24, -14, 5, (0, 1)), (2, -11, 6, (0, 1)), (32, -11, 9, (0, 1))):
        yard.matsu(c, x, top[x, dz] + 1, dz, 5, sd, lean=lean)
    return top


@blueprint("homura/yakata", roles=["satoosa"], clear=True)
def yakata():
    c = Canvas(seed=91)
    P = pal("homura", stone="kirikomi", trim="mangrove", accent="red", rail="ninkai:kouran")
    cliff(c, P)
    # --- 裏の池(滝壺)
    for x in range(10, 26):
        for z in range(-5, 0):
            e = ((x - 17.5) / 7.6) ** 2 + ((z + 3) / 2.6) ** 2
            c.set(x, -1, z, "ninkai:shikiishi" if e > 1.05 else "gravel"); c.set(x, 0, z, "ninkai:ishigaki" if .8 < e <= 1.35 else "water" if e <= .8 else None)
            if e <= .8:
                c.set(x, -1, z, "ninkai:tamajari")
    for x, z in ((12, -3), (22, -2), (14, -1)):
        if c.get(x, 0, z) and c.get(x, 0, z).id == "water":
            c.set(x, 1, z, "lily_pad")
    # --- 石垣の壇: 正面に大きな石段、両脇に灯籠
    X0, X1, F0, F1 = 3, 31, 1, 17
    yard.ishigaki(c, X0, F0, X1, F1, -1, B - 1, P, sides=ALL, core="cobblestone", top="ninkai:ishidatami")
    for x in range(X0, X1 + 1):                                      # 壇上の敷石: 苔と切石を混ぜる
        for z in range(F0, F1 + 1):
            if x in (X0, X1) or z in (F0, F1):
                c.set(x, B - 1, z, "ninkai:shikiishi")
            elif hash01(x, 1, z) < .16:
                c.set(x, B - 1, z, "ninkai:ishidatami_koke")
    for k in range(B):                                               # 石段(幅7)
        for x in range(14, 21):
            c.set(x, B - 1 - k, F1 + 1 + k, "ninkai:ishidatami_stairs", facing="north", half="bottom", shape="straight")
            for y in range(-1, B - 1 - k):
                c.set(x, y, F1 + 1 + k, P["stone"])
            for y in range(B - k, B + 1):
                c.set(x, y, F1 + 1 + k, "air")
        for x in (13, 21):
            for y in range(-1, B - k):
                c.set(x, y, F1 + 1 + k, P["stone"])
            c.set(x, B - k, F1 + 1 + k, P["stone_slab"] + "[type=bottom]")
    for x in (12, 22):
        for i, s in enumerate(P.furn("kagaribi")):
            c.set(x, i, Z1 - 1, s)
        c.fill(x, -1, Z1 - 1, x, -1, Z1 - 1, P["stone"])
    # 壇の縁: 石の親柱と高欄
    for x in range(X0, X1 + 1):
        for z in (F0, F1):
            if not (13 < x < 21 and z == F1):
                c.set(x, B, z, P["stone_wall"] if (x - X0) % 4 == 0 else P["rail"])
    for z in range(F0, F1 + 1):
        for x in (X0, X1):
            c.set(x, B, z, P["stone_wall"] if (z - F0) % 4 == 0 else P["rail"])
    for x in (X0, 7, 11, 23, 27, X1):
        c.set(x, B + 1, F1, "ninkai:oki_dourou[facing=south,lit=true]") if c.get(x, B, F1).id.endswith("_wall") else None
    # --- 館。壇の上に、一重目(高床)・二重目・望楼
    H = B
    a0, a1, d0, d1 = 7, 27, 3, 13                                    # 一重目の柱の芯
    c.fill(a0, H, d0, a1, H, d1, P["stone"]); c.fill(a0 + 1, H, d0 + 1, a1 - 1, H, d1 - 1, P["itanoma"], axis="x")
    f = Face(c, "south", a0, a1, d1, P)
    f.draw(H + 5, ["=" * 21, "|hhhh|hhhhhhhhh|hhhh|", "|SSSS|         |SSSS|", "|SSSS|         |SSSS|", "|bbbb|         |bbbb|"])
    f.rect(6, H + 4, 14, H + 4, P.s("beam", axis="along"))
    for o, at in (("north", d0),):
        g = Face(c, o, a0, a1, at, P)
        g.draw(H + 5, ["=" * 21, "|hhhh|hhhhhhhhh|hhhh|", "|wKKw|wwwwwwwww|wKKw|", "|wKKw|wwwwwwwww|wKKw|", "|bbbb|bbbbbbbbb|bbbb|"])
    for o, at in (("east", a1), ("west", a0)):
        g = Face(c, o, d0, d1, at, P)
        g.draw(H + 5, ["=" * 11, "|hhhh|hhhh|", "|SSSS|SSSS|", "|SSSS|SSSS|", "|bbbb|bbbb|"])
    for u in (0, 5, 15, 20):                                         # 表の柱は朱の円柱
        f.set(u, H, NEMAKI); f.rect(u, H + 1, u, H + 4, SHU)
    # 廻り縁
    for x in range(a0 - 2, a1 + 3):
        for z in range(d0 - 1, d1 + 3):
            if not (a0 <= x <= a1 and d0 <= z <= d1) and X0 < x < X1 and F0 < z < F1:
                c.set(x, H, z, P["engawa"], type="top", axis="z" if d0 <= z <= d1 or z > d1 else "z")
    for x in range(16, 19):
        c.set(x, H, F1 - 1, "ninkai:shikiishi_slab[type=bottom]")
    sk = skirt((a0 - 3, d0 - 3, a1 + 3, d1 + 3), H + 5, 4, "LLLL", ALL)
    kara = gable((13, d1 - 1, 21, d1 + 4), H + 5, "LLLL", "z")     # 正面の破風
    r1 = merge(sk, kara).place(c, P["roof"])
    for x in (13, 21):
        c.set(x, H, d1 + 3, NEMAKI); c.fill(x, H + 1, d1 + 3, x, H + 4, d1 + 3, SHU)
    c.fill(14, H + 4, d1 + 3, 20, H + 4, d1 + 3, "ninkai:hashira_shu[axis=x]")
    pf = Face(c, "south", 13, 21, d1 + 3, P); pf.kumimono(1, 7, H + 5, every=2, d=0, red=True)
    r1.gable_wall(c, [(x, d1 + 3) for x in range(14, 21)], H + 6, P["plain"])
    for x in (15, 19):
        c.set(x, H + 3, d1 + 3, P.furn("chouchin")[0])
    c.set(17, H + 3, d1 + 3, "ninkai:chouchin_dai_homura[face=ceiling,facing=south,lit=true]")
    for x in (9, 11, 23, 25):
        c.set(x, H + 4, d1 + 2, P.furn("chouchin")[0]) if r1.under(x, d1 + 2) == H + 5 else None
    # 二重目
    b0, b1, e0, e1 = 9, 25, 4, 12
    y2 = H + 6
    for x in range(b0, b1 + 1):
        for z in range(e0, e1 + 1):
            c.set(x, H + 5, z, P["itanoma"], axis="x")
    for o, p0, p1, at in (("south", b0, b1, e1), ("north", b0, b1, e0), ("east", e0, e1, b1), ("west", e0, e1, b0)):
        g = Face(c, o, p0, p1, at, P)
        if o == "south":
            g.draw(y2 + 4, ["=" * 17, "|hhhh|ppppp|hhhh|", "|SSSS|ppppp|SSSS|", "|SSSS|ppppp|SSSS|", "|bbbb|ppppp|bbbb|"])
            g.mon(8, y2 + 2)
            for u in (0, 5, 11, 16):
                g.rect(u, y2, u, y2 + 3, SHU)
        else:
            m = g.n - 2
            g.draw(y2 + 4, ["=" * g.n, "|" + "h" * m + "|", "|" + "wKKKw".center(m, "w") + "|", "|" + "wKKKw".center(m, "w") + "|", "|" + "b" * m + "|"])
        g.kumimono(0, g.n - 1, y2 + 4, every=2, red=True)
    tri = []
    r2 = irimoya((b0 - 3, e0 - 3, b1 + 3, e1 + 3), y2 + 4, "LLLLSSSS", "x", 4, tri).place(c, P["roof"])
    r2.gable_wall(c, tri + ring(b0, e0, b1, e1), y2 + 5, P["wall"])
    # 望楼: 大屋根の上に載る小さな物見。朱の高欄、四方に大提灯
    t0, t1, u0, u1 = 14, 20, 5, 11
    y3 = y2 + 8
    for x in range(t0, t1 + 1):
        for z in range(u0, u1 + 1):
            for y in range(y2 + 5, y3):
                if x in (t0, t1) or z in (u0, u1):
                    c.set(x, y, z, P["plain"])
                else:
                    c.set(x, y, z, "air")
            c.set(x, y3, z, P["itanoma"], axis="x")
    for x in range(t0 - 1, t1 + 2):
        for z in range(u0 - 1, u1 + 2):
            if x in (t0 - 1, t1 + 1) or z in (u0 - 1, u1 + 1):
                c.set(x, y3, z, P["engawa"], type="double", axis="z"); c.set(x, y3 + 1, z, P["rail"])
    for o, p0, p1, at in (("south", t0, t1, u1), ("north", t0, t1, u0), ("east", u0, u1, t1), ("west", u0, u1, t0)):
        g = Face(c, o, p0, p1, at, P)
        g.draw(y3 + 4, ["=======", "|hhhhh|", "|     |", "|     |"])
        for u in (0, 6):
            g.rect(u, y3 + 1, u, y3 + 3, SHU)
        g.rect(1, y3 + 1, 5, y3 + 2, "air")
        g.set(1, y3 + 1, P["board"]); g.set(5, y3 + 1, P["board"]); g.set(1, y3 + 2, P.s("misu", facing="out", open=False)); g.set(5, y3 + 2, P.s("misu", facing="out", open=False))
        g.set(2, y3 + 1, P["board"]) if o != "south" else None; g.set(4, y3 + 1, P["board"]) if o != "south" else None; g.set(3, y3 + 1, P["board"]) if o != "south" else None
        g.kumimono(0, 6, y3 + 4, every=2, red=True)
        g.set(3, y3 + 3, P["beam"], axis="along"); g.set(3, y3 + 2, "ninkai:chouchin_dai_homura[face=ceiling,lit=true]", facing="out") if o == "south" else None
    tri = []
    r3 = irimoya((t0 - 3, u0 - 3, t1 + 3, u1 + 3), y3 + 4, "LLLLSS", "x", 4, tri).place(c, "yane_shu")
    r3.gable_wall(c, tri + ring(t0, u0, t1, u1), y3 + 5, P["wall"])
    c.fill(t0 + 1, y3 + 4, u0 + 1, t1 - 1, y3 + 4, u1 - 1, P["ceiling"], only="empty")
    # ================= 中
    h = H + 1                                                       # 一階を歩く高さ
    c.air(a0 + 1, h, d0 + 1, a1 - 1, H + 4, d1 - 1)
    # 謁見の間(中央)、左に書院、右に控えと階段
    for x in (12, 22):
        for z in range(d0 + 1, d1):
            for y in range(h, H + 5):
                c.set(x, y, z, P["wall"] if y > h else P["board"])
        c.fill(x, h, d1 - 1, x, H + 4, d1 - 1, P.s("pillar", axis="y")); c.fill(x, h, d0 + 1, x, H + 4, d0 + 1, P.s("pillar", axis="y"))
    Face(c, "east", d0 + 1, d1 - 1, 12, P).door(2, h, 2, "ninkai:fusuma_matsu"); Face(c, "west", d0 + 1, d1 - 1, 22, P).door(5, h, 2, "ninkai:fusuma_kumo")
    f.door(6, h, 9, "koushido", open=(3, 4, 5))
    ek = Room(c, 13, d0 + 1, 21, d1 - 1, h, 4, P); ek.mats()
    for x in range(14, 21):                                          # 上段: 一段高い座と金の襖
        for z in (d0 + 1, d0 + 2, d0 + 3):
            c.set(x, h, z, "ninkai:tatami[facing=south,part=single]")
    for x in range(13, 22):
        for y in (h, h + 1, h + 2):
            c.set(x, y, d0, P["plain"])
    for x in (13, 21):
        c.fill(x, h, d0 + 3, x, H + 4, d0 + 3, SHU); c.set(x, h, d0 + 3, NEMAKI)
        c.set(x, h, d0 + 2, P.s("tatami", facing="south", part="single")); c.set(x, h, d0 + 1, P.s("tatami", facing="south", part="single"))
        c.set(x, h + 1, d0 + 1, "ninkai:shokudai[lit=true]")
    c.fill(13, H + 4, d0 + 3, 21, H + 4, d0 + 3, P.s("beam", axis="x")); c.set(13, H + 4, d0 + 3, SHU); c.set(21, H + 4, d0 + 3, SHU)
    c.set(17, h + 2, d0 + 1, "ninkai:mon_homura[facing=south]")
    c.set(17, h + 1, d0 + 2, "red_carpet"); c.set(15, h + 1, d0 + 1, P.furn("bonsai")[0]); c.set(19, h + 1, d0 + 1, P.furn("ikebana")[0])
    c.npc(17, h + 1, d0 + 3, "satoosa", "south")
    c.npc(14, h, d0 + 5, "guard", "east"); c.npc(20, h, d0 + 5, "guard", "west")
    for z in (d0 + 5, d0 + 7):
        for x in (15, 19):
            c.set(x, h, z, "ninkai:andon") if z == d0 + 7 else None
    ek.lamp(17, 9); ek.lamp(14, 11); ek.lamp(20, 11)
    sy = Room(c, a0 + 1, d0 + 1, 11, d1 - 1, h, 4, P); sy.tatami(toko="north")
    tana(c, "makimono_dana", [(a0 + 1, y, z) for z in (9, 10, 11) for y in (h, h + 1, h + 2)], "east")
    c.npc(10, h, 9, "sato_no_shinobi", "west")
    hk = Room(c, 23, d0 + 1, a1 - 1, d1 - 1, h, 4, P)                # 控えの間。中ほどの箱階段が二階へ上る
    yard.hakokaidan(c, [(24, 11), (24, 10), (24, 9), (24, 8), (24, 7)], h, "north", P)
    for z in (8, 9, 10):
        c.set(24, H + 5, z, "air")
    c.set(24, H + 5, 7, S("spruce_stairs[facing=north,half=bottom,shape=straight]"))
    for x, it in ((24, "hondana"), (25, ["tansu", "ikebana"]), (26, ["tansu", "tsubo"])):
        hk.put(x, 4, it, facing="south")
    for z in (6, 7, 9):
        hk.put(26, z, "ninkai:buki_dana[facing=west]")
    hk.lamp(23, 6); hk.lamp(25, 11)
    # 二階: 廊下、里長の居間、巻物の間
    c.air(b0 + 1, y2, e0 + 1, b1 - 1, y2 + 3, e1 - 1)
    c.fill(b0 + 1, y2 + 4, e0 + 1, b1 - 1, y2 + 4, e1 - 1, P["ceiling"])
    c.fill(10, y2, 7, 21, y2 + 3, 7, P["wall"]); c.fill(22, y2, 7, 22, y2 + 3, e1 - 1, P["wall"]); c.fill(16, y2, 8, 16, y2 + 3, e1 - 1, P["wall"])
    for x, z in ((22, 7), (16, 7), (10, 7)):
        c.fill(x, y2, z, x, y2 + 3, z, P.s("pillar", axis="y"))
    k = Face(c, "north", 10, 21, 7, P)                               # 左が x=21
    k.door(2, y2, 2, "ninkai:fusuma_kumo"); k.door(7, y2, 2, "ninkai:fusuma_matsu")
    for z in (8, 9, 10):
        c.set(23, y2, z, P["rail"])
    c.set(23, y2, 11, P["rail"]); c.set(24, y2, 11, P["rail"])
    ima = Room(c, 10, 8, 15, e1 - 1, y2, 4, P); ima.tatami(toko="west")
    mk = Room(c, 17, 8, 21, e1 - 1, y2, 4, P); mk.floor("itanoma", "x")
    tana(c, "makimono_dana", [(21, y, z) for z in (8, 9, 10) for y in (y2, y2 + 1, y2 + 2)], "west")
    tana(c, "makimono_dana", [(17, y, z) for z in (9, 10) for y in (y2, y2 + 1, y2 + 2)], "east")
    c.set(19, y2, 10, "cartography_table"); c.set(19, y2 + 1, 10, P.furn("rousoku")[0]); c.loot(21, y2, 11, "ninkai:chests/kura", "barrel", "west"); mk.lamp(19, 9)
    ro = Room(c, 10, 5, 24, 6, y2, 4, P); ro.lamp(12, 5); ro.lamp(20, 5); ro.lamp(23, 6)
    c.set(10, y2, 5, P.furn("tansu")[0], facing="east"); c.set(10, y2 + 1, 5, P.furn("bonsai")[0])
    # 望楼へは廊下の梯子で上がる
    c.fill(14, y2, 6, 14, y2 + 3, 6, P.s("pillar", axis="y"))
    for y in range(y2, y3 + 1):
        if not c.solid(14, y, 6):
            c.set(14, y, 6, P["board"])
        c.set(15, y, 6, "ladder[facing=east]")
    c.air(t0 + 1, y3 + 1, u0 + 1, t1 - 1, y3 + 3, u1 - 1)
    c.set(17, y3 + 3, 8, "ninkai:hanshou"); c.set(18, y3 + 1, 6, "barrel[facing=up]"); c.set(18, y3 + 2, 6, "ninkai:andon"); c.set(16, y3 + 1, 10, "ninkai:teshoku[lit=true]") if c.solid(16, y3, 10) else None
    c.set(17, y3 - 1, 8, P.furn("tsuri")[0])                          # 望楼の床下(屋根裏)の灯り
    c.npc(18, y3 + 1, 9, "guard", "south")
    # ================= 壇の上と裾
    yard.ki(c, 5, B, 15, "sakura", 3, 3, 31); yard.matsu(c, 29, B, 14, 5, 7, lean=(-1, 0))
    for x, z in ((5, 15), (29, 14)):
        c.set(x, B - 1, z, "grass_block")
    for x, z in ((4, 5), (30, 5), (4, 9), (30, 9)):
        c.set(x, B, z, "ninkai:roji_andon[facing=south,lit=true]")
    c.npc(15, 0, Z1 - 1, "guard", "south"); c.npc(19, 0, Z1 - 1, "guard", "south"); c.npc(9, B, 16, "sato_no_shinobi", "south")
    for x in range(2, 33):                                           # 石段の前と、裾の植え込み
        for z in range(18, Z1 + 1):
            if 13 < x < 21 and z >= 22:
                c.set(x, -1, z, "ninkai:shikiishi" if x in (14, 20) else "ninkai:ishidatami")
    for x in list(range(4, 12)) + list(range(23, 31)):
        if not c.solid(x, 0, 21) and hash01(x, 2, 21) < .7:
            c.set(x, 0, 21, P.furn("ume")[0] if hash01(x, 3, 21) < .3 else P.furn("shiba")[0])
    for x in (8, 26):
        yard.tourou(c, x, 0, 23, P)
    c.mark("anchor", 17, h + 1, d0 + 3)
    ochitsuki(c)
    c.meta.update(lot=(XL, Z0, XR, Z1), door=17, cuts=[H + 5, y2 + 4, y3 + 4], deco_doors=True, sealed=[(10, y2, 5, 24, y2 + 3, 11), (15, y3 + 1, 6, 19, y3 + 3, 10)],
                  eyes=[("day front", (17.5, 2.2, 50), (17.5, 11, 5)), ("day left", (-6, 3, 40), (17, 9, 4)), ("ekken", (17.5, h + 1.62, 12.4), (17.5, h + 1.4, 4)), ("night cliff", (4, 1.8, -1.2), (20, 8, -7)), ("night front", (17.5, 2.2, 58), (17.5, 17, 5)), ("night street", (17.5, 2.2, 100), (17.5, 18, 0)), ("day street", (17.5, 2.2, 100), (17.5, 18, 0)), ("shosai", (11.4, h + 1.62, 11.6), (9, h + .8, 5)), ("ima", (15.5, y2 + 1.62, 11.4), (11, y2 + .8, 9))])
    return c
