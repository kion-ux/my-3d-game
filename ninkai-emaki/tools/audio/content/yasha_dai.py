"""大鐘坊。鐘と太鼓。低い輪の音と高い輪の音は、耳だけで跳ぶかしゃがむかが分かるように、一オクターブ以上離す。
太鼓は曲ではなく、戦いの時計から一打ずつ鳴る（client/yasha/daishou/Ishidatami）ので、頭に間を置かない"""
from band import Band, chudo, odaiko, rim
from blocks import tsurigane
from dsp import *
from nksound import sound
from parts import *


def chain(s, seed, n_=9, span=.6, f=900):
    r = np.random.default_rng(seed)
    return mix(s, *[(metal(.22, f * r.uniform(.8, 1.7), seed + i, .05, .9, 6) + wood(.22, 260 * r.uniform(.8, 1.3), seed + 40 + i, .02) * .4, float(span * i / n_ + r.uniform(0, .03)), float(r.uniform(.35, .9))) for i in range(n_)])


def quake(s, seed, tau=.35):
    return bp(noise(s, seed, .95), 38, 210) * hit(s, .004, tau) * 2.4


@sound('yasha.dai.ashi', ja='大きな足が地を踏む', en='Huge bare feet thud', vol=.8, dist=24, var=3)
def _(k):
    s = .6
    return reverb(thump(s, 128 - 6 * k, 50, .03, .12) * 1.2 + bp(noise(s, 7500 + k, .5), 200, 1500) * hit(s, .002, .03) * .6 + grains(s, 60, 7504 + k, 900, 4200, (.001, .004), (.05, .3)) * hit(s, .02, .16) * .5, .5, .10)


@sound('yasha.dai.shiko', ja='四股が地を割る', en='A stomp shakes the ground', vol=1, dist=64, var=2)
def _(k):
    s = 1.9
    return reverb(thump(s, 150, 34, .05, .34, 2.6) * 1.5 + quake(s, 7510 + k) + bp(noise(s, 7514 + k, .3), 260, 2600) * hit(s, .001, .06) * 1.0 + grains(s, 90, 7517 + k, 500, 3600, (.002, .009), (.1, .7)) * hit(s, .05, .5) * .7, 1.2, .18)


@sound('yasha.dai.katsugu', ja='大槌が持ち上がる', en='A great mallet heaves up', vol=.7, dist=24, var=2)
def _(k):
    s = .7
    return reverb(bp(noise(s, 7520 + k, .8), 90, 520) * swell(s, .55) * 1.2 + mix(s, (wood(.3, 190, 7522 + k, .05), .06, .5), (wood(.3, 150, 7524 + k, .06), .30, .5)), .5, .1)


@sound('yasha.dai.kusari', ja='太い鎖が鳴る', en='Heavy chains clank', vol=.9, dist=40, var=3)
def _(k):
    return reverb(chain(1.1, 7530 + 60 * k, 9, .62, 760 + 60 * k), .7, .14)


@sound('yasha.dai.kashiwa', ja='大きな掌が合わさる', en='Two great palms meet', vol=1, dist=48)
def _(k):
    s = 1.6
    return reverb(smack(s, 7540, 300, 3800, .02) * 1.6 + thump(s, 210, 110, .02, .05) * .8, 1.6, .3)


@sound('yasha.dai.warau', ja='山のような笑い声', en='A mountain of laughter', vol=1, dist=64, var=2)
def _(k):
    # 腹からの「わっはっは」。声帯の鋸波を三つの口の形で通す
    s = 2.7
    out = np.zeros(n(s))
    at, f = .04, 118 - 8 * k
    for i in range(9):
        d = .26 if i < 2 else .20
        v = saw(glide(d, f * (1.16 if i else 1.0), f * .82, .10), seed=7550 + i) * env(d, (0, 0), (.025, 1), (d * .5, .7), (d, 0))
        br = bp(noise(d, 7560 + i + 20 * k, .2), 500, 2600) * env(d, (0, 1), (.03, .7), (.07, .1), (d, 0)) * .55
        form = (620, 1080, 2450) if i % 3 else (560, 900, 2400)
        x = lp(v, 420) * .55 + sum(bp(v, c * .86, c * 1.14) * a for c, a in zip(form, (1.5, 1.0, .35))) + br
        out = mix(s, (out, 0, 1), (x, at, 1.0 - .07 * i))
        at += .30 if i == 0 else .225 + .012 * i
        f *= .985
    return reverb(drive(out * 1.2, 1.6), 1.1, .22, lo=90)


@sound('yasha.dai.suwaru', ja='鐘が地に座る', en='The great bell settles', vol=1, dist=64, var=2)
def _(k):
    s = 2.4
    return reverb(thump(s, 120, 44, .04, .20, 2.2) * 1.3 + quake(s, 7580 + k, .2) * .7 + tsurigane(s, 96, 7582 + k, .7) * .34 + bp(noise(s, 7584 + k, .3), 300, 2400) * hit(s, .001, .05) * .7, 1.0, .16)


def toll(s, f, seed, tau, stick=1.0, k=1.5):
    """撞いた瞬間の「ごぉん」。撞木の重い当たりを先に立てる"""
    x = tsurigane(s, f, seed, tau)
    return drive(x + thump(s, 180, 62, .03, .10, 2) * .9 * stick + wood(s, 210, seed + 9, .035) * .7 * stick, k)


@sound('yasha.dai.tsuku', ja='鐘が低く鳴る（跳べ！）', en='The bell tolls low (jump!)', vol=1, dist=96, var=2)
def _(k):
    s = 5.2
    return fade(reverb(toll(s, 92 - 2 * k, 7600 + k, 1.7), 2.2, .20, 70, 2800)[:n(s)], .0004, 1.2)


@sound('yasha.dai.tsuku_ue', ja='鐘が高く鳴る（伏せろ！）', en='The bell rings high (duck!)', vol=1, dist=96, var=2)
def _(k):
    s = 4.2
    x = toll(s, 262 + 5 * k, 7610 + k, 1.1, .6) + metal(s, 1046, 7614 + k, .55, .9, 7) * .30
    return fade(reverb(x, 2.0, .22, 160, 5200)[:n(s)], .0004, 1.0)


@sound('yasha.dai.tsuku_ware', ja='割れた鐘が、低く鳴る（跳べ！）', en='The cracked bell tolls low (jump!)', vol=1, dist=96, var=2)
def _(k):
    s = 3.6
    x = toll(s, 87 - 2 * k, 7620 + k, .95)
    buzz = np.tanh(x * 5) * .20 * (.5 + .5 * np.sign(sine(np.full(n(s), 87.)))) * hit(s, .004, .55)
    return fade(reverb(x + hp(buzz, 300), 1.8, .20, 70, 3400)[:n(s)], .0004, .9)


@sound('yasha.dai.tsuku_ware_ue', ja='割れた鐘が、高く鳴る（伏せろ！）', en='The cracked bell rings high (duck!)', vol=1, dist=96, var=2)
def _(k):
    s = 3.0
    x = toll(s, 247 + 5 * k, 7630 + k, .62, .6) + metal(s, 940, 7634 + k, .4, 1.0, 7) * .34
    buzz = np.tanh(x * 5) * .16 * (.5 + .5 * np.sign(sine(np.full(n(s), 123.)))) * hit(s, .003, .35)
    return fade(reverb(x + hp(buzz, 700), 1.6, .20, 160, 5600)[:n(s)], .0004, .7)


@sound('yasha.dai.nibui', ja='拍が合わず、鐘は鈍く止まる', en='Off the beat: a dull thunk', vol=.9, dist=32, var=2)
def _(k):
    s = .8
    return reverb(thump(s, 170, 90, .02, .05) * .9 + wood(s, 160, 7640 + k, .05) + tsurigane(s, 118, 7642 + k, .07) * .8, .4, .08)


@sound('yasha.dai.kaesu', ja='鐘の音が、撞いた者へ返る！', en='The toll is thrown back!', vol=1, dist=96)
def _(k):
    # 二つの鐘が半音の近さで重なり、ひとつに吸い寄せられる
    s = 4.4
    a, b = tsurigane(s, 176, 7650, 1.5), tsurigane(s, 264, 7651, 1.2)
    suck = bp(noise(.30, 7652, .6), 120, 1600)[::-1] * env(.30, (0, 0), (.26, 1.3), (.30, 0))
    return fade(reverb(drive(mix(s, (a, 0, 1), (b, .012, .9), (suck, .10, .8), (thump(.9, 220, 46, .05, .25, 2.4), .34, 1.5)), 1.6), 2.4, .26, 70, 6000)[:n(s)], .0004, 1.2)


@sound('yasha.dai.furu', ja='鎖の先で、鐘が唸る', en='The bell howls round on its chain', vol=1, dist=64, var=3)
def _(k):
    s = 1.2
    y = whoosh(s, 7660 + k, 70, 620, .48, 1.4, .25, 2.4, 2.2) * 1.5
    hum = tsurigane(s, 104 + 3 * k, 7664 + k, .8) * swell(s, .48, 2.2, 2.0) * .55
    return reverb(y + hum + chain(s, 7668 + 20 * k, 5, .8, 700) * .22, .8, .16)


@sound('yasha.dai.nageru', ja='鐘が空へ放られる', en='The bell is hurled skyward', vol=1, dist=64)
def _(k):
    s = 2.6
    up = tvf(noise(s, 7670, .5), lo=glide(s, 60, 700, .5), hi=glide(s, 500, 4200, .5)) * env(s, (0, 0), (.08, 1.3), (.6, .6), (1.9, .06), (s, 0)) * 1.4
    hum = tsurigane(s, 120, 7671, 1.1) * env(s, (0, .2), (.2, .9), (2.2, .1), (s, 0)) * .5
    return reverb(up + hum + chain(s, 7672, 8, .4) * .5, 1.6, .24)


@sound('yasha.dai.ochiru', ja='鐘が天から落ちる', en='The bell crashes down', vol=1, dist=96, var=2)
def _(k):
    s = 3.6
    x = thump(s, 170, 30, .06, .42, 2.8) * 1.6 + quake(s, 7680 + k, .5) + tsurigane(s, 84, 7682 + k, 1.2) * .62 + bp(noise(s, 7684 + k, .2), 300, 3800) * hit(s, .001, .07) * 1.1 + grains(s, 130, 7686 + k, 500, 4200, (.002, .010), (.1, .8)) * hit(s, .05, .7) * .8
    return fade(reverb(drive(x, 1.5), 2.0, .22, 50)[:n(s)], .0004, .8)


@sound('yasha.dai.uchi', ja='鐘の外から、撞かれる', en='Struck from outside the bell', vol=1, dist=32, var=2)
def _(k):
    # 中にいる耳のすぐ脇で鳴る
    s = 2.8
    x = tsurigane(s, 110, 7700 + k, .9) + tsurigane(s, 220, 7702 + k, .5) * .5 + thump(s, 130, 60, .02, .10) * .8
    return fade(reverb(np.tanh(x * 1.6), .5, .4, 60, 2200)[:n(s)], .0004, .8)


@sound('yasha.dai.hajikeru', ja='鐘が弾け飛ぶ！', en='The bell bursts away!', vol=1, dist=96)
def _(k):
    s = 3.4
    x = tsurigane(s, 208, 7710, 1.3) + tsurigane(s, 312, 7711, .8) * .7 + thump(s, 230, 50, .05, .22, 2.4) * 1.4 + whoosh(s, 7712, 200, 3600, .30, .9, .6) * .9 + chain(s, 7713, 10, .5) * .4
    return fade(reverb(drive(x, 1.4), 2.0, .24, 70)[:n(s)], .0004, .9)


@sound('yasha.dai.wari', ja='額が鐘を割る', en='A forehead cracks the bell', vol=1, dist=96)
def _(k):
    s = 3.8
    crack = mix(1.2, *[(smack(.3, 7720 + i, 900, 7000, .006) * 1.2 + metal(.3, 1900 * (1 + .13 * i), 7730 + i, .06, 1.2, 6) * .6, t, g) for i, (t, g) in enumerate(((0, 1.2), (.05, .8), (.11, .9), (.20, .6), (.33, .5), (.52, .35)))])
    x = toll(s, 90, 7721, 1.0) + mix(s, (crack, .004, 1.1)) + quake(s, 7722, .3)
    buzz = np.tanh(x * 5) * .2 * (.5 + .5 * np.sign(sine(np.full(n(s), 45.)))) * hit(s, .01, .8)
    return fade(reverb(x + hp(buzz, 300), 2.0, .24, 60)[:n(s)], .0004, .9)


@sound('yasha.dai.saigo', ja='百八つ目が鳴る', en='The hundred and eighth toll', vol=1, dist=128)
def _(k):
    s = 8.5
    x = tsurigane(s, 82, 7740, 3.4) + tsurigane(s, 164, 7741, 2.4) * .55 + tsurigane(s, 246, 7742, 1.6) * .28 + thump(s, 160, 34, .06, .40, 2.6) * 1.4
    return fade(reverb(drive(x, 1.5), 4.0, .30, 50, 3600)[:n(s)], .0004, 2.0)


@sound('yasha.dai.wareru', ja='鐘が砕ける', en='The great bell breaks apart', vol=1, dist=96)
def _(k):
    s = 4.0
    r = np.random.default_rng(7750)
    bits = mix(s, *[(metal(.7, float(r.uniform(240, 1500)), 7751 + i, float(r.uniform(.06, .28)), 1.0, 7) + thump(.7, 150, 70, .02, .06) * .5, float(.04 + 1.7 * r.random() ** 1.7), float(r.uniform(.25, .9))) for i in range(24)])
    return fade(reverb(bits + smack(s, 7790, 600, 6500, .02) * 1.6 + quake(s, 7791, .5) * .8, 2.0, .24, 70)[:n(s)], .0004, .8)


@sound('yasha.dai.kodou', ja='足の裏に、鼓動が響く', en='A pulse through the soles', vol=.8, dist=20)
def _(k):
    s = .6
    return thump(s, 92, 44, .03, .11, 1.6) * 1.2


@sound('yasha.dai.taiko', ja='', en='', vol=1, dist=64, field='music', var=3)
def _(k):
    s = 1.3
    return fade(reverb(odaiko(k), 1.0, .16, 50)[:n(s)], .0003, .3)


@sound('yasha.dai.taiko_ko', ja='', en='', vol=1, dist=64, field='music', var=3)
def _(k):
    return fade(reverb(chudo(k), .6, .12), .0003, .1)


@sound('yasha.dai.fuchi', ja='', en='', vol=1, dist=64, field='music', var=2)
def _(k):
    return fade(reverb(rim(k), .4, .10), .0003, .05)


@sound('yasha.dai.kane_ma', ja='遠くの寺で、鐘が鳴る', en='A bell answers from a far temple', vol=.7, dist=96, var=2)
def _(k):
    s = 7.0
    return fade(lp(reverb(tsurigane(s, 131 - 8 * k, 7800 + k, 2.4), 4.5, .55, 120, 1800)[:n(s)], 1500), .02, 2.0)


# ---------------------------------------------------------------- 曲: 拍を持たない地の音。太鼓が上に乗る
def hibiki(s, base, seed, bright=.3):
    """鐘の余韻だけを伸ばした、うなり続ける和音"""
    t = np.arange(n(s)) / n(s)
    out = np.zeros(n(s))
    r = np.random.default_rng(seed)
    for i, (q, a) in enumerate(((.5, .55), (1, .9), (1.19, .50), (1.5, .45), (2.0, .55), (2.52, .30 * (.5 + bright)), (3.02, .24 * (.4 + bright)), (4.1, .12 * bright), (5.3, .08 * bright))):
        # 切れ目なく回るよう、周波数もうなりも一巡の整数倍に寄せる
        for d in (-1, 1):
            f = round(base * q * (1 + d * .0018) * s) / s
            m = r.integers(1, 5)
            out += np.sin(2 * np.pi * (f * t * s + r.random())) * a * (.62 + .38 * np.sin(2 * np.pi * (m * t + r.random()))) * .5
    return out


def kyoku(name, ja, en):
    return sound('yasha.dai.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@kyoku('yuu', '大鐘坊の地鳴り・夕', 'Music: Daishoubou, dusk')
def _(k):
    s = 24.0
    return norm(hibiki(s, 73.42, 81, .2) + loop(bp(noise(s + 1, 7820, .95), 60, 240), 1.0)[:n(s)] * .25, -5)


@kyoku('yoi', '大鐘坊の地鳴り・宵', 'Music: Daishoubou, nightfall')
def _(k):
    s = 24.0
    return norm(hibiki(s, 73.42, 82, .5) + hibiki(s, 87.31, 83, .3) * .5 + loop(bp(noise(s + 1, 7821, .95), 60, 240), 1.0)[:n(s)] * .3, -4)


@kyoku('joya', '大鐘坊の地鳴り・除夜', 'Music: Daishoubou, the last night')
def _(k):
    s = 24.0
    return norm(hibiki(s, 82.41, 84, .9) + hibiki(s, 98.00, 85, .6) * .6 + hibiki(s, 123.47, 86, .5) * .35 + loop(bp(noise(s + 1, 7822, .95), 60, 240), 1.0)[:n(s)] * .35, -3.5)


@sound('yasha.dai.kyoku.wakare', ja='初日の出', en='Music: the first sunrise', stream=True, q=5, field='music')
def _(k):
    from nanahoshi import KOTAE
    b = Band(60, 8, tail=5)
    b.pad(0, ['D3', 'A3'], 14, .5)
    b.pad(10, ['G3', 'D4'], 12, .5)
    b.pad(20, ['D3', 'A3', 'F4'], 12, .5)
    b.shaku(4, KOTAE, .8)
    for i, nm in enumerate(('D4', 'A4', 'D5', 'F5', 'A5', 'D6')):
        b.koto(16 + i * .5, nm, 3, .42)
    b.taiko(0, .6)
    b.taiko(16, .5)
    return b.mix(dens=.9)


# ---------------------------------------------------------------- 独楽鐘

@sound('yasha.dai.koma_himo', ja='鎖の紐が、一息に引かれる', en='The chain cord rips free', vol=1, dist=64)
def _(k):
    s = 1.5
    r = np.random.default_rng(7900)
    zip_ = mix(s, *[(metal(.12, 900 + 70 * i, 7901 + i, .02, .9, 5), .02 + .20 * (i / 16) ** .7, float(r.uniform(.4, .9))) for i in range(16)])
    up = tvf(noise(s, 7920, .4), lo=glide(s, 200, 2600, .16), hi=glide(s, 1400, 9000, .16)) * env(s, (0, .1), (.19, 1.5), (.26, .2), (s, 0))
    return fade(reverb(zip_ + up + mix(s, (tsurigane(1.2, 220, 7921, .35), .20, .6)), 1.0, .16)[:n(s)], .0004, .3)


@sound('yasha.dai.koma_unari', ja='鐘の独楽が唸る', en='The spinning bell howls', vol=1, dist=48, loop=True)
def _(k):
    # 口が前を過ぎるたびに息をつく、低い「ごうん、ごうん」。一巡に整数回
    s = 1.6
    t = np.arange(n(s)) / n(s)
    beat = .5 + .5 * np.sin(2 * np.pi * 12 * t)
    x = sum(np.sin(2 * np.pi * (round(f * s) * t)) * a for f, a in ((104, .8), (124, .45), (209, .5), (313, .22), (447, .10))) * (.45 + .55 * beat)
    w = loop(bp(noise(s + .4, 7930, .5), 180, 1500), .4)[:n(s)] * (.3 + .7 * beat ** 2)
    g = loop(bp(noise(s + .4, 7931, .1), 2600, 7000), .4)[:n(s)] * .16
    return norm(x * .5 + w * 1.0 + g, -4)


@sound('yasha.dai.koma_hajiku', ja='独楽を弾いた！', en='The spinning bell is knocked away!', vol=1, dist=64)
def _(k):
    s = 2.4
    x = tsurigane(s, 233, 7940, .7) + metal(s, 1320, 7941, .30, 1.0, 7) * .45 + smack(s, 7942, 900, 7000, .012) * 1.1 + thump(s, 200, 70, .02, .09) * .8
    zz = bp(noise(s, 7943, .1), 3000, 9000) * hit(s, .004, .16) * (.5 + .5 * np.sin(2 * np.pi * 46 * np.arange(n(s)) / SR)) * .8
    return fade(reverb(drive(x + zz, 1.4), 1.6, .20, 90)[:n(s)], .0004, .6)


@sound('yasha.dai.koma_taoreru', ja='独楽が回りながら倒れる', en='The great top wobbles down', vol=1, dist=64)
def _(k):
    # 皿と同じ。間がだんだん詰まり、最後は連なって、止まる（2秒）
    s = 3.0
    ev, t, gap = [], .02, .34
    i = 0
    while t < 1.96:
        ev.append((mix(.5, (tsurigane(.5, 150 + 6 * i ** .7, 7950 + i, .10), 0, .8), (thump(.3, 120, 60, .02, .05), 0, .8), (wood(.2, 240, 7990 + i, .02), 0, .4)), t, 1.0 - .28 * t))
        t += gap
        gap = max(.030, gap * .86)
        i += 1
    end = mix(1.0, (thump(1.0, 130, 40, .05, .20, 2.2), 0, 1.4), (tsurigane(1.0, 96, 7999, .4), 0, .6), (quake(1.0, 7998, .2), 0, .6))
    return fade(reverb(mix(s, *ev, (end, 2.0, 1.1)), 1.0, .16, 60)[:n(s)], .0004, .5)


# ---------------------------------------------------------------- 木霊呑み

@sound('yasha.dai.kodama_sui', ja='鐘の口が、風を吸う', en='The bell mouth draws in the wind', vol=1, dist=48, loop=True)
def _(k):
    # 逆さに回した息。低い洞の唸りが、一巡に四度うねる
    s = 2.0
    t = np.arange(n(s)) / n(s)
    m = .5 + .5 * np.sin(2 * np.pi * 4 * t)
    w = loop(bp(noise(s + .5, 8000, .6), 140, 900), .5)[:n(s)] * (.45 + .55 * m)
    h = loop(bp(noise(s + .5, 8001, .2), 1200, 4200), .5)[:n(s)] * (.10 + .22 * m ** 2)
    x = sum(np.sin(2 * np.pi * (round(f * s) * t) + .25 * np.sin(2 * np.pi * 4 * t)) * a for f, a in ((62, .8), (93, .5), (131, .32), (196, .14)))
    return norm(w * 1.4 + h + x * .42, -4)


@sound('yasha.dai.kodama_nomu', ja='音が、ごくりと呑まれる', en='The sound is swallowed whole', vol=1, dist=40)
def _(k):
    s = .7
    f = env(s, (0, 330), (.10, 120), (.16, 210), (.30, 70), (s, 60))
    g = sine(f) * env(s, (0, 0), (.02, 1), (.12, .5), (.17, 1), (.34, .1), (s, 0))
    suck = bp(noise(s, 8010, .4), 300, 2600) * env(s, (0, .2), (.09, 1.2), (.12, 0), (s, 0)) * .8
    return fade(reverb(drive(g * 1.1 + suck + tsurigane(s, 196, 8011, .16) * .5, 1.4), .7, .2, 60)[:n(s)], .0004, .15)


@sound('yasha.dai.kodama_haku', ja='呑んだ音が、吐き返される！', en='The swallowed sound is spat back!', vol=1, dist=64)
def _(k):
    s = 1.7
    x = toll(s, 220, 8020, .42, .9) + bp(noise(s, 8021, .4), 260, 2400) * hit(s, .004, .09) * 1.1 + thump(s, 210, 64, .03, .09) * .9
    return fade(reverb(x, 1.3, .24, 90, 5200)[:n(s)], .0004, .5)


@sound('yasha.dai.kodama_oo', ja='家ほどの木霊が来る！', en='An echo the size of a house!', vol=1, dist=96)
def _(k):
    s = 3.2
    up = tvf(noise(s, 8030, .6), lo=glide(s, 50, 160, .7), hi=glide(s, 700, 2600, .7)) * env(s, (0, 1.2), (.4, 1.0), (1.3, .5), (2.0, 0), (s, 0))
    x = toll(s, 110, 8031, 1.0, 1.2) + tsurigane(s, 165, 8032, .8) * .6 + quake(s, 8033, .6) + up * 1.1
    return fade(reverb(drive(x, 1.6), 1.8, .24, 50, 5200)[:n(s)], .0004, .9)


@sound('yasha.dai.kodama_iki', ja='大鐘坊が息を切らす', en='The bell monk gasps for breath', vol=.9, dist=32)
def _(k):
    s = 2.0
    out = np.zeros(n(s))
    for i, t in enumerate((.05, .52, .98, 1.42)):
        d = .40
        v = bp(noise(d, 8040 + i, .35), 380, 1900) * env(d, (0, 0), (.08, 1), (.20, .4), (d, 0)) + bp(saw(glide(d, 92, 78, .3), seed=8050 + i), 300, 1100) * env(d, (0, 0), (.06, .5), (d, 0)) * .5
        out = mix(s, (out, 0, 1), (v, t, 1 - .13 * i))
    return fade(reverb(out, .6, .12, 80)[:n(s)], .002, .3)


# ---------------------------------------------------------------- 地太鼓

@sound('yasha.dai.jidai_haru', ja='地に、皮が張られていく', en='A hide is drawn tight across the ground', vol=1, dist=72)
def _(k):
    # 革のきしみが、張るほど高く細かくなり、胴に当たって止まる
    s = 1.9
    r = np.random.default_rng(8100)
    creak = np.zeros(n(s))
    t = .06
    while t < .74:
        q = t / .74
        creak = mix(s, (creak, 0, 1), (bp(noise(.05, int(8101 + 999 * t), .3), 300 + 1300 * q, 900 + 2600 * q) * hit(.05, .001, .012), t, .5 + .7 * q))
        t += .040 * (1 - .75 * q) * r.uniform(.7, 1.3)
    tone = sine(glide(s, 46, 118, .7)) * env(s, (0, 0), (.1, .5), (.72, 1), (.76, 0), (s, 0)) * .5
    don = mix(s, (thump(1.1, 170, 72, .03, .22, 2) * 1.2 + wood(1.1, 150, 8102, .08) * .8, .74, 1))
    wind = bp(noise(s, 8103, .7), 120, 900) * swell(s, .72) * 1.1
    return fade(reverb(creak * 1.2 + tone + don + wind, 1.0, .18, 45)[:n(s)], .002, .4)


@sound('yasha.dai.jidai_byou', ja='鋲が、打ち込まれる', en='Studs hammer home', vol=.8, dist=40)
def _(k):
    s = .5
    return fade(reverb(wood(s, 420, 8110, .04) * 1.0 + metal(s, 1300, 8111, .06, .7, 6) * .35 + thump(s, 260, 130, .01, .03) * .6, .5, .14)[:n(s)], .0004, .1)


@sound('yasha.dai.jidai_don', ja='大地の太鼓が鳴る！', en='The earth itself is drummed!', vol=1, dist=96)
def _(k):
    # 腹に来る「どん」。皮の唸りと、遅れて返る胴の鳴り
    s = 2.4
    skin = sum(sine(glide(s, f * 1.55, f, .03)) * hit(s, .002, d) * a for f, d, a in ((44, .62, 1.5), (71, .36, .8), (103, .22, .5), (148, .12, .35)))
    slap = bp(noise(s, 8120, .4), 180, 2200) * hit(s, .001, .035) * 1.2
    body = bp(noise(s, 8121, .9), 60, 240) * hit(s, .03, .40) * .9
    return fade(reverb(drive(skin + slap + body, 1.7), 1.6, .20, 32, 4200)[:n(s)], .0004, .7)


@sound('yasha.dai.jidai_noru', ja='皮に乗って、舞い上がる！', en='You ride the drumskin skyward!', vol=1, dist=40)
def _(k):
    s = .9
    up = sine(glide(s, 150, 470, .16)) * env(s, (0, 1), (.10, .7), (.40, 0), (s, 0))
    return fade(reverb(up * .9 + bp(noise(s, 8130, .4), 600, 4200) * swell(s, .14) * .6 + thump(s, 230, 110, .02, .06) * .9, .6, .16, 80)[:n(s)], .0004, .2)


@sound('yasha.dai.jidai_yabure', ja='太鼓の皮が破れる！', en='The great drumskin tears!', vol=1, dist=80)
def _(k):
    s = 1.8
    rip = grains(s, 420, 8140, 700, 5200, (.001, .006), (0, .34)) * env(s, (0, 1.4), (.30, .8), (.40, 0), (s, 0))
    tear = tvf(noise(s, 8141, .2), lo=glide(s, 900, 260, .3), hi=glide(s, 6000, 1600, .3)) * env(s, (0, 1), (.28, .7), (.36, 0), (s, 0))
    flap = mix(s, *[(bp(noise(.12, 8142 + i, .7), 90, 700) * hit(.12, .004, .03), .42 + .13 * i, .9 - .15 * i) for i in range(5)])
    return fade(reverb(rip * .9 + tear * 1.0 + flap * 1.3 + thump(s, 180, 52, .04, .2) * .8, .9, .16, 50)[:n(s)], .0004, .4)


@sound('yasha.dai.jidai_kishi', ja='足が抜けない', en='Stuck fast, straining', vol=.8, dist=28, var=2)
def _(k):
    s = .6
    r = np.random.default_rng(8150 + k)
    x = mix(s, *[(bp(noise(.05, 8160 + 40 * k + i, .3), 260 + 60 * i, 900 + 160 * i) * hit(.05, .001, .012), .02 + .034 * i + float(r.uniform(0, .01)), .5 + .05 * i) for i in range(12)])
    return fade(reverb(x * 1.6, .4, .1, 80)[:n(s)], .001, .1)


# ---------------------------------------------------------------- 北斗七重塔

@sound('yasha.dai.nanae_hoshi', ja='星が、ひとつ鳴る', en='A star rings out', vol=.9, dist=72)
def _(k):
    # 主題の高さは鳴らす側が決める。元は D5
    s = 1.9
    x = tsurigane(s, 587.3, 8200, .34) * .9 + sine(587.3 * 2.0, s) * hit(s, .002, .30) * .22 + sine(587.3 * 3.01, s) * hit(s, .001, .12) * .12
    return fade(reverb(x + bp(noise(s, 8201, .1), 5000, 11000) * hit(s, .001, .02) * .3, 1.6, .28, 220)[:n(s)], .0004, .5)


@sound('yasha.dai.nanae_ochi', ja='星の鐘が、落ちる！', en='A star-bell crashes down!', vol=1, dist=80)
def _(k):
    s = 2.0
    x = thump(s, 170, 42, .04, .26, 2.4) * 1.5 + quake(s, 8210, .28) + toll(s, 146.8, 8211, .55, .9) * .9 + bp(noise(s, 8212, .3), 300, 3200) * hit(s, .001, .05)
    return fade(reverb(drive(x, 1.4), 1.3, .2, 42, 5600)[:n(s)], .0004, .5)


@sound('yasha.dai.nanae_tsumu', ja='鐘が、積み上がる', en='Bell stacks upon bell', vol=1, dist=72)
def _(k):
    s = .9
    return fade(reverb(metal(s, 320, 8220, .16, 1.0, 9) * .9 + thump(s, 190, 84, .02, .08) * 1.1 + wood(s, 230, 8221, .05) * .5, .9, .2, 60)[:n(s)], .0004, .2)


@sound('yasha.dai.nanae_furu', ja='塔が、傾ぐ', en='The tower leans', vol=1, dist=96)
def _(k):
    # きしみが低くうなり、風が起き、15 tick で塔が落ちてくる
    s = 1.1
    r = np.random.default_rng(8230)
    t, out = .02, np.zeros(n(s))
    while t < .55:
        out = mix(s, (out, 0, 1), (bp(noise(.06, int(8231 + 999 * t), .3), 160, 900) * hit(.06, .001, .016), t, .9))
        t += .034 * r.uniform(.6, 1.4)
    wind = tvf(noise(s, 8232, .6), lo=glide(s, 70, 240, .6), hi=glide(s, 420, 2600, .6)) * swell(s, .74) * 1.8
    return fade(reverb(out * 1.1 + wind + sine(glide(s, 74, 40, .7)) * swell(s, .7) * .7, .8, .16, 34)[:n(s)], .002, .15)


@sound('yasha.dai.nanae_taore', ja='七重の塔が、倒れる！！', en='The seven-bell tower comes down!!', vol=1, dist=128)
def _(k):
    # 地響きの上を、七つの鐘が根元から先へ、主題のまま鳴り抜ける
    s = 3.4
    ne = (1, 1.498, 1.587, 1.335, 1.498, 1.0595, 2)
    bells = mix(s, *[(tsurigane(1.9, 146.8 * q, 8240 + i, .5) * .8 + thump(1.9, 150, 60, .02, .10) * .6, .03 + .075 * i, .95 - .05 * i) for i, q in enumerate(ne)])
    boom = thump(s, 130, 26, .07, .55, 2.6) * 1.9 + quake(s, 8250, .7) * 1.2
    crash = bp(noise(s, 8251, .3), 240, 3600) * hit(s, .002, .16) * 1.1 + grains(s, 170, 8252, 300, 3400, (.003, .014), (.08, 1.5)) * hit(s, .1, .7) * .9
    return fade(reverb(drive(boom + crash + bells * 1.1, 1.7), 2.0, .24, 28, 5600)[:n(s)], .0004, .9)
