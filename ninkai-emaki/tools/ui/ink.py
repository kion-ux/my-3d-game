"""UIの絵を描くための墨の道具箱（numpy）。

絵は2種類ある。
  mask  … 墨の型。R=調子(0.5で指定色そのまま、下は影、上は白へ) G=墨が届く順番(0→1) B=光の量 A=濃さ
          画面では色を掛け、「進み具合」を渡すと順番どおりに滲み出る/筆が走る。
  color … そのままの色（和紙・木など）。RGBA（乗算前）。
座標は [0,1] ではなく画素。GUIの1単位を4画素で描く。
"""
import re
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd


def rng(seed):
    return np.random.default_rng(seed)


def noise(h, w, cell, seed, octaves=1, aspect=1.0, tile=False):
    """なめらかな雑音 0..1。cell=模様の大きさ(px)、aspect>1 で横に伸びる"""
    out = np.zeros((h, w))
    amp, tot = 1.0, 0.0
    r = rng(seed)
    for _ in range(octaves):
        cy, cx = max(1.0, cell), max(1.0, cell * aspect)
        gy, gx = int(np.ceil(h / cy)) + 4, int(np.ceil(w / cx)) + 4
        g = r.random((gy, gx))
        y, x = np.mgrid[0:h, 0:w]
        out += amp * nd.map_coordinates(g, [y / cy + 1, x / cx + 1], order=3, mode='wrap' if tile else 'reflect')
        tot += amp
        amp *= 0.5
        cell /= 2
    out /= tot
    return np.clip(out, 0, 1)


def norm(a):
    return (a - a.min()) / max(1e-9, a.max() - a.min())


def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def mask(cov, tone=0.5, order=0.0, glow=0.0):
    h, w = cov.shape
    return np.stack([np.broadcast_to(np.asarray(c, float), (h, w)) for c in (tone, order, glow, cov)], -1).clip(0, 1)


# ------------------------------------------------------------------ 筆

def stroke_field(s, v, length, width, seed, dry=0.5, taper=(0.03, 0.10), wob=0.12, bristle=26):
    """筆の一画。s=進み0..1、v=幅方向-1..1、length/width=画素での長さと幅。濃さを返す。"""
    r = rng(seed)
    n = 1024
    # 穂先の毛ごとの墨量: 幅方向に細かく、進む方向に長く伸びた雑音
    tex = noise(bristle * 8, n, 8, seed + 1, 2, aspect=26)
    tex2 = noise(bristle * 8, n, 5, seed + 2, 1, aspect=70)
    vi = (np.clip(v, -1.15, 1.15) + 1.15) / 2.3 * (bristle * 8 - 1)
    si = np.clip(s, 0, 1) * (n - 1)
    t1 = nd.map_coordinates(tex, [vi, si], order=1)
    t2 = nd.map_coordinates(tex2, [vi, si], order=1)
    # 縁の揺れ
    e = noise(2, n, 40, seed + 3, 3)[0] - 0.5
    e2 = noise(2, n, 40, seed + 4, 3)[0] - 0.5
    ed = np.where(v < 0, nd.map_coordinates(e[None], [np.zeros_like(si), si], order=1),
                  nd.map_coordinates(e2[None], [np.zeros_like(si), si], order=1))
    lift = ss(0, taper[0], s) * (1 - ss(1 - taper[1], 1.0, s) * 0.75)
    half = (0.80 + ed * wob * 2) * (0.35 + 0.65 * lift)
    aa = 1.6 / max(2.0, width)
    body = 1 - ss(half - aa, half + aa, np.abs(v))
    dryness = dry * ss(0.25, 1.05, s) + 0.10 * ss(0.55, 0.95, np.abs(v))
    streak = ss(dryness - 0.10, dryness + 0.06, t1 * 0.55 + t2 * 0.45 - 0.04)
    head = ss(-0.004, 0.012, s) * (1 - ss(0.985, 1.0, s + (t2 - 0.5) * 0.10))
    return body * streak * head


def hstroke(w, h, seed, dry=0.5, pad=6, **kw):
    y, x = np.mgrid[0:h, 0:w].astype(float)
    s = (x - pad) / (w - 2 * pad)
    v = (y - h / 2 + 0.5) / (h / 2 - 1)
    cov = stroke_field(s, v, w, h, seed, dry, **kw)
    return cov, np.clip(s, 0, 1), v


def ring_field(n, r0, seed, width, dry=0.55, start=-90.0, sweep=350.0, **kw):
    """円相。start 度から時計回りに sweep 度"""
    y, x = np.mgrid[0:n, 0:n].astype(float)
    y, x = y - n / 2 + .5, x - n / 2 + .5
    rad = np.hypot(x, y)
    a = (np.degrees(np.arctan2(y, x)) - start) % 360
    s = a / sweep
    s = np.where(a > sweep, np.where(a > (sweep + 360) / 2, (a - 360) / sweep, a / sweep), s)
    v = (rad - r0) / (width / 2)
    return stroke_field(s, v, r0 * 6.28, width, seed, dry, **kw), np.clip(s, 0, 1), rad


def path_field(h, w, pts):
    """折れ線 pts への最短距離・進み・左右の符号"""
    p = np.asarray(pts, float)
    seg = np.diff(p, axis=0)
    ln = np.hypot(seg[:, 0], seg[:, 1])
    acc = np.concatenate([[0], np.cumsum(ln)])
    y, x = np.mgrid[0:h, 0:w].astype(float)
    best = np.full((h, w), 1e9)
    s = np.zeros((h, w))
    side = np.ones((h, w))
    for i in range(len(seg)):
        if ln[i] < 1e-6:
            continue
        dx, dy = x - p[i, 0], y - p[i, 1]
        raw = (dx * seg[i, 0] + dy * seg[i, 1]) / ln[i] ** 2
        t = np.clip(raw, 0, 1)
        # 端より外は s を外挿して穂先の丸みを作る
        d = np.hypot(dx - t * seg[i, 0], dy - t * seg[i, 1])
        m = d < best
        best = np.where(m, d, best)
        s = np.where(m, (acc[i] + t * ln[i]) / acc[-1], s)
        side = np.where(m, np.sign(seg[i, 0] * dy - seg[i, 1] * dx), side)
    return best, s, side, acc[-1]


def path_stroke(h, w, pts, width, seed, dry=0.4, profile=None, **kw):
    d, s, side, length = path_field(h, w, pts)
    prof = profile(s) if profile else 1.0
    v = d * side / (width / 2 * np.maximum(prof, 1e-3))
    r = stroke_field(np.clip(s, 0.02, 0.98), v, length, width, seed, dry, taper=(0.0, 0.0), **kw)
    return r, s


# ------------------------------------------------------------------ 図形

def parse(d, steps=18):
    """SVG風のパス文字列（M L C Q Z、絶対座標）を折れ線の組にする"""
    tok = re.findall(r'[MLCQZ]|-?\d+\.?\d*', d)
    out, cur, i, cmd = [], [], 0, None
    while i < len(tok):
        if tok[i].isalpha():
            cmd = tok[i]
            i += 1
            if cmd == 'Z':
                if cur:
                    out.append(cur)
                cur = []
                continue
        n = {'M': 2, 'L': 2, 'C': 6, 'Q': 4}[cmd]
        a = [float(t) for t in tok[i:i + n]]
        i += n
        if cmd == 'M':
            if cur:
                out.append(cur)
            cur = [(a[0], a[1])]
            cmd = 'L'
        elif cmd == 'L':
            cur.append((a[0], a[1]))
        else:
            p0 = cur[-1]
            P = [p0] + [(a[k], a[k + 1]) for k in range(0, n, 2)]
            for k in range(1, steps + 1):
                t = k / steps
                if cmd == 'C':
                    c = ((1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3)
                else:
                    c = ((1 - t) ** 2, 2 * t * (1 - t), t * t)
                cur.append((sum(ci * q[0] for ci, q in zip(c, P)), sum(ci * q[1] for ci, q in zip(c, P))))
    if cur:
        out.append(cur)
    return out


def fill(d, n, box=100.0, rough=0.0, seed=0, ssaa=4, rot=0.0):
    """パスを塗った濃さ。rough=縁の揺れ(box単位)。偶奇規則で穴も作れる"""
    N = n * ssaa
    acc = np.zeros((N, N), bool)
    polys = parse(d) if isinstance(d, str) else d
    c, s = np.cos(np.radians(rot)), np.sin(np.radians(rot))
    for p in polys:
        im = Image.new('1', (N, N))
        q = [((x - 50) * c - (y - 50) * s + 50, (x - 50) * s + (y - 50) * c + 50) for x, y in p] if rot else p
        ImageDraw.Draw(im).polygon([(x * N / box, y * N / box) for x, y in q], fill=1)
        acc ^= np.asarray(im)
    a = acc.astype(np.float32)
    if rough > 0:
        k = rough * N / box
        dy = (noise(N, N, N * 0.05, seed, 3) - .5) * 2 * k
        dx = (noise(N, N, N * 0.05, seed + 9, 3) - .5) * 2 * k
        y, x = np.mgrid[0:N, 0:N]
        a = nd.map_coordinates(a, [y + dy, x + dx], order=1)
    return a.reshape(n, ssaa, n, ssaa).mean((1, 3))


def over(dst, cov, tone, order=None, glow=None):
    """mask 絵の上に別の調子を重ねる"""
    a = cov
    A = dst[..., 3]
    out_a = a + A * (1 - a)
    with np.errstate(divide='ignore', invalid='ignore'):
        f = np.where(out_a > 0, a / np.maximum(out_a, 1e-6), 0)
    for i, v in ((0, tone), (1, order), (2, glow)):
        if v is not None:
            dst[..., i] = dst[..., i] * (1 - f) + v * f
    dst[..., 3] = out_a
    return dst


def splash(n, seed, fingers=16, base=0.17, drops=26, reach=0.47, squash=1.0):
    """墨の飛沫。中心の溜まり＋放射状の筋＋粒。ぼかして閾値を取り、水の張りを作る"""
    r = rng(seed)
    N = n * 2
    im = Image.new('L', (N, N))
    d = ImageDraw.Draw(im)
    c = N / 2

    def P(a, q):
        return c + np.cos(a) * q * N, c + np.sin(a) * q * N * squash
    ring = [P(a, base * (0.9 + 0.32 * r.random())) for a in np.linspace(0, 2 * np.pi, 22, endpoint=False)]
    d.polygon(ring, fill=255)
    for a in np.sort(r.random(fingers)) * 2 * np.pi:
        L = base + (reach - base) * r.random() ** 1.7
        wd = 0.012 + 0.030 * r.random()
        tip = 0.35 + 0.5 * r.random()
        pts = []
        for t in np.linspace(0, 1, 12):
            q = base * 0.6 + (L - base * 0.6) * t
            k = wd * (1 - t) ** 0.9 * (1.7 - t) + wd * 0.16
            pts.append((q, k))
        A = [P(a + k / max(q, .02), q) for q, k in pts] + [P(a - k / max(q, .02), q) for q, k in reversed(pts)]
        d.polygon(A, fill=255)
        x, y = P(a, L)
        k = wd * tip * N
        d.ellipse([x - k, y - k, x + k, y + k], fill=255)
        if r.random() < .75:                                       # 筋の先で千切れた粒
            for g in range(r.integers(1, 4)):
                x, y = P(a + r.normal(0, .05), min(.49, L + .02 + .035 * g + .02 * r.random()))
                k = wd * N * (0.55 - 0.13 * g) * r.random() + 1
                d.ellipse([x - k, y - k, x + k, y + k], fill=255)
    for _ in range(drops):
        a, q = r.random() * 6.283, base + (0.48 - base) * r.random() ** .7
        k = (0.0025 + 0.014 * r.random() ** 3) * N
        x, y = P(a, q)
        d.ellipse([x - k, y - k, x + k, y + k], fill=255)
    a = np.asarray(im, np.float32) / 255
    b = nd.gaussian_filter(a, N * 0.008)
    b = ss(0.40, 0.58, np.maximum(b, a * 0.62 * (nd.gaussian_filter(a, N * 0.002) > .5)))
    b = b.reshape(n, 2, n, 2).mean((1, 3))
    y, x = np.mgrid[0:n, 0:n] - n / 2
    rad = np.hypot(x, y / max(.2, squash)) / (n / 2)
    order = np.clip(rad * 0.85 + (noise(n, n, n * .06, seed + 5, 2) - .5) * .25, 0, 1)
    # 乾いた墨の縁は濃く、内側はわずかに薄い
    dist = nd.distance_transform_edt(b > .5)
    tone = 0.5 + 0.10 * ss(1, n * .06, dist) * noise(n, n, n * .10, seed + 7, 3)
    return b, tone, order


def wash(h, w, seed, soft, edge=0.35, base=0.9, rx=None, power=3.0):
    """墨の滲み。中央は濃く、縁は水が引いた跡のように不規則に薄れる"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    m = min(h, w)
    dx = np.minimum(x, w - 1 - x) / soft
    dy = np.minimum(y, h - 1 - y) / soft
    dx, dy = np.clip(dx, 0, 1), np.clip(dy, 0, 1)
    d = 1 - (np.clip((1 - dx) ** power + (1 - dy) ** power, 0, 1)) ** (1 / power)
    n1 = noise(h, w, soft * .55, seed, 4)
    n2 = noise(h, w, soft * 1.6, seed + 3, 3)
    f = d * (1 + edge) - edge * (0.55 * n1 + 0.45 * n2) * 1.5 * (1 - d * .6)
    a = ss(0.0, 0.62, f)
    tide = np.exp(-((f - 0.12) / 0.05) ** 2) * 0.16                 # 縁に残る墨の線
    cov = np.clip(a * base * (0.90 + 0.10 * n2) + tide * (a > .01), 0, 1)
    order = np.clip(1 - d * .8 + (n1 - .5) * .5, 0, 1)
    return cov, 0.5 + 0.05 * (n2 - .5), order


def hexrgb(h):
    return np.array([(h >> 16 & 255) / 255, (h >> 8 & 255) / 255, (h & 255) / 255])


def tint(m, rgb):
    """プレビュー用: シェーダーと同じ着色"""
    t = m[..., 0:1]
    c = np.where(t < .5, rgb * t * 2, rgb + (1 - rgb) * (t * 2 - 1))
    return c, m[..., 3:4], m[..., 2:3]
