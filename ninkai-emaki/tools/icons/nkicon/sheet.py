"""確認用のシート: 原寸拡大・HUDの丸抜き40px・明度だけの3種を並べる。"""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

try:
    FONT = ImageFont.truetype('/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf', 13)
except OSError:
    FONT = ImageFont.load_default()


def round_crop(im, px):
    """HUDと同じ半径31の丸抜き → px 四方へ縮小。"""
    a = Image.new('L', (256, 256))
    ImageDraw.Draw(a).ellipse([4, 4, 252, 252], fill=255)
    im = im.convert('RGBA').resize((256, 256), Image.NEAREST)
    im.putalpha(a)
    return im.resize((px, px), Image.BOX if 256 % px == 0 else Image.LANCZOS)


def sheet(items, out, cols=5, zoom=5):
    """items=[(ラベル, 画像)]。"""
    small = zoom < 5      # 狭い時は 56/40/28px と明度だけに絞る
    cw, ch = 64 * zoom + 12, 64 * zoom + 82
    rows = (len(items) + cols - 1) // cols
    bg = Image.new('RGB', (cw * cols, ch * rows), (58, 66, 62))
    d = ImageDraw.Draw(bg)
    for i, (label, im) in enumerate(items):
        x, y = i % cols * cw + 6, i // cols * ch + 6
        bg.paste(im.resize((64 * zoom,) * 2, Image.NEAREST), (x, y))
        yy = y + 64 * zoom + 2
        d.text((x + 2, yy), label, font=FONT, fill=(240, 236, 220))
        yy += 16
        for k, px in enumerate((56, 40, 28)):
            q = round_crop(im, px)
            bg.paste(q, (x + [0, 58, 100][k], yy), q)
        g = round_crop(im.convert('L').convert('RGB'), 40)
        bg.paste(g, (x + 130, yy), g)
        if not small:
            bg.paste(im.resize((56, 56), Image.BILINEAR), (x + 176, yy))
    bg.save(out)


def hud_row(items, out, px=48):
    """HUD の並びでの見え方。"""
    w = Image.new('RGB', (len(items) * (px + 6) + 6, px + 12), (96, 128, 150))
    for i, (_, im) in enumerate(items):
        q = round_crop(im, px)
        w.paste(q, (6 + i * (px + 6), 6), q)
    w.save(out)


def similarity(items):
    """紛らわしい組を探す。丸の内側を 16x16 の色で比べ、近い順に返す。"""
    vec = []
    yy, xx = np.mgrid[0:16, 0:16]
    inside = ((xx - 7.5) ** 2 + (yy - 7.5) ** 2) < 60
    for _, im in items:
        a = np.asarray(im.convert('RGB').resize((16, 16), Image.BOX), np.float32) / 255
        l = a.mean(2)
        l = (l - l[inside].mean()) / (l[inside].std() + 1e-3)
        c = a - a.mean(2, keepdims=True)
        vec.append(np.concatenate([l[inside] * .5, (c[inside] * 3).ravel() * .6]))
    out = []
    for i in range(len(vec)):
        for j in range(i):
            out.append((float(np.sqrt(((vec[i] - vec[j]) ** 2).mean())), items[j][0], items[i][0]))
    return sorted(out)


def report(items):
    """明暗と紛らわしさの検査。主役の明るさが背景から離れているか、似た組が無いかを出す。"""
    yy, xx = np.mgrid[0:64, 0:64]
    d = np.hypot(xx - 31.5, yy - 31.5)
    for lab, im in items:
        g = np.asarray(im.convert('L'), np.float32) / 255
        inner, ring = g[d < 22], g[(d > 27) & (d < 31)]
        warn = []
        if np.percentile(inner, 95) - np.percentile(ring, 30) < .35:
            warn.append('主役が弱い')
        if ring.mean() > .5:
            warn.append('縁が明るすぎる')
        if warn:
            print(f'  {lab}: {" / ".join(warn)}')
    print('似ている組 (小さいほど紛らわしい。0.18 未満は要見直し。それ以上でも一度は並べて目で見る)')
    for s, a, b in similarity(items)[:8]:
        print(f'  {s:.2f}  {a} - {b}')
