"""TIDEWALL audio: small DSP toolbox (numpy/scipy only, deterministic). Used by gen_audio.py and tw_music.py."""
import zlib
import numpy as np
from scipy import signal as sg
from scipy.ndimage import maximum_filter1d, uniform_filter1d

SR = 48000
PI2 = 2 * np.pi


def rng(*k): return np.random.default_rng(zlib.crc32("|".join(map(str, k)).encode()))
def N(s): return int(round(s * SR))
def LN(s): return int(round(s * SR / 256)) * 256            # loop length: whole STFT hops
def T(n): return np.arange(n) / SR
def dB(d): return 10.0 ** (d / 20.0)
def rms(x): return float(np.sqrt(np.mean(np.square(x)) + 1e-20))


class Sig(np.ndarray):
    """1-D signal; '+' of different lengths pads the shorter one with silence"""
    def __add__(self, o):
        a, b = np.asarray(self), np.asarray(o)
        if a.ndim == 1 and b.ndim == 1 and len(a) != len(b):
            c = np.zeros(max(len(a), len(b))); c[:len(a)] = a; c[:len(b)] += b; return c.view(Sig)
        return (a + b).view(Sig)
    __radd__ = __add__


def unit(x): return np.asarray(x / (np.max(np.abs(x)) + 1e-12)).view(Sig)
def wn(n, r): return r.standard_normal(n)


# ---------- placement / envelopes ----------
def add(buf, x, t, g=1.0, wrap=False):
    """mix x into buf at t seconds; wrap=True folds the tail round a loop"""
    s = int(round(t * SR)); n = len(buf)
    if wrap:
        k = 0
        s %= n
        while k < len(x):
            m = min(len(x) - k, n - s)
            buf[s:s + m] += g * x[k:k + m]; k += m; s = 0
        return buf
    if s < 0: x = x[-s:]; s = 0
    m = min(len(x), n - s)
    if m > 0: buf[s:s + m] += g * x[:m]
    return buf


def pts(n, p, log=False):
    """breakpoint envelope [(sec, value)...]; log -> values are dB"""
    p = np.asarray(p, float); e = np.interp(T(n), p[:, 0], p[:, 1])
    return 10 ** (e / 20) if log else e


def dec(n, tau, att=0.0004): t = T(n); return (1 - np.exp(-t / att)) * np.exp(-t / tau)
def bump(n, c, w): return np.exp(-0.5 * ((T(n) - c) / w) ** 2)


def smooth(x, sigma, mode="nearest"):
    """near gaussian smoothing in O(n): three box passes"""
    w = max(1, int(round(2 * sigma))) | 1
    for _ in range(3): x = uniform_filter1d(x, w, mode=mode)
    return x


def lfo(n, r, rate):
    """smooth periodic random curve, about -1..1, zero mean (period = n)"""
    if n > 96000 and rate < 40:                                   # long and slow: compute coarsely, interpolate on the ring
        q = 256 if rate < 12 else 64; m = n // q; y = lfo(m, r, rate * q) if m <= 96000 else None
        if y is not None: return np.interp(np.arange(n), np.linspace(0, n, m + 1), np.r_[y, y[0]])
    X = np.fft.rfft(r.standard_normal(n)); f = np.fft.rfftfreq(n, 1 / SR)
    X *= np.exp(-0.5 * (f / rate) ** 2); X[0] = 0
    y = np.fft.irfft(X, n); return y / (2.2 * rms(y))


# ---------- filters ----------
def _bw(x, f, o, kind):
    return sg.sosfilt(sg.butter(o, np.clip(np.asarray(f, float), 5, SR * .49), kind, fs=SR, output="sos"), x)
def lp(x, f, o=2): return _bw(x, f, o, "low")
def hp(x, f, o=2): return _bw(x, f, o, "high")
def bp(x, a, b, o=2): return _bw(x, (a, b), o, "band")


def curve(f, p):
    p = np.asarray(p, float)
    return 10 ** (np.interp(np.log2(np.maximum(f, 1)), np.log2(p[:, 0]), p[:, 1]) / 20)


def ceq(x, p):
    """circular zero-phase EQ (for loops, smooth curves [(hz, dB)...])"""
    n = x.shape[-1]; return np.fft.irfft(np.fft.rfft(x) * curve(np.fft.rfftfreq(n, 1 / SR), p), n)


_mp = {}
def eq(x, p):
    """causal minimum-phase EQ"""
    k = tuple(map(tuple, p))
    if k not in _mp:
        m = 8192; H = curve(np.fft.fftfreq(m, 1 / SR).__abs__(), p)
        c = np.fft.ifft(np.log(H + 1e-7)).real
        w = np.zeros(m); w[0] = 1; w[1:m // 2] = 2; w[m // 2] = 1
        _mp[k] = np.fft.ifft(np.exp(np.fft.fft(c * w))).real[:4096] * np.r_[np.ones(3072), np.hanning(2048)[1024:]]
    return sg.fftconvolve(x, _mp[k])[:len(x)]


def shaped(n, r, p):
    """periodic coloured noise, rms 1"""
    X = np.fft.rfft(r.standard_normal(n)) * curve(np.fft.rfftfreq(n, 1 / SR), p); X[0] = 0
    y = np.fft.irfft(X, n); return y / rms(y)


def tvn(n, r, mag, wrap=False, nfft=1024, hop=256):
    """noise with a time varying spectrum; mag(f[:,None], t[None,:]) -> linear magnitude (rms 1 per unit)"""
    k = n // hop if wrap else n // hop + nfft // hop + 1
    f = np.fft.rfftfreq(nfft, 1 / SR); t = (np.arange(k) * hop) / SR
    M = np.broadcast_to(mag(np.maximum(f, 1)[:, None], t[None, :]), (len(f), k))
    Z = (r.standard_normal(M.shape) + 1j * r.standard_normal(M.shape)) * M * np.sqrt(nfft / 2.0); Z[0] = 0; Z[-1] = 0
    w = np.sqrt(np.hanning(nfft + 1)[:-1]) ; w = w * w
    y = np.fft.irfft(Z, nfft, axis=0) * w[:, None] / np.sqrt(1.5)
    out = np.zeros(n + 2 * nfft)
    for i in range(k): out[i * hop:i * hop + nfft] += y[:, i]
    out = out[nfft // 2:] if not wrap else out
    if wrap:
        o = out[:n].copy(); ex = out[n:]; o[:min(len(ex), n)] += ex[:n]; return o
    return out[:n]


def peakf(f, c, bw, slope=2.0):
    """resonance shaped magnitude around c with relative width bw"""
    return 1.0 / (1.0 + np.abs(np.log2(f / c) / bw) ** slope)


def clip(x, d): return np.tanh(x * d) / np.tanh(d)


def limit(x, thr, ms=4.0, circ=True):
    """look-ahead limiter; works on (n,) or (2,n); circular gain curve"""
    a = np.abs(x) if x.ndim == 1 else np.max(np.abs(x), 0); w = int(ms * SR / 1000)
    m = "wrap" if circ else "nearest"
    g = np.minimum(1.0, thr / (maximum_filter1d(a, 2 * w + 1, mode=m) + 1e-9))
    return x * smooth(g, w / 3.2, m)


def momentary(x):
    """loudest 400 ms, K weighted (LUFS); short sounds are padded"""
    x = np.atleast_2d(x); y = sg.lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1, -1.69065929318241, .73248077421585], x)
    y = sg.lfilter([1, -2, 1], [1, -1.99004745483398, .99007225036621], y); c = np.cumsum(np.r_[0, np.sum(y ** 2, 0), np.zeros(19200)]); return -.691 + 10 * np.log10(np.max(c[19200:] - c[:-19200]) / 19200 + 1e-12)


def loud(x, target, peak, most=10.0, shot=False):
    """bring a one-shot to a loudness by transparent peak limiting; output peak = `peak` dBFS"""
    x = x / np.max(np.abs(x)); best = x; lo, hi = 0.0, most
    for k in range(7):
        g = (lo + hi) / 2; y = x * dB(g)
        if not shot: y = limit(y, .92, 1.6, False)
        a = np.abs(y); y = np.where(a > .6, np.sign(y) * (.6 + .4 * np.tanh((a - .6) / .4)), y); y = y / np.max(np.abs(y)) * dB(peak)
        if momentary(y) > target: hi = g
        else: lo = g
        best = y
    return best


# ---------- modal / contact ----------
def modes(r, f0, fmax, k, tau0, damp=0.7, tilt=-0.6):
    """random inharmonic plate-like mode set"""
    f = np.exp(np.sort(r.uniform(np.log(f0), np.log(fmax), k))); f[0] = f0 * r.uniform(.98, 1.02)
    return f, tau0 * (f / f0) ** -damp * r.uniform(.55, 1.45, k), (f / f0) ** tilt * r.uniform(.3, 1, k) * r.choice([-1, 1], k)


def modal(n, f, tau, a, ph=None, drop=0.0):
    out = np.zeros(n); t = T(n)
    for i in range(len(f)):
        m = min(n, max(8, N(tau[i] * 8)))
        if f[i] > SR * .46: continue
        p = 0 if ph is None else ph[i]
        w = PI2 * f[i] * t[:m]
        if drop: w = PI2 * f[i] * (t[:m] + drop * .012 * (1 - np.exp(-t[:m] / .012)))
        out[:m] += a[i] * np.exp(-t[:m] / tau[i]) * np.sin(w + p)
    k = n // 8; out[-k:] *= .5 + .5 * np.cos(np.pi * np.arange(k) / k)        # never cut a ringing mode
    return out


def pulse(ms):
    m = max(2, int(ms * SR / 1000)); return np.sin(np.pi * (np.arange(m) + .5) / m) / (m * .64)


def contact(r, ms=.3, micro=3, spread=2.0, rough=.35):
    """force signal of one hard contact: main pulse + micro bounces + asperity noise"""
    e = np.zeros(N((spread + ms * 3 + 2) / 1000)); p = pulse(ms); e[:len(p)] += p
    for _ in range(micro - 1):
        s = int(r.uniform(.12, 1) * spread * SR / 1000); q = pulse(ms * r.uniform(.6, 1.2)); e[s:s + len(q)] += q[:len(e) - s] * r.uniform(.12, .6)
    m = N(ms * 2.5 / 1000) + 8; e[:m] += rough * r.standard_normal(m) * np.exp(-np.arange(m) / (m * .3)) * np.max(p)
    return e


def hit(r, n, md, ms=.3, micro=3, spread=2.0, rough=.35, click=.25, drop=0.0):
    """strike a mode set"""
    e = contact(r, ms, micro, spread, rough); x = modal(n, *md, drop=drop); x = sg.fftconvolve(x, e)[:n]
    x = unit(x); c = hp(np.r_[e, np.zeros(64)], 900); add(x, unit(c), 0, click); return x.view(Sig)


def resonate(x, md, dry=0.0):
    """drive a mode set with any excitation"""
    m = min(len(x), N(max(md[1]) * 7) + 16); y = sg.fftconvolve(x, modal(m, *md))[:len(x)]
    return y / (np.sqrt(np.sum(np.square(modal(m, *md)))) + 1e-9) + dry * x


def dust(n, r, dens, heavy=3.0):
    """sparse random impulses with heavy tailed amplitude; dens per second (scalar or curve)"""
    k = r.random(n) < np.asarray(dens) / SR
    return k * r.random(n) ** heavy * r.choice([-1.0, 1.0], n)


def bubbles(n, r, count, fa, fb, env=None, wrap=False, rise=.09):
    """van den Doel style bubble cloud; env = density pdf over time"""
    out = np.zeros(n)
    if env is None: ts = r.random(count)
    else: c = np.cumsum(env); ts = np.interp(r.random(count) * c[-1], c, np.linspace(0, 1, len(env)))
    for t0 in ts:
        f = np.exp(r.uniform(np.log(fa), np.log(fb))); rad = 3.0 / f; d = .13 / rad + .0072 * rad ** -1.5
        m = min(N(6 / d), N(.12), n); t = T(m); s = r.random() ** 2 * rise * d
        a = (fa / f) ** .55 * r.random() ** 2.5
        out_g = a * np.exp(-d * t) * np.sin(PI2 * f * t * (1 + s * t * .5)) * (1 - np.exp(-t * f * .8))
        add(out, out_g, t0 * n / SR, 1, wrap)
    return out


def scrape(n, r, speed, md, grit=900, bright=(1500, 9000)):
    """friction: asperity impulses with density/level following a speed curve, through a resonant body"""
    e = dust(n, r, grit * speed, 2.0) * 6 + bp(wn(n, r), *bright) * .25 * speed
    return resonate(e * speed ** .7, md, .25)


# ---------- spaces ----------
def make_ir(key, rt, length, early, late=-10.0, onset=.02, chans=1, air=()):
    """rt = [(hz, seconds)...]; early = [(ms, dB, lowpass Hz)...]; late level in dB relative to the direct sound"""
    out = []; n = N(length); lf = np.log2(np.array([p[0] for p in rt])); lt = np.array([p[1] for p in rt])
    for c in range(chans):
        r = rng("ir", key, c)
        def mag(f, t):
            R = np.interp(np.log2(f), lf, lt); m = 10 ** (-3 * t / R) * np.clip(t / onset, 0, 1) ** 1.5
            return m * (curve(f, air) if len(air) else 1)
        x = tvn(n, r, mag, nfft=512, hop=128); x = x / np.sqrt(np.sum(x * x)) * dB(late)
        for ms, g, fc in early:
            ms2 = ms * (1 + .05 * r.uniform(-1, 1) * (c > 0 or chans > 1)); s = N(ms2 / 1000); m = N(.008)
            a = np.exp(-PI2 * fc / SR); k = (1 - a) * a ** np.arange(m)
            k = k + .35 * r.standard_normal(m) * np.exp(-np.arange(m) / (m * .22)) * (1 - a)   # diffusing facade
            if s + m < n: x[s:s + m] += k * dB(g) * r.choice([1, 1, -1])
        x[-N(.05):] *= np.linspace(1, 0, N(.05)); out.append(x)
    return out[0] if chans == 1 else np.array(out)


_ir = {}
def IR(name):
    if name not in _ir:
        D = {
            "street": dict(rt=[(60, 1.5), (300, 1.3), (1500, 1.0), (5000, .55), (14000, .25)], length=1.7, late=-13, onset=.05,
                           early=[(9, -13, 5200), (21, -15, 4200), (34, -17, 3600), (52, -18, 3000), (83, -19, 2400), (131, -22, 1900), (205, -25, 1500)]),
            "indoor": dict(rt=[(60, .5), (300, .55), (1500, .5), (5000, .35), (14000, .18)], length=.7, late=-12, onset=.012,
                           early=[(3.1, -10, 7000), (5.4, -12, 6000), (8.2, -13, 5500), (12.7, -15, 5000), (19, -17, 4500)]),
            "close": dict(rt=[(60, .16), (500, .2), (3000, .16), (12000, .09)], length=.25, late=-15, onset=.006,
                          early=[(1.6, -13, 7000), (3.7, -16, 6000), (6.1, -18, 5000)]),
            "basin": dict(rt=[(60, 2.8), (300, 2.6), (1500, 2.0), (5000, 1.0), (14000, .35)], length=3.2, late=-14, onset=.12,
                          early=[(38, -16, 3800), (71, -18, 3000), (140, -19, 2300), (263, -22, 1700), (420, -25, 1300)]),
            "hall": dict(rt=[(60, 2.6), (300, 2.7), (1000, 2.4), (4000, 1.6), (12000, .7)], length=3.2, late=-3, onset=.035, chans=2,
                         early=[(14, -14, 8000), (23, -15, 7000), (31, -16, 6500), (43, -17, 6000), (59, -18, 5000)], air=[(40, -9), (150, -3), (400, 0), (3000, 0), (12000, -7)]),
            "airy": dict(rt=[(60, 1.2), (1000, 1.5), (5000, 1.2), (14000, .6)], length=1.8, late=-6, onset=.02, chans=2,
                         early=[(11, -15, 9000), (19, -17, 8000)], air=[(100, -10), (400, 0), (8000, 0)]),
        }[name]
        _ir[name] = make_ir(name, **D)
    return _ir[name]


def room(x, name, wet=0.0, tail=None, dry=1.0):
    """add a space; output is longer by `tail` seconds. stereo spaces return (2, n)"""
    h = IR(name); tail = h.shape[-1] / SR if tail is None else tail; n = x.shape[-1] + N(tail)
    if h.ndim == 1 and x.ndim == 1:
        y = np.zeros(n); y[:len(x)] = x * dry; w = sg.fftconvolve(x if name == "basin" else hp(x, 170), h)[:n]; y[:len(w)] += w * dB(wet); return y
    x2 = x if x.ndim == 2 else np.array([x, x]); y = np.zeros((2, n)); y[:, :x2.shape[1]] = x2 * dry
    for c in range(2): w = sg.fftconvolve(x2[c], h[c])[:n]; y[c, :len(w)] += w * dB(wet)
    return y


def croom(x, name, wet=0.0, dry=1.0):
    """circular reverb for loops"""
    h = IR(name); n = x.shape[-1]; hs = h if h.ndim == 2 else h[None]
    xs = x if x.ndim == 2 else np.array([x] * len(hs)); out = []
    for c in range(len(xs)):
        k = hs[c % len(hs)]; kk = np.zeros(n)
        for i in range(0, len(k), n): kk[:len(k[i:i + n])] += k[i:i + n]
        out.append(xs[c] * dry + dB(wet) * np.fft.irfft(np.fft.rfft(xs[c]) * np.fft.rfft(kk), n))
    return out[0] if len(out) == 1 else np.array(out)


# ---------- oscillators ----------
def cyc(f, n):
    """nearest frequency with whole cycles in n samples"""
    return max(1, round(f * n / SR)) * SR / n


def phase(f, n=None):
    f = np.broadcast_to(f, (n,)) if n else f; return PI2 * (np.cumsum(f) - f[0]) / SR


def harm(ph, a, r=None):
    """additive from a phase; a = harmonic amplitudes"""
    q = np.zeros(len(ph))
    for k, g in enumerate(a, 1):
        if g: q += g * np.sin(k * ph + (r.uniform(0, PI2) if r is not None else 0))
    return q


def table(amps, r=None, m=4096):
    """bank of single cycle tables; amps (B, K)"""
    B, K = amps.shape; t = np.arange(m) / m * PI2; ph = np.zeros(K) if r is None else r.uniform(0, PI2, K)
    return amps @ np.sin(np.arange(1, K + 1)[:, None] * t[None] + ph[:, None])


def look(tab, ph, b=None):
    """bilinear table lookup; ph in cycles, b 0..1 picks the brightness row"""
    m = tab.shape[1]; p = (ph % 1.0) * m; i = p.astype(np.int32) % m; fr = p - np.floor(p); j = (i + 1) % m
    if b is None: return tab[0, i] * (1 - fr) + tab[0, j] * fr
    q = np.clip(b, 0, .9999) * (tab.shape[0] - 1); k = q.astype(np.int32); g = q - k; tb = tab.ravel(); a0 = k * m
    lo = tb[a0 + i] * (1 - fr) + tb[a0 + j] * fr; hi = tb[a0 + m + i] * (1 - fr) + tb[a0 + m + j] * fr
    return lo * (1 - g) + hi * g


def pluck(n, r, f, t60=2.0, bright=.6, pos=.18, damp=.12):
    """Karplus-Strong string with fractional tuning, pick position comb and loop damping"""
    P = SR / f; D = P - 1; I = int(np.floor(D)); fr = D - I
    k = np.convolve([1 - fr, fr], [damp, 1 - 2 * damp, damp]) * 10 ** (-3 * P / SR / t60)
    a = np.zeros(I + 4); a[0] = 1; a[I:I + 4] -= k
    e = np.zeros(n); m = int(P) + 1; b = r.standard_normal(m); b = lp(np.r_[b, b], 700 + 11000 * bright, 1)[m:]
    s = max(1, int(P * pos)); e[:m] = b - np.mean(b); e[s:s + m] -= .85 * (b - np.mean(b))[:max(0, min(m, n - s))]
    return sg.lfilter([1.0], a, e)


def membrane(n, r, f0, tau, slap=.4, tone=.0, drop=.12):
    """frame drum: circular membrane modes + shell + hand slap"""
    q = np.array([1, 1.593, 2.136, 2.296, 2.653, 2.918, 3.156, 3.5, 3.6, 4.06, 4.23, 4.6, 5.13])
    f = f0 * q * r.uniform(.985, 1.015, len(q)); ta = tau * np.r_[1, .62, .5, .4, .34, .3, .26, .22, .2, .17, .15, .13, .11]
    a = np.r_[1, .62, .4, .3, .26, .22, .18, .15, .13, .11, .1, .08, .07] ** (1.25 - tone) * r.uniform(.75, 1.2, len(q))
    x = modal(n, f, ta, a, drop=drop * 3); x = sg.fftconvolve(x, contact(r, 2.6 - 1.8 * slap, 2, 5, .2))[:n]
    s = bp(wn(n, r), 700, 6500) * dec(n, .011) + bp(wn(n, r), 180, 900) * dec(n, .03)
    return unit(x) + slap * .55 * unit(s)
