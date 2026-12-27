"""影遁の奥義の模型: 百鬼夜行の妖たち。錦絵の刷りの色（濃い藍墨に、朱・黄土・胡粉・青緑）で塗る。

    tools/dev/heavy.sh python3 tools/nk/content/fx_eiton.py [名前 …] [--view 出力先 [--quick]]

固有の色を持つので、術では影遁の道具 client/jutsu/eiton/Ayakashi が、段で割った陰と墨の輪郭を付けて描く。
原点は足元の中央、正面は -Z。囃子の一拍 = 10tick。歩きのクリップは 20tick で二歩、どれも 0 と 10 で足が着く。
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import ASSETS
from nk import paint as P
from nk import render as R
from nk.content.fx_beasts import Moves, add, both
from nk.content.fx_ougi import front_z, rings
from nk.fxkit import _seg_dist, dome, spiral, tuft
from nk.mathx import bezier, euler, fbm, noise, norm, skeleton, smoothstep, to_euler
from nk.model import Model, V
from nk.paint import layer

# 刷りの色（影, 基調, 明）
SUMI = (0x05050B, 0x14121F, 0x35304C)       # 藍墨。体の地
NIBI = (0x0E0E1C, 0x2A2A42, 0x5C5E80)       # 薄墨
AI = (0x0A1230, 0x1B2F68, 0x4C74B8)         # ベロ藍
SHU = (0x560E18, 0xB62C1C, 0xEC6E48)        # 朱
KAMI = (0x9C8C72, 0xE8DBBC, 0xFFF8E6)       # 紙・胡粉
KIN = (0x6C4414, 0xC48E32, 0xF6D680)        # 黄土・金
ROKU = (0x0E2C30, 0x2A605C, 0x78AC94)       # 青緑
HADA = (0x5C6C8C, 0xAFBFC4, 0xF0EFDC)       # 妖の肌（青ざめた胡粉）
HI = (0xA8340E, 0xF59A34, 0xFFF0B4)         # 灯の透ける紙
KI = (0x2C1A18, 0x6A4430, 0xB08058)
NIKU = (0x4A0C1C, 0xA82438, 0xEE6A6A)       # 舌・口の中
HONE = (0x7C745E, 0xD6CBA8, 0xFBF4DA)
FUDE = os.path.join(ASSETS, 'font/fude.ttf')
STEP = 1.30                                  # 一拍で進む長さ（ブロック）。client の Gyouretsu.STEP と同じ


# ---------------------------------------------------------------- 塗り
@layer
def nuri(c, r, tone=.5, bo=0.0, grain=.05, sen=0.0):
    """版で刷った平らな色。bo=上から下へのぼかし（正で上が明るい） grain=ばれんの木目 sen=面の縁に置く墨の線(px)"""
    c.base(r, tone)
    w = c.P
    n = noise(np.stack([w[..., 0] * .16, w[..., 1] * 1.5, w[..., 2] * .16], -1), 1, 3)
    c.tone += (n - .5) * 2 * grain + bo * (.5 - c.V)
    if sen:
        k = max(1, int(round(sen * c.dens)))
        e = np.minimum(np.minimum(c.ix, c.w - 1 - c.ix), np.minimum(c.iy, c.h - 1 - c.iy)) < k
        c.fill(SUMI, e, .30)
    c.edge, c.ao = .35, .8


@layer
def fude_sen(c, r, pts, w=.5, tone=.4, side=True, taper=True, front=None):
    """立体の折れ線に沿って筆で引いた線。side=左右両方 front=z がこれより前だけ"""
    q = np.asarray(pts, float)
    q = bezier(q, (len(q) - 1) * 6) if len(q) > 2 else q
    for s in ((1, -1) if side else (1,)):
        d, al = _seg_dist(c.P, q * V(s, 1, 1))
        ww = w * (1 - .72 * np.abs(al * 2 - 1) ** 2.0) if taper else w
        m = d < ww
        if front is not None:
            m &= c.P[..., 2] < front
        c.fill(r, m, tone)


@layer
def maru(c, r, center, rad, tone=.5, side=True, soft=0.0):
    """丸く刷り分ける（頬・目の隈）"""
    for s in ((1, -1) if side else (1,)):
        k = np.linalg.norm(c.P - V(center) * V(s, 1, 1), axis=-1) / rad
        c.fill(r, k < 1, tone)
        if soft:
            c.tone[(k >= 1) & (k < 1 + soft)] -= .10


@layer
def me(c, iris=KIN, pupil=.34, look=(0, 0), lid=0.0, vein=.0, ring=True, slit=False):
    """目玉。胡粉の白・色の輪・墨の瞳・白い光。lid=上まぶたの影"""
    x, y = c.U * 2 - 1, c.V * 2 - 1
    r = np.hypot(x, y)
    c.base(KAMI, .80)
    c.tone -= .22 * smoothstep(.55, 1, r)
    if vein:
        a = np.arctan2(y, x)
        m = (np.abs((a * 2.2 + 1.3 * np.sin(r * 7)) % 1 - .5) < .05 + .06 * r) & (r > .62)
        c.fill(SHU, m, .55)
    k = np.hypot(x - look[0], y - look[1])
    ir = pupil + .24
    c.fill(iris, k < ir, .5)
    c.tone[k < ir] += (.22 * (y - look[1] + .2))[k < ir]
    c.fill(SUMI, (k < ir) & (k > ir - .07), .2)
    pu = (np.abs(x - look[0]) < pupil * .42 * (1 - (y / .8) ** 2)) & (k < ir) if slit else k < pupil
    c.put(0x07060C, pu)
    c.put(0xFFFDF2, np.hypot(x - look[0] + pupil * .55, y - look[1] + pupil * .62) < pupil * .34)
    if ring:
        c.put(0x0A0810, r > .90)
    if lid:
        c.fill(SUMI, y < -1 + 2 * lid, .3)
    c.edge = c.ao = 0


@layer
def gara(c, name, r, tone=.55, k=1):
    """小紋"""
    c.fill(r, P.tile_mask(c, name, k=k), tone)


@layer
def dan(c, r, period, on=.5, tone=.5, ph=0.0):
    """高さで刷り分ける横段"""
    c.fill(r, ((c.P[..., 1] / period + ph) % 1) < on, tone)


_moji = {}


def moji(text, w, h, size=.92):
    """縦書きの筆文字の抜き型。w×h 画素の bool"""
    key = (text, w, h)
    if key not in _moji:
        s = 8
        im = Image.new('L', (w * s, h * s), 0)
        d = ImageDraw.Draw(im)
        n = len(text)
        px = int(min(w, h / n) * s * size)
        f = ImageFont.truetype(FUDE, px)
        for i, ch in enumerate(text):
            b = d.textbbox((0, 0), ch, font=f)
            d.text((w * s / 2 - (b[0] + b[2]) / 2, h * s * (i + .5) / n - (b[1] + b[3]) / 2), ch, 255, font=f)
        _moji[key] = np.asarray(im.resize((w, h), Image.BOX)) > 110
    return _moji[key]


@layer
def sho(c, text, r=SUMI, tone=.25, v=(0, 1), size=.92, flip=False):
    """面いっぱいに縦書きの字。v=この面が全体の縦のどこか（布を節に分けた時）"""
    n = int(round(c.h / (v[1] - v[0])))
    m = moji(text, c.w, n, size)
    o = int(round(n * v[0]))
    g = m[o:o + c.h]
    if g.shape[0] < c.h:
        g = np.pad(g, ((0, c.h - g.shape[0]), (0, 0)))
    c.fill(r, g[:, ::-1] if flip else g, tone)


@layer
def yabure(c, depth=2.0, seed=0, freq=.7):
    """裾の破れ"""
    n = noise(np.stack([c.X * freq, c.X * 0 + seed, c.X * 0], -1), 1, 7 + seed)
    c.a[c.hpx - c.Y < depth * (n * 1.5 - .2)] = 0


def ribs3(b, secs, mat, segs=14, **k):
    return rings(b, secs, mat, segs, **k)


def egg(b, c, rx, ry, rz, mat, segs=14, n=8, front=1.0, **k):
    """卵形の塊。front=前のふくらみ"""
    secs = []
    for i in range(n + 1):
        a = math.pi * (i / n)
        w = max(.06, math.sin(a))
        secs.append((c[1] + ry * math.cos(a), rx * w, rz * w * front, rz * w, 0, c[2], c[0]))
    return rings(b, secs, mat, segs, **k)


def geta(b, x, z, thong=SHU, one=False):
    """下駄。one=一本歯"""
    w = nuri(KI, .52, .2) + P.tone(-.04)
    b.box((x - 2.6, 2.6, z - 5.0), (x + 2.6, 3.6, z + 3.8), w, name='geta')
    for q in ((-.6,) if one else (-2.8, 1.8)):
        b.box((x - 2.4, 0, z + q - .5), (x + 2.4, 2.6, z + q + .6), nuri(KI, .36), name='geta')
    b.tube([(x, 3.6, z - 3.6), (x - 1.6, 4.6, z - 1.6), (x - 2.3, 3.6, z + 1.2)], .42, nuri(thong, .5), segs=4, n=4, name='hanao')
    b.tube([(x, 3.6, z - 3.6), (x + 1.6, 4.6, z - 1.6), (x + 2.3, 3.6, z + 1.2)], .42, nuri(thong, .5), segs=4, n=4, name='hanao')


# ---------------------------------------------------------------- 歩き
class Ugoki(Moves):
    """x の回転を「前へ倒れる・腕と脚は負で前へ振れる・顎は正で開く」に読み替えた Moves"""

    def k(self, t, ease='smooth', **ch):
        return super().k(t, ease, **{c: v if c.endswith(('_pos', '_scl')) else (-v[0], v[1], v[2]) for c, v in ch.items()})


def amp(leg_px, size):
    """一拍 STEP ブロック進む歩幅になる、脚の振れ角"""
    return math.degrees(math.asin(min(.8, STEP * 16 / size / 2 / leg_px)))


def biped(c, a, knee=34, bob=1.4, sway=3.0, lean=4, twist=7, foot=True, body='body', hip=None):
    """二歩で一巡り。0 で右足、10 で左足が着く"""
    L = c.length
    for s, ph in (('r', 0.0), ('l', .5)):
        c.cyc(f'leg_{s}', [(.0, -a, 0, 0), (.12, -a * .72, 0, 0), (.5, a, 0, 0), (.62, a * .75, 0, 0), (.80, -a * .9, 0, 0), (.92, -a * 1.22, 0, 0)], ph)
        c.cyc(f'shin_{s}', [(.0, 4, 0, 0), (.12, 10, 0, 0), (.45, 4, 0, 0), (.62, knee, 0, 0), (.76, knee * .8, 0, 0), (.92, 2, 0, 0)], ph)
        if foot:
            c.cyc(f'foot_{s}', [(.0, a * .55, 0, 0), (.14, -4, 0, 0), (.42, -a * .7, 0, 0), (.56, a * .6, 0, 0), (.80, -a * .2, 0, 0)], ph)
    n = 16
    for i in range(n + 1):
        u = i / n
        w = 2 * math.pi * u
        c.k(L * u, **{f'{body}_pos': (-sway * .22 * math.sin(w), -bob * (.55 + .45 * math.cos(2 * w - .5)), 0), body: (lean + 1.6 * math.cos(2 * w - .9), twist * math.cos(w), sway * math.sin(w))})
    return c


# ================================================================ 一つ目小僧
def kozou():
    m = Model('jutsu/hyakki_kozou', density=2, seed=11, max_size=512)
    body = m.bone('body', None, (0, 12, 0))
    kimono = nuri(AI, .50, .26) + gara('asanoha', AI, .72)
    hem = kimono + P.L(lambda c: c.fill(KAMI, (c.P[..., 1] < 8.2) & (c.P[..., 1] > 7.2), .6))
    rings(body, [(21.0, 3.6, 2.6, 2.6, .1), (19.6, 5.4, 3.6, 3.4, .15), (16, 5.6, 4.0, 3.8, .15), (12.4, 5.2, 3.9, 3.7, .15), (9, 6.4, 5.0, 4.8, .12), (5.4, 7.4, 5.9, 5.8, .10)], hem, 14, name='kimono')
    eri = nuri(KAMI, .62)
    body.tube([(-2.8, 21.2, .4), (-1.8, 19.6, -3.4), (1.2, 14.4, -4.4)], .7, eri, segs=4, n=6, name='eri')
    body.tube([(2.8, 21.2, .4), (1.8, 19.6, -3.5), (-1.2, 14.4, -4.5)], .7, eri, segs=4, n=6, name='eri')
    rings(body, [(14.4, 5.6, 4.3, 4.1, .15), (13.6, 6.0, 4.6, 4.4, .15), (11.2, 6.0, 4.6, 4.4, .15), (10.4, 5.6, 4.4, 4.2, .15)], nuri(SHU, .50) + gara('yokoshima', SHU, .72), 14, name='obi')
    for s in (-1, 1):
        body.petal((0, 12.6, 4.6), (s * 7.0, 15.4, 6.6), 4.4, nuri(SHU, .54, .3), normal=(0, .2, 1), cup=1.0, name='musubi')
    # 背に負った破れ笠
    kasa = P.straw('wara', tone=.42) + add(lambda c: -.12 * (np.hypot(c.P[..., 0], c.P[..., 1] - 18) % 2.2 < .5))
    body.lathe([(.4, 4.4), (3.6, 3.2), (9.0, .2), (9.4, -.3)], kasa, center=(0, 18, 8.6), segs=14, axis='z', two_sided=True, density=2, name='kasa')
    # 頭
    head = m.bone('head', 'body', (0, 21.5, 0))
    face = nuri(HADA, .62, .10) + P.L(lambda c: c.fill(NIBI, c.P[..., 1] > 35.4 + 1.1 * np.sin(c.P[..., 0] * .9), .62)) + maru(SHU, (5.2, 25.4, -6.8), 1.9, .66) \
        + fude_sen(SUMI, [(-5.4, 24.6, -7.4), (-2.6, 22.9, -8.6), (0, 22.6, -8.8), (2.6, 22.9, -8.6), (5.4, 24.6, -7.4)], .42, .2, side=False) \
        + fude_sen(SUMI, [(5.2, 24.0, -7.4), (5.9, 25.2, -7.0)], .3, .2)
    rings(head, [(38.2, 1.6, 1.6, 1.8, 0), (37.4, 4.6, 4.4, 4.8, 0), (35.2, 7.4, 7.2, 7.4, .02), (32, 9.0, 8.8, 8.6, .05), (28.4, 9.3, 9.2, 8.6, .08), (25.2, 8.6, 8.8, 7.6, .10), (22.6, 6.6, 7.0, 5.4, .08), (21.2, 3.0, 3.6, 2.6, .0)], face, 18, density=3, caps=(True, True), name='head')
    for s in (-1, 1):
        dome(head, (s * 9.2, 28.0, .6), (s, 0, -.3), 1.8, 2.5, nuri(HADA, .54) + maru(NIKU, (9.6, 28, .4), 1.0, .5), bulge=.9, seg=3, density=3, name='mimi')
    ns = norm(V(0, .06, -1))
    dome(head, (0, 30.2, -8.0), ns, 5.7, 5.0, nuri(SUMI, .36), bulge=1.2, seg=6, density=3, name='kuma')
    eye = m.bone('eye', 'head', (0, 30.2, -6.4))
    dome(eye, (0, 30.2, -8.3), ns, 5.0, 4.5, me(KIN, .36, (0, .04), vein=.5), bulge=2.2, seg=8, density=6, name='me')
    lid = m.bone('lid', 'head', (0, 30.2, -5.0))
    head.tube([(-5.4, 35.0, -7.2), (0, 36.6, -8.0), (5.4, 35.0, -7.2)], [.4, 1.35, .4], nuri(SUMI, .3), segs=6, n=8, density=3, name='mayu')
    lid.surface([[(x, 30.2 + 5.4 * math.cos(math.radians(a)) + .2, -8.2 - 2.6 * math.sin(math.radians(a)) * math.sqrt(max(0, 1 - (x / 5.6) ** 2))) for x in np.linspace(5.4, -5.4, 9)] for a in (4, 22, 42)], nuri(HADA, .5) + P.hem(SUMI, width=.6), density=3, name='mabuta')
    t1 = m.bone('tongue_1', 'head', (0, 22.9, -8.2), dyn='tail')
    t2 = m.bone('tongue_2', 't' and 'tongue_1', (0, 20.4, -10.4), dyn='tail')
    tg = nuri(NIKU, .56, .2) + fude_sen(NIKU, [(0, 23, -9), (0, 20, -11), (0, 16, -11)], .3, .3, side=False)
    t1.taper((-1.8, 20.0, -10.6), (1.8, 23.2, -8.2), tg, top=(.8, .5), shift=(0, 1.2), density=3, name='shita')
    t2.taper((-1.8, 15.6, -10.8), (1.8, 20.6, -9.6), tg, bottom=(.6, .8), density=3, name='shita')
    # 腕: 袖と、拍子木を持つ箱の手
    arm = m.bone('arm_r', 'body', (-5.2, 19.6, 0))
    fore = m.bone('fore_r', 'arm_r', (-9.0, 13.4, 0))
    sode = kimono + P.hem(KAMI, width=.8)
    arm.taper((-10.4, 12.6, -2.4), (-4.6, 20.6, 2.4), kimono, top=(.8, .8), shift=(1.2, 0), density=2, name='ude')
    fore.taper((-12.0, 5.0, -2.8), (-7.4, 14.0, 2.8), sode, top=(.8, .8), density=2, name='sode')
    hand = m.bone('hand_r', 'fore_r', (-9.4, 6.0, 0))
    hand.box((-11.0, 2.4, -1.6), (-7.8, 6.0, 1.6), nuri(HADA, .60, .2), name='te')
    hand.box((-10.4, 2.8, -7.6), (-8.4, 5.0, 3.0), nuri(KI, .66, sen=.3) + P.tone(.05), name='ki')
    leg = m.bone('leg_r', 'body', (-2.7, 12, 0))
    shin = m.bone('shin_r', 'leg_r', (-2.7, 7.6, -.2))
    foot = m.bone('foot_r', 'shin_r', (-2.7, 3.8, 0))
    leg.taper((-4.4, 7.2, -1.8), (-1.0, 12, 1.8), nuri(HADA, .5), density=2, name='momo')
    shin.taper((-4.0, 3.4, -1.5), (-1.4, 7.8, 1.5), nuri(HADA, .52), density=2, name='sune')
    foot.box((-4.4, 3.6, -3.6), (-1.0, 5.2, 1.8), nuri(KAMI, .60, .2), name='tabi')
    geta(foot, -2.7, -.6)
    both(m)
    return m


def kozou_clips():
    c = Ugoki('hyakki_kozou/ayumu', 20, 'loop', (0, 3))
    biped(c, amp(12, 2.3), 30, 1.0, 5, 3, 9)
    c.wave('head', (3, 0, 5), 1, .10, mid=(-2, 0, 0)).wave('eye', (2, 14, 0), 1, .3)
    # 拍子木: 胸の前で開き、拍の頭で打ち合わせる
    for t, o in ((0, 0), (1.5, 6), (5.5, 26), (8.6, 24), (10, 0), (11.5, 6), (15.5, 26), (18.6, 24), (20, 0)):
        c.s(t, 'in_cubic' if o == 0 else 'out_cubic', arm=(-52 - o * .3, -8 - o * .4, 4 + o * .7), fore=(-46, 30 - o * .9, 0))
    c.k(0, lid=(0, 0, 0)).k(12, lid=(0, 0, 0)).k(13, lid=(34, 0, 0)).k(14.4, lid=(0, 0, 0)).k(20, lid=(0, 0, 0))
    # のぞきこむ: 立ち止まり、首を突き出して目玉を寄せる
    d = Ugoki('hyakki_kozou/nozoku', 40, 'hold', (4, 6))
    d.k(0, body=(3, 0, 0), head=(0, 0, 0), eye=(0, 0, 0), lid=(0, 0, 0), body_pos=(0, 0, 0), eye_scl=(1, 1, 1))
    d.k(8, 'out_cubic', body=(26, 0, 0), head=(-14, 0, 14), eye=(0, 0, 0), eye_scl=(1.12, 1.12, 1.25))
    d.k(16, body=(28, 0, 0), head=(-14, 0, -12), eye=(0, 12, 0), lid=(0, 0, 0)).k(18, lid=(40, 0, 0)).k(20, lid=(0, 0, 0))
    d.k(30, body=(24, 0, 0), head=(-12, 0, 6), eye=(0, 0, 0)).k(40, body=(3, 0, 0), head=(0, 0, 0), eye_scl=(1, 1, 1))
    for t, o in ((0, 10), (8, 26), (30, 26), (40, 6)):
        d.s(t, arm=(-40 - o * .3, -8, 6 + o * .5), fore=(-50, 20, 0), leg=(-6, 0, 0), shin=(8, 0, 0))
    return [c, d]


# ================================================================ 唐傘
def kasa():
    m = Model('jutsu/hyakki_kasa', density=2, seed=12, max_size=768)
    hop = m.bone('body', None, (0, 20, 0))
    m.bone('top', 'body', (0, 22, 0))
    top = m['top']
    N, LN = 11, 27.0

    @layer
    def kami(c, front):
        """蛇の目: 朱の地に、胡粉の太い輪。骨は墨、継ぎ当てと破れ"""
        l = np.linalg.norm(c.P - V(0, 46, 0), axis=-1)
        c.base(SHU, .50)
        c.tone += .16 * (1 - l / LN) + (noise(c.P * .5, 1, 5) - .5) * .12
        c.fill(KAMI, (l > 12.5) & (l < 18.5), .62 if not front else .66)
        c.fill(SUMI, l < 4.6, .40)
        c.fill(KIN, (l > 4.6) & (l < 5.4), .6)
        c.fill(SUMI, l > LN - 1.0, .32)
        x = np.abs(c.U * 2 - 1)
        c.fill(SUMI, x > .95, .3)
        c.fill(SUMI, (np.abs(c.U * 2 - 1) < .045), .34)
        c.edge, c.ao = 0, .55
        if not front:
            n = noise(c.P * .34 + 3, 1, 8)
            c.a[(l > 19) & (n > .80)] = 0
            c.fill(ROKU, (l > 7) & (l < 12) & (noise(c.P * .22 + 9, 1, 4) > .72), .5)

    bld = math.radians(27)
    for i in range(N):
        y = m.bone(f'y{i}', 'top', (0, 46, 0), rot=(0, 360 * i / N, 0))
        r = m.bone(f'r{i}', f'y{i}', (0, 46, 0))
        half = math.pi / N * 1.06
        g = []
        for a in range(8):
            t = a / 7
            l = 1.2 + (LN - 1.2) * t
            row = []
            for b_ in range(5):
                u = b_ / 4 * 2 - 1
                sag = 1 - .10 * (1 - u * u) * t                   # 骨の間が内へたるむ
                rad = l * math.sin(bld) * (1.0 if abs(u) > .99 else sag) + .3
                ll = l * (1 - .05 * (1 - u * u) * smoothstep(.6, 1, t))
                row.append((-math.sin(u * half) * rad, 46 - ll * math.cos(bld), -math.cos(u * half) * rad))
            g.append(row)
        r.surface(np.array(g), kami(i == 0), two_sided=True, density=2.5 if i else 3.5, name='kami')
    # 頭巾（かしら）
    top.lathe([(.5, 51), (1.5, 50.4), (1.2, 49), (2.6, 47.2), (3.0, 45.6), (2.4, 44.6)], nuri(SUMI, .4, .3), segs=9, name='kashira')
    top.torus((0, 45.4, 0), 2.7, .5, nuri(KIN, .6), segs=10, ring=4, axis='y', name='kin')
    top.tube([(0, 45, 0), (0, 22, 0)], .8, nuri(KI, .4), segs=6, n=2, name='e')
    # 顔は正面の骨に載る
    f = m.bone('face', 'r0', (0, 34, -6))
    nn = norm(V(0, -math.sin(bld), -math.cos(bld)))
    ax = V(0, -math.cos(bld), -math.sin(bld))

    def on(l, x=0, h=0):
        return V(0, 46, 0) + ax * l + nn * h + V(x, 0, 0)
    dome(f, on(14.6, h=-.3), nn, 5.4, 5.0, nuri(SUMI, .34), bulge=1.2, seg=6, density=3, name='kuma')
    eye = m.bone('eye', 'face', on(14.6, h=-3))
    dome(eye, on(14.6), nn, 4.7, 4.3, me(ROKU, .34, (.0, .1), vein=.6), bulge=2.6, seg=8, density=6, name='me')
    f.tube([on(9.6, -5.6, -.6), on(8.6, 0, 1.0), on(9.6, 5.6, -.6)], [.3, 1.0, .3], nuri(SUMI, .3), segs=5, n=7, density=3, name='mayu')
    mouth = m.bone('jaw', 'face', on(21.6))
    dome(mouth, on(22.2, h=-.2), nn, 4.6, 2.4, nuri(NIKU, .26) + P.L(lambda c: c.fill(KAMI, (c.V < .24) & (np.abs((c.U * 8) % 1 - .5) < .42), .7)), bulge=.8, seg=6, density=4, name='kuchi')
    tg = nuri(NIKU, .58, .25)
    pts = [on(22.6, h=.4), on(26.4, h=3.6), on(31.5, h=4.4), on(36.5, h=3.4), on(41, h=1.2)]
    ch = m.chain('tongue', 'jaw', pts, dyn='tail')
    for i, b in enumerate(ch):
        a, q = pts[i], pts[i + 1]
        w0, w1 = 2.1 - .22 * i, 2.1 - .22 * (i + 1)
        d = norm(q - a)
        up = np.cross(V(1, 0, 0), d)
        b.surface([[a + V(-w0, 0, 0), a + up * .7, a + V(w0, 0, 0)], [q + d * .4 + V(-w1, 0, 0), q + d * .4 + up * .7, q + d * .4 + V(w1, 0, 0)]], tg, two_sided=True, density=3, name='shita')
    # 腕は骨のように細い
    arm = m.bone('arm_r', 'top', (-3.0, 38, -1))
    fore = m.bone('fore_r', 'arm_r', (-13, 34, -3))
    hd = nuri(HADA, .5, .2)
    arm.tube([(-3.0, 38, -1), (-8, 37, -2.4), (-13, 34, -3)], [1.0, .9, .8], hd, segs=6, n=4, name='ude')
    fore.tube([(-13, 34, -3), (-16, 38, -4), (-18, 43, -4.6)], [.9, .85, .7], hd, segs=6, n=4, name='ude')
    fore.box((-19.6, 42.4, -6.2), (-16.6, 45.8, -3.2), hd, name='te')
    # 一本足: たくましい腿とすね、すね毛、一本歯の下駄
    leg = m.bone('leg', 'body', (0, 21, 0))
    shin = m.bone('shin', 'leg', (0, 11.6, -.4))
    foot = m.bone('foot', 'shin', (0, 4.4, 0))
    ke = nuri(HADA, .54, .2) + P.L(lambda c: c.fill(SUMI, (noise(np.stack([c.s * 1.9, c.t * .9, c.s * 0], -1), 1, 6) > .78) & (c.P[..., 2] > -1.4), .3))
    rings(leg, [(23, 3.0, 2.8, 2.8, .1), (19, 3.4, 3.2, 3.4, .1), (14, 2.9, 2.9, 2.9, .1), (11, 2.4, 2.6, 2.2, .1, -.2)], nuri(HADA, .52, .2), 9, caps=(False, True), name='momo')
    rings(shin, [(12, 2.4, 2.6, 2.2, .1, -.3), (9, 2.6, 2.2, 3.2, .1, .3), (6, 2.1, 1.9, 2.2, .1, .2), (4, 1.9, 1.9, 1.9, .1)], ke, 9, caps=(True, True), name='sune')
    foot.box((-2.3, 3.4, -4.8), (2.3, 5.2, 2.4), nuri(HADA, .58, .2), name='ashi')
    geta(foot, 0, -.6, one=True)
    both(m, only=['arm_r', 'fore_r'])
    return m


def kasa_clips():
    c = Ugoki('hyakki_kasa/ayumu', 10, 'loop', (0, 3))
    # 着地 0 → 沈む 2 → 蹴る 4.4 → 頂 7 → 着地 10。傘は落ちる時に風をはらんで開く
    TL = 9.4
    for t, a, y, op, tilt in ((0, 12, 0, 40, 7), (2.0, 46, 0, 8, 13), (4.2, 4, 1.5, -4, -5), (7.0, 26, 13, 18, -7), (8.8, 14, 6, 36, 2), (10, 12, 0, 40, 7)):
        dn = 2 * TL * (1 - math.cos(math.radians(a)))
        e = 'smooth'
        c.k(t, e, body_pos=(0, y - (dn if y < 1 else 0), 0), body=(tilt, 0, 0), leg=(-a, 0, 0), shin=(2 * a, 0, 0), foot=(-a - tilt * .6, 0, 0))
        c.k(t + .0, e, top=(0, 0, 0))
        for i in range(11):
            c.k(min(10, t), e, **{f'r{i}': (-op + 3 * math.sin(i * 2.1) * (0 < t < 10), 0, 0)})
        c.s(t, e, arm=(0, 0, (op - 10) * .9), fore=(0, 0, 14 - op * .7))
    c.wave('eye', (6, 10, 0), 1, .2).k(0, jaw=(0, 0, 0)).k(3, jaw=(-6, 0, 0)).k(8, jaw=(10, 0, 0)).k(10, jaw=(0, 0, 0))
    return [c]


# ================================================================ 提灯
def chouchin():
    m = Model('jutsu/hyakki_chouchin', density=2, seed=13, max_size=768)
    body = m.bone('body', None, (0, 34, 0))

    @layer
    def hari(c, tone=.62):
        """火の透ける紙。胴の真ん中ほど明るく、竹ひごの影が横に並ぶ"""
        y = c.P[..., 1]
        c.base(HI, tone)
        c.tone += .30 * np.exp(-((y - 15) / 8.5) ** 2) - .20 + (noise(c.P * .4, 1, 5) - .5) * .12
        c.fill(SHU, (y > 27.2) | (y < 3.4), .56)
        k = (y / 1.9) % 1
        c.tone[k < .22] -= .24
        c.tone[(k >= .22) & (k < .40)] += .08
        c.edge, c.ao = 0, .3

    UP = [(31, 6.6, 6.6, 6.6, 0), (29.6, 8.2, 8.2, 8.2, 0), (26.5, 10.0, 10.0, 10.0, 0), (22, 11.2, 11.2, 11.2, 0), (17.6, 11.6, 11.6, 11.6, 0), (15.2, 11.5, 11.5, 11.5, 0)]
    DN = [(15.0, 11.5, 11.5, 11.5, 0), (12, 11.3, 11.3, 11.3, 0), (8, 10.2, 10.2, 10.2, 0), (4.4, 8.2, 8.2, 8.2, 0), (2.6, 6.6, 6.6, 6.6, 0)]
    kao = hari() + fude_sen(SUMI, [(1.6, 25.4, -10), (5.0, 26.6, -9.4), (9.0, 28.8, -6)], .9, .2) + maru(SHU, (7.6, 17.6, -8.4), 1.9, .60) \
        + P.L(lambda c: c.fill(SUMI, (np.abs(c.P[..., 0]) < 1.6) & (c.P[..., 1] > 26.6) & (c.P[..., 2] < 0) & (np.abs((c.P[..., 1] - 27) * .8) < 1.4), .25))
    rings(body, UP, kao, 20, density=3, name='hari')
    kuro = nuri(SUMI, .42, .3)
    body.lathe([(3.4, 34), (7.0, 33.6), (7.4, 32.8), (7.2, 30.8), (6.4, 30.4)], kuro, segs=16, name='waku')
    body.torus((0, 32.2, 0), 7.4, .45, nuri(KIN, .6), segs=16, ring=4, axis='y', name='kin')
    body.tube([(-5, 33, 0), (-4.4, 39, 0), (0, 41.6, 0), (4.4, 39, 0), (5, 33, 0)], .55, nuri(KIN, .5), segs=5, n=10, name='tsuru')
    jaw = m.bone('jaw', 'body', (0, 14.6, 8.6))
    rings(jaw, DN, hari() + fude_sen(SHU, [(-4, 7.6, -10), (0, 6.6, -10.6), (4, 7.6, -10)], .5, .5, side=False), 20, density=3, name='hari')
    jaw.lathe([(6.4, 3.4), (7.2, 3.0), (7.4, 1.4), (6.6, .4), (1.0, .2)], kuro, segs=16, name='waku')
    # 口: 破れた紙の歯。上は大きく、下は互い違い。奥は白く燃える
    body.lathe([(11.2, 15.6), (6, 17.8), (.2, 18.6)], nuri(HI, .80) + add(lambda c: -.35 * smoothstep(5, 11, np.hypot(c.P[..., 0], c.P[..., 2]))), segs=16, two_sided=True, density=1.5, name='oku')
    jaw.lathe([(.2, 9.6), (6, 10.6), (11.2, 14.4)], nuri(HI, .86) + add(lambda c: -.45 * smoothstep(4, 11, np.hypot(c.P[..., 0], c.P[..., 2]))), segs=16, two_sided=True, density=1.5, name='oku')
    ha = nuri(KAMI, .72, .2)
    for i, a in enumerate(range(-64, 65, 16)):
        q = math.radians(a)
        p, t = V(-math.sin(q) * 11.4, 15.4, -math.cos(q) * 11.4), V(math.cos(q), 0, -math.sin(q))
        h = 4.4 if abs(a) in (32, 48) else 2.8
        body.surface([[p - t * 1.7, p, p + t * 1.7], [p - t * .12 + V(0, -h, 0), p + V(0, -h, 0) + norm(p) * .35, p + t * .12 + V(0, -h, 0)]], ha, two_sided=True, density=3, name='ha')
        if i % 2:
            jaw.surface([[p - t * .12 + V(0, h * .8 - .4, 0), p + V(0, h * .8 - .4, 0) + norm(p) * .3, p + t * .12 + V(0, h * .8 - .4, 0)], [p - t * 1.5 + V(0, -.6, 0), p + V(0, -.6, 0), p + t * 1.5 + V(0, -.6, 0)]], ha, two_sided=True, density=3, name='ha')
    # 目: 左右で大きさが違う
    for s, r, y in ((-1, 3.5, 21.6), (1, 2.7, 22.4)):
        n = norm(V(s * .42, .05, -1))
        c0 = V(s * 4.7, y, -10.2)
        dome(body, c0 - n * .3, n, r + .7, r + .5, nuri(SUMI, .34), bulge=.8, seg=6, density=3, name='kuma')
        e = m.bone('eye_r' if s < 0 else 'eye_l', 'body', c0 - n * 2)
        dome(e, c0, n, r, r * .94, me(SHU, .36, (0, .1), vein=.4), bulge=1.7, seg=7, density=7, name='me')
    pts = [V(0, 14.0, -7.5), V(0, 13.0, -13), V(0, 8.0, -16.5), V(0, 2, -17), V(0, -4, -15.6), V(0, -9.5, -13.2)]
    tg = nuri(NIKU, .60, .2) + P.L(lambda c: c.fill(NIKU, np.abs(c.U - .5) < .06, .34))
    ch = m.chain('tongue', 'jaw', pts, dyn='tail')
    for i, b in enumerate(ch):
        a, q = pts[i], pts[i + 1]
        w = lambda k: 3.6 * (1 - .10 * k) * (1 if k < 5 else .5)
        d = norm(q - a)
        up = np.cross(V(1, 0, 0), d)
        q = q + d * .3
        b.surface([[a + V(x * w(i), 0, 0) + up * (.9 if x == 0 else 0) for x in (-1, 0, 1)], [q + V(x * w(i + 1), 0, 0) + up * (.9 if x == 0 else 0) for x in (-1, 0, 1)]], tg, two_sided=True, density=3, name='shita')
    # 裾の房
    fs = m.bone('fusa', 'jaw', (0, .4, 0), dyn='tassel')
    fs.taper((-1.6, -9, -1.6), (1.6, .4, 1.6), P.hair(SHU, .5), top=(.5, .5), name='fusa')
    m.locator('hi', 'body', (0, 14, 0))
    return m


def chouchin_clips():
    c = Ugoki('hyakki_chouchin/ayumu', 20, 'loop', (0, 3))
    n = 16
    for i in range(n + 1):
        w = 2 * math.pi * i / n
        c.k(20 * i / n, body=(8 * math.sin(2 * w + .6), 10 * math.sin(w + 1), 20 * math.sin(w)), jaw=(17 + 11 * math.sin(2 * w), 0, 0), body_pos=(0, 1.8 * math.cos(2 * w), 0))
    c.wave('eye_r', (0, 14, 0), 1).wave('eye_l', (0, 14, 0), 1)
    # 笑う: 閉じた口が、耳まで裂けて開く
    d = Ugoki('hyakki_chouchin/warau', 44, 'hold', (2, 6))
    d.k(0, body=(10, 26, 16), jaw=(2, 0, 0), eye_r=(0, 0, 0), eye_l=(0, 0, 0), eye_r_scl=(1, 1, 1), eye_l_scl=(1, 1, 1))
    d.k(7, 'inout_sine', body=(12, 6, -8), jaw=(-1, 0, 0)).k(11, 'out_cubic', body=(-16, 0, 5), jaw=(30, 0, 0), eye_r_scl=(1.25, 1.25, 1.3), eye_l_scl=(1.25, 1.25, 1.3))
    for i in range(12):
        t = 12.5 + i * 2.2
        d.k(t, body=(-12 + 3 * (i % 2), 3 * math.sin(i), 5 - i), jaw=(29 - 12 * (i % 2), 0, 0))
    d.k(44, body=(0, 0, 0), jaw=(18, 0, 0), eye_r_scl=(1, 1, 1), eye_l_scl=(1, 1, 1))
    return [c, d]


# ================================================================ 骸骨武者
def musha():
    m = Model('jutsu/hyakki_musha', density=2, seed=14, max_size=1024)
    body = m.bone('body', None, (0, 15, 0))
    chest = m.bone('chest', 'body', (0, 17, 0))
    hone = nuri(HONE, .56, .12)
    # 背骨と肋。胴の破れからのぞく
    body.tube([(0, 14, .4), (0, 20, .6)], 1.1, hone, segs=6, n=3, name='sebone')
    odoshi = lambda r=SHU: nuri(SUMI, .42, .1) + P.L(lambda c: (c.fill(r, ((c.P[..., 1] / 2.0) % 1 < .42), .52), c.fill(KIN, ((c.P[..., 1] / 2.0) % 1 > .90), .55)))

    @layer
    def ana(c):
        k = np.hypot(c.P[..., 0] - 2.6, (c.P[..., 1] - 22.4) * .9) + (noise(c.P * .9, 1, 4) - .5) * 1.6
        h = (k < 2.7) & (c.P[..., 2] < 0)
        c.fill(SUMI, (k < 3.3) & (c.P[..., 2] < 0), .2)
        c.a[h] = 0
    DOU = [(29.4, 4.0, 2.8, 2.8, .3), (28, 5.8, 3.7, 3.6, .35), (24, 6.2, 4.3, 4.1, .35), (20, 5.5, 4.0, 3.8, .35), (17.2, 5.0, 3.6, 3.5, .35)]
    rings(chest, DOU, odoshi() + ana(), 16, density=3, name='dou')
    rings(chest, [(29, 3.8, 2.6, 2.6, .3), (24, 5.2, 3.3, 3.2, .3), (18, 4.4, 3.0, 3.0, .3)], nuri(SUMI, .22) + dan(HONE, 1.9, .55, .5, .2), 12, name='abara')
    chest.box((-5.0, 27.0, -4.3), (5.0, 29.2, -3.4), nuri(KIN, .54, .3) + gara('shippo', SUMI, .4), density=3, name='munaita')
    obi = nuri(ROKU, .5) + dan(ROKU, .9, .4, .72)
    rings(body, [(18.4, 5.2, 3.8, 3.7, .3), (17.6, 5.6, 4.2, 4.0, .3), (16, 5.6, 4.2, 4.0, .3), (15.2, 5.2, 3.9, 3.8, .3)], obi, 14, name='obi')
    # 草摺（裾の板）
    for i, a in enumerate((-150, -100, -52, 0, 52, 100, 150)):
        q = math.radians(a)
        ox, oz = math.sin(q), -math.cos(q)
        b = m.bone(f'kusa_{i}', 'body', (ox * 5.2, 16, oz * 3.9), dyn='cloth')
        t = V(math.cos(q), 0, math.sin(q))
        p, n = V(ox * 5.4, 16, oz * 4.0), V(ox, 0, oz)
        b.surface([[p - t * 2.1, p + n * .4, p + t * 2.1], [p - t * 2.5 + V(0, -3.4, 0) + n * .8, p + V(0, -3.4, 0) + n * 1.3, p + t * 2.5 + V(0, -3.4, 0) + n * .8], [p - t * 2.8 + V(0, -6.8, 0) + n * 1.2, p + V(0, -6.8, 0) + n * 1.8, p + t * 2.8 + V(0, -6.8, 0) + n * 1.2]], odoshi() + P.hem(SUMI, width=.5), density=3, name='kusazuri')
    # 頭と兜
    neck = m.bone('neck', 'chest', (0, 29, 0))
    neck.tube([(0, 28.4, .4), (0, 32.4, 0)], 1.2, hone, segs=6, n=3, name='kubi')
    head = m.bone('head', 'neck', (0, 32, 0))
    skull = nuri(HONE, .62, .16) + fude_sen(SUMI, [(1.0, 39.6, -4), (2.4, 40.6, -4), (4.0, 40.0, -3)], .3, .3) + maru(SUMI, (1.9, 37.0, -4.4), 1.72, .10, soft=.35) + maru(SUMI, (.45, 34.7, -4.7), .72, .14) \
        + fude_sen(SUMI, [(3.4, 41.8, -3), (2.6, 40.8, -4), (3.0, 39.6, -4)], .16, .3, side=False)
    rings(head, [(43, 2.0, 2.0, 2.4, 0), (41.6, 3.9, 3.9, 4.2, .05), (38.6, 4.5, 4.5, 4.6, .10), (36.0, 4.2, 4.5, 4.0, .12), (34.2, 3.4, 4.6, 2.8, .16), (33.0, 2.9, 4.4, 2.0, .16)], skull, 16, density=4, caps=(True, True), name='zugai')
    ha = nuri(HONE, .76) + P.L(lambda c: c.fill(SUMI, np.abs((c.X / .95) % 1 - .5) > .42, .3))
    head.taper((-2.5, 31.9, -4.7), (2.5, 33.2, -3.2), ha, density=5, name='ha')
    jaw = m.bone('jaw', 'head', (0, 33.6, .8))
    rings(jaw, [(31.9, 2.6, 4.4, 1.6, .2), (30.6, 2.9, 4.5, 1.6, .25), (29.2, 2.0, 4.0, .6, .2)], hone, 12, density=3, caps=(True, True), name='ago')
    jaw.taper((-2.4, 31.4, -4.6), (2.4, 32.5, -3.2), ha, density=5, name='ha')
    for s in ('r', 'l'):
        x = -1.9 if s == 'r' else 1.9
        dome(head, (x, 37.0, -3.6), (0, 0, -1), .75, .75, P.L(lambda c: c.put(0xFF5A2A, np.ones((c.h, c.w), bool))) + P.L(lambda c: c.put(0xFFF0B0, np.hypot(c.U - .5, c.V - .5) < .26)), bulge=.6, seg=3, density=6, name='hitomi')
    kab = nuri(SUMI, .46, .4) + P.L(lambda c: c.fill(KIN, np.abs((np.arctan2(c.P[..., 0], c.P[..., 2]) * 8 / math.pi) % 1 - .5) > .455, .56))
    head.lathe([(.5, 47.2), (2.6, 46.8), (4.6, 45.2), (5.5, 42.6), (5.6, 40.6)], kab, segs=16, density=3, name='hachi')
    head.lathe([(.4, 48.0), (1.1, 47.6), (1.2, 46.8)], nuri(KIN, .6), segs=8, name='kin')
    head.surface([[(x, 41.2 - .05 * x * x * .3, -5.4 - .2 * (5 - abs(x))) for x in np.linspace(5, -5, 7)], [(x * 1.12, 39.6 - .06 * x * x * .3, -7.6 - .25 * (5 - abs(x))) for x in np.linspace(5, -5, 7)]], nuri(SHU, .5) + P.hem(KIN, width=.4), two_sided=True, density=3, name='mabisashi')
    for i, (r0, r1, y0, y1) in enumerate(((5.6, 7.0, 40.8, 38.6), (6.5, 8.0, 39.0, 36.6), (7.4, 9.0, 37.0, 34.4))):
        head.lathe([(r0, y0), (r1, y1)], odoshi() + P.hem(KIN, width=.35), segs=12, arc=(62, 298), two_sided=True, smooth=False, density=3, name='shikoro')
    for s in (-1, 1):
        head.surface([[(s * 5.4, 41, -3.0), (s * 6.0, 38.4, -3.4)], [(s * 9.4, 42.4, -5.0), (s * 9.2, 39.4, -4.6)]], nuri(KIN, .54) + P.hem(SHU, width=.5), two_sided=True, density=3, name='fukigaeshi')
        # 前立: 大きく反る二本の角
        head.blade((s * 1.2, 42.4, -6.4), (s * 8.6, 53.4, -6.2), 2.2, .5, nuri(KIN, .62, .3), curve=-1.8 * 1, edge=(s, 0, 0), n=6, density=3)
    dome(head, (0, 42.6, -6.6), (0, .1, -1), 1.7, 1.7, nuri(SHU, .56) + P.hem(KIN, width=.3), bulge=.5, seg=4, density=4, name='shinme')
    # 大袖・腕
    arm = m.bone('arm_r', 'chest', (-6.6, 27.4, 0))
    fore = m.bone('fore_r', 'arm_r', (-9.0, 20.6, 0))
    hand = m.bone('hand_r', 'fore_r', (-9.6, 13.6, 0))
    arm.tube([(-6.6, 27.4, 0), (-9.0, 20.6, 0)], [1.1, .8, 1.0], hone, segs=6, n=4, name='hone')
    so = m.bone('sode_r', 'arm_r', (-7, 28.6, 0))
    so.surface([[(-6.4 - .8 * k - 1.0 * math.cos(z / 4 * 1.2), 29.4 - 2.4 * k, z) for z in np.linspace(-4.2, 4.2, 5)] for k in range(5)], odoshi() + P.hem(KIN, width=.45), two_sided=True, density=3, name='oosode')
    fore.tube([(-9, 20.6, 0), (-9.6, 13.6, 0)], [1.0, .9, .8], hone, segs=6, n=4, name='hone')
    rings(fore, [(18.8, 1.5, 1.5, 1.5, .1, 0, -9.2), (14.8, 1.6, 1.6, 1.6, .1, 0, -9.5)], nuri(AI, .5) + P.L(lambda c: c.fill(KIN, np.abs(c.U - .5) < .10, .5)), 8, caps=(True, True), name='kote')
    hand.box((-11.0, 11.2, -1.4), (-8.4, 14.0, 1.4), hone + P.tone(.05), name='te')
    # 脚: ぼろの袴・臑当・草鞋
    leg = m.bone('leg_r', 'body', (-2.8, 15, 0))
    shin = m.bone('shin_r', 'leg_r', (-3.0, 8.4, -.2))
    foot = m.bone('foot_r', 'shin_r', (-3.0, 1.8, .2))
    rings(leg, [(15.4, 2.5, 2.8, 2.8, .2, 0, -2.8), (12, 3.2, 3.3, 3.3, .2, 0, -3.1), (7.2, 3.8, 3.7, 3.7, .2, 0, -3.3)], nuri(AI, .46, .3) + gara('kasuri', AI, .78) + yabure(2.4, 3), 10, arc=(0, 360), name='hakama')
    leg.tube([(-2.8, 15, 0), (-3, 8.4, -.2)], 1.1, hone, segs=6, n=3, name='hone')
    shin.tube([(-3, 8.6, -.2), (-3, 1.6, .2)], [1.2, .8, .9], hone, segs=6, n=4, name='hone')
    rings(shin, [(8.6, 1.7, 2.0, 1.6, .1, 0, -3), (2.6, 1.5, 1.6, 1.5, .1, 0, -3)], nuri(SUMI, .44, .2) + P.L(lambda c: c.fill(SHU, ((c.P[..., 1] / 2.2) % 1 < .25), .5)), 8, name='suneate')
    foot.box((-4.6, 0, -4.2), (-1.4, 1.8, 1.8), hone, name='ashi')
    foot.box((-4.8, 0, -4.6), (-1.2, .5, 2.2), P.straw(tone=.5), name='waraji')
    both(m)
    # 薙刀（右手だけ）
    st = m.bone('naginata', 'hand_r', (-9.7, 12.6, 0))
    st.tube([(-9.7, -6, 0), (-9.7, 42, 0)], .55, nuri(SHU, .44) + dan(SUMI, 8, .2, .3), segs=6, n=4, name='e')
    st.blade((-9.7, 42, 0), (-9.7, 58, -3.2), 3.2, .6, nuri(NIBI, .82, .3) + P.L(lambda c: c.fill(KAMI, c.U > .62, .85)), curve=-2.0, edge=(0, 0, -1), n=7, density=3)
    st.torus((-9.7, 42, 0), 1.3, .4, nuri(KIN, .6), segs=8, ring=4, axis='y', name='tsuba')
    # 旗指物: 百鬼 / 夜行
    for i, (s, tx) in enumerate(((-1, '百鬼'), (1, '夜行'))):
        po = m.bone(f'sao_{i}', 'chest', (s * 2.4, 24, 4.4), rot=(0, 0, 0))
        top = V(s * 7.5, 72, 7.5)
        po.tube([(s * 2.4, 18, 4.4), top], .45, nuri(SUMI, .5), segs=5, n=2, name='sao')
        w, h, n = 9.0, 32.0, 5
        po.tube([top + V(0, -.6, 0), top + V(s * (w + .6), -.6, 0)], .32, nuri(SUMI, .5), segs=5, n=1, name='sao')
        par = f'sao_{i}'
        for k in range(n):
            y0 = top[1] - 1 - h * k / n
            b = m.bone(f'hata_{i}_{k}', par, (top[0] + s * w / 2, y0, top[2]), dyn=dict(stiff=.16, damp=.80, grav=.30, drag=.75, limit=[50, 14, 24]))
            par = b.name
            y1 = y0 - h / n - .15
            mat = nuri(KAMI if i == 0 else SHU, .60 if i == 0 else .46) + sho(tx, SUMI if i == 0 else KAMI, .2 if i == 0 else .7, (k / n, (k + 1) / n), .96)
            if k == 0:
                mat = mat + P.L(lambda c: c.fill(SUMI, c.V < .14, .35))
            if k == n - 1:
                mat = mat + yabure(3.4, i + 2, .5)
            L_, R_ = top[0] + (s * w if s < 0 else 0), top[0] + (s * w if s > 0 else 0)
            b.surface([[(R_, y0, top[2]), (L_, y0, top[2])], [(R_, y1, top[2]), (L_, y1, top[2])]], mat, two_sided=True, smooth=False, density=5, name='hata')
    return m


def musha_clips():
    c = Ugoki('hyakki_musha/ayumu', 20, 'loop', (0, 3))
    biped(c, amp(15, 3.0), 26, 1.0, 3, 5, 6)
    c.wave('chest', (2, 5, 2), 1, .1).wave('head', (3, 6, 3), 1, .2, mid=(4, 0, 0))
    for t, j in ((0, 0), (1.2, 16), (3, 2), (10, 0), (11.2, 16), (13, 2), (20, 0)):
        c.k(t, jaw=(j, 0, 0))
    n = 10
    for i in range(n + 1):
        w = 2 * math.pi * i / n
        c.k(2.0 * i, arm_r=(-26 + 6 * math.cos(2 * w), 4, 12), fore_r=(-46, 0, 0), hand_r=(0, 0, 0), naginata=(68 - 6 * math.cos(2 * w), 0, -8), arm_l=(18 * math.cos(w) - 6, 0, -10), fore_l=(-34 - 8 * math.cos(w), 0, 0))
    # 薙ぐ
    d = Ugoki('hyakki_musha/nagu', 24, 'once', (2, 4))
    for t, a, e in ((0, (-26, 4, 12, -46, 68, 0, 6), 'smooth'), (6, (-96, 0, 60, -30, 40, 40, -4), 'out_cubic'), (9, (-70, 0, -20, -8, 86, -46, 14), 'in_cubic'), (12, (-60, 0, -30, -8, 92, -54, 16), 'out_cubic'), (24, (-26, 4, 12, -46, 68, 0, 6), 'smooth')):
        d.k(t, e, arm_r=a[:3], fore_r=(a[3], 0, 0), naginata=(a[4], 0, -8), chest=(a[6], a[5], 0), arm_l=(10, 0, -24), fore_l=(-40, 0, 0), leg_r=(-14, 0, 0), leg_l=(14, 0, 0), shin_l=(6, 0, 0), jaw=(20 if 6 <= t <= 12 else 0, 0, 0))
    return [c, d]


# ================================================================ 牛鬼
def ushioni():
    m = Model('jutsu/hyakki_ushioni', density=2, seed=15, max_size=1024)
    body = m.bone('body', None, (0, 20, 0))

    @layer
    def ke(c, r=SUMI, tone=.42, d=.14):
        """剛毛の胴: 毛の筋と、青海波の刷り"""
        c.base(r, tone)
        n = noise(np.stack([c.P[..., 0] * 1.3, c.P[..., 1] * .4, c.P[..., 2] * .3], -1), 1, 5)
        c.tone += (n - .5) * 2 * d + .20 * c.WN[..., 1]
        c.edge, c.ao = .3, .8
    shima = P.L(lambda c: c.fill(KIN, (np.abs(((c.P[..., 2] - 12) / 7.5 + .16 * np.abs(c.P[..., 0]) / 4 + (noise(c.P * .3, 1, 9) - .5) * .5) % 1 - .5) < .13) & (c.WN[..., 1] > -.25), .5))
    # 腹（後ろの大きな塊）と胸
    hara = m.bone('hara', 'body', (0, 21, 6))
    egg(hara, (0, 25, 19), 12.5, 11, 15, ke() + shima, 16, 10, name='hara')
    egg(body, (0, 21, -2), 8.6, 8, 10, ke(tone=.40), 14, 8, name='mune')
    for i in range(9):
        a = -70 + 17.5 * i
        q = math.radians(a)
        for k, z in enumerate((14, 22, 29)):
            r = (12.0, 12.2, 9.4)[k]
            p = V(math.sin(q) * r, 25 + math.cos(q) * r * .88, z)
            tuft(hara, p, p + V(math.sin(q) * 3.4, math.cos(q) * 3.4, 4.2), 2.2, ke(SHU if k == 1 and i % 2 else SUMI, .5), normal=(0, .3, 1), curl=.8, n=2, density=2, name='ke')
    # たてがみ
    tate = P.hair(SHU, .48, tip=.3, tipc=KIN)
    for i in range(11):
        q = math.radians(-100 + 20 * i)
        p = V(math.sin(q) * 6.6, 24 + math.cos(q) * 6.4, -8)
        tuft(body, p, p + V(math.sin(q) * 7.5, math.cos(q) * 7.5 + 1, 6), 5.0, tate, normal=(0, 0, 1), sway=.8 * (-1) ** i, curl=2.0, n=4, density=2, name='tate')
    neck = m.bone('neck', 'body', (0, 22, -9))
    egg(neck, (0, 22.5, -10.5), 6.0, 6.2, 6.0, ke(tone=.4), 12, 6, name='kubi')
    head = m.bone('head', 'neck', (0, 23.5, -14))
    kao = ke(SHU, .46, .08) + P.L(lambda c: c.tone.__iadd__(.12 * (c.P[..., 1] > 24))) \
        + fude_sen(SUMI, [(1.0, 27.6, -24), (3.6, 29.6, -21), (6.4, 30.8, -17)], 1.0, .2) + fude_sen(KAMI, [(2.0, 23.2, -26), (4.6, 22.0, -22), (6.4, 23.4, -17)], .5, .7) \
        + fude_sen(SUMI, [(1.4, 21.4, -29), (3.4, 20.0, -26), (5.0, 20.6, -21)], .45, .2) + maru(SUMI, (1.9, 21.6, -29.6), 1.0, .15)
    # 頭: 幅広の額から角張った鼻面
    S = [(-11.5, 24.8, 5.8, 5.4, 4.6, .2), (-15, 25.4, 7.0, 5.6, 5.0, .2), (-19, 25.2, 6.6, 5.0, 4.6, .25), (-23, 23.6, 5.0, 3.8, 3.6, .25), (-27.5, 22.4, 4.6, 3.2, 3.0, .35), (-30.4, 22.0, 4.2, 2.6, 2.6, .35), (-31.4, 22.0, 2.4, 1.4, 1.4, .2)]
    from nk.fxkit import loft
    loft(head, S, kao, segs=16, density=3, name='tsura')
    jaw = m.bone('jaw', 'head', (0, 21.4, -15))
    loft(jaw, [(-14, 19.6, 4.4, 1.6, 2.4, .2), (-20, 18.8, 4.6, 1.2, 2.4, .25), (-26, 18.6, 4.0, 1.0, 2.0, .3), (-29.6, 18.8, 2.6, .8, 1.2, .2)], ke(SHU, .36, .06) + P.L(lambda c: c.fill(NIKU, c.WN[..., 1] > .8, .3)), segs=12, density=3, name='ago')
    ha = nuri(KAMI, .72, -.3)
    for s in (-1, 1):
        for z, x, h in ((-29.4, 2.4, 3.4), (-26.8, 3.6, 2.0), (-24.4, 4.0, 2.0), (-22, 4.4, 2.0)):
            head.horn([(s * x, 19.9, z), (s * (x + .2), 18.6, z - .1), (s * x, 19.9 - h, z - .2)], .95, ha, segs=5, n=3, density=3, name='ha')
        jaw.horn([(s * 3.4, 19.4, -28), (s * 4.8, 22.4, -29), (s * 4.4, 26.0, -28.6)], 1.25, ha, segs=6, n=4, density=3, name='kiba')
        for z in (-25.4, -23, -20.6):
            jaw.horn([(s * 3.4, 19.4, z), (s * 3.4, 20.6, z), (s * 3.3, 21.6, z)], .8, ha, segs=5, n=2, density=3, name='ha')
        # 角: 横へ張り出して前へ巻く
        hm = nuri(SUMI, .5) + P.L(lambda c: (c.fill(KIN, c.V < .16, .52), c.fill(KAMI, c.V > .80, .7), c.tone.__iadd__(-.12 * (((c.V * 11) % 1) > .7))))
        head.horn([(s * 5.4, 29.4, -14), (s * 13, 32.4, -12), (s * 18.5, 37.5, -17), (s * 15.5, 43, -25)], 2.5, hm, segs=8, n=9, density=3, name='tsuno')
        en = norm(V(s * .62, .12, -.78))
        c0 = V(s * 5.0, 26.6, -19.6)
        dome(head, c0 - en * .2, en, 2.5, 1.9, nuri(SUMI, .2), bulge=.6, seg=5, density=3, name='kuma')
        dome(head, c0 + en * .15, en, 2.0, 1.45, me(KIN, .22, (0, 0), vein=.3, slit=True), bulge=1.0, seg=5, density=7, name='me')
        head.petal((s * 6.6, 27.6, -13.4), (s * 12.0, 25.6, -11.6), 4.0, ke(SUMI, .5) + maru(NIKU, (9, 26.4, -12), 1.6, .5), normal=(0, .2, -1), cup=.8, density=3, name='mimi')
    head.torus((0, 19.8, -31.2), 2.3, .5, nuri(KIN, .64, .3), segs=12, ring=5, axis='z', density=3, name='hanawa')
    # 注連の札が鼻先でなく額に一枚
    head.surface([[(1.7, 31.0, -20.2), (-1.7, 31.0, -20.2)], [(1.8, 27.2, -25.2), (-1.8, 27.2, -25.2)]], nuri(KAMI, .66) + sho('牛鬼', SHU, .45, size=.9), two_sided=True, density=5, name='fuda')
    # 脚: 付け根 → 高い膝 → 鉤爪。六本
    LEGS = ((0, -7, -46, 26, 33, 15.0), (1, -1, -4, 25, 35, 15.5), (2, 5, 38, 25, 34, 15.0))
    for i, z, yaw, hi, out, _ in LEGS:
        q = math.radians(yaw)
        d = V(-math.cos(q), 0, math.sin(q))
        a = V(0, 20, z) + d * 6.5
        k = V(0, 0, z) + d * 19 + V(0, 34, 0)
        f = V(0, 0, z) + d * out
        A = m.bone(f'a{i}_r', 'body', a)
        B = m.bone(f'b{i}_r', f'a{i}_r', k)
        km = ke(SUMI, .44, .1) + P.L(lambda c: c.fill(KIN, (np.abs((c.V * 3.2) % 1 - .5) < .11), .5))
        A.tube([a, a.copy() * .5 + k * .5 + V(0, 3.5, 0), k], [2.6, 3.0, 2.0], km, segs=8, n=5, density=2, name='momo')
        dome(A, k + V(0, .6, 0) + d * .3, norm(d + V(0, .9, 0)), 2.4, 2.4, nuri(SHU, .5), bulge=1.2, seg=3, density=2, name='hiza')
        B.tube([k, k * .45 + f * .55 + d * 2.6 + V(0, 3, 0), f + V(0, 3.0, 0)], [2.1, 1.7, 1.2], km, segs=8, n=5, density=2, name='sune')
        for w in (-1, 1):
            t = V(d[2], 0, -d[0]) * w
            B.horn([f + V(0, 3.4, 0), f + d * 1.8 + t * 1.2 + V(0, 2.6, 0), f + d * 2.6 + t * 1.6], 1.1, nuri(KAMI, .6), segs=5, n=3, density=2, name='tsume')
    both(m)
    return m


def ushioni_clips():
    c = Ugoki('hyakki_ushioni/ayumu', 20, 'loop', (0, 3))
    n = 20
    # 三本ずつ交互に。上げて振り出し、拍の頭で一斉に突き立てる
    for i in range(3):
        for s in 'rl':
            g = 1 if s == 'r' else -1
            ph = .0 if (i % 2 == 0) == (s == 'r') else .5
            for q in range(n + 1):
                u = (q / n + ph) % 1
                if u < .5:                    # 地に着いている間は後ろへ
                    sw, up = 13 * (1 - 4 * u), 0
                else:
                    w = (u - .5) / .5
                    sw, up = -13 + 26 * (w * w * (3 - 2 * w)), math.sin(w * math.pi) ** .8
                c.k(20 * q / n, 'linear', **{f'a{i}_{s}': (0, -g * sw, -g * 24 * up), f'b{i}_{s}': (0, 0, g * 20 * up)})
    for q in range(n + 1):
        w = 2 * math.pi * q / n
        c.k(20 * q / n, body_pos=(0, -1.8 * (.5 + .5 * math.cos(2 * w - .6)), 0), body=(2 * math.sin(2 * w), 3 * math.sin(w), 3 * math.cos(w)), hara=(4 * math.sin(2 * w + 1), -7 * math.sin(w), 0), neck=(5 * math.sin(2 * w + .4), 9 * math.sin(w + .5), 0), head=(4 * math.sin(2 * w), 6 * math.sin(w + .9), 6 * math.cos(w)), jaw=(16 + 14 * math.sin(2 * w - .5), 0, 0))
    return [c]


# ================================================================ 琵琶の化け（自分の顔をかき鳴らす楽師）
def biwa():
    m = Model('jutsu/hyakki_biwa', density=2, seed=16, max_size=768)
    body = m.bone('body', None, (0, 14, 0))
    koromo = nuri(ROKU, .46, .24) + P.L(lambda c: c.fill(ROKU, P.tile_mask(c, 'ichimatsu', k=2) & (c.P[..., 1] < 12), .74))
    rings(body, [(26, 3.4, 2.8, 2.8, .1), (24.4, 6.0, 4.0, 4.0, .15), (19, 6.4, 4.8, 4.6, .15), (14, 6.2, 4.8, 4.6, .15), (9, 7.6, 5.9, 5.7, .12), (4.6, 8.8, 6.9, 6.7, .10)], koromo + P.L(lambda c: c.fill(KIN, (c.P[..., 1] < 6.2) & (c.P[..., 1] > 5.4), .6)), 14, name='koromo')
    # 袈裟
    body.tube([(4.6, 25.4, 1.6), (1, 20, -5.2), (-5.4, 13.4, -4.2), (-6.4, 12.6, 1.5), (0, 17, 5.4), (4.6, 25.4, 1.6)], 1.5, nuri(KIN, .5) + gara('kikko', SHU, .5), segs=5, n=16, squash=.55, density=3, name='kesa')
    rings(body, [(15.4, 6.6, 5.1, 4.9, .15), (13.8, 6.9, 5.4, 5.2, .15), (12.6, 6.8, 5.3, 5.1, .15)], nuri(SUMI, .46), 14, name='obi')
    # 頭 = 琵琶。腹板が顔になる
    head = m.bone('head', 'body', (0, 26.5, 0))
    out = [(-2.6, 23.5), (-6.2, 25.2), (-8.4, 28.6), (-8.8, 32.6), (-7.6, 37.2), (-5.4, 41.8), (-3.4, 46.0), (-2.2, 50.0), (2.2, 50.0), (3.4, 46.0), (5.4, 41.8), (7.6, 37.2), (8.8, 32.6), (8.4, 28.6), (6.2, 25.2), (2.6, 23.5)]

    @layer
    def hara(c):
        """桐の腹板: 木目、半月の穴が目、撥面の革に月、覆手が口ひげ"""
        x, y = c.P[..., 0], c.P[..., 1]
        c.base(KIN, .62)
        n = noise(np.stack([x * 1.3, y * .10, x * 0], -1), 1, 5)
        c.tone += (n - .5) * .34 - .12 * smoothstep(5, 9, np.abs(x))
        band_ = (y > 35.6) & (y < 40.4)
        c.fill(SUMI, band_, .40)
        c.fill(KIN, band_ & ((y > 39.8) | (y < 36.2)), .7)
        c.fill(SHU, np.hypot(x, y - 38) < 1.55, .56)
        for s in (-1, 1):
            u, v = (x * s - 4.5), (y - 31.6)
            moon = (np.hypot(u, v) < 2.35) & (np.hypot(u - .1, v + 1.25) > 2.2)     # にんまり閉じた三日月の目
            c.fill(SUMI, (np.hypot(u, v) < 2.9) & (np.hypot(u - .1, v + 1.5) > 2.0), .30)
            c.put(0x0A0810, moon)
            c.fill(SHU, np.hypot(x * s - 5.9, y - 28.4) < 1.25, .62)
        c.edge, c.ao = .6, .8
    for z, th, mt, nm in ((-2.9, 1.0, hara(), 'hara'),):
        head.extrude(out, th, mt, origin=(0, 0, z), side_mat=nuri(SUMI, .4), density=4, name=nm)
    rings(head, [(49.6, 2.0, .3, 1.0, .2, -2.4), (44, 4.2, .3, 2.6, .1, -2.4), (38, 7.0, .3, 4.2, .05, -2.4), (32.6, 8.6, .3, 5.2, .05, -2.4), (28, 8.0, .3, 4.6, .05, -2.4), (24, 3.6, .3, 2.0, .05, -2.4)], nuri(KI, .38, .3) + P.L(lambda c: c.tone.__iadd__(.10 * (np.abs((c.U * 9) % 1 - .5) < .1))), 14, caps=(True, True), name='kou')
    # 覆手（口ひげ）と開く口
    head.taper((-4.6, 27.6, -4.7), (4.6, 29.2, -3.3), nuri(SUMI, .42, .3), top=(.8, .8), density=3, name='fukuju')
    for s in (-1, 1):
        head.tube([(s * 4.2, 28.4, -4.2), (s * 6.6, 27.0, -4.6), (s * 8.4, 28.8, -4.4)], [.8, .55, .08], nuri(SUMI, .36), segs=5, n=5, density=3, name='hige')
    jaw = m.bone('jaw', 'head', (0, 26.6, -2.4))
    head.box((-2.8, 24.4, -3.75), (2.8, 27.4, -3.3), nuri(NIKU, .2), density=3, name='kuchi')
    jaw.taper((-3.0, 23.6, -4.6), (3.0, 25.2, -3.0), nuri(KIN, .5), bottom=(.7, .9), density=3, name='ago')
    # 鹿頸と、後ろへ折れた海老尾、糸巻
    neck = m.bone('ebi', 'head', (0, 50, -2))
    neck.box((-1.7, 49.4, -3.4), (1.7, 60, -.6), nuri(SUMI, .44, .2) + dan(KIN, 2.6, .12, .6), density=3, name='kubi')
    neck.taper((-2.0, 59.4, -3.6), (2.0, 62, 7.5), nuri(SUMI, .5, .2), density=3, name='ebio')
    for i, z in enumerate((-1.6, .8, 3.2, 5.6)):
        s = -1 if i % 2 else 1
        neck.taper((0 if s > 0 else -7.0, 60.0, z - .6), (7.0 if s > 0 else 0, 61.2, z + .6), nuri(SHU, .52), density=3, name='itomaki')
    for i, x in enumerate((-1.2, -.4, .4, 1.2)):
        head.tube([(x * 1.7, 29.2, -4.5), (x, 50, -3.75)], .14, nuri(KAMI, .7), segs=3, n=1, density=2, name='ito')
        neck.tube([(x, 50, -3.75), (x, 59.6, -3.8)], .14, nuri(KAMI, .7), segs=3, n=1, density=2, name='ito')
    # 腕: 右は大きな撥で弦をかき、左は首を押さえる
    arm = m.bone('arm_r', 'body', (-6.0, 23.6, 0))
    fore = m.bone('fore_r', 'arm_r', (-10.4, 17.6, 0))
    hand = m.bone('hand_r', 'fore_r', (-12.0, 11.0, 0))
    arm.taper((-12.0, 16.8, -2.6), (-5.0, 24.8, 2.6), koromo, top=(.8, .8), shift=(1.4, 0), name='ude')
    fore.taper((-15.0, 9.6, -3.2), (-9.0, 18.2, 3.2), koromo + P.hem(KIN, width=.7), top=(.75, .75), name='sode')
    hand.box((-13.6, 7.4, -1.6), (-10.4, 11, 1.6), nuri(HADA, .6, .2), name='te')
    leg = m.bone('leg_r', 'body', (-3.0, 13, 0))
    shin = m.bone('shin_r', 'leg_r', (-3.0, 7.6, -.2))
    foot = m.bone('foot_r', 'shin_r', (-3.0, 3.6, 0))
    leg.taper((-4.8, 7, -1.9), (-1.2, 13, 1.9), nuri(SUMI, .4), name='momo')
    shin.taper((-4.4, 3.2, -1.6), (-1.6, 7.8, 1.6), nuri(SUMI, .42), name='sune')
    foot.box((-4.7, 3.5, -4.0), (-1.3, 5.2, 2.0), nuri(KAMI, .62, .2), name='tabi')
    geta(foot, -3.0, -.6)
    both(m)
    b = m.bone('bachi', 'hand_r', (-12, 8.4, -1))
    b.extrude([(-.9, -4), (-.8, 2), (-5.2, 8.6), (5.2, 8.6), (.8, 2), (.9, -4)], .9, nuri(KAMI, .66, .2) + P.hem(SHU, width=.5, sides='t'), origin=(-12, 9.2, -2.2), density=3, name='bachi')
    return m


def biwa_clips():
    c = Ugoki('hyakki_biwa/ayumu', 20, 'loop', (0, 3))
    biped(c, amp(13, 2.8), 26, 1.0, 5, 2, 5)
    c.wave('head', (4, 5, 9), 1, .05, mid=(-4, 0, 0)).wave('ebi', (3, 0, 4), 1, .2)
    # 拍ごとに撥を振り下ろす
    for t0 in (0, 10):
        for t, a, f in ((0, -78, -58), (1.4, -62, -40), (5.5, -112, -84), (8.6, -118, -88)):
            c.k(t0 + t, 'in_cubic' if t == 0 else 'out_cubic', arm_r=(a, -30, 16), fore_r=(f, 40, 0), hand_r=(-20, 0, 40))
        c.k(t0, jaw=(0, 0, 0)).k(t0 + 2.4, jaw=(26, 0, 0)).k(t0 + 7, jaw=(4, 0, 0))
    c.k(20, 'in_cubic', arm_r=(-78, -30, 16), fore_r=(-58, 40, 0), hand_r=(-20, 0, 40)).k(20, jaw=(0, 0, 0))
    c.wave('arm_l', (4, 0, 4), 2, 0, mid=(-150, 14, -10)).wave('fore_l', (6, 0, 0), 2, .1, mid=(-42, 0, 0))
    return [c]


# ================================================================ 太鼓の化け（自分の腹を打つ囃子方）
def taiko():
    m = Model('jutsu/hyakki_taiko', density=2, seed=17, max_size=768)
    body = m.bone('body', None, (0, 13, 0))

    @layer
    def dou(c):
        """朱漆の胴。鋲は金、顔は墨で大きく描く"""
        x, y, z = c.P[..., 0], c.P[..., 1] - 23, c.P[..., 2]
        c.base(SHU, .50)
        c.tone += .22 * c.WN[..., 1] + (noise(np.stack([x * .12, y * .9, z * .9], -1), 1, 4) - .5) * .12
        a = np.arctan2(z, y)
        c.fill(KIN, (np.abs(np.abs(x) - 9.6) < .75) & (np.abs((a * 11 / math.pi) % 1 - .5) < .26), .66)
        c.fill(SUMI, np.abs(np.abs(x) - 8.2) < .35, .3)
        f = z < 0
        # 隈取りの大口と眉
        for s in (-1, 1):
            u = x * s
            c.fill(SUMI, f & (np.abs(y - (7.6 - .25 * (u - 4.2) ** 2 * .35)) < 1.05) & (u > 1.0) & (u < 7.4), .22)
            c.fill(KAMI, f & (np.abs(y - (-1.8 + .12 * u * u * .6)) < .55) & (u > 5.4) & (u < 7.8), .7)
        c.edge, c.ao = .2, .8
    N = 18
    body.lathe([(11.4, 10.6), (13.4, 6.5), (14.2, 0), (13.4, -6.5), (11.4, -10.6)], dou(), center=(0, 23, 0), segs=N, axis='x', density=3, name='dou')

    @layer
    def kawa(c):
        y, z = c.P[..., 1] - 23, c.P[..., 2]
        d, a = np.hypot(y, z), np.arctan2(y, z)
        c.base(KAMI, .66)
        c.tone -= .16 * smoothstep(6, 11, d)
        # 鬼火: 五つに裂けて燃え上がる一つの炎
        def honoo(g, k=1.0):
            on = np.hypot(z / 1.12, y + 3.0) < 4.3 * k + g
            for c0, w, h, lean in ((-4.4, 1.7, 7.2, -.8), (-2.0, 2.0, 10.6, .7), (.7, 2.3, 13.6, -.9), (3.0, 1.9, 9.6, .8), (4.9, 1.4, 5.8, 1.0)):
                q = (y + 4.4) / (h * k + g)
                on |= (q > 0) & (q < 1) & (np.abs(z - c0 * k - lean * np.sin(q * 3.6)) < (w * k + g) * (1 - q) ** .7)
            return on
        c.fill(SUMI, honoo(.75) & (d < 9.8), .24)
        c.fill(SHU, honoo(0), .56)
        c.fill(KIN, honoo(0, .56), .74)
        c.fill(SUMI, d > 10.4, .36)
        c.edge = c.ao = 0
    for s in (-1, 1):
        k = m.bone('kawa_r' if s < 0 else 'kawa_l', 'body', (s * 10.6, 23, 0))
        dome(k, (s * 10.5, 23, 0), (s, 0, 0), 11.5, 11.5, kawa(), bulge=.8, seg=8, density=3, name='kawa')
        body.torus((s * 10.7, 23, 0), 11.6, .75, nuri(SUMI, .46), segs=N, ring=5, axis='x', name='waku')
    # 目鼻口
    for s in (-1, 1):
        n = norm(V(s * .22, .30, -1))
        c0 = V(s * 4.4, 26.4, -13.6)
        dome(body, c0 - n * .5, n, 3.5, 3.3, nuri(SUMI, .3), bulge=.8, seg=6, density=3, name='kuma')
        e = m.bone('eye_r' if s < 0 else 'eye_l', 'body', c0 - n * 2)
        dome(e, c0 - n * .2, n, 2.9, 2.75, me(AI, .34, (s * -.12, -.05), vein=.0), bulge=1.6, seg=6, density=7, name='me')
    dome(body, (0, 22.4, -14.0), (0, 0, -1), 2.3, 1.9, nuri(SHU, .62), bulge=1.8, seg=4, density=3, name='hana')
    body.surface([[(x, 20.4 - .035 * x * x * -1, -13.2 - .9 * (1 - (x / 9) ** 2)) for x in np.linspace(7.6, -7.6, 9)], [(x * .8, 14.6 + .05 * x * x, -10.4 - 1.2 * (1 - (x / 9) ** 2)) for x in np.linspace(7.6, -7.6, 9)]], nuri(NIKU, .16) + P.L(lambda c: c.fill(KAMI, (c.V < .30) & (np.abs((c.U * 9) % 1 - .5) < .45), .74)) + P.hem(SUMI, width=.7, sides='tblr'), two_sided=True, density=4, name='kuchi')
    jaw = m.bone('jaw', 'body', (0, 16.6, -6))
    jaw.tube([(-6.6, 18.2, -11.6), (-3.4, 14.6, -13.0), (0, 13.6, -13.4), (3.4, 14.6, -13.0), (6.6, 18.2, -11.6)], [.6, 1.3, 1.5, 1.3, .6], nuri(SHU, .42), segs=6, n=10, density=3, name='shita')
    jaw.surface([[(x, 16.9 + .03 * x * x, -13.0) for x in np.linspace(4.6, -4.6, 7)], [(x, 14.7 + .05 * x * x, -13.2) for x in np.linspace(4.6, -4.6, 7)]], nuri(KAMI, .7) + P.L(lambda c: c.fill(SUMI, np.abs((c.U * 6) % 1 - .5) > .43, .3)), two_sided=True, density=4, name='ha')
    # 捩り鉢巻と、背に斜めの注連
    rp = P.rope(KAMI, pitch=1.8, tone=.62, along='y')
    body.torus((0, 23, 0), 14.9, 1.0, rp, segs=14, ring=6, axis='x', arc=(-10, 190), density=2, name='nawa')
    for s in (-1, 1):
        body.horn([(0, 38, -1), (s * 3.2, 41.4, -2), (s * 5.4, 41.2, -2.6)], 1.3, rp, segs=6, n=4, name='musubi')
    # 腕と撥
    arm = m.bone('arm_r', 'body', (-7.6, 35, 1))
    fore = m.bone('fore_r', 'arm_r', (-17.5, 36.5, -1))
    kn = nuri(HADA, .52, .2) + P.L(lambda c: c.fill(AI, np.abs((c.V * 4) % 1 - .5) < .14, .5))
    arm.tube([(-7.6, 34.4, 1), (-12, 37.4, 0), (-17.5, 36.5, -1)], [2.3, 2.6, 1.9], kn, segs=8, n=5, name='ude')
    fore.tube([(-17.5, 36.5, -1), (-21, 32, -1), (-23.4, 26.6, -1)], [1.9, 2.2, 1.6], kn, segs=8, n=5, name='ude')
    fore.box((-25.4, 23.4, -2.8), (-21.6, 27.2, .8), nuri(HADA, .6, .2), name='te')
    ba = m.bone('bachi_r', 'fore_r', (-23.4, 25.2, -1))
    ba.tube([(-27.5, 25.4, -1), (-13.4, 24.6, -1)], [.9, .8, .95], nuri(KI, .6), segs=7, n=3, name='bachi')
    dome(ba, (-13.0, 24.6, -1), (1, 0, 0), 1.4, 1.4, nuri(SHU, .56), bulge=1.2, seg=3, name='bachi')
    # 太く短い脚
    leg = m.bone('leg_r', 'body', (-4.6, 12, 0))
    shin = m.bone('shin_r', 'leg_r', (-5.0, 7, -.2))
    foot = m.bone('foot_r', 'shin_r', (-5.0, 2.4, 0))
    rings(leg, [(13, 3.4, 3.6, 3.6, .1, 0, -4.6), (10, 4.2, 4.2, 4.2, .1, 0, -4.8), (6.4, 3.6, 3.6, 3.6, .1, 0, -5.0)], nuri(AI, .44, .2) + gara('seigaiha', KAMI, .7), 10, caps=(True, True), density=3, name='momo')
    rings(shin, [(7.4, 2.7, 2.7, 2.7, .1, 0, -5), (2.2, 2.3, 2.3, 2.3, .1, 0, -5)], P.bandage(tone=.56), 8, name='sune')
    foot.box((-7.6, 0, -5.6), (-2.4, 2.8, 2.8), nuri(HADA, .56, .2), name='ashi')
    both(m, only=['arm_r', 'fore_r', 'bachi_r', 'leg_r', 'shin_r', 'foot_r'])
    return m


def taiko_clips():
    c = Ugoki('hyakki_taiko/ayumu', 20, 'loop', (0, 3))
    biped(c, amp(11, 2.6), 24, 1.6, 8, 4, 3)
    # 右の皮は 0、左の皮は 10。振りかぶって叩き込む
    for s, t0 in (('r', 0), ('l', 10)):
        g = 1 if s == 'r' else -1
        for t, a, f, b in ((0, 0, 0, 0), (1.0, -8, -12, -10), (5.5, -46, -58, -40), (8.4, -52, -70, -48), (10, -30, -40, -30), (13, -44, -56, -40), (18.2, -54, -72, -50)):
            tt = (t + t0) % 20
            e = 'in_cubic' if t == 0 else 'smooth'
            for q in ((tt, tt + 20) if tt == 0 else (tt,)):
                c.k(q, e, **{f'arm_{s}': (0, 0, g * a), f'fore_{s}': (0, 0, g * f), f'bachi_{s}': (0, 0, g * b)})
        for t, k in ((0, .72), (1.6, 1.25), (3.2, .9), (5, 1), (19, 1)):
            tt = (t + t0) % 20
            for q in ((0, 20) if tt == 0 else (tt,)):
                c.k(q, **{f'kawa_{s}_scl': (k, 1, 1)})
    for t0 in (0, 10):
        c.k(t0, jaw=(0, 0, 0)).k(t0 + 2, 'out_cubic', jaw=(22, 0, 0)).k(t0 + 7, jaw=(3, 0, 0))
    c.k(20, jaw=(0, 0, 0))
    return [c]


# ================================================================ 輪入道
def wa():
    m = Model('jutsu/hyakki_wa', density=2, seed=18, max_size=768)
    root = m.bone('body', None, (0, 22, 0))
    w = m.bone('wheel', 'body', (0, 22, 0))
    R_ = 19.0
    ur = nuri(SUMI, .44, .1)
    # 御所車の輪: 漆の縁、金の合わせ目
    for i in range(8):
        a0, a1 = 45 * i + 1.6, 45 * i + 43.4
        g = []
        for a in np.linspace(a0, a1, 5):
            q = math.radians(a)
            d = V(0, math.cos(q), math.sin(q))
            g.append([V(0, 22, 0) + d * r + V(x, 0, 0) for r, x in ((R_ - 3.6, 2.2), (R_, 2.6), (R_, -2.6), (R_ - 3.6, -2.2), (R_ - 3.6, 2.2))])
        w.surface(np.array(g)[:, ::-1], ur + P.L(lambda c: c.fill(KIN, (c.V < .12) | (c.V > .88), .58)), two_sided=True, smooth=False, density=2, name='wa')
        for k in range(2):
            q = math.radians(45 * i + 11.25 + 22.5 * k)
            d = V(0, math.cos(q), math.sin(q))
            w.tube([V(0, 22, 0) + d * 8, V(0, 22, 0) + d * (R_ - 3)], [1.0, .75, 1.1], nuri(SHU, .46) + P.L(lambda c: c.fill(KIN, c.V > .82, .6)), segs=6, n=3, name='ya')
    # 顔は回らない。左右どちらから見ても睨む
    f = m.bone('kao', 'body', (0, 22, 0))
    for s in (-1, 1):
        n = V(s, 0, 0)

        @layer
        def tsura(c, s=s):
            z, y = c.P[..., 2] * 1.0, c.P[..., 1] - 22
            c.base(HADA, .56)
            c.tone += .10 * smoothstep(-8, 8, y)
            c.fill(SHU, (y > 5.6) & (np.abs(np.abs(z) - 4) < 4 - (y - 5.6) * .8), .5)
            for g in (-1, 1):
                u = z * g
                c.fill(SUMI, (np.abs(y - (4.4 + .5 * u - .02 * u * u)) < .85) & (u > .8) & (u < 6.6), .2)
                c.fill(SHU, (np.abs(y - (-.6 - .25 * (u - 3))) < .45) & (u > 2.4) & (u < 7), .5)
            c.fill(SUMI, (y < -5.6 + .06 * z * z) & (y > -9) & (np.abs(z) < 7), .3)
            c.fill(KAMI, (y < -3.2 + .03 * z * z) & (y > -5.8 + .06 * z * z) & (np.abs(z) < 4.6), .72)
            c.fill(SUMI, (y < -3.2 + .03 * z * z) & (y > -5.8 + .06 * z * z) & (np.abs(z) < 4.6) & (np.abs((z / 1.6) % 1 - .5) > .42), .3)
            c.edge, c.ao = 0, .5
        dome(f, V(s * 1.8, 22, 0), n, 9.0, 9.0, tsura(), bulge=4.0, seg=9, density=3, name='tsura')
        for g in (-1, 1):
            nn = norm(V(s, .05, g * .28))
            dome(f, V(s * 5.3, 23.8, g * 3.3), nn, 1.95, 1.55, me(KIN, .30, (0, 0), vein=.5), bulge=.9, seg=5, density=7, name='me')
        dome(f, V(s * 5.7, 20.6, 0), n, 1.6, 1.5, nuri(HADA, .64), bulge=1.6, seg=4, density=3, name='hana')
        for g in range(9):
            z = -6.4 + 1.6 * g
            tuft(f, (s * 3.6, 15.4 + .06 * z * z, z), (s * 3.8, 9.4 + .10 * z * z, z * 1.25), 2.4, P.hair(SUMI, .42), normal=n, sway=.5 * (-1) ** g, curl=.8, n=3, density=3, name='hige')
    # 錦絵の炎: 朱から黄土へ、先が巻く
    h = m.bone('honoo', 'body', (0, 22, 0))

    @layer
    def hi(c):
        t = 1 - c.V
        x = np.abs(c.U * 2 - 1)
        c.base(SHU, .52)
        c.fill(KIN, x < .62 - .5 * (1 - c.V) * 0, .56)
        c.fill(HI, x < .34, .78)
        c.fill(SHU, t > .97, .5)
        c.edge = c.ao = 0
    for i in range(18):
        q = 2 * math.pi * i / 18
        d = V(0, math.cos(q), math.sin(q))
        t = V(0, -math.sin(q), math.cos(q))
        ln = (9.5, 6.5, 12.5)[i % 3]
        b = m.bone(f'hi_{i}', 'honoo', V(0, 22, 0) + d * (R_ - 1))
        tuft(b, V(0, 22, 0) + d * (R_ - 1.5), V(0, 22, 0) + d * (R_ + ln) + t * (ln * .55), 7.0, hi(), normal=(1, 0, 0), side=t, sway=1.8, curl=0, n=6, density=2, name='honoo')
    return m


def wa_clips():
    c = Ugoki('hyakki_wa/ayumu', 40, 'loop', (0, 0))
    # 半径 19px*2.4/16 の輪が 40tick で進む分だけ転がる
    deg = 4 * STEP / (19 * 2.4 / 16) * 180 / math.pi
    turn = round(deg / 45) * 45
    for i in range(9):
        c.k(5 * i, 'linear', wheel=(turn * i / 8, 0, 0))
        w = 2 * math.pi * i / 8
        c.k(5 * i, kao=(7 * math.sin(2 * w), 0, 0), body=(0, 0, 5 * math.sin(w)), body_pos=(0, .8 * abs(math.sin(2 * w)), 0))
    for i in range(18):
        c.wave(f'hi_{i}', (13, 0, 0), 4, i * .27, n=4)
    return [c]


# ================================================================ 小さな付喪神: 化け草履・徳利
def zouri():
    m = Model('jutsu/hyakki_zouri', density=2, seed=19, max_size=256)
    b = m.bone('body', None, (0, 5, 0))
    out = [(-3.4, 6), (-4.6, 9), (-4.4, 14), (-5.0, 19), (-4.2, 23), (-1.8, 25), (1.8, 25), (4.2, 23), (5.0, 19), (4.4, 14), (4.6, 9), (3.4, 6)]
    b.extrude(out, 1.8, P.straw('wara', .54, bind=1.6), origin=(0, 0, 0), side_mat=P.straw('wara', .4), density=3, name='zouri')
    for s in (-1, 1):
        b.tube([(0, 21.5, -1.0), (s * 2.4, 18, -2.8), (s * 4.0, 11.5, -1.0)], .8, nuri(SHU, .52), segs=5, n=6, density=3, name='hanao')
        a = m.bone('arm_r' if s < 0 else 'arm_l', 'body', (s * 4.4, 15, 0))
        a.tube([(s * 4.4, 15, 0), (s * 8, 13, -.6), (s * 9.6, 16, -1)], [.7, .6, .6], nuri(HADA, .5), segs=5, n=4, name='ude')
        l = m.bone('leg_r' if s < 0 else 'leg_l', 'body', (s * 2.2, 7, 0))
        l.tube([(s * 2.2, 7, 0), (s * 2.6, 3.6, -.8), (s * 2.6, 1, 0)], [.9, .8, .7], nuri(HADA, .5), segs=5, n=4, name='sune')
        l.box((s * 2.6 - 1.3, 0, -2.8), (s * 2.6 + 1.3, 1.4, 1.0), nuri(HADA, .56), name='ashi')
    e = m.bone('eye', 'body', (0, 16.4, 0))
    dome(e, (0, 16.4, -1.4), (0, 0, -1), 3.0, 2.8, me(SHU, .36, (0, .05), vein=.4), bulge=1.8, seg=6, density=6, name='me')
    dome(b, (0, 10.8, -1.0), (0, 0, -1), 2.6, 1.3, nuri(NIKU, .2) + P.L(lambda c: c.fill(KAMI, (c.V < .4) & (np.abs((c.U * 5) % 1 - .5) < .4), .7)), bulge=.4, seg=4, density=4, name='kuchi')
    return m


def tokkuri():
    m = Model('jutsu/hyakki_tokkuri', density=2, seed=20, max_size=256)
    b = m.bone('body', None, (0, 4, 0))

    @layer
    def yaki(c):
        """染付の徳利: 青い波と、のれん文字"""
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.base(KAMI, .64)
        c.tone += .14 * c.WN[..., 1] - .10 * smoothstep(4, 8, np.abs(x))
        c.fill(AI, (y < 6.4 + .8 * np.sin(np.arctan2(x, z) * 6)), .54)
        c.fill(AI, np.abs(y - 21.4) < .5, .54)
        c.fill(AI, np.abs(y - 23) < .3, .54)
        c.edge, c.ao = .3, .8
    b.lathe([(1.6, 28.6), (2.6, 28.4), (1.7, 26.6), (1.8, 23.6), (4.4, 20.6), (6.8, 16), (7.4, 11), (6.6, 6), (5.0, 3.6), (.3, 3.4)], yaki(), segs=14, density=3, name='tokkuri')
    b.lathe([(1.2, 30.4), (1.7, 29.8), (1.4, 28.2)], nuri(SHU, .5), segs=8, name='sen')
    for s in (-1, 1):
        dome(b, (s * 2.7, 15.4, -6.6), norm(V(s * .35, .1, -1)), 2.0, 2.0, me(ROKU, .36, (0, 0)), bulge=1.1, seg=5, density=6, name='me')
        l = m.bone('leg_r' if s < 0 else 'leg_l', 'body', (s * 2.6, 4.4, 0))
        l.taper((s * 2.6 - 1.2, 1.2, -1), (s * 2.6 + 1.2, 4.6, 1), nuri(HADA, .5), name='sune')
        l.box((s * 2.6 - 1.6, 0, -3.0), (s * 2.6 + 1.6, 1.4, 1.2), nuri(HADA, .56), name='ashi')
        a = m.bone('arm_r' if s < 0 else 'arm_l', 'body', (s * 6.6, 14, 0))
        a.tube([(s * 6.6, 14, 0), (s * 10, 15.4, -1), (s * 11.4, 19, -1.4)], [.8, .7, .7], nuri(HADA, .5), segs=5, n=4, name='ude')
    dome(b, (0, 10.8, -7.0), (0, -.05, -1), 3.0, 1.5, nuri(NIKU, .3) + P.hem(SUMI, width=.3, sides='tblr'), bulge=.7, seg=4, density=4, name='kuchi')
    return m


def ko_clips(name, leg=6):
    c = Ugoki(f'hyakki_{name}/ayumu', 10, 'loop', (0, 2))
    n = 10
    for i in range(n + 1):
        w = 2 * math.pi * i / n
        c.k(10 * i / n, leg_r=(-34 * math.cos(w), 0, 0), leg_l=(34 * math.cos(w), 0, 0), body=(8, 8 * math.cos(w), 9 * math.sin(w)), body_pos=(0, 1.6 * abs(math.sin(w)), 0), arm_r=(0, 0, 24 * math.sin(2 * w)), arm_l=(0, 0, -24 * math.sin(2 * w + 1)))
    return [c]


# ================================================================ 大入道
HADA_N = (0x182448, 0x5C7CA4, 0xD2E0D4)     # 月の下の青い肌
NY = 11.0                                    # 術で置く大きさ。1px = 0.69 ブロック


def nyuudou():
    m = Model('jutsu/oonyuudou', density=2, seed=21, max_size=1536)
    koshi = m.bone('body', None, (0, 2, 0))
    dou = m.bone('chest', 'body', (0, 16, 2))

    @layer
    def koromo(c, tone=.40):
        """墨染めの衣。青海波のような雲の段が、裾へ行くほど濃く沈む"""
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.base(SUMI, tone)
        n = fbm(np.stack([x * .04, y * .05, z * .04], -1), 2, 6)
        n2 = fbm(np.stack([x * .02 + 7, y * .03, z * .02], -1), 2, 9)
        ph = (n * 3.4 + n2 * 2.6 + y * .03) % 1                     # 墨流しの紋。太い流れの間を細い線が走る
        c.fill(AI, ph < .30, .38)
        c.fill(NIBI, (ph > .30) & (ph < .37), .74)
        c.fill(NIBI, (ph > .62) & (ph < .665), .50)
        c.tone += .10 * c.WN[..., 1] - .20 * smoothstep(20, 0, y)
        c.edge, c.ao = .3, .9
    rings(koshi, [(22, 17, 12, 12, .15, 2), (14, 20, 14, 14, .12, 2), (5, 25, 18, 18, .08, 2), (-4, 30, 22, 22, .05, 2), (-14, 33, 25, 25, .02, 2)], koromo(.34) + yabure(9, 2, .22), 22, arc=(0, 360), density=2, name='suso')
    rings(dou, [(46.5, 9, 7, 9, .10, 2), (45, 15, 10, 12, .15, 2), (41, 19.5, 13, 13.5, .2, 2), (33, 20, 14.5, 14, .2, 2), (24, 18.5, 13.5, 13, .18, 2), (17, 17.8, 12.6, 12.6, .15, 2)], koromo(), 22, density=2, name='dou')
    # はだけた胸と、衿
    dome(dou, (0, 37.5, -9.6), norm(V(0, .16, -1)), 8.4, 8.4, nuri(HADA_N, .48, .16) + fude_sen(SUMI, [(.8, 41, -13), (4.2, 38.4, -13), (7, 40, -11)], .36, .3) + fude_sen(SUMI, [(0, 37, -13), (0, 32, -13)], .30, .3, side=False), bulge=3.4, seg=7, density=2, name='mune')
    for s in (-1, 1):
        dou.tube([(s * 9.5, 46.4, 2), (s * 8.8, 43.5, -8.4), (s * 4.4, 35, -13.6), (s * -1.6, 27, -13.4)], [1.7, 1.9, 1.7, 1.4], nuri(KAMI, .56, .1), segs=6, n=10, squash=.6, density=2, name='eri')
    # 緋の輪袈裟。金の雲。胸から二本、風になびく
    kesa = nuri(SHU, .50, .10) + P.L(lambda c: c.fill(KIN, (np.abs(c.U - .5) > .40), .56)) + gara('shippo', KIN, .52)
    for s in (-1, 1):
        dou.surface([[(s * 14.4, 45.6, 1), (s * 8.6, 46.8, 1)], [(s * 14.4, 44.2, -8.6), (s * 8.0, 44.4, -10.4)], [(s * 12.2, 38, -13.6), (s * 6.2, 36.6, -14.8)], [(s * 9.8, 31, -14.8), (s * 4.0, 30.4, -15.6)]], kesa, two_sided=True, density=3, name='kesa')
        ch = m.chain('kesa_r' if s < 0 else 'kesa_l', 'chest', [(s * 6.8, 31 - 5.2 * i, -15.2 - .5 * i) for i in range(5)], dyn=dict(stiff=.14, damp=.82, grav=.35, drag=.6, limit=[60, 16, 24]))
        for i, b in enumerate(ch):
            y0, y1 = 31 - 5.2 * i, 31 - 5.2 * (i + 1) - .2
            w0, w1 = 3.0 + .25 * i, 3.0 + .25 * (i + 1)
            b.surface([[(s * 6.8 + w0, y0, -15.2 - .5 * i), (s * 6.8 - w0, y0, -15.2 - .5 * i)], [(s * 6.8 + w1, y1, -15.7 - .5 * i), (s * 6.8 - w1, y1, -15.7 - .5 * i)]], kesa + (P.L(lambda c: c.fill(KIN, c.V > .80, .6)) if i == len(ch) - 1 else P.tone(0)), two_sided=True, density=3, name='kesa')
    # 数珠の代わりに、灯の入った提灯を連ねて首に掛ける
    tyo = nuri(HI, .74) + P.L(lambda c: (c.tone.__iadd__(-.24 * (((c.V * 6) % 1) < .22)), c.fill(SHU, (c.V < .16) | (c.V > .84), .5)))
    n = 11
    for i in range(n):
        a = math.radians(-78 + 156 * i / (n - 1))
        p = V(math.sin(a) * 15.2, 45.6 - 12.4 * math.cos(a) ** 1.4 * 1.05, -4.0 - 13.2 * math.cos(a) ** .7)
        b = m.bone(f'tama_{i}', 'chest', p + V(0, 1.8, 0), dyn='tassel')
        r = 1.75 + .5 * math.cos(a) + (.9 if i == n // 2 else 0)
        b.lathe([(r * .5, r * 1.3), (r * .95, r * .75), (r * 1.06, 0), (r * .95, -r * .75), (r * .5, -r * 1.3)], tyo, center=p, segs=9, caps=(True, True), density=3, name='tama')
    m.locator('juzu', 'chest', (0, 33, -18))
    # ---- 頭
    neck = m.bone('neck', 'chest', (0, 45, 1))
    rings(neck, [(52, 7.6, 7.4, 7.4, .1, .4), (47, 8.2, 8.0, 8.4, .1, 1), (43, 9.6, 9.0, 9.4, .1, 1)], nuri(HADA_N, .36, .1) + dan(HADA_N, 2.6, .14, .16), 14, density=2, name='kubi')
    head = m.bone('head', 'neck', (0, 50, 1))
    zf = [(76, 3.4), (74.6, 6.6), (71, 9.6), (66.5, 11.2), (62, 11.8), (58.6, 11.0), (55.0, 11.4), (51.6, 11.2), (48.6, 9.4), (46.6, 6.0)]

    @layer
    def tsura(c):
        """顔の地: 額の皺、目の隈、頬の筋。線はみな筆"""
        x, y, z = np.abs(c.P[..., 0]), c.P[..., 1], c.P[..., 2]
        c.base(HADA_N, .50)
        n = noise(np.stack([c.P[..., 0] * .2, y * .8, z * .2], -1), 1, 4)
        c.tone += (n - .5) * .10 + .012 * (y - 60)
        f = z < -1
        for i, (h, w) in enumerate(((64.6, 5.6), (66.6, 6.4), (68.6, 6.0), (70.4, 4.6))):
            d = np.abs(y - (h + .8 * np.cos(x * .62) - .035 * x * x))
            c.fill(SUMI, f & (d < .30 * (1 - (x / w) ** 2)) & (x < w), .36)
        # 目の周りの朱の隈
        k = np.hypot((x - 5.3) / 4.5, (y - 58.9) / 3.0)
        c.fill(SHU, f & (k < 1.06), .40)
        c.fill(SUMI, f & (k < .86), .22)
        # 頬から顎への二筋
        for dx, w in ((0, .42), (1.9, .30)):
            d = np.abs(x - (7.4 + dx + 1.5 * np.sin((y - 49) * .42)))
            c.fill(SHU if dx else SUMI, f & (d < w) & (y > 48.6) & (y < 55.6), .44 if dx else .3)
        # 剃り跡
        c.tone -= .14 * smoothstep(69, 73, y) * (z > -6)
        c.edge, c.ao = 0, .5
    rings(head, [(77.4, 2.2, 1.6, 2.2, 0, 2.6), (76.2, 5.6, 4.6, 5.8, 0, 2.4), (73.4, 9.0, 8.0, 9.6, 0, 2.0), (69, 11.4, 10.8, 12.0, .02, 1.6), (64.6, 12.4, 12.2, 12.8, .04, 1.2), (61.4, 12.4, 12.0, 12.6, .05, 1.0), (58.6, 11.9, 10.8, 12.0, .06, 1.0), (55.6, 11.7, 11.6, 11.2, .08, .8), (52.8, 11.0, 11.7, 9.8, .10, .6), (50.6, 9.9, 11.0, 8.6, .10, .4), (49.8, 9.0, 9.8, 7.8, .10, .4)], tsura(), 26, density=3.5, caps=(True, True), name='atama')
    # 眉間の盛り上がりと鼻
    head.tube([(-9.6, 61.6, -8.2), (-5, 62.6, -11.8), (0, 60.8, -12.6), (5, 62.6, -11.8), (9.6, 61.6, -8.2)], [.8, 1.7, 1.5, 1.7, .8], nuri(HADA_N, .46), segs=7, n=12, density=3, name='bikotsu')
    head.tube([(0, 61, -11.6), (0, 58, -13.4), (0, 55.2, -15.2), (0, 53.9, -13.6)], [1.2, 1.5, 2.3, 1.4], nuri(HADA_N, .56, .1), segs=8, n=7, density=3, name='hana')
    for s in (-1, 1):
        dome(head, (s * 2.5, 54.7, -12.8), norm(V(s * .5, 0, -1)), 1.7, 1.5, nuri(HADA_N, .50) + fude_sen(SUMI, [(1.6, 54.1, -14.4), (3.0, 54.1, -14)], .34, .2), bulge=1.4, seg=4, density=3, name='kobana')
    # 目
    for s in (-1, 1):
        r = 'r' if s < 0 else 'l'
        nn = norm(V(s * .34, -.05, -1))
        c0 = V(s * 5.2, 58.7, -10.4)
        e = m.bone(f'eye_{r}', 'head', c0 - nn * 1.6)
        dome(e, c0, nn, 3.5, 2.55, me(KIN, .28, (0, .02), vein=.7), bulge=1.7, seg=9, density=7, name='me')
        # まぶた: 上は眉骨から下り、閉じると朱の一線
        li = m.bone(f'lid_{r}', 'head', c0 - nn * 2.4)
        g = []
        for a in (72, 40, 8):
            q = math.radians(a)
            row = []
            for b_ in range(9):
                u = b_ / 4 - 1
                row.append(c0 + V(math.cos(math.atan2(nn[0], -nn[2])) * u * 3.9, 0, 0) + V(0, 2.9 * math.sin(q), 0) + nn * (.5 + 2.0 * math.cos(q) * math.sqrt(max(0, 1 - (u * .92) ** 2))))
            g.append(row if s < 0 else row)
        li.surface(np.array(g)[:, ::-1], nuri(HADA_N, .42) + P.L(lambda c: c.fill(SUMI, c.V > .80, .2)), two_sided=True, density=3, name='mabuta')
        lo = m.bone(f'fukuro_{r}', 'head', c0)
        lo.tube([c0 + V(-3.8, -1.2, .6), c0 + V(-1.6, -2.9, -.9), c0 + V(1.6, -2.9, -.9), c0 + V(3.8, -1.2, .6)], [.4, 1.0, 1.0, .4], nuri(HADA_N, .38), segs=6, n=8, density=3, name='fukuro')
        # 眉は胡粉の雲。渦を巻いてこめかみの外へ流れ出る
        br = m.bone(f'mayu_{r}', 'head', (s * 3.0, 62.2, -11.6))
        kumo = nuri(KAMI, .70, .24) + P.L(lambda c: c.fill(NIBI, np.abs((c.U * 3) % 1 - .5) > .42, .5))
        br.tube([(s * 1.4, 61.4, -13.0), (s * 4.6, 64.0, -13.0), (s * 9.4, 64.6, -10.2), (s * 13.4, 66.6, -6.4), (s * 16.8, 70.4, -4.6)], [1.2, 2.0, 2.1, 1.7, .5], kumo, segs=8, n=12, density=2.5, name='mayu')
        for (px, py, pz, rr) in ((5.0, 65.2, -13.2, 2.1), (10.4, 66.8, -9.8, 2.5)):
            q = [(s * (px + rr * (1 - t * .75) * math.cos(-.6 + t * 5.4)), py + rr * (1 - t * .75) * math.sin(-.6 + t * 5.4), pz - .5 - t * .6) for t in np.linspace(0, 1, 9)]
            br.tube(q, [1.05 * (1 - .6 * t) for t in np.linspace(0, 1, 9)], kumo, segs=6, n=12, density=2.5, name='uzu')
        # 福耳と金の環
        ea = m.bone(f'mimi_{r}', 'head', (s * 11.8, 60, 1))
        ea.petal((s * 11.4, 62.4, 1.4), (s * 14.0, 50.4, .6), 5.4, nuri(HADA_N, .48) + P.L(lambda c: c.fill(SHU, (np.abs(c.U - .5) < .16) & (c.V > .2) & (c.V < .55), .42)), normal=(s, 0, -.7), cup=1.4, density=3, name='mimi')
        w = m.bone(f'wa_{r}', f'mimi_{r}', (s * 14.0, 51, .6), dyn='tassel')
        w.torus((s * 14.0, 48.6, .6), 2.3, .55, nuri(KIN, .64), segs=12, ring=5, axis='x', density=3, name='kanawa')
        ck = m.bone(f'hoo_{r}', 'head', (s * 7.6, 54, -8.4))
        dome(ck, (s * 7.7, 53.6, -8.6), norm(V(s * .55, .12, -1)), 3.3, 2.7, nuri(HADA_N, .54), bulge=2.0, seg=6, density=3, name='hoo')
    # 口: 耳まで裂ける。お歯黒に金歯がひとつ。奥は緋
    head.lathe([(.3, 50.6), (6.0, 50.2), (9.6, 49.7)], nuri(NIKU, .16), center=(0, 0, -.6), segs=18, two_sided=True, density=1.5, name='ueago')
    jaw = m.bone('jaw', 'head', (0, 52.4, 3.6))
    rings(jaw, [(50.4, 9.6, 10.4, 7.4, .10, .2), (48.6, 9.4, 10.6, 7.0, .12, .2), (46.4, 7.6, 9.4, 5.6, .12, .4), (44.6, 4.6, 6.6, 3.0, .08, .4)], nuri(HADA_N, .44, .1) + fude_sen(SUMI, [(0, 47.6, -10), (2.4, 48.2, -10), (4.0, 47.0, -9)], .34, .3), 22, density=3, caps=(False, True), name='ago')
    jaw.lathe([(9.4, 50.3), (6.0, 49.4), (.3, 49.0)], nuri(NIKU, .30), center=(0, 0, -.4), segs=18, two_sided=True, density=1.5, name='shitaago')
    jaw.tube([(0, 49.6, 1), (0, 50.4, -4.4), (0, 50.0, -8.6)], [3.6, 3.8, 2.2], nuri(NIKU, .54, .2), segs=8, n=5, squash=.45, density=2, name='shita')
    for i in range(12):
        a = math.radians(-66 + 12 * i)
        for up in (1, 0):
            b = head if up else jaw
            r0 = 10.3 if up else 9.9
            p = V(math.sin(a) * r0 * .92, 0, -math.cos(a) * r0 - .3)
            t = V(math.cos(a), 0, math.sin(a))
            o = V(math.sin(a), 0, -math.cos(a))
            h = (2.6 if i in (2, 9) else 1.7) if up else 1.5
            y0 = 50.2 if up else 50.0
            y1 = y0 - h if up else y0 + h
            kn = up and i == 7
            mt = nuri(KIN, .66, .2) if kn else nuri(SUMI, .52, .5) + P.L(lambda c: c.fill(NIBI, (c.U > .2) & (c.U < .45) & (c.V > .2) & (c.V < .6), .8))
            ya, yb = max(y0, y1) + (.5 if up else 0), min(y0, y1) - (0 if up else .5)
            g = [[p - t * 1.02 + V(0, yy, 0), p + o * .42 + V(0, yy, 0), p + t * 1.02 + V(0, yy, 0)] for yy in (ya, yb)]
            b.surface(np.array(g)[:, ::-1], mt, two_sided=True, density=3, name='ha')
    # 唇の縁。端は頬へ吊り上がる
    head.tube([(math.sin(math.radians(a)) * 10.9, 50.7 + 2.6 * (abs(a) / 78) ** 3, -math.cos(math.radians(a)) * 11.2 - .1) for a in range(-78, 79, 26)], [.15, .42, .55, .62, .55, .42, .15], nuri(SHU, .36), segs=6, n=18, density=3, name='kuchibiru')
    jaw.tube([(math.sin(math.radians(a)) * 10.0, 49.8 + 1.6 * (abs(a) / 78) ** 3, -math.cos(math.radians(a)) * 10.5 - .1) for a in range(-78, 79, 26)], [.15, .45, .62, .70, .62, .45, .15], nuri(SHU, .32), segs=6, n=18, density=3, name='kuchibiru')
    m.locator('kao', 'head', (0, 58, -14))
    # ---- 腕: 袖は破れ、前腕は節くれだち、指は柱のよう
    hd = lambda t=.48: nuri(HADA_N, t, .12, .10)
    arm = m.bone('arm_r', 'chest', (-18, 42, 2))
    fore = m.bone('fore_r', 'arm_r', (-27, 25, 0))
    hand = m.bone('hand_r', 'fore_r', (-29, 4, -3))
    arm.tube([(-15, 43.5, 2), (-21, 38, 1.4), (-27, 25, 0)], [7.6, 7.2, 6.0], koromo(.42), segs=12, n=5, density=2, name='sode')
    so = m.bone('sode_r', 'arm_r', (-27, 25, 0), dyn=dict(stiff=.2, damp=.8, grav=.2, drag=.5, limit=[30, 10, 24]))
    rings(so, [(29, 5.6, 6.2, 6.2, .1, .4, -25.4), (22, 7.0, 7.6, 7.6, .1, 0, -27.6), (13, 8.6, 9.6, 9.6, .1, 0, -28.6)], koromo(.40) + yabure(5, 4, .3), 12, arc=(0, 360), density=2, name='sode')
    fore.tube([(-27, 25, 0), (-28.6, 16, -1), (-29, 4, -3)], [4.4, 5.0, 3.4], hd(.46) + fude_sen(SUMI, [(-26, 20, -5), (-29, 14, -6), (-28, 7, -6)], .4, .34, side=False), segs=10, n=6, density=2, name='ude')
    # 手: 掌は +Z（後ろ）を向く。腕を前へ上げれば掌は地を向く
    rings(hand, [(5.4, 3.2, 2.2, 2.2, .3, -3, -29), (2.0, 5.2, 2.4, 2.4, .4, -3, -29), (-3.6, 6.0, 2.6, 2.4, .45, -3, -29), (-6.4, 5.6, 2.2, 2.0, .45, -3, -29)], hd(.5) + P.L(lambda c: c.fill(SHU, (c.P[..., 2] > -1.8) & (np.hypot(c.P[..., 0] + 29, c.P[..., 1] + 1.4) < 2.9), .42)), 14, density=2.5, caps=(True, True), name='te')
    tsm = nuri(SUMI, .5, .3)
    for i, (x, ln, sp) in enumerate(((-33.7, 6.6, -9), (-30.7, 8.2, -3), (-27.6, 7.8, 3), (-24.7, 6.0, 9))):
        a = V(x, -5.8, -3)
        d = V(math.sin(math.radians(sp)), -1, 0)
        k = a + d * ln * .52
        f = a + d * ln
        y = m.bone(f'yubi{i}_r', 'hand_r', a)
        z = m.bone(f'saki{i}_r', f'yubi{i}_r', k)
        y.tube([a - d * .8, k + d * .3], [1.55, 1.40], hd(.5), segs=8, n=2, density=2.5, name='yubi')
        dome(y, k + V(0, 0, -1.0), (0, 0, -1), 1.3, 1.3, hd(.40), bulge=.7, seg=3, density=2.5, name='fushi')
        z.tube([k - d * .3, f], [1.42, 1.1], hd(.52), segs=8, n=2, density=2.5, name='yubi')
        z.petal(f - d * 1.4 + V(0, 0, -1.0), f + d * 1.9 + V(0, 0, -.5), 2.2, tsm, normal=(0, 0, -1), cup=.6, density=2.5, name='tsume')
    a, k, f = V(-23.8, 1.6, -2.4), V(-20.2, -1.6, -1.4), V(-18.8, -5.4, -1.0)
    y = m.bone('oya0_r', 'hand_r', a)
    z = m.bone('oya1_r', 'oya0_r', k)
    y.tube([a + V(-1.6, .6, .3), k], [2.0, 1.6], hd(.5), segs=8, n=3, density=2.5, name='yubi')
    z.tube([k, f], [1.65, 1.2], hd(.52), segs=8, n=2, density=2.5, name='yubi')
    z.petal(f + V(-.2, 1.2, -1.0), f + V(.6, -2.0, -.4), 2.2, tsm, normal=(.4, 0, -1), cup=.6, density=2.5, name='tsume')
    m.locator('tanagokoro', 'hand_r', (-29, -4, -.4))
    both(m, only=[n for n in m.order if n.endswith('_r') and n.split('_')[0] in ('arm', 'fore', 'hand', 'sode', 'yubi0', 'yubi1', 'yubi2', 'yubi3', 'saki0', 'saki1', 'saki2', 'saki3', 'oya0', 'oya1')])
    return m


def yubi(s, k, spread=0.0, oya=None):
    """指の形。k=0 開く、1 鉤爪"""
    g = 1 if s == 'r' else -1
    d = {}
    for i, sp in enumerate((-9, -3, 3, 9)):
        d[f'yubi{i}_{s}'] = (-8 + 40 * k, 0, g * sp * spread)
        d[f'saki{i}_{s}'] = (4 + 54 * k, 0, 0)
    o = k if oya is None else oya
    d[f'oya0_{s}'] = (10 * o, g * 20 * o, g * (-14 + 10 * o))
    d[f'oya1_{s}'] = (26 * o, 0, 0)
    return d


# 大入道の一幕。client の時刻: 0 頭がのぞく / 20 目が開く / 30 のぞき込む / 40 笑う / 46 手を振り上げる / 58 叩きつける / 80 身を起こす
OTOSHI = 58


KOTSU = [('body', None, (0, 2, 0)), ('chest', 'body', (0, 16, 2)), ('arm', 'chest', (-18, 42, 2)), ('fore', 'arm', (-27, 25, 0)), ('hand', 'fore', (-29, 4, -3))]


def todoku(s, koshi, mune, te, pos=(0, 0, 0), yubisaki=0.0, sori=0.0, hiji=20):
    """腰と胸の向きから、手首を te（模型の座標）へ届かせる腕の角度を解く。掌は地を向く。
    yubisaki=指先の向き(度、正で内へ) sori=手首の反り hiji=肘の張り。s='l' は左右を写して解く"""
    g = 1 if s == 'r' else -1
    fl = lambda r: np.array([-r[0], g * r[1], g * r[2]], float)
    bones = [(n, p, V(q), V(0, 0, 0)) for n, p, q in KOTSU]
    base = {'body': {'rot': fl(koshi), 'pos': V(g * pos[0], pos[1], pos[2])}, 'chest': {'rot': fl(mune)}}
    tgt = V(g * te[0], te[1], te[2])

    def world(v):
        ps = {**base, 'arm': {'rot': V(v[0], v[1], v[2])}, 'fore': {'rot': V(v[3], 0, 0)}}
        return skeleton(bones, ps)

    def f(v):
        w = (world(v)['fore'] @ V(-29, 4, -3, 1))[:3]
        return np.r_[w - tgt, .03 * (v[2] - hiji * -1), .015 * (v[3] - 40), .01 * v[1]]
    v = np.array([60., 0, -hiji, 40.])
    for _ in range(60):
        r = f(v)
        J = np.stack([(f(v + d) - r) / .5 for d in np.eye(4) * .5], 1)
        v = v - np.clip(np.linalg.solve(J.T @ J + 1e-3 * np.eye(4), J.T @ r), -12, 12)
        v[3] = np.clip(v[3], 2, 130)
    M = world(v)['fore'][:3, :3]
    h = to_euler(M.T @ euler((0, -yubisaki, 0)) @ euler((90 + sori, 0, 0)), near=(0, 0, 0))
    out = lambda r: (-r[0], g * r[1], g * r[2])
    return {f'arm_{s}': out(v[:3]), f'fore_{s}': out((v[3], 0, 0)), f'hand_{s}': out(h)}


# 大入道の一幕。client の時刻: 0 頭がのぞく / 22 目が開く / 30 術者の頭上へのぞき込む / 41 笑う / 50 手を振り上げる / 58 叩きつける / 80 身を起こす
OTOSHI, TODOKU = 58, 58                      # 叩く時刻と、足元から掌の落ちる所まで(px)


def nyuudou_clips():
    c = Ugoki('oonyuudou/arawareru', 110, 'hold', (0, 8))
    P0, C0 = (0, 0, 0), (2, 0, 0)
    B1, C1 = (16, 0, 0), (36, 0, 0)
    B2, C2 = (17, 0, 0), (39, 0, 0)
    B3, C3 = (24, 0, 0), (36, -34, 0)
    # 昇る: 山の端の月のように、まず禿げ頭
    c.k(0, body_pos=(0, -84, 6), body=(4, 0, 0), chest=(16, 0, 0), neck=(10, 0, 0), head=(16, 0, 0))
    c.k(10, 'out_sine', body_pos=(0, -46, 4), head=(18, 0, 0))
    c.k(24, 'out_cubic', body_pos=(0, 0, 0), body=P0, chest=C0, neck=(2, 0, 0), head=(10, 0, 0))
    # 腰から折れて、頭を術者の真上へ突き出す
    c.k(36, 'inout_sine', body=B1, chest=C1, neck=(26, 0, 0), head=(-22, 0, 10), body_pos=(0, 0, 0))
    c.k(45, 'smooth', body=B2, chest=C2, neck=(28, 0, 0), head=(-20, 0, -9))
    # 笑い、身を反らして手を振り上げ、落とす
    c.k(53, 'inout_sine', body=(-2, 0, 0), chest=(-8, 24, -6), neck=(6, -12, 0), head=(14, -10, 0), body_pos=(0, 3, 2))
    c.k(55, body=(-4, 0, 0), chest=(-12, 28, -8), neck=(6, -14, 0), head=(16, -12, 0), body_pos=(0, 4, 3))
    c.k(OTOSHI, 'in_cubic', body=B3, chest=C3, neck=(-6, 14, 0), head=(-20, 14, 0), body_pos=(0, 0, 0))
    c.k(60, 'out_cubic', body=B3, chest=C3, head=(-10, 14, 0))
    c.k(78, body=B3, chest=C3, neck=(-6, 14, 0), head=(-24, 12, -8), body_pos=(0, 0, 0))
    c.k(92, 'inout_sine', body=(4, 0, 0), chest=(10, 0, 0), neck=(6, 0, 0), head=(2, 0, 0))
    c.k(110, body=(4, 0, 0), chest=(12, 0, 0), neck=(6, 0, 0), head=(6, 0, 0))
    # 目: 閉じたまま昇り、22 で見開く
    for s in 'rl':
        g = 1 if s == 'r' else -1
        c.k(0, **{f'lid_{s}': (62, 0, 0), f'eye_{s}': (20, 0, 0), f'mayu_{s}': (6, 0, 0), f'eye_{s}_scl': (1, 1, 1)})
        c.k(20, **{f'lid_{s}': (62, 0, 0), f'mayu_{s}': (8, 0, 0)}).k(23, 'out_cubic', **{f'lid_{s}': (-12, 0, 0), f'mayu_{s}': (-10, 0, g * -10), f'eye_{s}': (12, 0, 0)})
        c.k(31, **{f'lid_{s}': (0, 0, 0)}).k(33, **{f'lid_{s}': (60, 0, 0)}).k(35, **{f'lid_{s}': (-6, 0, 0)})
        c.k(45, **{f'lid_{s}': (16, 0, 0), f'mayu_{s}': (0, 0, g * 8), f'eye_{s}': (10, 0, 0)}).k(55, **{f'lid_{s}': (-14, 0, 0), f'mayu_{s}': (-12, 0, g * 14), f'eye_{s}': (24, 0, 0), f'eye_{s}_scl': (1.1, 1.1, 1.1)})
        c.k(OTOSHI, **{f'lid_{s}': (14, 0, 0), f'mayu_{s}': (10, 0, g * 12)}).k(76, **{f'lid_{s}': (4, 0, 0), f'eye_{s}': (6, 0, 0)}).k(92, **{f'lid_{s}': (10, 0, 0), f'mayu_{s}': (0, 0, 0), f'eye_{s}': (4, 0, 0)}).k(110, **{f'lid_{s}': (30, 0, 0)})
        c.k(0, **{f'hoo_{s}_pos': (0, 0, 0)}).k(38, **{f'hoo_{s}_pos': (0, 0, 0)}).k(43, **{f'hoo_{s}_pos': (-g * .5, 1.5, -.5)}).k(92, **{f'hoo_{s}_pos': (0, .8, 0)})
    c.k(0, jaw=(0, 0, 0)).k(36, jaw=(0, 0, 0)).k(41, 'out_cubic', jaw=(20, 0, 0))
    for i in range(4):
        c.k(42.6 + i * 2.2, jaw=(13 if i % 2 == 0 else 22, 0, 0))
    c.k(55, jaw=(30, 0, 0)).k(OTOSHI, jaw=(36, 0, 0)).k(66, jaw=(22, 0, 0)).k(78, jaw=(8, 0, 0)).k(92, jaw=(4, 0, 0)).k(110, jaw=(2, 0, 0))
    # 腕: 地の縁を両手でつかんで昇り、術者の左右へ突く。右を振り上げて、的へ落とす
    for s in 'rl':
        g = 1 if s == 'r' else -1
        c.k(0, **{f'arm_{s}': (-110, 0, g * 20), f'fore_{s}': (-50, 0, 0), f'hand_{s}': (10, 0, 0)}, **yubi(s, .8))
        c.k(12, **{f'arm_{s}': (-84, 0, g * 22), f'fore_{s}': (-60, 0, 0), f'hand_{s}': (30, 0, 0)}, **yubi(s, .5))
        c.k(25, **todoku(s, P0, C0, (-g * 27, 12, -20), hiji=30), **yubi(s, .4))
        for t, b, m in ((36, B1, C1), (45, B2, C2)):
            c.k(t, **todoku(s, b, m, (-g * 27, 3.4, -30), yubisaki=14, hiji=34), **yubi(s, .16, .9))
    c.k(53, 'inout_sine', arm_r=(-158, 0, 14), fore_r=(-16, 0, 0), hand_r=(14, 0, 0)).k(55, arm_r=(-168, 0, 10), fore_r=(-22, 0, 0), hand_r=(22, 0, 0), **yubi('r', .0, 1.6))
    te = todoku('r', B3, C3, (0, 3.0, -TODOKU + 8), yubisaki=6, hiji=10)
    c.k(OTOSHI, 'in_cubic', **te, **yubi('r', .08, 1.5)).k(78, **te, **yubi('r', .16, 1.3))
    lt = todoku('l', B3, C3, (31, 3.0, -16), yubisaki=20, hiji=40)
    c.k(54, arm_l=(-30, 0, -30), fore_l=(-40, 0, 0), hand_l=(-10, 0, 0)).k(OTOSHI, 'in_cubic', **lt).k(78, **lt)
    for s in 'rl':
        g = 1 if s == 'r' else -1
        c.k(94, 'inout_sine', **{f'arm_{s}': (-36, 0, g * 18), f'fore_{s}': (-40, 0, 0), f'hand_{s}': (0, 0, 0)}, **yubi(s, .4)).k(110, **{f'arm_{s}': (-30, 0, g * 16), f'fore_{s}': (-34, 0, 0)}, **yubi(s, .4))
    return [c]


# ================================================================ 常闇: 天の岩戸
IWA = (0x262838, 0x6E7078, 0xC8C2AE)
KOKE = (0x16261C, 0x3E5C34, 0x92A658)
TO_W, TO_H = 46.0, 78.0                      # 戸一枚の幅と高さ(px)。術では size 14 で置く


def iwato():
    """空を塞ぐ二枚の岩戸。合わさると、目を閉じて眠る日輪の顔になる。右の戸を作って左へ写す（合わせ目の凹凸だけ左右で噛み合う）"""
    m = Model('jutsu/iwato', density=1.6, seed=31, max_size=1536)
    root = m.bone('body', None, (0, 0, 0))

    def one(p, seed):
        return float(noise(np.array([p], float), 1, seed)[0])

    def yama(x, y):
        """鑿で割った岩の起伏"""
        a = one([x * .085, y * .06, 3.0], 5) * 6.0
        b_ = one([x * .23, y * .19, 9.0], 6) * 2.4
        # 日輪の彫られる所は平らに磨かれている
        return (a + b_ - 3.6) * (.25 + .75 * smoothstep(22, 34, math.hypot(x, y - 36)))

    def fuchi(y):
        """合わせ目のかみ合い"""
        return 2.6 * math.sin(y * .16 + .6) + 1.5 * math.sin(y * .43)

    @layer
    def iwa(c, moss=1.0, tone=.50):
        w, nn = c.P, c.WN
        c.base(IWA, tone)
        n = fbm(w * .10, 3, 4)
        c.tone += (n - .5) * .55 + .16 * nn[..., 1] + (noise(w * .9, 1, 8) - .5) * .12
        # 鑿の跡: 斜めの短い筋
        k = ((w[..., 0] * .34 + w[..., 1] * .62 + n * 3) % 3.4) < .45
        c.tone[k & (noise(w * .35 + 5, 1, 9) > .50)] -= .16
        # 割れ目
        cr = np.abs(fbm(w * .055 + 11, 3, 12) - .5) < .012
        c.fill(SUMI, cr, .30)
        # 苔: 上を向く所と、下から這い上がる斑
        mo = fbm(w * .12 + 21, 3, 14) + .30 * np.clip(nn[..., 1], 0, 1) + .22 * smoothstep(26, 0, w[..., 1]) + .16 * smoothstep(60, 78, w[..., 1])
        g = mo > 1.0 - .34 * moss
        c.fill(KOKE, g, .50)
        c.tone[g] += ((noise(w * 1.1, 1, 15) - .5) * .5)[g]
        c.edge, c.ao = .5, .9

    KY = 36.0                                 # 日輪の芯の高さ
    for s, nm in ((-1, 'r'), (1, 'l')):
        t = m.bone(f'to_{nm}', 'body', (s * TO_W / 2, 0, 0))
        xs = np.linspace(0, 1, 11)
        ys = np.linspace(TO_H, 0, 17)
        front, back = [], []
        for y in ys:
            row, rb = [], []
            for u in xs:
                e = fuchi(y)
                x = e + (s * TO_W + 2.0 * math.sin(y * .21 + s) - e) * u
                yy = y + 3.6 * one([x * .2, 7., s], 3) * (y > TO_H - 1) - (y < 1) * 4.4 * one([x * .17, 2., s], 4)
                rim = min(u, 1 - u) * 10
                row.append((x, yy, -7.0 - yama(x, y) * min(1, .35 + rim * .5)))
                rb.append((x, yy, 6.0))
            front.append(row)
            back.append(rb)
        F, B = np.array(front), np.array(back)
        if s < 0:
            F, B = F[:, ::-1], B[:, ::-1]
        # 顔を向く側の列は人から見て右→左
        t.surface(F[:, ::-1], iwa(), smooth=False, density=1.7, name='iwa')
        for a, b_ in ((F[:, 0], B[:, 0]), (B[:, -1], F[:, -1])):
            t.surface(np.stack([b_, a], 1), iwa(.5, .36), smooth=False, two_sided=True, density=1.2, name='kuchi')
        t.surface(np.stack([B[0], F[0]], 0)[:, ::-1], iwa(1.6, .56), smooth=False, two_sided=True, density=1.2, name='ten')
        t.surface(np.stack([F[-1], B[-1]], 0)[:, ::-1], iwa(.2, .26), smooth=False, two_sided=True, density=1.2, name='soko')
        # ---- 眠る日輪の半分
        hi = lambda tone=.56: nuri((0x4A4450, 0xA59A88, 0xF0E4C4), tone, .16, .14) + P.L(lambda c: c.fill(SUMI, np.abs(fbm(c.P * .05 + 3, 3, 17) - .5) < .008, .4)) + P.L(lambda c: c.fill(KOKE, fbm(c.P * .16 + 9, 2, 19) > .70, .46))
        n_ = 9
        g = []
        for i in range(5):
            q = i / 4
            r = 19.0 * math.sin(q * math.pi / 2)
            g.append([(s * r * math.cos(a), KY + r * math.sin(a), -9.6 - 5.4 * math.cos(q * math.pi / 2)) for a in np.linspace(math.pi / 2, -math.pi / 2, n_)])
        g = np.array(g)
        t.surface(g if s > 0 else g[:, ::-1], hi(), smooth=False, two_sided=True, density=2.4, name='kao')
        for i in range(6):                   # 炎のような光背
            a = math.radians(78 - 31.2 * i)
            d, o = V(s * math.cos(a), math.sin(a), 0), V(-s * math.sin(a), math.cos(a), 0)
            c0 = V(0, KY, -9.4)
            t.tube([c0 + d * 21.5, c0 + d * 26 + o * 1.6, c0 + d * 31 - o * .4, c0 + d * 35.5 + o * 2.4], [3.1, 2.7, 1.8, .5], hi(.62), segs=6, n=7, density=2, name='kouhai')
        # 閉じた目・眉・頬・鼻の片側・口の片側
        t.tube([(s * 4.2, KY + 1.6, -15.6), (s * 8.6, KY - 1.8, -14.6), (s * 13.6, KY + 1.2, -12.2)], [.6, 1.5, .6], hi(.36), segs=6, n=8, density=2.4, name='me')
        dome(t, (s * 8.8, KY + 2.0, -14.0), norm(V(s * .3, .1, -1)), 5.0, 3.4, hi(.64), bulge=1.6, seg=5, density=2.4, name='mabuta')
        t.tube([(s * 3.4, KY + 7.4, -14.8), (s * 8.4, KY + 10.2, -13.4), (s * 14.4, KY + 7.0, -11.6)], [1.0, 1.7, .5], hi(.50), segs=6, n=8, density=2.4, name='mayu')
        dome(t, (s * 9.4, KY - 7.4, -12.8), norm(V(s * .4, -.2, -1)), 4.2, 3.6, hi(.60), bulge=1.6, seg=5, density=2.4, name='hoo')
        t.tube([(s * 1.0, KY + 5.0, -15.4), (s * 1.6, KY - 1.0, -17.0), (s * 2.2, KY - 3.6, -16.8)], [.8, 1.3, 1.5], hi(.62), segs=6, n=5, density=2.4, name='hana')
        t.tube([(s * .4, KY - 10.2, -14.8), (s * 4.0, KY - 10.8, -14.2), (s * 7.2, KY - 8.6, -13.0)], [1.0, 1.0, .4], hi(.34), segs=6, n=6, density=2.4, name='kuchi_')
        # 戸を引く鉄の環。空にあっても重さの分かる物
        t.torus((s * 38.0, 30, -12.6), 5.0, 1.0, nuri(SUMI, .52, .3), segs=14, ring=6, axis='z', density=2, name='kan')
        dome(t, (s * 38.0, 35.2, -10.8), (0, 0, -1), 2.4, 2.4, nuri(SUMI, .60, .3), bulge=1.6, seg=4, density=2, name='kan')
        # 蔦と苔の垂れ
        r = np.random.default_rng(40 + s)
        for i in range(5):
            x0, L = s * r.uniform(6, 43), r.uniform(12, 26)
            z0 = -10.6 - max(0, yama(x0, TO_H - 4))
            ch = m.chain(f'tsuta{i}_{nm}', f'to_{nm}', [(x0 + r.uniform(-.8, .8) * k, TO_H - 1 - L * k / 3, z0 - .6 * math.sin(k * 1.4)) for k in range(4)], dyn='tail')
            for k, b_ in enumerate(ch):
                p0, p1 = V(b_.pivot), V(ch[k + 1].pivot) if k + 1 < len(ch) else V(b_.pivot) + V(0, -L / 3, 0)
                w = 3.2 - .8 * k
                b_.surface([[p0 + V(w, 0, 0), p0 + V(0, 0, -1.0), p0 + V(-w, 0, 0)], [p1 + V(w * .75, 0, 0), p1 + V(0, 0, -.8), p1 + V(-w * .75, 0, 0)]], nuri(KOKE, .44, .2, .22) + yabure(2.2, i + k, .9), two_sided=True, smooth=False, density=1.8, name='tsuta')
        # 注連縄: 戸ごとに弧を描いて、合わせ目で出会う。紙垂が下がる
        rp = P.rope((0x5C4420, 0xB8924C, 0xF0D898), pitch=5.0, tone=.56, along='y')
        t.tube([(s * 45, 75, -13.6), (s * 34, 69.5, -16.4), (s * 18, 67.0, -17.4), (s * .6, 70.0, -17.4)], [2.4, 3.1, 3.7, 4.1], rp, segs=9, n=16, density=2, name='nawa')
        for i, (x, y) in enumerate(((8, 65.4), (20, 64.0), (32, 66.0))):
            sd = m.chain(f'shide{i}_{nm}', f'to_{nm}', [(s * (x + 1.7 * (k % 2)), y - 4.0 * k, -18.2) for k in range(3)], dyn='tassel')
            for k, b_ in enumerate(sd):
                xx, yy = s * (x + 1.7 * (k % 2)), y - 4.0 * k
                b_.surface([[(xx + 2.6, yy, -18.2), (xx - 2.6, yy, -18.2)], [(xx + 2.6, yy - 4.3, -18.2), (xx - 2.6, yy - 4.3, -18.2)]], nuri(KAMI, .72) + P.L(lambda c: c.fill(NIBI, c.V > .9, .7)), two_sided=True, smooth=False, density=1.6, name='shide')
        for i in range(4):
            x = s * (13 + 9 * i)
            tuft(t, (x, 64.6 + .5 * i, -17.6), (x + s * .6, 57.5, -17.4), 3.0, P.straw(tone=.5), normal=(0, 0, -1), n=3, density=1.6, name='wara')
    m.locator('sukima', 'body', (0, KY, 0))
    return m


def iwato_clips():
    """重い物の動き: 動き出しに身震い、止まりに一度だけ弾む。閉じる時刻は 32"""
    c = Moves('iwato/tojiru', 40, 'hold', (0, 0))
    far = 62.0
    for s, g in (('r', -1), ('l', 1)):
        c.k(0, **{f'to_{s}_pos': (g * far, 0, 0), f'to_{s}': (0, 0, 0)})
        c.k(3, 'out_cubic', **{f'to_{s}_pos': (g * (far - 3), .6, 0), f'to_{s}': (0, 0, g * 1.0)})
        c.k(26, 'inout_sine', **{f'to_{s}_pos': (g * 7.0, 0, 0), f'to_{s}': (0, 0, g * -.4)})
        c.k(29, **{f'to_{s}_pos': (g * 3.4, 0, 0)})
        c.k(32, 'in_cubic', **{f'to_{s}_pos': (0, 0, 0), f'to_{s}': (0, 0, 0)})
        c.k(33.4, 'out_cubic', **{f'to_{s}_pos': (g * .9, .5, 0), f'to_{s}': (0, 0, g * .5)}).k(35.4, 'in_cubic', **{f'to_{s}_pos': (0, 0, 0), f'to_{s}': (0, 0, 0)}).k(40, **{f'to_{s}_pos': (0, 0, 0)})
    # 開く: こじ開けるように細く、最後に一気に退く
    d = Moves('iwato/hiraku', 60, 'hold', (0, 0))
    for s, g in (('r', -1), ('l', 1)):
        d.k(0, **{f'to_{s}_pos': (0, 0, 0)}).k(2, **{f'to_{s}_pos': (g * .8, .4, 0)}).k(4, **{f'to_{s}_pos': (g * .5, 0, 0)})
        d.k(10, 'out_cubic', **{f'to_{s}_pos': (g * 4.4, 0, 0)}).k(34, **{f'to_{s}_pos': (g * 7.5, 0, 0)}).k(60, 'in_cubic', **{f'to_{s}_pos': (g * 74, 0, 0)})
    return [c, d]


# ================================================================ 影喰い: 逆さの顔
AGO_X, AGO_Y, AGO_Z = 24.0, 30.0, 21.0


def ago():
    """地に伏せた影の顎。開くと地面の丸い影になり、縁に歯が立つ。閉じると、口が天を向いた逆さの顔。"""
    m = Model('jutsu/kage_ago', density=2, seed=41, max_size=1024)
    root = m.bone('body', None, (0, 0, 0))
    AKA = (0x3A0614, 0x9C1A2C, 0xE85A50)

    @layer
    def kage(c, face=False):
        """影の皮: 墨の濃淡を一筆ごとに。縁の歯茎だけが赤い"""
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.base(SUMI, .34)
        a = np.arctan2(y / AGO_Y, x / AGO_X)
        n = noise(np.stack([a * 3.2, z * .16, z * 0], -1), 1, 5)
        n2 = noise(np.stack([a * 16, z * .10, z * 0], -1), 1, 6)
        c.fill(NIBI, (n2 > .66) & (n > .40), .34)
        c.fill(AI, (n2 < .20) & (n > .55), .30)
        c.fill(AKA, np.abs(z) < 5.6 + 1.0 * np.sin(a * 22), .46)
        c.fill(AKA, np.abs(z) < 4.0, .70)
        if face:
            u = np.abs(x)
            f = z < -6
            # 目の隈と、頬へ抜ける隈取り（朱と胡粉）。どれも切り紙のような平らな形
            for (px, py, rx, ry, cc, t) in ((9.0, 14.8, 7.4, 5.4, SHU, .40), (9.0, 14.9, 6.2, 4.4, SUMI, .14)):
                c.fill(cc, f & (np.hypot((u - px) / rx, (y - py) / ry) < 1), t)
            for k, (w, cc, t) in enumerate(((.95, SHU, .52), (.40, KAMI, .62))):
                d = np.abs(u - (13.0 + 2.2 * np.sin((y - 3) * .30)))
                c.fill(cc, f & (d < w * (1 - np.abs((y - 6.0) / 6.2) ** 2)) & (np.abs(y - 6.0) < 6.2), t)
            # 額（下側）に三本の皺
            for k in range(3):
                d = np.abs(y - (7.6 - 2.3 * k + .05 * u * u * .4))
                c.fill(NIBI, f & (d < .42) & (u < 6.4 - 1.1 * k), .62)
        c.edge, c.ao = 0, .4

    def kara(b, g, mat):
        """顎の片側。g=-1 前（顔のある側） 1 後ろ"""
        rows = []
        for ps in np.linspace(0, 90, 8):
            q = math.radians(ps)
            row = []
            for ph in np.linspace(0, 180, 19):
                a = math.radians(ph)
                w = 1 + .025 * math.sin(a * 7 + ps * .1)
                row.append((AGO_X * math.cos(a) * math.cos(q) * w, AGO_Y * math.sin(a) * math.cos(q) * w, g * (3.0 + AGO_Z * math.sin(q))))
            rows.append(row)
        G = np.array(rows)
        b.surface(G if g < 0 else G[:, ::-1], mat, smooth=False, density=2.4, name='kawa')
        # 内側: 緋の口の中。畝が奥へ続く
        I = G * V(.92, .92, .94)
        naka = nuri(AKA, .34) + P.L(lambda c: (c.tone.__iadd__(-.20 * smoothstep(4, 22, np.abs(c.P[..., 2]))), c.fill(SUMI, np.abs((np.abs(c.P[..., 2]) / 4.2) % 1 - .5) > .40, .30)))
        b.surface(I[:, ::-1] if g < 0 else I, naka, smooth=False, density=1.4, name='naka')
        # 歯茎の縁
        b.tube([(AGO_X * .965 * math.cos(math.radians(ph)), AGO_Y * .965 * math.sin(math.radians(ph)), g * 3.0) for ph in range(0, 181, 15)], 1.35, nuri(AKA, .56, .1), segs=6, n=22, density=2, name='haguki')

    mae = m.bone('mae', 'body', (0, 0, 0))
    ush = m.bone('ushiro', 'body', (0, 0, 0))
    kara(mae, -1, kage(True))
    kara(ush, 1, kage())
    # 歯: 人のような四角い歯に、ときどき牙。前後で半歯ずらして噛み合う
    HA = nuri(KAMI, .74, -.24) + P.L(lambda c: (c.fill(HONE, c.V > .86, .40), c.fill(SUMI, (np.abs(c.U - .5) > .46), .5)))
    N = 11
    for g, par, nm in ((-1, 'mae', 'm'), (1, 'ushiro', 'u')):
        for i in range(N):
            a = math.radians(11 + (158 / N) * (i + .5 + (.25 if g > 0 else -.25)))
            o = V(AGO_X * .95 * math.cos(a), AGO_Y * .95 * math.sin(a), 0)
            tn = norm(V(-AGO_X * math.sin(a), AGO_Y * math.cos(a), 0))
            nn = norm(V(math.cos(a) / AGO_X, math.sin(a) / AGO_Y, 0))
            kiba = i in ((2, 8) if g < 0 else (3, 7))
            h = 10.5 if kiba else 6.4 + .8 * math.sin(i * 2.3)
            w = 2.5 if kiba else 3.05
            b = m.bone(f'ha_{nm}{i}', par, o + V(0, 0, g * 3.0))
            z0, z1 = g * 3.6, g * (3.0 - h)
            if kiba:
                b.horn([o + V(0, 0, z0), o + nn * .9 + V(0, 0, (z0 + z1) / 2), o - nn * .4 + V(0, 0, z1)], w, HA, segs=7, n=4, density=3, name='kiba')
            else:
                g_ = []
                for z, k, th in ((z0, .92, 1.0), ((z0 * .4 + z1 * .6), 1.0, .95), (z1 * .92 + z0 * .08, .90, .7), (z1, .62, .3)):
                    c0 = o + V(0, 0, z)
                    ring = [c0 + tn * w * k * math.cos(q) * 1.0 / max(abs(math.cos(q)), abs(math.sin(q))) ** .75 + nn * 1.7 * th * math.sin(q) / max(abs(math.cos(q)), abs(math.sin(q))) ** .75 for q in np.linspace(0, 2 * math.pi, 9)]
                    g_.append(ring)
                g_.append([o + V(0, 0, z1 - g * .1)] * 9)
                G = np.array(g_)
                b.surface(G if g < 0 else G[:, ::-1], HA, two_sided=False, density=3, name='ha')
    # 目: 切り紙の三日月。まぶたの骨で笑いと驚きを作る
    for s in (-1, 1):
        r = 'r' if s < 0 else 'l'
        n = norm(V(s * .34, .40, -1))
        c0 = V(s * 9.0, 14.8, -18.6)
        e = m.bone(f'me_{r}', 'mae', c0)

        @layer
        def kirie(c, s=s):
            """逆さの顔なので、三日月は上へ開く"""
            x, y = c.U * 2 - 1, c.V * 2 - 1
            c.a[:] = 0
            m_ = (np.hypot(x, y * 1.05) < .96) & (np.hypot(x + .10 * s, y + .62) > .92)
            c.base(KAMI, .86)
            c.a[m_] = 1
            c.fill(KIN, m_ & (np.hypot(x - .06, y - .52) < .24), .70)
            c.put(0x07060C, m_ & (np.hypot(x - .06, y - .54) < .13))
            c.edge = c.ao = 0
        dome(e, c0 + n * .7, n, 5.4, 4.0, kirie(), bulge=.7, seg=6, density=5, name='me')
        # 眉（目の下）: 跳ね上がる一筆
        b = m.bone(f'mayu_{r}', 'mae', V(s * 9, 8.4, -21))
        b.tube([(s * 2.6, 9.0, -23.4), (s * 7.6, 7.6, -22.6), (s * 14.0, 10.4, -18.6)], [.9, 1.5, .15], nuri(KAMI, .66), segs=6, n=8, density=3, name='mayu')
    # 鼻は二つの孔
    for s in (-1, 1):
        dome(mae, (s * 1.9, 20.0, -20.2), norm(V(s * .3, .5, -1)), 1.4, 1.0, nuri(AKA, .16), bulge=.2, seg=3, density=3, name='hana')
    # 舌
    pts = [V(0, .5, 0), V(0, 6.5, -1.5), V(0, 12.5, -2.0), V(0, 18, -1.0), V(0, 22.5, 1.0)]
    ch = m.chain('shita', 'body', pts, dyn='tail')
    for i, b in enumerate(ch):
        p0, p1 = pts[i], pts[i + 1]
        w0, w1 = 6.4 - 1.0 * i, 6.4 - 1.0 * (i + 1)
        b.surface([[p0 + V(w0, 0, 0), p0 + V(0, 0, -1.8), p0 + V(-w0, 0, 0)], [p1 + V(w1, .6, 0), p1 + V(0, .6, -1.8), p1 + V(-w1, .6, 0)]], nuri(NIKU, .52, .2), two_sided=True, density=2, name='shita')
    return m


AGO_HA = [f'ha_{n}{i}' for n in 'mu' for i in range(11)]


class Ago(Moves):
    """顎の開きを正の角度で書く"""

    def k(self, t, ease='smooth', **ch):
        return super().k(t, ease, **{c: (-v[0], v[1], v[2]) if c in ('mae', 'ushiro') else v for c, v in ch.items()})


def ago_clips():
    def ha(c, t, h, ease='smooth', wave=0.0):
        for i in range(11):
            for k, nm in enumerate('mu'):
                c.k(t + wave * abs(i - 5) + (.6 if nm == 'u' else 0) * bool(wave), ease, **{f'ha_{nm}{i}_scl': (1, 1, max(.02, h))})
    # 開く: 平らな影から、縁の歯が端から順に立ち、口が息を吸って待つ
    c = Ago('kage_ago/hiraku', 24, 'hold', (0, 0))
    c.k(0, mae=(96, 0, 0), ushiro=(-96, 0, 0), shita_1_scl=(.02, .02, .02), body_scl=(1, 1, 1))
    ha(c, 0, .02)
    ha(c, 5, 1.25, 'out_back', .8)
    ha(c, 14, 1.0)
    c.k(6, mae=(92, 0, 0), ushiro=(-92, 0, 0)).k(12, 'out_back', mae=(80, 0, 0), ushiro=(-80, 0, 0), shita_1_scl=(1, 1, 1), shita_1=(62, 0, 0), shita_2=(10, 0, 0), shita_3=(-16, 0, 0), shita_4=(-30, 0, 0))
    c.k(16, 'inout_sine', shita_1=(70, 8, 0), shita_4=(-12, 0, 0)).k(20, 'inout_sine', shita_1=(68, -8, 0), shita_4=(-34, 0, 0)).k(24, 'inout_sine', shita_1=(70, 0, 0), shita_4=(-20, 0, 0))
    c.k(20, 'inout_sine', mae=(98, 0, 0), ushiro=(-98, 0, 0)).k(24, mae=(99, 0, 0), ushiro=(-99, 0, 0))
    # 噛む: 二刻みで閉じる → 歯を食いしばる → 味わう → 呑む
    d = Ago('kage_ago/kamu', 33, 'hold', (0, 0))
    d.k(0, mae=(99, 0, 0), ushiro=(-99, 0, 0), shita_1_scl=(1, 1, 1), shita_1=(70, 0, 0), shita_2=(10, 0, 0), shita_3=(-16, 0, 0), shita_4=(-20, 0, 0), body_scl=(1, 1, 1), body_pos=(0, 0, 0))
    d.k(1.2, 'in_cubic', shita_1=(0, 0, 0), shita_1_scl=(.5, .5, .5))
    d.k(1, 'in_cubic', mae=(46, 0, 0), ushiro=(-46, 0, 0)).k(2, 'linear', mae=(-3, 0, 0), ushiro=(3, 0, 0), body_scl=(.93, 1.14, .93))
    d.k(4, 'out_cubic', body_scl=(1.10, .88, 1.10)).k(6, body_scl=(1, 1, 1), mae=(0, 0, 0), ushiro=(0, 0, 0))
    for i, (t, o) in enumerate(((9, 9), (11, -1), (14, 12), (16, -1))):       # もぐもぐ
        d.k(t, mae=(o, 0, 0), ushiro=(-o, 0, 0), body_scl=(1 + .04 * (o < 0), 1 - .07 * (o < 0) + .03 * (o > 0), 1), body=(0, 0, 4 * (-1) ** (i // 2)))
    d.k(18, mae=(0, 0, 0), ushiro=(0, 0, 0), body=(0, 0, 0), body_scl=(1, 1, 1))
    d.k(20, 'out_cubic', body_scl=(.88, 1.20, .88)).k(22.5, 'in_cubic', body_scl=(1.24, .72, 1.24)).k(25, body_scl=(1, 1, 1)).k(27, 'inout_sine', body_pos=(0, -4, 0)).k(33, 'in_cubic', body_pos=(0, -34, 0), body_scl=(1.1, .8, 1.1))
    for s, g in (('r', 1), ('l', -1)):
        d.k(0, **{f'me_{s}_scl': (1, .2, 1), f'mayu_{s}_pos': (0, 0, 0)}).k(4, **{f'me_{s}_scl': (1.15, 1.35, 1)}).k(8, **{f'me_{s}_scl': (1, .75, 1), f'mayu_{s}_pos': (0, -1, 0)}).k(18, **{f'me_{s}_scl': (1.1, 1.3, 1)}).k(21.5, **{f'me_{s}_scl': (1.1, .15, 1), f'mayu_{s}_pos': (0, 1.4, 0)}).k(25, **{f'me_{s}_scl': (1.15, 1.2, 1)})
    # 泳ぐ: 頬を膨らませ、地面をうねって戻る
    e = Ago('kage_ago/oyogu', 12, 'loop', (0, 3))
    for i in range(9):
        w = 2 * math.pi * i / 8
        e.k(12 * i / 8, body_scl=(1.12 + .10 * math.sin(w), .80 + .12 * math.cos(w), 1.06 - .08 * math.sin(w)), body=(8 * math.sin(w), 7 * math.cos(w), 5 * math.sin(w)), mae=(1.5 + 1.5 * math.sin(2 * w), 0, 0), ushiro=(-1.5 - 1.5 * math.sin(2 * w), 0, 0), body_pos=(0, -7 + 2 * math.cos(w), 0), me_r_scl=(1.1, 1.1, 1), me_l_scl=(1.1, 1.1, 1))
    # 吐く: ふくれて、ぺっと開き、しぼんで影に戻る
    f = Ago('kage_ago/haku', 26, 'hold', (3, 0))
    f.k(0, body_scl=(1.1, .85, 1.1), mae=(0, 0, 0), ushiro=(0, 0, 0), body_pos=(0, -7, 0), body=(0, 0, 0)).k(5, 'out_cubic', body_scl=(1.32, .80, 1.32), body_pos=(0, -4, 0), me_r_scl=(1.2, 1.6, 1), me_l_scl=(1.2, 1.6, 1))
    f.k(7, 'in_cubic', body_scl=(.84, 1.30, .84), mae=(74, 0, 0), ushiro=(-34, 0, 0), body=(-26, 0, 0), body_pos=(0, 0, 0)).k(11, body_scl=(1.06, .94, 1.06), mae=(66, 0, 0), ushiro=(-28, 0, 0))
    f.k(17, 'inout_sine', mae=(0, 0, 0), ushiro=(0, 0, 0), body=(0, 0, 0), body_scl=(1, 1, 1), me_r_scl=(1.1, .3, 1), me_l_scl=(1.1, .3, 1)).k(26, 'in_cubic', body_pos=(0, -36, 0), body_scl=(1.2, .6, 1.2))
    return [c, d, e, f]


# ================================================================ 影猫又
KAGEI = (0x06050D, 0x18142C, 0x5444A0)      # 影の毛。明るい所だけ藤色がのぞく


@layer
def neko_me(c):
    """金の目。縁へ濃く、縦の瞳、光がひと粒"""
    x, y = c.U * 2 - 1, c.V * 2 - 1
    c.base(KIN, .82)
    c.tone -= .42 * smoothstep(.45, 1, np.hypot(x, y)) + .10 * y
    c.put(0x07060C, np.abs(x) < .24 * np.sqrt(np.clip(1 - (y / .86) ** 2, 0, 1)))
    c.put(0xFFFDF2, np.hypot(x + .34, y + .40) < .17)
    c.edge = c.ao = 0


def neko():
    """二股の尾の黒猫。毛先が墨のようにほどけ、首に朱の紐と鈴"""
    from nk.fxkit import loft
    m = Model('jutsu/kage_nekomata', density=3, seed=31, max_size=1024)
    body = m.bone('body', None, (0, 12, 1))
    koshi = m.bone('koshi', 'body', (0, 12.6, 3))
    mune = m.bone('mune', 'body', (0, 12.6, -1))

    @layer
    def ke(c, tone=.36, d=.13):
        """影の毛並み: 後ろへ流れる筆の筋"""
        c.base(KAGEI, tone)
        q = noise(np.stack([c.P[..., 0] * 1.5, c.P[..., 1] * 1.1, c.P[..., 2] * .30], -1), 1, 5)
        c.tone += (q - .5) * 2 * d + .16 * c.WN[..., 1]
        c.edge, c.ao = .3, .8
    fude = P.hair(KAGEI, .34, tip=.42, tipc=KAGEI)
    loft(mune, [(-8.8, 14.0, 2.3, 2.4, 2.8, 0), (-6.8, 13.4, 3.4, 3.2, 4.4, 0), (-4.0, 12.9, 3.6, 3.1, 4.3, 0), (-.6, 12.6, 3.3, 2.9, 3.5, 0), (2.4, 12.6, 3.0, 2.8, 2.9, 0)], ke(), segs=14, density=3, name='mune')
    loft(koshi, [(.2, 12.6, 2.9, 2.7, 2.7, 0), (3.4, 12.9, 3.2, 3.1, 2.9, 0), (6.6, 12.8, 3.7, 3.6, 3.5, 0), (9.4, 12.4, 3.0, 3.1, 3.2, 0), (11.0, 12.2, 1.2, 1.5, 1.5, 0)], ke(), segs=14, density=3, name='koshi')
    # 背と尻で、毛先が墨のほどけるように逆立つ
    for i, (z, y, h, b) in enumerate(((-6.6, 16.4, 2.6, mune), (-3.6, 15.8, 2.2, mune), (-.6, 15.3, 2.4, mune), (3.0, 15.8, 2.0, koshi), (6.2, 16.2, 2.6, koshi), (8.8, 15.4, 3.0, koshi))):
        for s in (-1, 1):
            tuft(b, (s * .9, y - .6, z), (s * (1.5 + .3 * (i % 2)), y + h * .55, z + 3.4), 1.9, fude, normal=(s, .4, 0), sway=.4 * s, curl=.5, n=3, density=3, name='sakage')
    for s in (-1, 1):
        for x, y, z, l in ((3.3, 11.0, -6.6, 2.6), (3.2, 10.4, -3.2, 2.2), (3.0, 10.6, .4, 2.0)):
            tuft(mune, (s * x * .9, y, z), (s * (x + .5), y - l, z + 1.8), 2.0, fude, normal=(s, 0, 0), curl=.4, n=3, density=3, name='haramoto')
        tuft(koshi, (s * 3.2, 11.4, 9.0), (s * 3.4, 9.0, 12.4), 2.4, fude, normal=(s, 0, 0), curl=.5, n=3, density=3, name='shiri')
    # 首と、朱の紐・鈴・蝶結び
    neck = m.bone('neck', 'mune', (0, 14.4, -7))
    neck.tube([(0, 13.4, -5.4), (0, 15.9, -8.1), (0, 18.6, -11.0)], [3.2, 3.0, 2.8], ke(), segs=12, n=5, density=3, name='kubi')
    ax = norm(V(0, 2.0, -2.2))
    e1, e2, c0 = V(1, 0, 0), norm(np.cross(ax, V(1, 0, 0))), V(0, 15.4, -8.0)
    neck.tube([c0 + (e1 * math.cos(a) + e2 * math.sin(a)) * 3.25 for a in np.linspace(0, 2 * math.pi, 17)], [.62], nuri(SHU, .56) + P.L(lambda c: c.tone.__iadd__(.16 * (((c.V * 22 + c.U * 2) % 1) > .5))), segs=6, n=24, density=3, name='himo')
    front = c0 + (e2 if e2[2] < 0 else -e2) * 3.2
    suzu = m.chain('suzu', 'neck', [front, front + V(0, -2.4, -.5)], dyn='tail')[0]
    egg(suzu, front + V(0, -1.3, -.6), 1.35, 1.3, 1.35, nuri(KIN, .62, .3) + P.L(lambda c: c.fill(SUMI, (np.abs(c.P[..., 1] - (front[1] - 1.9)) < .22), .2)), 10, 6, density=4, name='suzu')
    back = c0 - (e2 if e2[2] < 0 else -e2) * 3.0
    for s in (-1, 1):
        neck.petal(back + V(0, .1, 0), back + V(s * 3.6, 1.5, 1.2), 2.2, nuri(SHU, .60), normal=(0, .6, 1), cup=.5, density=3, name='chou')
        ch = m.chain('tare_r' if s < 0 else 'tare_l', 'neck', [back, back + V(s * 1.0, -.4, 2.4), back + V(s * 1.7, -1.2, 5.0)], dyn='tail')
        for i, b in enumerate(ch):
            p, q = [back, back + V(s * 1.0, -.4, 2.4), back + V(s * 1.7, -1.2, 5.0)][i:i + 2]
            b.surface([[p + V(-.55, 0, 0), p + V(.55, 0, 0)], [q + V(-.6, 0, 0), q + V(.6, 0, 0)]], nuri(SHU, .52), two_sided=True, density=3, name='tare')
    # 頭: 丸い額、小さな鼻面、張った頬の毛
    head = m.bone('head', 'neck', (0, 17.8, -10.4))
    kao = ke(.40, .08) + fude_sen(SHU, [(3.9, 19.9, -15.2), (4.6, 20.9, -13.4), (4.9, 21.8, -10.8)], .55, .62) + fude_sen(SHU, [(.9, 21.6, -15.4), (1.0, 22.4, -13.6), (.5, 22.8, -12)], .34, .62)
    loft(head, [(-8.2, 18.4, 2.6, 2.6, 2.3, 0), (-10.0, 19.0, 4.1, 3.6, 3.2, 0), (-12.4, 19.0, 4.7, 3.8, 3.5, .1), (-14.6, 18.7, 4.5, 3.2, 3.1, .15), (-15.8, 18.3, 3.7, 2.4, 2.3, .15), (-16.6, 17.4, 2.2, 1.2, 1.2, .1), (-17.4, 17.2, 1.7, .9, .8, .1), (-17.8, 17.2, 1.0, .6, .5, 0)], kao, segs=16, density=4, name='kao')
    dome(head, (0, 17.7, -17.9), (0, .35, -1), .62, .42, nuri(NIKU, .62), bulge=.3, seg=3, density=6, name='hana')
    jaw = m.bone('jaw', 'head', (0, 16.4, -13.2))
    loft(jaw, [(-12.6, 16.0, 2.3, .4, 1.0, .1), (-15.2, 15.9, 2.1, .4, .9, .1), (-17.0, 16.1, 1.2, .3, .6, .1)], ke(.34) + P.L(lambda c: c.fill(NIKU, c.WN[..., 1] > .6, .45)), segs=10, density=4, name='ago')
    ha = nuri(KAMI, .8)
    for s in (-1, 1):
        head.horn([(s * 1.1, 16.6, -16.8), (s * 1.1, 15.8, -16.9), (s * 1.05, 14.9, -16.7)], .34, ha, segs=4, n=2, density=4, name='kiba')
        jaw.horn([(s * .9, 16.1, -16.6), (s * .9, 16.7, -16.7), (s * .85, 17.1, -16.6)], .26, ha, segs=4, n=2, density=4, name='kiba')
        # 目は骨ごと瞬きする
        en = norm(V(s * .42, .30, -.86))
        c1 = V(s * 2.25, 19.2, -15.75)
        b = m.bone('me_r' if s < 0 else 'me_l', 'head', c1)
        dome(b, c1 - en * .10, en, 2.05, 1.75, nuri(SUMI, .1), bulge=.35, roll=s * -14, seg=4, density=5, name='kuma')
        dome(b, c1 + en * .14, en, 1.70, 1.40, neko_me(), bulge=.6, roll=s * -14, seg=5, density=8, name='me')
        # 耳は骨ごと動く
        root, tip = V(s * 2.9, 21.6, -11.4), V(s * 4.9, 26.4, -11.0)
        b = m.bone('mimi_r' if s < 0 else 'mimi_l', 'head', root)
        b.petal(root, tip, 4.4, ke(.32), normal=(0, 0, -1), cup=-.7, n=4, shape=[(0, 1), (.35, .92), (.7, .5), (1, .04)], two_sided=True, density=3, name='mimi')
        b.petal(root + V(0, .3, -.35), tip + V(-s * .2, -1.0, -.2), 2.8, nuri(SHU, .42), normal=(0, 0, -1), cup=-.5, n=4, shape=[(0, 1), (.35, .9), (.7, .45), (1, .04)], density=4, name='mimiura')
        for y, l in ((17.8, 3.4), (16.7, 2.8)):
            tuft(head, (s * 3.7, y, -12.2), (s * (3.9 + l * .7), y - l * .75, -10.6), 2.2, fude, normal=(0, 0, -1), sway=.3 * s, curl=.4, n=3, density=3, name='hoo')
        for k in (-1, 0, 1):
            head.tube([(s * 1.7, 17.0 + .25 * k, -17.0), (s * 4.6, 17.4 + .9 * k, -17.0), (s * 7.4, 16.8 + 1.6 * k, -15.8)], [.13, .11, .05], nuri(KAMI, .7), segs=3, n=5, density=2, name='hige')
    # 前脚
    A = m.bone('fa_r', 'mune', (-2.3, 12.4, -6.0))
    A.tube([(-2.2, 13.2, -5.8), (-2.7, 10.2, -5.0), (-2.6, 6.8, -5.0)], [2.4, 1.8, 1.25], ke(), segs=9, n=5, density=3, name='kata')
    tuft(A, (-2.8, 8.2, -4.4), (-3.0, 5.8, -2.2), 1.8, fude, normal=(-1, 0, 0), curl=.4, n=3, density=3, name='hiji')
    B = m.bone('fb_r', 'fa_r', (-2.6, 6.8, -5.0))
    B.tube([(-2.6, 7.0, -5.0), (-2.5, 4.2, -5.4), (-2.5, 1.5, -5.6)], [1.25, 1.05, .95], ke(), segs=8, n=4, density=3, name='ude')
    C = m.bone('fc_r', 'fb_r', (-2.5, 1.7, -5.6))
    egg(C, (-2.5, 1.0, -6.5), 1.35, 1.0, 1.9, ke(.44), 10, 6, density=3, name='te')
    for k in (-1, 0, 1):
        C.horn([(-2.5 + .8 * k, 1.0, -8.0), (-2.5 + .9 * k, 1.0, -8.8), (-2.5 + .9 * k, .4, -9.3)], .26, nuri(KAMI, .8), segs=4, n=2, density=3, name='tsume')
    # 後脚
    A = m.bone('ha_r', 'koshi', (-2.4, 12.6, 7.0))
    A.tube([(-2.4, 13.0, 7.2), (-3.2, 10.0, 6.0), (-3.1, 6.8, 4.6)], [3.2, 2.8, 1.6], ke(), segs=10, n=5, density=3, name='momo')
    B = m.bone('hb_r', 'ha_r', (-3.1, 6.8, 4.6))
    B.tube([(-3.1, 7.0, 4.5), (-3.0, 5.6, 7.0), (-2.9, 4.2, 9.0)], [1.7, 1.2, .95], ke(), segs=8, n=4, density=3, name='sune')
    tuft(B, (-3.0, 5.0, 8.4), (-3.1, 4.8, 11.0), 1.6, fude, normal=(-1, 0, 0), curl=.4, n=3, density=3, name='kakato')
    C = m.bone('hc_r', 'hb_r', (-2.9, 4.2, 9.0))
    C.tube([(-2.9, 4.4, 9.0), (-2.9, 2.6, 8.4), (-2.9, 1.2, 7.8)], [1.0, .9, .9], ke(), segs=8, n=3, density=3, name='ashi')
    egg(C, (-2.9, 1.0, 6.8), 1.35, 1.0, 2.1, ke(.44), 10, 6, density=3, name='ashi')
    # 二股の尾。先は筆の穂のように割れる
    for s in (-1, 1):
        nm = 'o_r' if s < 0 else 'o_l'
        pts = [V(s * .5, 13.0, 10.2), V(s * 1.6, 14.0, 14.2), V(s * 3.4, 17.0, 17.4), V(s * 4.6, 21.2, 18.4), V(s * 4.4, 25.4, 17.2), V(s * 3.2, 29.0, 16.4)]
        rad = [1.35, 1.25, 1.2, 1.25, 1.55, 1.2]
        for i, b in enumerate(m.chain(nm, 'koshi', pts, dyn=dict(stiff=.30, damp=.80, grav=.05, drag=.45, limit=[30, 30, 20]))):
            p, q = pts[i], pts[i + 1]
            b.tube([p, (p + q) / 2, q], [rad[i], rad[i + 1]], ke(.38), segs=8, n=3, density=3, name='o')
            if i > 1:
                tuft(b, q - (q - p) * .4, q + V(s * 1.6, .6, 1.4), 1.6, fude, normal=(0, 0, 1), curl=.6, n=3, density=3, name='oke')
            if i == 4:
                for k in range(6):
                    a = 2 * math.pi * k / 6
                    r = V(math.cos(a), 0, math.sin(a))
                    tuft(b, q - V(0, .8, 0) + r * .5, q + V(-s * .9, 4.2 + (k % 3), -.6) + r * (1.1 + .3 * (k % 2)), 2.2, fude, normal=r, sway=.5 * (-1) ** k, curl=.5, n=4, density=3, name='ho')
    both(m)
    return m


O_PTS = [V(.5, 13.0, 10.2), V(1.6, 14.0, 14.2), V(3.4, 17.0, 17.4), V(4.6, 21.2, 18.4), V(4.4, 25.4, 17.2), V(3.2, 29.0, 16.4)]


def o_michi(s, dirs, *oya):
    """尾の各節が世界で向く方向（s=-1 が右の尾）→ 節ごとの回転（Ugoki の書き方）。oya=親の回転を根元から"""
    R0 = np.eye(3)
    for a in oya:
        R0 = R0 @ euler((-a[0], a[1], a[2]))
    out = []
    for i, d in enumerate(dirs):
        a = norm((O_PTS[i + 1] - O_PTS[i]) * V(s, 1, 1))
        t = R0.T @ norm(V(d) * V(s, 1, 1))
        v, c = np.cross(a, t), float(a @ t)
        K = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
        Q = np.eye(3) + K + K @ K / max(.05, 1 + c)
        x, y, z = to_euler(Q)
        out.append((-x, y, z))
        R0 = R0 @ Q
    return out


def neko_clips():
    out = []
    L = dict(fa=(0, 0, 0), fb=(0, 0, 0), fc=(0, 0, 0), ha=(0, 0, 0), hb=(0, 0, 0), hc=(0, 0, 0))

    def ashi(c, t, ease='smooth', **k):
        for s in 'rl':
            for n, v in {**L, **k}.items():
                c.k(t, ease, **{f'{n}_{s}': (v[0], v[1] * (1 if s == 'r' else -1), v[2] * (1 if s == 'r' else -1))})
        return c

    def o(c, t, a, b=0, side=0, ease='smooth', n=5):
        """二本の尾を同じ形に。a=根元 b=先へ行くほどの曲がり"""
        for s, g in (('r', 1), ('l', -1)):
            for i in range(1, n + 1):
                c.k(t + .8 * (i - 1), ease, **{f'o_{s}_{i}': (a if i == 1 else b, g * side * (1 if i > 1 else .6), 0)})
        return c
    # 影から出て、伸びをする: 前へ伸び、あくび → 後ろへ伸び → ぶるっと振る
    c = Ugoki('kage_nekomata/okiru', 30, 'hold', (0, 4))
    c.k(0, body=(0, 0, 0), body_pos=(0, -5, 0), mune=(0, 0, 0), koshi=(0, 0, 0), neck=(20, 0, 0), head=(10, 0, 0), jaw=(0, 0, 0))
    ashi(c, 0, fa=(-40, 0, 0), fb=(30, 0, 0), ha=(-30, 0, 0), hb=(40, 0, 0), hc=(-20, 0, 0))
    c.k(8, 'inout_sine', body=(20, 0, 0), body_pos=(0, -4.6, 2), mune=(9, 0, 0), koshi=(-8, 0, 0), neck=(-36, 0, 0), head=(-14, 0, 0), jaw=(46, 0, 0))
    ashi(c, 8, 'inout_sine', fa=(-88, 0, -5), fb=(-12, 0, 0), fc=(24, 0, 0), ha=(-14, 0, 0), hb=(4, 0, 0), hc=(-4, 0, 0))
    c.k(13, 'inout_sine', body=(22, 0, 0), body_pos=(0, -5.0, 2.6), mune=(11, 0, 0), koshi=(-9, 0, 0), neck=(-42, 0, 0), head=(-18, 0, 0), jaw=(50, 0, 0))
    ashi(c, 13, 'inout_sine', fa=(-92, 0, -5), fb=(-14, 0, 0), fc=(28, 0, 0), ha=(-14, 0, 0), hb=(2, 0, 0), hc=(-4, 0, 0))
    c.k(20, 'inout_sine', body=(-10, 0, 0), body_pos=(0, -1.2, -4), mune=(-8, 0, 0), koshi=(14, 0, 0), neck=(-6, 0, 0), head=(2, 0, 0), jaw=(0, 0, 0))
    ashi(c, 20, 'inout_sine', fa=(26, 0, 0), fb=(-6, 0, 0), ha=(48, 0, 0), hb=(-22, 0, 0), hc=(20, 0, 0))
    c.k(24, 'inout_sine', body=(0, 0, 0), body_pos=(0, 0, 0), mune=(0, 0, 0), koshi=(0, 0, 0), neck=(0, 0, 0), head=(4, 0, 24))
    ashi(c, 24)
    c.k(25.2, head=(4, 0, -26)).k(26.4, head=(4, 0, 22)).k(27.6, head=(4, 0, -14)).k(30, head=(0, 0, 0), neck=(0, 0, 0))
    c.k(0, me_r_scl=(1, .1, 1), me_l_scl=(1, .1, 1)).k(5, me_r_scl=(1, .1, 1), me_l_scl=(1, .1, 1)).k(20, me_r_scl=(1, .15, 1), me_l_scl=(1, .15, 1)).k(24, me_r_scl=(1, 1, 1), me_l_scl=(1, 1, 1))
    for e, g in (('r', 1), ('l', -1)):
        c.k(0, **{f'mimi_{e}': (-30, 0, g * 20)}).k(13, **{f'mimi_{e}': (-34, 0, g * 24)}).k(22, **{f'mimi_{e}': (0, 0, 0)})
    o(c, 0, 40, 20), o(c, 9, -34, -10, 6), o(c, 20, 20, -8), o(c, 26, 0, 0)
    out.append(c)
    # 駆ける: 背を丸めて溜め、伸びきって跳ぶ
    c = Ugoki('kage_nekomata/hashiru', 9, 'loop', (2, 3))
    for s, d in (('r', 0.0), ('l', .09)):
        c.cyc(f'fa_{s}', [(0, 44, 0, 0), (.22, 20, 0, 0), (.5, -72, 0, 0), (.66, -58, 0, 0), (.84, 6, 0, 0)], d)
        c.cyc(f'fb_{s}', [(0, 10, 0, 0), (.22, -84, 0, 0), (.42, -16, 0, 0), (.66, 0, 0, 0), (.84, 0, 0, 0)], d)
        c.cyc(f'fc_{s}', [(0, 30, 0, 0), (.22, 60, 0, 0), (.5, -10, 0, 0), (.70, -20, 0, 0)], d)
        c.cyc(f'ha_{s}', [(0, -64, 0, 0), (.18, -36, 0, 0), (.45, 52, 0, 0), (.60, 44, 0, 0), (.82, -30, 0, 0)], d * .7)
        c.cyc(f'hb_{s}', [(0, 18, 0, 0), (.18, 4, 0, 0), (.45, -30, 0, 0), (.66, 44, 0, 0), (.86, 40, 0, 0)], d * .7)
        c.cyc(f'hc_{s}', [(0, -26, 0, 0), (.2, -4, 0, 0), (.45, 44, 0, 0), (.7, 10, 0, 0), (.86, -20, 0, 0)], d * .7)
    c.cyc('mune', [(0, 20, 0, 0), (.25, 2, 0, 0), (.5, -16, 0, 0), (.75, 2, 0, 0)])
    c.cyc('koshi', [(0, -24, 0, 0), (.25, -4, 0, 0), (.5, 16, 0, 0), (.75, 0, 0, 0)])
    c.cyc('body', [(0, 4, 0, 0), (.25, -8, 0, 0), (.5, 2, 0, 0), (.75, 9, 0, 0)])
    c.cyc('body_pos', [(0, 0, -1.6, 0), (.3, 0, 2.2, 0), (.5, 0, 2.4, 0), (.75, 0, -.8, 0)])
    c.cyc('neck', [(0, -6, 0, 0), (.25, 14, 0, 0), (.5, 22, 0, 0), (.75, 4, 0, 0)])
    c.cyc('head', [(0, -16, 0, 0), (.5, -8, 0, 0)])
    for s, g in (('r', 1), ('l', -1)):
        c.k(0, **{f'mimi_{s}': (-26, 0, g * 10)}).k(9, **{f'mimi_{s}': (-26, 0, g * 10)})
        for i in range(1, 6):
            c.wave(f'o_{s}_{i}', (13, 0, 0), 1, .12 * i + (.06 if g > 0 else 0), mid=(46 if i == 1 else 9, 0, 0))
    out.append(c)
    # 跳びかかる: 尻を振って狙い、伸びて、前足を開く
    c = Ugoki('kage_nekomata/tobu', 14, 'hold', (2, 2))
    c.k(0, body=(6, 0, 0), body_pos=(0, -5.4, 1), mune=(4, 0, 0), koshi=(-10, 6, 0), neck=(-8, 0, 0), head=(-2, 0, 0), jaw=(0, 0, 0)).k(1.6, koshi=(-10, -9, 0)).k(3.0, koshi=(-14, 9, 0), body=(6, 0, 0), body_pos=(0, -6.4, 2))
    for t in (0, 3.0):
        ashi(c, t, fa=(-34, 0, 0), fb=(-34, 0, 0), fc=(66, 0, 0), ha=(-54, 0, 0), hb=(56, 0, 0), hc=(-30, 0, 0))
    c.k(5.4, 'out_cubic', body=(-34, 0, 0), body_pos=(0, 0, 0), mune=(-14, 0, 0), koshi=(18, 0, 0), neck=(18, 0, 0), head=(4, 0, 0), jaw=(20, 0, 0))
    ashi(c, 5.4, 'out_cubic', fa=(-78, 0, 12), fb=(-12, 0, 0), fc=(-20, 0, 0), ha=(62, 0, 0), hb=(-36, 0, 0), hc=(44, 0, 0))
    c.k(10, body=(-18, 0, 0), mune=(-4, 0, 0), koshi=(-10, 0, 0), neck=(6, 0, 0), jaw=(34, 0, 0)).k(14, body=(-30, 0, 0), mune=(6, 0, 0), koshi=(-24, 0, 0), neck=(4, 0, 0), jaw=(30, 0, 0))
    ashi(c, 10, fa=(-104, 0, 22), fb=(-14, 0, 0), fc=(-34, 0, 0), ha=(-20, 0, 0), hb=(20, 0, 0), hc=(0, 0, 0))
    ashi(c, 14, fa=(-84, 0, 8), fb=(-30, 0, 0), fc=(0, 0, 0), ha=(-60, 0, 8), hb=(36, 0, 0), hc=(-20, 0, 0))
    o(c, 0, 50, 6, ease='smooth'), o(c, 5, 60, -4), o(c, 11, 10, -14)
    out.append(c)
    # 引っ掻く: 肩にしがみつき、左右の前足で交互に
    c = Ugoki('kage_nekomata/kaku', 10, 'loop', (2, 2))
    c.k(0, body=(-34, 0, 0), body_pos=(0, -3, 0), koshi=(-22, 0, 0), jaw=(30, 0, 0)).k(10, body=(-34, 0, 0), body_pos=(0, -3, 0), koshi=(-22, 0, 0), jaw=(30, 0, 0))
    for s, g, d in (('r', 1, 0.0), ('l', -1, .5)):
        c.cyc(f'fa_{s}', [(0, -146, 0, g * 26), (.14, -128, 0, g * 18), (.26, -52, 0, -g * 12), (.40, -46, 0, -g * 8), (.72, -96, 0, g * 14), (.9, -148, 0, g * 26)], d)
        c.cyc(f'fb_{s}', [(0, -36, 0, 0), (.14, -10, 0, 0), (.26, -20, 0, 0), (.6, -60, 0, 0)], d)
        c.cyc(f'fc_{s}', [(0, -40, 0, 0), (.18, 10, 0, 0), (.3, 50, 0, 0), (.7, 10, 0, 0)], d)
        for t in (0, 10):
            c.k(t, **{f'ha_{s}': (-58, 0, g * 14), f'hb_{s}': (34, 0, 0), f'hc_{s}': (-24, 0, 0), f'mimi_{s}': (-52, 0, g * 34)})
        for i in range(1, 6):
            c.wave(f'o_{s}_{i}', (16, 14 * g, 0), 2, .13 * i, mid=(8 if i == 1 else -8, 0, 0), n=6)
    c.cyc('mune', [(.2, 10, 16, 6), (.7, 10, -16, -6)])
    c.cyc('head', [(.2, 10, -12, -8), (.7, 10, 12, 8)])
    out.append(c)
    # 咥えて運ぶ: 頭を高く、尾を立てて、得意げな速足
    c = Ugoki('kage_nekomata/hakobu', 12, 'loop', (3, 3))
    for s, d in (('r', 0.0), ('l', .5)):
        c.cyc(f'fa_{s}', [(0, -34, 0, 0), (.5, 30, 0, 0), (.75, -14, 0, 0)], d)
        c.cyc(f'fb_{s}', [(0, 0, 0, 0), (.5, 4, 0, 0), (.74, -62, 0, 0)], d)
        c.cyc(f'fc_{s}', [(0, -4, 0, 0), (.5, -20, 0, 0), (.74, 50, 0, 0)], d)
        c.cyc(f'ha_{s}', [(0, -34, 0, 0), (.5, 28, 0, 0), (.75, -8, 0, 0)], d + .5)
        c.cyc(f'hb_{s}', [(0, 10, 0, 0), (.5, -14, 0, 0), (.74, 38, 0, 0)], d + .5)
        c.cyc(f'hc_{s}', [(0, 8, 0, 0), (.5, 16, 0, 0), (.74, -14, 0, 0)], d + .5)
        for i in range(1, 6):
            c.wave(f'o_{s}_{i}', (3, 8, 0), 1, .10 * i, mid=(-26 if i == 1 else -5 if i < 4 else 14, 0, 0))
    c.wave('body_pos', (0, .7, 0), 2, .1, n=6).wave('koshi', (0, 0, 5), 1, .0).wave('mune', (0, 0, -4), 1, .0)
    for t in (0, 12):
        c.k(t, neck=(-20, 0, 0), head=(12, 0, 0), jaw=(17, 0, 0))
    out.append(c)
    # 香箱を組む: 前足を畳み、喉を鳴らし、ゆっくり瞬く
    c = Ugoki('kage_nekomata/kutsurogu', 80, 'loop', (6, 4))
    for t in (0, 80):
        c.k(t, body=(0, 0, 0), body_pos=(0, -8.4, 0), koshi=(4, 0, 0))
        ashi(c, t, fa=(58, 0, 0), fb=(-146, 0, 0), fc=(8, 0, 0), ha=(-72, 0, -6), hb=(66, 0, 0), hc=(-84, 0, 0))
    for i in range(9):
        k = i % 2
        c.k(10 * i, 'inout_sine', mune_scl=(1 + .035 * k, 1 + .03 * k, 1), koshi_scl=(1 + .02 * k, 1 + .02 * k, 1))
    c.k(0, neck=(14, 0, 0), head=(4, 0, 0), jaw=(0, 0, 0)).k(30, 'inout_sine', neck=(20, 6, 0), head=(6, 0, 5)).k(44, neck=(20, 6, 0), head=(6, 0, 5)).k(52, 'out_cubic', neck=(6, -16, 0), head=(0, -14, -6)).k(66, neck=(8, -16, 0), head=(0, -12, -6)).k(80, 'inout_sine', neck=(14, 0, 0), head=(4, 0, 0))
    for s, g in (('r', 1), ('l', -1)):
        n = f'me_{s}_scl'
        c.k(0, **{n: (1, .7, 1)}).k(12, **{n: (1, .1, 1)}).k(46, **{n: (1, .1, 1)}).k(51, 'out_cubic', **{n: (1, 1.05, 1)}).k(70, **{n: (1, 1, 1)}).k(80, **{n: (1, .7, 1)})
        c.k(0, **{f'mimi_{s}': (0, 0, 0)}).k(48, **{f'mimi_{s}': (0, 0, 0)}).k(50, **{f'mimi_{s}': (-8, g * 22, g * 12 * (s == 'l'))}).k(53, **{f'mimi_{s}': (0, 0, 0)}).k(55, **{f'mimi_{s}': (-6, g * 18, 0)}).k(58, **{f'mimi_{s}': (0, 0, 0)}).k(80, **{f'mimi_{s}': (0, 0, 0)})
        # 尾は体に沿って前へ巻き、先だけがぱたりと動く
        for t, y, z in ((0, 0, 0), (20, 0, 0), (25, .5, .7), (29, 0, -.3), (40, 0, 0), (54, .5, .6), (58, 0, -.3), (68, 0, 0), (80, 0, 0)):
            q = o_michi(-g, [(.6, -.75, .5), (1, -.32, -.1), (.35, 0, -1), (-.12, .02 + y * .3, -1), (-.5 + z, .05 + y, -.8)], (0, 0, 0), (4, 0, 0))
            for i, a in enumerate(q, 1):
                c.k(t + (3 if g > 0 and 0 < t < 80 else 0), **{f'o_{s}_{i}': a})
    out.append(c)
    # 座って顔を洗う
    c = Ugoki('kage_nekomata/arau', 44, 'loop', (6, 4))
    for t in (0, 44):
        c.k(t, body=(-44, 0, 0), body_pos=(0, -4.4, 1), koshi=(-16, 0, 0), mune=(6, 0, 0), jaw=(0, 0, 0))
        ashi(c, t, fa=(38, 0, 0), fb=(0, 0, 0), fc=(6, 0, 0), ha=(-24, 0, -8), hb=(76, 0, 0), hc=(-10, 0, 0))
    for i, u in enumerate((3, 8, 13, 18)):        # 前足を舐める
        c.k(u, neck=(44, 0, 0), head=(16, -8, 0), jaw=(16 * (i % 2), 0, 0), fa_r=(-52, 0, -10), fb_r=(-82 - 14 * (i % 2), 0, 0), fc_r=(40, 0, 0))
    for i, u in enumerate((23, 26.5, 30, 33.5, 37)):   # 耳の後ろから顔を撫でる
        q = i % 2
        c.k(u, neck=(34, 0, 14), head=(20 - 12 * q, 10, 16 - 8 * q), jaw=(0, 0, 0), fa_r=(-86 + 34 * q, 0, -14), fb_r=(-86 + 10 * q, 0, 0), fc_r=(60, 0, 0), mimi_r=(-34 * (1 - q), 0, 20 * (1 - q)))
    c.k(0, neck=(38, 0, 0), head=(6, 0, 0)).k(44, neck=(38, 0, 0), head=(6, 0, 0))
    for s, g in (('r', 1), ('l', -1)):
        n = f'me_{s}_scl'
        c.k(0, **{n: (1, .6, 1)}).k(5, **{n: (1, .15, 1)}).k(38, **{n: (1, .1, 1)}).k(44, **{n: (1, .6, 1)})
        for t, y, z in ((0, 0, 0), (12, 0, 0), (17, .5, .6), (21, 0, -.3), (30, 0, 0), (44, 0, 0)):
            q = o_michi(-g, [(.7, -.35, .5), (1, -.10, .1), (.45, 0, -1), (0, .02 + y * .3, -1), (-.6 + z, .05 + y, -.7)], (-44, 0, 0), (-16, 0, 0))
            for i, a in enumerate(q, 1):
                c.k(t + (3 if g > 0 and 0 < t < 44 else 0), **{f'o_{s}_{i}': a})
    out.append(c)
    return out


# ================================================================ 絵巻の紙と、版画の月
def rgbs(h):
    return np.array([h >> 16 & 255, h >> 8 & 255, h & 255], float)


def shima(v, stops):
    """値 v(0..1) を色の段へ"""
    ks = np.array([k for k, _ in stops], float)
    cs = np.array([rgbs(c) for _, c in stops])
    return np.stack([np.interp(v, ks, cs[:, i]) for i in range(3)], -1)


def kami_e():
    """百鬼夜行の道になる絵巻。幅 160px = 10 ブロック、長さ 640px = 40 ブロックで繰り返す"""
    w, h = 160, 640
    y, x = np.mgrid[0:h, 0:w].astype(float)
    a = y / h * 2 * math.pi
    P3 = np.stack([x * .05, np.cos(a) * 5.1, np.sin(a) * 5.1], -1)      # 縦に継ぎ目のない雑音
    n, fine = fbm(P3, 3, 3), noise(np.stack([x * .5, np.cos(a) * 60, np.sin(a) * 60], -1), 1, 5)
    im = shima(.62 + (n - .5) * .5 + (fine - .5) * .16, [(0, 0xB39A70), (.4, 0xD6C196), (.7, 0xEBDDB8), (1, 0xF8EED2)])
    sx = np.abs(x + .5 - w / 2)
    # 金の霞: 両側から棚引く雲形
    for i, (cy, side, ln) in enumerate(((40, 1, 62), (130, -1, 56), (215, 1, 48), (300, -1, 66), (385, 1, 58), (470, -1, 50), (560, 1, 60))):
        for k in range(3):
            yy = np.abs(((y - (cy + k * 15) + h / 2) % h) - h / 2)
            lx = (w - x if side > 0 else x)
            m = (lx < ln - k * 14 + 10 * (k == 1)) & (yy < 7.5)
            e = lx - (ln - k * 14 + 10 * (k == 1) - 7)
            m &= ~((e > 0) & (e ** 2 + yy ** 2 > 56))
            d = noise(np.stack([x * .8, y * .8, x * 0], -1), 1, 20 + i)
            im[m] = shima((.55 + (d - .5) * .7)[m], [(0, 0xA8742A), (.5, 0xCE9A3E), (1, 0xF2D084)])
            im[m & (yy > 6.3)] = rgbs(0x8A5A22)
    # 薄墨の渦と草: 道の地模様
    r = np.random.default_rng(4)
    pil = Image.fromarray(np.clip(im, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(pil)
    for _ in range(26):
        cx, cy, s = r.uniform(24, w - 24), r.uniform(0, h), r.uniform(4, 9)
        pts = [(cx + s * (1 - t) * math.cos(t * 9), cy + s * .55 * (1 - t) * math.sin(t * 9)) for t in np.linspace(0, .9, 18)]
        for o in (-h, 0, h):
            d.line([(px, py + o) for px, py in pts], fill=(150, 134, 112), width=1)
            d.line([(cx + s, cy + o), (cx + s + r.uniform(8, 22), cy + o + 1)], fill=(150, 134, 112), width=1)
    im = np.asarray(pil).astype(float)
    # 錦の縁
    e = sx > w / 2 - 11
    im[e] = rgbs(0x16244E)
    u, v = (x % 10) - 4.5, (y % 10) - 4.5
    im[e & (np.abs(np.abs(u) + np.abs(v) - 3.6) < .8)] = rgbs(0xC4963C)
    im[e & (np.abs(u) + np.abs(v) < 1.4)] = rgbs(0xB23A22)
    for k, c in ((11, 0xC4963C), (12, 0x7A5020), (1, 0xC4963C)):
        im[(sx > w / 2 - k - .6) & (sx < w / 2 - k + .6)] = rgbs(c)
    # 朱の印
    for cy in (90, 350, 520):
        s = moji('百鬼夜行'[0:2] if cy != 350 else '夜行', 11, 22, 1.0)
        x0, y0 = w - 32, cy
        im[y0 - 2:y0 + 24, x0 - 2:x0 + 13] = rgbs(0xB2301E)
        im[y0:y0 + 22, x0:x0 + 11][s] = rgbs(0xF4E6C4)
    e_save('hyakki_kami', im)


def tsuki_e():
    """朱の刷りの満月。ばれんの木目と、横切る墨の雲"""
    n = 256
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    r = np.hypot(x, y)
    g = noise(np.stack([x * 3 + .4 * np.sin(y * 5), y * 26, x * 0], -1), 1, 3)
    blot = fbm(np.stack([x * 2.6, y * 2.6, x * 0], -1), 3, 8)
    v = .60 + (g - .5) * .24 + (blot - .5) * .42 - .20 * y - .30 * smoothstep(.80, 1.0, r)
    im = shima(v, [(0, 0x5C0E16), (.3, 0x96201A), (.55, 0xCE3A20), (.78, 0xEE6A38), (1, 0xFFA860)])
    # 月の海は大きな染み
    sea = fbm(np.stack([x * 1.7 + 4, y * 1.7, x * 0], -1), 2, 31)
    im[(sea > .54) & (r < .86)] *= .84
    edge = .975 + .006 * np.sin(np.arctan2(y, x) * 7)
    al = (r < edge) * 255.0
    im[(r > edge - .025)] *= .60
    # すやり霞: 端の丸い墨の帯が月を横切る
    for cy, x0, x1, hh in ((.30, -1.1, .34, .050), (.41, -1.1, .05, .042), (.52, -.35, 1.1, .055), (.64, .10, 1.1, .040), (-.46, .30, 1.1, .036)):
        q = np.hypot(np.maximum(np.maximum(x0 - x, x - x1), 0), y - cy)
        im[q < hh] = rgbs(0x2A1428)
        im[(q < hh) & (q > hh - .016)] = rgbs(0x6A2A34)
    e_save('hyakki_tsuki', im, al)


def e_save(name, im, a=None):
    im = np.clip(im, 0, 255)
    out = np.dstack([im, np.full(im.shape[:2], 255.0) if a is None else a]).astype(np.uint8)
    p = os.path.join(ASSETS, f'textures/jutsu/{name}.png')
    Image.fromarray(out).save(p, optimize=True)
    print('[絵]', name, out.shape)


# ================================================================ 書き出し
YOUKAI = {'kozou': (kozou, kozou_clips), 'kasa': (kasa, kasa_clips), 'chouchin': (chouchin, chouchin_clips), 'musha': (musha, musha_clips), 'ushioni': (ushioni, ushioni_clips),
          'biwa': (biwa, biwa_clips), 'taiko': (taiko, taiko_clips), 'wa': (wa, wa_clips), 'zouri': (zouri, lambda: ko_clips('zouri')), 'tokkuri': (tokkuri, lambda: ko_clips('tokkuri')),
          'nyuudou': (nyuudou, nyuudou_clips), 'iwato': (iwato, iwato_clips), 'ago': (ago, ago_clips), 'neko': (neko, neko_clips)}


def view(name, out, quick):
    os.makedirs(out, exist_ok=True)
    build, clips = YOUKAI[name]
    m = build()
    m.finish(verbose=False)
    me_ = R.Mesh(m)
    lo, hi = R.bounds(me_)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .80
    ims = [R.render([(me_,)], R.Cam(y, p, d, c, 34), (560, 620)) for y, p in ((28, 6), (92, 4), (200, 10))]
    ims.append(R.render([(me_,)], R.Cam(12, 2, d * .5, V(0, lo[1] + (hi[1] - lo[1]) * .66, 0), 34), (560, 620), ground=False))
    rows = [R.grid(ims, 4, f'{out}/{name}.png')]
    print(name, '面', m.count(), lo.round(1), hi.round(1))
    if quick:
        return
    cl = []
    for k in clips():
        js = k.clip()
        n = 8
        lp = js.to_json()['loop'] == 'loop'
        ts = [js.length * i / (n if lp else n - 1) for i in range(n)]
        me2, ps, _ = R._frames(me_, js, ts)
        cl += [R.label(R.render([(me2, p)], R.Cam(48, 6, d * 1.1, c, 34), (280, 330)), f'{k.path.split("/")[-1]} {t:.1f}') for t, p in zip(ts, ps)]
    R.grid(cl, 8, f'{out}/{name}_ugoki.png')


def obi_e():
    """影喰いの舌の道: 長い刷毛目の墨。縁は刷毛が割れて途切れ、芯に藍がにじむ"""
    from PIL import Image
    H, W = 256, 64
    y, x = np.mgrid[0:H, 0:W].astype(float)
    u = x / (W - 1) * 2 - 1
    ph = y / H * 2 * np.pi
    P = np.stack([np.cos(ph) * 3, np.sin(ph) * 3, x * .55], -1)          # 縦に継ぎ目なく流れる
    n1, n2 = noise(P * V(1, 1, 1.0), 1, 61), noise(P * V(2.2, 2.2, .5) + 9, 1, 62)
    a = np.abs(u) < .80 + .20 * (n1 - .3) * 1.2
    a &= ~((np.abs(u) > .62) & (n1 > .62))
    rgb = np.zeros((H, W, 3))
    rgb[:] = (9, 8, 14)
    rgb[n1 > .58] = (20, 19, 32)
    rgb[(n1 < .30) & (n2 > .5)] = (26, 32, 66)
    rgb[np.abs(u) > .74] = (4, 3, 8)
    out = np.dstack([rgb, np.where(a, 255, 0)]).astype('uint8')
    Image.fromarray(out, 'RGBA').save('src/main/resources/assets/ninkai/textures/jutsu/kagegui_obi.png')


def iro_e():
    """喉の色見本。左から: 影 墨 歯茎 緋 緋の陰 深い緋 奥 闇"""
    from PIL import Image
    c = [(5, 4, 9), (16, 14, 26), (226, 84, 76), (150, 26, 42), (104, 14, 32), (66, 8, 24), (34, 5, 16), (8, 2, 8)]
    im = Image.new('RGBA', (32, 4))
    for i, q in enumerate(c):
        for x in range(4):
            for y in range(4):
                im.putpixel((i * 4 + x, y), (*q, 255))
    im.save('src/main/resources/assets/ninkai/textures/jutsu/kagegui_iro.png')


E = {'iro': iro_e, 'kami': kami_e, 'tsuki': tsuki_e, 'obi': obi_e}


def main(a):
    quick = '--quick' in a
    a = [x for x in a if x != '--quick']
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or [*YOUKAI, *E]:
        if n in E:
            if not out:
                E[n]()
            continue
        if out:
            view(n, out, quick)
            continue
        build, clips = YOUKAI[n]
        build().save()
        for c in clips():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
