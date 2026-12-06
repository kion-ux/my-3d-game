// 結界 ward — hold to raise a hexagonal barrier on the hand (4 mana/s). Blocks projectiles, beams, blades
// and debris; raising it within 0.2 s of an impact PARRIES (projectiles fly back at their caster).
import * as THREE from 'three';
import { COLLIDE } from '../../core/config.js';
import { colorOf } from './common.js';

const _p = new THREE.Vector3(), _n = new THREE.Vector3(), _x = new THREE.Vector3(), _y = new THREE.Vector3();
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const ON = { state: 1 }, OFF = { state: 0 };
const _hit = { ward: null, t: 0 };

export class Ward {
  /**
   * @param opts {hand, side, radius=0.5, color, life (s, Infinity = until lowered), center?, normal?, local}
   */
  constructor(spells, owner, authority, opts = {}) {
    this.kind = 'ward';
    this.spells = spells; this.game = spells.game; this.owner = owner; this.authority = authority;
    this.hand = opts.hand || null; this.side = opts.side || 'left'; this.local = !!opts.local;
    this.radius = opts.radius ?? 0.5; this.color = new THREE.Color(opts.color ?? '#ffe9a8');
    this.center = (opts.center ? opts.center.clone() : new THREE.Vector3());
    this.normal = (opts.normal ? opts.normal.clone() : new THREE.Vector3(0, 0, -1));
    this.canParry = opts.canParry !== false; this.parryWindow = opts.parryWindow ?? 0.2;
    this.raisedAt = this.game.time.now; this.flash = 0; this.age = 0; this.life = opts.life ?? Infinity;
    this.lowered = false; this.lowerT = 0; this.seed = Math.random();
    this.hitU = 0; this.hitV = 0;                 // last impact in disc space (the flash ripples out from it)
    this.static = !!opts.static;
    this.owners = { kind: 'ward', ward: this, combatant: owner };
    this.body = null; this.collider = null;
    this._place(0);
    this._makeBody();
    spells.wards.push(this);
  }
  _makeBody() {
    const P = this.game.physics, R = P?.RAPIER;
    if (!R) return;
    this.body = P.createBody(R.RigidBodyDesc.kinematicPositionBased().setTranslation(this.center.x, this.center.y, this.center.z));
    const d = R.ColliderDesc.cylinder(0.04, this.radius * 0.92).setCollisionGroups(COLLIDE.held).setRestitution(0.4);
    this.collider = P.createCollider(d, this.body, this.owners);
    this._syncBody(true);
  }
  _syncBody(teleport) {
    if (!this.body) return;
    _q.setFromUnitVectors(_up, this.normal);
    const t = { x: this.center.x, y: this.center.y, z: this.center.z }, r = { x: _q.x, y: _q.y, z: _q.z, w: _q.w };
    if (teleport) { this.body.setTranslation(t, true); this.body.setRotation(r, true); }
    else { this.body.setNextKinematicTranslation(t); this.body.setNextKinematicRotation(r); }
  }
  /** Follow the hand (flat local player: in front of the camera, toward the casting side). */
  _place(dt) {
    if (this.static) return;
    const g = this.game, h = this.hand;
    if (this.local && !g.rig?.isXR && g.rig) {
      const rig = g.rig, f = rig.headForward;
      _x.crossVectors(f, _up); if (_x.lengthSq() < 1e-4) _x.set(1, 0, 0); _x.normalize();
      _p.copy(rig.head).addScaledVector(f, 0.85).addScaledVector(_x, this.side === 'left' ? -0.22 : 0.22).y -= 0.12;
      this.center.lerp(_p, dt > 0 ? 1 - Math.exp(-dt * 25) : 1);
      this.normal.copy(f);
      return;
    }
    if (!h) return;
    _p.copy(h.pos).addScaledVector(h.aimDir, 0.3);
    this.center.copy(_p);
    this.normal.copy(h.aimDir);
  }
  get parrying() { return this.canParry && this.game.time.now - this.raisedAt <= this.parryWindow; }
  /** Remember where on the disc it was hit (disc space: radius = 1), in the basis update() draws with. */
  _markHit(point) {
    if (!point) { this.hitU = 0; this.hitV = 0; return; }
    _x.crossVectors(_up, this.normal); if (_x.lengthSq() < 1e-4) _x.set(1, 0, 0); _x.normalize();
    _y.crossVectors(this.normal, _x);
    _p.subVectors(point, this.center);
    const r = Math.max(0.05, this.radius);
    this.hitU = Math.max(-1, Math.min(1, _p.dot(_x) / r)); this.hitV = Math.max(-1, Math.min(1, _p.dot(_y) / r));
  }
  onBlock(p, point) {
    const g = this.game;
    this._markHit(point);
    this.flash = Math.max(this.flash, 1);
    g.audio?.play?.('ward_block', point || this.center, { volume: 0.9 });
    g.particles?.burst?.('magicSparkle', point || this.center, this.local ? 0.3 : 0.7, this.normal, { color: this.color });
    // the disc itself ripples out from the hit; the shock ring is for onlookers (on the caster's own ward, right in
    // front of the eyes, it would read as a bright bubble over the view)
    if (!this.local) g.vfx?.ring?.(point || this.center, this.normal, { color: 0xfff0c0, radius: this.radius * 1.4, life: 0.25, width: 0.06 });
    if (this.hand?.haptic) this.hand.haptic(0.6, 50);
    g.events?.emit?.('ward:block', { ward: this, owner: this.owner, projectile: p, point });
  }
  onParry(p, point) {
    const g = this.game;
    this._markHit(point);
    this.flash = 1.8;
    g.audio?.play?.('parry', point || this.center, { volume: 1 });
    g.particles?.burst?.('magicSparkle', point || this.center, 1.5, this.normal, { color: this.color });
    g.vfx?.ring?.(point || this.center, this.normal, { color: 0xffffff, radius: this.radius * 2.6, life: 0.3, width: 0.12 });
    g.vfx?.flash?.(point || this.center, 0xfff3c0, 0.9, 0.12);
    if (this.hand?.haptic) this.hand.haptic(1, 90);
    if (p && this.local) p.thrower = this.owner;
    g.events?.emit?.('ward:parry', { ward: this, owner: this.owner, projectile: p, point });
  }
  lower() { if (!this.lowered) { this.lowered = true; this.lowerT = 0; } }
  update(dt) {
    this.age += dt;
    if (this.age > this.life || this.owner?.disposed) this.lower();   // disposed: a remote that left mid-hold
    if (this.lowered) { this.lowerT += dt; if (this.lowerT > 0.12) return false; }
    this._place(dt);
    this._syncBody(false);
    this.flash = Math.max(0, this.flash - dt * 4);
    // draw: disc + rim glows
    const fx = this.spells.fx, c = this.color;
    const up = Math.min(1, this.age / 0.08), down = this.lowered ? 1 - this.lowerT / 0.12 : 1;
    const s = this.radius * (0.4 + 0.6 * up) * (0.7 + 0.3 * down);
    _n.copy(this.normal);
    _x.crossVectors(_up, _n); if (_x.lengthSq() < 1e-4) _x.set(1, 0, 0); _x.normalize();
    _y.crossVectors(_n, _x);
    _m.makeBasis(_x.multiplyScalar(s), _y.multiplyScalar(s), _s.copy(_n).multiplyScalar(s)).setPosition(this.center);
    const parry = this.parrying ? 1 - (this.game.time.now - this.raisedAt) / this.parryWindow : 0;
    // (the parry-window pulse ripples out from the last hit, or from the centre of a freshly raised ward)
    fx.wards.add(_m, c.r, c.g, c.b, 0.85 * down, this.flash + parry * 0.8, this.seed, this.hitU, this.hitV);
    // soft aura: small and faint on the caster's own ward (it sits right in front of the eyes), larger for others
    if (this.local) fx.glows.add(this.center.x, this.center.y, this.center.z, s * 0.5, c.r, c.g, c.b, (0.05 + 0.06 * Math.min(1, this.flash)) * down, 0);
    else fx.glows.add(this.center.x, this.center.y, this.center.z, s * 1.1, c.r, c.g, c.b, (0.12 + 0.25 * this.flash) * down, 0);
    return true;
  }
  dispose() {
    if (this.body) { this.game.physics.removeBody(this.body); this.body = null; this.collider = null; }
    const i = this.spells.wards.indexOf(this); if (i >= 0) this.spells.wards.splice(i, 1);
    this.lowered = true;
  }
}

/** Earliest ward hit along p0 + dir * [0, maxT] (wards of hostile owners only; r = swept radius). */
export function wardHit(spells, p0, dir, maxT, owner, r = 0) {
  const g = spells.game, list = spells.wards;
  let best = null, bestT = Infinity;
  for (let i = 0; i < list.length; i++) {
    const w = list[i];
    if (w.lowered || w.owner === owner) continue;
    if (owner && w.owner && !g.isHostile(owner, w.owner)) continue;
    const denom = dir.dot(w.normal);
    if (Math.abs(denom) < 1e-4) continue;
    _p.subVectors(w.center, p0);
    const t = _p.dot(w.normal) / denom;
    if (t < -r || t > maxT + r || t >= bestT) continue;
    _p.copy(p0).addScaledVector(dir, t).sub(w.center);
    if (_p.length() > w.radius + r) continue;
    best = w; bestT = t;
  }
  if (!best) return null;
  _hit.ward = best; _hit.t = Math.max(0, bestT);
  return _hit;
}

export default {
  id: 'ward', kind: 'spell', category: 'light', name: '結界', glyph: '盾', color: '#ffe9a8',
  cost: 4, cooldown: 0.25, rarity: 1, costMode: 'channel',
  description: '押している間、手に六角の結界を張る。飛び道具や斬撃を防ぎ、着弾の直前に張れば跳ね返す。',
  press(ctx) {
    ctx.state.charge = 1;
    ctx.haptic(0.5, 30);
    ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, ON);
  },
  release(ctx) {
    ctx.state.charge = 0;
    ctx.cast(ctx.hand ? ctx.hand.pos : ctx.payload.origin, ctx.hand ? ctx.hand.aimDir : ctx.payload.dir, 1, OFF);
  },
  unequip(ctx) { if (ctx.state.ward) { ctx.state.ward.lower(); ctx.state.ward = null; } },
  execute(ctx, pl) {
    const st = ctx.state, g = ctx.game;
    if (pl.power >= 2) {                         // amplified: a large static barrier wall for 5 s
      _p.copy(pl.origin).addScaledVector(pl.dir, 2.2);
      new Ward(ctx.spells, ctx.owner, ctx.authority !== false, { center: _p, normal: pl.dir, radius: 1.8, life: 5, static: true, color: this.color, canParry: false });
      g.audio?.play?.('ward_block', _p, { volume: 1, pitch: 0.7 });
      return;
    }
    const on = !!(pl.extra && pl.extra.state);
    if (on) {
      if (st.ward) st.ward.lower();
      st.ward = new Ward(ctx.spells, ctx.owner, ctx.authority !== false, {
        hand: ctx.hand, side: ctx.side, local: ctx.local, color: this.color,
        center: pl.origin, normal: pl.dir,
      });
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.45, pitch: 1.6 });
    } else if (st.ward) { st.ward.lower(); st.ward = null; }
  },
};
