"""火遁の追加の術の、専用の模型。どれも固有の色で描く（FxModel.plain）。

    tools/dev/heavy.sh python3 tools/nk/content/fx_katon_plus.py [名前…] [--view 出力先]

sanjaku_zutsu   三尺玉の打ち上げ筒。十二枚の厚板を鉄の箍で締めた大筒。原点は底の中心の地面、正面 -Z に火口。
sanjakudama     三尺玉。紙を貼り重ね、麻縄を掛け、竜頭と二つの曲導（昇り小花）を付けた玉。原点は中心。
hyoushigi       拍子木の片方。原点は握り、+Y へ伸びる。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from PIL import Image, ImageDraw, ImageFont

from nk import ASSETS
from nk import paint as P
from nk import render as R
from nk.content.fx_beasts import Moves
from nk.mathx import fbm, smoothstep
from nk.model import Model, V
from nk.paint import L, gold, layer, paper, rope, steel, wood

FUDE = os.path.join(ASSETS, 'font/fude.ttf')
KIRI = (0x1E120D, 0x5E3B24, 0xA9794A)       # 使い込んだ桐
KIRI_D = (0x120B0A, 0x3A2419, 0x7A5233)
KURO = (0x0C0A0E, 0x24202A, 0x6A6476)       # 鍛えた鉄
ASA = (0x5A4326, 0xB08F58, 0xE8CF98)        # 麻縄
KAMI = (0x7C5A34, 0xC79C62, 0xEBCB92)       # 玉貼りの晒し紙
SHIRO = (0xA89C84, 0xE9DEC4, 0xFBF6E8)
SHU = (0x7A1E1C, 0xC23A2C, 0xE8705A)


def glyphs(text, size=96, font=FUDE):
    """縦書きの字を 0..1 の濃さの絵にする"""
    f = ImageFont.truetype(font, size)
    im = Image.new('L', (size + 16, (size + 4) * len(text) + 12), 0)
    d = ImageDraw.Draw(im)
    for i, ch in enumerate(text):
        d.text((8 + size / 2, 6 + (size + 4) * i + size / 2), ch, 255, font=f, anchor='mm')
    return np.asarray(im, float) / 255


@layer
def moji(c, text, box, color, uv=None):
    """面に字を書く。box=(左, 上, 右, 下)。uv(c)→(横, 縦) を省くと正面(-Z)から見た x y"""
    g = glyphs(text)
    x, y = uv(c) if uv else (-c.P[..., 0], -c.P[..., 1])
    a = (x - box[0]) / (box[2] - box[0])
    b = (y - box[1]) / (box[3] - box[1])
    m = (a >= 0) & (a < 1) & (b >= 0) & (b < 1)
    i, j = np.clip((b * g.shape[0]).astype(int), 0, g.shape[0] - 1), np.clip((a * g.shape[1]).astype(int), 0, g.shape[1] - 1)
    m &= g[i, j] > .5
    if m.any():
        c.fill(color, m, .42 + (fbm(c.P, 1.2, 5, 2) - .5) * .3)


@layer
def soot(c, y0, y1, amount=.5):
    """口に近いほど煤で黒い"""
    k = smoothstep(y0, y1, c.P[..., 1]) * (.75 + .5 * (fbm(c.P, .5, 9, 3) - .5))
    c.tone -= amount * k


@layer
def boards(c, n, d=.30):
    """縦の板目の継ぎ。角度で割る"""
    a = (np.arctan2(c.P[..., 0], -c.P[..., 2]) / (2 * math.pi) * n) % 1
    r = np.hypot(c.P[..., 0], c.P[..., 2])
    w = .5 / np.maximum(2 * math.pi * r / n * c.dens, 1e-3) * 1.6
    c.tone[(a < w)] -= d
    c.tone[(a > 1 - w)] += d * .5


def ring_grid(prof, a0, a1, segs):
    """prof=[(半径, 高さ)…]。角度0=正面(-Z)、右(-X)回り"""
    return np.array([[(-r * math.sin(a), y, -r * math.cos(a)) for a in np.radians(np.linspace(a0, a1, segs + 1))] for r, y in prof])


YS = (4.5, 13.0, 23.0, 34.0, 45.5, 57.8)      # 箍の高さ。口の箍だけ真鍮


def sanjaku_zutsu():
    m = Model('jutsu/sanjaku_zutsu', density=3, seed=303, max_size=1024)
    N, H, OUT, IN = 12, 60.0, 18.6, 16.0
    root = m.bone('root', None, (0, 0, 0))
    out_ = wood(KIRI, 'y', .46, grain=1.2) + boards(24) + soot(40, 62, .34)
    top_ = wood(KIRI_D, 'y', .40) + soot(0, 1, .12)
    in_ = wood(KIRI_D, 'y', .22) + boards(24, .2) + soot(-30, 60, .14)
    for i in range(N):
        a0, a1 = i * 30, i * 30 + 30
        mid = math.radians(i * 30 + 15)
        b = m.bone(f'ita{i}', 'root', (-OUT * math.sin(mid), 0, -OUT * math.cos(mid)), rot=(0, -math.degrees(mid) * 0, 0))
        # 裾がわずかに広く、腹が締まり、口が開く
        prof = [(OUT + .7, H), (OUT + .1, H - 6), (OUT - .3, 40), (OUT, 18), (OUT + 1.1, 0), (OUT + 1.2, -8)]
        b.surface(ring_grid(prof, a0, a1, 2), out_, two_sided=False, smooth=False, name='ita')
        b.surface(ring_grid([(IN, -8), (IN, 26), (IN, H)], a0, a1, 2), in_, two_sided=False, smooth=False, name='uchi')
        b.surface(ring_grid([(IN, H), (OUT + .7, H)], a0, a1, 2), top_, two_sided=False, smooth=False, name='kuchi')
        for a, flip in ((a0, 0), (a1, 1)):           # 板の横の面。ばらけた時に見える
            q = math.radians(a)
            g = np.array([[(-r * math.sin(q), y, -r * math.cos(q)) for r in ((IN, OUT) if flip else (OUT, IN))] for y in (H, 18, -8)])
            b.surface(g, top_, two_sided=False, smooth=False, name='yoko')
    # 箍: 鍛えた鉄の帯に、頭の丸い鋲。口の箍だけ真鍮
    ys = YS
    for j, y in enumerate(ys):
        b = m.bone(f'taga{j}', 'root', (0, y, 0))
        r = np.interp(y, [0, 18, 40, 54, 60], [OUT + 1.1, OUT, OUT - .3, OUT + .1, OUT + .7]) + .1
        top = j == len(ys) - 1
        h = 2.6 if top else 2.0
        mat = steel(KURO, angle=0, bands=.8, tone=.50, seed=j) if not top else gold(tone=.46, bands=.8)
        b.surface(ring_grid([(r, y + h), (r + .9, y + h - .3), (r + .9, y - h + .3), (r, y - h)], 0, 360, 24), mat, two_sided=False, smooth=False, name='taga')
        for k in range(24):
            q = math.radians(k * 15 + 7.5)
            c = V(-(r + 1.0) * math.sin(q), y, -(r + 1.0) * math.cos(q))
            b.cbox(tuple(c), (1.1, 1.1, 1.1), steel(KURO, tone=.62) if not top else gold(tone=.62), rot=(0, math.degrees(q), 0), pivot=tuple(c), density=2, name='byou')
    # 注連縄: 太く撚った縄と紙垂
    s = m.bone('nawa', 'root', (0, 51.0, 0))
    q = np.linspace(0, 2 * math.pi, 49)
    for ph in (0, 1):
        pts = [((OUT + 1.6 + .75 * math.cos(t * 16 + ph * math.pi)) * -math.sin(t), 51.0 + .95 * math.sin(t * 16 + ph * math.pi), (OUT + 1.6 + .75 * math.cos(t * 16 + ph * math.pi)) * -math.cos(t)) for t in np.linspace(0, 2 * math.pi, 129)]
        s.tube(pts, [1.15] * 2, rope(ASA, 1.6, .54, seed=ph), segs=5, n=128, density=2, cap=False, name='nawa')
    del q
    for k in range(8):
        a = k * 45 + 22.5
        q = math.radians(a)
        o, t, u = V(-math.sin(q), 0, -math.cos(q)) * (OUT + 2.5), V(-math.cos(q), 0, math.sin(q)), V(0, -1, 0)
        o = o + V(0, 50.1, 0)
        prev = 'nawa'
        for i in range(3):                          # 稲妻に折った紙
            p = o + u * (2.7 * i) + t * (.9 * (i % 2 * 2 - 1) if i else 0)
            h = m.bone(f'shide{k}_{i}', prev, tuple(p), dyn=dict(stiff=.16, damp=.86, grav=.5, drag=1.2, limit=[60, 20, 40]))
            w = 1.35
            h.surface(np.array([[p - t * w, p + t * w], [p - t * w + u * 3.0 + t * .4, p + t * w + u * 3.0 + t * .4]]), paper(SHIRO, .62), two_sided=True, smooth=False, density=3, name='shide')
            prev = h.name
    # 正面の札「三尺玉」と、火口の真鍮の口
    f = m.bone('fuda', 'root', (0, 38, -OUT - 1.0))
    f.box((-5.4, 9.4, -OUT - 2.4), (5.4, 38.0, -OUT - .9), wood((0x4A2C18, 0xA87848, 0xE4BC84), 'y', .60) + moji('三尺玉', (-4.7, -36.6, 4.7, -11.0), (0x100C10, 0x1E1820, 0x4A424E)).on(P.faces('n')), density=5, name='fuda')
    f.box((-6.0, 37.2, -OUT - 2.7), (6.0, 39.2, -OUT - .8), P.lacquer(SHU, .5), density=4, name='fuda_ue')
    f.box((-6.0, 8.2, -OUT - 2.7), (6.0, 10.0, -OUT - .8), P.lacquer(SHU, .5), density=4, name='fuda_shita')
    root.tube([(0, 2.2, -OUT - .6), (0, 2.2, -OUT - 3.6)], [1.7, 2.2], gold(tone=.5), segs=10, n=1, density=4, cap=False, two_sided=True, name='higuchi')
    # 根を押さえる楔の杭と、斜めに張った控え縄
    for k in range(6):
        q = math.radians(k * 60 + 30)
        e, t = V(-math.sin(q), 0, -math.cos(q)), V(-math.cos(q), 0, math.sin(q))
        root.tube([tuple(e * (OUT + 7.4) + V(0, -4, 0)), tuple(e * (OUT + 6.0) + V(0, 6.0, 0))], [1.5, 1.7], wood(KIRI_D, 'y', .5), segs=6, n=1, density=2, name='kui')
        root.tube([tuple(e * (OUT + 6.2) + V(0, 4.6, 0)), tuple(e * (OUT + 1.4) + V(0, 13.5, 0))], [.55, .55], rope(ASA, 1.2, .5), segs=5, n=1, density=2, cap=False, name='hikae')
    m.locator('kuchi', 'root', (0, H, 0))
    m.locator('higuchi', 'root', (0, 2.2, -OUT - 3.6))
    return m


def zutsu_moves():
    """chiru: 撃ち終えた筒。口の箍が弾け、残りの箍が順に滑り落ち、板が花のように開いて倒れる"""
    m = Moves('sanjaku_zutsu/chiru', 46, 'hold')
    for j, y in enumerate(YS):
        t0 = 2 + (5 - j) * 2.4
        m.k(0, **{f'taga{j}_pos': (0, 0, 0)}, **{f'taga{j}': (0, 0, 0)})
        m.k(t0, 'linear', **{f'taga{j}_pos': (0, 0, 0)}, **{f'taga{j}': (0, 0, 0)})
        m.k(t0 + 2, 'out_quad', **{f'taga{j}_pos': (0, 1.6 if j == 5 else 0, 0)}, **{f'taga{j}': (5 - j * 2, 10, 3)})
        f = 3 + (y / 9.8) ** .5 * 3
        m.k(t0 + f, 'in_quad', **{f'taga{j}_pos': (0, -y + 1.6 + j * .2, 0)}, **{f'taga{j}': (2, 26 + 12 * j, -2)})
        m.k(t0 + f + 2, 'out_quad', **{f'taga{j}_pos': (0, -y + 3.4 + j * .2, 0)}, **{f'taga{j}': (-3, 30 + 12 * j, 3)})
        m.k(t0 + f + 4, 'in_quad', **{f'taga{j}_pos': (0, -y + 1.6 + j * .2, 0)}, **{f'taga{j}': (0, 32 + 12 * j, 0)})
    rng = np.random.default_rng(5)
    for i in range(12):
        q = math.radians(i * 30 + 15)
        # 術者は正面(-Z)に立つ。正面の板は向こうへ、その隣は真横へ倒し、頭上へ落とさない
        far = min(i, 11 - i)
        a = q if far > 2 else math.radians({0: 160, 1: 98, 2: 92}[far]) * (1 if i < 6 else -1)
        ax = V(-math.cos(a), 0, math.sin(a))                # 外へ倒す軸
        t0 = 15 + rng.uniform(0, 5) + (i % 3) * 1.4 + (6 if far == 0 else 0)
        lean = lambda d: tuple(ax * d * 1.0)
        m.k(0, **{f'ita{i}': (0, 0, 0)}).k(t0, 'linear', **{f'ita{i}': (0, 0, 0)})
        m.k(t0 + 4, 'in_quad', **{f'ita{i}': lean(9)})
        m.k(t0 + 12, 'in_quad', **{f'ita{i}': lean(88)})
        m.k(t0 + 14, 'out_quad', **{f'ita{i}': lean(80)})
        m.k(t0 + 16, 'in_quad', **{f'ita{i}': lean(89)})
    m.k(0, nawa_pos=(0, 0, 0)).k(14, 'linear', nawa_pos=(0, 0, 0)).k(23, 'in_quad', nawa_pos=(0, -49, 0)).k(46, 'linear', nawa_pos=(0, -49, 0))
    m.k(0, fuda_pos=(0, 0, 0), fuda=(0, 0, 0)).k(9, 'linear', fuda_pos=(0, 0, 0), fuda=(0, 0, 0)).k(16, 'in_quad', fuda_pos=(0, -34, -9), fuda=(-80, 0, 14)).k(46, 'linear', fuda_pos=(0, -34, -9), fuda=(-80, 0, 14))
    return [m]


@layer
def tamahari(c):
    """玉貼り: 向きの違う紙の帯が幾重にも重なり、継ぎ目に糊の影"""
    p = c.P / np.linalg.norm(c.P, axis=-1, keepdims=True)
    top = np.full(c.tone.shape, 0.0)
    rng = np.random.default_rng(12)
    for i in range(26):
        n = rng.normal(size=3)
        n /= np.linalg.norm(n)
        off = rng.uniform(-.55, .55)
        d = np.abs(p @ n - off)
        w = rng.uniform(.10, .16)
        tone = rng.uniform(-.10, .10)
        inside = d < w
        top = np.where(inside, tone, top)
        edge = inside & (d > w - .018)
        c.tone[edge] -= .10
        c.tone[(d > w) & (d < w + .02)] -= .07
    c.tone += top + (fbm(c.P, 1.4, 3, 3) - .5) * .16


def sanjakudama():
    m = Model('jutsu/sanjakudama', density=4, seed=310, max_size=1024)
    b = m.bone('tama', None, (0, 0, 0))
    RR = 16.0
    body = paper(KAMI, .50) + tamahari() + moji('大', (-7.6, -8.6, 7.6, 7.8), SHU)
    prof = [(max(.02, RR * math.sin(math.radians(t))), RR * math.cos(math.radians(t))) for t in np.linspace(0, 180, 17)]
    b.lathe(prof, body, segs=28, smooth=True, density=4, name='tama')
    # 麻縄: 経に四筋、緯に一筋
    for k in range(4):
        a = math.radians(k * 45 + 22.5)
        pts = [((RR + .35) * math.sin(t) * math.sin(a), (RR + .35) * math.cos(t), (RR + .35) * math.sin(t) * math.cos(a)) for t in np.linspace(0, 2 * math.pi, 41)]
        b.tube(pts, [.62, .62], rope(ASA, 1.0, .5, seed=k), segs=5, n=40, density=2, cap=False, name='nawa')
    pts = [(-(RR + .45) * math.sin(t), 0, -(RR + .45) * math.cos(t)) for t in np.linspace(0, 2 * math.pi, 41)]
    b.tube([(x, y - 9.8, z * .80) if False else (x * .80, y - 9.8, z * .80) for x, y, z in pts], [.7, .7], rope(ASA, 1.0, .5), segs=5, n=40, density=2, cap=False, name='nawa')
    b.tube([(x * .80, y + 9.8, z * .80) for x, y, z in pts], [.7, .7], rope(ASA, 1.0, .5), segs=5, n=40, density=2, cap=False, name='nawa')
    # 竜頭: 吊るための縄の輪
    b.tube([(-1.6, 15.2, 0), (-3.6, 19.6, 0), (0, 23.2, 0), (3.6, 19.6, 0), (1.6, 15.2, 0)], [1.15, 1.0, 1.0, 1.0, 1.15], rope(ASA, 1.6, .56), segs=6, n=16, density=3, name='ryuuzu')
    b.torus((0, 16.2, 0), 3.0, 1.0, rope(ASA, 1.4, .5), segs=12, ring=5, axis='y', density=3, name='ryuuzu_ne')
    # 曲導: 昇りながら開く小玉
    for s in (1, -1):
        c = V(s * (RR + 3.6), -5.0, 0)
        e = m.bone('kyoku_r' if s < 0 else 'kyoku_l', 'tama', tuple(c))
        pr = [(max(.02, 4.2 * math.sin(math.radians(t))), 4.2 * math.cos(math.radians(t))) for t in np.linspace(0, 180, 9)]
        e.lathe(pr, paper(SHU, .5) + P.hem(delta=.0), center=tuple(c), segs=12, smooth=True, density=3, name='kyoku')
        e.torus(tuple(c), 4.2, .5, rope(ASA, 1, .5), segs=12, ring=4, axis='y', density=2, name='kyoku_nawa')
    # 底の親導
    b.lathe([(2.6, -15.2), (2.2, -18.8), (1.6, -18.9)], gold(tone=.45), segs=10, density=3, name='oyamichi')
    m.locator('shiri', 'tama', (0, -18.9, 0))
    return m


def hyoushigi():
    m = Model('jutsu/hyoushigi', density=5, seed=320, max_size=256)
    b = m.bone('gi', None, (0, 0, 0))
    b.box((-1.05, -2.2, -1.05), (1.05, 10.4, 1.05), wood((0x5A2E16, 0xB06A34, 0xE8B070), 'y', .56) + P.hem(delta=.10, sides='tb'), density=5, name='gi')
    b.box((-1.15, -1.0, -1.15), (1.15, -.2, 1.15), rope('shu', .8, .5), density=5, name='himo')
    return m


MODELS = dict(sanjaku_zutsu=(sanjaku_zutsu, zutsu_moves), sanjakudama=(sanjakudama, list), hyoushigi=(hyoushigi, list))


def view(name, out):
    build, clips = MODELS[name]
    m = build()
    m.finish()
    print(name, m.count())
    os.makedirs(out, exist_ok=True)
    me = R.Mesh(m)
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .80
    R.grid([R.render([(me,)], R.Cam(y, p, d, c, 34), (560, 460), ground=False) for y, p in ((10, 8), (55, 24), (190, 50))], 3, f'{out}/{name}_turn.png')
    for k in clips():
        js = k.clip()
        ts = [js.length * i / 7 for i in range(8)]
        me2, ps, _ = R._frames(R.Mesh(m), js, ts)
        R.grid([R.label(R.render([(me2, p)], R.Cam(30, 22, d * 1.5, c, 34), (440, 330), ground=False), f't={t:.1f}') for t, p in zip(ts, ps)], 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')


def main(a):
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or list(MODELS):
        if out:
            view(n, out)
            continue
        MODELS[n][0]().save()
        for c in MODELS[n][1]():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
