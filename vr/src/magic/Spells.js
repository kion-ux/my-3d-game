// =====================================================================================================
// MAGIA FRACTA — equipment registry + casters (spells, weapons, items, tools). game.spells
// =====================================================================================================
// REGISTRY
//   spells.register(def) -> def          add / replace an entry (src/arsenal/<kind>/*.js -> arsenal/index.js)
//   spells.registerAll(defs[])           spells.defs: Map id -> def        spells.list: all entries, ordered
//   spells.byKind(kind) -> def[]         spells.byCategory(cat) -> def[]   (cached, rebuilt on register)
//   spells.fusions: Map id -> fusion def (kind 'fusion', not in list)  spells.findFusion(rightId, leftId)
//   spells.favorites = { left: [8 ids], right: [8 ids] }   (persisted by the UI in settings.favorites;
//                      spells.saveFavorites() persists it from code)
//   spells.localCaster (the player's SpellCaster)  .setSpell(side, id) equips ANY registered id
//   spells.createCaster(combatant, {hands:{left,right}}, {local?, fusion?}) -> SpellCaster (AI / bots;
//                      drive it with VirtualHand from SpellCaster.js) ; spells.removeCaster(caster)
//   spells.remoteCast(owner, payload)    replay a network cast (net agent calls it); see AUTHORITY
//   spells.getModel(id) / spells.modelInstance(id)   cached procedural held model of a def
//   spells.fx (MagicFX: glows / ribbons / blades / wards / blocks, 1 draw call each), spells.effects
//   (bolt, marker, streak, delayedBlast, add(entity)), spells.wards, spells.stats()
//   events: 'spell:cast' (payload) 'spell:equip' {caster, owner, side, spellId} 'spell:fizzle' {.., reason}
//           'ward:block' 'ward:parry' {ward, owner, projectile, point}
//
// DEF  { id, kind:'spell'|'weapon'|'item'|'tool', category, name (ja), glyph (1 kanji), color (css),
//        cost (mana; per SECOND for costMode 'channel'), cooldown (s), ult?, rarity 1..5, description (ja),
//        twoHanded? (other hand's trigger is ignored; that locked hand shows nothing of its own entry, no crystal
//                   and no model; a bow's string hand gets the 'draw' finger pose),
//        offhandModel? (twoHanded only: a purely visual second instance of the model in the locked hand; hooks and
//                   hit tests run for the main hand only),
//        costMode?: 'press' (default: cost + cooldown are paid when the trigger is pressed)
//                 | 'cast'   (only affordability is checked on press; YOU call ctx.commit() when it fires)
//                 | 'channel'(cost/s drained while held; 25 % of cost needed to start; cooldown on release)
//        aimsGround? (amplify fusion passes a ground point as payload.origin), hidden? (not in list) }
// HOOKS (all optional, `this` = def). ctx = HandCtx (SpellCaster.js), persistent per hand:
//   equip(ctx)        def selected on a hand (ctx.state was reset to {})
//   unequip(ctx)      before another def replaces it (clean up models/entities you own)
//   press(ctx)        trigger pressed (after cooldown / ult / mana checks)
//   hold(ctx, dt)     every frame while held (ctx.t = seconds held)
//   release(ctx)      trigger released, or cancelled (ctx.cancelled === true: do NOT fire)
//   cancel(ctx)       optional: called instead of release on cancel (death, menu, telekinesis, swap)
//   update(ctx, dt)   every frame while equipped (pressed or not; melee weapons live here)
//   execute(ctx, payload)  THE EFFECT. Call it through ctx.cast(origin, dir, power, extra): it runs locally,
//                     emits 'spell:cast' and is broadcast; remote machines run the same execute with
//                     ctx.authority=false. Keep execute deterministic from the payload.
//   model(THREE, def) -> Object3D   procedural held model (built once, cloned per hand). HandView attaches it
//                     to hand.root (grip space: -Z forward, +Y up, metres) and hides the default crystal.
//                     Optional def.modelOffset {pos:[x,y,z], rot:[x,y,z], yaw?} (hold-frame presets AIM_HOLD /
//                     NECK_HOLD / ORB_HOLD in src/arsenal/lib/models.js; yaw is baked into the geometry by makeModel;
//                     pos.x / rot.y / rot.z are mirrored for the left hand), mirrorLeft? (also mirror the geometry on
//                     the left hand), handle? (false: no 'grip' finger pose), desktopPitch? (rad, flat-mode tilt of
//                     the model; the fist follows via arms.setGripPitch). gripPose / gripPoint / gripDir (arsenal
//                     lib core.js) take and return points in this model frame.
//   remote(owner, payload, ctx)  custom network replay (default: execute, or the kit replay).
// CTX  game, spells, caster, owner (Combatant), side 'right'|'left'|'both'(fusion), hand, otherHand
//   (HandLike: pos quat aimPos aimDir vel speed buttons haptic pastPosition), def, state (scratch; set
//   state.charge 0..1 to drive the crystal glow / HUD), t, active, cancelled, starved, authority, local,
//   payload; methods: commit(cost?) -> bool (spend mana [def.cost] / consume ult / start cooldown),
//   drain(amount) -> bool (mana only), fizzle(reason) (feedback + ends cycle), finish() (end cycle now),
//   cast(origin, dir, power=1, extra=null) -> payload, haptic(i, ms), sound(name, pos?, opts) -> handle,
//   origin(out, fwd=0.12) (hand + aim*fwd), aim(out, assistDeg=6, range=60) (aim with aim assist), kit.
// AUTHORITY  ctx.authority === false => network replay: visuals + physics only, damage ONLY to the local
//   player. Every kit helper and Projectiles honour it (kit.hurt / explode / shockAs / area / cone / beam).
// KIT (src/magic/kit.js — all take ctx; called outside execute they auto-broadcast a replay):
//   shootProjectile(ctx, {type='custom', speed=24, origin?, dir?, assist=6, range=80, spread(deg), inherit,
//                    forward=0.15, ...projectile options}) -> projectile
//   beam(ctx, {origin?, dir?, range=40, assist=6, damage=20, dmgType='shock', chain=0, chainRadius=7,
//         chainFalloff=0.7, color, width=0.05, life=0.16, branches=2, skyFlash=0, impulse=0, worldShock=true,
//         sound, volume, onHit(res)}) -> {point, target, distance, ward, normal}
//   cone(ctx, {origin?, dir?, range=8, angle=30 (half, deg), samples=3, cold, heat, wet, impulse, up=0.15, pull,
//         damage, dmgType, status:{frozen|frozenAdd+frozenMax|burn|wet|shock}, particles, particleCount, color}) -> n
//   area(ctx, point, {radius=3, damage=20, dmgType, force=8, fire, cold, shock, crater, vfx='magic', delay=0,
//         telegraph=true, color, sound})
//   meleeBlade(ctx, {tipOffset=0.08, length=0.9, axis=(0,0,-1) local, minSpeed=3, damage=25, dmgType='cut',
//         cut=false, impulse=6, radius=0.08, perTarget=0.45, cutRate=0.25, color, trail=true, hitSound}) -> hits
//         (call from update/hold every frame; swept, speed-scaled damage; cut:true slices pieces)
//   aimGround(ctx, maxDist=40, includeStatic=false) -> Vector3 (REUSED) | null   aimDir / assistDir / originOf
//   raycast(game, origin, dir, maxDist, mask=Q.world, excludeOwner) ; lineOfSight ; sweepCombatant
//   hurt(ctx, target, amount, type, point, dir) ; explode(ctx, pos, worldFX.explode opts) ; chain(...)
//   cutWorld(game, plane, center, radius, {owner, pushApart, trenchDepth, trenchWidth}) (no combatants)
//   combatantsCopy(game) ; aimPointOf(c, out) ; colorOf(css) ; Q (query masks) ; sanitize(opts)
// CUSTOM PROJECTILES  projectiles.spawn('custom', pos, vel, owner, opts) — opts documented at the top of
//   Projectiles.js: radius size style(orb|shard|arrow|bolt|disc|rock) color haloColor emissive gravity drag
//   homing bounce pierce life maxDist trail{color,width,core} light damage dmgType explode{radius,damage,
//   force,fire,cold,shock,crater,vfx} onHit(p,hit)->'continue' sound hitSound particles{type,rate,size,color}
//   stick spin status{frozen,burn,wet,shock} power mode(0 void|1 hot|2 crystal|3 plain) heat debris well data.
// =====================================================================================================
import * as THREE from 'three';
import * as kit from './kit.js';
import { MagicFX } from './MagicFX.js';
import { Effects } from './effects.js';
import { SpellCaster, VirtualHand, HandCtx } from './SpellCaster.js';
import { HandView } from './HandView.js';
import { CORE_SPELLS, FUSIONS, voidWell, wardHit } from './spells/index.js';
import { colorOf } from './spells/common.js';

export { SpellCaster, VirtualHand, kit };

const KINDS = ['spell', 'weapon', 'item', 'tool'];
const FAV_N = 8;
const DEFAULT_FAV = {
  right: ['fireball', 'lightning', 'rift', 'frost', 'gravity', 'earth', 'meteor', 'gust'],
  left: ['ward', 'gust', 'earth', 'frost', 'summon', 'lightning', 'gravity', 'fireball'],
};
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _m = new THREE.Vector3(), _p = new THREE.Vector3();
const _c1 = new THREE.Color(), _c2 = new THREE.Color();

/** Hand stand-in for remote replays when the remote combatant exposes no hands. */
class ReplayHand {
  constructor(side) {
    this.side = side; this.connected = true;
    this.pos = new THREE.Vector3(); this.quat = new THREE.Quaternion(); this.aimPos = this.pos; this.aimDir = new THREE.Vector3(0, 0, -1);
    this.aimQuat = this.quat; this.vel = new THREE.Vector3(); this.speed = 0; this.buttons = {};
  }
  set(origin, dir) { this.pos.copy(origin); this.aimDir.copy(dir); this.quat.setFromUnitVectors(_a.set(0, 0, -1), dir); return this; }
  pastPosition(s, out) { return out.copy(this.pos); }
  haptic() {}
}

const toVec = (v, out) => {
  if (!v) return out.set(0, 0, 0);
  if (v.isVector3) return out.copy(v);
  if (Array.isArray(v)) return out.fromArray(v);
  return out.set(v.x || 0, v.y || 0, v.z || 0);
};

export class Spells {
  constructor(game) {
    this.game = game;
    this.defs = new Map();
    this.list = [];
    this.fusions = new Map();
    this.casters = [];
    this.localCaster = null;
    this.wards = [];
    this.summons = new Map();
    this.fx = new MagicFX();
    this.effects = new Effects(this);
    this.handView = null;
    this.version = 0;
    this._kindCache = new Map(); this._catCache = new Map(); this._cacheVer = -1;
    this._models = new Map();
    this._remote = new Map();      // owner -> {left, right, both} replay ctx
    this._meteorMood = 0; this._prevMood = null;
    this._ms = 0;
    for (const d of CORE_SPELLS) this.register(d);
    for (const f of FUSIONS) this.register(f);
    this.favorites = this._initialFavorites();
  }

  // ------------------------------------------------------------------ registry
  register(def) {
    if (!def || typeof def.id !== 'string' || !def.id) { this.game.reportError('spells.register', new Error('def.id missing')); return null; }
    const kind = def.kind || 'spell';
    def.kind = kind;
    if (def.cost === undefined) def.cost = 0;
    if (def.cooldown === undefined) def.cooldown = 0.2;
    if (def.rarity === undefined) def.rarity = 1;
    if (!def.costMode) def.costMode = 'press';
    if (!def.color) def.color = '#ffffff';
    if (!def.glyph) def.glyph = (def.name || def.id).charAt(0);
    if (!def.name) def.name = def.id;
    if (!def.category) def.category = kind === 'spell' ? 'arcane' : kind === 'weapon' ? 'blade' : kind === 'item' ? 'charm' : 'utility';
    if (def.description === undefined) def.description = '';
    if (kind === 'fusion') { this.fusions.set(def.id, def); return def; }
    const prev = this.defs.get(def.id);
    this.defs.set(def.id, def);
    if (!def.hidden) {
      const i = prev ? this.list.indexOf(prev) : -1;
      if (i >= 0) this.list[i] = def; else this.list.push(def);
    }
    this._models.delete(def.id);
    this.version++;
    return def;
  }
  registerAll(defs) { if (Array.isArray(defs)) for (const d of defs) this.register(d); return this; }
  get(id) { return this.defs.get(id) || this.fusions.get(id) || null; }
  _cache() {
    if (this._cacheVer === this.version) return;
    this._cacheVer = this.version; this._kindCache.clear(); this._catCache.clear();
    for (const d of this.list) {
      let a = this._kindCache.get(d.kind); if (!a) this._kindCache.set(d.kind, a = []); a.push(d);
      let b = this._catCache.get(d.category); if (!b) this._catCache.set(d.category, b = []); b.push(d);
    }
  }
  byKind(kind) { this._cache(); return this._kindCache.get(kind) || []; }
  byCategory(cat) { this._cache(); return this._catCache.get(cat) || []; }
  get kinds() { return KINDS; }

  _initialFavorites() {
    const s = this.game.settings || {};
    const f = s.favorites;
    const ok = f && Array.isArray(f.left) && Array.isArray(f.right);
    const left = s.dominant === 'left';
    const base = ok ? f : { right: DEFAULT_FAV.right.slice(), left: DEFAULT_FAV.left.slice() };
    const out = { left: (left && !ok ? base.right : base.left).slice(0, FAV_N), right: (left && !ok ? base.left : base.right).slice(0, FAV_N) };
    for (const k of ['left', 'right']) while (out[k].length < FAV_N) out[k].push(null);
    return out;
  }
  /** Persist spells.favorites into settings (the UI does this too). */
  saveFavorites() {
    const g = this.game, f = this.favorites;
    if (!g.settings || !f) return;
    g.settings.favorites = { left: f.left.slice(), right: f.right.slice() };
    g.saveSettings?.();
  }

  // ------------------------------------------------------------------ lifecycle
  init(scene) {
    this.fx.init(scene);
    // big glows near the ground fade out at it (terrain looked up per glow; NaN = off the map)
    this.fx.glows.groundOf = (x, z) => { const t = this.game.terrain; return t && t.inside(x, z) ? t.heightAt(x, z) : NaN; };
    this.handView = new HandView(this);
    this.handView.init(scene);
    const g = this.game;
    if (g.player && g.rig) {
      this.localCaster = this.createCaster(g.player, g.rig, { local: true, fusion: true });
      const left = g.settings?.dominant === 'left';
      this.localCaster.setSpell(left ? 'left' : 'right', 'fireball');
      this.localCaster.setSpell(left ? 'right' : 'left', 'ward');
    }
    g.events?.on?.('kill', (e) => { if (e && e.target === g.player) this.localCaster?.cancelAll(); });
    // long-lived spell entities (meteor sky mood, tornados, rift blades, pillars, wells, remote wards) must not
    // leak into the next mode: Modes does not clear spells itself
    g.events?.on?.('mode:end', () => this.clear());
    g.events?.on?.('mode:start', () => this.clear());
  }

  createCaster(owner, provider, opts = {}) {
    const c = new SpellCaster(this, owner, provider, opts);
    this.casters.push(c);
    return c;
  }
  removeCaster(c) {
    const i = this.casters.indexOf(c);
    if (i < 0) return;
    c.cancelAll();
    for (const s of ['left', 'right']) { const ctx = c.ctx[s]; if (ctx.def?.unequip) c._call(ctx.def.unequip, ctx); }
    this.casters.splice(i, 1);
  }

  update(dt) {
    const t0 = performance.now(), g = this.game;
    this.fx.begin(g.time.real);
    for (let i = 0; i < this.casters.length; i++) {
      const c = this.casters[i];
      try { c.update(dt); } catch (e) { g.reportError('spells.caster', e); }
    }
    this.effects.update(dt);
    for (let i = this.wards.length - 1; i >= 0; i--) {
      const w = this.wards[i];
      let keep = false;
      try { keep = w.update(dt) !== false; } catch (e) { g.reportError('spells.ward', e); }
      if (!keep) w.dispose();
    }
    try { this.handView?.update(dt); } catch (e) { g.reportError('spells.handView', e); }
    this.fx.flush();
    const ms = performance.now() - t0;
    this._ms += (ms - this._ms) * 0.1;
  }

  /** Remove every live spell entity (mode change / reset). */
  clear() {
    for (const c of this.casters) {
      c.cancelAll();
      // cooldowns and pending fusion windows do not carry over either
      c.cooldowns.left = c.cooldowns.right = 0; c._cdEnd.clear();
      for (const s of ['left', 'right']) { c.ctx[s].pending = 0; c.ctx[s].inFusion = false; }
    }
    this.effects.clear();
    for (const w of this.wards.slice()) w.dispose();
    this.wards.length = 0;
    this.summons.clear();
    this._remote.clear();
    if (this._meteorMood > 0) { this._meteorMood = 0; this.game.sky?.setMood?.(this._prevMood || 'dusk', 1); }
  }

  /**
   * Forget a (remote) owner: lower its wards and drop its replay contexts and summons entry. Net calls this
   * when a peer leaves or the session ends (their 'OFF' cast will never arrive).
   */
  forgetOwner(owner) {
    if (!owner) return;
    for (const w of this.wards.slice()) if (w.owner === owner) w.lower();
    this._remote.delete(owner);
    this.summons.delete(owner);
  }

  stats() { return { ms: this._ms, casters: this.casters.length, effects: this.effects.list.length, wards: this.wards.length, fx: this.fx.stats() }; }

  // ------------------------------------------------------------------ fusion
  findFusion(rightId, leftId) {
    for (const f of this.fusions.values()) {
      const p = f.pair;
      if (p && ((p[0] === rightId && p[1] === leftId) || (p[0] === leftId && p[1] === rightId))) return f;
    }
    return this.fusions.get('amplify') || null;
  }
  /** Fusion charge visual: orb between the hands + crackling bridges (SpellCaster calls it while armed). */
  drawFusionCharge(R, L, f) {
    const gl = this.fx.glows, rib = this.fx.ribbons, t = this.game.time.real;
    const k = Math.min(1, f.t / 0.5);
    colorOf(f.right); colorOf(f.left);
    _c1.copy(f.right._col).lerp(f.left._col, 0.5);
    if (f.def.color && f.def.id !== 'amplify') _c1.lerp(colorOf(f.def), 0.5);
    _m.addVectors(R.pos, L.pos).multiplyScalar(0.5);
    const size = 0.06 + 0.08 * k;
    gl.add(_m.x, _m.y, _m.z, size * 1.5, _c1.r, _c1.g, _c1.b, 1, 0.5 + 0.5 * k);
    gl.add(_m.x, _m.y, _m.z, size * 4, _c1.r, _c1.g, _c1.b, 0.3 * k, 0);
    for (const [h, def] of [[R, f.right], [L, f.left]]) {
      const c = def._col;
      rib.start();
      for (let i = 0; i <= 8; i++) {
        const q = i / 8;
        _p.lerpVectors(h.pos, _m, q);
        const j = Math.sin(q * Math.PI) * 0.03;
        _p.x += Math.sin(t * 53 + i * 7.1) * j; _p.y += Math.sin(t * 61 + i * 3.7) * j; _p.z += Math.sin(t * 47 + i * 5.3) * j;
        rib.point(_p.x, _p.y, _p.z, 0.008 + 0.01 * k, c.r, c.g, c.b, 0.9, 0.6);
      }
      rib.end();
      gl.add(h.pos.x, h.pos.y, h.pos.z, 0.08, c.r, c.g, c.b, 0.6, 0.4);
    }
    for (let i = 0; i < 6; i++) {
      const a = t * 7 + i * 1.047, r = size * 2.2;
      gl.add(_m.x + Math.cos(a) * r, _m.y + Math.sin(a * 1.3) * r * 0.5, _m.z + Math.sin(a) * r, 0.015, 1, 1, 1, 0.8 * k, 1);
    }
    f._h = (f._h || 0) - this.game.time.dt;
    if (f._h <= 0) { f._h = 0.06; R.haptic?.(0.2 + 0.5 * k, 25); L.haptic?.(0.2 + 0.5 * k, 25); }
  }

  // ------------------------------------------------------------------ hooks used by Projectiles / kit
  wardHit(p0, dir, maxT, owner, r = 0) { return this.wards.length ? wardHit(this, p0, dir, maxT, owner, r) : null; }
  voidWell(pos, owner, authority, power, cfg, proj) { voidWell(this, pos, owner, authority, power, cfg || {}, proj); }
  _onLocalEquip(side, id) { this.handView?.onEquip(side, id); }

  // ------------------------------------------------------------------ models
  /** Cached procedural model of a def (null if it has none). Do not add it to the scene: use modelInstance. */
  getModel(id) {
    if (this._models.has(id)) return this._models.get(id);
    const def = this.defs.get(id);
    let obj = null;
    if (def && typeof def.model === 'function') {
      try { obj = def.model(THREE, def) || null; } catch (e) { this.game.reportError(`spell ${id}.model`, e); obj = null; }
    }
    this._models.set(id, obj);
    return obj;
  }
  modelInstance(id) { const m = this.getModel(id); return m ? m.clone(true) : null; }

  // ------------------------------------------------------------------ network
  /**
   * Replay a cast received from the network. payload: {spellId, side, origin, dir, power, extra} (vectors as
   * Vector3, [x,y,z] or {x,y,z}). Runs with ctx.authority = false: visuals/physics everywhere, damage only to
   * the local player (the remote owner's machine is authoritative for everybody else).
   */
  remoteCast(owner, payload) {
    const g = this.game;
    if (!payload) return;
    const def = this.get(payload.spellId);
    if (!def) return;
    let slot = this._remote.get(owner);
    if (!slot) {
      // replay contexts run execute only; commit/drain/cast are inert (the owner's machine paid for it)
      const stub = {
        game: g, spells: this, owner, isLocal: false,
        _commit: () => true, _spend: () => true, _fizzle() {}, _cast: (ctx) => ctx.payload,
      };
      slot = {};
      for (const s of ['left', 'right', 'both']) {
        const ctx = new HandCtx(stub, s);
        ctx.authority = false; ctx.local = false; ctx.replayHand = new ReplayHand(s);
        slot[s] = ctx;
      }
      this._remote.set(owner, slot);
    }
    const side = payload.side === 'left' || payload.side === 'both' ? payload.side : 'right';
    const ctx = slot[side];
    if (ctx.def !== def) { ctx.def = def; ctx.state = {}; }
    const pl = ctx.payload;
    toVec(payload.origin, pl.origin); toVec(payload.dir, pl.dir);
    if (pl.dir.lengthSq() < 1e-8) pl.dir.set(0, 0, -1); else pl.dir.normalize();
    pl.spellId = def.id; pl.side = side; pl.power = payload.power ?? 1; pl.extra = payload.extra ?? null;
    pl.owner = owner; pl.caster = null; pl.remote = true;
    const hands = owner && owner.hands;
    const rh = hands && hands[side === 'both' ? 'right' : side];
    ctx.hand = rh && rh.pos && rh.aimDir ? rh : ctx.replayHand.set(pl.origin, pl.dir);
    ctx.otherHand = hands ? hands[side === 'left' ? 'right' : 'left'] || null : null;
    ctx.inExecute = true;
    try {
      if (pl.extra && pl.extra.kit) kit.replay(ctx, pl);
      else if (typeof def.remote === 'function') def.remote(owner, pl, ctx);
      else if (typeof def.execute === 'function') def.execute(ctx, pl);
    } catch (e) { g.reportError(`spells.remoteCast ${def.id}`, e); }
    ctx.inExecute = false;
    g.events?.emit?.('spell:cast', pl);
  }

  /** Broadcast a kit call made outside execute (kit.js calls this; see the KIT notes above). */
  broadcastKit(ctx, kitName, origin, dir, opts) {
    const net = this.game.net;
    if (!net || !net.broadcastCast || !ctx.def) return;
    const pl = {
      spellId: ctx.def.id, side: ctx.side, origin: [origin.x, origin.y, origin.z], dir: [dir.x, dir.y, dir.z], power: 1,
      extra: { kit: kitName, opts: kit.sanitize(opts) }, owner: ctx.owner, remote: false, kitReplay: true,
    };
    try { net.broadcastCast(pl); } catch (e) { this.game.reportError('net.broadcastCast', e); }
  }
}
