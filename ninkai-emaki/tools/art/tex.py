"""継ぎ目の出ない画布。描く命令はすべて左右上下がつながる（はみ出した分は反対側に出る）。

    t = Tex(32, 32, 'sugi', seed=3)          # 階調の名前は art/color.py
    t.tone += 0.05 * t.noise(8, 4)           # tone 0..1 が明るさ。0.5=基調
    t.relief(h, 0.5)                         # 高さの絵を左上から照らす
    t.fill('kurogane', mask, 0.4)            # 範囲だけ別の素材に替える
    t.save('ninkai:block/kabe/shikkui_0')    # assets/ninkai/textures/block/kabe/shikkui_0.png

最後に色へ引く時、周りから浮いた 1 画素を均す（despeckle）。意図して置いた点は t.keep に印を付ける。
wrap=False にすると端で切れる（1枚絵用）。

変化（blockstate の乱数で混ぜる 2〜4 枚）は var=0,1,2… で作る。縁の近くは全変化で同じ絵、内側だけが変わるので、
どの順に並べても継ぎ目が出ない。乱数で置く物は t.inner() で内側に置く。
"""
import json
import os

import numpy as np
from PIL import Image

from .color import ramp, rgb
from .pack import ROOT

TEXDIR = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures')


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


class Tex:
    def __init__(self, w=32, h=None, base='sugi', seed=0, tone=.5, steps=9, wrap=True, var=0):
        self.w, self.h, self.seed, self.steps, self.wrap, self.var = w, h or w, seed, steps, wrap, var
        self.rng = np.random.default_rng(seed * 7919 + 13 + var * 977)
        self.Y, self.X = np.mgrid[0:self.h, 0:self.w].astype(float)
        ex, ey = (np.minimum(a + .5, n - a - .5) for a, n in ((self.X, self.w), (self.Y, self.h)))
        self.win = smooth(1.5, 9, np.minimum(ex, ey))      # 縁で0、内側で1
        self.tone = np.full((self.h, self.w), float(tone))
        self.ramps, self.rid = [ramp(base, steps)], np.zeros((self.h, self.w), int)
        self.a = np.ones((self.h, self.w))
        self.keep = np.zeros((self.h, self.w), bool)
        self.raw, self.rawm = np.zeros((self.h, self.w, 3)), np.zeros((self.h, self.w), bool)

    # ---- 雑音（周期つき）
    def noise(self, px, py=None, seed=0, oct=1, dx=None, dy=None):
        """-1..1。px,py = 模様の大きさ(px)。画布の幅を割り切るよう丸めるので必ずつながる。dx,dy で座標を歪ませる"""
        if self.var and seed >= 0:
            v, self.var = self.var, 0
            a, b = self.noise(px, py, seed, oct, dx, dy), self.noise(px, py, seed + 1000 * v, oct, dx, dy)
            self.var = v
            return a * (1 - self.win) + b * self.win
        py = py or px
        o, amp, tot = np.zeros((self.h, self.w)), 1., 0.
        for k in range(oct):
            nx, ny = max(1, round(self.w / px * 2 ** k)), max(1, round(self.h / py * 2 ** k))
            g = np.random.default_rng((self.seed * 101 + seed * 31 + k * 7 + 5) & 0xFFFFFFFF).uniform(-1, 1, (ny, nx))
            x = (self.X + .5 + (0 if dx is None else dx)) / self.w * nx
            y = (self.Y + .5 + (0 if dy is None else dy)) / self.h * ny
            i, j = np.floor(x).astype(int), np.floor(y).astype(int)
            u, v = x - i, y - j
            u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
            q = lambda b, a: g[b % ny, a % nx]
            o += amp * ((q(j, i) * (1 - u) + q(j, i + 1) * u) * (1 - v) + (q(j + 1, i) * (1 - u) + q(j + 1, i + 1) * u) * v)
            tot += amp
            amp *= .5
        return o / tot * 1.5

    def inner(self, m=6):
        """縁から m px 以上離れた点"""
        return self.rng.uniform(m, self.w - m), self.rng.uniform(m, self.h - m)

    # ---- 距離
    def dx(self, cx):
        """x 方向の符号つき距離（つながる画布では近い側）"""
        d = self.X + .5 - cx
        return (d + self.w / 2) % self.w - self.w / 2 if self.wrap else d

    def dy(self, cy):
        d = self.Y + .5 - cy
        return (d + self.h / 2) % self.h - self.h / 2 if self.wrap else d

    def rect(self, x0, y0, x1, y1):
        """画素範囲 [x0,x1) x [y0,y1)。つながる画布では反対側へ回り込む"""
        if not self.wrap:
            return (self.X >= x0) & (self.X < x1) & (self.Y >= y0) & (self.Y < y1)
        return ((self.X - x0) % self.w < x1 - x0) & ((self.Y - y0) % self.h < y1 - y0)

    def disc(self, cx, cy, r, ry=None):
        return (self.dx(cx) / r) ** 2 + (self.dy(cy) / (ry or r)) ** 2 <= 1

    def seg(self, x0, y0, x1, y1):
        """線分までの距離"""
        px, py = self.dx(x0), self.dy(y0)
        vx, vy = x1 - x0, y1 - y0
        t = np.clip((px * vx + py * vy) / max(vx * vx + vy * vy, 1e-9), 0, 1)
        return np.hypot(px - vx * t, py - vy * t)

    # ---- 塗り
    def fill(self, base, mask, tone=None):
        self.ramps.append(ramp(base, self.steps))
        self.rid[mask] = len(self.ramps) - 1
        self.rawm[mask] = False
        if tone is not None:
            self.tone[mask] = tone[mask] if isinstance(tone, np.ndarray) else tone
        return self

    def put(self, color, mask):
        self.raw[mask] = rgb(color)
        self.rawm[mask] = True
        return self

    def add(self, mask, v):
        self.tone[mask] += v[mask] if isinstance(v, np.ndarray) else v
        return self

    def shift(self, a, dx, dy):
        if self.wrap:
            return np.roll(a, (dy, dx), (0, 1))
        p = np.pad(a, ((abs(dy),) * 2, (abs(dx),) * 2), 'edge')
        return np.roll(p, (dy, dx), (0, 1))[abs(dy):abs(dy) + self.h, abs(dx):abs(dx) + self.w]

    def relief(self, h, k=1., mask=None):
        """高さ h(px) を左上手前から照らす"""
        g = (h - self.shift(h, 1, 0)) + (h - self.shift(h, 0, 1)) * 1.2
        self.tone += np.where(mask, k * g, 0) if mask is not None else k * g
        return self

    def edges(self, mask, light=.12, dark=-.16):
        """範囲の左上の縁に明線、右下の縁に暗線"""
        up, lf = mask & ~self.shift(mask, 0, 1), mask & ~self.shift(mask, 1, 0)
        dn, rt = mask & ~self.shift(mask, 0, -1), mask & ~self.shift(mask, -1, 0)
        self.tone[up | lf] += light
        self.tone[(dn | rt) & ~(up | lf)] += dark
        return self

    def drop(self, mask, n=1, v=-.18, dirs=((0, 1), (1, 0))):
        """範囲の落とす影（右下へ n px）"""
        m = np.zeros_like(mask)
        for i in range(1, n + 1):
            for dx, dy in dirs:
                m |= self.shift(mask, dx * i, dy * i)
        self.tone[m & ~mask] += v
        return self

    # ---- 仕上げ
    def rgba(self, clean=True):
        idx = np.stack([np.clip(np.floor(self.tone * self.steps + .5), 0, self.steps)]).astype(int)[0]
        if clean:
            for _ in range(2):
                nb = np.stack([self.shift(idx, *d) for d in ((1, 0), (-1, 0), (0, 1), (0, -1))])
                nr = np.stack([self.shift(self.rid, *d) for d in ((1, 0), (-1, 0), (0, 1), (0, -1))])
                lone = ((nb != idx) | (nr != self.rid)).all(0) & ~self.keep
                same = nr == self.rid
                med = np.where(same.any(0), np.round(np.where(same, nb, 0).sum(0) / np.maximum(same.sum(0), 1)), idx).astype(int)
                idx = np.where(lone, med, idx)
        c = np.stack([r.table for r in self.ramps])[self.rid, idx]
        c[self.rawm] = self.raw[self.rawm]
        return (np.dstack([np.clip(c, 0, 1), np.clip(self.a, 0, 1)]) * 255 + .5).astype(np.uint8)

    def image(self):
        return Image.fromarray(self.rgba())

    def save(self, rid):
        return save(self.image(), rid)


def save(im, rid, mcmeta=None):
    p = os.path.join(TEXDIR, rid.split(':')[-1] + '.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p, optimize=True)
    if mcmeta:
        with open(p + '.mcmeta', 'w', encoding='utf-8') as f:
            f.write(json.dumps({'animation': mcmeta}, separators=(',', ':')) + '\n')
    return p


def film(ims, rid, time=4, blend=True):
    """動く絵。コマを縦に積んで mcmeta を添える（コマは正方形でなくてよい）"""
    ims = [i.image() if isinstance(i, Tex) else i for i in ims]
    w, h = ims[0].size
    o = Image.new('RGBA', (w, h * len(ims)))
    for i, im in enumerate(ims):
        o.paste(im, (0, h * i))
    return save(o, rid, {'frametime': time, **({'interpolate': True} if blend else {}), 'width': w, 'height': h})


def tiled(ims, n=6, k=3, seed=1):
    """n×n に敷いた見本（複数渡すと乱数で混ぜる）"""
    ims = [i.image() if isinstance(i, Tex) else i for i in (ims if isinstance(ims, (list, tuple)) else [ims])]
    w, h = ims[0].size
    out = Image.new('RGBA', (w * n, h * n))
    r = np.random.default_rng(seed)
    for y in range(n):
        for x in range(n):
            out.paste(ims[r.integers(len(ims))], (x * w, y * h))
    return out.resize((w * n * k, h * n * k), 0)
