"""印の字・封印式・鎖・札。字は書き順どおりに現れる（B=書き始めほど大きい。erode 1→0 で書く）"""
import numpy as np
from scipy import ndimage as ndi

from nkfx import kanji, noise, stroke
from nkfx.core import compose, grid, lerp, pixelate, rank01, sat, sample, shrink, smooth, soft, sprite

TAU = 2 * np.pi
INK = (0.05, 0.36, 0.62, 0.86)
IA = (1, .94, .80, .60)


def trace(ch):
    """字の画素ごとに (濃さ, 書き順 0..1, 画の方向の座標, 横の座標)。256²"""
    m = kanji.mask(ch)
    n = kanji.CELL
    ys, xs = np.where(m > .5)
    x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
    st = kanji.strokes(ch)
    P = np.concatenate(st)
    a, b = P.min(0), P.max(0)
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32)
    best = np.full((n, n), 1e9, np.float32)
    t, u, v = np.zeros((n, n), np.float32), np.zeros((n, n), np.float32), np.zeros((n, n), np.float32)
    inset = 9                                                      # 線の太さの半分だけ内側へ
    total = sum(np.hypot(*np.diff(q, axis=0).T).sum() + 14 for q in st)
    acc = 0.0
    for si, q in enumerate(st):
        q = np.stack([x0 + inset + (q[:, 0] - a[0]) / (b[0] - a[0]) * (x1 - x0 - 2 * inset),
                      y0 + inset + (q[:, 1] - a[1]) / max(1, b[1] - a[1]) * (y1 - y0 - 2 * inset)], -1)
        raw = np.hypot(*np.diff(q, axis=0).T)
        run = 0.0
        for i in range(len(q) - 1):
            d = q[i + 1] - q[i]
            L = max(raw[i], 1e-3)
            w = ((xx - q[i, 0]) * d[0] + (yy - q[i, 1]) * d[1]) / (L * L)
            c = np.clip(w, 0, 1)
            e = np.hypot(xx - q[i, 0] - c * d[0], yy - q[i, 1] - c * d[1])
            k = e < best
            best[k] = e[k]
            # 端より外（起筆・収筆のはみ出し）も少しだけ伸ばして順番を付ける
            t[k] = (acc + run + np.clip(w, -.12, 1.12)[k] * L * 100 / n)
            u[k] = (run + w[k] * L) / n + si * 3.7
            v[k] = (((xx - q[i, 0]) * -d[1] + (yy - q[i, 1]) * d[0]) / L / n)[k]
            run += L * 0
            acc += L * 100 / n
        acc += 9
    return m, t / max(acc, 1), u, v


def ink_glyph(ch, dry=.5):
    """256² の段と順番。筆の毛筋で掠れさせる"""
    m, t, u, v = trace(ch)
    n = kanji.CELL
    y, x = np.mgrid[0:n, 0:n].astype(np.float32) / n
    sd = ord(ch) % 997
    wob = noise.fbm(x * 26, y * 26, .5, octaves=2, seed=sd)
    edge = m + .22 * wob                                           # 紙に触れた縁のざらつき
    hair = noise.fbm(u * 5, v * 60, .5, octaves=2, seed=sd + 1) + .5 * noise.fbm(x * 5, y * 5, .5, octaves=2, seed=sd + 2)
    b = np.zeros((n, n), np.int16)
    b[hair > .34 - .10 * dry] = 1
    b[hair > .50 - .14 * dry] = 2
    b[hair > .66 - .20 * dry] = -1                                  # 掠れて紙が見える
    b[edge < .5] = -1
    return b, t


def glyph(ch):
    def f():
        b, t = ink_glyph(ch)
        k = 2
        p = pixelate(b, 4, k, .5, keep=1, min_px=5)
        o = shrink(t, k)
        return compose(p, INK, 0, IA, order=np.where(p >= 0, 1.03 - rank01(o, p >= 0), 0))
    return f


SIGNS = dict(ne="子", ushi="丑", tora="寅", u="卯", tatsu="辰", mi="巳", uma="午", hitsuji="未", saru="申", tori="酉", inu="戌", i="亥", gassho="合")
SCHOOLS = dict(katon="火", futon="風", raiton="雷", doton="土", suiton="水", kuchiyose="口", mokuton="木", taijutsu="体",
               eiton="影", hyoton="氷", saton="砂", fuuin="封", yoton="熔", ninpo="忍", doujutsu="瞳", kenjutsu="剣")
WORDS = dict(tome="止", mu="無", baku="爆", shibari="縛", iyashi="癒", ten="天", shou="召", san="散", gen="幻", sou="葬")
for _g, _d in (("印の字", SIGNS), ("系統の字", SCHOOLS), ("術の字", WORDS)):
    for _k, _c in _d.items():
        sprite("glyph_" + _k, _g, 128, 1, 1, ramp="ink", use=f"「{_c}」")(glyph(_c))


# ---------------------------------------------------------------- 封印式
class Form:
    """墨の式を高解像度の板に置いていく。order は 0..1（小さいほど先に書く）"""

    def __init__(self, size, ss):
        self.size, self.ss = size, ss
        self.X, self.Y = grid(size, ss)
        self.b = np.full(self.X.shape, -1, np.int16)
        self.t = np.zeros(self.X.shape, np.float32)

    def line(self, pts, w, t0, t1, seed, dry=.35, taper=(.05, .12)):
        L = stroke.Lines(self.size, self.ss)
        pts = np.asarray(pts, float)
        n = len(pts)
        L.add(pts, w * stroke.taper(n, *taper, .25) * (1 + .22 * np.sin(np.linspace(0, 9, n) + seed)), pad=.02)
        br = stroke.bristle(L.u, L.s, seed, 9, 3.2)
        rag = noise.fbm(self.X * 34, self.Y * 34, .5, octaves=2, seed=seed) * .30
        on = (L.d < 1 + rag) & (br < 1.18 - dry * smooth(.2, 1, L.u))
        self.b[on] = np.where(br > 1.0 - dry * L.u, 1, 0)[on]
        self.t[on] = lerp(t0, t1, L.u)[on]

    def char(self, ch, x, y, r, ang, t0, t1, dry=.4):
        """中心(x,y)・半径 r・回転 ang(ラジアン) に字を置く"""
        c, s = np.cos(ang), np.sin(ang)
        dx, dy = self.X - x, self.Y - y
        k = (np.abs(dx) < r * 1.5) & (np.abs(dy) < r * 1.5)
        px, py = (dx[k] * c + dy[k] * s) / r, (-dx[k] * s + dy[k] * c) / r
        ok = (np.abs(px) < 1) & (np.abs(py) < 1)
        b, t = ink_glyph(ch, dry)
        ix = np.clip(((px + 1) / 2 * 255).astype(int), 0, 255)
        iy = np.clip(((py + 1) / 2 * 255).astype(int), 0, 255)
        g = np.where(ok, b[iy, ix], -1)
        gb, gt = self.b[k], self.t[k]
        m = g >= 0
        gb[m] = g[m]
        gt[m] = lerp(t0, t1, t[iy, ix][m])
        self.b[k], self.t[k] = gb, gt

    def done(self, min_px=3, lv=INK, add=0, al=IA):
        p = pixelate(self.b, 4, self.ss, .42, keep=1, min_px=min_px)
        o = self.t[self.ss // 2::self.ss, self.ss // 2::self.ss]
        return compose(p, lv, add, al, order=np.where(p >= 0, 1.03 - rank01(o, p >= 0), 0))


def ring(r, a0=-np.pi / 2, span=TAU * .985, n=160, wob=.004, seed=1):
    a = a0 + np.linspace(0, span, n)
    q = r + wob * np.sin(a * 5 + seed) + wob * np.sin(a * 2 + seed * 2)
    return np.stack([np.cos(a) * q, np.sin(a) * q], -1)


@sprite("seal_ring", "封印式", 256, 1, 1, ramp="ink", use="封印式の円陣（大）。外輪に十二支、中輪に八卦、内に五行。書いた順に現れる")
def seal_ring():
    f = Form(256, 3)
    f.line(ring(.955, seed=1), .016, 0, .12, 1)
    f.line(ring(.905, a0=.4, seed=2), .006, .06, .16, 2, .2)
    f.line(ring(.665, a0=2.2, seed=3), .013, .14, .24, 3)
    zod = "子丑寅卯辰巳午未申酉戌亥"
    for k, ch in enumerate(zod):
        a = -np.pi / 2 + TAU * k / 12
        t = .20 + .30 * k / 12
        f.char(ch, np.cos(a) * .785, np.sin(a) * .785, .118, a + np.pi / 2, t, t + .03)
        m = a + TAU / 24
        c, s = np.cos(m), np.sin(m)
        f.line([(c * .70, s * .70), (c * .785, s * .785), (c * .885, s * .885)], .007, t + .02, t + .03, 20 + k, .3, (.1, .5))
    # 八卦: 三本の横棒。1=陽(一本) 0=陰(二つに割れる)
    for k, bits in enumerate(((1, 1, 1), (1, 1, 0), (1, 0, 1), (1, 0, 0), (0, 0, 0), (0, 0, 1), (0, 1, 0), (0, 1, 1))):
        a = -np.pi / 2 + TAU * k / 8
        c, s = np.cos(a), np.sin(a)
        t = .52 + .20 * k / 8
        for j, bit in enumerate(bits):
            q = .625 - j * .042
            for lo, hi in (((-.105, .105),) if bit else ((-.105, -.022), (.022, .105))):
                f.line([(c * q - s * lo, s * q + c * lo), (c * q - s * hi, s * q + c * hi)], .013, t + j * .006, t + j * .006 + .005, 60 + k * 3 + j, .3, (.02, .08))
    f.line(ring(.500, a0=1.1, seed=4), .008, .70, .76, 4, .25)
    # 五角の結び（五行の巡り）
    P = [(-np.pi / 2 + TAU * k / 5) for k in range(5)]
    for k in range(5):
        a, b = P[(k * 2) % 5], P[(k * 2 + 2) % 5]
        A, B = np.array([np.cos(a), np.sin(a)]) * .475, np.array([np.cos(b), np.sin(b)]) * .475
        f.line(np.linspace(A, B, 30), .0085, .76 + .02 * k, .78 + .02 * k, 100 + k, .45, (.04, .30))
    f.line(ring(.175, a0=-2.4, seed=5, n=80), .010, .87, .90, 5, .3)
    for k, ch in enumerate("木火土砂水"):                          # 金の代わりに砂
        a = P[k]
        f.char(ch, np.cos(a) * .335, np.sin(a) * .335, .088, a + np.pi / 2, .88 + .015 * k, .89 + .015 * k)
    f.b[(np.hypot(f.X, f.Y) < .16)] = -1
    f.char("封", 0, 0, .155, 0, .96, 1)
    f.b[np.maximum(abs(f.X), abs(f.Y)) > .985] = -1
    return f.done(2)


@sprite("seal_ring_inner", "封印式", 128, 1, 1, ramp="ink", use="封印式の内輪（中央は空き）。外輪と逆に回すと式が動いて見える")
def seal_ring_inner():
    f = Form(128, 5)
    f.line(ring(.93, seed=7), .034, 0, .2, 7)
    f.line(ring(.52, a0=1.9, seed=8), .024, .2, .35, 8)
    for k, ch in enumerate("天無止縛幻忍"):
        a = -np.pi / 2 + TAU * k / 6
        f.char(ch, np.cos(a) * .725, np.sin(a) * .725, .185, a + np.pi / 2, .35 + .1 * k, .44 + .1 * k)
        m = a + TAU / 12
        for q in (.63, .725, .82):
            f.line([(np.cos(m - .06) * q, np.sin(m - .06) * q), (np.cos(m + .06) * q, np.sin(m + .06) * q)], .018, .44 + .1 * k, .45 + .1 * k, 30 + k, .2)
    return f.done()


@sprite("seal_square", "封印式", 256, 1, 1, ramp="ink", use="方陣の式。結界の床・壁の面。四隅に封、辺に縦書きの呪")
def seal_square():
    f = Form(256, 3)

    def box(r, w, t0, t1, seed):
        c = [(-r, -r), (r, -r), (r, r), (-r, r), (-r, -r)]
        for k in range(4):
            a, b = np.array(c[k]), np.array(c[k + 1])
            e = (b - a) / np.linalg.norm(b - a) * .035                         # 角で筆がはみ出す
            f.line(np.linspace(a - e, b + e, 40) + .004 * np.sin(np.linspace(0, 7, 40) + k)[:, None], w, lerp(t0, t1, k / 4), lerp(t0, t1, (k + 1) / 4), seed + k, .5, (.02, .12))
    box(.90, .017, 0, .14, 1)
    box(.60, .012, .14, .24, 9)
    txt = "無天止縛幻散封忍"
    n = 0
    for side in range(4):
        a = side * np.pi / 2
        c, s = np.cos(a), np.sin(a)
        for j in range(6):
            x, y = (j - 2.5) * .195, -.75
            t = .26 + .40 * n / 24
            f.char(txt[(n * 3 + side) % 8], x * c - y * s, x * s + y * c, .086, a, t, t + .015)
            n += 1
        x, y = -.75, -.75
        f.char("封", x * c - y * s, x * s + y * c, .125, a, .66 + .02 * side, .68 + .02 * side)
    for k in range(4):                                                          # 内の菱と十字
        a, b = k * np.pi / 2 - np.pi / 2, (k + 1) * np.pi / 2 - np.pi / 2
        A, B = np.array([np.cos(a), np.sin(a)]) * .57, np.array([np.cos(b), np.sin(b)]) * .57
        f.line(np.linspace(A, B, 40), .012, .74 + .03 * k, .77 + .03 * k, 40 + k, .5, (.03, .25))
        m = (A + B) / 2 * 1.42
        f.char("子卯午酉"[k], *(m * 1.0), .085, 0, .84 + .01 * k, .85 + .01 * k)
    f.line(ring(.315, a0=2.6, seed=11), .014, .88, .94, 11, .4)
    f.char("縛", 0, 0, .27, 0, .94, 1, .5)
    f.b[np.maximum(abs(f.X), abs(f.Y)) > .985] = -1
    return f.done(2)


@sprite("seal_line", "封印式", 128, 1, 1, ramp="ink", use="横に流れる呪の帯（左右がつながる）。体に巻き付く封印・地を走る式のリボンに", bleed=True)
def seal_line():
    f = Form(128, 5)
    tx = "封天縛無止幻"
    for y, s in ((-.70, 1), (.70, 2)):
        x = np.linspace(-1.1, 1.1, 60)
        f.line(np.stack([x, y + .012 * np.sin(x * np.pi * 2 + s)], -1), .035, 0, 1, s, .1, (0.0001, 0.0001))
    for k, ch in enumerate(tx):
        f.char(ch, -1 + (k + .5) / 3, -.29 if k % 2 == 0 else .29, .29, 0, k / 6, k / 6 + .1, .5)
    return f.done()


@sprite("seal_chain", "封印式", 128, 1, 1, ramp="gold", use="封印の鎖。左右がつながる（リボンに貼って流す）", bleed=True)
def seal_chain():
    ss = 6
    X, Y = grid(128, ss)
    b = np.full(X.shape, -1, np.int16)
    zb = np.full(X.shape, -9.0)
    per = 2 / 3.0                                                               # 正面の環3つと横向きの環3つ
    for k in range(-1, 5):
        cx = -1 + per * k
        # 正面の環: 長円の筒
        qx = np.abs(X - cx) - .155
        d = np.hypot(np.maximum(qx, 0), Y) - .235
        r = .082
        m = np.abs(d) < r
        h = np.sqrt(np.clip(1 - (d / r) ** 2, 0, 1))
        nx, ny = np.where(qx > 0, np.sign(X - cx) * qx, 0), Y
        ln = np.hypot(nx, ny) + 1e-6
        lum = .5 * h + .5 * (d / r) * (-.45 * nx / ln - .9 * ny / ln)
        z = h * r
        # 横向きの環が左端では上、右端では下を通る
        z = z + np.where((X > cx) == (Y < 0), .05, -.05) * (np.abs(X - cx) > .2)
        k1 = m & (z > zb)
        zb[k1] = z[k1]
        b[k1] = np.digitize(lum, (.02, .30, .56, .78))[k1]
        # 横向きの環（細い棒に見える）
        cx2 = cx + per / 2
        qx = np.clip(np.abs(X - cx2) - .175, 0, None)
        d = np.hypot(qx, Y)
        r = .088
        m = d < r
        h = np.sqrt(np.clip(1 - (d / r) ** 2, 0, 1))
        lum = .5 * h - .55 * Y / r
        k1 = m & (h * r > zb)
        zb[k1] = (h * r)[k1]
        b[k1] = np.digitize(lum, (-.05, .28, .58, .84))[k1]
    out = ndi.binary_dilation(b >= 0, iterations=ss) & (b < 0)
    b[out] = 0
    p = pixelate(b, 5, ss, .5, min_px=4)
    x = np.tile((np.arange(128) + .5) / 128, (128, 1))
    return compose(p, (.05, .30, .54, .80, 1), (0, .1, .25, .45, .7), order=np.where(p >= 0, rank01(1 - x + .08 * noise.fbm(x * 8, x.T * 8, .5, octaves=2, seed=3), p >= 0), 0))


@sprite("seal_stamp", "封印式", 64, 8, 24, ramp="seal", use="朱の押印（忍の字）。押した瞬間の滲み→乾いて落ち着く")
def seal_stamp():
    ss = 6
    X, Y = grid(64, ss)
    x, y = X * .996 + Y * .087, -X * .087 + Y * .996                                  # わずかに傾けて押す
    g = sample(kanji.mask("忍"), x / .80, y / .80)
    n = noise.fbm(X * 7, Y * 7, .5, octaves=3, seed=4)
    q = np.maximum(abs(x), abs(y)) + .06 * np.maximum(np.hypot(np.maximum(abs(x) - .6, 0), np.maximum(abs(y) - .6, 0)) - .1, 0)
    fr = []
    for i in range(8):
        t = i / 7
        sq = .84 + .02 * n
        body = (q < sq) & ~(g + .15 * n > .48) & ~((q < .74) & (q > .70) & (n < .3))
        wear = noise.fbm(X * 10, Y * 10, .5, octaves=2, seed=9) + .25 * noise.fbm(X * 2, Y * 2, .5, octaves=2, seed=2)
        body &= wear < .42 + .3 * (1 - t)
        b = np.full(X.shape, -1, np.int16)
        b[body] = 2 if i > 1 else 3
        b[body & (n > .20)] = 1 if i > 2 else 2
        if i < 4:
            b[(b < 0) & (q < sq + .07 * (1 - i / 4)) & (q > sq - .02)] = (3, 3, 2, 1)[i]
        fr.append(compose(pixelate(b, 4, ss, .5, keep=1, min_px=3), (.22, .40, .52, .82), (.0, .0, .05, .5) if i < 3 else 0, seed=2, scale=5))
    return np.array(fr)


# ---------------------------------------------------------------- 札（固有色）
def _hex(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255


def talisman(chars, head, seed):
    """紙の札。縦長（幅56×高さ116画素）"""
    ss = 4
    X, Y = grid(128, ss)
    w, h = .43, .905
    n = noise.fbm(X * 9, Y * 9, .5, octaves=3, seed=seed)
    fib = noise.fbm(X * 50, Y * 6, .5, octaves=2, seed=seed + 1)
    edge = .012 * noise.fbm(X * 16, Y * 16, .5, octaves=2, seed=seed + 2)
    ins = (np.abs(X) < w + edge) & (np.abs(Y) < h + edge) & (np.abs(X) + np.abs(Y) < w + h - .045)
    pal = [_hex(c) for c in ("8A7452", "D8C49A", "EADBB8", "F6ECD2", "17131A", "3A3036", "A8201C", "D2453A")]
    b = np.full(X.shape, 2, np.int16)
    b[n + .4 * fib > .32] = 3
    b[n + .4 * fib < -.36] = 1
    b[(Y > .30) & (n > .1) & (Y + .3 * n > .74)] = 1                                     # 下がり汚れ
    f = Form(128, ss)
    for x in (-1, 1):
        f.line([(x * (w - .055), -h + .06), (x * (w - .055), h - .06)], .011, 0, 1, seed + x, .3)
    for y in (-1, 1):
        f.line([(-w + .05, y * (h - .06)), (w - .05, y * (h - .06))], .011, 0, 1, seed + 5 + y, .3)
    red = f.b.copy()
    f.b[:] = -1
    for k, (ch, y, r) in enumerate(chars):
        f.char(ch, .01, y, r, .02 * (-1) ** k, 0, 1, .45)
    # 札の尾: 筆を止めずに引いた渦
    a = np.linspace(0, 1, 70)
    tail = np.stack([.22 * np.sin(a * 11) * (1 - a * .8), .52 + .26 * a], -1)
    f.line(tail, .022, 0, 1, seed + 9, .5, (.05, .35))
    b[red >= 0] = 7
    b[(red >= 0) & (red < 1)] = 6
    b[f.b >= 0] = np.where(f.b >= 1, 5, 4)[f.b >= 0]
    st = np.maximum(abs(X - .0), abs(Y + .70))
    gl = sample(kanji.mask(head), X / .165, (Y + .70) / .165)
    b[(st < .135 + edge) & (n < .42)] = 6
    b[(st < .135) & (gl > .5)] = 3
    b[~ins] = -1
    rim = ndi.binary_erosion(ins, iterations=ss) ^ ins
    b[rim & (X > -.2) & (b < 4)] = 0
    p = pixelate(b, 8, ss, .5, keep=1, min_px=3)
    out = np.zeros((128, 128, 4), np.float32)
    m = p >= 0
    out[m, :3] = np.array(pal)[p[m]]
    out[m, 3] = 1
    return out


sprite("talisman", "封印式", 128, 1, 1, mode="color", ramp="paper", use="封の札（表）。紙の色つき。板に貼る・投げる・貼り付く")(lambda: talisman((("封", -.27, .28), ("縛", .22, .24)), "忍", 3))
sprite("talisman_baku", "封印式", 128, 1, 1, mode="color", ramp="paper", use="爆の起爆札（表）")(lambda: talisman((("爆", -.10, .36),), "火", 13))
