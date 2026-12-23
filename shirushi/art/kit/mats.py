"""
材質。どれも「面 S を受け取って塗る関数」を返す。重ねるときは chain(下地, 上塗り, …)。

    M.chain(M.cloth(C.INDIGO), M.hem(C.CREAM), lambda S: S.put(S.line(-1, 2, 1, 2), C.GOLD, .6))
"""
import numpy as np

from . import noise as N
from . import palette as C


def chain(*ms):
    def f(S):
        for m in ms:
            if m is not None:
                m(S)
    return f


def on(faces, m):
    """指定した面だけに m を塗る。faces は 'front back' のように書く。"""
    names = faces.split()

    def f(S):
        if S.face in names:
            m(S)
    return f


def flat(ramp, v=0.5, **fin):
    def f(S):
        S.base(ramp, v).finishk(**fin)
    return f


def glow(ramp, v=0.75, g=1.0):
    """光る面。陰影を受けない。"""
    def f(S):
        S.base(ramp, v)
        S.glow[:] = g
        S.lit[:] = 0
    return f


# ---- 布と紙 ----

def cloth(ramp, v=0.50, weave=0.05, folds=0.17, fold=4.2, wear=0.09, vertical=True):
    """布。縦に流れる襞と、画素一つぶんの織り目。"""
    def f(S):
        S.base(ramp, v)
        st = (1, 3.2, 1) if vertical else (3.2, 1, 3.2)
        h = np.clip(S.noise(fold, 2, 3, st) * 1.9, -1, 1)
        S.add(h * folds)
        S.add(-folds * 0.55 * (np.abs(h + 0.35) < 0.10))  # 襞の谷に一本の線
        S.add(weave * np.where((S.i + S.j) % 2 == 0, 0.5, -0.5) * (0.5 + 0.5 * S.noise(3, 2, 9)))
        # 擦れて白んだ角
        S.add(wear * np.clip(1 - S.edge / 0.8, 0, 1) * (S.noise(2.2, 2, 5) > 0.05))
    return f


def hem(ramp, w=0.5, v=0.55, sides='b', stitch=None):
    """縁取り。sides は t b l r の組み合わせ。"""
    def f(S):
        d = np.full(S.u.shape, 99.0)
        for k, a in (('t', S.v), ('b', S.H - S.v), ('l', S.u), ('r', S.W - S.u)):
            if k in sides:
                d = np.minimum(d, a)
        S.put(d < w, ramp, v)
        if stitch is not None:
            along = np.where(np.minimum(S.v, S.H - S.v) < np.minimum(S.u, S.W - S.u), S.i, S.j)
            S.put((np.abs(d - w - S.px * 0.5) < S.px * 0.51) & (along % 3 == 0), stitch, 0.7)
    return f


def stripes(ramp, period=2.0, w=0.5, v=0.5, axis='y', off=0.0):
    """縞。axis 'y'=横縞 'x'=縦縞（模型の座標で揃うので隣の面と繋がる）。"""
    def f(S):
        a = S.P[..., {'x': 0, 'y': 1, 'z': 2}[axis]] + off
        S.put((a % period) < w, ramp, v)
    return f


def paper(ramp=C.PAPER, v=0.62, fibre=0.07, stain=0.10, creases=()):
    """和紙。繊維・薄い染み・折り目。creases=[(x0,y0,x1,y1), …]"""
    def f(S):
        S.base(ramp, v)
        S.add(stain * S.noise(7, 3, 2))
        fb = N.ridged(S.P[..., 0] * 0.9 + S.P[..., 2] * 0.7, S.P[..., 1] * 0.55, 3.3, 2, 8)
        S.add(-fibre * (fb > 0.86) + fibre * 0.7 * (fb < 0.32))
        S.add(-0.10 * np.clip(1 - S.edge / 0.6, 0, 1) * (S.noise(1.6, 2, 4) > 0.1))
        for x0, y0, x1, y1 in creases:
            dx, dy = x1 - x0, y1 - y0
            side = (S.x - x0) * dy - (S.y - y0) * dx
            S.add(np.where(side > 0, 0.06, -0.07))
            S.add(0.12, S.line(x0, y0, x1, y1, S.px * 1.1))
    return f


# ---- 藁・縄・木 ----

def straw(ramp=C.STRAW, v=0.5, strand=0.55, layers=0.0, ragged=0.0):
    """藁・茅。縦に流れる束。layers は段の高さ[px]、ragged は裾のほつれ（透ける）。"""
    def f(S):
        S.base(ramp, v)
        # 束ごとに明るさと傾きを変える
        a = S.u + 0.18 * np.sin(S.v * 0.9 + S.patch.seed)
        k = np.floor(a / strand).astype(int)
        r = np.random.default_rng(S.patch.seed).random((k.max() - k.min() + 3, 3))
        r = r[k - k.min()]
        S.add((r[..., 0] - 0.5) * 0.30)
        c = (a / strand) % 1
        S.add(np.where(c < 0.34, -0.13, np.where(c > 0.72, 0.07, 0)))
        S.add(0.10 * S.noise(2.4, 2, 6, (1, 4, 1)))
        if layers:
            t = ((S.v + r[..., 1] * layers * 0.35) % layers) / layers
            S.add(np.where(t > 0.86, -0.20, 0) + (0.5 - t) * 0.10)
        if ragged:
            S.put(S.H - S.v < r[..., 2] * ragged, alpha=0)
    return f


def rope(ramp=C.ROPE, v=0.52, pitch=1.4, slant=1.0):
    """撚り縄。斜めの縒り目。"""
    def f(S):
        S.base(ramp, v)
        t = ((S.v + S.u * slant) / pitch) % 1
        S.add(np.where(t < 0.30, -0.22, np.where(t < 0.62, 0.02, 0.14)))
        S.add(0.05 * S.grain(3))
    return f


def wrap(ramp=C.ROPE, v=0.52, w=0.75, slant=0.18):
    """巻いた紐・布。ほぼ水平の帯が少しずつ重なる。"""
    def f(S):
        S.base(ramp, v)
        a = S.v + (S.u - S.W / 2) * slant * (1 if S.patch.seed % 2 else 1)
        k = np.floor(a / w).astype(int)
        t = (a / w) % 1
        r = np.random.default_rng(S.patch.seed).random(k.max() - k.min() + 2)[k - k.min()]
        S.add((r - 0.5) * 0.12)
        S.add(np.where(t > 1 - S.px / w * 1.05, -0.24, np.where(t < S.px / w * 1.05, 0.10, 0)))
        S.add(0.06 * S.noise(1.6, 2, 5))
    return f


def wood(ramp=C.SPRUCE, v=0.48, axis='y', grain=0.16, plank=0.0, knots=0.0):
    """木。木目は模型の axis の向きに流れる。plank は板の幅[px]。"""
    ax = {'x': 0, 'y': 1, 'z': 2}[axis]

    def f(S):
        S.base(ramp, v)
        st = [1.0, 1.0, 1.0]
        st[ax] = 9.0
        end = np.abs(S.N[..., ax]).mean() > 0.8
        if end:  # 木口は年輪
            o = [k for k in range(3) if k != ax]
            c = (S.patch.lo + S.patch.hi) / 2
            r = np.hypot(S.Q[..., o[0]] - c[o[0]], S.Q[..., o[1]] - c[o[1]])
            S.add(0.12 * np.sin(r * 4.2 + 1.5 * S.noise(3, 2, 7)) + 0.05)
        else:
            g = S.noise(1.15, 3, 11, st)
            S.add(np.clip(g, -0.8, 0.8) * grain * 1.5)
            line = N.ridged(*(S.P[..., k] / (1.7 if k != ax else 15.0) + 3.1 for k in range(3)), 2, 21)
            S.add(-grain * 0.95 * (line > 0.90))
            if knots:
                w = N.worley(S.u / 9 + S.patch.seed % 17, S.v / 9, 5)
                S.add(-0.30 * (w < 0.10 * knots) + 0.10 * ((w >= 0.10 * knots) & (w < 0.16 * knots)))
        if plank:
            o = [k for k in range(3) if k != ax]
            k = o[0] if np.abs(S.N[..., o[0]]).mean() < 0.5 else o[1]
            q = S.P[..., k] / plank
            i = np.floor(q).astype(int)
            r = np.random.default_rng(97).random(4096)[(i * 7 + 13) % 4096]
            S.add((r - 0.5) * 0.18)
            t = (q % 1) * plank
            S.add(np.where(t < S.px, -0.26, np.where(t > plank - S.px, 0.05, 0)))
    return f


# ---- 金属・石・陶 ----

def metal(ramp=C.STEEL, v=0.42, streak=0.10, shine=0.35, axis='y', scratch=0.10):
    """磨いた金属。細い照りの帯と、一方向の磨き筋。"""
    ax = {'x': 0, 'y': 1, 'z': 2}[axis]

    def f(S):
        S.base(ramp, v)
        st = [1.0, 1.0, 1.0]
        st[ax] = 12.0
        S.add(S.noise(0.8, 2, 13, st) * streak)
        # 斜めの照り返し
        t = (S.L[..., 0] * 0.6 + S.L[..., 1] + S.L[..., 2] * 0.4 + S.patch.seed % 5 * 0.13) % 1.0
        S.add(shine * np.exp(-((t - 0.32) / 0.085) ** 2) + shine * 0.45 * np.exp(-((t - 0.50) / 0.03) ** 2))
        S.add(-scratch * (S.noise(1.3, 3, 17) > 0.42))
        S.finishk(edge=0.20, ao=0.40)
    return f


def patina(ramp=C.COPPER, green=C.PATINA, amount=0.5, v=0.48, scale=4.0):
    """緑青の浮いた銅。隅と下側から錆びる。"""
    def f(S):
        metal(ramp, v, 0.08, 0.22)(S)
        n = S.noise(scale, 4, 23) * 0.55 + S.noise(1.2, 2, 29) * 0.25
        k = n + (1 - S.ao) * 0.9 + (0.5 - S.L[..., 1]) * 0.35 + amount - 0.62
        m = k > 0
        S.put(m, green, 0.50 + 0.22 * n)
        S.add(-0.14, (k > 0) & (k < 0.06))
        S.add(0.10 * S.grain(5), m)
        # 雨の筋
        s = N.value((S.P[..., 0] + S.P[..., 2]) * 1.7, S.P[..., 1] * 0.12, 0, 41)
        S.put((s > 0.80) & ~m, green, 0.42)
        S.finishk(edge=0.12, ao=0.5)
    return f


def stone(ramp=C.STONE, v=0.48, crack=0.0, moss=0.0, speck=0.10):
    """石。大きな濃淡・粒・割れ・上面と隅の苔。"""
    def f(S):
        S.base(ramp, v)
        S.add(0.34 * S.noise(5, 4, 31))
        S.add(speck * 1.4 * S.noise(1.0, 2, 33))
        S.add(0.07 * S.grain(7) * (S.grain(9) > 0.4))
        if crack:
            r = N.ridged(S.P[..., 0] / 6 + S.P[..., 2] / 7, S.P[..., 1] / 6, S.P[..., 2] / 6, 3, 35)
            S.add(-0.30 * (r > 1 - 0.09 * crack) + 0.10 * ((r > 1 - 0.13 * crack) & (r <= 1 - 0.09 * crack)))
        if moss:
            k = S.noise(4, 4, 37) * 0.6 + S.N[..., 1] * 0.45 + (1 - S.ao) * 0.6 + moss - 0.85
            S.put(k > 0, C.MOSS, 0.50 + 0.25 * S.noise(1.2, 2, 39))
            S.add(-0.15, (k > 0) & (k < 0.05))
        S.finishk(edge=0.10, ao=0.62)
    return f


def ceramic(ramp=C.PORCELAIN, v=0.60, craze=0.0, kintsugi=0.0, tint=None):
    """白い陶。滑らかな照りと、貫入（細かいひび）、金継ぎ。"""
    def f(S):
        S.base(ramp, v)
        S.add(0.05 * S.noise(8, 2, 43))
        t = S.L[..., 1] * 0.8 + S.L[..., 0] * 0.35
        S.add(0.20 * np.exp(-((t - 0.80) / 0.06) ** 2))
        if craze:
            w = N.worley(S.P[..., 0] / 2.6 + S.P[..., 2] / 2.9 + 9, S.P[..., 1] / 2.6, 3, None, 2)
            S.add(-0.12 * craze * (w < 0.07))
        if kintsugi:
            w = N.worley(S.P[..., 0] / 6.3 + S.P[..., 2] / 7.1 + 4, S.P[..., 1] / 6.3 + 2, 8, None, 2)
            m = w < 0.055 * kintsugi
            S.put(m, C.GOLD, 0.62 + 0.2 * S.noise(2, 2, 5))
        if tint is not None:
            S.put(S.ao < 0.55, tint, 0.45)
        S.finishk(edge=0.10, ao=0.45, top=0.09)
    return f


def lacquer(ramp=C.LACQUER, v=0.40, worn=0.15):
    """漆。深い色と鋭い一本の照り、角の擦れ。"""
    def f(S):
        S.base(ramp, v)
        S.add(0.04 * S.noise(6, 2, 47))
        t = S.L[..., 1] + S.L[..., 0] * 0.22
        S.add(0.42 * np.exp(-((t - 0.78) / 0.05) ** 2))
        S.put((S.edge < S.px * 1.1) & (S.noise(1.5, 2, 49) > 0.35 - worn), ramp, 0.75)
        S.finishk(edge=0.16)
    return f


def leather(ramp=C.LEATHER, v=0.46, scuff=0.12):
    def f(S):
        S.base(ramp, v)
        S.add(0.22 * S.noise(3.6, 3, 51) + 0.09 * S.noise(0.9, 2, 53))
        S.add(scuff * (S.edge < 0.7) * (S.noise(1.8, 2, 55) > 0.0))
        S.add(-0.10 * (S.noise(1.1, 2, 57) > 0.45))
    return f


# ---- 体 ----

def skin(ramp=C.SKIN_FAIR, v=0.56, blush=0.0):
    """肌。大きな面で塗り、低い所をわずかに赤く。"""
    def f(S):
        S.base(ramp, v)
        S.add(0.035 * S.noise(5, 2, 61))
        S.finishk(edge=0.05, ao=0.50, top=0.06)
    return f


def fur(ramp=C.FOX, v=0.50, under=None, line=-0.15, length=1.6, tuft=0.16, soft=0.5):
    """
    毛並み。毛先の細い明暗を房ごとに重ねる。under を渡すと腹側（下向き・低い所）を別の色に。
    line は色の境（下向きの度合い）、soft は境の毛羽立ち。
    """
    def f(S):
        S.base(ramp, v)
        k = np.floor(S.u / 0.5).astype(int)
        r = np.random.default_rng(S.patch.seed).random((k.max() + 2, 2))
        ph = r[np.clip(k, 0, None), 0]
        t = ((S.v / length) + ph) % 1
        S.add(np.where(t > 0.80, -tuft, np.where(t < 0.30, tuft * 0.55, 0)))
        S.add((r[np.clip(k, 0, None), 1] - 0.5) * 0.10 + 0.10 * S.noise(4, 2, 63))
        if under is not None:
            d = S.N[..., 1] + (ph - 0.5) * soft * 0.6 + 0.18 * S.noise(2.5, 2, 65) + (S.L[..., 1] - 0.5) * 0.9
            S.put(d < line, under, None)
        S.finishk(edge=0.04, ao=0.55)
    return f


def hair(ramp=C.HAIR_BLACK, v=0.42, strand=0.5, shine=0.30, at=0.34):
    """髪。房の筋と、頭を一周する照りの輪。at は上からの位置(0..1)。"""
    def f(S):
        S.base(ramp, v)
        k = np.floor((S.u + 0.15 * np.sin(S.v)) / strand).astype(int)
        r = np.random.default_rng(S.patch.seed).random((k.max() - k.min() + 3, 2))[k - k.min()]
        S.add((r[..., 0] - 0.5) * 0.22)
        if S.face not in ('top', 'bottom'):
            y = S.v / S.H + (r[..., 1] - 0.5) * 0.14
            S.add(shine * np.exp(-((y - at) / 0.07) ** 2))
        S.finishk(edge=0.05, ao=0.5)
    return f


# ---- 上塗り ----

def dirt(ramp=C.DARKWOOD, amount=0.4, low=True):
    """裾と隅の汚れ。"""
    def f(S):
        k = (1 - S.ao) * 0.7 + S.noise(3, 3, 71) * 0.4 + ((1 - np.clip(S.P[..., 1] / max(1, S.model.top), 0, 1)) * 0.6 if low else 0) + amount - 1.0
        S.add(-0.16, k > 0)
        S.add(-0.10, k > 0.18)
    return f


def wet(k=0.12):
    """雨に濡れた下側。暗く、縁に細い照り。"""
    def f(S):
        m = S.N[..., 1] > 0.3
        S.add(-k)
        S.add(k * 1.8, m & (S.noise(2.0, 2, 73) > 0.22))
    return f


def rivets(ramp=C.BRASS, step=2.0, inset=0.75, r=0.36, sides='tb'):
    """縁に並ぶ鋲。"""
    def f(S):
        m = np.zeros(S.u.shape, bool)
        if 't' in sides or 'b' in sides:
            n = max(1, int(S.W // step))
            xs = (np.arange(n) + 0.5) * S.W / n
            for y in ([inset] if 't' in sides else []) + ([S.H - inset] if 'b' in sides else []):
                for x in xs:
                    m |= np.hypot(S.u - x, S.v - y) < r
        if 'l' in sides or 'r' in sides:
            n = max(1, int(S.H // step))
            ys = (np.arange(n) + 0.5) * S.H / n
            for x in ([inset] if 'l' in sides else []) + ([S.W - inset] if 'r' in sides else []):
                for y in ys:
                    m |= np.hypot(S.u - x, S.v - y) < r
        S.put(m, ramp, 0.66)
        S.add(-0.18, np.roll(m, 1, 0) & ~m)
    return f
