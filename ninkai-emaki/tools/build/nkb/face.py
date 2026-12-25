"""壁を「立面図」で描く。1文字=1ブロック。上の行ほど高い。

    f = Face(c, "south", 0, 12, z=8, P)          # 南を向く壁。外から見て左が u=0
    f.draw(3, ["========",                        # 一番上の行が y=3
               "|ww|rr|w",
               "|ss|kk|w",
               "|ss|bb|b"])
    f.draw(3, [...], d=1)                         # d=壁から外へ何マス出すか(-1 なら引っ込む)

字の表は LEGEND。大文字は灯りの入った窓・障子。文字を足すには draw(..., legend={"X": 状態 or 関数(face,u,y,d)})。
状態の facing/axis には out(外) in(内) left right / along(壁沿い) thru(壁を貫く) が書ける。
"""
from .state import CW, DIRS, OPP, S

DOORS = "sSfdaF"      # 上下2マスで1枚の戸
LEGEND = {
    "|": ("pillar", dict(axis="y")), "i": ("post", dict(axis="y")), "=": ("pillar", dict(axis="along")), "~": ("post", dict(axis="along")), "+": ("post", dict(axis="thru")),
    "w": "wall", "v": "wall_v", "h": "wall_h", "p": "plain", "b": "board", "B": "siding", "y": "char", "n": "namako", "o": "stone",
    "-": ("slab", "bottom"), "_": ("slab", "top"), "#": ("plank",),
    "k": ("koushi", dict(facing="out", lit=False)), "K": ("koushi", dict(facing="out", lit=True)), "r": ("renji", dict(facing="out", lit=False)), "R": ("renji", dict(facing="out", lit=True)),
    "q": ("koushi", dict(facing="in", lit=False)), "Q": ("koushi", dict(facing="in", lit=True)),
    "c": ("mushiko", dict(facing="out", lit=False)), "C": ("mushiko", dict(facing="out", lit=True)),
    "s": ("shouji", dict(lit=False)), "S": ("shouji", dict(lit=True)), "f": ("fusuma", {}), "F": ("fusuma2", {}), "d": ("koushido", {}), "a": ("amado", {}),
    "N": ("noren", dict(facing="out")), "M": ("misu", dict(facing="out", open=False)), "x": ("rail", {}), "t": ("stone_wall", {}),
    ".": "AIR", " ": None,
}


class Face:
    def __init__(self, c, side, a0, a1, at, pal):
        """side=外の向き。a0..a1=壁の走る座標の範囲(南北面なら x、東西面なら z)、at=もう一方の座標"""
        self.c, self.out, self.a0, self.a1, self.at, self.P = c, side, min(a0, a1), max(a0, a1), at, pal
        self.right = CW[OPP[side]]            # 外から見て右
        self.n = self.a1 - self.a0 + 1
        self.dx, _, self.dz = DIRS[side]
        self.rx, _, self.rz = DIRS[self.right]
        self.u0 = self.a0 if (self.rx + self.rz) > 0 else self.a1

    def pos(self, u, y, d=0):
        a = self.u0 + u * (self.rx + self.rz)
        return (a, y, self.at + d * self.dz) if self.dz else (self.at + d * self.dx, y, a)

    def dir(self, v):
        return {"out": self.out, "in": OPP[self.out], "right": self.right, "left": OPP[self.right]}.get(v, v)

    def orient(self, s):
        """out/in/left/right/along/thru を方角へ"""
        s = S(s)
        q = {}
        for k, v in s.props.items():
            if k == "facing" and v in ("out", "in", "left", "right"):
                q[k] = self.dir(v)
            elif k == "axis" and v in ("along", "thru"):
                q[k] = "x" if (v == "along") == bool(self.dz) else "z"
        return s.with_(**q) if q else s

    def set(self, u, y, s, d=0, **kw):
        p = self.pos(u, y, d)
        self.c.set(*p, None if s is None else self.orient(S(s, **kw)))
        return p

    def put(self, u, y, s, d=0, **kw):
        if not self.c.solid(*self.pos(u, y, d)):
            self.set(u, y, s, d, **kw)

    def get(self, u, y, d=0):
        return self.c.get(*self.pos(u, y, d))

    def rect(self, u0, y0, u1, y1, s, d=0, **kw):
        for u in range(u0, u1 + 1):
            for y in range(y0, y1 + 1):
                self.set(u, y, s, d, **kw)

    def door(self, u, y, w=2, role="koushido", d=0, open=(), lit=None):
        """引き戸を w 枚。左右交互の溝で、開くと隣の戸か壁の前へ重なる。open=開けておく戸の番号"""
        s = self.P[role] if ":" not in role else role
        for i in range(w):
            left = i % 2 == 0 if w > 1 else True
            for h, half in enumerate(("lower", "upper")):
                kw = dict(half=half, hinge="left" if left else "right", open=i in open, powered="false")
                if lit is not None:
                    kw["lit"] = lit
                self.set(u + i, y + h, S(s, facing="in", **kw), d)

    def draw(self, ytop, rows, d=0, legend=None, u=0):
        L = {**LEGEND, **(legend or {})}
        g = {(i, ytop - j): ch for j, r in enumerate(rows) for i, ch in enumerate(r)}
        for (i, y), ch in g.items():
            v = L[ch] if ch in L else ch
            if v is None:
                continue
            if ch == "=" and d == 0 and "=" not in (legend or {}) and i + u in (0, self.n - 1):
                self.set(i + u, y, S(self.P["pillar"], axis="y"), 0)   # 出隅は柱を通す(木口を見せない)
                continue
            if ch in DOORS and not (legend and ch in legend):
                b = 0
                while g.get((i, y - b - 1)) == ch:
                    b += 1
                k = 0
                while g.get((i - k - 1, y)) == ch:
                    k += 1
                role, kw = v
                self.set(i + u, y, S(self.P[role] if role in self.P else self.P["fusuma"], facing="in", half="lower" if b % 2 == 0 else "upper",
                                     hinge="left" if k % 2 == 0 else "right", open="false", powered="false", **kw), d)
                continue
            if callable(v):
                v(self, i + u, y, d)
                continue
            if v == "AIR":
                s = S("air")
            elif isinstance(v, tuple):
                if v[0] in ("slab", "plank"):
                    s = getattr(self.P, v[0])(*v[1:])
                else:
                    s = S(self.P[v[0]], **v[1])
            else:
                s = S(self.P[v]) if v in self.P else S(v)
            self.set(i + u, y, s, d)
        return self

    # ------------------------------------------------ 部品
    def posts(self, us, y0, y1, d=1, foot=True, role="post"):
        """壁の前に立つ柱の列。foot=True なら一番下を礎石にする"""
        for u in us:
            for y in range(y0, y1 + 1):
                self.set(u, y, S(self.P[role], axis="y"), d)
            if foot:
                x, _, z = self.pos(u, y0, d)
                self.c.set(x, y0 - 1, z, self.P["stone"])

    def lanterns(self, us, y, d=1, drop=0):
        """軒や梁から提灯を吊る。drop=鎖の長さ"""
        for u in us:
            for k in range(drop):
                self.set(u, y + drop - k, "chain[axis=y]", d)
            self.set(u, y, self.P.furn("chouchin")[0], d, facing="out")

    def beam(self, u0, u1, y, d=1, type="bottom", wood=None):
        for u in range(u0, u1 + 1):
            self.set(u, y, self.P.slab(type, wood), d)

    def maru(self, u, y, n=4, d=0, wall=None, lit=True):
        """丸窓: 一辺 n(3〜5) の四角の隅を階段で落とし、中は明かり障子。u,y は左下"""
        w = wall or self.P["plain"]
        for i in range(n):
            for j in range(n):
                if i in (0, n - 1) and j in (0, n - 1):
                    self.set(u + i, y + j, S(w + "_stairs", facing="left" if i == 0 else "right", half="bottom" if j == 0 else "top", shape="straight"), d)
                else:
                    self.set(u + i, y + j, S(self.P["koushi"], facing="out", lit=lit), d)

    def eave(self, u0, u1, y, n=3, prof="LLS", d=0, tile=None, wrap=()):
        """庇。壁の1マス外から n マス出す。wrap=("left","right") で横へ回す"""
        from .roof import skirt
        (xa, _, za), (xb, _, zb) = self.pos(u0, 0, d + 1), self.pos(u1, 0, d + n)
        r = skirt((min(xa, xb), min(za, zb), max(xa, xb), max(za, zb)), y, n, prof, (self.out,) + tuple(self.dir(w) for w in wrap))
        return r.place(self.c, tile or self.P["roof"])

    def degoushi(self, u0, u1, y0, y1, d=1, lit=True, slab=True):
        """出格子: 壁から張り出した格子窓。下に台、上に小庇の板"""
        w = self.P["koushi"]
        for u in range(u0, u1 + 1):
            for y in range(y0, y1 + 1):
                self.set(u, y, S(w, facing="out", lit=lit), d)
            if slab:
                self.set(u, y0 - 1, self.P.slab("top"), d)
                self.set(u, y1 + 1, self.P.slab("bottom"), d)

    def kanban(self, u, y, kind, d=1):
        """袖看板: 壁から突き出し、下の段へ垂れる(y と y-1 を使う)。kind=cha gofuku kusuri kaji yado yu yorozu meshi"""
        self.set(u, y, "ninkai:kanban_" + kind, d, facing="out")

    def kumimono(self, u0, u1, y, every=2, d=1, red=False, first=0):
        """軒下の組物を1段並べる。every マスごとに斗栱、間は出桁"""
        r = "_shu" if red else ""
        for u in range(u0, u1 + 1):
            self.set(u, y, ("ninkai:tokyou" if (u - u0 - first) % every == 0 else "ninkai:dashigeta") + r, d, facing="out")

    def mon(self, u, y, sato=None, d=1):
        """里の紋の額(3x3)。中心を置く"""
        self.set(u, y, "ninkai:mon_" + (sato or self.P["sato"]), d, facing="out")
