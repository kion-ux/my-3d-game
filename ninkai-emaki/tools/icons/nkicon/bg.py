"""背景: 墨と和紙の、系統色に染まった暗い地。主役より必ず暗く、静かに保つ。"""
import math
import numpy as np
from scipy import ndimage as ndi
from .core import W, X64, Y64, noise, streak, hexrgb, ramp
from .palette import BG


def ink(school, seed=0, focus=(32, 32), style='wash', ang=-40, power=1., rmp=None):
    """64x64x3 の背景を返す。

    style: wash(墨の滲み) slash(ang 向きの筆目) burst(focus から放射) swirl(渦) sky(上が明るい) ground(下が明るい) calm(静か)
    focus: 明るくする中心 = 主役の光源の位置。
    """
    r = BG[school] if rmp is None else (rmp if isinstance(rmp, np.ndarray) else ramp(rmp))
    fx, fy = focus
    dx, dy = X64 - fx, Y64 - fy
    d = np.sqrt(dx * dx + dy * dy)
    th = np.arctan2(dy, dx)
    n1 = noise(18, seed, 3, n=W)
    n2 = noise(9, seed + 7, 3, n=W)
    # 墨だまり: 等高線のふちが濃くなる水彩の性質
    pool = np.abs(((n1 * 3.2) % 1) - .5) * 2
    t = .22 + .33 * np.exp(-(d / 21) ** 2) * power + (n1 - .5) * .42 + (n2 - .5) * .20
    t -= (pool > .84) * .07
    if style == 'slash':
        t += (streak(ang, 34, 2.6, seed + 5, n=W) - .5) * .34
    elif style == 'burst':
        rng = np.random.default_rng(seed)
        k = 46
        g = rng.random(k)
        a = (th / math.tau % 1) * k
        i = np.floor(a).astype(int) % k
        ray = g[i]
        t += np.where(d > 9, (ray - .5) * .36 * np.clip((d - 7) / 14, 0, 1), 0)
    elif style == 'swirl':
        q = (th / math.tau * 3 + d / 15 + n1 * .5) % 1
        t += (np.abs(q - .5) * 2 - .5) * .3 * np.clip(d / 14, 0, 1)
    elif style == 'sky':
        t += (.5 - Y64 / W) * .36
        t += (streak(ang if ang != -40 else 4, 30, 3.4, seed + 5, n=W) - .5) * .22
    elif style == 'ground':
        t += (Y64 / W - .55) * .34
        t += (streak(0, 26, 2.6, seed + 5, n=W) - .5) * .2
    elif style == 'calm':
        t = t * .8 + .03
    # 和紙の繊維: 短く淡い曲線
    rng = np.random.default_rng(seed + 99)
    fib = np.zeros((W, W), np.float32)
    for _ in range(9):
        x, y = rng.random(2) * W
        a = rng.random() * math.tau
        for _ in range(int(rng.integers(5, 12))):
            xi, yi = int(x), int(y)
            if 0 <= xi < W and 0 <= yi < W:
                fib[yi, xi] = 1
            a += rng.normal() * .3
            x += math.cos(a)
            y += math.sin(a)
    t = t + fib * .075
    # 周辺は墨で落とす
    dc = np.sqrt((X64 - 32) ** 2 + (Y64 - 32) ** 2)
    t -= np.clip((dc - 20) / 22, 0, 1) ** 1.5 * .24
    idx = np.clip(np.floor(np.clip(t, 0, .999) * len(r)).astype(int), 0, len(r) - 1)
    from .core import _clean
    idx = _clean(idx, np.ones_like(idx, bool))
    return r[idx].copy()
