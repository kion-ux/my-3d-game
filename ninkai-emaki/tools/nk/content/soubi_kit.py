"""装備(防具・面・羽織・銘刀)の立体の土台。

    python3 tools/nk/content/soubi.py                      # 全部を書き出す
    python3 tools/nk/content/soubi.py kurogane --sheet a.png   # 名の頭で選び、人形に着せて並べる
    python3 tools/nk/content/soubi.py shinobi --sheet a.png --pose ninja_run:4 --yaws 30,150

品は @wear('名前') を付けた関数 f(k)。k は SoubiKit（バニラの体と同じ寸法）で、右半身だけ置けば左へ写る。
書き出し先は nk_models/wear/soubi/<名前>.json。体に付ける骨は人型の名前（FORMATS §2）。

厚み(px)の決まり: 肌着 .30 → 上衣 .36 → 鎖 .46 → 革・仏胴 .60 → 胴丸 .74 → 陣羽織 .98。
プレイヤーのスキンには 0.25 の重ね着(袖・上着)があるので、腕と胴の物は必ず .30 より外へ置く。
一人称では腕の骨(arm_r forearm_r hand_r とその子)だけが映る。視界をふさぐ肩の物は、名前が sode で始まる骨へ置く（一人称では描かない）。
"""
import json
import math
import os
import sys

import numpy as np

from .. import ASSETS
from .. import paint as P
from ..kit import Kit
from ..mathx import skeleton
from ..model import Model, V
from ..paint import *

# 染める布。絵は灰で描き、色は着る時に掛ける。影は青紫へ、明は黄へ少し寄せてあるので、どの染料でも階調が濁らない
P.PALETTE['some'] = (0x47495E, 0x858A9C, 0xFFFBF0)
P.PALETTE['itozome'] = (0x6E6478, 0xC4BEC0, 0xFFFFF6)      # 染める紐（威糸）
P.PALETTE['kurourushi'] = (0x0E0D14, 0x23222C, 0x565766)     # 黒漆
P.PALETTE['kurogane'] = (0x1C1F28, 0x3E434E, 0x8D96A4)     # 黒鉄
P.PALETTE['hagane'] = (0x343A46, 0x77808C, 0xCBD3DA)       # 磨いた鋼
P.PALETTE['shoujouhi'] = (0x5E1420, 0xB4322A, 0xE8745A)    # 猩々緋
P.PALETTE['nuregarasu'] = (0x0D1020, 0x1E2438, 0x46527A)   # 濡羽色
P.PALETTE['kogecha'] = (0x24140F, 0x4A2E20, 0x86583A)      # 焦茶の革
P.PALETTE['kinran'] = (0x5E3A16, 0xA9792F, 0xE8C46E)       # 金襴

DYES = {'cloth': 0x5A6E9E, 'ito': 0x3E8463}     # 下見の色（ゲームでは染めた色）

ITEMS = {}
ICON = False      # 品の絵(tools/items/soubi_art.py)を撮る時だけ True。布の物理が描く所も立体で作る


def wear(name, **info):
    def deco(f):
        ITEMS[name] = dict(fn=f, **info)
        return f
    return deco


class SoubiKit(Kit):
    def __init__(self, name, density=3, seed=1, max_size=512):
        super().__init__('wear/soubi/' + name, density, seed, max_size)
        self.build, self.ax = 'npc', 6
        self.d = dict(cw=4.0, cd=2.0, ww=3.9, arm=4.0, leg=3.9)
        self.m.tints.update(DYES)
        self.nomirror, self.uchi_done = False, {}

    def finish(self, **k):
        if not self._done:
            if not self.nomirror:
                self.m.mirror()
            for f in self.late:
                f()
            self._done = True
            self.m.finish(**k)
            prune(self.m)
        return self.m

    def foot_bone(self):
        """体の側の足首の支点に合わせる（Rig.java の foot_r）"""
        if 'foot_r' not in self.m:
            self.m.bone('foot_r', 'shin_r', (1.9, 2, 0))
        return self.m['foot_r']

    def tabi(self, r='sumi', *a, tint=None, **k):
        super().tabi(r, *a, tint=tint, **k)
        self.uchi('foot_r', .05, 1.9, cloth(r, fold=.4), tint)

    # ---- よく使う形 -----------------------------------------------------
    def wrap(self, bone, y0, y1, mat, infl=.4, **k):
        """腕・脚・胴・頭をひと巻きする帯。infl は太さの足し前(x,z)だけで、丈は変えない。脚は内側を左右で触れない所で止める"""
        x0, x1, z = SPAN[bone]
        lo = x0 - infl if not bone.startswith(('leg', 'shin', 'foot')) else .03 + .012 * (round(infl * 50) % 5)
        self.uchi(bone, y0, y1, mat, k.get('tint'))
        return self.m[bone].box((lo, y0, -z - infl), (x1 + infl, y1, z + infl), mat, **k)

    def uchi(self, bone, y0, y1, mat, tint=None):
        """内もも。スキンの脚とその重ね着(0.25)は左右の境を越えて出るので、脚を開いた時に肌が見えないよう薄い一枚で覆う。閉じている間は反対の脚の中に隠れる"""
        if not bone.startswith(('leg', 'shin', 'foot')) or y1 - y0 < .9:
            return
        done = self.uchi_done.setdefault(bone, [])
        for a, b in done:
            if a <= y0 < b:
                y0 = b
            if a < y1 <= b:
                y1 = a
        if y1 - y0 < .3:
            return
        done.append((y0, y1))
        self.m[bone].box((-.31, y0, -2.27), (.2, y1, 2.27), mat, faces='nsw', occlude=False, tint=tint, name='uchi')

    def puff(self, bone, y0, y1, mat, infl=.4, top=(1, 1), bottom=(1, 1), faces='nsewud', **k):
        """上下で太さの違う筒（袖・袴）。infl は太さの足し前(x,z)だけで、丈は変えない"""
        x0, x1, z = SPAN[bone]
        leg = bone.startswith(('leg', 'shin', 'foot'))
        if faces == 'nsewud':
            self.uchi(bone, y0, y1, mat, k.get('tint'))
        return self.m[bone].taper((x0 - infl, y0, -z - infl), (x1 + infl, y1, z + infl), mat, top=top, bottom=bottom, faces=faces, minx=.03 + .012 * (round(infl * 50 + y0) % 5) if leg else None, **k)

    def oval(self, bone, rows, mat, segs=16, square=.4, center=(0, 0), arc=(0, 360), wave=0.0, waves=5, two_sided=True, **k):
        """平たい輪の重なり（襟巻・肩覆い・錣・菅の裾）。rows=[(半幅x, 半奥行z, 高さ)…] を上から下へ。wave=裾の波の深さ"""
        ang = np.radians(np.linspace(arc[0], arc[1], segs + 1))
        q, g = 2 + 10 * square, []
        for i, (rx, rz, y) in enumerate(rows):
            row = []
            for t in ang:
                x, z = -math.sin(t), -math.cos(t)
                f = (abs(x) ** q + abs(z) ** q) ** (-1 / q) if square else 1
                w = wave * i / max(1, len(rows) - 1) * math.cos(t * waves)
                row.append((center[0] + x * f * (rx + w), y - abs(w) * .3, center[1] + z * f * (rz + w)))
            g.append(row)
        return self.m[bone].surface(g, mat, smooth=k.pop('smooth', False), two_sided=two_sided, **k)

    def tails(self, name, parent, top, step, n, w, mat, dyn='scarf', tint=None, end=None, side=(1, 0, 0), grow=.06):
        """垂れる布の端。骨 n 本の鎖。step=1本ぶんの向き、w=幅の半分"""
        pts = [V(top) + V(step) * i for i in range(n + 1)]
        sd = V(side)
        bs = self.m.chain(name, parent, pts, dyn)
        for i, b in enumerate(bs):
            a, e = w * (1 + grow * i), w * (1 + grow * (i + 1))
            mt = mat + (end or hem(None, .5) if i == n - 1 else L())
            b.surface([[pts[i] - sd * a, pts[i] + sd * a], [pts[i + 1] - sd * e, pts[i + 1] + sd * e]], mt, smooth=False, tint=tint, name=name)
        return bs

    def tassel(self, name, parent, at, length=2.6, r=.42, mat='shu', cap='kin', tint=None, cord=1.4):
        """房。紐・玉・糸の束"""
        p = V(at)
        b = self.m.bone(name + '_1', parent, p, dyn='tassel')
        q = 'itozome' if tint else mat
        b.tube([p, p + V(0, -cord, 0)], .16, rope(q, pitch=.8), segs=4, n=1, smooth=False, tint=tint, name=name)
        b.lathe([(.18, .3), (r * .95, .05), (r * .95, -.35), (r * .6, -.6)], steel(cap, period=2), center=p + V(0, -cord, 0), segs=6, smooth=False, name=name)
        b.lathe([(r * .7, -.5), (r * 1.15, -length * .45), (r * 1.35, -length)], hair(q, tone=.5, flow=.05), center=p + V(0, -cord, 0), segs=6, smooth=False, tint=tint, name=name)
        b.lathe([(r * 1.35, -length), (.05, -length + .15)], hair(q, tone=.3), center=p + V(0, -cord, 0), segs=6, smooth=False, tint=tint, name=name)
        return b


SPAN = {'head': (-4, 4, 4), 'chest': (-4, 4, 2), 'torso': (-3.95, 3.95, 1.97), 'hips': (-3.9, 3.9, 2)}
for _s in 'r':
    SPAN['arm_' + _s] = SPAN['forearm_' + _s] = SPAN['hand_' + _s] = (4, 8, 2)
    SPAN['leg_' + _s] = SPAN['shin_' + _s] = SPAN['foot_' + _s] = (0, 3.9, 2)


def prune(m):
    """面の無い骨を捨てる（体の骨は体の側にある）。揺れ骨の親と、当たりの骨は残す"""
    keep = {l['bone'] for l in m.locators.values()} | {c['bone'] for c in m.colliders}
    for n in m.order:
        if any(not p.hidden for e in m.bones[n].elems for p in e.patches):
            while n:
                keep.add(n)
                n = m.bones[n].parent
    m.order = [n for n in m.order if n in keep]
    for n in list(m.bones):
        if n not in keep:
            del m.bones[n]


# ---- 塗り -------------------------------------------------------------------
@layer
def mail(c, r='tetsu', back='kuro', tone=.52, shine=.18):
    """鎖。輪を互い違いに編む。1段ごとに輪の傾きが返る"""
    c.base(back, .36)
    a, b = c.si, c.ti
    row = b // 2
    x = (a + row * 2) % 4
    ring = ((x < 3) & (b % 2 == 0)) | ((x % 2 == 0) & (x < 3) & (b % 2 == 1))
    c.fill(r, ring, tone)
    c.tone[ring & (b % 2 == 0) & (x == (row % 2))] += .17
    c.tone[ring & (b % 2 == 1)] -= .06
    v = (c.s * .55 + c.t * .25) % 6 / 6
    c.tone[ring] += (shine * np.interp(v, [0, .3, .42, .55, 1], [-.5, .3, 1, .1, -.5]))[ring]
    c.tone[ring] += ((c.n3(.6, 9, 2) - .5) * .28)[ring]
    c.edge = .15


@layer
def sashiko(c, step=2.0, d=.16):
    """刺し子。細かな点線の菱"""
    k = max(3, int(round(step * c.dens)))
    a, b = (c.si + c.ti) % k, (c.si - c.ti) % k
    m = ((a == 0) | (b == 0)) & (c.si % 3 != 0)
    c.tone[m] += d


@layer
def brocade(c, r='kinran', ground='kurourushi', scale=1.0, tone=.52):
    """金襴。雲と七宝を織り出した裂"""
    c.base(ground, .5)
    k = int(8 * scale)
    x, y = c.si % (2 * k), c.ti % (2 * k)
    d1 = np.hypot((x - k + .5) / k, (y - k + .5) / k)
    d2 = np.hypot((x + .5 - np.where(x < k, 0, 2 * k)) / k, (y + .5 - np.where(y < k, 0, 2 * k)) / k)
    m = (np.abs(d1 - .92) < .13) | (np.abs(d2 - .92) < .13) | (d1 < .24) | (d2 < .24)
    c.fill(r, m, tone)
    c.tone[m] += ((c.si + c.ti) % 2 * .16)[m]
    c.fine += np.where((c.si + c.ti) % 2 == 0, .02, -.02)


@layer
def worn(c, r='hagane', amount=.5, seed=0):
    """角の塗りが剥げて地金が出た跡"""
    if min(c.w, c.h) < 4:
        return
    e = np.minimum(np.minimum(c.ix, c.w - 1 - c.ix), np.minimum(c.iy, c.h - 1 - c.iy))
    n = c.n3(1.7, seed + 17, 2)
    c.fill(r, (e == 0) & (n > .74 - .22 * amount), .42)
    c.fill(r, (e == 1) & (n > .84 - .18 * amount), .30)


@layer
def pleat(c, step=1.6, d=.16, dark=.24):
    """袴の襞。一方へ倒した折り目"""
    f = ((c.s + 40) / step) % 1
    c.tone += np.interp(f, [0, .12, .75, 1], [-dark, d * .4, d * .1, -d])


# ---- 書き出しと下見 ---------------------------------------------------------
CONTENT = ('soubi_yoroi', 'soubi_jinbaori', 'soubi_men', 'soubi_kasa', 'soubi_haori', 'soubi_ken')


def load():
    import importlib
    if not ITEMS:
        for n in CONTENT:
            if os.path.exists(os.path.join(os.path.dirname(__file__), n + '.py')):
                importlib.import_module('nk.content.' + n)
    return ITEMS


def build(name, extra=None):
    d = load()[name]
    k = SoubiKit(name, d.get('density', 3), d.get('seed', 1), d.get('max_size', 512))
    d['fn'](k)
    if extra:
        extra(k)
    return k.finish()


def doll(slim=False):
    """着せて見るための、下着だけの人形"""
    m = Model('doll', 2, 3).humanoid()
    sk, sh = skin('hada', muscle=.4), cloth('hai', fold=.4)

    def face(c):
        if c.face != 'n':
            return
        X, Y = np.abs(c.s), c.P[..., 1]
        c.put('#f6f2ec', (np.abs(X - 1.9) < 1.0) & (np.abs(Y - 27.4) < .55))
        c.put('#2a2026', (np.abs(X - 1.6) < .5) & (np.abs(Y - 27.4) < .55))
        c.fill('sumi', (np.abs(X - 1.9) < 1.1) & (np.abs(Y - 28.75) < .25), .4)
        c.tone[(X < 1.1) & (np.abs(Y - 25.2) < .25)] -= .22
    a = 1.5 if slim else 2
    m['head'].box((-4, 24, -4), (4, 32, 4), skin('hada') + L(face), name='head')
    m['head'].box((-4, 28.6, -4), (4, 32, 4), {'n': hair('kuri') + hole(lambda c: c.hpx - c.Y > 1.0 + .8 * ((c.ix // 3) % 2)), 'd': None, '*': hair('kuri')}, inflate=.3, name='hair')
    m['head'].box((-4, 25.4, -1), (4, 28.7, 4), {'n': None, 'u': None, '*': hair('kuri')}, inflate=.3, name='hair')
    m['chest'].box((-4, 18, -2), (4, 24, 2), sh, name='b')
    m['torso'].box((-4, 12, -2), (4, 18, 2), sh, name='b')
    m['arm_r'].box((4, 18, -2), (4 + 2 * a, 24, 2), sh, name='b')
    m['forearm_r'].box((4, 12, -2), (4 + 2 * a, 18, 2), sk, name='b')
    m['leg_r'].box((0, 6, -2), (3.9, 12, 2), cloth('nezu', fold=.4), name='b')
    m['shin_r'].box((0, 0, -2), (3.9, 6, 2), cloth('nezu', fold=.4), name='b')
    m.mirror()
    m.finish(verbose=False)
    return m


def pose_of(clip):
    from .people import pose_of as f
    n, _, t = clip.partition(':')
    return f(n, float(t or 0))


def export(names):
    for n in names:
        m = build(n)
        m.save()
        js = os.path.join(ASSETS, 'nk_models', m.path + '.json')
        # 着る物の絵は tint の下見の色を持たない
        o = json.load(open(js, encoding='utf-8'))
        o.pop('tints', None)
        with open(js, 'w', encoding='utf-8') as f:
            f.write(json.dumps(o, ensure_ascii=False, separators=(',', ':')).replace('{"name"', '\n{"name"'))
        if 'after' in ITEMS[n]:
            ITEMS[n]['after'](m)


def picture(sets, path, yaws=(25, 90, 180, 330), size=(330, 460), pose=None, close=None, dolls=True, cols=None, tints=None, dark=1.0):
    """sets = [[名前…]…] を人形に着せて並べる"""
    from ..render import Cam, Mesh, grid, label, render
    body = Mesh(doll())
    ims, cache = [], {}
    for s in sets:
        ms = [body] if dolls else []
        for n in s:
            if n not in cache:
                cache[n] = Mesh(build(n))
            ms.append(cache[n])
        for y in yaws:
            cam = Cam(y, close[2] if close and len(close) > 2 else 7, close[1], (0, close[0], 0), 34) if close else Cam(y, 8, 68, (0, 17.0, 0), 36)
            ims.append(label(render([(m, pose) for m in ms], cam, size, tints=tints, dark=dark), '+'.join(s)[:44]))
    return grid(ims, cols or len(yaws), path)


SETS = {'shinobi': ('shinobi_hood', 'shinobi_top', 'shinobi_hakama', 'shinobi_tabi'), 'kusari': ('kusari_hood', 'kusari_top', 'kusari_hakama', 'kusari_tabi'),
        'kurogane': ('kurogane_kabuto', 'kurogane_doumaru', 'kurogane_haidate', 'kurogane_suneate'), 'jounin': ('jounin_hachigane', 'jounin_jinbaori', 'jounin_hakama', 'jounin_tabi')}


def main(a):
    load()

    def opt(k, d=None):
        if k in a:
            i = a.index(k)
            v = a[i + 1]
            del a[i:i + 2]
            return v
        return d
    sheet, yaws, pose, close, cols, size = opt('--sheet'), opt('--yaws'), opt('--pose'), opt('--close'), opt('--cols'), opt('--size')
    tints, dark = opt('--tint'), opt('--dark')
    alone = '--alone' in a
    a = [x for x in a if x != '--alone']
    if sheet:
        sets = [[q for q in SETS[n] if q in ITEMS] if n in SETS else n.split('+') for n in a]
        picture(sets, sheet, tuple(float(v) for v in yaws.split(',')) if yaws else (25, 90, 180, 330), tuple(int(v) for v in size.split('x')) if size else (330, 460),
                pose_of(pose) if pose else None, tuple(float(v) for v in close.split(',')) if close else None, not alone, int(cols) if cols else None,
                {k: int(v, 16) for k, v in (p.split('=') for p in tints.split(','))} if tints else None, float(dark or 1))
        return
    export([n for n in ITEMS if not a or any(n.startswith(x) for x in a)])
