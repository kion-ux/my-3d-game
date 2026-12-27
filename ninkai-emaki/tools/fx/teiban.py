"""忍者物の定番の型20術の画像。使い方: python3 tools/fx/teiban.py [名前…]

tsudzuri … 起爆札・千枚綴りの札。四枚で一組、右端は裏（64×128 が横に5つ）。爆の朱墨に、綴じ穴・赤い綴じ紐・通し番号
"""
import json
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai')
TEX = os.path.join(ASSETS, 'textures/jutsu/teiban')
sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'fxart'))


def tsudzuri():
    from sprites.seal import talisman
    out = np.zeros((128, 320, 4), np.float32)
    for i, ban in enumerate(((0,), (-4, 4), (-5, 0, 5), 'x')):
        a = talisman((('爆', -.06, .33),), '火', 71 + i * 7)[:, 32:96].copy()
        a[11:28, 23:41] = np.where(a[11:28, 23:41, 3:] > 0, (.66, .13, .11, 1), 0)   # 朱の判に、白抜きの番号（一 二 三 十）
        for y in ((0,) if ban == 'x' else ban):
            w = 6 if y != -4 and y != 0 or ban == (0,) or ban == 'x' else 4
            a[19 + y:21 + y, 32 - w:32 + w] = (.97, .92, .82, 1)
        if ban == 'x':
            a[13:27, 31:33] = (.97, .92, .82, 1)
        for x in (-1, 1):                       # 綴じ穴と、そこを通る赤い紐（上下の札へつながる）
            for y0, y1 in ((6, 15), (113, 122)):
                cx = 32 + x * 17
                a[y0:y1, cx - 1:cx + 1] = (.70, .12, .10, 1)
                a[y0:y1, cx + 1] = (.36, .05, .06, 1)
            for y in (14, 113):
                cx = 32 + x * 17
                a[y - 1:y + 2, cx - 2:cx + 3] = (.16, .10, .09, 1)
                a[y, cx - 1:cx + 1] = (.80, .20, .15, 1)
        out[:, i * 64:(i + 1) * 64] = a
    # 裏: 墨と朱がうっすら透けるだけの紙。綴じ紐はこちらにも出る
    a = out[:, :64][:, ::-1].copy()
    sumi = (a[..., 3] > 0) & ((a[..., :3].max(-1) < .55) | (a[..., 0] - a[..., 1] > .28))
    sumi[:18, :] &= (np.abs(np.arange(64) - 31.5) < 12)[None]
    sumi[110:, :] &= False
    sumi[10:29, 22:42] = True
    kami = a[30:44, 6:58, :3].reshape(-1, 3)
    iro = kami[np.random.default_rng(5).integers(0, len(kami), a.shape[:2])]
    iro = (iro + np.roll(iro, 1, 0) + np.roll(iro, 1, 1) + np.roll(iro, -1, 0)) / 4
    k = np.where(sumi, .13, 0)[..., None]
    a[..., :3] = np.where(sumi[..., None], iro * (1 - k) + np.minimum(a[..., :3], .5) * k, a[..., :3]) * .95
    out[:, 256:] = a
    save('tsudzuri', out)


def sprite(name, r, g, b, a, **meta):
    """発光スプライト。r=明るさ g=白く光る芯 b=欠けていく順 a=形"""
    d = os.path.join(ASSETS, 'textures/fx')
    q = lambda v: (np.clip(np.broadcast_to(v, np.shape(r)), 0, 1) * 255 + .5).astype(np.uint8)
    Image.fromarray(np.dstack([q(v) for v in (r, g, b, a)]), 'RGBA').save(os.path.join(d, name + '.png'), optimize=True)
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest', **meta}, open(os.path.join(d, name + '.json'), 'w'), separators=(',', ':'))


def ajisai():
    """紫陽花の小さな花。丸い萼が四枚、筋と芯。2×2 で四種。と、縁がぎざぎざの大きな葉"""
    n = 32
    out = np.zeros((4, n * 2, n * 2))
    Y, X = np.mgrid[0:n, 0:n] + .5 - n / 2
    for i in range(4):
        g = np.random.default_rng(50 + i)
        r, th = np.hypot(X, Y) / (n / 2), np.arctan2(Y, X)
        L, A, B = np.zeros((n, n)), np.zeros((n, n)), np.zeros((n, n))
        for k in (0, 2, 1, 3):                                   # 上の二枚が下の二枚へ重なる
            a = k * np.pi / 2 + .78 + g.uniform(-.14, .14)
            u, v = X * np.cos(a) + Y * np.sin(a), -X * np.sin(a) + Y * np.cos(a)
            c, w, l = 7.4 + g.uniform(-.4, .4), 6.6 + g.uniform(-.6, .8), 7.4 + g.uniform(-.5, .5)
            e = np.hypot((u - c) / l, v / w) + .05 * np.sin(np.arctan2(v, u - c) * 5 + i)
            on = e < 1
            t = .50 + .30 * np.clip(u / 14, 0, 1) - .16 * (np.abs(v) < .7) * (u < 12) - .07 * (np.abs(np.abs(v) - u * .34) < .55) - .24 * np.clip((e - .80) / .2, 0, 1) + .10 * (v < 0)
            L, A, B = np.where(on, t, L), np.where(on, 1, A), np.where(on, np.clip(.30 + .6 * (1 - u / 15), 0, 1), B)
        m = r < .17
        L, A, B = np.where(m, .96, np.where((r < .24) & (A > 0), .28, L)), np.where(m, 1, A), np.where(m, .95, B)
        y, x = i // 2 * n, i % 2 * n
        for k, v in enumerate((np.round(L * 18) / 18, (m * .25), B, A)):
            out[k, y:y + n, x:x + n] = v
    sprite('ajisai_hana', *out, cols=2, rows=2, frames=4)
    h, w = 64, 48
    Y, X = np.mgrid[0:h, 0:w] + .5
    v, u = 1 - Y / h, (X - w / 2) / (w / 2)                      # v=0 が付け根
    haba = np.clip(np.sin(np.clip(v * 1.04, 0, 1) ** .72 * np.pi), 0, 1) ** .72 * .92 * (1 - .10 * ((v * 13) % 1))
    on = (np.abs(u) < haba) | ((np.abs(u) < .06) & (v < .12))
    suji = np.abs(((v - np.abs(u) * .34) * 8) % 1 - .5) > .40
    L = .52 + .16 * (u < 0) - .20 * suji - .16 * np.clip((np.abs(u) / np.maximum(haba, .01) - .8) / .2, 0, 1) + .10 * v
    L = np.where(np.abs(u) < .05, .86, L)
    sprite('ajisai_ha', np.round(L * 18) / 18, 0 * L, np.clip(.2 + .7 * (1 - np.abs(u)) * (1 - .5 * v), 0, 1), on * 1.0)


def mode_icons():
    """術装のスロット絵。だいだら法師: 足跡の池に映る雲"""
    sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'icons'))
    import nkicon as K
    C = '#120b0a'
    d = os.path.join(ASSETS, 'textures/jutsu/mode')
    os.makedirs(d, exist_ok=True)
    ic = K.Icon(K.ink('taijutsu', 283, (32, 34), 'wash', -40, power=1.0))
    l = K.Layer()
    ato = lambda k: K.curve([(32 + x * k, 33 + y * k) for x, y in ((0, -25), (10, -20), (12.5, -8), (8, 4), (9, 16), (0, 24), (-9, 16), (-8.4, 4), (-12.5, -8), (-10, -20))], closed=True)
    l.fill(K.poly(ato(1.12)), K.ramp('#1c120c #4a3422 #7e5e3e #b8946a'), .52, line=1.5, ink=C)
    l.fill(K.poly(ato(.90)), K.ramp('#1e3a58 #44708e #86aeb4 #e8b98a #ffe2ae'), np.clip(.30 + (K.YY - 14) * .016, 0, 1), line=1.2, ink=C)
    for x0, x1, y, w in ((24, 37, 22, 3.6), (28, 41, 26, 3.0), (25, 36, 43, 3.0), (29, 38, 46.6, 2.4)):
        l.fill(K.line_([(x0, y), (x1, y)], [w, w]), K.ramp('#a8bcb4 #e8e2cc #fffaea'), .8, line=.7, ink='#3a5a68')
    ic.put(l, shadow=.4)
    m = K.Layer()
    for x, y, h in ((8, 60, 11), (56, 58, 12), (51, 63, 8)):
        m.fill(K.line_([(x, y), (x, y - h * .5)], [1.4, 1.0]), K.ramp('#1a100c #6a4a30'), .5, line=.7, ink=C)
        m.fill(K.poly([(x - h * .34, y - h * .3), (x, y - h), (x + h * .34, y - h * .3)]), K.ramp('#0c1a16 #34603e #9ab46a'), .55, line=.9, ink=C)
    ic.put(m, shadow=.3)
    ic.image().save(os.path.join(d, 'daidara_1.png'))


def save(name, a):
    os.makedirs(TEX, exist_ok=True)
    p = os.path.join(TEX, name + '.png')
    Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA').save(p, optimize=True)
    print(p)


ALL = dict(tsudzuri=tsudzuri, mode_icons=mode_icons, ajisai=ajisai)

if __name__ == '__main__':
    for n in sys.argv[1:] or ALL:
        ALL[n]()
