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
