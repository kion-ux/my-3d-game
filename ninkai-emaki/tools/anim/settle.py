"""印の当たりを整える: 作者が決めた姿勢からなるべく離れずに、めり込みを消し、触れるべき所を触れさせる。"""
import hashlib
import json
from pathlib import Path
import numpy as np
from numba import njit, prange
from scipy.optimize import minimize
import handrig as R

NAMES = [n for n, *_ in R.capsules({f: [0, 0, 0, 0] for f in R.FINGERS})]
_L = np.array([R.LEN[f] for f in R.FINGERS]); _R = np.array([R.RAD[f] for f in R.FINGERS])
_P = np.array([R.THUMB_CMC] + [R.MCP[f] for f in R.FINGERS[1:]])
_caps0 = R.capsules({f: [0, 0, 0, 0] for f in R.FINGERS})
_PA = np.array([c[1] for c in _caps0[15:]]); _PB = np.array([c[2] for c in _caps0[15:]])
RADII = np.array([c[3] for c in _caps0])
_TB = R.rx(R.THUMB_SPLAY) @ R.ry(R.THUMB_ROLL)


@njit(cache=True)
def _rot(ax, d):
    a = d * np.pi / 180
    c, s = np.cos(a), np.sin(a)
    m = np.eye(3)
    i, j = (ax + 1) % 3, (ax + 2) % 3
    m[i, i] = c; m[j, j] = c; m[i, j] = -s; m[j, i] = s
    return m


@njit(cache=True)
def fk(v, L, Rd, P, PA, PB, TB):
    """v[20] → 19本のカプセルの端点（右手の局所座標）"""
    out = np.zeros((19, 2, 3))
    for f in range(5):
        a = v[f * 4:f * 4 + 4]
        if f == 0:
            M = _rot(0, -a[0]) @ _rot(1, a[3]) @ TB
            b1, b2, ax = a[1] * .45 + a[2], a[1], 0
        else:
            M = _rot(0, a[3]) @ _rot(2, -a[0])
            b1, b2, ax = a[1], a[2], 2
        p = P[f].copy()
        for j in range(3):
            if j == 1:
                M = M @ _rot(ax, -b1)
            elif j == 2:
                M = M @ _rot(ax, -b2)
            e = L[f, j] - (Rd[f, 3] * .9 if j == 2 else 0.)
            q = p - M[:, 1] * e
            out[f * 3 + j, 0] = p; out[f * 3 + j, 1] = q
            p = p - M[:, 1] * L[f, j]
    out[15:, 0] = PA; out[15:, 1] = PB
    return out


@njit(cache=True, fastmath=True)
def seg(p1, q1, p2, q2):
    ax, ay, az = q1[0] - p1[0], q1[1] - p1[1], q1[2] - p1[2]
    bx, by, bz = q2[0] - p2[0], q2[1] - p2[1], q2[2] - p2[2]
    rx, ry, rz = p1[0] - p2[0], p1[1] - p2[1], p1[2] - p2[2]
    a, e, f = ax * ax + ay * ay + az * az, bx * bx + by * by + bz * bz, bx * rx + by * ry + bz * rz
    c, b = ax * rx + ay * ry + az * rz, ax * bx + ay * by + az * bz
    den = a * e - b * b
    s = min(1., max(0., (b * f - c * e) / den)) if den > 1e-9 else 0.
    t = (b * s + f) / e
    if t < 0:
        t, s = 0., min(1., max(0., -c / a))
    elif t > 1:
        t, s = 1., min(1., max(0., (b - c) / a))
    x, y, z = rx + ax * s - bx * t, ry + ay * s - by * t, rz + az * s - bz * t
    return np.sqrt(x * x + y * y + z * z + 1e-12)


@njit(cache=True)
def euler(r):
    return _rot(2, r[2]) @ _rot(1, r[1]) @ _rot(0, r[0])


@njit(cache=True)
def place(caps, r, p, left):
    M = euler(r)
    out = np.zeros_like(caps)
    for i in range(19):
        for k in range(2):
            v = caps[i, k].copy()
            if left:
                v[0] = -v[0]
            out[i, k] = M @ v + p
    return out


@njit(cache=True)
def cost(x, x0, w, sym, contacts, slack, L, Rd, P, PA, PB, TB, RR):
    a = fk(x[6:26], L, Rd, P, PA, PB, TB)
    A = place(a, x[3:6], x[0:3], False)
    if sym:
        y = x[0:26].copy()
        y[0] = -y[0]; y[4] = -y[4]; y[5] = -y[5]
        # 左手は鏡像。局所形状も鏡像なので指の値はそのまま
        b = a
    else:
        y = x[26:52]
        b = fk(y[6:26], L, Rd, P, PA, PB, TB)
    B = place(b, y[3:6], y[0:3], True)
    c = (((x - x0) * w) ** 2).sum()
    for i in range(19):
        for j in range(19):
            d = seg(A[i, 0], A[i, 1], B[j, 0], B[j, 1]) - RR[i] - RR[j] + slack
            if d < 0:
                c += 60 * d * d
    for cap in (a, b):
        for i in range(1, 3):                       # 自分の親指と他の指
            for j in range(3, 15):
                d = seg(cap[i, 0], cap[i, 1], cap[j, 0], cap[j, 1]) - RR[i] - RR[j] + slack
                if d < 0:
                    c += 60 * d * d
        for f in range(1, 4):                       # 隣り合う指
            for j in range(1, 3):
                d = seg(cap[f * 3 + j, 0], cap[f * 3 + j, 1], cap[f * 3 + 3 + j, 0], cap[f * 3 + 3 + j, 1]) - RR[f * 3 + j] - RR[f * 3 + 3 + j] + slack
                if d < 0:
                    c += 40 * d * d
        if sym:
            break
    for k in range(len(contacts)):
        i, j = int(contacts[k, 0]), int(contacts[k, 1])
        d = seg(A[i, 0], A[i, 1], B[j, 0], B[j, 1]) - RR[i] - RR[j]
        if contacts[k, 3] > 0:                      # 同じ手の指どうし（親指と人差し指の輪など）
            for cap in (a, b):
                e = seg(cap[i, 0], cap[i, 1], cap[j, 0], cap[j, 1]) - RR[i] - RR[j]
                if e > 0:
                    c += contacts[k, 2] * e * e
            continue
        if d > 0:
            c += contacts[k, 2] * d * d
    return c


@njit(cache=True, parallel=True)
def grad(x, x0, w, sym, contacts, slack, L, Rd, P, PA, PB, TB, RR):
    g = np.zeros(len(x))
    for i in prange(len(x)):
        y = x.copy()
        e = 1e-4 if i % 26 < 3 else 4e-3
        y[i] += e
        hi = cost(y, x0, w, sym, contacts, slack, L, Rd, P, PA, PB, TB, RR)
        y[i] -= 2 * e
        g[i] = (hi - cost(y, x0, w, sym, contacts, slack, L, Rd, P, PA, PB, TB, RR)) / (2 * e)
    return g


def settle(*args, **kw):
    """計算が重いので、入力が同じなら前回の結果を使う（.cache は git に入れない）"""
    here = Path(__file__).resolve()
    key = hashlib.sha1((repr((args, kw)) + here.read_text() + (here.parent / 'handrig.py').read_text()).encode()).hexdigest()
    f = here.parent / '.cache' / (key + '.json')
    if not f.exists():
        f.parent.mkdir(exist_ok=True)
        f.write_text(json.dumps(_settle(*args, **kw)))
    return json.loads(f.read_text())


def _settle(r, l, sr, sl, contacts=(), sym=False, slack=.03):
    """r/l: {'pos','rot'}。戻り値は同じ構造（指の値も調整済み）"""
    enc = lambda h, s: np.concatenate([h['pos'], h['rot'], np.concatenate([s[f] for f in R.FINGERS])])
    x0 = enc(r, sr) if sym else np.concatenate([enc(r, sr), enc(l, sl)])
    one = np.concatenate([np.full(3, .55), np.full(3, .030), np.full(20, .012)])
    one[6:10] = .008                                       # 親指は動かしやすく
    w = one if sym else np.concatenate([one, one])
    cs = np.array([[NAMES.index(a), NAMES.index(b.lstrip('='))  , 3.0, float(b[0] == '=')] for a, b in contacts]) if contacts else np.zeros((0, 4))
    args = (x0, w, sym, cs, slack, _L, _R, _P, _PA, _PB, _TB, RADII)
    x = x0.copy()
    # 角度と長さで桁が違うので、重みで割った空間で解く
    fn = lambda z: cost(x0 + z / w, *args)
    jac = lambda z: grad(x0 + z / w, *args) / w
    x = x0 + minimize(fn, np.zeros_like(x0), jac=jac, method='L-BFGS-B', options=dict(maxiter=140)).x / w

    def dec(v):
        return {'pos': [round(float(a), 3) for a in v[:3]], 'rot': [round(float(a), 2) for a in v[3:6]]}, \
               {f: [round(float(a), 1) for a in v[6 + 4 * i:10 + 4 * i]] for i, f in enumerate(R.FINGERS)}
    a, sa = dec(x)
    if sym:
        b = {'pos': [-a['pos'][0], *a['pos'][1:]], 'rot': [a['rot'][0], -a['rot'][1], -a['rot'][2]]}
        return a, b, sa, sa
    b, sb = dec(x[26:])
    return a, b, sa, sb
