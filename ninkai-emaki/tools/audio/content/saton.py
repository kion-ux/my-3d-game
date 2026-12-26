"""砂遁。素材は「流れる粒」: 細かい砂のさらさら、重い砂のざあっ、締まった砂のぎゅっ"""
from band import koto_note, odaiko
from dsp import *
from nksound import sound
from parts import bell, drop, metal, smack, thump, whoosh, wood


def sara(s, seed, rate, lo=1500, hi=6500, amp=1.0):
    """乾いた砂がさらさら流れる: 細かい粒の列と、薄い息"""
    r = rate if np.ndim(rate) else np.full(n(s), float(rate))
    g = grains(s, r, seed, lo, hi, (.0006, .004), (.15, 1), 4)
    return lp(g * 1.2 + bp(noise(s, seed + 1, .5), lo * .5, hi) * np.clip(r / 900, 0, 1) * .30, 3000, 2) * 1.3 * amp


def zaa(s, seed, c, amp=1.0):
    """重い砂の流れ。c=明るさ(Hz)の線"""
    c = np.broadcast_to(np.asarray(c, float), (n(s),))
    body = tvf(noise(s, seed, .6), c * .25, c, slope=15, res=5) * wobble(s, 13, .45, seed + 1)
    top = lp(bp(noise(s, seed + 2, .4), 1200, 3600), 3200) * wobble(s, 31, .7, seed + 3) * np.clip(c / 2200, .1, 1)
    return (body * 1.4 + top * .55) * amp


def later(x, at):
    return np.concatenate([np.zeros(n(at)), x])


# ---------------------------------------------------------------- 枯山水・砂津波

@sound('saton.sunatsunami.kumade', ja='熊手が砂紋を引く', en='A rake combs the sand', dist=70)
def _(k):
    s = 1.75
    t = T(s)
    # 何本もの歯が同時に砂を掻く。ゆっくり入って、奥で止まる
    push = env(s, (0, 0), (.18, .55), (.9, 1), (1.45, .7), (1.62, 0), (s, 0))
    teeth = sum(bp(noise(s, 4000 + i, .1), f, f * 1.35) * wobble(s, 46 + 7 * i, .8, 4010 + i) for i, f in enumerate((620, 980, 1500, 2300, 3300)))
    return (teeth * .55 + sara(s, 4020, 900 * push, 1800, 6000) * .8 + bp(noise(s, 4022, .8), 200, 520) * .5) * push


@sound('saton.sunatsunami.iwa', ja='島の岩が座る', en='A garden rock settles', var=2, dist=48)
def _(k):
    s = 1.0
    return drive(thump(s, 170 + 14 * k, 62, .05, .16) * 1.0 + modes(s, 240 * np.array([1, 1.47, 2.2, 3.1]), [.07, .05, .03, .02], [1, .7, .4, .3], 4030 + k) * .8 + sara(s, 4032 + k, 700 * np.exp(-T(s) / .22), 1200, 5000) * .7, 1.5)


@sound('saton.sunatsunami.shishi', ja='鹿威しがひとつ鳴る', en='The bamboo knocks once', dist=70)
def _(k):
    s = 3.2
    # 竹筒の空洞（開いた管の倍音）と、石に当たる硬い頭。長い庭の残響
    tube = modes(1.0, 412 * np.array([1, 1.98, 2.93, 4.35, 6.1]), [.085, .045, .030, .016, .008], [1, .62, .40, .22, .12], 4040, bend=.05, bend_tau=.01) * 1.5
    head = smack(.3, 4041, 900, 5200, .006, 2) * .7 + thump(.3, 230, 130, .02, .05) * .5
    dry = mix(s, (tube, 0, 1), (head, 0, 1), (tube * .16, .125, 1), (tube * .07, .215, 1))
    return reverb(dry, 2.6, .30, lo=260, hi=4200, pre=.03)


@sound('saton.sunatsunami.ippo', ja='砂を踏みしめる', en='One step onto the sand', dist=48)
def _(k):
    s = 1.5
    grip = bp(noise(s, 4050, .3), 420, 2600) * env(s, (0, 0), (.012, 1), (.09, .55), (.24, 0), (s, 0)) * wobble(s, 90, .8, 4051) * 1.5  # 締まる砂のぎゅっ
    drum = np.pad(odaiko(0), (0, n(s)))[:n(s)] * .9
    return drive(grip + drum + sara(s, 4053, 500 * np.exp(-T(s) / .3), 1600, 6000) * .5, 1.5)


@sound('saton.sunatsunami.hiku', ja='砂がいっせいに引いていく', en='All the sand draws back', dist=90)
def _(k):
    s = 1.3
    t = T(s)
    c = np.interp(t, [0, .5, 1.0, s], [900, 2600, 3900, 3000])
    # 引き潮: だんだん速く明るく、最後に吸い切る
    return drive(zaa(s, 4060, c, 1.0) * env(s, (0, 0), (.15, .35), (.85, 1), (1.0, .2), (s, 0), curve=1.6) + sara(s, 4064, np.interp(t, [0, .9, 1.05, s], [200, 1500, 60, 0]), 1500, 5600) * .8, 1.5)


@sound('saton.sunatsunami.tatsu', ja='砂の大波が立ち上がる', en='A wave of sand rears up', dist=110)
def _(k):
    s = 3.0
    t = T(s)
    c = np.interp(t, [0, 1.1, 2.0, s], [420, 2300, 1500, 700])
    wall = zaa(s, 4070, c, 1.25) * env(s, (0, 0), (.12, .5), (1.15, 1), (1.9, .55), (s, 0), curve=1.2)
    low = sine(glide(s, 58, 104, .9)) * env(s, (0, 0), (.3, .8), (1.3, 1), (2.2, .3), (s, 0)) * .8
    # 締まった砂が軋む
    creak = bp(saw(np.interp(t, [0, 1.4, s], [70, 128, 84]) * (1 + .02 * wobble(s, 9, 1, 4076)), s, 1), 300, 1400) * wobble(s, 27, .95, 4077) * env(s, (0, 0), (.4, .6), (1.3, 1), (1.9, 0), (s, 0)) * .30
    koto = mix(s, *[(koto_note(f, 1.8), .10 + .115 * i, .30 + .06 * i) for i, f in enumerate((146.8, 155.6, 196.0, 220.0, 293.7, 311.1, 392.0, 440.0))])  # 爪弾きが駆け上がる
    return drive(wall + low + creak + koto, 1.8)


@sound('saton.sunatsunami.hashiru', ja='砂の大波が押し寄せる', en='The wave of sand rolls in', dist=110)
def _(k):
    s = 1.9
    t = T(s)
    c = np.interp(t, [0, 1.2, 1.45, s], [900, 2900, 1500, 600])
    run = zaa(s, 4080, c, 1.3) * env(s, (0, .3), (.9, .85), (1.34, 1), (1.44, .12), (s, 0), curve=1.3)
    taiko = np.zeros(n(s))
    for i, at in enumerate((0, .30, .56, .78, .96, 1.10, 1.22, 1.32)):
        x = odaiko(i % 2)
        taiko += mix(s, (x, at, .38 + .06 * i))
    return drive(run + taiko * .9 + bp(noise(s, 4085, .5), 180, 620) * wobble(s, 21, .8, 4086) * env(s, (0, .2), (1.3, .9), (1.45, 0), (s, 0)) * .8, 1.9)


@sound('saton.sunatsunami.kudakeru', ja='砂の大波が崩れ落ちる', en='The wave of sand comes down', dist=128, dens=3.0)
def _(k):
    s = 4.6
    t = T(s)
    slam = drive(sine(glide(1.6, 150, 40, .12)) * hit(1.6, .0012, .36) * 2.0 + bp(noise(1.6, 4090, .7), 160, 1500) * hit(1.6, .001, .15) * 2.1, 2.2)
    wall = zaa(s, 4092, np.interp(t, [0, .06, .5, 1.6, s], [5200, 4200, 2200, 1100, 500]), 1.7) * env(s, (0, 0), (.012, 1), (.45, .75), (1.7, .28), (s, 0), curve=1.2)
    rain = sara(s, 4096, np.interp(t, [0, .3, 1.0, 2.4, s], [300, 1700, 1300, 420, 20]), 1300, 6200) * .9  # 降ってくる砂
    drum = mix(s, (odaiko(0), 0, 1.5), (odaiko(1), .16, .7))
    return reverb(mix(s, (slam, 0, 1.5), (wall, 0, 1), (rain, 0, .55), (drum, .002, 1)), 1.8, .14, hi=3000)


@sound('saton.sunatsunami.tokei', ja='砂時計が天に現れる', en='An hourglass hangs in the sky', dist=90)
def _(k):
    s = 3.0
    t = T(s)
    ring = bell(523.3, s, 4100, 1.2) * .42 + later(bell(698.5, s, 4101, .9), .16)[:n(s)] * .30
    down = whoosh(1.0, 4103, 300, 2000, .5, .8, .5) * .7
    pour = sara(s, 4104, env(s, (0, 0), (.8, .1), (.95, 1), (2.6, .7), (s, 0)) * 800, 1700, 5200) * .7
    # 漆の枠が返る、低い木の軋みと止まり
    turn = bp(saw(np.interp(t, [0, .5, .9, s], [90, 76, 118, 100]), s, 2), 240, 1500) * env(s, (0, 0), (.45, 0), (.6, .7), (.80, .7), (.84, 0), (s, 0)) * .5
    stop = later(wood(.8, 190, 4106, .09), .80)
    return reverb(mix(s, (ring, 0, 1), (down, 0, 1), (pour, 0, 1), (turn, 0, 1), (stop, 0, 1.2)), 1.4, .2)


@sound('saton.sunatsunami.kaeru', ja='砂の大波が戻ってくる', en='The wave of sand runs backward', dist=110)
def _(k):
    s = 2.4
    t = T(s)
    # 崩れる音を逆さまに: 静かな粒から始まり、膨らんで、ぴたりと切れる
    back = zaa(s, 4110, np.interp(t, [0, 1.8, 1.95, s], [500, 4200, 900, 400]), 1.5) * env(s, (0, 0), (.4, .16), (1.9, 1), (1.96, .1), (s, 0), curve=1.8)
    rev = bell(392, 2.0, 4113, .7)[::-1][:n(1.9)] * .35
    return drive(mix(s, (back, 0, 1), (rev, 0, 1), (sara(s, 4115, np.interp(t, [0, 1.9, 1.96, s], [120, 1500, 100, 0]), 1500, 6000), 0, .8)), 1.6)


@sound('saton.sunatsunami.shizumu', ja='砂が足もとで静まる', en='The sand settles at the feet', dist=80)
def _(k):
    s = 3.0
    t = T(s)
    fall = zaa(s, 4120, np.interp(t, [0, .3, s], [3000, 1700, 500]), 1.3) * hit(s, .004, .55)
    drum = mix(s, (odaiko(0), 0, 1.2))
    return drive(fall + drum + sara(s, 4123, 900 * np.exp(-t / .8), 1500, 6000) * .8, 1.5)


# ---------------------------------------------------------------- 黒鉄の大太刀

@sound('saton.kurogane.tatara', ja='たたらの火が地を割る', en='A furnace opens in the ground', dist=80)
def _(k):
    s = 2.6
    t = T(s)
    crack = drive(thump(s, 120, 44, .06, .30) * 1.2 + bp(noise(s, 4201, .6), 200, 1500) * hit(s, .001, .10) * 1.4, 1.8)
    # ふいごの息が二つ。火の低い唸りがそれに合わせて膨らむ
    breath = env(s, (0, 0), (.45, 1), (.95, .25), (1.45, .95), (2.1, .2), (s, 0))
    fire = tvf(noise(s, 4202, .7), 90, 240 + 900 * breath, slope=12, res=3) * (.35 + breath) * 1.5
    snap = grains(s, 26 * (.3 + breath), 4203, 700, 3200, (.001, .006), (.2, 1), 3) * 1.1
    iron = lp(sara(s, 4204, 700 * breath, 1200, 4200), 2600) * .6
    return drive(crack + fire + snap + iron, 1.6)


def tsuchi(k):
    s = 2.4
    # 一打目は柔らかい塊、二打目、三打目と、薄く硬くなって高く長く鳴る
    f = (392, 523.3, 698.5)[k]
    ring = metal(s, f, 4210 + k, .30 + .22 * k, .8 + .25 * k, 9) * (.75 + .15 * k)
    body = thump(s, 175, 58, .035, .13 + .02 * k) * 1.5
    head = smack(s, 4214 + k, 900, 5200, .008, 2.5) * .8
    drum = np.pad(odaiko(0), (0, n(s)))[:n(s)] * (.7 + .15 * k)
    ash = grains(s, 420 * np.exp(-T(s) / .16), 4217 + k, 1500, 5200, (.0008, .004), (.2, 1), 3) * .5
    return reverb(drive(ring + body + head + drum + ash, 1.7), 1.2, .13, hi=4500)


for _k, _n in enumerate('一二三'):
    sound(f'saton.kurogane.tsuchi{_k + 1}', ja=f'見えない槌が鉄を打つ（{_n}打目）', en='An unseen hammer strikes the iron', dist=110)(lambda k, i=_k: tsuchi(i))


@sound('saton.kurogane.mizu', ja='焼き入れの湯気', en='The blade is quenched', dist=90)
def _(k):
    s = 2.3
    t = T(s)
    hiss = tvf(noise(s, 4220, .3), 700, np.interp(t, [0, .06, .7, s], [5200, 4600, 2600, 900]), slope=10, res=2) * env(s, (0, 0), (.02, 1), (.35, .7), (1.2, .2), (s, 0)) * wobble(s, 24, .55, 4221) * 1.1
    boil = mix(s, *[(drop(.3, 190 + 40 * (i % 5), 430 + 60 * (i % 4), 0, .03, i), .04 + .052 * i, .5 * (1 - i / 16)) for i in range(14)])
    return drive(hiss + boil + thump(s, 130, 50, .05, .2) * .9, 1.5)


@sound('saton.kurogane.hamon', ja='刃文を光が走る', en='Light runs along the temper line', dist=70)
def _(k):
    s = 2.0
    t = T(s)
    edge = sine(glide(s, 1050, 2350, .35)) * env(s, (0, 0), (.30, .55), (.46, .9), (.9, .25), (s, 0), curve=1.3) * .32
    ring = mix(s, (bell(1174.7, 1.55, 4230, .7), .38, .45), (bell(1760, 1.55, 4231, .5), .42, .22))
    low = sine(glide(s, 98, 147, .5)) * env(s, (0, 0), (.4, .7), (1.0, .3), (s, 0)) * .6
    return reverb(edge + ring + low, 1.4, .22, hi=6000)


@sound('saton.kurogane.nagi', ja='黒い大太刀が薙ぐ', en='The great black blade sweeps', dist=128)
def _(k):
    s = 2.8
    t = T(s)
    air = whoosh(.55, 4240, 120, 2600, .42, 1.0, .5) * 1.6
    blade = metal(s, 233, 4242, .75, .9, 10) * hit(s, .004, .7) * .7
    low = sine(glide(s, 170, 38, .16)) * hit(s, .003, .42) * 1.5
    # 斬れたあとの、紙を裂くような一線
    rip = bp(noise(s, 4243, .2), 900, 4200) * env(s, (0, 0), (.02, 0), (.05, 1), (.16, .35), (.30, 0), (s, 0)) * .9
    return reverb(drive(mix(s, (air, 0, 1), (blade, .09, 1), (low, .08, 1), (rip, .07, 1)), 1.8), 1.8, .16, hi=4000)


@sound('saton.kurogane.zureru', ja='斬られた物が滑り落ちる', en='What was cut slides away', dist=100)
def _(k):
    s = 3.0
    t = T(s)
    slide = tvf(noise(s, 4250, .7), 120, np.interp(t, [0, .8, s], [600, 1500, 500]), slope=12, res=5) * env(s, (0, 0), (.25, .5), (.8, 1), (1.05, .15), (s, 0)) * wobble(s, 19, .8, 4251) * 1.5
    fall = mix(s, *[(drive(thump(.9, 150 - 14 * i, 46, .05, .2) + bp(noise(.9, 4252 + i, .6), 180, 1700) * hit(.9, .001, .11) * 1.2, 1.8), .85 + (0, .16, .27, .52)[i], (1.2, .8, .9, .5)[i]) for i in range(4)])
    chips = mix(s, *[(wood(.25, 420 + 90 * (i * 5 % 7), 4260 + i, .03), .9 + .075 * i, .5 * (1 - i / 15)) for i in range(13)])
    return drive(slide + fall + chips, 1.5)


@sound('saton.kurogane.karatake', ja='黒い大太刀が大地を割る', en='The great blade splits the earth', dist=128)
def _(k):
    s = 3.4
    slam = drive(sine(glide(s, 190, 34, .10)) * hit(s, .001, .42) * 2.2 + bp(noise(s, 4270, .7), 150, 1900) * hit(s, .0008, .13) * 2.0, 2.4)
    ring = metal(s, 174.6, 4271, .9, .8, 9) * .7
    rocks = grains(s, 90 * np.exp(-T(s) / .6), 4272, 260, 1500, (.006, .03), (.2, 1), 3) * 1.1
    drum = np.pad(odaiko(0), (0, n(s)))[:n(s)] * 1.3
    return reverb(lp(drive(slam + ring * .8 + rocks + drum, 1.6), 3400, 2), 1.8, .14, hi=3000)


@sound('saton.kurogane.kuzureru', ja='刃が錆びて砂に還る', en='The blade rusts back into sand', dist=60)
def _(k):
    s = 3.0
    t = T(s)
    groan = bp(saw(np.interp(t, [0, .6, s], [104, 78, 60]) * (1 + .03 * wobble(s, 11, 1, 4280)), s, 2), 260, 1700) * wobble(s, 33, .95, 4281) * env(s, (0, 0), (.1, .7), (.7, .4), (1.2, 0), (s, 0)) * .5
    fall = sara(s, 4282, np.interp(t, [0, .4, 1.0, 2.2, s], [60, 700, 1500, 420, 0]), 1000, 4800) * 1.0
    bits = grains(s, np.interp(t, [0, .5, 1.4, s], [4, 26, 12, 0]), 4284, 900, 3400, (.004, .02), (.2, 1), 5) * .7
    return drive(groan + lp(fall, 3000) + bits, 1.4)


# ---------------------------------------------------------------- 砂の守人・埴輪

def tsubo(s, f, seed, bright=.5, tau=.09):
    """素焼きの器を叩いた音。倍音の並びは壺の空洞と肌"""
    body = modes(s, [f, f * 2.32, f * 3.9, f * 5.6], [tau * 1.6, tau, tau * .6, tau * .35], [1, .55 * bright, .35 * bright, .22 * bright], seed)
    return body + bp(noise(s, seed + 1, .4), 500, 2600) * hit(s, .0008, .018) * .5 * bright


def fue(s, f, bend=0.0, seed=0, breath=.35):
    """土笛。丸い音に息が混じる"""
    t = T(s)
    v = f * (1 + .006 * np.sin(2 * np.pi * 5.2 * t) * np.clip(t / .15, 0, 1)) * (1 + bend * np.exp(-t / .03))
    e = env(s, (0, 0), (.03, 1), (s * .7, .75), (s, 0))
    return (sine(v, s) + .12 * sine(v * 2, s) + .05 * sine(v * 3, s)) * e + bp(noise(s, seed, .3), f * .8, f * 2.4) * e * breath


@sound('saton.haniwa.nozoku', ja='砂の丘から何かがのぞく', en='Something peeks out of the mound', dist=60)
def _(k):
    s = 1.3
    t = T(s)
    push = zaa(s, 4300, np.interp(t, [0, .25, s], [500, 1700, 500]), .9) * env(s, (0, 0), (.10, .9), (.32, .5), (.8, .1), (s, 0))
    pop = np.pad(tsubo(.5, 262, 4302, .5), (n(.34), 0))
    return drive(push + np.pad(pop, (0, n(s)))[:n(s)] * .9 + sara(s, 4304, 700 * np.exp(-t / .4), 1500, 5500) * .7, 1.4)


@sound('saton.haniwa.okiru', ja='埴輪が起き上がる', en='The haniwa stands up', dist=110)
def _(k):
    s = 3.2
    t = T(s)
    burst = zaa(s, 4310, np.interp(t, [0, .10, .5, 1.4, s], [500, 3000, 1900, 900, 400]), 1.7) * env(s, (0, 0), (.05, 1), (.5, .7), (1.5, .22), (s, 0))
    groan = lp(saw(np.interp(t, [0, .45, s], [55, 98, 82]), s, 4) * wobble(s, 23, .6, 4312), 620) * env(s, (0, 0), (.08, .9), (.5, .6), (.8, 0), (s, 0)) * .6
    land = np.pad(drive(thump(1.4, 120, 36, .07, .34) * 1.6 + bp(noise(1.4, 4313, .7), 120, 1300) * hit(1.4, .001, .12) * 1.5, 1.9), (n(.52), 0))
    clack = mix(s, *[(tsubo(.4, f, 4315 + i, .8), .55 + .06 * i, .5 - .08 * i) for i, f in enumerate((174, 233, 196, 294, 220))])
    drum = mix(s, (odaiko(0), .50, 1.0))
    return drive(burst + groan + np.pad(land, (0, n(s)))[:n(s)] + clack + drum, 1.5)


@sound('saton.haniwa.miburui', ja='埴輪が砂を振り落とす', en='The haniwa shakes off the sand', dist=60)
def _(k):
    s = 1.3
    t = T(s)
    turn = mix(s, *[(tvf(noise(.22, 4330 + i, .5), 300, 2400 + 500 * (i % 2), slope=12, res=3) * swell(.22, .45) + tsubo(.22, 330 + 60 * (i % 2), 4336 + i, .5, .05) * .5, .02 + .105 * i, 1 - .13 * i) for i in range(5)])
    return drive(turn * 1.2 + sara(s, 4340, np.interp(t, [0, .1, .6, s], [300, 1500, 900, 0]), 1400, 5600) * .9, 1.4)


@sound('saton.haniwa.kashige', ja='埴輪が首をかしげる', en='The haniwa tilts its head', dist=40)
def _(k):
    s = .7
    return drive(mix(s, (tsubo(.5, 392, 4345, .7, .07), .0, .8), (tsubo(.5, 523, 4346, .6, .08), .13, .7)) + sara(s, 4347, 380 * np.exp(-T(s) / .15), 1500, 5000) * .5, 1.2)


@sound('saton.haniwa.koe', ja='埴輪の低い声', en='The haniwa gives a hollow call', dist=120, dens=2.4)
def _(k):
    # 0.9 秒で吸いこみ、筒の体を鳴らす
    s = 3.6
    t = T(s)
    suck = tvf(noise(s, 4350, .4), 180, np.interp(t, [0, .8, .9, s], [500, 1500, 300, 300]), slope=12, res=6) * env(s, (0, 0), (.6, .4), (.84, .75), (.9, 0), (s, 0)) * .8
    f = np.interp(t, [0, .9, 1.05, 2.2, s], [73, 73, 87, 82, 62])
    e = env(s, (0, 0), (.89, 0), (.93, 1), (1.7, .8), (2.4, .3), (s, 0))
    src = saw(f, s, 4352) * .5 + sine(f) * 1.1 + bp(noise(s, 4353, .6), 120, 900) * .25
    # 口の丸い穴「おー」: 二つの共鳴と、胴の空洞
    o = (bp(src, 330, 470) * 2.0 + bp(src, 640, 820) * .8 + lp(src, 170) * 1.7) * e * (1 + .28 * np.sin(2 * np.pi * 12.5 * t) * np.clip((t - 1.0) / .3, 0, 1))
    slam = np.pad(thump(1.2, 105, 34, .08, .36) * 1.4, (n(.9), 0))
    rattle = mix(s, *[(tsubo(.2, 480 + 70 * (i * 3 % 5), 4356 + i, .5, .03), .95 + .08 * i, .24 * (1 - i / 14)) for i in range(13)])
    return reverb(drive(suck + o * 1.3 + np.pad(slam, (0, n(s)))[:n(s)] + rattle, 1.7), 1.6, .18, hi=2600)


@sound('saton.haniwa.ashi', ja='埴輪の重い足音', en='Heavy clay footsteps', var=3, dist=48)
def _(k):
    s = .8
    return drive(thump(s, 96 + 7 * k, 38, .05, .17) * 1.5 + bp(noise(s, 4370 + k, .7), 140, 1200) * hit(s, .001, .07) * 1.1 + tsubo(s, 185 + 17 * k, 4374 + k, .5, .06) * .5 + sara(s, 4378 + k, 520 * np.exp(-T(s) / .16), 1400, 4800) * .55, 1.6)


@sound('saton.haniwa.tataku', ja='埴輪が両腕を叩きつける', en='The haniwa slams both arms down', dist=100)
def _(k):
    s = 2.4
    t = T(s)
    slam = drive(sine(glide(s, 165, 34, .10)) * hit(s, .001, .36) * 2.1 + bp(noise(s, 4380, .7), 130, 1500) * hit(s, .0008, .13) * 2.0, 2.2)
    clay = mix(s, (tsubo(.6, 147, 4381, 1, .13), .0, 1.0), (tsubo(.6, 196, 4382, 1, .11), .035, .8))
    fall = zaa(s, 4384, np.interp(t, [0, .3, s], [2600, 1500, 400]), .9) * env(s, (0, 0), (.12, .9), (.6, .5), (s, 0))
    return drive(slam + clay + fall, 1.6)


@sound('saton.haniwa.nuku', ja='埴輪が直刀を抜く', en='The haniwa draws its straight sword', dist=60)
def _(k):
    s = 1.0
    slide = tvf(noise(s, 4390, .4), 500, np.interp(T(s), [0, .3, s], [900, 2700, 900]), slope=12, res=5) * env(s, (0, 0), (.05, .5), (.28, 1), (.36, .1), (s, 0)) * 1.0
    return drive(slide + np.pad(tsubo(.6, 294, 4391, .8, .10), (n(.27), 0))[:n(s)] * .8, 1.3) if n(.27) + n(.6) >= n(s) else drive(slide, 1.3)


@sound('saton.haniwa.nagu', ja='埴輪の直刀が薙ぐ', en='The straight sword sweeps', dist=90)
def _(k):
    s = 1.8
    air = whoosh(.6, 4400, 90, 1700, .42, 1.0, .6) * 1.7
    low = sine(glide(s, 130, 42, .2)) * hit(s, .01, .32) * 1.1
    sand = zaa(s, 4402, np.interp(T(s), [0, .3, s], [2400, 1500, 500]), .9) * env(s, (0, 0), (.10, .9), (.45, .4), (1.1, 0), (s, 0))
    return drive(mix(s, (air, 0, 1)) + low + sand, 1.5)


@sound('saton.haniwa.kakeru', ja='埴輪が欠ける', en='A piece of the haniwa breaks off', var=2, dist=60)
def _(k):
    s = 1.3
    crack = bp(noise(s, 4410 + k, .3), 700, 3200) * hit(s, .0005, .035) * 1.6 + tsubo(s, 247 - 20 * k, 4412 + k, 1, .07) * 1.1
    bits = mix(s, *[(tsubo(.16, 520 + 95 * ((i * 3 + k) % 6), 4416 + i + 9 * k, .9, .02), .16 + .07 * i, .5 * (1 - i / 9)) for i in range(8)])
    return drive(crack + bits + sara(s, 4430 + k, 900 * np.exp(-T(s) / .4), 1400, 5200) * .8, 1.6)


@sound('saton.haniwa.kuzureru', ja='埴輪が砂に還る', en='The haniwa returns to sand', dist=90)
def _(k):
    s = 3.4
    t = T(s)
    sigh = fue(1.1, 147, -.02, 4440, .6) * .5
    fall = zaa(s, 4442, np.interp(t, [0, .5, 1.2, s], [600, 2400, 1700, 400]), 1.5) * env(s, (0, 0), (.45, .15), (.75, 1), (1.7, .5), (s, 0))
    shards = mix(s, *[(tsubo(.3, 210 + 60 * (i * 5 % 7), 4444 + i, .8, .05), .62 + .085 * i, .5 * (1 - i / 14)) for i in range(12)])
    body = mix(s, (thump(1.2, 88, 32, .08, .34), 1.05, 1.3))
    return drive(mix(s, (sigh, .02, 1)) + fall + shards + body, 1.5)


@sound('saton.haniwa.odoru', ja='小さな埴輪が踊っている', en='A tiny haniwa is dancing', dist=32, dens=.9)
def _(k):
    # 2 秒の節を四つ。土笛と、膝を打つような素焼きの拍子（節は自作）
    s = 8.4
    bar, parts = 2.0, []
    fushi = [[(0, 'd5', .42), (.5, 'e5', .22), (.75, 'g5', .22), (1.0, 'a5', .60)], [(0, 'g5', .22), (.25, 'e5', .22), (.5, 'g5', .42), (1.0, 'd5', .62)],
             [(0, 'd5', .22), (.25, 'e5', .22), (.5, 'a5', .42), (1.0, 'b5', .30), (1.5, 'a5', .30)], [(0, 'g5', .42), (.5, 'e5', .30), (1.0, 'd5', .80)]]
    st = {'d': 2, 'e': 4, 'g': 7, 'a': 9, 'b': 11}
    for b in range(4):
        for at, name, d in fushi[b]:
            f = 261.63 * 2 ** ((st[name[0]] + 12 * (int(name[1]) - 4)) / 12)
            parts.append((fue(d + .10, f, -.05, 4460 + b * 7 + int(at * 4)), b * bar + at, .50))
        for i, (at, f, v) in enumerate(((0, 196, .7), (.5, 392, .45), (1.0, 196, .6), (1.25, 392, .3), (1.5, 392, .5))):
            parts.append((tsubo(.3, f, 4480 + i, .6, .05), b * bar + at, v))
    return reverb(mix(s, *parts), .7, .12, hi=4200)


@sound('saton.haniwa.pon', ja='小さな埴輪が砂に戻る', en='The tiny haniwa pops into sand', dist=32)
def _(k):
    s = .9
    return drive(np.pad(tsubo(.4, 587, 4495, .4, .07) + sine(glide(.4, 330, 720, .05)) * hit(.4, .002, .06) * .6, (0, n(s)))[:n(s)] + sara(s, 4496, 1100 * np.exp(-T(s) / .18), 1500, 5600) * .8, 1.2)
