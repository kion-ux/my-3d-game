"""設計図の一覧絵: 正面・背面・角2つ・屋根を外した中(階ごと)・夜の通り。"""
import math

import numpy as np

from .preview import blocks, iso, persp, scene, shot


def fit(box, yaw, h, fov, aspect, look=.42, fill=.92):
    """箱がちょうど画面に入る距離に置いたカメラ。h=目の高さ(箱の高さに対する比。1より大きい値はそのまま)"""
    x0, y0, z0, x1, y1, z1 = box
    c = np.array([(x0 + x1) / 2, y0 + (y1 - y0) * look, (z0 + z1) / 2])
    pts = np.array([(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)])
    a = math.radians(yaw)
    lo, hi = 2., 200.
    for _ in range(30):
        d = (lo + hi) / 2
        eye = np.array([c[0] + math.sin(a) * d, h if h > 1 else y0 + (y1 - y0) * h, c[2] + math.cos(a) * d])
        cam = persp(tuple(eye), tuple(c), fov)
        q = (pts - eye) @ np.asarray(cam.R).T
        t = math.tan(math.radians(fov / 2))
        ok = (q[:, 2] > .5).all() and (abs(q[:, 0] / q[:, 2]) < t * aspect * fill).all() and (abs(q[:, 1] / q[:, 2]) < t * fill).all()
        lo, hi = (lo, d) if ok else (d, hi)
    return cam


def views(c, night=True, size=(1100, 760), ground="ninkai:michi_tsuchi", extra=(), only=None):
    """[(題, 絵)]。meta["eyes"]=[(題, 目, 見る点)] の「day」で始まる題は昼、ほかは夜に撮る"""
    x0, y0, z0, x1, y1, z1 = c.bounds()
    box = (x0, 0, z0, x1 + 1, y1 + 1, z1 + 1)
    H, asp = y1 + 1, size[0] / size[1]
    b = blocks(c, ground, 12)
    o = []

    def add(t, cam, bb=b, **kw):
        if only is None or any(k in t for k in only):
            o.append((t, scene.render(bb, cam, size=size, **kw)))
    add("front", fit(box, 0, 1.7, 50, asp, fill=1.25), sun=True)
    add("corner SE", fit(box, 38, .75, 45, asp, fill=1.0), sun=True)
    add("back NW", fit(box, 218, .8, 45, asp, fill=1.0), sun=True, sun_dir=(-.45, .8, -.4))
    k = min(size[0] / ((x1 - x0 + z1 - z0) * .8 + 2), size[1] / ((z1 - z0 + (x1 - x0) * .3) * .9 + 6))
    for t in c.meta.get("cuts", [4]):
        q = {p: s for p, s in b.items() if p[1] < t and (x0 - 1 <= p[0] <= x1 + 1 and z0 - 1 <= p[2] <= z1 + 1)}
        add(f"cut y<{t}", iso(20, 56, scale=k, center=((x0 + x1) / 2, t - 3, (z0 + z1) / 2)), q)
    if night:
        add("night", fit(box, -30, 1.7, 55, asp, fill=1.05), time="night")
    for name, a, t in list(c.meta.get("eyes", [])) + list(extra):
        add(name, persp(a, t, 72), time="day" if name.startswith("day") else "night")
    return o


def contact(c, path, cols=3, **kw):
    v = views(c, **kw)
    scene.sheet([i for _, i in v], cols, [t for t, _ in v]).save(path)
    return path
