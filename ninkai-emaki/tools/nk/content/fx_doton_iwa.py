"""土遁の角の立った岩: 平らな面で切り出した塊（多面体）を寄せ木のように組む。地割れの縁の板・浮岩・山崩しの山。

    python3 tools/nk/content/fx_doton_iwa.py [名前…] [--view 出力.png]

書き出し先 assets/ninkai/fx_mesh/doton/<名前>.json。Java 側は client/jutsu/doton/Iwakumi が読む。
単位はブロック。+Z=正面 +Y=上。塊(group)ごとに分かれているので、崩れる時は塊がそのまま転がる。
形式: {"groups":[[x,y,z]…重心], "parts":[{"g":塊, "m":素材, "v":[x,y,z,u,v,陰 …頂点4つで1面]}]}
素材: 0 岩 1 草の面 2 土 3 幹 4 葉 5 朱塗り 6 黒塗り 7 縄 8 紙 9 岩の割れ口（組んでいる間は見えないので描かなくてよい）
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from fx_doton import OUT, V, _occ, curve, norm  # noqa: E402

ROCK, TURF, SOIL, WOOD, LEAF, SHU, KURO, NAWA, KAMI, KUTI = range(10)
RGB = {ROCK: (.56, .56, .57), TURF: (.42, .60, .26), SOIL: (.50, .36, .24), WOOD: (.36, .26, .17), LEAF: (.20, .36, .20), SHU: (.78, .22, .15), KURO: (.12, .11, .13), NAWA: (.80, .70, .46), KAMI: (.95, .94, .90), KUTI: (.46, .45, .46)}


def clip(poly, n, d):
    """多角形を n・x <= d の側だけ残す"""
    out, k = [], len(poly)
    s = [n @ p - d for p in poly]
    for i in range(k):
        a, b, sa, sb = poly[i], poly[(i + 1) % k], s[i], s[(i + 1) % k]
        if sa <= 0:
            out.append(a)
        if (sa < 0 < sb) or (sb < 0 < sa):
            out.append(a + (b - a) * (sa / (sa - sb)))
    return out


def frame(n):
    e = norm(np.cross(V(0, 1, 0), n)) if abs(n[1]) < .9 else norm(np.cross(V(0, 0, 1), n))
    return e, np.cross(n, e)


def solid(planes):
    """平面 (n, d, 札…) で囲まれた塊の面。[(多角形, n, 札…)]"""
    out = []
    for i, p in enumerate(planes):
        n, d = p[0], p[1]
        x, y = frame(n)
        q = [n * d + x * a + y * b for a, b in ((-60, -60), (60, -60), (60, 60), (-60, 60))]
        for j, o in enumerate(planes):
            if j != i and len(q) > 2:
                q = clip(q, o[0], o[1])
        if len(q) > 2:
            a = sum(np.linalg.norm(np.cross(q[k] - q[0], q[k + 1] - q[0])) for k in range(1, len(q) - 1)) / 2
            if a > 1e-4:
                out.append((q, n, *p[2:]))
    return out


class Kumi:
    def __init__(self, seed):
        self.r, self.groups, self.faces = np.random.default_rng(seed), [], []

    def group(self, c):
        self.groups.append(np.array(c, float))
        return len(self.groups) - 1

    def poly(self, g, m, q, n, grid=1.0, shade=1.0):
        """多角形を grid の升目に割り、1升をブロック1枚の絵にして積む。shade は数か、点→陰 の関数"""
        x, y = frame(n)
        P = np.array([[p @ x, p @ y] for p in q])
        lo, hi = P.min(0), P.max(0)
        o = np.floor(lo / grid) * grid
        o = lo - (lo - o) * .35  # 升目の線を面ごとに少しずらす
        for i in range(int(math.ceil((hi[0] - o[0]) / grid - 1e-6))):
            for j in range(int(math.ceil((hi[1] - o[1]) / grid - 1e-6))):
                a, b = o[0] + i * grid, o[1] + j * grid
                c = list(q)
                for pn, pd in ((-x, -a), (x, a + grid), (-y, -b), (y, b + grid)):
                    c = clip(c, pn, pd)
                    if len(c) < 3:
                        break
                if len(c) < 3:
                    continue
                keep = [c[k] for k in range(len(c)) if np.linalg.norm(c[k] - c[k - 1]) > 1e-3]
                if len(keep) < 3:
                    continue
                uv = [(np.clip((p @ x - a) / grid, 0, 1), 1 - np.clip((p @ y - b) / grid, 0, 1)) for p in keep]
                k = 1
                while k < len(keep) - 1:
                    ids = (0, k, k + 1, k + 2) if k + 2 < len(keep) else (0, k, k + 1, k + 1)
                    self.quad(g, m, [keep[t] for t in ids], [uv[t] for t in ids], n, shade)
                    k += 2

    def quad(self, g, m, q, uv, n, shade=1.0):
        q = np.array(q, float)
        f = np.cross(q[2] - q[0], q[3] - q[1])
        if f @ n < 0:
            q, uv = q[::-1], uv[::-1]
        self.faces.append((g, m, q, np.array(uv, float), norm(np.array(n, float)), shade if callable(shade) else (lambda p, s=shade: s)))

    def block(self, g, m, planes, grid=1.0, shade=1.0, skin=None):
        """平面で囲んだ塊。skin(n, 札) → (素材, 升目, 陰)"""
        for q, n, *tag in solid(planes):
            mm, gg, ss = skin(n, *tag) if skin else (m, grid, shade)
            self.poly(g, mm, q, n, gg, ss)

    def chunk(self, g, m, c, r, k=12, grid=1.0, shade=1.0, rough=.18, skin=None):
        """不揃いな角岩。r=(x,y,z)の半径"""
        c, r = np.array(c, float), np.array(r, float)
        ps = []
        for i in range(k):
            z = 1 - 2 * (i + .5) / k
            a = i * 2.39996 + self.r.uniform(-.35, .35)
            u = V(math.cos(a) * math.sqrt(1 - z * z), z, math.sin(a) * math.sqrt(1 - z * z))
            u = norm(u + self.r.normal(0, .16, 3))
            n = norm(u / r)
            ps.append((n, n @ c + (u * r) @ n * (1 - rough * self.r.random())))
        self.block(g, m, ps, grid, shade, skin)
        return ps

    def tube(self, g, m, pts, rad, k=6, shade=1.0, cap=True):
        """曲がる棒"""
        rings = []
        for i, p in enumerate(pts):
            t = norm(pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)])
            x, y = frame(t)
            rr = rad[i] if hasattr(rad, '__len__') else rad
            rings.append([p + (x * math.cos(a) + y * math.sin(a)) * rr for a in np.arange(k) * 2 * math.pi / k])
        for i in range(len(rings) - 1):
            for j in range(k):
                j1 = (j + 1) % k
                q = [rings[i][j], rings[i][j1], rings[i + 1][j1], rings[i + 1][j]]
                n = norm((q[0] + q[1]) / 2 - pts[i] + 1e-6)
                self.quad(g, m, q, [(j / k, 1), (j1 / k if j1 else 1, 1), (j1 / k if j1 else 1, 0), (j / k, 0)], n, shade)
        if cap:
            for ring, o in ((rings[0], pts[0] - pts[1]), (rings[-1], pts[-1] - pts[-2])):
                for j in range(1, k - 1, 2):
                    ids = (0, j, j + 1, min(j + 2, k - 1))
                    self.quad(g, m, [ring[t] for t in ids], [(0, 0), (1, 0), (1, 1), (0, 1)], norm(o), shade)

    def box(self, g, m, c, h, yaw=0.0, tilt=0.0, grid=1.0, shade=1.0):
        a, b = math.radians(yaw), math.radians(tilt)
        x, z = V(math.cos(a), 0, -math.sin(a)), V(math.sin(a), 0, math.cos(a))
        x, y = x * math.cos(b) + V(0, 1, 0) * math.sin(b), V(0, 1, 0) * math.cos(b) - x * math.sin(b)
        c = np.array(c, float)
        self.block(g, m, [(n * s, (n * s) @ c + t) for n, t in ((x, h[0]), (y, h[1]), (z, h[2])) for s in (1, -1)], grid, shade)

    # -------------------------------------------------------- 仕上げ
    def write(self, name, rays=36, reach=.9, view=None, nameraka=False):
        F = self.faces
        Q = np.array([f[2] for f in F])
        T = np.concatenate([Q[:, (0, 1, 2)], Q[:, (0, 2, 3)]])
        ok = np.linalg.norm(np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]), axis=1) > 1e-6
        T = T[ok]
        a, e1, e2 = T[:, 0], T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]
        d = np.random.default_rng(5).normal(size=(rays, 3))
        d /= np.linalg.norm(d, axis=1)[:, None]
        mid, big = T.mean(1), np.linalg.norm(T - T.mean(1)[:, None], axis=2).max(1)
        parts, shades, kiri = {}, [], []
        for g, m, q, uv, n, sh in F:
            ds = d * np.sign(d @ n)[:, None]
            z = np.linalg.norm(mid - q.mean(0), axis=1) < big + reach + np.linalg.norm(q - q.mean(0), axis=1).max()
            ao = _occ(q * .84 + q.mean(0) * .16 + n * .012, ds, ds @ n, a[z], e1[z], e2[z], reach)
            kiri.append(ao)
        if nameraka:  # ろくろの肌: 同じ点を分けあう、向きの近い面どうしで陰をならす
            ten = {}
            for i, f in enumerate(F):
                for j in range(4):
                    ten.setdefault((f[1], *np.round(f[2][j] * 256).astype(int)), []).append((i, j, f[4]))
            moto = [a.copy() for a in kiri]
            for l in ten.values():
                for i, j, n in l:
                    kiri[i][j] = np.mean([moto[a][b] for a, b, o in l if o @ n > .4])
        for (g, m, q, uv, n, sh), ao in zip(F, kiri):
            k = np.clip((.26 + .74 * ao ** 1.25) * np.array([sh(p) for p in q]), 0, 1)
            shades.append(k)
            v = parts.setdefault((g, m), [])
            for i in range(4):
                v += [*(int(round(x * 512)) for x in q[i]), int(round(uv[i, 0] * 255)), int(round(uv[i, 1] * 255)), int(round(k[i] * 255))]
        os.makedirs(OUT, exist_ok=True)
        with open(f'{OUT}/{name}.json', 'w') as f:
            json.dump({'groups': [[int(round(x * 512)) for x in g] for g in self.groups], 'parts': [{'g': g, 'm': m, 'v': v} for (g, m), v in parts.items()]}, f, separators=(',', ':'))
        P = Q.reshape(-1, 3)
        print(f'{name}: {len(self.groups)} groups, {len(F)} quads, {P.min(0).round(2)} .. {P.max(0).round(2)}, {os.path.getsize(f"{OUT}/{name}.json") // 1024} KB')
        self.sh = shades
        return self

    def view(self, yaw, pitch=12, size=520, apart=0.0):
        a, b = math.radians(yaw), math.radians(pitch)
        f = -V(math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b))
        x = norm(np.cross(f, V(0, 1, 0)))
        y = np.cross(x, f)
        P = np.concatenate([t[2] for t in self.faces])
        c = (P.min(0) + P.max(0)) / 2
        s = size * .46 / np.abs(np.stack([(P - c) @ x, (P - c) @ y])).max()
        img, zb = np.full((size, size, 3), (.60, .70, .82)), np.full((size, size), 1e9)
        rr = np.random.default_rng(2)
        for (g, m, q, uv, n, _), k in zip(self.faces, self.sh):
            if n @ f > 0:
                continue
            q = q + self.groups[g] * apart
            X = np.stack([size / 2 + (q - c) @ x * s, size / 2 - (q - c) @ y * s, (q - c) @ f], 1)
            l = (.70 + .30 * max(-.6, n[1]) + .14 * n[0] ** 2 + .06 * n[2]) * (1 + rr.normal(0, .05))
            for tri in ((0, 1, 2), (0, 2, 3)):
                A, B, C = X[list(tri)]
                x0, x1, y0, y1 = int(max(0, min(A[0], B[0], C[0]))), int(min(size - 1, max(A[0], B[0], C[0]) + 1)), int(max(0, min(A[1], B[1], C[1]))), int(min(size - 1, max(A[1], B[1], C[1]) + 1))
                det = (B[0] - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (B[1] - A[1])
                if x1 < x0 or y1 < y0 or abs(det) < 1e-6:
                    continue
                gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
                u, v = ((gx - A[0]) * (C[1] - A[1]) - (C[0] - A[0]) * (gy - A[1])) / det, ((B[0] - A[0]) * (gy - A[1]) - (gx - A[0]) * (B[1] - A[1])) / det
                z = A[2] + u * (B[2] - A[2]) + v * (C[2] - A[2])
                w = (u >= -.01) & (v >= -.01) & (u + v <= 1.01) & (z < zb[y0:y1 + 1, x0:x1 + 1])
                t = (k[tri[0]] + u * (k[tri[1]] - k[tri[0]]) + v * (k[tri[2]] - k[tri[0]])) * l
                zb[y0:y1 + 1, x0:x1 + 1][w] = z[w]
                img[y0:y1 + 1, x0:x1 + 1][w] = np.clip(t[..., None] * np.array(RGB[m]) * 1.25, 0, 1)[w]
        return img


def voronoi(sites, i, near=30, gap=.0):
    """ほかの種との境の面"""
    d = np.linalg.norm(sites - sites[i], axis=1)
    out = []
    for j in np.argsort(d)[1:near + 1]:
        n = (sites[j] - sites[i]) / d[j]
        out.append((n, n @ (sites[i] + sites[j]) / 2 - gap, 'in'))
    return out


# ================================================================ 地割れ: めくれ上がる縁の土板
def hen(seed):
    """幅およそ1.5(x) 厚み.5 奥行き1.3。割れ目の側が z=0、奥が +Z。上が草。塊0=板 1..=こぼれる土くれ"""
    def f():
        s = Kumi(seed)
        r = s.r
        g = s.group((0, -.2, .6))
        w = .78 + r.uniform(-.06, .10)
        pl = [(V(0, 1, 0), .06), (norm(V(r.uniform(-.2, .2), -1, .35)), .34), (norm(V(r.uniform(-.15, .15), -1, -.45)), .52)]
        for a, d in ((-90 + r.uniform(-14, 14), w), (90 + r.uniform(-14, 14), w), (180 + r.uniform(-20, -6), .02), (180 + r.uniform(6, 20), .02), (r.uniform(-34, -14), 1.15), (r.uniform(14, 34), 1.10)):
            t = math.radians(a)
            pl.append((norm(V(math.sin(t), r.uniform(-.12, .10), math.cos(t))), d))
        s.block(g, SOIL, pl, .8, lambda p: 1.0 if p[1] > -.12 else .62 + .38 * max(0, 1 + (p[1] + .12) / .4), skin=lambda n: (TURF, 1.0, 1.0) if n[1] > .8 else (SOIL, .8, lambda p: max(.45, 1.0 + (p[1]) * 1.1)))
        # 裏に噛んだ石と、割れ目の側に垂れる草の根
        for i in range(2):
            s.chunk(g, ROCK, (r.uniform(-.5, .5), -.34 - .08 * i, .25 + .5 * r.random()), (r.uniform(.16, .28), .15, r.uniform(.14, .24)), 9, .6)
        for i in range(4):
            x = r.uniform(-.6, .6)
            p = curve([(x, -.08, .06), (x + r.uniform(-.08, .08), -.30, -.03), (x + r.uniform(-.15, .15), -.42 - .25 * r.random(), .03)], 4)
            s.tube(g, WOOD, p, [.022, .018, .012, .004], 4, .9, False)
        return s
    return f


# ================================================================ 浮岩
def ukiiwa(seed, moss=True):
    """半径 .5 の角岩。六つの割れ片が噛み合い、上には剥がれた草地が残る。底から土と根が垂れる"""
    def f():
        s = Kumi(seed)
        r = s.r
        out = []
        for i in range(17):
            z = 1 - 2 * (i + .5) / 17
            a = i * 2.39996 + r.uniform(-.3, .3)
            n = norm(V(math.cos(a) * math.sqrt(1 - z * z) * 1.05, z * .95, math.sin(a) * math.sqrt(1 - z * z)) + r.normal(0, .12, 3))
            out.append((n, .46 * r.uniform(.84, 1.08) * (1 - .12 * abs(n[1])), 'out'))
        out = [p for p in out if p[0][1] < .82] + [(norm(V(.10, 1, -.06)), .36, 'top')]
        sites = np.array([norm(V((i & 1) * 2 - 1, (i >> 1 & 1) * 2 - 1, (i >> 2 & 1) * 2 - 1) + r.normal(0, .4, 3)) * .26 for i in (0, 1, 2, 3, 4, 5, 6, 7)][:7])
        for i, c in enumerate(sites):
            g = s.group(c)
            s.block(g, ROCK, out + voronoi(sites, i, gap=.008), .7,
                    skin=lambda n, tag: (TURF, .8, 1.0) if tag == 'top' and moss else (ROCK, .7, lambda p: .62 + .38 * min(1, max(0, (p[1] + .5) / .7))) if tag != 'in' else (KUTI, .7, .70))
        # 底に張りついた土の塊と根
        for i in range(3):
            g = int(np.argmin(sites[:, 1] + r.uniform(0, .1, len(sites))))
            s.chunk(g, SOIL, (r.uniform(-.22, .22), -.40, r.uniform(-.22, .22)), (.16, .12, .16), 9, .5, .9)
        for i in range(5):
            g = int(np.argmin(sites[:, 1] + r.uniform(0, .3, len(sites))))
            x, z = r.uniform(-.25, .25, 2)
            s.tube(g, WOOD, curve([(x, -.36, z), (x * 1.2, -.52, z * 1.2), (x * 1.2 + r.uniform(-.1, .1), -.66 - .12 * r.random(), z)], 4), [.018, .014, .010, .003], 4, 1, False)
        return s
    return f


# ================================================================ 山崩し: 松と鳥居を載せた小さな岩山
def pine(s, g, base, lean, h, yaw=0.0):
    """崖から身を乗り出す黒松。雲のように段になった葉"""
    r = s.r
    lean, base = np.array(lean, float), np.array(base, float)
    side = norm(np.cross(lean + V(0, .01, 0), V(0, 1, 0)))
    p = curve([base - V(0, .5, 0), base + lean * .25 * h + V(0, .30 * h, 0), base + lean * .62 * h + side * .10 * h + V(0, .55 * h, 0), base + lean * .66 * h - side * .04 * h + V(0, .92 * h, 0)], 8)
    s.tube(g, WOOD, p, [.20 * h / 4 * (1.25 - .11 * i) + .03 for i in range(8)], 6)
    pads = [(p[7] + V(0, .06 * h, 0), .24 * h), (p[5] + side * .26 * h + lean * .12 * h, .25 * h), (p[4] - side * .28 * h + V(0, .03 * h, 0), .22 * h), (p[3] + lean * .34 * h, .25 * h)]
    for i, (c, q) in enumerate(pads):
        if i:
            s.tube(g, WOOD, [p[(7, 5, 4, 3)[i]], (p[(7, 5, 4, 3)[i]] + c) / 2 + V(0, -.02 * h, 0), c], [.055 * h / 4 + .02] * 3, 4, 1, False)
        s.chunk(g, LEAF, c, (q * r.uniform(1.0, 1.25), q * .40, q * r.uniform(.9, 1.15)), 12, 1.7, lambda p, c=c, q=q: .55 + .45 * min(1, max(0, (p[1] - c[1]) / (q * .4) * .5 + .5)), .22)


def yama():
    """幅およそ19、地の線(y=0)から上へ15、下へ7。段になった断崖の一段ごとに草の棚があり、松が生える。鳥居と参道は -Z（術者）側"""
    s = Kumi(611)
    r = s.r
    sites, lim = [], []

    def ring(n, y, rad, reach, top, off, flat=.14):
        for i in range(n):
            a = (i + off + r.uniform(-.22, .22)) / n * 2 * math.pi
            q = 1 + r.uniform(-.10, .12)
            u = V(math.sin(a), 0, math.cos(a))
            sites.append(u * rad * q + V(0, y + r.uniform(-.5, .5), 0))
            R, t = reach * q * r.uniform(.92, 1.08), top + r.uniform(-.9, .9)
            pl = []
            for w in (-r.uniform(18, 34), r.uniform(-6, 6), r.uniform(18, 34)):
                b = a + math.radians(w)
                n3 = norm(V(math.sin(b), r.uniform(.10, .34), math.cos(b)))
                pl.append((n3, n3 @ (u * R * (1 if abs(w) < 8 else .985) + V(0, y, 0)), 'cliff'))
            n3 = norm(u * flat * r.uniform(.4, 1.6) + V(0, 1, 0) + r.normal(0, .05, 3))
            pl.append((n3, n3 @ (u * R * .8 + V(0, t, 0)), 'ledge'))
            lim.append(pl)

    def under(n, y, rad, reach, low, off):
        for i in range(n):
            a = (i + off + r.uniform(-.25, .25)) / n * 2 * math.pi
            u = V(math.sin(a), 0, math.cos(a))
            sites.append(u * rad + V(0, y, 0))
            pl = []
            for w in (-28, 0, 28):
                b = a + math.radians(w + r.uniform(-8, 8))
                n3 = norm(V(math.sin(b), -r.uniform(.45, .95), math.cos(b)))
                pl.append((n3, n3 @ (u * reach * r.uniform(.94, 1.06) + V(0, y, 0)), 'root'))
            n3 = norm(V(r.uniform(-.3, .3), -1, r.uniform(-.3, .3)) + u * .3)
            pl.append((n3, n3 @ (u * rad + V(0, low + r.uniform(-.8, .6), 0)), 'root'))
            pl.append((V(0, 1, 0), .15 + r.uniform(-.1, .1), 'ledge'))
            lim.append(pl)

    under(12, -1.6, 6.8, 8.9, -3.0, 0)
    under(7, -3.6, 3.6, 5.6, -6.0, .3)
    under(1, -5.0, .1, 2.2, -7.2, 0)
    ring(12, 1.6, 6.6, 8.2, 2.6, .5)
    ring(9, 4.6, 4.7, 6.1, 5.8, .1)
    ring(7, 7.8, 3.4, 4.9, 9.1, .6)
    ring(5, 10.6, 2.2, 3.7, 11.8, .2)
    ring(3, 13.0, 1.0, 2.5, 14.4, .1, .5)
    ring(4, 3.0, 1.6, 9, 14, .4)
    ring(2, 7.0, .7, 9, 14, .4)
    sites = np.array(sites)

    def skin(site):
        def f(n, tag):
            if tag == 'in':
                return KUTI, 5.0, .62
            if tag == 'ledge' and n[1] > .7:
                return TURF, 1.5, 1.0
            if tag == 'root':
                if site[1] > -2.6:
                    return SOIL, 1.8, lambda p: .70 + .30 * min(1, max(0, (p[1] + 5) / 5))
                return ROCK, 1.9, lambda p: .60 + .30 * min(1, max(0, (p[1] + 8) / 6))
            # 断崖: 裾は湿って暗く、縦に雨の筋、横に地層
            return ROCK, 1.7, lambda p: (.80 + .20 * min(1, max(0, p[1] / 9))) * (1 - .10 * (math.sin(p[1] * 2.3 + p[0] * .4) > .55)) * (1 - .10 * (math.sin(math.atan2(p[0], p[2]) * 31) > .72))
        return f

    tops = []
    for i, c in enumerate(sites):
        g = s.group(c)
        pl = lim[i] + voronoi(sites, i, 34, .035)
        s.block(g, ROCK, pl, skin=skin(c))
        fs = [(q, n) for q, n, t in solid(pl) if t == 'ledge']
        if fs and c[1] > 0:
            q = np.array(fs[0][0])
            m = q.mean(0)
            # 棚は中より外側に広いので、縁に寄せて生やす
            e = q[np.argmax(np.hypot(q[:, 0], q[:, 2]))]
            tops.append((g, m, m * .55 + e * .45, max(np.linalg.norm(q - m, axis=1))))
    # 鳥居: 術者の側の、いちばん低い棚
    low = [t for t in tops if t[1][1] < 4.5 and t[3] > 1.2]
    gate = min(low, key=lambda t: t[1][2] - .3 * t[1][1])
    used = {gate[0]}
    summit = max(tops, key=lambda t: t[1][1])
    used.add(summit[0])
    n = 0
    for g, m, e, w in sorted(tops, key=lambda t: -t[3]):
        if g in used or w < .8 or n >= 13:
            continue
        o = norm(V(e[0], 0, e[2]))
        pine(s, g, e - o * .4, o * r.uniform(.25, .7) + r.normal(0, .12, 3) * V(1, 0, 1), min(5.2, 2.6 + w * r.uniform(.8, 1.3)) * (1.0 if m[1] < 9 else .85))
        n += 1
    s.box(gate[0], ROCK, gate[1] + V(0, -.1, 0), (1.9, .25, 1.0), math.degrees(math.atan2(-gate[1][0], -gate[1][2])))
    torii(s, gate[0], gate[1] + V(0, .1, 0), math.degrees(math.atan2(-gate[1][0], -gate[1][2])), 1.25)
    # 参道の石段: 鳥居から隣の棚の間を、稲妻に折れて登る
    a0, x = math.atan2(gate[1][0], gate[1][2]), gate[1]
    for i in range(13):
        t = i / 12
        a, rad, y = a0 + .55 * math.sin(t * 5.2), 6.2 - 3.6 * t, gate[1][1] + .2 + t * 6.6
        g = int(np.argmin(np.linalg.norm(sites - V(math.sin(a) * rad, y, math.cos(a) * rad), axis=1)))
        s.box(g, ROCK, V(math.sin(a) * (rad + .9), y, math.cos(a) * (rad + .9)), (.62, .13, .42), math.degrees(a), 0, 1, 1.15)
    # 頂の磐座: 注連縄を締めた岩
    c = summit[1] + V(0, .7, 0)
    s.chunk(summit[0], ROCK, c, (.95, 1.35, .85), 13, 1.0, 1.0, .15)
    k = 14
    p = [c + V(math.cos(i / k * 2 * math.pi) * 1.0, .02 + .05 * math.sin(i * 1.7), math.sin(i / k * 2 * math.pi) * .92) for i in range(k + 1)]
    s.tube(summit[0], NAWA, p, .13, 5, 1, False)
    for i in range(0, k, 2):
        o = norm(p[i] - c)
        t = np.cross(o, V(0, 1, 0))
        for j in range(3):
            q = p[i] + o * .14 + t * (.10 if j % 2 else -.02) - V(0, .10 + .22 * j, 0)
            s.quad(summit[0], KAMI, [q - t * .11, q + t * .11, q + t * .11 - V(0, .24, 0), q - t * .11 - V(0, .24, 0)], [(0, 0), (1, 0), (1, 1), (0, 1)], o)
            s.quad(summit[0], KAMI, [q - t * .11 - o * .01, q + t * .11 - o * .01, q + t * .11 - V(0, .24, 0) - o * .01, q - t * .11 - V(0, .24, 0) - o * .01], [(0, 0), (1, 0), (1, 1), (0, 1)], -o)
    # 引き抜かれた根と、ぶら下がる土
    for i in range(22):
        a, rad = r.uniform(0, 6.28), r.uniform(2, 8)
        y = -1.8 - (8.6 - rad) * .72
        g = int(np.argmin(np.linalg.norm(sites - V(math.sin(a) * rad, y, math.cos(a) * rad), axis=1)))
        b, l = V(math.sin(a) * rad, y + .6, math.cos(a) * rad), r.uniform(1.4, 3.6)
        d = V(r.uniform(-.4, .4), -1, r.uniform(-.4, .4))
        s.tube(g, WOOD, curve([b, b + d * l * .5 + V(r.uniform(-.4, .4), 0, r.uniform(-.4, .4)), b + d * l], 5), [.17, .13, .10, .06, .02], 5, .8, False)
    return s


def torii(s, g, at, yaw, k):
    """反りのある笠木を載せた鳥居。幅 3.2k 高さ 3.3k"""
    a = math.radians(yaw)
    X, Z = V(math.cos(a), 0, -math.sin(a)), V(math.sin(a), 0, math.cos(a))

    def P(x, y, z=0):
        return at + (X * x + V(0, y, 0) + Z * z) * k

    for q in (1, -1):
        s.tube(g, SHU, [P(q * 1.16, -.4), P(q * 1.12, 1.3), P(q * 1.06, 2.75)], [.17 * k, .16 * k, .15 * k], 8)
        s.tube(g, KURO, [P(q * 1.165, -.3), P(q * 1.15, .30)], .20 * k, 8)
    s.tube(g, SHU, [P(-1.55, 2.12), P(1.55, 2.12)], .12 * k, 4)
    s.box(g, SHU, P(0, 2.45), (.10 * k, .26 * k, .08 * k), yaw)
    for y, t, l, m in ((2.84, .13, 1.62, SHU), (3.08, .12, 1.92, KURO)):
        n = 8
        for i in range(n):
            x0, x1 = -l + 2 * l * i / n, -l + 2 * l * (i + 1) / n
            c0, c1 = .22 * (x0 / l) ** 2 * l * .6, .22 * (x1 / l) ** 2 * l * .6
            w = .17 if m == SHU else .23
            q = [[P(x, y + c + e * t, z * w) for x, c in ((x0, c0), (x1, c1))] for e, z in ((-1, -1), (-1, 1), (1, 1), (1, -1))]
            for j in range(4):
                A, B = q[j], q[(j + 1) % 4]
                nn = norm(np.cross(A[1] - A[0], B[0] - A[0]))
                mid = (A[0] + A[1] + B[0] + B[1]) / 4 - P((x0 + x1) / 2, y + (c0 + c1) / 2)
                s.quad(g, m, [A[0], A[1], B[1], B[0]], [(0, 1), (1, 1), (1, 0), (0, 0)], nn if nn @ mid > 0 else -nn)
            if i in (0, n - 1):
                e = 0 if i == 0 else 1
                s.quad(g, m, [q[j][e] for j in range(4)], [(0, 1), (1, 1), (1, 0), (0, 0)], X * (1 if e else -1))


MESHES = {'hen_1': hen(71), 'hen_2': hen(72), 'hen_3': hen(76), 'uki_1': ukiiwa(81), 'uki_2': ukiiwa(84), 'uki_3': ukiiwa(88), 'yama': yama}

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
        m.write(name, reach=2.4 if name == 'yama' else .6)
        if view:
            rows.append(np.concatenate([m.view(180, 4), m.view(215, 18), m.view(60, -20), m.view(200, 10, apart=.35)], 1))
    if view:
        from PIL import Image
        Image.fromarray((np.concatenate(rows) * 255).astype(np.uint8)).save(view)
