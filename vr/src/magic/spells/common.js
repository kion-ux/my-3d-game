// Shared helpers for the core spells (visual "feel" building blocks: charge orbs, haptic ramps).
import * as THREE from 'three';

const _p = new THREE.Vector3(), _q = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _c = new THREE.Color(), _w = new THREE.Color(1, 0.96, 0.85);

/** Cached linear THREE.Color of a def (def.color css). */
export function colorOf(def) {
  if (!def._col) def._col = new THREE.Color(def.color || '#ffffff');
  return def._col;
}

/** Palm point: a little in front of the grip along the aim. */
export function palm(ctx, out, fwd = 0.1) {
  const h = ctx.hand;
  return out.copy(h.pos).addScaledVector(h.aimDir, fwd);
}

/** Haptic ramp while charging/channelling: pulses every `interval` s with intensity `k` (0..1). */
export function hapticRamp(ctx, dt, k, interval = 0.075, ms = 30) {
  const st = ctx.state;
  st._hT = (st._hT || 0) - dt;
  if (st._hT <= 0) { st._hT = interval; ctx.haptic(Math.min(1, k), ms); }
}

/** Charging orb at the palm: white-hot core, coloured halo, orbiting motes and a spiral of light. */
export function drawChargeOrb(ctx, pos, charge, col, opts = {}) {
  const fx = ctx.spells.fx, gl = fx.glows, rib = fx.ribbons, t = ctx.game.time.real;
  const size = (opts.size ?? 0.06) + (opts.grow ?? 0.1) * charge;
  const flick = 1 + 0.08 * Math.sin(t * 37) + 0.05 * Math.sin(t * 23.7);
  const dark = !!opts.dark;
  gl.add(pos.x, pos.y, pos.z, size * 1.15 * flick, col.r * 1.3, col.g * 1.2, col.b * 1.1, dark ? 0.45 : 0.95, dark ? 0 : 0.35 + 0.65 * charge);
  gl.add(pos.x, pos.y, pos.z, size * 2.3, col.r, col.g, col.b, (dark ? 0.3 : 0.24) * (0.4 + 0.6 * charge), 0);
  const motes = opts.motes ?? 3 + Math.round(charge * 3);
  const h = ctx.hand;
  _a.set(0, 1, 0); if (Math.abs(h.aimDir.y) > 0.9) _a.set(1, 0, 0);
  _b.crossVectors(h.aimDir, _a).normalize(); _a.crossVectors(_b, h.aimDir).normalize();
  const R = size * (1.5 - charge * 0.35), spin = (opts.spin ?? 6) + charge * 8;
  for (let i = 0; i < motes; i++) {
    const ang = t * spin * (i % 2 ? -1 : 1) + i * 2.399;
    const tilt = Math.sin(t * 3 + i) * 0.6;
    _p.copy(pos).addScaledVector(_a, Math.cos(ang) * R).addScaledVector(_b, Math.sin(ang) * R).addScaledVector(h.aimDir, tilt * R * 0.5);
    gl.add(_p.x, _p.y, _p.z, 0.018 + 0.012 * charge, col.r * 1.4, col.g * 1.3, col.b * 1.2, 0.9, 0.8);
  }
  if (opts.spiral !== false && charge > 0.05) {
    // inward spiral of light feeding the orb
    rib.start();
    const turns = 1.6, n = 22, base = t * 5;
    for (let i = 0; i <= n; i++) {
      const k = i / n, ang = base + k * turns * Math.PI * 2, r = R * 1.15 * (1 - k) + size * 0.35;
      _p.copy(pos).addScaledVector(_a, Math.cos(ang) * r).addScaledVector(_b, Math.sin(ang) * r);
      rib.point(_p.x, _p.y, _p.z, 0.003 + 0.006 * k, col.r, col.g, col.b, k * charge * 0.7, 0.4 * k);
    }
    rib.end();
  }
}

/** Launch burst at the hand (flash + sparks + punch haptic). */
export function releaseBurst(ctx, pos, col, scale = 1, preset = 'magicSparkle') {
  const g = ctx.game;
  ctx.spells.fx.glows.add(pos.x, pos.y, pos.z, 0.35 * scale, col.r, col.g, col.b, 1, 1);
  g.particles?.burst?.(preset, pos, 0.5 * scale, ctx.hand ? ctx.hand.aimDir : null, { color: col });
  ctx.haptic(Math.min(1, 0.6 + 0.3 * scale), 45);
}

/** Throw direction/speed: hand velocity when swung fast (VR / AI), otherwise the assisted aim. */
export function throwVector(ctx, outDir, baseSpeed, minThrow = 1.5) {
  const h = ctx.hand, g = ctx.game;
  ctx.aim(outDir, 6, 80);
  let speed = baseSpeed;
  const canThrow = !ctx.local || g.rig?.isXR;
  if (canThrow && h.speed > minThrow) {
    _q.copy(h.vel).divideScalar(h.speed);
    const cs = _q.dot(outDir);
    if (cs > Math.cos(30 * Math.PI / 180)) outDir.lerp(_q, 0.35).normalize();     // aim-assisted throw
    else outDir.copy(_q);
    speed += Math.min(h.speed, 9) * 1.4;
  }
  return speed;
}

export { _w as WHITE_HOT };
