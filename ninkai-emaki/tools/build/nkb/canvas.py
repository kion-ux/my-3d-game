"""設計図のキャンバス。

座標: x=東, y=上, z=南。**建物の正面は南(+z)**。y=0 が床(歩く高さ)の段、y=-1 が地表のブロックの段。
セルの値: State=そのブロック / AIR=空気で掘り抜く / 無い=地形をそのまま残す。
"""
import math
import random

from .state import AIR, DIRS, HORIZ, OPP, S, State, cw


class Canvas:
    def __init__(self, seed=0):
        self.b = {}          # (x,y,z) -> State
        self.be = {}         # (x,y,z) -> dict (ブロックエンティティのNBT)
        self.marks = []      # [種類, (x,y,z), dict]
        self.rng = random.Random(seed)
        self.meta = {}

    # ------------------------------------------------ 基本
    def set(self, x, y, z, s, **kw):
        if s is None:
            self.b.pop((x, y, z), None)
            self.be.pop((x, y, z), None)
            return
        self.b[(x, y, z)] = S(s, **kw)
        self.be.pop((x, y, z), None)

    def get(self, x, y, z):
        return self.b.get((x, y, z))

    def solid(self, x, y, z):
        s = self.b.get((x, y, z))
        return s is not None and s is not AIR

    def put(self, x, y, z, s, **kw):
        """空いている所にだけ置く"""
        if not self.solid(x, y, z):
            self.set(x, y, z, s, **kw)

    def fill(self, x0, y0, z0, x1, y1, z1, s, only=None, **kw):
        s = S(s, **kw) if s is not None else None
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if only == "empty" and self.solid(x, y, z):
                        continue
                    self.set(x, y, z, s)

    def air(self, x0, y0, z0, x1, y1, z1, keep=True):
        """空気で掘り抜く。keep=True なら既に置いた物は残す"""
        self.fill(x0, y0, z0, x1, y1, z1, AIR, only="empty" if keep else None)

    def frame(self, x0, y0, z0, x1, y1, z1, s, **kw):
        """水平断面の外周だけ(壁)"""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, z0, s, **kw); self.set(x, y, z1, s, **kw)
            for z in range(z0, z1 + 1):
                self.set(x0, y, z, s, **kw); self.set(x1, y, z, s, **kw)

    def line(self, p, q, s, **kw):
        """3次元の線分"""
        n = max(abs(q[i] - p[i]) for i in range(3)) or 1
        for i in range(n + 1):
            self.set(*(round(p[k] + (q[k] - p[k]) * i / n) for k in range(3)), s, **kw)

    def disc(self, cx, y, cz, r, s, r_in=-1.0, only=None, **kw):
        """円盤/輪。r は 0.5 刻みの実数を使うと形が整う"""
        s = S(s, **kw)
        R = int(math.ceil(r))
        for x in range(math.floor(cx) - R, math.ceil(cx) + R + 1):
            for z in range(math.floor(cz) - R, math.ceil(cz) + R + 1):
                d = math.hypot(x - cx, z - cz)
                if d <= r and d > r_in and not (only == "empty" and self.solid(x, y, z)):
                    self.set(x, y, z, s)

    def cylinder(self, cx, y0, y1, cz, r, s, r_in=-1.0, **kw):
        for y in range(y0, y1 + 1):
            self.disc(cx, y, cz, r, s, r_in, **kw)

    def ellipsoid(self, cx, cy, cz, rx, ry, rz, s, hollow=0.0, noise=0.0, only=None, choose=None):
        """楕円体。hollow=殻の厚み(0なら中身あり) noise=輪郭の乱れ choose(x,y,z,t)->State で塗り分け"""
        for x in range(math.floor(cx - rx - 1), math.ceil(cx + rx + 1) + 1):
            for y in range(math.floor(cy - ry - 1), math.ceil(cy + ry + 1) + 1):
                for z in range(math.floor(cz - rz - 1), math.ceil(cz + rz + 1) + 1):
                    t = math.sqrt(((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2)
                    if noise:
                        t += (vnoise(x * .45, y * .45, z * .45) - .5) * noise
                    if t <= 1.0 and (not hollow or t > 1.0 - hollow / min(rx, ry, rz)):
                        if only == "empty" and self.solid(x, y, z):
                            continue
                        self.set(x, y, z, choose(x, y, z, t) if choose else s)

    def dome(self, cx, y, cz, r, h, s, hollow=1.0, **kw):
        """半球(扁平率は h/r)。y が底の段"""
        for yy in range(0, int(math.ceil(h)) + 1):
            k = 1 - (yy / h) ** 2 if yy <= h else -1
            if k <= 0:
                continue
            rr = r * math.sqrt(k)
            k2 = 1 - ((yy + 1) / h) ** 2
            inner = r * math.sqrt(k2) - 0.01 if k2 > 0 else -1.0
            self.disc(cx, y + yy, cz, rr, s, min(rr - hollow, inner) if hollow else -1.0, **kw)

    # ------------------------------------------------ 選んで塗る
    def scatter(self, cells, table, p=1.0):
        """cells の座標へ、重み付き表 [(State or None, 重み)…] から選んで置く"""
        st = [t[0] for t in table]; w = [t[1] for t in table]
        for c in cells:
            if self.rng.random() < p:
                s = self.rng.choices(st, w)[0]
                if s is not None:
                    self.set(*c, s)

    def replace(self, frm, table, p=1.0, box=None, cond=None):
        """既存のブロックを確率で置き換える(風化)。frm=状態/名前の集合"""
        names = {S(f).name for f in (frm if isinstance(frm, (list, tuple, set)) else [frm])}
        table = [(table, 1)] if isinstance(table, (str, State)) else table
        st = [S(t[0]) if t[0] is not None else None for t in table]; w = [t[1] for t in table]
        for c in sorted(self.b):
            s = self.b[c]
            if s.name in names and (box is None or all(box[i] <= c[i] <= box[i + 3] for i in range(3))) and (cond is None or cond(*c)):
                if self.rng.random() < p:
                    n = self.rng.choices(st, w)[0]
                    if n is not None:
                        self.b[c] = n.with_(**{k: v for k, v in s.props.items() if k in ("facing", "half", "shape", "type", "axis", "waterlogged")
                                               and (k in n.props or n.id.endswith(("stairs", "slab", "log", "wood", "wall", "trapdoor")))}) if s.props else n

    # ------------------------------------------------ 目印
    def mark(self, kind, x, y, z, **data):
        """目印。種類: npc / chest(実体は loot() を使う) / anchor / path / light …"""
        self.marks.append([kind, (x, y, z), data])

    def npc(self, x, y, z, role, facing="south", **data):
        self.mark("npc", x, y, z, role=role, facing=facing, **data)

    def loot(self, x, y, z, table, block="barrel", facing="south", **kw):
        """宝箱・樽。中身は開けた時に戦利品表から決まる"""
        s = S(block, facing=facing, **kw)
        self.set(x, y, z, s)
        self.be[(x, y, z)] = {"id": s.name if s.id in ("barrel", "chest") else "minecraft:" + s.id, "LootTable": table}

    def entity(self, x, y, z, s, nbt, **kw):
        self.set(x, y, z, s, **kw)
        self.be[(x, y, z)] = nbt

    def light(self, x, y, z, level=12):
        """見えない光源(空いている所だけ)"""
        if not self.solid(x, y, z):
            self.set(x, y, z, "light", level=level, waterlogged="false")

    # ------------------------------------------------ 貼り付け
    def bounds(self):
        if not self.b:
            return (0, 0, 0, 0, 0, 0)
        xs, ys, zs = zip(*self.b)
        return min(xs), min(ys), min(zs), max(xs), max(ys), max(zs)

    def turned(self, rot=0, mirror=False):
        """原点(0,*,0)まわりに回した複製。mirror は回す前に x を反転"""
        o = Canvas()
        o.rng = self.rng
        o.meta = dict(self.meta)

        def m(p):
            x, y, z = p
            if mirror:
                x = -x
            for _ in range(rot % 4):
                x, z = -z, x          # 上から見て時計回り
            return x, y, z

        for p, s in self.b.items():
            o.b[m(p)] = (s.mirror_x() if mirror else s).rotate(rot)
        for p, d in self.be.items():
            o.be[m(p)] = d
        for k, p, d in self.marks:
            d = dict(d)
            for f in ("facing",):
                if f in d:
                    v = d[f]
                    if mirror:
                        v = {"east": "west", "west": "east"}.get(v, v)
                    d[f] = cw(v, rot)
            o.marks.append([k, m(p), d])
        return o

    def paste(self, other, x, y, z, rot=0, mirror=False, only=None):
        """別の設計図を重ねる。only="empty" なら空きにだけ"""
        o = other.turned(rot, mirror) if rot % 4 or mirror else other
        for (a, b, c), s in o.b.items():
            p = (a + x, b + y, c + z)
            if only == "empty" and self.solid(*p):
                continue
            if s is AIR and self.solid(*p):
                continue
            self.b[p] = s
            self.be.pop(p, None)
            if (a, b, c) in o.be:
                self.be[p] = o.be[(a, b, c)]
        for k, (a, b, c), d in o.marks:
            self.marks.append([k, (a + x, b + y, c + z), d])
        return self

    def moved(self, dx, dy, dz):
        o = Canvas()
        o.rng = self.rng
        o.meta = dict(self.meta)
        return o.paste(self, dx, dy, dz)

    # ------------------------------------------------ 仕上げ
    def finalize(self):
        """柵・塀・板ガラス・階段の角など、隣で決まる形を確定させる(ゲーム内と同じ規則)"""
        from .connect import resolve
        resolve(self)
        return self


# ---------------------------------------------------------------- 雑音
def _h(x, y, z, seed=0):
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 0xFFFFFF


def hash01(x, y=0, z=0, seed=0):
    """座標から決まる 0..1 の乱数"""
    return _h(int(x), int(y), int(z), seed)


def vnoise(x, y=0.0, z=0.0, seed=0):
    """なめらかな値雑音 0..1"""
    X, Y, Z = math.floor(x), math.floor(y), math.floor(z)
    f = [t * t * (3 - 2 * t) for t in (x - X, y - Y, z - Z)]
    v = 0.0
    for i in (0, 1):
        for j in (0, 1):
            for k in (0, 1):
                w = (f[0] if i else 1 - f[0]) * (f[1] if j else 1 - f[1]) * (f[2] if k else 1 - f[2])
                if w:
                    v += w * _h(X + i, Y + j, Z + k, seed)
    return v
