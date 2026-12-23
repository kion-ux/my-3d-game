"""炎の形。作画の炎のように「根元で生まれた火先が、縁をなぞって昇り、先がちぎれて消える」舌を重ねて作る。

どの舌も周期がループ長の整数分の1なので、継ぎ目なく繰り返せる。
"""
import numpy as np

from . import noise
from .core import sat, smax


def tongue(X, Y, cx, cy, r, L, bend=0.0, fat=0.75, curl=0.0):
    """先のとがった火先1つ。値は「縁からの深さ」（-1..1 単位、内側が正）"""
    h = (cy - Y) / L
    hh = np.clip(h, 0, 1)
    x = X - cx - bend * hh ** 1.6 - curl * np.sin(hh * 5.0) * hh
    w = r * np.sqrt(np.clip(hh * 5, 0, 1)) * (1 - hh) ** fat
    f = w - np.abs(x)
    base = np.where(h < 0, r * 0.0 - np.hypot(np.abs(x), (Y - cy)), f)
    return np.where(h > 1, -np.hypot(x, (h - 1) * L), base)


def licks(X, Y, t, rng_seed, n=7, base=0.80, width=0.34, rise=1.15, size=(0.16, 0.26), long=(0.5, 0.8), cycles=1,
          k=0.05, lean=0.0, narrow=0.65, sway=0.07):
    """昇る火先の束。t は 0..1 のループ位相"""
    r = np.random.default_rng(rng_seed)
    f = np.full(X.shape, -1.0, np.float32)
    for i in range(n):
        ph = (i + r.uniform(-0.25, 0.25)) / n
        side = (-1) ** i * r.uniform(0.25, 1.0)
        rs, Ls = r.uniform(*size), r.uniform(*long)
        cyc = cycles
        a = (t * cyc + ph) % 1.0
        up = a ** 1.25 * rise
        grow = min(1.0, a / 0.22) * (1 - max(0, (a - 0.45) / 0.55) ** 1.5)
        if grow <= 0.03:
            continue
        w = width * (1 - narrow * a)
        cx = side * w + sway * np.sin(2 * np.pi * (a * 1.0 + ph)) * a + lean * up
        f = smax(f, tongue(X, Y, cx, base - up + rs * 0.3, rs * grow, Ls * (0.55 + 0.45 * grow), -side * 0.16 + lean,
                           0.8, 0.05 * side), k)
    return f


def body(X, Y, t, base=0.84, r=0.42, L=1.35, sway=0.10, cyc=1, k=1.0):
    """炎の胴。根元が太く、先が左右に波打つ"""
    h = np.clip((base - Y) / L, 0, 1)
    x = X - sway * h * np.sin(2 * np.pi * (t * cyc * 2 - h * 0.9)) - sway * 0.5 * h * np.sin(2 * np.pi * (t * cyc * 3 - h * 1.7) + 1)
    breathe = 1 + 0.06 * np.sin(2 * np.pi * t * cyc * 3)
    return tongue(x, Y, 0, base, r, L * breathe, 0, 0.85)


def heat(f, Y, t, scale, base=0.8, top=1.3, seed=0, per=2, rough=0.10, rise=4, cool=0.35):
    """深さ f を熱 0..1 に。根元ほど熱く、内側ほど熱い。ゆらぎは上へ流れる"""
    X = np.linspace(-1, 1, f.shape[1], dtype=np.float32)[None, :]
    h = np.clip((base - Y) / top, 0, 1)
    n = noise.fbm(X * 2.2, Y * 1.4 + t * rise, t * per, (0, rise, per), 2, seed=seed)
    return f / scale + rough * n - cool * h


def aimed(X, Y, ox, oy, ang, r, L, bend=0.0, fat=0.75, curl=0.0):
    """根元 (ox,oy) から ang(ラジアン, 0=右, -π/2=上) へ伸びる火先"""
    c, s = np.cos(ang), np.sin(ang)
    a = (X - ox) * c + (Y - oy) * s
    b = -(X - ox) * s + (Y - oy) * c
    return tongue(b, -a, 0, 0, r, L, bend, fat, curl)
