"""衣: 肌着・上衣・着物・袴・帯・羽織・首巻き。色は c.cloth(主) c.cloth2(従) c.trim(襟と縁) c.inner(襦袢) c.obi c.haori c.accent。

重なりの順（体からの厚み px）: 肌着 .09 → 上衣 .24 → 着物 .30 → 袴 .35 → 帯 .5 → 胴衣 .62 → 鎧 .70 → 羽織 .85 → 外套 1.0
"""
import math

import numpy as np

from ..kit.wear import lapels
from ..model import V
from ..paint import *
from .people import part

T, T2, TR, IN, OB = 'c.cloth', 'c.cloth2', 'c.trim', 'c.inner', 'c.obi'


def under_v(kind='inner'):
    """襟元から覗く物。inner=襦袢の襟が細く見え、その奥は肌"""
    def fn(c):
        skin('c.skin')(c)
        if kind == 'inner':
            d = 24 - c.P[..., 1]
            x = c.s
            a, b = x - (2.0 - .55 * d), x - (-2.0 + .55 * d)
            c.fill(IN, (a > -1.35) | (b < 1.35), .56)
            c.tone[(np.abs(a + 1.35) < .3) | (np.abs(b - 1.35) < .3)] -= .16
        c.tone -= .06
    return L(fn)


NECK = under_v()


def collar3d(k, r=TR, y=24.0, out=.42):
    """首の後ろで立つ襟（左右の前へ細くなる）"""
    k._flare(cloth(r, fold=.3, tone=.56), 23.7, 24.75, 2.9, 4.4, z0=1.9, z1=4.4, th=.45, front=-.6, name='collar')


def lapel3d(k, r=TR, infl=.24, cd=2.0, w=1.05, y1=24.2, y0=14.4, top=2.1, slope=.55, under=None):
    """打ち合わせの襟を、薄い帯の立体で重ねる。左前身頃（本人の左）が上"""
    m, z = k.m, -cd - infl
    mt = cloth(r, fold=.25, tone=.55) + hem(None, .5, sides='lr', delta=.07, line=False)

    def strip(sg, zz, ya, yb):
        for bn, a, b in (('chest', max(18, yb), ya), ('torso', yb, min(18, ya))):
            if a >= b:
                continue
            xa, xb = sg * (top - slope * (24 - b)), sg * (top - slope * (24 - a))
            m[bn].surface([[(xa + w / 2, b, zz), (xa - w / 2, b, zz)], [(xb + w / 2, a, zz), (xb - w / 2, a, zz)]], mt, smooth=False, two_sided=False, name='lapel')
            for s in (1, -1):        # 帯の厚み
                q = [[(xa + s * w / 2, b, zz + (.16 if s > 0 else 0)), (xa + s * w / 2, b, zz + (0 if s > 0 else .16))], [(xb + s * w / 2, a, zz + (.16 if s > 0 else 0)), (xb + s * w / 2, a, zz + (0 if s > 0 else .16))]]
                m[bn].surface(q, mt + tone(-.06), smooth=False, two_sided=False, name='lapeledge')
    strip(1, z - .10, y1, 24 - top / slope - .1)        # 本人の右（+X）の襟が下。交わる所で隠れる
    strip(-1, z - .20, y1, y0)                          # 本人の左の襟が上。右の腰まで続く


def sleeve_long(k, r=T, infl=.24, cuff=None, flare=(1.0, 1.0)):
    m = k.m
    mt = lambda s, **q: cloth(r, fold=.75, seed=s, **q)
    i = infl
    m['arm_r'].taper((4 - i, 18.0, -2 - i), (8 + i, 24.2, 2 + i), mt(4, slant=-.35), name='sleeve')
    m['forearm_r'].taper((4 - i + .05, 15.3, -2 - i + .05), (8 + i - .05, 19.6, 2 + i - .05), mt(6) + hem(cuff, .5), bottom=flare, name='sleeve')


def sleeve_short(k, r=T, infl=.24, y=18.7, trim=TR):
    i = infl
    k.m['arm_r'].taper((4 - i, y, -2 - i), (8 + i, 24.2, 2 + i), {'d': cloth(r, tone=.25), '*': cloth(r, fold=.75, seed=4, slant=-.35) + hem(trim, .5)}, bottom=(1.09, 1.12), name='sleeve')


def torso_cloth(k, r=T, infl=.24, neck=NECK, trim=TR, lap=True, extra=None):
    m, i = k.m, infl
    lp = lapels(trim, neck) if lap else L()
    mt = cloth(r, fold=.75, seed=1) + (extra or L()) + lp
    m['chest'].box((-4, 17.9, -2), (4, 24, 2), mt, inflate=i, name='garb')
    m['torso'].box((-3.9, 11.8, -1.9), (3.9, 18.6, 1.9), mt, inflate=i - .03, name='garb')
    if lap:
        lapel3d(k, trim, infl=i)
        collar3d(k, trim)


def skirt(k, r=T, infl=.26, y=9.6, flare=(1.08, 1.22), trim=None, ragg=False):
    g = 1.95 + infl
    mt = cloth(r, fold=.75, seed=9, drape=.7) + (hole(ragged(1.8, 1.1)) if ragg else hem(trim, .5))
    k.m['leg_r'].taper((1.95 - g, y, -g - .10), (1.95 + g + .05, 12.4, g + .10), mt, faces='nse', bottom=flare, minx=.02, name='skirt')


# ---- 肌着 -------------------------------------------------------------------
@part('under/mesh', covers=['torso', 'arms'])
def u_mesh(k):
    """網の肌着"""
    m = k.m

    def net(c):
        skin('c.skin')(c)
        a, b = (c.si + c.ti) % 4, (c.si - c.ti) % 4
        c.fill(T2, (a == 0) | (b == 0), .42)
        c.tone[(a == 1) & (b != 0)] -= .06
    n = L(net)
    m['chest'].box((-4, 18, -2), (4, 24, 2), n + hem(T2, .5, sides='t', line=False), inflate=.09, name='under')
    m['torso'].box((-3.9, 12, -2), (3.9, 18, 2), n, inflate=.08, name='under')
    m['arm_r'].box((4, 18, -2), (8, 24, 2), n, inflate=.08, name='under')
    m['forearm_r'].box((4, 15.3, -2), (8, 18, 2), n + hem(T2, .5), inflate=.08, name='under')


@part('under/cloth', covers=['torso', 'arms'])
def u_cloth(k):
    """立ち襟の黒い肌着"""
    m, mt = k.m, lambda s: cloth(T2, fold=.55, seed=s)
    m['chest'].box((-4, 18, -2), (4, 24, 2), mt(1), inflate=.09, name='under')
    m['torso'].box((-3.9, 12, -2), (3.9, 18, 2), mt(1), inflate=.08, name='under')
    m['arm_r'].box((4, 18, -2), (8, 24, 2), mt(2), inflate=.08, name='under')
    m['forearm_r'].box((4, 15.3, -2), (8, 18, 2), mt(3) + hem(None, .5), inflate=.08, name='under')
    m['chest'].lathe([(3.1, 25.2), (3.7, 24.8), (3.6, 23.7)], mt(4) + tone(.05), center=(0, 0, .1), segs=12, square=.35, smooth=False, name='highneck')


@part('under/juban', covers=['torso'])
def u_juban(k):
    """襦袢だけ（片肌脱ぎの下、病人、水仕事）"""
    torso_cloth(k, IN, .12, trim=IN, neck=skin('c.skin'))
    skirt(k, IN, .16, 10.2)


@part('under/sarashi', covers=[])
def u_sarashi(k):
    """晒。胸から腹へ巻く"""
    k.m['chest'].box((-4, 18, -2), (4, 21.6, 2), bandage('c.wrap'), inflate=.12, name='sarashi')
    k.m['torso'].box((-3.9, 13.6, -2), (3.9, 18.2, 2), bandage('c.wrap', seed=3), inflate=.11, name='sarashi')


# ---- 上衣 -------------------------------------------------------------------
@part('top/shinobi', covers=['torso', 'arms'])
def t_shinobi(k):
    """忍装束。細い袖"""
    torso_cloth(k)
    sleeve_long(k, flare=(.94, .94))
    skirt(k, T, y=9.6)


@part('top/kosode', covers=['torso'])
def t_kosode(k):
    """袖の短い小袖"""
    torso_cloth(k)
    sleeve_short(k)
    skirt(k, T, y=9.4, trim=TR)


@part('top/sleeveless', covers=['torso'])
def t_sleeveless(k):
    """袖を千切った上衣"""
    torso_cloth(k)
    k.m['arm_r'].box((3.85, 22.5, -2), (8, 24, 2), cloth(T, fold=.6, seed=3) + hole(ragged(1.6, 1.3)), faces='nsewu', inflate=.22, name='sleeve')
    skirt(k, T, y=9.2, ragg=True)


@part('top/noragi', covers=['torso', 'arms'])
def t_noragi(k):
    """野良着。継ぎ当てと刺し子、筒袖"""
    def patchw(c):
        for x, y, w, h, r in ((-3.4, 3.2, 2.4, 2.2, T2), (1.2, 7.4, 2.6, 2.6, 'c.obi'), (8.2, 2.4, 3, 2.6, T2)):
            q = (c.s >= x) & (c.s < x + w) & (c.t >= y) & (c.t < y + h)
            if c.face in 'nsew' and q.any():
                c.fill(r, q)
                e = q & ((c.s < x + .5) | (c.s >= x + w - .5) | (c.t < y + .5) | (c.t >= y + h - .5)) & ((c.si + c.ti) % 2 == 0)
                c.fill(TR, e, .5)
    torso_cloth(k, extra=L(patchw))
    sleeve_long(k, flare=(1.08, 1.12))
    k.m['forearm_r'].box((3.7, 15.2, -2.3), (8.3, 15.9, 2.3), cloth(T, fold=.4) + tone(.08), inflate=.18, name='roll')
    skirt(k, T, y=8.8)


@part('top/kimono', covers=['torso', 'arms', 'legs'])
def t_kimono(k):
    """着物。袂が揺れ、裾は脚ごとに割れて前で重なる"""
    m, i = k.m, .30
    torso_cloth(k, infl=i)
    mt = lambda s, **q: cloth(T, fold=.7, seed=s, **q)
    m['arm_r'].taper((4 - i, 17.9, -2 - i), (8 + i, 24.2, 2 + i), mt(3), bottom=(1.05, 1.10), name='sleeve')
    fa = m['forearm_r']
    fa.taper((3.7, 15.5, -2.45), (8.3, 19.8, 2.45), {'d': None, '*': mt(4) + hem(TR, .5)}, bottom=(1.05, 1.32), name='sleeve')
    fa.taper((3.85, 15.7, -2.3), (8.15, 15.85, 2.3), {'d': cloth(IN, tone=.28), '*': None}, bottom=(1.05, 1.32), name='sleevehole')
    sb = m.bone('sleeve_r', 'forearm_r', (6, 16.6, 2.2), dyn='sleeve')
    sb.taper((4.5, 11.8, 1.5), (7.5, 16.7, 3.7), mt(5) + hem(TR, .5), bottom=(1.1, 1.25), name='sleevebag')
    long_hem(k, T, i, TR)


def long_hem(k, r, i, trim, y0=1.0, dyn=True):
    m, g = k.m, 1.95 + .22 + i * .3
    mt = lambda s, **q: cloth(r, fold=.7, seed=s, drape=.6, **q)
    # 袴を穿けば中へ仕舞われて見えない。消せるように脚とは別の骨へ置く
    up, lo = m.bone('suso_a_r', 'leg_r', (1.9, 12, 0)), m.bone('suso_b_r', 'shin_r', (1.9, 6, 0))
    up.taper((.02, 5.7, -g - .12), (1.95 + g + .12, 12.6, g + .12), mt(6), faces='nse', bottom=(1.03, 1.10), minx=.02, name='hem')
    lo.taper((.02, y0, -g - .30), (1.95 + g + .26, 7.1, g + .30), {'d': cloth(IN, tone=.24), '*': mt(6) + hem(trim, .5)}, faces='nsewd', bottom=(1.05, 1.13), minx=.02, name='hem')
    if dyn:       # 左前の衽。歩くと前がめくれる
        b = m.bone('okumi', 'hips', (0, 12.0, -g - .3), dyn=dict(stiff=.3, damp=.72, grav=.45, drag=.4, limit=[40, 8, 14]))
        n = 4
        rows = [[(1.55 + .10 * j, 12.3 - j * (12.3 - y0 - .3) / n, -g - .40 - .13 * j), (.2, 12.3 - j * (12.3 - y0 - .3) / n, -g - .46 - .15 * j), (-2.2 - .10 * j, 12.3 - j * (12.3 - y0 - .3) / n, -g - .36 - .13 * j)] for j in range(n + 1)]
        k.late.append(lambda: b.surface(rows, mt(12) + hem(trim, .5, sides='l') + hem(trim, .5), smooth=False, name='okumi'))


@part('top/kinagashi', covers=['torso', 'arms', 'legs'])
def t_kinagashi(k):
    """着流し。袂のない男の普段着"""
    torso_cloth(k, infl=.30)
    sleeve_long(k, infl=.30, flare=(1.14, 1.30))
    long_hem(k, T, .30, None, y0=1.7)


@part('top/jinbei', covers=['torso'])
def t_jinbei(k):
    """甚平。袖口と裾を絞らない夏着、脇の紐"""
    torso_cloth(k)
    sleeve_short(k, y=17.9, trim=None)
    skirt(k, T, y=9.0, flare=(1.12, 1.26))
    k.late.append(lambda: [k.m['torso'].box((-3.4, 14.6 - .1 * q, -2.75), (-2.3 + .5 * q, 14.95 - .1 * q, -2.35), rope(TR, along='x'), rot=(0, 0, 24 - 48 * q), name='tie') for q in range(2)])


@part('top/happi', covers=[])
def t_happi(k):
    """法被。前を開け、背に大紋、腰に波の帯文様"""
    m, i = k.m, .42

    def front(c):
        if c.face == 'n':
            c.a[np.abs(c.s) < 1.5] = 0
            c.fill(TR, (np.abs(c.s) >= 1.5) & (np.abs(c.s) < 2.6), .55)
            c.tone[(np.abs(c.s) >= 2.6) & (np.abs(c.s) < 3.1)] -= .15

    def crest(c):
        if c.face == 's':
            r = np.hypot(c.X - c.wpx / 2, c.Y - 2.9)
            c.fill(TR, (r < 2.3) & (r > 1.7), .56)
            c.fill(TR, (r < 1.1) & (np.abs(c.X - c.wpx / 2) + np.abs(c.Y - 2.9) > .3), .56)
    band_ = wagara('ichimatsu', TR, .55).on(lambda c: (c.P[..., 1] < 11.6) & (c.P[..., 1] > 10.2))
    m['chest'].box((-4, 17.9, -2), (4, 24, 2), cloth(T, fold=.7, seed=1) + L(crest, front), inflate=i, occlude=False, name='happi')
    m['torso'].box((-3.9, 12, -2), (3.9, 18.6, 2), cloth(T, fold=.7, seed=1) + L(front), inflate=i - .04, faces='nsew', occlude=False, name='happi')
    m['arm_r'].taper((4 - i, 18.2, -2 - i), (8 + i, 24.3, 2 + i), {'d': cloth(T, tone=.25), '*': cloth(T, fold=.7, seed=4) + wagara('ichimatsu', TR, .55).on(lambda c: c.hpx - c.Y < 1.0)}, bottom=(1.06, 1.18), name='sleeve')
    g = 1.95 + i
    m['leg_r'].taper((.4, 8.9, -g), (1.95 + g, 12.4, g), cloth(T, fold=.7, seed=6) + band_ + hem(TR, .5), faces='nse', bottom=(1.06, 1.14), minx=.3, name='skirt')
    collar3d(k, TR)


@part('top/miko', covers=['torso', 'arms'])
def t_miko(k):
    """白衣。広い袖に朱の紐を通す"""
    m, i = k.m, .30
    torso_cloth(k, IN, infl=i, trim=IN)
    m['arm_r'].taper((4 - i, 17.9, -2 - i), (8 + i, 24.2, 2 + i), cloth(IN, fold=.7, seed=3), bottom=(1.06, 1.12), name='sleeve')
    fa = m['forearm_r']
    st = L(lambda c: c.fill('c.accent', (np.abs(c.hpx - c.Y - 1.0) < .5) & (c.si % 3 != 0), .5))
    fa.taper((3.65, 14.4, -2.6), (8.35, 19.8, 2.6), {'d': None, '*': cloth(IN, fold=.6, seed=4) + st + hem(None, .5)}, bottom=(1.06, 1.6), name='sleeve')
    fa.taper((3.8, 14.6, -2.45), (8.2, 14.75, 2.45), {'d': cloth(IN, tone=.25), '*': None}, bottom=(1.06, 1.6), name='sleevehole')
    sb = m.bone('sleeve_r', 'forearm_r', (6, 15.4, 2.4), dyn='sleeve')
    sb.taper((4.4, 10.2, 1.4), (7.6, 15.5, 4.2), cloth(IN, fold=.7, seed=5) + st + hem(None, .5), bottom=(1.1, 1.35), name='sleevebag')


@part('top/robe', covers=['torso', 'arms', 'legs'])
def t_robe(k):
    """法衣。僧・祭司・術者の長い衣"""
    m, i = k.m, .38
    torso_cloth(k, infl=i)
    m['arm_r'].taper((4 - i, 17.9, -2 - i), (8 + i, 24.3, 2 + i), cloth(T, fold=.8, seed=3), bottom=(1.08, 1.16), name='sleeve')
    fa = m['forearm_r']
    fa.taper((3.6, 14.2, -2.7), (8.4, 19.8, 2.7), {'d': None, '*': cloth(T, fold=.8, seed=4) + hem(TR, 1.0)}, bottom=(1.12, 1.75), name='sleeve')
    fa.taper((3.75, 14.4, -2.55), (8.25, 14.6, 2.55), {'d': cloth(T2, tone=.22), '*': None}, bottom=(1.12, 1.75), name='sleevehole')
    sb = m.bone('sleeve_r', 'forearm_r', (6, 15.0, 2.6), dyn='sleeve')
    sb.taper((4.3, 9.4, 1.4), (7.7, 15.2, 4.8), cloth(T, fold=.8, seed=5) + hem(TR, 1.0), bottom=(1.1, 1.4), name='sleevebag')
    long_hem(k, T, .5, TR, y0=.7)


@part('top/kesa')
def t_kesa(k):
    """袈裟。左肩から右脇へ"""
    m = k.m
    mt = cloth('c.accent', fold=.5, slant=.6) + wagara('koushi', TR, .5, k=2) + hem('kin', .5, sides='lr', line=False)
    for z0, z1, r in ((-3.0, -2.62, 33), (2.62, 3.0, 33)):
        m['chest'].box((-2.3, 14.2, z0), (1.6, 25.0, z1), mt, rot=(0, 0, r), pivot=(0, 19.2, 0), name='kesa')
    k.nomirror = True
    m['chest'].taper((-4.8, 23.6, -3.0), (-1.7, 24.5, 3.0), mt, top=(.8, .92), name='kesa')
    m['chest'].cbox((-1.7, 21.8, -3.15), (1.5, 1.5, .4), gold(), rot=(0, 0, 45), name='kan')
    m['chest'].cbox((-1.7, 21.8, -3.3), (.7, .7, .4), cloth(T2), rot=(0, 0, 45), name='kan')


@part('top/hadanugi', covers=[])
def t_hadanugi(k):
    """片肌脱ぎ。右肩を出し、袖は腰の後ろで揺れる"""
    m, i = k.m, .24
    k.nomirror = True
    off = lambda c: ~((c.s * -1 > -1.6 + (24 - c.P[..., 1]) * .62) & (c.P[..., 1] > 17.6)) if c.face in 'nu' else (c.P[..., 1] < 17.6 if c.face == 'e' else c.X * 1.0 < 6.4 - (24 - c.P[..., 1]) * .62 if c.face == 's' else np.ones((c.h, c.w), bool))
    m['chest'].box((-4, 17.9, -2), (4, 24, 2), cloth(T, fold=.8, seed=1) + hole(off), inflate=i, occlude=False, name='garb')
    m['torso'].box((-3.9, 11.8, -1.9), (3.9, 18.4, 1.9), cloth(T, fold=.8, seed=1), inflate=i, name='garb')
    for z, s in ((-2.36, 1), (2.36, -1)):
        m['chest'].box((-.55, 15.9, z - .12), (.55, 25.2, z + .12), cloth(TR, fold=.3) + hem(None, .5, sides='lr'), rot=(0, 0, 32), pivot=(-.9, 20.9, 0), name='lapel')
    m['arm_l'].taper((-8.24, 18.6, -2.24), (-3.76, 24.2, 2.24), cloth(T, fold=.75, seed=4) + hem(TR, .5), bottom=(1.09, 1.12), name='sleeve')
    b = m.bone('nugi_1', 'torso', (2.6, 13.4, 2.4), dyn='cloth')
    b.taper((1.0, 8.4, 2.3), (4.4, 13.8, 3.6), cloth(T, fold=.8, seed=7) + hem(TR, .5), bottom=(1.15, 1.1), top=(.7, .7), name='nugi')
    g = 2.21
    for s, n in ((1, 'leg_r'), (-1, 'leg_l')):
        m[n].taper((s * .02, 9.0, -g - .1), (s * (1.95 + g + .05), 12.4, g + .1), cloth(T, fold=.75, seed=9, drape=.7) + hem(TR, .5), faces='ns' + ('e' if s > 0 else 'w'), bottom=(1.06, 1.2), name='skirt')


# ---- 袴と股引 -----------------------------------------------------------------
def pleat(c):
    k = c.si % 5
    c.tone[k == 0] -= .20
    c.tone[k == 1] += .10


@part('bottom/hakama', covers=['legs'], drop=['okumi', 'suso_*'])
def b_hakama(k):
    """袴。脛で広がる襞と前紐"""
    m, g = k.m, 1.95 + .35
    mt = cloth(T2, fold=.3, drape=.3) + L(pleat)
    m['leg_r'].taper((.03, 5.4, -g), (1.95 + g, 12.7, g), mt, bottom=(1.10, 1.22), faces='nsew', minx=.02, name='hakama')
    m['shin_r'].taper((.03, 1.1, -g - .32), (1.95 + g + .3, 7.4, g + .32), {'d': cloth(T2, tone=.2), '*': mt + hem(None, .5)}, faces='nsewd', bottom=(1.18, 1.24), top=(.98, .94), minx=.02, name='hakama')
    m['torso'].box((-3.9, 11.9, -2), (3.9, 13.6, 2), cloth(T2, fold=.3, tone=.54) + hem(None, .5, sides='tb', delta=.08), inflate=.50, name='himo')
    m['torso'].taper((-2.4, 12.4, 2.4), (2.4, 15.2, 2.9), cloth(T2, fold=.3, tone=.54) + hem(None, .5, sides='tlr', delta=.08), top=(.72, 1), name='koshiita')

    def late():
        for q, s in enumerate((1, -1)):
            m['torso'].box((s * .1, 12.4, -2.95), (s * 1.9, 13.2, -2.5), cloth(T2, tone=.58), rot=(0, 0, s * 12), name='bow')
            b = m.bone(f'himo_{"ab"[q]}', 'torso', (s * .5, 12.6, -2.8), dyn='scarf')
            b.surface([[(s * .5 + .5, 12.6 - j * 1.7, -2.8 - j * .16), (s * .5 - .5, 12.6 - j * 1.7, -2.8 - j * .16)] for j in range(3 + q)], cloth(T2, tone=.56) + hem(None, .5), name='himo')
        m['torso'].cbox((0, 12.8, -2.95), (.9, 1.0, .5), cloth(T2, tone=.6), name='knot')
    k.late.append(late)


@part('bottom/kukuri', covers=['legs'])
def b_kukuri(k):
    """括り袴。膝下で絞り、膨らみが被さる"""
    m, g = k.m, 1.95
    mt = lambda s: cloth(T2, fold=.95, seed=s, slant=.5)
    m['leg_r'].taper((.02, 5.5, -g - .16), (3.9 + .16, 12.35, g + .16), mt(2), bottom=(1.10, 1.15), minx=.02, name='pants')
    m['shin_r'].taper((.02, 4.1, -g - .42), (3.9 + .42, 7.5, g + .42), {'d': cloth(T2, tone=.22), '*': mt(3)}, bottom=(.96, .95), top=(1.0, 1.0), minx=.02, name='pants')
    m['shin_r'].taper((.02, 3.0, -g - .12), (3.9 + .12, 4.3, g + .12), mt(4) + tone(-.05), minx=.02, name='pants')
    m['shin_r'].box((-.02 + .02, 3.75, -g - .2), (3.9 + .2, 4.25, g + .2), rope('c.cord', along='x', pitch=.9), name='cord')


@part('bottom/momohiki', covers=['legs'])
def b_momohiki(k):
    """股引。脚に沿う細身"""
    m = k.m
    m['leg_r'].box((.12, 6, -2), (3.9, 12.3, 2), cloth(T2, fold=.8, seed=2), inflate=.1, name='pants')
    m['shin_r'].box((.12, .9, -2), (3.9, 6.6, 2), cloth(T2, fold=.8, seed=3) + hem(None, .5), inflate=.11, name='pants')
    m['shin_r'].cbox((2, 6.3, -2.2), (2.4, 2.0, .3), cloth(T2, fold=.4, tone=.56) + stitch(TR, .25), name='kneepatch')


@part('bottom/half', covers=[])
def b_half(k):
    """膝までの半袴"""
    m, g = k.m, 1.95
    m['leg_r'].taper((.02, 5.6, -g - .18), (4.08, 12.35, g + .18), cloth(T2, fold=.9, seed=2), bottom=(1.12, 1.16), minx=.02, name='pants')
    m['shin_r'].taper((.02, 4.6, -g - .38), (4.28, 7.0, g + .38), {'d': cloth(T2, tone=.22), '*': cloth(T2, fold=.9, seed=3) + hem(None, .5)}, bottom=(1.02, 1.04), minx=.02, name='pants')


@part('bottom/skirt', covers=['legs'])
def b_skirt(k):
    """前後に割れた腰布。くノ一の装い。下は細い股引"""
    b_momohiki_body(k)
    m = k.m
    mt = cloth(T, fold=.7, drape=.6) + hem(TR, .5) + hem(TR, .5, sides='lr')
    for nm, z, sg in (('maedare', -2.75, 1), ('ushirodare', 2.75, -1)):
        def late(nm=nm, z=z, sg=sg):
            b1 = m.bone(nm + '_1', 'hips', (0, 12.2, z), dyn='cloth')
            b2 = m.bone(nm + '_2', nm + '_1', (0, 8.6, z - sg * .2), dyn='cloth')
            f = lambda y0, y1, w0, w1, z0, z1: [[(sg * w, y, zz), (0, y, zz - sg * .22), (-sg * w, y, zz)] for y, w, zz in ((y0, w0, z0), ((y0 + y1) / 2, (w0 + w1) / 2, (z0 + z1) / 2), (y1, w1, z1))]
            b1.surface(f(12.4, 8.6, 2.5, 2.8, z, z - sg * .2), cloth(T, fold=.7, drape=.6) + hem(TR, .5, sides='lr'), smooth=False, name=nm)
            b2.surface(f(8.6, 3.8, 2.8, 3.1, z - sg * .2, z - sg * .5), mt, smooth=False, name=nm)
        k.late.append(late)


def b_momohiki_body(k):
    k.m['leg_r'].box((.12, 6, -2), (3.9, 12.3, 2), cloth(T2, fold=.8, seed=2), inflate=.1, name='pants')
    k.m['shin_r'].box((.12, .9, -2), (3.9, 6.6, 2), cloth(T2, fold=.8, seed=3) + hem(None, .5), inflate=.11, name='pants')


# ---- 帯 ---------------------------------------------------------------------
@part('obi/cloth')
def o_cloth(k):
    """布帯。後ろで結び、端が揺れる"""
    k.belt(OB, knot='back', tails=2)


@part('obi/front')
def o_front(k):
    """前結びの細帯"""
    k.belt(OB, y=12.2, h=1.3, knot='front', tails=2, tail_len=4.2)


@part('obi/kaku')
def o_kaku(k):
    """角帯。後ろで貝の口に結ぶ"""
    m = k.m
    mt = cloth(OB, fold=.25, slant=0, tone=.52) + L(lambda c: c.fill(TR, (c.ti == 1) | (c.ti == 3), .52) if c.face in 'nsew' else None)
    m['torso'].box((-3.9, 12.0, -2), (3.9, 14.0, 2), mt, inflate=.54, name='obi')
    k.nomirror = True
    m['torso'].taper((-1.9, 11.6, 2.6), (.5, 14.6, 3.2), mt, rot=(0, 0, 32), name='kai')
    m['torso'].taper((-.6, 12.0, 2.7), (2.0, 14.4, 3.35), mt, rot=(0, 0, -28), name='kai')


@part('obi/wide')
def o_wide(k):
    """女の幅広帯。帯揚げ・帯締めと、文庫か太鼓"""
    m, i = k.m, .56
    mt = cloth(OB, fold=.3, slant=0) + hem(None, .5, sides='tb', delta=.08)
    m['torso'].box((-3.9, 12.7, -2), (3.9, 17.0, 2), mt, inflate=i, name='obi')
    m['torso'].box((-3.9, 17.2, -2), (3.9, 17.8, 2), cloth('c.accent', fold=.8), inflate=i - .06, name='obiage')
    m['torso'].box((-3.9, 14.5, -2), (3.9, 15.1, 2), rope('c.cord', along='x', pitch=.8), inflate=i + .14, name='obijime')
    k.nomirror = True
    m['torso'].cbox((0, 14.8, -2.85), (1.0, 1.0, .5), gold(), rot=(0, 0, 45), name='obidome')
    z = 2 + i
    m['torso'].taper((-2.5, 12.9, z - .1), (2.5, 17.4, z + 1.35), mt, bottom=(.94, .8), top=(1, .7), name='taiko')
    m['torso'].box((-2.05, 11.3, z), (2.05, 13.4, z + .7), mt, name='tare')


@part('obi/bunko')
def o_bunko(k):
    """文庫結び。羽が蝶のように開く"""
    m, i = k.m, .56
    mt = cloth(OB, fold=.35, slant=0) + hem(None, .5, sides='tb', delta=.08)
    m['torso'].box((-3.9, 12.9, -2), (3.9, 16.8, 2), mt, inflate=i, name='obi')
    m['torso'].box((-3.9, 14.6, -2), (3.9, 15.1, 2), rope('c.cord', along='x', pitch=.8), inflate=i + .14, name='obijime')
    z = 2 + i
    k.late.append(lambda: m['torso'].cbox((0, 15.4, z + .55), (1.7, 2.0, 1.2), mt + tone(.05), name='knot'))
    b = m.bone('hane_r', 'torso', (.5, 15.8, z + .4), dyn=dict(stiff=.45, damp=.68, grav=.3, drag=.4, limit=[20, 14, 26]))
    b.taper((.4, 12.6, z + .05), (3.5, 16.6, z + .75), mt, top=(.9, 1), bottom=(1.05, 1.2), rot=(6, 0, 16), pivot=(.5, 15.8, z + .4), name='hane')
    b.taper((.3, 11.4, z - .02), (1.8, 15.0, z + .4), mt + tone(-.06), rot=(4, 0, 6), pivot=(.5, 15.8, z + .4), name='tare')


@part('obi/rope')
def o_rope(k):
    """荒縄の帯。端は房"""
    k.nomirror = True
    k.rope_wrap('c.cord', turns=2, chest=False)


@part('obi/leather')
def o_leather(k):
    """革帯と真鍮の尾錠"""
    m = k.m
    m['torso'].box((-3.9, 11.9, -2), (3.9, 13.5, 2), leather('c.leather') + stitch(None, .25, 'tb'), inflate=.52, name='belt')
    k.nomirror = True
    m['torso'].box((-1.1, 11.85, -2.85), (1.1, 13.55, -2.5), steel('c.fitting', period=4) + rivets([(.2, .2), (1.6, .2), (.2, 1.0), (1.6, 1.0)]), name='buckle')
    m['torso'].box((-.55, 12.3, -2.95), (.55, 13.1, -2.8), leather('c.leather', tone=.36), name='buckle')


@part('obi/sash')
def o_sash(k):
    """腰に巻いた長布。片側へ垂らす"""
    m = k.m
    k.nomirror = True
    mt = cloth('c.accent', fold=1.0, slant=.15)
    m['torso'].box((-3.9, 11.6, -2), (3.9, 13.9, 2), mt, inflate=.56, name='sash')
    m['torso'].box((-3.9, 12.6, -2), (3.9, 13.2, 2), mt + tone(-.12), inflate=.62, name='sash')
    x = -3.6
    m['torso'].cbox((x, 12.6, -2.7), (1.7, 1.9, 1.0), mt, rot=(0, 0, 14), name='knot')
    for t in range(2):
        p = V(x - .2 - t * .8, 12.2, -2.6 + t * .5)
        bs = m.chain('sash' + 'ab'[t], 'torso', [p + V(-.15 * j, -j * (2.4 - .4 * t), -.05 * j) for j in range(4)], 'scarf')
        for j, b in enumerate(bs):
            a, L1 = b.pivot, 2.4 - .4 * t
            w0, w1 = .85 + .12 * j, .85 + .12 * (j + 1)
            b.surface([[a + V(w0, 0, 0), a + V(-w0, 0, 0)], [a + V(w1 - .15, -L1, -.05), a + V(-w1 - .15, -L1, -.05)]], mt + (hem(TR, .5) if j == 2 else L()), smooth=False, name='sash')


def neck_roll(k, r, r0, r1, y, trim=None, front=26):
    """前の割れた立ち襟（厚みのある帯）"""
    c, mt = k.m['chest'], cloth(r, fold=.5)
    a = (front, 360 - front)
    c.lathe([(r1, y), (r1 - .25, y - 1.0), (r0, y - 2.2)], mt + (hem(trim, .5, sides='t', line=False) if trim else L()), center=(0, 0, .2), segs=14, square=.38, arc=a, smooth=False, name='neckroll')
    c.lathe([(r1 - .6, y), (r1, y)], mt + tone(.08), center=(0, 0, .2), segs=14, square=.38, arc=a, smooth=False, two_sided=True, name='neckroll')
    c.lathe([(r0 - .5, y - 2.2), (r1 - .75, y - 1.0), (r1 - .6, y)], mt + tone(-.16), center=(0, 0, .2), segs=14, square=.38, arc=a, smooth=False, two_sided=True, name='neckroll')


# ---- 上に羽織る物 ---------------------------------------------------------------
HAO = 'c.haori'


@part('outer/haori')
def x_haori(k):
    """羽織"""
    k.haori(HAO, TR, lining='c.accent')


@part('outer/kamishimo')
def x_kamishimo(k):
    """肩衣。張った肩が横へ突き出し、前は腰へ絞る"""
    m = k.m
    mt = cloth(HAO, fold=.25, drape=.2) + L(lambda c: c.tone.__setitem__(c.si % 4 == 0, c.tone[c.si % 4 == 0] - .10))
    ln = hem(None, .5, sides='lr', delta=.12)
    up = [(25.1, 1.5, 8.6), (24.2, 1.45, 8.2), (21.4, 1.2, 5.0), (18.0, .9, 3.5)]
    lo = [(18.0, .9, 3.5), (12.6, .35, 2.7)]
    m['chest'].surface([[(x1, y, -2.62 - .05 * (y < 24.5)), (x0, y, -2.70 - .05 * (y < 24.5))] for y, x0, x1 in up], mt + ln, smooth=False, name='kata')
    m['torso'].surface([[(x1, y, -2.67), (x0, y, -2.75)] for y, x0, x1 in lo], mt + ln, smooth=False, name='kata')
    m['chest'].surface([[(.02, y, 2.72), (x1, y, 2.62)] for y, x0, x1 in up], mt + hem(None, .5, sides='r', delta=.12), smooth=False, name='kata')
    m['torso'].surface([[(.02, y, 2.72), (x1, y, 2.67)] for y, x0, x1 in lo], mt + hem(None, .5, sides='r', delta=.12), smooth=False, name='kata')
    m['chest'].surface([[(8.6, 25.1, 2.62), (1.5, 25.1, 2.72)], [(8.6, 25.1, -2.62), (1.5, 25.1, -2.70)]], mt + tone(.06), smooth=False, name='kata')

    def late():
        m['chest'].cbox((-2.7, 21.6, -2.86), (1.5, 1.5, .12), cloth(TR, fold=.1), rot=(0, 0, 45), name='mon')
        m['chest'].cbox((2.7, 21.6, -2.86), (1.5, 1.5, .12), cloth(TR, fold=.1), rot=(0, 0, 45), name='mon')
        m['chest'].cbox((0, 22.0, 2.86), (1.8, 1.8, .12), cloth(TR, fold=.1), rot=(0, 0, 45), name='mon')
    k.late.append(late)


@part('outer/vest')
def x_vest(k):
    """刺し子の胴衣。忍の里の揃い"""
    k.vest('c.haori', TR, 'c.plate', emblem=None, shoulders=False, high=False)
    neck_roll(k, HAO, 3.55, 4.55, 25.3, trim=TR)


@part('outer/vest_light')
def x_vest2(k):
    """刺し子の袖無し。前を紐で留める"""
    m, i = k.m, .55

    def sashi(c):
        c.tone[(c.si % 3 == 0) & (c.ti % 2 == 0)] += .13

    def front(c):
        if c.face == 'n':
            c.a[np.abs(c.s) < .55] = 0
            c.fill(TR, (np.abs(c.s) >= .55) & (np.abs(c.s) < 1.1), .55)
    mt = cloth(HAO, fold=.35) + L(sashi, front)
    m['chest'].box((-4, 17.9, -2), (4, 24, 2), mt, inflate=i, occlude=False, name='vest')
    m['torso'].box((-3.9, 12.9, -2), (3.9, 18.5, 2), mt + hem(TR, .5), inflate=i - .04, occlude=False, name='vest')
    m['arm_r'].taper((4.0, 23.4, -2.3), (6.6, 24.75, 2.3), cloth(HAO, fold=.3) + hem(TR, .5, sides='lr'), top=(.8, .92), rot=(0, 0, -6), name='vest')
    collar3d(k, TR)
    k.late.append(lambda: [m['chest'].box((-1.6, y, -2.85), (1.6, y + .4, -2.6), rope('c.cord', along='x'), name='himo') for y in (22.0, 19.4)] + [m['chest'].cbox((0, y + .2, -2.95), (.8, .8, .4), rope('c.cord', along='x'), rot=(0, 0, 45), name='himo') for y in (22.0, 19.4)])


def shoulder_cloth(k, r, torn=False):
    """外套の肩。前まで回り込んで胸で留まる"""
    mt = cloth(r, fold=.9, drape=.6) + (hole(ragged(1.6, .9)) if torn else hem(TR, .5))
    k.m['chest'].lathe([(3.4, 24.8), (5.2, 24.3), (6.9, 23.0), (7.6, 20.8)], mt, center=(0, 0, .2), segs=12, arc=(24, 336), square=.34, smooth=True, two_sided=True, name='capeshoulder')


@part('outer/cape', drop=['nawa_ushiro*'])
def x_cape(k):
    """肩から落ちる外套"""
    k.nomirror = True
    k.cape(HAO, trim=TR, length=15)
    neck_roll(k, HAO, 3.7, 4.9, 25.6, trim=TR)
    shoulder_cloth(k, HAO)
    k.m['chest'].cbox((0, 23.3, -3.2), (1.2, 1.2, .5), steel('c.fitting', period=3), rot=(0, 0, 45), name='clasp')


@part('outer/cape_ragged', drop=['nawa_ushiro*'])
def x_cape_r(k):
    """裂けた外套"""
    k.nomirror = True
    k.cape(HAO, ragged_=True, length=16)
    neck_roll(k, HAO, 3.7, 4.9, 25.4)
    shoulder_cloth(k, HAO, True)


def ring_sheet(k, y0, y1, r0, r1, n, mt, name, z0=2.9, z1=3.4, notch=.5, sq=.45):
    """胴を囲む筒布の板（角丸の四角）。n=周の分割"""
    rows = []
    for j in range(3):
        t = j / 2
        w, z = r0 + (r1 - r0) * t, z0 + (z1 - z0) * t
        row = []
        for q in range(n + 1):
            a = math.radians(-180 + notch * 360 / n + (360 - 2 * notch * 360 / n) * q / n) + math.pi
            x_, z_ = -math.sin(a), -math.cos(a)
            f = (abs(x_) ** 5 + abs(z_) ** 5) ** (-1 / 5)
            row.append((x_ * f * w, y0 + (y1 - y0) * t, z_ * f * z + (.16 if q % 2 else -.10) * t))
        rows.append(row)
    return rows


@part('outer/kappa', drop=['nawa_ushiro*'])
def x_kappa(k):
    """縞の道中合羽。旅人の外套。四方の裾が別々に揺れる"""
    m = k.m
    k.nomirror = True
    mt = cloth(HAO, fold=.7, drape=.8)
    m['chest'].lathe([(3.1, 24.7), (4.7, 24.35), (6.4, 23.2), (7.6, 21.2)], mt, center=(0, 0, .2), segs=12, square=.32, smooth=True, two_sided=True, name='kappa')
    m['chest'].lathe([(4.6, 25.6), (4.95, 25.0), (4.3, 24.0)], cloth(TR, fold=.4), center=(0, 0, .2), segs=12, square=.35, two_sided=True, name='kappaeri')
    # 裾: 前左右・横左右・後ろの5枚
    R = lambda a, r, y: V(-r * math.sin(a), y, -r * math.cos(a) * .86 + .2)
    for q, (a0, a1) in enumerate(((8, 62), (62, 118), (118, 242), (242, 298), (298, 352))):
        am = math.radians((a0 + a1) / 2)
        f = lambda a: (abs(math.sin(a)) ** 4.6 + abs(math.cos(a)) ** 4.6) ** (-1 / 4.6)
        n = 4 if q == 2 else 2
        b1 = m.bone(f'kappa_{"abcde"[q]}_1', 'chest', R(am, 7.5 * f(am) * .93, 21.4), dyn=dict(stiff=.30, damp=.72, grav=.5, drag=.45, limit=[34, 10, 34]))
        b2 = m.bone(f'kappa_{"abcde"[q]}_2', b1.name, R(am, 8.1 * f(am) * .93, 16.6), dyn=dict(stiff=.26, damp=.74, grav=.5, drag=.5, limit=[40, 10, 40]))
        aa = [math.radians(a0 - (2 if q else 0) + (a1 - a0 + (2 if q else 0) + (2 if q < 4 else 0)) * i / n) for i in range(n + 1)]
        g = lambda y, r: [R(a, r * f(a) * .93, y) for a in aa]
        b1.surface([g(21.5, 7.5), g(19, 7.9), g(16.5, 8.1)], mt, smooth=True, name='kappa')
        b2.surface([g(16.6, 8.1), g(13.8, 8.35), g(11.0, 8.5)], mt + hem(TR, .5), smooth=True, name='kappa')
    m['chest'].cbox((0, 23.6, -4.6), (1.0, 1.0, .5), wood('c.wood'), name='kappahimo')


@part('outer/mino', drop=['nawa_ushiro*'])
def x_mino(k):
    """蓑。藁を三段に葺く"""
    m = k.m
    k.nomirror = True
    st = lambda s, t=.5: straw('c.straw', seed=s, bind=0, tone=t) + hole(ragged(2.2, 2.6, 3 + s))
    f = lambda a: (abs(math.sin(a)) ** 4.6 + abs(math.cos(a)) ** 4.6) ** (-1 / 4.6)

    def ring(y, r, z=.9, n=16, a0=14, a1=346, jit=0):
        return [V(-r * math.sin(a) * f(a), y - (.5 if (i + jit) % 2 else 0), -r * math.cos(a) * f(a) * z + .2) for i, a in enumerate(np.radians(np.linspace(a0, a1, n + 1)))]
    m['chest'].surface([ring(25.0, 3.4), ring(24.3, 5.4), ring(21.4, 7.6, jit=1)], st(1, .56), smooth=False, name='mino')
    m['chest'].lathe([(3.4, 25.5), (3.95, 25.1), (3.7, 24.5)], rope('c.straw', along='x', pitch=1.2), center=(0, 0, .2), segs=14, square=.3, name='minoeri')
    m['chest'].surface([ring(22.6, 6.5), ring(20.6, 7.2), ring(17.2, 7.7, jit=1)], st(2, .48), smooth=False, name='mino')
    b = m.bone('mino_1', 'torso', (0, 18.4, 3), dyn=dict(stiff=.36, damp=.68, grav=.35, drag=.35, limit=[22, 10, 14]))
    b.surface([ring(18.6, 6.5, n=10, a0=62, a1=298), ring(15.4, 7.1, n=10, a0=62, a1=298), ring(11.0, 7.5, n=10, a0=62, a1=298, jit=1)], st(3, .43), smooth=False, name='mino')
    for s in (1, -1):
        c = m.bone('mino_f' + ('a' if s > 0 else 'b'), 'torso', (s * 3, 18.4, -4.4), dyn=dict(stiff=.36, damp=.68, grav=.35, drag=.35, limit=[22, 10, 14]))
        r = (14, 74) if s < 0 else (286, 346)
        c.surface([ring(18.5, 6.5, n=4, a0=r[0], a1=r[1]), ring(15.4, 7.0, n=4, a0=r[0], a1=r[1]), ring(11.6, 7.3, n=4, a0=r[0], a1=r[1], jit=1)], st(4 + s, .45), smooth=False, name='mino')
    m['chest'].cbox((0, 24.0, -4.0), (1.4, .7, .6), rope('c.cord', along='x'), name='minohimo')


@part('outer/apron')
def x_apron(k):
    """前掛け（店の者・職人）"""
    k.nomirror = True
    k.apron('c.haori', TR)
    for s in (1, -1):
        k.m['chest'].box((s * 2.3, 17.2, -2.9), (s * 3.0, 24.5, -2.68), cloth(TR, fold=.3), rot=(0, 0, s * -3), name='apronstrap')
        k.m['chest'].box((s * 2.4, 24.25, -2.85), (s * 3.1, 24.5, 2.6), cloth(TR, fold=.3), name='apronstrap')


@part('outer/apron_waist')
def x_apron2(k):
    """腰だけの前垂れ"""
    m = k.m
    k.nomirror = True
    mt = cloth(HAO, fold=.6, drape=.5) + hem(TR, .5) + L(lambda c: c.fill(TR, (np.hypot(c.X - c.wpx / 2, c.Y - 3.6) < 1.5) & (np.hypot(c.X - c.wpx / 2, c.Y - 3.6) > .9), .56))
    b = m.bone('apron_1', 'hips', (0, 12.8, -2.8), dyn='cloth')
    b.surface([[(3.6, 13.2 - i * 1.8, -2.75 - .12 * i), (0, 13.2 - i * 1.8, -2.95 - .14 * i), (-3.6, 13.2 - i * 1.8, -2.75 - .12 * i)] for i in range(5)], mt, smooth=False, name='apron')
    k.belt(TR, y=12.5, h=.9, infl=.72, knot='back', tails=2, tail_len=4)


@part('outer/tasuki')
def x_tasuki(k):
    """襷掛け。背で十字"""
    m = k.m
    for s in (1, -1):
        m['chest'].box((-.4, 17.2, 2.55 + .1 * s), (.4, 26.4, 2.75 + .1 * s), cloth('c.cord', fold=.3), rot=(0, 0, s * 38), pivot=(0, 21.2, 0), name='tasuki')
        m['chest'].box((s * 3.0, 18.9, -2.66), (s * 3.8, 24.5, -2.44), cloth('c.cord', fold=.3), rot=(0, 0, s * -4), name='tasuki')
        m['chest'].box((s * 3.0, 24.25, -2.6), (s * 3.8, 24.5, 2.8), cloth('c.cord', fold=.3), name='tasuki')
    k.nomirror = True


def wound(r='c.accent', torn=False):
    """首に巻いた布。巻き目に沿った深い折り"""
    def fn(c):
        c.base(r, .5)
        q = c.t * 2.6 + c.s * .16 + np.sin(c.s * .5) * .5
        f = q % 1
        c.tone += np.interp(f, [0, .2, .55, 1], [-.20, .10, .08, -.10])
        c.fine += np.where((c.si + c.ti) % 2 == 0, .014, -.014)
        c.edge = .4
    return L(fn)


def scarf(k, tails=2, seg=5, length=14, width=3.0, torn=False, side=-1):
    m, c, r0 = k.m, k.m['chest'], 4.25
    k.nomirror = True
    c.lathe([(r0 - .15, 25.8), (r0 + .4, 25.4), (r0 + .5, 24.7), (r0 + .1, 24.0)], wound(), center=(0, 0, 0), segs=16, square=.38, smooth=True, name='scarf')
    c.lathe([(r0 + .2, 24.75), (r0 + .85, 24.3), (r0 + .9, 23.5), (r0 + .1, 22.7), (r0 - 1.6, 22.5)], wound(), center=(0, 0, -.15), segs=16, square=.30, smooth=True, name='scarf')
    c.lathe([(r0 - .2, 24.4), (r0 + .55, 23.9), (r0 + .4, 22.9), (r0 - 1.2, 22.1)], wound() + tone(-.04), center=(side * .5, -.3, -.55), segs=16, square=.22, arc=(-70, 70), smooth=True, name='scarf')
    z, x0 = r0 + .5, side * 1.6
    mt = cloth('c.accent', fold=.9, slant=.12, drape=.4)
    c.cbox((x0, 23.7, z), (2.0, 1.9, 1.3), wound(), rot=(10, 0, 14 * side), name='scarfknot')
    for t in range(tails):
        s = side if t == 0 else side * -.2
        L1 = length * (1 - .22 * t) / seg
        pts = [V(x0 + s * .5 + t * .5 * -side, 23.5 - i * L1 * .92, z + .35 + i * L1 * .30 + .25 * t) for i in range(seg + 1)]
        for i, b in enumerate(m.chain('scarf' + 'ab'[t], 'chest', pts, 'scarf')):
            w0, w1 = (width * (.62 + .10 * i)) / 2, (width * (.62 + .10 * (i + 1))) / 2
            a, e = pts[i], pts[i + 1]
            g = [[a + (e - a) * f + V(-(w0 + (w1 - w0) * f), 0, 0), a + (e - a) * f + V(0, 0, .22 * (1 if i % 2 else -1)), a + (e - a) * f + V(w0 + (w1 - w0) * f, 0, 0)] for f in (0, .5, 1)]
            l = mt + hem(None, .5, sides='lr', delta=.07, line=False)
            if i == seg - 1:
                l = mt + (hole(ragged(3.0, 1.0, 5 + t)) if torn else hem(TR, .5) if width > 2.8 else hem(None, .5))
            b.surface(g, l, name='scarftail')


# ---- 首 ---------------------------------------------------------------------
@part('neck/scarf')
def n_scarf(k):
    """長く流れる首巻き"""
    k.nomirror = True
    scarf(k)


@part('neck/scarf_ragged')
def n_scarf_r(k):
    """裾の裂けた首巻き"""
    k.nomirror = True
    scarf(k, torn=True, length=16, width=3.4)


@part('neck/wrap')
def n_wrap(k):
    """首に巻いた布。端は短い"""
    k.nomirror = True
    scarf(k, tails=1, seg=2, length=4.5, width=2.6, side=1)


@part('neck/tenugui')
def n_tenugui(k):
    """肩に掛けた手拭い"""
    k.nomirror = True
    m = k.m
    mt = cloth('c.accent', fold=.5) + hem(None, .5)
    m['chest'].lathe([(3.5, 25.0), (4.1, 24.7), (4.0, 23.9), (3.0, 23.5)], cloth('c.accent', fold=.8), center=(0, 0, .1), segs=12, square=.35, name='tenugui')
    for s in (1, -1):
        b = m.bone('tenugui_' + ('a' if s > 0 else 'b'), 'chest', (s * 2.4, 23.6, -3.2), dyn='scarf')
        b.surface([[(s * 2.4 + .95, 24.2 - j * 1.6, -3.4 + (.0 if j else .5)), (s * 2.4 - .95, 24.2 - j * 1.6, -3.4 + (.0 if j else .5))] for j in range(4 if s > 0 else 3)], mt, smooth=False, name='tenugui')


@part('neck/fur')
def n_fur(k):
    """毛皮の襟巻き（山賊・北の者）"""
    k.nomirror = True
    c = k.m['chest']
    rng = np.random.default_rng(6)
    c.lathe([(4.2, 25.6), (5.4, 24.8), (5.7, 23.6), (4.6, 22.6), (3.0, 22.2)], fur('c.fur', length=1.4), center=(0, 0, .1), segs=14, square=.32, smooth=True, name='fur')
    for q in range(22):
        a = 2 * math.pi * q / 22 + rng.uniform(-.1, .1)
        f = (abs(math.sin(a)) ** 5 + abs(math.cos(a)) ** 5) ** -.2
        x, z = -math.sin(a) * f, -math.cos(a) * f
        L1 = rng.uniform(1.2, 2.2)
        c.tube([(x * 4.8, 24.2, z * 4.8), (x * 5.9, 23.4, z * 5.9), (x * 6.1, 23.4 - L1, z * 6.1)], [.95, .8, .05], fur('c.fur', length=1.2, tone=.45 + .1 * (q % 3)), segs=4, n=2, squash=.6, smooth=False, name='fur')
