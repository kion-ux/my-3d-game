// Unit tests for the pure flexible-body core (src/arsenal/lib/flexcore.js): stability at 72 Hz and at low frame rates,
// length preservation, collisions with the ground / boxes (pieces) / capsules, wrapping around a post, energy never
// grows, the whip crack, and the cost of one step.   node tests/unit/flex.test.mjs
import {
  createFlex, createFlexEnv, flexReset, flexStep, flexEnergy, flexPin, flexUnpin, flexSetLength, flexPathLength, flexKick,
} from '../../src/arsenal/lib/flexcore.js';

let pass = 0, fail = 0;
function ok(cond, name, extra = '') { if (cond) { pass++; console.log('  ok  ', name, extra); } else { fail++; console.log('  FAIL', name, extra); } }
const finite = (st) => { for (let i = 0; i < st.pos.length; i++) if (!Number.isFinite(st.pos[i]) || !Number.isFinite(st.prev[i])) return false; return true; };
function maxSeg(st) {
  let m = 0;
  for (let i = 0; i < st.n - 1; i++) { const a = i * 3, b = a + 3; m = Math.max(m, Math.hypot(st.pos[b] - st.pos[a], st.pos[b + 1] - st.pos[a + 1], st.pos[b + 2] - st.pos[a + 2]) / st.rest[i]); }
  return m;
}
// deterministic pseudo random
let seed = 12345; const rnd = () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);

// ---------------------------------------------------------------- 1. 24-node chain, 60 s of a wildly moving hand
console.log('stability (24 nodes, 60 s, hand waving + jerks)');
for (const hz of [72, 30, 18]) {
  const st = createFlex({ nodes: 24, length: 4, mass: { root: 0.2, tip: 0.2, end: 0.8 }, iters: 6, damping: 0.3 });
  const env = createFlexEnv(); env.ground = 0;
  flexReset(st, 0, 1.5, 0);
  const dt = 1 / hz; let worst = 0, nan = false, maxV = 0;
  for (let f = 0; f < 60 * hz; f++) {
    const t = f * dt;
    // circles, figure eights and a teleport-like snap every 10 s
    let x = 0.6 * Math.sin(t * 7) + 0.3 * Math.sin(t * 13), y = 1.5 + 0.4 * Math.sin(t * 5), z = 0.5 * Math.cos(t * 7);
    if (Math.floor(t / 10) % 2 === 1) { x += 3; }
    flexStep(st, x, y, z, dt * (0.6 + 0.8 * rnd()), env);      // jittered frame times
    if (!finite(st)) { nan = true; break; }
    worst = Math.max(worst, maxSeg(st)); maxV = Math.max(maxV, st.tipSpeed);
  }
  ok(!nan, `${hz} Hz: no NaN`);
  ok(maxV <= 60.01, `${hz} Hz: node speed clamped`, `(max tip ${maxV.toFixed(1)} m/s)`);
  ok(worst < 1.6, `${hz} Hz: segments never tear (worst stretch while yanked)`, `(${worst.toFixed(2)})`);
}

// ---------------------------------------------------------------- 2. length preservation (hanging, at rest)
console.log('length preservation');
for (const hz of [72, 30]) {
  const st = createFlex({ nodes: 24, length: 3, mass: { root: 0.1, tip: 0.1, end: 2 }, iters: 6 });
  flexReset(st, 0, 5, 0, 1, 0, 0);                             // starts horizontal: swings down
  for (let f = 0; f < 8 * hz; f++) flexStep(st, 0, 5, 0, 1 / hz, null);
  const L = flexPathLength(st), tipY = st.pos[(st.n - 1) * 3 + 1];
  ok(Math.abs(L - 3) / 3 < 0.02, `${hz} Hz: hanging 3 m chain with a 2 kg weight keeps its length`, `(${L.toFixed(3)} m)`);
  ok(tipY < 5 - 2.9, `${hz} Hz: weight hangs straight down`, `(tip y ${tipY.toFixed(2)})`);
}
{
  const st = createFlex({ nodes: 12, length: 2 });
  flexReset(st, 0, 3, 0);
  flexSetLength(st, 4);
  for (let f = 0; f < 4 * 72; f++) flexStep(st, 0, 3, 0, 1 / 72, null);
  ok(Math.abs(st.pos[11 * 3 + 1] - (3 - 4)) < 0.1, 'reel out: flexSetLength(4) lets the end drop to 4 m', `(y ${st.pos[34].toFixed(2)})`);
}

// ---------------------------------------------------------------- 3. collisions
console.log('collisions');
{
  // ground: a chain dropped on bumpy terrain rests above it
  const st = createFlex({ nodes: 16, length: 3, radius: 0.03 });
  const env = createFlexEnv(); env.ground = (x, z) => 0.2 * Math.sin(x * 2) + 0.1 * z;
  flexReset(st, -1.5, 2, 0, 1, 0, 0);
  for (let f = 0; f < 5 * 72; f++) flexStep(st, -1.5, 0.6, 0, 1 / 72, env);
  let below = 0, onGround = 0;
  for (let i = 1; i < st.n; i++) { const k = i * 3; if (st.pos[k + 1] < env.ground(st.pos[k], st.pos[k + 2]) + 0.03 - 1e-6) below++; onGround += st.ground[i]; }
  ok(below === 0, 'ground: no node below the terrain', `(${onGround} nodes resting on it)`);
  ok(onGround >= 4, 'ground: chain lies on the terrain');
}
{
  // box (piece): rotated crate under a hanging chain; the chain drapes over it, no node inside
  const st = createFlex({ nodes: 20, length: 3, radius: 0.02 });
  const env = createFlexEnv(); env.ground = 0;
  const s = Math.sin(0.3), c = Math.cos(0.3);                    // 0.6 rad around Y
  env.boxes.set([0.2, 0.5, 0, 0.4, 0.5, 0.4, 0, s, 0, c], 0); env.nBoxes = 1;
  flexReset(st, 0.2, 2.2, 0, 0, -1, 0);
  for (let f = 0; f < 5 * 72; f++) flexStep(st, 0.2, 2.2, 0, 1 / 72, env);
  let inside = 0, touching = 0;
  for (let i = 0; i < st.n; i++) {
    const k = i * 3, x = st.pos[k] - 0.2, y = st.pos[k + 1] - 0.5, z = st.pos[k + 2];
    const lx = Math.cos(0.6) * x - Math.sin(0.6) * z, lz = Math.sin(0.6) * x + Math.cos(0.6) * z;   // box local (yaw 0.6)
    if (Math.abs(y) < 0.49 && Math.abs(lx) < 0.39 && Math.abs(lz) < 0.39) inside++;
    if (st.boxTouch[i] >= 0) touching++;
  }
  ok(inside === 0, 'box: no node inside the crate');
  let onTop = 0; for (let i = 0; i < st.n; i++) if (Math.abs(st.pos[i * 3 + 1] - 1.02) < 0.03) onTop++;
  ok(touching > 0 && onTop >= 1, 'box: the chain lands on the crate and slides down its sides', `(${touching} touching, ${onTop} on top)`);
}
{
  // dynamic: a fast swung weight hitting a crate is stopped by it (no tunnelling at 30 Hz)
  for (const hz of [72, 30]) {
    const st = createFlex({ nodes: 10, length: 1.5, mass: { root: 0.1, tip: 0.1, end: 1 }, radius: 0.04 });
    const env = createFlexEnv(); env.boxes.set([1.2, 1.5, 0, 0.3, 0.6, 0.3, 0, 0, 0, 1], 0); env.nBoxes = 1;
    flexReset(st, 0, 1.5, 0, -1, 0, 0);
    let through = false;
    for (let f = 0; f < 2 * hz; f++) {
      const a = f / hz * 8;                                      // whirl around the hand
      flexStep(st, 0.1 * Math.cos(a), 1.5, 0.1 * Math.sin(a), 1 / hz, env);
      for (let i = 0; i < st.n; i++) { const k = i * 3; if (Math.abs(st.pos[k] - 1.2) < 0.25 && Math.abs(st.pos[k + 1] - 1.5) < 0.55 && Math.abs(st.pos[k + 2]) < 0.25) through = true; }
    }
    ok(!through, `${hz} Hz: whirled weight never ends inside a crate`);
  }
}
{
  // wrap around a post: the hand circles a vertical post; the rope winds around it (> 1 full turn of contact)
  const st = createFlex({ nodes: 24, length: 3, radius: 0.015, mass: { root: 0.05, tip: 0.05, end: 0.2 } });
  const env = createFlexEnv(); env.caps.set([0, 0, 0, 0, 3, 0, 0.12], 0); env.nCaps = 1; env.ground = 0;
  flexReset(st, 1.2, 1.5, 0, -1, 0, 0);
  let lastA = 0, turns = 0;
  for (let f = 0; f < 4 * 72; f++) {
    const a = f / 72 * 3.2;                                     // hand walks around the post at r 0.9 m
    const hx = 0.9 * Math.cos(a), hz = 0.9 * Math.sin(a);
    flexStep(st, hx, 1.5, hz, 1 / 72, env);
    lastA = a;
  }
  // accumulated winding angle of the rope around the post axis
  let wind = 0;
  for (let i = 0; i < st.n - 1; i++) {
    const a = Math.atan2(st.pos[i * 3 + 2], st.pos[i * 3]), b = Math.atan2(st.pos[i * 3 + 5], st.pos[i * 3 + 3]);
    let d = b - a; while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; wind += d;
  }
  turns = Math.abs(wind) / (2 * Math.PI);
  let inside = 0;
  for (let i = 0; i < st.n; i++) { const k = i * 3; if (st.pos[k + 1] < 3 && Math.hypot(st.pos[k], st.pos[k + 2]) < 0.12) inside++; }
  ok(turns > 0.75, 'wrap: rope winds around the post', `(${turns.toFixed(2)} turns after the hand circled ${(lastA / 6.283).toFixed(1)} times)`);
  ok(inside === 0, 'wrap: no node inside the post');
}

// ---------------------------------------------------------------- 4. energy never grows
console.log('energy');
for (const [name, o] of [['chain', { elastic: 0 }], ['whip (elastic 1)', { elastic: 1, damping: 0.05 }], ['rigid links', { rigid: [[0, 7, 1.4], [8, 15, 1.4]], elastic: 0.3 }], ['bend', { bend: 0.6 }]]) {
  for (const hz of [72, 30]) {
    const st = createFlex({ nodes: 16, length: 3, mass: { root: 0.15, tip: 0.02 }, ...o });
    flexReset(st, 0, 4, 0, 1, 0.3, 0.4);                         // released from a bent pose, anchor fixed
    for (let i = 3; i < 16; i += 4) flexKick(st, i, 3 - i * 0.2, 2, -1);
    flexStep(st, 0, 4, 0, 1 / hz, null);
    const e0 = flexEnergy(st);
    let emax = e0, grows = 0;
    let prevE = e0;
    for (let f = 0; f < 10 * hz; f++) {
      flexStep(st, 0, 4, 0, 1 / hz, null);
      const e = flexEnergy(st);
      emax = Math.max(emax, e);
      if (e > prevE + 0.02 * Math.abs(e0) + 1e-3) grows++;
      prevE = e;
    }
    const eEnd = flexEnergy(st);
    ok(emax <= e0 * 1.02 + 1e-3 && grows === 0 && finite(st), `${name} ${hz} Hz: energy never grows with a fixed anchor`, `(E0 ${e0.toFixed(2)} J, max ${emax.toFixed(2)}, end ${eEnd.toFixed(2)})`);
  }
}

// ---------------------------------------------------------------- 5. whip crack
console.log('whip crack (16 nodes 3.2 m, mass 0.15 -> 0.02 kg, 5 g cracker, elastic 1, small steps 1/720 s x 1 iteration)');
const WHIP = { nodes: 16, length: 3.2, mass: { root: 0.15, tip: 0.02, last: 0.005 }, elastic: 1, damping: 0.05, iters: 1, sub: 1 / 720, radius: 0.01 };
for (const hz of [72, 30]) {
  const st = createFlex(WHIP);
  const env = createFlexEnv(); env.ground = 0;
  // backswing done: the thong lies behind and a little above the hand. Scripted flick: the hand moves forward-up at
  // 3 m/s for 0.45 s, pulls back for 0.15 s (the "stop"), then holds still.
  let x = 0, y = 1.6, z = 0, best = 0;
  flexReset(st, 0, y, 0, 0, 0.5, 1);
  const k = 1 / Math.hypot(0.5, 1), dt = 1 / hz;
  for (let f = 0; f < 2 * hz; f++) {
    const t = (f + 1) * dt;
    if (t <= 0.45) { z -= 3 * dt * k; y += 1.5 * dt * k; } else if (t <= 0.6) { z += 3 * dt * k; y -= 1.5 * dt * k; }
    flexStep(st, x, y, z, dt, env);
    best = Math.max(best, st.tipSpeed);
  }
  ok(best > 28, `${hz} Hz: tip > 28 m/s from a 3 m/s hand flick with stop`, `(${best.toFixed(1)} m/s)`);
}
{
  // the same chain without the elastic share stays slow (the crack is the elastic fold, not a numeric blow-up)
  const st = createFlex({ ...WHIP, elastic: 0 });
  const env = createFlexEnv(); env.ground = 0;
  let y = 1.6, z = 0, best = 0; flexReset(st, 0, y, 0, 0, 0.5, 1);
  const k = 1 / Math.hypot(0.5, 1), dt = 1 / 72;
  for (let f = 0; f < 144; f++) { const t = (f + 1) * dt; if (t <= 0.45) { z -= 3 * dt * k; y += 1.5 * dt * k; } else if (t <= 0.6) { z += 3 * dt * k; y -= 1.5 * dt * k; } flexStep(st, 0, y, z, dt, env); best = Math.max(best, st.tipSpeed); }
  ok(best < 24.5, 'inelastic chain (elastic 0): same flick clearly slower', `(${best.toFixed(1)} m/s)`);
}

// ---------------------------------------------------------------- 6. pins (tether between two points)
console.log('pins');
{
  const st = createFlex({ nodes: 14, length: 6 });
  flexReset(st, 0, 2, 0, 1, 0, 0);
  flexPin(st, 13, 5, 2, 0);
  for (let f = 0; f < 3 * 72; f++) flexStep(st, 0, 2, 0, 1 / 72, null);
  const mid = st.pos[7 * 3 + 1];
  ok(Math.abs(st.pos[13 * 3] - 5) < 1e-9 && mid < 2 - 0.5, 'pinned end stays; slack rope sags between the pins', `(mid y ${mid.toFixed(2)})`);
  flexSetLength(st, 5);
  for (let f = 0; f < 72; f++) flexStep(st, 0, 2, 0, 1 / 72, null);
  ok(st.pos[7 * 3 + 1] > 1.7, 'reeled in to the pin distance: rope taut (sag < 0.3 m)', `(mid y ${st.pos[22].toFixed(2)})`);
  flexUnpin(st, 13);
  for (let f = 0; f < 3 * 72; f++) flexStep(st, 0, 2, 0, 1 / 72, null);
  ok(st.pos[13 * 3 + 1] < -2, 'unpinned end falls and hangs');
}

// ---------------------------------------------------------------- 7. cost
console.log('cost');
{
  const st = createFlex({ nodes: 24, length: 4, iters: 6 });
  const env = createFlexEnv(); env.ground = (x, z) => 0.1 * Math.sin(x);
  env.caps.set([1, 0, 0, 1, 2, 0, 0.3, -1, 0, 1, -1, 2, 1, 0.3], 0); env.nCaps = 2;
  env.boxes.set([0, 0.5, 1, 0.5, 0.5, 0.5, 0, 0, 0, 1], 0); env.nBoxes = 1;
  flexReset(st, 0, 1.5, 0);
  for (let f = 0; f < 2000; f++) flexStep(st, Math.sin(f * 0.1), 1.5, Math.cos(f * 0.1), 1 / 72, env);
  const N = 5000, t0 = performance.now();
  for (let f = 0; f < N; f++) flexStep(st, Math.sin(f * 0.1), 1.5, Math.cos(f * 0.1), 1 / 72, env);
  const ms = (performance.now() - t0) / N;
  ok(ms < 0.05, '24-node chain, 6 iterations, ground + 2 capsules + 1 box: one 72 Hz frame < 0.05 ms', `(${(ms * 1000).toFixed(1)} us)`);
}
{
  const st = createFlex(WHIP);
  const env = createFlexEnv(); env.ground = 0; env.caps.set([1, 0, 0, 1, 2, 0, 0.3], 0); env.nCaps = 1;
  flexReset(st, 0, 1.5, 0);
  for (let f = 0; f < 2000; f++) flexStep(st, Math.sin(f * 0.1), 1.5, Math.cos(f * 0.1), 1 / 72, env);
  const N = 5000, t0 = performance.now();
  for (let f = 0; f < N; f++) flexStep(st, Math.sin(f * 0.1), 1.5, Math.cos(f * 0.1), 1 / 72, env);
  const ms = (performance.now() - t0) / N;
  ok(ms < 0.05, 'whip (16 nodes, 10 small steps per 72 Hz frame, ground + 1 capsule): one frame < 0.05 ms', `(${(ms * 1000).toFixed(1)} us)`);
}

console.log(`\nflex: ${pass} passed, ${fail} failed`);
if (fail) process.exit(1);
