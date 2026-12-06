// Procedural WebAudio sound system (no audio files). docs/CONTRACTS.md §9.
//
// SOUND NAMES (all synthesized in src/fx/sounds.js; "(loop)" = seamless loop buffer). A sound only loops when the
// caller passes {loop: true} (and must keep the handle to stop it); without it every sound, loops included, is a one-shot.
//   spells:    fireball_cast  fireball_fly(loop)  explosion_small  explosion_big  lightning  frost_loop(loop)  ice_crack
//              gust  slash  rift_whoosh  earth_rumble  meteor_fall  gravity_hum(loop)  ward_block  parry  charge_loop(loop)
//              summon  magic_generic  fizzle  freeze  fusion_charge
//   materials: stone_hit  wood_hit  stone_break  wood_break  glass_break  fire_loop(loop)  splash
//   UI:        ui_click  ui_hover  ui_open
//   player:    hurt  death  spawn  whoosh  tk_grab  tk_throw  heartbeat  footstep  jump  land  punch
//   creatures: boss_roar  boss_stomp  golem_step  wisp_hum(loop)
//   flow:      victory  defeat  wave_start
//   weapons / items / tools: sword_swing  sword_hit  bow_draw  bow_release  arrow_hit  hammer_hit  gun_shot
//              potion_drink  heal  pickup  equip  build_place  teleport
//   aliases (sounds.js ALIASES): melee_hit→sword_hit, hit→punch, impact→stone_hit, thunder→lightning, cast→magic_generic, ...
//
// API: audio.unlock()  audio.play(name, pos|null, {volume, pitch, loop, filter, ref, priority}) -> handle
//        handle: {stop(fadeSec), setPosition(v), setVolume(v), setPitch(p), setFilter(freq), playing}
//      audio.setMasterVolume(v)  audio.duck(amount 0..1, seconds)  audio.update(dt)
//      audio.ctx (AudioContext|null)  audio.musicBus (GainNode for the music system)  audio.unlocked
//      audio.renderOffline(name, variant) -> Promise<AudioBuffer>  audio.stats()
//   opts.filter: number (low-pass cutoff Hz) or {type:'lowpass'|'highpass'|'bandpass'|..., freq, q, gain} — lets many
//   items share one sound with a different colour; opts.pitch multiplies the playback rate.
// Graph: voice(src → [filter] → gain → [panner]) → sfxBus ─┬→ master → compressor → limiter → destination
//                                                         └→ reverbSend → convolver ↗
//        musicBus → duck → master (music bypasses the SFX reverb)
// Never throws: a locked/suspended/missing context returns a no-op handle.
import { SOUNDS, ALIASES, SAMPLE_RATE, renderSound } from './sounds.js';

const NULL_HANDLE = Object.freeze({ stop() {}, setPosition() {}, setVolume() {}, setPitch() {}, setFilter() {}, playing: false });
const MAX_VOICES = 24;
const MAX_SAME = 5;              // simultaneous voices of one name
const MAX_DIST = 90;             // one-shots farther than this are skipped
const SLOWMO_NAMES = new Set(['whoosh', 'slash', 'sword_swing', 'gust', 'tk_throw', 'rift_whoosh', 'fireball_fly', 'meteor_fall', 'teleport']);
// background render order: the most common sounds first
const PRIORITY_ORDER = ['ui_hover', 'ui_click', 'ui_open', 'footstep', 'jump', 'land', 'fireball_cast', 'explosion_small', 'stone_hit', 'wood_hit',
  'hurt', 'lightning', 'slash', 'whoosh', 'tk_grab', 'tk_throw', 'splash', 'fire_loop', 'fireball_fly', 'ice_crack', 'gust', 'magic_generic'];

// the most expensive sounds to render (~15-25 ms each on desktop): rendered last in the background queue
const HEAVY_LAST = ['glass_break', 'summon', 'explosion_big', 'boss_roar', 'victory'];

class Voice {
  constructor() {
    this.gen = 0; this.active = false;
    this.src = null; this.gain = null; this.panner = null; this.filter = null;
    this.name = ''; this.prio = 0; this.start = 0; this.loop = false; this.rate = 1; this.slowmo = false; this.vol = 1;
  }
}

class Handle {
  constructor(audio, v) { this._a = audio; this._v = v; this._g = v.gen; }
  get playing() { return this._v.active && this._v.gen === this._g; }
  stop(fade = 0.05) { if (this.playing) this._a._stopVoice(this._v, fade); }
  setPosition(p) {
    if (!this.playing || !this._v.panner || !p) return;
    try { const pn = this._v.panner; if (pn.positionX) { pn.positionX.value = p.x; pn.positionY.value = p.y; pn.positionZ.value = p.z; } else pn.setPosition(p.x, p.y, p.z); } catch (e) { /* ignore */ }
  }
  setVolume(vol) {
    if (!this.playing) return;
    try { this._v.vol = vol; this._v.gain.gain.setTargetAtTime(Math.max(0, vol) * this._v.base, this._a.ctx.currentTime, 0.03); } catch (e) { /* ignore */ }
  }
  setPitch(p) {
    if (!this.playing) return;
    try { this._v.rate = p * this._v.jitter; this._v.src.playbackRate.setTargetAtTime(Math.max(0.05, this._v.rate * this._a._slowFactor(this._v)), this._a.ctx.currentTime, 0.03); } catch (e) { /* ignore */ }
  }
  setFilter(freq) {
    if (!this.playing || !this._v.filter) return;
    try { this._v.filter.frequency.setTargetAtTime(freq, this._a.ctx.currentTime, 0.03); } catch (e) { /* ignore */ }
  }
}

export class Audio {
  constructor(game) {
    this.game = game;
    this.ctx = null;
    this.unlocked = false;
    this.musicBus = null;
    this.master = null;
    this.masterVolume = game.settings?.volume ?? 0.8;
    this.raw = new Map();         // name -> Float32Array[] (variants)
    this._partial = new Map();    // name -> variants rendered so far by the background loop (incomplete sounds)
    this._renderPending = false;
    this.buffers = new Map();     // name -> AudioBuffer[]
    this.voices = [];             // active voices
    this._pool = [];
    for (let i = 0; i < MAX_VOICES + 8; i++) this._pool.push(new Voice());
    this.lastPlay = new Map();
    this._warned = new Set();
    this._renderQueue = [];
    this._listenerOk = true;
    this._lastSlow = 1;
    this.renderMs = 0;
  }

  init() {
    const g = this.game;
    const onGesture = () => this.unlock();
    try {
      for (const ev of ['pointerdown', 'keydown', 'touchstart', 'mousedown']) addEventListener(ev, onGesture, { capture: true, passive: true });
      g.renderer?.xr?.addEventListener?.('sessionstart', () => {
        onGesture();
        // inside an immersive session no DOM gesture arrives: controller select/squeeze resume the context instead
        try { const s = g.renderer.xr.getSession?.(); for (const ev of ['selectstart', 'squeezestart']) s?.addEventListener?.(ev, onGesture); } catch (e) { /* ignore */ }
      });
      // hidden tab: suspend the context (loops and music stop draining CPU/battery); resume when visible again
      if (typeof document !== 'undefined') document.addEventListener('visibilitychange', () => this._syncSuspend());
      g.events?.on?.('xr:start', onGesture);
      g.events?.on?.('flat:start', onGesture);
    } catch (e) { /* ignore */ }
    // render every sound in the background (one per task, common ones first) so play() rarely renders synchronously
    const names = Object.keys(SOUNDS);
    const rest = names.filter((n) => !PRIORITY_ORDER.includes(n) && !HEAVY_LAST.includes(n));
    this._renderQueue = PRIORITY_ORDER.filter((n) => SOUNDS[n]).concat(rest, HEAVY_LAST.filter((n) => SOUNDS[n] && !PRIORITY_ORDER.includes(n)));
    this._scheduleRender();
  }

  /**
   * Background render loop: each task renders ONE variant at a time with a 6 ms budget checked between variants
   * (a whole multi-variant sound in one go could block for ~25 ms on desktop, ~100 ms on Quest). While an XR
   * session is presenting, only one variant is rendered per task and tasks are spaced out, so a frame never
   * pays for more than one variant.
   */
  _scheduleRender() {
    if (!this._renderQueue.length || this._renderPending) return;
    const xr = !!this.game?.renderer?.xr?.isPresenting;
    this._renderPending = true;
    setTimeout(() => {
      this._renderPending = false;
      const inXR = !!this.game?.renderer?.xr?.isPresenting;
      const t0 = performance.now();
      do {
        const q = this._renderQueue;
        if (!q.length) break;
        if (this._renderVariantStep(q[0])) q.shift();
      } while (!inXR && performance.now() - t0 < 6);
      this._scheduleRender();
    }, xr ? 20 : 0);
  }

  /** Render the next missing variant of a sound; returns true once the sound is complete (or unknown). */
  _renderVariantStep(name) {
    if (this.raw.has(name)) return true;
    const def = SOUNDS[name];
    if (!def) return true;
    const t0 = performance.now();
    const part = this._partial.get(name) || [];
    part.push(renderSound(name, part.length, SAMPLE_RATE));
    this.renderMs += performance.now() - t0;
    if (part.length >= (def.variants || 1)) { this._partial.delete(name); this.raw.set(name, part); return true; }
    this._partial.set(name, part);
    return false;
  }

  /**
   * Ask for sounds to be rendered soon (in the background, ahead of the rest of the queue) so their first
   * play() does not render synchronously. Call from equip()/mode start with the names you are about to use.
   */
  prewarm(names) {
    if (!names) return;
    const list = typeof names === 'string' ? [names] : names;
    const q = this._renderQueue || (this._renderQueue = []);
    const idle = q.length === 0;
    for (let i = list.length - 1; i >= 0; i--) {
      const n = list[i];
      if (!SOUNDS[n] || this.raw.has(n)) continue;
      const k = q.indexOf(n);
      if (k >= 0) q.splice(k, 1);
      q.unshift(n);
    }
    if (idle && q.length) this._scheduleRender();
  }
  preload(names) { this.prewarm(names); }

  /** Float32 variants of a sound (rendered on first use). */
  _ensureRaw(name) {
    let r = this.raw.get(name);
    if (r) return r;
    const def = SOUNDS[name];
    if (!def) return null;
    const t0 = performance.now();
    r = this._partial.get(name) || [];   // reuse variants the background loop already rendered
    this._partial.delete(name);
    for (let k = r.length; k < (def.variants || 1); k++) r.push(renderSound(name, k, SAMPLE_RATE));
    this.raw.set(name, r);
    this.renderMs += performance.now() - t0;
    return r;
  }

  _ensureBuffers(name) {
    let b = this.buffers.get(name);
    if (b) return b;
    const raw = this._ensureRaw(name);
    if (!raw || !this.ctx) return null;
    b = raw.map((data) => {
      const buf = this.ctx.createBuffer(1, data.length, SAMPLE_RATE);
      buf.copyToChannel(data, 0);
      return buf;
    });
    this.buffers.set(name, b);
    return b;
  }

  // ------------------------------------------------------------------------------- context
  _createContext() {
    if (this.ctx) return this.ctx;
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return null;
    let ctx;
    try { ctx = new AC({ latencyHint: 'interactive' }); } catch (e) { try { ctx = new AC(); } catch (e2) { return null; } }
    this.ctx = ctx;
    // master chain
    this.master = ctx.createGain(); this.master.gain.value = this.masterVolume;
    const comp = ctx.createDynamicsCompressor();
    comp.threshold.value = -16; comp.knee.value = 10; comp.ratio.value = 4; comp.attack.value = 0.004; comp.release.value = 0.22;
    const lim = ctx.createDynamicsCompressor();
    lim.threshold.value = -2; lim.knee.value = 0; lim.ratio.value = 20; lim.attack.value = 0.001; lim.release.value = 0.1;
    this.master.connect(comp); comp.connect(lim); lim.connect(ctx.destination);
    this.compressor = comp; this.limiter = lim;
    // sfx bus + global reverb send
    this.sfxBus = ctx.createGain();
    this.sfxBus.connect(this.master);
    this.reverbSend = ctx.createGain(); this.reverbSend.gain.value = 0.2;
    this.convolver = ctx.createConvolver();
    try { this.convolver.buffer = this._impulse(ctx, 1.4); } catch (e) { /* ignore */ }
    this.sfxBus.connect(this.reverbSend); this.reverbSend.connect(this.convolver); this.convolver.connect(this.master);
    // music bus (controlled by the music system) → duck → master, bypassing the reverb
    this.musicBus = ctx.createGain();
    this.duckGain = ctx.createGain();
    this.musicBus.connect(this.duckGain); this.duckGain.connect(this.master);
    ctx.onstatechange = () => this._checkRunning();
    // buffers that were rendered before the context existed
    for (const name of this.raw.keys()) this._ensureBuffers(name);
    return ctx;
  }

  /** Generated stereo impulse response: early reflections + darkening exponential tail. */
  _impulse(ctx, sec) {
    const sr = ctx.sampleRate, n = Math.floor(sec * sr);
    const ir = ctx.createBuffer(2, n, sr);
    for (let ch = 0; ch < 2; ch++) {
      const d = ir.getChannelData(ch);
      let lp = 0, seed = 1234 + ch * 999;
      for (let i = 0; i < n; i++) {
        seed = (seed * 16807) % 2147483647;
        const w = seed / 2147483647 * 2 - 1, t = i / sr;
        const k = 0.55 - 0.45 * Math.min(1, t / sec);           // lowpass gets darker over time
        lp += (w - lp) * k;
        d[i] = lp * Math.exp(-t / 0.32) * (t < 0.008 ? t / 0.008 : 1);
      }
      for (const [t, g] of [[0.011, 0.5], [0.019, 0.35], [0.029, 0.28], [0.041, 0.2]]) d[Math.floor((t + ch * 0.003) * sr)] += g;
    }
    return ir;
  }

  /** Resume (create) the context. Call from user gestures; also hooked to pointerdown/keydown/XR sessionstart. */
  unlock() {
    try {
      const ctx = this._createContext();
      if (!ctx) return;
      if (ctx.state !== 'running') {
        const p = ctx.resume();
        if (p && p.then) p.then(() => this._checkRunning(), () => {});
      }
      this._checkRunning();
    } catch (e) { /* never throw from a gesture handler */ }
  }

  _checkRunning() {
    if (this.unlocked || !this.ctx || this.ctx.state !== 'running') return;
    this.unlocked = true;
    try { this.game.events?.emit?.('audio:unlock', { ctx: this.ctx }); } catch (e) { /* ignore */ }
  }

  setMasterVolume(v) {
    this.masterVolume = Math.max(0, Math.min(1.5, v));
    try { if (this.master) this.master.gain.setTargetAtTime(this.masterVolume, this.ctx.currentTime, 0.05); } catch (e) { /* ignore */ }
  }

  /** Briefly lower the music bus (big explosions, slow-motion moments). */
  duck(amount = 0.5, seconds = 0.6) {
    if (!this.duckGain || !this.ctx) return;
    try {
      const g = this.duckGain.gain, now = this.ctx.currentTime;
      g.cancelScheduledValues(now);
      g.setValueAtTime(g.value, now);
      g.setTargetAtTime(Math.max(0, 1 - amount), now, 0.04);
      g.setTargetAtTime(1, now + Math.max(0.05, seconds), 0.35);
    } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------------------- play
  play(name, pos = null, opts = {}) {
    try {
      const n = SOUNDS[name] ? name : ALIASES[name];
      const def = n && SOUNDS[n];
      if (!def) {
        if (!this._warned.has(name)) { this._warned.add(name); console.warn(`[audio] unknown sound '${name}'`); }
        return NULL_HANDLE;
      }
      opts = opts || {};
      const loop = opts.loop === true;   // explicit only: a discarded handle must never leave an endless drone
      let ctx = this.ctx;
      if (!ctx && loop) ctx = this._createContext();         // loops may start before the unlock and resume with it
      if (!ctx) return NULL_HANDLE;
      if (ctx.state !== 'running' && !loop) return NULL_HANDLE;   // never queue stale one-shots
      const now = ctx.currentTime;
      // per-name cooldown (prevents stacking the same hit 10x in one frame)
      if (!loop) {
        const last = this.lastPlay.get(n);
        if (last !== undefined && now - last < (def.cool ?? 0.03)) return NULL_HANDLE;
      }
      // distance cull for one-shots
      const head = this.game.rig?.head;
      if (pos && head && !loop) {
        const dx = pos.x - head.x, dy = pos.y - head.y, dz = pos.z - head.z;
        if (dx * dx + dy * dy + dz * dz > MAX_DIST * MAX_DIST) return NULL_HANDLE;
      }
      const prio = opts.priority ?? def.prio ?? 1;
      if (!this._makeRoom(n, prio, loop)) return NULL_HANDLE;
      const bufs = this._ensureBuffers(n);
      if (!bufs || !bufs.length) return NULL_HANDLE;
      this.lastPlay.set(n, now);
      const v = this._pool.find((x) => !x.active) || new Voice();
      v.gen++; v.active = true; v.name = n; v.prio = prio; v.start = now; v.loop = loop;
      v.slowmo = loop || SLOWMO_NAMES.has(n);
      const vary = def.vary ?? 0.05;
      v.jitter = 1 + (Math.random() * 2 - 1) * vary;
      v.rate = (opts.pitch ?? 1) * v.jitter;
      v.base = def.vol ?? 0.8; v.vol = opts.volume ?? 1;
      // nodes
      const src = ctx.createBufferSource();
      src.buffer = bufs[(Math.random() * bufs.length) | 0];
      src.loop = loop;
      src.playbackRate.value = Math.max(0.05, v.rate * this._slowFactor(v));
      const gain = ctx.createGain();
      gain.gain.value = Math.max(0, v.vol) * v.base;
      let head0 = src;
      v.filter = null;
      if (opts.filter) {
        const f = ctx.createBiquadFilter();
        const fo = typeof opts.filter === 'number' ? { type: 'lowpass', freq: opts.filter } : opts.filter;
        f.type = fo.type || 'lowpass';
        f.frequency.value = fo.freq ?? fo.frequency ?? 1200;
        if (fo.q !== undefined) f.Q.value = fo.q;
        if (fo.gain !== undefined) f.gain.value = fo.gain;
        src.connect(f); head0 = f; v.filter = f;
      }
      head0.connect(gain);
      v.panner = null;
      if (pos) {
        const p = ctx.createPanner();
        p.panningModel = def.hrtf || opts.hrtf ? 'HRTF' : 'equalpower';
        p.distanceModel = 'inverse';
        p.refDistance = opts.ref ?? def.ref ?? 3;
        p.maxDistance = 120;
        p.rolloffFactor = 1.1;
        if (p.positionX) { p.positionX.value = pos.x; p.positionY.value = pos.y; p.positionZ.value = pos.z; } else p.setPosition(pos.x, pos.y, pos.z);
        gain.connect(p); p.connect(this.sfxBus); v.panner = p;
      } else gain.connect(this.sfxBus);
      v.src = src; v.gain = gain;
      const gen = v.gen;
      src.onended = () => { if (v.gen === gen) this._release(v); };
      src.start(now);
      this.voices.push(v);
      return new Handle(this, v);
    } catch (e) {
      if (!this._warned.has('play-error')) { this._warned.add('play-error'); console.warn('[audio] play failed:', e && e.message); }
      return NULL_HANDLE;
    }
  }

  /**
   * Free a voice slot if needed: same-name cap, then global cap (steal lowest priority / oldest). A one-shot steals
   * other one-shots first and a long-running loop only when nothing else qualifies (owners of loops keep their handle
   * and would otherwise go silent for good).
   */
  _makeRoom(name, prio, loop = false) {
    let same = 0, oldestSame = null;
    for (const v of this.voices) if (v.name === name) { same++; if (!oldestSame || v.start < oldestSame.start) oldestSame = v; }
    if (same >= MAX_SAME && oldestSame) this._stopVoice(oldestSame, 0.03);
    if (this.voices.length < MAX_VOICES) return true;
    let victim = null;
    for (let pass = loop ? 1 : 0; pass < 2 && !victim; pass++) {
      for (const v of this.voices) {
        if (v.prio > prio || (pass === 0 && v.loop)) continue;
        if (!victim || v.prio < victim.prio || (v.prio === victim.prio && v.start < victim.start)) victim = v;
      }
    }
    if (!victim) return false;
    this._stopVoice(victim, 0.03);
    return true;
  }

  _stopVoice(v, fade = 0.05) {
    if (!v.active) return;
    try {
      const now = this.ctx.currentTime, f = Math.max(0.005, fade);
      v.gain.gain.cancelScheduledValues(now);
      v.gain.gain.setValueAtTime(v.gain.gain.value, now);
      v.gain.gain.linearRampToValueAtTime(0, now + f);
      v.src.stop(now + f + 0.02);
    } catch (e) { this._release(v); return; }
    const i = this.voices.indexOf(v);
    if (i >= 0) this.voices.splice(i, 1);
    v.active = false; v.gen++;
    const src = v.src, gain = v.gain, pan = v.panner, filt = v.filter;
    setTimeout(() => { try { src.disconnect(); filt?.disconnect(); gain.disconnect(); pan?.disconnect(); } catch (e) { /* ignore */ } }, (fade + 0.1) * 1000);
  }

  _release(v) {
    const i = this.voices.indexOf(v);
    if (i >= 0) this.voices.splice(i, 1);
    if (v.active) { try { v.src.disconnect(); v.filter?.disconnect(); v.gain.disconnect(); v.panner?.disconnect(); } catch (e) { /* ignore */ } }
    v.active = false; v.gen++;
    v.src = v.gain = v.panner = v.filter = null;
  }

  _slowFactor(v) {
    if (!v.slowmo) return 1;
    const s = this.game.time?.slow;
    return typeof s === 'number' && s < 1 ? 0.82 + 0.18 * Math.max(0, s) : 1;
  }

  /**
   * Suspend the context while the tab is hidden or the XR session is not visible (system menu, headset off) and
   * resume it afterwards. Only a suspension made here is undone here; runs once per change of the hidden state.
   */
  _syncSuspend() {
    const ctx = this.ctx;
    if (!ctx) return;
    const hide = (typeof document !== 'undefined' && document.hidden === true) || this.game.xrHidden === true;
    if (hide === !!this._hidden) return;
    this._hidden = hide;
    try {
      if (hide) {
        if (ctx.state === 'running') { this._autoSuspended = true; const p = ctx.suspend(); if (p && p.catch) p.catch(() => {}); }
      } else if (this._autoSuspended) {
        this._autoSuspended = false;
        const p = ctx.resume();
        if (p && p.then) p.then(() => this._checkRunning(), () => {});
      }
    } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------------------- frame
  update(dt) {
    const ctx = this.ctx;
    if (!ctx) return;
    this._syncSuspend();
    if (ctx.state !== 'running') return;
    const rig = this.game.rig;
    if (rig && this._listenerOk) {
      try {
        const L = ctx.listener, h = rig.head, q = rig.headQuat;
        // forward = (0,0,-1)·q, up = (0,1,0)·q
        const fx = -2 * (q.x * q.z + q.w * q.y), fy = -2 * (q.y * q.z - q.w * q.x), fz = -(1 - 2 * (q.x * q.x + q.y * q.y));
        const ux = 2 * (q.x * q.y - q.w * q.z), uy = 1 - 2 * (q.x * q.x + q.z * q.z), uz = 2 * (q.y * q.z + q.w * q.x);
        if (L.positionX) {
          L.positionX.value = h.x; L.positionY.value = h.y; L.positionZ.value = h.z;
          L.forwardX.value = fx; L.forwardY.value = fy; L.forwardZ.value = fz;
          L.upX.value = ux; L.upY.value = uy; L.upZ.value = uz;
        } else { L.setPosition(h.x, h.y, h.z); L.setOrientation(fx, fy, fz, ux, uy, uz); }
      } catch (e) { this._listenerOk = false; }
    }
    // slow motion: re-pitch looping / whoosh voices when the factor changes
    const slow = typeof this.game.time?.slow === 'number' ? this.game.time.slow : 1;
    if (Math.abs(slow - this._lastSlow) > 0.01) {
      this._lastSlow = slow;
      for (const v of this.voices) if (v.slowmo && v.active) { try { v.src.playbackRate.setTargetAtTime(v.rate * this._slowFactor(v), ctx.currentTime, 0.08); } catch (e) { /* ignore */ } }
    }
  }

  // ------------------------------------------------------------------------------- tests / tools
  /** Render a sound through an OfflineAudioContext (optionally with a filter). Resolves to an AudioBuffer. */
  renderOffline(name, variant = 0, opts = {}) {
    const n = SOUNDS[name] ? name : ALIASES[name];
    const raw = n ? this._ensureRaw(n) : null;
    if (!raw) return Promise.reject(new Error(`unknown sound ${name}`));
    const data = raw[Math.min(variant, raw.length - 1)];
    const OAC = window.OfflineAudioContext || window.webkitOfflineAudioContext;
    const oc = new OAC(1, data.length, SAMPLE_RATE);
    const buf = oc.createBuffer(1, data.length, SAMPLE_RATE);
    buf.copyToChannel(data, 0);
    const src = oc.createBufferSource();
    src.buffer = buf;
    let last = src;
    if (opts.filter) { const f = oc.createBiquadFilter(); f.type = 'lowpass'; f.frequency.value = opts.filter; src.connect(f); last = f; }
    last.connect(oc.destination);
    src.start(0);
    return oc.startRendering();
  }

  stats() {
    return {
      state: this.ctx ? this.ctx.state : 'none', unlocked: this.unlocked, voices: this.voices.length,
      rendered: this.raw.size, total: Object.keys(SOUNDS).length, renderMs: Math.round(this.renderMs),
    };
  }
}
