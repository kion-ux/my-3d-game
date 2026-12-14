// Blood (package G5, design gore.md 2.9 / 2.15): particles, bleed emitters, splats / decals, pools, cleanup.
//
// game.gore delegates here (it checks the level switch cfg.blood before bleedAt / bleedFrom / splat; pool, bloodNear and
// consume are always delegated: at 'off' / 'magic' pools exist only as litres, nothing is drawn).
//   bleedAt(point, dir, amount = 1, kind 'red'|'ichor')   hit burst (budgeted) + queued wall / floor probe rays
//   bleedFrom(host, localPoint, localDir, opts) -> handle  attached emitter; host = Object3D (bone, stump cap) or an
//                                                          object with position / quaternion / alive (flesh piece) or
//                                                          null (world). opts: { flow 0..1 (>= 0.6 arterial), life (s),
//                                                          drip (s of drips afterwards), kind, world (true: point / dir
//                                                          are world space) }
//   stopBleed(handle)   splat(point, normal, radius, kind, opts)   pool(point, litres, kind)
//   bloodNear(point, r) -> litres   consume(point, r, maxLitres) -> litres   clear(what)   stats(out)   update(dt)
// Cut hooks used by src/sever/Sever.js: onCutPieces(pieces, plane, center) (lethal body cut) and
// onSever(avatar, plane, distalSign, piece, center) (limb off a living body: stump emitter + drip on the limb).
//
// Budgets (gore.caps, levels.js goreCaps): bloodParticles (token bucket, 1 token per drop, refilled 1.2 s after use =
// the longest drop life, so the live count never exceeds it), emitters, decals (blood quota of the shared decal pool,
// oldest blood mark recycled first, never another group's), pools, rays (probe rays per frame), newPools.
// Pure parts (TokenBucket, EmitterBank, PoolTable) are exported for tests/unit/gore-blood.test.mjs.
// No allocation per frame: every table is preallocated, scratch vectors are module constants.
import * as THREE from 'three';
import { Decals } from '../fx/Decals.js';
import { GROUP, groups } from '../core/config.js';
import { PARTICLE_TYPES } from '../fx/Particles.js';

export const BLOOD = {
  colors: { red: 0x6a0707, ichor: 0x8a9426 },
  decalColors: { red: 0x5c0606, ichor: 0x6f7a1c },
  burst: [8, 14], burstSpread: 50 / 180, burstSpeed: [1.5, 3.5],
  spray: [10, 16], sprayStretch: 0.055, spraySpread: 10 / 180, spraySpeed: [3, 4.5], pulseHz: 1.6, pulseDecay: 2.5,
  venousRate: 6, venousLife: 6,
  arterial: { standard: 5, max: 9 }, dripAfter: 10, dripRate: 1,
  splatLife: { standard: 45, max: 90 }, poolLife: { standard: 60, max: 120 }, dripDecalLife: 30, wetT: 20,
  poolR: 0.36, poolRMax: { standard: 0.6, max: 0.8 }, poolMerge: 0.5, soak: 0.7,
  feed: { standard: [0.05, 8], max: [0.09, 14] }, feedMinVolume: 0.002, cutPoolSeed: 0.7, pulseLitres: 0.05,
  rays: { standard: 2, max: 3 }, rayRange: 2.5, rayJitter: 25 * Math.PI / 180,
  maxCover: 3, refill: 1.2, smallSpill: 0.1, smallSpillReach: 1.5,
};

const PROBE = groups(0xffff, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS);
const DOWN_PROBE = groups(0xffff, GROUP.TERRAIN | GROUP.STATIC);

// ================================================================================== pure parts
/** Rolling budget: at most `cap` tokens used within the last `window` seconds (bins of window / bins). */
export class TokenBucket {
  constructor(cap = 160, window = 1.2, bins = 12) {
    // bins + 1 ring entries: a token is released only after >= window seconds
    this.cap = cap; this.binT = window / bins; this.used = new Float64Array(bins + 1); this.sum = 0; this.i = 0; this.t = 0;
  }
  get available() { return Math.max(0, this.cap - this.sum); }
  /** Grants up to n tokens (integer); returns the number granted. */
  take(n) {
    const k = Math.max(0, Math.min(n | 0, Math.floor(this.cap - this.sum)));
    if (k > 0) { this.used[this.i] += k; this.sum += k; }
    return k;
  }
  tick(dt) {
    this.t += dt;
    const U = this.used;
    while (this.t >= this.binT) {
      this.t -= this.binT;
      this.i = (this.i + 1) % U.length;
      this.sum -= U[this.i]; U[this.i] = 0;
    }
    if (this.sum < 1e-9) this.sum = 0;
  }
  reset() { this.used.fill(0); this.sum = 0; this.t = 0; }
}

/**
 * Bleed emitter scheduling (no geometry). Slots: active, flow, t, life (arterial / venous phase), drip (s of 1/s drips
 * afterwards), phase, acc. tick(dt, sink) calls sink(slot, mode, count, amp): mode 0 = arterial pulse (count drops,
 * amp 0..1), 1 = venous / drip drops.
 */
export class EmitterBank {
  constructor(n = 12) {
    this.n = n;
    this.active = new Uint8Array(n); this.gen = new Uint32Array(n);
    this.flow = new Float32Array(n); this.t = new Float32Array(n); this.life = new Float32Array(n); this.drip = new Float32Array(n);
    this.phase = new Float32Array(n); this.acc = new Float32Array(n); this.kind = new Uint8Array(n); this.mul = new Float32Array(n);
    this.limit = n;
  }
  get count() { let k = 0; for (let i = 0; i < this.n; i++) k += this.active[i]; return k; }
  /** Allocates a slot (steals the oldest when `limit` are active). Returns the slot index or -1. */
  alloc(flow, life, drip, kind = 0, mul = 1) {
    if (this.limit <= 0) return -1;
    let s = -1, live = 0, old = -1, ot = -1;
    for (let i = 0; i < this.n; i++) {
      if (this.active[i]) { live++; if (this.t[i] > ot) { ot = this.t[i]; old = i; } } else if (s < 0) s = i;
    }
    if (live >= this.limit || s < 0) { if (old < 0) return -1; s = old; }
    this.active[s] = 1; this.gen[s] = (this.gen[s] + 1) % 1048576;
    this.flow[s] = flow; this.t[s] = 0; this.life[s] = life; this.drip[s] = drip; this.phase[s] = 0.999; this.acc[s] = 0; this.kind[s] = kind; this.mul[s] = mul;
    return s;
  }
  handle(s) { return this.gen[s] * 16 + s; }
  slotOf(h) { if (!(h >= 0)) return -1; const s = h % 16; return s < this.n && this.active[s] && this.gen[s] === Math.floor(h / 16) ? s : -1; }
  stop(s) { if (s >= 0) this.active[s] = 0; }
  clear() { this.active.fill(0); }
  tick(dt, sink) {
    for (let s = 0; s < this.n; s++) {
      if (!this.active[s]) continue;
      const t = this.t[s] + dt; this.t[s] = t;
      const life = this.life[s];
      if (t < life) {
        if (this.flow[s] >= 0.6) {
          let ph = this.phase[s] + dt * BLOOD.pulseHz;
          if (ph >= 1) {
            ph -= Math.floor(ph);
            const amp = Math.exp(-t / BLOOD.pulseDecay);
            const c = BLOOD.spray[0] + Math.random() * (BLOOD.spray[1] - BLOOD.spray[0]);
            const n = Math.max(1, Math.round(c * amp * this.mul[s]));
            sink(s, 0, n, amp);
          }
          this.phase[s] = ph;
        } else {
          const rate = BLOOD.venousRate * Math.min(1, this.flow[s] / 0.5) * Math.max(0, 1 - t / life);
          this.acc[s] += rate * dt;
        }
      } else if (t < life + this.drip[s]) {
        this.acc[s] += BLOOD.dripRate * dt;
      } else { this.active[s] = 0; continue; }
      if (this.acc[s] >= 1) { const n = Math.floor(this.acc[s]); this.acc[s] -= n; sink(s, 1, n, 0); }
    }
  }
}

/** Pool table: litres per slot, target radius law, growth, merging, expiry. */
export class PoolTable {
  constructor(n = 14) {
    this.n = n;
    this.used = new Uint8Array(n);
    this.x = new Float32Array(n); this.y = new Float32Array(n); this.z = new Float32Array(n);
    this.L = new Float32Array(n); this.r = new Float32Array(n); this.rT = new Float32Array(n);
    this.soak = new Float32Array(n).fill(1); this.born = new Float64Array(n); this.death = new Float64Array(n);
    this.kind = new Uint8Array(n); this.handle = new Float64Array(n).fill(-1); this.vis = new Uint8Array(n);
    this.limit = n; this.rMax = 0.6;
  }
  get count() { let k = 0; for (let i = 0; i < this.n; i++) k += this.used[i]; return k; }
  static target(litres, rMax, soak = 1) { return Math.min(rMax, BLOOD.poolR * Math.sqrt(Math.max(0, litres))) * soak; }
  /** Pool within the merge distance (horizontal, |dy| < 0.4) or -1. */
  near(x, y, z, d = BLOOD.poolMerge) {
    let best = -1, bd = d * d;
    for (let i = 0; i < this.n; i++) {
      if (!this.used[i]) continue;
      const dx = this.x[i] - x, dz = this.z[i] - z, dd = dx * dx + dz * dz;
      if (dd <= bd && Math.abs(this.y[i] - y) < 0.4) { bd = dd; best = i; }
    }
    return best;
  }
  /**
   * Adds litres: feeds a near pool, else opens one (allowNew) recycling the oldest when `limit` are used. Returns the
   * slot or -1; this.fresh (a new pool) / this.recycled (an old pool was replaced) describe the last call (no allocation).
   */
  add(x, y, z, litres, now, life, allowNew = true, soak = 1, kind = 0) {
    let i = this.near(x, y, z);
    // a small spill (pulse, drip) next to an existing pool runs into it instead of opening a new one
    if (i < 0 && litres < BLOOD.smallSpill) i = this.near(x, y, z, BLOOD.smallSpillReach);
    if (i >= 0) {
      this.L[i] += litres;
      this.rT[i] = PoolTable.target(this.L[i], this.rMax, this.soak[i]);
      this.fresh = false; this.recycled = false;
      return i;
    }
    if (!allowNew || this.limit <= 0) return -1;
    // when full, the smallest pool (then the oldest) is recycled: a big pool under a body is never replaced by a drop
    let live = 0, free = -1, old = -1, ob = Infinity;
    for (let k = 0; k < this.n; k++) {
      if (this.used[k]) { live++; const key = this.L[k] * 1e6 + this.born[k]; if (key < ob) { ob = key; old = k; } } else if (free < 0) free = k;
    }
    i = live >= this.limit || free < 0 ? old : free;
    if (i < 0) return -1;
    this.recycled = !!this.used[i]; this.fresh = true;
    this.used[i] = 1; this.x[i] = x; this.y[i] = y; this.z[i] = z; this.L[i] = litres; this.r[i] = 0.02;
    this.soak[i] = soak; this.rT[i] = PoolTable.target(litres, this.rMax, soak); this.born[i] = now; this.death[i] = now + life;
    this.kind[i] = kind; this.vis[i] = 0;
    return i;
  }
  /** Grows radii toward their targets; returns a bit mask-free count of pools whose radius changed visibly. */
  grow(dt) {
    let ch = 0;
    const k = Math.min(1, 0.9 * dt);
    for (let i = 0; i < this.n; i++) {
      if (!this.used[i]) continue;
      const d = this.rT[i] - this.r[i];
      if (Math.abs(d) > 0.0005) { this.r[i] += d * k; ch++; }
    }
    return ch;
  }
  free(i) { this.used[i] = 0; this.L[i] = 0; this.r[i] = 0; this.handle[i] = -1; this.vis[i] = 0; }
  clear() { for (let i = 0; i < this.n; i++) this.free(i); }
  litresNear(x, y, z, rad) {
    let s = 0;
    for (let i = 0; i < this.n; i++) {
      if (!this.used[i]) continue;
      const dx = this.x[i] - x, dy = this.y[i] - y, dz = this.z[i] - z, rr = rad + this.r[i];
      if (dx * dx + dy * dy + dz * dz <= rr * rr) s += this.L[i];
    }
    return s;
  }
}

// ================================================================================== Blood
const _v = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3(), _o = new THREE.Vector3();
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _b1 = new THREE.Vector3(), _b2 = new THREE.Vector3();
const _sph = new THREE.Sphere(), _e = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0), DOWN = new THREE.Vector3(0, -1, 0);
const RQ = 16;      // probe ray queue

export class Blood {
  constructor(game, gore) {
    this.game = game; this.gore = gore;
    this.bucket = new TokenBucket(160, BLOOD.refill);
    this.bank = new EmitterBank(12);
    this.pools = new PoolTable(14);
    // emitter hosts (slot-indexed): hostType 0 world, 1 Object3D, 2 position/quaternion object
    this.host = new Array(12).fill(null); this.root = new Array(12).fill(null);
    this.hostType = new Uint8Array(12);
    this.lp = new Float32Array(36); this.ld = new Float32Array(36);
    // probe ray queue
    this.rq = new Float32Array(RQ * 8); this.rqHead = 0; this.rqN = 0;
    this.decals = null; this._ownsDecals = false;
    this.time = 0;
    this._feedIdx = 0;
    this._emitOpts = { dir: new THREE.Vector3(), spread: 0.3, speed: [1.5, 3.5], color: 0x6a0707, colorEnd: 0x3a0404, size: null };
    this._sink = (s, mode, count, amp) => this._emitSlot(s, mode, count, amp);
    this._splatCb = (x, y, z, vx, vy, vz, size, typeId) => this._onLand(x, y, z, vx, vy, vz, size, typeId);
    this._ichorId = PARTICLE_TYPES.indexOf('ichor');
    this.counters = { emitted: 0, denied: 0, splats: 0, rays: 0, landed: 0 };
  }

  init() {
    const ps = this.game.particles;
    if (ps && !ps.__null) ps.onSplat = this._splatCb;
    this._applyCaps();
  }

  get cfg() { return this.gore.cfg; }
  get caps() { return this.gore.caps; }
  get _max() { return this.gore.level === 'max'; }
  get _drawn() { return !!this.gore.cfg.blood; }

  _applyCaps() {
    const c = this.gore.caps || {};
    this.bucket.cap = c.bloodParticles | 0;
    this.bank.limit = Math.min(12, c.emitters | 0);
    this.pools.limit = this._drawn ? Math.min(14, c.pools | 0) : 10;    // virtual pools at off / magic (litres only)
    this.pools.rMax = this._max ? BLOOD.poolRMax.max : BLOOD.poolRMax.standard;
  }

  setLevel(level, prev) {
    this._applyCaps();
    if (!this._drawn) this._clearVisual();
  }

  _decals() {
    if (this.decals) return this.decals;
    const g = this.game;
    if (g.decals && !g.decals.__null) { this.decals = g.decals; return this.decals; }
    this.decals = new Decals(g);
    this._ownsDecals = true;
    g.decals = this.decals;
    if (g.scene) this.decals.init(g.scene);
    return this.decals;
  }

  // ------------------------------------------------------------------ particles
  /** Emits up to n budgeted drops. Returns the number emitted. */
  _drops(pos, n, dir, spread, s0, s1, kind, sizeMul = 1, stretch = 0.03) {
    const ps = this.game.particles;
    if (!ps || ps.__null || !ps.emit) return 0;
    const k = this.bucket.take(n);
    if (k < n) this.counters.denied += n - k;
    if (k <= 0) return 0;
    const o = this._emitOpts;
    o.dir.copy(dir || UP); o.spread = spread; o.speed[0] = s0; o.speed[1] = s1; o.stretch = stretch;
    o.color = kind === 1 ? BLOOD.colors.ichor : BLOOD.colors.red;
    o.colorEnd = kind === 1 ? 0x4c5a10 : 0x3a0404;
    o.size = sizeMul !== 1 ? (this._sz || (this._sz = [0, 0])) : null;
    if (o.size) { o.size[0] = 0.022 * sizeMul; o.size[1] = 0.042 * sizeMul; }
    ps.emit(kind === 1 ? 'ichor' : 'blood', pos, k, o);
    this.counters.emitted += k;
    return k;
  }

  bleedAt(point, dir, amount = 1, kind = 'red') {
    if (!point || !this._drawn) return;
    const kd = kind === 'ichor' ? 1 : 0;
    const mul = this.cfg.bloodMul || 1;
    const a = Math.max(0.1, Math.min(3, amount || 1));
    const n = Math.round((BLOOD.burst[0] + Math.random() * (BLOOD.burst[1] - BLOOD.burst[0])) * a * mul);
    _d.copy(dir && (dir.x || dir.y || dir.z) ? dir : UP).normalize();
    this._drops(point, n, _d, BLOOD.burstSpread, BLOOD.burstSpeed[0], BLOOD.burstSpeed[1], kd);
    if (this._max) this.game.particles?.burst?.('bloodMist', point, 0.6 * a, _d, kd ? { color: 0x6f7a1c } : null);
    // probe rays: where the spray hits a wall / floor / resting piece
    const nr = this._max ? BLOOD.rays.max : BLOOD.rays.standard;
    for (let i = 0; i < nr; i++) this._queueRay(point, _d, a, kd);
  }

  _queueRay(p, dir, amount, kind) {
    if (this.rqN >= RQ) return;
    // jitter within the cone
    basis(dir, _b1, _b2);
    const ang = Math.random() * BLOOD.rayJitter, ph = Math.random() * 6.2832;
    _o.copy(dir).multiplyScalar(Math.cos(ang)).addScaledVector(_b1, Math.sin(ang) * Math.cos(ph)).addScaledVector(_b2, Math.sin(ang) * Math.sin(ph));
    // gravity: sprays fall, so bias the probe a bit downward
    _o.y -= 0.25; _o.normalize();
    const j = ((this.rqHead + this.rqN) % RQ) * 8;
    const R = this.rq;
    R[j] = p.x; R[j + 1] = p.y; R[j + 2] = p.z; R[j + 3] = _o.x; R[j + 4] = _o.y; R[j + 5] = _o.z; R[j + 6] = amount; R[j + 7] = kind;
    this.rqN++;
  }

  _runRays() {
    const ph = this.game.physics;
    let budget = this.caps.rays | 0;
    while (this.rqN > 0 && budget-- > 0) {
      const j = this.rqHead * 8, R = this.rq;
      this.rqHead = (this.rqHead + 1) % RQ; this.rqN--;
      if (!ph || ph.__null || !ph.raycast || !this._drawn) continue;
      _o.set(R[j], R[j + 1], R[j + 2]); _d.set(R[j + 3], R[j + 4], R[j + 5]);
      _o.addScaledVector(_d, 0.12);                         // out of the body that bleeds
      this.counters.rays++;
      let hit = null;
      try { hit = ph.raycast(_o, _d, BLOOD.rayRange, { groups: PROBE }); } catch (e) { hit = null; }
      if (!hit) continue;
      const own = hit.owner;
      // only static geometry, terrain, and resting pieces carry marks
      if (own && own.body && typeof own.body.isSleeping === 'function' && !own.static && !own.body.isSleeping()) continue;
      const amount = R[j + 6], kind = R[j + 7] | 0;
      const isTerrain = !own || own.kind === 'terrain' || own === this.game.terrain;
      const host = !isTerrain && own && own.position && own.alive !== undefined ? own : null;
      _v.copy(hit.point); _n.copy(hit.normal);
      const r = (0.07 + Math.random() * 0.07) * Math.sqrt(amount);
      if (_n.y < 0.3) {
        // wall: elongated splat along the spray + a drip that runs down 0.25 m in 4 s
        this.splat(_v, _n, r, kind ? 'ichor' : 'red', { cell: 'blood_splat_b', dir: _d, aspect: 1.35, host, lift: 0.02 });
        const rd = 0.045, asp = 3.2;
        _o.copy(_v).addScaledVector(UP, -rd * asp * 0.85);
        this.splat(_o, _n, rd, kind ? 'ichor' : 'red', { cell: 'blood_drip', dir: UP, aspect: asp, growT: 4, grow0: 0.15, life: BLOOD.dripDecalLife, host, lift: 0.02 });
      } else {
        this.splat(_v, _n, r * 1.15, kind ? 'ichor' : 'red', { cell: 'blood_splat_b', dir: _d, aspect: 1.5, host, ground: isTerrain, lift: isTerrain ? 0.004 : 0.02 });
      }
    }
  }

  // ------------------------------------------------------------------ landing drops -> ground splats
  _onLand(x, y, z, vx, vy, vz, size, typeId) {
    if (!this._drawn) return;
    const ter = this.game.terrain;
    if (ter && ter.isWater && ter.isWater(x, z)) return;
    this.counters.landed++;
    _v.set(x, y, z);
    if (ter && ter.normalAt) ter.normalAt(x, z, _n); else _n.set(0, 1, 0);
    const hs = Math.hypot(vx, vz);
    const kind = typeId === this._ichorId ? 'ichor' : 'red';
    const r = Math.max(0.035, Math.min(0.12, size * 2.2 + 0.015 + hs * 0.012));
    if (hs > 1.2) { _d.set(vx, 0, vz); this.splat(_v, _n, r, kind, { cell: 'blood_splat_b', dir: _d, aspect: Math.min(1.8, 1 + hs * 0.15), ground: true }); }
    else this.splat(_v, _n, r, kind, { cell: Math.random() < 0.5 ? 'blood_splat_a' : 'blood_splat_c', rot: Math.random() * 6.2832, ground: true });
  }

  // ------------------------------------------------------------------ decals
  splat(point, normal, radius, kind = 'red', opts = null) {
    if (!point || !this._drawn) return -1;
    const quota = this.caps.decals | 0;
    if (quota <= 0) return -1;
    const D = this._decals();
    const o = this._sopts || (this._sopts = {});
    o.radius = radius || 0.08; o.aspect = opts?.aspect ?? 1; o.rot = opts?.rot ?? 0; o.dir = opts?.dir ?? null;
    o.color = BLOOD.decalColors[kind] ?? BLOOD.decalColors.red;
    o.life = opts?.life ?? (this._max ? BLOOD.splatLife.max : BLOOD.splatLife.standard);
    o.fade = 3; o.grow0 = opts?.grow0 ?? 0.55; o.growT = opts?.growT ?? 0.18; o.wetT = BLOOD.wetT;
    o.host = opts?.host ?? null; o.ground = !!opts?.ground; o.quota = Math.max(1, quota - D.count('bloodpool')); o.maxCover = opts?.maxCover ?? BLOOD.maxCover;
    o.alpha = opts?.alpha ?? 0.96; o.lift = opts?.lift ?? 0.004;
    const h = D.add(opts?.cell || 'blood_splat_a', point, normal, o);
    if (h >= 0) this.counters.splats++;
    return h;
  }

  // ------------------------------------------------------------------ pools
  /** Ground surface under p (raycast terrain + static); fills _v (point) / _n (normal). Returns 0 none, 1 terrain, 2 static. */
  _surface(p) {
    const ph = this.game.physics, ter = this.game.terrain;
    if (ph && !ph.__null && ph.raycast) {
      _o.set(p.x, p.y + 0.35, p.z);
      let hit = null;
      try { hit = ph.raycast(_o, DOWN, 2.5, { groups: DOWN_PROBE }); } catch (e) { hit = null; }
      if (hit) {
        _v.copy(hit.point); _n.copy(hit.normal);
        const own = hit.owner;
        return !own || own.kind === 'terrain' || own === ter ? 1 : 2;
      }
    }
    if (ter && ter.heightAt) { _v.set(p.x, ter.heightAt(p.x, p.z), p.z); if (ter.normalAt) ter.normalAt(p.x, p.z, _n); else _n.set(0, 1, 0); return 1; }
    return 0;
  }

  _soakAt(x, z) {
    const ter = this.game.terrain;
    if (!ter || !ter.soil || !ter.indexAt) return 1;
    let s = -1;
    try { const i = ter.indexAt(x, z); s = i >= 0 ? ter.soil[i] : -1; } catch (e) { s = -1; }
    // GRASS 0, DIRT 1, ROCK 2, SAND 3, PATH 4, RIVERBED 5, SUBSOIL 6: rock and paved paths do not soak
    return s === 2 || s === 4 || s < 0 ? 1 : BLOOD.soak;
  }

  pool(point, litres, kind = 'red') {
    if (!point || !(litres > 0)) return -1;
    const now = this.time, drawn = this._drawn && !!this.cfg.pool;
    const P = this.pools;
    const life = this._max ? BLOOD.poolLife.max : BLOOD.poolLife.standard;
    // existing pool nearby: just more litres
    const ex = P.near(point.x, point.y, point.z, BLOOD.poolMerge + 0.3);
    if (ex >= 0) { P.L[ex] += litres; P.rT[ex] = PoolTable.target(P.L[ex], P.rMax, P.soak[ex]); return ex; }
    let surf = 0;
    if (drawn) { surf = this._surface(point); if (surf === 0 || _n.y < 0.8) return -1; }
    else { _v.copy(point); _n.set(0, 1, 0); }
    const soak = surf === 1 ? this._soakAt(_v.x, _v.z) : 1;
    const i = P.add(_v.x, _v.y, _v.z, litres, now, life, drawn ? !!this.caps.newPools : true, soak, kind === 'ichor' ? 1 : 0);
    if (i < 0) return -1;
    if (!P.fresh) return i;                                  // merged into an existing pool (keeps its decal)
    if (P.recycled && P.handle[i] >= 0) this.decals?.remove(P.handle[i]);
    P.handle[i] = -1;
    if (drawn) {
      const D = this._decals();
      const o = this._popts || (this._popts = {});
      o.radius = Math.max(0.02, P.r[i]); o.aspect = 1; o.rot = Math.random() * 6.2832; o.dir = null;
      o.color = BLOOD.decalColors[kind] ?? BLOOD.decalColors.red; o.life = life; o.fade = 3; o.grow0 = 1; o.growT = 0;
      o.wetT = BLOOD.wetT * (soak < 1 ? 0.5 : 1) * 3; o.host = null; o.ground = surf === 1; o.quota = this.caps.decals | 0; o.maxCover = 0; o.alpha = 0.97;
      _n.normalize();
      // splats + pools together stay inside the blood decal quota: the oldest splat makes room
      while (D.count('blood') + D.count('bloodpool') >= o.quota && D.evictOldest('blood'));
      P.handle[i] = D.add('blood_pool', _v, _n, o);
      P.vis[i] = P.handle[i] >= 0 ? 1 : 0;
    }
    return i;
  }

  bloodNear(point, radius) { return point ? this.pools.litresNear(point.x, point.y, point.z, radius || 0) : 0; }

  consume(point, radius, maxLitres) {
    if (!point || !(maxLitres > 0)) return 0;
    const P = this.pools;
    let got = 0;
    for (let i = 0; i < P.n && got < maxLitres; i++) {
      if (!P.used[i]) continue;
      const dx = P.x[i] - point.x, dy = P.y[i] - point.y, dz = P.z[i] - point.z, rr = radius + P.r[i];
      if (dx * dx + dy * dy + dz * dz > rr * rr) continue;
      const take = Math.min(P.L[i], maxLitres - got);
      got += take; P.L[i] -= take;
      if (P.L[i] < 0.02) { if (P.handle[i] >= 0) this.decals?.remove(P.handle[i]); P.free(i); }
      else P.rT[i] = PoolTable.target(P.L[i], P.rMax, P.soak[i]);
    }
    return got;
  }

  // ------------------------------------------------------------------ emitters
  bleedFrom(host, localPoint, localDir, opts = null) {
    if (!this._drawn) return -1;
    if (host && !host.isObject3D && !(host.position && host.quaternion)) return -1;     // unusable host
    const kind = opts?.kind === 'ichor' ? 1 : 0;
    const flow = opts?.flow ?? 0.8;
    const life = opts?.life ?? (flow >= 0.6 ? (this._max ? BLOOD.arterial.max : BLOOD.arterial.standard) : BLOOD.venousLife);
    const drip = opts?.drip ?? (flow >= 0.6 ? BLOOD.dripAfter : 0);
    const s = this.bank.alloc(flow, life, drip, kind, this.cfg.bloodMul || 1);
    if (s < 0) return -1;
    let ht = 0, root = null;
    if (host && host.isObject3D) { ht = 1; root = host; while (root.parent) root = root.parent; }
    else if (host && host.position && host.quaternion) ht = 2;
    this.host[s] = ht ? host : null; this.root[s] = root; this.hostType[s] = ht;
    _v.set(localPoint?.x || 0, localPoint?.y || 0, localPoint?.z || 0);
    _d.set(localDir?.x || 0, localDir?.y ?? 1, localDir?.z || 0);
    if (_d.lengthSq() < 1e-8) _d.set(0, 1, 0);
    if (opts?.world && ht) {
      // world -> host local
      this._hostMatrix(s, _m); _m.invert();
      _v.applyMatrix4(_m); _d.transformDirection(_m);
    }
    _d.normalize();
    const o = s * 3;
    this.lp[o] = _v.x; this.lp[o + 1] = _v.y; this.lp[o + 2] = _v.z;
    this.ld[o] = _d.x; this.ld[o + 1] = _d.y; this.ld[o + 2] = _d.z;
    return this.bank.handle(s);
  }

  stopBleed(handle) { const s = this.bank.slotOf(handle); if (s >= 0) { this.bank.stop(s); this.host[s] = null; this.root[s] = null; } }

  _hostMatrix(s, out) {
    const h = this.host[s];
    if (this.hostType[s] === 1) { h.updateWorldMatrix?.(true, false); return out.copy(h.matrixWorld); }
    if (this.hostType[s] === 2) return out.compose(h.position, h.quaternion, _o.set(1, 1, 1));
    return out.identity();
  }

  _hostAlive(s) {
    const t = this.hostType[s], h = this.host[s];
    if (t === 0) return true;
    if (!h) return false;
    if (t === 1) {
      // attached to the scene through visible ancestors (a hidden / despawned avatar or a removed stump cap stops it)
      let o = h;
      for (let k = 0; k < 64 && o; k++) { if (o.visible === false) return false; if (o.isScene) return true; o = o.parent; }
      return false;
    }
    return h.alive !== false && !h.fading;
  }

  /** EmitterBank sink: world point / direction of the slot, then drops. */
  _emitSlot(s, mode, count, amp) {
    if (!this._hostAlive(s)) { this.bank.stop(s); this.host[s] = null; this.root[s] = null; return; }
    const o = s * 3;
    _v.set(this.lp[o], this.lp[o + 1], this.lp[o + 2]); _d.set(this.ld[o], this.ld[o + 1], this.ld[o + 2]);
    if (this.hostType[s]) { this._hostMatrix(s, _m); _v.applyMatrix4(_m); _d.transformDirection(_m); }
    const kd = this.bank.kind[s];
    if (mode === 0) {
      const k = 0.55 + 0.45 * amp;
      this._drops(_v, count, _d, BLOOD.spraySpread, BLOOD.spraySpeed[0] * k, BLOOD.spraySpeed[1] * k, kd, 1, BLOOD.sprayStretch);
      // what a pulse spills ends up in the pool under the source (merges with the cut's pool)
      if (this.cfg.pool) { _e.copy(_v); this.pool(_e, BLOOD.pulseLitres * amp, kd ? 'ichor' : 'red'); }
    } else {
      this._drops(_v, count, DOWN, 0.06, 0, 0.15, kd, 1.15);
    }
  }

  // ------------------------------------------------------------------ cut hooks (Sever.js)
  /** Lethal body cut: arterial emitter on the largest piece (body side), a short drip on the largest piece of the other side, a seed pool. */
  onCutPieces(pieces, plane, center) {
    if (!this._drawn || !pieces || !pieces.length || !plane) return;
    let a = null, b = null;
    for (const p of pieces) if (p && (!a || p.volume > a.volume)) a = p;
    if (!a) return;
    const sa = plane.distanceToPoint(a.position) >= 0 ? 1 : -1;
    for (const p of pieces) if (p && p !== a && (plane.distanceToPoint(p.position) >= 0 ? 1 : -1) !== sa && (!b || p.volume > b.volume)) b = p;
    // the cut centre on the body: the largest piece's centroid projected onto the plane (the body axis at the cut)
    const c = plane.projectPoint(a.position, _e);
    _n.copy(plane.normal).multiplyScalar(-sa);
    this.bleedFrom(a, c, _n, { flow: 0.9, world: true });
    if (b) { _n.copy(plane.normal).multiplyScalar(sa); this.bleedFrom(b, c, _n, { flow: 0.4, life: 1.5, drip: 0, world: true }); }
    this.pool(c, BLOOD.cutPoolSeed);
  }

  /** A limb came off a living avatar: arterial emitter on the stump cap, a short drip on the severed limb. */
  onSever(avatar, plane, distalSign, piece, center) {
    if (!this._drawn || !avatar || !plane) return;
    // the stump cap mesh nearest to the plane (Avatar.sever just built it on the cut bone)
    let best = null, bd = Infinity;
    const st = avatar._stumps;
    if (st) for (const cap of st) {
      if (!cap || !cap.geometry) continue;
      if (!cap.geometry.boundingSphere) cap.geometry.computeBoundingSphere();
      cap.updateWorldMatrix(true, false);
      _sph.copy(cap.geometry.boundingSphere).applyMatrix4(cap.matrixWorld);
      const d = Math.abs(plane.distanceToPoint(_sph.center));
      if (d < bd) { bd = d; best = cap; _o.copy(_sph.center); }
    }
    _n.copy(plane.normal).multiplyScalar(distalSign || 1);
    if (best) { const lc = best.geometry.boundingSphere.center; _m.copy(best.matrixWorld).invert(); _d.copy(_n).transformDirection(_m); this.bleedFrom(best, lc, _d, { flow: 0.85 }); }
    else if (center) this.bleedFrom(null, center, _n, { flow: 0.85 });
    if (piece) { _n.negate(); this.bleedFrom(piece, best ? _o : (center || piece.position), _n, { flow: 0.4, life: 1.5, drip: 0, world: true }); }
  }

  // ------------------------------------------------------------------ resting pieces feed pools
  _feed() {
    const sv = this.game.sever, list = sv && !sv.__null && sv.flesh ? sv.flesh.list : null;
    if (!list || !list.length) return;
    const now = this.game.time?.now ?? 0;
    const F = this._max ? BLOOD.feed.max : BLOOD.feed.standard;
    for (let k = 0; k < 3 && k < list.length; k++) {
      if (this._feedIdx >= list.length) this._feedIdx = 0;
      const p = list[this._feedIdx++];
      if (!p || !p.alive || p.fading || p.capMode !== 'full' || p.volume < BLOOD.feedMinVolume) continue;
      const age = now - (p.bornAt || 0);
      if (age > F[1] + 0.5) continue;
      const last = p._goreFeedT ?? p.bornAt ?? now;
      const b = p.body;
      let rest = true;
      if (b) { try { if (!b.isSleeping()) { const lv = b.linvel(); rest = lv.x * lv.x + lv.y * lv.y + lv.z * lv.z < 0.04; } } catch (e) { rest = false; } }
      if (!rest) { p._goreFeedT = now; continue; }
      const dt = Math.min(F[1], age) - Math.min(F[1], last - (p.bornAt || 0));
      p._goreFeedT = now;
      if (dt > 0) this.pool(p.position, F[0] * dt);
    }
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    this.time += dt;
    this.bucket.tick(dt);
    const P = this.pools;
    // pools: expiry + growth (visible ones resize their decal)
    for (let i = 0; i < P.n; i++) if (P.used[i] && this.time >= P.death[i]) { if (P.handle[i] >= 0) this.decals?.remove(P.handle[i]); P.free(i); }
    if (P.grow(dt) && this.decals) for (let i = 0; i < P.n; i++) if (P.used[i] && P.vis[i]) { if (!this.decals.setRadius(P.handle[i], P.r[i])) P.vis[i] = 0; }
    if (this._drawn) {
      if (this.bank.limit > 0) this.bank.tick(dt, this._sink);
      if (this.rqN) this._runRays();
      if (this.cfg.pool) this._feed();
    }
    if (this._ownsDecals && this.decals) this.decals.update(dt);
  }

  _clearVisual() {
    this.bank.clear();
    for (let s = 0; s < 12; s++) { this.host[s] = null; this.root[s] = null; }
    this.rqN = 0;
    if (this.decals) { this.decals.clear('blood'); this.decals.clear('bloodpool'); }
    const P = this.pools;
    for (let i = 0; i < P.n; i++) { P.handle[i] = -1; P.vis[i] = 0; }
    const ps = this.game.particles;
    if (ps && !ps.__null && ps.clearType) { ps.clearType('blood'); ps.clearType('ichor'); }
    this.bucket.reset();
  }

  clear(what = 'all') {
    if (what === 'all' || what === 'blood') { this._clearVisual(); this.pools.clear(); }
    else if (what === 'pieces') {
      for (let s = 0; s < 12; s++) if (this.hostType[s] === 2) { this.bank.stop(s); this.host[s] = null; }
    }
  }

  stats(out) {
    const ps = this.game.particles;
    out.blood += ps && !ps.__null ? (ps.bloodCount | 0) : 0;
    out.emitters += this.bank.count;
    out.decals += this.decals ? this.decals.count('blood') + this.decals.count('bloodpool') : 0;
    let pv = 0, L = 0;
    const P = this.pools;
    for (let i = 0; i < P.n; i++) if (P.used[i]) { L += P.L[i]; if (P.vis[i]) pv++; }
    out.pools += pv;
    out.poolLitres = L;
    out.poolsVirtual = P.count;
  }
}

function basis(n, b1, b2) {
  if (Math.abs(n.y) < 0.9) b1.set(0, 1, 0); else b1.set(1, 0, 0);
  b1.cross(n).normalize();
  b2.crossVectors(n, b1);
}
