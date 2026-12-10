// 断弧 RIFT — the signature spell, a hybrid for the LOCAL player:
//   TRACE (ゆびでなぞる): the hand takes the two-finger sword sign; while the trigger is held the fingertips draw a
//   glowing line in the air (desktop: left drag paints at the crosshair). Each release of the trigger ends one stroke;
//   up to 6 strokes can be stacked (crossing allowed). The GRIP (desktop: the other mouse button or the grip key)
//   releases them: every stroke is projected from the eye and cuts houses, trees, ground, creatures and opponents
//   exactly along the drawn shape (src/magic/trace.js).
//   CLASSIC: a quick flick (VR) or click (desktop) with nothing stacked keeps the old crescent: the swing plane (from the
//   hand's path over the last ~0.2 s) becomes a blade of severed space that flies 45 m at 38 m/s. AI rivals and network
//   replays of classic payloads always use the crescent. A tap / click while strokes are stacked removes the last one.
import * as THREE from 'three';
import * as kit from '../kit.js';
import { colorOf, palm, hapticRamp } from './common.js';
import { LocalTrace, traceExecute } from '../trace.js';

const _o = new THREE.Vector3(), _F = new THREE.Vector3(), _S = new THREE.Vector3(), _n = new THREE.Vector3();
const _p = new THREE.Vector3(), _q = new THREE.Vector3(), _d = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _m = new THREE.Matrix4(), _x = new THREE.Vector3(), _y = new THREE.Vector3(), _z = new THREE.Vector3();
const _plane = new THREE.Plane();
const _cutHit = { center: new THREE.Vector3(), radius: 0 };
const _combat = [];
const EXTRA = { n: [0, 1, 0], s: [1, 0, 0] };
const SWING_MIN = 2.2;
const CUT_OPTS = { owner: null, trenchDepth: 0.55, trenchWidth: 0.45, pushApart: 2.5 };

/** Swing basis from the hand path: S (span, along the swing), n (blade-plane normal). F must be unit. */
export function swingBasis(hand, F, outS, outN, seconds = 0.2) {
  if (hand.pastPosition) { hand.pastPosition(seconds, _p); outS.subVectors(hand.pos, _p); } else outS.copy(hand.vel);
  outS.addScaledVector(F, -outS.dot(F));
  if (outS.lengthSq() < 0.05 * 0.05) {                 // no swing: horizontal blade
    outS.crossVectors(F, _up);
    if (outS.lengthSq() < 1e-4) outS.set(1, 0, 0);
  }
  outS.normalize();
  outN.crossVectors(outS, F).normalize();
  outS.crossVectors(F, outN).normalize();
  return outS;
}

/** The flying blade (also used by the 十字断 fusion). */
export class RiftBlade {
  constructor(spells, owner, authority, origin, F, S, opts = {}) {
    this.spells = spells; this.game = spells.game; this.owner = owner; this.authority = authority;
    this.pos = origin.clone(); this.F = F.clone().normalize(); this.S = S.clone(); this.n = new THREE.Vector3().crossVectors(this.S, this.F).normalize();
    this.S.crossVectors(this.F, this.n).normalize();
    this.hw = opts.halfWidth ?? 3.5; this.speed = opts.speed ?? 38; this.range = opts.range ?? 45;
    this.damage = opts.damage ?? 45; this.color = new THREE.Color(opts.color ?? '#ff3b4e');
    this.traveled = 0; this.nextCut = 0.6; this.age = 0; this.hit = new Set(); this.dead = false;
    this.cuts = 0; this.blocked = false; this.fade = 1;
    this.local = !!opts.local;
    // tip trails: fixed ring buffers of 8 points (no per-frame array churn)
    this.tipA = new Float32Array(24); this.tipB = new Float32Array(24); this.tipHead = 0; this.tipN = 0;
    const g = this.game;
    g.vfx?.light?.(this.pos, 0xff4050, 30, 0.25);
    g.vfx?.flash?.(this.pos, 0xff6070, 1.2, 0.12);
  }
  update(dt) {
    if (this.dead) return false;
    const g = this.game, step = this.speed * dt;
    this.age += dt;
    // wards: a parry sends the blade back, a plain block dissolves it
    const w = this.spells.wardHit?.(this.pos, this.F, step + 0.3, this.owner, this.hw * 0.25);
    if (w) {
      const ward = w.ward;
      _p.copy(this.pos).addScaledVector(this.F, w.t);
      if (ward.canParry && g.time.now - ward.raisedAt <= ward.parryWindow) {
        ward.onParry?.(null, _p);
        this.F.negate(); this.n.negate();
        this.owner = ward.owner; this.authority = ward.authority !== false; this.hit.clear();
        this.traveled = Math.max(0, this.traveled - 25); this.range = Math.max(this.range, this.traveled + 30);
      } else {
        ward.onBlock?.(null, _p);
        g.particles?.burst?.('magicSparkle', _p, 1.4, this.F, { color: this.color });
        this.dead = true; return false;
      }
    }
    const prev = _q.copy(this.pos);
    this.pos.addScaledVector(this.F, step);
    this.traveled += step;
    // combatants in the swept slab
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === this.owner || !c.alive || this.hit.has(c) || (this.owner && !g.isHostile(this.owner, c))) continue;
      kit.aimPointOf(c, _p);
      _d.subVectors(_p, this.pos);
      const r = c.radius || 0.4, along = _d.dot(this.F);
      if (along > 0.75 + r || along < -step - 0.75 - r) continue;
      if (Math.abs(_d.dot(this.S)) > this.hw + r) continue;
      if (Math.abs(_d.dot(this.n)) > r + (c.height || 1.7) * 0.5) continue;
      this.hit.add(c);
      kit.hurtAs(g, this.owner, this.authority, c, this.damage, 'cut', _p, this.F);
      if (this.authority !== false && c.onCut) { _plane.setFromNormalAndCoplanarPoint(this.n, this.pos); _cutHit.center.copy(this.pos); _cutHit.radius = this.hw + 0.2; c.onCut(_plane, this.owner, _cutHit); }
      g.particles?.burst?.('bloodless', _p, 1.2, this.F);
      g.vfx?.flash?.(_p, 0xff5060, 1.1, 0.1);
      g.audio?.play?.('slash', _p, { volume: 1 });
      if (this.local) { g.rig?.hands?.right?.haptic?.(0.7, 50); g.rig?.hands?.left?.haptic?.(0.4, 40); }
    }
    // world cuts every ~1.5 m
    while (this.traveled >= this.nextCut && this.nextCut <= this.range) {
      _p.copy(this.pos).addScaledVector(this.F, this.nextCut - this.traveled);
      _plane.setFromNormalAndCoplanarPoint(this.n, _p);
      CUT_OPTS.owner = this.owner;
      const n = kit.cutWorld(g, _plane, _p, this.hw, CUT_OPTS);
      if (n > 0) { this.cuts += n; g.audio?.play?.('slash', _p, { volume: 0.9, pitch: 0.8 }); g.particles?.burst?.('stoneChips', _p, 0.8, this.F); }
      // sparks where the blade bites the ground
      const ter = g.terrain;
      if (ter && this.n.y < 0.9) {
        for (let s = -1; s <= 1; s += 2) {
          _d.copy(_p).addScaledVector(this.S, s * this.hw * 0.85);
          if (ter.inside(_d.x, _d.z) && Math.abs(ter.heightAt(_d.x, _d.z) - _d.y) < 0.6) { g.particles?.emit?.('spark', _d, 3, null); }
        }
        _d.copy(_p); if (ter.inside(_d.x, _d.z)) { const gy = ter.heightAt(_d.x, _d.z); if (Math.abs(_d.y - gy) < this.hw) { _d.y = gy + 0.1; if (Math.random() < 0.5) g.particles?.burst?.('dirtSpray', _d, 0.5, _up); } }
      }
      this.nextCut += 1.5;
    }
    if (this.traveled >= this.range) { this.dead = true; return false; }
    this._draw(prev);
    return true;
  }
  _draw() {
    const fx = this.spells.fx, c = this.color, t = this.age;
    const grow = Math.min(1, 0.35 + t / 0.09);
    const fadeK = Math.min(1, (this.range - this.traveled) / (this.range * 0.18));
    const a = Math.max(0, fadeK);
    const hw = this.hw * grow;
    // main blade + afterimages (ghost blades trailing behind)
    for (let k = 0; k < 4; k++) {
      const back = k * 1.15, s = hw * (1 - k * 0.08);
      _p.copy(this.pos).addScaledVector(this.F, -back);
      _x.copy(this.S).multiplyScalar(s); _y.copy(this.n); _z.copy(this.F).multiplyScalar(-s * 0.55);
      _m.makeBasis(_x, _y, _z).setPosition(_p);
      const al = a * (k === 0 ? 1 : 0.42 / k);
      fx.blades.add(_m, c.r * (k ? 0.8 : 1), c.g, c.b, al);
    }
    // glowing leading edge and tips (camera-facing glows along the arc: readable even edge-on)
    const gl = fx.glows;
    for (let i = 0; i <= 8; i++) {
      const th = (-70 + 140 * i / 8) * Math.PI / 180;
      _d.copy(this.pos).addScaledVector(this.S, Math.sin(th) * hw).addScaledVector(this.F, Math.cos(th) * hw * 0.55);
      gl.add(_d.x, _d.y, _d.z, 0.22 + 0.12 * Math.cos(th), 1, 0.45 + 0.3 * Math.cos(th), 0.45, 0.55 * a, 0.5);
    }
    _p.copy(this.pos).addScaledVector(this.F, hw * 0.55);
    gl.add(_p.x, _p.y, _p.z, hw * 0.9, c.r, c.g * 0.6, c.b * 0.6, 0.35 * a, 0);
    for (let s = -1; s <= 1; s += 2) {
      _d.copy(this.pos).addScaledVector(this.S, s * hw * 0.94).addScaledVector(this.F, hw * 0.55 * 0.34);
      gl.add(_d.x, _d.y, _d.z, 0.35, 1, 0.75, 0.7, 0.9 * a, 1);
      const trail = s < 0 ? this.tipA : this.tipB, h = this.tipHead * 3;
      trail[h] = _d.x; trail[h + 1] = _d.y; trail[h + 2] = _d.z;
      const n = Math.min(8, this.tipN + 1), start = (this.tipHead - n + 1 + 8) % 8;
      const rib = fx.ribbons; rib.start();
      for (let i = 0; i < n; i++) { const j = ((start + i) % 8) * 3, k = (i + 1) / n; rib.point(trail[j], trail[j + 1], trail[j + 2], 0.12 * k, c.r, c.g * 0.7, c.b * 0.7, 0.8 * k * a, 0.5 * k); }
      rib.end();
    }
    this.tipHead = (this.tipHead + 1) % 8; if (this.tipN < 8) this.tipN++;
    // a few drifting motes of torn space
    if (Math.random() < 0.6) {
      _d.copy(this.pos).addScaledVector(this.S, (Math.random() * 2 - 1) * hw * 0.8).addScaledVector(this.F, -Math.random() * 2);
      this.game.particles?.emit?.('magic', _d, 1, null);
    }
  }
}

/** The local player's trace state machine of this hand (created on first use, lives in ctx.state). */
function traceOf(ctx) { return ctx.state.tr || (ctx.state.tr = new LocalTrace(ctx)); }

export default {
  id: 'rift', kind: 'spell', category: 'rift', name: '断弧', glyph: '断', color: '#ff3b4e',
  cost: 25, cooldown: 0.7, rarity: 3, costMode: 'cast',
  fingerPose: 'sword',
  description: '二本指で空中に線をなぞり（トリガー）、グリップで解き放つ。なぞった線の向こうにあるものが、見たとおりに断ち切られる。素早く振れば三日月の刃を飛ばす。',
  /** Telekinesis leaves the grip alone while strokes are drawn / stacked (the grip releases them). */
  claimsGrip(ctx) { const tr = ctx && ctx.state && ctx.state.tr; return !!tr && tr.busy; },
  input(ctx) { if (ctx.local && ctx.state.tr) ctx.state.tr.input(); },
  update(ctx, dt) { if (ctx.local) traceOf(ctx).update(dt); },
  unequip(ctx) {
    ctx.state.loop?.stop?.(0.05); ctx.state.loop = null;
    if (ctx.state.tr) { ctx.state.tr.clear(true); ctx.state.pose = null; }
  },
  press(ctx) {
    const st = ctx.state; st.charge = 0; st.peak = 0; st.swinging = false;
    if (ctx.local) { traceOf(ctx).press(); return; }
    st.loop = ctx.sound('charge_loop', null, { loop: true, volume: 0.35, pitch: 0.6 }) || null;
  },
  hold(ctx, dt) {
    if (ctx.local) {
      if (traceOf(ctx).hold(dt) === 'flick') { this._fire(ctx); ctx.finish(); }
      return;
    }
    const st = ctx.state, h = ctx.hand, g = ctx.game, col = colorOf(this), fx = ctx.spells.fx;
    st.charge = Math.min(1, ctx.t / 0.3);
    st.loop?.setPosition?.(h.pos);
    // gathering: a thin red edge along the hand plus orbiting sparks
    palm(ctx, _o, 0.08);
    const t = g.time.real;
    const rib = fx.ribbons; rib.start();
    for (let i = 0; i <= 6; i++) {
      const k = i / 6;
      _p.copy(h.pos).addScaledVector(h.aimDir, 0.04 + 0.32 * k * st.charge);
      rib.point(_p.x, _p.y, _p.z, 0.012 * (1 - k * 0.7), col.r, col.g, col.b, 0.9 * st.charge, 0.6 * (1 - k));
    }
    rib.end();
    for (let i = 0; i < 3; i++) {
      const a = t * 11 + i * 2.09;
      _p.set(Math.cos(a), Math.sin(a * 0.7), Math.sin(a)).multiplyScalar(0.07).add(_o);
      fx.glows.add(_p.x, _p.y, _p.z, 0.025, 1, 0.5, 0.5, 0.9, 1);
    }
    fx.glows.add(_o.x, _o.y, _o.z, 0.14, col.r, col.g, col.b, 0.45 * st.charge, 0.2);
    hapticRamp(ctx, dt, 0.12 + 0.25 * st.charge, 0.08, 20);
    // swing detection (XR / AI). In flat mode the swing is read on release from the mouse drag.
    if (ctx.local && !g.rig?.isXR) return;
    const sp = h.speed;
    if (sp > SWING_MIN) {
      st.swinging = true; st.peak = Math.max(st.peak, sp);
      // the swing arc tears the air as you move
      if (h.pastPosition) {
        rib.start();
        for (let i = 6; i >= 0; i--) {
          h.pastPosition(i * 0.03, _p);
          const k = 1 - i / 6;
          rib.point(_p.x, _p.y, _p.z, 0.02 + 0.05 * k, col.r, col.g, col.b, 0.7 * k, 0.5 * k);
        }
        rib.end();
      }
      hapticRamp(ctx, dt, 0.5, 0.04, 20);
    }
    if (st.swinging && ctx.t > 0.05 && sp < Math.max(1.2, st.peak * 0.45)) { this._fire(ctx); ctx.finish(); }
  },
  release(ctx) {
    const st = ctx.state;
    if (ctx.local) {
      const tr = traceOf(ctx);
      if (ctx.cancelled) { tr.cancel(); st.charge = 0; return; }
      if (tr.release() === 'classic') this._fire(ctx);
      return;
    }
    st.loop?.stop?.(0.05); st.loop = null;
    if (ctx.cancelled) { st.charge = 0; return; }
    this._fire(ctx);
  },
  cancel(ctx) {
    if (ctx.state.tr) ctx.state.tr.cancel();
    ctx.state.loop?.stop?.(0.05); ctx.state.loop = null; ctx.state.charge = 0;
  },
  _fire(ctx) {
    const st = ctx.state, h = ctx.hand;
    st.loop?.stop?.(0.05); st.loop = null; st.charge = 0;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.aim(_F, 5, 45);
    swingBasis(h, _F, _S, _n, 0.2);
    _o.copy(h.pos).addScaledVector(_F, 0.4);
    EXTRA.n[0] = _n.x; EXTRA.n[1] = _n.y; EXTRA.n[2] = _n.z; EXTRA.s[0] = _S.x; EXTRA.s[1] = _S.y; EXTRA.s[2] = _S.z;
    ctx.haptic(1, 80);
    ctx.otherHand?.haptic?.(0.3, 40);
    ctx.cast(_o, _F, 1, EXTRA);
  },
  execute(ctx, pl) {
    const ex = pl.extra || {}, amp = pl.power >= 2;
    // traced strokes: 1 release (cut), 2 / 3 previews (the opponent sees the lines while they are drawn)
    if (ex.tc) { traceExecute(this, ctx, pl); return; }
    _F.copy(pl.dir);
    if (ex.s) _S.fromArray(ex.s); else { _S.crossVectors(_F, _up); if (_S.lengthSq() < 1e-4) _S.set(1, 0, 0); _S.normalize(); }
    const blade = new RiftBlade(ctx.spells, ctx.owner, ctx.authority !== false, pl.origin, _F, _S, {
      halfWidth: amp ? 4.8 : 3.5, damage: amp ? 60 : 45, color: this.color, local: ctx.local,
    });
    ctx.spells.effects.add(blade);
    ctx.game.audio?.play?.('rift_whoosh', pl.origin, { volume: 1 });
  },
};
