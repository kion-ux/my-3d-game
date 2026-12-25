"""創造専用の秘具。大絵巻の儀は、紙・太鼓・筆・判子の四つの音で組む"""
from band import chudo, kane, odaiko, suzu
from dsp import *
from nksound import sound
from parts import *

NOTE = dict(D4=293.7, F4=349.2, G4=392.0, A4=440.0, C5=523.3, D5=587.3, F5=698.5, G5=784.0, A5=880.0, C6=1046.5, D6=1174.7)


def cloth(s, seed, lo=300, hi=2600):
    return bp(noise(s, seed, .3), lo, hi) * swell(s, .4, 1.4, 1.8) * wobble(s, 22, .5, seed + 1)


def silk(s, *notes, tau=.9, seed=0, gap=.05, amp=.3):
    """箏の細かな掻き上げ"""
    return mix(s, *[(koto(NOTE[n], min(s - i * gap, tau * 1.6), seed + i, .55), i * gap, amp) for i, n in enumerate(notes)])


# ---------------------------------------------------------------- 万術の大絵巻
@sound('souzou.emaki_kamae', ja='大絵巻を押し頂く', en='Great scroll raised', vol=.9, dist=24)
def _(k):
    s = 1.1
    clack = mix(s, (wood(.25, 190, 9001, .05), .02, .9), (wood(.2, 262, 9002, .04), .10, .6), (metal(.6, 1240, 9003, .18, .8, 6), .05, .16))
    low = bp(noise(s, 9005, .6), 120, 700) * swell(s, .75, 1.8, 3) * .8
    return reverb(clack + mix(s, (cloth(.7, 9004, 260, 1900), .05, .9)) + low + silk(s, 'D4', 'A4', 'D5', seed=9006, gap=.13, amp=.22), 1.0, .2)


@sound('souzou.emaki_hiraku', ja='大絵巻が宙に解ける', en='Great scroll unrolls in the air', vol=1, dist=48)
def _(k):
    # 0秒=手を離れる → 三本の紙が次々に走り出す → 0.7秒でぴんと張る
    s = 2.0
    leap = whoosh(.6, 9010, 220, 1500, .35, .8, .3)
    run = mix(s, *[(paper(.75, 9012 + i, 330 + 60 * i, 5600) * env(.75, (0, .1), (.2, 1), (.6, .8), (.75, 0)), .12 + .11 * i, .9) for i in range(3)])
    rolls = mix(s, *[(wood(.1, 300 + 45 * (i % 4), 9020 + i, .02), .14 + (i / 17) ** .85 * .62, .30) for i in range(18)])
    snap = mix(s, *[(smack(.25, 9040 + i, 500, 2800, .02) + thump(.25, 190, 90, .03, .06) * .6, .62 + .06 * i, .7) for i in range(3)])
    wind = bp(noise(s, 9045, .5), 160, 900) * env(s, (0, 0), (.3, .9), (.8, .5), (s, 0)) * .8
    return reverb(mix(s, (leap, 0, 1.0)) + run + rolls + snap + wind, 1.1, .18)


@sound('souzou.emaki_tsuzumi', ja='太鼓が系統を呼ぶ', en='Drum calls a school', var=3, vol=1, dist=48)
def _(k):
    # 皮の芯(150〜400Hz)で鳴る。低音の弱いスピーカーでも打点が立つよう、縁の木と皮の叩きを重ねる
    s = .9
    skin = modes(s, (196 + 8 * k) * np.array([1, 1.59, 2.14, 2.65, 3.16, 4.1]), [.22, .16, .12, .09, .06, .04], [1, .85, .7, .5, .35, .2], 9050 + k, bend=.4, bend_tau=.04)
    body = skin * 1.2 + thump(s, 150, 104, .04, .14, 2.0) * .45 + smack(s, 9050 + k, 320, 2600, .022) * .95 + wood(s, 410 + 14 * k, 9053 + k, .035) * .5
    body = drive(body, 1.6)
    return reverb(body, .8, .16)


@sound('souzou.emaki_ji', ja='術の名が胸へ飛び込む', en='Technique names rush in', var=3, vol=.8, dist=32)
def _(k):
    s = .62
    b = whoosh(s, 9060 + k * 5, 500, 3400, .55, .5, .45, 2.6, 4)
    dry = grains(s, env(s, (0, 60), (.35, 300), (s, 0)), 9064 + k, 1200, 6000, (.001, .006)) * .5
    return b + dry + mix(s, (koto([587.3, 698.5, 880][k], .4, 9068 + k), .3, .35))


@sound('souzou.emaki_atsumaru', ja='万術が一つに集まる', en='All arts gather', vol=1, dist=40)
def _(k):
    # 0.3秒で判が押される。その直前に音が吸い込まれて止む
    s = .34
    up = tvf(noise(s, 9070, .3), 300, env(s, (0, 900), (.28, 8000), (s, 8000))) * env(s, (0, .1), (.27, 1), (.30, 0), (s, 0))
    return up * 1.6 + glide(s, 320, 940, .25) * env(s, (0, 0), (.27, .22), (.30, 0), (s, 0))


@sound('souzou.emaki_kaiden', ja='皆伝の印が押される', en='Seal of full mastery is stamped', vol=1, dist=64)
def _(k):
    s = 3.6
    hit = thump(s, 210, 96, .05, .30, 2.6) * 1.0 + thump(s, 96, 58, .07, .5, 2.0) * .7 + smack(s, 9080, 260, 1900, .03) + wood(s, 180, 9081, .08) * .8
    slab = metal(s, 392, 9082, 1.3, .7, 9) * .22
    ring = bell(587.3, s, 9083, 1.6) * .34 + mix(s, (bell(880, s - .06, 9084, 1.3), .05, .2))
    shower = grains(s, env(s, (0, 0), (.1, 240), (1.0, 90), (2.6, 0), (s, 0)), 9085, 2200, 8000, (.002, .02)) * .28
    air = bp(noise(s, 9086, .4), 200, 1400) * env(s, (0, .9), (.25, .4), (1.4, 0), (s, 0)) * .6
    return reverb(hit + slab + ring + shower + air + mix(s, (silk(1.8, 'D5', 'F5', 'A5', 'D6', seed=9088, gap=.07, amp=.26), .16, 1)), 2.0, .28)


@sound('souzou.emaki_maku', ja='大絵巻が巻き戻る', en='Great scroll rolls up', vol=.9, dist=32)
def _(k):
    # 0.8秒で両手に収まる
    s = 1.3
    roll = paper(.85, 9090, 420, 5200) * env(.85, (0, .4), (.3, 1), (.8, .5), (.85, 0))
    ticks = [(wood(.08, 380 + 30 * (i % 3), 9092 + i, .016), .78 * (1 - (1 - i / 15) ** 1.6), .32) for i in range(16)]
    catch = smack(.4, 9110, 240, 1700, .025) + wood(.4, 215, 9111, .06) + thump(.4, 150, 90, .03, .07) * .7
    return mix(s, (roll, 0, 1), (catch, .80, .95), (metal(.5, 1240, 9112, .14, .7, 6), .81, .12), *ticks)


# ---------------------------------------------------------------- 昇格の印籠
@sound('souzou.inrou_dasu', ja='印籠を突き出す', en='Inro presented', vol=.8, dist=20)
def _(k):
    s = .6
    return mix(s, (cloth(.22, 9120), 0, .8), (whoosh(.25, 9121, 500, 2600, .5, .4, .4), .06, .7), (wood(.2, 520, 9122, .03), .21, .9), (wood(.2, 700, 9123, .02), .235, .5))


@sound('souzou.inrou_ageru', ja='忍の格が上がる', en='Shinobi level rises', vol=.9, dist=24)
def _(k):
    s = 1.3
    click = mix(s, *[(wood(.12, 520 + 70 * i, 9130 + i, .02), .018 * i, .5) for i in range(5)])
    return reverb(click + mix(s, (koto(NOTE['A4'], 1.0, 9136), .03, .55), (koto(NOTE['D5'], 1.0, 9137), .10, .6), (bell(1174.7, 1.0, 9138, .45), .10, .18)), .9, .18)


@sound('souzou.inrou_sageru', ja='忍の格が下がる', en='Shinobi level falls', vol=.8, dist=20)
def _(k):
    s = 1.0
    click = mix(s, *[(wood(.12, 700 - 70 * i, 9140 + i, .02), .02 * i, .5) for i in range(5)])
    return reverb(click + mix(s, (koto(NOTE['D5'], .7, 9146, .4), .03, .5), (koto(NOTE['A4'], .8, 9147, .35), .11, .55)), .7, .15)


@sound('souzou.inrou_kakuage', ja='称号が変わる', en='A new title is earned', vol=1, dist=32)
def _(k):
    s = 2.6
    drum = thump(s, 220, 128, .05, .2, 2.4) + smack(s, 9150, 300, 2200, .024) * .8
    return reverb(drum + silk(s, 'D4', 'A4', 'D5', 'F5', 'A5', seed=9152, gap=.06, amp=.34) + mix(s, (bell(880, 2.2, 9158, 1.1), .30, .3), (bell(1174.7, 2.2, 9159, .9), .31, .16)), 1.5, .24)


# ---------------------------------------------------------------- 無尽の勾玉
def stone(s, f, seed, tau=.5):
    return modes(s, [f, f * 2.76, f * 5.4, f * 8.9], [tau, tau * .5, tau * .25, tau * .1], [1, .45, .22, .1], seed)


@sound('souzou.magatama_tomosu', ja='勾玉が目を覚ます', en='Magatama awakens', vol=.9, dist=20)
def _(k):
    s = 2.0
    breath = bp(noise(s, 9170, .3), 400, 2400) * env(s, (0, 0), (.3, .7), (.45, .2), (1.2, 0), (s, 0))
    tone = sum(sine(f, s) * a for f, a in ((293.7, .5), (440, .35), (587.3, .22))) * env(s, (0, 0), (.35, .6), (.9, .35), (s, 0)) * (1 + .18 * np.sin(2 * np.pi * 5 * T(s)))
    return reverb(breath * .8 + tone * .7 + mix(s, (stone(1.4, 880, 9172), .33, .5), (stone(1.4, 1318, 9173), .42, .28)), 1.4, .25)


@sound('souzou.magatama_kesu', ja='勾玉が眠る', en='Magatama sleeps', vol=.8, dist=16)
def _(k):
    s = 1.1
    return reverb(mix(s, (stone(.8, 880, 9180, .25), 0, .5), (stone(.9, 587.3, 9181, .35), .09, .55)) + bp(noise(s, 9182, .3), 300, 1500) * env(s, (0, .5), (.3, .15), (.8, 0), (s, 0)), 1.0, .18)


# ---------------------------------------------------------------- 即印の指貫
@sound('souzou.yubinuki_tomosu', ja='指貫に印が灯る', en='Thimble lights with hand signs', vol=.9, dist=20)
def _(k):
    # 0.2秒=弾く → 十二の印が輪になる → 0.57秒=掴む
    s = 1.3
    ping = metal(.9, 1568, 9190, .32, .9, 7) * .4
    signs = mix(s, *[(wood(.08, 620 + 36 * i, 9192 + i, .014) + smack(.08, 9206 + i, 900, 4200, .006) * .5, .24 + .026 * i, .42) for i in range(12)])
    catch = smack(.3, 9220, 320, 2300, .018) + thump(.3, 190, 120, .02, .05) * .6
    return reverb(mix(s, (whoosh(.3, 9221, 900, 4200, .4, .3, .5), .12, .5), (ping, .2, 1), (catch, .57, .8), (koto(NOTE['D5'], .7, 9222), .58, .4)) + signs, .8, .16)


@sound('souzou.yubinuki_kesu', ja='指貫の印が消える', en='Thimble goes quiet', vol=.8, dist=16)
def _(k):
    s = .95
    return mix(s, (whoosh(.3, 9230, 900, 4200, .4, .3, .5), .12, .5), (metal(.6, 1174, 9231, .2, .7, 6) * .4, .2, .9), (smack(.3, 9232, 320, 2300, .018) + thump(.3, 170, 110, .02, .05) * .6, .57, .9), (koto(NOTE['A4'], .3, 9233, .3), .58, .35))


# ---------------------------------------------------------------- 稽古場の巻
@sound('souzou.keiko_hirogeru', ja='稽古場が敷かれる', en='Practice ground unrolls', vol=1, dist=36)
def _(k):
    # 0.35秒=放る → 竹簡が地を走る
    s = 1.8
    run = mix(s, *[(wood(.09, 560 + 60 * (i % 4), 9300 + i, .016) + smack(.09, 9330 + i, 700, 3200, .006) * .4, .34 + (i / 25) ** .8 * .85, .5 - .008 * i) for i in range(26)])
    return reverb(mix(s, (cloth(.35, 9360), .02, .8), (whoosh(.45, 9361, 350, 2200, .5, .6, .35), .16, 1)) + run + bp(noise(s, 9362, .5), 200, 1200) * env(s, (0, 0), (.35, 0), (.5, .5), (1.4, 0), (s, 0)), .7, .13)


@sound('souzou.keiko_tatamu', ja='稽古場が片づく', en='Practice ground rolls away', vol=.9, dist=32)
def _(k):
    s = 1.2
    ticks = mix(s, *[(wood(.08, 640 - 14 * i, 9370 + i, .015), .5 * (1 - (1 - i / 17) ** 1.5) + .05, .42) for i in range(18)])
    return mix(s, (whoosh(.5, 9390, 300, 2000, .4, .6, .35), .08, .9), (smack(.3, 9391, 300, 2000, .02) + wood(.3, 240, 9392, .05), .56, 1), (bp(noise(.8, 9393, .5), 200, 1500) * hit(.8, .01, .22), .1, .5)) + ticks


@sound('souzou.keiko_tatsu', ja='木人が立つ', en='Practice dummy thuds down', var=3, vol=.8, dist=24)
def _(k):
    s = .55
    return hp(thump(s, 250 + 12 * k, 150, .03, .08, 2.6), 130) * .6 + wood(s, 230 + 24 * k, 9400 + k, .07) * 1.3 + wood(s, 372 + 18 * k, 9404 + k, .03) * .4 + smack(s, 9408 + k, 260, 1500, .02) * .5


@sound('souzou.keiko_utareru', ja='木人が打たれる', en='Practice dummy struck', var=3, vol=.9, dist=24)
def _(k):
    s = .5
    straw = grains(s, env(s, (0, 500), (.08, 160), (s, 0)), 9410 + k, 900, 5200, (.001, .006)) * .4
    return wood(s, 268 + 26 * k, 9414 + k, .07) * 1.1 + wood(s, 455 + 31 * k, 9418 + k, .03) * .5 + smack(s, 9422 + k, 320, 2600, .016) * .9 + straw


# ---------------------------------------------------------------- 刻転の砂時計
def sand(s, seed, lo=1600, hi=7000):
    return bp(noise(s, seed), lo, hi) * (.7 + .3 * wobble(s, 14, .6, seed + 1))


@sound('souzou.suna_kaesu', ja='刻が駆ける', en='Time races onward', vol=1, dist=48)
def _(k):
    # 0.4秒=返す → 1.8秒かけて空が回る。刻む拍子木が速まり、鎮まる
    s = 2.7
    turn = whoosh(.5, 9430, 500, 3000, .5, .4, .4) * .8 + mix(.5, (metal(.4, 1480, 9431, .1, .8, 6), .1, .2))
    flow = sand(s, 9432) * env(s, (0, 0), (.42, .6), (1.5, .45), (2.2, 0), (s, 0)) * .55
    t, x, ticks = .42, 0, []
    while t < 2.15:
        x = (t - .42) / 1.75
        ticks.append((wood(.1, 760 if len(ticks) % 2 else 610, 9440 + len(ticks), .018), t, .30 + .2 * np.sin(np.pi * min(1, x))))
        t += .19 - .135 * np.sin(np.pi * min(1, x))
    sky = sum(sine(f * (1 + .012 * np.sin(2 * np.pi * .4 * T(s))), s) * a for f, a in ((220, .4), (329.6, .3), (440, .2))) * env(s, (0, 0), (.6, .2), (1.4, .55), (2.2, 0), (s, 0))
    return reverb(mix(s, (turn, .08, 1), *ticks, (bell(587.3, .9, 9470, .7), 1.98, .4)) + flow + sky * .5, 1.3, .22)


@sound('souzou.suna_tenki', ja='空模様が変わる', en='The weather turns', vol=.95, dist=40)
def _(k):
    s = 1.9
    sweep = tvf(noise(s, 9480, .4), 240, env(s, (0, 600), (.7, 3200), (s, 700))) * env(s, (0, 0), (.6, .9), (1.3, .3), (s, 0))
    return reverb(sweep + mix(s, (whoosh(.45, 9481, 500, 3000, .5, .4, .4), .06, .7), (metal(.4, 1480, 9482, .1, .8, 6), .18, .14), (koto(NOTE['G4'], 1.2, 9483), .45, .4), (koto(NOTE['C5'], 1.2, 9484), .58, .4)), 1.1, .2)


# ---------------------------------------------------------------- 活殺の鈴
def shan(s, seed, f=2093., amp=1.0):
    """鈴の束が一度鳴る: 大小の鈴がわずかにずれて重なる"""
    r = rng(seed)
    return mix(s, *[(modes(s, np.array([1, 2.02, 2.9, 4.1]) * f * r.uniform(.55, 1.15), [.20, .12, .08, .05], [1, .5, .35, .2], seed + i) * amp, r.uniform(0, .035), r.uniform(.12, .26)) for i in range(12)])


@sound('souzou.suzu_katsu', ja='活の鈴が鳴る', en='Bell of life rings', vol=1, dist=48)
def _(k):
    # しゃん(0.2) しゃん(0.45) しゃあん(0.7)
    s = 3.2
    three = mix(s, (shan(.9, 9500), .2, .7), (shan(.9, 9520), .45, .75), (shan(1.6, 9540), .70, 1))
    tone = mix(s, (bell(587.3, 2.4, 9560, 1.5), .70, .42), (bell(880, 2.2, 9561, 1.2), .71, .28), (koto(NOTE['D5'], 1.4, 9562), .74, .3), (koto(NOTE['A5'], 1.4, 9563), .84, .26))
    return reverb(three + tone, 2.0, .30)


@sound('souzou.suzu_satsu', ja='殺の鈴が祓う', en='Bell of banishing sweeps', vol=1, dist=64)
def _(k):
    s = 2.6
    cut = whoosh(.5, 9570, 400, 3200, .45, .7, .4)
    low = bell(196, s, 9571, 1.4) * .5 + bell(293.7, s, 9572, 1.0) * .3
    ink = tvf(noise(s, 9573, .5), 160, env(s, (0, 1800), (.6, 900), (s, 300))) * env(s, (0, 0), (.22, .9), (.9, .3), (s, 0)) * .8
    return reverb(mix(s, (cut, .05, 1), (shan(1.4, 9575, 1500), .21, .9), (low[:n(s - .21)], .21, 1)) + ink, 1.8, .28)


@sound('souzou.suzu_kieru', ja='敵が墨に還る', en='Foe dissolves into ink', var=2, vol=.8, dist=24)
def _(k):
    s = .8
    puff = tvf(noise(s, 9590 + k, .4), 220, env(s, (0, 3200), (.3, 900), (s, 400))) * env(s, (0, 0), (.03, 1), (.3, .35), (s, 0))
    return puff + mix(s, *[(drop(.2, 520 - 60 * i, 260, .0, .04, 9594 + i + 7 * k), .10 + .07 * i, .35) for i in range(4)])


# ---------------------------------------------------------------- 白紙還しの刷毛
@sound('souzou.hake_nuru', ja='刷毛が塗り消す', en='Brush wipes it away', var=3, vol=.85, dist=16)
def _(k):
    s = .8
    hair_ = bp(noise(s, 9600 + k * 3), 700, 5200) * swell(s, .45, 1.2, 1.4) * wobble(s, 60, .35, 9601 + k)
    return hair_ * .9 + bp(noise(s, 9604 + k, .5), 220, 900) * swell(s, .5, 1.6, 1.6) * .6


@sound('souzou.hake_owari', ja='すべてが白紙に還る', en='All returns to blank paper', vol=1, dist=32)
def _(k):
    s = 3.0
    stroke = bp(noise(.7, 9610), 500, 5200) * swell(.7, .5, 1.3, 1.6) * wobble(.7, 60, .3, 9611)
    fall = mix(s, *[(koto(f, 1.6, 9612 + i, .35), .42 + .13 * i, .42 - .04 * i) for i, f in enumerate((NOTE['A5'], NOTE['F5'], NOTE['D5'], NOTE['A4'], NOTE['D4']))])
    return reverb(mix(s, (stroke, .10, 1), (paper(.8, 9620, 240, 5200) * hit(.8, .02, .3), .35, .7), (bell(293.7, 2.0, 9622, 1.2), 1.0, .4)) + fall, 2.0, .3)


# ---------------------------------------------------------------- 敵寄せの笛
def breath(s, f, e, seed, air=.25, warm=(1, .32, .20, .08)):
    """息の混じる吹き物。f は音の高さの曲線、e は強さの曲線"""
    vib = 1 + .010 * np.sin(2 * np.pi * 5.4 * T(s)) * np.clip(T(s) * 2 - .3, 0, 1)
    body = sum(a * sine(f * vib * (i + 1), s) for i, a in enumerate(warm))
    return (body + bp(noise(s, seed), 700, 4200) * air) * e


@sound('souzou.fue_kokujou', ja='黒縄の笛が鳴る', en='Black-rope whistle calls', vol=1, dist=64)
def _(k):
    # 0.3秒で鳴り出す。梟に似た低い二声が、間をおいて重なる
    s = 2.4
    a = breath(.62, env(.62, (0, 420), (.08, 466), (.5, 452), (.62, 400)), env(.62, (0, 0), (.05, 1), (.4, .8), (.62, 0)), 9700)
    b = breath(1.1, env(1.1, (0, 330), (.10, 349), (.8, 346), (1.1, 300)), env(1.1, (0, 0), (.07, 1), (.7, .75), (1.1, 0)), 9701, .3)
    c = breath(1.0, env(1.0, (0, 440), (.10, 466), (.7, 461), (1.0, 400)), env(1.0, (0, 0), (.09, .5), (.6, .4), (1.0, 0)), 9702, .2)
    return reverb(mix(s, (a, .30, .7), (b, .98, .8), (c, 1.02, .6)), 2.4, .34)


@sound('souzou.fue_kikoku', ja='鬼の角笛が吠える', en='Oni horn bellows', vol=1, dist=64)
def _(k):
    # しゃくり上げて吠える。二つの管がわずかにずれて唸る
    s = 2.4
    up = env(1.9, (0, 196), (.16, 293.7), (1.2, 290), (1.55, 330), (1.9, 240))
    e = env(1.9, (0, 0), (.06, .9), (.25, .75), (1.4, 1), (1.9, 0))
    reed = lambda f: lp(saw(f, 1.9), 2300)
    horn = (reed(up) + reed(up * 1.012) * .8 + reed(up * 1.5) * .35) * e * wobble(1.9, 26, .22, 9711)
    return reverb(mix(s, (horn + bp(noise(1.9, 9712), 500, 2600) * e * .3, .30, .8)), 2.0, .28)


@sound('souzou.fue_kaeru', ja='笛の口を替える', en='Whistle turned about', vol=.7, dist=16)
def _(k):
    s = .5
    return mix(s, (whoosh(.22, 9720, 600, 2800, .5, .4, .4), 0, .5), (wood(.16, 520, 9721, .03), .10, .9), (wood(.12, 760, 9722, .02), .16, .5))
