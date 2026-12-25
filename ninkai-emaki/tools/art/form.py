"""立体の部品。灯籠・提灯・鐘・狛犬など、箱では作れない形を Mesh へ描き足す。

    m = Mesh({...})
    lathe(m, [(r, y, v), …], 'w', n=12)            上から下へ並べた輪郭を回す（丸い胴・鐘・宝珠）。u=8 が正面(北)
    prism(m, [(a, y, v), …], 'w', n=6)             角のある胴。a=中心から面まで。面ごとに平らな陰影、絵は面の中央が u=8
    kasa(m, [(a, y), …], 'w', n=6, lift=…)         反りのある笠・屋根（角が持ち上がる）
    window(m, n, a, y0, y1, w, h0, h1, d, 'w')     窓の開いた胴（窓の内側の厚みつき）
    obox(m, c, size, 'w', R)                       傾けた箱。絵は位置どおり 1px=1
    tube(m, 点の列, 太さ, 'w')                     縄・鎖の輪・渦巻き
    blob(m, c, (rx, ry, rz), 'w', R)               丸い塊
    sheet(m, 点の格子, 'w', uv)                    薄い布や紙（両面）
長さはすべて px。R は rot(x, y, z)（度）。UV が絵の縁をまたぐ面は自動で内側へずらす。
tall(m, n) は高い形を 1 ブロックごとに切り分ける。
"""
import numpy as np

from .model import ALL, Mesh

TAU = 2 * np.pi


def rot(x=0, y=0, z=0):
    a, b, c = np.radians([x, y, z])
    X = np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])
    Y = np.array([[np.cos(b), 0, np.sin(b)], [0, 1, 0], [-np.sin(b), 0, np.cos(b)]])
    Z = np.array([[np.cos(c), -np.sin(c), 0], [np.sin(c), np.cos(c), 0], [0, 0, 1]])
    return Y @ X @ Z


def fit(uv):
    """0..16 に収まるよう、面ごとに絵を丸ごとずらす"""
    uv = np.array(uv, float)
    for k in (0, 1):
        lo, hi = uv[:, k].min(), uv[:, k].max()
        if lo < -1e-6 or hi > 16 + 1e-6:
            s = -np.floor(lo / 16) * 16
            lo, hi = lo + s, hi + s
            uv[:, k] += s + min(0, 16 - hi)
            if hi - lo > 16:
                uv[:, k] = (uv[:, k] - uv[:, k].min()) * 16 / (hi - lo)
    return uv


def quad(m, P, uv, tex, N=None, **kw):
    """外から見て 左上→左下→右下→右上。潰れた辺は三角にする。kw の skin 等は Mesh.quad と同じ"""
    P, uv = np.array(P, float), fit(uv)
    c = np.cross(P[2] - P[0], P[3] - P[1])
    if np.linalg.norm(c) < 1e-4:
        return
    m.quad(np.c_[P, uv], tex, normals=N, ao=kw.pop('ao', False), **kw)


def _ang(u):
    t = TAU * (u / 16 - .5)
    return np.array([-np.sin(t), 0, -np.cos(t)])


def lathe(m, prof, tex, n=12, c=(8, 8), u=(0, 16), smooth=True, sharp=50, sx=1., sz=1., vscale=None, **kw):
    """prof=[(半径, y, v)] 上から下。v を省くと y から決める（1px=1）"""
    pr = [(p[0], p[1], p[2] if len(p) > 2 else 16 - p[1]) for p in prof]
    seg = []
    for (r0, y0, _), (r1, y1, _) in zip(pr[:-1], pr[1:]):
        d = np.array([y0 - y1, r1 - r0], float)          # (外向き, 上向き)
        seg.append(d / max(np.linalg.norm(d), 1e-9))
    cs = np.cos(np.radians(sharp))
    for i in range(len(seg)):
        (r0, y0, v0), (r1, y1, v1) = pr[i], pr[i + 1]
        n0 = seg[i] + seg[i - 1] if i and seg[i] @ seg[i - 1] > cs else seg[i]
        n1 = seg[i] + seg[i + 1] if i + 1 < len(seg) and seg[i] @ seg[i + 1] > cs else seg[i]
        for k in range(n):
            ua, ub = u[0] + (u[1] - u[0]) * k / n, u[0] + (u[1] - u[0]) * (k + 1) / n
            a, b = _ang(16 * k / n), _ang(16 * (k + 1) / n)
            S = np.array([sx, 1, sz])
            pt = lambda d, r, y: np.array([c[0], y, c[1]]) + d * r * S
            nr = lambda d, q: d * q[0] / S + np.array([0, q[1], 0])
            P = [pt(a, r0, y0), pt(a, r1, y1), pt(b, r1, y1), pt(b, r0, y0)]
            uv = [(ua, v0), (ua, v1), (ub, v1), (ub, v0)]
            if r0 < 1e-3 or r1 < 1e-3:                       # 頂点: 絵は扇形に
                pass
            N = [nr(a, n0), nr(a, n1), nr(b, n1), nr(b, n0)] if smooth else [nr(_ang(16 * (k + .5) / n), seg[i])] * 4
            quad(m, P, uv, tex, N, **kw)
    return m


def disc(m, r, y, tex, n=12, c=(8, 8), up=True, flat=0., **kw):
    """丸いふた。絵は位置どおり"""
    ps = [np.array([c[0], y, c[1]]) + _ang(16 * k / n) * r for k in range(n)]
    for k in range(0, n, 1):
        a, b, o = ps[k], ps[(k + 1) % n], np.array([c[0], y + flat, c[1]])
        P = [o, a, b, o] if up else [o, b, a, o]
        quad(m, P, [(p[0], p[2]) for p in P], tex, **kw)
    return m


def _corner(n, k, a, c):
    """正 n 角形（面 0 が北）。面 k の左端と右端（外から見て）"""
    t = TAU * k / n
    f, s = np.array([-np.sin(t), 0, -np.cos(t)]), np.array([-np.cos(t), 0, np.sin(t)])
    h = a * np.tan(np.pi / n)
    o = np.array([c[0], 0, c[1]])
    return f, s, o, h


def prism(m, prof, tex, n=6, c=(8, 8), faces=None, uc=8., us=1., tone=1., **kw):
    """us=横の絵の縮尺（小さな面に絵を丸ごと入れる時に使う）"""
    pr = [(p[0], p[1], p[2] if len(p) > 2 else 16 - p[1]) for p in prof]
    for k in range(n) if faces is None else faces:
        f, s, o, _ = _corner(n, k, 1, c)
        for (a0, y0, v0), (a1, y1, v1) in zip(pr[:-1], pr[1:]):
            h0, h1 = a0 * np.tan(np.pi / n), a1 * np.tan(np.pi / n)
            Y = np.array([0, 1, 0])
            P = [o + f * a0 - s * h0 + Y * y0, o + f * a1 - s * h1 + Y * y1, o + f * a1 + s * h1 + Y * y1, o + f * a0 + s * h0 + Y * y0]
            quad(m, P, [(uc - h0 * us, v0), (uc - h1 * us, v1), (uc + h1 * us, v1), (uc + h0 * us, v0)], tex, tone=tone if tone != 1 else None, **kw)
    return m


def plate(m, a, y, tex, n=6, c=(8, 8), up=True, **kw):
    """正 n 角形のふた"""
    o = np.array([c[0], y, c[1]])
    for k in range(n):
        f, s, _, h = _corner(n, k, a, c)
        A, B = o + f * a - s * h, o + f * a + s * h
        P = [o, A, B, o] if up else [o, B, A, o]
        quad(m, P, [(p[0], p[2]) for p in P], tex, **kw)
    return m


def slab(m, a0, a1, y0, y1, tex, n=6, c=(8, 8), top=None, bottom=True, **kw):
    """角形の台（y1 が上。a0=下の広さ a1=上の広さ）"""
    prism(m, [(a1, y1), (a0, y0)], tex, n, c, **kw)
    plate(m, a1, y1, top or tex, n, c, True, **kw)
    if bottom:
        plate(m, a0, y0, tex, n, c, False, **{**kw, 'tone': .8})
    return m


def kasa(m, prof, tex, n=6, c=(8, 8), lift=0., power=4, k=4, thick=1.2, under=None, edge=None, smooth=True, close=True, vs=1., fall=2., **kw):
    """反りのある笠。prof=[(a, y)] 上(中心側)から軒先へ。lift=角の持ち上がり(px)。軒先に厚みと裏を付ける"""
    amax = prof[-1][0]
    L = lambda a, t: lift * (a / amax) ** fall * abs(t) ** power
    pt = lambda f, s, o, a, y, t: o + f * a + s * t * a * np.tan(np.pi / n) + np.array([0, y + L(a, t), 0])
    ts = np.linspace(-1, 1, 2 * (k // 2) + 1)
    v = [0.]
    for (a0, y0), (a1, y1) in zip(prof[:-1], prof[1:]):
        v.append(v[-1] + np.hypot(a1 - a0, y1 - y0) * vs)

    def nrm(f, s, o, i, t, seg):
        # 数値で接線をとる
        (a0, y0), (a1, y1) = prof[seg], prof[seg + 1]
        a, y = prof[i]
        e = .02
        slope = (y1 - y0) / (a1 - a0) if abs(a1 - a0) > 1e-6 else -9
        if smooth and 0 < i < len(prof) - 1:
            (b0, z0), (b1, z1) = prof[i - 1], prof[i + 1]
            slope = (z1 - z0) / (b1 - b0) if abs(b1 - b0) > 1e-6 else slope
        da = pt(f, s, o, a + e, y + slope * e, t) - pt(f, s, o, a, y, t)
        dt = pt(f, s, o, max(a, .3), y, t + e) - pt(f, s, o, max(a, .3), y, t - e)
        q = np.cross(da, dt)
        q = q if q[1] >= 0 else -q
        return q / np.linalg.norm(q)
    for q in range(n):
        f, s, o, _ = _corner(n, q, 1, c)
        for i in range(len(prof) - 1):
            (a0, y0), (a1, y1) = prof[i], prof[i + 1]
            for t0, t1 in zip(ts[:-1], ts[1:]):
                P = [pt(f, s, o, a0, y0, t0), pt(f, s, o, a1, y1, t0), pt(f, s, o, a1, y1, t1), pt(f, s, o, a0, y0, t1)]
                w = np.tan(np.pi / n)
                uv = [(8 + t0 * a0 * w, v[i]), (8 + t0 * a1 * w, v[i + 1]), (8 + t1 * a1 * w, v[i + 1]), (8 + t1 * a0 * w, v[i])]
                quad(m, P, uv, tex, [nrm(f, s, o, i, t0, i), nrm(f, s, o, i + 1, t0, i), nrm(f, s, o, i + 1, t1, i), nrm(f, s, o, i, t1, i)], **kw)
        a, y = prof[-1]
        for t0, t1 in zip(ts[:-1], ts[1:]):               # 軒先の厚みと裏
            A, B = pt(f, s, o, a, y, t0), pt(f, s, o, a, y, t1)
            D = np.array([0, thick, 0])
            w = a * np.tan(np.pi / n)
            quad(m, [A, A - D, B - D, B], [(8 + t0 * w, 8), (8 + t0 * w, 8 + thick), (8 + t1 * w, 8 + thick), (8 + t1 * w, 8)], edge or tex, [f + [0, .15, 0]] * 4, **kw)
            if close:
                b = a * .30
                A2, B2 = pt(f, s, o, b, y, t0) - D, pt(f, s, o, b, y, t1) - D
                A2[1] = B2[1] = y - thick
                P = [A - D, A2, B2, B - D]
                quad(m, P, [(p[0], p[2]) for p in P], under or tex, **{**kw, 'tone': .82})
    return m


def window(m, n, a, y0, y1, w, h0, h1, d, tex, inner=None, c=(8, 8), faces=None, blank=(), vo=0., **kw):
    """窓の開いた角形の胴。w=窓の幅 h0..h1=窓の高さ d=壁の厚み。blank=窓を開けない面"""
    Y = np.array([0, 1, 0])
    for k in range(n) if faces is None else faces:
        f, s, o, h = _corner(n, k, a, c)
        pt = lambda x, y, z=0.: o + f * (a - z) + s * x + Y * y
        def put(x0, x1, b0, b1):
            quad(m, [pt(x0, b1), pt(x0, b0), pt(x1, b0), pt(x1, b1)], [(8 + x0, 16 - b1 + vo), (8 + x0, 16 - b0 + vo), (8 + x1, 16 - b0 + vo), (8 + x1, 16 - b1 + vo)], tex, **kw)
        if k in blank:
            put(-h, h, y0, y1)
            continue
        W = w / 2
        put(-h, h, h1, y1)
        put(-h, h, y0, h0)
        put(-h, -W, h0, h1)
        put(W, h, h0, h1)
        g = dict(kw, tone=.8)
        i = inner or tex
        q = lambda P, **e: quad(m, P, [(0, 0), (0, h1 - h0), (d, h1 - h0), (d, 0)], i, **{**g, **e})
        q([pt(-W, h1), pt(-W, h0), pt(-W, h0, d), pt(-W, h1, d)], tone=.72)
        q([pt(W, h1, d), pt(W, h0, d), pt(W, h0), pt(W, h1)], tone=.72)
        quad(m, [pt(-W, h0, d), pt(-W, h0), pt(W, h0), pt(W, h0, d)], [(0, 0), (0, d), (w, d), (w, 0)], i, **kw)
        quad(m, [pt(-W, h1), pt(-W, h1, d), pt(W, h1, d), pt(W, h1)], [(0, 0), (0, d), (w, d), (w, 0)], i, **g)
    return m


FACES = {  # 面: (法線, 右, 下) 外から見て
    'north': ((0, 0, -1), (-1, 0, 0), (0, -1, 0)), 'south': ((0, 0, 1), (1, 0, 0), (0, -1, 0)), 'west': ((-1, 0, 0), (0, 0, 1), (0, -1, 0)),
    'east': ((1, 0, 0), (0, 0, -1), (0, -1, 0)), 'up': ((0, 1, 0), (1, 0, 0), (0, 0, 1)), 'down': ((0, -1, 0), (1, 0, 0), (0, 0, -1)),
}


def obox(m, c, size, tex, R=None, faces=ALL, uv=None, off=(0, 0), taper=1., tdir=1, skip=(), **kw):
    """c=中心 size=(幅,高さ,奥行)。taper=上の面の広さの倍率。uv={面:(u0,v0,u1,v1)}。tex は名前か {面:名前, 'side':…, 'all':…}"""
    c, s, R = np.array(c, float), np.array(size, float) / 2, np.eye(3) if R is None else R
    for f in faces:
        if f in skip:
            continue
        n, r, d = (np.array(x, float) for x in FACES[f])
        P, U = [], []
        for a, b in ((-1, -1), (-1, 1), (1, 1), (1, -1)):
            p = (n + r * a + d * b) * s
            k = taper if p[1] * tdir > 0 else 1.
            q = p * np.array([k, 1, k])
            P.append(R @ q + c)
            U.append((8 + off[0] + (r * a * s).sum(), 8 + off[1] + (d * b * s).sum()))
        if uv and (f in uv or 'all' in uv):
            u0, v0, u1, v1 = uv.get(f, uv.get('all'))
            U = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
        t = tex if isinstance(tex, str) else tex.get(f, tex.get('side') if f not in ('up', 'down') else None) or tex.get('all')
        quad(m, P, U, t, **kw)
    return m


def tube(m, pts, r, tex, n=6, ends=True, vs=1., us=None, uoff=0., voff=0., squash=1., **kw):
    """点の列に沿う管。r は数か列。絵は u=長さの向き v=周り（縄の撚り向き）。us=長さ方向の縮尺"""
    pts = np.array(pts, float)
    r = np.full(len(pts), float(r)) if np.isscalar(r) else np.array(r, float)
    T = np.gradient(pts, axis=0)
    T /= np.maximum(np.linalg.norm(T, axis=1, keepdims=True), 1e-9)
    a = np.array([0, 1, 0]) if abs(T[0][1]) < .9 else np.array([1, 0, 0])
    A = np.cross(T[0], a)
    A /= np.linalg.norm(A)
    fr = []
    for t in T:
        A = A - t * (A @ t)
        A /= np.linalg.norm(A)
        fr.append((A.copy(), np.cross(t, A)))
    L = np.r_[0, np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))] * (us or 1.)
    ring = lambda i, k: (np.cos(TAU * k / n) * fr[i][0], np.sin(TAU * k / n) * fr[i][1] * squash)
    for i in range(len(pts) - 1):
        for k in range(n):
            N = [sum(ring(j, q)) for j, q in ((i, k), (i, k + 1), (i + 1, k + 1), (i + 1, k))]
            P = [pts[i] + N[0] * r[i], pts[i] + N[1] * r[i], pts[i + 1] + N[2] * r[i + 1], pts[i + 1] + N[3] * r[i + 1]]
            w = TAU * max(r.max(), .3) / n * vs
            uv = [(uoff + L[i], voff + k * w), (uoff + L[i], voff + (k + 1) * w), (uoff + L[i + 1], voff + (k + 1) * w), (uoff + L[i + 1], voff + k * w)]
            s = np.cross(P[2] - P[0], P[3] - P[1]) @ sum(N)
            if s < 0:
                P, uv, N = P[::-1], uv[::-1], N[::-1]
            quad(m, P, uv, tex, N, **kw)
    if ends:
        for i, g in ((0, -1), (len(pts) - 1, 1)):
            if r[i] < .05:
                continue
            ps = [pts[i] + sum(ring(i, k)) * r[i] for k in range(n)]
            for k in range(n):
                P = [pts[i], ps[k], ps[(k + 1) % n], pts[i]]
                if np.cross(P[1] - P[0], P[2] - P[0]) @ T[i] * g < 0:
                    P = [P[0], P[2], P[1], P[0]]
                quad(m, P, [(8, 8), (8 + r[i], 8), (8, 8 + r[i]), (8, 8)], tex, **kw)
    return m


def blob(m, c, r, tex, R=None, nu=10, nv=6, cut=None, bump=None, **kw):
    """丸い塊。絵は法線の向きの平面から貼る。bump(方向)→半径の倍率。cut=(v0,v1) 緯度の範囲 0..1"""
    c, r, R = np.array(c, float), np.array(r if np.ndim(r) else (r,) * 3, float), np.eye(3) if R is None else R
    v0, v1 = cut or (0, 1)

    def pt(i, j):
        a, b = TAU * i / nu, np.pi * (v0 + (v1 - v0) * j / nv)
        d = np.array([-np.sin(a) * np.sin(b), np.cos(b), -np.cos(a) * np.sin(b)])
        k = bump(d) if bump else 1.
        return R @ (d * r * k) + c, R @ (d / r)
    for j in range(nv):
        for i in range(nu):
            Q = [pt(i, j), pt(i, j + 1), pt(i + 1, j + 1), pt(i + 1, j)]
            P = np.array([q[0] for q in Q])
            planar(m, P, tex, [q[1] for q in Q], **kw)
    return m


def planar(m, P, tex, N=None, **kw):
    """絵を、面の向きに一番近い平面から位置どおりに貼る"""
    P = np.array(P, float)
    n = np.cross(P[2] - P[0], P[3] - P[1])
    k = int(np.argmax(abs(n)))
    uv = {0: lambda p: ((16 - p[2]) if n[0] > 0 else p[2], 16 - p[1]), 1: lambda p: (p[0], p[2]), 2: lambda p: (p[0] if n[2] > 0 else 16 - p[0], 16 - p[1])}[k]
    quad(m, P, [uv(p) for p in P], tex, N, **kw)


def loft(m, rings, tex, close=(True, True), smooth=True, **kw):
    """輪(同じ点数)の列をつなぐ。上の輪から下へ、点は上から見て反時計回り(北→西→南→東)。絵は平面から"""
    R = [np.array(r, float) for r in rings]
    n = len(R[0])
    cen = [r.mean(0) for r in R]
    for a in range(len(R) - 1):
        for i in range(n):
            j = (i + 1) % n
            P = [R[a][i], R[a + 1][i], R[a + 1][j], R[a][j]]
            N = None
            if smooth:
                def nr(q, k):
                    u, d = R[max(q - 1, 0)][k], R[min(q + 1, len(R) - 1)][k]
                    x = np.cross(d - u, R[q][(k + 1) % n] - R[q][k - 1])
                    return x / max(np.linalg.norm(x), 1e-9)
                N = [nr(a, i), nr(a + 1, i), nr(a + 1, j), nr(a, j)]
                if min(np.linalg.norm(x) for x in N) < .5:
                    N = None
            planar(m, P, tex, N, **kw)
    for q, up in ((0, True), (-1, False)):
        if close[0 if up else 1]:
            for i in range(n):
                j = (i + 1) % n
                P = [cen[q], R[q][i], R[q][j], cen[q]] if up else [cen[q], R[q][j], R[q][i], cen[q]]
                planar(m, P, tex, **kw)
    return m


def sheet(m, G, tex, uv=(0, 0, 16, 16), back=None, N=None, **kw):
    """薄い布や紙。G[行][列] の点の格子（上から下、外から見て左から右）。両面に描く"""
    G = np.array(G, float)
    h, w = G.shape[0] - 1, G.shape[1] - 1
    u0, v0, u1, v1 = uv
    f = lambda i, j: (u0 + (u1 - u0) * j / w, v0 + (v1 - v0) * i / h)
    for i in range(h):
        for j in range(w):
            P = [G[i][j], G[i + 1][j], G[i + 1][j + 1], G[i][j + 1]]
            U = [f(i, j), f(i + 1, j), f(i + 1, j + 1), f(i, j + 1)]
            quad(m, P, U, tex, N, **kw)
            quad(m, P[::-1], U[::-1], back or tex, None if N is None else [-np.array(x) for x in N[::-1]], **kw)
    return m


def cross(m, c, w, h, tex, uv=(0, 0, 16, 16), glow=15, planes=2, turn=45, **kw):
    """炎や草: 交差する板。c=下の中央"""
    for k in range(planes):
        a = np.radians(turn + 180 * k / planes)
        e = np.array([np.cos(a), 0, np.sin(a)]) * w / 2
        c0 = np.array(c, float)
        G = [[c0 - e + [0, h, 0], c0 + e + [0, h, 0]], [c0 - e, c0 + e]]
        sheet(m, G, tex, uv, N=[(0, 1, 0)] * 4, glow=glow, **kw)
    return m


def place(m, R=None, c=(0, 0, 0), k=1.):
    """形まるごとを k 倍し、R で回して c へ置いた写し"""
    R = np.eye(3) if R is None else R
    c = np.array(c, float)
    o = Mesh(m.textures, m.parent, m.render, m.display)
    o.q = [(np.c_[p[:, :3] * k @ R.T + c, p[:, 3:]], None if n is None else n @ R.T, dict(a)) for p, n, a in m.q]
    return o


def beam(m, xs, dy, poly, tex, cap=None, shear=0., ends=(True, True), **kw):
    """x 方向の梁。poly=[(z, y, 名前)] 断面を北側の下から時計回り(北面→上→南面→下)に並べ、名前はその点から次の点までの面の絵。
    dy(x)=反り。shear=小口の傾き（上ほど外へ）。cap=小口の絵"""
    n = len(poly)
    ym = min(p[1] for p in poly)
    sh = lambda i, y: (-shear * (y - ym) if i == 0 and ends[0] else shear * (y - ym) if i == len(xs) - 1 and ends[1] else 0.)
    pt = lambda i, k: np.array([xs[i] + sh(i, poly[k][1]), poly[k][1] + dy(xs[i]), poly[k][0]])
    L = np.r_[0, np.cumsum([np.hypot(poly[(k + 1) % n][0] - poly[k][0], poly[(k + 1) % n][1] - poly[k][1]) for k in range(n)])]
    for k in range(n):
        t = poly[k][2]
        if t is None:
            continue
        for i in range(len(xs) - 1):
            P = [pt(i + 1, (k + 1) % n), pt(i + 1, k), pt(i, k), pt(i, (k + 1) % n)]
            uv = [(xs[i + 1], L[n] - L[k + 1]), (xs[i + 1], L[n] - L[k]), (xs[i], L[n] - L[k]), (xs[i], L[n] - L[k + 1])]
            quad(m, P, uv, t, **kw)
    for i, on in ((0, ends[0]), (len(xs) - 1, ends[1])):
        if on:
            ps = [pt(i, k) for k in range(n)]
            c = sum(ps) / n
            for k in range(n):
                a, b = ps[k], ps[(k + 1) % n]
                P = [c, a, b, c] if i else [c, b, a, c]
                quad(m, P, [(8 + p[2] - 8, 16 - p[1]) for p in P], cap or poly[0][2], **kw)
    return m


def curl(c, r0, turns, start, plane, n=14, r1=.25):
    """渦巻きの点の列。plane=(右向き, 上向き) の 2 本の単位ベクトル。c=渦の中心"""
    u, v = (np.array(x, float) for x in plane)
    t = np.linspace(0, 1, n)
    a = np.radians(start) + TAU * turns * t
    r = r0 + (r1 - r0) * t
    return [np.array(c, float) + (u * np.cos(q) + v * np.sin(q)) * k for q, k in zip(a, r)]


def tall(m, n):
    """高さ 16*n の形を 1 ブロックごとに切り分ける。一番上は上へ、一番下は下へはみ出してよい"""
    out = []
    for i in range(n):
        q = m
        if i:
            q = q.clip((0, 1, 0, 16 * i))
        if i < n - 1:
            q = q.clip((0, -1, 0, -16 * (i + 1)))
        o = q.move(dy=-16 * i) if i else q
        out.append(o)
    return out


__all__ = [k for k in list(globals()) if not k.startswith('_') and k not in ('np', 'ALL', 'Mesh')] + ['Mesh']
