// Tiny offline DSP toolkit for procedural sound effects (pure JS, no WebAudio needed, runs in Node too).
// Every helper ADDS a layer into a Float32Array `out` sampled at `sr`. Designs live in sounds.js.
// Layers: noise (filtered/swept/enveloped white|pink|brown), tone (sine|tri|saw|square, sweeps, FM, vibrato,
// unison, optional lowpass), crackle (random clicks through a band-pass), pings (random decaying sine pings).
// Post: softclip, normalize, loopify (seamless equal-power crossfade), echo, fade.

export const TAU = Math.PI * 2;

/** Seeded xorshift32 -> [0,1). */
export function makeRng(seed = 1) {
  let s = (seed >>> 0) || 0x9e3779b9;
  return () => { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; };
}

/** Topology-preserving state-variable filter (stable under fast cutoff modulation). */
export class SVF {
  constructor() { this.ic1 = 0; this.ic2 = 0; this.lp = 0; this.bp = 0; this.hp = 0; this.k = 1; this.a1 = 0; this.a2 = 0; this.a3 = 0; }
  set(fc, q, sr) {
    const g = Math.tan(Math.PI * Math.min(Math.max(fc, 10), sr * 0.45) / sr);
    this.k = 1 / Math.max(0.05, q);
    this.a1 = 1 / (1 + g * (g + this.k)); this.a2 = g * this.a1; this.a3 = g * this.a2;
    return this;
  }
  run(x) {
    const v3 = x - this.ic2;
    const v1 = this.a1 * this.ic1 + this.a2 * v3;
    const v2 = this.ic2 + this.a2 * this.ic1 + this.a3 * v3;
    this.ic1 = 2 * v1 - this.ic1; this.ic2 = 2 * v2 - this.ic2;
    this.lp = v2; this.bp = v1; this.hp = x - this.k * v1 - v2;
    return v2;
  }
}

/** Exponential sweep f0 -> (fmid at 50%) -> f1 over u in [0,1]. */
function sweep(f0, f1, fmid, u) {
  if (fmid) return u < 0.5 ? f0 * Math.pow(fmid / f0, u * 2) : fmid * Math.pow(f1 / fmid, (u - 0.5) * 2);
  return f1 === f0 ? f0 : f0 * Math.pow(f1 / f0, u);
}

/**
 * Envelope: attack (a, power ap) then exponential decay (time constant d), or hold (sustain 1) when d <= 0.
 * A 6 ms fade at the layer end avoids clicks.
 */
function env(t, dur, a, d, ap) {
  let e;
  if (t < a) e = Math.pow(t / a, ap);
  else e = d > 0 ? Math.exp(-(t - a) / d) : 1;
  const tail = dur - t;
  if (tail < 0.006) e *= Math.max(0, tail / 0.006);
  return e;
}

/**
 * Filtered noise layer.
 * o: { t0=0, dur, a=0.002, d (decay s; <=0 hold), ap=1, gain=1, color:'white'|'pink'|'brown', filter:'lp'|'bp'|'hp'|'none',
 *      f0=1000, f1=f0, fmid, q=0.7, am (Hz), amDepth=0.5, seed }
 */
export function noise(out, sr, o) {
  const rng = makeRng(o.seed ?? 1234);
  const t0 = o.t0 ?? 0, dur = o.dur ?? (out.length / sr - t0), a = o.a ?? 0.002, d = o.d ?? dur / 3, ap = o.ap ?? 1;
  const gain = o.gain ?? 1, color = o.color || 'white', mode = o.filter || 'lp', q = o.q ?? 0.7;
  const f0 = o.f0 ?? 1000, f1 = o.f1 ?? f0, fmid = o.fmid ?? 0, am = o.am ?? 0, amD = o.amDepth ?? 0.5;
  const i0 = Math.floor(t0 * sr), n = Math.min(out.length - i0, Math.floor(dur * sr));
  const f = new SVF();
  let b0 = 0, b1 = 0, b2 = 0, br = 0;
  const amPh = rng() * TAU;
  const tEnd = d > 0 ? a + d * 8 : 1e9;
  for (let i = 0; i < n; i++) {
    const t = i / sr;
    if (t > tEnd) break;
    if ((i & 15) === 0 && mode !== 'none') f.set(sweep(f0, f1, fmid, t / dur), q, sr);
    const w = rng() * 2 - 1;
    let x;
    if (color === 'brown') { br = (br + 0.02 * w) / 1.02; x = br * 3.5; }
    else if (color === 'pink') { b0 = 0.99765 * b0 + w * 0.099046; b1 = 0.963 * b1 + w * 0.2965164; b2 = 0.57 * b2 + w * 1.0526913; x = (b0 + b1 + b2 + w * 0.1848) * 0.22; }
    else x = w;
    if (mode !== 'none') { f.run(x); x = mode === 'lp' ? f.lp : mode === 'bp' ? f.bp : f.hp; }
    let e = env(t, dur, a, d, ap) * gain;
    if (am) e *= 1 - amD * (0.5 + 0.5 * Math.sin(TAU * am * t + amPh));
    out[i0 + i] += x * e;
  }
}

/**
 * Oscillator layer.
 * o: { t0, dur, f0, f1=f0, fmid, wave:'sine'|'tri'|'saw'|'square', a, d, ap, gain, vib (Hz), vibDepth (fraction),
 *      fmRatio, fmIndex, fmDecay, lp (Hz), lp1 (sweep end), lpq, uni (cents: adds a detuned twin), am, amDepth, jitter }
 */
export function tone(out, sr, o) {
  const t0 = o.t0 ?? 0, dur = o.dur ?? (out.length / sr - t0), a = o.a ?? 0.003, d = o.d ?? dur / 3, ap = o.ap ?? 1;
  const f0 = o.f0 ?? 440, f1 = o.f1 ?? f0, fmid = o.fmid ?? 0, wave = o.wave || 'sine', gain = o.gain ?? 1;
  const vib = o.vib ?? 0, vibD = o.vibDepth ?? 0.01, fmR = o.fmRatio ?? 0, fmI = o.fmIndex ?? 0, fmD = o.fmDecay ?? 1e9;
  const lp = o.lp ?? 0, lp1 = o.lp1 ?? lp, lpq = o.lpq ?? 0.8, uni = o.uni ? Math.pow(2, o.uni / 1200) : 0;
  const am = o.am ?? 0, amD = o.amDepth ?? 0.5, jit = o.jitter ?? 0;
  const rng = makeRng(o.seed ?? 99);
  const i0 = Math.floor(t0 * sr), n = Math.min(out.length - i0, Math.floor(dur * sr));
  const filt = lp ? new SVF() : null;
  let ph = o.phase ?? 0, ph2 = 0.37, mph = 0, jv = 0;
  const osc = (p) => {
    const x = p - Math.floor(p);
    if (wave === 'sine') return Math.sin(TAU * x);
    if (wave === 'tri') return 1 - 4 * Math.abs(x - 0.5);
    if (wave === 'saw') return 2 * x - 1;
    return x < 0.5 ? 1 : -1;
  };
  const tEnd = d > 0 ? a + d * 8 : 1e9;
  for (let i = 0; i < n; i++) {
    const t = i / sr;
    if (t > tEnd) break;
    let f = sweep(f0, f1, fmid, t / dur);
    if (vib) f *= 1 + vibD * Math.sin(TAU * vib * t);
    if (jit) { if ((i & 63) === 0) jv = (rng() * 2 - 1) * jit; f *= 1 + jv; }
    let x;
    if (fmR) {
      mph += f * fmR / sr;
      const I = fmI * Math.exp(-t / fmD);
      x = Math.sin(TAU * ph + I * Math.sin(TAU * mph));
    } else x = osc(ph);
    if (uni) { x = (x + osc(ph2)) * 0.6; ph2 += f * uni / sr; }
    ph += f / sr;
    if (filt) { if ((i & 15) === 0) filt.set(sweep(lp, lp1, 0, t / dur), lpq, sr); x = filt.run(x); }
    let e = env(t, dur, a, d, ap) * gain;
    if (am) e *= 1 - amD * (0.5 + 0.5 * Math.sin(TAU * am * t));
    out[i0 + i] += x * e;
  }
}

/**
 * Random clicks (crackle / grit / splinters) through a band-pass.
 * o: { t0, dur, rate (clicks/s), gain, f0 (centre Hz, 0 = unfiltered), f1, q, click (decay s), d (envelope decay, <=0 hold),
 *      a, ap, seed }
 */
export function crackle(out, sr, o) {
  const rng = makeRng(o.seed ?? 777);
  const t0 = o.t0 ?? 0, dur = o.dur ?? (out.length / sr - t0), rate = o.rate ?? 40, gain = o.gain ?? 1;
  const f0 = o.f0 ?? 2000, f1 = o.f1 ?? f0, q = o.q ?? 1.2, a = o.a ?? 0.001, d = o.d ?? 0, ap = o.ap ?? 1;
  const kd = Math.exp(-1 / ((o.click ?? 0.004) * sr));
  const i0 = Math.floor(t0 * sr), n = Math.min(out.length - i0, Math.floor(dur * sr));
  const f = f0 ? new SVF() : null;
  let e = 0;
  const tEnd = d > 0 ? a + d * 8 + 0.05 : 1e9;
  for (let i = 0; i < n; i++) {
    const t = i / sr;
    if (t > tEnd) break;
    const ev = env(t, dur, a, d, ap);
    if (rng() < rate / sr * ev) e += (0.3 + 0.7 * rng()) * (rng() < 0.5 ? -1 : 1);
    let x = (rng() * 2 - 1) * e;
    e *= kd;
    if (f) { if ((i & 31) === 0) f.set(sweep(f0, f1, 0, t / dur), q, sr); x = f.run(x) * 2; }
    out[i0 + i] += x * gain * (d > 0 ? 1 : Math.min(1, (dur - t) / 0.006));
  }
}

/**
 * Random decaying sine pings (glass tinkle, ice, sparkle, bubbles).
 * o: { t0, dur, count, fmin, fmax, decay, gain, seed, cluster (>1 = more pings early), glide (pitch multiplier over the ping) }
 */
export function pings(out, sr, o) {
  const rng = makeRng(o.seed ?? 4242);
  const t0 = o.t0 ?? 0, dur = o.dur ?? 0.5, count = o.count ?? 8, fmin = o.fmin ?? 2000, fmax = o.fmax ?? 6000;
  const decay = o.decay ?? 0.1, gain = o.gain ?? 0.5, cl = o.cluster ?? 1.5, glide = o.glide ?? 1;
  for (let k = 0; k < count; k++) {
    const ts = t0 + dur * Math.pow(rng(), cl);
    const f = fmin * Math.pow(fmax / fmin, rng()), dk = decay * (0.5 + rng()), amp = gain * (0.4 + 0.6 * rng());
    const i0 = Math.floor(ts * sr), n = Math.min(out.length - i0, Math.floor(dk * 6 * sr));
    let ph = rng();
    for (let i = 0; i < n; i++) {
      const t = i / sr;
      const ff = glide === 1 ? f : f * Math.pow(glide, Math.min(1, t / (dk * 2)));
      ph += ff / sr;
      const att = Math.min(1, t / 0.0015);
      out[i0 + i] += Math.sin(TAU * ph) * amp * att * Math.exp(-t / dk);
    }
  }
}

/** tanh-style soft clipper (adds weight to impacts). */
export function softclip(out, drive = 1.5) {
  const k = Math.tanh(drive);
  for (let i = 0; i < out.length; i++) out[i] = Math.tanh(out[i] * drive) / k;
}

/** Scale to the given peak; also removes DC. */
export function normalize(out, peak = 0.9) {
  let mean = 0;
  for (let i = 0; i < out.length; i++) mean += out[i];
  mean /= out.length || 1;
  let m = 0;
  for (let i = 0; i < out.length; i++) { out[i] -= mean; const v = Math.abs(out[i]); if (v > m) m = v; }
  if (m < 1e-9) return out;
  const g = peak / m;
  for (let i = 0; i < out.length; i++) out[i] *= g;
  return out;
}

/** Feedback echo (small "space" baked into a sound). */
export function echo(out, sr, time = 0.12, feedback = 0.3) {
  const dl = Math.max(1, Math.floor(time * sr));
  for (let i = dl; i < out.length; i++) out[i] += out[i - dl] * feedback;
}

/** Fade the last `sec` seconds to silence. */
export function fadeOut(out, sr, sec = 0.05) {
  const n = Math.min(out.length, Math.floor(sec * sr));
  for (let i = 0; i < n; i++) out[out.length - 1 - i] *= i / n;
}

/**
 * Make a seamless loop: `out` holds loopLen + fade seconds; the tail fade is crossfaded (equal power) into the head.
 * Returns a new Float32Array of loopLen seconds.
 */
export function loopify(out, sr, loopLen, fade) {
  const L = Math.floor(loopLen * sr), F = Math.min(Math.floor(fade * sr), out.length - L);
  const res = out.slice(0, L);
  for (let i = 0; i < F; i++) {
    const u = i / F;
    res[i] = out[i] * Math.sin(u * Math.PI / 2) + out[L + i] * Math.cos(u * Math.PI / 2);
  }
  return res;
}

/** Root-mean-square level (tests). */
export function rms(buf) { let s = 0; for (let i = 0; i < buf.length; i++) s += buf[i] * buf[i]; return Math.sqrt(s / (buf.length || 1)); }
