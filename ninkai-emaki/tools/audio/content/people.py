"""人型の敵の声・足音・見せ技の音。

声は言葉を持たない: 喉の脈（ギザギザの波＋息）を口の形（響きの山3つ）に通して作る。覆面越しなので高い所は丸める。
体つき三つ: yase=痩せ（高く息が多い） nami=並 oo=大男（低く喉が鳴る）。
"""
from scipy.signal import lfilter

from dsp import *
from nksound import sound
from parts import *

# 口の形: 響きの山の高さ
KUCHI = {'a': (780, 1220, 2600), 'o': (470, 860, 2450), 'u': (340, 1150, 2300), 'i': (300, 2150, 2900), 'e': (520, 1750, 2500), 'n': (260, 1050, 2150)}
KARADA = {  # 声の高さ, 響きの伸び縮み, 息の量, 喉の荒れ
    'yase': (176, 1.10, .55, .25), 'nami': (134, 1.0, .40, .40), 'oo': (84, .84, .30, .75),
}


def _hibiki(x, fs, bw=(90, 120, 190), g=(1, .62, .30)):
    y = 0
    for f, b, a in zip(fs, bw, g):
        r = np.exp(-np.pi * b / SR)
        w = 2 * np.pi * f / SR
        y = y + a * lfilter([1 - r], [1, -2 * r * np.cos(w), r * r], x) * f / 260
    return y


def koe(who, sec, seed, pitch_pts, kuchi, shape, iki=None, arasa=None, mask=4200):
    """who=体つき pitch_pts=[(割合, 高さの倍率)…] kuchi=[(割合, 口)…] shape=[(割合, 強さ)…]"""
    f0, size, br, gr = KARADA[who]
    br, gr = br if iki is None else iki, gr if arasa is None else arasa
    rng = np.random.default_rng(seed)
    N = n(sec)
    u = np.linspace(0, 1, N)
    f = f0 * np.interp(u, *zip(*pitch_pts))
    # 揺れと荒れ
    slow = np.interp(np.arange(N), np.arange(0, N + 700, 700), rng.normal(0, 1, len(np.arange(0, N + 700, 700))))
    f = f * (1 + .018 * slow + .05 * gr * np.sin(2 * np.pi * (f0 * .5) * np.arange(N) / SR))
    ph = np.cumsum(f) / SR % 1
    src = np.where(ph < .62, ph * ph * (.62 - ph) * 17, 0)
    src = np.diff(src, prepend=0) * SR / 2600
    breath = noise(sec, seed + 3, .1)[:N]
    src = src * (1 - .5 * br) + breath * br * (.35 + .65 * (ph < .62)) * .55
    if gr > .3:
        src = drive(src * (1 + gr), 1 + 1.4 * gr)
    out = np.zeros(N)
    names = [k for _, k in kuchi]
    at = [t for t, _ in kuchi]
    for i, k in enumerate(names):
        w = np.interp(u, at, [1.0 if j == i else 0.0 for j in range(len(at))]) if len(at) > 1 else np.ones(N)
        out += _hibiki(src, [v * size for v in KUCHI[k]]) * w
    e = np.interp(u, *zip(*shape)) ** 1.3
    return fade(lp(out, mask) * e, .003, .03)


def iki(who, sec, seed, k='a', shape=((0, 0), (.3, 1), (1, 0)), hi=3800):
    """声にならない息"""
    f0, size, _, _ = KARADA[who]
    u = np.linspace(0, 1, n(sec))
    x = _hibiki(noise(sec, seed, .2), [v * size for v in KUCHI[k]], (260, 320, 420), (1, .9, .7))
    return lp(x[:len(u)], hi) * np.interp(u, *zip(*shape)) ** 1.4


def nuno(s, seed, lo=260, hi=2200):
    """衣ずれ"""
    return bp(noise(s, seed, .3), lo, hi) * swell(s, .35, 1.4, 1.8) * wobble(s, 24, .5, seed + 1)


JA = {'yase': '痩せた忍', 'nami': '忍', 'oo': '大男'}
EN = {'yase': 'Lean shinobi', 'nami': 'Shinobi', 'oo': 'Hulking man'}


def _koe_all(w, h):
    j, e = JA[w], EN[w]

    @sound(f'people.{w}.effort', ja=f'{j}の気合', en=f'{e} exerts', var=4, vol=.75, dist=20)
    def _(k):
        s = (.26, .34, .22, .40)[k]
        m = (('o', 'a'), ('u', 'a'), ('n', 'o'), ('e', 'a'))[k]
        return koe(w, s, 5000 + h + k, [(0, 1.05), (.2, 1.45 + .06 * k), (1, .92)], [(0, m[0]), (.35, m[1]), (1, m[1])], [(0, 0), (.08, .9), (.35, 1), (1, 0)]) + mix(s, (iki(w, .2, 5010 + h + k, 'a', ((0, 0), (.2, 1), (1, 0))), .02, .5))

    @sound(f'people.{w}.hurt', ja=f'{j}がうめく', en=f'{e} grunts', var=4, vol=.8, dist=18)
    def _(k):
        s = (.24, .30, .20, .34)[k]
        m = (('a', 'u'), ('u', 'n'), ('a', 'n'), ('e', 'u'))[k]
        return koe(w, s, 5040 + h + k, [(0, 1.5 + .08 * k), (.25, 1.3), (1, .82)], [(0, m[0]), (.5, m[1]), (1, m[1])], [(0, 0), (.04, 1), (.3, .75), (1, 0)], arasa=KARADA[w][3] + .2) + mix(s, (iki(w, .16, 5050 + h + k, 'u', ((0, 1), (.3, .6), (1, 0))), .0, .6))

    @sound(f'people.{w}.death', ja=f'{j}が崩れ落ちる', en=f'{e} falls', var=3, vol=.85, dist=22)
    def _(k):
        s = .85 + .12 * k
        return koe(w, s, 5080 + h + k, [(0, 1.55), (.15, 1.35), (.6, .95), (1, .66)], [(0, 'a'), (.3, 'a'), (.7, 'u'), (1, 'n')], [(0, 0), (.03, 1), (.3, .7), (.7, .25), (1, 0)], iki=.65) + mix(s, (iki(w, .5, 5090 + h + k, 'a', ((0, 0), (.3, .8), (1, 0))), .3, .9))

    @sound(f'people.{w}.breath', ja=f'{j}の息づかい', en=f'{e} breathes', var=3, vol=.4, dist=8)
    def _(k):
        return cat(iki(w, .5, 5120 + h + k, 'i', ((0, 0), (.6, .7), (1, 0))), iki(w, .75, 5124 + h + k, 'a', ((0, 0), (.2, 1), (1, 0))))

    @sound(f'people.{w}.gasp', ja=f'{j}が息をのむ', en=f'{e} gasps', var=2, vol=.7, dist=14)
    def _(k):
        s = .34
        return iki(w, s, 5140 + h + k, 'a', ((0, 0), (.55, 1), (.62, .2), (1, 0)), 5200) * 1.3 + koe(w, s, 5144 + h + k, [(0, 1.3), (1, 1.9)], [(0, 'a')], [(0, 0), (.5, .5), (.62, .1), (1, 0)], iki=.85) * .7

    @sound(f'people.{w}.hm', ja=f'{j}が訝しむ', en=f'{e} murmurs', var=3, vol=.6, dist=12)
    def _(k):
        s = .42 + .06 * k
        return koe(w, s, 5160 + h + k, [(0, .95), (.4, 1.0), (1, 1.42 if k != 1 else .8)], [(0, 'n'), (1, 'n' if k else 'u')], [(0, 0), (.15, .8), (.7, 1), (1, 0)], iki=.3, mask=2600)

    @sound(f'people.{w}.alarm', ja=f'{j}が声を上げる', en=f'{e} calls out', var=3, vol=.95, dist=30)
    def _(k):
        s = .42 + .07 * k
        m = ('a', 'o', 'e')[k]
        x = koe(w, s, 5180 + h + k, [(0, 1.3), (.25, 1.95 + .1 * k), (.7, 1.8), (1, 1.2)], [(0, 'o' if k != 1 else 'u'), (.3, m), (1, m)], [(0, 0), (.08, .9), (.5, 1), (1, 0)], arasa=KARADA[w][3] + .15, mask=5200)
        return reverb(x, .5, .12)

    @sound(f'people.{w}.sleep', ja=f'{j}の寝息', en=f'{e} sleeps', var=2, vol=.35, dist=7)
    def _(k):
        rasp = koe(w, 1.0, 5200 + h + k, [(0, .5), (1, .46)], [(0, 'n'), (1, 'o')], [(0, 0), (.4, .7), (1, 0)], iki=.6, arasa=1.0, mask=1500)
        return cat(rasp, iki(w, .9, 5204 + h + k, 'u', ((0, 0), (.3, .7), (1, 0)), 2400))

    @sound(f'people.{w}.akubi', ja=f'{j}があくびをする', en=f'{e} yawns', var=2, vol=.6, dist=16)
    def _(k):
        s = 1.55 + .2 * k
        x = koe(w, s, 5260 + h + k, [(0, .92), (.3, 1.42), (.55, 1.3), (1, .62)], [(0, 'o'), (.3, 'a'), (.65, 'a'), (1, 'u')], [(0, 0), (.25, .55), (.45, .9), (.8, .4), (1, 0)], iki=.62, mask=2800)
        return mix(s + .3, (iki(w, .6, 5264 + h + k, 'o', ((0, 0), (.7, 1), (1, 0))), 0, .7), (x, .25, 1))

    @sound(f'people.{w}.warai', ja=f'{j}が含み笑いをする', en=f'{e} chuckles', var=2, vol=.55, dist=14)
    def _(k):
        n = 3 + k
        return cat(*[koe(w, .155, 5270 + h + 10 * k + i, [(0, 1.3 - .08 * i), (1, 1.02 - .06 * i)], [(0, 'u' if k else 'a'), (1, 'u' if k else 'a')], [(0, 0), (.15, 1), (.55, .5), (1, 0)], iki=.5, mask=3000) * (1 - .17 * i) for i in range(n)])

    @sound(f'people.{w}.roar', ja=f'{j}の雄叫び', en=f'{e} roars', var=2, vol=1.0, dist=48)
    def _(k):
        s = 1.35
        x = sum(koe(w, s, 5220 + h + k + 7 * i, [(0, .9 * d), (.14, 1.75 * d), (.7, 1.9 * d), (1, 1.1 * d)], [(0, 'u'), (.15, 'o'), (.4, 'a'), (1, 'a')], [(0, 0), (.06, .8), (.4, 1), (.75, .9), (1, 0)], arasa=.95, mask=5600) * a for i, (d, a) in enumerate(((1, 1), (.503, .5), (1.012, .5))))
        return reverb(drive(x, 1.6), 1.1, .22)


def cat(*xs):
    return np.concatenate(xs)


for _i, _w in enumerate(KARADA):
    _koe_all(_w, _i * 1000)


# ---------------------------------------------------------------- 足音・衣
@sound('people.waraji', ja='草鞋の足音', en='Straw sandal steps', var=5, vol=.5, dist=14)
def _(k):
    s = .16
    return mix(s, (thump(.1, 105 + 8 * k, 60, .02, .03), 0, .55), (bp(noise(s, 5300 + k, .2), 700, 3600) * hit(s, .002, .018), .004, .5), (bp(noise(.1, 5310 + k), 1500, 5200) * env(.1, (0, 0), (.03, 1), (.1, 0)), .04, .18))


@sound('people.waraji_omoi', ja='重い足音', en='Heavy steps', var=4, vol=.7, dist=20)
def _(k):
    s = .28
    return mix(s, (thump(.24, 82 + 5 * k, 42, .02, .07), 0, 1), (bp(noise(s, 5330 + k, .4), 260, 1900) * hit(s, .002, .035), .002, .5), (metal(.2, 900 + 70 * k, 5340 + k, .035, .7, 5), .03, .10))


@sound('people.kinu', ja='衣ずれ', en='Cloth rustles', var=4, vol=.35, dist=8)
def _(k):
    return nuno(.2, 5350 + 3 * k, 500, 3000)


# ---------------------------------------------------------------- 気配
@sound('people.utagai', ja='気配を怪しまれる', en='Something feels off', var=2, vol=.6, dist=16)
def _(k):
    s = .55  # 小さな拍子木ひとつと、張った糸
    return reverb(mix(s, (wood(.2, 980 + 60 * k, 5400 + k, .03), 0, .7), (pluck(293.7, .5, .992, .35, .2, 5404 + k), .05, .32)), .6, .2)


@sound('people.mitsuketa', ja='見つかった', en='Spotted', var=2, vol=.9, dist=24)
def _(k):
    s = .8  # 拍子木二つと小鼓。撥を強く
    return reverb(mix(s, (wood(.25, 1240, 5410 + k, .035), 0, .9), (wood(.25, 1180, 5412 + k, .04), .085, 1.0), (thump(.4, 260, 150, .02, .09), .085, .7), (pluck(220, .6, .994, .6, .12, 5414 + k), .085, .45)), .7, .22)


@sound('people.yubibue', ja='指笛が響く', en='Finger whistle', var=2, vol=1.0, dist=56)
def _(k):
    s = .95
    u = T(s) / s
    f = np.interp(u, [0, .12, .38, .42, .55, .95, 1], [1500, 2250, 2300, 1700, 2650, 2050, 1800]) * (1 + .012 * np.sin(2 * np.pi * 31 * T(s)))
    a = np.interp(u, [0, .06, .36, .41, .47, .85, 1], [0, 1, .9, .1, 1, .7, 0])
    x = sine(f) * a + .25 * sine(f * 2.01) * a ** 2 + bp(noise(s, 5420 + k), 1600, 5200) * a * .22
    return reverb(x, 1.4, .3)


# ---------------------------------------------------------------- 野営・弓
@sound('people.togi', ja='刃を研ぐ', en='Blade on whetstone', var=3, vol=.55, dist=12)
def _(k):
    s = .6
    g = bp(noise(s, 5430 + k, .1), 1500, 6800) * env(s, (0, 0), (.05, .8), (.26, 1), (.36, .25), (.6, 0)) * wobble(s, 60, .35, 5434 + k)
    return g * .8 + mix(s, (metal(s, 2350 + 120 * k, 5438 + k, .16, .8, 6), .04, .12), (bp(noise(s, 5441 + k, .4), 300, 1200) * env(s, (0, 0), (.1, .7), (.36, 0)), 0, .5))


@sound('people.yumi_hiku', ja='弓を引き絞る', en='Bow drawn', var=2, vol=.7, dist=18)
def _(k):
    s = .85
    cr = 2.2 * bp(grains(s, 46, 5450 + k, 260, 1300, (.004, .02), (.2, 1), 9), 220, 1500) * env(s, (0, .2), (.7, 1), (.85, 0))
    return cr * .9 + nuno(s, 5455 + k, 300, 1800) * .4


@sound('people.yumi_hanatsu', ja='弓弦が鳴る', en='Bow loosed', var=3, vol=.85, dist=26)
def _(k):
    s = .5
    return mix(s, (pluck(146 + 8 * k, .45, .985, .7, .1, 5460 + k), 0, .8), (thump(.2, 180, 80, .02, .04), 0, .6), (whoosh(.32, 5464 + k, 1200, 5200, .05, .2, .8), .015, .7), (wood(.1, 520, 5468 + k, .02), .004, .5))


# ---------------------------------------------------------------- 見せ技
@sound('people.kasumi', ja='霞に紛れる', en='Fades into haze', var=2, vol=.8, dist=20)
def _(k):
    s = .6
    return whoosh(s, 5500 + k, 260, 1800, .4, .4, .7) * .9 + nuno(s, 5504 + k) * .7


@sound('people.kage_shizumu', ja='影に沈む', en='Sinks into shadow', var=2, vol=.95, dist=24)
def _(k):
    s = .8
    x = bp(noise(s, 5510 + k, .7), 120, 900) * env(s, (0, 0), (.1, .7), (.45, 1), (.8, 0))
    bub = grains(s, 26, 5514 + k, 180, 700, (.02, .06), (.3, 1), 12) * env(s, (0, 0), (.25, 1), (.8, 0))
    return drive(x * 1.1 + bub * .8 + sine(glide(s, 210, 62, .22)) * hit(s, .02, .24) * .7, 1.3)


@sound('people.kage_deru', ja='影から躍り出る', en='Bursts from shadow', var=2, vol=1.0, dist=26)
def _(k):
    s = .5
    return mix(s, (bp(noise(s, 5520 + k, .4), 260, 3000) * hit(s, .004, .10), 0, 1), (sine(glide(.3, 70, 330, .1)) * hit(.3, .02, .1), 0, .8), (whoosh(.3, 5524 + k, 700, 3800, .3, .2, .7), .01, .8))


@sound('people.nawa_mawasu', ja='黒縄が唸る', en='Black rope whirls', var=1, vol=.95, dist=26)
def _(k):
    s = 1.0
    t = T(s)
    ph = 2 * np.pi * np.cumsum(np.interp(t, [0, 1], [1.8, 3.9])) / SR
    e = (.5 + .5 * np.sin(ph)) ** 3 * np.interp(t, [0, .15, .9, 1], [0, .7, 1, 0])
    return tvf(noise(s, 5530, .4), 240, 500 + 1500 * e) * e * 2.0


@sound('people.nawa_nageru', ja='黒縄が走る', en='Black rope lashes out', var=2, vol=1.0, dist=28)
def _(k):
    s = .5
    return whoosh(s, 5540 + k, 500, 3600, .12, .3, .8) * 1.1 + mix(s, (bp(noise(.12, 5544 + k), 900, 5200) * hit(.12, .001, .018), .16, 1.1), (thump(.15, 150, 70, .02, .03), .16, .5))


@sound('people.nawa_shimaru', ja='縄が締まる', en='Rope cinches', var=2, vol=.95, dist=22)
def _(k):
    s = .55
    return 1.8 * bp(grains(s, 60, 5550 + k, 300, 1500, (.006, .025), (.3, 1), 8), 260, 1700) * env(s, (0, .4), (.2, 1), (.55, 0)) + mix(s, (thump(.2, 170, 80, .02, .05), 0, .9), (bp(noise(.2, 5554 + k, .3), 400, 2600) * hit(.2, .002, .04), 0, .8))


@sound('people.suna', ja='砂を浴びせる', en='Sand flung', var=2, vol=.9, dist=18)
def _(k):
    s = .55
    return bp(noise(s, 5560 + k, .1), 900, 5600) * env(s, (0, 0), (.04, 1), (.18, .55), (.55, 0)) * .8 + grains(s, 220, 5564 + k, 1800, 6000, (.001, .005), (.1, .8), 4) * env(s, (0, .2), (.12, 1), (.55, 0)) * .7 + nuno(s, 5568 + k) * .5
