"""いくつもの音で使い回す素材（これ自体は音を登録しない）"""
from dsp import *


def whoosh(s, seed, lo=350, hi=2400, peak_at=.42, body=.5, airy=.35, up=2.2, down=2.0):
    """振り抜きの風切り。中心が上がって下がる帯域雑音に、低い空気の塊と高い擦れを重ねる"""
    x = T(s) / s
    c = lo + (hi - lo) * np.exp(-((x - peak_at) / .24) ** 2)
    e = swell(s, peak_at, up, down)
    core = tvf(noise(s, seed, .3), c * .55, c * 1.5, slope=20, res=9) * e
    low = tvf(noise(s, seed + 1, 1.2), 70, 160 + c * .25) * e * body * 1.8
    top = tvf(noise(s, seed + 2), np.minimum(9000, c * 2.4), 14000) * e ** 1.6 * airy * .4
    return core * 1.4 + low + top


def thump(s, f0, f1, drop, tau, k=2.2):
    """腹に来る打撃の芯"""
    return drive(sine(glide(s, f0, f1, drop)) * hit(s, .0012, tau), k)


def smack(s, seed, lo=500, hi=4200, tau=.013, k=3.0):
    """肉や布を打つ乾いた音"""
    return drive(bp(noise(s, seed, .35), lo, hi) * hit(s, .0004, tau) * 2.4, k)


def metal(s, base, seed, tau=.5, bright=1.0, n_modes=9):
    """鋼の鳴り。近い振動数の対で唸りを作る"""
    r = rng(seed)
    ratio = np.array([1, 1.504, 2.083, 2.756, 3.41, 4.27, 5.12, 6.33, 7.7])[:n_modes]
    f, t, a = [], [], []
    for i, q in enumerate(ratio):
        w = base * q * r.uniform(.985, 1.015)
        for d in (1, 1 + r.uniform(.0012, .0045)):
            f.append(w * d)
            t.append(tau * q ** -.55 * r.uniform(.8, 1.2))
            a.append(q ** (-.75 + .55 * bright) * r.uniform(.6, 1.1) * .5)
    keep = [i for i, v in enumerate(f) if v < 17000]
    return modes(s, [f[i] for i in keep], [t[i] for i in keep], [a[i] for i in keep], seed)


def wood(s, base, seed, tau=.05):
    """堅木を打つ音（拍子木・下駄・木札）"""
    r = rng(seed)
    f = base * np.array([1, 2.42, 2.76, 4.41, 5.4]) * r.uniform(.985, 1.015, 5)
    return modes(s, f, tau * np.array([1, .62, .5, .34, .25]), [1, .55, .42, .26, .18], seed) + bp(noise(s, seed + 3), 1500, 8000) * hit(s, .0003, .004) * .9


def paper(s, seed, rate=170, bright=5200):
    """和紙の擦れ・めくり"""
    x = tvf(noise(s, seed), 900, bright) * wobble(s, 34, .9, seed + 1) ** 2 * swell(s, .35, 1.2, 1.5)
    return x + grains(s, rate, seed + 2, 1600, 8000, (.0006, .004)) * swell(s, .4, 1, 1.4) * .7


def drop(s, f0, f1, at=.0, tau=.05, seed=0):
    """水滴・泡: 上へ滑る短い正弦"""
    L = min(s - at, tau * 6)
    return mix(s, (sine(glide(L, f0, f1)) * hit(L, .002, tau), at, 1))


def koto(freq, s, seed=0, bright=.62):
    x = pluck(freq, s, .9975, bright, .11, seed)
    body = modes(s, [freq * .5, 196, 311], [.05, .06, .04], [.18, .16, .10], seed)
    return x + body + bp(noise(s, seed + 7), 2200, 7500) * hit(s, .0004, .005) * .22


def bell(freq, s, seed=0, tau=.8):
    """鈴・りん"""
    return modes(s, freq * np.array([1, 1.003, 2.71, 2.72, 5.15, 8.3]), tau * np.array([1, 1, .6, .6, .32, .18]), [1, .7, .42, .3, .2, .1], seed)


def voice(s, f, form, seed, rough=.25, breath=.15):
    """喉の声: のこぎり波に口の形（フォルマント）を掛ける"""
    src = saw(f * (1 + .012 * (noise(s, seed, 2.0))), s, seed) * (1 - rough + rough * wobble(s, 34, 1, seed + 1)) + noise(s, seed + 2, .4) * breath
    return sum(peak(bp(src, a * .72, a * 1.38), a, 4, 3) * g for a, g in form)
