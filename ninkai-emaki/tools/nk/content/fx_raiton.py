"""雷遁の器物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_raiton.py [名前…] [--view 出力先]

raigai            雷鎧。兜・胴・草摺・大袖・脛当。人型の骨にそのまま重なる。
raigai_kote       雷鎧の籠手。一人称の腕にも付くので別の模型にした。
raigai_kuwagata   兜の前立と、稲妻に折れた鍬形。金で染める。
rairyuu           放電流の龍頭。墨の面に稲妻の筋、角も鬣も髭も折れた稲妻。
rairyuu_ashi      その脚一対。三本の鉤爪。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content.fx_beasts import Moves, add, both
from nk.fxkit import *
from nk.mathx import norm, smoothstep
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


# ================================================================ 放電流の龍
def zig(pts, amp, seed=0):
    """点の列を、段ごとに左右へ折って稲妻の道にする"""
    P = [V(p) for p in pts]
    out = [P[0]]
    for i in range(1, len(P) - 1):
        d = norm(P[i + 1] - P[i - 1])
        sd = norm(np.cross(d, V(0, 1, .25)))
        up = np.cross(sd, d)
        k = amp * (1 if i % 2 else -1) * (.8 + .4 * math.sin(seed + i * 2.3))
        out.append(P[i] + sd * k * .55 + up * k)
    return out + [P[-1]]


def on_skin(f, pts, n=7):
    """(z, 度) の折れ線を、面に貼り付いた点の列にする"""
    out = []
    for (z0, a0), (z1, a1) in zip(pts, pts[1:]):
        out += [f.at(z0 + (z1 - z0) * i / n, a0 + (a1 - a0) * i / n) for i in range(n)]
    return out + [f.at(*pts[-1])]


def seam(at=.28, amp=.07, n=3.5, w=.035):
    """筒の側面を縦に走る稲妻"""
    def f(c):
        q = np.abs((c.V * n) % 1 * 2 - 1) - .5
        c.put(0xEEEEEE, np.abs(c.U - at - amp * 2 * q) < w)
    return L(f)


def rairyuu():
    """雷の龍頭。墨を割った黒曜石のような面取り、細く長い口、稲妻に折れた角と鬣。丸みと房は使わない。"""
    m = Model('jutsu/rairyuu', density=3, seed=93, max_size=1024)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -.6, -2.8))
    up = Form([(-34.0, 2.2, 1.3, .9, 1.0, .55), (-32.2, 2.9, 3.1, 2.4, 2.0, .60), (-29.0, 2.6, 3.7, 2.9, 2.3, .60), (-24.0, 1.6, 3.0, 1.9, 1.9, .55), (-18.6, 1.7, 3.9, 2.7, 2.1, .50),
               (-13.6, 2.3, 6.2, 4.4, 2.5, .46), (-8.4, 2.3, 7.6, 5.6, 3.1, .34), (-3.0, 1.4, 7.2, 5.5, 4.2, .16), (2.0, .3, 6.4, 5.8, 5.4, .03), (5.0, 0, 5.9, 5.9, 5.8, 0)])
    lo = Form([(-31.0, -1.6, 1.2, .6, 1.0, .5), (-28.6, -1.9, 2.8, .8, 1.9, .5), (-22.0, -1.9, 2.9, .9, 1.7, .45), (-14.5, -2.1, 4.6, 1.1, 2.3, .36), (-8.0, -2.1, 6.9, 1.4, 3.4, .20),
               (-2.5, -1.5, 7.0, 1.6, 4.2, .08), (3.0, -.9, 5.5, 1.6, 4.8, 0)])
    ink = base(.27) + strokes(5, .08, .5) + add(lambda c: .13 * smoothstep(2.6, 7.4, c.P[..., 1]) + scale_field(c.P[..., 2], c.s, 2.8, 2.8, 5, .10, .04) * smoothstep(-9, -3, c.P[..., 2])) + planes(.20)
    sk = ink
    # 額から鼻先、頬から顎の付け根へ走る稲妻の筋
    vein = [(up, [(-31.6, 178), (-28.4, 164), (-26.0, 179), (-21.6, 160), (-18.8, 178), (-13.0, 160), (-9.6, 176)]),
            (up, [(-30.8, 108), (-27.0, 92), (-24.8, 112), (-19.8, 88), (-17.6, 106), (-11.4, 84), (-9.0, 104), (-4.0, 78), (3.0, 92)]),
            (up, [(-10.0, 146), (-6.0, 126), (-3.6, 142), (2.6, 118)])]
    for f, v in vein:
        sk = sk + glowline(on_skin(f, v), .30, .93, .12)
    for i in range(3):
        z = -25.6 + i * 2.2
        sk = sk + groove([(0, 9, z - 1.0), (1.8, 5.0, z - .1), (4.2 + .3 * i, 2.6, z + 1.7)], .30, .16, .20)
    sk = sk + shade_at((5.4, 4.2, -13.6), 3.0, -.20)
    up.loft(head, sk, segs=12, density=4, caps=(True, False), name='skull')
    jm = ink + glowline(on_skin(lo, [(-28.8, 78), (-24.6, 96), (-21.4, 66), (-15.6, 92), (-12.0, 62), (-5.4, 86), (2.4, 66)]), .30, .92, .12) + shade_at((0, -8, -12), 7, -.08)
    lo.loft(jaw, jm, segs=10, density=4, caps=(True, False), name='jaw')
    # 口の中は墨。畝の間を稲妻が一筋走り、喉の奥だけが白く灯る
    gum = base(.17) + add(lambda c: .10 * np.sin(c.P[..., 2] * 2.1 + np.abs(c.P[..., 0]) * .8) + .62 * smoothstep(-12, -3.6, c.P[..., 2]))
    hot = gum + glowline(on_skin(up, [(-30, 8), (-26, -18), (-22.5, 14), (-18, -16), (-13, 12), (-7, -6)]), .26, .90, .16)
    hot2 = gum + glowline(on_skin(lo, [(-28, 172), (-24, 196), (-19, 166), (-14, 192), (-8, 176)]), .26, .88, .16)
    head.surface([[up.at(z, a, .06) for a in (62, 36, 0, -36, -62)] for z in (-32.2, -26, -19, -12, -5)], hot, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .06) for a in (116, 146, 180, 214, 244)] for z in (-30.0, -24, -17, -10, -3)], hot2, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-5.6, 1.6, -3.6), (5.6, 1.6, -3.6)], [(-3.8, -3.8, -3.6), (3.8, -3.8, -3.6)]], core(.98), two_sided=True, occlude=False, density=1, name='throat')
    # 舌は一筋の稲妻
    tg = m.bone('tongue', 'jaw', (0, -1.2, -10))
    bolt(tg, (0, -1.0, -10), (0, 1.0, -33), 3.6, bolt_mat(.62, .98, .3), normal=(0, 1, 0), steps=4, density=3, name='tongue')

    S = m.bone('side_r', 'head', (0, 0, 0))
    J = m.bone('jside_r', 'jaw', (0, -.6, -2.8))
    ivory = base(.96) + add(lambda c: -.34 * (1 - smoothstep(0, .28, c.V)))
    S.horn([(3.0, .6, -31.0), (4.0, -3.0, -32.0), (4.0, -7.4, -29.4)], 1.05, ivory, segs=4, n=4, density=4)
    S.horn([(4.4, .2, -17.2), (5.4, -2.2, -17.8), (5.4, -5.0, -16.0)], .85, ivory, segs=4, n=3, density=3)
    J.horn([(2.5, -2.0, -28.4), (3.3, 1.2, -29.4), (3.4, 4.8, -28.0)], .90, ivory, segs=4, n=4, density=4)
    for i in range(6):
        z = -27.4 + i * 1.85
        x = up.at(z, 72)[0]
        S.horn([(x, .2, z), (x + .2, -.9, z - .2), (x + .1, -2.0 - .6 * (i % 2), z + .5)], .46, ivory, segs=4, n=2, density=3)
        x = lo.at(z + .9, 112)[0] - .1
        J.horn([(x, -1.7, z + .9), (x + .15, -.4, z + .8), (x + .1, .8 + .5 * (i % 2), z + 1.2)], .42, ivory, segs=4, n=2, density=3)
    # 唇: 面で折った板
    lipm = base(.36) + planes(.18) + add(lambda c: .16 * (c.V < .25))
    zs = np.linspace(-32.4, -8, 9)
    top = [up.at(z, 92, .2) for z in zs]
    bot = [up.at(z, 66, .7) + V(.3, -.5 - 1.0 * (i % 2), 0) for i, z in enumerate(zs)]
    S.surface([top, bot], lipm, two_sided=True, smooth=False, density=3, name='lip')
    # 鼻: 二つの面で立てる
    nm = base(.34) + planes(.22)
    dome(S, (2.9, 4.3, -31.0), (.7, .35, -.55), 1.6, 1.5, nm + shade_at((3.4, 4.2, -32.3), 1.0, -.6), bulge=1.4, seg=3, density=4, name='ala')
    bolt(S, (2.0, 5.2, -30.6), (5.4, 11.0, -24.6), 2.2, bolt_mat(.42, .92, .3), normal=(1, .1, .3), steps=2, density=4, name='nosehorn')
    # 目: 切れ長の窪みと、覆いかぶさる眉の稜線
    ec = up.at(-13.6, 119, .05)
    en = norm(up.n(-13.6, 119) + V(.12, -.12, -.42))
    dome(S, ec, en, 2.7, 1.7, base(.08), bulge=.5, roll=-24, seg=3, density=4, name='socket')
    dome(S, ec + en * .35, en, 2.25, 1.15, eye_mat(iris=.80, pupil=.12, slit=True, white=.98, look=(.18, .05), lid=.22), bulge=.6, roll=-24, seg=4, density=7, name='eye')
    ridge = base(.40) + planes(.24) + add(lambda c: .20 * c.V)
    S.tube([(2.2, 5.8, -19.8), (4.8, 7.6, -16.6), (7.4, 8.4, -12.4), (9.4, 9.0, -7.0), (12.8, 12.2, -2.6)], [.5, 1.7, 1.6, 1.1, .04], ridge, segs=4, n=5, smooth=False, squash=.7, density=3, name='brow')
    S.tube([ec + V(-.8, -1.0, -3.0), ec + V(.6, -1.9, -.4), ec + V(1.2, -1.0, 3.0)], [.1, .7, .1], ridge, segs=4, n=3, smooth=False, density=3)
    bm = bolt_mat(.30, .95, .42)
    bolt(S, (5.6, 8.0, -13.6), (12.4, 15.2, -3.4), 3.0, bm, normal=(-.5, .7, -.4), steps=3, density=3, name='mayu')
    bolt(S, (8.0, 7.2, -10.2), (17.2, 9.0, .6), 2.8, bm, normal=(-.1, .9, -.4), steps=3, density=3, name='mayu')

    # 角: 天へ折れながら伸びる稲妻。枝も鋭く折れる
    def hornp(c):
        c.tone += .46 * c.V ** 1.4 - .10 * (1 - smoothstep(0, .12, c.V))
        g = 0xF0
        c.put(g << 16 | g << 8 | g, np.abs(c.U - .5) < .09 + .10 * c.V)
    am = base(.36) + L(hornp) + planes(.20)
    an = zig([(3.4, 6.4, -6.0), (5.4, 11.0, -2.0), (7.6, 14.0, 4.6), (10.0, 18.0, 10.6), (12.2, 21.6, 17.6), (14.0, 29.0, 23.0)], 1.9, 1)
    S.tube(an, [2.0, 1.7, 1.45, 1.1, .75, .04], am, segs=4, n=5, smooth=False, squash=.62, density=3, name='antler')
    for a, b, w in ((an[1], V(an[1]) + V(1.4, 9.6, -5.4), 2.4), (an[2], V(an[2]) + V(6.4, 9.0, .4), 2.4), (an[3], V(an[3]) + V(-2.6, 9.6, 2.0), 2.0), (an[3], V(an[3]) + V(8.6, 3.6, 6.0), 2.0), (an[4], V(an[4]) + V(5.6, 4.6, 7.0), 1.6)):
        bolt(S, a, b, w, bolt_mat(.42, .97, .4), normal=(.6, .2, -.9), steps=2, thick=.7, density=3, name='tine')
    # 鬣: 稲妻の矢羽を、頬・首・背へ放射に。長短をはっきり付ける
    dy = dict(stiff=.34, damp=.74, grav=0, drag=.5, limit=[24, 24, 22])
    for r, (z, ln, w) in enumerate(((-3.6, 13.0, 4.0), (.8, 18.0, 4.6), (4.6, 15.0, 4.0))):
        for j, a in enumerate((162, 138, 112, 86, 58)):
            if r == 0 and a > 140:
                continue
            p, n = up.at(z, a, -.3), up.n(z, a)
            l = ln * (1.18 if (r + j) % 2 else .78)
            out = .66 - .12 * r
            q = p + (n * out + V(0, .08, 1) * (1 - out * .3)) * l
            bolt(m.bone(f'mane{r}{j}_r', 'head', p, dyn=dict(dy)), p, q, w * (1 if j < 4 else .8), bm, normal=n + V(0, 0, -.7), steps=3, density=3, name='mane')
    for i, (z, h) in enumerate(((-6.6, 7.0), (-2.4, 11.0), (2.0, 13.5), (6.0, 11.0))):
        bolt(m.bone(f'crest_{i + 1}', 'head', (0, 5.6, z), dyn=dict(dy)), (0, 5.4, z), (0, 5.4 + h * .85, z + h * .8), 3.8, bm, normal=(1, 0, 0), steps=3, density=3, name='crest')
    for i, (z, l) in enumerate(((-26.0, 6.0), (-21.0, 9.0), (-15.6, 7.4))):
        p = V(0, lo.at(z, 0)[1] + .3, z)
        bolt(m.bone(f'beard_{i + 1}', 'jaw', p, dyn=dict(dy)), p, p + V(0, -l * .9, l * .75), 2.6, bm, normal=(1, 0, 0), steps=3, density=3, name='beard')
    for i, (z, l) in enumerate(((-12.6, 9.0), (-7.0, 10.0))):
        p = lo.at(z, 52, -.2)
        bolt(m.bone(f'beard{i}_r', 'jaw', p, dyn=dict(dy)), p, p + V(l * .5, -l * .5, l * .9), 3.0, bm, normal=(.7, -.6, -.3), steps=3, density=3, name='beard')
    both(m)
    m.locator('mouth', 'head', (0, -.4, -29))
    m.locator('throat', 'head', (0, -.4, -8))
    m.locator('nose', 'head', (0, 4.0, -33))
    tips = dict(eye=ec + en * 1.1, horn=V(an[-1]), nostril=V(4.0, 3.4, -30.6), brow=V(17.2, 9.0, .6), jowl=lo.at(-7, 90))
    for n, p in tips.items():
        b = 'jaw' if n == 'jowl' else 'head'
        m.locator(n + '_r', b, p)
        m.locator(n + '_l', b, V(p) * V(-1, 1, 1))
    return m


def rairyuu_clips():
    f = Moves('rairyuu/fly', 24, 'loop', (3, 4))
    f.wave('head', (2.6, 4.0, 3.4), 1).wave('jaw', (4.0, 0, 0), 2, .15, mid=(-15, 0, 0)).wave('tongue', (4, 3, 0), 3, .3)
    # 噛み: 引いて大きく開き、駆け抜けざまに閉じる
    b = Moves('rairyuu/bite', 12, 'once', (1, 4))
    b.k(0, head=(4, 0, 0), jaw=(-30, 0, 0), head_pos=(0, 0, 2)).k(2, 'out_cubic', head=(18, 0, 0), jaw=(-58, 0, 0), head_pos=(0, 1.5, 3)).k(3.4, 'in_cubic', head=(-10, 0, 4), jaw=(2, 0, 0), head_pos=(0, -1, -6))
    b.k(5.0, 'out_quad', head=(-13, 0, -7), jaw=(-5, 0, 0)).k(6.6, head=(-9, 0, 8), jaw=(0, 0, 0)).k(12, 'inout_sine', head=(0, 0, 0), jaw=(-13, 0, 0), head_pos=(0, 0, 0))
    # 咆哮: 息を呑み、天を裂く。最後の姿のまま震え続ける
    r = Moves('rairyuu/roar', 24, 'hold', (2, 4))
    r.k(0, head=(0, 0, 0), jaw=(-10, 0, 0), head_pos=(0, 0, 0)).k(4, 'inout_sine', head=(-20, 0, 0), jaw=(0, 0, 0), head_pos=(0, -1.4, 5)).k(6.5, 'out_expo', head=(20, 0, 0), jaw=(-56, 0, 0), head_pos=(0, 1.6, -6), tongue=(-14, 0, 0))
    for i in range(11):
        s = 1 if i % 2 else -1
        r.k(8 + i * 1.6, 'inout_sine', head=(18 + s * 1.4, s * 3.0, s * 2.6), jaw=(-55 + s * 4, 0, 0), tongue=(-12 + s * 6, s * 5, 0), head_pos=(0, 1.4, -5.6 + s * .4))
    return [f, b, r]


def rairyuu_ashi():
    """脚一対。面で折った腕と、宙を掴む三本の鉤爪。肘から後ろへ稲妻が流れる"""
    m = Model('jutsu/rairyuu_ashi', density=3, seed=94, max_size=512)
    b = m.bone('body')
    A = m.bone('arm_r', 'body', (4.6, -2.4, 0))
    F = m.bone('fore_r', 'arm_r', (12.4, -5.4, 7.0))
    H = m.bone('hand_r', 'fore_r', (17.4, -11.4, -4.6))
    sc = base(.30) + strokes(4, .08, .6) + planes(.22)
    A.tube([(3.0, -1.4, -1.0), (7.8, -2.6, 2.6), (12.4, -5.4, 7.0)], [3.6, 3.0, 1.5], sc + seam(.25) + seam(.70), segs=5, n=4, smooth=False, density=3, name='arm')
    F.tube([(12.2, -5.2, 7.4), (14.8, -7.4, 2.4), (17.4, -11.4, -4.6)], [1.4, 2.3, 1.2], sc + seam(.25) + seam(.70), segs=5, n=4, smooth=False, density=3, name='fore')
    c0 = V(17.6, -11.8, -5.6)
    dome(H, c0 + V(0, .5, .8), (.15, .9, -.4), 2.4, 2.4, base(.34) + planes(.24), bulge=1.2, seg=3, density=3, name='palm')
    dome(H, c0 + V(0, .4, .8), (-.15, -.9, .4), 2.3, 2.3, base(.24) + planes(.14), bulge=1.0, seg=3, density=3, name='pad')
    claw = base(.97) + add(lambda c: -.45 * (1 - smoothstep(0, .30, c.V)))
    for i, (yaw, ln) in enumerate(((-44, 4.6), (-4, 5.8), (36, 5.0), (168, 3.8))):
        a = math.radians(yaw)
        d = V(math.sin(a), 0, -math.cos(a))
        k1, k2, k3 = c0 + d * 1.5, c0 + d * (1.5 + ln * .5) + V(0, 2.2, 0), c0 + d * (1.5 + ln) + V(0, .1, 0)
        g = m.bone(f'finger{i}_r', 'hand_r', k1)
        g.tube([k1, k2, k3], [1.2, 1.15, .9], sc, segs=4, n=2, smooth=False, density=3, name='finger')
        g.horn([k3 - d * .4, k3 + d * 3.0 + V(0, -.6, 0), k3 + d * 4.4 + V(0, -5.4, 0)], 1.05, claw, segs=4, n=4, density=4, name='claw')
    bm = bolt_mat(.30, .95, .42)
    dy = dict(stiff=.34, damp=.74, grav=0, drag=.5, limit=[24, 24, 22])
    for i, (p, q, w) in enumerate((((12.0, -4.6, 7.0), (17.4, 1.6, 21.0), 4.2), ((12.6, -6.0, 6.6), (18.0, -8.2, 17.0), 3.4), ((7.4, -1.0, 2.4), (11.6, 5.0, 12.0), 3.6))):
        bolt(m.bone(f'hire{i}_r', 'arm_r', p, dyn=dict(dy)), p, q, w, bm, normal=(.8, .5, -.2), density=3, name='hire')
    both(m)
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('claw_' + n, 'hand_' + n, (17.6 * sx, -16, -15))
        m.locator('elbow_' + n, 'arm_' + n, (17.4 * sx, 1.6, 21.0))
    return m


def rairyuu_ashi_clips():
    w = Moves('rairyuu_ashi/drift', 24, 'loop', (3, 4))
    for sd, ph in (('r', 0), ('l', .5)):
        w.wave('arm_' + sd, (17, 7, 6), 1, ph, mid=(12, 0, 0)).wave('fore_' + sd, (18, 0, 0), 1, ph + .16, mid=(-6, 0, 0)).wave('hand_' + sd, (20, 0, 0), 1, ph + .3, mid=(6, 0, 0))
        for i in range(4):
            w.wave(f'finger{i}_' + sd, (9, 0, 0), 1, ph + .4 + i * .05)
    return [w]


def rairyuu_skins():
    """墨の鱗。縁だけが細く光る。腹は一枚ずつの板の継ぎ目が光る"""
    back_skin('jutsu/rairyuu_se', 128, 128, pitch=32, width=26, seed=9, d=.20, keel=.05, tone=.30, flank=-.06)
    belly_skin('jutsu/rairyuu_hara', 64, 64, 2, d=.26, lit=.30)

    def hire(x, up, w, h, n=3):
        """背びれ: 後ろへ倒れながら二度折れる稲妻の板。大小を交互に、根元は墨、芯は白"""
        p_, t = w / n, up / h
        k = np.floor(x / p_)
        u = x / p_ - k
        big = np.where(k % 3 == 1, .72, 1.0)
        q = np.clip(t / big, 0, 1.2)
        mid = .20 + .52 * q + np.interp(q, (0, .34, .40, .68, .74, 1.0), (0, .14, -.10, .10, -.06, .06))
        wide = np.interp(q, (0, .34, .40, .68, .74, 1.0, 1.01), (.27, .13, .20, .07, .12, .012, 0))
        d = np.abs(u - mid) / np.maximum(wide, 1e-3)
        a = (d < 1) & (q < 1)
        web = t < .13
        tone = .26 + .52 * q ** 1.3 + np.where(d < .28, .34, 0) + np.where(d > .74, .12, 0)
        return np.where(a, tone, .24), a | web
    fin_skin('jutsu/rairyuu_hire', 144, 64, hire)


ALL = {'raigai': raigai, 'raigai_kote': raigai_kote, 'raigai_kuwagata': raigai_kuwagata, 'rairyuu': rairyuu, 'rairyuu_ashi': rairyuu_ashi}
CLIPS = {'rairyuu': rairyuu_clips, 'rairyuu_ashi': rairyuu_ashi_clips}
SKINS = {'rairyuu': rairyuu_skins}
NAVY = (0, 0x050816, .20, 0x0C1838, .38, 0x1C3A78, .55, 0x4C8ADC, .72, 0xAEE0FF, .88, 0xF4FCFF, 1, 0xFFFFFF)
KIN = (0, 0x2A1404, .28, 0x8A4C10, .50, 0xE09A22, .70, 0xFFD860, .88, 0xFFF6C4, 1, 0xFFFFFF)


def view(out):
    from nk import render as R
    os.makedirs(out, exist_ok=True)
    ms = [(ALL[k](), KIN if 'kuwa' in k else NAVY) for k in ALL if k.startswith('raigai')]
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


SUMI = (0, 0x040308, .22, 0x0C0A18, .36, 0x1C1838, .50, 0x3E3F86, .64, 0x8A9CF0, .78, 0xDCE8FF, .9, 0xFFFFFF, 1, 0xFFFFFF)


def view_ryuu(out):
    from nk.content import fx_beasts as B
    os.makedirs(out, exist_ok=True)
    from nk import fxkit
    fxkit.RAMPS['sumi'] = SUMI
    B.BEASTS['rairyuu'] = (rairyuu, rairyuu_clips, None, 'sumi')
    B.BEASTS['rairyuu_ashi'] = (rairyuu_ashi, rairyuu_ashi_clips, None, 'sumi')
    B.STUB.add('rairyuu')
    B.QUICK = '--quick' in sys.argv
    for n in ('rairyuu', 'rairyuu_ashi'):
        B.view(n, out)


if __name__ == '__main__':
    a = sys.argv[1:]
    if '--ryuu' in a:
        view_ryuu(a[a.index('--ryuu') + 1])
        sys.exit()
    if '--view' in a:
        view(a[a.index('--view') + 1])
    else:
        for n_ in a or list(ALL):
            ALL[n_]().save()
            for c_ in CLIPS.get(n_, list)():
                c_.clip().save()
            SKINS.get(n_, list)()
