"""効果音をまとめて書き出す: python3 tools/audio/build.py [--sheet 出力.png] [IDの一部…]"""
import importlib
import os
import sys
from concurrent.futures import ProcessPoolExecutor

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np

import nksound
from dsp import SR


def load():
    d = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'content')
    sys.path.insert(0, d)
    for f in sorted(os.listdir(d)):
        if f.endswith('.py') and not f.startswith('_'):
            importlib.import_module(f[:-3])


def one(id):
    r = []
    for f, x in nksound.render(id):
        m = x if x.ndim == 1 else x.mean(1)
        s = np.abs(np.fft.rfft(m * np.hanning(len(m)))) ** 2
        fr = np.fft.rfftfreq(len(m), 1 / SR)
        rms = 20 * np.log10(np.sqrt((m ** 2).mean()) + 1e-9)
        lead = np.argmax(np.abs(m) > .02) / SR
        low = s[fr < 120].sum() / s.sum()
        r.append((f, len(m) / SR, rms, (s * fr).sum() / s.sum(), low, lead, m))
    return r


def sheet(res, path):
    from PIL import Image, ImageDraw, ImageFont
    from scipy import signal
    W, H, C = 300, 150, 6
    rows = (len(res) + C - 1) // C
    im = Image.new('RGB', (W * C, (H + 16) * rows), (12, 12, 18))
    d = ImageDraw.Draw(im)
    f = ImageFont.load_default()
    for i, r in enumerate(res):
        m = r[6]
        _, _, Z = signal.stft(m, SR, nperseg=1024, noverlap=1024 - max(64, len(m) // W))
        db = 20 * np.log10(np.abs(Z) + 1e-6)
        k = np.clip(np.geomspace(1, 512, H).astype(int), 1, 512)
        a = np.clip((db[k][::-1] + 90) / 70, 0, 1)
        a = np.array(Image.fromarray((a * 255).astype(np.uint8)).resize((W - 4, H)))
        rgb = np.stack([a, (a.astype(int) ** 2 // 255), 90 - a // 3], -1).astype(np.uint8)
        x, y = i % C * W, i // C * (H + 16)
        im.paste(Image.fromarray(rgb), (x, y + 14))
        e = np.abs(m[:len(m) // (W - 4) * (W - 4)]).reshape(W - 4, -1).max(1) if len(m) > W else np.zeros(W - 4)
        for u, v in enumerate(e):
            d.line([(x + u, y + 14 + H - 1), (x + u, y + 14 + H - 1 - int(v * 34))], fill=(90, 255, 170))
        d.text((x + 2, y + 1), f'{r[0]} {r[1]:.2f}s', font=f, fill=(255, 255, 255))
    im.save(path)


if __name__ == '__main__':
    a = sys.argv[1:]
    out = None
    if a and a[0] == '--sheet':
        out, a = a[1], a[2:]
    load()
    nksound.write_json()
    ids = [i for i in nksound.ALL if not a or any(s in i for s in a)]
    res = []
    with ProcessPoolExecutor(2) as ex:
        for r in ex.map(one, ids):
            res += r
    bad = 0
    for f, sec, rms, cen, low, lead, _ in res:
        warn = ''
        if lead > .012:
            warn += ' 頭が遅い'
        if rms < -34:
            warn += ' 小さい'
        bad += bool(warn)
        print(f'{f:42s} {sec:5.2f}s rms{rms:6.1f} 重心{cen:6.0f}Hz 低域{low * 100:3.0f}%{warn}')
    print(f'{len(res)} files, {bad} warnings')
    if out:
        sheet(res, out)
