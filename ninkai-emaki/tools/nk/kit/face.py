"""顔の絵。頭の正面を1辺32画素（4倍密度）で描く。絵の左 = 本人の右側。"""
import numpy as np

from ..paint import L, PALETTE, ramp, shades

# 目の文字絵（絵の左側の目。右側は左右反転して使う。左端が目尻）
#  K=上まつげ k=淡い輪郭 W=白目 w=影の落ちた白目 D=虹彩の縁 I=虹彩 i=虹彩の明部 P=瞳 H=光 h=小さな光 s=二重・影 r=赤み
EYES = {
    'brave': ['.sssss..', 'KKKKKKK.', 'KKDDDDwK', '.wDHPIw.', '.WDPPiW.', '.WDIiiW.', '..kkkk..'],
    'keen': ['..sssss.', 'KKKKKKKs', '.KKDDDwK', '..wHPIw.', '..WDIiW.', '...kkk..'],
    'soft': ['..KKKKK.', '.KKKKKKK', 'K.DDDDDK', 'K.DHHPIw', '.WDHPPIW', '.WDPPIiW', '..DIihi.', '...kkkk.'],
    'glam': ['K..sss..', '.KKKKKK.', 'KKKKKKKK', 'k.wDHPDw', '..WDPPIW', '..wDIiiw', '...kkkk.'],
    'round': ['..KKKK..', '.KKKKKK.', '.KDDDDK.', 'KDHHPPDK', 'WDHHPPIW', 'WDPPPIIW', 'WDPIIiiW', '.DIiihi.', '..kkkk..'],
    'stern': ['sss.....', 'KKKKss..', '.KKKKKKK', '..wDPDwk', '..WDIDW.', '...kkkk.'],
    'sanpaku': ['KK......', 'sKKKKK..', '..WWWKKK', '..WDPDWk', '..WWIWW.', '...kkkk.', '..ssss..'],
    'closed': ['........', 'K......K', '.KK..KK.', '...KKk..', '........'],
    'smile': ['..KKKK..', '.KK..KK.', 'KK....KK', '........', '.r.r.r..'],
    'old': ['.sssss..', 'KKKKKKs.', '.KwDPwKK', '..kDIk..', '...ss...', '.sssss..'],
    'tired': ['..ssss..', '.KKKKKK.', 'KKDDDDKK', '.wDPIIw.', '..kkkk..', '........', '..ssss..'],
    'fierce': ['K.......', 'KKK.....', '.KKKKK..', '..WDKKKK', '..WDPDWk', '...WIWk.', '....kk..'],
}
BROWS = {
    'brave': ['BB......', 'BBBBB...', '..BBBBB.'], 'flat': ['.BBBBBB.', '.BBBBBB.'], 'thin': ['.BBBB...', '.....BB.'], 'worry': ['.....BB.', '..BBBB..', '.BB.....'],
    'angry': ['BB......', 'BBBB....', '.BBBBBB.', '...BBBBB'], 'thick': ['.BBBB...', 'BBBBBBB.', 'BBBBBBBB', '.....BB.'], 'dot': ['...BB...', '..BBBB..', '...BB...'],
    'old': ['..BBBB..', 'BBBBBBB.', 'BB.BBBBB', 'B..B..BB'], 'arch': ['..BBBB..', '.B....BB'], 'none': [],
}
MOUTHS = {
    'line': ['MMMMMM'], 'smirk': ['......M', '.MMMMM.'], 'firm': ['.MMMMMM.', '..ssss..'], 'smile': ['M......M', '.MMMMMM.'], 'open': ['MMMMMM', 'MTTTTM', '.RRRR.'],
    'frown': ['.MMMMMM.', 'M......M'], 'lips': ['.ll.ll.', 'MMMMMMM', '.lllll.'], 'grin': ['M........M', 'MTTTTTTTTM', '.MTTTTTTM.', '..MMMMMM..'], 'small': ['MMM'],
    'old': ['.MMMMMMM.', 's.sssss.s'], 'grit': ['MMMMMMMM', 'MTMTTMTM', 'MMMMMMMM'],
}
# 目, 眉, 口, 目の高さ, 飾り
FACES = {
    'yuu': dict(eye='brave', brow='brave', mouth='smirk'),
    'rin': dict(eye='glam', brow='thin', mouth='lips'),
    'musume': dict(eye='soft', brow='arch', mouth='small', blush=1),
    'ko': dict(eye='round', brow='worry', mouth='smile', blush=1, y=17),
    'oji': dict(eye='tired', brow='thick', mouth='firm', stubble=1, wrinkle=.6),
    'jii': dict(eye='old', brow='old', mouth='old', wrinkle=1.0),
    'baa': dict(eye='smile', brow='arch', mouth='old', wrinkle=.9),
    'kizu': dict(eye='stern', brow='angry', mouth='firm', scar=1),
    'san': dict(eye='sanpaku', brow='none', mouth='frown', shade=1),
    'bou': dict(eye='closed', brow='flat', mouth='line'),
    'kabuki': dict(eye='fierce', brow='angry', mouth='grit', paint='kuma'),
    'warai': dict(eye='smile', brow='arch', mouth='grin'),
    'kage': dict(eye='keen', brow='brave', mouth='line'),
    'oni': dict(eye='fierce', brow='thick', mouth='grit', shade=1, scar=2),
}


def _put(c, rows, ox, oy, col, flip=False):
    W = max((len(r) for r in rows), default=0)
    for j, r in enumerate(rows):
        for i, ch in enumerate(r):
            if ch in '. ' or ch not in col:
                continue
            x = ox + (W - 1 - i if flip else i)
            y = oy + j
            if 0 <= x < c.w and 0 <= y < c.h:
                m = np.zeros((c.h, c.w), bool)
                m[y, x] = True
                v = col[ch]
                if isinstance(v, float):
                    c.tone[m] += v
                else:
                    c.put(v, m)


def _shift(rows):
    return rows


def face_paint(kind='yuu', eye='kohaku', brow='sumi', skin='hada', gap=8, glow_eyes=None, eye_l=None, patch=False, **over):
    """顔を描く層。over で FACES の項目を差し替えられる（mouth='grin' など）。glow_eyes=色 で虹彩が光る。"""
    f = dict(FACES[kind], **over)

    def fn(c):
        if c.face != 'n' or c.w < 30:
            return
        cx = c.w // 2
        sk = ramp(skin)
        er, el = ramp(eye), ramp(eye_l or eye)
        ink = '#1c141a'
        ey = f.get('y', 16)
        e = EYES[f['eye']]
        ew = 8

        def cols(r):
            t = r.table
            hx = lambda v: '#%02x%02x%02x' % tuple(int(round(q * 255)) for q in v)
            sh = hx(sk.table[2])
            return {'K': ink, 'k': hx(sk.table[1]), 'W': '#f4f2ee', 'w': '#b9b8c8', 'D': hx(t[1]), 'I': hx(t[5]), 'i': hx(t[8]), 'P': hx(t[0] * .55), 'H': '#ffffff',
                    'h': hx(t[10]), 's': sh, 'r': '#d8766a'}
        # 眼窩と頬の陰影
        X, Y = c.ix + .5 - cx, c.iy + .5
        socket = np.exp(-(((np.abs(X) - 7) / 5.0) ** 2 + ((Y - ey - 1) / 3.2) ** 2))
        c.tone -= socket * (.16 if f.get('shade') else .07)
        c.tone -= np.clip((Y - 27) / 5, 0, 1) * .09
        c.tone -= np.clip((np.abs(X) - 12) / 4, 0, 1) * .08
        c.tone += np.exp(-((X / 3) ** 2 + ((Y - 12) / 6) ** 2)) * .05
        w = f.get('wrinkle', 0)
        if w:
            for yy, hw in ((8, 8), (10, 9), (12, 6)):
                m = (c.iy == yy) & (np.abs(X) < hw * w + 1) & ((c.ix + yy) % 9 != 0)
                c.tone[m] -= .16 * w
            for s in (-1, 1):
                for k in range(6):
                    m = (c.iy == 21 + k) & (c.ix == int(cx + s * (5 + k * .55) - (s < 0)))
                    c.tone[m] -= .18 * w
                m = (c.iy == ey + 7) & (np.abs(X * s - 7.5) < 3)
                c.tone[m] -= .14 * w
        if f.get('stubble'):
            m = (Y > 24) & ((c.ix + c.iy) % 2 == 0) & ((np.abs(X) > 5) | (Y > 28) | (Y < 25.5))
            c.tone[m] -= .13
        if f.get('blush'):
            m = (np.abs(np.abs(X) - 9) < 2.6) & (np.abs(Y - ey - 8.5) < 1.1)
            c.fill((0xB06050, 0xF0A088, 0xFFD0BC), m)
        # 鼻
        c.tone[(c.iy == 23) & (c.ix == cx)] -= .22
        c.tone[(c.iy == 24) & (np.abs(X) < 1.2)] -= .16
        c.tone[(c.iy >= 19) & (c.iy < 23) & (c.ix == cx - 1)] += .05
        if f.get('paint') == 'kuma':          # 隈取
            red = lambda m: c.fill('shu', m, .5)
            for s in (-1, 1):
                sx = X * s
                red((np.abs(Y - (ey + 6.5 + (sx - 8) * .35)) < 1.1) & (sx > 2.5) & (sx < 14))
                red((np.abs(Y - (ey - 6 - (sx - 5) * .75)) < 1.0) & (sx > 2.5) & (sx < 13))
                red((np.abs(sx - 9 - (Y - 26) * .5) < 1.0) & (Y > 25))
        elif f.get('paint') == 'line':        # 目の下の一筋
            for s in (-1, 1):
                c.fill(f.get('paintc', 'shu'), (np.abs(X * s - 7) < 1) & (Y > ey + 7) & (Y < ey + 12 - 0), .5)
        elif f.get('paint') == 'bar':         # 頬から鼻へ渡る帯
            c.fill(f.get('paintc', 'shu'), (np.abs(Y - ey - 8) < 1.1) & (np.abs(X) < 14), .5)
        # 目
        gx = gap // 2 - 1
        ox_r, ox_l = cx - gx - ew, cx + gx
        if not patch:
            _put(c, e, ox_r, ey - 1, cols(er))
        _put(c, e, ox_l, ey - 1, cols(el), flip=True)
        if glow_eyes:
            from ..paint import rgb
            for ox, fl in ((ox_r, False), (ox_l, True)):
                for j, r in enumerate(e):
                    for i, ch in enumerate(r):
                        if ch in 'DIiHhP':
                            x = ox + (ew - 1 - i if fl else i)
                            c.glow[ey - 1 + j, x] = rgb(glow_eyes) * (1 if ch in 'IiHh' else .55)
                            c.ga[ey - 1 + j, x] = .95 if ch in 'IiHh' else .6
        # 眉
        b = BROWS[f['brow']]
        if b:
            r = ramp(brow)
            hx = '#%02x%02x%02x' % tuple(int(round(q * 255)) for q in r.table[3])
            by = ey - 1 - len(b) - (1 if f['eye'] not in ('round', 'soft') else 1)
            _put(c, b, ox_r, by, {'B': hx})
            _put(c, b, ox_l, by, {'B': hx}, flip=True)
        # 口
        t = sk.table
        hx = lambda v: '#%02x%02x%02x' % tuple(int(round(q * 255)) for q in v)
        mo = MOUTHS[f['mouth']]
        _put(c, mo, cx - max(map(len, mo)) // 2, 27, {'M': hx(t[0] * .75), 's': hx(t[2]), 'T': '#efe9dc', 'R': '#a03a34', 'l': '#c4605a'})
        # 傷
        if f.get('scar'):
            for k in range(11):
                x, y = ox_r + 5 - int(k * .3), ey - 6 + k
                if ey - 1 <= y <= ey + 4 and f['scar'] == 1 and False:
                    continue
                m = (c.iy == y) & (c.ix == x)
                c.put(hx(t[1]), m)
                m = (c.iy == y) & (c.ix == x + 1)
                if y < ey - 1 or y > ey + 4:
                    c.put(hx(t[9]), m)
            if f['scar'] == 2:
                for k in range(7):
                    c.put(hx(t[1]), (c.iy == 25 + k // 3) & (c.ix == cx + 5 + k))
    return L(fn)
