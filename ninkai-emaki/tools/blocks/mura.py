"""村の道具。地蔵・道祖神・道標、軒に吊るす干し物、俵、臼と杵、蓑と笠、背負い籠、梅干しの笊、農具、桶と水甕、稲架、苗と稲穂、水車。"""
import numpy as np

from art.form import *  # noqa: F403
from art.gen import Y as TURN
from art.gen import v
from art.mat import *  # noqa: F403
from art.model import _path
from art.tex import Tex
from blocks.akari import item, moji, show, stamp

P = 'ninkai:block/mura/'
A = 'ninkai:block/akari/'
S = 'ninkai:block/yashiro/'
TAU = 2 * np.pi
KAKI = (0x6E2A12, 0xC4602A, 0xF0A45E)
TAKE = (0x6A5A2E, 0xB29A54, 0xE0CC88)
TX = dict(s=S + 'koma', d=S + 'hori', t=A + 'mikage', o=A + 'mikage_koke', n=S + 'nawa', r=S + 'wara', p=S + 'shide', e=S + 'keyaki', y=S + 'keyaki_y', w=A + 'ki', x=A + 'ki_y',
          c=P + 'yodare', b=P + 'take', k=P + 'komo', a=P + 'sandawara', h=P + 'daikon', H=P + 'daikon_ha', K=P + 'kaki', T=P + 'tougarashi', M=P + 'morokoshi', g=P + 'amigasa', m=P + 'mino', z=P + 'kago', q=P + 'mochi',
          u=P + 'ume', i=P + 'mizu', j=P + 'kame', f=P + 'tetsu', N=P + 'nae', I=P + 'inaho', D=P + 'doro')


def mesh(particle, keys, **tx):
    return Mesh({**{k: TX[k] for k in keys}, **tx, 'particle': particle}, render='cutout')


# ---- 絵 --------------------------------------------------------------------------
def blades(name, base, n, h0, h1, lean, ears=None, seed=0, w=32, h=32):
    """根元から立つ細い葉の束。ears=穂の色"""
    t = Tex(w, h, base, seed=seed, tone=.5, wrap=False, steps=14)
    t.a[:] = 0
    r = np.random.default_rng(seed)
    for i in range(n):
        x0, L, k = w / 2 + r.normal(0, 1.6), r.uniform(h0, h1), r.uniform(-lean, lean)
        sh = r.uniform(-.13, .15)
        for s in np.linspace(0, 1, int(L * 1.6)):
            x, y = x0 + k * L * s ** 1.8, h - 1 - L * s + abs(k) * L * .22 * s ** 3
            wd = 1.0 if s < .55 else .5
            for dx in np.arange(0, wd + .1, 1):
                X, Y = int(round(x + dx)), int(round(y))
                if 0 <= X < w and 0 <= Y < h:
                    t.a[Y, X] = 1
                    t.tone[Y, X] = .36 + .30 * s + sh + (.08 if dx == 0 else -.05)
        if ears is not None and i % 2 == 0:                       # 頭を垂れる穂
            d = 1 if k >= 0 else -1
            X0, Y0 = x0 + k * L, h - 1 - L + abs(k) * L * .22
            for s in np.linspace(0, 1, 12):
                x, y = X0 + d * 5.0 * s, Y0 - 1.4 * np.sin(s * np.pi * .9) + 7.0 * s ** 2.2
                for q in range(2):
                    X, Y = int(round(x + q)), int(round(y))
                    if 0 <= X < w and 0 <= Y < h:
                        m = np.zeros((h, w), bool)
                        m[Y, X] = True
                        t.a[Y, X] = 1
                        t.fill(ears, m, .50 + .22 * ((int(s * 12) + q) % 2) + sh)
    t.keep[:] = True
    t.save(P + name)


def textures():
    t = Tex(32, 32, 'enshu', seed=900, tone=.50, wrap=False, steps=14)              # 赤いよだれかけ: 白い縁取り
    cloth(t, 3, .12)
    e = np.minimum(np.minimum(t.X, 31 - t.X), 31 - t.Y)
    t.fill('kinari', e < 1.6, .58)
    t.keep[:] = True
    t.save(P + 'yodare')
    t = Tex(32, 32, 'enshu', seed=918, tone=.50, steps=14)                            # 毛糸の赤い頭巾
    t.tone += .11 * np.where(np.mod(t.X + (np.mod(t.Y, 4) < 2), 2) < 1, 1, -1) - np.where(np.mod(t.Y, 4) == 3, .10, 0) + t.noise(9, 9, 1) * .05
    t.save(P + 'keito')
    t = Tex(32, 32, 'takekawa', seed=901, tone=.54, steps=14)                         # 竹竿
    t.tone += t.noise(24, 3, 1) * .10 - np.where(np.mod(t.X, 16) == 3, .24, 0) + np.where(np.mod(t.X, 16) == 4, .12, 0)
    t.save(P + 'take')
    t = Tex(32, 32, 'k_wara', seed=930, tone=.52, steps=16)                          # 藁束の切り口: 茎の丸い穴が詰まる
    a, b = np.mod(t.X, 3) - 1, np.mod(t.Y + (np.mod(t.X // 3, 2)) * 1.5, 3) - 1
    t.tone += np.where(np.hypot(a, b) < .8, -.20, .12) + t.noise(4, 4, 1) * .10
    t.save(P + 'wara_kuchi')
    t = Tex(32, 32, 'kami', seed=931, tone=.60, wrap=False, steps=14)                 # 霞的: 白地に黒の三つの輪
    d = np.hypot(t.X - 15.5, t.Y - 15.5)
    t.tone += t.noise(7, 7, 1) * .05
    t.fill('k_sumi', (d < 3.6) | (d > 6.0) & (d < 8.6) | (d > 11.6) & (d < 13.2) | (d > 15.0), .40)
    t.keep[:] = True
    t.save(P + 'mato')
    t = Tex(16, 16, 'kami', seed=932, tone=.60, wrap=False, steps=12)                 # 矢羽: 白に黒の斑
    t.fill('k_sumi', np.mod(t.Y + abs(t.X - 8) * .5, 5) < 1.8, .40)
    t.save(P + 'yabane')
    # 俵の菰: 藁を横に並べ、細縄で編む
    t = Tex(32, 32, 'k_wara', seed=902, tone=.60, steps=16)
    t.tone += t.noise(1.4, 13, 1) * .17 + t.noise(6, 9, 2) * .06
    for y in (4, 12, 20, 28):
        m = np.mod(t.Y - y, 32) < 2
        t.tone[m] += (.12 * np.where(np.mod(t.X + (y % 8) / 2, 4) < 2, 1, -1.2))[m]
    t.save(P + 'komo')
    t = Tex(32, 32, 'k_wara', seed=903, tone=.56, wrap=False, steps=16)               # 桟俵: 藁を放射に編んだ蓋
    dx, dy = t.X - 15.5, t.Y - 15.5
    d, a = np.hypot(dx, dy), np.arctan2(dy, dx)
    t.tone += .13 * np.sin(a * 22 + np.sin(d * .7) * 2) * np.clip(d / 6, .2, 1) + t.noise(3, 3, 1) * .06
    for r in (5.0, 9.5, 14.2):
        m = abs(d - r) < .9
        t.tone[m] += (.14 * np.where(np.mod(a * r / 1.6, 2) < 1, 1, -1.1))[m]
    t.tone[d < 2] -= .18
    t.save(P + 'sandawara')
    t = Tex(32, 32, 'shikkui', seed=904, tone=.50, steps=14)                          # 大根の肌
    t.tone += t.noise(20, 2.2, 1) * .09 - np.clip(t.noise(9, 2, 4) - .45, 0, 1) * .5
    t.save(P + 'daikon')
    t = Tex(32, 32, 'aodake', seed=905, tone=.42, wrap=False, steps=14)               # 菜っ葉
    t.a[:] = 0
    for i, (cx, k) in enumerate(((16, 0), (10, -.55), (22, .55), (13, -.25), (19, .25))):
        y = t.Y
        x = t.X - cx - k * (y - 4) * .55
        wd = 4.2 * np.sin(np.clip(y / 31, 0, 1) * np.pi) ** .6 + np.sin(y * 1.4 + i) * 1.1
        m = (abs(x) < np.maximum(wd * .72, .8)) & (y < 31 - abs(k) * 6)
        t.a[m] = 1
        t.tone[m] = (.34 + .05 * i + .012 * (31 - y) - .10 * (np.mod(abs(x) * .9 + y * .5, 3) < 1))[m]
        t.fill('igusa', m & (abs(x) < .8), .66)
    t.keep[:] = True
    t.save(P + 'daikon_ha')
    t = Tex(32, 32, KAKI, seed=906, tone=.46, steps=14)                               # 干し柿: 皺と白い粉
    t.tone += t.noise(3, 9, 1) * .16 + t.noise(9, 9, 2) * .06
    t.fill('shikkui', t.noise(4, 5, 3) > .55, .40)
    t.save(P + 'kaki')
    t = Tex(32, 32, 'enshu', seed=907, tone=.56, steps=14)
    t.tone += t.noise(12, 2.5, 1) * .14
    t.save(P + 'tougarashi')
    t = Tex(32, 32, (0x8A5A14, 0xD8A030, 0xFBDD78), seed=908, tone=.50, steps=14)      # 唐黍の粒
    c = np.minimum(np.mod(t.X, 4), 3 - np.mod(t.X, 4)) + np.minimum(np.mod(t.Y + 2 * (t.X // 4 % 2), 4), 3 - np.mod(t.Y + 2 * (t.X // 4 % 2), 4))
    t.tone += (c - 1) * .15 + t.noise(5, 5, 1) * .08
    t.save(P + 'morokoshi')
    t = Tex(32, 32, 'takekawa', seed=909, tone=.55, steps=14)                         # 編笠
    weave(t, 4)
    t.tone += t.noise(9, 9, 1) * .06
    t.save(P + 'amigasa')
    # 蓑: 下へ行くほどほつれる藁の層
    t = Tex(32, 32, 'k_wara', seed=910, tone=.50, wrap=False, steps=16)
    t.tone += t.noise(1.3, 12, 1) * .20 - np.clip((8 - np.mod(t.Y, 11)) / 8, 0, 1) * .16
    end = 27 + np.random.default_rng(3).uniform(-4, 5, 32)
    t.a[t.Y > end[None, :]] = 0
    t.keep[:] = True
    t.save(P + 'mino')
    t = Tex(32, 32, 'susutake', seed=911, tone=.58, steps=14)                         # 竹籠
    weave(t, 4)
    t.tone += np.where(np.mod(t.Y, 16) < 2, .14, 0)
    t.save(P + 'kago')
    t = Tex(32, 32, 'shikkui', seed=912, tone=.62, steps=14)
    t.tone += t.noise(10, 8, 1) * .06
    t.save(P + 'mochi')
    # 笊いっぱいの梅干しと紫蘇
    t = Tex(32, 32, 'takekawa', seed=913, tone=.50, wrap=False, steps=14)
    weave(t, 4)
    r = np.random.default_rng(8)
    pts = [(x + r.uniform(-.9, .9) + (j % 2) * 2.4, y + r.uniform(-.8, .8)) for j, y in enumerate(np.arange(3, 30, 4.3)) for x in np.arange(2.4, 30, 4.8)]
    for i, (cx, cy) in enumerate(pts):
        if np.hypot(cx - 15.5, cy - 15.5) > 13.4 or r.random() < .07:
            continue
        d = np.hypot(t.X - cx, t.Y - cy)
        t.tone[(d < 2.9) & (t.X + t.Y > cx + cy)] -= .12
        m = d < 2.1
        t.fill((0x4A0F16, 0x9E2430, 0xDC5E54), m, .44 + r.uniform(-.06, .08))
        t.tone[m] -= ((t.X - cx + t.Y - cy) * .07)[m]
    t.keep[:] = True
    t.save(P + 'ume')
    t = Tex(32, 32, (0x16323E, 0x3A7280, 0x9CCBC8), seed=914, tone=.42, steps=14)       # 水面
    t.tone += t.noise(12, 5, 1) * .10 + np.where(t.noise(9, 3, 2) > .5, .16, 0)
    t.save(P + 'mizu')
    t = Tex(32, 32, 'nure', seed=915, tone=.40, steps=14)                             # 水甕の飴釉と、流れた白釉
    t.tone += t.noise(16, 16, 1) * .08 + t.noise(3, 8, 2) * .05 + np.where(np.mod(t.Y, 8) == 0, .06, 0)
    drip = 8 + t.noise(5, 32, 7)[0] * 4 + t.noise(2.4, 32, 8)[0] * 2
    m = t.Y < drip[None, :]
    t.fill('takekawa', m, .60)
    t.tone[m] += (t.noise(5, 5, 3) * .08)[m] - .012 * t.Y[m]
    t.keep[:] = True
    t.save(P + 'kame')
    t = Tex(32, 32, 'kurogane', seed=916, tone=.50, steps=14)
    metal(t, 1.5, .12)
    t.save(P + 'tetsu')
    t = Tex(32, 32, 'tsuchimichi', seed=917, tone=.22, steps=14)                      # 水を張った田の泥
    t.tone += t.noise(9, 7, 1) * .09 + t.noise(3, 3, 2) * .05
    t.fill('kogecha', t.noise(3, 3, 5) > .6, .30)
    t.save(P + 'doro')
    blades('nae', 'aodake', 17, 15, 29, .30, seed=31)
    blades('nae_2', 'aodake', 15, 17, 30, .36, seed=33)
    G = (0x8A6A22, 0xD6AC4A, 0xF8E08E)
    blades('inaho', (0x5E6428, 0xA8A24A, 0xDCCB7A), 18, 17, 27, .32, G, seed=41)
    blades('inaho_2', (0x5E6428, 0xB0A048, 0xE0C878), 17, 18, 28, .36, G, seed=47)


# ---- 石仏 ------------------------------------------------------------------------
def jizou(kind):
    """地蔵。0=赤い頭巾 1=前掛けだけ 2=笠"""
    m = mesh(TX['s'], 'sdtonc', k=P + 'keito', g=P + 'amigasa', K=P + 'kaki', q=P + 'mochi')
    lathe(m, [(5.0, 2.6), (5.7, 1.8), (5.9, .9), (5.3, 0)], 'o', 12)
    disc(m, 5.0, 2.6, 'o', 12)
    for i in range(12):                                                                        # 蓮の台
        a = TAU * i / 12
        blob(m, (8 + 4.0 * np.sin(a), 2.9, 8 + 4.0 * np.cos(a)), (1.15, .75, .85), 't', rot(y=np.degrees(a)), nu=6, nv=3)
    lathe(m, [(1.7, 10.4), (2.7, 9.4), (3.15, 7.6), (3.2, 5.4), (3.5, 3.4), (3.7, 2.6)], 's', 12, sz=.86)
    for s in (-1, 1):
        tube(m, [(8 + s * 2.2, 9.2, 7.9), (8 + s * 3.2, 7.4, 7.2), (8 + s * 2.2, 6.5, 5.6), (8 + s * .7, 6.6, 4.8)], [1.05, 1.25, 1.2, .8], 's', 7)
        tube(m, [(8 + s * 2.5, 6.4, 5.9), (8 + s * 2.8, 4.4, 6.0), (8 + s * 2.6, 3.0, 6.1)], [.9, .75, .35], 's', 5)   # 袖の垂れ
        blob(m, (8 + s * .38, 7.3, 4.55), (.42, 1.15, .55), 's', rot(z=s * 6), nu=6, nv=4)                              # 合掌
    H = Mesh({})
    blob(H, (0, 0, 0), (2.75, 2.85, 2.65), 's', nu=13, nv=8)
    for s in (-1, 1):
        blob(H, (s * 2.65, -.35, .25), (.45, 1.25, .75), 's', nu=6, nv=4)                                              # 長い耳
        tube(H, [(s * 1.75, .12, -2.05), (s * 1.15, -.16, -2.42), (s * .62, .02, -2.62)], .13, 'd', 4, False)           # 伏せた目
        tube(H, [(s * 1.85, .82, -1.92), (s * 1.1, 1.05, -2.28), (s * .5, .85, -2.52)], .12, 'd', 4, False)
    blob(H, (0, -.55, -2.66), (.42, .62, .35), 's', nu=6, nv=4)
    tube(H, [(-.55, -1.42, -2.28), (0, -1.55, -2.36), (.55, -1.42, -2.28)], .13, 'd', 4, False)
    blob(H, (0, 1.35, -2.40), (.24, .24, .18), 'd', nu=5, nv=3)
    if kind == 0:
        blob(H, (0, .35, .15), (3.02, 3.05, 2.95), 'k', cut=(0, .44), nu=13, nv=5)
        tube(H, [(3.02 * np.sin(a), .92, .15 + 2.95 * np.cos(a)) for a in np.linspace(0, TAU, 15)], .42, 'k', 5, False)
        blob(H, (0, 3.5, .15), (.75, .7, .75), 'q', nu=7, nv=4)
    if kind == 2:
        lathe(H, [(.05, 4.7, 0), (2.4, 3.5, 3), (5.5, 1.3, 8)], 'g', 14, (0, .1), u=(0, 32))
        lathe(H, [(5.5, 1.25, 8), (2.4, 3.3, 3), (.05, 4.5, 0)], 'g', 14, (0, .1), u=(0, 32), tone=.6)
        for s in (-1, 1):
            tube(H, [(s * 2.7, 1.6, -.4), (s * 2.55, -1.6, -1.0), (s * .5, -3.0, -1.6)], .16, 'n', 4, False)
    m.add(place(H, rot(x=5), (8, 12.75, 7.8)))
    n = 8                                                                                       # 前掛け
    row = lambda r, h, w, z: [(8 + r * np.sin(a), h, 7.85 - r * np.cos(a) * z) for a in np.linspace(w, -w, n)]
    sheet(m, [row(1.95, 10.5, 1.9, .95), row(3.0, 9.2, 1.45, .98), row(3.75, 7.6, 1.15, 1.06), row(4.0, 5.9, .98, 1.10)], 'c')
    tube(m, [(8 + 1.95 * np.sin(a), 10.55, 7.85 + 1.9 * np.cos(a)) for a in np.linspace(0, TAU, 13)], .28, 'k', 5, False)
    if kind == 1:                                                                               # お供えの蜜柑と餅
        blob(m, (11.2, 3.5, 3.9), (.95, .85, .95), 'K', nu=8, nv=5)
        blob(m, (4.9, 3.2, 3.8), (1.1, .55, 1.1), 'q', nu=8, nv=4)
        blob(m, (4.9, 3.95, 3.8), (.8, .45, .8), 'q', nu=8, nv=4)
    return m


def dousojin():
    """道祖神: 自然石に、手を取り合うふたりの浮き彫り。細い注連縄を巻く"""
    m = mesh(TX['o'], 'sdtonp', T=P + 'yodare')
    r = np.random.default_rng(4)
    ph = r.uniform(0, 6, 6)
    bump = lambda d: 1 + .06 * np.sin(d[0] * 4 + ph[0]) + .05 * np.sin(d[1] * 5 + ph[1]) + .05 * np.sin(d[2] * 4 + ph[2])
    blob(m, (8, 7.0, 9.6), (6.3, 8.4, 4.4), 'o', nu=14, nv=9, bump=bump)
    blob(m, (8, .7, 9.0), (7.4, 1.6, 6.0), 'o', nu=13, nv=5, bump=bump)
    F = Mesh({})                                                                                # 彫り窪めた舟形
    n = 12
    o = np.array([0, 0, 0.])
    ps = [np.array([-np.sin(a) * 4.5, np.cos(a) * 5.2 + (.8 if abs(a - np.pi) > 2.4 else 0), 0]) for a in np.linspace(0, TAU, n + 1)]
    for a, b in zip(ps[:-1], ps[1:]):
        quad(F, [o, b, a, o], [(8 - p[0], 8 - p[1]) for p in (o, b, a, o)], 't', tone=.62)
    tube(F, ps, .55, 'o', 6, False)
    for s in (-1, 1):
        blob(F, (s * 1.75, 1.9, -.35), (1.25, 1.4, 1.0), 's', nu=9, nv=6)
        blob(F, (s * 1.75, 3.1 if s > 0 else 2.75, -.1), (.55 if s > 0 else 1.35, .7, .6), 's', nu=7, nv=4)     # 髷と下げ髪
        lathe(F, [(.9, .8), (1.5, -.2), (1.7, -2.4), (2.05, -4.3)], 's', 9, (s * 1.75, .1), sz=.72)
        for e in (-1, 1):
            obox(F, (s * 1.75 + e * .48, 1.92, -1.32), (.5, .13, .2), 'd', rot(z=-e * 12))
        tube(F, [(s * 2.7, .2, -.6), (s * 2.2, -1.4, -1.35), (0, -1.55, -1.6)], [.6, .62, .5], 's', 6)
    m.add(place(F, rot(x=-3), (8, 7.4, 5.0)))
    tube(m, [(8 + 5.6 * np.sin(a), 12.4 + .35 * np.cos(a * 2), 9.4 + 3.9 * np.cos(a)) for a in np.linspace(0, TAU, 21)], .62, 'n', 6, False)
    from blocks.yashiro import shide
    for x in (5.2, 10.8):
        shide(m, x, 11.9, 5.4, .62)
    return m


def michishirube():
    """道標: 四角い石柱に、筆の字を彫る"""
    m = mesh(TX['t'], 'to', q=P + 'michi_n', l=P + 'michi_w')
    slab(m, 4.3, 3.7, 0, 1.8, 'o', 4)
    obox(m, (8, 9.6, 8), (5.2, 15.6, 5.2), {'north': 'q', 'south': 'q', 'side': 'l', 'all': 't'}, uv={f: (0, 0, 16, 16) for f in ('north', 'south', 'east', 'west')}, taper=.93)
    prism(m, [(.05, 19.6), (2.42, 17.4)], 't', 4)
    return m


# ---- 軒に吊るす物 -------------------------------------------------------------------
def saotake(m, y=14.8, r=.62):
    tube(m, [(0, y, 8), (16, y, 8)], r, 'b', 7, False, us=1.)


def leaf(m, c, w, h, tex, turn, tip=0.):
    """上から垂れる葉の束"""
    a = np.radians(turn)
    e, f = np.array([np.cos(a), 0, np.sin(a)]) * w / 2, np.array([-np.sin(a), 0, np.cos(a)]) * tip
    c = np.array(c, float)
    sheet(m, [[c - e, c + e], [c - e * 1.05 + f * .5 - [0, h * .55, 0], c + e * 1.05 + f * .5 - [0, h * .55, 0]], [c - e * .8 + f - [0, h, 0], c + e * .8 + f - [0, h, 0]]], tex)


def daikon(seed):
    m = mesh(TX['h'], 'hHbn')
    saotake(m)
    r = np.random.default_rng(seed)
    for i in range(5):
        x = 1.7 + i * 3.15 + r.uniform(-.25, .25)
        z = 8 + (1.35 if i % 2 else -1.35)
        L, k = r.uniform(8.6, 10.6), r.uniform(-.7, .7)
        y = 12.6 + r.uniform(-.4, .3)
        q = np.linspace(0, 1, 7)
        tube(m, [(x + k * np.sin(t * 2.6) * .8, y - L * t, z + (z - 8) * .12 * np.sin(t * 3)) for t in q], [.75, 1.28, 1.36, 1.26, .98, .55, .12], 'h', 7)
        tube(m, [(x, 15.4, 8), (x, 14.0, z), (x, 12.7, z)], .30, 'n', 4, False)
        for t in (20, 110):
            leaf(m, (x, 14.3, z), 3.4, 4.6, 'H', t + r.uniform(-20, 20), .8 * (1 if z > 8 else -1))
    return m


def kaki(seed):
    m = mesh(TX['K'], 'Kbnw')
    saotake(m)
    r = np.random.default_rng(seed)
    for i in range(4):
        x, z = 2 + i * 4 + r.uniform(-.2, .2), 8 + (.5 if i % 2 else -.5)
        tube(m, [(x, 15.4, 8), (x, 2.4, z)], .13, 'n', 3, False)
        for j in range(5):
            if r.random() < .06:
                continue
            y = 12.4 - j * 2.45 + r.uniform(-.2, .2) - (i % 2) * .5
            d = r.uniform(-.35, .35)
            blob(m, (x + d, y, z), (1.12, 1.22, 1.08), 'K', nu=7, nv=5)
            obox(m, (x + d, y + 1.1, z), (1.3, .22, 1.3), 'w', rot(y=r.uniform(0, 90)))
    return m


def morokoshi(seed):
    m = mesh(TX['M'], 'Mrbn')
    saotake(m)
    r = np.random.default_rng(seed)
    for i in range(3):
        x = 2.8 + i * 5.2
        tube(m, [(x, 15.4, 8), (x, 13.4, 8)], .5, 'n', 5, False)
        for j in range(5):
            a = TAU * j / 5 + r.uniform(-.2, .2) + i
            e = np.array([np.sin(a), 0, np.cos(a)])
            b = np.array([x, 13.4, 8]) + e * .7
            tube(m, [b, b + e * .8 - [0, 1.6, 0]], [.35, .8], 'r', 5, False)
            tube(m, [b + e * .7 - [0, 1.2, 0], b + e * 1.35 - [0, 4.0, 0], b + e * 1.3 - [0, 7.0, 0], b + e * 1.2 - [0, 8.4, 0]], [.9, 1.02, .82, .25], 'M', 6)
    return m


def tougarashi(seed):
    m = mesh(TX['T'], 'Tbnq', g=TX['H'])
    saotake(m)
    r = np.random.default_rng(seed)
    for i in range(4):
        x = 2 + i * 4
        if i % 4 == 2:                                                                          # 大蒜の房
            tube(m, [(x, 15.4, 8), (x, 4.4, 8)], .42, 'n', 5, False)
            for j in range(7):
                a, y = j * 2.4, 11.6 - j * 1.15
                blob(m, (x + .95 * np.sin(a), y, 8 + .95 * np.cos(a)), (.92, .85, .92), 'q', nu=7, nv=4)
            continue
        tube(m, [(x, 15.4, 8), (x, 2.8, 8)], .15, 'n', 3, False)
        for j in range(15):
            a, y = j * 2.4 + i, 13.2 - j * .66
            e = np.array([np.sin(a), 0, np.cos(a)])
            b = np.array([x, y, 8])
            tube(m, [b, b + e * 1.1 - [0, .25, 0], b + e * 1.65 - [0, 1.7, 0]], [.34, .38, .05], 'T', 4, False)
    return m


# ---- 道具 ------------------------------------------------------------------------
def tawara():
    m = mesh(TX['k'], 'kan')
    lathe(m, [(5.7, 16.0, 0), (7.3, 14.7, 1.8), (7.85, 12, 4.6), (7.9, 8, 8), (7.85, 4, 11.4), (7.3, 1.3, 14.2), (5.7, 0, 16)], 'k', 16, u=(0, 48))
    for y, up in ((15.5, True), (.5, False)):
        disc(m, 5.9, y, 'a', 16, up=up)
        tube(m, [(8 + 5.7 * np.sin(a), y + (.2 if up else -.2), 8 + 5.7 * np.cos(a)) for a in np.linspace(0, TAU, 17)], .62, 'n', 5, False)
        for a in (.4, 1.97, 3.54):                                                             # 蓋を締める掛け縄
            tube(m, [(8 + 5.6 * np.sin(a), y + (.3 if up else -.3), 8 + 5.6 * np.cos(a)), (8 - 5.6 * np.sin(a), y + (.3 if up else -.3), 8 - 5.6 * np.cos(a))], .36, 'n', 4, False)
    for y in (13.4, 8.45, 7.55, 2.6):
        R = 7.55 if y in (13.4, 2.6) else 7.92
        tube(m, [(8 + R * np.sin(a), y, 8 + R * np.cos(a)) for a in np.linspace(0, TAU, 17)], .46, 'n', 5, False)
    return m


def usu():
    m = mesh(TX['e'], 'eyqn', E=P + 'usu_kuchi')
    lathe(m, [(6.0, 11.0, 5), (6.1, 9.0, 7), (5.2, 6.4, 9.6), (4.3, 4.6, 11.4), (4.7, 2.6, 13.4), (5.6, 0, 16)], 'y', 14, u=(0, 32))
    n = 14
    for i in range(n):
        a, b = (np.array([-np.sin(q), 0, -np.cos(q)]) for q in (TAU * i / n, TAU * (i + 1) / n))
        o = np.array([8, 11.0, 8])
        planar(m, [o + a * 4.6, o + a * 6.0, o + b * 6.0, o + b * 4.6], 'E')
    lathe(m, [(0.05, 7.4), (3.2, 8.2), (4.6, 11.0)][::-1], 'y', n, tone=.7)
    blob(m, (8, 8.7, 8.2), (3.5, 1.35, 3.3), 'q', nu=11, nv=5, bump=lambda d: 1 + .10 * np.sin(d[0] * 7) * np.cos(d[2] * 6))
    K = Mesh({})                                                                                # 杵: 臼に立て掛ける
    tube(K, [(0, 0, 0), (0, 14.5, 0)], .62, 'e', 7)
    tube(K, [(-3.9, 1.0, 0), (-2.6, 1.0, 0), (2.6, 1.0, 0), (3.9, 1.0, 0)], [1.35, 1.6, 1.6, 1.35], 'e', 9)
    m.add(place(K, rot(z=-38, y=28), (4.6, 9.4, 5.4)))
    return m


def minokasa():
    """壁に掛けた蓑と笠"""
    m = mesh(TX['m'], 'mgnw')
    obox(m, (8, 14.2, 15.2), (1.1, 1.1, 1.8), 'w')
    for (y0, y1, a, b, z0, z1, v0) in ((10.8, 1.0, 3.6, 6.6, 14.6, 13.2, 0), (11.4, 4.2, 3.2, 5.6, 14.0, 12.4, 3)):
        n = 7
        row = lambda w, y, z: [(8 - w + 2 * w * i / n, y - .5 * np.cos((i / n - .5) * np.pi), z - 1.0 * np.cos((i / n - .5) * np.pi)) for i in range(n + 1)][::-1]
        sheet(m, [row(a, y0, z0), row((a + b) / 2, (y0 + y1) / 2, (z0 + z1) / 2), row(b, y1, z1)], 'm', (0, v0, 16, 16))
    H = Mesh({})
    lathe(H, [(.05, 3.6, 0), (2.6, 2.3, 3), (5.9, 0, 8)], 'g', 14, (0, 0), u=(0, 32))
    lathe(H, [(5.9, -.05, 8), (2.6, 2.1, 3), (.05, 3.4, 0)], 'g', 14, (0, 0), u=(0, 32), tone=.6)
    tube(H, [(5.9 * np.sin(a), 0, 5.9 * np.cos(a)) for a in np.linspace(0, TAU, 15)], .22, 'n', 4, False)
    m.add(place(H, rot(x=-74), (8, 11.0, 13.6)))
    return m


def seoikago(seed):
    """背負い籠いっぱいの採れたて"""
    m = mesh(TX['z'], 'znhHK')
    n = 12
    lathe(m, [(5.0, 11.4, 2), (4.9, 7, 6.4), (4.2, 2.4, 11), (3.6, 0, 13.4)], 'z', n, u=(0, 32))
    lathe(m, [(3.5, .4), (4.1, 2.4), (4.8, 7), (4.9, 11.4)], 'z', n, tone=.55)
    disc(m, 4.6, 9.2, 'z', n, tone=.45)
    tube(m, [(8 + 5.0 * np.sin(a), 11.4, 8 + 5.0 * np.cos(a)) for a in np.linspace(0, TAU, 13)], .5, 'n', 5, False)
    for s in (-1, 1):
        tube(m, [(8 + s * 2.4, 10.4, 3.3), (8 + s * 2.8, 7.4, 2.0), (8 + s * 2.4, 4.0, 2.9), (8 + s * 1.9, 2.2, 4.1)], .42, 'n', 5, False)
    r = np.random.default_rng(seed)
    for i in range(3):
        a = i * 2.1 + .5
        b = np.array([8 + 1.9 * np.sin(a), 9.4, 8 + 1.9 * np.cos(a)])
        e = np.array([np.sin(a), 0, np.cos(a)])
        tube(m, [b - [0, 2, 0], b + e * .4 + [0, 2.0, 0], b + e * .8 + [0, 4.0, 0]], [1.3, 1.45, .9], 'h', 8)
        for t in (0, 90):
            c = b + e * .9 + [0, 8.2, 0]
            q = np.radians(t + i * 40)
            w = np.array([np.cos(q), 0, np.sin(q)]) * 2.0
            sheet(m, [[c - w * 1.2, c + w * 1.2], [c - w * .5 - [0, 4.6, 0], c + w * .5 - [0, 4.6, 0]]], 'H', (0, 16, 16, 0))
    for i in range(4):
        a = i * 1.57 + r.uniform(0, 1)
        blob(m, (8 + 2.9 * np.sin(a), 10.6, 8 + 2.9 * np.cos(a)), (1.35, 1.15, 1.35), 'K', nu=8, nv=5)
    return m


def zaru():
    """梅を干す笊。竹を組んだ脚に載せる"""
    m = mesh(TX['z'], 'zbun')
    for i in range(3):
        a = TAU * i / 3 + .3
        e = np.array([np.sin(a), 0, np.cos(a)])
        tube(m, [np.array([8, 0, 8]) + e * 5.6, np.array([8, 7.0, 8]) - e * 4.4], .5, 'b', 6)
    n = 16
    disc(m, 6.6, 7.4, 'u', n)
    lathe(m, [(7.3, 8.8, 0), (7.2, 7.6, 1.4), (6.2, 6.6, 3)], 'z', n, u=(0, 48))
    disc(m, 6.3, 6.6, 'z', n, up=False, tone=.7)
    lathe(m, [(6.6, 7.4), (7.1, 8.8)], 'z', n, tone=.8)
    tube(m, [(8 + 7.2 * np.sin(a), 8.8, 8 + 7.2 * np.cos(a)) for a in np.linspace(0, TAU, 17)], .42, 'b', 5, False)
    r = np.random.default_rng(6)
    for _ in range(11):
        a, d = r.uniform(0, TAU), 5.8 * r.uniform(0, 1) ** .5
        blob(m, (8 + d * np.sin(a), 7.8, 8 + d * np.cos(a)), (.92, .72, .92), 'u', nu=6, nv=4, )
    return m


def nougu():
    """壁に立て掛けた鍬・鋤と、釘に掛けた鎌"""
    m = mesh(TX['e'], 'efnw')
    tube(m, [(4.0, 0, 11.4), (4.6, 20.5, 14.9)], .55, 'e', 6)                                   # 鍬
    obox(m, (4.0, 1.4, 9.4), (4.4, .55, 6.6), 'f', rot(x=-20))
    obox(m, (4.0, 2.4, 11.6), (1.9, 1.7, 1.9), 'e')
    tube(m, [(11.6, 8.0, 13.4), (11.2, 21.0, 15.0)], .52, 'e', 6)                                # 鋤
    obox(m, (11.2, 21.2, 15.0), (3.4, .9, .9), 'e')
    obox(m, (11.8, 4.4, 12.8), (4.6, 7.4, .6), 'f', rot(x=7), taper=.82)
    obox(m, (11.7, 8.0, 13.3), (3.0, 1.2, 1.1), 'e', rot(x=7))
    obox(m, (8.2, 13.2, 15.4), (.6, .6, 1.4), 'w')                                               # 鎌
    tube(m, [(8.1, 13.6, 14.9), (7.7, 7.2, 14.9)], .42, 'e', 5)
    a = np.linspace(-.3, 2.0, 8)
    for s in (0, 1):
        pts = [np.array([8.0 + 3.0 - 3.2 * np.cos(q), 12.4 + 2.5 * np.sin(q), 14.6]) for q in a]
        inn = [np.array([8.0 + 3.0 - 2.4 * np.cos(q), 12.4 + 1.7 * np.sin(q), 14.6]) for q in a]
        sheet(m, [pts, inn] if s else [inn, pts][::-1], 'f', (0, 4, 16, 6))
    return m


def oke(full):
    """木桶。竹の箍、水か空か"""
    m = mesh(TX['w'], 'wxbi', o=P + 'okeita')
    n = 14
    lathe(m, [(5.7, 10.4, 5.6), (4.9, 0, 16)], 'o', n, u=(0, 32))
    lathe(m, [(4.5, 1.2), (5.0, 10.4)], 'o', n, tone=.62)
    for i in range(n):
        a, b = (np.array([-np.sin(q), 0, -np.cos(q)]) for q in (TAU * i / n, TAU * (i + 1) / n))
        o = np.array([8, 10.4, 8])
        planar(m, [o + a * 5.0, o + a * 5.7, o + b * 5.7, o + b * 5.0], 'x')
    disc(m, 4.9 if full else 4.5, 8.6 if full else 1.2, 'i' if full else 'x', n, tone=None if full else .6)
    for y, r in ((8.0, 5.55), (2.4, 5.12)):
        lathe(m, [(r + .30, y + .75), (r + .30, y - .75)], 'b', n, u=(0, 32))
        lathe(m, [(r, y + .75), (r + .30, y + .75)], 'b', n)
    if full:                                                                                    # 柄杓
        tube(m, [(6.0, 9.4, 7.0), (12.8, 12.6, 11.2)], .34, 'b', 5)
        lathe(m, [(1.5, 10.4), (1.4, 8.4)], 'w', 8, (5.0, 6.4)); lathe(m, [(1.3, 8.6), (1.4, 10.4)], 'w', 8, (5.0, 6.4), tone=.6)
    else:
        for s in (-1, 1):
            obox(m, (8 + s * 5.2, 12.0, 8), (1.0, 4.4, 2.4), 'w')
        obox(m, (8, 13.4, 8), (12.4, .9, 1.2), 'x')
    return m


def mizugame():
    m = mesh(TX['j'], 'jixwb')
    n = 16
    lathe(m, [(5.0, 13.4, .4), (5.9, 13.0, .8), (5.9, 12.2, 1.6), (5.2, 11.6, 2.4), (6.6, 9.6, 5), (7.0, 7.0, 8), (6.2, 3.4, 12), (4.8, 0, 15.6)], 'j', n, u=(0, 32))
    lathe(m, [(4.6, 9.0), (5.0, 13.4)], 'j', n, tone=.45)
    disc(m, 5.0, 11.0, 'i', n)
    for k, z in enumerate((9.2, 11.4)):                                                          # 半分かぶせた木蓋と柄杓
        obox(m, (8, 13.9, z), (11.0 - k * 2.4, .8, 2.1), 'x')
    obox(m, (8, 14.6, 10.3), (1.4, .8, 5.0), 'w')
    tube(m, [(4.4, 14.3, 5.4), (12.6, 15.2, 8.6)], .34, 'b', 5)
    lathe(m, [(1.5, 15.2), (1.4, 13.2)], 'w', 8, (3.4, 5.0)); lathe(m, [(1.3, 13.4), (1.4, 15.2)], 'w', 8, (3.4, 5.0), tone=.6); disc(m, 1.3, 13.4, 'w', 8, (3.4, 5.0), tone=.6)
    return m


def hasa(lf, rt, seed):
    """稲架: 竹竿に稲束を振り分けて掛ける。端には三本組みの脚"""
    m = mesh(TX['r'], 'rbnI', g=P + 'inaba')
    r = np.random.default_rng(70 + seed)
    y = 19.4
    tube(m, [(0 if rt else -1.4, y, 8), (16 if lf else 17.4, y, 8)], .66, 'b', 7, True)
    for on, x in ((lf, 14.4), (rt, 1.6)):
        if not on:
            for z in (-1, 1):
                tube(m, [(x, 0, 8 + z * 5.6), (x, y + 2.2, 8 - z * .9)], .62, 'b', 6)
            tube(m, [(x + .9 * np.sin(a), y + .2, 8 + .9 * np.cos(a)) for a in np.linspace(0, TAU, 9)], .32, 'n', 4, False)
    for i in range(4):
        x = 2 + i * 4 + r.uniform(-.3, .3)
        for s in (-1, 1):
            k = r.uniform(-.5, .5)
            tube(m, [(x, y + 1.0, 8), (x + k * .3, y - 2.2, 8 + s * 1.5), (x + k * .7, y - 7.0, 8 + s * 2.5), (x + k, y - 12.0, 8 + s * 3.2)], [.7, 1.25, 1.75, 1.95], 'g', 6, True, squash=.8)
            tube(m, [(x - 1.35 + k * .3, y - 2.4, 8 + s * 1.7), (x + k * .3, y - 2.4, 8 + s * 2.9), (x + 1.35 + k * .3, y - 2.4, 8 + s * 1.7)], .24, 'n', 4, False)
            c = np.array([x + k, y - 11.0, 8 + s * 3.6])                                          # 垂れた穂
            w = np.array([2.5, 0, 0])
            sheet(m, [[c - w + [0, 1.6, -s * .5], c + w + [0, 1.6, -s * .5]], [c - w * 1.1 - [0, 4.8, 0], c + w * 1.1 - [0, 4.8, 0]]], 'I', (0, 0, 16, 8))
    return m


def suisha_body():
    """水車の輪。軸は z。十二本の輻、二重の輪木、水を受ける箱"""
    m = mesh(TX['w'], 'wxef', o=P + 'okeita', d=S + 'hori')
    c = np.array([8., 8., 8.])
    n, R, W = 16, 35.0, 5.6
    d = lambda a: np.array([np.sin(a), np.cos(a), 0.])
    for s in (-1, 1):
        z = np.array([0, 0, s * W])
        for i in range(n):                                                                     # 輪木: 板を継いだ厚い輪
            a, b = TAU * i / n, TAU * (i + 1) / n
            mid = (a + b) / 2
            L = 2 * R * np.tan(np.pi / n) * .985
            k = i % 2 * .35
            obox(m, c + d(mid) * (R - 2.6) + z + [0, 0, s * k], (L * (R - 1.0) / R, 4.6, 1.5), 'x', rot(z=-np.degrees(mid)), off=(i * 5 % 16 - 8, i % 4))
            obox(m, c + d(a) * (R - 2.6) + z * 1.16, (1.1, 1.1, 1.0), 'f', rot(z=-np.degrees(a)))
        for i in range(6):                                                                     # 輻: 一本の材を胴に通し、井桁に組む
            a = np.pi * i / 6
            obox(m, c + z * (.80 + (i % 2) * .20), (2.1, 2 * R - 7, 1.5), 'w', rot(z=-np.degrees(a)), off=(0, i))
    for i in range(n):                                                                         # 羽根板と、水を受ける底板
        a = TAU * (i + .5) / n
        obox(m, c + d(a) * (R - 1.6), (1.0, 9.6, 2 * W - .8), 'o', rot(z=-np.degrees(a) + 14), off=(i % 3, 0))
        obox(m, c + d(a + .17) * (R - 5.4), (7.6, .8, 2 * W - .8), 'o', rot(z=-np.degrees(a + .17) + 5), tone=.85)
    H = Mesh({})
    lathe(H, [(3.6, 8.6, 0), (4.4, 7.4, 1.2), (4.4, -7.4, 15), (3.6, -8.6, 16)], 'e', 12, (0, 0), u=(0, 32))
    disc(H, 3.6, 8.6, 'x', 12, (0, 0)); disc(H, 3.6, -8.6, 'x', 12, (0, 0), up=False)
    for y in (6.2, -6.2):
        lathe(H, [(4.8, y + .7), (4.8, y - .7)], 'f', 12, (0, 0))
        lathe(H, [(4.4, y + .7), (4.8, y + .7)], 'f', 12, (0, 0)); lathe(H, [(4.8, y - .7), (4.4, y - .7)], 'f', 12, (0, 0))
    lathe(H, [(1.9, 14, 0), (1.9, -9, 16)], 'e', 8, (0, 0))
    disc(H, 1.9, 14, 'x', 8, (0, 0))
    m.add(place(H, rot(x=-90), c))
    return m


def suisha_fix():
    """動かない側: 壁の軸受け"""
    m = mesh(TX['w'], 'wxf')
    obox(m, (8, 8, 15), (9, 9, 2), 'x')
    for a in range(8):
        q = TAU * a / 8
        obox(m, (8 + 3.4 * np.cos(q), 8 + 3.4 * np.sin(q), 14.2), (1.9, 2.8, 1.4), 'f', rot(z=np.degrees(q)))
    return m


def yane_ishi(seed):
    """板葺きの屋根の押さえ木と重し石。緩い屋根の「上半分」の瓦の上のマスに置く（形は下のマスへ沈む）。facing=軒の向き"""
    m = mesh(TX['s'], 'swxo')
    r = np.random.default_rng(300 + seed)
    y = -4.0
    tube(m, [(0, y + .9, 8), (16, y + .9, 8)], .95, 'x', 6, False)
    for i in range(1 + seed % 2):
        x = (8 if seed % 2 == 0 else 4 + i * 8) + r.uniform(-1.6, 1.6)
        ph = r.uniform(0, 6, 3)
        w = r.uniform(2.6, 3.7)
        blob(m, (x, y + 2.9, 9.6), (w, w * .62, w * .78), 'so'[int(r.random() < .3)], rot(x=-14, y=r.uniform(-30, 30)), nu=9, nv=6, bump=lambda d: 1 + .07 * np.sin(d[0] * 4 + ph[0]) + .06 * np.sin(d[2] * 5 + ph[1]))
    return m


def ine(tex, h, seed, k=4):
    """田に植わった稲。1マスに4株"""
    m = Mesh({'a': P + tex, 'b': P + tex + '_2', 'particle': P + tex}, render='cutout')
    r = np.random.default_rng(seed)
    for i in range(k):
        x, z = 4 + (i % 2) * 8 + r.uniform(-1, 1), 4 + (i // 2) * 8 + r.uniform(-1, 1)
        H = h * r.uniform(.9, 1.08)
        t0 = r.uniform(0, 90)
        for j in range(3 if k < 4 else 2):
            a = np.radians(t0 + 90 * j)
            e = np.array([np.cos(a), 0, np.sin(a)]) * 4.75
            o = np.array([x, 0, z])
            q, uv = [o - e + [0, H, 0], o - e, o + e, o + e + [0, H, 0]], [(0, 0), (0, 16), (16, 16), (16, 0)]
            tex_ = 'ab'[(i + j) % 2]
            for g in (1, -1):                                     # 裏も表と同じ明るさに(光は上から)
                quad(m, q[::g], uv[::g], tex_, [(0, 1, 0)] * 4, dir='up')
    return m


def kakashi():
    """案山子: 丈2。藍の絣の古着に藁を詰め、菅笠をかぶせた。顔は布袋に「へのへのもへじ」"""
    m = mesh(TX['b'], 'bnrgqe', K=P + 'kasuri', F=P + 'kao', a=P + 'komo')
    tube(m, [(8, 0, 8.6), (8, 27, 8.6)], .8, 'b', 7)
    tube(m, [(-6.6, 20.2, 8.2), (22.6, 20.6, 8.2)], .7, 'b', 7)
    lathe(m, [(1.6, 23.2, 0), (3.5, 21.8, 2), (4.0, 17.0, 7), (3.6, 14.2, 10)], 'K', 12, (8, 8.2), u=(0, 32), sx=1.12, sz=.82)      # 胴
    lathe(m, [(3.8, 14.4, 0), (4.0, 13.6, 1.2), (3.8, 12.8, 2.4)], 'n', 12, (8, 8.2), sx=1.12, sz=.84)                                 # 縄の帯
    lathe(m, [(3.7, 13.0, 10), (4.6, 8.4, 15), (5.2, 5.6, 18)], 'K', 12, (8, 8.2), u=(0, 32), sx=1.10, sz=.86)
    lathe(m, [(5.0, 5.6), (3.5, 13.0)], 'K', 12, (8, 8.2), tone=.5, sx=1.08, sz=.84)
    for i in range(12):                                                                                                               # 裾から出た藁
        a = TAU * i / 12 + .2
        e = np.array([np.sin(a) * 1.08, 0, np.cos(a) * .84])
        tube(m, [np.array([8, 7.4, 8.2]) + e * 3.8, np.array([8, 3.2 + (i * 7 % 5) * .5, 8.2]) + e * (4.6 + (i % 3) * .4)], [.8, .3], 'r', 5)
    for s in (-1, 1):                                                                                                                 # 袖と、袖口の藁
        L = [(8 + s * 2.6, 20.6, 8.2), (8 + s * 7.0, 19.8, 8.2), (8 + s * 11.6, 19.2, 8.2)]
        tube(m, L, [2.1, 2.5, 3.0], 'K', 8, True, squash=.72)
        for k in range(5):
            q = np.array([8 + s * 11.4, 19.2, 8.2])
            tube(m, [q, q + [s * (3.0 + k % 2), (k - 2) * .8 - .6, np.sin(k * 2.2) * 1.4]], [.62, .22], 'r', 5)
    for s in (-1, 1):                                                                                                                 # 襟
        sheet(m, [[(8 + s * 2.6, 22.6, 11.0), (8 + s * 1.3, 22.6, 11.2)][::s], [(8 - s * .5, 16.4, 11.7), (8 - s * 1.7, 16.4, 11.7)][::s]], 'q', (0, 0, 4, 16))
    blob(m, (8, 25.6, 8.4), (3.1, 3.3, 2.9), 'q', nu=12, nv=8)                                                                         # 布袋の頭
    lathe(m, [(1.9, 23.6, 0), (2.1, 22.8, 1), (1.9, 22.2, 2)], 'n', 10, (8, 8.4))
    G = []
    for j in range(5):
        y = 28.1 - j * 1.2
        w = [2.0, 2.5, 2.7, 2.55, 2.0][j]
        G.append([(8 + w * np.sin(a) * 1.02, y, 8.4 + 3.02 * np.cos(a) * [.80, .95, 1.0, .95, .80][j] + .06) for a in np.linspace(-.95, .95, 7)])
    sheet(m, G, 'F', (0, 0, 16, 16))
    H = Mesh({})
    lathe(H, [(.05, 4.0, 0), (3.2, 2.3, 3), (7.2, 0, 8)], 'g', 16, (0, 0), u=(0, 32)); lathe(H, [(7.2, -.05, 8), (3.2, 2.1, 3), (.05, 3.8, 0)], 'g', 16, (0, 0), u=(0, 32), tone=.6)
    tube(H, [(7.2 * np.sin(a), 0, 7.2 * np.cos(a)) for a in np.linspace(0, TAU, 17)], .24, 'n', 4, False)
    m.add(place(H, rot(x=6, z=4), (8, 27.4, 8.2)))
    return place(m.move(-8, 0, -8), rot(y=180), (8, 0, 8))                                                                            # 正面は北(facing の向き)


def shibagaki(lf, rt, seed):
    """柴垣: 細い枝を束ねて立て、割り竹で挟んで縄で結ぶ。端には丸太の柱"""
    m = mesh(TX['b'], 'bne', E=P + 'shiba')
    r = np.random.default_rng(500 + seed)
    n = 10
    for i in range(n):
        x, z = (i + .5) * 16 / n + r.uniform(-.3, .3), 8 + (-1.1 if i % 2 else 1.1)
        h, k = r.uniform(14.2, 17.4), r.uniform(-.9, .9)
        tube(m, [(x, 0, z), (x + k * .4, 8, z * .6 + 3.2), (x + k, h, z)], [1.15, 1.0, .5], 'E', 5, True, uoff=i * 3.1)
        for q in (h - 3, h - 5.4):
            s = 1 if r.random() < .5 else -1
            tube(m, [(x + k * .8, q - .6, z), (x + k + s * 1.7, q + 2.6, z + r.uniform(-.8, .8))], [.40, .14], 'E', 4)
    for y in (4.4, 11.0):
        for z in (5.7, 10.3):
            tube(m, [(0 if rt else -.6, y, z), (16 if lf else 16.6, y, z)], .62, 'b', 6, True)
        for x in (3.0, 11.0):
            tube(m, [(x, y + 1.0, 8), (x, y, 11.2), (x, y - 1.0, 8), (x, y, 4.8), (x, y + 1.0, 8)], .30, 'n', 4, False)
    for on, x in ((lf, 15.2), (rt, .8)):
        if not on:
            tube(m, [(x, 0, 8), (x, 18.6, 8)], [1.6, 1.45], 'e', 8)
            for y in (4.4, 11.0):
                lathe(m, [(1.75, y + .8), (1.85, y), (1.75, y - .8)], 'n', 8, (x, 8))
    return m


def koshikake(lf, rt, seed):
    """丸太を縦に割った腰掛け。座る面は手斧の削り跡、皮は下に残る。端に丸太の脚"""
    m = mesh(TX['w'], 'wxey', u=P + 'usu_kuchi', B=P + 'shiba', o=P + 'okeita')
    r = np.random.default_rng(700 + seed)
    y, R, z0 = 7.6, 4.6, 8.0
    a = np.linspace(-np.pi / 2, np.pi / 2, 8)
    pts = [(z0 + R * np.sin(q), y - R * .86 * np.cos(q)) for q in a]
    x0, x1 = 0. if rt else 1.0, 16. if lf else 15.0
    for i in range(7):                                                                             # 皮のついた丸い腹
        (za, ya), (zb, yb) = pts[i], pts[i + 1]
        N = [(0, (h - y) / R, (z - z0) / R) for z, h in ((zb, yb), (za, ya), (za, ya), (zb, yb))]
        quad(m, [(x0, yb, zb), (x0, ya, za), (x1, ya, za), (x1, yb, zb)], [(x0, 2.2 * i + 2.2), (x0, 2.2 * i), (x1, 2.2 * i), (x1, 2.2 * i + 2.2)], 'B', N)
    k = [z0 - R, z0 - R * .34 + r.uniform(-.3, .3), z0 + R * .34, z0 + R]                         # 座面: 三枚に割れた木目
    for i in range(3):
        h = y + (.12 if i == 1 else 0)
        quad(m, [(x0, h, k[i]), (x0, h, k[i + 1]), (x1, h, k[i + 1]), (x1, h, k[i])], [(5.33 * i, x0), (5.33 * i + 5.33, x0), (5.33 * i + 5.33, x1), (5.33 * i, x1)], 'o', dir='up')
    for on, x, d in ((lf, x1, 1), (rt, x0, -1)):
        if on:
            continue
        for i in range(7):                                                                         # 木口
            (za, ya), (zb, yb) = pts[i], pts[i + 1]
            q = [(x, y, z0), (x, ya, za), (x, yb, zb)]
            uv = [(8, 8), (8 + (za - z0) * 1.5, 8 + (y - ya) * 1.5), (8 + (zb - z0) * 1.5, 8 + (y - yb) * 1.5)]
            q, uv = (q + [q[2]], uv + [uv[2]]) if d < 0 else (q[::-1] + [q[0]], uv[::-1] + [uv[0]])
            quad(m, q, uv, 'u')
        xx = x - d * 3.0
        tube(m, [(xx, 0, 8), (xx, 4.4, 8)], [2.5, 2.3], 'B', 9)
        obox(m, (xx, 4.3, 8), (1.5, 1.2, 7.4), 'w')
    return m


# ---- 登録 ------------------------------------------------------------------------
def warataba(seed):
    """藁束: 刈り藁を太く束ねて二か所で締めた積み草。寝かせて積むと隙間なく並ぶ"""
    m = mesh(TX['r'], 'rna')
    r = np.random.default_rng(720 + seed)
    k = 20
    def ring(y, R, j):                                                             # 角の丸い四角の輪
        o = []
        for i in range(k):
            a = TAU * i / k + np.pi
            c, s_ = np.cos(a), np.sin(a)
            q = R / (abs(c) ** 5 + abs(s_) ** 5) ** .2 + r.uniform(-j, j)
            o.append((8 + q * s_, y, 8 + q * c))
        return o
    ys = (16.0, 14.6, 12.2, 11.2, 8.0, 4.8, 3.8, 1.4, 0.0)
    Rs = (7.5, 7.95, 7.5, 7.5, 7.95, 7.5, 7.5, 7.95, 7.5)
    rings = [ring(y, R, .12) for y, R in zip(ys, Rs)]
    for a in range(len(rings) - 1):
        for i in range(k):
            j = (i + 1) % k
            P_ = [rings[a][i], rings[a + 1][i], rings[a + 1][j], rings[a][j]]
            n = [np.array([p[0] - 8, 0, p[2] - 8]) / np.hypot(p[0] - 8, p[2] - 8) for p in P_]
            u0, u1 = 48 * i / k, 48 * (i + 1) / k
            quad(m, P_, [(u0 % 16, 16 - ys[a]), (u0 % 16, 16 - ys[a + 1]), (u0 % 16 + u1 - u0, 16 - ys[a + 1]), (u0 % 16 + u1 - u0, 16 - ys[a])], 'r', n)
    for y, up in ((16.0, True), (0.0, False)):                                     # 切り口
        g = ring(y, 7.5, .1)[::1 if up else -1]
        for i in range(0, k, 2):
            t = [(8, y, 8), g[i], g[(i + 1) % k], g[(i + 2) % k]]
            quad(m, t, [(q[0], q[2]) for q in t], 'W', dir='up' if up else 'down')
    m.textures['W'] = P + 'wara_kuchi'
    for y in (11.7, 4.3):
        tube(m, ring(y, 7.66, .03) + [ring(y, 7.66, 0)[0]], .62, 'n', 5, False)
    return m


def ya(m, p, yaw, pitch, L=11.):
    """刺さった矢。羽は三枚"""
    R = rot(y=yaw) @ rot(x=pitch)
    f = lambda z: np.array(p) + R @ np.array([0, 0, -z])
    tube(m, [f(-.8), f(L)], .32, 'b', 5)
    for i in range(3):
        Q = R @ rot(z=120 * i)
        g = lambda y, z: np.array(p) + Q @ np.array([0, y, -z])
        P_ = [g(1.35, L - .4), g(.2, L), g(.2, L - 4.4), g(1.2, L - 3.6)]
        quad(m, P_, [(4, 0), (4, 5), (0, 5), (0, 0)], 'F')
        quad(m, P_[::-1], [(4, 0), (4, 5), (0, 5), (0, 0)][::-1], 'F')


def mato(seed):
    """的: 藁を巻いた台に霞の的紙。矢が二、三本刺さったまま"""
    m = mesh(P + 'komo', 'nwbra', M=P + 'mato', F=P + 'yabane')
    B = mesh(P + 'komo', 'na')
    lathe(B, [(6.4, 4.6, 0), (7.4, 3.9, 1.2), (7.7, 2.2, 3), (7.7, -2.2, 8), (7.2, -3.6, 10), (5.8, -4.2, 11)], 'k', 18, (0, 0), u=(0, 48))
    B.textures['k'] = P + 'komo'
    disc(B, 6.5, 4.5, 'a', 18, (0, 0)); disc(B, 5.9, -4.1, 'a', 18, (0, 0), up=False)
    for y in (2.9, .2, -2.6):
        tube(B, [(7.7 * np.sin(a), y, 7.7 * np.cos(a)) for a in np.linspace(0, TAU, 19)], .42, 'n', 5, False)
    B.textures['M'] = P + 'mato'
    for i in range(18):                                                            # 的紙。わずかに反る
        a, b = TAU * i / 18, TAU * (i + 1) / 18
        q = [(0, 4.95, 0), (5.9 * np.sin(a), 4.8, 5.9 * np.cos(a)), (5.9 * np.sin(b), 4.8, 5.9 * np.cos(b)), (0, 4.95, 0)]
        quad(B, q, [(8 + x * 1.32, 8 + z * 1.32) for x, _, z in q], 'M', dir='up')
    m.add(place(B, rot(x=-84), (8, 9.0, 8.4)))
    for x in (-1, 1):                                                              # 台: 二本の脚と受け木
        tube(m, [(8 + x * 6.6, 0, 6.6), (8 + x * 6.0, 6.2, 8.4)], [.95, .85], 'w', 6)
        tube(m, [(8 + x * 6.0, 0, 13.4), (8 + x * 5.8, 8.6, 11.8)], [.85, .75], 'w', 6)
    obox(m, (8, 1.5, 7.4), (14.6, 1.3, 1.3), 'w'); obox(m, (8, 1.9, 12.8), (13.4, 1.2, 1.2), 'w')
    r = np.random.default_rng(740 + seed)
    for i in range(2 + seed % 2):
        a, d = r.uniform(0, TAU), r.uniform(.6, 4.6)
        ya(m, (8 + d * np.cos(a), 9 + d * np.sin(a), 3.4), r.uniform(-7, 7), r.uniform(-2, 7))
    return m


def uchikomi():
    """打ち込みの杭: 丈2。藁と縄を巻いた柱に、突き出した腕木。打たれた所は藁がほつれている"""
    m = mesh(A + 'ki', 'wxnrk', B=P + 'shiba', o=A + 'mikage')
    slab(m, 5.2, 4.6, 0, 1.5, 'o', 9)
    tube(m, [(8, 0, 8), (8, 28.6, 8)], [2.3, 2.1], 'B', 10)
    lathe(m, [(.01, 29.7, 0), (2.0, 29.3, 2), (2.3, 28.4, 4)], 'x', 10)
    lathe(m, [(2.5, 25.4, 0), (3.5, 24.4, 1.4), (3.7, 21, 5), (3.6, 13.4, 13), (3.4, 10.4, 16), (2.5, 9.6, 17)], 'r', 14, u=(0, 24))
    m.textures['r'] = S + 'wara'
    for y in np.arange(14.4, 21.4, .92):                                           # 肩の高さは縄を隙間なく
        tube(m, [(8 + 3.72 * np.sin(a), y + .92 * a / TAU, 8 + 3.72 * np.cos(a)) for a in np.linspace(0, TAU, 13)], .56, 'n', 5, False)
    for y in (24.0, 11.0):
        tube(m, [(8 + 3.6 * np.sin(a), y, 8 + 3.6 * np.cos(a)) for a in np.linspace(0, TAU, 13)], .5, 'n', 5, False)
    for yaw, y, L in ((18, 22.8, 7.6), (-24, 19.4, 7.0), (4, 12.4, 6.6)):          # 腕木(北へ)
        R = rot(y=yaw)
        a, b = np.array([8, y, 8]) + R @ np.array([0, 0, -2.4]), np.array([8, y + .3, 8]) + R @ np.array([0, .0, -2.4 - L])
        tube(m, [a, b], [1.05, .85], 'w', 7)
        q = b + (a - b) * .28
        tube(m, [q + (a - b) * .001, q + (a - b) * .16], 1.12, 'n', 7, False)
    r = np.random.default_rng(752)
    for i in range(16):                                                            # ほつれた藁
        a, y = r.uniform(0, TAU), r.choice([9.9, 10.4, 24.8, 14.0])
        d = np.array([np.sin(a), 0, np.cos(a)])
        p_ = np.array([8, y, 8]) + d * 3.2
        tube(m, [p_, p_ + d * r.uniform(1.0, 2.2) + [0, r.uniform(-2.6, -.6), 0]], [.42, .12], 'r', 4)
    return m


def put(o, m, name):
    o.put(_path(P + name), m.json(), True)
    return P + name


def facing(o, id, ja, en, models, disp, **spec):
    o.block(id, ja, en, 'facing', states='facing waterlogged', **spec)
    ns = [put(o, m, id + (f'_{i}' if i else '')) for i, m in enumerate(models)]
    o.variants(id, {f'facing={f}': [v(n, y) for n in ns] for f, y in TURN.items()})
    item(o, id, ns[0], show(*disp))


def words():
    """道標の字と、臼の木口、桶の板、稲の葉"""
    for n, big, small in (('michi_n', '右', '里みち'), ('michi_w', '左', '山みち')):
        t = Tex(32, 96, 'mikage', seed=920, tone=.52, wrap=False, steps=16)
        t.tone += t.noise(10, 12, 1) * .07 + t.noise(3, 3, 2) * .07 - np.clip(t.noise(4, 40, 8), 0, 1) * .10
        m = np.zeros((96, 32), bool)
        stamp(m, moji(big, 22), 16, 17)
        for i, c in enumerate(small):
            stamp(m, moji(c, 17), 16, 42 + i * 17)
        t.fill('mikage', m, .10)
        t.tone[t.shift(m, -1, -1) & ~m] += .14
        t.fill('koke2', (t.noise(6, 8, 5) + (t.Y - 70) / 26 > .8) & ~m, .40)
        t.keep[:] = True
        t.save(P + n)
    t = Tex(32, 32, 'nure', seed=921, tone=.66, wrap=False, steps=14)
    endgrain(t, 0, 0, 32, 32, 2.2)
    t.save(P + 'usu_kuchi')
    t = Tex(32, 32, 'hinoki', seed=922, tone=.52, steps=14)
    k = np.mod(t.X, 5.33)
    t.tone += t.noise(2, 24, 1) * .10 + (np.sin(np.floor(t.X / 5.33) * 12.9) * .05) - np.where(k < 1, .22, 0) + np.where((k >= 1) & (k < 2), .08, 0)
    t.save(P + 'okeita')
    t = Tex(32, 32, (0x5E6428, 0xB4A650, 0xE6D488), seed=923, tone=.50, steps=14)
    t.tone += t.noise(18, 1.6, 1) * .17 + t.noise(6, 6, 2) * .05
    t.save(P + 'inaba')
    # 案山子の絣と、布袋の顔
    t = Tex(32, 32, (0x1B2A44, 0x31496E, 0x8FA6C4), seed=924, tone=.36, steps=14)
    t.tone += t.noise(1.2, 1.2, 1) * .09 + t.noise(9, 9, 2) * .07
    u, w_ = np.mod(t.X + 4 * (t.Y // 8 % 2), 8), np.mod(t.Y, 8)
    t.fill('kinari', ((u == 3) & (w_ > 1) & (w_ < 6)) | ((w_ == 3) & (u > 1) & (u < 6)), .52)
    t.fill((0x4A2A1C, 0x8A5236, 0xC08A60), (t.X >= 18) & (t.X < 27) & (t.Y >= 17) & (t.Y < 26) & (np.mod(t.X + t.Y, 5) != 0), .46)     # 継ぎ当て
    t.save(P + 'kasuri')
    t = Tex(64, 64, 'kinari', seed=925, tone=.5, wrap=False, steps=8)
    m = np.zeros((64, 64), bool)
    for ch, n, x, y in (('へ', 22, 18, 15), ('へ', 22, 46, 15), ('の', 21, 19, 27), ('の', 21, 45, 27), ('も', 22, 32, 37), ('へ', 26, 32, 53)):
        stamp(m, moji(ch, n), x, y)
    t.a[:] = 0
    t.a[m] = 1
    t.fill((0x0C0B0D, 0x1E1C1F, 0x3A3638), m, .4)
    t.keep[:] = True
    t.save(P + 'kao')
    t = Tex(32, 32, (0x3A2A1C, 0x735A3E, 0xB09672), seed=926, tone=.50, steps=14)      # 柴の枝
    t.tone += t.noise(2, 14, 1) * .16 + t.noise(7, 5, 2) * .08 - np.where(t.noise(2, 2, 3) > .62, .16, 0)
    t.save(P + 'shiba')


def build(o):
    textures()
    words()
    stone = dict(tool='pickaxe', sound='stone', hardness=1.6, map='stone', open=True)
    straw = dict(tool='hoe', sound='straw', hardness=.4, map='yellow', open=True, fire=[30, 60])
    wood = dict(tool='axe', sound='wood', hardness=1.2, map='wood', open=True, fire=[5, 20])
    hang = dict(tool=None, sound='straw', hardness=.2, open=True, no_collision=True, fire=[30, 60], boxes=[[0, 2, 5, 16, 16, 11]])
    facing(o, 'jizou', 'お地蔵さま', 'Jizo Statue', [jizou(i) for i in range(3)], (.95, -1, 20), boxes=[[3, 0, 3, 13, 15.5, 13]], use='村の入口・道の辻。頭巾・お供え・笠の三とおりが、置いた場所で変わる', **stone)
    facing(o, 'dousojin', '道祖神', 'Dosojin Waystone', [dousojin()], (.92, -1, 20), boxes=[[2, 0, 4, 14, 15, 14]], use='村境の道ばた。手を取り合うふたりが村を守る', **stone)
    facing(o, 'michishirube', '道標', 'Stone Signpost', [michishirube()], (.78, -4, 25), boxes=[[5, 0, 5, 11, 19, 11]], use='分かれ道に。丈は1.2ブロックなので上のマスは空ける', **stone)
    for id, ja, en, fn, use, col in (('hoshi_daikon', '干し大根', 'Drying Daikon', daikon, '軒下に吊るす。横へ並べると竿がつながる', 'snow'), ('hoshi_gaki', '吊るし柿', 'Drying Persimmons', kaki, '軒下に吊るす。秋の終わりの縁側に', 'orange'),
                                     ('hoshi_kibi', '吊るし唐黍', 'Drying Maize', morokoshi, '軒下に吊るす', 'yellow'), ('hoshi_tougarashi', '吊るし唐辛子', 'Drying Chillies', tougarashi, '軒下に吊るす。大蒜の房もひとつ', 'red')):
        facing(o, id, ja, en, [fn(s) for s in (1, 2)], (.95, .5, 20), use=use, map=col, **hang)
    facing(o, 'yane_ishi', '屋根の重し石', 'Roof Weight Stones', [yane_ishi(i) for i in range(4)], (.95, 7, 20), boxes=[[0, 0, 5, 16, 1, 14]], no_collision=True, use='緩い屋根（上半分の段）の上のマスに置く。押さえ木が横へつながる', **stone)
    o.block('komedawara', '米俵', 'Rice Bale', 'post', boxes=[[.5, 0, .5, 15.5, 16, 15.5]], use='寝かせて積む。蔵・納屋・荷車', states='axis waterlogged', fuel=100, **straw)
    n = put(o, tawara(), 'komedawara')
    o.variants('komedawara', {'axis=y': v(n), 'axis=z': v(n, 0, 90), 'axis=x': v(n, 90, 90)})
    item(o, 'komedawara', n, show(.92, 0, 25))
    facing(o, 'usu', '臼と杵', 'Mortar and Mallet', [usu()], (.80, -1, 20), boxes=[[2, 0, 2, 14, 11, 14]], use='庭先の餅つき', fuel=300, **wood)
    facing(o, 'mino_kasa', '蓑と笠', 'Straw Cape and Hat', [minokasa()], (1.05, 0, 0), boxes=[[1, 0, 11, 15, 16, 16]], no_collision=True, use='壁を背にして掛ける。戸口の脇に', **straw)
    facing(o, 'seoi_kago', '背負い籠', 'Harvest Basket', [seoikago(1), seoikago(2)], (.85, -2, 25), boxes=[[3, 0, 3, 13, 12, 13]], use='畑の脇・軒下', **wood)
    facing(o, 'ume_zaru', '梅干しの笊', 'Tray of Drying Plums', [zaru()], (.95, 2, 25), boxes=[[1, 0, 1, 15, 9, 15]], use='日なたの庭に並べる', **wood)
    facing(o, 'nougu', '農具', 'Farm Tools', [nougu()], (.80, -4, 0), boxes=[[1, 0, 9, 15, 16, 16]], no_collision=True, use='壁を背にして立て掛ける。鍬・鋤・鎌。丈は1.4ブロック', **wood)
    facing(o, 'oke', '木桶', 'Wooden Pail', [oke(False)], (.95, 1, 25), boxes=[[2.4, 0, 2.4, 13.6, 10.6, 13.6]], use='井戸端・土間・風呂場', **wood)
    facing(o, 'mizu_oke', '水桶', 'Pail of Water', [oke(True)], (.95, 1, 25), boxes=[[2.4, 0, 2.4, 13.6, 10.6, 13.6]], use='柄杓つきの水桶。戸口・火の用心', **wood)
    facing(o, 'mizugame', '水甕', 'Water Jar', [mizugame()], (.90, 0, 25), boxes=[[1, 0, 1, 15, 14, 15]], use='台所の土間。木の蓋と柄杓', tool='pickaxe', sound='tile', hardness=.9, map='brown', open=True)
    o.block('hasa', '稲架', 'Rice Drying Rack', 'span', boxes=[[0, 0, 4, 16, 22, 12]], use='刈った稲を干す竿。横へつながり、端に脚が立つ。丈は1.4ブロックなので上のマスは空ける', states='facing left right waterlogged', **straw)
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            ns = [put(o, hasa(l, r, i), f'hasa/{l}{r}_{i}') for i in range(2)]
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = [v(n, y) for n in ns]
    o.variants('hasa', q)
    item(o, 'hasa', P + 'hasa/00_0', show(.70, -4, 20))
    o.block('kakashi', '案山子', 'Scarecrow', 'tall', height=2, boxes=[[5, 0, 5, 11, 16, 11]], no_collision=True, use='田と畑の真ん中に。丈2', states='facing part waterlogged', **straw)
    m = kakashi()
    from blocks import yashiro
    yp, yashiro.P = yashiro.P, P
    yashiro.tall_block(o, 'kakashi', m, 2)
    yashiro.P = yp
    item(o, 'kakashi', put(o, m, 'kakashi/item'), show(.52, -7, 15))
    o.shaped('kakashi', 1, [' H ', 'BWB', ' B '], H='minecraft:hay_block', B='minecraft:bamboo', W='#minecraft:wool')
    o.block('shibagaki', '柴垣', 'Brushwood Fence', 'span', boxes=[[0, 0, 5, 16, 18, 11]], use='庭と畑の囲い。横へつながり、端に柱が立つ。角では向きの違う垣が並ぶ', states='facing left right waterlogged', **{**wood, 'fire': [30, 60]})
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            ns = [put(o, shibagaki(l, r, i), f'shibagaki/{l}{r}_{i}') for i in range(3)]
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = [v(n, y) for n in ns]
    o.variants('shibagaki', q)
    item(o, 'shibagaki', P + 'shibagaki/00_0', show(.85, -1, 20))
    o.shaped('shibagaki', 3, ['SSS', 'BTB', 'SSS'], S='minecraft:stick', B='minecraft:bamboo', T='minecraft:string')
    o.block('koshikake', '丸太の腰掛け', 'Split-Log Bench', 'span', boxes=[[0, 0, 3, 16, 8, 13]], use='広場・焚き火のまわり・縁側の前。横へつながり、端に脚が付く', states='facing left right waterlogged', **{**wood, 'fuel': 300})
    q = {}
    for l in (0, 1):
        for r in (0, 1):
            ns = [put(o, koshikake(l, r, i), f'koshikake/{l}{r}_{i}') for i in range(2)]
            for f, y in TURN.items():
                for a in ((0,) if not l else (1, 2)):
                    for b in ((0,) if not r else (1, 2)):
                        q[f'facing={f},left={a},right={b}'] = [v(n, y) for n in ns]
    o.variants('koshikake', q)
    item(o, 'koshikake', P + 'koshikake/00_0', show(.90, 2, 25))
    o.shaped('koshikake', 2, ['LL', 'SS'], L='#minecraft:logs', S='minecraft:stick')
    o.block('warataba', '藁束', 'Straw Bundle', 'post', boxes=[[0, 0, 0, 16, 16, 16]], use='納屋・田の脇・寝床。積むと山になる', states='axis waterlogged', **{**straw, 'open': False, 'fuel': 100})
    ns = [put(o, warataba(i), 'warataba' + (f'_{i}' if i else '')) for i in range(3)]
    o.variants('warataba', {'axis=y': [v(n) for n in ns], 'axis=z': [v(n, 0, 90) for n in ns], 'axis=x': [v(n, 90, 90) for n in ns]})
    item(o, 'warataba', ns[0], show(.92, 0, 25))
    o.shapeless('warataba', 1, ['minecraft:hay_block', 'minecraft:string'])
    facing(o, 'mato', '的', 'Archery Target', [mato(i) for i in range(3)], (.92, 0, 20), boxes=[[0, 0, 4, 16, 16, 13]], use='稽古場・射場。弓や手裏剣の的', tool='axe', sound='straw', hardness=.8, map='yellow', open=True, fire=[30, 60], fuel=100)
    o.shaped('mato', 1, ['SPS', 'PHP', 'S S'], S='minecraft:stick', P='minecraft:paper', H='minecraft:hay_block')
    o.block('uchikomi', '打ち込みの杭', 'Striking Post', 'tall', height=2, boxes=[[3.5, 0, 3.5, 12.5, 16, 12.5]], use='稽古場。丈2。藁と縄を巻いた柱を木刀や拳で打つ', states='facing part waterlogged', **{**wood, 'hardness': 1.6})
    m = uchikomi()
    yp, yashiro.P = yashiro.P, P
    yashiro.tall_block(o, 'uchikomi', m, 2)
    yashiro.P = yp
    item(o, 'uchikomi', put(o, m, 'uchikomi/item'), show(.52, -7, 200))
    o.shaped('uchikomi', 1, [' H ', 'SLS', ' L '], S='minecraft:stick', L='#minecraft:logs', H='minecraft:hay_block')
    o.block('suisha', '水車', 'Water Wheel', 'wheel', boxes=[[3, 3, 0, 13, 13, 16]], radius=2.4, turn=1.1, use='壁を背にして掛ける。上下左右に2ブロック空け、下を水路に。いつも回り続ける', states='facing waterlogged', **{**wood, 'hardness': 2.5})
    n = put(o, suisha_fix(), 'suisha')
    put(o, suisha_body(), 'suisha/body')
    o.variants('suisha', {f'facing={f}': v(n, y) for f, y in TURN.items()})
    item(o, 'suisha', P + 'suisha/body', show(.34, 0, 25))
    o.shaped('suisha', 1, ['PSP', 'SIS', 'PSP'], P='#minecraft:planks', S='minecraft:stick', I='minecraft:iron_ingot')
    plant = dict(tool=None, sound='straw', hardness=0, map='green', open=True, no_collision=True, fragile=True, floor=True, fire=[60, 100])
    for id, ja, en, tex, h, use in (('nae', '早苗', 'Rice Seedlings', 'nae', 17, '水を張った田に植える。泥の上の水の中に置くと、葉が水面から出る'), ('inaho', '稲穂', 'Ripe Rice', 'inaho', 20, '実った稲。水を落とした田に')):
        o.block(id, ja, en, 'shaped', boxes=[[1, 0, 1, 15, 13, 15]], use=use, states='waterlogged', btags=['minecraft:sword_efficient'], **plant)
        ns = [put(o, ine(tex, h, s), id + f'/{s}') for s in range(4)]
        o.variants(id, {'': [v(n, y) for n in ns for y in (0, 90)]})
        o.item(id, 'minecraft:item/generated', textures={'layer0': P + tex})

    o.shaped('yane_ishi', 4, ['CSC'], C='minecraft:cobblestone', S='minecraft:stick')
    o.cut('jizou', 1, 'minecraft:stone')
    o.cut('dousojin', 1, 'minecraft:mossy_cobblestone')
    o.cut('michishirube', 1, 'minecraft:stone')
    o.shaped('hoshi_daikon', 2, ['BBB', 'S S', 'CCC'], B='minecraft:bamboo', S='minecraft:string', C='minecraft:beetroot')
    o.shaped('hoshi_gaki', 2, ['BBB', 'S S', 'CCC'], B='minecraft:bamboo', S='minecraft:string', C='minecraft:apple')
    o.shaped('hoshi_kibi', 2, ['BBB', 'S S', 'CCC'], B='minecraft:bamboo', S='minecraft:string', C='minecraft:wheat')
    o.shaped('hoshi_tougarashi', 2, ['BBB', 'S S', 'CCC'], B='minecraft:bamboo', S='minecraft:string', C='minecraft:sweet_berries')
    o.shaped('komedawara', 2, ['WWW', 'WSW', 'WWW'], W='minecraft:wheat', S='minecraft:string')
    o.shaped('usu', 1, ['  S', 'LSL', ' L '], S='minecraft:stick', L='#minecraft:logs')
    o.shaped('mino_kasa', 1, [' B ', 'WSW', 'W W'], B='minecraft:bamboo', W='minecraft:wheat', S='minecraft:string')
    o.shaped('seoi_kago', 1, ['BVB', 'BSB', 'BBB'], B='minecraft:bamboo', S='minecraft:string', V='minecraft:carrot')
    o.shaped('ume_zaru', 1, ['VVV', 'BBB', 'B B'], B='minecraft:bamboo', V='minecraft:sweet_berries')
    o.shaped('nougu', 1, ['I I', 'S S', 'S S'], I='minecraft:iron_ingot', S='minecraft:stick')
    o.shaped('oke', 2, ['P P', 'PBP', 'PPP'], P='#minecraft:planks', B='minecraft:bamboo')
    o.shapeless('mizu_oke', 1, ['oke', 'minecraft:water_bucket'])
    o.shaped('mizugame', 1, ['C C', 'CWC', 'CCC'], C='minecraft:clay_ball', W='minecraft:water_bucket')
    o.shaped('hasa', 3, ['BBB', 'WWW', 'B B'], B='minecraft:bamboo', W='minecraft:wheat')
    o.shapeless('nae', 4, ['minecraft:wheat_seeds', 'minecraft:wheat_seeds', 'minecraft:bone_meal'])
    o.shapeless('inaho', 2, ['nae', 'minecraft:bone_meal'])
