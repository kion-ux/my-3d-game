// Sky serpent 天蛇ヴァルナ: a ~36 m flying stone dragon-serpent (boss). A horned head (heavy skull, lower jaw, swept
// obsidian horns, brow ridges, side frills, glowing eyes) followed by 24 vertebra segments (each: a sculpted body
// boulder, an overlapping dorsal scale plate, a belly plate, fins on every third segment and a glowing spine crystal)
// that trail the head along its flight path (arc-length sampled spline of the head's own track). Every second
// segment carries a kinematic collider, so it physically sweeps debris and blocks shots.
//
//   actors.spawn('serpent', pos, { team, level, difficulty })     pos = arena centre (it circles above it)
//   serpent.boss = { name, hp, maxHp, phase, parts: [{ name, hp, maxHp, alive }] }    same events as the colossus:
//   'boss:start' 'boss:phase' 'boss:partDestroyed' 'boss:end' ({ actor, ... })     serpent.segs (live segments)
//
// Behaviour: circles the arena; DIVE (red line + ring telegraph, then it swoops through the target point: houses on
// its path burst, players are rammed; every third dive it crashes and lies STUNNED on the ground for 6 s with its head
// core exposed = 2.5x damage window); BREATH (a thin aiming beam, then a line of lightning); TAIL WHIP (when the target
// is near its tail). Body sections have hp: a section broken by damage, or ANY rift cut through a segment behind the
// neck, severs the tail behind it into falling physical debris. PHASE 2 (<= 50 %): storm sky, faster, it rides the
// thunder: lightning strikes around the target and shock rings on every dive impact.
import * as THREE from 'three';
import { Actor, Q_WORLD } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp, damp } from '../core/math.js';
import { segDist } from './Colossus.js';

const N_SEG = 24, NECK = 2.2, STEP = 0.4, TRAIL = 140;
const OVERLAP = 0.95;          // segment spacing = OVERLAP x (sum of the two scales): body boulders (±1.15 s along the
                               // spine) always overlap a little, from the 1.1 m neck to the 0.42 m tail tip
const SPINE = 0x7fe0ff, SPINE2 = 0xc8b0ff, SKIN = 0x3e5866, PLATE = 0x6f8792;
const lerp = (a, b, t) => a + (b - a) * t;
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _d = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _x = new THREE.Vector3(), _y = new THREE.Vector3(), _z = new THREE.Vector3(), _m = new THREE.Matrix4();
const _lin = new THREE.Vector3(), _ang = { x: 0, y: 0, z: 0 };
const SECTIONS = [{ name: '前胴', from: 4, to: 11 }, { name: '後胴', from: 12, to: 17 }, { name: '尾', from: 18, to: 23 }];
const SECTION_HP = 170;

/** Quaternion whose local -Z looks along `fwd` (unit) with local +Y toward `up`. */
function lookQuat(out, fwd, up = _up) {
  _z.copy(fwd).negate();
  _x.crossVectors(up, _z);
  if (_x.lengthSq() < 1e-6) _x.set(1, 0, 0);
  _x.normalize();
  _y.crossVectors(_z, _x);
  _m.makeBasis(_x, _y, _z);
  return out.setFromRotationMatrix(_m);
}

export class Serpent extends Actor {
  static def = {
    ...Actor.def, name: '天蛇ヴァルナ', hp: 1200, radius: 1.3, height: 2.6, mass: 30000, speed: 13, accel: 2, turn: 3,
    thinkHz: 4, sight: 140, flying: true, rise: 0, glow: SPINE, grabbable: false, aim: 0.5,
    hitBurst: 'stoneChips', hitSound: 'stone_hit', deathSound: 'stone_break',
    stunMax: 0.15, stunImmune: 4, stunInAttack: false,
  };

  static prepare(lib) {
    const B = { round: 0.6, rough: 0.05, soft: 0.5 };
    lib.define('sp.body', gen.boulder(0.95, 0.8, 1.15, { n: 16, jitter: 0.12, seed: 501 }), B);
    lib.define('sp.plate', gen.plate(1.35, 1.1, 0.12, { bow: 0.38, taper: 0.7, seed: 502 }), { round: 0.45, rough: 0.025, soft: 0.6 });
    lib.define('sp.fin', gen.shard(1.5, 0.2, { sides: 4, lean: -0.7, jitter: 0.1, seed: 503 }), { round: 0.3, rough: 0.03, soft: 0.4 });
    lib.define('sp.skull', gen.slab(1.5, 1.05, 2.5, { bevel: 0.4, taper: 0.72, jitter: 0.06, seed: 504 }), { ...B, detail: 2 });
    lib.define('sp.jaw', gen.slab(1.25, 0.42, 2.1, { bevel: 0.35, taper: 0.6, seed: 505 }), B);
  }

  constructor(sys, type, pos, opts = {}) {
    super(sys, type, pos, { ...opts, instant: true });
    this.difficulty = clamp(opts.difficulty ?? 0.5, 0, 1);
    this.lost = this.lost instanceof Set ? this.lost : new Set();
    this.home = new THREE.Vector3().copy(pos);
    const gy = sys.game.terrain ? sys.game.terrain.heightAt(pos.x, pos.z) : pos.y;
    this.groundY = gy;
    this.position.set(pos.x + 26, gy + 17, pos.z);
    this.vel = new THREE.Vector3(0, 0, -1).multiplyScalar(this.def.speed);
    this.phase = 1; this.dives = 0; this.diveTotal = 0;
    this.mode = 'circle'; this.modeT = 0; this.attack = null; this.cool = 3; this.stormT = 4;
    this.pts = []; for (let i = 0; i < TRAIL; i++) this.pts.push(new THREE.Vector3());
    this.ph = 0;
    this.whip = null; this._ended = false; this.whipCd = 0;
    this._blades = []; this._unsub = null; this._hitObj = { center: new THREE.Vector3(), radius: 0 }; this._plane = new THREE.Plane();
    this.boss = { name: this.name, hp: this.hp, maxHp: this.maxHp, phase: 1, parts: SECTIONS.map((s) => ({ name: s.name, hp: SECTION_HP, maxHp: SECTION_HP, alive: true })) };
  }

  // ------------------------------------------------------------------ construction
  build() {
    const rig = this.rig, R = rig.root;
    const T = (base, k = 1) => new THREE.Color(base).multiplyScalar(k * (0.9 + Math.random() * 0.2));
    // head (manual bone: full 3D orientation along the flight)
    const head = this.headB = rig.bone('head', R); head.manual = true;
    const hc = [];
    const H = (k, x, y, z, rx, ry, rz, o) => hc.push(rig.add(head, k, x, y, z, rx, ry, rz, o));
    H('sp.skull', 0, 0.1, -0.6, 0.05, 0, 0, { tint: T(SKIN, 1.05), glow: 0.4, mat: MAT.STONE });
    H('sp.jaw', 0, -0.55, -0.75, 0.12, 0, 0, { tint: T(SKIN, 0.85), glow: 0.5 });
    H('sp.plate', 0, 0.62, -0.2, -1.45, 0, 0, { tint: T(PLATE), mat: MAT.CHITIN, glow: 0.2, s: 1.05 });
    for (const s of [-1, 1]) {
      H('c.crown', 0.5 * s, 0.55, 0.35, 1.25, 0, -0.35 * s, { tint: 0x2a2630, mat: MAT.OBSIDIAN, glow: 0.7, s: 2.3 });
      H('g.spike', 0.75 * s, 0.25, 0.55, 1.45, 0, -0.9 * s, { tint: 0x2a2630, mat: MAT.OBSIDIAN, glow: 0.7, s: 3.4 });
      H('g.brow', 0.42 * s, 0.5, -1.0, 0.25, 0.3 * s, 0.25 * s, { tint: T(PLATE, 0.9), mat: MAT.CHITIN, s: 2.2 });
      H('sp.fin', 0.75 * s, -0.05, 0.2, 1.4, 0, -1.25 * s, { tint: T(PLATE, 0.8), mat: MAT.CHITIN, glow: 0.3, s: 0.9 });
      H('g.spike', 0.35 * s, -0.75, -1.45, -2.6, 0, 0.15 * s, { tint: 0xe8e0d0, glow: 0, s: 0.9 });    // fangs
    }
    this.eyes = [rig.glow(head, 'fx.eye', -0.5, 0.32, -1.25, SPINE, { s: 6, level: 2.6 }), rig.glow(head, 'fx.eye', 0.5, 0.32, -1.25, SPINE, { s: 6, level: 2.6 })];
    this.mouth = rig.glow(head, 'fx.orb', 0, -0.25, -1.9, SPINE, { s: 0.35, mode: GLOW.HALO, level: 0.2 });
    this.coreGlow = rig.glow(head, 'fx.gem', 0, 0.75, -0.3, SPINE, { s: 3, level: 1.4, rx: -0.5 });
    this.headChunks = hc;
    // vertebra segments
    this.segs = [];
    let dist = NECK, sPrev = 0;
    for (let i = 0; i < N_SEG; i++) {
      const k = i / (N_SEG - 1), s = lerp(1.1, 0.42, Math.pow(k, 1.3));
      if (i) dist += OVERLAP * (sPrev + s);              // arc distance behind the head follows the segment sizes
      sPrev = s;
      const b = rig.bone('seg', R); b.manual = true;
      const seg = { i, bone: b, s, dist, radius: 0.95 * s, chunks: [], part: null, dir: new THREE.Vector3(0, 0, -1), alive: true, off: new THREE.Vector3() };
      const add = (key, x, y, z, rx, ry, rz, o) => { const c = rig.add(b, key, x * s, y * s, z * s, rx, ry, rz, { ...o, s: (o.s ?? 1) * s }); seg.chunks.push(c); return c; };
      // long axis along the spine (flipped every other segment + a small twist for variety)
      add('sp.body', 0, 0, 0, 0, (i % 2) * Math.PI + Math.sin(i * 2.3) * 0.22, 0, { tint: T(SKIN), glow: 0.35, lag: 0.04 });
      add('sp.plate', 0, 0.55, 0.15, -1.25, 0, 0, { tint: T(PLATE, i % 2 ? 0.92 : 1), mat: MAT.CHITIN, glow: 0.2 });
      add('sp.plate', 0, -0.5, 0, 1.6, 0, 0, { tint: T(0xa8a090, 0.85), mat: MAT.CARVED, glow: 0.1, s: 0.75 });
      if (i % 3 === 1 && i < N_SEG - 2) {
        for (const sd of [-1, 1]) add('sp.fin', 0.7 * sd, 0.1, 0.3, 1.35, 0, -1.2 * sd, { tint: T(PLATE, 0.8), mat: MAT.CHITIN, glow: 0.3, s: lerp(1, 0.6, k) });
      }
      const gl = rig.glow(b, 'fx.gem', 0, 0.75 * s, 0.2 * s, i % 2 ? SPINE2 : SPINE, { s: 2.2 * s, level: 1.6, rx: -0.3 });
      seg.chunks.push(gl);
      if (i % 2 === 0) seg.part = rig.part(b, 0.9 * s, 0, 0, 0, 'body');
      this.segs.push(seg);
    }
    // straight trail behind the head
    const p = this.position;
    _d.copy(this.vel).normalize();
    this.ph = 0;                                             // ring index of the newest trail point
    for (let j = 0; j < TRAIL; j++) this._trailAt(j).copy(p).addScaledVector(_d, -STEP * (j + 1));
    this._pose(0);
  }

  init() {
    super.init();
    const g = this.game;
    this._unsub = g.events?.on?.('spell:cast', (e) => this._onCast(e)) || null;
    g.events?.emit?.('boss:start', { actor: this, boss: this.boss });
    g.audio?.play?.('boss_roar', this.position, { volume: 1, pitch: 1.2 });
    g.vfx?.flash?.(this.position, SPINE, 6, 0.4);
    g.particles?.burst?.('shockHit', this.position, 2);
  }

  // ------------------------------------------------------------------ trail (arc-length sampled head track)
  _trailAt(j) { return this.pts[((this.ph - j) % TRAIL + TRAIL) % TRAIL]; }

  _pushTrail() {
    const p = this.position;
    let newest = this._trailAt(0), d = newest.distanceTo(p), guard = 0;
    while (d >= STEP && guard++ < 40) {
      _d.subVectors(p, newest).multiplyScalar(STEP / d);
      this.ph = (this.ph + 1) % TRAIL;
      const n = this.pts[this.ph];
      n.copy(newest).add(_d);
      newest = n; d = newest.distanceTo(p);
    }
  }

  /** Point at arc distance `dist` behind the head (out). */
  _behind(dist, out) {
    const p = this.position, n0 = this._trailAt(0), r0 = n0.distanceTo(p);
    if (dist <= r0 || r0 < 1e-6) return out.lerpVectors(p, n0, r0 > 1e-6 ? dist / r0 : 0);
    const f = (dist - r0) / STEP, j = Math.floor(f);
    if (j >= TRAIL - 1) return out.copy(this._trailAt(TRAIL - 1));
    return out.lerpVectors(this._trailAt(j), this._trailAt(j + 1), f - j);
  }

  /** Head + segment bone transforms (manual bones). */
  _pose(dt) {
    const head = this.headB;
    head.wp.copy(this.position);
    _d.copy(this.vel); if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
    if (this.mode === 'breath' && this.target) { this.target.getAimPoint ? this.target.getAimPoint(_v) : _v.copy(this.target.position); _v.sub(this.position).normalize(); _d.lerp(_v, 0.7).normalize(); }
    if (this.mode === 'stunned') { _d.y = Math.min(_d.y, -0.05); _d.normalize(); }
    lookQuat(head.wq, _d);
    let prev = head.wp;
    const w = this.whip;
    for (let i = 0; i < this.segs.length; i++) {
      const sg = this.segs[i], b = sg.bone;
      this._behind(sg.dist, b.wp);
      if (w) {                                                // tail whip: lateral lash growing toward the tip
        const k = i / (N_SEG - 1);
        if (k > 0.45) {
          _x.subVectors(prev, b.wp).setY(0); _x.set(-_x.z, 0, _x.x).normalize();
          b.wp.addScaledVector(_x, w.side * Math.sin(Math.PI * clamp(w.t / w.dur, 0, 1)) * 6 * (k - 0.45) * (k - 0.45) * 4);
        }
      }
      if (this.mode === 'stunned' || this.mode === 'dead') {
        const gy = this.game.terrain ? this.game.terrain.heightAt(b.wp.x, b.wp.z) : -1e9;
        if (b.wp.y < gy + sg.radius) b.wp.y = gy + sg.radius;
      }
      sg.dir.subVectors(prev, b.wp);
      if (sg.dir.lengthSq() < 1e-6) sg.dir.set(0, 0, -1);
      sg.dir.normalize();
      lookQuat(b.wq, sg.dir);
      prev = b.wp;
    }
  }

  // ------------------------------------------------------------------ flight
  _moveFly(dt) {
    const g = this.game, p = this.position, t = g.terrain;
    this.modeT += dt;
    const speedK = this.phase > 1 ? 1.25 : 1;
    if ((this.mode === 'dive' && !this.attack?.dive) || ((this.mode === 'rear' || this.mode === 'breath') && !this.attack)) { this.mode = 'circle'; this.modeT = 0; }
    if (this.mode === 'circle' || this.mode === 'breath' || this.mode === 'rear') {
      const R = this.mode === 'breath' ? 20 : 27;
      const ang = Math.atan2(p.z - this.home.z, p.x - this.home.x) + (this.mode === 'breath' ? 0.3 : 0.55);
      const alt = this.groundY + (this.mode === 'rear' ? 24 : 15) + Math.sin(this.age * 0.7) * 3;
      _v.set(this.home.x + Math.cos(ang) * R, alt, this.home.z + Math.sin(ang) * R).sub(p).normalize();
      const sp = (this.mode === 'breath' ? 7 : this.def.speed) * speedK;
      _d.copy(this.vel).normalize().lerp(_v, 1 - Math.exp(-dt * 1.6)).normalize();
      this.vel.copy(_d).multiplyScalar(damp(this.vel.length(), sp, 2, dt));
      p.addScaledVector(this.vel, dt);
    } else if (this.mode === 'dive') {
      const a = this.attack, D = a.dive;
      D.u = Math.min(1, D.u + (D.speed * speedK * dt) / D.len);
      const u = D.u, iu = 1 - u;
      _v.set(0, 0, 0).addScaledVector(D.p0, iu * iu).addScaledVector(D.c, 2 * iu * u).addScaledVector(D.p2, u * u);
      this.vel.subVectors(_v, p).divideScalar(Math.max(dt, 1e-4));
      p.copy(_v);
      if (!D.hit && u >= 0.5) this._diveImpact(a);
      if (this.mode === 'dive' && u >= 1) { this.mode = 'circle'; this.modeT = 0; this._endAttack(); }
    } else if (this.mode === 'stunned') {
      this.vel.multiplyScalar(Math.exp(-dt * 6));
      p.addScaledVector(this.vel, dt);
      // the body slumps onto the ground
      for (let j = 0; j < TRAIL; j++) {
        const q = this.pts[j];
        const gy = t ? t.heightAt(q.x, q.z) : q.y;
        q.y = damp(q.y, gy + 0.7, 1.2, dt);
      }
      if (this.modeT > 6) { this.mode = 'circle'; this.modeT = 0; this.vel.set(0, 9, 0); this.cool = 1.5; this.coreGlow.glow = 1.4; this.rig.dirty = true; g.audio?.play?.('boss_roar', p, { volume: 1, pitch: 1.1 }); }
    }
    if (t) {
      const floor = t.heightAt(p.x, p.z) + (this.mode === 'stunned' ? 1.0 : 1.2);
      if (p.y < floor) { p.y = floor; if (this.vel.y < 0) this.vel.y = 0; }
    }
    this.velocity.copy(this.vel);
    this.yaw = Math.atan2(-this.vel.x, -this.vel.z);
    this._pushTrail();
    this._placeBody(false);
    this.center.copy(p);
  }

  _placeBody(teleport) {
    const p = this.position;
    if (teleport) this.body.setTranslation(p, true); else this.body.setNextKinematicTranslation(p);
  }

  _syncRoot() { this.rig.root.pos.copy(this.position); this.rig.root.ry = this.yaw; }

  // ------------------------------------------------------------------ AI
  think(dt) {
    const g = this.game;
    const tg = this.findTarget();
    if (this.cool > 0) this.cool -= dt;
    if (this.phase > 1) {
      this.stormT -= dt;
      if (this.stormT <= 0 && tg && this.mode !== 'stunned') { this.stormT = lerp(5, 2.8, this.difficulty); this._storm(tg); }
    }
    if (!tg || this.attack || this.mode !== 'circle' || this.cool > 0) return;
    const dist = this.targetDist;
    // tail close to the target -> whip
    let tailNear = false;
    for (let i = Math.floor(this.segs.length * 0.5); i < this.segs.length; i++) if (this.segs[i].bone.wp.distanceTo(tg.position) < 8) { tailNear = true; break; }
    const W = [['dive', 2.2], ['breath', dist < 55 ? 1.6 : 0.3]];
    if (this.whipCd > 0) this.whipCd -= dt;
    if (tailNear && this.segs.length > 8 && this.whipCd <= 0) W.push(['whip', 1.4]);
    let sum = 0; for (const w of W) sum += w[1];
    let r = Math.random() * sum, k = W[0][0];
    for (const w of W) { r -= w[1]; if (r <= 0) { k = w[0]; break; } }
    this._startAttack(k);
    void g;
  }

  _startAttack(kind) {
    const g = this.game, tg = this.target;
    if (!tg) return;
    const a = this.attack = { kind, t: 0, tel: [], hits: new Set(), aim: new THREE.Vector3() };
    if (kind === 'dive') {
      // rear up, telegraph the swoop line on the ground, then dive through the target point
      this.mode = 'rear'; this.modeT = 0;
      this.leadPoint(tg, this.position, 20, a.aim, 0.5);
      if (g.terrain) a.aim.y = g.terrain.heightAt(a.aim.x, a.aim.z);
      a.wind = lerp(1.6, 1.1, this.difficulty) * (this.phase > 1 ? 0.8 : 1);
      a.tel.push(g.vfx?.telegraph?.(a.aim, 4.5, a.wind + 1.4, 0xff3020));
      _d.subVectors(a.aim, this.position).setY(0).normalize();
      for (let i = -3; i <= 4; i++) {
        if (!i) continue;
        _v.copy(a.aim).addScaledVector(_d, i * 3.2); if (g.terrain) _v.y = g.terrain.heightAt(_v.x, _v.z);
        a.tel.push(g.vfx?.telegraph?.(_v, 1.8, a.wind + 1.2, 0xff5030));
      }
      g.audio?.play?.('boss_roar', this.position, { volume: 1, pitch: 0.9 });
    } else if (kind === 'breath') {
      this.mode = 'breath'; this.modeT = 0;
      a.wind = lerp(1.4, 0.9, this.difficulty);
      tg.getAimPoint ? tg.getAimPoint(a.aim) : a.aim.copy(tg.position);
      this._mouth(_v);
      a.tel.push(g.vfx?.beam?.(_v, a.aim, { color: 0xff4060, width: 0.06, life: a.wind }));
      _v2.copy(tg.position); a.tel.push(g.vfx?.telegraph?.(_v2, 2.4, a.wind + 0.2, 0xff4060));
      g.audio?.play?.('charge_loop', this.position, { volume: 0.8, pitch: 0.5 });
    } else if (kind === 'whip') {
      a.wind = 0.5; this.whipCd = 7;
      this.whip = { t: -a.wind, dur: 0.8, side: Math.random() < 0.5 ? 1 : -1 };
      const tip = this.segs[this.segs.length - 1].bone.wp;
      a.tel.push(g.vfx?.telegraph?.(_v.copy(tip).setY(g.terrain ? g.terrain.heightAt(tip.x, tip.z) : tip.y), 6, 1.2, 0xff5030));
      g.audio?.play?.('whoosh', tip, { volume: 1, pitch: 0.4 });
    }
  }

  _endAttack() {
    const a = this.attack;
    if (a) for (const tl of a.tel) tl?.kill?.();
    this.attack = null; this.whip = null;
    this.cool = lerp(2.6, 1.2, this.difficulty) * (this.phase > 1 ? 0.7 : 1) + Math.random();
    if (this.mode !== 'stunned') { this.mode = 'circle'; this.modeT = 0; }
  }

  _mouth(out) { return out.set(0, -0.25, -2.1).applyQuaternion(this.headB.wq).add(this.headB.wp); }

  act(dt) {
    const a = this.attack, g = this.game;
    if (this.whip) this.whip.t += dt;
    if (!a) return;
    a.t += dt;
    if (a.kind === 'dive' && this.mode === 'rear' && a.t >= a.wind) {
      // build the swoop: quadratic curve through the aim point (lowest at u = 0.5)
      const p0 = this.position.clone(), low = a.aim.clone(); low.y += 1.6;
      _d.subVectors(low, p0).setY(0).normalize();
      const p2 = low.clone().addScaledVector(_d, 30); p2.y = this.groundY + 15;
      const c = low.clone().multiplyScalar(2).addScaledVector(p0, -0.5).addScaledVector(p2, -0.5);
      a.dive = { p0, c, p2, u: 0, len: p0.distanceTo(low) + low.distanceTo(p2), speed: 30, hit: false, low };
      this.mode = 'dive'; this.modeT = 0;
      g.audio?.play?.('whoosh', this.position, { volume: 1.2, pitch: 0.3 });
    }
    if (a.kind === 'dive' && this.mode === 'dive') this._diveSweep(a);
    if (a.kind === 'breath') {
      this.mouth.glow = 0.2 + 2.5 * clamp(a.t / a.wind, 0, 1); this.rig.dirty = true;
      if (!a.fired && a.t >= a.wind) { a.fired = true; this._breathFire(a); }
      if (a.t >= a.wind + 0.6) { this.mouth.glow = 0.2; this.rig.dirty = true; this._endAttack(); }
    }
    if (a.kind === 'whip' && this.whip) {
      const w = this.whip;
      if (w.t > 0 && w.t < w.dur) this._whipHits(a);
      if (w.t >= w.dur) this._endAttack();
    }
  }

  /** Dive: smash everything near the head along the path, ram hostiles. */
  _diveSweep(a) {
    const g = this.game, p = this.position, t = g.terrain;
    const gy = t ? t.heightAt(p.x, p.z) : 0;
    if (p.y - gy < 9) g.pieces?.applyImpulseSphere?.(p, 4, 18, { dir: _d.copy(this.vel).normalize(), coneCos: -0.3, owner: this, damage: 90, breakStatic: true, up: 0.4 });
    for (const c of g.combatants()) {
      if (c === this || !g.isHostile(this, c) || a.hits.has(c)) continue;
      if ((c.center || c.position).distanceTo(p) < 3.2 + (c.radius || 0.4)) { a.hits.add(c); this.meleeHit(c, 30, 13); }
    }
  }

  _diveImpact(a) {
    const g = this.game, D = a.dive, p = D.low;
    D.hit = true;
    this.dives++; this.diveTotal++;
    g.grass?.push?.(p, 8, 1);
    g.particles?.burst?.('dustPuff', p, 2);
    g.audio?.play?.('boss_stomp', p, { volume: 1, pitch: 1.2 });
    if (this.phase > 1) {                                       // rides the thunder: shock ring on impact
      g.worldFX?.shock?.(p, 6, 18 * this.dmgScale, this);
      g.vfx?.ring?.(p, null, { color: SPINE2, radius: 8, life: 0.6, width: 0.5 });
      g.vfx?.beam?.(_v.copy(p).setY(p.y + 40), p, { color: SPINE2, width: 0.4, life: 0.3 });
      g.audio?.play?.('lightning', p, { volume: 1 });
    }
    if (this.dives >= 3) {                                      // crash: stunned on the ground, head core exposed
      this.dives = 0;
      this.mode = 'stunned'; this.modeT = 0;
      this.position.copy(p);
      this.vel.multiplyScalar(0.3);
      for (const tl of a.tel) tl?.kill?.();
      this.attack = null;
      this.coreGlow.glow = 4; this.rig.dirty = true;
      g.worldFX?.explode?.(p, { radius: 5, damage: 24 * this.dmgScale, force: 10, crater: 0.8, owner: this, vfx: 'earth' });
      g.ui?.toast?.('天蛇が墜ちた！ 頭の核を狙え', 2.5);
    }
  }

  _breathFire(a) {
    const g = this.game, from = this._mouth(_v2).clone();
    // a little tracking toward where the target is now (weaker bosses track less)
    const tg = this.target;
    if (tg && tg.alive) { tg.getAimPoint ? tg.getAimPoint(_v) : _v.copy(tg.position); a.aim.lerp(_v, 0.35 + 0.4 * this.difficulty); }
    _d.subVectors(a.aim, from).normalize();
    let len = 55;
    const h = g.physics?.raycast?.(from, _d, len, { groups: Q_WORLD });
    if (h) len = h.toi ?? h.timeOfImpact ?? (h.point ? from.distanceTo(h.point) : len);
    const end = _v.copy(from).addScaledVector(_d, len).clone();
    g.vfx?.beam?.(from, end, { color: 0xbfe6ff, width: 0.45, life: 0.45 });
    g.vfx?.beam?.(from, end, { color: SPINE2, width: 0.9, life: 0.25 });
    g.vfx?.light?.(end, 0x9fd8ff, 60, 0.4);
    g.audio?.play?.('lightning', from, { volume: 1.2, pitch: 0.7 });
    for (const c of g.combatants()) {
      if (c === this || !g.isHostile(this, c)) continue;
      if (segDist(c.center || c.position, from, end) < 1.8 + (c.radius || 0.4)) g.worldFX?.damage?.(c, 26 * this.dmgScale, 'shock', this, c.center || c.position, _d);
    }
    g.worldFX?.shock?.(end, 3, 14 * this.dmgScale, this);
    g.pieces?.applyImpulseSphere?.(end, 3, 12, { owner: this, damage: 60, breakStatic: true, up: 0.6 });
    g.particles?.burst?.('shockHit', end, 1.5);
  }

  _whipHits(a) {
    const g = this.game, n = this.segs.length;
    const tip = this.segs[n - 1].bone.wp;
    g.pieces?.applyImpulseSphere?.(tip, 3, 14, { owner: this, damage: 60, breakStatic: true, up: 0.4 });
    for (const c of g.combatants()) {
      if (c === this || !g.isHostile(this, c) || a.hits.has(c)) continue;
      for (let i = Math.floor(n * 0.5); i < n; i++) {
        if (this.segs[i].bone.wp.distanceTo(c.center || c.position) < 2.6 + this.segs[i].radius) { a.hits.add(c); this.meleeHit(c, 22, 11); break; }
      }
    }
  }

  /** Phase 2: lightning strikes rain around the target (telegraphed rings, then bolts from the sky). */
  _storm(tg) {
    const g = this.game, t = g.terrain;
    for (let i = 0; i < 3; i++) {
      const p = new THREE.Vector3(tg.position.x + (Math.random() - 0.5) * 10, 0, tg.position.z + (Math.random() - 0.5) * 10);
      if (i === 0) { p.x = tg.position.x; p.z = tg.position.z; }
      p.y = t ? t.heightAt(p.x, p.z) : tg.position.y;
      g.vfx?.telegraph?.(p, 2.6, 0.95 + i * 0.25, 0xc8b0ff);
      this._strikes = this._strikes || [];
      this._strikes.push({ p, at: this.age + 0.95 + i * 0.25 });
    }
  }

  _updateStrikes() {
    const L = this._strikes;
    if (!L || !L.length) return;
    const g = this.game;
    for (let i = L.length - 1; i >= 0; i--) {
      const s = L[i];
      if (this.age < s.at) continue;
      L.splice(i, 1);
      g.vfx?.beam?.(_v.copy(s.p).setY(s.p.y + 45), s.p, { color: 0xe0d0ff, width: 0.35, life: 0.25 });
      g.worldFX?.shock?.(s.p, 2.6, 18 * this.dmgScale, this);
      g.particles?.burst?.('shockHit', s.p, 1.2);
      g.vfx?.light?.(s.p, 0xb0a0ff, 50, 0.25);
      g.audio?.play?.('lightning', s.p, { volume: 0.9 });
    }
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    super.update(dt);
    if (!this.alive) return;
    this._updateStrikes();
    if (this._blades.length) this._trackBlades(dt);
    const b = this.boss;
    b.hp = Math.max(0, this.hp); b.maxHp = this.maxHp; b.phase = this.phase;
    if (this.phase === 1 && this.hp <= this.maxHp * 0.5) this._enterPhase2();
  }

  animate(dt) {
    this._pose(dt);
    const t = this.age;
    this.rig.setGlowLevel((this.phase > 1 ? 1.3 : 1) * (1 + 0.25 * Math.sin(t * 3)) * (this.mode === 'stunned' ? 1.6 : 1));
    if (this.mode === 'stunned') this.coreGlow.gscale = 1 + 0.3 * Math.sin(t * 9);
  }

  _enterPhase2() {
    const g = this.game;
    this.phase = 2; this.boss.phase = 2;
    g.sky?.setMood?.('storm', 3);
    this.rig.setGlowColor(SPINE2);
    g.events?.emit?.('boss:phase', { actor: this, phase: 2, boss: this.boss });
    g.vfx?.flash?.(this.position, SPINE2, 8, 0.5);
    g.audio?.play?.('boss_roar', this.position, { volume: 1.2, pitch: 0.8 });
    this.stormT = 1.5;
  }

  // ------------------------------------------------------------------ damage / severing
  absorb(amount, type, source, point, dir) {
    if (!point || type === 'fall') return amount * 0.7;
    const hd = point.distanceTo(this.position);
    let best = -1, bd = hd;
    for (let i = 0; i < this.segs.length; i++) { const d = point.distanceTo(this.segs[i].bone.wp) - this.segs[i].radius; if (d < bd) { bd = d; best = i; } }
    if (best < 0) {                                             // the head: its core is exposed while stunned
      if (this.mode === 'stunned') { this.game.particles?.burst?.('shockHit', point, 0.5); return amount * 2.5; }
      return amount;
    }
    const sec = SECTIONS.findIndex((s) => best >= s.from && best <= s.to);
    if (sec >= 0) {
      const part = this.boss.parts[sec];
      if (part.alive) {
        part.hp -= amount;
        if (part.hp <= 0) { this._sever(SECTIONS[sec].from, null, source); }
      }
    }
    return amount * 0.6;
  }

  onCut(plane, owner, hit) {
    if (!this.alive) { super.onCut(plane, owner, hit); return; }
    const c = hit && hit.center, r = hit ? hit.radius : 4;
    let best = -1, bd = Infinity;
    for (let i = 0; i < this.segs.length; i++) {
      const sg = this.segs[i], w = sg.bone.wp;
      if (Math.abs(plane.distanceToPoint(w)) > sg.radius + 0.4) continue;
      const d = c ? w.distanceTo(c) : 0;
      if (c && d > r + sg.radius + 1) continue;
      if (d < bd) { bd = d; best = i; }
    }
    if (best >= 4) this._sever(best, plane, owner);
    else if (best >= 0) { this.game.particles?.burst?.('stoneChips', this.segs[best].bone.wp, 1); }
  }

  /** Everything from segment `from` back falls off as physical debris. */
  _sever(from, plane, owner) {
    if (from >= this.segs.length || from < 1) return;
    const g = this.game, rig = this.rig, pieces = [];
    const at = this.segs[from].bone.wp.clone();
    for (let i = from; i < this.segs.length; i++) {
      const sg = this.segs[i];
      sg.alive = false;
      for (const ch of sg.chunks) {
        if (!ch.alive) continue;
        if (ch.layer === 1) { if (ch.inst >= 0) rig.r.release(1, ch.inst); ch.inst = -1; ch.alive = false; continue; }
        _lin.copy(this.vel).multiplyScalar(0.25); _lin.y -= 1;
        _ang.x = (Math.random() - 0.5) * 3; _ang.y = (Math.random() - 0.5) * 3; _ang.z = (Math.random() - 0.5) * 3;
        const p = rig.detach(ch, _lin, _ang, owner);
        if (p) pieces.push(p);
      }
      if (sg.part) { rig.removePart(sg.part); sg.part = null; }
      const bi = rig.bones.indexOf(sg.bone);
      if (bi >= 0) sg.bone.wp.set(0, -9999, 0);
    }
    if (plane && g.pieces?.slicePiece) {
      for (const p of pieces) {
        if (!p.alive || Math.abs(plane.distanceToPoint(p.position)) > (p.radius || 1) * 0.8) continue;
        try { g.pieces.slicePiece(p, plane, { owner, separation: 1 }); } catch (e) { g.reportError('serpent.slice', e); }
      }
    }
    const removed = this.segs.length - from;
    this.segs.length = from;
    // sections behind the cut are gone
    SECTIONS.forEach((s, k) => {
      const part = this.boss.parts[k];
      if (part.alive && s.to >= from) {
        part.alive = false; part.hp = 0;
        this.lost.add(s.name);
        try { this.onLimbLost?.(s.name); } catch (e) { /* optional hook */ }
        g.events?.emit?.('boss:partDestroyed', { actor: this, part, name: s.name, key: `sec${k}` });
      }
    });
    g.particles?.burst?.('stoneChips', at, 2);
    g.particles?.burst?.('shockHit', at, 1.5);
    g.audio?.play?.('stone_break', at, { volume: 1.2, pitch: 0.6 });
    g.audio?.play?.('boss_roar', this.position, { volume: 1, pitch: 1.4 });
    if (this.alive) { this.hp -= removed * 12; if (this.hp <= 0) this.die(owner, 'cut'); }
  }

  onLimbLost(name) { /* sections: the serpent flies on, shorter */ }

  // The rift blade tests combatants by their aim point (the head): a blade through the long body far behind the head
  // would miss. Hostile rift casts are therefore traced here against every body segment (same slab test as the blade).
  _onCast(e) {
    if (!this.alive || !e || !e.owner || e.remote || !this.game.isHostile(this, e.owner)) return;
    if (e.spellId !== 'rift' && e.spellId !== 'crosscut') return;
    if (e.extra && e.extra.tc) return;                 // traced rift (src/magic/trace.js) tests the segments itself
    const ex = e.extra || {}, F = e.dir.clone().normalize();
    const S = Array.isArray(ex.s) ? new THREE.Vector3().fromArray(ex.s) : new THREE.Vector3().crossVectors(F, _up);
    if (S.lengthSq() < 1e-4) S.set(1, 0, 0);
    S.normalize();
    const n = Array.isArray(ex.n) ? new THREE.Vector3().fromArray(ex.n).normalize() : new THREE.Vector3().crossVectors(S, F).normalize();
    if (this._blades.length < 6) this._blades.push({ o: e.origin.clone(), F, S, n, hw: e.power >= 2 ? 4.8 : 3.5, t: 0, owner: e.owner, done: false });
  }

  _trackBlades(dt) {
    const L = this._blades;
    for (let k = L.length - 1; k >= 0; k--) {
      const b = L[k];
      b.t += dt;
      const dist = 38 * b.t;
      if (dist > 46 || b.done) { L.splice(k, 1); continue; }
      _v.copy(b.o).addScaledVector(b.F, dist);
      for (let i = 1; i < this.segs.length; i++) {
        const sg = this.segs[i], r = sg.radius;
        _d.subVectors(sg.bone.wp, _v);
        if (Math.abs(_d.dot(b.F)) > 38 * dt + 0.75 + r || Math.abs(_d.dot(b.S)) > b.hw + r || Math.abs(_d.dot(b.n)) > r + 0.3) continue;
        b.done = true;
        this._plane.setFromNormalAndCoplanarPoint(b.n, _v);
        this._hitObj.center.copy(_v); this._hitObj.radius = b.hw + 0.2;
        this.game.worldFX?.damage?.(this, 30, 'cut', b.owner, sg.bone.wp, b.F);
        if (this.alive) this.onCut(this._plane, b.owner, this._hitObj);
        break;
      }
    }
  }

  // ------------------------------------------------------------------ death
  onDeath(source, type) {
    const g = this.game;
    this.mode = 'dead';
    if (this._unsub) { this._unsub(); this._unsub = null; }
    if (this.attack) { for (const tl of this.attack.tel) tl?.kill?.(); this.attack = null; }
    this.boss.hp = 0;
    if (!this._ended) { this._ended = true; g.events?.emit?.('boss:end', { actor: this, boss: this.boss, killer: source }); }
    g.audio?.play?.('boss_roar', this.position, { volume: 1.2, pitch: 0.6 });
    const m = g.modes?.current;
    if (!m || typeof m._bossDown !== 'function') g.slowMo?.(1.4, 0.3);
  }

  dispose() {
    if (this._unsub) { this._unsub(); this._unsub = null; }
    if (this.attack) { for (const tl of this.attack.tel) tl?.kill?.(); this.attack = null; }
    if (!this._ended) { this._ended = true; this.game.events?.emit?.('boss:end', { actor: this, boss: this.boss }); }
    super.dispose();
  }
}
