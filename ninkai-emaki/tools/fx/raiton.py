"""雷遁の絵。R=熱 G=加算 B=侵食順 A=濃さ"""
import json
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def smooth(n, m, seed):
    """粗い乱数をなめらかに拡大した模様 0..1"""
    r = np.random.default_rng(seed).random((m, m))
    im = Image.fromarray((r * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)
    return np.asarray(im, float) / 255


def center(y, i):
    return (i - 2) * .36 + .045 * np.sin(np.pi * y * (1 + i % 2) + i * 1.7) * np.cos(np.pi * y / 2)


def heat_line(x, y, rough, fine):
    d = np.full_like(x, -1.0)
    for i in range(5):
        w = (.020, .034, .042, .032, .018)[i] * (1 + 2.6 * rough + 1.6 * fine)
        d = np.maximum(d, w - np.abs(x - center(y, i)))
    return d


def raisou_mizo(n=96, s=4):
    """五本の爪が地を裂いた溝。上下がつながり、縁の土がささくれる"""
    y, x = (np.mgrid[0:n * s, 0:n * s] + .5) / (n * s) * 2 - 1
    rough, fine = smooth(n * s, 24, 1) - .5, smooth(n * s, 80, 2) - .5
    a, heat = np.zeros_like(x), np.zeros_like(x)
    for i in range(5):
        c = center(y, i)
        w = (.085, .105, .12, .10, .075)[i] * (1 + 1.1 * rough + .9 * fine)
        d = np.abs(x - c) / np.maximum(w, .02)
        cut = np.clip((1 - d) * 3, 0, 1)
        burnt = np.clip((1.9 + 1.6 * fine - d) * 1.6, 0, 1) * .62  # 焦げてめくれた縁
        a = np.maximum(a, np.maximum(cut, burnt))
        heat = np.maximum(heat, np.clip(1.02 - d * .55, .16, 1) * np.where(d < 1.15, 1, .3))
    box = lambda v: v.reshape(n, s, n, s).mean((1, 3))
    a, heat, order = box(a), box(heat), box(np.clip(.15 + .7 * smooth(n * s, 32, 3) + .15 * heat, .02, 1))
    img = np.stack([heat, np.clip((heat - .6) * 2.4, 0, 1), order, a], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'raisou_mizo.png'))
    # 溝の底にだけ残る熱。太さがまばらで、ところどころ途切れる
    q = box(np.where(heat_line(x, y, rough, fine) > 0, 1.0, 0.0))
    glow = np.stack([np.clip(q * (.55 + .6 * smooth(n, 20, 5)), 0, 1), np.full_like(q, .7), np.clip(.1 + .85 * smooth(n, 18, 6), .02, 1), np.where(q > .3, q, 0)], -1)
    Image.fromarray((np.clip(glow, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'raisou_netsu.png'))
    for name in ('raisou_mizo', 'raisou_netsu'):
        json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


raisou_mizo()


def _save(name, heat, add, order, a):
    img = np.stack([heat, add, order, a], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def _limb(d, r, p, a, w, step, left, depth, s):
    """雷が木の根のように枝分かれする一本。先へ行くほど細く、折れながら外へ"""
    while left > 0 and w > .35:
        q = (p[0] + np.cos(a) * step * s, p[1] + np.sin(a) * step * s)
        d.line([p, q], fill=int(min(255, 90 + 34 * w)), width=max(1, round(w * s * .62)))
        d.ellipse([q[0] - w * s * .28, q[1] - w * s * .28, q[0] + w * s * .28, q[1] + w * s * .28], fill=int(min(255, 90 + 34 * w)))
        p = q
        left -= step
        a += r.normal(0, .30 if depth else .20)
        w *= .955
        if depth < 3 and r.random() < (.34 if depth else .42):
            side = r.choice((-1, 1))
            _limb(d, r, p, a + side * r.uniform(.45, 1.05), w * r.uniform(.45, .72), step * .85, left * r.uniform(.4, .75), depth + 1, s)


def raijuu_eda(n=160, s=4):
    """落雷が地面へ焼き付ける、羊歯の葉のような枝模様"""
    from PIL import ImageDraw
    r = np.random.default_rng(29)
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    c = n * s / 2
    for i in range(8):
        a = i / 8 * 2 * np.pi + r.uniform(-.25, .25)
        _limb(d, r, (c, c), a, r.uniform(4.2, 6.4), 4.2, n * r.uniform(.33, .47), 0, s)
    d.ellipse([c - 7 * s, c - 7 * s, c + 7 * s, c + 7 * s], fill=255)
    g = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    far = np.sqrt(x * x + y * y)
    _save('raijuu_eda', np.clip(g * 1.15 - .25 * far, 0, 1), np.clip((g - .6) * 2, 0, 1), np.clip(1.02 - far * .85 + .16 * (smooth(n, 30, 7) - .5), .03, 1), np.where(g > .13, np.clip(g * 2.2, 0, 1), 0))


def raijuu_ashi(n=64, s=4):
    """雷獣の足跡: 三つの爪と肉球、縁から小さな放電"""
    from PIL import ImageDraw
    r = np.random.default_rng(8)
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    u = n * s / 64
    for i in range(7):
        a = i / 7 * 2 * np.pi + r.uniform(-.3, .3)
        _limb(d, r, (32 * u, 36 * u), a, 2.4, 2.6, r.uniform(17, 28), 1, s)
    oval = lambda x, y, a, b, v: d.ellipse([(x - a) * u, (y - b) * u, (x + a) * u, (y + b) * u], fill=v)
    oval(32, 41, 9.5, 7.5, 250)
    for x, y, t in ((20.5, 28.5, -3.5), (32, 23.5, 0), (43.5, 28.5, 3.5)):
        oval(x, y, 4.6, 6.2, 235)
        d.polygon([((x - 2.6) * u, (y - 5) * u), ((x + 2.6) * u, (y - 5) * u), ((x + t) * u, (y - 16) * u)], fill=255)
    g = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    _save('raijuu_ashi', np.clip(g, 0, 1), np.clip((g - .7) * 2, 0, 1), np.clip(.2 + .5 * smooth(n, 16, 9) + .35 * g, .03, 1), np.where(g > .2, np.clip(g * 1.8, 0, 1), 0))


raijuu_eda()
raijuu_ashi()


def rairyuu_kumo(n=128, s=4):
    """雲龍図の雷雲。渦を巻いた丸い瘤を重ね、輪郭と渦を一筆の線で取り、面は下へ向かって墨をぼかす。4つの形"""
    N = n * s
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    # (x, y, 半径, 渦の向き, 巻き始め, 平たさ)。奥から手前へ
    forms = [
        [(-.62, .10, .26, 1, .3, .8), (.60, .02, .30, -1, 2.0, .85), (.12, -.38, .34, 1, 1.0, 1), (-.26, -.16, .36, -1, 2.6, 1), (.28, .06, .38, 1, .2, .95), (-.12, .30, .30, 1, 4.0, .8), (.62, .34, .20, -1, 1.0, .7)],
        [(.55, -.22, .30, -1, .4, 1), (-.58, -.10, .28, 1, 2.2, .9), (.02, -.30, .40, -1, 1.4, 1), (-.32, .16, .36, 1, .1, .9), (.38, .18, .34, -1, 2.9, .9), (.04, .38, .24, 1, 1.0, .75), (-.70, .34, .18, 1, 3.0, .7)],
        [(-.10, -.44, .28, 1, .3, 1), (.30, -.20, .34, -1, 2.0, 1), (-.40, -.10, .34, 1, 1.2, .95), (.02, .14, .42, 1, 3.0, .9), (.58, .22, .28, -1, .4, .8), (-.60, .30, .26, -1, 2.2, .75)],
        [(-.72, .02, .20, 1, .5, .8), (-.42, -.06, .30, 1, 2.4, .85), (.06, -.10, .36, -1, .4, .9), (.48, .04, .32, 1, 1.8, .85), (.76, .16, .18, -1, 3.0, .7), (-.16, .22, .30, 1, 4.4, .7), (.28, .28, .24, -1, 1.2, .7)],
    ]
    out = np.zeros((n * 2, n * 2, 4))
    for k, lobes in enumerate(forms):
        heat, a = np.zeros_like(x), np.zeros_like(x)
        wob = (smooth(N, 9, 60 + k) - .5) * .10
        # 裾は横へ引く筆の流れ
        for j, (yy, x0, x1, w) in enumerate(((.46, -.86, .44, .050), (.58, -.44, .84, .042), (.68, -.60, .20, .028))):
            t = np.clip((x - x0) / (x1 - x0), 0, 1)
            h = w * np.sin(np.pi * t) ** .6
            on = (np.abs(y - yy + wob * .5) < h) & (x > x0) & (x < x1)
            heat = np.where(on, .30 + .22 * (y < yy - h * .3 + wob * .5), heat)
            a = np.where(on, 1, a)
        for cx, cy, r, turn, start, flat in lobes:
            dx, dy = (x - cx) / r, (y - cy) / (r * flat)
            d = np.hypot(dx, dy) * (1 + wob)
            th = np.arctan2(dy, dx) * turn
            low = np.clip((dy + .10) / .75, 0, 1)                                             # 1=裾。線は消え、墨がにじむ
            face = .34 - .22 * np.clip(dy * .6 + .45, 0, 1) - .10 * np.clip(d - .55, 0, 1)
            # 蕨手: 輪郭の肩から内へ巻き込む一筆。中心へ行くほど細い
            turns = ((th + start) / (2 * np.pi)) % 1
            q = np.abs(d - (.90 - .62 * turns))
            swirl = (q < .062 * (1.15 - turns)) & (r > .22)
            v = np.where(swirl, .60 - .30 * low, face)
            v = np.where((d > .92) & (low < .8), .68 - .42 * low, v)
            v = np.where((d > .985) & (low < .55), .04, v)
            on = d < 1.04
            heat, a = np.where(on, v, heat), np.where(on, 1, a)
        far = np.hypot(x, y)
        order = np.clip(1.0 - far * .62 + .42 * (smooth(N, 14, 70 + k) - .5), .03, 1)
        box = lambda v: v.reshape(n, s, n, s).mean((1, 3))
        f = np.stack([box(heat), np.zeros((n, n)), box(order), (box(a) > .5) * 1.0], -1)
        out[(k // 2) * n:(k // 2 + 1) * n, (k % 2) * n:(k % 2 + 1) * n] = f
    Image.fromarray((np.clip(out, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'rairyuu_kumo.png'))
    json.dump({'cols': 2, 'rows': 2, 'frames': 4, 'fps': 0, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, 'rairyuu_kumo.json'), 'w'), separators=(',', ':'))


rairyuu_kumo()


def rairyuu_mon(n=192, s=4):
    """丸に龍。とぐろを巻いた龍が解けた跡に焼きつく紋。鱗と背びれは抜き、頭は内を向いて口を開く"""
    from PIL import ImageDraw
    N = n * s
    im = Image.new('L', (N, N), 0)
    d = ImageDraw.Draw(im)
    P = lambda v: tuple((q * .5 + .5) * N for q in v)
    m = 300
    u = np.linspace(0, 1, m)
    an = 2 * np.pi * (.08 + .84 * u)
    rad = .80 - .06 * np.sin(u * np.pi) - .20 * np.clip((u - .80) / .20, 0, 1) ** 1.6 + .10 * np.clip(.18 - u, 0, 1)
    rad = rad + .035 * np.sin(an * 5)
    c = np.stack([np.cos(an) * rad, np.sin(an) * rad], 1)
    t = np.gradient(c, axis=0)
    t /= np.linalg.norm(t, axis=1, keepdims=True)
    o = np.stack([t[:, 1], -t[:, 0]], 1)
    o *= np.sign((o * c).sum(1, keepdims=True))
    w = .012 + .105 * np.clip(u * 1.5, 0, 1) ** .7 * (1 - .25 * np.clip((u - .8) / .2, 0, 1))
    d.polygon([P(q) for q in np.concatenate([c + o * w[:, None], (c - o * w[:, None])[::-1]])], fill=230)
    for i in range(14, m - 24, 9):                                  # 背びれ
        k = w[i] * 1.25
        d.polygon([P(c[i] + o[i] * w[i] * .8), P(c[i + 6] + o[i + 6] * w[i + 6] * .8), P(c[i] + o[i] * (w[i] + k) - t[i] * k * .7)], fill=250)
    for i in range(30, m - 22, 8):                                  # 鱗の抜き
        for j, f in enumerate((-.45, .1, .6)):
            q = c[i + (j % 2) * 4] + o[i] * w[i] * f
            r = w[i] * .30
            b = [*P(q - r), *P(q + r)]
            d.arc(b, np.degrees(np.arctan2(t[i][1], t[i][0])) - 70, np.degrees(np.arctan2(t[i][1], t[i][0])) + 70, fill=0, width=int(1.5 * s))
    for i, sg in ((96, 1), (168, -1), (236, 1)):                    # 脚と三本の爪
        a, b_ = c[i] - o[i] * w[i] * .4 * sg, c[i] + (-o[i] * .24 if sg > 0 else -o[i] * .26) + t[i] * .10
        d.line([P(a), P(b_)], fill=235, width=int(N * .030))
        for g in (-.5, .05, .6):
            v = t[i] * np.cos(g) + -o[i] * np.sin(g)
            d.polygon([P(b_ + np.array([-v[1], v[0]]) * .018), P(b_ - np.array([-v[1], v[0]]) * .018), P(b_ + v * .115 + o[i] * .02)], fill=255)
    # 頭（長さ1の座標: x=前 y=上）。中心を睨む
    hd = c[-1]
    f = -hd / np.linalg.norm(hd) * .55 + t[-1] * .8
    f /= np.linalg.norm(f)
    up = np.array([f[1], -f[0]])
    up *= np.sign(up @ o[-1]) or 1
    H = lambda x, y: P(hd + f * x * .40 + up * y * .40)
    d.polygon([H(*q) for q in ((-.25, -.26), (-.25, .28), (.16, .40), (.40, .24), (.72, .20), (.92, .30), (1.02, .12), (.96, -.02), (.55, .00), (.24, -.06), (.52, -.22), (.86, -.18), (.80, -.32), (.40, -.42), (0, -.34))], fill=245)
    for q in ((.90, .0), (.70, .0), (.54, .02)):
        d.polygon([H(q[0], 0), H(q[0] - .07, 0), H(q[0] - .05, -.17)], fill=255)
    d.polygon([H(.24, .20), H(.44, .15), H(.30, .09)], fill=0)
    for pts, ww in (((( .10, .36), (.02, .62), (-.22, .72), (-.34, 1.05)), .020), (((-.14, .69), (-.06, .95)), .014), (((.90, .26), (1.16, .44), (1.10, .72), (1.34, .86)), .010), (((-.10, .30), (-.42, .52), (-.44, .34), (-.80, .50)), .018), (((-.20, -.2), (-.46, -.40), (-.44, -.22), (-.76, -.40)), .018)):
        d.line([H(*q) for q in pts], fill=250, width=int(N * ww), joint='curve')
    g = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    rough = smooth(n, 40, 91)
    ring = np.clip((.022 + .012 * rough - np.abs(np.hypot(x, y) - .965)) * 90, 0, 1) * (rough > .22)        # 丸
    g = np.maximum(g, ring * .8) * (smooth(n, 90, 92) > .10)
    _save('rairyuu_mon', np.clip(g, 0, 1), np.clip((g - .5) * 1.4, 0, 1), np.clip(.08 + .55 * smooth(n, 26, 93) + .35 * (np.arctan2(y, x) / (2 * np.pi) + .5), .03, 1), np.where(g > .3, 1.0, 0))


rairyuu_mon()
