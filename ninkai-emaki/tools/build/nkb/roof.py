"""屋根。軒先の矩形と断面(反り)を決めれば、斜面・緩い斜面・軒・隅棟・谷・棟・鬼瓦を正しい向きと角で葺く。

    r = irimoya((-2, -2, 14, 10), y=8, prof="LLSS", axis="x", rings=3)
    r = merge(r, gable((4, 5, 10, 14), y=8, prof="LLSS", axis="z"))   # 別の棟を差し込む(谷は自動)
    r.place(c, "yane_sumi")
    r.gable_wall(c, cells, y0, "ninkai:shinkabe")                      # 妻壁を屋根の裏まで立ち上げる

- 矩形は (x0, z0, x1, z1) で、**軒の出と螻羽(けらば)の出を含む**。y は軒先のブロックの段。
- 断面は軒から上へ1文字1マス: L=緩い(1マスで半段) S=45度。最後の文字が棟まで続く。L は2つ1組で1段上がる。
  "LLS"=軒が反った町家 / "LLLLS"=社寺の深い反り / "S"=急な茅葺き / "LLSLL"=唐破風のむくり。
"""
from .state import CCW, CW, OPP, S


class Prof:
    """断面。n=軒から棟までのマス数に合わせ、端数の L を直して使う"""

    def __init__(self, s, n):
        s = (s + s[-1] * n)[:n]
        out, i = [], 0
        while i < n:
            if s[i] == "L":
                if i + 1 < n and s[i + 1] == "L":
                    out += ["L", "L"]
                    i += 2
                    continue
                out.append("S" if i + 1 < n or n > 1 else "L")
            else:
                out.append("S")
            i += 1
        self.s, self.y, h = out, [], 0.0
        self.top = []
        for k, ch in enumerate(out):
            self.y.append(int(h))
            h += .5 if ch == "L" else 1
            self.top.append(h)

    def cell(self, k):
        """(段, 部材, half)"""
        low = self.s[k] == "L"
        half = "top" if low and self.top[k] % 1 == 0 else "bottom"
        return self.y[k], ("yuru" if low else "") + ("_noki" if k == 0 and low else "noki" if k == 0 else ""), half


class Tile:
    __slots__ = ("y", "part", "half", "f", "g", "inner", "top")

    def __init__(self, y, part, half, f, g=None, inner=False, top=0.0):
        self.y, self.part, self.half, self.f, self.g, self.inner, self.top = y, part, half, f, g, inner, top

    def props(self):
        """facing/shape。f,g=上っていく2方向(g が無ければ真っすぐ)"""
        if self.g is None:
            return dict(facing=self.f, shape="straight")
        f, g = (self.f, self.g) if self.f in ("north", "south") else (self.g, self.f)
        return dict(facing=f, shape=("inner_" if self.inner else "outer_") + ("left" if CCW[f] == g else "right"))


class Roof:
    def __init__(self):
        self.t = {}          # (x,z) -> Tile
        self.over = {}       # (x,z) -> Tile  入母屋の妻の下に残る裾(別の段に重なる)
        self.ridge = {}      # (x,y,z) -> (部材, props)
        self.apex = []       # 宝形の頂 (x,y,z)
        self.y0 = None

    def under(self, x, z):
        """屋根裏の高さ: この列で屋根材がある一番下の段。無ければ None"""
        l = [t.y for t in (self.t.get((x, z)), self.over.get((x, z))) if t]
        l += [y for (a, y, b) in self.ridge if a == x and b == z] if not l else []
        return min(l) if l else None

    def top(self, x, z):
        t = self.t.get((x, z))
        return t.top if t else max([y + 1 for (a, y, b) in self.ridge if (a, b) == (x, z)], default=None)

    def move(self, dx, dy, dz):
        o = Roof()
        for n in ("t", "over"):
            for (x, z), t in getattr(self, n).items():
                getattr(o, n)[x + dx, z + dz] = Tile(t.y + dy, t.part, t.half, t.f, t.g, t.inner, t.top + dy)
        o.ridge = {(x + dx, y + dy, z + dz): v for (x, y, z), v in self.ridge.items()}
        o.apex = [(x + dx, y + dy, z + dz) for x, y, z in self.apex]
        return o

    def place(self, c, tile, ridge=None, finial=None):
        """葺く。tile="ninkai:yane_sumi" のような屋根一族の名"""
        tile = tile if ":" in tile else "ninkai:" + tile
        ridge = ridge or tile
        for m in (self.over, self.t):
            for (x, z), t in m.items():
                c.set(x, t.y, z, tile + ("_" + t.part.strip("_") if t.part else ""), half=t.half, **t.props())
        for (x, y, z), (part, p) in self.ridge.items():
            c.set(x, y, z, f"{ridge if ':' in ridge else 'ninkai:' + ridge}_{part}", **p)
        for x, y, z in self.apex:
            for i, s in enumerate(finial or [tile + "_slab[type=bottom]"]):
                c.set(x, y + i, z, s)
        return self

    def gable_wall(self, c, cells, y0, s, **kw):
        """cells の列を y0 から屋根の裏まで積む(既にある物は残す)"""
        for x, z in cells:
            u = self.under(x, z)
            if u is not None:
                for y in range(y0, u):
                    c.put(x, y, z, s, **kw)
        return self

    def ceiling(self, c, rect, s, **kw):
        """屋根の真下に天井(または屋根裏の空気)を張る"""
        for x in range(rect[0], rect[2] + 1):
            for z in range(rect[1], rect[3] + 1):
                u = self.under(x, z)
                if u is not None:
                    c.put(x, u - 1, z, s, **kw)


def _tile(prof, y, k, f, g=None, inner=False):
    dy, part, half = prof.cell(k)
    return Tile(y + dy, part, half, f, g, inner, y + prof.top[k])


def _ridge_line(r, cells, axis, y, pair=None):
    """棟を渡す。cells は棟方向に並ぶ (x,z)。両端は鬼瓦"""
    for i, (x, z) in enumerate(cells):
        ends = [("west" if axis == "x" else "north")] if i == 0 else []
        ends += [("east" if axis == "x" else "south")] if i == len(cells) - 1 else []
        p = dict(pair=pair or "none")
        if ends and len(cells) > 1:
            r.ridge[x, y, z] = ("oni", dict(facing=ends[0], **p))
        else:
            r.ridge[x, y, z] = ("mune", dict(axis=axis, **p))


def gable(rect, y, prof="LLS", axis="x"):
    """切妻。axis=棟の走る向き"""
    x0, z0, x1, z1 = rect
    r = Roof()
    a0, a1 = (z0, z1) if axis == "x" else (x0, x1)
    w = a1 - a0 + 1
    p = Prof(prof, max(1, w // 2))
    up, dn = ("south", "north") if axis == "x" else ("east", "west")
    run = range(x0, x1 + 1) if axis == "x" else range(z0, z1 + 1)
    at = (lambda s, a: (s, a)) if axis == "x" else (lambda s, a: (a, s))
    for s in run:
        for k in range(w // 2):
            r.t[at(s, a0 + k)] = _tile(p, y, k, up)
            r.t[at(s, a1 - k)] = _tile(p, y, k, dn)
    h = y + int(p.top[-1])
    if w % 2:
        _ridge_line(r, [at(s, a0 + w // 2) for s in run], axis, h)
    else:
        lo, hi = ("south", "north") if axis == "x" else ("east", "west")
        _ridge_line(r, [at(s, a0 + w // 2 - 1) for s in run], axis, h, lo)
        _ridge_line(r, [at(s, a0 + w // 2) for s in run], axis, h, hi)
    r.y0 = y
    return r


def _ring(r, rect, y, p, k, sides=None):
    """矩形の外周1周分の斜面。sides で面を絞る(庇)"""
    x0, z0, x1, z1 = rect
    side = {"north": z0, "south": z1, "west": x0, "east": x1}
    use = sides or side
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            on = [d for d in ("north", "south", "west", "east") if d in use and (z if d in ("north", "south") else x) == side[d]]
            if not on:
                continue
            f = OPP[on[0]]
            g = next((OPP[d] for d in on[1:] if (d in ("north", "south")) != (on[0] in ("north", "south"))), None)
            r.t[x, z] = _tile(p, y, k, f, g)


def hip(rect, y, prof="LLS"):
    """寄棟。正方形なら宝形"""
    x0, z0, x1, z1 = rect
    w, d = x1 - x0 + 1, z1 - z0 + 1
    n = min(w, d) // 2
    p, r = Prof(prof, max(1, n)), Roof()
    for k in range(n):
        _ring(r, (x0 + k, z0 + k, x1 - k, z1 - k), y, p, k)
    h = y + int(p.top[-1])
    if w == d:
        if w % 2:
            r.apex.append((x0 + n, h, z0 + n))
        else:
            r.apex += [(x0 + n - 1 + i, h, z0 + n - 1 + j) for i in (0, 1) for j in (0, 1)]
    else:
        axis = "x" if w > d else "z"
        at = (lambda s, a: (s, a)) if axis == "x" else (lambda s, a: (a, s))
        s0, s1, a0 = (x0, x1, z0) if axis == "x" else (z0, z1, x0)
        if min(w, d) % 2:
            _ridge_line(r, [at(s, a0 + n) for s in range(s0 + n, s1 - n + 1)], axis, h)
        else:
            lo, hi = ("south", "north") if axis == "x" else ("east", "west")
            run = range(s0 + n, s1 - n + 1)
            _ridge_line(r, [at(s, a0 + n - 1) for s in run], axis, h, lo)
            _ridge_line(r, [at(s, a0 + n) for s in run], axis, h, hi)
    r.y0 = y
    return r


def irimoya(rect, y, prof="LLS", axis="x", rings=3, wall=None):
    """入母屋: 下 rings 周は四方へ葺き下ろし、上は切妻。wall を渡すと妻の三角壁の (x,z) がそこへ入る"""
    x0, z0, x1, z1 = rect
    w = (z1 - z0 if axis == "x" else x1 - x0) + 1
    n = w // 2
    rings = min(rings, n - 1)
    p, r = Prof(prof, n), Roof()
    for k in range(rings):
        _ring(r, (x0 + k, z0 + k, x1 - k, z1 - k), y, p, k)
    inner = (x0 + rings, z0, x1 - rings, z1) if axis == "x" else (x0, z0 + rings, x1, z1 - rings)
    g = gable(inner, y, prof, axis)
    for (x, z), t in g.t.items():
        k = min(z - z0, z1 - z) if axis == "x" else min(x - x0, x1 - x)
        if k >= rings:
            r.t[x, z] = t
    r.ridge.update(g.ridge)
    # 妻の足元: 裾の斜面をもう1周、螻羽の下へ潜らせる
    dirs = (("west", x0 + rings, "east"), ("east", x1 - rings, "west")) if axis == "x" else (("north", z0 + rings, "south"), ("south", z1 - rings, "north"))
    for _, s, f in dirs:
        a0, a1 = (z0, z1) if axis == "x" else (x0, x1)
        for a in range(a0 + rings + 1, a1 - rings):
            r.over[(s, a) if axis == "x" else (a, s)] = _tile(p, y, rings, f)
        if wall is not None:
            i = s + (1 if f in ("east", "south") else -1)
            wall += [(i, a) if axis == "x" else (a, i) for a in range(a0 + rings, a1 - rings + 1)]
    r.y0 = y
    return r


def skirt(rect, y, n=2, prof="LL", sides=("south",)):
    """庇・裳階。rect は軒先の矩形、n=奥行き。sides の面だけに付ける"""
    x0, z0, x1, z1 = rect
    p, r = Prof(prof, n), Roof()
    for k in range(n):
        q = (x0 + (k if "west" in sides else 0), z0 + (k if "north" in sides else 0), x1 - (k if "east" in sides else 0), z1 - (k if "south" in sides else 0))
        _ring(r, q, y, p, k, sides)
    r.y0 = y
    return r


def merge(*roofs):
    """屋根どうしを突き合わせる。高い方が残り、同じ高さで直角に出会う所は谷になる"""
    out = Roof()
    for r in roofs:
        top = {(x, z): t.top for (x, z), t in out.t.items()}
        rtop = {(x, z): t.top for (x, z), t in r.t.items()}
        for (x, y, z), v in r.ridge.items():
            rtop[x, z] = max(rtop.get((x, z), 0), y + .9)
        for (x, y, z) in out.ridge:
            top[x, z] = max(top.get((x, z), 0), y + .9)
        for q, t in r.t.items():
            o = out.t.get(q)
            if q not in top or t.top > top[q]:
                out.t[q] = t
                out.over.pop(q, None)
            elif o and t.top == o.top and t.half == o.half and t.y == o.y and not o.g and not t.g and t.f not in (o.f, OPP[o.f]):
                out.t[q] = Tile(o.y, o.part if "noki" not in o.part else t.part, o.half, o.f, t.f, True, o.top)
        for q in list(out.ridge):
            if rtop.get((q[0], q[2]), -9) > q[1] + .95:
                del out.ridge[q]
        for q, v in r.ridge.items():
            if top.get((q[0], q[2]), -9) < q[1] + .95:
                out.ridge[q] = v
                t = out.t.get((q[0], q[2]))
                if t and t.top > q[1] + 1:
                    del out.ridge[q]
                elif t and t.y == q[1]:
                    del out.t[q[0], q[2]]
        for q, t in r.over.items():
            if top.get(q, -9) < t.top:
                out.over[q] = t
        out.apex += [a for a in r.apex if top.get((a[0], a[2]), -9) <= a[1]]
    # 他の屋根へ潜った棟の端は、鬼瓦ではなく棟のまま突き当てる
    for (x, y, z), (part, p) in list(out.ridge.items()):
        if part == "oni":
            dx, dz = {"west": (-1, 0), "east": (1, 0), "north": (0, -1), "south": (0, 1)}[p["facing"]]
            t = out.t.get((x + dx, z + dz))
            if t and t.top > y + .5:
                out.ridge[x, y, z] = ("mune", dict(axis="x" if dx else "z", pair=p["pair"]))
    out.y0 = min(r.y0 for r in roofs)
    return out
