"""鉄心。太い木・古い鉄・麻縄・低い川の音だけで組む。大きな体の音は、体からではなく「橋板」から鳴らす。
約束: 得物ごとに耳でわかる芯がある（薙刀=澄んだ薄い刃、鉞=重い鉄、槍=鈴と細い息、鎖=環、刺股=二又の唸り、金砕棒=腹に来る風、弓=弦）。
月輪薙ぎの「高い月」は高い音、「低い月」は低い音で、目を閉じても避け方が分かる。
声は息と、低い短いひと声だけ。言葉は無い。四つめの段では、川の音だけが残る"""
from blocks import tsurigane
from dsp import *
from nksound import sound
from parts import *
from yasha_dai import chain, quake

BO = np.array([1, 2.76, 5.40, 8.93, 13.3])  # 両端が自由な板の、鳴る高さ


def hashi(x, sec=.9, wet=.16):
    """橋の上。板の下に水のある、低い響き"""
    return reverb(x, sec, wet, lo=80, hi=5200, pre=.008)


def kawa(x, sec=2.2, wet=.24):
    """夜の川の上の、遠い響き"""
    return reverb(x, sec, wet, lo=70, hi=4200, pre=.028)


def ita(s, f, seed, tau=.07, ura=.6):
    """橋板を打つ。板の高さ f と、板の下の空き(ura)"""
    x = modes(s, f * BO, tau * np.array([1.5, 1, .55, .34, .2]), [1, .62, .34, .18, .08], seed)
    x = x + modes(s, [92, 137, 188], [tau * 2.4, tau * 1.7, tau * 1.2], [.9, .55, .35], seed + 1) * ura
    return x + bp(noise(s, seed + 2, .1), 700, 4200) * hit(s, .0004, .006) * .55


def kishimu(s, seed, f0=42, f1=70, lo=260, hi=1500, k=1.0):
    """木が軋む。ひっかかっては滑る、を速さを変えながら繰り返す"""
    t = T(s)
    r = rng(seed)
    f = np.interp(t, np.linspace(0, s, 7), np.linspace(f0, f1, 7) * r.uniform(.72, 1.3, 7))
    p = (np.cumsum(f) / SR) % 1
    x = np.exp(-p * 9) * (1 + .5 * noise(s, seed + 1, .3))
    y = 0
    for i, g in enumerate((1, .8, .6, .35)):
        c = lo * (hi / lo) ** (i / 3) * r.uniform(.88, 1.12)
        y = y + bp(x, c * .8, min(c * 1.25, 9000)) * g
    # 端で切れて、ぷつりと鳴らないように
    return y * wobble(s, 7, .5, seed + 2) * env(s, (0, 0), (.012, 1), (s - min(.06, s * .2), 1), (s, 0)) * k * 2.4


def nawa(s, seed, k=1.0):
    """麻縄が締まる"""
    return kishimu(s, seed, 88, 150, 620, 3100, k) + tvf(noise(s, seed + 5, .2), 900, 3600) * swell(s, .55, 2, 1.6) * .10 * k


def koe(s, f, seed, kuchi=(430, 960, 2300), iki=.7, up=.03):
    """低い、短いひと声。ほとんど息"""
    e = env(s, (0, 0), (up, 1), (s * .42, .55), (s, 0))
    v = saw(glide(s, f * 1.12, f * .86, s * .5), seed=seed) * e
    x = v * .9 + noise(s, seed + 1, .35) * env(s, (0, 0), (up * .6, 1), (s * .5, .45), (s, 0)) * iki
    a, b, c = kuchi
    return bp(x, a * .7, a * 1.3) * 1.2 + bp(x, b * .8, b * 1.22) * .6 + bp(x, c * .8, c * 1.25) * .22 + lp(v, 260) * .5


def fuda(s, seed, k=7, span=.5, g=1.0):
    """笈に下げた七枚の木札"""
    r = rng(seed)
    return mix(s, *[(modes(.2, r.uniform(980, 1750) * np.array([1, 2.7, 4.9]), [.030, .016, .008], [1, .5, .2], seed + i) + bp(noise(.2, seed + 50 + i), 2000, 7000) * hit(.2, .0003, .003) * .3, float(span * r.random() ** .8), float(r.uniform(.35, 1)) * g) for i in range(k)])


def mizu(s, seed, at=0.0, k=1.0):
    """橋の下で、水が跳ねる"""
    x = tvf(noise(s, seed, .2), 380, 3400) * env(s, (0, 0), (at + .001, 0), (at + .03, 1), (at + .3, .35), (s, 0)) * .7
    return (x + grains(s, 60 * env(s, (0, 0), (at + .001, 0), (at + .02, 1), (s, 0)), seed + 1, 500, 2600, (.006, .03), (.2, .8)) * .7) * k


# ---------------------------------------------------------------- 本人

@sound('yasha.tetsu.geta', ja='重い足が、橋板を踏む', en='Heavy feet on the planks', vol=.75, dist=30, var=4)
def _(k):
    s = .7
    return hashi(ita(s, (148, 163, 139, 171)[k], 8800 + 5 * k, .075, .9) + thump(s, 120, 52, .025, .075) * .9 + kishimu(s, 8802 + 5 * k, 38, 60, k=.16) * swell(s, .4), .7, .14)


@sound('yasha.tetsu.iki', ja='鉄心が、低く息を吐く', en='Tesshin breathes out, low', vol=.75, dist=24, var=3)
def _(k):
    s = .55
    return reverb(koe(s, (96, 88, 104)[k], 8830 + 3 * k, iki=.9), .5, .12)


@sound('yasha.tetsu.iki_fukai', ja='深く、息を吸って、吐く', en='A long, deep breath', vol=.7, dist=22)
def _(k):
    s = 2.4
    x = bp(noise(s, 8840, .3), 260, 1900)
    e = env(s, (0, 0), (.55, .5), (.9, .05), (1.05, .05), (1.25, 1), (2.0, .25), (s, 0))
    return reverb(tvf(x, 200, 500 + 1500 * e) * e * 1.6 + mix(s, (koe(1.2, 82, 8841, iki=.2, up=.2), 1.1, .35)), .8, .16)


@sound('yasha.tetsu.te', ja='掌を合わせる', en='Great palms meet', vol=.7, dist=20, var=2)
def _(k):
    s = .5
    return reverb(smack(s, 8845 + k, 260, 1900, .022, 2) * .9 + thump(s, 170, 88, .02, .05) * .7, .5, .14)


@sound('yasha.tetsu.oi_naru', ja='笈が鳴り、木札が触れ合う', en='The rack creaks, its tags clatter', vol=.55, dist=22, var=4)
def _(k):
    s = .9
    return reverb(kishimu(s, 8850 + 60 * k, 46, 84, 320, 1500, .55) * swell(s, .3, 1.2, 1.2) + fuda(s, 8852 + 60 * k, 5, .4, .55) + chain(s, 8856 + 60 * k, 3, .4, 1300) * .12, .5, .12)


@sound('yasha.tetsu.fuda', ja='七枚の木札が、順に鳴る', en='Seven wooden tags, one by one', vol=.8, dist=32)
def _(k):
    s = 2.6
    F = [1046, 1175, 1318, 1568, 1760, 2093, 2349]
    return kawa(mix(s, *[(modes(.5, f * np.array([1, 2.7, 5.1]) * .72, [.075, .03, .012], [1, .4, .16], 8870 + i) + bp(noise(.5, 8880 + i), 1800, 6500) * hit(.5, .0003, .004) * .3, .10 + .20 * i, .55 + .07 * i) for i, f in enumerate(F)]), 1.6, .26)


@sound('yasha.tetsu.kobushi', ja='拳を、固く握る', en='A fist closes tight', vol=.6, dist=18, var=2)
def _(k):
    s = .6
    return reverb(kishimu(s, 8890 + k, 60, 120, 500, 2400, .55) * swell(s, .5, 1.6, 1.4) + thump(s, 110, 70, .02, .05) * .3, .4, .08)


@sound('yasha.tetsu.kobushi_furu', ja='拳が、風を押す', en='A fist shoves the air', vol=.9, dist=34, var=3)
def _(k):
    s = .55
    return hashi(whoosh(s, 8900 + k, 90, 900, .46, 1.3, .25, 2.6, 2.4) * 1.4 + thump(s, 96, 58, .1, .12) * swell(s, .5) * .7, .5, .12)


@sound('yasha.tetsu.suwaru', ja='三十年ぶりに、腰を下ろす', en='He sits, after thirty years', vol=.8, dist=26)
def _(k):
    s = 1.8
    return hashi(mix(s, (ita(1.0, 128, 8910, .10, 1.0), .18, 1), (thump(.8, 100, 46, .03, .12), .18, .9), (fuda(.7, 8912, 4, .4), .22, .4), (kishimu(1.1, 8916, 34, 52, k=.5) * swell(1.1, .3), .24, .8), (koe(.9, 84, 8918, iki=.9, up=.1), .55, .5)), .9, .16)


@sound('yasha.tetsu.naderu', ja='笈を、そっと撫でる', en='A hand rests on the old rack', vol=.55, dist=18)
def _(k):
    s = 1.4
    return reverb(tvf(noise(s, 8925, .4), 300, 1500) * swell(s, .4, 1.4, 1.2) * wobble(s, 9, .5, 8926) * .7 + mix(s, (fuda(.8, 8927, 3, .5), .5, .35)), .6, .16)


# ---------------------------------------------------------------- 笈と得物

@sound('yasha.tetsu.nuku', ja='笈から、得物を抜く', en='A weapon is drawn from the rack', vol=.9, dist=32, var=3)
def _(k):
    s = 1.1
    return hashi(mix(s, (kishimu(.4, 8930 + 40 * k, 70, 150, 380, 2200, .9) * swell(.4, .7), 0, .8), (wood(.4, 236 + 20 * k, 8933 + 40 * k, .05), .26, 1), (whoosh(.5, 8934 + 40 * k, 300, 2600, .4, .7, .4), .22, .8), (metal(.7, 1240 + 160 * k, 8935 + 40 * k, .16, .7), .28, .34), (fuda(.7, 8936 + 40 * k, 6, .4), .26, .6)), .7, .16)


@sound('yasha.tetsu.orosu', ja='笈が、橋に下りる', en='The great rack comes down', vol=1, dist=64)
def _(k):
    s = 3.4
    x = mix(s, (thump(1.4, 128, 34, .05, .30, 2.6), 0, 1.6), (ita(1.6, 118, 8960, .20, 1.2), 0, 1.5), (quake(1.6, 8961, .28), 0, .8), (ita(.9, 176, 8963, .09), .17, .7), (fuda(1.8, 8964, 14, 1.2), .05, .6), (chain(1.4, 8966, 7, .7, 1100), .06, .25), (kishimu(1.8, 8968, 30, 46, k=.7) * swell(1.8, .2), .3, .7), (mizu(1.6, 8969), .4, .4))
    return kawa(drive(x, 1.4), 1.8, .20)[:n(s)]


@sound('yasha.tetsu.tateru', ja='役目を終えた得物が、橋に立つ', en='A weapon laid to rest, upright in the bridge', vol=1, dist=64)
def _(k):
    s = 4.2
    x = mix(s, (thump(1.0, 150, 46, .035, .16, 2.4), 0, 1.3), (ita(1.4, 146, 8972, .16, 1.1), 0, 1.2), (tsurigane(4.0, 196, 8973, 1.3), .012, .34), (mizu(1.2, 8974), .3, .28), (modes(3.4, [784, 787, 1568], [1.1, 1.1, .6], [1, .8, .3], 8975), .05, .12))
    return fade(kawa(x, 2.4, .26)[:n(s)], .0004, 1.0)


@sound('yasha.tetsu.tateru_ko', ja='柄の尻が、橋を突く', en='A shaft knocks on the planks', vol=.75, dist=28, var=3)
def _(k):
    s = .7
    return hashi(ita(s, (204, 222, 190)[k], 8980 + 4 * k, .085, .7) + wood(s, 330, 8982 + 4 * k, .035) * .5, .7, .15)


@sound('yasha.tetsu.hibi', ja='得物に、罅が走る', en='A crack runs through the weapon', vol=1, dist=48, var=2)
def _(k):
    s = 1.2
    r = rng(8990 + k)
    x = mix(s, *[(smack(.12, 8991 + 20 * k + i, 1200, 8000, .004) + metal(.12, float(r.uniform(1800, 3900)), 8995 + 20 * k + i, .025, 1.1, 6) * .7, t, g) for i, (t, g) in enumerate(((0, 1.2), (.028, .6), (.05, .9), (.09, .4), (.12, .7), (.19, .35)))], (kishimu(.5, 8998 + k, 120, 220, 900, 3600, .5), .02, .6))
    return hashi(x + thump(s, 190, 90, .02, .05) * .6, .8, .16)


@sound('yasha.tetsu.nukeru', ja='食い込んだ刃が、抜ける', en='The stuck blade wrenches free', vol=.95, dist=40)
def _(k):
    s = 1.3
    return hashi(mix(s, (kishimu(.5, 9002, 60, 190, 340, 2600, 1.1) * swell(.5, .85, 1.4, 5), 0, 1), (ita(.7, 186, 9004, .08), .42, 1.1), (metal(.8, 1080, 9005, .22, .8), .43, .4), (grains(.7, 90 * hit(.7, .002, .12), 9006, 700, 4200, (.002, .012), (.3, 1)), .43, .7)), .8, .16)


@sound('yasha.tetsu.sasaru', ja='得物が、橋に突き立つ', en='It bites deep into the bridge', vol=1, dist=48, var=2)
def _(k):
    s = 1.5
    t = T(s)
    byon = modes(s, np.array([128, 262, 640]) * (1 + .05 * k), [.26, .18, .09], [1, .5, .22], 9010 + k) * (1 + .5 * np.sin(2 * np.pi * 21 * t))
    return hashi(smack(s, 9012 + k, 700, 5200, .010) * 1.1 + ita(s, 172 - 12 * k, 9013 + 4 * k, .10) + thump(s, 170, 62, .025, .09) + byon * .55, .9, .17)


@sound('yasha.tetsu.dosu', ja='重い鉄が、橋に下りる', en='Heavy iron rests on the bridge', vol=.95, dist=36)
def _(k):
    s = 1.2
    return hashi(ita(s, 124, 9020, .13, 1.1) * 1.1 + thump(s, 118, 42, .035, .14, 2.4) * 1.2 + metal(s, 420, 9021, .12, .5, 6) * .22, .9, .16)


@sound('yasha.tetsu.kane', ja='打っても、鳴るばかり', en='He only rings, like a great bell', vol=1, dist=64)
def _(k):
    s = 5.0
    return fade(kawa(tsurigane(s, 132, 9025, 1.7) + thump(s, 150, 58, .03, .10) * .8, 2.6, .26)[:n(s)], .0004, 1.3)


# ---------------------------------------------------------------- 振り

@sound('yasha.tetsu.furu', ja='長柄が、風を裂く', en='A long blade parts the air', vol=.95, dist=36, var=3)
def _(k):
    s = .75
    return hashi(whoosh(s, 9030 + k, 260, 2900, .45, .8, .45, 2.6, 2.2) * 1.2 + metal(s, 1480 + 140 * k, 9034 + k, .16, .6, 6) * swell(s, .5, 3, 2) * .28, .6, .14)


@sound('yasha.tetsu.furu_omo', ja='重い得物が、唸る', en='Something massive howls round', vol=1, dist=48, var=4)
def _(k):
    s = 1.0
    y = whoosh(s, 9040 + k, 62, 780 + 60 * k, .50, 1.5, .24, 2.6, 2.4) * 1.5
    return hashi(y + sine(glide(s, 88 - 4 * k, 62, .3)) * swell(s, .5, 2.6, 2.4) * .55 + tvf(noise(s, 9045 + k), 700, 2600) * swell(s, .52, 4, 3) * .16, .8, .16)


@sound('yasha.tetsu.furu_ko', ja='得物が、くるりと宙を回る', en='A weapon tumbles through the air', vol=.7, dist=32, var=2)
def _(k):
    s = .8
    t = T(s)
    return hashi(tvf(noise(s, 9050 + k, .2), 300, 1900) * swell(s, .45) * (.35 + .65 * np.abs(np.sin(2 * np.pi * 5.5 * t))) * 1.3, .6, .16)


@sound('yasha.tetsu.tsuki', ja='穂先が、まっすぐ走る', en='A spearhead darts straight in', vol=.9, dist=34, var=3)
def _(k):
    s = .5
    x = tvf(noise(s, 9055 + k), glide(s, 500, 2600, .05), glide(s, 2400, 7200, .05)) * env(s, (0, 0), (.05, 1.2), (.11, .4), (s, 0))
    return hashi(x * 1.2 + metal(s, 2350 + 120 * k, 9058 + k, .12, .8, 6) * .22 + thump(s, 180, 110, .03, .04) * .35, .5, .13)


@sound('yasha.tetsu.osu', ja='二又の鉄が、押してくる', en='The iron fork bears down', vol=.95, dist=36)
def _(k):
    s = .8
    x = modes(s, [310, 317, 622, 934], [.4, .4, .2, .12], [1, .9, .4, .2], 9062) * env(s, (0, 0), (.12, 1), (s, 0))
    return hashi(whoosh(s, 9063, 130, 1500, .42, 1.2, .3) * 1.2 + x * .34, .7, .15)


@sound('yasha.tetsu.nageru', ja='縄の付いた得物を、放つ', en='A roped weapon is hurled', vol=1, dist=48)
def _(k):
    s = 1.0
    r = tvf(noise(s, 9068, .1), 1200, 4200) * wobble(s, 46, .8, 9069) * env(s, (0, 0), (.05, .8), (.45, .6), (.8, 0), (s, 0)) * .42
    return hashi(whoosh(s, 9070, 220, 3200, .22, 1, .4, 1.4, 1.4) * 1.3 + r + mix(s, (koe(.4, 112, 9071, iki=.6), 0, .5)), .8, .16)


@sound('yasha.tetsu.nawa', ja='縄が、ぴんと張る（後ろだ！）', en='The rope snaps taut (behind you!)', vol=.95, dist=40)
def _(k):
    s = .8
    return hashi(mix(s, (nawa(.4, 9075, .9) * swell(.4, .8, 1.4, 5), 0, 1), (pluck(118, .6, .985, .6, .2, 9076, .3), .34, .9), (smack(.2, 9077, 900, 5200, .006), .34, .6)), .6, .14)


@sound('yasha.tetsu.nawa_hiku', ja='縄を、力まかせに引く', en='He hauls the rope in', vol=.95, dist=40)
def _(k):
    s = .8
    return hashi(nawa(s, 9080, .7) * swell(s, .35, 1.2, 1.5) + whoosh(s, 9081, 200, 2300, .45, 1, .35) + mix(s, (koe(.4, 116, 9082, iki=.6), 0, .55)), .7, .14)


@sound('yasha.tetsu.uketoru', ja='戻った得物を、掌で受ける', en='He catches it, bare-handed', vol=.85, dist=28)
def _(k):
    s = .6
    return hashi(smack(s, 9085, 300, 2600, .018, 2.4) + wood(s, 210, 9086, .05) * .9 + thump(s, 150, 74, .02, .06) * .7 + fuda(s, 9087, 3, .2, .4), .5, .13)


@sound('yasha.tetsu.suzu', ja='小夜の槍の、鈴', en="The little bell on Sayo's spear", vol=.6, dist=30, var=3)
def _(k):
    s = 1.4
    return kawa(bell((2349, 2637, 3136)[k], s, 9090 + k, .42), 1.2, .24)


# ---------------------------------------------------------------- 鎖・弓

@sound('yasha.tetsu.kusari_furu', ja='鎖が鳴って、伸びる', en='Chain rattles out', vol=.85, dist=34, var=3)
def _(k):
    s = .9
    return hashi(chain(s, 9100 + 60 * k, 11, .55, 1150) * .62 + whoosh(s, 9104 + 60 * k, 220, 2100, .45, .8, .35) * .8, .6, .14)


@sound('yasha.tetsu.kusari_mawasu_ko', ja='分銅が、ゆっくり回る', en='The weight swings in a slow circle', vol=.65, dist=26, var=2)
def _(k):
    s = .8
    return hashi(whoosh(s, 9290 + k, 110, 900, .5, 1.1, .2) * 1.0 + chain(s, 9292 + 30 * k, 4, .6, 1000) * .28, .6, .13)


@sound('yasha.tetsu.kusari_mawasu', ja='分銅が、頭の上で速くなる（抜けろ！）', en='The weight whirls overhead (dash through!)', vol=1, dist=48)
def _(k):
    s = 1.1
    t = T(s)
    ph = np.cumsum(np.interp(t, [0, .85, s], [3.2, 9.5, 10])) / SR
    e = .25 + .75 * np.abs(np.sin(np.pi * ph)) ** 2
    x = tvf(noise(s, 9300, .3), 160, 700 + 1500 * t / s) * e * env(s, (0, .3), (.8, 1.2), (s, 0)) * 1.8
    return hashi(x + chain(s, 9302, 13, .95, 1200) * .34 * env(s, (0, .4), (.85, 1), (s, 0)), .6, .15)


@sound('yasha.tetsu.kusari_nageru', ja='蛇が、飛ぶ', en='The serpent strikes', vol=1, dist=56, var=2)
def _(k):
    s = 1.2
    sha = tvf(noise(s, 9330 + k), 2600, 8200) * env(s, (0, 0), (.02, 1), (.16, .5), (.5, 0), (s, 0)) * .8
    return hashi(sha + chain(s, 9332 + 30 * k, 16, .34, 1250) * .72 + whoosh(s, 9333 + 30 * k, 260, 3400, .14, 1, .4, 1.2, 1.5) * 1.2 + thump(s, 160, 80, .04, .06) * .5, .8, .17)


@sound('yasha.tetsu.kusari_karamu', ja='鎖が、体に巻きつく', en='Chain wraps tight', vol=1, dist=36)
def _(k):
    s = 1.0
    return hashi(mix(s, (chain(.6, 9365, 14, .26, 1000), 0, 1), (metal(.5, 760, 9366, .07, .9, 7), .28, .8), (thump(.5, 170, 80, .02, .06), .28, .9), (nawa(.5, 9367, .4), .3, .5)), .6, .13)


@sound('yasha.tetsu.tsugaeru', ja='矢を、番える', en='An arrow is nocked', vol=.65, dist=24)
def _(k):
    s = .5
    return reverb(mix(s, (wood(.2, 900, 9370, .012), .02, .8), (tvf(noise(.3, 9371, .1), 1500, 6000) * swell(.3, .4) * .4, .05, 1), (wood(.2, 1240, 9372, .010), .22, .9)), .4, .12)


@sound('yasha.tetsu.shiboru', ja='五人張りの弓を、引き絞る', en="A bow for five men, drawn by one", vol=.9, dist=34, var=2)
def _(k):
    s = 1.3
    t = T(s) / s
    return hashi(kishimu(s, 9375 + 9 * k, 40, 128, 240, 1700, 1.0) * env(s, (0, 0), (.2, .7), (1.0, 1), (s, 0)) + nawa(s, 9378 + 9 * k, .35) * t + sine(glide(s, 82, 116, .6)) * env(s, (0, 0), (1.0, .28), (s, 0)), .6, .13)


@sound('yasha.tetsu.shiboru_ko', ja='七つ道具の強弓が、きしむ', en='The great bow creaks', vol=.7, dist=20)
def _(k):
    s = .9
    return reverb(kishimu(s, 9392, 52, 140, 300, 1900, .9) * swell(s, .6, 1.3, 1.5) + nawa(s, 9393, .3), .5, .11)


@sound('yasha.tetsu.hiku', ja='闇の中で、弓が引かれる', en='Somewhere in the dark, a bow is drawn', vol=1, dist=72, var=2)
def _(k):
    s = 1.3
    return kawa(kishimu(s, 9396 + 7 * k, 44, 132, 300, 2000, 1.2) * env(s, (0, 0), (.25, .8), (.65, 1), (s, 0)) + modes(s, [523, 526, 1047], [.7, .7, .3], [1, .8, .3], 9399 + k) * env(s, (0, 0), (.5, .16), (s, 0)), 1.6, .24)


@sound('yasha.tetsu.tsuru', ja='弦が、澄んで止まる（動きを変えろ！）', en='The string falls still (change your step!)', vol=1, dist=72)
def _(k):
    s = 1.4
    x = modes(s, [1318, 1322, 2637, 3951], [.45, .45, .25, .14], [1, .8, .35, .15], 9405)
    return kawa(x * .9 + mix(s, (shime_(.3, 9406), 0, .55)), 1.4, .24)


def shime_(s, seed):
    """短く締まった、合図の革"""
    return modes(s, [410, 655, 905], [.035, .022, .014], [1, .5, .3], seed) + bp(noise(s, seed + 1), 900, 5200) * hit(s, .0004, .010) * .7


@sound('yasha.tetsu.hanatsu', ja='弦が鳴り、矢が飛ぶ', en='The string cracks and the arrow flies', vol=1, dist=96, var=2)
def _(k):
    s = 1.9
    gen = pluck(74 - 4 * k, s, .990, .72, .12, 9410 + k, .5) * hit(s, .001, .45)
    x = smack(s, 9412 + k, 600, 6200, .010) * 1.2 + gen * 1.1 + thump(s, 210, 62, .03, .11, 2.4) * 1.1 + whoosh(s, 9414 + k, 500, 6200, .10, .7, .7, .9, 1.4) * 1.1
    return kawa(drive(x, 1.4), 1.8, .22)[:n(s)]


# ---------------------------------------------------------------- 橋

@sound('yasha.tetsu.ita', ja='橋板が割れる', en='Planks split', vol=1, dist=56, var=3)
def _(k):
    s = 1.6
    r = rng(9420 + k)
    x = mix(s, (smack(.3, 9421 + 30 * k, 500, 5200, .016), 0, 1.3), (ita(.8, 158 - 10 * k, 9422 + 30 * k, .10), 0, 1.2), (thump(.7, 150, 48, .03, .13), 0, 1.1), *[(ita(.35, float(r.uniform(190, 420)), 9425 + 30 * k + i, .035, .2), float(.05 + .6 * r.random()), float(r.uniform(.25, .7))) for i in range(8)], (mizu(1.0, 9440 + k), .45, .4))
    return hashi(x + grains(s, 150 * hit(s, .002, .22), 9445 + k, 700, 4200, (.002, .014), (.3, 1)) * .8, 1.0, .17)


@sound('yasha.tetsu.ita_naru', ja='橋が、軋む', en='The bridge groans', vol=.8, dist=36, var=3)
def _(k):
    s = 1.5
    return hashi(kishimu(s, 9450 + 5 * k, 26 + 3 * k, 48, 180, 1000, 1.1) * swell(s, .4, 1.2, 1.3) + ita(s, 120, 9453 + 5 * k, .06) * .18, 1.0, .18)


@sound('yasha.tetsu.fumikiri', ja='橋板を蹴って、跳ぶ', en='He launches off the planks', vol=1, dist=48, var=2)
def _(k):
    s = 1.1
    return hashi(ita(s, 138 + 9 * k, 9460 + 5 * k, .11, 1.1) * 1.2 + thump(s, 160, 50, .03, .12, 2.4) + whoosh(s, 9462 + 5 * k, 140, 2100, .34, 1.1, .3) * 1.1 + chain(s, 9464 + 30 * k, 4, .3, 1200) * .10, .9, .16)


@sound('yasha.tetsu.suberidome', ja='踏みとどまって、板が鳴く', en='He digs in, the planks shriek', vol=.95, dist=40)
def _(k):
    s = 1.2
    return hashi(kishimu(s, 9470, 180, 70, 420, 2600, 1.2) * env(s, (0, 1), (.4, .6), (.8, 0), (s, 0)) + mix(s, (ita(.6, 150, 9472, .09), .42, .9)) + tvf(noise(s, 9473, .3), 300, 2400) * env(s, (0, .8), (.45, 0), (s, 0)) * .6, .8, .16)


@sound('yasha.tetsu.kumu', ja='橋が、一枚ずつ組み上がる', en='Plank by plank, a bridge builds itself', vol=1, dist=128)
def _(k):
    s = 7.6
    r = rng(9480)
    P, t, g = [], .15, .36
    F = [131, 147, 165, 196, 220]
    i = 0
    while t < 5.9:
        u = t / 5.9
        P.append((ita(.7, F[int(r.integers(5))] * (1 + .5 * (i % 3 == 2)), 9481 + i, .06 + .05 * r.random(), .5 + .5 * r.random()), float(t), float(.30 + .55 * u) * float(r.uniform(.7, 1.1))))
        if i % 9 == 8:
            P.append((thump(.6, 120, 44, .03, .12), float(t), .6 + .3 * u))
        t += g * float(r.uniform(.55, 1.4))
        g = max(.045, g * .945)
        i += 1
    P += [(ita(1.4, 110, 9700, .20, 1.2), 6.0, 1.5), (thump(1.4, 140, 36, .05, .26, 2.6), 6.0, 1.6), (tsurigane(1.6, 98, 9701, .9), 6.0, .35), (kishimu(1.2, 9702, 30, 44, k=.8) * swell(1.2, .3), 6.2, .6)]
    hoshi = tvf(noise(s, 9703, .4), 260, 1500) * env(s, (0, 0), (2, .16), (5.8, .34), (6.2, 0), (s, 0))
    return kawa(mix(s, *P) + hoshi, 2.4, .24)[:n(s)]


@sound('yasha.tetsu.kuzureru', ja='橋が、月明かりに解けてゆく', en='The bridge comes apart into moonlight', vol=.95, dist=96)
def _(k):
    s = 5.0
    r = rng(9710)
    P = [(ita(.8, float(r.uniform(120, 330)), 9711 + i, .07, .4), float(3.6 * r.random() ** .8), float(r.uniform(.2, .7))) for i in range(34)]
    return kawa(mix(s, *P) * env(s, (0, 1), (3.0, .6), (s, 0)) + bp(noise(s, 9760, .5), 300, 2200) * swell(s, .4) * .28 + modes(s, [1046, 1050, 1568, 2093], [1.8, 1.8, 1.2, .8], [1, .9, .5, .3], 9761) * swell(s, .5, 1.4, 1.4) * .22, 2.6, .30)[:n(s)]


@sound('yasha.tetsu.tatsu', ja='大男が、立ち上がる', en='The giant rises to his feet', vol=1, dist=64)
def _(k):
    s = 2.8
    x = mix(s, (kishimu(1.3, 9770, 26, 60, 180, 1100, 1.2) * swell(1.3, .6), 0, .9), (chain(1.6, 9772, 12, 1.2, 900), .15, .30), (fuda(1.6, 9776, 11, 1.1), .3, .5), (ita(1.2, 126, 9778, .13, 1.1), 1.05, 1.2), (thump(1.0, 130, 42, .04, .20, 2.4), 1.05, 1.3), (koe(.9, 86, 9779, iki=.9, up=.06), 1.2, .55))
    return kawa(x, 1.6, .18)[:n(s)]


@sound('yasha.tetsu.tomoru', ja='川上から、灯が流れてくる', en='Lights come drifting down the river', vol=.9, dist=96)
def _(k):
    s = 4.6
    r = rng(9785)
    F = [587, 698, 784, 880, 1047, 1175, 1397]
    P = [(bell(F[i % 7] * (1 if i < 8 else 2), 2.0, 9786 + i, .6), float(.2 + .22 * i + .05 * r.random()), float(.20 + .03 * (i % 4))) for i in range(13)]
    return kawa(mix(s, *P) + tvf(noise(s, 9799, .7), 200, 1100) * swell(s, .5, 1.3, 1.3) * wobble(s, 3, .5, 9800) * .5, 2.6, .32)[:n(s)]


# ---------------------------------------------------------------- 技

@sound('yasha.tetsu.gachi_taka', ja='月が、高く鳴る（伏せろ！）', en='The moon rings high (duck!)', vol=1, dist=72)
def _(k):
    s = 1.2
    return kawa(modes(s, [1568, 1573, 3136, 4180], [.5, .5, .22, .12], [1, .85, .32, .15], 9805) * env(s, (0, 0), (.006, 1), (s, .2)) + tvf(noise(s, 9806), 2400, 7600) * swell(s, .55, 2, 3) * .28, 1.2, .2)


@sound('yasha.tetsu.gachi_hiku', ja='月が、低く鳴る（跳べ！）', en='The moon hums low (jump!)', vol=1, dist=72)
def _(k):
    s = 1.2
    return kawa(modes(s, [196, 197.4, 392, 590], [.55, .55, .3, .16], [1, .9, .5, .25], 9808) * env(s, (0, 0), (.01, 1), (s, .2)) + thump(s, 130, 76, .03, .10) * .6 + tvf(noise(s, 9809, .4), 120, 760) * swell(s, .55, 2, 3) * .7, 1.2, .2)


@sound('yasha.tetsu.gachirin', ja='刃の輪が、橋いっぱいに広がる', en='A ring of blade spreads across the bridge', vol=1, dist=96, var=2)
def _(k):
    s = 2.0
    x = whoosh(s, 9812 + k, 300, 6200, .10, 1, .7, .8, 2.4) * 1.5 + metal(s, 988 + 60 * k, 9814 + k, .7, .9, 8) * .42 + thump(s, 180, 64, .03, .09) * .8
    return kawa(drive(x, 1.3), 1.8, .22)[:n(s)]


@sound('yasha.tetsu.hoshi', ja='星をひとつ、縫う', en='One star, stitched', vol=.9, dist=56)
def _(k):
    s = 1.5
    return kawa(modes(s, [587, 589, 1174, 1762, 2940], [.6, .6, .35, .2, .1], [1, .8, .5, .25, .15], 9820) + smack(s, 9821, 1200, 7000, .005) * .5 + tvf(noise(s, 9822), 1800, 6800) * hit(s, .002, .05) * .5, 1.4, .24)


@sound('yasha.tetsu.hoshi_kie', ja='星を、弾き返す', en='A star, struck back', vol=1, dist=56)
def _(k):
    s = 1.5
    return kawa(modes(s, [587, 591, 1180, 1762, 3520, 4700], [.5, .5, .4, .3, .2, .1], [.8, .7, .7, .5, .4, .2], 9825) + metal(s, 2100, 9826, .16, 1.2, 8) * .7 + smack(s, 9827, 1500, 8500, .006), 1.4, .24)


@sound('yasha.tetsu.kotae', ja='正しい答えが、響く', en='The right answer rings true', vol=.8, dist=36)
def _(k):
    s = 1.3
    return kawa(mix(s, (wood(.5, 660, 9830, .05), 0, .8), (modes(1.2, [880, 1320, 1760], [.45, .35, .2], [1, .6, .25], 9831), 0, .6), (modes(1.0, [1320, 1980], [.4, .25], [1, .4], 9832), .075, .5)), 1.0, .2)


@sound('yasha.tetsu.seki', ja='関が、閉まる（下をくぐれ！）', en='The gate slams shut (slide under!)', vol=1, dist=72)
def _(k):
    s = 1.8
    B = [(wood(.3, float(260 + 26 * i), 9835 + i, .045), .012 * i, .55) for i in range(11)]
    return kawa(mix(s, *B, (ita(1.0, 150, 9850, .12), .15, 1.1), (metal(1.2, 520, 9851, .34, .8, 7), .15, .42), (thump(.8, 150, 54, .03, .12), .15, 1)), 1.4, .19)


@sound('yasha.tetsu.tsuki_ware', ja='月が、割れる', en='The moon cracks', vol=1, dist=128)
def _(k):
    s = 4.2
    r = rng(9855)
    P = [(modes(.9, float(r.uniform(900, 4200)) * np.array([1, 1.47, 2.31]), [.22, .12, .06], [1, .5, .3], 9856 + i), float(.02 + 1.6 * r.random() ** 2), float(r.uniform(.14, .5))) for i in range(30)]
    return kawa(mix(s, (smack(.4, 9890, 900, 9000, .02), 0, 1.6), (tsurigane(4, 220, 9891, 1.5), 0, .6), (thump(1.2, 200, 40, .05, .30, 2.6), 0, 1.3), *P), 3.0, .30)[:n(s)]


@sound('yasha.tetsu.tsuki_ochiru', ja='月のかけらが、川へこぼれる', en='Shards of moon spill into the river', vol=1, dist=128)
def _(k):
    s = 4.6
    r = rng(9895)
    P = [(modes(.8, float(r.uniform(1200, 3600)) * np.array([1, 2.1]), [.25, .1], [1, .4], 9896 + i), float(3.0 * r.random()), float(r.uniform(.08, .26))) for i in range(34)]
    W = [(mizu(.9, 9935 + 2 * i), float(1.1 + 2.4 * r.random()), float(r.uniform(.3, .7))) for i in range(9)]
    return kawa(mix(s, *P, *W) + lp(noise(s, 9960, .8), 420) * env(s, (0, 0), (1.4, .5), (3, .3), (s, 0)) * .8, 2.8, .28)[:n(s)]


@sound('yasha.tetsu.tsuki_modoru', ja='月が、また昇る', en='The moon climbs back', vol=.9, dist=96)
def _(k):
    s = 3.6
    F = [294, 392, 440, 587, 784, 880, 1175]
    return kawa(mix(s, *[(modes(2.4, [f, f * 1.003, f * 2], [.9, .9, .4], [1, .8, .25], 9965 + i) * env(2.4, (0, 0), (.12, 1), (2.4, 0)), .13 * i, .34) for i, f in enumerate(F)]) + tvf(noise(s, 9975, .3), 400, 3000) * swell(s, .45) * .22, 2.6, .32)[:n(s)]


@sound('yasha.tetsu.hito', ja='懐かしい影が、ひとり立つ', en='An old friend stands in the moonlight', vol=.9, dist=72)
def _(k):
    s = 2.2
    v = sum(bp(saw(294 * (1 + d), s, 9980 + i), 500, 900) for i, d in enumerate((-.004, 0, .005))) * env(s, (0, 0), (.18, 1), (.9, .4), (s, 0))
    return kawa(modes(s, [294, 588, 882, 1470], [.9, .6, .35, .18], [1, .6, .3, .15], 9984) * .8 + v * .30 + wood(s, 294, 9985, .05) * .5, 2.0, .3)


@sound('yasha.tetsu.kudakeru', ja='月光の得物が、砕ける', en='A moonlit weapon shatters', vol=1, dist=64, var=2)
def _(k):
    s = 1.8
    r = rng(9990 + k)
    P = [(modes(.7, float(r.uniform(1100, 4600)) * np.array([1, 1.6, 2.4]), [.16, .08, .04], [1, .5, .25], 9991 + 40 * k + i), float(.5 * r.random() ** 1.8), float(r.uniform(.18, .55))) for i in range(18)]
    return kawa(mix(s, (smack(.3, 10075 + k, 1200, 9000, .010), 0, 1.3), *P) + thump(s, 180, 90, .02, .06) * .6, 1.6, .24)


@sound('yasha.tetsu.sengan_ima', ja='拳が満ちる（いま、合わせろ！）', en='The fist is ready (meet it now!)', vol=1, dist=48)
def _(k):
    s = .7
    return reverb(shime_(s, 10080) * 1.1 + modes(s, [1760, 1764, 3520], [.2, .2, .08], [1, .8, .3], 10082) * .8, .6, .14)


@sound('yasha.tetsu.sengan', ja='千貫の拳が、橋の端まで抜ける', en='A thousand-weight blow, clear to the far bank', vol=1, dist=128)
def _(k):
    s = 3.8
    r = rng(10085)
    B = [(ita(.6, float(r.uniform(130, 260)), 10086 + i, .07, .8), .02 + .055 * i, .75 * .93 ** i) for i in range(16)]
    x = mix(s, (thump(1.8, 190, 30, .06, .40, 3.0), 0, 2.0), (smack(.5, 10110, 260, 3600, .03), 0, 1.3), (quake(2.2, 10111, .45), 0, 1.0), (whoosh(1.6, 10112, 70, 2600, .12, 1.4, .4, .8, 2.0), 0, 1.4), *B, (mizu(1.8, 10113), .5, .7))
    return kawa(drive(x, 1.6), 2.4, .22)[:n(s)]


@sound('yasha.tetsu.awaseru', ja='拳と刃が、噛み合う', en='Fist and blade lock together', vol=1, dist=96)
def _(k):
    s = 3.2
    x = metal(s, 640, 10118, .9, 1.1, 10) * .8 + tsurigane(s, 262, 10119, .9) * .5 + thump(s, 230, 44, .04, .24, 2.6) * 1.5 + smack(s, 10120, 700, 7600, .014) * 1.4 + quake(s, 10121, .25) * .6
    return kawa(drive(x, 1.4), 2.2, .24)[:n(s)]


@sound('yasha.tetsu.keta_nuku', ja='橋の大木を、引き抜く', en='He tears a beam out of the bridge', vol=1, dist=96)
def _(k):
    s = 2.8
    r = rng(10125)
    B = [(ita(.6, float(r.uniform(120, 300)), 10126 + i, .08, .7), float(.62 + .9 * r.random()), float(r.uniform(.3, .9))) for i in range(14)]
    x = mix(s, (kishimu(.9, 10142, 24, 90, 170, 1500, 1.6) * swell(.9, .85, 1.4, 5), 0, 1), (thump(1.2, 160, 40, .04, .22, 2.6), .6, 1.4), (smack(.4, 10143, 400, 4200, .03), .6, 1.2), *B, (mizu(1.6, 10144), .8, .7), (koe(.7, 104, 10145, iki=.7), .45, .5))
    return kawa(drive(x, 1.4), 1.9, .2)[:n(s)]


@sound('yasha.tetsu.furu_keta', ja='大木が、唸りをあげて回る（跳べ！）', en='The beam sweeps round (jump!)', vol=1, dist=96)
def _(k):
    s = 1.6
    y = whoosh(s, 10150, 44, 560, .42, 1.8, .22, 2.0, 1.8) * 1.8 + sine(glide(s, 74, 50, .5)) * swell(s, .42, 2.0, 1.8) * .8
    return kawa(drive(y + kishimu(s, 10151, 30, 50, k=.4) * swell(s, .5), 1.4), 1.4, .18)


@sound('yasha.tetsu.keta_utsu', ja='大木が、橋を打つ', en='The beam smashes down', vol=1, dist=128)
def _(k):
    s = 3.0
    r = rng(10155)
    B = [(ita(.6, float(r.uniform(140, 340)), 10156 + i, .07, .6), float(.03 + .8 * r.random() ** 1.3), float(r.uniform(.3, .8))) for i in range(14)]
    x = mix(s, (thump(1.6, 180, 32, .05, .36, 2.8), 0, 1.9), (ita(1.6, 104, 10175, .22, 1.3), 0, 1.5), (smack(.4, 10176, 400, 4600, .022), 0, 1.3), (quake(1.8, 10177, .32), 0, .8), *B, (mizu(1.6, 10178), .45, .6))
    return kawa(drive(x, 1.5), 2.0, .2)[:n(s)]


@sound('yasha.tetsu.keta_korogaru', ja='大木が、転がってくる（跳べ！）', en='The beam comes rolling (jump!)', vol=1, dist=96)
def _(k):
    s = 2.2
    r = rng(10180)
    P, t = [(thump(.7, 150, 46, .03, .15), 0, 1.2), (ita(.8, 118, 10181, .12, 1.1), 0, 1.1)], .16
    i = 0
    while t < 1.7:
        P.append((ita(.4, float(r.uniform(104, 150)), 10182 + i, .055, 1.0), t, (.85 - .30 * t) * (1 if i % 2 == 0 else .6)))
        t += .105 + .02 * r.random()
        i += 1
    return hashi(mix(s, *P) + lp(noise(s, 10215, .85), 260) * wobble(s, 9, .7, 10216) * env(s, (0, 0), (.12, 1), (1.5, .5), (s, 0)) * 1.6, 1.0, .17)
