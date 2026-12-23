"""爆発: 房の多い爆炎が、芯から冷えて煙になり、三日月に欠けて散る"""
import numpy as np

from nkfx import noise, puff, stroke
from nkfx.core import compose, grid, in_pow, out_pow, over, pixelate, sat, sprite

TAU = 2 * np.pi
LV = (0.03, 0.12, 0.22, 0.32, 0.45, 0.62, 0.82, 1.0)     # 下4段=煙, 上4段=火
AD = (0, 0, 0, 0, .25, .5, .7, .8)


def paint(o, ss, gain=1.1, seed=1, z=0.0, min_px=10, extra=None):
    """熱い房は火、冷えた房は煙として塗る。谷ほど火が残る"""
    H = o["heat"]
    hot = H * gain + o["cav"] * 0.45 * (H > 0.03) - 0.30 * (o["lam"] - 0.5)
    b = puff.tone(o)
    for lv, e in zip((4, 5, 6, 7), (0.33, 0.46, 0.68, 0.92)):
        b[(hot > e) & o["mask"]] = lv
    if extra is not None:
        b[extra] = 7
    p = pixelate(b, 8, ss, min_px=min_px)
    return compose(p, LV, AD, seed=seed, z=z, scale=7)


def star(X, Y, r, n=9, seed=0, deep=0.45, turn=0.0):
    """最初の閃光の尖った形"""
    th = np.arctan2(Y, X) + turn
    rg = np.random.default_rng(seed)
    f = np.full(X.shape, deep * 0.9)
    for k in range(n):
        a = k / n * TAU + rg.uniform(-.2, .2)
        d = np.abs(np.angle(np.exp(1j * (th - a))))
        f = np.maximum(f, deep + (rg.uniform(.7, 1.25) - deep) * np.clip(1 - d / rg.uniform(.16, .28), 0, 1) ** 1.6)
    return np.hypot(X, Y) < r * f


def build(size, frames, ss, seed, C, kids=4, cy=0.0, rise=0.12, cool=3.0, hold=0.40, grow=1.3, squash=1.0, move=None, flash=0.55):
    X, Y = grid(size, ss)
    fr = []
    for i in range(frames):
        t = i / (frames - 1)
        if i == 0:
            g = 0.18
        else:
            g = out_pow(t * grow + 0.06, 4)
        r2, B = np.random.default_rng(seed + 5), []
        for a, q, z, r, ph in C:
            e = sat((t + ph * 0.13 - hold) / (0.97 - hold))
            H = sat(1.25 - (t + ph * .08) * cool + 0.25 * (1 - q / 0.6))
            x, y = np.cos(a) * q * g, np.sin(a) * q * g * squash
            if move:
                x, y = move(x, y, t, a, q)
            rr = r * (0.40 + 0.60 * g) * (1 - 0.14 * t) * (1 - 0.35 * e)
            sub = puff.cauliflower(r2, x, y + cy - rise * t ** 1.3, z * g, rr, H, e, kids=kids, kr=(.4, .62), spread=.72)
            # 小さい房から先に欠ける
            B += [sub[0]] + [(b[0], b[1], b[2], b[3] * (1 - 0.6 * e), b[4], min(1, b[5] * 1.35)) for b in sub[1:] if b[5] < 0.72]
        o = puff.render(B, size, ss, seed=seed, radius=0.85, center=(0, cy - 0.05))
        ex = star(X, Y - cy, flash * (0.75 if i == 0 else 1.0), seed=seed, turn=i * 0.5) if i < 2 else None
        if ex is not None:
            o["mask"] = o["mask"] | ex
        fr.append(paint(o, ss, seed=seed, z=t, extra=ex, min_px=5 if size < 100 else 10))
    return fr


@sprite("blast_round", "爆発", 128, 32, 30, ramp="blast", use="空中の爆発。白い芯→橙→谷に火の残る煙→三日月に散る")
def blast_round():
    return np.array(build(128, 32, 3, 2, puff.cluster(np.random.default_rng(4), 17, 0.56, 0.33)))


@sprite("blast_round_b", "爆発", 128, 32, 30, ramp="blast", use="空中の爆発の変化形")
def blast_round_b():
    return np.array(build(128, 32, 3, 9, puff.cluster(np.random.default_rng(21), 13, 0.52, 0.38), kids=5, cool=2.6))


@sprite("blast_ground", "爆発", 128, 32, 30, ramp="blast", use="地面の爆発。半球に膨らみ、裾が横へ走る。接地線は下から1/8")
def blast_ground():
    rng = np.random.default_rng(12)
    C = []
    for k in range(17):
        a = -np.pi * (k + 0.5) / 17 + rng.uniform(-.08, .08)
        q = rng.uniform(.25, .60)
        C.append((a, q, rng.uniform(0, .5), 0.33 * rng.uniform(.8, 1.2), rng.uniform(-1, 1)))
    C += [(-np.pi / 2, .05, .45, .34, 0), (0.0, .12, .5, .28, .4), (np.pi, .14, .5, .28, -.4)]
    C += [(s, q, rng.uniform(.2, .5), rng.uniform(.13, .20), rng.uniform(-.5, 1)) for s in (-0.03, np.pi + 0.03) for q in (.35, .52, .68)]

    def mv(x, y, t, a, q):
        return x * (1.0 if y < -0.05 else 1.0 + 0.10 * t), y

    X, Y = grid(128, 3)
    fr = build(128, 32, 3, 5, C, cy=0.52, rise=0.10, squash=1.45, move=mv, flash=0.5)
    out = []
    y = (np.arange(128) + 0.5) / 64 - 1
    for f in fr:
        # 地面より下を、波打つ線で切る
        x = (np.arange(128) + 0.5) / 64 - 1
        cut = 0.76 + 0.03 * np.sin(x * 9) + 0.02 * np.sin(x * 23 + 1)
        f[y[:, None] > cut[None, :]] = 0
        out.append(f)
    return np.array(out)


@sprite("blast_spike", "爆発", 128, 28, 30, ramp="blast", use="勢い重視の爆発。閃光の棘→煙の尾を引く塊が四方へ飛ぶ")
def blast_spike():
    rng = np.random.default_rng(31)
    arms = [(k * 2.39996 + rng.uniform(-.25, .25), (1.0, .55, .80, .66, .92)[k % 5] * rng.uniform(.9, 1.05), rng.uniform(.6, 1.15), rng.uniform(-1, 1)) for k in range(14)]
    core = puff.cluster(rng, 9, 0.32, 0.25)
    X, Y = grid(128, 3)
    fr = []
    for i in range(28):
        t = i / 27
        g = out_pow(t * 1.1 + 0.05, 4.2)
        r2, B = np.random.default_rng(6), []
        for a, q, z, r, ph in core:
            e = sat((t + ph * .1 - .30) / .55)
            B += puff.cauliflower(r2, np.cos(a) * q * g, np.sin(a) * q * g - .06 * t, z * g - .2, r * (.4 + .6 * g) * (1 - .3 * t), sat(1.3 - t * 3.0), e, kids=3, kr=(.4, .6), spread=.7)
        for a, sp, rs, ph in arms:
            for k in range(8):                     # 尾: 後ろほど小さく、早く冷える
                u = k / 7
                q = g * (0.80 * sp) * (0.22 + 0.78 * u ** 0.8)
                e = sat((t + ph * .06 - .28 - .16 * u) / .56)
                rr = (0.018 + 0.080 * u ** 1.6) * rs * (0.5 + 0.5 * g) * (1 - .25 * t)
                H = sat(1.05 + 0.25 * u - (t + ph * .03) * 3.3)
                B += puff.cauliflower(r2, np.cos(a) * q, np.sin(a) * q + 0.34 * t * t * abs(q) - 0.02, .3 * u + rs * .1, rr, H, e, kids=2, kr=(.45, .65), spread=.7)
        o = puff.render(B, 128, 3, seed=3, radius=0.85, center=(0, 0), body=0.25)
        ex = None
        if i < 3:
            ex = star(X, Y, (0.62, 0.78, 0.66)[i], n=13, seed=4 + i // 2, deep=(.5, .38, .30)[i])
            o["mask"] = o["mask"] | ex
        fr.append(paint(o, 3, seed=2, z=t, extra=ex, min_px=8))
    return np.array(fr)


@sprite("blast_small", "爆発", 64, 20, 30, ramp="blast", use="小さな爆ぜ。札・忍具・連弾の着弾")
def blast_small():
    return np.array(build(64, 20, 5, 7, puff.cluster(np.random.default_rng(8), 7, 0.44, 0.40), kids=3, cool=2.7, hold=.36, flash=.62))


@sprite("blast_flash", "爆発", 128, 8, 30, ramp="light", use="爆発の1発目に重ねる白い閃光（棘のある星）")
def blast_flash():
    X, Y = grid(128, 4)
    fr = []
    for i in range(8):
        t = i / 7
        r = (0.50, 0.70, 0.69, 0.66, 0.60, 0.53, 0.45, 0.34)[i]
        d = (0.50, 0.42, 0.32, 0.24, 0.17, 0.11, 0.06, 0.02)[i]
        a = star(X, Y, r, 15, 3 + i // 3, d)
        b = star(X, Y, r * .74, 15, 3 + i // 3, d * .95)
        q = np.where(b, 2, np.where(a, 1, -1)).astype(np.int16)
        q[star(X, Y, r * 1.12, 15, 3 + i // 3, d * 1.05) & (q < 0)] = 0
        p = pixelate(q, 3, 4, .4, min_px=5)
        fr.append(compose(p, (0.5 - .2 * t, 0.8 - .2 * t, 1.0), (.8, .9, 1), seed=1, scale=9))
    return np.array(fr)
