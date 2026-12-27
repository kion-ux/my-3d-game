"""七忍夜叉だけが身に着ける物。篠突: 雨笠と長蓑。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from . import people_face as F
from .people import part
from .people_armor import solo
from .people_top import ragged

# ---- 篠突の顔: 重く閉じた瞼、外へ流れる眉、片目を通る古傷、濡れた髪筋、こけた頬
F.EYES['shino'] = (['sttq.', 'tooqt', 'KqoqK', 'xKKKx', '.stss'], 6)
F.BLINK['shino'] = (['sttq.', 'tqqqs', 'sttts', 'KKKKx', 's.sts'], 6)
F.EYES['shino_aku'] = (['sttqq', 'toqqs', 'KKKKK', 'KwHiw', '.tIis', '..tt.'], 6)
F.BROWS['shino'] = ['..bBBb', 'BBb...']
F.MOUTHS['shino'] = ['.MMMM.', 's....s']
F.MARKS['shino_kizu'] = F._m((2, '......Tx........'), (3, '......Tx........'), (4, '.....Tx.........'), (10, '....Tx..........'), (11, '....Tx..........'), (12, '...Tx...........'), (13, '...ox...........'))
F.MARKS['shino_kami'] = F._m((0, '...B........B...'), (1, '..bB........Bb..'), (2, '..B........bB...'), (3, '..b........B....'), (4, '.b.........Bb...'), (5, '............BB..'), (6, '.............bB.'),
                             (7, '..............B.'), (8, '..............B.'), (9, '..............b.'), (10, '.............bb.'), (11, '.............b..'))
F.MARKS['shino_hoho'] = F._m((3, '....qttttttq....'), (6, '.......oo.......'), (7, '.......o........'), (8, '......qo.q......'), (9, '......to.t......'), (10, '......to.t......'), (11, 'tq....tsst....qt'),
                             (12, 'stq..t....t..qts'), (13, 'sstqt......tqtss'), (14, 'ssttq......qttss'), (15, 'sssttqqqqqqttsss'))

F_ = lambda a: (abs(math.sin(a)) ** 4.2 + abs(math.cos(a)) ** 4.2) ** (-1 / 4.2)


def _ring(y, r, z=.88, n=16, a0=14, a1=346, jit=0, d=.5):
    return [V(-r * math.sin(a) * F_(a), y - (d if (i + jit) % 2 else 0), -r * math.cos(a) * F_(a) * z + .2) for i, a in enumerate(np.radians(np.linspace(a0, a1, n + 1)))]


@part('outer/yasha_mino', drop=['nawa_ushiro*'])
def x_mino(k):
    """雨に濡れた長蓑。肩は薄く三段、裾は膝まで届き、七枚に裂けて別々に重く揺れる"""
    m = k.m
    k.nomirror = True
    st = lambda s, t=.5, d=2.4: straw('c.straw', seed=s, bind=0, tone=t) + grad(-.20) + hole(ragged(d, 2.4, 3 + s))
    m['chest'].surface([_ring(25.2, 3.3), _ring(24.5, 5.3), _ring(21.6, 6.9, jit=1, d=.9)], st(1, .60), smooth=False, name='mino')
    m['chest'].lathe([(3.3, 25.9), (4.0, 25.3), (3.7, 24.5)], rope('c.cord', along='x', pitch=1.1), center=(0, 0, .2), segs=14, square=.3, name='minoeri')
    m['chest'].surface([_ring(23.0, 6.0), _ring(20.8, 6.7), _ring(17.0, 7.2, jit=1, d=1.0)], st(2, .52), smooth=False, name='mino')
    # 裾: 前二枚・横二枚・後ろ三枚。二節の骨で重く揺れる
    cuts = ((16, 66), (66, 122), (122, 160), (160, 200), (200, 238), (238, 294), (294, 344))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        n = 4 if a1 - a0 > 45 else 3
        long = (4.4, 5.6, 3.4, 2.4, 3.6, 5.2, 4.8)[q]
        p1 = V(-6.4 * math.sin(am) * F_(am), 18.2, -5.4 * math.cos(am) * F_(am) + .2)
        p2 = V(-7.2 * math.sin(am) * F_(am), 11.6, -6.1 * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.30, damp=.74, grav=.6, drag=.42, limit=[26, 10, 18])
        b1 = m.bone(f'mino_{"abcdefg"[q]}_1', 'torso', p1, dyn=dict(d))
        b2 = m.bone(f'mino_{"abcdefg"[q]}_2', b1.name, p2, dyn=dict(d, stiff=.22, limit=[36, 10, 24]))
        g = lambda y, r, j=0, dd=.5: _ring(y, r, n=n, a0=a0 - 2, a1=a1 + 2, jit=j, d=dd)
        b1.surface([g(18.8, 6.3), g(15.4, 6.9), g(11.4, 7.25)], st(5 + q, .49, 1.0), smooth=False, name='mino')
        b2.surface([g(11.9, 7.2), g(8.6, 7.6), g(long, 7.9, q % 2, 1.5)], st(15 + q, .43, 3.0), smooth=False, name='mino')
    # 肩に残る銀の雨の筋（麻緒の結び）
    for s in (1, -1):
        m['chest'].tube([(s * 1.0, 24.6, -3.9), (s * .7, 23.2, -4.6), (s * .5, 20.6, -4.9)], [.22, .24, .16], rope('c.cord', pitch=1.0), segs=5, n=5, name='minohimo')
    m['chest'].cbox((0, 24.3, -4.3), (1.6, .8, .7), rope('c.cord', along='x'), name='minohimo')


@solo('head/yasha_kasa', drop=['hair_top*', 'topknot*'])
def h_kasa(k):
    """雨笠。身の丈より広く見える薄い円盤。前が深く下がり、目元は影に沈む。縁から麻緒が垂れる"""
    h = k.m['head']
    R = 13.0
    lean = dict(rot=(-8, 0, 0), pivot=(0, 32.5, 0))         # 前へ傾ける

    def ami(c):
        """放射と輪で編んだ菅。古びて縁ほど濃く濡れる"""
        r = np.hypot(c.P[..., 0], c.P[..., 2])
        a = np.arctan2(c.P[..., 0], c.P[..., 2])
        c.base('c.straw', .62)
        c.tone += .10 * (np.sin(a * 48) > .3) - .13 * (np.abs((r / 1.55) % 1 - .5) > .40)
        c.tone -= .30 * np.clip((r - 7.2) / 5, 0, 1) ** 1.4
        c.tone += (c.n3(.8, 6) - .5) * .16
    prof = [(.25, 36.2), (1.4, 35.8), (4.6, 34.0), (8.6, 31.9), (R, 30.0)]
    for a in (0, 120, 240):
        h.lathe(prof, L(ami), segs=6, arc=(a, a + 120), smooth=False, name='hat', center=(0, 0, .1), **lean)
        h.lathe([(R, 30.0), (R + .10, 29.72), (R - .3, 29.65), (8.2, 31.4), (4.6, 32.7), (3.6, 32.9)], straw('c.straw', tone=.24, bind=1.8), segs=6, arc=(a, a + 120), smooth=False, name='hatunder', center=(0, 0, .1), **lean)
    h.lathe([(1.7, 35.95), (1.9, 35.6), (1.2, 36.35)], rope('c.cord', along='x'), segs=10, smooth=False, name='hatband', center=(0, 0, .1), **lean)
    for s in (1, -1):
        h.tube([(s * 4.5, 32.4, -.8), (s * 4.5, 27.4, -1.4), (s * 3.0, 24.2, -3.2), (s * .3, 23.4, -4.2)], .17, rope('c.cord'), segs=4, n=6, smooth=False, name='hatcord')
    h.cbox((0, 23.2, -4.3), (.8, .8, .5), rope('c.cord'), name='hatcord')
    # 顎紐の結び余りが胸へ流れる
    b = k.m.bone('kasa_himo_1', 'head', (0, 23.0, -4.4), dyn=dict(stiff=.12, damp=.84, grav=.7, drag=.6, limit=[60, 30, 60]))
    b.tube([(0, 23.0, -4.4), (.2, 20.8, -4.7)], [.17, .14], rope('c.cord'), segs=4, n=3, name='hatcord')


# ================================================================ 大鐘坊
# 笑い皺に埋もれた目、毛虫のような眉、額に撞き胼胝の輪、赤い団子鼻、割れた頬傷、歯の欠けた大口
F.EYES['dai'] = (['.sss.', 'KKKKs', 'qHDwK', 'tqKKq', '.tsst'], 7)
F.BLINK['dai'] = (['.sss.', 'sssss', 'KKKKK', 'q...q', '.tsst'], 7)
F.BROWS['dai'] = ['.BBBBb', 'BBBBBB', 'Bb.bB.']
F.MOUTHS['dai'] = ['mm....mm', 'MTTMTTTM', '.MRRRRM.', '..mMMm..']
F.MARKS['dai_tako'] = F._m((1, '......qttq......'), (2, '.....qtxxtq.....'), (3, '.....txoOxt.....'.replace('O', 'o')), (4, '.....qtxxtq.....'), (5, '......qttq......'))
F.MARKS['dai_hana'] = F._m((9, '......oxxo......'), (10, '.....oxxxxo.....'), (11, '.....txxxxt.....'), (12, '......qttq......'))
F.MARKS['dai_shiwa'] = F._m((6, 't..............t'), (7, 'qt............tq'), (8, 'tq............qt'), (9, 'q.tt........tt.q'), (10, '...qt......tq...'), (11, '....q......q....'))
F.MARKS['dai_kizu'] = F._m((9, '............xo..'), (10, '...........xo...'), (11, '...........xq...'), (12, '..........xo....'))


def _bead(b, p, r, mat, name='juzu'):
    b.lathe([(.02, r), (r * .62, r * .80), (r, r * .28), (r, -r * .28), (r * .62, -r * .80), (.02, -r)], mat, center=tuple(p), segs=7, smooth=False, name=name)


@solo('neck/yasha_juzu')
def n_juzu(k):
    """頭ほどもある木の数珠を襷に。粒は左肩から右の腰へ渡り、前の垂れは歩くたびに腹を打つ。耳には布の栓"""
    m = k.m
    mat = lambda i: lacquer('c.wood', tone=.40 + .06 * (i % 3)) if i % 5 else brass(tone=.46)
    # 首まわり
    R = 1.42
    for i in range(9):
        a = math.radians(-150 + 300 * i / 8 + 180)
        x, z = 5.6 * math.sin(a), 4.2 * math.cos(a)
        _bead(m['chest'], (x, 25.2 - .9 * (1 if z < 0 else 0) - .25 * abs(z), z), R, mat(i))
    # 前へ垂れる二房。三節で揺れる
    for s, dx in ((1, 3.0), (-1, -3.0)):
        prev, p = 'chest', V(dx, 23.2, -4.4)
        for j in range(3):
            q = V(dx * (1 - .30 * (j + 1)), 23.2 - 2.75 * (j + 1), -4.6 - .28 * j)
            b = m.bone(f'juzu_{"r" if s > 0 else "l"}{j}', prev, p, dyn=dict(stiff=.20, damp=.78, grav=.8, drag=.35, limit=[40, 16, 26]))
            _bead(b, (p + q) / 2, 1.5, mat(j + (s > 0)))
            prev, p = b.name, q
        if s > 0:
            b = m.bone('juzu_fusa', prev, p, dyn=dict(stiff=.12, damp=.82, grav=.8, drag=.5, limit=[60, 30, 50]))
            _bead(b, p + V(-.5, -.9, 0), 1.9, brass(tone=.50))
            for q in (-1, 0, 1):
                b.tube([tuple(p + V(-.5 + q * .5, -2.4, 0)), tuple(p + V(-.5 + q * .8, -5.8, -.1 + .2 * q))], [.40, .52], rope('c.cord', along='y', pitch=.9), segs=4, n=3, smooth=False, name='fusa')
    for s in (1, -1):                                               # 耳栓: 丸めた布の端が出ている
        m['head'].cbox((s * 4.45, 28.2, .3), (1.0, 1.6, 1.6), cloth('c.wrap', fold=.8), rot=(12, 0, s * 8), name='mimi')
        m['head'].cbox((s * 4.9, 27.2, .6), (.35, 1.8, .8), cloth('c.wrap', fold=.8, tone=.42), rot=(0, 0, s * 16), name='mimi')


@solo('beard/yasha_dai')
def h_dai(k):
    """鉄の刷毛のような髭。縄で二筋に括り、先に小さな鈴"""
    m = k.m
    h = lambda i: hair('c.beard', .46 + .04 * (i % 3), seed=40 + i, flow=.3)
    b = m['head']
    b.taper((-4.5, 22.6, -5.6), (4.5, 26.0, -2.4), h(1), top=(.94, .82), bottom=(.80, .70), name='beard')
    for s in (1, -1):
        b.box((s * 3.5, 24.0, -4.5), (s * 4.55, 29.0, -.9), h(3), name='whisker') if s > 0 else b.box((-4.55, 24.0, -4.5), (-3.5, 29.0, -.9), h(4), name='whisker')
        b.tube([(s * .2, 26.4, -4.6), (s * 2.2, 26.5, -5.5), (s * 4.2, 25.2, -5.3), (s * 5.3, 25.9, -4.4)], [.62, .95, .60, .06], h(5), segs=5, n=5, smooth=False, name='mustache')
        t = m.bone('hige_r1' if s > 0 else 'hige_l1', 'head', (s * 1.9, 23.0, -4.6), dyn=dict(stiff=.22, damp=.76, grav=.6, drag=.5, limit=[50, 20, 34]))
        t.tube([(s * 1.9, 23.8, -4.4), (s * 2.3, 20.8, -5.4), (s * 2.0, 18.2, -5.2)], [1.75, 1.35, .82], h(6 + (s > 0)), segs=6, n=4, smooth=False, name='beard')
        t.cbox((s * 2.05, 18.6, -5.2), (2.0, 1.0, 2.0), rope('c.cord', along='x'), rot=(6, 0, 0), name='himo')
        u = m.bone('hige_r2' if s > 0 else 'hige_l2', t.name, (s * 2.0, 18.0, -5.2), dyn=dict(stiff=.14, damp=.8, grav=.7, drag=.5, limit=[60, 30, 44]))
        u.tube([(s * 2.0, 18.2, -5.2), (s * 1.9, 16.0, -5.0)], [1.05, .30], h(8), segs=5, n=3, smooth=False, name='beard')
        _bead(u, (s * 1.9, 15.5, -5.0), .78, brass(tone=.60), 'suzu')


@part('outer/yasha_kesa', drop=[])
def x_kesa(k):
    """継ぎ接ぎの大袈裟。左の肩から右の腰へ、分厚い布が幾重にも。裾は前後に重く垂れる"""
    m = k.m
    k.nomirror = True

    def tsugi(seed, d=2.0):
        """色の違う端切れを刺し子で継いだ布"""
        def f(c):
            cloth('c.accent', fold=.55, slant=.5, seed=seed)(c)
            u, v = c.P[..., 0] * .8 + c.P[..., 1] * .6 + c.P[..., 2] * .5, c.P[..., 1] * .8 - c.P[..., 0] * .6
            i, j = np.floor(u / 3.1 + seed), np.floor(v / 2.7 + .5 * np.floor(u / 3.1))
            n = np.abs(np.sin(i * 12.99 + j * 78.23 + seed) * 43758.5) % 1
            c.tone += (n - .5) * .34
            c.fill('c.trim', n > .86, None)
            c.fill('c.cloth2', n < .14, None)
            e = np.minimum(np.abs(u / 3.1 + seed - np.round(u / 3.1 + seed)) * 3.1, np.abs(v / 2.7 - np.round(v / 2.7)) * 2.7)
            c.tone[(e < .22) & (np.floor((u + v) * 2.2) % 2 == 0)] += .26
        return L(f) + hole(ragged(d, 1.3, 3 + seed))
    c, t = m['chest'], m['torso']
    # 肩から腰へ: 三重に折れた帯
    for q, (x0, x1, zf, i) in enumerate(((-4.6, .9, 2.95, 1), (-3.9, 1.7, 3.35, 2), (-3.0, 2.0, 3.72, 3))):
        for s in (-1, 1):
            a, b = sorted((s * (zf - .42), s * zf))
            c.box((x0, 15.4 - q * .6, a), (x1, 26.0 - q * .3, b), tsugi(i, 0) + hem('c.trim', .45, sides='lr', line=False), rot=(0, 0, 31), pivot=(-.6, 19.6, 0), name='kesa')
    c.taper((-6.6, 23.2, -3.6), (-1.6, 25.6, 3.6), tsugi(4, 0), top=(.80, .84), name='kesa')
    # 左肩の垂れ
    b = m.bone('kesa_kata', 'chest', (-6.6, 24.6, 0), dyn=dict(stiff=.34, damp=.72, grav=.6, drag=.4, limit=[14, 8, 24]))
    b.taper((-8.9, 16.6, -3.5), (-6.2, 25.0, 3.5), tsugi(5, 1.4), top=(.55, .82), bottom=(1.05, 1.08), name='kesa')
    # 裾: 前・横・後ろ
    for n, p, a, e, sd in (('mae', (1.2, 13.4, -3.2), (-2.2, 2.6, -3.9), (4.0, 14.4, -3.2), 6), ('yoko', (4.4, 13.2, 0), (3.6, 4.0, -3.0), (4.5, 14.2, 3.2), 7), ('ato', (-.4, 13.4, 3.2), (-3.6, 1.8, 3.2), (3.4, 14.4, 3.9), 8)):
        h = m.bone('kesa_' + n, 'torso', p, dyn=dict(stiff=.26, damp=.76, grav=.7, drag=.4, limit=[34, 10, 18]))
        h.taper(a, e, tsugi(sd, 2.2), bottom=(1.10, 1.2), name='kesa')
    # 腰の荒縄
    for y, r in ((12.6, .95), (13.9, .85)):
        t.lathe([(4.75, y - r), (4.75 + r * .8, y - r * .5), (4.75 + r * .8, y + r * .5), (4.75, y + r)], rope('c.straw', along='x', pitch=1.5, tone=.5), segs=12, square=.62, smooth=False, name='nawa')


@part('gear/yasha_kusari')
def g_kusari(k):
    """鐘を負う鎖。両の肩から脇へ、太い環が二筋"""
    m = k.m
    pts = [V(3.6, 25.4, 2.6), V(3.7, 26.2, 0), V(3.7, 24.8, -3.4), V(4.3, 22.0, -4.0), V(5.0, 19.0, -3.2), V(5.2, 17.6, -.4), V(4.6, 17.2, 2.6)]
    P_ = np.array(pts)
    seg = np.linalg.norm(np.diff(P_, axis=0), axis=1)
    cum = np.r_[0, np.cumsum(seg)]
    n = 13
    for i in range(n):
        d = cum[-1] * (i + .5) / n
        q = V(*(np.interp(d, cum, P_[:, a]) for a in range(3)))
        g = V(*(np.interp(min(d + .4, cum[-1]), cum, P_[:, a]) - np.interp(max(d - .4, 0), cum, P_[:, a]) for a in range(3)))
        g = g / np.linalg.norm(g)
        yaw, pit = math.degrees(math.atan2(g[0], g[2])), math.degrees(math.asin(-g[1]))
        m['chest'].cbox(tuple(q), (1.35, .55, 1.9) if i % 2 else (.55, 1.35, 1.9), steel('c.metal', tone=.50), rot=(pit, yaw, 0), name='kusari')
