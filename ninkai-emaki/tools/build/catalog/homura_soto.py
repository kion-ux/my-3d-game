"""焔ノ里の外まわりと名所。塀と隅の物見・火の見櫓・稲荷社・田と畑・稽古場・竹。正面はどれも南(塀は南が里の外)。"""
from nkb import Canvas, Face, S, gable, hip, irimoya, pal, skirt, yard
from nkb.canvas import hash01, vnoise
from nkb.catalog import blueprint

from .homura_machiya import ring

ALL = ("south", "east", "north", "west")
SHU, NEMAKI = "ninkai:futobashira_shu", "ninkai:futobashira_nemaki"


# ---------------------------------------------------------------- 塀
def dote(c, x, P):
    """塀の根元: 外へ張り出す二段の石垣。x の1列"""
    for y in range(-2, 2):
        for z in (0, 1):
            c.set(x, y, z, P["stone"])
        if y < 1:
            c.set(x, y, 2, P["batter"], facing="north", half="top" if y % 2 else "bottom")
    c.set(x, 1, 1, P["batter"], facing="north", half="bottom")


@blueprint("homura/hei", foundation="pad")
def hei():
    """塀の断面(幅1)。石垣・海鼠壁・白壁・瓦の小屋根。内側に犬走り"""
    c = Canvas(seed=3)
    P = pal("homura", stone="uchikomi")
    dote(c, 0, P)
    c.set(0, 2, 0, P["namako"]); c.set(0, 3, 0, P["plain"]); c.set(0, 4, 0, P["plain"])
    gable((0, -1, 0, 1), 5, "L", "x").place(c, P["roof"])
    c.meta.update(lot=(0, 0, 0, 2), door=0)
    return c


@blueprint("homura/hei_hashira", foundation="pad")
def hei_hashira():
    """塀の柱の列。朱の控え柱と、軒下の小さな提灯"""
    c = Canvas(seed=4)
    P = pal("homura", stone="uchikomi")
    dote(c, 0, P)
    c.fill(0, 2, 0, 0, 4, 0, "ninkai:hashira_shu[axis=y]")
    gable((0, -1, 0, 1), 5, "L", "x").place(c, P["roof"])
    c.set(0, 4, -1, "ninkai:chouchin_ko_aka[face=ceiling,facing=north,lit=true]")
    c.meta.update(lot=(0, 0, 0, 2), door=0)
    return c


@blueprint("homura/sumi_yagura", foundation="pad", clear=True)
def sumi_yagura():
    """塀の隅の物見。石垣の上に三間四方の白壁、狭間、四方に張り出す瓦屋根と提灯"""
    c = Canvas(seed=5)
    P = pal("homura", stone="uchikomi")
    yard.ishigaki(c, 0, 0, 4, 4, -2, 2, P, sides=ALL, core="cobblestone", top=P["stone"])
    for o in ALL:
        f = Face(c, o, 0, 4, 4 if o in ("south", "east") else 0, P)
        f.draw(7, ["=====", "|www|", "|wKw|", "|nnn|", "|bbb|"])
        for u in (0, 4):
            f.rect(u, 3, u, 6, "ninkai:hashira_shu[axis=y]")
        f.kumimono(0, 4, 7, every=2, red=True)
    irimoya((-2, -2, 6, 6), 7, "LLLS", "x", 2).place(c, P["roof"])
    for x, z, f in ((2, 5, "south"), (2, -1, "north")):
        c.set(x, 6, z, "ninkai:chouchin_homura[face=ceiling,facing=%s,lit=true]" % f)
    c.set(2, 3, 2, "ninkai:andon[lit=true]")
    c.meta.update(lot=(0, 0, 4, 4), door=2, sealed=[(1, 3, 1, 3, 8, 3)])
    return c


# ---------------------------------------------------------------- 火の見櫓
@blueprint("homura/yagura", roles=["yagura"])
def yagura():
    """火の見櫓。朱の四本柱が上へすぼまり、二つの台を貫く。天辺に半鐘。里のどこからも見える"""
    c = Canvas(seed=61)
    P = pal("homura", stone="kirikomi", rail="ninkai:kouran")
    n = 4                                                            # 芯
    c.fill(0, -1, 0, 8, -1, 8, "ninkai:shikiishi")
    for x in range(1, 8):
        for z in range(1, 8):
            c.set(x, -1, z, "ninkai:ishidatami_koke" if hash01(x, 1, z) < .3 else "ninkai:ishidatami")
    tiers = ((0, 7, 3), (7, 14, 2), (14, 18, 2))                      # (下, 上, 柱の開き)
    for y0, y1, r in tiers:
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = n + sx * r, n + sz * r
                c.fill(x, y0, z, x, y1 - 1, z, SHU)
                if y0 == 0:
                    c.set(x, 0, z, NEMAKI); c.set(x, -1, z, P["stone"])
        for o in ALL:                                                # 貫と方杖
            f = Face(c, o, n - r, n + r, n + r if o in ("south", "east") else n - r, P)
            if y0 == 0:
                f.rect(1, 3, 2 * r - 1, 3, "ninkai:hashira_shu", axis="along")
            elif y0 == 7:
                f.rect(1, 11, 2 * r - 1, 11, "ninkai:hashira_shu", axis="along")
            f.rect(0, y1 - 1, 2 * r, y1 - 1, "ninkai:hashira_shu", axis="along")
            for u, to in ((1, "left"), (2 * r - 1, "right")):         # 方杖: 柱と貫の隅を支える
                for y in (y1 - 2, 2) if y0 == 0 else (y1 - 2,) if y0 == 7 else ():
                    f.set(u, y, "mangrove_stairs[half=top,shape=straight]", facing=to)
    # 中の台(y=7): 小さな瓦の庇をめぐらせ、その上に縁
    skirt((n - 5, n - 5, n + 5, n + 5), 7, 2, "LL", ALL).place(c, P["roof"])
    c.fill(n - 2, 7, n - 2, n + 2, 7, n + 2, P["itanoma"], axis="x")
    # 見張り台(y=14)
    for x in range(n - 3, n + 4):
        for z in range(n - 3, n + 4):
            c.set(x, 14, z, P["engawa"], type="double", axis="z")
            if max(abs(x - n), abs(z - n)) == 3:
                c.set(x, 15, z, P["rail"])
    for o in ALL:
        f = Face(c, o, n - 3, n + 3, n + 3 if o in ("south", "east") else n - 3, P)
        f.set(1, 13, P.furn("chouchin")[0], facing="out"); f.set(5, 13, P.furn("chouchin")[0], facing="out")
    for sx in (-1, 1):
        for sz in (-1, 1):
            c.fill(n + sx * 2, 14, n + sz * 2, n + sx * 2, 17, n + sz * 2, SHU)
    hip((n - 4, n - 4, n + 4, n + 4), 18, "LLSS").place(c, "yane_shu")
    c.fill(n - 1, 17, n, n + 1, 17, n, "ninkai:hashira_shu[axis=x]")
    c.set(n, 16, n, "ninkai:hanshou")
    # 梯子: 芯の柱に掛け、両方の台の床を抜く
    c.fill(n, 0, n - 1, n, 13, n - 1, P.s("pillar", axis="y"))
    c.set(n, 0, n - 1, P["stone"])
    for y in range(0, 15):
        c.set(n, y, n, "ladder[facing=south]")
    c.set(n, 14, n - 1, P.s("pillar", axis="y")); c.set(n, 15, n - 1, "ninkai:andon[lit=true]")
    # 足元: 竜吐水の桶と、火消しの纏がわりの幟
    for x, z in ((0, 3), (0, 4)):
        c.set(x, 0, z, "barrel[facing=up]")
    c.set(0, 1, 3, P.furn("oke")[0]); c.set(8, 0, 3, P.furn("mizugame")[0]); c.set(8, 0, 4, P.furn("oke")[0])
    for x in (0, 8):
        for i, s in enumerate(P.furn("tourou")):
            c.set(x, i, 8, s)
    c.npc(n + 1, 15, n + 1, "guard", "south")
    c.meta.update(lot=(0, 0, 8, 8), door=4, cuts=[7, 14], eyes=[("day", (4, 2, 30), (4, 9, 4)), ("night dai", (9.5, 19, 14), (4, 15.5, 4)), ("dai", (2.8, 16.62, 5.8), (6, 15.8, -8))])
    return c


# ---------------------------------------------------------------- 稲荷社
def torii_ko(c, x, y, z):
    """小さい鳥居(間口3)。(x,z)=真ん中"""
    for s in (-2, 2):
        c.fill(x + s, y, z, x + s, y + 3, z, "ninkai:torii_ko_hashira")
    for d in range(-1, 2):
        c.set(x + d, y + 3, z, "ninkai:torii_ko_nuki[facing=south]")
    for d in range(-3, 4):
        c.set(x + d, y + 4, z, "ninkai:torii_ko_kasagi[facing=south]")


@blueprint("homura/yashiro", roles=["yashiro"], clear=True)
def yashiro():
    """火守稲荷。中鳥居をくぐると千本鳥居、狐が守る石段の上に朱の社。奥は桜と岩の鎮守の森"""
    c = Canvas(seed=71)
    P = pal("homura", stone="kirikomi", trim="mangrove", rail="ninkai:kouran")
    W, D, m = 17, 29, 8
    for x in range(W):                                               # 鎮守の森の地面
        for z in range(D):
            q = vnoise(x * .25, 2, z * .25, 3) + hash01(x, 2, z) * .25
            c.set(x, -1, z, "moss_block" if q < .55 else "grass_block" if q < .85 else "ninkai:tamajari")
    for z in range(9, D):                                            # 参道
        for x in range(m - 2, m + 3):
            c.set(x, -1, z, "ninkai:shikiishi" if abs(x - m) == 2 else "ninkai:ishidatami_koke" if hash01(x, 3, z) < .35 else "ninkai:ishidatami")
    # 大きめの一の鳥居
    z = D - 2
    for x in (m - 3, m + 3):
        c.fill(x, 0, z, x, 5, z, "ninkai:torii_hashira"); c.set(x, -1, z, P["stone"])
    for x in range(m - 2, m + 3):
        c.set(x, 4, z, "ninkai:torii_nuki[facing=south]"); c.set(x, 3, z, "ninkai:shimenawa[facing=south]")
    c.set(m, 5, z, "ninkai:torii_gaku[facing=south]")
    for x in range(m - 4, m + 5):
        c.set(x, 6, z, "ninkai:torii_kasagi[facing=south]")
    for z in range(D - 5, 12, -2):                                   # 千本鳥居
        torii_ko(c, m, 0, z)
    # 段の上の社
    F = 2
    yard.ishigaki(c, 2, 1, 14, 9, -1, F - 1, P, sides=("south", "east", "west", "north"), core="cobblestone", top="ninkai:ishidatami")
    for x in range(2, 15):
        for z in (1, 9):
            c.set(x, F - 1, z, "ninkai:shikiishi")
    yard.steps(c, "south", m - 1, m + 1, 10, F - 1, F, P)
    for x in range(2, 15):                                           # 玉垣
        for z in range(1, 10):
            if (x in (2, 14) or z in (1, 9)) and not (z == 9 and m - 2 <= x <= m + 2):
                c.set(x, F, z, P["rail"])
    for x in (m - 2, m + 2):
        c.set(x, F, 9, P["stone_wall"])
    for x, s, f in ((m + 3, "kagi", "south"), (m - 3, "tama", "south")):       # 狐。右が鍵、左が宝珠
        c.set(x, 0, 12, "ninkai:daiza[facing=south]"); c.set(x, 1, 12, f"ninkai:kitsune_zou_{s}[facing={f}]"); c.set(x, -1, 12, P["stone"])
    # 本殿(三間)。朱の柱、白壁、向拝つき
    a0, a1, b0, b1 = m - 3, m + 3, 2, 5
    c.fill(a0, F, b0, a1, F, b1, P["stone"])
    c.fill(a0, F + 1, b0, a1, F + 1, b1, P["itanoma"], axis="x")
    h = F + 2
    for o, p0, p1, at in (("south", a0, a1, b1), ("north", a0, a1, b0), ("east", b0, b1, a1), ("west", b0, b1, a0)):
        g = Face(c, o, p0, p1, at, P)
        g.draw(h + 3, ["=" * g.n, "|" + "p" * (g.n - 2) + "|", "|" + "p" * (g.n - 2) + "|", "|" + "p" * (g.n - 2) + "|"])
        for u in (0, g.n - 1):
            g.rect(u, h, u, h + 2, SHU); g.set(u, F + 1, NEMAKI)
        g.kumimono(0, g.n - 1, h + 3, every=2, red=True)
    f = Face(c, "south", a0, a1, b1, P)
    for u in (2, 4):
        f.rect(u, h, u, h + 2, SHU)
    f.rect(2, h, 4, h + 1, "air"); f.set(2, h, SHU); f.set(2, h + 1, SHU); f.set(4, h, SHU); f.set(4, h + 1, SHU)
    f.set(3, h, "ninkai:koushi_mado[facing=south]"); f.set(3, h + 1, "ninkai:koushi_mado[facing=south]")
    f.set(3, h + 2, "ninkai:mon_homura", facing="out")
    # 縁と階
    for x in range(a0 - 1, a1 + 2):
        for z in (b1 + 1,):
            c.set(x, F + 1, z, P["engawa"], type="top", axis="z")
            c.set(x, F, z, P["stone_wall"]) if x in (a0 - 1, a1 + 1) else None
    for z in range(b0, b1 + 1):
        for x in (a0 - 1, a1 + 1):
            c.set(x, F + 1, z, P["engawa"], type="top", axis="x"); c.set(x, F + 2, z, P["rail"])
    for x in list(range(a0 - 1, m - 1)) + list(range(m + 2, a1 + 2)):
        c.set(x, F + 2, b1 + 1, P["rail"])
    for x in range(m - 1, m + 2):
        c.set(x, F, b1 + 2, "ninkai:shikiishi_stairs[facing=north,half=bottom,shape=straight]")
    tri = []
    main = gable((a0 - 2, b0 - 2, a1 + 2, b1 + 2), h + 3, "LLL", "x")
    main.place(c, "yane_rokushou"); main.gable_wall(c, ring(a0, b0, a1, b1), h + 4, P["plain"])
    for x in (m - 2, m + 2):                                         # 向拝の柱
        c.fill(x, F, b1 + 3, x, h + 1, b1 + 3, SHU); c.set(x, F, b1 + 3, NEMAKI)
    c.fill(m - 2, h + 2, b1 + 3, m + 2, h + 2, b1 + 3, "ninkai:hashira_shu[axis=x]")
    k = gable((m - 3, b1 + 1, m + 3, b1 + 5), h + 3, "LLL", "z")
    k.place(c, "yane_rokushou"); k.gable_wall(c, [(x, b1 + 3) for x in range(m - 2, m + 3)], h + 4, P["plain"])
    c.set(m, F, b1 + 4, "ninkai:saisenbako[facing=south]")
    c.set(m, h + 1, b1 + 3, "ninkai:suzuo[facing=south,part=1]"); c.set(m, h, b1 + 3, "ninkai:suzuo[facing=south,part=0]")
    for x in (m - 1, m + 1):
        c.set(x, h + 1, b1 + 3, "ninkai:shimenawa[facing=south]")
    c.set(m - 3, h + 2, b1 + 2, "ninkai:chouchin_homura[face=ceiling,facing=south,lit=true]"); c.set(m + 3, h + 2, b1 + 2, "ninkai:chouchin_homura[face=ceiling,facing=south,lit=true]")
    # 手水鉢と絵馬、灯籠
    for x, z in ((2, 15), (3, 15), (2, 16), (3, 16)):
        c.set(x, 0, z, "ninkai:ishigaki_kirikomi")
    c.set(2, 1, 15, "ninkai:ishigaki_kirikomi_wall"); c.set(3, 0, 15, "water_cauldron[level=3]"); c.set(3, 0, 16, "water_cauldron[level=3]"); c.set(2, 1, 16, P.furn("oke")[0]); c.set(2, 1, 15, "bamboo_fence")
    for z in (16, 17, 18):
        c.set(14, 0, z, "ninkai:emakake[facing=west]")
    for x, z in ((4, 14), (12, 14), (4, 20), (12, 20), (4, 25), (12, 25)):
        yard.tourou(c, x, 0, z, P)
    for x, z in ((3, 8), (13, 8)):
        c.set(x, F, z, "ninkai:roji_andon[facing=south,lit=true]")
    # 鎮守の森
    for x, z, kind, hh, r, sd in ((1, 21, "sakura", 4, 3.4, 4), (15, 23, "sakura", 4, 3.4, 9), (15, 12, "keyaki", 5, 3.2, 14), (1, 11, "keyaki", 5, 3.2, 3)):
        yard.ki(c, x, 0, z, kind, hh, r, sd); c.set(x, -1, z, "grass_block")
    for x in range(W):
        for z in range(10, D - 1):
            if abs(x - m) > 3 and not c.solid(x, 0, z) and not c.get(x, 0, z) and c.get(x, -1, z).id in ("moss_block", "grass_block") and hash01(x, 6, z) < .32:
                k = hash01(x, 7, z)
                c.set(x, 0, z, "fern" if k < .4 else "moss_carpet" if k < .7 else "pink_petals[flower_amount=3]" if k < .9 else "short_grass")
    for x, z in ((5, 17), (11, 22), (5, 22), (11, 16)):               # 参道の足元の行灯
        c.set(x, 0, z, "ninkai:oki_dourou[facing=south,lit=true]")
    c.npc(m - 1, 0, 12, "villager", "north"); c.mark("ogamu", m, 0, 12, face="north"); c.mark("ogamu", m + 1, 0, 13, face="north")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=m, cuts=[F + 1, h + 3], sealed=[(a0 + 1, F + 2, b0 + 1, a1 - 1, h + 5, b1 - 1)],
                  eyes=[("day sandou", (8.5, 1.62, 33), (8.5, 2.6, 10)), ("night senbon", (8.5, 1.62, 25.5), (8.5, 1.9, 8)), ("day yashiro", (12.6, 2.4, 17.5), (7.5, 4.4, 5)), ("night yashiro", (8.5, 1.62, 17), (8.5, 4.4, 5))])
    return c


# ---------------------------------------------------------------- 田と畑
def kakashi(c, x, y, z):
    c.set(x, y, z, "spruce_fence"); c.set(x, y + 1, z, "hay_block[axis=y]"); c.set(x, y + 2, z, "carved_pumpkin[facing=south]")
    c.set(x - 1, y + 1, z, "spruce_fence"); c.set(x + 1, y + 1, z, "spruce_fence")


@blueprint("homura/tanbo", clear=True)
def tanbo():
    """麦の田。水路と畦、奥に稲架(はさ)、案山子"""
    c = Canvas(seed=81)
    P = pal("homura")
    W, D = 17, 15
    for x in range(W):
        for z in range(D):
            aze = x in (0, 8, W - 1) or z in (0, 7, D - 1)
            c.set(x, -2, z, "dirt")
            if aze:
                c.set(x, -1, z, "ninkai:michi_tsuchi" if hash01(x, 1, z) < .72 else "coarse_dirt")
                continue
            if x in (4, 12):
                c.set(x, -1, z, "water"); c.set(x, -2, z, "ninkai:tamajari")
                continue
            c.set(x, -1, z, "farmland[moisture=7]")
            age = 7 if x < 8 else 5
            c.set(x, 0, z, f"wheat[age={max(2, age - int(hash01(x, 5, z) * 2.4))}]")
    for x in (4, 12):                                                # 畦をくぐる水路に板橋
        c.set(x, -1, 7, "water"); c.set(x, -2, 7, "ninkai:tamajari"); c.set(x, 0, 7, "spruce_slab[type=bottom]")
    kakashi(c, 8, 0, 7)
    for x in range(1, 8):                                            # 稲架
        c.set(x, 1, 0, "hay_block[axis=z]" if x % 3 else "spruce_fence")
        c.set(x, 2, 0, "spruce_slab[type=bottom]" if x % 3 else "spruce_fence")
        c.set(x, 0, 0, "spruce_fence")
    c.set(14, 0, 0, "barrel[facing=up]"); c.set(15, 0, 0, "composter[level=6]"); c.set(13, 0, 0, "hay_block[axis=x]"); c.set(16, 0, 14, P.furn("roji")[0]); c.set(0, 0, 14, P.furn("roji")[0])
    c.npc(8, 0, 11, "hyakushou", "south")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=8, eyes=[("day", (20, 7, 24), (7, 0, 6))])
    return c


@blueprint("homura/hatake", clear=True)
def hatake():
    """野菜の畑。畝ごとに違う作物、竹垣、柿の木、道具小屋"""
    c = Canvas(seed=82)
    P = pal("homura")
    W, D = 15, 13
    crops = ["carrots", "potatoes", "beetroots", "carrots"]
    for x in range(W):
        for z in range(D):
            c.set(x, -2, z, "dirt")
            c.set(x, -1, z, "ninkai:michi_tsuchi" if hash01(x, 1, z) < .7 else "coarse_dirt")
    rows = [2, 3, 5, 6, 8, 9]
    for z in range(4, D - 2):
        for i, x in enumerate(rows):
            c.set(x, -1, z, "farmland[moisture=7]")
            crop = crops[(i // 2 + (z > 7)) % 4]
            a = int(hash01(x, 4, z) * (4 if crop == "beetroots" else 8))
            c.set(x, 0, z, f"{crop}[age={max(1, a)}]")
        for x in (4, 7):
            c.set(x, -1, z, "water" if x == 4 else "ninkai:michi_tsuchi")
            c.set(x, -2, z, "ninkai:tamajari")
    for z in range(5, 10, 2):                                        # 瓜の棚
        c.set(11, -1, z, "farmland[moisture=7]"); c.set(11, 0, z, "pumpkin_stem[age=7]"); c.set(12, 0, z, "pumpkin" if z != 7 else "melon")
        c.set(10, -1, z, "water") if z == 7 else None
    for x in range(W):                                               # 竹垣。正面は口を開ける
        for z in (0, D - 1):
            if not (z == D - 1 and 6 <= x <= 8):
                c.set(x, 0, z, "bamboo_fence")
    for z in range(1, D - 1):
        for x in (0, W - 1):
            c.set(x, 0, z, "bamboo_fence")
    for x in (5, 9):
        c.fill(x, 0, D - 1, x, 1, D - 1, "stripped_bamboo_block[axis=y]")
    c.set(5, 2, D - 1, "ninkai:oki_dourou[facing=south,lit=true]")
    # 道具小屋
    for x in (9, 13):
        for z in (1, 3):
            c.fill(x, 0, z, x, 2, z, P.s("post", axis="y"))
    c.fill(10, 0, 1, 12, 2, 1, P["siding"]); c.set(13, 0, 2, P["siding"]); c.set(13, 1, 2, P["siding"]); c.set(13, 2, 2, P["siding"])
    c.fill(9, 3, 1, 13, 3, 1, P.s("post", axis="x")); c.fill(9, 3, 3, 13, 3, 3, P.s("post", axis="x"))
    c.fill(9, 3, 2, 13, 3, 2, P.s("post", axis="x"))
    gable((8, 0, 14, 4), 3, "LLS", "x").place(c, "yane_wara")
    c.set(10, 0, 2, "barrel[facing=south]"); c.set(12, 0, 2, "composter[level=8]"); c.set(12, 1, 2, P.furn("oke")[0]); c.set(11, 2, 2, P.furn("chouchin")[0]); c.set(10, 1, 2, P.furn("tsubo")[0])
    yard.ki(c, 2, 0, 1, "ume", 3, 2.4, 6); c.set(2, -1, 1, "grass_block")
    c.npc(7, 0, 8, "hyakushou", "west")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=7, eyes=[("day", (16, 6, 22), (6, 0, 6))])
    return c


# ---------------------------------------------------------------- 稽古場
@blueprint("homura/keikoba", roles=["keiko"], clear=True)
def keikoba():
    """忍の稽古場。的場、巻藁、跳び渡りの杭、縄の掛かった大木、武具の小屋"""
    c = Canvas(seed=83)
    P = pal("homura", stone="kirikomi")
    W, D = 23, 19
    for x in range(W):
        for z in range(D):
            q = vnoise(x * .3, 1, z * .3, 5) + hash01(x, 1, z) * .3
            c.set(x, -1, z, "ninkai:michi_tsuchi" if q < .82 else "ninkai:tamajari" if q < .95 else "coarse_dirt")
    # 囲い: 板塀(奥と両脇)、正面は冠木門
    yard.hei(c, "north", 0, W - 1, 0, P, h=3, kind="ita"); yard.hei(c, "west", 0, D - 2, 0, P, h=3, kind="ita"); yard.hei(c, "east", 0, D - 2, W - 1, P, h=3, kind="ita")
    for x in range(W):
        if not 9 <= x <= 13:
            c.set(x, 0, D - 1, "spruce_fence")
    for x in (8, 14):
        c.fill(x, 0, D - 1, x, 4, D - 1, "ninkai:futobashira"); c.set(x, 0, D - 1, NEMAKI)
    c.fill(7, 4, D - 1, 15, 4, D - 1, P.s("pillar", axis="x"))
    c.set(8, 4, D - 1, "ninkai:futobashira"); c.set(14, 4, D - 1, "ninkai:futobashira")
    for x in (10, 12):
        c.set(x, 3, D - 1, P.furn("chouchin")[0])
    # 的場: 奥の土手に的を三つ、上に小屋根
    for x in range(3, 12):
        c.set(x, 0, 2, "coarse_dirt"); c.set(x, 0, 1, "ninkai:ishigaki"); c.set(x, 1, 1, "coarse_dirt"); c.set(x, 2, 1, P["siding"])
    for x in (4, 7, 10):
        c.set(x, 1, 2, "target")
    for x in (3, 11):
        c.fill(x, 0, 3, x, 3, 3, P.s("post", axis="y")); c.set(x, 3, 1, P.s("post", axis="y")); c.set(x, 3, 2, P.s("post", axis="z"))
    c.fill(3, 4, 3, 11, 4, 3, P.s("post", axis="x")); c.fill(3, 4, 1, 11, 4, 1, P.s("post", axis="x")); c.fill(3, 4, 2, 11, 4, 2, P.s("post", axis="x"))
    c.fill(4, 3, 1, 10, 3, 1, P["siding"])
    gable((2, 0, 12, 4), 4, "LLS", "x").place(c, "yane_wara")
    for x in (5, 9):
        c.set(x, 3, 3, P.furn("chouchin")[0])
    for x in range(3, 12):                                           # 射る線
        c.set(x, -1, 12, "ninkai:shikiishi")
    # 巻藁
    for x, z in ((15, 4), (17, 6), (19, 4)):
        c.set(x, 0, z, "spruce_log[axis=y]"); c.set(x, 1, z, "hay_block[axis=y]"); c.set(x, 2, z, "spruce_slab[type=bottom]")
        c.set(x, -1, z, P["stone"])
    # 跳び渡りの杭: 低い方から高い方へ、渦を巻く
    for x, z, hh in ((15, 14, 1), (17, 15, 1), (19, 14, 2), (20, 12, 2), (19, 10, 3), (17, 9, 3), (15, 10, 4), (17, 12, 5)):
        c.fill(x, 0, z, x, hh - 1, z, "spruce_log[axis=y]"); c.set(x, hh, z, "ninkai:shikiishi_slab[type=bottom]" if hh % 2 else "red_carpet")
    # 大木と縄
    yard.ki(c, 3, 0, 15, "keyaki", 5, 3.6, 12); c.set(3, -1, 15, "grass_block")
    for x, z in ((2, 15), (4, 15), (3, 14), (3, 16)):
        c.set(x, 0, z, "moss_carpet")
    # 武具の台と太鼓
    for z in (6, 7, 9):
        c.set(1, 0, z, "ninkai:buki_dana[facing=east]")
    c.set(1, 0, 10, "barrel[facing=up]"); c.set(1, 0, 11, "ninkai:taiko[facing=east]"); c.set(1, 0, 5, P.furn("mizugame")[0])
    for x, z in ((1, 13), (21, 8), (21, 16), (13, 2), (7, 16)):
        c.set(x, 0, z, P.furn("roji")[0])
    c.npc(12, 0, 8, "shishou", "south"); c.npc(6, 0, 12, "deshi", "north"); c.npc(9, 0, 12, "deshi", "north"); c.npc(16, 0, 7, "sato_no_shinobi", "north")
    c.npc(12, 0, 5, "mokujin", "south")
    c.meta.update(lot=(0, 0, W - 1, D - 1), door=11, eyes=[("day", (24, 10, 30), (10, 0, 8)), ("day in", (11.5, 1.62, 17), (9, 1.4, 2)), ("night", (4, 3, 17), (16, 1.5, 8))])
    return c


# ---------------------------------------------------------------- 竹むら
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
    return blueprint("homura/" + name, foundation="none", soft=True, clear=False)(f)


take("take1", 9, 5)
take("take2", 14, 8)
