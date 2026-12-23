"""アイテムの絵(32x32)を描く土台。

術アイコンの描画部品(tools/icons/nkicon/core.py)を 32 画素の画布で読み込み、アイテム向けに
「輪郭は硬い画素・外周は暗い同系色の1画素・内側だけなめらか」の決まりを足す。

    s = Sprite()
    blade = K.poly(diag((12, -2), (30, 0), (12, 2)))
    s.fill(blade, R.STEEL, tone=s.bevel(blade))
    s.save('kunai')

座標は 32x32 の画素単位(左上が 0,0)。光は左上手前。
"""
import math
import os
import sys
import types

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures/item')
W = 32


def _core():
    """64 画素用の部品を 32 画素で使う。大きさは先頭の2つの定数だけで決まるので、そこを読み替えて別の部品として読み込む。"""
    p = os.path.join(ROOT, 'tools/icons/nkicon/core.py')
    src = open(p, encoding='utf-8').read()
    assert '\nW = 64\nS = 8\n' in src, 'nkicon/core.py の画布の定数が変わった'
    m = types.ModuleType('nkitem_core')
    m.__file__ = p
    sys.modules['nkitem_core'] = m
    exec(compile(src.replace('\nW = 64\nS = 8\n', '\nW = 32\nS = 16\n'), p, 'exec'), m.__dict__)
    return m


K = _core()
XX, YY, N, S = K.XX, K.YY, K.N, K.S
ramp = K.ramp


class R:
    """素材の色の段。暗→明。影は青紫、明部は黄へ寄せる。"""
    STEEL = ramp('#1b1d2e #2e3348 #465063 #66727f #8d9aa3 #b9c5c8 #e4ebe6 #ffffff')
    DARKSTEEL = ramp('#12131f #1e2132 #2e3344 #434a5a #5f6873 #858f96 #b6bfbf')
    TAMA = ramp('#1f2233 #363c52 #54606f #7c8a94 #a9b7ba #d3deda #f8fbf2')
    KIKOU = ramp('#101c38 #1c3560 #2c5a8c #4a8cb4 #82c0d0 #c2ecea #f8fffa')
    GOLD = ramp('#3a1c18 #67381a #986022 #c48f38 #e4be5c #f8e69c #fffbe0')
    COPPER = ramp('#2c1420 #562424 #8a4028 #bc6a38 #e29a5a #f8cc94')
    WOOD = ramp('#24131c #42241f #653d28 #8c5c36 #b3834c #d6ad72')
    DWOOD = ramp('#170f1a #2a1a20 #432a26 #5f4030 #80603f #a48658')
    BAMBOO = ramp('#2a2c1c #4c5224 #747a30 #a0a444 #c8c86a #ecea9e')
    WASHI = ramp('#6b5560 #96796c #bfa484 #dfcaa2 #f1e4c4 #fbf5e2 #fffdf4')
    STRAWP = ramp('#5a4438 #82653f #a88a50 #cbae6c #e4cd90 #f4e6b8')
    INK = ramp('#0c0a12 #17141e #24212c #363240 #504b5a')
    LACQ = ramp('#0a0810 #15121c #221e2a #38323f #5e5664 #a39a9c')
    SHU = ramp('#3a0d1c #651522 #94231f #c23a2c #df6442 #f59a70 #ffd2a8')
    AI = ramp('#0c1028 #16204a #22366c #355394 #5a7ebc #92b4dc #d2e6f4')
    LEATHER = ramp('#22121a #3e2221 #5e3827 #825232 #a87545 #cb9d66')
    HEMP = ramp('#3a2826 #5e4430 #87693f #b0915a #d3b87e #f0dca8')
    CLOTH = ramp('#141221 #211f30 #322f42 #484459 #666178 #8f8a9c')
    BANDAGE = ramp('#5c5058 #8a7c74 #b3a58e #d6cba9 #eee6ca #fdf9e8')
    RICE = ramp('#7c7488 #aaa3aa #d2ccc4 #ece8dc #faf8ee #ffffff')
    NORI = ramp('#0c1216 #15201d #213028 #324534 #4c6246')
    MOCHI_P = ramp('#8a4560 #bd6a80 #e298a0 #f4bfbc #fcdcd2 #fff2e8')
    LEAF = ramp('#12241e #1e3f26 #33622e #568a3a #86b150 #bcd67e')
    MATCHA = ramp('#1c3018 #36561e #5c8026 #8cac38 #b9d05c #e2ec9c')
    ANKO = ramp('#1c0c18 #341420 #521f28 #743236 #9c5148')
    BROWN = ramp('#2a1318 #502818 #82481e #b2702a #d79c46 #f2c878')
    MANJU = ramp('#3c1e1c #6a3820 #9a5c2e #c68a4c #e6b87a #f8dea8')
    KOHAKU = ramp('#44140e #7a2e0c #b45a10 #e08c20 #f8ba48 #ffe28c #fffbd6')
    STONE = ramp('#211e2c #37323e #544c52 #77706e #a09a90 #cac5b4')
    SAND = ramp('#15131c #232029 #35313a #4c4850 #6c686c #98948e')
    SILK = ramp('#77708c #a5a0b4 #ccc8d2 #e8e5e6 #f8f7f2 #ffffff')
    SAKE = ramp('#7a6a6c #a8988a #d2c4a8 #ece2c6 #fbf6e2 #ffffff')
    CELADON = ramp('#1c3236 #33544f #52796c #7ea38e #abc9ae #dbecd0')
    TEABOWL = ramp('#16111c #2a1e28 #45303a #64484a #8a6a5e #b89a80')
    BLUEW = ramp('#1a2550 #2c428a #4a68b8 #93abd8 #d6e0ec #fafcfa')
    GREEN = ramp('#10221c #1c3d2a #2f6038 #528748 #86b060 #c0d890')
    EMBER = ramp('#4a0c18 #8c1c18 #d0421a #f47c22 #ffb648 #ffe894')


# ---------------------------------------------------------------- 斜めの座標
class Axis:
    """左下(根元)から右上(先)への軸。u=根元からの長さ、v=横(正=右下、光の反対側)。"""

    def __init__(self, base=(4, 28), ang=45):
        self.b, a = base, math.radians(ang)
        self.d = (math.cos(a), -math.sin(a))
        self.n = (math.sin(a), math.cos(a))

    def p(self, u, v=0, *flag):
        return (self.b[0] + self.d[0] * u + self.n[0] * v, self.b[1] + self.d[1] * u + self.n[1] * v, *flag)

    def ps(self, *q):
        return [self.p(*k) for k in q]

    def poly(self, *q):
        return K.poly(self.ps(*q))

    def blob(self, *q):
        return K.blob(self.ps(*q))

    def rib(self, u0, u1, w, v0=0, v1=None):
        return K.Ribbon([self.p(u0, v0), self.p(u1, v0 if v1 is None else v1)], w, cap=False)

    @property
    def U(self):
        return (XX - self.b[0]) * self.d[0] + (YY - self.b[1]) * self.d[1]

    @property
    def V(self):
        return (XX - self.b[0]) * self.n[0] + (YY - self.b[1]) * self.n[1]


# ---------------------------------------------------------------- 陰影
def cyl(v, spec=.35, k=1.):
    """丸棒の明るさ。v=-1(光の側)..1(影の側)。"""
    t = np.interp(v, [-1, -.62, -.30, .05, .5, .82, 1], [.60, .86, 1.0, .70, .42, .24, .34])
    s = np.exp(-((v + .34) / .16) ** 2) * spec
    return np.clip(.06 + t * .74 * k + s, 0, .999)


def ball(c, r, ry=None, spec=.5):
    """球の明るさ。"""
    ry = ry or r
    x, y = (XX - c[0]) / r, (YY - c[1]) / ry
    d = np.clip(1 - x * x - y * y, 0, 1)
    z = np.sqrt(d)
    l = np.array([-.52, -.62, .58]) / np.linalg.norm([-.52, -.62, .58])
    t = np.clip(x * l[0] + y * l[1] + z * l[2], -1, 1)
    refl = np.clip(-(x * l[0] + y * l[1]) - .55, 0, 1) * .5 * (1 - z)
    s = np.exp(-(((x + .40) / .17) ** 2 + ((y + .44) / .15) ** 2)) * spec
    return np.clip(.16 + np.clip(t, 0, 1) * .74 + refl + s, 0, .999)


def stripes(coord, period, duty=.5, phase=0.):
    return (((coord / period + phase) % 1) < duty).astype(np.float32)


class Sprite(K.Layer):
    """アイテム1枚。fill() を重ねて save()。"""

    def fill(self, m, rmp, tone=.6, line=0, ink=None, thr=.5, grain=0, gseed=0, gang=45, alpha=1., clean=True, inside=False, soft=True):
        """外側は硬い画素で、すでに描いた物の上では半分だけの画素をなじませる。引数は nkicon と同じ。"""
        rmp = rmp if isinstance(rmp, np.ndarray) and rmp.ndim == 2 else ramp(rmp)
        if inside:
            m = m * (self.hi > .5)
        if line:
            ik = K.hexrgb(ink) if ink is not None else rmp[0] * np.array([.55, .5, .62], np.float32)
            lm = K.down(K.grow(m, line)) * (self.a > .5)       # 仕切り線は下の部品の上にだけ引く。外周は最後にまとめて付く
            self._over(ik, (lm >= .5).astype(np.float32) * .85)
        cov = K.down(m)
        t = np.broadcast_to(np.asarray(tone, np.float32), (N, N))
        if grain:
            t = t + (K.streak(gang, 12, 1.1, gseed) - .5) * 2 * grain
        w = np.maximum(cov, 1e-4)
        t32 = K.down(np.where(m > .5, t, 0)) / w
        n = len(rmp)
        idx = np.clip(np.floor(t32 * n).astype(int), 0, n - 1)
        if clean:
            idx = K._clean(idx, cov > .4)
        hard = (cov >= thr).astype(np.float32)
        al = hard
        if soft:
            on = self.a > .5
            al = np.where(on, np.where(cov >= thr * 1.45, 1, np.where(cov >= thr * .8, .55, 0)), hard)
        self._over(rmp[idx], al * alpha)
        self.hi = np.maximum(self.hi, m)
        return self

    def dots(self, pts, col, a=1.):
        """画素を直接置く。"""
        c = K.hexrgb(col)
        for x, y in pts:
            if 0 <= x < W and 0 <= y < W:
                self.rgb[y, x] = self.rgb[y, x] * (1 - a) + c * a
                self.a[y, x] = max(self.a[y, x], a)
        return self

    def bits(self, rows, at, col, a=1., only=True):
        """'#' の並びを画素で描く。only=True なら下地のある所だけ。"""
        c = K.hexrgb(col)
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                x, y = at[0] + i, at[1] + j
                if ch in ' .' or not (0 <= x < W and 0 <= y < W) or (only and self.a[y, x] < .5):
                    continue
                k = a * (1 if ch == '#' else .5)
                self.rgb[y, x] = self.rgb[y, x] * (1 - k) + c * k
                self.a[y, x] = max(self.a[y, x], k)
        return self

    def shade(self, m, k=.35, col='#1a1030'):
        """影をかぶせる（描いた所だけ）。"""
        return self.tint(m * (self.hi > .5), col, k)

    def light(self, m, k=.35, col='#fff4d0'):
        return self.tint(m * (self.hi > .5), col, k)

    def contact(self, m, dx=.8, dy=1.0, k=.45):
        """これから置く部品 m が下の部品へ落とす影。"""
        return self.shade(K.shift(m, dx, dy), k)

    def edge(self, k=1.):
        """外周を暗い同系色の1画素で囲む。光の側は少しだけ明るい。"""
        a = self.a > .5
        p = np.pad(a, 1)
        rgb = np.pad(self.rgb, ((1, 1), (1, 1), (0, 0)))
        acc, cnt = np.zeros((W, W, 3)), np.zeros((W, W))
        lit = np.zeros((W, W), bool)
        for dx, dy in ((1, 0), (0, 1), (-1, 0), (0, -1)):
            sl = (slice(1 + dy, 1 + dy + W), slice(1 + dx, 1 + dx + W))
            on = p[sl] & ~a
            acc += rgb[sl] * on[..., None]
            cnt += on
            if dx > 0 or dy > 0:
                lit |= on
        m = cnt > 0
        c = acc / np.maximum(cnt, 1)[..., None]
        lum = c @ np.array([.3, .59, .11])
        # 明るい素材ほど強く沈め、色味は残して青紫へ寄せる
        d = c * (.30 / (.55 + lum))[..., None] + np.array([.020, .010, .050])
        d = np.where(lit[..., None], d * 1.18, d * .88)
        self.rgb = np.where(m[..., None], np.clip(d, 0, 1), self.rgb)
        self.a = np.where(m, k, self.a)
        return self

    def image(self, glow=None):
        a = np.where(self.a > .02, self.a, 0)
        out = np.dstack([np.clip(self.rgb, 0, 1), np.clip(a, 0, 1)])
        return Image.fromarray((out * 255 + .5).astype(np.uint8), 'RGBA')

    def save(self, name):
        p = os.path.join(OUT, name + '.png')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        self.image().save(p, optimize=True)
        return p


# ---------------------------------------------------------------- 一覧
def sheet(items, path, cols=10, k=4):
    """[(名前, 画像)…] を 明るいスロット/暗いスロット × 等倍/拡大 で並べる。"""
    from PIL import ImageDraw
    cell = W * k + 18
    rows = (len(items) + cols - 1) // cols
    im = Image.new('RGB', (cols * cell, rows * (cell * 2 + 14)), (52, 50, 56))
    d = ImageDraw.Draw(im)
    for i, (n, a) in enumerate(items):
        x, y = (i % cols) * cell, (i // cols) * (cell * 2 + 14)
        for j, bg in enumerate(((139, 139, 139), (30, 27, 32))):
            yy = y + j * cell
            d.rectangle([x + 2, yy + 2, x + cell - 3, yy + cell - 3], fill=bg)
            big = a.resize((W * k, W * k), Image.NEAREST)
            im.paste(big, (x + 12, yy + 12), big)
            im.paste(a, (x + 3, yy + 3), a)
        d.text((x + 4, y + cell * 2), n[:22], fill=(220, 214, 200))
    im.save(path)
    return path
