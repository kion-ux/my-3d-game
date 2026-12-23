"""素材の塗り。どれも Tex を受け取って描き足し、同じ Tex を返す。長さの単位は px（32px = 1ブロック）。

木   boards 板張り / timber 角材 / endgrain 木口 / clapboard 下見板
壁   plaster 漆喰 / earth 荒壁・藁すさ / adobe 日干し煉瓦
石   stones 石積み（野面・打込・切込・石畳）/ gravel 玉砂利 / raked 砂紋 / packed 土の道
紙草 paper 和紙 / tatami 畳表 / thatch 茅 / bamboo 竹 / weave 筵
布金 cloth 布 / metal 金具 / rope 縄
"""
import numpy as np

from .tex import Tex, smooth

TAU = 2 * np.pi


def transpose(t):
    """縦横を入れ替える（光は左上からのままなので、そのまま使える）"""
    for k in ('tone', 'rid', 'a', 'keep', 'rawm', 'win', 'raw'):
        setattr(t, k, np.swapaxes(getattr(t, k), 0, 1).copy())
    t.w, t.h = t.h, t.w
    t.Y, t.X = np.mgrid[0:t.h, 0:t.w].astype(float)
    return t


# ---- 木 -----------------------------------------------------------------------
def grain(t, mask, y0, y1, k=2.2, amp=.09, knots=(), seed=0, stretch=26):
    """横向きの木目。y0..y1 の板 1 枚ぶん。knots=[(x,y,大きさ)]"""
    v = (t.Y + .5 - y0) / (y1 - y0)
    f = v * k + t.noise(stretch, 9, seed) * .55 + t.noise(stretch / 2, 5, seed + 1) * .16
    dark = np.zeros_like(f)
    for x, y, r in knots:
        d = np.hypot(t.dx(x) / 2.3, t.dy(y)) / r
        f = f + 1.7 * np.exp(-d * d * .8) * np.sign(t.dy(y) + .01)
        dark = np.maximum(dark, 1 - d)
    s = np.sin(TAU * f)
    line = np.where(s < -.62, -1.3, np.where(s > .55, .55, 0)) * amp        # 冬目は細く濃く、夏目は淡く
    t.tone = np.where(mask, t.tone + line + t.noise(20, 3, seed + 2) * amp * .35, t.tone)
    for x, y, r in knots:
        d = np.hypot(t.dx(x) / 1.4, t.dy(y)) / r
        t.tone[mask & (d < .9)] -= .22
        t.tone[mask & (d < .42)] -= .10
        t.keep |= mask & (d < .9)
    return t


def boards(t, n=4, k=1.6, amp=.085, joints=1, gap=.30, hi=.10, spread=.05, knots=.5, nails=True, worn=0.):
    """横張りの板 n 枚。transpose() すれば縦張り。joints=1枚あたりの継ぎ手の数"""
    H = t.h / n
    fixed = np.random.default_rng(t.seed * 31 + 7)
    for i in range(n):
        y0, y1 = round(i * H), round((i + 1) * H)
        m = (t.Y >= y0) & (t.Y < y1)
        t.tone[m] += fixed.uniform(-spread, spread)
        ks = []
        if t.rng.random() < knots:
            ks = [(t.inner(7)[0], (y0 + y1) / 2 + t.rng.uniform(-1, 1), min(2.1, H * .24))]
        grain(t, m, y0, y1, k * H / 8 + .4, amp, ks, seed=i * 5)
        if worn:
            t.tone[m] += worn * np.clip(t.noise(12, 4, 40 + i), 0, 1)[m]
        t.tone[t.Y == y0] += hi
        t.tone[t.Y == y1 - 1] -= gap
        if y1 - y0 > 5:
            t.tone[t.Y == y1 - 2] -= gap * .22
        for j in range(joints if isinstance(joints, int) else int(t.rng.random() < joints)):
            x = int(t.inner(6)[0])
            for q in ks:                      # 節の上では継がない
                if abs(q[0] - x) < 5:
                    x = int((x + 13) % 20 + 6)
            row = (t.Y >= y0) & (t.Y < y1 - 1)
            t.tone[row & (t.X == x)] -= gap * .8
            t.tone[row & (t.X == x + 1)] += hi * .8
            if nails and y1 - y0 >= 6:
                for sx in (-2, 3):
                    for yy in (y0 + 2, y1 - 3):
                        p = (t.Y == yy) & (t.X == x + sx)
                        t.tone[p] -= .24
                        t.keep |= p
    return t


def timber(t, y0=0, y1=None, k=2.4, amp=.07, bevel=1, knots=0, adze=0., seed=60):
    """横に渡した角材の面。上に面取りの明線、下に影。adze>0 で手斧(ちょうな)の削り跡"""
    y1 = y1 or t.h
    m = (t.Y >= y0) & (t.Y < y1)
    ks = [(t.inner(7)[0], t.rng.uniform(y0 + 3, y1 - 3), 1.8) for _ in range(knots)]
    grain(t, m, y0, y1, k, amp, ks, seed)
    if adze:
        d = t.noise(6, 7, seed + 9)
        t.tone += np.where(m, adze * np.where(d > .25, 1, np.where(d < -.35, -1, 0)), 0)
    for b in range(bevel):
        t.tone[t.Y == y0 + b] += .13 - .05 * b
        t.tone[t.Y == y1 - 1 - b] -= .15 - .05 * b
    return t


def endgrain(t, x0, y0, x1, y1, rings=2.2, seed=70):
    """木口。年輪と放射割れ"""
    m = t.rect(x0, y0, x1, y1)
    cx, cy = (x0 + x1) / 2 - (x1 - x0) * .08, (y0 + y1) / 2 + (y1 - y0) * .1
    r = np.maximum(abs(t.X + .5 - cx), abs(t.Y + .5 - cy)) * .35 + np.hypot(t.X + .5 - cx, t.Y + .5 - cy) * .65
    f = r / max(x1 - x0, y1 - y0) * 2 * rings + t.noise(9, 9, seed) * .22
    t.tone[m] += (np.where(np.sin(TAU * f) < -.35, -.11, .05))[m]
    a = np.arctan2(t.Y + .5 - cy, t.X + .5 - cx)
    crack = (abs(np.mod(a - .7 + np.pi, TAU) - np.pi) * r < .55) & (r > 1.5) & m
    t.tone[crack] -= .17
    t.edges(m, .10, -.14)
    return t


def clapboard(t, n=4, k=1.4, amp=.08, joints=.6, shade=.22, spread=.05):
    """下見板: 下の縁が手前に出る板。上端に上の板の影が落ちる"""
    H = t.h / n
    fixed = np.random.default_rng(t.seed * 17 + 3)
    for i in range(n):
        y0, y1 = round(i * H), round((i + 1) * H)
        m = (t.Y >= y0) & (t.Y < y1)
        v = (t.Y - y0) / (y1 - y0)
        t.tone[m] += fixed.uniform(-spread, spread) + (v[m] - .5) * .10
        ks = [(t.inner(7)[0], (y0 + y1) / 2 + .5, 1.6)] if t.rng.random() < .35 else []
        grain(t, m, y0, y1, k, amp, ks, seed=i * 5)
        t.tone[t.Y == y0] -= shade
        t.tone[t.Y == y0 + 1] -= shade * .45
        t.tone[t.Y == y1 - 1] += .13
        if t.rng.random() < joints:
            x = int(t.inner(6)[0])
            t.tone[m & (t.X == x)] -= .2
            t.tone[m & (t.X == x + 1) & (t.Y > y0)] += .07
    return t


# ---- 壁 -----------------------------------------------------------------------
def plaster(t, depth=.05, strokes=5, stain=0., crack=0):
    """漆喰。鏝(こて)の弧がうっすら残る。面はほぼ平ら"""
    t.tone += t.noise(18, 14, 1) * depth + t.noise(9, 7, 2) * depth * .35
    for _ in range(strokes):
        cx, cy = t.inner(4)
        r, a = t.rng.uniform(6, 13), t.rng.uniform(-.7, .7)
        d = np.hypot(t.X - cx, (t.Y - cy - r)) - r
        ang = np.arctan2(t.X - cx, -(t.Y - cy - r))
        w = (abs(ang - a) < t.rng.uniform(.45, .8)) & (t.win > .05)
        t.tone[w & (abs(d) < .6)] += depth * 1.1
        t.tone[w & (d > .6) & (d < 1.6)] -= depth * .9
    if stain:                                   # 雨だれ
        t.tone -= stain * np.clip(t.noise(7, 40, 11) + .1, 0, 1)
    for _ in range(crack):
        walk(t, *t.inner(8), n=int(t.rng.integers(6, 12)), v=-.16)
    return t


def walk(t, x, y, n=9, v=-.2, a=None, turn=.7, hi=.05):
    """細いひび。明るい縁を右下に添える"""
    a = t.rng.uniform(0, TAU) if a is None else a
    for _ in range(n):
        i, j = int(y) % t.h, int(x) % t.w
        t.tone[i, j] += v
        t.keep[i, j] = True
        t.tone[(i + 1) % t.h, (j + 1) % t.w] += hi
        a += t.rng.uniform(-turn, turn)
        x, y = x + np.cos(a), y + np.sin(a)
    return t


def earth(t, depth=.08, straw=16, crack=1, straw_ramp=None):
    """土壁。刻み藁(すさ)が短い線で浮く"""
    n = t.noise(14, 12, 1) + t.noise(6, 5, 2) * .5
    t.tone += n * depth
    t.relief(n, depth * .8)
    for _ in range(straw):
        x, y = t.inner(3)
        a, L = t.rng.uniform(-.9, .9) + (np.pi / 2 if t.rng.random() < .25 else 0), t.rng.uniform(1.4, 3)
        s = t.seg(x, y, x + np.cos(a) * L, y + np.sin(a) * L) < .55
        if straw_ramp:
            t.fill(straw_ramp, s, .55)
        else:
            t.tone[s] += .16
        t.keep |= s
        t.tone[t.shift(s, 0, 1) & ~s] -= .10
    for _ in range(crack):
        walk(t, *t.inner(9), n=int(t.rng.integers(7, 13)), v=-.2)
    return t


def bricks(t, bw=16, bh=8, gap=1, spread=.09, round_=1.2, seed=4, half=True, rough=.05):
    """煉瓦・切石の布積み。角の丸みと欠けつき。返り値 = 目地からの距離"""
    fixed = np.random.default_rng(t.seed * 7 + seed)
    rows = t.h // bh
    D = np.zeros((t.h, t.w))
    for r in range(rows):
        off = (bw // 2) * (r % 2) if half else fixed.integers(0, bw)
        for c in range(t.w // bw):
            x0, y0 = c * bw + off, r * bh
            m = t.rect(x0, y0, x0 + bw, y0 + bh)
            ex = np.minimum((t.X - x0) % t.w + .5, bw - ((t.X - x0) % t.w) - .5)
            ey = np.minimum((t.Y - y0) % t.h + .5, bh - ((t.Y - y0) % t.h) - .5)
            d = np.where((ex < round_ + gap) & (ey < round_ + gap), round_ + gap - np.hypot(round_ + gap - ex, round_ + gap - ey), np.minimum(ex, ey))
            D[m] = d[m]
            t.tone[m] += fixed.uniform(-spread, spread)
    t.tone += t.noise(7, 6, 21) * rough
    return D


# ---- 石 -----------------------------------------------------------------------
def voronoi(t, pts, sx=1., sy=1., warp=0., mink=2.):
    """つながる画布の上のボロノイ。返り値 = (石の番号, 目地からの距離, 中心からのx, y)"""
    pts = np.asarray(pts, float)
    wx, wy = (t.noise(11, 11, 91) * warp, t.noise(11, 11, 92) * warp) if warp else (0, 0)
    ds, xs, ys = [], [], []
    for x, y in pts:
        dx, dy = (t.dx(x) + wx) / sx, (t.dy(y) + wy) / sy
        ds.append((abs(dx) ** mink + abs(dy) ** mink) ** (1 / mink))
        xs.append(dx * sx)
        ys.append(dy * sy)
    ds, xs, ys = np.stack(ds), np.stack(xs), np.stack(ys)
    o = np.argsort(ds, 0)
    i = o[0]
    a, b = np.take_along_axis(ds, o[:1], 0)[0], np.take_along_axis(ds, o[1:2], 0)[0]
    j = o[1]
    sep = np.hypot(pts[i][..., 0] - pts[j][..., 0], pts[i][..., 1] - pts[j][..., 1])
    g = lambda q: np.take_along_axis(q, i[None], 0)[0]
    edge = (b - a) * np.minimum(sx, sy) * .62
    return i, edge, g(xs), g(ys), sep


def stones(t, pts, sx=1., sy=1., warp=.8, gap=.75, bevel=2., tones=.10, hues=None, dome=.05, facet=.05, mink=2.6, gap_tone=.08, border=0, chips=1):
    """石の並び。pts=石の中心。hues=[(色名, 重み)] で石ごとに石質を変える"""
    i, e, x, y, _ = voronoi(t, pts, sx, sy, warp, mink)
    n = len(pts)
    r = np.random.default_rng(t.seed * 13 + 1)
    tn, fx, fy = r.uniform(-tones, tones, n), r.uniform(-1, 1, n), r.uniform(-1, 1, n)
    hue = r.random(n)
    if border:                                  # 変化ごとに内側の石だけ調子を変える
        r2 = np.random.default_rng(t.seed * 13 + 1 + t.var * 77)
        t2, h2 = r2.uniform(-tones, tones, n), r2.random(n)
        inn = np.array([min(px, t.w - px, py, t.h - py) > border for px, py in pts])
        tn, hue = np.where(inn, t2, tn), np.where(inn, h2, hue)
    if hues:
        cum = 0
        for c, w in hues:
            t.fill(c, (hue[i] >= cum) & (hue[i] < cum + w))
            cum += w
    gapm = e < gap
    t.tone += tn[i]
    t.tone += (-(x + y * 1.3)) * dome / 4                 # 丸み: 左上が明るい
    side = np.where(x * fx[i] + y * fy[i] > .5, 1., 0)       # 割れ面: 1つの石に2つの面
    t.tone += side * facet * np.sign(fy[i] - .2) * -1
    t.tone += t.noise(6, 5, 33) * .045
    h = np.clip(e - gap, 0, bevel) / bevel
    t.relief(np.sqrt(h) * 1.0, .20)
    rng = t.rng
    for _ in range(chips):
        walk(t, *t.inner(7), n=int(rng.integers(3, 7)), v=-.12, turn=.5)
    t.tone[gapm] = gap_tone + t.tone[gapm] * .12
    return i, e


def spread_points(t, n, border=8., tries=40, sx=1., sy=1., seed=0):
    """つながる画布に、ほぼ等間隔の点を n 個。縁から border 以内の点は全変化で共通"""
    def fillup(pts, r, ok, n):
        while len(pts) < n:
            best, bd = None, -1
            for _ in range(tries):
                p = r.uniform(0, 1, 2) * (t.w, t.h)
                if not ok(p):
                    continue
                d = min([np.hypot((abs(p[0] - q[0] + t.w / 2) % t.w - t.w / 2) / sx, (abs(p[1] - q[1] + t.h / 2) % t.h - t.h / 2) / sy) for q in pts] or [1e9])
                if d > bd:
                    best, bd = p, d
            if best is None:
                break
            pts.append(best)
        return pts
    e = lambda p: min(p[0], t.w - p[0], p[1], t.h - p[1])
    r = np.random.default_rng(t.seed * 3 + seed)
    al = fillup([], r, lambda p: True, n)
    if not t.var:
        return np.array(al)
    fix = [p for p in al if e(p) < border]
    return np.array(fillup(list(fix), np.random.default_rng(t.seed * 3 + seed + t.var * 55), lambda p: e(p) >= border, n))


def gravel(t, n=70, hues=None, border=5, gap_tone=.12, lo=.5):
    """玉砂利。小石を1つずつ丸く描く"""
    pts = spread_points(t, n, border, 14)
    stones(t, pts, 1.15, .9, warp=.3, gap=.35, bevel=1.4, tones=.13, hues=hues, dome=.16, facet=0, gap_tone=gap_tone, border=border, chips=0, mink=2.2)
    return t


def packed(t, pebbles=6, ruts=0.):
    """踏み固めた土。広い濃淡と、半分埋まった小石、足で擦れた筋"""
    n = t.noise(16, 13, 1) + t.noise(7, 6, 2) * .45
    t.tone += n * .055
    t.relief(np.round(n * 2.2) / 2.2, .055)
    for _ in range(4):
        x, y = t.inner(5)
        L, a = t.rng.uniform(3, 7), t.rng.uniform(-.5, .5)
        s = t.seg(x, y, x + np.cos(a) * L, y + np.sin(a) * L) < .6
        t.tone[s] -= .06
        t.tone[t.shift(s, 0, 1) & ~s] += .05
    for _ in range(pebbles):
        x, y = t.inner(4)
        r = t.rng.uniform(.9, 1.9)
        p = t.disc(x, y, r * 1.2, r)
        t.tone[t.shift(p, 0, 1) & ~p] -= .16
        t.tone[p] += .12
        t.tone[p & ~t.shift(p, 1, 1)] += .10
        t.keep |= p
    return t


# ---- 紙・草 ---------------------------------------------------------------------
def paper(t, depth=.03, fibers=9):
    """和紙。繊維がかすかに透ける"""
    t.tone += t.noise(13, 11, 1) * depth
    for _ in range(fibers):
        x, y = t.inner(3)
        a, L, b = t.rng.uniform(0, TAU), t.rng.uniform(3, 7), t.rng.uniform(-1, 1)
        s = np.minimum(t.seg(x, y, x + np.cos(a) * L / 2, y + np.sin(a) * L / 2),
                       t.seg(x + np.cos(a) * L / 2, y + np.sin(a) * L / 2, x + np.cos(a + b) * L, y + np.sin(a + b) * L)) < .5
        t.tone[s] -= .05
        t.keep |= s
    return t


def tatami(t, pitch=2, mat=None):
    """畳表。横に通る い草 と、縦の経糸の凹み。mat で筋の向きの濃淡"""
    r = np.random.default_rng(t.seed * 5 + 2)
    rows = t.h // pitch
    rt = r.uniform(-.045, .045, rows)
    y = (t.Y // pitch).astype(int)
    t.tone += rt[y % rows] + np.where(t.Y % pitch == 0, .05, -.05)
    warpx = (t.X + (y % 2) * 2) % 4 == 0
    t.tone[warpx] -= .06
    t.tone += t.noise(26, 6, 3) * .05 + t.noise(9, 4, 4) * .03
    return t


def thatch(t, layers=0, depth=.10, down=True):
    """茅。細い茎が下へ流れ、束ごとに濃淡が付く"""
    w = t.noise(6, 22, 8) * 1.2
    n = t.noise(1.4, 12, 1, dx=w) * .9 + t.noise(3.2, 16, 2, dx=w) * .7
    t.tone += np.round(n * 2.5) / 2.5 * depth
    t.tone += t.noise(11, 15, 3) * depth * .5
    for i in range(layers):
        y = (i + .5) * t.h / layers + t.noise(5, 5, 30 + i) * 1.6
        d = (t.Y + .5 - y) % t.h
        t.tone[d < 1] += .12
        t.tone[(d >= 1) & (d < 3.2)] -= .16 * (1 - (d[(d >= 1) & (d < 3.2)] - 1) / 2.6)
    return t


def bamboo(t, n=4, nodes=1, gap=.3):
    """縦に並べた竹。丸みと節"""
    W = t.w / n
    r = np.random.default_rng(t.seed * 11 + 5)
    for i in range(n):
        m = (t.X >= round(i * W)) & (t.X < round((i + 1) * W))
        u = (t.X + .5 - i * W) / W
        t.tone[m] += (.17 * np.cos((u[m] - .34) * 3.3) - .10) + r.uniform(-.05, .05)
        t.tone[m] += (t.noise(3, 18, 5 + i) * .035)[m]
        t.tone[m & (t.X == round((i + 1) * W) - 1)] -= gap * .5
        for k in range(nodes):
            y = int((r.uniform(0, 1) + k) / nodes * t.h)
            t.tone[m & ((t.Y - y) % t.h == 0)] += .14
            t.tone[m & ((t.Y - y) % t.h == 1)] -= .20
            t.tone[m & ((t.Y - y) % t.h == 2)] -= .06
    return t


def weave(t, p=4):
    """筵・網代。斜めに交互に潜る"""
    X, Y = t.X // 1, t.Y // 1
    a = ((X // p + Y // p) % 2) == 0
    t.tone += np.where(a, np.where(Y % 2 == 0, .06, -.04), np.where(X % 2 == 0, .04, -.07))
    t.tone[(a & (X % p == p - 1)) | (~a & (Y % p == p - 1))] -= .14
    t.tone += t.noise(10, 10, 6) * .05
    return t


# ---- 布・金 ---------------------------------------------------------------------
def cloth(t, folds=2, depth=.10, weft=.02, seed=80):
    """布。縦の折り目と、ごく弱い織り目"""
    f = t.X / t.w * folds * TAU + t.noise(20, 26, seed) * 1.1
    t.tone += depth * np.sin(f) + depth * .35 * np.sin(2 * f + 1)
    t.tone += np.where((t.X + t.Y) % 2 == 0, weft, -weft)
    return t


def metal(t, bands=1.5, depth=.16, axis='y', seed=85):
    """金具。帯状の映り込み"""
    q = (t.Y / t.h if axis == 'y' else t.X / t.w) + (t.X / t.w) * .35 + t.noise(18, 18, seed) * .05
    s = np.sin(q * bands * TAU)
    t.tone += depth * np.where(s > .55, 1.2, np.where(s < -.5, -.8, s * .3))
    return t


def rope(t, y0=0, y1=None, pitch=4, depth=.16):
    """横に走る縄の撚り"""
    y1 = y1 or t.h
    m = (t.Y >= y0) & (t.Y < y1)
    v = (t.Y + .5 - y0) / (y1 - y0)
    f = (t.X + (t.Y - y0) * 1.0) / pitch
    tw = np.mod(f, 1)
    t.tone += np.where(m, depth * (np.where(tw < .3, .9, np.where(tw > .72, -1.2, .1))) + .12 * np.cos((v - .3) * 3), 0)
    return t


def moss(t, amount=.4, ramp='koke2', seed=95, where=None):
    """苔。低い所と目地から広がる。where=育ちやすさ(0..1)"""
    n = t.noise(9, 9, seed) * .6 + t.noise(4, 4, seed + 1) * .35 + (0 if where is None else where)
    m = n > (1 - amount)
    keep = t.tone.copy()
    t.fill(ramp, m, np.clip(keep * .55 + .25 + n * .10, .1, .85))
    t.tone[m & ~t.shift(m, 0, 1)] += .12
    t.tone[t.shift(m, 0, 1) & ~m] -= .10
    return t


__all__ = [k for k in dir() if not k.startswith('_')]
_ = (Tex, smooth)
