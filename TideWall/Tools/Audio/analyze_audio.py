#!/usr/bin/env python3
"""TIDEWALL audio QA: numbers + contact sheets (Pillow only).
  python analyze_audio.py table [prefix..]        per file metrics and pass/fail against class targets
  python analyze_audio.py sheet out.png prefix..  waveform + log spectrogram tiles
  python analyze_audio.py layer                   M_Style_Loop over M_Combat_Loop: length, grid, harmony, summed level
  python analyze_audio.py names                   every S_ / M_ name of the C++ code has a file, every file a user"""
import glob, json, os, re, sys
import numpy as np
from scipy import signal as sg
from scipy.io import wavfile

OUT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../SourceAssets/Audio"))
SR = 48000


def load(f):
    sr, d = wavfile.read(os.path.join(OUT, f + ".wav")); assert sr == SR and d.dtype == np.int16, f
    x = d.astype(float) / 32768; return x.T if x.ndim == 2 else x[None]


def kweight(x):
    """ITU-R BS.1770 K weighting at 48 kHz"""
    y = sg.lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1, -1.69065929318241, .73248077421585], x)
    return sg.lfilter([1, -2, 1], [1, -1.99004745483398, .99007225036621], y)


def lufs(x):
    """gated programme loudness; for short sounds the loudest 400 ms block (padded)"""
    y = kweight(x); b = int(.4 * SR); y = np.pad(y, ((0, 0), (0, max(0, b - y.shape[1])))); h = b // 4
    P = np.array([np.sum(np.mean(y[:, i:i + b] ** 2, 1)) for i in range(0, y.shape[1] - b + 1, h)]) + 1e-12; L = -.691 + 10 * np.log10(P)
    g = P[L > -70]; g = g if len(g) else P; r = -.691 + 10 * np.log10(np.mean(g)) - 10; g = g[-.691 + 10 * np.log10(g) > r]; return -.691 + 10 * np.log10(np.mean(g)), L.max()


def metrics(x, loop):
    m = x.mean(0) if x.shape[0] == 2 else x[0]; n = len(m); a = np.abs(m); pk = np.max(np.abs(x)); M = {"sec": n / SR, "pk": 20 * np.log10(pk + 1e-12)}
    M["crest"] = 20 * np.log10(pk / np.sqrt(np.mean(x ** 2))); M["lufs"], M["mom"] = lufs(x)
    i = int(np.argmax(a > .1 * a.max())); j = int(np.argmax(a > .9 * a.max())); M["rise"] = (j - i) / SR * 1000
    f, t, S = sg.stft(m, SR, nperseg=1024, noverlap=768); P = np.abs(S) ** 2; e = P.sum(0) + 1e-20; c = (f[:, None] * P).sum(0) / e; w = e > e.max() * 1e-5
    q = np.nonzero(w)[0]; M["cent"] = [float(np.average(c[q][int(len(q) * u):max(int(len(q) * u) + 1, int(len(q) * v))])) for u, v in ((0, .12), (.12, .45), (.45, 1))]
    M["cent"] = [float(np.sum(f * P.sum(1)) / P.sum())] + M["cent"]
    E = np.cumsum(m[::-1] ** 2)[::-1]; E = 10 * np.log10(E / E[0] + 1e-12); M["t20"] = float(np.argmax(E < -20) / SR); M["t40"] = float(np.argmax(E < -40) / SR) if E.min() < -40 else -1
    M["dc"] = float(abs(m.mean())); g = P.sum(1)[2:]; M["flat"] = float(np.exp(np.mean(np.log(g + 1e-20))) / np.mean(g))
    M["tonal"] = float(np.max(P.sum(1)) / P.sum())                       # share of the strongest 47 Hz bin
    if loop:                                                             # seam vs typical neighbour step + spectral flux across the seam
        s = np.max(np.abs(x[:, 0] - x[:, -1])); M["seam"] = float(s / (np.percentile(np.abs(np.diff(x)), 99.5) + 1e-9)); k = 2048
        y = np.r_[m[-6 * k:], m[:6 * k]]; w = np.hanning(k); F = [np.log(np.abs(np.fft.rfft(y[i:i + k] * w))[2:400] + 1e-4) for i in range(0, 11 * k, k // 2)]
        d = [np.mean(np.abs(F[i + 2] - F[i])) for i in range(len(F) - 2)]; M["flux"] = float(np.mean(d[8:12]) / np.mean(d[:6] + d[14:]))
    else: M["end"] = float(20 * np.log10(np.max(np.abs(m[-96:])) / a.max() + 1e-9))
    return M


def sheet(out, names, cols=5, W=272, H=150):
    from PIL import Image, ImageDraw
    rows = (len(names) + cols - 1) // cols; im = Image.new("RGB", (cols * W, rows * H), (14, 16, 20)); d = ImageDraw.Draw(im); stops = np.array([[8, 8, 24], [70, 20, 110], [190, 50, 90], [250, 150, 40], [255, 250, 200]], float)
    for k, nm in enumerate(names):
        x = load(nm); m = x.mean(0) if x.shape[0] == 2 else x[0]; X, Y = (k % cols) * W, (k // cols) * H; w = W - 6; hw = 40; hs = H - hw - 18; n = len(m)
        d.text((X + 3, Y + 1), f"{nm[2:]} {n/SR:.2f}s", fill=(230, 230, 230)); e = np.linspace(0, n, w + 1).astype(int); pk = np.max(np.abs(m)) + 1e-9
        for i in range(w):
            s = m[e[i]:max(e[i] + 1, e[i + 1])]; c = Y + 14 + hw / 2; d.line((X + 3 + i, c - s.max() / pk * hw / 2, X + 3 + i, c - s.min() / pk * hw / 2), fill=(90, 200, 220))
        nf = 2048 if n > SR else 512; hop = max(1, min(nf // 4, n // w)); f, t, S = sg.stft(m, SR, nperseg=nf, noverlap=nf - hop); A = 20 * np.log10(np.abs(S) + 1e-7); fy = np.geomspace(40, 18000, hs)[::-1]
        ti = np.clip((np.arange(w) / w * A.shape[1]).astype(int), 0, A.shape[1] - 1); B = np.array([np.interp(fy, f, A[:, q]) for q in ti]).T; B = np.clip((B - A.max() + 70) / 70, 0, 1)
        q = B * 4; i0 = np.minimum(q.astype(int), 3); rgb = stops[i0] + (stops[i0 + 1] - stops[i0]) * (q - i0)[..., None]; im.paste(Image.fromarray(rgb.astype(np.uint8)), (X + 3, Y + 16 + hw))
        for hz in (100, 1000, 10000): y = Y + 16 + hw + int(np.argmin(np.abs(fy - hz))); d.line((X + 3, y, X + 9, y), fill=(255, 255, 255))
    im.save(out)


def layer(a="M_Combat_Loop", b="M_Style_Loop", beat=20736):
    """the style layer is faded in over the combat loop: it must be the same ring, on the same grid, and never clip"""
    x, y = load(a), load(b); ok = x.shape == y.shape and x.shape[1] == 128 * beat; print(f"length {x.shape[1]} / {y.shape[1]} samples, 128 beats of {beat}: {'ok' if ok else 'BAD'}")
    if not ok: return False
    pk = lambda z: 20 * np.log10(np.max(np.abs(z)) + 1e-12); s = x + y; print(f"peak {pk(x):.2f} + {pk(y):.2f} -> sum {pk(s):.2f} dBFS (worst case of any alignment {20*np.log10(np.max(np.abs(x))+np.max(np.abs(y))):.2f}); twice through: {pk(np.tile(s, 2)):.2f}")
    print("LUFS %.1f + %.1f -> %.1f" % (lufs(x)[0], lufs(y)[0], lufs(s)[0])); r = np.corrcoef(y)[0, 1]; m = lufs(np.array([y.mean(0)] * 2))[0]; print(f"style stereo correlation {r:.2f}, mono fold {m:.1f} LUFS")
    def onset(z):                                                        # rises of the upper band (3 ms steps); returns times in samples
        h = sg.sosfilt(sg.butter(4, 1500, "high", fs=SR, output="sos"), z, axis=1); e = np.log(np.add.reduceat((h ** 2).sum(0), np.arange(0, z.shape[1], 144)) + 1e-4); d = np.diff(e, prepend=e[-1]); return np.nonzero(d > np.percentile(d, 98))[0] * 144
    for nm, z in ((a, x), (b, y)): t = onset(z); g = beat / 4; u = (t + g / 2) % g - g / 2; print(f"onsets of {nm}: {len(t)}, on a sixteenth (+-8 ms): {100*np.mean(np.abs(u) < 384):.0f} % (chance 15 %), median offset {np.median(u[np.abs(u) < 900])/48:+.1f} ms")
    def chroma(z):                                                       # per bar
        z = z.mean(0).reshape(32, -1); f = np.fft.rfftfreq(z.shape[1], 1 / SR); w = (f > 110) & (f < 1800); p = np.round(12 * np.log2(f[w] / 440)).astype(int) % 12; P = np.abs(np.fft.rfft(z * np.hanning(z.shape[1])))[:, w]
        C = np.array([np.bincount(p, k, 12) for k in P]); return C / np.linalg.norm(C, axis=1, keepdims=True)
    cx, cy = chroma(x), chroma(y); d = np.array([np.mean(np.sum((cx - .28) * (np.roll(cy, k, 0) - .28), 1)) for k in range(32)]); print(f"harmony match per bar {np.mean(np.sum(cx*cy,1)):.2f}; best bar shift {int(np.argmax(d))} (0 = aligned)")
    for i, k in enumerate("ABCD"): u = slice(i * 32 * beat, (i + 1) * 32 * beat); print(f"  {k}: combat {lufs(x[:, u])[0]:.1f}  style {lufs(y[:, u])[0]:.1f}  sum {lufs(s[:, u])[0]:.1f} LUFS, sum peak {pk(s[:, u]):.2f}")
    B = [(30, 60), (60, 120), (120, 300), (300, 1000), (1000, 4000), (4000, 16000)]; f = np.fft.rfftfreq(x.shape[1], 1 / SR); E = [np.sum(np.abs(np.fft.rfft(z)) ** 2, 0) for z in (x, y, s)]
    print("  band share dB  " + "  ".join(f"{u}-{v}: " + "/".join(f"{10*np.log10(e[(f>=u)&(f<v)].sum()/e.sum()):.0f}" for e in E) for u, v in B)); return pk(s) < -.3


def names():
    """names in the C++ code and generated tables against the files (a base name may stand for variants _1.._n)"""
    R = os.path.normpath(os.path.join(OUT, "../..")); J = json.load(open(os.path.join(OUT, "audio.json"))); have = {os.path.basename(p)[:-4] for p in glob.glob(os.path.join(OUT, "*.wav"))}; use = {}
    for p in glob.glob(os.path.join(R, "Source", "**", "*.*"), recursive=True):
        if p.endswith((".cpp", ".h")):
            for k, l in enumerate(open(p, encoding="utf-8-sig"), 1):
                for m in re.findall(r'"((?:S_|M_)[A-Za-z0-9_]+)"', l): use.setdefault(m, []).append(f"{os.path.basename(p)}:{k}")
    snd = {k: v for k, v in use.items() if k.startswith("S_") or k in J or k.endswith("_Loop")}; bad = {k: v for k, v in snd.items() if k not in have and k + "_1" not in have}
    print(f"{len(snd)} sound names in the code, {len(J)} in audio.json, {len(have)} files"); print("used but no file:", bad or "none"); print("never named outside the preload list:", sorted(k for k in J if not [q for q in use.get(k, []) if not q.startswith("TWSfx.cpp")]) or "none")
    print("listed but missing:", sorted(f for v in J.values() for f in v["files"] if f not in have) or "none", "| not listed:", sorted(have - {f for v in J.values() for f in v["files"]}) or "none"); return not bad


if __name__ == "__main__":
    if sys.argv[1] in ("layer", "names"): sys.exit(0 if {"layer": layer, "names": names}[sys.argv[1]]() else 1)
    J = json.load(open(os.path.join(OUT, "audio.json"))); mode = sys.argv[1]; pre = sys.argv[3:] if mode == "sheet" else sys.argv[2:]
    names = [(f, v) for k, v in J.items() for f in v["files"] if not pre or any(f.startswith(p) for p in pre)]
    if mode == "sheet": sheet(sys.argv[2], [f for f, _ in names])
    else:
        print("name                 sec   pk  crest  LUFS  mom rise(ms)  centroid all|att|mid|tail  T20   T40  tonal seam/end flux")
        for f, v in names:
            M = metrics(load(f), v["loop"]); c = M["cent"]; print(f"{f:19s}{M['sec']:6.2f}{M['pk']:6.1f}{M['crest']:6.1f}{M['lufs']:7.1f}{M['mom']:6.1f}{M['rise']:7.2f}  {c[0]:6.0f}|{c[1]:5.0f}|{c[2]:5.0f}|{c[3]:5.0f} {M['t20']:5.2f} {M['t40']:5.2f} {M['tonal']:5.2f} " + (f"{M['seam']:5.2f} {M['flux']:5.2f}" if v["loop"] else f"{M['end']:5.0f}"))
