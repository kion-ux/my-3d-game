"""装備の布の絵: 陣羽織の裾、羽織の裾と袖。
python3 tools/items/soubi_nuno.py [一覧.png]

左右の布は背の中央で接し、上半分が表、下半分が裏（左半分=本人の左）。1px あたり4画素。透明にした所が破れになる。"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from art.wagara import wagara  # noqa: E402
from nk.content import soubi_kit  # noqa: E402,F401  染料の色を PALETTE へ足す
from nk.paint import noise, ramp, rgb  # noqa: E402
from nk.content import soubi_monyou as M  # noqa: E402

soubi_kit.load()
OUT = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/nk/wear/soubi')
D = 4


def n2(w, h, fx, fy, seed, octaves=2):
    y, x = np.mgrid[0:h, 0:w] / D
    return noise(np.stack([x * fx, y * fy, x * 0 + seed * 7.3], -1), octaves, seed)


def half(w, h, side, r, seed, folds=2.6, fold=.16):
    """片側の布の地。襞と織り目の濃淡"""
    y, x = np.mgrid[0:h, 0:w]
    u, v = (x + .5) / w, (y + .5) / h
    f = 2 * np.pi * folds * u + side * .9 + .5 * np.sin(v * 2.2 + side)
    t = .5 + np.sin(f + .5 * np.sin(f)) * fold * (.35 + .65 * v) + (n2(w, h, .9, .22, seed + side) - .5) * .20
    t += np.where((x + y) % 2 == 0, .018, -.018) - .10 * np.clip(v - .75, 0, 1)
    return x, y, u, v, t


def band(im, glow, m, t, r, k=.9):
    im[m] = ramp(r)(t)[m]
    if glow is not None:
        glow[m, :3] = (rgb(0xF0B44A) * (.55 + .9 * t[..., None])).clip(0, 1)[m]
        glow[m, 3] = k


def suso():
    """陣羽織の裾。猩々緋に、雲を透かした金の裾模様。裏は濡羽に青海波"""
    w, h = 16 * D, 11 * D
    out, gl = np.zeros((h * 2, w * 2, 4)), np.zeros((h * 2, w * 2, 4))
    sei = wagara('seigaiha', 32, 32, line=1.0)
    sei = np.tile(sei, (h // 32 + 2, w // 32 + 2))[:h, :w]
    for side in (1, -1):
        x, y, u, v, t = half(w, h, side, 'shoujouhi', 3)
        im = ramp('shoujouhi')(t)
        g = np.zeros((h, w, 4))
        b = h - 1 - y
        e = w - 1 - x                                   # 前の襟先の縁
        # 裾に立つ波。金の線で三段
        wave = b - (9 + 2.6 * np.sin(x * .33 + side) + 1.6 * np.sin(x * .74 + 1.3))
        im = np.where(((wave < 0) & (b > 6))[..., None], ramp('nuregarasu')(np.clip(t, 0, 1)), im)
        for k, off in enumerate((0, -3)):
            band(im, g, (np.abs(wave - off) < .6) & (b > 6), np.clip(t + .12, 0, 1), 'kinran')
        for i, cx in enumerate((9, 27, 45, 58)):       # 波頭の飛沫
            for dx, dy in ((0, 15 + i % 2 * 2), (3, 17 + i % 3), (-3, 18)):
                band(im, g, (np.abs(x - cx - dx) < 1) & (np.abs(b - dy) < 1), np.clip(t + .2, 0, 1), 'kinran')
        band(im, g, b < 5, np.clip(.5 + ((x + y) % 3 == 0) * .22 + (b == 4) * .12 - (b == 0) * .2, 0, 1), 'kinran')
        im[(b == 5) | (b == 6)] = ramp('kuro')(.35)
        band(im, g, e < 2, np.clip(.5 + ((x + y) % 3 == 0) * .22, 0, 1), 'kinran')
        im[(e == 2) & (b > 6)] = ramp('kuro')(.35)
        band(im, g, (x == 0) & (b > 4), np.full((h, w), .42), 'kinran')
        inn = ramp('nuregarasu')(np.clip(t * .8 + .04 + (sei > .5) * .16, 0, 1))
        inn[b < 3] = ramp('kinran')(.42)
        inn[e < 2] = ramp('kinran')(.42)
        a = np.ones((h, w))
        # 使い込んだ裾の、ほんの少しのほつれ
        r = np.random.default_rng(40 + side)
        for cx in r.integers(6, w - 6, 5):
            a[(np.abs(x - cx) < 1) & (b < r.integers(1, 3))] = 0
        for img, gg, row in ((im, g, 0), (inn, None, h)):
            rgba = np.concatenate([img, a[..., None]], -1)
            if side < 0:
                rgba = rgba[:, ::-1]
            out[row:row + h, w:w * 2][:] = rgba if side > 0 else out[row:row + h, w:w * 2]
            if side < 0:
                out[row:row + h, :w] = rgba
            if gg is not None:
                gg = gg * a[..., None]
                gl[row:row + h, w:w * 2] = gg if side > 0 else gl[row:row + h, w:w * 2]
                if side < 0:
                    gl[row:row + h, :w] = gg[:, ::-1]
    return {'jinbaori_suso': out, 'jinbaori_suso_glow': gl}


def put(out, side, w, h, row, rgba):
    """左右の片側へ置く。左は鏡写し"""
    if side > 0:
        out[row:row + h, w:w * 2] = rgba
    else:
        out[row:row + h, :w] = rgba[:, ::-1]


def tare():
    """三度笠の垂れ。色のあせた藍の布が、裾から幾つも裂けて、所々に穴"""
    w, h = 24 * D, 10 * D
    out = np.zeros((h * 2, w * 2, 4))
    for side in (1, -1):
        x, y, u, v, t = half(w, h, side, 'yatsure', 5, folds=5.5, fold=.13)
        r = np.random.default_rng(70 + side)
        fade = (n2(w, h, .5, .7, 21 + side) - .5) * .22
        im = ramp('yatsure')(np.clip(t + fade + .06 * v, 0, 1))
        a = np.ones((h, w))
        # 裾は布ごとに長さが違い、ほつれる
        cut = (np.arange(1, 8) * w / 8 + r.integers(-4, 5, 7)).astype(int)
        band_i = np.searchsorted(cut, x[0], side='right')
        ln = r.uniform(.70, 1.0, 8)[band_i]
        thread = r.random(w)
        hem = (ln * h - 2.5 * (thread > .72) + 2.2 * (thread < .12)).clip(4, h)
        a[y >= hem[None, :]] = 0
        for c in cut:
            top = h * r.uniform(.28, .62)
            k = np.clip((y - top) / (h - top), 0, 1)
            a[(y > top) & (np.abs(x - c - 1.4 * np.sin(y * .3 + c)) < .35 + 1.7 * k)] = 0
        for _ in range(5):
            cx, cy = r.integers(6, w - 6), r.integers(int(h * .3), int(h * .75))
            d = np.hypot((x - cx) / r.uniform(1.0, 2.2), (y - cy) / r.uniform(1.6, 3.2))
            a[d < 1] = 0
            im[(d >= 1) & (d < 1.7)] = ramp('yatsure')(.26)
        im[(y == 3) & (x % 5 < 3)] = ramp('washi')(.42)      # 笠へ縫い付けた白糸
        im[y < 2] = ramp('yatsure')(.22)
        put(out, side, w, h, 0, np.concatenate([im, a[..., None]], -1))
        inn = ramp('yatsure')(np.clip(t * .7 + fade, 0, 1))
        put(out, side, w, h, h, np.concatenate([inn, a[..., None]], -1))
    return {'kasa_tare': out}


def haori(el):
    """属性の羽織の裾。体の模型と同じ式の柄が、腰から下へ続く"""
    w, h = 16 * D, 12 * D
    out, gl = np.zeros((h * 2, w * 2, 4)), np.zeros((h * 2, w * 2, 4))
    g, g2, th = 'ha_' + el, 'ha_' + el + '2', 'ito_' + el
    for side in (1, -1):
        x, y, u, v, t = half(w, h, side, g, 3, folds=2.2, fold=.13)
        s, yy = side * (x + .5) / D, 12.2 - (y + .5) / D
        reg, dt = M.region(el, s, yy)
        k = reg | (el == 'iwao')
        im = np.where(reg[..., None], ramp(g2)(np.clip(t + np.where(k, dt, 0), 0, 1)), ramp(g)(np.clip(t + np.where(k, dt, 0), 0, 1)))
        m, ph, d = M.weave(el, s, yy)
        dark = (m < .5) & (d < .55)
        im[dark] *= .84
        on = m >= .5
        im[on] = ramp(th)(np.clip(t + ((x + y) % 2) * .14, 0, 1))[on]
        raw = np.zeros((h, w, 4))
        raw[on, 0], raw[on, 3] = ph[on], .9
        b, e = h - 1 - y, w - 1 - x
        edge = (b < 2) | (e < 2)
        im[(b == 2) | ((e == 2) & (b > 2))] = ramp('kuro')(.35)
        im[edge] = ramp(th)(np.clip(.42 + ((x + y) % 3 == 0) * .2, 0, 1))[edge]
        im[x == 0] = ramp(g)(.2)                                      # 背縫い。ここから下は割れている
        raw[(b <= 2) | (e <= 2) | (x == 0)] = 0
        put(out, side, w, h, 0, np.concatenate([im, np.ones((h, w, 1))], -1))
        put(gl, side, w, h, 0, raw)
        inn = ramp(g)(np.clip(t * .7, 0, 1))
        inn[(b < 2) | (e < 2)] = ramp(th)(.3)
        put(out, side, w, h, h, np.concatenate([inn, np.ones((h, w, 1))], -1))
    d = {f'haori_{el}_suso': out}
    for i, o in enumerate(M.frames(gl, el)):
        d[f'haori_{el}_suso_glow_{i}'] = o
    return d


def save(d):
    os.makedirs(OUT, exist_ok=True)
    for n, a in d.items():
        Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, n + '.png'))


if __name__ == '__main__':
    ims = suso() | tare()
    for el in M.ELS:
        ims |= haori(el)
    save(ims)
    if len(sys.argv) > 1:
        pics = [Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)).resize((a.shape[1] * 3, a.shape[0] * 3), 0) for n, a in ims.items() if 'glow' not in n or n.endswith('_3')]
        o = Image.new('RGB', (max(p.width for p in pics), sum(p.height for p in pics)), (90, 100, 90))
        yy = 0
        for p in pics:
            o.paste(p, (0, yy), p)
            yy += p.height
        o.save(sys.argv[1])
