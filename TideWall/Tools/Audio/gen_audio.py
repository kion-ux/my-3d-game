#!/usr/bin/env python3
"""TIDEWALL sound generator. All sounds are synthesised here (no samples), deterministic.
  python gen_audio.py                 everything (about 5 min on 2 cores, TW_THREADS=n workers)
  python gen_audio.py S_P9 S_Step     only names starting with these prefixes
  python gen_audio.py --index         rewrite audio.json from the files on disk
Output: SourceAssets/Audio/<Name>.wav (48 kHz, 16 bit) + audio.json"""
import json, os, sys, time
for k in ("OMP_NUM_THREADS", "OPENBLAS_NUM_THREADS"): os.environ.setdefault(k, "1")
import numpy as np
from scipy import signal as sg
from scipy.io import wavfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from twdsp import *

OUT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../SourceAssets/Audio"))
REG = {}


# loudness goals (loudest 400 ms, LUFS) for one-shots, first match wins; None = leave as synthesised
GOAL = [(k, float(v)) for k, v in (q.split() for q in """S_P9_Fire -14.5;S_C57_Fire -14.5;S_S12_Fire -12.5;S_R44_Fire -13;S_Tail_City -20;S_Casing -25;S_Hull -27;S_Dry -27;S_Selector -30;S_Hammer -27;S_Knife_Swing -25;S_Knife -23;S_Grab -26;S_Draw -25
S_Holster -26;S_Grenade_Pin -25;S_Explosion -11;S_Mag -23;S_Slide -23;S_Bolt_ -18;S_Bolt -22.5;S_Pump -21.5;S_Shell -25;S_Cyl -24;S_Round -27;S_Eject -24;S_Hook_Miss -23;S_Hook_Release -25;S_Hook -19;S_Rope -26;S_Yank -23
S_Step_Metal -25;S_Step_Water -24;S_Step -26;S_Land_Hard -20;S_Land -24;S_Jump -26;S_WallRun -24;S_Mantle -24;S_Imp_Plaster -23;S_Imp -21.5;S_Whiz -23;S_Drone_Alert -17;S_Charge -20;S_Sentinel_Step -20;S_Crawler_Leap -20;S_Enemy_Hit -21
S_Enemy_Weak -18.5;S_Enemy_Death -15;S_Boss_Step -14.5;S_Boss_Steam -16;S_Lift_Stop -19;S_Lever -22;S_Target -20;S_UI_Hover -34;S_UI_Click -27;S_UI_Fail -24;S_Hurt -20;S_Low -23
S_Dash -21;S_AirJump -23;S_Focus_In -19;S_Focus_Out -21;S_Dodge -20;S_Deflect -17;S_Kick -14.5;S_Trick -20;S_Rank_SS -13;S_Rank_S -14.5;S_H5_Fire -16;S_H5_Lock -28;S_L8_Charge -19;S_L8_Fire -10.5;S_CellIn -21.5;S_CellOut -22.5
S_T1_Draw -21;S_T1_Swing -22.5;S_T1_Hit -17.5;S_T1_Wave -16;S_V4_Arm -22;S_V4_Implode -11""".replace("\n", ";").split(";"))]


def snd(name, cls, peak=-7.0, var=1, loop=False, stereo=False, tail=.12):
    def deco(fn): REG[name] = dict(name=name, fn=fn, cls=cls, peak=peak, var=var, loop=loop, stereo=stereo, tail=tail); return fn
    return deco


def files_of(name): m = REG[name]; return [name] if m["var"] == 1 else [f"{name}_{i+1}" for i in range(m["var"])]


def finish(x, m):
    x = np.atleast_2d(np.asarray(x, float)); n = x.shape[1]
    if m["loop"]:
        X = np.fft.rfft(x); f = np.fft.rfftfreq(n, 1 / SR); X *= 1 / (1 + (18 / np.maximum(f, 1e-6)) ** 4); X[:, 0] = 0; x = np.fft.irfft(X, n)
    else:
        x = sg.sosfilt(sg.butter(2, 24, "high", fs=SR, output="sos"), x)
        e = maximum_filter1d(np.max(np.abs(x), 0), 480); k = np.nonzero(e > np.max(e) * dB(-60))[0]
        n = min(n, k[-1] + N(.02)); x = x[:, :n].copy()
        a = N(.001); x[:, :a] *= .5 - .5 * np.cos(np.pi * np.arange(a) / a)
        b = max(N(.003), int(n * m["tail"])); x[:, n - b:] *= .5 + .5 * np.cos(np.pi * np.arange(b) / b)
        x[:, -1] = 0
        for k, v in GOAL:
            if (m["name"] + "_").startswith(k): x = loud(x, v, m["peak"], 14.0 if "_Imp" in k else 10.0, m["name"].endswith("_Fire")); break
        w = np.sin(np.pi * np.arange(n) / n) ** 2; x = x - w * (np.sum(x, 1, keepdims=True) / np.sum(w))       # limiter asymmetry: no DC
    return x / np.max(np.abs(x)) * dB(m["peak"])


def render(name, i=0):
    m = REG[name]; r = rng(name, i); x = finish(m["fn"](r, i), m); assert x.shape[0] == (2 if m["stereo"] else 1), (name, x.shape)
    assert np.all(np.isfinite(x)), name
    d = np.round(x * 32767).astype(np.int16)
    os.makedirs(OUT, exist_ok=True); fn = files_of(name)[i]; p = os.path.join(OUT, fn + ".wav")
    wavfile.write(p + ".tmp", SR, d.T if d.shape[0] == 2 else d[0]); os.replace(p + ".tmp", p); return fn


def write_index():
    J = {}
    for k, m in REG.items():
        fs = files_of(k); L = []
        for f in fs:
            p = os.path.join(OUT, f + ".wav")
            if not os.path.exists(p): print("missing", f); continue
            sr, d = wavfile.read(p, mmap=True); L.append(round(len(d) / sr, 3))
        if L: J[k] = {"loop": m["loop"], "stereo": m["stereo"], "seconds": max(L), "class": m["cls"], "variants": m["var"], "files": fs}
    with open(os.path.join(OUT, "audio.json"), "w") as h: json.dump(J, h, indent=1)
    return J


# ===================================================================== GUNS
def blast(r, n, Tp, hi, mid, lo, thump, f0, tt, crack=0.0, rise=.00018, s0=.0012):
    """muzzle blast: Friedlander shock + ground/body reflections + turbulent gas in three bands + chest thump"""
    x = np.zeros(n); t = T(n); m = N(Tp * .009); u = np.arange(m) / (Tp * SR / 1000); w = (1 - u) * np.exp(-1.15 * u)
    add(x, w, s0, 2.6)
    if crack:                                                    # supersonic N wave a little before the muzzle blast
        k = N(.00022); nw = np.linspace(1, -1, k); add(x, nw, s0 - .0009, crack * 2.2)
    for ms, g, fc in ((r.uniform(.5, .9), .45, 9000), (r.uniform(2.1, 3.0), .5, 5000), (r.uniform(3.6, 5.2), -.3, 3500), (r.uniform(6, 9), .28, 2600), (r.uniform(11, 15), .2, 1800)):
        add(x, lp(np.r_[w, np.zeros(200)], fc, 1), s0 + ms / 1000, g * 1.7)
    def gas(a, b, tau, rate):
        z = bp(wn(n, r), a, b); e = (1 - np.exp(-t / rise)) * (.75 * np.exp(-t / tau) + .25 * np.exp(-t / (tau * 3.2)))
        return z / rms(z) * e * np.clip(1 + .55 * lfo(n, r, rate), .1, 3)
    g = hi[0] * gas(2600, 15000, hi[1], 700) + mid[0] * gas(420, 3000, mid[1], 320) + lo[0] * gas(70, 460, lo[1], 90)
    add(x, g, s0)
    ph = PI2 * (f0 * t + f0 * 1.1 * .016 * (1 - np.exp(-t / .016)))
    add(x, np.sin(ph) * (1 - np.exp(-t / .0016)) * np.exp(-t / tt), s0 + .0004, thump)
    return x


def clack(r, n, f0=900, fmax=11000, k=16, tau=.02, thunk=(260, .014, .7), ms=.25, micro=4, spread=3.0, click=.35, bright=-.45):
    """machined metal parts meeting: plate modes + dull frame thunk + micro bounces"""
    md = modes(r, f0, fmax, int(k * 1.7), tau, .4, bright); lo = md[0] < f0 * 1.5; md[1][lo] *= .55; md[2][lo] *= .5; md[1][:] = np.minimum(md[1], tau)
    x = hit(r, n, md, ms, micro, spread, .4, click)
    if thunk[2]:
        md = modes(r, thunk[0], thunk[0] * 5, 5, thunk[1], .5, -.8); x = x + thunk[2] * hit(r, n, md, 1.4, 2, spread, .1, 0)
    return x


def slide(r, n, t0, t1, amp=1.0, f=(1800, 8000), peak=.5):
    """steel on steel travel, with rail rattle"""
    t = T(n); u = np.clip((t - t0) / (t1 - t0), 0, 1); v = np.where((u > 0) & (u < 1), np.sin(np.pi * u ** (np.log(.5) / np.log(peak))), 0)
    return amp * unit(scrape(n, r, v, modes(r, f[0] * .7, f[1] * 1.3, 14, .006, .3, -.2), 2600, f))


def gun(r, i, n, tail_db, mech=(), drive=1.6, space="street", **b):
    x = blast(r, n, **b); x = clip(unit(x) * 1.25, drive)
    y = np.zeros(n); wet = sg.fftconvolve(lp(x, 7500, 1), IR(space))[:n]; y += x + dB(tail_db) * wet / .4
    for t0, g, f0, th in mech:
        add(y, clack(r, N(.14), f0 * r.uniform(.95, 1.06), 10500, 18, .016, (th, .013, .8)), t0 * r.uniform(.94, 1.07), g)
    return y


@snd("S_P9_Fire", "gun", -1, 3, tail=.3)
def _(r, i): return gun(r, i, N(1.25), -9, [(.021, .075, 1250, 420), (.058, .06, 1500, 500)], 1.9, Tp=.42 * r.uniform(.93, 1.08), hi=(.46, .0085), mid=(.42, .019), lo=(.24, .034), thump=.62, f0=112 * r.uniform(.95, 1.05), tt=.042)
@snd("S_C57_Fire", "gun", -1, 3, tail=.3)
def _(r, i): return gun(r, i, N(1.35), -8, [(.014, .06, 1700, 520), (.043, .05, 1900, 600)], 2.3, Tp=.34 * r.uniform(.93, 1.08), hi=(.52, .0095), mid=(.42, .020), lo=(.20, .030), thump=.5, f0=128 * r.uniform(.95, 1.05), tt=.034, crack=.8)
@snd("S_S12_Fire", "gun", -1, 2, tail=.3)
def _(r, i): return gun(r, i, N(1.75), -6, [], 2.6, Tp=1.05 * r.uniform(.95, 1.06), hi=(.46, .014), mid=(.62, .034), lo=(.36, .070), thump=.95, f0=76 * r.uniform(.96, 1.04), tt=.085)
@snd("S_R44_Fire", "gun", -1, 2, tail=.3)
def _(r, i): return gun(r, i, N(1.7), -6.5, [], 2.5, Tp=.72 * r.uniform(.95, 1.06), hi=(.52, .012), mid=(.56, .028), lo=(.30, .052), thump=.8, f0=92 * r.uniform(.96, 1.04), tt=.064, crack=.6)


@snd("S_Tail_City", "gun", -7, tail=.35)
def _(r, i):
    n = N(3.0); src = blast(r, N(.25), .8, (.2, .01), (.4, .03), (.5, .06), .6, 95, .05); y = np.zeros(n)
    for ms, g, fc, sm in ((38, -4, 3600, 8), (74, -3, 3000, 14), (118, -5, 2600, 18), (190, -6, 2100, 26), (305, -7, 1700, 34), (455, -11, 1400, 48), (690, -13, 1100, 70), (1040, -12, 850, 110), (1530, -19, 650, 150)):
        m = N(sm * 5 / 1000); d = wn(m, r) * np.exp(-T(m) / (sm / 1000)) * np.clip(T(m) / (sm / 4000), 0, 1); d /= np.sqrt(np.sum(d * d))
        add(y, lp(sg.fftconvolve(src, d), fc, 2), ms / 1000, dB(g))
    y += 1.1 * sg.fftconvolve(lp(src, 2600, 1), IR("basin"))[:n]
    return y * np.clip(T(n) / .012, 0, 1)


def seq(n, *ev):
    x = np.zeros(n)
    for t, g, y in ev: add(x, y, t, g)
    return x


def mech(r, x, wet=-5): return room(x, "close", wet, .18)


@snd("S_Dry", "gun", -9)
def _(r, i): return mech(r, seq(N(.16), (0, 1, clack(r, N(.12), 1900, 11000, 14, .009, (520, .009, .6), .15, 3, 1.2)), (.011, .3, clack(r, N(.1), 3000, 12000, 10, .012, (0, 0, 0), .12, 2, 1))))
@snd("S_Hammer", "gun", -9)
def _(r, i): return mech(r, seq(N(.3), (0, .45, clack(r, N(.1), 2300, 11000, 12, .008, (700, .008, .3))), (.052, .55, clack(r, N(.1), 2700, 11000, 12, .008, (600, .008, .3))), (.098, 1, clack(r, N(.14), 1700, 11000, 16, .014, (480, .012, .6))), (0, .22, slide(r, N(.12), .004, .1, 1, (2500, 7000)))))
@snd("S_Selector", "gun", -10)
def _(r, i): return mech(r, seq(N(.12), (0, .3, slide(r, N(.03), .002, .022, 1, (3000, 9000))), (.02, 1, clack(r, N(.09), 2600, 12000, 12, .007, (800, .007, .5), .14, 2, .8))))
@snd("S_MagOut", "gun", -8)
def _(r, i):
    n = N(.42); return mech(r, seq(n, (0, .5, clack(r, N(.09), 2200, 10000, 12, .008, (600, .008, .4))), (.02, .7, slide(r, N(.25), .005, .2, 1, (900, 6000), .35)),
        (.05, .22, clack(r, N(.12), 1100, 8000, 14, .012)), (.19, .55, clack(r, N(.16), 700, 8000, 16, .018, (310, .02, .9), .5))))
@snd("S_MagIn", "gun", -7)
def _(r, i):
    n = N(.45); return mech(r, seq(n, (0, .35, clack(r, N(.1), 900, 7000, 12, .01, (380, .012, .6))), (.015, .55, slide(r, N(.2), .0, .125, 1, (1000, 6500), .7)),
        (.135, 1, clack(r, N(.2), 760, 10000, 20, .017, (215, .022, 1.3), .35, 5, 4)), (.149, .5, clack(r, N(.12), 2100, 11000, 12, .01, (0, 0, 0)))))
@snd("S_SlideBack", "gun", -8)
def _(r, i):
    n = N(.32); return mech(r, seq(n, (0, .25, clack(r, N(.08), 1700, 9000, 10, .008)), (0, .8, slide(r, N(.14), .0, .1, 1, (1500, 8500), .6)),
        (.098, 1, clack(r, N(.18), 1100, 10000, 18, .016, (360, .016, .9))), (.104, .16, spring(r, N(.2), 900, .05))))
@snd("S_SlideFwd", "gun", -7)
def _(r, i):
    n = N(.34); return mech(r, seq(n, (0, .4, clack(r, N(.09), 2000, 10000, 12, .008)), (.002, .6, slide(r, N(.07), .0, .042, 1, (1700, 9500), .8)),
        (.043, 1, clack(r, N(.2), 950, 11000, 22, .019, (290, .02, 1.2), .22, 5, 3)), (.05, .13, spring(r, N(.2), 1100, .06))))
@snd("S_BoltBack", "gun", -8)
def _(r, i):
    n = N(.36); return mech(r, seq(n, (0, .5, clack(r, N(.1), 1300, 9000, 12, .01, (450, .01, .6))), (.012, .75, slide(r, N(.14), .0, .115, 1, (1200, 7000), .5)),
        (.125, 1, clack(r, N(.18), 820, 9500, 20, .02, (270, .02, 1.1))), (.13, .18, spring(r, N(.22), 700, .06))))
@snd("S_BoltFwd", "gun", -7)
def _(r, i):
    n = N(.36); return mech(r, seq(n, (0, .5, slide(r, N(.07), .0, .05, 1, (1300, 8000), .85)), (.05, 1, clack(r, N(.22), 680, 11000, 24, .024, (225, .024, 1.4), .25, 6, 5)),
        (.071, .4, clack(r, N(.12), 1900, 11000, 12, .012, (0, 0, 0))), (.055, .12, spring(r, N(.22), 760, .07))))
@snd("S_PumpBack", "gun", -7)
def _(r, i):
    n = N(.4); return mech(r, seq(n, (0, .45, clack(r, N(.1), 1000, 7000, 12, .012, (300, .014, .9))), (.008, .9, slide(r, N(.17), .0, .13, 1, (700, 5200), .45)),
        (.132, 1, clack(r, N(.2), 560, 8500, 20, .022, (175, .03, 1.5), .5, 5, 5)), (.14, .3, resonate(dust(N(.16), r, 500 * dec(N(.16), .05)), modes(r, 800, 5000, 10, .012)) * 6)))
@snd("S_PumpFwd", "gun", -6)
def _(r, i):
    n = N(.42); return mech(r, seq(n, (0, .8, slide(r, N(.14), .0, .105, 1, (750, 5600), .6)), (.106, 1, clack(r, N(.22), 520, 10000, 24, .025, (160, .034, 1.7), .4, 6, 5)),
        (.121, .55, clack(r, N(.14), 1500, 10000, 14, .014, (420, .01, .4)))))
@snd("S_ShellIn", "gun", -8)
def _(r, i):
    n = N(.38); return mech(r, seq(n, (0, .5, clack(r, N(.12), 420, 4000, 12, .012, (190, .02, 1.2), .9)), (.02, .6, slide(r, N(.16), .0, .13, 1, (500, 3800), .6)),
        (.02, .13, spring(r, N(.22), 420, .06)), (.155, 1, clack(r, N(.16), 1500, 10000, 16, .012, (340, .014, .9)))))
@snd("S_CylOpen", "gun", -8)
def _(r, i):
    n = N(.5); y = seq(n, (0, .6, clack(r, N(.1), 1900, 10000, 12, .01)), (.035, .3, slide(r, N(.1), .0, .08, 1, (1800, 8000))), (.1, 1, clack(r, N(.24), 900, 9500, 20, .035, (330, .022, .9))))
    for k in range(7): add(y, clack(r, N(.05), 3000, 11000, 8, .006, (0, 0, 0), .12, 1, .5), .15 + .028 * k + .0035 * k * k, .22 * .84 ** k)
    return mech(r, y)
@snd("S_CylClose", "gun", -7)
def _(r, i): return mech(r, seq(N(.4), (0, .35, slide(r, N(.07), 0, .05, 1, (1500, 7000), .8)), (.05, 1, clack(r, N(.26), 780, 10000, 22, .032, (245, .026, 1.4), .3, 5, 4)), (.074, .45, clack(r, N(.12), 2500, 11000, 12, .011, (0, 0, 0)))))
@snd("S_RoundIn", "gun", -9)
def _(r, i): return mech(r, seq(N(.3), (0, .35, brass(r, N(.1), 3900, .02)), (.004, .5, slide(r, N(.09), 0, .065, 1, (2200, 8000), .6)), (.068, 1, clack(r, N(.14), 1700, 10500, 14, .013, (460, .013, .8))), (.07, .35, brass(r, N(.12), 4300, .022))))
@snd("S_Eject", "gun", -8)
def _(r, i):
    y = seq(N(.6), (0, .5, slide(r, N(.1), 0, .075, 1, (1200, 7000), .7)), (.07, 1, clack(r, N(.2), 1000, 9500, 18, .022, (300, .02, 1))), (.08, .12, spring(r, N(.25), 640, .07)))
    for k in range(6): add(y, brass(r, N(.2), r.uniform(3300, 5200), .05), .085 + r.uniform(0, .13), r.uniform(.12, .32))
    return mech(r, y)


def spring(r, n, f, tau):
    """coil spring: dispersive chirp-like dense modes with flutter"""
    k = np.arange(1, 15); return unit(modal(n, f * k ** 1.35 * r.uniform(.97, 1.03, 14), tau * k ** -.5 * r.uniform(.6, 1.4, 14), r.uniform(.3, 1, 14) / k ** .4, r.uniform(0, 6, 14)))


def brass(r, n, f, tau, ms=.09):
    """thin brass tube: split bending pairs"""
    q = np.array([1, 1.013, 1.52, 1.545, 1.93, 2.31, 2.34, 2.78]); k = f * q * r.uniform(.985, 1.015, 8)
    a = np.array([1, .8, .7, .5, .45, .4, .3, .22]) * r.uniform(.25, 1, 8); ta = tau * np.array([1, .9, .8, .75, .6, .5, .5, .4]) * r.uniform(.7, 1.3, 8)
    return hit(r, n, (k, ta, a), ms, 2, .5, .3, .25)


def bounces(r, n, f, tau, t0, gap, rest, count, floor, low=0.0):
    x = np.zeros(n); t = t0; g = 1.0
    for k in range(count):
        add(x, brass(r, min(N(tau * 7), n), f * r.uniform(.985, 1.02), tau * r.uniform(.6, 1.1)), t, g * r.uniform(.75, 1.1))
        add(x, bp(wn(N(.012), r), *floor) * dec(N(.012), .0022, .0002), t, .35 * g)
        if low: add(x, hit(r, N(.06), modes(r, low, low * 6, 6, .013, .5, -.6), .8, 2, 2, .1, 0), t, .9 * g)
        t += gap * r.uniform(.8, 1.15); gap *= rest; g *= rest * r.uniform(.8, 1.1)
        if gap < .012: break
    m = N(.22); e = dust(m, r, 260 * np.linspace(1, 0, m) ** 1.5, 2); ro = resonate(e, (f * np.array([1, 1.5, 1.95, 2.3]), np.full(4, tau * .35), np.array([1, .7, .5, .3])))
    add(x, unit(ro), t, .10); return x


@snd("S_Casing", "gun", -10, 4)
def _(r, i): return room(bounces(r, N(.95), [4350, 3650, 5100, 3950][i], [.075, .095, .06, .085][i], .001, [.19, .16, .23, .13][i], [.6, .66, .55, .7][i], 9, (2500, 11000)), "close", -8, .1)
@snd("S_Hull", "gun", -10, 2)
def _(r, i): return room(bounces(r, N(.8), [2300, 2050][i], .014, .001, [.17, .21][i], .55, 7, (900, 6000), [330, 280][i]), "close", -7, .1)


def cloth(r, n, env, lo=500, hi=5200, rate=38):
    """leather and canvas: band noise with fibre crackle, irregular amplitude"""
    a = np.clip(.5 + .9 * lfo(n, r, rate), 0, 3) * env
    return unit(eq(wn(n, r), [(60, -30), (180, -8), (lo, 0), (1600, -3), (hi, -8), (14000, -26)]) * a) + .45 * unit(bp(dust(n, r, 1800 * env, 4), 1200, 9000) + 1e-9 * wn(n, r))


def skin(r, n, f=170, tau=.012, bright=.3):
    """palm contact"""
    return unit(hit(r, n, modes(r, f, f * 7, 6, tau, .5, -.9), 2.2, 2, 5, .12, 0)) + bright * unit(bp(wn(n, r), 700, 5000) * dec(n, .006, .0006))


@snd("S_Draw", "gun", -9)
def _(r, i): n = N(.42); return mech(r, seq(n, (0, .5, skin(r, N(.1), 210)), (.015, .9, cloth(r, N(.26), bump(N(.26), .1, .05), 700, 6500)), (.05, .3, slide(r, N(.2), .0, .16, 1, (2200, 8000), .4)), (.2, .5, clack(r, N(.12), 1500, 9000, 14, .013, (400, .014, .8)))))
@snd("S_Holster", "gun", -9)
def _(r, i): n = N(.45); return mech(r, seq(n, (0, .8, cloth(r, N(.28), bump(N(.28), .12, .055), 450, 4800)), (.03, .22, slide(r, N(.2), .0, .15, 1, (1500, 6000), .6)), (.19, 1, skin(r, N(.12), 140, .018, .2)), (.2, .4, clack(r, N(.1), 1100, 7000, 12, .01, (300, .014, 1)))))
@snd("S_Grab", "gun", -9)
def _(r, i): n = N(.25); return mech(r, seq(n, (0, 1, skin(r, N(.12), 190, .014, .5)), (.012, .4, cloth(r, N(.12), bump(N(.12), .03, .02), 600, 5000)), (.018, .35, clack(r, N(.1), 1300, 8000, 12, .01, (380, .012, .8)))))


def whoosh(r, n, c, w, f0, f1, bw=.55, edge=0.0):
    """moving air: spectral peak follows the speed of the swing"""
    def mag(f, t):
        v = np.exp(-.5 * ((t - c) / np.where(t < c, w, w * .75)) ** 2); return v ** 1.6 * (peakf(f, f0 + (f1 - f0) * v, bw, 2.4) + edge * v * peakf(f, 6500, .5))
    return unit(tvn(n, r, mag, nfft=512, hop=128) * (1 + .25 * lfo(n, r, 60)))


@snd("S_Knife_Swing", "gun", -9, 2, tail=.25)
def _(r, i): n = N(.36); return whoosh(r, n, [.13, .15][i], [.036, .045][i], [420, 350][i], [2600, 2100][i], .6, .5) + .05 * modal(n, [5200, 7100], [.05, .04], [1, .6]) * bump(n, .13, .03)
@snd("S_Knife_Hit", "gun", -7, 2)
def _(r, i): n = N(.3); return mech(r, seq(n, (0, 1, clack(r, N(.24), [1500, 1250][i], 12000, 20, .035, (240, .02, 1), .18, 4, 3)), (0, .5, bp(wn(N(.05), r), 2500, 12000) * dec(N(.05), .007) * .4), (.004, .3, slide(r, N(.1), 0, .07, 1, (3000, 11000), .2))))
@snd("S_Knife_Stick", "gun", -7)
def _(r, i):
    n = N(.55); fl = 1 + .5 * np.sin(PI2 * 31 * T(n)) * np.exp(-T(n) / .16); tw = modal(n, np.array([640, 1480, 2710, 4200]), [.13, .09, .06, .04], [.5, 1, .6, .4]) * fl
    return mech(r, seq(n, (0, 1, woodhit(r, N(.2), 230, .02)), (0, .55, clack(r, N(.12), 1800, 11000, 14, .012)), (.004, .22, unit(tw))))
@snd("S_Grenade_Pin", "gun", -9)
def _(r, i): return mech(r, seq(N(.7), (0, .5, slide(r, N(.06), 0, .045, 1, (3000, 10000), .8)), (.045, 1, brass(r, N(.4), 3050, .055)), (.05, .5, clack(r, N(.12), 2100, 10000, 12, .01)), (.19, .5, spring(r, N(.3), 1300, .06)), (.2, .8, clack(r, N(.2), 1300, 9000, 14, .02)), (.33, .16, brass(r, N(.3), 3500, .05))))


def rubble(r, n, t0, t1, count, f=(350, 3800), big=1.0):
    """falling stone chips: many small hard impacts, sizes power-law"""
    x = np.zeros(n)
    for _ in range(count):
        t = t0 + (t1 - t0) * r.beta(1.3, 2.4); s = r.random() ** 2.5; f0 = f[0] * (f[1] / f[0]) ** (1 - s)
        add(x, hit(r, N(.07), modes(r, f0, f0 * 6, 6, .004 + .012 * s, .5, -.4), .2 + .6 * s, 2, 1.5, .5, .3), t, big * (.05 + .95 * s) * r.uniform(.3, 1))
    return x


@snd("S_Explosion", "gun", -1, 2, tail=.35)
def _(r, i):
    n = N(3.6); t = T(n); x = np.zeros(n); m = N(.05); u = T(m) * 1000 / (3.6 + i); add(x, (1 - u) * np.exp(-1.0 * u), .0012, 1.0)
    for ms, g, fc in ((3.4, .6, 3000), (8, -.45, 2000), (15, .4, 1400), (27, .3, 900)): add(x, lp((1 - u) * np.exp(-u), fc, 1), ms / 1000, g)
    def fire(f, tt):
        fc = 170 + 6500 * np.exp(-tt / .11) + 700 * np.exp(-tt / .7); return (1 / (1 + (f / fc) ** 2.2)) * np.minimum(1, (f / 38) ** 1.2) * (np.exp(-tt / .16) + .32 * np.exp(-tt / .75))
    add(x, tvn(n, r, fire, nfft=512, hop=128) * np.clip(1 + .5 * lfo(n, r, 22), .15, 3), 0, 1.7)
    ph = PI2 * (31 * t + 55 * .07 * (1 - np.exp(-t / .07))); add(x, np.sin(ph) * (1 - np.exp(-t / .003)) * np.exp(-t / .33), .001, 1.0)
    x = clip(x * .8, 2.4); y = x + dB(-5) * sg.fftconvolve(lp(x, 4500, 1), IR("basin"))[:n] / .32
    return y + .22 * rubble(r, n, .28, 2.5, 110) + .05 * resonate(dust(n, r, 1400 * bump(n, .9, .4)), modes(r, 900, 7000, 12, .004)) * 8


# ===================================================================== HOOK
def woodhit(r, n, f0, tau, hollow=1.0):
    md = (f0 * np.array([1, 1.62, 2.31, 2.9, 3.8, 5.3, 7.1, 9.4]) * r.uniform(.95, 1.05, 8), tau * np.array([1, .8, .6, .5, .35, .25, .18, .12]), np.array([1, .8, .6, .5, .35, .25, .2, .12]) * r.uniform(.6, 1.1, 8))
    return hit(r, n, md, .7, 3, 3, .25, .22) * hollow + .3 * unit(bp(wn(n, r), 900, 5000) * dec(n, .004))
def gears(r, n, rate, jit=.05, f0=2200, tau=.006, lvl=1.0, wrap=False):
    """ratchet / clockwork ticks"""
    x = np.zeros(n); k = int(round(rate * n / SR)); c = [clack(r, N(.04), f0 * r.uniform(.9, 1.1), 11000, 9, tau, (0, 0, 0), .12, 2, .8) for _ in range(6)]
    for j in range(k): add(x, c[(j * 5 + j // 7) % 6], (j + r.uniform(-jit, jit)) / k * n / SR if wrap or j else 0, lvl * r.uniform(.6, 1), wrap)
    return x


@snd("S_Hook_Fire", "foley", -5, tail=.2)
def _(r, i):
    n = N(.85); t = T(n); th = np.sin(PI2 * (95 * t + 130 * .02 * (1 - np.exp(-t / .02)))) * dec(n, .055, .002)
    air = tvn(n, r, lambda f, q: peakf(f, 700 + 3800 * np.exp(-q / .05), 1.1) * (np.exp(-q / .035) + .22 * np.exp(-q / .2)), nfft=512, hop=128)
    rope = tvn(n, r, lambda f, q: peakf(f, 1500 + 1700 * np.clip(q / .5, 0, 1), .35) * np.clip(q / .05, 0, 1) * np.exp(-q / .28), nfft=512, hop=128) * (1 + .7 * np.sin(phase(70 + 60 * np.exp(-t / .2))))
    x = seq(n, (.001, .75, th), (.001, 1.0, unit(air)), (0, .55, clack(r, N(.2), 1000, 10000, 18, .02, (260, .02, 1.1))), (.02, .5, unit(rope)), (.03, .25, gears(r, N(.4), 62) * np.exp(-T(N(.4)) / .16)), (.004, .2, spring(r, N(.3), 520, .09)))
    return room(clip(x, 1.4), "street", -9, .35)
@snd("S_Hook_Stone", "foley", -5)
def _(r, i): n = N(.6); return room(seq(n, (0, 1, clack(r, N(.25), 1350, 12000, 20, .045, (210, .02, 1.2), .15, 5, 6)), (0, .8, stonehit(r, N(.12), 320)), (.03, .5, rubble(r, N(.4), 0, .4, 22, (900, 6000)))), "street", -10, .4)
@snd("S_Hook_Wood", "foley", -5)
def _(r, i): n = N(.55); return room(seq(n, (0, 1, woodhit(r, N(.3), 175, .035)), (0, .5, clack(r, N(.2), 1500, 9000, 14, .02)), (.012, .3, resonate(dust(N(.25), r, 700 * dec(N(.25), .05), 2), modes(r, 500, 5000, 12, .008)) * 6)), "street", -10, .35)
@snd("S_Hook_Metal", "foley", -5)
def _(r, i): n = N(1.1); return room(seq(n, (0, 1, hit(r, n, modes(r, 430, 11000, 26, .22, .55, -.25), .22, 5, 7, .35, .4)), (0, .5, clack(r, N(.2), 1300, 10000, 18, .03, (190, .025, 1.2)))), "street", -9, .4)
@snd("S_Hook_Miss", "foley", -8)
def _(r, i): n = N(.5); return room(seq(n, (0, .8, clack(r, N(.2), 1500, 9000, 16, .022, (280, .015, .7))), (.085, .4, clack(r, N(.2), 1700, 10000, 14, .02)), (.14, .2, clack(r, N(.2), 1900, 10000, 12, .02, (0, 0, 0))), (.02, .4, slide(r, N(.4), .0, .36, 1, (1200, 6000), .15))), "street", -9, .3)
@snd("S_Hook_Release", "foley", -8)
def _(r, i): n = N(.45); return mech(r, seq(n, (0, 1, clack(r, N(.2), 1200, 10000, 18, .02, (330, .016, .9))), (.004, .28, spring(r, N(.3), 780, .06)), (.015, .55, whoosh(r, N(.35), .06, .04, 500, 2400, .7)), (.03, .3, gears(r, N(.25), 80) * np.exp(-T(N(.25)) / .09))))
@snd("S_Yank", "foley", -7)
def _(r, i):
    n = N(.5); tw = pluck(N(.4), r, 82, .22, .35, .3); return mech(r, seq(n, (0, .8, unit(tw)), (0, .7, skin(r, N(.1), 120, .02, .3)), (.0, .6, cloth(r, N(.2), bump(N(.2), .04, .03), 500, 4500)), (.02, .55, whoosh(r, N(.4), .1, .05, 250, 1100, .8)), (.01, .35, creak(r, N(.25), 210, 1.6))))


def creak(r, n, f0, bend=1.5):
    """stick-slip: accelerating/decelerating grain train through fibre resonances"""
    t = T(n); L = n / SR; rate = f0 * (1 + (bend - 1) * np.sin(np.pi * t / L) ** 1.3) * (1 + .12 * lfo(n, r, 9)); c = np.cumsum(rate) / SR; k = np.nonzero(np.diff(np.floor(c)))[0]
    e = np.zeros(n); e[np.clip(k + r.integers(-14, 14, len(k)), 0, n - 1)] = r.uniform(.35, 1, len(k)); e = sg.fftconvolve(e, pulse(.5))[:n]
    y = resonate(e, (np.array([380, 610, 940, 1480, 2300, 3500]) * r.uniform(.93, 1.07, 6), np.array([.012, .011, .009, .007, .005, .003]), np.array([1, .9, .8, .6, .4, .25])))
    return unit(y * np.clip(.6 + .6 * lfo(n, r, 7), .1, 2) * np.sin(np.pi * t / L) ** .7)


@snd("S_Rope_Creak", "foley", -10, 2, tail=.2)
def _(r, i): n = N([.75, .95][i]); return mech(r, seq(n, (0, 1, creak(r, n, [62, 48][i], [1.9, 2.3][i])), (.05, .22, cloth(r, n - N(.1), np.sin(np.pi * T(n - N(.1)) / ((n - N(.1)) / SR)) ** 2, 700, 4500)), (.2, .4, creak(r, N(.4), 95, 1.4))))
@snd("S_Reel_Loop", "foley", -9, loop=True)
def _(r, i):
    n = LN(2.0); t = T(n); f = cyc(186, n); jit = lfo(n, r, 5); ph = PI2 * f * t + .8 * jit; mot = harm(ph, [1, .55, .7, .3, .35, .2, .22, .1, .12, .08], r) * (1 + .15 * lfo(n, r, 25))
    g = gears(r, n, 44, .12, 1900, .007, 1, True); hiss = shaped(n, r, [(100, -30), (900, -8), (2600, 0), (6000, -6), (15000, -24)]) * (1 + .55 * np.sin(PI2 * cyc(44, n) * t + 1.1 * jit)) * (1 + .2 * lfo(n, r, 8))
    whine = harm(PI2 * cyc(1240, n) * t + 2.5 * jit, [1, .3, .12], r) * (1 + .4 * lfo(n, r, 14))
    return croom(.32 * unit(mot) + .75 * unit(g) + .10 * hiss + .035 * whine, "close", -5)


# ===================================================================== MOVEMENT
def stonehit(r, n, f0=260, ms=.8): return hit(r, n, modes(r, f0, f0 * 14, 10, .011, .55, -.55), ms, 3, 3, .5, .35)


def step(r, n, heel, toe, scuff, gap, tl=.55, sl=.3):
    """boot: heel, roll scuff, toe"""
    x = np.zeros(n); add(x, heel, .001, 1); add(x, toe, .001 + gap, tl); m = len(scuff); add(x, scuff, .012, sl); return x


def sole(r, n, f=95, g=1.0):
    """body weight through leather sole"""
    return g * unit(hit(r, n, (f * np.array([1, 1.7, 2.6, 4.1, 6.3, 9.7]) * r.uniform(.95, 1.05, 6), np.array([.024, .017, .012, .008, .006, .004]), np.array([.8, .7, .6, .55, .45, .3])), 2.2, 2, 6, .15, 0))


def grit(r, n, c, w, dens=2600, f=(1500, 9000)):
    e = bump(n, c, w); return unit(resonate(dust(n, r, dens * e, 3), modes(r, f[0], f[1], 14, .0022, .3, -.1)) + .12 * bp(wn(n, r), *f) * e * .4)


@snd("S_Step_Stone", "foley", -8, 4)
def _(r, i):
    g = r.uniform(.075, .12); h = sole(r, N(.16), r.uniform(85, 105)) + .95 * stonehit(r, N(.12), r.uniform(420, 620), .35) + .5 * unit(bp(wn(N(.05), r), 1400, 8000) * dec(N(.05), .0045))
    q = .6 * sole(r, N(.16), r.uniform(110, 140)) + .9 * stonehit(r, N(.1), r.uniform(560, 800), .3)
    return room(step(r, N(.34), h, q, grit(r, N(.22), .06, .035), g, r.uniform(.45, .65), r.uniform(.16, .3)), "street", -13, .28)
@snd("S_Step_Wood", "foley", -8, 4)
def _(r, i):
    g = r.uniform(.08, .125); f = r.uniform(105, 150); tap = lambda g: g * woodhit(r, N(.12), f * r.uniform(3.6, 4.6), .011) + g * .6 * unit(bp(wn(N(.05), r), 1100, 6000) * dec(N(.05), .004)); h = woodhit(r, N(.28), f * 1.15, .038) + .4 * sole(r, N(.16), 95) + tap(.75); q = woodhit(r, N(.2), f * r.uniform(1.25, 1.5), .028) + tap(.8)
    x = step(r, N(.4), h, q, grit(r, N(.2), .06, .03, 1300, (900, 6000)), g, r.uniform(.4, .6), .1)
    if i in (1, 3): add(x, creak(r, N(.16), 130, 1.5), .07, .12)
    return room(x, "indoor", -14, .2)
@snd("S_Step_Roof", "foley", -8, 4)
def _(r, i):
    g = r.uniform(.07, .11); f = r.uniform(780, 1150)
    def tile(f, n, ta=.016): return hit(r, n, (f * np.array([1, 1.47, 2.09, 2.76, 3.9, 5.2, 6.6]) * r.uniform(.97, 1.03, 7), ta * np.array([1, .85, .7, .6, .45, .35, .25]), np.array([1, .9, .7, .55, .4, .25, .15]) * r.uniform(.5, 1, 7)), .35, 3, 3, .35, .3)
    h = .65 * sole(r, N(.16), r.uniform(110, 140)) + 1.0 * tile(f, N(.16)); q = tile(f * r.uniform(1.1, 1.35), N(.14)) + .4 * sole(r, N(.12), 140); x = step(r, N(.4), h, q, grit(r, N(.2), .06, .03, 1800, (1800, 8000)), g, r.uniform(.35, .55), .14)
    for _ in range(r.integers(1, 4)): add(x, tile(f * r.uniform(1.2, 2.0), N(.1), .02), r.uniform(.03, .2), r.uniform(.05, .16))
    return room(x, "street", -14, .25)
@snd("S_Step_Metal", "foley", -8, 4)
def _(r, i):
    g = r.uniform(.075, .12); md = modes(r, r.uniform(230, 300), 7500, 22, .13, .6, -.35); h = hit(r, N(.6), md, .6, 4, 5, .3, .25) + .6 * sole(r, N(.16), 90); md2 = (md[0] * 1.0, md[1] * .8, md[2] * r.uniform(.3, 1.2, 22)); q = hit(r, N(.5), md2, .8, 3, 4, .3, .2)
    return room(step(r, N(.75), h, q, grit(r, N(.2), .06, .03, 900, (1500, 7000)), g, r.uniform(.35, .55), .06), "street", -14, .25)


def splash(r, n, size=1.0, t0=.0, f=(350, 3200), count=420):
    """water: impact slap, spray noise with falling centre, bubble cloud, droplets"""
    s = tvn(n, r, lambda f, t: (peakf(f, 900 + 3600 * np.exp(-t / (.05 * size)), 1.5) * np.exp(-t / (.07 * size)) + .3 * peakf(f, 2600, 1.2) * np.exp(-t / (.22 * size))) * np.clip(t / .003, 0, 1), nfft=512, hop=128)
    b = bubbles(n, r, count, *f, env=np.exp(-T(n) / (.14 * size)) * (1 - np.exp(-T(n) / (.02 * size)))); d = bubbles(n, r, count // 10, 1500, 6000, env=bump(n, .3 * size, .14 * size))
    return unit(s) * .8 + .9 * unit(b) + .25 * unit(d)


@snd("S_Step_Water", "foley", -8, 2)
def _(r, i): n = N(.6); x = splash(r, n, [.8, 1.0][i]); add(x, splash(r, N(.45), .6, count=250), .11, .5); add(x, sole(r, N(.16), 85), 0, .5); return room(x, "street", -14, .2)
@snd("S_Land_Soft", "foley", -7)
def _(r, i): n = N(.4); return room(seq(n, (0, 1, sole(r, N(.2), 72)), (.022, .7, sole(r, N(.2), 88)), (0, .35, stonehit(r, N(.12), 380)), (.01, .35, cloth(r, N(.3), bump(N(.3), .06, .05), 400, 4000)), (.01, .2, grit(r, N(.25), .06, .04))), "street", -13, .25)
@snd("S_Land_Hard", "foley", -5)
def _(r, i):
    n = N(.75); return room(seq(n, (0, 1.2, sole(r, N(.3), 52)), (.018, .8, sole(r, N(.2), 70)), (0, .6, stonehit(r, N(.2), 240, 1.0)), (.019, .4, stonehit(r, N(.15), 330)), (.01, .45, cloth(r, N(.4), bump(N(.4), .07, .06), 350, 3800)), (.02, .3, grit(r, N(.4), .08, .07, 3500)), (.05, .16, rubble(r, N(.5), .02, .5, 16, (900, 5000))), (.09, .3, sole(r, N(.2), 110)), (.06, .16, clack(r, N(.2), 1300, 8000, 14, .014))), "street", -10, .4)
@snd("S_Jump", "foley", -9)
def _(r, i): n = N(.42); return room(seq(n, (0, .8, sole(r, N(.15), 110)), (0, .5, grit(r, N(.2), .03, .022, 3500)), (.02, .55, cloth(r, N(.3), bump(N(.3), .07, .045), 400, 4200)), (.03, .5, whoosh(r, N(.38), .12, .06, 200, 800, .8))), "street", -15, .2)
@snd("S_Slide_Loop", "foley", -9, loop=True)
def _(r, i):
    n = LN(2.4); v = 1 + .22 * lfo(n, r, 6); g = ceqn(resw(dust(n, r, 5200 * v, 3), modes(r, 900, 9000, 18, .0025, .3, -.2)), 1)
    leather = shaped(n, r, [(50, -26), (140, -6), (420, 0), (1500, -7), (5000, -13), (14000, -30)]) * v * (1 + .25 * lfo(n, r, 40)); rum = shaped(n, r, [(30, -20), (75, 0), (160, -6), (500, -40)]) * (1 + .5 * lfo(n, r, 9))
    x = .16 * g / rms(g) + .15 * leather + .12 * rum
    for _ in range(9): add(x, stonehit(r, N(.1), r.uniform(280, 600)), r.uniform(0, n / SR), r.uniform(.1, .4), True)
    return croom(x, "street", -14)


def resw(e, md):
    """circular resonator bank for loops"""
    n = len(e); h = modal(min(n, N(max(md[1]) * 8) + 16), *md); return np.fft.irfft(np.fft.rfft(e) * np.fft.rfft(h, n), n)
def ceqn(x, g): return x * g / (rms(x) + 1e-12)


@snd("S_WallRun", "foley", -8)
def _(r, i):
    n = N(.5); return room(seq(n, (0, .9, sole(r, N(.16), 120)), (0, .55, stonehit(r, N(.12), 500)), (.0, .55, grit(r, N(.3), .07, .055, 4200)), (.0, .35, cloth(r, N(.3), bump(N(.3), .09, .05), 500, 4500)), (.1, .35, sole(r, N(.12), 150)), (.03, .3, whoosh(r, N(.4), .13, .07, 260, 900, .8))), "street", -13, .25)
@snd("S_Mantle", "foley", -8)
def _(r, i):
    n = N(.8); return room(seq(n, (0, 1, skin(r, N(.12), 170, .018, .5)), (.045, .7, skin(r, N(.12), 200, .015, .4)), (.06, .7, cloth(r, N(.6), bump(N(.6), .17, .08) + .6 * bump(N(.6), .4, .06), 400, 4300)), (.1, .28, grit(r, N(.4), .14, .09, 2500)), (.43, .8, sole(r, N(.2), 90)), (.43, .3, stonehit(r, N(.12), 420)), (.56, .4, sole(r, N(.16), 110))), "street", -13, .25)
@snd("S_Zip_Loop", "foley", -9, loop=True)
def _(r, i):
    n = LN(2.4); t = T(n); j = lfo(n, r, 4); f = cyc(312, n); wheel = harm(PI2 * f * t + 1.6 * j, [1, .5, .6, .25, .3, .16, .2, .1, .08, .06, .05], r) * (1 + .25 * np.sin(PI2 * cyc(26, n) * t + j))
    cable = resw(dust(n, r, 3000 * (1 + .3 * lfo(n, r, 10)), 3), modes(r, 700, 9500, 24, .02, .45, -.1)); air = shaped(n, r, [(60, -18), (300, 0), (1100, -4), (4000, -14), (12000, -34)]) * (1 + .3 * lfo(n, r, 2.5))
    return croom(.16 * wheel / rms(wheel) + .15 * ceqn(cable, 1) + .11 * air + .1 * gears(r, n, 26, .1, 1500, .008, 1, True), "close", -6)
@snd("S_Wind_Loop", "foley", -10, loop=True, stereo=True)
def _(r, i):
    n = LN(8.0); g = .5 + .5 * lfo(n, r, .45); g = np.clip(g, .05, 1.6); out = []; hop = 256; gi = lambda t: np.interp(t.ravel(), T(n), g).reshape(t.shape)
    for c in range(2):
        q = rng("wind", c); fl = 1 + .28 * lfo(n, q, 14)
        x = tvn(n, q, lambda f, t: peakf(f, 170 + 260 * gi(t), 1.6, 2.2) * (.35 + .65 * gi(t)) + .16 * gi(t) ** 2 * peakf(f, 900 + 800 * gi(t), .35) + .05 * gi(t) * peakf(f, 5000, 1.4), wrap=True); out.append(x * fl)
    m = shaped(n, r, [(30, -10), (90, 0), (200, -12), (600, -50)]) * g * .3; return np.array(out) + m


# ===================================================================== IMPACTS
@snd("S_Imp_Stone", "world", -6, 3)
def _(r, i): n = N(.55); return room(seq(n, (0, 1, stonehit(r, N(.12), r.uniform(420, 700), .3)), (0, .8, unit(bp(wn(N(.09), r), 900, 11000) * dec(N(.09), .009, .0002))), (.0, .35, sole(r, N(.1), 150)), (.015, .45, rubble(r, N(.45), 0, .42, 20 + 5 * i, (1300, 7000))), (.004, .15, unit(hp(dust(N(.25), r, 5000 * dec(N(.25), .05)), 2500)))) + ([0, .16, 0][i]) * ricochet(r, n), "street", -12, .35)
def ricochet(r, n):
    t = T(n); f = 2600 * np.exp(-t / .5) + 900; return harm(phase(f * (1 + .012 * np.sin(PI2 * 47 * t))), [1, .4, .3, .15]) * dec(n, .11, .012) * (1 + .6 * lfo(n, r, 120))
@snd("S_Imp_Wood", "world", -6, 3)
def _(r, i): n = N(.45); return room(seq(n, (0, 1, woodhit(r, N(.25), r.uniform(230, 380), .022)), (0, .6, unit(bp(wn(N(.05), r), 1200, 9000) * dec(N(.05), .005, .0002))), (.003, .5, unit(resonate(dust(N(.3), r, 900 * dec(N(.3), .035), 2), modes(r, 900, 7000, 14, .005, .4, -.1))))), "street", -13, .3)
@snd("S_Imp_Metal", "world", -6, 3)
def _(r, i): n = N(.95); return room(seq(n, (0, 1, hit(r, n, modes(r, [620, 480, 830][i], 12500, 26, [.16, .22, .11][i], .5, -.15), .12, 4, 3, .4, .5)), (0, .45, unit(bp(wn(N(.04), r), 2500, 14000) * dec(N(.04), .005, .0002))), (0, .3, clack(r, N(.1), 900, 7000, 10, .01, (240, .015, 1)))) + [0, 0, .13][i] * ricochet(r, n), "street", -12, .35)
@snd("S_Imp_Plaster", "world", -7, 2)
def _(r, i): n = N(.55); return room(seq(n, (0, 1, hit(r, N(.12), modes(r, r.uniform(210, 290), 3000, 9, .012, .6, -.8), 1.0, 3, 3, .5, .3)), (0, .7, unit(bp(wn(N(.12), r), 400, 5200) * dec(N(.12), .016, .0004))), (.02, .4, rubble(r, N(.5), 0, .45, 26, (1700, 7000))), (.01, .18, unit(bp(wn(N(.4), r), 1800, 7000) * bump(N(.4), .06, .06)))), "street", -13, .3)
@snd("S_Imp_Water", "world", -6)
def _(r, i): n = N(.9); t = T(n); x = splash(r, n, 1.1, count=520); pl = np.sin(phase(260 + 520 * np.clip((t - .03) / .09, 0, 1))) * bump(n, .075, .028); return room(x + .45 * pl + .5 * sole(r, n, 105), "street", -13, .3)
@snd("S_Whiz", "world", -7, 3, tail=.25)
def _(r, i):
    n = N(.34); t = T(n); c = .09; v = [420, 330, 520][i]; d = [.9, 1.6, .6][i]; u = (t - c) * v; R = np.sqrt(d * d + u * u); A = d / R; dop = 1 / (1 + (u / R) * min(.72, v / 700))
    x = tvn(n, r, lambda f, q: peakf(f, 3400 * np.interp(q.ravel(), t, dop).reshape(q.shape), .55) * np.interp(q.ravel(), t, A ** .7).reshape(q.shape), nfft=256, hop=64)
    ton = harm(phase([2300, 1900, 2700][i] * dop * (1 + .01 * lfo(n, r, 200))), [1, .5, .25]) * A ** .8 * (1 + .5 * lfo(n, r, 260)); k = N(.00025); cr = np.zeros(n); add(cr, np.linspace(1, -1, k), c)
    y = (unit(x) + .28 * ton) * np.clip((n / SR - t) / .17, 0, 1) ** 1.5 + [.8, .0, .55][i] * cr; return room(y, "street", -14, .2)


# ===================================================================== ENEMIES (clockwork, brass, steam and reeds)
def reed(r, ph, b, form=((520, 1.0), (1150, .7), (2500, .4))):
    """free reed / horn: pulse table with brightness, then formants"""
    K = 48; k = np.arange(1, K + 1); tab = table(np.array([k ** -.55 * np.exp(-k / (1.3 + 26 * q ** 1.6)) for q in np.linspace(0, 1, 12)]), r); return look(tab, ph / PI2, b)
def forma(x, f): return eq(x, f)


@snd("S_Drone_Loop", "enemy", -9, loop=True)
def _(r, i):
    n = LN(3.0); t = T(n); x = np.zeros(n)
    for f0, g in ((47, 1), (48.4, .9), (52.5, .8), (51, .7)):
        f = cyc(f0, n); j = lfo(n, r, 2.5); ph = PI2 * f * t + 1.0 * j; blade = np.clip(np.cos(ph), 0, 1) ** 3
        x += g * (.55 * harm(ph, [.6, 1, .7, .6, .45, .38, .3, .24, .2, .16, .12, .1, .08, .07], r) + .7 * shaped(n, r, [(60, -20), (250, -4), (800, 0), (2500, -5), (9000, -20)]) * (.25 + blade))
    wh = harm(PI2 * cyc(742, n) * t + 3 * lfo(n, r, 3), [1, .2, .35, .1, .1], r) * (1 + .3 * lfo(n, r, 6)); tick = gears(r, n, 12, .04, 2600, .006, 1, True)
    return croom(x / rms(x) * .2 + .035 * wh + .1 * tick, "close", -7)
@snd("S_Drone_Alert", "enemy", -6)
def _(r, i):
    n = N(.75); t = T(n); f = np.interp(t, [0, .03, .13, .17, .2, .34, .42, .7], [520, 940, 980, 700, 1220, 1310, 1180, 760]); a = np.interp(t, [0, .015, .12, .165, .2, .33, .5, .7], [0, 1, .8, .1, 1, .9, .3, 0])
    x = reed(r, phase(f * (1 + .006 * lfo(n, r, 30))), .35 + .35 * a) * a + .6 * reed(r, phase(f * .5 * (1 + .006 * lfo(n, r, 30))), .5 * a) * a; x = forma(x, [(100, -20), (500, -4), (1100, 3), (2800, 4), (6000, -6), (14000, -30)])
    air = bp(wn(n, r), 1500, 7000) * a; return room(seq(n, (0, 1, unit(x)), (0, .10, unit(air)), (0, .3, gears(r, N(.5), 40, .1, 2400) * np.exp(-T(N(.5)) / .2)), (0, .3, clack(r, N(.12), 1500, 9000, 14, .02))), "street", -9, .4)
@snd("S_Charge", "enemy", -8, tail=.04)
def _(r, i):
    n = N(1.2); t = T(n); u = t / 1.2; f = 70 * 2 ** (2.6 * u ** 1.5); x = harm(phase(f * (1 + .02 * lfo(n, r, 18))), 1 / np.arange(1, 22) ** (.8), r); x = x * (1 + .6 * np.sin(phase(9 + 34 * u ** 2)))
    s = tvn(n, r, lambda q, t: peakf(q, 500 * 2 ** (3.2 * (t / 1.2)), .4) * (t / 1.2) ** 1.5 + .3 * peakf(q, 6000, .8) * (t / 1.2) ** 3)
    sp = resonate(dust(n, r, 20 + 380 * u ** 2, 3), modes(r, 1800, 9000, 12, .006)) * 5
    return room((.5 * unit(x) + .8 * unit(s) + .35 * unit(sp) * u) * (.12 + .88 * u ** 1.4) * np.interp(t, [0, .02, 1.17, 1.2], [0, 1, 1, .0]), "close", -8, .12)
@snd("S_Bolt_Fire", "enemy", -5, tail=.25)
def _(r, i):
    n = N(.8); t = T(n); th = np.sin(PI2 * (70 * t + 210 * .022 * (1 - np.exp(-t / .022)))) * dec(n, .07, .001); st = tvn(n, r, lambda f, q: peakf(f, 900 + 5200 * np.exp(-q / .06), 1.0) * (np.exp(-q / .05) + .16 * np.exp(-q / .22)), nfft=512, hop=128)
    tw = unit(pluck(N(.5), r, 141, .3, .8, .12)); return room(clip(seq(n, (.001, 1, th), (.001, .8, unit(st)), (0, .45, tw), (0, .5, clack(r, N(.2), 700, 9000, 18, .03, (200, .02, 1)))), 1.5), "street", -8, .5)
@snd("S_Bolt_Hit", "enemy", -5, tail=.25)
def _(r, i):
    n = N(.7); siz = tvn(n, r, lambda f, q: peakf(f, 5200, .8) * (np.exp(-q / .11)) * np.clip(q / .01, 0, 1), nfft=512, hop=128) * np.clip(1 + lfo(n, r, 70), 0, 3)
    return room(seq(n, (0, 1, sole(r, N(.25), 78)), (0, .9, unit(bp(wn(N(.2), r), 250, 9000) * dec(N(.2), .02, .0003))), (0, .5, clack(r, N(.3), 640, 10000, 20, .05)), (.01, .3, unit(siz)), (.03, .22, rubble(r, N(.5), 0, .5, 16, (1200, 6000)))), "street", -9, .4)


def servo(r, n, f0, f1, c, w):
    """geared joint: tooth mesh tone + noise with speed bump"""
    v = bump(n, c, w); f = f0 + (f1 - f0) * v; x = harm(phase(f), [1, .4, .5, .2, .25, .12, .1], r) * (1 + .3 * lfo(n, r, 45)); return unit((x + .5 * wn(n, r) * .4) * v)


@snd("S_Sentinel_Step", "enemy", -5, 2)
def _(r, i):
    n = N(.95); return room(seq(n, (.0, .22, servo(r, N(.3), 160, 420, .1, .05)), (.16, 1.2, sole(r, N(.35), [46, 50][i])), (.16, .7, clack(r, N(.35), [330, 290][i], 7000, 22, .06, (120, .035, 1.4), .7, 5, 9)), (.16, .4, stonehit(r, N(.15), 230, 1.2)), (.2, .14, rubble(r, N(.4), 0, .35, 12, (900, 5000))), (.27, .16, unit(bp(wn(N(.3), r), 1500, 8000) * dec(N(.3), .07, .02))), (.31, .25, clack(r, N(.2), 700, 7000, 14, .03))), "street", -9, .5)
@snd("S_Sentinel_Alert", "enemy", -5, tail=.25)
def _(r, i):
    n = N(1.5); t = T(n); x = np.zeros(n); a = np.interp(t, [0, .06, .35, .42, .5, 1.05, 1.35], [0, .85, .7, .25, 1, .85, 0])
    for q, g in ((1, 1), (1.012, .8), (1.5, .6), (2.02, .35)): x += g * reed(r, phase(np.interp(t, [0, .08, .36, .5, 1.35], [68, 87, 87, 104, 92]) * q * (1 + .007 * lfo(n, r, 14))), a * .75) * a
    x = clip(unit(x) * (1 + .3 * np.sin(phase(31, n)) * a), 1.8); x = eq(x, [(50, -8), (120, 0), (420, 4), (900, 0), (2200, 2), (5000, -10), (14000, -34)])
    st = tvn(n, r, lambda f, q: peakf(f, 4200, 1.1) * np.exp(-np.maximum(q - 1.0, 0) / .12) * (q > .95), nfft=512, hop=128); return room(seq(n, (.05, 1, unit(x)), (0, .4, clack(r, N(.3), 420, 7000, 18, .04, (150, .03, 1))), (0, .2, unit(st))), "street", -7, .6)
@snd("S_Crawler_Loop", "enemy", -9, loop=True)
def _(r, i):
    n = LN(1.6); x = np.zeros(n); L = n / SR
    for leg in range(6):
        c = [clack(r, N(.07), r.uniform(1100, 2000), 10000, 12, .012, (r.uniform(300, 420), .01, .6)) + .4 * stonehit(r, N(.07), 700) for _ in range(2)]
        for k in range(4): add(x, c[k % 2], (k + leg / 6 + r.uniform(-.02, .02)) * L / 4, r.uniform(.5, 1), True)
    t = T(n); mot = harm(PI2 * cyc(118, n) * t + lfo(n, r, 6), [1, .5, .6, .3, .3, .2, .15, .1], r) * (1 + .35 * np.sin(PI2 * cyc(15, n) * t)); air = shaped(n, r, [(300, -20), (1800, 0), (6000, -6), (14000, -25)]) * np.clip(.3 + lfo(n, r, 5), 0, 2)
    return croom(x + .09 * mot + .05 * air, "street", -13)
@snd("S_Crawler_Leap", "enemy", -6)
def _(r, i):
    n = N(.8); t = T(n); f = np.interp(t, [0, .05, .22, .5], [240, 760, 1050, 520]); a = np.interp(t, [0, .02, .2, .5], [0, 1, .8, 0]); scr = reed(r, phase(f * (1 + .05 * lfo(n, r, 70))), .8 * a) * a * (1 + .5 * np.sin(phase(83, n))) + .4 * bp(wn(n, r), 1200, 6000) * a
    return room(seq(n, (0, .8, clack(r, N(.2), 800, 9000, 18, .022, (260, .02, 1.1))), (0, .35, spring(r, N(.35), 480, .09)), (.02, .6, unit(scr)), (.03, .5, whoosh(r, N(.6), .18, .09, 300, 1500, .7)), (0, .4, unit(tvn(N(.3), r, lambda f, q: peakf(f, 4500, 1) * np.exp(-q / .05), nfft=512, hop=128)))), "street", -9, .4)
@snd("S_Enemy_Hit", "enemy", -6, 3)
def _(r, i): n = N(.45); return room(seq(n, (0, 1, hit(r, N(.4), modes(r, [360, 450, 300][i], 9000, 22, [.05, .038, .06][i], .5, -.3), .3, 4, 4, .4, .4)), (0, .6, sole(r, N(.15), 135)), (.01, .3, unit(resonate(dust(N(.3), r, 300 * dec(N(.3), .06)), modes(r, 900, 8000, 14, .012))))), "street", -12, .3)
@snd("S_Enemy_Weak", "enemy", -5)
def _(r, i):
    n = N(.95); gl = np.zeros(n)
    for _ in range(26): add(gl, hit(r, N(.25), modes(r, r.uniform(2300, 5200), 14000, 6, .05, .4, -.2), .1, 1, .5, .2, .3), r.beta(1, 4) * .5, r.random() ** 2)
    ring = modal(n, np.array([1318, 1326, 1975, 2637, 3951, 5280]), [.32, .3, .24, .2, .12, .08], [1, .7, .6, .5, .3, .2]); return room(seq(n, (0, 1, clack(r, N(.2), 620, 10000, 20, .03, (170, .03, 1.4))), (0, .75, unit(gl)), (.004, .38, unit(ring)), (.01, .45, unit(tvn(N(.5), r, lambda f, q: peakf(f, 5200 - 2500 * np.clip(q / .3, 0, 1), .8) * np.exp(-q / .1), nfft=512, hop=128)))), "street", -9, .5)
@snd("S_Enemy_Death", "enemy", -3, 2, tail=.25)
def _(r, i):
    n = N(2.3); t = T(n); x = np.zeros(n); th = np.sin(PI2 * (48 * t + 90 * .05 * (1 - np.exp(-t / .05)))) * dec(n, .16, .002); fire = tvn(n, r, lambda f, q: 1 / (1 + (f / (260 + 5200 * np.exp(-q / .07))) ** 2) * (np.exp(-q / .1) + .15 * np.exp(-q / .4)), nfft=512, hop=128)
    add(x, th, .001, 1); add(x, unit(fire), .001, 1.1); f = np.interp(t, [0, 1.5], [[520, 380][i], 38]); sp = harm(phase(f), [1, .5, .6, .3, .3, .2, .15], r) * np.exp(-t / .5) * (1 + .6 * np.sin(phase(f / 9)))
    add(x, unit(sp), .05, .22); tt = .06
    for k in range(13): add(x, clack(r, N(.4), r.uniform(280, 1500), 9000, 18, r.uniform(.02, .08), (r.uniform(110, 260), .025, r.uniform(.3, 1.2)), .4, 4, 6), tt, .75 * .87 ** k * r.uniform(.5, 1)); tt += r.exponential(.095) + .015
    st = tvn(n, r, lambda f, q: peakf(f, 3800, 1.2) * np.clip(q / .05, 0, 1) * np.exp(-q / .45), nfft=512, hop=128); add(x, unit(st), .1, .22)
    return room(clip(x, 1.3), "street", -7, .7)
@snd("S_Boss_Step", "enemy", -2, tail=.3)
def _(r, i):
    n = N(1.9); return room(clip(seq(n, (0, .3, servo(r, N(.5), 70, 190, .16, .08)), (.22, 1.4, sole(r, N(.6), 31)), (.235, .9, sole(r, N(.4), 47)), (.22, .8, clack(r, N(.8), 145, 5000, 26, .16, (70, .06, 1.2), 1.4, 6, 14)), (.22, .5, stonehit(r, N(.25), 130, 2.0)), (.24, .4, splash(r, N(.9), 1.8, count=500, f=(150, 1800))), (.3, .22, rubble(r, N(1.2), 0, 1.1, 40, (500, 4000))), (.5, .2, unit(bp(wn(N(.6), r), 900, 6000) * dec(N(.6), .14, .03)))), 1.4), "basin", -8, 1.4)
@snd("S_Boss_Horn", "enemy", -3, tail=.25)
def _(r, i):
    n = N(4.2); t = T(n); y = np.zeros(n)
    for f0, st, g in ((36.7, 0, 1), (55.0, .05, .8), (73.6, .1, .75), (77.8, 1.25, .8), (110.3, .12, .4)):       # D1 A1 D2 + grinding Eb2 entering late
        for d in (.996, 1, 1.0045):
            a = np.interp(t, [st, st + .22, st + .7, 2.5, 3.1, 3.75], [0, .75, .9, 1, .7, 0]); f = f0 * d * (1 + .035 * np.exp(-np.maximum(t - st, 0) / .09) * -1) * np.interp(t, [0, 2.8, 3.75], [1, 1, .94]) * (1 + .0035 * lfo(n, r, 5))
            y += g / 3 * reed(r, phase(f) + r.uniform(0, 6), .1 + .72 * a ** 1.5) * a * (1 + .1 * lfo(n, r, 9))
    y = clip(unit(y), 1.7) ; y = eq(y, [(28, -6), (60, 0), (180, 3), (420, 4), (900, 1), (1900, -3), (4500, -14), (12000, -40)]); br = tvn(n, r, lambda f, q: peakf(f, 900, 1.6)) * np.interp(t, [0, .1, 3, 3.8], [0, 1, .8, 0]) * (1 + .3 * lfo(n, r, 20))
    return room(unit(y) + .035 * br, "basin", -3, 2.4)
@snd("S_Boss_Steam", "enemy", -4, tail=.3)
def _(r, i): return room(steam(r, N(2.4), .9, 1.0), "basin", -9, .9)
def steam(r, n, hold, size):
    """choked jet: broadband hiss with whistle resonances, valve clank, sputter and decay"""
    t = T(n); a = np.interp(t, [0, .012, .1, hold], [0, 1, .72, .6]) * np.exp(-np.maximum(t - hold, 0) / (.26 * size)); wob = np.clip(1 + .22 * lfo(n, r, 26) + .15 * lfo(n, r, 5), .1, 2); an = lambda q: np.interp(q.ravel(), t, a).reshape(q.shape)
    x = tvn(n, r, lambda f, q: (.9 * peakf(f, 1500 / size + 3300 * an(q), 1.7, 2.3) + .5 * peakf(f, 2900 / size * (.8 + .3 * an(q)), .12) + .35 * peakf(f, 4700 / size, .1) + .5 * peakf(f, 150, 1.2) * an(q)) * an(q)) * wob
    dr = resonate(dust(n, r, 160 * np.clip((t - hold) * 3, 0, 1), 3), modes(r, 700, 4000, 10, .01)) * a
    return seq(n, (0, 1, unit(x)), (0, .45, clack(r, N(.25), 620, 8000, 18, .03, (190, .025, 1.1))), (0, .12, unit(dr)))
@snd("S_Boss_Death", "enemy", -1, tail=.3)
def _(r, i):
    n = N(6.5); x = np.zeros(n); t = T(n)
    for q, g in ((0, .7), (.55, .5), (.95, .6), (1.9, 1.15)):
        m = N(2.4); tt = T(m); w = tvn(m, r, lambda f, z: 1 / (1 + (f / (150 + 5600 * np.exp(-z / .1))) ** 2) * (np.exp(-z / .15) + .25 * np.exp(-z / .7)), nfft=512, hop=128); add(x, unit(w) + .9 * np.sin(PI2 * (30 * tt + 60 * .07 * (1 - np.exp(-tt / .07)))) * dec(m, .3, .003), q + .001, g)
    gr = creak(r, N(2.4), 22, 2.4); gr = resonate(gr, modes(r, 90, 2600, 22, .12, .5, -.4)); add(x, unit(gr), .6, .5)
    f = np.interp(t, [0, 1.8, 4.5], [64, 58, 17]); hn = clip(reed(r, phase(f * (1 + .02 * lfo(n, r, 7))), np.interp(t, [0, 1.8, 4.5], [.7, .7, .1])), 1.5) * np.interp(t, [0, .2, 2, 4.5], [0, .8, .8, 0]); add(x, unit(eq(hn, [(28, -4), (100, 0), (500, 2), (1500, -6), (6000, -30)])), .1, .45)
    tt = .3
    for k in range(34): add(x, clack(r, N(.9), r.uniform(130, 900), 7000, 20, r.uniform(.03, .16), (r.uniform(70, 200), .04, r.uniform(.4, 1.4)), .7, 4, 9), tt, r.uniform(.15, .55) * (1.2 if 1.9 < tt < 2.6 else .8) * np.exp(-max(tt - 2.4, 0) / 1.1)); tt += r.exponential(.12) + .02
    add(x, splash(r, N(2.6), 5, count=2600, f=(120, 2200)), 2.0, .55); add(x, steam(r, N(3.4), 1.2, 1.3), 1.95, .22); return room(clip(x * .8, 1.6), "basin", -8, 1.6)


# ===================================================================== WORLD
def crowdhum(r, n, L):
    """far away people: many formant-filtered voiced murmurs, unintelligible, wrapped"""
    x = np.zeros(n)
    for _ in range(int(L * 4.5)):
        m = N(r.uniform(.25, .9)); t = T(m); f0 = r.choice([r.uniform(95, 150), r.uniform(180, 260)]); f = f0 * (1 + .12 * lfo(m, r, 2.2)); syl = np.clip(.5 + lfo(m, r, 5), 0, 1.5) * np.sin(np.pi * t * SR / m) ** .5
        v = harm(phase(f), 1 / np.arange(1, 18) ** 1.1, r) * syl; F1 = r.uniform(350, 750); F2 = r.uniform(900, 1900); v = bp(v, F1 * .8, F1 * 1.25, 1) + .5 * bp(v, F2 * .85, F2 * 1.15, 1); add(x, v, r.uniform(0, L), r.uniform(.2, 1), True)
    return x


@snd("S_Amb_City_Loop", "world", -10, loop=True, stereo=True)
def _(r, i):
    n = LN(20.0); L = n / SR; out = np.zeros((2, n)); dry = np.zeros((2, n)); wet = np.zeros((2, n))
    for c in range(2):
        q = rng("city", c); air = shaped(n, q, [(25, -14), (60, 0), (180, -5), (600, -14), (2500, -26), (9000, -44)]) * (1 + .22 * lfo(n, q, .35)); wat = shaped(n, q, [(150, -26), (500, -6), (1200, 0), (3500, -6), (9000, -22)]) * (1 + .3 * lfo(n, q, .5)); g = np.clip(.62 + .5 * lfo(n, q, .22), .12, 1.6); out[c] += .017 * air * g + .0065 * wat * np.clip(.7 + .5 * lfo(n, q, .4), .1, 2)
    def put(x, t, g, p, w=1.0):
        for c, k in ((0, np.cos(p * np.pi / 2)), (1, np.sin(p * np.pi / 2))): add(dry[c], x, t, g * k * (1 - w), True); add(wet[c], x, t, g * k * w, True)
    h = crowdhum(r, n, L); h /= rms(h); put(lp(h, 1800), 0, .019, .35, .8); h2 = crowdhum(r, n, L); put(lp(h2 / rms(h2), 1500), 0, .012, .75, .9)
    for t0 in (1.7, 9.9):                                        # smith, two short bouts of hammering
        for k in range(r.integers(5, 8)): z = hit(r, N(.7), (np.array([1850, 2960, 4120, 5630, 7010]) * r.uniform(.995, 1.005, 5), np.array([.16, .12, .09, .06, .04]), np.array([1, .8, .5, .4, .2]) * r.uniform(.6, 1, 5)), .15, 2, 1, .2, .2); put(lp(z, 5000), t0 + k * .62 + r.uniform(-.03, .03), .13 * r.uniform(.6, 1), .2, .8)
    for t0, p in ((3.2, .8), (6.4, .6), (12.6, .3), (15.1, .85), (17.8, .5)):
        z = woodhit(r, N(.4), r.uniform(120, 260), .04); put(lp(z, 2600), t0 + r.uniform(-.3, .3), .13 * r.uniform(.5, 1), p, .85)
    cart = resonate(dust(N(5), r, 60 * bump(N(5), 2.5, 1.0), 2), modes(r, 160, 2600, 16, .03, .5, -.4)) * bump(N(5), 2.5, 1.1); put(unit(cart), 12.2, .085, .45, .7)
    put(gullcall(r, 3), 5.0, .055, .15, .85); put(gullcall(r, 2), 15.8, .038, .9, .9)
    b = belltone(r, N(6), 233, .8); put(lp(b, 2500), 10.6, .055, .7, .95); put(lp(belltone(r, N(6), 233, .8), 2500), 12.9, .048, .7, .95)
    put(unit(shaped(n, r, [(200, -30), (3000, 0), (7000, -6), (14000, -20)]) * np.clip(lfo(n, r, .6) - .7, 0, 1)), 0, .012, .55, .8)
    return out + dry + croom(wet, "airy", 3, 0) * 1.3
@snd("S_Amb_Water_Loop", "world", -10, loop=True, stereo=True)
def _(r, i):
    n = LN(12.0); o = []
    for c in range(2):
        q = rng("water", c); lap = np.clip(.35 + .5 * lfo(n, q, .7), .03, 1.5); b = bubbles(n, q, 2600, 260, 2600, env=lap, wrap=True); d = bubbles(n, q, 500, 1200, 5200, env=lap ** 2, wrap=True)
        w = shaped(n, q, [(60, -18), (200, -4), (450, 0), (1500, -9), (5000, -20), (12000, -40)]) * lap; o.append(.13 * b / rms(b) + .05 * d / rms(d) + .045 * w)
    return croom(np.array(o), "airy", -7)
@snd("S_Fall_Loop", "world", -8, loop=True)
def _(r, i):
    n = LN(6.0); a = 1 + .16 * lfo(n, r, 1.3); x = tvn(n, r, lambda f, t: curve(f, [(30, -10), (90, -1), (350, 0), (1200, -3), (3500, -7), (8000, -14), (16000, -28)]), wrap=True) * a * (1 + .12 * lfo(n, r, 11))
    b = bubbles(n, r, 5200, 160, 2400, wrap=True); g = resw(dust(n, r, 1500 * np.clip(1 + .8 * lfo(n, r, 6), 0, 3), 4), modes(r, 700, 6000, 16, .004)); return .22 * x + .13 * b / rms(b) + .05 * g / rms(g)
@snd("S_Wheel_Loop", "world", -8, loop=True)
def _(r, i):
    n = LN(8.0); L = n / SR; x = np.zeros(n); P = 8
    for k in range(P):                                           # paddles enter the water, the axle groans, wood knocks
        t0 = (k + r.uniform(-.05, .05)) * L / P; add(x, splash(r, N(1.3), 2.2, count=520, f=(200, 2200)), t0, .42 * r.uniform(.7, 1), True); add(x, woodhit(r, N(.5), r.uniform(62, 85), .09), t0 + .12, .5 * r.uniform(.6, 1), True)
        add(x, bubbles(N(1.0), r, 90, 500, 3200, env=np.exp(-T(N(1.0)) / .5)), t0 + .45, .35, True)
    for k in range(4): add(x, creak(r, N(1.3), r.uniform(26, 36), 1.5), (k + .4 + r.uniform(-.1, .1)) * L / 4, .30 * r.uniform(.6, 1), True)
    w = shaped(n, r, [(60, -14), (250, 0), (1000, -4), (4000, -12), (12000, -30)]) * (1 + .3 * lfo(n, r, 1.5)); rum = shaped(n, r, [(25, -10), (50, 0), (110, -8), (300, -40)]) * (1 + .4 * lfo(n, r, 1)); return croom(x + .05 * w + .05 * rum, "street", -11)
@snd("S_Lift_Loop", "world", -9, loop=True)
def _(r, i):
    n = LN(4.0); t = T(n); j = lfo(n, r, 2); mot = harm(PI2 * cyc(58, n) * t + j, [1, .8, .6, .5, .35, .4, .2, .2, .15, .1, .1, .08], r) * (1 + .12 * np.sin(PI2 * cyc(7, n) * t)); mesh = harm(PI2 * cyc(406, n) * t + 4 * j, [1, .4, .5, .2, .15], r) * (1 + .3 * lfo(n, r, 18))
    ch = np.zeros(n); K = 28
    for k in range(K): add(ch, clack(r, N(.12), r.uniform(500, 700), 7000, 16, .022, (210, .02, 1), .4, 3, 4), (k + r.uniform(-.06, .06)) * n / SR / K, r.uniform(.5, 1), True)
    rol = resw(dust(n, r, 900, 3), modes(r, 220, 4000, 16, .015, .5, -.4)); st = shaped(n, r, [(500, -20), (2500, 0), (7000, -6), (14000, -22)]) * np.clip(.35 + .5 * lfo(n, r, 1.1), 0, 1.4)
    return croom(.12 * mot / rms(mot) + .03 * mesh / rms(mesh) + .30 * ch + .06 * rol / rms(rol) + .03 * st, "close", -5)
@snd("S_Lift_Stop", "world", -5)
def _(r, i): n = N(1.5); return room(seq(n, (0, .25, servo(r, N(.5), 60, 330, .0, .16)), (.17, 1, clack(r, N(.7), 210, 6000, 24, .1, (85, .05, 1.5), .9, 5, 10)), (.185, .7, sole(r, N(.3), 55)), (.29, .35, clack(r, N(.4), 380, 7000, 18, .05)), (.3, .35, unit(tvn(N(1.0), r, lambda f, q: peakf(f, 3600, 1.2) * np.exp(-q / .22) * np.clip(q / .02, 0, 1)))), (.36, .22, clack(r, N(.3), 900, 8000, 14, .03))), "street", -9, .5)


def belltone(r, n, f0, bright=1.0):
    """church bell: hum, prime, tierce, quint, nominal ... each a beating doublet; brightness fades first"""
    q = np.array([.5, 1, 1.183, 1.506, 2.0, 2.514, 2.662, 3.011, 4.166, 5.433, 6.796, 8.215]); ta = np.array([7.5, 4.2, 3.6, 2.2, 2.6, 1.2, 1.1, 1.0, .7, .45, .3, .2]) * (220 / f0) ** .5; a = np.array([.55, .8, .75, .35, 1, .45, .4, .5, .42, .3, .2, .12]) * np.r_[np.ones(4), np.full(8, bright)]
    f = np.r_[f0 * q, f0 * q * (1 + r.uniform(.0008, .0035, 12))]; md = (f, np.r_[ta, ta * .85], np.r_[a, a * r.uniform(.35, .8, 12)]); x = modal(n, *md, ph=r.uniform(0, 6, 24)); x = sg.fftconvolve(x, contact(r, .5, 2, 3, .3))[:n]
    return unit(x) + .25 * hit(r, n, modes(r, 700, 7000, 14, .04, .4, -.2), .4, 3, 4, .3, .4)


@snd("S_Bell", "world", -5, tail=.35)
def _(r, i): return room(belltone(r, N(8.5), 174.6), "basin", -8, .6)
@snd("S_Steam", "world", -7, tail=.3)
def _(r, i): return room(steam(r, N(1.7), .55, .8), "street", -12, .5)
@snd("S_Gate_Loop", "world", -7, loop=True)
def _(r, i):
    n = LN(5.0); x = np.zeros(n); L = n / SR; rum = shaped(n, r, [(22, -8), (45, 0), (120, -4), (400, -18), (1500, -36)]) * (1 + .35 * lfo(n, r, 3)); K = 15
    for k in range(K): add(x, clack(r, N(.6), r.uniform(170, 230), 5200, 22, .07, (95, .04, 1.4), .9, 5, 9), (k + r.uniform(-.07, .07)) * L / K, r.uniform(.5, 1), True)
    for k in range(3): add(x, unit(resonate(creak(r, N(1.7), r.uniform(28, 44), 1.6), modes(r, 130, 3000, 20, .06, .5, -.3))), (k + r.uniform(0, .4)) * L / 3, .45, True)
    gr = resw(dust(n, r, 1600 * (1 + .4 * lfo(n, r, 4)), 3), modes(r, 160, 3500, 20, .02, .5, -.35)); wt = shaped(n, r, [(150, -14), (500, 0), (2000, -5), (7000, -18)]) * (1 + .3 * lfo(n, r, 2)); return croom(.60 * x + .075 * rum + .07 * gr / rms(gr) + .035 * wt, "street", -8)
@snd("S_Lever", "world", -6)
def _(r, i): n = N(1.0); return room(seq(n, (0, .5, clack(r, N(.2), 700, 8000, 16, .02, (260, .02, 1))), (.03, .35, creak(r, N(.34), 70, 1.7)), (.06, .35, gears(r, N(.3), 34, .1, 1300, .012)), (.37, 1, clack(r, N(.5), 300, 8000, 24, .07, (130, .04, 1.5), .5, 6, 7)), (.4, .3, clack(r, N(.3), 1200, 9000, 14, .03))), "indoor", -8, .5)
@snd("S_Alarm_Loop", "world", -7, loop=True)
def _(r, i):
    n = LN(6.0); t = T(n); L = n / SR; u = .5 - .5 * np.cos(PI2 * 2 * t / L); u = u ** .8; f = 250 + 260 * u; f *= cyc(np.mean(f), n) / np.mean(f); j = .25 * lfo(n, r, 6)          # hand cranked rotor siren, two sweeps
    tab = table(np.array([[1, .75, .55, .42, .3, .24, .17, .13, .1, .08, .06, .05][k] * np.r_[np.ones(12)][k] for k in range(12)])[None] * 1.0, r); x = 0
    for q, g in ((1, 1), (1.2, .7)): ph = np.cumsum(f * q) / SR; ph *= round(ph[-1] + f[0] * q / SR) / (ph[-1] + f[0] * q / SR); x = x + g * look(tab, ph + j / 6)
    x = clip(unit(x), 1.5) * (.35 + .65 * u) + .10 * shaped(n, r, [(200, -20), (900, 0), (3000, -6), (9000, -26)]) * (.3 + u); x = ceq(x, [(150, -14), (400, 0), (1100, 3), (2600, 0), (5000, -10), (14000, -34)]); bl = np.zeros(n); K = 36
    for k in range(K): add(bl, hit(r, N(.5), (np.array([1105, 1730, 2480, 3370, 4460, 6100]) * r.uniform(.998, 1.002, 6), np.array([.18, .14, .1, .08, .05, .03]), np.array([1, .9, .8, .5, .35, .2]) * r.uniform(.5, 1, 6)), .2, 2, 1, .2, .3), (k + r.uniform(-.05, .05)) * L / K, r.uniform(.6, 1), True)
    return croom(.55 * x + .22 * bl, "street", -5)
@snd("S_Target", "world", -6, 2)
def _(r, i): n = N(.95); f = [780, 930][i]; return room(seq(n, (0, 1, hit(r, n, (f * np.array([1, 1.006, 1.83, 2.71, 2.74, 3.9, 5.2, 7.3]), np.array([.26, .24, .17, .12, .11, .07, .05, .03]), np.array([1, .7, .8, .6, .4, .35, .25, .15])), .16, 3, 2, .35, .4)), (0, .4, clack(r, N(.12), 900, 8000, 14, .012, (230, .016, 1))), (.12, .14, clack(r, N(.2), 1200, 8000, 12, .02))), "street", -12, .3)


def gullcall(r, k):
    """herring gull like: harmonic cry, fast rise then long fall, nasal formants, rasp"""
    y = np.zeros(N(.62 * k + .5)); t0 = 0
    for j in range(k):
        L = r.uniform(.3, .46) * (1 - .06 * j); m = N(L); t = T(m) / L; fp = r.uniform(1080, 1330) * (1 - .05 * j); f = fp * np.interp(t, [0, .12, .3, .7, 1], [.62, 1.0, .96, .74, .55]) * (1 + .018 * lfo(m, r, 28)); a = np.interp(t, [0, .06, .3, .75, 1], [0, 1, .85, .5, 0])
        v = harm(phase(f), [.55, 1, .8, .55, .4, .22, .14, .08, .05], r) * a * (1 + .35 * lfo(m, r, 110)); v = eq(v, [(300, -18), (900, -3), (1900, 3), (3200, 2), (4800, -8), (12000, -30)]) + .05 * bp(wn(m, r), 1500, 6000) * a; add(y, unit(v), t0, r.uniform(.75, 1) * (1 - .1 * j)); t0 += L + r.uniform(.07, .16)
    return y


@snd("S_Gulls", "world", -8, 2, tail=.2)
def _(r, i): x = np.zeros(N(3.4)); add(x, gullcall(r, [4, 3][i]), 0, 1); add(x, gullcall(r, 2), [1.2, .7][i], .3); return room(x, "basin", -10, .8)


# ===================================================================== UI (brass, wood, plucked metal tongues)
def tongue(r, n, f, tau=.35, bright=1.0):
    """kalimba / music box tongue: clamped-free bar 1 : 6.27 : 17.5 + body"""
    x = modal(n, [f, f * 1.004, f * 2.01, f * 6.27, f * 11.1], [tau, tau * .9, tau * .35, tau * .16, .012], [1, .35, .14, .22 * bright, .1 * bright]); return unit(sg.fftconvolve(x, contact(r, .35, 1, .5, .3))[:n]) + .12 * woodhit(r, n, 330, .014)
def st(x, p=0.0): return np.array([x * np.cos((p + 1) * np.pi / 4), x * np.sin((p + 1) * np.pi / 4)]) * 1.41
def notes(r, n, L):
    o = np.zeros((2, n))
    for t, x, p, g in L:
        for c, q in enumerate(st(x, p)): add(o[c], q, t, g)
    return o


@snd("S_UI_Hover", "ui", -14, stereo=True)
def _(r, i): return room(notes(r, N(.12), [(0, clack(r, N(.06), 2400, 9000, 8, .006, (620, .009, .8), .3, 1, .5, .1), 0, 1)]), "airy", -24, .15)
@snd("S_UI_Click", "ui", -10, stereo=True)
def _(r, i): return room(notes(r, N(.2), [(0, clack(r, N(.1), 1500, 9000, 12, .01, (330, .014, 1.1), .3), -.1, 1), (.028, clack(r, N(.1), 2300, 9000, 10, .01, (520, .01, .6)), .15, .6)]), "airy", -22, .2)
@snd("S_UI_Confirm", "ui", -9, stereo=True)
def _(r, i): return room(notes(r, N(1.1), [(0, clack(r, N(.1), 1700, 9000, 12, .01, (350, .012, 1)), 0, .4), (.012, tongue(r, N(1), 587.3), -.25, .7), (.105, tongue(r, N(.9), 880), .25, .8), (.108, tongue(r, N(.9), 440, .25), 0, .3)]), "airy", -12, .5)
@snd("S_UI_Fail", "ui", -9, stereo=True)
def _(r, i): return room(notes(r, N(.6), [(0, woodhit(r, N(.25), 150, .03), -.1, 1), (.13, woodhit(r, N(.3), 118, .035), .1, .9), (0, unit(pluck(N(.4), r, 116.5, .3, .3, .2, .25)), -.2, .4), (.13, unit(pluck(N(.4), r, 103.8, .35, .3, .2, .25)), .2, .45)]), "airy", -18, .3)
def horn(r, n, f, a, det=(.997, 1, 1.004), slow=1.0):
    y = 0
    for d in det: y = y + reed(r, phase(f * d * (1 - .02 * np.exp(-T(n) / .03)) * (1 + .0025 * lfo(n, r, 5))) + r.uniform(0, 6), .12 + .5 * a ** 1.4) * a
    return unit(eq(y, [(60, -4), (250, 1), (500, 3), (1200, 0), (3000, -8), (9000, -34)]))
def sw(n, at, su, re): t = T(n); L = n / SR; return np.interp(t, [0, at, max(at + .01, L - re), L], [0, 1, su, 0])
@snd("S_Rank_Up", "ui", -6, stereo=True, tail=.25)
def _(r, i):
    L = [(k * .085, tongue(r, N(1.4), f, .5), -.5 + .25 * k, .5 + .05 * k) for k, f in enumerate((587.3, 740, 880, 1174.7, 1480))]
    for f, p in ((146.8, -.3), (220, 0), (293.7, .3), (370, -.15)): L.append((.33, horn(r, N(1.2), f, sw(N(1.2), .05, .75, .5)), p, .3))
    L += [(.33, membrane(N(.9), r, 88, .2, .5), 0, .6), (.34, belltone(r, N(2), 587.3, .7), .2, .22)]; return room(notes(r, N(2.4), L), "hall", -9, 1.2)
@snd("S_Wave", "ui", -5, stereo=True, tail=.25)
def _(r, i):
    L = [(t, membrane(N(1), r, 62, .28, .55), p, g) for t, p, g in ((0, -.15, 1), (.24, .2, .55), (.36, -.2, .65), (.6, 0, 1))]
    for t, d, f in ((0, .55, 146.8), (.6, 1.5, 220), (.6, 1.5, 146.8), (.6, 1.5, 73.4)): L += [(t, horn(r, N(d), f, sw(N(d), .06, .8, .4 * d)), p, .34) for p in (-.35, .35)]
    return room(notes(r, N(2.6), L), "hall", -7, 1.6)
@snd("S_Hurt", "ui", -6, stereo=True, tail=.25)
def _(r, i):
    n = N(.6); t = T(n); x = 1.1 * sole(r, n, 58) + .5 * skin(r, n, 160, .02, .5) + .5 * unit(bp(wn(n, r), 180, 1400) * dec(n, .035, .001)); ear = modal(n, [2790, 2811, 4180], [.16, .15, .1], [1, .8, .4], [0, 1, 2]) * np.clip(t / .03, 0, 1)
    br = tvn(n, r, lambda f, q: (peakf(f, 900, .5) + .5 * peakf(f, 2400, .5)) * np.exp(-.5 * ((q - .16) / .06) ** 2)); return room(np.array([x + .02 * ear + .22 * unit(br), x + .016 * ear + .2 * unit(br)]), "airy", -16, .3)
@snd("S_Heart_Loop", "ui", -8, loop=True, stereo=True)
def _(r, i):
    n = LN(1.6); x = np.zeros(n)
    for b, g in ((0, 1), (n / SR / 2, .93)):
        for t0, f, q, w in ((.03, 46, 1, .05), (.265, 60, .68, .036)):
            m = N(.34); t = T(m); th = np.sin(PI2 * (f * t + f * .5 * .03 * (1 - np.exp(-t / .03))) ) * (1 - np.exp(-t / .008)) * np.exp(-t / w); no = lp(bp(wn(m, r), 45, 260), 220) * (1 - np.exp(-t / .01)) * np.exp(-t / (w * .7)); add(x, th + .5 * unit(no), b + t0 + r.uniform(-.004, .004), g * q, True)
    a = shaped(n, r, [(40, -10), (120, 0), (400, -14), (1500, -40)]) * .012; return croom(np.array([x + a, x + np.roll(a, 9000)]), "airy", -20)
@snd("S_Low", "ui", -10, stereo=True, tail=.25)
def _(r, i): return room(notes(r, N(1.0), [(0, clack(r, N(.12), 1900, 10000, 12, .012, (420, .012, .9)), -.2, .7), (.16, clack(r, N(.12), 1700, 10000, 12, .012, (380, .012, .9)), .2, .8), (0, unit(pluck(N(.9), r, 146.8, .6, .4, .15, .2)), -.2, .5), (.16, unit(pluck(N(.8), r, 155.6, .7, .4, .15, .2)), .2, .5)]), "airy", -14, .5)
@snd("S_Heal", "ui", -9, stereo=True, tail=.3)
def _(r, i):
    n = N(1.5); t = T(n); L = [(.05 + .11 * k, tongue(r, N(1.2), f, .55, .5), (-.4, .3, -.1, .4)[k], .4) for k, f in enumerate((440, 587.3, 659.3, 880))]; a = np.sin(np.pi * np.clip(t / 1.45, 0, 1)) ** 1.5
    o = notes(r, n, L)
    for c in range(2): br = tvn(n, r, lambda f, q: peakf(f, 500 + 1500 * np.sin(np.pi * np.clip(q / 1.45, 0, 1)), .6)); o[c] += .18 * unit(br * a) + .16 * unit(sum(reed(r, phase(f * (1 + .003 * lfo(n, r, 4))) + r.uniform(0, 6), .12 * a) for f in (146.8, 220, 293.7, 440)) * a)
    return room(o, "hall", -9, 1.0)


# ===================================================================== STYLE (dash, focus, deflect, kick, H5, L8, T1, V4)
D2F = 73.416 * .94                                               # D2 as it sounds while the focus slows the music to 0.94
def tear(r, n, env, f=(1600, 9500), dens=8000, rate=160):
    """silk or air being torn: very dense fibre snaps, the density flutters"""
    a = env * np.clip(.6 + .8 * lfo(n, r, rate), 0, 3)
    return unit(unit(resonate(dust(n, r, dens * env + 1, 2.2), modes(r, f[0], f[1], 16, .0016, .2, .1)) * a) + .4 * unit(bp(wn(n, r), *f) * a * env))
def arcs(r, n, env, hum=100.0, f=(2000, 12000), dens=3200):
    """electric discharge: random snaps gated by a supply frequency"""
    gate = np.clip(np.sin(phase(hum * (1 + .05 * lfo(n, r, 9)), n)), 0, 1) ** 5; e = dust(n, r, dens * env * (.06 + gate) + .01, 3.2) * env ** .5
    return unit(resonate(e, modes(r, f[0], f[1], 16, .0015, .2, .15)) + 1.2 * hp(e, 3500))
def drop(n, f0, f1, tau, gl, drive=1.2, att=.0012):
    """falling sub tone; the drive adds overtones that small speakers can show"""
    t = T(n); return clip(np.sin(PI2 * (f1 * t + (f0 - f1) * gl * (1 - np.exp(-t / gl)))), drive) * (1 - np.exp(-t / att)) * np.exp(-t / tau)
def wire(r, n, f, env, K=11, tilt=.6, B=.0011):
    """singing wire: stiff string partials on a pitch curve, every partial a beating pair"""
    f = np.broadcast_to(f, (n,)); p = phase(f); y = np.zeros(n)
    for k in range(1, K + 1):
        q = k * np.sqrt(1 + B * k * k)
        if np.max(f) * q < 19000: y += k ** -tilt * r.uniform(.5, 1) * (np.sin(q * p + r.uniform(0, 6)) + .6 * np.sin(q * 1.0027 * p + r.uniform(0, 6)))
    return y * env
def saw(r, ph, b):
    """soft saw, b = brightness 0..1"""
    k = np.arange(1, 41); return look(table(np.array([k ** -1.0 / (1 + (k / (1.2 + 30 * q ** 1.5)) ** 4) for q in np.linspace(0, 1, 10)]), r), ph / PI2, b)


@snd("S_Dash", "foley", -6, 2, tail=.25)
def _(r, i):
    n = N(.44); t = T(n); c = [.046, .040][i]; air = whoosh(r, n, c, [.026, .022][i], [420, 520][i], [3300, 4000][i], .75, .7); rip = tear(r, n, np.where(t < c, bump(n, c, .013), np.exp(-(t - c) / .045)), (1500, 10500), 9000, 210)
    trail = unit(tvn(n, r, lambda f, q: peakf(f, 2600 * np.exp(-q / .16) + 420, .7) * np.clip((q - .03) / .03, 0, 1) * np.exp(-q / .085), nfft=512, hop=128))
    return room(clip(seq(n, (0, 1, air), (0, .62, rip), (0, .4, trail), (.006, .30, drop(N(.3), [190, 215][i], 62, .055, .022, 1.6, .004)), (.012, .22, cloth(r, N(.25), bump(N(.25), .06, .035), 500, 5000))), 1.2), "street", -14, .22)
@snd("S_AirJump", "foley", -6, tail=.25)
def _(r, i):
    n = N(.46); t = T(n); up = whoosh(r, n, .055, .034, 480, 2300, .55, .35); f = 300 + 330 * np.clip(t / .12, 0, 1) ** .7                     # puff, then the vortex ring sings upwards
    ring = tvn(n, r, lambda f, q: (peakf(f, 420 + 520 * np.clip(q / .14, 0, 1), .09, 3) + .5 * peakf(f, 1260 + 1500 * np.clip(q / .14, 0, 1), .07, 3)) * np.clip(q / .02, 0, 1) * np.exp(-q / .08), nfft=1024, hop=128)
    return room(seq(n, (0, .6, drop(N(.25), 165, 78, .04, .015, 1.4, .002)), (0, .5, unit(bp(wn(N(.08), r), 500, 6000) * dec(N(.08), .012, .001))), (.004, 1, up), (.012, .55, unit(ring)), (.012, .12, harm(phase(f), [1, .3, .1]) * dec(n, .06, .012))), "street", -15, .22)
@snd("S_Focus_In", "ui", -7, stereo=True, tail=.2)
def _(r, i):
    n = N(1.0); t = T(n); c = .235; e = np.where(t < c, np.clip(t / c, 0, 1) ** 2.6, np.exp(-(t - c) / .006)); out = []                    # the air is pulled away: swell, closing pitch, cut
    for k in range(2):
        q = rng("focusin", k); w = np.clip(1 - t / c, 0, 1) ** .7                                                                      # wide at first, mono at the cut
        a = lambda z: tvn(n, z, lambda f, u: peakf(f, 6200 * (520 / 6200) ** np.clip(u / c, 0, 1), .75) + .4 * peakf(f, 9000 * (1900 / 9000) ** np.clip(u / c, 0, 1), .25), nfft=512, hop=128)
        out.append(w * a(q) + (1 - w) * a(rng("focusin", "m")))
    x = np.array(out); x = x / np.max(np.abs(x * e)) * e; f = np.interp(t, [0, c, c + .12, 1], [73.4 * 2, 73.4 * 2, D2F * 2, D2F * 2])
    low = drop(n - N(c), 150, D2F, .16, .035, 1.8, .003); hum = harm(phase(f), [.8, .5, .28, .1]) * np.interp(t, [0, c, c + .05, 1], [0, 0, 1, 0]) ** 1.3; y = np.zeros(n); add(y, low, c, .42); y += .13 * hum; y += .05 * modal(n, [2205, 2212], [.2, .18], [1, .7]) * np.clip(1 - t / .3, 0, 1)
    return room(1.0 * x + y, "airy", -17, .3)
@snd("S_Focus_Out", "ui", -7, stereo=True, tail=.25)
def _(r, i):
    n = N(.8); t = T(n); out = []                                                                                                   # the air rushes back and opens to both sides
    for k in range(2):
        z = tvn(n, rng("focusout", k), lambda f, u: (peakf(f, 480 * (5200 / 480) ** np.clip(u / .2, 0, 1), .9) + .3 * peakf(f, 8000, .5) * np.clip(u / .12, 0, 1)) * np.clip(u / .05, 0, 1) ** 1.5 * np.exp(-np.maximum(u - .07, 0) / .1), nfft=512, hop=128); out.append(unit(z))
    f = np.interp(t, [0, .14, .8], [D2F * 2, 73.4 * 2, 73.4 * 2]); y = .5 * drop(n, 62, 92, .085, .05, 1.8, .003) + .2 * harm(phase(f), [.8, .6, .4, .25, .12]) * np.interp(t, [0, .06, .4, .8], [0, 1, .2, 0]); return room(.6 * np.array(out) + y, "airy", -14, .4)
@snd("S_Focus_Loop", "ui", -9, loop=True, stereo=True)
def _(r, i):
    n = LN(3.2); t = T(n); L = n / SR; p = np.zeros(n)
    for k in range(3):
        for d, g, w in ((.06, 1, .075), (.33, .6, .06)): u = (t - (k * L / 3 + d) + L / 2) % L - L / 2; p += g * np.exp(-.5 * (u / np.where(u < 0, w * .55, w * 1.5)) ** 2)     # soft double swell, 56 per minute
    out = []; w = 1 + .12 * lfo(n, r, .8); f = [cyc(D2F * k, n) for k in (1, 2, 3, 4, 6)]
    for c in range(2):
        q = rng("focusloop", c); x = sum(g * (np.sin(PI2 * fk * t + q.uniform(0, .7)) + .45 * np.sin(PI2 * (fk + SR / n) * t + q.uniform(0, 6))) * (.3 + s * p) for fk, g, s in zip(f, (.62, .85, .62, .46, .16), (.8, 1, 1, 1, .8)))
        out.append(x * w + .06 * shaped(n, q, [(90, -30), (260, 0), (480, -3), (1200, -18), (6000, -50)]) * (.4 + .6 * p) + .010 * shaped(n, q, [(1500, -30), (5200, 0), (7000, -8), (14000, -30)]))
    return croom(np.array(out), "airy", -18)
@snd("S_Dodge", "ui", -7, stereo=True, tail=.3)
def _(r, i):
    n = N(.75); t = T(n); c = .085; u = (t - c) * 26; A = 1 / np.sqrt(1 + u * u); dop = 1 / (1 + .32 * u / np.sqrt(1 + u * u))                       # the bolt passes from left to right, a glass edge rings
    x = unit(tvn(n, r, lambda f, q: peakf(f, 3600 * np.interp(q.ravel(), t, dop).reshape(q.shape), .5) * np.interp(q.ravel(), t, A).reshape(q.shape), nfft=256, hop=64)); x += .3 * harm(phase(1500 * dop), [1, .6, .5, .3, .2]) * A ** 1.3 * (1 + .5 * lfo(n, r, 180))
    pan = np.clip(.5 + .5 * np.tanh(u * .55), .04, .96); edge = modal(n, [1174.7, 1178.5, 1760, 2349.3, 3520, 5274], [.17, .16, .13, .1, .07, .04], [.7, .5, 1, .8, .45, .3]); y = np.zeros(n); add(y, unit(edge), c, .34); add(y, tear(r, N(.12), dec(N(.12), .02), (3500, 12000)), c - .004, .3); add(y, drop(N(.3), 170, 66, .05, .02, 1.5), c, .45)
    return room(np.array([x * np.cos(pan * np.pi / 2), x * np.sin(pan * np.pi / 2)]) * 1.2 + y, "airy", -13, .4)
@snd("S_Deflect", "gun", -5, 2, tail=.25)
def _(r, i):
    n = N(.85); t = T(n); f0 = [2349.3, 2093.0][i]; g = f0 * 2 ** (np.clip((t - .012) / [.20, .17][i], 0, 1) ** .8 * [.583, .75][i])                 # ping, then the energy runs away upwards
    ping = hit(r, N(.6), (f0 * np.array([.5, 1, 1.0035, 1.51, 2.02, 2.74, 3.63, 4.9]), np.array([.10, .15, .14, .1, .08, .055, .035, .02]), np.array([.35, 1, .7, .55, .65, .5, .4, .3])), .09, 3, 1.2, .35, .5)
    up = harm(phase(g), [1, .3, .16, .07]) * dec(n, .13, .01) + .5 * harm(phase(g * 1.498), [1, .2]) * dec(n, .1, .02); zip_ = unit(tvn(n, r, lambda f, q: peakf(f, 2600 * 2 ** (np.clip(q / .2, 0, 1) * 1.7), .3) * np.exp(-q / .07) * np.clip(q / .004, 0, 1), nfft=256, hop=64))
    return room(clip(seq(n, (0, 1, ping), (0, .5, clack(r, N(.16), [1500, 1300][i], 13000, 18, .018, (260, .016, .9), .12, 3, 1.5)), (.004, .34, unit(up)), (.002, .4, zip_), (0, .4, arcs(r, N(.2), dec(N(.2), .035), 180)), (0, .45, drop(N(.2), 230, 95, .03, .012, 1.5, .0005))), 1.3), "street", -11, .45)
@snd("S_Kick", "foley", -2, tail=.25)
def _(r, i):
    n = N(1.0); plate = hit(r, N(.8), modes(r, 215, 11000, 32, .13, .5, -.12), .28, 5, 7, .45, .5)
    x = seq(n, (0, .80, drop(N(.5), 190, 50, .075, .018, 2.6, .0008)), (0, .7, sole(r, N(.25), 96)), (0, 1.0, unit(bp(wn(N(.12), r), 260, 7500) * dec(N(.12), .014, .0002))), (.0015, 1.35, plate), (.004, .9, clack(r, N(.3), 620, 9500, 20, .03, (150, .03, 1.2), .3, 6, 9)), (.03, .16, spring(r, N(.4), 420, .08)), (.07, .2, unit(resonate(dust(N(.5), r, 260 * dec(N(.5), .1)), modes(r, 700, 7000, 14, .014)))), (.02, .22, whoosh(r, N(.4), .07, .05, 260, 1200, .7)))
    return room(clip(x, 1.8), "street", -10, .5)


def bright_note(r, n, f, tau=.22):
    """struck glass and steel, the voice of the trick and rank signals"""
    return unit(modal(n, [f, f * 1.0018, f * 2.003, f * 3.01, f * 5.43, f * 8.2], [tau, tau * .9, tau * .6, tau * .35, tau * .14, tau * .06], [1, .6, .5, .22, .25, .16])) + .3 * unit(tongue(r, n, f, tau, .8))
def stab(r, n, fs, su=.5, re=.2, b=.8):
    """short synthetic brass chord: detuned soft saws, filter snap"""
    t = T(n); L = n / SR; a = (1 - np.exp(-t / .004)) * (su + (1 - su) * np.exp(-t / .07)) * np.clip((L - t) / re, 0, 1) ** 1.3; q = np.clip(b * (.3 + .7 * np.exp(-t / .13)), 0, 1); y = 0
    for f in fs:
        for d in (.9957, .9985, 1.0015, 1.0046): y = y + saw(r, phase(f * d, n) + r.uniform(0, 6), q)
    return unit(clip(unit(y) * a, 1.6))
@snd("S_Trick", "ui", -7, stereo=True, tail=.25)
def _(r, i):                                                                                                                       # A - D, the leap of the combat motif, no third: fits every chord step of D minor
    n = N(.75); return room(notes(r, n, [(0, bright_note(r, N(.4), 880, .10), -.25, .55), (.062, bright_note(r, N(.65), 1174.7, .17), .2, 1), (.062, bright_note(r, N(.5), 1760, .11), .35, .4), (.062, bright_note(r, N(.4), 587.3, .12), -.1, .4),
        (0, tear(r, N(.09), bump(N(.09), .05, .014), (3500, 12000)), 0, .2), (.060, clack(r, N(.1), 2200, 11000, 12, .009, (420, .012, .9), .14, 2, .8), 0, .4)]), "airy", -14, .4)
def shine(r, n, c, w): return tvn(n, r, lambda f, q: peakf(f, 2500 * 2 ** (np.clip(q / c, 0, 1) * 1.6), .45) * np.where(q < c, np.exp(-.5 * ((q - c) / w) ** 2), np.exp(-(q - c) / (w * 1.4))), nfft=512, hop=128)
@snd("S_Rank_S", "ui", -5, stereo=True, tail=.25)
def _(r, i):
    h = .216; L = [(k * h / 3, bright_note(r, N(1.0), f, .16 + .03 * k), -.45 + .3 * k, .32 + .06 * k) for k, f in enumerate((587.3, 698.5, 880, 1174.7))]                              # D F A D on the sixteenth triplets of the combat tempo, landing on a D minor stab
    L += [(h, stab(r, N(.95), (146.8, 220, 293.7, 349.2, 440), .45, .55, .85), p, .5) for p in (-.55, .55)] + [(h, drop(N(.7), 180, 73.4, .17, .03, 2.0), 0, .95), (h, membrane(N(.9), r, 74, .2, .8), 0, .5), (h, unit(bp(wn(N(.3), r), 900, 11000) * dec(N(.3), .035, .0005)), 0, .3), (h, bright_note(r, N(1.3), 1174.7, .32), .1, .3)]
    for p in (-.7, .7): L.append((0, unit(shine(r, N(.6), h, .07)), p, .28))
    return room(notes(r, N(1.6), L), "hall", -11, .9)
@snd("S_Rank_SS", "ui", -5, stereo=True, tail=.25)
def _(r, i):
    h = .324; L = []                                                                                                               # B flat - C - D over three dotted steps: the heroic cadence of the minor key, open fifth on top
    for t0, d, fs, g in ((0, .26, (116.5, 174.6, 233.1, 293.7, 349.2), .42), (h / 2 * 1, .20, (130.8, 196, 261.6, 329.6, 392), .46), (h, 1.7, (146.8, 220, 293.7, 440, 587.3, 659.3), .58)):
        L += [(t0, stab(r, N(d), fs, .6, .06 if d < 1 else 1.1, .9), p, g) for p in (-.6, .6)] + [(t0, drop(N(.25 if d < 1 else 1.1), fs[0] * 2, fs[0] / 2 if d > 1 else fs[0], .06 if d < 1 else .30, .03, 2.0), 0, .55 if d < 1 else 1.1), (t0, membrane(N(.9), r, 70, .2, .8), 0, .3 if d < 1 else .7)]
    L += [(h + .054 * k, bright_note(r, N(1.6), f, .30), (-.5, .5)[k % 2] * (1 - k * .08), .34) for k, f in enumerate((587.3, 698.5, 880, 1046.5, 1174.7, 1396.9, 1760, 2349.3))]
    L += [(h, unit(bp(wn(N(1.3), r), 3500, 15000) * dec(N(1.3), .28, .001)), p, .20) for p in (-.8, .8)] + [(h, unit(horn(r, N(1.9), f, sw(N(1.9), .05, .8, 1.0))), p, .26) for f, p in ((146.8, -.4), (220, .4), (293.7, 0))]
    for p in (-.8, .8): L.append((0, unit(shine(r, N(.9), h, .11)), p, .3))
    return room(notes(r, N(2.6), L), "hall", -9, 1.3)


@snd("S_H5_Fire", "gun", -1, 3, tail=.3)
def _(r, i):                                                                                                                       # 18 shots a second: dry, high, over quickly; a coil snap instead of a brass clatter
    n = N(.42); t = T(n); f = [1.0, 1.035, .967][i]; x = blast(r, n, .25 * r.uniform(.95, 1.06), (.55, .0055), (.42, .0105), (.20, .018), .62, 158 * f, .023, .35); z = harm(phase((700 + 5200 * np.exp(-t / .0065)) * f), [1, .45, .25, .12]) * dec(n, .013, .0003)
    x = clip(unit(x) * 1.25, 2.0) + .20 * z; y = x + dB(-14) * sg.fftconvolve(lp(x, 7000, 1), IR("street"))[:n] / .4; add(y, clack(r, N(.07), 2300 * f, 11500, 12, .007, (620, .008, .6), .12, 2, .8), .017, .09); add(y, arcs(r, N(.08), dec(N(.08), .012), 240, (3500, 13000)), .002, .10); return y * np.exp(-np.maximum(t - .10, 0) / .09)
@snd("S_H5_Lock", "gun", -12)
def _(r, i):
    n = N(.17); y = np.zeros(n)
    for t0, f, g in ((0, 1760, .7), (.042, 2349.3, 1)): m = N(.09); add(y, harm(phase(f, m), [1, .12, .16, .05]) * dec(m, .014, .0012), t0, g)
    add(y, clack(r, N(.05), 3200, 11000, 8, .005, (900, .006, .5), .1, 1, .4), .041, .25); return room(y, "close", -14, .06)
@snd("S_L8_Charge", "gun", -6, tail=.008)
def _(r, i):                                                                                                                       # exactly 0.38 s = ChargeTime; starts from nothing (the game plays it as a loop) and is cut off by the shot
    n = N(.38); t = T(n); u = t / .38; f = 146.8 * 2 ** (3.5 * u ** 1.25); k = np.cumsum(9 + 24 * u ** 1.4) / SR; pulse_ = .72 + .28 * np.cos(PI2 * k) ** 3                              # seven coils take over one after the other
    coil = saw(r, phase(f), np.clip(.25 + .7 * u, 0, 1)) + .7 * saw(r, phase(f * 1.506), np.clip(.15 + .7 * u, 0, 1)) + .5 * saw(r, phase(f * .5), .5 * u); wh = harm(phase(2349 * 2 ** (1.75 * u ** 1.1)), [1, .3, .1]) * u ** 1.4 * (1 + .35 * np.sin(phase(100 + 260 * u)))
    hiss = unit(tvn(n, r, lambda q, z: peakf(q, 900 * 2 ** (3.3 * np.clip(z / .38, 0, 1)), .5) * np.clip(z / .38, 0, 1) ** 1.8, nfft=512, hop=128)); hum = harm(phase(55 * 2 ** (1.0 * u)), [.5, 1, .7, .5, .3, .2]) * (.35 + .65 * u)
    return clip((.62 * unit(coil) * pulse_ + .20 * unit(wh) + .34 * hiss + .15 * unit(hum)) * (.03 + .97 * u ** 1.5) + .26 * arcs(r, n, u ** 2.2, 200, (2500, 12000), 2600) * u, 1.5)
@snd("S_L8_Fire", "gun", -1, 2, tail=.3)
def _(r, i):
    n = N(2.7); t = T(n); x = blast(r, n, 1.15, (.62, .017), (.66, .036), (.34, .075), .55, 70, .07, 1.2, .0001); tz = .0012                              # thunder: one sharp shock, then a torn cluster of later arrivals
    for k in range(26):
        tz += .0011 * 1.17 ** k * r.uniform(.5, 1.5); m = N(.0003 + .00022 * k * r.uniform(.6, 1.3)) + 4
        if tz < .14: add(x, lp(np.r_[np.linspace(1, -1, m), np.zeros(120)], 12500 * .93 ** k, 1), tz, 1.5 * .90 ** k * r.choice([-1, 1]) * r.uniform(.5, 1))
    x = clip(unit(x) * 1.35, 2.8); sub = drop(n, [158, 146][i], [31, 29][i], .36, .105, 2.4, .0025); roll = lp(wn(n, r), 210, 2) * np.clip(t / .09, 0, 1) * np.exp(-t / .55) * np.clip(1 + .9 * lfo(n, r, 7), .1, 3)
    env = np.clip((t - .02) / .05, 0, 1) * np.clip(1 + .9 * lfo(n, r, 13), 0, 3); el = unit(clip(arcs(r, n, env * np.exp(-t / .9), [100, 120][i], (1800, 11000), 5200), 5.0) * np.clip((t - .02) / .05, 0, 1) * np.exp(-t / .26)); rail = modal(n, np.array([587.3, 592, 1187, 1760, 2673, 4130, 6200]) * [1, 1.06][i], [.42, .4, .3, .24, .16, .1, .05], [.6, .5, 1, .7, .6, .4, .3], [0, 1, 2, 3, 4, 5, 6])
    fall = harm(phase((160 + 3300 * np.exp(-t / .10)) * [1, 1.05][i]), [1, .5, .35, .2, .12]) * dec(n, .15, .004) * (1 + .5 * np.sin(phase(100, n)))
    y = x + .46 * sub + .15 * unit(roll) + .50 * el + .085 * unit(rail) * np.clip(t / .01, 0, 1) + .19 * unit(fall); return y + dB(-6) * sg.fftconvolve(lp(x + .30 * el, 6500, 1), IR("basin"))[:n] / .4 + dB(-9) * sg.fftconvolve(hp(x, 170), IR("street"))[:n] / .4
@snd("S_CellIn", "gun", -6)
def _(r, i):
    n = N(.62); t = T(N(.42)); f = np.interp(t, [0, .05, .051, .11, .111, .2, .42], [220, 220, 330, 330, 440, 587, 587]); pw = saw(r, phase(f), .5 * np.ones(len(t))) * np.interp(t, [0, .01, .22, .42], [0, 1, .7, 0]) * (1 + .3 * np.sin(phase(100, len(t))))
    return mech(r, seq(n, (0, .4, slide(r, N(.07), 0, .045, 1, (900, 6000), .8)), (.040, 1, clack(r, N(.24), 640, 10500, 22, .020, (185, .026, 1.5), .35, 5, 4)), (.050, .5, clack(r, N(.12), 2000, 11500, 12, .010, (0, 0, 0))), (.048, .30, arcs(r, N(.1), dec(N(.1), .018), 200)), (.115, .55, clack(r, N(.16), 1250, 10000, 16, .014, (330, .016, 1))), (.12, .20, unit(pw)), (.05, .3, drop(N(.2), 140, 72, .04, .02))))
@snd("S_CellOut", "gun", -7)
def _(r, i):
    n = N(.6); t = T(N(.34)); f = 660 * np.exp(-t / .13) + 90; pw = saw(r, phase(f), np.clip(.7 - 1.6 * t, .05, 1)) * np.interp(t, [0, .006, .34], [0, 1, 0]) ** 1.4 * (1 + .3 * np.sin(phase(100, len(t))))
    return mech(r, seq(n, (0, .85, clack(r, N(.14), 1500, 10500, 16, .012, (420, .014, 1), .2, 3, 2)), (.004, .30, unit(pw)), (.008, .35, unit(tvn(N(.2), r, lambda f, q: peakf(f, 3800, 1) * np.exp(-q / .04), nfft=512, hop=128))), (.03, .7, slide(r, N(.24), .005, .19, 1, (800, 5600), .35)), (.20, .6, clack(r, N(.18), 580, 8000, 18, .02, (240, .022, 1.1), .5))))


@snd("S_T1_Draw", "gun", -8, tail=.3)
def _(r, i):
    n = N(1.15); t = T(n); v = np.interp(t, [0, .02, .16, .235, .25], [0, .5, 1, .8, 0]); md = modes(r, 1300, 12500, 20, .012, .3, 0); sc = unit(scrape(n, r, v, md, 3600, (2200, 11000)) * (.35 + .65 * np.clip(t / .2, 0, 1)))
    f = 587.3 * (1 + .012 * np.exp(-np.maximum(t - .24, 0) / .05)); sing = wire(r, n, f, np.clip((t - .10) / .13, 0, 1) ** 2 * np.exp(-np.maximum(t - .24, 0) / .24), 10, .15); ring = modal(n - N(.24), [2349.3, 2357, 3987, 5710, 8350], [.30, .28, .18, .12, .07], [1, .8, .6, .45, .3])
    return room(seq(n, (0, .45, clack(r, N(.12), 1500, 10000, 14, .012, (420, .014, .8))), (0, .8, sc), (0, .32, unit(sing)), (.24, .42, unit(ring)), (.238, .35, clack(r, N(.1), 2600, 12000, 12, .012, (0, 0, 0))), (.10, .35, whoosh(r, N(.5), .15, .05, 500, 2600, .6, .4))), "close", -9, .2)
@snd("S_T1_Swing", "gun", -6, 3, tail=.25)
def _(r, i):
    n = N(.46); t = T(n); c = [.115, .13, .10][i]; w = [.036, .042, .030][i]; v = np.where(t < c, np.exp(-.5 * ((t - c) / w) ** 2), np.exp(-.5 * ((t - c) / (w * .85)) ** 2)); f = [587.3, 523.3, 698.5][i] * (.80 + .30 * v - .10 * np.clip((t - c) / .1, 0, 1))
    y = .75 * whoosh(r, n, c, w, [480, 400, 560][i], [3000, 2500, 3500][i], .5, .5) + .55 * tear(r, n, v ** 2.2, (2300, 11500), 9500, 240) + .38 * unit(wire(r, n, f, (v ** 1.3 + .12 * np.clip((t - c) / .02, 0, 1) * np.exp(-np.maximum(t - c, 0) / .09)) * (1 + .4 * np.sin(phase(93, n))), 12, .25)) + .2 * whoosh(r, n, c, w * 1.3, 140, 420, .6)
    return room(y, "close", -14, .12)
@snd("S_T1_Hit", "gun", -3, 2, tail=.25)
def _(r, i):
    n = N(.62); t = T(n); cut = tear(r, N(.16), dec(N(.16), .028, .0004), (2600, 12500), 11000, 300); f = [1174.7, 1046.5][i] * (1 - .22 * np.clip(t / .12, 0, 1))
    return room(clip(seq(n, (0, 1, clack(r, N(.3), [820, 700][i], 12500, 22, .032, (170, .026, .7), .14, 4, 3)), (0, 1.3, cut), (0, .42, drop(N(.3), 190, 62, .05, .018, 1.8, .0006)), (.002, .5, unit(wire(r, n, f, dec(n, .09, .001) * (1 + .5 * np.sin(phase(120, n))), 9, .2))), (.008, .35, slide(r, N(.14), 0, .1, 1, (3000, 12000), .2)), (.01, .30, arcs(r, N(.4), dec(N(.4), .07), 120))), 1.4), "street", -12, .4)
@snd("S_T1_Wave", "gun", -5, tail=.3)
def _(r, i):
    n = N(1.25); t = T(n); c = .05; e = np.where(t < c, np.exp(-.5 * ((t - c) / .018) ** 2), np.exp(-(t - c) / .20)); g = 420 * 2 ** (1.4 * np.exp(-t / .22)); air = tvn(n, r, lambda f, q: peakf(f, 700 + 4300 * np.exp(-q / .16), .8) + .35 * peakf(f, 7200 * np.exp(-q / .5), .4), nfft=512, hop=128) * e
    d = np.clip(.0004 + .0042 * t / .9, 0, .0046) * SR; k = np.arange(n) - d; fl = air + .75 * np.interp(k, np.arange(n), air)                             # moving comb: the crescent flies off
    wv = wire(r, n, g, e * (1 + .45 * np.sin(phase(74 * np.exp(-t / .8) + 20))), 10, .3); return room(clip(seq(n, (0, 1, unit(fl)), (0, .45, unit(wv)), (0, .6, tear(r, n, e ** 1.6, (1900, 10500), 8500, 140)), (.03, .62, drop(N(.8), 210, 54, .15, .05, 2.0, .004)), (.044, .35, unit(bp(wn(N(.06), r), 1500, 12000) * dec(N(.06), .008, .0003)))), 1.5), "street", -9, .6)
@snd("S_T1_Hum_Loop", "gun", -12, loop=True)
def _(r, i):
    n = LN(2.4); t = T(n); f = cyc(146.8, n); a = 1 + .16 * lfo(n, r, 2.2); x = np.zeros(n)
    for k, g in ((1, .55), (2, 1), (3, .55), (4, .62), (6, .22), (8, .26), (12, .13), (16, .10), (24, .05)):
        q = cyc(f * k * np.sqrt(1 + .0011 * k * k * .25), n); x += g * (np.sin(PI2 * q * t + r.uniform(0, 6)) + .7 * np.sin(PI2 * (q + (1 + k % 3) * SR / n) * t + r.uniform(0, 6))) * (1 + .2 * lfo(n, r, 3))
    am = 1 + .16 * np.sin(PI2 * cyc(73.4, n) * t); hiss = shaped(n, r, [(1500, -34), (4000, -6), (7200, 0), (11000, -8), (16000, -24)]) * (1 + .4 * lfo(n, r, 9)); return x * a * am / 3 + .05 * hiss


@snd("S_V4_Arm", "gun", -7, tail=.12)
def _(r, i):
    n = N(1.0); t = T(n); u = np.clip(t / .8, 0, 1); f = 90 * 2 ** (2.6 * u ** .8); spin = saw(r, phase(f), .25 + .4 * u) * (1 + .35 * np.sin(phase(f / 6))) * u ** .6 * np.clip((1.0 - t) / .16, 0, 1); air = tvn(n, r, lambda q, z: peakf(q, 500 * 2 ** (2.4 * np.clip(z / .8, 0, 1)), .35) * np.clip(z / .8, 0, 1) * np.clip((1.0 - z) / .16, 0, 1), nfft=512, hop=128)
    y = seq(n, (0, .7, clack(r, N(.16), 1300, 10000, 16, .016, (360, .016, 1))), (.0, .30, unit(spin)), (0, .22, unit(air)), (.05, .4, clack(r, N(.1), 2400, 11000, 12, .009, (0, 0, 0))))
    for k, (t0, q) in enumerate(((.10, 587.3), (.26, 880), (.42, 1174.7))): m = N(.2); add(y, harm(phase(q, m), [1, .3, .3, .1, .08]) * dec(m, .035, .002), t0, .34 + .05 * k)
    return room(y, "close", -11, .12)
@snd("S_V4_Pull_Loop", "gun", -7, loop=True)
def _(r, i):                                                                                                                       # endless climb (Shepard tones, one octave per loop) over a churning low: it keeps pulling
    n = LN(1.6); t = T(n); L = n / SR; u = t / L; x = np.zeros(n); lo = 36.708
    for k in range(8):
        z = k + u; f = lo * 2 ** z; ph = PI2 * lo * 2 ** k * L * (2 ** u - 1) / np.log(2); a = np.exp(-.5 * ((z - 3.2) / 1.75) ** 2)
        off = PI2 * sum(lo * 2 ** j * L / np.log(2) for j in range(k)); x += a * (np.sin(ph + off) + .35 * np.sin(2 * (ph + off)) + .5 * np.sin(1.4983 * (ph + off)) * np.sin(np.pi * u) ** .5)
    su = tvn(n, r, lambda f, q: sum(np.exp(-.5 * ((k + q / L - 2.6) / 1.1) ** 2) * peakf(f, 160 * 2.0 ** (k + q / L), .22, 2.6) for k in range(6)), wrap=True); ch = 1 + .5 * np.sin(PI2 * cyc(11.25, n) * t) + .25 * lfo(n, r, 16); low = shaped(n, r, [(26, -14), (48, 0), (95, -2), (220, -10), (700, -30)]) * (1 + .45 * np.sin(PI2 * cyc(5.6, n) * t + 1))
    cr = resw(dust(n, r, 260 * np.clip(ch, 0, 3), 3), modes(r, 2200, 11000, 14, .002, .2, .1)); return clip(croom(.30 * x / rms(x) * (.75 + .25 * ch) + .30 * su / rms(su) * ch + .30 * low + .06 * cr / rms(cr), "close", -8) * .55, 1.1)
@snd("S_V4_Implode", "gun", -1, tail=.3)
def _(r, i):
    n = N(2.9); t = T(n); c = .042; pre = tvn(N(.05), r, lambda f, q: peakf(f, 900 * 2 ** (2.6 * np.clip(q / c, 0, 1)), .5) * np.clip(q / c, 0, 1) ** 2, nfft=256, hop=64) * np.clip((c - T(N(.05))) / .0015, 0, 1)                    # last gulp of air, then the collapse
    x = np.zeros(n); add(x, unit(blast(r, N(1.2), 2.2, (.42, .014), (.62, .040), (.55, .11), .9, 58, .12)), c, 1.2); x = clip(x, 2.2); sub = np.zeros(n); add(sub, drop(n - N(c), 118, 27, .42, .13, 2.4, .003), c)
    def fire(f, q): fc = 200 + 4200 * np.exp(-q / .08) + 500 * np.exp(-q / .5); return (1 / (1 + (f / fc) ** 2.4)) * np.minimum(1, (f / 40) ** 1.2) * (np.exp(-q / .13) + .22 * np.exp(-q / .6))
    add(x, unit(tvn(n - N(c), r, fire, nfft=512, hop=128)), c, .75); gl = np.zeros(n)
    for _ in range(46): add(gl, hit(r, N(.22), modes(r, r.uniform(1500, 5600), 14000, 6, .035, .4, -.2), .1, 1, .5, .2, .3), c + .015 + .7 * r.beta(1, 3.2), r.random() ** 2.2)
    bend = harm(phase(73.4 * 2 ** (3.2 * np.exp(-np.maximum(t - c, 0) / .09))), [1, .6, .4, .25, .15]) * np.clip((t - c) / .004, 0, 1) * np.exp(-np.maximum(t - c, 0) / .20)
    y = x + .46 * sub + .34 * unit(gl) + .22 * unit(bend) + .26 * arcs(r, n, np.clip((t - c) / .02, 0, 1) * np.exp(-t / .22), 110); y = y + dB(-6) * sg.fftconvolve(lp(x, 4200, 1), IR("basin"))[:n] / .36; add(y, unit(pre), 0, .45); return y


# ===================================================================== MUSIC
def _music(key):
    def f(r, i): import tw_music; return tw_music.render(key)
    return f
for _n, _l in (("M_Hub_Loop", True), ("M_Combat_Loop", True), ("M_Boss_Loop", True), ("M_Victory", False), ("M_Style_Loop", True)):
    snd(_n, "music", -8 if _n in ("M_Hub_Loop", "M_Style_Loop") else -6, loop=_l, stereo=True, tail=.05)(_music(_n))


def _job(a):
    t = time.time()
    try: return render(*a), time.time() - t
    except Exception as e:
        import traceback; tb = traceback.extract_tb(e.__traceback__); return "ERROR %s %r at %s" % (a, e, [(q.name, q.lineno) for q in tb][-4:]), 99


if __name__ == "__main__":
    A = [a for a in sys.argv[1:] if not a.startswith("--")]
    if "--index" not in sys.argv:
        jobs = [(k, i) for k in REG for i in range(REG[k]["var"]) if (not A and "--sfx" not in sys.argv) or any(k.startswith(a) for a in A) or ("--sfx" in sys.argv and REG[k]["cls"] != "music")]
        jobs.sort(key=lambda j: REG[j[0]]["cls"] != "music")
        import multiprocessing as mp
        with mp.Pool(int(os.environ.get("TW_THREADS", "2"))) as p:
            for f, s in p.imap_unordered(_job, jobs, 1):
                if s > 6 or len(jobs) < 6: print(f"{f} {s:.1f}s", flush=True)
        print(len(jobs), "files")
    J = write_index(); print(len(J), "index entries,", sum(len(v["files"]) for v in J.values()), "files")
