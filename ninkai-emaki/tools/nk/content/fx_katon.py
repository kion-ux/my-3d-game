"""火遁の生き物の、術ごとの動き。模型は fx_beasts.py のものを使う。

    tools/dev/heavy.sh python3 tools/nk/content/fx_katon.py [--view 出力先]

suzaku/tenkai  日輪を背に、翼をいっぱいに張って宙に立つ（朱雀天翔の見せ場）
"""
import math
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content.fx_beasts import BEASTS, Moves, suzaku, view

PRIM = [f'prim{i}' for i in range(9)]     # 風切羽の骨


def suzaku_moves():
    """胸を反らし、肩から先をほぼ水平へ開く。風切羽は指のように離し、息づくほどだけ動く"""
    fan = lambda k: {p: (0, -k * (i - 2.5) / 6, 0) for i, p in enumerate(PRIM)}
    m = Moves('suzaku/tenkai', 28, 'loop', (4, 4))
    for i in range(5):
        a = i / 4 * 2 * math.pi
        k = math.sin(a)
        m.s(i * 7, 'inout_sine', wing=(-4, 6 + k, 15 + 3 * k), fore=(0, 2, 5 + 2 * math.sin(a - .6)), hand=(0, 4, -3 + 3 * math.sin(a - 1.1)), alula=(0, 24, 8), **fan(26 + 3 * k))
        m.k(i * 7, 'inout_sine', body=(58 + 2 * k, 0, 0), body_pos=(0, 2 * k, 0), neck_1=(-12 - k, 0, 0), neck_2=(-22, 0, 0), head=(-24 + 2 * k, 0, 0), beak=(-26 - 4 * k, 0, 0))
        m.s(i * 7, 'inout_sine', leg=(-40, 0, 8), shank=(-30, 0, 0), foot=(-30 + 4 * k, 0, 0))
    return [m]


if __name__ == '__main__':
    if '--view' in sys.argv:
        BEASTS['suzaku_tenkai'] = (suzaku, suzaku_moves, None, 'fire')
        view('suzaku_tenkai', sys.argv[sys.argv.index('--view') + 1])
    else:
        for c in suzaku_moves():
            c.clip().save()
