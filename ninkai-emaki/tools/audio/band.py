"""和楽器の合奏: 楽譜（拍と音名）から曲を組み立てる。すべて計算で作った音で、録音素材は使わない。

  b = Band(bpm=150, bars=8)
  b.taiko(拍, 強さ) / b.shime / b.rim / b.kane / b.shamisen(拍, 'D4', 長さ) / b.koto / b.shaku / b.chug / b.power / b.bass / b.pad / b.rin
  x = b.mix()   # ステレオ [n, 2]
"""
import functools
import re

from dsp import *
from scipy import signal as sg

NOTE = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}


def hz(name):
    m = re.fullmatch(r'([A-G])([b#]?)(\d)', name)
    k = NOTE[m[1]] + {'b': -1, '#': 1, '': 0}[m[2]] + 12 * (int(m[3]) - 4) - 9
    return 440.0 * 2 ** (k / 12)


# ---------------------------------------------------------------- 楽器（1音ずつ。同じ音は使い回す）
@functools.lru_cache(None)
def odaiko(k=0):
    """大太鼓。胴鳴りを 150–900Hz にも持たせ、小さなスピーカーでも「ドン」と聞こえるようにする"""
    s, f = 1.3, [70, 74, 66][k % 3]
    skin = modes(s, f * np.array([1, 1.59, 2.14, 2.65, 3.16, 3.5, 4.1]), [.26, .20, .17, .13, .10, .08, .06], [1, .85, .75, .55, .42, .30, .2], k, bend=.55, bend_tau=.045)
    thud = bp(noise(s, 40 + k, .5), 160, 1100) * hit(s, .0008, .050) * 1.5
    stick = bp(noise(s, 45 + k), 1400, 6500) * hit(s, .0004, .007) * .55
    return drive(hp(skin, 45) * 1.1 + thud + stick, 2.4)


@functools.lru_cache(None)
def chudo(k=0):
    """中太鼓: 早い刻みに使う締まった低音"""
    s, f = .8, [98, 104, 93][k % 3]
    skin = modes(s, f * np.array([1, 1.59, 2.14, 2.65, 3.16]), [.20, .12, .09, .06, .04], [1, .6, .45, .3, .2], k + 9, bend=.38, bend_tau=.035)
    return drive(skin * 1.3 + bp(noise(s, 60 + k, .4), 350, 3800) * hit(s, .0006, .012) * 1.2, 1.8)


@functools.lru_cache(None)
def shime(k=0):
    """締太鼓"""
    s, f = .30, [420, 436, 405][k % 3]
    return modes(s, f * np.array([1, 1.62, 2.21, 2.9, 3.6]), [.045, .030, .022, .016, .011], [1, .7, .55, .35, .25], k + 20, bend=.10) + bp(noise(s, 80 + k), 1500, 9000) * hit(s, .0004, .009) * 1.1


@functools.lru_cache(None)
def rim(k=0):
    """太鼓の縁（カッ）"""
    s = .22
    return modes(s, [1050 + 30 * k, 1840, 2960, 4300], [.024, .017, .011, .007], [1, .7, .5, .3], k + 30) + bp(noise(s, 90 + k), 2000, 9000) * hit(s, .0003, .004)


@functools.lru_cache(None)
def kane(k=0):
    """当たり鉦"""
    s = .5
    f = 2350 * np.array([1, 1.012, 1.52, 2.31, 2.87, 3.9])
    return modes(s, f, np.array([.16, .16, .10, .07, .05, .03]) * (1 if k == 0 else .35), [1, .8, .6, .4, .3, .2], k + 40)


@functools.lru_cache(None)
def suzu(k=0):
    """神楽鈴: 小さな鈴がいくつも鳴る、きらりとした刻み"""
    s = .22
    r = rng(70 + k)
    y = 0
    for i in range(7):
        g = modes(s, r.uniform(4200, 9800, 3), [.05, .035, .025], [1, .6, .4], 71 + i)
        y = y + np.roll(g, n(r.uniform(0, .018))) * r.uniform(.4, 1)
    return y / np.abs(y).max() * .8


@functools.lru_cache(None)
def crash(k=0):
    """銅鑼まじりの大きな金物"""
    s = 3.2
    r = rng(50 + k)
    f = np.exp(r.uniform(np.log(320), np.log(9800), 46))
    y = modes(s, f, .9 * (f / 900) ** -.42, r.uniform(.3, 1, 46) * (f / 900) ** -.15, 51)
    return y / np.abs(y).max() * .7 + hp(noise(s, 52 + k), 3500) * hit(s, .001, .45) * .8


@functools.lru_cache(None)
def shamisen_note(f, sec, soft):
    s = max(.35, sec + .25)
    x = pluck(f, s, .9925 if not soft else .990, .88, .085, int(f), buzz=.55)
    body = modes(s, [f, 330, 610, 980], [.05, .035, .022, .014], [.35, .32, .28, .18], int(f))
    bachi = bp(noise(s, int(f) + 1, .2), 900, 6500) * hit(s, .0004, .007) * (.9 if not soft else .4) + modes(s, [240, 410], [.03, .02], [.5, .3], 1)
    y = peak(x * 1.1 + body + bachi, 1150, 1.6, 1.9)
    return fade(y, .0005, .05)


@functools.lru_cache(None)
def koto_note(f, sec):
    s = max(1.2, sec + 1.0)
    x = pluck(f, s, .9978, .60, .11, int(f) + 5)
    return fade(x + modes(s, [196, 311, 520], [.05, .035, .02], [.12, .10, .08], 2) + bp(noise(s, int(f) + 6), 2200, 7500) * hit(s, .0004, .005) * .22, .0005, .2)


@functools.lru_cache(None)
def chug_note(f, sec, mute):
    """歪ませた太い弦（根音・五度・八度）。mute で刻み"""
    s = sec + (.03 if mute else .12)
    y = 0
    for i, (m, g) in enumerate(((1, 1), (1.4983, .85), (2, .55))):
        for d in (-1, 1):
            y = y + pluck(f * m * (1 + d * .0022), s, .9935 if mute else .9992, .75, .07, int(f * m) + i + d) * g
    e = hit(s, .001, .085 if mute else 1.6)
    y = np.tanh(hp(y, 70) * e * (7 if mute else 9))
    y = np.tanh((y + .15) * 1.8)
    cab = sg.sosfilt(sg.butter(4, 4300, 'low', fs=SR, output='sos'), hp(y, 85))
    cab = peak(peak(cab, 2300, 1.4, 1.5), 130, 1.3, 1.35)
    return fade(cab, .001, .03)


@functools.lru_cache(None)
def bass_note(f, sec):
    s = sec + .04
    x = lp(saw(f, s, 1) * .5 + saw(f * 1.003, s, 2) * .5, 520) + sine(f, s) * .7
    return fade(np.tanh(x * 2.2) * env(s, (0, 0), (.006, 1), (.12, .8), (sec, .7), (s, 0)), .002, .03)


def shaku_line(notes, spb):
    """尺八: ひとつながりの節。notes=[(拍, 音名, 拍数, 表情)] 表情: '' / 'v'揺り / 'm'ムラ息 / 's'しゃくり上げ"""
    end = max(b + d for b, _, d, _ in notes) * spb + .6
    m = n(end)
    f, a, br, vib = np.zeros(m), np.zeros(m), np.zeros(m), np.zeros(m)
    last = None
    for b, nm, d, ex in notes:
        i, j = n(b * spb) if b > 0 else 0, min(m, n((b + d) * spb))
        L = j - i
        t = np.arange(L) / SR
        tgt = hz(nm)
        start = tgt * 2 ** (-(2.2 if 's' in ex else .9) / 12) if last is None or 's' in ex else last
        f[i:j] = tgt + (start - tgt) * np.exp(-t / (.060 if 's' in ex else .028))
        e = np.minimum(1, t / .035) * (1 - .25 * t / max(t[-1], 1e-3))
        e *= np.minimum(1, (t[-1] - t + .001) / .05)
        a[i:j] = e
        br[i:j] = .16 + .9 * np.exp(-t / .05) + (1.5 * np.exp(-t / .16) if 'm' in ex else 0)
        if 'v' in ex:
            vib[i:j] = np.clip((t - .22) / .5, 0, 1)
        last = tgt
    f[f == 0] = last
    f = sg.sosfiltfilt(sg.butter(2, 60, 'low', fs=SR, output='sos'), f)
    a = sg.sosfiltfilt(sg.butter(1, 28, 'low', fs=SR, output='sos'), a)
    tt = np.arange(m) / SR
    lfo = np.sin(2 * np.pi * 5.1 * tt)
    f = f * (1 + .011 * vib * lfo)
    a = np.clip(a * (1 + .20 * vib * lfo), 0, 2)
    ph = 2 * np.pi * np.cumsum(f) / SR
    y = np.sin(ph) + .42 * np.sin(2 * ph + .4) + .20 * np.sin(3 * ph) + .07 * np.sin(4 * ph + 1) + .03 * np.sin(5 * ph)
    air = tvf(noise(end, 77, .2)[:m], np.clip(f * .85, 60, 9000), np.clip(f * 3.4, 200, 12000), slope=14)
    air = air / (np.abs(air).max() + 1e-9)
    return (y * .5 + air * br * 1.3) * a


# ---------------------------------------------------------------- 合奏
class Band:
    PAN = dict(suzu=.5, odaiko=0, chudo=-.18, shime=.28, rim=.40, kane=-.45, crash=.1, shamisen=-.30, koto=.42, shaku=.06, chugL=-.72, chugR=.72, bass=0, pad=0, rin=.2)
    GAIN = dict(odaiko=.62, chudo=.46, shime=.58, rim=.52, kane=.20, suzu=.30, crash=.60, shamisen=.95, koto=.90, shaku=.62, chugL=.30, chugR=.30, bass=.30, pad=.36, rin=.30)
    WET = dict(suzu=.10, odaiko=.10, chudo=.08, shime=.12, rim=.16, kane=.18, crash=.12, shamisen=.14, koto=.30, shaku=.38, chugL=.03, chugR=.03, bass=0, pad=.2, rin=.5)

    def __init__(self, bpm, bars, tail=2.5, beats=4):
        self.spb, self.beats = 60 / bpm, beats
        self.n = n(bars * beats * self.spb + tail)
        self.tr = {}
        self.r = rng(1)
        self.kicks = []

    def put(self, name, beat, x, g=1.0):
        t = self.tr.setdefault(name, np.zeros(self.n))
        i = int(round(max(0, beat * self.spb + (self.r.random() - .5) * .006) * SR))
        e = min(self.n, i + len(x))
        if e > i:
            t[i:e] += x[:e - i] * g

    def taiko(self, b, v=1.0):
        self.kicks.append((b, v))
        self.put('odaiko', b, odaiko(int(b * 4) % 3), v)

    def naka(self, b, v=1.0): self.put('chudo', b, chudo(int(b * 4) % 3), v)
    def shime(self, b, v=1.0): self.put('shime', b, shime(int(b * 4) % 3), v)
    def rim(self, b, v=1.0): self.put('rim', b, rim(int(b * 4) % 3), v)
    def kane(self, b, v=1.0, closed=False): self.put('kane', b, kane(int(closed)), v)
    def suzu(self, b, v=1.0): self.put('suzu', b, suzu(int(b * 4) % 4), v)
    def crash(self, b, v=1.0): self.put('crash', b, crash(), v)
    def shamisen(self, b, nm, d=.5, v=1.0): self.put('shamisen', b, shamisen_note(hz(nm), d * self.spb, v < .6), v)
    def koto(self, b, nm, d=1, v=1.0): self.put('koto', b, koto_note(hz(nm), d * self.spb), v)
    def bass(self, b, nm, d=.5, v=1.0): self.put('bass', b, bass_note(hz(nm), d * self.spb), v)

    def chug(self, b, nm, d=.5, v=1.0, mute=True):
        x = chug_note(hz(nm), d * self.spb, mute)
        y = chug_note(hz(nm) * 1.0015, d * self.spb, mute)
        self.put('chugL', b, x, v)
        self.put('chugR', b, y, v)

    def shaku(self, b, notes, v=1.0): self.put('shaku', b, shaku_line(notes, self.spb), v)

    def pad(self, b, names, d, v=1.0):
        s = d * self.spb + .8
        y = 0
        for i, nm in enumerate(names):
            f = hz(nm)
            for k in (-1, 0, 1):
                y = y + saw(f * (1 + k * .0035), s, i * 3 + k + 1)
        y = lp(y, 1300) * env(s, (0, 0), (.35, 1), (s - .8, .9), (s, 0)) / (3 * len(names))
        self.put('pad', b, y, v)

    def rin(self, b, nm='A5', v=1.0):
        f = hz(nm)
        self.put('rin', b, modes(5, f * np.array([1, 1.0025, 2.71, 5.15]), [1.7, 1.7, .9, .4], [1, .8, .35, .15], 3), v)

    def swell(self, b, d, v=1.0):
        """場面の変わり目へ吸い込まれる音"""
        s = d * self.spb
        x = T(s) / s
        self.put('crash', b, tvf(noise(s, 88), 300 + 900 * x, 1200 + 9000 * x ** 2) * x ** 2.6 * .9, v)

    def mix(self, loop_beats=None, db=-1.0, dens=1.35):
        out = np.zeros((self.n, 2))
        # 大太鼓が鳴る瞬間だけ低音と刻みを引っ込める
        duck = np.ones(self.n)
        for b, v in self.kicks:
            i = int(b * self.spb * SR)
            L = min(self.n - i, n(.16))
            if L > 0:
                duck[i:i + L] = np.minimum(duck[i:i + L], 1 - .5 * min(1, v) * np.exp(-np.arange(L) / SR / .06))
        irs = [self._ir(5), self._ir(6)]
        for k, x in self.tr.items():
            x = x * self.GAIN[k]
            if k in ('bass', 'chugL', 'chugR', 'pad'):
                x = x * duck
            if k not in ('odaiko', 'bass', 'crash'):
                x = hp(x, 90 if k != 'chudo' else 60)
            a = (self.PAN[k] + 1) * np.pi / 4
            for c, g in enumerate((np.cos(a), np.sin(a))):
                out[:, c] += x * g * 1.2
                if self.WET[k]:
                    out[:, c] += sg.fftconvolve(x, irs[c])[:self.n] * self.WET[k]
        if loop_beats:  # 余韻を頭へ戻して継ぎ目を消す
            L = int(round(loop_beats * self.spb * SR))
            tail = out[L:].copy()
            out = out[:L]
            out[:len(tail)] += tail[:L]
        out = self._tone(np.stack([hp(out[:, c], 34) for c in (0, 1)], 1))
        e = np.abs(out).max(1)
        g = sg.lfilter([1 - np.exp(-1 / (.10 * SR))], [1, -np.exp(-1 / (.10 * SR))], e)
        g = 1 / np.maximum(1, g / (np.percentile(g, 60) + 1e-9)) ** .5
        out = out * g[:, None]
        out = np.tanh(out / np.percentile(np.abs(out), 99.7) * dens)
        return out / np.abs(out).max() * 10 ** (db / 20)

    @staticmethod
    def _tone(x, limit=8.0):
        """平均スペクトルを、ロックの仕上がりに近い傾き（低音から高音へなだらかに下がる）へ寄せる直線位相EQ"""
        f, P = sg.welch(x.mean(1), SR, nperseg=8192)
        cen = 40 * 2 ** (np.arange(0, 25) / 3)
        have = np.array([10 * np.log10(P[(f >= c * .8) & (f < c * 1.26)].mean() * c + 1e-12) for c in cen])
        want = np.interp(np.log2(cen), np.log2([40, 70, 120, 300, 800, 2500, 6000, 11000]), [-7, 0, 0, -2.0, -3.0, -5.0, -9.5, -15])
        gain = want - have
        gain = np.clip(gain - np.median(gain), -limit, limit)
        gain = np.convolve(np.pad(gain, 1, 'edge'), [.25, .5, .25], 'valid')
        grid = np.linspace(0, SR / 2, 2049)
        curve = 10 ** (np.interp(np.log2(np.maximum(grid, 20)), np.log2(cen), gain) / 20)
        fir = sg.firwin2(4095, grid / (SR / 2), curve)
        return np.stack([sg.fftconvolve(x[:, c], fir, 'same') for c in (0, 1)], 1)

    @staticmethod
    def _ir(seed, sec=1.9):
        m = n(sec)
        ir = np.zeros(m)
        for i, (lo, hi_, k) in enumerate(((220, 900, 1.0), (900, 3000, .75), (3000, 8500, .42))):
            ir += bp(rng(seed * 10 + i).standard_normal(m), lo, hi_) * np.exp(-T(sec) / (sec * k / 5))
        ir[:n(.018)] *= np.linspace(0, 1, n(.018)) ** 2
        return ir / np.sqrt((ir ** 2).sum())
