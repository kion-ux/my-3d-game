"""アトラスの絵を、明るい背景と暗い背景に並べて確認する"""
import numpy as np
from PIL import Image, ImageDraw
from ink import tint, hexrgb

SC = dict(katon=0xFF5A1E, futon=0x5FE0C0, raiton=0x7C8CFF, doton=0xC98A3C, suiton=0x3AA0F0, kuchiyose=0xE8B04A, mokuton=0x7BC043, taijutsu=0xF08A5D,
          eiton=0x8A5CC8, hyoton=0x7FD8F5, saton=0xDDB765, fuuin=0xD8433B, yoton=0xFF7A1A, ninpo=0xE9E2D0, doujutsu=0xD04A9A, kenjutsu=0xA9BCD0, hiden=0xB3263A)


def sheet(spr, meta, path, W=2000):
    bg = np.zeros((6000, W, 3)) + np.array([.42, .47, .40])
    x = y = 8
    row = 0
    lab = []
    for k in sorted(spr, key=lambda k: (k.split('_')[0], k)):
        m = spr[k]
        h, w = m.shape[:2]
        if x + w + 8 > W:
            x, y, row = 8, y + row + 22, 0
        c = 0x1B1920
        for s, v in SC.items():
            if k.endswith(s):
                c = v
        if k.startswith(('seal', 'rank', 'crest')):
            c = 0xC23A2C
        if k in ('stroke_bar', 'chakra', 'enso', 'halo', 'glow', 'bead', 'ring_brush', 'shine'):
            c = 0x4F9FE8
        if k in ('keycap_on', 'chevron', 'stroke_tick', 'mouse_l', 'mouse_r', 'mouse_m', 'bracket', 'stamina', 'scroll_icon', 'ring_thin', 'keycap'):
            c = 0xE9DEC4 if k != 'keycap' else 0x4A4652
        dst = bg[y:y + h, x:x + w]
        if meta[k]['c'] or k == 'noise':
            dst[:] = dst * (1 - m[..., 3:4]) + m[..., :3] * m[..., 3:4]
        else:
            if k.startswith('school'):
                yy, xx = np.mgrid[0:h, 0:w] - h / 2
                d = (np.hypot(xx, yy) < h * .6)[..., None]
                dst[:] = np.where(d, np.array([.10, .09, .12]), dst)
            rgb, a, g = tint(m, hexrgb(c))
            dst[:] = np.clip(dst * (1 - a * (1 - g)) + rgb * a, 0, 1)
        lab.append((x, y + h + 2, k))
        x += w + 8
        row = max(row, h)
    im = Image.fromarray((bg[:y + row + 24] * 255).astype(np.uint8))
    d = ImageDraw.Draw(im)
    for a in lab:
        d.text(a[:2], a[2], fill=(255, 255, 200))
    im.save(path)
