"""町並みの下見描画。ブロックの並び {(x,y,z): 'id[状態]'} を、実機と同じモデル・同じ陰影で 1 枚の絵にする。

    from art.scene import render, iso, persp
    blocks = {(0, 0, 0): 'ninkai:ishidatami', (0, 1, 0): 'ninkai:yane_sumi[facing=north]', …}
    render(blocks, iso(yaw=45, pitch=30), size=(1280, 720)).save('out.png')
    render(blocks, persp(eye=(8, 2.6, 20), target=(8, 4, 0), fov=70), time='night').save('night.png')

- 状態は書いた分だけでよい（残りは既定値）。階段・屋根の角、柵や欄干のつながり、畳の縁などを自動で決めたい時は
  先に blocks = settle(blocks) を通す（実機で手で置いた時と同じ結果になる）。既に状態を書いた項目は変えない。
- 描くもの: 面の間引き(cullface/塞ぐ形)、位置ごとの乱数の変化、6方向の陰影、滑らかな光と隅の影(AO)、
  空の光と灯りの伝わり（block light の色も実機の lightmap の式）、発光面、草木と水の色、mipmap。
  実機に無い物は描かない。sun=True の時だけ、影 MOD 風の日差しと影を足す（完成予想図用）。
- 速さ: 10万ブロックで数秒（最初の1回だけ numba の準備に20秒ほど。以後はキャッシュ）。
- 座標はブロック単位。+X=東 +Y=上 +Z=南。time は 'day' 'dusk' 'night' か、空の明るさ 0..1。
"""
import json
import math

import numpy as np
from numba import njit, prange
from PIL import Image

from .pack import DIRS, DV, Pack, Quads

_pack = None


def pack():
    global _pack
    if _pack is None:
        _pack = Pack()
    return _pack


def reset():
    """テクスチャやモデルを書き直した後に呼ぶ"""
    global _pack
    _pack = None


# ---- カメラ --------------------------------------------------------------------
class Cam:
    def __init__(self, R, eye, fov=None, scale=None, center=None, zoom=1.0):
        self.R, self.eye, self.fov, self.scale, self.center, self.zoom = R, eye, fov, scale, center, zoom


def _basis(f):
    f = np.asarray(f, float) / np.linalg.norm(f)
    r = np.cross(f, (0, 1, 0))
    r = r / np.linalg.norm(r) if np.linalg.norm(r) > 1e-6 else np.array([1., 0, 0])
    return np.stack([r, np.cross(r, f), f])


def iso(yaw=45, pitch=30, scale=None, center=None, zoom=1.0):
    """平行投影。yaw=見る側の方角（0=南から北を見る, 45=南東から, 90=東から）。scale=1ブロックの px（省略で全体が入る大きさ、zoom で拡大）"""
    y, p = math.radians(yaw), math.radians(pitch)
    f = np.array([-math.sin(y) * math.cos(p), -math.sin(p), -math.cos(y) * math.cos(p)])
    if pitch > 89.9:
        R = np.array([[math.cos(y), 0, -math.sin(y)], [-math.sin(y), 0, -math.cos(y)], [0, -1, 0]])
    else:
        R = _basis(f)
    return Cam(R, None, scale=scale, center=center, zoom=zoom)


def persp(eye, target, fov=70):
    """遠近投影。目の高さは地面の上面 + 1.62 が実機と同じ。fov は縦（実機の標準は 70）"""
    return Cam(_basis(np.subtract(target, eye)), np.asarray(eye, float), fov=fov)


# ---- バニラの性質（光・色・塞がない物） ---------------------------------------------------
LIGHT = {'lantern': 15, 'soul_lantern': 10, 'torch': 14, 'wall_torch': 14, 'soul_torch': 10, 'soul_wall_torch': 10, 'glowstone': 15, 'sea_lantern': 15,
         'shroomlight': 15, 'jack_o_lantern': 15, 'end_rod': 14, 'lava': 15, 'fire': 15, 'magma_block': 3, 'beacon': 15, 'glow_lichen': 7,
         'ochre_froglight': 15, 'pearlescent_froglight': 15, 'verdant_froglight': 15, 'crying_obsidian': 10, 'enchanting_table': 7, 'brewing_stand': 1}
LIT = {'campfire': 15, 'soul_campfire': 10, 'furnace': 13, 'smoker': 13, 'blast_furnace': 13, 'redstone_lamp': 15}
GRASS, FOLIAGE, WATER = 0x91BD59, 0x77AB2F, 0x3F76E4
TINT = {'grass_block': GRASS, 'short_grass': GRASS, 'tall_grass': GRASS, 'fern': GRASS, 'large_fern': GRASS, 'sugar_cane': GRASS, 'oak_leaves': FOLIAGE,
        'jungle_leaves': FOLIAGE, 'acacia_leaves': FOLIAGE, 'dark_oak_leaves': FOLIAGE, 'vine': FOLIAGE, 'mangrove_leaves': 0x92C648,
        'spruce_leaves': 0x619961, 'birch_leaves': 0x80A755, 'lily_pad': 0x208030, 'water_cauldron': WATER, 'pink_petals': GRASS}
AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:light', 'minecraft:structure_void', 'minecraft:barrier'}


def _emission(st):
    if st.info:
        return st.info.light(st.props)
    n = st.id.split(':')[1]
    if n in LIT:
        return LIT[n] if st.props.get('lit', 'true' if 'campfire' in n else 'false') == 'true' else 0
    if n.endswith('candle') and st.props.get('lit') == 'true':
        return 3 * int(st.props.get('candles', 1))
    return LIGHT.get(n, 0)


def _mask(q, d, pk, need_opaque):
    """面 d の境界に接する面が覆う 16x16 の範囲"""
    m = np.zeros((16, 16), bool)
    ax, side = d >> 1, d & 1
    ax = [1, 2, 0][ax]
    a, b = [(0, 2), (0, 1), (2, 1)][d >> 1]
    for i in range(len(q)):
        if q.d[i] != d or abs(q.P[i, :, ax] - side).max() > 1e-3 or q.when[i] >= 0:
            continue
        if need_opaque and not pk.opaque(q.tex[i], q.UV[i]):
            continue
        p = np.clip(q.P[i], 0, 1) * 16
        lo, hi = np.round(p.min(0)).astype(int), np.round(p.max(0)).astype(int)
        m[lo[b]:hi[b], lo[a]:hi[a]] = True
    return m


def _bits(m):
    return np.packbits(m.reshape(-1)).view(np.uint64)


class Table:
    """使われている状態を、numba へ渡す平らな表にまとめる"""

    def __init__(self, pk, states):
        n = len(states)
        self.own, self.occ, self.full = np.zeros((n, 6, 4), np.uint64), np.zeros((n, 6, 4), np.uint64), np.zeros((n, 6), bool)
        self.solid, self.aodark, self.op = np.zeros(n, bool), np.zeros(n, bool), np.zeros(n, np.int64)
        self.emit, self.skip = np.zeros(n, np.int64), np.full((n, 6), -1, np.int64)
        self.sturdy = np.zeros(n, bool)
        self.tint = np.full(n, 0xFFFFFF, np.int64)
        self.part0, self.multi = np.zeros(n + 1, np.int64), np.zeros(n, bool)
        self.skin = np.zeros((n, 6), np.int64)
        pvar, vw, vq, qs, nq, skips = [0], [], [], [], 0, {}
        cache = {}
        for i, st in enumerate(states):
            nm = st.id.split(':')[1]
            parts = st.parts
            if nm in ('water', 'lava') and st.id.startswith('minecraft'):
                parts = [[(1, _fluid(pk, nm))]]
            wet = st.props.get('waterlogged') == 'true'                         # 水に浸かった物: 同じマスの水も描く
            if wet:
                parts = parts + [[(1, _fluid(pk, 'water'))]]
            for part in parts:
                for w, q in part:
                    if id(q) not in cache:
                        cache[id(q)] = (nq, nq + len(q))
                        qs.append(q)
                        nq += len(q)
                    vw.append(w)
                    vq.append(cache[id(q)])
                pvar.append(len(vw))
            self.part0[i + 1] = self.part0[i] + len(parts)
            self.multi[i] = len(parts) > 1 or 'multipart' in (pk.js('assets/%s/blockstates/%s.json' % tuple(st.id.split(':'))) or {})
            allq = Quads.cat([p[0][1] for p in parts])
            leaves, info = nm.endswith('_leaves'), st.info
            for d in range(6):
                self.own[i, d] = _bits(_mask(allq, d, pk, False))
                m = info.occlude(st.props, d) if info else None
                if m is None:
                    m = _mask(allq, d, pk, True) if not (info and info.no_occlude) else np.zeros((16, 16), bool)
                self.occ[i, d], self.full[i, d] = _bits(m), m.all()
                sk = np.nonzero((allq.d == d) & ~allq.skin & (allq.when < 0))[0]
                sk2 = [j for j in sk if allq.cull[j] == d]
                self.skin[i, d] = allq.tex[(sk2 or list(sk) or [0])[0]] if len(allq) else 0
            self.solid[i] = self.full[i].all()
            self.sturdy[i] = self.solid[i]
            self.aodark[i] = self.solid[i] or leaves
            self.op[i] = 15 if self.solid[i] else 1 if leaves or nm == 'water' or (info and info.shade) else 0
            self.emit[i] = _emission(st)
            for d in range(6):
                k = 'minecraft:water' if wet else info.skip(st.props, d) if info else st.id if ('glass' in nm or nm in ('water', 'lava')) else None
                if k is not None:
                    self.skip[i, d] = skips.setdefault(k, len(skips))
            if st.id.startswith('minecraft') and nm in TINT:
                self.tint[i] = TINT[nm]
            elif nm == 'water' or wet:
                self.tint[i] = WATER
        self.pvar, self.vw = np.array(pvar), np.array(vw + [0])
        self.vq = np.array(vq + [(0, 0)]).reshape(-1, 2)
        self.q = Quads.cat(qs)


_fluids = {}


def _fluid(pk, nm):
    if nm not in _fluids:
        t, h, rows = pk.texture(f'block/{nm}_still'), 14 / 16, []
        from .pack import FACE_VERTS, SHADE, default_uv
        for d in range(6):
            p = np.array([[v[0], v[1] * h, v[2]] for v in FACE_VERTS[d]], float)
            rows.append(dict(P=p, UV=default_uv(d, p), tex=t, d=d, cull=d, tone=[SHADE[d]] * 4, ao=False, glow=15 if nm == 'lava' else 0, tint=0, when=-1, skin=False))
        _fluids[nm] = Quads(rows)
    return _fluids[nm]


# ---- numba の部品 ---------------------------------------------------------------
_dv = DV.astype(np.int64)
M48 = np.uint64((1 << 48) - 1)


@njit(cache=True)
def _next(seed):
    return (seed * np.uint64(0x5DEECE66D) + np.uint64(11)) & np.uint64((1 << 48) - 1)


@njit(cache=True)
def _scramble(s):
    return (s ^ np.uint64(0x5DEECE66D)) & np.uint64((1 << 48) - 1)


@njit(cache=True)
def _long(seed):
    """LegacyRandomSource.nextLong → (値, 次の種)"""
    a = _next(seed)
    b = _next(a)
    hi, lo = np.int64(np.int32(np.uint32(a >> np.uint64(16)))), np.int64(np.int32(np.uint32(b >> np.uint64(16))))
    return (hi << 32) + lo, b


@njit(cache=True)
def _posseed(x, y, z):
    i = np.int64(np.int32(np.int64(x) * 3129871)) ^ (np.int64(z) * 116129781) ^ np.int64(y)
    i = i * i * 42317861 + i * 11
    return i >> 16


@njit(cache=True)
def _collect(B, S, G, org, part0, multi, pvar, vw, vq, qcull, qwhen, qskin, qd, qtex, own, occ, sturdy, skip, skin, out_q, out_b, out_t, fill):
    n = 0
    for b in range(len(B)):
        s = S[b]
        x, y, z = B[b, 0] - org[0], B[b, 1] - org[1], B[b, 2] - org[2]
        seed = _scramble(np.uint64(_posseed(B[b, 0], B[b, 1], B[b, 2])))
        if multi[s]:
            v, _ = _long(seed)
            seed = _scramble(np.uint64(v))
        for p in range(part0[s], part0[s + 1]):
            a, e = pvar[p], pvar[p + 1]
            if a == e:
                continue
            k = a
            if e - a > 1:
                tot = 0
                for i in range(a, e):
                    tot += vw[i]
                v, _ = _long(seed)
                r = abs(np.int64(np.int32(np.uint32(np.uint64(v) & np.uint64(0xFFFFFFFF))))) % tot
                for i in range(a, e):
                    r -= vw[i]
                    if r < 0:
                        k = i
                        break
            for q in range(vq[k, 0], vq[k, 1]):
                d = qcull[q]
                if d >= 0:
                    nb = G[x + _dv[d, 0], y + _dv[d, 1], z + _dv[d, 2]]
                    if nb >= 0:
                        if skip[s, d] >= 0 and skip[s, d] == skip[nb, d ^ 1]:
                            continue
                        hid, any_ = True, False
                        for w in range(4):
                            if own[s, d, w] != 0:
                                any_ = True
                            if own[s, d, w] & ~occ[nb, d ^ 1, w]:
                                hid = False
                        if hid and any_:
                            continue
                t = qtex[q]
                d = qwhen[q]
                if d >= 0:
                    nb = G[x + _dv[d, 0], y + _dv[d, 1], z + _dv[d, 2]]
                    if nb < 0 or not sturdy[nb]:
                        continue
                    if qskin[q]:
                        t = skin[nb, qd[q]]
                if fill:
                    out_q[n], out_b[n], out_t[n] = q, b, t
                n += 1
    return n


@njit(cache=True)
def _light(G, op, emit, occ, sky0):
    """空と灯りの光。実機と同じく 1 ブロックごとに 1 ずつ弱まり、塞ぐ面は通さない"""
    X, Y, Z = G.shape
    L = np.zeros((2, X, Y, Z), np.uint8)
    F = np.uint64(0xFFFFFFFFFFFFFFFF)
    qx = np.empty(X * Y * Z * 2, np.int64)
    for ch in range(2):
        head, tail = 0, 0
        A = L[ch]
        if ch == 0:
            for x in range(X):
                for z in range(Z):
                    A[x, Y - 1, z] = sky0
                    qx[tail] = (x * Y + Y - 1) * Z + z
                    tail += 1
        else:
            for lv in range(15, 0, -1):
                for x in range(X):
                    for y in range(Y):
                        for z in range(Z):
                            s = G[x, y, z]
                            if s >= 0 and emit[s] == lv:
                                A[x, y, z] = lv
                                qx[tail] = (x * Y + y) * Z + z
                                tail += 1
        N = len(qx)
        size = tail
        while size > 0:
            c = qx[head]
            head = (head + 1) % N
            size -= 1
            z = c % Z
            y = (c // Z) % Y
            x = c // Z // Y
            l = A[x, y, z]
            if l <= 1:
                continue
            s = G[x, y, z]
            for d in range(6):
                a, b, e = x + _dv[d, 0], y + _dv[d, 1], z + _dv[d, 2]
                if a < 0 or b < 0 or e < 0 or a >= X or b >= Y or e >= Z:
                    continue
                t = G[a, b, e]
                o = op[t] if t >= 0 else 0
                nl = l - max(1, o)
                if ch == 0 and d == 0 and l == 15 and o == 0:
                    nl = 15
                if nl <= A[a, b, e]:
                    continue
                if s >= 0 or t >= 0:
                    shut = True
                    for w in range(4):
                        m = np.uint64(0)
                        if s >= 0 and op[s] < 15:
                            m |= occ[s, d, w]
                        if t >= 0:
                            m |= occ[t, d ^ 1, w]
                        if m != F:
                            shut = False
                    if shut:
                        continue
                A[a, b, e] = nl
                if size < N:
                    qx[(head + size) % N] = (a * Y + b) * Z + e
                    size += 1
    return L


@njit(cache=True, parallel=True)
def _shade(iq, ib, B, org, S, G, P, qd, qtone, qao, qglow, qlit, aodark, solid, L, lut, out):
    """頂点ごとの色 = 向きの陰影 × 隅の影 × lightmap"""
    TA = np.array([[0, 2], [0, 2], [0, 1], [0, 1], [2, 1], [2, 1]])
    AX = np.array([1, 1, 2, 2, 0, 0])
    for i in prange(len(iq)):
        q = iq[i]
        d = qd[q]
        b = B[ib[i]] - org
        ax, a1, a2 = AX[d], TA[d, 0], TA[d, 1]
        side = d & 1
        flush = True
        for v in range(4):
            if abs(P[q, v, ax] - side) > 1e-3:
                flush = False
        c = np.array([b[0], b[1], b[2]])
        n = c + _dv[d]
        if not flush:                       # 立方体のブロックでは、軸に沿った面なら縁から離れていても隣の光を使う（実機と同じ）
            g = G[c[0], c[1], c[2]]
            flush = g >= 0 and solid[g] and abs(P[q, 0, ax] - P[q, 1, ax]) < 1e-5 and abs(P[q, 0, ax] - P[q, 2, ax]) < 1e-5 and abs(P[q, 0, ax] - P[q, 3, ax]) < 1e-5
        base = n if flush else c
        if qlit[q] >= 0:
            base = c + _dv[qlit[q]]
        # 中心の明るさ
        gn = G[n[0], n[1], n[2]]
        lc = n if (flush or gn < 0 or not solid[gn]) else c
        if not qao[q] or qlit[q] >= 0:
            lc = base
            s0, b0 = float(L[0, lc[0], lc[1], lc[2]]), float(L[1, lc[0], lc[1], lc[2]])
            b0 = max(b0, float(qglow[q]))
            for v in range(4):
                for k in range(3):
                    out[i, v, k] = _lut(lut, s0, b0, k) * qtone[q, v]
            continue
        s0, b0 = float(L[0, lc[0], lc[1], lc[2]]), float(L[1, lc[0], lc[1], lc[2]])
        g0 = G[base[0], base[1], base[2]]
        f0 = .2 if g0 >= 0 and aodark[g0] else 1.
        cb, cs, cl = np.zeros((2, 2)), np.zeros((2, 2)), np.zeros((2, 2))
        e1, e2 = np.zeros(3, np.int64), np.zeros(3, np.int64)
        e1[a1], e2[a2] = 1, 1
        for u in range(2):
            for w in range(2):
                p1, p2 = base + e1 * (2 * u - 1), base + e2 * (2 * w - 1)
                g1, g2 = G[p1[0], p1[1], p1[2]], G[p2[0], p2[1], p2[2]]
                f1 = .2 if g1 >= 0 and aodark[g1] else 1.
                f2 = .2 if g2 >= 0 and aodark[g2] else 1.
                p3 = p1 + e2 * (2 * w - 1)
                if g1 >= 0 and solid[g1] and g2 >= 0 and solid[g2]:
                    p3 = p1
                g3 = G[p3[0], p3[1], p3[2]]
                f3 = .2 if g3 >= 0 and aodark[g3] else 1.
                cb[u, w] = (f0 + f1 + f2 + f3) / 4
                ts, tb = s0, b0
                for pp in (p1, p2, p3):
                    gg = G[pp[0], pp[1], pp[2]]
                    sv, bv = float(L[0, pp[0], pp[1], pp[2]]), float(L[1, pp[0], pp[1], pp[2]])
                    if sv == 0 and bv == 0:
                        sv, bv = s0, b0
                    ts += sv
                    tb += bv
                cs[u, w], cl[u, w] = ts / 4, tb / 4
        for v in range(4):
            t1, t2 = min(max(P[q, v, a1], 0.), 1.), min(max(P[q, v, a2], 0.), 1.)
            w00, w01, w10, w11 = (1 - t1) * (1 - t2), (1 - t1) * t2, t1 * (1 - t2), t1 * t2
            br = cb[0, 0] * w00 + cb[0, 1] * w01 + cb[1, 0] * w10 + cb[1, 1] * w11
            sk = cs[0, 0] * w00 + cs[0, 1] * w01 + cs[1, 0] * w10 + cs[1, 1] * w11
            bl = cl[0, 0] * w00 + cl[0, 1] * w01 + cl[1, 0] * w10 + cl[1, 1] * w11
            bl = max(bl, float(qglow[q]))
            for k in range(3):
                out[i, v, k] = _lut(lut, sk, bl, k) * br * qtone[q, v]


@njit(cache=True)
def _lut(lut, s, b, k):
    s, b = min(max(s, 0.), 15.), min(max(b, 0.), 15.)
    i, j = min(int(s), 14), min(int(b), 14)
    u, v = s - i, b - j
    return (lut[i, j, k] * (1 - u) + lut[i + 1, j, k] * u) * (1 - v) + (lut[i, j + 1, k] * (1 - u) + lut[i + 1, j + 1, k] * u) * v


def lightmap(f):
    """LightTexture と同じ式。f=空の明るさ（昼1 夜0.2）"""
    i = np.arange(16) / 15
    br = i / (4 - 3 * i)
    f1 = f * .95 + .05
    sky, blk = br[:, None] * f1, br[None, :] * 1.5
    r, g, b = blk, blk * ((blk * .6 + .4) * .6 + .4), blk * (blk * blk * .6 + .4)
    k = np.array([f, f, 1.]) * .65 + .35
    c = np.stack([np.broadcast_to(v, (16, 16)) + sky * k[n] for n, v in enumerate((r, g, b))], -1)
    c = np.clip(c * .96 + .75 * .04, 0, 1)
    g = 1 - (1 - c) ** 4
    c = c + (g - c) * .5                    # 明るさ設定「標準」(gamma 0.5)
    return np.clip(c * .96 + .75 * .04, 0, 1)


@njit(cache=True)
def _tri(v, texo, texw, texh, mips, buf, z, img, idb, y0, y1, W, lod, cut, blend, ident, tint):
    """v: 3x9 (sx, sy, iz, u*iz, v*iz, r*iz, g*iz, b*iz, 予備)。画面に正しい補間で塗る"""
    ax, ay, bx, by, cx, cy = v[0, 0], v[0, 1], v[1, 0], v[1, 1], v[2, 0], v[2, 1]
    ar = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay)
    if abs(ar) < 1e-9:
        return
    lx, hx = max(0, int(math.ceil(min(ax, bx, cx) - .5))), min(W - 1, int(math.floor(max(ax, bx, cx) - .5)))
    ly, hy = max(y0, int(math.ceil(min(ay, by, cy) - .5))), min(y1 - 1, int(math.floor(max(ay, by, cy) - .5)))
    if lx > hx or ly > hy:
        return
    L = max(0, min(mips - 1, int(lod + .5)))
    o, w, h = texo[L], max(1, texw >> L), max(1, texh >> L)
    ia = 1 / ar
    for y in range(ly, hy + 1):
        py = y + .5
        for x in range(lx, hx + 1):
            px = x + .5
            w0 = ((bx - px) * (cy - py) - (cx - px) * (by - py)) * ia
            w1 = ((cx - px) * (ay - py) - (ax - px) * (cy - py)) * ia
            w2 = 1 - w0 - w1
            if w0 < -1e-7 or w1 < -1e-7 or w2 < -1e-7:
                continue
            iz = w0 * v[0, 2] + w1 * v[1, 2] + w2 * v[2, 2]
            if iz <= z[y, x] * (1 + 1e-6):
                continue
            k = 1 / iz
            u = (w0 * v[0, 3] + w1 * v[1, 3] + w2 * v[2, 3]) * k
            t = (w0 * v[0, 4] + w1 * v[1, 4] + w2 * v[2, 4]) * k
            i, j = min(max(int(u * w), 0), w - 1), min(max(int(t * h), 0), h - 1)
            p = o + (j * w + i) * 4
            a = buf[p + 3]
            if a < cut:
                continue
            if blend:
                for c in range(3):
                    col = buf[p + c] * tint[c] * (w0 * v[0, 5 + c] + w1 * v[1, 5 + c] + w2 * v[2, 5 + c]) * k
                    img[y, x, c] = img[y, x, c] * (1 - a) + col * a
            else:
                z[y, x] = iz
                idb[y, x] = ident
                for c in range(3):
                    img[y, x, c] = buf[p + c] * tint[c] * (w0 * v[0, 5 + c] + w1 * v[1, 5 + c] + w2 * v[2, 5 + c]) * k


@njit(cache=True, parallel=True)
def _raster(V, UV, C, T, tint, texo, texwh, buf, order, blend, W, H, z, img, idb, near, ortho, bands):
    """V: 画面空間の (n,4,3) = カメラ座標（x,y,奥行き）を投影係数込みで渡す"""
    n = len(order)
    step = (H + bands - 1) // bands
    for b in prange(bands):
        y0, y1 = b * step, min(H, (b + 1) * step)
        v, poly, p2 = np.zeros((3, 9)), np.zeros((8, 8)), np.zeros((8, 8))
        for oi in range(n):
            i = order[oi]
            m = 0
            allin = True
            for k in range(4):
                if V[i, k, 2] < near:
                    allin = False
            for k in range(4):
                poly[k, 0], poly[k, 1], poly[k, 2] = V[i, k, 0], V[i, k, 1], V[i, k, 2]
                poly[k, 3], poly[k, 4] = UV[i, k, 0], UV[i, k, 1]
                poly[k, 5], poly[k, 6], poly[k, 7] = C[i, k, 0], C[i, k, 1], C[i, k, 2]
            m = 4
            if not allin:
                if ortho:
                    continue
                m = 0
                for k in range(4):
                    a, c = poly[k], poly[(k + 1) % 4]
                    if a[2] >= near:
                        p2[m] = a
                        m += 1
                    if (a[2] >= near) != (c[2] >= near):
                        t = (near - a[2]) / (c[2] - a[2])
                        p2[m] = a + (c - a) * t
                        m += 1
                if m < 3:
                    continue
                poly[:m] = p2[:m]
            # 投影
            lo, hi = 1e18, -1e18
            for k in range(m):
                iz = 1. / poly[k, 2] if not ortho else 1.
                sy = H * .5 - poly[k, 1] * iz
                lo, hi = min(lo, sy), max(hi, sy)
            if hi < y0 or lo > y1:
                continue
            tw, th = texwh[T[i], 0], texwh[T[i], 1]
            mips = texwh[T[i], 2]
            scr, tx = 0., 0.
            for k in range(m):
                a, c = poly[k], poly[(k + 1) % m]
                ia, ic = (1. / a[2], 1. / c[2]) if not ortho else (1., 1.)
                scr += (a[0] * ia) * (c[1] * ic) - (c[0] * ic) * (a[1] * ia)
                tx += (a[3] * c[4] - c[3] * a[4]) * tw * th
            lod = .5 * math.log2(max(abs(tx), 1e-6) / max(abs(scr), 1e-6)) if abs(scr) > 1e-9 else 0.
            for t in range(1, m - 1):
                for j, k in enumerate((0, t, t + 1)):
                    a = poly[k]
                    iz = 1. / a[2] if not ortho else 1.
                    d = 1. / a[2]
                    v[j, 0], v[j, 1] = W * .5 + a[0] * iz, H * .5 - a[1] * iz
                    if ortho:            # 奥行きは直線で補間できる値にする
                        v[j, 2] = 1e4 - a[2]
                        for q in range(5):
                            v[j, 3 + q] = a[3 + q] * v[j, 2]
                    else:
                        v[j, 2] = d
                        for q in range(5):
                            v[j, 3 + q] = a[3 + q] * d
                _tri(v, texo[T[i]], tw, th, mips, buf, z, img, idb, y0, y1, W, lod, .02 if blend else .4, blend, i, tint[i])


@njit(cache=True, parallel=True)
def _sun(img, z, idb, qdir, Rt, eye, k, W, H, ortho, G, org, block, sun, strength, warm, cool):
    """日差しの影（画素ごとに太陽へ向けて格子をたどる）。完成予想図用"""
    for y in prange(H):
        for x in range(W):
            if z[y, x] <= 0:
                continue
            if ortho:
                d = 1e4 - z[y, x]
                c0, c1 = (x + .5 - W * .5) / k, -(y + .5 - H * .5) / k
            else:
                d = 1 / z[y, x]
                c0, c1 = (x + .5 - W * .5) / k * d, -(y + .5 - H * .5) / k * d
            p = np.zeros(3)
            for a in range(3):
                p[a] = eye[a] + Rt[a, 0] * c0 + Rt[a, 1] * c1 + Rt[a, 2] * d - org[a]
            n = qdir[idb[y, x]]
            ndl = n[0] * sun[0] + n[1] * sun[1] + n[2] * sun[2]
            lit = 1. if ndl > .02 else 0.
            if lit > 0:
                for a in range(3):
                    p[a] += n[a] * .3 + sun[a] * .02
                for step in range(90):
                    ix, iy, iz = int(math.floor(p[0])), int(math.floor(p[1])), int(math.floor(p[2]))
                    if ix < 0 or iy < 0 or iz < 0 or ix >= G.shape[0] or iy >= G.shape[1] or iz >= G.shape[2]:
                        break
                    s = G[ix, iy, iz]
                    if s >= 0 and block[s] and (block[s] == 1 or step > 9):   # 2=斜面: すぐ隣の段で自分に影を落とさない
                        lit = 0.
                        break
                    for a in range(3):
                        p[a] += sun[a] * .35
            g = lit * min(1., ndl * 1.4)
            for a in range(3):
                img[y, x, a] *= (1 - strength * (1 - g)) * (cool[a] * (1 - g) + warm[a] * g)


# ---- 本体 -----------------------------------------------------------------------
SKY = {'day': ((.47, .65, 1.0), (.75, .85, 1.0), 1.0), 'dusk': ((.25, .30, .52), (.98, .62, .38), .62), 'night': ((.02, .03, .07), (.06, .08, .15), .2)}
_texbuf = {}


def _textures(pk):
    if _texbuf.get('n') == (id(pk), len(pk.tex)):
        return _texbuf['v']
    off, wh, chunks, pos = np.zeros((len(pk.tex), 6), np.int64), np.zeros((len(pk.tex), 3), np.int64), [], 0
    for i, a in enumerate(pk.tex):
        a = a.astype(np.float32) / 255
        wh[i, 0], wh[i, 1] = a.shape[1], a.shape[0]
        for l in range(6):
            off[i, l] = pos
            chunks.append(a.reshape(-1))
            pos += a.size
            wh[i, 2] = l + 1
            if min(a.shape[:2]) < 2 or l == 4:
                break
            h, w = a.shape[0] // 2 * 2, a.shape[1] // 2 * 2
            q = a[:h, :w].reshape(h // 2, 2, w // 2, 2, 4)
            al = q[..., 3:].sum((1, 3))
            a = np.concatenate([(q[..., :3] * q[..., 3:]).sum((1, 3)) / np.maximum(al, 1e-6), al / 4], -1)
    _texbuf['v'] = (off, wh, np.concatenate(chunks))
    _texbuf['n'] = (id(pk), len(pk.tex))
    return _texbuf['v']


def dump(blocks, path):
    """実機に同じ物を建てるための書き出し（dev.kiso.ninkai.dev.blocks.BlockStage#build が読む）"""
    pal, out = {}, []
    for (x, y, z), t in blocks.items():
        if t:
            out.append([int(x), int(y), int(z), pal.setdefault(t if ':' in t.split('[')[0] else 'minecraft:' + t, len(pal))])
    with open(path, 'w', encoding='utf-8') as f:
        json.dump({'palette': list(pal), 'blocks': out}, f)


def render(blocks, camera=None, size=(1280, 720), time='day', ss=2, bg=None, fog=0.0, sun=False, sun_dir=(-.45, .8, .4), info=None):
    """blocks: {(x,y,z): 'id[状態]'}。返り値は PIL.Image。fog=1ブロックあたりの霞み(0.004くらい)。info に dict を渡すと統計を返す"""
    pk, camera = pack(), camera or iso()
    keys, S, B = {}, np.empty(len(blocks), np.int64), np.empty((len(blocks), 3), np.int64)
    n = 0
    for p, t in blocks.items():
        if t is None or t in AIR or t == 'air':
            continue
        S[n] = keys.setdefault(t, len(keys))
        B[n] = p
        n += 1
    S, B = S[:n], B[:n]
    tb = Table(pk, [pk.state(t) for t in keys])
    org = B.min(0) - 2
    G = np.full(tuple(B.max(0) - org + 3), -1, np.int32)
    G[tuple((B - org).T)] = S
    q = tb.q
    args = (B, S, G, org, tb.part0, tb.multi, tb.pvar, tb.vw, tb.vq, q.cull, q.when, q.skin, q.d, q.tex, tb.own, tb.occ, tb.sturdy, tb.skip, tb.skin)
    e = np.empty(0, np.int64)
    m = _collect(*args, e, e, e, False)
    iq, ib, it = (np.empty(m, np.int64) for _ in range(3))
    _collect(*args, iq, ib, it, True)

    f = SKY[time][2] if isinstance(time, str) else float(time)
    L = _light(G, tb.op, tb.emit, tb.occ, 15)
    col = np.empty((m, 4, 3))
    _shade(iq, ib, B, org, S, G, q.P, q.d, q.tone, q.ao, q.glow, q.lit, tb.aodark, tb.solid, L, lightmap(f), col)
    tint = np.ones((m, 3))
    ti = np.nonzero(q.tint[iq] >= 0)[0]
    c = tb.tint[S[ib[ti]]]
    tint[ti] = np.stack([c >> 16 & 255, c >> 8 & 255, c & 255], -1) / 255

    W, H = size[0] * ss, size[1] * ss
    P = q.P[iq] + B[ib][:, None]
    if camera.fov:
        k = H / 2 / math.tan(math.radians(camera.fov) / 2)
        V = (P - camera.eye) @ camera.R.T
        V[..., :2] *= k
        eye, near = camera.eye, .05
    else:
        a = P.reshape(-1, 3) @ camera.R.T
        lo, hi = a.min(0), a.max(0)
        ctr = np.asarray(camera.center, float) @ camera.R.T if camera.center is not None else (lo + hi) / 2
        k = camera.scale * ss if camera.scale else min(W / (hi[0] - lo[0]), H / (hi[1] - lo[1])) * .94 * camera.zoom
        ctr = np.array([ctr[0], ctr[1], lo[2] - 1])
        eye = ctr @ camera.R
        V = (a - ctr).reshape(P.shape)
        V[..., :2] *= k
        near = 0
    # 裏向きの面を捨てる
    nrm = np.cross(P[:, 2] - P[:, 0], P[:, 3] - P[:, 1])
    nl = np.linalg.norm(nrm, axis=1, keepdims=True)
    nrm /= np.maximum(nl, 1e-9)
    face = ((P[:, 0] - camera.eye) * nrm).sum(1) < 0 if camera.fov else nrm @ camera.R[2] < 0
    off, wh, buf = _textures(pk)
    trans = np.array([((a[..., 3] > 12) & (a[..., 3] < 243)).mean() > .1 for a in pk.tex])[it]
    top, bot, _ = SKY[time] if isinstance(time, str) else SKY['day']
    if bg is None:
        g = np.linspace(0, 1, H)[:, None, None] ** 1.5
        img = np.broadcast_to(np.array(top) * (1 - g) + np.array(bot) * g, (H, W, 3)).copy()
    else:
        img = np.broadcast_to(np.array(bg, float) / (255 if max(bg) > 1 else 1), (H, W, 3)).copy()
    z, idb = np.zeros((H, W)), np.zeros((H, W), np.int64)
    dep = V[..., 2].mean(1)
    o1 = np.nonzero(face & ~trans)[0]
    o1 = o1[np.argsort(dep[o1])]
    o2 = np.nonzero(trans & face)[0]
    o2 = o2[np.argsort(-dep[o2])]
    r = lambda o, bl: _raster(V, q.UV[iq], col, it, tint, off, wh, buf, o, bl, W, H, z, img, idb, near, camera.fov is None, 16)
    r(o1, False)
    if sun:
        s = np.array(sun_dir, float) / np.linalg.norm(sun_dir)
        block = np.array([(2 if st.info and st.info.slope else 1) if t.any() else 0 for t, st in zip(tb.full, (pk.state(t) for t in keys))])
        warm, cool = ((1.12, 1.03, .90), (.86, .93, 1.12)) if time != 'dusk' else ((1.35, .98, .68), (.80, .84, 1.12))
        _sun(img, z, idb, nrm, camera.R.T, np.asarray(eye, float), k, W, H, camera.fov is None, G, org, block, s, .42, np.array(warm), np.array(cool))
    if fog and camera.fov:
        d = np.where(z > 0, 1 / np.maximum(z, 1e-9), 0)
        a = (1 - np.exp(-(d * fog) ** 1.5))[..., None]
        img = img * (1 - a) + np.array(bot) * a
    r(o2, True)
    img = np.clip(img, 0, 1).reshape(size[1], ss, size[0], ss, 3).mean((1, 3))
    if info is not None:
        info.update(blocks=n, quads=m, states=len(keys), warn=sorted(pk.warn))
    if pk.warn:
        print('[scene]', *sorted(pk.warn)[:20], sep='\n  ')
        pk.warn.clear()
    return Image.fromarray((img * 255 + .5).astype(np.uint8))


# ---- 並べる道具 ------------------------------------------------------------------
def settle(blocks):
    """隣との関係で決まる状態（階段・屋根の角、柵・欄干・塀・板ガラスのつながり、畳の縁など）を実機と同じ規則で埋める"""
    from blocks import kinds
    return kinds.settle(blocks, pack())


def box(a, b, state, hollow=False):
    """直方体。a,b を含む"""
    (x0, y0, z0), (x1, y1, z1) = np.minimum(a, b), np.maximum(a, b)
    o = {}
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                if not hollow or x in (x0, x1) or z in (z0, z1):
                    o[x, y, z] = state
    return o


def sheet(images, cols=3, labels=None, pad=6, bg=(28, 26, 32)):
    """絵を並べて1枚にする"""
    from PIL import ImageDraw
    images = [i.convert('RGB') for i in images]
    w, h = max(i.width for i in images), max(i.height for i in images)
    rows = (len(images) + cols - 1) // cols
    top = 14 if labels else 0
    out = Image.new('RGB', (cols * (w + pad) + pad, rows * (h + pad + top) + pad), bg)
    d = ImageDraw.Draw(out)
    for k, im in enumerate(images):
        x, y = pad + (k % cols) * (w + pad), pad + (k // cols) * (h + pad + top)
        if labels:
            d.text((x, y), str(labels[k]), fill=(230, 220, 200))
        out.paste(im, (x, y + top))
    return out


__all__ = ['render', 'iso', 'persp', 'settle', 'box', 'sheet', 'reset', 'pack', 'DIRS']
