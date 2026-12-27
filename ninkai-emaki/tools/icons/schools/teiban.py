"""忍者物の定番の型（5系統に4つずつ）。それぞれ、その術の道具ひとつを大きく。"""
from nkicon import *
from nkicon.more_1 import *

INK = '#120c0c'
KAKI = ramp('#2e1608 #6e2a0c #b0501a #dc7e2a #f4b050 #fde6a0')
KE = ramp('#1a100c #3e281a #6c472c #9a6c44 #c89c68 #ecd0a0')
KEMURI = ramp('#6a6258 #978c7c #bdb29e #dcd2be #f2ebdb #fffdf6')


def ha(l, c, ang, L, w, rmp=KAKI, holes=()):
    """柿の葉: 丸く張って、先だけ尖る。中肋と側脈"""
    a = np.radians(ang)
    d, n = np.array((np.cos(a), np.sin(a))), np.array((-np.sin(a), np.cos(a)))
    t = np.linspace(0, 1, 15)
    wd = np.interp(t, (0, .15, .42, .7, .9, 1), (.06, .66, 1, .74, .26, 0)) * w / 2
    P0 = np.array(c) - d * L / 2
    e = [P0 + d * L * x + n * y for x, y in zip(t, wd)] + [P0 + d * L * x - n * y for x, y in zip(t[::-1], wd[::-1])]
    m = blob([tuple(p) for p in e])
    for x, y, r in holes:
        m = cut(m, disc(tuple(P0 + d * L * x + n * w * y), r))
    u = ((XX - P0[0]) * d[0] + (YY - P0[1]) * d[1]) / L
    v = ((XX - P0[0]) * n[0] + (YY - P0[1]) * n[1]) / (w / 2)
    vein = ((u * 5.4 - np.abs(v) ** 1.3 * 1.1) % 1) < .13
    tone = .56 + .16 * np.sign(-v) * .5 - .20 * np.abs(v) ** 2 + np.where(vein, .20, 0) + .10 * (noise(9, 4) - .5)
    l.fill(m, rmp, np.clip(np.where(np.abs(v) < .07, .95, tone), 0, 1), line=1.1, ink=INK)
    l.fill(line_([tuple(P0 - d * L * .22 + n * 1.2), tuple(P0 + d * 1.5)], [2.2, 1.6]), KE, .4, line=.8, ink=INK)


@icon('ninpo/henge')
def henge():
    ic = Icon(ink('ninpo', 5, (30, 22), 'wash', -40, power=1.2))
    k = Layer()
    smoke(k, [(12, 46, 11), (52, 47, 12), (32, 54, 13), (10, 30, 7), (55, 31, 8)], KEMURI, line=.7, ink='#5a5248', seed=4)
    ic.put(k)
    l = Layer()
    # 煙から出た狸の顔（隈取り・丸い耳・黒い鼻）
    for x in (17, 47):
        e = disc((x, 24), 7.4)
        l.fill(e, KE, inflate(e, 5) * .7, line=1.1, ink=INK)
        l.fill(disc((x, 25), 4), KE, .10)
    f = blob([(32, 18), (46, 22), (53, 36), (47, 47), (32, 52), (17, 47), (11, 36), (18, 22)])
    l.fill(f, KE, np.clip(inflate(f, 13) * .75 + .22, 0, 1), line=1.2, ink=INK)
    l.fill(blob([(32, 31), (40, 40), (38, 48), (32, 50), (26, 48), (24, 40)]), KEMURI, .82)
    for s in (-1, 1):
        l.fill(blob([(32 + s * 5, 32), (32 + s * 13, 30), (32 + s * 18, 38), (32 + s * 13, 43), (32 + s * 7, 39)]), KE, .06)
        l.fill(oval((32 + s * 10.5, 36.2), 3.6, 3.4), KEMURI, .95)
        l.fill(disc((32 + s * 10, 36.6), 2.1), KE, .0)
        l.fill(disc((32 + s * 10 - .8, 35.6), .8), KEMURI, 1)
    l.fill(oval((32, 41), 3.4, 2.4), KE, .02)
    l.fill(oval((31, 40.2), 1.1, .6), KEMURI, .7)
    l.outline(INK, 1.1)
    ic.put(l, shadow=.35)
    h = Layer()
    ha(h, (33, 16), 12, 34, 21, holes=((.66, -.24, 1.7), (.34, .26, 1.3)))
    h.outline(INK, 1.2)
    ic.put(h, shadow=.4)
    ic.sparks([(54, 14, 2), (9, 16, 1)], '#ffffff', '#ffd890')
    return ic
