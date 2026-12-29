"""化身の面のうち、緋扇の後に彫った五つ。彫り台と書き出しは keshin_men.py（こちらから直接は動かさない）"""
import math

import numpy as np
from scipy import ndimage
from scipy.interpolate import PchipInterpolator

from keshin_nui import bez, rgb, smooth, vnoise


def make(Men, seg, g, kintsugi, W, H):
    class Kao(Men):
        """四つに共通の彫り: 額・眼窩・鼻・口元の丘"""
        nose = .20

        def face(self, x, y, cheek=.10, socket=.09, nose_w=1.0):
            X = np.abs(x)
            z = cheek * g(np.hypot((X - .50) / 1.15, y + .14), .34)
            z -= socket * g(np.hypot((X - .40) / 1.5, (y - .25) / .8), .24)
            z += .05 * g(np.hypot(x / 1.7, y - .82), .45)
            r = PchipInterpolator([-.34, -.29, -.20, .05, .38, .60], [.0, .10, 1.0, .72, .30, 0])(np.clip(y, -.34, .60)) * self.nose
            wn = np.interp(y, [-.28, -.15, .05, .45], [.125, .115, .080, .065]) * nose_w
            z += r * g(X, wn)
            z += .055 * g(np.hypot(X - .115 * nose_w, (y + .215) / .85), .060)
            z -= .05 * g(np.hypot(X - .070 * nose_w, (y + .27) / .6), .034)
            z += .07 * g(np.hypot(x / 1.5, y + .52), .20)               # 口元の丘
            z += .10 * g(np.hypot(x / 1.3, y + 1.08), .19)              # 顎
            z -= .035 * g(np.hypot(x / 2.0, y + .84), .055)
            return z

        def start(self, stops, rough=.0, seed=5):
            n1 = vnoise(W, H, 70, 70, seed) * .6 + vnoise(W, H, 22, 40, seed + 1) * .4
            t = np.clip(.66 - self.ao * .58 + .12 * self.n[..., 1] + .06 * n1 + rough, 0, 1)
            xs = [s[0] for s in stops]
            self.C = np.stack([np.interp(t, xs, [rgb(s[1])[i] for s in stops]) for i in range(3)], -1)
            self.Mt = np.zeros((H, W, 3))

        def put(self, m, c, gold=None, glow=0.0):
            m = np.clip(m, 0, 1)
            c = c if isinstance(c, np.ndarray) and c.ndim == 3 else np.broadcast_to(rgb(c), self.C.shape)
            self.C[:] = self.C * (1 - m[..., None]) + c * m[..., None]
            if gold is not None:
                self.Mt[..., 0] = self.Mt[..., 0] * (1 - m) + gold * m
            self.Mt[..., 1] = self.Mt[..., 1] * (1 - m) + glow * m

        def metal(self, stops):
            sh = np.clip(.62 - self.ao * .6 + .22 * self.n[..., 1], 0, 1)
            return np.stack([np.interp(sh, [0, .3, .6, .85, 1], [rgb(k)[i] for k in stops]) for i in range(3)], -1)

        def gold(self):
            return self.metal((0x4a2508, 0x9c6218, 0xdba23a, 0xf7d67a, 0xfff4c8))

        def silver(self):
            return self.metal((0x2a3442, 0x64788c, 0xaebfcc, 0xe2edf2, 0xffffff))

        def rim(self, c, w=12):
            e = np.minimum(1, (1 - np.abs(self.s)) * w)
            self.put((1 - e) * .9, c, 1)

    class Chihaya(Kao):
        """千早: 塗らない檜の白木。笑いも怒りもしない。彫りの深さがそのまま年輪になる"""
        edge = [(1.32, .26), (1.26, .46), (1.1, .68), (.8, .85), (.4, .91), (0, .88), (-.4, .79), (-.75, .62), (-1.0, .45), (-1.2, .28), (-1.30, .16), (-1.34, .07)]
        depth, nose = .36, .19

        def sculpt(self, x, y):
            X, M = np.abs(x), self.masks
            z = self.face(x, y, .07, .10, .85)
            # 眉の稜線だけ。鼻筋から真っ直ぐこめかみへ
            d, al = seg(X, y, bez([(.05, .30), (.10, .44), (.30, .52), (.76, .47)], 20))
            z += .055 * g(d, .070) * (1 - .55 * al)
            # 目: ほとんど閉じた、細く真っ直ぐな切れ込み
            q = (X - .40) / .255
            mid = .175 - .020 * q + .018 * (1 - q * q)
            hw = .021 * np.clip(1 - np.abs(q) ** 3, 0, 1)
            M['eye'] = (np.abs(y - mid) < hw) & (np.abs(q) < 1)
            dl, _ = seg(X, y, [(.40 + .255 * t, .175 - .020 * t + .018 * (1 - t * t)) for t in np.linspace(-1.04, 1.10, 30)])
            M['lid'] = dl
            z += .060 * g(np.hypot((X - .40) / 1.9, (y - .245) / .75), .115)   # 伏せた瞼の丸み
            z -= .030 * g(dl, .020)
            # 口: 真一文字
            dm, am = seg(X, y, [(0, -.600), (.10, -.594), (.20, -.602), (.255, -.606)])
            M['mouth'] = dm
            z += .040 * g(np.hypot(X / 1.9, y + .545), .075) + .045 * g(np.hypot(X / 1.6, y + .665), .075)
            z -= .045 * g(dm, .016)
            return z

        def paint(self, x, y):
            self.start([(0, 0x8a6a48), (.28, 0xc9a878), (.52, 0xe8d3ac), (.78, 0xf6e9cc), (1, 0xfffaf0)])
            # 年輪: 深さの等高線に、木目のゆらぎ
            t = self.z * 34 + 1.6 * vnoise(W, H, 90, 260, 21) + .5 * vnoise(W, H, 16, 120, 22) + x * 1.4
            f = t % 1
            ring = smooth(.0, .72, f) * smooth(1.0, .90, f)
            self.put(ring * .30, 0xc08a50)
            self.put(smooth(.80, .88, f) * smooth(.97, .92, f) * .38, 0x94602e)
            pore = vnoise(W, H, 2.2, 34, 23) + .5 * vnoise(W, H, 5, 60, 24)
            self.put(smooth(.55, .95, pore) * .16, 0x9a6c3c)
            self.put(smooth(.30, .80, self.ridge) * .55, 0xfffdf4)       # 鑿で削いだ角の白
            self.put(smooth(.34, .80, self.ao) * .40, 0x7a5a3c)
            self.put(smooth(.020, .010, self.masks['lid']) * .75, 0x3a2a1e)
            self.put(smooth(.013, .005, self.masks['mouth']) * .80, 0x4a3324)
            # ひとすじの割れと、それを留める千切り（木の留め）
            d, al = seg(x, y, [(.30, 1.34), (.27, 1.10), (.31, .92), (.28, .74), (.30, .62)])
            self.put(smooth(.010 * (1.3 - al), .003, d), 0x3a2718)
            for yy in (1.02, .84):
                xx = np.abs(x - np.interp(yy, [.74, .92, 1.10], [.28, .31, .27]))
                k = (np.abs(y - yy) < .016 + xx * .32) & (xx < .062)
                self.put(ndimage.gaussian_filter(k * 1.0, .8), 0x5a3a20, .05)
            self.rim(self.silver(), 20)
            for sx in (-1, 1):                                            # 緒を通す穴の、銀の座
                r = np.hypot(x - sx * .80, y - .30)
                self.put(smooth(.052, .044, r), self.silver(), 1)
                self.put(smooth(.026, .020, r), 0x1a1410, 0)
            return self.C, self.Mt, self.masks['eye'] * 1.0

    class Mio(Kao):
        """澪: 薄青の女面。上を向けば微笑み、伏せれば泣く。左の目から銀の涙がひとすじ"""
        edge = [(1.32, .34), (1.26, .56), (1.1, .77), (.8, .92), (.4, .97), (0, .95), (-.4, .86), (-.75, .68), (-1.0, .48), (-1.2, .29), (-1.30, .16), (-1.34, .07)]
        depth, nose = .40, .17

        def sculpt(self, x, y):
            X, M = np.abs(x), self.masks
            z = self.face(x, y, .13, .075, .80)
            # 髪: 額の真ん中で分け、こめかみへ流れる
            line = PchipInterpolator([0, .12, .35, .62, .84, .95], [1.02, .99, .88, .66, .30, -.20])(np.clip(X, 0, .95))
            hair = smooth(0, .02, y - line)
            z += .045 * smooth(-.01, .05, y - line) + hair * .012 * np.sin((y - line) * 70 + X * 9)
            M['hair'], M['line'] = hair, np.abs(y - line)
            z -= .05 * g(X, .018) * hair
            # 目: 下弦の弓。瞼が重く被る
            q = (X - .40) / .25
            low = .115 - .050 * (1 - q * q) + .030 * q
            up = low + .072 * np.clip(1 - q * q, 0, 1) ** .7
            M['eye'] = (np.minimum(y - low, up - y) > 0) & (np.abs(q) < 1)
            eu, _ = seg(X, y, [(.40 + .25 * t, .115 - .050 * (1 - t * t) + .030 * t + .072 * max(0, 1 - t * t) ** .7) for t in np.linspace(-1.08, 1.16, 40)])
            el, _ = seg(X, y, [(.40 + .25 * t, .115 - .050 * (1 - t * t) + .030 * t) for t in np.linspace(-1.04, 1.08, 40)])
            M['up'], M['low'] = eu, el
            z += .070 * g(np.hypot((X - .40) / 1.9, (y - .225) / .8), .11) + .022 * g(el - .03, .030)
            # 口: 少し開いて、口角だけ上がる
            t = np.clip(X / .235, 0, 1.2)
            top, bot = -.575 + .050 * t ** 2, -.660 + .135 * t ** 2.2
            gap = np.minimum(top - y, y - bot)
            M['mouth'] = smooth(0, .012, gap) * (X < .235)
            a, _ = seg(X, y, [(.255 * k, -.555 + .055 * k ** 2 - .020 * math.exp(-(k / .16) ** 2)) for k in np.linspace(0, 1, 30)])
            b, _ = seg(X, y, [(.245 * k, -.690 + .165 * k ** 2.2) for k in np.linspace(0, 1, 30)])
            M['lipu'], M['lipl'] = a, b
            z += .040 * g(a, .042) + .050 * g(b, .050) - .10 * M['mouth']
            M['teeth'] = smooth(0, .006, y - (top - .040)) * M['mouth']
            z += .07 * M['teeth']
            # 涙
            d, al = seg(x, y, bez([(.36, .06), (.37, -.04), (.42, -.16), (.415, -.30)], 24))
            M['trail'] = smooth(.014, .009, d - .006 * al)
            r = np.hypot((x - .415) / 1.0, np.where(y > -.34, (y + .34) / 2.0, (y + .34)))
            M['tear'] = smooth(.052, .046, r)
            z += .030 * M['trail'] + .065 * np.sqrt(np.clip(1 - (r / .054) ** 2, 0, 1))
            return z

        def paint(self, x, y):
            M, X = self.masks, np.abs(x)
            self.start([(0, 0x2e4a66), (.25, 0x7a9db6), (.5, 0xb9d3de), (.76, 0xdcecf0), (1, 0xf8feff)])
            # 頬と瞼に差した水色、貫入
            self.put(g(np.hypot((X - .58) / 1.2, y + .10), .26) * .42, 0x7fb6d6)
            self.put(g(np.hypot((X - .40) / 1.7, (y - .25) / .9), .13) * .38, 0x5a93bd)
            crack = np.abs(vnoise(W, H, 54, 54, 31)) + .5 * np.abs(vnoise(W, H, 19, 19, 32))
            self.put(smooth(.030, .010, crack) * .28, 0x4a7490)
            self.put(smooth(.38, .80, self.ao) * .45, 0x2a4260)
            # 眉: 額の高い所へ、霞のようにふたつ
            self.put(g(np.hypot((X - .34) / 2.1, (y - .66) / .8), .085) * .85, 0x2c4a72)
            # 髪
            hh = np.clip(.45 + .4 * np.sin((y * 40 + X * 26) + 2 * vnoise(W, H, 60, 20, 33)), 0, 1)
            self.put(M['hair'], rgb(0x0b1524) * (1 - hh[..., None]) + rgb(0x1d3a5e) * hh[..., None], .28)
            self.put(smooth(.012, .006, M['line']), self.silver(), 1)
            for k, (px, py, q) in enumerate(((.62, .94, 1.0), (.50, 1.06, .7), (.74, .80, .7))):   # 髪に挿した波頭の銀
                r = np.hypot(X - px, y - py) / (.075 * q)
                self.put((np.abs(r - .8) < .16) * M['hair'], self.silver(), 1)
                self.put((r < .34) * M['hair'], self.silver(), 1)
            # 目
            self.put(smooth(.030, .020, M['up']), 0x0c1626, .3)
            self.put(smooth(.012, .007, M['low']) * .8, 0x1c3452)
            # 唇: 深い藍に濡れた照り。鉄漿の歯
            self.put(smooth(.040, .032, np.minimum(M['lipu'], M['lipl'])) * (1 - M['mouth']), 0x24407a, .45)
            self.put(smooth(.016, .006, M['lipl'] - .004) * smooth(.12, .04, X) * .5, 0x9fc4ee, .5)
            self.put(M['mouth'], 0x060a14, .1)
            self.put(M['teeth'], 0x1b2434, .8)
            self.put(M['trail'], self.silver(), 1, .25)
            self.put(M['tear'], self.silver(), 1, .45)
            kintsugi(self, self.C, self.Mt, [(-.96, .02), (-.80, -.06), (-.70, -.20), (-.60, -.26)], .010, 7)
            self.rim(self.silver(), 16)
            return self.C, self.Mt, M['eye'] * 1.0

    class Toonari(Kao):
        """遠鳴: 黒漆。片目を閉じて遠くの雷を聴く。閉じた目を貫いて、金の稲妻が額から顎まで割る"""
        edge = [(1.32, .20), (1.26, .42), (1.1, .68), (.8, .88), (.4, .95), (0, .90), (-.4, .78), (-.75, .58), (-1.0, .39), (-1.2, .22), (-1.30, .12), (-1.34, .05)]
        depth, nose = .42, .27

        def sculpt(self, x, y):
            X, M = np.abs(x), self.masks
            z = self.face(x, y, .12, .13, .95)
            # 頬骨は面で落とす（丸めない）
            z += .06 * np.clip(1 - np.abs(X * .8 + y * .55 - .36) / .16, 0, 1) * smooth(.95, .7, X)
            # 眉: 折れた稲妻。開いた目の側だけ高く跳ねる
            brow = np.zeros_like(x)
            for sx in (-1, 1):
                up = .13 if sx < 0 else 0
                d, al = seg(x * sx, y, [(.10, .42), (.36, .60 + up), (.44, .50 + up), (.72, .70 + up), (.74, .60 + up), (.93, .86 + up)])
                w = .062 * (1.10 - .75 * al)
                m = smooth(w, w * .78, d) * (x * sx > 0)
                z += .075 * smooth(w * 1.2, w * .3, d) * (x * sx > 0)
                brow = np.maximum(brow, m)
            M['brow'] = brow
            # x<0 = 開いた目（大きな吊り目） x>0 = 閉じた目
            q = (X - .41) / .27
            low = .175 + .075 * q - .045 * (1 - q * q)
            up = low + .150 * np.clip(1 - np.abs(q) ** 2.4, 0, 1) ** .75
            M['eye'] = (np.minimum(y - low, up - y) > 0) & (np.abs(q) < 1) & (x < 0)
            pts = [(-(.41 + .27 * t), .175 + .075 * t - .045 * (1 - t * t)) for t in np.linspace(-1.05, 1.14, 40)]
            ptu = [(-(.41 + .27 * t), .175 + .075 * t - .045 * (1 - t * t) + .150 * max(0, 1 - abs(t) ** 2.4) ** .75) for t in np.linspace(-1.05, 1.12, 40)]
            M['lid'] = np.minimum(seg(x, y, pts)[0], seg(x, y, ptu)[0])
            z += .050 * g(M['lid'], .045)
            cl, _ = seg(x, y, [(.41 + .26 * t, .165 + .060 * t - .070 * (1 - t * t)) for t in np.linspace(-1.05, 1.15, 40)])
            M['shut'] = cl
            z += .085 * g(np.hypot((x - .41) / 1.8, (y - .235) / .85), .125) - .050 * g(cl, .018)
            for k in range(2):
                d, al = seg(x, y, [(.70, .20 + .05 * k), (.80, .20 + .10 * k), (.90, .24 + .14 * k)])
                z -= .025 * g(d, .014) * (1 - al * .5)
            # 口: 閉じて、片側だけ上がる
            dm, am = seg(x, y, bez([(-.33, -.50), (-.18, -.62), (.12, -.63), (.27, -.60)], 24))
            M['mouth'] = dm
            z += .055 * g(dm - .055, .040) - .060 * g(dm, .017)
            d, al = seg(X, y, bez([(.15, -.20), (.30, -.28), (.46, -.40), (.44, -.62)], 16))
            z -= .045 * g(d, .026) * np.sin(np.clip(al, .05, .95) * math.pi) ** .6
            # 角のように尖った額の稜
            z += .075 * g(X - .02, .040) * smooth(.62, 1.15, y)
            return z

        def paint(self, x, y):
            M, X = self.masks, np.abs(x)
            self.start([(0, 0x040308), (.35, 0x0d0a16), (.62, 0x1d1730), (.84, 0x3c3160), (1, 0x7f74b4)])
            self.Mt[..., 0] = .80                                         # 漆の照り
            # 根来: 角で黒がすれ、下の紫がのぞく
            wear = smooth(.50, .90, self.ridge + .28 * vnoise(W, H, 13, 13, 8) + .15 * vnoise(W, H, 5, 5, 9) - .14)
            self.put(wear * .75, 0x6a3fb0, .35)
            # 頬の雲: 金の砂子
            r = np.random.default_rng(12).random((H // 3 + 1, W // 3 + 1)).repeat(3, 0).repeat(3, 1)[:H, :W]
            near = g(np.hypot((X - .72) / 1.0, (y + .30) / 1.5), .28)
            self.put((r > .985 - near * .10) * smooth(.12, .3, near), self.gold(), 1)
            go = self.gold()
            self.put(M['brow'], go, 1)
            self.put(smooth(.040, .030, M['lid']), go, 1)
            self.put(smooth(.018, .010, M['shut']), go, 1)
            self.put(smooth(.014, .007, M['mouth']), go, 1)
            # 稲妻: 額から閉じた目を貫いて顎へ。中が光る
            zig = [(.02, 1.33), (.16, 1.04), (.05, .92), (.30, .56), (.22, .46), (.47, .10), (.35, -.02), (.56, -.40), (.44, -.48), (.50, -.80)]
            d, al = seg(x, y, zig)
            w = .030 * (1.15 - .75 * al)
            self.put(smooth(w * 1.9, w * 1.5, d), go, 1)
            self.put(smooth(w * .9, w * .5, d), 0xfff2b0, .3, .95)
            for p in ([(.05, .92), (-.12, .74), (-.08, .66)], [(.47, .10), (.68, .00), (.66, -.08), (.82, -.22)], [(.56, -.40), (.70, -.54)]):
                d, al = seg(x, y, p)
                self.put(smooth(.015 * (1.2 - al), .008 * (1.2 - al), d), 0xffe48a, .6, .7)
            self.rim(go, 14)
            return self.C, self.Mt, M['eye'] * 1.0

    class Iwato(Kao):
        """磐戸: 苔むした石の翁。丸顔で笑い、眉も髭も苔。顎は別の石を紐で吊る"""
        edge = [(1.32, .42), (1.24, .68), (1.08, .88), (.8, 1.02), (.4, 1.10), (0, 1.12), (-.4, 1.06), (-.75, .88), (-1.0, .66), (-1.2, .40), (-1.30, .22), (-1.34, .10)]
        depth, nose = .46, .22

        def sculpt(self, x, y):
            X, M = np.abs(x), self.masks
            z = self.face(x, y, .20, .06, 1.55)
            # 目: 笑って上へ反った弓
            q = (X - .44) / .29
            mid = .20 + .125 * (1 - q * q) - .035 * q
            hw = .030 * np.clip(1 - np.abs(q) ** 3, 0, 1)
            M['eye'] = (np.abs(y - mid) < hw) & (np.abs(q) < 1)
            e, _ = seg(X, y, [(.44 + .29 * t, .20 + .125 * (1 - t * t) - .035 * t) for t in np.linspace(-1.05, 1.1, 40)])
            M['lid'] = e
            z += .060 * g(e - .065, .035)
            # しわ: 額に三筋、目尻に放射、頬に深く
            M['cut'] = np.zeros_like(x)
            for k in range(3):
                d, al = seg(X, y, bez([(0, .74 + .15 * k), (.20, .80 + .15 * k), (.44, .78 + .14 * k), (.70 - .08 * k, .66 + .17 * k)], 20))
                m = g(d, .022) * smooth(1.0, .75, al)
                z -= .060 * m
                M['cut'] = np.maximum(M['cut'], m)
            for k in range(4):
                d, al = seg(X, y, [(.77, .20 - .03 * k), (.90, .22 - .10 * k), (1.03, .30 - .17 * k)])
                m = g(d, .018) * (1 - .5 * al)
                z -= .050 * m
                M['cut'] = np.maximum(M['cut'], m)
            d, al = seg(X, y, bez([(.22, -.16), (.46, -.20), (.80, -.34), (.74, -.66)], 20))
            m = g(d, .034) * np.sin(np.clip(al, .05, .98) * math.pi) ** .5
            z -= .085 * m
            M['cut'] = np.maximum(M['cut'], m)
            # 口: 横長に開いた笑い。歯は上に二本だけ
            t = np.clip(X / .47, 0, 1.2)
            top, bot = -.500 + .130 * t ** 2, -.665 + .270 * t ** 2.4
            gap = np.minimum(top - y, y - bot)
            M['mouth'] = smooth(0, .02, gap) * (X < .47)
            l = np.minimum(seg(X, y, [(.47 * k, -.50 + .13 * k * k) for k in np.linspace(0, 1, 30)])[0], seg(X, y, [(.47 * k, -.665 + .27 * k ** 2.4) for k in np.linspace(0, 1, 30)])[0])
            z += .060 * g(l, .050) * (1 - M['mouth']) - .15 * M['mouth']
            M['teeth'] = M['mouth'] * smooth(0, .01, y - (top - .085)) * (np.abs(np.abs(x) - .075) < .062)
            z += .12 * M['teeth']
            # 切り顎の継ぎ目
            s, _ = seg(X, y, [(0, -.735), (.40, -.700), (.66, -.560), (.98, -.44)])
            M['seam'] = s
            z -= .075 * g(s, .016)
            # 鑿の欠けと石の肌
            z += .010 * vnoise(W, H, 26, 26, 41) + .007 * vnoise(W, H, 9, 9, 42)
            chip = smooth(.52, .75, vnoise(W, H, 60, 60, 43))
            z -= chip * .022
            # 苔: 眉と髭は房になって盛り上がる。頬や額の上にも薄く
            bd = seg(X, y, bez([(.14, .46), (.34, .66), (.66, .66), (.92, .44)], 20))
            brow = smooth(.115, .06, bd[0] + .035 * vnoise(W, H, 9, 9, 44))
            beard = smooth(.24, .12, np.hypot(x / 1.05, (y + 1.17) / 1.1) + .035 * vnoise(W, H, 10, 10, 45))
            must = smooth(.075, .035, seg(X, y, bez([(.05, -.395), (.20, -.38), (.42, -.40), (.60, -.56)], 16))[0] + .02 * vnoise(W, H, 8, 8, 46)) * (1 - M['mouth'])
            thin = smooth(.12, .42, vnoise(W, H, 90, 90, 47) + .45 * vnoise(W, H, 22, 22, 48) + .55 * y - .42)
            tuft = np.maximum.reduce([brow, beard, must])
            z += tuft * (.075 + .020 * vnoise(W, H, 6, 6, 49)) + thin * (1 - tuft) * .012
            M['moss'], M['thin'] = tuft, thin * (1 - M['mouth'])
            return z

        def paint(self, x, y):
            M, X = self.masks, np.abs(x)
            sp = vnoise(W, H, 4, 4, 51) * .5 + vnoise(W, H, 2, 2, 52) * .5
            self.start([(0, 0x231f1f), (.28, 0x57514c), (.52, 0x8b847a), (.76, 0xb9b2a2), (1, 0xe6e0cf)], rough=sp * .10)
            self.put(smooth(.62, .8, sp) * .5, 0x3a3634)
            self.put(smooth(.10, .5, vnoise(W, H, 110, 180, 53)) * .30, 0x9a7a4e)       # 鉄錆の染み
            self.put(np.clip(M['cut'], 0, 1) * .55, 0x2a2423)
            self.put(smooth(.38, .85, self.ao) * .45, 0x1d1a1c)
            n = vnoise(W, H, 5, 5, 54) * .6 + vnoise(W, H, 14, 14, 55) * .5
            t = np.clip(.5 + .42 * n - .35 * self.ao, 0, 1)
            moss = np.stack([np.interp(t, [0, .35, .7, 1], [rgb(k)[i] for k in (0x16240e, 0x35521c, 0x6f8f30, 0xbccb62)]) for i in range(3)], -1)
            self.put(M['thin'] * .85, moss)
            self.put(M['moss'], moss)
            bloom = (np.random.default_rng(3).random((H // 6 + 1, W // 6 + 1)).repeat(6, 0).repeat(6, 1)[:H, :W] > .975) * M['moss']
            self.put(ndimage.gaussian_filter(bloom * 1.0, 1.2) * 1.6, 0xf4f0d0)           # 苔の花
            self.put(smooth(.020, .010, M['lid']) * .85, 0x1a1514)
            self.put(M['mouth'], 0x0d0a0c)
            self.put(M['teeth'], self.gold(), 1)
            self.put(smooth(.012, .005, M['seam']), 0x120f10)
            for sx in (-1, 1):                                             # 顎を吊る朱の紐
                d, _ = seg(x, y, [(sx * .80, -.40), (sx * .80, -.64)])
                self.put(smooth(.042, .034, d), 0xa02a1e, .1)
                self.put(smooth(.042, .034, d) * ((y * 60 + x * 40) % 1 < .3) * .5, 0x4a0f10)
            kintsugi(self, self.C, self.Mt, [(-.62, 1.24), (-.50, 1.05), (-.56, .90), (-.44, .72), (-.46, .60)], .016, 9)
            kintsugi(self, self.C, self.Mt, [(1.02, -.10), (.86, -.04), (.78, .06)], .013, 11)
            return self.C, self.Mt, M['eye'] * 1.0

    class Hokushin(Kao):
        """北辰: 目も口も無い白い面。顔らしい起伏が、あるかないかだけ残る。額から頬へ七つの穴が北斗に並び、奥の夜が星になって覗く"""
        edge = [(1.32, .30), (1.26, .50), (1.1, .71), (.8, .87), (.4, .93), (0, .90), (-.4, .80), (-.75, .63), (-1.0, .45), (-1.2, .28), (-1.30, .16), (-1.34, .07)]
        depth = .42
        HOKUTO = ((1.75, 2.08), (2.25, -.75), (-1.58, -1.75), (-2.42, .42), (-5.58, 1.08), (-8.25, 1.92), (-11.25, .08))
        ROT, KEI, AT = math.radians(38), .118, (.06, .16)

        def hoshi(self):
            c, s = math.cos(self.ROT), math.sin(self.ROT)
            return [(self.AT[0] + self.KEI * ((x + 4.6) * c - y * s), self.AT[1] + self.KEI * ((x + 4.6) * s + y * c)) for x, y in self.HOKUTO]

        def sculpt(self, x, y):
            X, M = np.abs(x), self.masks
            # 鼻筋・頬・眼窩・顎の、名残だけ。どれも縁を持たない
            z = .060 * g(np.hypot(x / .55, (y + .02) / 1.15), .30) + .030 * g(np.hypot(x / 1.7, y - .72), .42)
            z += .030 * g(np.hypot((X - .48) / 1.2, y + .22), .34) - .040 * g(np.hypot((X - .40) / 1.5, (y - .24) / .8), .24)
            z += .035 * g(np.hypot(x / 1.4, y + 1.0), .30)
            d = np.min([np.hypot(x - a, y - b) for a, b in self.hoshi()], 0)
            M['ana'] = d
            z += .030 * smooth(.095, .060, d) - .05 * smooth(.050, .030, d)
            P = self.hoshi()
            L = np.min([seg(x, y, [P[i], P[j]])[0] for i, j in ((0, 1), (1, 2), (2, 3), (3, 4), (4, 5), (5, 6), (3, 0))], 0)
            M['ito'] = L
            return z - .010 * g(L, .010)

        def paint(self, x, y):
            self.start([(0, 0x59668c), (.28, 0xaab6d2), (.50, 0xdfe5f0), (.74, 0xf6f8fc), (1, 0xffffff)])
            self.Mt[..., 0] = .10
            # 胡粉の下に、うっすら夜が透ける
            n = vnoise(W, H, 120, 120, 61) * .6 + vnoise(W, H, 40, 40, 62) * .4
            self.put(smooth(.15, .9, n) * .16, 0x9fb2dc)
            crack = np.abs(vnoise(W, H, 60, 60, 63)) + .5 * np.abs(vnoise(W, H, 20, 20, 64))
            self.put(smooth(.022, .006, crack) * .28, 0x7f8db0)
            # 顎の先が、水に浸かったように青い
            self.put(smooth(-.70, -1.30, y + .05 * vnoise(W, H, 50, 14, 65)) * .85, 0x2c4e9a, .1, .10)
            self.put(smooth(-1.02, -1.32, y) * .8, 0x0c1a4c, .2, .10)
            for k in range(4):
                yy = -.80 - k * .10 + .012 * np.sin(x * 16 + k * 2)
                self.put(smooth(.007, .002, np.abs(y - yy)) * (.9 - .1 * k), self.silver(), 1)
            self.put(smooth(.0085, .0035, self.masks['ito']), self.silver(), 1, .10)
            d = self.masks['ana']
            self.put(smooth(.088, .080, d), self.silver(), 1)
            self.put(smooth(.058, .052, d), 0x0a1030, .2)
            hole = (d < .047) * 1.0
            self.rim(self.silver(), 18)
            for sx in (-1, 1):
                r = np.hypot(x - sx * .80, y - .30)
                self.put(smooth(.052, .044, r), self.silver(), 1)
                self.put(smooth(.026, .020, r), 0x10131c, 0)
            self.Mt[..., 2] = ndimage.maximum_filter(hole, 9)                 # 穴の奥は熾火でなく、星
            return self.C, self.Mt, hole

    return {'mio': Mio, 'chihaya': Chihaya, 'toonari': Toonari, 'iwato': Iwato, 'hokushin': Hokushin}
