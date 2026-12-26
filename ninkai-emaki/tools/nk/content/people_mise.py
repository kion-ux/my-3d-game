"""店の人の持ち物と身なり: 眼鏡・面布・鍛冶の手拭い・印入りの前掛け・商いの手道具（te/…）・行商の笈。

te/ の物は、腕を下ろした姿で手（(±6, 12.6, 0)）に握らせる。前腕を上げると -Z だった側が上になる。骨 te_r / te_l は、画面や歩きで隠せる。
"""
import math

import numpy as np

from ..model import V
from ..paint import *
from .mise_mon import ALL as MON
from .mise_mon import mon
from .people import part
from .people_armor import solo
from .people_top import HAO, TR

A, WO, LQ, CO = 'c.accent', 'c.wood', 'c.lacquer', 'c.cord'


def seal(name, r, size, at=None, tone=.6, face=None):
    """印を一つ抜く。at=中心(px)"""
    def fn(c):
        if face is not None and c.face not in tuple(face):
            return
        cx, cy = at or (c.wpx / 2, c.hpx / 2)
        n = max(8, int(round(size * c.dens)))
        g = mon(name, n)
        x, y = np.floor((c.X - cx + size / 2) * c.dens).astype(int), np.floor((c.Y - cy + size / 2) * c.dens).astype(int)
        ok = (x >= 0) & (y >= 0) & (x < n) & (y < n)
        m = np.zeros_like(ok)
        m[ok] = g[y[ok], x[ok]] > .5
        c.fill(r, m, tone)
    return L(fn)


# ---- 顔 ---------------------------------------------------------------------

def megane(k, y, r, w, half=False):
    h = k.m['head']
    z = -4.62
    for s in (1, -1):
        cx = s * 2.05
        fr = brass('shinchu', period=3)
        n = 8
        for i in range(n if not half else n // 2 + 1):          # 縁は短い角材を輪に並べる
            a = math.tau * i / n + (math.pi if half else 0)
            p = V(cx + r * math.cos(a), y + r * math.sin(a), z)
            h.cbox(p, (w, r * .84, .34), fr, rot=(0, 0, math.degrees(a)), name='fuchi')
        if half:
            h.box((cx - r, y - .14, z - .15), (cx + r, y + .14, z + .15), fr, name='fuchi')
        h.box((s * 4.02, y - .2, z), (s * 4.32, y + .2, .6), fr, name='tsuru')
        h.box((cx + s * r, y - .2, z), (s * 4.32, y + .2, z + .3), fr, name='tsuru')
        # 光の一筋だけを置く。玉そのものは描かない（目が見える）
        h.box((cx - .95, y + .15, z - .06), (cx - .55, y + .95, z), flat('shiro', .95), rot=(0, 0, -24), name='hikari') if not half else None
    h.box((-.62, y + .25, z - .1), (.62, y + .6, z + .2), brass('shinchu', period=3), name='hashi')


@solo('mask/megane')
def m_megane(k):
    """真鍮の丸眼鏡"""
    megane(k, 27.6, 1.5, .36)


@solo('mask/megane_hana')
def m_megane_hana(k):
    """鼻先へずらした半月の眼鏡。年寄りの読み物用"""
    megane(k, 26.5, 1.45, .34, half=True)


@solo('mask/menpu')
def m_menpu(k):
    """読み手の面布。額の紐から垂らした白布に、筆で一つ目を描く。顔は誰も見たことがない"""
    h = k.m['head']
    h.box((-4.5, 29.6, -4.5), (4.5, 30.5, 4.5), {'u': None, 'd': None, '*': cloth(CO, fold=.3)}, name='himo')

    def me(c):
        x, y = c.X - c.wpx / 2, c.Y - 3.5
        lid = np.abs(y) - 1.55 * np.sqrt(np.clip(1 - (x / 3.4) ** 2, 0, 1))
        c.fill('sumi', (np.abs(lid) < .34) & (np.abs(x) < 3.5), .3)
        c.fill('sumi', np.hypot(x, y) < .95, .25)
        c.fill('shu', np.hypot(x, y) < .4, .55)
        for i, a in enumerate((-2.0, 0, 2.0)):
            c.fill('sumi', (np.abs(x - a - (y - 2) * .12 * (i - 1)) < .24) & (y > 1.9) & (y < 3.6 - abs(i - 1) * .7), .3)
    b = k.m.bone('menpu_1', 'head', (0, 30.0, -4.55), dyn='cloth')
    b.surface([[(3.75, 30.2 - i * 1.85, -4.75 - .16 * i), (0, 30.2 - i * 1.85, -5.0 - .2 * i), (-3.75, 30.2 - i * 1.85, -4.75 - .16 * i)] for i in range(5)], paper('washi', tone=.62) + hem(None, .35) + L(me), smooth=False, name='menpu')


@solo('head/tenugui_kaji', drop=['hair_bangs'])
def h_tenugui(k):
    """鍛冶の手拭い。額から頭を包んで後ろで絞る。煤と汗のしみ"""
    h, i = k.m['head'], .56
    mt = lambda s: cloth('c.inner', fold=.9, seed=s, slant=.4) + dirt('sumi', 1.2, .35, seed=s)
    h.taper((-4 - i, 28.9, -4 - i), (4 + i, 33.0, 4 + i), {'d': None, '*': mt(1) + stripe(A, 1.0, 1.7, axis='t')}, top=(.88, .88), name='cloth')
    h.taper((-4.8, 28.7, -4.95), (4.8, 30.1, 4.9), {'u': None, 'd': None, '*': mt(2) + tone(.05) + stripe(A, .3, .7, axis='t')}, top=(.97, .97), name='fold')
    h.cbox((0, 29.4, 5.1), (2.0, 1.7, 1.2), mt(3), rot=(0, 0, 8), name='knot')
    for s in (1, -1):
        b = k.m.bone(f'kaji_{"r" if s > 0 else "l"}', 'head', (s * .5, 29.0, 5.4), dyn='cloth')
        b.surface([[(s * (.2 + .5 * j), 29.4 - j * 1.4, 5.3 + j * .5), (s * (1.9 + .55 * j), 29.4 - j * 1.4, 5.0 + j * .45)] for j in range(4)], mt(4), smooth=False, name='tail')


# ---- 前掛け -----------------------------------------------------------------

def maekake(name):
    @part('outer/maekake_' + name)
    def f(k):
        m = k.m
        k.nomirror = True
        mt = cloth(HAO, fold=.45, drape=.4) + hem(TR, .45) + seal(name, 'c.inner', 5.2, tone=.62)
        b = m.bone('maekake_1', 'hips', (0, 13.4, -2.8), dyn='cloth')
        b.surface([[(3.9, 13.8 - i * 1.75, -2.8 - .1 * i), (0, 13.8 - i * 1.75, -3.02 - .12 * i), (-3.9, 13.8 - i * 1.75, -2.8 - .1 * i)] for i in range(6)], mt, smooth=False, name='maekake')
        k.belt(TR, y=13.0, h=.95, infl=.74, knot='back', tails=2, tail_len=4)


for _n in MON:
    maekake(_n)


# ---- 手道具 -----------------------------------------------------------------

def hand(k, s):
    return k.m.bone('te_r' if s > 0 else 'te_l', 'hand_r' if s > 0 else 'hand_l', (s * 6, 12.6, 0))


@solo('te/makimono')
def t_makimono(k):
    """読みかけの巻物。左手の芯から、もう一方の芯まで開いている"""
    b = hand(k, -1)
    y, z0, z1 = 12.4, -2.6, -11.2

    def moji(c):
        n = 7
        for i in range(n):
            x0 = c.wpx * (i + .9) / (n + .8)
            ln = .82 - .3 * ((i * 7) % 5) / 5
            c.fill('sumi', (np.abs(c.X - x0) < .2) & (c.V > .08) & (c.V < ln) & (np.sin(c.Y * 5.1 + i * 2) > -.45), .32)
        c.fill('shu', (np.abs(c.X - .9) < .55) & (np.abs(c.Y - c.hpx + 1.3) < .55), .5)
    b.surface([[(-10.6, y + .5 * math.sin(i * 1.0), z0 + (z1 - z0) * i / 3), (-1.4, y + .5 * math.sin(i * 1.0), z0 + (z1 - z0) * i / 3)] for i in range(4)][::-1], paper('washi', tone=.6) + L(moji), smooth=False, name='kami')
    for z, r in ((z0, 1.05), (z1, .8)):
        b.tube([(-11.0, y, z), (-1.0, y, z)], r, paper('washi', tone=.5) + stripe('c.trim', 0, .6, axis='s'), segs=6, n=1, smooth=False, name='maki')
        for x in (-11.7, -.3):
            b.cbox((x, y, z), (1.0, r * 1.1, r * 1.1), lacquer(LQ), name='jiku')


@solo('te/tsuchi')
def t_tsuchi(k):
    """小槌。柄は手ずれで黒い"""
    b = hand(k, 1)
    b.box((5.55, 12.2, -8.4), (6.45, 13.0, 3.0), wood(WO, axis='z') + tone(-.05), name='e')
    b.box((5.0, 10.4, -9.9), (7.0, 15.0, -8.0), steel('c.plate', period=5) + hem(None, .4), name='atama')
    b.box((4.8, 10.0, -10.1), (7.2, 10.8, -7.8), steel('c.plate', period=3, tone=.6), name='tsura')


@solo('te/soroban')
def t_soroban(k):
    """手のひらの算盤"""
    b = hand(k, -1)
    x0, x1, y0, y1, z = -11.4, -2.2, 9.6, 14.2, -3.0
    b.box((x0, y0, z), (x1, y1, z + .35), wood('kuri', axis='x', tone=.34), name='ita')
    for a in ((x0, y0, x1, y0 + .5), (x0, y1 - .5, x1, y1), (x0, y0, x0 + .5, y1), (x1 - .5, y0, x1, y1), (x0, y1 - 1.75, x1, y1 - 1.4)):
        b.box((a[0], a[1], z - .75), (a[2], a[3], z + .1), lacquer(LQ), name='waku')
    n = 9
    for i in range(n):
        x = x0 + .9 + i * (x1 - x0 - 1.8) / (n - 1)
        up = (i * 5 % 4)
        for j in range(4):
            yy = y0 + .72 + j * .5 + (.42 if j >= up else 0)
            b.cbox((x, yy, z - .45), (.72, .4, .62), wood(WO, tone=.55), name='tama')
        b.cbox((x, y1 - (.78 if i % 3 else 1.12), z - .45), (.72, .4, .62), wood(WO, tone=.55), name='tama')


@solo('te/hataki')
def t_hataki(k):
    """はたき。細く裂いた古布"""
    b = hand(k, 1)
    b.box((5.65, 12.3, -12.6), (6.35, 13.0, 3.6), wood(0xA59A55, axis='z'), name='e')
    b.cbox((6, 12.65, -12.4), (1.3, 1.3, 1.6), rope(CO, along='z', pitch=.8), name='nawa')
    for i in range(7):
        a = math.tau * i / 7
        p, q = V(math.cos(a), math.sin(a), 0), V(-math.sin(a), math.cos(a), 0)
        o = V(6, 12.65, -12.6)
        t = k.m.bone(f'hataki_{i}', 'te_r', tuple(o + p * .3), dyn='cloth')
        t.surface([[o + p * (.35 + .75 * j) + q * .62 + V(0, 0, -.2 - 1.75 * j + .3 * j * j), o + p * (.35 + .75 * j) - q * .62 + V(0, 0, -.2 - 1.75 * j + .3 * j * j)] for j in range(4)],
                  cloth((A, 'c.inner', TR)[i % 3], fold=.6, seed=i), smooth=False, name='sakiori')


@solo('te/nyuubachi')
def t_nyuubachi(k):
    """摺り鉢を左手に、杵を右手に。鉢には摺りかけの青い薬"""
    b = hand(k, -1)
    b.lathe([(2.9, 0), (3.1, -.5), (2.7, -2.4), (1.5, -3.5), (1.5, -4.1)], stone('ishi', tone=.6), center=(-5.4, 11.6, -7.0), axis='z', segs=8, smooth=False, caps=(False, True), name='hachi')
    b.lathe([(.05, 0), (2.65, 0), (2.9, .7)], stone('matsu', tone=.6), center=(-5.4, 11.6, -6.3), axis='z', segs=8, smooth=False, name='kusuri')
    r = hand(k, 1)
    r.taper((5.4, 12.0, .8), (6.6, 13.2, 7.2), stone('ishi', tone=.66), name='kine')
    r.cbox((6, 12.6, .4), (1.9, 1.9, 1.5), stone('ishi', tone=.6), name='kine')


@solo('te/obon')
def t_obon(k):
    """塗りの丸盆に、湯呑み二つと団子の皿"""
    b = hand(k, -1)
    c = V(-4.6, 10.6, -3.0)
    b.lathe([(4.7, .75), (4.9, .75), (4.5, 0), (.05, 0)], lacquer('shu', tone=.4), center=c, axis='z', segs=10, smooth=False, name='bon')
    b.lathe([(.05, .15), (4.4, .15), (4.7, .75)], lacquer(LQ, tone=.4), center=c, axis='z', segs=10, smooth=False, name='bon')
    for x, y in ((-2.4, .9), (-1.7, -2.0)):
        b.lathe([(.85, 2.1), (.95, 2.1), (.9, .15)], porcelain(tone=.6) + stripe('ai', .5, .8, axis='t'), center=c + V(x, y, 0), axis='z', segs=8, smooth=False, name='yunomi')
        b.lathe([(.05, 1.75), (.85, 1.75), (.86, 2.1)], flat('matsu', .55), center=c + V(x, y, 0), axis='z', segs=8, smooth=False, name='cha')
    b.lathe([(.05, .35), (1.7, .35), (2.0, .6), (1.7, .15)], porcelain(tone=.55), center=c + V(1.7, 0, 0), axis='z', segs=8, smooth=False, name='sara')
    for i in range(2):
        y = c[1] - .8 + i * 1.6
        b.box((c[0] - .1, y - .1, c[2] - 1.2), (c[0] + 4.2, y + .1, c[2] - 1.0), wood(0xA59A55, axis='x'), name='kushi')
        for j, col in enumerate(('momo', 'shiro', 'matsu')):
            b.cbox((c[0] + .7 + j * 1.05, y, c[2] - 1.1), (1.0, 1.0, 1.0), porcelain(tone=.6) + color(col), rot=(0, 0, 45 * (j % 2)), name='dango')


@solo('te/tanmono')
def t_tanmono(k):
    """反物。芯から布がひと巻き垂れる"""
    b = hand(k, -1)
    b.tube([(-9.0, 11.6, -3.6), (-.6, 11.6, -3.6)], 1.55, cloth('c.accent', fold=.2) + wagara('asanoha', 'c.inner', .6), segs=8, n=1, smooth=False, name='tan')
    for x in (-9.3, -.3):
        b.cbox((x, 11.6, -3.6), (.6, 1.1, 1.1), wood(WO, tone=.6), name='shin')
    t = k.m.bone('tan_1', 'te_l', (-4.8, 13.0, -4.0), dyn='cloth')
    t.surface([[(-8.8, 13.0 + .5 * math.sin(j * .9), -4.2 + j * 1.9), (-.8, 13.0 + .5 * math.sin(j * .9), -4.2 + j * 1.9)] for j in range(6)], cloth('c.accent', fold=.3) + wagara('asanoha', 'c.inner', .6) + hem(TR, .4), smooth=False, name='nuno')


@solo('te/tsue')
def t_tsue(k):
    """旅の杖。鈴と短冊を結ぶ"""
    b = hand(k, 1)
    b.box((5.6, 12.2, -13.5), (6.4, 13.0, 15.5), wood(WO, axis='z', tone=.45), name='tsue')
    b.cbox((6, 12.6, -13.9), (1.4, 1.4, 1.3), wood(WO, tone=.36), rot=(0, 0, 20), name='kashira')
    b.cbox((6, 12.6, -10.6), (1.25, 1.25, 1.1), rope(A, along='z', pitch=.8), name='himo')
    b.cbox((6, 12.6, 15.2), (1.1, 1.1, 1.4), steel('c.fitting', period=3), name='ishizuki')


# ---- 笈 ---------------------------------------------------------------------

@solo('gear/oi')
def g_oi(k):
    """行商の笈。頭より高い背負い枠に、抽斗・巻いた敷物・日傘・風車・瓢箪・提灯まで積む。遠目にも行商人と分かる影"""
    m = k.m
    b = m['chest']
    z = 2.9
    for s in (1, -1):
        b.box((s * 3.9, 9.6, z), (s * 4.7, 36.2, z + .9), wood(WO), name='hashira')
        b.box((s * 3.9, 9.6, z + 5.0), (s * 4.7, 33.0, z + 5.8), wood(WO), name='hashira')
        b.box((s * 2.2, 17.6, -2.95), (s * 3.2, 24.8, -2.65), leather() + stitch('kin', .25, 'lr'), name='strap')
        b.box((s * 2.2, 24.4, -2.9), (s * 3.2, 24.8, z + .2), leather(), name='strap')
    for y in (10.6, 20.6, 27.4, 32.4):
        b.box((-4.9, y, z + .1), (4.9, y + .7, z + 5.7), wood(WO, axis='x', tone=.56), name='tana')
    # 下段: 四つの抽斗
    b.box((-3.9, 11.3, z + .5), (3.9, 20.6, z + 5.4), wood('kuri', axis='x', tone=.4), name='hako')
    for x in (-1.95, 1.95):
        for y in (13.6, 18.2):
            b.cbox((x, y, z + 5.5), (3.5, 4.0, .5), wood(WO, axis='x', tone=.6) + hem(None, .4), name='hikidashi')
            b.cbox((x, y, z + 5.95), (1.2, .45, .5), brass(period=3), name='te')
    # 中段: 反物と巻物の束、壺
    for i, (x, col) in enumerate(((-2.9, A), (-1.3, 'c.haori'), (.3, 'c.inner'))):
        b.tube([(x, 21.4, z + 3.0), (x, 26.8, z + 3.0)], .78, cloth(col, fold=.2), segs=6, n=1, smooth=False, name='tan')
    b.lathe([(.7, 5.4), (1.0, 5.0), (.7, 4.4), (1.6, 3.0), (1.3, 0)], porcelain(tone=.5) + color('ai'), center=(2.6, 21.3, z + 3.0), segs=8, smooth=False, caps=(True, True), name='tsubo')
    # 上段: 敷物の巻きと、横に差した日傘
    b.tube([(-5.4, 29.7, z + 3.0), (5.4, 29.7, z + 3.0)], 1.55, straw(axis='x', bind=3), segs=8, n=1, smooth=False, name='mushiro')
    b.tube([(-6.6, 34.2, z + 2.0), (6.8, 34.6, z + 2.0)], [1.0, .55], paper('shu', tone=.42) + stripe('washi', 1.0, 1.7, axis='s'), segs=6, n=1, smooth=False, name='kasa')
    # 風車: 帯の先で回る
    f = m.bone('kazaguruma', 'chest', (-4.6, 38.6, z + .2))
    b.box((-4.8, 34.0, z + .3), (-4.4, 38.6, z + .7), wood(0xA59A55), name='jiku')
    for i in range(4):
        a = math.tau * i / 4 + .3
        c = V(-4.6, 38.6, z - .1)
        p, q = V(math.cos(a), math.sin(a), 0), V(-math.sin(a), math.cos(a), 0)
        f.surface([[c, c + p * 2.5], [c + q * 1.1, c + p * 2.1 + q * 1.6 + V(0, 0, -.7)]], paper(('shu', 'washi', 'kin', 'ai')[i], tone=.55), smooth=False, name='hane')
    f.cbox((-4.6, 38.6, z - .2), (.6, .6, .5), brass(), name='shin')
    # 提灯と瓢箪
    p = V(6.0, 32.0, z + 2.6)
    b.box((4.7, 32.2, z + 2.4), (6.4, 32.6, z + 2.8), wood(WO, axis='x'), name='ude')
    d = m.bone('chouchin', 'chest', tuple(p), dyn='pouch')

    def akari(c):
        c.fill('kin', np.ones_like(c.X, bool), .72)
        c.glow[:] = rgb(0xFFC266)
        c.ga[:] = .8
        c.tone[(c.iy % 3) == 0] -= .16
    d.lathe([(.5, -.8), (1.3, -1.5), (1.6, -2.8), (1.3, -4.1), (.5, -4.8)], L(akari), center=p, segs=8, smooth=False, name='chouchin')
    for y in (-.7, -4.9):
        d.cbox(p + V(0, y, 0), (1.3, .4, 1.3), lacquer(LQ), name='wa')
    g = m.bone('hyoutan', 'chest', (-5.2, 21.4, z + 3.4), dyn='pouch')
    g.lathe([(.35, -.3), (.8, -1.0), (.95, -1.6), (.6, -2.3), (1.4, -3.4), (1.2, -4.5), (.3, -5.0)], wood('ki', tone=.6), center=(-5.4, 21.4, z + 3.4), segs=8, smooth=False, name='hyoutan')
    g.cbox((-5.4, 19.2, z + 3.4), (1.4, .4, 1.4), rope(A, along='x', pitch=.8), name='himo')
