"""繰音。糸・木・布・三味線の小屋。火薬の音も刃の音も持たない相手なので、爪弾き・拍子木・歯車・緞帳だけで組む。
約束: 絹の糸は澄んだ高い弦、赤い糸はそれより低く唸る弦、切れる時は音が裏返る。耳だけで「張る・弾く・切れる」が分かるように"""
from band import kane, odaiko, shamisen_note
from dsp import *
from nksound import sound
from parts import *


def koya(x, sec=1.1, wet=.20, lo=160, hi=5600):
    """芝居小屋の響き。板張りで、奥が浅く、上に抜ける"""
    return reverb(x, sec, wet, lo=lo, hi=hi, pre=.016)


def ki_(s, f, seed, tau=.075):
    """拍子木。樫の柱を二本打ち合わせた、硬くて短い音"""
    x = modes(s, [f, f * 1.013, f * 2.41, f * 2.76, f * 3.9, f * 5.4], [tau, tau * .9, tau * .55, tau * .4, tau * .26, tau * .15], [1, .6, .5, .34, .24, .14], seed)
    return x + bp(noise(s, seed + 1), 2400, 11000) * hit(s, .0002, .0025) * 1.4 + thump(s, 320, 210, .01, .018, 1.4) * .4


def tsuke(s, seed, f=560):
    """ツケ。板を板で打つ、平たくて大きい音"""
    return wood(s, f, seed, .034) * 1.1 + bp(noise(s, seed + 1, .3), 500, 5200) * hit(s, .0003, .011) * 1.5 + thump(s, 210, 120, .01, .03) * .6


def gen(s, f, seed, tau=.5, buzz=.35, k=.9965):
    """張った糸をひと弾き。f から始めて、ごくわずかに下がって落ち着く"""
    x = pluck(f, s, k, .82, .09, seed, buzz)
    return x * env(s, (0, 1), (tau, .5), (s, 0)) + modes(s, [f * 2.003, f * 3.01], [tau * .5, tau * .3], [.22, .12], seed + 1)


def hari_(s, f0, f1, seed, at=.35):
    """糸が張り詰めてゆく。擦れながら音程が上がる"""
    f = glide(s, f0, f1, at)
    gr = .55 + .45 * wobble(s, 46, .9, seed)
    return (sine(f) * .42 + sine(f * 2.004) * .26 + sine(f * 3.01) * .15 + sine(f * 5.02) * .07) * gr + tvf(noise(s, seed + 1, .1), f * 2.2, np.minimum(12000, f * 5), 18, 4) * .5 * gr


def kishimu(s, seed, base=300, rate=46, spread=.5, up=1.0):
    """木のきしみ。引っかかっては滑る、を細かく繰り返す"""
    r = rng(seed)
    t, parts = 0.0, []
    while t < s - .05:
        u = t / s
        f = base * up ** u * r.uniform(.94, 1.06)
        L = .07
        parts.append((modes(L, [f, f * 1.72, f * 2.9, f * 4.3], [.014, .009, .006, .004], [1, .6, .4, .22], int(r.integers(1, 9999))), t, float(r.uniform(.45, 1))))
        t += (1 / rate) * r.uniform(1 - spread, 1 + spread)
    return mix(s, *parts)


def haguruma(s, seed, times, f=1500, amp=1.0):
    """歯車の爪がひとつずつ落ちる"""
    r = rng(seed)
    return mix(s, *[(wood(.10, f * r.uniform(.92, 1.08), seed + i, .010) * .7 + metal(.10, f * 1.9, seed + 50 + i, .02, .8, 5) * .45, t, amp * float(r.uniform(.7, 1))) for i, t in enumerate(times)])


def nuno_(s, seed, peak=.3, lo=240, hi=3600):
    """厚い布がひるがえる"""
    e = swell(s, peak, 1.4, 1.8)
    flap = bp(noise(s, seed + 2, .9), 60, 300) * wobble(s, 13, .95, seed + 3) * e
    return tvf(noise(s, seed, .5), lo, lo + (hi - lo) * e, 16) * (.35 + .65 * wobble(s, 21, .9, seed + 1)) * e * 1.3 + flap * 1.5


def karan(s, seed, k=5, span=.4, f=420):
    """木の手足が床に散らばる"""
    r = rng(seed)
    p = []
    for i in range(k):
        t = span * (i / max(1, k - 1)) ** 1.4 + float(r.uniform(0, .03))
        p.append((wood(.3, f * r.uniform(.6, 1.9), seed + 11 * i, .035) + thump(.3, 190, 110, .01, .03) * .5, t, float(r.uniform(.5, 1)) * (1 - .45 * i / k)))
    return mix(s, *p)


# ---------------------------------------------------------------- 本人の所作

@sound('yasha.kuri.ashi', ja='白足袋が板を踏む', en='Tabi socks brush the boards', vol=.55, dist=16, var=3)
def _(k):
    s = .4
    return koya(wood(s, 150 + 14 * k, 8300 + k, .04) * .5 + thump(s, 130, 78, .02, .05) * .8 + bp(noise(s, 8303 + k, .5), 500, 2600) * env(s, (0, 0), (.02, .5), (.14, .16), (.26, 0)) * .5, .5, .12)


@sound('yasha.kuri.rei', ja='衣ずれと、小さな鈴', en='Silk rustles; a small bell', vol=.8, dist=28)
def _(k):
    s = 2.0
    silk = nuno_(.9, 8310, .4, 700, 5200) * .6
    r = rng(8311)
    beads = mix(s, *[(bell(f, 1.1, 8312 + i, .26), t, a) for i, (f, t, a) in enumerate(((2093, .34, .4), (2637, .37, .28), (3136, .46, .18), (2093, .72, .14)))])
    return koya(mix(s, (silk, 0, 1), (beads, 0, .8)), 1.6, .26, 300)


@sound('yasha.kuri.yubi', ja='十の指が、糸を繰る', en='Ten fingers work the threads', vol=.8, dist=24, var=3)
def _(k):
    # 指を順に折る。五つの細い爪弾き
    s = .8
    notes = [(587.33, 622.25, 783.99, 880, 932.33), (880, 783.99, 622.25, 587.33, 440), (440, 587.33, 622.25, 880, 1174.66)][k]
    r = rng(8320 + k)
    return koya(mix(s, *[(gen(.45, f * 2, 8321 + 7 * i + 50 * k, .10, .5, .990) * .7 + bp(noise(.45, 8322 + i), 3000, 9000) * hit(.45, .0003, .003) * .5, .012 + .034 * i + float(r.uniform(0, .006)), .55 + .09 * i) for i, f in enumerate(notes)]), .9, .18, 300)


@sound('yasha.kuri.furu', ja='針の爪が空を切る', en='Needle claws comb the air', vol=.9, dist=28, var=3)
def _(k):
    # 五本の針なので、風切りも五筋にほぐれる
    s = .46
    w = mix(s, *[(whoosh(.34, 8330 + 9 * i + 60 * k, 900 + 240 * i, 5200 + 700 * i, .42, .12, .7, 2.6, 2.6), .012 * i, .40) for i in range(5)])
    return koya(w + whoosh(s, 8337 + k, 260, 1500, .4, .7, .1) * .55 + sine(glide(s, 1700 - 90 * k, 2600, .2)) * swell(s, .4, 3, 3) * .07, .5, .12, 260)


@sound('yasha.kuri.itohari', ja='糸が張る', en='Threads draw taut', vol=.95, dist=32, var=3)
def _(k):
    s = .75
    f = (392, 440, 349.2)[k]
    x = hari_(.30, f * .7, f * 2, 8340 + k, .13) * env(.30, (0, 0), (.05, .5), (.27, 1), (.30, 0)) * .8
    ping = gen(s, f * 2, 8343 + k, .22, .4, .994)
    return koya(mix(s, (x, 0, .9), (ping, .27, 1.0), (bp(noise(.05, 8346 + k), 2500, 9000) * hit(.05, .0003, .004), .27, .9)), 1.0, .2, 240)


@sound('yasha.kuri.hajiku', ja='糸が弾けた！', en='A thread snaps against the air!', vol=1, dist=40, var=3)
def _(k):
    # 三味線の撥そのもの。強く、短く、うなりを引く
    s = 1.0
    f = (293.66, 311.13, 261.63)[k]
    sh = shamisen_note(f, .5, False)
    x = mix(s, (sh, 0, 1.0), (gen(s, f * 2, 8350 + k, .16, .7, .992), .002, .6), (whoosh(.22, 8353 + k, 700, 5200, .3, .2, .8, 2, 2), 0, .7))
    return koya(x + smack(s, 8356 + k, 1200, 7000, .006) * .8 + thump(s, 180, 96, .02, .05) * .7, .8, .16, 110)


@sound('yasha.kuri.furiko', ja='傀儡が、糸の先で弧を描く', en='A puppet swings on its threads', vol=1, dist=48)
def _(k):
    s = 1.7
    air = whoosh(s, 8360, 90, 760, .46, 1.3, .25, 1.6, 1.8) * 1.5
    creak = kishimu(s, 8361, 240, 26, .5, 1.6) * swell(s, .42, 1.4, 1.6) * .8
    strain = hari_(s, 110, 164.8, 8362, .7) * swell(s, .48, 1.6, 1.8) * .7
    rattle = mix(s, *[(wood(.14, 520 * q, 8363 + i, .02), .30 + .085 * i, .34) for i, q in enumerate((1, 1.3, .9, 1.6, 1.1, .8, 1.4, 1.2))])
    return koya(air + creak + strain + rattle, 1.0, .18, 60)


@sound('yasha.kuri.fumu', ja='舞台を踏み鳴らす', en='A foot stamps the stage', vol=1, dist=36, var=2)
def _(k):
    # 床下が空なので、低くてよく響く
    s = .9
    return koya(thump(s, 150 - 14 * k, 58, .035, .13, 2.4) * 1.3 + modes(s, [96, 143, 212, 318], [.16, .11, .07, .04], [1, .7, .5, .3], 8370 + k) * .8 + wood(s, 250, 8372 + k, .04) * .7 + smack(s, 8374 + k, 300, 2600, .010) * .6, .8, .18, 40)


@sound('yasha.kuri.hiza', ja='膝が、板につく', en='Knees meet the boards', vol=.9, dist=32)
def _(k):
    s = 1.0
    a = thump(.5, 140, 66, .03, .09) + wood(.5, 210, 8380, .05) * .6
    return koya(mix(s, (a, 0, 1), (a, .11, .7), (nuno_(.6, 8381, .25, 500, 3400), .04, .55), (karan(.6, 8382, 3, .2, 900), .14, .25)), .8, .18, 50)


@sound('yasha.kuri.warau', ja='面の奥で、笑う', en='A laugh, behind a hand', vol=.8, dist=32)
def _(k):
    # 声ではなく、鈴と空気で「ふ、ふ、ふ」
    s = 1.5
    p = []
    for i, (t, f) in enumerate(((.02, 720), (.20, 690), (.36, 650), (.55, 600))):
        L = .20
        br = tvf(noise(L, 8390 + i, .2), f * .8, f * 3.4, 18, 5) * env(L, (0, 0), (.018, 1), (.09, .35), (L, 0))
        v = (sine(glide(L, f * .52, f * .44, .1)) * .5 + sine(glide(L, f * 1.04, f * .88, .1)) * .35 + sine(glide(L, f * 1.56, f * 1.32, .1)) * .12) * env(L, (0, 0), (.022, .8), (.10, .25), (L, 0))
        p.append((br * .8 + v * .5, t, 1 - .16 * i))
    p += [(bell(2637, .9, 8396, .2), .60, .20), (bell(3520, .9, 8397, .16), .66, .12)]
    return koya(mix(s, *p), 1.4, .28, 260)


@sound('yasha.kuri.maki', ja='残りの糸を、巻き取る', en='The last thread is wound in', vol=.9, dist=48)
def _(k):
    s = 2.8
    r = rng(8400)
    t, tick = .05, []
    while t < 2.3:
        tick.append(t)
        t += .15 - .10 * (t / 2.3) + float(r.uniform(-.008, .008))
    reel = haguruma(s, 8401, tick, 1250, .8)
    run = hari_(s, 146.8, 440, 8402, 1.4) * env(s, (0, 0), (.3, .35), (2.2, .9), (2.35, 0), (s, 0)) * .55
    end = gen(.9, 880, 8403, .3, .4, .996)
    return koya(mix(s, (reel, 0, .9), (run, 0, .9), (end, 2.32, .9)), 1.4, .22, 90)


# ---------------------------------------------------------------- 小屋

@sound('yasha.kuri.ki', ja='拍子木', en='Wooden clappers crack', vol=1, dist=72)
def _(k):
    s = .9
    return koya(ki_(s, 1244, 8410), 1.5, .26, 380, 9000)


@sound('yasha.kuri.ki_oo', ja='柝の大打ち！', en='The clappers crash together!', vol=1, dist=96)
def _(k):
    # 拍子木の大打ちに、ツケと大太鼓を重ねる。技の頭と見得の決め
    s = 2.2
    x = mix(s, (ki_(.6, 1108, 8420, .10), 0, 1.2), (ki_(.6, 1244, 8421, .07), .004, .7), (tsuke(.6, 8422), .003, .9), (odaiko(0), .002, 1.0), (kane(0), .004, .16))
    return koya(x, 1.9, .28, 60, 8000)


@sound('yasha.kuri.hi', ja='提灯に灯が入る', en='A lantern is lit', vol=.7, dist=28)
def _(k):
    s = 1.0
    puff = tvf(noise(s, 8430, .5), 160, glide(s, 1800, 500, .2), 14) * env(s, (0, 0), (.05, 1), (.22, .3), (.6, .08), (s, 0))
    return koya(puff * 1.2 + grains(s, 40, 8431, 1500, 6000, (.0008, .003), (.1, .6)) * env(s, (0, .3), (.3, .8), (s, 0)) * .3 + bell(1174.66, s, 8432, .22) * .16, .9, .2, 160)


@sound('yasha.kuri.hi_kie', ja='提灯の灯が落ちる', en='A lantern goes dark', vol=.7, dist=28)
def _(k):
    s = .6
    x = tvf(noise(s, 8440, .4), 200, glide(s, 3200, 300, .10), 16) * env(s, (0, 0), (.02, 1), (.12, .3), (.4, 0), (s, 0))
    return koya(x * 1.3 + thump(s, 170, 80, .03, .05) * .5, .8, .18, 80)


@sound('yasha.kuri.maku', ja='幕が走る', en='The curtain runs', vol=1, dist=64, var=2)
def _(k):
    # 金具の輪が竿を走る、しゃらしゃら。布の重さが後から来る
    s = 1.5
    r = rng(8450 + k)
    t, rings = .02, []
    while t < 1.0:
        rings.append((metal(.16, 2100 * r.uniform(.8, 1.3), int(r.integers(1, 9999)), .035, 1.1, 5), t, float(r.uniform(.12, .34))))
        t += r.uniform(.020, .052)
    return koya(mix(s, *rings) * env(s, (0, .3), (.3, 1), (.9, .8), (1.15, 0), (s, 0)) + nuno_(s, 8452 + k, .42, 170, 2500) * 1.3, 1.0, .16, 60)


@sound('yasha.kuri.kaki', ja='書割が、ひと息に返る', en='The painted flats flip over', vol=1, dist=64)
def _(k):
    # 枠木が次々に返る。最後の一枚で木の受けに当たる
    s = 2.4
    flips = mix(s, *[(nuno_(.34, 8460 + 5 * i, .3, 300, 3200) * .7 + wood(.34, 300 + 22 * i, 8461 + i, .04) * .8, .04 + .085 * i, .5 + .03 * i) for i in range(14)])
    end = tsuke(.9, 8478, 380) * 1.1 + thump(.9, 140, 52, .04, .18) * 1.2
    return koya(mix(s, (flips, 0, 1), (kishimu(1.3, 8479, 170, 38, .5, 1.5), 0, .45), (end, 1.32, 1.1)), 1.2, .2, 45)


@sound('yasha.kuri.nuno', ja='衣が鳴る', en='Cloth snaps open', vol=.9, dist=32, var=3)
def _(k):
    s = .62
    return koya(nuno_(s, 8490 + 5 * k, .22, 380, 4400) * 1.2 + bp(noise(s, 8493 + k, .4), 300, 2400) * hit(s, .004, .02) * .9 + thump(s, 150, 80, .02, .04) * .35, .6, .12, 90)


@sound('yasha.kuri.kemuri', ja='白い煙が立つ', en='White smoke blooms', vol=.9, dist=32, var=2)
def _(k):
    s = 1.0
    x = tvf(noise(s, 8500 + k, .8), 70, glide(s, 1900, 260, .22), 14) * env(s, (0, 0), (.014, 1.2), (.16, .5), (.6, .1), (s, 0))
    return koya(x * 1.4 + thump(s, 140, 52, .05, .12) * 1.0 + paper(s, 8502 + k, 120) * .16, .9, .2, 45)


@sound('yasha.kuri.ita_modori', ja='床板が閉じる', en='The trap slides shut', vol=.9, dist=40, var=2)
def _(k):
    s = .8
    slide = kishimu(.30, 8510 + k, 210, 90, .4, 1.3) * env(.30, (0, .2), (.24, 1), (.3, .3)) * .7
    return koya(mix(s, (slide, 0, .8), (tsuke(.5, 8512 + k, 330) + thump(.5, 160, 74, .02, .07), .26, 1.0)), .8, .16, 50)


# ---------------------------------------------------------------- 技

@sound('yasha.kuri.haru', ja='綾の形が、張られる', en='A figure is strung in the air', vol=1, dist=56)
def _(k):
    # 点から点へ、糸が一本ずつ張られて和音になる
    s = 1.9
    fs = (293.66, 440, 466.16, 587.33, 622.25, 880)
    return koya(mix(s, *[(gen(1.5, f, 8520 + 3 * i, .42, .3, .9975) + bp(noise(1.5, 8521 + i), 2600, 9000) * hit(1.5, .0003, .004) * .5, .02 + .055 * i, .62 - .03 * i) for i, f in enumerate(fs)], (whoosh(.5, 8540, 500, 4600, .5, .2, .7), 0, .6)), 1.6, .26, 140)


@sound('yasha.kuri.hari', ja='糸針が、縫い返す', en='Threaded needles stitch the air', vol=1, dist=48, var=2)
def _(k):
    s = .9
    r = rng(8550 + k)
    p = []
    for i in range(7):
        L = .20
        f = 2600 + 260 * i
        p.append((sine(glide(L, f, f * 1.5, .06)) * hit(L, .004, .03) * .35 + hp(whoosh(L, 8551 + 7 * i + 90 * k, 2200, 8200, .35, .0, .9, 2, 2), 1500) * .8, .02 + .038 * i + float(r.uniform(0, .01)), .6))
    return koya(mix(s, *p, (gen(.6, 587.33, 8595 + k, .12, .5, .991), .02, .5)), .7, .16, 260)


@sound('yasha.kuri.naraku', ja='床板が、跳ね上がる！', en='The floor flies open!', vol=1, dist=56, var=2)
def _(k):
    s = 1.3
    spring = sine(glide(.4, 120, 330, .05)) * hit(.4, .002, .07) * .6
    return koya(mix(s, (tsuke(.6, 8600 + k, 290) * 1.3 + thump(.6, 190, 50, .035, .16, 2.6) * 1.5, 0, 1), (spring, 0, .9), (karan(.9, 8602 + 40 * k, 6, .5, 360), .16, .5), (tvf(noise(1.0, 8604 + k, .9), 50, glide(1.0, 900, 160, .2), 14) * env(1.0, (0, 0), (.02, 1), (.4, .3), (1.0, 0)), .01, .9)), 1.0, .2, 38)


@sound('yasha.kuri.naraku_naru', ja='床下で、何かが回りだす', en='Something turns beneath the stage', vol=1, dist=56)
def _(k):
    # 床を抜く前の合図。歯車が詰まってゆく
    s = 2.0
    r = rng(8610)
    t, ticks = .02, []
    while t < 1.55:
        ticks.append(t)
        t += .16 * (1 - .72 * t / 1.6) * float(r.uniform(.92, 1.08))
    low = bp(noise(s, 8611, .9), 46, 210) * env(s, (0, 0), (.4, .7), (1.5, 1), (1.7, 0), (s, 0)) * 1.4
    return koya(haguruma(s, 8612, ticks, 760, 1.0) + low + kishimu(s, 8613, 120, 30, .5, 1.8) * env(s, (0, .2), (1.5, 1), (1.7, 0), (s, 0)) * .8 + mix(s, (tsuke(.4, 8614, 420), 1.62, .8)), 1.1, .2, 36)


@sound('yasha.kuri.furue', ja='床板が、震える', en='The boards shiver', vol=.9, dist=32, var=2)
def _(k):
    s = .55
    r = rng(8620 + k)
    return koya(mix(s, *[(wood(.12, 260 * r.uniform(.8, 1.4), 8621 + 9 * i + 80 * k, .018), .012 + .040 * i, .35 + .055 * i) for i in range(11)]) + bp(noise(s, 8640 + k, .9), 50, 190) * env(s, (0, 0), (.4, 1), (s, 0)) * .8, .5, .12, 44)


@sound('yasha.kuri.kireru', ja='糸が切れた！', en='A thread is cut!', vol=1, dist=48, var=2)
def _(k):
    # 張りが裏返って、だらりと落ちる
    s = 1.1
    f = (880, 783.99)[k]
    snap = smack(s, 8650 + k, 2400, 11000, .004, 3) * 1.4 + modes(s, [f * 3.1, f * 4.7], [.03, .02], [.6, .4], 8652)
    slack = pluck(f, .5, .988, .7, .1, 8653 + k, .6)
    slack = slack * env(.5, (0, 1), (.12, .4), (.5, 0))
    fall = sine(glide(s, f * 1.6, f * .30, .10)) * hit(s, .001, .11) * .34
    lash = whoosh(.34, 8656 + k, 1200, 7000, .22, .1, .9, 1.4, 2.4)
    return koya(mix(s, (snap, 0, 1), (slack, .002, .8), (fall, 0, 1), (lash, .01, .8)), .9, .18, 220)


@sound('yasha.kuri.akaito', ja='赤い糸が、うなる', en='The red thread hums', vol=1, dist=56, var=2)
def _(k):
    # 絹の糸より低く、うなりを引く。鼓動のように二度ふくらむ
    s = 2.0
    f = (146.83, 155.56)[k]
    hum = (sine(np.full(n(s), f)) * .5 + sine(np.full(n(s), f * 1.006)) * .45 + sine(np.full(n(s), f * 2.01)) * .3 + sine(np.full(n(s), f * 3.02)) * .16) * env(s, (0, 0), (.08, 1), (.34, .35), (.52, .9), (1.2, .4), (s, 0))
    return koya(mix(s, (gen(1.8, f * 2, 8660 + k, .5, .75, .9975), 0, 1.0), (shamisen_note(f, .9, False), 0, .8), (hum, .02, .8), (whoosh(.4, 8662 + k, 400, 3600, .35, .4, .5), 0, .5)), 1.3, .22, 70)


@sound('yasha.kuri.hajikeru', ja='張りつめた糸が、まとめて弾け飛ぶ！', en='Every taut thread bursts at once!', vol=1, dist=80)
def _(k):
    s = 2.2
    r = rng(8670)
    p = [(smack(.5, 8671, 900, 8000, .010) * 1.4 + thump(.5, 170, 50, .04, .18, 2.6) * 1.2, 0, 1)]
    for i in range(16):
        f = float(r.choice([440, 587.33, 622.25, 783.99, 880, 1174.66]))
        t = .30 * (i / 16) ** 1.3
        p.append((pluck(f, .5, .989, .85, .1, 8672 + i, .7) * env(.5, (0, 1), (.1, .4), (.5, 0)) + smack(.5, 8690 + i, 2600, 11000, .003) * .6, t, .55 - .02 * i))
        p.append((whoosh(.3, 8710 + i, 1400, 7600, .2, .0, .9, 1.3, 2.4), t, .30))
    return koya(mix(s, *p), 1.5, .24, 70)


@sound('yasha.kuri.kire_ichi', ja='最後の一本が、切れる', en='The last thread parts', vol=1, dist=96)
def _(k):
    # 音が一度すべて消え、細い一音だけが長く残る
    s = 4.2
    snap = smack(s, 8730, 2600, 12000, .004) * 1.1
    ring = modes(s, [1174.66, 1176.1, 2349.3, 3523.9, 4698.6], [2.2, 2.0, 1.2, .7, .4], [1, .7, .35, .18, .08], 8731) * .7
    fall = sine(glide(s, 1760, 293.66, .22)) * hit(s, .001, .24) * .35
    low = thump(s, 110, 44, .06, .4, 1.6) * .7
    return koya(snap + ring + fall + low, 2.8, .34, 90)


@sound('yasha.kuri.tenjou', ja='天井が、割れる', en='The ceiling splits open', vol=1, dist=96)
def _(k):
    s = 3.2
    crack = mix(s, *[(tsuke(.5, 8740 + 3 * i, 260 + 40 * i) * .9, t, a) for i, (t, a) in enumerate(((.02, 1), (.16, .6), (.24, .8), (.50, .5), (.62, .9), (.95, .6)))])
    groan = kishimu(s, 8760, 92, 34, .5, 1.7) * env(s, (0, 0), (.3, 1), (1.8, .8), (2.6, 0), (s, 0)) * 1.3
    rain = karan(2.2, 8761, 15, 1.7, 620)
    low = bp(noise(s, 8762, 1.0), 34, 150) * env(s, (0, 0), (.2, 1), (1.6, .7), (s, 0)) * 1.7
    return koya(mix(s, (crack, 0, 1), (groan, 0, .9), (rain, .5, .55), (low, 0, 1), (odaiko(1), .02, 1.0)), 1.8, .24, 32)


@sound('yasha.kuri.te_oriru', ja='大きな手が、天から下りる', en='Vast hands descend from above', vol=1, dist=96)
def _(k):
    # 指の節がひとつずつ鳴りながら、低い和音がのしかかる
    s = 3.6
    knuckles = mix(s, *[(wood(.3, 190 + 16 * (i % 5), 8770 + i, .05) + thump(.3, 140, 80, .02, .04) * .6, .25 + .17 * i, .55) for i in range(14)])
    ch = sum(sine(np.full(n(s), f), phase=i) * a for i, (f, a) in enumerate(((73.42, .7), (77.78, .35), (110, .5), (146.83, .3), (155.56, .22)))) * env(s, (0, 0), (1.4, 1), (2.4, .8), (s, 0)) * (.8 + .2 * wobble(s, 4, .8, 8790))
    ropes = kishimu(s, 8791, 150, 22, .6, .7) * env(s, (0, .1), (1.2, 1), (3.0, .4), (s, 0)) * .8
    return koya(knuckles + ch * .9 + ropes + whoosh(s, 8792, 50, 420, .55, 1.6, .15, 1.4, 1.6) * .8, 2.2, .28, 30)


@sound('yasha.kuri.te_sasu', ja='大きな指が、突き立つ！', en='A giant finger stabs down!', vol=1, dist=72, var=3)
def _(k):
    s = 1.4
    # 鳴るのは突き立った瞬間。風はその前の一瞬だけ
    air = whoosh(.10, 8800 + k, 160, 1900, .5, 1.0, .3, 1.4, 2.4)
    slam = thump(1.1, 170 - 10 * k, 40, .04, .22, 2.8) * 1.6 + tsuke(1.1, 8803 + k, 250 + 20 * k) * 1.0 + bp(noise(1.1, 8806 + k, .5), 180, 2600) * hit(1.1, .001, .05) * 1.0
    return koya(mix(s, (air, 0, .9), (slam, .03, 1.2), (karan(.9, 8809 + 30 * k, 5, .5, 700), .10, .36)), 1.0, .18, 34)


@sound('yasha.kuri.te_utsu', ja='両の手が、舞台を打つ！！', en='Both hands strike the stage!!', vol=1, dist=96)
def _(k):
    s = 2.8
    boom = thump(s, 140, 28, .07, .5, 2.8) * 2.0 + modes(s, [52, 78, 117, 166], [.5, .36, .24, .14], [1, .7, .5, .3], 8850) * 1.0
    slap = tsuke(s, 8851, 210) * 1.4 + bp(noise(s, 8852, .4), 240, 3800) * hit(s, .001, .09) * 1.3
    boards = karan(2.2, 8853, 16, 1.2, 480)
    return koya(drive(boom + slap, 1.6) + mix(s, (boards, .08, .6), (odaiko(0), .003, 1.1), (kane(0), .01, .12)), 1.7, .24, 28)


@sound('yasha.kuri.hodoke', ja='大きな手が、糸からほどける', en='The great hands come unstrung', vol=1, dist=96)
def _(k):
    # 糸が次々に抜け、木の手が力を失って鳴る
    s = 4.0
    fs = (1174.66, 932.33, 880, 783.99, 622.25, 587.33, 466.16, 440, 311.13, 293.66)
    pulls = mix(s, *[(gen(1.4, f, 8880 + i, .3, .4, .996) + smack(1.4, 8890 + i, 2600, 10000, .003) * .5, .05 + .13 * i, .6) for i, f in enumerate(fs)])
    drop_ = mix(s, (karan(2.0, 8901, 18, 1.5, 260), 1.35, .9), (thump(1.6, 120, 34, .06, .35, 2.2), 1.40, 1.1))
    return koya(pulls + drop_ + kishimu(s, 8902, 130, 24, .6, .6) * env(s, (0, .2), (1.2, .9), (2.4, 0), (s, 0)) * .7, 2.2, .3, 36)


# ---------------------------------------------------------------- 傀儡

@sound('yasha.kuri.kata', ja='木の足が、板を鳴らす', en='Wooden feet clack', vol=.75, dist=24, var=4)
def _(k):
    s = .4
    f = (330, 392, 300, 360)[k]
    return koya(wood(s, f, 8910 + k, .035) + mix(s, (wood(.2, f * 1.5, 8914 + k, .02), .045, .4)) + thump(s, 170, 100, .015, .03) * .4, .5, .12, 90)


@sound('yasha.kuri.taoreru', ja='傀儡が、糸を失って崩れる', en='A puppet collapses, unstrung', vol=1, dist=40, var=2)
def _(k):
    s = 1.4
    return koya(karan(s, 8920 + 200 * k, 11, .62, 420) + mix(s, (nuno_(.6, 8940 + k, .3, 260, 2600), 0, .6), (thump(.8, 140, 62, .03, .10), .10, .9)), .9, .18, 50)


@sound('yasha.kuri.karakuri', ja='からくりが、起きる', en='Clockwork engages', vol=.9, dist=32, var=2)
def _(k):
    s = .8
    ticks = [.01 + .045 * i * (1 - .035 * i) for i in range(9)]
    return koya(haguruma(s, 8950 + 30 * k, ticks, 1350 - 160 * k, .9) + mix(s, (wood(.3, 420, 8980 + k, .05) + metal(.3, 900, 8982 + k, .06, .8, 6) * .5, .40, 1)) + kishimu(s, 8984 + k, 300, 60, .4, 1.4) * env(s, (0, .3), (.36, .8), (.42, 0), (s, 0)) * .5, .7, .16, 120)


@sound('yasha.kuri.kasa', ja='傘が、ぱっと開く', en='A parasol pops open', vol=.9, dist=32)
def _(k):
    s = .8
    ribs = mix(s, *[(wood(.1, 1500 + 60 * i, 8990 + i, .008), .018 + .009 * i, .32) for i in range(12)])
    return koya(ribs + mix(s, (bp(noise(.4, 9003, .5), 130, 2600) * hit(.4, .002, .045) * 1.4 + paper(.4, 9004, 260) * .7, .10, 1.1), (wood(.2, 700, 9005, .03), .12, .7)), .7, .16, 90)


@sound('yasha.kuri.mai', ja='傘が、くるりと回る', en='The parasol whirls', vol=.85, dist=32, var=2)
def _(k):
    s = .62
    return koya(whoosh(s, 9010 + k, 240, 2200, .45, .6, .5) * (.55 + .45 * wobble(s, 28, .9, 9012 + k)) + paper(s, 9014 + k, 90) * .35, .6, .14, 90)


@sound('yasha.kuri.kon', ja='狐が、ひと声', en='The fox puppet yips', vol=.9, dist=40)
def _(k):
    # 生きた声ではなく、木の笛に息を通した「こん」
    s = .7
    f = env(s, (0, 520), (.03, 860), (.10, 700), (.20, 470), (s, 440))
    v = (sine(f) * .7 + sine(f * 2.01) * .32 + sine(f * 3.02) * .14) * env(s, (0, 0), (.012, 1), (.10, .7), (.20, 0), (s, 0))
    return koya(v + tvf(noise(s, 9020, .1), f * 1.4, f * 4, 18, 6) * env(s, (0, 0), (.01, .8), (.16, .2), (.22, 0), (s, 0)) * .7 + wood(s, 980, 9021, .02) * .5, .9, .22, 200)


@sound('yasha.kuri.suzu', ja='神楽鈴', en='Kagura bells shiver', vol=.9, dist=48, var=2)
def _(k):
    s = 1.3
    r = rng(9030 + k)
    return koya(mix(s, *[(bell(float(r.uniform(2700, 4600)), 1.0, 9031 + i + 40 * k, .20), float(.005 + .16 * r.random() ** 1.5), float(r.uniform(.12, .4))) for i in range(18)]), 1.6, .26, 500, 10000)


@sound('yasha.kuri.oni', ja='鬼の傀儡が、吼える', en='The ogre puppet roars', vol=1, dist=56)
def _(k):
    # ふいごと、うなり板。生き物の声にはしない
    s = 1.5
    f = env(s, (0, 62), (.25, 104), (.8, 88), (s, 52))
    body = saw(f, s, 9050)
    growl = drive((body + saw(f * 1.507, s, 9051) * .5) * (.45 + .55 * wobble(s, 31, .95, 9052)), 2.6)
    v = peak(peak(bp(growl, 80, 2600), 420, 2.2, 3.2), 980, 2.6, 2.4) * env(s, (0, 0), (.09, 1), (.8, .8), (s, 0))
    return koya(v * .9 + bp(noise(s, 9053, .6), 160, 1500) * env(s, (0, 0), (.12, .7), (.9, .4), (s, 0)) * .7 + kishimu(s, 9054, 150, 34) * .3, 1.2, .22, 45)


@sound('yasha.kuri.zenmai', ja='ぜんまいが巻かれてゆく……！', en='A mainspring winds tighter...!', vol=1, dist=40)
def _(k):
    # 抱え樽。爆ぜる前の合図なので、最後まで詰まってゆく
    s = 1.9
    t, ticks = .02, []
    while t < 1.75:
        ticks.append(t)
        t += max(.026, .15 * (1 - t / 1.9))
    return koya(haguruma(s, 9060, ticks, 1050, 1.0) + hari_(s, 180, 760, 9061, 1.1) * env(s, (0, .1), (1.7, .9), (1.78, 0), (s, 0)) * .45, .6, .14, 130)


@sound('yasha.kuri.futa', ja='蓋が、跳ねる', en='A lid pops', vol=.9, dist=32)
def _(k):
    s = .7
    return koya(tsuke(s, 9070, 480) * .9 + sine(glide(s, 240, 620, .05)) * hit(s, .002, .08) * .5 + mix(s, (wood(.3, 620, 9071, .03), .20, .5), (wood(.3, 560, 9072, .03), .29, .3)), .7, .16, 100)
