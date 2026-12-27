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


# ---------------------------------------------------------------- 砂礫弾

@sound('saton.sarekidan.hiku', ja='砂に筋を引く', en='Five lines are raked in the sand', dist=32)
def _(k):
    s = .75
    t = T(s)
    teeth = grains(s, 1500 * env(s, (0, 0), (.05, 1), (.22, .7), (.42, 0), (s, 0)), 4600, 900, 3600, (.001, .005), (.2, 1), 5) * 1.5
    body = tvf(noise(s, 4602, .5), 350, np.interp(t, [0, .12, .4, s], [900, 2600, 1200, 600]), slope=12, res=5) * env(s, (0, 0), (.04, 1), (.22, .6), (.45, 0), (s, 0)) * 1.3
    return drive(teeth + body, 1.5)


@sound('saton.sarekidan.haneru', ja='礫が跳ね上がる', en='A pebble hops up', var=3, dist=32)
def _(k):
    s = .35
    f = (640, 760, 880)[k]
    return drive(modes(s, [f, f * 2.71, f * 4.4], [.05, .03, .016], [1, .6, .35], 4610 + k) + bp(noise(s, 4614 + k, .4), 500, 2600) * hit(s, .001, .03) * .8, 1.3)


@sound('saton.sarekidan.tobu', ja='礫が飛ぶ', en='A pebble flies', var=3, dist=32)
def _(k):
    s = .5
    air = whoosh(.34, 4620 + k, 300, 2400 + 250 * k, .25, .8, .35) * 1.3
    return drive(mix(s, (air, 0, 1), (thump(.3, 210, 90, .02, .05), 0, .9)), 1.4)


@sound('saton.sarekidan.ataru', ja='礫が当たって砂が弾ける', en='A pebble bursts into sand', var=3, dist=40)
def _(k):
    s = .8
    f = (430, 510, 470)[k]
    tick = modes(s, [f, f * 2.6, f * 4.1], [.045, .028, .015], [1, .7, .4], 4630 + k)
    puff = bp(noise(s, 4634 + k, .5), 260, 2400) * hit(s, .0008, .055) * 1.5
    return drive(tick + puff + thump(s, 170, 62, .03, .08) + sara(s, 4638 + k, 900 * np.exp(-T(s) / .16), 1400, 5400) * .7, 1.7)


# ---------------------------------------------------------------- 砂柏手

@sound('saton.kashiwade.haeru', ja='砂の両手が生える', en='Two hands of sand grow', dist=48)
def _(k):
    s = 1.5
    t = T(s)
    rise = tvf(noise(s, 4701, .6), 60, np.interp(t, [0, .4, .6, s], [260, 900, 500, 220]), slope=12, res=2) * env(s, (0, 0), (.08, .7), (.38, 1), (.5, .35), (1.2, 0), (s, 0)) * 1.6
    sand = sara(s, 4703, 1500 * env(s, (0, .1), (.3, 1), (.55, .5), (s, .05)), 1300, 5200) * .9
    stop = thump(.5, 95, 44, .05, .16) * 1.1
    return drive(mix(s, (rise + sand, 0, 1), (stop, .40, .9)), 1.6)


@sound('saton.kashiwade.pan', ja='大きな柏手', en='A giant hand clap', dist=72)
def _(k):
    s = 2.2
    t = T(s)
    # 掌の間の空気がつぶれる音: 立ち上がりの鋭い帯 + 掌の空洞の鳴り + 境内の返り
    crack = bp(noise(s, 4711, .2), 700, 5200) * hit(s, .0004, .016) * 3.2
    cup = modes(s, [410, 655, 930, 1380], [.045, .036, .026, .018], [1, .9, .6, .4], 4712) * 2.2
    body = bp(noise(s, 4713, .5), 180, 1500) * hit(s, .0008, .05) * 2.0
    low = thump(s, 130, 48, .03, .20) * 1.5
    back = np.zeros_like(t)
    for d, g in ((.085, .34), (.17, .20), (.27, .13), (.40, .08)):
        i = int(d * len(t) / s)
        back[i:] += lp(crack + cup + body, 2600)[:len(t) - i] * g
    sand = sara(s, 4715, 1400 * np.exp(-t / .5) * (t > .03), 1500, 6000) * .45
    return drive(crack + cup + body + low + back + sand, 1.7)


@sound('saton.kashiwade.kuzure', ja='砂の手が崩れる', en='The sand hands crumble', dist=40)
def _(k):
    s = 1.8
    t = T(s)
    fall = sara(s, 4721, 2600 * env(s, (0, 0), (.15, 1), (.7, .6), (1.5, .05), (s, 0)), 900, 4600) * 1.3
    low = tvf(noise(s, 4723, .6), 50, np.interp(t, [0, .3, s], [300, 420, 120]), slope=12, res=1.5) * env(s, (0, 0), (.2, 1), (.9, .4), (s, 0)) * .9
    return drive(fall + low, 1.5)


# ---------------------------------------------------------------- 流砂

@sound('saton.ryuusa.hajimari', ja='地面が渦を巻いて沈む', en='The ground swirls and sinks', dist=48)
def _(k):
    s = 1.8
    t = T(s)
    run = sara(s, 4801, 2200 * env(s, (0, 0), (.08, 1), (.35, .7), (1.3, .2), (s, 0)), 1200, 5400) * 1.0
    sink = tvf(noise(s, 4803, .6), 45, np.interp(t, [0, .25, .7, s], [160, 420, 260, 120]), slope=12, res=3) * env(s, (0, 0), (.25, .5), (.6, 1), (1.4, .3), (s, 0)) * 1.9
    return drive(run + sink, 1.7)


@sound('saton.ryuusa.nagare', ja='流砂が回る', en='Quicksand churns', loop=True, vol=.85)
def _(k):
    s = 3.6
    t = T(s)
    sw = 1 + .35 * np.sin(2 * np.pi * t * 1.4)
    x = sara(s, 4811, 1500 * sw, 900, 3800) * .8 + tvf(noise(s, 4813, .6), 60, 260 + 90 * np.sin(2 * np.pi * t * .7), slope=12, res=2) * .8 * sw
    return loop(drive(x, 1.3), .5)


@sound('saton.ryuusa.kamu', ja='大顎が噛み合わさる', en='Great jaws snap shut', var=3, dist=48)
def _(k):
    s = 1.0
    f = (250, 285, 228)[k]
    snap = modes(s, [f, f * 1.62, f * 2.9, f * 4.7], [.07, .045, .03, .018], [1, .9, .7, .5], 4821 + k) * 1.6
    crack = bp(noise(s, 4825 + k, .3), 500, 3600) * hit(s, .0005, .022) * 1.7
    return drive(snap + crack + thump(s, 120, 46, .03, .14) * 1.1 + sara(s, 4829 + k, 2400 * np.exp(-T(s) / .2), 1200, 5200) * .7, 1.8)


@sound('saton.ryuusa.nage', ja='砂をすくって浴びせる', en='Sand is flung', var=3, dist=40)
def _(k):
    s = .9
    w = whoosh(.6, 4841 + k, 200, 1700 + 200 * k, .3, .6, .4) * 1.2
    return drive(mix(s, (w, 0, 1), (sara(s, 4845 + k, 2400 * env(s, (0, 0), (.18, 1), (.6, .2), (s, 0)), 1400, 5600), 0, .8)), 1.4)


@sound('saton.ryuusa.hane', ja='薄羽蜉蝣が飛び立つ', en='A lacewing takes flight', dist=24, vol=.8)
def _(k):
    s = 3.2
    t = T(s)
    fl = 19 + 3 * np.sin(2 * np.pi * t * .8)
    beat = np.clip(np.sin(2 * np.pi * np.cumsum(fl) * (t[1] - t[0])), 0, 1) ** 2
    wing = bp(noise(s, 4851, .4), 700, 4200) * beat * env(s, (0, 0), (.45, 0), (.7, 1), (2.2, .5), (s, 0)) * 1.1
    glass = [(modes(1.2, [f, f * 2.76], [.35, .14], [1, .3], 4853 + i), .35 + .22 * i, .16) for i, f in enumerate((1568, 2093, 2637))]
    return drive(mix(s, (wing, 0, 1), *glass), 1.2)


# ---------------------------------------------------------------- 砂屏風

@sound('saton.byoubu.tatsu', ja='砂の屏風が立つ', en='A folding screen of sand rises', dist=32)
def _(k):
    s = 1.3
    x = [(sara(s, 4901, 1500 * env(s, (0, .2), (.4, 1), (.8, .2), (s, 0)), 1500, 5600), 0, .8)]
    for i in range(6):
        x.append((modes(.22, [330 + 34 * i, 720 + 60 * i, 1270 + 90 * i], [.05, .03, .018], [1, .6, .35], 4903 + i), .06 + .068 * i, .85))
        x.append((bp(noise(.2, 4911 + i, .5), 300, 1800) * hit(.2, .004, .05), .05 + .068 * i, .6))
    return drive(mix(s, *x), 1.4)


@sound('saton.byoubu.mawaru', ja='屏風が立ち回る', en='The screen slides around', var=3, dist=24, vol=.8)
def _(k):
    s = .7
    return drive(sara(s, 4921 + k, 2000 * env(s, (0, 0), (.15, 1), (.4, .5), (s, 0)), 1100, 4200) * .9 + whoosh(s, 4925 + k, 200, 1100, .3, .5, .5) * .6, 1.2)


@sound('saton.byoubu.ukeru', ja='砂の絵が受け止める', en='The painted sand takes the blow', var=3, dist=40)
def _(k):
    s = .9
    dull = thump(s, 165 - 8 * k, 58, .02, .11) * 1.3 + bp(noise(s, 4931 + k, .5), 180, 1300) * hit(s, .001, .06) * 1.5
    return drive(dull + sara(s, 4935 + k, 2600 * np.exp(-T(s) / .22), 1200, 5000) * .8, 1.6)


@sound('saton.byoubu.taosu', ja='屏風が倒れて波になる', en='The screen topples into a wave', dist=48)
def _(k):
    s = 1.9
    t = T(s)
    batan = bp(noise(.4, 4941, .5), 140, 1700) * hit(.4, .001, .06) * 1.8 + modes(.4, [210, 480, 910], [.08, .05, .03], [1, .7, .4], 4943)
    wave = tvf(noise(s, 4945, .5), 90, np.interp(t, [0, .35, .7, s], [300, 900, 1500, 300]), slope=12, res=2) * env(s, (0, 0), (.35, .3), (.6, 1), (1.3, .4), (s, 0)) * 1.4
    return drive(mix(s, (whoosh(.45, 4947, 160, 900, .2, .7, .5), 0, .7), (batan, .34, 1), (thump(.8, 110, 40, .04, .2), .34, 1), (wave, 0, 1), (sara(s, 4949, 2400 * env(s, (0, 0), (.4, 1), (1.2, .4), (s, 0)), 1300, 5600), 0, .8)), 1.7)


@sound('saton.byoubu.kuzure', ja='屏風が砂に還る', en='The screen returns to sand', dist=32)
def _(k):
    s = 1.4
    return drive(sara(s, 4951, 2400 * env(s, (0, 0), (.12, 1), (.6, .5), (s, 0)), 1000, 4800) * 1.2, 1.3)


# ---------------------------------------------------------------- 砂帆

@sound('saton.sunaho.tatsu', ja='砂の舟が持ち上がる', en='A boat of sand heaves up', dist=40)
def _(k):
    s = 2.0
    up = sara(s, 5001, 2200 * env(s, (0, .3), (.35, 1), (.8, .4), (s, 0)), 1000, 4600)
    ki = mix(s, *((modes(.30, [240 - 12 * i, 520 - 20 * i, 1130], [.09, .05, .02], [1, .6, .25], 5003 + i) * .5, .30 + .07 * i, 1) for i in range(3)))
    ho = bp(noise(.5, 5011, .5), 170, 1500) * hit(.5, .012, .09) * 1.9
    return drive(mix(s, (up, 0, .9), (ki, 0, .8), (thump(.7, 130, 50, .03, .16), .40, .9), (ho, .62, 1.0), (bp(noise(.3, 5013, .5), 300, 2400) * hit(.3, .004, .05), .78, .8)), 1.6)


@sound('saton.sunaho.hashiru', ja='舟が砂を切って走る', en='The boat cuts through the sand', loop=True, vol=.8)
def _(k):
    s = 4.0
    t = T(s)
    fu = 1 + .22 * np.sin(2 * np.pi * t * .75) + .10 * np.sin(2 * np.pi * t * 2.25)
    x = sara(s, 5021, 2100 * fu, 1200, 5200) * .75 + tvf(noise(s, 5023, .55), 120, 520 + 160 * np.sin(2 * np.pi * t * .5), slope=12, res=1.5) * .85 * fu
    return loop(drive(x, 1.25), .5)


@sound('saton.sunaho.nami', ja='船べりから砂の波が立つ', en='A wave of sand rises from the hull', var=3, dist=40, vol=.9)
def _(k):
    s = 1.1
    t = T(s)
    body = tvf(noise(s, 5031 + k, .5), 140, np.interp(t, [0, .18, .5, s], [380, 1700 - 120 * k, 1100, 420]), slope=12, res=2) * env(s, (0, 0), (.10, 1), (.4, .5), (s, 0)) * 1.4
    return drive(body + sara(s, 5035 + k, 2600 * env(s, (0, 0), (.14, 1), (.6, .35), (s, 0)), 1400, 6000) * .8, 1.4)


@sound('saton.sunaho.nageru', ja='砂の錨を振って投げる', en='A sand anchor is swung and thrown', dist=32)
def _(k):
    s = .8
    return drive(mix(s, (whoosh(.26, 5041, 260, 1300, .5, .9, .5), 0, .7), (whoosh(.4, 5043, 220, 1700, .4, .8, .5), .20, 1)), 1.4)


@sound('saton.sunaho.kakaru', ja='錨が食いこみ、縄が張る', en='The anchor bites and the rope snaps taut', dist=48)
def _(k):
    s = 1.4
    t = T(s)
    kui = thump(s, 150, 50, .02, .13) * 1.3 + bp(noise(s, 5051, .5), 240, 1900) * hit(s, .001, .05) * 1.6
    haru = np.sin(2 * np.pi * np.cumsum(np.interp(t, [0, .06, .4, s], [150, 235, 205, 195])) / SR) * hit(s, .01, .22) * .7
    kishi = modes(s, [310, 655, 1240], [.12, .07, .04], [1, .6, .3], 5053) * .6
    return drive(mix(s, (kui, 0, 1), (haru, .09, 1), (kishi, .10, 1), (sara(s, 5055, 2200 * np.exp(-t / .3), 1100, 4800), 0, .8)), 1.7)


@sound('saton.sunaho.kaze', ja='帆が風をはらんで弾ける', en='The sail cracks full of wind', dist=48)
def _(k):
    s = 1.8
    t = T(s)
    pan = bp(noise(.4, 5061, .5), 180, 2200) * hit(.4, .002, .05) * 2.0 + thump(.4, 170, 60, .02, .12)
    go = tvf(noise(s, 5063, .5), 130, np.interp(t, [0, .2, .6, s], [300, 1500, 900, 300]), slope=12, res=2) * env(s, (0, 0), (.16, 1), (.7, .4), (s, 0)) * 1.4
    return drive(mix(s, (whoosh(.3, 5065, 200, 900, .7, .9, .5), 0, .6), (pan, .22, 1), (go, .16, 1), (sara(s, 5067, 1500 * env(s, (0, 0), (.3, 1), (1.0, .3), (s, 0)), 1500, 6000), 0, .6)), 1.6)


@sound('saton.sunaho.ataru', ja='舳先が撥ねる', en='The prow rams', var=3, dist=40)
def _(k):
    s = .7
    return drive(thump(s, 180 - 10 * k, 60, .02, .11) * .7 + modes(s, [260 + 14 * k, 570, 1180], [.06, .04, .02], [1, .6, .3], 5071 + k) * .9 + bp(noise(s, 5075 + k, .5), 320, 2600) * hit(s, .001, .07) * 2.6 + sara(s, 5077 + k, 2200 * np.exp(-T(s) / .2), 1300, 5200) * .7, 1.9)


@sound('saton.sunaho.kuzure', ja='舟が砂に還る', en='The boat crumbles to sand', dist=32)
def _(k):
    s = 1.7
    return drive(sara(s, 5081, 2700 * env(s, (0, 0), (.15, 1), (.7, .5), (s, 0)), 900, 4600) * 1.2 + mix(s, (thump(.6, 95, 38, .04, .18), .22, .7)), 1.35)


# ---------------------------------------------------------------- 磁界

def satetsu(s, seed, rate, lo=2200, hi=7600):
    """砂鉄が鳴る: 砂より細かく、金けのある粒"""
    return sara(s, seed, rate, lo, hi) * .8 + bp(noise(s, seed + 1, .3), 2600, 6800) * .10


@sound('saton.jikai.suwaru', ja='方位盤が据わる', en='A great compass settles into the ground', dist=40)
def _(k):
    s = 2.4
    t = T(s)
    don = thump(1.2, 120, 44, .03, .22) * 1.2 + bp(noise(1.2, 5101, .5), 160, 1100) * hit(1.2, .002, .09) * 1.4
    kane = modes(1.9, [196, 391, 588, 1046, 1571], [.55, .40, .28, .16, .10], [1, .7, .5, .3, .2], 5103) * .8
    hari = np.sin(2 * np.pi * np.cumsum(620 + 90 * np.sin(2 * np.pi * t * 9) * np.exp(-t / .9)) / SR) * env(s, (0, 0), (.5, 0), (.62, .5), (1.4, .14), (s, 0)) * .30
    return drive(mix(s, (don, .10, 1), (kane, .12, .8), (hari, 0, 1), (satetsu(s, 5105, 1300 * env(s, (0, 0), (.3, .5), (1.0, 1), (s, 0))), 0, .7)), 1.5)


@sound('saton.jikai.unari', ja='磁界がうなる', en='The magnetic field hums', loop=True, vol=.8)
def _(k):
    s = 4.0
    t = T(s)
    um = sum(a * np.sin(2 * np.pi * f * t + p) for f, a, p in ((110, .55, 0), (110.5, .5, 1), (220, .42, .4), (330.5, .22, 2), (440, .20, 1.1), (661, .10, .3))) * (.72 + .28 * np.sin(2 * np.pi * t * 1.5))
    jiri = satetsu(s, 5111, 1500 * (1 + .55 * np.sin(2 * np.pi * t * 1.5 + 1)))
    return loop(drive(um * .55 + jiri * .75, 1.35), .5)


@sound('saton.jikai.hiku', ja='鉄が吸いつく', en='Iron clings on', var=3, dist=32, vol=.8)
def _(k):
    s = .55
    return drive(modes(s, [620 + 70 * k, 1410 + 120 * k, 2350, 3480], [.07, .05, .035, .02], [1, .7, .5, .3], 5121 + k) * 1.1 + bp(noise(s, 5125 + k, .5), 400, 2600) * hit(s, .001, .025) * 1.2 + satetsu(s, 5127 + k, 1400 * np.exp(-T(s) / .12)) * .7, 1.5)


@sound('saton.jikai.gyaku', ja='磁極がひっくり返る', en='The poles reverse', dist=40)
def _(k):
    s = 1.1
    t = T(s)
    f = np.interp(t, [0, .10, .22, .5, s], [420, 170, 560, 300, 240])
    w = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(s, (0, 0), (.02, 1), (.30, .7), (s, 0)) * .8 + np.sin(2 * np.pi * np.cumsum(f * 2.01) / SR) * env(s, (0, 0), (.02, .5), (.3, .3), (s, 0)) * .5
    return drive(mix(s, (w, 0, 1), (thump(.6, 160, 56, .02, .12), .08, 1), (satetsu(s, 5131, 2600 * env(s, (0, 0), (.12, 1), (.5, .3), (s, 0))), 0, 1)), 1.6)


@sound('saton.jikai.hanatsu', ja='鉄の塊を撃ち出す', en='The iron mass is hurled', dist=48)
def _(k):
    s = 1.3
    t = T(s)
    tame = np.sin(2 * np.pi * np.cumsum(np.interp(t, [0, .24, .27, s], [130, 420, 180, 90])) / SR) * env(s, (0, .1), (.22, 1), (.30, .5), (.7, 0), (s, 0)) * .8
    return drive(mix(s, (tame, 0, 1), (thump(.7, 170, 48, .03, .15), .25, 1.2), (whoosh(.7, 5141, 240, 1700, .25, .8, .5), .22, 1), (satetsu(s, 5143, 2600 * env(s, (0, .2), (.26, 1), (.7, .3), (s, 0))), 0, .9)), 1.6)


@sound('saton.jikai.kiku', ja='鉄の棘が咲く', en='Iron spikes burst into bloom', dist=64)
def _(k):
    s = 2.2
    t = T(s)
    don = thump(1.0, 140, 42, .03, .20) * 1.3 + bp(noise(1.0, 5151, .5), 180, 1500) * hit(1.0, .001, .08) * 1.6
    toge = [(modes(.7, [700 + 97 * i, 1530 + 160 * i, 2700 + 130 * i], [.16, .10, .05], [1, .6, .35], 5153 + i), .012 * i, .34) for i in range(9)]
    return drive(mix(s, (don, 0, 1), *toge, (satetsu(s, 5165, 2400 * env(s, (0, 1), (.3, .2), (1.0, .8), (s, 0))), 0, .8)), 1.7)


# ---------------------------------------------------------------- 黒鉄の撒菱雨

@sound('saton.makibishi.uzu', ja='砂鉄が渦を巻いて昇る', en='Iron sand whirls skyward', dist=64)
def _(k):
    s = 2.0
    t = T(s)
    w = tvf(noise(s, 5201, .5), np.interp(t, [0, .8, s], [140, 260, 200]), np.interp(t, [0, .5, 1.1, s], [500, 1500, 1900, 500]) * (1 + .22 * np.sin(2 * np.pi * t * 5.5)), slope=12, res=2) * env(s, (0, 0), (.35, .8), (1.0, 1), (s, 0)) * 1.3
    return drive(w + satetsu(s, 5203, 2600 * env(s, (0, .2), (.6, 1), (1.2, .8), (s, 0))) * .9, 1.4)


@sound('saton.makibishi.iru', ja='鉄が鋳上がる', en='Iron is cast in the air', dist=64)
def _(k):
    s = 1.9
    t = T(s)
    ju = bp(noise(s, 5211, .3), 1400, 5200) * env(s, (0, 0), (.05, .9), (.5, .35), (s, 0)) * (.7 + .3 * noise(s, 5213, 1.2)) * .9
    kane = modes(s, [262, 523, 741, 1240, 1980], [.60, .42, .26, .16, .10], [1, .7, .55, .35, .2], 5215)
    return drive(mix(s, (ju, 0, 1), (kane, .06, .9), (thump(.6, 150, 60, .02, .12), .05, .9)), 1.5)


@sound('saton.makibishi.ochiru', ja='大撒菱が落ちてくる', en='The great caltrop falls', dist=64)
def _(k):
    s = .9
    t = T(s)
    f = np.interp(t, [0, .6, s], [330, 520, 760])
    return drive(whoosh(s, 5221, 200, 1500, .78, 1, .5) * 1.2 + np.sin(2 * np.pi * np.cumsum(f * (1 + .02 * np.sin(2 * np.pi * t * 11))) / SR) * env(s, (0, 0), (.6, .30), (.72, .35), (s, 0)) * .8, 1.4)


@sound('saton.makibishi.sasaru', ja='割れて、千の撒菱が散る', en='It shatters into a thousand caltrops', dist=80)
def _(k):
    s = 2.8
    r = np.random.default_rng(5231)
    don = thump(1.2, 130, 38, .03, .26) * 1.5 + bp(noise(1.2, 5233, .5), 160, 1500) * hit(1.2, .001, .10) * 1.7
    wareru = modes(1.0, [330, 760, 1490, 2600], [.20, .14, .09, .05], [1, .8, .6, .4], 5235)
    ko = [(modes(.28, [1150 * q, 2480 * q, 3900 * q], [.045, .03, .02], [1, .6, .35], 5240 + i), .10 + 1.5 * r.random() ** 1.7, .10 + .26 * r.random()) for i, q in enumerate(r.uniform(.75, 1.5, 46))]
    return drive(mix(s, (don, 0, 1), (wareru, .01, 1), *ko, (satetsu(s, 5237, 2200 * env(s, (0, 1), (.5, .5), (1.4, .2), (s, 0))), 0, .7)), 1.7)


@sound('saton.makibishi.fumu', ja='撒菱を踏む', en='A caltrop bites underfoot', var=3, dist=20, vol=.8)
def _(k):
    s = .4
    return drive(modes(s, [980 + 110 * k, 2150, 3300], [.05, .03, .02], [1, .6, .3], 5291 + k) + bp(noise(s, 5295 + k, .5), 350, 2200) * hit(s, .001, .03) * 1.5, 1.5)


# ---------------------------------------------------------------- 玻璃の原・一音

GLASS = np.array([1, 2.32, 4.25, 6.63, 9.38])                             # 薄い器の縁の倍音


def hari(s, f, seed, tau=.5, bright=1.0):
    """硝子を触れ合わせた音。澄んで、頭に小さな固い点"""
    r = np.random.default_rng(seed)
    a = np.array([1, .46, .26, .13, .06]) * np.array([1, bright, bright, bright, bright])
    x = modes(s, f * GLASS * (1 + r.uniform(-.004, .004, 5)), tau * np.array([1, .62, .36, .2, .12]), a, seed)
    x += modes(s, [f * 1.0035], [tau * .9], [.5], seed + 1)                # わずかなうなり
    return x + bp(noise(s, seed + 2, .1), 3000, 9000) * hit(s, .0004, .004) * .35


@sound('saton.hari.noboru', ja='黒い砂鉄が空へ昇る', en='Iron sand climbs into the sky', dist=90)
def _(k):
    s = 1.9
    t = T(s)
    rise = zaa(s, 5000, np.interp(t, [0, 1.1, s], [600, 3200, 1500]), 1.1) * env(s, (0, 0), (.10, .8), (.9, 1), (1.3, .3), (s, 0))
    hum = bp(saw(glide(s, 62, 124, .8), s, 5003), 90, 620) * wobble(s, 17, .5, 5004) * env(s, (0, 0), (.3, .6), (1.1, 1), (s, 0)) * .5  # 磁石のうなり
    return drive(rise + hum + sara(s, 5005, 800 * np.exp(-t / .9), 1300, 5200) * .7 + np.pad(odaiko(0), (0, n(s)))[:n(s)] * .8, 1.6)


@sound('saton.hari.hiraku', ja='大鏡が一枚ずつ開く', en='The great mirror opens, plate by plate', dist=110)
def _(k):
    s = 2.6
    # 重い鉄の扇が次々に開いて噛み合う。最後に面全体が低く鳴る
    plates = mix(s, *[(metal(.9, (131, 147, 165, 175, 196, 220, 233, 262)[i], 5010 + i, .22, .6, 8) + smack(.9, 5020 + i, 500, 2600, .012, 2) * .6, .05 + .042 * i * (2.4 - .10 * i), .34 + .04 * i) for i in range(8)])
    outer = mix(s, *[(metal(.6, 392 + 26 * (i * 5 % 9), 5030 + i, .12, .6, 6), .32 + .050 * i, .20) for i in range(16)])
    air = whoosh(1.2, 5048, 110, 900, .5, .9, .5) * 1.2
    gong = later(metal(1.5, 98, 5050, .9, .7, 10), 1.08)[:n(s)] * .9
    return reverb(drive(mix(s, (plates, 0, 1), (outer, 0, 1), (air, 0, 1), (gong, 0, 1)), 1.5), 1.6, .18, hi=4500)


@sound('saton.hari.atsume', ja='光が一点に集まる', en='Light gathers to a point', dist=90)
def _(k):
    s = .56
    t = T(s)
    # 硝子の縁を撫でる音が、細く高く絞られて、針の前でふっと消える
    f = np.interp(t, [0, .46, s], [440, 1318.5, 1318.5])
    e = env(s, (0, 0), (.18, .5), (.44, 1), (.50, 0), (s, 0), curve=1.5)
    return (sine(f) + .35 * sine(f * 2.01) + .12 * sine(f * 3.02)) * e * .5 + bp(noise(s, 5060, .4), 300, 2400) * e * .30


@sound('saton.hari.hari', ja='光の針が砂を焼いて走る', en='A needle of light races through the sand', dist=128, dens=2.4)
def _(k):
    s = 3.0
    t = T(s)
    stab = drive(thump(s, 210, 42, .05, .26) * 1.6 + bp(noise(s, 5070, .4), 700, 5200) * hit(s, .0006, .05) * 1.5, 2.0)
    run = env(s, (0, 0), (.05, .9), (.5, .7), (2.1, 1), (2.35, .1), (s, 0))
    burn = tvf(noise(s, 5071, .4), 380, np.interp(t, [0, .1, 1.0, 2.2, s], [4800, 2600, 3000, 4400, 900]), slope=11, res=4) * run * wobble(s, 37, .55, 5072) * .9
    spit = grains(s, np.interp(t, [0, 2.2, 2.4, s], [90, 170, 10, 0]), 5073, 900, 5200, (.001, .008), (.15, 1), 4) * .8
    low = sine(np.interp(t, [0, 2.2, s], [73.4, 110, 98])) * run * wobble(s, 9, .35, 5074) * .5
    return drive(stab + burn + spit + low, 1.6)


@sound('saton.hari.mebuku', ja='硝子の草木が芽吹く', en='Glass grass and trees spring up', dist=110, dens=2.6)
def _(k):
    s = 3.4
    pent = (587.3, 659.3, 784, 880, 987.8, 1174.7, 1318.5, 1568)
    r = np.random.default_rng(5080)
    ping = mix(s, *[(hari(.9, pent[min(7, int(r.integers(0, 3) + i / 9))] * (1, 1, 2)[i % 3], 5081 + i, .20 + .15 * r.random(), .8), .04 + 2.2 * (i / 44) ** .8, .10 + .13 * r.random()) for i in range(44)])
    # 飴のように伸びる時の、細い軋み
    pull = bp(saw(np.interp(T(s), [0, 1.2, 2.4, s], [196, 330, 440, 440]) * (1 + .03 * wobble(s, 8, 1, 5130)), s, 5131), 700, 3000) * wobble(s, 29, .9, 5132) * env(s, (0, 0), (.4, .6), (2.0, .8), (2.5, 0), (s, 0)) * .16
    trunk = mix(s, *[(modes(1.0, 147 * GLASS[:4] * (1 + .12 * i), [.35, .2, .12, .06], [1, .5, .3, .2], 5134 + i), .30 + .36 * i, .5) for i in range(5)])
    return reverb(ping + pull + trunk * .7, 1.7, .22, lo=300, hi=7500)


@sound('saton.hari.yuuhi', ja='鏡の日が沈む', en='The mirror sinks like the sun', dist=110)
def _(k):
    s = 4.2
    # 低い弦と笙のような重なり。ゆっくり入って、そのまま薄れる
    e = env(s, (0, 0), (.7, .8), (1.6, 1), (s, 0))
    pad = sum(lp(saw(f * (1 + d), s, 5150 + i), 900) * a for i, (f, a, d) in enumerate(((73.4, .5, 0), (110, .36, .001), (146.8, .30, -.001), (220, .2, .002), (246.9, .15, -.002), (329.6, .10, .001))))
    note = mix(s, (koto_note(587.3, 2.4), .35, .5), (koto_note(440, 2.4), .95, .42), (koto_note(493.9, 2.2), 1.5, .40), (koto_note(329.6, 2.0), 2.1, .42))
    return reverb(pad * e * .55 + note, 2.0, .24, hi=5000)


@sound('saton.hari.sayasaya', ja='硝子の草が触れ合う', en='Glass leaves brush together', dist=70, dens=2.2)
def _(k):
    s = 3.6
    r = np.random.default_rng(5170)
    kaze = env(s, (0, 0), (.6, 1), (1.3, .3), (2.2, .9), (3.0, .2), (s, 0))
    pent = (1174.7, 1318.5, 1568, 1760, 1975.5, 2349)
    x = np.zeros(n(s))
    for i in range(46):
        at = r.uniform(.05, s - .7)
        x += mix(s, (hari(.5, pent[int(r.integers(0, 6))] * r.uniform(.995, 1.005), 5171 + i, .10 + .12 * r.random(), .6), at, .16 * kaze[int(at * len(kaze) / s)] * r.uniform(.4, 1)))
    return reverb(x + bp(noise(s, 5230, .4), 1800, 5200) * kaze * .10, 1.5, .25, lo=500, hi=8000)


@sound('saton.hari.oru', ja='硝子の花を一輪折る', en='One glass flower is snapped off', dist=40)
def _(k):
    s = 1.2
    snap = bp(noise(s, 5240, .1), 2600, 9000) * hit(s, .0004, .010) * 1.1 + smack(s, 5241, 900, 4200, .006, 2) * .7
    return reverb(snap + hari(s, 1568, 5242, .22) * .5 + mix(s, (hari(.5, 2093, 5243, .08), .05, .25), (hari(.5, 1760, 5244, .07), .10, .18)), .9, .2, lo=400, hi=8000)


@sound('saton.hari.rin', ja='硝子の花が、ひとつ鳴る', en='The glass flower rings, once', dist=128)
def _(k):
    s = 5.0
    # たった一つの音。指の爪の小さな固さ、長い余韻、わずかなうなり
    x = hari(s, 1174.7, 5250, 1.7, .9) * .9 + modes(s, [587.35, 2349.4 * 1.002], [1.3, .9], [.30, .16], 5253)
    tick = bp(noise(s, 5254, .1), 1800, 6500) * hit(s, .0004, .006) * .7
    return reverb(x + tick, 3.2, .34, lo=350, hi=8500, pre=.03)


@sound('saton.hari.kudakeru', ja='硝子の原が砕けていく', en='The fields of glass break in a wave', dist=128, dens=3.2)
def _(k):
    s = 4.0
    t = T(s)
    # 近くから遠くへ走る割れ。初めは一枚、すぐに何千枚
    rate = np.interp(t, [0, .05, .5, 1.1, 1.6, 2.6, s], [20, 260, 900, 1150, 420, 120, 0])
    break_ = lp(grains(s, rate, 5260, 1300, 5600, (.003, .034), (.12, 1), 7) * 1.5, 7000)
    body = tvf(noise(s, 5261, .3), 900, np.interp(t, [0, .1, 1.1, s], [2600, 4600, 3800, 1300]), slope=13, res=2) * env(s, (0, 0), (.05, .5), (.9, 1), (1.4, .45), (2.4, .08), (s, 0)) * .55
    big = mix(s, *[(modes(1.1, (165, 196, 147, 220, 175, 131)[i] * GLASS[:4], [.16, .10, .06, .04], [1, .7, .5, .4], 5262 + i) + bp(noise(1.1, 5270 + i, .3), 800, 5200) * hit(1.1, .0006, .05) * 1.4, .16 + .17 * i, .8 - .06 * i) for i in range(6)])  # 木が折れる
    low = drive(thump(s, 96, 38, .09, .30) * 1.0, 1.5)
    r = np.random.default_rng(5280)
    tail = mix(s, *[(hari(.7, (1174.7, 1318.5, 1568, 1760, 2093, 2349)[int(r.integers(0, 6))], 5281 + i, .10 + .2 * r.random()), .5 + 2.6 * r.random() ** 1.3, .12) for i in range(34)])
    return reverb(drive(break_ + body + big + low, 1.4) + tail, 2.0, .2, lo=250, hi=8000)


@sound('saton.hari.ame', ja='光の粒が降る', en='Grains of light rain down', dist=90, dens=2.2)
def _(k):
    s = 3.6
    r = np.random.default_rng(5320)
    pent = (1174.7, 1318.5, 1568, 1760, 1975.5, 2349, 2637)
    x = mix(s, *[(hari(.6, pent[int(r.integers(0, 7))], 5321 + i, .07 + .16 * r.random(), .7), (s - .7) * r.random() ** 1.4, .13 * r.uniform(.4, 1)) for i in range(58)])
    return reverb(x + sara(s, 5390, 420 * np.exp(-T(s) / 1.4), 2600, 7600) * .28, 2.0, .28, lo=500, hi=8500)


@sound('saton.hari.hiza', ja='足が硝子に固まる', en='Feet are caught in glass', dist=48)
def _(k):
    s = 1.3
    t = T(s)
    hiss = tvf(noise(s, 5400, .3), 600, np.interp(t, [0, .3, s], [4600, 2200, 900]), slope=10) * env(s, (0, 0), (.02, 1), (.3, .4), (.8, 0), (s, 0)) * .8
    set_ = mix(s, *[(hari(.6, (392, 494, 587, 740, 880)[i], 5401 + i, .12, 1.0) + smack(.6, 5407 + i, 1200, 5200, .004, 2) * .4, .12 + .07 * i, .4) for i in range(5)])
    return drive(hiss + set_, 1.3)


@sound('saton.hari.kakera', ja='硝子の花が鳴る', en='A glass flower chimes', var=3, dist=24)
def _(k):
    return reverb(hari(1.8, (1174.7, 1318.5, 1568)[k], 5420 + 3 * k, .55), 1.4, .25, lo=400, hi=8500)


@sound('saton.hari.wareru', ja='大鏡が割れる', en='The great mirror shatters', dist=128)
def _(k):
    s = 3.2
    crack = bp(noise(s, 5430, .2), 900, 5200) * hit(s, .0006, .05) * 1.6 + drive(sine(glide(s, 140, 40, .12)) * hit(s, .001, .4) * 1.4, 1.8)
    plates = mix(s, *[(metal(1.6, (131, 165, 196, 98, 220, 147, 262, 175)[i], 5431 + i, .30, .8, 8), .02 + .055 * i, .5 - .04 * i) for i in range(8)])
    bits = lp(grains(s, np.interp(T(s), [0, .05, .4, 1.6, s], [40, 700, 380, 60, 0]), 5440, 1200, 5000, (.004, .04), (.15, 1), 7), 6500) * 1.1
    return reverb(drive(crack + plates + bits, 1.5), 1.9, .2, hi=5000)


# ---------------------------------------------------------------- 釣鐘落とし
# 大釣鐘の部分音。下の二本は、わずかに狂った双子で「うなり」を作る
KANE = np.array([1, 1.012, 1.98, 2.02, 2.74, 3.66, 4.71, 5.88, 7.2, 8.7])


def ookane(s, f, seed, ring=1.0, bright=.6, muffle=None):
    """f=いちばん低い音。ring=余韻の長さ bright=当たりの固さ"""
    tau = np.array([2.6, 2.5, 1.7, 1.5, .85, .55, .34, .22, .14, .09]) * ring
    amp = np.array([1, .82, .62, .5, .42, .34, .30 * bright, .28 * bright, .24 * bright, .2 * bright])
    x = modes(s, f * KANE, tau, amp, seed) * .8
    x = x + drive(sine(glide(s, f * 1.7, f * .55, .05)) * hit(s, .001, .16), 1.6) * .8 + bp(noise(s, seed + 1, .4), 180, 1600) * hit(s, .0008, .022) * 1.2 * bright
    return x if muffle is None else lp(x, muffle)


def kishimi(s, seed, f0, f1, rate):
    """太い綱と木が軋む: 粘って滑る摩擦"""
    t = T(s)
    r = np.interp(t, np.linspace(0, s, len(rate)), rate)
    ph = np.cumsum(r) / SR
    pulse = np.exp(-((ph % 1) * 9))
    f = np.interp(t, [0, s], [f0, f1]) * (1 + .05 * np.sin(2 * np.pi * 2.3 * t))
    w = sine(f) * .5 + sine(f * 2.04) * .35 + sine(f * 3.4) * .2
    return (w * pulse + bp(noise(s, seed, .3), 380, 1900) * pulse * .7) * np.clip(r / 40, 0, 1)


@sound('saton.kane.katamaru', ja='砂鉄が大鐘に固まる', en='Iron sand hardens into a great bell', dist=90)
def _(k):
    s = 1.5
    t = T(s)
    swirl = zaa(s, 5500, np.interp(t, [0, .5, s], [900, 2300, 700]), .8) * env(s, (0, .1), (.25, .8), (.55, 1), (.75, .25), (s, 0))
    clicks = mix(s, *[(metal(.5, (196, 233, 262, 294, 330, 175)[i % 6] * (1 + .01 * i), 5510 + i, .07, .7, 6) * .5, .10 + .045 * i, .25 + .02 * i) for i in range(12)])
    return drive(swirl + clicks + later(ookane(s - .62, 98, 5531, .20, .4), .62)[:n(s)] * .5, 1.4)


@sound('saton.kane.tsuna', ja='綱が切れる', en='The rope is cut', dist=70)
def _(k):
    s = 1.0
    snap = bp(noise(s, 5540, .2), 500, 5200) * hit(s, .0004, .016) * 1.5 + pluck(82, s, .985, .7, .2, 5541, .3) * 1.1
    whip = tvf(noise(.55, 5542, .3), 300, np.interp(T(.55), [0, .16, .55], [900, 3600, 700]), slope=12, res=3) * swell(.55, .3) * .9
    fall = later(tvf(noise(.7, 5543, .6), 60, np.interp(T(.7), [0, .24, .7], [260, 900, 200]), slope=12) * env(.7, (0, .2), (.22, 1), (.26, 0), (.7, 0)), .06)
    return drive(mix(s, (snap, 0, 1), (whip, .02, .8), (fall, 0, 1.0)), 1.5)


@sound('saton.kane.ochiru', ja='大鐘がかぶさる', en='The great bell comes down', dist=128)
def _(k):
    s = 4.2
    # 地面に口を塞がれるので、余韻は短く重い
    slam = drive(sine(glide(s, 92, 30, .10)) * hit(s, .001, .42) * 1.5, 1.8) + bp(noise(s, 5550, .6), 120, 1900) * hit(s, .001, .10) * 1.3
    earth = lp(grains(s, np.interp(T(s), [0, .05, .7, 1.8, s], [60, 700, 220, 20, 0]), 5552, 300, 2600, (.004, .03), (.1, .9), 5), 3000) * .8
    return reverb(drive(slam + ookane(s, 73.4, 5554, .55, .8) * .95 + earth, 1.6), 2.2, .24, lo=90, hi=4200)


@sound('saton.kane.tataku', ja='鐘の中から叩く音', en='Knocking from inside the bell', var=2, dist=48)
def _(k):
    s = 1.3
    a = mix(s, *[(ookane(.9, 146.8 + 4 * k, 5560 + 7 * k + i, .16, .5, 900) * .9 + thump(.9, 150, 90, .02, .06) * .7, t, v) for i, (t, v) in enumerate(((0, .8), (.17 - .02 * k, .6), (.36, 1)))])
    return reverb(a, 1.0, .35, lo=100, hi=1500)


@sound('saton.kane.kishimu', ja='撞木の綱が軋む', en='The striking log creaks on its ropes', dist=70)
def _(k):
    s = 1.5
    x = kishimi(s, 5580, 210, 330, [10, 34, 46, 60, 30, 4]) * env(s, (0, 0), (.1, .7), (.8, 1), (1.2, .5), (s, 0)) * 1.4
    return reverb(drive(x + bp(noise(s, 5581, .7), 120, 600) * swell(s, .6) * .3, 1.5), .9, .2, lo=120, hi=3800)


def tsuki(s, f, seed, bright, weight):
    ki = modes(s, f * np.array([2.6, 4.1, 6.3]), [.05, .03, .02], [1, .6, .3], seed + 3) + smack(s, seed + 4, 300, 2400, .010, 2) * .9   # 丸太の木口
    low = drive(sine(glide(s, 84, 34, .10)) * hit(s, .001, .30 + .2 * weight), 1.7) * (.7 + .6 * weight)
    return ki * .8 + low + ookane(s, f, seed, 1.0, bright) * 1.15


@sound('saton.kane.tsuku1', ja='一撞き', en='First strike of the bell', dist=128)
def _(k):
    s = 3.4
    return reverb(drive(tsuki(s, 82.4, 5600, .5, .3), 1.35), 2.6, .26, lo=80, hi=4200)


@sound('saton.kane.tsuku2', ja='二撞き', en='Second strike of the bell', dist=128)
def _(k):
    s = 3.8
    t = T(s)
    q = lp(grains(s, np.interp(t, [0, .1, .9, 2, s], [40, 380, 200, 20, 0]), 5612, 260, 2400, (.004, .03), (.1, .8), 5), 2800) * .7       # 地面が踊る
    return reverb(drive(tsuki(s, 73.4, 5610, .8, .8) + q, 1.55), 2.6, .26, lo=70, hi=4600)


@sound('saton.kane.tsuku3', ja='三撞き。鐘が割れる', en='Third strike. The bell breaks', dist=128, dens=2.6)
def _(k):
    s = 5.0
    t = T(s)
    crack = bp(noise(s, 5620, .2), 700, 5200) * hit(s, .0006, .07) * 1.5 + drive(sine(glide(s, 120, 28, .16)) * hit(s, .001, .7) * 1.6, 2.0)
    # 鳴りかけた鐘が、割れて音を失う: 高さが崩れていく
    f = 82.4 * np.interp(t, [0, .10, .5, s], [1.06, 1.0, .82, .70])
    dying = sum(sine(f * q) * np.exp(-t / d) * a for q, d, a in ((1, .7, 1), (1.98, .5, .7), (2.76, .34, .6), (3.71, .25, .5), (4.9, .18, .4)))
    plates = mix(s, *[(metal(1.8, (98, 131, 147, 110, 175, 165, 196, 123, 220)[i], 5630 + i, .34, .85, 9), .03 + .10 * i + .02 * (i % 3), .55 - .035 * i) for i in range(9)])
    sand = zaa(s, 5650, np.interp(t, [0, .4, 1.4, 2.8, s], [2600, 3000, 1900, 700, 300]), .8) * env(s, (0, 0), (.15, .7), (1.0, .8), (2.6, .2), (s, 0))
    return reverb(drive(crack + dying * .9 + plates + sand, 1.6), 2.4, .22, lo=70, hi=5000)


# ---------------------------------------------------------------- 砂絵・払い

@sound('saton.sunae.egaku', ja='五色の砂が絵を描く', en='Five-coloured sand draws a picture', dist=70, dens=2.4)
def _(k):
    s = 2.5
    t = T(s)
    rate = np.interp(t, [0, .15, 1.2, 2.0, 2.2, s], [100, 700, 1100, 900, 120, 0])
    base = sara(s, 5700, rate, 1500, 6200, .8) * (1 + .35 * np.sin(2 * np.pi * np.cumsum(np.interp(t, [0, 2.1], [2.2, 6.5])) / SR))
    # 五つの筆が、線を置くたびに短く鳴く。だんだん速く、内へ近づくほど高く
    r = np.random.default_rng(5702)
    x, at = [], .16
    while at < 2.05:
        q = at / 2.05
        f = 520 * 2 ** (q * 1.1) * r.choice([1, 1.122, 1.335, 1.498, 1.682])
        d = .16 - .07 * q
        w = bp(noise(d, 5710 + len(x), .2), f * .9, f * 2.6) * swell(d, .4) + sine(glide(d, f, f * 1.12)) * swell(d, .5) * .22
        x.append((w * .7, at, .55 + .25 * q))
        at += .15 - .075 * q
    return drive(base + mix(s, *x), 1.4)


@sound('saton.sunae.haru', ja='ぺたんと絵に張り付く', en='Pressed flat into the picture', var=3, dist=40)
def _(k):
    s = .6
    slap = bp(noise(s, 5740 + k, .3), 260, 2600) * hit(s, .001, .030) * 1.5 + thump(s, 210 - 18 * k, 80, .02, .07) * 1.1
    rub = later(sine(glide(.25, 380 + 40 * k, 620 + 50 * k, .1)) * swell(.25, .4) * .22, .05)
    return drive(mix(s, (slap, 0, 1), (rub, 0, 1)) + sara(s, 5745 + k, 900 * np.exp(-T(s) / .12), 1500, 6000) * .5, 1.6)


@sound('saton.sunae.tsubu', ja='最後の一粒を置く', en='The last grain is set down', dist=48)
def _(k):
    s = 1.8
    ton = modes(.5, 640 * np.array([1, 2.72, 5.1]), [.05, .025, .012], [1, .4, .2], 5750) + thump(.5, 180, 110, .015, .05) * .7
    return reverb(mix(s, (ton, 0, 1), (sine(320, 1.2) * hit(1.2, .004, .35) * .16, .01, 1)), 1.6, .32, lo=200, hi=5200, pre=.02)


@sound('saton.sunae.harau', ja='掌のひと払いで絵が吹き飛ぶ', en='One sweep of the palm blows the picture away', dist=110, dens=2.6)
def _(k):
    s = 2.8
    t = T(s)
    gust = tvf(noise(s, 5760, .5), 90, np.interp(t, [0, .10, .32, .9, s], [500, 3200, 4600, 1600, 500]), slope=11, res=3) * env(s, (0, 0), (.07, .9), (.30, 1), (.9, .35), (s, 0)) * 1.3
    slap = bp(noise(s, 5761, .4), 200, 2200) * hit(s, .001, .045) * 1.3 + drive(sine(glide(s, 130, 42, .09)) * hit(s, .001, .22), 1.6) * 1.2
    sand = sara(s, 5762, np.interp(t, [0, .06, .4, 1.4, s], [200, 1600, 1300, 300, 0]), 1300, 6400, 1.0)
    # 五色がばらばらの高さで駆け抜ける
    col = mix(s, *[(tvf(noise(.7, 5770 + i, .3), 300 + 160 * i, np.interp(T(.7), [0, .25, .7], [700 + 300 * i, 1500 + 520 * i, 600 + 200 * i]), slope=16, res=9) * swell(.7, .35), .04 + .06 * i, .5) for i in range(5)])
    return reverb(drive(gust + slap + sand * .8 + col, 1.5), 1.2, .16, lo=120, hi=5600)


# ---------------------------------------------------------------- 砂滝

@sound('saton.taki.ana', ja='空に穴があく', en='A hole opens in the sky', dist=70)
def _(k):
    s = 1.6
    t = T(s)
    # くびれを指でなぞるような、かすれた硝子の唸り。最後に栓が抜ける
    suu = bp(noise(s, 5800, .5), 300, 1500) * swell(s, .30, 2.4, 2.0) * .9
    fue = sine(glide(s, 392, 523, .30)) * swell(s, .34, 2.0, 2.4) * .22 + sine(glide(s, 784.6, 1047, .30)) * swell(s, .30, 2.0, 3.0) * .08
    pon = later(thump(.5, 520, 170, .02, .05) * .9 + modes(.5, 700 * np.array([1, 2.1]), [.04, .02], [1, .4], 5801) * .4, .22)
    return reverb(mix(s, (suu + fue, 0, 1), (pon, 0, .8), (sara(s, 5802, np.interp(t, [0, .3, .9, s], [0, 60, 420, 200]), 2200, 6500) * .5, 0, 1)), 1.4, .26, lo=220, hi=5200)


@sound('saton.taki.sara', ja='細い砂がこぼれ落ちる', en='A thin thread of sand spills down', dist=48, dens=2.4)
def _(k):
    s = 1.3
    t = T(s)
    return sara(s, 5810, np.interp(t, [0, .12, .9, s], [0, 900, 1300, 0]), 2000, 6500, 1.1) + bp(noise(s, 5811, .2), 900, 2600) * swell(s, .5, 1.4, 1.4) * .16 * wobble(s, 22, .6, 5812)


@sound('saton.taki.futoi', ja='砂の滝が太くなる', en='The sandfall swells', dist=70, dens=2.4)
def _(k):
    s = 1.55
    t = T(s)
    # 1 秒かけて太り、つまんだように切れる
    e = np.interp(t, [0, .3, .95, 1.06, 1.2, s], [.10, .45, 1, .9, .06, 0])
    return drive(zaa(s, 5820, np.interp(t, [0, 1.0, s], [900, 3200, 1800])) * e * 1.2 + sara(s, 5823, 1500 * e, 1500, 6400) * .8, 1.4)


@sound('saton.taki.dosa', ja='残りの砂がどさっと落ちる', en='All the rest comes down at once', dist=110, dens=2.6)
def _(k):
    s = 2.6
    t = T(s)
    body = drive(sine(glide(s, 118, 38, .10)) * hit(s, .002, .34) * 1.6 + thump(s, 190, 58, .04, .20) * 1.2, 1.7)
    don = bp(noise(s, 5830, .7), 110, 1300) * hit(s, .003, .11) * 1.7
    zu = zaa(s, 5831, np.interp(t, [0, .08, .6, s], [3400, 2400, 1100, 500])) * env(s, (0, 0), (.02, 1), (.35, .55), (1.3, .16), (s, 0)) * 1.1
    ato = sara(s, 5834, np.interp(t, [0, .2, .7, 1.8, s], [300, 900, 700, 160, 0]), 1500, 6200) * .8
    return reverb(drive(body + don + zu + ato, 1.5), 1.0, .14, lo=110, hi=4800)


@sound('saton.taki.kuzure', ja='砂の山が崩れて平らになる', en='The heap slumps flat', dist=48, dens=2.4)
def _(k):
    s = 1.5
    t = T(s)
    return drive(zaa(s, 5840, np.interp(t, [0, .3, s], [1000, 2100, 700])) * swell(s, .25, 1.6, 1.8) + sara(s, 5843, 900 * swell(s, .35, 1.4, 1.4), 1400, 6000) * .8, 1.3)


# ---------------------------------------------------------------- 砂の小城

def koe(s, f, seed, a=(720, 1250), hosoku=.5):
    """指ほどの兵の声: 高く短い母音。a=響きの山"""
    x = saw(f * (1 + .02 * np.sin(2 * np.pi * 7 * T(s) + seed)), seed=seed) * .5
    return (peak(peak(bp(x, 500, 4200), a[0] * 1.9, 5, 5), a[1] * 1.9, 6, 4)) * hosoku


@sound('saton.shiro.oke', ja='砂を桶に固める', en='Sand is patted into a pail', dist=40)
def _(k):
    s = .95
    pata = lambda i: drive(bp(noise(.2, 5850 + i, .3), 240, 2200) * hit(.2, .001, .022) * 1.4 + thump(.2, 300 - 14 * i, 170, .010, .022) * .45, 1.5)
    gyu = bp(noise(.3, 5855, .3), 420, 2400) * swell(.3, .6) * wobble(.3, 95, .85, 5856) * .9
    return mix(s, (pata(0), .18, .8), (pata(1), .28, .85), (pata(2), .38, .9), (gyu, .52, 1), (sara(s, 5857, np.interp(T(s), [0, .15, .5, s], [900, 500, 120, 0]), 1500, 6000) * .5, 0, 1))


@sound('saton.shiro.nuku', ja='すぽん、と城が抜ける', en='Pop, out comes the castle', dist=48)
def _(k):
    s = 1.2
    pon = sine(glide(.3, 190, 620, .035)) * hit(.3, .002, .060) * 1.3 + bp(noise(.3, 5860, .4), 300, 1800) * hit(.3, .002, .03) * .8
    # 塔が下から順に、ぽこ、ぽこ、ぽこ
    poko = [(thump(.25, 300 * 1.19 ** i, 130 * 1.15 ** i, .015, .045) * .8 + sine(420 * 1.19 ** i, .25) * hit(.25, .002, .035) * .3, .10 + .085 * i, .8) for i in range(5)]
    return reverb(mix(s, (pon, 0, 1), *poko, (sara(s, 5861, 700 * np.exp(-T(s) / .25), 1500, 6000) * .5, 0, 1)), .5, .12)


@sound('saton.shiro.taiko', ja='小さな陣太鼓と、わらわら出てくる足音', en='A tiny war drum and thirty pairs of tiny feet', dist=48)
def _(k):
    s = 2.6
    don = lambda f: modes(.4, f * np.array([1, 1.59, 2.14, 2.65]), [.09, .05, .03, .02], [1, .5, .35, .2], 5870, bend=.12, bend_tau=.02) + bp(noise(.4, 5871, .2), 900, 3200) * hit(.4, .001, .008) * .4
    beat = [(don(330 if i % 4 else 262), q, .9 if i % 4 == 0 else .55) for i, q in enumerate((0, .30, .45, .60, .90, 1.20, 1.50, 1.65, 1.80, 2.10))]
    r = np.random.default_rng(5872)
    ashi = [(bp(noise(.04, 5880 + i, .2), 900, 3800) * hit(.04, .001, .006), .05 + 2.1 * r.random(), .16 + .14 * r.random()) for i in range(70)]
    return reverb(mix(s, *beat, *ashi), .5, .10)


@sound('saton.shiro.yumi', ja='小さな弓の一斉射', en='A volley from tiny bows', dist=48)
def _(k):
    s = 1.15
    r = np.random.default_rng(5890)
    ei = koe(.13, glide(.13, 820, 1040, .05), 5891) * env(.13, (0, 0), (.015, 1), (.09, .7), (.13, 0))
    tsuru = [(pluck(r.uniform(620, 900), .22, .985, .7, .2, 5892 + i) * .55, .45 + r.random() * .05, .5) for i in range(9)]
    hyuu = [(bp(noise(.28, 5905 + i, .1), 2200, 4800) * swell(.28, .4) * .35, .48 + r.random() * .05, .5) for i in range(5)]
    ata = [(bp(noise(.05, 5912 + i, .3), 700, 3200) * hit(.05, .001, .008) * .8, .74 + r.random() * .08, .5) for i in range(10)]
    return mix(s, (ei, .22, .55), *tsuru, *hyuu, *ata)


@sound('saton.shiro.toki', ja='小さな鬨の声で駆け出す', en='A very small war cry', dist=48)
def _(k):
    s = 1.5
    r = np.random.default_rng(5920)
    wa = []
    for i in range(12):
        d, f = r.uniform(.75, 1.05), r.uniform(560, 900)
        wa.append((koe(d, glide(d, f * .82, f * 1.12, .16), 5921 + i, (r.uniform(700, 860), r.uniform(1150, 1400))) * env(d, (0, 0), (.05, 1), (d * .6, .8), (d, 0)) * wobble(d, 9, .25, 5940 + i), r.uniform(0, .12), .22))
    ashi = [(bp(noise(.04, 5960 + i, .2), 900, 3800) * hit(.04, .001, .006), .25 + 1.1 * r.random(), .3 * r.random() + .1) for i in range(60)]
    return mix(s, *wa, *ashi)


@sound('saton.shiro.tsutsuku', ja='足首をちくちく突かれる', en='Ankles are being poked', var=3, dist=32)
def _(k):
    s = .38
    r = np.random.default_rng(5970 + k)
    p = [(bp(noise(.05, 5975 + 10 * k + i, .3), 800, 3600) * hit(.05, .001, .007) + thump(.05, 520, 380, .006, .008) * .18, .028 * i + .012 * r.random() * (i > 0), .45 + .3 * r.random()) for i in range(7)]
    e = koe(.09, glide(.09, 900 + 60 * k, 1120 + 60 * k, .03), 5978 + k) * hit(.09, .008, .04)
    return mix(s, *p, (e, .04, .4), (e, .16, .3))


@sound('saton.shiro.nawa', ja='縄を張って、せえの', en='A rope is stretched: heave!', dist=48)
def _(k):
    s = 2.3
    r = np.random.default_rng(5980)
    ashi = [(bp(noise(.04, 5981 + i, .2), 900, 3800) * hit(.04, .001, .006), r.random() * 1.0, .12 + .12 * r.random()) for i in range(34)]
    kui = bp(noise(.35, 6020, .3), 380, 2000) * swell(.35, .8) * wobble(.35, 40, .9, 6021) * .8
    see = mix(.5, *[(koe(.22, glide(.22, f, f * 1.05, .1), 6022 + i) * env(.22, (0, 0), (.03, 1), (.16, .8), (.22, 0)), .01 * i, .3) for i, f in enumerate((640, 720, 810))])
    no = mix(.5, *[(koe(.20, glide(.20, f * 1.3, f, .05), 6026 + i) * env(.20, (0, 0), (.01, 1), (.10, .6), (.20, 0)), .008 * i, .34) for i, f in enumerate((640, 720, 810))])
    korin = drive(thump(.7, 170, 62, .03, .14) * 1.3 + bp(noise(.7, 6030, .5), 200, 1500) * hit(.7, .002, .06) * 1.1, 1.5)
    return mix(s, *ashi, (kui, 1.12, .8), (see, 1.10, 1), (no, 1.46, 1), (korin, 1.66, 1), (sara(.6, 6031, 700 * np.exp(-T(.6) / .15), 1500, 6000) * .5, 1.66, 1))


@sound('saton.shiro.banzai', ja='ちいさな万歳', en='A tiny cheer', dist=48)
def _(k):
    s = 1.9
    r = np.random.default_rng(6040)
    x = []
    for q in (0, .56, 1.12):
        for i in range(7):
            f = r.uniform(620, 980)
            a = koe(.17, glide(.17, f, f * 1.03, .1), 6041 + i, (780, 1300)) * env(.17, (0, 0), (.02, 1), (.12, .8), (.17, 0))
            b = koe(.24, glide(.24, f * 1.34, f * 1.12, .12), 6050 + i, (820, 1500)) * env(.24, (0, 0), (.02, 1), (.14, .8), (.24, 0))
            x += [(a, q + r.uniform(0, .03), .24), (b, q + .19 + r.uniform(0, .03), .28)]
    return mix(s, *x)


@sound('saton.shiro.tataku', ja='砂の城が叩かれる', en='The sandcastle is struck', var=2, dist=40)
def _(k):
    s = .8
    return drive(thump(s, 180 - 16 * k, 72, .025, .09) * 1.2 + bp(noise(s, 6060 + k, .4), 260, 1900) * hit(s, .002, .05) * 1.2 + sara(s, 6063 + k, 900 * np.exp(-T(s) / .2), 1500, 6000) * .8, 1.5)


@sound('saton.shiro.kuzure', ja='波が来て、城が砂に戻る', en='A wave comes, and the castle is sand again', dist=70, dens=2.4)
def _(k):
    s = 3.0
    t = T(s)
    # 寄せて、覆って、引いていく
    yose = tvf(noise(s, 6070, .6), 120, np.interp(t, [0, .6, 1.0, 2.0, s], [500, 1500, 3000, 1200, 500]), slope=13, res=3) * env(s, (0, 0), (.7, .6), (1.0, 1), (1.6, .5), (2.4, .2), (s, 0))
    kowareru = later(thump(.6, 150, 60, .05, .14) * .8 + bp(noise(.6, 6071, .5), 200, 1400) * hit(.6, .006, .10) * .7, .55)
    hiku = sara(s, 6072, np.interp(t, [0, .8, 1.3, 2.4, s], [100, 700, 1100, 500, 0]), 1700, 6400) * .8
    return reverb(drive(mix(s, (yose * 1.2, 0, 1), (kowareru, 0, 1), (hiku, 0, 1)), 1.3), .9, .12, lo=140, hi=5000)


# ---------------------------------------------------------------- 砂蜥蜴

@sound('saton.tokage.kuzureru', ja='体がさらりと崩れて走り出す', en='A body slips into sand and scurries off', dist=48)
def _(k):
    s = 1.15
    t = T(s)
    kuzu = sara(s, 6080, np.interp(t, [0, .05, .22, .5, s], [200, 1700, 700, 250, 0]), 1500, 6400, 1.1) + bp(noise(s, 6081, .4), 260, 1500) * hit(s, .012, .06) * .8
    # 四つ足が、砂を細かく掻いて遠ざかる
    ashi = [(bp(noise(.06, 6082 + i, .25), 500 + 60 * (i % 4), 3000) * hit(.06, .002, .012) + thump(.06, 260, 150, .01, .015) * .4, .15 + .040 * i, .85 - .035 * i) for i in range(13)]
    return mix(s, (kuzu, 0, 1), *ashi)


@sound('saton.tokage.modoru', ja='砂が立って人に戻る', en='The sand stands up as a person again', dist=48)
def _(k):
    s = .9
    t = T(s)
    up = tvf(noise(s, 6100, .4), 200, np.interp(t, [0, .28, .4, s], [600, 3000, 1500, 600]), slope=13, res=6) * env(s, (0, 0), (.24, 1), (.34, .4), (.6, 0), (s, 0))
    return drive(mix(s, (up + sara(s, 6101, np.interp(t, [0, .25, .5, s], [300, 1200, 300, 0]), 1500, 6200) * .7, 0, 1), (thump(.3, 210, 96, .02, .05), .27, .8)), 1.4)


@sound('saton.tokage.haneru', ja='切れた尾がぴちぴち跳ねる', en='The shed tail thrashes about', var=3, dist=32)
def _(k):
    s = .42
    r = np.random.default_rng(6110 + k)
    p = [(drive(bp(noise(.07, 6112 + 8 * k + i, .3), 420, 2600) * hit(.07, .001, .014) * 1.5 + thump(.07, 360 - 20 * i, 200, .008, .012) * .35, 1.4), .085 * i + .02 * r.random() * (i > 0), .95 - .16 * i) for i in range(4)]
    return mix(s, *p, (sara(s, 6118 + k, 500 * np.exp(-T(s) / .12), 1700, 6000) * .5, 0, 1))


@sound('saton.tokage.wa', ja='砂の輪が足を締める', en='A ring of sand closes on the ankles', dist=40)
def _(k):
    s = .8
    shu = tvf(noise(.26, 6120, .3), 300, glide(.26, 900, 3400, .08), slope=14, res=8) * swell(.26, .7) * 1.0
    gyu = bp(noise(s, 6121, .3), 360, 2300) * env(s, (0, 0), (.02, 1), (.16, .5), (.34, 0), (s, 0)) * wobble(s, 88, .85, 6122) * 1.4
    return mix(s, (shu, 0, 1), (drive(gyu * 1.4 + thump(s, 230, 120, .015, .035) * .55, 1.5), .16, 1))
