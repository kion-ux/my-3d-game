"""体・腕・顔の土台。"""
import numpy as np

from ..model import Model, V
from ..paint import *
from .face import face_paint

BUILDS = {  # 胸の半幅, 胸の半奥行, 腰の半幅, 腕の太さ, 脚の太さ
    'male': dict(cw=4.0, cd=2.0, ww=3.7, arm=3.8, leg=3.7),
    'female': dict(cw=3.6, cd=1.85, ww=3.05, arm=3.2, leg=3.4, bust=.9),
    'slim': dict(cw=3.7, cd=1.85, ww=3.3, arm=3.3, leg=3.5),
    'burly': dict(cw=4.9, cd=2.6, ww=4.5, arm=4.6, leg=4.1),
    'elder': dict(cw=3.7, cd=1.9, ww=3.5, arm=3.3, leg=3.5),
    'child': dict(cw=3.7, cd=1.9, ww=3.5, arm=3.5, leg=3.6),
}


class BodyMixin:
    def body(self, build='male', skin_r='hada', gloves=None, neck=True):
        """素体と手。衣装で完全に隠れる面は仕上げで自動的に消える。"""
        self.build, self.d, self.skin_r = build, dict(BUILDS[build]), skin_r
        m, d = self.m, self.d
        sk = skin(skin_r)
        c, t = m['chest'], m['torso']
        c.box((-d['cw'], 18, -d['cd']), (d['cw'], 24, d['cd']), skin(skin_r, muscle=.6), name='chest')
        t.box((-d['ww'], 11.6, -d['cd'] + .15), (d['ww'], 18.4, d['cd'] - .15), skin(skin_r, muscle=.5), name='belly')
        if d.get('bust'):
            c.taper((-d['cw'] + .5, 19.2, -d['cd'] - d['bust']), (d['cw'] - .5, 22.4, -d['cd'] + .2), sk, top=(.92, .45), shift=(0, .35), name='bust')
        if neck:
            c.box((-1.7, 23.4, -1.6), (1.7, 25.2, 1.7), sk, name='neck')
        a = d['arm'] / 2
        x = 6 if build not in ('female', 'slim', 'elder', 'child') else 5.8
        if build == 'burly':
            x = 6.7
        self.ax = x
        m['arm_r'].box((x - a, 18, -a), (x + a, 24, a), skin(skin_r, muscle=.7), name='upperarm')
        m['forearm_r'].box((x - a + .1, 14.9, -a + .1), (x + a - .1, 18.05, a - .1), skin(skin_r, muscle=.5), name='forearm')
        m['forearm_r'].box((x - a + .3, 17.9, -a + .3), (x + a - .3, 19.45, a - .3), sk, name='elbow')
        g = d['leg'] / 2
        m['leg_r'].box((1.95 - g, 5.8, -g), (1.95 + g, 12.2, g), sk, name='thigh')
        m['shin_r'].taper((1.95 - g + .12, .9, -g + .12), (1.95 + g - .12, 6.05, g - .12), sk, bottom=(.78, .78), name='shin')
        m['shin_r'].box((1.95 - g + .3, 5.9, -g + .3), (1.95 + g - .3, 7.25, g - .3), sk, name='knee')
        self.foot_bone()
        self.hand(gloves or sk)
        return self

    def foot_bone(self):
        if 'foot_r' not in self.m:
            self.m.bone('foot_r', 'shin_r', (1.95, 1.3, .3))
        return self.m['foot_r']

    def hand(self, mat):
        """腕の先。バニラと同じく箱のまま（指は作らない）。手甲・手袋はこの箱に重ねる"""
        a, x, h = self.d['arm'] / 2, self.ax, self.m['hand_r']
        h.pivot = V(6, 15, 0)
        h.box((x - a + .1, 12.0, -a + .1), (x + a - .1, 15.35, a - .1), mat, name='hand')
        return self

    def head(self, kind='yuu', eye='kohaku', brow=None, ears=True, nose=False, **face):
        """頭。kind は face.FACES の名前。"""
        self.brow = brow
        f = face_paint(kind, eye, brow or getattr(self, 'hair_r', 'sumi'), self.skin_r, **face)
        m = skin(self.skin_r) + f
        b = self.m['head']
        b.box((-4, 24, -4), (4, 32, 4), m, density={'n': 4, '*': 2}, name='skull')
        if ears:
            for s in (1, -1):
                b.box((s * 3.95, 27.0, -.5), (s * 4.48, 28.9, .75), skin(self.skin_r), name='ear')
        if nose:
            b.taper((-.55, 25.9, -4.55), (.55, 27.6, -3.9), skin(self.skin_r), top=(.6, .4), shift=(0, .2), name='nose')
        self.m.locator('mouth', 'head', (0, 25.3, -4.3))
        self.m.locator('eye_r', 'head', (1.75, 27.4, -4.1))
        self.m.locator('eye_l', 'head', (-1.75, 27.4, -4.1))
        return self
