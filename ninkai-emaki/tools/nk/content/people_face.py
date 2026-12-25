"""素体と顔。顔は1辺16画素（1px あたり2テクセル）の文字絵を、頭の正面へ判子のように押して作る。

判子は「色の番号・明るさ」で書いてあり、下見（この下の stamp_all）とゲーム（LookBaker）が同じ表 nk_people/faces.json で押す。
絵の左 = 本人の右側。目と眉は左側の目だけ描き、右側は鏡写し。左端が目尻。
"""
import json
import os

import numpy as np

from .. import paint as P
from ..paint import *
from .people import DELTA, META, SLOT_ID, flat_id, part

# ---- 文字の意味: (色の番号, 明るさ)。番号 DELTA は「下の明るさに足す」 -----------------------
INK = flat_id('1C1419')
LEGEND = {
    'K': (INK, .5),                                   # まつげ・黒
    'W': (flat_id('F6F4F0'), .5), 'w': (flat_id('BDBCCB'), .5),    # 白目・影の白目
    'D': (SLOT_ID['eye'], .22), 'I': (SLOT_ID['eye'], .58), 'i': (SLOT_ID['eye'], .92), 'H': (flat_id('FFFFFF'), .5),
    'P': (flat_id('120E14'), .5),
    'B': (SLOT_ID['beard'], .40), 'b': (SLOT_ID['beard'], .58),    # 眉
    's': (DELTA, -.20), 't': (DELTA, -.10), 'o': (DELTA, .12), 'x': (DELTA, -.30), 'q': (DELTA, -.055),
    'M': (SLOT_ID['skin'], .04), 'm': (SLOT_ID['skin'], .13), 'T': (flat_id('EFE9DC'), .5), 'R': (flat_id('8E2F2C'), .5), 'l': (flat_id('C05A54'), .5), 'L': (flat_id('A83440'), .5),
    'u': (flat_id('E08C78'), .5), 'p': (SLOT_ID['paint'], .50), 'j': (SLOT_ID['paint'], .28), 'g': (flat_id('5A463C'), .5), 'c': (SLOT_ID['wrap'], .55), 'C': (SLOT_ID['wrap'], .34),
}

# (行, 目の上端の段)。幅5・左端が目尻。左の目は x=2..6 に置く
EYES = {
    'brave': (['KKKKs', '.WHDw', '.WDIw', '..ss.'], 7),
    'cool': (['sssss', 'KKKKK', '.WDIw', '..st.'], 7),
    'keen': (['Ks...', 'KKKKs', '.WHDK', '..DIw', '..st.'], 6),
    'soft': (['.KKKK', 'KKHDw', '.WDIw', '.WIiw', '..tt.'], 7),
    'doe': (['.KKK.', 'KDHDK', 'KWDDw', '.WIiw'], 7),
    'glam': (['K.ss.', 'KKKKK', '.KHDw', '.wDIw', '..ss.'], 6),
    'round': (['.KKK.', 'KHDDK', 'WDDIW', 'WIiIW'], 7),
    'bean': (['.....', '.KH..', '.KK..', '.KK..'], 7),
    'stern': (['sss..', 'KKKKs', '.wDPK', '..Is.'], 7),
    'sanpaku': (['KKK..', '.sKKK', '.WPIW', '.wWWw', '..ss.'], 7),
    'fierce': (['K....', 'KKKs.', '.WKKK', '.WIPK', '..ss.'], 6),
    'narrow': (['.....', '.sss.', 'KKKKK', '..DI.'], 7),
    'smile': (['.....', '.KKK.', 'K...K', '.....'], 7),
    'old': (['.sss.', 'tKKKs', '.wDIt', '.sss.'], 7),
    'tired': (['sssss', 'sKKKK', '.WDIw', '.tsst'], 7),
    'closed': (['.....', '.....', 'K...K', '.KKK.'], 7),
    'gyoro': (['KKKKK', 'WWWWW', 'WWPIW', '.wWw.', '..ss.'], 7),
    'sharp': (['KKK..', '..KKK', '.WHDK', '..DIs'], 7),
}
BLINK = {'bean': (['.....', '.....', 'KKK..'], 7), 'smile': (['.....', '.KKK.', 'K...K'], 7), 'closed': (['.....', '.....', 'K...K', '.KKK.'], 7),
         'old': (['.sss.', 'ttttt', 'KKKKt', '.sss.'], 7), '*': (['.....', '.ttt.', 'KKKKK', '.sss.'], 7), 'soft': (['.....', '.....', 'K...K', 'KKKK.'], 7),
         'doe': (['.....', '.....', 'K..KK', 'KKKK.'], 7), 'glam': (['K....', 'Ktts.', 'KKKKK', '.sss.'], 7)}
HURT = (['.....', 'KKs..', '..KKK', 'KK...'], 7)
BROWS = {   # 幅6。x=1..6
    'brave': ['BBBb..', '..BBBB'], 'flat': ['.BBBB.'], 'thin': ['.bbb..', 'b...b.'], 'worry': ['...bB.', '.BBb..', 'b.....'],
    'angry': ['BB....', '.BBBb.', '...BBB'], 'thick': ['.BBBB.', 'BBBBBB'], 'dot': ['..BB..', '..bb..'], 'old': ['.bBBb.', 'BBbbBB', 'b.....'],
    'arch': ['..BBb.', '.B..b.'], 'short': ['.BBB..'], 'cut': ['BB.BB.', '...bBB'], 'wild': ['BbB...', '.BBBBb'], 'none': [],
}
ANGRY_BROW = {'none': ['ss....', '.sss..', '...ss.'], 'dot': ['.BB...', '..BB..'], 'thin': ['bb....', '.bbb..', '...bb.'], 'arch': ['bB....', '.bBB..', '...Bb.'],
              'flat': ['BB....', '.BBB..', '...BB.'], 'short': ['.B....', '.BBB..', '...B..'], '*': ['BB....', '.BBB..', '..BBBB']}
MOUTHS = {  # 中央寄せ。13段目から
    'line': ['MMMM'], 'smirk': ['.....m', '.MMMM.'], 'firm': ['MMMMM', '.sss.'], 'smile': ['m....m', '.MMMM.'], 'open': ['MMMM', 'MRRM', '.mm.'],
    'frown': ['.MMMM.', 'm....m'], 'lips': ['.LL.', 'LMML', '.ll.'], 'lips2': ['.ll.', 'mMMm', '.ll.'], 'grin': ['m....m', 'MTTTTM', '.MMMM.'], 'small': ['MM'],
    'old': ['.MMMM.', 's.ss.s'], 'grit': ['MMMMMM', 'MTMTMM', 'MMMMMM'], 'cat': ['m.MM.m', '.M..M.'], 'fang': ['MMMMMM', '.T..T.'], 'pout': ['mMMm', '.ss.'],
}
ANGRY_MOUTH = ['.MMMM.', 'MTMTTM', '.mMMm.']
HURT_MOUTH = ['MMMMM', 'MTTTM', 'MRRRM', '.MMM.']


def _m(*rows):
    """(段, 文字列) の並び → 16x16"""
    g = ['.' * 16 for _ in range(16)]
    for y, r in rows:
        g[y] = (r + '.' * 16)[:16]
    return g


MARKS = {
    #                                   0123456789012345
    'scar_brow': _m((5, '....x...........'), (6, '....xo..........'), (10, '....xo..........'), (11, '....x...........'), (12, '...xo...........')),
    'scar_cheek': _m((10, '...........x....'), (11, '..........xo....'), (12, '.........xo.....'), (13, '.........x......')),
    'scar_cross': _m((10, '.x.x............'), (11, '..x.............'), (12, '.x.x............')),
    'scar_nose': _m((9, '.......xx.......'), (10, '....xxxooxxx....'), (11, '....o......o....')),
    'scar_mouth': _m((11, '.....x..........'), (12, '.....xo.........'), (13, '......x.........'), (14, '......xo........')),
    'burn': _m((5, '.........qttq...'), (6, '........tstxst..'), (7, '.........stsxst.'), (10, '.........tstsxs.'), (11, '........qtxtstt.'), (12, '.........tstst..'), (13, '..........qtq...')),
    'stubble': _m((11, 'q.............q.'), (12, 'tq............qt'), (13, 'ttq.q......q.qtt'), (14, 'ttttqtqttqtqttt.'), (15, '.tqttttttttttqt.')),
    'shadow': _m((12, 'qq............qq'), (13, 'qqqq........qqqq'), (14, 'qqqqqqqqqqqqqqqq'), (15, 'tqtqtqtqtqtqtqtq')),
    'wrinkle': _m((3, '....qttttttq....'), (5, '.....qttttq.....'), (11, '.....t....t.....'), (12, '....t......t....'), (13, '...t........t...')),
    'wrinkle_deep': _m((2, '...qssssssssq...'), (4, '....tssssst.....'), (6, '.......ss.......'), (11, '.s...s....s...s.'), (12, '..s.s......s.s..'), (13, '...ss......ss...'), (14, '....t......t....')),
    'cheekbone': _m((11, 'tq.qo......oq.qt'), (12, 'stq..........qts'), (13, 'sstq........qtss'), (14, 'ssttq......qttss')),
    'blush': _m((11, '.uuu........uuu.')),
    'blush_nose': _m((10, '......uuuu......'), (11, '..uu.u....u.uu..')),
    'freckles': _m((10, '.......t........'), (11, '..t.t......t.t..'), (12, '...t.t....t.t...')),
    'mole_eye': _m((11, '...........K....')),
    'mole_mouth': _m((12, '....K...........')),
    'bags': _m((11, '..sss......sss..'), (12, '...t........t...')),
    'mud': _m((3, '.........gg.....'), (10, 'g...............'), (11, '.gg.........g...'), (12, '..g........ggg..'), (14, '............g...')),
    'paint_tear': _m((11, '...pp......pp...'), (12, '...pp......pp...'), (13, '...jp......pj...'), (14, '....j......j....')),
    'paint_bar': _m((10, '.......pp.......'), (11, 'pppppppppppppppp'), (12, 'jj.jjjj..jjjj.jj')),
    'paint_fang': _m((10, 'pp............pp'), (11, 'pppp........pppp'), (12, '.pppj......jppp.'), (13, '...j........j...')),
    'paint_kuma': _m((2, '......p..p......'), (3, '.....pp..pp.....'), (4, 'pp...p....p...pp'), (5, '.ppp........ppp.'), (10, 'pp............pp'), (11, '.pppp......pppp.'), (12, 'j..ppp....ppp..j'), (13, 'jj..............'), (14, '.jp..........pj.')),
    'paint_brow': _m((2, '.......pp.......'), (3, '......pppp......'), (4, '......pppp......'), (5, '.......jj.......')),
    'paint_dots': _m((11, '..p.p......p.p..'), (13, '...p........p...')),
    'paint_chin': _m((14, '.....pppppp.....'), (15, '......pppp......')),
    'paint_whisker': _m((10, 'ppp..........ppp'), (12, 'jpp..........ppj'), (14, 'pp............pp')),
    'paint_lid': _m((6, 'pp............pp'), (7, 'p..............p'), (10, '..ppp......ppp..')),
    'paint_half': _m((5, '........pppppppp'), (6, '........pppppppp'), (10, '........pppppppp'), (11, '........ppppppp.'), (12, '.........jpppj..')),
    'soot': _m((8, 'gg............gg'), (12, 'tt.............t'), (13, 'ttt...........tt')),
    'goatee': _m((14, '......bBBb......'), (15, '.....BBBBBB.....')),
    'mustache': _m((12, '....BBBbbBBB....'), (13, '....B......B....')),
    'beard': _m((10, 'B..............B'), (11, 'Bb............bB'), (12, 'BBb.bBBBBBBb.bBB'), (13, 'BBBbB......BbBBB'), (14, 'BBBBBBbBBbBBBBBB'), (15, 'BBbBBBBBBBBBBbBB')),
    'jaw': _m((9, 'B..............B'), (10, 'Bb............bB'), (11, 'BB............BB'), (12, 'BBb..........bBB'), (13, 'bBBb........bBBb'), (14, '.BBBBbbbbbbBBBB.'), (15, 'bBBBBBBBBBBBBBBb')),
    'forehead_mark': _m((1, '.....p....p.....'), (2, '......p..p......'), (3, '.......pp.......'), (4, '.......pp.......'), (5, '.......jj.......')),
    'white_face': _m(*[(y, 'o' * 16) for y in range(16)]),
}
TALL = ('soft', 'doe', 'round', 'glam', 'gyoro')
MOODS = ('normal', 'blink', 'angry', 'hurt')


def layers(face, mood):
    """その表情で押す判子の列 [(行, x, y, 左右反転)]"""
    out = [(MARKS[m], 0, 0, False) for m in face.get('marks', [])]
    eye, brow, mouth = face.get('eye', 'brave'), face.get('brow', 'flat'), face.get('mouth', 'line')
    dx, dy = face.get('place', (0, 0))      # 目の離れ（0/1）と高さ（-1..1）
    rows, y = EYES[eye]
    if mood == 'blink':
        rows, y = BLINK.get(eye, BLINK['*'])
    elif mood == 'hurt':
        rows, y = HURT
    out += [(rows, 2 - dx, y + dy, False), (rows, 9 + dx, y + dy, True)]
    if mood in ('angry', 'hurt'):
        b = ANGRY_BROW.get(brow, ANGRY_BROW['*'])
    else:
        b = BROWS[brow]
    top = EYES[eye][1] + next(i for i, r in enumerate(EYES[eye][0]) if 'K' in r)      # まつげの段。眉はそのすぐ上に1段あけて置く
    by = top - 1 - len(b) + (1 if mood in ('angry', 'hurt') and eye not in TALL else 0)
    by += dy
    out += [(b, 1 - dx, by, False), (b, 9 + dx, by, True)]
    mo = {'angry': ANGRY_MOUTH, 'hurt': HURT_MOUTH}.get(mood, MOUTHS[mouth])
    out.append((mo, 8 - (max(map(len, mo)) + 1) // 2 if max(map(len, mo)) % 2 else 8 - max(map(len, mo)) // 2, 13 if mood != 'hurt' else 12, False))
    return out


def stamp(idx, x0, y0, rows, ox, oy, flip):
    W = max((len(r) for r in rows), default=0)
    for j, r in enumerate(rows):
        for i, ch in enumerate(r):
            if ch == '.':
                continue
            x, y = ox + (W - 1 - i if flip else i), oy + j
            if not (0 <= x < 16 and 0 <= y < 16):
                continue
            q = idx[y0 + y, x0 + x]
            c, t = LEGEND[ch]
            if c == DELTA:
                q[0] = int(np.clip(int(q[0]) + round(t * 255), 0, 255))
            else:
                q[0], q[1], q[2], q[3] = round(t * 255), c, 0, 128


def stamp_all(idx, name, face):
    meta = json.load(open(os.path.join(META, 'parts.json'), encoding='utf-8'))[name]
    for mood, (x, y) in meta['face'].items():
        for rows, ox, oy, flip in layers(face, mood):
            stamp(idx, x, y, rows, ox, oy, flip)


def export():
    d = dict(legend={k: [c, round(t * 255)] for k, (c, t) in LEGEND.items()}, delta=DELTA, eyes={k: dict(rows=r, y=y) for k, (r, y) in EYES.items()},
             blink={k: dict(rows=r, y=y) for k, (r, y) in BLINK.items()}, hurt=dict(rows=HURT[0], y=HURT[1]), tall=list(TALL),
             brows=BROWS, angry_brow=ANGRY_BROW, mouths=MOUTHS, angry_mouth=ANGRY_MOUTH, hurt_mouth=HURT_MOUTH, marks=MARKS)
    os.makedirs(META, exist_ok=True)
    with open(os.path.join(META, 'faces.json'), 'w', encoding='utf-8') as f:
        f.write('{\n' + ',\n'.join(f'"{k}":{json.dumps(v, ensure_ascii=False, separators=(",", ":"))}' for k, v in d.items()) + '\n}\n')


# ---- 素体 -------------------------------------------------------------------
def _face_base(c):
    """目鼻を押す前の肌。眼窩・鼻筋・頬・顎のやわらかな起伏"""
    x, y = c.ix, c.iy
    X = np.abs(x + .5 - 8)
    c.tone[:] = .53
    c.tone[(y <= 1)] += .03
    c.tone[(y >= 7) & (y <= 8) & (X > 1) & (X < 6.6)] -= .035
    c.tone[(y >= 6) & (y <= 10) & (X < 1)] += .05
    c.tone[(y == 11) & (x == 7)] -= .10                       # 鼻の影
    c.tone[(y == 11) & (x == 8)] -= .17
    c.tone[(y == 10) & (x == 8)] -= .05
    c.tone[(y >= 14)] -= .05
    c.tone[(X > 7)] -= .05
    c.tone[(X > 6) & (y >= 13)] -= .06
    c.tone[(y == 15) & (X > 6)] -= .05
    c.edge = 0


@part('body/head')
def head(k):
    m = k.m
    sk = skin('c.skin')
    m['head'].box((-4, 24, -4), (4, 32, 4), {'n': None, '*': sk}, name='skull')
    k.face_rects = {}
    for mo in MOODS:
        b = m.bone('face_' + mo, 'head', (0, 24, 0))
        e = b.box((-4, 24, -4), (4, 32, 4), {'n': skin('c.skin') + L(_face_base), '*': None}, name='face')
        k.face_rects[mo] = e.patches[0]
    ear = m.bone('ears', 'head', (0, 28, 0))
    for s in (1, -1):
        ear.box((s * 3.95, 26.9, -.55), (s * 4.45, 28.9, .8), sk + L(lambda c: c.tone.__setitem__((slice(1, -1), slice(1, -1)), c.tone[1:-1, 1:-1] - .12)), name='ear')
    m.locator('mouth', 'head', (0, 25.4, -4.3))
    m.locator('eye_r', 'head', (2.0, 27.6, -4.1))
    m.locator('eye_l', 'head', (-2.0, 27.6, -4.1))
    k.noghost = {'head'}


def _chest(c):
    """胸板と鎖骨の陰影"""
    s, t = np.abs(c.s), c.t
    if c.face == 'n':
        c.tone[(np.abs(t - 1.2 - s * .12) < .3) & (s > .6) & (s < 3.4)] -= .05
        c.tone[(np.abs(t - 3.9 - np.maximum(0, 1.2 - s) * .3) < .3) & (s > .5) & (s < 3.2)] -= .04
        c.tone[(s < .3) & (t > 2)] -= .04
    if c.face == 's':
        c.tone[(s > 99)] -= 0
        c.tone[(np.abs(c.X - 4) < .3)] -= .05


def _belly(c):
    s, t = np.abs(c.s), c.t
    if c.face == 'n':
        c.tone[s < .3] -= .04
        c.tone[(s < 2) & ((np.abs(t - 1.6) < .3) | (np.abs(t - 3.4) < .3))] -= .03
        c.tone[(np.abs(s - 2.4 + t * .15) < .3)] -= .02
    if c.face == 's':
        c.tone[(np.abs(c.X - 3.9) < .3)] -= .04


@part('body/torso')
def torso(k):
    k.m['chest'].box((-4, 18, -2), (4, 24, 2), skin('c.skin') + L(_chest), name='chest')
    k.m['torso'].box((-3.9, 12, -2), (3.9, 18, 2), skin('c.skin') + L(_belly), name='belly')
    k.noghost = {'chest', 'torso'}


@part('body/arms')
def arms(k):
    sk = skin('c.skin', muscle=.35)
    k.m['arm_r'].box((4, 18, -2), (8, 24, 2), sk, name='upperarm')
    k.m['forearm_r'].box((4, 15, -2), (8, 18, 2), sk, name='forearm')
    k.m['forearm_r'].box((4.25, 17.6, -1.75), (7.75, 19.3, 1.75), sk, name='elbow')
    k.noghost = {'arm_r', 'forearm_r'}


@part('body/hands')
def hands(k):
    k.m['hand_r'].box((4, 12, -2), (8, 15.02, 2), skin('c.skin'), name='hand')
    k.noghost = {'forearm_r'}


@part('body/legs')
def legs(k):
    sk = skin('c.skin', muscle=.3)
    k.m['leg_r'].box((.02, 6, -2), (3.9, 12, 2), sk, name='thigh')
    k.m['shin_r'].box((.02, 0, -2), (3.9, 6, 2), sk, name='shin')
    k.m['shin_r'].box((.25, 5.6, -1.75), (3.65, 7.2, 1.75), sk, name='knee')
    k.noghost = {'leg_r', 'shin_r'}


@part('body/feet')
def feet(k):
    b = k.m['foot_r']
    b.box((.02, 0, -2), (3.9, 1.6, 2), skin('c.skin'), inflate=.03, name='foot')
    b.taper((.1, .02, -2.7), (3.8, 1.1, -1.9), skin('c.skin') + L(lambda c: c.tone.__setitem__((c.ix % 2 == 1) & (c.iy > 0), .34) if c.face == 'n' else None), top=(.94, .5), shift=(0, .2), name='toes')
    k.noghost = {'shin_r'}
