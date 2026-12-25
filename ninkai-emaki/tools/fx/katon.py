"""火遁の術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

shiranui_mon … 不知火の焼き印（宝珠を五つの火が巡る紋）
matsuba      … 線香花火の松葉（枝分かれする火花。12コマ）
insei_ware   … 隕星が地に開けた放射の割れ目（中が灼けている）
insei_kage   … 隕星の影（欠けた岩の輪郭。縁がほつれる）
隕星の岩そのもの（形 fx_mesh/katon/insei*.json と肌 textures/nk/jutsu/insei.png）もここで彫る
"""
import json
import os

import numpy as np
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, frames, cols, fps=20, loop=False, filt='nearest'):
    h, w = frames[0].shape[:2]
    rows = -(-len(frames) // cols)
    im = np.zeros((h * rows, w * cols, 4))
    for i, f in enumerate(frames):
        im[i // cols * h:(i // cols + 1) * h, i % cols * w:(i % cols + 1) * w] = f
    Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': len(frames), 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def mon():
    N, S = 128, 5
    y, x = (np.mgrid[0:N * S, 0:N * S] + .5) / (N * S) * 2 - 1
    r = np.hypot(x, y)
    rng = np.random.default_rng(8)
    # 焼き鏝の押しむら: 縁をわずかに揺らす
    a = np.arctan2(y, x)
    wob = sum(np.sin(a * k + rng.random() * 7) * .006 for k in (3, 5, 9, 14, 23))
    d = np.full_like(r, 9.0)
    for k in range(5):
        t0 = k * 2 * np.pi / 5 - np.pi / 2
        for s in np.linspace(0, 1, 70):  # 根元が太く、先が外へ巻く火
            an, q, w = t0 + .95 * s ** 1.5, .33 + .36 * s ** .85, .105 * (1 - s) ** .8 + .006
            d = np.minimum(d, np.hypot(x - q * np.cos(an), y - q * np.sin(an)) - w)
        for s in np.linspace(0, 1, 40):  # 脇の小さな舌
            an, q, w = t0 - .16 + .62 * s ** 1.4, .36 + .20 * s, .062 * (1 - s) + .004
            d = np.minimum(d, np.hypot(x - q * np.cos(an + .55), y - q * np.sin(an + .55)) - w)
    ring = np.minimum(np.abs(r - .84) - .042, np.abs(r - .955) - .014)
    gem = np.maximum(r - .185, -(np.abs(r - .125) - .018))
    shape = np.minimum(np.minimum(d, ring), gem) + wob < 0
    box = lambda v: v.reshape(N, S, N, S).mean((1, 3))
    m, rr = box(shape.astype(float)), box(r)
    g = rng.random((N // 4 + 1, N // 4 + 1))
    n = np.array(Image.fromarray((g * 255).astype(np.uint8)).resize((N, N), Image.BICUBIC)) / 255
    order = np.clip(.30 + .55 * n + .15 * (1 - rr), .03, 1)
    return np.stack([.55 + .45 * (1 - rr) * .8 + .12 * n, np.ones_like(m), order, np.where(m > .4, 1, 0)], -1)


def matsuba():
    """中心から伸びた線の先が割れ、さらに割れて、先から順に消える"""
    N, S, F = 96, 4, 12
    rng = np.random.default_rng(21)
    lines = []

    def grow(p, an, L, t, depth):
        q = p
        bend = rng.uniform(-.25, .25)
        for k in range(4):
            n = (q[0] + np.cos(an + bend * k) * L / 4, q[1] + np.sin(an + bend * k) * L / 4)
            lines.append((q, n, t + k * .035, depth))
            q = n
        if depth < 2:
            for s in (-1, 0, 1) if depth == 0 else (-1, 1):
                grow(q, an + s * rng.uniform(.45, .8) + rng.uniform(-.12, .12), L * rng.uniform(.42, .62), t + .16, depth + 1)

    for i in range(9):
        grow((0, 0), i * 2 * np.pi / 9 + rng.uniform(-.2, .2), rng.uniform(.34, .5), rng.uniform(0, .08), 0)
    out = []
    for f in range(F):
        T = .06 + f / (F - 1) * .95
        im = Image.new('L', (N * S, N * S))
        hot = Image.new('L', (N * S, N * S))
        d, e = ImageDraw.Draw(im), ImageDraw.Draw(hot)
        for (p, q, t, dep) in lines:
            age = T - t
            life = .34 + .12 * dep
            if 0 <= age < life:
                w = int(round((3.2 - dep * .7) * S * .5 * (1 - (age / life) ** 2 * .5)))
                c = [((v[0] * .92 + 1) * N * S / 2, (v[1] * .92 + 1) * N * S / 2) for v in (p, q)]
                d.line(c, fill=255, width=max(2, w))
                e.line(c, fill=int(255 * (1 - age / life * .75)), width=max(2, w))
        box = lambda v: (np.asarray(v, float) / 255).reshape(N, S, N, S).mean((1, 3))
        m, h = box(im), box(hot)
        a = np.where(m > .22, 1.0, 0)
        out.append(np.stack([np.where(a > 0, .3 + .7 * h / np.maximum(m, .05), 0), np.ones_like(m), np.full_like(m, .6), a], -1))
    return out


# ------------------------------------------------------------ 隕星: 山ひとつを逆さにもぎ取ったような岩。板状に割れ、継ぎ目が灼けている

FACES = [((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0)), ((0, 1, 0), (1, 0, 0), (0, 0, -1)), ((0, -1, 0), (1, 0, 0), (0, 0, 1)), ((0, 0, 1), (1, 0, 0), (0, 1, 0)), ((0, 0, -1), (-1, 0, 0), (0, 1, 0))]


def grid3(seed, n=32):
    return np.random.default_rng(seed).random((n, n, n))


def noise3(p, seed, scale, octaves=4, gain=.5):
    from scipy.ndimage import map_coordinates
    g, out, amp, tot = grid3(seed), 0, 1, 0
    for o in range(octaves):
        q = (p * scale * 2 ** o + 7.3 * o + 40) % 32
        out, tot = out + amp * map_coordinates(g, [q[..., 0].ravel(), q[..., 1].ravel(), q[..., 2].ravel()], order=1, mode='grid-wrap').reshape(q.shape[:-1]), tot + amp
        amp *= gain
    return out / tot


def sites(n, seed, loose=.55):
    """球の上へほぼ均等に、少しずらして置いた点"""
    i, r = np.arange(n) + .5, np.random.default_rng(seed)
    y, a = 1 - 2 * i / n, i * 2.399963
    p = np.stack([np.cos(a) * np.sqrt(1 - y * y), y, np.sin(a) * np.sqrt(1 - y * y)], -1) + r.normal(0, loose / n ** .5, (n, 3))
    return p / np.linalg.norm(p, axis=-1, keepdims=True)


def cells(d, s):
    """いちばん近い板の番号と、継ぎ目までの近さ"""
    q = d.reshape(-1, 3) @ s.T
    k = np.argpartition(-q, 2, axis=1)[:, :3]
    v = np.sort(np.arccos(np.clip(np.take_along_axis(q, k, 1), -1, 1)), 1)
    a = q.argmax(1)
    q[np.arange(len(a)), a] = -9
    b = q.argmax(1)
    return a.reshape(d.shape[:-1]), (v[:, 1] - v[:, 0]).reshape(d.shape[:-1]), (np.minimum(a, b) * 131 + np.maximum(a, b)).reshape(d.shape[:-1])


smooth = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))
BIG, SMALL = sites(38, 5, 1.15), sites(260, 6, .9)


def warp(d, k=.20):
    w = np.stack([noise3(d, 50 + i, 3.2, 4, .6) - .5 for i in range(3)], -1)
    q = d + w * k * 2
    return q / np.linalg.norm(q, axis=-1, keepdims=True)


def rock(d):
    """向き d での半径"""
    r = np.random.default_rng(12)
    # 平らに欠けた面: 24枚の平面で切り出す
    n = sites(24, 31)
    off = r.uniform(.74, 1.0, 24)
    off = np.where(n[:, 1] < -.6, off * 1.12, off)  # 下はすぼまって尖る
    q = np.maximum(d @ n.T, 1e-3)
    R = -np.log(np.sum(np.exp(-22 * np.minimum(off / q, 3)), -1)) / 22
    # 上は根こそぎもげた尾根。鋭い峰が並ぶ
    for i in range(9):
        a, y = i * 2.4 + r.uniform(-.3, .3), r.uniform(.30, .92)
        p = np.array([np.cos(a) * np.sqrt(1 - y * y), y, np.sin(a) * np.sqrt(1 - y * y)])
        R = R + r.uniform(.20, .46) * np.exp(-np.arccos(np.clip(d @ p, -1, 1)) / r.uniform(.13, .22))
    # 古い窪み
    for y, a, w, k in ((-.25, .7, .34, .16), (.15, 3.1, .28, .13), (-.5, 4.6, .24, .11), (.1, 5.6, .20, .10)):
        p = np.array([np.cos(a) * np.sqrt(1 - y * y), y, np.sin(a) * np.sqrt(1 - y * y)])
        t = np.arccos(np.clip(d @ p, -1, 1)) / w
        R = R - k * (1 - smooth(.55, 1.0, t)) + k * .45 * np.exp(-((t - 1.08) / .16) ** 2)
    w = warp(d)
    i, e, _ = cells(w, BIG)
    R = R + np.random.default_rng(3).uniform(-.10, .10, len(BIG))[i] * smooth(0, .09, e) - .075 * (1 - smooth(.02, .10, e))
    return R + .09 * (noise3(d, 60, 5, 3) - .5)


def dirs(face, u, v):
    f, a, b = (np.array(x, float) for x in FACES[face])
    # 面の端へ寄るほど詰まるのを均す
    u, v = np.tan(u * np.pi / 4), np.tan(v * np.pi / 4)
    d = f + a * u[..., None] + b * v[..., None]
    return d / np.linalg.norm(d, axis=-1, keepdims=True)


def insei_skin(N=256, S=2):
    W = np.zeros((N * 2, N * 3))
    for f in range(6):
        g = (np.arange(N * S) + .5) / (N * S) * 2 - 1
        u, v = np.meshgrid(g, g)
        d = dirs(f, u, -v)
        w = warp(d)
        i, e, pair = cells(w, BIG)
        _, e2, _ = cells(warp(d, .10), SMALL)
        # 冷えて黒いままの継ぎ目と、特に灼けた継ぎ目。亀甲に見えないように
        life = np.random.default_rng(17).random(6000)[pair % 6000]
        low = smooth(.15, -.75, d[..., 1])
        grain, big = noise3(d, 70, 14, 4, .6), noise3(d, 71, 3, 3)
        strata = .5 + .5 * np.sin((d[..., 1] * 9 + noise3(d, 72, 2.4, 3) * 7 + i * 1.7) * 3.1)
        tone = np.random.default_rng(9).uniform(-.05, .06, len(BIG))[i]
        # 斜め上からの光で彫りを出す
        h = 1.0 / N
        du, dv = [(lambda a, b: a * rock(a)[..., None] - b * rock(b)[..., None])(*x) for x in ((dirs(f, u + h, -v), dirs(f, u - h, -v)), (dirs(f, u, -v - h), dirs(f, u, -v + h)))]
        nn = np.cross(dv, du)
        nn /= np.linalg.norm(nn, axis=-1, keepdims=True) + 1e-9
        nn *= np.sign((nn * d).sum(-1, keepdims=True))
        sun = np.clip(nn @ np.array([-.45, .62, .64]), -.3, 1)
        m = .16 + tone + .22 * (grain - .5) + .13 * (big - .5) + .05 * strata + .24 * sun
        # 欠けた角の明線と、継ぎ目へ落ちる影
        m += .13 * np.exp(-((e - .085) / .016) ** 2) * (1 - .5 * low)
        m *= .30 + .70 * smooth(.02, .075, e)
        m -= .10 * np.exp(-(e2 / .012) ** 2) * (1 - low)
        # 下の面は空気に焼かれて赤黒く照る
        m += low * (.16 + .20 * (big - .3))
        wide = (.006 + .030 * noise3(d, 73, 5, 2) + .026 * low) * (.45 + 1.1 * life)
        seam = 1 - smooth(wide * .45, wide, e)
        fine = (1 - smooth(.006, .016, e2)) * smooth(.42, .62, noise3(d, 74, 4, 2) * .7 + low * .55)
        alive = smooth(.30, .52, life + .45 * low + .5 * (big - .5))
        glowing = np.maximum(seam * (.80 + .25 * noise3(d, 75, 7, 2)) * alive, fine * .74)
        halo = alive * np.exp(-(np.maximum(e - wide, 0) / .035) ** 1.0) * .30 * (.35 + .65 * low + .3 * big)
        m = np.maximum(np.clip(m, .03, .54) + halo, glowing)
        t = m.reshape(N, S, N, S).mean((1, 3))
        W[f // 3 * N:f // 3 * N + N, f % 3 * N:f % 3 * N + N] = t
    # 画素の絵として段をつける
    return np.round(np.clip(W, 0, 1) * 42) / 42


def insei_mesh(n):
    out, k = [], n + 1
    for f in range(6):
        g = np.linspace(-1, 1, k)
        u, v = np.meshgrid(g, g)
        d = dirs(f, u, v)
        p = d * rock(d)[..., None]
        # くぼみほど暗い
        ao = np.clip(.62 + 1.5 * (rock(d) - np.mean([rock(warp2(d, i)) for i in range(5)], 0)) + .30, .42, 1)
        x, y = (f % 3 + (u + 1) / 2 * (1 - 1 / 256) + .5 / 256) / 3, (f // 3 + (1 - v) / 2 * (1 - 1 / 256) + .5 / 256) / 2
        for j in range(n):
            for i in range(n):
                for b, a in ((j, i), (j, i + 1), (j + 1, i + 1), (j + 1, i)):
                    out += [round(c * 1000) for c in p[b, a]] + [round(x[b, a] * 10000), round(y[b, a] * 10000), round(float(ao[b, a]) * 255)]
    return out


def warp2(d, i):
    o = np.random.default_rng(100 + i).normal(0, .13, 3)
    q = d + o
    return q / np.linalg.norm(q, axis=-1, keepdims=True)


def insei():
    base = os.path.join(OUT, '..', '..')
    os.makedirs(os.path.join(base, 'fx_mesh/katon'), exist_ok=True)
    m = np.round(insei_skin() * 255).astype(np.uint8)
    Image.fromarray(np.dstack([m, m, m, np.full_like(m, 255)]), 'RGBA').save(os.path.join(base, 'textures/nk/jutsu/insei.png'))
    for name, n in (('insei', 22), ('insei_ko', 7)):
        json.dump(insei_mesh(n), open(os.path.join(base, 'fx_mesh/katon', name + '.json'), 'w'), separators=(',', ':'))


def insei_ware(N=256, S=3):
    """放射の割れ目。根元が太く灼け、枝分かれしながら先で細る"""
    im, hot = Image.new('L', (N * S, N * S), 0), Image.new('L', (N * S, N * S), 0)
    a, b, r = ImageDraw.Draw(im), ImageDraw.Draw(hot), np.random.default_rng(21)
    c = N * S / 2

    def run(p, an, L, w, depth):
        an0 = an
        k = max(3, int(L / (.075 * c)))
        for i in range(k):
            t = i / k
            q = p + np.array([np.cos(an), np.sin(an)]) * L / k
            x = w * (1 - t) ** .8 + 1.2
            a.line([*p, *q], fill=255, width=max(2, round(x * 1.9 + 4)))
            a.ellipse([p[0] - x, p[1] - x, p[0] + x, p[1] + x], fill=255)
            b.line([*p, *q], fill=round(255 * (1 - .55 * t) * (.62 if depth else 1)), width=max(1, round(x * .9)))
            if depth < 2 and r.random() < .38:
                run(q, an + r.choice([-1, 1]) * r.uniform(.5, 1.0), L * (1 - t) * r.uniform(.28, .5), x * .55, depth + 1)
            p, an = q, an0 + r.normal(0, .55)

    for i in range(11):
        an = (i + r.uniform(-.3, .3)) * 2 * np.pi / 11
        run(np.array([c + np.cos(an) * c * .10, c + np.sin(an) * c * .10]), an, c * r.uniform(.60, .92), S * r.uniform(2.6, 4.6), 0)
    box = lambda v: (np.asarray(v, float) / 255).reshape(N, S, N, S).mean((1, 3))
    m, h = box(im), box(hot)
    al = np.where(m > .30, 1.0, 0)
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    return np.stack([np.where(al > 0, np.clip(.10 + .95 * h, 0, 1), 0), np.clip(h * 1.6, 0, 1), 1 - .85 * np.hypot(x, y), al], -1)


def insei_kage(N=128):
    """岩の影。真下から見た輪郭"""
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    a, r = np.arctan2(y, x), np.hypot(x, y)
    d = np.stack([np.cos(a), np.zeros_like(a), np.sin(a)], -1)
    R = rock(d)
    q = r / (R / R.max() * .80)
    k = 1 - smooth(.80, 1.16, q + .10 * (noise3(np.dstack([x, y, x * 0]), 81, 6, 3) - .5))
    return np.stack([np.full_like(r, .1), np.zeros_like(r), np.clip(1.05 - q * .8, 0, 1), k], -1)


if __name__ == '__main__':
    insei()
    save('insei_ware', [insei_ware()], 1, 1)
    save('insei_kage', [insei_kage()], 1, 1, filt='linear')
    save('shiranui_mon', [mon()], 1, 1)
    save('matsuba', matsuba(), 6, 24)
