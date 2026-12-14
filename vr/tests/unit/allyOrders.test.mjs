// Unit tests for src/actors/allyOrders.js (ally orders: follow / hold / stay / guard / focus) and the order-aware
// target choice + decoys of src/actors/allyAI.js. Run: timeout 60 node tests/unit/allyOrders.test.mjs
import * as O from '../../src/actors/allyOrders.js';
import { allyTarget, keepPrey, stillPrey, addDecoy, removeDecoy, decoys } from '../../src/actors/allyAI.js';

let failed = 0, passed = 0;
function check(cond, msg) { if (cond) passed++; else { failed++; console.error('  FAIL:', msg); } }
function section(name) { console.log(`- ${name}`); }

// ---- tiny fake world
const P = (x, y, z) => ({ x, y, z });
function makeGame() {
  const g = {
    list: [], extra: [],
    combatants() { return [...this.extra, ...this.list].filter((c) => c.alive); },
    isHostile(a, b) { return !!a && !!b && a !== b && a.team !== b.team; },
  };
  g.actors = { list: g.list };
  return g;
}
function actor(g, team, x, z, o = {}) {
  const a = { game: g, team, position: P(x, 0, z), alive: true, def: { sight: 80 }, target: null, targetDist: Infinity, thinkT: 0.3, radius: 0.4, ...o };
  g.list.push(a);
  return a;
}

section('defaults');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const w = actor(g, 'player', 1, 0, { summoner: pl });
  const e1 = actor(g, 'enemy', 10, 0), e2 = actor(g, 'enemy', 30, 0);
  check(O.get(w).kind === 'follow', 'default order is follow');
  check(O.anchorFor(w) === pl, 'follow anchor = summoner');
  check(O.leashFor(w, 26) === 26, 'follow keeps the type leash');
  check(allyTarget(w) === e1, 'no order: nearest hostile');
  check(w.targetDist === 9, 'targetDist horizontal');
  check(O.zoneFor(w, {}) === false, 'follow has no zone');
  check(!O.set(pl, 'dance'), 'unknown kind refused');
  check(!O.set(pl, 'focus', {}), 'focus without target refused');
  check(O.get(w).kind === 'follow', 'refused orders change nothing');
  void e2;
}

section('focus');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const w = actor(g, 'player', 1, 0, { summoner: pl }), k = actor(g, 'player', -1, 0, { summoner: pl });
  const near = actor(g, 'enemy', 5, 0), far = actor(g, 'enemy', 60, 0);
  allyTarget(w);
  check(w.target === near, 'before: near');
  const v0 = O.orderVersion();
  const rec = O.set(pl, 'focus', { target: far });
  check(rec && rec.kind === 'focus' && O.orderVersion() > v0, 'focus set');
  check(w.target === far && k.target === far && w.thinkT === 0 && k.thinkT === 0, 'set pokes every creature at once (target + thinkT = 0)');
  check(allyTarget(w) === far, 'focus target chosen over a nearer one');
  check(O.leashFor(w, 26) === Infinity, 'focus ignores the leash');
  check(O.focusOf(w) === far, 'focusOf');
  check(!keepPrey(w, near) && keepPrey(w, far), 'committed attacks give up a non-focus prey');
  check(allyTarget(w, (c) => c === far) === near, 'skip (unreachable) falls back to default choice');
  far.alive = false;
  check(allyTarget(w) === near, 'dead focus target: back to default');
  check(O.get(w).kind === 'follow', 'focus reverts to follow when its target is gone');
}

section('hold / stay');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const w = actor(g, 'player', 0, 1, { summoner: pl });
  O.set(pl, 'hold', { point: P(20, 1, 0) });
  pl.position.x = -30;                                       // the summoner walks away
  const a = O.anchorFor(w);
  check(a && a.isOrderAnchor && a.position.x === 20 && a.position.y === 1, 'hold anchor = the point (not the summoner)');
  check(O.leashFor(w, 26) === O.ORDER_RADIUS.hold + 4, 'hold leash');
  const inside = actor(g, 'enemy', 26, 0), outside = actor(g, 'enemy', 2, 0);
  check(allyTarget(w) === inside, 'hold: only hostiles inside the zone (the nearer one outside is ignored)');
  inside.alive = false;
  check(allyTarget(w) === null, 'hold: nothing in the zone -> no target');
  O.set(pl, 'hold');
  check(O.anchorFor(w).position.x === -30, 'hold without a point = the summoner\'s feet');
  O.set(pl, 'stay', { point: P(2, 0, 3) });
  check(O.get(w).radius === O.ORDER_RADIUS.stay, 'stay radius');
  check(allyTarget(w) === outside, 'stay: the foe 3 m from the stay point is inside its 3.5 m zone');
}

section('stay zone edge');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  const w = actor(g, 'player', 0, 0, { summoner: pl });
  O.set(pl, 'stay', { point: P(0, 0, 0) });
  const e = actor(g, 'enemy', 3.8, 0);
  check(allyTarget(w) === e, 'stay: within radius + target radius');
  e.position.x = 4.2;
  check(allyTarget(w) === null, 'stay: just outside');
  check(O.inZone(w, { position: P(1, 0, 1) }) && !O.inZone(w, { position: P(9, 0, 0) }), 'inZone');
}

section('guard');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const w = actor(g, 'player', 15, 0, { summoner: pl });
  const nearW = actor(g, 'enemy', 16, 0), nearPl = actor(g, 'enemy', -5, 0);
  check(allyTarget(w) === nearW, 'follow: the one next to the creature');
  O.set(pl, 'guard');
  check(allyTarget(w) === nearPl, 'guard: only threats near the summoner');
  check(O.anchorFor(w) === pl && O.leashFor(w, 26) === O.ORDER_RADIUS.guard + 2, 'guard anchor / leash');
  pl.position.x = 14;                                         // the zone moves with the summoner
  check(allyTarget(w) === nearW, 'guard zone follows the summoner');
  O.clear(pl);
  check(O.get(w).kind === 'follow', 'clear -> follow');
}

section('per-actor override');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  const a = actor(g, 'player', 0, 0, { summoner: pl }), b = actor(g, 'player', 0, 0, { summoner: pl });
  O.setFor(a, 'stay', { point: P(5, 0, 5) });
  O.set(pl, 'guard');
  check(O.kindOf(a) === 'stay' && O.kindOf(b) === 'guard', 'setFor overrides the summoner order');
  O.clearFor(a);
  check(O.kindOf(a) === 'guard', 'clearFor -> summoner order again');
  const lone = actor(g, 'enemy', 0, 0);
  check(O.kindOf(lone) === 'follow' && O.anchorFor(lone) === null, 'no summoner: follow, no anchor');
}

section('slots');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(10, 2, -4), alive: true, yaw: 0 };
  const as = []; for (let i = 0; i < 13; i++) as.push(actor(g, 'player', 0, 0, { summoner: pl }));
  const out = P(0, 0, 0), pts = as.map((a) => { O.slotFor(a, out); return { ...out }; });
  const d = (p) => Math.hypot(p.x - 10, p.z + 4);
  check(pts.slice(0, 6).every((p) => Math.abs(d(p) - O.SLOT_RING) < 1e-6), 'first ring at SLOT_RING');
  check(pts.slice(6, 12).every((p) => Math.abs(d(p) - O.SLOT_RING - O.SLOT_STEP) < 1e-6), 'second ring');
  check(pts.slice(0, 6).every((p) => p.z > -4), 'follow slots are behind the summoner (yaw 0 faces -Z)');
  check(pts.every((p) => p.y === 2), 'slot y = anchor y');
  let minGap = Infinity;
  for (let i = 0; i < pts.length; i++) for (let j = i + 1; j < pts.length; j++) minGap = Math.min(minGap, Math.hypot(pts[i].x - pts[j].x, pts[i].z - pts[j].z));
  check(minGap > 0.8, `slots do not overlap (min gap ${minGap.toFixed(2)} m)`);
  O.slotFor(as[3], out); const again = { ...out }; O.slotFor(as[3], out);
  check(again.x === out.x && again.z === out.z, 'slot index stable');
  O.set(pl, 'hold', { point: P(0, 0, 0) });
  O.slotFor(as[0], out);
  check(Math.abs(Math.hypot(out.x, out.z) - O.SLOT_RING) < 1e-6, 'hold slots ring the hold point');
}

section('decoys');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const foe = actor(g, 'enemy', 10, 0);
  const d = { position: P(8, 0, 0), alive: true, team: 'player', damage() { return 1; } };
  addDecoy(d); addDecoy(d);
  check(decoys.length === 1, 'addDecoy is idempotent');
  check(allyTarget(foe) === d, 'a hostile ally-AI creature targets the nearer decoy');
  d.lure = 100;
  check(allyTarget(foe) === pl, 'lure > 1 makes the decoy less attractive');
  d.lure = 0.01; pl.position.x = 7;
  check(allyTarget(foe) === d, 'lure < 1 makes it more attractive');
  d.alive = false;
  check(allyTarget(foe) === pl, 'dead decoy ignored');
  const mine = actor(g, 'player', 9, 0);
  d.alive = true;
  check(allyTarget(mine) !== d, 'own-team decoy never targeted');
  removeDecoy(d);
  check(decoys.length === 0, 'removeDecoy');
  check(stillPrey(foe, pl) && !stillPrey(foe, { ...pl, invulnerable: true }), 'stillPrey');
}

section('performance / allocation-free hot path');
{
  const g = makeGame();
  const pl = { game: g, team: 'player', position: P(0, 0, 0), alive: true };
  g.extra.push(pl);
  const w = actor(g, 'player', 1, 0, { summoner: pl });
  for (let i = 0; i < 40; i++) actor(g, 'enemy', 3 + i, (i % 5) - 2);
  O.set(pl, 'guard', { radius: 20 });
  const list = g.combatants(); g.combatants = () => list;    // fixed list: measure allyTarget itself
  const t0 = performance.now();
  for (let i = 0; i < 20000; i++) allyTarget(w);
  const us = ((performance.now() - t0) / 20000) * 1000;
  console.log(`  allyTarget (41 combatants, guard zone): ${us.toFixed(2)} us`);
  check(us < 50, 'allyTarget is cheap');
}

console.log(`${failed ? 'FAIL' : 'PASS'} allyOrders: ${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
