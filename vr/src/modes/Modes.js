// Game modes system (CONTRACTS §12): registry, transitions, shared match HUD, event routing.
//
// HOW TO ADD A MODE (no edits to this file needed):
//   1. `class MyMode extends Mode { static id = 'mymode'; enter(opts) {...} update(dt) {...} exit() {...} }`
//      (base class + helpers: src/modes/Mode.js — countdown(), after(), spawnWave() with rune telegraphs,
//      pickSpawnPoints(), enemiesAlive(), finish(result), showPanel({title, lines, buttons}), banner/toast/objective/
//      music/intensity/stinger/sky/slowMo wrappers; hooks onKill / onPlayerDeath / onDamage / onRespawn / onBoss;
//      overrides playerSpawn() / spawnPointFor(c) / allowsAutoRespawn(); config fields label, skyMood, musicScene,
//      freshWorld, combo). PveMode is written to be subclassed (planFor(n), totalWaves, onWaveCleared).
//   2. Register it: create src/modes/registerExtra.js exporting `default function (modes, game) { modes.register('mymode', MyMode); }`
//      (also accepted: named exports `registerExtra` / `register`). It is loaded lazily and null-safely from init().
//      Any code can also call `game.modes.register(id, ModeClass)` at runtime.
//   3. Start it: `game.modes.start('mymode', opts)`.
//
// Public API: start(id, opts) → mode, current, update(dt), allowsAutoRespawn(), spawnPointFor(c)   (contract)
//   additions: register(id, Class), has(id), ids(), restart(), points() (normalised spawn data), resetWorld(),
//   teleportPlayer(pos, yaw, respawn), hud (ModeHud), rivals (duel ladder), record(key)/setRecord(key, v), worldDirty.
//
// Transition (start): previous mode exit() + 'mode:end' → telekinesis.releaseAll, actors.clear, projectiles.clear,
// worldFX.clear, vfx.clear, particles.clear, fire.clear, HUD/objective reset, time scale 1 → world reset when the next
// mode wants a fresh world and the world was touched → sky mood, music scene → player flags + respawn at the mode's
// spawn → enter(opts) → 'mode:start'.
// Pause: the UI pauses game time while the pause menu / arsenal is open in offline modes (never online); a paused game
// does not call modes.update, so mode timers, countdowns and waves freeze with it.
import * as THREE from 'three';
import { Mode, live } from './Mode.js';
import { ModeHud } from './ModeHud.js';
import { TitleMode, SandboxMode } from './TitleSandbox.js';
import { PveMode } from './PveMode.js';
import { DuelMode } from './DuelMode.js';
import { OnlineMode } from './OnlineMode.js';
import { FALLBACK_RIVALS, ladderFromModule } from './waves.js';

// Optional modules owned by other engineers. import.meta.glob yields {} while a file does not exist.
let EXTRA = {}, RIVALS = {};
try { EXTRA = import.meta.glob('./registerExtra.js'); } catch (e) { EXTRA = {}; }
try { RIVALS = import.meta.glob('../actors/rivals.js'); } catch (e) { RIVALS = {}; }

const _m = new THREE.Matrix4();
const _mi = new THREE.Matrix4();
const _q = new THREE.Quaternion();
const isVec = (p) => !!p && typeof p === 'object' && typeof p.x === 'number' && typeof p.z === 'number';
/** Maps a mode may start on (mode class `static maps` overrides; '*' = every registered layout). Others: village only. */
export const MODE_MAPS = { sandbox: '*' };

export class Modes {
  constructor(game) {
    this.game = game;
    this.current = null;
    this.registry = new Map();
    this.hud = new ModeHud(game);
    this.worldDirty = false;        // something changed the world since the last reset
    this.rivals = FALLBACK_RIVALS;
    this.lastStart = null;
    this._memo = {};                // records fallback while game.progress is a stub
    this._points = null;
    for (const C of [TitleMode, SandboxMode, PveMode, DuelMode, OnlineMode]) this.register(C.id, C);
  }

  async init(scene) {
    const g = this.game, ev = g.events;
    try { this.hud.init(scene); } catch (e) { g.reportError('modes.hud', e); }
    // ---- event routing to the current mode (payloads are normalised: actors may use victim/killer names)
    ev.on('kill', (e) => {
      const m = this.current, victim = e?.target || e?.victim;
      if (!m || !victim) return;
      this.worldDirty = true;
      m._kill(victim, this._credit(e?.source || e?.killer || null), e);
    });
    ev.on('damage', (e) => {
      const m = this.current, target = e?.target || e?.victim;
      if (!m || !target || !(e.amount > 0)) return;
      // overkill does not count: clamp to the health the target actually lost
      let amount = e.amount;
      if (typeof target.hp === 'number' && target.hp < 0) amount += target.hp;
      if (typeof target.maxHp === 'number' && amount > target.maxHp) amount = target.maxHp;
      if (!(amount > 0)) return;
      m._damage(target, amount, this._credit(e.source || e.owner || e.attacker || e.killer || null), e);
    });
    ev.on('player:respawn', () => { const m = this.current; if (m && !m.ended && !this._starting) m.onRespawn(); });
    ev.on('world:built', () => { this._points = null; });          // spawn points are cached per world (net peers rebuild with the host seed)
    const dirty = () => { this.worldDirty = true; };
    ev.on('spell:cast', dirty); ev.on('explosion', dirty); ev.on('piece:break', dirty);
    for (const kind of ['start', 'phase', 'partDestroyed', 'end']) ev.on(`boss:${kind}`, (e) => this._onBoss(kind, e));
    // ---- optional content
    for (const k in RIVALS) {
      try { const list = ladderFromModule(await RIVALS[k]()); if (list) this.rivals = list; } catch (e) { g.reportError('modes.rivals', e); }
    }
    for (const k in EXTRA) {
      try {
        const mod = await EXTRA[k]();
        const fn = mod.default || mod.registerExtra || mod.register;
        if (typeof fn === 'function') fn(this, g);
      } catch (e) { g.reportError('modes.registerExtra', e); }
    }
  }

  // ================================================================== registry
  register(id, ModeClass) { if (id && typeof ModeClass === 'function') this.registry.set(id, ModeClass); return this; }
  has(id) { return this.registry.has(id); }
  ids() { return [...this.registry.keys()]; }

  // ================================================================== contract API
  start(id, opts = {}) {
    const g = this.game;
    let Cls = this.registry.get(id);
    if (!Cls) { try { g.ui?.toast?.(`「${id}」は準備中です`, 2.5); } catch (e) { /* ui optional */ } id = 'title'; Cls = this.registry.get('title'); }
    const prev = this.current;
    this._starting = true;
    try {
      if (prev) this._leave(prev);
      const mode = new Cls(g, this);
      mode.id = id;
      mode.opts = opts || {};
      this.lastStart = { id, opts: mode.opts };
      this._prepare(mode, prev);
      this.current = mode;
      try { mode.enter(mode.opts); } catch (e) { g.reportError(`mode.enter ${id}`, e); }
    } finally { this._starting = false; }
    try { this.hud.fadeIn(); } catch (e) { /* cosmetic */ }   // XR: hide the reset frame + teleport behind a short blackout
    g.events.emit('mode:start', { mode: this.current });
    return this.current;
  }

  /** Start the current mode again with the same options. */
  restart(extra = null) {
    const l = this.lastStart;
    return l ? this.start(l.id, extra ? Object.assign({}, l.opts, extra) : l.opts) : this.start('title');
  }

  update(dt) {
    const m = this.current;
    if (!m) return;
    // props moved only with the grip emit no event: a telekinesis hold also means the world needs a reset
    if (!this.worldDirty) { const h = live(this.game.telekinesis)?.holds; if (Array.isArray(h) && h.length > 0) this.worldDirty = true; }
    m._tick(dt);
    if (this.current === m) m.update(dt);
    this.hud.update(dt);
  }

  allowsAutoRespawn() { const m = this.current; return m ? m.allowsAutoRespawn() !== false : true; }
  spawnPointFor(c) { const m = this.current; return (m && m.spawnPointFor(c)) || null; }

  // ================================================================== transitions
  _leave(prev) {
    const g = this.game;
    try { prev.exit(); } catch (e) { g.reportError(`mode.exit ${prev.id}`, e); }
    prev._dispose();
    if (!prev.ended) { prev.ended = true; prev.result = prev.result || { outcome: 'quit' }; g.events.emit('mode:end', { mode: prev, result: prev.result }); }
  }

  _prepare(mode, prev) {
    const g = this.game, p = g.player;
    const safe = (fn) => { try { fn(); } catch (e) { g.reportError('modes.cleanup', e); } };
    g.time.scale = 1;
    if (g._slow) g._slow.t = 0;                         // cancel a running slow motion
    safe(() => g.telekinesis?.releaseAll?.());
    safe(() => g.actors?.clear?.());
    safe(() => g.projectiles?.clear?.());
    safe(() => g.worldFX?.clear?.());
    safe(() => g.vfx?.clear?.());
    safe(() => g.particles?.clear?.());
    safe(() => g.fire?.clear?.());
    this.hud.reset();
    // a result / setup panel of the previous mode must not survive into the next one
    safe(() => { const ui = live(g.ui); if (ui && Array.isArray(ui.stack) && ui.stack.length && ui.stack[ui.stack.length - 1].id === 'result') ui.hideMenu(); });
    safe(() => g.ui?.setObjective?.(''));
    // map (world layout, sandbox design 2.1.1): rebuild behind the veil when the mode wants another map than the built one
    const wg = live(g.worldgen), map = this.mapFor(mode);
    if (wg && typeof wg.setLayout === 'function' && wg.builtLayout && (wg.setLayout(map) || wg.builtLayout !== wg.layout)) {
      const t0 = performance.now();
      try { if (typeof wg._build === 'function') wg._build(wg.seed); else wg.build(wg.seed); } catch (e) { g.reportError('modes.map', e); }
      this.worldDirty = false;
      this.lastResetMs = performance.now() - t0;
      if (mode.id === 'sandbox' && g.settings && g.settings.sandboxMap !== wg.layout) { g.settings.sandboxMap = wg.layout; safe(() => g.saveSettings?.()); }
    } else if (mode.freshWorld && this.worldDirty) this.resetWorld();
    this._points = null;
    safe(() => g.sky?.setMood?.(mode.skyMood, prev ? 2 : 0));
    if (mode.musicScene) safe(() => g.music?.setScene?.(mode.musicScene, { fade: 1.5 }));
    safe(() => g.music?.setIntensity?.(0));
    p.invulnerable = false; p.infiniteMana = false; p.ult = 0; p.kills = 0; p.deaths = 0;
    let sp = null;
    try { sp = mode.playerSpawn(); } catch (e) { g.reportError(`mode.playerSpawn ${mode.id}`, e); }
    if (!sp || !isVec(sp.pos)) sp = this.points().player;
    p.spawnPoint.copy(sp.pos); p.spawnYaw = sp.yaw || 0;
    this.teleportPlayer(sp.pos, sp.yaw || 0, true);
  }

  /**
   * Teleport (or respawn = full heal + status reset) the player and keep rig.head / hands consistent in the same frame,
   * so banners and panels opened right after it are placed in front of the player's new position.
   */
  teleportPlayer(pos, yaw, respawn = false) {
    const g = this.game, rig = g.rig, p = g.player;
    rig.dolly.updateMatrixWorld(true);
    // Player.teleport keeps the head above the capsule using rig.head, which is only refreshed at the top of a frame:
    // bring it up to date first (it is stale at boot and after another teleport in the same frame).
    if (!rig.isXR) rig.camera.getWorldPosition(rig.head);
    _mi.copy(rig.dolly.matrixWorld).invert();
    if (respawn) p.respawn(pos, yaw); else p.teleport(pos, yaw);
    p.velocity.set(0, 0, 0);
    rig.dolly.updateMatrixWorld(true);
    _m.multiplyMatrices(rig.dolly.matrixWorld, _mi);     // old world → new world
    _q.setFromRotationMatrix(_m);
    rig.head.applyMatrix4(_m);
    rig.headQuat.premultiply(_q);
    rig.headForward.set(0, 0, -1).applyQuaternion(rig.headQuat);
    rig.headYaw = Math.atan2(-rig.headForward.x, -rig.headForward.z);
    for (const side of ['left', 'right']) {
      const h = rig.hands[side];
      h.pos.applyMatrix4(_m); h.aimPos.applyMatrix4(_m);
      h.quat.premultiply(_q); h.aimQuat.premultiply(_q); h.aimDir.applyQuaternion(_q);
      h.resetHistory();
    }
    p.center.set(p.position.x, p.position.y + p.height * 0.62, p.position.z);
    this.hud.snap();
  }

  /**
   * The map (world layout id) a mode starts on: the title and online play always use the village; otherwise
   * opts.map, the debug URL parameter ?map=, the last sandbox map (settings.sandboxMap), the mode class's static `map`,
   * 'village' - limited to the mode's allowed maps (static `maps` of the class or MODE_MAPS; '*' = every registered one).
   */
  mapFor(mode) {
    const g = this.game, wg = live(g.worldgen);
    const has = (id) => !!wg && typeof id === 'string' && (typeof wg.hasLayout !== 'function' || wg.hasLayout(id));
    if (!mode || mode.id === 'title' || mode.id === 'online' || live(g.net)?.active) return 'village';
    const C = mode.constructor, allowed = C.maps || MODE_MAPS[mode.id] || (C.map ? [C.map] : ['village']);
    const ok = (id) => has(id) && (allowed === '*' || allowed.includes(id));
    const url = g.params?.get?.('map');
    for (const id of [mode.opts?.map, url, mode.id === 'sandbox' ? g.settings?.sandboxMap : null, C.map]) if (ok(id)) return id;
    if (url && has(url)) return url;                       // debug: ?map= applies to any offline mode
    return allowed === '*' ? 'village' : allowed[0] || 'village';
  }

  /** Restore the pristine world (structures, terrain, fire, water, grass). */
  resetWorld() {
    const g = this.game, wg = live(g.worldgen);
    const t0 = performance.now();
    try {
      if (wg && typeof wg.reset === 'function' && (typeof wg.rebuildNear === 'function' || wg.titleView)) wg.reset();
      else {
        // worldgen is still a stub: restore what exists
        if (wg && typeof wg.reset === 'function') wg.reset();
        live(g.pieces)?.clearAll?.();
        g.terrain?.restore?.();
        live(g.fire)?.clear?.();
        live(g.water)?.clear?.();
        const gr = live(g.grass);
        if (gr) { if (typeof gr.rebuild === 'function') gr.rebuild(); }
      }
    } catch (e) { g.reportError('modes.resetWorld', e); }
    this.worldDirty = false;
    this._points = null;
    this.lastResetMs = performance.now() - t0;
  }

  // ================================================================== spawn data
  /**
   * Normalised spawn data from worldgen (with terrain-based fallbacks while worldgen is a stub):
   * { player:{pos,yaw}, duel:[{pos,yaw},{pos,yaw}], pveEnemy:[Vector3…], online:[{pos,yaw}…], arena:Vector3, title:{pos,yaw} }
   */
  points() {
    if (this._points) return this._points;
    const g = this.game, t = g.terrain, wg = live(g.worldgen);
    const sp = wg && wg.spawnPoints && typeof wg.spawnPoints === 'object' && !Array.isArray(wg.spawnPoints) ? wg.spawnPoints : {};
    const ground = (x, z) => new THREE.Vector3(x, t ? t.heightAt(x, z) : 0, z);
    const dry = (x, z) => {            // nudge fallback points out of the water toward the centre
      for (let k = 0; k < 8 && t && t.isWater(x, z); k++) { x *= 0.85; z *= 0.85; }
      return ground(x, z);
    };
    const toSpawn = (p, fallback) => {
      if (isVec(p)) return { pos: new THREE.Vector3(p.x, p.y ?? 0, p.z), yaw: typeof p.yaw === 'number' ? p.yaw : null };
      if (p && isVec(p.pos)) return { pos: new THREE.Vector3(p.pos.x, p.pos.y ?? 0, p.pos.z), yaw: typeof p.yaw === 'number' ? p.yaw : null };
      return fallback;
    };
    const list = (arr, fb) => { const out = Array.isArray(arr) ? arr.map((p) => toSpawn(p, null)).filter(Boolean) : []; return out.length ? out : fb; };
    const facing = (from, to) => Math.atan2(-(to.x - from.x), -(to.z - from.z));
    const arena = isVec(wg?.arenaCenter) ? new THREE.Vector3(wg.arenaCenter.x, wg.arenaCenter.y ?? 0, wg.arenaCenter.z) : ground(0, 0);
    const player = toSpawn(sp.player, { pos: dry(arena.x, arena.z + 8), yaw: null });
    if (player.yaw === null) player.yaw = facing(player.pos, arena);
    const duel = list(sp.duel, [{ pos: dry(arena.x - 10, arena.z), yaw: null }, { pos: dry(arena.x + 10, arena.z), yaw: null }]);
    if (duel.length < 2) duel.push({ pos: dry(arena.x + 10, arena.z), yaw: null });
    duel[0].yaw = duel[0].yaw ?? facing(duel[0].pos, duel[1].pos);
    duel[1].yaw = duel[1].yaw ?? facing(duel[1].pos, duel[0].pos);
    const ring = (n, r) => { const out = []; for (let i = 0; i < n; i++) { const a = (i / n) * Math.PI * 2 + 0.4; out.push({ pos: dry(arena.x + Math.cos(a) * r, arena.z + Math.sin(a) * r), yaw: null }); } return out; };
    const pveEnemy = list(sp.pveEnemy, ring(8, 40)).map((s) => s.pos);
    const online = list(sp.online, ring(8, 24));
    for (const o of online) o.yaw = o.yaw ?? facing(o.pos, arena);
    const tv = wg?.titleView;
    const title = tv && (isVec(tv.pos) || isVec(tv)) ? toSpawn(tv, player) : { pos: player.pos.clone(), yaw: player.yaw };
    if (title.yaw === null) title.yaw = facing(title.pos, arena);
    this._points = { player, duel, pveEnemy, online, arena, title };
    return this._points;
  }

  // ================================================================== records (progress with in-memory fallback)
  record(key) {
    const r = live(this.game.progress)?.records;
    const v = r && typeof r === 'object' ? r[key] : undefined;
    return typeof v === 'number' ? v : (this._memo[key] ?? null);
  }
  /** @returns true when it is a new best. */
  setRecord(key, value, higherIsBetter = true) {
    if (this.current && this.current.assisted) return false;   // a run that used 「リセット」 records nothing (記録なし)
    const old = this._memo[key];
    const better = old === undefined || (higherIsBetter ? value > old : value < old);
    if (better) this._memo[key] = value;
    const pr = live(this.game.progress);
    if (pr && typeof pr.setRecord === 'function') { try { return !!pr.setRecord(key, value, higherIsBetter); } catch (e) { this.game.reportError('progress.setRecord', e); } }
    return better;
  }

  // ================================================================== internals
  /** Credit kills / damage of summons and thrown objects to their owner. */
  _credit(c) {
    if (!c) return null;
    if (c.summoner && typeof c.summoner === 'object') return c.summoner;
    if (c.thrower && typeof c.thrower === 'object') return c.thrower;
    return c;
  }

  _onBoss(kind, e) {
    const g = this.game, m = this.current;
    let actor = e?.actor || e?.boss || e?.target || null;
    if (actor && typeof actor.damage !== 'function') actor = e?.actor || null;       // e.boss may be the data object
    if (!actor) { const list = g.actors?.list; if (Array.isArray(list)) actor = list.find((a) => a && a.alive && a.boss) || null; }
    try {
      if (kind === 'start' && actor) { this.hud.setBoss(actor); }
      else if (kind === 'phase') {
        const phase = e?.phase ?? actor?.boss?.phase ?? 2;
        g.ui?.banner?.(`第${phase}形態`, actor?.boss?.name || actor?.name || '', 2.6);
        g.music?.setScene?.('boss', { phase, fade: 1 });
      } else if (kind === 'partDestroyed') {
        const name = e?.part?.name || e?.name || (typeof e?.part === 'string' ? e.part : '');
        g.ui?.toast?.(name ? `${name} を破壊！` : '部位を破壊！', 2.2);
        g.slowMo?.(0.8, 0.3);
      } else if (kind === 'end') {
        if (!actor || this.hud.bossActor === actor || !this.hud.bossActor?.alive) this.hud.setBoss(null);
      }
    } catch (err) { g.reportError('modes.boss', err); }
    if (m && !m.ended) { try { m.onBoss(kind, e, actor); } catch (err) { g.reportError(`mode.onBoss ${m.id}`, err); } }
  }
}

export { Mode };
