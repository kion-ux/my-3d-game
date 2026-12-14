// Unit tests for the weapon grip archetypes (src/arsenal/lib/grips.js): edge quality from the blade pose and the
// swing velocity, the two-hand slide grip (shaft coordinate, leverage, orientation, k cap), stab-and-stick
// (binding, drawn pose at the binding, pull-out), paired mirror detection, and the Actor weapon timers.
// Run: node tests/unit/weapon-archetypes.test.mjs
import assert from 'node:assert/strict';
import * as THREE from 'three';
import {
  edgeAlign, swingNormal, NormalRing, edgeQuality, EDGE_ASSIST, shaftCoord, grip2Lever, grip2Step, grip2K, GRIP2,
  stickDepth, twistDelta, mirrorScore, stickTry, stickStep, STICK, gripsPre, gripsEnd,
} from '../../src/arsenal/lib/grips.js';
import { gripPose, gripDir } from '../../src/arsenal/lib/core.js';
import { melee, bow, gun, thrown, shield } from '../../src/arsenal/lib/weapons.js';
import { paired } from '../../src/arsenal/lib/grips.js';
import { Actor } from '../../src/actors/Actor.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const near = (a, b, e = 1e-6) => assert.ok(Math.abs(a - b) <= e, `${a} ≈ ${b} (±${e})`);
const V = (x, y, z) => new THREE.Vector3(x, y, z);

// minimal VR hand context (local XR player hand at the origin, blade along -Z, flat normal +X)
function vrCtx(opts = {}) {
  const game = { rig: { isXR: opts.xr !== false }, time: { now: 0, frame: 0 }, reportError() {} };
  const btn = (p) => ({ pressed: p, down: false, fresh: false, consume() {} });
  const hand = { pos: V(0, 1.2, 0), quat: new THREE.Quaternion(), vel: V(0, 0, 0), speed: 0, buttons: { trigger: btn(true), grip: btn(false) }, connected: true };
  const other = { pos: V(0.4, 1.0, 0.2), quat: new THREE.Quaternion(), vel: V(0, 0, 0), speed: 0, buttons: { trigger: btn(false), grip: btn(false) }, connected: true, haptic() {} };
  return {
    game, hand, otherHand: other, side: 'right', local: opts.local !== false, def: { id: 'probe' }, state: {}, active: true, authority: true,
    owner: null, haptic() {}, sound() {}, cast() {},
  };
}
const swingState = (vx, vy, vz) => ({ vel: V(vx, vy, vz) });

test('edgeAlign: edge leading = 1, flat slap = 0, 45 deg ≈ 0.29', () => {
  near(edgeAlign(V(1, 0, 0), V(0, -1, 0)), 1);
  near(edgeAlign(V(1, 0, 0), V(1, 0, 0)), 0);
  near(edgeAlign(V(1, 0, 0), V(Math.SQRT1_2, -Math.SQRT1_2, 0)), 1 - Math.SQRT1_2, 1e-9);
});

test('swingNormal: unit cross product, zero for a pure thrust', () => {
  const o = V(0, 0, 0);
  swingNormal(V(0, 0, -1), V(0, -1, 0), o); near(o.length(), 1); near(Math.abs(o.x), 1);
  swingNormal(V(0, 0, -1), V(0, 0, -1), o); near(o.length(), 0);
});

test('NormalRing: steady plane = 1, plane turning 30 deg in 0.08 s = 0, stale samples ignored', () => {
  const r = new NormalRing(8);
  for (let i = 0; i < 8; i++) r.push(i / 72, 1, 0, 0);
  near(r.steady(8 / 72, 1, 0, 0), 1);
  const r2 = new NormalRing(8);
  for (let i = 0; i <= 6; i++) { const a = (i / 6) * 30 * Math.PI / 180; r2.push(i / 72, Math.cos(a), Math.sin(a), 0); }
  const a1 = (6 / 6) * 30 * Math.PI / 180 + (30 / 6) * Math.PI / 180 * 1;   // keep turning
  assert.ok(r2.steady(7 / 72, Math.cos(a1), Math.sin(a1), 0) < 0.05, 'turning plane is unsteady');
  near(r.steady(5, 0, 1, 0), 1);   // 5 s later: old samples do not count
});

test('edgeQuality: aligned VR swing q = 1, flat slap q < 0.3, wobbling plane lowers q, desktop / AI = assist', () => {
  const ctx = vrCtx();
  // aligned chop: blade -Z, flat +X, velocity -Y (edge leads) over several frames
  let st = swingState(0, -6, 0), out;
  for (let i = 0; i < 8; i++) { ctx.game.time.now = i / 72; out = edgeQuality(ctx, st, undefined, {}); }
  near(out.q, 1, 1e-6); near(out.edge, 1, 1e-9); assert.equal(out.hasFlat, true);
  // flat slap: velocity along the flat normal
  const ctx2 = vrCtx(); st = swingState(6, 0, 0);
  for (let i = 0; i < 8; i++) { ctx2.game.time.now = i / 72; out = edgeQuality(ctx2, st, undefined, {}); }
  assert.ok(out.q < 0.3, `flat slap q ${out.q}`);
  // a 30 deg tilt of the flat: edge = 1 - sin(30) = 0.5
  const ctx3 = vrCtx(); ctx3.hand.quat.setFromAxisAngle(V(0, 0, 1), Math.PI / 6); st = swingState(0, -6, 0);
  for (let i = 0; i < 4; i++) { ctx3.game.time.now = i / 72; out = edgeQuality(ctx3, st, undefined, {}); }
  near(out.edge, 0.5, 1e-6);
  // wobble: the blade rolls 6 deg per frame about its axis while chopping -> the swing plane turns 34 deg in 0.08 s
  const ctx4 = vrCtx(); st = swingState(0, -6, 0);
  for (let i = 0; i < 8; i++) {
    ctx4.game.time.now = i / 72;
    ctx4.hand.quat.setFromAxisAngle(V(0, 1, 0), (i * 6) * Math.PI / 180);
    st.vel.set(0, -6, 0);
    out = edgeQuality(ctx4, st, undefined, {});
  }
  assert.ok(out.steady < 0.2, `steady ${out.steady}`);
  assert.ok(out.q < 0.2, `wobbling q ${out.q}`);
  // desktop (local, no XR) and AI (VirtualHand-like) get the assist
  const d = vrCtx({ xr: false }); out = edgeQuality(d, swingState(6, 0, 0), undefined, {});
  near(out.q, EDGE_ASSIST); assert.equal(out.hasFlat, false);
  const ai = vrCtx({ local: false }); ai.hand._want = {}; out = edgeQuality(ai, swingState(6, 0, 0), undefined, {});
  near(out.q, EDGE_ASSIST);
});

test('edgeQuality: custom flat normal (def.flat) and cost < 0.01 ms per call', () => {
  const ctx = vrCtx(); ctx.def.flat = [0, 1, 0];
  let out = edgeQuality(ctx, swingState(0, -6, 0), undefined, {});
  near(out.edge, 0, 1e-9);                       // now the flat faces the chop
  const st = swingState(0, -6, 0);
  const N = 20000, t0 = performance.now();
  for (let i = 0; i < N; i++) { ctx.game.time.now = i / 72; out = edgeQuality(ctx, st, undefined, {}); }
  const ms = (performance.now() - t0) / N;
  console.log(`   edgeQuality ${(ms * 1000).toFixed(2)} us/call`);
  assert.ok(ms < 0.01, `edgeQuality ${ms} ms`);
});

test('shaftCoord / grip2Lever: on the shaft within tol, leverage from the spacing', () => {
  const sh = [0.1, -0.4];
  near(shaftCoord(V(0.02, 0.03, -0.25), sh, 0.08), -0.25);
  assert.ok(Number.isNaN(shaftCoord(V(0.1, 0, -0.25), sh, 0.08)));
  near(shaftCoord(V(0, 0, -0.45), sh, 0.08), -0.4);          // beyond the end but within tol
  assert.ok(Number.isNaN(shaftCoord(V(0, 0, -0.6), sh, 0.08)));
  near(grip2Lever(0, 0, 0.45), 0.8); near(grip2Lever(0, -0.45, 0.45), 1.4); near(grip2Lever(0, -0.225, 0.45), 1.1);
  near(grip2Lever(0, -2, 0.45), 1.4);
});

test('grip2Step: other hand on the shaft -> on, lever, blade turns toward the hands line; off -> cap + droop', () => {
  const ctx = vrCtx({ local: false });             // remote-style hand: the held grip counts without the input pre-pass
  const G = { ...GRIP2, shaft: [0.1, -0.45], spacing: 0.45 };
  ctx.otherHand.pos.set(0, 1.2 + 0.1, -0.3); ctx.otherHand.buttons.grip.pressed = true;
  const g = grip2Step(ctx, G, 1 / 72);
  assert.equal(g.on, false, 'the other hand is 0.1 m off the shaft: no grip (tol 0.08)');
  ctx.otherHand.pos.set(0, 1.2 + 0.05, -0.3);
  grip2Step(ctx, G, 1 / 72);
  assert.equal(ctx.state.g2.on, true);
  near(ctx.state.g2.s, -0.3, 1e-9);
  near(ctx.state.g2.lever, grip2Lever(0, -0.3, 0.45), 1e-9);
  near(grip2K(ctx, G, 1), ctx.state.g2.lever, 1e-9);
  // drawn blade direction: 70 % toward the hands line (0, 0.05, -0.3)
  const d = gripDir(ctx, 0, 0, -1, V(0, 0, 0));
  const want = V(0, 0.05, -0.3).normalize().lerp(V(0, 0, -1), 0.3).normalize();
  assert.ok(d.angleTo(want) < 1e-3, `dir ${d.toArray()} want ${want.toArray()}`);
  // slide: the hand moves along the shaft
  ctx.otherHand.pos.set(0, 1.2, -0.1); grip2Step(ctx, G, 1 / 72); near(ctx.state.g2.s, -0.1, 1e-9);
  // release: one hand -> k capped, the blade droops below the hand's aim
  ctx.otherHand.buttons.grip.pressed = false;
  for (let i = 0; i < 40; i++) grip2Step(ctx, G, 1 / 72);
  assert.equal(ctx.state.g2.on, false);
  near(grip2K(ctx, G, 2), G.capWithout);
  const d2 = gripDir(ctx, 0, 0, -1, V(0, 0, 0));
  near(Math.atan2(-d2.y, -d2.z), G.droop, 0.01);
  // desktop assist: on, mid shaft, no pose override
  const dk = vrCtx({ xr: false }); grip2Step(dk, G, 1 / 72);
  assert.equal(dk.state.g2.on, true); assert.ok(!dk.state.pose || !dk.state.pose.on);
  gripsEnd(ctx); assert.equal(ctx.state.g2.on, false); assert.equal(ctx.state.pose.on, false);
});

test('stickDepth / twistDelta / mirrorScore', () => {
  near(stickDepth(V(0, 0, -1.1), V(0, 0, -1), V(0, 0, -1)), 0.1, 1e-9);
  near(stickDepth(V(0, 0, -0.9), V(0, 0, -1), V(0, 0, -1)), 0);
  near(stickDepth(V(0, 0, -3), V(0, 0, -1), V(0, 0, -1), 0.3), 0.3);
  near(twistDelta(V(1, 0, 0), V(0, 1, 0), V(0, 0, 1)), 90, 1e-9);
  near(twistDelta(V(1, 0, 0), V(0, -1, 0), V(0, 0, 1)), -90, 1e-9);
  near(twistDelta(V(1, 0, 0.3), V(1, 0, -0.2), V(0, 0, 1)), 0, 1e-9);
  const right = V(1, 0, 0);
  near(mirrorScore(V(-1, 0, -1), V(1, 0, -1), right), 1, 1e-9);   // symmetric swing
  near(mirrorScore(V(1, 0, 0), V(1, 0, 0), right), 0);            // both sweep to the right: not mirrored
  near(mirrorScore(V(0, -1, 0), V(0, -1, 0), right), 1, 1e-9);    // double chop
});

test('stick: thrust binds to a piece, weapon drawn at the binding, pull-out releases; wedge-only ignores thrusts', () => {
  const ctx = vrCtx();
  const cfg = { base: 0.1, reach: 0.3, stick: { ...STICK } };
  const piece = { alive: true, static: true, position: V(0, 1.2, -0.5), quaternion: new THREE.Quaternion() };
  const released = [];
  cfg.stick.onRelease = (c, s, reason) => released.push(reason);
  assert.equal(stickTry(ctx, cfg, 'piece', piece, V(0, 1.2, -0.38), { thrust: false, wedge: false }), false, 'a plain swing does not stick');
  assert.equal(stickTry(ctx, cfg, 'piece', piece, V(0, 1.2, -0.38), { thrust: true, wedge: false }), true);
  const s = ctx.state.stuck;
  assert.equal(s.kind, 'piece'); near(s.depth, 0.02, 1e-6); near(s.point.z, -0.4, 1e-9);
  // the hand drifts 0.1 m sideways: still stuck, the drawn blade stays where it went in
  ctx.hand.pos.x += 0.1; ctx.game.time.now += 1 / 72;
  assert.equal(stickStep(ctx, cfg, 1 / 72), true);
  const gp = gripPose(ctx, V(0, 0, 0), new THREE.Quaternion());
  near(gp.x, 0, 1e-6); near(gp.z, 0, 1e-6);
  // the piece moves: the binding follows it
  piece.position.x += 0.05; stickStep(ctx, cfg, 1 / 72);
  near(s.point.x, 0.05, 1e-6);
  // pull back fast along the blade -> released ('pull'), pose override off
  ctx.hand.vel.set(0, 0, 2.5); stickStep(ctx, cfg, 1 / 72);
  assert.equal(ctx.state.stuck, null); assert.deepEqual(released, ['pull']); assert.equal(ctx.state.pose.on, false);
  // trigger released / time out / piece destroyed
  ctx.hand.vel.set(0, 0, 0);
  stickTry(ctx, cfg, 'piece', piece, V(0, 1.2, -0.38), { thrust: true }); ctx.active = false; stickStep(ctx, cfg, 1 / 72);
  ctx.active = true;
  stickTry(ctx, cfg, 'piece', piece, V(0, 1.2, -0.38), { thrust: true }); piece.alive = false; stickStep(ctx, cfg, 1 / 72);
  piece.alive = true;
  const c2 = { ...cfg, stick: { ...cfg.stick, hold: false, time: 0.4 } };
  stickTry(ctx, c2, 'piece', piece, V(0, 1.2, -0.38), { thrust: true });
  for (let i = 0; i < 40 && ctx.state.stuck; i++) stickStep(ctx, c2, 1 / 72);
  assert.deepEqual(released, ['pull', 'release', 'gone', 'time']);
  const w = { ...cfg, stick: { ...cfg.stick, on: 'wedge' } };
  assert.equal(stickTry(ctx, w, 'piece', piece, V(0, 1.2, -0.38), { thrust: true, wedge: false }), false);
  assert.equal(stickTry(ctx, w, 'piece', piece, V(0, 1.2, -0.38), { thrust: false, wedge: true }), true);
  gripsEnd(ctx, 'unequip'); assert.equal(released[released.length - 1], 'unequip');
});

test('stick: a stabbed body is pinned and dragged at <= dragSpeed, unpinned on release', () => {
  const ctx = vrCtx();
  const pins = [];
  const body = { alive: true, position: V(0, 0.2, -0.6), yaw: 0, pin(p, by, s, d) { pins.push([p.clone(), s, d]); }, unpin() { pins.push('unpin'); } };
  const cfg = { base: 0.1, reach: 0.3, stick: { ...STICK, dragSpeed: 3 } };
  assert.equal(stickTry(ctx, cfg, 'body', body, V(0, 1.2, -0.38), { thrust: true }), true);
  assert.equal(pins.length, 1); near(pins[0][2], 3);
  ctx.hand.pos.z += 0.1; stickStep(ctx, cfg, 1 / 72);          // carry the body back with the blade (slow)
  near(pins[1][0].z, -0.3, 1e-6);
  body.alive = false; stickStep(ctx, cfg, 1 / 72);
  assert.equal(ctx.state.stuck, null); assert.equal(pins[pins.length - 1], 'unpin');
});

test('gripsPre resets the pose override each frame; factories stamp def.arch', () => {
  const ctx = vrCtx(); ctx.state.pose = { on: true, p: V(1, 2, 3), q: new THREE.Quaternion() };
  gripsPre(ctx, {}, 1 / 72); assert.equal(ctx.state.pose.on, false);
  assert.equal(melee({}).arch, 'melee');
  assert.equal(melee({ grip2: {} }).arch, 'grip2');
  assert.equal(typeof melee({ grip2: {} }).claimsGrip, 'function');
  assert.equal(melee({ stick: {}, thrust: { speed: 2 } }).arch, 'stick');
  assert.equal(paired({}).arch, 'paired'); assert.equal(paired({}).offhandModel, true);
  assert.equal(bow({}).arch, 'bow'); assert.equal(gun({}).arch, 'gun'); assert.equal(thrown({}).arch, 'throw'); assert.equal(shield({}).arch, 'shield');
});

test('Actor weapon timers: disarm / pin (drag wish) / bind / knockdown', () => {
  const a = Object.create(Actor.prototype);
  Object.assign(a, { alive: true, position: V(0, 0, 0), def: { flying: false }, _wfx: null, knocked: false, wishX: 0, wishY: 0, wishZ: 0 });
  assert.equal(a._weaponFxStep(0.1), 0); assert.equal(a.isDisarmed('left'), false);
  a.disarm('left', 1); assert.equal(a.isDisarmed('left'), true); assert.equal(a.isDisarmed('right'), false);
  a.pin(V(0, 1, -0.5), 'me', 0.3, 3); assert.equal(a.pinned, true);
  assert.equal(a._weaponFxStep(0.1), 1);
  a._pinWish(); near(a.wishX, 0); near(a.wishZ, 0);                 // offset kept: no pull yet
  a.pin(V(0, 1, -1.5), 'me', 0.3, 3); a._pinWish();                 // the blade moved 1 m: drag at 3 m/s
  near(Math.hypot(a.wishX, a.wishZ), 3, 1e-9); assert.ok(a.wishZ < 0);
  a.unpin('other'); assert.equal(a.pinned, true); a.unpin('me'); assert.equal(a.pinned, false);
  a.bind('arm_l', 0.5); assert.equal(a.isBound('arm_l'), true); assert.equal(a.isBound('leg_r'), false); assert.equal(a.isBound(), true);
  a.knockdown(0.3); assert.equal(a._weaponFxStep(0.1), 2); assert.equal(a.knocked, true);
  for (let i = 0; i < 12; i++) a._weaponFxStep(0.1);
  assert.equal(a.knocked, false); assert.equal(a.isDisarmed('left'), false); assert.equal(a.isBound(), false);
});

console.log(`${n} tests passed`);
