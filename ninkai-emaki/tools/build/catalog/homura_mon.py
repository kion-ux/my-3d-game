"""焔ノ里の大門。二重の楼門。朱の円柱と斗栱、鋲打ちの扉、上の階に紋と太鼓。左の脇間が番所、右の脇間が上り口。"""
from nkb import Canvas, Face, Room, S, gable, irimoya, pal, skirt, yard
from nkb.catalog import blueprint


@blueprint("homura/oomon", roles=["gate"])
def oomon():
    c = Canvas(seed=51)
    P = pal("homura", stone="kirikomi", trim="mangrove", rail="ninkai:kouran", pillar="ninkai:futobashira")
    X, Z = 8, 4                                                    # 柱の芯: x=±3,±8  z=±4
    shu, nemaki = "ninkai:futobashira_shu", "ninkai:futobashira_nemaki"
    # 石の基壇と敷石
    c.fill(-X, -1, -Z, X, -1, Z, P["stone"])
    c.fill(-2, -1, -Z - 3, 2, -1, Z + 3, "ninkai:ishidatami")
    for x in (-3, 3):
        c.fill(x, -1, -Z - 3, x, -1, Z + 3, "ninkai:shikiishi")
    # 円柱と貫
    for x in (-8, -3, 3, 8):
        for z in (-Z, 0, Z):
            c.set(x, 0, z, nemaki); c.fill(x, 1, z, x, 5, z, shu)
    for z in (-Z, Z):
        for x in range(-X, X + 1):
            if x not in (-8, -3, 3, 8):
                c.set(x, 5, z, "ninkai:hashira_shu[axis=x]")
        for x in list(range(-7, -3)) + list(range(4, 8)):
            c.set(x, 3, z, "ninkai:hashira_shu[axis=x]")
    # 脇間の壁(柱より1マス内)
    for s in (-1, 1):
        a, b = sorted((s * 3, s * 8))
        for o, z in (("south", 3), ("north", -3)):
            f = Face(c, o, a, b, z, P)
            f.draw(6, ["=" * 6, "|wwww|", "|wwww|", "|KKKK|", "|KKKK|", "|bbbb|", "|oooo|"])
        Face(c, "east" if s > 0 else "west", -3, 3, s * 8, P).draw(6, ["=======", "wwwwwww", "hhhhhhh", "wwwwwww", "wRRwRRw", "bbbbbbb", "ooooooo"])
        Face(c, "west" if s > 0 else "east", -3, 3, s * 3, P).draw(6, ["=======", "wwwwwww", "hhhhhhh", "wwwwwww", "wKKwKKw", "bbbbbbb", "ooooooo"])
        for z in (-4, 4):
            c.fill(s * 8, 6, z, s * 8, 6, z, P.s("pillar", axis="x"))
        c.set(s * 3, 0, 0, nemaki); c.fill(s * 3, 1, 0, s * 3, 5, 0, shu); c.set(s * 8, 0, 0, nemaki); c.fill(s * 8, 1, 0, s * 8, 5, 0, shu)
    # 通り: 天井の格縁、開いた門扉、大提灯
    for x in range(-2, 3):
        for z in range(-Z, Z + 1):
            c.set(x, 6, z, P["ceiling"] if (x + z) % 2 else P.plank("dark_oak"))
    for z in (-Z, 0, Z):
        c.fill(-2, 6, z, 2, 6, z, P.s("pillar", axis="x"))
    for s in (-1, 1):                                              # 内へ開いた扉(5段)
        for z in (-3, -2, -1):
            for y in range(0, 5):
                c.set(s * 2, y, z, "ninkai:monpi", facing="east" if s < 0 else "west")
        c.set(s * 2, 5, 0, "ninkai:hashira_shu[axis=x]")
    c.fill(-1, 5, 0, 1, 5, 0, "ninkai:hashira_shu[axis=x]")
    for z in (-Z, Z):                                              # 表と裏の大提灯
        c.set(0, 4, z, "ninkai:oochouchin")
    for z in (-2, 2):
        c.set(0, 5, z, P.furn("chouchin")[0])
    # 下層の組物と屋根、縁
    for o in ("south", "north"):
        Face(c, o, -X, X, Z if o == "south" else -Z, P).kumimono(0, 2 * X, 6, every=2, red=True)
    for o in ("east", "west"):
        Face(c, o, -Z, Z, X if o == "east" else -X, P).kumimono(0, 2 * Z, 6, every=2, red=True)
    for z in (-Z, Z):
        c.fill(-X, 6, z, X, 6, z, P.s("pillar", axis="x"))
    skirt((-X - 3, -Z - 3, X + 3, Z + 3), 6, 3, "LLL", ("south", "east", "north", "west")).place(c, P["roof"])
    U, V = X - 1, Z - 1                                            # 上層の柱の芯
    c.fill(-X, 7, -Z, X, 7, Z, P["ceiling"])
    c.fill(-U + 1, 7, -V + 1, U - 1, 7, V - 1, P["itanoma"], axis="x")
    for x in range(-X, X + 1):                                     # 廻り縁と高欄
        for z in range(-Z, Z + 1):
            if abs(x) == X or abs(z) == Z:
                c.set(x, 7, z, P["engawa"], type="double", axis="z" if abs(z) == Z else "x"); c.set(x, 8, z, P["rail"])
    # 上層
    for o in ("south", "north"):
        f = Face(c, o, -U, U, V if o == "south" else -V, P)
        f.draw(11, ["=" * 15, "|hh|wwwwwww|hh|", "|RR|wwwwwww|RR|", "|bb|wwwwwww|bb|"])
        f.door(4, 8, 1); f.door(10, 8, 1)
        f.mon(7, 9)
        for u in (0, 3, 11, 14):
            f.rect(u, 8, u, 10, shu)
            f.set(u, 8, nemaki)
        f.kumimono(0, 2 * U, 11, every=2, red=True)
    for o in ("east", "west"):
        f = Face(c, o, -V, V, U if o == "east" else -U, P)
        f.draw(11, ["=" * 7, "|hhhhh|", "|wRRRw|", "|bbbbb|"])
        for u in (0, 6):
            f.rect(u, 8, u, 10, shu); f.set(u, 8, nemaki)
        f.kumimono(0, 2 * V, 11, every=2, red=True)
    tri = []
    r = irimoya((-U - 4, -V - 4, U + 4, V + 4), 11, "LLLLSSS", "x", 4, tri).place(c, P["roof"])
    r.gable_wall(c, tri, 12, P["wall"])
    for x in range(-U, U + 1):
        for z in range(-V, V + 1):
            if abs(x) == U or abs(z) == V:
                r.gable_wall(c, [(x, z)], 12, P["wall"])
    # --- 中
    for s in (-1, 1):
        a, b = sorted((s * 4, s * 7))
        c.air(a, 0, -2, b, 6, 2, keep=False)
        c.fill(a, 6, -2, b, 6, 2, P["ceiling"])
    Face(c, "east", -3, 3, -3, P).door(1, 0, 1); Face(c, "west", -3, 3, 3, P).door(5, 0, 1)
    ban = Room(c, -7, -2, -4, 2, 0, 5, P)                          # 番所
    ban.floor("itanoma", "x")
    c.fill(-7, 0, -2, -6, 0, 0, P["tatami"], facing="south", part="single")
    ban.put(-7, 2, ["tansu", "rousoku"], facing="east"); ban.put(-6, 2, "hondana", facing="north")
    ban.block |= {(-7, z) for z in (-2, -1, 0)} | {(-6, z) for z in (-2, -1, 0)}
    c.set(-7, 1, -2, P.furn("ikebana")[0]); c.set(-6, 1, -1, P.furn("zabuton")[0])
    c.set(-5, 4, 0, "chain[axis=y]"); c.set(-5, 3, 0, P.furn("tsuri")[0]); c.set(-5, 5, 0, "chain[axis=y]")
    c.npc(-4, 0, 0, "guard", "east"); c.npc(-2, 0, 5, "guard", "south"); c.npc(2, 0, 5, "guard", "south")
    # 上り口: 折れ曲がる階段
    c.fill(4, -1, -2, 7, -1, 2, P["itanoma"], axis="x")
    st = lambda x, y, z, f: c.set(x, y, z, "spruce_stairs", facing=f, half="bottom", shape="straight")
    for k, z in enumerate((2, 1, 0, -1)):
        st(6, k, z, "north"); c.fill(6, 0, z, 6, k - 1, z, "spruce_planks") if k else None
    c.fill(6, 0, -2, 6, 3, -2, "spruce_planks")
    st(5, 4, -2, "west"); c.set(5, 3, -2, "spruce_slab[type=top]")
    c.set(4, 4, -2, "spruce_planks")
    for k, z in enumerate((-1, 0, 1)):
        st(4, 5 + k, z, "south")
        if k:
            c.set(4, 4 + k, z, "spruce_stairs", facing="north", half="top", shape="straight")
    for x, z in ((4, -1), (4, 0), (5, -2), (4, -2)):
        c.set(x, 7, z, "air"); c.set(x, 6, z, "air")
    c.set(4, 6, -1, "air"); c.set(4, 6, 1, "spruce_stairs", facing="north", half="top", shape="straight")
    st(4, 6, 0, "south"); st(4, 5, -1, "south"); st(4, 7, 1, "south")
    c.set(7, 0, 2, "barrel[facing=up]"); c.set(7, 0, 1, "barrel[facing=up]"); c.set(7, 1, 2, "barrel[facing=west]"); c.set(7, 0, -2, "barrel[facing=up]"); c.set(7, 1, -2, P.furn("andon")[0])
    c.set(7, 5, 1, P.furn("tsuri")[0]); c.set(5, 5, 1, P.furn("tsuri")[0])
    # 上の階: 見張りの間
    c.air(-U + 1, 8, -V + 1, U - 1, 10, V - 1)
    c.fill(-U + 1, 11, -V + 1, U - 1, 11, V - 1, P["ceiling"], only="empty")
    up = Room(c, -U + 1, -V + 1, U - 1, V - 1, 8, 3, P)
    for x in range(-2, 3):
        c.set(x, 7, 0, P["tatami"], facing="east", part="single")
    for x, z in ((5, -1), (5, 0), (3, -1), (3, 0), (5, -2), (4, -2)):
        if z != -2:
            c.set(x, 8, z, P["rail"])
    c.set(5, 7, -2, "air"); c.set(4, 8, -2, "air")
    c.set(6, 8, -2, P["rail"]); c.set(3, 8, -2, P["rail"])
    up.block |= {(3, -2), (3, -1), (3, 0), (4, -2), (4, -1), (4, 0), (5, -2), (5, -1), (5, 0), (4, 1), (6, -2)}
    up.put(-6, -2, ["tansu", "tsubo"], facing="south"); up.put(-6, 2, ["hako", "hako"]); up.put(-6, 1, "hako"); up.put(-5, -2, "hondana", facing="south")
    up.put(0, 0, "zen"); c.set(-1, 8, 0, P.furn("zabuton")[0]); c.set(1, 8, 0, P.furn("zabuton")[0])
    up.block |= {(x, -2) for x in (-1, 0, 1)}                      # 奥の壁の飾り棚
    c.set(0, 8, -2, P.furn("tansu")[0], facing="south"); c.set(-1, 8, -2, P.furn("hondana")[0], facing="south"); c.set(1, 8, -2, P.furn("tansu")[0], facing="south")
    c.set(0, 9, -2, P.furn("bonsai")[0]); c.set(-1, 9, -2, P.furn("rousoku")[0]); c.set(1, 9, -2, P.furn("rousoku")[0])
    
    for x, z in ((-4, 0), (0, 0), (6, 1)):
        c.set(x, 10, z, "ninkai:tsuridourou[face=ceiling,lit=true]")
    c.npc(-2, 8, 1, "guard", "south")
    c.loot(-6, 8, 0, "ninkai:chests/banya", "barrel", "east")
    # 外の灯り: 柱ごとの提灯と石灯籠
    for z in (Z + 1, -Z - 1):
        for x in (-7, -5, -2, 2, 5, 7):
            c.set(x, 5, z, P.furn("chouchin")[0], facing="south" if z > 0 else "north")
        for x in (-5, -2, 2, 5):                                  # 上の軒
            c.set(x, 10, z - (1 if z > 0 else -1), P.furn("chouchin")[0], facing="south" if z > 0 else "north")
    for x in (-X - 1, X + 1):
        for z in (-2, 0, 2):
            c.set(x, 5, z, P.furn("chouchin")[0], facing="east" if x > 0 else "west")
    for x in (9, 11):                                             # 高札と、番士の水桶・樽
        c.fill(x, 0, Z + 3, x, 2, Z + 3, "ninkai:hashira[axis=y]")
    c.set(10, 1, Z + 3, "ninkai:shitamiita"); c.set(10, 2, Z + 3, "ninkai:shikkui")
    gable((8, Z + 2, 12, Z + 4), 3, "L", "x").place(c, P["roof"])
    c.set(-7, 0, Z + 1, P.furn("mizugame")[0]); c.set(-6, 0, Z + 1, "barrel[facing=up]"); c.set(-6, 1, Z + 1, P.furn("bonsai")[0])
    for x in (-5, 5):                                              # 門前に篝火、内側に石灯籠
        for i, k in enumerate(P.furn("kagaribi")):
            c.set(x, i, Z + 3, k)
        yard.tourou(c, x, 0, -Z - 3, P)
    c.mark("rope", -X, 5, Z + 1); c.mark("rope", X, 5, Z + 1)
    c.meta.update(lot=(-X, -Z, X, Z), door=0, cuts=[5, 11], eyes=[("day street", (-6, 1.62, 19), (1, 6.5, 0)), ("passage", (-.5, 1.62, 6.5), (1.5, 2.6, -3)), ("upper", (-5.6, 9.62, 1.6), (4, 8.6, -1)), ("banya", (-4.2, 1.62, 1.8), (-7, .8, -2)), ("day eaves", (-5, 1.62, 9), (3, 7.5, 0))])
    return c
