"""外まわり。塀・石垣・門・庭・縁側・犬矢来・石灯籠・井戸・階段。"""
from .canvas import hash01
from .face import Face
from .roof import gable
from .state import CW, DIRS, HORIZ, OPP, S


def hei(c, side, a0, a1, at, P, y=0, h=3, kind="shikkui", roof=None, ends=True):
    """塀。side=表の向き。石の布石・腰板・塗り壁・瓦の小屋根。kind: shikkui / ita(板塀) / take(竹垣) / namako"""
    f = Face(c, side, a0, a1, at, P)
    if kind == "take":
        for u in range(f.n):
            for k in range(h - 1):
                f.set(u, y + k, "bamboo_fence" if (u % 3) else "stripped_bamboo_block[axis=y]")
            f.set(u, y + h - 1, "bamboo_slab[type=bottom]")
        return f
    for u in range(f.n):
        f.set(u, y - 1, P["stone"])
        f.set(u, y, P["stone"] if kind != "ita" else P["board"])
        for k in range(1, h):
            f.set(u, y + k, P["plain"] if kind == "shikkui" else P["namako"] if kind == "namako" and k == 1 else P["plain"] if kind == "namako" else P["siding"])
    if ends:
        for u in (0, f.n - 1):
            for k in range(0, h):
                f.set(u, y + k, S(P["pillar"], axis="y"))
    xs = [f.pos(0, 0)[0], f.pos(f.n - 1, 0)[0]]
    zs = [f.pos(0, 0)[2], f.pos(f.n - 1, 0)[2]]
    ax = "x" if side in ("north", "south") else "z"
    r = (min(xs), min(zs) - 1, max(xs), max(zs) + 1) if ax == "x" else (min(xs) - 1, min(zs), max(xs) + 1, max(zs))
    gable(r, y + h, "L", ax).place(c, roof or P["roof"])
    return f


def ishigaki(c, x0, z0, x1, z1, y0, y1, P, sides=("north", "east", "south", "west"), core="cobblestone", top=None):
    """石垣。(x0..x1, z0..z1) は天端の矩形、y0(根石)から y1 まで。2段で1マスずつ裾が広がる"""
    n = y1 - y0
    for k in range(n + 1):
        out = (n - k) // 2 + ((n - k) % 2 > 0) * 0
        e = {d: out if d in sides else 0 for d in DIRS}
        X0, X1, Z0, Z1 = x0 - e["west"], x1 + e["east"], z0 - e["north"], z1 + e["south"]
        half = "top" if (n - k) % 2 == 0 else "bottom"
        for x in range(X0, X1 + 1):
            for z in range(Z0, Z1 + 1):
                on = [d for d in sides if {"west": x == X0, "east": x == X1, "north": z == Z0, "south": z == Z1}[d]]
                if on:
                    c.set(x, y0 + k, z, P["batter"], facing=OPP[on[0]], half=half)
                elif k == n and top:
                    c.set(x, y0 + k, z, top)
                else:
                    c.set(x, y0 + k, z, core)


def steps(c, side, a0, a1, at, y0, n, P, material=None, cheek=True):
    """石段。at=一番上の段の座標。side へ下りる。y0=一番上の段のブロックの高さ"""
    f = Face(c, side, a0, a1, at, P)
    m = material or P["paving"]
    for k in range(n):
        for u in range(f.n):
            f.set(u, y0 - k, S(m + "_stairs", facing="in", half="bottom", shape="straight"), k)
            for j in range(1, n - k + 1):
                f.put(u, y0 - k - j, P["stone"], k)
        if cheek:
            for u in (-1, f.n):
                f.set(u, y0 - k, P["stone_slab"] + "[type=bottom]", k)
                for j in range(1, n - k + 1):
                    f.set(u, y0 - k - j, P["stone"], k)
    return f


def engawa(c, side, a0, a1, at, P, y=0, w=1, rail=False, stone=None):
    """縁側。床の高さ y+1 の部屋の前へ、半段低い縁側板。stone=沓脱石を置く u"""
    f = Face(c, side, a0, a1, at, P)
    ax = "x" if side in ("east", "west") else "z"
    for d in range(w):
        for u in range(f.n):
            f.set(u, y, S(P["engawa"], type="top", axis=ax), d)
    if rail:
        for u in range(f.n):
            f.set(u, y + 1, P["rail"], w - 1)
    if stone is not None:
        for u in (stone if isinstance(stone, (list, tuple)) else [stone]):
            f.set(u, y, P["stone_slab"] + "[type=bottom]", w)
    return f


def tourou(c, x, y, z, P):
    """石灯籠"""
    for i, s in enumerate(P.furn("tourou")):
        c.set(x, y + i, z, s)


def ido(c, x, y, z, P):
    """井戸: 3x3。石の井桁と小さな屋根、釣瓶"""
    for i in range(3):
        for j in range(3):
            c.set(x + i, y - 1, z + j, P["stone"])
            if (i, j) != (1, 1):
                c.set(x + i, y, z + j, P["stone_wall"] if (i + j) % 2 == 0 else P["stone_slab"] + "[type=double]")
    c.set(x + 1, y - 1, z + 1, "water"); c.set(x + 1, y - 2, z + 1, "water"); c.set(x + 1, y - 3, z + 1, P["stone"])
    for i in (0, 2):
        for k in (1, 2, 3, 4):
            c.set(x + i, y + k, z + 1, P.s("post", axis="y"))
    gable((x - 1, z - 1, x + 3, z + 3), y + 3, "LS", "x").place(c, P["roof"])
    c.set(x + 1, y + 2, z + 1, "chain[axis=y]"); c.set(x + 1, y + 1, z + 1, "composter[level=0]")      # 滑車の綱と釣瓶


def niwa(c, x0, z0, x1, z1, y, P, seed=0, tree=True, sand=.45, keep=()):
    """小さな庭: 白砂と飛び石、刈り込み、灯籠。空いている所だけに作る。y=地面のブロックの段"""
    import random
    r = random.Random(seed * 77 + x0 * 13 + z0)
    cells = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if not c.solid(x, y + 1, z)]
    for x, z in cells:
        e = min(x - x0, x1 - x, z - z0, z1 - z)
        g = hash01(x, z, seed)
        c.set(x, y, z, "ninkai:shirasuna_suji[axis=x]" if e >= 1 and sand > .4 else "moss_block" if g < .6 else "grass_block")
        if e == 0 and g > .45 and (x, z) not in keep:
            c.set(x, y + 1, z, r.choice(P.furn("shiba") + P.furn("shiba") + P.furn("ume") + [S("fern"), S("moss_carpet"), S("fern")]))
    return cells


def matsu(c, x, y, z, h=5, seed=0, leaf="spruce_leaves[persistent=true]", log="spruce_log", lean=(1, 0)):
    """庭木の松: 曲がった幹に、棚のように平たい枝葉を3〜4段"""
    import math
    px, pz = x, z
    for k in range(h):
        c.set(px, y + k, pz, log + "[axis=y]")
        if k in (1, 3) and k < h - 1:
            nx, nz = px + (lean[0] if k == 1 else -lean[0] if h > 5 else 0), pz + (lean[1] if k == 1 else 0)
            if (nx, nz) != (px, pz):
                c.set(nx, y + k, nz, log + "[axis=x]" if nx != px else log + "[axis=z]")
            px, pz = nx, nz
    for i, (dy, ox, oz, rr) in enumerate(((h, 0, 0, 1.6), (h - 2, 2, 1, 1.6), (h - 2, -2, -1, 1.3), (h - 3, 0, 2, 1.2))):
        if dy < 2:
            continue
        qx, qz = px + ox, pz + oz
        c.disc(qx, y + dy, qz, rr, leaf, only="empty")
        c.disc(qx, y + dy + 1, qz, rr - 1, leaf, only="empty")
        n = max(abs(ox), abs(oz))
        for t in range(1, n):
            c.set(px + round(ox * t / n), y + dy, pz + round(oz * t / n), log + ("[axis=x]" if abs(ox) >= abs(oz) else "[axis=z]"))
    c.set(x, y - 1, z, "grass_block")


def kasa(c, x, y, z, P):
    """野点傘(直径およそ3マス)。竹の柄の上に開く"""
    c.set(x, y, z, "bamboo_fence"); c.set(x, y + 1, z, "bamboo_fence")
    c.set(x, y + 2, z, "ninkai:nodate_gasa")


def maki(c, side, a0, a1, at, P, y=0, log="oak_log"):
    """軒下の薪: 壁の前(at)に2段、木口を外へ向けて積む"""
    ax = "z" if side in ("north", "south") else "x"
    for a in range(a0, a1 + 1):
        x, z = (a, at) if ax == "z" else (at, a)
        for k in range(1 if a in (a0, a1) and (a + at) % 2 else 2):
            c.set(x, y + k, z, f"{log if (a + k) % 3 else 'spruce_log'}[axis={ax}]")


def kemuridashi(c, roof, x, z, P):
    """煙出し: 屋根の上の小さな箱。中の炭火から煙が立ちのぼる"""
    y = int(roof.top(x, z))
    c.set(x, y, z, P.s("pillar", axis="y"))
    c.set(x, y + 1, z, "campfire[lit=true]")
    for d in HORIZ:
        dx, _, dz = DIRS[d]
        c.set(x + dx, y + 1, z + dz, P.trap(d, "bottom", True))


def hoshimono(c, x0, x1, z, y, P):
    """物干し: 竹の柱2本に竿、染め布を掛ける"""
    for x in (x0, x1):
        c.fill(x, y, z, x, y + 1, z, "bamboo_fence")
    c.fill(x0, y + 2, z, x1, y + 2, z, "ninkai:hashira[axis=x]")
    for i, x in enumerate(range(x0 + 1, x1)):
        c.set(x, y + 1, z, ("ninkai:noren_ai", "ninkai:noren_kaki", "ninkai:noren_shu", "ninkai:noren_muji")[i % 4] + "[facing=south]")


def endai(c, side, a0, a1, at, P, y=0):
    """縁台: 緋毛氈を敷いた腰掛け"""
    f = Face(c, side, a0, a1, at, P)
    for u in range(f.n):
        f.set(u, y, P.trap(side, "top", False, "spruce") if 0 < u < f.n - 1 else S("spruce_slab[type=top]"))
        f.set(u, y + 1, "red_carpet")
    return f


def hakokaidan(c, cells, y, d, P, wood="spruce"):
    """箱階段: cells を下から順に、1段ずつ上る。d=上っていく向き。段の下は抽斗(樽)と戸棚で埋める"""
    side = CW[d]
    for k, (x, z) in enumerate(cells):
        c.set(x, y + k, z, S(wood + "_stairs", facing=d, half="bottom", shape="straight"))
        for j in range(k):
            c.set(x, y + j, z, S("barrel", facing=side) if (j + k) % 2 else S(wood + "_planks"))
        for j in range(1, 3):
            q = (x, y + k + j, z)
            c.set(*q, "air")
