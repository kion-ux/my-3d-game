"""宵闇の外套の絵（5色）と、背の枠が空の時の影絵。"""
import os

import numpy as np
from PIL import Image

from gaitou import COLORS
from sprite import K, YY, XX, ROOT, Sprite

ITEMS = {}


def draw(name):
    top, hem, ura, thread = (K.ramp(' '.join('#' + h for h in c)) for c in COLORS[name])
    s = Sprite()
    # 風をはらんで右へ流れる。左の布は背、右の布は翻って裏地を見せる
    back = K.blob([(9.6, 6.0), (15.8, 7.8), (22.4, 5.6), (25.6, 11.4), (29.0, 17.2), (30.6, 22.4, 1), (27.0, 21.6), (26.2, 26.4, 1), (22.4, 22.6), (20.0, 29.4, 1), (16.4, 24.4), (11.6, 30.6, 1), (10.0, 25.6), (4.8, 29.8, 1), (4.6, 24.2), (1.2, 25.4, 1), (4.0, 18.0), (6.6, 11.6)])
    u = (XX - 15.8) / np.maximum(4 + (YY - 5) * .50, 1)
    f = np.sin(u * 7.4 + .6)
    k = np.clip((YY - 9) / 18, 0, 1)
    s.fill(back, top, .46 + f * .17 - k * .06, line=.7)
    s.fill(K.both(back, YY > 18.6 + f * 1.2), hem, .46 + f * .18 - (YY - 18) * .012, inside=True)
    # 翻った裏地
    fold = K.blob([(22.6, 8.0), (25.8, 11.4), (29.0, 17.2), (30.6, 22.4, 1), (27.0, 21.6), (24.6, 18.2), (22.8, 13.0)])
    s.fill(K.both(back, fold), ura, .55 + np.sin(u * 9) * .16 - k * .12, inside=True, line=.5)
    # 裾の光（どの系統にも寄らない、淡い月の色）
    e = s_edge(back)
    s.fill(K.both(back, K.both(e, YY > 17)), K.ramp('#22386c #4674b4 #86b8e6 #d4ecfb'), np.clip(.10 + (YY - 17) * .055 + f * .16, 0, .86), inside=True, thr=.55)
    # 立ち襟と肩布
    s.fill(K.blob([(7.4, 10.8), (9.4, 6.2), (15.6, 7.6), (22.4, 5.8), (25.0, 10.2), (21.8, 11.0), (19.2, 9.9), (16.0, 11.6), (12.8, 10.2), (10.4, 11.8)]), top, .66 + f * .10 - (YY - 6) * .03, line=.6)
    s.fill(K.blob([(10.4, 7.4), (9.8, 2.4), (15.8, 3.6), (22.2, 1.8), (21.4, 7.2), (15.8, 8.6)]), ura, .42 - (YY - 3) * .05, line=.7)
    s.fill(K.blob([(10.4, 8.0), (9.6, 3.6), (12.4, 5.4), (15.8, 6.3), (19.4, 5.2), (22.4, 3.0), (21.5, 7.6), (15.8, 9.0)]), top, .52 + (XX - 16) * -.012, inside=True)
    s.fill(K.Ribbon([(9.7, 2.8), (12.6, 4.9), (15.8, 5.7), (19.2, 4.6), (22.3, 2.4)], [.7, .8, .8, .8, .7]).mask, thread, .7, inside=False, line=0)
    # 紋: 三日月と翼
    m = K.both(K.blob([(12.6, 13.0), (13.4, 16.0), (15.8, 17.0), (18.2, 16.0), (19.0, 13.0), (17.6, 14.8), (15.8, 15.3), (14.0, 14.8)]), back)
    s.fill(m, thread, .85, inside=True, thr=.35)
    s.dots([(11, 14), (10, 13), (20, 14), (21, 13), (10, 15), (21, 15), (9, 12), (22, 12)], tuple('#' + COLORS[name][3][3] for _ in range(1))[0])
    s.edge()
    return s


def s_edge(mask):
    """形の縁から 1.1 画素の帯"""
    from scipy import ndimage
    d = ndimage.distance_transform_edt(np.asarray(mask) > .5)
    return (d < .95 * d.shape[0] / 32).astype(float)


for _n in COLORS:
    ITEMS['yoiyami_no_gaitou' + ('' if _n == 'yoiyami' else '_' + _n)] = (lambda n: lambda: draw(n))(_n)


def empty_slot():
    """空の枠に薄く見せる影絵（16x16）"""
    rows = ['................', '....#......#....', '....##....##....', '....########....', '...##########...', '...##########...', '..############..', '..############..',
            '..############..', '..#####..#####..', '.######..######.', '.######..######.', '.######..######.', '.##.###..###.##.', '.#..#.#..#.#..#.', '................']
    a = np.zeros((16, 16, 4), 'uint8')
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c == '#':
                a[y, x] = (85, 85, 85, 255) if rows[y - 1][x] == '#' and r[x - 1] == '#' else (98, 98, 98, 255)
    p = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures/gui')
    os.makedirs(p, exist_ok=True)
    Image.fromarray(a).save(os.path.join(p, 'slot_gaitou.png'), optimize=True)


if __name__ == '__main__':
    empty_slot()
