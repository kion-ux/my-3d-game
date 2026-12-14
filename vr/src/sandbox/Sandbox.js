// SANDBOX system (game.sandbox, design sandbox.md 2.2): the spawn registry, placed-thing bookkeeping (batches with
// undo / remove / clear), caps, the placer (pointing with a ghost) and a minimal battle control.
// SandboxMode switches the tools on (enable); placeAt works in any mode (presets, tests, legacy ui.spawn).
//
//   sandbox.registry                     SpawnRegistry (registry.js): categories(), list(cat, sub), get(id), register(entry)
//   sandbox.enabled / enable(on)         tools on (offline only; false while a network session is active)
//   sandbox.arm(entryId, opts) -> bool   start placing with a ghost (placer.js); disarm(); armRemove() 「指して消す」
//   sandbox.placeAt(entryId, pos, yaw, opts) -> batchId | 0   immediate placement (formations spawn 4 units / frame)
//   sandbox.things                       Thing[] { batch, entry, kind: 'actor' | 'structure' | 'pieces' | 'pickup' | 'other', ref, pos, yaw, opts }
//   sandbox.undo() -> bool   removeBatch(id) -> n   removePointed(origin, dir) -> 'actor' | 'batch' | 'structure' | 'piece' | null
//   sandbox.clear(what) -> n             'enemies' | 'allies' | 'actors' | 'objects' | 'debris' | 'pickups' | 'all'
//   sandbox.battle ('setup' | 'countdown' | 'live')   startBattle(countdown)   freezeAll(on)   spectate(on)   holdUntilStart
//   sandbox.budget() -> { actors, actorsMax, fighters, fightersMax, bosses, bossesMax, things, thingsMax, statics,
//                         staticsFree, hullsFree, pickups, pickupsMax, worldActorsFree }
//   sandbox.canPlace(entry, n) -> { n (units that fit), reason (Japanese, '' when all fit) }
//   sandbox.counts() -> { [entryId]: alive units }     sandbox.tier 'quest' | 'desktop' (caps)
// Events: 'sandbox:placed' { batch, entry, n }  'sandbox:removed' { batch, n }  'sandbox:enabled' { on }
import * as THREE from 'three';
import { SpawnRegistry } from './registry.js';
import { mirrorAll } from './content/core.js';
import { SBX, capsFor } from './tune.js';
import { formationOffsets } from './formation.js';
import { Placer } from './placer.js';
import { raycast, Q } from '../magic/kit.js';
import { BLUEPRINTS } from '../world/blueprints/index.js';
import { RIVALS } from '../actors/rivals.js';
import { makeRng } from '../core/math.js';
import { S } from '../ui/strings.js';
// SB5 / SB6 content (toys, explosives, pick-ups, human fighters)
import { registerToys } from './content/toys.js';
import { Explosives, registerExplosives } from './content/explosives.js';
import { Pickups, registerRacks } from './pickups.js';
import { Fighters } from './fighters.js';
import { Tameshigiri } from './tameshigiri.js';   // SB10 試し斬り
// SB7 battle control + presets 編成
import { PresetStore, capture as capturePreset, validate as validatePreset, toWorld, wantsSpectate, summary as presetSummary } from './presets.js';
import { registerBuiltinPresets } from './content/presets.js';
import { makeSandboxApi, disableSandboxMod } from './modapi.js';   // SB15 mod surface

const T = S.sbx;
const live = (s) => (s && !s.__null ? s : null);
const _off = new Float32Array(SBX.maxCount * 2);
const _p = new THREE.Vector3();

export class Sandbox {
  constructor(game) {
    this.game = game;
    this.registry = new SpawnRegistry();
    this.placer = new Placer(game, this);
    this.things = [];
    this.batches = new Map();     // id -> { id, entry, label, things: Thing[], n }
    this._order = [];             // batch ids, oldest first (<= SBX.maxBatches)
    this._nextBatch = 1;
    this._queue = [];             // pending formation units { batch, entry, x, y, z, yaw, opts }
    this._rr = 0;                 // liveness round robin
    this._on = false;
    this.battle = 'setup';
    this.holdUntilStart = false;
    this._cdT = 0;
    this.spectating = false;
    this.tier = game.qualityName === 'high' ? 'desktop' : 'quest';
    this._bpCost = Object.create(null);   // blueprint id -> pieces counted at its first real spawn
    this._ctx = { game, sandbox: this, team: 'enemy', batch: 0, say: (t) => this.say(t) };
    this.pickups = new Pickups(game, this);          // SB5: pedestals / racks (pickups.js)
    this.explosives = new Explosives(game, this);    // SB5: powder kegs / blast stones (content/explosives.js)
    this.fighters = new Fighters(game, this);        // SB6: human fighter kits (fighters.js + actors/rivalScripts.js)
    this.tame = new Tameshigiri(game, this);         // SB10: 試し斬り targets / judge / board / dojo (tameshigiri.js)
    this.stats = { ms: 0, placed: 0, removed: 0 };
    // SB7: presets (localStorage 'mf.sbx.presets.v1') + battle state (winner banner of red / blue fights)
    let store = null;
    try { store = typeof localStorage !== 'undefined' ? localStorage : null; } catch (e) { store = null; }
    this.presets = new PresetStore(store, this.registry);
    registerBuiltinPresets(this.presets);
    this._presetVer = -1;
    this._rb = { red: 0, blue: 0, seenRed: false, seenBlue: false, t: 0 };
    this._cdShown = -1;
    this.lastWinner = null;
  }

  init(scene) {
    const g = this.game;
    this.placer.init(scene);
    try { this.pickups.init(scene); this.explosives.init(); } catch (e) { g.reportError('sandbox.things init', e); }
    try { this.tame.init(scene); } catch (e) { g.reportError('sandbox.tame init', e); }
    this.sync();
    const ev = g.events;
    ev?.on?.('mode:end', () => { this._forget(); this.spectate(false); });   // SB7: 観戦 never outlives the mode
    // late registrations (mods, arsenal expansion) show up the next time the book syncs; a world rebuild kills structures
    ev?.on?.('world:built', () => this._prune(true));
    ev?.on?.('world:reset', () => this._prune(true));
  }

  /** Re-mirror actor types / blueprints / arsenal / rivals (idempotent; the book calls it when it opens). */
  sync() {
    try { this.registry.syncFromGame(this.game, mirrorAll, { blueprints: BLUEPRINTS, rivals: RIVALS, rng: makeRng(7) }); }
    catch (e) { this.game.reportError('sandbox.sync', e); }
    try { registerToys(this.registry); registerExplosives(this.registry); registerRacks(this.registry); this.fighters.registerAll(); }
    catch (e) { this.game.reportError('sandbox.sync things', e); }
    try { this.tame.registerEntries(this.registry); } catch (e) { this.game.reportError('sandbox.sync tame', e); }
    try { this._syncPresetEntries(); } catch (e) { this.game.reportError('sandbox.sync presets', e); }   // SB7
    return this.registry.version;
  }

  // ==================================================================== enable
  get enabled() { return this._on && !this._online(); }
  enable(on) {
    on = !!on;
    if (on === this._on) return;
    this._on = on;
    if (on) {
      this._forget(); this.battle = 'setup'; this.sync();
      // 開戦まで待機 default from settings.sbxHold ('auto' = ON in the arena) right away, not only when the book opens
      const hs = this.game.settings?.sbxHold || 'auto';
      this.holdUntilStart = hs === 'on' || (hs === 'auto' && live(this.game.worldgen)?.layout === 'arena');
      this._holdMode = this.game.modes?.current || null;
    }
    else { this.placer.disarm(true); this.spectate(false); }
    this.game.events?.emit?.('sandbox:enabled', { on });
  }

  _online() {
    const g = this.game, n = live(g.net);
    if (g.modes?.current?.id === 'online') return true;
    return !!(n && n.state && n.state !== 'offline' && n.state !== 'idle');
  }

  say(text, seconds = 2) { try { this.game.ui?.toast?.(text, seconds); } catch (e) { /* ui optional */ } }

  // ==================================================================== placing
  arm(entryId, opts = {}) {
    const e = this.registry.get(entryId);
    if (!e) return false;
    if (!this.enabled) { if (this._online()) this.say(T.offline); return false; }
    return this.placer.arm(e, this.registry.cleanOpts(e, opts), opts.side);
  }
  disarm() { this.placer.disarm(); }
  armRemove(side) { if (!this.enabled) return false; return this.placer.armRemove(side); }
  get armed() { return this.placer.state !== 'idle'; }

  /**
   * Place `count` units of an entry around pos (formation, facing yaw). Units that cannot stand there (water,
   * outside the map) are skipped; caps limit the count (refusal toast). Returns the batch id or 0.
   * opts.quiet: no toasts. opts.now: spawn every unit in this call (default: 4 now, the rest over the next frames).
   */
  placeAt(entryId, pos, yaw = 0, opts = {}) {
    const g = this.game, entry = typeof entryId === 'string' ? this.registry.get(entryId) : entryId;
    if (!entry || !pos) return 0;
    if (entry.available && !entry.available(g)) return 0;
    const o = this.registry.cleanOpts(entry, opts);
    const quiet = !!opts.quiet;
    const want = o.count;
    const cap0 = this.canPlace(entry, want), cap = { n: cap0.n, reason: cap0.reason };
    if (cap.n <= 0) { if (!quiet) this._refuse(cap.reason); return 0; }
    const mask = Number.isInteger(opts.mask) ? opts.mask : -1;     // placer: bit i = unit i passed the ghost checks
    // unit positions (the ghost uses the same function: what you see is what you get)
    const t = live(g.terrain);
    const heading = this.headingOf(entry, yaw);
    const n = formationOffsets(want, o.formation, this.spacingOf(entry), heading, _off);
    const units = [];
    for (let i = 0; i < n && units.length < cap.n; i++) {
      if (!((mask >> i) & 1)) continue;
      const x = pos.x + _off[2 * i], z = pos.z + _off[2 * i + 1];
      let y = pos.y;
      if (t && i > 0) {
        if (!t.inside(x, z) || (t.isWater(x, z) && !entry.place.water)) continue;
        y = this.groundY(entry, x, z, pos.y);
      }
      units.push({ x, y, z });
    }
    if (!units.length) { if (!quiet) this._refuse(T.badPlace); return 0; }
    const id = this._nextBatch++;
    const batch = { id, entry, label: units.length > 1 ? `${entry.name} x${units.length}` : entry.name, things: [], n: 0, opts: o };
    this.batches.set(id, batch);
    this._order.push(id);
    while (this._order.length > SBX.maxBatches) this.batches.delete(this._order.shift());
    const nowN = opts.now ? units.length : opts.defer ? 0 : Math.min(units.length, SBX.unitsPerFrame);   // defer: presets queue every unit
    for (let i = 0; i < units.length; i++) {
      const u = units[i];
      if (i < nowN) this._spawnUnit(batch, entry, u.x, u.y, u.z, yaw, o);
      else this._queue.push({ batch, entry, x: u.x, y: u.y, z: u.z, yaw, opts: o });
    }
    if (live(g.modes)) g.modes.worldDirty = true;
    this.stats.placed += units.length;
    if (!quiet) {
      g.vfx?.ring?.(units[0].x === pos.x ? pos : _p.set(units[0].x, units[0].y, units[0].z), null, { color: 0x9adfff, radius: Math.min(6, this.spacingOf(entry) * (units.length > 1 ? 1.6 : 0.8)), life: 0.5 });
      if (cap.reason && units.length < want) this.say(T.refused(cap.reason), 2.2);
      else if (units.length < want) this.say(T.placedPart(want, units.length), 2);
    }
    g.events?.emit?.('sandbox:placed', { batch: id, entry, n: units.length });
    return id;
  }

  /** World ground height for an entry at (x, z) (flyers hover entry.place.height above it). */
  groundY(entry, x, z, fallback = 0) {
    const t = live(this.game.terrain);
    const y = t ? t.heightAt(x, z) : fallback;
    return entry.place.snap === 'air' ? y + (entry.place.height || 1.5) : y;
  }

  /** Spacing between formation units: footprint diameter + 0.6 m. */
  spacingOf(entry) {
    const f = entry.footprint;
    return (f.shape === 'box' ? Math.max(f.sx || 1, f.sz || 1) : 2 * (f.r || 0.5)) + 0.6;
  }

  /** Facing heading (atan2 of the facing vector: 0 = +Z) from an entry yaw, and back. */
  headingOf(entry, yaw) { return entry.place.front === '+z' ? yaw : yaw + Math.PI; }
  yawOf(entry, heading) { return entry.place.front === '+z' ? heading : heading - Math.PI; }

  _spawnUnit(batch, entry, x, y, z, yaw, o) {
    const g = this.game, ctx = this._ctx;
    if (!this.batches.has(batch.id)) return;       // undone before its queued units appeared
    ctx.team = o.team; ctx.batch = batch.id;
    _p.set(x, y, z);
    let ref = null;
    const t0 = performance.now();
    try { ref = entry.spawn(ctx, _p, yaw, o); } catch (e) { g.reportError(`sandbox.spawn ${entry.id}`, e); ref = null; }
    this.stats.ms = performance.now() - t0;
    if (!ref) return;
    const list = Array.isArray(ref) ? ref : [ref];
    for (const r of list) {
      if (!r) continue;
      const kind = this._kindOf(r);
      const th = { batch: batch.id, entry, kind, ref: r, pos: new THREE.Vector3(x, y, z), yaw, opts: o, dead: false };
      if (kind === 'actor') {
        r.sbx = batch.id;
        r.aiPaused = !o.ai || (this.battle === 'setup' && this.holdUntilStart);
      } else if (kind === 'structure') {
        r.sbx = batch.id;
        if (entry.blueprint && r.count > 0) this._bpCost[entry.blueprint] = r.count;
      }
      this.things.push(th);
      batch.things.push(th);
      batch.n++;
    }
  }

  _kindOf(r) {
    if (r.kind === 'actor') return 'actor';
    if (r.pieces instanceof Set && typeof r.id === 'number') return 'structure';
    if (r.kind === 'pickup') return 'pickup';
    if (r.kind === 'piece') return 'pieces';
    return 'other';
  }

  // ==================================================================== caps
  get caps() { return capsFor(this.tier); }

  /**
   * How many units of an entry fit now, and the Japanese reason when not all. Returns a REUSED object
   * { n, reason } (the placer calls this every frame: no allocation; copy what you keep).
   */
  canPlace(entry, n = 1) {
    const caps = this.caps, c = entry.cost || {}, b = this._count(), out = this._capOut || (this._capOut = { n: 0, reason: '' });
    this._fit = n; this._why = '';
    this._lim(c.actors || 0, caps.actors - b.actors, 'actors', caps.actors);
    this._lim(c.fighters || 0, caps.fighters - b.fighters, 'fighters', caps.fighters);
    this._lim(c.bosses || 0, caps.bosses - b.bosses, 'bosses', caps.bosses);
    this._lim(c.pickups || 0, caps.pickups - b.pickups, 'pickups', caps.pickups);
    this._lim(c.targets || 0, caps.targets - b.targets, 'targets', caps.targets);
    this._lim(1, caps.things - this.things.length, 'things', caps.things);
    const A = live(this.game.actors);
    if (c.actors && A && typeof A.budget === 'function') this._lim(c.actors, A.maxActors - A.list.length - SBX.actorReserve, 'world', 0);
    const pieces = entry.blueprint ? (this._bpCost[entry.blueprint] ?? c.pieces ?? SBX.blueprintCostGuess) : (c.pieces || 0);
    if (pieces > 0) {
      const P = live(this.game.pieces);
      if (P && P.renderer) {
        const free = Math.min(P.staticFree - SBX.staticReserve, SBX.maxPiecesPerPlacement * Math.max(1, n));
        this._lim(pieces, free, 'pieces', 0);
        if (P.hullFree - SBX.hullReserve <= 0) this._lim(1, 0, 'pieces', 0);
      }
    }
    out.n = Math.max(0, this._fit);
    out.reason = this._fit < n ? this._reasonText(this._why, this._whyN) : '';
    return out;
  }

  _lim(k, left, why, cap) {
    if (k <= 0) return;
    const m = Math.max(0, Math.floor(left / k));
    if (m < this._fit) { this._fit = m; this._why = why; this._whyN = cap; }
  }

  /** Cached refusal texts (no string building per frame). */
  _reasonText(why, cap) {
    const key = why;
    const cache = this._reasons || (this._reasons = Object.create(null));
    const slot = cache[key] || (cache[key] = { cap: -1, text: '' });
    if (slot.cap !== cap) {
      slot.cap = cap;
      slot.text = why === 'actors' ? T.capActors(cap) : why === 'fighters' ? T.capFighters(cap) : why === 'bosses' ? T.capBosses(cap)
        : why === 'pickups' ? T.capPickups(cap) : why === 'targets' ? T.capTargets(cap) : why === 'things' ? T.capThings(cap)
          : why === 'world' ? T.capWorld : why === 'pieces' ? T.capPieces : T.badPlace;
    }
    return slot.text;
  }

  _count() {
    const out = this._cnt || (this._cnt = { actors: 0, fighters: 0, bosses: 0, pickups: 0, targets: 0 });
    out.actors = out.fighters = out.bosses = out.pickups = out.targets = 0;
    for (const th of this.things) {
      if (!this._alive(th)) continue;
      const c = th.entry.cost;
      if (th.kind === 'actor') { out.actors++; if (c.fighters) out.fighters++; if (c.bosses) out.bosses++; }
      if (c.pickups) out.pickups++;
      if (c.targets) out.targets++;
    }
    for (let i = 0; i < this._queue.length; i++) {      // units of a formation that have not appeared yet
      const c = this._queue[i].entry.cost;
      if (c.actors) { out.actors++; if (c.fighters) out.fighters++; if (c.bosses) out.bosses++; }
      if (c.pickups) out.pickups++;
      if (c.targets) out.targets++;
    }
    return out;
  }

  budget() {
    const caps = this.caps, b = this._count(), P = live(this.game.pieces), A = live(this.game.actors);
    return {
      actors: b.actors, actorsMax: caps.actors, fighters: b.fighters, fightersMax: caps.fighters, bosses: b.bosses, bossesMax: caps.bosses,
      pickups: b.pickups, pickupsMax: caps.pickups, targets: b.targets, targetsMax: caps.targets,
      things: this.things.length, thingsMax: caps.things, batches: this.batches.size,
      statics: P ? P.list.length - P.dyn.length : 0, staticsFree: P?.renderer ? P.staticFree : 0, hullsFree: P?.renderer ? P.hullFree : 0,
      worldActorsFree: A?.budget ? A.budget().free : 0,
    };
  }

  /** Alive units per entry id (book cards show them). */
  counts() {
    const out = {};
    for (const th of this.things) if (this._alive(th)) out[th.entry.id] = (out[th.entry.id] || 0) + 1;
    return out;
  }

  _refuse(reason) {
    this.say(T.refused(reason || T.badPlace), 2.2);
    try { this.game.audio?.play?.('ui_error', null, { volume: 0.6 }); } catch (e) { /* optional */ }
  }

  // ==================================================================== liveness / removal
  _alive(th) {
    if (th.dead) return false;
    const r = th.ref;
    switch (th.kind) {
      case 'actor': return r.alive && !r.removed;
      case 'structure': return this.game.pieces?.structures?.has?.(r) && r.pieces.size > 0;
      case 'pieces': return !!r.alive;
      case 'pickup': return r.alive !== false && !r.removed;
      default: return r.alive !== false;
    }
  }

  /** Drop dead things (a few per frame; all with full = true). */
  _prune(full = false) {
    const th = this.things;
    if (!th.length) return;
    let k = full ? th.length : Math.min(SBX.livenessPerFrame, th.length);
    while (k-- > 0 && th.length) {
      if (this._rr >= th.length) this._rr = 0;
      const t = th[this._rr];
      if (!this._alive(t)) this._drop(t, this._rr);
      else this._rr++;
    }
  }

  _drop(t, i = this.things.indexOf(t)) {
    t.dead = true;
    if (i >= 0) { const last = this.things.pop(); if (last !== t) this.things[i] = last; }
    const b = this.batches.get(t.batch);
    if (b) { const j = b.things.indexOf(t); if (j >= 0) b.things.splice(j, 1); }
  }

  _removeThing(t) {
    const g = this.game, r = t.ref;
    if (t.dead) return false;
    let ok = this._alive(t);
    try {
      if (t.entry.remove) t.entry.remove(this._ctx, r);
      else if (t.kind === 'actor') {
        const A = live(g.actors);
        if (A?.remove) A.remove(r); else if (r.alive) r.life = 0.01;    // fallback: crumbles next frame
      } else if (t.kind === 'structure') {
        live(g.pieces)?.removeStructure?.(r);
        const wg = live(g.worldgen);
        if (wg && r.wg && Array.isArray(wg.extras)) { const j = wg.extras.indexOf(r.wg); if (j >= 0) wg.extras.splice(j, 1); }
      } else if (t.kind === 'pieces') live(g.pieces)?.remove?.(r);
      else if (t.kind === 'pickup') this.pickups?.remove?.(r);
    } catch (e) { g.reportError(`sandbox.remove ${t.entry.id}`, e); ok = false; }
    this._drop(t);
    return ok;
  }

  /** Remove every thing of a batch. Returns how many were alive. */
  removeBatch(id) {
    const b = this.batches.get(id);
    if (!b) return 0;
    let n = 0;
    for (const t of b.things.slice()) if (this._removeThing(t)) n++;
    this.batches.delete(id);
    const j = this._order.indexOf(id);
    if (j >= 0) this._order.splice(j, 1);
    for (let i = this._queue.length - 1; i >= 0; i--) if (this._queue[i].batch.id === id) this._queue.splice(i, 1);
    this.stats.removed += n;
    this.game.events?.emit?.('sandbox:removed', { batch: id, n });
    return n;
  }

  /** Remove the newest batch that still has something alive (or units waiting to appear). */
  undo(quiet = false) {
    for (let i = this._order.length - 1; i >= 0; i--) {
      const id = this._order[i], b = this.batches.get(id);
      if (!b) { this._order.splice(i, 1); continue; }
      const pending = this._queue.some((q) => q.batch === b);
      if (!pending && !b.things.some((t) => this._alive(t))) { this.batches.delete(id); this._order.splice(i, 1); continue; }
      const label = b.label;
      this.removeBatch(id);
      if (!quiet) this.say(T.undone(label), 1.8);
      return true;
    }
    if (!quiet) this.say(T.nothingToUndo, 1.5);
    return false;
  }

  /** True when a structure id belongs to a live sandbox batch (worldgen.resetWorld keeps those unless opts.spawned). */
  ownsStructure(id) {
    for (const t of this.things) {
      if (t.dead) continue;
      if (t.kind === 'structure' && t.ref.id === id) return true;
      if (t.kind === 'pieces' && t.ref.structure && t.ref.structure.id === id) return true;
      if (t.ref && t.ref.kind === 'tameTarget' && t.ref.ownsStructure(id)) return true;   // SB10 targets
      if (t.ref && t.ref.st && t.ref.st.id === id) return true;                             // pick-up pedestals / toy groups (ref.st): 建物だけ keeps them
    }
    for (const t of this.tame.targets) if (t.ownsStructure(id)) return true;               // SB10 dojo targets
    return false;
  }

  /** The thing an actor / structure / piece belongs to (or null). */
  thingOf(ref) {
    for (const t of this.things) if (t.ref === ref) return t;
    return null;
  }

  /**
   * Remove what the ray points at (60 m): a sandbox actor (or any non-player actor), the batch a sandbox structure
   * belongs to, a world structure (restorable by reset), or a loose piece.
   */
  removePointed(origin, dir, quiet = false) {
    const g = this.game;
    const hit = raycast(g, origin, dir, SBX.removeRange, Q.solid, g.player);
    const o = hit?.owner;
    if (!o) { if (!quiet) this.say(T.nothingPointed, 1.4); return null; }
    const c = o.combatant || (o.kind === 'actor' ? o : null);
    if (c && (c.kind === 'player' || c.isRemote)) { if (!quiet) this.say(T.nothingPointed, 1.4); return null; }
    if (c && c.kind === 'actor') {
      if (c.isProp && c.host) return this._removeActor(c.host, quiet);
      return this._removeActor(c, quiet);
    }
    if (o.kind === 'piece') {
      const p = o, s = p.structure;
      if (s) {
        const t = this.thingOf(s);
        if (t) { const label = t.entry.name; this._removeThing(t); if (!quiet) this.say(T.removed(label), 1.5); return 'batch'; }
        live(g.pieces)?.removeStructure?.(s);
        if (live(g.modes)) g.modes.worldDirty = true;
        if (!quiet) this.say(T.removedWorld, 2.4);
        return 'structure';
      }
      const t = this.thingOf(p);
      if (t) this._removeThing(t); else live(g.pieces)?.remove?.(p);
      return 'piece';
    }
    if (!quiet) this.say(T.nothingPointed, 1.4);
    return null;
  }

  _removeActor(a, quiet) {
    const t = this.thingOf(a);
    if (t) this._removeThing(t);
    else if (a.remote || a.isRemote) return null;
    else live(this.game.actors)?.remove?.(a);
    if (!quiet) this.say(T.removed(a.name || ''), 1.4);
    return 'actor';
  }

  /** Clear a group. Returns the number removed (toast with the count unless quiet). */
  clear(what = 'all', quiet = false) {
    const g = this.game, A = live(g.actors);
    let n = 0;
    const isEnemyActor = (a) => a.alive && !a.isProp && a.team !== 'player' && a.team !== 'dummy' && !a.puppet && !(a.summoner && a.summoner === g.player);
    if (what === 'enemies' || what === 'actors' || what === 'all') {
      for (const t of this.things.slice()) if (t.kind === 'actor' && t.ref.team !== 'player' && this._removeThing(t)) n++;
      if (A) for (const a of A.list.slice()) if (isEnemyActor(a) && A.remove(a)) n++;
    }
    if (what === 'allies' || what === 'actors' || what === 'all') {
      for (const t of this.things.slice()) if (t.kind === 'actor' && (what !== 'allies' || t.ref.team === 'player') && this._removeThing(t)) n++;
    }
    if (what === 'objects' || what === 'all') {
      for (const t of this.things.slice()) if ((t.kind === 'structure' || t.kind === 'pieces' || t.kind === 'other') && this._removeThing(t)) n++;
    }
    if (what === 'pickups' || what === 'all') {
      for (const t of this.things.slice()) if (t.kind === 'pickup' && this._removeThing(t)) n++;
    }
    if (what === 'debris' || what === 'all') {
      n += live(g.pieces)?.clearDebris?.() || 0;
      try { const gore = live(g.gore); if (gore?.clear) gore.clear('pieces'); else live(g.sever)?.clear?.(); } catch (e) { g.reportError('sandbox.clear flesh', e); }   // flesh pieces
    }
    if (what === 'all') { this._queue.length = 0; this.batches.clear(); this._order.length = 0; }
    this._prune(true);
    if (!quiet) {
      const msg = what === 'enemies' ? T.clearedActors(n) : what === 'allies' ? T.clearedAllies(n) : T.cleared(T.clearWhat[what] || what, n);
      this.say(msg, 1.8);
    }
    return n;
  }

  _forget() {
    this.placer.disarm(true);
    this.things.length = 0; this.batches.clear(); this._order.length = 0; this._queue.length = 0;
    this.battle = 'setup'; this._cdT = 0;
  }

  // ==================================================================== battle (SB7)
  _actorThings(fn) { for (const t of this.things) if (t.kind === 'actor' && this._alive(t)) fn(t.ref, t); }

  /**
   * 開戦: 3-2-1 banners on game time (the menu pauses it), then every sandbox actor whose AI option is on wakes up
   * (aiPaused = false) and battle = 'live'. countdown 0 starts at once.
   */
  startBattle(countdown = 3) {
    this.battle = 'countdown';
    this._cdT = Math.max(0, countdown);
    this._cdShown = -1;
    this._rb.seenRed = this._rb.seenBlue = false;
    this.lastWinner = null;
    this._actorThings((a) => { a.aiPaused = true; });     // everybody waits for 「はじめ！」 (the countdown is real)
    if (this._cdT <= 0) this._goLive();
  }

  _goLive() {
    const g = this.game;
    if (this._frozeAll) this.freezeAll(false);               // AI停止 also froze actors the sandbox did not place
    this.battle = 'live';
    this._actorThings((a, t) => { a.aiPaused = t.opts.ai === false; });
    try { g.ui?.banner?.(T.battleStart, '', 1.2); } catch (e) { this.say(T.battleStart, 1.4); }
    try { g.music?.setIntensity?.(0.6); } catch (e) { /* optional */ }
    this._rb.t = 0;
    g.events?.emit?.('sandbox:battle', { state: 'live' });
  }

  /** AI停止 / AI再開 for every non-player actor (the world keeps running). */
  freezeAll(on) {
    const A = live(this.game.actors);
    if (A) for (const a of A.list) if (a.alive && !a.isProp && !a.puppet && !(a.summoner && a.summoner === this.game.player)) a.aiPaused = !!on;
    this._frozeAll = !!on;
    if (on) this.battle = 'setup';
    else if (this.battle === 'setup') this.battle = 'live';
    return !!on;
  }

  spectate(on) {
    const p = this.game.player;
    this.spectating = !!on;
    if (p) p.noTarget = !!on;
    return this.spectating;
  }

  /** Red / blue survivors (sandbox actors only); the winner banner when one side is wiped out. Every 0.25 s. */
  _checkWinner(dt) {
    const rb = this._rb;
    rb.t -= dt;
    if (rb.t > 0) return;
    rb.t = 0.25;
    let red = 0, blue = 0;
    for (const t of this.things) {
      if (t.kind !== 'actor' || !this._alive(t)) continue;
      const tm = t.ref.team;
      if (tm === 'red') red++; else if (tm === 'blue') blue++;
    }
    rb.red = red; rb.blue = blue;
    if (red) rb.seenRed = true;
    if (blue) rb.seenBlue = true;
    if (!rb.seenRed || !rb.seenBlue || (red && blue)) return;
    const win = red ? 'red' : blue ? 'blue' : 'draw';
    this.lastWinner = win;
    // the fight is over only when no other placed enemy is still fighting (a three-way battle goes on)
    let others = 0;
    for (const t of this.things) if (t.kind === 'actor' && this._alive(t) && t.ref.team === 'enemy' && t.opts.ai !== false) others++;
    if (!others) this.battle = 'setup';
    rb.seenRed = rb.seenBlue = false;
    const g = this.game;
    try { g.ui?.banner?.(T.winner[win], T.winnerSub, 2.5); } catch (e) { this.say(T.winner[win], 2.5); }
    try { g.music?.stinger?.('victory'); g.music?.setIntensity?.(0.3); } catch (e) { /* optional */ }
    g.events?.emit?.('sandbox:battle', { state: 'over', winner: win });
  }

  // ==================================================================== presets (SB7)
  /**
   * Anchor of preset positions: the arena floor centre with yaw 0 on the arena layout, else the player's feet with
   * the player's facing snapped to 15 degrees (a preset opens in front of the player on any map).
   */
  presetAnchor(out = new THREE.Vector3()) {
    const g = this.game, wg = live(g.worldgen);
    if (wg && wg.layout === 'arena') {
      const c = wg.anchors?.center || g.modes?.points?.()?.arena;
      if (c) { out.set(c.x, c.y ?? 0, c.z); return 0; }
    }
    const p = g.player?.position;
    if (p) out.set(p.x, p.y, p.z); else out.set(0, 0, 0);
    const yaw = g.rig?.headYaw ?? 0;
    return Math.round(yaw / SBX.faceSnap) * SBX.faceSnap;
  }

  /** A preset from the things placed now (positions relative to presetAnchor). */
  capturePreset(name = '') {
    const a = new THREE.Vector3(), yaw = this.presetAnchor(a);
    return capturePreset(this.things, a, yaw, {
      name, alive: (t) => this._alive(t) && t.entry.source !== 'actor-world', spectate: this.spectating, hold: this.holdUntilStart,
      map: live(this.game.worldgen)?.layout || null,
    });
  }

  /** Save the current placement as a new user preset (「いまの配置を保存」). Returns the preset or null. */
  savePreset(name = null, quiet = false) {
    const p = this.capturePreset();
    if (!p.items.length) { if (!quiet) this.say(T.presetEmpty, 1.8); return null; }
    if (this.presets.full) { if (!quiet) this.say(T.presetFull, 2); return null; }
    const v = this.presets.save(name || this.presets.nextName(), p);
    this._syncPresetEntries();
    if (v && !quiet) this.say(T.presetSaved(v.name, p.items.length), 1.8);
    return v;
  }

  /** 「上書き」: replace a user preset with the current placement. */
  overwritePreset(id, quiet = false) {
    const p = this.capturePreset();
    if (!p.items.length) { if (!quiet) this.say(T.presetEmpty, 1.8); return null; }
    const v = this.presets.overwrite(id, p);
    this._syncPresetEntries();
    if (v && !quiet) this.say(T.presetSaved(v.name, p.items.length), 1.8);
    return v;
  }

  deletePreset(id) { const ok = this.presets.delete(id); this._syncPresetEntries(); return ok; }

  /**
   * Load a preset: clear('all'), then queue every unit (4 per frame) with battle = 'setup'. Items marked tier
   * 'desktop' are skipped on the Quest tier. Returns { placed, skipped, refused, scaled } (units) or null.
   */
  loadPreset(id, opts = {}) {
    const g = this.game;
    const raw = typeof id === 'string' ? this.presets.get(id) : id;
    const p = raw && validatePreset(raw, this.registry);
    if (!p) { if (!opts.quiet) this.say(T.presetMissing, 1.8); return null; }
    this.clear('all', true);
    this.battle = 'setup';
    this.holdUntilStart = p.hold !== false;
    this._holdMode = g.modes?.current || null;          // the book's 開戦まで待機 default must not undo this
    const a = new THREE.Vector3(), ayaw = opts.anchorYaw ?? this.presetAnchor(a);
    if (opts.anchor) a.copy(opts.anchor);
    const t = live(g.terrain), w = { x: 0, z: 0, yaw: 0 };
    const res = { placed: 0, skipped: p.skipped || 0, refused: 0, scaled: 0, name: p.name };
    for (const it of p.items) {
      if (it.tier === 'desktop' && this.tier !== 'desktop') { res.scaled += it.n; continue; }
      const e = this.registry.get(it.e);
      if (!e) { res.skipped += it.n; continue; }
      toWorld(it, a, ayaw, w);
      if (t && (!t.inside(w.x, w.z) || (t.isWater(w.x, w.z) && !e.place.water))) { res.refused += it.n; continue; }
      _p.set(w.x, this.groundY(e, w.x, w.z, a.y), w.z);
      const b = this.placeAt(e, _p, w.yaw, { count: it.n, formation: it.f, team: it.t, ai: !!it.ai, hp: it.hp, level: it.lv, elite: it.el || false, par: it.par || {}, quiet: true, defer: true });
      let n = 0;
      if (b) { const bt = this.batches.get(b); n = bt ? bt.things.length : 0; for (const q of this._queue) if (q.batch.id === b) n++; }
      res.placed += n; res.refused += Math.max(0, it.n - n);
    }
    this.spectate(wantsSpectate(p));
    if (!opts.quiet) {
      let msg = T.presetLoaded(p.name, res.placed);
      if (res.refused) msg += `・${T.presetRefused(res.refused)}`;
      if (res.skipped) msg += `・${T.presetSkipped(res.skipped)}`;
      if (res.scaled) msg += `・${T.presetScaled}`;
      this.say(msg, 3);
    }
    g.events?.emit?.('sandbox:preset', { id: p.id, result: res });
    return res;
  }

  // ==================================================================== mods (SB15, modapi.js)
  /** The namespaced sandbox API of a mod (cached): registerEntry / Kit / Target / Preset / Category / Sub / Layout / Actor. */
  modApi(modId) { return makeSandboxApi(this.game, modId); }
  /** Remove everything a mod registered here and its live things. */
  disableMod(modId) { return disableSandboxMod(this.game, modId); }

  /** Mirror the presets into the registry as cards of category 'preset' (sub builtin / user). */
  _syncPresetEntries() {
    const st = this.presets, reg = this.registry;
    if (this._presetVer === st.version && reg.list('preset').length) return;
    this._presetVer = st.version;
    if (!reg._cats?.has?.('preset')) return;
    const nameOf = (eid) => reg.get(eid)?.name || null;
    for (const e of reg.list('preset').slice()) if (!st.get(e.preset)) reg.unregister(e.id);
    for (const p of st.list()) {
      const id = p.builtin ? p.id : `user:preset.${p.id}`;
      reg.tryRegister({
        id, cat: 'preset', sub: p.builtin ? 'builtin' : 'user', name: p.name, glyph: p.glyph || (p.builtin ? '編' : '自'),
        desc: (p.desc || presetSummary(p, nameOf)).slice(0, 60), source: 'custom', preset: p.id, override: true,
        footprint: { shape: 'disc', r: 1, h: 1 }, uses: [], spawn: () => null,
      });
    }
  }

  /** Open the spawn book (screen 'sbx_book' once it exists; until then the pause menu's sandbox tools). */
  openBook() {
    const ui = live(this.game.ui);
    if (!ui || !this.enabled) return false;
    if (this.placer.state === 'locked') this.placer.state = 'armed';
    if (!ui.isMenuOpen()) ui.open('sbx_book', { modal: true, pause: true });
    if (!ui.isMenuOpen()) { ui.showPause(); ui.open('sandbox'); }
    return ui.isMenuOpen();
  }

  /** Desktop L: 開戦 when frozen / in setup, AI停止 while live. */
  toggleBattle() {
    if (this.battle === 'live' || this.battle === 'countdown') { this.freezeAll(true); this.battle = 'setup'; this.say(T.frozenAll, 1.4); return 'setup'; }
    this.battle = 'setup';
    this.startBattle(3);       // wakes everybody (and what AI停止 froze) at 「はじめ！」
    return 'countdown';
  }

  // ==================================================================== frame
  /** Runs right after ui.update (before gameplay reads the hands): placer input first, then queued units. */
  update(dt) {
    const g = this.game;
    this.placer.update(dt);
    if (g.time.paused) return;
    this.pickups.update(dt);
    this.explosives.update(g.time.dt);
    this.fighters.update(g.time.dt);
    this.tame.update(g.time.dt);
    if (this._queue.length) {
      const k = Math.min(SBX.unitsPerFrame, this._queue.length);
      for (let i = 0; i < k; i++) { const q = this._queue.shift(); this._spawnUnit(q.batch, q.entry, q.x, q.y, q.z, q.yaw, q.opts); }
    }
    if (this.battle === 'countdown') {
      this._cdT -= g.time.dt;
      const n = Math.ceil(this._cdT);
      if (n > 0 && n !== this._cdShown) { this._cdShown = n; try { g.ui?.banner?.(String(n), T.countdownSub, 0.95); } catch (e) { /* optional */ } }
      if (this._cdT <= 0) this._goLive();
    } else if (this.battle === 'live') this._checkWinner(g.time.dt);
    this._prune(false);
  }
}
