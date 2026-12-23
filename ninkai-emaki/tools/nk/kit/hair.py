"""髪型。色は階調名か 0xRRGGBB。tint='hair' を渡すと灰で描いて実行時に着色する。"""
import math

import numpy as np

from ..model import V
from ..paint import *


class HairMixin:
    def _hm(self, seed=0, ring=30.4, tip=None, tipc=None, tone=.44):
        return hair(self.hair_r, tone, ring=ring, seed=seed, tip=tip, tipc=tipc)

    def lock(self, bone, path, r=1.0, squash=.55, segs=4, seed=0, up=(0, 0, 1), tip=.03, tone=.44, tipc=None, n=None, mid=.8):
        """毛束1本。path=根元→先の点列。"""
        return self.m[bone].tube(path, [r * .85, r, r * mid, r * .42, tip], hair(self.hair_r, tone, ring=0, seed=seed, tip=.22 if tipc else None, tipc=tipc), segs=segs,
                                 n=n or 4, squash=squash, smooth=False, up=up, tint=self.hair_t, name='lock', cap=True)

    def cap(self, front=29.7, side=26.4, back=24.6, infl=.38, top=True, sideburn=True):
        """頭皮に沿う髪の地。front/side/back は下端の高さ。"""
        b, h, i = self.m['head'], self._hm(1), infl
        T = self.hair_t
        b.box((-4 - i, max(front, 29.0), -4 - i), (4 + i, 32 + i, 4 + i), {'u': hair(self.hair_r, .5, seed=2), 'd': None, '*': h}, tint=T, name='cap')
        y = max(front, 29.0)
        b.box((-4 - i, back, 1.0), (4 + i, y, 4 + i), {'u': None, '*': h}, tint=T, name='capback')
        if sideburn:
            for s in (1, -1):
                b.box((s * 3.6, side, -2.0), (s * (4 + i), y, 1.0), {'u': None, 's': None, '*': h}, tint=T, name='capside')
        return self

    def crown(self, h=1.25, part=None, locks=True, seed=200):
        """頭頂のふくらみ。平らな箱の上面を隠す。part=分け目の x"""
        i, T = .38, self.hair_t
        b = self.m['head']
        b.taper((-4 - i + .02, 32 + i - .02, -4 - i + .02), (4 + i - .02, 32 + i + h * .55, 4 + i - .02), {'d': None, 'u': hair(self.hair_r, .5, seed=seed + 1), '*': hair(self.hair_r, .46, seed=seed)}, top=(.84, .84), tint=T, name='crown')
        b.taper((-3.7, 32 + i + h * .55 - .02, -3.7), (3.7, 32 + i + h, 3.7), {'d': None, 'u': hair(self.hair_r, .54, seed=seed + 2), '*': hair(self.hair_r, .5, seed=seed + 3)}, top=(.66, .66), tint=T, name='crown')
        if locks:
            y = 32 + i + h
            for q, (x, z, dx, dz) in enumerate([(-1.0, -1.2, -2.6, -3.0), (1.2, -1.2, 2.5, -3.0), (.1, -1.4, .5, -3.4), (2.0, .4, 2.7, .6), (-2.0, .4, -2.7, .6), (.8, 1.6, 1.6, 2.7), (-.8, 1.6, -1.7, 2.8)]):
                self.lock('head', [(x, y - .25, z), (x + dx * .55, y - .05, z + dz * .55), (x + dx, y - 1.35, z + dz)], 1.05, .38, seed=seed + 5 + q, n=2)
        return self

    def bangs(self, spec, r=.95, y=31.4, z=-4.05, drop=3.0, seed=10):
        """前髪。spec=[(根元x, 先x, 長さ倍率)…]"""
        mode = getattr(self, 'bang_mode', 'full')
        for i, (x0, x1, k) in enumerate(spec):
            if mode == 'none' or mode == 'side' and abs(x0) < 1.95:
                continue
            if mode == 'side':
                x0, x1, k = x0 * 1.08, max(3.1, abs(x1) * 1.08) * (1 if x1 > 0 else -1), k * (1.25 if abs(x0) > 3 else .8)
            L = drop * k
            self.lock('head', [(x0, y, z + .2), (x0 * .9 + x1 * .1, y - L * .30, z - .75), (x0 * .4 + x1 * .6, y - L * .72, z - .72), (x1, y - L, z - .28)], r * (.8 + .2 * k), .42, seed=seed + i, n=3)
        return self

    def hair(self, style='spiky', color='sumi', tint=None, bangs='full'):
        """bangs='side' は額当てを見せるため中央の前髪を上げる / 'none' は前髪なし"""
        self.bang_mode = bangs
        self.hair_r, self.hair_t = ('grey' if tint else color), tint
        if tint and isinstance(color, int):
            self.m.tints[tint] = color
        getattr(self, 'hair_' + style)()
        return self

    def _hbone(self, name, pivot, parent='head', dyn='hair'):
        return self.m.bone(name, parent, pivot, (0, 0, 0), dyn).name

    # ---- 16種 -----------------------------------------------------------
    def hair_bald(self):
        """剃髪。青みの残る剃り跡だけ描く。"""
        b = self.m['head']
        b.box((-4.04, 29.2, -4.04), (4.04, 32.04, 4.04), {'d': None, 'n': None, '*': skin(self.skin_r) + tone(-.05)}, name='scalp')

    def hair_crop(self):
        """短髪"""
        self.cap(front=29.9, side=27.4, back=25.6, infl=.32)
        self.crown(1.0, locks=False)
        for i, x in enumerate((-3.2, -1.7, -.2, 1.3, 2.8)):
            self.lock('head', [(x, 31.6, -3.6), (x + .3, 32.6, -4.5), (x + .7, 31.2 - .3 * (i % 2), -5.0)], .8, .6, seed=20 + i, n=3)
        for i in range(8):
            a = i * 2.4
            x, z = 2.6 * math.cos(a), .4 + 2.6 * math.sin(a)
            self.lock('head', [(x, 32.6, z), (x * 1.1, 33.8, z - .2), (x * 1.3, 34.0, z - 1.0)], .85, .7, seed=30 + i, n=2)

    def hair_spiky(self, wild=1.0, n=1):
        """逆立つ束髪（主役級の忍）"""
        self.cap()
        self.bangs([(3.3, 4.2, 1.15), (2.0, 2.3, 1.0), (.7, .1, .82), (-.8, -1.9, 1.05), (-2.3, -3.2, .9), (-3.5, -4.5, 1.2)])
        t = self._hbone('hair_top', (0, 31.5, 0.5))
        bk = self._hbone('hair_back', (0, 29, 3.6))
        k = wild
        spikes = [  # 根元, 先, 太さ, 骨
            ((0, 31.6, -2.4), (.4, 35.4 * 1, -3.6), 1.45, t), ((2.2, 31.6, -2.0), (3.9, 35.0, -2.6), 1.35, t), ((-2.2, 31.6, -2.0), (-3.5, 35.2, -2.9), 1.4, t),
            ((0.4, 31.8, 0.4), (-.4, 36.0, 1.0), 1.6, t), ((2.9, 31.4, 0.8), (6.0, 34.2, 1.2), 1.45, t), ((-2.9, 31.4, 0.8), (-6.1, 34.6, 1.0), 1.5, t),
            ((1.4, 31.4, 2.6), (2.7, 35.0, 5.0), 1.5, t), ((-1.5, 31.4, 2.6), (-2.6, 34.6, 5.3), 1.5, t),
            ((0, 30.2, 3.6), (.3, 31.8, 7.6), 1.6, bk), ((2.7, 29.6, 3.4), (4.9, 30.6, 6.8), 1.45, bk), ((-2.7, 29.6, 3.4), (-5.0, 30.2, 6.9), 1.45, bk),
            ((1.5, 27.6, 3.8), (2.4, 26.9, 7.0), 1.4, bk), ((-1.5, 27.6, 3.8), (-2.2, 26.6, 7.1), 1.4, bk), ((0, 25.8, 3.8), (0, 23.4, 5.9), 1.35, bk),
            ((3.9, 29.2, 1.4), (6.1, 28.3, 3.4), 1.15, bk), ((-3.9, 29.2, 1.4), (-6.1, 28.0, 3.4), 1.15, bk), ((3.4, 26.4, 3.0), (4.6, 24.0, 4.6), 1.1, bk), ((-3.4, 26.4, 3.0), (-4.6, 24.2, 4.6), 1.1, bk)]
        for i, (a, b, r, bn) in enumerate(spikes):
            a, b = V(a), V(b)
            b = a + (b - a) * k
            mid = (a + b) / 2 + V(0, .5, 0) + V((a[0]) * .12, 0, .25 if a[2] > 2 else -.1)
            self.lock(bn, [a, mid, b], r, .8, seed=40 + i, n=3, up=(1, 0, .2))
        for i, x in enumerate((-3.4, -1.9, -.5, 1.0, 2.5, 3.6)):      # 生え際を隠す立ち毛
            self.lock('head', [(x, 30.7, -4.0), (x * 1.08 + .1, 32.6, -4.95), (x * 1.22 + .25, 33.6 + .5 * (i % 2), -5.5)], 1.02, .62, seed=100 + i, n=3)
        for s in (1, -1):
            self.lock('head', [(s * 4.0, 29.8, -3.2), (s * 4.75, 28.2, -3.7), (s * 4.5, 26.0, -3.9)], .8, .5, seed=70 + s, n=3)

    def hair_wild(self):
        """長く荒れた髪（抜け忍・野盗）"""
        self.hair_spiky(1.25)
        L = self._hbone('hair_low', (0, 26, 3.8), 'hair_back', 'hair_long')
        for i, (x, z, l, dx) in enumerate([(-3.4, 3.0, 6.6, -1.2), (-1.7, 3.9, 8.4, -.5), (.2, 4.1, 9.0, .2), (2.0, 3.8, 7.8, .7), (3.6, 2.9, 6.2, 1.4)]):
            self.lock(L, [(x, 27.0, z), (x + dx * .4, 27 - l * .4, z + 1.2), (x + dx, 27 - l, z + 1.6)], 1.25, .6, seed=90 + i, n=4)

    def hair_swept(self):
        """片側へ流した髪。片目に掛かる。"""
        self.cap()
        self.crown()
        for i, (x0, x1, l) in enumerate([(3.4, 4.3, 3.4), (2.6, 2.6, 2.2), (1.4, -.4, 3.4), (.4, -2.6, 5.2), (-1.0, -4.0, 6.0), (-2.6, -4.7, 5.0)]):
            self.lock('head', [(x0, 32.1, -3.6), (x0 * .6 + x1 * .4, 31.6, -4.95), (x1 * .9, 31.8 - l * .7, -4.95), (x1, 31.8 - l, -4.4)], 1.05, .42, seed=20 + i, n=4)
        for i, (x, z, l) in enumerate([(-3.4, 1.0, 5.4), (-3.0, 3.4, 6.4), (-1.0, 4.1, 6.8), (1.0, 4.1, 6.6), (3.0, 3.4, 6.2), (3.5, 1.0, 5.0)]):
            self.lock('head', [(x, 31.4, z), (x * 1.2, 29, z * 1.15), (x * 1.15, 31 - l, z * 1.12)], 1.3, .5, seed=40 + i, n=3)

    def _tail(self, base, n, seg, r0, dirv=(0, -1, .35), name='ponytail', seed=60, tone=.44, end=.35, band=None):
        """揺れる束ね髪"""
        p, d = V(base), V(dirv) / np.linalg.norm(dirv)
        pts = [p]
        for i in range(n):
            q = d + V(0, -.42 * i / max(n - 1, 1), 0)
            pts.append(pts[-1] + q / np.linalg.norm(q) * seg)
        bones = self.m.chain(name, 'head', pts, 'hair_long')
        for i, b in enumerate(bones):
            t0, t1 = i / n, (i + 1) / n
            prof = lambda t: r0 * (.62 + 1.35 * t * (1 - t) * 1.4) * (1 if t < .75 else 1 - (t - .75) * (1 - end) * 4 * .9)
            a, c = pts[i], pts[i + 1]
            b.tube([a - (c - a) * .10, (a + c) / 2, c], [prof(t0), prof((t0 + t1) / 2), prof(t1)], hair(self.hair_r, tone, seed=seed + i, ring=0 if i == 0 else None), segs=6, n=2, squash=.72,
                   smooth=False, tint=self.hair_t, up=(1, 0, 0), name=name)
            if i == n - 1:
                e = c + (c - a) * .55
                b.tube([c - (c - a) * .05, e], [prof(t1), .05], hair(self.hair_r, tone, seed=seed + 9), segs=6, n=1, squash=.72, smooth=False, tint=self.hair_t, up=(1, 0, 0), name=name)
        if band:
            self.m[bones[0].name].cbox(p + d * .35, (1.7, 1.2, 1.7), band, name='hairband', rot=(-60 if d[2] > .5 else -20, 0, 0))
        return bones

    def hair_ponytail(self, band='shu'):
        """高い位置の一つ結い"""
        self.cap(back=25.6)
        self.crown()
        self.bangs([(3.4, 4.4, 1.5), (2.2, 2.6, 1.05), (.9, .9, .85), (-.7, -1.4, .95), (-2.2, -3.0, 1.1), (-3.4, -4.5, 1.5)])
        self._tail((0, 32.6, 3.4), 5, 2.5, 1.5, (0, .25, 1), band=rope(band, along='x'))
        for i, x in enumerate((-2.4, 0, 2.4)):
            self.lock('head', [(x, 30.6, 3.9), (x * .5, 31.9, 4.6), (0, 32.9, 4.4)], .9, .5, seed=80 + i, n=2)

    def hair_lowtail(self, band='washi'):
        """低い一つ結い"""
        self.cap(back=24.8)
        self.crown()
        self.bangs([(3.3, 4.4, 1.7), (1.9, 3.0, 1.4), (-.2, 1.3, .9), (-.9, -2.2, 1.1), (-2.4, -3.4, 1.4), (-3.5, -4.5, 1.8)])
        self._tail((0, 25.6, 4.3), 5, 2.2, 1.15, (0, -1, .25), band=rope(band, along='x'))

    def hair_topknot(self):
        """髷"""
        self.cap(front=30.4, side=27.6, back=25.4, infl=.30)
        self.crown(.8, locks=False)
        b = self._hbone('hair_top', (0, 32.2, 1.6))
        self.m[b].tube([(0, 31.8, 3.4), (0, 33.6, 3.2), (0, 34.1, 1.8), (0, 33.6, -.2)], [.75, .85, .95, .8], hair(self.hair_r, .46, seed=61), segs=6, n=4, squash=.8, smooth=False, tint=self.hair_t, up=(1, 0, 0))
        self.m[b].cbox((0, 33.2, 3.4), (1.9, .7, 1.9), rope('shiro', along='x'), name='motoyui')
        for s in (1, -1):
            self.lock('head', [(s * 3.9, 30.4, -3.2), (s * 4.5, 28.8, -3.2), (s * 4.3, 27.2, -2.8)], .7, .4, seed=66 + s, n=2)

    def hair_long(self):
        """背に流れる長髪"""
        self.cap(back=24.4)
        self.crown()
        self.bangs([(3.4, 3.4, 1.2), (2.2, 2.2, 1.1), (1.1, 1.1, 1.0), (0, 0, .95), (-1.1, -1.1, 1.0), (-2.2, -2.2, 1.1), (-3.4, -3.4, 1.2)], r=.85, drop=2.9)
        for s in (1, -1):
            b = self._hbone(f'hair_side_{"a" if s > 0 else "b"}', (s * 4.2, 29.5, -2.8))
            self.lock(b, [(s * 4.0, 30, -3.0), (s * 4.75, 27.5, -3.4), (s * 4.7, 24, -3.2), (s * 4.4, 21.2, -2.9)], .95, .45, seed=80 + s, n=4)
        pts = [(0, 28, 4.1), (0, 23.6, 4.5), (0, 19.0, 4.7), (0, 14.6, 4.7)]
        bs = self.m.chain('hair_back', 'head', pts, 'hair_long')
        for i, b in enumerate(bs):
            y0, y1 = pts[i][1], pts[i + 1][1]
            w = [4.4, 4.3, 3.7][i]
            nx = 5
            for q in range(nx):
                x = (q / (nx - 1) * 2 - 1) * (w - .9)
                b.tube([(x, y0 + .9, pts[i][2] - .15 - abs(x) * .16), (x * .985, (y0 + y1) / 2, pts[i][2] + .15 - abs(x) * .16), (x * .96, y1 - (.0 if i < 2 else -.0), pts[i + 1][2] - abs(x) * .16)],
                       [1.15, 1.15, 1.1] if i < 2 else [1.1, .95, .12], hair(self.hair_r, .43, seed=90 + q + i * 7, ring=26 if i == 0 else None), segs=4, n=2, squash=.62, smooth=False, tint=self.hair_t, up=(0, 0, 1), name='longhair')

    def hair_braids(self, band='shu'):
        """二本の三つ編み"""
        self.cap(back=25.0)
        self.crown()
        self.bangs([(3.2, 3.8, 1.2), (1.8, 2.4, 1.0), (.5, .8, .9), (-.5, -.8, .9), (-1.8, -2.4, 1.0), (-3.2, -3.8, 1.2)], r=.9)
        for s in (1, -1):
            nm = 'braid_a' if s > 0 else 'braid_b'
            pts = [V(s * 3.7, 26.6 - i * 2.0, 2.6 + (.6 if i else 0) - i * .15) for i in range(6)]
            for i in range(5):
                b = self.m.bone(f'{nm}{i + 1}', 'head' if i == 0 else f'{nm}{i}', pts[i], (0, 0, 0), 'hair_long')
                for j in range(2):
                    y = pts[i][1] - j * 1.0
                    b.taper((pts[i][0] - .85 + .12 * i * .5, y - 1.15, pts[i][2] - .75), (pts[i][0] + .85 - .12 * i * .5, y + .1, pts[i][2] + .75), hair(self.hair_r, .46 if (i + j) % 2 else .38, seed=i * 2 + j, ring=y - .4),
                            top=(.62, .62), rot=(0, 0, 16 if (i + j) % 2 else -16), tint=self.hair_t, name='braid')
            b.cbox(pts[5] + V(0, .1, 0), (1.1, .6, 1.1), rope(band, along='x'), name='band')
            self.lock(b.name, [pts[5], pts[5] + V(0, -1.6, .1)], .65, .9, seed=5, n=2)

    def hair_braid(self):
        """一本の太い三つ編み"""
        self.cap(back=24.6)
        self.crown()
        self.bangs([(3.3, 4.3, 1.5), (1.6, 3.2, 1.2), (0, 1.6, .9), (-1.6, -1.0, 1.0), (-3.3, -4.2, 1.5)], r=1.05)
        for i in range(6):
            p = V(0, 26.0 - i * 2.3, 4.5 + min(i, 1) * .5)
            b = self.m.bone(f'braid_{i + 1}', 'head' if i == 0 else f'braid_{i}', p, (0, 0, 0), 'hair_long')
            for j in range(2):
                for s in (1, -1):
                    b.taper((s * .1 - .95 + s * .45, p[1] - j * 1.15 - 1.4, p[2] - .8), (s * .1 + .95 + s * .45, p[1] - j * 1.15 + .15, p[2] + .8), hair(self.hair_r, .45, seed=i + j + s, ring=p[1] - j * 1.15 - .3),
                            top=(.55, .6), rot=(0, 0, s * 26), tint=self.hair_t, name='braid')
        self.lock('braid_6', [(0, 12.6, 5), (0, 10.4, 5.2)], .85, .9, seed=5, n=2)
        b.cbox((0, 12.7, 5), (1.5, .8, 1.5), rope('shu', along='x'), name='band')

    def hair_bob(self):
        """おかっぱ"""
        i = .5
        h = self._hm(1)
        b = self.m['head']
        T = self.hair_t
        b.box((-4 - i, 28.6, -4 - i), (4 + i, 32 + i, 4 + i), {'u': hair(self.hair_r, .5, seed=2), 'd': None, '*': h}, tint=T, name='cap')
        for s in (1, -1):
            b.box((s * 3.7, 24.6, -3.4), (s * (4 + i), 28.6, 1.0), {'u': None, 's': None, '*': h}, tint=T, name='bobside')
        b.box((-4 - i, 24.2, 1.0), (4 + i, 28.6, 4 + i), {'u': None, '*': h}, tint=T, name='bobback')
        self.crown(1.1, locks=False)
        for q in range(9):
            x = -3.9 + q * .975
            b.taper((x - .5, 27.9 - .15 * (q % 2), -4.75), (x + .5, 31.6, -4.35), hair(self.hair_r, .45, seed=q, ring=30), bottom=(.8, .5), tint=T, name='bang')

    def hair_bun(self):
        """お団子（簪つき）"""
        self.cap(back=25.4)
        self.crown()
        self.bangs([(3.4, 4.5, 1.8), (2.4, 3.6, 1.3), (.8, 2.2, .9), (-.8, -1.6, .9), (-2.4, -3.6, 1.3), (-3.4, -4.5, 1.8)], r=.85)
        b = self._hbone('hair_top', (0, 32.2, 2.2))
        self.m[b].lathe([(0.3, 36.7), (1.5, 36.2), (2.1, 35.0), (1.8, 33.7), (1.0, 33.0)], hair(self.hair_r, .47, ring=0, seed=3), center=(0, 0, 2.4), segs=8, smooth=False, tint=self.hair_t)
        self.m[b].box((-3.3, 34.7, 2.2), (3.3, 35.1, 2.6), gold(), rot=(0, 0, 14), name='kanzashi')
        self.m[b].cbox((-3.4, 34.3, 2.4), (1.0, 1.0, .9), lacquer('shu'), rot=(0, 0, 14 + 45), name='kanzashi_tama')
        t = self.m.bone('kanzashi_1', b, (-3.5, 33.8, 2.4), dyn='tassel')
        t.box((-3.7, 31.7, 2.2), (-3.3, 33.9, 2.6), rope('shu', pitch=.8), name='tassel')

    def hair_twintail(self, band='shu'):
        """二つ結い"""
        self.cap(back=25.4)
        self.crown()
        self.bangs([(3.3, 4.2, 1.4), (2.0, 2.6, 1.0), (.7, .6, .85), (-.7, -.6, .85), (-2.0, -2.6, 1.0), (-3.3, -4.2, 1.4)])
        for s in (1, -1):
            self._tail((s * 4.2, 30.2, 2.0), 4, 2.5, 1.2, (s * .75, -.3, .25), name='twin_a' if s > 0 else 'twin_b', band=rope(band, along='x'), seed=60 + s)

    def hair_mohawk(self):
        """刈り上げて中央だけ立てた髪"""
        b = self.m['head']
        b.box((-4.1, 28.6, -4.1), (4.1, 32.1, 4.1), {'d': None, 'n': None, '*': hair(self.hair_r, .34, seed=2)}, tint=self.hair_t, name='shaved')
        t = self._hbone('hair_top', (0, 32, 0))
        for i, (z, l, dz) in enumerate([(-3.6, 3.2, -1.5), (-2.0, 4.0, -.8), (-.3, 4.4, .2), (1.4, 4.2, 1.2), (3.0, 3.8, 2.4), (4.1, 3.0, 3.2)]):
            self.lock(t, [(0, 31.4 - max(0, z - 2) * .8, z), (0, 31.8 + l * .5 - max(0, z - 2) * .9, z + dz * .3), (0, 31.6 + l - max(0, z - 2) * 1.6, z + dz)], 1.55, .72, seed=20 + i, n=3)

    def hair_elder(self):
        """白髪の後ろ撫で付け（頭頂は薄い）と長い後ろ髪"""
        i = .34
        b, h, T = self.m['head'], self._hm(1, ring=None, tone=.52), self.hair_t
        for s in (1, -1):
            b.box((s * 3.5, 26.2, -2.4), (s * (4 + i), 30.6, 1.0), {'s': None, '*': h}, tint=T, name='side')
        b.box((-4 - i, 24.4, 1.0), (4 + i, 31.0, 4 + i), h, tint=T, name='back')
        for q, x in enumerate((-3.2, -1.1, 1.1, 3.2)):
            self.lock('head', [(x, 30.8, 3.8), (x, 27, 5.0), (x * .9, 22.6, 5.0)], 1.25, .5, seed=q, n=3, tone=.52)
        for s in (1, -1):
            self.lock('head', [(s * 3.8, 30.6, -2.0), (s * 5.0, 29.8, .2), (s * 5.2, 28.2, 2.6)], 1.0, .5, seed=9 + s, n=3, tone=.52)

    def hair_afro(self):
        """大きな縮れ髪"""
        t = self._hbone('hair_top', (0, 30, 0))
        rng = np.random.default_rng(4)
        self.cap(front=29.6, side=27, back=25)
        for i in range(26):
            a = rng.uniform(0, 2 * math.pi)
            y = rng.uniform(-.25, 1)
            r = math.sqrt(max(0, 1 - y * y))
            p = V(math.cos(a) * r * 4.8, 31 + y * 3.4, .7 + math.sin(a) * r * 4.6)
            if p[2] < -3.6 and p[1] < 31:
                continue
            s = rng.uniform(2.4, 3.3)
            self.m[t].cbox(p, (s, s, s), hair(self.hair_r, .46, seed=i, flow=.8), rot=tuple(rng.uniform(-35, 35, 3)), tint=self.hair_t, name='curl')

    def beard(self, style='long', color=None):
        """髭: long=長い顎鬚 / goatee / full / mustache"""
        col = color or self.hair_r
        h = lambda s, r=None: hair(col, .5, seed=s, ring=r)
        b = self.m['head']
        if style in ('long', 'mustache', 'full'):
            for s in (1, -1):
                b.tube([(s * .15, 26.0, -4.15), (s * 1.6, 25.7, -4.55), (s * 2.7, 24.6 if style != 'long' else 23.6, -4.5)], [.42, .5, .06], h(3), segs=4, n=3, smooth=False, tint=self.hair_t, name='mustache')
        if style == 'full':
            b.taper((-3.6, 23.2, -4.7), (3.6, 25.4, -3.0), h(5), bottom=(.6, .7), tint=self.hair_t, name='beard')
            for s in (1, -1):
                b.box((s * 3.4, 24.6, -4.3), (s * 4.2, 27.6, -1.6), h(6), tint=self.hair_t, name='whisker')
        if style in ('long', 'goatee'):
            t = self.m.bone('beard_1', 'head', (0, 24.4, -4.0), dyn='hair_long')
            L = 5.4 if style == 'long' else 2.0
            for i, (x, l) in enumerate([(-.9, .8), (0, 1), (.9, .82)]):
                t.tube([(x, 24.9, -4.0), (x * 1.0, 24.6 - L * l * .5, -4.7), (x * .5, 24.6 - L * l, -4.4)], [.75, .72, .05], h(i), segs=4, n=3, smooth=False, tint=self.hair_t, name='beard')
        return self
