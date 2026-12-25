"""打ち込み木人。回る樫の胴に四本の腕、藁巻き・荒縄・鉄の輪・墨の筆跡。

    python3 tools/nk/content/mokujin.py [--sheet 出力.png] [--icon]

胴は骨 mi（Y軸まわりに回る）。腕 ude_1..4 は 右・前・左・後ろ の順で、右と左(1,3)が高く、前と後ろ(2,4)が低い。
手ごわさの札 fuda_1..3 は朱の一筆〜三筆。combat/clash/Mokujin と client/combat/clash/MokujinRenderer が動かす。"""
import math
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))
    from nk.content import mokujin
    mokujin.main(sys.argv[1:])
    raise SystemExit

import numpy as np

from .. import ASSETS
from ..model import Model
from ..paint import *

TOP, LOW = 35.0, 8.0


@layer
def used(c, amount=.5):
    """稽古で打たれた跡: 浅い凹みと、手の脂で黒ずんだ帯"""
    n = c.n3((1.1, .8, 1.1), 11, 2)
    c.tone[n > .70] -= .16 * amount
    c.relief(np.where(n > .72, -.5, 0) * amount)
    c.tone -= .10 * amount * np.exp(-((c.P[..., 1] - 22) / 5.5) ** 2)
    m = c.n3((3.2, .5, 3.2), 23)
    c.tone[m > .80] -= .12


@layer
def ink_marks(c):
    """胴に筆で書いた印。正面に大きな円相、背に縦の払い、肩に目盛りの横線"""
    a = np.degrees(np.arctan2(c.P[..., 0], -c.P[..., 2])) - 45      # 0=止まっている時の正面
    a = (a + 180) % 360 - 180
    y = c.P[..., 1]
    r = 4.6
    s = np.radians(a) * r
    rough = c.n3(2.6, 31, 2)
    for cx, cy, rad in ((0, 29.0, 2.15),):
        d = np.hypot(s - cx, y - cy)
        th = np.degrees(np.arctan2(y - cy, s - cx)) % 360
        w = .62 * (1 - .62 * ((th + 60) % 360) / 360)
        ring = (np.abs(d - rad) < w) & (((th + 60) % 360) < 330)
        c.fill('sumi', ring & (rough > .30), .30)
    back = np.where(a > 0, a - 180, a + 180)
    sb = np.radians(back) * r
    for k, (x0, w, y0, y1) in enumerate(((-1.7, .42, 27.6, 32.4), (0, .52, 26.8, 32.8), (1.7, .42, 27.6, 32.4))):
        t = (y1 - y) / (y1 - y0)
        m = (np.abs(sb - x0 + .25 * np.sin(t * 3)) < w * (1.15 - .7 * t)) & (t > 0) & (t < 1)
        c.fill('shu' if k == 1 else 'sumi', m & (rough > .26 + .3 * np.clip(t, 0, 1)), .38)
    # 腕の高さを示す細い線
    for yy in (25.2, 15.6):
        c.fill('sumi', (np.abs(y - yy) < .16) & (rough > .38), .34)


@layer
def straw(c, r='wara', tone=.5, pitch=.62):
    """藁束: 縦に流れる稈。ところどころ折れて飛び出す"""
    c.base(r, tone)
    q = (c.s + .18 * np.sin(c.t * .9)) / pitch
    f, i = q % 1, np.floor(q)
    c.tone += (.5 - np.abs(f - .5)) * .34 - .10
    c.tone[f < .16] -= .20
    n = noise(np.stack([i, i * 0 + 3, i * 0], -1), 1.9, 5)
    c.tone += (n - .5) * .34
    c.tone += (c.n3((3, 1.2, 3), 9) - .5) * .16
    c.relief((.5 - np.abs(f - .5)) * .8)


@layer
def rope(c, r='wara', tone=.5, pitch=1.0, along='x'):
    """縒り縄"""
    c.base(r, tone)
    u, v = (c.s, c.t) if along == 'x' else (c.t, c.s)
    f = ((u + v * .9) / pitch) % 1
    c.tone += (.5 - np.abs(f - .5)) * .5 - .16
    c.tone[f < .14] -= .22
    c.fine += np.where((c.si + c.ti) % 2 == 0, .02, -.02)
    c.edge = .5


@layer
def plate(c, n):
    """朱の筆を n 本引いた木札"""
    wood('hone', tone=.54, grain=.7)(c)
    if c.face in ('n', 's'):
        for k in range(n):
            y = c.hpx * (.5 + (k - (n - 1) / 2) * .26)
            x = c.X / max(c.wpx, .1)
            m = (np.abs(c.Y - y - .12 * np.sin(x * 4)) < .34 * (1.05 - .55 * x)) & (x > .16) & (x < .86)
            c.fill('shu', m, .5)


def OAK(tone=.5, grain=1.0, **k):
    return wood('ki', tone=tone, grain=grain, **k)


def ring_iron(tone=.42):
    return steel('tetsu', tone=tone, period=5, scratch=.8) + L(lambda c: c.fill('sabi', c.n3(1.7, 41, 2) > .70, .42))


def build(path='combat/uchikomi_mokujin', density=3):
    m = Model(path, density, seed=7)
    root = m.bone('root')
    dai = m.bone('dai', 'root')
    # 台: 十字に組んだ太い角材。ほぞと楔、角は手斧の面取り
    for i, (ang, y) in enumerate(((45, 0.0), (-45, 0.0))):
        r = (0, ang, 0)
        lift = .0 if i == 0 else .02
        dai.taper((-2.1, y, -11.5), (2.1, 3.6 + lift, 11.5), OAK(.42, axis='x') + used(.4), top=(.86, .97), rot=r, pivot=(0, 0, 0))
        for sz in (-1, 1):
            dai.taper((-1.5, 3.4, sz * 9.6 - 1.2), (1.5, 4.3, sz * 9.6 + 1.2), ring_iron(.4), top=(.8, .8), rot=r, pivot=(0, 0, 0))
            dai.lathe([(.1, 5.0), (.62, 4.8), (.7, 4.2)], steel('tetsu', tone=.5, period=3), center=(0, 0, 0), segs=6, rot=(0, 0, 0)).name = None
            e = dai.elems[-1]
            e.rot, e.pivot = np.array(r, float), np.zeros(3)
            for p in e.patches:
                p.grid[..., 2] += sz * 9.6
    dai.lathe([(4.2, 8.2), (5.6, 7.6), (6.1, 6.0), (6.3, 3.4)], OAK(.46) + used(.5), segs=12, caps=(True, False))
    dai.lathe([(5.95, 7.35), (6.35, 7.1), (6.5, 6.2), (6.25, 5.9)], ring_iron(), segs=14)
    dai.torus((0, 4.3, 0), 6.35, .62, rope('wara', .46, along='y'), axis='y', segs=16, ring=6, density=4)

    # 胴: 八角に削った樫の丸太。胸のあたりがわずかに太い
    mi = m.bone('mi', 'root', (0, 8, 0))
    prof = [(4.1, 35.0), (4.75, 34.2), (4.95, 31.0), (4.8, 26.0), (4.45, 20.0), (4.3, 14.0), (4.45, 8.3)]
    mi.lathe(prof, OAK(.60, 1.1) + used(.7) + ink_marks(), segs=10, smooth=False, caps=(OAK(.62, .5), False), density=4)
    # 鉄の輪
    for y, r in ((33.4, 4.95), (9.6, 4.55)):
        mi.lathe([(r - .05, y + .85), (r + .38, y + .7), (r + .38, y - .7), (r - .05, y - .85)], ring_iron(), segs=12, density=4)
        for k in range(4):
            a = math.radians(45 + 90 * k)
            mi.cbox((math.sin(a) * (r + .42), y, -math.cos(a) * (r + .42)), (.8, .8, .8), steel('tetsu', tone=.56, period=3), rot=(0, -math.degrees(a), 0))
    # 藁巻き: 打ち込む高さに厚く。上下を荒縄で三巻きに締める
    mi.lathe([(4.7, 24.0), (5.55, 23.5), (5.85, 21.5), (5.8, 19.0), (5.45, 17.2), (4.55, 16.7)], straw(tone=.52), segs=14, density=5)
    for y0, n in ((22.5, 3), (18.0, 2)):
        for k in range(n):
            mi.torus((0, y0 - k * .78, 0), 5.78 - .06 * k, .44, rope('wara', .40 + .05 * (k % 2), .8, along='y'), axis='y', segs=16, ring=5, density=4)
    # 藁の端のほつれ
    rng = np.random.RandomState(4)
    for k in range(20):
        a = math.radians(k * 18 + rng.uniform(-7, 7))
        up = k % 2 == 0
        y = 23.9 if up else 16.9
        r0, r1 = 5.0, 5.5 + rng.uniform(.2, 1.1)
        d = np.array([math.sin(a), 0, -math.cos(a)])
        mi.tube([d * r0 + [0, y, 0], d * r1 + [0, y + (1.2 if up else -1.5) * rng.uniform(.6, 1.2), 0]], [.16, .05], straw(tone=.6), segs=3, n=1, cap=False)
    # 結び目と垂れ（止まっている時に正面へ来る向き）
    C45 = math.sqrt(.5)

    def front(b, k0=0):
        for e in b.elems[k0:]:
            e.rot, e.pivot = np.array((e.rot[0], -45, 0), float), np.array((0, e.pivot[1], 0), float)
    kn = m.bone('musubi', 'mi', (6.2 * C45, 21.7, -6.2 * C45), dyn=dict(stiff=.10, damp=.86, grav=.6, drag=.7, limit=[70, 40, 60]))
    kn.lathe([(.2, 1.0), (.95, .5), (1.0, -.4), (.2, -.95)], rope('wara', .46, .7), center=(0, 21.7, -6.35), segs=8)
    for sx in (-1, 1):
        kn.tube([(sx * .3, 21.2, -6.5), (sx * 1.1, 19.4, -6.9), (sx * .9, 17.2, -6.7)], [.36, .34, .30], rope('wara', .46, .7, along='y'), segs=5, density=4)
        kn.lathe([(.3, 17.4), (.55, 16.6), (.7, 15.7)], straw(tone=.6, pitch=.3), center=(sx * .9, 0, -6.7), segs=6, density=5)

    front(kn)

    # 腕: 樫の棒。先に当て藁と縄、付け根に鉄の座金。わずかに反って、先ほど細い
    for k, (ang, y, tip) in enumerate(((90, 27.6, 1.6), (0, 14.2, -.6), (-90, 27.6, 1.6), (180, 14.2, -.6))):
        # ang: 正面から本人の右へ。束縛姿勢の骨は正面向きに作り、置いてから回す
        b = m.bone(f'ude_{k + 1}', 'mi', (0, y, 0))
        a = math.radians(ang)

        def turn(e):
            e.rot, e.pivot = np.array((0, -ang, 0), float), np.array((0, y, 0), float)
            return e
        path = [(0, y, -3.6), (0, y + tip * .1, -8.5), (0, y + tip * .55, -13.0), (0, y + tip, -17.0)]
        turn(b.tube(path, [1.55, 1.5, 1.36, 1.12], OAK(.58, 1.0, axis='y') + used(.5), segs=8, density=4))
        turn(b.lathe([(2.5, 4.4), (2.7, 4.9), (2.3, 5.6), (1.6, 5.9)][::-1], ring_iron(), center=(0, y, 0), axis='z', segs=10, density=4))
        # 当て藁
        turn(b.tube([(0, y + tip * .42, -11.4), (0, y + tip * .72, -14.2), (0, y + tip * .9, -16.2)], [1.5, 1.86, 1.62], straw(tone=.54, pitch=.5), segs=9, density=5))
        for z, t in ((-11.9, .46), (-12.7, .54), (-15.6, .84)):
            turn(b.torus((0, y + tip * t, z), 1.72, .32, rope('wara', .42, .7, along='y'), axis='z', segs=10, ring=5, density=4))
        turn(b.lathe([(.2, 17.5), (.95, 17.3), (1.14, 16.7), (1.1, 16.2)], ring_iron(.48), center=(0, y + tip * .98, 0), axis='z', segs=8, density=4))
        m.locator(f'te_{k + 1}', f'ude_{k + 1}', (math.sin(a) * 15.5, y + tip * .85, -math.cos(a) * 15.5))

    # 頂: 鉄の笠と、鈴を付けた注連縄
    mi.lathe([(.25, 37.6), (1.0, 37.0), (3.6, 36.0), (4.7, 35.2), (4.5, 34.8)], ring_iron(.44), segs=12, density=4)
    mi.torus((0, 37.5, 0), .95, .28, steel('tetsu', tone=.5, period=3), axis='x', segs=10, ring=5, density=4)
    mi.torus((0, 31.9, 0), 5.15, .52, rope('wara', .56, .9, along='y'), axis='y', segs=18, ring=6, density=4)
    for k in range(4):
        a = math.radians(20 + 90 * k)
        d = np.array([math.sin(a), 0, -math.cos(a)])
        s = np.array([math.cos(a), 0, math.sin(a)])
        p = d * 5.75 + [0, 31.6, 0]
        b = m.bone(f'shide_{k + 1}', 'mi', p, dyn=dict(stiff=.05, damp=.86, grav=.5, drag=.95, limit=[85, 30, 60], wind=1.6))
        # 稲妻に折った紙垂
        for j in range(3):
            c = p + [0, -.9 - j * 1.45, 0] + s * (.55 if j % 2 else -.15)
            b.plane(c - s * .72 + [0, .8, 0], c + s * .72 + [0, .8, 0], c - s * .72 + [0, -.8, 0], paper(tone=.6), density=5)

    # 手ごわさの札。胴の脇の釘に下がる
    f = m.bone('fuda', 'mi', (5.2 * C45, 26.2, -5.2 * C45), dyn=dict(stiff=.12, damp=.86, grav=.7, drag=.6, limit=[50, 20, 60]))
    f.tube([(-.9, 24.8, -6.1), (0, 26.2, -5.05), (.9, 24.8, -6.1)], .13, rope('shu', .5, .5), segs=4, n=4)
    front(f)
    for n in (1, 2, 3):
        b = m.bone(f'fuda_{n}', 'fuda', (5.2 * C45, 26.2, -5.2 * C45))
        b.taper((-1.45, 22.5, -6.5), (1.45, 25.2, -5.95), plate(n), top=(.8, 1), density=6)
        front(b)
    return m


@layer
def paper(c, tone=.6):
    c.base('washi', tone)
    c.tone += (c.n3(1.5, 3, 2) - .5) * .12
    c.edge = .5


DISPLAY = {'firstperson_righthand': dict(pos=[-1.0, -2.0, .4], rot=[4, 30, 0], scale=.19), 'thirdperson_righthand': dict(pos=[0, -3.0, -1.2], rot=[60, 0, 0], scale=.30),
           'ground': dict(pos=[0, 2, 0], rot=[0, 0, 0], scale=.7, fit=True), 'fixed': dict(pos=[0, 0, 0], rot=[0, 20, 0], scale=1.0, fit=True), 'gui': 'flat'}


def main(argv):
    import json
    from ..render import Cam, Mesh, bounds, grid, render
    from PIL import Image
    m = build()
    m.finish(verbose=True)
    m.validate()
    m.save()
    it = build('item/uchikomi_mokujin', 2)
    it.finish(verbose=False)
    it.save()
    json.dump(DISPLAY, open(f'{ASSETS}/nk_models/item/uchikomi_mokujin.display.json', 'w'))
    me = Mesh(m)
    off = [i for i, n in enumerate(me.names) if n in ('fuda_2', 'fuda_3')]
    me.P[np.isin(me.bi, off)] = 0
    pose = {'mi': dict(rot=(0, 45, 0))}
    if '--sheet' in argv:
        out = argv[argv.index('--sheet') + 1]
        d = lambda y, p=10, di=92, t=(0, 18, 0), s=(420, 560): render([(me, pose)], Cam(y, p, di, np.array(t, float), 34), s)
        grid([d(0), d(30, 14), d(120), d(200, 24), d(20, 4, 44, (0, 25, 0)), d(35, 30, 46, (0, 6, 0))], 3).save(out)
    if '--icon' in argv:
        W = 384
        a = [np.asarray(render([(me, pose)], Cam(24, 16, 90, np.array((0, 18.6, 0.)), 30), (W, W), ss=2, ground=False, bg=bg).convert('RGB'), float) for bg in ((255, 255, 255), (0, 0, 0))]
        al = 1 - np.clip((a[0] - a[1]).mean(-1) / 255, 0, 1)
        rgb = np.where(al[..., None] > .02, a[1] / np.maximum(al[..., None], .02), 0).clip(0, 255)
        im = Image.fromarray(np.dstack([rgb, al * 255]).astype('uint8'), 'RGBA').resize((64, 64), Image.LANCZOS)
        im.save(f'{ASSETS}/textures/item/uchikomi_mokujin.png')
        im.resize((256, 256), Image.NEAREST).save('/tmp/claude-0/s/128759034667/scratchpad/work/p-hajiki/icon.png')
