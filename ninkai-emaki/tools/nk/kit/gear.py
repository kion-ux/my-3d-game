"""頭の装備・防具・忍具。"""
import math

import numpy as np

from ..model import V
from ..paint import *

# 隠れ里と勢力の印（すべて自作の意匠。'#' を彫る）
EMBLEMS = {
    'homura': ['....#........', '...##....#...', '..##..#..##..', '.##..##...##.', '.#..#..#...#.', '.##.#..##.##.', '..##.##..##..'],   # 揺れる三つの炎
    'hayate': ['.........###.', '..#####....#.', '.#.....####..', '.#..##.......', '..##..######.', '.....#......#', '......#####..'],   # 渦を巻く風
    'ikazuchi': ['.....####....', '....##.......', '..######.....', '.....##......', '....######...', '......##.....', '.....#.......'],  # 稲妻
    'iwao': ['......#......', '.....###.....', '..#.#...#....', '.###.....#.#.', '#...#.....#.#', '#............', '#############'],    # 重なる巌
    'mio': ['..###....###.', '.#...#..#...#', '#..#..##..#..', '...##....##..', '.###....###..', '#...#..#...#.', '.....##.....#'],     # 寄せ波
    'kokujou': ['..###...###..', '.#...#.#...#.', '#..#..#..#..#', '#.#.#...#.#.#', '#..#..#..#..#', '.#...#.#...#.', '..###...###..'],  # 絡む縄
    'kikoku': ['#...........#', '##.........##', '.##..###..##.', '..#########..', '..##.###.##..', '...###.###...', '....#.#.#....'],   # 鬼面
    'gaichuu': ['.#....#....#.', '..#..###..#..', '...#######...', '.###.###.###.', '...#######...', '..#..###..#..', '.#....#....#.'],  # 蟲
}


class GearMixin:
    # ---- 頭 ---------------------------------------------------------------
    def headband(self, r='sumi', emblem='homura', plate='tetsu', tails=2, y=28.75, tint=None, slash=False, tilt=0, tail_len=6.5):
        """額当て。emblem=EMBLEMS の名前（None なら鉢巻）。slash=抜け忍の横一文字の傷。"""
        h = self.m['head']
        q = self._r(r, tint)
        i = .56
        mt = cloth(q, fold=.35, slant=0) + hem(None, .5, sides='tb', delta=.07, line=False)
        h.box((-4 - i, y, -4 - i), (4 + i, y + 1.75, 4 + i), mt, rot=(0, 0, tilt), tint=tint, name='headband')
        if emblem:
            pl = steel(plate, angle=74, period=6.5, seed=2, scratch=.4) + art(EMBLEMS[emblem], {}, engrave=1.0)
            if slash:
                def cut(c):
                    if c.face != 'n':
                        return
                    k = c.h // 2 + np.round(np.sin(c.ix * .35) * .8).astype(int)
                    c.put('#17151c', c.iy == k)
                    c.fill(plate, c.iy == k + 1, .95)
                pl = pl + L(cut)
            z = -4 - i
            h.taper((-2.75, y - .28, z - .42), (2.75, y + 2.05, z + .05), {'n': pl, '*': steel(plate, seed=4)}, top=(.96, .7), bottom=(.96, .7), shift=(0, .06), density={'n': 4, '*': 2}, rot=(0, 0, tilt), name='plate')
            for s in (1, -1):
                h.box((s * 2.6, y + .15, z - .16), (s * 3.3, y + 1.6, z + .02), leather('kuri'), rot=(0, 0, tilt), name='platebase')
                h.cbox((s * 2.98, y + .88, z - .2), (.34, .34, .22), brass(), rot=(0, 0, tilt), name='rivet')
        z = 4 + i
        h.cbox((0, y + .85, z + .45), (1.6, 1.5, .95), mt, rot=(0, 0, 10), tint=tint, name='bandknot')
        for t in range(tails):
            s = 1 if t == 0 else -1
            n, L1 = 3, tail_len / 3 * (1 if t == 0 else .82)
            pts = [V(s * (.5 + .5 * k), y + .7 - k * L1 * .92, z + .65 + k * .55) for k in range(n + 1)]
            bs = self.m.chain('band' + 'ab'[t], 'head', pts, 'scarf')
            for k, b in enumerate(bs):
                a, e = pts[k], pts[k + 1]
                w = .72 + .10 * k
                b.surface([[a + V(-w, 0, 0), a + V(w, 0, 0)], [e + V(-w - .1, 0, 0), e + V(w + .1, 0, 0)]], mt + (hem(None, .5) if k == n - 1 else L()), smooth=False, tint=tint, name='bandtail')
        return self

    def hachimaki(self, r='washi', **k):
        return self.headband(r, None, **k)

    def hood(self, r='sumi', tint=None, mask=True, trim=None, infl=.72, peak=True):
        """忍び頭巾。目元だけ開く。"""
        h = self.m['head']
        q = self._r(r, tint)
        mt = cloth(q, fold=.9, slant=.4) + (hem(trim, .5) if trim else L())
        i = infl

        def eyes(c):
            if c.face == 'n':
                y = c.P[..., 1]
                w = 3.55 - np.clip(np.abs(y - 27.3) - .8, 0, 1) * .8
                op = (np.abs(c.s) < w) & (y > 26.0) & (y < 28.9)
                c.a[op] = 0
                e = (np.abs(c.s) < w + .5) & (y > 25.5) & (y < 29.4) & ~op
                c.tone[e] += .14
        h.box((-4, 24, -4), (4, 32, 4), mt + L(eyes), inflate=i, tint=tint, occlude=False, name='hood')
        # 額の折り返しと顎下の覆面
        h.taper((-4.3, 28.8, -5.15), (4.3, 30.4, -4.5), mt + tone(.05), top=(.96, .5), shift=(0, .3), rot=(-4, 0, 0), tint=tint, name='hoodfold')
        if mask:
            h.taper((-3.7, 24.0, -5.2), (3.7, 26.2, -4.5), mt + tone(-.03), top=(.9, .5), shift=(0, .2), tint=tint, name='hoodmask')
        if peak:
            b = self.m.bone('hood_1', 'head', (0, 31.0, 4.5), dyn='cloth')
            b.taper((-3.2, 26.4, 4.3), (3.2, 32.6, 5.9), mt, bottom=(.8, .5), top=(.72, .5), tint=tint, name='hoodback')
            for s in (1, -1):
                self.m.bone(f'hoodtail_{"a" if s > 0 else "b"}', 'head', (s * .8, 26.2, 5.2), dyn='scarf').surface(
                    [[(s * .8 - .8, 26.4 - k * 1.7, 5.3 + k * .3), (s * .8 + .8, 26.4 - k * 1.7, 5.3 + k * .3)] for k in range(4)], mt + hem(None, .5), tint=tint, name='hoodtail')
        self.m['chest'].lathe([(4.3, 24.3), (4.75, 23.9), (4.6, 22.9), (3.4, 22.3)], mt, segs=16, square=.35, tint=tint, name='hoodneck')
        return self

    def mask(self, kind='cloth', r='sumi', accent='shu', tint=None, emblem=None):
        """面。cloth=布の覆面 half=鉄の半面 oni=鬼面 fox=狐面 insect=蟲面"""
        h, m = self.m['head'], self.m
        if kind == 'cloth':
            q = self._r(r, tint)
            mt = cloth(q, fold=.8, slant=.35)
            h.box((-4.18, 23.9, -4.22), (4.18, 26.35, 1.5), {'u': None, 's': None, '*': mt + hem(None, .5, sides='t', delta=.10, line=False)}, tint=tint, name='mask')
            h.taper((-1.0, 25.0, -4.75), (1.0, 26.9, -4.1), mt, top=(.55, .3), shift=(0, .2), tint=tint, name='masknose')
        elif kind == 'half':
            st = steel(r, angle=60, period=6, seed=3)

            def grill(c):
                """牙を剥いた口の透かし"""
                if c.face != 'n':
                    return
                Y, X = c.P[..., 1], c.s
                mo = (np.abs(Y - 24.75 - .10 * np.abs(X)) < .62) & (np.abs(X) < 2.35)
                c.tone[mo] -= .38
                teeth = mo & (np.floor((X + 20) / .75) % 2 == 0) & (np.abs(Y - 24.75 - .10 * np.abs(X)) < .45)
                c.fill('hone', teeth, .62)
                c.fill(accent, (np.abs(np.abs(X) - 3.1) < .22) & (Y < 26.3), .5)
            h.taper((-4.35, 23.5, -4.75), (4.35, 26.3, -3.9), {'n': st + L(grill), '*': st, 's': None}, top=(1, .55), bottom=(.84, .9), shift=(0, .15), density={'n': 4, '*': 2}, name='halfmask')
            h.taper((-1.05, 25.7, -5.35), (1.05, 27.3, -4.5), st + tone(.05), top=(.45, .35), shift=(0, .35), name='masknose')
            for s in (1, -1):
                h.taper((s * 3.9, 23.7, -4.3), (s * 4.55, 26.9, -.4), st, top=(1, .62), shift=(0, -.6), name='maskcheek')
                h.box((s * 4.1, 25.9, -1.4), (s * 4.72, 26.6, 4.6), rope(accent, along='x'), name='maskcord')
                h.horn([(s * 2.5, 24.1, -4.7), (s * 2.7, 24.9, -5.3), (s * 2.5, 25.9, -5.45)], .32, bone('hone'), segs=4, n=3, smooth=False, name='maskfang')
                h.taper((s * 3.0, 26.0, -4.75), (s * 4.3, 27.2, -4.2), st, top=(.5, .8), shift=(s * .45, 0), name='maskwing')
            h.taper((-.7, 23.0, -4.7), (.7, 24.0, -3.9), lacquer(accent), top=(1.3, 1), name='maskchin')
        elif kind == 'fox':
            w = porcelain()

            def face(c):
                if c.face != 'n':
                    return
                X, Y = np.abs(c.s), c.P[..., 1]
                y0 = 28.0 + (X - 1.7) * .32
                eye = (np.abs(Y - y0) < .52 - (np.abs(X - 1.9) * .16)) & (np.abs(X - 1.9) < 1.25)
                ring = (np.abs(Y - y0) < .95 - (np.abs(X - 1.9) * .18)) & (np.abs(X - 1.95) < 1.75) & ~eye
                c.fill(accent, ring, .5)
                c.put('#120e14', eye)
                c.fill('kin', (np.abs(X - 1.9) < .22) & eye & (np.abs(Y - y0) < .4), .85)
                for k in range(3):
                    c.fill(accent, (np.abs(Y - (25.9 - k * .75 + (X - 2.5) * .35)) < .19) & (X > 2.3) & (X < 3.8), .5)
                c.fill(accent, (X < (Y - 29.4) * .55) & (Y > 29.4) & (Y < 31.0) & (X > (Y - 30.2) * .8), .5)
                c.fill('sumi', (np.abs(Y - 25.0 + X * .25) < .13) & (X < 1.6), .4)
            h.taper((-4.15, 24.2, -4.75), (4.15, 32.2, -4.05), {'n': w + L(face), '*': w, 's': flat('kuri', .3)}, bottom=(.68, .9), top=(.92, .7), density={'n': 4, '*': 2}, name='foxmask')
            h.taper((-1.15, 24.9, -6.3), (1.15, 27.2, -4.6), w + rivets([(1.1, .4)], 'sumi'), top=(.55, .30), bottom=(.62, .85), shift=(0, .7), name='muzzle')
            h.cbox((0, 26.45, -6.05), (.7, .5, .5), lacquer('sumi'), name='nose')
            for s in (1, -1):
                h.taper((s * 1.6, 31.6, -4.6), (s * 4.1, 35.0, -3.9), {'n': w + color(accent, .5).on(lambda c: (np.abs(c.U - .5) < .28 * c.V) & (c.V > .3)), '*': w}, top=(.08, .5), shift=(s * .55, .1), name='foxear')
            h.box((-4.4, 28.6, -4.1), (4.4, 29.2, 4.75), {'n': None, 'u': None, 'd': None, '*': rope(accent, along='x')}, name='maskcord')
        elif kind == 'oni':
            w = lacquer(r if r != 'sumi' else 'shu', tone=.5)

            def face(c):
                if c.face != 'n':
                    return
                X, Y = np.abs(c.s), c.P[..., 1]
                c.relief(np.sin(Y * 3.1 + X * 1.3) * .16 * (Y > 29.2))
                y0 = 28.1 + (X - 1.7) * .30
                eye = (np.abs(Y - y0) < .62 - np.abs(X - 1.9) * .20) & (np.abs(X - 1.9) < 1.3)
                c.put('#0f0b10', eye)
                c.fill('kohaku', eye & (np.abs(X - 1.75) < .34), .9)
                br = (np.abs(Y - 29.3 - (X - 1) * .42) < .42) & (X > .6) & (X < 3.6)
                c.fill('kin', br, .6)
                mo = (np.abs(Y - 25.0) < .85 - X * .08) & (X < 2.9)
                c.put('#1a0d10', mo)
                c.fill('hone', mo & (np.floor((X + .1) / .62) % 2 == 0) & (np.abs(np.abs(Y - 25.0) - .55) < .32), .7)
                c.tone[(np.abs(X - 3.0 + (Y - 26) * .3) < .2) & (Y < 27.2)] -= .25
            h.taper((-4.3, 23.8, -5.0), (4.3, 31.6, -4.05), {'n': w + L(face), '*': w, 's': flat('kuri', .3)}, bottom=(.8, 1), top=(.95, .8), density={'n': 4, '*': 2}, name='onimask')
            h.taper((-.9, 26.0, -6.0), (.9, 27.8, -4.7), w, top=(.5, .3), shift=(0, .5), name='oninose')
            for s in (1, -1):
                h.taper((s * .7, 28.6, -5.6), (s * 3.7, 29.7, -4.8), w + tone(.05), rot=(0, 0, s * 18), name='onibrow')
                h.horn([(s * 2.3, 30.9, -4.5), (s * 3.3, 33.0, -5.4), (s * 3.2, 35.6, -5.0)], .85, bone('hone') + grad(-.1) + color('kuri', .4).on(lambda c: c.V < .16), segs=6, n=5, smooth=False, name='onihorn')
                h.horn([(s * 1.9, 24.7, -5.0), (s * 2.1, 25.6, -5.6), (s * 1.9, 26.7, -5.6)], .30, bone(), segs=4, n=3, smooth=False, name='onifang')
            h.box((-4.5, 28.3, -4.1), (4.5, 29.0, 4.75), {'n': None, 'u': None, 'd': None, '*': rope('kin', along='x')}, name='maskcord')
        elif kind == 'insect':
            w = lacquer('washi' if r == 'sumi' else r, tone=.55)

            def face(c):
                if c.face != 'n':
                    return
                X, Y = np.abs(c.s), c.P[..., 1]
                c.fill('sumi', (np.abs(X) < .2) & (Y > 26.5), .35)
                for k in range(4):
                    c.tone[np.abs(Y - 31 + k * .9 + X * .2) < .12] -= .2
            h.taper((-4.2, 24.2, -4.8), (4.2, 32.0, -4.05), {'n': w + L(face), '*': w, 's': flat('kuri', .3)}, bottom=(.55, .9), top=(.8, .7), density={'n': 4, '*': 2}, name='insectmask')
            for s in (1, -1):
                h.lathe([(.12, 28.95), (.95, 28.6), (1.28, 27.8), (.95, 27.0), (.12, 26.65)], scales((0x3A0A10, 0x9A1E24, 0xF08A5A), w=.5, l=.5) + glow(0xC23A2C, amount=.55), center=(s * 2.25, 0, -4.7), segs=8, smooth=True, name='compound')
                h.horn([(s * 1.1, 25.0, -4.7), (s * 1.9, 23.6, -5.7), (s * .7, 22.6, -6.1)], .5, lacquer('kuri'), segs=4, n=4, smooth=False, name='mandible')
                n = 'antenna_a' if s > 0 else 'antenna_b'
                self.m.bone(n, 'head', (s * 1.2, 31.6, -4.4), dyn='ear')
                self.m[n].tube([(s * 1.2, 31.4, -4.4), (s * 2.6, 34.4, -6.0), (s * 4.2, 34.9, -8.3)], [.26, .2, .08], lacquer('kuri'), segs=4, n=5, name='antenna')
        return self

    def straw_hat(self, r='wara', cord='shu', wide=8.2, y=31.0, band='sumi'):
        """菅笠"""
        h = self.m['head']

        def weave(c):
            k = (c.iy % 3 == 2)
            c.tone[k] -= .16
            c.tone[(c.ix + (c.iy // 3) * 2) % 4 == 0] -= .07
            c.tone += (noise(np.stack([c.X * 1.5, c.Y * .3, c.X * 0], -1), 1, 5) - .5) * .25
        top = L(lambda c: c.base(r, .54)) + L(weave)
        h.lathe([(.25, y + 4.4), (1.5, y + 3.9), (4.6, y + 2.0), (wide, y - .3)], top + hem('kuri', .5, line=False), segs=12, smooth=False, name='hat', center=(0, 0, .2))
        h.lathe([(wide, y - .3), (wide - .1, y - .75), (4.4, y + 1.3), (3.6, y + 1.7)], straw(r, tone=.34, bind=1.4), segs=12, smooth=False, name='hatunder', center=(0, 0, .2))
        h.lathe([(3.0, y + 3.15), (3.9, y + 2.65), (4.2, y + 2.35)], cloth(band, fold=.2), segs=12, smooth=False, name='hatband', center=(0, 0, .2))
        if cord:
            for s in (1, -1):
                h.tube([(s * 4.6, y + .6, -.6), (s * 4.5, 27.5, -1.2), (s * 3.0, 24.4, -2.9), (s * .3, 23.6, -3.7)], .17, rope(cord), segs=4, n=6, smooth=False, name='hatcord')
        return self

    # ---- 腕 ---------------------------------------------------------------
    def arm_guards(self, r='sumi', plate='tetsu', cord='shu', wrap=None, tint=None, plates=3, handplate=True):
        """手甲。布地に鋼板を重ね、紐で縛る。wrap='hotai' なら包帯の上に付ける。"""
        a, x = self.d['arm'] / 2, self.ax
        f, h = self.m['forearm_r'], self.m['hand_r']
        q = self._r(r, tint)
        mt = bandage(wrap) if wrap else cloth(q, fold=.35)
        f.box((x - a + .1, 14.95, -a + .1), (x + a - .1, 18.35, a - .1), mt, inflate=.26, tint=None if wrap else tint, name='guard')
        for i in range(plates):
            y1 = 18.6 - i * 1.18
            f.box((x + a - .05, y1 - 1.35, -a + .35 + .08 * i), (x + a + .42 - .05 * i, y1, a - .35 - .08 * i), steel(plate, angle=72, seed=i, period=5) + hem(None, .5, sides='b', delta=-.12, line=False), rot=(0, 0, -4), name='kote')
        if cord:
            for y in (17.75, 15.35):
                self.ring('forearm_r', x - a, x + a, -a, a, y, .46, rope(cord, along='x', pitch=.8), .28, name='kotecord')
        if handplate:
            h.box((x + a - .12, 12.7, -a + .5), (x + a + .28, 15.1, a - .5), steel(plate, angle=80, period=4) + rivets([(.35, .3), (1.8, .3)], 'shinchu'), name='handplate')
            h.box((x - a, 13.6, -a), (x + a, 14.15, a), leather('kuri'), inflate=.06, name='handstrap')
        return self

    def arm_wraps(self, r='hotai', upper=False):
        """腕の包帯"""
        a, x = self.d['arm'] / 2, self.ax
        self.m['forearm_r'].box((x - a + .1, 14.95, -a + .1), (x + a - .1, 19.55, a - .1), bandage(r), inflate=.13, name='armwrap')
        if upper:
            self.m['arm_r'].box((x - a, 19.0, -a), (x + a, 21.4, a), bandage(r, seed=3), inflate=.16, name='armwrap')
        return self

    def gloves(self, r='konjo', cuff=13.1):
        """手の甲から先を出した手袋。cuff=布の終わる高さ"""
        a, x = self.d['arm'] / 2, self.ax
        self.m['hand_r'].box((x - a + .1, cuff, -a + .1), (x + a - .1, 15.35, a - .1), cloth(r, fold=.2), inflate=.14, name='glove')
        return self

    # ---- 腰・背 -------------------------------------------------------------
    def pouch(self, side=1, r='kawa', at='hip', flap='kuri', z=.6):
        """腰の忍具入れ。at='hip'(横) | 'back'(後ろ) | 'thigh'(腿の手裏剣入れ)"""
        m, d = self.m, self.d

        def late():
            if at == 'thigh':
                g = d['leg'] / 2
                b = m['leg_' + ('r' if side > 0 else 'l')]
                x = 1.95 + g + .2
                b.box((side * x, 6.6, -1.35), (side * (x + 1.0), 9.9, 1.35), leather(r) + stitch(None, .5), name='holster')
                b.box((side * (x - .05), 8.6, -1.5), (side * (x + 1.15), 10.2, 1.5), leather(flap) + rivets([(1.4, 1.1)], 'shinchu'), name='flap')
                for y in (6.9, 9.1):
                    b.box((side * (1.95 - g - .3), y, -g - .36), (side * (1.95 + g + .3), y + .6, g + .36), bandage('hotai') if y > 8 else leather(flap), name='strap')
                for i in range(2):
                    b.box((side * (x + .35), 9.8, -.8 + i * 1.0), (side * (x + .65), 11.2, -.5 + i * 1.0), rope('hotai', pitch=.6), name='kunaigrip')
                return
            nm = f'pouch_{"r" if side > 0 else "l"}_{at}'
            w, zz = d['ww'] + .5, d['cd'] + .5
            p = V(side * (w + .6), 11.9, z) if at == 'hip' else V(side * 1.9, 11.7, zz + .6)
            b = m.bone(nm, 'torso', p + V(0, .9, 0), dyn='pouch')
            sz = V(1.5, 2.6, 2.7) if at == 'hip' else V(2.8, 2.5, 1.5)
            b.cbox(p - V(0, .3, 0), sz, leather(r) + hem(None, .5, delta=-.08, line=False), name='pouch')
            b.cbox(p + V(0, .55, 0), sz * V(1, .5, 1) + V(.28, 0, .28), leather(flap) + hem(None, .5, line=False), name='flap')
            o = V(side * (sz[0] / 2 + .15), -.15, 0) if at == 'hip' else V(0, -.15, sz[2] / 2 + .15)
            b.cbox(p + o, (.35, .6, .5) if at == 'hip' else (.5, .6, .35), brass(), name='buckle')
        self.late.append(late)
        return self

    def scroll(self, at='back', r='washi', cap='shu', cord='enji', length=6.4, radius=.95, tilt=0):
        """巻物。at='back'(腰の後ろに横向き) | 'shoulder'(背に大巻物) | 'belt'(腰に小さな2本)"""
        m, d = self.m, self.d

        def one(b, c, L, R, axis='x', rot=(0, 0, 0)):
            c = V(c)
            k = dict(rot=rot, pivot=c)
            n = 8
            b.lathe([(R, L / 2 - .5), (R, -L / 2 + .5)], paper(r) + wagara('yokoshima', delta=-.05), center=c, axis=axis, segs=n, smooth=False, name='scroll', **k)
            for s in (1, -1):
                y = s * (L / 2 - .1)
                b.lathe([(R + .22, max(y, y - s * .6)), (R + .22, min(y, y - s * .6))], lacquer(cap), center=c, axis=axis, segs=n, smooth=False, caps=(lacquer(cap), lacquer(cap)), name='scrollcap', **k)
                b.lathe([(R * .45, max(y + s * .55, y)), (R * .45, min(y + s * .55, y))], gold(), center=c, axis=axis, segs=6, smooth=False, caps=(gold(), gold()), name='scrollknob', **k)
            b.lathe([(R + .1, .5), (R + .1, -.5)], rope(cord, along='x', pitch=.8), center=c, axis=axis, segs=n, smooth=False, name='scrollcord', **k)

        def late():
            z = d['cd']
            if at == 'back':
                one(m['torso'], (0, 13.4, z + 1.65 + radius * .6), length, radius, rot=(0, 0, tilt))
            elif at == 'shoulder':
                one(m['chest'], (0, 19.0, z + 1.9 + radius), length * 1.75, radius * 1.65, rot=(0, 0, 90 - 38 + tilt))
                m['chest'].box((-.55, 15.2, -z - .95), (.55, 25.4, -z - .72), leather() + stitch('kin', .25, 'lr'), rot=(0, 0, 38), pivot=(0, 20.4, 0), name='scrollstrap')
            else:
                for i in range(2):
                    b = m.bone(f'scroll_{i + 1}', 'torso', (-d['ww'] - 1.0, 12.8, -1.4 + i * 1.9), dyn='pouch')
                    one(b, (-d['ww'] - 1.1, 11.6, -1.4 + i * 1.9), 3.4, .62, 'y')
        self.late.append(late)
        return self

    def sword(self, at='back', r='sumi', wrap='enji', tsuba='shinchu', length=15, straight=True, cord='shu', side=-1):
        """刀。at='back'(背に斜め) | 'waist'(左腰差し)。抜いた姿は hide で消せるよう骨 sword_sheath / sword_hilt に分ける。"""
        m, d = self.m, self.d

        def late():
            if at == 'back':
                par, base, rot = 'chest', V(0, 19.4, d['cd'] + 1.55), (0, 0, -40)      # 柄は右肩の上
            else:
                par, base, rot = 'torso', V(-d['ww'] - 1.0, 13.2, -.6), (112, 0, -6)
            for nm in ('sword_sheath', 'sword_hilt'):
                m.bone(nm, par, base)
            s, h = m['sword_sheath'], m['sword_hilt']
            k = dict(rot=rot, pivot=base)
            if at == 'back':
                top = base[1] + 6.2
            else:
                top = base[1] + 3.0
            x, z = base[0], base[2]
            lac = lacquer(r, tone=.46)
            n = 3 if not straight else 1
            ln = length - .8
            for i in range(n):
                y1 = top - ln * i / n
                zc = z + (0 if straight else (i - 1) ** 2 * .22)
                s.box((x - .62, y1 - ln / n - .1, zc - .42), (x + .62, y1, zc + .42), lac, name='saya', **k)
            s.box((x - .74, top - ln - .5, z - .54), (x + .74, top - ln + .9, z + .54), steel(tsuba, period=4), name='kojiri', **k)
            s.box((x - .72, top - .9, z - .52), (x + .72, top + .02, z + .52), steel(tsuba, period=4), name='koiguchi', **k)
            for y in (top - 2.2, top - 3.0):
                s.box((x - .74, y, z - .56), (x + .74, y + .45, z + .56), rope(cord, along='x', pitch=.7), name='sageo', **k)
            h.box((x - 1.25, top + .05, z - .95), (x + 1.25, top + .45, z + .95), steel(tsuba, period=3), name='tsuba', **k)

            def ito(c):
                """柄巻の菱"""
                a, b = (c.si + c.ti) % 4, (c.si - c.ti) % 4
                c.base(wrap, .44)
                c.tone[(a == 0) | (b == 0)] += .14
                c.fill('hone', (a == 2) & (b == 2), .6)
            h.box((x - .52, top + .45, z - .38), (x + .52, top + 4.7, z + .38), L(ito), name='tsuka', **k)
            h.box((x - .62, top + 4.6, z - .48), (x + .62, top + 5.2, z + .48), steel(tsuba, period=3), name='kashira', **k)
            if at == 'back':
                m['chest'].box((-.5, 16.0, -d['cd'] - .95), (.5, 25.2, -d['cd'] - .74), rope(cord, pitch=.8), rot=(0, 0, -38), pivot=(0, 20.4, 0), name='swordstrap')
        self.late.append(late)
        return self

    def rope_wrap(self, r='shu', turns=2, chest=True, waist=True, tails=1):
        """体に巻いた太縄（黒縄衆の印）。立体の管で巻き、結び目と房を垂らす。"""
        m, d = self.m, self.d
        w, z = d['cw'] + .55, d['cd'] + .55
        R = .42
        rp = rope(r, pitch=1.1)

        def loop(b, y0, y1, w, z, tilt):
            pts = []
            n = 14
            for i in range(n + 1):
                t = 2 * math.pi * i / n
                q = 5.0
                cx, sz = math.cos(t), math.sin(t)
                k = (abs(cx) ** q + abs(sz) ** q) ** (-1 / q)
                pts.append((cx * k * w, y0 + (y1 - y0) * i / n + tilt * cx * k, sz * k * z))
            b.tube(pts, R, rp, segs=5, n=n * 2, smooth=True, cap=False, up=(0, 1, 0), name='rope')
        if chest:
            loop(m['chest'], 21.0, 21.0, w, z, 2.5)
            loop(m['chest'], 20.4, 20.4, w, z, -2.5)
        if waist:
            for i in range(turns):
                loop(m['torso'], 12.6 + i * .85, 12.6 + i * .85, d['ww'] + .72, d['cd'] + .72, .22 * (1 if i % 2 else -1))
            kn = V(-2.0, 12.9, -d['cd'] - 1.35)
            m['torso'].torus(kn, .85, .40, rp, segs=8, ring=5, axis='z', name='ropeknot')
            m['torso'].cbox(kn + V(0, 0, -.1), (1.0, 1.0, .9), rope(r, pitch=.8), rot=(0, 0, 45), name='ropeknot')
            for t in range(tails + 1):
                pts = [kn + V(-.3 + t * .9, -.5 - k * 1.9, -.1) for k in range(4)]
                bs = m.chain('ropeend' + 'abc'[t], 'torso', pts, 'tassel')
                for k, b in enumerate(bs):
                    b.tube([pts[k], pts[k + 1]], R * .85, rp, segs=5, n=1, smooth=True, up=(1, 0, 0), name='ropeend')
                e = pts[-1]
                bs[-1].cbox(e, (1.0, .7, 1.0), rope(r, pitch=.6, along='x'), name='ropecap')
                bs[-1].taper(e + V(-.45, -1.9, -.45), e + V(.45, -.3, .45), hair(r, .5), bottom=(1.5, 1.5), name='tassel')
        return self

    def backpack(self, r='ki', cloth_r='ai'):
        """背負い籠（薬売り・行商人）"""
        m, d = self.m, self.d
        z = d['cd'] + .7
        b = m['chest']
        b.box((-3.6, 14.4, z), (3.6, 23.6, z + 4.4), wood(r, axis='x') + line(y=3.0) + line(y=6.0) + rivets([(.6, .6), (6.2, .6), (.6, 8.2), (6.2, 8.2)], 'shinchu'), name='pack')
        b.box((-3.9, 23.5, z - .2), (3.9, 24.2, z + 4.7), wood('kuri', axis='x'), name='packlid')
        for y in (16.6, 19.6):
            for x in (-1.75, 1.75):
                b.box((x - 1.45, y - 1.1, z + 4.35), (x + 1.45, y + 1.1, z + 4.65), wood('ki', axis='x', tone=.58), name='drawer')
                b.cbox((x, y, z + 4.8), (.7, .35, .35), brass(), name='handle')
        b.tube([(-3.4, 25.2, z + 2.2), (0, 25.5, z + 2.2), (3.4, 25.2, z + 2.2)], 1.05, cloth(cloth_r, fold=.8) + wagara('asanoha', 'washi', .5), segs=8, n=6, smooth=False, name='bedroll')
        for s in (1, -1):
            b.box((s * 2.2, 17.6, -d['cd'] - .85), (s * 3.2, 24.8, -d['cd'] - .55), leather() + stitch('kin', .25, 'lr'), name='strap')
            b.box((s * 2.2, 24.4, -d['cd'] - .8), (s * 3.2, 24.8, z), leather(), name='strap')
        return self

    def beads(self, r='kuri', n=14, radius=.55):
        """大数珠"""
        c = self.m['chest']
        for i in range(n):
            t = math.pi * 2 * i / n
            y = 23.4 - 3.4 * (1 - math.cos(t)) / 2 * 1.0
            p = V(math.sin(t) * 3.0, 24.4 - 3.6 * (1 + math.cos(t)) / 2, -math.cos(t) * (self.d['cd'] + 1.0))
            s = radius * (2.4 if i % 7 == 0 else 1.8)
            c.cbox(p, (s, s, s), lacquer(r if i % 7 else 'shu'), rot=(20, 30 + i * 20, 0), name='bead')
        return self

    def chain_drape(self, frm, to, bone='torso', sag=2.0, n=7, r='tetsu', name='chain'):
        """2点間に垂れる鎖"""
        a, b = V(frm), V(to)
        for i in range(n):
            t = (i + .5) / n
            p = a + (b - a) * t + V(0, -sag * 4 * t * (1 - t), 0)
            self.m[bone].cbox(p, (.34, 1.05, .8) if i % 2 else (.8, 1.05, .34), steel(r, period=2), rot=(0, 0, math.degrees(math.atan2(-(sag * 4 * (1 - 2 * t)), np.linalg.norm(b - a))) + 90 * 0), name=name)
        return self
