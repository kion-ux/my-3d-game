"""定番の型20術の道具と生き物の模型。

    tools/dev/heavy.sh python3 tools/nk/content/fx_teiban.py [名前…] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves
from nk.fxkit import base, core, loft, planes, strokes
from nk.mathx import smoothstep
from nk.model import Model, V
from nk.paint import (cloth, dirt, fur, gold, grad, hole, lacquer, layer, paper, rope, sand, steel, stone, straw, wagara, wood)

# ================================================================ 変化: 柿の葉・狸の尾・茶釜
KAKI = (0x4A3A14, 0xB2561E, 0xF0B050)
KAKI_AO = (0x2C3A14, 0x6E7E2A, 0xC2C468)


@layer
def kakinoha(c):
    """柿の葉: 中肋と弓なりの側脈、青みの残る根元から朱へ、黒い斑と虫食いの穴"""
    u, v = c.U * 2 - 1, c.V                                   # v: 0=根元 1=先
    c.base(KAKI, .52)
    n = c.n3(.5, 3, 2)
    c.fill(KAKI_AO, (v + n * .5 + np.abs(u) * .25) < .42)
    side = (v * 6.2 - np.abs(u) ** 1.35 * 1.7) % 1
    c.tone += np.where(side < .13, .17, np.where(side < .26, -.07, .02 * np.sin(side * 6)))
    c.tone += .10 * n - .10 * np.abs(u) ** 3
    c.tone = np.where(np.abs(u) < .06, .86, np.where(np.abs(u) < .12, c.tone - .12, c.tone))
    for x, y, r in ((.44, .30, .09), (-.52, .62, .07), (.20, .74, .05), (-.24, .20, .045)):
        d = np.hypot((u - x) * .62, (v - y))
        c.tone = np.where(d < r * 1.7, .14, c.tone)
    keep = np.ones_like(c.tone, bool)
    for x, y, r in ((.44, .30, .06), (-.52, .62, .05), (.80, .55, .075)):
        keep &= np.hypot((u - x) * .62, (v - y)) > r * (1 + .3 * np.sin(np.arctan2(v - y, u - x) * 5))
    c.a[~keep] = 0


def kaki_no_ha():
    """柿の葉。原点は葉の付け根、先は +Z、表は +Y。長さ 9px"""
    m = Model('jutsu/kaki_no_ha', density=5, seed=3, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    ts = np.linspace(0, 1, 9)
    w = np.interp(ts, (0, .12, .35, .6, .82, .94, 1), (.25, 2.0, 3.3, 3.1, 1.8, .7, .05))
    g = [[(x * wi, .35 + 1.0 * math.sin(t * 2.6) + .55 * abs(x) ** 1.5 * (1 - t * .4) - 1.1 * t * t, t * 9.0) for x in (-1, -.5, 0, .5, 1)] for t, wi in zip(ts, w)]
    r.surface(g, kakinoha(), two_sided=True, name='ha')
    r.tube([(0, .4, .2), (0, .1, -1.2), (.2, -.5, -2.3)], [.24, .22, .34], base(.3, KAKI), segs=5, n=3)
    return m


TANUKI = (0x3A2416, 0x8A5E38, 0xD0A46C)
KURO_GE = (0x140E0C, 0x2E221C, 0x584438)


@layer
def shima(c, i, n):
    """尾の縞。先と、二つの輪が黒い"""
    t = (i + c.V) / n
    c.fill(KURO_GE, ((t > .30) & (t < .44)) | ((t > .60) & (t < .74)) | (t > .90))


def tanuki_o():
    """狸の尾。原点が付け根、後ろ(+Z)の少し上へ伸びる。長さ 15px、中ほどがふっくら"""
    m = Model('jutsu/tanuki_o', density=3, seed=9, max_size=256)
    m.bone('root', None, (0, 0, 0))
    n = 5
    P = [V(0, 0, 0), V(0, .9, 2.6), V(0, 2.3, 5.6), V(0, 4.2, 8.6), V(0, 6.6, 11.2), V(0, 9.2, 13.0)]
    R = [1.15, 2.5, 3.35, 3.4, 2.5, .25]
    ch = m.chain('o', 'root', P, dyn='tail')
    for i, b in enumerate(ch):
        a, z = P[i], P[i + 1]
        ov = (z - a) * .22
        r0, r1 = R[i], R[i + 1]
        b.tube([a - ov * (i > 0), (a + z) / 2, z], [r0 * (.96 if i else 1), (r0 + r1) / 2 + .35, r1], fur(TANUKI, .50, 1.7, seed=i, lie='down') + shima(i, n), segs=8, n=3, name='ke%d' % i)
        # 輪郭をほぐす毛の束
        for k in range(8 if i < 4 else 4):
            an = math.tau * k / 8 + i * .7
            out = V(math.cos(an), math.sin(an) * .9, 0)
            p = (a + z) / 2 + out * (r0 + r1) / 2 * .86
            b.petal(p, p + out * 1.5 + norm3(z - a) * 3.4, 2.3, fur(TANUKI, .56, 1.6, seed=k) + shima(i, n), normal=out, curl=.5, n=2, name='fusa')
    return m


def norm3(v):
    return v / np.linalg.norm(v)


TETSU = (0x17171C, 0x3A3A42, 0x86848C)


@layer
def arare(c, rows=5):
    """南部の霰: 粒の並びと、赤みの錆"""
    a = np.arctan2(c.P[..., 2], c.P[..., 0]) / math.tau
    y = c.P[..., 1]
    col = 30
    row = np.floor(y / 1.15)
    d = np.hypot(((a * col + .5 * (row % 2)) % 1 - .5) * 1.5, (y / 1.15) % 1 - .5)
    lit = ((a * col + .5 * (row % 2)) % 1 - .5) * -.5 + ((y / 1.15) % 1 - .5) * .6
    band = (y > 4.4) & (y < 9.6)
    c.tone = np.where(band & (d < .36), c.tone + .16 + lit * .5, np.where(band, c.tone - .07, c.tone))
    c.fill((0x3A1A10, 0x7A3A20, 0xB87040), c.n3(.35, 5, 2) > .66)


def chagama():
    """茶釜。原点は底の中心。直径 13px、高さ 13px。化け損ねた狸の耳のような二つの鐶付"""
    m = Model('jutsu/chagama', density=4, seed=17, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    fe = steel(TETSU, tone=.44, scratch=.2, seed=3)
    r.lathe([(3.9, 11.2), (4.6, 10.7), (6.1, 9.7), (6.9, 7.8), (7.0, 6.0), (6.4, 4.1), (5.2, 2.6), (4.2, 1.4), (4.4, .5), (4.0, 0)], fe + arare(), segs=16, caps=(False, True), name='dou')
    r.lathe([(7.0, 5.5), (8.1, 5.2), (8.2, 4.8), (6.9, 4.5)], fe + grad(-.1), segs=16, name='tsuba')
    f = m.bone('futa', 'root', (0, 11, 0))
    f.lathe([(0, 12.6), (2.2, 12.4), (4.0, 11.7), (4.3, 11.2), (4.1, 10.9)], steel((0x3A2A14, 0x8A6A34, 0xE0C070), tone=.5, scratch=.3, seed=6), segs=14, name='futa')
    f.lathe([(0, 14.4), (.9, 14.1), (1.2, 13.5), (.7, 12.9), (.8, 12.3)], gold(), segs=8, name='tsumami')
    for s in (-1, 1):
        r.tube([(s * 5.4, 9.0, 0), (s * 6.4, 10.2, 0), (s * 7.2, 10.0, 0), (s * 7.0, 8.4, 0)], [.9, .8, .7, .7], fe, segs=6, n=4, name='kan')
        r.torus((s * 7.9, 7.2, 0), 1.7, .34, steel(tone=.55, seed=8), segs=10, axis='z')
    return m


# ================================================================ 畳
IGUSA = (0x5E6A30, 0xAFAE62, 0xE4DDA0)
HERI = (0x10182E, 0x22345E, 0x4C68A0)


@layer
def igusa(c, seed=0):
    """い草の目: 横に走る細い畝を、縦糸が一定の間で締める。日に焼けた所と、擦れて毛羽立った所"""
    x, y = c.X, c.Y
    c.base(IGUSA, .52)
    c.tone += np.where(y % 2 < 1, .055, -.055)
    warp = (x + (np.floor(y / 2) % 2) * 3) % 6
    c.tone += np.where(warp < 1, -.12, np.where(warp < 2, .05, 0))
    n = c.n3(.16, seed + 2, 2)
    c.fill((0x6E6430, 0xBEAE64, 0xEAE0A4), n > .70)
    c.tone += .16 * (n - .5)
    w = c.n3(.5, seed + 5, 2)
    c.tone = np.where((w > .72), c.tone + .07, c.tone)
    k = c.n3(.9, seed + 7, 1)
    c.fill((0x4A3A1C, 0x86703A, 0xB89C5C), k > .86)


@layer
def heri(c, seed=0):
    """畳縁: 藍の地に、七宝を金糸で織る。角は擦り切れて白い糸"""
    c.base(HERI, .5)
    c.tone += np.where((c.X + c.Y) % 2 < 1, .03, -.03)
    q, p = (c.Y / 6.0) % 1, c.X / max(c.w if hasattr(c, 'w') else c.X.max() + 1, 1)
    d = np.minimum(np.hypot(q - .5, (p - .5) * .9), np.hypot((q + .5) % 1 - .5, (p - .5) * .9 + .01))
    c.fill((0x7A5522, 0xC79A45, 0xF2D88A), (np.abs(d - .36) < .075) | (d < .09), .56)
    c.fill((0x8A8472, 0xCFC6AC, 0xF4EEDC), c.n3(.8, seed + 3, 1) > .84)


def tatami():
    """畳一枚。原点は手前の下の辺の中央、寝かせた形で奥(-Z)へ 32px、幅 16px、厚み 2.6px"""
    m = Model('jutsu/tatami', density=2, seed=23, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    wara = straw(tone=.42, axis='x', bind=3.2) + dirt(height=1.4)
    r.box((-6.2, 0, -32), (6.2, 2.5, 0), {'u': igusa(), 'd': straw((0x5A4222, 0x9A7A44, 0xCDB078), tone=.42, axis='y', bind=4), 'side': wara, '*': wara}, name='toko')
    for s in (-1, 1):
        r.box((s * 6.2, 0, -32), (s * 8, 2.56, 0), {'u': heri(3 + s), 'd': cloth((0x10182E, 0x22345E, 0x4C68A0), tone=.35), '*': cloth((0x10182E, 0x1E2E54, 0x3E568A), tone=.45)}, name='heri')
    # 裏を通る綴じ糸と、ほつれたい草
    for z in (-5, -11, -17, -23, -28.5):
        r.tube([(-7.6, -.12, z), (0, -.22, z + .6), (7.6, -.12, z)], .22, rope('hotai', tone=.5), segs=4, n=3)
    rnd = np.random.default_rng(4)
    for i in range(15):
        x, z = rnd.uniform(-6, 6), (-32.0 if i % 2 else 0)
        s = -1 if z else 1
        r.petal((x, 2.3, z), (x + rnd.uniform(-1.4, 1.4), 2.3 + rnd.uniform(.2, 1.6), z + s * rnd.uniform(1.0, 2.6)), .34, base(.62, IGUSA), normal=(0, 1, 0), curl=rnd.uniform(-.8, .8), n=2, name='hotsure')
    m.locator('ue', 'root', (0, 1.2, -32))
    m.locator('naka', 'root', (0, 2.6, -16))
    return m


# ================================================================ 鼠算: 算盤の玉
@layer
def sumi_dama(c):
    """墨で描いた玉: 筆の回る筋と、かすれの白"""
    a = np.arctan2(c.P[..., 2], c.P[..., 0])
    c.base(B.GREY, .34)
    c.tone += .10 * np.sin(c.P[..., 1] * 9 + a * 2) + .16 * smoothstep(.2, .9, c.n3(.5, 3, 2) + .25 * np.sin(a * 2))


def soroban_tama():
    """算盤の玉ひとつ。軸は Y、原点が芯。幅 16px"""
    m = Model('jutsu/soroban_tama', density=2, seed=5, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    r.lathe([(1.4, 3.6), (2.4, 3.5), (7.2, .7), (8.0, 0), (7.2, -.7), (2.4, -3.5), (1.4, -3.6)], sumi_dama(), segs=14, name='tama')
    return m


KOKUTAN = (0x120A0A, 0x33201A, 0x7A4C38)


def soroban_waku():
    """大算盤の枠。原点は下の框の中央、左右 86px・高さ 46px（描く時は2倍）。竹の軸が8本、玉は別の模型。角に真鍮、上の框に天の梁"""
    m = Model('jutsu/soroban_waku', density=1.5, seed=41, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    yoko, tate = wood(KOKUTAN, axis='x', tone=.46, seed=2), wood(KOKUTAN, axis='y', tone=.44, seed=5)
    for y in (0, 43):
        r.box((-43, y, -3), (43, y + 3.6, 3), yoko, name='kamachi')
        r.box((-43.4, y + 1.3, -3.3), (43.4, y + 2.3, 3.3), lacquer((0x3A0E0A, 0x8A2A1C, 0xE07050), tone=.5), name='shu')
    for x in (-43, 39.4):
        r.box((x, 3.6, -2.7), (x + 3.6, 43, 2.7), tate, name='tsuma')
    r.box((-39.4, 34.6, -1.7), (39.4, 36.4, 1.7), wood((0x4A3A22, 0xA88858, 0xE8D0A0), axis='x', tone=.5, seed=9), name='hari')
    for i in range(8):
        x = (i - 3.5) * 9.6
        r.tube([(x, 3, 0), (x, 20, 0), (x, 43.4, 0)], .62, wood((0x4A3414, 0xA8843C, 0xEAD08A), axis='y', tone=.55, seed=i), segs=6, n=2, name='jiku')
        if i % 3 == 1:                                    # 位取りの点
            r.lathe([(0, .25), (.7, .2), (.75, 0)], gold(), center=(x, 36.4, 0), segs=6, name='ten')
    for x in (-1, 1):
        for y in (0, 43):
            r.box((min(x * 43.7, x * 37), y - .3, -3.5), (max(x * 43.7, x * 37), y + 3.9, 3.5), gold(tone=.46), name='kado')
    return m


def soroban_ore():
    """算盤の欠片: ささくれた框に、折れた竹の軸が二本"""
    m = Model('jutsu/soroban_ore', density=1.5, seed=43, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    k = wood(KOKUTAN, axis='x', tone=.46, seed=12)
    r.box((-6.5, -1.6, -2.6), (5.5, 1.6, 2.6), k, name='kamachi')
    r.taper((5.4, -1.6, -2.6), (9.5, .9, 1.4), k, top=(.3, .5), name='togeR')
    r.taper((-9.0, -.7, -1.2), (-6.4, 1.6, 2.6), k, top=(.4, .4), name='togeL')
    r.box((-6.6, -.4, -2.9), (5.6, .5, 2.9), lacquer((0x3A0E0A, 0x8A2A1C, 0xE07050), tone=.5), name='shu')
    for x, h, b in ((-3.4, 8.5, 1.2), (3.2, 5.0, -1.8)):
        r.tube([(x, 1, 0), (x + b * .3, h * .6, 0), (x + b, h, .4)], .62, wood((0x4A3414, 0xA8843C, 0xEAD08A), axis='y', tone=.55, seed=3), segs=6, n=2, name='jiku')
    return m


# ================================================================ 飯綱: 管狐の頭
KUDA = [0, 0x20242C, .3, 0x6A7280, .55, 0xB8B4A8, .8, 0xF2E8D2, 1, 0xFFFFFF]


def kudagitsune():
    """管狐の頭。首の芯が原点（FxSerpent が胴へ合わせる）。鼻の細い、いたちのような小さな狐。頬に二筋の紋、長い髭"""
    m = Model('jutsu/kudagitsune', density=3, seed=33, max_size=512)
    neck = m.bone('neck')
    head = m.bone('head', 'neck', (0, 0, 1))
    jaw = m.bone('jaw', 'head', (0, -1.6, -5))
    kao = base(.60) + strokes(5, .09, .6) + planes(.10)
    loft(head, [(-20.5, -.6, .7, .6, .5, .1), (-19.4, -.5, 1.3, 1.1, .8, .1), (-16, -.1, 2.0, 1.7, 1.2, .1), (-12, .5, 3.2, 2.7, 1.9, .1), (-8, 1.0, 5.6, 4.2, 3.0, .05), (-4, .8, 6.5, 5.0, 4.6, 0), (0, .2, 6.3, 5.6, 5.4, 0), (4, 0, 5.8, 5.9, 5.8, 0)], kao, segs=14, density=3)
    loft(jaw, [(-18.6, -1.7, .6, .2, .5, .1), (-14, -1.7, 1.5, .3, .9, .1), (-9, -1.9, 2.6, .5, 1.5, 0), (-5, -2.2, 3.4, .8, 2.0, 0)], base(.48) + strokes(3, .06, .5), segs=8, density=2)
    head.lathe([(0, .7), (.7, .45), (.8, 0), (0, -.6)], base(.12), center=(0, 0, -20.6), segs=6, name='hana')
    s = m.bone('side_r', 'head', (0, 0, 0))
    # 目: 笑ったような細い三日月
    s.petal((1.9, 1.7, -14.4), (4.9, 3.6, -8.8), 1.15, core(.96), normal=(.7, .55, -.4), curl=.5, cup=.1, name='me')
    s.petal((3.0, .1, -12.5), (6.4, -.9, -6.0), .9, base(.16), normal=(.9, .1, -.3), curl=.4, name='hoo1')
    s.petal((2.8, -1.0, -11.5), (5.8, -2.4, -5.6), .75, base(.16), normal=(.9, -.2, -.3), curl=.4, name='hoo2')
    e = m.bone('mimi_r', 'side_r', (3.6, 4.6, -4.6), dyn='ear')
    e.petal((3.2, 4.2, -4.8), (6.2, 13.4, -2.0), 4.6, base(.52) + strokes(4, .1, .6), normal=(.2, .1, -1), cup=-.9, curl=.8, n=5, shape=[(0, .8), (.3, 1), (.7, .62), (1, .04)], name='mimi')
    e.petal((3.4, 4.8, -5.2), (5.8, 11.4, -3.0), 2.4, base(.20), normal=(.2, .1, -1), cup=-.4, curl=.6, n=4, shape=[(0, .8), (.3, 1), (.7, .6), (1, .04)], name='mimi_naka')
    for i, (y, l) in enumerate(((.4, 9), (-.4, 10), (-1.1, 8))):
        h = m.bone(f'hige{i}_r', 'side_r', (1.6, y, -17.4), dyn='hair_long')
        h.tube([(1.5, y, -17.4), (5.0, y + .6 - i * .5, -16.0), (1.6 + l, y + .4 - i * 1.4, -11.5)], [.22, .16, .04], base(.88), segs=4, n=4)
    m.mirror()
    m.locator('hana', 'head', (0, -.5, -21))
    return m


def kudagitsune_o():
    """管狐の尾。原点が付け根、後ろ(+Z)へ。三つに割れた筆のような尾"""
    m = Model('jutsu/kudagitsune_o', density=1, seed=35, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    for k, (dx, dy, l) in enumerate(((0, 0, 40), (5, 2.5, 32), (-5, 2.5, 32))):
        P = [V(dx * t ** 1.4 * 1.6, dy * t * 2 + 3 * math.sin(t * 3), l * t) for t in (0, .28, .56, .8, 1)]
        ch = m.chain(f'o{k}', 'root', P, dyn='scarf')
        R = [3.0, 4.6, 5.0, 3.0, .1]
        for i, b in enumerate(ch):
            b.tube([P[i] - (P[i + 1] - P[i]) * .15 * (i > 0), (P[i] + P[i + 1]) / 2, P[i + 1]], [R[i], (R[i] + R[i + 1]) / 2 + .3, R[i + 1]], base(.58 if i < 3 else .84) + strokes(6, .13, .5), segs=8, n=3)
    return m


def fuda_skins():
    B.back_skin('jutsu/kudagitsune_se', 128, 128, pitch=16, width=17, keel=.03, d=.10, flank=.06, tone=.52)
    B.belly_skin('jutsu/kudagitsune_hara', plates=2, d=.05, lit=.72)


# ================================================================ 眠り猫: 彩色のはげた木彫りの三毛
KI_JI = (0x4A2E18, 0x96683C, 0xD2A66C)
GOFUN = (0x8C8272, 0xDCD2BC, 0xFFF8E8)
BENI_TUTI = (0x5A2412, 0xB05A28, 0xE09A58)
NIKAWA = (0x1C1A1E, 0x3A363C, 0x6E6870)


@layer
def saishiki(c, seed=0, mike=True, r=GOFUN, tone=.66, hage=.70):
    """胡粉を塗った木彫り。三毛の斑、鑿の跡、はげて覗く木地と、縁に残る膠の線"""
    c.base(r, tone)
    c.tone += .15 * c.WN[..., 1] - .05 * np.abs(c.WN[..., 0])
    if mike:
        n = c.n3(.135, seed + 1, 1)
        m = c.n3(.120, seed + 9, 1)
        c.fill(BENI_TUTI, n > .60)
        c.fill(NIKAWA, (m > .62) & (n <= .64))
        c.tone += np.where((np.abs(n - .60) < .02) | ((np.abs(m - .62) < .02) & (n <= .64)), -.10, 0)
    # 鑿: 短く反った削り目
    k = np.sin(c.P[..., 0] * 2.1 + c.P[..., 2] * 1.3 + 2.2 * c.n3(.3, seed + 3, 1)) * np.sin(c.P[..., 1] * 1.9 - c.P[..., 2] * .8)
    c.tone += np.where(k > .62, .07, np.where(k < -.70, -.08, 0))
    # はげ: 木地の色と、流れる木目
    h = c.n3(.50, seed + 5, 3) + .10 * c.n3(1.6, seed + 6, 1)
    w = h > hage
    c.fill(KI_JI, w, np.clip(.52 + .16 * np.sin((c.P[..., 1] * 2.2 + c.P[..., 0] * .6 + 1.6 * c.n3(.2, seed + 7, 2)) * 3.0) + .10 * c.WN[..., 1], 0, 1))
    c.tone += np.where((h > hage - .02) & ~w, -.16, 0)


def nemurineko():
    """欄間から抜け出たような木彫りの三毛猫。雲形の板の上で丸くなる。原点は板の下の中心、顔は -Z。幅 22px、猫の高さ 9px。傍らに牡丹"""
    m = Model('jutsu/nemurineko', density=4, seed=61, max_size=1024)
    dai = m.bone('dai', None, (0, 0, 0))
    ita = wood(KI_JI, axis='x', tone=.46, seed=4) + dirt(height=.8)
    # 雲形の台
    for x, z, r, h in ((0, 0, 8.6, 1.7), (-7.2, 1.4, 5.0, 1.4), (7.4, .8, 5.2, 1.5), (-3.6, -4.4, 4.6, 1.25), (4.6, -4.2, 4.8, 1.3)):
        dai.lathe([(r * .9, h), (r, h * .6), (r * .92, 0)], ita, center=(x, 0, z), segs=14, caps=(True, True), name='kumo')
    for x, z, r in ((-7.6, 1.6, 2.7), (7.8, 1.0, 2.8)):
        dai.torus((x, 1.55, z), r, .34, saishiki(5, False, (0x2A4A44, 0x5E8A7C, 0xA8C8B4), .5, .64), segs=12, axis='y', arc=(20, 330), name='uzu')
    k = m.bone('karada', 'dai', (0, 1.5, 0))
    ke = saishiki(1)
    # 胴: 丸めた背
    loft(k, [(-5.4, 4.2, 2.6, 2.4, 2.4, .05, -.4), (-4.0, 4.6, 4.3, 3.6, 3.1, .05, -.3), (-1.0, 5.0, 5.7, 4.6, 3.5, .06, 0), (2.4, 4.9, 6.1, 4.7, 3.4, .06, .3), (5.2, 4.3, 5.0, 3.8, 2.8, .04, .3), (7.0, 3.6, 2.6, 2.0, 1.8, 0, .2)], ke, segs=14, density=4, name='dou')
    # 腿と後ろ足
    for sx in (-1, 1):
        k.tube([(sx * 4.4, 2.4, 4.6), (sx * 5.9, 3.6, 2.4), (sx * 5.6, 2.6, -.2)], [2.4, 2.9, 1.5], ke, segs=9, n=5, name='momo')
        k.tube([(sx * 5.5, 1.9, .6), (sx * 5.2, 1.55, -2.0), (sx * 4.8, 1.5, -3.4)], [1.05, 1.0, .75], ke, segs=7, n=3, name='ato')
    # 前足: 揃えて重ねる
    mae = saishiki(12, hage=.66)
    k.tube([(-3.4, 3.2, -3.6), (-3.0, 1.7, -6.0), (.6, 1.35, -7.2)], [1.7, 1.25, 1.05], mae, segs=8, n=5, name='mae')
    k.tube([(3.3, 3.2, -3.6), (3.4, 1.8, -5.8), (.4, 1.75, -8.1)], [1.7, 1.25, 1.10], mae, segs=8, n=5, name='mae')
    # 尾は腹の前へ巻く
    P = [V(.6, 3.0, 7.0), V(5.6, 2.6, 7.4), V(8.6, 2.2, 3.4), V(8.0, 2.0, -1.4), V(5.4, 2.0, -5.2)]
    ch = m.chain('o', 'karada', P)
    for i, b in enumerate(ch):
        b.tube([P[i] - (P[i + 1] - P[i]) * .12 * (i > 0), (P[i] + P[i + 1]) / 2 + V(.3, .1, 0), P[i + 1]], [1.15, 1.3, 1.1 if i < 3 else .55], saishiki(20 + i, hage=.68), segs=8, n=4, name='o')
    # 頭
    kb = m.bone('kubi', 'karada', (0, 5.6, -3.4))
    a = m.bone('atama', 'kubi', (0, 5.4, -4.8))
    kao = saishiki(33, hage=.73)
    loft(a, [(-9.9, 3.9, 1.0, .7, .5, .1), (-9.4, 4.0, 1.8, 1.2, .9, .1), (-8.5, 4.6, 3.1, 2.3, 1.7, .1), (-7.0, 5.2, 4.0, 3.2, 2.3, .06), (-5.0, 5.5, 4.2, 3.4, 2.7, .05), (-3.2, 5.3, 3.2, 2.7, 2.4, 0), (-2.0, 5.0, 1.8, 1.6, 1.5, 0)], kao, segs=14, name='kao')
    # 頬のふくらみ、鼻
    for sx in (-1, 1):
        a.tube([(sx * .3, 4.0, -9.7), (sx * 1.5, 3.8, -9.3), (sx * 2.6, 4.0, -8.3)], [.70, .85, .5], saishiki(40, False, tone=.70, hage=.78), segs=7, n=3, name='hoo')
    a.petal((0, 4.95, -9.9), (0, 4.2, -10.25), 1.05, saishiki(41, False, (0x5A2A28, 0xB8605A, 0xE8A498), .5, .8), normal=(0, .3, -1), n=2, shape=[(0, 1), (.6, .8), (1, .1)], name='hana')
    ag = m.bone('ago', 'atama', (0, 3.6, -6.4))
    loft(ag, [(-9.3, 3.35, .8, .2, .5, .1), (-8.6, 3.35, 1.5, .25, .8, .1), (-7.2, 3.5, 2.2, .3, 1.0, .05), (-5.8, 3.7, 2.4, .3, 1.0, 0)], saishiki(44, False, tone=.62, hage=.78), segs=9, name='ago')
    kuti = base(.30, (0x3A0E10, 0x8A2C2C, 0xD8786C))
    a.surface([[(x * 1.9, 3.55 + .7 * (1 - abs(x)), z) for x in (-1, -.5, 0, .5, 1)] for z in (-9.2, -8.0, -6.6)], kuti, two_sided=True, name='uwa')
    ag.surface([[(x * 1.6, 3.62 + .12 * (1 - abs(x)), z) for x in (-1, 0, 1)] for z in (-9.0, -7.8, -6.4)], base(.62, (0x5A1A1A, 0xC05A52, 0xF0A89A)), two_sided=True, name='sita')
    for sx in (-1, 1):
        a.tube([(sx * .95, 3.7, -9.3), (sx * .9, 2.9, -9.45)], [.22, .03], base(.85, GOFUN), segs=5, n=2, name='kiba')
    sr = m.bone('side_r', 'atama', (0, 5, -7))
    # 閉じた目: 彫りこんだ三日月（下へ弓なり）
    sr.tube([(.95, 5.75, -9.05), (1.6, 5.05, -9.08), (2.7, 5.05, -8.55), (3.5, 5.95, -7.55)], [.16, .30, .30, .10], base(.10, NIKAWA), segs=5, n=6, name='me')
    hi = m.bone('hitomi_r', 'side_r', (2.0, 5.3, -8.9))
    hi.petal((1.05, 5.45, -9.32), (3.25, 5.75, -8.05), .75, base(.80, (0x8A5A10, 0xE8B030, 0xFFF0A0)), normal=(.35, .1, -1), n=3, shape=[(0, .1), (.35, 1), (.7, .8), (1, .1)], name='hitomi')
    hi.petal((2.0, 5.92, -8.98), (2.0, 5.12, -9.12), .24, base(.06, NIKAWA), normal=(.3, 0, -1), n=2, name='kuro')
    e = m.bone('mimi_r', 'side_r', (2.6, 7.8, -5.6), dyn=None)
    e.petal((2.3, 7.3, -5.8), (3.9, 10.5, -5.6), 3.9, saishiki(50, hage=.70), normal=(.3, .1, -1), cup=-.8, curl=.3, n=4, shape=[(0, 1), (.4, .85), (.8, .4), (1, .06)], name='mimi')
    e.petal((2.5, 7.7, -6.15), (3.7, 9.8, -6.0), 2.2, saishiki(51, False, (0x6A3430, 0xC07A70, 0xEAB4A4), .5, .8), normal=(.3, .1, -1), cup=-.3, n=3, shape=[(0, 1), (.4, .85), (.8, .4), (1, .06)], name='mimi_naka')
    m.mirror()
    # 牡丹: 二輪と葉。紅がはげて木地がのぞく
    BOTAN = (0x6E1E34, 0xC05070, 0xF4B4C0)
    HAPPA = (0x1E3A2C, 0x3E7050, 0x9AB88A)
    for q, (cx, cy, cz, r) in enumerate(((-9.6, 3.6, -4.0, 3.5), (-11.4, 2.6, 1.6, 2.4))):
        c0 = V(cx, cy, cz)
        nn = norm3(V(-.55, .55, -.6 if q == 0 else .1))
        ux = norm3(np.cross(nn, V(0, 1, 0)))
        uy = np.cross(ux, nn)
        for ring, (n, l, up) in enumerate(((7, 1.0, .10), (6, .72, .42), (4, .42, .72))):
            for i in range(n):
                an = math.tau * (i + .5 * ring) / n
                o = ux * math.cos(an) + uy * math.sin(an)
                dai.petal(c0 + nn * .3 * ring, c0 + o * r * l + nn * r * up, r * 1.45 * l, saishiki(60 + i + 9 * ring + 30 * q, False, BOTAN, .50 + .12 * ring, .70), normal=nn - o * .4, cup=-.5, curl=-.5, n=3, shape=[(0, .4), (.5, 1), (.85, .9), (1, .45)], name='botan')
        dai.lathe([(0, .7), (.6, .4), (.6, 0)], gold(), center=tuple(c0 + nn * r * .35), segs=6, name='sibe')
    for i, (a0, z0, l) in enumerate(((200, -6.4, 4.6), (165, -1.4, 4.4), (150, 4.0, 4.2), (225, -7.4, 3.6))):
        d = V(math.cos(math.radians(a0)), .18, math.sin(math.radians(a0)) * .6)
        dai.petal((-8.0, 1.6, z0), V(-8.0, 1.6, z0) + d * l, 2.5, saishiki(90 + i, False, HAPPA, .5, .68), normal=(0, 1, 0), cup=.35, curl=-.6, n=4, shape=[(0, .3), (.35, 1), (.75, .6), (1, .05)], name='ha')
    m.locator('hana', 'atama', (0, 4.4, -10.4))
    return m


def nemurineko_ugoki():
    """現れて一回りして丸くなり(0〜12)、大あくび(16〜34)、うとうと(〜104)、薄目をあけて(104〜)去る"""
    c = Moves('nemurineko/akubi', 130, 'once', (0, 3))
    c.k(0, karada_scl=(.80, 1.42, .80), kubi=(26, 0, 0), atama=(-10, 0, 0), ago=(0, 0, 0), hitomi_r_scl=(0, 0, 0), hitomi_l_scl=(0, 0, 0), mimi_r=(0, 0, 0), mimi_l=(0, 0, 0))
    c.k(4, karada_scl=(.92, 1.24, .90), kubi=(20, 18, 0), atama=(-6, 0, 0))
    c.k(9, karada_scl=(1.06, .92, 1.05), kubi=(-6, 10, 0), atama=(-10, 0, 0))
    c.k(12, karada_scl=(1, 1, 1), kubi=(-4, 0, 0), atama=(-6, 0, 0), ago=(0, 0, 0))
    # 大あくび: 顎を引いてから、天を向いて口が裂けるほど
    c.k(16, karada_scl=(1.03, .96, 1.02), kubi=(-10, 0, 0), atama=(-8, 0, 0), ago=(6, 0, 0), ease='inout_sine')
    c.k(21, karada_scl=(.97, 1.08, .97), kubi=(20, 0, 0), atama=(22, 0, -4), ago=(-46, 0, 0), mimi_r=(16, 0, 14), mimi_l=(16, 0, -14), ease='out_cubic')
    c.k(28, karada_scl=(.96, 1.10, .96), kubi=(24, 0, 0), atama=(28, 0, 6), ago=(-54, 0, 0), mimi_r=(24, 0, 20), mimi_l=(24, 0, -20), ease='inout_sine')
    c.k(32, karada_scl=(1.04, .94, 1.03), kubi=(-4, 0, 0), atama=(-10, 0, 0), ago=(-4, 0, 0), mimi_r=(0, 0, 0), mimi_l=(0, 0, 0), ease='in_quad')
    c.k(35, karada_scl=(1, 1, 1), kubi=(-10, 0, 0), atama=(-14, 0, 0), ago=(0, 0, 0), ease='out_quad')
    # 寝息
    for i in range(4):
        t = 44 + i * 16
        c.k(t, karada_scl=(1.02, 1.045, 1.01), kubi=(-9, 0, 0), ease='inout_sine')
        c.k(t + 8, karada_scl=(1, .985, 1), kubi=(-11.5, 0, 0), ease='inout_sine')
    # 雀の声に、薄目
    c.k(103, hitomi_r_scl=(0, 0, 0), hitomi_l_scl=(0, 0, 0), atama=(-14, 0, 0), mimi_r=(0, 0, 0), mimi_l=(0, 0, 0))
    c.k(104.5, mimi_r=(-8, 10, -8), ease='out_quad')
    c.k(107, hitomi_l_scl=(1, .55, 1), atama=(-9, 16, 4), ease='out_quad')
    c.k(130, hitomi_l_scl=(1, .6, 1), atama=(-9, 16, 4), karada_scl=(1, 1, 1))
    return [c]



# ================================================================ 精霊馬: 胡瓜の馬、茄子の牛、先祖の武者
KYUURI = (0x0E2A16, 0x2C6A2E, 0x9AC45A)
NASU = (0x140A20, 0x3A2250, 0x8E6CA8)
HETA = (0x1A2214, 0x4A5A34, 0x9AA468)
HASI = (0x7A5630, 0xCFA76C, 0xF6E0B0)
HIGE = (0x4A2410, 0x9A5A24, 0xE8B860)


@layer
def yasai(c, r, tone=.46, suji=9, seed=0):
    """みずみずしい皮: 縦の薄い筋、つやの帯、細かな粉"""
    c.base(r, tone)
    c.tone += .20 * c.WN[..., 1]
    c.tone += np.where((c.U * suji + .25 * c.n3(.12, seed + 1, 1)) % 1 < .16, .13, 0)
    c.tone += np.where((c.WN[..., 1] > .62) & (c.n3(.25, seed + 2, 1) > .42), .20, 0)
    c.tone += .10 * (c.n3(.8, seed + 3, 2) - .5)


def hasi_asi(b1, b2, x, y0, z, s, seed):
    """割り箸の脚。膝で折れ目が付き、先は二股に割れたまま。足首に箸袋の紙"""
    ki = wood(HASI, axis='y', tone=.56, seed=seed)
    b1.tube([(x, y0, z), (x + s * .5, 9.2, z)], [1.25, 1.05], ki, segs=4, n=2, smooth=False, name='hasi')
    b1.tube([(x + s * .5, 9.8, z), (x + s * .5, 8.6, z)], [1.35, 1.35], straw(tone=.5, axis='x', bind=.8), segs=6, n=1, name='hiza')
    for q in (-1, 1):
        b2.tube([(x + s * .5 + q * .34, 9.4, z), (x + s * .5 + q * .50, 3.6, z), (x + s * .5 + q * .95, 0, z)], [.62, .60, .55], ki, segs=4, n=3, smooth=False, name='sune')
    b2.lathe([(1.25, 5.6), (1.30, 4.6), (1.25, 3.2)], paper(tone=.72), center=(x + s * .5, 0, z), segs=6, name='kami')
    b2.lathe([(1.33, 4.7), (1.33, 4.1)], cloth((0x5A1010, 0xB8302A, 0xF08070), tone=.5), center=(x + s * .5, 0, z), segs=6, name='obi')


def kyuuri_uma():
    """胡瓜の大馬。反った一本の胡瓜がそのまま胴と首になり、鼻先に枯れた花、脚は割り箸、尾は玉蜀黍の毛、鞍は蓮の葉。原点は足もと、顔は -Z。長さ 40px、背の高さ 21px"""
    m = Model('jutsu/kyuuri_uma', density=3, seed=71, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    d = m.bone('dou', 'root', (0, 16, 0))
    ka = yasai(KYUURI, seed=3)
    d.tube([(0, 17.6, 13.6), (0, 17.0, 11.5), (0, 16.2, 5), (0, 15.9, -2), (0, 17.0, -8.5)], [.8, 3.6, 5.0, 5.0, 4.5], ka, segs=12, n=10, name='mi')
    k = m.bone('kubi', 'dou', (0, 17.0, -7.5))
    k.tube([(0, 16.2, -5.0), (0, 17.9, -10.0), (0, 21.6, -13.6), (0, 25.0, -15.6)], [4.3, 4.35, 3.8, 3.3], ka, segs=12, n=7, name='mi')
    a = m.bone('atama', 'kubi', (0, 24.4, -15.2))
    a.tube([(0, 23.4, -14.6), (0, 26.6, -16.8), (0, 27.4, -20.4), (0, 25.8, -24.4), (0, 24.6, -26.2)], [3.3, 3.35, 2.9, 2.0, .9], ka, segs=12, n=8, name='mi')
    # いぼ
    rnd = np.random.default_rng(5)
    ibo = base(.62, KYUURI)
    for i in range(30):
        z, an = rnd.uniform(-7, 11), rnd.uniform(-2.2, 2.2)
        cy, q = np.interp(z, (-8.5, -2, 5, 11.5), (17.0, 15.9, 16.2, 17.0)), np.interp(z, (-8.5, -2, 5, 11.5), (4.5, 5.0, 5.0, 3.6))
        o = V(math.sin(an), math.cos(an), 0)
        c0 = V(0, cy, z) + o * q * .95
        d.tube([c0, c0 + o * .75], [.42, .08], ibo, segs=4, n=1, name='ibo')
    # 鼻先の枯れた花と、目のかわりの種、耳の葉
    for i in range(5):
        an = math.tau * i / 5
        o = V(math.cos(an), math.sin(an), 0)
        a.petal(V(0, 24.7, -25.8) + o * .5, V(0, 23.7, -28.0) + o * 2.3, 1.9, yasai((0x7A4A10, 0xD8A030, 0xFFE890), .5, 3, i), normal=(0, .3, -1), curl=.8, n=3, name='hana')
    sr = m.bone('side_r', 'atama', (0, 26, -18))
    sr.petal((2.55, 27.5, -20.8), (2.75, 26.9, -18.6), 1.25, base(.80, (0x6A5A30, 0xD8CC90, 0xFFFBE0)), normal=(1, .3, -.2), n=3, shape=[(0, .15), (.45, 1), (1, .1)], name='me')
    sr.petal((2.68, 27.55, -20.2), (2.82, 27.0, -19.2), .6, base(.12, (0x0A0A08, 0x2A2418, 0x5A5030)), normal=(1, .3, -.2), n=2, name='hitomi')
    e = m.bone('mimi_r', 'side_r', (1.5, 29.4, -16.6), dyn='ear')
    e.petal((1.3, 29.0, -16.8), (3.0, 33.6, -15.4), 2.6, yasai((0x1E4A1C, 0x4E8A34, 0xB8DC78), .5, 5, 4), normal=(.4, .2, -1), cup=-.6, curl=.6, n=4, shape=[(0, .3), (.4, 1), (.75, .6), (1, .05)], name='mimi')
    m.mirror()
    # たてがみ: 巻きひげ
    for i, (y, z) in enumerate(((21.3, -8.6), (25.0, -11.2), (28.2, -13.2), (30.2, -16.0))):
        b = m.bone('hige%d' % i, 'kubi' if i < 2 else 'atama', (0, y, z), dyn='hair')
        pts = [(0, y - .8, z)] + [(math.sin(t * 6.5) * 1.5 * (1 - t * .4) * (-1) ** i, y + 1.0 + t * 1.6 + math.cos(t * 6.5) * .9, z + 1.0 + t * 5.4) for t in np.linspace(.1, 1, 9)]
        b.tube(pts, [.42, .36, .12], yasai((0x3A6A24, 0x7EAE3E, 0xD8F090), .56, 3, i), segs=4, n=11, name='maki')
    # 尾: 玉蜀黍の毛
    for j, (dx, dz) in enumerate(((0, 0), (1.3, -1.2), (-1.3, -1.2), (.6, 1.0), (-.6, 1.0))):
        P = [V(dx * .3, 17.8, 13.0), V(dx * .8, 18.4, 16.6 + dz * .5), V(dx * 1.4, 15.6, 19.6 + dz), V(dx * 1.8, 11.2, 21.0 + dz), V(dx * 1.6, 6.8, 21.4 + dz)]
        ch = m.chain('o%d' % j, 'dou', P, dyn='tail')
        for i, b in enumerate(ch):
            b.tube([P[i] - (P[i + 1] - P[i]) * .1 * (i > 0), P[i + 1]], [(.7, .95, .85, .55)[i], (.95, .85, .55, .06)[i]], fur(HIGE, .52, 2.4, seed=i + j), segs=5, n=3, name='ke')
    # 脚
    for n, x, z, s in (('mae_r', 3.0, -6.4, 1), ('mae_l', -3.0, -6.4, -1), ('ato_r', 3.0, 7.2, 1), ('ato_l', -3.0, 7.2, -1)):
        b1 = m.bone(n, 'dou', (x, 14.6, z))
        b2 = m.bone(n + '2', n, (x + s * .5, 9.2, z))
        hasi_asi(b1, b2, x, 15.6, z, s, 7 + int(z) + s)
    # 蓮の葉の鞍と、藁の腹帯・手綱
    hasu = yasai((0x16382A, 0x3E7A58, 0xA4CC9A), .52, 1, 8)
    g = [[(math.sin(t) * (5.6 + .5 * math.sin(t * 9 + u)), 16.1 + math.cos(t) * (5.6 + .35 * math.sin(t * 9 + u)) - .9 * abs(math.sin(t)) ** 3, 1.8 + u * 5.6 * (1 - .22 * math.sin(t) ** 2)) for t in np.linspace(-1.75, 1.75, 15)] for u in np.linspace(-1, 1, 5)]
    d.surface(g, hasu, two_sided=True, name='kura')
    d.torus((0, 16.0, -4.2), 5.05, .42, rope('wara', tone=.55), segs=16, axis='z', name='hara')
    a.torus((0, 27.0, -22.4), 2.65, .30, rope('wara', tone=.6), segs=12, axis='z', name='hana_kawa')
    for q in (-1, 1):
        k.tube([(q * 2.6, 26.8, -21.8), (q * 4.4, 23.4, -14.0), (q * 3.0, 21.8, -4.0)], .24, rope('wara', tone=.6), segs=4, n=6, name='tazuna')
    m.locator('kura', 'dou', (0, 21.2, 1.6))
    m.locator('hana', 'atama', (0, 24.6, -27))
    return m


def nasu_ushi():
    """茄子の大牛。寝かせた大茄子が胴、反った蔕が頭と角になる。脚は割り箸。原点は足もと、顔は -Z。長さ 42px、背の高さ 27px"""
    m = Model('jutsu/nasu_ushi', density=3, seed=81, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    d = m.bone('dou', 'root', (0, 17, 0))
    ka = yasai(NASU, .40, 5, 6)
    d.tube([(0, 17.0, 17.0), (0, 17.2, 15.4), (0, 18.2, 8.0), (0, 18.6, 0), (0, 18.4, -8.0), (0, 18.8, -14.0)], [2.6, 6.6, 9.4, 9.0, 6.6, 4.8], ka, segs=16, n=12, name='mi')
    a = m.bone('atama', 'dou', (0, 18.8, -12.0))
    a.tube([(0, 18.8, -11.0), (0, 18.9, -15.5), (0, 18.0, -19.0)], [5.1, 4.9, 4.2], ka, segs=14, n=4, name='mi')
    he = yasai(HETA, .50, 6, 9)
    # 蔕: 胴へかぶさる六枚と、二本の角、折れた軸の鼻
    for i in range(6):
        an = math.tau * (i + .5) / 6
        o = V(math.cos(an), math.sin(an), 0)
        a.petal(V(0, 18.0, -19.4) + o * 1.6, V(0, 18.6, -11.6) + o * 5.5, 4.6, he, normal=o, curl=-.7, cup=-.4, n=5, shape=[(0, .8), (.35, 1), (.75, .5), (1, .05)], name='heta')
    a.tube([(0, 18.2, -18.4), (0, 17.4, -20.6), (0, 15.4, -23.2), (0, 14.6, -25.0)], [4.0, 3.2, 2.2, 1.9], he, segs=9, n=6, name='jiku')
    a.lathe([(0, .3), (1.5, .2), (1.75, -.2), (1.6, -.6)], base(.70, (0x6A5A3A, 0xBCA878, 0xEEE2BC)), center=(0, 14.5, -25.0), segs=9, axis='z', name='kiri')
    sr = m.bone('side_r', 'atama', (0, 19, -18))
    sr.tube([(2.0, 21.0, -18.6), (6.2, 22.4, -19.4), (8.6, 25.6, -20.2), (8.0, 29.0, -20.8)], [1.55, 1.35, .9, .12], he, segs=7, n=7, name='tuno')
    sr.petal((3.5, 19.6, -20.0), (4.4, 19.2, -17.4), 1.3, base(.82, (0x6A5A30, 0xD8CC90, 0xFFFBE0)), normal=(.9, .2, -.5), n=3, shape=[(0, .1), (.45, 1), (1, .1)], name='me')
    sr.petal((3.4, 20.2, -20.2), (4.5, 19.9, -17.2), 1.1, he, normal=(.8, .7, -.4), n=3, shape=[(0, .2), (.45, 1), (1, .1)], name='mabuta')
    e = m.bone('mimi_r', 'side_r', (4.2, 20.4, -15.8), dyn='ear')
    e.petal((4.0, 20.6, -16.0), (9.6, 19.4, -14.4), 3.2, he, normal=(0, 1, -.4), cup=-.6, curl=-.8, n=4, shape=[(0, .4), (.4, 1), (.75, .6), (1, .05)], name='mimi')
    m.mirror()
    P = [V(0, 18.6, 16.8), V(0, 18.0, 19.4), V(0, 13.6, 20.8), V(0, 9.4, 20.6)]
    for i, b in enumerate(m.chain('o', 'dou', P, dyn='tail')):
        b.tube([P[i], P[i + 1]], [.62, .50] if i < 2 else [1.2, .15], rope('wara', tone=.5) if i < 2 else fur(HIGE, .5, 2.2, seed=3), segs=6, n=3, name='o')
    for n, x, z, s in (('mae_r', 4.6, -7.4, 1), ('mae_l', -4.6, -7.4, -1), ('ato_r', 5.4, 8.6, 1), ('ato_l', -5.4, 8.6, -1)):
        b1 = m.bone(n, 'dou', (x, 13.0, z))
        b2 = m.bone(n + '2', n, (x + s * .5, 9.2, z))
        hasi_asi(b1, b2, x, 14.0, z, s, 17 + int(z) + s)
    # 藁縄の鈴と、茣蓙の鞍
    d.torus((0, 18.5, -9.4), 6.5, .5, rope('wara', tone=.55), segs=18, axis='z', name='kubi')
    d.lathe([(0, 1.2), (1.1, .9), (1.6, 0), (1.7, -1.4), (1.2, -1.7), (0, -1.5)], gold(), center=(0, 11.2, -10.4), segs=10, name='suzu')
    g = [[(math.sin(t) * 9.9, 18.4 + math.cos(t) * 9.7, 2.6 + u * 6.4) for t in np.linspace(-1.35, 1.35, 11)] for u in np.linspace(-1, 1, 4)]
    d.surface(g, igusa(4), two_sided=True, name='goza')
    m.locator('kura', 'dou', (0, 28.2, 2.6))
    return m


def senzo():
    """先祖の武者。透ける甲冑、面頬の奥の灯、前立てのかわりに蓮の花びら三枚。立った形で、原点は足もと、顔は -Z。背丈 36px。槍は右手"""
    m = Model('jutsu/senzo', density=2, seed=91, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    ko = m.bone('koshi', 'root', (0, 13, 0))
    kawa = base(.44) + strokes(5, .08, .5) + planes(.14)

    @layer
    def odosi(c, seed=0):
        """小札を威した段: 明るい糸目と、暗い継ぎ目"""
        c.base((0x000000, 0x808080, 0xFFFFFF), .50)
        dan = c.V * 4 % 1
        c.tone += np.where(dan < .16, -.24, np.where(dan > .80, .16, 0)) + np.where((c.X + np.floor(c.V * 4) * 2) % 4 < 1, .13, 0) + .12 * c.WN[..., 1] + .08 * (c.n3(.4, seed, 2) - .5)

    # 草摺
    for i in range(7):
        an = math.tau * (i + .5) / 7
        o, q = V(math.sin(an), 0, math.cos(an)), V(math.cos(an), 0, -math.sin(an))
        g = [[V(0, 14.4 - 6.6 * v, 0) + o * (3.9 + 2.3 * v) + q * u * (1.75 + .85 * v) for u in (-1, 0, 1)] for v in (0, .5, 1)]
        ko.surface(g, odosi(seed=i), two_sided=True, name='kusazuri')
    mu = m.bone('mune', 'koshi', (0, 14.4, 0))
    mu.lathe([(3.4, 25.4), (4.7, 24.4), (5.0, 21.0), (4.5, 17.0), (4.0, 14.2)], odosi(seed=9), segs=12, square=.35, name='dou')
    # 首と頭: 兜・錣・面頬
    a = m.bone('atama', 'mune', (0, 25.4, 0))
    a.lathe([(0, 36.4), (.8, 36.2), (2.6, 35.4), (4.0, 33.6), (4.5, 31.0), (4.6, 30.4)], base(.40) + strokes(12, .16, 1.0) + planes(.16), segs=14, name='hati')
    a.lathe([(4.5, 31.2), (6.3, 28.6), (7.4, 26.0)], odosi(seed=12), segs=12, arc=(38, 322), name='sikoro')
    a.surface([[(x * 4.6, 31.4 - .9 * abs(x) * 0 - .2, -3.4 - 1.0 * (1 - x * x)), (x * 5.3, 30.6, -5.6 - 1.3 * (1 - x * x))] for x in (1, .5, 0, -.5, -1)], base(.34) + planes(.1), two_sided=True, name='mabisasi')
    a.lathe([(3.5, 30.6), (3.7, 28.6), (3.3, 26.6), (2.2, 25.2)], base(.22) + strokes(4, .06, .6), segs=10, name='kao')
    a.surface([[(x * 3.3, 28.6 - .3 * abs(x), -3.4 - .9 * (1 - x * x)), (x * 2.9, 26.9, -3.6 - 1.5 * (1 - x * x)), (x * 1.8, 25.4, -3.0 - 1.1 * (1 - x * x))] for x in (1, .5, 0, -.5, -1)], base(.52) + strokes(4, .12, .7), two_sided=True, name='menpo')
    for q in (-1, 1):
        a.petal((q * .8, 29.2, -4.35), (q * 2.7, 29.8, -3.6), .85, core(.96), normal=(q * .3, 0, -1), n=2, shape=[(0, .2), (.5, 1), (1, .1)], name='me')
        a.petal((q * .7, 32.4, -4.7), (q * 4.6, 39.2, -5.6), 2.4, base(.80) + strokes(3, .10, .5), normal=(q * .2, .1, -1), cup=-.5, curl=.5, n=5, shape=[(0, .4), (.4, 1), (.75, .7), (1, .05)], name='hasu')
    a.petal((0, 32.4, -4.9), (0, 41.6, -5.8), 2.9, base(.90) + strokes(3, .10, .5), normal=(0, .1, -1), cup=-.5, curl=.5, n=5, shape=[(0, .4), (.4, 1), (.75, .7), (1, .05)], name='hasu')
    # 腕と袖
    for n, s in (('r', 1), ('l', -1)):
        u = m.bone('ude_' + n, 'mune', (s * 5.2, 23.6, 0))
        u.tube([(s * 5.0, 23.6, 0), (s * 6.6, 19.0, 0)], [1.9, 1.6], kawa, segs=7, n=2, name='ude')
        g = [[(s * (5.4 + 2.2 * v + .5 * (1 - z * z)), 25.2 - 7.0 * v, z * 3.1) for z in (-1, 0, 1)] for v in (0, .5, 1)]
        u.surface(g, odosi(seed=20 + s), two_sided=True, name='sode')
        t = m.bone('te_' + n, 'ude_' + n, (s * 6.6, 19.0, 0))
        t.tube([(s * 6.6, 19.4, 0), (s * 6.8, 13.6, -.6)], [1.75, 1.3], odosi(seed=23), segs=7, n=2, name='kote')
        t.box((s * 6.8 - 1.4, 11.2, -1.9), (s * 6.8 + 1.4, 13.8, .8), kawa, name='kobusi')
        g1 = m.bone('momo_' + n, 'koshi', (s * 2.3, 12.6, 0))
        g1.tube([(s * 2.3, 13.0, 0), (s * 2.6, 6.8, -.2)], [2.5, 1.9], kawa, segs=7, n=2, name='momo')
        g2 = m.bone('sune_' + n, 'momo_' + n, (s * 2.6, 6.8, -.2))
        g2.tube([(s * 2.6, 7.2, -.2), (s * 2.6, 1.2, .2)], [1.9, 1.4], base(.50) + strokes(6, .16, .8, along='s'), segs=6, n=2, name='suneate')
        g2.box((s * 2.6 - 1.4, 0, -3.2), (s * 2.6 + 1.4, 1.5, 1.5), kawa, name='kutu')
    # 槍: 右の拳を貫く。前(-Z)へ穂
    y = m.bone('yari', 'te_r', (6.8, 12.4, -.6))
    y.tube([(6.8, 12.4, 21), (6.8, 12.4, -30)], .52, base(.36) + strokes(4, .05, .4), segs=6, n=5, name='e')
    y.lathe([(.95, 1.4), (1.1, 0), (.95, -1.4)], base(.66), center=(6.8, 12.4, -29.5), axis='z', segs=8, name='guti')
    y.petal((6.8, 12.4, -30.4), (6.8, 12.4, -42.0), 2.6, base(.84) + strokes(2, .10, .5), normal=(0, 1, 0), n=5, shape=[(0, .5), (.15, 1), (.7, .8), (1, .02)], name='ho')
    y.petal((6.8, 12.4, -30.4), (6.8, 12.4, -42.0), 1.3, base(.94), normal=(1, 0, 0), n=5, shape=[(0, .5), (.15, 1), (.7, .8), (1, .02)], name='sinogi')
    # 穂の根もとの、白い紙垂
    for q in (-1, 1):
        y.petal((6.8, 12.2, -29.0), (6.8 + q * 1.8, 8.0, -27.6), 1.5, base(.92), normal=(0, 0, -1), curl=.8, n=3, name='side')
    m.locator('ho', 'yari', (6.8, 12.4, -42))
    return m


def uma_ugoki():
    """疾駆(10tの一巡り)、棹立ち、牛の歩み"""
    asi = (('mae_r', 0.0), ('mae_l', .14), ('ato_r', .52), ('ato_l', .64))
    k = Moves('kyuuri_uma/kakeru', 10, 'loop', (2, 3))
    k.wave('dou_pos', (0, 2.6, 0), phase=.10, mid=(0, 1.6, 0)).wave('dou', (9, 0, 0), phase=.28).wave('kubi', (-13, 0, 0), phase=.34, mid=(-14, 0, 0)).wave('atama', (9, 0, 0), phase=.42, mid=(6, 0, 0))
    for n, ph in asi:
        k.wave(n, (58, 0, 0), phase=ph, mid=(8 if 'mae' in n else -6, 0, 0))
        k.wave(n + '2', (38, 0, 0), phase=ph + .24, mid=(40 if 'ato' in n else -40, 0, 0))
    t = Moves('kyuuri_uma/saodati', 16, 'once', (1, 3))
    t.k(0, dou=(0, 0, 0), dou_pos=(0, 0, 0), kubi=(0, 0, 0), atama=(0, 0, 0), mae_r=(0, 0, 0), mae_l=(0, 0, 0), mae_r2=(0, 0, 0), mae_l2=(0, 0, 0), ato_r=(0, 0, 0), ato_l=(0, 0, 0))
    t.k(2.5, dou=(-8, 0, 0), dou_pos=(0, -2, 0), kubi=(-16, 0, 0), atama=(-10, 0, 0), ease='out_quad')
    t.k(7, dou=(46, 0, 0), dou_pos=(0, 5, 5), kubi=(10, 0, 0), atama=(-26, 0, 0), mae_r=(40, 0, 0), mae_r2=(-96, 0, 0), mae_l=(66, 0, 0), mae_l2=(-70, 0, 0), ato_r=(-44, 0, 0), ato_l=(-44, 0, 0), ease='out_cubic')
    t.k(9.6, dou=(48, 0, 0), dou_pos=(0, 5.4, 5), kubi=(4, 0, 0), atama=(-30, 0, 0), mae_r=(72, 0, 0), mae_r2=(-64, 0, 0), mae_l=(34, 0, 0), mae_l2=(-100, 0, 0), ato_r=(-46, 0, 0), ato_l=(-46, 0, 0), ease='inout_sine')
    t.k(13.4, dou=(-5, 0, 0), dou_pos=(0, -1, 0), kubi=(-22, 0, 0), atama=(6, 0, 0), mae_r=(24, 0, 0), mae_r2=(0, 0, 0), mae_l=(14, 0, 0), mae_l2=(0, 0, 0), ato_r=(5, 0, 0), ato_l=(5, 0, 0), ease='in_quad')
    t.k(16, dou=(0, 0, 0), dou_pos=(0, 0, 0), kubi=(-8, 0, 0), atama=(0, 0, 0), mae_r=(0, 0, 0), mae_l=(0, 0, 0), mae_r2=(0, 0, 0), mae_l2=(0, 0, 0), ato_r=(0, 0, 0), ato_l=(0, 0, 0))
    return [k, t]


def ushi_ugoki():
    w = Moves('nasu_ushi/ayumu', 32, 'loop', (4, 6))
    w.wave('dou', (0, 0, 3.4), phase=.0).wave('dou_pos', (0, .7, 0), 2, phase=.1).wave('atama', (4.5, 0, 0), 2, phase=.3).wave('atama_pos', (0, 0, .6), 1, phase=.2)
    for n, ph in (('mae_r', 0), ('ato_l', .22), ('mae_l', .5), ('ato_r', .72)):
        w.wave(n, (20, 0, 0), phase=ph)
        w.wave(n + '2', (15, 0, 0), phase=ph + .25, mid=(14 if 'ato' in n else -14, 0, 0))
    return [w]


def senzo_ugoki():
    """騎乗(槍を構える・突く)、立って一礼、牛に揺られる"""
    NORI = dict(momo_r=(62, 0, 34), momo_l=(62, 0, -34), sune_r=(-74, 0, -14), sune_l=(-74, 0, 14))
    a = Moves('senzo/kisei', 10, 'loop', (2, 3))
    a.k(0, **NORI).k(10, **NORI)
    a.wave('koshi_pos', (0, 1.2, 0), phase=.22, mid=(0, .6, 0)).wave('mune', (5, 0, 0), phase=.3, mid=(-24, -14, 0)).wave('atama', (-5, 0, 0), phase=.36, mid=(20, 14, 0))
    a.k(0, ude_r=(26, 0, 26), te_r=(50, 0, 0), yari=(-52, 0, 0), ude_l=(56, 0, -8), te_l=(34, 0, 0)).k(10, ude_r=(26, 0, 26), te_r=(50, 0, 0), yari=(-52, 0, 0), ude_l=(56, 0, -8), te_l=(34, 0, 0))
    b = Moves('senzo/tuku', 12, 'once', (1, 4))
    b.k(0, **NORI).k(12, **NORI)
    b.k(0, mune=(-24, -14, 0), atama=(20, 14, 0), ude_r=(26, 0, 26), te_r=(50, 0, 0), yari=(-52, 0, 0), ude_l=(56, 0, -8), te_l=(34, 0, 0))
    b.k(2.4, mune=(-14, -34, 0), atama=(12, 32, 0), ude_r=(-34, 0, 30), te_r=(88, 0, 0), yari=(-30, 0, 0), ease='out_quad')
    b.k(4.4, mune=(-38, 26, 0), atama=(32, -22, 0), ude_r=(74, 0, 8), te_r=(14, 0, 0), yari=(-52, 0, 0), ease='in_quad')
    b.k(7, mune=(-38, 28, 0), atama=(32, -24, 0), ude_r=(78, 0, 8), te_r=(12, 0, 0), yari=(-50, 0, 0))
    b.k(12, mune=(-24, -14, 0), atama=(20, 14, 0), ude_r=(26, 0, 26), te_r=(50, 0, 0), yari=(-52, 0, 0))
    c = Moves('senzo/rei', 46, 'once', (3, 6))
    TAT = dict(momo_r=(0, 0, 6), momo_l=(0, 0, -6), sune_r=(0, 0, -6), sune_l=(0, 0, 6))
    c.k(0, **TAT, mune=(0, 0, 0), atama=(0, 0, 0), ude_r=(20, 0, 16), te_r=(66, 0, 0), yari=(4, 0, 0), ude_l=(4, 0, -10), te_l=(10, 0, 0))
    c.k(10, mune=(2, 0, 0), atama=(2, 0, 0), ease='inout_sine')
    c.k(20, koshi=(-20, 0, 0), koshi_pos=(0, 0, 1.6), mune=(-22, 0, 0), atama=(-12, 0, 0), momo_r=(20, 0, 6), momo_l=(20, 0, -6), ude_r=(52, 0, 16), te_r=(66, 0, 0), yari=(8, 0, 0), ude_l=(40, 0, -6), ease='inout_sine')
    c.k(32, koshi=(-20, 0, 0), koshi_pos=(0, 0, 1.6), mune=(-23, 0, 0), atama=(-14, 0, 0), momo_r=(20, 0, 6), momo_l=(20, 0, -6), ude_r=(52, 0, 16), ude_l=(40, 0, -6), ease='inout_sine')
    c.k(44, koshi=(0, 0, 0), koshi_pos=(0, 0, 0), mune=(0, 0, 0), atama=(0, 0, 0), momo_r=(0, 0, 6), momo_l=(0, 0, -6), ude_r=(20, 0, 16), te_r=(66, 0, 0), yari=(4, 0, 0), ude_l=(4, 0, -10), te_l=(10, 0, 0), ease='inout_sine')
    d = Moves('senzo/yurari', 32, 'loop', (4, 6))
    YOKO = dict(momo_r=(74, 0, 44), momo_l=(74, 0, -44), sune_r=(-96, 0, -20), sune_l=(-96, 0, 20), ude_r=(24, 0, 20), te_r=(62, 0, 0), yari=(6, 0, 0), ude_l=(34, 0, 4), te_l=(50, 0, 0))
    d.k(0, **YOKO).k(32, **YOKO)
    d.wave('mune', (0, 0, 5), phase=.1, mid=(-6, 0, 0)).wave('atama', (3, 0, -3), phase=.16, mid=(-2, 0, 0))
    e = Moves('senzo/ayumi', 24, 'loop', (4, 6))
    e.wave('koshi_pos', (0, .5, 0), 2, phase=.1).wave('mune', (0, 5, 0), phase=.0, mid=(-3, 0, 0))
    for n, ph in (('r', 0), ('l', .5)):
        e.wave('momo_' + n, (22, 0, 0), phase=ph).wave('sune_' + n, (15, 0, 0), phase=ph + .25, mid=(-14, 0, 0))
    e.k(0, ude_r=(20, 0, 16), te_r=(66, 0, 0), yari=(4, 0, 0)).k(24, ude_r=(20, 0, 16), te_r=(66, 0, 0), yari=(4, 0, 0))
    e.wave('ude_l', (-14, 0, 0), mid=(4, 0, -10))
    return [a, b, c, d, e]


# ================================================================ だいだら法師: 巨人の身なりと、手で引き抜く物
WARA = (0x4E3A1C, 0xA98848, 0xE8D49A)
KOKE = (0x1C2416, 0x4A5630, 0x8E9458)
IWA = (0x24221F, 0x6E685C, 0xB8AE98)
MATU_HA = (0x0E211C, 0x2A4C36, 0x72905A)
MIKI = (0x2A1A14, 0x5E4030, 0xA67C5A)
TUTI = (0x2A1C12, 0x6A4A2E, 0xA88058)


@layer
def kokeru(c, seed=0, amount=.55, r=KOKE):
    """上を向いた面から苔がむす。縁は点になって途切れる"""
    n = c.n3(.42, seed + 3, 3) + .22 * np.clip(c.WN[..., 1], -1, 1)
    c.fill(r, n > 1 - amount, .42 + .5 * c.n3(1.3, seed + 7, 2))


@layer
def matuba(c, seed=0):
    """松の葉叢: 細い針の束が、下の陰から上の日なたへ"""
    c.base(MATU_HA, .40)
    a = c.n3((1.6, .5, 1.6), seed, 2)
    c.tone += .34 * (a - .5) + .26 * np.clip(c.WN[..., 1], -.6, 1) + np.where((c.X * 1.3 + c.Y * .8 + a * 5) % 1 < .22, .16, 0)


def matu(b, base, h, lean=(0, 0), seed=0, pads=4, name='matu'):
    """小さな黒松。幹がうねり、葉は雲のような段になる"""
    r = np.random.default_rng(seed)
    base, L = V(*base), V(lean[0], 0, lean[1])
    P = [base - V(0, h * .08, 0), base + L * .3 + V(h * .05, h * .32, 0), base + L * .8 + V(-h * .05, h * .62, h * .03), base + L + V(0, h * .95, 0)]
    b.tube(P, [h * .075, h * .06, h * .045, h * .015], wood(MIKI, tone=.46, seed=seed), segs=6, n=7, name=name + '_miki')
    for i in range(pads):
        t = .42 + .56 * i / max(1, pads - 1)
        c = base + L * t + V(0, h * t, 0)
        a = i * 2.4 + seed
        w = h * (.34 - .17 * t) * r.uniform(.9, 1.15)
        o = V(math.cos(a), 0, math.sin(a)) * w * .75 * (i < pads - 1)
        c = c + o
        if i < pads - 1:
            b.tube([base + L * t * .9 + V(0, h * (t - .07), 0), c], [h * .03, h * .012], wood(MIKI, tone=.40, seed=seed + 1), segs=4, n=2, name=name + '_eda')
        happa(b, c, w, seed * 7 + i, name)


def happa(b, c, w, seed, name='matu'):
    """松の葉の一叢。大小の房が寄り合い、縁は針の束でほつれる"""
    r = np.random.default_rng(seed)
    for k in range(3):
        q = math.tau * k / 3 + r.uniform(0, 2)
        z = w * (.78, .60, .50)[k]
        o = c + V(math.cos(q) * w * .46, w * r.uniform(-.10, .16), math.sin(q) * w * .46) * (k > 0)
        b.lathe([(0, z * .72), (z * .52, z * .56), (z * .94, z * .12), (z * .74, -z * .16), (0, -z * .10)], matuba(seed + k), center=tuple(o), segs=7, square=.18, smooth=False, name=name + '_ha')
    for k in range(9):
        q = math.tau * k / 9 + r.uniform(-.3, .3)
        d = V(math.cos(q), r.uniform(.10, .55), math.sin(q))
        l = w * r.uniform(1.15, 1.5)
        b.petal(c + d * w * .45, c + d * l, w * r.uniform(.24, .38), matuba(seed + k), normal=(0, 1, 0), curl=.3, n=2, shape=[(0, .6), (.55, 1), (1, .06)], name=name + '_hari')


def kusa(b, c, r, n, seed, l=1.6, ma=KOKE):
    """面の上に生える草の葉"""
    g = np.random.default_rng(seed)
    for _ in range(n):
        a, q = g.uniform(0, math.tau), g.uniform(.1, 1)
        p = V(*c) + V(math.cos(a) * r * q, -.18 * r * q * q, math.sin(a) * r * q)
        d = V(math.cos(a) * .5, 1, math.sin(a) * .5) * l * g.uniform(.6, 1.2)
        b.petal(p, p + d, l * .26, base(g.uniform(.45, .8), ma), normal=(math.cos(a), 0, math.sin(a)), curl=.5, n=2, shape=[(0, .9), (.6, .6), (1, .05)], name='kusa')


def iwa(b, c, r, seed, moss=.35, n=4):
    """角張った岩の寄せ集め"""
    g = np.random.default_rng(seed)
    for k in range(n):
        a = math.tau * k / max(1, n - 1) + g.uniform(-.4, .4)
        z = r * (1 if k == 0 else g.uniform(.46, .70))
        o = V(*c) + (V(math.cos(a) * r * .72, g.uniform(-.35, .15) * r, math.sin(a) * r * .72) if k else V(0, 0, 0))
        b.lathe([(0, z * .78), (z * .70, z * .60), (z, z * .05), (z * .78, -z * .55), (0, -z * .7)], stone(IWA, tone=.46, seed=seed + k, crack=.8) + kokeru(seed + k, moss), center=tuple(o), segs=6, square=.45, smooth=False, name='iwa')


def _wa(y, r, d=1.0, n=17, a0=0, a1=360, jit=0, seed=0):
    """体を囲む輪の点。y=高さ r=半径 d=前後のつぶれ jit=下の縁のぎざぎざ"""
    g = np.random.default_rng(seed)
    out = []
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * i / (n - 1))
        k = (g.uniform(.4, 1.5) * jit if 0 < i < n - 1 else .7 * jit)
        out.append((math.sin(a) * r * 1.22, y - k, -math.cos(a) * r * d))
    return out


def hoture(b, P, l, seed, step=1):
    """蓑の縁から垂れる藁の束。P=縁の点の列"""
    g = np.random.default_rng(seed)
    for i in range(0, len(P) - 1, step):
        for t in (.2, .7):
            a = V(*P[i]) * (1 - t) + V(*P[i + 1]) * t
            o = V(a[0], 0, a[2])
            o = o / max(1e-3, np.linalg.norm(o))
            b.petal(a + V(0, .7, 0) + o * .12, a + o * g.uniform(.1, .7) - V(0, l * g.uniform(.5, 1.2), 0), 1.0 * g.uniform(.7, 1.2), straw(WARA, tone=g.uniform(.44, .72), seed=seed + i, bind=0), normal=tuple(o), n=2, shape=[(0, .8), (.6, .8), (1, .1)], name='hoture')


def daidara_yosooi():
    """だいだら法師の身なり（束縛姿勢の体へ重ねる）。苔むした大蓑、右肩に松の三本、左肩に茅葺きの小屋と岩、腰に荒縄の帯と藁の房、脛に藁巻き、足に草鞋"""
    m = Model('jutsu/daidara_yosooi', density=5, seed=71, max_size=512).humanoid()
    c = m['chest']
    st = lambda i, t: straw(WARA, tone=t, seed=i, bind=0) + kokeru(i, .40)
    # 蓑: 襟、二段目、裾。前は割れて胸が見える
    c.surface([_wa(25.6, 3.5), _wa(24.9, 5.2), _wa(22.2, 7.0, .86, jit=1.0, seed=1)], st(1, .62), smooth=False, name='mino')
    hoture(c, _wa(22.2, 7.0, .86, jit=1.0, seed=1), 1.8, 81)
    c.surface([_wa(24.0, 5.6, .9, a0=22, a1=338), _wa(21.4, 6.9, .88, a0=22, a1=338), _wa(17.6, 7.7, .86, a0=26, a1=334, jit=1.4, seed=2)], st(2, .52), smooth=False, name='mino')
    hoture(c, _wa(17.6, 7.7, .86, a0=26, a1=334, jit=1.4, seed=2), 2.4, 83)
    h = m.bone('mino_se', 'chest', (0, 21, 3), dyn='cloth')
    h.surface([_wa(20.4, 6.6, .86, n=11, a0=70, a1=290), _wa(16.0, 7.6, .88, n=11, a0=70, a1=290), _wa(9.6, 8.3, .92, n=11, a0=74, a1=286, jit=2.0, seed=3)], st(3, .46), smooth=False, name='mino')
    hoture(h, _wa(9.6, 8.3, .92, n=11, a0=74, a1=286, jit=2.0, seed=3), 3.2, 85)
    # 襟もとの太い縄と、胸の結び
    for i in range(9):
        a0, a1 = math.radians(18 + 36 * i), math.radians(18 + 36 * (i + 1) + 8)
        q = lambda a, k: (math.sin(a) * (4.9 + k) * 1.2, 24.8 + .25 * math.cos(a * 2), -math.cos(a) * (4.6 + k))
        c.tube([q(a0, 0), q((a0 + a1) / 2, .5), q(a1, 0)], [.42, .85, .42], rope(WARA, pitch=1.1, tone=.6, seed=i), segs=7, n=4, name='nawa')
    for sx, l, k in ((-1, 6.4, 0), (1, 5.0, 1)):
        t = m.bone(f'fusa_{k + 1}', 'chest', (sx * 1.0, 24.0, -5.4), dyn='tassel')
        t.tube([(sx * .8, 24.2, -5.5), (sx * 1.5, 24.2 - l * .5, -6.0), (sx * 1.3, 24.2 - l, -6.1)], [.40, .44, .36], rope(WARA, pitch=1.0, tone=.58, seed=k), segs=6, n=3, name='himo')
        for j in range(5):
            a = math.tau * j / 5
            t.petal((sx * 1.3, 24.5 - l, -6.1), (sx * 1.3 + math.cos(a) * .9, 21.8 - l, -6.1 + math.sin(a) * .9), .9, straw(WARA, tone=.66, seed=j, bind=0), normal=(math.cos(a), 0, math.sin(a)), n=2, name='fusa')
    # 右肩: 苔の塚と松
    kata = m.bone('kata_r', 'chest', (6.0, 24.6, 0))
    iwa(kata, (6.3, 24.7, .2), 2.5, 3, .52, 5)
    kusa(kata, (6.3, 26.5, .2), 2.4, 16, 12)
    matu(kata, (5.8, 26.2, .6), 6.6, (.8, -.4), 21, 4)
    matu(kata, (7.9, 25.6, -1.2), 4.4, (1.1, -.3), 22, 3)
    matu(kata, (4.4, 26.0, -1.6), 3.4, (-.3, -.8), 23, 3)
    # 左肩: 岩と、茅葺きの小屋。戸口に灯がともる
    k2 = m.bone('kata_l', 'chest', (-6.0, 24.6, 0))
    iwa(k2, (-6.2, 24.2, .2), 2.6, 8, .44, 5)
    kusa(k2, (-6.4, 25.9, .4), 2.8, 12, 16)
    k2.box((-7.6, 25.5, -1.0), (-4.9, 27.2, 1.3), wood((0x3A281A, 0x7A5A3C, 0xB8946A), tone=.46, seed=4), name='koya')
    k2.box((-6.7, 25.6, -1.12), (-5.9, 26.8, -.9), base(.9, (0xB06018, 0xF0A840, 0xFFE8A8)), name='to')
    kaya = straw((0x4A3A22, 0x8E7444, 0xD0B87C), tone=.52, seed=30, bind=0) + kokeru(31, .40)
    k2.surface([[(x, 26.6 - .15 * abs(x + 6.25), -2.0) for x in (-8.5, -6.25, -4.0)], [(x, 28.3, -.5) for x in (-7.9, -6.25, -4.6)], [(x, 28.9, .15) for x in (-7.5, -6.25, -5.0)], [(x, 28.3, .8) for x in (-7.9, -6.25, -4.6)], [(x, 26.6 - .15 * abs(x + 6.25), 2.3) for x in (-8.5, -6.25, -4.0)]], kaya, two_sided=True, name='kaya')
    k2.tube([(-7.8, 28.9, .15), (-4.7, 28.9, .15)], .34, wood((0x3A281A, 0x7A5A3C, 0xB8946A), axis='x', tone=.4), segs=5, n=2, name='munagi')
    matu(k2, (-8.4, 25.0, 1.2), 3.6, (-.9, .4), 25, 3)
    # 帯: 二巻きの荒縄と、藁の房
    hp = m['hips']
    for row, (y, r) in enumerate(((13.4, 4.9), (12.2, 5.1))):
        for i in range(10):
            a0, a1 = math.tau * i / 10, math.tau * (i + 1.25) / 10
            q = lambda a, k: (math.sin(a) * (r + k) * 1.08, y + .2 * math.sin(a * 3 + row), -math.cos(a) * (r + k) * .74)
            hp.tube([q(a0, -.1), q((a0 + a1) / 2, .4), q(a1, -.1)], [.40, .72, .40], rope(WARA, pitch=1.1, tone=.56, seed=i + row * 10), segs=6, n=4, name='obi')
    for i, (a, l) in enumerate(((-34, 5.2), (-6, 6.4), (24, 5.0), (150, 6.0), (205, 5.6))):
        a = math.radians(a)
        o = V(math.sin(a) * 5.7, 0, -math.cos(a) * 4.0)
        t = m.bone(f'obi_{i + 1}', 'hips', tuple(o + V(0, 12.4, 0)), dyn='tassel')
        for j in range(5):
            q = math.tau * j / 5
            d = V(math.cos(q) * .9, 0, math.sin(q) * .5)
            t.petal(o + V(0, 12.6, 0) + d * .3, o * 1.08 + V(0, 12.4 - l, 0) + d, 1.25, straw(WARA, tone=.60, seed=40 + j, bind=0), normal=tuple(d + o * .1), n=3, shape=[(0, .7), (.6, 1), (1, .2)], name='fusa')
        t.torus(tuple(o * 1.02 + V(0, 11.5, 0)), .62, .24, rope(WARA, pitch=.8, tone=.4), segs=7, ring=4, axis='y', name='kukuri')
    # 脛の藁巻きと草鞋
    for n, s in (('r', 1), ('l', -1)):
        b = m['shin_' + n]
        x = s * 1.9
        b.lathe([(2.55, 6.0), (2.75, 5.0), (2.95, 2.6), (2.75, 1.4)], straw(WARA, tone=.50, seed=50 + s, bind=0) + kokeru(52, .34), center=(x, 0, 0), segs=9, square=.5, name='maki')
        for y in (5.3, 3.9, 2.5):
            b.torus((x, y, 0), 2.85, .30, rope(WARA, pitch=.9, tone=.62, seed=int(y)), segs=12, ring=5, axis='y', name='himo')
        f = b
        out = [(math.sin(t) * 2.7 * (1 + .10 * math.cos(t)), -.25, -1.0 - math.cos(t) * 4.0) for t in np.linspace(0, math.tau, 13)[:-1]]
        f.surface([[(x + px * k, y, -1.0 + (pz + 1.0) * k) for (px, _, pz) in out + out[:1]] for k, y in ((.02, .42), (.8, .42), (1.0, .10), (.92, -.12))], straw(WARA, tone=.58, seed=56, axis='x', bind=.9), two_sided=True, name='zouri')
        for sx in (-1, 1):
            f.tube([(x + sx * .35, .6, -4.2), (x + sx * 2.2, 2.3, -1.6), (x + sx * 2.3, 2.2, 1.6)], [.34, .36, .34], rope(WARA, pitch=.9, tone=.64, seed=sx), segs=6, n=5, name='hanao')
        f.tube([(x - 2.3, 2.3, -1.3), (x, 2.75, -2.3), (x + 2.3, 2.3, -1.3)], .34, rope(WARA, pitch=.9, tone=.64), segs=6, n=4, name='hanao')
    # 腕の縄
    for n, s in (('r', 1), ('l', -1)):
        b = m['forearm_' + n]
        for i, y in enumerate((16.8, 15.8, 14.8)):
            b.torus((s * 6.0, y, 0), 2.62 - .06 * i, .40, rope(WARA, pitch=.9, tone=.56, seed=60 + i), segs=12, ring=5, axis='y', name='udenawa')
    return m


def daidara_ki():
    """根こそぎ引き抜いた黒松。原点は掴む所（幹の根もと寄り）、梢は +Y。高さ 60px、根と土が下へ 16px"""
    m = Model('jutsu/daidara_ki', density=3, seed=73, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    kawa = wood(MIKI, tone=.44, seed=2)
    P = [V(0, -7, 0), V(.6, 4, 0), V(-1.6, 18, .8), V(1.6, 34, -.6), V(-.6, 50, .4)]
    r.tube(P, [4.0, 3.1, 2.5, 1.7, .6], kawa, segs=9, n=14, name='miki')
    g = np.random.default_rng(5)
    for i in range(11):
        a = math.tau * i / 11 + g.uniform(-.2, .2)
        d = V(math.cos(a), 0, math.sin(a))
        l = g.uniform(7, 12)
        r.tube([V(0, -5, 0) + d * 2.6, V(0, -8.5, 0) + d * l * .6, V(0, -11 - g.uniform(0, 5), 0) + d * l], [1.4, .9, .12], kawa, segs=5, n=5, name='ne')
    r.lathe([(0, -4.6), (5.6, -5.0), (7.4, -7.4), (6.4, -11.0), (3.0, -13.4), (0, -14)], sand(TUTI, tone=.42, seed=4) + kokeru(6, .30), segs=10, square=.15, name='tuti')
    e = m.bone('ha', 'root', (0, 18, 0), dyn='feather')
    for i, (y, w) in enumerate(((17, 15), (24, 14.5), (31, 12.5), (38, 10.5), (45, 8), (51, 5.5))):
        for k in range(3 if i < 4 else 2 if i < 5 else 1):
            a = i * 1.3 + math.tau * k / 3
            d = V(math.cos(a), 0, math.sin(a)) * (w * .62 if i < 5 else 0)
            c = V(0, y + g.uniform(-1, 1), 0) + d
            if i < 5:
                e.tube([V(0, y - 3, 0), c - V(0, .6, 0)], [1.1, .3], kawa, segs=5, n=3, name='eda')
            q = w * .58
            happa(e, c, q * g.uniform(.95, 1.2), i * 5 + k, 'ki')
    return m


def daidara_iwa():
    """地面から引き抜いた大岩。原点は芯。上に草地、下から根と土。差し渡し 32px"""
    m = Model('jutsu/daidara_iwa', density=3, seed=75, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    r.lathe([(0, 9.5), (7.5, 9.0), (13.0, 6.0), (15.2, .5), (13.4, -6.0), (8.0, -11.0), (0, -12.6)], stone(IWA, tone=.46, seed=2, crack=1.0) + kokeru(3, .34), segs=9, square=.35, smooth=False, name='iwa')
    for c, k, sd in (((9.5, 4.0, 5.5), 6.6, 5), ((-9.0, -2.0, -6.5), 7.6, 6), ((-6.5, 5.5, 6.5), 6.0, 7), ((5.5, -6.0, -8.0), 6.4, 8)):
        r.lathe([(0, k), (k * .72, k * .7), (k, 0), (k * .66, -k * .74), (0, -k)], stone(IWA, tone=.44, seed=sd, crack=1.0) + kokeru(sd, .30), center=c, segs=7, square=.4, smooth=False, name='kado')
    kusa(r, (0, 9.2, 0), 9.5, 46, 7, 4.2)
    g = np.random.default_rng(7)
    for i in range(8):
        a = math.tau * i / 8 + g.uniform(-.3, .3)
        d = V(math.cos(a), 0, math.sin(a))
        r.tube([d * 7 + V(0, -9, 0), d * 9 + V(0, -14, 0), d * g.uniform(8, 12) + V(0, -17 - g.uniform(0, 5), 0)], [.9, .6, .08], wood(MIKI, tone=.42, seed=i), segs=5, n=4, name='ne')
    return m


def daidara_tori():
    """肩のまわりを巡る鳥。原点は胴、頭は -Z。翼開長 26px"""
    m = Model('jutsu/daidara_tori', density=2, seed=77, max_size=128)
    r = m.bone('root', None, (0, 0, 0))
    k = (0x14161C, 0x3A3E48, 0xB8B8B4)
    r.tube([(0, .4, -5.6), (0, .5, -2.4), (0, 0, 2.6), (0, 0, 5)], [.25, .85, .9, .25], base(.36, k), segs=6, n=6, name='dou')
    r.petal((0, .1, 3.4), (0, .2, 9.4), 3.6, base(.30, k), normal=(0, 1, 0), n=2, shape=[(0, .4), (1, 1)], name='o')
    r.taper((-.35, .1, -7.0), (.35, .7, -5.4), base(.7, (0x8A5A18, 0xD8962A, 0xF4D27A)), name='kuti')
    a = m.bone('hane_r', 'root', (.9, .5, -.6))
    a.surface([[(.6, .6, -2.4), (6.6, 1.0, -3.0)], [(.6, .5, 1.8), (6.6, .9, 1.4)]], base(.40, k), two_sided=True, name='hane')
    b = m.bone('saki_r', 'hane_r', (6.6, 1.0, -1.0))
    b.surface([[(6.6, 1.0, -3.0), (10.4, .9, -2.4), (13.6, .6, -.4)], [(6.6, .9, 1.4), (10.4, .8, 1.3), (12.6, .6, 1.8)]], base(.26, k), two_sided=True, name='saki')
    m.mirror()
    return m


def tori_ugoki():
    a = Moves('daidara_tori/tobu', 34, 'loop')
    for t, h, q in ((0, 26, 14), (4, -24, -10), (8, 24, 16), (12, -24, -10), (16, 10, 4), (26, 6, 2), (34, 26, 14)):
        a.k(t, hane_r=(0, 0, h), hane_l=(0, 0, -h), saki_r=(0, 0, q), saki_l=(0, 0, -q), ease='inout_sine')
    return [a]


# ================================================================ 瞳術・走馬灯
SHUURUSHI = (0x3A0C0A, 0xA02A1A, 0xE8785A)
KOKUSITU = (0x0C0A10, 0x2A2430, 0x7A7088)
TOMOSIBI = (0xB87838, 0xF2C878, 0xFFF4D4)
TOUROU_A, TOUROU_V = 17.0, 19.63                         # 辺までと角までの半径。描く時は2倍（8px=1ブロック）


@layer
def hiami(c, seed=0):
    """灯籠の紙: 真ん中が灯で明るく、桟ぎわと下が沈む。漉きの筋と、麻の繊維"""
    u, v = c.U * 2 - 1, c.V * 2 - 1
    c.base(TOMOSIBI, .60)
    c.tone += .26 * (1 - np.clip(np.hypot(u * .9, (v - .1) * .85), 0, 1)) - .12 * np.clip(np.abs(u) - .78, 0, 1) / .22
    c.tone += (c.n3(1.1, seed, 2) - .5) * .12 - .05 * ((c.t * 1.1) % 1 < .16)
    c.edge = 0


def _tourou(kami):
    """走馬灯。骨組みと紙は骨が同じ別の模型（紙だけ破るため）。原点は足もとの真ん中。六枚の戸は上の框で蝶番になり、外へ跳ね上がる"""
    m = Model('jutsu/soumatou_kami' if kami else 'jutsu/soumatou', density=3 if kami else 2.6, seed=83, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    yane = m.bone('yane', 'root', (0, 29.5, 0))
    hane = m.bone('hane', 'yane', (0, 27.6, 0))
    A, X = TOUROU_A, TOUROU_A * math.tan(math.pi / 6)
    shu, kuro, kin = lacquer(SHUURUSHI, tone=.50), lacquer(KOKUSITU, tone=.40), gold(tone=.55)
    for i in range(6):
        men = m.bone(f'men{i}', 'root', (0, 0, 0), rot=(0, i * 60, 0))
        to = m.bone(f'to{i}', f'men{i}', (0, 27.6, -A))
        if i and kami:
            for e in list(m[f'to{i % 2}'].elems) if i > 1 else ():
                m.copy_elem(e, f'to{i}')
            if i > 1:
                continue
        if kami:
            W = X - 1.5
            to.surface([[(W * u, y, -A) for u in (1, .5, 0, -.5, -1)] for y in (22.6, 18, 13.5, 9, 4.8)], hiami(seed=i), two_sided=True, smooth=False, name='kami')
            to.surface([[(W * u, y, -A) for u in (1, 0, -1)] for y in (26.8, 23.4)], hiami(seed=i + 9), two_sided=True, smooth=False, name='ranma')
            continue
        kado = m.bone(f'kado{i}', 'root', (0, 0, 0), rot=(0, i * 60 + 30, 0))
        yo = m.bone(f'yo{i}', 'yane', (0, 29.5, 0), rot=(0, i * 60, 0))
        yk = m.bone(f'yk{i}', 'yane', (0, 29.5, 0), rot=(0, i * 60 + 30, 0))
        f = m.chain(f'fusa{i}', f'yk{i}', [(0, 32.0, -27.6), (0, 28.6, -27.6), (0, 23.4, -27.6)], dyn='tassel')
        if i:                                              # 六つとも同じ絵を分け合う
            for n in ('men', 'to', 'kado', 'yo', 'yk'):
                for e in m[f'{n}0'].elems:
                    m.copy_elem(e, f'{n}{i}')
            for k in (1, 2):
                for e in m[f'fusa0_{k}'].elems:
                    m.copy_elem(e, f'fusa{i}_{k}')
            continue
        # 角の柱と、上下の輪
        kado.box((-.95, .2, -TOUROU_V - .5), (.95, 29.6, -TOUROU_V + 1.3), shu, name='hashira')
        for y in (.2, 26.6):
            kado.box((-1.2, y, -TOUROU_V - .8), (1.2, y + 2.0, -TOUROU_V + 1.5), kin, occlude=False, name='kana')
        kado.taper((-1.3, -1.0, -TOUROU_V - 1.8), (1.3, .6, -TOUROU_V + 1.6), kuro, top=(.8, .7), name='ashi')
        men.box((-X, .6, -A - .8), (X, 3.0, -A + .8), kuro, name='daiwa')
        men.box((-X, 1.4, -A - 1.0), (X, 2.1, -A + 1.0), shu, name='daiwa_shu')
        men.box((-X, 28, -A - .8), (X, 29.6, -A + .8), kuro, occlude=False, name='uwawa')
        # 戸: 框と、上の欄間の組子、下の腰板
        for x in (-1, 1):
            to.box((min(x * (X - 1.0), x * (X - 2.1)), 3.1, -A - .55), (max(x * (X - 1.0), x * (X - 2.1)), 27.8, -A + .55), shu, name='tate')
        for y, h in ((3.1, 1.7), (22.5, 1.0), (26.7, 1.1)):
            to.box((-X + 1.0, y, -A - .55), (X - 1.0, y + h, -A + .55), shu, name='yoko')
        for k in range(5):                                 # 欄間: 山形の組子（時を刻む針の形）
            x = (k - 2) * 2.9
            for q in (-1, 1):
                to.box((x - .2, 23.3, -A - .3), (x + .2, 27.0, -A + .3), kuro, rot=(0, 0, q * 22), name='kumiko')
        to.cbox((0, 3.9, -A - .62), (2.6, .9, .3), kin, name='tehiki')
        # 屋根: 反りのある六面。軒先ほど跳ねる
        g = []
        for a in np.linspace(0, 1, 6):
            R = 3.0 + 21.6 * a
            row = []
            for t in np.linspace(1, -1, 7):
                row.append((R * math.tan(math.pi / 6) * t, 29.9 + 12.6 * (1 - a) ** 1.75 + 2.8 * a ** 3 * abs(t) ** 3, -R))
            g.append(row)
        yo.surface(g, lacquer(KOKUSITU, tone=.46), two_sided=True, name='yane')
        yo.surface([[(x, y + .1, z - .1) for x, y, z in g[-1]], [(x * .985, y - 1.3, z + .3) for x, y, z in g[-1]]], shu, two_sided=True, smooth=False, name='noki')
        P = [(0, 30.2 + 12.6 * (1 - a) ** 1.75 + 2.8 * a ** 3, -(3.0 + 21.6 * a) / math.cos(math.pi / 6)) for a in np.linspace(0, 1, 6)]
        yk.tube(P + [(0, 35.4, -30.4), (0, 37.0, -29.2), (0, 36.2, -28.0)], [.62, .62, .64, .66, .7, .8, .62, .45, .3], kin, segs=5, n=10, occlude=False, name='muna')
        # 軒の隅から下がる房。先に小さな鈴
        f[0].tube([(0, 32.2, -27.6), (0, 28.6, -27.6)], .22, rope(tone=.5), segs=4, n=1, occlude=False, name='himo')
        f[0].lathe([(.1, 29.8), (.9, 29.6), (1.15, 28.6), (.8, 28.0), (0, 27.9)], kin, center=(0, 0, -27.6), segs=6, occlude=False, name='suzu')
        for k in range(5):
            a = k * 1.2566
            f[1].petal((.35 * math.sin(a), 28.2, -27.6 + .35 * math.cos(a)), (.8 * math.sin(a), 22.8 + .5 * (k % 2), -27.6 + .8 * math.cos(a)), .55, cloth((0x141C3C, 0x34508A, 0x8AAED0), tone=.55), normal=(math.sin(a), 0, math.cos(a)), n=2, occlude=False, name='fusa')
    if not kami:
        yane.lathe([(.1, 45.8), (1.2, 44.6), (1.9, 43.2), (1.2, 42.0), (3.2, 41.8), (3.4, 40.9), (2.2, 40.6)], kin, segs=8, occlude=False, name='houju')
        # 風車: 十二の刻。一枚おきに朱と生成り
        hane.tube([(0, 41, 0), (0, 22.5, 0)], [.5, .34], kin, segs=6, n=1, occlude=False, name='jiku')
        hane.lathe([(.4, 28.8), (2.4, 28.4), (2.6, 27.2), (.5, 26.8)], kuro, segs=8, occlude=False, name='koshiki')
        for i in range(12):
            a = math.radians(i * 30)
            def P(R, q, y):
                return (R * math.sin(a + q), y, -R * math.cos(a + q))
            mat = paper((0x7A1A12, 0xC84430, 0xF4A080) if i % 2 else (0x9A8460, 0xEADCB8, 0xFFFAEA), tone=.56, seed=i)
            hane.surface([[P(R, -.20, 28.6 - .02 * R), P(R, 0, 28.0), P(R, .20, 27.0 + .02 * R)] for R in (2.2, 7, 11.4, 14.6)], mat, two_sided=True, smooth=False, occlude=False, name='hane')
            hane.tube([P(2.2, 0, 28.05), P(14.9, 0, 28.05)], .16, kuro, segs=4, n=1, occlude=False, name='hone')
    return m


def soumatou():
    return _tourou(False)


def soumatou_kami():
    return _tourou(True)


def soumatou_ugoki():
    """開いた戸が順に下りて閉じる(0〜13)。終わりは内から押されて花のように開く。風車は逆へ回り続ける"""
    out = []
    for n in ('soumatou', 'soumatou_kami'):
        a = Moves(f'{n}/tojiru', 16)
        for i in range(6):
            t = 2.0 + (0, 2, 4, 5, 3, 1)[i] * 1.1
            for q, x, e in ((0, 96, 'linear'), (t, 100, 'out_sine'), (t + 3.4, -5, 'in_quad'), (t + 4.6, 4, 'out_sine'), (t + 5.8, 0, 'inout_sine')):
                a.k(q, e, **{f'to{i}': (x, 0, 0)})
        b = Moves(f'{n}/hiraku', 22)
        for i in range(6):
            t = (0, 2, 4, 5, 3, 1)[i] * .7
            for q, x, e in ((0, 0, 'linear'), (t, -3, 'inout_sine'), (t + 3.2, 74, 'out_quad'), (t + 7, 60, 'inout_sine'), (t + 11, 66, 'inout_sine'), (22, 65, 'inout_sine')):
                b.k(q, e, **{f'to{i}': (x, 0, 0)})
        for q, y in ((0, 0), (2, 1.6), (6, 0), (8, .4), (10, 0)):
            b.k(q, 'inout_sine', yane_pos=(0, y, 0))
        c = Moves(f'{n}/mawaru', 48, 'loop')
        for q in range(0, 49, 8):
            c.k(q, 'linear', hane=(0, -360 * q / 48, 0))
        out += [a, b] + ([c] if n == 'soumatou' else [])
    return out


def yakuhou():
    """薬包: 粉薬を五角に折りこんだ半紙。朱の印と、墨の「薬」の代わりの三本線。原点は真ん中、差し渡し 7px"""
    m = Model('jutsu/yakuhou', density=5, seed=81, max_size=128)
    r = m.bone('root', None, (0, 0, 0))
    k = paper((0x8C7A5C, 0xE0D4B4, 0xFFFBEE), tone=.60, seed=3)
    P = [(-3.3, 1.2), (-2.0, -2.6), (2.0, -2.6), (3.3, 1.2), (0, 3.4)]
    q = [(x * .55, .9, z * .55) for x, z in P]
    for s in (1, -1):                                     # ふくらんだ表と裏
        r.surface([[(x, 0, z) for x, z in P + P[:1]], [(x, s * y, z) for x, y, z in q + q[:1]], [(0, s * 1.1, .1)] * 6], k, two_sided=True, smooth=False, name='kami')
    r.surface([[(-3.3, .12, 1.2), (0, .12, 3.4), (3.3, .12, 1.2)], [(-1.2, 1.06, .1), (0, 1.12, -.5), (1.2, 1.06, .1)]], paper((0x7C6A4C, 0xCDBE9A, 0xF6EED8), tone=.52, seed=5), two_sided=True, smooth=False, name='ori')
    r.box((-.75, 1.06, -1.7), (.75, 1.22, -.5), base(.6, (0x6A1410, 0xB8341E, 0xE86A44)), name='in')
    for i in range(3):
        r.box((-1.5 + i * .34, 1.0, .5), (-1.32 + i * .34, 1.2, 1.5), base(.2, (0x120E0C, 0x2A2420, 0x4A423C)), name='sumi')
    return m


SENZO = [0, 0x10182C, .3, 0x2E4A70, .55, 0x6E98B8, .8, 0xC4E0E4, 1, 0xF6FFF8]

IRO = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]
BEASTS = {
    'kaki_no_ha': (kaki_no_ha, lambda: [], None, IRO), 'tanuki_o': (tanuki_o, lambda: [], None, IRO), 'chagama': (chagama, lambda: [], None, IRO),
    'tatami': (tatami, lambda: [], None, IRO), 'soroban_tama': (soroban_tama, lambda: [], None, IRO), 'soroban_waku': (soroban_waku, lambda: [], None, IRO), 'soroban_ore': (soroban_ore, lambda: [], None, IRO),
    'nemurineko': (nemurineko, nemurineko_ugoki, None, IRO),
    'kyuuri_uma': (kyuuri_uma, uma_ugoki, None, IRO), 'nasu_ushi': (nasu_ushi, ushi_ugoki, None, IRO), 'senzo': (senzo, senzo_ugoki, None, SENZO),
    'soumatou': (soumatou, soumatou_ugoki, None, IRO), 'soumatou_kami': (soumatou_kami, lambda: [], None, IRO),
    'yakuhou': (yakuhou, lambda: [], None, IRO),
    'daidara_yosooi': (daidara_yosooi, lambda: [], None, IRO), 'daidara_ki': (daidara_ki, lambda: [], None, IRO), 'daidara_iwa': (daidara_iwa, lambda: [], None, IRO), 'daidara_tori': (daidara_tori, tori_ugoki, None, IRO),
    'kudagitsune': (kudagitsune, lambda: [], fuda_skins, KUDA), 'kudagitsune_o': (kudagitsune_o, lambda: [], None, KUDA),
}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
