"""土遁の岩の彫刻。その場のブロックの絵を貼って描くので、ここでは形と陰(くぼみの暗さ)だけを作る。

    python3 tools/nk/content/fx_doton.py [名前…] [--view 出力.png]

書き出し先 assets/ninkai/fx_mesh/doton/<名前>.json。Java 側は client/jutsu/doton/RockMesh が読む。
単位はブロック。+Z=正面 +Y=上 +X=正面から見て左（FxDraw.face の約束と同じ）。
部品(part)ごとに分けてあるので、砕ける時は部品がそのまま岩片になって飛ぶ。
形式: {"parts":[{"c":[x,y,z],"v":[x,y,z,u,v,陰, …頂点4つで1面]}]}  座標は 1/512 ブロック、u/v/陰は 0..255
"""
import json
import math
import os
import sys

import numpy as np
from numba import njit

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../..'))
OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/fx_mesh/doton')


def V(*a):
    return np.array(a, float)


def norm(v):
    return v / max(np.linalg.norm(v), 1e-9)


@njit(cache=True, fastmath=True)
def _occ(P, D, W, a, e1, e2, reach):
    """各点から見て、近くの面にどれだけ囲まれているか"""
    out = np.zeros(len(P))
    for i in range(len(P)):
        hit = 0.0
        for k in range(len(D)):
            d, best = D[k], reach
            for t in range(len(a)):
                hx = d[1] * e2[t, 2] - d[2] * e2[t, 1]
                hy = d[2] * e2[t, 0] - d[0] * e2[t, 2]
                hz = d[0] * e2[t, 1] - d[1] * e2[t, 0]
                det = e1[t, 0] * hx + e1[t, 1] * hy + e1[t, 2] * hz
                if abs(det) < 1e-9:
                    continue
                f = 1 / det
                sx, sy, sz = P[i, 0] - a[t, 0], P[i, 1] - a[t, 1], P[i, 2] - a[t, 2]
                u = f * (sx * hx + sy * hy + sz * hz)
                if u < 0 or u > 1:
                    continue
                qx, qy, qz = sy * e1[t, 2] - sz * e1[t, 1], sz * e1[t, 0] - sx * e1[t, 2], sx * e1[t, 1] - sy * e1[t, 0]
                v = f * (qx * d[0] + qy * d[1] + qz * d[2])
                if v < 0 or u + v > 1:
                    continue
                w = f * (e2[t, 0] * qx + e2[t, 1] * qy + e2[t, 2] * qz)
                if 1e-4 < w < best:
                    best = w
            if best < reach:
                hit += W[k] * math.sqrt(1 - best / reach)
        out[i] = 1 - hit / W.sum()
    return out


class Sculpt:
    def __init__(self, seed=1, chip=.03):
        self.parts, self.r, self.chip = [], np.random.default_rng(seed), chip
        self.cur = None

    def part(self):
        self.cur = []
        self.parts.append(self.cur)
        return self

    def quad(self, a, b, c, d, shade=1.0):
        if self.cur is None:
            self.part()
        self.cur.append((np.array([a, b, c, d], float), shade))

    def hull(self, secs, k=8, sq=.35, chip=None, caps=(True, True), up=V(0, 1, 0), shade=1.0, turn=0.0):
        """断面を並べた塊。secs=[(中心, 横の半径, 縦の半径[, 向き])…]。sq 0=楕円 1=四角。chip=欠けの深さ"""
        chip = self.chip if chip is None else chip
        cs = [np.array(s[0], float) for s in secs]
        q = 2 + 7 * sq
        rings = []
        for i, s in enumerate(secs):
            t = norm(np.array(s[3], float)) if len(s) > 3 else norm(cs[min(i + 1, len(cs) - 1)] - cs[max(i - 1, 0)])
            x = norm(np.cross(up, t)) if abs(up @ t) < .985 else norm(np.cross(V(0, 0, 1), t))
            y = np.cross(t, x)
            ring = []
            for j in range(k):
                a = 2 * math.pi * (j + .5) / k + turn
                cx, cy = math.cos(a), math.sin(a)
                f = (abs(cx) ** q + abs(cy) ** q) ** (-1 / q)
                n = self.r.normal(0, 1, 3) * chip
                ring.append(cs[i] + x * (cx * f * s[1]) + y * (cy * f * s[2]) + n)
            rings.append(ring)
        for i in range(len(rings) - 1):
            for j in range(k):
                j1 = (j + 1) % k
                self.quad(rings[i][j], rings[i][j1], rings[i + 1][j1], rings[i + 1][j], shade)
        for ring, on, flip in ((rings[0], caps[0], True), (rings[-1], caps[1], False)):
            if not on:
                continue
            for j in range(k // 2 - 1):
                q4 = [ring[j], ring[j + 1], ring[k - 2 - j], ring[k - 1 - j]]
                self.quad(*(q4[::-1] if flip else q4), shade)
        return rings

    def ball(self, c, r, k=8, rows=4, sq=.1, chip=None, axis=V(0, 1, 0), shade=1.0, up=V(0, 0, 1)):
        c, r = np.array(c, float), np.array(r, float)
        secs = []
        for i in range(rows + 1):
            a = math.pi * (.14 + .72 * i / rows)
            secs.append((c - axis * math.cos(a) * r[1], r[0] * math.sin(a), r[2] * math.sin(a), axis))
        return self.hull(secs, k, sq, chip, up=up, shade=shade)

    # -------------------------------------------------------- 仕上げ
    def bake(self, rays=40, reach=.9, floor=None):
        """頂点ごとのくぼみの暗さを、まわりの面へ光線を飛ばして求める"""
        Q = [q for p in self.parts for q, _ in p]
        T = np.array([t for q in Q for t in ((q[0], q[1], q[2]), (q[0], q[2], q[3]))])
        a, e1, e2 = T[:, 0], T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]
        r = np.random.default_rng(5)
        dirs = r.normal(size=(rays, 3))
        dirs /= np.linalg.norm(dirs, axis=1)[:, None]
        out = []
        for p in self.parts:
            row = []
            for q, sh in p:
                n = norm(np.cross(q[2] - q[0], q[3] - q[1]))
                ds = dirs * np.sign(dirs @ n)[:, None]
                ao = _occ(q * .82 + q.mean(0) * .18 + n * .012, ds, ds @ n, a, e1, e2, reach)
                row.append((q, n, ao, sh))
            out.append(row)
        self.baked = out
        return self

    def write(self, name):
        parts, r, nq = [], np.random.default_rng(9), 0
        for row in self.baked:
            c = np.concatenate([q for q, *_ in row]).mean(0)
            vs = []
            for q, n, ao, sh in row:
                nq += 1
                ex = q[1] - q[0] if np.linalg.norm(q[1] - q[0]) > .02 else q[2] - q[3]
                ex = norm(ex - n * (ex @ n))
                ey = np.cross(n, ex)
                uv = np.stack([q @ ex, q @ ey], 1)
                uv -= uv.min(0)
                sz = np.maximum(uv.max(0), 1e-3)
                uv *= np.minimum(1, 1 / sz)
                sz = np.minimum(sz, 1)
                uv += np.floor(r.random(2) * (1 - sz) * 16) / 16
                uv[:, 1] = 1 - uv[:, 1]
                k = np.clip((.22 + .78 * ao ** 1.35) * sh, 0, 1)
                for i in range(4):
                    vs += [*(int(round(x * 512)) for x in q[i]), int(round(uv[i, 0] * 255)), int(round(uv[i, 1] * 255)), int(round(k[i] * 255))]
            parts.append({'c': [int(round(x * 512)) for x in c], 'v': vs})
        os.makedirs(OUT, exist_ok=True)
        with open(f'{OUT}/{name}.json', 'w') as f:
            json.dump({'parts': parts}, f, separators=(',', ':'))
        lo, hi = np.min([q.min(0) for row in self.baked for q, *_ in row], 0), np.max([q.max(0) for row in self.baked for q, *_ in row], 0)
        print(f'{name}: {len(parts)} parts, {nq} quads, {lo.round(2)} .. {hi.round(2)}')

    def view(self, yaw, pitch=12, size=380):
        """陰影だけの下絵"""
        a, b = math.radians(yaw), math.radians(pitch)
        f = -V(math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b))
        x = norm(np.cross(f, V(0, 1, 0)))
        y = np.cross(x, f)
        P = np.concatenate([q for row in self.baked for q, *_ in row])
        c = (P.min(0) + P.max(0)) / 2
        s = size * .46 / np.abs(np.stack([(P - c) @ x, (P - c) @ y])).max()
        img, zb = np.full((size, size, 3), (.60, .70, .82)), np.full((size, size), 1e9)
        rr = np.random.default_rng(2)
        for row in self.baked:
            for q, n, ao, sh in row:
                if n @ f > 0:
                    continue
                X = np.stack([size / 2 + (q - c) @ x * s, size / 2 - (q - c) @ y * s, (q - c) @ f], 1)
                l = .62 + .30 * max(-.6, n[1]) + .14 * n[0] ** 2 + .06 * n[2]
                base = .66 + rr.normal(0, .02)
                for tri in ((0, 1, 2), (0, 2, 3)):
                    A, B, C = X[list(tri)]
                    x0, x1 = int(max(0, min(A[0], B[0], C[0]))), int(min(size - 1, max(A[0], B[0], C[0]) + 1))
                    y0, y1 = int(max(0, min(A[1], B[1], C[1]))), int(min(size - 1, max(A[1], B[1], C[1]) + 1))
                    det = (B[0] - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (B[1] - A[1])
                    if x1 <= x0 or y1 <= y0 or abs(det) < 1e-6:
                        continue
                    gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
                    u = ((gx - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (gy - A[1])) / det
                    v = ((B[0] - A[0]) * (gy - A[1]) - (gx - A[0]) * (B[1] - A[1])) / det
                    z = A[2] + u * (B[2] - A[2]) + v * (C[2] - A[2])
                    m = (u >= 0) & (v >= 0) & (u + v <= 1) & (z < zb[y0:y1 + 1, x0:x1 + 1])
                    k = [(.22 + .78 * ao[i] ** 1.35) * sh for i in tri]
                    g = (k[0] + u * (k[1] - k[0]) + v * (k[2] - k[0])) * l * base * 1.35
                    zb[y0:y1 + 1, x0:x1 + 1][m] = z[m]
                    img[y0:y1 + 1, x0:x1 + 1][m] = np.clip(g, 0, 1)[m][:, None]
        return img


def curve(pts, n):
    """点を通るなめらかな線"""
    p = np.array(pts, float)
    t = np.linspace(0, len(p) - 1, n)
    out = []
    for u in t:
        i = min(int(u), len(p) - 2)
        w = u - i
        a, b, c, d = p[max(i - 1, 0)], p[i], p[i + 1], p[min(i + 2, len(p) - 1)]
        out.append(.5 * (2 * b + (c - a) * w + (2 * a - 5 * b + 4 * c - d) * w * w + (3 * b - a - 3 * c + d) * w ** 3))
    return out


# ================================================================ 岩拳: 仁王像の石の腕
def ganken():
    """原点=手首の少し先（拳の芯）。+Z へ殴る。手の甲が上。幅およそ1.25"""
    s = Sculpt(3, .012)
    # 手の甲
    s.part().hull([((0, .02, -.62), .36, .28), ((0, .04, -.34), .47, .31), ((0, .06, 0), .56, .32), ((0, .05, .26), .58, .30)], 10, .55)
    # 指4本: 拳骨の山 → 前面を下りる節 → 折り返して掌へ
    w = .285
    for i, (dx, up, ln) in enumerate(((1.5, .0, 0), (.5, .045, .03), (-.5, .02, .015), (-1.5, -.05, -.05))):
        x = dx * w
        s.part()
        y0 = .24 + up
        s.ball((x, y0 + .03, .37 + ln), (.165, .19, .21), 8, 3, .25, .008)
        s.hull([((x, y0 + .02, .40 + ln), .132, .15), ((x, y0 - .12, .53 + ln), .136, .14), ((x * 1.01, y0 - .34, .57 + ln), .130, .125), ((x * 1.01, y0 - .50, .53 + ln), .134, .13)], 8, .5, .009, up=V(0, 0, 1))
        s.hull([((x, y0 - .50, .54 + ln), .132, .12), ((x, y0 - .60, .40 + ln), .126, .11), ((x, y0 - .60, .12), .116, .11)], 8, .5, .009)
    # 親指: 付け根のふくらみから、人差し指と中指の前を横切る
    s.part()
    s.ball((.52, -.10, .02), (.22, .24, .34), 8, 3, .2, .014)
    s.hull([((.58, -.16, .10), .15, .16), ((.60, -.27, .38), .14, .145), ((.50, -.33, .60), .145, .15)], 8, .4, .010)
    s.hull([((.52, -.33, .58), .15, .15), ((.34, -.31, .73), .15, .14), ((.10, -.28, .75), .135, .125), ((-.02, -.27, .73), .09, .09)], 8, .4, .010)
    # 握りの中身（隙間から向こうが見えないように）
    s.part().hull([((0, -.10, .10), .50, .26), ((0, -.10, .50), .50, .26)], 8, .6, .004, shade=.45)
    # 掌の底
    s.part().hull([((0, -.20, -.52), .33, .18), ((0, -.24, -.1), .47, .20), ((0, -.24, .22), .50, .18)], 8, .5)
    # 手首と腕釧（仁王の腕輪）: 太い輪に丸い鋲
    s.part().hull([((0, .0, -.98), .33, .30), ((0, .0, -.60), .32, .28)], 10, .3)
    s.part()
    for z, r, t in ((-.92, .43, .07), (-.76, .47, .10), (-.60, .42, .06)):
        s.hull([((0, 0, z - t), r * .94, r * .90), ((0, 0, z - t * .5), r, r * .95), ((0, 0, z + t * .5), r, r * .95), ((0, 0, z + t), r * .94, r * .90)], 12, .12, .006)
    for i in range(8):
        a = math.pi * (i + .5) / 4
        n = V(math.cos(a), math.sin(a), 0)
        s.ball(V(0, 0, -.76) + n * V(.475, .45, 0), (.075, .06, .075), 6, 2, 0, .004, axis=n, up=V(0, 0, 1))
    # 前腕: 盛り上がる筋を彫った岩。根元ほど荒く割れる
    for z0, z1, r0, r1, j in ((-1.62, -.95, .50, .36, 0), (-2.30, -1.50, .56, .50, 1), (-3.1, -2.15, .66, .56, 2)):
        s.part()
        off = V(.03 * (-1) ** j, .02 * (j - 1), 0)
        s.hull([(V(0, 0, z0) + off, r0 * .92, r0 * .86), (V(0, .02, z0 + .18) + off, r0, r0 * .94), (V(0, .03, (z0 + z1) / 2) + off, (r0 + r1) * .53, (r0 + r1) * .50), (V(0, 0, z1) + off * .4, r1 * .94, r1 * .88)], 10, .3, .020 + .008 * j, turn=.3 * j)
        for q in range(4):  # 筋: 斜めに走る束
            a = .9 + q * 1.57 + j * .5
            n, m = V(math.cos(a), math.sin(a), 0), V(math.cos(a + .5), math.sin(a + .5), 0)
            s.hull([(n * r0 * .84 + V(0, 0, z0 + .06), .13, .09), (norm(n + m) * (r0 + r1) * .475 + V(0, 0, (z0 + z1) / 2), .19, .12), (m * r1 * .80 + V(0, 0, z1 - .04), .10, .07)], 6, .3, .014, up=n)
    # 拳は腕より誇張して大きく。後ろから見ても拳と分かる輪郭にする
    o = V(0, 0, -.62)
    for p in s.parts[:8]:
        p[:] = [((q - o) * 1.42 + o, sh) for q, sh in p]
    return s


# ================================================================ 鬼瓦
def spiral(s, c, r, w, d, hand, turns=1.35, start=0.0, z=.0):
    """巻き上がる渦"""
    pts = []
    for i in range(15):
        t = i / 14
        a = start + hand * turns * 2 * math.pi * t
        rr = r * (1 - .80 * t)
        pts.append((V(c[0] + math.cos(a) * rr, c[1] + math.sin(a) * rr, z + d * (.55 + .65 * t)), w * (1 - .45 * t), w * (1 - .45 * t) * .9))
    s.hull(pts, 5, .2, .006, up=V(0, 0, 1))


def onigawara():
    """鬼瓦。幅3.6 高さ3.3。原点=足もとの中央、背は z=0"""
    s = Sculpt(8, .010)
    # 地板: 山形の盾
    out = [(-1.55, .05), (-1.80, .55), (-1.50, 1.25), (-1.38, 2.0), (-.95, 2.75), (0, 3.05), (.95, 2.75), (1.38, 2.0), (1.50, 1.25), (1.80, .55), (1.55, .05)]
    s.part()
    for a, b in zip(out[:-1], out[1:]):
        m = V(0, 1.2, .30)
        s.quad(V(*a, 0), V(*a, .20), V(*b, .20), V(*b, 0))
        s.quad(V(*a, .20), V(*a, .20) * .75 + m * .25, V(*b, .20) * .75 + m * .25, V(*b, .20))
        s.quad(V(*a, .20) * .75 + m * .25, m, m, V(*b, .20) * .75 + m * .25)
    for k in (1, -1):
        s.part()
        spiral(s, (k * 1.42, .52), .46, .17, .20, k, start=math.pi / 2 if k > 0 else math.pi / 2, z=.18)
        s.hull([(V(k * 1.30, 1.0, .25), .16, .14), (V(k * 1.52, 1.35, .28), .14, .13), (V(k * 1.42, 1.72, .28), .06, .06)], 6, .2, up=V(0, 0, 1))
        # 角: 額から外へ張り、上へ反り返る
        s.part()
        p = curve([(k * .62, 2.35, .42), (k * 1.10, 2.72, .62), (k * 1.42, 3.12, .60), (k * 1.36, 3.62, .42)], 7)
        s.hull([(q, .23 * (1 - i / 6.6), .22 * (1 - i / 6.6)) for i, q in enumerate(p)], 7, .1, .010, up=V(0, 0, 1))
        s.hull([(p[0] - V(k * .04, .03, 0), .29, .28), (p[0] + (p[1] - p[0]) * .5, .27, .26)], 8, .1, up=V(0, 0, 1))
        # 眉: 炎のように跳ね上がる
        s.part()
        for t, (dy, r) in enumerate(((0, .17), (.20, .13), (.36, .09))):
            p = curve([(k * .14, 1.86 + dy * .7, .62), (k * .52, 1.96 + dy, .72 - .05 * t), (k * .92, 2.22 + dy, .55 - .05 * t), (k * 1.12, 2.60 + dy * .7, .36)], 6)
            s.hull([(q, r * (.75, 1.1, 1.15, .9, .55, .10)[i], r * (.75, 1.1, 1.15, .9, .55, .10)[i]) for i, q in enumerate(p)], 6, .2, .008, up=V(0, 0, 1))
        # 眼窩と目玉
        s.part()
        s.ball((k * .55, 1.58, .54), (.34, .30, .26), 10, 5, 0, .004, axis=V(0, 1, 0))
        s.hull([(V(k * .53, 1.56, .775), .125, .125, V(0, 0, 1)), (V(k * .53, 1.56, .80), .125, .125, V(0, 0, 1))], 8, 0, .001, shade=.75)
        s.hull([(V(k * .53, 1.56, .79), .065, .075, V(0, 0, 1)), (V(k * .53, 1.56, .812), .065, .075, V(0, 0, 1))], 8, 0, .001, shade=.04)
        # まぶた（下）
        p = curve([(k * .20, 1.44, .60), (k * .50, 1.27, .74), (k * .92, 1.46, .54)], 5)
        s.hull([(q, .075, .085) for q in p], 6, .2, .006, up=V(0, 0, 1))
        # 頬
        s.part()
        s.ball((k * .92, 1.05, .46), (.34, .30, .30), 8, 3, .1, .012)
        p = curve([(k * .30, 1.12, .68), (k * .62, 1.02, .74), (k * .92, .72, .62), (k * .90, .40, .48)], 6)
        s.hull([(q, .10, .10) for q in p], 6, .2, .008, up=V(0, 0, 1))
        # 牙: 下から外へ反り上がる大牙と、上の牙
        s.part()
        p = curve([(k * .66, .42, .62), (k * .80, .68, .84), (k * .84, 1.02, .88), (k * .76, 1.30, .84)], 6)
        s.hull([(q, .135 * (1 - i / 5.5), .135 * (1 - i / 5.5)) for i, q in enumerate(p)], 6, 0, .004, up=V(0, 0, 1), shade=1.25)
        s.hull([(V(k * .40, .84, .74), .115, .10), (V(k * .42, .62, .82), .085, .08), (V(k * .41, .42, .82), .02, .02)], 6, 0, .003, up=V(0, 0, 1), shade=1.25)
        # 鼻の穴の張り
        s.part()
        s.ball((k * .235, 1.14, .84), (.185, .155, .18), 8, 3, .1, .006)
    # 鼻すじ
    s.part().hull([(V(0, 1.86, .60), .14, .13), (V(0, 1.55, .78), .15, .16), (V(0, 1.22, .94), .22, .20), (V(0, 1.06, .92), .17, .12)], 8, .3, .008, up=V(0, 0, 1))
    # 眉間の皺
    for y in (1.92, 2.10):
        s.hull([(V(-.16, y, .60), .05, .05), (V(0, y + .05, .68), .07, .07), (V(.16, y, .60), .05, .05)], 6, .1, .004, up=V(0, 0, 1))
    # 口: 上唇、奥の暗がり、並ぶ歯、下あご
    s.part().hull([(q, .105, .10) for q in curve([(-.86, .62, .56), (-.50, .90, .74), (0, .96, .82), (.50, .90, .74), (.86, .62, .56)], 9)], 6, .2, .006, up=V(0, 0, 1))
    s.part()
    s.quad(V(-.80, .20, .42), V(.80, .20, .42), V(.74, .90, .46), V(-.74, .90, .46), .10)
    for i in range(5):
        x = (i - 2) * .135
        s.hull([(V(x, .86, .72), .060, .055), (V(x, .70, .76), .055, .05)], 6, .7, .003, up=V(0, 0, 1), shade=1.2)
        s.hull([(V(x * 1.35, .22, .66), .075, .06), (V(x * 1.35, .38, .70), .06, .05)], 6, .7, .003, up=V(0, 0, 1), shade=1.2)
    s.part().hull([(q, .13, .125) for q in curve([(-.90, .52, .46), (-.62, .20, .60), (0, .10, .70), (.62, .20, .60), (.90, .52, .46)], 9)], 7, .2, .008, up=V(0, 0, 1))
    # 額の宝珠
    s.part()
    s.ball((0, 2.50, .50), (.24, .28, .20), 8, 4, 0, .003)
    for a in range(9):
        an = math.pi * (a / 8)
        n = V(math.cos(an), math.sin(an), 0)
        s.hull([(V(0, 2.50, .40) + n * .30, .07, .06), (V(0, 2.52, .40) + n * V(.52, .54, 0), .015, .015)], 5, 0, .003, up=V(0, 0, 1))
    # 顎の巻き毛
    for x in (-.55, 0, .55):
        s.part()
        spiral(s, (x, -.02 + .05 * (x == 0)), .20, .085, .10, 1 if x >= 0 else -1, 1.0, math.pi / 2, .52)
    return s


# ================================================================ 棟瓦: 壁の上に載る一枚ぶん（幅1）
def munagawara():
    """築地塀の屋根。幅1（x -0.5..0.5）、棟は x 方向、前後へ葺き下ろす。原点=壁の上面"""
    s = Sculpt(21, .008)
    s.part()
    for z in (1, -1):
        s.quad(*(V(x, y, zz) for x, y, zz in (((-.5, .02, z * .86), (.5, .02, z * .86), (.5, .42, z * .10), (-.5, .42, z * .10)) if z > 0 else ((.5, .02, z * .86), (-.5, .02, z * .86), (-.5, .42, z * .10), (.5, .42, z * .10)))), .55)
        s.quad(*(V(x, y, zz) for x, y, zz in (((.5, .02, z * .86), (-.5, .02, z * .86), (-.5, -.03, z * .4), (.5, -.03, z * .4)) if z > 0 else ((-.5, .02, z * .86), (.5, .02, z * .86), (.5, -.03, z * .4), (-.5, -.03, z * .4)))), .5)
        for x in (-.25, .25):  # 丸瓦の筋と、先の丸い瓦当
            s.hull([(V(x, .10, z * .92), .125, .11), (V(x, .28, z * .52), .115, .105), (V(x, .46, z * .10), .10, .10)], 8, .05, .006)
            s.hull([(V(x, .09, z * .90), .15, .15, V(0, 0, z)), (V(x, .09, z * .98), .15, .15, V(0, 0, z))], 8, 0, .003, up=V(0, 1, 0))
            s.ball((x, .09, z * .985), (.065, .06, .03), 6, 2, 0, .002, axis=V(0, 1, 0))
    s.part()
    for y, w, h in ((.44, .22, .06), (.56, .17, .06)):
        s.hull([(V(-.5, y, 0), w, h), (V(0, y, 0), w, h), (V(.5, y, 0), w, h)], 8, .6, .004)
    s.hull([(V(-.5, .68, 0), .115, .10), (V(0, .69, 0), .12, .105), (V(.5, .68, 0), .115, .10)], 8, 0, .004)
    return s


# ================================================================ 土壁の石柱と裾の石積み
def hashira():
    """切石を積んだ柱。幅.7 高さ4 奥行.3。背は z=0"""
    s = Sculpt(51, .014)
    y = -.25
    for i, h in enumerate((.95, .80, .86, .74, .90)):
        w = (.40, .35, .37, .35, .39)[i]
        s.part().hull([(V(0, y + .015, 0), w - .05, .24), (V(0, y + .09, 0), w, .29), (V(0, y + h - .09, 0), w, .29), (V(0, y + h - .015, 0), w - .05, .24)], 8, .9, up=V(0, 0, 1))
        y += h
    return s


def ishizue():
    """幅1の石積み（裾）と、軒下の長押石。背は z=0"""
    s = Sculpt(52, .016)
    for x, w, h in ((-.27, .24, .52), (.24, .26, .44)):
        s.part().hull([(V(x, -.2, 0), w, .24), (V(x, h - .12, 0), w, .24), (V(x, h, 0), w - .06, .15)], 8, .8, up=V(0, 0, 1))
    s.part().hull([(V(-.5, 3.62, .02), .13, .16, V(1, 0, 0)), (V(.5, 3.62, .02), .13, .16, V(1, 0, 0))], 8, .85, up=V(0, 0, 1))
    return s


# ================================================================ 石礫: 角の取れた平たい川石
def tsubute(seed):
    def f():
        s = Sculpt(seed, .030)
        s.part().ball((0, 0, 0), (.50, .36, .44), 8, 4, .12, .030)
        return s
    return f


# ================================================================ めくれ上がる土の板
def ita(seed):
    """根元=原点、+Y へ立つ割れ板。幅1.1 高さ1.5 厚み.3"""
    def f():
        s = Sculpt(seed, .030)
        r = np.random.default_rng(seed)
        k = r.uniform(-.12, .12, 4)
        s.part().hull([(V(0, -.35, 0), .52, .15), (V(k[0], .25, .02), .60, .17), (V(k[1], .80, .06), .46, .15), (V(k[2] * 1.4, 1.22, .13), .26, .10), (V(k[3] * 1.8, 1.50, .20), .07, .04)], 8, .75, .035, up=V(0, 0, 1))
        s.part().hull([(V(.34, -.3, -.14), .26, .12), (V(.44, .35, -.12), .24, .10), (V(.52, .78, -.06), .06, .04)], 6, .6, .03, up=V(0, 0, 1))
        return s
    return f


# ================================================================ 土竜の手
def mogura():
    """土を掻く前足。手首=原点、爪が +Z、甲が上。幅1.5"""
    s = Sculpt(14, .012)
    s.part().hull([(V(0, 0, -.75), .34, .30), (V(0, .05, -.35), .46, .33), (V(0, .06, .05), .66, .27), (V(0, .02, .38), .62, .20)], 10, .3)
    s.part()
    for i in range(3):
        s.hull([(V(-.42, .24 - .03 * i, -.42 + i * .26), .05, .06), (V(0, .36 - .04 * i, -.46 + i * .28), .08, .09), (V(.42, .24 - .03 * i, -.42 + i * .26), .05, .06)], 6, .2, .008)
    for i in range(5):
        a = (i - 2) * .24
        x, L = (i - 2) * .27, (.80, .98, 1.06, .98, .74)[i]
        d = V(math.sin(a), 0, math.cos(a))
        o = V(x, .04, .30)
        s.part()
        s.ball(o + V(0, .05, .0), (.175, .16, .20), 8, 3, .1, .008)
        p = curve([o, o + d * L * .42 + V(0, .05, 0), o + d * L * .78 + V(0, -.05, 0), o + d * L * 1.02 + V(0, -.24, 0)], 5)
        s.hull([(q, .165 * (1, 1.05, .98, .72, .22)[j], .085 * (1, .95, .8, .5, .15)[j]) for j, q in enumerate(p)], 6, .3, .005, shade=1.2)
    return s


# ================================================================ 岩鎧: 玄武の甲を背負った武者鎧
# 骨の局所座標（px、+X=本人の右 +Y=上 -Z=前）で作り、最後に 1/16 にする。骨の支点が原点
def slab(s, c, nrm, w, h, t, up=V(0, 1, 0), chip=.10, k=4, sq=1, bevel=.20, shade=1.0):
    """面取りした板。c=中心 nrm=表の向き w,h=半幅・半高 t=厚み"""
    c, nz = V(*c), norm(V(*nrm))
    b = min(w, h) * bevel
    s.hull([(c - nz * t * .5, w - b * .4, h - b * .4, nz), (c - nz * t * .25, w, h, nz), (c + nz * t * .22, w, h, nz), (c + nz * t * .5, w - b, h - b, nz)], k, sq, chip, up=up, shade=shade)


def px(s):
    for p in s.parts:
        p[:] = [(q / 16, sh) for q, sh in p]
    s.reach = .30
    return s


def mirror(f):
    """左右を入れ替えた部品"""
    def g():
        s = f()
        for p in s.parts:
            p[:] = [((q * V(-1, 1, 1))[::-1], sh) for q, sh in p]
        return s
    return g


def kabuto():
    """兜。骨=head（顔は y0..8）。部品 0 鉢 1 筋 2 眉庇 3-5 錣 6 吹返 7 鍬形"""
    s = Sculpt(61, .07)
    s.part().hull([(V(0, 4.4, 0), 5.0, 5.1), (V(0, 7.2, 0), 5.25, 5.35), (V(0, 9.1, .1), 4.4, 4.6), (V(0, 10.3, .2), 2.6, 2.8), (V(0, 10.7, .2), 1.1, 1.2)], 12, .32, .07, caps=(False, True), up=V(0, 0, 1))
    s.part()
    for i in range(7):
        a = math.pi * (i / 6 - .5) * 1.7
        d = V(math.sin(a), 0, -math.cos(a))
        s.hull([(d * 5.55 + V(0, 5.0, 0), .42, .34), (d * 5.65 + V(0, 7.3, 0), .42, .34), (d * 4.65 + V(0, 9.3, .1), .36, .30), (d * 1.9 + V(0, 10.75, .2), .22, .22)], 4, .3, .02, up=d)
    s.ball((0, 11.0, .2), (1.0, .8, 1.0), 8, 2, .2, .03)
    s.part().hull([(V(x, 5.2 - .035 * x * x * .6, -5.0 - 1.9 * (1 - (x / 5.6) ** 2)), 1.25 - .10 * abs(x) * .6, .42, V(1, 0, 0)) for x in (-5.4, -3.6, -1.8, 0, 1.8, 3.6, 5.4)], 6, .5, .04)
    for i in range(3):
        s.part()
        n = 9
        for j in range(4):  # 板を並べて裾を広げる。背中側から左右へ
            for sd in ((1, -1) if j else (1,)):
                a = sd * j * .60
                d = V(math.sin(a), 0, math.cos(a))
                r = 5.55 + .85 * i
                slab(s, d * r + V(0, 3.9 - 1.45 * i, .1), d + V(0, .45, 0), 1.95 + .22 * i, 1.0, .85, chip=.07)
    s.part()
    for k in (1, -1):
        slab(s, (k * 6.5, 4.9, -3.6), (k * .55, .1, -.85), 1.45, 1.75, .8, chip=.06)
    s.part()
    for k in (1, -1):
        p = curve([(k * .7, 6.6, -6.1), (k * 2.3, 8.6, -6.9), (k * 4.5, 11.4, -6.7), (k * 5.0, 15.2, -5.6)], 7)
        s.hull([(q, .95 * (1, 1.05, 1.0, .95, .85, .6, .12)[i], .42 * (1, 1, 1, .9, .8, .6, .3)[i]) for i, q in enumerate(p)], 6, .5, .03, up=V(0, 0, 1))
    s.hull([(V(0, 6.9, -5.6), 1.7, 1.7, V(0, 0, -1)), (V(0, 6.9, -6.6), 1.7, 1.7, V(0, 0, -1)), (V(0, 6.9, -7.2), .95, .95, V(0, 0, -1))], 6, 0, .03)
    return px(s)


def dou():
    """胸板。骨=chest（胴は y-6..6、前は z-2）。部品 0 胸 1 肩紐の石 2 亀甲の飾り"""
    s = Sculpt(62, .08)
    s.part()
    for k in (1, -1):
        slab(s, (k * 2.25, 3.3, -3.3), (k * .26, .22, -1), 2.35, 2.1, 1.6, chip=.12)
        slab(s, (k * 2.10, .3, -3.2), (k * .20, -.05, -1), 2.25, 1.5, 1.2, chip=.10)
    slab(s, (0, 5.5, -2.9), (0, .35, -1), 3.4, 1.0, 1.0, chip=.07)
    s.part()
    for k in (1, -1):
        s.hull([(V(k * 2.9, 5.6, -3.0), 1.15, .5), (V(k * 2.9, 6.7, -1.6), 1.2, .55), (V(k * 2.9, 6.8, 1.6), 1.2, .55), (V(k * 2.9, 5.8, 3.0), 1.1, .5)], 6, .7, .05)
    s.part().hull([(V(0, 1.6, -3.8), 1.75, 1.75, V(0, 0, -1)), (V(0, 1.6, -4.5), 1.75, 1.75, V(0, 0, -1)), (V(0, 1.6, -5.1), 1.05, 1.05, V(0, 0, -1)), (V(0, 1.6, -5.3), .5, .5, V(0, 0, -1))], 6, 0, .03)
    return px(s)


def hara():
    """腹の段。骨=torso（y0..6）"""
    s = Sculpt(63, .07)
    for i, y in enumerate((4.6, 2.5)):
        s.part()
        for z in (-1, 1):
            slab(s, (0, y, z * (2.95 + .15 * i)), (0, .22, z), 4.5, 1.35, 1.1, chip=.08)
        for k in (1, -1):
            slab(s, (k * 4.35, y, 0), (k, .1, 0), 2.7, 1.25, .7, chip=.05)
    return px(s)


def koura():
    """背の亀甲。骨=chest。部品 0 土台 1-3 背筋 4-7 脇 8- 縁"""
    s = Sculpt(64, .06)
    o, R = V(0, -.8, 1.9), V(6.5, 8.4, 4.9)

    def at(x, y):
        z = math.sqrt(max(.03, 1 - (x / R[0]) ** 2 - (y / R[1]) ** 2))
        return o + V(x, y, z * R[2]), norm(V(x / R[0] ** 2, y / R[1] ** 2, z / R[2]))
    s.part().hull([(o + V(0, 0, -.2), R[0] * .96, R[1] * .96, V(0, 0, 1)), (o + V(0, 0, R[2] * .45), R[0] * .84, R[1] * .84, V(0, 0, 1)), (o + V(0, 0, R[2] * .80), R[0] * .52, R[1] * .52, V(0, 0, 1))], 12, .0, .03, shade=.40)

    def scute(x, y, r, tall=1.0, k=6, turn=0.0, h=1.0):
        c, nn = at(x, y)
        s.part().hull([(c - nn * .9, r * 1.02, r * h * 1.02, nn), (c + nn * .05, r, r * h, nn), (c + nn * .55 * tall, r * .80, r * h * .80, nn), (c + nn * .70 * tall, r * .74, r * h * .74, nn), (c + nn * 1.15 * tall, r * .40, r * h * .40, nn), (c + nn * 1.30 * tall, r * .18, r * h * .18, nn)], k, 0, .05, turn=turn)
    for y in (4.7, -.1, -4.9):
        scute(0, y, 2.62, 1.25, h=1.02)
    for x in (1, -1):
        for y in (2.35, -2.5):
            scute(x * 4.05, y, 2.35, 1.0, h=1.06)
    for i in range(14):
        a = 2 * math.pi * (i + .5) / 14
        d = V(math.cos(a) * 6.9, math.sin(a) * 8.9, 0)
        n = norm(V(d[0] / 6.9 ** 2, d[1] / 8.9 ** 2, .09))
        slab(s.part(), o + d + V(0, 0, .75), n, 1.72, 1.45, 1.3, up=V(0, 0, 1), chip=.08)
    return px(s)


def koke():
    """甲に生えた苔。下の縁から蓑のように垂れる（蓑亀）"""
    s = Sculpt(65, .16)
    s.part()
    for x, y, z, r in ((-1.6, 7.0, 3.9, 1.7), (1.5, 6.4, 5.2, 1.3), (3.9, 4.4, 4.6, 1.2), (-4.6, 1.5, 5.0, 1.3), (-3.0, -4.2, 6.2, 1.1)):
        s.ball((x, y, z), (r, r * .55, r * .8), 7, 2, .2, .20)
    for i in range(9):
        x = -4.6 + 1.15 * i
        y0 = -8.6 + .11 * x * x
        L = 2.4 + 1.5 * s.r.random()
        s.part().hull([(V(x, y0 + .8, 3.0), .72, .45), (V(x + .1, y0 - L * .5, 3.5), .55, .34), (V(x - .1, y0 - L, 3.3), .12, .10)], 5, .3, .08, up=V(0, 0, 1))
    return px(s)


def sode():
    """大袖。骨=arm_r（腕は x-1..3 y-10..2、外が +X）。部品 0 肩岩 1 峰 2-4 段"""
    s = Sculpt(66, .12)
    s.part().ball((1.5, 2.3, 0), (3.6, 2.0, 3.7), 9, 4, .35, .16)
    s.part()
    for x, y, z, lx, ly, r in ((2.6, 3.0, 0, 3.0, 5.0, 1.7), (2.4, 2.8, -2.2, 1.9, 3.2, 1.25), (2.4, 2.8, 2.3, 2.2, 3.6, 1.35), (.4, 3.2, .3, .8, 2.4, 1.2)):
        s.hull([(V(x, y, z), r, r), (V(x + lx * .45, y + ly * .5, z * 1.08), r * .74, r * .74), (V(x + lx, y + ly, z * 1.15), r * .14, r * .14)], 6, .1, .14, up=V(0, 0, 1))
    for i in range(3):
        slab(s.part(), (3.95 + .55 * i, .5 - 2.35 * i, 0), (1, .30, 0), 3.95 + .12 * i, 1.55, 1.15, chip=.11)
        for z in (-2.2, 0, 2.2):
            c = V(4.62 + .55 * i, .55 - 2.35 * i, z)
            s.hull([(c, .42, .42, V(1, .3, 0)), (c + V(.40, .12, 0), .26, .26, V(1, .3, 0))], 6, 0, .01, shade=1.15)
    return px(s)


def kote():
    """籠手。骨=forearm_r（x±2 y-6..0 z±2）。部品 0 甲の板 1 脇 2 手首の輪 3 肘の輪 4 拳の石"""
    s = Sculpt(67, .07)
    slab(s.part(), (3.0, -2.9, 0), (1, .05, 0), 2.5, 2.7, 1.3, chip=.10)
    s.hull([(V(3.4, -4.6, 0), .9, .9, V(1, .2, 0)), (V(4.4, -4.5, 0), .8, .8, V(1, .2, 0)), (V(4.9, -4.4, 0), .3, .3, V(1, .2, 0))], 6, 0, .04)
    s.part()
    for z in (-1, 1):
        slab(s, (.2, -2.9, z * 2.85), (0, .05, z), 2.3, 2.6, 1.1, chip=.09)
    slab(s, (-2.55, -2.9, 0), (-1, 0, 0), 2.2, 2.3, .7, chip=.05)
    for y, r, h in ((-4.6, 3.05, .55), (-.6, 3.25, .75)):
        s.part().hull([(V(.15, y - h, 0), r - .3, r - .3), (V(.15, y - h * .5, 0), r, r), (V(.15, y + h * .5, 0), r, r), (V(.15, y + h, 0), r - .3, r - .3)], 8, .85, .05, up=V(0, 0, 1))
    s.part()
    slab(s, (2.5, -6.0, 0), (1, -.25, 0), 2.2, 1.0, 1.1, chip=.06)
    for z in (-1, 1):
        slab(s, (.3, -5.9, z * 2.5), (.1, -.2, z), 1.9, .95, .8, chip=.05)
    return px(s)


def kusazuri():
    """草摺。骨=hips（y0 が股の付け根）"""
    s = Sculpt(68, .08)
    for x, z, nx, nz, w in ((2.15, -3.0, .12, -1, 1.95), (-2.15, -3.0, -.12, -1, 1.95), (4.75, 0, 1, 0, 2.55), (-4.75, 0, -1, 0, 2.55), (2.2, 3.1, .15, 1, 2.0), (-2.2, 3.1, -.15, 1, 2.0)):
        s.part()
        o = V(nx, 0, nz)
        for i in range(2):
            slab(s, V(x, -.7 - 2.0 * i, z) + o * .45 * i, o + V(0, .28, 0), w + .1 * i, 1.35, .95, chip=.08)
    return px(s)


def nawa():
    """腰の注連縄。骨=torso。二本の縒り"""
    s = Sculpt(69, .03)
    n = 30
    for k in (0, math.pi):
        s.part()
        ring = []
        for i in range(n + 1):
            a, t = 2 * math.pi * i / n, 2 * math.pi * 7.5 * i / n + k
            d = norm(V(math.sin(a) / 5.4, 0, -math.cos(a) / 4.2))
            c = V(math.sin(a) * 5.35, .3, -math.cos(a) * 4.15)
            ring.append((c + d * math.cos(t) * .62 + V(0, math.sin(t) * .62, 0), .80, .80))
        s.hull(ring, 4, 0, .03, caps=(False, False))
    s.part()
    for x in (-1, 1):  # 結び目と垂れ
        s.ball((x * .8, .2, -5.0), (1.15, .95, .8), 7, 2, .1, .06)
        s.hull([(V(x * .7, -.2, -5.3), .65, .55), (V(x * 1.4, -2.4, -5.5), .60, .5), (V(x * 1.7, -4.4, -5.2), .85, .55)], 6, .2, .06, up=V(0, 0, 1))
    return px(s)


def shide():
    """紙垂。上端=原点、-Y へ垂れる。幅 1.6px 長さ 6px"""
    s = Sculpt(70, 0)
    x = 0
    for i in range(4):
        s.part().hull([(V(x, -1.7 * i - .85, -.05 - .10 * i), 1.0, 1.0, V(.05 * (-1) ** i, 0, -1)), (V(x, -1.7 * i - .85, .03 - .10 * i), 1.0, 1.0, V(.05 * (-1) ** i, 0, -1))], 4, 1, 0, turn=0, shade=1 - .10 * (i % 2))
        x += .95 * (-1) ** i
    return px(s)


def haidate():
    """太ももの板。骨=leg_r"""
    s = Sculpt(71, .08)
    slab(s.part(), (.2, -3.6, -2.75), (.12, .1, -1), 2.2, 2.0, 1.1, chip=.09)
    slab(s.part(), (2.65, -3.8, 0), (1, .1, 0), 2.2, 2.1, .9, chip=.08)
    return px(s)


def sune():
    """脛当てと岩の沓。骨=shin_r（y-6..0）"""
    s = Sculpt(72, .08)
    slab(s.part(), (.1, -2.5, -2.9), (0, .05, -1), 2.25, 2.5, 1.2, chip=.10)
    slab(s.part(), (2.6, -2.6, .1), (1, 0, 0), 2.1, 2.3, .9, chip=.07)
    s.part().ball((0, .5, -2.9), (1.9, 1.6, 1.3), 8, 3, .3, .09)
    s.part().hull([(V(0, -6.0, -.3), 2.75, 3.1), (V(0, -5.2, -.3), 2.8, 3.1), (V(0, -4.4, 0), 2.6, 2.7)], 8, .8, .06, up=V(0, 0, 1))
    slab(s, (0, -5.3, -3.6), (0, .5, -1), 2.2, 1.0, 1.2, chip=.07)
    return px(s)


# ================================================================ 泥沼の主: 大鯰
def namazu_ue():
    """上あごと頭。顎の付け根=原点、+Z へ口が伸びる。部品 0 頭 1 唇 2 口の裏 3,4 目 5 鼻と背びれ"""
    s = Sculpt(81, .022)
    s.part().hull([(V(0, .46, -2.3), .95, .55), (V(0, .66, -1.5), 1.35, .72), (V(0, .70, -.6), 1.66, .74), (V(0, .62, .4), 1.86, .62), (V(0, .48, 1.2), 1.78, .46), (V(0, .36, 1.85), 1.38, .32), (V(0, .24, 2.2), .80, .20)], 12, .12, .022)
    lip = [(-1.72, .10, .15), (-1.86, .04, .75), (-1.66, .02, 1.45), (-1.05, .03, 2.05), (0, .05, 2.32), (1.05, .03, 2.05), (1.66, .02, 1.45), (1.86, .04, .75), (1.72, .10, .15)]
    s.part().hull([(q, .20 * (.5 if i in (0, 14) else 1), .15) for i, q in enumerate(curve(lip, 15))], 7, 0, .008)
    s.part().hull([(V(0, .02, -.4), 1.3, .10), (V(0, -.03, .6), 1.68, .10), (V(0, -.02, 1.5), 1.48, .10), (V(0, .0, 2.05), .85, .08)], 8, .5, .01, shade=.60)
    for k in (1, -1):
        s.part()
        s.ball((k * 1.26, 1.00, .60), (.38, .30, .50), 9, 3, 0, .006)
        c, nn = V(k * 1.46, 1.08, .84), norm(V(k * .72, .34, .60))
        s.hull([(c, .23, .17, nn), (c + nn * .10, .19, .14, nn), (c + nn * .15, .09, .07, nn)], 8, 0, .001, shade=1.3)
        s.hull([(c + V(k * -.16, .10, -.16), .20, .06), (c + V(k * -.02, .16, .02), .24, .06), (c + V(k * .02, .13, .20), .16, .04)], 6, 0, .006, up=V(0, 1, 0), shade=.55)  # 重い瞼
        s.hull([(c + nn * .10, .10, .10, nn), (c + nn * .185, .07, .07, nn)], 8, 0, .001, shade=.03)
    s.part()
    for k in (1, -1):
        s.ball((k * .55, .70, 1.74), (.16, .10, .14), 7, 2, 0, .004)
        for i in range(3):
            s.hull([(V(k * (.5 + .4 * i), 1.26 - .10 * i, -1.6 + .2 * i), .07, .06), (V(k * (.55 + .42 * i), 1.36 - .08 * i, -.6 + .2 * i), .13, .07), (V(k * (.5 + .38 * i), 1.18 - .10 * i, .3), .05, .04)], 5, 0, .006)
    return s


def namazu_sita():
    """下あご。付け根=原点。部品 0 あご 1 唇 2 舌と喉"""
    s = Sculpt(82, .020)
    s.part().hull([(V(0, -.42, -1.6), 1.1, .42), (V(0, -.44, -.6), 1.55, .44), (V(0, -.38, .4), 1.72, .36), (V(0, -.30, 1.2), 1.62, .28), (V(0, -.22, 1.8), 1.22, .20), (V(0, -.16, 2.1), .70, .13)], 12, .12, .02)
    lip = [(-1.62, -.06, .15), (-1.74, -.03, .75), (-1.55, .0, 1.40), (-.98, .0, 1.96), (0, .02, 2.20), (.98, .0, 1.96), (1.55, .0, 1.40), (1.74, -.03, .75), (1.62, -.06, .15)]
    s.part().hull([(q, .19 * (.5 if i in (0, 14) else 1), .14) for i, q in enumerate(curve(lip, 15))], 7, 0, .008)
    s.part().hull([(V(0, .0, -.5), 1.2, .10), (V(0, .03, .5), 1.58, .10), (V(0, .02, 1.3), 1.42, .10), (V(0, -.01, 1.9), .8, .07)], 8, .5, .01, shade=.60)
    s.hull([(V(0, .06, -.4), .55, .16), (V(0, .10, .5), .62, .17), (V(0, .06, 1.2), .40, .12), (V(0, .02, 1.5), .15, .05)], 8, 0, .012, shade=.85)
    return s


def namazu_o():
    """尾びれ。付け根=原点、+Y へ立つ"""
    s = Sculpt(83, .018)
    s.part().hull([(V(0, -1.0, 0), .30, .62), (V(0, -.2, 0), .22, .50), (V(0, .35, 0), .14, .42)], 8, 0, .02, up=V(0, 0, 1), turn=0)
    n = 8
    for i in range(n):  # 骨の浮いた一枚の扇。縁はぎざぎざ
        def rib(j, k):
            a = (j - n / 2) * .235
            L = (1.30 + .16 * abs(j - n / 2)) * (1 if j % 2 == 0 else .88) * k
            return V(.05 * (1 if j % 2 == 0 else -1) * k, .10 + math.cos(a) * L, math.sin(a) * L)
        s.part()
        for k0, k1 in ((.12, .6), (.6, 1.0)):
            s.quad(rib(i, k0), rib(i + 1, k0), rib(i + 1, k1), rib(i, k1), .85 if i % 2 else 1)
            s.quad(rib(i, k1), rib(i + 1, k1), rib(i + 1, k0), rib(i, k0), .85 if i % 2 else 1)
    return s


# ================================================================ 素焼きの殻: 焼き固められた泥
def kara():
    """人の胸まで覆う泥の殻。足元=原点。半径1.0 高さ1.0 に収める"""
    s = Sculpt(84, .035)
    r = s.r
    for i in range(9):
        a = 2 * math.pi * i / 9
        for j, (y0, y1, q0, q1) in enumerate(((-.1, .38, 1.02, .86), (.36, .78, .84, .66), (.74, 1.06, .66, .50))):
            b = a + j * .35
            h = r.uniform(-.05, .09)
            d, e = V(math.cos(b), 0, math.sin(b)), V(math.cos(b), .25, math.sin(b))
            w = .40 * (q0 + q1) / 1.7
            s.part().hull([(d * q0 * .9 + V(0, y0, 0), w, .13), (d * (q0 + q1) * .5 + V(0, (y0 + y1) / 2, 0), w * 1.08, .15), (d * q1 * .92 + V(0, y1 + h, 0), w * .85, .10)], 6, .6, .035, up=d)
    return s


# ================================================================ 土竜の筋: 割れて持ち上がった芝土
def une(seed):
    """長さ .9 の一節。+Z が進む向き。部品 0 左の土 1 右の土 2 左の芝 3 右の芝 4 芯の土くれ"""
    def f():
        s = Sculpt(seed, .030)
        r = s.r
        clod, turf = [], []
        for k in (1, -1):
            h, w = .42 + r.uniform(-.06, .10), .62 + r.uniform(-.06, .08)
            pts = [(k * (w + .22), -.10), (k * w * .72, h * .55), (k * .12, h + .06)]
            s.part().hull([(V((pts[0][0] + pts[2][0]) / 2, h * .32, z), .44, .15 * q, V(0, 0, 1)) for z, q in ((-.52, .8), (-.15, 1.1), (.20, 1.1), (.55, .8))], 6, .5, .03, up=norm(V(k * .62, 1, 0)))
            clod.append((k, h, w))
        for k, h, w in clod:
            n = norm(V(k * .58, 1, 0))
            t = norm(np.cross(V(0, 0, 1), n))
            s.part()
            c = V(k * (w + .30) / 2, h * .36, 0) + n * .16
            for z in (-.28, .24):
                s.hull([(c + V(0, 0, z) - n * .06, .43 + r.uniform(-.05, .04), .27, n), (c + V(0, 0, z) + n * .03, .42 + r.uniform(-.05, .04), .26, n), (c + V(0, 0, z) + n * .06, .34, .20, n)], 5, .8, .045, up=V(0, 0, 1))
        s.part()
        for i in range(4):
            s.ball((r.uniform(-.14, .14), .40 + r.uniform(-.08, .10), -.40 + .27 * i), (.15 + r.uniform(0, .06), .12, .15), 6, 2, .4, .03)
        return s
    return f


# ================================================================ 土竜の坑道: 潜っている本人の目に映る土の中
def ana(seed):
    """坑道の一節。目=原点、+Z が進む向き、長さ1.1。下半分が開いた樋の形。部品 0 土くれの壁 1 埋もれた石"""
    def f():
        s = Sculpt(seed, .035)
        r = s.r
        R = lambda a, k=1.0: V(math.sin(a) * 1.34 * k, -math.cos(a) * .80 * k, 0)
        n = 13
        A = [math.radians(-118 + 236 * i / n) for i in range(n + 1)]
        s.part()
        for i in range(n):  # 裏当て。隙間から外が見えないように
            for z in (-.62, 0):
                s.quad(R(A[i], 1.22) + V(0, 0, z), R(A[i + 1], 1.22) + V(0, 0, z), R(A[i + 1], 1.22) + V(0, 0, z + .64), R(A[i], 1.22) + V(0, 0, z + .64), .55)
        for i in range(n):
            a = (A[i] + A[i + 1]) / 2
            for z in (-.30, .27):
                k = 1.08 + r.uniform(-.09, .06)
                c = R(a + r.uniform(-.05, .05), k) + V(0, 0, z + r.uniform(-.07, .07))
                s.ball(c, (.30 + r.uniform(-.05, .05), .17 + r.uniform(-.03, .05), .32 + r.uniform(-.05, .04)), 7, 3, .55, .035, axis=norm(-R(a)), up=V(0, 0, 1))
        s.part()
        for i in range(3):
            a = math.radians(r.uniform(-105, 105))
            s.ball(R(a, .97) + V(0, 0, r.uniform(-.4, .4)), (r.uniform(.10, .20), r.uniform(.08, .14), r.uniform(.10, .20)), 7, 3, .2, .02, axis=norm(-R(a)), up=V(0, 0, 1))
        return s
    return f


def kiriha():
    """掘り進む先の土の壁。目の高さより少し下で崩れている。+Z が奥。部品 0 土くれ 1 石"""
    s = Sculpt(154, .04)
    r = s.r
    s.part().hull([(V(0, -.75, .55), 1.75, .62), (V(0, -.62, .95), 1.75, .55)], 10, .6, .03)
    for row, (y, z, n) in enumerate(((-.86, -.05, 7), (-.60, .16, 7), (-.36, .40, 8), (-.17, .70, 8))):
        for i in range(n):
            x = (i - (n - 1) / 2) * .46 + r.uniform(-.08, .08)
            lift = .18 * (abs(x) / 1.6) ** 2
            s.ball((x, y + lift + r.uniform(-.05, .05), z - .25 * (abs(x) / 1.6) ** 2 + r.uniform(-.06, .06)), (.27 + r.uniform(-.04, .05), .17 + r.uniform(-.03, .05), .26), 7, 3, .5, .04)
    s.part()
    for i in range(5):
        s.ball((r.uniform(-1.3, 1.3), r.uniform(-.75, -.25), r.uniform(-.1, .35)), (r.uniform(.09, .17), .10, .12), 7, 3, .2, .02)
    return s


def ne(seed):
    """天井から垂れる草の根。原点から下へ .6 ほど。部品 0 根 1 根元の土"""
    def f():
        s = Sculpt(seed, .004)
        r = s.r
        s.part()
        for i in range(4):
            a, l = r.uniform(0, 6.28), r.uniform(.30, .62)
            o = V(math.cos(a) * .07, .05, math.sin(a) * .07)
            d = V(math.cos(a) * r.uniform(.05, .22), -l, math.sin(a) * r.uniform(.05, .22))
            p = curve([o, o + d * .4 + V(r.uniform(-.05, .05), 0, r.uniform(-.05, .05)), o + d], 6)
            s.hull([(q, .020 * (1 - .14 * j), .020 * (1 - .14 * j)) for j, q in enumerate(p)], 5, 0, .002, up=V(0, 0, 1))
            for j in (2, 3, 4):
                b = r.uniform(0, 6.28)
                e = p[j] + V(math.cos(b) * .10, -.09, math.sin(b) * .10)
                s.hull([(p[j], .008, .008), ((p[j] + e) / 2 + V(0, .015, 0), .006, .006), (e, .003, .003)], 4, 0, .001, up=V(0, 0, 1))
        s.part().ball((0, .02, 0), (.17, .08, .16), 7, 3, .4, .03)
        return s
    return f


# ================================================================ 岩鎧の板が眠っている荒岩
def araiwa(seed):
    """半径 .5 の荒い岩。割れて板が出る。部品 = 8つの割れ片"""
    def f():
        s = Sculpt(seed, .035)
        r = s.r
        for i in range(8):
            d = norm(V((i & 1) * 2 - 1, (i >> 1 & 1) * 2 - 1, (i >> 2 & 1) * 2 - 1) * r.uniform(.7, 1.2, 3))
            s.part().ball(d * .27, (.27 + r.uniform(-.03, .05), .25 + r.uniform(-.03, .05), .27 + r.uniform(-.03, .05)), 7, 3, .5, .035)
        return s
    return f


MESHES = {'ganken': ganken, 'onigawara': onigawara, 'munagawara': munagawara, 'mogura': mogura, 'hashira': hashira, 'ishizue': ishizue,
          'tsubute_1': tsubute(31), 'tsubute_2': tsubute(32), 'tsubute_3': tsubute(37), 'ita_1': ita(41), 'ita_2': ita(43), 'ita_3': ita(47),
          'kabuto': kabuto, 'dou': dou, 'hara': hara, 'koura': koura, 'koke': koke, 'kusazuri': kusazuri, 'nawa': nawa, 'shide': shide,
          'sode_r': sode, 'sode_l': mirror(sode), 'kote_r': kote, 'kote_l': mirror(kote), 'haidate_r': haidate, 'haidate_l': mirror(haidate), 'sune_r': sune, 'sune_l': mirror(sune),
          'namazu_ue': namazu_ue, 'namazu_sita': namazu_sita, 'namazu_o': namazu_o, 'kara': kara, 'une_1': une(91), 'une_2': une(92), 'une_3': une(95),
          'ana_1': ana(151), 'ana_2': ana(152), 'ana_3': ana(153), 'kiriha': kiriha, 'ne_1': ne(155), 'ne_2': ne(158), 'araiwa_1': araiwa(161), 'araiwa_2': araiwa(162)}

if __name__ == '__main__':
    args = sys.argv[1:]
    view = None
    if '--view' in args:
        i = args.index('--view')
        view = args[i + 1]
        del args[i:i + 2]
    rows = []
    for name in args or MESHES:
        m = MESHES[name]()
        m.bake(reach=getattr(m, 'reach', .9))
        m.write(name)
        if view:
            rows.append(np.concatenate([m.view(y, p) for y, p in ((0, 6), (35, 14), (90, 8), (200, 25))], 1))
    if view:
        from PIL import Image
        Image.fromarray((np.concatenate(rows) * 255).astype(np.uint8)).save(view)
