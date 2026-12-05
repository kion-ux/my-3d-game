// Adaptive music engine: look-ahead scheduler + mixer over the SynthKit, driven by the data in musicScore.js.
// Runs against ANY BaseAudioContext (realtime AudioContext or OfflineAudioContext) and an output node; the clock is
// passed in explicitly (`tick(now)`), so tests can pre-schedule an offline render deterministically.
//
// Graph:
//   layer voices → [layer filter (+LFO)] → layer gain ─→ track bus (scene crossfade) → sceneSum (stinger ducking) ─┐
//                                                    ├→ rev send ─→ convolver ──────────────────────────────────┤
//                                                    └→ dly send ─→ delay ⇄ (lowpass, feedback) ────────────────┤
//   stingers → stingBus ────────────────────────────────────────────────────────────────────────────────────────┤
//                                                                                     sum → slowLP → comp → master → out
//
// Scheduling: every tick schedules all 16th-steps of every live track that start before now + LOOKAHEAD.
// Bar starts pick the phrase letter / chord, beats update layer gains (intensity gating, ramped), scene changes start
// the new track on the next bar line (next beat if the bar is > 2 s away) and crossfade over `fade` seconds.
import { SynthKit, makeRng } from './musicSynth.js';
import { SCENES, SCALES, INSTRUMENTS, STINGERS } from './musicScore.js';

export const LOOKAHEAD = 0.14;
const OUTPUT_GAIN = 0.9;          // engine output at musicVolume 1 (calibrated: see tests/music.cjs RMS table)

const smooth = (a, b, x) => { const k = Math.min(1, Math.max(0, (x - a) / (b - a))); return k * k * (3 - 2 * k); };
const pcOf = (m) => ((m % 12) + 12) % 12;
function degMidi(root, scale, d) {
  const n = scale.length, o = Math.floor(d / n);
  return root + scale[d - o * n] + 12 * o;
}

/** Parse a step pattern ('0-.a--' …) into [{tok, len}|null]. */
function parseSeq(str) {
  const out = new Array(str.length).fill(null);
  for (let i = 0; i < str.length; i++) {
    const c = str[i];
    if (c === '.' || c === '-' || c === ' ') continue;
    let len = 1;
    while (str[i + len] === '-') len++;
    out[i] = { tok: c, len };
  }
  return out;
}
const DRUM_VEL = { x: 1, o: 0.6, g: 0.3 };
function parseDrum(str) { const a = new Float32Array(str.length); for (let i = 0; i < str.length; i++) a[i] = DRUM_VEL[str[i]] || 0; return a; }

/** Choose a close-position voicing of `pcs` (pitch classes, root first) with n notes in [lo, hi] nearest to prev. */
function voiceLead(prev, pcs, n, lo, hi, out) {
  let best = Infinity;
  const tmp = voiceLead.tmp || (voiceLead.tmp = new Array(8));
  for (let base = lo; base < hi; base++) {
    const inv = pcs.indexOf(pcOf(base));
    if (inv < 0) continue;
    tmp[0] = base;
    let cur = base;
    for (let k = 1; k < n; k++) { const pc = pcs[(inv + k) % pcs.length]; let x = cur + 1; while (pcOf(x) !== pc) x++; tmp[k] = x; cur = x; }
    if (cur > hi) continue;
    let cost = 0;
    if (prev.length === n) for (let k = 0; k < n; k++) cost += Math.abs(tmp[k] - prev[k]);
    else { let s = 0; for (let k = 0; k < n; k++) s += tmp[k]; cost = Math.abs(s / n - (lo + hi) * 0.5); }
    if (inv !== 0) cost += 0.5;                     // slight preference for root position
    if (cost < best) { best = cost; out.length = n; for (let k = 0; k < n; k++) out[k] = tmp[k]; }
  }
  if (best === Infinity) { out.length = 0; let x = lo; while (pcOf(x) !== pcs[0]) x++; for (let k = 0; k < n; k++) out.push(x + [0, 3, 7, 12, 15, 19][k]); }
  return out;
}

// =====================================================================================================================
class Track {
  constructor(eng, name, def, start, fade, phase) {
    this.eng = eng; this.name = name; this.def = def;
    this.phase = 1; this.pendingPhase = 0; this.transpose = 0; this.bpm = def.bpm;
    this.spb = def.spb || 16;
    this.scale = SCALES[def.scale] || SCALES.dorian;
    this.melScale = SCALES[def.melScale] || SCALES.pentaMin;
    this._applyPhase(phase || 1);
    this.stepDur = 15 / this.bpm;
    this.step = 0; this.bar = -1; this.nextT = start; this.start = start; this.stopAt = 0;
    this.letter = 'A'; this.chord = 0; this.chordNew = true; this.chordBars = 1; this.phraseBar = 0;
    this.moodCfg = null;
    const ctx = eng.ctx;
    this.bus = ctx.createGain();
    this.bus.gain.value = 0;
    this.fadeA = 0; this.fadeB = def.gain ?? 1; this.fadeT0 = start; this.fadeT1 = start + Math.max(0.02, fade);
    this.bus.gain.setValueAtTime(0, start);
    this.bus.gain.linearRampToValueAtTime(this.fadeB, this.fadeT1);
    this.bus.connect(eng.sceneSum);
    this.nodes = [this.bus];
    this.lfos = [];
    this.layers = def.layers.map((ld) => this._buildLayer(ld));
    this._updateGains(start, true);
  }

  _applyPhase(p) {
    this.phase = p;
    let tr = 0, bpm = this.def.bpm;
    const ph = this.def.phases;
    if (ph) for (let k = 2; k <= p; k++) if (ph[k]) { tr = ph[k].transpose ?? tr; bpm = ph[k].bpm ?? bpm; }
    this.transpose = tr; this.bpm = bpm; this.stepDur = 15 / bpm;
  }

  _buildLayer(ld) {
    const ctx = this.eng.ctx;
    const o = Object.assign({}, INSTRUMENTS[ld.inst] || {}, ld);
    const L = { def: ld, o, g: ctx.createGain(), input: null, filter: null, target: -1, on: false, voicing: [], prev: [], last: 3 };
    L.g.gain.value = 0;
    L.g.connect(this.bus); this.nodes.push(L.g);
    if (ld.cutoff) {
      const f = ctx.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = ld.cutoff; f.Q.value = 0.6;
      f.connect(L.g); L.filter = f; L.input = f; this.nodes.push(f);
      if (ld.lfo) {
        const lfo = ctx.createOscillator(), lg = ctx.createGain();
        lfo.frequency.value = ld.lfo[0]; lg.gain.value = ld.lfo[1];
        lfo.connect(lg); lg.connect(f.frequency); lfo.start(this.start);
        this.lfos.push(lfo); this.nodes.push(lfo, lg);
      }
    } else L.input = L.g;
    for (const [key, bus] of [['rev', this.eng.revIn], ['dly', this.eng.dlyIn]]) {
      if (!ld[key]) continue;
      const s = ctx.createGain(); s.gain.value = ld[key];
      L.g.connect(s); s.connect(bus); this.nodes.push(s);
    }
    if (ld.kind === 'seq') L.seq = parseSeq(ld.pattern || '0');
    if (ld.kind === 'pad' && ld.hits) L.seq = parseSeq(ld.hits);
    if (ld.kind === 'drum') {
      L.drums = Object.entries(ld.drums || {}).map(([k, s]) => [k, parseDrum(s)]);
      L.fill = ld.fill ? Object.entries(ld.fill).map(([k, s]) => [k, parseDrum(s)]) : null;
    }
    if (ld.kind === 'melody') {
      L.map = {};
      const n = 4 * this.spb;
      for (const [letter, notes] of Object.entries(ld.phrases || {})) {
        const arr = new Array(n).fill(null);
        for (const [beat, deg, beats, vel] of notes) {
          const s = Math.round(beat * 4);
          if (s < 0 || s >= n) continue;
          (arr[s] || (arr[s] = [])).push([deg, beats * 4, vel ?? 0.85]);
        }
        L.map[letter] = arr;
      }
    }
    return L;
  }

  /** Current crossfade gain (analytic, for re-targeting a running ramp without clicks). */
  fadeValue(t) {
    if (t <= this.fadeT0) return this.fadeA;
    if (t >= this.fadeT1) return this.fadeB;
    return this.fadeA + (this.fadeB - this.fadeA) * (t - this.fadeT0) / (this.fadeT1 - this.fadeT0);
  }

  fadeOut(at, fade, now) {
    const g = this.bus.gain, t0 = Math.max(at, now);
    const v0 = this.fadeValue(now), v1 = this.fadeValue(t0);
    try {
      g.cancelScheduledValues(now);
      g.setValueAtTime(v0, now);
      g.linearRampToValueAtTime(v1, t0 + 1e-4);
      g.linearRampToValueAtTime(0, t0 + fade);
    } catch (e) { /* ignore */ }
    this.fadeA = v1; this.fadeB = 0; this.fadeT0 = t0; this.fadeT1 = t0 + fade;
    this.stopAt = t0 + fade;
  }

  /** Time of the next bar line at or after nextT (or next beat if that bar is far away). */
  nextBoundary(now) {
    const spb = this.spb;
    let s = this.step, t = this.nextT;
    const toBar = (spb - (s % spb)) % spb;
    const tBar = t + toBar * this.stepDur;
    if (tBar - now <= 2.0) return tBar;
    const toBeat = (4 - (s % spb) % 4) % 4;
    return t + toBeat * this.stepDur;
  }

  /** Skip (without playing) to the first step at or after `now` (after a suspended context). */
  resync(now) {
    while (this.nextT < now) { if (this.step % this.spb === 0) this._barStart(this.nextT); this.nextT += this.stepDur; this.step++; }
  }

  _barStart(t) {
    if (this.pendingPhase) { this._applyPhase(this.pendingPhase); this.pendingPhase = 0; this.eng._setDelay(this); }
    this.bar++;
    const def = this.def, pb = this.bar % 4;
    this.phraseBar = pb;
    this.letter = def.form[Math.floor(this.bar / 4) % def.form.length];
    const prog = def.prog[this.letter] || def.prog.A;
    const c = prog[pb];
    this.chordNew = pb === 0 || prog[pb - 1] !== c || c !== this.chord;
    this.chord = c;
    let n = 1; while (pb + n < 4 && prog[pb + n] === c) n++;
    this.chordBars = n;
    // sky mood (explore): brightness of filtered layers
    const mc = def.moods ? (def.moods[this.eng.mood] || def.moods.dusk || null) : null;
    if (mc !== this.moodCfg) {
      this.moodCfg = mc;
      if (mc) for (const L of this.layers) if (L.filter) { try { L.filter.frequency.setTargetAtTime(L.def.cutoff * (mc.bright ?? 1), t, 1.5); } catch (e) { /* ignore */ } }
    }
  }

  _updateGains(t, immediate = false) {
    const I = this.eng.intensity, mood = this.eng.mood;
    for (const L of this.layers) {
      const d = L.def;
      let f = (d.on ?? 0) > 0 ? smooth(d.on - 0.06, d.on + 0.08, I) : 1;
      if (d.off != null) f *= 1 - smooth(d.off - 0.06, d.off + 0.08, I);
      if (d.phase && this.phase < d.phase) f = 0;
      if (d.moods && !d.moods.includes(mood)) f = 0;
      if (this.eng.solo && this.eng.solo !== d.name) f = 0;
      const target = (d.level ?? 0.5) * f;
      L.on = f > 0.01;
      if (Math.abs(target - L.target) < 0.004) continue;
      L.target = target;
      try {
        if (immediate) L.g.gain.setValueAtTime(target, t);
        else L.g.gain.setTargetAtTime(target, t, d.tau ?? 0.45);
      } catch (e) { /* ignore */ }
    }
  }

  /** Schedule everything that starts on the current step at time t. */
  scheduleStep(t) {
    const spb = this.spb, pos = this.step % spb;
    if (pos === 0) this._barStart(t);
    if (pos % 4 === 0) this._updateGains(t);
    const eng = this.eng, rng = eng.rng, kit = eng.kit;
    const root = this.def.root + this.transpose, scale = this.scale, sd = this.stepDur;
    const swing = (this.def.swing && (pos & 1)) ? this.def.swing * sd : 0;
    const accent = pos === 0 ? 1 : pos % 4 === 0 ? 0.9 : pos % 2 === 0 ? 0.8 : 0.7;
    const gs = this.bar * spb + pos;                // global step for multi-bar patterns
    for (let li = 0; li < this.layers.length; li++) {
      const L = this.layers[li], d = L.def, o = L.o;
      if (!L.on) continue;
      if (d.sections && !d.sections.includes(this.letter)) continue;
      const hum = d.hum ?? 0.006;
      const tt = t + swing + (rng() - 0.5) * 2 * hum;
      const vj = 1 + (rng() - 0.5) * 0.16;
      const prio = d.prio ?? (d.kind === 'drum' || d.kind === 'melody' ? 2 : 1);
      const fn = kit[o.fn];
      switch (d.kind) {
        case 'pad': {
          let dur;
          if (L.seq) { const e = L.seq[pos % L.seq.length]; if (!e) break; dur = e.len * sd; }
          else { if (pos !== 0 || !this.chordNew) break; dur = this.chordBars * spb * sd; }
          if (pos === 0 || L.voicing.length === 0) {
            const pcs = eng._pcs;
            const nt = d.sevenths ? 4 : 3;
            pcs.length = nt;
            for (let k = 0; k < nt; k++) pcs[k] = pcOf(degMidi(root, scale, this.chord + 2 * k));
            voiceLead(L.prev, pcs, d.voices ?? 3, d.lo ?? 55, d.hi ?? 74, L.voicing);
            L.prev.length = L.voicing.length; for (let k = 0; k < L.voicing.length; k++) L.prev[k] = L.voicing[k];
          }
          const v = 0.8 * vj * (L.seq ? accent + 0.1 : 1);
          for (let k = 0; k < L.voicing.length; k++) fn.call(kit, L.input, tt + k * 0.006, L.voicing[k], dur, v, o, prio);
          break;
        }
        case 'seq': {
          const e = L.seq[gs % L.seq.length];
          if (!e) break;
          const c = e.tok.charCodeAt(0);
          let deg;
          if (c >= 48 && c <= 57) { const k = c - 48; deg = this.chord + (k < 4 ? 2 * k : 7 + 2 * (k - 4)); }
          else if (c >= 97 && c <= 104) deg = this.chord + (c - 97);
          else break;
          const m = degMidi(root, scale, deg) + (d.oct ?? 0);
          if (o.cutI) o.cut = (INSTRUMENTS[d.inst]?.cut ?? 600) * (1 + o.cutI * eng.intensity);
          fn.call(kit, L.input, tt, m, e.len * sd * (d.gate ?? 0.92), accent * vj * (d.vel ?? 1), o, prio);
          break;
        }
        case 'drum': {
          const set = (L.fill && this.phraseBar === 3) ? L.fill : L.drums;
          for (let k = 0; k < set.length; k++) {
            const arr = set[k][1], v = arr[gs % arr.length];
            if (v > 0) kit[set[k][0]](L.input, tt + (rng() - 0.5) * 0.004, v * vj * (d.vel ?? 1), o, prio);
          }
          break;
        }
        case 'melody': {
          const arr = L.map[this.letter];
          const notes = arr && arr[this.phraseBar * spb + pos];
          if (!notes) break;
          for (let k = 0; k < notes.length; k++) {
            const [deg, steps, vel] = notes[k];
            fn.call(kit, L.input, tt, degMidi(root, scale, deg) + (d.oct ?? 0), steps * sd * 0.96, vel * vj, o, prio);
          }
          break;
        }
        case 'gen': {
          if (pos % (d.every ?? 2) !== 0) break;
          const dens = (d.density ?? 0.3) * (this.moodCfg?.density ?? 1) * (0.8 + 0.4 * eng.intensity);
          if (rng() >= dens) break;
          const ms = this.melScale, lo = d.lo ?? 0, hi = d.hi ?? 9;
          let step = Math.floor(rng() * 5) - 2; if (step === 0) step = rng() < 0.5 ? -1 : 1;
          let n = L.last + step; if (n < lo) n = lo + 1; if (n > hi) n = hi - 1;
          L.last = n;
          fn.call(kit, L.input, tt, degMidi(root, ms, n) + (d.oct ?? 0), 0.5, (0.55 + 0.4 * rng()) * (pos === 0 ? 1 : 0.85), o, prio);
          break;
        }
        default: break;
      }
    }
    this.step++;
  }

  dispose() {
    for (const l of this.lfos) { try { l.stop(); } catch (e) { /* ignore */ } }
    for (const n of this.nodes) { try { n.disconnect(); } catch (e) { /* ignore */ } }
    this.layers.length = 0;
  }
}

// =====================================================================================================================
export class MusicEngine {
  /**
   * @param {BaseAudioContext} ctx
   * @param {AudioNode} out   destination (audio.musicBus, or ctx.destination offline)
   * @param {{offline?:boolean, seed?:number, maxVoices?:number, solo?:string}} opts
   */
  constructor(ctx, out, opts = {}) {
    this.ctx = ctx;
    this.offline = !!opts.offline;
    this.solo = opts.solo || null;
    this.rng = makeRng(opts.seed ?? 20261205);
    this.kit = new SynthKit(ctx, { rng: this.rng, maxVoices: opts.maxVoices ?? 24 });
    this.tracks = []; this.main = null;
    this.intensity = 0; this.intensityTarget = 0;
    this.mood = 'dusk'; this.slow = 1; this.volume = 1;
    this.lastNow = 0;
    this._pcs = [];
    this._lastSting = {};
    this.stingCount = 0;

    // ---- mix graph
    const g = (v) => { const n = ctx.createGain(); n.gain.value = v; return n; };
    this.sum = g(1);
    this.sceneSum = g(1); this.sceneSum.connect(this.sum);
    this.stingBus = g(1); this.stingBus.connect(this.sum);
    // reverb send
    this.revIn = g(1);
    this.reverb = ctx.createConvolver();
    try { this.reverb.buffer = this._impulse(2.4); } catch (e) { /* ignore */ }
    this.revOut = g(0.85);
    this.revIn.connect(this.reverb); this.reverb.connect(this.revOut); this.revOut.connect(this.sum);
    // feedback delay send (low-passed loop, feedback < 0.4 → always decays)
    this.dlyIn = g(1);
    this.delay = ctx.createDelay(2.5); this.delay.delayTime.value = 0.4;
    this.dlyLP = ctx.createBiquadFilter(); this.dlyLP.type = 'lowpass'; this.dlyLP.frequency.value = 2600;
    this.dlyHP = ctx.createBiquadFilter(); this.dlyHP.type = 'highpass'; this.dlyHP.frequency.value = 180;
    this.dlyFb = g(0.34); this.dlyOut = g(0.55);
    this.dlyIn.connect(this.dlyHP); this.dlyHP.connect(this.delay); this.delay.connect(this.dlyLP);
    this.dlyLP.connect(this.dlyFb); this.dlyFb.connect(this.delay);
    this.dlyLP.connect(this.dlyOut); this.dlyOut.connect(this.sum); this.dlyOut.connect(this.revIn);
    this.stingRev = g(0.45); this.stingBus.connect(this.stingRev); this.stingRev.connect(this.revIn);
    this.stingDly = g(0.18); this.stingBus.connect(this.stingDly); this.stingDly.connect(this.dlyIn);
    // slow-motion low-pass, glue compressor, master volume
    this.slowLP = ctx.createBiquadFilter(); this.slowLP.type = 'lowpass'; this.slowLP.frequency.value = 20000; this.slowLP.Q.value = 0.5;
    this.comp = ctx.createDynamicsCompressor();
    this.comp.threshold.value = -14; this.comp.knee.value = 8; this.comp.ratio.value = 3; this.comp.attack.value = 0.006; this.comp.release.value = 0.25;
    this.master = g(OUTPUT_GAIN);
    // brick-wall safety limiter after the volume (stinger pile-ups can never clip the music bus)
    this.limiter = ctx.createDynamicsCompressor();
    this.limiter.threshold.value = -4; this.limiter.knee.value = 0; this.limiter.ratio.value = 20; this.limiter.attack.value = 0.001; this.limiter.release.value = 0.12;
    this.sum.connect(this.slowLP); this.slowLP.connect(this.comp); this.comp.connect(this.master); this.master.connect(this.limiter); this.limiter.connect(out);
    this.out = out;
  }

  /** Generated stereo hall impulse: 25 ms pre-delay, darkening exponential tail. */
  _impulse(sec) {
    const ctx = this.ctx, sr = ctx.sampleRate, n = Math.floor(sec * sr), pre = Math.floor(0.025 * sr);
    const ir = ctx.createBuffer(2, n, sr), r = makeRng(4242);
    let energy = 0;
    for (let ch = 0; ch < 2; ch++) {
      const d = ir.getChannelData(ch);
      let lp = 0;
      for (let i = pre; i < n; i++) {
        const t = (i - pre) / sr, w = r() * 2 - 1;
        const k = 0.6 - 0.5 * Math.min(1, t / sec);
        lp += (w - lp) * k;
        d[i] = lp * Math.exp(-t / 0.5) * Math.min(1, t / 0.03);
        energy += d[i] * d[i];
      }
    }
    const norm = 1.1 / Math.sqrt(energy / 2 || 1);
    for (let ch = 0; ch < 2; ch++) { const d = ir.getChannelData(ch); for (let i = 0; i < n; i++) d[i] *= norm; }
    return ir;
  }

  _setDelay(tr) {
    const steps = tr.def.delaySteps ?? 3;
    try { this.delay.delayTime.setTargetAtTime(Math.min(2.4, steps * tr.stepDur), Math.max(0, this.lastNow), 0.3); } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------ control
  get sceneName() { return this.main ? this.main.name : 'silence'; }

  /** Change scene at the next bar (crossfade `fade` s). Same scene + new phase → phase change at the next bar. */
  setScene(name, opts = {}, now = this.lastNow) {
    opts = opts || {};
    const fade = Math.min(8, Math.max(0.05, Number(opts.fade ?? 1.5) || 1.5));
    if (name !== 'silence' && !SCENES[name]) return false;
    const main = this.main;
    if (main && main.name === name && !main.stopAt) {
      const ph = opts.phase | 0;
      if (ph && ph !== main.phase) main.pendingPhase = ph;
      return true;
    }
    const at = main && !main.stopAt ? main.nextBoundary(now) : now + 0.05;
    if (main && !main.stopAt) main.fadeOut(at, fade, now);
    if (name === 'silence') { this.main = null; return true; }
    const tr = new Track(this, name, SCENES[name], at, main ? fade : Math.max(fade, 0.6), opts.phase | 0 || 1);
    this.tracks.push(tr);
    this.main = tr;
    this._setDelay(tr);
    return true;
  }

  setIntensity(v, immediate = false) {
    v = Number(v);
    if (!Number.isFinite(v)) return;
    this.intensityTarget = Math.min(1, Math.max(0, v));
    if (immediate) this.intensity = this.intensityTarget;
  }

  setVolume(v, now = this.lastNow) {
    v = Math.min(1.5, Math.max(0, Number(v) || 0));
    if (Math.abs(v - this.volume) < 0.002) return;
    this.volume = v;
    try { this.master.gain.setTargetAtTime(v * OUTPUT_GAIN, now, 0.08); } catch (e) { /* ignore */ }
  }

  /** Slow-motion feel: close a low-pass and sag the pitch a little (s = game.time.slow, 0.25..1). */
  setSlow(s, now = this.lastNow) {
    s = Math.min(1, Math.max(0.05, Number(s) || 1));
    if (Math.abs(s - this.slow) < 0.01) return;
    this.slow = s;
    const k = Math.min(1, Math.max(0, (s - 0.25) / 0.75));
    const f = s >= 0.995 ? 20000 : 650 * Math.pow(26, k);
    try {
      this.slowLP.frequency.setTargetAtTime(f, now, 0.09);
      this.kit.detune.offset.setTargetAtTime(-(1 - s) * 45, now, 0.12);
    } catch (e) { /* ignore */ }
  }

  /** Briefly lower the scene (not the stinger) by `db` for `sec`. */
  duckScene(db, sec, now) {
    const g = this.sceneSum.gain, lvl = Math.pow(10, -db / 20);
    try { g.setTargetAtTime(lvl, now, 0.06); g.setTargetAtTime(1, now + sec, 0.7); } catch (e) { /* ignore */ }
  }

  /** Advance the scheduler to audio time `now`. */
  tick(now) {
    let dt = now - this.lastNow;
    if (!(dt >= 0) || dt > 1) dt = 0;
    this.lastNow = now;
    // intensity glides (fast up, slower down) so layers breathe instead of flickering
    const d = this.intensityTarget - this.intensity;
    this.intensity += d * Math.min(1, dt * (d > 0 ? 1.6 : 0.6));
    if (Math.abs(this.intensityTarget - this.intensity) < 0.002) this.intensity = this.intensityTarget;
    const horizon = now + LOOKAHEAD;
    for (let i = 0; i < this.tracks.length; i++) {
      const tr = this.tracks[i];
      if (tr.nextT < now - 0.25) tr.resync(now);
      let guard = 0;
      while (tr.nextT < horizon && guard++ < 64) {
        if (tr.stopAt && tr.nextT > tr.stopAt) break;
        tr.scheduleStep(tr.nextT);
        tr.nextT += tr.stepDur;
      }
    }
    // drop faded-out tracks once their tails are gone (realtime only: offline pre-scheduling runs ahead of rendering)
    if (!this.offline) {
      for (let i = this.tracks.length - 1; i >= 0; i--) {
        const tr = this.tracks[i];
        if (tr.stopAt && now > tr.stopAt + 5) { tr.dispose(); this.tracks.splice(i, 1); }
      }
    }
  }

  // ------------------------------------------------------------------ stingers
  /** One-shot musical cue in the key of the current scene. Unknown names are ignored. */
  stinger(name, now = this.lastNow) {
    if (!STINGERS.includes(name)) return false;
    const last = this._lastSting[name] ?? -1e9;
    if (now - last < (name === 'kill' ? 0.15 : 0.5)) return false;
    this._lastSting[name] = now;
    this.stingCount++;
    const k = this.kit, B = this.stingBus, t = now + 0.03;
    const R = this.main ? this.main.def.root + this.main.transpose : 50;
    const bell = INSTRUMENTS.bell, kal = INSTRUMENTS.kalimba, glass = INSTRUMENTS.glass, P = 2;
    switch (name) {
      case 'kill':
        k.fm(B, t, R + 24, 0.3, 0.42, bell, P);
        k.fm(B, t + 0.085, R + 31, 0.3, 0.48, bell, P);
        break;
      case 'unlock':
        [31, 36, 40].forEach((s, i) => k.fm(B, t + i * 0.07, R + s, 0.3, 0.45, glass, P));
        k.fm(B, t + 0.22, R + 43, 0.3, 0.4, kal, P);
        break;
      case 'wave':
        this.duckScene(3, 1.2, now);
        k.taiko(B, t, 1, {}, P); k.taiko(B, t + 0.21, 0.6, { taikoPitch: 1.12 }, P);
        for (const s of [-12, -5, 0, 3]) k.brass(B, t + 0.21, R + s, 0.75, 0.85, { bright: 1.2, release: 0.5 }, P);
        k.sweep(B, t, 0.5, 0.35, 500, 3000, P);
        break;
      case 'slowmo':
        this.duckScene(4, 1.0, now);
        k.boom(B, t, 0.95, {}, P);
        k.sweep(B, t, 1.2, 0.5, 3200, 180, P);
        break;
      case 'victory': {
        this.duckScene(9, 3.4, now);
        [0, 7, 5, 9, 7].forEach((s, i) => k.fm(B, t + i * 0.1, R + 24 + s, 0.3, 0.6, bell, P));
        const t2 = t + 0.58;
        k.taiko(B, t2, 0.9, {}, P);
        for (const s of [-12, -5, 0, 4, 7]) k.brass(B, t2, R + s, 2.0, 0.55, { release: 1.2, attack: 0.05 }, P);
        for (const s of [12, 16, 19]) k.choir(B, t2, R + s, 2.2, 0.6, { attack: 0.25, release: 1.6 }, P);
        k.fm(B, t2 + 0.1, R + 38, 0.3, 0.45, glass, P);
        break;
      }
      case 'defeat': {
        this.duckScene(9, 3.6, now);
        k.boom(B, t, 0.4, { boomHi: 60 }, P);
        for (const s of [-12, -5, 3]) k.pad(B, t, R + s, 2.4, 0.9, { attack: 0.4, release: 2.0 }, P);
        [19, 17, 15, 14, 12].forEach((s, i) => k.fm(B, t + 0.2 + i * 0.38, R + s, 0.3, 0.5 - i * 0.04, bell, P));
        break;
      }
      case 'rankup': {
        this.duckScene(5, 2.2, now);
        [0, 7, 5, 9, 7, 12].forEach((s, i) => k.fm(B, t + i * 0.075, R + 24 + s, 0.3, 0.5, kal, P));
        const t2 = t + 0.5;
        for (const s of [24, 28, 31]) k.fm(B, t2, R + s, 0.3, 0.42, bell, P);
        for (const s of [0, 4, 7, 12]) k.choir(B, t2, R + s, 1.6, 0.7, { attack: 0.2, release: 1.4 }, P);
        break;
      }
      default: break;
    }
    return true;
  }

  stats(now = this.lastNow) {
    return {
      scene: this.sceneName, intensity: +this.intensity.toFixed(3), tracks: this.tracks.length,
      voices: this.kit.count(now), peakVoices: this.kit.peakVoices, notes: this.kit.notes, skipped: this.kit.skipped,
      phase: this.main ? this.main.phase : 0, bar: this.main ? this.main.bar : -1, letter: this.main ? this.main.letter : '',
    };
  }

  /** Disconnect everything (realtime shutdown). */
  dispose() {
    for (const tr of this.tracks) tr.dispose();
    this.tracks.length = 0; this.main = null;
    try { this.kit.detune.stop(); } catch (e) { /* ignore */ }
    try { this.limiter.disconnect(); } catch (e) { /* ignore */ }
  }
}
