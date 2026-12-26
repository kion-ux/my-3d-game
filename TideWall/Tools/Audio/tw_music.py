"""TIDEWALL score: four original pieces (and one layer) built on one five-note 'tide' motif (dotted step up, then a leap).
Instruments: bowed string sections, solo cello, horns, trombones, wooden whistle, hammered dulcimer (Karplus), frame drums,
clockwork ticks, anvil, bell; one shared hall. Loops are rendered on a ring buffer, so every tail and reverb wraps exactly."""
import re
from itertools import product
from twdsp import *

PC = dict(C=0, D=2, E=4, F=5, G=7, A=9, B=11)
def midi(s): m = re.fullmatch(r"([A-G])([#b]?)(-?\d)", s); return PC[m[1]] + {"#": 1, "b": -1, "": 0}[m[2]] + 12 * (int(m[3]) + 1)
def hz(m): return 440.0 * 2 ** ((np.asarray(m, float) - 69) / 12)


def line(s, t0=0.0, tr=0, v=1.0):
    """'D5:1.5 E5:.5 | r:2' -> [(beat, beats, midi, vel)]"""
    out = []; t = t0
    for k in s.replace("|", " ").split():
        a, d = k.split(":"); d = float(d)
        if a != "r": out.append((t, d, midi(a) + tr, v))
        t += d
    return out


QUAL = {"": (0, 4, 7), "m": (0, 3, 7), "5": (0, 7, 12), "7": (0, 4, 7, 10), "sus": (0, 5, 7), "m7": (0, 3, 7, 10)}
def chord(c):
    a, _, b = c.partition("/"); m = re.fullmatch(r"([A-G][#b]?)(.*)", a); r = midi(m[1] + "4") % 12
    return (midi(b + "4") % 12 if b else r), r, [(r + q) % 12 for q in QUAL[m[2]]]


def voices(chs, centers):
    """smooth voice leading: choose for each chord the closest complete voicing"""
    prev = np.array(centers, float); out = []; k = len(centers)
    for c in chs:
        _, _, pcs = chord(c); pcs = sorted(set(pcs)); need = min(len(pcs), k); best = None
        opts = [[m for m in range(int(ce) - 8, int(ce) + 9) if m % 12 in pcs] for ce in centers]
        for v in product(*opts):
            if any(v[i + 1] <= v[i] for i in range(k - 1)): continue
            if len({x % 12 for x in v}) < need: continue
            s = np.sum(np.abs(np.array(v) - prev)) + .25 * np.sum(np.abs(np.array(v) - centers))
            if best is None or s < best[0]: best = (s, v)
        out.append(best[1]); prev = np.array(best[1], float)
    return out


# ---------------------------------------------------------------- sustained instruments (one continuous line per player)
KIND = {
    # attack, release, glide s, vibrato depth semitones, noise, partial tilt, cutoff range, body curve
    "violin": dict(att=.07, rel=.12, gl=.018, vib=.17, vr=5.6, nz=.035, tilt=1.0, fc=(1500, 9500), bow=.11, eq=[(120, -30), (200, -8), (285, 1), (460, 2), (800, -2), (1200, 0), (2500, 3), (3600, 0), (7000, -9), (15000, -30)]),
    "viola": dict(att=.08, rel=.13, gl=.02, vib=.15, vr=5.3, nz=.035, tilt=1.0, fc=(1200, 7000), bow=.12, eq=[(90, -24), (150, -4), (230, 2), (380, 1), (650, -2), (1100, 0), (2000, 2), (3200, -2), (6000, -11), (15000, -34)]),
    "cello": dict(att=.09, rel=.15, gl=.026, vib=.14, vr=5.0, nz=.03, tilt=1.0, fc=(900, 5200), bow=.10, eq=[(45, -14), (90, 0), (175, 2), (270, 0), (430, 2), (700, -2), (1400, 0), (2300, 1), (4500, -9), (13000, -36)]),
    "bass": dict(att=.10, rel=.18, gl=.03, vib=.07, vr=4.6, nz=.03, tilt=1.0, fc=(500, 2600), bow=.09, eq=[(30, -10), (55, 1), (105, 3), (230, 0), (650, -3), (2000, -9), (7000, -30)]),
    "horn": dict(att=.085, rel=.16, gl=.022, vib=.04, vr=4.7, nz=.012, tilt=.35, fc=(420, 2600), bow=0, eq=[(50, -8), (180, 0), (340, 3), (700, 0), (1400, -4), (3500, -14), (11000, -40)]),
    "bone": dict(att=.05, rel=.13, gl=.02, vib=.03, vr=4.5, nz=.012, tilt=.30, fc=(380, 4200), bow=0, eq=[(38, -4), (110, 0), (480, 3), (900, 2), (2000, -1), (5000, -11), (13000, -36)]),
    "whistle": dict(att=.045, rel=.09, gl=.016, vib=.10, vr=5.1, nz=.055, tilt=2.2, fc=(2600, 5200), bow=0, eq=[(200, -20), (500, 0), (2500, 0), (6000, -8), (15000, -26)]),
}


class Mix:
    def __init__(s, n, beat, key): s.n = n; s.b = beat; s.key = key; s.dry = np.zeros((2, n)); s.wet = np.zeros((2, n)); s.cache = {}; s.stem = {}
    def put(s, x, t, g=1.0, pan=0.0, send=.3):
        """one-shot at beat t"""
        for c, k in ((0, np.cos((pan + 1) * np.pi / 4)), (1, np.sin((pan + 1) * np.pi / 4))):
            q = t * s.b / SR; add(s.dry[c], x, q, g * k * 1.3, True); add(s.wet[c], x, q, g * k * 1.3 * send, True)

    def play(s, notes, kind, g=.2, pan=0.0, players=4, width=.5, send=.35, dyn=None, short=0.0, trem=0.0, tag="", swell=.16):
        """bowed / blown section. dyn = [(beat, level)...] continuous dynamics; short = decay seconds for spiccato"""
        K = KIND[kind]; notes = sorted(notes); m = s.n + N(1.0); out = np.zeros((2, s.n)); dy = np.interp(np.arange(m) / s.b, *zip(*dyn)) if dyn else np.ones(m)
        fmed = float(np.median([hz(q[2]) for q in notes])); fmax = float(max(hz(q[2]) for q in notes)); H = int(np.clip(17000 / fmax, 4, 64)); k = np.arange(1, H + 1)
        for p in range(players):
            r = rng(s.key, kind, tag, p); pt = np.zeros(m); am = np.zeros(m); vd = np.zeros(m); first = True
            js = r.normal(0, .009 if not short else .005, len(notes)) + r.normal(0, .006); jv = r.uniform(.88, 1.1, len(notes))
            for i, (t, d, q, v) in enumerate(notes):
                a = max(0, int(t * s.b + js[i] * SR)); e = min(m, int((t + d) * s.b + js[i] * SR)); nx = notes[i + 1][0] if i + 1 < len(notes) else 1e9
                pt[(0 if first else a):] = q + r.normal(0, .035); first = False; L = e - a
                if L < 64: continue
                tt = np.arange(L) / SR; tie = nx - (t + d) < .02 and not short
                if short: env = (1 - np.exp(-tt / .006)) * (.30 * np.exp(-tt / (short * 2.5)) + .85 * np.exp(-tt / short)); rl = min(N(.035), L // 3); env[-rl:] *= np.linspace(1, 0, rl)
                else:
                    at = min(K["att"] * r.uniform(.8, 1.25), L / SR * .45); env = np.clip(tt / at, 0, 1) ** .8 * (1 - swell + swell * 1.6 * np.sin(np.pi * np.clip(tt / (L / SR), 0, 1)) ** 1.2); rl = min(N(K["rel"]), L // 2); lo = .42 if tie else 0.0
                    env[-rl:] *= lo + (1 - lo) * (.5 + .5 * np.cos(np.pi * np.arange(rl) / rl))
                am[a:e] = np.maximum(am[a:e], env * v * jv[i]); vd[a:e] = np.clip((tt - .16) / .3, 0, 1)
            am = smooth(am, 60 if short else 280) * dy
            if trem: am = am * (.55 + .45 * np.abs(np.sin(np.pi * np.cumsum(trem * (1 + .08 * lfo(m, r, 3))) / SR + r.uniform(0, 3))))
            pt = smooth(pt, K["gl"] * SR * (.4 if short else 1)); vr = K["vr"] * r.uniform(.92, 1.08) * (1 + .07 * lfo(m, r, .8)); vp = np.cumsum(vr) / SR * PI2 + r.uniform(0, 6)
            pt = pt + K["vib"] * vd * np.sin(vp) * r.uniform(.7, 1.2) + .035 * lfo(m, r, 2.0) + r.normal(0, .03)
            bow = np.abs(np.sin(np.pi * k * K["bow"] * r.uniform(.9, 1.1))) * .8 + .2 if K["bow"] else 1.0; jit = 10 ** (r.uniform(-2.2, 2.2, H) / 20)
            rows = [k ** -K["tilt"] * bow * jit / (1 + (k * fmed / (K["fc"][0] * (K["fc"][1] / K["fc"][0]) ** u)) ** 3.0) for u in np.linspace(0, 1, 7)]
            y = look(table(np.array(rows), r, 2048), np.cumsum(hz(pt)) / SR + r.random(), np.clip(am * .85, 0, 1)); y = y * am
            nz = np.resize(shaped(2 ** 18, r, [(200, -30), (900, -6), (2500, 0), (6000, -4), (14000, -20)]), m); y = y + K["nz"] * nz * am * (.6 + .4 * np.sin(vp * 3)) 
            if short: gate = np.clip(np.diff(am, prepend=0), 0, None); y = y + .9 * nz * smooth(gate, 90) * 45
            pa = np.clip(pan + width * ((p + .5) / players * 2 - 1), -1, 1); w = y[:s.n].copy(); w[:m - s.n] += y[s.n:]
            for c, u in ((0, np.cos((pa + 1) * np.pi / 4)), (1, np.sin((pa + 1) * np.pi / 4))): out[c] += u * w
        out = ceq(out, K["eq"]); lv = np.percentile(np.sqrt(smooth(np.mean(out ** 2, 0), SR * .04, "wrap") + 1e-12), 97); out *= g * .5 / lv          # g is the level of the loudest phrases
        s.dry += out; s.wet += send * out

    # ------------------------------------------------------------ struck / plucked
    def dulcimer(s, notes, g=.12, pan=.25, send=.4, t60=2.4, bright=.55):
        for i, (t, d, q, v) in enumerate(notes):
            k = ("dul", q, i % 3)
            if k not in s.cache:
                r = rng(s.key, *k); n = N(2.2); f = float(hz(q)); x = sum(unit(pluck(n, r, f * u, t60 * (220 / f) ** .4, bright, w)) for u, w in ((.9992, .13), (1.0009, .16))); x = eq(x, [(80, -10), (200, 0), (600, 2), (2200, 1), (5000, -5), (14000, -24)])
                x = unit(x) * np.r_[np.ones(n - 9600), np.linspace(1, 0, 9600)]; add(x, unit(hit(r, N(.05), modes(r, 500, 4000, 8, .006), .5, 1, 1)), 0, .22); s.cache[k] = x
            j = rng(s.key, "dj", i, q); x = s.cache[k]; x = x if v > .75 else lp(x, 1400 + 5000 * v, 1); s.put(x, t + j.normal(0, .008), g * v * j.uniform(.8, 1.1), pan + j.uniform(-.12, .12), send)

    def drum(s, kind, t, v, g=.4, pan=0.0, send=.35):
        f, tau, slap = dict(big=(47, .42, .35), low=(63, .26, .45), mid=(96, .17, .6), high=(148, .11, .85), rim=(320, .03, 1.4))[kind]; i = int(round(t * 4)) % 5; k = ("dr", kind, i)
        if k not in s.cache: r = rng(s.key, *k); s.cache[k] = unit(membrane(N(tau * 6), r, f * r.uniform(.985, 1.015), tau, slap))
        j = rng(s.key, "d", kind, t); x = s.cache[k]; x = lp(x, 500 + 9000 * v ** 1.6, 1) if v < .92 else x; s.put(x, t + j.normal(0, .006), g * v * j.uniform(.88, 1.08), pan, send)

    def tick(s, t, v, g=.05, pan=.3, hi=0, send=.2):
        k = ("tk", hi, int(t * 4) % 4)
        if k not in s.cache: r = rng(s.key, *k); s.cache[k] = unit(hit(r, N(.09), modes(r, (1500, 2300, 760)[hi], 11000, 14, (.009, .007, .016)[hi], .5, -.4), .15, 3, 2))
        j = rng(s.key, "t", t, hi); s.put(s.cache[k], t + j.normal(0, .004), g * v * j.uniform(.7, 1.1), pan, send)

    def shaker(s, t, v, g=.05, pan=-.25):
        k = ("sh", int(round(t * 4)) % 6)
        if k not in s.cache: r = rng(s.key, *k); n = N(.11); s.cache[k] = unit(bp(dust(n, r, 9000 * bump(n, .028, .013), 3) + .15 * wn(n, r) * bump(n, .028, .012), 3800, 14000))
        j = rng(s.key, "sh", t); s.put(s.cache[k], t - .028 * SR / s.b + j.normal(0, .006), g * v * j.uniform(.75, 1.1), pan, .25)

    def anvil(s, t, v, g=.12, pan=-.3, f=930):
        k = ("av", f, int(t) % 3)
        if k not in s.cache: r = rng(s.key, *k); s.cache[k] = unit(hit(r, N(1.6), (f * np.array([1, 1.008, 1.72, 2.63, 2.66, 3.81, 5.3, 6.9]), np.array([.34, .3, .22, .2, .17, .11, .07, .05]), np.array([.7, .5, 1, .8, .6, .5, .35, .2]) * r.uniform(.6, 1, 8)), .2, 3, 3, .3, .4))
        s.put(s.cache[k], t, g * v, pan, .5)

    def bell(s, t, m, v=1, g=.12, pan=.1):
        f = float(hz(m)); r = rng(s.key, "bell", t); q = np.array([.5, 1, 1.19, 1.5, 2, 2.52, 3.01, 4.17, 5.4]); ta = np.array([4.5, 3, 2.6, 1.8, 2, 1, .8, .5, .3]); a = np.array([.4, .8, .6, .35, 1, .4, .45, .3, .2])
        x = modal(N(6.5), np.r_[f * q, f * q * (1 + r.uniform(.0008, .003, 9))], np.r_[ta, ta * .8] * .8, np.r_[a, a * .6], r.uniform(0, 6, 18)); x *= np.interp(T(len(x)), [0, .002, 5.5, 6.5], [0, 1, 1, 0]); s.put(unit(x), t, g * v, pan, .6)

    def riser(s, t, beats, g=.05, top=5200):
        n = N(beats * s.b / SR); r = rng(s.key, "rise", t); L = n / SR; x = tvn(n, r, lambda f, q: peakf(f, 400 * (top / 400) ** (q / L), .8) * np.clip(q / L, 0, 1) ** 2.2); s.put(unit(x) * np.clip((L - T(n)) / .03, 0, 1), t, g, 0, .8)

    def out(s, wet=-6.0, tilt=((30, -7), (60, -2.5), (120, -.5), (250, -1), (1200, 0), (3500, 3.5), (6500, 8), (10000, 12), (15000, 11), (19000, 2)), thr=.80, drive=.6):
        x = s.dry + croom(s.wet, "hall", wet, 0.0); x = ceq(x, tilt); x = x / np.percentile(np.abs(x), 99.9) * .72
        lv = np.sqrt(smooth(np.mean(x ** 2, 0), SR * .25, "wrap") + 1e-9); x = x * (lv / np.percentile(lv, 90) + .08) ** -.10           # gentle bus compression
        return clip(limit(x, thr, 5.0), drive)


def seqnotes(chs, bpb, fn):
    out = []
    for b, c in enumerate(chs): out += [(b * bpb + t, d, m, v) for t, d, m, v in fn(b, c)]
    return out


def near(pc, lo): return lo + (pc - lo) % 12


def pads(M, chs, bpb, centers, kinds, g, dyn, t0=0, **kw):
    vo = voices(chs, centers)
    for i, kd in enumerate(kinds): M.play([(t0 + b * bpb, bpb, v[i], 1) for b, v in enumerate(vo)], kd, g[i] if isinstance(g, (list, tuple)) else g, dyn=dyn, tag="pad%d" % i, **{**dict(players=3, width=.55, pan=(-.35, .0, .4, .2)[i % 4]), **kw})
    return vo


# ================================================================ the guild roof: 3/4, D dorian, lament bass, 65.5 s
def hub():
    b = 32768; M = Mix(96 * b, b, "hub"); A = "Dm C G/B Bb F/A Gm7 Asus A".split(); A2 = "Dm C G/B Bb F/A Gm7 C7 Dm".split(); B = "F C/E Dm Am Bb F/A Gm7 C".split(); C = A + A2 + B + A
    dy = [(0, .42), (12, .5), (21, .38), (24, .48), (36, .62), (46, .5), (48, .6), (60, .85), (69, .78), (72, .5), (84, .5), (93, .34), (96, .42)]
    vo = pads(M, C, 3, (52, 58, 64), ("cello", "viola", "viola"), (.10, .085, .08), dy, send=.5)
    M.play(seqnotes(C, 3, lambda i, c: [(0, 2.9, near(chord(c)[0], 36), .9)]), "bass", .13, 0, 2, .2, .3, dy)
    th = "D5:1.5 E5:.5 F5:1 | G5:1.5 F5:.5 E5:1 | D5:2 B4:1 | F5:2 D5:1 | C5:1.5 D5:.5 F5:1 | G5:1 A5:.5 G5:.5 F5:1 | E5:2 D5:1 | C#5:2 r:1"
    M.play(line(th), "whistle", .15, .12, 1, 0, .6, [(0, .6), (9, .8), (15, .75), (23, .5), (24, .5)], tag="a")
    M.play(line("D5:1.5 E5:.5 F5:1 | G5:1.5 A5:.5 C6:1 | B5:2 G5:1 | Bb5:1 A5:1 F5:1 | A5:1.5 G5:.5 F5:1 | D5:1 G5:1 Bb5:1 | G5:1.5 F5:.5 E5:1 | D5:3", 24) +
           line("A5:2 C6:1 | G5:3 | F5:1.5 E5:.5 D5:1 | E5:1 C5:2 | D5:1 F5:1 Bb5:1 | A5:2 F5:1 | G5:1 Bb5:1 D6:1 | C6:2 Bb5:1", 48), "violin", .15, -.3, 5, .35, .45, [(24, .55), (36, .75), (45, .55), (48, .65), (62, .95), (70, .8), (72, .5)], tag="mel")
    M.play(line("F4:3 | E4:1 G4:2 | G4:1.5 A4:.5 B4:1 | F4:1 Bb4:2 | C5:2 A4:1 | Bb4:1 G4:2 | E4:1 C4:1 G4:1 | F4:3", 24) + line("C4:1 F4:2 | E4:1.5 G4:.5 C5:1 | A4:2 F4:1 | E4:3 | F4:2 D4:1 | C4:1 F4:1 A4:1 | Bb4:2 G4:1 | E4:3", 48) +
           line("F3:3 | E3:2 G3:1 | B3:1.5 A3:.5 G3:1 | D4:2 Bb3:1 | A3:3 | D4:1 C4:1 Bb3:1 | A3:3 | E3:3", 72), "cello", .13, .3, 1, 0, .5, [(24, .6), (60, .85), (72, .55), (93, .45)], tag="solo")
    M.play(line(th.replace("C#5:2 r:1", "C#5:3"), 72), "violin", .10, -.3, 5, .35, .5, [(72, .4), (84, .6), (95, .3)], tag="end"); M.play(line("A5:3 | G5:3 | r:3 | D6:1.5 C6:.5 Bb5:1 | A5:3 | r:6 | E5:2 r:1", 72), "whistle", .085, .15, 1, 0, .7, None, tag="c")
    hv = voices(B, (53, 60)); [M.play([(48 + 3 * i, 3, v[k], 1) for i, v in enumerate(hv)], "horn", .10, .35 - .5 * k, 2, .15, .55, [(48, .35), (57, .55), (60, .8), (69, .75), (72, .2)], tag=str(k)) for k in (0, 1)]
    D = []
    for i, v in enumerate(vo):
        base = near(chord(C[i])[0], 48); pat = [(0, base), (.5, v[0] + 0), (1, v[1]), (1.5, v[2]), (2, v[1] + 12 if i % 4 == 3 else v[2]), (2.5, v[1])]; lv = .62 if i < 8 else .75 if i < 24 else .5
        D += [(3 * i + t, .5, m, lv * (1 if t == 0 else .72)) for t, m in pat if not (i % 8 == 7 and t > 1.6)]
        if 16 <= i < 24 or i % 4 == 3: D += [(3 * i + t, .25, v[k] + 12, .42) for t, k in ((1.75, 0), (2.25, 1), (2.75, 2))]
    M.dulcimer(D, .125, .3)
    for i in range(32):
        q = .45 if i < 8 else .6 if i < 16 else .8 if i < 24 else .4
        M.drum("low", 3 * i, q, .30); M.drum("mid", 3 * i + 2, q * .6, .20, .15)
        if i >= 8: M.drum("mid", 3 * i + 1.5, q * .45, .17, -.15); M.drum("high", 3 * i + 2.5, q * .5, .12, .3)
        if i % 8 == 7: [M.drum("mid", 3 * i + 1 + .25 * k, .3 + .08 * k, .16, .1 * (k % 3 - 1)) for k in range(8)]
        for k in range(6): M.tick(3 * i + k / 2, (1, .5, .75, .5, .8, .55)[k], .034, .55 if k % 2 else -.55, k % 2)
    M.bell(0, 62, .6, .07, .2); M.bell(48, 65, .8, .07, -.2); return M.out(-5)


# ================================================================ combat: 4/4, 139 bpm, 3+3+2 drive, 55.3 s
COMBAT = "Dm Dm Eb/D Dm F C Bb A  Dm C Bb F Gm Dm/F Eb A  Gm Gm/F Eb Eb Cm Cm/Bb A A7  Dm Bb F C/E Dm Bb Gm A".split()      # shared with style()
def combat():
    b = 20736; M = Mix(128 * b, b, "combat"); A, B, C, D = (COMBAT[k:k + 8] for k in (0, 8, 16, 24)); H = COMBAT
    dy = [(0, .72), (24, .78), (32, .85), (60, .92), (64, .42), (80, .5), (92, .8), (96, 1), (124, 1), (128, .72)]
    def ost(i, c):
        ba, ro, pcs = chord(c); lo = near(ba, 38); f = near(pcs[2] if len(pcs) > 2 else ro, lo + 1); t3 = near(pcs[1], lo + 1); up = lo + 12; soft = 16 <= i < 22
        p = [lo, lo, f, lo, lo, up, f, t3] if i % 2 == 0 else [lo, lo, f, up, lo, f, t3, f]; return [(k / 2, .46, m, (1.0 if k in (0, 3, 6) else .62) * (.7 if soft else 1)) for k, m in enumerate(p) if not (soft and k in (1, 4, 7))]
    M.play(seqnotes(H, 4, ost), "cello", .19, .28, 4, .3, .22, dy, short=.11, tag="ost")
    M.play([(t, d, m + 12, v) for t, d, m, v in seqnotes(H, 4, ost) if t < 64 or t >= 88], "viola", .12, -.05, 3, .3, .25, dy, short=.09, tag="ost")
    def six(i, c):
        v = vv[i]; return [(k / 4, .23, v[(0, 1, 2, 1)[k % 4]] + (12 if k in (6, 14) else 0), 1 if k in (0, 6, 12) else .55) for k in range(16)]
    vv = voices(H, (60, 64, 69)); M.play([x for x in seqnotes(H, 4, six) if x[0] >= 96 or 48 <= x[0] < 64], "viola", .11, -.45, 3, .2, .3, dy, short=.06, tag="six")
    M.play(seqnotes(H, 4, lambda i, c: [(0, 1.4, near(chord(c)[0], 33), 1), (1.5, 1.4, near(chord(c)[0], 33), .85), (3, .95, near(chord(c)[0], 33), .9)] if not 16 <= i < 22 else [(0, 3.9, near(chord(c)[0], 33), .8)]), "bass", .17, .1, 3, .2, .2, dy)
    mo = "D3:1.5 E3:.5 F3:2 | G3:1.5 F3:.5 E3:1 D3:1 | Eb3:1.5 F3:.5 G3:2 | F3:1 E3:1 D3:2 | F3:1.5 G3:.5 A3:2 | G3:1.5 A3:.5 C4:2 | D4:1.5 C4:.5 Bb3:2 | A3:3 r:1"
    M.play(line(mo), "bone", .17, .2, 3, .3, .4, [(0, .65), (16, .7), (27, .95), (32, .6)], tag="mo"); M.play(line(mo, tr=12), "horn", .10, -.3, 3, .25, .5, [(0, .5), (16, .6), (27, .9), (32, .6)], tag="mo")
    mb = "D5:1.5 E5:.5 F5:2 | G5:1.5 F5:.5 E5:2 | D5:1 F5:1 Bb5:2 | A5:3 G5:1 | G5:1.5 A5:.5 Bb5:2 | A5:1.5 G5:.5 F5:1 D5:1 | Eb5:1.5 F5:.5 G5:1 Bb5:1 | A5:2 C#5:1 E5:1"
    md = "D5:1 A5:2 G5:.5 F5:.5 | F5:1.5 E5:.5 D5:2 | C5:1 F5:1 A5:2 | G5:1.5 E5:.5 C5:1 E5:1 | D5:1 A5:2 Bb5:.5 C6:.5 | D6:2 Bb5:1 F5:1 | G5:1 Bb5:1 D6:1 Bb5:1 | A5:2 E5:1 C#5:1"
    M.play(line(mb, 32) + line(md, 96), "violin", .20, -.35, 6, .35, .38, [(32, .75), (48, .85), (60, 1), (96, 1), (128, 1)], tag="mel"); M.play(line(mb, 32, -12) + line(md, 96, -12), "violin", .11, -.2, 4, .3, .38, [(32, .7), (60, .9), (96, 1)], tag="mel8")
    M.play(line("A3:2 D4:2 | C4:2 G3:2 | Bb3:1 C4:1 D4:2 | C4:1.5 A3:.5 F3:2 | D4:2 Bb3:2 | A3:1 D4:1 F4:2 | G4:1.5 F4:.5 Eb4:2 | E4:2 A3:2", 32) + line("F4:2 D4:2 | D4:3 F4:1 | C4:2 A3:2 | E4:2 G4:2 | F4:2 A4:2 | Bb4:2 F4:2 | D4:2 G4:2 | E4:2 C#4:2", 96), "horn", .14, .35, 4, .25, .5, [(32, .6), (56, .85), (64, .5), (96, .9), (128, .95)], tag="ctr")
    M.play(line(md, 96, -12), "bone", .11, .1, 3, .3, .45, None, tag="mel")
    M.play([(96 + 4 * i, 3.6, near(chord(c)[0], 38), 1) for i, c in enumerate(D)] + [(88, 3.8, 45, .6), (92, 3.8, 45, .95)], "bone", .11, .25, 2, .2, .4, [(88, .4), (95.5, 1), (96, .9)], tag="low", swell=.3)
    M.play(line("G3:3 A3:1 | Bb3:2 D4:2 | C4:1.5 Bb3:.5 G3:2 | Eb3:4 | C4:3 D4:1 | Eb4:2 G4:2 | E4:1.5 F4:.5 E4:1 C#4:1 | A3:4", 64), "cello", .19, .15, 1, 0, .6, [(64, .6), (84, .9), (96, .7)], tag="solo")
    tv = voices(C, (70, 74)); [M.play([(64 + 4 * i, 4, v[k], 1) for i, v in enumerate(tv)], "violin", .10, -.4 + .5 * k, 4, .3, .6, [(64, .25), (80, .4), (95.5, .95), (96, .2)], trem=11.5, tag="tr%d" % k) for k in (0, 1)]
    dl = []
    for i, c in enumerate(C):
        v = vv[16 + i]; dl += [(64 + 4 * i + k / 4, .25, v[(0, 2, 1, 2, 0, 1, 2, 1)[k % 8]] + (12 if k % 8 == 5 else 0), (.85 if k in (0, 6, 12) else .5) * (.7 + .05 * i)) for k in range(16) if not (k % 8 == 7 and i < 6)]
    M.dulcimer(dl, .13, .35, .45, 1.4); M.dulcimer([(4 * i + t, .5, vv[i][2] + 12, .8) for i in range(8, 16) for t in (0, 1.5, 3)], .07, .5)
    for i in range(32):
        s = i // 8; full = s != 2; q = (.82, .92, .4, 1)[s]
        if full or i >= 22:
            for t, v in ((0, 1), (1.5, .85), (3, .9)): M.drum("low", 4 * i + t, q * v, .42, -.08)
            if s in (1, 3) and i % 2 == 0: M.drum("big", 4 * i, q, .42)
            for t, v in ((.75, .4), (1, .55), (2, .7), (2.5, .5), (3.5, .6)): M.drum("mid", 4 * i + t, q * v, .30, .22)
            for t, v in ((.5, .5), (1.25, .35), (2.25, .4), (2.75, .5), (3.75, .55)):
                if s != 0 or t in (.5, 2.75): M.drum("high", 4 * i + t, q * v, .20, -.4)
        else: M.drum("big", 4 * i, .55, .34); M.drum("rim", 4 * i + 3, .45, .10, .3)
        if i % 4 == 3: [M.drum(("high", "mid", "low")[k // 3 if k < 8 else 2], 4 * i + 2 + k / 4, q * (.55 + .05 * k), .30, .5 - k * .13) for k in range(8)]
        for k in range(16):
            if s == 2 or k % 2 == 0: M.tick(4 * i + k / 4, (1, .35, .6, .35)[k % 4], .040 if s == 2 else .026, .6 if k % 2 else -.6, k % 2)
        if s == 3: M.anvil(4 * i + 2, .8, .05, -.35, 1240)
        if s in (1, 3) or i >= 22: [M.shaker(4 * i + k / 4, (1, .4, .55, .75, .4, .5, 1, .4, .55, .4, .6, .4, 1, .4, .6, .45)[k], .075 if s != 1 else .055) for k in range(16)]
    [M.drum("mid", 88 + k / 4, .25 + .7 * k / 32, .30, .2 * (-1) ** k) for k in range(32)]; M.riser(88, 8, .06); M.bell(96, 62, 1, .09); M.drum("big", 96, 1, .55); M.drum("big", 32, 1, .4); return M.out(-8)


# ================================================================ style layer: lies sample-exact over combat() (same grid, chords and ring length): machine drums, driven bass, arpeggio
SAWK = np.arange(1, 97)
SAWT = table(np.array([SAWK ** -1.0 / (1 + (SAWK / (1.0 + 95 * q ** 2.2)) ** 4) for q in np.linspace(0, 1, 16)]))
def osc(f, n, b, det, r):
    """detuned soft saws; b = brightness curve. Harmonics are limited by the pitch, so nothing folds back"""
    b = np.minimum(b, np.clip((17000 / f - 1) / 95, 0, 1) ** (1 / 2.2)); t = np.arange(n) / SR; return sum(look(SAWT, f * d * t + r.random(), b) for d in det) / len(det)


def style():
    b = 20736; M = Mix(128 * b, b, "style"); H = COMBAT; n0 = M.n; bus = {k: Mix(M.n, b, "style") for k in ("bass", "arp", "stab")}; one = {}
    def shot(key, fn):
        if key not in one: one[key] = fn(rng("style", *key))
        return one[key]
    def lev(t): return float(np.interp(t, [0, 28, 32, 60, 64, 80, 95, 96, 128], [.86, .90, .96, 1, .74, .82, 1, 1, 1]))      # follows the shape of the combat piece
    # ---- drums
    kicks = []
    def kick(t, v=1.0):
        def f(r): n = N(.34); q = T(n); y = np.sin(PI2 * (49 * q + 155 * .016 * (1 - np.exp(-q / .016)))) * np.exp(-q / .095) * (1 - np.exp(-q / .0006)); return unit(clip(y + .35 * hp(wn(n, r), 2500) * dec(n, .0022, .0001) + .2 * bp(wn(n, r), 300, 2500) * dec(n, .006), 2.4)) * np.clip((n / SR - q) / .04, 0, 1)
        M.put(shot(("kick",), f), t, .52 * v * lev(t), 0, .03); kicks.append((t, v))
    def snare(t, v=1.0, i=0):
        def f(r):
            n = N(.42); y = modal(n, [186, 331, 402, 590], [.075, .05, .045, .03], [1, .7, .4, .3], drop=.5) + .9 * unit(bp(wn(n, r), 1100, 11000) * (dec(n, .055, .0004) + .25 * dec(n, .14, .001)))
            for k, d in enumerate((.0, .009, .019)): add(y, unit(bp(wn(N(.06), r), 900, 6000) * dec(N(.06), .012 + .012 * (k == 2), .0003)), d, .30)       # clap on top
            return unit(clip(unit(y), 1.8))
        x = shot(("snare", i % 3), f); M.put(x if v > .6 else lp(x, 1500 + 7000 * v, 1), t, .50 * v * lev(t), .04, .34)
    def hat(t, v, op=False):
        def f(r): n = N(.26 if op else .07); q = T(n); m = sum(np.sign(np.sin(PI2 * fq * q + r.uniform(0, 6))) for fq in (3170, 4310, 5630, 6890, 7930)); return unit(hp(unit(m) + .8 * unit(wn(n, r)), 6800) * dec(n, .070 if op else .014, .0004) * np.clip((n / SR - q) / .02, 0, 1))
        M.put(shot(("hat", op, int(round(t * 4)) % 5), f), t, .165 * v * lev(t), .45 if op else (-.6 if int(round(t * 4)) % 4 == 2 else -.2), .12)
    def tom(t, f0, v, p):
        M.put(shot(("tom", f0), lambda r: unit(clip(membrane(N(.34), r, f0, .11, .7, drop=.3), 1.8))), t, .34 * v, p, .22)
    def metal(t, v, p=-.4, i=0):
        M.put(shot(("metal", i % 3), lambda r: unit(hit(r, N(.55), modes(r, (410, 530, 690)[i % 3], 11000, 24, .085, .5, -.3), .22, 4, 4, .4, .4))), t, .24 * v, p * 1.4, .4)
    def crash(t, v): 
        for p in (-.7, .7): M.put(shot(("crash", p), lambda r: unit(hp(wn(N(2.4), r), 3200) * (dec(N(2.4), .5, .001) + .4 * dec(N(2.4), .05)) * np.linspace(1, 0, N(2.4)) + .35 * modal(N(2.4), np.exp(r.uniform(np.log(2500), np.log(12000), 40)), np.full(40, .4), r.uniform(-1, 1, 40)))), t, .13 * v, p, .5)
    def sweep(t, beats, v):
        n = N(beats * b / SR); L = n / SR
        for p in (-.6, .6): r = rng("style", "sweep", t, p); M.put(unit(tvn(n, r, lambda f, q: peakf(f, 350 * 24 ** np.clip(q / L, 0, 1), .7) * np.clip(q / L, 0, 1) ** 2.4)) * np.clip((L - T(n)) / .012, 0, 1), t, .15 * v, p, .4)
    for i in range(32):
        s = i // 8; o = 4 * i; last = i % 4 == 3
        if s == 0: K = [0, 1.5, 2.5] if i % 2 == 0 else [0, .75, 1.5, 2.5, 3.5]; S = [1, 3]; G = [1.75, 2.25] if i % 2 else [2.25]
        elif s == 1: K = [0, 1, 2, 3] + ([3.75] if i % 2 else []); S = [1, 3]; G = [1.75, 3.25]
        elif s == 2 and i < 22: K = [0, 1.5] if i % 2 == 0 else [0, .75, 1.5]; S = [2]; G = [3.25, 3.75] if i % 2 else [3.75]; 
        elif s == 2: K = [0, 1, 2, 3] if i == 22 else [0, .5, 1, 1.5, 2, 2.5]; S = []; G = []
        else: K = [0, .75, 1.5, 2.5] if i % 2 == 0 else [0, .75, 1.5, 2.25, 2.5, 3.5]; S = [1, 3]; G = [1.75, 2.25, 3.75]
        if last and s != 2: K = [k for k in K if k < 2.75]; S = [1]
        for k in K: kick(o + k, 1 if k in (0, 1.5) else .86)
        for k, q in enumerate(S): snare(o + q, 1, i + k)
        for q in G:
            if not (last and q >= 2): snare(o + q, .30, i)
        if last and s != 2:                                      # fill over the last five quarters of a beat pair
            for k in range(6): (tom(o + 2.5 + k / 4, (190, 150, 118, 92)[min(k, 3)], .7 + .06 * k, .5 - .2 * k) if (i // 4) % 2 == 0 else snare(o + 2.5 + k / 4, .45 + .1 * k, k))
            metal(o + 3.75, 1, .3, i // 4)
        if s == 2 and i >= 22: [snare(88 + 4 * (i - 22) + k / 4, .22 + .7 * ((i - 22) * 16 + k) / 32, k) for k in range(16) if i == 23 or k % 2 == 0]
        for k in range(16):
            if s == 2 and i < 22 and k % 2: continue
            hat(o + k / 4, (.75, .38, .95, .45)[k % 4])
        if s in (1, 3): [hat(o + k + .5, .95, True) for k in range(4)]
        elif i % 2: hat(o + 3.5, .9, True)
        if s == 3 or (s == 1 and i % 2): metal(o + 2, .55, -.45, i)
        if s == 0 and i % 4 == 1: metal(o + 2.75, .5, .45, i)
    for t, v in ((0, 1), (32, 1), (64, .7), (96, 1), (112, .7), (16, .5), (48, .6)): crash(t, v)
    for t, d, v in ((28, 4, .8), (60, 4, .6), (88, 8, 1.1), (124, 4, .9)): sweep(t, d, v)
    # ---- driven bass: gated sixteenths on the bass note of the chord and its octave (never clashes with a slash chord)
    def bassnote(m, beats, br, c=0):
        def f(r):
            f0 = float(hz(m)); n = int(beats * b * .94); q = T(n); e = (1 - np.exp(-q / .0015)) * (.72 + .28 * np.exp(-q / .05)) * np.clip((n / SR - q) / .012, 0, 1); br_ = br * (.38 + .62 * np.exp(-q / .085))
            y = osc(f0, n, br_, (.9945, 1, 1.0055), r) + .55 * np.sign(1e-9 + np.sin(PI2 * f0 * q)) * .5; y = unit(lp(y, 5200, 1)) * e; y2 = sg.resample_poly(np.r_[y, np.zeros(64)], 2, 1); y2 = np.tanh(3.6 * y2 + .35) - np.tanh(.35)      # asymmetric drive at twice the rate
            y = sg.resample_poly(y2, 1, 2)[:n]; y = unit(eq(y - np.mean(y), [(30, -16), (55, -3), (110, 0), (260, 0), (700, 5), (1600, 7), (3200, 4), (7000, -8), (14000, -28)])); return (hp(y, 280, 1) if c else .75 * y + .26 * np.sin(PI2 * f0 * q) * e) * np.clip((n / SR - q) / .006, 0, 1)
        return shot(("bass", m, beats, br, c), f)
    P = {0: [(0, .7, 0, 1), (.75, .25, 0, .7), (1.5, .7, 0, 1), (2.25, .25, 0, .65), (2.5, .5, 12, .8), (3, .5, 0, .95), (3.5, .25, 0, .7), (3.75, .25, 12, .75)],
         1: [(q + k, .25, 12 if (q, k) in ((1, .75), (3, .5)) else 0, (.8, .95, .8)[j]) for q in range(4) for j, k in enumerate((.25, .5, .75))],
         2: [(0, 1.4, 0, .9), (1.5, 1.0, 0, .75), (3, .25, 0, .6), (3.5, .25, 12, .55)],
         3: [(0, .25, 0, 1), (.25, .25, 0, .7), (.75, .25, 12, .85), (1, .25, 0, .75), (1.5, .5, 0, 1), (2, .25, 0, .7), (2.25, .25, 12, .8), (2.5, .5, 0, .9), (3, .25, 0, 1), (3.25, .25, 0, .7), (3.5, .25, 12, .85), (3.75, .25, 0, .75)]}
    for i, c in enumerate(H):
        s = i // 8; lo = near(chord(c)[0], 33); pat = P[s] if i < 22 or i > 23 else [(k / 4, .25, 0, .55 + .4 * ((i - 22) * 16 + k) / 32) for k in range(16)]
        for t, d, q, v in pat: br = round((.54, .62, .44, .70)[s] + (.05 if t in (0, 1.5, 3) else 0), 2); [bus["bass"].put(bassnote(lo + q, d, br, c), 4 * i + t, g * v * lev(4 * i + t), p, .05) for c, g, p in ((0, .36, 0), (1, .20, -.85), (2, .20, .85))]
    # ---- arpeggio: chord tones over two octaves, accents on 3+3+2, answered by a dotted echo on the other side
    vv = voices(H, (62, 66, 69)); A16 = (0, 2, 4, 1, 3, 5, 2, 4, 3, 1, 2, 0, 3, 1, 4, 2)
    def pl(m, br):
        def f(r): n = N(.34); q = T(n); f0 = float(hz(m)); y = osc(f0, n, br * (.22 + .78 * np.exp(-q / .055)), (.9965, 1.0035), r) + .25 * np.sin(PI2 * f0 * 2 * q + 1.6 * np.exp(-q / .04) * np.sin(PI2 * f0 * 3 * q)); return unit(clip(unit(y), 1.3) * np.exp(-q / .095) * (1 - np.exp(-q / .0012)) * np.clip((n / SR - q) / .03, 0, 1))
        return shot(("pl", m, br), f)
    for i, v in enumerate(vv):
        L = list(v) + [m + 12 for m in v]; s = i // 8
        for k in range(16):
            t = 4 * i + k / 4; ac = k in (0, 6, 12); br = round(float(np.interp(t, [0, 31, 32, 63, 64, 95, 96, 128], [.36, .50, .48, .60, .34, .74, .62, .70])) + .08 * ac, 1 if s != 2 else 2); m = L[A16[(k + 3 * (i % 2)) % 16]] + (12 if s == 3 and k % 8 == 5 else 0)
            g = (1.0 if ac else .62) * (.40, .37, .50, .39)[s]; p = -.80 if k % 2 else .62; x = pl(int(m), br); bus["arp"].put(x, t, g, p, .22); bus["arp"].put(x, t + .75, g * .36, -p, .3); bus["arp"].put(x, t + 1.5, g * .15, p, .35)
    # ---- chord stabs on the accents
    def chd(v, beats, br):
        def f(r): n = int(beats * b); q = T(n); y = sum(osc(float(hz(m)), n, br * (.35 + .65 * np.exp(-q / .11)), (.991, .9965, 1.003, 1.0085), r) for m in v); return unit(clip(unit(y), 1.7) * (1 - np.exp(-q / .002)) * (.55 + .45 * np.exp(-q / .09)) * np.clip((n / SR - q) / .03, 0, 1))
        return [shot(("chd", v, beats, br, c), f) for c in (0, 1)]
    for i, v in enumerate(vv):
        s = i // 8; w = tuple(int(m) for m in v) + (int(v[0]) + 12,)
        for t, d, g in ([(0, .6, 1), (1.5, .6, .9), (3, .45, .95)] if s == 3 else [(0, .5, .8), (1.5, .5, .7)] if s == 1 and i % 2 == 0 else [(2.5, .4, .55)] if s == 0 and i % 2 else []):
            for x, p in zip(chd(w, d, .5 if s == 3 else .4), (-.75, .75)): bus["stab"].put(x, 4 * i + t, .27 * g, p, .3)
    # ---- the kick opens a gap for itself
    gap = np.zeros(n0); m = N(.24); q = T(m); sh = np.clip(q / .002, 0, 1) * np.where(q < .05, 1, np.exp(-(q - .05) / .055))
    for t, v in kicks: z = np.zeros(n0); s0 = int(round(t * b)); idx = (s0 + np.arange(m)) % n0; gap[idx] = np.maximum(gap[idx], sh * v)
    for k, d in (("bass", .85), ("arp", .42), ("stab", .60)): M.dry += bus[k].dry * (1 - d * gap); M.wet += bus[k].wet * (1 - .5 * d * gap)
    x = M.dry + croom(M.wet, "hall", -9, 0.0); x = ceq(x, [(28, -20), (42, -6), (62, -2), (100, 0), (210, -1.5), (450, 0), (1200, 1), (3500, 2.5), (8000, 4), (13000, 3), (19000, -3)]); x = x / np.percentile(np.abs(x), 99.9) * .95
    lv = np.sqrt(smooth(np.mean(x ** 2, 0), SR * .2, "wrap") + 1e-9); x = x * (lv / np.percentile(lv, 90) + .08) ** -.12; return clip(limit(x, .80, 3.0), .8)


# ================================================================ boss: 5/4 (3+2), 120 bpm, phrygian steam hammer, 60 s
def boss():
    b = 24000; M = Mix(120 * b, b, "boss"); A = "D5 D5 Eb/D D5 Cm/D Eb/D Ab/D A".split(); B = "Gm Gm Ab Ab Bbm Bbm A A7".split(); C = "Dm Eb Dm Ab Gm Eb A A7".split(); H = A + B + C
    dy = [(0, .72), (20, .82), (35, .97), (39.7, .95), (40, .36), (60, .52), (78, .95), (80, 1), (119.5, 1), (120, .72)]
    def ost(i, c): ro = near(chord(c)[0], 38); hi = 8 <= i < 16; p = [0, 0, 1, 0, 7, 0, 0, 1, 7, 6]; return [(k / 2, .46, ro + q, 1 if k in (0, 3, 6) else .6) for k, q in enumerate(p) if not (hi and k in (1, 5))]
    M.play(seqnotes(H, 5, ost), "cello", .19, .3, 4, .3, .22, dy, short=.12, tag="o"); M.play([(t, d, m + 12, v) for t, d, m, v in seqnotes(H, 5, ost) if t >= 20], "viola", .12, -.2, 3, .3, .25, dy, short=.09, tag="o")
    M.play(seqnotes(H, 5, lambda i, c: [(0, 2.9, near(chord(c)[0], 26), 1), (3, 1.9, near(chord(c)[0], 26), .85)]), "bass", .18, 0, 3, .2, .2, dy)
    lo = "D3:1.5 Eb3:.5 D3:1 A2:2 | D3:1.5 Eb3:.5 F#3:1 Eb3:2 | G3:1.5 F#3:.5 Eb3:1 D3:2 | D3:3 r:2 | C3:1.5 D3:.5 Eb3:1 G3:2 | Bb3:1.5 Ab3:.5 G3:1 Eb3:2 | Ab3:1.5 G3:.5 Eb3:1 C3:2 | C#3:3 E3:2"
    M.play(line(lo), "bone", .19, .15, 4, .35, .4, [(0, .75), (20, .7), (35, 1), (40, .7)], tag="lo"); M.play(line(lo, tr=-12), "bone", .10, -.1, 2, .2, .35, [(0, .7), (35, .95), (40, .7)], tag="lo8"); M.play(line(lo, 1.0, 12)[12:], "horn", .10, -.4, 3, .2, .55, [(0, .5), (35, .9), (41, .6)], tag="canon")
    M.play(line("D5:3 Eb5:2 | D5:1.5 C5:.5 Bb4:1 G4:2 | Eb5:3 F5:2 | Eb5:1.5 C5:.5 Ab4:1 C5:2 | F5:3 Gb5:2 | F5:1.5 Eb5:.5 Db5:1 Bb4:2 | E5:3 G5:2 | C#5:3 A4:2", 40), "violin", .19, -.35, 6, .35, .5, [(40, .42), (60, .62), (78, 1)], tag="b")
    M.play(line("Bb3:3 D4:2 | G3:2 Bb3:3 | C4:3 Ab3:2 | Eb4:2 C4:3 | Db4:3 Bb3:2 | F3:2 Db4:3 | C#4:3 E4:2 | G3:2 E3:3", 40), "horn", .15, .35, 4, .25, .5, [(40, .35), (60, .6), (78, .95)], tag="b")
    vi = "D5:1.5 Eb5:.5 D5:1 A5:2 | G5:1.5 F5:.5 Eb5:1 Bb4:2 | D5:1.5 Eb5:.5 F5:1 A5:2 | C6:1.5 Bb5:.5 Ab5:1 Eb5:2 | D6:1.5 C6:.5 Bb5:1 G5:2 | Bb5:1.5 Ab5:.5 G5:1 Eb5:2 | E5:1.5 F5:.5 G5:1 Bb5:2 | A5:3 C#5:2"
    M.play(line(vi, 80), "violin", .19, -.35, 6, .35, .42, None, tag="c"); M.play(line(vi, 80, -12), "violin", .12, -.15, 4, .3, .42, None, tag="c8"); M.play([(t + 1, d, m, v) for t, d, m, v in line(vi, 80, -12) if t < 118.5], "horn", .13, .4, 4, .25, .5, None, tag="c")
    M.play(line("D3:3 A2:2 | Eb3:3 Bb2:2 | D3:3 F3:2 | Ab2:3 Eb3:2 | G2:3 D3:2 | Eb3:3 G3:2 | A2:3 E3:2 | A2:5", 80), "bone", .17, .1, 4, .35, .4, [(80, .9), (120, 1)], tag="c", swell=.3)
    pv = voices(H, (62, 67, 74)); [M.play([(5 * i, 5, v[k], 1) for i, v in enumerate(pv) if i < 16], ("viola", "violin", "violin")[k], .09, -.5 + .5 * k, 3, .3, .6, [(0, .2), (20, .35), (39, .7), (40, .3), (60, .5), (79, .95), (80, .3)], trem=12.5, tag="t%d" % k) for k in range(3)]
    for i in range(24):
        s = i // 8; q = (.85, .38 if i < 12 else .6, 1)[s]; M.drum("big", 5 * i, q, .55)
        if s != 1 or i >= 12: M.drum("big", 5 * i + 3, q * .85, .48); M.anvil(5 * i + (0 if s != 1 else 3), q, .10, -.3, 760); M.anvil(5 * i + 3, q * .7, .06, .35, 1010)
        for t, v in ((1.5, .6), (2, .75), (4, .7), (4.5, .6)): M.drum("low", 5 * i + t, q * v, .40, -.15)
        for t, v in ((.5, .4), (1, .45), (2.5, .55), (3.5, .5), (3.75, .4), (4.75, .5)):
            if s != 1 or t in (1, 3.5): M.drum("mid", 5 * i + t, q * v, .28, .3)
        if s == 2: [M.drum("high", 5 * i + k / 4, .3 + .25 * (k % 3 == 0), .17, -.45) for k in range(20)]
        if i % 4 == 3: [M.drum(("mid", "low")[k // 5], 5 * i + 2.5 + k / 4, q * (.5 + .05 * k), .34, .4 - .09 * k) for k in range(10)]
        if s != 1: [M.shaker(5 * i + k / 2, (1, .5, .6, .8, .5, .7, 1, .5, .8, .6)[k], .06) for k in range(10)]
        for k in range(10): M.tick(5 * i + k / 2, (1, .5)[k % 2], .040, .5 if k % 2 else -.5, 2 if k % 5 == 0 else k % 2)
    for t in (15, 38, 55, 78): M.riser(t, 2 if t in (38, 78) else 5, .045, 3800)
    M.bell(0, 50, 1, .10); M.bell(80, 50, 1, .12); M.bell(40, 55, .8, .08); return M.out(-8)


# ================================================================ victory: 4/4, 96 bpm, D major, 40 s + ring out
def victory():
    b = 30000; M = Mix(64 * b + N(6.5), b, "victory"); H = "D A/C# Bm G D/F# G Em7 A Bb C D/F# G Em7 A7 D D".split(); dy = [(0, .55), (14, .7), (28, .7), (32, .9), (44, 1), (52, .85), (56, .95), (62, 1), (64, .85), (66, .5), (69, .05)]; end = 5.0
    def ext(L): t, d, m, v = L[-1]; return L[:-1] + [(t, d + end, m, v)]
    vo = voices(H, (57, 62, 66)); [M.play(ext([(4 * i, 4, v[k], 1) for i, v in enumerate(vo)]), ("cello", "viola", "viola")[k], .12, -.3 + .35 * k, 3, .4, .45, dy, tag="p%d" % k) for k in range(3)]
    M.play(ext(seqnotes(H, 4, lambda i, c: [(0, 1.9, near(chord(c)[0], 33), 1), (2, 1.9, near(chord(c)[0], 33), .8)] if i < 15 else [(0, 4, 38, 1)])), "bass", .15, 0, 3, .2, .25, dy)
    me = "D5:1.5 E5:.5 F#5:2 | A5:1.5 F#5:.5 E5:2 | D5:1 F#5:1 B5:2 | A5:.5 B5:.5 G5:1 D5:2 | F#5:1.5 G5:.5 A5:2 | B5:1.5 A5:.5 G5:2 | G5:1.5 F#5:.5 E5:1 B5:1 | A5:3 A5:.5 C6:.5 | D6:1.5 C6:.5 Bb5:2 | E6:1.5 D6:.5 C6:2 | D6:1 A5:1 F#5:2 | G5:1 B5:1 D6:2 | B5:1.5 A5:.5 G5:1 E5:1 | A5:2 G5:1 E5:1 | D5:1.5 E5:.5 F#5:1 A5:1 | D6:4"
    M.play(ext(line(me))[4 if 0 else 0:], "violin", .19, -.35, 6, .35, .42, [(0, .5), (16, .75), (32, .95), (63.5, 1), (66, .5), (69, .04)], tag="m"); M.play(ext(line(me, 0, -12)), "horn", .12, .15, 3, .25, .5, [(0, .75), (16, .5), (31, .5), (32, .9), (63.5, 1), (66, .5), (69, .04)], tag="m"); M.play(line(me)[9:22], "whistle", .10, .2, 1, 0, .6, None, tag="m")
    M.play(ext(line("F#4:2 D4:2 | E4:3 C#4:1 | D4:2 F#4:2 | B3:2 G4:2 | A4:2 D4:2 | D4:3 B3:1 | G4:2 E4:2 | E4:1 F#4:1 G4:1 A4:1 | F4:2 D4:2 | G4:2 E4:2 | A4:3 F#4:1 | D4:2 B4:2 | G4:2 E4:2 | C#4:2 E4:2 | F#4:2 D4:2 | F#4:4")), "horn", .13, .4, 4, .25, .5, [(0, .5), (30, .8), (32, .9), (63.5, 1), (66, .5), (69, .04)], tag="c")
    M.play(ext([(4 * i, 4, near(chord(c)[0], 38), 1) for i, c in enumerate(H) if i >= 7]), "bone", .13, .15, 3, .3, .45, [(28, .4), (32, .85), (63.5, 1), (66, .5), (69, .04)], tag="l", swell=.3); M.play(ext([(4 * i, 4, near(chord(c)[2][2], 45), 1) for i, c in enumerate(H) if i >= 7]), "bone", .08, .3, 2, .3, .45, [(28, .4), (32, .8), (63.5, 1), (66, .5), (69, .04)], tag="l5", swell=.3)
    M.dulcimer([(4 * i + k / 2, .5, (vo[i] + (vo[i][0] + 12, vo[i][1] + 12))[(0, 1, 2, 3, 4, 3, 2, 1)[k]], (.85 if k in (0, 4) else .6)) for i in range(15) for k in range(8)] + [(60 + k * .125, 1, m, .8) for k, m in enumerate((50, 57, 62, 66, 69, 74, 78, 81))], .12, .3)
    for i in range(16):
        q = .55 if i < 4 else .7 if i < 8 else .95
        if i == 15: M.drum("big", 60, 1, .55); M.drum("low", 60, 1, .4); continue
        M.drum("low", 4 * i, q, .40); M.drum("low", 4 * i + 2.5, q * .7, .34, -.1); M.drum("mid", 4 * i + 1, q * .5, .24, .2); M.drum("mid", 4 * i + 3, q * .75, .28, .2)
        if i >= 4: [M.drum("high", 4 * i + t, q * .5, .17, -.35) for t in (1.5, 2, 3.5, 3.75)]
        if i % 4 == 3 or i == 14: [M.drum(("mid", "low")[k // 4], 4 * i + 2 + k / 4, q * (.5 + .06 * k), .32, .3 - .08 * k) for k in range(8)]
        if i < 8: [M.tick(4 * i + k / 2, (1, .5)[k % 2], .03, .5 if k % 2 else -.5, k % 2) for k in range(8)]
        if i >= 8: M.drum("big", 4 * i, q * .9, .42); [M.shaker(4 * i + k / 2, (1, .5)[k % 2], .05) for k in range(8)]
    for t, m, v in ((0, 62, .7), (32, 58, 1), (36, 60, .9), (40, 66, .8), (56, 62, 1), (58, 69, .8), (60, 62, 1), (60, 74, .7), (62, 69, .5)): M.bell(t, m, v, .10, .2 if m > 62 else -.2)
    M.riser(28, 4, .05); M.riser(58, 2, .04); x = M.out(-6); f = N(1.6); x[:, -f:] *= .5 + .5 * np.cos(np.pi * np.arange(f) / f); return x


def render(k): return {"M_Hub_Loop": hub, "M_Combat_Loop": combat, "M_Boss_Loop": boss, "M_Victory": victory, "M_Style_Loop": style}[k]()
