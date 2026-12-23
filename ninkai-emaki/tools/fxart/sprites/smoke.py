"""煙・湯気・土煙・霧"""
import numpy as np
from scipy import ndimage as ndi

from nkfx import noise, puff
from nkfx.core import bands, compose, grid, lerp, out_pow, pixelate, sat, smooth, soft, sprite

TAU = 2 * np.pi
LV = puff.SMOKE_LV


def cloud(size, frames, ss, seed, C, kids=4, cy=0.0, rise=0.2, hold=0.30, grow=1.6, start=0.35, swell=0.12, min_px=8, edges=(0.42, 0.62, 0.80),
          lv=LV, move=None, squash=1.0, alpha=1.0, cut=None, end=0.98, veil=0.0):
    """煙のかたまり。勢いよく膨らみ→止まり→三日月に欠けて消える"""
    fr = []
    for i in range(frames):
        t = i / (frames - 1)
        g = out_pow(t * grow + 0.04, 3.4)
        r2, B = np.random.default_rng(seed + 5), []
        for a, q, z, r, ph in C:
            e = sat((t + ph * 0.14 - hold) / (end - hold))
            x, y = np.cos(a) * q * (start * .5 + (1 - start * .5) * g), np.sin(a) * q * g * squash
            if move:
                x, y = move(x, y, t, a, q, ph)
            rr = r * (start + (1 - start) * g + swell * t) * (1 - 0.40 * e)
            sub = puff.cauliflower(r2, x, y + cy - rise * t ** 1.2, z * g, rr, 0, e, kids=kids, kr=(.4, .62), spread=.72)
            B += [sub[0]] + [(b[0], b[1], b[2], b[3] * (1 - 0.6 * e), 0, min(1, b[5] * 1.35)) for b in sub[1:] if b[5] < 0.72]
        o = puff.render(B, size, ss, seed=seed, radius=0.8, center=(0, cy - rise * t * .5))
        b = puff.tone(o, edges)
        p = pixelate(b, 4, ss, min_px=min_px)
        if cut is not None:
            yy = (np.arange(size) + .5) / size * 2 - 1
            p[yy > cut] = -1
        f = compose(p, lv, 0, alpha, seed=seed, z=t, scale=6)
        if veil:
            rim = (p >= 0) & ~ndi.binary_erosion(p >= 0, np.ones((3, 3)))
            f[..., 3][rim] *= veil
        fr.append(f)
    return np.array(fr)


R = np.random.default_rng
DUST = dict(lv=(0.26, 0.46, 0.70, 0.92), alpha=(.92, .90, .86, .84), veil=.55, edges=(.36, .55, .78))      # 土煙は明暗を詰め、縁を透かす（岩に見せない）


@sprite("smoke_poof", "煙", 96, 24, 28, ramp="smoke", use="ぼふん。変わり身・分身・口寄せの白煙")
def smoke_poof():
    C = puff.cluster(R(5), 14, 0.50, 0.30)
    return cloud(96, 24, 4, 3, C, rise=0.10, hold=0.22, grow=2.0)


@sprite("smoke_poof_b", "煙", 96, 24, 28, ramp="smoke", use="白煙の変化形")
def smoke_poof_b():
    C = puff.cluster(R(17), 10, 0.46, 0.34)
    return cloud(96, 24, 4, 14, C, kids=5, rise=0.14, hold=0.25, grow=1.9)


@sprite("smoke_poof_small", "煙", 48, 16, 28, ramp="smoke", use="小さな白煙。足元・忍具の出し入れ")
def smoke_poof_small():
    return cloud(48, 16, 6, 8, puff.cluster(R(3), 6, 0.36, 0.36), kids=3, rise=0.12, hold=0.22, grow=1.9, min_px=5)


@sprite("smoke_billow", "煙", 128, 32, 20, ramp="dark_smoke", use="重い黒煙。火災・爆発の後に昇る")
def smoke_billow():
    rng = R(8)
    C = [(a, q, z, r, ph) for a, q, z, r, ph in puff.cluster(rng, 16, 0.40, 0.29)]

    def mv(x, y, t, a, q, ph):
        # 上ほど大きく巻き、横へ流れる
        return x * (0.85 + 0.35 * t) + 0.10 * np.sin(t * 3 + a), y - 0.05
    return cloud(128, 32, 3, 6, C, kids=5, cy=0.24, rise=0.46, hold=0.42, grow=1.1, swell=0.16, move=mv, squash=0.8, min_px=10)


@sprite("smoke_loop", "煙", 128, 32, 16, True, ramp="smoke", use="湧き続ける雲。雲・噴煙・砂塵の面を作る下地")
def smoke_loop():
    fr = []
    rng = R(4)
    ph = rng.permutation(36)
    K = puff.cluster(rng, 9, .46, .27, zr=.1)
    J = [(k * 2.39996, .60 * ((k + .5) / 36) ** .5, rng.uniform(.75, 1.25), ph[k] / 36, rng.integers(1, 1 << 30)) for k in range(36)]
    for i in range(32):
        t = i / 32
        B = []
        for j, (a, q, z, r, p) in enumerate(K):         # 消えない下地。輪郭が痩せないようにする
            B += puff.cauliflower(R(70 + j), np.cos(a) * q, np.sin(a) * q * .9 + .02 * np.sin(TAU * t + p * 3), z - .5, r * (1 + .06 * np.sin(TAU * t + p * 5)), 0, 0, kids=4, kr=(.4, .62), spread=.7)
        for a, q, rs, ph, sd in J:
            u = (t + ph) % 1
            s = np.sin(np.pi * min(1, u * 1.15)) ** 0.7
            r2 = R(sd)
            B += puff.cauliflower(r2, np.cos(a) * q, np.sin(a) * q * .85 + 0.10 - 0.20 * u, 0.45 * (1 - q) + 0.5 * u - .3, 0.27 * rs * s + 1e-3, 0, 0, kids=4, kr=(.4, .62), spread=.7)
        o = puff.render(B, 128, 3, seed=2, radius=.85, center=(0, 0))
        fr.append(compose(pixelate(puff.tone(o), 4, 3, min_px=12), LV, 0, seed=4, z=t * 4, pz=4, scale=7))
    return np.array(fr)


@sprite("smoke_trail", "煙", 64, 20, 24, ramp="smoke", use="飛ぶ物・走る物の後ろに残す一塊")
def smoke_trail():
    return cloud(64, 20, 5, 21, puff.cluster(R(2), 5, 0.26, 0.34), kids=4, rise=0.16, hold=0.18, grow=2.2, start=.6, min_px=6)


@sprite("smoke_ash", "煙", 96, 28, 20, ramp="ash", use="灰の雲。細かくちぎれ、粒になって落ちる")
def smoke_ash():
    C = puff.cluster(R(26), 12, 0.44, 0.28)
    a = cloud(96, 28, 4, 12, C, kids=6, rise=0.04, hold=0.12, grow=1.7, min_px=4, edges=(.46, .64, .84))
    # 欠けた所から落ちる灰の粒
    rng = R(9)
    P = [(rng.uniform(-.6, .6), rng.uniform(-.4, .4), rng.uniform(.18, .55), rng.uniform(.25, .7), rng.uniform(0, TAU), rng.integers(1, 3)) for _ in range(46)]
    for i in range(28):
        t = i / 27
        for x, y, t0, v, ph, s in P:
            u = t - t0
            if u < 0 or u > .5:
                continue
            px = int((x + .09 * np.sin(u * 9 + ph) + 1) * 48)
            py = int((y + v * u + 1) * 48)
            if 2 < px < 92 and 2 < py < 92 and a[i, py, px, 3] == 0:
                a[i, py:py + s, px:px + 2] = (0.36 if s == 1 else .62, 0, 1 - u * 1.6, 1)
    return a


@sprite("smoke_steam", "煙", 96, 32, 20, ramp="smoke", filter="linear", use="湯気・熱気。薄くほどけながら昇る")
def smoke_steam():
    X, Y = grid(96, 2)
    fr = []
    for i in range(32):
        t = i / 31
        yy = Y + 0.55 * t - 0.25
        wx = X + 0.22 * noise.fbm(X * 1.4, yy * 1.8 + 3, t * 1.5, octaves=2, seed=3) * (0.4 + t)
        r = 0.20 + 0.36 * out_pow(t, 1.6)
        d = 1 - np.hypot(wx / r, yy / (r * 1.25))
        n = noise.ridged(wx * 2.2, yy * 2.0 + t, t * 1.6, octaves=3, seed=6)
        a = smooth(0, .75, d + (n - .55) * 0.9 * (0.4 + t)) * np.sin(np.pi * min(1, t * 1.0 + .12)) ** .8
        a = a * smooth(1.0, .82, np.maximum(np.abs(X), np.abs(Y)))
        a = np.round(a * 5) / 5 * .5 + a * .5                      # うっすら段を残して絵の質感に寄せる
        a = a.reshape(96, 2, 96, 2).mean((1, 3))
        k = ndi.zoom(sat(.55 + .45 * n), .5, order=1)
        fr.append(soft(k, .12, sat(a * 1.2), a * .62))
    return np.array(fr)


@sprite("dust_kick", "煙", 64, 20, 28, ramp="dust", use="踏み込み・着地・急停止の土煙（横から。右へ抜ける）")
def dust_kick():
    rng = R(12)
    C = [(0, rng.uniform(-.55, .45), rng.uniform(0, .4), rng.uniform(.15, .28), rng.uniform(-1, 1)) for _ in range(10)]

    def mv(x, y, t, a, q, ph):
        g = out_pow(t * 1.8, 3)
        return -.42 + (q + .55) * .92 * g, -abs(q * 7 % .22) * g
    return cloud(64, 20, 5, 9, C, kids=4, cy=0.56, rise=0.16, hold=0.18, grow=2.4, move=mv, min_px=5, cut=.80, **DUST)


@sprite("dust_ring", "煙", 128, 24, 28, ramp="dust", use="着地・衝撃で地を這って広がる土煙の輪（真上から）")
def dust_ring():
    rng = R(6)
    C = [(k / 26 * TAU + rng.uniform(-.08, .08), rng.uniform(.52, .66), rng.uniform(0, .3), rng.uniform(.15, .25), rng.uniform(-1, 1)) for k in range(26)]
    return cloud(128, 24, 3, 16, C, kids=3, rise=0.0, hold=0.20, grow=1.5, start=.30, swell=.10, min_px=7, **DUST)


@sprite("dust_ring_side", "煙", 128, 24, 28, ramp="dust", use="地面の衝撃を横から見た土煙。左右へ低く走る")
def dust_ring_side():
    rng = R(19)
    C = [(s, rng.uniform(.10, .70), rng.uniform(0, .5), 0, rng.uniform(-1, 1)) for k in range(13) for s in (0, np.pi)]
    C = [(a, q, z, .11 + .15 * (q / .7) ** 1.5 * rng.uniform(.7, 1.2), ph) for a, q, z, _, ph in C]
    return cloud(128, 24, 3, 22, C, kids=4, cy=.52, rise=0.07, hold=0.20, grow=1.7, start=.3, swell=.12, min_px=7, cut=.76, **DUST)


@sprite("smoke_sand", "煙", 128, 32, 20, ramp="sand", use="砂の大きなうねり。砂津波・砂塵の前面")
def smoke_sand():
    C = puff.cluster(R(33), 18, 0.52, 0.30)

    def mv(x, y, t, a, q, ph):
        s = 0.9 * t
        return x * np.cos(s) - y * np.sin(s) * .8, x * np.sin(s) * .8 + y * np.cos(s)
    f = cloud(128, 32, 3, 30, C, kids=6, rise=0.05, hold=0.42, grow=1.1, move=mv, min_px=6, edges=(.44, .60, .78))
    # 砂の粒立ち: 明暗の境だけを砂目で崩す
    y, x = np.mgrid[0:128, 0:128]
    g = noise.fbm(x / 2.2, y / 2.2, 0, octaves=1, seed=5)
    for k in range(32):
        r = f[k, ..., 0]
        m = (g > .38) & (f[k, ..., 3] > 0)
        r[m] = np.clip(r[m] - .26, LV[0], 1)
    return f


@sprite("mist_loop", "煙", 128, 32, 12, True, ramp="smoke", filter="linear", use="漂う霧。重ねて霧隠れ・冷気・妖気に")
def mist_loop():
    X, Y = grid(128, 1)
    fr = []
    for i in range(32):
        t = i / 32
        a = TAU * t
        wx = X * 1.5 + .35 * noise.fbm(X * 1.2, Y * 1.2, t * 2, (0, 0, 2), 2, seed=4)
        n = noise.fbm(wx + .25 * np.cos(a), Y * 2.4 + .15 * np.sin(a), t * 2, (0, 0, 2), 4, seed=9)
        m = noise.fbm(wx * 1.8 + 5, Y * 3.4, t * 3, (0, 0, 3), 3, seed=19)
        e = sat(1.05 - np.hypot(X * 1.02, Y * 1.25)) ** .8
        d = sat((n * .75 + .52) * e * 1.35 - .12)
        q = np.round(d * 6) / 6
        d = d * .55 + q * .45
        fr.append(soft(sat(.45 + .5 * d + .22 * m), 0.05, sat(d), d * .7))
    return np.array(fr)
