"""逆さ井戸の水面: 星のない闇と、知らない月。まわりの石の影が縁に落ちる。
  py.sh tools/fx/ido.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image

N = 512
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/ido')


def noise(n, f, seed, octaves=4):
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / n
    o, a, t = np.zeros((n, n)), 1.0, 0
    for k in range(octaves):
        g = r.random((f + 1, f + 1))
        u, v = x * f, y * f
        i, j = np.minimum(u.astype(int), f - 1), np.minimum(v.astype(int), f - 1)
        p, q = u - i, v - j
        p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
        o += a * ((g[j, i] * (1 - p) + g[j, i + 1] * p) * (1 - q) + (g[j + 1, i] * (1 - p) + g[j + 1, i + 1] * p) * q)
        t += a
        a *= .55
        f *= 2
    return o / t


def main():
    y, x = np.mgrid[1:-1:N * 1j, -1:1:N * 1j]
    d = np.hypot(x, y)
    c = np.array([.020, .030, .062]) + np.array([.030, .050, .085])[None, None] * noise(N, 3, 5)[..., None] ** 2
    c = np.broadcast_to(c, (N, N, 3)).copy()
    # 月: 少し欠けた、見覚えのない模様
    mx, my, R = .12, -.06, .43
    X, Y = (x - mx) / R, (y - my) / R
    m = np.hypot(X, Y)
    mask = np.clip((1 - m) * 60, 0, 1)
    z = np.sqrt(np.clip(1 - m * m, 0, 1))
    n, g = noise(N, 6, 11, 5), noise(N, 24, 12, 4)
    umi = np.clip((noise(N, 4, 23, 4) - .46) * 5, 0, 1) * np.clip((noise(N, 3, 29, 2) - .30) * 4, 0, 1)      # 暗い海
    utu = np.zeros((N, N))
    r = np.random.default_rng(8)
    for k in range(70):                                                      # あばた。大きいのは少なく、縁は日の当たる側だけ光る
        a, q, ar = r.uniform(0, 6.283), math.sqrt(r.random()) * .97, .022 + .15 * r.random() ** 5
        cx, cy = q * math.cos(a), q * math.sin(a)
        e = max(.35, math.sqrt(1 - q * q))                                   # 縁に近いほど潰れる
        rx, ry = X - cx, Y - cy
        ru, rv = (rx * cx + ry * cy) / max(q, 1e-3) / e, (-rx * cy + ry * cx) / max(q, 1e-3)
        d2 = np.hypot(ru, rv) / ar
        hi = np.clip((-rx * .8 + ry * .3) / ar, -1, 1)
        utu += np.where(d2 < 1, -.10 * (1 - d2 ** 3) + .12 * hi * d2 ** 2, 0) + .10 * np.exp(-((d2 - 1.04) / .13) ** 2)
    hi = np.clip((X * .80 + Y * -.22 + z * .62) * 1.75, 0, 1) ** .8          # 欠け際はなだらかに闇へ
    li = np.clip(.80 + .16 * (n - .5) + .20 * (g - .5) - .30 * umi + utu, .1, 1.1) * (.03 + .97 * hi)
    mask = mask * np.clip(.04 + hi * 1.6, 0, 1)
    tuki = li[..., None] * np.array([1.0, .955, .80])
    c = c * (1 - mask[..., None]) + tuki * mask[..., None]
    # 暈
    kasa = np.exp(-np.clip(m - .9, 0, 9) * 2.8) * (1 - mask)
    wa = np.exp(-((m - 1.62) / .07) ** 2) * .10
    c += (kasa * .30 + wa)[..., None] * np.array([.62, .74, .86])
    # 細かなさざ波
    s = np.sin((y * 46 + 5 * noise(N, 4, 41)) * 2) * .035
    c = np.clip(c * (1 + s[..., None]), 0, 1)
    c *= np.clip((1.02 - d) * 3.0, .12, 1)[..., None]
    a = np.clip((1 - d) * 90, 0, 1)
    os.makedirs(OUT, exist_ok=True)
    im = Image.fromarray((np.dstack([c, a]) * 255).astype(np.uint8))
    im.save(OUT + '/minamo.png', optimize=True)
    print(os.path.getsize(OUT + '/minamo.png') // 1024, 'KB')
    if len(sys.argv) > 1:
        b = Image.new('RGB', im.size, (90, 90, 90))
        b.paste(im, (0, 0), im)
        b.save(sys.argv[1])


main()
