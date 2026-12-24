"""雷遁の器物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_raiton.py [名前…] [--view 出力先]

raigai            雷鎧。兜・胴・草摺・大袖・脛当。人型の骨にそのまま重なる。
raigai_kote       雷鎧の籠手。一人称の腕にも付くので別の模型にした。
raigai_kuwagata   兜の前立と、稲妻に折れた鍬形。金で染める。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content.fx_beasts import both
from nk.fxkit import *
from nk.mathx import smoothstep
from nk.model import Model, V
from nk.paint import L, layer

CLOTH = dict(stiff=.34, damp=.72, grav=.35, drag=.55, limit=[42, 14, 26])


@layer
def kozane(c, top=0.0, pitch=1.7, lace=.95, axis=1, along=None):
    """小札を威糸で綴った板。段ごとに上が暗く下の縁が光り、稲妻の色の糸が縦に渡る。along=横の座標の式"""
    y = c.P[..., axis]
    s = c.P[..., 0] if along is None else along(c)
    v = (top - y) / pitch
    row, f = np.floor(v), v - np.floor(v)
    c.base(GREY, .30)
    c.tone[:] = .30 + .10 * np.sin(row * 2.1 + 1) * .4
    c.tone += np.where(f < .16, -.16, 0) + np.where((f > .74) & (f < .88), .16, 0)
    col = (s / lace + .5 * (row % 2)) % 1
    c.tone += np.where(np.abs(col - .5) > .44, -.08, 0)                      # 小札の継ぎ目
    c.tone += np.where((np.abs(col - .5) < .17) & (f > .22) & (f < .74), .46, 0)  # 威糸
    g = 0xEE
    c.put(g << 16 | g << 8 | g, f >= .90)                                    # 段の下縁を稲妻が走る
    c.edge, c.ao = 0, .45


@layer
def lacquer(c, tone=.32, top=None, k=.10):
    """漆を塗った鉄。上を向く面に照りが帯で入る"""
    c.base(GREY, tone)
    c.tone[:] = tone + k * c.WN[..., 1] + .10 * np.sin(c.P[..., 1] * 1.7 + c.P[..., 0] * .5)
    c.edge, c.ao = .5, .5


def rim(axis, at, w=.35, val=.93):
    """縁の光る線。axis の座標が at の所"""
    def f(c):
        g = int(val * 255)
        c.put(g << 16 | g << 8 | g, np.abs(c.P[..., axis] - at) < w)
    return L(f)


def ring(y, hw, hd, sq, a0, a1, n, cy=0.0):
    """水平の角丸の輪の一部。0度=前(-Z) 90=右(+X)"""
    q = 2 + 7 * sq
    out = []
    for i in range(n + 1):
        a = math.radians(a0 + (a1 - a0) * i / n)
        x, z = math.sin(a), -math.cos(a)
        f = (abs(x) ** q + abs(z) ** q) ** (-1 / q)
        out.append((x * f * hw, y, z * f * hd + cy))
    return out


def shell(b, secs, mat, a0=0, a1=360, n=16, out=True, **k):
    """secs=[(y, 半幅, 半奥行, 角張り[, 奥ずれ])…] を上から下へ張る"""
    G = np.array([ring(*s[:4], a0, a1, n, s[4] if len(s) > 4 else 0) for s in secs], float)
    i, j = 0, n // 2
    nn = np.cross(G[i + 1, j] - G[i, j], G[i, j + 1] - G[i, j])
    if nn @ (G[i, j] * V(1, 0, 1)) < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    k.setdefault('occlude', False)
    return b.surface(G, mat, two_sided=True, **k)


def tiers(b, secs, rows, flare, mat, a0, a1, n=8, **k):
    """重なって裾の開く板の段（錣・草摺）。secs=(y0, hw, hd, sq), 1段ごとに下がり外へ"""
    y, hw, hd, sq = secs
    for i in range(rows):
        o = i * flare
        shell(b, [(y - i * k.get('pitch', 1.7), hw + o, hd + o, sq), (y - (i + 1) * k.get('pitch', 1.7) - .25, hw + o + flare * 1.35, hd + o + flare * 1.35, sq)], mat, a0, a1, n, density=4)


def panel(b, top, w, h, rows, mat, out, side, flare=.35, bow=.5, n=4):
    """垂れる板（大袖・草摺の一間）。top=上辺の中央、out=外向き、side=横向き。下へ行くほど外へ開き、横に反る"""
    top, out, side = V(top), norm(V(out)), norm(V(side))
    for i in range(rows):
        g = []
        for t, lift in ((i / rows, .0), ((i + 1) / rows + .05, .42)):
            row = []
            for j in range(n + 1):
                u = j / n * 2 - 1
                row.append(top + side * u * w / 2 * (1 + .10 * t) + V(0, -h * t, 0) + out * (flare * i + lift + bow * (1 - u * u)))
            g.append(row)
        G = np.array(g)
        if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]) @ out < 0:
            G = G[:, ::-1]
        b.surface(G, mat, two_sided=True, smooth=False, occlude=False, density=4, name='panel')


def raigai():
    """軽くて速い鎧。板は紺の漆、綴る糸と縁だけが稲妻。肩・ふくらはぎ・錣の端から稲妻の棘が後ろへ流れる。"""
    m = Model('jutsu/raigai', density=4, seed=83, max_size=1024).humanoid()
    bm = bolt_mat(.50, .92, .22)

    # ---- 兜
    head = m['head']
    prof = [(35.2, .9), (34.6, 2.7), (33.4, 4.2), (31.8, 5.0), (30.2, 5.35)]
    dome_ = lacquer(.34)

    def suji(c):       # 筋兜: 天辺から放射に走る筋
        a = np.degrees(np.arctan2(c.P[..., 0], -c.P[..., 2])) % 360
        f = np.abs((a / 22.5) % 1 - .5)
        c.tone += np.where(f > .44, .26, 0) + np.where((f > .36) & (f <= .44), -.12, 0)
        g = 0xEE
        c.put(g << 16 | g << 8 | g, np.abs(c.P[..., 1] - 30.45) < .22)
    shell(head, [(y, r, r, .10) for y, r in prof], dome_ + L(suji), n=16, density=4, name='hachi')
    head.lathe([(0.02, 35.9), (.8, 35.8), (1.15, 35.2), (.9, 34.9)], core(.95), segs=8, density=3, name='tehen')
    # 眉庇
    shell(head, [(30.4, 5.3, 5.3, .10), (29.7, 5.9, 6.9, .05)], lacquer(.40) + rim(1, 29.75, .16), -58, 58, 8, density=4, name='mabizashi')
    # 錣: 三段。後ろと横だけ
    az = lambda c: np.degrees(np.arctan2(c.P[..., 0], -c.P[..., 2])) / 11.5
    for i in range(4):
        o = i * .62
        shell(head, [(30.3 - i * 1.55, 5.25 + o, 5.25 + o, .12), (28.5 - i * 1.55, 5.75 + o * 1.12, 5.85 + o * 1.12, .12)], kozane(30.2 - i * 1.55, 1.75, 1.0, along=az), 72, 288, 14, density=4, name='shikoro')
    # 吹返: 前の端が外へ折れ返る
    fk = lacquer(.42) + tomoe((7.4, 28.6, -2.2), 1.25, axes=(2, 1))
    b = m.bone('fuki_r', 'head', (5.2, 29, -2.2))
    G = np.array([[(5.35, 30.2, -1.0), (6.6, 30.4, -2.0), (7.9, 30.3, -1.7)], [(5.6, 28.6, -1.2), (6.9, 28.5, -2.6), (8.7, 28.4, -2.0)], [(5.9, 27.0, -1.2), (6.9, 26.7, -2.3), (8.3, 26.9, -1.7)]])
    b.surface(G, fk, two_sided=True, smooth=False, occlude=False, density=5, name='fukigaeshi')
    for i, (y, l) in enumerate(((27.6, 6.2), (25.8, 7.6), (24.2, 6.4))):
        q = V(5.2 + i * .5, y, 3.6)
        bolt(m.bone(f'nagare{i}_r', 'head', q, dyn=dict(CLOTH)), q, q + V(2.0, 1.2 - i * .9, l), 1.7, bm, normal=(1, .2, -.3), density=3, name='nagare')

    # ---- 胴
    chest = m['chest']
    dw = kozane(22.6, 1.75, 1.05, along=lambda c: c.P[..., 0] * .95 + c.P[..., 2] * .55)
    mune = lacquer(.36) + tomoe((0, 20.4, 0), 1.9, axes=(0, 1)) + rim(1, 18.0, .18)
    shell(chest, [(23.4, 4.0, 2.75, .45), (21.2, 4.65, 3.35, .45), (17.85, 4.75, 3.45, .45)], mune, -78, 78, 10, density=5, name='munaita')
    shell(chest, [(23.4, 4.0, 2.75, .45), (21.2, 4.65, 3.25, .45), (17.85, 4.75, 3.25, .45)], lacquer(.32) + rim(1, 18.0, .18), 102, 258, 10, density=4, name='seita')
    shell(m['torso'], [(18.3, 4.72, 2.95, .5), (15.2, 4.60, 2.85, .5), (12.4, 4.75, 2.95, .5)], dw, n=16, density=4, name='nagakawa')
    for sx in (0,):       # 肩上
        w = m.bone('wata_r', 'chest', (2.8, 23.6, 0))
        w.surface([[(1.7, 23.0, -2.9), (4.0, 23.0, -2.9)], [(1.7, 24.5, -1.6), (4.3, 24.3, -1.6)], [(1.7, 24.6, 1.6), (4.3, 24.4, 1.6)], [(1.7, 23.0, 2.9), (4.0, 23.0, 2.9)]], lacquer(.40) + rim(0, 4.05, .2), two_sided=True, smooth=False, occlude=False, density=4, name='watagami')
    # 背の雷: 肩甲から三本ずつ、斜め後ろ上へ折れて立つ
    for i, (x, y, dx, dy, dz, w_) in enumerate(((1.7, 22.4, 4.4, 13.0, 8.5, 3.6), (2.9, 20.6, 8.6, 8.6, 9.0, 3.3), (3.1, 18.4, 9.6, 3.0, 8.6, 2.8))):
        q = V(x, y, 2.9)
        bolt(m.bone(f'se{i}_r', 'chest', q, dyn=dict(stiff=.40, damp=.70, grav=0, drag=.45, limit=[20, 20, 18])), q, q + V(dx, dy, dz), w_, bm, normal=(.5, .2, -1), density=3, name='se')

    # ---- 草摺: 前後と左右、七間
    for i, (a, w) in enumerate(((0, 4.2), (52, 3.9), (104, 3.7), (152, 3.6))):
        r = math.radians(a)
        x, z = math.sin(r) * 4.5, -math.cos(r) * 2.95
        o = V(math.sin(r), 0, -math.cos(r) * 1.1)
        s = V(math.cos(r), 0, math.sin(r))
        nm = 'kusa0' if a == 0 else f'kusa{i}_r'
        kb = m.bone(nm, 'hips', (x, 12.4, z), dyn=dict(CLOTH))
        kz = kozane(12.4, 1.75, 1.05, along=lambda c, s=s: c.P[..., 0] * s[0] + c.P[..., 2] * s[2])
        panel(kb, (x, 12.4, z), w, 7.0, 4, kz, o, s, .30, .25, 3)

    # ---- 大袖
    sb = m.bone('sode_r', 'arm_r', (8.0, 23.6, 0), dyn=dict(stiff=.40, damp=.70, grav=.30, drag=.45, limit=[34, 10, 30]))
    panel(sb, (8.7, 24.2, 0), 7.4, 8.6, 5, kozane(24.2, 1.72, 1.05, along=lambda c: c.P[..., 2]), (1, 0, 0), (0, 0, 1), .28, .55, 4)
    sb.surface([[(6.0, 25.0, -3.2), (9.2, 24.3, -3.8)], [(6.0, 25.3, 0), (9.6, 24.5, 0)], [(6.0, 25.0, 3.2), (9.2, 24.3, 3.8)]], lacquer(.42) + rim(0, 9.1, .3), two_sided=True, smooth=False, occlude=False, density=4, name='kanmuri')
    for i, (y, z, l) in enumerate(((24.6, 1.6, 8.0), (22.0, 3.4, 6.6))):
        q = V(9.0, y, z)
        bolt(m.bone(f'katab{i}_r', 'sode_r', q), q, q + V(3.6, 4.6 - 3.2 * i, l), 2.4, bm, normal=(1, .4, -.4), density=3, name='katab')

    # ---- 脛当と膝鎧
    sh = m['shin_r']
    k_ = lacquer(.34) + L(lambda c: c.tone.__iadd__(np.where(np.abs((np.degrees(np.arctan2(c.P[..., 0] - 1.9, -c.P[..., 2])) / 26) % 1 - .5) > .42, .24, 0)))
    G = np.array([[(1.9 + p[0], p[1], p[2]) for p in ring(y, hw, hw + .1, .5, -120, 120, 8)] for y, hw in ((6.6, 2.65), (4.0, 2.75), (.6, 2.6))])
    if np.cross(G[1, 4] - G[0, 4], G[0, 5] - G[0, 4])[2] > 0:
        G = G[:, ::-1]
    sh.surface(G, k_ + rim(1, .8, .2), two_sided=True, smooth=False, occlude=False, density=4, name='suneate')
    dome(sh, (1.9, 6.6, -2.75), (0, .15, -1), 1.9, 1.7, lacquer(.46) + rim(1, 5.3, .2), bulge=.9, seg=3, density=5, name='hiza')
    for i, (y, l) in enumerate(((5.4, 6.0), (3.0, 5.2))):
        q = V(4.4, y, 1.0)
        bolt(m.bone(f'sune{i}_r', 'shin_r', q), q, q + V(1.8, 2.6 - i, l), 1.9, bm, normal=(1, 0, 0), density=3, name='sune')
    # 稲妻が渡る先（左右）
    for sx, n in ((1, 'r'), (-1, 'l')):
        for i, p in enumerate(((6.1, 35.4, 11.4), (11.5, 29.2, 11.9), (12.7, 21.4, 11.5))):
            m.locator(f'spike{i}_{n}', 'chest', V(p) * V(sx, 1, 1))
        m.locator(f'sode_tip_{n}', f'arm_{n}', (10.6 * sx, 15.8, 1))
        m.locator(f'kusa_tip_{n}', 'hips', (6.0 * sx, 5.4, .5))
        m.locator(f'sune_tip_{n}', f'shin_{n}', (4.6 * sx, 1.2, .5))
    return both(m)


def raigai_kote():
    """前腕の籠手。手の甲から肘へ三枚の板が重なり、外側に稲妻の棘が寝る"""
    m = Model('jutsu/raigai_kote', density=5, seed=84, max_size=256)
    f = m.bone('forearm_r', None, (6, 18, 0))
    lam = L(lambda c: None)
    for i, (y0, y1, r0, r1) in enumerate(((19.4, 16.9, 2.95, 2.75), (17.2, 14.8, 2.85, 2.65), (15.1, 12.5, 2.75, 2.62))):
        G = np.array([[(6 + p[0], p[1], p[2]) for p in ring(y, r, r, .62, 0, 360, 12)] for y, r in ((y0, r0), ((y0 + y1) / 2, r0), (y1, r1))])
        if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0])[2] > 0:
            G = G[:, ::-1]

        def seams(c, y1=y1):
            a = np.degrees(np.arctan2(c.P[..., 0] - 6, -c.P[..., 2])) / 30
            k = np.abs(a % 1 - .5)
            c.tone += np.where(k > .42, -.12, 0) + np.where((k < .10) & (c.P[..., 1] > y1 + .8), .40, 0)
        f.surface(G, lacquer(.34) + L(seams) + rim(1, y1 + .16, .18), two_sided=False, smooth=False, occlude=False, density=5, name='kote')
    bm = bolt_mat(.50, .92, .22)
    for i, (y, z, dx, dy, dz) in enumerate(((13.6, -1.2, 2.2, 6.0, 1.0), (15.4, .9, 3.0, 6.4, 1.6), (17.2, 2.0, 2.6, 5.6, 2.6))):
        q = V(8.5, y, z)
        bolt(f, q, q + V(dx, dy, dz), 1.7, bm, normal=(.3, 0, -1) if i != 1 else (.3, 0, 1), density=4, name='toge')
    # 手甲の稲妻紋。一人称で真上から見えるので、大きく一筆で
    bolt(f, (6.7, 19.0, -3.2), (5.4, 12.0, -3.0), 2.0, bolt_mat(.62, .98, .16), normal=(0, 0, -1), density=6, name='mon')
    return both(m)


def raigai_kuwagata():
    m = Model('jutsu/raigai_kuwagata', density=4, seed=85, max_size=256)
    h = m.bone('head', None, (0, 24, 0))
    met = L(lambda c: (c.base(GREY, .68), c.tone.__iadd__(.14 * np.sin(c.P[..., 1] * 1.1 + c.P[..., 0] * .8) - .12 * (np.abs(c.U * 2 - 1) > .7)))[0])
    s = m.bone('tsuno_r', 'head', (1.0, 31.0, -6.0))
    # 鍬形: 稲妻に二度折れて天を指す。先は二股
    pts = [(.8, 30.8, -6.0, 1.8), (5.4, 32.6, -6.4, 2.9), (4.6, 34.8, -6.2, 2.4), (9.4, 37.2, -5.8, 2.8), (8.4, 39.2, -5.4, 2.0), (11.6, 44.6, -4.6, .08)]
    P_, W = np.array([p[:3] for p in pts]), [p[3] for p in pts]
    g = []
    for i, p in enumerate(P_):
        d = norm(P_[min(i + 1, len(P_) - 1)] - P_[max(i - 1, 0)])
        sd = norm(np.cross(d, V(0, 0, 1)))
        g.append([p - sd * W[i] * .5, p + V(0, 0, -.45) * min(1, W[i]), p + sd * W[i] * .5])
    G = np.array(g)
    for sg in (1, -1):
        Q = G.copy()
        if sg < 0:
            Q[:, 1] += V(0, 0, .9)
            Q = Q[:, ::-1]
        s.surface(Q, met, two_sided=True, smooth=False, occlude=False, density=5, name='tsuno')
    bolt(s, (8.4, 37.6, -5.6), (6.4, 42.4, -5.0), 1.6, bolt_mat(.5, .88, .2), normal=(0, 0, -1), density=4, name='mata')
    # 前立: 雷紋の円板
    dome(h, (0, 31.6, -6.2), (0, .12, -1), 2.1, 2.1, met + tomoe((0, 31.6, 0), 1.9, axes=(0, 1)), bulge=.5, seg=5, density=6, name='maedate')
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('tip_' + n, 'head', (11.4 * sx, 44.2, -4.6))
    return both(m)


ALL = {'raigai': raigai, 'raigai_kote': raigai_kote, 'raigai_kuwagata': raigai_kuwagata}
NAVY = (0, 0x050816, .20, 0x0C1838, .38, 0x1C3A78, .55, 0x4C8ADC, .72, 0xAEE0FF, .88, 0xF4FCFF, 1, 0xFFFFFF)
KIN = (0, 0x2A1404, .28, 0x8A4C10, .50, 0xE09A22, .70, 0xFFD860, .88, 0xFFF6C4, 1, 0xFFFFFF)


def view(out):
    from nk import render as R
    os.makedirs(out, exist_ok=True)
    ms = [(ALL[k](), KIN if 'kuwa' in k else NAVY) for k in ALL]
    for m, _ in ms:
        m.finish()
    man = Model('jutsu/_man', density=1, seed=1).humanoid()
    skin = base(.5)
    for b, f, t in (('head', (-4, 24, -4), (4, 32, 4)), ('chest', (-4, 12, -2), (4, 24, 2)), ('arm_r', (4, 12, -2), (8, 24, 2)), ('arm_l', (-8, 12, -2), (-4, 24, 2)), ('leg_r', (0, 0, -2), (4, 12, 2)), ('leg_l', (-4, 0, -2), (0, 12, 2))):
        man[b].box(f, t, skin)
    man.finish()
    me = [(R.Mesh(man),)] + [(fx_mesh(m, r),) for m, r in ms]
    bg = (R.rgb(0x86A8D8), R.rgb(0x5C8A48))
    R.grid([R.render(me, R.Cam(y, p, 84, V(0, 20, 0), 34), (640, 800), ground=False, bg=bg) for y, p in ((25, 6), (0, 0), (90, 2), (205, 12))], 4, f'{out}/raigai.png')


if __name__ == '__main__':
    a = sys.argv[1:]
    if '--view' in a:
        view(a[a.index('--view') + 1])
    else:
        for n_ in a or list(ALL):
            ALL[n_]().save()
