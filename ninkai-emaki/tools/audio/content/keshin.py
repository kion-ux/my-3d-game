"""化身。面は木、衣は絹、足は舞台の床。化身ごとに、鳴り物をひとつずつ持つ（緋扇=扇の拍子と拍子木）"""
from band import chudo, kane, odaiko, rim, suzu
from dsp import *
from nksound import sound
from parts import *


def silk(s, seed, lo=260, hi=3200, flap=18):
    """大きな絹が風をはらむ"""
    return bp(noise(s, seed, .3), lo, hi) * swell(s, .4, 1.4, 1.7) * (.45 + .55 * wobble(s, flap, .9, seed + 1))


def flame(s, seed, lo=180, hi=1700, crackle=60):
    """塗りの炎。低いうねりと、はぜる粒"""
    return bp(noise(s, seed, .6), lo, hi) * wobble(s, 9, .55, seed + 1) + grains(s, crackle, seed + 2, 1500, 6500, (.0006, .006)) * .5


def stage(s, seed, f=92):
    """檜舞台の床を踏む。板が鳴り、床下の甕が返す"""
    plank = wood(s, 210, seed, .09) * 1.0 + wood(s, 330, seed + 1, .05) * .6
    jar = modes(s, f * np.array([1, 1.51, 2.33, 3.2, 4.6]), [.30, .32, .26, .18, .12], [.6, .9, .9, .6, .4], seed, bend=.3, bend_tau=.05)
    return drive(plank * 1.4 + jar * .55 + smack(s, seed + 2, 300, 2600, .03) * 1.3, 1.8)


def pachi(s, seed, f=760):
    """扇を鳴らす・畳む。骨が揃って、最後に親骨が打つ"""
    run = mix(s, *[(wood(.06, f * (1.25 - .03 * i), seed + i, .010), .004 + .010 * i, .22 + .03 * i) for i in range(11)])
    return run + mix(s, (wood(.3, f, seed + 20, .035) + smack(.3, seed + 21, 900, 5200, .007) * .8, .125, 1.1))


def bara(s, seed, up=True):
    """扇をひと息に開く。紙が張り、骨がばらりと鳴る"""
    t = np.cumsum(np.linspace(.020, .006, 13)) if up else np.cumsum(np.linspace(.006, .016, 13))
    run = mix(s, *[(wood(.05, 620 + 34 * i, seed + i, .008) + smack(.05, seed + 40 + i, 1500, 6000, .003) * .6, float(t[i]), .30 + .02 * i) for i in range(13)])
    return run + mix(s, (paper(min(.5, s - .02), seed + 60, 260, 6000), .02, .7))


# ---------------------------------------------------------------- 面
@sound('keshin.mada', ja='面はまだ目覚めない', en='The mask still sleeps', vol=.7, dist=12)
def _(k):
    s = .5
    return reverb(wood(s, 300, 5001, .05) * .8 + wood(s, 455, 5002, .03) * .35 + bp(noise(s, 5003, .4), 300, 1500) * hit(s, .01, .06) * .25, .5, .15)


@sound('keshin.kon', ja='面が内から叩く', en='The mask knocks from within', vol=.95, dist=16)
def _(k):
    s = 1.1
    one = wood(.5, 392, 5010, .10) + modes(.5, [196, 293, 588], [.16, .11, .06], [1, .7, .4], 5011) * .8 + smack(.5, 5012, 700, 3600, .008) * .5
    return reverb(mix(s, (one, .0, .75), (one, .21, 1.0)), 1.0, .26)


@sound('keshin.men_ochiru', ja='空から面が落ちてくる', en='A mask falls from the sky', vol=1, dist=64)
def _(k):
    # 1.0秒。ゆっくり回る木が、風を切る度に低く唸る
    s = 1.25
    x = T(s)
    turn = .5 + .5 * np.sin(2 * np.pi * (2.2 * x + 1.4 * x * x) - 1.2)
    air = tvf(noise(s, 5020, .4), 240, 700 + 2200 * turn * (x / s)) * (.25 + .75 * turn) * env(s, (0, .15), (.95, 1), (1.02, .1), (s, 0))
    hum = sine(glide(s, 520, 250, .9)) * turn * env(s, (0, .05), (.9, .4), (1.0, 0), (s, 0)) * .5
    bellish = bell(1174.7, s, 5021, .8) * .10
    return reverb(air * 1.5 + hum + bellish, 1.2, .25)


@sound('keshin.men_tsuku', ja='面が顔に着く', en='The mask meets the face', vol=1, dist=32)
def _(k):
    s = 1.8
    block = wood(s, 246, 5030, .16) * 1.2 + wood(s, 370, 5031, .10) * .8 + modes(s, [123, 185, 246, 392], [.4, .3, .2, .12], [1, .8, .6, .4], 5032, bend=.12) * .9
    return reverb(drive(block + smack(s, 5033, 400, 3800, .010) + thump(s, 150, 72, .05, .20, 2) * .8, 1.6), 1.7, .34, lo=120)


@sound('keshin.uchi', ja='面の内で、鼓動が響く', en='A heartbeat inside the mask', vol=1, dist=10)
def _(k):
    # 木の中の暗がり。心の音が二つ、三つ。息が木目に返る
    s = 1.5
    def beat(g):
        return (thump(.34, 118, 66, .03, .09, 2.4) + bp(noise(.34, 5040, .6), 150, 600) * hit(.34, .002, .05) * .9) * g
    beats = mix(s, (beat(.7), .02, 1), (beat(.5), .20, 1), (beat(.9), .52, 1), (beat(.65), .69, 1), (beat(1.1), .98, 1), (beat(.8), 1.13, 1))
    breath = bp(noise(s, 5042, .4), 350, 1300) * env(s, (0, 0), (.35, .5), (.6, .08), (1.1, .75), (1.32, 0), (s, 0)) * .7
    creak = mix(s, (modes(.4, [540, 812, 1190], [.05, .04, .03], [1, .6, .4], 5043) * wobble(.4, 42, 1, 5044), .30, .35), (modes(.4, [480, 730, 1090], [.05, .04, .03], [1, .6, .4], 5045) * wobble(.4, 50, 1, 5046), .86, .35))
    return reverb(beats * 1.3 + breath + creak, .5, .3, lo=140, hi=2400)


@sound('keshin.men_hiraku', ja='面の目が開く', en='The mask opens its eyes', vol=1, dist=48)
def _(k):
    s = 1.8
    crack = wood(s, 520, 5050, .05) + smack(s, 5051, 600, 5200, .016) * 1.2 + thump(s, 190, 84, .05, .22, 2.4)
    rush = whoosh(1.2, 5052, 260, 3200, .18, .8, .5, 1.2, 1.6)
    return reverb(crack + mix(s, (rush, .02, 1.0), (flame(1.2, 5053) * env(1.2, (0, 1), (.4, .5), (1.2, 0)), .03, .7), (bell(784, 1.6, 5054, 1.1), .02, .22)), 1.6, .26)


# ---------------------------------------------------------------- 衣
@sound('keshin.koromo', ja='四方から衣が集まる', en='Robes fly together', vol=1, dist=64)
def _(k):
    # 1.4秒。五枚の布が次々に来て、最後に帯がぴしりと締まる
    s = 2.1
    flaps = mix(s, *[(silk(.75, 5060 + 3 * i, 240 + 40 * i, 2600 + 300 * i, 20 + 2 * i) + whoosh(.75, 5080 + i, 260, 1800, .5, .6, .3) * .7, .02 + .20 * i, .85) for i in range(5)])
    pops = mix(s, *[(thump(.3, 160 - 8 * i, 80, .04, .07) * .7 + smack(.3, 5090 + i, 300, 2400, .018), .42 + .20 * i, .55) for i in range(5)])
    tie = mix(s, (smack(.4, 5099, 500, 4200, .022) * 1.3 + wood(.4, 420, 5098, .04) * .6 + thump(.4, 170, 88, .04, .09), 1.40, 1.0))
    return reverb(flaps + pops + tie, 1.2, .2)


@sound('keshin.ashibyoushi', ja='化身が大地を踏む', en='The dancer stamps the earth', vol=1, dist=96)
def _(k):
    s = 3.0
    hit_ = stage(s, 5100, 108) * 1.5 + mix(s, (odaiko(0), 0, .55), (wood(.5, 260, 5106, .10), .010, 1.0), (chudo(1), .012, .5))
    crumble = grains(s, env(s, (0, 60), (.3, 220), (1.4, 0), (s, 0)), 5102, 500, 3600, (.002, .02)) * .4
    roar = flame(s, 5103, 160, 1300, 50) * env(s, (0, .9), (.4, .6), (1.6, 0), (s, 0)) * .8
    return reverb(hit_ + crumble + roar, 2.2, .30, lo=120)


@sound('keshin.nanori', ja='化身が名乗りを上げる', en='The dancer declares its name', vol=1, dist=64)
def _(k):
    # 附け打ち: ばたばた、ばったり
    s = 2.0
    def tsuke(g, seed):
        return (wood(.3, 820, seed, .035) + wood(.3, 1240, seed + 1, .02) * .6 + smack(.3, seed + 2, 1100, 6000, .006)) * g
    pat = mix(s, (tsuke(.6, 5110), 0, 1), (tsuke(.65, 5113), .09, 1), (tsuke(.7, 5116), .17, 1), (tsuke(.75, 5119), .24, 1), (tsuke(1.1, 5122), .42, 1), (tsuke(1.25, 5125), .56, 1))
    return reverb(pat + mix(s, (chudo(0), .56, .35), (kane(0), .56, .22)), 1.4, .24)


@sound('keshin.mai_loop', ja='衣の中で炎が鳴る', en='Flame hums within the robes', vol=.55, dist=32, loop=True)
def _(k):
    s = 4.25
    x = bp(noise(s, 5130, .6), 150, 900) * wobble(s, 2.2, .5, 5131, .3) + silk(s, 5132, 300, 1700, 5) * .0 + bp(noise(s, 5133, .3), 500, 2200) * wobble(s, 3.4, .9, 5134) * .35
    return loop(x + grains(s, 14, 5135, 1500, 6000, (.0006, .005)) * .45, .25)


@sound('keshin.suso', ja='引き裾が地を払う', en='The trailing hem sweeps by', var=3, vol=1, dist=48)
def _(k):
    s = .95
    return reverb(silk(s, 5140 + 5 * k, 240, 2700, 24) * 1.2 + whoosh(s, 5142 + 5 * k, 240, 1900, .4, .9, .3) + mix(s, (thump(.3, 140, 76, .05, .07), .10, .5)), .8, .16)


@sound('keshin.sode', ja='大袖が印を結ぶ', en='Great sleeves form a sign', var=3, vol=.95, dist=40)
def _(k):
    s = 1.0
    return reverb(mix(s, (silk(.45, 5150 + 7 * k, 300, 2800, 26), 0, .9), (pachi(.4, 5160 + 40 * k, 720 + 30 * k), .06, .8), (bara(.45, 5170 + 90 * k), .30, .9), (whoosh(.5, 5155 + k, 300, 2400, .4), .28, .7)), .9, .2)


@sound('keshin.ochiru', ja='空になった衣が落ちる', en='The empty robes fall', vol=1, dist=48)
def _(k):
    s = 2.6
    fall = silk(1.3, 5200, 200, 2200, 13) * 1.1 + bp(noise(1.3, 5201, .6), 140, 700) * swell(1.3, .5, 1.5, 1.5) * .7
    land = mix(s, *[(bp(noise(.4, 5203 + i, .5), 160, 1500) * hit(.4, .006, .09), .85 + .14 * i, .8 - .12 * i) for i in range(4)])
    ember = grains(s, env(s, (0, 20), (.8, 70), (s, 0)), 5207, 1400, 6000, (.0006, .006)) * .4
    return reverb(mix(s, (fall, 0, 1)) + land + ember, 1.4, .22)


@sound('keshin.men_ware', ja='面が二つに割れる', en='The mask splits in two', vol=1, dist=48)
def _(k):
    s = 2.4
    crack = wood(s, 640, 5210, .03) + wood(s, 432, 5211, .07) * .9 + smack(s, 5212, 800, 6500, .010) * 1.2 + mix(s, (grains(.25, 420, 5213, 900, 5000, (.0008, .006)), .01, .8))
    return reverb(crack + mix(s, (bell(880, 2.2, 5214, 1.5), .03, .28), (bell(1318.5, 2.0, 5215, 1.2), .09, .16)), 1.8, .32)


@sound('keshin.iki', ja='荒い息をつく', en='Catching breath', vol=.6, dist=10)
def _(k):
    s = 4.6
    out = np.zeros(n(s))
    for i in range(6):
        a, L = .10 + .72 * i, .62
        for j, (at, lo, hi, g) in enumerate(((0, 500, 1900, .55), (.30, 320, 1200, .9))):
            b = bp(noise(L * .5, 5220 + 2 * i + j, .3), lo, hi) * swell(L * .5, .45, 1.5, 1.6) * g * (1 - i * .10)
            p = n(a + at)
            out[p:p + len(b)] += b[:len(out) - p]
    return out


# ---------------------------------------------------------------- 緋扇
@sound('keshin.hiougi.furi', ja='大扇が炎を薙ぐ', en='Great fan sweeps flame', var=3, vol=1, dist=64)
def _(k):
    # 0.30〜0.40秒で当たる
    s = 1.3
    swing = whoosh(.9, 5300 + 5 * k, 200, 1900, .40, 1.1, .35, 2.6, 1.7) * 1.3
    flap = silk(.8, 5302 + 5 * k, 320, 3000, 30) * .6
    fire = mix(s, (flame(.95, 5304 + 5 * k, 180, 1700, 90) * env(.95, (0, 0), (.06, 1), (.35, .7), (.95, 0)), .32, 1.1))
    return reverb(mix(s, (swing, 0, 1), (flap, .10, 1), (thump(.4, 150, 78, .05, .10), .34, .7)) + fire, 1.0, .18)


@sound('keshin.hiougi.tame', ja='扇を畳み、天へ掲げる', en='Fans snap shut and rise', vol=1, dist=48)
def _(k):
    s = .95
    return reverb(mix(s, (pachi(.4, 5320, 700), 0, 1.0), (pachi(.4, 5350, 640), .05, .8), (bp(noise(.6, 5380, .4), 220, 1500) * swell(.6, .85, 2, 3), .10, .8), (bara(.4, 5390), .40, .7)), .8, .2)


@sound('keshin.hiougi.otoshi', ja='二枚の大扇が地を割る', en='Twin fans split the ground', vol=1, dist=96)
def _(k):
    s = 2.8
    slam = stage(s, 5400, 86) + thump(s, 210, 62, .07, .30, 2.6) * 1.1 + mix(s, (wood(.4, 520, 5401, .05), 0, .8), (wood(.4, 505, 5402, .05), .014, .7), (odaiko(1), .004, .8))
    burst = flame(s, 5403, 170, 2000, 120) * env(s, (0, 0), (.02, 1.2), (.5, .7), (2.0, 0), (s, 0))
    rocks = grains(s, env(s, (0, 0), (.08, 160), (1.2, 20), (s, 0)), 5405, 400, 2800, (.002, .02)) * .4
    return reverb(slam + burst + rocks, 1.8, .24)


@sound('keshin.hiougi.uke', ja='扇の壁が受け止める', en='Wall of fans turns the blow', var=3, vol=1, dist=48)
def _(k):
    s = 1.1
    clack = wood(s, 430 + 26 * k, 5420 + k, .06) * 1.1 + smack(s, 5424 + k, 600, 4600, .012) + thump(s, 180, 92, .04, .10) * .8
    return reverb(clack + mix(s, (flame(.8, 5428 + 3 * k, 260, 2200, 140) * env(.8, (0, 1), (.2, .5), (.8, 0)), .01, .9), (modes(.6, [1180, 1770, 2660], [.12, .08, .05], [1, .6, .4], 5430 + k), 0, .22)), .9, .2)


@sound('keshin.hiougi.osame', ja='緋扇が舞い納める', en='Hiougi dances its last', vol=1, dist=96)
def _(k):
    # 0.30秒=扇を畳む 0.80秒=ひと回りして開く 1.0〜2.2秒=屏風が六枚立つ（太鼓が詰まっていく） 2.3秒に決まる
    s = 2.55
    parts_ = [(pachi(.4, 5500, 700), .12, .9), (pachi(.4, 5530, 640), .17, .7), (silk(.8, 5560, 260, 2600, 24), .35, 1.0), (whoosh(.8, 5562, 240, 2200, .5, .9, .3), .35, .8), (bara(.5, 5570), .72, 1.0), (bara(.5, 5670), .78, .8)]
    for i in range(6):
        at = 1.02 + .17 * i
        parts_ += [(paper(.32, 5700 + 5 * i, 260, 5200), at, .7), (wood(.25, 300 + 40 * i, 5704 + 5 * i, .05), at + .07, .8), (flame(.45, 5740 + 4 * i, 200, 1800, 70) * hit(.45, .02, .14), at + .05, .8), (chudo(i % 3), at + .07, .55 + .06 * i)]
    hush = env(s, (0, 1), (2.16, 1), (2.22, 0), (s, 0))
    return reverb(mix(s, *parts_), .9, .16)[:n(s)] * hush


@sound('keshin.hiougi.byoubu', ja='炎の屏風が閉じる', en='The folding screen of flame claps shut', vol=1, dist=128)
def _(k):
    s = 4.2
    clap = wood(s, 210, 5800, .14) * 1.2 + wood(s, 318, 5801, .08) + smack(s, 5802, 300, 4200, .024) * 1.3 + thump(s, 230, 58, .08, .42, 2.6) * 1.2 + mix(s, (odaiko(0), 0, 1.0), (odaiko(1), .03, .8))
    boom = flame(s, 5804, 140, 1900, 150) * env(s, (0, 0), (.03, 1.3), (.6, .9), (2.6, .1), (s, 0)) * 1.1
    ki = mix(s, (wood(.5, 980, 5806, .05) + wood(.5, 1470, 5807, .03) * .6, .62, .7))
    ash = grains(s, env(s, (0, 0), (.3, 130), (2.6, 30), (s, 0)), 5808, 1200, 6000, (.0006, .008)) * .4
    return reverb(clap + boom + ki + ash, 2.6, .30)


# ---------------------------------------------------------------- 千早
def gust(s, seed, lo=260, hi=2600, deep=5):
    """衣を抜ける風。低いうなりと、細い笛のような筋"""
    x = bp(noise(s, seed, .5), lo, hi) * wobble(s, deep, .7, seed + 1, .25)
    return x + peak(bp(noise(s, seed + 2, .1), 900, 3800), 1900, 9, 6) * wobble(s, 3.1, .9, seed + 3) * .22


def cut(s, seed, at=.30, hi=7600):
    """細い緒が空気を裂く。短く高い一筋"""
    return mix(s, (whoosh(.26, seed, 1400, hi, .5, .5, .8, 3.2, 2.6), at - .13, 1.0))


@sound('keshin.chihaya.suzu', ja='大きな鈴がひとつ鳴る', en='One great bell rings', vol=.9, dist=64)
def _(k):
    s = 3.2
    f = 784.0
    body = modes(s, f * np.array([1, 1.004, 2.01, 2.74, 3.76, 5.1]), [1.1, 1.2, .62, .42, .24, .12], [1, .7, .45, .32, .22, .12], 5900)
    clap = modes(.3, [2600, 3900, 5400], [.05, .035, .02], [.5, .35, .25], 5902) + smack(.3, 5903, 1800, 8000, .004) * .5
    rattle = mix(s, *[(modes(.4, [f * 1.99, f * 3.7], [.10, .06], [.35, .2], 5904 + i), .06 + .055 * i, .5 - .11 * i) for i in range(4)])
    return reverb(body * .55 + mix(s, (clap, 0, 1)) + rattle, 2.0, .32, lo=300)


@sound('keshin.chihaya.furi', ja='五色の緒が空を裂く', en='Ribbons slice the air', var=3, vol=1, dist=64)
def _(k):
    s = 1.2
    parts_ = [(silk(.7, 5910 + 7 * k, 420, 4200, 34) * .7, .05, 1), (gust(.9, 5912 + 7 * k), .12, .7)]
    return reverb(mix(s, *parts_) + sum(cut(s, 5914 + 11 * k + i, .27 + .045 * i, 6200 + 700 * i) * (.8 - .08 * i) for i in range(5)), 1.0, .2)


@sound('keshin.chihaya.tame', ja='緒が天へ張り詰める', en='Ribbons draw taut to the sky', vol=1, dist=48)
def _(k):
    s = .95
    t = T(s)
    hum = np.sin(2 * np.pi * np.cumsum(196 + 260 * (t / s) ** 2) / SR) * swell(s, .85, 2.2, 3) * .35
    return reverb(gust(s, 5930, 300, 3400, 9) * swell(s, .8, 1.8, 2.4) + hum + silk(s, 5934, 400, 3600, 30) * .5, .8, .2)


@sound('keshin.chihaya.otoshi', ja='十の緒が地を裂く', en='Ten ribbons rend the ground', vol=1, dist=96)
def _(k):
    s = 2.8
    lash = sum(mix(s, (whoosh(.22, 5940 + i, 900, 7000, .3, .5, .7, 3, 3) + smack(.22, 5960 + i, 900, 6500, .008), .012 * i, .6)) for i in range(10))
    burst = gust(s, 5980, 160, 2200, 7) * env(s, (0, 0), (.04, 1.5), (.6, .8), (2.2, 0), (s, 0)) * 1.3
    return reverb(lash + burst + thump(s, 170, 60, .07, .24) * .8 + grains(s, env(s, (0, 0), (.06, 140), (1.0, 20), (s, 0)), 5985, 600, 4200, (.001, .012)) * .35, 1.8, .26)


@sound('keshin.chihaya.uke', ja='緒の幕が弾き返す', en='A curtain of ribbons turns the blow', var=3, vol=1, dist=48)
def _(k):
    s = 1.1
    snap = smack(s, 5990 + k, 700, 5600, .010) + thump(s, 240, 130, .03, .07) * .6
    return reverb(snap + mix(s, (gust(.8, 5994 + 3 * k, 500, 4200, 14) * swell(.8, .15, 1, 2), 0, 1.0), (modes(.8, [1568, 2349, 3136], [.22, .14, .08], [.5, .3, .2], 5999 + k), .01, .45)), 1.0, .24)


@sound('keshin.chihaya.osame', ja='千早が鈴を天へ放つ', en='Chihaya casts her bells aloft', vol=1, dist=96)
def _(k):
    s = 2.55
    x = gust(s, 6000, 240, 2600, 6) * env(s, (0, .2), (.45, 1), (1.6, .8), (1.95, .15), (s, 0)) + mix(s, (whoosh(.8, 6004, 260, 3000, .5, .8, .4), .15, .9), (silk(1.0, 6005, 300, 3000, 22), .3, .7))
    t = T(s)
    taut = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + .06 * np.clip((t - 1.85) / .4, 0, 1))) / SR) for f in (392.0, 588.5, 881.0)) * env(s, (0, 0), (1.8, 0), (2.16, .30), (2.22, 0), (s, 0)) * .3
    return reverb(x, .9, .16)[:n(s)] + taut


@sound('keshin.chihaya.odachi', ja='鈴の緒が一息に断たれる', en='Every ribbon is cut at once', vol=1, dist=128)
def _(k):
    s = 4.6
    snap = sum(mix(s, (pluck(196 * r, 1.6, .992, .9, .1, 6020 + i, .1) * .5 + smack(1.6, 6030 + i, 900, 7500, .008), .006 * i, .55)) for i, r in enumerate((1, 1.5, 2, 2.25, 3, 4)))
    fall = mix(s, *[(modes(1.6, 1046.5 * r * np.array([1, 2.01, 3.76]), [.5, .25, .1], [.6, .3, .15], 6040 + i), .35 + .14 * i, .42) for i, r in enumerate((1.5, 1.125, 1, .75, .841, .667, .5, .561, .42))])
    wind = gust(s, 6060, 130, 2400, 5) * env(s, (0, 0), (.05, 1.7), (.9, 1.0), (3.2, .1), (s, 0)) * 1.2
    return reverb(snap + fall + wind + thump(s, 200, 52, .09, .40, 2.6) * .9, 2.6, .34)


# ---------------------------------------------------------------- 澪
def wave(s, seed, lo=120, hi=2400, slosh=6):
    """寄せる水。重い胴と、砕ける泡"""
    return bp(noise(s, seed, .8), lo, hi) * wobble(s, slosh, .55, seed + 1, .35) + hp(noise(s, seed + 2, .1), 2600) * wobble(s, 24, .9, seed + 3) * .20


def drops(s, rate, seed, lo=520, hi=1900):
    r = rng(seed)
    out, t = [], 0.02
    while t < s - .12:
        f = np.exp(r.uniform(np.log(lo), np.log(hi)))
        out.append((drop(.10, f, f * r.uniform(1.4, 2.1), 0, r.uniform(.012, .03), int(r.integers(1e6))), t, r.uniform(.25, .9)))
        t += r.exponential(1 / rate)
    return mix(s, *out)


def kasa(s, seed, up=True):
    """番傘を開く。骨が鳴り、油紙がばっと張る"""
    run = mix(s, *[(wood(.05, 500 + 22 * i, seed + i, .008), .010 * i, .24) for i in range(9)])
    return run + mix(s, (paper(min(.4, s - .1), seed + 30, 200, 4200) + thump(min(.4, s - .1), 190, 110, .03, .07) * .8, .085, 1.0))


@sound('keshin.mio.furi', ja='潮が寄せて砕ける', en='A tide rolls and breaks', var=3, vol=1, dist=64)
def _(k):
    s = 1.6
    return reverb(mix(s, (whoosh(.8, 6100 + 5 * k, 180, 1700, .45, 1.1, .3, 2.4, 1.6), 0, .9), (wave(1.3, 6102 + 5 * k) * env(1.3, (0, 0), (.12, 1.2), (.5, .7), (1.3, 0)), .22, 1.3)) + mix(s, (drops(.9, 34, 6110 + k), .55, .30)), 1.1, .2)


@sound('keshin.mio.tame', ja='傘が水を受ける', en='The umbrella gathers water', vol=1, dist=48)
def _(k):
    s = .95
    return reverb(mix(s, (kasa(.6, 6120), .0, .8)) + wave(s, 6124, 160, 1800, 9) * swell(s, .85, 2, 3) * .9 + drops(s, 40, 6126, 700, 2600) * .25, .8, .22)


@sound('keshin.mio.otoshi', ja='溜めた水が一息に落ちる', en='The gathered water falls at once', vol=1, dist=96)
def _(k):
    s = 3.0
    slam = thump(s, 160, 48, .09, .32, 2.4) * 1.2 + smack(s, 6130, 220, 3000, .035) * 1.3
    return reverb(slam + wave(s, 6132, 90, 2600, 7) * env(s, (0, 0), (.03, 1.6), (.7, .8), (2.4, 0), (s, 0)) * 1.4 + mix(s, (drops(1.9, 46, 6136), .5, .40)), 1.9, .26)


@sound('keshin.mio.uke', ja='回る傘が弾く', en='The spinning umbrella deflects', var=3, vol=1, dist=48)
def _(k):
    s = 1.1
    drum = thump(s, 260, 150, .03, .09) + smack(s, 6140 + k, 400, 3400, .012) + wood(s, 340 + 20 * k, 6144 + k, .04) * .5
    return reverb(drum + mix(s, (wave(.7, 6148 + 4 * k, 500, 4200, 18) * hit(.7, .01, .18), .01, .9)) + drops(s, 30, 6160 + k, 900, 2800) * .25, .9, .2)


@sound('keshin.mio.osame', ja='雨が地から天へ昇る', en='Rain rises from earth to sky', vol=1, dist=96)
def _(k):
    s = 2.55
    rain = hp(noise(s, 6170, .15), 1300) * env(s, (0, 0), (.6, .05), (1.9, .55), (2.18, .6), (2.24, 0), (s, 0)) * wobble(s, 30, .4, 6171, .5)
    low = wave(s, 6172, 100, 900, 4) * env(s, (0, .1), (1.0, .4), (2.1, 1.1), (2.22, 0), (s, 0))
    ticks = drops(s, np.float64(30), 6175, 600, 3000) * env(s, (0, 0), (.7, .3), (2.1, .5), (2.24, 0), (s, 0))
    return reverb(mix(s, (kasa(.6, 6176), .68, 1.0), (whoosh(.8, 6177, 220, 2000, .5), .30, .8)), .9, .2)[:n(s)] + rain + low + ticks


@sound('keshin.mio.sakasa', ja='空の湖がひっくり返る', en='A lake in the sky turns over', vol=1, dist=128)
def _(k):
    s = 5.0
    fall = wave(s, 6180, 60, 2200, 6) * env(s, (0, 0), (.04, 2.0), (1.1, 1.3), (3.2, .15), (s, 0)) * 1.5
    slam = thump(s, 150, 40, .10, .50, 2.6) * 1.4 + thump(s, 90, 34, .12, .70) + smack(s, 6184, 200, 2600, .05) * 1.4
    glass = mix(s, *[(modes(2.0, f * np.array([1, 2.7]), [.9, .3], [.3, .12], 6186 + i), 1.6 + .22 * i, .35) for i, f in enumerate((587.3, 698.5, 880.0, 1174.7, 1396.9))])
    return reverb(slam + fall + glass + mix(s, (drops(3.0, 26, 6192), 1.5, .45)), 2.8, .32)


# ---------------------------------------------------------------- 遠鳴
def crack(s, seed, g=1.0):
    """落雷。裂ける一瞬と、折れて散る音、腹の底の揺り返し"""
    tear = hp(noise(s, seed, .0), 900) * env(s, (0, 1.6), (.012, 1), (.09, .30), (.35, 0), (s, 0))
    snaps = grains(s, env(s, (0, 900), (.12, 260), (.5, 0), (s, 0)), seed + 1, 900, 7000, (.0004, .005)) * .7
    roll = bp(noise(s, seed + 2, 1.0), 40, 420) * wobble(s, 7, .9, seed + 3, .1) * env(s, (0, 0), (.06, 1.8), (.7, .9), (s, 0)) * 1.6
    return drive(tear + snaps, 1.6) * g + roll * g


@sound('keshin.toonari.kawa', ja='浮かぶ太鼓が鳴る', en='A floating drum sounds', vol=1, dist=64)
def _(k):
    s = 1.6
    return reverb(mix(s, (chudo(1), 0, 1.0), (rim(1), .002, .25)), 1.2, .22)


@sound('keshin.toonari.oodaiko', ja='大太鼓が雲の下で轟く', en='A great drum booms beneath the clouds', vol=1, dist=128)
def _(k):
    s = 2.6
    return reverb(mix(s, (odaiko(0), 0, 1.0), (crack(1.8, 6200, .35), .012, 1)), 2.0, .30, lo=60)


@sound('keshin.toonari.tooi', ja='遠くで雷が鳴る', en='Distant thunder', var=3, vol=.8, dist=48)
def _(k):
    s = 3.6
    return bp(noise(s, 6210 + 3 * k, 1.1), 34, 260) * wobble(s, 5, .9, 6211 + 3 * k, .05) * swell(s, .35, 1.6, 1.4) * 1.6


@sound('keshin.toonari.furi', ja='打つ順に雷が落ちる', en='Lightning falls to the beat', var=3, vol=1, dist=96)
def _(k):
    s = 1.9
    return reverb(mix(s, (whoosh(.5, 6220 + 4 * k, 300, 3000, .55, .8, .4), 0, .7), (crack(1.5, 6222 + 4 * k, .8), .27, 1.0), (crack(1.2, 6240 + 4 * k, .5), .36, .7), (crack(1.0, 6260 + 4 * k, .4), .43, .5)), 1.3, .2)


@sound('keshin.toonari.tame', ja='二本の桴が天で止まる', en='Two sticks hang in the sky', vol=1, dist=48)
def _(k):
    s = .95
    t = T(s)
    zap = saw(110 + 170 * (t / s) ** 3, s, 6280) * swell(s, .9, 2.4, 4) * .22
    return reverb(bp(zap, 200, 3800) + grains(s, 60 + 400 * (t / s) ** 2, 6281, 1800, 8000, (.0003, .003)) * .5 + mix(s, (wood(.3, 900, 6282, .03), .05, .8)), .7, .2)


@sound('keshin.toonari.otoshi', ja='太い雷が一本落ちる', en='One great bolt comes down', vol=1, dist=128)
def _(k):
    s = 3.4
    return reverb(crack(s, 6290, 1.4) + mix(s, (odaiko(1), 0, 1.0), (chudo(0), .008, .6)) + thump(s, 180, 46, .08, .40, 2.6), 2.2, .30, lo=60)


@sound('keshin.toonari.uke', ja='太鼓の列が受けて鳴る', en='The row of drums takes the blow', var=3, vol=1, dist=48)
def _(k):
    s = 1.2
    return reverb(mix(s, (chudo(k % 3), 0, .9), (rim(k % 2), .004, .7)) + grains(s, env(s, (0, 500), (.15, 60), (.5, 0), (s, 0)), 6300 + k, 1500, 7500, (.0004, .004)) * .5, 1.0, .22)


@sound('keshin.toonari.osame', ja='八つの大太鼓が雲に並ぶ', en='Eight great drums line the clouds', vol=1, dist=96)
def _(k):
    s = 2.55
    swirl = bp(noise(s, 6310, .9), 50, 700) * wobble(s, 4, .7, 6311, .2) * env(s, (0, 0), (.5, .8), (1.9, 1.0), (2.05, .1), (2.2, 0), (s, 0))
    rise = grains(s, env(s, (0, 0), (1.9, 90), (2.2, 700), (2.26, 0), (s, 0)), 6312, 1500, 8000, (.0003, .003)) * .5
    return swirl + rise + mix(s, *[(rim(i % 2), .27 + .045 * i, .30 + .03 * i) for i in range(8)])


@sound('keshin.toonari.yatsu', ja='八つの太鼓が一度に鳴る', en='Eight drums sound as one', vol=1, dist=160)
def _(k):
    s = 5.2
    drums = mix(s, *[(pitch(odaiko(i % 2), .82 + .05 * i), .003 * i, .55) for i in range(8)])
    echo = mix(s, *[(crack(2.2, 6330 + 9 * i, .30), .7 + .55 * i, .8 - .18 * i) for i in range(4)])
    return reverb(drums + crack(s, 6320, 1.7) + echo + thump(s, 150, 38, .10, .60, 2.8) * 1.3, 3.0, .34, lo=50)


# ---------------------------------------------------------------- 磐戸
def ishi(s, seed, f=88, tau=.16):
    """大きな石がぶつかる。鈍い胴と、欠けて落ちる粒"""
    body = modes(s, f * np.array([1, 1.63, 2.37, 3.52, 5.1, 7.3]), [tau * 1.6, tau, tau * .8, tau * .5, tau * .3, tau * .2], [1, .8, .7, .5, .4, .3], seed, bend=.12, bend_tau=.03)
    return drive(body + smack(s, seed + 1, 180, 2400, .026) * 1.4, 2.0)


def hiku(s, seed, lo=60, hi=900, rate=26):
    """石の戸を引く。ごろごろと擦れて、時々かじる"""
    x = bp(noise(s, seed, .8), lo, hi) * wobble(s, rate, .9, seed + 1, .15)
    return x + grains(s, 90, seed + 2, 300, 2400, (.002, .016)) * .5


@sound('keshin.iwato.furi', ja='石の扉が地を押す', en='A stone door shoves the earth', var=3, vol=1, dist=64)
def _(k):
    s = 1.8
    push = hiku(.6, 6400 + 5 * k, 70, 1000, 22) * swell(.6, .7, 1.6, 2)
    rocks = grains(s, env(s, (0, 0), (.32, 0), (.40, 300), (1.2, 20), (s, 0)), 6402 + 5 * k, 260, 2200, (.003, .025)) * .8
    return reverb(mix(s, (push, 0, 1.1), (ishi(1.2, 6404 + 5 * k, 76 + 5 * k), .30, 1.0), (whoosh(.7, 6406 + k, 120, 900, .5, 1.2, .1), 0, .8)) + rocks, 1.2, .2)


@sound('keshin.iwato.tame', ja='門が大きく開く', en='The gate swings wide', vol=1, dist=48)
def _(k):
    s = .95
    return reverb(hiku(s, 6420, 60, 800, 18) * swell(s, .6, 1.4, 2) * 1.2 + mix(s, (metal(.8, 210, 6422, .3, .5), .06, .25)), .9, .22)


@sound('keshin.iwato.otoshi', ja='二枚の石門が打ち合う', en='Two halves of the gate clap', vol=1, dist=112)
def _(k):
    s = 3.2
    clap = ishi(s, 6430, 70, .24) * 1.2 + mix(s, (ishi(2.0, 6432, 104, .18), .012, .8), (metal(1.4, 260, 6434, .6, .6), .01, .22), (odaiko(1), 0, .7))
    rocks = grains(s, env(s, (0, 0), (.08, 340), (1.5, 30), (s, 0)), 6436, 220, 2200, (.003, .03)) * .7
    return reverb(clap + rocks + thump(s, 140, 40, .09, .45, 2.6), 2.2, .28, lo=60)


@sound('keshin.iwato.uke', ja='閉じた門が受け止める', en='The shut gate takes the blow', var=3, vol=1, dist=48)
def _(k):
    s = 1.3
    return reverb(ishi(s, 6440 + 3 * k, 120 + 10 * k, .10) + mix(s, (metal(.9, 320 + 30 * k, 6450 + k, .25, .7), .004, .25)) + grains(s, env(s, (0, 160), (.5, 0), (s, 0)), 6455 + k, 400, 2800, (.002, .014)) * .5, 1.0, .2)


@sound('keshin.iwato.osame', ja='大地が二枚の戸となって起きる', en='The earth rises as two doors', vol=1, dist=112)
def _(k):
    s = 2.55
    pull = hiku(s, 6460, 46, 760, 14) * env(s, (0, .2), (.4, 1.2), (1.25, 1.3), (1.4, .25), (1.95, .3), (2.2, 1.3), (2.27, 0), (s, 0)) * 1.4
    knock = mix(s, (ishi(1.0, 6464, 66), .40, .7), (ishi(1.0, 6466, 72), .60, .7), (ishi(1.0, 6468, 78), .80, .75), (ishi(1.0, 6470, 84), 1.0, .8))
    t = T(s)
    light = sum(np.sin(2 * np.pi * f * t) for f in (293.7, 440.0, 587.3)) * env(s, (0, 0), (1.0, .0), (1.7, .20), (2.2, .10), (2.26, 0), (s, 0)) * .22
    return reverb(pull + knock, 1.0, .16)[:n(s)] + light


@sound('keshin.iwato.tojime', ja='地の戸が閉じる', en='The doors of the earth slam shut', vol=1, dist=160)
def _(k):
    s = 4.6
    slam = ishi(s, 6480, 52, .40) * 1.5 + mix(s, (ishi(2.6, 6482, 78, .26), .010, 1.0), (ishi(2.6, 6484, 118, .16), .022, .7), (odaiko(0), 0, 1.0), (metal(2.4, 170, 6486, 1.1, .5), .01, .25))
    return reverb(slam + thump(s, 130, 34, .11, .70, 2.8) * 1.3 + grains(s, env(s, (0, 0), (.08, 420), (2.0, 40), (s, 0)), 6488, 160, 2000, (.004, .04)) * .8, 2.8, .32, lo=50)


@sound('keshin.iwato.fumi', ja='磐戸が戸の上を踏む', en='Iwato stamps upon the doors', vol=1, dist=160)
def _(k):
    s = 4.4
    burst = grains(s, env(s, (0, 0), (.05, 600), (1.6, 60), (s, 0)), 6500, 180, 2600, (.003, .035)) * 1.0
    laugh = mix(s, *[(wood(.3, 300 - 14 * i, 6510 + i, .06) + chudo(2)[:n(.3)] * .5, .9 + .16 * i, .5 - .05 * i) for i in range(6)])
    return reverb(stage(s, 6502, 70) * 1.5 + ishi(s, 6504, 60, .30) + burst + laugh + thump(s, 150, 38, .10, .6, 2.6), 2.6, .30, lo=50)


# ---------------------------------------------------------------- 衣の中で鳴り続ける物
@sound('keshin.chihaya.mai_loop', ja='衣の中で風が巡る', en='Wind circles within the robes', vol=.5, dist=32, loop=True)
def _(k):
    s = 4.25
    return loop(gust(s, 6600, 260, 1700, 2.4) * .8 + silk(s, 6604, 500, 3000, 9) * .25, .25)


@sound('keshin.mio.mai_loop', ja='衣の裾で潮が満ち引く', en='A tide laps beneath the hem', vol=.5, dist=32, loop=True)
def _(k):
    s = 4.25
    return loop(wave(s, 6610, 140, 1300, 1.6) * .8 + drops(s, 9, 6614, 700, 2400) * .22, .25)


@sound('keshin.toonari.mai_loop', ja='衣の中で雷雲がうごめく', en='A thundercloud stirs within the robes', vol=.5, dist=32, loop=True)
def _(k):
    s = 4.25
    return loop(bp(noise(s, 6620, 1.0), 46, 420) * wobble(s, 2.6, .8, 6621, .3) + grains(s, 22 * wobble(s, 1.4, 1, 6622), 6623, 1800, 8000, (.0003, .003)) * .30, .25)


@sound('keshin.iwato.mai_loop', ja='衣の中で砂と石が巡る', en='Sand and stone turn within the robes', vol=.5, dist=32, loop=True)
def _(k):
    s = 4.25
    return loop(hiku(s, 6630, 60, 700, 3) * .8 + hp(noise(s, 6633, .2), 2400) * wobble(s, 2, .8, 6634, .2) * .10, .25)


# ---------------------------------------------------------------- 北辰（鳴り物=星の音。七つの高さは名無と同じ）
STARS = [587.3, 622.3, 784.0, 880.0, 932.3, 1174.7, 1244.5]


def star(s, f, seed, tau=.9):
    """薄い硝子の縁。わずかにずれた二つの高さが、ゆっくりうなる"""
    return modes(s, f * np.array([1, 1.0032, 2.76, 5.40, 8.93]), tau * np.array([1, .95, .42, .20, .10]), [1, .8, .30, .12, .05], seed)


def night(x, sec=2.6, wet=.30):
    return reverb(x, sec, wet, lo=120, hi=5600, pre=.036)


@sound('keshin.hokushin.mai_loop', ja='衣の中で、星が鳴っている', en='Stars hum within the robe', vol=.5, dist=32, loop=True)
def _(k):
    s = 8.0
    t = T(s)
    x = bp(noise(s, 5900, .7), 60, 360) * (.6 + .4 * np.sin(2 * np.pi * t / s * 2)) * .8
    for i, f in enumerate(STARS):
        x = x + sine(np.full(n(s), f / 2)) * (.5 + .5 * np.sin(2 * np.pi * (t / s * (1 + i % 3) + i / 7))) ** 3 * .035
    return loop(x + grains(s, 5, 5901, 1800, 5200, (.01, .05), (.1, .5)) * .10)


@sound('keshin.hokushin.furi', ja='柄杓が夜を掬う', en='The ladle scoops the night', var=3, vol=1, dist=64)
def _(k):
    s = 1.8
    e = env(s, (0, 0), (.26, 1), (.42, .8), (.9, .14), (s, 0))
    run = mix(s, *[(star(1.1, STARS[(i + k) % 7], 5910 + 9 * k + i, .30), .16 + .035 * i, .15 + .02 * i) for i in range(7)])
    return night(tvf(noise(s, 5911 + 9 * k, .4), 120, 500 + 3600 * e) * e * 1.4 + silk(s, 5914 + 9 * k, 200, 2000) * .6 + wave(s, 5916 + 9 * k, 160, 2600) * env(s, (0, 0), (.3, 1), (1.1, .1), (s, 0)) * .6 + run, 1.8, .24)[:n(s)]


@sound('keshin.hokushin.tame', ja='天の星まで掬い上げる', en='The ladle climbs to the stars', vol=1, dist=48)
def _(k):
    s = 1.4
    rise = tvf(noise(s, 5940, .3), 200, 700 + 5200 * np.clip(T(s) / .5, 0, 1) ** 2) * env(s, (0, 0), (.48, 1), (.55, .1), (s, 0)) * .8
    return night(rise + mix(s, *[(star(.9, STARS[i], 5941 + i, .30), .06 * i, .20 + .03 * i) for i in range(7)]), 1.8, .28)[:n(s)]


@sound('keshin.hokushin.otoshi', ja='汲んだ夜が、ひとかたまりで落ちる', en='The gathered night falls at once', vol=1, dist=96)
def _(k):
    s = 3.0
    x = drive(thump(s, 130, 30, .07, .32, 2.6) * 1.6 + smack(s, 5960, 260, 3600, .024) * .9, 1.7)
    e = env(s, (0, 0), (.02, 1), (.5, .5), (1.5, .08), (s, 0))
    return night(x + tvf(noise(s, 5961, .4), 160, 700 + 4600 * e) * e * 1.0 + drops(s, 70, 5962) * e * .5 + mix(s, *[(star(2.2, STARS[(2 * i) % 7], 5963 + i, 1.0), .03 + .045 * i, .20) for i in range(7)]), 2.2, .24)[:n(s)]


@sound('keshin.hokushin.uke', ja='水鏡が、受けて返す', en='The water mirror takes the blow', var=3, vol=1, dist=48)
def _(k):
    s = 1.8
    return night(smack(s, 5970 + 5 * k, 500, 4200, .012) * .7 + thump(s, 220, 90, .03, .08) * .7 + mix(s, (star(1.6, STARS[k * 2], 5971 + 5 * k, .8), .0, .55), (star(1.4, STARS[k * 2 + 1] * .5, 5972 + 5 * k, .6), .06, .35), *[(drop(.3, 420 + 90 * i, 860 + 160 * i, 0, .022), .05 + .07 * i, .4 * .8 ** i) for i in range(4)]), 2.0, .28)[:n(s)]


@sound('keshin.hokushin.osame', ja='北辰が、裾の水へ柄杓を下ろす', en='Hokushin dips the ladle into its own hem', vol=1, dist=96)
def _(k):
    # 0.3秒で水へ浸し、0.9秒で天へ。1.3秒から天の川を渡る
    s = 4.0
    t = T(s)
    dip = mix(s, (wave(1.2, 5980, 140, 2200) * env(1.2, (0, 0), (.1, 1), (1.2, 0)), .20, .8), (drops(1.4, 60, 5981) * env(1.4, (0, 1), (1.4, 0)), .5, .5))
    river = tvf(noise(s, 5982, .3), 700, 2200 + 5200 * swell(s, .52, 2, 2)) * env(s, (0, 0), (.9, .1), (1.8, 1), (2.2, .7), (2.28, .0), (s, 0)) * .55
    rise = sum(sine(glide(s, f * .5, f, .8)) for f in (293.7, 440.0, 587.3)) * env(s, (0, 0), (.8, .3), (2.1, .9), (2.28, 0), (s, 0)) * .14
    return night(dip + river + rise + silk(s, 5983, 160, 1500, 6) * env(s, (0, 0), (.6, 1), (1.4, .2), (s, 0)) * .8, 2.4, .26)[:n(s)]


@sound('keshin.hokushin.tomoru', ja='空に、星がひとつ灯る', en='A star is lit overhead', vol=.9, dist=96)
def _(k):
    # 高さは呼ぶ側で変える
    s = 2.0
    return night(star(s, STARS[3], 5990, 1.0) * .8 + bp(noise(s, 5991), 5000, 12000) * hit(s, .0005, .02) * .15, 2.8, .34)[:n(s)]


@sound('keshin.hokushin.hoshi', ja='星の滝が、的を打つ', en='A fall of stars strikes', vol=1, dist=128)
def _(k):
    s = 2.6
    e = env(s, (0, 0), (.015, 1), (.4, .6), (1.0, .1), (s, 0))
    return night(drive(thump(s, 160, 38, .05, .22, 2.6) * 1.4 + smack(s, 6000, 400, 5200, .018), 1.6) + tvf(noise(s, 6001, .3), 300, 900 + 6200 * e) * e * .9 + mix(s, *[(star(1.8, STARS[i], 6002 + i, .7), .02 * i, .20) for i in range(7)]), 2.4, .26)[:n(s)]


@sound('keshin.hokushin.taki', ja='空の湖が、星ごと落ちる', en='The whole sky-lake comes down, stars and all', vol=1, dist=160)
def _(k):
    s = 5.4
    e = env(s, (0, 0), (.03, 1), (.9, .75), (2.2, .16), (s, 0))
    x = drive(thump(s, 120, 26, .09, .55, 2.8) * 1.9 + smack(s, 6020, 200, 4200, .032) * 1.0, 1.9)
    roar = tvf(noise(s, 6021, .6), 70, 500 + 4800 * e) * e * wobble(s, 7, .3, 6022) * 1.4
    kira = mix(s, *[(star(3.6, STARS[i], 6023 + i, 1.6), .06 + .07 * i, .26) for i in range(7)], *[(star(2.6, STARS[6 - i] * 2, 6033 + i, .8), 1.0 + .16 * i, .10) for i in range(7)])
    return fade(night(x + roar + kira + drops(s, 90, 6040) * env(s, (0, 0), (.5, 1), (2.4, .3), (s, 0)) * .6, 3.0, .28)[:n(s)], .0004, 1.0)
