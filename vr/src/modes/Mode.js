// Base class of every game mode + shared flow helpers. See the header of Modes.js for how to add a mode.
//
// Lifecycle (driven by Modes): constructor(game, modes) → [transition cleanup, world reset, player respawn at
// playerSpawn()] → enter(opts) → 'mode:start' → update(dt) every unpaused frame → exit() when another mode starts.
// Hooks are called from the event bus IN THE MIDDLE of other systems' updates: only change mode state there and
// react in update() / timers (never clear actors or reset the world inside a hook).
import * as THREE from 'three';
import { ENEMY_INFO, ELITE_INFO } from './waves.js';

const _v = new THREE.Vector3();
const _c = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0);
/** Modes that write records (a reset during them marks the run 記録なし). */
const SCORED = /^(pve|duel|ch_.+)$/;
/** Progress notes that carry records / medals (skipped for an assisted run). */
const RECORD_NOTES = new Set(['challenge', 'challengeGold', 'waveClear']);
/** First line of the result panel of an assisted run. */
export const ASSISTED_LINE = '記録なし（リセット使用）';
/** A system that exists and is not a null proxy (Game replaces broken systems by proxies). */
export const live = (s) => (s && !s.__null ? s : null);

export class Mode {
  constructor(game, modes) {
    this.game = game;
    this.modes = modes;
    this.id = this.constructor.id || 'mode';
    this.opts = {};
    // ---- configuration (override in subclasses / constructors)
    this.label = '';             // Japanese name
    this.skyMood = 'day';        // sky mood applied on enter
    this.musicScene = 'explore'; // music scene applied on enter ('' = leave unchanged)
    this.freshWorld = true;      // reset the world on enter when the previous session changed it
    this.combo = false;          // "連鎖 ×N" float text for quick consecutive kills
    // scored = the mode writes records (試練 / 迎撃 / 決闘; class `static scored` overrides); assisted = the player used
    // 「リセット」 during this run: records, medals and wave notes are skipped and the result panel says 記録なし
    this.scored = typeof this.constructor.scored === 'boolean' ? this.constructor.scored : SCORED.test(this.id);
    this.assisted = false;
    // ---- runtime
    this.time = 0;               // game seconds since enter
    this.state = 'init';
    this.stateTime = 0;
    this.ended = false;          // finish() was called (result known); update() should idle
    this.result = null;
    this.pendingSpawns = 0;      // telegraphed spawns that have not appeared yet
    this.stats = { damageDealt: 0, damageTaken: 0, kills: 0, deaths: 0 };
    this._timers = [];
    this._offs = [];
    this._cd = null;
    this._panel = null;
    this._castBlocked = false;
    this._comboN = 0; this._comboT = -9;
  }

  // ================================================================== lifecycle (override)
  enter(opts) {}
  exit() {}
  update(dt) {}

  // ================================================================== hooks (override)
  /** An actor / remote player / the local player died. killer may be null (environment). */
  onKill(victim, killer, e) {}
  /** Default: an in-view banner naming the killer (VR players rarely look at the wrist HUD). Modes with their own death UI override it. */
  onPlayerDeath(killer, e) {
    const p = this.game.player;
    const who = killer && killer !== p ? (killer.boss?.name || killer.name || ENEMY_INFO[killer.type]?.name || '') : '';
    const respawn = this.allowsAutoRespawn() !== false ? 'まもなく復活' : '';
    this.banner('戦闘不能', [who ? `${who} に倒された` : '', respawn].filter(Boolean).join(' ・ '), 3);
  }
  /** Damage was applied to a combatant (source = attacking combatant or null). */
  onDamage(target, amount, source, e) {}
  /** The local player respawned during the mode (not the initial spawn). */
  onRespawn() {}
  /** Boss events: kind = 'start' | 'phase' | 'partDestroyed' | 'end'. */
  onBoss(kind, e) {}
  /** Where the player starts: { pos: Vector3, yaw }. */
  playerSpawn() { return this.modes.points().player; }
  /** Respawn point for a combatant (Player asks through modes.spawnPointFor). */
  spawnPointFor(combatant) { return this.modes.points().player.pos; }
  allowsAutoRespawn() { return true; }

  // ================================================================== state / timers
  setState(s) { this.state = s; this.stateTime = 0; }

  /** Run fn after `seconds` of game time (cancelled automatically when the mode exits). */
  after(seconds, fn) { const t = { t: seconds, fn, dead: false }; this._timers.push(t); return t; }
  cancel(timer) { if (timer) timer.dead = true; }
  /** Subscribe to a game event for the lifetime of the mode (unsubscribed automatically on exit). */
  listen(type, fn) { const off = this.game.events.on(type, fn); this._offs.push(off); return off; }

  /** Internal: called by Modes every unpaused frame before update(). */
  _tick(dt) {
    this.time += dt; this.stateTime += dt;
    const ui = this.game.ui;
    if (this._panel && !ui?.isMenuOpen?.()) { const p = this._panel; this._panel = null; try { ui?.showResult?.(p); } catch (e) { this.game.reportError('mode.panel', e); } }
    const timers = this._timers;
    for (let i = 0; i < timers.length; i++) {
      const t = timers[i];
      if (t.dead) continue;
      t.t -= dt;
      if (t.t <= 0) { t.dead = true; try { t.fn(); } catch (e) { this.game.reportError(`mode.timer ${this.id}`, e); } }
    }
    for (let i = timers.length - 1; i >= 0; i--) if (timers[i].dead) timers.splice(i, 1);
    this._tickCountdown(dt);
  }

  _dispose() {
    this._timers.length = 0; this._cd = null; this._panel = null;
    for (const off of this._offs) { try { off(); } catch (e) { /* ignore */ } }
    this._offs.length = 0;
    this.blockCasting(false);
  }

  // ================================================================== countdown / input
  /** 3-2-1 banners; casting is blocked meanwhile (head, hands and locomotion stay free). */
  countdown(seconds = 3, { go = 'はじめ！', sub = '', onDone = null, blockCast = true } = {}) {
    this._cd = { t: seconds, shown: Math.ceil(seconds) + 1, go, sub, onDone };
    if (blockCast) this.blockCasting(true);
  }
  get countingDown() { return !!this._cd; }

  _tickCountdown(dt) {
    const c = this._cd;
    if (!c) return;
    c.t -= dt;
    const n = Math.ceil(c.t);
    if (n > 0 && n !== c.shown) {
      c.shown = n;
      this.banner(String(n), c.sub, 0.95);
      this.sfx('ui_click', null, { volume: 0.9, pitch: 0.7 + 0.12 * Math.max(0, 3 - n) });
      this.haptic(0.25, 30);
    }
    if (c.t <= 0) {
      this._cd = null;
      this.blockCasting(false);
      if (c.go) this.banner(c.go, '', 1.2);
      this.sfx('wave_start', null, { volume: 0.8 });
      this.haptic(0.6, 80);
      if (c.onDone) c.onDone();
    }
  }

  /** Block / unblock the local player's casting (spells, weapons, tools). */
  blockCasting(b) {
    this._castBlocked = !!b;
    const c = this.game.spells?.localCaster;
    if (c && typeof c === 'object' && 'enabled' in c) c.enabled = !b;
  }

  // ================================================================== feedback wrappers (all null-safe)
  banner(title, sub = '', seconds = 2.5) { try { this.game.ui?.banner?.(title, sub, seconds); } catch (e) { /* ui optional */ } }
  toast(text, seconds = 2.5) { try { this.game.ui?.toast?.(text, seconds); } catch (e) { /* ui optional */ } }
  objective(text) { try { this.game.ui?.setObjective?.(text); } catch (e) { /* ui optional */ } }
  sfx(name, pos = null, opts) { try { return this.game.audio?.play?.(name, pos, opts); } catch (e) { return null; } }
  music(scene, opts) { try { this.game.music?.setScene?.(scene, opts); } catch (e) { /* music optional */ } }
  intensity(v) { try { this.game.music?.setIntensity?.(v < 0 ? 0 : v > 1 ? 1 : v); } catch (e) { /* music optional */ } }
  stinger(name) { try { this.game.music?.stinger?.(name); } catch (e) { /* music optional */ } }
  sky(mood, seconds = 3) { try { this.game.sky?.setMood?.(mood, seconds); } catch (e) { /* sky optional */ } }
  haptic(intensity, ms) { const h = this.game.rig?.hands; h?.left?.haptic?.(intensity, ms); h?.right?.haptic?.(intensity, ms); }
  slowMo(seconds = 1, scale = 0.25) { try { this.game.slowMo?.(seconds, scale); } catch (e) { /* optional */ } }
  note(name, data) {
    if (this.assisted && RECORD_NOTES.has(name)) return;
    try { this.game.progress?.note?.(name, data); } catch (e) { /* progress optional */ } }

  // ================================================================== actors
  /** Living actors of a team. */
  enemiesAlive(team = 'enemy', except = null) {
    const list = this.game.actors?.list;
    if (!Array.isArray(list)) return 0;
    let n = 0;
    for (let i = 0; i < list.length; i++) { const a = list[i]; if (a && a.alive && !a.isProp && a.team === team && a !== except) n++; }
    return n;
  }

  /** actors.spawn with type fallbacks (ENEMY_INFO[type].fallback chain). Returns the actor or null. */
  spawnActor(type, pos, opts = {}) {
    const actors = live(this.game.actors);
    if (!actors || typeof actors.spawn !== 'function') return null;
    this.modes.worldDirty = true;
    let t = type;
    for (let k = 0; k < 4 && t; k++) {
      let a = null;
      try { a = actors.spawn(t, pos, opts) || null; } catch (e) { this.game.reportError(`mode.spawn ${t}`, e); }
      if (a) return a;
      t = ENEMY_INFO[t]?.fallback || null;
    }
    return null;
  }

  /** Rune-circle telegraph now, the actor appears `delay` seconds later. opts.onSpawn(actor) is called then. */
  spawnTelegraphed(type, pos, opts = {}, delay = 2) {
    const g = this.game;
    const p = pos.clone();
    const terrain = g.terrain;
    if (terrain) p.y = terrain.heightAt(p.x, p.z);
    const info = ENEMY_INFO[type];
    const color = opts.elite ? (ELITE_INFO[opts.elite]?.color ?? 0xffc46d) : info?.boss ? 0xff3b4e : 0xff7a40;
    const radius = info?.boss ? 7 : type === 'brute' ? 2.4 : 1.5;
    _v.copy(p); _v.y += 0.08;
    try { g.vfx?.runeCircle?.(_v, UP, radius, delay + 0.5, color); } catch (e) { /* vfx optional */ }
    this.sfx('magic_generic', p, { volume: 0.35, pitch: info?.boss ? 0.4 : 0.7 });
    this.pendingSpawns++;
    const rec = { type, pos: p, actor: null, done: false };
    this.after(delay, () => {
      this.pendingSpawns--;
      rec.done = true;
      if (this.ended) return;                                      // the run is over: no enemy after the result
      const pl = g.player.position;
      const yaw = Math.atan2(-(pl.x - p.x), -(pl.z - p.z));        // face the player
      rec.actor = this.spawnActor(type, p, Object.assign({ team: 'enemy', yaw }, opts, { onSpawn: undefined }));
      if (opts.onSpawn) opts.onSpawn(rec.actor, rec);
    });
    return rec;
  }

  /** Kill every living team-'enemy' actor (the run is over; they must not harass the player behind the result panel). */
  dismissEnemies() {
    const list = this.game.actors?.list;
    if (!Array.isArray(list)) return;
    for (const a of list.slice()) if (a && a.alive && a.team === 'enemy') { try { a.damage(1e6, 'magic', null); } catch (e) { /* ignore */ } }
  }

  /**
   * Spawn a wave: entries [{type, elite, level, boss}] appear in groups around a few spawn points, each with a
   * rune telegraph `delay` seconds before (staggered so the wave visibly arrives). Returns the spawn records.
   */
  spawnWave(entries, { points = null, delay = 2, stagger = 0.3, spread = 3.5, team = 'enemy', extra = null, onSpawn = null } = {}) {
    const pts = points || this.pickSpawnPoints(Math.min(4, 2 + Math.floor(entries.length / 5)));
    const recs = [];
    if (!pts.length) return recs;
    for (let i = 0; i < entries.length; i++) {
      const e = entries[i];
      const base = pts[i % pts.length];
      const a = Math.random() * Math.PI * 2, r = e.boss ? 0 : (0.6 + Math.random() * 0.4) * spread * Math.min(1, 0.4 + entries.length / 10);
      _c.set(base.x + Math.cos(a) * r, base.y, base.z + Math.sin(a) * r);
      if (!this._validSpawn(_c)) _c.copy(base);
      const opts = Object.assign({ team, elite: e.elite || undefined, level: e.level ?? 1, onSpawn }, extra);
      recs.push(this.spawnTelegraphed(e.type, _c, opts, delay + i * stagger));
    }
    return recs;
  }

  /**
   * Pick `count` enemy spawn positions from worldgen.spawnPoints.pveEnemy: the ones nearest to the player, pulled in to
   * at most `max` metres (and never closer than `min`) so a wave reaches the fight quickly. Returns new Vector3s.
   */
  pickSpawnPoints(count = 3, { min = 16, max = 30 } = {}) {
    const g = this.game, pl = g.player.position;
    const src = this.modes.points().pveEnemy.slice().sort((a, b) => a.distanceToSquared(pl) - b.distanceToSquared(pl));
    const out = [];
    for (const s of src) {
      if (out.length >= count) break;
      const dx = s.x - pl.x, dz = s.z - pl.z;
      const d = Math.hypot(dx, dz) || 1;
      const want = Math.max(min, Math.min(max, d));
      let found = null;
      for (const turn of [0, 0.35, -0.35, 0.7, -0.7]) {
        const ang = Math.atan2(dz, dx) + turn;
        _c.set(pl.x + Math.cos(ang) * want, 0, pl.z + Math.sin(ang) * want);
        if (this._validSpawn(_c)) { found = _c.clone(); break; }
      }
      if (!found && d >= min) found = s.clone();
      if (found && !out.some((o) => o.distanceToSquared(found) < 36)) out.push(found);
    }
    if (!out.length && src.length) out.push(src[0].clone());
    return out;
  }

  /** Inside the map, on dry ground and not inside a structure. Sets pos.y to the ground height. */
  _validSpawn(pos) {
    const g = this.game, t = g.terrain;
    if (!t) return true;
    if (Math.abs(pos.x) > 58 || Math.abs(pos.z) > 58 || !t.inside(pos.x, pos.z) || t.isWater(pos.x, pos.z)) return false;
    pos.y = t.heightAt(pos.x, pos.z);
    let blocked = false;
    const pieces = live(g.pieces);
    if (pieces && typeof pieces.forEachInSphere === 'function') {
      _v.set(pos.x, pos.y + 1, pos.z);
      try { pieces.forEachInSphere(_v, 1.7, (p) => { if (p && p.static) blocked = true; }); } catch (e) { /* ignore */ }
    }
    return !blocked;
  }

  /** The candidate (Vector3 or {pos}) farthest from every living hostile of the player. */
  safestPoint(candidates) {
    const g = this.game;
    let best = null, bestD = -1;
    for (const c of candidates) {
      const p = c && c.pos ? c.pos : c;
      if (!p) continue;
      let d = 1e9;
      for (const o of g.combatants()) { if (o === g.player || !g.isHostile(o, g.player)) continue; d = Math.min(d, o.position.distanceToSquared(p)); }
      if (d > bestD) { bestD = d; best = p; }
    }
    return best;
  }

  // ================================================================== results
  /**
   * Mark the mode as finished and emit 'mode:end' { mode, result }. result.outcome: 'victory' | 'defeat' | 'end' | 'quit'.
   * The mode keeps ticking (timers) so a result panel can follow after a beat.
   */
  finish(result = {}) {
    if (this.ended) return;
    this.ended = true;
    this.result = result;
    this._cd = null;
    this.blockCasting(false);
    this.game.events.emit('mode:end', { mode: this, result });
  }

  /** Result / choice panel (ui.showResult). Shown on the next tick so it survives the UI closing the previous panel. */
  showPanel({ title, subtitle = '', lines = [], buttons = null } = {}) {
    const m = this.modes;
    if (this.assisted && this.scored) lines = [ASSISTED_LINE, ...lines];
    this._panel = {
      title, subtitle, lines,
      buttons: buttons || [
        { label: 'もう一度', action: () => m.restart() },
        { label: 'モード選択に戻る', action: () => m.start('title') },
      ],
    };
  }

  // ================================================================== internal event entry points
  _kill(victim, killer, e) {
    const g = this.game, p = g.player;
    if (victim === p) { this.stats.deaths++; this.onPlayerDeath(killer, e); }
    else if (killer === p || (killer && killer.team === p.team)) {
      this.stats.kills++;
      if (this.combo && !this.ended) {
        const now = g.time.now;
        this._comboN = now - this._comboT < 2 ? this._comboN + 1 : 1;
        this._comboT = now;
        if (this._comboN >= 2) {
          const c = victim.center || victim.position;
          if (c) { _v.copy(c); _v.y += 1.2; try { g.vfx?.floatText?.(_v, `連鎖 ×${this._comboN}`, '#ffd27a', 0.42); } catch (err) { /* vfx optional */ } }
          this.sfx('pickup', null, { volume: 0.5, pitch: Math.min(2, 0.9 + this._comboN * 0.12) });
        }
      }
    }
    this.onKill(victim, killer, e);
  }

  _damage(target, amount, source, e) {
    const p = this.game.player;
    if (target === p) this.stats.damageTaken += amount;
    else if (source === p || (source && source.team === p.team)) this.stats.damageDealt += amount;
    this.onDamage(target, amount, source, e);
  }
}
