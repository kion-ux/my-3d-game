"""撮影用の忍び装束スキン（64x64・太い腕）。開発用クライアントだけで既定スキンと差し替わる。jar には入らない。"""
import sys
import numpy as np
from PIL import Image

T = np.zeros((64, 64, 4), np.uint8)
R = np.random.default_rng(7)
hexc = lambda h: np.array([h >> 16 & 255, h >> 8 & 255, h & 255], float)
NAVY, NAVY_D, NAVY_L = hexc(0x232C49), hexc(0x161C32), hexc(0x35426B)
SKIN, SKIN_D, SKIN_L = hexc(0xD9A67F), hexc(0xB37C5B), hexc(0xEBC09A)
CRIM, CRIM_D, CRIM_L = hexc(0x9E2231), hexc(0x6B1424), hexc(0xC93A42)
BAND, BAND_D = hexc(0xD8CBAE), hexc(0xA8987A)
STEEL, STEEL_D, STEEL_L = hexc(0x8C98A6), hexc(0x56616E), hexc(0xD5DFE8)
HAIR, HAIR_D, HAIR_L = hexc(0x2A2230), hexc(0x17121D), hexc(0x4B3F55)
LEATHER, LEATHER_D = hexc(0x5A3C28), hexc(0x38241A)
GOLD = hexc(0xD0A24A)


def px(x, y, c, a=255):
    T[y, x, :3] = np.clip(c, 0, 255)
    T[y, x, 3] = a


class Face:
    """1つの面。(0,0) が左上"""
    def __init__(self, x, y, w, h, shade=1.0):
        self.x, self.y, self.w, self.h, self.s = x, y, w, h, shade

    def set(self, x, y, c, n=5):
        if 0 <= x < self.w and 0 <= y < self.h:
            px(self.x + x, self.y + y, c * self.s + R.normal(0, n))

    def fill(self, c, dark=None, light=None):
        """上が明るく下が暗い、布の皺まじりの地"""
        d = c * .74 if dark is None else dark
        l = c * 1.18 if light is None else light
        ph = R.uniform(0, 6)
        for y in range(self.h):
            for x in range(self.w):
                v = .5 - y / max(1, self.h - 1) * .55 + .22 * np.sin(x * 1.1 + y * .55 + ph) - (.28 if x in (0, self.w - 1) and self.w > 4 else 0)
                self.set(x, y, c + (l - c) * max(0, v) * .8 + (d - c) * max(0, -v) * .9)
        return self

    def row(self, y, c, x0=0, x1=None):
        for x in range(x0, self.w if x1 is None else x1):
            self.set(x, y, c)

    def art(self, rows, pal, x0=0, y0=0):
        for j, r in enumerate(rows):
            for i, ch in enumerate(r):
                if ch in pal:
                    self.set(x0 + i, y0 + j, pal[ch], 3)


def box(u, v, w, h, d):
    """展開図の6面: 上 下 右(本人の右) 前 左 後"""
    return dict(top=Face(u + d, v, w, d, 1.08), bottom=Face(u + d + w, v, w, d, .7), right=Face(u, v + d, d, h, .92), front=Face(u + d, v + d, w, h), left=Face(u + d + w, v + d, d, h, .92), back=Face(u + d + w + d, v + d, w, h, .88))


SIDES = ('right', 'front', 'left', 'back')
# ---- 頭
H = box(0, 0, 8, 8, 8)
H['top'].fill(HAIR, HAIR_D, HAIR_L)
H['bottom'].fill(NAVY_D)
for s in ('right', 'left', 'back'):
    H[s].fill(HAIR, HAIR_D, HAIR_L)
f = H['front'].fill(SKIN, SKIN_D, SKIN_L)
P = dict(h=HAIR, H=HAIR_D, l=HAIR_L, n=NAVY, N=NAVY_D, m=NAVY_L, s=SKIN, S=SKIN_D, L=SKIN_L, w=hexc(0xF2EFE8), e=hexc(0xC8542A), E=hexc(0x5E1F14), b=HAIR_D)
f.art(['HhHllhHh',
       'hNNNNNNh',
       'NNNNNNNN',
       'sbbssbbs',
       'LwessewL',
       'mnnmmnnm',
       'nnnnnnnn',
       'NnnnnnnN'], P)
for s in ('right', 'left'):
    k = H[s]
    k.art(['HhhlhhHh', 'NNNNNNNN', 'NNNNNNNN', 'hHhhHsSs', 'HhHhsSss', 'hHhnnnnn', 'nnnnnnnn', 'NNNNNNNN'] if s == 'right' else
          ['hHhhlhhH', 'NNNNNNNN', 'NNNNNNNN', 'sSsHhhHh', 'ssSshHhH', 'nnnnnhHh', 'nnnnnnnn', 'NNNNNNNN'], P)
H['back'].art(['HhlhhlhH', 'NNNNNNNN', 'NNNNNNNN', 'hHhlhHhh', 'HhHhlhHh', 'hHhHhhHh', 'nHhnnhHn', 'NNNNNNNN'], P)
# 帽子の層: 跳ねた髪・額当て・鉢巻の結び
O = box(32, 0, 8, 8, 8)
for y in range(8):
    for x in range(8):
        if (x * 3 + y * 5) % 7 < 4:
            O['top'].set(x, y, HAIR_L if (x + y) % 3 == 0 else HAIR)
O['front'].art(['l.h..hl.', 'NtTTTTtN', 'NTgMMgTN', '.d....d.'], dict(l=HAIR_L, h=HAIR, N=NAVY_D, t=STEEL_L, T=STEEL, M=STEEL_D, g=GOLD, d=NAVY_D))
O['right'].art(['.h.hl.h.', 'NNNNNNNn', 'NnNNnNNN', 'h.h..h..', '..h.....'], P)
O['left'].art(['.h.lh.h.', 'nNNNNNNN', 'NNNnNNnN', '..h..h.h', '.....h..'], P)
O['back'].art(['h.lh.h.h', 'NNNccNNN', 'NNcCCcNN', 'h.cc.c.h', '.hc.hc..', '..c..c.h', '..c...c.'], dict(P, c=CRIM, C=CRIM_L))
# ---- 胴
B = box(16, 16, 8, 12, 4)
for s in SIDES:
    B[s].fill(NAVY, NAVY_D, NAVY_L)
B['top'].fill(NAVY_L)
B['bottom'].fill(NAVY_D)
Q = dict(n=NAVY, N=NAVY_D, m=NAVY_L, r=CRIM, R=CRIM_D, q=CRIM_L, k=hexc(0x3A3A42), K=hexc(0x1C1C22), s=SKIN, S=SKIN_D, t=LEATHER, T=LEATHER_D, g=GOLD, w=STEEL_L, W=STEEL)
B['front'].art(['mNkKkKNm',
                'tmNKkNmn',
                'ntmNNmnn',
                'nntmNnmn',
                'nnTtNnnm',
                'mnnTtNnn',
                'nnnnTtnN',
                'RrqrrgrR',
                'rRrrRgqr',
                'NnmNnnmN',
                'nnmNnmnn',
                'NnnNNnnN'], Q)
B['back'].art(['mnnnnnnm', 'nnnnnnnt', 'nNnnnntT', 'nnnnntTn', 'nnnntTnn', 'nNntTnNn', 'nntTnnnn', 'RrrqrrrR', 'rRrrrrRr', 'NnmNnnmN', 'nnmNnmnn', 'NnnNNnnN'], Q)
for s in ('right', 'left'):
    B[s].art(['mnnm', 'nnnn', 'nNnn', 'nnnN', 'nnnn', 'Nnnn', 'nnNn', 'RrqR', 'rRrr', 'NnmN', 'nnmn', 'NnnN'], Q)
# 上着の層: 首巻きと腰の忍具袋
J = box(16, 32, 8, 12, 4)
sc = dict(r=CRIM, R=CRIM_D, q=CRIM_L)
J['top'].art(['RrqrrqrR', 'rqrrrrqr', 'rRrqqrRr', 'RrrrrrrR'], sc)
J['front'].art(['rqrrqrqr', 'RrqrrrrR', '.RrRRr..', '..R..r..'], sc)
J['back'].art(['rqrrrqrr', 'RrrqrrrR', '..Rrqr..', '...rr...', '...qr...', '...rR...', '...r....', '...R....'], sc)
for s in ('right', 'left'):
    J[s].art(['rqrr', 'RrrR'], sc)
J['right'].art(['tTTt', 'TttT', 'tgtT', 'TTTT'], Q, 0, 8)
# ---- 腕
for (u, v), (ou, ov), side in (((40, 16), (40, 32), 'r'), ((32, 48), (48, 48), 'l')):
    A = box(u, v, 4, 12, 4)
    for s in SIDES:
        A[s].fill(NAVY, NAVY_D, NAVY_L)
        A[s].art(['mnnm', 'nnnn', 'NnnN', 'nnNn', 'NNNN', 'BbbB', 'bBbb', 'BbBb', 'bbBb', 'NkkN', 'kNkk', 'sSsS'], dict(n=NAVY, N=NAVY_D, m=NAVY_L, b=BAND, B=BAND_D, k=NAVY_D * 1.2, s=SKIN, S=SKIN_D))
    A['top'].fill(NAVY_L)
    A['bottom'].fill(SKIN, SKIN_D)
    V = box(ou, ov, 4, 12, 4)
    out = 'right' if side == 'r' else 'left'
    V['top'].art(['WWWW', 'wWWw', 'WwwW', 'KKKK'], dict(w=STEEL_L, W=STEEL, K=STEEL_D))
    V[out].art(['wWWK', 'WwWK', 'KWKK', '.gg.'], dict(w=STEEL_L, W=STEEL, K=STEEL_D, g=CRIM))
    for s in ('front', 'back'):
        V[s].art(['WwWK', 'KWWK', '.KK.'], dict(w=STEEL_L, W=STEEL, K=STEEL_D))
    V[out].art(['wWWK', 'WwgK', 'WWWK', 'KKKK'], dict(w=STEEL_L, W=STEEL, K=STEEL_D, g=GOLD), 0, 6)
# ---- 脚
for (u, v), (ou, ov), side in (((0, 16), (0, 32), 'r'), ((16, 48), (0, 48), 'l')):
    L = box(u, v, 4, 12, 4)
    for s in SIDES:
        L[s].fill(NAVY, NAVY_D, NAVY_L)
        L[s].art(['nnmn', 'nmnn', 'nmnN', 'nnnN', 'mnnn', 'NnnN', 'BbbB', 'bBbb', 'BbBb', 'bbBB', 'KkkK', 'tTtT'], dict(n=NAVY, N=NAVY_D, m=NAVY_L, b=BAND, B=BAND_D, k=NAVY_D, K=NAVY_D * .8, t=LEATHER, T=LEATHER_D))
    L['top'].fill(NAVY)
    L['bottom'].fill(LEATHER_D)
    V = box(ou, ov, 4, 12, 4)
    out = 'right' if side == 'r' else 'left'
    V['front'].art(['.WW.', 'KwWK', '.KK.'], dict(w=STEEL_L, W=STEEL, K=STEEL_D), 0, 4)
    if side == 'r':
        V[out].art(['TTTT', 'tgtT', 'tttT', 'TTTT'], dict(t=LEATHER, T=LEATHER_D, g=STEEL_L), 0, 1)

out = sys.argv[1] if len(sys.argv) > 1 else 'src/dev/resources/assets/minecraft/textures/entity/player/wide/zuri.png'
Image.fromarray(T, 'RGBA').save(out)
