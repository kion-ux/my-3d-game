#!/usr/bin/env python3
"""エンジン確認用の見本モデル。usage: python3 tools/nk_samples/build.py [名前...]
orient=面の向き/回転順の検証 kitsune=狐(尾の鎖) chouchin=吊り提灯 makimono=巻物 kunai=苦無 hachigane=額当て kote=籠手 ningyo=人型"""
import sys
from kit import *

FONT = {'N': '10001 11001 10101 10101 10011 10001 10001', 'S': '01111 10000 10000 01110 00001 00001 11110', 'E': '11111 10000 10000 11110 10000 10000 11111',
        'W': '10001 10001 10001 10101 10101 11011 10001', 'U': '10001 10001 10001 10001 10001 10001 01110', 'D': '11110 10001 10001 10001 10001 10001 11110'}


def orient():
    m = Model('sample/orient', 128)
    cols = {'n': 0xD04040, 's': 0x4060D0, 'e': 0x40A050, 'w': 0xD0A030, 'u': 0xE8E8E8, 'd': 0x606060}

    def paint(face, w, h, r, size):
        img = np.zeros((h, w, 4), np.uint8)
        c = cols[face]
        img[...] = ((c >> 16) & 255, (c >> 8) & 255, c & 255, 255)
        img[0], img[-1], img[:, 0], img[:, -1] = [(20, 20, 20, 255)] * 4
        if w >= 14 and h >= 14:
            rows = FONT[face.upper()].split()
            for y, row in enumerate(rows):
                for x, ch in enumerate(row):
                    if ch == '1':
                        img[4 + y, w // 2 - 3 + x] = (0, 0, 0, 255) if face in 'uw' else (255, 255, 255, 255)
            img[1:4, 1:4] = (255, 0, 255, 255)  # 絵の左上=桃 右下=水色
            img[-4:-1, -4:-1] = (0, 255, 255, 255)
        return img
    t = Mat(paint)
    m.bone('root', None, (0, 0, 0))
    m.bone('box', 'root', (0, 12, 0))
    m.cube('box', (-4, 8, -4), (4, 16, 4), t)
    m.bone('p', 'root', (8, 8, 0), rot=(0, 30, 0))
    m.cube('p', (8, 7, -1), (14, 9, 1), t)
    m.bone('q', 'p', (14, 8, 0), rot=(20, 0, 40))
    m.cube('q', (13.5, 8, -.5), (14.5, 14, .5), t)
    m.bone('r', 'q', (14, 14, 0), rot=(-50, 25, 10))
    m.cube('r', (13, 14, -1), (15, 18, 1), t, rot=(15, 35, 55), pivot=(14, 14, 0))
    # 半球（滑らかな陰影）と、表=緑/裏=赤の三角と四角
    v, f = [], []
    seg, ring = 12, 5
    for j in range(ring + 1):
        a = math.pi / 2 * j / ring
        for i in range(seg):
            b = 2 * math.pi * i / seg
            v.append((-12 + 4 * math.cos(a) * math.cos(b), 8 + 4 * math.sin(a), 4 * math.cos(a) * math.sin(b)))
    for j in range(ring):
        for i in range(seg):
            k = (i + 1) % seg
            a, b, c, d = j * seg + i, j * seg + k, (j + 1) * seg + k, (j + 1) * seg + i
            f.append((a, d, c, b, [(0, 1), (0, 0), (1, 0), (1, 1)]))
    g = np.full((8, 8, 4), (90, 190, 110, 255), np.uint8)
    m.bone('dome', 'root', (-12, 8, 0))
    m.mesh('dome', v, f, g, two_sided=False, smooth=True)
    m.bone('tri', 'root', (0, 18, 0))
    red = np.full((8, 8, 4), (220, 60, 60, 255), np.uint8)
    # 正面(-Z)から見て反時計回り = 表。右(+X)が絵の左になる
    m.mesh('tri', [(3, 18, 0), (-3, 18, 0), (0, 23, 0)], [(0, 1, 2, 2, [(0, 1), (1, 1), (.5, 0), (.5, 0)])], g, two_sided=False)
    m.mesh('tri', [(3, 18, .1), (-3, 18, .1), (0, 23, .1)], [(0, 2, 1, 1, [(0, 1), (.5, 0), (1, 1), (1, 1)])], red, two_sided=False)
    m.locators['tip'] = {'bone': 'r', 'pos': [14, 18, 0], 'rot': [0, 0, 0]}
    m.save()


# ---------------------------------------------------------------- 提灯

def seal(img, ramp, box, pattern):
    """文様を box=(x0,y0,x1,y1)(0..1) に描く。pattern は '#' と '.' の行"""
    h, w = img.shape[:2]
    x0, y0, x1, y1 = int(box[0] * w), int(box[1] * h), int(box[2] * w), int(box[3] * h)
    for y in range(y0, y1):
        for x in range(x0, x1):
            row = pattern[min(len(pattern) - 1, (y - y0) * len(pattern) // max(1, y1 - y0))]
            c = row[min(len(row) - 1, (x - x0) * len(row) // max(1, x1 - x0))]
            if c == '#':
                img[y, x, :3] = ramp
    return img


def chouchin():
    m = Model('sample/chouchin', 128, glow=True, glow_mode='alpha')
    iron, gold, wood_m = metal(TETSU), metal(KIN), wood(KI)
    link = dict(stiff=0.10, damp=0.93, grav=0.55, drag=0.85, limit=[70, 40, 70], wind=1.0)
    m.bone('root', None, (0, 0, 0))
    m.bone('hook', 'root', (0, 16, 0))
    m.cube('hook', (-1.5, 15, -1.5), (1.5, 16, 1.5), iron, faces='nsewd')
    m.cube('hook', (-.4, 14.2, -.4), (.4, 15, .4), iron, faces='nsew')
    prev, y = 'hook', 14.4
    for i in range(4):
        b = m.bone(f'chain_{i + 1}', prev, (0, y, 0), dyn=dict(link))
        wx, wz = (.75, .25) if i % 2 == 0 else (.25, .75)
        for s in (-1, 1):  # 鎖の輪 = 縦2本 + 上下の横棒
            if i % 2 == 0:
                m.cube(b, (s * .75 - .2, y - 1.5, -.2), (s * .75 + .2, y, .2), iron)
            else:
                m.cube(b, (-.2, y - 1.5, s * .75 - .2), (.2, y, s * .75 + .2), iron)
        m.cube(b, (-wx, y - .2, -wz), (wx, y + .15, wz), iron)
        m.cube(b, (-wx, y - 1.65, -wz), (wx, y - 1.3, wz), iron)
        prev, y = b, y - 1.35
    body = m.bone('lantern', prev, (0, y, 0), dyn=dict(stiff=0.10, damp=0.94, grav=0.6, drag=0.85, limit=[60, 30, 60], wind=1.3))
    top = y
    m.cube(body, (-1.6, top - .7, -1.6), (1.6, top, 1.6), wood_m)
    m.cube(body, (-2.6, top - 1.6, -2.6), (2.6, top - .7, 2.6), flat(SUMI))
    m.cube(body, (-2.75, top - 1.75, -2.75), (2.75, top - 1.5, 2.75), gold)
    paper = hexs(0x9C4A2C, 0xC9713A, 0xE69A52, 0xF4BE74, 0xFBDDA0, 0xFFF3CF)
    emblem = ['...##...', '..####..', '.##..##.', '##.##.##', '##.##.##', '.##..##.', '..####..', '...##...']
    n = 9
    y0 = top - 1.7
    hh = 9.0 / n
    prof = [math.sin(math.pi * (0.17 + 0.66 * (i + .5) / n)) for i in range(n)]
    for i in range(n):
        R = 2.4 + 2.2 * (prof[i] - 0.5) / 0.5
        yb = y0 - (i + 1) * hh

        def rib(face, w, h, r, size, i=i):
            heat = 0.60 + 0.34 * math.sin(math.pi * (i + 1.2) / (n + 1.4))
            x = np.linspace(-1, 1, w)[None, :]
            v = heat - 0.16 * x ** 2 - np.linspace(-.05, .13, h)[:, None] + (smooth_noise(w, h, 3, 3, r) - .5) * .05
            v[-1] -= 0.20
            v[0] += 0.05
            img = ramp_image(v, paper)
            if face in 'ns' and 2 <= i <= 6:
                rows = 8 / 5 * (i - 2)
                for yy in range(h):
                    for xx in range(w):
                        u = (xx + .5 - w / 2) / 2 + 4
                        ry = int(rows + yy / h * 1.6)
                        if 0 <= u < 8 and ry < 8 and emblem[ry][int(u)] == '#':
                            img[yy, xx, :3] = SHU[1] if yy == h - 1 else SHU[2]
            return img

        def lit(img):
            g = img.copy()
            lum = img[..., :3].mean(axis=2)
            g[..., 3] = np.clip((lum - 60) * 1.5, 30, 235).astype(np.uint8)
            return g
        glow = {f: lit for f in 'nsewud'}
        faces = 'nsew' + ('u' if i <= n // 2 else '') + ('d' if i >= n // 2 else '')
        m.cube(body, (-R, yb, -R * .72), (R, yb + hh, R * .72), Mat(rib), faces=faces, glow=glow)
        m.cube(body, (-R * .72, yb, -R), (R * .72, yb + hh, R), Mat(rib), faces=faces, glow=glow)
    bot = y0 - 9.0
    m.cube(body, (-2.75, bot - .15, -2.75), (2.75, bot + .1, 2.75), gold)
    m.cube(body, (-2.5, bot - 1.0, -2.5), (2.5, bot - .15, 2.5), flat(SUMI))
    t1 = m.bone('tassel_1', body, (0, bot - 1.0, 0), dyn=dict(stiff=0.10, damp=0.86, grav=0.7, drag=0.95, limit=[70, 40, 70], wind=2.0))
    m.cube(t1, (-.3, bot - 2.2, -.3), (.3, bot - 1.0, .3), flat(SHU))
    m.cube(t1, (-.75, bot - 3.2, -.75), (.75, bot - 2.2, .75), gold)
    t2 = m.bone('tassel_2', t1, (0, bot - 3.2, 0), dyn=dict(stiff=0.08, damp=0.84, grav=0.7, drag=1.0, limit=[70, 40, 70], wind=2.5))
    strands = custom(cloth(SHU, 1.2), lambda f, im: im)
    m.cube(t2, (-.6, bot - 6.2, -.6), (.6, bot - 3.2, .6), strands)
    m.save()


# ---------------------------------------------------------------- 狐

def kitsune():
    m = Model('sample/kitsune', 256, glow=True, anims='kitsune')
    white = fur(SHIRO, stroke=6)
    red_tip = fur(SHIRO, tip=SHU, tip_from=0.55)
    dark = fur(hexs(0x3A1420, 0x5E1C20, 0x86261F, 0xA83426, 0xC84E34, 0xDD7850))
    pad = flat(hexs(0x3A2030, 0x55303A, 0x7A4648, 0x9C6058))
    rope = Mat(lambda f, w, h, r, s: ramp_image(edges(FACE_LIGHT[f] + (((np.arange(w)[None, :] + np.arange(h)[:, None]) % 4) - 1.5) * 0.12), SHU))

    m.bone('root', None, (0, 0, 0))
    m.bone('body', 'root', (0, 11, 2))
    m.cube('body', (-2.6, 8.4, 0.5), (2.6, 13.4, 6.5), white, faces='ewud')
    m.cube('body', (-3.1, 8, 5), (3.1, 14, 10.2), white)
    m.cube('body', (-2.0, 13.4, 1), (2.0, 14.1, 9), dark)
    m.bone('chest', 'body', (0, 11, 1.5))
    m.cube('chest', (-3.1, 7.6, -5.5), (3.1, 14.2, 1.5), white)
    m.cube('chest', (-2.3, 7.0, -6.4), (2.3, 12.4, -5.5), white, faces='newud')
    m.cube('chest', (-1.4, 14.2, -5), (1.4, 14.8, 1), dark)
    m.bone('neck', 'chest', (0, 12.5, -4.5), rot=(22, 0, 0))
    m.cube('neck', (-2.5, 11, -8.6), (2.5, 16.2, -3.6), white)
    m.cube('neck', (-3.0, 10.0, -7.8), (3.0, 13.6, -4.0), white)
    # 注連縄の首輪・鈴・紙垂
    for i in range(4):
        fr, to = [((-3.3, 12.2, -8.4), (3.3, 13.6, -7.7)), ((-3.3, 12.2, -3.9), (3.3, 13.6, -3.2)), ((2.7, 12.2, -8.2), (3.4, 13.6, -3.4)), ((-3.4, 12.2, -8.2), (-2.7, 13.6, -3.4))][i]
        m.cube('neck', fr, to, rope)
    m.bone('bell', 'neck', (0, 12.3, -8.5), dyn=dict(stiff=0.2, damp=0.85, grav=0.6, drag=0.8, limit=[50, 20, 40]))
    m.cube('bell', (-1.1, 10.2, -9.6), (1.1, 12.3, -7.6), metal(KIN))
    m.cube('bell', (-.9, 10.1, -9.7), (.9, 10.6, -9.5), flat(SUMI), faces='n')
    paper = flat(WASHI, 0.04)
    for s, sf in ((1, 'r'), (-1, 'l')):
        prev = 'neck'
        for k in range(3):
            y = 12.3 - 1.5 * k
            x = s * (2.5 + (0.5 if k % 2 else 0))
            b = m.bone(f'shide_{k + 1}_{sf}', prev, (x, y, -8.5), dyn=dict(stiff=0.12, damp=0.80, grav=0.6, drag=0.9, limit=[70, 40, 60], wind=2.0))
            m.cube(b, (x - .7, y - 1.6, -8.56), (x + .7, y, -8.46), paper)
            prev = b
    m.bone('head', 'neck', (0, 15.5, -6.5), rot=(-22, 0, 0))

    def face_marks(face, img):
        h, w = img.shape[:2]
        if face == 'n':  # 額の朱の印と、目尻へ流れる隈取り
            for y in range(h):
                for x in range(w):
                    u, v = (x + .5) / w - .5, (y + .5) / h
                    if abs(u) < 0.10 * (1 - v * 2.2) and v < .42 or abs(abs(u) - .20 - v * .02) < .035 and v < .22:
                        img[y, x, :3] = SHU[3 if v < .2 else 2]
        if face in 'ew':
            for x in range(w):
                fx = x / w if face == 'w' else 1 - (x + 1) / w
                y = int(h * (.50 - fx * .28))
                if .02 < fx < .55:
                    img[y:y + 2, x, :3] = SHU[2]
        return img
    m.cube('head', (-3.2, 14, -12), (3.2, 19.2, -6.6), custom(white, face_marks))
    m.cube('head', (-3.9, 13.6, -10.4), (-3.2, 17, -7), white)
    m.cube('head', (3.2, 13.6, -10.4), (3.9, 17, -7), white)
    m.cube('head', (-1.6, 14.6, -14.2), (1.6, 17.0, -12), white, faces='newud')
    m.cube('head', (-1.2, 14.7, -16.2), (1.2, 16.4, -14.2), white, faces='newud')
    m.cube('head', (-.7, 15.8, -16.6), (.7, 16.7, -15.9), flat(SUMI))

    def eye(face, w, h, r, size):  # 4倍密度。つり目・縦長の瞳・光
        img = np.zeros((h, w, 4), np.uint8)
        for y in range(h):
            for x in range(w):
                u, v = (x + .5) / w, (y + .5) / h
                if v > .20 + (1 - u) * .34 and v < 1 - abs(u - .45) * .45:
                    img[y, x] = (*KIN[4 if v < .72 else 5], 255)
                    if abs(u - .50) < .13:
                        img[y, x] = (30, 14, 24, 255)
                    if v < .34 + (1 - u) * .34 or u < .1 or u > .92:
                        img[y, x] = (*SHU[0], 255)
        img[int(h * .5), int(w * .62)] = (255, 255, 255, 255)
        return img

    def eye_glow(img):
        g = img.copy()
        gold = (img[..., 0] > 200) & (img[..., 3] > 0)
        g[..., 3] = np.where(gold, 235, 0)
        return g
    # 右目は絵の左側に来るので、目尻が外へ向くよう左右を返す
    m.cube('head', (1.1, 15.6, -12.05), (3.1, 17.4, -12), Mat(lambda f, w, h, r, s: eye(f, w, h, r, s)[:, ::-1]), faces='n', density=4, glow={'n': eye_glow})
    m.cube('head', (-3.1, 15.6, -12.05), (-1.1, 17.4, -12), Mat(eye), faces='n', density=4, glow={'n': eye_glow})
    m.bone('jaw', 'head', (0, 14.6, -11.5))
    m.cube('jaw', (-1.1, 13.7, -15.6), (1.1, 14.6, -11.5), white, faces='newd', faces_mat={'u': flat(SHU)})
    m.cube('jaw', (-1.0, 14.5, -15.4), (1.0, 14.62, -12.2), flat(SHU), faces='u')
    for s, sf in ((1, 'r'), (-1, 'l')):
        e = m.bone(f'ear_{sf}', 'head', (s * 2.1, 19, -8.2), rot=(0, 0, -s * 10), dyn=dict(stiff=0.6, damp=0.72, grav=0.15, drag=0.5, limit=[25, 15, 25]))
        a, b = sorted((s * .9, s * 3.4))
        m.cube(e, (a, 18.8, -9.0), (b, 20.6, -7.6), white)
        a, b = sorted((s * 1.3, s * 3.2))
        m.cube(e, (a, 20.6, -8.9), (b, 22.2, -7.7), white)
        a, b = sorted((s * 1.8, s * 2.9))
        m.cube(e, (a, 22.2, -8.8), (b, 23.6, -7.8), dark)
        a, b = sorted((s * 1.4, s * 2.9))
        m.cube(e, (a, 19.0, -9.06), (b, 21.6, -8.98), flat(hexs(0x7A3038, 0xA44A48, 0xC96F60, 0xE59A82)), faces='n')
    # 脚
    sock = fur(SHIRO, tip=SHU, tip_from=0.62)
    for s, sf in ((1, 'r'), (-1, 'l')):
        def box(x0, x1):
            return sorted((s * x0, s * x1))
        a, b = box(1.1, 3.3)
        l = m.bone(f'foreleg_{sf}', 'chest', (s * 2.2, 9.5, -3.4))
        m.cube(l, (a, 5, -5), (b, 10.8, -2.2), white)
        a, b = box(1.4, 3.0)
        k = m.bone(f'foreshin_{sf}', l, (s * 2.2, 5.2, -3.6))
        m.cube(k, (a, 1.0, -4.5), (b, 5.4, -2.7), sock, faces='nsew')
        f = m.bone(f'forefoot_{sf}', k, (s * 2.2, 1.3, -3.6))
        a, b = box(1.2, 3.2)
        m.cube(f, (a, 0, -5.4), (b, 1.4, -2.8), dark, faces_mat={'d': pad})
        for t in range(3):
            tx = s * (1.45 + t * .62)
            x0, x1 = sorted((tx, tx + s * .4))
            m.cube(f, (x0, 0, -5.9), (x1, .5, -5.4), flat(WASHI))
        a, b = box(1.0, 3.7)
        h1 = m.bone(f'leg_{sf}', 'body', (s * 2.4, 11, 7.6))
        m.cube(h1, (a, 6, 5.6), (b, 12.2, 10), white)
        h2 = m.bone(f'shin_{sf}', h1, (s * 2.4, 6.6, 6.6))
        a, b = box(1.3, 3.2)
        m.cube(h2, (a, 3.6, 6.0), (b, 7.0, 9.6), white)
        h3 = m.bone(f'hock_{sf}', h2, (s * 2.4, 4.4, 9.0))
        a, b = box(1.5, 3.0)
        m.cube(h3, (a, 1, 8.0), (b, 5, 9.7), sock, faces='nsew')
        h4 = m.bone(f'foot_{sf}', h3, (s * 2.4, 1.2, 8.8))
        a, b = box(1.3, 3.2)
        m.cube(h4, (a, 0, 6.4), (b, 1.3, 9.4), dark, faces_mat={'d': pad})
        for t in range(3):
            tx = s * (1.5 + t * .6)
            x0, x1 = sorted((tx, tx + s * .4))
            m.cube(h4, (x0, 0, 5.9), (x1, .5, 6.4), flat(WASHI))
    # 尾は3本、+Z へ真っすぐ置いて束縛姿勢の角度で反らせる
    fire = fur(SHIRO, tip=hexs(0x1C2C6A, 0x2B52A8, 0x3F86D8, 0x6FBFF2, 0xB4E8FF, 0xF0FDFF), tip_from=-1)

    def foxfire(img):
        g = img.copy()
        g[..., 3] = 230
        return g
    for t, (yaw, pitch, sz) in enumerate(((0, 48, 1.0), (30, 30, .88), (-30, 30, .88))):
        prev, z = 'body', 9.6
        widths = [1.7, 2.7, 3.5, 3.3, 2.3, 1.1]
        for k, wd in enumerate(widths):
            wd *= sz
            ln = 3.9 * sz
            rot = (pitch, yaw, 0) if k == 0 else (-9 + 7 * k - (0 if k < 4 else 18), -yaw * .16, 0)
            # +Z へ伸びる骨は +X 回転で下がるので、符号を返して反り上げる
            b = m.bone(f'tail{t + 1}_{k + 1}', prev, (0, 13 - (0 if t == 0 else 1.0), z), rot=(-rot[0], rot[1], 0),
                       dyn=dict(stiff=0.22 - .015 * k, damp=0.86, grav=0.25, drag=0.75, limit=[45, 45, 30], wind=0.6))
            y = 13 - (0 if t == 0 else 1.0)
            last = k == len(widths) - 1
            mat = fire if last else (fur(SHIRO, stroke=7) if k != 4 else fur(hexs(0x6C86B8, 0x93B0D6, 0xB8D2EA, 0xDCEBF6, 0xF4FAFD, 0xFFFFFF)))
            m.cube(b, (-wd / 2, y - wd / 2, z - .3), (wd / 2, y + wd / 2, z + ln + .2), mat, glow={f: foxfire for f in 'nsewud'} if last else None)
            if 1 <= k <= 3:  # 毛束のふくらみ
                q = wd * .36
                m.cube(b, (-wd / 2 - .5, y - q, z + .5), (wd / 2 + .5, y + q, z + ln - .5), fur(SHIRO, stroke=7), faces='ewns')
                m.cube(b, (-q, y - wd / 2 - .5, z + .5), (q, y + wd / 2 + .5, z + ln - .5), fur(SHIRO, stroke=7), faces='udns')
            prev, z = b, z + ln
    m.locators['mouth'] = {'bone': 'head', 'pos': [0, 14.8, -16.4], 'rot': [0, 0, 0]}
    m.colliders = [{'bone': 'body', 'a': [0, 10.5, 1], 'b': [0, 10.8, 8.5], 'r': 3.4}]
    m.save()

    # ---- 動き
    idle = 60
    tails = {f'tail{t}_{k}': {'rot': wave(idle, (3.2, 5.5, 0), phase=.12 * t * 2 - .09 * k)} for t in (1, 2, 3) for k in range(1, 7)}
    clip('kitsune/idle', idle, {
        'body': {'pos': wave(idle, (0, .22, 0))}, 'chest': {'rot': wave(idle, (-1.2, 0, 0), .1)}, 'neck': {'rot': wave(idle, (1.8, 2.0, 0), .2)},
        'head': {'rot': wave(idle, (-1.5, -2.0, 1.2), .3)},
        **{f'foreleg_{s}': {'rot': wave(idle, (.8, 0, 0), .1)} for s in 'rl'}, **tails}, loop='loop')

    def quad(name, length, sw, lift, bob, order, pitch=0.0, spine=0.0):
        """四つ脚の歩様。order = 左後/左前/右後/右前 の位相"""
        b = {}
        for leg, ph in order.items():
            fore = leg.startswith('fore')
            s = leg[-1]
            n = 12
            up, mid, low, foot = [], [], [], []
            for i in range(n + 1):
                a = 2 * math.pi * (i / n + ph)
                sn, rec = math.sin(a), max(0.0, math.cos(a))
                t = round(length * i / n, 3)
                e = 'smooth'
                if fore:
                    up.append([t, round(sn * sw + rec * lift * .25, 2), 0, 0, e])
                    mid.append([t, round(-rec * lift, 2), 0, 0, e])
                    foot.append([t, round(-rec * lift * .6 + max(0, -sn) * -14, 2), 0, 0, e])
                else:
                    up.append([t, round(sn * sw * .9 + rec * lift * .3, 2), 0, 0, e])
                    mid.append([t, round(-rec * lift * .75 - max(0, -sn) * 6, 2), 0, 0, e])
                    low.append([t, round(rec * lift * .8 + max(0, -sn) * 16, 2), 0, 0, e])
                    foot.append([t, round(-rec * lift * .4 - max(0, -sn) * 20, 2), 0, 0, e])
            b[('foreleg_' if fore else 'leg_') + s] = {'rot': up}
            b[('foreshin_' if fore else 'shin_') + s] = {'rot': mid}
            b[('forefoot_' if fore else 'foot_') + s] = {'rot': foot}
            if not fore:
                b['hock_' + s] = {'rot': low}
        w2 = lambda amp, ph=0., base=0.: [[k[0], round(base + amp * math.sin(4 * math.pi * (i / 12 + ph)), 3)] for i, k in enumerate(wave(length, (0, 0, 0), n=12))]
        b['body'] = {'pos': [[t, 0, v, 0, 'smooth'] for t, v in w2(bob)], 'rot': wave(length, (spine, 1.5, 2.2), .1, (pitch, 0, 0), n=12)}
        b['chest'] = {'rot': wave(length, (-spine * 1.3, -2.5, -2.0), .1, n=12)}
        b['neck'] = {'rot': [[t, v, 0, 0, 'smooth'] for t, v in w2(2.5, .1, -pitch * .6)]}
        b['head'] = {'rot': [[t, v, 0, 0, 'smooth'] for t, v in w2(-2.0, .16, -pitch * .4)]}
        for t in (1, 2, 3):
            for k in range(1, 7):
                b[f'tail{t}_{k}'] = {'rot': wave(length, (2.0, 5.0, 0), .1 * t - .08 * k)}
        ev = [[round(((.25 - ph) % 1) * length, 2), 'sound:entity.step'] for ph in ()]
        clip(name, length, b, loop='loop', events=ev or None)
    quad('kitsune/walk', 20, 24, 42, .35, {'leg_l': 0, 'fore_l': .25, 'leg_r': .5, 'fore_r': .75})
    quad('kitsune/run', 10, 46, 62, 1.1, {'leg_l': .06, 'leg_r': 0, 'fore_l': .52, 'fore_r': .44}, pitch=-3, spine=5.5)
    clip('kitsune/attack', 16, {
        'body': {'pos': [[0, 0, 0, 0], [5, 0, -1.4, 2.2, 'out_quad'], [8, 0, .8, -4.0, 'out_expo'], [16, 0, 0, 0, 'inout_sine']],
                 'rot': [[0, 0, 0, 0], [5, 7, 0, 0, 'out_quad'], [8, -8, 0, 0, 'out_expo'], [16, 0, 0, 0, 'inout_sine']]},
        'neck': {'rot': [[0, 0, 0, 0], [5, 22, 0, 0, 'out_quad'], [8, -26, 0, 0, 'out_expo'], [16, 0, 0, 0, 'inout_sine']]},
        'head': {'rot': [[0, 0, 0, 0], [5, -8, 0, 0, 'out_quad'], [8, 18, 0, 6, 'out_expo'], [16, 0, 0, 0, 'inout_sine']]},
        'jaw': {'rot': [[0, 0, 0, 0], [6, -42, 0, 0, 'out_quad'], [8.5, 0, 0, 0, 'in_cubic'], [16, 0, 0, 0]]}}, events=[[8, 'hit']], fade=(1, 4))
    clip('kitsune/hurt', 8, {'body': {'rot': [[0, 0, 0, 0], [2, 6, 0, 7, 'out_quad'], [8, 0, 0, 0, 'inout_sine']]},
                            'neck': {'rot': [[0, 0, 0, 0], [2, 16, 10, 0, 'out_quad'], [8, 0, 0, 0, 'inout_sine']]}}, mask='add', fade=(0, 2))
    clip('kitsune/death', 20, {
        'body': {'pos': [[0, 0, 0, 0], [6, 0, 1.0, 0, 'out_quad'], [13, 0, -7.2, 0, 'in_quad'], [16, 0, -6.6, 0, 'out_quad'], [20, 0, -7.2, 0, 'in_quad']],
                 'rot': [[0, 0, 0, 0], [6, 10, 0, 8, 'out_quad'], [13, 0, 0, 84, 'in_quad'], [20, 0, 0, 86]]},
        'neck': {'rot': [[0, 0, 0, 0], [6, 24, 0, 0, 'out_quad'], [14, -34, 0, 0, 'inout_sine']]}, 'head': {'rot': [[0, 0, 0, 0], [14, 18, 0, 0, 'inout_sine']]},
        **{f'{l}_{s}': {'rot': [[0, 0, 0, 0], [13, a, 0, 0, 'inout_sine']]} for s in 'rl' for l, a in (('foreleg', 26), ('foreshin', -40), ('leg', 20), ('shin', -30), ('hock', 24))}},
        loop='hold', fade=(1, 1))


# ---------------------------------------------------------------- 忍具

def tube(m, bone, r, z0, z1, mat, faces='ewudns'):
    """八角に見える筒（箱2つを45度ずらす代わりに十字に重ねる）"""
    k = r * .62
    m.cube(bone, (-r, -k, z0), (r, k, z1), mat, faces=faces)
    m.cube(bone, (-k, -r, z0), (k, r, z1), mat, faces=faces)


def makimono():
    m = Model('sample/makimono', 128, glow=False)
    m.bone('root', None, (0, 0, 0))

    def brocade(face, w, h, r, size):  # 青海波の錦。長手方向に帯が走る
        img = np.zeros((h, w, 4), np.uint8)
        lit = {'u': 1.0, 'w': .86, 'e': .74, 'd': .5}.get(face, .7)
        along_h = face in 'ud'
        for y in range(h):
            for x in range(w):
                a, b = (y, x) if along_h else (x, y)
                n = h if along_h else w
                t = a / n
                if t < .10 or t > .90:
                    c = KIN[int(np.clip(lit * 5, 0, 5))]
                elif t < .13 or t > .87:
                    c = SHU[int(np.clip(lit * 4, 0, 5))]
                else:
                    cx = (a + (4 if (b // 2) % 2 else 0)) % 8 - 3.5
                    ring = (cx * cx + ((b % 2) * 1.6 + 1) ** 2 * 1.6) ** .5
                    c = AI[int(np.clip((lit * 4.2) + (1.2 if 2.4 < ring < 3.6 or ring < 1.3 else -.6), 0, 5))]
                img[y, x] = (*c, 255)
        return img
    body = Mat(brocade)
    tube(m, 'root', 1.7, -5, 5, body, faces='ewud')

    def spiral(face, w, h, r, size):
        img = np.zeros((h, w, 4), np.uint8)
        for y in range(h):
            for x in range(w):
                d = math.hypot(x + .5 - w / 2, y + .5 - h / 2)
                img[y, x] = (*WASHI[4 if int(d * 1.2) % 2 else 2], 255)
        return img
    tube(m, 'root', 1.62, -5.02, 5.02, Mat(spiral), faces='ns')
    for s in (-1, 1):
        z = sorted((s * 5.0, s * 6.6))
        tube(m, 'root', .75, z[0], z[1], wood(KI), faces='ewudns')
        z = sorted((s * 6.6, s * 7.1))
        tube(m, 'root', 1.0, z[0], z[1], metal(KIN))
    silk = flat(SHU)
    for z in (-.55, .15):
        tube(m, 'root', 1.86, z, z + .42, silk)
    m.cube('root', (1.55, -.7, -.9), (2.35, .7, .7), silk)
    prev = 'root'
    for s in (1, -1):
        prev = 'root'
        for k in range(3):
            y = -.5 - k * 1.7
            b = m.bone(f'himo_{"a" if s > 0 else "b"}{k + 1}', prev, (2.0, y, s * .35), dyn=dict(stiff=.06, damp=.84, grav=.7, drag=.9, limit=[80, 60, 80], wind=1.4))
            if k < 2:
                m.cube(b, (1.85, y - 1.75, s * .35 - .15), (2.15, y, s * .35 + .15), silk)
            else:
                m.cube(b, (1.7, y - .6, s * .35 - .3), (2.3, y, s * .35 + .3), metal(KIN))
                m.cube(b, (1.72, y - 2.4, s * .35 - .28), (2.28, y - .6, s * .35 + .28), cloth(SHU, 1.2))
            prev = b
    m.save()
    write(f'{ASSETS}/nk_models/sample/makimono.display.json', {
        'firstperson_righthand': {'pos': [-1.5, 1.5, 0], 'rot': [62, 30, 0], 'scale': .95},
        'fixed': {'rot': [0, 90, 35], 'scale': .9, 'fit': True}, 'ground': {'rot': [0, 0, 0], 'pos': [0, 2, 0], 'scale': .6, 'fit': True}, 'gui': {'rot': [28, 52, 0], 'scale': 1.0, 'fit': True}})


def kunai():
    m = Model('sample/kunai', 64)
    m.bone('root', None, (0, 0, 0))
    # 刃: 菱形の断面を持つ葉形。面ごとに明暗が変わるよう flat 陰影の板で組む
    prof = [(-2.2, .55, .5), (-3.0, 1.0, .55), (-5.2, 1.9, .5), (-8.5, 1.25, .38), (-12.8, 0.02, .02)]
    img = np.zeros((26, 12, 4), np.uint8)
    for y in range(26):
        for x in range(12):
            t = x / 11
            v = .82 - .5 * abs(t - .15) + (.18 if (x * 2 + y) % 13 < 2 else 0) - .10 * (y / 26)
            if t > .86:
                v = 1.02
            if y > 23:
                v -= .3
            img[y, x] = (*TETSU[int(np.clip(v * 6, 0, 5))], 255)
    for sx in (1, -1):
        for sy in (1, -1):
            v = []
            for z, wx, hy in prof:
                v += [(0, sy * hy, z), (sx * wx, 0, z)]
            q = []
            for i in range(len(prof) - 1):
                a, b, c, d = i * 2, i * 2 + 1, i * 2 + 3, i * 2 + 2
                v0, v1 = 1 - i / 4, 1 - (i + 1) / 4
                uv = [(0, v0), (1, v0), (1, v1), (0, v1)]
                order = (0, 1, 2, 3) if sx * sy > 0 else (3, 2, 1, 0)
                idx = [a, b, c, d]
                q.append(tuple(idx[o] for o in order) + ([uv[o] for o in order],))
            m.mesh('root', v, q, img, two_sided=False)
    m.cube('root', (-.95, -.65, -2.5), (.95, .65, -1.9), metal(KIN))

    def wrap(face, w, h, r, size):  # 斜めに巻いた包帯
        a = np.arange(w)[None, :] + np.arange(h)[:, None] * 2
        v = FACE_LIGHT[face] + np.where(a % 5 == 0, -.32, 0) + np.where(a % 5 == 1, .12, 0) + (smooth_noise(w, h, 3, 3, r) - .5) * .12
        return ramp_image(v, HOTAI)
    tube(m, 'root', .62, -1.9, 3.4, Mat(wrap))
    m.cube('root', (-.75, -.75, 3.3), (.75, .75, 3.9), metal(TETSU))
    for i in range(10):  # 輪
        a = 2 * math.pi * i / 10
        c = (1.25 * math.sin(a), 0, 5.2 + 1.25 * math.cos(a))
        m.cube('root', (c[0] - .42, -.3, c[2] - .26), (c[0] + .42, .3, c[2] + .26), metal(TETSU), rot=(0, math.degrees(a), 0), pivot=c)
    prev = 'root'
    for k in range(4):
        z = 6.4 + k * 1.9
        b = m.bone(f'nuno_{k + 1}', prev, (0, 0, z), dyn=dict(stiff=.05, damp=.86, grav=.55, drag=.9, limit=[85, 60, 60], wind=1.8))
        wd = .75 - .08 * k
        m.cube(b, (-wd, -.05, z - .1), (wd, .05, z + 2.0), cloth(SHU, 2), faces='udns' if k == 3 else 'ud')
        prev = b
    m.save()
    write(f'{ASSETS}/nk_models/sample/kunai.display.json', {'gui': {'rot': [35, 45, 0], 'scale': 1.0, 'fit': True}})


# ---------------------------------------------------------------- 重ね着

def hachigane():
    m = Model('sample/hachigane', 128)
    band = cloth(AI, 3)
    m.bone('head', None, (0, 24, 0))
    r = 4.32
    m.cube('head', (-r, 28.2, -r), (r, 30.4, r), band, faces='nsew')
    m.cube('head', (-2.9, 28.0, -r - .45), (2.9, 30.7, -r - .02), metal(TETSU))

    def mark(face, img):  # 流水に巴を崩した自作の紋
        if face != 'n':
            return img
        return seal(img, TETSU[0], (.30, .12, .70, .88), ['..###...', '.#...#..', '#..#..#.', '#.###.##', '##.###.#', '.#..#..#', '..#...#.', '...###..'])
    m.cube('head', (-2.5, 28.3, -r - .52), (2.5, 30.4, -r - .45), custom(metal(TETSU, .5), mark), faces='n', density=4)
    for x in (-2.6, 2.3):
        for y in (28.15, 30.25):
            m.cube('head', (x, y, -r - .62), (x + .3, y + .3, -r - .4), metal(KIN), faces='newud')
    m.cube('head', (-.9, 28.4, r), (.9, 30.2, r + .7), cloth(AI, 1.5))
    for s, sf in ((1, 'r'), (-1, 'l')):
        prev = 'head'
        for k in range(5):
            y = 29.0 - k * 2.0
            x = s * (.5 + k * .28)
            b = m.bone(f'tail_{k + 1}_{sf}', prev, (x, y, r + .5), rot=(6 if k else 20, 0, s * 4) if k < 2 else None,
                       dyn=dict(stiff=.10 - .01 * k, damp=.86, grav=.45, drag=.9, limit=[75, 40, 50], wind=1.6))
            m.cube(b, (x - .6, y - 2.1, r + .46), (x + .6, y, r + .56), cloth(AI, 2.2, band=SHU if k == 4 else None))
            prev = b
    m.colliders = [{'bone': 'head', 'a': [0, 27, 0], 'b': [0, 27, 0], 'r': 4.6}, {'bone': 'head', 'a': [0, 20, .6], 'b': [0, 23, .6], 'r': 3.2}]
    m.save()


def kote():
    m = Model('sample/kote', 128)
    for s, sf in ((1, 'r'), (-1, 'l')):
        def box(x0, x1):
            return sorted((s * x0, s * x1))
        m.bone(f'arm_{sf}', None, (s * 5, 22, 0))
        for k in range(3):  # 袖の小札
            a, b = box(4.6 + k * .1, 8.75 + k * .22)
            y = 23.6 - k * 1.5
            m.cube(f'arm_{sf}', (a, y - 1.7, -2.5 - k * .1), (b, y, 2.5 + k * .1), flat(SUMI if k % 2 == 0 else hexs(*[0x141826, 0x1F2A44, 0x2D3E60, 0x42587E, 0x5F78A0])), faces='nsewu', rot=(0, 0, -s * (4 + k * 3)), pivot=(s * 5, y, 0))
            m.cube(f'arm_{sf}', (a, y - 1.7, -2.56 - k * .1), (b, y - 1.35, 2.56 + k * .1), metal(KIN), faces='nsewd', rot=(0, 0, -s * (4 + k * 3)), pivot=(s * 5, y, 0))
        m.bone(f'forearm_{sf}', f'arm_{sf}', (s * 6, 18, 0))
        a, b = box(3.85, 8.15)
        m.cube(f'forearm_{sf}', (a, 13.4, -2.15), (b, 18, 2.15), cloth(HOTAI, 3), faces='nsew')
        a, b = box(7.6, 8.7)
        m.cube(f'forearm_{sf}', (a, 13.9, -1.6), (b, 17.6, 1.6), metal(TETSU, .5))
        for z in (-1.1, 0.1, 1.2):
            m.cube(f'forearm_{sf}', (a, 14.1, z - .25), ((b + .25) if s > 0 else b, 17.4, z + .25), metal(TETSU, .6)) if s > 0 else m.cube(f'forearm_{sf}', (a - .25, 14.1, z - .25), (b, 17.4, z + .25), metal(TETSU, .6))
        for y in (14.3, 16.6):
            a2, b2 = box(3.75, 8.25)
            m.cube(f'forearm_{sf}', (a2, y, -2.25), (b2, y + .6, 2.25), flat(KAWA), faces='nsewud')
    m.save()


# ---------------------------------------------------------------- 人型

def ningyo():
    m = Model('sample/ningyo', 256, glow=False)
    gray = hexs(0x3C3A44, 0x5E5C66, 0x86848C, 0xACAAAE, 0xD0CECE, 0xF0EEEA)
    skin = hexs(0x7A4038, 0xA8644C, 0xD0906C, 0xE8B48C, 0xF6D0AA, 0xFFE6C8)
    robe, robe2 = cloth(gray, 3.5, tint='cloth'), cloth(gray, 3, tint='cloth2')
    sk = flat(skin, .06)
    hair_m = fur(gray, stroke=6)
    hair_m.tint = 'hair'
    wrap = Mat(lambda f, w, h, r, s: ramp_image(edges(FACE_LIGHT[f] + np.where((np.arange(h)[:, None] * 1 + np.arange(w)[None, :] // 3) % 3 == 0, -.25, .06)), HOTAI))
    B = lambda *a, **k: m.bone(*a, **k)
    B('root', None, (0, 0, 0))
    B('hips', 'root', (0, 12, 0))
    m.cube('hips', (-4.1, 10.6, -2.1), (4.1, 13, 2.1), robe)
    m.cube('hips', (-4.35, 12.2, -2.35), (4.35, 14.0, 2.35), robe2)
    m.cube('hips', (-1.0, 12.0, -2.8), (1.0, 14.2, -2.3), flat(SHU))
    for s, sf in ((1, 'r'), (-1, 'l')):
        for z, fb in ((-2.2, 'f'), (2.2, 'b')):
            a, b = sorted((s * .2, s * 4.2))
            k = B(f'suso_{fb}_{sf}', 'hips', (s * 2.2, 12.4, z), dyn=dict(stiff=.3, damp=.78, grav=.5, drag=.7, limit=[60, 10, 25]))
            m.cube(k, (a, 7.4, z - .15), (b, 12.4, z + .15), robe)
    B('torso', 'hips', (0, 12, 0))
    m.cube('torso', (-3.95, 13.2, -1.95), (3.95, 18.4, 1.95), robe, faces='nsew')
    B('chest', 'torso', (0, 18, 0))
    m.cube('chest', (-4.1, 17.8, -2.1), (4.1, 24, 2.1), robe)

    def lapel(face, img):
        h, w = img.shape[:2]
        for y in range(h):
            for x in range(w):
                u = (x + .5) / w - .5
                v = y / h
                if abs(u) < .16 * (1 - v):
                    img[y, x, :3] = gray[0]
                elif abs(abs(u) - .16 * (1 - v)) < .06:
                    img[y, x, :3] = gray[1]
        return img
    m.cube('chest', (-3.4, 18.2, -2.3), (3.4, 23.9, -2.1), custom(robe, lapel), faces='newud')
    B('head', 'chest', (0, 24, 0))

    def face(fc, img):
        if fc != 'n':
            return img
        h, w = img.shape[:2]
        for sx in (-1, 1):
            cx = w // 2 + sx * (w * 7 // 32)
            for y in range(-3, 3):
                for x in range(-3, 3):
                    px, py = cx + x, h * 17 // 32 + y
                    if y == -3 or (y == -2 and x * sx > 0):
                        img[py, px, :3] = (34, 20, 30)
                    elif -2 <= y <= 1:
                        img[py, px, :3] = (250, 246, 240)
                        if -2 <= x <= 0:
                            img[py, px, :3] = (150, 40, 34) if y > -1 else (84, 18, 26)
            img[h * 17 // 32 - 1, cx - 1, :3] = (255, 255, 255)
        img[h * 24 // 32:, :, :3] = np.where(((np.arange(w)[None, :] + np.arange(h - h * 24 // 32)[:, None]) % 5 == 0)[..., None], SUMI[1], SUMI[2])
        img[h * 24 // 32, :, :3] = SUMI[4]
        return img
    m.cube('head', (-4, 24, -4), (4, 32, 4), sk, faces='sewd', density=2)
    m.cube('head', (-4, 24, -4), (4, 32, 4), custom(sk, face), faces='n', density=4)
    m.cube('head', (-4.25, 29.6, -4.25), (4.25, 32.3, 4.25), hair_m)
    m.cube('head', (-4.25, 25, 0.5), (4.25, 29.6, 4.25), hair_m, faces='sewd')
    m.cube('head', (-4.2, 24, -4.2), (4.2, 25.9, 2), flat(SUMI), faces='ewd')
    for s in (1, -1):
        a, b = sorted((s * 3.7, s * 4.35))
        m.cube('head', (a, 26.6, -3.9), (b, 30, -2.4), hair_m)
        m.cube('head', (a, 27.6, -2.4), (b, 30, 0.8), hair_m)
        a, b = sorted((s * 3.9, s * 4.6))
        m.cube('head', (a, 26.6, -.7), (b, 28.4, .6), sk)
    for i, (x, l, rz) in enumerate(((3.2, 2.6, 10), (1.6, 1.8, 6), (0, 2.2, -4), (-1.7, 1.7, -6), (-3.3, 2.7, -12))):
        m.cube('head', (x - .9, 30.2 - l, -4.7), (x + .9, 31, -4.2), hair_m, rot=(0, 0, rz), pivot=(x, 31, -4.4))
    for i, (x, y, rx, rz, l) in enumerate(((0, 32, 38, 0, 4.5), (2.4, 31.6, 50, 24, 4), (-2.4, 31.6, 50, -24, 4), (0, 30, 74, 0, 4.2), (3, 29, 80, 26, 3.6), (-3, 29, 80, -26, 3.6))):
        b = B(f'hair_{i + 1}', 'head', (x, y, 2.2), rot=(rx, 0, -rz), dyn=dict(stiff=.5, damp=.72, grav=.25, drag=.6, limit=[35, 20, 35]))
        m.cube(b, (x - 1.4, y - .3, .9), (x + 1.4, y + l * .55, 3.3), hair_m)
        m.cube(b, (x - .8, y + l * .55, 1.4), (x + .8, y + l, 2.8), hair_m)
    # 襟巻き
    m.cube('chest', (-3.4, 23.2, -3.2), (3.4, 25.2, 3.0), robe2)
    prev = 'chest'
    for k in range(6):
        y, z = 24.4, 2.8 + k * 2.4
        b = B(f'scarf_{k + 1}', prev, (2.0, y, z), rot=(28, -14, 0) if k == 0 else (4, 0, 0), dyn=dict(stiff=.07, damp=.87, grav=.35, drag=.92, limit=[70, 55, 40], wind=2.2))
        m.cube(b, (.7, y - .15, z - .2), (3.3, y + .15, z + 2.5), robe2)
        prev = b
    for s, sf in ((1, 'r'), (-1, 'l')):
        def box(x0, x1):
            return sorted((s * x0, s * x1))
        arm = B(f'arm_{sf}', 'chest', (s * 5, 22, 0))
        a, b = box(4.0, 8.05)
        m.cube(arm, (a, 17.8, -2.05), (b, 24.05, 2.05), robe)
        fore = B(f'forearm_{sf}', arm, (s * 6, 18, 0))
        a, b = box(4.25, 7.75)
        m.cube(fore, (a, 14.9, -1.75), (b, 18.3, 1.75), wrap)
        a, b = box(7.4, 8.2)
        m.cube(fore, (a, 15.2, -1.3), (b, 17.8, 1.3), metal(TETSU))
        hand = B(f'hand_{sf}', fore, (s * 6, 15, 0))
        a, b = box(5.45, 6.55)
        m.cube(hand, (a, 13.2, -1.35), (b, 15.1, 1.35), cloth(SUMI, 2))
        for f, (nm, z, l) in enumerate((('index', -1.0, 1.9), ('middle', -.33, 2.1), ('ring', .33, 1.95), ('pinky', 1.0, 1.6))):
            prev, y = hand, 13.2
            for j in range(3):
                seg = l * (.42, .32, .26)[j]
                b = B(f'{nm}_{j + 1}_{sf}', prev, (s * 6, y, z))
                a, c = box(5.7, 6.3)
                m.cube(b, (a, y - seg - .05, z - .3), (c, y + .03, z + .3), sk)
                prev, y = b, y - seg
        t1 = B(f'thumb_1_{sf}', hand, (s * 5.9, 14.5, -1.2), rot=(42, 0, 0))
        a, c = box(5.55, 6.25)
        m.cube(t1, (a, 13.4, -1.55), (c, 14.6, -.85), sk)
        t2 = B(f'thumb_2_{sf}', t1, (s * 5.9, 13.4, -1.2))
        m.cube(t2, (a, 12.4, -1.5), (c, 13.45, -.9), sk)
        B(f'item_{sf}', hand, (s * 6, 13.2, 0))
        leg = B(f'leg_{sf}', 'hips', (s * 1.9, 12, 0))
        a, b = box(-.05, 3.95)
        m.cube(leg, (a, 5.8, -2), (b, 12, 2), robe, faces='nsew')
        shin = B(f'shin_{sf}', leg, (s * 1.9, 6, 0))
        a, b = box(.2, 3.7)
        m.cube(shin, (a, 1, -1.75), (b, 6.3, 1.75), wrap)
        m.cube(shin, (a, 5.0, -1.95), (b, 6.0, 1.95), robe2, faces='nsewud')
        foot = B(f'foot_{sf}', shin, (s * 1.9, 1.2, 0))
        m.cube(foot, (a, 0, -2.6), (b, 1.6, 1.9), cloth(SUMI, 2))
    m.colliders = [{'bone': 'chest', 'a': [-2.4, 21, 0], 'b': [2.4, 21, 0], 'r': 3.0}, {'bone': 'hips', 'a': [-1.6, 13, 0], 'b': [1.6, 13, 0], 'r': 2.9},
                   {'bone': 'leg_r', 'a': [2, 11.5, 0], 'b': [2, 6, 0], 'r': 2.2}, {'bone': 'leg_l', 'a': [-2, 11.5, 0], 'b': [-2, 6, 0], 'r': 2.2}]
    m.save()


ALL = dict(orient=orient, kitsune=kitsune, chouchin=chouchin, makimono=makimono, kunai=kunai, hachigane=hachigane, kote=kote, ningyo=ningyo)
if __name__ == '__main__':
    for name in sys.argv[1:] or ALL:
        ALL[name]()
