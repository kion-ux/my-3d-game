// Actor base class: a Combatant (docs/CONTRACTS.md section 3, kind 'actor') with a sculpted ChunkRig body.
// Subclasses provide: static def (stats), static prepare(lib) (chunk definitions), build() (bones + chunks),
// think(dt) (AI decisions at def.thinkHz), act(dt) (per-frame attack timing), animate(dt) (procedural pose).
//
// The base class handles: hp / statuses (burn ticks through worldFX.damage credited to status.burnSource, frozen =
// slow + brittle, wet, shock = brief stun), knockback (applyImpulse -> external velocity like the Player), walking
// (kinematic capsule + shared character controller with gravity) or flying, telekinesis hooks (tkGrab / tkMove /
// tkRelease: held, then thrown ballistically with impact damage), spawn effect (rune circle + rising from the
// ground), hit feedback (flash, flinch, chips, damage numbers for the local player), elite modifiers, level scaling,
// death -> every chunk becomes a physical piece (a lethal cut also slices the pieces along the cut plane), and the
// steering / targeting helpers: findTarget(), steer(dx, dz, speed), canSee(c), leadPoint(), ballisticVel().
//
// PUPPETS (online play, src/net/RemoteAllies.js): opts.puppet = true makes the actor the local stand-in of a creature
// that another player's game simulates. No think / act / own movement / statuses / lifetime: it follows applyNet()
// (position, facing, hp, flags, anim scalar), animates from that motion, forwards the damage dealt to it to its owner
// (it only flinches here) and crumbles on netGone(). Owners publish netFlags() and netAnim; subclasses extend both
// and read this.netF / this.netA in animate() while this.puppet.
import * as THREE from 'three';
import { RAPIER } from '../physics/Physics.js';
import { COLLIDE, GROUP, WORLD, groups } from '../core/config.js';
import { clamp, damp, wrapPI } from '../core/math.js';
import { ChunkRig } from './ChunkRig.js';
import { MAT } from './ChunkRender.js';
import { decoys } from './allyAI.js';

export const ELITES = {
  burning: { label: '炎纏い', color: 0xff6a1e, hp: 1.5 },
  freezing: { label: '氷纏い', color: 0x7fdcff, hp: 1.5 },
  shocking: { label: '雷纏い', color: 0xc9a8ff, hp: 1.4 },
  armored: { label: '鋼体', color: 0xbfd0e0, hp: 1.3 },
  splitting: { label: '分裂', color: 0x9ae06a, hp: 1.2 },
};
const DMG_COLORS = { fire: '#ffb060', cold: '#9fe8ff', shock: '#d9c8ff', cut: '#ff6a70', blast: '#ffd9a0', impact: '#f0e8d8', magic: '#ffffff', fall: '#cccccc' };
export const Q_WORLD = groups(0xffff, GROUP.TERRAIN | GROUP.STATIC);
export const Q_STATIC = groups(0xffff, GROUP.STATIC);
const CC_GROUPS = groups(GROUP.ACTOR, GROUP.TERRAIN | GROUP.STATIC);
// driven bodies (setMounted): the collider only meets projectiles (never pushes the rider / the morphing player)
export const MOUNT_GROUPS = groups(GROUP.ACTOR, GROUP.PROJ);
// petrified actors: damage multipliers by type (blades skate off stone, blows and blasts crack it)
export const STONE_DMG = Object.freeze({ cut: 0, impact: 2.5, blast: 2.5, fire: 0.25, cold: 0.25, shock: 0.25, magic: 1, fall: 1 });
export const SCALE_MIN = 0.2, SCALE_MAX = 5;
const STONE_GREY = new THREE.Color(0x8c8a84);

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _d = new THREE.Vector3();
const _mv = { x: 0, y: 0, z: 0 }, _out = { x: 0, y: 0, z: 0 }, _next = { x: 0, y: 0, z: 0 };
const _plane = new THREE.Plane();
const _qi = new THREE.Quaternion(), _nl = new THREE.Vector3(), _cw = new THREE.Vector3(), _nv = new THREE.Vector3();
const SEVER_TOL = 0.012;          // m (x scale): the plane must bite this deep into both sides of a chunk to cross it
let _lo = 0, _hi = 0;
/**
 * Signed-distance range [_lo, _hi] of a chunk's real hull (<= 24 points, not its joint-centred bounding sphere:
 * limb prisms hang from their joint, so that sphere reached ~0.4 m past the joint into empty space) to a plane.
 * Runs only on cut events: one quaternion inverse + <= 24 dot products.
 */
function chunkSpan(c, plane, S) {
  const sc = c.s * S, d0 = plane.distanceToPoint(c.sp), h = c.entry.hull;
  if (!h) { const r = c.entry.radius * sc; _lo = d0 - r; _hi = d0 + r; return; }
  _nl.copy(plane.normal).applyQuaternion(_qi.copy(c.wq).invert());
  let lo = Infinity, hi = -Infinity;
  for (let i = 0; i < h.length; i += 3) { const t = _nl.x * h[i] + _nl.y * h[i + 1] + _nl.z * h[i + 2]; if (t < lo) lo = t; if (t > hi) hi = t; }
  _lo = d0 + lo * sc; _hi = d0 + hi * sc;
}
/** Is the chunk's real shape (centroid sphere) outside the finite blade region hit = { center, radius }? */
function outsideBlade(c, hit, S, slack = 0) {
  if (!hit || !hit.center) return false;
  const e = c.entry, sc = c.s * S, ce = e.center;
  _cw.set(ce[0] * sc, ce[1] * sc, ce[2] * sc).applyQuaternion(c.wq).add(c.sp);
  const rc = (e.radius - Math.hypot(ce[0], ce[1], ce[2])) * sc;
  return _cw.distanceTo(hit.center) > (hit.radius || 0) + rc + slack;
}
const EMBER = { dir: new THREE.Vector3(0, 1, 0), spread: 0.8, speed: [0.4, 1.4], size: [0.05, 0.12], life: [0.5, 1.1] };
// burning: flames sized to the actor (size rewritten per emit), wet: drips running off the body
const BURN = { dir: new THREE.Vector3(0, 1, 0), spread: 0.35, speed: [0.5, 1.4], size: [0.2, 0.4], life: [0.35, 0.7] };
const DRIP = { dir: new THREE.Vector3(0, -1, 0), spread: 0.2, speed: [0.3, 0.9], size: [0.05, 0.09], life: [0.35, 0.7] };
let NEXT_ID = 1;
const NUM_GAP = 0.45;             // s: rapid hits on one target (lightning arc ticks, frost spray) merge into one number

export class Actor {
  /** Stats shared by every instance of a type (subclasses: static def = { ...Actor.def, ... }). */
  static def = {
    name: '?', hp: 50, radius: 0.4, height: 1.8, mass: 200, speed: 2, accel: 7, turn: 4, team: 'enemy',
    thinkHz: 8, sight: 80, flying: false, grabbable: false, dmgMul: null, rise: 0.9, glow: 0xff7a2a,
    hitBurst: 'stoneChips', hitSound: 'stone_hit', deathSound: 'stone_break', aim: 0.62,
    noTarget: false, isProp: false, fixed: false,
    // shock stun tuning: stunMax = longest continuous stun (s), stunImmune = stun-free window after a stun ends (s),
    // stunInAttack = false: a running attack (this.attack) keeps going through a stun (bosses: telegraph stays honest)
    stunMax: Infinity, stunImmune: 0, stunInAttack: true,
  };
  /** Define the type's chunks in the shared library (called once at load, so spawning never hitches). */
  static prepare(lib) {}

  constructor(sys, type, pos, opts = {}) {
    const game = sys.game, def = this.constructor.def;
    this.sys = sys; this.game = game; this.def = def; this.opts = opts;
    this.kind = 'actor'; this.type = type; this.id = `a${NEXT_ID++}`;
    this.level = Math.max(1, opts.level || 1);
    this.elite = ELITES[opts.elite] ? opts.elite : null;
    // elite LOOK (tint, crack glow, frost) without the elite rules: props of an elite host (the knight's shield)
    this.eliteLook = this.elite || (ELITES[opts.eliteLook] ? opts.eliteLook : null);
    this.scale = opts.scale || 1;
    this.name = (this.elite ? `${ELITES[this.elite].label}・` : '') + (opts.name || def.name);
    this.team = opts.team || (opts.summoner && opts.summoner.team) || def.team;
    this.summoner = opts.summoner || null;
    this.noTarget = def.noTarget; this.isProp = def.isProp;
    this.radius = def.radius * this.scale; this.height = def.height * this.scale;
    this.mass = def.mass * this.scale * this.scale * this.scale;
    this.maxHp = Math.round(def.hp * (opts.hpScale ?? 1) * (1 + 0.25 * (this.level - 1)) * (this.elite ? ELITES[this.elite].hp : 1) * (this.scale < 1 ? this.scale : 1));
    this.hp = this.maxHp;
    this.dmgScale = (opts.damageScale ?? 1) * (1 + 0.15 * (this.level - 1)) * (this.scale < 1 ? 0.7 : 1);
    this.alive = true; this.invulnerable = false;
    this._aiPaused = false;           // sandbox freeze (aiPaused accessor below): no think / act / steering
    // spell time scale + stasis (src/arsenal/lib/timefx.js / status.js): Actors.update calls update(dt x timeScale),
    // 0 = frozen in time (not updated); _stasis (set while frozen by a spell) stores damage / impulses for one release
    this.timeScale = 1; this._stasis = null;
    this._wfx = null; this.knocked = false;   // weapon effect timers (disarm / pin / bind / knockdown, see below)
    this.position = new THREE.Vector3().copy(pos);
    this.center = new THREE.Vector3();
    this.velocity = new THREE.Vector3();
    this.extVel = new THREE.Vector3();
    this.vy = 0; this.grounded = false;
    this.yaw = opts.yaw || 0; this.faceYaw = this.yaw;
    this.wishX = 0; this.wishY = 0; this.wishZ = 0; this.mvx = 0; this.mvz = 0;
    this.status = { burn: 0, frozen: 0, shock: 0, wet: 0, burnSource: null };
    this.barrier = 0;                 // seconds of damage reduction (shaman blessing)
    this.target = null; this.targetDist = Infinity;
    this.state = 'idle'; this.stateT = 0;
    this.age = 0; this.life = opts.life || 0;       // life > 0: crumbles after that many seconds
    this.thinkT = Math.random() / def.thinkHz;
    this.rising = opts.instant || def.rise <= 0 ? 0 : 1;
    this.stagger = 0;
    this.hitFlash = 0; this.flinch = new THREE.Vector3(); this.charLevel = 0;
    this.avoidT = 0; this.avoidAng = 0; this.stuckT = 0; this.blocked = false;
    this.held = null; this.heldVel = new THREE.Vector3(); this.thrown = false; this.thrower = null;
    this.lastDamageTime = -99; this.lastAttacker = null; this.lastHitDir = new THREE.Vector3();
    this.killer = null; this.deathType = null; this.deadT = 0; this._cutPending = 0; this._shattered = false;
    this._dot = false; this._dotAcc = 0; this._dotT = 0; this._eliteT = Math.random();
    this._numAcc = 0; this._numType = null; this._numLastT = -9;
    this.body = null; this.collider = null; this.owner = { kind: 'actorPart', combatant: this, part: null };
    this.rig = null;
    // driven bodies / morph / petrify / hidden (see "driven bodies" below)
    this._mounted = false; this.onMountedDamage = null; this._mlp = null; this.mountGrounded = null;
    this.morphHost = opts.morphHost || null;
    this._hidden = false; this.stone = 0; this.petrified = false; this._stoneBase = null; this._stonePausedBefore = false;
    // replication (see PUPPETS above)
    this.puppet = opts.puppet === true;
    this.netOwner = null; this.netUid = 0; this.netF = 0; this.netA = 0; this.netAnim = 0;
    this._net = this.puppet ? { x: pos.x, y: pos.y, z: pos.z, yaw: this.yaw, vx: 0, vy: 0, vz: 0, t: -1 } : null;
    if (this.puppet) this.life = 0;
  }

  /** Second construction phase (after subclass field initialisers): physics body, rig, spawn effect. */
  init() {
    const g = this.game, t = g.terrain;
    if (t && !this.def.flying) this.position.y = Math.max(this.position.y, t.heightAt(this.position.x, this.position.z));
    this._createBody();
    this.rig = new ChunkRig(this.sys, this);
    this.rig.setGlowColor(this.eliteLook ? ELITES[this.eliteLook].color : (this.opts.glow ?? this.def.glow));
    this.build();
    { const gr = g.gore; const fk = gr && !gr.__null ? gr.modules?.fleshkit : null; if (fk) { try { fk.fleshKit(this); } catch (e) { g.reportError('gore.fleshKit', e); } } }   // gore G9: bone cores of 'flesh' bodies
    if (this.eliteLook) this._applyElite(this.eliteLook);
    this.center.set(this.position.x, this.position.y + this.height * this.def.aim, this.position.z);
    if (this.rising > 0) {
      g.vfx?.runeCircle?.(this.position, null, Math.max(1, this.radius * 2.6), this.def.rise + 0.5, this.rig.glowColor.getHex());
      g.audio?.play?.('spawn', this.position, { volume: 0.7, pitch: clamp(1.3 - this.height * 0.15, 0.6, 1.4) });
      g.particles?.burst?.('dirtSpray', this.position, clamp(this.radius * 1.4, 0.3, 1.2));
    }
    this._syncRoot(0);
    this.rig.update(0);
    if (this.morphHost) this.setMounted(true);
  }

  // ------------------------------------------------------------------ hooks for subclasses
  build() {}
  think(dt) {}
  act(dt) {}
  animate(dt) {}
  onDeath(source, type) {}
  /** Called after a (non-lethal) hit. */
  onHit(amount, type, source) {}
  /** Reduce / redirect incoming damage (shields). Return the amount that reaches the body. */
  absorb(amount, type, source, point, dir) { return amount; }

  _createBody() {
    const ph = this.game.physics, r = this.radius, h = this.height;
    this.body = ph.createBody(RAPIER.RigidBodyDesc.kinematicPositionBased().setTranslation(this.position.x, this.position.y + h * 0.5, this.position.z));
    const tall = h > 2 * r + 0.1;
    this.capHalf = tall ? (h - 2 * r) / 2 : 0;
    this.capR = tall ? r : h * 0.5;
    const desc = tall ? RAPIER.ColliderDesc.capsule(this.capHalf, r) : RAPIER.ColliderDesc.ball(this.capR);
    this.collider = ph.createCollider(desc.setCollisionGroups(COLLIDE.actor), this.body, this.owner);
  }

  _placeBody(teleport) {
    _next.x = this.position.x; _next.y = this.position.y + this.capHalf + this.capR + 0.02; _next.z = this.position.z;
    if (teleport) this.body.setTranslation(_next, true); else this.body.setNextKinematicTranslation(_next);
  }

  /** Ground height for feet near the actor (terrain, clamped around the capsule so platforms / ice work). */
  groundAt(x, z) {
    const t = this.game.terrain, y = this.position.y;
    if (!t) return y;
    return clamp(t.heightAt(x, z), y - 0.45 * this.scale, y + 0.45 * this.scale);
  }

  get grabbable() {
    const gb = this.def.grabbable;
    return this.alive && !this.puppet && !this._mounted && !this._hidden && this.rising <= 0 && (gb === true || (gb === 'frozen' && this.status.frozen > 0.3));
  }

  setState(s) { this.state = s; this.stateT = 0; }

  /**
   * AI freeze (sandbox 配置 -> 開戦, cutting practice on standing enemies): while true think / act / steering are
   * skipped (the actor stands still, flyers hover); physics, statuses, damage, knockback and cuts still apply.
   * Subclasses react through onAiPaused(on) (Rival maps it to setPassive).
   */
  get aiPaused() { return this._aiPaused; }
  set aiPaused(v) {
    const on = !!v;
    if (on === this._aiPaused) return;
    this._aiPaused = on;
    if (on) { this.wishX = this.wishY = this.wishZ = 0; }
    try { this.onAiPaused(on); } catch (e) { this.game.reportError(`actor ${this.type} onAiPaused`, e); }
  }
  /** Hook: the AI freeze changed. */
  onAiPaused(on) {}
  /** Spell daze (src/arsenal/lib/status.js): drop the running attack (this.attack, its telegraphs killed). */
  interrupt() {
    const a = this.attack;
    if (!a) return;
    if (Array.isArray(a.tel)) for (const tl of a.tel) tl?.kill?.();
    this.attack = null;
  }

  // ------------------------------------------------------------------ weapon effect timers (arsenal grips.js)
  /**
   * Timers set by weapon mechanics (docs/CONTRACTS.md 'Weapon archetypes'); all no-ops until first used:
   *   disarm(side 'left'|'right'|'both', s)  isDisarmed(side)   (Rival: that hand drops its entry; creatures ignore it)
   *   pin(point, by, s = 0.3, dragSpeed = 0) unpin(by?) pinned  (AI still thinks, but its movement is replaced by a pull
   *       toward point + the offset it had when the pin started, at <= dragSpeed m/s; refresh every frame to hold)
   *   bind(part, s) isBound(part?)                               (a limb held by a chain / hook: read by AI scripts)
   *   knockdown(s) knocked                                       (no think / act / steering while > 0, like a stun)
   */
  _wfxState() {
    return this._wfx || (this._wfx = { disarmL: 0, disarmR: 0, pinT: 0, pinBy: null, drag: 0, pin: new THREE.Vector3(), off: new THREE.Vector3(), bindT: 0, bindPart: null, knockT: 0 });
  }
  disarm(side = 'both', s = 3) {
    const w = this._wfxState();
    if (side !== 'right') w.disarmL = Math.max(w.disarmL, s);
    if (side !== 'left') w.disarmR = Math.max(w.disarmR, s);
  }
  isDisarmed(side) { const w = this._wfx; return !!w && (side === 'left' ? w.disarmL : w.disarmR) > 0; }
  pin(point, by = null, s = 0.3, dragSpeed = 0) {
    if (!this.alive || !point) return;
    const w = this._wfxState();
    if (!(w.pinT > 0) || w.pinBy !== by) w.off.subVectors(this.position, point);   // a new pin keeps the current offset
    w.pin.copy(point); w.pinBy = by; w.pinT = s; w.drag = dragSpeed;
  }
  unpin(by = null) { const w = this._wfx; if (w && (!by || w.pinBy === by)) { w.pinT = 0; w.pinBy = null; } }
  get pinned() { const w = this._wfx; return !!w && w.pinT > 0; }
  bind(part = null, s = 1.5) { const w = this._wfxState(); w.bindPart = part; w.bindT = Math.max(w.bindT, s); }
  isBound(part = null) { const w = this._wfx; return !!w && w.bindT > 0 && (!part || w.bindPart === part); }
  knockdown(s = 1.5) { const w = this._wfxState(); w.knockT = Math.max(w.knockT, s); this.knocked = true; }
  /** Tick the weapon timers: 2 = knocked down (AI skipped), 1 = pinned (movement replaced), 0 = none. */
  _weaponFxStep(dt) {
    const w = this._wfx;
    if (!w) return 0;
    if (w.disarmL > 0) w.disarmL -= dt;
    if (w.disarmR > 0) w.disarmR -= dt;
    if (w.bindT > 0 && (w.bindT -= dt) <= 0) w.bindPart = null;
    if (w.knockT > 0) w.knockT -= dt;
    if (w.pinT > 0 && (w.pinT -= dt) <= 0) w.pinBy = null;
    this.knocked = w.knockT > 0;
    return this.knocked ? 2 : w.pinT > 0 ? 1 : 0;
  }
  /** Pinned movement: toward the pin point + offset at <= dragSpeed (0 = stand still). */
  _pinWish() {
    const w = this._wfx, p = this.position;
    const tx = w.pin.x + w.off.x - p.x, ty = w.pin.y + w.off.y - p.y, tz = w.pin.z + w.off.z - p.z;
    const d = this.def.flying ? Math.hypot(tx, ty, tz) : Math.hypot(tx, tz);
    const sp = w.drag > 0 ? Math.min(w.drag, d * 8) : 0;
    const k = d > 1e-3 ? sp / d : 0;
    this.wishX = tx * k; this.wishZ = tz * k; this.wishY = this.def.flying ? ty * k : 0;
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    const st = this.status;
    this.age += dt; this.stateT += dt;
    if (this.life > 0 && !this.puppet && this.age > this.life) { this.expire(); return; }
    this._updateStatus(dt);
    if (!this.alive) return;
    if (this.rising > 0) this.rising = Math.max(0, this.rising - dt / this.def.rise);
    if (this.stagger > 0) this.stagger -= dt;
    if (this.puppet) this._updatePuppet(dt);
    else if (this._mounted) this._updateMounted(dt);
    else if (this.held) this._updateHeld(dt);
    else if (this.thrown) this._updateThrown(dt);
    else {
      const stun = this._stunStep(dt);
      const wfx = this._weaponFxStep(dt);           // weapon effects: 2 = knocked down, 1 = pinned
      if (this.rising <= 0 && !stun && wfx < 2 && this.stagger <= 0 && !this._aiPaused) {
        this.thinkT -= dt;
        if (this.thinkT <= 0) { const iv = 1 / this.def.thinkHz; this.thinkT += iv * (0.85 + Math.random() * 0.3); this.think(iv); }
        this.act(dt);
      } else { this.wishX = this.wishY = this.wishZ = 0; }
      if (st.root > 0) { this.wishX = this.wishZ = this.mvx = this.mvz = 0; if (this.def.flying) this.wishY = 0; }   // spell status root: no steering, own momentum stops (knockback still moves it)
      if (wfx === 1 && this.alive) this._pinWish();
      if (!this.alive) return;
      if (this.def.fixed) this._moveFixed(dt);
      else if (this.def.flying) this._moveFly(dt);
      else this._moveWalk(dt);
    }
    if (!this.alive) return;
    if (this.elite) this._updateElite(dt);
    this._updateVisualState(dt);
    if (!this.petrified) this.animate(dt);         // a statue keeps its last pose
    this._syncRoot(dt);
    this.rig.update(dt);
  }

  postStep(dt) {}

  // ------------------------------------------------------------------ driven bodies, scale, hidden, stone (MS2)
  /**
   * MOUNTED / DRIVEN BODY (any actor; lifted from Drake): setMounted(true) suspends AI and own movement; the caller
   * writes position (feet) and yaw every frame (animation fields of the class as documented there); velocity is derived
   * from the motion (walk cycles / wing beats follow it), grounded = mountGrounded (if the caller sets a boolean) else
   * feet within 0.2 m x scale of the terrain. While mounted the actor is noTarget, cannot be grabbed or knocked back,
   * its colliders only meet projectiles (MOUNT_GROUPS), and damage that reaches it (after dmgMul / barrier) goes to
   * onMountedDamage(amount, type, source, point, dir) if set, else to morphHost.damage(...) (morph bodies), never to
   * its hp. RemoteAllies does not replicate mounted actors. Subclass hook: onMountChange(on).
   * opts.morphHost = combatant: the actor is born mounted as that combatant's body (morph forms).
   */
  get mounted() { return this._mounted; }
  set mounted(v) { this.setMounted(v); }
  setMounted(v) {
    v = !!v;
    if (v === this._mounted) return this;
    this._mounted = v;
    const grp = v ? MOUNT_GROUPS : COLLIDE.actor;
    this.collider?.setCollisionGroups?.(grp);
    if (this.rig) for (const p of this.rig.parts) p.collider?.setCollisionGroups?.(grp);
    this._refreshNoTarget();
    this.target = null; this.targetDist = Infinity;
    this.wishX = this.wishY = this.wishZ = 0;
    if (!this._mlp) this._mlp = new THREE.Vector3();
    this._mlp.copy(this.position);
    if (v) { this.held = null; this.thrown = false; this.extVel.set(0, 0, 0); }
    try { this.onMountChange(v); } catch (e) { this.game.reportError(`actor ${this.type} onMountChange`, e); }
    return this;
  }
  /** Hook: mounted changed (Drake: state 'mounted' / climb away). */
  onMountChange(on) {}

  _updateMounted(dt) {
    const p = this.position, v = this.velocity, l = this._mlp;
    if (dt > 1e-5) {                                // a jump > 60 m/s is a teleport (blink, respawn): keep the old velocity
      const vx = (p.x - l.x) / dt, vy = (p.y - l.y) / dt, vz = (p.z - l.z) / dt;
      if (vx * vx + vy * vy + vz * vz < 3600) v.set(vx, vy, vz);
    }
    l.copy(p);
    this.faceYaw = this.yaw;
    this.mvx = this.wishX = v.x; this.mvz = this.wishZ = v.z; this.wishY = v.y; this.vy = v.y;
    if (typeof this.mountGrounded === 'boolean') this.grounded = this.mountGrounded;
    else if (this.def.flying) this.grounded = false;
    else { const t = this.game.terrain; this.grounded = !t || p.y - t.heightAt(p.x, p.z) < 0.2 * this.scale + 0.05; }
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * this.def.aim, p.z);
  }

  _mountedHit(amount, type, source, point, dir) {
    try {
      if (this.onMountedDamage) this.onMountedDamage(amount, type, source, point, dir);
      else if (this.morphHost && this.morphHost !== this) this.morphHost.damage?.(amount, type, source, point, dir);
    } catch (e) { this.game.reportError(`actor ${this.type} mounted damage`, e); }
    return 0;
  }

  _refreshNoTarget() { this.noTarget = this._mounted || this._hidden || !!this.def.noTarget; }

  /**
   * Resize a living actor (giant / shrink spells, sandbox). s is clamped to SCALE_MIN..SCALE_MAX. radius / height /
   * mass follow def (mass ~ s^3), the hp FRACTION is kept (maxHp ~ s), dmgScale x (s<1 ? s : 0.6+0.4 s) relative to
   * the old scale, the rig (chunks, gait, IK) scales, and the capsule collider and every part collider are rebuilt
   * once on their existing bodies (allocation only at this moment). The feet stay where they are. Emits
   * 'actor:scale' { actor, scale, from }. Returns this.
   */
  setScale(s) {
    s = clamp(+s || 1, SCALE_MIN, SCALE_MAX);
    const old = this.scale;
    if (!this.alive || Math.abs(s - old) < 1e-4) return this;
    const def = this.def, g = this.game, ph = g.physics;
    const frac = this.maxHp > 0 ? clamp(this.hp / this.maxHp, 0, 1) : 1;
    const dF = (x) => (x < 1 ? x : 0.6 + 0.4 * x);
    this.maxHp = Math.max(1, Math.round(this.maxHp * (s / old)));
    this.hp = Math.max(this.hp > 0 ? 0.5 : 0, frac * this.maxHp);
    this.dmgScale *= dF(s) / dF(old);
    this.scale = s;
    this.radius = def.radius * s; this.height = def.height * s; this.mass = def.mass * s * s * s;
    const grp = this._mounted ? MOUNT_GROUPS : COLLIDE.actor;
    if (this.body && ph) {
      const r = this.radius, h = this.height, tall = h > 2 * r + 0.1;
      this.capHalf = tall ? (h - 2 * r) / 2 : 0;
      this.capR = tall ? r : h * 0.5;
      if (this.collider) ph.removeCollider(this.collider, false);
      const desc = tall ? RAPIER.ColliderDesc.capsule(this.capHalf, r) : RAPIER.ColliderDesc.ball(this.capR);
      this.collider = ph.createCollider(desc.setCollisionGroups(grp), this.body, this.owner);
      if (this._hidden) this.collider.setEnabled(false);
      this._placeBody(true);
    }
    const rig = this.rig;
    if (rig) {
      rig.scale = s;
      for (const p of rig.parts) {
        p.radius = (p.radius / old) * s;
        if (p.collider) ph.removeCollider(p.collider, false);
        p.collider = ph.createCollider(RAPIER.ColliderDesc.ball(p.radius).setCollisionGroups(grp), p.body, p.owner);
        if (this._hidden) p.collider.setEnabled(false);
      }
      rig.dirty = true;
      rig.update(0);
    }
    this.center.set(this.position.x, this.position.y + this.height * def.aim, this.position.z);
    g.events?.emit?.('actor:scale', { actor: this, scale: s, from: old });
    return this;
  }

  /**
   * hidden = true: every chunk instance is invisible, the colliders are disabled and the actor is noTarget (curses
   * swap a creature for a critter; the original waits hidden). AI is NOT paused by this (set aiPaused as well). An
   * actor that dies while hidden is shown again first (its debris appears where it stands: move it before).
   */
  get hidden() { return this._hidden; }
  set hidden(v) { this.setHidden(v); }
  setHidden(v) {
    v = !!v;
    if (v === this._hidden) return this;
    this._hidden = v;
    const rig = this.rig;
    if (rig) {
      for (const c of rig.chunks) if (c.alive && c.inst >= 0) rig.r.setVisible(c.layer, c.inst, v ? false : c.visible !== false);
      for (const p of rig.parts) p.collider?.setEnabled?.(!v);
    }
    this.collider?.setEnabled?.(!v);
    if (v) { this.held = null; this.target = null; }
    this._refreshNoTarget();
    return this;
  }

  /**
   * Petrification level 0..1 (spells accumulate it: addStone(rate)). The body tint lerps to stone grey, crack glow /
   * moss / eyes fade; at 1 the actor is PETRIFIED: aiPaused, frozen pose, statuses ignored, damage x STONE_DMG[type]
   * (blades 0: limbs can still be severed, blows / blasts x2.5), and a lethal hit shatters it into stone pieces
   * (no gore: actor.petrified is true in the 'kill' event's target and e.stone = true). Lowering the level below 1
   * restores aiPaused to what it was. Emits 'actor:petrify' { actor, owner, on } (not for carried props). Returns the level.
   */
  setStone(level, owner = null, carried = false) {
    level = clamp(+level || 0, 0, 1);
    if (!this.alive || !this.rig) return this.stone;
    if (Math.abs(level - this.stone) < 1e-4 && (level < 1) === !this.petrified) return this.stone;
    const rig = this.rig, ch = rig.chunks;
    if (!this._stoneBase) this._stoneBase = ch.map((c) => ({ tint: c.tint.clone(), mat: c.mat, moss: c.moss, glow: c.glow }));
    const base = this._stoneBase, k = level * 0.9;
    for (let i = 0; i < ch.length && i < base.length; i++) {
      const c = ch[i], b = base[i];
      if (c.layer === 1) { c.glow = b.glow * (1 - level * 0.92); continue; }
      c.tint.copy(b.tint).lerp(STONE_GREY, k);
      c.mat = level > 0.6 ? MAT.STONE : b.mat;
      c.moss = b.moss * (1 - level); c.glow = b.glow * (1 - level);
    }
    rig.dirty = true;
    this.stone = level;
    const list = this.sys.list;                         // props carried by this actor (the knight's shield) turn too
    for (let i = 0; i < list.length; i++) if (list[i].host === this && list[i] !== this && list[i].alive) list[i].setStone(level, owner, true);
    const was = this.petrified;
    this.petrified = level >= 1;
    if (this.petrified && !was) {
      this._stonePausedBefore = !!this.aiPaused;
      this.aiPaused = true;
      this.wishX = this.wishY = this.wishZ = 0; this.mvx = this.mvz = 0;
      const st = this.status; st.burn = 0; st.shock = 0; st.frozen = 0;
      if (!carried) this.game.events?.emit?.('actor:petrify', { actor: this, owner, on: true });
    } else if (!this.petrified && was) {
      this.aiPaused = this._stonePausedBefore;
      if (!carried) this.game.events?.emit?.('actor:petrify', { actor: this, owner, on: false });
    }
    return level;
  }
  addStone(rate, owner = null) { return this.setStone(this.stone + rate, owner); }

  /**
   * Break the actor into pieces now. kind 'stone': it is petrified first, so every chunk becomes stone debris (a
   * statue shattering; no gore). Kills a living actor (one 'kill' event credited to source, type 'blast'); a dead
   * actor that has not crumbled yet crumbles. The debris is cleaned up by the pieces system like any rubble.
   */
  shatter(kind = 'stone', source = null) {
    if (this.alive) {
      if (kind === 'stone' && !this.petrified) this.setStone(1, source);
      this.die(source, 'blast');
    } else if (!this._shattered) this._shatter(null, source, 3);
    return this;
  }

  // ------------------------------------------------------------------ replication (puppets)
  /** Owner side: state bits the puppets mirror (ALLY_FLAG in net/protocol.js: 1 attack, 2 air, 4 breath, 8 guard). */
  netFlags() { return (this.attack || this.state === 'attack' ? 1 : 0) | (this.def.flying ? 2 : 0); }

  /** Puppet: newest state from the owner (RemoteAllies.apply). hp is a 0..1 fraction. */
  applyNet(x, y, z, yaw, hp, flags, anim) {
    const n = this._net;
    if (!n) return;
    const ds = this.age - n.t;
    if (n.t >= 0 && ds > 0.02 && ds < 0.5) { n.vx = (x - n.x) / ds; n.vy = (y - n.y) / ds; n.vz = (z - n.z) / ds; }
    else { n.vx = n.vy = n.vz = 0; }
    n.x = x; n.y = y; n.z = z; n.yaw = yaw; n.t = this.age;
    this.hp = Math.max(0.01, hp * this.maxHp);
    this.netF = flags | 0; this.netA = anim;
  }

  /** Puppet movement: chase the extrapolated stream; velocity / wish come from the real displacement (walk cycles). */
  _updatePuppet(dt) {
    const n = this._net, p = this.position;
    const e = n.t < 0 ? 0 : Math.min(this.age - n.t, 0.2);
    const tx = n.x + n.vx * e, ty = n.y + n.vy * e, tz = n.z + n.vz * e;
    const ox = p.x, oy = p.y, oz = p.z;
    const dx = tx - p.x, dy = ty - p.y, dz = tz - p.z;
    if (dx * dx + dy * dy + dz * dz > 64) p.set(tx, ty, tz);
    else { const k = 1 - Math.exp(-dt * 14); p.x += dx * k; p.y += dy * k; p.z += dz * k; }
    if (dt > 1e-5) this.velocity.set((p.x - ox) / dt, (p.y - oy) / dt, (p.z - oz) / dt);
    this.mvx = this.wishX = this.velocity.x; this.mvz = this.wishZ = this.velocity.z; this.wishY = this.velocity.y;
    this.faceYaw = n.yaw;
    this.yaw += wrapPI(n.yaw - this.yaw) * (1 - Math.exp(-dt * 12));
    this.grounded = !this.def.flying; this.vy = 0;
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * this.def.aim, p.z);
  }

  /** Puppet hit: the owner applies the damage (net 'ad'); here the body only reacts. Returns the amount shown. */
  _puppetHit(amount, type, source, point, dir, quiet) {
    const g = this.game;
    g.net?.allies?.onPuppetDamage?.(this, amount, type, source);
    if (quiet || this._dot) return 0;
    const mul = this.def.dmgMul;
    const shown = amount * (mul && mul[type] !== undefined ? mul[type] : 1);
    if (!(shown > 0)) return 0;
    this.lastDamageTime = g.time.now;
    if (dir) this.lastHitDir.copy(dir); else if (source && source.position) this.lastHitDir.subVectors(this.position, source.position).setY(0).normalize();
    this.hitFlash = 1;
    this.flinch.addScaledVector(this.lastHitDir, clamp(shown / 25, 0.15, 1));
    const at = point || this.center;
    this._hitFx(at, dir, clamp(shown / 40, 0.25, 0.9));
    g.audio?.play?.(this.def.hitSound, at, { volume: clamp(shown / 40, 0.25, 0.8), pitch: 0.9 + Math.random() * 0.3 });
    if (source && (source === g.player || source.isLocal)) this._hitNumber(shown, type);
    return shown;
  }

  /** Hit feedback by body class (gore G8, src/gore/creatures.js: blood / ichor / chips / motes); plain burst without gore. */
  _hitFx(at, dir, k) {
    const gr = this.game.gore;
    if (gr && !gr.__null && typeof gr.hitFx === 'function') gr.hitFx(this, at, dir, k);
    else this.game.particles?.burst?.(this.def.hitBurst, at, k);
  }

  /** Puppet: the creature is gone on its owner's side. Crumbles into pieces without a kill event. */
  netGone(dead) {
    if (!this.alive) return;
    this.alive = false; this.hp = 0; this.deadT = 0; this.deathType = dead ? 'magic' : 'expire';
    if (this._numAcc > 0) this._flushNumber();
    try { this.onDeath(null, 'expire'); } catch (e) { /* ignore */ }
    this._shatter(null, null, dead ? 2.4 : 0.6);
  }

  /**
   * Is the actor shock-stunned this frame? Applies def.stunMax / stunImmune / stunInAttack, so lightning spam cannot
   * lock bosses or rivals. Sets this.stunned (read by subclasses such as Rival).
   */
  _stunStep(dt) {
    const st = this.status, def = this.def;
    if (this._stunImm > 0) this._stunImm -= dt;
    let on = st.shock > 0 && !(this._stunImm > 0) && (def.stunInAttack !== false || !this.attack);
    if (on) {
      this._stunT = (this._stunT || 0) + dt;
      if (this._stunT > (def.stunMax ?? Infinity)) on = false;
    }
    if (!on && this._stunT > 0) { this._stunT = 0; this._stunImm = def.stunImmune || 0; }
    this.stunned = on;
    return on;
  }

  _syncRoot(dt) {
    const root = this.rig.root, k = this.rising;
    root.pos.copy(this.position);
    if (k > 0) root.pos.y -= k * k * this.height * 0.98;
    root.ry = this.yaw;
  }

  _moveFixed(dt) {
    const t = this.game.terrain;
    if (t) this.position.y = t.heightAt(this.position.x, this.position.z);
    this.velocity.set(0, 0, 0);
    this._placeBody(false);
    this.center.set(this.position.x, this.position.y + this.height * this.def.aim, this.position.z);
  }

  _moveWalk(dt) {
    const g = this.game, st = this.status, def = this.def;
    const slow = (st.frozen > 0 ? 0.45 : 1);
    this.mvx = damp(this.mvx, this.wishX * slow, def.accel, dt);
    this.mvz = damp(this.mvz, this.wishZ * slow, def.accel, dt);
    let vx = this.mvx + this.extVel.x, vz = this.mvz + this.extVel.z;
    if (this.grounded && this.vy < 0) this.vy = -0.5;
    this.vy += g.physics.world.gravity.y * dt;
    if (this.vy < -40) this.vy = -40;
    if (this.extVel.y > 0) { this.vy = Math.max(this.vy, this.extVel.y); this.extVel.y = 0; this.grounded = false; }
    const kd = this.grounded ? 6 : 1.2;
    this.extVel.x = damp(this.extVel.x, 0, kd, dt); this.extVel.z = damp(this.extVel.z, 0, kd, dt);
    _mv.x = vx * dt; _mv.y = this.vy * dt; _mv.z = vz * dt;
    const cc = this.sys.cc;
    cc.computeColliderMovement(this.collider, _mv, RAPIER.QueryFilterFlags.EXCLUDE_SENSORS, CC_GROUPS);
    const m = cc.computedMovement(_out);
    this.grounded = cc.computedGrounded();
    if (this.grounded && this.vy < 0) this.vy = 0;
    this.position.x += m.x; this.position.y += m.y; this.position.z += m.z;
    this.velocity.set(m.x / dt, m.y / dt, m.z / dt);
    // stuck detection (walking into something that does not give way)
    const want = Math.hypot(this.wishX, this.wishZ) * slow;
    if (want > 0.6 && Math.hypot(this.velocity.x, this.velocity.z) < want * 0.25) this.stuckT += dt; else this.stuckT = Math.max(0, this.stuckT - dt * 2);
    this._turn(dt, slow);
    this._placeBody(false);
    this.center.set(this.position.x, this.position.y + this.height * def.aim, this.position.z);
    if (this.position.y < WORLD.killY) this.die(null, 'fall');
  }

  _moveFly(dt) {
    const g = this.game, st = this.status, def = this.def;
    const frozen = st.frozen > 0;
    const v = this.velocity;
    if (frozen) { v.x = damp(v.x, 0, 2, dt); v.z = damp(v.z, 0, 2, dt); v.y += g.physics.world.gravity.y * dt; }
    else { v.x = damp(v.x, this.wishX, def.accel, dt); v.y = damp(v.y, this.wishY, def.accel, dt); v.z = damp(v.z, this.wishZ, def.accel, dt); }
    const p = this.position;
    p.x += (v.x + this.extVel.x) * dt; p.y += (v.y + this.extVel.y) * dt; p.z += (v.z + this.extVel.z) * dt;
    this.extVel.multiplyScalar(Math.exp(-dt * 2.5));
    const floor = (g.terrain ? Math.max(g.terrain.heightAt(p.x, p.z), g.terrain.waterLevel) : 0) + (frozen ? 0 : 0.5);
    if (p.y < floor) { p.y = floor; if (v.y < 0) v.y = 0; if (this.extVel.y < 0) this.extVel.y = 0; }
    const lim = WORLD.size / 2 - 2;
    p.x = clamp(p.x, -lim, lim); p.z = clamp(p.z, -lim, lim);
    this._turn(dt, 1);
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * def.aim, p.z);
  }

  _turn(dt, slow) {
    const d = wrapPI(this.faceYaw - this.yaw), max = this.def.turn * slow * dt;
    this.yaw += clamp(d, -max, max);
  }

  // ------------------------------------------------------------------ statuses / elites / visuals
  _updateStatus(dt) {
    const st = this.status, g = this.game;
    if (!this.alive) return;
    if (st.burn > 0) {
      st.burn = Math.max(0, st.burn - dt);
      this._dot = true;
      if (g.worldFX) g.worldFX.damage(this, 6 * dt, 'fire', st.burnSource || null, null, null); else this.damage(6 * dt, 'fire', st.burnSource, null, null, true);
      this._dot = false;
      if (!this.alive) return;
      this.charLevel = Math.min(1, this.charLevel + dt * 0.22);
      // flames licking off the whole body (~24/s, sized to the actor so a burning brute reads at range), sparks, smoke
      let nf = dt * 24, n = nf | 0;
      if (Math.random() < nf - n) n++;
      if (n > 0) {
        nf = clamp(Math.sqrt(this.radius * this.height) / 0.85, 0.6, 3);
        BURN.size[0] = 0.18 * nf; BURN.size[1] = 0.38 * nf;
        for (; n > 0; n--) { this._bodyPoint(_v); g.particles?.emit?.('fire', _v, 1, BURN); }
      }
      if (Math.random() < dt * 5) { this._bodyPoint(_v); g.particles?.emit?.('ember', _v, 1, EMBER); }
      if (this.charLevel > 0.3 && Math.random() < dt * 1.5) { this._bodyPoint(_v); _v.y += this.height * 0.25; g.particles?.emit?.('smoke', _v, 1); }
    }
    if (st.frozen > 0) st.frozen = Math.max(0, st.frozen - dt);
    if (st.shock > 0) { st.shock = Math.max(0, st.shock - dt); if (Math.random() < dt * 14) g.particles?.burst?.('shockHit', this.center, 0.25); }
    if (st.wet > 0) {
      st.wet = Math.max(0, st.wet - dt * 0.1);
      if (st.wet > 0.3 && Math.random() < dt * 6) { this._bodyPoint(_v); g.particles?.emit?.('water', _v, 1, DRIP); }
    }
    if (this.barrier > 0) {
      this.barrier -= dt;
      if (Math.random() < dt * 3) g.vfx?.ring?.(this.center, null, { color: 0xffe9a8, radius: this.radius * 2.2, life: 0.45, width: 0.06 });
    }
    const t = g.terrain;
    if (t && !this.def.flying && t.isWater(this.position.x, this.position.z) && this.position.y < t.waterLevel + 0.2) { st.wet = 1; st.burn = 0; }
    // merged hit numbers of a rapid burst, then damage-over-time numbers (accumulated)
    if (this._numAcc > 0 && g.time.now - this._numLastT >= NUM_GAP) this._flushNumber();
    if (this._dotAcc >= 1) { this._dotT += dt; if (this._dotT > 0.6) { this._number(this._dotAcc, 'fire', 0.18); this._dotAcc = 0; this._dotT = 0; } }
  }

  /** Random point near the body surface (status particles: inside the body they would be hidden by the chunks). */
  _bodyPoint(out) {
    const a = Math.random() * 6.2832, r = this.radius * (0.8 + Math.random() * 0.3);
    out.copy(this.center);
    out.x += Math.cos(a) * r; out.y += (Math.random() - 0.4) * this.height * 0.75; out.z += Math.sin(a) * r;
    return out;
  }

  _applyElite(e = this.elite) {
    const rig = this.rig;
    for (const c of rig.chunks) {
      if (c.layer === 1) { c.tint.set(ELITES[e].color); continue; }
      if (e === 'armored') { c.tint.multiplyScalar(0.62).lerp(_colTmp.set(0x5a6878), 0.5); c.mat = 2; c.moss = 0; }
      else if (e === 'burning') { c.tint.multiplyScalar(0.55); c.glow = Math.max(c.glow, 1.3); c.moss = 0; }
      else if (e === 'freezing') { c.tint.lerp(_colTmp.set(0xbfe6ff), 0.45); c.moss = 0; }
      else if (e === 'shocking') c.tint.lerp(_colTmp.set(0x8f84b8), 0.35);
      else if (e === 'splitting') { c.tint.lerp(_colTmp.set(0x86a070), 0.3); c.moss = Math.max(c.moss, 0.67); }
    }
    rig.dirty = true;
  }

  _updateElite(dt) {
    const g = this.game, e = this.elite;
    this._eliteT -= dt;
    if (e === 'burning' && Math.random() < dt * 6) { _v.copy(this.center); _v.y += (Math.random() - 0.5) * this.height * 0.5; g.particles?.emit?.('ember', _v, 1, EMBER); }
    if (e === 'freezing' && Math.random() < dt * 5) { _v.copy(this.center); _v.y -= Math.random() * this.height * 0.5; g.particles?.emit?.('frost', _v, 1, EMBER); }
    if (e === 'shocking' && Math.random() < dt * 1.2) g.particles?.burst?.('shockHit', this.center, 0.3);
    if (this._eliteT > 0) return;
    this._eliteT = 0.8;
    if (e !== 'burning' && e !== 'freezing') return;
    const R = (e === 'burning' ? 2.3 : 3.2) * this.scale + this.radius;
    for (const c of g.combatants()) {
      if (c === this || !c.status || !g.isHostile(this, c)) continue;
      if (c.position.distanceTo(this.position) > R + (c.radius || 0.4)) continue;
      if (e === 'burning') { if (c.status.wet < 0.3) { c.status.burn = Math.max(c.status.burn, 1.6); c.status.burnSource = this; } }
      else { c.status.burn = 0; c.status.frozen = Math.max(c.status.frozen, 1.1); }
    }
    if (e === 'freezing') g.terrain?.paint?.(this.position.x, this.position.z, 2.2 * this.scale, 'frozen', 0.7, 'max');
  }

  _updateVisualState(dt) {
    if (this.hitFlash > 0) this.hitFlash = Math.max(0, this.hitFlash - dt * 6);
    this.flinch.multiplyScalar(Math.exp(-dt * 9));
    const st = this.status;
    const frost = this.eliteLook === 'freezing' ? 0.45 : clamp(st.frozen * 0.6, 0, 1);
    this.rig.setState(frost, this.charLevel, this.hitFlash, st.wet > 0.3 ? 1 : 0, st.burn > 0 ? 1 : 0);
  }

  // ------------------------------------------------------------------ telekinesis (held -> thrown)
  /** Telekinesis protocol (see src/magic/Telekinesis.js). hold === null is the "may I?" query. */
  tkGrab(hold) {
    if (hold === null) return this.grabbable;
    this.held = hold; this.thrown = false;
    this.wishX = this.wishY = this.wishZ = 0; this.mvx = this.mvz = 0;
    this.heldVel.set(0, 0, 0);
    this.setState('held');
    return true;
  }
  tkMove(targetPos, vel, dt) { this.heldVel.copy(vel); }
  tkRelease(vel, hold) {
    if (!this.held) return;
    this.thrower = this.held.owner || null;
    this.held = null; this.thrown = true;
    if (vel) this.velocity.copy(vel); else this.velocity.copy(this.heldVel).multiplyScalar(0.3);
    this.setState('thrown');
  }

  _updateHeld(dt) {
    const p = this.position, g = this.game;
    this.velocity.lerp(this.heldVel, Math.min(1, dt * 14));
    p.addScaledVector(this.velocity, dt);
    const floor = g.terrain ? g.terrain.heightAt(p.x, p.z) : -1e9;
    if (p.y < floor) p.y = floor;
    this.yaw += dt * 2.5;
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * this.def.aim, p.z);
  }

  _updateThrown(dt) {
    const g = this.game, p = this.position, v = this.velocity;
    v.y += g.physics.world.gravity.y * dt;
    const speed = v.length();
    _d.copy(v).multiplyScalar(1 / (speed || 1));
    let hitTarget = null, hitWorld = false;
    // combatants in the path
    if (speed > 2) {
      for (const c of g.combatants()) {
        if (c === this || c === this.thrower || !c.alive || c.isProp) continue;
        _v.copy(c.center || c.position);
        if (_v.distanceTo(this.center) < this.radius + (c.radius || 0.4) + 0.25) { hitTarget = c; break; }
      }
    }
    if (!hitTarget && speed > 0.5) {
      const h = g.physics.raycast(this.center, _d, speed * dt + this.radius, { groups: Q_WORLD });
      if (h) hitWorld = true;
    }
    p.addScaledVector(v, dt);
    const floor = g.terrain ? g.terrain.heightAt(p.x, p.z) : -1e9;
    if (p.y <= floor) { p.y = floor; hitWorld = true; }
    this.yaw += dt * 6;
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * this.def.aim, p.z);
    if (hitTarget || hitWorld) {
      this.thrown = false;
      this.onThrownImpact(speed, hitTarget);
      if (this.alive) { this.stagger = 0.7; this.vy = 0; this.extVel.set(v.x * 0.2, 0, v.z * 0.2); v.set(0, 0, 0); this.setState('idle'); }
    }
    if (p.y < WORLD.killY) { this._thrownVia = this; this._thrownViaT = g.time?.now ?? 0; this.die(this.thrower, 'fall'); }
  }

  /** Landing after a telekinesis throw: hurts whatever was hit and the thrown actor itself. */
  onThrownImpact(speed, target) {
    const g = this.game, by = this.thrower;
    if (speed < 3.5) return;
    g.particles?.burst?.('dustPuff', this.center, clamp(speed / 14, 0.3, 1));
    g.audio?.play?.('stone_hit', this.center, { volume: clamp(speed / 14, 0.3, 1) });
    g.pieces?.applyImpulseSphere?.(this.center, this.radius + 0.7, speed * 0.45, { owner: by, damage: speed * 1.5 });
    // 'via' stamps: a kill within ~0.2 s is reported as dealt by this thrown actor (Progress: thrown kills, golem toss)
    const now = g.time?.now ?? 0;
    this._thrownVia = this; this._thrownViaT = now;
    if (target) {
      const dmg = clamp((this.mass * speed - 60) * 0.12, 4, 45);
      target._thrownVia = this; target._thrownViaT = now;
      g.worldFX?.damage?.(target, dmg, 'impact', by, this.center, _d);
      _v.copy(_d).multiplyScalar(Math.min(this.mass * speed * 0.5, (target.mass || 80) * 7)); _v.y = Math.max(_v.y, 0);
      target.applyImpulse?.(_v);
    }
    const self = (speed - 3.5) * 5;
    if (g.worldFX && by && g.isHostile(by, this)) g.worldFX.damage(this, self, 'impact', by, this.center, _d);
    else this.damage(self, 'impact', null, this.center, _d);
  }

  // ------------------------------------------------------------------ Combatant interface
  getAimPoint(out) { return out.copy(this.center); }

  damage(amount, type = 'magic', source = null, point = null, dir = null, quiet = false) {
    if (!this.alive || this.invulnerable || !(amount > 0)) return 0;
    const g = this.game;
    if (source && source.team && source.team === this.team && source !== this && !g.friendlyFire) return 0;
    if (type === 'impact' && point && this.sys.isShove(point, this)) return 0;   // walked into resting rubble
    if (this.puppet) return this._puppetHit(amount, type, source, point, dir, quiet);
    if (this._stasis) { this._stasis.hit(amount, type, source, point); return 0; }   // frozen by a time spell: stored
    quiet = quiet || this._dot;
    const mul = this.def.dmgMul;
    if (mul && mul[type] !== undefined) amount *= mul[type];
    if (this.petrified) amount *= STONE_DMG[type] ?? 1;
    const e = this.elite;
    if (e === 'armored' && type !== 'cut' && type !== 'impact') {
      amount *= 0.12;
      if (!quiet && point) { g.particles?.burst?.('shockHit', point, 0.25, null, { color: 0xdde8ff }); g.audio?.play?.('ward_block', point, { volume: 0.35, pitch: 1.5 }); }
    } else if ((e === 'burning' && type === 'fire') || (e === 'freezing' && type === 'cold')) amount = 0;
    if (this.barrier > 0) amount *= 0.35;
    if (amount > 0) amount = this._mounted ? this._mountedHit(amount, type, source, point, dir) : this.absorb(amount, type, source, point, dir);
    if (!(amount > 0)) return 0;
    this.hp -= amount;
    this.lastDamageTime = g.time.now;
    if (source) this.lastAttacker = source;
    const st = this.status;
    if (this.petrified) { /* stone: no burning / freezing / stun */ }
    else if (type === 'fire' && !quiet && e !== 'burning') { st.burn = Math.max(st.burn, 2.5); st.burnSource = source; }
    if (this.petrified) { /* (statuses skipped) */ }
    else if (type === 'cold' && e !== 'freezing') { st.frozen = Math.max(st.frozen, 1.5); st.burn = 0; }
    if (type === 'shock' && !this.petrified) st.shock = Math.max(st.shock, 0.6);
    if (dir) this.lastHitDir.copy(dir); else if (source && source.position) this.lastHitDir.subVectors(this.position, source.position).setY(0).normalize();
    const local = source && (source === g.player || source.isLocal);
    if (!quiet) {
      this.hitFlash = 1;
      this.flinch.addScaledVector(this.lastHitDir, clamp(amount / 25, 0.15, 1));
      const at = point || this.center;
      this._hitFx(at, dir, clamp(amount / 40, 0.25, 0.9));
      g.audio?.play?.(this.def.hitSound, at, { volume: clamp(amount / 40, 0.25, 0.8), pitch: 0.9 + Math.random() * 0.3 });
      g.events.emit('damage', { target: this, amount, type, source, point });
      if (local) this._hitNumber(amount, type);
      this.onHit(amount, type, source);
    } else if (local) this._dotAcc += amount;
    if (this.hp <= 0) this.die(source, type);
    return amount;
  }

  /**
   * Damage number for a hit: the first hit of a burst shows at once; follow-up hits within NUM_GAP add up and show
   * as ONE number per NUM_GAP (flushed by _updateStatus / on death), so a 0.09 s arc tick no longer stacks a dozen
   * overlapping digits above the target. Big hits and a change of damage type show at once.
   */
  _hitNumber(amount, type) {
    const now = this.game.time.now;
    if (this._numAcc > 0 && (type !== this._numType || amount >= 30)) this._flushNumber();
    if (amount >= 30 || (this._numAcc === 0 && now - this._numLastT >= NUM_GAP)) {
      this._numLastT = now;
      this._number(amount, type, amount >= 30 ? 0.34 : 0.24);
      return;
    }
    this._numAcc += amount; this._numType = type;
  }

  _flushNumber() {
    const a = this._numAcc;
    this._numAcc = 0; this._numLastT = this.game.time.now;
    if (a > 0) this._number(a, this._numType, a >= 30 ? 0.34 : 0.24);
  }

  _number(amount, type, size) {
    _v3.copy(this.center); _v3.y = this.position.y + this.height + 0.25;
    const eye = this.game.rig?.head;
    if (eye) {
      // successive numbers alternate left / right of the target (as seen from the eye; the text grows with distance)
      _nv.subVectors(_v3, eye); const dist = Math.hypot(_nv.x, _nv.z) || 1;
      this._numSide = this._numSide > 0 ? -1 : 1;
      const k = (this._numSide * 0.5 * size * clamp(dist / 5, 1, 3.5)) / dist;
      _v3.x -= _nv.z * k; _v3.z += _nv.x * k;
    }
    this.game.vfx?.floatText?.(_v3, Math.max(1, Math.round(amount)), DMG_COLORS[type] || '#ffffff', size);
  }

  heal(amount) { if (this.alive) this.hp = Math.min(this.maxHp, this.hp + amount); }

  /** Knockback impulse in kg*m/s. */
  applyImpulse(imp) {
    if (!this.alive || this.def.fixed || this.puppet || this._mounted) return;
    if (this._stasis) { this._stasis.push(imp); return; }                 // frozen by a time spell: stored
    const inv = 1 / this.mass;
    this.extVel.x += imp.x * inv; this.extVel.z += imp.z * inv;
    const up = imp.y * inv;
    if (this.def.flying) this.extVel.y += up;
    else if (up > 0.5) { this.extVel.y = Math.min(12, Math.max(this.extVel.y, up)); this.grounded = false; }
    const cap = 16, l = Math.hypot(this.extVel.x, this.extVel.z);
    if (l > cap) { this.extVel.x *= cap / l; this.extVel.z *= cap / l; }
  }

  /**
   * A rift / blade passed through the body (worldFX.cut / rift / meleeBlade call this right after the 'cut' damage).
   * hit = { center, radius }: the finite blade region (optional for older callers).
   *  - dead (lethal cut): the rig shatters along the real plane (as before),
   *  - alive: limbs crossed by the plane inside the region are severed like building pieces (chunks beyond the plane
   *    fall as physical pieces, crossing chunks are sliced); the actor lives on without them (onLimbLost),
   *  - alive and no limb crossed: up to 3 loose outer stones on the cut are knocked off and sliced (as before).
   */
  onCut(plane, owner, hit = null) {
    if (!this.alive) {
      if (this._cutPending > 0 && !this._shattered) this._shatter(plane, owner || this.killer);
      return;
    }
    if (this.puppet) return;          // limbs are the owner's business: the 'cut' damage already went there
    const g = this.game;
    let severed = 0;
    try { severed = this._severLimbs(plane, owner, hit); } catch (e) { g.reportError(`actor ${this.type} sever`, e); }
    if (!this.alive) return;
    if (!severed) {
      let n = 0;
      for (const c of this.rig.chunks) {
        if (!c.alive || c.layer !== 0 || !c.loose || n >= 3) continue;
        chunkSpan(c, plane, this.scale);
        if (_lo > 0.15 || _hi < -0.15 || outsideBlade(c, hit, this.scale, 0.15)) continue;   // real shape near the cut
        _v.copy(plane.normal).multiplyScalar(plane.distanceToPoint(c.sp) >= 0 ? 2 : -2); _v.y += 1.5;
        const p = this.rig.detach(c, _v, null, owner);
        if (p) { try { g.pieces?.slicePiece?.(p, plane, { owner, separation: 1.5 }); } catch (e) { /* keep the whole piece */ } }
        n++;
      }
    }
    this._hitFx(this.center, plane.normal, 0.7);
  }

  // ------------------------------------------------------------------ limbs (dismemberment of chunk rigs)
  /**
   * Limbs of this actor, discovered from the rig (no per-type code needed):
   *   arms  : this.arms entries {sh, el|lo, ha, up?, s} or bones named sh* / shoulder* (+ their bone subtree)
   *   legs  : this.gait.legs {hip, upper, lower, foot}
   *   tails / horns: bones named tail* / horn* (+ subtree)
   *   the arm on the side of a 'shieldHold' bone is kind 'shield' (losing it drops the shield prop)
   * Returns [{ name, kind: 'arm'|'shield'|'leg'|'tail'|'horn', side: 'L'|'R'|'', chain: Bone[], depth: Map(bone -> i) }].
   */
  limbs() {
    if (this._limbs) return this._limbs;
    const out = [], rig = this.rig;
    if (!rig) return out;
    const kids = new Map();
    for (const b of rig.bones) { if (!b.parent) continue; let a = kids.get(b.parent); if (!a) kids.set(b.parent, a = []); a.push(b); }
    const make = (name, kind, side, chain) => {
      const depth = new Map();
      chain.forEach((b, i) => { if (b && !depth.has(b)) depth.set(b, i); });
      // bone subtrees hang off their chain bone (same depth)
      for (const [b, i] of [...depth]) {
        const st = [b];
        while (st.length) { const x = st.pop(); for (const c of kids.get(x) || []) if (!depth.has(c)) { depth.set(c, i); st.push(c); } }
      }
      out.push({ name, kind, side, chain: chain.filter(Boolean), depth });
    };
    const sideOf = (b, s) => ((s ?? (b.rest.x || 0)) < 0 ? 'L' : 'R');
    const used = new Set();
    if (Array.isArray(this.arms)) {
      for (const a of this.arms) {
        if (!a || !a.sh) continue;
        const side = sideOf(a.sh, a.s);
        make('arm' + side, 'arm', side, [a.sh, a.up, a.el || a.lo, a.lo, a.ha]);
        used.add(a.sh);
      }
    }
    for (const b of rig.bones) {
      if (used.has(b) || !b.parent) continue;
      if (/^(sh[LR]?|shoulder)$/.test(b.name) && !out.some((l) => l.kind === 'arm' && l.side === sideOf(b))) make('arm' + sideOf(b), 'arm', sideOf(b), [b]);
      else if (/^(tail|horn)/i.test(b.name) && !(b.parent && /^(tail|horn)/i.test(b.parent.name))) {
        const kind = /^tail/i.test(b.name) ? 'tail' : 'horn';
        make(kind + (out.filter((l) => l.kind === kind).length || ''), kind, '', [b]);
      }
    }
    const legs = this.gait?.legs || [];
    legs.forEach((l, i) => {
      const side = sideOf(l.hip || l.upper);
      const name = legs.length === 2 ? 'leg' + side : `leg${i}`;
      make(name, 'leg', side, [l.hip, l.upper, l.lower, l.foot]);
    });
    const shield = rig.bones.find((b) => b.name === 'shieldHold');
    if (shield) { const arm = out.find((l) => l.kind === 'arm' && l.side === sideOf(shield)); if (arm) arm.kind = 'shield'; }
    this._limbs = out;
    return out;
  }

  /** Name of the first limb with this name or kind (tests / AI), or null. */
  lostLimbAt(nameOrKind) {
    const l = this.limbs().find((x) => x.name === nameOrKind || x.kind === nameOrKind);
    return l ? l.name : null;
  }

  /** World centre of a limb's remaining chunks (out) or null. */
  limbPoint(name, out) {
    const l = this.limbs().find((x) => x.name === name);
    if (!l) return null;
    let n = 0; out.set(0, 0, 0);
    for (const c of this.rig.chunks) if (c.alive && c.layer === 0 && l.depth.has(c.bone)) { out.add(c.sp); n++; }
    return n ? out.multiplyScalar(1 / n) : null;
  }

  /** Sever every limb the plane crosses inside the blade region. Returns the number of limbs lost. */
  _severLimbs(plane, owner, hit) {
    const rig = this.rig, g = this.game;
    if (!rig || this.isProp) return 0;
    if (!this.lost) this.lost = new Set();
    let count = 0;
    const S = this.scale, tol = SEVER_TOL * S;
    for (const limb of this.limbs()) {
      if (this.lost.has(limb.name) || !this.alive) continue;
      // most proximal chain depth whose chunks the blade actually crosses
      let k = Infinity;
      for (const c of rig.chunks) {
        if (!c.alive || c.layer !== 0 || c.core) continue;      // gore G9 bone cores never decide where a limb is cut
        const dep = limb.depth.get(c.bone);
        if (dep === undefined || dep >= k) continue;
        chunkSpan(c, plane, S);
        if (_lo > -tol || _hi < tol) continue;                // the plane misses the chunk's real shape
        if (outsideBlade(c, hit, S)) continue;
        k = dep;
      }
      if (k === Infinity) continue;
      // the body side = side of the limb's root joint
      const root = limb.chain[0];
      const rootSide = plane.distanceToPoint(root.wp) >= 0 ? 1 : -1;
      const fall = [], cross = [];
      for (const c of rig.chunks) {
        if (!c.alive) continue;
        const dep = limb.depth.get(c.bone);
        if (dep === undefined || dep < k) continue;
        if (c.layer === 1) {                                  // eyes / gems on the lost part
          if (dep === k && plane.distanceToPoint(c.sp) * rootSide > 0) continue;
          rig.r.release(1, c.inst); c.inst = -1; c.alive = false; continue;
        }
        chunkSpan(c, plane, S);
        const lo = rootSide > 0 ? _lo : -_hi, hi = rootSide > 0 ? _hi : -_lo;   // signed toward the body side
        if (dep === k && lo > -tol) continue;                 // proximal part of the cut bone stays on the body
        (lo < -tol && hi > tol ? cross : fall).push(c);
      }
      if (!fall.length && !cross.length) continue;
      for (const c of [...fall, ...cross]) {
        const side = plane.distanceToPoint(c.sp) >= 0 ? 1 : -1;
        _v.copy(this.velocity).addScaledVector(plane.normal, side * 1.2);
        _v.y += 0.8;
        const p = rig.detach(c, _v, null, owner);
        if (p && cross.includes(c)) { try { g.pieces?.slicePiece?.(p, plane, { owner, separation: 1.4 }); } catch (e) { /* keep whole */ } }
      }
      // extra colliders (fists, ...) following bones of the lost part
      for (let i = rig.parts.length - 1; i >= 0; i--) { const dep = limb.depth.get(rig.parts[i].bone); if (dep !== undefined && dep >= k) rig.removePart(rig.parts[i]); }
      this.lost.add(limb.name);
      count++;
      { const gr = g.gore; const fk = gr && !gr.__null ? gr.modules?.fleshkit : null; if (fk) { try { fk.onStump(this, limb, k); } catch (e) { g.reportError('gore.onStump', e); } } }   // gore G9: bone stub
      rig.dirty = true;
      g.audio?.play?.(this.def.deathSound || 'stone_break', this.center, { volume: 0.6, pitch: 1.2 });
      g.events?.emit?.('actor:limb', { actor: this, limb: limb.name, kind: limb.kind, owner });
      try { this.onLimbLost(limb.name, limb, plane, owner); } catch (e) { g.reportError(`actor ${this.type} onLimbLost`, e); }
    }
    return count;
  }

  /**
   * Consequence of losing a limb (override per type). Default: an arm weakens the actor's attacks (×0.6 damage),
   * the shield arm also drops the shield prop, a leg slows the actor to ×0.45 (×0.8 with 4+ legs), losing both legs
   * of a biped (or all but one of a multi-legged walker) kills it, shattering the rest along the cut.
   */
  onLimbLost(name, limb, plane, owner) {
    const kind = limb ? limb.kind : (/^leg/.test(name) ? 'leg' : 'arm');
    if (kind === 'arm' || kind === 'shield') {
      this.dmgScale *= 0.6;
      if (kind === 'shield' && this.shield && this.shield.alive) this.shield.die(owner, 'drop');
    } else if (kind === 'leg') {
      const legs = this.limbs().filter((l) => l.kind === 'leg');
      const lostLegs = legs.filter((l) => this.lost.has(l.name)).length;
      if (lostLegs >= (legs.length <= 2 ? 2 : legs.length - 1)) {
        this.die(owner, 'cut');
        this._shatter(plane, owner);
        return;
      }
      this.speedMul = (this.speedMul ?? 1) * (legs.length > 2 ? 0.8 : 0.45);
      this.limp = 1;
    }
  }

  // ------------------------------------------------------------------ death
  die(source = null, type = 'magic') {
    if (!this.alive) return;
    const g = this.game;
    this.alive = false; this.hp = 0;
    this.killer = source; this.deathType = type; this.deadT = 0;
    if (this._numAcc > 0) this._flushNumber();          // the killing burst still shows its total
    this.held = null;                                 // telekinesis drops dead targets by itself
    if (!this.isProp) {
      const e = { target: this, source, type, victim: this, killer: source, actorType: this.type, elite: this.elite };
      if (this.petrified) e.stone = true;               // statue: stone debris, no gore
      // via = the telekinesis-thrown object (actor or piece) that dealt the killing blow, if it hit just now
      const via = this._thrownVia, now = g.time?.now ?? 0;
      if (via && now - this._thrownViaT <= 0.2 && now >= this._thrownViaT) e.via = via;
      this._thrownVia = null;
      g.events.emit('kill', e);
    }
    try { this.onDeath(source, type); this._split(); } catch (e) { g.reportError(`actor ${this.type} onDeath`, e); }
    if (type === 'cut') this._cutPending = 2;       // onCut(plane) arrives right after: split along the real plane
    else this._shatter(null, source);
  }

  /** Lifetime ran out (summons): crumble without a kill event. */
  expire() {
    if (!this.alive) return;
    this.alive = false; this.hp = 0; this.deadT = 0; this.deathType = 'expire';
    try { this.onDeath(null, 'expire'); } catch (e) { /* ignore */ }
    this._shatter(null, null, 0.6);
  }

  _shatter(plane, owner, burst = 2.4) {
    if (this._shattered) return;
    this._shattered = true; this._cutPending = 0;
    const g = this.game;
    if (this._hidden) this.setHidden(false);
    if (this.petrified) {                               // a statue breaks into stone, a little harder
      for (const c of this.rig.chunks) if (c.layer === 0) c.piece = 'stone';
      burst = Math.max(burst, 3);
    }
    _v2.copy(this.extVel).multiplyScalar(0.5).addScaledVector(this.lastHitDir, this.deathType === 'expire' ? 0 : 1.6);
    _v2.y = Math.max(0, _v2.y);
    const pieces = this.rig.shatter({ center: this.center, owner, plane, burst, vel: _v2 });
    { const gr = g.gore; const fk = gr && !gr.__null ? gr.modules?.fleshkit : null; if (fk && !this.petrified) { try { fk.onDeath(this, plane); } catch (e) { g.reportError('gore.viscera', e); } } }   // gore G9: viscera
    g.particles?.burst?.('dustPuff', this.center, clamp(this.radius * 1.6, 0.4, 1.6));
    this._hitFx(this.center, null, clamp(this.radius * 2, 0.5, 1.5));
    if (this.def.deathSound) g.audio?.play?.(this.def.deathSound, this.center, { volume: clamp(this.radius * 1.6, 0.5, 1), pitch: clamp(1.25 - this.height * 0.12, 0.6, 1.3) });
    this._removeBody();
    return pieces;
  }

  _removeBody() {
    if (this.body) { this.game.physics.removeBody(this.body); this.body = null; this.collider = null; }
  }

  /** Dead actors linger for a moment so their glow can fade. Returns true when the actor can be dropped. */
  updateDead(dt) {
    this.deadT += dt;
    if (this._cutPending > 0 && --this._cutPending <= 0 && !this._shattered) this._shatter(null, this.killer);
    if (!this._shattered) return false;
    const rig = this.rig;
    rig.fade = Math.max(0, 1 - this.deadT / 0.45);
    for (const c of rig.chunks) if (c.alive && c.layer === 1) c.gscale = 0.4 + 0.6 * rig.fade;
    rig.dirty = true;
    rig.update(0);
    return this.deadT > 0.5;
  }

  /** Remove without effects (actors.clear()). */
  dispose() {
    this.alive = false;
    this._removeBody();
    if (this.rig) this.rig.dispose();
  }

  // ------------------------------------------------------------------ AI helpers
  /** Nearest hostile combatant (keeps the current target unless another is clearly closer). */
  findTarget() {
    const g = this.game, sight = this.def.sight;
    let best = null, bd = sight * sight;
    for (const c of g.combatants()) {
      if (c === this || !c.alive || c.noTarget || !g.isHostile(this, c)) continue;
      let d = c.position.distanceToSquared(this.position);
      if ((c.status && c.status.veil > 0 && d > 16) || (this.status.blind > 0 && d > 9)) continue;   // spell veil 4 m / blind 3 m
      if (c === this.target) d *= 0.6;
      if (d < bd) { bd = d; best = c; }
    }
    for (let i = 0; i < decoys.length; i++) {          // mirror doubles / lures (allyAI.addDecoy)
      const c = decoys[i];
      if (!c.alive || c.noTarget || !g.isHostile(this, c)) continue;
      const p = c.position, dx = p.x - this.position.x, dy = p.y - this.position.y, dz = p.z - this.position.z;
      const d = (dx * dx + dy * dy + dz * dz) * (c === this.target ? 0.6 : 1) * (c.lure ?? 1);
      if (d < bd) { bd = d; best = c; }
    }
    this.target = best;
    this.targetDist = best ? Math.hypot(best.position.x - this.position.x, best.position.z - this.position.z) : Infinity;
    return best;
  }

  /** True when walking along (dx, dz) (unit) runs into a wall or water within the probe distance. */
  _probe(dx, dz) {
    const g = this.game, p = this.position, t = g.terrain, reach = this.radius + 1.3;
    if (t && !this.def.flying) {
      const wx = p.x + dx * reach * 1.5, wz = p.z + dz * reach * 1.5;
      if (!t.inside(wx, wz) || t.isWater(wx, wz)) return true;
    }
    _v.set(p.x, p.y + Math.min(this.height * 0.5, 1.1), p.z); _d.set(dx, 0, dz);
    return !!g.physics.raycast(_v, _d, reach, { groups: Q_STATIC });
  }

  /**
   * Walk along a direction with obstacle / water avoidance and separation from other actors.
   * Sets wishX / wishZ (m/s) and, unless keepFacing, faceYaw.
   */
  steer(dx, dz, speed, keepFacing = false) {
    if (this.speedMul !== undefined) speed *= this.speedMul;      // lost legs (onLimbLost)
    const l = Math.hypot(dx, dz);
    if (l < 1e-4 || speed <= 0) { this.wishX = this.wishZ = 0; return; }
    dx /= l; dz /= l;
    this.blocked = false;
    if (this.avoidT > 0) this.avoidT -= 1 / this.def.thinkHz;
    else if (this._probe(dx, dz)) {
      this.blocked = true;
      const first = this.avoidAng >= 0 ? 1 : -1;
      this.avoidAng = 0;
      for (const a of [0.85 * first, -0.85 * first, 1.6 * first, -1.6 * first, 2.5 * first]) {
        const c = Math.cos(a), s = Math.sin(a);
        if (!this._probe(dx * c + dz * s, -dx * s + dz * c)) { this.avoidAng = a; break; }
      }
      if (this.avoidAng === 0) this.avoidAng = 2.5 * first;
      this.avoidT = 0.5;
    } else this.avoidAng = this.avoidAng >= 0 ? 1e-6 : -1e-6;
    if (this.avoidT > 0 && Math.abs(this.avoidAng) > 1e-3) {
      const c = Math.cos(this.avoidAng), s = Math.sin(this.avoidAng), nx = dx * c + dz * s;
      dz = -dx * s + dz * c; dx = nx;
    }
    // separation
    let px = 0, pz = 0;
    const list = this.sys.list, fly = this.def.flying;
    for (let i = 0; i < list.length; i++) {
      const o = list[i];
      if (o === this || !o.alive || o.isProp || !o.def || o.def.flying !== fly) continue;
      const ox = this.position.x - o.position.x, oz = this.position.z - o.position.z, d = Math.hypot(ox, oz), r = this.radius + o.radius + 0.45;
      if (d < r && d > 1e-3) { const k = (r - d) / (r * d); px += ox * k; pz += oz * k; }
    }
    this.wishX = dx * speed + px * 2.2; this.wishZ = dz * speed + pz * 2.2;
    if (!keepFacing) this.faceYaw = Math.atan2(-dx, -dz);
  }

  stop() { this.wishX = this.wishY = this.wishZ = 0; }
  faceTarget(c = this.target) { if (c) this.faceYaw = Math.atan2(-(c.position.x - this.position.x), -(c.position.z - this.position.z)); }
  /** Unit forward vector (XZ) of the current yaw. */
  forward(out) { return out.set(-Math.sin(this.yaw), 0, -Math.cos(this.yaw)); }

  /** Line of sight to a combatant (terrain + static pieces block). */
  canSee(c, from = null) {
    if (!c) return false;
    const o = from || _v.set(this.position.x, this.position.y + this.height * 0.85, this.position.z);
    c.getAimPoint ? c.getAimPoint(_v2) : _v2.copy(c.center || c.position);
    _d.subVectors(_v2, o);
    const dist = _d.length();
    if (dist < 0.5) return true;
    _d.multiplyScalar(1 / dist);
    const h = this.game.physics.raycast(o, _d, dist - 0.4, { groups: Q_WORLD });
    return !h;
  }

  /** Predicted aim point for a projectile of `speed` fired from `origin` (leads moving targets). */
  leadPoint(c, origin, speed, out, k = 0.85) {
    c.getAimPoint ? c.getAimPoint(out) : out.copy(c.center || c.position);
    const v = c.velocity;
    if (v && speed > 0) { const t = Math.min(1.6, out.distanceTo(origin) / speed); out.x += v.x * t * k; out.z += v.z * t * k; }
    return out;
  }

  /**
   * Launch velocity to hit `to` from `origin` with a projectile of `speed` under gravity x gMul (low arc; falls back
   * to a 45 degree lob when out of range). Returns the flight time (s).
   */
  ballisticVel(origin, to, speed, gMul, out) {
    const g = Math.abs(this.game.physics.world.gravity.y) * gMul;
    _d.subVectors(to, origin);
    const dy = _d.y; _d.y = 0;
    const d = _d.length() || 1e-3;
    _d.multiplyScalar(1 / d);
    if (g < 1e-3) { out.subVectors(to, origin).normalize().multiplyScalar(speed); return d / speed; }
    const v2 = speed * speed, disc = v2 * v2 - g * (g * d * d + 2 * dy * v2);
    const ang = disc >= 0 ? Math.atan2(v2 - Math.sqrt(disc), g * d) : Math.PI / 4;
    const ch = Math.cos(ang) * speed;
    out.copy(_d).multiplyScalar(ch); out.y = Math.sin(ang) * speed;
    return d / Math.max(0.1, ch);
  }

  /** Melee hit on a combatant: damage, knockback, elite on-hit effects. */
  meleeHit(target, amount, knock = 5, point = null) {
    const g = this.game;
    _d.subVectors(target.position, this.position).setY(0);
    if (_d.lengthSq() < 1e-6) this.forward(_d); else _d.normalize();
    const at = point || (target.getAimPoint ? target.getAimPoint(_v) : _v.copy(target.center || target.position));
    const applied = g.worldFX ? g.worldFX.damage(target, amount * this.dmgScale, 'impact', this, at, _d) : target.damage(amount * this.dmgScale, 'impact', this, at, _d);
    _v2.copy(_d).multiplyScalar(knock * (target.mass || 80)); _v2.y = knock * 0.35 * (target.mass || 80);
    target.applyImpulse?.(_v2);
    if (applied > 0 && target.status) {
      if (this.elite === 'burning' && target.status.wet < 0.3) { target.status.burn = Math.max(target.status.burn, 3); target.status.burnSource = this; }
      if (this.elite === 'freezing') target.status.frozen = Math.max(target.status.frozen, 1.8);
      if (this.elite === 'shocking') { g.worldFX?.damage?.(target, 6 * this.dmgScale, 'shock', this, at, _d); g.particles?.burst?.('shockHit', at, 0.6); }
    }
    g.audio?.play?.('punch', at, { volume: 0.9, pitch: 0.8 });
    return applied;
  }

  /** Children for the 'splitting' elite (call from onDeath). */
  _split() {
    if (this.elite !== 'splitting' || this.deathType === 'expire') return;
    for (let i = 0; i < 2; i++) {
      _v.copy(this.position); _v.x += (i ? 0.7 : -0.7) * this.radius * 2; _v.z += (Math.random() - 0.5) * 0.6;
      this.sys.spawn(this.type, _v, { team: this.team, level: this.level, scale: this.scale * 0.62, yaw: this.yaw, hpScale: 0.6, summoner: this.summoner });
    }
  }
}

const _colTmp = new THREE.Color();
export { _plane as tmpPlane };
