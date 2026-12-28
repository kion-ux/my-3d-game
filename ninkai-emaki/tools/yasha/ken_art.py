"""硯海の紙の世界の絵: 紙の肌三枚・水墨の遠山と白抜きの遠山・雲・落款・月・法輪・経文・鶴と舟。python3 tools/yasha/ken_art.py [見本.png]
一枚 1024x1024 の台紙（client/yasha/kenkai/Kami と、置き場を分け合う）:
  (0,0) (128,0) (256,0) 128x128 = 白い和紙・墨に染まった紙・紺紙（みな敷き並ぶ） / (384,0) 128x128 = 紙の裏（反故。薄く字が透ける）
  (512,0) 96x96 = 朱の落款 / (608,0) 96x96 = 月 / (704,0) 128x128 = 法輪（白。金に染めて使う） / (832,0) から 64x64 が三つ = 鶴 / (832,64) 64x48 = 舟 / (832,112) 16x16 = 白 / (896,64) 128x64 = 松の一枝
  (0,128) から 256x144 が八つ = 水墨（遠山三・滝の崖・松の岩山・竹・島と亭・霧の峰） / (0,416) から 同じ八つの白抜き
  (0,704) から 32x320 が十六 = 経文の行（白） / (512,704) (512,800) 512x96 = すやり霞 / (512,896) 128x128 = 紙の破れ目の縁 / (640,896) から 64x64 が六つ = 墨の足跡(左右)・墨の飛沫三・朱の丸
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import kotodama  # noqa: E402

OUT = os.path.join(HERE, '../../src/main/resources/assets/ninkai/textures/yasha/suiboku.png')
S = 1024
A = np.zeros((S, S, 4), float)
R = np.random.default_rng(45)


def noise(h, w, cy, cx, r=R):
    g = r.random((cy, cx))
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w * cx, y / h * cy
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    fu, fv = u - i, v - j
    fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)
    q = lambda b, a: g[b % cy, a % cx]
    return (q(j, i) * (1 - fu) + q(j, i + 1) * fu) * (1 - fv) + (q(j + 1, i) * (1 - fu) + q(j + 1, i + 1) * fu) * fv


def ramp(cols, t, steps=16):
    C = np.array([[int(c[i:i + 2], 16) for i in (1, 3, 5)] for c in cols.split()], float)
    t = np.clip(np.round(np.asarray(t) * steps) / steps, 0, 1) * (len(C) - 1)
    i = np.clip(np.floor(t).astype(int), 0, len(C) - 2)
    return C[i] * (1 - (t - i))[..., None] + C[i + 1] * (t - i)[..., None]


def put(x, y, rgb, a=255.):
    h, w = rgb.shape[:2]
    A[y:y + h, x:x + w, :3] = rgb
    A[y:y + h, x:x + w, 3] = a


def seni(n, cols, seed, w=1, L=(8, 26), s=128, k=3):
    """紙の繊維。端で繋がるように、はみ出した分を反対側にも引く"""
    r = np.random.default_rng(seed)
    im = Image.new('L', (s * k, s * k), 0)
    d = ImageDraw.Draw(im)
    for _ in range(n):
        x, y, a, l = r.random() * s, r.random() * s, r.random() * 6.28, L[0] + (L[1] - L[0]) * r.random()
        c = (r.random() - .5) * .14
        P = []
        for _ in range(int(l)):
            P.append((x, y))
            x += math.cos(a)
            y += math.sin(a)
            a += c + (r.random() - .5) * .2
        v = int(90 + 165 * r.random())
        for ox in (-s, 0, s):
            for oy in (-s, 0, s):
                d.line([((px + ox) * k, (py + oy) * k) for px, py in P], fill=v, width=w * k)
    return np.asarray(im.resize((s, s), Image.BOX)).astype(float) / 255


# ================================================================ 紙
def kami_shiro():
    t = .74 + .16 * (noise(128, 128, 6, 6) - .5) + .10 * (noise(128, 128, 22, 22) - .5) + .07 * (noise(128, 128, 64, 64) - .5)
    t += .16 * seni(90, None, 1) - .13 * seni(46, None, 2, 1, (4, 12))
    y, x = np.mgrid[0:128, 0:128]
    t += .025 * ((y % 4) == 0) - .02 * ((x % 32) == 0)                       # 簀の目と糸目
    c = ramp('#b9ac92 #d6cbb2 #e9e1cc #f4eedd #fcf8ec #ffffff', t, 22)
    q = seni(16, None, 3, 1, (2, 5))[..., None]                              # 楮の黒皮の欠片
    return c * (1 - .55 * q) + np.array([96, 78, 58]) * .55 * q


def kami_sumi():
    t = .30 + .34 * (noise(128, 128, 4, 4) - .5) + .22 * (noise(128, 128, 12, 12) - .5) + .10 * (noise(128, 128, 50, 50) - .5)
    t += .20 * seni(80, None, 11) + .05 * seni(120, None, 12)
    return ramp('#050409 #0b0a12 #14131c #201f2a #33323f #4c4a58 #6c6a78', t, 20)


def kami_kon():
    t = .42 + .20 * (noise(128, 128, 5, 5) - .5) + .12 * (noise(128, 128, 20, 20) - .5) + .08 * (noise(128, 128, 60, 60) - .5)
    t += .16 * seni(90, None, 21)
    c = ramp('#050a24 #0a1238 #111d52 #1a2c6c #28408a #4460aa', t, 18)
    r = np.random.default_rng(22)
    for _ in range(46):                                                      # 金の砂子
        x, y, s = r.integers(0, 128), r.integers(0, 128), 1 + (r.random() < .22)
        v = np.array([[150, 104, 40], [214, 164, 66], [255, 226, 140]][int(r.random() * 3)])
        c[y:y + s, x:x + s] = v
    return c


# ---------------------------------------------------------------- 字
GLY = None


def ji(ch, n):
    """筆の字を n px の濃さで"""
    global GLY
    if GLY is None:
        import glyphs as g
        g.N = kotodama.N
        g.G.update(kotodama.G)
        rr = np.random.default_rng(45)
        GLY = {c: g.draw(c, rr) for c in kotodama.JI}
    a = GLY[ch][..., 3]
    return np.asarray(Image.fromarray(a).resize((n, n), Image.LANCZOS)).astype(float) / 255


def ura():
    c = kami_shiro() * np.array([.93, .92, .90])
    r = np.random.default_rng(9)
    for i in range(4):
        for j in range(4):
            q = ji(kotodama.JI[r.integers(0, 34)], 28)[:, ::-1]
            y, x = 2 + 32 * j, 2 + 32 * i
            c[y:y + 28, x:x + 28] = c[y:y + 28, x:x + 28] * (1 - .30 * q[..., None]) + np.array([70, 66, 84]) * .30 * q[..., None]
    return c


# ================================================================ 山
K = 3


def ridge(w, peaks, seed, rough=1.0):
    """尾根。peaks=[(x, 高さ, 幅[, 丸み])] 0..1 の割合。丸みが大きいほど、柱のように立って頭が丸い。左右で落ち方を変え、肩を付け、割れた岩の刻みを重ねる"""
    r = np.random.default_rng(seed)
    x = np.arange(w) / w
    g = r.random(9)                                                          # 尾根筋のうねり
    i = np.floor(x * 7).astype(int)
    f = x * 7 - i
    xx = x + .030 * ((g[i] + (g[i + 1] - g[i]) * f * f * (3 - 2 * f)) - .5)
    h = np.zeros(w)
    for q in peaks:
        c, a, b, m = (*q, 1.15)[:4]
        s = r.random() * .5 + .75
        u = np.where(xx < c, (c - xx) / (b * s), (xx - c) / (b * (2 - s)))
        h = np.maximum(h, a * np.clip(1 - u ** m, 0, 1))
        for k in (-1, 1):                                                    # 肩
            t, d = .30 + .34 * r.random(), b * (.34 + .24 * r.random())
            h = np.maximum(h, a * t * np.clip(1 - (np.abs(xx - c - k * d) / (b * .52)) ** (m + .6), 0, 1) ** .8)
    n = np.zeros(w)
    for f_, a in ((7, .060), (15, .040), (34, .024), (80, .011)):
        g = r.random(f_ + 2)
        u = x * f_
        i = np.floor(u).astype(int)
        n += (g[i] + (g[i + 1] - g[i]) * (u - i) - .5) * 2 * a
    return np.clip(h + n * rough * (.25 + h) * (h > .02), 0, 1)


def smooth(a, k):
    p = np.pad(a, k, mode='edge')
    return np.convolve(p, np.ones(2 * k + 1) / (2 * k + 1), 'valid')


def yama(w, h, layers, seed, line):
    """layers=[(peaks, 濃さ, 霧の始まる深さ, 皴の数)] 奥から手前へ。line=白抜き"""
    W, H = w * K, h * K
    D = np.zeros((H, W))
    y, x = np.mgrid[0:H, 0:W]
    for li, (peaks, dark, fade, cun) in enumerate(layers):
        r = np.random.default_rng(seed * 31 + li)
        rg = ridge(W, peaks, seed * 7 + li)
        top = H * (1 - rg * .94) - 1
        dep = (y - top[None, :]) / H                                         # 尾根からの深さ
        body = dep > 0
        im = Image.new('L', (W, H), 0)
        d = ImageDraw.Draw(im)
        sl = np.gradient(smooth(top, 5))
        for _ in range(cun):                                                  # 皴: 尾根から斜面に沿って落ちる筆
            px = r.random() * W
            i = int(px)
            if rg[i] < .06:
                continue
            py = top[i] + r.random() ** 1.6 * H * fade * .8
            s = np.sign(sl[i] + (r.random() - .5) * .4) or 1
            L = int((10 + 34 * r.random()) * K * (.6 + rg[i]))
            v = 255 * (.35 + .65 * r.random())
            a = math.atan2(1.0, s * (.30 + .7 * r.random()) * min(1.6, abs(sl[i]) + .35))
            for q in range(0, L, 2):
                X, Y = px + math.cos(a) * 2, py + math.sin(a) * 2
                g = 1 - q / L
                d.line([px, py, X, Y], fill=int(v * g ** .7), width=max(1, int((1.7 if line else 2.6) * g * K / 2 + .5)))
                px, py = X, Y
                a += (r.random() - .5) * .34
        t = np.asarray(im).astype(float) / 255
        mist = np.clip(1 - dep / fade, 0, 1) ** 1.25
        n = noise(H, W, 9, 16, r)
        if line:
            e = np.clip(1 - np.abs(dep * H) / (1.15 * K), 0, 1)
            lay = np.maximum(e * 1.0, t * .86 * mist) + .16 * mist * body
            D = np.where(body, D * (1 - np.clip(1.25 * mist + .55, 0, 1)), D)
            D = np.maximum(D, np.where(dep > -1.2 * K / H, lay * dark, 0))
        else:
            wash = (.30 + .55 * np.clip(1 - dep / (fade * .5), 0, 1) ** 1.6) * (.78 + .44 * n)
            e = np.clip(1 - np.abs(dep * H - 1.5 * K) / (2.1 * K), 0, 1) * (.55 + .6 * noise(H, W, 3, 40, r))
            lay = (np.clip(wash + .62 * t + .55 * e, 0, 1.15)) * mist * dark
            D = np.where(body, np.maximum(lay, D * (1 - .92 * np.clip(mist * 1.3 + .25, 0, 1))), D)
    return D


def matsu(im, x, y, s, v, seed, lean=.3):
    """松。くねる幹から左右へ枝が張り、葉が平たい棚になる"""
    r = np.random.default_rng(seed)
    d = ImageDraw.Draw(im)
    a, P = -math.pi / 2 + lean, [(x, y)]
    for i in range(14):
        a += math.sin(i * .9 + seed) * .30 - (a + math.pi / 2) * .12
        x += math.cos(a) * s * .070
        y += math.sin(a) * s * .070
        P.append((x, y))
        d.line([P[-2], P[-1]], fill=v, width=max(1, int(s * .060 * (1 - i / 17))))
    for i, side, l in ((5, 1, .62), (6, -1, .50), (8, -1, .66), (9, 1, .46), (11, 1, .50), (12, -1, .40), (14, 0, .40)):
        q = P[i]
        l = s * l * (.75 + .4 * r.random())
        bx, by = q[0] + side * l * .52, q[1] - s * (.02 + .03 * r.random())
        d.line([q, ((q[0] + bx) / 2, by + s * .035), (bx, by)], fill=v, width=max(1, int(s * .022)))
        for j in range(int(40 + s * .22)):
            u = r.random() * 2 - 1
            cx, cy = bx + u * l * .60, by - s * .055 * (1 - u * u) * r.random() - s * .005
            for g in (-155, -125, -90, -55, -25):
                L = s * .042 * (.7 + .6 * r.random())
                g = math.radians(g + 14 * (r.random() - .5))
                d.line([cx, cy, cx + math.cos(g) * L, cy + math.sin(g) * L], fill=int(v * (.55 + .45 * r.random())), width=max(1, K // 2))


def take(im, x, h, s, v, seed):
    """竹。節ごとに筆を止める"""
    r = np.random.default_rng(seed)
    d = ImageDraw.Draw(im)
    y, H, lean = h, h, (r.random() - .5) * .10
    while y > -10:
        l = s * (1.3 + .3 * r.random())
        x2, y2 = x + lean * l, y - l
        d.line([x, y - s * .06, x2, y2 + s * .06], fill=int(v * (.72 + .28 * r.random())), width=int(s * .16))
        d.line([x - s * .13, y, x + s * .13, y], fill=v, width=max(1, int(s * .05)))
        if y < H * .8 and r.random() < .75:
            k = 1 if r.random() < .5 else -1
            bx, by = x + k * s * .7, y - s * .55
            d.line([x, y, bx, by], fill=v, width=max(1, int(s * .035)))
            for _ in range(5):
                g = math.radians((20 if k > 0 else 160) + 66 * (r.random() - .5) + (18 if k > 0 else -18))
                L = s * (.45 + .4 * r.random())
                e = (bx + math.cos(g) * L, by + math.sin(g) * L)
                nx, ny = -math.sin(g) * s * .05, math.cos(g) * s * .05
                m = (bx * .6 + e[0] * .4, by * .6 + e[1] * .4)
                d.polygon([(bx, by), (m[0] + nx, m[1] + ny), e, (m[0] - nx, m[1] - ny)], fill=int(v * (.75 + .25 * r.random())))
        x, y = x2, y2


def tei(im, x, y, s, v, line):
    """水辺の亭。反った屋根と四本の柱"""
    d = ImageDraw.Draw(im)
    f = lambda a, b: (x + a * s, y - b * s)
    for a in (-.42, -.15, .15, .42):
        d.line([f(a, 0), f(a, .5)], fill=v, width=max(2, int(s * .05)))
    d.line([f(-.6, 0), f(.6, 0)], fill=v, width=max(2, int(s * .06)))
    for b, w, q in ((.5, .74, .34), (.86, .46, .30)):
        roof = [f(-w, b + .07), f(-w * .72, b + .06), f(-w * .30, b + q * .55), f(0, b + q), f(w * .30, b + q * .55), f(w * .72, b + .06), f(w, b + .07), f(w * .6, b - .02), f(-w * .6, b - .02)]
        d.polygon(roof, fill=0 if line else v, outline=v)
        if line:
            d.line(roof + [roof[0]], fill=v, width=max(2, K))
            for i in range(-3, 4):
                d.line([f(i * w * .07, b + q * .75), f(i * w * .20, b + .02)], fill=int(v * .7), width=max(1, K // 2))


def panel(i, line):
    w, h = 256, 144
    W, H = w * K, h * K
    LL = [
        [([(.13, .46, .20), (.34, .82, .24, 1.3), (.58, .50, .22), (.80, .60, .20, 1.4), (.95, .36, .14)], .50, .50, 170)],
        [([(.10, .44, .18), (.30, .54, .20), (.60, .90, .24, 1.5), (.86, .52, .20)], .44, .48, 150), ([(.22, .34, .24), (.82, .38, .26)], .74, .36, 130)],
        [([(.16, .50, .09, 2.4), (.27, .86, .10, 2.8), (.40, .62, .10, 2.4), (.64, .94, .11, 3.0), (.78, .70, .10, 2.6), (.90, .42, .09, 2.2)], .58, .54, 340)],
        [([(.26, .92, .32, 2.2), (.80, .86, .26, 2.4)], .62, .74, 420), ([(.05, .56, .20, 1.6), (.96, .50, .18, 1.6)], .98, .52, 170)],
        [([(.66, .54, .32)], .42, .40, 110), ([(.31, .82, .22, 1.9), (.50, .56, .20, 1.6)], 1.0, .70, 420)],
        [([(.50, .34, .60)], .36, .30, 60)],
        [([(.18, .42, .26), (.82, .54, .28, 1.4)], .40, .34, 130), ([(.52, .27, .30, 1.7)], .95, .30, 150)],
        [([(.10, .50, .07, 2.6), (.22, .74, .08, 3.0), (.33, .58, .07, 2.6), (.47, .97, .10, 3.2), (.62, .66, .08, 2.6), (.79, .86, .09, 3.0), (.91, .52, .07, 2.6)], .54, .46, 360)],
    ][i]
    D = yama(w, h, LL, 100 + i, line)
    im = Image.new('L', (W, H), 0)
    v = 255
    if i == 3:                                                                # 滝: 崖の割れ目を、白く抜く
        y, x = np.mgrid[0:H, 0:W]
        c = W * (.555 + .012 * np.sin(y / H * 9))
        wd = K * (3.0 + 5.5 * (y / H) ** 1.4)
        m = np.clip(1.4 - np.abs(x - c) / wd, 0, 1) * (y > H * .24)
        st = .5 + .5 * np.sin(x / K * 1.9 + 3 * noise(H, W, 12, 6))
        D = D * (1 - m) + (m * st * (.85 if line else .22))
        r = np.random.default_rng(3)
        for _ in range(60):
            q = r.random() * 6.28
            cx, cy, s = W * .56 + r.normal() * K * 14, H * .90 + r.normal() * K * 4, K * (2 + 5 * r.random())
            ImageDraw.Draw(im).arc([cx - s, cy - s, cx + s, cy + s], 180, 340, fill=int(130 + 90 * r.random()), width=K // 2 + 1)
        matsu(im, W * .24, H * .135, K * 34, v, 5, .7)
        matsu(im, W * .815, H * .27, K * 32, v, 8, -.6)
    if i == 4:
        matsu(im, W * .34, H * .24, K * 46, v, 2, .5)
        matsu(im, W * .50, H * .50, K * 40, v, 6, .3)
        matsu(im, W * .17, H * .56, K * 34, v, 9, -.5)
        for j in range(5):
            matsu(im, W * (.70 + .05 * j), H * (.74 + .04 * (j % 2)), K * 8, 100, 20 + j, .1)
    if i == 5:
        r = np.random.default_rng(12)
        for j in range(15):
            q = r.random()
            take(im, W * (.03 + .94 * (j + r.random() * .7) / 15), H, K * (9 + 9 * q), int(90 + 160 * q), 40 + j)
    if i == 6:
        tei(im, W * .52, H * .725, K * 26, v, line)
        matsu(im, W * .41, H * .79, K * 50, v, 14, -.4)
        matsu(im, W * .65, H * .80, K * 32, v, 17, .5)
        d = ImageDraw.Draw(im)
        for j in range(26):                                                   # 水の筋
            r = np.random.default_rng(j)
            x, y, l = W * r.random(), H * (.84 + .15 * r.random()), W * (.03 + .09 * r.random())
            d.line([x, y, x + l, y], fill=int(110 + 90 * r.random()), width=K // 2 + 1)
    if i in (0, 1):
        for j in range(12):
            r = np.random.default_rng(j + 9 * i)
            matsu(im, W * (.05 + .9 * r.random()), H * (.86 + .10 * r.random()), K * (6 + 4 * r.random()), 100, 60 + j, .1)
    t = np.asarray(im).astype(float) / 255
    D = np.maximum(D, t * (1.0 if not line else .95))
    y, x = np.mgrid[0:H, 0:W]
    D *= np.clip(np.minimum(x, W - 1 - x) / (W * .09), 0, 1) ** .8 if i not in (5,) else 1     # 隣と重ねるための、横の端
    D *= np.clip((H - 1 - y) / (H * .10), 0, 1)
    D = np.asarray(Image.fromarray((np.clip(D, 0, 1) * 255).astype(np.uint8)).resize((w, h), Image.BOX)).astype(float) / 255
    return np.round(D * 18) / 18


def ink(D):
    """濃さから、墨の色と透け。淡墨は青みを帯び、濃墨は茶を含む"""
    c = ramp('#8b93a2 #6a7180 #484c5a #2a2a35 #14131a #08070b', np.clip(D * 1.1, 0, 1), 18)
    return c, np.clip(D * 1.18, 0, 1) * 255


def shiro(D):
    return np.full(D.shape + (3,), 255.), np.clip(D * 1.05, 0, 1) * 255


# ================================================================ 印と天体
def rakkan():
    """朱文の落款「硯海」。掠れと欠け"""
    n = 96
    y, x = np.mgrid[0:n, 0:n] - 47.5
    q = noise(n, n, 7, 7) * .6 + noise(n, n, 30, 30) * .4
    e = np.maximum(np.abs(x), np.abs(y)) + 3.2 * (q - .5) + 2.2 * np.clip(np.hypot(x, y) / 60 - .85, 0, 1) * 9
    m = e < 44
    c = ramp('#5e0c0c #96161a #c22a22 #e04a32 #f07a58', .55 + .5 * (q - .5), 14)
    a = np.where(m, 255., 0)
    w = np.zeros((n, n))
    g1, g2 = ji('硯', 66), ji('海', 66)
    g1, g2 = (np.asarray(Image.fromarray((g * 255).astype(np.uint8)).resize((38, 72), Image.LANCZOS)).astype(float) / 255 for g in (g1, g2))
    w[12:84, 50:88] = g1
    w[12:84, 9:47] = g2
    w = np.maximum(w, ((np.abs(e - 39.6) < 1.4)) * 1.)
    a = np.where(w > .42, 0, a)
    a[(q > .735) & m] = 0
    return c, a


def tsuki():
    n = 96
    y, x = np.mgrid[0:n, 0:n] - 47.5
    d = np.hypot(x, y)
    q = noise(n, n, 6, 6) * .7 + noise(n, n, 18, 18) * .3
    t = .86 - .30 * np.clip(q - .52, 0, 1) * 2.4 - .10 * d / 40
    c = ramp('#8a92a4 #b8bccb #dcdce2 #f4f1ea #fffdf6', t, 14)
    a = np.where(d < 38, 255, np.clip(1 - (d - 38) / 9, 0, 1) ** 2 * 120)
    return c, np.round(a / 12) * 12


def hourin():
    """法輪。八葉の蓮と八つの輻、まわりを経の字が一巡りする"""
    n, k = 128, 4
    im = Image.new('L', (n * k, n * k), 0)
    d = ImageDraw.Draw(im)
    c = n * k / 2
    C = lambda r, w: d.ellipse([c - r * k, c - r * k, c + r * k, c + r * k], outline=255, width=int(w * k))
    for r, w in ((62, 1.2), (59, .6), (45, 1.0), (42.5, .5), (13, 1.2), (6, .9)):
        C(r, w)
    for i in range(8):
        a = math.radians(45 * i)
        ca, sa = math.cos(a), math.sin(a)
        f = lambda r, s: (c + (ca * r - sa * s) * k, c + (sa * r + ca * s) * k)
        d.line([f(13, 0), f(42, 0)], fill=255, width=int(1.3 * k))
        d.line([f(41, -2.8), f(33, 0), f(41, 2.8)], fill=255, width=int(.7 * k))
        a += math.radians(22.5)
        ca, sa = math.cos(a), math.sin(a)
        L = [f(14, 0)] + [f(14 + 24 * t, 8.0 * math.sin(math.pi * t ** .8)) for t in np.linspace(0, 1, 14)]
        Rr = [f(14 + 24 * t, -8.0 * math.sin(math.pi * t ** .8)) for t in np.linspace(0, 1, 14)]
        d.line(L, fill=235, width=int(.8 * k))
        d.line(Rr, fill=235, width=int(.8 * k))
        d.line([f(18, 0), f(31, 0)], fill=160, width=int(.5 * k))
    r = np.random.default_rng(8)
    for i in range(24):
        g = Image.fromarray((ji(kotodama.JI[r.integers(0, 34)], 48) * 255).astype(np.uint8)).resize((int(11 * k), int(11 * k)), Image.LANCZOS).rotate(-15 * i - 90, expand=True)
        a = math.radians(15 * i)
        im.paste(255, (int(c + math.cos(a) * 52 * k - g.size[0] / 2), int(c + math.sin(a) * 52 * k - g.size[1] / 2)), g)
    a = np.asarray(im.resize((n, n), Image.BOX)).astype(float)
    return np.full((n, n, 3), 255.), np.round(np.clip(a * 1.25, 0, 255) / 15) * 15


def tsuru(p):
    """鶴。翼の上げ下げ三つ。白い体に、黒い風切りと朱の頂"""
    k = 6
    im = Image.new('RGBA', (64 * k, 64 * k), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    up = (.9, .15, -.55)[p]
    f = lambda x, y: ((32 + x) * k, (34 - y) * k)
    INK, WHITE, SHADE = (24, 22, 30, 255), (250, 247, 238, 255), (190, 188, 190, 255)
    for s in (-1, 1):                                                        # 遠い翼、近い翼
        T = [(-1, 1), (3, 3 + 8 * up), (8, 6 + 17 * up), (15, 6 + 23 * up), (24, 3 + 24 * up)]
        wing = [f(s * x, y) for x, y in T]
        low = [f(s * (24 - 2), 24 * up - 3), f(s * 17, 14 * up - 4), f(s * 11, 7 * up - 5), f(s * 5, 2 * up - 5), f(0, -2)]
        d.polygon(wing + low, fill=WHITE if s > 0 else (226, 224, 220, 255), outline=INK, width=k // 3)
        for i in range(8):
            t = i / 7
            a = T[2][0] + (T[4][0] - T[2][0]) * t, T[2][1] + (T[4][1] - T[2][1]) * t
            L = 9 + 4 * t
            g = math.radians(-100 + 75 * t + 30 * max(0, up))
            d.line([f(s * a[0], a[1] - 2), f(s * (a[0] + math.cos(g) * L), a[1] - 2 + math.sin(g) * L)], fill=INK, width=int(k * 1.1))
    d.ellipse([*f(-3.4, 5), *f(3.4, -7)], fill=WHITE, outline=INK, width=k // 3)
    d.line([f(0, 4), f(.8, 9), f(-.6, 14), f(0, 19)], fill=INK, width=int(k * 1.7))
    d.line([f(0, 4), f(.6, 7)], fill=WHITE, width=int(k * 2))
    d.ellipse([*f(-1.7, 21.2), *f(1.7, 17.6)], fill=WHITE, outline=INK, width=k // 3)
    d.ellipse([*f(-1.1, 21.6), *f(1.1, 19.8)], fill=(206, 42, 30, 255))
    d.line([f(0, 21), f(.2, 26)], fill=(110, 108, 96, 255), width=int(k * .8))
    for s in (-1, 1):
        d.line([f(s * .9, -6), f(s * 1.4, -20)], fill=INK, width=int(k * .6))
    q = np.asarray(im.resize((64, 64), Image.LANCZOS)).astype(float)
    return q[..., :3], np.where(q[..., 3] > 110, 255., 0)


def fune():
    """笠の翁と、一本の釣り糸"""
    k = 6
    im = Image.new('L', (64 * k, 48 * k), 0)
    d = ImageDraw.Draw(im)
    f = lambda x, y: (x * k, y * k)
    d.polygon([f(4, 33), f(12, 38), f(44, 39), f(58, 31), f(52, 36), f(44, 42), f(14, 42)], fill=235)
    d.line([f(4, 33), f(14, 37.6), f(44, 38), f(58, 31)], fill=255, width=k)
    d.polygon([f(26, 37), f(24, 29), f(28, 24), f(33, 24), f(36, 30), f(35, 37)], fill=200)
    d.polygon([f(21, 25.5), f(29.5, 18), f(38, 25.5)], fill=255)
    d.line([f(34, 29), f(60, 14)], fill=230, width=k // 2 + 1)
    d.line([f(60, 14), f(60.5, 40)], fill=130, width=max(1, k // 5))
    for x, y, l in ((2, 44, 20), (30, 45, 26), (14, 47, 30)):
        d.line([f(x, y), f(x + l, y)], fill=120, width=k // 3)
    return np.round(np.asarray(im.resize((64, 48), Image.LANCZOS)).astype(float) / 255 * 14) / 14


def kyou(seed, w=32, h=320):
    """経文の一行。罫に挟まれた、小さな筆の字"""
    r = np.random.default_rng(seed)
    a = np.zeros((h, w))
    n = 24
    y = 4
    was = -1
    while y + n <= h - 2:
        c = r.integers(0, 34)
        if c == was:
            continue
        was = c
        q = ji(kotodama.JI[c], n)
        a[y:y + n, 4:4 + n] = np.maximum(a[y:y + n, 4:4 + n], np.clip(q * 1.35, 0, 1))
        y += n + 2
    a[:, 0] = .55
    return np.full((h, w, 3), 255.), np.round(np.clip(a, 0, 1) * 14) / 14 * 255


def suyari(seed):
    """すやり霞。先の丸い横の帯が、段になって重なる"""
    w, h, k = 512, 96, 3
    im = Image.new('L', (w * k, h * k), 0)
    r = np.random.default_rng(seed)
    d = ImageDraw.Draw(im)
    for i in range(9):
        y, l = 10 + 8.6 * i, w * (.30 + .45 * r.random())
        x = r.random() * (w - l - 30) + 15
        q = 6.2
        d.rounded_rectangle([x * k, (y - q) * k, (x + l) * k, (y + q) * k], q * k, fill=int(150 + 100 * r.random()))
    a = np.asarray(im.resize((w, h), Image.BOX)).astype(float) / 255
    y, x = np.mgrid[0:h, 0:w]
    a *= .72 + .5 * (noise(h, w, 5, 20) - .5)
    a *= np.clip(np.minimum(x, w - 1 - x) / 40, 0, 1)
    return np.full((h, w, 3), 255.), np.round(np.clip(a, 0, 1) * 14) / 14 * 255


def yabure():
    """紙の破れ目。上が紙、下へ毛羽立って消える。u で繰り返す"""
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    e = 34 + 22 * noise(n, n, 1, 7)[0][None, :] + 12 * noise(n, n, 1, 19)[0][None, :] + 5 * noise(n, n, 1, 55)[0][None, :]
    f = seni(260, None, 55, 1, (4, 14))
    a = np.where(y < e, 1., np.clip(1 - (y - e) / 12, 0, 1) * .5 + f * np.clip(1 - (y - e) / 26, 0, 1))
    c = kami_shiro() * (1 - .16 * np.clip((y - e + 8) / 8, 0, 1))[..., None]
    return c, np.round(np.clip(a, 0, 1) * 10) / 10 * 255


def ashi(s):
    """素足の墨の跡"""
    k = 6
    im = Image.new('L', (64 * k, 64 * k), 0)
    d = ImageDraw.Draw(im)
    f = lambda x, y: ((32 + x * s) * k, (32 + y) * k)
    E = lambda x, y, a, b, v: d.ellipse([*map(min, f(x - a, y - b), f(x + a, y - b)), *map(max, f(x - a, y + b), f(x + a, y + b))], fill=v)
    E(0, 15, 7.4, 8, 255)
    E(3.4, 3, 5.0, 11, 225)
    E(.2, -9, 9.6, 8, 255)
    for x, y, a in ((-7.4, -21.5, 3.7), (-1.2, -23.5, 2.9), (3.8, -21.6, 2.6), (8.0, -18.4, 2.4), (11, -14, 2.2)):
        E(x, y, a, a * 1.12, 245)
    a = np.asarray(im.filter(ImageFilter.GaussianBlur(k * .8)).resize((64, 64), Image.BOX)).astype(float) / 255
    a = np.clip((a - .30) * 2.6, 0, 1) * (.55 + .8 * noise(64, 64, 14, 14))
    return ink(np.round(np.clip(a, 0, 1) * 12) / 12)


def shibuki(seed):
    k = 6
    r = np.random.default_rng(seed)
    im = Image.new('L', (64 * k, 64 * k), 0)
    d = ImageDraw.Draw(im)
    P = []
    m = 26
    for i in range(m * 2):
        a = math.pi * i / m
        q = (9 + 3 * r.random()) if i % 2 else 11 + 17 * r.random() ** 2.2
        P.append((32 * k + math.cos(a) * q * k, 32 * k + math.sin(a) * q * k))
    d.polygon(P, fill=255)
    for _ in range(22):
        a, q, s = r.random() * 6.28, 15 + 14 * r.random(), .5 + 1.9 * r.random() ** 2
        d.ellipse([(32 + math.cos(a) * q - s) * k, (32 + math.sin(a) * q - s) * k, (32 + math.cos(a) * q + s) * k, (32 + math.sin(a) * q + s) * k], fill=255)
    a = np.asarray(im.filter(ImageFilter.GaussianBlur(k * .7)).resize((64, 64), Image.BOX)).astype(float) / 255
    return ink(np.round(np.clip((a - .3) * 2.4, 0, 1) * (.8 + .3 * noise(64, 64, 9, 9)) * 12) / 12)


def maru():
    """朱筆の丸"""
    n = 64
    y, x = np.mgrid[0:n, 0:n] - 31.5
    d, a = np.hypot(x, y * 1.03), (np.arctan2(y, x) + math.pi * 1.5) % (2 * math.pi) / (2 * math.pi)
    w = 2.2 + 2.6 * np.sin(np.pi * np.clip(a * 1.05, 0, 1)) + 1.6 * (noise(n, n, 5, 5) - .5)
    r = 23.5 + 2.0 * a
    m = np.clip((w - np.abs(d - r)) / 1.2, 0, 1)
    c = ramp('#8e1210 #c4261c #e8462e #ff7a54', .55 + .5 * (noise(n, n, 12, 12) - .5), 12)
    return c, np.round(m * 10) / 10 * 255


def main():
    put(0, 0, kami_shiro())
    put(128, 0, kami_sumi())
    put(256, 0, kami_kon())
    put(384, 0, ura())
    put(512, 0, *rakkan())
    put(608, 0, *tsuki())
    put(704, 0, *hourin())
    for i in range(3):
        put(832 + 64 * i, 0, *tsuru(i))
    put(832, 64, *ink(fune()))
    put(832, 112, np.full((16, 16, 3), 255.))                               # 白
    im = Image.new('L', (128 * K, 64 * K), 0)
    matsu(im, 6 * K, 40 * K, 70 * K, 255, 3, 1.35)
    put(896, 64, *ink(np.asarray(im.resize((128, 64), Image.BOX)).astype(float) / 255))
    from concurrent.futures import ProcessPoolExecutor
    with ProcessPoolExecutor(4) as ex:
        F = [(i, ln, ex.submit(panel, i, ln)) for ln in (False, True) for i in range(8)]
        for i, ln, f in F:
            put(256 * (i % 4), (416 if ln else 128) + 144 * (i // 4), *(shiro if ln else ink)(f.result()))
    for i in range(16):
        put(32 * i, 704, *kyou(300 + i))
    put(512, 704, *suyari(1))
    put(512, 800, *suyari(2))
    put(512, 896, *yabure())
    put(640, 896, *ashi(1))
    put(704, 896, *ashi(-1))
    for i in range(3):
        put(768 + 64 * i, 896, *shibuki(70 + i))
    put(960, 896, *maru())
    out = np.clip(np.round(A), 0, 255).astype(np.uint8)
    out[out[..., 3] == 0] = 0
    Image.fromarray(out).save(OUT, optimize=True)
    for a in sys.argv[1:]:
        g = np.full((S, S, 3), 236.)
        g[416:1024] = (24, 34, 84)
        g[896:, 512:] = 236
        q = out[..., 3:] / 255
        Image.fromarray((g * (1 - q) + out[..., :3] * q).astype(np.uint8)).save(a)


if __name__ == '__main__':
    main()
