"""色。階調は必ず色相をずらして作る（単に暗くしない）。"""
import colorsys
import numpy as np


def rgb(h):
    """'#RRGGBB' → 0..1 の配列"""
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float) / 255


def hexs(c):
    c = np.clip(np.round(np.asarray(c) * 255), 0, 255).astype(int)
    return '#%02X%02X%02X' % tuple(c[:3])


def gradient(stops, n=256, ease=True):
    """[(位置, '#hex'), ...] → (n,3)。線形光で混ぜて濁りを避ける。"""
    pos = np.array([s[0] for s in stops], float)
    col = np.array([rgb(s[1]) for s in stops]) ** 2.2
    x = np.linspace(0, 1, n)
    out = np.empty((n, 3))
    for i, t in enumerate(x):
        k = np.clip(np.searchsorted(pos, t) - 1, 0, len(pos) - 2)
        f = np.clip((t - pos[k]) / max(1e-9, pos[k + 1] - pos[k]), 0, 1)
        if ease:
            f = f * f * (3 - 2 * f)
        out[i] = col[k] * (1 - f) + col[k + 1] * f
    return np.clip(out, 0, 1) ** (1 / 2.2)


def toon(stops, n=256, soft=0.012):
    """段で区切った階調（アニメ塗り）。[(境目の位置, 色)]。境目だけ僅かに溶かす。"""
    x = np.linspace(0, 1, n)
    out = np.tile(rgb(stops[0][1]), (n, 1))
    for p, c in stops[1:]:
        f = np.clip((x - (p - soft)) / (2 * soft), 0, 1)[:, None]
        out = out * (1 - f) + rgb(c) * f
    return out


def ramp(base, n=7, hue_shift=0.06, warm_light=True, lo=0.22, hi=1.25):
    """一色から n 段のランプを作る。影は冷たく（青紫へ）、光は暖かく（黄へ）寄せる。"""
    h, s, v = colorsys.rgb_to_hsv(*rgb(base))
    out = []
    for i in range(n):
        t = i / (n - 1)
        k = lo + (hi - lo) * t ** 0.92
        target = 0.13 if (warm_light and t > 0.5) else 0.70
        d = ((target - h + 0.5) % 1.0) - 0.5
        hh = (h + np.sign(d) * min(abs(d), hue_shift) * abs(t - 0.5) * 2) % 1
        ss = np.clip(s * (1.18 - 0.42 * t), 0, 1)
        vv = np.clip(v * k, 0, 1)
        out.append(colorsys.hsv_to_rgb(hh, ss, vv))
    return np.array(out)


def quantize(img, pal):
    """RGB画像を色数の限られた palette に吸着させる。"""
    img = np.asarray(img, float)
    d = ((img[..., None, :] - pal[None, None]) ** 2 * np.array([0.6, 1.0, 0.5])).sum(-1)
    return pal[d.argmin(-1)]
