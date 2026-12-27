"""七忍夜叉の得物。刃・柄・鍔・鞘の組み方は buki_models の物を使う。
手の中の模型は root(刃と柄) と saya(納めた時の鞘) を分けて持ち、描く側が見せる骨を選ぶ。
python3 tools/items/yasha_models.py [名前…] [--view 絵.png]"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
import buki_models as B  # noqa: E402
from buki_models import *  # noqa: E402,F403
from buki_models import HIPS, P_, Yaiba, _C, _S  # noqa: E402
from nk.model import Model  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402

B.ITEMS.clear(); B.WEAR.clear(); B.PARTS.clear()

# ================================================================ 篠突の長刀「雨止み」
AMA = (0x141A24, 0x34465A, 0x9FC4D2)                  # 雨空
GINB = (0x3E4650, 0x9AA8B4, 0xF4FAFF)                 # いぶし銀
AMAYAMI = Yaiba(29.0, 1.42, 1.02, .46, 2.3, z0=-1.45, kis=2.6, wave='suguha', seed=6, hi=True, power=1.9)
AMA_ITO = ito_mat((0x10161E, 0x2A3644, 0x7C95A4), .50)
HOLD_AMA = (*HIPS, (-2.6, 14.0, -8.4), (-.27, -.13, .954), (.05, .99, .14))


def ama_tsuka(m, b):
    """細く長い柄。藍鼠の糸、銀の雨粒の目貫"""
    tsuka(b, -.55, 9.6, .54, .70, AMA_ITO, turns=6, wid=.84)
    fuchi(b, -1.0, .68, .88, .55, steel(GINB, tone=.46))
    kashira(b, 9.6, .66, .86, .7, steel(GINB, tone=.46))

    def ame(x, y):                                        # 雨脚の透かし: 斜めの細い筋を抜く
        r = np.hypot(x, y)
        q = ((x + y * .22) / .46) % 1
        return (r > 1.02) & (r < 1.66) & (q < .34) & (np.sin(y * 3.1 + np.floor((x + y * .22) / .46) * 2.4) > -.35)
    tsuba(b, -1.2, lambda a: 1.98, .26, ame, rim=steel(GINB, tone=.52), inner=(.68, .92))
    for s in (1, -1):
        menuki(b, 3.0 if s > 0 else 5.4, s, steel(GINB, tone=.70), rx=.50)


@layer
def ama_nuri(c):
    """濡れた黒漆に、銀の雨脚が長く流れる"""
    lacquer((0x0A0D14, 0x1C2430, 0x6E8898), tone=.40, at=.30)(c)
    z = -c.P[..., 2]
    x = np.where(np.abs(c.P[..., 0]) > .2, c.P[..., 1], c.P[..., 0])
    k = np.floor((x + z * .05) / .30)
    ph = np.sin(k * 12.9898) * 43758.5453
    ph = ph - np.floor(ph)
    run = (z / 5.4 + ph) % 1
    m = (z > 3) & (run < .30) & (ph > .38)
    c.fill('gin' if False else GINB, m, None)
    c.tone[m] = (.42 + .5 * run / .30)[m]


def ama_saya(m, b, tail=3):
    pad = (.34, .28)
    at = saya(b, AMAYAMI, ama_nuri(), pad=pad, koi=steel(GINB, tone=.48), kojiri=steel(GINB, tone=.52), extra=.9, n=16)
    sageo(m, b, b.name, at, AMAYAMI, pad, (0x2C4A5A, 0x7FB0C0, 0xE0F4FA), 2.2, side=1, wraps=4, tail=tail)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def amayami():
    m = Model('item/amayami', 6, seed=61, max_size=1024)
    b = m.bone('root')
    t = m.bone('tsuka', 'root')
    ama_tsuka(m, t)
    h = m.bone('ha', 'root')
    habaki(h, AMAYAMI, -1.4, 1.05)
    AMAYAMI.add(h, 26, density=6)
    m.locator('tip', 'root', AMAYAMI.at(AMAYAMI.L - .1, .3))
    return m


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def amayami_osame():
    m = Model('item/amayami_osame', 5, seed=61, max_size=1024)
    b = m.bone('root')
    ama_tsuka(m, b)
    ama_saya(m, b)
    return m


wear('amayami_saya', *HOLD_AMA, 61, size=1024)(ama_saya)


@wear('amayami_osame', *HOLD_AMA, 61, size=1024)
def _ama(m, b):
    ama_saya(m, b)
    ama_tsuka(m, b)


wear('amayami_tsuka', *HOLD_AMA, 61, size=1024)(ama_tsuka)

if __name__ == '__main__':
    B.main(sys.argv[1:])
