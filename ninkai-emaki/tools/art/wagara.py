"""和柄。どれも w×h（既定 32×32）で縦横につながる「染めの濃さ」0..1 を返す。色は使う側が決める。

    ink = wagara('seigaiha', 32, 32)                 # 青海波 asanoha 麻の葉 ichimatsu 市松 shippou 七宝 uroko 鱗 yagasuri 矢絣 kumo 雲 karakusa 唐草 shima 縞 kikkou 亀甲
    dye(t, 'seigaiha', 'kinari', mask, .55)          # Tex に別の布色で染め抜く（濃さ .5 以上は柄色、中間は地色を1段明るく）
    ink = wagara('kumo', 32, 32, cell=32)            # cell=柄1つの幅(px)。32 を割り切る数にする
"""
import numpy as np

SS = 6


def _seg(X, Y, x0, y0, x1, y1):
    vx, vy = x1 - x0, y1 - y0
    t = np.clip(((X - x0) * vx + (Y - y0) * vy) / (vx * vx + vy * vy), 0, 1)
    return np.hypot(X - x0 - vx * t, Y - y0 - vy * t)


def wagara(name, w=32, h=32, cell=None, line=1.0):
    """line = 線の太さ(px)"""
    c = cell or {'seigaiha': 16, 'asanoha': 32, 'ichimatsu': 8, 'shippou': 16, 'uroko': 16, 'yagasuri': 16, 'kumo': 32, 'karakusa': 32, 'shima': 8, 'kikkou': 16}[name]
    Y, X = (np.mgrid[0:h * SS, 0:w * SS] + .5) / SS
    x, y, k = np.mod(X, c), np.mod(Y, c), line / 2
    if name == 'seigaiha':
        r, v, hh = c / 2, np.zeros_like(X), c / 4
        yy = np.mod(Y, 2 * hh)
        for i in range(-1, 5):                             # 奥(上)の段から手前(下)へ重ねる。扇は上が丸い
            cx, cy = np.mod(X - (i % 2) * r, c) - r, yy - hh * i
            d = np.hypot(cx, cy)
            v = np.where((d < r) & (cy < k), (abs(d - r + k) < k) | (abs(d - r * .48) < k) | (d < k * .8), v)
    elif name == 'asanoha':
        H = h / max(1, round(h / (c * 1.732)))
        yy, d = np.mod(Y, H), np.full_like(X, 9.)
        P = lambda a, b: (a * c, b * H)
        for ox, oy in ((0, 0), (.5, .5), (1, 0), (0, 1), (1, 1), (-.5, .5), (1.5, .5), (.5, -.5), (.5, 1.5)):
            o = np.array([ox, oy])
            hx = [np.array(q) for q in ((.5, 1 / 6), (.5, -1 / 6), (0, -1 / 3), (-.5, -1 / 6), (-.5, 1 / 6), (0, 1 / 3))]
            for i in range(6):
                a, b = o + hx[i], o + (hx[i] + hx[(i + 1) % 6]) / 3
                for p, q in ((o, a), (a, b), (b, o), (b, o + hx[(i + 1) % 6])):
                    d = np.minimum(d, _seg(x, yy, *P(*p), *P(*q)))
        v = d < k * .9
    elif name == 'ichimatsu':
        v = (np.floor(X / c) + np.floor(Y / c)) % 2 == 0
    elif name == 'shippou':
        v = np.zeros_like(X, bool)
        for a, b in ((0, 0), (.5, .5), (1, 0), (0, 1), (1, 1), (.5, -.5), (.5, 1.5), (-.5, .5), (1.5, .5)):
            v |= abs(np.hypot(x - a * c, y - b * c) - c / 2) < k
    elif name == 'uroko':
        v = abs(x - c / 2) < y / 2
    elif name == 'yagasuri':
        f = np.mod(Y + abs(np.mod(X, c / 2) - c / 4) * 1.5 * np.where(np.mod(X, c) < c / 2, 1, -1), c)
        v = (f < c / 2) & (abs(np.mod(X, c / 2) - c / 4) > .35) & (np.mod(X, c / 2) > .5)
    elif name == 'shima':
        v = (x < c * .34) | (abs(x - c * .62) < c * .06)
    elif name == 'kikkou':
        H = h / max(1, round(h / (c * 1.732)))
        yy = np.mod(Y, H)
        d = np.full_like(X, 99.)
        for ox, oy in ((0, 0), (1, 0), (0, 1), (1, 1), (.5, .5), (.5, -.5), (.5, 1.5), (-.5, .5), (1.5, .5)):
            dx, dy = abs(x - ox * c), abs(yy - oy * H) * c * 1.732 / H
            d = np.minimum(d, np.maximum(dx, dx * .5 + dy * .866))
        v = (abs(d - c / 2 + k) < k) | (abs(d - c * .3) < k * .8)
    elif name == 'kumo':                                    # 渦を巻く雲と、横へ引く尾
        v = np.zeros_like(X, bool)
        for cx, cy, r, s in ((.28, .30, .17, 1), (.50, .24, .12, -1), (.78, .76, .17, -1), (.56, .70, .12, 1)):
            for ox in (-1, 0, 1):
                for oy in (-1, 0, 1):
                    dx, dy = (X / c - cx - ox) * s, Y / c - cy - oy
                    d, a = np.hypot(dx, dy), np.arctan2(dy, dx)
                    sp = np.mod(d / (r * .62) - a / (2 * np.pi), 1)
                    v = np.where(d < r, sp < .52, v)
                    v |= (dy > r * .55) & (dy < r) & (dx > -r * .2) & (dx < r * (2.6 - (dy - r * .55) * 2))
    elif name == 'karakusa':
        d = np.full_like(X, 9.)
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                for cx, cy, s, fl in ((.25, .32, 1, 1), (.75, .68, -1, -1), (.75, .18, 1, -1), (.25, .82, -1, 1)):
                    q = np.linspace(0, 1, 26)
                    a = q * 2 * np.pi * 1.35 * s + (0 if fl > 0 else np.pi)
                    r = .19 * (1 - q * .82)
                    px, py = (cx + ox + r * np.cos(a)) * c, (cy + oy + r * np.sin(a)) * c
                    for i in range(25):
                        d = np.minimum(d, _seg(X, Y, px[i], py[i], px[i + 1], py[i + 1]))
                q = np.linspace(0, 1, 17)
                px, py = (q + ox) * c, (.5 + .12 * np.sin(q * 2 * np.pi) + oy) * c
                for i in range(16):
                    d = np.minimum(d, _seg(X, Y, px[i], py[i], px[i + 1], py[i + 1]))
        v = d < k * 1.1
    else:
        raise KeyError(name)
    return v.astype(float).reshape(h, SS, w, SS).mean((1, 3))


def dye(t, name, ramp, mask=None, tone=.55, x0=0, y0=0, **kw):
    ink = np.roll(wagara(name, t.w, 32, **kw), (y0, x0), (0, 1))
    ink = np.tile(ink, (t.h // 32 + 1, 1))[:t.h]
    m = np.ones_like(t.keep) if mask is None else mask
    keep = t.tone.copy()
    on = m & (ink >= .5)
    t.fill(ramp, on)
    t.tone[on] = tone + (keep[on] - .5) * .8
    t.tone[m & (ink >= .28) & (ink < .5)] += .07
    t.keep |= on
    return t


__all__ = ['wagara', 'dye']
