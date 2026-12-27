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


SHU = ramp('#4a120a #82261a #b8402a #de6a48 #f4a884 #fde6d4')
AIIRO = ramp('#0c1630 #1c3468 #34609c #5c90c0 #a0c4dc #e6f2f6')
KOKU = ramp('#120a0a #2a1814 #4a2c20 #74503a #a47c5c #dcb890')
TSUGE = ramp('#4a2a10 #7a4c20 #a87438 #d0a058 #ecc988 #fff2cc')


def hito(l, x, y, k, rmp, line=1.0):
    """右へ駆ける忍びの影絵: 前のめりの胴、後ろへ伸ばした両腕、なびく鉢巻、大きな歩幅"""
    P = lambda *q: [(x + a * k, y + b * k) for a, b in q]
    l.fill(line_(P((-1.5, -4.5), (-6, -5.5), (-10, -8.5)), [2.0 * k, 1.7 * k, 1.1 * k]), rmp, .22, line=line, ink=INK)
    l.fill(line_(P((-2.5, 2), (-6.5, 5.5), (-11, 3.5)), [2.8 * k, 2.2 * k, 1.3 * k]), rmp, .24, line=line, ink=INK)
    l.fill(line_(P((3.6, -6.5), (-2.4, 2)), [4.8 * k, 3.6 * k]), rmp, .46, line=line, ink=INK)
    l.fill(line_(P((-2, 2), (4.6, 3.4), (5.6, 8.6)), [3.2 * k, 2.5 * k, 1.6 * k]), rmp, .52, line=line, ink=INK)
    l.fill(line_(P((1.6, -6.4), (-3.4, -4.2), (-8.4, -4.6)), [2.2 * k, 1.9 * k, 1.1 * k]), rmp, .62, line=line, ink=INK)
    l.fill(line_(P((4, -11.4), (-2.6, -13.4), (-7, -11.8)), [1.5 * k, 1.1 * k, .4 * k]), rmp, .95)
    l.fill(disc((x + 6.0 * k, y - 10.6 * k), 3.0 * k), rmp, .50, line=line, ink=INK)
    l.fill(line_(P((3.4, -11.6), (8.8, -11.2)), [1.1 * k, 1.0 * k]), rmp, .97)


@icon('ninpo/nezumizan')
def nezumizan():
    ic = Icon(ink('ninpo', 11, (32, 26), 'wash', 20, power=1.1))
    # 大算盤: 弾かれた玉が、右へゆくほど倍になる
    s = Layer()
    for i in range(5):
        x = 13.5 + i * 9.2
        s.fill(line_([(x, 8), (x, 33)], [1.3, 1.3]), TSUGE, .62, line=.6, ink=INK)
        for j in range((0, 1, 2, 3, 4)[i] or 1):
            y = 29.2 - j * 5.2
            b = blob([(x - 4.4, y), (x - 1.6, y - 2.4), (x + 1.6, y - 2.4), (x + 4.4, y), (x + 1.6, y + 2.4), (x - 1.6, y + 2.4)])
            s.fill(b, SHU, np.clip(.62 - (YY - y) * .13 - (XX - x) * .03, 0, 1), line=.8, ink=INK)
    for y in (6.4, 34.6):
        s.fill(line_([(6, y), (58, y)], [4.4, 4.4]), KOKU, np.clip(.55 - (YY - y) * .14, 0, 1), line=1, ink=INK)
    for x in (6.8, 57.2):
        s.fill(line_([(x, 6), (x, 35)], [3.6, 3.6]), KOKU, .5, line=1, ink=INK)
        for y in (6.4, 34.6):
            s.fill(disc((x, y), 2.6), TSUGE, .8, line=.8, ink=INK)
    s.outline(INK, 1.2)
    ic.put(s, shadow=.35)
    # 版ずれの三人: 朱、藍、そして墨の本人
    a = Layer()
    hito(a, 14, 50, .95, AIIRO)
    hito(a, 52, 50, .95, SHU)
    a.outline(INK, 1)
    ic.put(a, shadow=.3)
    h = Layer()
    hito(h, 33, 49, 1.45, ramp('#0c0a0a #2a2428 #4a424c #746a78 #b0a8b4 #f8f2ea'))
    h.outline('#f4ead4', 1)
    h.outline(INK, 1)
    ic.put(h, shadow=.45)
    return ic


IGUSA = ramp('#33361a #585c28 #858a42 #b0b060 #d6d28c #f4eec4')
KON = ramp('#0a1022 #182446 #2a3e70 #4a68a4 #8caad0 #dce8f4')
