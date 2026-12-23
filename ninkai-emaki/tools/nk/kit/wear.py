"""衣装。r は色（階調名か 0xRRGGBB）、tint='cloth' などを渡すと灰で描いて実行時に着色する。"""
import math

import numpy as np

from ..model import V
from ..paint import *


def lapels(trim='washi', under=None, width=1.1, top=2.0, slope=.55, neck=24.0, edge=None):
    """着物の襟。左前身頃が上（本人から見て右が下）になる正しい合わせ。under は襟元から覗く塗り。"""
    def fn(c):
        if c.face != 'n':
            return
        x, d = c.s, neck - c.P[..., 1]
        a, b = x - (top - slope * d), x - (-top + slope * d)
        w = width / 2
        op = (a < -w) & (b > w)
        b2 = (np.abs(b) <= w) & (a < -w)
        b1 = np.abs(a) <= w
        if under is not None:
            under.on(lambda q: op)(c)
        c.fill(trim, b1 | b2, .55)
        px = 1 / c.dens
        c.tone[(a < -w) & (a > -w - px)] -= .20
        c.tone[(b < -w) & (b > -w - px) & (a < 0)] -= .14
        if edge is not None:
            c.fill(edge, (np.abs(a - w + px * .5) < px * .5) | ((np.abs(b - w + px * .5) < px * .5) & b2), .55)
    return L(fn)


class WearMixin:
    def _r(self, r, tint):
        """tint 指定なら灰の階調に置き換え、色はプレビュー用に覚える"""
        if not tint:
            return r
        if tint not in self.m.tints:
            self.m.tints[tint] = r if isinstance(r, int) else PALETTE[r][1]
        return 'grey'

    def ring(self, bone, x0, x1, z0, z1, y, h, mat, grow=.1, **k):
        """箱を一周する細い帯（紐・縁金）"""
        return self.m[bone].box((x0 - grow, y, z0 - grow), (x1 + grow, y + h, z1 + grow), mat, **k)

    # ---- 上半身 ----------------------------------------------------------
    def undershirt(self, kind='mesh', sleeves=True, high=False, r='kuro'):
        """肌着。kind='mesh'(網) | 'cloth'"""
        m, d = self.m, self.d
        t = netting(r, self.skin_r) if kind == 'mesh' else cloth(r, fold=.4)
        c = t + hem('kuro', .5, sides='t') if kind == 'mesh' else t
        m['chest'].box((-d['cw'], 18, -d['cd']), (d['cw'], 24, d['cd']), c, inflate=.09, name='under')
        if sleeves:
            a, x = d['arm'] / 2, self.ax
            m['arm_r'].box((x - a, 18.4, -a), (x + a, 24, a), t, inflate=.09, name='undersleeve')
            m['forearm_r'].box((x - a + .1, 15.2, -a + .1), (x + a - .1, 18.0, a - .1), t, inflate=.09, name='undersleeve')
        if high:
            m['chest'].box((-2.2, 23.6, -2.1), (2.2, 25.0, 2.1), t, name='highneck')
        return self

    def garb(self, r='sumi', trim='nezu', under=None, sleeve='short', infl=.24, tint=None, pattern=None, skirt=2.6, collar=True, tight=False, ragged_hem=False):
        """忍装束の上衣。sleeve: none/short/long/rolled、skirt=帯から下の丈(px)。pattern は重ねる模様の層。"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        base = lambda s=0, **k: cloth(q, fold=.75, seed=s, **k) + (pattern or L())
        under = under or skin(self.skin_r)
        lp = lapels(trim, under)
        cw, cd = d['cw'], d['cd']
        m['chest'].box((-cw, 17.9, -cd), (cw, 24, cd), base(1) + lp, inflate=infl, tint=tint, name='garb')
        m['torso'].box((-d['ww'], 11.8, -cd + .1), (d['ww'], 18.6, cd - .1), base(1) + lp, inflate=infl - .03, tint=tint, name='garb')
        if d.get('bust'):
            m['chest'].taper((-cw + .3, 18.9, -cd - d['bust'] - infl), (cw - .3, 22.8, -cd), base(1) + lapels(trim, under), top=(.92, .4), shift=(0, .3), tint=tint, name='garbbust', faces='newud')
        a, x = d['arm'] / 2, self.ax
        if sleeve != 'none':
            y0 = {'short': 18.6, 'long': 18.0, 'rolled': 19.0}[sleeve]
            mt = base(4, slant=-.35) + hem(trim if sleeve != 'long' else None, .5)
            m['arm_r'].taper((x - a - infl, y0, -a - infl), (x + a + infl, 24.2, a + infl), mt, bottom=(1.07, 1.10), tint=tint, name='sleeve')
            if sleeve == 'long':
                m['forearm_r'].taper((x - a - infl + .05, 15.5, -a - infl + .05), (x + a + infl - .05, 19.7, a + infl - .05), base(6) + hem(None, .5), bottom=(.93, .93), tint=tint, name='sleeve')
            if sleeve == 'rolled':
                m['arm_r'].box((x - a - .45, 18.6, -a - .45), (x + a + .45, 19.7, a + .45), base(8) + tone(.08), tint=tint, name='roll', rot=(0, 0, 3))
        if collar:
            self.collar(trim)
        if skirt:
            g = d['leg'] / 2
            mt = base(9, drape=.7) + hem(trim, .5)
            if ragged_hem:
                mt = base(9, drape=.7) + hole(ragged(1.8, 1.1))
            for nm, k in (('leg_r', dict(bottom=(1.10, 1.20))),):
                m[nm].taper((1.95 - g - infl, 12.4 - skirt, -g - infl - .12), (1.95 + g + infl + .05, 12.4, g + infl + .12), mt, faces='nse', tint=tint, name='skirt', minx=.02, **k)
        return self

    def collar(self, r='nezu', h=1.0, w=2.35):
        """首の後ろを囲む立体の襟"""
        c = self.m['chest']
        self._flare(cloth(r, fold=.3, tone=.55), 23.7, 23.9 + h * .75, 2.9, 4.35, z0=1.9, z1=4.35, th=.45, name='collar')
        return self

    def _flare(self, mt, y0, y1, x0, x1, z0, z1, th=.5, front=-1.2, tint=None, name='flare', open_=0.0):
        """頭の箱を避けて外へ開く襟。y0..y1 の高さで、胸元の幅 x0・奥行 z0 から x1・z1 まで広がる。"""
        c = self.m['chest']
        # 後ろ
        c.surface([[(-x1, y1, z1), (x1, y1, z1)], [(-x0, y0, z0), (x0, y0, z0)]], mt, smooth=False, two_sided=False, tint=tint, name=name)
        c.surface([[(x1 - th, y1, z1 - th), (-x1 + th, y1, z1 - th)], [(x0 - th, y0, z0 - th), (-x0 + th, y0, z0 - th)]], mt + tone(-.12), smooth=False, two_sided=False, tint=tint, name=name)
        c.surface([[(-x1 + th, y1, z1 - th), (x1 - th, y1, z1 - th)], [(-x1, y1, z1), (x1, y1, z1)]][::-1], mt + tone(.08), smooth=False, two_sided=True, tint=tint, name=name)
        for s in (1, -1):
            f, g = front, front - open_
            out = [[(s * x1, y1, z1), (s * x1, y1 - .15, f)], [(s * x0, y0, z0), (s * x0, y0, g)]]
            inn = [[(s * (x1 - th), y1 - .15, f), (s * (x1 - th), y1, z1 - th)], [(s * (x0 - th), y0, g), (s * (x0 - th), y0, z0 - th)]]
            top = [[(s * (x1 - th), y1, z1 - th), (s * (x1 - th), y1 - .15, f)], [(s * x1, y1, z1), (s * x1, y1 - .15, f)]]
            fr = [[(s * x1, y1 - .15, f), (s * (x1 - th), y1 - .15, f)], [(s * x0, y0, g), (s * (x0 - th), y0, g)]]
            for q, t in ((out, 0), (inn, -.12), (top, .08), (fr, .04)):
                q = np.array(q, float)
                c.surface(q if s > 0 else q[:, ::-1], mt + tone(t), smooth=False, two_sided=q is top or t == .08, tint=tint, name=name)

    def belt(self, r='nezu', y=12.0, h=1.7, infl=.52, knot='back', pattern=None, tails=2, tint=None, tail_len=5.0, cord=None):
        """帯。knot='back'|'front'|'side'|None、tails=垂れ（揺れ骨）の本数"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        b = m['torso']
        mt = cloth(q, fold=.4, slant=0, tone=.52) + (pattern or L()) + hem(None, .5, sides='tb', delta=.08)
        w, z = d['ww'], d['cd']
        b.box((-w, y - .4, -z), (w, y - .4 + h, z), mt, inflate=infl, tint=tint, name='belt')
        if cord:
            b.box((-w, y + h * .5 - .75, -z), (w, y + h * .5 - .10, z), rope(cord, along='x', pitch=.8), inflate=infl + .16, name='cord')
        if knot:
            zz = z + infl
            p = {'back': V(0, y + .5, zz + .45), 'front': V(0, y + .5, -zz - .45), 'side': V(w + infl - .2, y + .5, -1.2)}[knot]
            sg = 1 if knot == 'back' else -1
            b.cbox(p, (1.7, 1.5, 1.0), mt, tint=tint, name='knot', rot=(0, 0, 8))
            for s in (1, -1):
                b.taper(p + V(s * .4, -.75, -.35), p + V(s * 2.5, .85, .35), mt, rot=(0, 0, s * 18), top=(1, 1), tint=tint, name='bow')
            for i in range(tails):
                s = 1 if i % 2 else -1
                nm = f'belt_{"back" if knot == "back" else "front"}{i + 1}'
                n1 = m.bone(nm + '_1', 'torso', p + V(s * .5, -.4, .15 * sg), dyn='scarf')
                L1 = tail_len / 2 * (1 - .12 * i)
                x = p[0] + s * .75
                zt = p[2] + .15 * sg
                n1.surface([[(x + .75 * -sg, p[1] - .2 - k * L1 / 2, zt), (x - .75 * -sg, p[1] - .2 - k * L1 / 2, zt)] for k in range(3)], mt, tint=tint, name='belttail')
                n2 = m.bone(nm + '_2', nm + '_1', (x, p[1] - .2 - L1, zt), dyn='scarf')
                n2.surface([[(x + (.75 + .1 * k) * -sg, p[1] - .2 - L1 - k * L1 / 2, zt), (x - (.75 + .1 * k) * -sg, p[1] - .2 - L1 - k * L1 / 2, zt)] for k in range(3)], mt + hem(None, .5), tint=tint, name='belttail')
        return self

    def vest(self, r='enji', trim='kin', plate='tetsu', tint=None, infl=.62, quilt='hishi', shoulders=True, high=True, emblem='homura'):
        """重ね胴当て（本作の中忍胴衣）。右を打ち合わせて朱紐の留め具で閉じ、胸は鎧板、肩に小さな袖板を重ねる。"""
        from .gear import EMBLEMS
        m, d = self.m, self.d
        q = self._r(r, tint)
        cw, cd, w = d['cw'], d['cd'], d['ww']

        def quilting(c):
            """横に走る刺し子の段"""
            k = c.ti % 4
            c.tone[k == 3] -= .16
            c.tone[k == 0] += .09
            c.tone[(k == 1) & (c.si % 4 == 0)] += .07
        body = cloth(q, fold=.25, tone=.5) + L(quilting)

        def front(c):
            if c.face != 'n':
                return
            x = c.s
            e = -2.6 + (24 - c.P[..., 1]) * .05              # 打ち合わせの端（本人の右胸側）
            px = 1 / c.dens
            c.fill(trim, (x >= e - px) & (x < e), .55)
            c.tone[(x >= e - 2 * px) & (x < e - px)] -= .25
        ch = m['chest']
        ch.box((-cw, 17.9, -cd), (cw, 23.9, cd), body + L(front) + hem(trim, .5, sides='t', line=False), inflate=infl, tint=tint, name='vest')
        if d.get('bust'):
            ch.taper((-cw + .1, 18.8, -cd - d['bust'] - infl + .1), (cw - .1, 23.0, -cd), body, top=(.92, .4), shift=(0, .3), tint=tint, name='vestbust', faces='newud')
        m['torso'].box((-w - .05, 13.6, -cd), (w + .05, 18.4, cd), body + L(front) + hem(trim, .5), inflate=infl - .05, tint=tint, name='vest')
        z = -cd - infl
        zb = z - (d.get('bust', 0) * .9)
        # 胸板: 左胸に重ねた鎧板3枚
        for i in range(3):
            ch.box((-3.5 + .1 * i, 21.35 - i * 1.25, zb - .42 + i * .12), (-.1 - .1 * i, 22.75 - i * 1.25, zb + .05), steel(plate, angle=70, seed=i, period=5) + rivets([(.4, .35), (2.6, .35)]) + hem(None, .5, sides='b', delta=-.14, line=False),
                   rot=(-4, 0, 0), name='chestplate')
        # 留め具（朱の紐と金の小環）
        for y in (22.4, 20.2, 18.4):
            ch.box((1.9, y - .28, zb - .22), (3.5, y + .28, zb + .05), rope('shu', along='x', pitch=.8), name='toggle')
            ch.cbox((2.6, y, zb - .28), (.75, .85, .4), gold(), name='ring')
        # 背の補強と巻物受け
        ch.box((-2.6, 18.6, cd + infl - .05), (2.6, 23.0, cd + infl + .28), leather('kuri', tone=.42) + hem(trim, .5, sides='btlr', line=True) + (art(EMBLEMS[emblem], {'#': trim}, tone=.6) if emblem else L()), density={'s': 4, '*': 2}, name='backpad')
        if high:
            self._flare(body + hem(trim, .5, sides='t', line=False), 23.6, 26.1, 3.5, 4.95, cd + infl - .1, 4.95, th=.7, front=-2.3, tint=tint, open_=.3, name='vestcollar')
        if shoulders:
            self.shoulders(plate, r, trim, tint=tint, n=2)
        # 腰の草摺（4枚）
        for i, (x0, x1) in enumerate(((.15, 2.15), (2.25, 4.35))):
            m['leg_r'].box((x0, 8.9 + .3 * i, -d['leg'] / 2 - .75), (x1, 12.3, -d['leg'] / 2 - .38), body + hem(trim, .5), rot=(3.5, 0, 0), pivot=(x0, 12.3, -2.4), tint=tint, name='tasset')
            m['leg_r'].box((x0, 8.7 + .3 * i, d['leg'] / 2 + .38), (x1, 12.3, d['leg'] / 2 + .75), body + hem(trim, .5), rot=(-3.5, 0, 0), pivot=(x0, 12.3, 2.4), tint=tint, name='tasset')
        return self

    def shoulders(self, plate='tetsu', r='enji', trim='kin', n=3, tint=None, big=False):
        """肩の袖板。上腕に付く。"""
        a, x = self.d['arm'] / 2, self.ax
        b = self.m['arm_r']
        k = 1.25 if big else 1
        for i in range(n):
            y1 = 24.5 - i * 1.35 * k
            o = .55 + .22 * (n - i) * .6
            mt = steel(plate, angle=80, seed=i + 5, period=6) + hem(trim, .5, sides='b', line=False) + rivets([(.5, .4), (3.2 * k, .4)])
            b.box((x + a + .25, y1 - 1.7 * k, -a - .1 - .15 * i), (x + a + .25 + o * .75, y1, a + .1 + .15 * i), mt, rot=(0, 0, -9 - 3 * i), pivot=(x + a, y1, 0), name='sode')
        b.box((x - a + .4, 24.15, -a + .1), (x + a + .7, 24.75, a - .1), cloth(self._r(r, tint), fold=.2) + hem(trim, .5, sides='btlr', line=False), rot=(0, 0, -7), tint=tint, name='shoulderpad')
        return self

    def cuirass(self, plate='tetsu', lace='shu', trim='kin', infl=.7):
        """板札の胴鎧（武者風）"""
        m, d = self.m, self.d

        def lame(c):
            k = c.ti % 4
            c.tone[k == 3] -= .22
            c.tone[k == 0] += .12
            c.fill(lace, (k == 2) & (c.si % 4 < 2), .5)
        mt = lacquer(plate, tone=.42) + L(lame)
        m['chest'].box((-d['cw'], 18, -d['cd']), (d['cw'], 23.6, d['cd']), mt + hem(trim, .5, sides='t', line=False), inflate=infl, name='cuirass')
        m['torso'].box((-d['ww'], 13.4, -d['cd']), (d['ww'], 18.5, d['cd']), mt + hem(trim, .5, sides='b', line=False), inflate=infl - .05, name='cuirass')
        for x0, x1 in ((.1, 2.1), (2.2, 4.4)):
            for z, s in ((-2.7, 1), (2.45, -1)):
                m['leg_r'].box((x0, 8.2, z), (x1, 12.4, z + .3), mt + hem(trim, .5), rot=(6 * s, 0, 0), pivot=(x0, 12.4, z), name='kusazuri')
        m['leg_r'].box((4.0, 8.2, -1.9), (4.3, 12.4, 1.9), mt + hem(trim, .5), rot=(0, 0, 7), pivot=(4, 12.4, 0), name='kusazuri')
        return self

    def haori(self, r='ai', trim='kin', tint=None, pattern=None, length=9.0, infl=.85, lining='shu', crest=None):
        """羽織。前は開き、袖は広い。裾は脚に付いて揺れる。"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        mt = lambda s=0, **k: cloth(q, fold=.7, seed=s, **k) + (pattern or L())
        cw, cd, w = d['cw'], d['cd'], d['ww']
        i = infl
        open_w = 1.9

        def opening(c):
            if c.face == 'n':
                c.a[np.abs(c.s) < open_w] = 0
                px = 1 / c.dens
                b = (np.abs(c.s) >= open_w) & (np.abs(c.s) < open_w + 1.0)
                c.fill(trim, b, .55)
                c.tone[(np.abs(c.s) >= open_w + 1.0) & (np.abs(c.s) < open_w + 1.0 + px)] -= .16
        back = L() if crest is None else crest
        m['chest'].box((-cw, 17.9, -cd), (cw, 24.0, cd), mt(1) + back + L(opening), inflate=i, tint=tint, occlude=False, name='haori')
        m['torso'].box((-w - .1, 12.0, -cd), (w + .1, 18.6, cd), mt(1) + L(opening), inflate=i - .04, faces='nsew', tint=tint, occlude=False, name='haori')
        a, x = d['arm'] / 2, self.ax
        m['arm_r'].taper((x - a - .5, 17.8, -a - .5), (x + a + .5, 24.6, a + .5), mt(3), bottom=(1.05, 1.18), tint=tint, name='haorisleeve')
        fa = m['forearm_r']
        lin = {'d': None, '*': mt(4) + hem(trim, .5)}
        fa.taper((x - a - .45, 15.3, -a - .75), (x + a + .45, 19.9, a + .75), lin, bottom=(1.05, 1.45), tint=tint, name='haorisleeve')
        fa.taper((x - a - .30, 15.45, -a - .60), (x + a + .30, 15.6, a + .60), {'d': flat('kuro', .3), '*': None}, bottom=(1.05, 1.45), name='sleevehole')
        if 'sleeve_r' in m:          # 着物の上に羽織る時は、下の袂を羽織の袂に差し替える
            m['sleeve_r'].elems.clear()
        sb = m['sleeve_r'] if 'sleeve_r' in m else m.bone('sleeve_r', 'forearm_r', (x, 16.2, a + .6), dyn='sleeve')
        sb.box((x - a * .75, 12.6, a - .2), (x + a * .75, 16.4, a + 1.7), mt(5) + hem(trim, .5), tint=tint, name='sleevebag')
        g = d['leg'] / 2
        L0 = 12.2 - length * .55
        m.bone('hem_r', 'leg_r', (2.0, 12.2, g + .6), dyn='cloth')
        m['hem_r'].taper((.03, 12.4 - length * .72, -g - .2), (1.95 + g + i + .1, 12.5, g + i + .1), mt(6, drape=.9) + hem(trim, .5), faces='se', bottom=(1.12, 1.18), shift=(0, 0), tint=tint, name='haorihem', minx=.02)
        m['leg_r'].taper((open_w + .1, 12.4 - length * .68, -g - i - .2), (1.95 + g + i + .1, 12.5, -g - i + .1), mt(7, drape=.9) + hem(trim, .5) + hem(trim, 1.0, sides='l'), faces='ns', bottom=(1.08, 1), tint=tint, name='haorihem', minx=.02)
        self._flare(cloth(trim, fold=.2, tone=.55), 23.8, 25.1, 3.3, 4.6, cd + i - .1, 4.6, th=.5, front=-2.6, name='haoricollar')
        return self

    def kimono(self, r='ai', trim='washi', tint=None, pattern=None, length=11.4, infl=.30, sleeve=True, under=None, obi='enji', obi_pattern=None, obi_h=3.2):
        """着流し・町着。裾は左右の脚に分けて付け、前で重ねる。"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        self.garb(r, trim, under or cloth('gofun', fold=.2), sleeve='none', infl=infl, tint=tint, pattern=pattern, skirt=0)
        mt = lambda s=0, **k: cloth(q, fold=.7, seed=s, **k) + (pattern or L())
        a, x = d['arm'] / 2, self.ax
        m['arm_r'].taper((x - a - infl, 17.9, -a - infl), (x + a + infl, 24.2, a + infl), mt(3), bottom=(1.06, 1.12), tint=tint, name='kimonosleeve')
        if sleeve:
            fa = m['forearm_r']
            fa.taper((x - a - .30, 15.6, -a - .5), (x + a + .30, 19.8, a + .5), {'d': None, '*': mt(4) + hem(trim, .5)}, bottom=(1.05, 1.35), tint=tint, name='kimonosleeve')
            fa.taper((x - a - .16, 15.8, -a - .36), (x + a + .16, 15.95, a + .36), {'d': flat('kuro', .3), '*': None}, bottom=(1.05, 1.35), name='sleevehole')
            sb = m.bone('sleeve_r', 'forearm_r', (x, 16.6, a + .3), dyn='sleeve')
            sb.box((x - a * .7, 12.2, a - .5), (x + a * .7, 16.8, a + 1.5), mt(5) + hem(trim, .5), tint=tint, name='sleevebag')
        g = d['leg'] / 2 + .22
        y0 = 12.4 - length
        mid = 6.2
        sk = mt(6, drape=.6)
        m['leg_r'].taper((-.12, mid - .5, -g - .12), (1.95 + g + .12, 12.6, g + .12), sk, faces='nse', bottom=(1.02, 1.12), tint=tint, name='kimonohem', minx=.02)
        m['shin_r'].taper((-.05, y0, -g - .28), (1.95 + g + .24, mid + .9, g + .28), {'d': flat('kuro', .3), '*': mt(6, drape=.6) + hem(trim, .5)}, faces='nsewd', bottom=(1.03, 1.10), tint=tint, name='kimonohem', minx=.02)
        if obi:
            self.belt(obi, y=12.4, h=obi_h, infl=infl + .22, knot=None, pattern=obi_pattern, cord=trim if obi_h > 2.5 else None)
            if self.build == 'female' and obi_h > 2.5:
                z = d['cd'] + infl + .3
                ob = cloth(obi, fold=.4) + (obi_pattern or L()) + hem(None, .5, sides='tb')
                m['torso'].box((-1.8, 12.4, z), (1.8, 16.6, z + 1.0), ob, name='taiko')
                m['torso'].box((-1.5, 11.4, z), (1.5, 13.2, z + .65), ob, name='taiko')
        return self

    def hakama(self, r='sumi', tint=None, pattern=None, length=11.2, belt='nezu', infl=.35):
        """袴。脚ごとに広がる襞。"""
        m, d = self.m, self.d
        q = self._r(r, tint)

        def pleats(c):
            """前後の襞"""
            k = c.si % 5
            c.tone[k == 0] -= .20
            c.tone[k == 1] += .10
        mt = cloth(q, fold=.3, drape=.3) + (pattern or L()) + L(pleats)
        g = d['leg'] / 2 + infl
        m['leg_r'].taper((.03, 5.4, -g), (1.95 + g, 12.7, g), mt, bottom=(1.10, 1.22), faces='nsew', tint=tint, name='hakama', minx=.02)
        y0 = 12.4 - length
        m['shin_r'].taper((-.10, y0, -g - .35), (1.95 + g + .32, 7.4, g + .35), {'d': flat('kuro', .3), '*': mt + hem(None, .5)}, faces='nsewd', bottom=(1.16, 1.20), top=(.98, .94), tint=tint, name='hakama', minx=.02)
        if belt:
            self.belt(belt, y=12.2, h=1.6, knot='front', tails=2, tail_len=3.6)
        return self

    def pants(self, r='sumi', tint=None, pattern=None, puff=.55, short=False):
        """括り袴。膝下で絞る。"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        mt = lambda s=0: cloth(q, fold=.85, seed=s, slant=.5) + (pattern or L())
        g = d['leg'] / 2
        m['leg_r'].taper((1.95 - g - .02, 5.6, -g - .16), (1.95 + g + .16, 12.35, g + .16), mt(2), bottom=(1.0 + puff * .18, 1.0 + puff * .22), tint=tint, name='pants', minx=.02)
        y0 = 5.4 if short else 3.9
        m['shin_r'].taper((1.95 - g - .02, y0, -g - .25), (1.95 + g + .30, 7.5, g + .25), mt(3) + hem(None, .5, delta=-.12, line=False), bottom=(.94, .92), top=(1.02, 1.03), tint=tint, name='pants', minx=.02)
        return self

    def monk_robe(self, r='kohaku', trim='kuri', sash='enji', tint=None):
        """法衣と袈裟"""
        self.kimono(r, trim, tint=tint, length=11.6, obi='kuri', obi_h=1.6, infl=.34)
        m, d = self.m, self.d
        k = cloth(sash, fold=.5, slant=.6) + hem('kin', .5, sides='tb', line=False) + wagara('koushi', 'kin', .45, k=2)
        # 右脇から左肩へ斜めに渡る袈裟
        for z0, z1 in ((-d['cd'] - .75, -d['cd'] - .40), (d['cd'] + .40, d['cd'] + .75)):
            m['chest'].box((-2.0, 13.6, z0), (1.7, 24.9, z1), k, rot=(0, 0, 33 if z0 < 0 else 33), pivot=(0, 19.2, 0), name='kesa')
        return self

    def apron(self, r='washi', trim='ai', pattern=None):
        """前掛け"""
        m, d = self.m, self.d
        mt = cloth(r, fold=.6, drape=.5) + (pattern or L()) + hem(trim, .5)
        z = -d['cd'] - .85
        m['torso'].box((-3.0, 12.6, z), (3.0, 17.4, z + .2), mt, name='apronbib')
        b = m.bone('apron_1', 'hips', (0, 12.8, z), dyn='cloth')
        b.surface([[(3.5, 12.9 - i * 1.9, z - .12 * i), (0, 12.9 - i * 1.9, z - .12 * i - .15), (-3.5, 12.9 - i * 1.9, z - .12 * i)] for i in range(5)], mt, name='apron')
        self.belt(trim, y=12.3, h=1.0, infl=.72, knot='back', tails=2, tail_len=4)
        return self

    def cape(self, r='sumi', tint=None, length=14, ragged_=False, trim=None, pattern=None, infl=1.0):
        """肩から背へ落ちる外套（3節の揺れ）"""
        m, d = self.m, self.d
        q = self._r(r, tint)
        mt = cloth(q, fold=.8, drape=1) + (pattern or L())
        z = d['cd'] + infl
        for s in (1, -1):
            m['chest'].box((s * .3, 22.6, -d['cd'] - infl + .3), (s * (d['cw'] + .4), 23.95, z), mt, rot=(0, 0, s * -4), tint=tint, name='capeshoulder')
        n = 3
        pts = [(0, 24.2 - i * length / n, z + .2 + i * .35) for i in range(n + 1)]
        bs = m.chain('cape', 'chest', pts, 'cloth')
        for i, b in enumerate(bs):
            w0, w1 = d['cw'] + .6 + i * .7, d['cw'] + 1.3 + i * .7
            g = []
            for j in range(3):
                t = j / 2
                w = w0 + (w1 - w0) * t
                y = pts[i][1] + (pts[i + 1][1] - pts[i][1]) * t
                zz = pts[i][2] + (pts[i + 1][2] - pts[i][2]) * t
                g.append([(-w + 2 * w * k / 6, y, zz + (.28 if k % 2 else -.12) * (i + t) * .8 - abs(k - 3) * .18) for k in range(7)])
            l = mt
            if i == n - 1:
                l = mt + (hole(ragged(2.6, .8)) if ragged_ else hem(trim, .5) if trim else hem(None, .5))
            b.surface(g, l, tint=tint, name='cape')
        return self

    # ---- 首まわり ---------------------------------------------------------
    def scarf(self, r='shu', tint=None, tails=2, seg=5, length=14, width=3.0, ragged_=False, pattern=None, side=-1, r0=4.25, rise=0.0):
        """首巻き。後ろへ長く流れる（揺れ骨の鎖）。"""
        m = self.m
        q = self._r(r, tint)
        mt = cloth(q, fold=1.0, slant=.12, tone=.5) + (pattern or L())
        c = m['chest']
        # 首の周りに2段の重なり
        k = rise
        c.lathe([(r0 - .15, 25.9 + k), (r0 + .35, 25.6 + k), (r0 + .55, 24.8 + k * .5), (r0 + .2, 24.0), (r0 - .8, 23.6)], mt, center=(0, 0, .0), segs=16, square=.38, smooth=True, tint=tint, name='scarf')
        c.lathe([(r0 + .1, 24.75 + k * .5), (r0 + .75, 24.35), (r0 + .85, 23.5), (r0 + .1, 22.7), (r0 - 1.6, 22.5)], mt, center=(0, 0, -.1), segs=16, square=.30, smooth=True, tint=tint, name='scarf')
        z = r0 + .5
        x0 = side * 1.6
        c.cbox((x0, 23.7, z), (2.0, 1.9, 1.3), mt, rot=(10, 0, 14 * side), tint=tint, name='scarfknot')
        for t in range(tails):
            s = side if t == 0 else side * -.2
            L1 = length * (1 - .22 * t) / seg
            pts = [V(x0 + s * .5 + t * .5 * -side, 23.5 - i * L1 * .92, z + .35 + i * L1 * .30 + .25 * t) for i in range(seg + 1)]
            bs = m.chain('scarf' + 'ab'[t], 'chest', pts, 'scarf')
            for i, b in enumerate(bs):
                w0, w1 = (width * (.62 + .10 * i)) / 2, (width * (.62 + .10 * (i + 1))) / 2
                a, e = pts[i], pts[i + 1]
                g = []
                for k in range(3):
                    f = k / 2
                    p, w = a + (e - a) * f, w0 + (w1 - w0) * f
                    g.append([p + V(-w, 0, 0), p + V(0, 0, .22 * (1 if i % 2 else -1)), p + V(w, 0, 0)])
                l = mt + (hole(ragged(3.0, 1.0, 5 + t)) if ragged_ and i == seg - 1 else hem(None, .5) if i == seg - 1 else L())
                if ragged_ and i == seg - 2:
                    l = l + hole(lambda c: ~((noise(np.stack([c.X, c.Y, c.X * 0], -1), 1.1, 8 + t) > .80)))
                b.surface(g, l, tint=tint, name='scarftail')
        return self

    # ---- 脚 ---------------------------------------------------------------
    def leggings(self, r='hotai', kind='bandage', cord='shu', tint=None):
        """脚絆。kind='bandage'|'cloth'|'plate'"""
        m, g = self.m, self.d['leg'] / 2
        q = self._r(r, tint)
        mt = bandage(q) if kind == 'bandage' else cloth(q, fold=.4)
        m['shin_r'].taper((1.95 - g + .02, .95, -g), (1.95 + g, 5.0, g), mt, bottom=(.92, .92), tint=tint, name='kyahan')
        if cord:
            for y in (4.3, 1.75):
                k = 1.0 if y > 3 else .94
                m['shin_r'].box((1.95 - g * k - .08, y, -g * k - .08), (1.95 + g * k + .08, y + .42, g * k + .08), rope(cord, along='x', pitch=.9), name='cord')
        if kind == 'plate':
            for i in range(3):
                m['shin_r'].box((1.95 - 1.1 + .1 * i, 3.9 - i * 1.2, -g - .55 + .05 * i), (1.95 + 1.1 - .1 * i, 5.4 - i * 1.2, -g - .02), steel(seed=i, angle=75, period=5) + hem(None, .5, sides='b', delta=-.1, line=False), name='suneate')
        return self

    def tabi(self, r='sumi', sandal='wara', strap='kuro', bare=False, tint=None):
        """足袋（親指の割れ）と草鞋"""
        m, g = self.m, self.d['leg'] / 2
        b = self.foot_bone()
        q = self._r(r, tint)
        mt = skin(self.skin_r) if bare else cloth(q, fold=.3, tone=.52)
        x0, x1 = 1.95 - g + .22, 1.95 + g - .22
        b.box((x0, .35, -2.0), (x1, 1.75, 1.75), mt, tint=tint, name='foot')
        b.taper((x0 + .02, .35, -3.25), (x0 + 1.12, 1.25, -1.9), mt, bottom=(1, 1), top=(.9, .8), shift=(0, .15), tint=tint, name='toe')
        b.taper((x0 + 1.32, .35, -3.0), (x1 - .02, 1.2, -1.9), mt, bottom=(1, 1), top=(.92, .75), shift=(0, .2), tint=tint, name='toes')
        if sandal:
            b.box((x0 - .18, 0.0, -3.35), (x1 + .18, .42, 1.95), {'*': straw(sandal, axis='y', bind=1.5), 'd': straw(sandal, tone=.4, bind=1.5)}, name='waraji')
            c = rope(strap, along='x', pitch=.8) if strap in ('shu', 'washi', 'wara') else cloth(strap, fold=.2)
            b.box((x0 - .10, 1.45, -1.9), (x1 + .10, 1.80, 1.85), c, name='strap')
            b.box((x0 - .06, .40, -1.95), (x0 + .32 + g * 2 - .5, 1.60, -1.55), c, rot=(-24, 0, 0), name='strap')
        return self

    def geta(self, strap='shu', bare=True):
        """下駄"""
        m, g = self.m, self.d['leg'] / 2
        self.tabi('gofun', sandal=None, bare=bare)
        b = m['foot_r']
        x0, x1 = 1.95 - g + .1, 1.95 + g - .1
        for z in (-1.7, .7):
            b.box((x0, -.0, z - .3), (x1, .5, z + .35), wood(axis='x'), name='geta')
        b.box((x0 - .02, .22, -3.4), (x1 + .02, .62, 2.0), wood('ki', axis='x', tone=.6), name='geta')
        b.box((x0 - .05, 1.1, -1.7), (x1 + .05, 1.5, -1.2), rope(strap, along='x'), rot=(-20, 0, 0), name='hanao')
        return self
