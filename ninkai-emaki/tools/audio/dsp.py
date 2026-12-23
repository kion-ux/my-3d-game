"""音づくりの部品。すべて numpy の1次元配列（44.1kHz・モノラル・±1.0 目安）を受け渡しする。録音素材は使わない。"""
import numpy as np
from scipy import signal

SR = 44100
rng = lambda seed: np.random.default_rng(seed)


def n(sec):
    return max(1, int(round(sec * SR)))


def T(sec):
    return np.arange(n(sec)) / SR


# ---------------------------------------------------------------- 時間の形
def env(sec, *pts, curve=1.0):
    """折れ線の包絡。pts=(秒, 値)…。curve>1 で下り坂が急に始まってゆっくり消える"""
    t = T(sec)
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    v = np.interp(t, xs, ys)
    return np.sign(v) * np.abs(v) ** curve


def hit(sec, attack=.002, tau=.2, hold=0.0):
    """打音の包絡: 立ち上がり→（保持）→指数減衰。末尾は必ず0へ落とす"""
    t = T(sec)
    e = np.where(t < attack, t / max(attack, 1e-6), np.exp(-np.maximum(0, t - attack - hold) / tau))
    f = min(len(e), n(min(.03, sec * .2)))
    e[-f:] *= np.linspace(1, 0, f)
    return e


def swell(sec, peak=.6, up=2.0, down=1.6):
    """ふくらんで消える（風・刃・振り）"""
    x = T(sec) / sec
    return np.where(x < peak, (x / peak) ** up, (np.maximum(0, 1 - x) / (1 - peak)) ** down)


def wobble(sec, rate, depth, seed, floor=0.0):
    """ゆらぎ: rate Hz 前後の乱れた上下。1-depth〜1"""
    k = max(4, int(sec * rate) + 4)
    v = rng(seed).random(k)
    x = np.linspace(0, k - 1.001, n(sec))
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    return np.maximum(floor, 1 - depth * (v[i] * (1 - f) + v[i + 1] * f))


# ---------------------------------------------------------------- 源
def noise(sec, seed, color=0.0):
    """色つき雑音: 0=白 1=桃 2=茶"""
    m = n(sec)
    w = np.fft.rfft(rng(seed).standard_normal(m))
    f = np.fft.rfftfreq(m, 1 / SR)
    w *= np.where(f > 0, np.maximum(f, 20.0) ** (-color / 2), 0)
    x = np.fft.irfft(w, m)
    return x / (np.abs(x).max() + 1e-9)


def sine(freq, sec=None, phase=0.0):
    """freq は数値か、時間ごとの周波数の配列"""
    f = np.full(n(sec), float(freq)) if np.isscalar(freq) else np.asarray(freq, float)
    return np.sin(2 * np.pi * np.cumsum(f) / SR + phase)


def glide(sec, f0, f1, tau=None):
    """周波数の滑り。tau を渡すと指数で f1 へ寄る"""
    t = T(sec)
    return f1 + (f0 - f1) * np.exp(-t / tau) if tau else f0 * (f1 / f0) ** (t / sec)


def saw(freq, sec=None, seed=0):
    f = np.full(n(sec), float(freq)) if np.isscalar(freq) else np.asarray(freq, float)
    p = (np.cumsum(f) / SR + rng(seed).random()) % 1.0
    d = f / SR
    y = 2 * p - 1  # polyBLEP で折り返しを抑える
    a = p < d
    b = p > 1 - d
    y[a] -= 2 * (p[a] / d[a]) - (p[a] / d[a]) ** 2 - 1
    q = (p[b] - 1) / d[b]
    y[b] -= q * q + 2 * q + 1
    return y


def modes(sec, freqs, taus, amps, seed=0, bend=0.0, bend_tau=.02):
    """固有振動の足し合わせ（木・金属・皮・石）"""
    t = T(sec)
    y = np.zeros(len(t))
    r = rng(seed)
    for f, tau, a in zip(freqs, taus, amps):
        ff = f * (1 + bend * np.exp(-t / bend_tau))
        y += a * np.sin(2 * np.pi * np.cumsum(ff) / SR + r.random() * .6) * np.exp(-t / tau)
    y *= np.minimum(1, t / .0008)
    return y


def pluck(freq, sec, damp=.996, bright=.5, pick=.13, seed=0, buzz=0.0):
    """弦（Karplus-Strong）。bright 0〜1 で撥の硬さ、buzz で三味線の「さわり」"""
    N = SR / freq
    m = int(N)
    frac = N - m
    ex = rng(seed).uniform(-1, 1, m)
    b, a = signal.butter(2, min(.95, .08 + bright * .8))
    ex = signal.lfilter(b, a, np.tile(ex, 2))[m:]
    c = max(1, int(m * pick))
    ex = ex - np.roll(ex, c)
    # 端数の遅れで生じる音高のずれは、最後に再生の速さで直す
    fix = (m + np.clip(frac * .5 + .25, .05, .95)) / N
    x = np.zeros(n(sec * max(1, fix)) + 2)
    x[:m] = ex[:min(m, len(x))]
    g = damp ** (N / SR * 440)  # 音の高さによらず同じ長さで消えるように
    # y[n] = x[n] + g*( (1-s)*y[n-m] + s*y[n-m-1] )
    s = np.clip(frac * .5 + .25, .05, .95)
    a = np.zeros(m + 2)
    a[0] = 1
    a[m], a[m + 1] = -g * (1 - s), -g * s
    y = pitch(signal.lfilter([1.0], a, x), fix)
    y = y[:n(sec)] if len(y) >= n(sec) else np.pad(y, (0, n(sec) - len(y)))
    if buzz:
        y = y + buzz * hp(np.tanh(y * 6) - np.tanh(y * 3), 1800)
    return y / (np.abs(y).max() + 1e-9)


# ---------------------------------------------------------------- 濾波
def lp(x, f, order=2):
    return signal.sosfilt(signal.butter(order, min(f, SR * .49), 'low', fs=SR, output='sos'), x)


def hp(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, 'high', fs=SR, output='sos'), x)


def bp(x, lo, hi, order=2):
    return hp(lp(x, hi, order), lo, order)


def peak(x, f, q=2.0, gain=2.0):
    """f 付近だけを持ち上げて足す"""
    b, a = signal.iirpeak(f, q, fs=SR)
    return x + (gain - 1) * signal.lfilter(b, a, x)


def tvf(x, lo=None, hi=None, slope=24.0, res=0.0):
    """時間で動くフィルター。lo / hi は Hz の配列か数値、slope は dB/oct、res は hi 付近の強調"""
    N, H = 1024, 256
    f, t, Z = signal.stft(x, SR, nperseg=N, noverlap=N - H, boundary='even')
    fr = np.maximum(f, 10.0)[:, None]
    at = np.minimum(len(x) - 1, (t * SR).astype(int))
    pick = lambda v: np.broadcast_to(np.asarray(v, float), (len(x),))[at][None, :] if not np.isscalar(v) else np.full((1, len(t)), float(v))
    g = np.zeros((len(f), len(t)))
    if hi is not None:
        o = np.log2(fr / pick(hi))
        g -= np.maximum(0, o) * slope
        if res:
            g += res * np.exp(-(o / .28) ** 2)
    if lo is not None:
        g -= np.maximum(0, np.log2(pick(lo) / fr)) * slope
    _, y = signal.istft(Z * 10 ** (np.maximum(g, -90) / 20), SR, nperseg=N, noverlap=N - H, boundary=True)
    return y[:len(x)] if len(y) >= len(x) else np.pad(y, (0, len(x) - len(y)))


# ---------------------------------------------------------------- 加工
def drive(x, k=2.0):
    return np.tanh(x * k) / np.tanh(k)


def squash(x, ratio=.5, win=.01):
    """簡易コンプレッサー: 小さい所を持ち上げて密度を出す"""
    e = np.sqrt(signal.lfilter([1 - np.exp(-1 / (win * SR))], [1, -np.exp(-1 / (win * SR))], x * x) + 1e-8)
    return x * (e / e.max()) ** (ratio - 1) * 1.0


def reverb(x, sec=1.2, wet=.25, lo=180, hi=6500, pre=.012, seed=99, tail=True):
    """残響: 減衰する雑音との畳み込み。高い音ほど早く消える"""
    m = n(sec)
    ir = np.zeros(m)
    for i, (a, b, k) in enumerate(((lo, 700, 1.0), (700, 2400, .72), (2400, hi, .42))):
        ir += bp(rng(seed + i).standard_normal(m), a, b) * np.exp(-T(sec) / (sec * k / 5.0))
    ir[:n(.004)] *= np.linspace(0, 1, n(.004))
    ir /= np.sqrt((ir ** 2).sum())
    y = signal.fftconvolve(x, ir)
    out = np.zeros(max(len(x), len(y) + n(pre)) if tail else len(x))
    out[:len(x)] += x
    p = n(pre)
    e = min(len(out) - p, len(y))
    out[p:p + e] += y[:e] * wet
    return out


def pitch(x, k):
    """再生の速さを変えて高さを変える"""
    return np.interp(np.arange(0, len(x) - 1, k), np.arange(len(x)), x)


def grains(sec, rate, seed, lo=800, hi=6000, tau=(.002, .02), amp=(.2, 1.0), q=6.0):
    """粒の群れ: 火の爆ぜ・小石・火花。rate は毎秒の数（数値か配列）"""
    m = n(sec)
    r = rng(seed)
    p = np.broadcast_to(np.asarray(rate, float), (m,)) / SR
    at = np.nonzero(r.random(m) < p)[0]
    y = np.zeros(m + n(.15))
    for i in at:
        f = np.exp(r.uniform(np.log(lo), np.log(hi)))
        d = np.exp(r.uniform(np.log(tau[0]), np.log(tau[1])))
        L = min(n(d * 6), n(.15))
        t = np.arange(L) / SR
        g = np.sin(2 * np.pi * f * t + r.random() * 6) * .6 + r.standard_normal(L) * .5
        y[i:i + L] += g * np.exp(-t / d) * r.uniform(*amp) ** 2
    return y[:m]


# ---------------------------------------------------------------- 組み立て
def mix(sec, *parts):
    """(配列, 開始秒, 音量) を重ねる"""
    y = np.zeros(n(sec))
    for x, at, g in parts:
        i = n(at) if at > 0 else 0
        e = min(len(y), i + len(x))
        if e > i:
            y[i:e] += x[:e - i] * g
    return y


def fade(x, a=.001, b=.02):
    x = x.copy()
    i, j = min(len(x), n(a)), min(len(x), n(b))
    up, down = np.linspace(0, 1, i), np.linspace(1, 0, j)
    x[:i] *= up if x.ndim == 1 else up[:, None]
    x[-j:] *= down if x.ndim == 1 else down[:, None]
    return x


def norm(x, db=-1.5):
    return x / (np.abs(x).max() + 1e-9) * 10 ** (db / 20)


def loop(x, xf=.25):
    """継ぎ目のない輪にする: 末尾を頭へ溶かし込む"""
    k = n(xf)
    y = x[:-k].copy()
    w = np.linspace(0, 1, k)
    y[:k] = x[:k] * np.sqrt(w) + x[-k:] * np.sqrt(1 - w)
    return y


def carry(x, share=.5, split=135):
    """低音の割合を share までに抑え、減らした分を倍音に移す。携帯の小さなスピーカーでも打撃の重さが伝わる"""
    l = signal.sosfiltfilt(signal.butter(3, split, 'low', fs=SR, output='sos'), x)
    h = x - l
    el, eh = (l * l).sum(), (h * h).sum() + 1e-12
    g = min(1.0, np.sqrt(share / (1 - share) * eh / (el + 1e-12)))
    if g >= 1:
        return x
    m = np.abs(l).max() + 1e-9
    over = bp(np.tanh(l / m * 3.2) + .45 * np.abs(l / m) ** 1.5, split * 1.25, 950) * m * (1 - g) * .9
    return h + over + l * g
