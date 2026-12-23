"""コマ絵の土台: 高解像度で描いた量 → 階調の段 → 画素の塊、の変換と、書き出し・点検・台帳。

約束（FORMATS §5）: R=熱/明るさ, G=加算の量, B=侵食の順番(小さいほど先に消える), A=濃さ。
画面座標は左上原点、y は下向き。描画関数は中心原点・幅2（-1..1）の座標も使う。
"""
import json
import os
from dataclasses import dataclass, field

import numpy as np
from numba import njit
from PIL import Image
from scipy import ndimage as ndi

from . import noise

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/ninkai/textures/fx")
# 段の明るさ。描画側の色階段(暗→基調→明→白)の節目に当たるように選んである
LV5 = (0.10, 0.34, 0.56, 0.80, 1.00)
LV4 = (0.14, 0.42, 0.72, 1.00)
LV6 = (0.06, 0.24, 0.42, 0.62, 0.82, 1.00)


@dataclass
class Sprite:
    name: str
    fn: object
    group: str
    size: int
    frames: int = 1
    fps: int = 24
    loop: bool = False
    mode: str = "ramp"
    filter: str = "nearest"
    ramp: str = "fire"
    use: str = ""
    tile: bool = False
    extra: dict = field(default_factory=dict)


REG: dict = {}


def sprite(name, group, size, frames=1, fps=24, loop=False, mode="ramp", filter="nearest", ramp="fire", use="",
           tile=False, **extra):
    def deco(fn):
        assert name not in REG, name
        REG[name] = Sprite(name, fn, group, size, frames, fps, loop, mode, filter, ramp, use, tile, extra)
        return fn
    return deco


# ---------------------------------------------------------------- 座標と小道具
def grid(size, ss=4):
    """中心原点 -1..1 の座標（x右, y下）を size*ss 四方で返す"""
    n = size * ss
    c = (np.arange(n) + 0.5) / n * 2 - 1
    return np.meshgrid(c.astype(np.float32), c.astype(np.float32))


def sat(v):
    return np.clip(v, 0, 1)


def smooth(a, b, v):
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


def out_pow(t, p=3.0):
    return 1 - (1 - np.clip(t, 0, 1)) ** p


def in_pow(t, p=2.0):
    return np.clip(t, 0, 1) ** p


def smin(a, b, k):
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b * (1 - h) + a * h - k * h * (1 - h)


def smax(a, b, k):
    return -smin(-a, -b, k)


def sample(img, x, y, order=1, mode="constant"):
    """-1..1 座標で画像を引く"""
    h, w = img.shape
    return ndi.map_coordinates(img, [(y + 1) / 2 * h - 0.5, (x + 1) / 2 * w - 0.5], order=order, mode=mode)


# ---------------------------------------------------------------- 画素化
@njit(cache=True)
def _vote(band, nb, ss, cover):
    """band(-1=空) をマスごとの多数決で縮める"""
    H, W = band.shape[0] // ss, band.shape[1] // ss
    out = np.full((H, W), -1, np.int16)
    cnt = np.zeros(nb, np.int32)
    need = cover * ss * ss
    for y in range(H):
        for x in range(W):
            cnt[:] = 0
            tot = 0
            for j in range(ss):
                for i in range(ss):
                    b = band[y * ss + j, x * ss + i]
                    if b >= 0:
                        cnt[b] += 1
                        tot += 1
            if tot >= need and tot > 0:
                out[y, x] = np.argmax(cnt)
    return out


@njit(cache=True)
def _declutter(b, nb, keep):
    """同じ段の隣が keep 未満の画素を、周囲の多数派に塗り替える（孤立画素をなくす）"""
    H, W = b.shape
    out = b.copy()
    cnt = np.zeros(nb, np.int32)
    for y in range(H):
        for x in range(W):
            if b[y, x] < 0:
                continue
            cnt[:] = 0
            for j in range(-1, 2):
                for i in range(-1, 2):
                    if (i or j) and 0 <= y + j < H and 0 <= x + i < W and b[y + j, x + i] >= 0:
                        w = 2 if i == 0 or j == 0 else 1
                        cnt[b[y + j, x + i]] += w
            if cnt[b[y, x]] < keep and cnt.sum() > 0:
                out[y, x] = np.argmax(cnt)
    return out


def drop_islands(mask, min_px):
    """小さすぎる島を消す"""
    if min_px <= 1:
        return mask
    lab, n = ndi.label(mask, np.ones((3, 3)))
    if n == 0:
        return mask
    sz = ndi.sum(mask, lab, np.arange(n + 1))
    return mask & (sz[lab] >= min_px)


def bands(value, edges, inside):
    """連続量を段番号へ。inside が偽なら -1"""
    b = np.digitize(value, edges).astype(np.int16)
    b[~inside] = -1
    return b


def pixelate(band, nb, ss, cover=0.5, keep=2, min_px=3, passes=1):
    """高解像度の段番号 → 画素の段番号。塊を整える"""
    p = _vote(band, nb, ss, cover) if ss > 1 else band.copy()
    m = drop_islands(p >= 0, min_px)
    p[~m] = -1
    for _ in range(passes):
        p = _declutter(p, nb, keep)
    return p


def shrink(v, ss):
    """面積平均で縮める"""
    if ss == 1:
        return v
    H, W = v.shape[0] // ss, v.shape[1] // ss
    return v[:H * ss, :W * ss].reshape(H, ss, W, ss).mean((1, 3))


def erosion(mask, seed=0, z=0.0, pz=0, scale=5.0, edge=0.55, bias=None, noise_amp=1.0):
    """侵食の順番。縁から欠けつつ穴も開く。値は順位で均し、しきい値 t で面積の t だけ消える"""
    H, W = mask.shape
    if not mask.any():
        return np.zeros((H, W), np.float32)
    d = ndi.distance_transform_edt(np.pad(mask, 1))[1:-1, 1:-1]
    d = d / max(d.max(), 1e-6)
    y, x = np.mgrid[0:H, 0:W] / H * scale
    f1, _, _ = noise.worley(x, y, z, (0, 0, pz), seed + 7)
    n = noise.fbm(x, y, z, (0, 0, pz), 2, seed=seed) * 0.35 + (1 - f1) * 0.65
    v = edge * d + (1 - edge) * n * noise_amp
    if bias is not None:
        v = v + bias
    return rank01(v, mask)


def rank01(v, mask):
    out = np.zeros(mask.shape, np.float32)
    k = int(mask.sum())
    if k:
        o = np.argsort(v[mask], kind="stable")
        r = np.empty(k, np.float32)
        r[o] = (np.arange(k) + 1) / k
        out[mask] = r * 0.97 + 0.03
    return out


def compose(p, levels, add, alpha=1.0, order=None, seed=0, z=0.0, pz=0, **kw):
    """段番号 → RGBA。levels/add/alpha は段ごとの値（または単一値）"""
    lv = np.asarray(levels, np.float32)
    n = len(lv)
    ad = np.broadcast_to(np.asarray(add, np.float32), n)
    al = np.broadcast_to(np.asarray(alpha, np.float32), n)
    m = p >= 0
    q = np.where(m, p, 0)
    out = np.zeros(p.shape + (4,), np.float32)
    out[..., 0] = lv[q]
    out[..., 1] = ad[q]
    out[..., 3] = al[q]
    out[..., 2] = erosion(m, seed, z, pz, **kw) if order is None else order
    out[~m] = 0
    return out


def soft(r, g, b, a):
    """なめらかな絵（linear用）"""
    out = np.stack([np.broadcast_to(np.asarray(v, np.float32), a.shape) for v in (r, g, b, a)], -1).copy()
    out[a <= 0.002] = 0
    return sat(out)


def over(dst, src):
    """不透明優先の重ね（上=src）。rampモード用"""
    a = src[..., 3:4]
    out = dst.copy()
    m = a[..., 0] > 0
    s = a[m]
    da = dst[m][:, 3:4]
    oa = s + da * (1 - s)
    out[m, :3] = (src[m][:, :3] * s + dst[m][:, :3] * da * (1 - s)) / np.maximum(oa, 1e-6)
    out[m, 3:4] = oa
    return out


# ---------------------------------------------------------------- 書き出しと点検
def pack(frames):
    n, h, w, _ = frames.shape
    cols = 1
    while cols * cols < n:
        cols += 1
    if n in (8, 32):
        cols = {8: 4, 32: 8}[n]
    if n in (12, 24):
        cols = {12: 4, 24: 6}[n]
    rows = -(-n // cols)
    img = np.zeros((rows * h, cols * w, 4), np.float32)
    for i in range(n):
        y, x = divmod(i, cols)
        img[y * h:(y + 1) * h, x * w:(x + 1) * w] = frames[i]
    return img, cols, rows


def check(s: Sprite, fr):
    """端切れ・ループの継ぎ目・空コマを調べ、問題の文を返す"""
    out = []
    if s.tile:
        for ax in (1, 2):
            f = fr[..., 0]
            seam = np.abs(np.take(f, 0, ax) - np.take(f, -1, ax)).mean()
            ref = np.abs(np.diff(f, axis=ax)).mean() + 1e-4
            if seam > ref * 2.2:
                out.append(f"継ぎ目 軸{ax} {seam:.3f}/{ref:.3f}")
        return out
    a = fr[..., 3] + fr[..., :3].max(-1) * (s.mode == "color")
    rim = np.concatenate([a[:, 0], a[:, -1], a[:, :, 0], a[:, :, -1]], 1)
    bad = np.where((rim > 0.004).any(1))[0]
    if len(bad) and not s.extra.get("bleed"):
        out.append(f"端に触れているコマ {len(bad)}/{len(fr)}: {bad[:8].tolist()} 画素{int((rim > .004).sum())}")
    cov = (a > 0.02).mean((1, 2))
    if cov[0] < 0.002:
        out.append("最初のコマが空")
    if s.loop and len(fr) > 2 and not s.extra.get("snap"):
        d = np.abs(np.diff(fr, axis=0)).mean((1, 2, 3))
        e = np.abs(fr[0] - fr[-1]).mean()
        if e > d.mean() * 1.7 + 1e-4:
            out.append(f"ループの段差 {e:.4f} 平均{d.mean():.4f}")
    return out


def write(s: Sprite, fr, out=OUT):
    fr = np.asarray(fr, np.float32)
    if fr.ndim == 3:
        fr = fr[None]
    assert fr.shape[1] == fr.shape[2] == s.size and fr.shape[0] == s.frames, (s.name, fr.shape, s.size, s.frames)
    img, cols, rows = pack(fr)
    path = os.path.join(out, s.name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    px = (sat(img) * 255 + 0.5).astype(np.uint8)
    Image.fromarray(px, "RGBA").save(path, optimize=True)
    meta = {"cols": cols, "rows": rows, "frames": s.frames, "fps": s.fps, "loop": s.loop, "mode": s.mode,
            "filter": s.filter}
    if s.tile:
        meta["tile"] = True
    with open(path[:-4] + ".json", "w", encoding="utf-8") as f:
        f.write(json.dumps(meta, separators=(",", ":")) + "\n")
    return fr


def load(name, out=OUT):
    """書き出し済みの絵をコマ配列に戻す"""
    p = os.path.join(out, name + ".png")
    m = json.load(open(p[:-4] + ".json"))
    im = np.asarray(Image.open(p).convert("RGBA"), np.float32) / 255
    w, h = im.shape[1] // m["cols"], im.shape[0] // m["rows"]
    return np.stack([im[(i // m["cols"]) * h:(i // m["cols"] + 1) * h, (i % m["cols"]) * w:(i % m["cols"] + 1) * w]
                     for i in range(m["frames"])]), m
