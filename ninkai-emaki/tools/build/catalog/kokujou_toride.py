"""黒縄衆の砦。空堀・土塁・丸太の杭で囲い、櫓門と物見櫓が見張る。段の上に組頭の館、庭に焚き火・稽古場・長屋・牢。外の野営と街道の縄門も。"""
from nkb import Canvas, Face, Room, S, gable, hip, irimoya, pal, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint

from .homura_machiya import base, ring
from .mura_ie import ALL, kamado, tawara
from .mura_soto import sugi

F = "kokujou"
K = "ninkai:"


def ji(x, z, seed=0):
    """踏み荒らされた地面"""
    q = vnoise(x * .27, seed, z * .27, 7) + hash01(x, 2, z + seed) * .34
    return K + "michi_tsuchi" if q > .52 else "coarse_dirt" if q > .3 else K + "tamajari" if q > .2 else "podzol"


def hei(c, x, y, z, role="camp_grunt", d="south", level=8, post=None):
    c.npc(x, y, z, role, d, faction=F, level=str(level), **({"post": post} if post else {}))


def kagari(c, x, y, z):
    for i in (0, 1):
        c.set(x, y + i, z, f"{K}kagaribi[part={i},lit=true]")


def nobori(c, x, y, z, d="south", kind="nobori_kokujou"):
    for i in (0, 1, 2):
        c.set(x, y + i, z, f"{K}{kind}[facing={d},part={i}]")


def yari(c, x, y, z, d):
    for i in (0, 1):
        c.set(x, y + i, z, f"{K}yari_kake[facing={d},part={i}]")


def makiwara(c, x, y, z):
    for i in (0, 1):
        c.set(x, y + i, z, f"{K}uchikomi[facing=east,part={i}]")


def monomi(c, cx, cz, y0, top, P, level=9, roof="yane_itabuki"):
    """物見櫓。四本の丸太に貫を渡し、縄梯子で上がる。板の胸壁と屋根。上に影走り"""
    r = 2
    for sx in (-r, r):
        for sz in (-r, r):
            c.fill(cx + sx, y0, cz + sz, cx + sx, top + 3, cz + sz, P.s("post", axis="y"))
    for y in range(y0 + 3, top, 4):
        for q in range(-r + 1, r):
            for s in (-r, r):
                c.set(cx + q, y, cz + s, P.s("post", axis="x")); c.set(cx + s, y, cz + q, P.s("post", axis="z"))
    c.fill(cx, y0, cz - 1, cx, top - 1, cz - 1, P.s("post", axis="y"))
    for x in range(-3, 4):
        for z in range(-3, 4):
            c.set(cx + x, top, cz + z, P["itanoma"], axis="x") if max(abs(x), abs(z)) < 3 or (x + z) % 2 else c.set(cx + x, top, cz + z, "spruce_planks")
            if max(abs(x), abs(z)) == 3:
                c.set(cx + x, top + 1, cz + z, K + ("shitamiita" if (x * 2 + z * 2) % 6 else "rankan"))
    for x in (-3, 3):                                                # 腕木
        for z in (-r, r):
            c.set(cx + x, top - 1, cz + z, P.s("post", axis="x")); c.set(cx + z, top - 1, cz + x, P.s("post", axis="z"))
    for sx in (-r, r):
        for sz in (-r, r):
            c.fill(cx + sx, top, cz + sz, cx + sx, top + 3, cz + sz, P.s("post", axis="y"))
    for q in range(-r, r + 1):
        for s in (-r, r):
            c.set(cx + q, top + 4, cz + s, P.s("post", axis="x")); c.set(cx + s, top + 4, cz + q, P.s("post", axis="z")) if abs(q) < r else None
    c.fill(cx - 1, top + 4, cz, cx + 1, top + 4, cz, P.s("post", axis="x"))
    hip((cx - 4, cz - 4, cx + 4, cz + 4), top + 5, "LLSS").place(c, roof)
    for y in range(y0, top + 1):                                     # 縄梯子
        c.set(cx, y, cz, K + "nawabashigo[facing=south]")
    c.set(cx, top, cz - 1, P.s("pillar", axis="x"))
    c.set(cx, top + 3, cz, K + "chouchin_kokujou[face=ceiling,facing=south,lit=true]")
    hei(c, cx + 1, top + 1, cz + 1, "camp_scout", "south", level, "watch")


# ---------------------------------------------------------------- 砦
@blueprint("kokujou/toride", roles=["toride"], clear=True)
def toride():
    c = Canvas(seed=301)
    P = pal("nouson", walls="ara", roof="yane_sumi", stone="nozura")
    W, D, m = 49, 49, 24
    G = D - 5                                                        # 南の杭の線 (z)
    edge = lambda x, z: min(x, W - 1 - x, z, D - 1 - z)
    road = lambda x: abs(x - m) <= 2
    # --- 空堀・土塁・杭
    for x in range(W):
        for z in range(D):
            e = edge(x, z)
            gate = road(x) and z >= D - 7
            if e == 0:
                c.set(x, -1, z, ji(x, z, 3) if hash01(x, 1, z) < .55 else "grass_block")
            elif e <= 3:
                y = -1 - e                                           # 堀の底は外から斜めに下りる
                for k in range(y, 0):
                    c.set(x, k, z, "air")
                c.set(x, y - 1, z, "coarse_dirt" if hash01(x, 3, z) < .5 else "ninkai:michi_tsuchi" if hash01(x, 3, z) < .75 else "podzol")
                if e == 3 and not gate and hash01(x, 5, z) < .34:
                    c.set(x, y, z, K + "kui_saki")
                if gate:                                             # 堀に渡した丸太橋
                    c.set(x, -1, z, "spruce_log[axis=x]" if z % 2 else "stripped_spruce_log[axis=x]")
                    if x in (m - 2, m + 2) and e == 2:
                        for k in range(y - 1, -1):
                            c.set(x, k, z, K + "futobashira")
            elif e == 4 and not gate:
                for k in range(-5, 0):
                    c.set(x, k, z, P["stone"])
                a = x if z in (4, D - 5) else z
                for k in range(0, 5):
                    c.set(x, k, z, K + ("kui_nawa" if k == 2 else "kui"))
                hi = 3 if a % 4 == 2 else 4                          # 矢狭間のように、四本に一つ低い
                c.set(x, hi, z, K + "kui_saki")
                if hi == 3:
                    c.set(x, 4, z, None)
            elif e in (5, 6) and not gate:
                ew = x in (5, 6, W - 6, W - 7) and 5 < z < D - 6
                for k in range(-1, 3):
                    c.set(x, k, z, "dirt")
                if e == 6:
                    for k in range(0, 3):
                        c.set(x, k, z, "spruce_log[axis=%s]" % ("z" if ew and z not in (6, D - 7) else "x"))
                else:
                    c.set(x, 2, z, ji(x, z, 9))
            else:
                c.set(x, -1, z, ji(x, z))
    for x in (4, W - 5):                                             # 隅の杭は一段高い
        for z in (4, D - 5):
            c.fill(x, 0, z, x, 5, z, K + "kui"); c.set(x, 6, z, K + "kui_saki")
    for a in range(3, W - 3):                                        # 外の逆茂木
        if a % 7 < 4:
            c.set(a, 0, 0, K + "sakamogi[facing=north]") if hash01(a, 1, 1) < .8 else None
            if abs(a - m) > 5:
                c.set(a, 0, D - 1, K + "sakamogi[facing=south]")
            c.set(0, 0, a, K + "sakamogi[facing=west]") if hash01(a, 2, 1) < .8 else None
            c.set(W - 1, 0, a, K + "sakamogi[facing=east]") if hash01(a, 3, 1) < .8 else None
    # --- 櫓門
    for x in (m - 3, m + 3):
        for z in (G - 2, G - 1, G):
            c.fill(x, -1, z, x, 2, z, P["stone"])
        for z in (G - 2, G):
            c.set(x, -1, z, P["stone"]); c.fill(x, 0, z, x, 5, z, K + "futobashira")
        c.fill(x, 3, G - 1, x, 5, G - 1, K + "shitamiita")
    c.fill(m - 2, -1, G - 2, m + 2, -1, G, K + "ishidatami")
    for z in (G - 2, G):
        c.fill(m - 2, 5, z, m + 2, 5, z, P.s("pillar", axis="x"))
    y1 = 6                                                           # 櫓の床
    for x in range(m - 5, m + 6):
        for z in range(G - 3, G + 2):
            c.set(x, y1, z, "spruce_planks" if x in (m - 5, m + 5) or z in (G - 3, G + 1) else P["itanoma"], **({} if x in (m - 5, m + 5) or z in (G - 3, G + 1) else {"axis": "x"}))
    for x in range(m - 5, m + 6, 2):                                 # 床下の腕木
        c.set(x, y1 - 1, G + 1, P.s("post", axis="z")) if abs(x - m) != 3 or True else None
        c.set(x, y1 - 1, G - 3, P.s("post", axis="z"))
    for x in range(m - 5, m + 6):
        for z in range(G - 3, G + 2):
            if x in (m - 5, m + 5) or z in (G - 3, G + 1):
                if z == G - 3 and abs(x - m) <= 3:
                    c.set(x, y1 + 1, z, K + "rankan")
                else:
                    c.set(x, y1 + 1, z, K + "kui_saki" if (x + z) % 3 == 0 else K + "shitamiita")
    for x in (m - 5, m, m + 5):
        for z in (G - 3, G + 1):
            if x != m:
                c.fill(x, y1 + 1, z, x, y1 + 4, z, P.s("post", axis="y"))
    for z in (G - 3, G + 1):
        c.fill(m - 5, y1 + 4, z, m + 5, y1 + 4, z, P.s("pillar", axis="x"))
    for x in (m - 5, m, m + 5):
        c.fill(x, y1 + 4, G - 2, x, y1 + 4, G, P.s("pillar", axis="z"))
    gable((m - 7, G - 5, m + 7, G + 3), y1 + 5, "LLSS", "x").place(c, "yane_itabuki")
    gr = [(x, z) for x in (m - 5, m + 5) for z in range(G - 3, G + 2)]
    for x, z in gr:
        for y in range(y1 + 5, y1 + 8):
            if not c.solid(x, y, z) and abs(z - (G - 1)) <= 2 - (y - y1 - 5):
                c.set(x, y, z, P["siding"])
    for s in (-1, 1):                                                # 内へ開いた扉
        for z in (G - 3, G - 2, G - 1):
            for y in range(0, 4):
                c.set(m + s * 2, y, z, K + "monpi", facing="west" if s > 0 else "east")
        for y in range(3, y1 + 1):                                   # 土塁の上から櫓へ
            c.set(m + s * 4, y, G - 2, K + "nawabashigo[facing=north]")
            if y < y1:
                c.set(m + s * 4, y, G - 1, P.s("post", axis="y"))
    for x in range(m - 2, m + 3):
        c.set(x, 4, G, K + "kuronawa[facing=south]")
    c.set(m, 4, G - 2, K + "chouchin_dai_kokujou[face=ceiling,facing=south,lit=true]")
    for x in (m - 3, m + 3):
        c.set(x, y1 - 1, G + 1, P.s("pillar", axis="z")); c.set(x, y1 - 2, G + 1, K + "chouchin_kokujou[face=ceiling,facing=south,lit=true]")
    for x in range(m - 4, m + 5):                                    # 櫓の胸に陣幕
        c.set(x, y1 + 3, G + 1, K + ("jinmaku_mon" if (x - m) % 4 == 0 else "jinmaku_ue") + "[facing=south]")
    hei(c, m - 1, y1 + 1, G, "camp_scout", "south", 9, "watch"); hei(c, m + 2, y1 + 1, G, "camp_grunt", "south", 8, "watch")
    hei(c, m - 1, 0, G - 5, "camp_grunt", "south", 8, "watch"); hei(c, m + 1, 0, G - 5, "camp_grunt", "south", 8, "watch")
    for s in (-1, 1):
        kagari(c, m + s * 4, 0, D - 1); nobori(c, m + s * 6, 3, G - 1); nobori(c, m + s * 10, 3, G - 1)
    # --- 段と石段
    T0, T1, ty = 10, W - 11, 3
    yard.ishigaki(c, T0, 7, T1, 19, -1, ty, P, sides=("south", "east", "west"), core="dirt", top=K + "michi_tsuchi")
    for x in range(T0, T1 + 1):
        for z in range(7, 20):
            c.set(x, ty, z, K + "shikiishi" if z == 19 or x in (T0, T1) else ji(x, z, 5))
    yard.steps(c, "south", m - 2, m + 2, 20, ty, 4, P, material=K + "ishigaki")
    for x in range(T0, T1 + 1):                                      # 段の縁。陣幕と幟
        if abs(x - m) > 3:
            q = abs(x - m)
            c.set(x, ty + 1, 19, K + "jinmaku[facing=south]") if q >= 6 else c.set(x, ty + 1, 19, K + "rankan")
            if q >= 6:
                c.set(x, ty + 2, 19, K + ("jinmaku_mon" if q % 4 == 0 else "jinmaku_ue") + "[facing=south]")
    for z in range(8, 19):
        for x in (T0, T1):
            c.set(x, ty + 1, z, K + "rankan")
    # --- 組頭の館
    a0, a1, d0, d1, fy = 15, 33, 8, 15, ty + 1
    c.fill(a0, fy, d0, a1, fy, d1, P["stone"]); c.fill(a0 + 1, fy, d0 + 1, a1 - 1, fy, d1 - 1, P["itanoma"], axis="x")
    f = Face(c, "south", a0, a1, d1, P)
    f.draw(fy + 5, ["=" * 19, "|hhhh|hhhhhhh|hhhh|", "|BRRB|       |BRRB|", "|BBBB|       |BBBB|", "|BBBB|       |BBBB|"])
    Face(c, "north", a0, a1, d0, P).draw(fy + 5, ["=" * 19, "|hhhh|hhhhhhh|hhhh|", "|BRRB|BBBBBBB|BRRB|", "|BBBB|BBBBBBB|BBBB|", "|BBBB|BBBBBBB|BBBB|"])
    for o, at in (("east", a1), ("west", a0)):
        Face(c, o, d0, d1, at, P).draw(fy + 5, ["=" * 8, "|hhhhhh|", "|BRRRRB|", "|BBBBBB|", "|BBBBBB|"])
    tri = []
    r = irimoya((a0 - 2, d0 - 2, a1 + 2, d1 + 2), fy + 5, "LLSSSS", "x", 3, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(a0, d0, a1, d1), fy + 6, P["siding"])
    c.air(a0 + 1, fy + 1, d0 + 1, a1 - 1, fy + 4, d1 - 1); c.fill(a0 + 1, fy + 5, d0 + 1, a1 - 1, fy + 5, d1 - 1, P["ceiling"])
    for x in (a0 + 5, a1 - 5):
        c.fill(x, fy + 1, d0 + 1, x, fy + 4, d0 + 1, P.s("pillar", axis="y")); c.fill(x, fy + 4, d0 + 1, x, fy + 4, d1 - 1, P.s("pillar", axis="z"))
    for x in range(m - 3, m + 4):                                    # 開いた正面に黒幕を絞り、縄を張る
        c.set(x, fy + 3, d1, K + ("jinmaku_mon" if x == m else "jinmaku_ue") + "[facing=south]")
        c.set(x, fy, d1 + 1, K + "shikiishi_slab[type=bottom]")
    f.posts((0, 5, 13, 18), fy, fy + 3, d=2, role="post"); f.beam(0, 18, fy + 4, d=2)
    for u in range(6, 13):
        f.set(u, fy + 3, K + "kuronawa", 2, facing="out")
    f.lanterns((2, 16), fy + 3, d=2)
    for x in (a0 + 2, a1 - 2):
        c.set(x, fy + 3, d1 + 2, K + "chouchin_dai_kokujou[face=ceiling,facing=south,lit=true]")
    h = fy + 1
    c.set(m, h, 11, K + "ezu_dai[facing=south]"); c.set(m + 1, h, 11, K + "ezu_dai[facing=south]"); c.set(m - 1, h, 11, K + "ezu_dai[facing=south]")
    for x, z, d in ((m, 9, "south"), (m - 3, 10, "east"), (m - 3, 12, "east"), (m + 3, 10, "west"), (m + 3, 12, "west")):
        c.set(x, h, z, K + f"shougi[facing={d}]")
    for x in (m - 2, m + 2):
        c.set(x, h, 11, K + "shokudai[lit=true]")                    # 絵図を照らす燭台
        nobori(c, x, h, 9, "south", "umajirushi")
    for x in range(m - 1, m + 2):                                    # 背の壁に陣幕
        c.set(x, h + 2, 9, K + ("jinmaku_mon" if x == m else "jinmaku_ue") + "[facing=south]") if x != m else c.set(x, h + 3, 9, K + "jinmaku_mon[facing=south]")
    c.loot(a1 - 1, h, 9, K + "chests/kokujou_takara", "chest", "south"); c.set(a1 - 2, h, 9, K + "gusoku_bitsu[facing=south]"); c.set(a1 - 1, h, 10, K + "gusoku_bitsu[facing=west]"); c.set(a1 - 1, h, 12, K + "shokudai[lit=true]")
    c.set(a1 - 1, h, 14, K + "makimono_dana[facing=west]"); c.set(a1 - 1, h, 13, K + "makimono_dana[facing=west]")
    c.fill(a0 + 1, h, 9, a0 + 2, h, 10, "white_wool"); c.set(a0 + 1, h + 1, 10, "black_carpet"); c.set(a0 + 2, h + 1, 10, "black_carpet"); c.set(a0 + 1, h, 12, "barrel[facing=east]"); c.set(a0 + 1, h + 1, 12, K + "teshoku[lit=true]"); c.set(a0 + 1, h, 13, K + "gusoku_bitsu[facing=east]"); c.set(a0 + 4, h, 9, K + "shokudai[lit=true]")
    yari(c, a0 + 3, h, 14, "north"); yari(c, a1 - 3, h, 14, "north")
    for x in (m - 6, m + 6):
        c.set(x, h + 4, 12, P.s("post", axis="x")); c.set(x, h + 3, 12, K + "chouchin_kokujou[face=ceiling,facing=south,lit=true]")
    hei(c, m, h, 10, "camp_captain", "south", 14, "watch"); hei(c, m - 4, h, 13, "camp_caster", "south", 10, "watch"); hei(c, m + 5, ty + 1, 17, "camp_brute", "south", 11, "watch")
    kagari(c, m - 5, ty + 1, 18); kagari(c, m + 5, ty + 1, 18); nobori(c, T0 + 2, ty + 1, 17); nobori(c, T1 - 2, ty + 1, 17)
    # --- 焚き火の庭
    fx, fz = m, 31
    for x in range(fx - 1, fx + 2):
        for z in range(fz - 1, fz + 2):
            c.set(x, -1, z, K + "tamajari")
    c.set(fx, -1, fz, P["stone"]); c.set(fx, 0, fz, K + "takibi[lit=true]")
    for dx, dz, role, lv in ((2, 1, "camp_grunt", 8), (-2, 1, "camp_grunt", 8), (1, -2, "camp_grunt", 8), (-2, -2, "camp_brute", 10)):
        hei(c, fx + dx, 0, fz + dz, role, "south", lv, "fire")
    for x, z in ((m - 7, 25), (m + 6, 25), (m - 6, 38)):
        kagari(c, x, 0, z)
    # --- 右: 陣小屋(長屋)
    b0, b1, z0, z1 = 33, 39, 24, 36
    base(c, b0, z0, b1, z1, P, (b0 + 1, z0 + 1, b1 - 1, z1 - 1))
    g = Face(c, "west", z0, z1, b0, P)
    g.draw(3, ["=" * 13, "|BB|  |RRRRB|", "|BB|  |BBBBB|", "|BB|  |BBBBB|"])
    Face(c, "east", z0, z1, b1, P).draw(3, ["=" * 13, "|BBBB|BB|BBB|", "|BBBB|BB|BBB|", "|BBBB|BB|BBB|"])
    for o, at in (("north", z0), ("south", z1)):
        Face(c, o, b0, b1, at, P).draw(3, ["=======", "|BRRRB|", "|BBBBB|", "|BBBBB|"])
    br = gable((b0 - 2, z0 - 2, b1 + 2, z1 + 2), 4, "LLLLS", "z").place(c, "yane_itabuki")
    br.gable_wall(c, ring(b0, z0, b1, z1), 4, P["siding"]); c.air(b0 + 1, 0, z0 + 1, b1 - 1, 3, z1 - 1)
    for z in (z0 + 4, z0 + 8):
        c.fill(b0 + 1, 3, z, b1 - 1, 3, z, P.s("pillar", axis="x"))
    for i, z in enumerate((z0 + 1, z0 + 3, z0 + 5, z0 + 7, z0 + 9)):        # 藁の寝床
        c.fill(b1 - 2, 0, z, b1 - 1, 0, z, K + "warataba[axis=x]"); c.set(b1 - 1, 1, z, "white_carpet"); c.set(b1 - 2, 1, z, "black_carpet" if i % 2 else "gray_carpet")
    c.loot(b0 + 1, 0, z0 + 1, K + "chests/kokujou_hei", "barrel", "south"); c.set(b0 + 1, 0, z0 + 2, K + "gusoku_bitsu[facing=east]"); yari(c, b0 + 1, 0, z0 + 9, "east"); c.set(b0 + 1, 0, z1 - 1, K + "mizugame[facing=north]"); c.set(b0 + 2, 0, z1 - 1, K + "oke[facing=north]")
    c.loot(b1 - 1, 0, z1 - 1, K + "chests/kokujou_hei", "barrel", "north"); c.set(b0 + 3, 2, z0 + 4, P.furn("tsuri")[0]); c.set(b0 + 3, 2, z0 + 8, P.furn("tsuri")[0])
    hei(c, b0 + 3, 0, z0 + 2, "camp_grunt", "west", 8, "sleep"); hei(c, b0 + 3, 0, z0 + 7, "camp_caster", "west", 9, "sleep")
    for z in (z0 + 7, z0 + 9):
        c.set(b0 - 1, 0, z, "barrel[facing=up]")
    c.set(b0 - 1, 1, z0 + 7, K + "oke[facing=west]"); tawara(c, b0 - 1, z1 - 2, "x", n=2)
    # 炊事場: 小屋の南に差し掛け
    kamado(c, 31, 0, 24, "south", 1); c.set(30, 0, 24, "barrel[facing=up]"); c.set(30, 1, 24, "flower_pot")
    # --- 左: 稽古場
    for z in range(24, 32):
        c.set(18, 0, z, K + "mogari_saki[facing=east]") if z not in (27, 28) else None
    for x, z in ((10, 25), (12, 27), (10, 29)):
        makiwara(c, x, 0, z)
    [c.set(x, 0, 24, K + "mato[facing=south]") for x in (11, 13, 15)]
    yari(c, 9, 0, 27, "east"); yari(c, 9, 0, 31, "east")
    c.set(16, 0, 31, K + "tate_ita[facing=west]"); c.set(17, 0, 31, K + "tate_ita[facing=west]")
    hei(c, 14, 0, 28, "camp_brute", "west", 10, "patrol"); c.npc(15, 0, 29, "mokujin", "south")
    # --- 左奥の手前: 物置と牢
    s0, s1, q0, q1 = 9, 15, 34, 39
    base(c, s0, q0, s1, q1, P, (s0 + 1, q0 + 1, s1 - 1, q1 - 1))
    e = Face(c, "east", q0, q1, s1, P)
    e.draw(3, ["======", "|BBBB|", "|K  B|", "|B  B|"])
    Face(c, "west", q0, q1, s0, P).draw(3, ["======", "|BBBB|", "|BBBB|", "|BBBB|"])
    for o, at in (("north", q0), ("south", q1)):
        Face(c, o, s0, s1, at, P).draw(3, ["=======", "|BBBBB|", "|BBBBB|", "|BBBBB|"])
    sr = gable((s0 - 1, q0 - 2, s1 + 2 - 1, q1 + 2), 4, "LLLLL"[:5], "x").place(c, "yane_itabuki"); sr.gable_wall(c, ring(s0, q0, s1, q1), 4, P["siding"])
    c.air(s0 + 1, 0, q0 + 1, s1 - 1, 3, q1 - 1)
    tawara(c, s0 + 1, q0 + 1, "x", n=3); tawara(c, s0 + 2, q0 + 1, "x", n=2); c.loot(s0 + 4, 0, q0 + 1, K + "chests/kokujou_hei", "barrel", "south"); c.set(s0 + 3, 0, q0 + 1, "barrel[facing=south]"); c.set(s0 + 3, 1, q0 + 1, "barrel[facing=up]"); c.set(s0 + 1, 0, q1 - 1, K + "gusoku_bitsu[facing=north]"); c.set(s0 + 2, 0, q1 - 1, "barrel[facing=north]")
    c.set(s0 + 3, 2, q0 + 2, P.furn("tsuri")[0]); c.set(s0 + 3, 3, q0 + 2, P.s("post", axis="x"))
    # 牢: 丸太の格子の檻
    j0, j1, k0, k1 = 17, 20, 35, 38
    for x in range(j0, j1 + 1):
        for z in range(k0, k1 + 1):
            c.set(x, -1, z, K + "warataba[axis=x]" if hash01(x, 6, z) < .5 else K + "michi_tsuchi")
            side = "south" if z == k1 else "north" if z == k0 else "east" if x == j1 else "west" if x == j0 else None
            corner = x in (j0, j1) and z in (k0, k1)
            for y in (0, 1):
                if corner:
                    c.set(x, y, z, P.s("post", axis="y"))
                elif side and not (side == "north" and x == j0 + 1):
                    c.set(x, y, z, K + f"ori[facing={side}]")
            c.set(x, 2, z, P.s("post", axis="x") if z in (k0, k1) or x in (j0, j1) else "spruce_slab[type=bottom]")
    c.set(j0 + 2, 0, k0 + 2, K + "oke[facing=west]"); hei(c, j0 + 1, 0, k0 - 2, "camp_grunt", "north", 8, "watch")
    # --- 物見櫓と土塁の上の見回り、上がり口
    monomi(c, 6, D - 7, 3, 12, P); monomi(c, W - 7, 6, 3, 15, P, 10); monomi(c, W - 7, D - 7, 3, 10, P)
    yard.steps(c, "east", 20, 22, 7, 2, 3, P, material=K + "ishigaki"); yard.steps(c, "west", 21, 23, W - 8, 2, 3, P, material=K + "ishigaki"); yard.steps(c, "north", 28, 30, G - 3, 2, 3, P, material=K + "ishigaki")
    hei(c, 5, 3, 22, "camp_grunt", "west", 8, "patrol"); hei(c, W - 6, 3, 30, "camp_grunt", "east", 8, "patrol"); hei(c, 26, 3, 5, "camp_scout", "north", 9, "patrol")
    for x, z in ((5, 15), (W - 6, 18), (15, 5), (34, 5), (11, D - 6), (37, D - 6), (5, 32)):
        c.set(x, 3, z, K + "tate_ita[facing=%s]" % ("west" if x == 5 else "east" if x == W - 6 else "north" if z == 5 else "south"))
    nobori(c, 5, 3, 12, "west"); nobori(c, 5, 3, 28, "west"); nobori(c, W - 6, 3, 14, "east"); nobori(c, W - 6, 3, 26, "east"); nobori(c, 20, 3, 5, "north"); nobori(c, 30, 3, 5, "north")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=m, cuts=[4, 9], sealed=[(a0 + 1, fy + 6, d0 + 1, a1 - 1, fy + 14, d1 - 1), (b0 + 1, 4, z0 + 1, b1 - 1, 10, z1 - 1), (s0 + 1, 4, q0 + 1, s1 - 1, 9, q1 - 1), (m - 4, y1 + 5, G - 2, m + 4, y1 + 10, G), (j0 + 1, 0, k0 + 1, j1 - 1, 1, k1 - 1)],
                  eyes=[("day mon", (31, 2.4, 63), (23.5, 4.6, 44)), ("day ue", (70, 40, 78), (24, 0, 24)), ("night mon", (19, 1.8, 58), (25, 4.4, 44)), ("day niwa", (27.5, 1.8, 40), (23, 5.4, 14)), ("night niwa", (17.5, 2.2, 36.5), (27, 3.4, 20)),
                        ("yakata", (28.5, h + 1.7, 14.2), (22, h + .8, 9)), ("naga", (34.4, 1.7, 34.6), (37, .6, 26)), ("day keiko", (18.5, 3, 34), (10, .8, 25))])
    return c


# ---------------------------------------------------------------- 街道と外の見張り
Q = pal("nouson", walls="ara", roof="yane_itabuki", stone="nozura")


@blueprint("kokujou/nawa_mon", foundation="none", clear=False)
def nawa_mon():
    """縄張りの門。街道をまたぐ二本の丸太に黒縄。「ここから先は黒縄の地」"""
    c = Canvas(seed=311)
    for s in (-1, 1):
        x = 4 * s
        c.set(x, -1, 0, Q["stone"]); c.fill(x, 0, 0, x, 6, 0, K + "futobashira"); c.set(x, 7, 0, K + "kui_saki")
        c.set(x + s, 0, 0, K + "kui_saki"); c.set(x + s, 5, 0, Q.s("post", axis="x")); c.set(x + s, 4, 0, K + "chouchin_kokujou[face=ceiling,facing=south,lit=true]")
        for z in (-1, 1):
            c.set(x, 0, z, K + "kui_saki")
    c.fill(-3, 5, 0, 3, 5, 0, Q.s("post", axis="x"))
    for x in range(-3, 4):
        c.set(x, 4, 0, K + "kuronawa[facing=south]")
    for i in (0, 1, 2):
        c.set(6, i, 1, K + f"nobori_kokujou[facing=south,part={i}]")
    c.set(-6, 0, 1, K + "sakamogi[facing=south]"); c.set(-7, 0, 1, K + "sakamogi[facing=south]")
    c.meta.update(lot=(-7, -1, 7, 1), door=7, eyes=[("day", (-4, 1.7, 12), (0, 3.4, 0))])
    return c


def small(name, *cells, **meta):
    def g():
        c = Canvas()
        for x, y, z, s in cells:
            c.set(x, y, z, s)
        return c
    return blueprint("kokujou/" + name, foundation="none", **meta)(g)


small("michi_nobori", *((0, i, 0, K + f"nobori_kokujou[facing=south,part={i}]") for i in range(3)))
small("michi_kagari", *((0, i, 0, K + f"kagaribi[part={i},lit=true]") for i in range(2)))
small("michi_sakamogi", *((x, 0, 0, K + "sakamogi[facing=south]") for x in range(3)))
small("michi_kui", (0, 0, 0, K + "kui"), (0, 1, 0, K + "kui_saki"), (1, 0, 0, K + "kui_saki"))
small("michi_kirikabu", (0, 0, 0, "stripped_spruce_log[axis=y]"), (1, 0, 0, "spruce_log[axis=x]"))
small("michi_maruta", (0, 0, 0, "spruce_log[axis=x]"), (1, 0, 0, "spruce_log[axis=x]"), (2, 0, 0, "stripped_spruce_log[axis=x]"), (0, 0, 1, "spruce_log[axis=x]"), (1, 0, 1, "spruce_log[axis=x]"), (1, 1, 0, "spruce_log[axis=x]"))


@blueprint("kokujou/makuba", roles=["yaei"], clear=True)
def makuba():
    """幕場。陣幕を三方に張った野営。焚き火を囲んで三人、端に俵と槍"""
    c = Canvas(seed=312)
    n = 5                                                            # 真ん中
    for x in range(11):
        for z in range(11):
            c.set(x, -1, z, K + "tamajari" if abs(x - n) <= 1 and abs(z - n) <= 1 else ji(x, z, 21))
    c.set(n, -1, n, Q["stone"]); c.set(n, 0, n, K + "takibi[lit=true]")
    for a in range(11):
        t = "jinmaku_mon" if a % 4 == 1 else "jinmaku_ue"
        c.set(a, 0, 0, K + "jinmaku[facing=south]"); c.set(a, 1, 0, K + f"{t}[facing=south]")
        if 0 < a < 9:
            c.set(0, 0, a, K + "jinmaku[facing=east]"); c.set(0, 1, a, K + f"{t}[facing=east]")
            c.set(10, 0, a, K + "jinmaku[facing=west]"); c.set(10, 1, a, K + f"{t}[facing=west]")
    for x in (0, 10):
        for z in (0, 9):
            c.fill(x, 0, z, x, 2, z, K + "hashira[axis=y]")
    c.set(1, 0, 1, K + "komedawara[axis=y]"); c.set(2, 0, 1, K + "gusoku_bitsu[facing=south]"); c.set(9, 0, 1, "barrel[facing=up]"); c.loot(9, 1, 1, K + "chests/kokujou_hei", "barrel", "south"); yari(c, 7, 0, 1, "south")
    nobori(c, 10, 0, 10); kagari(c, 0, 0, 10)
    for dx, dz, role, lv in ((2, 1, "camp_grunt", 7), (-2, 1, "camp_grunt", 7), (0, -2, "camp_caster", 8)):
        hei(c, n + dx, 0, n + dz, role, "south", lv, "fire")
    c.meta.update(lot=(0, 0, 10, 10), door=5, eyes=[("day", (12, 3.4, 18), (5, .6, 4)), ("night", (3, 1.8, 15), (6, .8, 3))])
    return c


@blueprint("kokujou/mihari", roles=["yaei"], clear=True)
def mihari():
    """外の見張り台。岩場に立てた低い櫓と、盾の陰の番"""
    c = Canvas(seed=313)
    for x in range(9):
        for z in range(9):
            c.set(x, -1, z, ji(x, z, 23))
    for x in range(1, 8):                                            # 岩と土の壇
        for z in range(1, 8):
            e = min(x - 1, 7 - x, z - 1, 7 - z)
            for y in range(0, 1 + (e > 0)):
                c.set(x, y, z, "cobblestone" if e else Q["stone"])
            if e > 0:
                c.set(x, 1, z, ji(x, z, 25))
    c.set(4, 0, 8, K + "ishigaki_stairs[facing=north,half=bottom,shape=straight]"); c.set(4, 1, 7, K + "ishigaki_stairs[facing=north,half=bottom,shape=straight]"); c.set(4, 0, 7, Q["stone"])
    monomi(c, 4, 4, 2, 7, Q, 8)
    for x in (1, 7):
        c.set(x, 1, 7, K + "tate_ita[facing=south]"); c.set(x, 1, 1, K + "tate_ita[facing=north]")
    c.set(0, 0, 2, "barrel[facing=up]"); kagari(c, 8, 0, 8); nobori(c, 0, 0, 8)
    hei(c, 6, 0, 8, "camp_grunt", "south", 7, "watch")
    c.meta.update(lot=(0, 0, 8, 8), door=4, eyes=[("day", (15, 5, 19), (4, 5, 4))])
    return c
