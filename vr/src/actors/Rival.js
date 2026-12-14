// Rival 魔導士: an AI mage that fights with the SAME spells as the player. It owns a SpellCaster driven by two
// VirtualHands (src/magic/SpellCaster.js): the behaviour tree decides WHAT to cast, a per-hand motion script decides
// HOW the hand moves (charge + push-throw, point-and-tap, swing for 断弧 rift, aim at the ground for earth / summon /
// meteor, raise a ward toward an incoming projectile, telekinesis grab-and-throw). Those hands are also the IK
// targets of the realistic human avatar (game.avatars, CONTRACTS §14), so the body visibly performs every cast.
//
//   actors.spawn('rival', pos, { team: 'rival', rivalId, difficulty 0..1, name, yaw, closeUp })
//   closeUp: the avatar's close-up (LOD0) textures load at once (avatars.create closeUp; the duel rival)
//   rival.passive = true | rival.setPassive(b)   stand down (duel countdowns / after the bell)
//   rival.avatar (Avatar | null)   rival.caster (SpellCaster)   rival.hands {left, right} (VirtualHand)
//   rival.mana / maxMana / spendMana(c)   rival.ult / addUlt(v)   rival.entry (ladder data, src/actors/rivals.js)
//   rival.lost (Set of severed avatar parts)   rival.armLost(side)
//
// Behaviour (think at 8 Hz): keep a 12–25 m band (personality), strafe, slip behind cover (line of sight to static
// pieces) while mana recovers, dodge telegraphed hits (rift blades: step out of the blade plane / jump a flat blade),
// raise a ward toward incoming hostile projectiles (late raise = parry, chance grows with difficulty), throw debris
// with telekinesis, earth walls when hurt, combos (frost -> lightning on a wet / frozen target, gravity -> fireball
// into the well). Without an avatar system a simple robed chunk figure stands in (it switches to the avatar as soon
// as game.avatars.create returns one). Cuts go through game.sever.handleCut (a severed arm disables that hand; both
// arms gone -> it rams or flees); with dismemberment off / no sever system it dissolves (avatar.die()).
import * as THREE from 'three';
import { Actor, Q_STATIC } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { VirtualHand } from '../magic/SpellCaster.js';
import { traceThreat } from '../magic/trace.js';
import { clamp, damp, wrapPI } from '../core/math.js';
import { RIVALS, GENERIC_RIVAL, rivalById } from './rivals.js';
import { applyLoadout, equipKit, kitThink, kitStartGuard, kitReact, kitPose, attachKitModels, detachKitModels } from './rivalScripts.js';

const SIDES = ['right', 'left'];
const SGN = { right: 1, left: -1 };
const ARM_PARTS = { right: ['upperArmR', 'forearmR', 'handR'], left: ['upperArmL', 'forearmL', 'handL'] };
const LEG_PARTS = ['thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR'];
/** gore G7: a part of BOTH leg chains is lost. */
const legsLost = (L) => (L.has('thighL') || L.has('shinL') || L.has('footL')) && (L.has('thighR') || L.has('shinR') || L.has('footR'));
const CORE = ['fireball', 'lightning', 'frost', 'gust', 'rift', 'earth', 'gravity', 'ward', 'summon', 'meteor'];
const SHOULDER_H = 1.42, CHEST_H = 1.25, EYE_H = 1.62;
const lerp = (a, b, t) => a + (b - a) * t;
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const pick = (arr) => (arr && arr.length ? arr[(Math.random() * arr.length) | 0] : null);

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3();
const _f = new THREE.Vector3(), _r = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _aim = new THREE.Vector3(), _sh = new THREE.Vector3(), _pole = new THREE.Vector3();
const _sd = new THREE.Vector3(), _sr = new THREE.Vector3(), _s0 = new THREE.Vector3(), _s1 = new THREE.Vector3();

export class Rival extends Actor {
  static def = {
    ...Actor.def, name: '魔導士', hp: 120, radius: 0.34, height: 1.78, mass: 75, speed: 4.6, accel: 9, turn: 7,
    team: 'rival', thinkHz: 8, sight: 90, rise: 0, grabbable: false, glow: 0xff7a5a, aim: 0.72,
    hitBurst: 'bloodless', hitSound: 'hurt', deathSound: null,
    stunImmune: 1.5,
    pvpCaps: true,   // spell statuses (src/arsenal/lib/status.js): same caps as a human player (root 1.2 s, daze 0.6 s ...)
  };

  static prepare(lib) {
    // robed stand-in figure (only used while no avatar system is available)
    const C = { round: 0.75, rough: 0.02, soft: 0.8 };
    lib.define('rv.robe', gen.slab(0.62, 1.02, 0.46, { bevel: 0.4, taper: 0.5, jitter: 0.04, seed: 301 }), C);
    lib.define('rv.torso', gen.boulder(0.21, 0.26, 0.14, { n: 14, jitter: 0.08, seed: 302 }), C);
    lib.define('rv.head', gen.boulder(0.1, 0.125, 0.11, { n: 14, jitter: 0.05, seed: 303 }), C);
    lib.define('rv.hood', gen.plate(0.3, 0.36, 0.05, { bow: 0.5, taper: 0.7, seed: 304 }), C);
    lib.define('rv.mantle', gen.plate(0.54, 0.24, 0.05, { bow: 0.4, seed: 305 }), C);
    lib.define('rv.sleeve', gen.prism(0.3, 0.06, 0.085, { seed: 306, sides: 7 }), C);
    lib.define('rv.hand', gen.boulder(0.045, 0.06, 0.03, { n: 10, jitter: 0.06, seed: 307 }), C);
  }

  constructor(sys, type, pos, opts = {}) {
    const entry = rivalById(opts.rivalId) || (opts.rivalId === undefined && typeof opts.rival === 'number' ? RIVALS[opts.rival] : null) || null;
    super(sys, type, pos, { ...opts, name: opts.name || entry?.name || undefined, instant: true });
    this.entry = entry || GENERIC_RIVAL;
    this.kit = null;                        // sandbox fighter kit (opts.loadout, rivalScripts.js)
    if (opts.loadout && typeof opts.loadout === 'object') applyLoadout(this, opts.loadout);
    this.ladderIndex = entry ? RIVALS.indexOf(entry) : -1;
    const d = this.difficulty = clamp(opts.difficulty ?? this.entry.difficulty ?? 0.5, 0, 1);
    this.pers = { aggression: 0.5, defence: 0.5, mobility: 0.5, trickery: 0.4, ...(this.entry.personality || {}) };
    this.maxHp = this.hp = Math.round((95 + 85 * d) * (opts.hpScale ?? 1));
    this.maxMana = 100; this.mana = 100; this.manaRegen = 11 + 9 * d; this.lastManaSpend = -9;
    this.ult = 0; this.infiniteMana = false;
    this.passive = false;
    this.lost = this.lost instanceof Set ? this.lost : new Set();
    this.home = new THREE.Vector3().copy(pos);
    this.avatar = null; this.placeholder = []; this.closeUp = !!opts.closeUp;
    this.hands = { right: new VirtualHand('right'), left: new VirtualHand('left') };
    this.handCur = { right: new THREE.Vector3(), left: new THREE.Vector3() };
    this.handInit = false;
    this.action = { right: null, left: null };
    this.cd = Object.create(null);          // spell id -> game time when it may be used again (AI pacing)
    this.nextCast = 0.8 + (1 - d) * 0.8;    // game time of the next offensive decision
    this.strafeDir = Math.random() < 0.5 ? 1 : -1; this.strafeT = 0;
    this.react = null; this.dodgeCd = 0; this.wardCd = 0;
    this.cover = null; this.coverT = 0;
    this.combo = null;                      // { id, at (time), point }
    this.lastSay = -9; this.ramCd = 0; this._avatarRetry = 2;
    this._handObj = { right: { pos: this.hands.right.pos, quat: this.hands.right.quat }, left: { pos: this.hands.left.pos, quat: this.hands.left.quat } };
    this._unsub = [];
    this._dissolveT = 0; this._sliced = false;
  }

  // ------------------------------------------------------------------ construction
  build() {
    const g = this.game, rig = this.rig, R = rig.root;
    this.pelvis = rig.bone('pelvis', R, 0, 0.95, 0);
    this.chest = rig.bone('chest', this.pelvis, 0, 0.32, 0);
    this.headB = rig.bone('head', this.chest, 0, 0.36, 0);   // (not `head`: spells read owner.head as a Vector3)
    // avatar (realistic human) or the robed stand-in
    this._tryAvatar();
    if (!this.avatar) this._buildPlaceholder();
    // caster with virtual hands
    this.caster = g.spells?.createCaster?.(this, { hands: this.hands }) || null;
    const lo = this.loadout = (this.entry.loadout || CORE).filter((id) => g.spells?.defs?.has?.(id));
    if (this.caster) {
      const first = lo.find((id) => id !== 'ward') || lo[0];
      if (first) this.caster.setSpell('right', first);
      if (lo.includes('ward')) this.caster.setSpell('left', 'ward'); else if (lo[1]) this.caster.setSpell('left', lo[1]);
      if (this.kit) equipKit(this);         // held weapons of a fighter kit
    }
    // ult charge from damage dealt, and telegraphs of hostile casts (rift blades) to dodge
    const ev = g.events;
    if (ev?.on) {
      this._unsub.push(ev.on('damage', (e) => { if (e && e.source === this && e.target !== this && e.amount > 0) this._onDealt(e); }));
      this._unsub.push(ev.on('spell:cast', (e) => this._onHostileCast(e)));
      this._unsub.push(ev.on('kill', (e) => { const v = e && (e.victim || e.target); if (this.alive && v && v === this.target && v.kind === 'player') this._say('win', 1); }));
    }
    // arrival effect (a human does not rise out of the ground)
    const col = new THREE.Color(this.entry.color || '#ff7a5a').getHex();
    g.vfx?.runeCircle?.(this.position, null, 1.3, 1.2, col);
    g.particles?.burst?.('magicSparkle', _v.copy(this.position).setY(this.position.y + 1), 0.8, null, { color: col });
  }

  _tryAvatar() {
    const av = this.game.avatars;
    if (!av || typeof av.create !== 'function' || av.__null) return null;
    const e = this.entry, presets = Array.isArray(av.presets) ? av.presets : null;
    let preset;
    if (presets && presets.length) {
      const i = this.ladderIndex >= 0 ? this.ladderIndex : (this.id.charCodeAt(this.id.length - 1) % presets.length);
      const p = presets[i % presets.length];
      preset = p && typeof p === 'object' ? p.id : p;
      const ap = e.avatarPreset;            // fighter kits: a preset id or index ('random' keeps the pick above)
      if (Number.isInteger(ap)) { const q = presets[ap % presets.length]; preset = q && typeof q === 'object' ? q.id : q; } else if (typeof ap === 'string' && ap !== 'random') preset = ap;
    }
    let a = null;
    try { a = av.create({ preset, colors: e.colors ? { ...e.colors } : undefined, name: this.name, closeUp: this.closeUp }) || null; } catch (err) { this.game.reportError('rival.avatar', err); a = null; }
    if (!a) return null;
    this.avatar = a;
    if (this.placeholder.length) this._dropPlaceholder();
    try { a.setTransform?.(this.position, this.yaw); a.expression?.('neutral', 1); } catch (err) { this.game.reportError('rival.avatar', err); }
    return a;
  }

  /** Simple robed figure from chunks (stand-in while no avatar system exists). */
  _buildPlaceholder() {
    const rig = this.rig, e = this.entry, c = e.colors || {};
    const prim = new THREE.Color(c.primary || '#3a2a3a'), sec = new THREE.Color(c.secondary || '#e8dcd0'), acc = new THREE.Color(e.color || '#ff7a5a');
    const cloth = (col, k = 1, o = {}) => ({ tint: col.clone().multiplyScalar(k), mat: MAT.WOOD, piece: 'wood', glow: 0.05, ...o });
    const P = this.placeholder;
    P.push(rig.add(this.pelvis, 'rv.robe', 0, -0.44, 0, 0, 0, 0, cloth(prim, 1, { lag: 0.02 })));
    P.push(rig.add(this.chest, 'rv.torso', 0, 0.02, 0, 0, 0, 0, cloth(prim, 1.1)));
    P.push(rig.add(this.chest, 'rv.mantle', 0, 0.2, 0.02, -0.25, 0, 0, cloth(sec, 0.85)));
    P.push(rig.add(this.headB, 'rv.head', 0, 0.02, 0, 0, 0, 0, { tint: 0xd8b49a, mat: MAT.STONE, glow: 0 }));
    P.push(rig.add(this.headB, 'rv.hood', 0, 0.06, 0.04, -0.15, Math.PI, 0, cloth(prim, 0.8)));
    P.push(rig.glow(this.headB, 'fx.eye', -0.04, 0.03, -0.1, acc.getHex(), { level: 1.4 }));
    P.push(rig.glow(this.headB, 'fx.eye', 0.04, 0.03, -0.1, acc.getHex(), { level: 1.4 }));
    P.push(rig.glow(this.chest, 'fx.gem', 0, 0.08, -0.15, acc.getHex(), { level: 1.6, rx: -1.57, s: 0.5 }));
    this.arms = {};
    for (const side of SIDES) {
      const s = SGN[side];
      const sh = rig.bone('shoulder', this.chest, 0.2 * s, 0.16, 0);
      const up = rig.bone('upperArm', rig.root), lo = rig.bone('forearm', rig.root), ha = rig.bone('hand', rig.root);
      up.manual = lo.manual = ha.manual = true;
      P.push(rig.add(up, 'rv.sleeve', 0, 0, 0, 0, 0, 0, cloth(prim, 0.95)));
      P.push(rig.add(lo, 'rv.sleeve', 0, 0, 0, 0, 0, 0, cloth(sec, 0.8, { s: 0.95 })));
      P.push(rig.add(ha, 'rv.hand', 0, -0.03, 0, 0, 0, 0, { tint: 0xd8b49a, glow: 0 }));
      P.push(rig.glow(ha, 'fx.orb', 0, -0.06, 0, acc.getHex(), { s: 0.07, mode: GLOW.HALO, level: 0.5 }));
      this.arms[side] = { sh, up, lo, ha };
    }
    rig.solvers.push(() => {
      if (!this.placeholder.length) return;
      for (const side of SIDES) {
        const a = this.arms[side];
        if (this.armLost(side)) { a.ha.wp.set(0, -999, 0); a.up.wp.copy(a.sh.wp); a.lo.wp.copy(a.sh.wp); continue; }
        // elbows point down, out and back
        const sy = Math.sin(this.yaw), cy = Math.cos(this.yaw), o = 0.55 * SGN[side];
        _pole.set(cy * o + sy * 0.35, -0.75, -sy * o + cy * 0.35).normalize();
        rig.solveLimb(a.up, a.lo, a.ha, a.sh.wp, this.handCur[side], _pole, 0.3, 0.3, this.hands[side].quat);
      }
    });
  }

  _dropPlaceholder() {
    const rig = this.rig;
    for (const c of this.placeholder) { if (c.inst >= 0) rig.r.release(c.layer, c.inst); c.inst = -1; c.alive = false; }
    this.placeholder.length = 0;
  }

  // ------------------------------------------------------------------ combatant extras (mana / ult / passive)
  spendMana(cost) {
    if (this.infiniteMana || cost <= 0) return true;
    if (this.mana < cost) return false;
    this.mana -= cost; this.lastManaSpend = this.game.time.now;
    return true;
  }
  addUlt(v) { this.ult = clamp(this.ult + v, 0, 1); }

  setPassive(b) {
    this.passive = !!b;
    if (this.passive) this._standDown();
  }
  /** Sandbox AI freeze (Actor.aiPaused) = stand down like a duel countdown. */
  onAiPaused(on) { this.setPassive(on); }

  _standDown() {
    for (const s of SIDES) this._endAction(s);
    try { this.caster?.cancelAll?.(); } catch (e) { /* ignore */ }
    this.react = null; this.combo = null;
    this.stop();
  }

  armLost(side) { const L = this.lost; for (const p of ARM_PARTS[side]) if (L.has(p)) return true; return false; }
  legLost() { for (const p of LEG_PARTS) if (this.lost.has(p)) return true; return false; }
  /** Hook shared with the sever system: a limb (avatar part) was cut off. */
  onLimbLost(name) {
    this.lost.add(name);
    // stand-in chunk rig (no avatar): Actor._severLimbs names the limbs 'armR' / 'armL' -> map them to avatar parts
    if (name === 'armR' || name === 'armL') for (const p of ARM_PARTS[name === 'armR' ? 'right' : 'left']) this.lost.add(p);
    for (const side of SIDES) if (this.armLost(side)) { this._endAction(side); this.hands[side].connected = false; }
    this.avatar?.expression?.('pain', 1);
    if (this.armLost('right') && this.armLost('left')) this._say('low');
    // gore G7 limb-loss behaviour (design 2.10): both legs lost -> it falls (lethal, becomes a corpse)
    if (this.alive && legsLost(this.lost)) { try { this.die(this.lastAttacker || null, 'cut'); this._cutPending = 0; this._shatter(null, this.lastAttacker || null); } catch (e) { this.game.reportError('rival.legs', e); } }
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    super.update(dt);
    if (!this.alive) return;
    const now = this.game.time.now;
    if (now - this.lastManaSpend > 0.6) this.mana = Math.min(this.maxMana, this.mana + this.manaRegen * dt);
    if (!this.passive) this.addUlt(dt * 0.004 * (0.5 + this.difficulty));
    if (!this.avatar) { this._avatarRetry -= dt; if (this._avatarRetry <= 0) { this._avatarRetry = 3; this._tryAvatar(); } }
    if (this.kit && !this._kitModels && this.avatar) attachKitModels(this);   // held kit weapons, also while frozen
    // gore G7: both arms lost -> it bleeds out (6 % maxHp / s: dead within 17 s; no helpless body is kept alive)
    if (this.armLost('right') && this.armLost('left') && !this.invulnerable) {
      this.hp -= this.maxHp * 0.06 * dt;
      if (this.hp <= 0) { this.hp = 0; this.die(this.lastAttacker || null, 'magic'); return; }
    }
    this._driveHands(dt);
    this._driveAvatar(dt);
  }

  think(dt) {
    const g = this.game, now = g.time.now;
    if (this.dodgeCd > 0) this.dodgeCd -= dt;
    if (this.wardCd > 0) this.wardCd -= dt;
    if (this.passive) { this.stop(); if (this.target) this.faceTarget(); return; }
    const tg = this.findTarget();
    if (!tg) { this._wander(); return; }
    const dist = this.targetDist;
    this._scanThreats(now);
    // both arms gone: ram (or flee when nearly dead)
    if (this.armLost('right') && this.armLost('left')) { this._noArms(tg, dist); return; }
    if (this.kit && kitThink(this, tg, dist, now)) return;      // fighter kit: generic archetype scripts
    this._move(tg, dist, now);
    if (now >= this.nextCast && !this.action.right && !this.action.left) this._decide(tg, dist, now);
    else if (now >= this.nextCast) {
      // one hand busy (ward / tk): the other may still attack
      const free = SIDES.find((s) => !this.action[s] && !this.armLost(s));
      if (free && (this.action.right?.id === 'ward' || this.action.left?.id === 'ward')) this._decide(tg, dist, now, free);
    }
  }

  act(dt) {
    const now = this.game.time.now;
    const r = this.react;
    if (r && now >= r.at) {
      this.react = null;
      if (!this.passive) this._doReact(r);
    }
  }

  // ------------------------------------------------------------------ movement
  _wander() {
    const dh = Math.hypot(this.home.x - this.position.x, this.home.z - this.position.z);
    if (dh > 4) this.steer(this.home.x - this.position.x, this.home.z - this.position.z, this.def.speed * 0.5); else this.stop();
  }

  _move(tg, dist, now) {
    const P = this.pers, sp = this.def.speed * (this.legLost() ? 0.45 : 1);
    const near = lerp(14, 10, P.aggression), far = lerp(25, 17, P.aggression);
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, l = Math.hypot(dx, dz) || 1;
    const fx = dx / l, fz = dz / l;
    this.strafeT -= 1 / this.def.thinkHz;
    if (this.strafeT <= 0 || this.blocked) { this.strafeT = 1.2 + Math.random() * 2.2; if (Math.random() < 0.6 || this.blocked) this.strafeDir *= -1; }
    // casting plants the feet
    const casting = this._castingSlow();
    // cover while mana recovers (defensive mages)
    if (this.mana < 28 && P.defence > 0.4 && now > this.coverT) { this.coverT = now + 1.5; this.cover = this._findCover(tg); }
    if (this.mana > 70) this.cover = null;
    let mx = 0, mz = 0;
    if (this.cover) {
      mx = this.cover.x - this.position.x; mz = this.cover.z - this.position.z;
      if (Math.hypot(mx, mz) < 0.8) { mx = mz = 0; }
    } else {
      const want = dist > far ? 1 : dist < near ? -1 : 0;
      const strafe = 0.45 + 0.55 * P.mobility;
      mx = fx * want + -fz * this.strafeDir * strafe;
      mz = fz * want + fx * this.strafeDir * strafe;
      // stay near the arena centre
      const hx = this.home.x - this.position.x, hz = this.home.z - this.position.z, hd = Math.hypot(hx, hz);
      if (hd > 22) { mx += hx / hd * 1.2; mz += hz / hd * 1.2; }
    }
    const k = casting ? 0.22 : 1;
    if (Math.hypot(mx, mz) < 0.05) this.stop();
    else this.steer(mx, mz, sp * k * (this.cover ? 1 : 0.8 + 0.2 * P.mobility), true);
    this.faceTarget(tg);
  }

  _castingSlow() {
    for (const s of SIDES) { const a = this.action[s]; if (a && (a.kind === 'charge' || a.kind === 'swing' || a.kind === 'ground' || a.kind === 'cone')) return true; }
    return false;
  }

  /** A spot within ~6 m that a static piece hides from the target (null when none). */
  _findCover(tg) {
    const g = this.game, ph = g.physics;
    if (!ph?.raycast) return null;
    tg.getAimPoint ? tg.getAimPoint(_v2) : _v2.copy(tg.center || tg.position);
    let best = null, bd = Infinity;
    const base = Math.random() * 6.283;
    for (let i = 0; i < 8; i++) {
      const a = base + i * 0.785, x = this.position.x + Math.cos(a) * 5, z = this.position.z + Math.sin(a) * 5;
      const t = g.terrain;
      if (t && (!t.inside(x, z) || t.isWater(x, z))) continue;
      _p.set(x, (t ? t.heightAt(x, z) : this.position.y) + 1.2, z);
      _d.subVectors(_p, _v2); const L = _d.length(); _d.multiplyScalar(1 / L);
      const h = ph.raycast(_v2, _d, L - 0.6, { groups: Q_STATIC });
      if (!h) continue;
      const dd = Math.hypot(x - this.position.x, z - this.position.z);
      if (dd < bd) { bd = dd; best = { x, z }; }
    }
    return best;
  }

  _noArms(tg, dist) {
    // gore G7 (design 2.10): without arms it stops attacking and backs away while it bleeds out (see update)
    const sp = this.def.speed * (this.legLost() ? 0.45 : 0.6);
    this.steer(this.position.x - tg.position.x, this.position.z - tg.position.z, dist < 14 ? sp : 0);
    this.faceTarget?.();
  }

  // ------------------------------------------------------------------ threats / reactions
  _scanThreats(now) {
    if (this.react) return;
    const g = this.game, list = g.projectiles?.list;
    if (!Array.isArray(list)) return;
    const c = this.center;
    let best = null, bt = 1.1;
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.alive || p.parked || !p.owner || p.owner === this || !g.isHostile(this, p.owner)) continue;
      const v = p.vel, s2 = v.lengthSq();
      if (s2 < 9) continue;
      _d.subVectors(c, p.pos);
      const t = _d.dot(v) / s2;
      if (t < 0 || t > bt) continue;
      _v.copy(p.pos).addScaledVector(v, t);
      if (_v.distanceTo(c) > 1.2 + (p.radius || 0.2) + (p.explode ? 0.8 : 0)) continue;
      bt = t; best = p;
    }
    if (best) this._threat(now, bt, best.vel, false, best.pos);
  }

  /** Telegraphed hostile casts (rift blades are effects, not projectiles). */
  _onHostileCast(e) {
    if (!this.alive || this.passive || !e || !e.owner || e.owner === this || !this.game.isHostile(this, e.owner)) return;
    if (e.spellId !== 'rift' && e.spellId !== 'crosscut') return;
    if (e.extra && e.extra.tc) {                      // traced rift: dodge only when a drawn panel really reaches us
      const eta = traceThreat(e, this.center, (this.radius || 0.4) + 0.6, _v2);
      if (eta >= 0) this._threat(this.game.time.now, eta, e.dir, true, e.origin, _v2);
      return;
    }
    _d.subVectors(this.center, e.origin);
    const t = _d.dot(e.dir);
    if (t < 0 || t > 45) return;
    _v.copy(e.origin).addScaledVector(e.dir, t);
    if (_v.distanceTo(this.center) > 4) return;
    const ex = e.extra || {};
    const n = ex.n ? _v2.fromArray(ex.n) : _v2.set(0, 1, 0);
    this._threat(this.game.time.now, t / 38, e.dir, true, e.origin, n);
  }

  _threat(now, eta, dir, blade, from, normal = null) {
    if (this.react) return;
    const d = this.difficulty, P = this.pers;
    const delay = lerp(0.38, 0.07, d) * (0.7 + Math.random() * 0.6);
    const canWard = this.loadout.includes('ward') && this.mana > 10 && this.wardCd <= 0 && (!this.armLost('left') || !this.armLost('right'));
    let kind = null;
    const skill = 0.25 + 0.75 * d;
    if (Math.random() > skill) return;                         // did not notice
    if (canWard && Math.random() < 0.35 + 0.6 * P.defence) kind = 'ward';
    else if (this.dodgeCd <= 0 && Math.random() < 0.3 + 0.7 * P.mobility) kind = 'dodge';
    else if (canWard) kind = 'ward';
    if (!kind) return;
    const r = this.react = { at: now + Math.min(delay, Math.max(0, eta - 0.15)), eta: now + eta, kind, dir: new THREE.Vector3().copy(dir).normalize(), from: new THREE.Vector3().copy(from), blade, normal: normal ? normal.clone() : null };
    if (blade && normal && Math.abs(normal.y) > 0.75 && kind === 'dodge') r.kind = 'jump';
  }

  _doReact(r) {
    const g = this.game, now = g.time.now;
    if (this.kit && kitReact(this, r)) return;
    if (r.kind === 'ward') {
      const side = !this.armLost('left') ? 'left' : 'right';
      if (this.action[side] && this.action[side].id !== 'ward') this._endAction(side);
      const parry = Math.random() < this.difficulty * 0.75;
      const tti = Math.max(0, r.eta - now);
      const raise = parry ? Math.max(0, tti - 0.11) : 0;
      this._start(side, 'ward', { raise, lower: tti + 0.35, from: r.from });
      this.wardCd = 0.6;
      return;
    }
    if (r.kind === 'jump') {
      if (this.grounded) { this.extVel.y = 6.6; this.grounded = false; }
      this.dodgeCd = 1.2;
      return;
    }
    // dodge: sideways, out of the projectile path / blade plane
    if (r.blade && r.normal && Math.abs(r.normal.y) < 0.75) _d.set(r.normal.x, 0, r.normal.z);
    else _d.set(-r.dir.z, 0, r.dir.x);
    if (_d.lengthSq() < 1e-4) _d.set(1, 0, 0);
    _d.normalize();
    _v.subVectors(this.position, r.from);
    if (_d.dot(_v) < 0) _d.negate();                       // away from the line
    if (Math.random() < 0.3) _d.negate();
    const k = 6 + 4 * this.pers.mobility;
    this.extVel.x += _d.x * k; this.extVel.z += _d.z * k;
    this.strafeDir = _d.x * Math.cos(this.yaw) - _d.z * Math.sin(this.yaw) > 0 ? 1 : -1;
    this.dodgeCd = lerp(1.6, 0.8, this.pers.mobility);
  }

  // ------------------------------------------------------------------ attack decisions
  _ready(id) {
    if (!this.loadout.includes(id) || !this.caster) return false;
    const def = this.game.spells.defs.get(id);
    if (!def) return false;
    if ((this.cd[id] || 0) > this.game.time.now) return false;
    if (def.ult) return this.ult >= 1;
    return this.mana >= (def.cost || 0) + 2;
  }

  _freeSide(prefer = 'right') {
    const other = prefer === 'right' ? 'left' : 'right';
    if (!this.action[prefer] && !this.armLost(prefer)) return prefer;
    if (!this.action[other] && !this.armLost(other)) return other;
    return null;
  }

  _decide(tg, dist, now, forceSide = null) {
    const P = this.pers, d = this.difficulty, st = tg.status || {};
    const side = forceSide || this._freeSide(Math.random() < 0.7 ? 'right' : 'left');
    if (!side) return;
    const see = this.canSee(tg);
    // combos queued by the previous cast
    const cb = this.combo;
    if (cb && now >= cb.at) {
      this.combo = null;
      if (now - cb.at < 1.6 && this._ready(cb.id)) { this._start(side, cb.id, { point: cb.point }); this._pace(); return; }
    }
    const W = [];
    const add = (id, w, opts = null) => { if (w > 0 && this._ready(id)) W.push([id, w, opts]); };
    const wetOrFrozen = st.wet > 0.25 || st.frozen > 0.2;
    if (see) {
      add('fireball', dist > 3.5 && dist < 38 ? 1 : 0.2);
      add('lightning', dist < 36 ? (wetOrFrozen ? 3.2 : 0.8) : 0);
      add('frost', dist < 8 ? 1.2 : dist < 40 ? 0.7 : 0, { cone: dist < 7.5 });
      add('rift', dist < 30 ? 0.6 + 1.2 * P.aggression : 0);
      add('gravity', dist > 6 && dist < 30 ? 0.35 + 0.7 * P.trickery : 0);
      add('earth', dist < 26 && tg.grounded !== false ? 0.35 + 0.4 * P.trickery : 0, { wall: false });
      add('meteor', dist > 7 ? 4 : 0);
    } else {
      add('meteor', 3);
      add('earth', dist < 26 ? 0.4 : 0, { wall: false });
      add('gravity', 0.5);
    }
    add('gust', dist < 6.5 ? 2.5 : 0);
    if (this.hp < this.maxHp * 0.45 && P.defence > 0.5 && dist > 8) add('earth', 0.9 + P.defence, { wall: true });
    if (!this._summonAlive()) add('summon', 0.25 + 0.4 * P.trickery);
    if (P.trickery > 0.3 && Math.random() < P.trickery * 0.6) {
      const piece = this._debrisNear();
      if (piece && !this.armLost(side)) W.push(['tk', 1 + P.trickery, { piece }]);
    }
    if (!W.length) { this.nextCast = now + 0.4; return; }
    let sum = 0; for (const w of W) sum += w[1];
    let r = Math.random() * sum, choice = W[0];
    for (const w of W) { r -= w[1]; if (r <= 0) { choice = w; break; } }
    const [id, , opts] = choice;
    this._start(side, id, opts || {});
    this._pace();
    if (id === 'rift' || id === 'meteor') this.avatar?.expression?.('shout', 1);
    else if (Math.random() < 0.3) this.avatar?.expression?.('angry', 0.8);
    void d;
  }

  _pace() {
    const d = this.difficulty, P = this.pers;
    this.nextCast = this.game.time.now + lerp(1.7, 0.45, d) * lerp(1.25, 0.75, P.aggression) * (0.75 + Math.random() * 0.5)
      * (this.armLost('right') || this.armLost('left') ? 1.4 : 1);      // gore G7: one hand left -> slower casting
  }

  _summonAlive() {
    const arr = this.game.spells?.summons?.get?.(this);
    if (!arr) return false;
    for (const a of arr) if (a && a.alive) return true;
    return false;
  }

  _debrisNear() {
    const dyn = this.game.pieces?.dyn;
    if (!Array.isArray(dyn)) return null;
    let best = null, bd = 81;
    const n = Math.min(dyn.length, 400);
    for (let i = 0; i < n; i++) {
      const p = dyn[i];
      if (!p || !p.alive || p.heldBy || !p.position) continue;
      const m = p.mass || 0;
      if (m < 15 || m > 500) continue;
      const d2 = p.position.distanceToSquared(this.position);
      if (d2 < bd && d2 > 1.5) { bd = d2; best = p; }
    }
    return best;
  }

  // ------------------------------------------------------------------ hand actions
  /** Begin a scripted cast on one hand. */
  _start(side, id, o = {}) {
    if (this.armLost(side) || !this.caster) return null;
    if (this.kit && kitStartGuard(this, side, id) === null) return null;     // a spell never replaces a held kit weapon
    this._endAction(side);
    const g = this.game, d = this.difficulty;
    const a = { id, side, t: 0, kind: 'tap', press: 0.1, release: 0.2, end: 0.45, point: o.point ? o.point.clone() : null, o, fired: false, err: new THREE.Vector3() };
    // aim error: wider for weak mages, scaled by distance at use
    a.err.set(Math.random() - 0.5, (Math.random() - 0.5) * 0.6, Math.random() - 0.5).multiplyScalar(lerp(0.16, 0.025, d));
    if (id === 'tk') {
      a.kind = 'tk'; a.piece = o.piece; a.press = 0.15; a.release = 0.95; a.end = 1.25;
    } else {
      if (!this.caster.setSpell(side, id)) return null;
      const def = g.spells.defs.get(id);
      this.cd[id] = g.time.now + (def?.cooldown || 0.3) + 0.4;
      switch (id) {
        case 'fireball': a.kind = 'charge'; a.press = 0.08; a.release = a.press + lerp(0.3, 0.6, Math.random() * 0.5 + d * 0.5); a.end = a.release + 0.3; a.speed = 24; break;
        case 'gravity': a.kind = 'charge'; a.press = 0.08; a.release = a.press + 0.72; a.end = a.release + 0.3; a.speed = 16; this.combo = { id: 'fireball', at: g.time.now + 1.6, point: null }; break;
        case 'lightning': a.kind = 'tap'; a.press = 0.12; a.release = a.press + (this.targetDist < 14 && Math.random() < 0.4 * d ? 0.9 : 0.1); a.end = a.release + 0.25; break;
        case 'frost':
          if (o.cone) { a.kind = 'cone'; a.press = 0.1; a.release = 1.2; a.end = 1.4; }
          else { a.kind = 'tap'; a.press = 0.1; a.release = 0.2; a.end = 0.45; if (this.loadout.includes('lightning')) this.combo = { id: 'lightning', at: g.time.now + 0.6, point: null }; }
          break;
        case 'gust': a.kind = 'gust'; a.press = 0.06; a.release = 0.42; a.end = 0.6; break;
        case 'rift': a.kind = 'swing'; a.press = 0.06; a.wind = 0.42 + (1 - d) * 0.2; a.swing = 0.14; a.release = a.wind + a.swing + 0.25; a.end = a.release + 0.2; a.swingStyle = Math.random(); break;
        case 'earth': a.kind = 'ground'; a.press = 0.1; a.release = o.wall ? 0.75 : 0.25; a.end = a.release + 0.25; a.wall = !!o.wall; break;
        case 'summon': a.kind = 'ground'; a.press = 0.1; a.release = 0.7; a.end = 0.9; break;
        case 'meteor': a.kind = 'ground'; a.press = 0.1; a.release = 0.85; a.end = 1.1; break;
        case 'ward': a.kind = 'ward'; a.press = o.raise ?? 0; a.release = Math.max(a.press + 0.2, o.lower ?? 0.8); a.end = a.release + 0.1; a.from = o.from ? o.from.clone() : null; break;
        default: a.kind = 'tap'; a.press = 0.1; a.release = 0.3; a.end = 0.5;
      }
    }
    if (a.kind === 'ground') this._groundTarget(a);
    this.action[side] = a;
    return a;
  }

  _endAction(side) {
    const a = this.action[side], h = this.hands[side];
    if (!a) return;
    this.action[side] = null;
    h.press('trigger', false); h.press('grip', false);
    if (a.kind === 'tk') { try { if (this.game.telekinesis?.isHolding?.(h)) this.game.telekinesis.release(h, null); } catch (e) { /* ignore */ } }
  }

  /** Ground aim points for earth / summon / meteor. */
  _groundTarget(a) {
    const tg = this.target, t = this.game.terrain;
    a.g0 = new THREE.Vector3(); a.g1 = new THREE.Vector3();
    this.forward(_f);
    if (a.id === 'summon' || !tg) { a.g0.copy(this.position).addScaledVector(_f, 3); }
    else if (a.wall) {
      _d.subVectors(tg.position, this.position).setY(0).normalize();
      _r.set(-_d.z, 0, _d.x);
      a.g0.copy(this.position).addScaledVector(_d, 3.2).addScaledVector(_r, -3);
      a.g1.copy(this.position).addScaledVector(_d, 3.2).addScaledVector(_r, 3);
    } else {
      this.leadPoint(tg, this.position, a.id === 'meteor' ? 9 : 14, a.g0, 0.9);
    }
    for (const v of [a.g0, a.g1]) if (t) v.y = t.heightAt(v.x, v.z);
    if (!a.wall) a.g1.copy(a.g0);
  }

  /** Where the hand points this frame: the (lead) aim point of the target, with the action's aim error. */
  _aimPoint(a, origin, speed, out) {
    const tg = this.target;
    if (a.point) out.copy(a.point);
    else if (tg && tg.alive) this.leadPoint(tg, origin, speed || 0, out, 0.8 + 0.2 * this.difficulty);
    else { this.forward(out).multiplyScalar(10).add(this.center); }
    const dist = out.distanceTo(origin);
    out.addScaledVector(a.err, dist);
    return out;
  }

  _driveHands(dt) {
    const g = this.game, now = g.time.now;
    this.forward(_f); _r.set(-_f.z, 0, _f.x);              // right = forward x up
    const P = this.position, bob = Math.sin(this.age * 1.7) * 0.012;
    for (const side of SIDES) {
      const h = this.hands[side], s = SGN[side], cur = this.handCur[side];
      _sh.copy(P).addScaledVector(_up, SHOULDER_H).addScaledVector(_r, 0.19 * s);
      if (this.armLost(side) || this.isDisarmed(side) || !this.alive) {      // isDisarmed: weapon knocked away (Actor timers)
        h.connected = false; h.press('trigger', false); h.press('grip', false);
        if (this.action[side]) this._endAction(side);
        h.setPose(_sh, _f); h.update(dt); cur.copy(_sh);
        continue;
      }
      h.connected = true;
      const a = this.action[side];
      let trig = false, grip = false, exact = false;
      const stunned = this.stunned || this.stagger > 0 || this.held || this.thrown || this.knocked;
      // rest pose: hands low and a little forward, palms toward the opponent
      _p.copy(_sh).addScaledVector(_up, -0.52 + bob).addScaledVector(_f, 0.22).addScaledVector(_r, 0.06 * s);
      _aim.copy(_f).addScaledVector(_up, -0.15).normalize();
      if (a && !stunned && !this.passive) {
        a.t += dt;
        const T = a.t;
        switch (a.kind) {
          case 'charge': {
            // gather the orb near the shoulder, then push it out along the aim (throw velocity ~ aim)
            this._aimPoint(a, _sh, a.speed, _v);
            _aim.subVectors(_v, _sh).normalize();
            const push = clamp((T - (a.release - 0.13)) / 0.13, 0, 1);
            const reach = push > 0 ? lerp(0.08, 0.62, ease(push)) : lerp(0.3, 0.08, ease(T / Math.max(0.1, a.release - 0.13)));
            _p.copy(_sh).addScaledVector(_aim, reach).addScaledVector(_up, -0.05).addScaledVector(_r, -0.04 * s);
            exact = push > 0;
            trig = T >= a.press && T < a.release;
            break;
          }
          case 'tap': case 'cone': {
            this._aimPoint(a, _sh, a.id === 'frost' ? 40 : 0, _v);
            _aim.subVectors(_v, _sh).normalize();
            _p.copy(_sh).addScaledVector(_aim, 0.55).addScaledVector(_up, -0.06);
            trig = T >= a.press && T < a.release;
            break;
          }
          case 'gust': {
            this._aimPoint(a, _sh, 0, _v);
            _aim.subVectors(_v, _sh).normalize();
            const push = clamp((T - 0.24) / 0.1, 0, 1);
            _p.copy(_sh).addScaledVector(_aim, lerp(0.12, 0.62, ease(push))).addScaledVector(_up, -0.1);
            exact = push > 0;
            trig = T >= a.press && T < a.release;
            break;
          }
          case 'swing': this._swingPose(a, T, s, _p, _aim); exact = T > a.wind - 0.02; trig = T >= a.press && T < a.release; break;
          case 'ground': {
            const k = a.wall ? ease((T - a.press) / Math.max(0.1, a.release - a.press - 0.05)) : 0;
            _v.lerpVectors(a.g0, a.g1, k);
            _p.copy(_sh).addScaledVector(_f, 0.45).addScaledVector(_up, -0.05);
            _aim.subVectors(_v, _p).normalize();
            if (a.wall) exact = T > a.press;
            trig = T >= a.press && T < a.release;
            break;
          }
          case 'ward': {
            if (a.from) _aim.subVectors(a.from, _sh);
            else { this._aimPoint(a, _sh, 0, _v); _aim.subVectors(_v, _sh); }
            _aim.y *= 0.5; if (_aim.lengthSq() < 1e-4) _aim.copy(_f); _aim.normalize();
            _p.copy(_sh).addScaledVector(_aim, 0.42).addScaledVector(_up, -0.12);
            trig = T >= a.press && T < a.release;
            if (T >= a.press && !a.fired) { a.fired = true; exact = true; }
            break;
          }
          case 'tk': this._tkPose(a, T, s, _p, _aim); grip = T >= a.press && T < a.release; break;
          default: { const fl = kitPose(this, a, T, s, _sh, _f, _r, _up, _p, _aim); trig = (fl & 1) !== 0; grip = (fl & 2) !== 0; exact = (fl & 4) !== 0; }
        }
        if (T >= a.end) this._endAction(side);
      } else if (a) {
        this._endAction(side);
      }
      // follow the target pose (snappy during strikes, smooth otherwise)
      if (!this.handInit) cur.copy(_p);
      else if (exact) cur.copy(_p);
      else { const k = 1 - Math.exp(-dt * 16); cur.lerp(_p, k); }
      h.setPose(cur, _aim);
      h.press('trigger', trig); h.press('grip', grip);
      h.update(dt);
    }
    this.handInit = true;
    void now;
  }

  /** 断弧: wind up beside the shoulder, then a fast flat (or diagonal) cut across the body toward the target. */
  _swingPose(a, T, s, outP, outAim) {
    this._aimPoint(a, _sh, 38, _v);
    outAim.subVectors(_v, _sh).normalize();
    const D = _sd.copy(outAim).setY(0).normalize(), RR = _sr.set(-D.z, 0, D.x), S0 = _s0, S1 = _s1;
    const diag = a.swingStyle < 0.55 ? 0 : (a.swingStyle < 0.8 ? 1 : -1);      // flat, falling, rising cut
    // start (cocked beside the shoulder) and end (across the body) positions
    S0.copy(_sh).addScaledVector(RR, 0.5 * s).addScaledVector(_up, 0.12 + 0.3 * diag).addScaledVector(D, 0.05);
    S1.copy(_sh).addScaledVector(RR, -0.55 * s).addScaledVector(_up, -0.1 - 0.35 * diag).addScaledVector(D, 0.5);
    if (T < a.wind) {
      const k = ease(T / a.wind);
      outP.copy(_sh).addScaledVector(_up, -0.45).addScaledVector(D, 0.2).lerp(S0, k);
    } else {
      const k = clamp((T - a.wind) / a.swing, 0, 1);
      outP.lerpVectors(S0, S1, k * k * (3 - 2 * k) * 0.3 + k * 0.7);
    }
  }

  _tkPose(a, T, s, outP, outAim) {
    const g = this.game, tk = g.telekinesis, h = this.hands[a.side], pc = a.piece;
    if (!pc || !pc.alive) { a.t = a.end; outP.copy(_sh).addScaledVector(_f, 0.3); outAim.copy(_f); return; }
    if (T < a.press) { outAim.subVectors(pc.position, _sh).normalize(); outP.copy(_sh).addScaledVector(outAim, 0.5); return; }
    if (!a.grabbed && tk?.grab) {
      a.grabbed = true;
      try { a.hold = tk.grab(h, pc, this); } catch (e) { a.hold = null; }
      if (!a.hold) { a.t = a.end; }
    }
    // lift the piece high beside the body, then hurl it at the target
    const k = ease((T - a.press) / 0.5);
    outP.copy(_sh).addScaledVector(_up, 0.1 + 0.45 * k).addScaledVector(_r, 0.25 * s).addScaledVector(_f, 0.3);
    this._aimPoint(a, _sh, 22, _v);
    outAim.subVectors(_v, outP).normalize();
    if (T >= a.release - 0.02 && a.hold && !a.thrown) {
      a.thrown = true;
      const pos = pc.position || outP;
      this._aimPoint(a, pos, 22, _v);
      this.ballisticVel(pos, _v, 22, 1, _v2);
      try { tk.release(h, _v2.clone()); } catch (e) { /* ignore */ }
      g.audio?.play?.('tk_throw', pos, { volume: 0.7 });
    }
  }

  // ------------------------------------------------------------------ avatar
  _driveAvatar(dt) {
    const av = this.avatar;
    if (!av) return;
    try {
      av.setTransform?.(this.position, this.yaw);
      av.setVelocity?.(this.velocity);
      const tg = this.target;
      if (tg && tg.alive) { tg.getAimPoint ? tg.getAimPoint(_v) : _v.copy(tg.center || tg.position); av.lookAt?.(_v); }
      const L = this.armLost('left') ? null : this._handObj.left, R = this.armLost('right') ? null : this._handObj.right;
      av.setHandTargets?.(L, R);
    } catch (e) { this.game.reportError('rival.avatar drive', e); this.avatar = null; }
  }

  animate(dt) {
    // stand-in figure: lean into the run, look at the target
    const sp = Math.hypot(this.velocity.x, this.velocity.z);
    this.forward(_f);
    const lean = clamp((this.velocity.x * _f.x + this.velocity.z * _f.z) / this.def.speed, -1, 1);
    this.pelvis.pos.y = 0.95 + Math.sin(this.age * 9) * 0.02 * Math.min(1, sp / 3);
    this.chest.rx = damp(this.chest.rx, -0.18 * lean + this.flinch.length() * 0.3, 8, dt);
    this.rig.setGlowLevel(1 + 0.8 * (this.action.right || this.action.left ? 1 : 0));
  }

  // ------------------------------------------------------------------ damage / taunts
  _onDealt(e) {
    this.addUlt(e.amount / 260);
    if (e.amount >= 18 && e.target === this.target) this._say('hit', 0.45);
  }

  onHit(amount, type, source) {
    const av = this.avatar;
    try { av?.hit?.(this.lastHitDir, clamp(amount / 30, 0.2, 1)); av?.expression?.('pain', clamp(amount / 25, 0.4, 1)); } catch (e) { /* cosmetic */ }
    // a heavy hit interrupts a charging cast (weaker mages more often)
    if (amount >= 18 && Math.random() > this.difficulty * 0.8) for (const s of SIDES) { const a = this.action[s]; if (a && a.kind !== 'ward') this._endAction(s); }
    if (this.hp < this.maxHp * 0.3 && !this._saidLow) { this._saidLow = true; this._say('low', 1); }
    else if (amount >= 15) this._say('hurt', 0.3);
  }

  _say(kind, chance = 1) {
    const now = this.game.time.now;
    if (now - this.lastSay < 3.5 || Math.random() > chance) return;
    const line = pick(this.entry.taunts?.[kind]);
    if (!line) return;
    this.lastSay = now;
    _v.copy(this.position); _v.y += this.height + 0.45;
    this.game.vfx?.floatText?.(_v, line, this.entry.color || '#ffffff', 0.2);
  }

  /** Called by modes (optional) at round start / end. */
  taunt(kind = 'start') { this.lastSay = -9; this._say(kind, 1); }

  // ------------------------------------------------------------------ cuts / death
  onCut(plane, owner, hit) {
    const g = this.game, sev = g.sever, av = this.avatar;
    // every gore level runs the dismemberment policy (limb loss is gameplay, D10); at 'off' handleCut spawns no
    // pieces and a lethal cut returns null (the body dissolves)
    const can = av && sev && typeof sev.handleCut === 'function';
    if (!can) {
      if (!av) super.onCut(plane, owner, hit);                // stand-in figure: chunk logic
      return;                                                   // avatar without dismemberment: dissolve on death
    }
    let res = null;
    try { res = sev.handleCut(this, av, plane, owner, hit) || null; } catch (e) { g.reportError('rival.sever', e); }
    if (res === 'body') { this._sliced = true; if (!this.alive) this._shatter(plane, owner); return res; }
    if (res === 'limb') {
      const sv = av.severed;
      if (sv && typeof sv[Symbol.iterator] === 'function') for (const p of sv) if (!this.lost.has(p)) this.onLimbLost(p);
    }
    return res;
  }

  onDeath(source, type) {
    this._standDown();
    for (const side of SIDES) this.hands[side].connected = false;
    this._say('lose', 1);
  }

  /** Death presentation: dissolve the avatar (or fade the stand-in); a body slice is handled by game.sever. */
  _shatter(plane, owner) {
    if (this._shattered) return;
    this._shattered = true; this._cutPending = 0;
    const g = this.game, av = this.avatar;
    if (av) {
      if (!this._sliced) {
        try { av.die?.({ dir: this.lastHitDir, type: this.deathType }); } catch (e) { g.reportError('rival.avatar die', e); }
        // gore G7: during the fall a cut slices the body at once; after it (1.2 s) the body becomes a cuttable corpse
        if (g.sever && !g.sever.__null && typeof g.sever.noteDying === 'function') { g.sever.noteDying(this, av); this._corpseAt = 1.2; }
      }
      this._dissolveT = 2.4;
    } else {
      // stand-in: magic sparkle and the cloth figure fades away (no gore, no rubble)
      const col = new THREE.Color(this.entry.color || '#ff7a5a');
      g.particles?.burst?.('magicSparkle', this.center, 1.2, null, { color: col });
      g.vfx?.flash?.(this.center, col.getHex(), 1.2, 0.3);
      this._dissolveT = 0.6;
    }
    g.audio?.play?.('death', this.center, { volume: 0.8 });
    this._removeBody();
  }

  updateDead(dt) {
    this.deadT += dt;
    if (this._cutPending > 0 && --this._cutPending <= 0 && !this._shattered) this._shatter(null, this.killer);
    if (!this._shattered) return false;
    if (this._corpseAt > 0 && this.deadT >= this._corpseAt) {
      this._corpseAt = 0;
      const sev = this.game.sever;
      if (!this._sliced && this.avatar && sev?.makeCorpse) {
        try { this.corpse = sev.makeCorpse(this, this.avatar, { seared: this.deathType === 'fire', owner: this.killer }); } catch (e) { this.game.reportError('rival.corpse', e); }
      }
    }
    const rig = this.rig, k = 1 - this.deadT / Math.max(0.1, this._dissolveT);
    if (this.placeholder.length) {
      for (const c of this.placeholder) if (c.alive) c.gscale = Math.max(0.01, k);
      rig.fade = Math.max(0, k); rig.dirty = true; rig.update(0);
    }
    return this.deadT > this._dissolveT;
  }

  dispose() {
    for (const u of this._unsub) { try { u(); } catch (e) { /* ignore */ } }
    this._unsub.length = 0;
    for (const s of SIDES) this._endAction(s);
    if (this.caster) { try { this.game.spells?.removeCaster?.(this.caster); } catch (e) { /* ignore */ } this.caster = null; }
    if (this.kit) detachKitModels(this);  // shared geometry of the cached arsenal models: never disposed with the avatar
    if (this.avatar) { try { this.avatar.dispose?.(); } catch (e) { this.game.reportError('rival.avatar dispose', e); } this.avatar = null; }
    super.dispose();
  }
}
