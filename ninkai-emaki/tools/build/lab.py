#!/usr/bin/env python3
"""lab.sh が書き出した区画を、実機と同じモデルで描く。

    from lab import Site
    s = Site('出力先/名前')
    s.shot(persp((x, y, z), (tx, ty, tz)), 'a.png', time='night')     # 座標はワールドのまま
    s.eye(x, z, h=1.62)                                                # その場所の地面に立った目の位置
    tools/build/lab.py 出力先/名前 出力.png                             # 空撮4方向と真上の一覧

見えない土の中は描かない。綱と提灯は端の座標から簡単な箱で描き足す。
"""
import gzip
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nkb import preview  # noqa: E402
from nkb.preview import iso, persp, scene, sheet  # noqa: E402,F401

AIRS = ("minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:light")
THIN = ("leaves", "glass", "water", "stairs", "slab", "fence", "door", "wall", "yane", "lantern", "grass", "fern", "flower", "petals", "snow[", "carpet", "torch", "pane")


class Site:
    def __init__(self, path):
        m = json.load(open(path + ".json", encoding="utf-8"))
        self.org, self.size, self.pal, self.ropes, self.points = np.array(m["org"]), m["size"], m["palette"], m["ropes"], m["points"]
        self.a = np.frombuffer(gzip.open(path + ".bin.gz").read(), ">i2").astype(np.int32).reshape(self.size)
        self.air = np.array([p.split("[")[0] in AIRS for p in self.pal])
        full = np.array([not self.air[i] and self._full(p) for i, p in enumerate(self.pal)])
        f = np.pad(full[self.a], 1, constant_values=True)
        hid = f[1:-1, 1:-1, 1:-1] & f[:-2, 1:-1, 1:-1] & f[2:, 1:-1, 1:-1] & f[1:-1, :-2, 1:-1] & f[1:-1, 2:, 1:-1] & f[1:-1, 1:-1, :-2] & f[1:-1, 1:-1, 2:]
        self.show = ~self.air[self.a] & ~hid

    @staticmethod
    def _full(p):
        n = p.split("[")[0].split(":")[1]
        try:
            return bool(scene.pack().state(p).occ_full)
        except AttributeError:
            return not any(w.rstrip("[") in n for w in THIN) and any(w in n for w in ("dirt", "stone", "grass_block", "sand", "ore", "gravel", "deepslate", "clay", "podzol", "terracotta", "andesite", "granite", "diorite", "tuff", "log", "planks", "calcite", "mud"))

    def box(self, x0, z0, x1, z1, y0=None, y1=None):
        o = self.org
        i0, j0, i1, j1 = max(0, x0 - o[0]), max(0, z0 - o[2]), min(self.size[0], x1 - o[0] + 1), min(self.size[2], z1 - o[2] + 1)
        k0, k1 = 0 if y0 is None else max(0, y0 - o[1]), self.size[1] if y1 is None else y1 - o[1]
        s = np.argwhere(self.show[i0:i1, k0:k1, j0:j1])
        ids = self.a[i0:i1, k0:k1, j0:j1][tuple(s.T)]
        b = {(int(x + i0 + o[0]), int(y + k0 + o[1]), int(z + j0 + o[2])): self.pal[i] for (x, y, z), i in zip(s, ids)}
        self._ropes(b, (x0, z0, x1, z1))
        return b

    def _ropes(self, b, r):
        for x, y, z, dx, dy, dz in self.ropes:
            if not (r[0] <= x <= r[2] and r[1] <= z <= r[3]):
                continue
            d = math.sqrt(dx * dx + dy * dy + dz * dz)
            n, sag = max(1, round(d / 1.7)), min(2.2, .35 + d * .075)
            for i in range(n):
                t = (i + .5) / n
                p = (round(x + dx * t), round(y + dy * t - sag * 4 * t * (1 - t) - .7), round(z + dz * t))
                b.setdefault(p, "ninkai:chouchin_aka[face=ceiling,facing=south,lit=true,waterlogged=false]")

    def ground(self, x, z):
        """その列で一番上の、立てる段"""
        c = self.a[x - self.org[0], :, z - self.org[2]]
        k = np.nonzero(~self.air[c])[0]
        return int(k[-1]) + int(self.org[1]) + 1 if len(k) else int(self.org[1])

    def eye(self, x, z, h=1.62, y=None):
        return (x + .5, (self.ground(x, z) if y is None else y) + h, z + .5)

    def shot(self, cam, path=None, size=(1280, 720), time="day", rect=None, y0=None, **kw):
        if rect is None:
            if cam.eye is not None:
                e, f = cam.eye, cam.R[2]
                rect = (int(e[0] + min(f[0] * 130, 0) - 60), int(e[2] + min(f[2] * 130, 0) - 60), int(e[0] + max(f[0] * 130, 0) + 60), int(e[2] + max(f[2] * 130, 0) + 60))
            else:
                o, s = self.org, self.size
                rect = (int(o[0]), int(o[2]), int(o[0] + s[0]), int(o[2] + s[2]))
        im = scene.render(self.box(*rect, y0=y0), cam, size=size, time=time, **kw)
        if path:
            im.save(path)
        return im

    def akari(self, path=None, mats=("michi_tsuchi", "ishidatami", "shikiishi", "tamajari", "mon_ishi")):
        """夜の道の明るさ。道と広場の足元の灯り(0〜15)を測り、(平均, 7未満の割合, 3未満の割合) を返す。path に渡すと上から見た図"""
        b = {k: v for k, v in self.box(int(self.org[0]), int(self.org[2]), int(self.org[0] + self.size[0]), int(self.org[2] + self.size[2])).items()}
        keys = {}
        o = np.array(list(b)).min(0) - 2
        G = np.full(tuple(np.array(list(b)).max(0) - o + 3), -1, np.int32)
        for p, t in b.items():
            G[p[0] - o[0], p[1] - o[1], p[2] - o[2]] = keys.setdefault(t, len(keys))
        tb = scene.Table(scene.pack(), [scene.pack().state(t) for t in keys])
        L = scene._light(G, tb.op, tb.emit, tb.occ, 15)[1]
        road = np.array([any(m in k.split("[")[0] for m in mats) for k in keys])
        top = np.array([k.split("[")[0].endswith(("_slab", "_stairs")) for k in keys])
        n, im = [], np.zeros((G.shape[0], G.shape[2], 3), np.uint8)
        for x in range(G.shape[0]):
            for z in range(G.shape[2]):
                for y in range(G.shape[1] - 2, 0, -1):
                    g = G[x, y, z]
                    if g >= 0 and road[g] and not top[g] and G[x, y + 1, z] < 0 and G[x, y + 2, z] < 0:
                        n.append(int(L[x, y + 1, z]))
                        k = n[-1] / 15
                        im[x, z] = (int(255 * min(1, k * 1.4)), int(230 * k), int(140 * k * k) + 40)
                        break
        n = np.array(n)
        if path:
            from PIL import Image
            Image.fromarray(im.transpose(1, 0, 2)).resize((im.shape[0] * 4, im.shape[1] * 4), 0).save(path)
        return round(float(n.mean()), 1), round(float((n < 7).mean()), 3), round(float((n < 3).mean()), 3)

    def survey(self, path, size=(1100, 760), time="day"):
        ims = [self.shot(iso(y, 32), size=size, time=time) for y in (30, 120, 210, 300)] + [self.shot(iso(0, 90), size=size, time=time)]
        sheet(ims, 2).save(path)


if __name__ == "__main__":
    Site(sys.argv[1]).survey(sys.argv[2])
