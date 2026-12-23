"""人型の部品集。

    k = Kit('npc/homura_chunin')
    k.body('male', 'hada').hair('spiky', 'kuri').head('yuu', eye='daidai').garb('sumi').vest('enji').headband(emblem='homura').tabi()
    k.save()
部品は本人の右側だけに置き、finish() で左へ写す。左右で違う物（ポーチ・刀・巻物）は写した後に付く。
"""
from ..model import Model, V
from ..paint import *
from .body import BodyMixin
from .face import FACES, face_paint
from .gear import EMBLEMS, GearMixin
from .hair import HairMixin
from .wear import WearMixin, lapels


class Kit(BodyMixin, HairMixin, WearMixin, GearMixin):
    def __init__(self, path, density=2, seed=1, max_size=512):
        self.m = Model(path, density, seed, max_size).humanoid()
        self.late = []
        self.hair_r, self.hair_t, self.skin_r = 'sumi', None, 'hada'
        self._done = False

    def finish(self, **k):
        if not self._done:
            self.m.mirror()
            d = self.d
            self.m.collider('chest', (0, 22.2, .2), (0, 19, .2), d['cd'] + 1.0)
            self.m.collider('torso', (0, 17, .1), (0, 12.5, .1), d['cd'] + .7)
            for s, g in (('r', 1), ('l', -1)):
                self.m.collider('leg_' + s, (g * 1.9, 11, 0), (g * 1.9, 6.5, 0), d['leg'] / 2 + .2)
            for f in self.late:
                f()
            self._done = True
            if self.build == 'child':
                rescale(self.m, .72, .86)
            elif self.build == 'elder':
                stoop(self.m)
            self.m.finish(**k)
        return self.m

    def save(self, **k):
        self.finish()
        return self.m.save(**k)


def rescale(m, body, head):
    """体と頭の縮尺を変える（子供: 体を縮め、頭はあまり縮めない）。支点も一緒に動く。"""
    heads = {'head'}
    for n in m.order:
        if m.bones[n].parent in heads:
            heads.add(n)
    hp = m['head'].pivot.copy()
    f = {n: (lambda p: p * body) for n in m.order}
    for n in heads:
        f[n] = lambda p: hp * body + (p - hp) * head
    for n in m.order:
        b = m.bones[n]
        k = head if n in heads else body
        b.pivot = f[n](b.pivot)
        for e in b.elems:
            e.pivot = f[n](e.pivot)
            for p in e.patches:
                p.grid = f[n](p.grid)
                p.box = (f[n](p.box[0]), f[n](p.box[1]))
            if e.kind == 'cube':
                e.frm, e.to, e.inflate = f[n](e.frm), f[n](e.to), e.inflate * k
    for c in m.colliders:
        g = f[c['bone']]
        c['a'], c['b'], c['r'] = [round(float(v), 3) for v in g(V(c['a']))], [round(float(v), 3) for v in g(V(c['b']))], c['r'] * body
    for l in m.locators.values():
        l['pos'] = [round(float(v), 3) for v in f[l['bone']](V(l['pos']))]


def stoop(m, a=1.0):
    """腰の曲がった老人の立ち姿（束縛角）"""
    m['torso'].rot = m['torso'].rot + V(-9 * a, 0, 0)
    m['chest'].rot = m['chest'].rot + V(-11 * a, 0, 0)
    m['head'].rot = m['head'].rot + V(17 * a, 0, 0)
    for s in 'rl':
        m['arm_' + s].rot = m['arm_' + s].rot + V(16 * a, 0, 0)
