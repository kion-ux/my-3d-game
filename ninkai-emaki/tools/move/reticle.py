"""照準と照準固定の印の画像を描く。  python3 tools/move/reticle.py
筆の入り・払いを、線に沿って太さと濃さが変わる点の列として高解像度で描き、縮小する。"""
import math
import pathlib

import numpy as np
from PIL import Image, ImageFilter

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/ninkai/textures/gui/aim"
SS = 8  # 何倍で描いて縮小するか


def canvas(n):
    return np.zeros((n * SS, n * SS))


def stroke(a, pts, w0, w1, dry=0.0, seed=1):
    """点列 pts を、太さ w0→w1 の筆で引く。dry は払いの掠れ"""
    rng = np.random.default_rng(seed)
    n = a.shape[0]
    yy, xx = np.mgrid[0:n, 0:n] / SS
    steps = 90
    p = np.array(pts, float)
    seg = np.linspace(0, len(p) - 1.0001, steps)
    for k, s in enumerate(seg):
        i = int(s)
        x, y = p[i] + (p[i + 1] - p[i]) * (s - i)
        t = k / (steps - 1)
        press = math.sin(min(1, t * 3.2) * math.pi / 2)            # 入りで沈み
        w = (w0 + (w1 - w0) * t) * (0.55 + 0.45 * press) / 2
        d = np.hypot(xx - x, yy - y)
        ink = np.clip((w - d) * SS + 0.5, 0, 1)
        if dry and t > 0.55:
            bristles = 0.5 + 0.5 * np.sin((xx * 1.7 + yy * 2.3) * 5 + rng.uniform(0, 6))
            ink *= np.clip(1 - dry * (t - 0.55) / 0.45 * (bristles > 0.45), 0, 1)
        np.maximum(a, ink, out=a)
    return a


def finish(a, n, rim=1.0):
    """白い芯に、墨の細い縁。背景が明るくても暗くても読めるようにする"""
    core = Image.fromarray((a * 255).astype("uint8"))
    edge = core.filter(ImageFilter.MaxFilter(int(rim * SS) * 2 + 1)).filter(ImageFilter.GaussianBlur(SS * 0.45))
    c = np.asarray(core.resize((n, n), Image.LANCZOS), float) / 255
    e = np.asarray(edge.resize((n, n), Image.LANCZOS), float) / 255
    alpha = np.clip(c + e * 0.72 * (1 - c), 0, 1)
    ink = np.array([0x16, 0x13, 0x1A]) / 255
    rgb = (c[..., None] * 1.0 + (1 - c[..., None]) * (e[..., None] * 0.72) * ink) / np.maximum(alpha[..., None], 1e-4)
    img = np.dstack([np.clip(rgb, 0, 1), alpha])
    img[alpha < 0.02] = 0
    return Image.fromarray((img * 255).round().astype("uint8"), "RGBA")


def reticle():
    n = 32
    a = canvas(n)
    c = 16
    # 左右と下の短い筆線＋中心の点。上は空けて、遠くの的を隠さない
    stroke(a, [(c - 5, c), (c - 10.5, c)], 2.0, 1.0)
    stroke(a, [(c + 5, c), (c + 10.5, c)], 2.0, 1.0)
    stroke(a, [(c, c + 5), (c, c + 10)], 2.0, 0.9)
    stroke(a, [(c, c - 7.5), (c, c - 9.5)], 1.2, 0.8)
    stroke(a, [(c - 0.4, c), (c + 0.4, c)], 2.7, 2.7)
    finish(a, n, 0.9).save(OUT / "reticle.png")


def lock_ring():
    """照準固定: 三つの筆の弧（一筆ずつ太く入り、細く払う）"""
    n = 64
    a = canvas(n)
    for k in range(3):
        s = math.radians(-90 + 120 * k + 12)
        pts = [(32 + 25 * math.cos(s + math.radians(84) * t), 32 + 25 * math.sin(s + math.radians(84) * t)) for t in np.linspace(0, 1, 24)]
        stroke(a, pts, 5.4, 0.9, 0.85, k + 3)
    finish(a, n, 1.0).save(OUT / "lock_ring.png")


def lock_mark():
    """照準固定の中心: 朱の菱に筆の払いを二つ"""
    n = 32
    a = canvas(n)
    yy, xx = np.mgrid[0:n * SS, 0:n * SS] / SS
    d = np.abs(xx - 16) + np.abs(yy - 16) * 0.86
    np.maximum(a, np.clip((5.0 - d) * SS, 0, 1), out=a)
    a *= 1 - np.clip((1.7 - d) * SS, 0, 1)
    stroke(a, [(16, 9.5), (16, 4.5)], 2.0, 0.8)
    stroke(a, [(16, 22.5), (16, 27.5)], 2.0, 0.8)
    finish(a, n, 0.9).save(OUT / "lock_mark.png")


def blocked():
    """照準の手前に障害物がある印（小さな×）"""
    n = 16
    a = canvas(n)
    stroke(a, [(4.5, 4.5), (11.5, 11.5)], 2.3, 1.1)
    stroke(a, [(11.5, 4.5), (4.5, 11.5)], 2.3, 1.1)
    finish(a, n, 0.9).save(OUT / "blocked.png")


def wire():
    """鉤の掛かる所: 左右から挟む二つの爪の払いと、真ん中の一点。左=地形（生成り） 右=生き物（朱）"""
    n = 36
    sheet = Image.new("RGBA", (n * 2, n))
    for k in range(2):
        a = canvas(n)
        for m in (-1, 1):
            pts = [(18 + m * 10.5 * math.cos(math.radians(d)), 18 + 11.5 * math.sin(math.radians(d))) for d in np.linspace(-58, 50, 26)]
            stroke(a, pts, 4.6, 0.7, 0.9, 11 + k * 3 + m)
        if k == 0:
            stroke(a, [(17.2, 15.4), (18, 18), (18.6, 20.4)], 4.4, 0.8)
        else:
            stroke(a, [(18, 11.5), (18, 24.5)], 3.2, 0.9)
            stroke(a, [(12.8, 16.6), (18, 18), (23.2, 16.6)], 2.8, 1.0)
        im = finish(a, n, 0.9)
        if k:
            px = np.asarray(im, float).copy()
            lum = px[..., :3].mean(2, keepdims=True) / 255
            px[..., :3] = px[..., :3] * (1 - lum) + lum * np.array([0xE8, 0x5A, 0x3C])
            im = Image.fromarray(px.round().astype("uint8"), "RGBA")
        sheet.paste(im, (n * k, 0))
    sheet.save(OUT / "wire.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    reticle()
    lock_ring()
    lock_mark()
    blocked()
    wire()
    print("ok", OUT)
