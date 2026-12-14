// Unit tests for src/arsenal/lib/morph.js (form registry, begin / end state machine, form HP absorb + overflow,
// movement set, revert gesture, attack bindings, curse / scale / petrify on others, ik2, no allocations in update).
// Run: timeout 120 node tests/unit/morph.test.mjs   (spawns itself once with --expose-gc for the heap probe)
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import * as M from '../../src/arsenal/lib/morph.js';

let failed = 0, passed = 0;
function check(cond, msg) {
  if (cond) passed++;
  else { failed++; console.error('  FAIL:', msg); }
}
function section(name) { console.log(`- ${name}`); }
const near = (a, b, e = 1e-6) => Math.abs(a - b) <= e;

// ------------------------------------------------------------------ fakes
function emitter() {
  const m = new Map();
  return {
    on(n, f) { if (!m.has(n)) m.set(n, []); m.get(n).push(f); },
    emit(n, e) { this.log.push(n); for (const f of m.get(n) || []) f(e); },
    log: [],
  };
}
class Btn { constructor() { this.pressed = false; } }
function fakeHand(side) {
  return { side, connected: true, pos: { x: 0, y: 1.3, z: -0.4 }, vel: { x: 0, y: 0, z: 0 }, aimDir: { x: 0, y: 0, z: -1 }, speed: 0,
    buttons: { trigger: new Btn(), grip: new Btn() }, hapticN: 0, haptic() { this.hapticN++; } };
}
function fakeGame() {
  const g = {
    events: emitter(), time: { now: 0 }, settings: {}, errors: [],
    reportError(l, e) { this.errors.push(`${l}: ${e && e.message}`); },
    rig: {
      isXR: false, headYaw: 0, inputBlocked: false, head: { x: 0, y: 1.62, z: 0 },
      flat: { keys: new Set() }, hands: { left: fakeHand('left'), right: fakeHand('right') },
      scale: 1, shift: 0, fades: 0,
      setWorldScale(s, ease, shift) { this.scale = s; this.shift = shift; this.lastEase = ease; },
      comfortFade() { this.fades++; },
    },
    actors: {
      list: [], spawned: 0,
      spawn(type, pos, opts) {
        if (this.full) return null;
        this.spawned++;
        const a = { type, opts, alive: true, position: { x: pos.x, y: pos.y, z: pos.z, set(x, y, z) { this.x = x; this.y = y; this.z = z; } }, hp: 30,
          expire() { this.alive = false; }, die() { this.alive = false; this.died = true; },
          damage(d) { this.hp -= d; if (this.hp <= 0) this.alive = false; return d; } };
        this.list.push(a);
        return a;
      },
      live() { return this.list.filter((a) => a.alive).length; },
    },
    net: { extras: {}, setExtra(k, v) { if (v === null || v === undefined) delete this.extras[k]; else this.extras[k] = v; } },
    spells: { localCaster: { enabled: true, cancelled: 0, cancelAll() { this.cancelled++; } }, handView: { visible: true, setVisible(v) { this.visible = v; } } },
  };
  return g;
}
function fakePlayer(g) {
  const p = {
    game: g, kind: 'player', isLocal: true, team: 'player', alive: true, radius: 0.28, height: 1.7, mana: 100, hp: 100,
    position: { x: 0, y: 0, z: 0, set(x, y, z) { this.x = x; this.y = y; this.z = z; } },
    motion: { gravityScale: 1, maxFall: 40, speedScale: 1, jumpScale: 1, airControl: 1, airJumps: 0, noFallDamage: false },
    morph: M.createState(), room: true, bodies: [],
    setBody({ radius, height }) { this.radius = radius; this.height = height; this.bodies.push([radius, height]); },
    findBodySpot(r, h, out) { if (!this.room) return null; out.x = this.position.x + 0.5; out.y = 0; out.z = this.position.z; return out; },
    shiftTo(p) { this.position.x = p.x; this.position.y = p.y; this.position.z = p.z; this.shifted = (this.shifted || 0) + 1; },
    spendMana(c) { if (this.mana < c) return false; this.mana -= c; return true; },
    resetMotion() { const m = this.motion; m.gravityScale = 1; m.maxFall = 40; m.speedScale = 1; m.jumpScale = 1; m.airControl = 1; m.airJumps = 0; m.noFallDamage = false; },
  };
  g.player = p;
  return p;
}
function step(p, dt = 1 / 72, n = 1) { for (let i = 0; i < n; i++) { p.game.time.now += dt; p.resetMotion(); M.update(p, dt); M.tick(p.game, dt); } }

// ------------------------------------------------------------------ registry
section('registerForm');
let threw = (f) => { try { f(); return false; } catch (e) { return true; } };
check(threw(() => M.registerForm({ id: 'Bad-Id' })), 'bad id throws');
check(threw(() => M.registerForm({ id: 't_kind', kind: 'blob' })), 'unknown kind throws');
check(threw(() => M.registerForm({ id: 't_body', kind: 'body' })), 'body form without body.type throws');
check(threw(() => M.registerForm({ id: 't_att', attacks: { right: { on: 'trigger' } } })), 'attack without fn throws');
const T = M.registerForm({
  id: 't_giant', kind: 'self', name: 'テスト巨人', hp: 50, bleed: 0.5, duration: 5,
  view: { scale: 3, ease: 0.5 }, motion: { speedScale: 1 }, damageTypes: { fire: 0.5, fall: 0 },
  attacks: { right: { on: 'trigger', fn(st) { st.data.hits = (st.data.hits || 0) + 1; }, cd: 0.3 }, left: { on: 'swing', speed: 2, fn(st) { st.data.swings = (st.data.swings || 0) + 1; } } },
});
check(Object.isFrozen(T) && Object.isFrozen(T.view) && Object.isFrozen(T.motion), 'def frozen (deep)');
check(threw(() => M.registerForm({ id: 't_giant' })), 'duplicate throws');
check(M.formOf('t_giant') === T && M.formOf('nope') === null, 'formOf');
check(M.formIds().includes('t_giant') && M.formIds().includes('_scale'), 'formIds incl. built-in _scale');
check(T.view.capsule === null && near(M.capsuleFor(T, 3).r, 0.84) && near(M.capsuleFor(T, 3).h, 5.1), 'default capsule = human x scale');
check(near(M.eyeFor(T, 3).eye, 4.86) && near(M.eyeFor(T, 3).shift, 0), 'default eye = 1.62 x scale, no shift');
const W = M.registerForm({ id: 't_wolf', kind: 'body', body: { type: 'wolf' }, hp: 40, view: { scale: 1, eye: 0.85, capsule: { r: 0.3, h: 0.95 } }, motion: { speedScale: 1.9 } });
check(near(M.eyeFor(W, 1).shift, 0.85 - 1.62), 'form eye shift');
check(W.body.hideNear === 0.45 && W.body.follow === 'yaw', 'body defaults');

// ------------------------------------------------------------------ begin / end
section('begin / end');
{
  const g = fakeGame(), p = fakePlayer(g);
  check(M.begin(p, 'nope') === null && p.morph.lastRefusal === 'unknown', 'unknown refused');
  p.room = false;
  check(M.begin(p, 't_giant') === null && p.morph.lastRefusal === 'room', 'no room -> refused');
  check(p.radius === 0.28 && g.rig.scale === 1, 'refusal changes nothing');
  p.room = true;
  const st = M.begin(p, 't_giant');
  check(st && st.def === T && M.active(p) === T, 'begin');
  check(p.shifted === 1 && near(p.position.x, 0.5), 'moved to the free spot');
  check(near(p.radius, 0.84) && near(p.height, 5.1), 'capsule grown');
  check(g.rig.scale === 3 && g.rig.lastEase === 0.5 && g.rig.fades === 1, 'view scaled with ease + comfort fade');
  check(g.net.extras.mf === 't_giant' && g.net.extras.sc === 3, 'net extras mf / sc');
  check(g.spells.localCaster.enabled === false && g.spells.handView.visible === false, 'hands suspended');
  check(M.begin(p, 't_giant') === null && p.morph.lastRefusal === 'already', 'already refused');
  check(g.events.log.includes('morph:begin') && g.events.log.includes('morph:refuse'), 'events');
  // movement set
  step(p);
  check(near(p.motion.speedScale, Math.sqrt(3)) && near(p.motion.jumpScale, Math.sqrt(3)) && p.motion.noFallDamage, 'giant movement set');
  check(M.end(p, 'revert') && !M.active(p), 'end');
  check(near(p.radius, 0.28) && near(p.height, 1.7) && g.rig.scale === 1 && g.rig.shift === 0, 'capsule + view restored');
  check(!('mf' in g.net.extras) && !('sc' in g.net.extras), 'extras cleared');
  check(g.spells.localCaster.enabled === true && g.spells.handView.visible === true, 'hands restored');
  check(!M.end(p, 'revert'), 'second end is a no-op');
  step(p);
  check(p.motion.speedScale === 1, 'no movement change after end');
  // disabled casting stays disabled after a form (mode blocked casting before)
  g.spells.localCaster.enabled = false;
  M.begin(p, 't_giant'); M.end(p, 'revert');
  check(g.spells.localCaster.enabled === false, 'caster enabled state restored, not forced on');
  g.spells.localCaster.enabled = true;
  // dead
  p.alive = false;
  check(M.begin(p, 't_giant') === null && p.morph.lastRefusal === 'dead', 'dead refused');
  p.alive = true;
}

section('ending paths: timeout / death / respawn / mode / mana / body');
{
  const g = fakeGame(), p = fakePlayer(g);
  M.begin(p, 't_giant');
  step(p, 0.1, 49);
  check(M.active(p), 'alive before duration');
  step(p, 0.1, 2);
  check(!M.active(p) && p.morph.lastEnd === 'timeout', 'timeout');
  M.begin(p, 't_giant'); g.events.emit('kill', { target: p });
  check(!M.active(p) && p.morph.lastEnd === 'death', 'kill event ends');
  M.begin(p, 't_giant'); g.events.emit('player:respawn', { player: p });
  check(!M.active(p) && p.morph.lastEnd === 'respawn', 'respawn ends');
  M.begin(p, 't_giant'); g.events.emit('mode:start', {});
  check(!M.active(p) && p.morph.lastEnd === 'mode' && g.rig.lastEase === 0, 'mode change ends instantly');
  M.begin(p, 't_giant'); p.alive = false; step(p);
  check(!M.active(p) && p.morph.lastEnd === 'death', 'dead in update ends'); p.alive = true;
  const U = M.registerForm({ id: 't_upkeep', upkeep: 50, duration: 30 });
  p.mana = 30; M.begin(p, U.id); step(p, 0.1, 8);
  check(!M.active(p) && p.morph.lastEnd === 'mana', 'upkeep runs dry -> mana');
  const st = M.begin(p, 't_wolf');
  check(st && st.body && st.body.type === 'wolf' && st.body.morphHost === p && st.body.noTarget, 'body actor spawned and glued');
  check(st.body.opts.morphHost === p && st.body.opts.team === 'player', 'spawn opts');
  check(near(p.radius, 0.3) && near(p.height, 0.95) && near(g.rig.shift, 0.85 - 1.62), 'wolf capsule + eye shift');
  p.position.set(3, 0, 4); step(p);
  check(st.body.position.x === 3 && st.body.position.z === 4, 'body follows the feet');
  st.body.alive = false; step(p);
  check(!M.active(p) && p.morph.lastEnd === 'body', 'body killed externally -> end');
  g.actors.full = true;
  check(M.begin(p, 't_wolf') === null && p.morph.lastRefusal === 'slot', 'no actor slot -> refused');
  g.actors.full = false;
  const st2 = M.begin(p, 't_wolf'); const b2 = st2.body; M.end(p, 'hp');
  check(b2.died === true, 'hp end bursts the body (die)');
  const st3 = M.begin(p, 't_wolf'); const b3 = st3.body; M.end(p, 'revert');
  check(b3.alive === false && !b3.died, 'revert expires the body quietly');
}

section('100x begin / end leaks nothing');
{
  const g = fakeGame(), p = fakePlayer(g);
  for (let i = 0; i < 100; i++) { M.begin(p, i % 2 ? 't_wolf' : 't_giant'); step(p); M.end(p, 'revert'); }
  check(g.actors.live() === 0 && g.actors.spawned === 50, `no live body actors (${g.actors.live()})`);
  check(near(p.radius, 0.28) && near(p.height, 1.7) && g.rig.scale === 1 && g.rig.shift === 0, 'body + view back to normal');
  check(Object.keys(g.net.extras).length === 0 && g.spells.localCaster.enabled && g.spells.handView.visible, 'extras / hands');
  check(M.timedCount(g) === 0 && g.errors.length === 0, `no timed records / errors (${g.errors.join('; ')})`);
}

// ------------------------------------------------------------------ absorb
section('form HP absorbs first, overflow x bleed');
{
  const g = fakeGame(), p = fakePlayer(g);
  check(M.absorb(p, 10, 'magic') === 10, 'not transformed: passes through');
  M.begin(p, 't_giant');
  check(M.absorb(p, 30, 'magic') === 0 && p.morph.hp === 20, 'absorbed 30 of 50');
  check(M.absorb(p, 20, 'fire') === 0 && p.morph.hp === 10, 'fire x0.5');
  check(M.absorb(p, 100, 'fall') === 0 && p.morph.hp === 10, 'fall immune');
  const over = M.absorb(p, 30, 'magic');
  check(near(over, 10), `overflow (30-10) x 0.5 = 10 (got ${over})`);
  check(p.morph.hp === 0 && M.active(p), 'pool broken, still active until update');
  check(near(M.absorb(p, 8, 'magic'), 4), 'further hits pass x bleed');
  step(p);
  check(!M.active(p) && p.morph.lastEnd === 'hp', 'ends with hp on the next update');
  const S = M.registerForm({ id: 't_skin', hp: 0, damageTypes: { cut: 0.25 } });
  M.begin(p, S.id);
  check(M.absorb(p, 40, 'cut') === 10 && M.absorb(p, 40, 'magic') === 40, 'no pool: type factors only');
  M.end(p, 'revert');
}

// ------------------------------------------------------------------ revert gesture
section('revert gesture');
{
  const g = fakeGame(), p = fakePlayer(g), rig = g.rig, L = rig.hands.left, R = rig.hands.right;
  M.registerForm({ id: 't_long', duration: Infinity });
  // desktop R
  rig.flat.keys.add('KeyR');
  M.begin(p, 't_long'); step(p, 1 / 72, 3);
  check(M.active(p), 'R held from before the form does not revert');
  rig.flat.keys.delete('KeyR'); step(p); rig.flat.keys.add('KeyR'); step(p);
  check(!M.active(p) && p.morph.lastEnd === 'revert', 'desktop R reverts');
  rig.flat.keys.delete('KeyR');
  // XR: hands at the face
  rig.isXR = true;
  const atFace = () => { L.pos = { x: -0.06, y: 1.6, z: -0.12 }; R.pos = { x: 0.06, y: 1.6, z: -0.12 }; };
  const away = () => { L.pos = { x: -0.3, y: 1.2, z: -0.4 }; R.pos = { x: 0.3, y: 1.2, z: -0.4 }; };
  atFace(); M.begin(p, 't_long'); step(p, 1 / 72, 72);
  check(M.active(p), 'hands already at the face when the form begins: no revert until they leave');
  away(); step(p, 1 / 72, 3); atFace(); step(p, 1 / 72, 30);
  check(M.active(p), 'not yet after 0.42 s');
  step(p, 1 / 72, 14);
  check(!M.active(p) && p.morph.lastEnd === 'revert', 'both hands at the face 0.6 s reverts');
  check(L.hapticN > 10, 'haptic ramp');
  away(); M.begin(p, 't_long'); step(p); L.pos = { x: -0.06, y: 1.6, z: -0.12 }; step(p, 1 / 72, 72);
  check(M.active(p), 'one hand is not enough');
  // giant: radius scales with the view
  M.end(p, 'revert');
  rig.head = { x: 0, y: 4.86, z: 0 };
  M.begin(p, 't_giant'); away(); step(p);   // hands 3.6 m below the giant's eyes: armed
  L.pos = { x: -0.3, y: 4.7, z: -0.4 }; R.pos = { x: 0.3, y: 4.7, z: -0.4 }; step(p, 1 / 72, 50);
  check(!M.active(p) && p.morph.lastEnd === 'revert', 'giant: face radius x scale');
  rig.isXR = false;
}

// ------------------------------------------------------------------ attacks
section('attack bindings');
{
  const g = fakeGame(), p = fakePlayer(g), R = g.rig.hands.right, L = g.rig.hands.left;
  R.buttons.trigger.pressed = true;
  const st = M.begin(p, 't_giant');
  step(p, 1 / 72, 3);
  check(!st.data.hits, 'the casting press does not fire the form attack');
  R.buttons.trigger.pressed = false; step(p); R.buttons.trigger.pressed = true; step(p);
  check(st.data.hits === 1, 'trigger edge fires');
  R.buttons.trigger.pressed = false; step(p); R.buttons.trigger.pressed = true; step(p);
  check(st.data.hits === 1, 'cooldown 0.3 s blocks');
  R.buttons.trigger.pressed = false; step(p, 1 / 72, 25); R.buttons.trigger.pressed = true; step(p);
  check(st.data.hits === 2, 'fires again after the cooldown');
  L.buttons.trigger.pressed = true; L.speed = 2; step(p);
  check(!st.data.swings, 'swing needs speed x sqrt(scale)');
  L.speed = 4; step(p);
  check(st.data.swings === 1, 'swing fires');
  g.rig.inputBlocked = true; L.speed = 5; step(p);
  check(st.data.swings === 1, 'blocked input: no attack');
  M.end(p, 'revert');
}

// ------------------------------------------------------------------ others
section('curse / setScaleTimed / petrify');
{
  const g = fakeGame(), p = fakePlayer(g);
  M.registerForm({ id: 't_critter', kind: 'critter', body: { type: 'temari' }, duration: 6 });
  const foe = { game: g, alive: true, team: 'enemy', position: { x: 5, y: 0, z: 5, copy(v) { this.x = v.x; this.y = v.y; this.z = v.z; } }, hp: 100,
    status: {}, damage(d) { this.hp -= d; }, scale: 1, setScale(s) { this.scale = s; } };
  check(M.curse(foe, 't_critter', 2, p), 'curse');
  const critter = g.actors.list[g.actors.list.length - 1];
  check(foe.aiPaused && foe.hidden && critter.type === 'temari' && critter.opts.team === 'neutral', 'foe hidden + frozen, critter spawned');
  check(!M.curse(foe, 't_critter', 2, p), 'no double curse');
  critter.damage(10);
  check(foe.hp === 85, 'damage to the critter passes x1.5');
  critter.position.x = 9;
  step(p, 0.1, 21);
  check(!foe.hidden && !foe.aiPaused && foe.position.x === 9 && foe.status.dizzy === 1 && !critter.alive, 'curse ends: back at the critter spot, dizzy');
  check(M.timedCount(g) === 0, 'record removed');
  check(M.setScaleTimed(foe, 0.35, 1, p) && foe.scale === 0.35, 'setScaleTimed');
  check(M.setScaleTimed(foe, 0.35, 3, p) && M.timedCount(g) === 1, 'refresh, one record');
  step(p, 0.1, 31);
  check(foe.scale === 1 && M.timedCount(g) === 0, 'scale restored');
  check(near(M.petrify(foe, 0.4, p), 0.4) && !foe.aiPaused, 'petrify accumulates');
  step(p, 0.1, 10);
  check(foe.stone < 0.4 && foe.stone > 0.1, 'stone decays when not refreshed');
  M.petrify(foe, 1, p);
  check(foe.stone === 1 && foe.aiPaused, 'full stone freezes');
  step(p, 0.1, 61);
  check(foe.stone === 0 && !foe.aiPaused && M.timedCount(g) === 0, 'stone wears off');
  // on the local player
  check(M.setScaleTimed(p, 0.3, 2) && M.active(p).id === '_scale' && g.rig.scale === 0.3, 'player scale = _scale form');
  check(near(p.radius, 0.084) && near(p.height, 0.51), 'tiny capsule');
  check(g.spells.localCaster.enabled, '_scale keeps casting');
  step(p, 0.1, 21);
  check(!M.active(p) && g.rig.scale === 1, 'player scale ends');
  M.petrify(p, 1); check(p.morph && (p.status === undefined || true), 'petrify player safe');
  g.events.emit('mode:end', {});
  check(M.timedCount(g) === 0, 'mode end clears timed effects');
}

// ------------------------------------------------------------------ ik2
section('ik2');
{
  const root = { x: 0, y: 0, z: 0 }, mid = { x: 0, y: 0, z: 0 }, pole = { x: 0, y: 0, z: -1 };
  const r = M.ik2(root, { x: 0, y: -0.5, z: 0 }, 0.3, 0.3, pole, mid);
  const d1 = Math.hypot(mid.x, mid.y, mid.z), d2 = Math.hypot(mid.x, mid.y + 0.5, mid.z);
  check(near(d1, 0.3, 1e-4) && near(d2, 0.3, 1e-4), `bone lengths kept (${d1.toFixed(4)}, ${d2.toFixed(4)})`);
  check(mid.z < -0.1, 'bends toward the pole');
  check(near(r, 0.5 / 0.6), 'reach');
  const r2 = M.ik2(root, { x: 2, y: 0, z: 0 }, 0.3, 0.3, pole, mid);
  check(r2 === 1 && near(mid.x, 0.3, 1e-3), 'out of reach: straight toward the target');
  M.ik2(root, { x: 0, y: 0, z: -0.4 }, 0.3, 0.3, { x: 0, y: 0, z: -5 }, mid);
  check(Number.isFinite(mid.x + mid.y + mid.z), 'pole on the axis: finite');
}

// ------------------------------------------------------------------ allocations (child with --expose-gc)
section('no allocations in update');
if (process.env.MORPH_HEAP) {
  const g = fakeGame(), p = fakePlayer(g);
  M.registerForm({ id: 't_heap', duration: Infinity, hp: 1e9, view: { scale: 2 }, attacks: { right: { on: 'swing', fn() {} } } });
  M.begin(p, 't_heap');
  const dt = 1 / 72;
  const step1 = () => { g.time.now += dt; p.resetMotion(); M.update(p, dt); M.tick(g, dt); };
  for (let i = 0; i < 300000; i++) step1();   // warm up (JIT tiers allocate code)
  // young-generation bytes used across 2000 frames right after a gc (heapUsed is too coarse: scavenges hide it);
  // a boxed double per frame would be 32 KB here, the harness itself costs ~2.5 KB
  const v8 = await import('node:v8');
  const ns = () => v8.getHeapSpaceStatistics().find((x) => x.space_name === 'new_space').space_used_size;
  const base = () => { global.gc(); const a = ns(); for (let i = 0; i < 2000; i++) { g.time.now += dt; p.resetMotion(); } return ns() - a; };
  const b0 = base();
  global.gc();
  const h0 = ns();
  for (let i = 0; i < 2000; i++) step1();
  const d = ns() - h0;
  console.log(`  heap delta over 2000 updates: ${d} B (baseline loop ${b0} B)`);
  check(d < 8192, `update / tick allocate nothing (delta ${d} B, baseline ${b0} B)`);
} else {
  const r = spawnSync(process.execPath, ['--expose-gc', fileURLToPath(import.meta.url)], { env: { ...process.env, MORPH_HEAP: '1' }, encoding: 'utf8' });
  const line = (r.stdout || '').split('\n').find((l) => l.includes('heap delta')) || '';
  if (line) console.log(line);
  check(r.status === 0, `heap probe child passed (${(r.stderr || '').split('\n').filter(Boolean).slice(-3).join(' | ')})`);
}

console.log(`${failed ? 'FAIL' : 'PASS'} morph: ${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
