// Adaptive procedural soundtrack (docs/DESIGN.md "Adaptive music", docs/CONTRACTS.md §12.1). No audio files.
//
// API: music.setScene('title'|'explore'|'combat'|'boss'|'duel'|'tutorial'|'silence', {fade, phase})
//      music.setIntensity(0..1)   music.stinger('wave'|'kill'|'victory'|'defeat'|'unlock'|'rankup'|'slowmo')
//      music.update(dt)           volume = game.settings.musicVolume (read live)
// Additions: music.stats() → {scene, intensity, voices, peakVoices, notes, ...}; music.engine (MusicEngine | null);
//      scene aliases (sandbox/pve/online/menu → explore/combat/combat/title); setScene('victory'|'defeat') plays the stinger.
//
// Wiring: the engine (src/fx/musicEngine.js, score in musicScore.js, voices in musicSynth.js) is created on the shared
// AudioContext (game.audio.ctx → audio.musicBus) once the context runs ('audio:unlock'). Until then calls only record
// the wanted scene/intensity; with no audio system everything stays silent and nothing throws.
// Fallbacks: title plays at unlock if nobody chose a scene; 'mode:start' applies mode.musicScene; 'mode:end' with a
// victory/defeat outcome plays the stinger if the mode did not; progress rank-ups / achievements play rankup / unlock.
// Slow motion: game.time.slow < 1 closes a low-pass and sags the pitch slightly.
import { MusicEngine } from './musicEngine.js';
import { SCENES, SCENE_ALIASES, STINGERS } from './musicScore.js';

const MODE_SCENES = { title: 'title', sandbox: 'explore', pve: 'combat', duel: 'duel', online: 'combat', tutorial: 'tutorial' };

export class Music {
  constructor(game) {
    this.game = game;
    this.intensity = 0;
    this.scene = null;          // wanted scene name (applied when the engine exists)
    this.sceneOpts = null;
    this.engine = null;
    this._failed = false;
    this._stingAt = Object.create(null);   // audio time of the last stinger per name
    this._endCheck = null;
  }

  init() {
    const ev = this.game.events;
    if (!ev || typeof ev.on !== 'function') return;
    ev.on('audio:unlock', () => this._ensure());
    ev.on('mode:start', (e) => {
      const m = e && e.mode;
      if (!m || m.musicScene === '') return;
      const s = m.musicScene || MODE_SCENES[m.id];
      if (s && this._resolve(s) !== this.scene) this.setScene(s, { fade: 1.5 });
    });
    ev.on('mode:end', (e) => {
      const out = e && e.result && e.result.outcome;
      if (out === 'victory' || out === 'defeat') this._endCheck = { name: out, wait: 0.5 };
    });
    ev.on('progress:rankup', () => this.stinger('rankup'));
    ev.on('progress:achievement', () => this.stinger('unlock'));
  }

  _resolve(name) {
    if (typeof name !== 'string') return null;
    const n = SCENE_ALIASES[name] || name;
    return n === 'silence' || SCENES[n] ? n : null;
  }

  /** The running shared context, or null (no audio system / locked / closed). */
  _ctx() {
    const a = this.game.audio;
    if (!a || a.__null) return null;
    const ctx = a.ctx;
    if (!ctx || typeof ctx.createGain !== 'function' || ctx.state !== 'running' || !a.musicBus) return null;
    return ctx;
  }

  /** Create the engine on the shared context once it runs. */
  _ensure() {
    if (this.engine) return true;
    if (this._failed) return false;
    const ctx = this._ctx();
    if (!ctx) return false;
    try {
      const eng = new MusicEngine(ctx, this.game.audio.musicBus, {});
      const now = ctx.currentTime;
      eng.lastNow = now;
      eng.setVolume(this._volume(), now);
      eng.setIntensity(this.intensity, true);
      eng.mood = this.game.sky?.mood || 'dusk';
      this.engine = eng;
      const name = this.scene || 'title';
      this.scene = name;
      eng.setScene(name, Object.assign({}, this.sceneOpts || {}, { fade: 2.5 }), now);
    } catch (e) {
      this._failed = true; this.engine = null;
      this.game.reportError?.('music.init', e);
      return false;
    }
    return true;
  }

  _volume() {
    const v = this.game.settings?.musicVolume;
    return typeof v === 'number' && Number.isFinite(v) ? v : 0.6;
  }

  setScene(name, opts = {}) {
    const n = this._resolve(name);
    if (!n) { if (name === 'victory' || name === 'defeat') this.stinger(name); return; }
    this.scene = n; this.sceneOpts = opts || {};
    if (n === 'combat' || n === 'boss' || n === 'duel') this._endCheck = null;
    const ctx = this.engine && this._ctx();
    if (ctx) { try { this.engine.setScene(n, this.sceneOpts, ctx.currentTime); } catch (e) { this.game.reportError?.('music.setScene', e); } }
  }

  setIntensity(v) {
    v = Number(v);
    if (!Number.isFinite(v)) return;
    this.intensity = Math.min(1, Math.max(0, v));
    if (this.engine) this.engine.setIntensity(this.intensity);
  }

  stinger(name) {
    if (!STINGERS.includes(name)) return;
    const ctx = this.engine && this._ctx();
    if (!ctx) return;
    try { if (this.engine.stinger(name, ctx.currentTime)) this._stingAt[name] = ctx.currentTime; } catch (e) { this.game.reportError?.('music.stinger', e); }
  }

  update(dt) {
    if (!this.engine && !this._ensure()) return;
    const ctx = this._ctx();
    if (!ctx) return;                                    // suspended: the clock stands still, schedule nothing
    const eng = this.engine, g = this.game, now = ctx.currentTime;
    eng.setVolume(this._volume(), now);
    eng.setSlow(typeof g.time?.slow === 'number' ? g.time.slow : 1, now);
    const mood = g.sky?.mood;
    if (typeof mood === 'string') eng.mood = mood;
    // fallback result stinger (only if the mode did not play one itself)
    const ec = this._endCheck;
    if (ec && (ec.wait -= dt) <= 0) {
      this._endCheck = null;
      const last = this._stingAt[ec.name];
      if (last === undefined || now - last > 3) this.stinger(ec.name);
    }
    eng.tick(now);
  }

  stats() {
    return this.engine ? this.engine.stats() : { scene: this.scene || 'none', intensity: this.intensity, voices: 0, peakVoices: 0, notes: 0, tracks: 0, running: false };
  }
}
