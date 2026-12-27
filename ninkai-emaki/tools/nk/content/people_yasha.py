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
F.MARKS['shino_kizu'] = F._m((2, '......ux........'), (3, '......ux........'), (4, '.....Tux........'), (10, '...uTx..........'), (11, '...Tx...........'), (12, '..uTx...........'), (13, '..ux............'))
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
