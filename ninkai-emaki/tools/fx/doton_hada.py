"""岩組（fx_mesh/doton）に貼る、手描きの肌。竹・黒い棕櫚縄・庭石・苔・土器。32px の升目で、左右上下がつながる。
    python3 tools/fx/doton_hada.py [--sheet x.png]
"""
import os
import sys

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../src/main/resources/assets/ninkai/textures/fx_mesh')
N = 32
Y, X = np.mgrid[0:N, 0:N].astype(float) + .5


def ramp(s):
    c = [np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], float) for h in s.split()]
    return lambda v: np.array(c)[np.clip((np.asarray(v) * len(c)).astype(int), 0, len(c) - 1)]


def noise(seed, fx, fy, oct=2):
    """つながるむら 0..1"""
    r = np.random.default_rng(seed)
    out, a, s = np.zeros((N, N)), 1.0, 0.0
    for o in range(oct):
        gx, gy = min(N, fx << o), min(N, fy << o)
        g = r.random((gy, gx))
        u, v = X / N * gx - .5, Y / N * gy - .5
        i, j = np.floor(u).astype(int), np.floor(v).astype(int)
        p, q = u - i, v - j
        p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
        f = lambda b, c: g[(j + c) % gy, (i + b) % gx]
        out += a * ((f(0, 0) * (1 - p) + f(1, 0) * p) * (1 - q) + (f(0, 1) * (1 - p) + f(1, 1) * p) * q)
        s += a
        a *= .55
    return out / s


def take():
    """青竹: 縦に走る繊維、日に焼けた筋、白い粉、節ぎわの曇り"""
    v = .58 + .30 * (noise(1, 16, 1) - .5) + .16 * (noise(2, 32, 4) - .5) + .10 * np.sin(X / N * 2 * np.pi)
    v += .14 * (np.minimum(Y, N - Y) < 3) - .20 * (np.minimum(Y, N - Y) < 1.1)
    im = ramp('#1d2a12 #2f431a #4a6424 #6b8630 #8fa540 #b3bf58 #d3d684 #eceab4')(v)
    yake = noise(3, 8, 2) > .74
    im[yake] = im[yake] * .72 + np.array([176, 140, 74]) * .28
    r = np.random.default_rng(4)
    for _ in range(5):
        x, y = r.integers(0, N, 2)
        for k in range(r.integers(3, 8)):
            im[(y + k) % N, x] = [92, 104, 44]
    return im


def take_kuti():
    """竹の切り口と内側: 生成りに、維管束の点"""
    v = .66 + .22 * (noise(11, 8, 8) - .5)
    im = ramp('#5c4a26 #8a7440 #b8a262 #d8c68a #ece0b0 #f8f2d4')(v)
    r = np.random.default_rng(12)
    for _ in range(46):
        x, y = r.integers(0, N, 2)
        im[y, x] = [122, 98, 54]
    return im


def kui():
    """焼いた杉の杭: 黒い木目に、擦れて出た赤み"""
    v = .34 + .52 * (noise(21, 16, 2) - .5) + .22 * (noise(22, 32, 8) - .5) + .12 * (np.sin(X * 1.6 + 3 * noise(23, 4, 2)) > .7)
    return ramp('#0f0b0a #1b1412 #2c201b #433028 #604638 #82604a #a68266')(v)


def nawa():
    """黒い棕櫚縄: 斜めに撚った筋"""
    t = ((X + Y) / 4) % 1
    v = .30 + .44 * np.sin(t * np.pi) + .16 * (noise(31, 32, 32, 1) - .5)
    return ramp('#0b0806 #17100c #281b13 #3d2a1d #57402d #75593f #947656')(v)


def isi():
    """庭石: 青みの灰に、割れ目と地衣類"""
    v = .50 + .54 * (noise(41, 4, 4, 3) - .5) + .16 * (noise(42, 16, 16) - .5)
    im = ramp('#23272c #353b41 #4c545b #67717a #858f97 #a5aeb2 #c5cbcb')(v)
    ku = np.abs(noise(43, 4, 4, 2) - .5) < .018
    im[ku] = im[ku] * .55
    a = noise(44, 8, 8) > .72
    im[a] = im[a] * .45 + np.array([150, 164, 112]) * .55
    return im


def koke():
    """苔: ふくらんだ房の重なり。所々に胞子の橙"""
    v = np.zeros((N, N))
    r = np.random.default_rng(51)
    for _ in range(120):
        x, y, q, s = *r.uniform(0, N, 2), r.uniform(2, 4.4), r.uniform(.5, 1)
        dx, dy = (X - x + N / 2) % N - N / 2, (Y - y + N / 2) % N - N / 2
        d = np.hypot(dx, dy) / q
        m = d < 1
        v[m] = (s * (1 - .55 * d - .22 * dy / q))[m]
    im = ramp('#0f1c0c #1b3012 #2c481a #426424 #5f8230 #82a03e #a9bd58 #d0d684')(np.clip(v * .9 + .06, 0, .99))
    for _ in range(9):
        x, y = r.integers(0, N, 2)
        im[y, x] = [196, 128, 56]
        im[(y + 1) % N, x] = [104, 78, 36]
    return im


def sida():
    """羊歯の葉"""
    v = .44 + .26 * (np.abs((Y * 2 + np.abs(X - N / 2) * 1.2) % 8 - 4) / 4 - .5) - .16 * (np.abs(X - N / 2) < 1.2) + .10 * (noise(61, 8, 8) - .5)
    return ramp('#12240e #1f3a16 #305420 #48722c #66913c #8cb052 #b6cc78')(v)


def tubo():
    """野焼きの土器: 赤い粘土に縄目、黒い焼けむら、砂粒"""
    na = np.sin((X * 1.0 + Y * .55) * 2 * np.pi / 4) * (.6 + .4 * np.sin(Y * 2 * np.pi / 8))
    v = .52 + .16 * na + .34 * (noise(71, 4, 4, 3) - .5)
    im = ramp('#3a1710 #562418 #763623 #954a2f #b0623f #c97f57 #dfa27a #efc6a0')(v)
    k = np.clip((noise(72, 2, 2, 2) - .56) * 4.2, 0, .72)[..., None]
    im = im * (1 - k) + np.array([42, 26, 24]) * k
    r = np.random.default_rng(73)
    for _ in range(26):
        x, y = r.integers(0, N, 2)
        im[y, x] = im[y, x] * .4 + np.array([232, 208, 178]) * .6
    return im


def himo():
    """貼り付けた粘土の紐: 指でつまんだ刻み"""
    t = (X / 5.3333) % 1
    v = .62 + .26 * np.sin(t * np.pi) - .34 * (t < .16) + .16 * (noise(81, 8, 8) - .5)
    return ramp('#42180e #692c1a #8f4527 #b26238 #cd8450 #e4aa76 #f4cfa2 #fce8cc')(v)


ALL = [take, take_kuti, kui, nawa, isi, koke, sida, tubo, himo]

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    ims = []
    for f in ALL:
        im = Image.fromarray(np.clip(f(), 0, 255).astype('u1')).convert('RGBA')
        im.save(os.path.join(OUT, f.__name__ + '.png'), optimize=True)
        ims.append(im)
    if '--sheet' in sys.argv:
        W = Image.new('RGBA', (len(ims) * 200, 196), (60, 60, 60, 255))
        for i, im in enumerate(ims):
            t = Image.new('RGBA', (64, 64))
            for a in (0, 32):
                for b in (0, 32):
                    t.paste(im, (a, b))
            W.paste(t.resize((192, 192), 0), (i * 200, 2))
        W.save(sys.argv[sys.argv.index('--sheet') + 1])
    print(len(ims), '枚')
