"""宵闇の外套: 布の画像5色・縁の光の濃淡・襟の模型。
python3 tools/items/gaitou.py [一覧.png]

布の画像は、背から見た姿で描く。左右の布は中央で接し、上半分が表、下半分が裏。幅は裾の幅(px)で決まり、上の段は中央寄りの狭い範囲だけが使われる
（client/cloth/ClothSheet の flare と同じ式。片方だけ変えないこと）。"""
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from art.wagara import wagara  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/nk/wear')
D = 3                      # 1px あたりの画素
W, H = 36 * D, 24 * D      # 片側
TOP, HEM, FLARE = 1.75, 11.8, 1.12   # GaitouCloth.half と同じ値

# 地: 影→明 の7段。上は濃く、裾へ向かって宵の色へ移る。(肩の色の段, 裾の色の段, 裏地の段, 紋と縫い目の段)
COLORS = {
    'yoiyami': (['070913', '0e1122', '161b34', '202747', '2e375e', '46517c', '6b78a4'], ['0d0817', '1a1029', '291a3d', '3b2754', '53396f', '755690', 'a084b4'],
                ['1c0813', '34101f', '541a2c', '76283a', '9a3f4a', 'c06a68', 'e2a090'], ['3b3444', '6f6874', 'a9a3a4', 'd9d4c6', 'fbf7e8']),
    'hi': (['14060b', '2a0b12', '471219', '6a1a1f', '922a27', 'bb4a3a', 'dc7f62'], ['10060c', '240a14', '3c0f1c', '5a1622', '7e232b', 'a53f3c', 'cc7462'],
           ['0b0910', '15121c', '221d2a', '322b3a', '494052', '6a5f70', '948896'], ['4a2614', '87501f', 'c08a3a', 'e8c069', 'fff0b8']),
    'tokiwa': (['060f0e', '0c1c19', '142d27', '1e4237', '2f5c4a', '4d7f66', '7ba78a'], ['07120f', '0f2119', '1a3423', '294a2e', '40653b', '62875a', '90ad82'],
               ['1a1008', '30200f', '4c351a', '6b4c25', '8d6b36', 'b29254', 'd6bd84'], ['33301c', '6b6334', 'a89a54', 'd9cc84', 'f8f2c4']),
    'karecha': (['120a0a', '231512', '38231b', '503427', '6e4b37', '936c50', 'bb9672'], ['130a0c', '261414', '3e221b', '583323', '784a30', '9f6d46', 'c79a6c'],
                ['07131a', '0d232c', '153743', '1f4e5a', '316b75', '54919a', '87b8ba'], ['3c2a18', '7a5a30', 'b38f50', 'dfc284', 'fbeec4']),
    'shironeri': (['4c4a5c', '737083', '9c98a3', 'c0bbbe', 'dbd6d0', 'efebe0', 'fdfbf3'], ['3f4560', '656d88', '8f97ab', 'b5bbc6', 'd3d6d9', 'eaebe8', 'fbfbf6'],
                  ['0c1028', '141c40', '1f2c5c', '2e407a', '46609c', '6d8abc', 'a2b9d8'], ['2a2436', '4a4058', '736880', 'a096a4', 'd0c8cc']),
}


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


def noise(w, h, px, py, seed, wrap=False):
    g = np.random.default_rng(seed).uniform(-1, 1, (int(h / py) + 4, int(w / px) + 4))
    y, x = np.mgrid[0:h, 0:w]
    x, y = (x + .5) / px + .37, (y + .5) / py + .61
    i, j = x.astype(int), y.astype(int)
    u, v = x - i, y - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
    return (g[j, i] * (1 - u) + g[j, i + 1] * u) * (1 - v) + (g[j + 1, i] * (1 - u) + g[j + 1, i + 1] * u) * v


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


Y, X = np.mgrid[0:H, 0:W]
PX, PY = (X + .5) / D, (Y + .5) / D                    # 背骨から外へ、上から下へ(px)
S = PY / 24
WIDE = 3 * (TOP + (HEM - TOP) * S ** FLARE)            # その高さでの布の幅
U = PX / WIDE                                          # 0=背骨 1=外の縁


def tear(side):
    """破れた裾。1画素の列ごとに、下から何画素欠けているか。大きな舌が6つ、間に深い裂け目、ほつれた糸"""
    r = np.random.default_rng(31 + side)
    d = np.zeros(W)
    x = 0.
    k = 0
    while x < W:
        w = r.uniform(12, 25)
        deep = r.uniform(3, 8) if k % 2 else r.uniform(8, 17)
        lean = r.uniform(.32, .70)
        for i in range(W):
            t = (i - x) / w
            if 0 <= t < 1:
                v = (1 - t / lean) if t < lean else (t - lean) / (1 - lean)
                d[i] = deep * v ** 1.25 + (1.5 if k % 3 == 1 else 0)
        x += w
        k += 1
    d += r.integers(0, 2, W) * (r.random(W) < .30)     # 小さなほつれ
    return np.round(d)


def cut(side):
    solid = np.ones((H, W), bool)
    d = tear(side)
    for i in range(W):
        n = int(d[i])
        if n:
            solid[H - n:, i] = False
    r = np.random.default_rng(77 + side)
    # 裾から上へ走る細い裂け目
    for x0, top, w in ((24 + 4 * side, 21, 2.2), (62 - 5 * side, 27, 2.6), (90, 18, 2.0)):
        x = float(x0)
        for y in range(H - 1, H - top, -1):
            q = (y - (H - top)) / top
            half = w * q ** .8 / 2
            solid[y, (X[0] + .5 > x - half) & (X[0] + .5 < x + half)] = False
            x += r.uniform(-.5, .5) + .10 * (1 if x0 < 60 else -1)
    # 外の縁の欠け
    ox = U * 1.0
    for y0, w, dep in ((40, 7, .05), (54, 9, .08), (63, 6, .06)):
        solid &= ~((np.abs(Y - y0) < w / 2) & (ox > 1 - dep * (1 - np.abs(Y - y0) / (w / 2))))
    # 虫食いの穴
    for cx, cy, a in ((44 + 6 * side, 55, 1.6), (80 - 8 * side, 49, 1.3)):
        solid &= ~(np.hypot(X - cx, (Y - cy) * .8) < a)
    lab, n = ndimage.label(solid)
    if n > 1:                                          # 離れた切れ端は捨てる
        keep = np.argmax(ndimage.sum(solid, lab, range(1, n + 1))) + 1
        solid = lab == keep
    return solid


def crest():
    """紋の片側: 三日月と、それを抱く夜鷹の翼。中央で合わさって一つになる。返り値は 0..1 の濃さ"""
    m = np.zeros((H, W))
    # 垂れている時は布が横に縮むので、横を 1.45 倍に描いておく
    x, y = PX / 1.45, PY - 8.4
    r1, r2 = np.hypot(x, y + .2), np.hypot(x, y + 1.5)
    m = np.maximum(m, ((r1 < 2.75) & (r2 > 2.35)) * 1.0)             # 上へ開いた三日月
    for i, (a, n, w) in enumerate(((-34, 7.6, .62), (-14, 7.4, .62), (6, 6.6, .58), (26, 5.4, .54), (46, 4.0, .46))):
        t = np.radians(a)
        ux, uy = x - .9, y + .5 - i * .42
        along, off = ux * np.cos(t) + uy * np.sin(t), -ux * np.sin(t) + uy * np.cos(t)
        off = off + .045 * (along - 2) ** 2 - .10                    # 羽の反り
        q = along / n
        wid = w * np.sin(np.pi * np.clip(q, 0, 1) ** .62) ** .7
        f = (np.abs(off) < wid) & (np.hypot(x, y + .2) > 3.25) & (q > .22) & (q < 1)
        m = np.maximum(m, f * np.where(np.abs(off) < .12, .45, .92 - .25 * (off > 0)))
    d = np.hypot(x, y - 3.55)                                        # 下の一粒
    m = np.maximum(m, (d < .52) * 1.0)
    return m


def shade(ramp, t):
    """0..1 → 段。中間は市松で混ぜず、段のまま（画素の絵として読める）"""
    c = np.stack([rgb(h) for h in ramp])
    i = np.clip(np.round(t * (len(ramp) - 1)), 0, len(ramp) - 1).astype(int)
    return c[i]


def outer(name, side, solid, edge):
    top, hem, _, thread = COLORS[name]
    # 襞: 上から裾へ扇に広がる。光は左上から
    f = 2 * np.pi * (2.6 * U + .10 * np.sin(PY * .22 + side)) + side * 1.1
    fold = np.sin(f + .5 * np.sin(f)) * .5
    small = noise(W, H, 5, 60, 5 + side) * .5
    tone = .40 + fold * .15 * smooth(0, .3, S) + small * .10
    # 織り: 経糸の細い筋と、緯糸のうねり
    tone += (noise(W, H, 1.0, 14, 11 + side) * .055) + (((X + (Y // 2)) % 3 == 0) * .035 - .012)
    tone += noise(W, H, 26, 16, 3 + side) * .07
    tone += .10 * (1 - smooth(0, .10, S)) - .12 * smooth(.62, .98, S)
    # 地紋: 青海波を、霞の帯の形にだけ織り出す
    wave = wagara('seigaiha', 48, 48, line=1.15)
    wave = np.tile(wave, (3, 3))[:H, :W] if side > 0 else np.tile(wave[:, ::-1], (3, 3))[:H, :W]
    haze = noise(W, H, 40, 7, 21 + side) + noise(W, H, 18, 4, 22 + side) * .5
    band = smooth(.05, .28, haze) * smooth(.36, .52, S) * (1 - smooth(.86, .97, S))
    tone += (wave - .35) * .17 * band
    lo, hi = shade(top, np.clip(tone, 0, 1)), shade(hem, np.clip(tone, 0, 1))
    k = smooth(.30, .92, S + noise(W, H, 30, 8, 41 + side) * .10)
    k = np.round(k * 5) / 5
    im = lo * (1 - k[..., None]) + hi * k[..., None]
    # 砂子: 霞の縁に散る細かな金銀
    r = np.random.default_rng(90 + side)
    for _ in range(46):
        x, y = r.integers(4, W - 4), r.integers(int(H * .34), int(H * .84))
        if abs(haze[y, x] - .08) < .16 and U[y, x] < .96:
            im[y, x] = rgb(thread[2 if r.random() < .6 else 3])
    # 紋
    c = crest()
    sh = np.clip(np.roll(c, (1, 1), (0, 1)), 0, 1)
    im = np.where(((sh > .2) & (c < .2))[..., None], im * .55, im)
    t = np.clip(c * .80 + fold * .10 + ((X + Y) % 2) * .06 - .04, 0, 1)
    im = np.where((c > .2)[..., None], shade(thread, t), im)
    # 背の縫い目と、外の縁の押さえ縫い
    seam = PX < .7
    im = np.where((seam & (PY < 9))[..., None], im * .62, im)
    im = np.where(((np.abs(PX - 1.15) < .17) & (PY < 9.4) & (Y % 5 < 3))[..., None], shade(thread, np.full((H, W), .42)), im)
    trim = (1 - U) * WIDE
    im = np.where((trim < 1.5)[..., None], shade(top, np.clip(.62 - trim * .16 + (Y % 4 < 2) * .05, 0, 1)), im)
    im = np.where(((np.abs(trim - 1.75) < .18) & (Y % 6 < 4) & (S < .8))[..., None], shade(thread, np.full((H, W), .5)), im)
    return burnt(im, edge)


def inner(name, side, solid, edge):
    _, _, ramp, _ = COLORS[name]
    f = 2 * np.pi * 2.6 * U + side
    tone = .34 - np.sin(f) * .10 + noise(W, H, 5, 50, 61 + side) * .06 + noise(W, H, 1, 10, 63 + side) * .035
    tone -= .16 * (1 - smooth(0, .4, S))
    a = wagara('asanoha', 32, 56, line=1.2)
    a = np.tile(a, (H // 56 + 1, W // 32 + 1))[:H, :W]
    tone += (a > .5) * .15
    im = shade(ramp, np.clip(tone, 0, 1))
    trim = (1 - U) * WIDE
    im = np.where((trim < 1.7)[..., None], shade(COLORS[name][0], np.clip(.42 - trim * .1, 0, 1)), im)
    return burnt(im, edge)


def burnt(im, edge):
    """裾は焦げたように沈み、光る縁を引き立てる"""
    k = np.select([edge <= 3, edge <= 5, edge <= 8, edge <= 12], [.36, .50, .70, .86], 1.0)
    return im * k[..., None]


def glow(solid, edge, side):
    """白いほど芯。破れた縁に細い芯、そこから糸に沿って上へ滲み、火の粉のような粒が残る"""
    v = np.select([edge <= 1.01, edge <= 2.1, edge <= 3.1, edge <= 4.3], [1.0, .70, .42, .20], 0.)
    fade = smooth(.44, .86, S)                          # 上へ行くほど消える
    v = v * np.maximum(fade, .0)
    r = np.random.default_rng(140 + side)
    # 縁から糸を伝って昇る筋
    for _ in range(26):
        x = int(r.integers(2, W - 2))
        ys = np.where(solid[:, x])[0]
        if not len(ys):
            continue
        y0, n = ys[-1], int(r.integers(5, 15))
        for i in range(n):
            y = y0 - i
            q = 1 - i / n
            if y > 0 and solid[y, x]:
                v[y, x] = max(v[y, x], .62 * q ** 1.4)
            if r.random() < .16:
                x = int(np.clip(x + r.choice([-1, 1]), 0, W - 1))
    for _ in range(30):
        x, y = int(r.integers(2, W - 2)), int(r.integers(int(H * .60), H))
        if solid[y, x] and edge[y, x] > 4:
            v[y, x] = max(v[y, x], r.uniform(.25, .75))
    return np.where(solid, v, 0)


def edges(solid):
    """切れた所からの距離（画素）。型紙の外は布が続いているものとして扱い、外の縁も光らせる"""
    pad = np.pad(solid, ((40, 0), (40, 1)), 'edge')
    pad = np.vstack([pad, np.zeros((1, pad.shape[1]), bool)])
    d = ndimage.distance_transform_edt(pad)[40:-1, 40:-1]
    side = (1 - U) * WIDE * D + .6
    return np.where(solid, np.minimum(d, np.maximum(side, .6)), 0)


def paint():
    parts = {s: cut(s) for s in (1, -1)}
    dist = {s: edges(parts[s]) for s in parts}
    imgs = {}
    for name in COLORS:
        o = np.zeros((H * 2, W * 2, 4))
        for s in (1, -1):
            a = parts[s] * 255.
            for row, fn in ((0, outer), (H, inner)):
                q = np.dstack([fn(name, s, parts[s], dist[s]), a])
                if s < 0:
                    o[row:row + H, :W] = q[:, ::-1]
                else:
                    o[row:row + H, W:] = q
        im = Image.fromarray(np.clip(o, 0, 255).astype('uint8'), 'RGBA')
        im.save(f'{OUT}/gaitou_{name}.png', optimize=True)
        imgs[name] = im
    g = np.zeros((H * 2, W * 2, 4))
    for s in (1, -1):
        v = glow(parts[s], dist[s], s)
        q = np.dstack([v * 255] * 3 + [(v > .02) * 255.])
        for row in (0, H):
            if s < 0:
                g[row:row + H, :W] = q[:, ::-1]
            else:
                g[row:row + H, W:] = q
    gi = Image.fromarray(np.clip(g, 0, 255).astype('uint8'), 'RGBA')
    gi.save(f'{OUT}/gaitou_glow.png', optimize=True)
    return imgs, gi


def sheet(imgs, g, path):
    k = 3
    keep = np.hstack([(U <= 1)[:, ::-1], U <= 1])
    keep = np.vstack([keep, keep])
    c = Image.new('RGB', (W * 2 * k * 3 + 40, H * 2 * k * 2 + 30), (92, 96, 104))
    for i, (n, im) in enumerate(list(imgs.items()) + [('glow', g)]):
        a = np.array(im)
        a[..., 3] = np.where(keep, a[..., 3], a[..., 3] // 5)
        q = Image.fromarray(a, 'RGBA').resize((W * 2 * k, H * 2 * k), 0)
        c.paste(q, (10 + (i % 3) * (W * 2 * k + 10), 10 + (i // 3) * (H * 2 * k + 10)), q)
    c.save(path)


# ---------------------------------------------------------------- 襟・肩当て・留め具
def hx(h):
    return int(h, 16)


def eri(name):
    """首を囲む立ち襟、肩を覆う短い肩布、胸の前の留め具と組紐。布の上の端はこの肩布の下に隠れる"""
    import math
    from nk.model import Model, V
    from nk import paint as P
    top, hem_, lining, thread = COLORS[name]
    base = (hx(top[1]), hx(top[3]), hx(top[5]))
    ura = (hx(lining[1]), hx(lining[3]), hx(lining[5]))
    kin = (hx(thread[0]), hx(thread[2]), hx(thread[4]))
    f = P.cloth(base, fold=.30, weave=.55, tone=.50, seed=3) + P.hem(kin, .42, sides='b', line=True)
    neck = P.cloth(base, fold=.22, weave=.5, tone=.56, seed=5) + P.hem(kin, .30, sides='tlr', line=True)
    inside = P.cloth(ura, fold=.2, weave=.5, tone=.46, seed=7)
    metal = P.gold(tone=.52) if name != 'yoiyami' else P.steel((0x4A4652, 0xA9A3A4, 0xFBF7E8), tone=.55, scratch=.2)
    m = Model('wear/gaitou_eri', 3, seed=41, max_size=512)
    c = m.bone('chest', None, (0, 18, 0))

    def ring(y, rx, rz, a0, a1, n=15, fr=0., lift=lambda a: 0.):
        """体の周りの帯の一段。角度 0=背、±180=前"""
        out = []
        for i in range(n):
            a = math.radians(a0 + (a1 - a0) * i / (n - 1))
            sx, cz = math.sin(a), math.cos(a)
            k = (abs(sx) ** 3.2 + abs(cz) ** 3.2) ** (-1 / 3.2)      # 角の丸い四角
            out.append(V(sx * k * rx, y + lift(a), cz * k * rz + fr))
        return out
    # 立ち襟: 背で高く、前は斜めに落ちて開く。外が地、内が裏地
    low = lambda a: -2.5 * max(0, (abs(a) - 1.7) / 1.2) ** 1.4
    hi = lambda a: -3.6 * max(0, (abs(a) - 1.35) / 1.5) ** 1.3 + .35 * math.cos(a)
    out = [ring(27.0, 5.35, 5.45, -152, 152, lift=hi), ring(25.4, 4.95, 4.95, -156, 156, lift=lambda a: (hi(a) + low(a)) / 2), ring(23.7, 4.50, 4.05, -160, 160, lift=low)]
    c.surface(out, neck, density=4, two_sided=False, name='eri')
    ins = [[p + V(-p[0], 0, -p[2]) * (.30 / max(1e-6, math.hypot(p[0], p[2]))) for p in r] for r in out]
    c.surface([r[::-1] for r in ins], inside, density=4, two_sided=False, name='eri_ura')
    c.surface([[a for a in ins[0]], [b for b in out[0]]], P.cloth(kin, fold=0, weave=.3, tone=.5), density=4, two_sided=True, name='eri_fuchi')
    # 肩布: 襟の根元から肩の角を越えて落ちる。裾は浅い山形
    def yoke(grow, y0, y1, y2, drop, mat, tag, a=158):
        wave = lambda k: (lambda t: drop * abs(math.sin(t * k)))
        g = [ring(y0, 4.2 + grow, 3.6 + grow, -a, a, 25, lift=lambda t: -.9 * max(0, (abs(t) - 1.9)) ** 1.2),
             ring(y1, 5.0 + grow, 3.2 + grow, -a, a, 25, lift=lambda t: -.8 * max(0, (abs(t) - 1.9)) ** 1.2),
             ring((y1 + y2) / 2 + .25, 5.75 + grow, 3.45 + grow, -a, a, 25),
             ring(y2, 5.95 + grow, 3.62 + grow, -a, a, 25, lift=wave(3.5))]
        c.surface(g, mat, density=3, two_sided=True, name=tag)
    yoke(.0, 24.3, 24.55, 21.3, -.9, f, 'kata_shita')
    yoke(.26, 24.5, 24.82, 22.7, -.7, P.cloth(base, fold=.26, weave=.55, tone=.60, seed=9) + P.hem(kin, .42, sides='b', line=True), 'kata_ue')
    # 留め具: 三日月を二つ向かい合わせた金具と、間を渡す組紐
    himo = P.rope(kin, pitch=.8, tone=.48)
    for s in (1, -1):
        c.lathe([(.02, .50), (.75, .42), (1.12, .10), (1.15, -.20), (.02, -.24)], metal, center=(s * 2.35, 22.3, -4.02), segs=10, axis='z', density=5, name='kanagu')
        c.lathe([(.02, .74), (.42, .66), (.55, .40)], P.lacquer(ura, tone=.5), center=(s * 2.35, 22.3, -4.02), segs=8, axis='z', density=5, name='tama')
    for dy in (.28, -.36):
        c.tube([(2.2, 22.3 + dy, -4.3), (1.0, 21.75 + dy * 1.4, -4.55), (0, 21.55 + dy * 1.5, -4.62), (-1.0, 21.75 + dy * 1.4, -4.55), (-2.2, 22.3 + dy, -4.3)], [.26, .26], himo, segs=5, n=9, density=5, name='himo')
    c.lathe([(.02, .55), (.55, .40), (.66, 0), (.55, -.40), (.02, -.55)], himo, center=(0, 21.5, -4.72), segs=8, density=5, name='musubi')
    # 結び目から下がる二本の房（揺れる）
    for tag, x, L in (('r', .45, 3.5), ('l', -.45, 2.8)):
        p = [V(x, 21.2, -4.72), V(x * 1.4, 21.2 - L * .5, -4.75), V(x * 1.5, 21.2 - L, -4.72)]
        a = m.bone(f'fusa_{tag}1', 'chest', p[0], dyn=dict(stiff=.10, damp=.86, grav=.55, drag=.8, limit=[60, 30, 50]))
        a.tube([p[0], p[1]], [.20, .20], himo, segs=5, n=3, density=5, name='himo')
        b = m.bone(f'fusa_{tag}2', a.name, p[1], dyn=dict(stiff=.08, damp=.86, grav=.55, drag=.9, limit=[60, 30, 50]))
        b.tube([p[1], p[2] + V(0, .9, 0)], [.20, .20], himo, segs=5, n=3, density=5, name='himo')
        b.lathe([(.02, 1.0), (.36, .9), (.40, .55), (.34, .45), (.46, .1), (.62, -.9)], P.hair(kin, tone=.52), center=tuple(p[2]), segs=7, density=5, name='fusa')
    return m


def collars(path=None):
    from nk.render import turntable
    for n in COLORS:
        m = eri(n)
        m.finish(verbose=False)
        if n == 'yoiyami':
            m.save()
            made = os.path.join(OUT, 'gaitou_eri.png')
            assert os.path.exists(made), made
            if path:
                turntable(m, path, n=8, cols=4)
        im = Image.fromarray(m.image)
        im.save(os.path.join(OUT, f'gaitou_eri_{n}.png'))


if __name__ == '__main__':
    a, b = paint()
    collars(sys.argv[2] if len(sys.argv) > 2 else None)
    if len(sys.argv) > 1:
        sheet(a, b, sys.argv[1])
