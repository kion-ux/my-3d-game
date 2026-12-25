"""弾き合い: 鋼・気・樫の五段の音、長く鳴る強い弾き、受け・崩れ・決め手、打ち込み木人"""
from dsp import *
from nksound import sound
from parts import *

SEMI = 2 ** (1 / 12)
KANJI = '一二三四五'


def _hagane(step):
    @sound(f'hajiki.hagane_{step}', ja=f'刃を弾く（{KANJI[step - 1]}）', en=f'Blade deflected ({step})', var=3, dist=40)
    def _(k):
        s = .95 + .10 * step
        f = 1080 * SEMI ** (step - 1) * (1 + .006 * (k - 1))
        t = T(s)
        # 当たり: 刃先のかち合う硬い一点と、刀身の胴鳴り
        tip = smack(s, 7010 + 10 * step + k, 2200, 9500, .0035, 4) * .95
        body = modes(s, [f * .5, f * .5 * 1.51, f * .5 * 2.02], [.050, .036, .026], [1, .7, .5], 7030 + k) * .85
        ring = metal(s, f, 7040 + 7 * step + k, .20 + .035 * step, 1.05) * .62 + metal(s, f * 1.4983, 7050 + k, .13 + .02 * step, 1.15) * .30
        # こすれて散る火花
        spark = grains(s, (180 + 60 * step) * np.exp(-t / .06), 7070 + step * 3 + k, 3600, 11000, (.0004, .003)) * .42
        slide = tvf(noise(s, 7080 + k), 2600 + 4200 * np.minimum(1, t / .09), 13000) * env(s, (0, 0), (.004, .5), (.09, .22), (.16, 0), (s, 0)) * .5
        x = tip + body + ring + spark + slide + thump(s, 420, 210, .014, .028) * .55
        return reverb(drive(x, 1.55), .9, .16 + .015 * step, hi=8500)


def _te(step):
    @sound(f'hajiki.te_{step}', ja=f'腕で払う（{KANJI[step - 1]}）', en=f'Forearm deflects ({step})', var=2, dist=32)
    def _(k):
        s = .62
        f = 392 * SEMI ** (step - 1)
        t = T(s)
        bone = modes(s, [f, f * 1.98, f * 3.4, f * 5.1], [.060, .036, .018, .010], [1, .7, .45, .25], 7110 + step + k) * 1.05
        slap = smack(s, 7120 + step * 5 + k, 700, 5200, .009, 3.5)
        # 気の張りが、薄い鉦のように抜ける
        chi = modes(s, [f * 4, f * 4.02, f * 6.01], [.17, .17, .10], [.30, .24, .14], 7130 + k) * (.7 + .12 * step)
        air = tvf(noise(s, 7140 + k, .4), 500, 900 + 5200 * np.exp(-t / .05)) * hit(s, .002, .055 + .006 * step) * .6
        return reverb(drive(bone + slap + chi + air + thump(s, 250, 150, .02, .035) * .6, 1.6), .5, .13, hi=7000)


def _ki(step):
    @sound(f'hajiki.ki_{step}', ja=f'樫の腕を弾く（{KANJI[step - 1]}）', en=f'Wooden arm deflected ({step})', var=3, dist=36)
    def _(k):
        s = .70
        f = 610 * SEMI ** (step - 1) * (1 + .008 * (k - 1))
        clack = wood(s, f, 7210 + step * 4 + k, .070) * 1.15 + mix(s, (wood(.4, f * 1.335, 7220 + k, .045) * .55, .007, 1))
        trunk = modes(s, [212, 338, 507], [.085, .060, .040], [1, .7, .45], 7230 + k) * .55
        chip = grains(s, 170 * np.exp(-T(s) / .05), 7240 + step + k, 1500, 6200, (.0008, .006)) * .40
        return reverb(drive(clack + trunk + chip + smack(s, 7250 + k, 900, 5600, .006) * .6, 1.5), .55, .15, hi=6500)


for _i in range(1, 6):
    _hagane(_i)
    _te(_i)
    _ki(_i)


@sound('hajiki.tsuyoi_hagane', ja='刃が高く長く鳴る', en='Blades ring out', var=2, dist=56)
def _(k):
    s = 3.0
    t = T(s)
    f = 1396.9 * (1 + .004 * k)
    ring = metal(s, f, 7310 + k, 1.05, .95) * .60 + modes(s, [f * .5, f * .5013, f * 2.0, f * 2.004, f * 3.01], [.9, .9, 1.2, 1.2, .6], [.30, .28, .34, .30, .16], 7315 + k)
    swellring = ring * (1 + .22 * np.sin(2 * np.pi * 5.6 * t) * np.exp(-t / 1.1))
    x = smack(s, 7320 + k, 1500, 9000, .008, 4) * 1.1 + swellring + thump(s, 360, 120, .03, .07, 3) * .85 + modes(s, [402, 611, 884], [.10, .07, .05], [.7, .5, .35], 7325)
    spark = grains(s, 620 * np.exp(-t / .10), 7330 + k, 3200, 12000, (.0004, .004)) * .5
    return reverb(drive(x + spark, 1.5), 1.8, .26, hi=9000)


@sound('hajiki.tsuyoi', ja='攻めを大きく弾き返す', en='Mighty deflection', var=2, dist=48)
def _(k):
    s = 1.7
    t = T(s)
    drum = modes(s, [186, 296, 421, 590, 803], [.26, .19, .13, .09, .06], [1, .75, .55, .4, .25], 7350 + k)
    bell_ = bell(1046.5 * (1 + .003 * k), s, 7355 + k, .62) * .34
    air = tvf(noise(s, 7360 + k, .5), 260, 600 + 4600 * np.exp(-t / .07)) * hit(s, .002, .11) * .9
    return reverb(drive(drum * .9 + bell_ + air + smack(s, 7365 + k, 600, 5200, .016, 4), 1.7), 1.1, .2, hi=7500)


@sound('hajiki.uke_hagane', ja='刃で受ける', en='Blocked with the blade', var=3, dist=28)
def _(k):
    s = .55
    x = metal(s, 560 + 30 * k, 7410 + k, .085, .8) * .6 + smack(s, 7415 + k, 700, 4600, .010) * .8 + thump(s, 260, 120, .02, .05) * .7 + modes(s, [330, 512], [.05, .035], [.6, .4], 7420 + k)
    return reverb(drive(x, 1.7), .4, .12, hi=5200)


@sound('hajiki.kamae', ja='刃を立てて構える', en='Blade raised', var=2, vol=.6, dist=16)
def _(k):
    s = .42
    cloth = whoosh(s, 7430 + k, 480, 1900, .35, .35, .3) * .7
    return cloth + mix(s, (metal(.3, 2350 + 120 * k, 7435 + k, .07, 1.0) * .22 + tvf(noise(.3, 7440 + k), 2600, 9000) * hit(.3, .002, .016) * .35, .10, 1))


@sound('hajiki.hazushi', ja='攻めが空を切る', en='The attack is evaded', dist=28)
def _(k):
    s = .70
    return whoosh(s, 7450, 520, 3600, .28, .6, .8) + mix(s, (bell(1568, .5, 7455, .20) * .35, .10, 1), (wood(.3, 760, 7457, .04) * .5, .09, 1))


@sound('hajiki.taiko', ja='太鼓が一打、危うい気配', en='A drum beat of warning', dist=48)
def _(k):
    s = 1.3
    skin = modes(s, [164, 262, 349, 446, 561, 702], [.34, .23, .17, .12, .09, .06], [1, .85, .6, .45, .3, .2], 7470, bend=.10)
    stick = smack(s, 7475, 700, 3800, .008, 3.5) * .9 + wood(s, 540, 7476, .03) * .35
    rim = modes(s, [932, 1397], [.24, .16], [.12, .08], 7478)
    return reverb(drive(skin + stick + rim, 1.8), .9, .20, hi=4800)


@sound('hajiki.kuzure', ja='構えが崩れる', en='Stance broken', var=2, dist=40)
def _(k):
    s = 1.5
    t = T(s)
    crack = grains(s, 700 * np.exp(-t / .05), 7510 + k, 700, 5200, (.001, .010)) * .8 + smack(s, 7515 + k, 400, 5000, .022, 4)
    fall = modes(s, [523 * .84, 523, 784, 1175], [.30, .34, .22, .12], [.4, .6, .4, .2], 7520 + k, bend=-.12, bend_tau=.25)
    air = whoosh(s, 7525 + k, 1800, 300, .16, .5, .4) * .6
    return reverb(drive(crack + fall * .75 + thump(s, 300, 90, .05, .12, 3) * .8 + air, 1.7), .9, .2, hi=6500)


@sound('hajiki.fumikomi', ja='一気に踏み込む', en='Lunges in', dist=28)
def _(k):
    s = .55
    step = thump(s, 210, 95, .02, .05, 3) * .8 + smack(s, 7550, 350, 2600, .014) * .7
    return drive(step + mix(s, (whoosh(.45, 7555, 620, 3800, .55, .5, .7), .04, 1)), 1.4)


@sound('hajiki.kimete_ha', ja='決め手の一太刀', en='The deciding cut', dist=48)
def _(k):
    s = 2.4
    t = T(s)
    slice_ = tvf(noise(s, 7570), 1200 + 6400 * np.exp(-t / .09), 14000) * hit(s, .001, .085) * 1.25
    ring = metal(s, 1975, 7575, .85, 1.1) * .30 * np.minimum(1, t / .02)
    body = smack(s, 7580, 420, 4200, .020, 4) + modes(s, [247, 392, 622], [.12, .08, .05], [1, .7, .4], 7583) * .8
    hyou = mix(s, (wood(.5, 1180, 7585, .055) * .7, .34, 1))  # 静まってから拍子木が一つ
    return reverb(drive(slice_ + ring + body, 1.6) + hyou, 1.5, .24, hi=8500)


@sound('hajiki.kimete_te', ja='決め手の一打', en='The deciding blow', dist=48)
def _(k):
    s = 2.0
    t = T(s)
    hit_ = smack(s, 7600, 330, 3800, .026, 4.5) * 1.1 + modes(s, [196, 311, 466, 698], [.24, .17, .11, .07], [1, .8, .5, .3], 7605)
    air = tvf(noise(s, 7610, .6), 240, 500 + 4800 * np.exp(-t / .10)) * hit(s, .002, .17)
    hyou = mix(s, (wood(.5, 1180, 7615, .055) * .7, .34, 1))
    return reverb(drive(hit_ + air * .9, 1.8) + hyou, 1.2, .2, hi=6500)


@sound('hajiki.taoreru', ja='体が崩れ落ちる', en='A body falls', var=2, dist=24)
def _(k):
    s = .8
    cloth = tvf(noise(s, 7640 + k), 500, 2600) * hit(s, .004, .10) * .7
    first = thump(s, 260, 110, .03, .07, 3) + smack(s, 7645 + k, 300, 1900, .020) * .6 + modes(s, [212, 335, 508], [.09, .06, .04], [1, .7, .4], 7648 + k) * .7
    limb = mix(s, (thump(.3, 330, 170, .015, .03, 3) * .45 + smack(.3, 7650 + k, 420, 2400, .012) * .35, .13 + .03 * k, 1))
    return reverb(drive(first + cloth + limb, 1.5), .35, .12, hi=3400)


# ------------------------------------------------------------ 打ち込み木人

@sound('hajiki.ki_ataru', ja='木人を打つ', en='Training post struck', var=4, dist=28)
def _(k):
    s = .60
    straw = tvf(noise(s, 7710 + k), 900, 4200) * hit(s, .001, .028) * .8
    trunk = modes(s, [238 + 9 * k, 381 + 12 * k, 596, 910], [.090, .062, .040, .025], [1, .75, .5, .3], 7715 + k)
    return reverb(drive(trunk + straw + smack(s, 7720 + k, 500, 3600, .010) * .7, 1.7), .4, .12, hi=4600)


@sound('hajiki.ki_kishimi', ja='木の胴が軋む', en='Wooden trunk creaks', var=3, dist=20)
def _(k):
    s = .55
    t = T(s)
    rate = 34 + 7 * k + 26 * t / s
    pulse = (np.sin(2 * np.pi * np.cumsum(rate) / SR) > .72).astype(float)
    creak = bp(pulse * (.4 + noise(s, 7740 + k) * .6), 420 + 60 * k, 2600) * swell(s, .4, 1.2, 1.5)
    body = peak(creak, 760 + 90 * k, 5, 4)
    return drive(body * 2.2, 1.6)


@sound('hajiki.ki_uko', ja='木の腕が唸る', en='Wooden arm swings', var=3, vol=.85, dist=24)
def _(k):
    s = .34
    return drive(whoosh(s, 7760 + 9 * k, 380 + 40 * k, 2100 + 200 * k, .46, .9, .35), 1.3) + grains(s, 60 * np.ones(n(s)), 7765 + k, 1400, 4600, (.001, .005)) * swell(s, .45) * .25


@sound('hajiki.ki_fuda', ja='稽古の札を掛け替える', en='Practice tag changed', var=2, dist=16)
def _(k):
    s = .45
    return reverb(wood(s, 880 + 90 * k, 7780 + k, .040) + mix(s, (wood(.3, 1175 + 60 * k, 7785 + k, .030) * .7, .085, 1)), .3, .10)


@sound('hajiki.ashi', ja='足が土を掻く', en='Feet skid', var=3, vol=.8, dist=20)
def _(k):
    s = .46
    grit = grains(s, 420 * swell(s, .22, .7, 1.8), 7810 + k, 500, 2400, (.002, .010)) * .7
    drag = 1.8 * tvf(noise(s, 7815 + k, .8), 420, 2000) * swell(s, .2, .6, 2.2) * wobble(s, 38, .6, 7820 + k) * .8
    return drive(grit + drag + thump(s, 230, 130, .02, .03) * .4, 1.6)


@sound('hajiki.hiza', ja='膝が落ちる', en='Drops to a knee', var=2, dist=20)
def _(k):
    s = .50
    x = thump(s, 420, 190, .02, .035, 3) * .7 + modes(s, [318, 486, 731], [.06, .045, .03], [1, .8, .5], 7830 + k) + smack(s, 7835 + k, 500, 2600, .014)
    return reverb(drive(x + tvf(noise(s, 7840 + k), 900, 3600) * hit(s, .01, .07) * .35, 1.6), .3, .1, hi=3600)


# ------------------------------------------------------------ 斬り結び・鍔迫り合い・三つの返し

@sound('hajiki.kirimusubi', ja='刃と刃が噛み合う', en='Blades lock together', var=2, dist=52)
def _(k):
    s = 1.7
    # 二振りの、わずかに調子の違う刀が同時に鳴る
    a, b = 988 * (1 + .01 * k), 1174.7 * (1 - .008 * k)
    ring = metal(s, a, 7910 + k, .42, 1.0) * .5 + metal(s, b, 7913 + k, .38, 1.05) * .42 + metal(s, a * 2.01, 7916 + k, .16, 1.2) * .2
    body = modes(s, [231, 352, 497, 742], [.12, .09, .07, .05], [1, .8, .6, .4], 7920 + k)
    grind = tvf(noise(s, 7925 + k), 1400, 7000) * env(s, (0, 0), (.02, .1), (.05, .6), (.20, .25), (.32, 0), (s, 0)) * wobble(s, 46, .7, 7927 + k)
    spark = grains(s, 520 * np.exp(-T(s) / .09), 7930 + k, 3000, 11000, (.0004, .004)) * .45
    x = smack(s, 7935 + k, 1100, 8200, .009, 4) * 1.15 + ring + body + grind * .6 + spark + thump(s, 330, 130, .03, .07, 3)
    return reverb(drive(x, 1.8), 1.1, .2, hi=8500)


@sound('hajiki.kirimusubi_te', ja='拳と拳がぶつかる', en='Fists collide', var=2, dist=44)
def _(k):
    s = 1.0
    bone = modes(s, [262, 391, 588, 930], [.12, .08, .05, .03], [1, .8, .55, .3], 7950 + k) * 1.1
    chi = modes(s, [1046, 1049, 1568], [.34, .34, .2], [.3, .26, .16], 7953 + k)
    air = tvf(noise(s, 7956 + k, .5), 320, 900 + 5200 * np.exp(-T(s) / .08)) * hit(s, .002, .13)
    return reverb(drive(smack(s, 7959 + k, 500, 4600, .012, 4) * 1.1 + bone + chi + air * .8 + thump(s, 300, 120, .03, .07, 3), 1.8), .7, .17, hi=7000)


@sound('hajiki.tsubazeri', ja='刃が軋み合う', en='Blades grind', var=2, dist=32)
def _(k):
    s = 1.9
    t = T(s)
    shape = env(s, (0, 0), (.05, .8), (.55, .55), (.70, 1), (1.05, .6), (1.20, 1), (1.45, .7), (1.60, 1), (1.78, .3), (s, 0))
    slip = wobble(s, 27, .8, 7970 + k)
    scrape = tvf(noise(s, 7973 + k), 1100 + 500 * np.sin(2 * np.pi * .9 * t), 6200) * slip * .8
    squeal = np.sin(2 * np.pi * np.cumsum(1310 + 90 * np.sin(2 * np.pi * 3.1 * t) + 60 * slip) / SR) * slip * .16
    sparks_ = grains(s, 170 * shape, 7976 + k, 2600, 10000, (.0004, .003)) * .5
    strain = tvf(noise(s, 7979 + k, .8), 260, 700) * shape * 1.1
    return reverb(drive((scrape + squeal + strain) * shape + sparks_, 1.6), .4, .1, hi=8000)


@sound('hajiki.mikiri', ja='得物を踏みつける', en='Weapon stomped down', var=2, dist=40)
def _(k):
    s = .95
    clank = metal(s, 640 * (1 + .02 * k), 8010 + k, .13, 1.1) * .5 + smack(s, 8013 + k, 1200, 7000, .006) * .6
    foot = thump(s, 340, 120, .03, .09, 3) * 1.1 + modes(s, [224, 341, 512], [.10, .07, .05], [1, .7, .4], 8016 + k) + smack(s, 8019 + k, 300, 2600, .02)
    grit = grains(s, 420 * np.exp(-T(s) / .12), 8022 + k, 600, 3600, (.001, .008)) * .5
    return reverb(drive(clank + foot + grit, 1.8), .6, .16, hi=6500)


@sound('hajiki.fumidai', ja='肩を踏んで跳ぶ', en='Springs off a shoulder', var=2, dist=32)
def _(k):
    s = .75
    step = smack(s, 8040 + k, 380, 3200, .014) + modes(s, [282, 428, 640], [.07, .05, .03], [1, .7, .4], 8043 + k) + thump(s, 300, 160, .02, .05, 3)
    lift = mix(s, (whoosh(.5, 8046 + 7 * k, 420, 3000, .35, .9, .35) * .8, .05, 1))
    return reverb(drive(step + lift, 1.6), .4, .12, hi=6000)


@sound('hajiki.utsusemi', ja='影だけを掴む', en='Only a shadow remains', var=2, dist=32)
def _(k):
    s = 1.2
    puff = tvf(noise(s, 8070 + k, .5), 420, 700 + 4200 * np.exp(-T(s) / .06)) * hit(s, .004, .10)
    cloth = grains(s, 300 * np.exp(-T(s) / .10), 8073 + k, 900, 4200, (.002, .010)) * .4
    # 一息おいて、滴がぱらぱらと落ちる
    wet = sum((mix(s, (thump(.12, 900 - 70 * i + 40 * k, 420, .010, .016, 2) * (.42 - .03 * i), .36 + .055 * i + .02 * ((i * 7 + k) % 3), 1)) for i in range(9)))
    return reverb(drive(puff + cloth + wet, 1.5), .6, .18, hi=6000)
