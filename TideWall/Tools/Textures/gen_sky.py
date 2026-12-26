#!/usr/bin/env python
"""TIDEWALL の空: T_Sky_Dome.jpg (表示用 8192x4096) / T_Sky_IBL.hdr (2048x1024) / Data/sun.json

  python gen_sky.py              本番
  python gen_sky.py --preview    幅 2048 で PREVIEW だけに書く (--width で変更可)

積雲は「球の集まりの骨格 + 7 段の瘤と渦のほつれ」を体積レイマーチ、巻雲は風に沿う繊維を一本ずつ引く。
計算本体は gen_sky.cpp (g++ が必要)。gen_fx.py の T_Sky ジョブもここを呼ぶ。
"""
import argparse
import contextlib
import ctypes
import fcntl
import json
import math
import os
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "Blender"))

import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402
from scipy import ndimage as ndi  # noqa: E402

from twlib.paths import _LOCKDIR, _SLOTS, DATA, PREVIEW, TEX, THREADS  # noqa: E402

F32, TAU = np.float32, math.tau
SUN_EL = 18.0
_h = math.cos(math.radians(SUN_EL)) / math.hypot(0.62, 0.72)
SUN_BL = np.array([-0.62 * _h, -0.72 * _h, math.sin(math.radians(SUN_EL))])   # Blender (x 前、y 左、z 上)
SUN_UE = SUN_BL * np.array([1, -1, 1])
SUN_AZ = math.atan2(SUN_UE[1], SUN_UE[0])
fp = lambda a: a.ctypes.data_as(ctypes.POINTER(ctypes.c_float))
arr = lambda a: np.ascontiguousarray(a, F32)


@contextlib.contextmanager
def heavy():
    """twlib.paths.heavy と同じ鍵。1 回が短いので、空きを細かく見に行く"""
    _LOCKDIR.mkdir(parents=True, exist_ok=True)
    files = [open(_LOCKDIR / f"heavy{i}.lock", "w") for i in range(_SLOTS)]
    got = None
    try:
        while got is None:
            for f in files:
                try:
                    fcntl.flock(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    got = f
                    break
                except BlockingIOError:
                    pass
            else:
                time.sleep(0.015)
        yield
    finally:
        for f in files:
            f.close()


class Par(ctypes.Structure):
    _fields_ = [("E0", ctypes.c_float)] + [(k, ctypes.c_float * 3) for k in ("ambx", "gnd", "sunL", "cirL", "haze", "hcor", "hmean")] + \
               [(k, ctypes.c_float) for k in ("sunaz", "sunel", "expo")]


def native():
    """gen_sky.cpp を (変わっていれば) 組み立てて読み込む"""
    so = PREVIEW / "cache" / "gen_sky.so"
    so.parent.mkdir(parents=True, exist_ok=True)
    src = HERE / "gen_sky.cpp"
    if not so.exists() or so.stat().st_mtime < src.stat().st_mtime:
        tmp = so.with_suffix(f".{os.getpid()}.so")
        subprocess.run([os.environ.get("CXX", "g++"), "-O3", "-march=native", "-ffast-math", "-fopenmp", "-shared", "-fPIC", str(src), "-o", str(tmp)], check=True)
        tmp.replace(so)
    return ctypes.CDLL(str(so))


# ---------------------------------------------------------------- 大気
def atmosphere(ne=256, na=64):
    """単一散乱の大気。(レイリー項, ミー項, 高さ, 太陽透過率) — 位相は画素ごとに掛ける"""
    RE, RT = 6371e3, 6471e3
    bR = np.array([5.8e-6, 13.5e-6, 33.1e-6])
    bM, bMe = 9.0e-6, 10.0e-6
    bO = np.array([0.65e-6, 1.88e-6, 0.085e-6])
    dens = lambda h: (np.exp(-h / 8000), np.exp(-h / 1200), np.maximum(0, 1 - np.abs(h - 25000) / 15000))
    ext = lambda d: d[0][..., None] * bR + d[1][..., None] * bMe + d[2][..., None] * bO
    sun = np.array([math.cos(math.radians(SUN_EL)), 0, math.sin(math.radians(SUN_EL))])

    def sun_T(p):
        r = np.linalg.norm(p, axis=-1)
        mu = (p @ sun) / r
        L = -r * mu + np.sqrt(np.maximum(r * r * (mu * mu - 1) + RT * RT, 0))
        tau = 0
        for q in (np.arange(24) + 0.5) / 24:
            t = L * q ** 2
            tau = tau + ext(dens(np.maximum(np.sqrt(r * r + t * t + 2 * r * mu * t) - RE, 0))) * (L * 2 * q / 24)[..., None]
        return np.exp(-tau)
    E, A = np.meshgrid(np.radians(90 * np.linspace(0, 1, ne) ** 2), np.linspace(0, math.pi, na), indexing="ij")
    d = np.stack([np.cos(E) * np.cos(A), np.cos(E) * np.sin(A), np.sin(E)], -1)
    o = np.array([0, 0, RE + 60.0])
    b = d @ o
    L = -b + np.sqrt(b * b - o @ o + RT * RT)
    IR, IM, tau = (np.zeros(E.shape + (3,)) for _ in range(3))
    m = 40
    for i in range(m):
        q0, q1 = (i / m) ** 2, ((i + 1) / m) ** 2
        ds = L * (q1 - q0)
        p = o + d * (L * ((q0 + q1) / 2))[..., None]
        D = dens(np.maximum(np.linalg.norm(p, axis=-1) - RE, 0))
        e = ext(D) * ds[..., None]
        T = np.exp(-tau - 0.5 * e) * sun_T(p)
        IR += T * (D[0] * ds)[..., None] * bR
        IM += T * (D[1] * ds)[..., None] * bM
        tau += e
    hs = np.linspace(0, 9000, 10)
    return IR, IM, hs, sun_T(np.stack([0 * hs, 0 * hs, RE + hs], -1))


hg = lambda mu, g: (1 - g * g) / (4 * math.pi * np.power(1 + g * g - 2 * g * mu, 1.5))


# ---------------------------------------------------------------- 積雲の骨格
def cumulus(r, cx, cy, R, H, detail=2, lean=(0.10, 0.05)):
    """一つの積雲を球 (x, y, z, 半径) の集まりで。塔 → 塔の泡 → 泡の表面の泡 → さらに小さい泡"""
    big = R > 420
    nt = int(np.clip(3 + R / 150 * r.uniform(0.7, 1.4), 3, 17))
    th, asp = r.uniform(0, TAU), r.uniform(1.15, 1.9)
    e1, e2 = np.array([math.cos(th), math.sin(th)]), np.array([-math.sin(th), math.cos(th)])
    off = r.normal(0, 0.36, 2) * R                                          # 一番高い塔は中心から外す
    prim = []
    for t in range(nt):
        a = (np.sqrt(r.random()) * R * 0.95) * np.array([math.cos(u := r.uniform(0, TAU)), math.sin(u)])
        q = e1 * a[0] * asp ** 0.5 + e2 * a[1] / asp ** 0.5
        if t == 0:
            q = off * 0.6
        rho = np.linalg.norm(q - off) / (1.7 * R)
        rt = R * r.uniform(0.24, 0.46) * (1.12 if t == 0 else 1) * (1 - 0.35 * min(rho, 1))
        h = max(H * (1 if t == 0 else r.uniform(0.30, 0.95) * max(0.12, 1 - rho ** 1.1)), rt * 0.95)
        z = rt * r.uniform(0.15, 0.4)
        while True:
            rr = rt * (1 - 0.42 * z / h) * r.uniform(0.80, 1.18)
            j = r.normal(0, 0.17, 2) * rt
            prim.append((q[0] + j[0] + lean[0] * z, q[1] + j[1] + lean[1] * z, min(z, h - rr * 0.7), rr))
            if z >= h - rr:
                break
            z += rr * r.uniform(0.5, 0.8)
        for _ in range(int(r.integers(2, 6))):                              # 裾: 低く広がる泡
            u, k = r.uniform(0, TAU), r.uniform(0.8, 1.7)
            rr = rt * r.uniform(0.30, 0.60)
            prim.append((q[0] + rt * k * math.cos(u), q[1] + rt * k * math.sin(u), rr * r.uniform(0.0, 0.55), rr))
    lv = np.array(prim)
    out = [lv]
    for g in range(detail):
        n = (15, 9)[g] if big or g else 10
        P = np.repeat(lv, n, 0)
        zd = r.uniform(-0.45, 1, len(P))
        u = r.uniform(0, TAU, len(P))
        d = np.stack([np.sqrt(1 - zd * zd) * np.cos(u), np.sqrt(1 - zd * zd) * np.sin(u), zd], -1)
        rr = P[:, 3] * np.clip(r.lognormal(math.log(0.34), 0.30, len(P)), 0.17, 0.62)
        lv = np.column_stack([P[:, :3] + d * (P[:, 3] - rr * r.uniform(0.05, 0.62, len(P)))[:, None], rr])
        lv = lv[(rr > 24) & (lv[:, 2] > -0.3 * rr) & (r.random(len(P)) < 0.86)]
        out.append(lv)
    a = np.concatenate(out)
    a[:, 0] += cx
    a[:, 1] += cy
    return a


def sky_layout(seed=11):
    """雲の配置。hero は (太陽との方位差 度, 距離 m, 半径, 高さ)。残りは群れるように散らす"""
    r = np.random.default_rng(seed)
    pol = lambda daz, dist: (dist * math.cos(SUN_AZ + math.radians(daz)), dist * math.sin(SUN_AZ + math.radians(daz)))
    hero = [(-122, 9000, 1900, 2300), (-158, 13500, 1700, 1750), (-88, 8200, 820, 900), (-62, 13500, 1900, 2000), (178, 8600, 950, 950),
            (146, 11200, 1700, 2000), (112, 6700, 640, 560), (84, 10200, 1500, 1750), (55, 8000, 950, 1050), (31, 14000, 1500, 1350),
            (-33, 10800, 1050, 950), (-46, 7000, 420, 330), (12, 18500, 1500, 1200), (-15, 19500, 1300, 1050), (-104, 17000, 2000, 1900), (118, 20000, 2100, 1900)]
    wisp = [(-168, 3300, 420), (-66, 3900, 380), (98, 3100, 340), (70, 4900, 420), (-138, 5000, 380), (163, 5200, 430), (-100, 4600, 300), (133, 4300, 260)]
    done, sp = [], []
    for daz, dist, R, H in hero:
        done.append((*pol(daz, dist), R, H))
    # 群れの濃淡: 大きな波の和
    k = r.normal(0, 1, (26, 2)) / 9500
    ph, am = r.uniform(0, TAU, 26), r.uniform(0.5, 1, 26)
    field = lambda x, y: float((am * np.sin(TAU * (k[:, 0] * x + k[:, 1] * y) + ph)).sum()) / 3.4
    n, tries = 0, 0
    grid = {}
    for c in done:
        grid.setdefault((int(c[0] // 5000), int(c[1] // 5000)), []).append(c)
    while tries < 60000 and n < 3600:
        tries += 1
        x, y = r.uniform(-51000, 51000, 2)
        dist = math.hypot(x, y)
        if dist < 2600 or r.random() > 1 / (1 + math.exp(-3.4 * (field(x, y) - 0.30))):
            continue
        R = float(np.clip(r.lognormal(math.log(430), 0.68), 130, 2100))
        if R < 200 + 12.0 * (dist / 1000 - 6) or r.random() > 0.30 + 0.70 * min(1, R / 900):   # 遠くは大きい雲だけにして粒の列を避ける
            continue
        H = min(R * r.uniform(0.5, 1.15), 2100)
        el0, el1 = math.degrees(math.atan2(1250, dist + R)), math.degrees(math.atan2(1300 + H, max(dist - R, 1)))
        daz = abs((math.degrees(math.atan2(y, x)) - math.degrees(SUN_AZ) + 180) % 360 - 180)
        half = math.degrees(math.asin(min(1, R * 1.6 / dist)))
        if daz < half + 9 and el1 > 12.5 and el0 < 26:                      # 太陽の前は空ける
            continue
        if dist < 7200:                                                     # 近い所は hero と wisp だけ
            continue
        if dist < 13500 and r.random() < 0.45:
            continue
        kx, ky = int(x // 5000), int(y // 5000)
        if any((x - c[0]) ** 2 + (y - c[1]) ** 2 < (0.95 * (R + c[2]) + 120) ** 2 for i in (-1, 0, 1) for j in (-1, 0, 1) for c in grid.get((kx + i, ky + j), ())):
            continue
        c = (x, y, R, H)
        grid.setdefault((kx, ky), []).append(c)
        done.append(c)
        n += 1
    for x, y, R, H in done:
        dist = math.hypot(x, y)
        sp.append(cumulus(r, x, y, R, H, 2 if dist < 16000 else 1 if dist < 32000 or R > 500 else 0))
    for daz, dist, R in wisp:                                               # ちぎれ雲: 小さな球を風に沿って疎らに
        x, y = pol(daz, dist)
        m = int(R / 8)
        a, b = r.normal(0, 0.40, m) * R, r.normal(0, 0.17, m) * R
        t = 0.42 + r.normal(0, 0.35)
        q = np.clip(1 - (np.abs(a) / R), 0.15, 1)
        sp.append(np.column_stack([x + a * math.cos(t) - b * math.sin(t), y + a * math.sin(t) + b * math.cos(t), 60 + r.uniform(0, 0.38, m) * R * q, R * r.uniform(0.07, 0.17, m) * (0.5 + 0.5 * q)]))
    sp = arr(np.concatenate(sp))
    return sp, len(done), arr([(*pol(a, d), R) for a, d, R in wisp])


# ---------------------------------------------------------------- 巻雲
def cirrus(lib, seed=23, n=8192, half=80000.0):
    """繊維を束ねた巻雲の濃さ (n×n, 上空 9 km の平面)"""
    r = np.random.default_rng(seed)
    wind = 0.42
    pol = lambda daz, dist: (dist * math.cos(SUN_AZ + math.radians(daz)), dist * math.sin(SUN_AZ + math.radians(daz)))
    # (方位差, 距離, 幅, 長さ, 濃さ): 見せ場。残りは散らす
    P = [(-120, 21000, 9000, 26000, 1.0), (-85, 12500, 3800, 15000, 0.7), (-160, 30000, 12000, 30000, 0.9), (160, 14000, 5200, 17000, 0.55),
         (75, 24000, 9000, 26000, 0.9), (40, 33000, 9000, 30000, 0.7), (-30, 27000, 7000, 24000, 0.6), (110, 38000, 14000, 34000, 0.8), (-60, 40000, 15000, 34000, 0.9)]
    P = [(*pol(a, d), w, l, o) for a, d, w, l, o in P]
    for _ in range(16):
        x, y = r.uniform(-66000, 66000, 2)
        if math.hypot(x, y) > 30000:
            P.append((x, y, r.uniform(4000, 13000), r.uniform(14000, 34000), r.uniform(0.35, 0.9)))
    F = []
    for x, y, w, l, o in P:
        th = wind + r.normal(0, 0.10)
        c, s = math.cos(th), math.sin(th)
        nc = int(max(5, w / 620))                                           # 房
        for _ in range(nc):
            a, b = r.normal(0, 0.30) * l, r.normal(0, 0.42) * w
            m = int(r.lognormal(math.log(95), 0.6))
            cw = r.lognormal(math.log(520), 0.65)
            hook, ll, oo = r.normal(0.0, 0.55), l * r.uniform(0.35, 1.0), o * r.lognormal(-0.25, 0.5)
            u, v = a + r.normal(0, 0.055, m) * l, b + r.normal(0, 1, m) * cw * (0.3 + 1.1 * r.random(m) ** 2)
            u = u - 0.42 * ll
            F.append(np.column_stack([x + c * u - s * v, y + s * u + c * v, th + r.normal(0, 0.028, m), ll * r.uniform(0.25, 1.0, m),
                                      np.clip(r.lognormal(math.log(44), 0.65, m), 21, 280), oo * r.lognormal(math.log(0.044), 0.85, m), hook + r.normal(0, 0.12, m), r.integers(0, 1 << 20, m)]))
    F = arr(np.concatenate(F))
    out = np.zeros((n, n), F32)
    lib.sky_cirrus(fp(F), len(F), n, ctypes.c_float(half), fp(out))
    lo = out.reshape(n // 8, 8, n // 8, 8).mean((1, 3))                     # 束を包む薄い幕
    veil = ndi.zoom(0.55 * ndi.gaussian_filter(lo, 3.2) + 0.45 * ndi.gaussian_filter(lo, 11), 8, order=1)
    return np.minimum(0.64 * out + 0.55 * veil.astype(F32), 2.2), half


# ---------------------------------------------------------------- 描画
def render(W, spp, log=print):
    H, t0 = W // 2, time.time()
    lib = native()
    os.environ.setdefault("OMP_NUM_THREADS", str(THREADS))
    omp = ctypes.CDLL("libgomp.so.1")
    omp.omp_set_num_threads(THREADS)
    IR, IM, hs, Ts = atmosphere()
    E0, iso = 20.0, 1 / (4 * math.pi)
    # 天空光の平均 (雲の影側と露出の基準)
    el, az = np.meshgrid(np.radians(np.linspace(8, 88, 16)), np.linspace(-math.pi, math.pi, 32))
    mu = np.cos(el) * math.cos(math.radians(SUN_EL)) * np.cos(az) + np.sin(el) * math.sin(math.radians(SUN_EL))
    c = np.stack([np.abs(az) / math.pi * (IR.shape[1] - 1)]), np.sqrt(el / (math.pi / 2)) * (IR.shape[0] - 1)
    s = lambda t: np.stack([ndi.map_coordinates(t[..., i], [c[1], c[0][0]], order=1) for i in range(3)], -1)
    sky = E0 * (s(IR) * (3 / (16 * math.pi) * (1 + mu * mu) + 0.55 * iso)[..., None] + s(IM) * (0.9 * hg(mu, 0.70) + 0.1 * hg(mu, 0.93) + 0.55 * iso)[..., None])
    amb = (sky * np.cos(el)[..., None]).sum((0, 1)) / np.cos(el).sum()
    at = lambda h: np.array([np.interp(h, hs, Ts[:, i]) for i in range(3)])
    sunL = E0 * at(2200) * np.array([1.02, 0.99, 0.90])
    gnd = E0 * Ts[0] * math.sin(math.radians(SUN_EL)) / math.pi * np.array([0.20, 0.19, 0.17]) + amb * 0.18
    ex = 0.27 / float(np.mean(amb))                                         # 天空光の平均を 0.27 に置く
    IM = IM * np.array([1.06, 0.97, 0.80])
    e, a = math.radians(1.5), np.linspace(0, math.pi, IR.shape[1])          # 仰角 1.5 度を一周した平均を目標の色へ
    m = math.cos(e) * math.cos(math.radians(SUN_EL)) * np.cos(a) + math.sin(e) * math.sin(math.radians(SUN_EL))
    i = int(round(math.sqrt(e / (math.pi / 2)) * (IR.shape[0] - 1)))
    clear = E0 * (IR[i] * (3 / (16 * math.pi) * (1 + m * m) + 0.55 * iso)[:, None] + IM[i] * (0.9 * hg(m, 0.70) + 0.1 * hg(m, 0.93) + 0.55 * iso)[:, None]).mean(0) * ex
    goal = np.array(TUNE["horizon"]) * np.array(TUNE["hfix"])
    log("  clear horizon", clear.round(3), "sunL", (sunL * ex).round(3), "amb", (amb * ex).round(3), "gnd", (gnd * ex).round(3))
    P = Par(E0, (ctypes.c_float * 3)(*amb), (ctypes.c_float * 3)(*gnd), (ctypes.c_float * 3)(*(sunL * TUNE["sun"])), (ctypes.c_float * 3)(*(E0 * at(8500))),
            (ctypes.c_float * 3)(*(np.array([1.15e-5, 1.75e-5, 2.8e-5]) * TUNE["haze"])), (ctypes.c_float * 3)(*(goal / clear)), (ctypes.c_float * 3)(*(goal / ex)), SUN_AZ, math.radians(SUN_EL), ex)
    sp, nc, wisp = sky_layout()
    with heavy():
        log(f"  layout: {nc} clouds {len(sp)} spheres {time.time() - t0:.0f}s", flush=True)
        su = arr(SUN_UE)
        lib.sky_clouds(fp(sp), len(sp), fp(su), ctypes.c_float(TUNE["k"]), 4242, fp(wisp), len(wisp))
        log(f"  raster {time.time() - t0:.0f}s", flush=True)
        ci, half = cirrus(lib)
        log(f"  cirrus {time.time() - t0:.0f}s", flush=True)
    IR, IM = arr(IR), arr(IM)
    out = np.zeros((H, W, 3), F32)
    st, y = max(16, H // 128), 0
    while y < H:
        with heavy():                                                       # 1 分ごとに鍵を譲る
            t1 = time.time()
            while y < H and time.time() - t1 < 60:
                e = min(y + st, H)
                lib.sky_render(W, y, e, spp, ctypes.byref(P), fp(IR), fp(IM), IR.shape[0], IR.shape[1], fp(ci), ci.shape[0], ctypes.c_float(half), fp(out[y:e]))
                y = e
        log(f"  row {y}/{H} {time.time() - t0:.0f}s", flush=True)
    return np.maximum(out, 0) * ex


# hcor: 霧の色 (tw_level.py が sun.json の horizon_linear から決める) と地平線を合わせる目標
TUNE = {"k": 0.052, "sun": 0.84, "haze": 2.0, "horizon": (0.762, 0.727, 0.581), "hfix": (1.148, 1.142, 1.013)}


def save_hdr(path, img):
    """リニア RGB (float) を Radiance RGBE (RLE) へ。UE は .hdr を経緯度キューブマップとして読む"""
    img = np.maximum(np.asarray(img, np.float64), 0)
    h, w = img.shape[:2]
    m = np.maximum(img.max(2), 1e-9)
    e = np.floor(np.log2(m)).astype(int) + 1
    q = np.floor(img * np.ldexp(1.0, -e)[..., None] * 256.0)
    e = e + (q.max(2) > 255)
    q = np.minimum(np.floor(img * np.ldexp(1.0, -e)[..., None] * 256.0), 255)
    px = np.dstack([q, e + 128]).astype(np.uint8)
    out = bytearray(b"#?RADIANCE\n# TIDEWALL gen_sky.py\nFORMAT=32-bit_rle_rgbe\n\n" + f"-Y {h} +X {w}\n".encode())
    for y in range(h):
        out += bytes((2, 2, w >> 8, w & 255))
        for c in range(4):
            row = px[y, :, c]
            cut = np.concatenate(([0], np.flatnonzero(np.diff(row)) + 1, [w]))
            keep = np.flatnonzero(np.diff(cut) >= 4)                         # 同値が 4 つ以上続く所だけ run、他は literal
            i, raw = 0, row.tobytes()
            for a, b in [(int(cut[q]), int(cut[q + 1])) for q in keep] + [(w, w)]:
                while i < a:
                    n = min(128, a - i)
                    out += bytes((n,)) + raw[i:i + n]
                    i += n
                while i < b:
                    n = min(127, b - i)
                    out += bytes((128 + n, raw[i]))
                    i += n
    Path(path).write_bytes(bytes(out))
    return Path(path)


def tonemap(L):
    """0.52 まで素通し、それ以上を滑らかに 1 へ畳み、彩度を少し戻す (ドームはライティング無しの表示用)"""
    a = 0.52
    v = np.where(L < a, L, a + (1 - a) * (1 - np.exp(-(np.maximum(L, a) - a) / (1 - a) * 0.86)))
    g = (v @ np.array([0.2126, 0.7152, 0.0722], F32))[..., None]
    return np.clip(g + (v - g) * 1.12, 0, 1)


def build(tex=TEX, data=DATA, width=8192, spp=4):
    L = render(width, spp)
    H = L.shape[0]
    if width >= 4096:
        np.save(PREVIEW / "cache" / "sky_linear.npy", L.astype(np.float16))
    rng, q = np.random.default_rng(7), np.zeros(L.shape, np.uint8)
    for y in range(0, H, 256):
        v = tonemap(L[y:y + 256])
        v = np.where(v <= 0.0031308, v * 12.92, 1.055 * np.maximum(v, 1e-9) ** (1 / 2.4) - 0.055) * 255
        q[y:y + 256] = np.clip(v + rng.random(v.shape[:2] + (1,)) + rng.random(v.shape[:2] + (1,)) - 0.5, 0, 255).astype(np.uint8)
    d = Path(tex) / "T_Sky_Dome.jpg"
    Image.fromarray(q).save(d, quality=94, subsampling=0, optimize=True)
    k = max(1, width // 2048)
    S = L.reshape(H // k, k, width // k, k, 3).mean((1, 3))
    p = save_hdr(Path(tex) / "T_Sky_IBL.hdr", np.minimum(S, 14.0))
    r = lambda t: [round(float(x), 6) for x in t]
    row = lambda e: int(np.clip((90 - e) / 180 * S.shape[0], 0, S.shape[0] - 1))
    js = {"elevation_deg": 18, "dir_to_sun_blender": r(SUN_BL), "dir_to_sun_ue": r(SUN_UE),
          "sky_mapping": "equirect: u = 0.5 + atan2(dir_ue.y, dir_ue.x) / (2*pi), v = acos(dir_ue.z) / pi; dir from the dome centre",
          "sun_uv": [round(0.5 + SUN_AZ / TAU, 5), round(math.acos(SUN_UE[2]) / math.pi, 5)],
          "horizon_linear": r(S[row(1.5)].mean(0)), "zenith_linear": r(S[: max(1, S.shape[0] // 40)].mean((0, 1)))}
    (Path(data) / "sun.json").write_text(json.dumps(js, indent=1, ensure_ascii=False) + "\n")
    print("  horizon", js["horizon_linear"], "zenith", js["zenith_linear"], "mean up", r(S[: H // k // 2].mean((0, 1))), "mean down", r(S[H // k // 2:].mean((0, 1))))
    return [d, p]


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--width", type=int, default=2048)
    ap.add_argument("--spp", type=int, default=0)
    a = ap.parse_args()
    if a.preview:
        o = PREVIEW / "lowres"
        o.mkdir(parents=True, exist_ok=True)
        build(o, o, a.width, a.spp or 1)
    else:
        build(spp=a.spp or 4)
