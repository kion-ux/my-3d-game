"""墨で描いた生き物（墨染流）。外の線は引かず、薄墨のにじみ・掠れた毛先・一筆ずつの縞で形を見せる。

    tools/dev/heavy.sh python3 tools/nk/content/fx_sumi.py [--view 出力先 [--quick]]

固有の色を持つ絵なので、術では FxModel#plain で描く。縞は骨 shima<順>[ab]_(r|l) に分けてあり、順に見せれば「描かれていく」。
原点は足元の中央、頭は -Z。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import render as R
from nk.content.fx_beasts import Moves, both, rai_step
from nk.fxkit import *
from nk.mathx import bezier, noise, norm, smoothstep
from nk.model import Model, V
from nk.paint import layer

KAMI = (0x958D84, 0xEDE5D6, 0xFFFDF6)        # 塗り残した紙
USU = (0x302D37, 0x77717A, 0xBDB4AC)         # 薄墨
KOI = (0x050409, 0x131118, 0x4C4856)         # 濃墨
SHU = (0x4E0C10, 0xB02A1C, 0xE8694A)         # 朱（口の中だけ）


# ---------------------------------------------------------------- 塗り
@layer
def kegawa(c, up=.30, flow=(0, -.25, 1), dark=0.0):
    """背は薄墨、腹は紙のまま。境はにじんで止まり、縁に墨が溜まる（水墨の「たらし込み」）"""
    c.base(KAMI, .56)
    f = norm(V(flow))
    s = c.P @ norm(np.cross(f, V(0, 1, 0) if abs(f[1]) < .8 else V(1, 0, 0)))
    t = c.P @ f
    side = c.P @ np.cross(norm(np.cross(f, V(.3, 1, 0))), f)
    big = noise(c.P * .17, 1, 5) - .5
    hair = noise(np.stack([s * 1.5, side * 1.5, t * .16], -1), 1, 9) - .5
    fine = noise(np.stack([s * 3.4, side * 3.4, t * .30], -1), 1, 12) - .5
    c.tone += hair * .12 + fine * .06
    ny = c.WN[..., 1]
    w = ny * .70 + big * 1.15 + hair * .50 + dark
    k = w - up
    wash = k > 0
    c.fill(USU, wash, None)
    c.tone = np.where(wash, .84 - np.clip(k, 0, 1) * .80 + fine * .12, c.tone)
    # にじみの縁: 墨が溜まった濃い線と、外へ広がる水
    c.tone[(k > 0) & (k < .06)] -= .26
    c.tone[(k <= 0) & (k > -.12)] -= .15
    # いちばん濃い所は、背筋に置いた太い一筆。毛の向きに掠れる
    koi = ny * .9 + big * .5 + hair * 1.1 + fine * .7 + dark - 1.02
    c.fill(KOI, koi > 0, None)
    c.tone = np.where(koi > 0, .20 + np.clip(.3 - koi, 0, .3) * 1.2 + fine * .4, c.tone)
    c.edge, c.ao = 0, .55


def fude(t0=0.0, t1=1.0, dry=.55, r=KOI, split=.35, k=1.0):
    """一筆。U=幅 V=運び。t0..t1=この面が筆の運びのどこか。終わりへ向かって毛の筋が割れて掠れる"""
    @layer
    def f(c):
        c.base(r, .34)
        x = np.abs(c.U * 2 - 1)
        t = t0 + (t1 - t0) * c.V
        a = noise(np.stack([c.P[..., 2] * 1.9 * k, c.P[..., 0] * .5, c.P[..., 1] * .16], -1), 1, 21)
        b = noise(np.stack([c.P[..., 2] * 4.2 * k, c.P[..., 0] * .7, c.P[..., 1] * .34], -1), 1, 25)
        w = noise(c.P * .8, 1, 31)
        lim = .93 - .20 * (w - .3) - .16 * b
        gone = x > lim
        gone |= (a * .6 + b * .4) < (np.clip((t - split) / (1 - split), 0, 1) ** 1.3) * dry
        c.a[gone] = 0
        c.tone += (a - .5) * .34 + .20 * np.clip(t - .3, 0, 1) + np.where(x > lim - .14, -.10, 0)
        c.edge, c.ao = 0, .3
    return f()


def hosaki(tone=.36, r=KOI, tipc=None, dry=.8, n=5):
    """掠れた毛先の房（面）。根元は詰まり、先は筋に割れて消える"""
    @layer
    def f(c):
        c.base(r, tone)
        x, t = c.U, c.V
        q = noise(np.stack([x * n, t * .55, x * 0 + c.seed % 97], -1), 1.6, 3)
        z = noise(np.stack([x * n * 2.6, t * .8, x * 0 + c.seed % 89], -1), 1.6, 5)
        m = q * .62 + z * .38
        c.a[m < np.clip((t - .12) / .88, 0, 1) ** 1.15 * dry] = 0
        if tipc is not None:
            c.fill(tipc, t > .45 + (q - .5) * .9, None)
        c.tone += (m - .5) * .5
        c.edge, c.ao = 0, .2
    return f()


@layer
def namida(c):
    """目の縁・鼻・爪の根など、墨を含ませて置いた所"""
    c.base(KOI, .26)
    c.tone += (noise(c.P * 1.1, 1, 3) - .5) * .3
    c.edge, c.ao = 0, .2


@layer
def shiro(c, t=.80):
    c.base(KAMI, t)
    c.tone += (noise(c.P * .9, 1, 8) - .5) * .12
    c.edge, c.ao = 0, .25


def me_mat():
    """塗り残した白い目。瞳は小さな墨の点、上のまぶたは一筆"""
    @layer
    def f(c):
        x, y = c.U * 2 - 1, c.V * 2 - 1
        if c.P[0, -1, 2] > c.P[0, 0, 2]:
            x = -x
        c.put(0xFFFDF4, np.ones((c.h, c.w), bool))
        c.put(0x0A0910, np.hypot((x + .06) * 1.0, (y + .12) * .62) < .27)
        c.put(0xFFFDF4, np.hypot(x + .16, y + .36) < .10)
        c.put(0x0A0910, y < -.46 + .30 * x)
        c.ao = 0
    return f()


@layer
def kuchi(c):
    c.base(SHU, .42)
    c.tone += -.35 * smoothstep(-25, -21, c.P[..., 2]) + (noise(c.P * .8, 1, 3) - .5) * .2
    c.edge, c.ao = 0, .4


# ---------------------------------------------------------------- 虎
# 脚: (親, x, 付け根(y,z), 肘/膝, 手首/飛節, 足先z)
LEGS = {'a': ('chest', 4.6, (17.2, -11.0), (10.6, -7.6), (4.6, -9.6), -11.4), 'c': ('hip', 4.3, (17.6, 11.6), (11.0, 7.0), (6.2, 13.8), 11.0)}
F1 = Form([(-19.0, 20.6, 4.2, 4.0, 4.8, 0), (-15, 19.6, 6.0, 5.6, 7.0, 0), (-9.5, 18.8, 6.8, 6.2, 7.8, 0), (-4, 18.2, 6.0, 5.3, 6.8, 0), (0, 18.1, 5.3, 4.8, 5.8, 0)])
F2 = Form([(-3.5, 18.1, 5.6, 5.0, 6.3, 0), (2, 18.0, 5.0, 4.7, 5.4, 0), (6, 18.2, 4.9, 4.7, 4.8, 0)])
F3 = Form([(3, 18.2, 4.7, 4.6, 4.7, 0), (7.5, 18.5, 5.6, 5.2, 5.2, 0), (12, 18.2, 5.8, 5.0, 5.4, 0), (15.8, 17.9, 4.6, 4.3, 4.6, 0), (18.0, 17.9, 2.4, 2.6, 2.6, 0)])
FN = Form([(-24.0, 22.6, 4.4, 4.0, 4.4, 0), (-20, 21.6, 5.1, 4.6, 5.2, 0), (-15.5, 19.8, 6.0, 5.5, 6.8, 0)])
FH = Form([(-30.9, 21.0, 1.9, 1.5, 1.0, .30), (-30.2, 21.0, 3.1, 2.4, 1.6, .38), (-28.2, 21.4, 3.5, 2.9, 2.0, .34), (-26.9, 22.4, 4.7, 3.9, 2.8, .20), (-24.6, 23.0, 6.1, 5.0, 3.6, .10), (-21.0, 23.0, 6.3, 4.9, 4.4, .05), (-17.2, 22.3, 4.8, 3.8, 4.2, 0)])
FJ = Form([(-30.0, 19.0, 2.0, .5, 1.3, .35), (-28.0, 18.9, 2.9, .6, 1.9, .28), (-24.6, 19.1, 4.4, .8, 2.5, .12), (-20.8, 19.8, 4.6, 1.0, 3.2, .04)])
STEPS = 7           # 縞が描かれる順の数


def _shima(m, parent, F, order, z, a0, a1, w, lean=0.0, dry=.6, cuts=2, wob=.5):
    """体に沿って背から腹へ下ろす一筆。二つに分けて、順に現す"""
    n = 4
    for h in range(cuts):
        lo, hi = h / cuts, (h + 1) / cuts
        b = m.bones.get(f'shima{order}{"ab"[h]}_{parent}_r') or m.bone(f'shima{order}{"ab"[h]}_{parent}_r', parent, (0, 0, 0))
        g = []
        for i in range(n + 1):
            t = lo + (hi - lo) * i / n
            zz = z + lean * t + wob * math.sin(t * 5.2 + z)
            ww = w / 2 * float(np.interp(t, (0, .10, .32, .66, 1), (.42, .92, 1.0, .62, .10)))
            a = a0 + (a1 - a0) * t
            g.append([F.at(zz + q * ww, a + q * 2, .13 + .02 * h) for q in (-1, -.35, .35, 1)])
        G = np.array(g)
        k = G[n // 2]
        c = V(F.sec(z)[6], F.sec(z)[1], z)
        if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]) @ (k.mean(0) - c) < 0:
            G = G[:, ::-1]
        b.surface(G, fude(lo, hi, dry), density=4, two_sided=True, smooth=True, occlude=False, name='shima')


def _tube_shima(m, parent, tag, order, p, q, r, a0, a1, w, dry=.55):
    """脚の外側へ回り込む一筆。p→q が脚の軸、r=太さ"""
    b = m.bones.get(f'shima{order}a_{parent}_r') or m.bone(f'shima{order}a_{parent}_r', parent + '_r', (0, 0, 0))
    ax = norm(V(q) - V(p))
    x = norm(np.cross(ax, V(0, 0, 1)))           # 外側
    y = np.cross(x, ax)
    if x[0] < 0:
        x, y = -x, -y
    c = (V(p) + V(q)) / 2
    g = []
    for i in range(6):
        t = i / 5
        a = math.radians(a0 + (a1 - a0) * t)
        ww = w / 2 * float(np.interp(t, (0, .25, .7, 1), (.35, 1, .7, .08)))
        o = c + (x * math.cos(a) + y * math.sin(a)) * (r + .15) + ax * .5 * math.sin(t * 3 + p[1])
        g.append([o - ax * ww, o, o + ax * ww])
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]) @ (G[2, 1] - c) < 0:
        G = G[:, ::-1]
    b.surface(G, fude(0, 1, dry), density=4, two_sided=True, smooth=True, occlude=False, name='shima')


# 紙の面（体の地）。線だけの虎では、これを抜く
JI = {'chest', 'waist', 'hip', 'neck', 'head', 'jaw', 'momo', 'sune', 'kubi', 'ashi', 'yubi', 'hige_pad'}


def sumi_tora(sen=False):
    """sen=True は紙の面を抜いた、筆の線だけの虎（骨と動きは同じ）。描いている間と、砕けた後の影に使う"""
    m = Model('jutsu/sumi_tora' + ('_sen' if sen else ''), density=3, seed=41, max_size=1024)
    body = m.bone('body', None, (0, 18, 0))
    chest = m.bone('chest', 'body', (0, 18.2, -3))
    hip = m.bone('hip', 'body', (0, 18.2, 5))
    ke = kegawa()
    k = dict(smooth=True, density=4)
    F1.loft(chest, ke, segs=14, caps=(True, True), name='chest', **k)
    F2.loft(body, ke, segs=14, caps=(False, False), name='waist', **k)
    F3.loft(hip, ke, segs=14, caps=(True, True), name='hip', **k)
    neck = m.bone('neck', 'chest', (0, 19.6, -16.5))
    FN.loft(neck, ke, segs=14, caps=(False, False), name='neck', **k)
    head = m.bone('head', 'neck', (0, 21.8, -20.5))
    jaw = m.bone('jaw', 'head', (0, 20.6, -21.6))
    FH.loft(head, kegawa(up=.42), segs=14, caps=(True, True), name='head', smooth=True, density=5)
    FJ.loft(jaw, kegawa(up=.9), segs=12, caps=(True, True), name='jaw', smooth=True, density=4)

    # 口・鼻・牙
    head.surface([[FH.at(z, a, .05) for a in (62, 0, -62)] for z in (-30.0, -27.6, -25, -22.4)], kuchi, two_sided=True, occlude=False, density=2)
    jaw.surface([[FJ.at(z, a, .05) for a in (112, 180, 248)] for z in (-29.4, -27.2, -25, -22)], kuchi, two_sided=True, occlude=False, density=2)
    jaw.surface([[(x * w, 19.9 + .5 * math.sin(i), z) for x in (-1, 0, 1)] for i, (z, w) in enumerate(((-29.2, .9), (-27.4, 1.7), (-23, 1.5)))], P_flat(SHU, .72), two_sided=True, occlude=False, density=3)
    head.surface([[(x * w, y, z) for x in (-1, -.4, .4, 1)] for y, z, w in ((23.55, -29.9, 1.5), (23.1, -31.15, 1.75), (22.1, -31.35, 1.15), (21.3, -31.0, .25))], namida(), two_sided=True, occlude=False, density=5, name='hana')
    S, J = m.bone('side_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, 0, 0))
    dome(S, (1.75, 20.75, -30.0), (.42, -.10, -.9), 2.15, 1.75, shiro(), bulge=1.0, seg=4, density=4, smooth=True, name='hige_pad')
    S.horn([(2.0, 20.0, -29.6), (2.2, 18.2, -30.1), (2.05, 16.7, -29.4)], .66, shiro(t=.95), segs=5, n=3, density=4)
    J.horn([(1.6, 19.2, -29.0), (1.85, 20.5, -29.5), (1.8, 21.4, -29.0)], .48, shiro(t=.95), segs=4, n=2, density=4)
    # ひげ: 細い掠れ筆
    for i, (y, z) in enumerate(((21.2, -30.0), (20.5, -29.8))):
        S.petal((3.3, y, z), (10.4 - i * .8, y + 1.0 - 2.0 * i, z + 4.4), .32, fude(0, 1, .5, KAMI if i % 2 else KOI), normal=(0, 1, .2), curl=.6, n=3, shape=[(0, 1), (.6, .7), (1, .1)], density=5, name='hige')
    # 目: 小さく鋭い。まわりを濃墨で囲い、紙を残す
    ec, en = FH.at(-26.6, 136, .02), norm(V(.50, .34, -.80))
    dome(S, ec - en * .25 + V(.15, .1, .1), en, 2.25, 1.30, namida(), bulge=.50, roll=-27, seg=4, density=5, smooth=True, name='kuma')
    dome(S, ec + en * .30, en, 1.42, .62, me_mat(), bulge=.42, roll=-27, seg=3, density=10, smooth=True, name='me')
    S.tube([ec + V(-1.9, -.5, -1.7), ec + V(-.6, .75, -.75), ec + V(.9, 1.5, .5), ec + V(2.5, 2.9, 2.6)], [.10, .55, .60, .04], namida(), segs=5, n=5, density=4, name='mayu')
    # 耳: 小さく丸く、離れて付く。裏は濃墨に白い星
    er = m.bone('ear_r', 'head', (4.4, 25.8, -21.4), dyn='ear')
    sh = [(0, .86), (.35, 1), (.72, .84), (.93, .46), (1, .16)]
    er.petal((4.4, 25.2, -21.8), (6.6, 28.6, -20.8), 4.0, shiro(t=.40), normal=(.30, .0, -.95), curl=.3, cup=.9, n=4, shape=sh, density=4, name='mimi')
    er.petal((4.45, 25.2, -21.4), (6.8, 28.9, -20.4), 4.3, namida(), normal=(.30, .0, -.95), curl=.3, cup=1.0, n=4, shape=sh, density=4, name='mimi_ura')
    dome(er, (5.9, 27.4, -19.95), (.1, .2, .97), .8, .65, shiro(), bulge=.1, seg=2, density=4, name='hoshi')
    # 額の「王」に似せた三筋と、頬・鼻筋の筆（自分たちの崩し方: 三筋の弧と縦の一点）
    for j, (z, a, w, o) in enumerate(((-26.3, 146, 1.0, 0), (-25.0, 128, 1.35, 0), (-23.2, 124, 1.5, 1))):
        _shima(m, 'head', FH, o, z, 180, a, w, lean=1.3 + .3 * j, dry=.30, cuts=1, wob=.2)
    for j, (z, a0, a1, w, l) in enumerate(((-25.4, 112, 66, 1.4, 1.6), (-23.6, 118, 50, 1.7, 2.6), (-21.0, 126, 44, 1.8, 2.6), (-28.4, 160, 122, .8, 1.8))):
        _shima(m, 'head', FH, 1, z, a0, a1, w, lean=l, dry=.6, cuts=1, wob=.3)
    # 頬の毛: 白い房に墨の先
    for i, (a, l) in enumerate(((116, 4.4), (92, 6.0), (68, 6.4), (44, 5.4))):
        p, n = FH.at(-21.4, a, -.3), FH.n(-21.4, a)
        tuft(S if a > 50 else J, p, p + n * l * .72 + V(0, -.22 * l, l * .78), 4.6, hosaki(.70, KAMI, KOI, .85), normal=n + V(0, 0, -.7), n=4, density=4, name='hoo')

    # 首・背・腹: 掠れた刷毛目で輪郭をほどく
    dy = dict(stiff=.30, damp=.76, grav=.05, drag=.6, limit=[22, 18, 16])

    def hake(tag, parent, F, z, a, l, w, back=1.0, mat=None, down=0.0):
        p, n = F.at(z, a, -.35), F.n(z, a)
        mid = abs(a - 180) < 1 or a < 1
        b = m.bone(f'{tag}' + ('' if mid else '_r'), parent, p, dyn=dict(dy))
        tuft(b, p, p + (n * .55 + V(0, -down, back)) * l, w, mat or hosaki(), normal=(1, 0, 0) if mid else n * .5 + V(.2, .2, -1), n=4, density=4, two_sided=True, name='hake')
        if mid:
            tuft(b, p, p + (n * .42 + V(0, -down, back)) * l * .92, w, mat or hosaki(), normal=n, n=4, density=4, two_sided=True, name='hake')
    for i, z in enumerate((-22.5, -19.0, -15.5, -12)):
        hake(f'uk{i}', 'neck' if z < -15 else 'chest', FN if z < -15 else F1, z, 180, 5.4 - .4 * i, 3.6, 1.0)
        hake(f'uks{i}', 'neck' if z < -15 else 'chest', FN if z < -15 else F1, z + .8, 138, 4.6, 3.4, 1.15, hosaki(.5, USU, KOI))
    for i, z in enumerate((-6, 0, 6, 12)):
        hake(f'se{i}', 'chest' if z < -3 else 'body' if z < 5 else 'hip', F1 if z < -3 else F2 if z < 5 else F3, z, 180, 3.6, 3.0, 1.5)
    for i, z in enumerate((-18.5, -15, -11, -7)):
        hake(f'mune{i}', 'chest', F1, z, 0, 4.0 - .3 * i, 2.6, 1.5, hosaki(.72, KAMI, KAMI, 1.05), .25)
    for i, z in enumerate((-3, 2.5, 7.5)):
        hake(f'hara{i}', 'body' if z < 5 else 'hip', F2 if z < 5 else F3, z, 0, 3.0, 2.6, 2.0, hosaki(.72, KAMI, KAMI, 1.05), .1)

    # 胴の縞。前から後ろへ順に、長短を変えて
    for o, par, F, z, a1, w, l in ((1, 'chest', F1, -14.0, 70, 2.5, 1.8), (2, 'chest', F1, -10.4, 58, 3.0, 2.4), (2, 'chest', F1, -7.0, 98, 1.6, 1.4), (3, 'chest', F1, -4.6, 52, 2.9, 1.6),
                                   (3, 'body', F2, -1.4, 96, 1.5, .8), (4, 'body', F2, 1.0, 50, 2.7, .4), (4, 'body', F2, 4.0, 90, 1.5, .0), (5, 'hip', F3, 6.6, 54, 2.8, -.6),
                                   (5, 'hip', F3, 9.6, 92, 1.7, -.6), (6, 'hip', F3, 12.2, 58, 2.6, -1.2), (6, 'hip', F3, 15.0, 78, 1.8, -1.4)):
        _shima(m, par, F, o, z, 180, a1, w, lean=l)
    for o, par, F, z, a0, a1, w in ((2, 'chest', F1, -8.9, 34, 72, 1.3), (3, 'chest', F1, -3.0, 30, 70, 1.4), (4, 'body', F2, 2.4, 28, 66, 1.3), (5, 'hip', F3, 8.4, 30, 64, 1.4)):
        _shima(m, par, F, o, z, a0, a1, w, lean=-.8, cuts=1)
    for z, w, l in ((-21.4, 1.5, 1.2), (-18.6, 1.7, 1.4)):
        _shima(m, 'neck', FN, 1, z, 172, 66, w, lean=l)

    # 尾: 太い筆のように、先で墨を含む
    tp = [V(0, 19.0, 17.0), V(0, 19.2, 22.5), V(0, 17.6, 28.0), V(0, 17.4, 33.6), V(0, 19.8, 38.4), V(0, 23.4, 41.4)]
    prev = 'hip'
    rs = (2.0, 1.8, 1.7, 1.65, 1.7, 1.6)

    @layer
    def o_nuri(c):
        c.base(KAMI, .58)
        c.tone -= .22 * (c.WN[..., 1] > .3 + (noise(c.P * .5, 1, 3) - .5))
        z = c.P[..., 2]
        r_ = (z - 18) / 3.5 + (noise(c.P * .8, 1, 4) - .5) * .5
        c.fill(KOI, ((r_ % 1) < .46) & (z > 19), None)
        q = ((r_ % 1) < .46) & (z > 19) | (z > 37.5 + (noise(c.P * .9, 1, 6) - .5) * 3)
        c.fill(KOI, q, .30 + (noise(c.P * 1.4, 1, 7) - .5) * .4)
    for i in range(5):
        a, q = tp[i], tp[i + 1]
        b = m.bone(f'o{i + 1}', prev, a, dyn=dict(stiff=.34, damp=.72, grav=.08, drag=.5, limit=[16, 22, 10]))
        prev = b.name
        b.tube([a - norm(q - a) * .5, (a + q) / 2 + V(0, -.15 if i < 3 else .1, 0), q + norm(q - a) * .3], [rs[i], (rs[i] + rs[i + 1]) / 2, rs[i + 1]], o_nuri(), segs=7, n=2, density=4, name='o', smooth=True)
    e, d = tp[-1], norm(tp[-1] - tp[-2])
    for j in range(6):
        a = 2 * math.pi * j / 6
        up = norm(np.cross(d, V(1, 0, 0)))
        o = V(1, 0, 0) * math.cos(a) + up * math.sin(a)
        tuft(m['o5'], e - d * 1.6 + o * 1.1, e + d * (7.0 + (j % 2) * 1.2) + o * .25 + V(0, 1.2, -.6), 2.6, hosaki(.30, KOI, None, .55), normal=o, curl=-.4, n=5, density=4, name='hosaki')

    # 脚
    for kx, (par, x, h, kn, an, fz) in LEGS.items():
        h, kn, an = V(x, *h), V(x + .7, *kn), V(x + .6, *an)
        L1 = m.bone(f'leg_{kx}_r', par, h)
        L2 = m.bone(f'shin_{kx}_r', f'leg_{kx}_r', kn)
        L3 = m.bone(f'paw_{kx}_r', f'shin_{kx}_r', an)
        big = 4.1 if kx == 'a' else 4.9
        lm = kegawa(up=.55, flow=(0, -1, .1))
        L1.tube([h + V(-1.4, 2.2, .2), h + V(-.3, -.6, 0), (h + kn) / 2 + V(.1, -.2, 0), kn + V(0, -.3, 0)], [big * .70, big, big * .82, 2.6], lm, segs=9, n=5, density=4, squash=1.0, name='momo', smooth=True)
        L2.tube([kn + V(0, .9, 0), kn + (an - kn) * .4 + V(.1, 0, 0), an + V(0, -.2, 0)], [2.45, 2.5 if kx == 'a' else 2.0, 1.75], lm, segs=8, n=3, density=4, name='sune', smooth=True)
        pc = V(x + .8, 1.7, fz)
        L3.tube([an + V(0, .5, 0), (an + pc) / 2 + V(0, 0, .3), pc + V(0, .2, .9)], [1.75, 1.85, 2.1], lm, segs=8, n=3, density=4, name='kubi', smooth=True)
        dome(L3, pc + V(0, -1.45, -.2), (0, 1, -.10), 2.75, 3.1, shiro(t=.62), bulge=2.5, seg=4, density=4, up=(0, 0, 1), smooth=True, name='ashi')
        for j in (-1.5, -.5, .5, 1.5):
            t = pc + V(j * 1.30, -.70, -2.3 + .32 * j * j * .5)
            dome(L3, t, (j * .12, .35, -1), .90, 1.0, shiro(t=.70), bulge=.85, seg=2, density=4, smooth=True, name='yubi')
            L3.horn([t + V(0, .1, -.4), t + V(0, .2, -1.6), t + V(0, -.75, -2.4)], .32, namida(), segs=4, n=2, density=5, name='tsume')
        # 後ろの縁の掠れ
        q = kn + (h - kn) * .35
        for s_ in (0, 1):
            tuft(L1, q + V(.4 - s_, 0, 1.2), kn + V(.6 - s_, 1.2 - 2 * s_, 5.6 - s_), 1.9, hosaki(.62, KAMI, KOI, 1.0), normal=(1, 0, 0), n=3, density=4, name='hiji')
        n_ = 'ac'.index(kx) * 4 + 2
        for i, t in enumerate((.02, .32, .62)):
            c = h + (kn - h) * t
            _tube_shima(m, f'leg_{kx}', kx, min(6, n_ + i // 2), c, h + (kn - h) * (t + .2), big * (1.0, .97, .74)[i], -115 + 8 * i, 88 - 10 * i, (2.1, 1.9, 1.7)[i])
        for i, t in enumerate((.10, .48)):
            c = kn + (an - kn) * t
            _tube_shima(m, f'shin_{kx}', kx, min(6, n_ + 1), c, kn + (an - kn) * (t + .2), (2.55, 2.2)[i], -120, 110, 1.5)
    if sen:
        # 背すじの一筆。首から尾の付け根まで、四つに分けて順に引く
        for i, (par, F, z0, z1, w0, w1) in enumerate((('neck', FN, -23.5, -15.0, 1.0, 2.2), ('chest', F1, -16.0, -3.0, 2.2, 2.6), ('body', F2, -3.6, 5.6, 2.6, 2.3), ('hip', F3, 4.6, 17.6, 2.3, .9))):
            b = m.bone(f'suji{i}', par, (0, 0, 0))
            g = [[F.at(z0 + (z1 - z0) * j / 5, 180, .3) + V(x * (w0 + (w1 - w0) * j / 5) / 2, .12 - .25 * x * x, 0) for x in (-1, -.35, .35, 1)] for j in range(6)]
            b.surface(g, fude(i / 4, (i + 1) / 4, .5), density=4, two_sided=True, smooth=True, occlude=False, name='suji')
        for b in m.bones.values():
            b.elems[:] = [] if b.name.startswith(('mune', 'hara')) else [e for e in b.elems if (e.name or '').split('.')[0] not in JI and not (e.name or '').startswith('cap')]
    both(m)
    m.locator('mouth', 'head', (0, 20.6, -31))
    m.locator('core', 'body', (0, 18, 0))
    m.locator('mune', 'chest', (0, 19, -12))
    m.locator('shiri', 'hip', (0, 19.5, 13))
    m.locator('ho', 'o5', tp[-1] + d * 6)
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('eye_' + n, 'head', (ec + en) * V(sx, 1, 1))
        for kx, v in LEGS.items():
            m.locator(f'foot_{kx}_{n}', f'paw_{kx}_{n}', ((v[1] + .8) * sx, .2, v[5] - 1))
    return m


def P_flat(r, t):
    @layer
    def f(c):
        c.base(r, t)
        c.tone += -.25 * (np.abs(c.U - .5) < .08)
        c.edge, c.ao = 0, .3
    return f()


# ---------------------------------------------------------------- 動き
def pose(c, t, body=(0, 0), chest=0, hip=0, feet=None, ease='smooth', yaw=0, roll=0, z=0):
    """体の上下(px)と傾き(度)・胸と腰の曲げを決め、四つの足を狙った所へ届かせる。feet={(脚, 側): (前後 z, 高さ y, つま先の傾き)}"""
    dy, pitch = body
    c.k(t, ease, body_pos=(0, dy, z), body=(pitch, yaw, roll), chest=(chest, 0, 0), hip=(hip, 0, 0))

    def rot(p, o, a):
        y, q = p[0] - o[0], p[1] - o[1]
        s_, c_ = math.sin(math.radians(a)), math.cos(math.radians(a))
        return np.array([y * c_ - q * s_ + o[0], y * s_ + q * c_ + o[1]])
    for (k, sd), (fz, fy, tip) in feet.items():
        par, x, h, kn, an, _ = LEGS[k]
        jo, extra = {'chest': ((18.2, -3), chest), 'hip': ((18.2, 5), hip)}[par]
        T = rot(np.array([an[0] + fy, an[1] + fz]) - np.array([dy, 0]), (18, 0), -pitch)
        T = rot(T, jo, -extra)
        u, l = leg_ik(h, kn, an, T)
        c.k(t, ease, **{f'leg_{k}_{sd}': (u, 0, 0), f'shin_{k}_{sd}': (l, 0, 0), f'paw_{k}_{sd}': (tip - (pitch + extra) - u - l, 0, 0)})


def four(a, c_, da=1.4, dc=1.4):
    return {(k, s): (v[0] + (d if s == 'r' else -d), v[1], v[2]) for k, v, d in (('a', a, da), ('c', c_, dc)) for s in 'rl'}


def sumi_tora_clips():
    out = []
    # 襲歩: 後脚で蹴って伸び、前脚で掻いて縮む。背骨がばねになる
    r = Moves('sumi_tora/run', 10, 'loop', (2, 3))
    ph = {('c', 'r'): .00, ('c', 'l'): .09, ('a', 'r'): .50, ('a', 'l'): .61}
    N = 30
    for i in range(N + 1):
        u = i / N
        a = 2 * math.pi * u
        feet = {k: rai_step(u - p, 14 if k[0] == 'c' else 13, 6.5, .30) for k, p in ph.items()}
        pose(r, u * 10, (-1.6 + 2.0 * math.sin(a * 2 - .9), 6.0 * math.sin(a + .7)), 13 * math.cos(a - .2), -17 * math.cos(a + .1), feet, 'linear', yaw=2.2 * math.sin(a), roll=2.5 * math.sin(a + 1))
    r.wave('neck', (9, 0, 0), 1, .60, mid=(-2, 0, 0)).wave('head', (8, 0, 0), 1, .12, mid=(4, 0, 0)).wave('jaw', (5, 0, 0), 2, 0, mid=(-13, 0, 0))
    for i in range(5):
        r.wave(f'o{i + 1}', (7 - i * .5, 3, 0), 1, .15 + .13 * i, mid=((-4, 4, 0, -6, -6)[i], 0, 0))
    out.append(r)

    # 絵の中で待つ: 身を縮め、弧の裏でゆっくり息をする
    w = Moves('sumi_tora/matsu', 24, 'loop', (0, 3))
    for i in range(9):
        a = 2 * math.pi * i / 8
        pose(w, i * 3, (-1 + .5 * math.sin(a), 13 + math.sin(a)), 14 + 1.5 * math.sin(a), -20, four((-6, 6, 36), (-9, 5, 30), 2.2, 1.6), 'inout_sine')
    w.wave('neck', (2, 2, 0), 1, .1, mid=(-16, 0, 0)).wave('head', (2, 2, 0), 1, .2, mid=(10, 0, 0)).wave('jaw', (2, 0, 0), 1, mid=(-8, 0, 0))
    for i in range(5):
        w.wave(f'o{i + 1}', (3, 8, 0), 1, .12 * i, mid=((22, -10, -14, -12, -10)[i], 0, 0))
    out.append(w)

    # 飛び出す: 弧を蹴って一直線に伸び、前脚から着いて走りへ
    j = Moves('sumi_tora/tobidasu', 15, 'once', (1, 3))
    pose(j, 0, (-1, 13), 14, -20, four((-6, 6, 36), (-9, 5, 30), 2.2, 1.6))
    pose(j, 2.4, (0, 16), -10, 16, four((-15, 9, -10), (16, 7, 48), 1.2, 2.2), 'out_cubic')
    pose(j, 6, (0, 2), -7, 11, four((-15, 6, -26), (18, 9, 56), 1.8, 1.6), 'inout_sine')
    pose(j, 9.4, (-1, -13), 4, 0, four((-11, 2, -20), (9, 8, 70), 2.4, 1.4), 'inout_sine')
    pose(j, 11.4, (-5, -8), 14, -16, four((-4, 0, 0), (-4, 6, 40), 3.0, 1.4), 'out_quad')
    pose(j, 15, (-2, 2), 10, -14, four((6, 1, 10), (-10, 0, 0), 3.0, 1.4), 'inout_sine')
    j.k(0, neck=(-16, 0, 0), head=(10, 0, 0), jaw=(-8, 0, 0)).k(2.6, 'out_cubic', neck=(-8, 0, 0), head=(4, 0, 0), jaw=(-40, 0, 0)).k(7, 'inout_sine', neck=(6, 0, 0), head=(6, 0, 0), jaw=(-34, 0, 0)).k(11.5, 'inout_sine', neck=(-14, 0, 0), head=(8, 0, 0), jaw=(-10, 0, 0)).k(15, 'inout_sine', neck=(-2, 0, 0), head=(4, 0, 0), jaw=(-12, 0, 0))
    for i in range(5):
        j.k(0, **{f'o{i + 1}': ((22, -10, -14, -12, -10)[i], 0, 0)}).k(3.4 + i * .6, 'out_cubic', **{f'o{i + 1}': (-8, 0, 0)}).k(9 + i * .5, 'inout_sine', **{f'o{i + 1}': (14, 0, 0)}).k(15, 'inout_sine', **{f'o{i + 1}': (0, 0, 0)})
    out.append(j)

    # 跳びかかる: 低く沈み、両の前脚を開いて組みつく形で終わる
    l = Moves('sumi_tora/leap', 12, 'hold', (2, 2))
    pose(l, 0, (-2, 2), 8, -10, four((0, 0, 0), (0, 0, 0)))
    pose(l, 2.6, (-7.5, -4), 16, -16, four((3, 0, 0), (-7, 0, 0), 1.4, 1.8), 'out_sine')
    pose(l, 5.0, (1, 20), -10, 16, four((-11, 12, 10), (10, 0, 50), 1.0, 1.4), 'in_quad')
    pose(l, 8.5, (3, 14), -8, 10, four((-15, 12, -24), (17, 8, 56), 1.0, 1.8), 'out_sine')
    pose(l, 12, (2, 26), -2, -2, four((-14, 15, -40), (2, 6, 40), .8, 1.6), 'inout_sine')
    l.k(0, neck=(0, 0, 0), head=(0, 0, 0), jaw=(-8, 0, 0)).k(2.6, 'out_sine', neck=(-16, 0, 0), head=(18, 0, 0), jaw=(-4, 0, 0)).k(6, 'out_cubic', neck=(-10, 0, 0), head=(2, 0, 0), jaw=(-46, 0, 0)).k(12, 'inout_sine', neck=(-14, 0, 0), head=(-8, 0, 0), jaw=(-52, 0, 0))
    for s in 'rl':
        g = 1 if s == 'r' else -1
        l.k(0, **{f'side_{s}': (0, 0, 0)})
    for i in range(5):
        l.k(0, **{f'o{i + 1}': (0, 0, 0)}).k(3 + i * .5, 'inout_sine', **{f'o{i + 1}': (12, 0, 0)}).k(8 + i * .5, 'inout_sine', **{f'o{i + 1}': (-12, 0, 0)}).k(12.5, 'inout_sine', **{f'o{i + 1}': (-6, 0, 0)})
    out.append(l)

    # 組みつく: 後脚で立ち、前脚で抱え込んで首を振る
    b = Moves('sumi_tora/kamu', 9, 'loop', (1, 2))
    for i in range(13):
        u = i / 12
        a = 2 * math.pi * u
        pose(b, u * 9, (4 + .8 * math.sin(a * 2), 40 + 3 * math.sin(a)), -10 + 5 * math.sin(a + .4), -14 - 4 * math.sin(a), four((-13 + 1.5 * math.sin(a), 17, -52), (-3, 0, 0), 1.0 + math.sin(a), 2.6), 'linear', yaw=5 * math.sin(a), roll=4 * math.sin(a + .8))
    b.wave('neck', (5, 14, 6), 1, .08, mid=(-22, 0, 0)).wave('head', (4, 16, 14), 1, .18, mid=(-10, 0, 0)).wave('jaw', (3, 0, 0), 2, mid=(-10, 0, 0))
    for i in range(5):
        b.wave(f'o{i + 1}', (4, 10, 0), 1, .15 * i, mid=((-16, -6, 4, 6, 4)[i], 0, 0))
    out.append(b)
    return out


def main(a):
    if '--view' not in a:
        sumi_tora().save()
        sumi_tora(True).save()
        for c in sumi_tora_clips():
            c.clip().save()
        return
    out = a[a.index('--view') + 1]
    os.makedirs(out, exist_ok=True)
    m = sumi_tora('--sen' in a)
    m.finish()
    me = R.Mesh(m)
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .74
    ims = [R.render([(me,)], R.Cam(y, p, d, c, 34), (900, 620), ground=True) for y, p in ((40, 10), (90, 4), (160, 18))]
    ims += [R.render([(me,)], R.Cam(y, p, d * .42, V(0, 21, -22), 34), (900, 620), ground=False) for y, p in ((34, 6), (4, 6), (80, 4))]
    R.grid(ims, 3, f'{out}/tora_turn.png')
    R.texture_view(m, f'{out}/tora_tex.png', 1)
    if '--quick' in a:
        return
    rows = []
    for k in sumi_tora_clips():
        js = k.clip()
        n = 7
        lp = js.to_json()['loop'] == 'loop'
        ts = [js.length * i / (n if lp else n - 1) for i in range(n)]
        me2, ps, _ = R._frames(me, js, ts)
        rows += [R.label(R.render([(me2, p)], R.Cam(74, 8, d * 1.05, c, 34), (400, 300), ground=False), f'{k.path.split("/")[-1]} {t:.1f}') for t, p in zip(ts, ps)]
    R.grid(rows, 7, f'{out}/tora_clips.png')


if __name__ == '__main__':
    main(sys.argv[1:])
