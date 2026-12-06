// Tiny WebAudio synth kit for the adaptive music (src/fx/Music.js). Works on any BaseAudioContext (realtime or Offline).
//
// Every voice is a short-lived node graph built at schedule time: sources start at `t`, envelopes are fully
// automated (attack from 0, exponential release to ~0 before the source stops, so there are never clicks), and the
// last source's `onended` disconnects every node of the voice. Oscillators are also wired to a shared detune
// ConstantSource (slow-motion pitch sag) and unwired again on end.
//
// Voices (fn names used by the score's instrument presets):
//   pad     2 detuned soft saws, panned wide (filter + LFO live on the layer, see musicEngine)
//   choir   2 detuned buzzy waves → two band-pass formants ("ah" morphing slightly) — breathy choir pad
//   brass   2 detuned bright saws → low-pass with a brassy opening swell
//   trem    soft saw string with an LFO tremolo (duel)
//   fm      2-op FM: bell (ratio 3.5) / kalimba (ratio ~4, fast modulator decay)
//   pluck   filtered saw stab (combat pulse)
//   bass    soft saw + sine body → envelope low-pass (also the "sub" drone with env 0)
//   lead    breathy flute/reed lead: delayed vibrato + band-passed breath chiff
//   kick snare hat ohat taiko boom sweep   noise / pitch-swept percussion and fx
//
// Voice budget: each note asks admit(t, end, prio); at most `maxVoices` notes overlap (low-priority notes are dropped
// first, a hard cap protects against runaway scheduling). The counter is time-based so it also works offline.

export const mtof = (m) => 440 * Math.pow(2, (m - 69) / 12);

/** Seeded xorshift32 -> [0,1). */
export function makeRng(seed = 1) {
  let s = (seed >>> 0) || 0x9e3779b9;
  return () => { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; };
}

/** PeriodicWave from harmonic amplitudes (sine phases). */
function wave(ctx, amps) {
  const n = amps.length + 1;
  const real = new Float32Array(n), imag = new Float32Array(n);
  for (let i = 1; i < n; i++) imag[i] = amps[i - 1];
  return ctx.createPeriodicWave(real, imag);
}
function harmonics(count, fn) { const a = []; for (let n = 1; n <= count; n++) a.push(fn(n)); return a; }

const END_CAP = 160;

export class SynthKit {
  /**
   * @param {BaseAudioContext} ctx
   * @param {{maxVoices?:number, rng?:()=>number}} opts
   */
  constructor(ctx, opts = {}) {
    this.ctx = ctx;
    this.rng = opts.rng || Math.random;
    this.maxVoices = opts.maxVoices ?? 24;
    this.ends = new Float64Array(END_CAP); this.nEnds = 0;
    this.peakVoices = 0; this.skipped = 0; this.notes = 0;
    // shared resources
    const sr = ctx.sampleRate, len = Math.floor(sr * 2);
    this.noise = ctx.createBuffer(1, len, sr);
    const d = this.noise.getChannelData(0), r = makeRng(777);
    for (let i = 0; i < len; i++) d[i] = r() * 2 - 1;
    this.waves = {
      soft: wave(ctx, harmonics(28, (n) => (1 / n) * Math.exp(-(n - 1) / 7))),                  // mellow saw
      bright: wave(ctx, harmonics(36, (n) => (1 / n) * Math.exp(-(n - 1) / 16))),               // brass / pluck
      reed: wave(ctx, harmonics(18, (n) => (n % 2 ? 1 / n : 0.18 / n) * Math.exp(-(n - 1) / 9))), // hollow lead
      flute: wave(ctx, [1, 0.22, 0.07, 0.025, 0.01]),
      choir: wave(ctx, harmonics(40, (n) => 1 / Math.pow(n, 0.9))),                             // buzzy glottal source
    };
    this.detune = ctx.createConstantSource();
    this.detune.offset.value = 0;
    this.detune.start(0);
    this.hasPan = typeof ctx.createStereoPanner === 'function';
  }

  // ------------------------------------------------------------------ voice budget
  /** Count notes sounding at time t. */
  count(t) { let c = 0; const e = this.ends; for (let i = 0; i < this.nEnds; i++) if (e[i] > t) c++; return c; }

  /** Ask to start a note [t, end]; prio 0 = decoration, 1 = normal, 2 = important (drums, melody, stingers). */
  admit(t, end, prio = 1) {
    const e = this.ends;
    // compact finished entries
    let w = 0;
    for (let i = 0; i < this.nEnds; i++) if (e[i] > t - 0.5) e[w++] = e[i];
    this.nEnds = w;
    const c = this.count(t);
    const limit = prio >= 2 ? this.maxVoices + 4 : prio === 1 ? this.maxVoices : this.maxVoices - 6;
    if (c >= limit || this.nEnds >= END_CAP) { this.skipped++; return false; }
    e[this.nEnds++] = end;
    if (c + 1 > this.peakVoices) this.peakVoices = c + 1;
    this.notes++;
    return true;
  }

  // ------------------------------------------------------------------ helpers
  _osc(w, freq, t, stop, cents = 0, tracked = null) {
    const o = this.ctx.createOscillator();
    if (typeof w === 'string') o.type = w; else o.setPeriodicWave(w);
    o.frequency.value = freq;
    o.detune.value = cents;
    o.start(t); o.stop(stop);
    if (tracked) { this.detune.connect(o.detune); tracked.push(o); }
    return o;
  }
  _noise(t, stop, loop = false) {
    const s = this.ctx.createBufferSource();
    s.buffer = this.noise; s.loop = loop;
    s.start(t, this.rng() * 1.5); s.stop(stop);
    return s;
  }
  _gain(v = 0) { const g = this.ctx.createGain(); g.gain.value = v; return g; }
  _filter(type, f, q = 0.7) { const b = this.ctx.createBiquadFilter(); b.type = type; b.frequency.value = f; b.Q.value = q; return b; }
  _pan(p) { if (!this.hasPan) return this._gain(1); const n = this.ctx.createStereoPanner(); n.pan.value = p; return n; }

  /** ADSR on a gain param; returns the time the voice is fully silent (stop time). */
  _adsr(p, t, a, peak, d, sus, end, rel) {
    const ta = t + Math.max(0.002, a);
    p.setValueAtTime(0, t);
    p.linearRampToValueAtTime(peak, ta);
    if (d > 0 && sus < 1) p.setTargetAtTime(peak * sus, ta, d / 3);
    const tr = Math.max(end, ta);
    p.setTargetAtTime(0, tr, rel / 6);
    return tr + rel * 1.1 + 0.02;
  }
  /** Percussive envelope: fast attack then exponential decay. Returns stop time. */
  _perc(p, t, a, peak, decay) {
    p.setValueAtTime(0, t);
    p.linearRampToValueAtTime(peak, t + a);
    p.setTargetAtTime(0, t + a, decay / 5);
    return t + a + decay * 1.3 + 0.02;
  }
  /** Disconnect all voice nodes once `src` (the last source to stop) has ended. */
  _cleanup(src, nodes, tracked) {
    const det = this.detune;
    src.onended = () => {
      for (let i = 0; i < nodes.length; i++) { try { nodes[i].disconnect(); } catch (e) { /* ignore */ } }
      if (tracked) for (let i = 0; i < tracked.length; i++) { try { det.disconnect(tracked[i].detune); } catch (e) { /* ignore */ } }
    };
  }

  // ------------------------------------------------------------------ sustained voices
  pad(dest, t, m, dur, vel, o = {}, prio = 1) {
    const rel = o.release ?? 2.2, a = o.attack ?? 1.4;
    const stop = t + Math.max(dur, a) + rel * 1.1 + 0.02;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [], g = this._gain();
    this._adsr(g.gain, t, a, vel * 0.16, 1.2, 0.8, t + dur, rel);
    const spread = o.spread ?? 7, w = this.waves[o.wave || 'soft'];
    const o1 = this._osc(w, f, t, stop, -spread, tr), o2 = this._osc(w, f, t, stop, spread, tr);
    const p1 = this._pan(-0.55), p2 = this._pan(0.55);
    o1.connect(p1); o2.connect(p2); p1.connect(g); p2.connect(g); g.connect(dest);
    this._cleanup(o2, [o1, o2, p1, p2, g], tr);
  }

  choir(dest, t, m, dur, vel, o = {}, prio = 1) {
    const rel = o.release ?? 1.8, a = o.attack ?? 1.2;
    const stop = t + Math.max(dur, a) + rel * 1.1 + 0.02;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const o1 = this._osc(this.waves.choir, f, t, stop, -9, tr), o2 = this._osc(this.waves.choir, f, t, stop, 8, tr);
    const mix = this._gain(0.5);
    // formants: F1 morphs "oh" → "ah", F2 fixed-ish; register-aware so low notes stay dark
    const lowK = m < 55 ? 0.8 : 1;
    const f1 = this._filter('bandpass', 560 * lowK, 5), f2 = this._filter('bandpass', 1100 * lowK, 7);
    f1.frequency.setValueAtTime(520 * lowK, t);
    f1.frequency.linearRampToValueAtTime(760 * lowK, t + Math.max(0.5, dur * 0.7));
    const g = this._gain(), g2 = this._gain(0.55);
    this._adsr(g.gain, t, a, vel * 1.25, 1, 0.85, t + dur, rel);
    o1.connect(mix); o2.connect(mix); mix.connect(f1); mix.connect(f2); f1.connect(g); f2.connect(g2); g2.connect(g); g.connect(dest);
    this._cleanup(o2, [o1, o2, mix, f1, f2, g2, g], tr);
  }

  brass(dest, t, m, dur, vel, o = {}, prio = 1) {
    const rel = o.release ?? 0.35, a = o.attack ?? 0.05;
    const stop = t + Math.max(dur, a) + rel * 1.1 + 0.02;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const o1 = this._osc(this.waves.bright, f, t, stop, -6, tr), o2 = this._osc(this.waves.bright, f, t, stop, 6, tr);
    const lp = this._filter('lowpass', 200, 1.4), b = o.bright ?? 1;
    const fp = lp.frequency;
    fp.setValueAtTime(f * 1.2 + 120, t);
    fp.setTargetAtTime(f * 1.5 + (500 + 1700 * vel) * b, t, 0.05);
    fp.setTargetAtTime(f * 1.5 + (300 + 700 * vel) * b, t + 0.18, 0.35);
    fp.setTargetAtTime(f + 150, t + dur, 0.12);
    const g = this._gain();
    this._adsr(g.gain, t, a, vel * 0.2, 0.5, 0.7, t + dur, rel);
    o1.connect(lp); o2.connect(lp); lp.connect(g); g.connect(dest);
    this._cleanup(o2, [o1, o2, lp, g], tr);
  }

  trem(dest, t, m, dur, vel, o = {}, prio = 1) {
    const rel = o.release ?? 0.6, a = o.attack ?? 0.4;
    const stop = t + Math.max(dur, a) + rel * 1.1 + 0.02;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const o1 = this._osc(this.waves.soft, f, t, stop, -5, tr), o2 = this._osc(this.waves.soft, f, t, stop, 5, tr);
    const lp = this._filter('lowpass', Math.min(4000, f * 5 + 400), 0.8);
    const tg = this._gain(0.55), lfo = this._osc('sine', o.rate ?? 11, t, stop), lg = this._gain(0.45);
    lfo.connect(lg); lg.connect(tg.gain);
    const g = this._gain();
    this._adsr(g.gain, t, a, vel * 0.2, 0, 1, t + dur, rel);
    o1.connect(lp); o2.connect(lp); lp.connect(tg); tg.connect(g); g.connect(dest);
    this._cleanup(o2, [o1, o2, lp, tg, lfo, lg, g], tr);
  }

  // ------------------------------------------------------------------ plucked / melodic
  /** 2-operator FM: bell / kalimba / glass. */
  fm(dest, t, m, dur, vel, o = {}, prio = 1) {
    const decay = o.decay ?? 1.6;
    const stop = t + 0.003 + decay * 1.3 + 0.02;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const car = this._osc('sine', f, t, stop, 0, tr), mod = this._osc('sine', f * (o.ratio ?? 3.5), t, stop, 0, tr);
    const mg = this._gain(), idx = (o.index ?? 2) * f;
    mg.gain.setValueAtTime(idx, t);
    mg.gain.setTargetAtTime(idx * (o.indexEnd ?? 0.12), t, o.modDecay ?? 0.25);
    mod.connect(mg); mg.connect(car.frequency);
    const g = this._gain();
    this._perc(g.gain, t, 0.003, vel * 0.45, decay);
    const p = this._pan(o.pan ?? (this.rng() - 0.5) * 0.7);
    car.connect(g); g.connect(p); p.connect(dest);
    this._cleanup(car, [car, mod, mg, g, p], tr);
  }

  /** Filtered saw stab (the combat pulse). */
  pluck(dest, t, m, dur, vel, o = {}, prio = 1) {
    const decay = o.decay ?? 0.22;
    const end = t + Math.min(dur, decay);
    const stop = end + 0.08 * 1.5 + 0.03;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const o1 = this._osc(this.waves.bright, f, t, stop, -4, tr), o2 = this._osc(this.waves.bright, f * 0.5, t, stop, 4, tr);
    const cut = o.cut ?? 900, lp = this._filter('lowpass', cut, o.q ?? 3);
    lp.frequency.setValueAtTime(cut * (1 + (o.env ?? 3) * vel), t);
    lp.frequency.setTargetAtTime(cut, t, decay * 0.35);
    const g = this._gain();
    this._adsr(g.gain, t, 0.004, vel * 0.2, decay, 0.35, end, 0.08);
    const p = this._pan(o.pan ?? 0);
    o1.connect(lp); o2.connect(lp); lp.connect(g); g.connect(p); p.connect(dest);
    this._cleanup(o2, [o1, o2, lp, g, p], tr);
  }

  bass(dest, t, m, dur, vel, o = {}, prio = 1) {
    const rel = o.release ?? 0.09;
    const stop = t + dur + rel * 1.1 + 0.03;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const o1 = this._osc(this.waves.soft, f, t, stop, 0, tr), o2 = this._osc('sine', f, t, stop, 0, tr);
    const sg = this._gain(o.sine ?? 0.6);
    const cut = o.cut ?? 420, lp = this._filter('lowpass', cut, o.q ?? 1.2);
    const env = o.env ?? 2;
    lp.frequency.setValueAtTime(cut * (1 + env * vel), t);
    lp.frequency.setTargetAtTime(cut, t, 0.09);
    const g = this._gain();
    this._adsr(g.gain, t, o.attack ?? 0.006, vel * 0.2, 0.35, o.sus ?? 0.75, t + dur, rel);
    o1.connect(lp); o2.connect(sg); sg.connect(lp); lp.connect(g); g.connect(dest);
    this._cleanup(o2, [o1, o2, sg, lp, g], tr);
  }

  /** Breathy flute (wave 'flute') or hollow reed (wave 'reed' + low-pass) lead with delayed vibrato. */
  lead(dest, t, m, dur, vel, o = {}, prio = 2) {
    const rel = o.release ?? 0.2;
    const stop = t + dur + rel * 1.1 + 0.03;
    if (!this.admit(t, stop, prio)) return;
    const f = mtof(m), tr = [];
    const osc = this._osc(this.waves[o.wave || 'flute'], f, t, stop, 0, tr);
    // vibrato fades in after ~0.25 s on longer notes
    const lfo = this._osc('sine', o.vibRate ?? 5.2, t, stop), lg = this._gain(0);
    if (dur > 0.3) { lg.gain.setValueAtTime(0, t + 0.2); lg.gain.linearRampToValueAtTime(o.vib ?? 16, t + 0.2 + Math.min(0.6, dur * 0.5)); }
    lfo.connect(lg); lg.connect(osc.detune);
    const g = this._gain();
    this._adsr(g.gain, t, o.attack ?? 0.04, vel * 0.26, 0.4, 0.8, t + dur, rel);
    const nodes = [osc, lfo, lg, g];
    const src = osc;
    if (o.cut) { const lp = this._filter('lowpass', o.cut, 0.9); osc.connect(lp); lp.connect(g); nodes.push(lp); } else osc.connect(g);
    // breath: band-passed noise chiff at the attack + a faint sustained air
    if ((o.breath ?? 1) > 0) {
      // looping noise: a one-shot 2 s buffer started at a random offset would run out mid-note
      const n = this._noise(t, stop, true), bp = this._filter('bandpass', Math.min(8000, f * 2.2), 2.2), ng = this._gain();
      const b = (o.breath ?? 1) * vel;
      ng.gain.setValueAtTime(0, t);
      ng.gain.linearRampToValueAtTime(b * 0.09, t + 0.015);
      ng.gain.setTargetAtTime(b * 0.018, t + 0.015, 0.05);
      ng.gain.setTargetAtTime(0, t + dur, rel / 6);
      n.connect(bp); bp.connect(ng); ng.connect(dest);
      nodes.push(n, bp, ng);   // cleanup stays keyed to the oscillator, which runs until `stop`
    }
    g.connect(dest);
    this._cleanup(src, nodes, tr);
  }

  // ------------------------------------------------------------------ percussion
  kick(dest, t, vel, o = {}, prio = 2) {
    const stop = t + 0.5;
    if (!this.admit(t, stop, prio)) return;
    const osc = this._osc('sine', 150, t, stop);
    osc.frequency.setValueAtTime(o.kickHi ?? 150, t);
    osc.frequency.exponentialRampToValueAtTime(o.kickLo ?? 44, t + 0.11);
    const g = this._gain();
    this._perc(g.gain, t, 0.002, vel * 0.85, 0.26);
    osc.connect(g); g.connect(dest);
    this._cleanup(osc, [osc, g], null);
  }

  snare(dest, t, vel, o = {}, prio = 2) {
    const stop = t + 0.4;
    if (!this.admit(t, stop, prio)) return;
    const n = this._noise(t, stop), bp = this._filter('bandpass', o.snareF ?? 1900, 0.7), ng = this._gain();
    this._perc(ng.gain, t, 0.002, vel * 0.55, 0.2);
    const body = this._osc('triangle', 190, t, stop), bg = this._gain();
    body.frequency.setValueAtTime(200, t); body.frequency.exponentialRampToValueAtTime(150, t + 0.08);
    this._perc(bg.gain, t, 0.002, vel * 0.35, 0.12);
    n.connect(bp); bp.connect(ng); ng.connect(dest); body.connect(bg); bg.connect(dest);
    this._cleanup(n, [n, bp, ng, body, bg], null);
  }

  hat(dest, t, vel, o = {}, prio = 2, open = false) {
    const decay = open ? 0.32 : 0.06, stop = t + decay * 1.3 + 0.03;
    if (!this.admit(t, stop, prio)) return;
    const n = this._noise(t, stop), hp = this._filter('highpass', o.hatF ?? 7200, 0.8), g = this._gain();
    this._perc(g.gain, t, 0.001, vel * (open ? 0.28 : 0.36), decay);
    const p = this._pan(o.hatPan ?? 0.25);
    n.connect(hp); hp.connect(g); g.connect(p); p.connect(dest);
    this._cleanup(n, [n, hp, g, p], null);
  }
  ohat(dest, t, vel, o = {}, prio = 2) { this.hat(dest, t, vel, o, prio, true); }

  /** Deep festival drum: pitch-swept sine body + low-passed skin slap. */
  taiko(dest, t, vel, o = {}, prio = 2) {
    const k = o.taikoPitch ?? 1, stop = t + 0.95;
    if (!this.admit(t, stop, prio)) return;
    const osc = this._osc('sine', 100 * k, t, stop);
    osc.frequency.setValueAtTime(112 * k, t);
    osc.frequency.exponentialRampToValueAtTime(58 * k, t + 0.3);
    const g = this._gain();
    this._perc(g.gain, t, 0.004, vel * 0.8, 0.68);
    const n = this._noise(t, t + 0.3), lp = this._filter('lowpass', 520, 0.9), ng = this._gain();
    this._perc(ng.gain, t, 0.002, vel * 0.5, 0.09);
    osc.connect(g); g.connect(dest); n.connect(lp); lp.connect(ng); ng.connect(dest);
    this._cleanup(osc, [osc, g, n, lp, ng], null);
  }

  /** Low sub boom (slow-motion / big moments). */
  boom(dest, t, vel, o = {}, prio = 2) {
    const stop = t + 3.2;
    if (!this.admit(t, stop, prio)) return;
    const osc = this._osc('sine', 80, t, stop, 0);
    osc.frequency.setValueAtTime(o.boomHi ?? 86, t);
    osc.frequency.exponentialRampToValueAtTime(o.boomLo ?? 30, t + 1.4);
    const g = this._gain();
    this._perc(g.gain, t, 0.01, vel * 0.9, 1.6);
    const n = this._noise(t, t + 0.8), lp = this._filter('lowpass', 260, 0.7), ng = this._gain();
    this._perc(ng.gain, t, 0.004, vel * 0.5, 0.35);
    osc.connect(g); g.connect(dest); n.connect(lp); lp.connect(ng); ng.connect(dest);
    this._cleanup(osc, [osc, g, n, lp, ng], null);
  }

  /** Filtered noise sweep f0 → f1 over dur (swell in, fade out). */
  sweep(dest, t, dur, vel, f0, f1, prio = 2) {
    const stop = t + dur + 0.3;
    if (!this.admit(t, stop, prio)) return;
    const n = this._noise(t, stop, true), bp = this._filter('bandpass', f0, 2.5), g = this._gain();
    bp.frequency.setValueAtTime(f0, t);
    bp.frequency.exponentialRampToValueAtTime(f1, t + dur);
    g.gain.setValueAtTime(0, t);
    g.gain.linearRampToValueAtTime(vel * 0.35, t + dur * 0.25);
    g.gain.setTargetAtTime(0, t + dur * 0.55, dur * 0.12);
    n.connect(bp); bp.connect(g); g.connect(dest);
    this._cleanup(n, [n, bp, g], null);
  }
}
