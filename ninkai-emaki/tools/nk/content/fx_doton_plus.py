"""土遁の追加の術の形: 国引きの岬、将棋の駒、鹿威し、縄文の壺 ほか。

    python3 tools/nk/content/fx_doton_plus.py [名前…] [--view 出力.png]

角岩の寄せ木は fx_doton_iwa.Kumi の約束のまま（Iwakumi が読む）。"loose" 番目から先の塊は、組んだ絵には入れず一つずつ動かす（松など）。
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from fx_doton import OUT, V, curve, norm  # noqa: E402
from fx_doton_iwa import KAMI, KURO, KUTI, LEAF, NAWA, ROCK, SHU, SOIL, TURF, WOOD, Kumi, pine, solid, voronoi  # noqa: E402


class Kumi2(Kumi):
    loose = None

    def write(self, name, **kw):
        super().write(name, **kw)
        if self.loose is not None:
            p = f'{OUT}/{name}.json'
            o = json.load(open(p))
            o['loose'] = self.loose
            json.dump(o, open(p, 'w'), separators=(',', ':'))
        return self


def lerp_table(t, x):
    a, b = zip(*sorted(t))
    return float(np.interp(x, a, b))


# ================================================================ 国引き: 霧の海を渡ってくる岬
WIDE = [(11, .3), (10, 1.2), (8.5, 2.2), (6, 3.5), (3, 4.8), (0, 6.0), (-5, 7.2), (-10, 7.4), (-14, 6.4), (-16, 4.5)]
HIGH = [(11, 5.2), (9, 5.6), (6.5, 5.9), (4, 5.3), (1, 6.8), (-2, 9.8), (-5, 10.4), (-8, 8.4), (-11, 6.2), (-14, 4.0), (-16, 2.5)]


def out_at(z, side):
    """岸の線の、外を向いた向き"""
    dw = (lerp_table(WIDE, z + .4) - lerp_table(WIDE, z - .4)) / .8
    return norm(V(side, 0, -dw))


def hut(s, g, at, yaw, k):
    """茅葺きの漁師小屋。桁行 1.5k 梁間 1.1k"""
    a = math.radians(yaw)
    X, Z, Y = V(math.cos(a), 0, -math.sin(a)), V(math.sin(a), 0, math.cos(a)), V(0, 1, 0)
    s.box(g, SHU, at + Y * .35 * k, (.70 * k, .38 * k, .48 * k), yaw, 0, .8, .95)
    s.box(g, KURO, at + Y * .30 * k + Z * .47 * k, (.20 * k, .30 * k, .03 * k), yaw, 0, .8, .5)
    c = at + Y * .62 * k
    n1, n2 = norm(Z * 1.0 + Y * .95), norm(-Z * 1.0 + Y * .95)
    e1, e2 = norm(X * 1.0 + Y * .55), norm(-X * 1.0 + Y * .55)
    ps = [(n1, n1 @ c + .50 * k), (n2, n2 @ c + .50 * k), (e1, e1 @ c + .74 * k), (e2, e2 @ c + .74 * k), (-Y, -(Y @ c) + .02 * k)]
    s.block(g, NAWA, ps, .7, lambda p: .72 + .28 * min(1, max(0, (p[1] - c[1]) / (.6 * k))))
    top = c + Y * .70 * k
    s.tube(g, WOOD, [top - X * .52 * k, top + X * .52 * k], .07 * k, 5)
    for i in (-1, 0, 1):
        q = top + X * .34 * k * i
        s.tube(g, WOOD, [q - Z * .16 * k + Y * .14 * k, q + Z * .16 * k - Y * .13 * k], .028 * k, 4, 1, False)
        s.tube(g, WOOD, [q + Z * .16 * k + Y * .14 * k, q - Z * .16 * k - Y * .13 * k], .028 * k, 4, 1, False)


def toumyoudai(s, g, at, k):
    """灯明台: 石積みの台に木の櫓、四方を障子で囲った灯。棟の低い瓦屋根"""
    Y = V(0, 1, 0)
    ps = []
    for a in range(4):
        t = a * math.pi / 2 + .5
        n = norm(V(math.sin(t), .20, math.cos(t)))
        ps.append((n, n @ at + .62 * k))
    ps += [(Y, (at + Y * .95 * k) @ Y), (-Y, -(at - Y * 1.2 * k) @ Y)]
    s.block(g, ROCK, ps, .6, lambda p: 1.05)
    y = math.degrees(.5)
    X, Z = V(math.cos(.5), 0, -math.sin(.5)), V(math.sin(.5), 0, math.cos(.5))
    for i in (-1, 1):
        for j in (-1, 1):
            s.tube(g, WOOD, [at + X * i * .40 * k + Z * j * .40 * k + Y * .9 * k, at + X * i * .30 * k + Z * j * .30 * k + Y * 2.7 * k], .055 * k, 4)
    for h in (1.25, 1.75, 2.15):
        w = .42 - .05 * (h - .9)
        for i in (-1, 1):
            s.tube(g, WOOD, [at + X * i * w * k - Z * w * k + Y * h * k, at + X * i * w * k + Z * w * k + Y * h * k], .035 * k, 4, 1, False)
            s.tube(g, WOOD, [at + Z * i * w * k - X * w * k + Y * h * k, at + Z * i * w * k + X * w * k + Y * h * k], .035 * k, 4, 1, False)
    s.box(g, WOOD, at + Y * 2.12 * k, (.46 * k, .05 * k, .46 * k), y, 0, .6)
    s.box(g, KAMI, at + Y * 2.44 * k, (.27 * k, .27 * k, .27 * k), y, 0, .6, 1.3)
    c = at + Y * 2.74 * k
    ps = [(norm(V(math.sin(t), 1.15, math.cos(t))), norm(V(math.sin(t), 1.15, math.cos(t))) @ c + .34 * k) for t in (.5, .5 + math.pi / 2, .5 + math.pi, .5 + math.pi * 1.5)] + [(-Y, -(c @ Y) + .02 * k)]
    s.block(g, KURO, ps, .5)
    s.tube(g, KURO, [c + Y * .42 * k, c + Y * .72 * k], [.05 * k, .02 * k], 5)
    return at + Y * 2.44 * k


def boat(s, g, at, yaw, k):
    """浜に上げた小舟"""
    a = math.radians(yaw)
    X, Z = V(math.cos(a), 0, -math.sin(a)), V(math.sin(a), 0, math.cos(a))
    n = 7
    ring = []
    for i in range(n):
        t = i / (n - 1) * 2 - 1
        w, h = .34 * k * (1 - abs(t) ** 2.4) + .03 * k, .28 * k * (.75 + .6 * t * t)
        ring.append([at + Z * t * 1.15 * k + X * q * w + V(0, y, 0) for q, y in ((-1, h), (-.55, .02), (.55, .02), (1, h))])
    for i in range(n - 1):
        for j in range(3):
            q = [ring[i][j], ring[i][j + 1], ring[i + 1][j + 1], ring[i + 1][j]]
            m = norm(np.cross(q[2] - q[0], q[3] - q[1]))
            uv = [(j / 3, 0), ((j + 1) / 3, 0), ((j + 1) / 3, .3), (j / 3, .3)]
            s.quad(g, WOOD, q, uv, m if m[1] < 0 else -m, .9)
            s.quad(g, WOOD, [p + V(0, .012, 0) for p in q], uv, -(m if m[1] < 0 else -m), .6)


def misaki():
    """長さ 27・幅 15・高さ 11（描く時に2倍）。+Z が舳先。y=0 が海面。柱のような岩（柱状節理）が舳先を固め、奥へ行くほど土と草"""
    s = Kumi2(907)
    r = s.r
    sites, lim, tag_ = [], [], []

    def cliff(p, o, tilt, flat, top, y0):
        pl = []
        for w in (-26, 0, 26):
            b = math.atan2(o[0], o[2]) + math.radians(w + r.uniform(-6, 6))
            n = norm(V(math.sin(b), tilt + r.uniform(-.04, .06), math.cos(b)))
            pl.append((n, n @ (p + V(0, y0, 0)) + (0 if w == 0 else .25), 'cliff'))
        n = norm(V(o[0] * flat, 1, o[2] * flat) + r.normal(0, .035, 3))
        pl.append((n, n @ V(p[0] * .8, top, p[2]), 'ledge'))
        pl.append((V(0, -1, 0), 2.4, 'root'))
        return pl

    # 舳先の芯
    for z in (8.6, 6.4, 4.0, 1.6):
        w, h = lerp_table(WIDE, z), lerp_table(HIGH, z)
        for sd in (-1, 1):
            o = out_at(z, sd)
            c = V(sd * w * .42, h * .5, z)
            sites.append(c)
            lim.append(cliff(V(sd * (w - .55), 0, z), o, -.16, .05, h + r.uniform(-.25, .25), 3.0))
            tag_.append(1)
    # 胴: 海から三段に登る
    for z in (-1.0, -3.6, -6.4, -9.2, -12.0, -14.6):
        w, h = lerp_table(WIDE, z), lerp_table(HIGH, z)
        for f, q, y in ((1.0, .26, .8), (.70, .60, 3.4), (.40, .92, 6.4)):
            if y > h:
                continue
            for sd in (-1, 1):
                o = norm(out_at(z, sd) + (V(0, 0, -1.2) if z < -14 else 0))
                zz = z + r.uniform(-.5, .5)
                c = V(sd * w * f * .74, min(y, h * .7), zz)
                sites.append(c)
                lim.append(cliff(V(sd * w * f * r.uniform(.93, 1.05), 0, zz), o, r.uniform(.12, .30), .16, h * q + r.uniform(-.4, .4), y * .5))
                tag_.append(0)
    sites = np.array(sites)

    def skin(prow):
        def f(n, tag):
            if tag == 'in':
                return KUTI, 6.0, .5
            if tag == 'ledge':
                return TURF, 1.5, 1.0
            if tag == 'root':
                return SOIL, 3.0, .5
            return ROCK, 1.7, lambda p: min(1, .40 + .30 * max(0, p[1] + .4)) * (.86 + .14 * min(1, max(0, p[1] / 7))) * (1 - .12 * (math.sin(p[1] * 2.1 + p[2] * .35) > .6)) * (1 - .10 * (math.sin(p[2] * 5.3 + p[0]) > .7))
        return f

    walls = [lim[i] + voronoi(sites, i, 26, -.01) for i in range(len(sites))]

    def open_at(p, own):
        return p[1] > -1.2 and not any(j != own and all(w[0] @ p < w[1] for w in walls[j]) for j in range(len(walls)))

    tops = []
    for i, c in enumerate(sites):
        g = s.group(c)
        pl = walls[i]
        body = solid(pl)
        for q, n, t in body:
            if t == 'root':
                continue
            if t == 'in':
                # 隣の塊に隠れて見えない面は書かない
                m = np.mean(q, 0)
                if not any(open_at(m * .15 + p * .85 + n * .06, i) for p in q) and not open_at(m + n * .06, i):
                    continue
                t = 'cliff'
            mm, gg, ss = skin(tag_[i])(n, t)
            s.poly(g, mm, q, n, gg, ss)
        fs = [(q, n) for q, n, t in body if t == 'ledge']
        if fs:
            q = np.array(fs[0][0])
            tops.append((g, q.mean(0), q, tag_[i]))

    # 柱状節理: 舳先をぐるりと固める六角の柱。海から外へ反って立つ。前の列は折れて低い
    path = [(sd, z) for sd in (-1, 1) for z in np.arange(10.6, -.6, -.92)]
    for row in range(2):
        for sd, z in path:
            z = z + r.uniform(-.16, .16) - .45 * row
            w, h, o = lerp_table(WIDE, z), lerp_table(HIGH, z), out_at(z, sd)
            tip = min(1, max(0, (z + .5) / 7))
            k = r.uniform(.84, 1.06) if row == 0 else r.uniform(.16, .62) * (1 - .25 * tip)
            if row and r.random() < .2:
                continue
            rad = r.uniform(.50, .70)
            b = V(sd * w, 0, z) + o * (.42 * row + .10)
            lean = o * (.26 * tip + .04)
            p0, p1 = b - lean * 2.6 + V(0, -1.4, 0), b + lean * (h * k - 1.6) + V(0, h * k, 0)
            ax = norm(p1 - p0)
            x = norm(np.cross(ax, o))
            y = np.cross(x, ax)
            t0 = r.uniform(0, 1.05)
            pl = []
            for j in range(6):
                a = j * math.pi / 3 + t0
                n = norm(x * math.cos(a) + y * math.sin(a) + r.normal(0, .02, 3))
                pl.append((n, n @ p0 + rad, 'side'))
            nt = norm(ax + r.normal(0, .10 if row == 0 else .28, 3))
            pl += [(nt, nt @ p1, 'cap'), (V(0, -1, 0), 1.2, 'low')]
            g = int(np.argmin(np.linalg.norm(sites - V(b[0], h * .4, b[2]), axis=1)))
            grass = row == 0 and k > .93
            tone = r.uniform(.86, 1.08)

            def sk(n, tag, grass=grass, tone=tone, h=h * k):
                if tag == 'low':
                    return KUTI, 9, .3
                if tag == 'cap':
                    return (TURF, 1.0, 1.0) if grass else (ROCK, 1.0, 1.1 * tone)
                # 海面の近くは濡れて黒い。柱の途中に横の割れ目
                return ROCK, 1.55, lambda p: tone * min(1, .34 + .34 * max(0, p[1] + .3)) * (1 - .16 * (math.sin(p[1] * 3.1 + z * 2) > .82))
            faces = [f for f in pl]
            for q, n, *tag in solid_out(pl, o):
                m, gg, ss = sk(n, *tag)
                s.poly(g, m, q, n, gg, ss)
            del faces

    # 洞門: 舳先の左から海へ跨ぐ岩の門
    arch = [V(-2.6, 4.6, 7.2), V(-4.4, 4.7, 7.9), V(-6.0, 3.7, 8.5), V(-6.9, 2.0, 8.9), V(-7.2, .2, 9.0), V(-7.2, -1.4, 9.0)]
    near = int(np.argmin(np.linalg.norm(sites - V(-2, 3, 7), axis=1)))
    for i, c in enumerate(arch):
        q = (1.35, 1.15, 1.05, 1.0, 1.15, 1.4)[i]
        s.chunk(near, ROCK, c, (q, q * (1.0 if i < 3 else 1.25), q * .95), 13, 1.0, lambda p: min(1, .36 + .34 * max(0, p[1] + .3)), .16, skin=lambda n: (TURF, 1, 1) if n[1] > .86 and i < 3 else (ROCK, 1.0, lambda p: min(1, .36 + .34 * max(0, p[1] + .3))))
    # 沖の立ち岩
    for x, z, h, q in ((5.4, 8.6, 2.6, .8), (6.4, 6.6, 1.3, .7), (-8.6, 6.2, 1.4, .8), (4.4, 10.4, 1.0, .55)):
        s.chunk(near, ROCK, V(x, h * .35, z), (q, h, q), 12, 1.0, lambda p: min(1, .36 + .40 * max(0, p[1] + .2)), .14)

    # 綱を掛ける角岩: 舳先の上に立つ、注連縄を巻いた岩
    horn = V(-.1, 5.7, 7.3)
    g = int(np.argmin(np.linalg.norm(sites - horn, axis=1)))
    s.chunk(g, ROCK, horn + V(0, 1.3, 0), (1.0, 2.5, .92), 13, 1.0, 1.05, .12)
    for j in range(3):
        k = 14
        c = horn + V(0, .95 + .40 * j, 0)
        s.tube(g, NAWA, [c + V(math.cos(i / k * 6.2832) * (1.10 - .02 * j), .05 * math.sin(i * 1.3 + j), math.sin(i / k * 6.2832) * (1.02 - .02 * j)) for i in range(k + 1)], .23, 5, 1, False)
    # 灯明台は中腹の見晴らしに
    lamp_g, lamp_m = min(((t[0], t[1]) for t in tops if t[3] == 0 and t[1][0] > 0 and t[1][1] > 5.0), key=lambda t: -t[1][2])
    lamp = toumyoudai(s, lamp_g, lamp_m + V(0, -.15, 0), 1.0)
    # 漁師の家なみ: 左の低い段
    low = sorted([t for t in tops if t[3] == 0 and t[1][1] < 3.4 and t[1][0] < 0], key=lambda t: -t[1][2])
    for i, t in enumerate(low[:4]):
        m = t[1]
        for j in range(2 if i < 3 else 1):
            p = m + V(r.uniform(-.3, .3), -.08, (-.75, .75)[j] + r.uniform(-.2, .2))
            hut(s, t[0], p, r.uniform(70, 110), r.uniform(.80, 1.0))
        if i in (0, 2):
            e = t[2][np.argmin(t[2][:, 0])]
            boat(s, t[0], m * .35 + e * .65 + V(0, .02, 0), r.uniform(-25, 25), .8)
    # 参道の石段と、段を繋ぐ道
    s.loose = len(s.groups)
    # 松: 風に撫でられて、みな奥へ傾く。塊ごとに揺らす
    spots = []
    for g, m, q, prow in sorted(tops, key=lambda t: t[1][2]):
        for i in range(len(q)):
            e = q[i] * .72 + m * .28
            if any(np.linalg.norm((e - o) * V(1, .5, 1)) < 1.7 for o in spots) or np.linalg.norm(e - lamp_m) < 1.5 or (m[0] < 0 and m[1] < 3.4 and prow == 0 and m[2] > -9) or np.linalg.norm(e - horn) < 2.6 or (e[2] > 6 and abs(e[0]) < 1.6):
                continue
            spots.append(e)
    r.shuffle(spots)
    big = V(1.5, 5.4, 8.9)
    spots = [big] + sorted(spots, key=lambda p: -p[2])[:17]
    for i, e in enumerate(spots):
        g = s.group(e)
        o = norm(V(e[0], 0, 0) + V(0, 0, 1e-3))
        if i == 0:
            pine(s, g, e, V(.75, 0, .95), 3.4)
        else:
            pine(s, g, e, V(0, 0, -.55) + o * r.uniform(0, .25), r.uniform(1.7, 2.9) * (1.12 if e[1] > 6 else 1))
    # 奥のちぎれた端: 引き剝がされた土と、垂れた根
    for i in range(16):
        x = r.uniform(-5, 5)
        b = V(x, r.uniform(.4, 2.6), -15.2 - r.uniform(0, .8))
        g = int(np.argmin(np.linalg.norm(sites - b, axis=1)))
        s.chunk(g, SOIL, b, (r.uniform(.6, 1.4), r.uniform(.5, 1.2), r.uniform(.6, 1.0)), 9, 1.4, .85)
    print('綱', horn + V(0, 1.35, 1.0), '灯', lamp, '松', len(spots), 'loose', s.loose)
    return s


def solid_out(planes, o):
    """外から見える面だけ"""
    return [f for f in solid(planes) if f[2] in ('cap',) or f[1] @ o > -.35 and f[2] == 'side']


def kui():
    """綱を結ぶ大杭。高さ 4.6・太さ .9。頭は鉋で面を取り、打ち傷。注連縄と紙垂、ぐるりに土の盛り上がり"""
    s = Kumi2(313)
    r = s.r
    g = s.group((0, 2, 0))
    k = 10
    pl = []
    for i in range(k):
        a = i / k * 2 * math.pi
        n = norm(V(math.sin(a), .035, math.cos(a)))
        pl.append((n, .62 + r.uniform(-.02, .02), 'side'))
        n = norm(V(math.sin(a), 1.0, math.cos(a)))
        pl.append((n, n @ V(math.sin(a) * .46, 4.05, math.cos(a) * .46), 'bevel'))
    pl += [(V(0, 1, 0), 4.12, 'top'), (V(0, -1, 0), 1.6, 'low')]
    s.block(g, WOOD, pl, skin=lambda n, t: (WOOD, .9, lambda p: .72 + .28 * min(1, max(0, p[1] / 1.4))) if t == 'side' else (SHU, .7, 1.05) if t in ('bevel', 'top') else (WOOD, 2, .3))
    for j, y in ((0, 3.30), (1, 3.52)):
        q = [V(math.cos(i / 16 * 6.2832) * .66, y + .04 * math.sin(i * 2.3 + j), math.sin(i / 16 * 6.2832) * .66) for i in range(17)]
        s.tube(g, NAWA, q, .12, 5, 1, False)
    for i in range(6):
        a = i / 6 * 2 * math.pi + .3
        o, t = V(math.cos(a), 0, math.sin(a)), V(-math.sin(a), 0, math.cos(a))
        for j in range(3):
            c = o * (.76 + .015 * j) + t * (.09 if j % 2 else -.02) + V(0, 3.24 - .25 * j, 0)
            for f in (1, -1):
                s.quad(g, KAMI, [c - t * .12 + o * .006 * f, c + t * .12 + o * .006 * f, c + t * .12 - V(0, .27, 0) + o * .006 * f, c - t * .12 - V(0, .27, 0) + o * .006 * f], [(0, 0), (1, 0), (1, 1), (0, 1)], o * f)
    for i in range(9):
        a = i / 9 * 2 * math.pi + r.uniform(-.2, .2)
        s.chunk(g, SOIL if i % 3 else ROCK, V(math.sin(a) * .95, .02, math.cos(a) * .95), (r.uniform(.28, .46), r.uniform(.2, .36), r.uniform(.28, .42)), 9, .7)
    return s


# ================================================================ 将棋倒し: 石の駒
def koma():
    """高さ1の駒。+Z が表。下が厚く上が薄い。割れ目の入った九つの塊"""
    s = Kumi2(515)
    r = s.r
    H, W0, W1, SH, T0, T1 = 1.0, .425, .335, .80, .135, .075
    side = [norm(V(q, (W0 - W1) / SH, 0)) for q in (1, -1)]
    pl = [(n, n @ V(q * W0, 0, 0)) for n, q in zip(side, (1, -1))]
    for q in (1, -1):
        n = norm(V(q * (H - SH), W1, 0))
        pl.append((n, n @ V(0, H, 0)))
    for q in (1, -1):
        n = norm(V(0, (T0 - T1) / H, q))
        pl.append((n, n @ V(0, 0, q * T0)))
    pl.append((V(0, -1, 0), 0))
    base = len(pl)
    # 角の欠け
    for at, n, d in ((V(W0, 0, T0), V(1, -.5, .8), .035), (V(-W0, .0, T0), V(-1, -.7, .7), .05), (V(W1, SH, T1), V(1, .4, .9), .03), (V(-W1, SH, -T1), V(-1, .3, -.8), .04), (V(0, H, T1), V(.15, 1, .6), .03), (V(-.40, .34, T0), V(-1, .1, 1.1), .028), (V(.37, .55, T0), V(1, -.1, 1.2), .022)):
        n = norm(n)
        pl.append((n, n @ at - d, 'chip'))
    pts = np.array([V(-.24, .16, 0), V(.10, .12, .02), V(.30, .24, -.02), (-.20, .44, 0), (.12, .40, .01), (.24, .62, 0), (-.10, .70, 0), (.06, .90, 0), (-.28, .82, 0)], float)
    for i, c in enumerate(pts):
        g = s.group(c)
        body = [(n, d, *t) if t else (n, d, 'face') for n, d, *t in pl] + voronoi(pts, i, 8, 0)

        def skin(n, tag):
            if tag == 'in':
                return KUTI, .30, .8
            if tag == 'chip':
                return KUTI, .30, 1.05
            return ROCK, .25, lambda p: min(1, .62 + .9 * p[1]) * (1 - .10 * (math.sin(p[1] * 31 + p[0] * 7) > .8))
        s.block(g, ROCK, body, skin=skin)
    return s


# ================================================================ 大鹿威し
def shishi():
    """塊0=竹（支点が原点、+Z が口、長さ7） 1=支え 2=打たれる石 3=筧と水鉢の岩。支点の高さは 2.4、地面は y=-2.4"""
    s = Kumi2(626)
    r = s.r
    g = s.group((0, 0, 0))
    R, k = .46, 14
    zs = [-3.2, -2.05, -.85, .40, 1.62, 2.80]
    # 節ごとに少し太さが違う。口は斜めに削いである
    def ringat(z, q, cut=0.0):
        return [V(math.sin(a) * q, math.cos(a) * q, z - cut * (math.cos(a) * .5 + .5) * 1.5) for a in np.arange(k) / k * 2 * math.pi]
    prof = []
    for i, z in enumerate(zs):
        prof += [(z, R * 1.0, 0), (z + .05, R * 1.10, 0), (z + .13, R * 1.03, 0)]
        if i < len(zs) - 1:
            prof.append(((z + zs[i + 1]) / 2, R * .965, 0))
    prof.append((3.9, R * .98, 1.0))
    rings = [ringat(z, q, c) for z, q, c in prof]
    for i in range(len(rings) - 1):
        node = prof[i][1] > R * 1.05 or prof[i + 1][1] > R * 1.05
        for j in range(k):
            a, b, c, d = rings[i][j], rings[i][(j + 1) % k], rings[i + 1][(j + 1) % k], rings[i + 1][j]
            m = (a + b + c + d) / 4
            n = norm(V(m[0], m[1], 0))
            v0, v1 = prof[i][0] / 1.2 % 1, 0
            s.quad(g, WOOD, [a, b, c, d], [(j / k * 3 % 1, 0), (min(1, j / k * 3 % 1 + 3 / k), 0), (min(1, j / k * 3 % 1 + 3 / k), 1), (j / k * 3 % 1, 1)], n, .72 if node else (lambda p: .92 + .08 * math.sin(p[2] * 4)))
    # 尻の節と、口の切り口・内側
    end = rings[0]
    for j in range(1, k - 1, 2):
        s.quad(g, KUTI, [end[t] for t in (0, j, j + 1, min(j + 2, k - 1))], [(0, 0), (1, 0), (1, 1), (0, 1)], V(0, 0, -1), .9)
    out, inn = rings[-1], ringat(3.9, R * .80, 1.0)
    deep = ringat(2.9, R * .78)
    for j in range(k):
        j1 = (j + 1) % k
        s.quad(g, KUTI, [out[j], out[j1], inn[j1], inn[j]], [(0, 0), (1, 0), (1, 1), (0, 1)], V(0, .5, 1), 1.1)
        m = (inn[j] + inn[j1]) / 2
        s.quad(g, KUTI, [inn[j], inn[j1], deep[j1], deep[j]], [(0, 0), (1, 0), (1, 1), (0, 1)], -norm(V(m[0], m[1], 0)), .55)
    for j in range(1, k - 1, 2):
        s.quad(g, KUTI, [deep[t] for t in (0, j, j + 1, min(j + 2, k - 1))], [(0, 0), (1, 0), (1, 1), (0, 1)], V(0, 0, 1), .4)
    # 尻に巻いた棕櫚縄
    for z in (-2.75, -2.60, -2.45):
        s.tube(g, NAWA, [V(math.cos(i / 14 * 6.2832) * R * 1.07, math.sin(i / 14 * 6.2832) * R * 1.07, z) for i in range(15)], .075, 5, 1, False)
    # 支え: 二本の杭と軸
    g = s.group((0, -1.2, 0))
    for q in (-1, 1):
        s.tube(g, SHU, [V(q * .92, -2.9, .1 * q), V(q * .86, -.9, 0), V(q * .80, .62, -.04)], [.20, .17, .15], 7)
        for j in range(3):
            y = -.10 + .10 * j
            s.tube(g, NAWA, [V(q * .81 + math.cos(i / 10 * 6.2832) * .21, y, math.sin(i / 10 * 6.2832) * .21) for i in range(11)], .05, 4, 1, False)
        s.chunk(g, ROCK, V(q * 1.15, -2.3, .25), (.42, .34, .40), 10, .7)
    s.tube(g, SHU, [V(-1.05, 0, 0), V(1.05, 0, 0)], .10, 6)
    # 打たれる石: 苔むした平たい庭石。真ん中が打たれて窪んでいる
    g = s.group((0, -2.1, -2.7))
    s.chunk(g, ROCK, V(0, -2.35, -2.75), (1.25, .62, .95), 13, .9, 1.0, .10, skin=lambda n: (TURF, .9, 1.0) if n[1] > .55 and abs(n[0]) > .12 else (ROCK, .9, lambda p: min(1, .55 + .6 * (p[1] + 2.5))))
    for q in ((-1.35, .34), (1.45, .42), (.9, .30), (-.7, .26)):
        a = r.uniform(-.5, .5)
        s.chunk(g, ROCK, V(q[0], -2.38, -2.7 + a - (1 if abs(q[0]) < 1 else 0)), (q[1] * 1.2, q[1], q[1]), 10, .7, .95, .14, skin=lambda n: (TURF, .8, 1.0) if n[1] > .8 else (ROCK, .7, .9))
    # 筧（細い竹の樋）と、口の下の水鉢
    g = s.group((0, -1, 4.4))
    s.tube(g, WOOD, [V(1.9, -2.7, 4.9), V(1.9, 2.2, 4.9)], .17, 8)
    s.tube(g, WOOD, [V(2.5, 2.15, 5.15), V(1.3, 1.85, 4.45), V(.18, 1.58, 3.78)], [.15, .14, .13], 8)
    for j in range(3):
        s.tube(g, NAWA, [V(1.9 + math.cos(i / 10 * 6.2832) * .21, 1.88 + .09 * j, 4.9 + math.sin(i / 10 * 6.2832) * .21) for i in range(11)], .05, 4, 1, False)
    for i in range(7):
        a = i / 7 * 2 * math.pi + r.uniform(-.2, .2)
        q = r.uniform(.42, .72)
        s.chunk(g, ROCK, V(math.sin(a) * 1.15, -2.32, 3.7 + math.cos(a) * 1.0), (q, q * .75, q * .85), 11, .8, .95, .12, skin=lambda n: (TURF, .8, 1.0) if n[1] > .72 else (ROCK, .8, .92))
    # 羊歯
    for i in range(10):
        a, b = r.uniform(0, 6.28), (V(1.3, -2.3, -2.9), V(-1.4, -2.3, 3.2), V(2.1, -2.35, 4.6))[i % 3]
        o = V(math.sin(a), 0, math.cos(a))
        q = curve([b, b + o * .35 + V(0, .45, 0), b + o * .85 + V(0, .30, 0)], 3)
        t = V(o[2], 0, -o[0])
        for j in range(len(q) - 1):
            w0, w1 = .17 * (1 - j / len(q)), .17 * (1 - (j + 1) / len(q))
            for f in (1, -1):
                s.quad(g, LEAF, [q[j] - t * w0, q[j] + t * w0, q[j + 1] + t * w1, q[j + 1] - t * w1], [(0, 0), (1, 0), (1, 1), (0, 1)], V(0, f, 0), 1)
    return s


# ================================================================ 壺中: 縄の文様の壺
TSUBO = [(0, .34), (.05, .40), (.30, .50), (.70, .66), (1.05, .74), (1.30, .68), (1.48, .60), (1.62, .66), (1.78, .84), (1.90, .96)]


def tsubo():
    """高さ2の土の壺。縁は四つの炎の山と鋸の波。胴の上は貼り紐の渦、くびれは鎖、裾は縦の溝。十六の陶片に割れる。
    紐は NAWA（組んだままでも描く側）、縁の口と割れ口は KUTI"""
    s = Kumi2(737)
    k, rows = 48, 24
    ys = np.linspace(0, 1.90, rows + 1)
    base = [y for y, _ in TSUBO]
    fy = np.linspace(0, 1.9, 200)
    fr = np.interp(fy, base, [q for _, q in TSUBO])
    fr = np.convolve(np.pad(fr, 9, 'edge'), np.ones(19) / 19, 'valid')  # 折れ目を丸める
    rad = lambda y: float(np.interp(y, fy, fr))
    Q = math.pi / 2

    def yama(a):
        """縁の山: 0..1"""
        return max(0, 1 - abs((a / Q) % 1 - .5) / .27)

    def rim(a):
        u = (a / Q) % 1
        p = yama(a)
        return .56 * p ** 1.25 + (.05 + .045 * abs(math.sin(u * 8 * math.pi))) * (1 - p)

    def at(a, y, q=1.0):
        t = max(0, (y - 1.56) / .34)
        b = a + .22 * t * t * yama(a)
        r = rad(y) * (1 + .10 * t * yama(a)) * q
        if q >= 1 and y < .82:  # 裾の縦の溝
            r += .016 * math.cos(24 * a) * min(1, y / .15) * min(1, (.82 - y) / .1)
        return V(math.sin(b) * r, y + rim(a) * t ** 1.4, math.cos(b) * r)

    cells = 16
    cs = [(i * 2.39996 % (2 * math.pi), .12 + 1.75 * (i + .5) / cells) for i in range(cells)]
    for a, y in cs:
        s.group(at(a, y, .97))

    def cell(a, y):
        return min(range(cells), key=lambda i: ((math.remainder(a - cs[i][0], 2 * math.pi)) * .62) ** 2 + ((y - cs[i][1]) * .9) ** 2)

    da = 2 * math.pi / k
    for i in range(rows):
        for j in range(k):
            a, y0, y1 = j * da, ys[i], ys[i + 1]
            g = cell(a + da / 2, (y0 + y1) / 2)
            q = [at(a, y0), at(a + da, y0), at(a + da, y1), at(a, y1)]
            n = norm(np.cross(q[1] - q[0], q[3] - q[0]))
            n = n if n @ V(math.sin(a + da / 2), 0, math.cos(a + da / 2)) > 0 else -n
            u0, v0 = j % 6 / 6, i % 8 / 8
            s.quad(g, SHU, q, [(u0, 1 - v0), (u0 + 1 / 6, 1 - v0), (u0 + 1 / 6, .875 - v0), (u0, .875 - v0)], n, lambda p: 1 - .16 * (p[1] < .82) * (math.cos(24 * math.atan2(p[0], p[2])) < 0))
            if i == rows - 1:
                w = [at(a + da, y1, .90), at(a, y1, .90)]
                s.quad(g, SHU, [q[3], q[2], *w], [(u0, 0), (u0 + 1 / 6, 0), (u0 + 1 / 6, .125), (u0, .125)], V(0, 1, 0), 1)
            if i % 2 == 0 and j % 2 == 0:
                y2, b = ys[i + 2], a + 2 * da
                s.quad(g, SHU, [at(a, y0, .88), at(b, y0, .88), at(b, y2, .90), at(a, y2, .90)], [(u0, 1 - v0), (u0 + 1 / 3, 1 - v0), (u0 + 1 / 3, .75 - v0), (u0, .75 - v0)], -n, .20 + .5 * (y1 / 1.9) ** 3)
    # 底
    for j in range(1, 23, 2):
        s.quad(cell(0, 0), SHU, [at(t * da * 2, 0) for t in (0, j, j + 1, min(j + 2, 23))], [(0, 0), (1, 0), (1, 1), (0, 1)], V(0, -1, 0), .5)

    def cord(pts, w, o=1.02, kk=5):
        """粘土の紐。塊をまたぐので短く切って付ける"""
        P = [at(a, y, o) for a, y in pts]
        for i in range(len(pts) - 1):
            ww = [w[i], w[i + 1]] if hasattr(w, '__len__') else w
            s.tube(cell(pts[i][0], min(pts[i][1], 1.88)), NAWA, [P[i], P[i + 1]], ww, kk, 1, False)
    # 四面の渦。右巻きと左巻きを交互に、二筋を抱き合わせる。尾は縁の山へ立ち上がる
    for f in range(4):
        a0, sg = f * Q + Q / 2, 1 if f % 2 else -1
        for m, (r0, r1, tw, w) in enumerate(((.03, .30, 1.9, .040), (.03, .21, 1.4, .026))):
            pts = [(a0 + sg * q * math.cos(th) / .72, 1.12 + q * math.sin(th)) for t in np.linspace(0, 1, 26) for q, th in ((r0 + (r1 - r0) * t, t * 2 * math.pi * tw + m * math.pi),)]
            if m == 0:
                x, y = pts[-1]
                pts += [(x * (1 - t) + a0 * t + sg * .24 * math.sin(t * math.pi), y * (1 - t) + 1.89 * t) for t in np.linspace(.1, 1, 9)]
            cord(pts, w)
        s.chunk(cell(a0, 1.12), NAWA, at(a0, 1.12, 1.0), (.055, .055, .055), 10, .3, 1, .05)
        # 渦と渦のあいだの、三日月ふたつ
        for q in (-1, 1):
            cord([(f * Q + q * (.05 + .10 * math.sin(t * math.pi)), .94 + .42 * t) for t in np.linspace(0, 1, 8)], list(.012 + .018 * np.sin(np.linspace(0, 1, 8) * math.pi)))
        # 山の背: 鶏冠のように刻んだ飾りと、山を巻く紐
        for t in np.linspace(-1, 1, 9):
            a = a0 + t * .235 * Q
            c, o = at(a, 1.9, .95), norm(at(a, 1.9, 1.0) - at(a, 1.8, .9))
            h = .06 + .10 * (1 - abs(t))
            s.tube(cell(a, 1.88), NAWA, [c - V(0, .03, 0), c + V(0, h * .6, 0) + o * .01, c + V(0, h, 0) - o * .02], [.040, .032, .012], 5)
        cord([(a0 + sg * .16 * math.sin(e) * (1 - .3 * math.cos(e)), 1.74 + .10 * math.cos(e)) for e in np.linspace(0, 2 * math.pi, 15)], .026)
        # くびれの輪の耳
        a = f * Q
        c = at(a, 1.50, 1.12)
        o = norm(V(math.sin(a), 0, math.cos(a)))
        s.tube(cell(a, 1.5), NAWA, [c + o * .11 * math.sin(e) + V(0, .15 * math.cos(e), 0) for e in np.linspace(0, 2 * math.pi, 11)], .036, 6, 1, False)
    # 胴の帯と、くびれの鎖（二筋の紐が互い違いに波打つ）
    for y, w in ((.84, .036), (.90, .022), (1.60, .030)):
        cord([(i / 48 * 2 * math.pi, y) for i in range(49)], w)
    for q in (0, math.pi):
        cord([(i / 64 * 2 * math.pi, 1.47 + .035 * math.sin(i / 64 * 2 * math.pi * 16 + q)) for i in range(65)], .024, 1.03, 4)
    # 裾に垂れる短い紐
    for i in range(12):
        a = (i + .5) / 12 * 2 * math.pi
        cord([(a, .83), (a + .02, .74), (a + .02, .66 - .06 * (i % 2))], [.026, .022, .008])
    cord([(i / 96 * 2 * math.pi, 1.895) for i in range(97)], .040, 1.0)
    return s


def futa():
    """壺の蓋。二重の縁、放射の刻み、渦の貼り紐、つまみは絡んだ二本の紐"""
    s = Kumi2(738)
    g = s.group((0, 0, 0))
    k = 36
    prof = [(-.08, .80), (-.02, .93), (.05, .95), (.10, .90), (.13, .74), (.19, .52), (.24, .26), (.26, .0)]
    for i in range(len(prof) - 1):
        for j in range(k):
            a, b = j / k * 2 * math.pi, (j + 1) / k * 2 * math.pi
            P = lambda t, e: V(math.sin(t) * e[1], e[0] + (.012 * math.cos(18 * t) if 3 <= i <= 4 else 0), math.cos(t) * e[1])
            q = [P(a, prof[i]), P(b, prof[i]), P(b, prof[i + 1]), P(a, prof[i + 1])]
            e0, e1 = prof[i], prof[i + 1]
            n = norm(V(math.sin((a + b) / 2) * (e1[0] - e0[0]), e0[1] - e1[1], math.cos((a + b) / 2) * (e1[0] - e0[0])))
            u = j % 6 / 6
            s.quad(g, SHU, q, [(u, 1 - i / 7), (u + 1 / 6, 1 - i / 7), (u + 1 / 6, 6 / 7 - i / 7), (u, 6 / 7 - i / 7)], n, 1)
    for i in range(12):
        s.quad(g, SHU, [V(0, -.06, 0), *(V(math.sin(t) * .80, -.08, math.cos(t) * .80) for t in (i / 12 * 6.2832, (i + .5) / 12 * 6.2832, (i + 1) / 12 * 6.2832))], [(.5, .5), (0, 0), (.5, 0), (1, 0)], V(0, -1, 0), .5)
    he = lambda q: float(np.interp(q, [.0, .26, .52, .74, .90, .95], [.26, .24, .19, .13, .10, .05]))
    ring = lambda q, w, m=36: s.tube(g, NAWA, [V(math.sin(i / m * 6.2832) * q, he(q) + .012, math.cos(i / m * 6.2832) * q) for i in range(m + 1)], w, 5, 1, False)
    ring(.90, .040)
    ring(.40, .028, 24)
    for f in range(6):
        a0, sg = f * math.pi / 3, 1 if f % 2 else -1
        pts = []
        for t in np.linspace(0, 1, 14):
            q, th = .02 + .13 * t, t * 2 * math.pi * 1.4
            x, z = sg * q * math.cos(th), .645 + q * math.sin(th)
            r = math.hypot(x, z)
            pts.append(V(math.sin(a0) * z + math.cos(a0) * x, he(r) + .012, math.cos(a0) * z - math.sin(a0) * x))
        s.tube(g, NAWA, pts, .024, 5, 1, False)
    for q in (0, math.pi):
        s.tube(g, NAWA, [V((.17 - .02 * math.cos(3 * e)) * math.sin(e), .38 + .13 * math.cos(e), .055 * math.sin(3 * e + q)) for e in np.linspace(0, 2 * math.pi, 25)], .042, 6, 1, False)
    return s


# ================================================================ 土俵
def dohyou():
    """塊0=俵まわりの盛り土（上の半径6.4、高さ1、裾7.3）。俵は tawara を並べる"""
    s = Kumi2(848)
    r = s.r
    g = s.group((0, 0, 0))
    k = 40
    prof = [(7.35, -.5), (7.25, .0), (6.95, .55), (6.72, .93), (6.45, 1.03)]
    for i in range(len(prof) - 1):
        for j in range(k):
            a, b = j / k * 2 * math.pi, (j + 1) / k * 2 * math.pi
            w = lambda t: 1 + .012 * math.sin(t * 9) + .010 * math.sin(t * 17 + 1)
            P = lambda t, e: V(math.sin(t) * e[0] * w(t), e[1], math.cos(t) * e[0] * w(t))
            q = [P(a, prof[i]), P(b, prof[i]), P(b, prof[i + 1]), P(a, prof[i + 1])]
            n = norm(V(math.sin((a + b) / 2), .35, math.cos((a + b) / 2)))
            s.quad(g, SOIL, q, [(j % 2 / 2, 1 - i / 4), (j % 2 / 2 + .5, 1 - i / 4), (j % 2 / 2 + .5, .75 - i / 4), (j % 2 / 2, .75 - i / 4)], n, lambda p: min(1, .62 + .36 * p[1]) * (1 - .12 * (math.sin(p[1] * 26) > .75)))
    for i in range(1, 7):
        for j in range(k):
            a, b = j / k * 2 * math.pi, (j + 1) / k * 2 * math.pi
            q0, q1 = 6.45 * i / 6, 6.45 * (i - 1) / 6
            P = lambda t, e: V(math.sin(t) * e, 1.03, math.cos(t) * e)
            u = lambda p: (p[0] / 1.6 % 1, p[2] / 1.6 % 1)
            q = [P(a, q0), P(b, q0), P(b, q1), P(a, q1)]
            c = np.mean(q, 0)
            o = (math.floor(c[0] / 1.6), math.floor(c[2] / 1.6))
            s.quad(g, SOIL, q, [(np.clip(p[0] / 1.6 - o[0], 0, 1), np.clip(p[2] / 1.6 - o[1], 0, 1)) for p in q], V(0, 1, 0), 1.0)
    return s


def tawara():
    """勝負俵ひとつ。長さ 1.7（x 方向）、太さ .45"""
    s = Kumi2(849)
    g = s.group((0, 0, 0))
    L = .86
    s.tube(g, NAWA, [V(x * L, 0, 0) for x in (-1, -.86, -.3, .3, .86, 1)], [.14, .215, .228, .228, .215, .14], 9)
    for d in (-.62, -.22, .22, .62):
        s.tube(g, KUTI, [V(d * L, .24 * math.sin(e), .24 * math.cos(e)) for e in np.linspace(0, 2 * math.pi, 10)], .03, 4, .7, False)
    return s


MESHES = {'misaki': (misaki, 1.6), 'kui': (kui, .5), 'koma': (koma, .25), 'shishi': (shishi, .8), 'tsubo': (tsubo, .45), 'futa': (futa, .4), 'dohyou': (dohyou, .8), 'tawara': (tawara, .3)}

if __name__ == '__main__':
    args = sys.argv[1:]
    view = None
    if '--view' in args:
        i = args.index('--view')
        view = args[i + 1]
        del args[i:i + 2]
    rows = []
    for name in args or MESHES:
        f, reach = MESHES[name]
        m = f()
        m.write(name, reach=reach, nameraka=name in ('tsubo', 'futa'))
        if view:
            rows.append(np.concatenate([m.view(0, 6), m.view(-38, 14), m.view(75, 10), m.view(150, 30)], 1))
    if view:
        from PIL import Image
        Image.fromarray((np.concatenate(rows) * 255).astype(np.uint8)).save(view)
