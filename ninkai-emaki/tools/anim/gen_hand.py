#!/usr/bin/env python3
"""手と「忍の手甲」のモデルとテクスチャを作る。

出力:
  nk_models/player/hand_fp.json / hand_tp.json   … 一人称用（高精細）と三人称用（軽量）
  textures/nk/player/hand.png / hand_lo.png      … 共通のアトラスと、遠目用の縮小版
"""
import json
import sys
from pathlib import Path
import numpy as np
from PIL import Image
import handrig as R
import paint as P
from meshkit import Atlas, Mesh, oval, turn

RES = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/ninkai'
SIZE = 512
D = 14          # 肌・布の密度 (テクセル/px)
PITCH = .62     # 包帯の1段

ZERO = {f: [0, 0, 0, 0] for f in R.FINGERS}
SKIN, CLOTH, METAL, SLEEVE, NAIL = 0, 1, 2, 3, 4


def radius(f, j, t):
    a, b = R.RAD[f][j], R.RAD[f][j + 1]
    return a + (b - a) * t


class Builder:
    def __init__(self, fp):
        self.fp = fp
        self.N = 12 if fp else 6
        self.m = Mesh()
        self.rects = {}

    # ---- アトラス（両方の精細度で同じ配置にする） ----
    @staticmethod
    def atlas():
        A = Atlas(SIZE)
        r = {}

        def add(name, w, h, dens, fn):
            r[name] = A.rect(w * dens, h * dens)
            A.paint(r[name], fn(r[name]))
        add('palm', 5.6, 3.0, D, lambda q: P.glove_palm(q, 5.6, 3.0, D))
        add('bandage', 7.0, 7.6, 11, lambda q: P.bandage(q, 7.0, 7.6, PITCH))
        add('plate', 1.42, 1.62, 30, lambda q: P.plate(q, 1.42, 1.62))
        for f in R.FINGERS:
            L = R.LEN[f]
            total = sum(L)
            js = [L[0], L[0] + L[1]]
            add('skin_' + f, 2.0, total, D, lambda q: P.skin_finger(q, total, js, 2.0, f == 'thumb'))
        for i, f in enumerate(R.FINGERS):
            h = 1.85 if f == 'thumb' else 1.05
            add('stub_' + f, 2.4, h, D, lambda q: P.glove_finger(q, 2.4, h, D, 20 + i))
        add('nail', .5, .5, 20, P.nail)
        add('strap', 5.4, .50, 16, lambda q: P.leather(q, 5.4, .50, 3))
        add('strap2', 7.0, .32, 16, lambda q: P.leather(q, 7.0, .32, 8, base=.40))
        add('tail', 1.3, .36, 16, lambda q: P.leather(q, 1.3, .36, 5, True))
        add('guard', 1.2, 5.4, 16, lambda q: P.guard(q, 1.2, 5.4))
        add('steel', 1.0, 1.0, 14, lambda q: P.plain_steel(q, 1, 1))
        add('back', 1.7, 1.9, D, lambda q: P.leather(q, 1.7, 1.9, 13, base=.34))
        add('brass', .4, .4, 14, P.brass)
        add('cord', .3, 6.0, 12, P.cord)
        add('sleeve', 8.0, 4.6, 11, lambda q: P.sleeve(q, 8.0, 4.6))
        add('knuckle', .62, .46, 20, lambda q: P.plain_steel(q, .62, .46, 17, True, .5))
        return A, r

    # ---- 指 ----
    def stations(self, f, s0, extra=0.0):
        """指の輪の一覧 [(骨名, 局所y, 付け根からの距離s, 半径, 甲側の盛り)]。s0 より先だけ"""
        L, out = R.LEN[f], []
        dl = .17
        cum = [0, L[0], L[0] + L[1], sum(L)]
        lev = (.25, .5, .75) if self.fp else (.5,)
        for j in range(3):
            if j > 0:
                for t in lev:
                    y = (t - .5) * 2 * dl * .9
                    r = radius(f, j, 0) * 1.03
                    out.append((f'{f}{j}@{t:g}', -y, cum[j] + y, r, .035 if j == 1 else .015))
            a, b = (dl if j > 0 else 0), L[j] - (dl if j < 2 else 0)
            mids = (0, .5, 1) if self.fp else (0, 1)
            if j == 2:
                b = L[2] - R.RAD[f][3] * .95
            for q in mids:
                y = a + (b - a) * q
                r = radius(f, j, y / L[j]) * (1 - .05 * np.sin(np.pi * q))
                out.append((f'{f}{j}@1', -y, cum[j] + y, r, 0))
        return [o for o in out if o[2] >= s0 - 1e-6]

    def finger(self, f, rects):
        m, L = self.m, R.LEN[f]
        total = sum(L)
        fix = turn if f == 'thumb' else np.asarray
        glove_end = L[0] + L[1] * .42 if f == 'thumb' else L[0] * .56
        st = self.stations(f, 0)
        # 手袋の縁の内側から肌を始める
        rings = []
        rs = rects['skin_' + f]
        fl = 2.25
        start = glove_end - .10
        b0 = 1 if f == 'thumb' else 0
        off0 = L[0] if f == 'thumb' else 0
        rings.append((f'{f}{b0}@1', -(start - off0), start, radius(f, b0, (start - off0) / L[b0]), 0))
        rings += [o for o in st if o[2] > start + .05]
        tip = R.RAD[f][3]
        yb = -(L[2] - tip * .95)
        dome = ((.45, .90), (.78, .66), (.95, .34)) if self.fp else ((.62, .74), (.95, .30))
        for u, k in dome:
            rings.append((f'{f}2@1', yb - tip * u, total - tip * .95 + tip * u, tip * k, 0))
        data = []
        for bone, y, s, r, bulge in rings:
            data.append((fix(oval((bulge * .4, y, 0), (r * .96, r * .93 + bulge), r, fl, self.N)), bone, min(s / total, 1)))
        m.loft(data, rs, SKIN, flip=True, cap_end=True)
        # 爪: 甲側に少し浮いた反りのある板。先は指先より僅かに出る
        n = rects['nail']
        r = tip
        s0, s1 = L[2] * .36, L[2] + .015
        ks = np.linspace(-1, 1, 5 if self.fp else 3)
        ys = np.linspace(s0, s1, 4 if self.fp else 2)
        ids = []
        for iy, y in enumerate(ys):
            row = []
            fr = (y - s0) / (s1 - s0)
            half = r * (.74 + .05 * np.sin(fr * np.pi)) * (.86 if iy == len(ys) - 1 else 1)
            top = radius(f, 2, min(y / L[2], .7)) * .93 + .045 - .05 * max(0, fr - .6)
            for k in ks:
                row.append(m.vert(fix((top - .30 * r * k * k, -y, k * half)), (n[0] + n[2] * (.5 + .5 * k), n[1] + n[3] * fr), f'{f}2@1'))
            ids.append(row)
        for i in range(len(ids) - 1):
            for k in range(len(ks) - 1):
                m.quad(ids[i][k], ids[i][k + 1], ids[i + 1][k + 1], ids[i + 1][k], NAIL)
        if self.fp:                                                # 爪の厚み（先と両脇）
            def side(a, b, dz0, dz1):
                pa, pb = m.pos[a], m.pos[b]
                x, y, w, h = n
                m.poly([pa, pb, pb + fix([-.06, 0, 0]), pa + fix([-.06, 0, 0])],
                       [(x + 1, y + h - .5), (x + w - 1, y + h - .5), (x + w - 1, y + h - .2), (x + 1, y + h - .2)], f'{f}2@1', NAIL)
            for k in range(len(ks) - 1):
                side(ids[-1][k], ids[-1][k + 1], 0, 0)
            for i in range(len(ids) - 1):
                side(ids[i + 1][0], ids[i][0], 0, 0)
                side(ids[i][-1], ids[i + 1][-1], 0, 0)

        # 手袋の指
        g = rects['stub_' + f]
        th = .062
        rows = []
        if f == 'thumb':
            H = 1.85
            span = glove_end + .35
            prof = [('thumb0@1', .35, .40), ('thumb0@1', .12, .52), ('thumb0@1', -.25, .56), ('thumb0@1', -.62, .51), ('thumb0@1', -1.0, .43)]
            for b, y, r in prof:
                rows.append((oval((0, y, 0), (r, r * .92), r, 2.3, self.N), b, (-y + .35) / span))
            for t in ((.25, .5, .75) if self.fp else (.5,)):
                y = (t - .5) * .30
                rows.append((oval((.02, -y, 0), R.RAD[f][1] + th + .02, R.RAD[f][1] + th + .02, 2.3, self.N), f'thumb1@{t:g}', (L[0] + y + .35) / span))
            tail = [('thumb1@1', -.20), ('thumb1@1', -(glove_end - L[0]))]
            rr = lambda y: radius(f, 1, -y / L[1]) + th
            base = L[0]
        else:
            span = glove_end + .42
            r0 = R.RAD[f][0]
            rows.append((oval((-.03, .42, 0), r0 * .8, r0 * .8, 2.3, self.N), f'{f}0@0', 0))
            for t, y in (((0, .20), (.25, .10), (.5, 0), (.75, -.10), (1, -.22)) if self.fp else ((0, .18), (.5, 0), (1, -.20))):
                r = r0 + th * .8
                rows.append((oval((.02, y, 0), (r, r + .06 * np.sin(np.pi * min(1, .5 + abs(t - .5)) ) + .05), r, 2.4, self.N), f'{f}0@{t:g}', (-y + .42) / span))
            tail = [(f'{f}0@1', -glove_end)]
            rr = lambda y: radius(f, 0, -y / L[0]) + th
            base = 0
        for b, y in tail:
            rows.append((oval((0, y, 0), rr(y) * .97, rr(y), 2.35, self.N), b, (-y + base + span - glove_end) / span * .999))
        m.loft(rows, g, CLOTH, flip=True)
        b, y = tail[-1]
        r = rr(y)
        inner = [(oval((0, y, 0), r * .97, r, 2.35, self.N), b, .94), (oval((0, y - .03, 0), r * .95, r * .965, 2.35, self.N), b, .97),
                 (oval((0, y + .02, 0), r - th * 1.1, r - th * 1.1, 2.35, self.N), b, .84)]
        m.loft(inner if self.fp else [inner[0], inner[2]], g, CLOTH, flip=True)

    # ---- 掌と装具 ----
    def palm(self, q):
        m = self.m
        N = 20 if self.fp else 10
        prof = [  # 骨, y, 半幅z, 掌側厚, 甲側厚, 中心z
            ('wrist@0.25', .42, .80, .56, .56, 0), ('wrist@0.5', .20, .82, .55, .55, 0), ('wrist@0.75', 0.0, .86, .54, .52, 0), ('hand', -.26, .95, .55, .50, -.01),
            ('hand', -.62, 1.07, .57, .50, -.02), ('hand', -1.05, 1.17, .55, .51, -.02), ('hand', -1.50, 1.235, .51, .51, -.02),
            ('hand', -1.95, 1.27, .47, .49, -.015), ('hand', -2.24, 1.26, .41, .45, -.015), ('hand', -2.46, 1.17, .30, .36, -.015), ('hand', -2.58, .98, .14, .20, -.015)]
        if not self.fp:
            prof = [prof[i] for i in (0, 2, 4, 6, 8, 10)]
        rings = []
        for b, y, hz, hp, hd, cz in prof:
            pts = oval((0, y, cz), (hp, hd), hz, 2.7, N)
            k = min(1, max(0, (-y - .6) / 1.6))
            pts[:, 1] += k * (.22 * (pts[:, 2] + .3) ** 2 - .02)      # 指の付け根の並びは弓なり
            pts[:, 0] += k * -.10 * (pts[:, 2] / 1.2) ** 2            # 甲は丸く、掌はくぼむ
            rings.append((pts, b, (.42 - y) / 3.0))
        m.loft(rings, q['palm'], CLOTH, flip=True, cap_end=True)

        # 甲の革の台座と鋼板
        dorsal = .50
        yc, zc = -1.18, -.02
        tilt = np.array([0.03, 1, 0]); tilt /= np.linalg.norm(tilt)
        X = np.array([1, -.03, 0]); X /= np.linalg.norm(X)
        Zv = np.array([0, 0, 1.])
        c = np.array([dorsal, yc, zc])
        m.box(c + X * -.02, X * .06, tilt * .90, Zv * .80, 'hand', q['back'], CLOTH, 'XYyZz', .03)
        self.plate(c + X * .085, X, tilt, Zv, .81, .71, .065, q['plate'], 'hand')
        for sy in (-1, 1):
            for sz in (-1, 1):
                self.rivet(c + X * .155 + tilt * sy * .70 + Zv * sz * .60, X, tilt, Zv, .062, .05, q['brass'], 'hand')
        # 拳の付け根を守る小さな鋼（指ごとに1枚、付け根の回転に半分ついて行く）
        for f in ('index', 'middle', 'ring', 'pinky'):
            r0 = R.RAD[f][0]
            self.plate(np.array([r0 + .185, -.02, 0]), np.array([1, 0, 0]), np.array([0, 1., 0]), Zv,   .235, .25 if f != 'pinky' else .215, .06, q['knuckle'], f'{f}0@0.75' if self.fp else f'{f}0@0.5')

        # 手首の革帯とバックル
        b = 'wrist@0.25' if self.fp else 'wrist@0'
        self.band(b, .30, .78, .865, .655, .615, q['strap'], N, .06)
        yc, x0 = .54, .70
        st = q['steel']
        for dy, dz, hy, hz in ((.27, .10, .05, .33), (-.27, .10, .05, .33), (0, .38, .30, .05), (0, -.18, .30, .05)):
            m.box((x0, yc + dy, dz), (.055, 0, 0), (0, hy, 0), (0, 0, hz), b, st, METAL, 'xXYyZz', .25)
        if self.fp:
            m.box((x0 + .03, yc, .12), (.035, 0, 0), (0, .035, 0), (0, 0, .30), b, q['brass'], METAL, 'XYyZz', .2)
        m.box((x0 - .035, yc, -.32), (.035, 0, 0), (0, .17, 0), (0, 0, .36), b, q['tail'], CLOTH, 'xXYyZz', .05)
        m.box((x0 + .02, yc, -.50), (.035, 0, 0), (0, .24, 0), (0, 0, .055), b, q['strap2'], CLOTH, 'xXYyZz', .1)

    def plate(self, c, X, Y, Z, hy, hz, th, rect, bone):
        """面取りした鋼板。真ん中を僅かに反らせる"""
        m = self.m
        x, y, w, h = rect
        bz, by = hz - .07, hy - .07
        U = lambda z: x + w * (.5 + .5 * z / hz)
        V = lambda t: y + h * (.5 - .5 * t / hy)
        cols = (-bz, -bz * .36, bz * .36, bz) if self.fp else (-bz, bz)
        lift = lambda z: th - (.04 if hz > .4 else .02) * (z / hz) ** 2
        for a, b in zip(cols[:-1], cols[1:]):
            m.poly([c + X * lift(a) - Y * by + Z * a, c + X * lift(a) + Y * by + Z * a, c + X * lift(b) + Y * by + Z * b, c + X * lift(b) - Y * by + Z * b][::1],
                   [(U(a), V(-by)), (U(a), V(by)), (U(b), V(by)), (U(b), V(-by))], bone, METAL)
        lo = -.05 if hz > .4 else -.17
        e = lift(bz)
        for s in (-1, 1):                         # 上下と左右の面取り
            q = [c + X * e + Y * s * by - Z * bz, c + X * lo + Y * s * hy - Z * hz, c + X * lo + Y * s * hy + Z * hz, c + X * e + Y * s * by + Z * bz]
            t = [(U(-bz), V(s * by)), (U(-hz), V(s * hy)), (U(hz), V(s * hy)), (U(bz), V(s * by))]
            m.poly(q if s > 0 else q[::-1], t if s > 0 else t[::-1], bone, METAL)
            q = [c + X * e - Y * by + Z * s * bz, c + X * e + Y * by + Z * s * bz, c + X * lo + Y * hy + Z * s * hz, c + X * lo - Y * hy + Z * s * hz]
            t = [(U(s * bz), V(-by)), (U(s * bz), V(by)), (U(s * hz), V(hy)), (U(s * hz), V(-hy))]
            m.poly(q if s > 0 else q[::-1], t if s > 0 else t[::-1], bone, METAL)

    def rivet(self, c, X, Y, Z, r, h, rect, bone):
        self.m.box(c, X * h, (Y + Z) * r * .72, (Z - Y) * r * .72, bone, rect, METAL, 'XYyZz', .35) if self.fp else None

    def band(self, bone, y0, y1, hz, hp, hd, rect, N, th):
        rings = []
        for y, k in ((y0 + .02, -th), (y0, 0), (y0 + .04, .025), ((y0 + y1) / 2, .035), (y1 - .04, .025), (y1, 0), (y1 - .02, -th)) if self.fp else ((y0, -th), (y0, .02), (y1, .02), (y1, -th)):
            rings.append((oval((0, y, 0), (hp + k, hd + k), hz + k, 2.7, N), bone, 1 - (y - y0) / (y1 - y0)))
        self.m.loft(rings, rect, CLOTH)

    # ---- 前腕（一人称） ----
    ARM = np.array([(0.3, .80, .60, .56), (1.0, .85, .68, .62), (2.0, .97, .82, .74), (3.5, 1.16, 1.02, .92), (5.0, 1.30, 1.16, 1.06), (7.0, 1.42, 1.28, 1.18), (12, 1.5, 1.4, 1.3)])

    def arm(self, y):
        """(半幅z, 掌側厚, 甲側厚)"""
        a = self.ARM
        return [np.interp(y, a[:, 0], a[:, i]) for i in (1, 2, 3)]

    def forearm(self, q):
        m, N = self.m, 16
        # 包帯: 一周で1段ずれる本物の螺旋。輪ごとに重なりの段差を付ける
        H = 7.6
        rows = []
        for t in range(int(H / PITCH) + 2):
            for ph, k in ((0, .075), (.10, .085), (.55, .045), (.94, .0)):
                rows.append((t + ph, k))
        ids = []
        x, y, w, h = q['bandage']
        for t, k in rows:
            row = []
            for i in range(N + 1):
                a = i / N
                s = (t - a) * PITCH
                s = min(max(s, 0), H)
                yy = .70 + s * .93
                hz, hp, hd = self.arm(yy)
                p = oval((0, yy, 0), (hp + k, hd + k), hz + k, 2.3, N)[i]
                row.append(m.vert(p, (x + w * a, y + h * s / H), 'arm'))
            ids.append(row)
        for i in range(len(ids) - 1):
            for k in range(N):
                if all(abs(m.uv[a][1] - m.uv[b][1]) < 1e-6 for a, b in ((ids[i][k], ids[i + 1][k]), (ids[i][k + 1], ids[i + 1][k + 1]))):
                    continue
                m.quad(ids[i][k], ids[i][k + 1], ids[i + 1][k + 1], ids[i + 1][k], CLOTH)
        # 手首側の口は革帯の内側へ
        # 交差する朱の紐
        for sgn in (-1, 1):
            n = 40
            path = []
            for i in range(n + 1):
                f = i / n
                yy = 2.36 + f * 2.45
                th = 2 * np.pi * (.5 + sgn * f * 1.0 + .0)
                hz, hp, hd = self.arm(yy)
                e = .115
                co, si = np.cos(th), np.sin(th)
                px = -np.sign(co) * abs(co) ** .87 * ((hp if co > 0 else hd) + e)
                pz = np.sign(si) * abs(si) ** .87 * (hz + e)
                path.append((np.array([px, yy, pz]), np.array([px / (hd * hd), 0, pz / (hz * hz)])))
            self.tube(path, .058, q['cord'], 'arm')
        # 鋼の細い籠手
        y0, y1 = 1.12, 6.35
        secs = [(y0, .03), (y0 + .42, .40), (2.6, .47), (4.4, .53), (y1 - .30, .56), (y1, .40)]
        gx, gy, gw, gh = q['guard']
        prev = None
        for yy, hw in secs:
            hz, hp, hd = self.arm(yy)
            bx = hd + .10
            V = gy + gh * (1 - (yy - y0) / (y1 - y0))
            drop = lambda z: .20 * (z / .56) ** 2
            pts = [(bx - drop(hw) - .08, yy, -hw), (bx - drop(hw) + .05, yy, -hw), (bx + .15, yy, 0), (bx - drop(hw) + .05, yy, hw), (bx - drop(hw) - .08, yy, hw)]
            us = [gx + gw * u for u in (.0, .5 - .5 * hw / .56, .5, .5 + .5 * hw / .56, 1)]
            cur = (pts, us, V)
            if prev:
                for k in range(4):
                    a, b = prev, cur
                    m.poly([a[0][k], b[0][k], b[0][k + 1], a[0][k + 1]], [(a[1][k], a[2]), (b[1][k], b[2]), (b[1][k + 1], b[2]), (a[1][k + 1], a[2])], 'arm', METAL)
            prev = cur
        # 籠手を留める革帯
        for yy in (1.92, 5.35):
            hz, hp, hd = self.arm(yy)
            self.band('arm', yy - .17, yy + .17, hz + .12, hp + .12, hd + .30, q['strap2'], 20, .10)
            self.rivet(np.array([hd + .36, yy, 0]), np.array([1., 0, 0]), np.array([0, 1., 0]), np.array([0, 0, 1.]), .085, .05, q['brass'], 'arm')
        # 袖
        rows = []
        for yy, k, v in ((7.15, .06, .09), (6.98, .14, .02), (6.94, .30, .0), (7.10, .36, .04), (7.40, .34, .10), (8.0, .30, .22), (8.8, .42, .40), (9.8, .46, .62), (11.5, .60, 1.0)):
            hz, hp, hd = self.arm(yy)
            pts = oval((0, yy, 0), (hp + k, hd + k), hz + k, 2.2, N)
            if yy > 7.5:
                a = np.arange(N + 1) % N / N * 2 * np.pi
                pts *= (1 + .035 * np.sin(a * 3 + yy * 2.2))[:, None] ** np.array([1, 0, 1])
            rows.append((pts, 'arm', v))
        m.loft(rows, q['sleeve'], SLEEVE)

    def tube(self, path, r, rect, bone):
        m = self.m
        x, y, w, h = rect
        rows = []
        for i, (p, n) in enumerate(path):
            n = n / np.linalg.norm(n)
            t = path[min(i + 1, len(path) - 1)][0] - path[max(i - 1, 0)][0]
            t = t / np.linalg.norm(t)
            b = np.cross(t, n)
            v = y + h * i / (len(path) - 1)
            rows.append([m.vert(p + b * r * c + n * r * s, (x + w * u, v), bone) for c, s, u in ((-1.1, -.6, 0), (-.75, .7, .3), (.75, .7, .7), (1.1, -.6, 1))])
        for i in range(len(rows) - 1):
            for k in range(3):
                q = (rows[i][k], rows[i][k + 1], rows[i + 1][k + 1], rows[i + 1][k])
                P0, P1, P2 = (m.pos[j] for j in q[:3])
                out = np.dot(np.cross(P1 - P0, P2 - P0), path[i][1]) if k == 1 else None
                if k == 0:
                    a, b, c = (m.pos[j] for j in (rows[i][1], rows[i][2], rows[i + 1][2]))
                    out = np.dot(np.cross(b - a, c - a), path[i][1])
                if k < 2:
                    sgn = out > 0
                m.quad(*(q if sgn else q[::-1]), CLOTH)

    # ---- 前腕（三人称）: 4x4 の腕箱にかぶせる ----
    def forearm_tp(self, q):
        """単位は「手の px」。Java 側で手と同じ倍率を掛けた後の寸法が腕箱に合うように作る"""
        m = self.m
        S = 1 / TP_SCALE
        h = 2.0 * S
        rows = []
        top = 2.55 * S
        for y, k, v in ((-.02, -.55, .0), (0, .16, .02), (top, .16, .40), (top + .02, -.05, .42)):
            rows.append((oval((0, y, 0), h + k * S * 1.3, h + k * S * 1.3, 7, 8), 'arm', v))
        # 8角形だと角が落ちるので、箱は専用に組む
        self.boxring('arm', 0.0, top, h + .20 * S, q['bandage'], .05, .40)
        self.boxring('arm', .10 * S, .72 * S, h + .34 * S, q['strap'], 0, 1)
        self.boxring('arm', 1.75 * S, 2.15 * S, h + .32 * S, q['strap2'], 0, 1)
        st = q['steel']
        x0 = h + .40 * S
        for dy, dz, hy, hz in ((.30, 0, .07, .42), (-.30, 0, .07, .42), (0, .40, .36, .07), (0, -.40, .36, .07)):
            m.box((x0, (.41 + dy) * S, dz * S), (.10 * S, 0, 0), (0, hy * S, 0), (0, 0, hz * S), 'arm', st, METAL, 'XYyZz', .25)
        m.box((h + .34 * S, 1.75 * S, 0), (.16 * S, 0, 0), (0, .95 * S, 0), (0, 0, .85 * S), 'arm', q['guard'], METAL, 'XYyZz', .22)

    def boxring(self, bone, y0, y1, h, rect, v0, v1):
        m = self.m
        x, y, w, hh = rect
        C = [(-h, -h), (-h, h), (h, h), (h, -h)]          # (x,z) 掌側から
        for k in range(4):
            (ax, az), (bx, bz) = C[k], C[(k + 1) % 4]
            ua, ub = (x + w * (((k / 4) - .125) % 1), x + w * (((k / 4) - .125) % 1 + .25)) if k else (x + w * .75, x + w)
            m.poly([(ax, y0, az), (bx, y0, bz), (bx, y1, bz), (ax, y1, az)],
                   [(ua, y + hh * v0), (ub, y + hh * v0), (ub, y + hh * v1), (ua, y + hh * v1)], bone, CLOTH)
        for yy, up in ((y0, False), (y1, True)):
            v = y + hh * (v1 if up else v0)
            q = [(-h, yy, -h), (-h, yy, h), (h, yy, h), (h, yy, -h)]
            t = [(x + 1, v), (x + 9, v), (x + 9, v + 2), (x + 1, v + 2)]
            m.poly(q if up else q[::-1], t, bone, CLOTH)


TP_SCALE = 1.16


def rest_palette():
    p = R.palette(ZERO)
    for t in R.LEVELS:
        p[f'wrist@{t:g}'] = np.eye(4)
    p['arm'] = np.eye(4)
    return p


def build(fp, rects):
    b = Builder(fp)
    b.palm(rects)
    for f in R.FINGERS:
        b.finger(f, rects)
    (b.forearm if fp else b.forearm_tp)(rects)
    return b.m.finish(rest_palette())


def bake_ao(m):
    """静止姿勢で半球へ光線を飛ばし、くぼみ・重なりを暗くする"""
    from numba import njit, prange

    @njit(parallel=True, fastmath=True)
    def run(P, N, T, dirs, maxd):
        out = np.zeros(len(P))
        cen = np.zeros((len(T), 4))
        for j in prange(len(T)):
            for c in range(3):
                cen[j, c] = (T[j, 0, c] + T[j, 1, c] + T[j, 2, c]) / 3
            r = 0.0
            for k in range(3):
                r = max(r, np.sqrt(((T[j, k] - cen[j, :3]) ** 2).sum()))
            cen[j, 3] = r
        for i in prange(len(P)):
            hit = tot = 0.0
            o = P[i] + N[i] * .025
            near = np.empty(len(T), np.int64)
            nn = 0
            for j in range(len(T)):
                dx, dy, dz = cen[j, 0] - o[0], cen[j, 1] - o[1], cen[j, 2] - o[2]
                if dx * dx + dy * dy + dz * dz < (maxd + cen[j, 3]) ** 2:
                    near[nn] = j; nn += 1
            for d in dirs:
                w = d[0] * N[i, 0] + d[1] * N[i, 1] + d[2] * N[i, 2]
                if w <= .05:
                    continue
                tot += w
                best = maxd
                for jj in range(nn):
                    t = T[near[jj]]
                    e1, e2 = t[1] - t[0], t[2] - t[0]
                    px = d[1] * e2[2] - d[2] * e2[1]; py = d[2] * e2[0] - d[0] * e2[2]; pz = d[0] * e2[1] - d[1] * e2[0]
                    det = e1[0] * px + e1[1] * py + e1[2] * pz
                    if abs(det) < 1e-9:
                        continue
                    s = o - t[0]
                    u = (s[0] * px + s[1] * py + s[2] * pz) / det
                    if u < 0 or u > 1:
                        continue
                    qx = s[1] * e1[2] - s[2] * e1[1]; qy = s[2] * e1[0] - s[0] * e1[2]; qz = s[0] * e1[1] - s[1] * e1[0]
                    v = (d[0] * qx + d[1] * qy + d[2] * qz) / det
                    if v < 0 or u + v > 1:
                        continue
                    k = (e2[0] * qx + e2[1] * qy + e2[2] * qz) / det
                    if .001 < k < best:
                        best = k
                hit += w * (1 - best / maxd)
            out[i] = hit / max(tot, 1e-6)
        return out
    n = 96
    i = np.arange(n) + .5
    ph = np.arccos(1 - 2 * i / n); th = np.pi * (1 + 5 ** .5) * i
    dirs = np.stack([np.cos(th) * np.sin(ph), np.sin(th) * np.sin(ph), np.cos(ph)], 1)
    # 手と前腕を僅かに指を曲げた姿勢で測る（伸ばしきりより自然な影になる）
    Q = np.array(m.quads)
    P = m.rest_pos
    T = np.concatenate([P[Q[:, [0, 1, 2]]], P[Q[:, [0, 2, 3]]]])
    occ = run(P, m.rest_nrm, T, dirs, 1.1)
    return np.clip(1 - .85 * occ, .25, 1)


def export(m, ao, path, texture, scale):
    bones = sorted(set(m.bone))
    idx = {b: i for i, b in enumerate(bones)}
    # 同じ頂点をまとめる
    table, verts, remap = {}, [], []
    mat_of = {}
    for q, mt in zip(m.quads, m.mat):
        for i in q:
            mat_of.setdefault(i, mt)
    for i in range(len(m.pos)):
        v = (idx[m.bone[i]], *np.round(m.pos[i], 3), *np.round(m.uv[i] / SIZE, 4), *np.round(m.nrm[i], 2), round(float(ao[i]), 2), mat_of.get(i, 0))
        v = tuple(float(x) if not isinstance(x, int) else x for x in v)
        if v not in table:
            table[v] = len(verts); verts.append(v)
        remap.append(table[v])
    quads = [[remap[i] for i in q] for q in m.quads]
    f = lambda x: int(x) if float(x).is_integer() else x
    out = {'texture': texture, 'scale': scale, 'bones': bones,
           'layout': 'bone,x,y,z,u,v,nx,ny,nz,ao,mat', 'materials': ['skin', 'gear', 'metal', 'sleeve', 'nail'],
           'verts': [f(x) for v in verts for x in v], 'quads': [i for q in quads for i in q]}
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(out, separators=(',', ':')))
    print(f'{path.name}: 頂点 {len(verts)} / 四角形 {len(quads)} / 骨 {len(bones)} / {path.stat().st_size // 1024}KB')


def main():
    A, rects = Builder.atlas()
    tex = RES / 'textures/nk/player'
    tex.mkdir(parents=True, exist_ok=True)
    im = Image.fromarray((np.clip(A.img, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(tex / 'hand.png', optimize=True)
    # 三人称用: 透明部分を混ぜないよう、乗算してから縮める
    k = 4
    a = A.img.copy(); a[..., :3] *= a[..., 3:]
    a = a.reshape(SIZE // k, k, SIZE // k, k, 4).mean((1, 3))
    a[..., :3] /= np.maximum(a[..., 3:], 1e-6); a[..., 3] = a[..., 3] > 0
    Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA').save(tex / 'hand_lo.png', optimize=True)
    print('atlas used rows', A.y + A.row)
    for fp, name, t in ((True, 'hand_fp', 'hand'), (False, 'hand_tp', 'hand_lo')):
        m = build(fp, rects)
        export(m, bake_ao(m), RES / f'nk_models/player/{name}.json', f'textures/nk/player/{t}.png', 1.0 if fp else TP_SCALE)


if __name__ == '__main__':
    main()
