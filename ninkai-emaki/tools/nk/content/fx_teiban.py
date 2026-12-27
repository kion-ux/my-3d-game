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
from nk.paint import (cloth, dirt, fur, gold, grad, hole, lacquer, layer, paper, rope, steel, straw, wagara, wood)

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


IRO = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]
BEASTS = {
    'kaki_no_ha': (kaki_no_ha, lambda: [], None, IRO), 'tanuki_o': (tanuki_o, lambda: [], None, IRO), 'chagama': (chagama, lambda: [], None, IRO),
    'tatami': (tatami, lambda: [], None, IRO), 'soroban_tama': (soroban_tama, lambda: [], None, IRO), 'soroban_waku': (soroban_waku, lambda: [], None, IRO), 'soroban_ore': (soroban_ore, lambda: [], None, IRO),
    'kudagitsune': (kudagitsune, lambda: [], fuda_skins, KUDA), 'kudagitsune_o': (kudagitsune_o, lambda: [], None, KUDA),
}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
