"""里の人の手道具: 竹箒・鍬・帳面と筆・竹刀がわりの木太刀。握り方は people_mise の hand と同じ（骨 te_r / te_l。歩きや一度きりのしぐさの間は隠せる）。

柄の長い物は、刃先の向き（骨の -Z）へ穂・刃を付ける。動きの側は blade_r で「柄がどちらを指すか」だけを書けばよい。
"""
import math

import numpy as np

from ..model import V
from ..paint import *
from .people_armor import solo
from .people_mise import hand

WO, CO = 'c.wood', 'c.cord'
TAKE = 0xA9984F        # 使い込んだ竹


@solo('te/houki')
def t_houki(k):
    """竹箒。節のある柄に、黒もじの枝を扇に束ねる。枝の先は掃く向きへ減っている"""
    b = hand(k, 1)
    b.taper((5.55, 12.2, -13.6), (6.45, 13.1, 9.2), wood(TAKE, axis='z'), name='e')
    for z in (-9.4, -3.0, 3.6, 8.4):
        b.cbox((6, 12.65, z), (1.15, 1.15, .4), wood(TAKE, axis='z', tone=.36), name='fushi')
    b.cbox((6, 12.65, -13.2), (1.9, 1.9, 1.5), rope(CO, along='z', pitch=.7), name='shime')
    b.cbox((6, 12.65, -15.0), (2.5, 2.1, .8), rope(CO, along='z', pitch=.7), name='shime')
    n = 11
    for i in range(n):                                   # 枝: 外ほど開き、長さが揃わない
        u = (i - (n - 1) / 2) / ((n - 1) / 2)
        z1 = -22.4 + 1.5 * abs(u) + .7 * ((i * 7) % 3) / 2 + .5 * u
        x0, x1, y1 = 6 + u * .8, 6 + u * 3.1, 12.65 + .75 * math.sin(i * 2.3)
        b.tube([(x0, 12.65 + .4 * math.cos(i * 1.7), -13.4), ((x0 + x1) / 2, 12.65 + .6 * math.cos(i * 1.7), -17.6), (x1, y1, z1)], .34, wood(0x5A4632, axis='z', tone=.44 + .1 * (i % 3)), segs=4, n=2, smooth=False, name='eda')
    for i in range(6):                                   # 中の詰まり
        u = (i - 2.5) / 2.5
        b.box((6 + u * 1.5 - .34, 12.25, -20.4 + .5 * abs(u)), (6 + u * 1.5 + .34, 13.05, -14.0), wood(0x4E3C2B, axis='z', tone=.4), name='eda')


@solo('te/kuwa')
def t_kuwa(k):
    """鍬。樫の柄に鉄の刃床。刃は手前へ寝ていて、縁だけが光る"""
    b = hand(k, 1)
    b.box((5.5, 12.15, -17.6), (6.5, 13.15, 8.6), wood(WO, axis='z') + tone(-.03), name='e')
    b.cbox((6, 12.65, -16.4), (1.9, 1.7, 1.8), wood(WO, axis='z', tone=.36), name='kusabi')
    b.cbox((6, 12.65, 8.4), (1.25, 1.25, .8), wood(WO, axis='z', tone=.34), name='shiri')
    # 刃: 柄の先から手元の側へ折れる。-Y が下がる側
    b.box((4.5, 6.4, -18.2), (7.5, 13.4, -17.4), steel('c.plate', period=6) + hem(None, .5), rot=(-13, 0, 0), pivot=(6, 12.8, -17.6), name='ha')
    b.box((4.3, 5.6, -18.1), (7.7, 6.7, -17.5), steel('c.plate', period=3, tone=.72), rot=(-13, 0, 0), pivot=(6, 12.8, -17.6), name='hasaki')


@solo('te/choumen')
def t_choumen(k):
    """綴じた帳面を左手に、筆を右手に"""
    b = hand(k, -1)
    x0, x1, y0, y1, z = -9.6, -2.6, 8.4, 14.4, -2.7

    def gyou(c):
        for i in range(8):
            x = c.wpx * (i + .8) / 8.6
            c.fill('sumi', (np.abs(c.X - x) < .17) & (c.V > .1) & (c.V < .9 - .34 * ((i * 5) % 4) / 4) & (np.sin(c.Y * 4.3 + i * 1.9) > -.5), .3)
    b.box((x0, y0, z), (x1, y1, z + .55), cloth('c.accent', fold=.2), name='hyoushi')
    b.box((x0 + .3, y0 + .3, z - .4), (x1 - .2, y1 - .3, z), paper('washi', tone=.62), name='kami')
    b.surface([[(x0 + .35, y1 - .35, z - .46), (x1 - .25, y1 - .35, z - .46)], [(x0 + .35, y0 + .35, z - .46), (x1 - .25, y0 + .35, z - .46)]], paper('washi', tone=.64) + L(gyou), smooth=False, name='gyou')
    for i in range(4):
        b.cbox((x1 - .5, y0 + 1.0 + i * 1.35, z - .5), (.7, .22, .2), rope(CO, along='x', pitch=.5), name='toji')
    r = hand(k, 1)
    r.box((5.72, 12.3, -4.6), (6.28, 12.86, 5.4), wood(TAKE, axis='z', tone=.56), name='jiku')
    r.cbox((6, 12.58, -4.9), (.8, .8, .8), brass(period=3), name='daruma')
    r.taper((5.6, 12.2, -6.9), (6.4, 12.96, -5.2), flat('sumi', .34), name='ho')


@solo('te/kidachi')
def t_kidachi(k):
    """稽古の木太刀。樫の一本削り、柄に藍の布を巻く"""
    b = hand(k, 1)
    n = 6
    for i in range(n):                                   # 反り: 刃のある側（-Y）へ腹が出る
        z0, z1 = -1.6 - 15.4 * i / n, -1.6 - 15.4 * (i + 1) / n
        y = 12.65 + .9 * ((i + .5) / n) ** 2
        b.box((5.52, y - .62, z1 - .1), (6.48, y + .62, z0 + .1), wood('kuri', axis='z', tone=.56), rot=(-1.5 - 3.0 * i / n, 0, 0), pivot=(6, y, (z0 + z1) / 2), name='mi')
    b.box((5.45, 12.0, -1.6), (6.55, 13.3, 5.6), rope('ai', along='z', pitch=1.1), name='tsuka')
