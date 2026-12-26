"""防具その一: 忍装束・鎖帷子・黒鉄の胴丸。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from ..paint import rgb
from .people_top import lapel3d
from .soubi_kit import brocade, mail, pleat, sashiko, wear, worn

SO, C = 'some', 'cloth'          # 染める布とその色の名


def so(s=1, fold=1.15, tone=.5, **q):
    return cloth(SO, fold=fold, seed=s, tone=tone, **q)


# ==== 忍装束 =================================================================
@wear('shinobi_hood')
def shinobi_hood(k):
    """忍び頭巾。目元だけを開け、鼻まで二重に巻いて、後ろで結ぶ"""
    h, m = k.m['head'], k.m

    def eyes(c):
        if c.face == 'n':
            y = c.P[..., 1]
            w = 3.75 - np.clip(np.abs(y - 27.45) - .7, 0, 1) * .9
            c.a[(np.abs(c.s) < w) & (y > 26.1) & (y < 28.75)] = 0
    h.box((-4, 24.2, -4), (4, 32, 4), so(1, slant=.4) + L(eyes), inflate=.66, tint=C, occlude=False, name='hood')
    # 開いた所の奥行き
    for y, r in ((28.75, 0), (26.1, 0)):
        h.box((-3.8, y - (.0 if y < 27 else .02), -4.66), (3.8, y + .02, -4.02), so(2, tone=.2), tint=C, name='rim', faces='ud')
    # 額の巻き。右上がりに重ねる
    h.box((-4, 28.7, -4), (4, 30.5, 4), so(3, slant=.05, tone=.55) + hem(None, .4, sides='tb', delta=.12), inflate=.90, rot=(5, 0, 2.5), tint=C, name='fold')
    h.box((-4, 29.9, -4), (4, 31.2, 4), so(4, slant=-.1) + hem(None, .4, sides='b', delta=.10), inflate=.80, rot=(8, 0, -2), tint=C, name='fold')
    # 口元の巻き
    h.box((-4, 24.0, -4), (4, 26.0, 4), so(5, slant=.15) + hem(None, .4, sides='t', delta=.12), inflate=.84, rot=(-3, 0, -2), tint=C, name='mask')
    h.box((-4, 23.7, -4), (4, 25.1, 3.8), so(6, slant=-.2, tone=.46), inflate=.98, rot=(-4, 0, 3), tint=C, name='mask')
    h.taper((-1.9, 24.5, -5.32), (1.9, 26.7, -4.6), so(7, tone=.55), top=(.55, .30), shift=(0, .2), bottom=(1.2, .6), tint=C, name='nose')
    # 頭の丸み
    h.taper((-4.3, 32.5, -4.2), (4.3, 33.5, 4.5), {'d': None, '*': so(8, tone=.55)}, top=(.68, .66), shift=(0, .5), tint=C, name='crown')
    h.taper((-3.2, 33.35, -2.4), (3.2, 33.85, 3.6), {'d': None, '*': so(9, tone=.58)}, top=(.6, .6), shift=(0, .3), tint=C, name='crown')
    h.taper((-3.6, 26.0, 4.5), (3.6, 32.9, 5.8), {'n': None, '*': so(10, slant=.5)}, bottom=(.86, .5), top=(.7, .4), shift=(0, -.4), tint=C, name='back')
    # 後ろの結び目と、長短二本の端
    kn = V(.7, 28.6, 5.9)
    h.cbox(kn, (1.9, 1.7, 1.3), so(11, tone=.56), rot=(0, 0, 14), tint=C, name='knot')
    h.taper(kn + V(.6, -.7, -.5), kn + V(3.0, 1.0, .4), so(12, tone=.55), rot=(0, -14, 22), bottom=(1, .8), tint=C, name='loop')
    h.taper(kn + V(-2.8, -.8, -.5), kn + V(-.5, .8, .4), so(13, tone=.5), rot=(0, 14, 10), bottom=(1, .8), tint=C, name='loop')
    k.nomirror = True
    k.tails('tail_a', 'head', kn + V(.8, -.5, .3), (.35, -2.5, .75), 4, .95, so(14, fold=.6), tint=C, end=hem(None, .4) + hole(ragged(.5, 2.2, 3)))
    k.tails('tail_b', 'head', kn + V(-.6, -.6, .15), (-.4, -2.2, .55), 3, .85, so(15, fold=.6), tint=C, end=hem(None, .4) + hole(ragged(.5, 2.2, 7)))
    # 肩へ掛かる裾
    c = m['chest']
    k.oval('chest', [(4.5, 4.4, 25.0), (5.2, 4.2, 24.5), (5.3, 3.8, 23.7), (4.6, 2.9, 23.1)], so(16, slant=.6), center=(0, .15), two_sided=False, tint=C, name='cowl')
    k.oval('chest', [(4.6, 3.5, 24.3), (6.3, 3.6, 23.9), (6.9, 3.5, 22.9), (6.6, 3.3, 22.1)], so(17, slant=-.4, tone=.47) + hem(None, .4), center=(0, .1), wave=.22, waves=6, tint=C, name='cowl')


def koto(k, y0, y1, r='hotai', infl=.46, cord='shu', hand=True, tint=None):
    """手甲。前腕に巻いた布と、手の甲を覆う三角の当て"""
    f, h = k.m['forearm_r'], k.m['hand_r']
    k.puff('forearm_r', y0, y1, bandage(r, width=1.2) if not tint else cloth(r, fold=.4), infl, name='tekkou', tint=tint)
    if hand:
        h.taper((4 - .36, 12.9, -2.36), (8.36, 15.3, 2.36), {'u': None, 'd': None, 'w': None, '*': cloth('kogecha', fold=.4) + hem('kawa', .4, sides='b')}, name='handcover')
        k.wrap('hand_r', 13.0, 13.5, rope(cord, along='x', pitch=.8), .42, name='loop')


@wear('shinobi_top')
def shinobi_top(k):
    """忍び上衣。打ち合わせの襟、細い袖に手甲、腰に荒縄と革の帯"""
    m = k.m
    ch, to = m['chest'], m['torso']
    # 襟元から覗く鎖の肌着
    k.wrap('chest', 19.5, 24.05, mail('tetsu', 'kuro'), .31, faces='nu', name='under')

    def v(c):
        if c.face == 'n':
            y = c.P[..., 1]
            c.a[(np.abs(c.s) < (y - 20.2) * .55)] = 0
    k.wrap('chest', 17.9, 24.05, so(1) + L(v), .36, tint=C, name='garb', occlude=False)
    k.wrap('torso', 11.8, 18.6, so(1), .35, tint=C, name='garb')
    n0 = len(ch.elems), len(to.elems)
    lapel3d(k, SO, infl=.36, w=1.25)
    for b, i in zip((ch, to), n0):
        for e in b.elems[i:]:
            e.tint = C
    # 首の後ろで立つ襟
    k._flare(so(3, fold=.3, tone=.60), 23.8, 25.0, 3.0, 4.3, z0=2.0, z1=4.3, th=.5, front=-.8, tint=C, name='collar')
    # 肩の刺し子の当て
    a = m['arm_r']
    k.puff('arm_r', 17.9, 24.2, so(4, slant=-.35, fold=1.0), .40, tint=C, name='sleeve')
    k.puff('arm_r', 21.4, 24.45, so(5, fold=.2, tone=.46) + sashiko(1.4) + hem(None, .34, sides='b', delta=.14), .62, bottom=(1.04, 1.06), tint=C, name='katate')
    k.puff('forearm_r', 15.9, 19.4, so(6, fold=1.0), .42, tint=C, name='sleeve')
    k.puff('forearm_r', 17.0, 18.6, so(7, fold=1.1, tone=.55), .60, top=(.9, .9), bottom=(.95, .95), tint=C, name='sleevefold')
    koto(k, 14.7, 16.9, infl=.50, cord='wara')
    f = m['forearm_r']
    for i in range(3):
        f.box((8.42 - .02 * i, 14.95, -1.35 + i * .98), (8.80, 17.2, -.62 + i * .98), steel('kurogane', angle=84, seed=i, period=4) + hem(None, .3, sides='tb', delta=.1, line=False), rot=(0, 0, -2), name='shino')
    for y in (15.05, 16.45):
        k.wrap('forearm_r', y, y + .5, leather('kogecha'), .70, name='himo')
    # 裾。四つに割れた短い垂れ
    lg = m['leg_r']
    for z, s, sd in ((-2.55, 1, 21), (2.25, -1, 22)):
        lg.box((.06, 8.6, z), (4.30, 12.5, z + .30), so(sd, drape=.8) + hem(None, .4, delta=.13), rot=(5 * s, 0, 0), pivot=(0, 12.5, z), tint=C, name='suso')
    lg.box((4.08, 8.9, -2.45), (4.38, 12.5, 2.45), so(23, drape=.8) + hem(None, .4, delta=.13), rot=(0, 0, 6), pivot=(4.1, 12.5, 0), tint=C, name='suso')
    # 帯
    k.wrap('torso', 12.0, 14.0, leather('kogecha') + stitch('kawa', .35, 'tb') + hem(None, .34, sides='tb', delta=-.08, line=False), .62, name='obi')
    for y in (12.45, 13.05):
        k.wrap('torso', y, y + .52, rope('wara', along='x', pitch=.9), .80, name='nawa')

    def late():
        t, c = m['torso'], m['chest']
        # 胸を斜めに渡る革帯と、差した棒手裏剣
        for z, r in ((-2.72, -36), (2.62, -36)):
            c.box((-.62, 13.4, z - .13), (.62, 25.4, z + .13), leather('kogecha') + stitch('kawa', .25, 'lr'), rot=(0, 0, r), pivot=(0, 20.0, 0), name='tasuki')
        for i in range(4):
            c.box((-1.5 + i * .82, 20.7, -3.18), (-1.08 + i * .82, 23.3 - .15 * i, -2.84), steel('hagane', angle=86, seed=i, period=3), rot=(0, 0, 54), pivot=(0, 20.0, 0), name='bou')
        c.box((-1.9, 21.0, -3.30), (1.9, 21.9, -2.78), leather('kawa') + stitch(None, .25, 'tb'), rot=(0, 0, 54), pivot=(0, 20.0, 0), name='saya')
        # 縄の結びと垂れ
        t.cbox((-2.6, 12.95, -3.0), (1.2, 1.2, .8), rope('wara', pitch=.7), rot=(0, 0, 45), name='musubi')
        for q, (x, L1) in enumerate(((-2.95, 1.7), (-2.2, 1.35))):
            b = m.bone('nawa' + 'ab'[q] + '_1', 'torso', (x, 12.6, -3.0), dyn='tassel')
            b.tube([(x, 12.6, -3.0), (x - .1, 12.6 - L1, -3.2), (x, 12.6 - 2 * L1, -3.1)], .24, rope('wara', pitch=.8), segs=5, n=3, smooth=False, name='nawa')
            b.taper((x - .32, 12.2 - 2 * L1 - .6, -3.42), (x + .32, 12.7 - 2 * L1, -2.8), straw('wara', bind=0), bottom=(1.35, 1.35), name='nawa')
    k.late.append(late)
    k.scroll('back', cap='enji', cord='shu', length=5.6, radius=.82, tilt=-6)
    k.pouch(-1, r='kawa', at='hip', flap='kogecha', z=1.0)


@wear('shinobi_hakama')
def shinobi_hakama(k):
    """忍び袴。腿はふくらみ、膝下を脚絆で締める"""
    m = k.m
    lg, sh = m['leg_r'], m['shin_r']
    k.wrap('torso', 11.6, 12.6, so(1), .44, tint=C, name='koshi')
    k.puff('leg_r', 5.4, 12.3, so(2, fold=1.0) + pleat(1.5, .10, .16).on(lambda c: c.face in 'ns'), .42, bottom=(1.16, 1.24), tint=C, name='momo')
    k.puff('shin_r', 4.3, 6.8, so(3, fold=1.1, tone=.46), .62, bottom=(.86, .86), top=(1.02, 1.04), tint=C, name='hiza')
    k.puff('shin_r', .9, 4.7, bandage('hotai', width=1.15), .36, bottom=(.96, .96), name='kyahan')
    for y in (4.15, 2.7, 1.3):
        k.wrap('shin_r', y, y + .5, rope('shu' if y > 4 else 'wara', along='x', pitch=.8), .50 if y > 2 else .44, name='himo')
    sh.cbox((4.45, 4.35, -.4), (.55, 1.0, 1.1), rope('shu', pitch=.7), rot=(20, 0, 0), name='musubi')
    # 膝の当て布
    k.puff('leg_r', 5.6, 8.0, so(5, fold=.3, tone=.56) + sashiko(1.3), .66, faces='n', bottom=(1.02, 1.06), tint=C, name='hizaate')
    k.pouch(1, r='kogecha', at='thigh', flap='kawa')


@wear('shinobi_tabi')
def shinobi_tabi(k):
    """忍び足袋。割れた爪先に草鞋"""
    k.foot_bone()
    k.tabi(SO, 'wara', 'wara', tint=C)
    b, sh = k.m['foot_r'], k.m['shin_r']
    for e in b.elems:
        if e.name in ('foot', 'toe', 'toes'):
            for p in e.patches:
                p.grid = p.grid + (p.grid - V(1.95, 1.0, -.4)) * V(.07, .10, .06)
    k.puff('shin_r', .7, 2.6, so(3, fold=.5) + hem(None, .34, sides='t', delta=.12), .34, tint=C, name='tabi')
    k.wrap('shin_r', 1.9, 2.45, rope('wara', along='x', pitch=.9), .44, name='himo')


# ==== 鎖帷子装束 =============================================================
IRON = 'tetsu'


def strap(r='kogecha', st='kawa', edge='lr'):
    return leather(r) + stitch(st, .3, edge)


def buckle(b, at, rot=0, size=(1.5, 1.3), mat=None):
    """枠だけの尾錠"""
    x, y, z = at
    w, h = size[0] / 2, size[1] / 2
    mt = mat or steel('shinchu', period=3)
    for dx, dy, sx, sy in ((0, h - .16, 2 * w, .32), (0, -h + .16, 2 * w, .32), (w - .16, 0, .32, 2 * h - .64), (-w + .16, 0, .32, 2 * h - .64)):
        b.cbox((x + dx, y + dy, z), (sx, sy, .42), mt, rot=(0, 0, rot), pivot=(x, y, z), name='buckle')
    b.cbox((x, y, z - .05), (.26, 2 * h - .4, .3), mt, rot=(0, 0, rot), pivot=(x, y, z), name='buckle')


@wear('kusari_hood')
def kusari_hood(k):
    """鎖頭巾。顔を丸く開けて肩まで垂れ、額に鉄を打った革の鉢巻き"""
    h, m = k.m['head'], k.m

    def face(c):
        if c.face == 'n':
            y = c.P[..., 1]
            c.a[(np.abs(c.s) < 3.35 - np.clip(y - 28.2, 0, 1) * .5) & (y < 29.4)] = 0
    h.box((-4, 23.7, -4), (4, 32, 4), mail(IRON) + L(face), inflate=.58, occlude=False, name='coif')
    h.box((-4, 23.7, -4), (4, 32, 4), {'n': None, 'd': None, 'u': None, '*': mail(IRON, tone=.44)}, inflate=.44, name='coif_in')
    h.taper((-4.3, 32.45, -4.2), (4.3, 33.3, 4.3), {'d': None, '*': mail(IRON, tone=.58)}, top=(.7, .7), name='crown')
    # 顔まわりの革の縁
    for x in (-3.75, 3.35):
        h.box((x, 23.9, -5.0), (x + .5, 29.5, -4.4), leather('kogecha') + stitch('kawa', .2, 'lr'), name='edge')
    # 額の鉢巻き
    h.box((-4, 29.2, -4), (4, 31.3, 4), leather('kogecha') + hem('kawa', .34, sides='tb') + stitch('kawa', .55, 'tb'), inflate=.80, name='band')
    pl = steel('hagane', angle=78, period=6) + hem(None, .3, sides='btlr', delta=.12, line=False) + rivets([(.35, .35), (.35, 1.3)], 'shinchu') + scratches(2)
    h.taper((-1.95, 29.35, -5.25), (1.95, 31.35, -4.75), pl, top=(.94, .7), name='plate')
    for s in (1, -1):
        h.taper((s * 2.15, 29.4, -5.14), (s * 4.35, 31.2, -4.72), steel('tetsu', angle=80, period=5, seed=s) + hem(None, .3, sides='tb', delta=.1, line=False) + rivets([(.4, .75), (1.6, .75)], 'shinchu'), rot=(0, 0, s * 1.5), name='plate')
    # 後ろの革紐の結び
    h.cbox((0, 30.2, 5.1), (1.3, 1.5, .7), leather('kogecha'), name='knot')
    k.nomirror = True
    k.tails('himo_a', 'head', (.45, 29.8, 5.35), (.18, -1.7, .28), 3, .36, leather('kogecha'), dyn='tassel', end=L(), grow=.0)
    k.tails('himo_b', 'head', (-.45, 29.8, 5.35), (-.22, -1.5, .22), 2, .36, leather('kogecha'), dyn='tassel', end=L(), grow=.0)
    # 肩まで被さる錣のような裾
    c = m['chest']
    k.oval('chest', [(4.75, 4.45, 24.9), (5.6, 4.2, 24.4), (6.8, 3.8, 23.6), (8.1, 3.6, 22.4), (8.75, 3.45, 21.0)], mail(IRON, tone=.55), segs=22, square=.38, center=(0, .05), wave=.16, waves=7, name='mantle')
    k.oval('chest', [(8.72, 3.42, 21.25), (8.95, 3.62, 20.5)], leather('kogecha') + stitch('kawa', .25, 'tb'), segs=22, square=.38, center=(0, .05), wave=.16, waves=7, name='mantle_edge')
    # 裾に留めた小さな鉄の錘
    for a in range(0, 360, 30):
        t = math.radians(a + 15)
        x, z = -math.sin(t), -math.cos(t)
        f = (abs(x) ** 5.8 + abs(z) ** 5.8) ** (-1 / 5.8)
        if abs(x * f * 8.95) < 8.6:
            c.cbox((x * f * 8.9, 20.45, z * f * 3.62 + .05), (.55, .7, .4), steel('shinchu', period=2), name='omori')


@wear('kusari_top')
def kusari_top(k):
    """鎖の袖に、刺し子を打った革の胴。胸で十文字に締める"""
    m = k.m
    ch, to, a, f = m['chest'], m['torso'], m['arm_r'], m['forearm_r']
    k.wrap('chest', 17.9, 24.08, mail(IRON), .36, name='mail')
    # 裾の広い鎖の袖
    k.puff('arm_r', 17.8, 24.2, mail(IRON), .44, name='sleeve')
    k.puff('forearm_r', 15.7, 19.3, mail(IRON, tone=.48), .62, bottom=(1.12, 1.16), top=(.96, .96), name='sleeve')
    k.puff('forearm_r', 15.45, 15.95, leather('kogecha') + stitch('kawa', .2, 'tb'), 1.0, faces='nsewud', name='sleeve_edge')
    # 革の胴。前は縦に細長い鉄を並べて鋲で留める
    vest = leather('kogecha', wear=.9) + hem('kawa', .34, sides='b', line=True)
    k.puff('chest', 17.7, 23.2, vest + L(lambda c: c.a.__setitem__((c.face in 'ns') & (c.P[..., 1] > 21.6) & (np.abs(c.s) > 3.3), 0)), .62, name='vest', occlude=False)
    k.puff('torso', 11.9, 18.2, vest, .60, name='vest')
    for i in range(5):
        x = -3.35 + i * 1.40
        for b, y0, y1, z in ((ch, 18.25, 21.3, -2.98), (to, 14.25, 17.85, -2.94)):
            b.box((x, y0, z), (x + 1.1, y1, z + .45), steel('tetsu', angle=84, period=5, seed=i) + hem(None, .28, sides='tb', delta=.12, line=False) + rivets([(.38, .3), (.38, y1 - y0 - .7)], 'shinchu') + worn('sabi', .3, i), name='ita')
            b.box((x, y0, -z - .45), (x + 1.1, y1, -z), steel('tetsu', angle=84, period=5, seed=i + 9) + hem(None, .28, sides='tb', delta=.12, line=False) + rivets([(.38, .3), (.38, y1 - y0 - .7)], 'shinchu'), name='ita')
    # 肩の革当て
    for i, (y, w) in enumerate(((22.6, .86), (21.2, .74))):
        k.puff('arm_r', y, y + 2.0, leather('kogecha' if i else 'kuri', wear=.9) + stitch('kawa', .3, 'b') + hem(None, .28, sides='b', delta=-.1, line=False), w, bottom=(1.05, 1.08), top=(.94, .94), name='sode_kata')
    a.box((8.9, 22.9, -.6), (9.25, 24.1, .6), steel('shinchu', period=2), name='sode_byou')
    # 手甲
    k.puff('hand_r', 12.8, 15.7, leather('kogecha') + hem('kawa', .3, sides='b'), .40, faces='nse', name='handcover')
    k.puff('forearm_r', 13.6, 15.4, strap(edge='tb'), .50, name='bracer')
    f.box((8.52, 13.3, -1.75), (8.92, 15.5, 1.75), steel('tetsu', angle=80) + hem(None, .3, sides='btlr', delta=.12, line=False) + rivets([(.4, .4), (2.8, .4), (.4, 1.5), (2.8, 1.5)], 'shinchu'), name='bracer_plate')
    # 帯革と小物
    k.wrap('torso', 12.2, 13.9, leather('kuri') + stitch('kawa', .3, 'tb'), .92, name='obi')
    for i in (1, 2, 3):
        to.box((4.86, 12.55, -1.9 + (i - 1) * 1.35), (5.15, 13.55, -1.1 + (i - 1) * 1.35), steel('shinchu', period=2), name='kanagu')

    def late():
        # 十文字の革帯と、真ん中の輪
        for r in (33, -33):
            for z in (-3.18, 2.94):
                ch.box((-.72, 14.2, z), (.72, 25.3, z + .24), strap(), rot=(0, 0, r), pivot=(0, 20.1, 0), name='tasuki')
        ch.torus((0, 20.1, -3.38), 1.15, .30, steel('shinchu', period=3), segs=10, ring=4, smooth=False, name='wa')
        ch.torus((0, 20.1, 3.38), 1.15, .30, steel('shinchu', period=3), segs=10, ring=4, smooth=False, name='wa')
        buckle(to, (-.2, 13.05, -3.12), size=(2.0, 1.9))
        # 腰に提げた鎖
        k.nomirror = True
    k.late.append(late)
    k.pouch(-1, r='kawa', at='hip', flap='kogecha', z=.6)


@wear('kusari_hakama')
def kusari_hakama(k):
    """鎖の草摺に革の前垂れ、膝に鉄の皿"""
    m = k.m
    lg, sh = m['leg_r'], m['shin_r']
    pants = cloth('sumi', fold=1.1, tone=.52)
    k.wrap('torso', 11.4, 12.6, leather('kuri'), .50, name='koshi')
    k.puff('leg_r', 5.4, 12.3, pants, .40, bottom=(1.06, 1.12), name='momo')
    k.puff('shin_r', 3.0, 6.6, pants, .46, bottom=(.92, .92), name='sune')
    # 鎖の垂れ
    lg.box((.10, 7.7, -2.9), (4.62, 12.3, -2.55), mail(IRON) + hem('kogecha', .4), rot=(5, 0, 0), pivot=(0, 12.3, -2.6), name='tare')
    lg.box((.10, 7.7, 2.55), (4.62, 12.3, 2.9), mail(IRON) + hem('kogecha', .4), rot=(-5, 0, 0), pivot=(0, 12.3, 2.6), name='tare')
    lg.box((4.42, 7.7, -2.8), (4.78, 12.3, 2.8), mail(IRON, tone=.48) + hem('kogecha', .4), rot=(0, 0, 6), pivot=(4.5, 12.3, 0), name='tare')
    # 革の草摺。二枚重ね
    for i, (y0, y1, z) in enumerate(((8.9, 11.2, -3.24), (10.4, 12.5, -3.46))):
        lg.box((.35, y0, z), (3.7, y1, z + .32), leather('kogecha', seed=i, wear=.9) + stitch('kawa', .3, 'btlr') + rivets([(.5, .5), (2.6, .5)], 'shinchu'), rot=(6, 0, 0), pivot=(0, 12.5, -3), name='kusazuri')
    lg.box((4.72, 8.4, -1.6), (5.05, 12.5, 1.6), leather('kogecha', seed=5, wear=.9) + stitch('kawa', .3, 'btlr') + rivets([(.5, .6), (2.4, .6)], 'shinchu'), rot=(0, 0, 7), pivot=(4.7, 12.5, 0), name='kusazuri')
    # 膝の皿
    sh.taper((.55, 4.7, -3.15), (3.55, 7.3, -2.3), steel('tetsu', angle=60) + hem(None, .3, sides='btlr', delta=.14, line=False) + worn('sabi', .4), top=(.78, .5), bottom=(.72, .5), shift=(0, .2), name='sara')
    k.wrap('shin_r', 5.6, 6.2, strap(edge='tb'), .56, name='himo')


@wear('kusari_tabi')
def kusari_tabi(k):
    """革を巻いた脛当てと草鞋"""
    k.foot_bone()
    k.tabi('sumi', 'wara', 'kawa')
    sh = k.m['shin_r']
    for e in k.m['foot_r'].elems:
        if e.name in ('foot', 'toe', 'toes'):
            for p in e.patches:
                p.grid = p.grid + (p.grid - V(1.95, 1.0, -.4)) * V(.07, .10, .06)
    k.puff('shin_r', .8, 4.6, leather('kogecha', wear=.9) + hem('kawa', .3, sides='tb'), .40, bottom=(.96, .96), name='kyahan')
    for i in range(3):
        x = .55 + i * 1.02
        sh.box((x, 1.2, -2.78), (x + .8, 4.9 - abs(i - 1) * .4, -2.36), steel('tetsu', angle=84, period=5, seed=i) + hem(None, .28, sides='tb', delta=.12, line=False) + rivets([(.25, .4), (.25, 2.7)], 'shinchu'), name='shino')
    for y in (1.75, 3.5):
        k.wrap('shin_r', y, y + .55, strap('kuri', edge='tb'), .56, name='himo')


# ==== 黒鉄の胴丸 =============================================================
U = 'kurourushi'


@layer
def kozane(c, w=1.05, seed=0, tone=.46):
    """小札。黒漆の細い板を横へ重ねた段。上に緒の穴、下に丸い札頭"""
    c.base(U, tone)
    k = max(3, int(round(w * c.dens)))
    x = c.si % k
    c.tone += np.where(x == 0, -.20, np.where(x == 1, .13, .04 * (1 - x / k)))
    c.tone[c.iy == 0] += .16
    c.tone[c.iy >= c.h - 1] -= .12
    c.tone += (c.n3(.8, seed, 2) - .5) * .10
    v = ((c.s * .4 - c.t * .3) % 9) / 9
    c.tone += .22 * (np.abs(v - .5) < .07)
    worn('hagane', .35, seed)(c)
    c.edge = .5


def odoshi(step=3.4, seed=0, full=False):
    """素懸威。二本ずつ寄せて掛けた組紐。隙間は透けて漆の札が見える。full で毛引き(一面の緒)"""
    def fn(c):
        c.base('itozome', .5)
        k = 3 if full else max(6, int(round(step * c.dens)))
        x = (c.si + (0 if full else k // 2)) % k
        on = x < 2 if full else (x == 0) | (x == 1) | (x == 3) | (x == 4)
        c.tone += np.where((x == 0) | (x == 3), .10, -.10)
        c.tone += np.where((c.iy + x) % 2 == 0, .10, -.10)
        c.tone += (c.n3(1.2, seed) - .5) * .12
        c.a[~on] = 0
        c.glow[on] = (rgb(0xFFE9C4) * (.5 + .9 * c.tone[..., None]))[on].clip(0, 1)      # 打たれた時に走る光（SoubiFx.DOUMARU）
        c.ga[on] = .7
        c.edge, c.ao = .1, .5
    return L(fn)


def hishi(seed=0):
    """裾の菱縫い。×の並び"""
    def fn(c):
        c.base('itozome', .56)
        k = 6
        x, y = c.si % k, c.iy
        m = (x == y + 1) | (x == 4 - y)
        c.a[~m | (y > 3)] = 0
        c.edge, c.ao = 0, 0
    return L(fn)


def dan(k, bone, frm, to, seed=0, last=False, lace=True, full=False, rot=(0, 0, 0), pivot=(0, 0, 0), faces='nsew', top=(1, 1), bottom=(1, 1), name='dan', grow=.10):
    """威した小札の一段。漆の板と、その外に掛かる染めた緒"""
    b = k.m[bone]
    a, e = np.minimum(V(frm), V(to)), np.maximum(V(frm), V(to))
    b.taper(a, e, kozane(seed=seed) + (hem('kinran', .3, sides='b', line=False) if last else L()), top=top, bottom=bottom, rot=rot, pivot=pivot, name=name)
    if lace:
        g = V(grow, 0, grow)
        fs = {q: odoshi(seed=seed, full=full) for q in faces}
        b.taper(a - g + V(0, .35, 0), e + g, {'*': None, **fs}, top=top, bottom=bottom, rot=rot, pivot=pivot, tint='ito', occlude=False, name=name + '_ito')


@wear('kurogane_kabuto', density={'*': 3})
def kurogane_kabuto(k):
    """筋鉢の兜。広がる錣、笹の葉三枚の前立、頬当て"""
    h, m = k.m['head'], k.m
    # 鉢。十六の筋
    prof = [(1.0, 35.3), (2.6, 35.0), (4.2, 34.0), (5.15, 32.4), (5.35, 30.4), (5.35, 29.8)]

    def suji(c):
        c.base(U, .48)
        n = 16
        f = (c.U * n) % 1
        c.tone += np.interp(f, [0, .08, .16, .5, 1], [.42, .34, -.16, .04, -.10])
        c.tone += .14 * (1 - c.V)
        c.fill('kinran', (np.abs(f - .5) < .10) & (np.abs((c.V * 5) % 1 - .5) < .14) & (c.V > .22), .6)
        c.edge = .1
    h.lathe(prof, L(suji), segs=16, square=.32, smooth=False, name='hachi')
    h.lathe([(.35, 36.4), (.85, 36.1), (1.35, 35.55), (1.5, 35.1)], steel('kinran', period=2), segs=8, smooth=False, name='tehen')
    # 腰巻と眉庇
    k.oval('head', [(5.42, 5.42, 30.7), (5.55, 5.55, 29.6)], steel('kurogane') + hem('kinran', .3, sides='tb', line=False), segs=16, square=.32, two_sided=False, name='koshimaki')
    h.surface([[(-5.1 + 10.2 * i / 6, 30.4 - .0 * i, -5.0 - .55 * math.sin(math.pi * i / 6)) for i in range(7)][::-1], [(-5.5 + 11 * i / 6, 29.35 - .15 * math.sin(math.pi * i / 6), -5.7 - 1.7 * math.sin(math.pi * i / 6)) for i in range(7)][::-1]],
              lacquer(U) + hem('kinran', .3, sides='b'), smooth=False, name='mabizashi')
    # 錣。四段に広がる
    for i in range(4):
        r0, r1 = 5.65 + i * .62, 6.45 + i * .68
        y1, y0 = 30.2 - i * 1.42, 28.3 - i * 1.42
        arc = (52 + i * 2, 308 - i * 2)
        k.oval('head', [(r0, r0 * .98, y1), (r1, r1 * .98, y0)], kozane(seed=i) + (hem('kinran', .34, sides='b', line=False) if i == 3 else L()), segs=16, square=.22, arc=arc, center=(0, .15), name='shikoro')
        k.oval('head', [(r0 + .10, r0 * .98 + .10, y1), (r1 + .10, r1 * .98 + .10, y0 + .32)], odoshi(seed=i), segs=16, square=.22, arc=arc, center=(0, .15), tint='ito', two_sided=False, occlude=False, name='shikoro_ito')
    # 吹返し
    h.box((5.0, 28.2, -5.0), (5.4, 31.0, -2.2), brocade() + hem('kinran', .34, sides='btlr', line=False), rot=(0, -38, 6), pivot=(5.2, 29, -3.2), name='fukigaeshi')
    # 頬当て
    ho = lacquer('kogecha', tone=.50) + hem('kinran', .28, sides='t', line=False)
    h.box((-4, 23.6, -4), (4, 25.7, .6), {'u': None, 's': None, '*': lacquer(U, tone=.5)}, inflate=.52, name='hoate')
    h.taper((3.85, 25.3, -4.55), (4.75, 28.2, -1.2), lacquer(U, tone=.52) + hem('kinran', .28, sides='t', line=False), top=(1, .55), shift=(0, .8), name='hoate')
    h.taper((-1.7, 23.0, -5.5), (1.7, 25.3, -4.4), lacquer(U, tone=.55), top=(1.15, .7), shift=(0, .15), name='ago')
    # 喉輪
    for i in range(2):
        dan(k, 'chest', (-3.6 - .4 * i, 22.9 - i * 1.1, -3.4 - .22 * i), (3.6 + .4 * i, 24.4 - i * 1.1, -2.95 - .22 * i), seed=20 + i, last=i == 1, faces='n', name='nodowa')

    def late():
        h.box((-1.0, 30.0, -6.15), (1.0, 31.8, -5.5), steel('kinran', period=3) + rivets([(.8, .8)], 'shu'), name='haraidate')
        for (tx, ty, w, bx) in ((0, 41.0, 2.0, 0), (4.3, 39.0, 1.7, .4), (-4.0, 38.2, 1.6, -.4)):
            leaf = steel('kinran', angle=90, period=4, tone=.56) + L(lambda c: c.tone.__setitem__(np.abs(c.U - .5) < .08, .24))
            h.petal((bx, 31.0, -6.0), (tx, ty, -6.6), w, leaf, normal=(0, 0, -1), curl=.8, n=6, shape=[(0, .30), (.4, 1), (.75, .62), (1, .05)], two_sided=True, name='maedate')
        # 忍緒
        h.box((-4.0, 23.2, -5.0), (4.0, 23.75, -4.55), rope('itozome', along='x', pitch=.8), tint='ito', name='shinobio')
        k.tassel('fusa_r', 'head', (.55, 23.0, -5.1), 1.5, .34, tint='ito', cord=.7)
        k.tassel('fusa_l', 'head', (-.55, 23.0, -5.1), 1.5, .34, tint='ito', cord=.95)
        # 後ろの総角
        h.torus((0, 31.0, 5.9), .75, .22, steel('kinran', period=3), segs=8, ring=4, smooth=False, name='kan')
        for s in (1, -1):
            h.torus((s * 1.0, 30.2, 6.05), .72, .24, rope('itozome', pitch=.7), segs=8, ring=4, smooth=False, tint='ito', name='agemaki')
    k.late.append(late)


@wear('kurogane_doumaru')
def kurogane_doumaru(k):
    """小札を緒で威した胴に、大きな袖と篠の籠手"""
    m = k.m
    ch, to, a, f = m['chest'], m['torso'], m['arm_r'], m['forearm_r']
    # 下の直垂
    under = cloth('nuregarasu', fold=.9)
    k.wrap('chest', 18, 24.06, under, .34, name='under')
    # 胸板・押付板
    for z0, z1, s in ((-3.35, -2.6, 1), (2.6, 3.2, -1)):
        ch.taper((-3.5, 21.6, z0), (3.5, 24.1, z1), brocade() + hem('kinran', .34, sides='btlr', line=False), top=(1.06, 1), shift=(0, .18 * s), name='munaita')
    ch.box((3.05, 23.7, -2.9), (4.1, 24.55, 2.9), leather('kogecha') + hem('kinran', .3, sides='tb', line=False), name='watagami')
    ch.cbox((3.55, 23.9, -3.2), (.75, 1.2, .5), steel('kinran', period=2), name='kohaze')
    # 胴の段
    for i in range(3):
        g = .72 + .05 * i
        dan(k, 'chest', (-4 - g, 20.6 - i * 1.45, -2 - g), (4 + g, 22.3 - i * 1.45, 2 + g), seed=i, full=i == 0, name='dou')
    for i in range(3):
        g = .84 - .03 * i
        dan(k, 'torso', (-4 - g, 16.4 - i * 1.45, -2 - g), (4 + g, 18.2 - i * 1.45, 2 + g), seed=i + 3, name='dou')
    k.wrap('torso', 12.0, 13.7, cloth('shu', fold=.6) + hem(None, .3, sides='tb', delta=.12), .92, name='uwaobi')
    # 大袖。肩から緒で吊る
    m.bone('sode_r', 'arm_r', (8.2, 24.4, 0))
    m['sode_r'].taper((4.9, 24.0, -3.6), (9.6, 24.9, 3.6), brocade() + hem('kinran', .34, sides='tblr', line=False), top=(.92, .94), rot=(0, 0, -14), pivot=(6.5, 24.4, 0), name='kanmuri')
    for i in range(5):
        x = 8.85 + i * .30
        dan(k, 'sode_r', (x, 22.6 - i * 1.55, -3.7 - .10 * i), (x + .42, 24.5 - i * 1.55, 3.7 + .10 * i), seed=i + 8, last=i == 4, full=i == 0, faces='nse', rot=(0, 0, 7), pivot=(8.9, 24.5, 0), name='oosode')
    # 籠手
    k.puff('arm_r', 17.9, 23.8, under, .40, name='kote_sode')
    k.puff('forearm_r', 15.6, 19.4, cloth('nuregarasu', fold=1.0), .44, name='kote_sode')
    k.puff('forearm_r', 17.6, 19.2, mail('tetsu'), .60, name='kote_kusari')
    k.puff('forearm_r', 14.6, 17.4, lacquer(U, tone=.5), .52, name='kote_tsutsu')
    for i in range(4):
        z = -2.15 + i * 1.10
        f.box((8.50, 14.7, z), (8.95, 18.0 - .25 * (i % 3 == 0), z + .85), steel('kurogane', angle=84, period=5, seed=i) + hem('kinran', .28, sides='tb', line=False) + worn(amount=.5, seed=i), name='shino')
    for z in (-2.78, 2.42):
        for x in (4.5, 6.2):
            f.box((x, 14.8, z), (x + 1.25, 17.5, z + .36), steel('kurogane', angle=84, period=5, seed=x) + hem('kinran', .28, sides='tb', line=False), name='shino')
    for y in (14.75, 16.6):
        k.wrap('forearm_r', y, y + .5, rope('itozome', along='x', pitch=.8), .98, tint='ito', name='himo')
    k.puff('hand_r', 12.7, 15.0, lacquer(U, tone=.5) + hem('kinran', .3, sides='b', line=False), .46, faces='nse', name='tekkou')
    # 草摺。脚と一緒に動く
    lg = m['leg_r']
    for i in range(4):
        y1 = 12.3 - i * 1.42
        dan(k, 'leg_r', (.18, y1 - 1.75, -3.3 - .06 * i), (4.35 + .10 * i, y1, -2.92 - .06 * i), seed=i + 14, last=i == 3, full=i == 3, faces='n', rot=(9, 0, 0), pivot=(0, 12.4, -3), name='kusazuri')
        dan(k, 'leg_r', (.18, y1 - 1.75, 2.92 + .06 * i), (4.35 + .10 * i, y1, 3.3 + .06 * i), seed=i + 18, last=i == 3, full=i == 3, faces='s', rot=(-9, 0, 0), pivot=(0, 12.4, 3), name='kusazuri')
        dan(k, 'leg_r', (4.62 + .05 * i, y1 - 1.75, -2.8), (5.0 + .05 * i, y1, 2.8), seed=i + 22, last=i == 3, full=i == 3, faces='e', rot=(0, 0, 13), pivot=(4.7, 12.4, 0), name='kusazuri')

    def late():
        # 背の総角
        z = 3.55
        ch.torus((0, 21.6, z), .8, .24, steel('kinran', period=3), segs=8, ring=4, smooth=False, name='kan')
        for s in (1, -1):
            ch.torus((s * 1.45, 20.6, z + .15), 1.05, .34, rope('itozome', pitch=.8), segs=9, ring=4, smooth=False, tint='ito', name='agemaki')
        ch.cbox((0, 20.4, z + .15), (1.2, 1.2, .8), rope('itozome', pitch=.7), tint='ito', rot=(0, 0, 45), name='agemaki')
        k.tassel('fusa_a', 'chest', (.55, 19.8, z + .2), 2.6, .5, tint='ito', cord=1.4)
        k.tassel('fusa_b', 'chest', (-.55, 19.8, z + .2), 2.6, .5, tint='ito', cord=2.0)
        # 上帯の結び
        to.cbox((.0, 12.85, -3.15), (1.6, 1.3, .7), cloth('shu', fold=.5), rot=(0, 0, 8), name='musubi')
        for s in (1, -1):
            to.taper((s * .5, 12.2, -3.45), (s * 2.9, 13.7, -2.95), cloth('shu', fold=.7), rot=(0, 0, s * 14), name='musubi')
        k.tails('obi_a', 'torso', (.5, 12.4, -3.35), (.25, -2.0, -.25), 2, .6, cloth('shu', fold=.6), end=hem(None, .4))
        k.tails('obi_b', 'torso', (-.4, 12.4, -3.35), (-.2, -1.6, -.2), 2, .6, cloth('shu', fold=.6), end=hem(None, .4))
    k.late.append(late)


@wear('kurogane_haidate')
def kurogane_haidate(k):
    """佩楯。腿の前を小札の前掛けで覆う"""
    m = k.m
    lg, sh = m['leg_r'], m['shin_r']
    hk = cloth('nuregarasu', fold=1.0)
    k.wrap('torso', 11.4, 12.6, hk, .44, name='koshi')
    k.puff('leg_r', 5.4, 12.3, hk + pleat(1.5, .10, .18).on(lambda c: c.face in 'ns'), .42, bottom=(1.12, 1.2), name='momo')
    k.puff('shin_r', 3.4, 6.7, hk, .58, bottom=(.88, .88), name='hiza')
    lg.box((.25, 5.6, -3.02), (4.3, 11.6, -2.72), brocade() + hem('kinran', .34, sides='btlr', line=False), rot=(2, 0, 0), pivot=(0, 12, -2.8), name='haidate')
    for i in range(3):
        dan(k, 'leg_r', (.45, 8.4 - i * 1.25, -3.30), (4.1, 10.0 - i * 1.25, -2.98), seed=30 + i, last=i == 2, faces='n', rot=(2, 0, 0), pivot=(0, 12, -2.8), name='haidate')
    k.wrap('leg_r', 6.4, 6.9, rope('itozome', along='x', pitch=.8), .86, tint='ito', name='himo')


@wear('kurogane_suneate')
def kurogane_suneate(k):
    """立挙の付いた篠臑当と、毛沓"""
    m = k.m
    k.foot_bone()
    b, sh = m['foot_r'], m['shin_r']
    ke = fur('kuro', tone=.56, length=1.2)
    b.taper((.06, .0, -2.6), (4.25, 1.9, 2.45), {'d': leather('kuri', tone=.4), '*': ke}, top=(.94, .92), name='kegutsu')
    b.taper((.16, .0, -3.9), (4.1, 1.35, -2.4), {'d': leather('kuri', tone=.4), 's': None, '*': ke}, top=(.86, .62), shift=(0, .3), name='kegutsu')
    b.box((.04, 0, -3.95), (4.27, .35, 2.5), leather('kuri', tone=.42), name='sole')
    k.puff('shin_r', .9, 5.0, cloth('nuregarasu', fold=.4), .36, name='shita')
    k.puff('shin_r', 1.6, 2.6, ke, .62, name='ke')
    for i in range(3):
        x = .28 + i * 1.28
        sh.box((x, 1.7, -2.95 - .12 * (i == 1)), (x + 1.08, 5.0, -2.45), steel('kurogane', angle=84, period=5, seed=i) + hem('kinran', .3, sides='tb', line=False) + worn(amount=.5, seed=i), name='shino')
    for i in range(3):
        z = -2.0 + i * 1.28
        sh.box((4.25, 1.8, z), (4.72, 4.9, z + 1.08), steel('kurogane', angle=84, period=5, seed=i + 4) + hem('kinran', .3, sides='tb', line=False) + worn(amount=.5, seed=i), name='shino')
    # 立挙。膝の前に立つ板
    sh.taper((.1, 4.6, -3.45), (4.15, 7.6, -2.75), lacquer(U, tone=.5) + hem('kinran', .34, sides='tlr', line=False) + rivets([(1.9, 1.1)], 'kinran', 2), top=(.74, .7), shift=(0, -.30), name='tateage')
    for y in (2.3, 4.2):
        k.wrap('shin_r', y, y + .5, rope('itozome', along='x', pitch=.8), 1.0 if y < 3 else .98, tint='ito', name='himo')
