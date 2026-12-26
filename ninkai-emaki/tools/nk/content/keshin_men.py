"""化身の面。彫りを高さの式で作り、形（.men）・色の絵・素材の絵を書き出す。

    python3 tools/nk/content/keshin_men.py [hiougi …] [--view 出力先]

面の座標: x=面から見て左が正（見る人の右）、y=上、z=正面。1 = 顔の幅の半分。
絵は横を角度で開いてあり（X = W/2 + W/2 * s, x = 幅(y) * sin(s*84°)/sin(84°)）、脇の面でも画素が伸びない。上 960 段が表、残りが裏の木地。
.men: int16 の 列, 行、続けて 列*行 個の (x y z)*4096。表の面だけ。穴は絵の透明で抜く。裏と厚みは client/keshin/Omote が作る。
"""
import math
import os
import struct
import sys

import numpy as np
from PIL import Image
from scipy import ndimage
from scipy.interpolate import PchipInterpolator

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from keshin_nui import ROOT, bez, rgb, smooth, vnoise  # noqa: E402

OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures/keshin')
MESH = os.path.join(ROOT, 'src/main/resources/assets/ninkai/keshin')
W, H = 768, 960
TOP, BOTTOM = 1.32, -1.34
A = math.radians(84)


def g(d, r):
    return np.exp(-(d / r) ** 2)


def seg(X, Y, pts):
    """折れ線までの距離と、線に沿った 0..1"""
    p = np.asarray(pts, float)
    best, al = np.full(X.shape, 9.0), np.zeros(X.shape)
    L = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(p, axis=0).T))])
    for i in range(len(p) - 1):
        a, b = p[i], p[i + 1]
        ab = b - a
        t = np.clip(((X - a[0]) * ab[0] + (Y - a[1]) * ab[1]) / max(ab @ ab, 1e-9), 0, 1)
        d = np.hypot(X - a[0] - ab[0] * t, Y - a[1] - ab[1] * t)
        m = d < best
        best[m] = d[m]
        al[m] = ((L[i] + (L[i + 1] - L[i]) * t) / L[-1])[m]
    return best, al


class Men:
    """1つの面。sculpt が高さと覆い（穴・歯・縁…）を、paint が色を作る"""
    # (y, 幅) の輪郭
    edge = [(1.32, .30), (1.26, .52), (1.1, .74), (.8, .92), (.4, 1.0), (0, .985), (-.4, .90), (-.75, .72), (-1.0, .52), (-1.2, .32), (-1.30, .18), (-1.34, .08)]
    depth = .66

    def width(self, y):
        e = np.array(self.edge)[::-1]
        return PchipInterpolator(e[:, 0], e[:, 1])(np.clip(y, e[0, 0], e[-1, 0]))

    def grid(self, w, h):
        s = np.linspace(-1, 1, w)[None].repeat(h, 0)
        y = np.linspace(TOP, BOTTOM, h)[:, None].repeat(w, 1)
        return self.width(y) * np.sin(s * A) / math.sin(A), y, s

    def base(self, x, y, s):
        up = PchipInterpolator([-1.34, -1.1, -.6, 0, .5, 1.0, 1.32], [.42, .70, .92, 1.0, .99, .84, .42])(np.clip(y, -1.34, 1.32))
        return self.depth * np.cos(s * A) ** .82 * up

    def build(self, name, view=None):
        x, y, s = self.grid(W, H)
        self.x, self.y, self.s, self.masks = x, y, s, {}
        z = self.base(x, y, s) + self.sculpt(x, y)
        self.z = z
        px = (TOP - BOTTOM) / H
        gx = np.gradient(z, axis=1) / np.maximum(np.gradient(x, axis=1), 1e-3)
        gy = -np.gradient(z, axis=0) / px
        n = np.stack([-gx, -gy, np.ones_like(z)], -1)
        self.n = n / np.linalg.norm(n, axis=-1, keepdims=True)
        blur = lambda r: ndimage.gaussian_filter(z, r, mode='nearest')
        self.ao = np.clip((blur(5) - z) * 9 + (blur(16) - z) * 4.2 + (blur(40) - z) * 1.6, -1, 1)   # 正=くぼみ
        self.ridge = np.clip((z - blur(4)) * 34, 0, 1)
        col, mat, hole = self.paint(x, y)
        a = np.where(hole > .5, 0, 1)
        back, bmat = self.wood()
        tex = np.zeros((1280, W, 4), np.uint8)
        m2 = np.zeros((1280, W, 3), np.uint8)
        lum = col @ np.array([.3, .59, .11])
        q = np.round(lum * 30) / 30
        col = np.clip(col * ((q + .04) / (lum + .04))[..., None], 0, 1)
        tex[:H, :, :3], tex[:H, :, 3], m2[:H] = np.clip(col, 0, 1) * 255, a * 255, np.clip(mat, 0, 1) * 255
        tex[H:, :, :3], tex[H:, :, 3], m2[H:] = np.clip(back, 0, 1) * 255, a[(np.arange(1280 - H) + .5).astype(float).__mul__(H / (1280 - H)).astype(int)] * 255, np.clip(bmat, 0, 1) * 255
        os.makedirs(OUT, exist_ok=True)
        os.makedirs(MESH, exist_ok=True)
        Image.fromarray(tex, 'RGBA').save(f'{OUT}/{name}_men.png', optimize=True)
        Image.fromarray(m2).save(f'{OUT}/{name}_men_m.png', optimize=True)
        cols, rows = 53, 67
        gx_, gy_, gs = self.grid(cols, rows)
        zz = ndimage.map_coordinates(ndimage.gaussian_filter(z, 2.2, mode='nearest'), [np.linspace(0, H - 1, rows)[:, None].repeat(cols, 1), np.linspace(0, W - 1, cols)[None].repeat(rows, 0)], order=1)
        with open(f'{MESH}/{name}.men', 'wb') as f:
            f.write(struct.pack('>hh', cols, rows))
            for v in np.stack([gx_, gy_, zz], -1).reshape(-1):
                f.write(struct.pack('>h', int(round(v * 4096))))
        print(name, 'men', os.path.getsize(f'{OUT}/{name}_men.png') // 1024, 'KB')
        self.stamps(name, col, mat, a)
        if view:
            self.preview(col, mat, a, view + f'/{name}_men.png')

    def shot(self, col, mat, a, w, h, k, yaw=0, pitch=0, roll=0, eye=None):
        """光と影を塗り分けた面の絵（RGBA 0..1）。k=1 あたりの画素"""
        Y, P, Z = math.radians(yaw), math.radians(pitch), math.radians(roll)
        v = np.stack([self.x, self.y, self.z - .2], -1)
        R = np.array([[math.cos(Z), -math.sin(Z), 0], [math.sin(Z), math.cos(Z), 0], [0, 0, 1]]) @ np.array([[1, 0, 0], [0, math.cos(P), -math.sin(P)], [0, math.sin(P), math.cos(P)]]) \
            @ np.array([[math.cos(Y), 0, math.sin(Y)], [0, 1, 0], [-math.sin(Y), 0, math.cos(Y)]])
        p, n = v @ R.T, self.n @ R.T
        X, Yp = ((p[..., 0] * k) + w / 2).astype(int).ravel(), (h / 2 - p[..., 1] * k).astype(int).ravel()
        L = np.array([-.42, .66, .62])
        d = (n @ L) * .5 + .5
        lit = .40 + .40 * smooth(.50, .56, d) + .30 * smooth(.80, .87, d)
        hv = L + np.array([0, 0, 1])
        sp = smooth(.93, .97, (n * hv / np.linalg.norm(hv)).sum(-1)) * (.35 + mat[..., 0])
        c = np.clip(col * lit[..., None] + sp[..., None] * np.array([1, .9, .7]) * .5, 0, 1)
        if eye is not None:
            c[a == 0] = eye
        buf = np.zeros((h, w, 4))
        o = np.argsort(p[..., 2].ravel())
        o = o[(n[..., 2].ravel()[o] > -.05)]
        cc = np.concatenate([c.reshape(-1, 3), np.ones((c.size // 3, 1))], 1)
        for ox in (0, 1):
            buf[np.clip(Yp[o], 0, h - 1), np.clip(X[o] + ox, 0, w - 1)] = cc[o]
        return buf

    def stamps(self, name, col, mat, a):
        """画面の隅の小さな面（色・白木・目の光）と、持ち物の絵"""
        gui = os.path.join(OUT, '..', 'gui', 'keshin')
        os.makedirs(gui, exist_ok=True)

        def small(b, w, h, line=None, grow=0):
            f = b.shape[0] // h
            b = b.copy()
            if line is not None:
                m = ndimage.binary_dilation(b[..., 3] > .5, iterations=grow)
                e = m & (b[..., 3] < .5)
                b[e, :3], b[e, 3] = line, 1
            pm = b.copy()
            pm[..., :3] *= b[..., 3:]
            pm = pm.reshape(h, f, w, f, 4).mean((1, 3))
            pm[..., :3] /= np.maximum(pm[..., 3:], 1e-4)
            return Image.fromarray((np.clip(pm, 0, 1) * 255).astype(np.uint8), 'RGBA')
        ink = rgb(0x0c0a10)
        k = 146
        small(self.shot(col, mat, a, 384, 464, k, eye=rgb(0x120508)), 96, 116, ink, 8).save(f'{gui}/{name}.png', optimize=True)
        # 白木: 彫りだけが見える、まだ塗られていない面
        lum = (col @ np.array([.3, .59, .11]))[..., None]
        white = np.clip(rgb(0xf2ead8) * (.92 + .34 * lum) - np.clip(self.ao, 0, 1)[..., None] * .30, 0, 1)
        small(self.shot(white, mat * 0, a, 384, 464, k, eye=rgb(0x2a241f)), 96, 116, ink, 8).save(f'{gui}/{name}_shiro.png', optimize=True)
        eyes = self.shot(np.zeros_like(col), mat * 0 - .35, a, 384, 464, k, eye=(1, 1, 1))
        glow = np.zeros_like(eyes)
        m = eyes[..., 0] * eyes[..., 3]
        glow[..., :3] = 1
        glow[..., 3] = np.clip(m + ndimage.gaussian_filter(m, 7) * 1.1 + ndimage.gaussian_filter(m, 20) * .9, 0, 1)
        small(glow, 96, 116).save(f'{gui}/{name}_me.png', optimize=True)
        icon = os.path.join(OUT, '..', 'item', 'keshin')
        os.makedirs(icon, exist_ok=True)
        small(self.shot(col, mat, a, 512, 512, 186, yaw=-24, pitch=6, roll=-9, eye=rgb(0x120508)), 64, 64, ink, 9).save(f'{icon}/omote_{name}.png', optimize=True)

    def preview(self, col, mat, a, path):
        """正面・上向き・下向き・横顔を、本番の陰影に近い塗り分けで"""
        ims = []
        for yaw, pitch in ((0, 0), (0, -20), (0, 20), (38, 0), (70, -5)):
            w, h = 460, 560
            Y, P = math.radians(yaw), math.radians(pitch)
            v = np.stack([self.x, self.y, self.z - .2], -1)
            R = np.array([[1, 0, 0], [0, math.cos(P), -math.sin(P)], [0, math.sin(P), math.cos(P)]]) @ np.array([[math.cos(Y), 0, math.sin(Y)], [0, 1, 0], [-math.sin(Y), 0, math.cos(Y)]])
            p, n = v @ R.T, self.n @ R.T
            X = ((p[..., 0] * 200) + w / 2).astype(int).ravel()
            Yp = (h / 2 - p[..., 1] * 200).astype(int).ravel()
            L = np.array([-.42, .66, .62])
            d = (n @ L) * .5 + .5
            lit = .34 + .40 * smooth(.50, .56, d) + .30 * smooth(.80, .87, d)
            sp = smooth(.93, .97, (n * (L + np.array([0, 0, 1])) / np.linalg.norm(L + np.array([0, 0, 1]))).sum(-1)) * (.35 + mat[..., 0])
            c = np.clip(col * lit[..., None] + sp[..., None] * np.array([1, .9, .7]) * .5, 0, 1)
            c[a == 0] = (1, .55, .12)
            buf, zb = np.full((h, w, 3), .10), np.full((h, w), -9.0)
            o = np.argsort(p[..., 2].ravel())
            o = o[(n[..., 2].ravel()[o] > -.05)]
            for ox in (0, 1):
                buf[np.clip(Yp[o], 0, h - 1), np.clip(X[o] + ox, 0, w - 1)] = c.reshape(-1, 3)[o]
            ims.append(buf)
        Image.fromarray((np.concatenate(ims, 1) * 255).astype(np.uint8)).save(path)

    def wood(self):
        """裏: 黒漆を拭いた木地に、鑿の跡"""
        h = 1280 - H
        X, Y = np.meshgrid(np.arange(W), np.arange(h))
        n = vnoise(W, h, 9, 90, 3) * .5 + vnoise(W, h, 40, 160, 4) * .7
        row = np.floor(Y / 26 + .25 * np.sin(X / 60))
        cell = ((X + row * 31) % 62) / 62 - .5
        dent = 1 - np.clip((cell * 2) ** 2 + ((Y / 26 + .25 * np.sin(X / 60)) % 1 * 2 - 1) ** 2, 0, 1)
        t = np.clip(.42 + .12 * n + .22 * (dent - .5), 0, 1)
        c = np.stack([np.interp(t, [0, .5, 1], [rgb(k)[i] for k in (0x1d0e0a, 0x5a3420, 0xa06c42)]) for i in range(3)], -1)
        m = np.zeros((h, W, 3))
        m[..., 0] = .12
        return c, m


def kintsugi(self, col, mat, pts, w=.012, seed=1):
    """ひびを金で継いだ跡"""
    p = np.asarray(pts, float)
    r = np.random.default_rng(seed)
    q = []
    for a, b in zip(p[:-1], p[1:]):
        for t in np.linspace(0, 1, 7, endpoint=False):
            q.append(a + (b - a) * t + r.normal(0, .007, 2))
    q.append(p[-1])
    d, al = seg(self.x, self.y, q)
    k = smooth(w * (1.2 - .5 * al), w * .4 * (1.2 - .5 * al), d)
    col[:] = col * (1 - k[..., None]) + rgb(0xf0c25a) * k[..., None]
    mat[..., 0] = np.maximum(mat[..., 0], k)
    mat[..., 1] *= 1 - k


class Hiougi(Men):
    """緋扇: 胡粉の白に朱の隈、歯は金の笑い面。頬の隈は、目尻へ向けて開く扇の骨。薄い一枚の板として宙に浮く"""
    depth = .40

    def sculpt(self, x, y):
        X = np.abs(x)
        z = np.zeros_like(x)
        M = self.masks
        # 頬: 笑って持ち上がる
        z += .20 * g(np.hypot((X - .55) / 1.05, y + .06), .30)
        # 眼窩
        z -= .13 * g(np.hypot((X - .40) / 1.35, (y - .36) / .75), .25)
        # 額の張りと、眉間のしわ
        z += .05 * g(np.hypot(x / 1.6, y - .85), .42)
        z -= .055 * g(X - .075 - .05 * (y - .46), .022) * smooth(.34, .44, y) * smooth(.72, .58, y)
        # 眉: 外へ跳ね上がる炎。三つの房
        brows = [[(.13, .50), (.26, .66), (.46, .74), (.70, .72), (.86, .92)], [(.30, .66), (.44, .80), (.58, .84), (.68, 1.02)], [(.20, .58), (.27, .76), (.36, .84), (.42, 1.02)]]
        bm = np.zeros_like(x)
        for i, b in enumerate(brows):
            d, al = seg(X, y, bez([b[0], b[1], b[-2], b[-1]], 20))
            w = (.075 if i == 0 else .052) * (np.sin(np.clip(al * 1.02 + .05, 0, 1) * math.pi) ** .55 * (1.05 - .55 * al) + .06)
            z += .085 * smooth(w * 1.15, w * .35, d)
            bm = np.maximum(bm, smooth(w, w * .85, d))
        M['brow'] = bm
        # 鼻
        r = PchipInterpolator([-.26, -.21, -.12, .10, .45, .62], [.0, .12, .30, .235, .10, 0])(np.clip(y, -.26, .62))
        wn = np.interp(y, [-.2, -.08, .1, .5], [.15, .135, .10, .075])
        z += r * g(X, wn)
        z += .12 * g(np.hypot(X - .145, (y + .115) / .85), .075)
        z -= .10 * g(np.hypot(X - .085, (y + .175) / .6), .04)
        # 目: 三日月の穴
        xc, wd = .41, .265
        q = (X - xc) / wd
        low = .215 + .155 * (1 - q * q) + .05 * q
        up = low + .115 * np.clip(1 - q * q, 0, 1) ** .7
        inside = np.minimum(y - low, up - y) * (np.abs(q) < 1)
        M['eye'] = (inside > 0) & (np.abs(q) < 1)
        ed, _ = seg(X, y, [(xc + wd * t, .215 + .155 * (1 - t * t) + .05 * t) for t in np.linspace(-1.1, 1.12, 40)])
        eu, _ = seg(X, y, [(xc + wd * t, .215 + .155 * (1 - t * t) + .05 * t + .115 * max(0, 1 - t * t) ** .7) for t in np.linspace(-1.1, 1.12, 40)])
        M['lid'] = np.minimum(ed, eu)
        z += .040 * g(ed, .050) + .060 * g(eu, .045)
        for k in range(3):  # 目尻の笑いじわ
            d, al = seg(X, y, [(.70, .25 + .05 * k), (.80, .22 + .09 * k), (.91, .24 + .13 * k)])
            z -= .030 * g(d, .016) * (1 - al * .6)
        # 口: 大きく裂けた笑い
        t = np.clip(X / .60, 0, 1.2)
        lipu = -.46 + .20 * t ** 2.2
        lipl = -.95 + .69 * t ** 2.6
        gap = np.minimum(lipu - y, y - lipl)
        mouth = smooth(0, .03, gap) * (X < .60)
        M['mouth'] = mouth
        z -= mouth * .20
        lu, _ = seg(X, y, [(.60 * k, -.46 + .20 * k ** 2.2) for k in np.linspace(0, 1, 40)])
        ll, _ = seg(X, y, [(.60 * k, -.95 + .69 * k ** 2.6) for k in np.linspace(0, 1, 60)])
        z += .085 * g(lu + .0, .052) * (1 - mouth) + .10 * g(ll, .058) * (1 - mouth)
        M['lip'] = np.minimum(lu, ll)
        # 歯: 上の大きな列と下の小さな列
        n = 4.2
        c = X / .60 * n
        f = np.abs(c % 1 - .5) * 2
        u0 = lipu - .185 + .07 * t
        l0 = lipl + .115 - .03 * t
        tu = smooth(0, .02, y - u0 - .03 * f ** 3) * mouth
        tl = smooth(0, .02, l0 - y - .025 * f ** 3) * mouth
        z += (tu * .165 + tl * .125) * (1 - .45 * f ** 4)
        M['teeth'], M['gapline'] = np.maximum(tu, tl), f
        # 頬から顎へ回る深いしわ
        d, al = seg(X, y, bez([(.17, -.10), (.42, -.16), (.74, -.26), (.72, -.52), (.71, -.70), (.56, -.92), (.38, -1.06)], 16))
        z -= .070 * g(d, .034) * np.sin(np.clip(al, .04, .96) * math.pi) ** .6
        z += .035 * g(d - .075, .05)
        # 顎
        z += .16 * g(np.hypot(x / 1.25, y + 1.13), .17)
        z -= .05 * g(np.hypot(x / 2.0, y + 1.0), .05)
        # こめかみ: 後ろへ流れる炎の彫り
        lick = np.zeros_like(x)
        for k in range(6):
            a0 = 1.20 - k * .23
            d, al = seg(X, y, bez([(1.0 - .02 * k, a0 - .42), (.93, a0 - .30), (.92 - .02 * k, a0 - .16), (.70 + .035 * k, a0)], 18))
            w = .050 * (np.sin(np.clip(al + .05, 0, 1) * math.pi) ** .6 + .05)
            z += .070 * smooth(w * 1.4, w * .3, d)
            lick = np.maximum(lick, smooth(w * 1.02, w * .8, d))
        M['lick'] = lick * (1 - bm)
        # 額の扇（浮き彫り）
        fx, fy = x, y - .82
        rr, an = np.hypot(fx, fy), np.degrees(np.arctan2(fx, fy))
        fanm = smooth(.30, .29, rr) * smooth(.105, .115, rr) * smooth(66, 64, np.abs(an))
        z += fanm * (.045 + .018 * np.cos(np.radians(an * 360 / 13.2)))
        z += .05 * smooth(.045, .03, rr)
        M['fan'], M['fan_r'], M['fan_a'], M['kaname'] = fanm, rr, an, smooth(.045, .038, rr)
        return z

    def paint(self, x, y):
        M, X = self.masks, np.abs(x)
        n1 = vnoise(W, H, 70, 70, 5) * .6 + vnoise(W, H, 22, 40, 6) * .4
        t = np.clip(.66 - self.ao * .62 + .12 * self.n[..., 1] + .06 * n1, 0, 1)
        col = np.stack([np.interp(t, [0, .25, .5, .75, 1], [rgb(k)[i] for k in (0x5a3a34, 0xb0907c, 0xe4d2ba, 0xf7eedc, 0xfffcf4)]) for i in range(3)], -1)
        mat = np.zeros((H, W, 3))
        mat[..., 0] = .06           # 胡粉は照らない

        def put(m, c, gold=None, glow=0.0):
            m = np.clip(m, 0, 1)
            c = c if isinstance(c, np.ndarray) and c.ndim == 3 else np.broadcast_to(rgb(c), col.shape)
            col[:] = col * (1 - m[..., None]) + c * m[..., None]
            if gold is not None:
                mat[..., 0] = mat[..., 0] * (1 - m) + gold * m
            mat[..., 1] = mat[..., 1] * (1 - m) + glow * m
        sh = np.clip(.62 - self.ao * .6 + .22 * self.n[..., 1], 0, 1)
        goldc = np.stack([np.interp(sh, [0, .3, .6, .85, 1], [rgb(k)[i] for k in (0x4a2508, 0x9c6218, 0xdba23a, 0xf7d67a, 0xfff4c8)]) for i in range(3)], -1)
        # 胡粉がすれて、下の朱が覗く。細かい貫入
        wear = smooth(.45, .85, self.ridge + .30 * vnoise(W, H, 13, 13, 8) + .15 * vnoise(W, H, 5, 5, 9) - .16)
        put(wear * .50 * (1 - M['mouth']), 0xa8402a)
        crack = np.abs(vnoise(W, H, 46, 46, 17)) + .5 * np.abs(vnoise(W, H, 17, 17, 18))
        put(smooth(.030, .010, crack) * .30 * (1 - M['mouth']), 0x8a6a58)
        # 隈: 鼻の脇を要に、頬からこめかみへ扇の骨のように開く四筋の炎。片側は鋭く、片側はぼかす
        kuma, soft = np.zeros((H, W)), np.zeros((H, W))
        rays = [((.50, .13), (.66, .02), (.82, .02), (.95, .20)), ((.42, .09), (.62, -.10), (.84, -.12), (.97, .02)), ((.33, .07), (.54, -.20), (.80, -.28), (.95, -.20)), ((.24, .06), (.40, -.22), (.66, -.40), (.84, -.46)),
                ((.15, .30), (.12, .46), (.16, .62), (.33, .62)), ((.62, .56), (.76, .54), (.88, .62), (.93, .80)), ((.10, .62), (.14, .84), (.34, 1.00), (.46, 1.16)), ((.0, -1.30), (.10, -1.20), (.12, -1.10), (.03, -1.00))]
        for i, r in enumerate(rays):
            d, al = seg(X, y, bez(r, 24))
            w = (.046, .046, .044, .038, .044, .040, .046, .040)[i] * (np.sin(np.clip(al * .97 + .06, 0, 1) * math.pi) ** .5 * (1.15 - .55 * al))
            kuma = np.maximum(kuma, smooth(w, w * .82, d))
            soft = np.maximum(soft, g(d, w * 1.5 + .004) * .42)
        keep = (1 - M['mouth']) * (1 - M['fan'])
        put(soft * keep, 0xe2583a)
        put(kuma * keep, 0xc01a1a, .22)
        put(kuma * keep * smooth(.25, .7, self.ao), 0x6a0c14)
        # 彫りの底の墨
        put(smooth(.34, .72, self.ao) * .55 * (1 - M['mouth']), 0x4a2420, .05)
        put(M['lick'], goldc, .95)
        put(M['brow'], 0x120709, .4)
        d = ndimage.gaussian_filter(M['brow'], 1.2)
        put(smooth(.10, .35, d) * smooth(.95, .6, d), goldc, 1)
        # 目の縁
        put(smooth(.075, .055, M['lid']) * .92, 0x160609, .3)
        put(smooth(.034, .024, M['lid']), goldc, 1)
        # 口
        put(smooth(.060, .045, M['lip']) * (1 - M['mouth']), 0x1a0a0c, .5)
        put(smooth(.030, .020, M['lip']), goldc, 1)
        put(M['mouth'], 0x140305, .05)
        put(M['mouth'] * smooth(-.70, -.84, y) * (1 - M['teeth']), 0x8f1a1a, .3)
        put(M['teeth'], goldc, 1)
        put(M['teeth'] * smooth(.90, .985, M['gapline']), 0x3a1a08, .2)
        # 額の扇
        put(M['fan'], goldc, 1)
        put(M['fan'] * smooth(.018, .008, np.abs(M['fan_r'] - .27)), 0x7e0f16, .2)
        put(M['fan'] * smooth(.13, .16, .30 - M['fan_r']) * 0, 0x7e0f16)
        put(M['kaname'], goldc, 1)
        kintsugi(self, col, mat, [(-.99, .16), (-.80, .10), (-.70, -.04), (-.60, -.10), (-.56, -.24)], .013, 3)
        kintsugi(self, col, mat, [(-.70, -.04), (-.74, -.20), (-.70, -.33)], .010, 4)
        e = np.minimum(1, (1 - np.abs(self.s)) * 12)
        put((1 - e) * .9, goldc, 1)
        # 目の穴と、歯の間の暗がりの奥
        hole = M['eye'] * 1.0
        return col, mat, hole


import keshin_men_shiki  # noqa: E402

MEN = {'hiougi': Hiougi, **keshin_men_shiki.make(Men, seg, g, kintsugi, W, H)}

if __name__ == '__main__':
    args = sys.argv[1:]
    view = None
    if '--view' in args:
        i = args.index('--view')
        view = args[i + 1]
        del args[i:i + 2]
    for n in args or MEN:
        MEN[n]().build(n, view)
