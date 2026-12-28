"""焔ノ里の公の建物と住まい。任務所・道場・宿・長屋・小さな家々。正面はどれも南。"""
from nkb import Canvas, Face, Room, S, gable, hip, irimoya, merge, pal, skirt, yard
from nkb.catalog import blueprint
from nkb.connect import ochitsuki

from .homura_machiya import base, ring
from .homura_mise import dai, tana

ALL = ("south", "east", "north", "west")
SHU, NEMAKI = "ninkai:futobashira_shu", "ninkai:futobashira_nemaki"


def stair(c, cells, y, d, P, floor):
    """二階へ上る箱階段。floor=二階の床の段。頭の当たる床を抜く"""
    yard.hakokaidan(c, cells, y, d, P)
    for x, z in cells[1:-1]:
        c.set(x, floor, z, "air")
    x, z = cells[-1]
    c.set(x, floor, z, S("spruce_stairs", facing=d, half="bottom", shape="straight"))


@blueprint("homura/ninmusho", roles=["ninmu"])
def ninmusho():
    """任務所「烽火亭」。朱の柱に海鼠壁の二階家。軒下に任務の札、土間の奥に受付と巻物の壁、二階は作戦の間"""
    c = Canvas(seed=81)
    P = pal("homura", accent="red", stone="kirikomi")
    X, D = 14, 11
    base(c, 0, 0, X, D, P, (1, 1, X - 1, D - 1))
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["===============", "|hhh|     |hhh|", "|KKK|     |KKK|", "|KKK|     |KKK|", "|nnn|     |nnn|"])
    f.door(5, 0, 5, open=(1, 2, 3))
    for u in (0, 4, 10, 14):                                       # 表の柱は朱。根巻を付ける
        f.set(u, 0, NEMAKI); f.rect(u, 1, u, 3, SHU)
    for o, a1, at in (("north", X, 0), ("east", D, X), ("west", D, 0)):
        g = Face(c, o, 0, a1, at, P)
        m = g.n - 2
        k = m // 2
        g.draw(4, ["=" * g.n, "|" + "h" * m + "|", "|" + ("w" * k + "w" * (m - k)) + "|", "|" + "n" * m + "|", "|" + "o" * m + "|"])
        for u in range(3, g.n - 3, 4):
            g.set(u, 2, P.s("renji", facing="out", lit=True)); g.set(u + 1, 2, P.s("renji", facing="out", lit=True))
        for u in range(4, g.n - 2, 5):
            g.rect(u + 1, 0, u + 1, 3, P.s("pillar", axis="y"))
    skirt((-3, -3, X + 3, D + 3), 4, 4, "LLLL", ALL).place(c, P["roof"])
    # 二階(1マス引っ込む)。正面に里の紋、両脇は明かり障子と高欄
    for o, a1, at in (("south", X - 1, D - 1), ("north", X - 1, 1), ("east", D - 1, X - 1), ("west", D - 1, 1)):
        g = Face(c, o, 1, a1, at, P)
        if o == "south":
            g.draw(9, ["=============", "|hh|ppppp|hh|", "|SS|ppppp|SS|", "|SS|ppppp|SS|", "|bb|ppppp|bb|"])
            for u in (0, 3, 9, 12):
                g.rect(u, 5, u, 8, SHU)
            g.mon(6, 7)
        else:
            m = g.n - 2
            g.draw(9, ["=" * g.n, "|" + "h" * m + "|", "|" + "wKKw".center(m, "w") + "|", "|" + "w" * m + "|", "|" + "B" * m + "|"])
        g.kumimono(0, g.n - 1, 9, every=2, red=True)
    tri = []
    r = irimoya((-2, -2, X + 2, D + 2), 9, "LLLLSS", "x", 4, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(1, 1, X - 1, D - 1), 10, P["wall"])
    # 軒先: 大暖簾と提灯、任務の札掛け、待つ人の縁台
    f.beam(0, X, 3, d=1, type="top")
    f.posts((0, 4, 10, 14), 0, 2, d=3, role="post")
    f.beam(0, X, 3, d=3, type="bottom")
    for u in range(5, 10):
        f.set(u, 2, P.s("noren", facing="out"), 1)
    f.lanterns((1, 3, 5, 9, 11, 13), 2, d=3)
    f.set(7, 2, "ninkai:chouchin_dai_homura[face=ceiling,lit=true]", 3, facing="out")
    for u in (1, 2, 3):
        f.set(u, 0, "ninkai:emakake", 2, facing="out")
    yard.endai(c, "south", 11, 13, D + 2, P)
    for x in (4, 10):
        for i, k in enumerate(P.furn("kagaribi")):
            c.set(x, i, D + 5, k)
    # --- 一階: 土間、受付の台、巻物の壁、階段
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(1, 4, 1, X - 1, 4, D - 1, P["itanoma"], axis="x")
    for x in (4, 10):                                              # 土間の柱と梁
        c.set(x, 0, 6, NEMAKI); c.fill(x, 1, 6, x, 3, 6, SHU)
    c.fill(1, 3, 6, X - 1, 3, 6, P.s("beam", axis="x"), only="empty")
    c.fill(1, -1, 1, 7, -1, 3, P["itanoma"], axis="x")
    tana(c, "makimono_dana", [(x, y, 1) for x in range(1, 8) for y in range(0, 4)], "south")
    dai(c, range(2, 8), 4, "red")
    c.set(3, 1, 4, "ninkai:andon"); c.set(6, 1, 4, "ninkai:teshoku[lit=true]")
    c.fill(8, 0, 3, 8, 1, 4, P["board"]); c.fill(8, 2, 3, 8, 3, 4, P["wall"]); c.set(8, 0, 4, P.s("pillar", axis="y")); c.fill(8, 1, 4, 8, 3, 4, P.s("pillar", axis="y"))
    c.npc(5, 0, 3, "ninmu_uke", "south"); c.npc(3, 0, 2, "villager", "south")
    for x in range(8, 13):                                         # 階段の裏は納戸
        c.fill(x, 0, 1, x, 3, 1, P["siding"])
    stair(c, [(12, 2), (11, 2), (10, 2), (9, 2), (8, 2)], 0, "west", P, 4)
    c.fill(9, 0, 3, 11, 0, 3, "barrel[facing=south]"); c.set(9, 1, 3, P.furn("bonsai")[0]); c.set(11, 1, 3, P.furn("tsubo")[0])
    do = Room(c, 1, 7, X - 1, D - 1, 0, 4, P)                      # 待合: 壁に絵図と札、長床几
    do.along("west", ["cartography_table", ["tansu", "ikebana"], None])
    do.along("east", [None, "ninkai:makimono_dana[facing=west]", ["ninkai:makimono_dana[facing=west]", "ninkai:andon_maru"]])
    for x in (5, 6, 8, 9):
        do.put(x, 8, S("spruce_trapdoor[half=top,open=false,facing=north]"))
    for x, z in ((2, 5), (7, 9), (12, 7)):
        c.set(x, 3, z, P.furn("chouchin")[0])
    c.npc(11, 0, 8, "sato_no_shinobi", "west"); c.npc(6, 0, 7, "villager", "north")
    # --- 二階: 廊下と作戦の間
    c.fill(2, 9, 2, X - 2, 9, D - 2, P["ceiling"])
    Face(c, "south", 2, X - 2, 4, P).draw(8, ["=" * 11, "hhhhhhhhhhh", "wFFwwwwwFFw", "wFFwwwwwFFw"])
    c.air(2, 5, 2, X - 2, 8, D - 2)
    for x in (9, 10, 11):
        c.set(x, 5, 3, P["rail"])
    c.set(8, 5, 3, "air")
    Room(c, 2, 5, X - 2, D - 2, 5, 4, P).tatami(toko="west")
    ko = Room(c, 2, 2, X - 2, 3, 5, 4, P)
    ko.put(2, 2, ["tansu", "bonsai"], facing="east"); ko.put(3, 2, "hondana", facing="south"); ko.lamp(5, 3); ko.loot("ninkai:chests/banya")
    c.npc(6, 5, 7, "sato_no_shinobi", "south")
    yard.maki(c, "north", 3, 6, -1, P); c.set(9, 0, -1, P.furn("oke")[0]); c.set(-1, 0, 3, P.furn("mizugame")[0]); c.set(X + 1, 0, 4, "barrel[facing=up]"); c.set(X + 1, 1, 4, P.furn("take_hachi")[0])
    c.mark("rope", 1, 7, D); c.mark("rope", X - 1, 7, D)
    c.meta.update(lot=(0, 0, X, D + 3), door=7, cuts=[4, 9], eyes=[("day street", (-1, 1.62, 24), (8, 4.6, 10)), ("uketsuke", (9.6, 1.62, 9.6), (4, 1.6, 2)), ("sakusen", (12.4, 6.6, 9.4), (4, 5.6, 5)), ("day eaves", (1.5, 1.62, 17), (7, 2.4, 10))])
    return c


@blueprint("homura/dojo", roles=["dojo"])
def dojo():
    """道場「焔心館」。間仕切りの無い一間の大床。正面に破風の玄関、奥に見所と神棚、壁に得物、隅に大太鼓。裏は巻藁の稽古場"""
    c = Canvas(seed=82)
    P = pal("homura", accent="red", stone="uchikomi", roof="yane_kogecha")
    X, D = 16, 15
    base(c, 0, 0, X, D, P)
    c.fill(0, 0, 0, X, 0, D, P["stone"])
    c.fill(1, 0, 1, X - 1, 0, D - 1, P["itanoma"], axis="x")
    top = 6
    f = Face(c, "south", 0, X, D, P)
    f.draw(top, ["=================", "|hhhh|hhhhh|hhhh|", "|RRRR|wwwww|RRRR|", "|KKKK|     |KKKK|", "|KKKK|     |KKKK|", "|bbbb|     |bbbb|"])
    f.rect(6, 3, 10, 3, P.s("pillar", axis="along"))
    f.door(6, 1, 5, open=(1, 2, 3))
    for o, a1, at in (("north", X, 0), ("east", D, X), ("west", D, 0)):
        g = Face(c, o, 0, a1, at, P)
        if o == "north":
            g.draw(top, ["=" * 17, "|hhhh|hhhhh|hhhh|", "|RRRR|wwwww|RRRR|", "|wwww|wwwww|wwww|", "|wwww|wwwww|wwww|", "|bbbb|bbbbb|bbbb|"])
        else:
            g.draw(top, ["=" * 16, "|hhhh|hhhh|hhhh|", "|RRRR|RRRR|RRRR|", "|KKKK|KKKK|KKKK|", "|KKKK|KKKK|KKKK|", "|bbbb|bbbb|bbbb|"])
    tri = []
    big = irimoya((-3, -3, X + 3, D + 3), top, "LLLLSSSS", "x", 4, tri)
    por = gable((3, D - 4, 13, D + 5), top - 1, "LLLSS", "z")     # 玄関の破風
    r = merge(big, por).place(c, P["roof"])
    r.gable_wall(c, tri + ring(0, 0, X, D), top + 1, P["wall"])
    for x in (7, 9):                                               # 谷の上の端は、実機では真っすぐに落ち着く
        c.set(x, 8, D - 1, c.get(x, 8, D - 1).with_(shape="straight"))
    # 玄関: 朱の柱、石段、大提灯
    c.fill(5, 0, D + 1, 11, 0, D + 3, P["stone"]); c.fill(6, 0, D + 1, 10, 0, D + 3, "ninkai:shikiishi")
    for x in (4, 12):
        c.set(x, 0, D + 3, NEMAKI); c.fill(x, 1, D + 3, x, 5, D + 3, SHU)
        c.set(x, 0, D + 1, P["stone"])
    c.fill(4, 5, D + 3, 12, 5, D + 3, "ninkai:hashira_shu[axis=x]"); c.set(4, 5, D + 3, SHU); c.set(12, 5, D + 3, SHU)
    p = Face(c, "south", 4, 12, D + 3, P)
    p.kumimono(1, 7, 6, every=2, d=0, red=True)
    r.gable_wall(c, [(x, D + 3) for x in range(4, 13)], 7, P["plain"])
    for x in (6, 10):
        c.set(x, 4, D + 3, P.furn("chouchin")[0])
    c.set(8, 4, D + 3, "ninkai:chouchin_dai_homura[face=ceiling,facing=south,lit=true]")
    yard.steps(c, "south", 6, 10, D + 4, 0, 1, P, cheek=False)
    for x in (5, 11):
        c.set(x, 0, D + 4, P["stone_slab"] + "[type=bottom]")
    # 中: 大床
    c.air(1, 1, 1, X - 1, top, D - 1)
    for x in (4, 12):                                              # 見所を区切る柱
        c.fill(x, 1, 4, x, top - 1, 4, P.s("pillar", axis="y"))
    for z in (4, 8, 12):                                           # 梁
        c.fill(1, top, z, X - 1, top, z, P.s("pillar", axis="x"))
    r.ceiling(c, (1, 1, X - 1, D - 1), P["ceiling"])
    c.fill(5, 0, 1, 11, 0, 3, P["tatami"], facing="south", part="single")      # 見所(師の座)
    room = Room(c, 5, 1, 11, 3, 1, 5, P); room.mats()
    c.fill(5, 1, 1, 11, 1, 1, P.slab("bottom"))                    # 床の間: 掛け軸代わりの紋、刀、榊
    c.set(8, 3, 1, "ninkai:mon_homura[facing=south]")
    c.set(6, 2, 1, "air"); c.set(5, 1, 1, P.furn("tansu")[0], facing="south"); c.set(5, 2, 1, P.furn("bonsai")[0])
    c.set(11, 1, 1, "ninkai:buki_dana[facing=south]"); c.set(11, 2, 1, P.furn("rousoku")[0])
    for x in (5, 11):
        c.set(x, 1, 3, "ninkai:andon")
    c.fill(5, 5, 1, 11, 5, 1, "ninkai:shimenawa_dai[facing=south]")
    for x, d in ((1, "east"), (X - 1, "west")):                    # 壁の得物
        for z in (6, 7, 9, 10):
            c.set(x, 1, z, "ninkai:buki_dana", facing=d); c.set(x, 2, z, "ninkai:buki_dana", facing=d)
    c.set(2, 1, 2, "ninkai:oodaiko[facing=south,part=0]"); c.set(2, 2, 2, "ninkai:oodaiko[facing=south,part=1]")
    c.set(14, 1, 1, "barrel[facing=south]"); c.set(14, 2, 1, P.furn("ikebana")[0]); c.set(15, 1, 1, "barrel[facing=south]"); c.set(15, 1, 2, "ninkai:makimono_dana[facing=west]"); c.set(15, 2, 2, "ninkai:makimono_dana[facing=west]")
    for x in (3, 8, 13):                                           # 梁から大提灯
        for z in (8, 12):
            c.set(x, top - 1, z, "ninkai:chouchin_dai_shiro[face=ceiling,facing=south,lit=true]")
    c.set(3, 5, 2, P.furn("tsuri")[0]); c.set(3, 6, 2, "chain[axis=y]"); c.set(13, 5, 2, P.furn("tsuri")[0]); c.set(13, 6, 2, "chain[axis=y]"); c.set(8, 5, 3, P.furn("tsuri")[0]); c.set(8, 6, 3, "chain[axis=y]")
    c.npc(8, 1, 2, "shishou", "south", school="taijutsu")
    for x, z, d in ((5, 8, "east"), (9, 8, "west"), (12, 11, "south")):
        c.npc(x, 1, z, "deshi", d)
    for x in (3, 13):
        c.npc(x, 1, 12, "mokujin", "south")
    # 外: 沓脱ぎの脇、水桶、薪、足場の丸太
    c.set(3, 0, D + 1, P.furn("mizugame")[0]); c.set(2, 0, D + 1, P.furn("oke")[0]); c.set(13, 0, D + 1, "barrel[facing=up]"); c.set(13, 1, D + 1, P.furn("take_hachi")[0])
    yard.maki(c, "north", 3, 8, -1, P); yard.tourou(c, 2, 0, D + 4, P); yard.tourou(c, 14, 0, D + 4, P)
    c.meta.update(lot=(0, 0, X, D + 4), door=8, cuts=[4, 6], eyes=[("day street", (0, 1.62, 31), (9, 4.8, 14)), ("ooyuka", (13.6, 2.7, 13.6), (6, 2.6, 3)), ("kenjo", (8.5, 2.7, 10), (8.5, 2.9, 1)), ("day porch", (4.4, 1.62, 24), (8.5, 4, 15))])
    return c


@blueprint("homura/yado", roles=["yado"])
def yado():
    """宿「紅葉屋」。一階は帳場と板の間、右に湯殿。二階は通りへ張り出した縁と客間が三つ"""
    c = Canvas(seed=83)
    P = pal("homura", noren="matsu", roof="yane_shu", accent="green")
    X, D = 16, 11
    base(c, 0, 0, X, D, P, (1, 7, 9, D - 1))
    c.fill(0, 0, 0, X, 0, 6, P["stone"]); c.fill(10, 0, 7, X, 0, D, P["stone"])
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["=================", "|hhh|hhhh|hhhhhh|", "|KKK|    |RRRRRR|", "|KKK|    |wwwwww|", "|bbb|    |oooooo|"])
    f.door(5, 0, 4, open=(1, 2))
    n = Face(c, "north", 0, X, 0, P)
    n.draw(9, ["=================", "|hhh|hhhh|hhhhhh|", "|pKp|pKKp|ppKKpp|", "|BBB|BBBB|BBBBBB|", "|BBB|BBBB|BBBBBB|", "=================", "|hhh|hhhh|hhhhhh|", "|pRp|pRRp|wRRRRw|", "|bbb|bbbb|wwwwww|", "|ooo|oooo|oooooo|"])
    for o, at in (("east", X), ("west", 0)):
        s = Face(c, o, 0, D, at, P)
        s.draw(9, ["============", "|hhhh|hhhhh|", "|pKKp|ppppp|", "|BBBB|BBBBB|", "|BBBB|BBBBB|", "============", "|hhhh|hhhhh|", "|wRRw|wRRRw|", "|bbbb|bbbbb|", "|oooo|ooooo|"])
    # 二階の表: 縁と高欄。座敷は1マス奥
    for u in range(1, X):
        for y in (5, 6, 7, 8):
            f.set(u, y, "air")
    g = Face(c, "south", 0, X, D - 1, P)
    g.draw(9, ["=================", "|hhh|hhhh|hhhhhh|", "|SSS|SSSS|SSSSSS|", "|SSS|SSSS|SSSSSS|", "|bbb|bbbb|bbbbbb|"])
    for u in (0, 4, 9, X):
        f.rect(u, 5, u, 8, P.s("post", axis="y"))
    c.fill(1, 4, D, X - 1, 4, D, P["engawa"], type="top", axis="z")
    c.fill(-1, 4, D + 1, X + 1, 4, D + 1, P["engawa"], type="top", axis="z"); c.fill(0, 5, D + 1, X, 5, D + 1, P["rail"])
    c.fill(0, 9, D, X, 9, D, P.s("pillar", axis="x"))
    tri = []
    r = irimoya((-2, -2, X + 2, D + 3), 9, "LLLSSS", "x", 3, tri).place(c, P["roof"])
    r.gable_wall(c, tri + ring(0, 0, X, D), 10, P["wall"])
    # 店先
    f.posts((0, 4, 9, 16), 0, 3, d=2, role="post")
    f.beam(0, X, 3, d=1, type="top"); f.beam(-1, X + 1, 4, d=2, type="bottom")
    for u in range(5, 9):
        f.set(u, 2, P.s("noren", facing="out"), 1)
    f.lanterns((1, 3, 10, 12, 14), 3, d=2); f.lanterns((2, 6, 11, 14), 8, d=0)
    f.kanban(4, 3, "yado", d=3); f.kanban(12, 3, "yu", d=1)
    yard.endai(c, "south", 1, 3, D + 1, P)
    for x, s in ((10, P.furn("shiba")[0]), (11, P.furn("ume")[0]), (13, P.furn("shiba")[0]), (14, P.furn("shiba")[0])):
        c.set(x, 0, D + 1, s)
    c.set(12, 0, D + 1, "ninkai:roji_andon[facing=south,lit=true]"); c.set(15, 0, D + 1, P.furn("oke")[0])
    # --- 一階
    c.fill(1, 0, 1, 9, 0, 6, P["itanoma"], axis="x")
    c.air(1, 0, 1, 9, 3, D - 1)
    c.fill(1, 4, 1, X - 1, 4, D - 1, P["itanoma"], axis="x")
    for x in (3, 4, 5, 6):
        c.set(x, 0, 7, "ninkai:shikiishi_slab[type=bottom]")
    Face(c, "south", 1, 9, 3, P).draw(3, ["hhhhhhhhh", "wwwffwwww", "wwwffwwww"])
    c.fill(10, 0, 1, 10, 3, D - 1, P["wall"]); c.fill(10, 0, 1, 10, 1, D - 1, P["board"]); c.fill(10, 4, 1, 10, 4, D - 1, P.s("pillar", axis="z"))
    for z in (0, 6, D):
        c.fill(10, 0, z, 10, 3, z, P.s("pillar", axis="y"))
    e = Face(c, "west", 1, D - 1, 10, P)                            # 湯殿への戸(左が z=1)
    e.door(3, 1, 1, "koushido"); e.set(3, 0, P["stone"])
    hall = Room(c, 1, 4, 9, 6, 1, 3, P)
    hall.put(8, 4, "zen"); hall.put(7, 4, "hondana", facing="south"); hall.put(9, 6, ["tansu", "ikebana"], facing="west")
    c.set(7, 2, 4, P.furn("rousoku")[0])
    hall.lamp(5, 5); hall.lamp(8, 5)
    c.npc(8, 1, 5, "okami", "south", shop="yado")
    ni = Room(c, 1, 8, 9, D - 1, 0, 4, P)
    ni.put(9, 10, ["hako", "bonsai"]); ni.put(1, 10, "tawara"); ni.lamp(6, 9, drop=1)
    ki = Room(c, 1, 1, 9, 2, 1, 3, P)
    ki.along("north", ["kama_dai", "kama", "kama", None, "mizugame", "sagyoudai"]); ki.lamp(5, 2)
    # 階段: 板の間の西の壁ぞい
    yard.hakokaidan(c, [(1, 7), (1, 6), (1, 5), (1, 4)], 1, "north", P)
    c.set(1, 0, 7, P["stone"]); c.set(1, 1, 7, S("spruce_stairs[facing=north,half=bottom,shape=straight]"))
    c.set(2, 0, 7, "ninkai:shikiishi_slab[type=bottom]")
    c.set(1, 0, 8, "ninkai:shikiishi_slab[type=bottom]")
    for z in (5, 6, 7):
        c.set(1, 4, z, "air")
    c.set(1, 4, 4, S("spruce_stairs[facing=north,half=bottom,shape=straight]"))
    # 湯殿: 檜の大湯船と洗い場
    c.fill(11, 0, 1, X - 1, 0, D - 1, "ninkai:shikiishi"); c.air(11, 1, 1, X - 1, 3, D - 1)
    c.fill(11, 0, 1, X - 1, 0, 5, "stripped_oak_wood[axis=x]")
    c.fill(12, 0, 2, X - 2, 0, 4, "water"); c.fill(12, -1, 2, X - 2, -1, 4, "ninkai:shikiishi")
    for x in range(11, X):
        for z in range(1, 6):
            if x in (11, X - 1) or z in (1, 5):
                c.set(x, 1, z, "spruce_slab[type=bottom]")
    c.fill(12, 1, 2, X - 2, 1, 4, "air")
    yu = Room(c, 11, 6, X - 1, D - 1, 1, 3, P)
    yu.put(15, 10, P.furn("oke")[0]); yu.put(14, 10, P.furn("oke")[0]); yu.put(15, 8, "mizugame"); yu.put(12, 10, ["hako", "rousoku"])
    c.set(13, 3, 3, P.furn("tsuri")[0]); c.set(13, 3, 8, P.furn("tsuri")[0])
    c.set(11, 0, 7, P["stone"])
    # --- 二階: 廊下と客間三つ
    c.fill(1, 9, 1, X - 1, 9, D - 2, P["ceiling"])
    Face(c, "south", 1, X - 1, 4, P).draw(8, ["=" * 15, "hhhhhhhhhhhhhhh", "   wfwwwfwwwfww", "   wfwwwfwwwfww"])
    c.air(1, 5, 1, X - 1, 8, D - 2)
    c.fill(5, 5, 5, 5, 8, D - 2, P["wall"]); c.fill(10, 5, 5, 10, 8, D - 2, P["wall"])
    for x in (5, 10):
        c.fill(x, 5, 4, x, 8, 4, P.s("pillar", axis="y")); c.fill(x, 5, D - 1, x, 8, D - 1, P.s("pillar", axis="y"))
    for z in (5, 6, 7):
        c.set(2, 5, z, P["rail"])
    c.fill(2, 5, 8, 2, 5, 8, P["rail"]); c.set(1, 5, 8, P["rail"])
    a = Room(c, 3, 5, 4, D - 2, 5, 4, P); a.mats(); a.andon((4, 9)); a.put(3, 9, "zen")
    for x0, x1 in ((6, 9), (11, X - 1)):
        q = Room(c, x0, 5, x1, D - 2, 5, 4, P)
        q.doors.add((x0 + 2 if x0 == 6 else x0 + 2, 5)); q.bedroom()
    ro = Room(c, 1, 1, X - 1, 3, 5, 4, P)
    ro.along("north", [["tansu", "tsubo"], "hondana", None, None, ["tansu", "ikebana"], None, None, ["hako", "hako"]]); ro.lamp(4, 2); ro.lamp(12, 2); ro.loot("ninkai:chests/machiya")
    c.npc(12, 5, 3, "villager", "south")
    yard.maki(c, "north", 10, 15, -1, P)
    c.mark("rope", 1, 7, D + 1); c.mark("rope", X - 1, 7, D + 1)
    c.meta.update(lot=(0, 0, X, D + 1), door=6, cuts=[4, 9], eyes=[("day street", (-1.5, 1.62, 22), (9, 4.4, 10)), ("choba", (6.5, 1.62, 10.4), (6.5, 1.9, 3)), ("yudono", (15.4, 2.6, 9.6), (12.5, 1.4, 2)), ("heya", (9.6, 6.6, 9.4), (6.5, 5.4, 5.5))])
    return c


@blueprint("homura/nagaya", roles=["house"])
def nagaya():
    """長屋。板葺き風の低い屋根の下に三軒。戸口ごとに暖簾の色と暮らしぶりが違う: 桶職人、三味線の師匠、子だくさん"""
    c = Canvas(seed=84)
    P = pal("homura", walls="tsuchi", stone="nozura", roof="yane_kogecha", accent="brown")
    X, D = 17, 7
    base(c, 0, 0, X, D, P, (1, 5, X - 1, D - 1))
    c.fill(0, 0, 0, X, 0, 4, P["stone"]); c.fill(1, 0, 1, X - 1, 0, 4, P["itanoma"], axis="z")
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["wwwwwwwwwwwwwwwwww", "|hhhh|hhhhh|hhhhh|", "|  KK|KK   |  KKK|", "|  KK|KK   |  KKK|", "|  bb|yy   |  bbb|"])
    n = Face(c, "north", 0, X, 0, P)
    n.draw(4, ["wwwwwwwwwwwwwwwwww", "|hhhhh|hhhhh|hhhh|", "|wRRww|wwKww|wRRw|", "|bbbbb|yyyyy|bbbb|", "|ooooo|ooooo|oooo|"])
    for o, at in (("east", X), ("west", 0)):
        Face(c, o, 0, D, at, P).draw(4, ["wwwwwwww", "|hhhhhh|", "|wwKKww|", "|bbbbbb|", "|oooooo|"])
    r = gable((-1, -2, X + 1, D + 2), 4, "LLLL", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, X, D), 5, P["wall"])
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(1, 4, 1, X - 1, 4, D - 1, P["ceiling"])
    for x in (5, 11):                                              # 界壁
        c.fill(x, 0, 1, x, 3, D - 1, P["wall"]); c.fill(x, 0, 5, x, 0, D - 1, P["board"])
    f.door(1, 0, 2, open=(1,)); f.door(8, 0, 3, open=(1,)); f.door(12, 0, 2, open=(0,))
    f.beam(0, X, 3, d=1, type="bottom")
    for us, k in (((1, 2), "kaki"), ((8, 9, 10), "murasaki"), ((12, 13), "ai")):
        for u in us:
            f.set(u, 2, f"ninkai:noren_{k}", 1, facing="out")
    f.lanterns((3, 7, 14, 16), 2, d=1)
    for x in (2, 9, 13):
        c.set(x, 0, 5, "ninkai:shikiishi_slab[type=bottom]")
    # 一軒目: 桶職人
    a = Room(c, 1, 1, 4, 4, 1, 3, P); a.workshop("momo")
    d = Room(c, 1, 5, 4, 6, 0, 4, P); d.put(4, 6, ["oak_log[axis=x]", "stripped_oak_log[axis=x]"]); d.put(4, 5, "oke")
    # 二軒目: 師匠の座敷
    b = Room(c, 6, 1, 10, 4, 1, 3, P); b.tatami(toko="north")
    d = Room(c, 6, 5, 10, 6, 0, 4, P); d.put(6, 6, ["hako", "ikebana"])
    # 三軒目: 子だくさんの寝間
    e = Room(c, 12, 1, 16, 4, 1, 3, P); e.bedroom(3)
    d = Room(c, 12, 5, 16, 6, 0, 4, P); d.along("east", ["kama", "mizugame"]); d.put(15, 6, "tawara")
    for x in (3, 8, 14):
        c.set(x, 3, 5, P.furn("tsuri")[0])
    c.npc(3, 0, 5, "villager", "south"); c.npc(8, 0, 6, "villager", "south"); c.npc(14, 0, 6, "villager", "south"); c.npc(13, 0, 6, "villager", "west")
    # 軒先の暮らし: 井戸端の桶、物干し、薪、鉢
    c.set(4, 0, D + 1, P.furn("oke")[0]); c.set(5, 0, D + 1, P.furn("oke")[0]); c.set(5, 1, D + 1, "composter[level=0]")
    c.set(6, 0, D + 1, P.furn("take_hachi")[0]); c.set(7, 0, D + 1, P.furn("ikebana")[0]); c.set(15, 0, D + 1, "barrel[facing=up]"); c.set(15, 1, D + 1, P.furn("bonsai")[0]); c.set(16, 0, D + 1, P.furn("tawara")[0])
    yard.maki(c, "north", 1, 5, -1, P); yard.hoshimono(c, 9, 14, -2, 0, P)
    c.set(6, 0, -1, P.furn("mizugame")[0]); yard.kemuridashi(c, r, 14, 4, P)
    c.meta.update(lot=(0, 0, X, D + 1), door=2, cuts=[4], eyes=[("day street", (-2, 1.62, 16), (9, 2.6, 6)), ("zashiki", (10.6, 2.6, 5.4), (7, 1.5, 1.5)), ("day front", (9, 1.7, 17), (9, 2.6, 6))])
    return c


@blueprint("homura/waraya", roles=["house"])
def waraya():
    """藁葺きの小家。土壁に縁側、囲炉裏ひとつの一間と土間。裏に小さな菜園"""
    c = Canvas(seed=85)
    P = pal("homura", walls="ara", stone="nozura", roof="yane_wara", accent="orange")
    X, D = 9, 8
    base(c, 0, 0, X, D, P, (1, 1, 3, D - 1))
    c.fill(4, 0, 0, X, 0, D, P["stone"])
    f = Face(c, "south", 0, X, D, P)
    f.draw(4, ["wwwwwwwwww", "|hhh|hhhh|", "|   |SSSS|", "|   |SSSS|", "|   |oooo|"])
    Face(c, "north", 0, X, 0, P).draw(4, ["wwwwwwwwww", "|hhh|hhhh|", "|wKw|wRRw|", "|bbb|bbbb|", "|ooo|oooo|"])
    for o, at in (("east", X), ("west", 0)):
        Face(c, o, 0, D, at, P).draw(4, ["wwwwwwwww", "|hhhhhhh|", "|wwKKKww|", "|bbbbbbb|", "|ooooooo|"])
    r = hip((-2, -2, X + 2, D + 2), 4, "LLSSSS").place(c, P["roof"])
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(4, 0, 1, X - 1, 0, D - 1, P["itanoma"], axis="x"); c.fill(1, 4, 1, X - 1, 4, D - 1, P["ceiling"])
    f.door(1, 0, 3, open=(1,)); f.beam(0, 4, 3, d=1)
    yard.engawa(c, "south", 4, X, D + 1, P, y=0, stone=(2,))
    f.lanterns((1, 3), 2, d=1); f.set(8, 3, P.furn("tsuri")[0], 1)
    c.fill(3, 0, 5, 3, 0, 6, "ninkai:shikiishi_slab[type=bottom]")
    Room(c, 4, 1, X - 1, D - 1, 1, 3, P).irori(6, 4)
    k = Room(c, 1, 1, 3, D - 1, 0, 4, P); k.kitchen("north")
    c.npc(2, 0, 4, "villager", "south"); c.npc(7, 1, 6, "villager", "west")
    yard.maki(c, "west", 2, 6, -1, P); c.set(0, 0, D + 1, P.furn("tawara")[0]); c.set(X + 1, 0, 4, P.furn("mizugame")[0]); c.set(X + 1, 0, 5, P.furn("oke")[0])
    yard.kemuridashi(c, r, 2, 3, P)
    c.meta.update(lot=(0, 0, X, D + 1), door=2, cuts=[4], eyes=[("day street", (-2, 1.62, 16), (5, 2.6, 5)), ("irori", (8.4, 2.7, 7.4), (5, 1.5, 3))])
    return c


@blueprint("homura/niwa_no_ie", roles=["house"])
def niwa_no_ie():
    """庭のある屋敷。鉤の手に折れた平屋が、白砂と松の庭を抱く。通りには門と築地塀"""
    c = Canvas(seed=86)
    P = pal("homura", stone="kirikomi", roof="yane_aomidori", accent="green")
    X, D = 17, 15
    # 母屋(奥)と、手前へ折れる客間(左)
    base(c, 0, 0, X, 6, P); base(c, 0, 6, 7, D - 2, P, (1, 10, 3, D - 3))
    c.fill(0, 0, 0, X, 0, 6, P["stone"]); c.fill(0, 0, 6, 7, 0, 9, P["stone"]); c.fill(4, 0, 9, 7, 0, D - 2, P["stone"])
    f = Face(c, "south", 7, X, 6, P)                               # 庭に面した母屋の表: 全部障子
    f.draw(4, ["wwwwwwwwwww", "|hhhh|hhhh|", "|SSSS|SSSS|", "|SSSS|SSSS|", "|oooo|oooo|"])
    Face(c, "north", 0, X, 0, P).draw(4, ["w" * 18, "|hhhh|hhhhhh|hhhh|", "|wKKw|wRRRRw|wKKw|", "|bbbb|bbbbbb|bbbb|", "|oooo|oooooo|oooo|"])
    Face(c, "east", 0, 6, X, P).draw(4, ["wwwwwww", "|hhhhh|", "|wwKww|", "|bbbbb|", "|ooooo|"])
    Face(c, "west", 0, D - 2, 0, P).draw(4, ["w" * 14, "|hhhhhh|hhhhh|", "|wKKKKw|wRRRw|", "|bbbbbb|bbbbb|", "|oooooo|ooooo|"])
    g = Face(c, "south", 0, 7, D - 2, P)
    g.draw(4, ["wwwwwwww", "|hhh|hh|", "|   |KK|", "|   |KK|", "|   |bb|"])
    e = Face(c, "east", 6, D - 2, 7, P)                            # 庭に面した客間(左が手前)
    e.draw(4, ["wwwwwwww", "|hhhhhh|", "|SSSSSS|", "|SSSSSS|", "|oooooo|"])
    c.fill(7, 0, 6, 7, 4, 6, P.s("pillar", axis="y"))
    main = irimoya((-2, -2, X + 2, 8), 4, "LLSSS", "x", 2)
    wing = gable((-2, 3, 9, D), 4, "LLLLSS", "z")
    r = merge(main, wing).place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, X, 6) + ring(0, 6, 7, D - 2), 4, P["wall"])
    for x in (1, X - 1):
        r.gable_wall(c, [(x, z) for z in range(1, 6)], 5, P["wall"])
    c.fill(1, 0, 1, X - 1, 0, 5, P["itanoma"], axis="x"); c.fill(4, 0, 6, 6, 0, D - 3, P["itanoma"], axis="z"); c.fill(1, 0, 6, 3, 0, 9, P["itanoma"], axis="z")
    c.air(1, 0, 1, X - 1, 3, 5); c.air(1, 0, 6, 6, 3, D - 3)
    c.fill(1, 4, 1, X - 1, 4, 5, P["ceiling"]); c.fill(1, 4, 6, 6, 4, D - 3, P["ceiling"])
    g.door(1, 0, 3, open=(1,)); g.beam(0, 7, 3, d=1)
    for u in (1, 2, 3):
        g.set(u, 2, P.s("noren", facing="out"), 1)
    g.lanterns((0, 4, 6), 2, d=1)
    # 縁側が庭をめぐる
    c.fill(8, 0, 7, X, 0, 7, P["engawa"], type="top", axis="z"); c.fill(8, 0, 8, 8, 0, D - 2, P["engawa"], type="top", axis="x")
    for x in (11, 15):
        c.set(x, 0, 8, "ninkai:shikiishi_slab[type=bottom]")
    # 間取り
    for z in (1, 2, 3, 4, 5):
        c.fill(7, 1, z, 7, 3, z, P["wall"]); c.fill(12, 1, z, 12, 3, z, P["wall"])
    Face(c, "east", 1, 5, 7, P).door(1, 1, 2, "ninkai:fusuma_kumo"); Face(c, "east", 1, 5, 12, P).door(1, 1, 2, "ninkai:fusuma_matsu")
    Face(c, "south", 1, 6, 6, P).draw(3, ["hhhhhh", "wffwww", "wffwww"])
    Room(c, 8, 1, 11, 5, 1, 3, P).tatami(toko="north"); Room(c, 13, 1, X - 1, 5, 1, 3, P).bedroom().loot("ninkai:chests/machiya")
    k = Room(c, 1, 1, 6, 5, 1, 3, P); k.kitchen("north"); k.lamp(3, 4)
    q = Room(c, 1, 7, 6, 9, 1, 3, P); q.irori(3, 8, shelves=False)
    t = Room(c, 4, 10, 6, D - 3, 1, 3, P); t.put(6, 12, ["tansu", "ikebana"], facing="west"); t.lamp(5, 11)
    c.fill(1, 0, 10, 3, 0, 10, "ninkai:shikiishi_slab[type=bottom]")
    d = Room(c, 1, 10, 3, D - 3, 0, 4, P); d.put(1, 12, ["hako", "bonsai"])
    c.set(2, 3, 11, P.furn("tsuri")[0])
    c.npc(5, 1, 8, "villager", "south"); c.npc(9, 1, 4, "villager", "east")
    # 庭: 松、飛び石、灯籠、手水鉢。通り側に塀と門
    yard.hei(c, "south", 8, X, D, P, ends=True)
    yard.hei(c, "east", 9, D - 1, X, P, ends=False); c.fill(X, 0, 8, X, 3, 8, P.s("pillar", axis="y"))
    for x in (11, 12, 13):
        c.fill(x, 0, D, x, 2, D, "air")
    for x in (10, 14):
        c.fill(x, 0, D, x, 3, D, P.s("pillar", axis="y"))
    c.fill(10, 3, D, 14, 3, D, P.s("pillar", axis="x"))
    Face(c, "south", 10, 14, D, P).door(1, 0, 3, "koushido", open=(1,))
    gable((9, D - 1, 15, D + 1), 4, "L", "x").place(c, P["roof"])
    yard.niwa(c, 9, 9, X - 1, D - 1, -1, P, seed=9, keep=((11, 14), (12, 14), (13, 14), (12, 13), (9, 9), (10, 9), (11, 9), (12, 9), (15, 9), (9, 10), (9, 11), (9, 12)))
    for x, z in ((12, 14), (12, 13), (11, 12), (11, 11), (11, 10), (11, 9)):
        if not c.solid(x, 0, z):
            c.set(x, 0, z, "ninkai:tobiishi")
    yard.matsu(c, 14, 0, 11, 5, 3, lean=(1, 0))
    c.set(15, 0, 13, "ninkai:yukimi_dourou[facing=south,lit=true]"); c.set(9, 0, 13, P.furn("mizugame")[0])
    c.set(12, 2, D + 1, "air")
    for x in (10, 14):
        c.set(x, 3, D + 1, "ninkai:chouchin_homura[face=wall,facing=south,lit=true]") if not c.solid(x, 3, D + 1) else None
    c.meta.update(lot=(0, 0, X, D), door=2, cuts=[4], eyes=[("day street", (1, 1.62, 25), (9, 3, 9)), ("day garden", (9.5, 1.7, 13.6), (14, 1.8, 6)), ("zashiki", (11.6, 2.6, 5.6), (9, 1.6, 1.5))])
    ochitsuki(c)
    return c


@blueprint("homura/shokunin_no_ie", roles=["house"])
def shokunin_no_ie():
    """職人の家。間口の狭い二階家。一階は通りへ開いた木地師の仕事場、二階は住まい。壁一面に洗い張りの布"""
    c = Canvas(seed=87)
    P = pal("homura", walls="ainezu", stone="nozura", roof="yane_sumi", accent="orange")
    X, D = 7, 10
    base(c, 0, 0, X, D, P, (1, 5, X - 1, D - 1))
    c.fill(0, 0, 0, X, 0, 4, P["stone"])
    f = Face(c, "south", 0, X, D, P)
    f.draw(8, ["========", "|hhhhhh|", "|cCCCCc|", "|BBBBBB|", "========", "|hhhhhh|", "|      |", "|      |", "|      |"])
    n = Face(c, "north", 0, X, 0, P); n.draw(8, ["========", "|hhhhhh|", "|wKKKKw|", "|BBBBBB|", "========", "|hhhhhh|", "|wwRRww|", "|bbbbbb|", "|oooooo|"])
    for o, at in (("east", X), ("west", 0)):
        Face(c, o, 0, D, at, P).draw(8, ["===========", "|hhhh|hhhh|", "|wwKw|wwww|", "|BBBB|BBBB|", "===========", "|hhhh|hhhh|", "|wwww|wRRw|", "|yyyy|yyyy|", "|oooo|oooo|"])
    r = gable((-1, -2, X + 1, D + 2), 8, "LLLS", "x").place(c, P["roof"])
    r.gable_wall(c, ring(0, 0, X, D), 9, P["wall"])
    f.eave(-1, X + 1, 4, 3); f.beam(0, X, 3, d=1, type="top"); f.beam(0, X, 3, d=2, type="bottom"); f.posts((0, X), 0, 2, d=2, role="post")
    f.door(1, 0, 3, open=(0, 1, 2)); f.set(5, 0, P["board"]); f.set(6, 0, P["board"]); f.set(4, 0, P["board"]); f.set(5, 1, "white_carpet"); f.set(6, 1, P.furn("rousoku")[0]); f.set(4, 1, P.furn("tsubo")[0])
    for u in (4, 5, 6):
        f.set(u, 2, "ninkai:noren_kaki", 1, facing="out")
    f.lanterns((1, 6), 2, d=2)
    c.air(1, 0, 1, X - 1, 3, D - 1)
    c.fill(1, 0, 1, X - 1, 0, 4, P["itanoma"], axis="x"); c.fill(1, 4, 1, X - 1, 4, D - 1, P["itanoma"], axis="x")
    w = Room(c, 1, 5, X - 1, D - 1, 0, 4, P)
    w.put(6, 6, "sagyoudai"); w.put(6, 7, ["oak_log[axis=x]", "stripped_oak_log[axis=x]"]); w.put(6, 5, ["oak_log[axis=x]", "oak_log[axis=x]", "spruce_log[axis=x]"]); w.put(4, 7, "stripped_oak_log[axis=z]"); w.lamp(3, 7)
    c.npc(4, 0, 6, "momo", "south")
    yard.hakokaidan(c, [(1, 4), (2, 4), (3, 4), (4, 4)], 1, "east", P)
    c.set(1, 0, 5, "ninkai:shikiishi_slab[type=bottom]"); c.set(2, 0, 5, "ninkai:shikiishi_slab[type=bottom]")
    for x in (2, 3):
        c.set(x, 4, 4, "air")
    c.set(1, 4, 4, "air"); c.set(4, 4, 4, S("spruce_stairs[facing=east,half=bottom,shape=straight]"))
    Room(c, 1, 1, X - 1, 3, 1, 3, P).kitchen("north")
    c.fill(1, 8, 1, X - 1, 8, D - 1, P["ceiling"]); c.air(1, 5, 1, X - 1, 7, D - 1)
    for x in (1, 2, 3):
        c.set(x, 5, 5, P["rail"]); c.set(x, 5, 3, P["rail"])
    Room(c, 1, 6, X - 1, D - 1, 5, 3, P).tatami(toko="west")
    ne = Room(c, 1, 1, X - 1, 2, 5, 3, P); ne.along("north", [["tansu", "tsubo"], "hondana", None, "quartz_slab[type=bottom]"]); ne.lamp(3, 2); ne.loot("ninkai:chests/machiya")
    c.npc(5, 5, 7, "villager", "south")
    yard.maki(c, "north", 1, 5, -1, P); c.set(X + 1, 0, 3, "barrel[facing=up]"); c.set(-1, 0, 6, P.furn("oke")[0])
    c.mark("rope", 1, 6, D + 1); c.mark("rope", X - 1, 6, D + 1)
    c.meta.update(lot=(0, 0, X, D + 2), door=2, cuts=[4, 8], eyes=[("day street", (-2, 1.62, 19), (4, 3.6, 9)), ("shigoto", (2, 1.62, 9.6), (5, 1.2, 4))])
    return c
