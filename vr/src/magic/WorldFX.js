// The systemic "world reaction" layer. Every spell, attack and hazard is expressed as a few of
// these effect primitives; each primitive fans out to every system that reacts to it
// (pieces, terrain, grass, fire, water, combatants, particles, audio). See docs/CONTRACTS.md.
import * as THREE from 'three';
import { clamp, clamp01, smoothstep } from '../core/math.js';
import { GROUP, COLLIDE } from '../core/config.js';
import { craterDims, soilFactor } from './craterDims.js';

const _v = new THREE.Vector3();
const _d = new THREE.Vector3();
const _p = new THREE.Vector3();
const _cutHit = { center: new THREE.Vector3(), radius: 0 };      // finite blade region passed to Combatant.onCut
const _imp = new THREE.Vector3();
const _n = new THREE.Vector3();

// ---- terrain destruction (SB9, sandbox.md 2.7.1 / 2.7.3 / 2.7.6)
export const CRATER_FX = Object.freeze({
  editsPerFrame: 6,       // crater ops applied per frame; further ones wait in a FIFO ring
  queue: 32,              // ring size (a full ring applies at once rather than dropping: peers must stay identical)
  ejectaPerBlast: 10,     // cosmetic clods / rocks per crater
  ejectaPerSec: 16,       // token bucket
  ejectaAlive: 40,        // oldest removed first
  ejectaLife: 18,         // s, then a shrink-out
  awakeFrac: 160 / 220,   // no ejecta while awake debris exceed this share of quality.maxDynamicPieces
  minVolume: 0.4,         // m^3 removed before any ejecta fly
});
const _cd = { r: 0, depth: 0, rim: 0 };
const _ejV = new THREE.Vector3(), _ejW = { x: 0, y: 0, z: 0 }, _ejA = { x: 0, y: 0, z: 0 }, _ejQ = new THREE.Quaternion(), _ejE = new THREE.Euler();
const SAND_TINT = new THREE.Color(0xcbb98a);
/** 6 irregular lump hulls (sizes 0.18..0.6 m), built once on first use. */
let EJECTA_SHAPES = null;
function ejectaShapes() {
  if (EJECTA_SHAPES) return EJECTA_SHAPES;
  EJECTA_SHAPES = [0.18, 0.26, 0.34, 0.42, 0.5, 0.6].map((size, k) => {
    const n = 8 + (k % 3) * 2, pts = [];
    for (let i = 0; i < n; i++) {
      // golden-spiral directions, squashed and jittered deterministically
      const y = 1 - (2 * (i + 0.5)) / n, rr = Math.sqrt(1 - y * y), a = i * 2.39996 + k;
      const j = 0.75 + 0.25 * Math.abs(Math.sin(i * 12.9898 + k * 78.233) * 43758.5453 % 1);
      pts.push(Math.cos(a) * rr * size * 0.5 * j, y * size * 0.36 * j, Math.sin(a) * rr * size * 0.5 * (1.1 - 0.2 * j));
    }
    return pts;
  });
  return EJECTA_SHAPES;
}

export const DAMAGE_TYPES = ['magic', 'fire', 'cold', 'shock', 'impact', 'cut', 'blast', 'fall'];

export class WorldFX {
  constructor(game) {
    this.game = game;
    this.wells = [];        // active gravity wells {pos, radius, strength, life, owner}
    this.cutWorldOnly = true; // cut() supports opts.combatants === false (world-only cuts, used by kit.cutWorld)
    this.wind = new THREE.Vector3(1.2, 0, 0.4);   // world wind (m/s), used by fire/grass/particles
    // SB9: crater edit budget + FIFO ring of deferred crater ops, cosmetic ejecta bookkeeping
    this._edFrame = -1; this._edits = 0;
    this._cq = []; this._cqHead = 0; this._cqN = 0;
    for (let k = 0; k < CRATER_FX.queue; k++) this._cq.push({ x: 0, y: 0, z: 0, radius: 0, depth: 0, scorch: 0, rim: 0.25, flood: false, ejecta: true });
    this.ejecta = [];       // { p, t } alive cosmetic ejecta
    this._ejTokens = CRATER_FX.ejectaPerSec;
    this.craterStats = { applied: 0, queued: 0, ejecta: 0, lastVolume: 0, lastEjecta: 0, maxQueue: 0 };
  }

  /** Resolve the combatant behind a physics owner (or the object itself). */
  combatantOf(owner) {
    if (!owner) return null;
    if (owner.combatant) return owner.combatant;
    if (typeof owner.damage === 'function' && owner.team !== undefined && (owner.kind === 'player' || owner.kind === 'actor' || owner.kind === 'remote')) return owner;
    return null;
  }

  /**
   * Apply damage to a combatant. owner = attacking combatant (or null). Returns applied amount.
   * Handles ult charge for the local player and the 'damage'/'kill' events (emitted by the target).
   */
  damage(target, amount, type = 'magic', owner = null, point = null, dir = null) {
    if (!target || !target.alive || amount <= 0) return 0;
    if (owner && target !== owner && !this.game.isHostile(owner, target) && !(owner.kind === 'environment')) return 0;
    const g = this.game;
    // elemental modifiers
    const st = target.status || {};
    if (type === 'shock' && st.wet > 0.2) amount *= 1.6;
    if (type === 'fire' && st.frozen > 0) { amount *= 0.6; st.frozen = 0; }
    if ((type === 'impact' || type === 'blast') && st.frozen > 0) amount *= 1.5;   // brittle
    const applied = target.damage(amount, type, owner, point, dir) || 0;
    if (applied > 0 && owner === g.player && target !== g.player) g.player.addUlt(applied / 400);
    if (applied > 0 && g.net?.onLocalDamage) g.net.onLocalDamage(target, applied, type, owner);
    return applied;
  }

  /** Radial explosion. opts: radius, force (impulse at centre per kg-ish), damage, owner, crater (depth m),
   *  fire (0..1), cold (0..1), shock (damage), type, vfx ('fire'|'ice'|'earth'|'void'|'shock'|'magic'|'none'), sound */
  explode(pos, opts = {}) {
    const g = this.game;
    const radius = opts.radius ?? 4, force = opts.force ?? 10, dmg = opts.damage ?? 25, owner = opts.owner ?? null;
    const type = opts.type ?? (opts.fire ? 'fire' : 'blast');
    // combatants
    for (const c of g.combatants()) {
      c.getAimPoint ? c.getAimPoint(_p) : _p.copy(c.center || c.position);
      const d = _p.distanceTo(pos);
      if (d > radius + (c.radius || 0.4)) continue;
      const k = 1 - smoothstep(0, radius + (c.radius || 0.4), d) * 0.85;
      if (c !== owner || opts.selfDamage) this.damage(c, dmg * k, type, owner, _p, null);
      if (c === owner && !opts.selfKnock) continue;
      _d.copy(_p).sub(pos); _d.y = Math.max(_d.y, 0.3 * _d.length() + 0.2);
      _d.normalize().multiplyScalar(force * k * (c.mass || 80) * 0.9);
      c.applyImpulse(_d);
    }
    // pieces & debris
    // opts.pieces === false: combatants only; opts.breakStatic === false: shove loose debris but leave structures standing
    if (opts.pieces !== false) g.pieces?.applyImpulseSphere?.(pos, radius * 1.15, force, opts.breakStatic === false ? { owner, damage: dmg, up: 0.35, breakStatic: false } : { owner, damage: dmg, up: 0.35 });
    if (opts.crater) this._blastCrater(pos, radius, opts.crater, opts.power ?? 1, opts.fire ? 0.8 : 0.3);
    if (opts.fire) this.heat(pos, radius * 0.9, opts.fire, owner);
    if (opts.cold) this.cold(pos, radius, opts.cold, owner);
    if (opts.shock) this.shock(pos, radius, opts.shock, owner);
    g.grass?.push?.(pos, radius * 2.2, 1);
    g.water?.disturb?.(pos, radius);
    if (opts.vfx !== 'none') {
      g.particles?.burst?.(opts.vfx === 'ice' ? 'iceHit' : opts.vfx === 'earth' ? 'dirtSpray' : opts.vfx === 'void' ? 'magicSparkle' : opts.vfx === 'shock' ? 'shockHit' : 'explosion', pos, radius / 4);
      g.vfx?.flash?.(pos, opts.vfx === 'ice' ? 0x9fe8ff : opts.vfx === 'void' ? 0xa070ff : 0xffa040, radius * 0.8, 0.25);
      g.vfx?.ring?.(pos, null, { color: opts.vfx === 'ice' ? 0xbfefff : 0xffd2a0, radius: radius * 1.4, life: 0.45 });
      g.vfx?.light?.(pos, opts.vfx === 'ice' ? 0x88ccff : 0xff8833, 40 * radius, 0.35);
    }
    if (opts.sound !== false) g.audio?.play?.(radius > 5 ? 'explosion_big' : 'explosion_small', pos, { volume: clamp(radius / 5, 0.4, 1.2) });
    this._hapticNear(pos, radius * 4, 0.6);
    g.events.emit('explosion', { pos: pos.clone(), radius });
  }

  /** Radial (or directional) push without explosion visuals. opts: dir (unit, makes it a cone push), up, owner,
   *  affectPlayer=true, damage (impact damage scale), coneCos (when dir is set, default 0.5) */
  impulse(pos, radius, strength, opts = {}) {
    const g = this.game, owner = opts.owner ?? null, dir = opts.dir;
    const coneCos = opts.coneCos ?? 0.5, up = opts.up ?? 0.15;
    for (const c of g.combatants()) {
      if (c === owner || (c === g.player && opts.affectPlayer === false)) continue;
      _p.copy(c.center || c.position);
      _d.copy(_p).sub(pos);
      const dist = _d.length();
      if (dist > radius) continue;
      _d.normalize();
      if (dir && _d.dot(dir) < coneCos) continue;
      const k = 1 - dist / radius;
      _imp.copy(dir || _d).multiplyScalar(1 - up).addScaledVector(_n.set(0, 1, 0), up).normalize().multiplyScalar(strength * k * (c.mass || 80));
      c.applyImpulse(_imp);
      if (opts.damage) this.damage(c, opts.damage * k, 'impact', owner, _p);
    }
    g.pieces?.applyImpulseSphere?.(pos, radius, strength, { dir, coneCos, up, owner, damage: opts.damage || 0, breakStatic: opts.breakStatic !== false });
    g.projectiles?.deflect?.(pos, radius, dir, strength, owner);
    g.grass?.push?.(pos, radius, 0.7);
    if (dir) g.fire?.fan?.(pos, radius, dir, strength * 0.1);   // gusts fan grass fires downwind
  }

  /** Heat: ignites grass and flammable pieces, melts ice/frost, burns combatants. amount 0..1. */
  heat(pos, radius, amount = 1, owner = null) {
    const g = this.game, t = g.terrain;
    g.fire?.ignite?.(pos, radius, amount, owner);
    g.pieces?.heatSphere?.(pos, radius, amount);
    g.water?.melt?.(pos, radius);
    if (t) {
      t.paint(pos.x, pos.z, radius, 'frozen', 0, 'min');
      t.paint(pos.x, pos.z, radius, 'wet', 0, 'min');
    }
    for (const c of g.combatants()) {
      if (c === owner) continue;
      if (c.position.distanceTo(pos) < radius + (c.radius || 0.4) && c.status) {
        if (c.status.wet > 0.3) { c.status.wet = 0; continue; }
        c.status.frozen = 0;
        c.status.burn = Math.max(c.status.burn, 2.5 * amount);
        c.status.burnSource = owner;
      }
    }
  }

  /** Cold: extinguishes fire, freezes water into walkable ice, frosts ground, slows/freezes combatants. */
  cold(pos, radius, amount = 1, owner = null) {
    const g = this.game;
    g.fire?.extinguish?.(pos, radius);
    g.water?.freeze?.(pos, radius, owner);
    g.pieces?.coldSphere?.(pos, radius, amount);
    g.terrain?.paint(pos.x, pos.z, radius, 'frozen', clamp01(amount), 'max');
    for (const c of g.combatants()) {
      if (c === owner || !c.status) continue;
      if (c.position.distanceTo(pos) < radius + (c.radius || 0.4)) {
        c.status.burn = 0;
        c.status.frozen = Math.max(c.status.frozen, (c.status.wet > 0.3 ? 3.5 : 1.8) * amount);
      }
    }
  }

  /** Electric shock at a point: damages combatants in radius; wet targets and those standing in water take more,
   *  and water conducts: everyone in the same water body within 3x radius is hit too. Returns targets hit. */
  /** opts.pieces === false: do not shove debris; opts.ignite === false: no sparks-to-fire (cheap repeated ticks). */
  shock(pos, radius, damage, owner = null, opts = null) {
    const g = this.game, t = g.terrain, hit = [];
    const inWater = t && t.isWater(pos.x, pos.z) && pos.y < t.waterLevel + 0.6;
    for (const c of g.combatants()) {
      if (c === owner) continue;
      const d = c.position.distanceTo(pos);
      const cWet = t && t.isWater(c.position.x, c.position.z) && c.position.y < t.waterLevel + 0.4;
      if (d < radius + (c.radius || 0.4) || (inWater && cWet && d < radius * 3)) {
        this.damage(c, damage * (cWet ? 1.5 : 1), 'shock', owner, c.center || c.position);
        hit.push(c);
      }
    }
    if (inWater) g.particles?.burst?.('shockHit', pos, 1.5);
    if (opts?.pieces !== false) g.pieces?.applyImpulseSphere?.(pos, radius * 0.6, 3, { owner, damage: damage * 0.5, breakStatic: false });
    if (opts?.ignite !== false) g.fire?.ignite?.(pos, radius * 0.3, 0.5, owner);
    return hit;
  }

  /** Wet an area (water spell / rain): extinguishes fire, makes ground and combatants wet. */
  wet(pos, radius, owner = null) {
    const g = this.game;
    g.fire?.extinguish?.(pos, radius);
    g.terrain?.paint(pos.x, pos.z, radius, 'wet', 1, 'max');
    for (const c of g.combatants()) if (c.status && c.position.distanceTo(pos) < radius) { c.status.wet = 1; c.status.burn = 0; }
  }

  /**
   * Plane cut ("rift"): slices pieces crossed by `plane` within `radius` of `center`, damages combatants
   * whose body intersects the plane inside the region, and trenches the terrain along the cut line.
   * opts: { owner, damage=45, trenchDepth=0.5, trenchWidth=0.5, pushApart=2 }
   */
  cut(plane, center, radius, opts = {}) {
    const g = this.game, owner = opts.owner ?? null;
    const n = g.pieces?.slice?.(plane, center, radius, { owner, separation: opts.pushApart ?? 2 }) || 0;
    g.sever?.cutAt?.(plane, center, radius, { owner });            // body pieces are re-cut like building pieces
    if (opts.combatants !== false) {
      for (const c of g.combatants()) {
        if (c === owner) continue;
        _p.copy(c.center || c.position);
        if (_p.distanceTo(center) > radius + (c.radius || 0.5)) continue;
        const sd = plane.distanceToPoint(_p);
        if (Math.abs(sd) < (c.radius || 0.4) + (c.height || 1.7) * 0.5) {
          const applied = this.damage(c, opts.damage ?? 45, 'cut', owner, _p, plane.normal);
          if (applied > 0 && c.onCut) { _cutHit.center.copy(center); _cutHit.radius = radius; c.onCut(plane, owner, _cutHit); }
        }
      }
    }
    const depth = opts.trenchDepth ?? 0.5;
    if (depth > 0 && g.terrain) this._trenchAlongPlane(plane, center, radius, depth, opts.trenchWidth ?? 0.45);
    g.grass?.cut?.(plane, center, radius);
    return n;
  }

  _trenchAlongPlane(plane, center, radius, depth, width) {
    // intersection line of the plane with the (locally horizontal) ground near the region
    const t = this.game.terrain, nrm = plane.normal;
    if (Math.abs(nrm.y) > 0.92) return;                 // horizontal cut: nothing to trench
    _d.set(-nrm.z, 0, nrm.x);                            // horizontal direction inside the plane
    if (_d.lengthSq() < 1e-6) return;
    _d.normalize();
    // walk along the line from -radius to +radius; at each sample find a ground point on the plane
    const steps = Math.max(2, Math.ceil(radius * 2 / 1.5));
    let ax = null, az = null;
    for (let i = 0; i <= steps; i++) {
      const s = -radius + (2 * radius * i) / steps;
      _p.copy(center).addScaledVector(_d, s);
      // project horizontally onto the plane at ground height
      const gy = t.heightAt(_p.x, _p.z);
      _p.y = gy;
      const sd = plane.distanceToPoint(_p);
      _v.set(nrm.x, 0, nrm.z);
      const hl = _v.length();
      if (hl < 0.05) continue;
      _p.addScaledVector(_v.normalize(), -sd / hl);
      if (!t.inside(_p.x, _p.z)) { ax = null; continue; }
      if (Math.abs(t.heightAt(_p.x, _p.z) - center.y) > radius) { ax = null; continue; }
      if (ax !== null) t.trench(ax, az, _p.x, _p.z, width, depth);
      ax = _p.x; az = _p.z;
    }
  }

  /** Explosion crater: size from craterDims(blast radius, requested depth, power, soil at the centre). */
  _blastCrater(pos, blastR, want, power, scorch) {
    const t = this.game.terrain;
    if (!t || !t.inside(pos.x, pos.z)) return 0;
    const i = t.indexAt(pos.x, pos.z);
    const k = i >= 0 ? soilFactor(t.soil[i], t.frozen[i], t.wet[i]) : 1;
    craterDims(blastR, want, power, k, _cd);
    let r = _cd.r, d = _cd.depth;
    if (this.game.settings?.terrainFx === 'lite') { r *= 0.7; d *= 0.7; }
    return this.crater(pos, r, d, { scorch, rim: _cd.rim });
  }

  /** Terrain crater + dirt spray + wakes nearby pieces + cosmetic ejecta. Returns the removed volume (m^3; 0 when
   *  skipped or deferred). opts: scorch 0..1, clods=true, rim=0.25, ejecta=true,
   *  flood=false (true: may dig below the water table; otherwise a crater on dry land keeps its floor above it).
   *  At most CRATER_FX.editsPerFrame terrain edits per frame: the rest wait in a FIFO ring (update drains it). */
  crater(pos, radius, depth, opts = {}) {
    const g = this.game, t = g.terrain;
    if (!t || !t.inside(pos.x, pos.z)) return 0;
    const gy = t.heightAt(pos.x, pos.z);
    if (pos.y > gy + radius * 1.2) return 0;             // too high above ground
    g.pieces?.applyImpulseSphere?.(_p.set(pos.x, gy, pos.z), radius * 1.3, 4, { up: 0.8, breakStatic: true, damage: 10 });
    g.fire?.extinguish?.(pos, radius * 0.6);
    const fr = g.time?.frame ?? 0;
    if (fr !== this._edFrame) { this._edFrame = fr; this._edits = 0; }
    const scorch = opts.scorch ?? 0.3, rim = opts.rim ?? 0.25, flood = !!opts.flood, ej = opts.ejecta !== false && opts.clods !== false;
    if ((this._edits >= CRATER_FX.editsPerFrame || this._cqN > 0) && this._cqN < CRATER_FX.queue) {
      const q = this._cq[(this._cqHead + this._cqN) % CRATER_FX.queue];
      q.x = pos.x; q.y = pos.y; q.z = pos.z; q.radius = radius; q.depth = depth; q.scorch = scorch; q.rim = rim; q.flood = flood; q.ejecta = ej;
      this._cqN++;
      this.craterStats.queued++;
      if (this._cqN > this.craterStats.maxQueue) this.craterStats.maxQueue = this._cqN;
      if (opts.clods !== false) { _p.set(pos.x, gy + 0.2, pos.z); g.particles?.burst?.('dirtSpray', _p, radius / 2); }
      return 0;
    }
    return this._applyCrater(pos.x, pos.z, radius, depth, scorch, rim, flood, ej, opts.clods !== false);
  }

  _applyCrater(x, z, radius, depth, scorch, rim, flood, ejecta, clods) {
    const g = this.game, t = g.terrain;
    this._edits++;
    this.craterStats.applied++;
    if (!flood) depth = this.dryDepth(t, x, z, radius, depth);
    const i0 = t.indexAt(x, z), soil = i0 >= 0 ? t.soil[i0] : 1;
    const V = t.crater(x, z, radius, Math.max(0, depth), { scorch, rim }) || 0;
    this.craterStats.lastVolume = V;
    const gy = t.heightAt(x, z);
    _p.set(x, gy + 0.2, z);
    if (clods) g.particles?.burst?.('dirtSpray', _p, (radius / 2) * clamp(0.7 + V * 0.04, 0.7, 2));
    this.craterStats.lastEjecta = ejecta ? this._ejecta(x, z, radius, depth, V, soil) : 0;
    _p.set(x, gy, z);
    g.grass?.refresh?.(_p, radius * 1.5);
    return V;
  }

  /** Cosmetic clods / rocks thrown from the rim (collide with the world only, no damage, removed after their life). */
  _ejecta(x, z, r, depth, V, soil) {
    const g = this.game, P = g.pieces, t = g.terrain, C = CRATER_FX;
    if (!P || P.__null || typeof P.spawnConvex !== 'function' || g.settings?.terrainFx === 'lite' || V < C.minVolume) return 0;
    const cap = (P.maxDynamic ?? g.quality?.maxDynamicPieces ?? 220) * C.awakeFrac;
    if (Array.isArray(P.dyn) && P.dyn.length - (P._fading || 0) > cap) return 0;
    let n = Math.min(C.ejectaPerBlast, Math.round(V * 0.9), Math.floor(this._ejTokens));
    if (n <= 0) return 0;
    const shapes = ejectaShapes(), rock = soil === 2 || depth > 2, sand = soil === 3 || soil === 5;
    const speed = clamp(3 + 1.6 * Math.sqrt(depth * r), 4, 11);
    let made = 0;
    for (let k = 0; k < n; k++) {
      while (this.ejecta.length >= C.ejectaAlive) this._dropEjecta(0);
      const a = Math.random() * Math.PI * 2, ca = Math.cos(a), sa = Math.sin(a), rr = 0.6 * r;
      const px = x + ca * rr, pz = z + sa * rr;
      const e = (50 + Math.random() * 25) * Math.PI / 180, sp = speed * (0.75 + Math.random() * 0.25);
      const si = Math.min(5, Math.floor(Math.random() * (2 + Math.min(4, V * 0.15))));
      _ejV.set(px, t.heightAt(px, pz) + 0.45, pz);
      _ejW.x = ca * Math.cos(e) * sp; _ejW.y = Math.sin(e) * sp; _ejW.z = sa * Math.cos(e) * sp;
      _ejE.set(Math.random() * 6, Math.random() * 6, Math.random() * 6);
      _ejQ.setFromEuler(_ejE);
      _ejA.x = (Math.random() - 0.5) * 12; _ejA.y = (Math.random() - 0.5) * 12; _ejA.z = (Math.random() - 0.5) * 12;
      const p = P.spawnConvex({ points: shapes[si], pos: _ejV, quat: _ejQ, material: rock ? 'stone' : 'earth', static: false,
        color: sand && !rock ? SAND_TINT : undefined, linvel: _ejW, angvel: _ejA });
      if (!p) break;
      // cosmetic: world collision only (no hits on actors / players), never settles into rubble, no impact events
      p.small = true; p.cosmetic = true; p.ejecta = true;
      try { p.collider?.setCollisionGroups(COLLIDE.small); p.collider?.setActiveEvents(0); } catch (err) { /* ignore */ }
      this.ejecta.push({ p, t: 0 });
      this._ejTokens -= 1;
      made++;
    }
    this.craterStats.ejecta += made;
    return made;
  }

  _dropEjecta(k) {
    const e = this.ejecta[k], P = this.game.pieces;
    this.ejecta.splice(k, 1);
    if (!e || !e.p.alive) return;
    if (typeof P._startFade === 'function') P._startFade(e.p); else P.remove(e.p);
  }

  /** Per-frame: drain deferred crater ops within the edit budget, ejecta token bucket and lifetimes. */
  _updateCraters(dt) {
    const C = CRATER_FX;
    if (this._cqN > 0) {
      const fr = this.game.time?.frame ?? 0;
      if (fr !== this._edFrame) { this._edFrame = fr; this._edits = 0; }
      while (this._cqN > 0 && this._edits < C.editsPerFrame) {
        const q = this._cq[this._cqHead];
        this._cqHead = (this._cqHead + 1) % C.queue; this._cqN--;
        if (this.game.terrain) this._applyCrater(q.x, q.z, q.radius, q.depth, q.scorch, q.rim, q.flood, q.ejecta, false);
      }
    }
    this._ejTokens = Math.min(C.ejectaPerSec, this._ejTokens + dt * C.ejectaPerSec);
    const E = this.ejecta;
    for (let k = E.length - 1; k >= 0; k--) {
      const e = E[k];
      if (!e.p.alive) { E.splice(k, 1); continue; }
      e.t += dt;
      if (e.t >= C.ejectaLife) this._dropEjecta(k);
    }
  }

  /**
   * Deepest crater (<= depth) that leaves every dry vertex of the bowl at least 0.2 m above the water table, so a
   * blast on dry land leaves a scorched dry crater instead of an instant pond (flooding is for digging tools).
   * Uses terrain.crater's bowl profile (default rim 0.25); vertices already at or below the waterline are ignored.
   * Public: Net applies the same clamp to received crater edits on its own pre-edit terrain.
   */
  dryDepth(t, x, z, radius, depth) {
    const wl = t.waterLevel, floor = wl + 0.2, h = t.h;
    let max = depth;
    t.forEachInRadius(x, z, radius, (i, ix, iz, d) => {
      const hv = h[i];
      if (hv <= wl) return;
      const tt = d / radius, f = 0.5 + 0.5 * Math.cos(Math.PI * tt) - 0.25 * smoothstep(0.55, 1.0, tt);
      if (f > 0.02) max = Math.min(max, Math.max(0, (hv - floor) / f));
    });
    return max;
  }

  /** Persistent gravity well (pull, then optional outward burst when it ends). */
  /** Remove transient world effects (mode transitions / tests). */
  clear() {
    this.wells.length = 0;
    this._cqN = 0; this._cqHead = 0;
    for (let k = this.ejecta.length - 1; k >= 0; k--) this._dropEjecta(k);
  }

  gravityWell(pos, radius, strength, life, owner = null, burst = 12) {
    this.wells.push({ pos: pos.clone(), radius, strength, life, owner, burst, age: 0 });
  }

  update(dt) {
    const g = this.game;
    this._updateCraters(dt);
    for (let i = this.wells.length - 1; i >= 0; i--) {
      const w = this.wells[i];
      w.age += dt;
      if (w.age >= w.life) {
        this.wells.splice(i, 1);
        if (w.burst) this.explode(w.pos, { radius: w.radius * 0.8, force: w.burst, damage: 30, owner: w.owner, vfx: 'void' });
        continue;
      }
      g.pieces?.pullSphere?.(w.pos, w.radius, w.strength, dt);
      for (const c of g.combatants()) {
        if (c === w.owner) continue;
        _d.copy(w.pos).sub(c.center || c.position);
        const dist = _d.length();
        if (dist > w.radius || dist < 0.3) continue;
        _d.normalize().multiplyScalar(w.strength * 0.5 * (c.mass || 80) * dt * (1 - dist / w.radius) * 4);
        c.applyImpulse(_d);
        if (c.status) c.status.shock = Math.max(c.status.shock, 0.1);
      }
    }
  }

  _hapticNear(pos, range, strength) {
    const rig = this.game.rig;
    const d = rig.head.distanceTo(pos);
    if (d > range) return;
    const k = strength * (1 - d / range);
    rig.hands.left.haptic(k, 60); rig.hands.right.haptic(k, 60);
  }
}

export { GROUP };
