// Unit tests for the arsenal pure helpers (src/arsenal/lib/pure.js), the ModelBuilder (models.js), the buff /
// entity bookkeeping (buffs.js / entities.js with a stub game) and the catalogue / content id integrity.
// Run: node tests/unit/arsenal.test.mjs
import assert from 'node:assert/strict';
import * as THREE from 'three';
import {
  clamp, clamp01, lerp, ease, kFactor, drawAmount, snap1, snapVec, boxFromCorners, rollOf, segmentDistance, boxesOverlap, PointTrail,
} from '../../src/arsenal/lib/pure.js';
import { ModelBuilder, makeModel } from '../../src/arsenal/lib/models.js';
import { Entities, GLOBAL_CAP } from '../../src/arsenal/lib/entities.js';
import { Buffs } from '../../src/arsenal/lib/buffs.js';
import { CATALOGUE } from '../../src/arsenal/catalogue.js';
import { meleeStep, bow, frameGap } from '../../src/arsenal/lib/weapons.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const near = (a, b, e = 1e-6) => assert.ok(Math.abs(a - b) <= e, `${a} ≈ ${b}`);
const V = (x, y, z) => new THREE.Vector3(x, y, z);

test('clamp / lerp / ease', () => {
  assert.equal(clamp(5, 0, 2), 2); assert.equal(clamp(-1, 0, 2), 0); assert.equal(clamp01(0.3), 0.3);
  near(lerp(2, 4, 0.25), 2.5);
  near(ease(0), 0); near(ease(1), 1); near(ease(0.5), 0.5);
  assert.ok(ease(0.25) < 0.25 && ease(0.75) > 0.75);
});

test('kFactor: speed / 3 clamped to [0.3, 2]', () => {
  near(kFactor(0), 0.3); near(kFactor(4.5), 1.5); near(kFactor(30), 2); near(kFactor(4, 2, 0, 5), 2);
});

test('drawAmount maps hand separation 0.1..0.75 to 0..1', () => {
  near(drawAmount(0.05), 0); near(drawAmount(0.75), 1); near(drawAmount(0.425), 0.5); near(drawAmount(2), 1);
});

test('snap1 / snapVec', () => {
  near(snap1(1.26, 0.5), 1.5); near(snap1(-0.26, 0.5), -0.5); near(snap1(0.74, 0), 0.74);
  const v = snapVec(V(0.24, 0.26, 1.1), 0.5); near(v.x, 0); near(v.y, 0.5); near(v.z, 1);
});

test('boxFromCorners: grid, min / max extents, anchor corner fixed', () => {
  const c = V(), s = V();
  boxFromCorners(V(0, 0, 0), V(2.1, 0.1, -1.4), 0.5, 0.5, 4, c, s);
  near(s.x, 2); near(s.y, 0.5); near(s.z, 1.5);
  near(c.x, 1); near(c.y, 0.25); near(c.z, -0.75);
  boxFromCorners(V(0, 0, 0), V(9, 0, 0), 0.5, 0.5, 4, c, s);
  near(s.x, 4); near(c.x, 2);
  boxFromCorners(V(1, 1, 1), V(1, 1, 1), 0.5, 0.5, 4, c, s);
  near(s.x, 0.5); near(s.y, 0.5); near(s.z, 0.5);
});

test('rollOf: level grip 0, rolled right/left signed', () => {
  near(rollOf(new THREE.Quaternion()), 0);
  const r = rollOf(new THREE.Quaternion().setFromAxisAngle(V(0, 0, 1), 0.5));   // +X raised = rolled left/CCW
  near(Math.abs(r), 0.5, 1e-5);
  const l = rollOf(new THREE.Quaternion().setFromAxisAngle(V(0, 0, 1), -0.5));
  near(r, -l, 1e-6);
  near(rollOf(new THREE.Quaternion().setFromAxisAngle(V(1, 0, 0), -Math.PI / 2)), 0); // straight down: defined as 0
});

test('segmentDistance / boxesOverlap', () => {
  const o = V();
  near(segmentDistance(V(0, 1, 0), V(-1, 0, 0), V(1, 0, 0), o), 1); near(o.x, 0);
  near(segmentDistance(V(3, 0, 0), V(-1, 0, 0), V(1, 0, 0), o), 2); near(o.x, 1);
  near(segmentDistance(V(0, 2, 0), V(0, 0, 0), V(0, 0, 0), o), 2);
  assert.ok(boxesOverlap(V(0, 0, 0), V(1, 1, 1), V(0.9, 0, 0), V(1, 1, 1)));
  assert.ok(!boxesOverlap(V(0, 0, 0), V(1, 1, 1), V(1.1, 0, 0), V(1, 1, 1)));
  assert.ok(boxesOverlap(V(0, 0, 0), V(1, 1, 1), V(1.1, 0, 0), V(1, 1, 1), 0.11));
});

test('PointTrail spacing, capacity and closing', () => {
  const t = new PointTrail(8, 0.1);
  assert.ok(t.push(V(0, 0, 0))); assert.ok(!t.push(V(0.05, 0, 0))); assert.ok(t.push(V(0.2, 0, 0)));
  t.push(V(0.2, 0.2, 0)); t.push(V(0, 0.2, 0)); t.push(V(0, 0.05, 0));
  assert.ok(t.closed);
  t.reset(); assert.equal(t.n, 0);
  for (let i = 0; i < 20; i++) t.push(V(i, 0, 0));
  assert.equal(t.n, 8);
});

test('ModelBuilder merges parts into one mesh with material attributes', () => {
  const b = new ModelBuilder();
  b.paint('#ff0000', 0.5, 0.8).box(0.1, 0.1, 0.1).grip({ length: 0.2, wrap: '#000' }).blade({ length: 0.5, edge: '#0ff' });
  b.bow({ height: 1, depth: 0.1 }); b.flask(); b.scroll({ ink: '#00f' }); b.tablet(); b.staff({ head: 'ring' }); b.torus(0.1, 0.01).lathe([[0.01, 0], [0.05, 0.1]]);
  const vc = b.vertexCount;
  assert.ok(vc > 500 && vc < 30000, `vertex count ${vc}`);
  assert.ok(b.bowTips && Math.abs(b.bowTips.top[1] - 0.5) < 0.05);
  const m = b.build('t');
  assert.ok(m.isMesh);
  for (const k of ['position', 'normal', 'color', 'aMat']) assert.equal(m.geometry.attributes[k].count, vc, k);
  for (const v of m.geometry.attributes.position.array) assert.ok(Number.isFinite(v));
  const mk = makeModel((bb) => bb.box(0.1, 0.1, 0.1));
  const m2 = mk(THREE, { id: 'x' });
  assert.equal(m2.name, 'arsenal-x');
});

const stubGame = () => ({ time: { now: 0 }, errors: [], reportError(w, e) { this.errors.push(`${w}: ${e.message}`); }, events: { on() {} } });
test('Entities: per-key cap evicts the oldest, life expiry, end reasons, global cap', () => {
  const g = stubGame(), E = new Entities(g), ends = [];
  const ctx = { game: g, owner: { id: 1 }, def: { id: 'd' }, authority: true };
  for (let i = 0; i < 4; i++) { E.update(0.1); E.spawn(ctx, { key: 'k', cap: 3, life: 1, data: { i }, end: (e, r) => ends.push(`${e.data.i}:${r}`) }); }
  assert.equal(E.count('k'), 3); assert.deepEqual(ends, ['0:evicted']);
  E.update(2);
  assert.equal(E.size, 0); assert.equal(ends.filter((x) => x.endsWith('expired')).length, 3);
  E.spawn(ctx, { key: 'a', update: () => false, end: (e, r) => ends.push('a:' + r) }); E.update(0.1); assert.ok(ends.includes('a:killed'));
  E.spawn(ctx, { key: 'b', update: () => { throw new Error('boom'); } }); E.update(0.1); assert.equal(E.size, 0); assert.equal(g.errors.length, 1);
  for (let i = 0; i < GLOBAL_CAP + 5; i++) E.spawn({ ...ctx, owner: { id: i } }, { key: 'g', life: 99 });
  assert.equal(E.size, GLOBAL_CAP);
  E.clear(); assert.equal(E.size, 0);
});

test('Buffs: stacking, regen, clear, expiry', () => {
  const g = stubGame(), B = new Buffs(g);
  const o = { alive: true, hp: 50, maxHp: 100, status: { burn: 3 }, heal(a) { this.hp = Math.min(this.maxHp, this.hp + a); } };
  let ended = '';
  B.add(o, 'x', { duration: 1, regen: 10, clear: ['burn'], onEnd: (b, r) => { ended = r; } });
  B.update(0.5);
  near(o.hp, 55, 1e-6); assert.equal(o.status.burn, 0);
  B.add(o, 'x', { duration: 1, regen: 10, stack: 'extend' });
  assert.equal(B.count, 1);
  B.update(1.2); assert.equal(B.count, 1);
  B.update(1); assert.equal(B.count, 0); assert.equal(ended, 'expired');
  B.add(o, 'y', { duration: Infinity }); o.alive = false; B.update(0.1); assert.equal(B.count, 0);
});

test('Buffs: damage modifiers use one pooled record per owner, types reset each frame', () => {
  const g = stubGame(), B = new Buffs(g);
  const o = { alive: true, hp: 100, damageScale: 1, damageTypeScale: null };
  B.add(o, 'a', { duration: 10, damageScale: 0.5, damageTypes: { fire: 0 } });
  B.update(0.1);
  assert.equal(o.damageScale, 0.5); assert.equal(o.damageTypeScale.fire, 0);
  const rec = B._refund.get(o), types = o.damageTypeScale;
  B.update(0.1);
  assert.equal(B._refund.get(o), rec, 'record reused'); assert.equal(o.damageTypeScale, types, 'types object reused');
  assert.equal(o.damageScale, 0.5); assert.equal(o.damageTypeScale.fire, 0, 'no compounding across frames');
  B.remove(o, 'a'); B.add(o, 'b', { duration: 10, damageTypes: { cut: 0.5 } }); B.update(0.1);
  assert.equal(o.damageScale, 1); assert.equal(o.damageTypeScale.fire ?? 1, 1, 'stale type cleared'); assert.equal(o.damageTypeScale.cut, 0.5);
  B.clear(); B.update(0.1); assert.equal(o.damageTypeScale, null);
});

// minimal VR hand context for the archetype tests
const vrCtx = () => {
  const g = { time: { now: 0, frame: 1, slow: 1, real: 0 }, rig: { isXR: true }, errors: [], reportError() {}, events: { on() {} } };
  const hand = { pos: V(0, 1.2, 0), quat: new THREE.Quaternion(), aimDir: V(0, 0, -1), vel: V(), speed: 0, haptic() {}, buttons: { trigger: { pressed: false } } };
  return { game: g, hand, local: true, side: 'right', def: { id: 't', color: '#fff' }, state: {}, owner: { alive: true }, haptic() {}, sound() {}, fizzle() {} };
};

test('meleeStep: tip speed uses real time in slow motion; skipped frames reset the sample', () => {
  const cfg = { base: 0.1, reach: 0.9, radius: 0.07, damage: 1, minSpeed: 1e9, kDiv: 3, kMin: 0.3, kMax: 2, perTarget: 0.4, trail: false };
  const ctx = vrCtx(), g = ctx.game, dt = 1 / 72;
  meleeStep(ctx, cfg, dt);
  // hand sweeps 1.2 m/s in real time while the simulation runs at 0.25 (gdt = dt * 0.25)
  g.time.slow = 0.25; g.time.frame++; ctx.hand.pos.x += 1.2 * dt;
  meleeStep(ctx, cfg, dt * 0.25);
  near(ctx.state.sw.vel.length(), 1.2, 1e-3);
  // gap: 5 frames without update (menu / pause), hand moved 0.4 m -> no phantom 29 m/s swing
  g.time.slow = 1; g.time.frame += 5; ctx.hand.pos.x += 0.4;
  meleeStep(ctx, cfg, dt);
  assert.equal(ctx.state.sw.active, false);
  g.time.frame++; ctx.hand.pos.x += 0.02;
  meleeStep(ctx, cfg, dt);
  near(ctx.state.sw.vel.length(), 0.02 / dt, 1e-3);
});

test('frameGap: detects skipped frames only', () => {
  const ctx = vrCtx(), st = {};
  assert.equal(frameGap(ctx, st), false); ctx.game.time.frame++;
  assert.equal(frameGap(ctx, st), false); assert.equal(frameGap(ctx, st), false);
  ctx.game.time.frame += 3; assert.equal(frameGap(ctx, st), true); ctx.game.time.frame++; assert.equal(frameGap(ctx, st), false);
});

test('bow: a string draw left over from a pause / menu / death is dropped, not loosed', () => {
  const run = (gap) => {
    const B = bow(), ctx = vrCtx(), g = ctx.game;
    let commits = 0;
    ctx.commit = () => { commits++; return false; };
    ctx.caster = { cooldowns: {} };
    ctx.otherHand = { pos: V(0, 1.2, 0.1), haptic() {}, buttons: { trigger: { pressed: false } } };
    B.equip(ctx);
    B.update(ctx, 0.014); g.time.frame++;
    ctx.otherHand.buttons.trigger.pressed = true; B.update(ctx, 0.014); g.time.frame++;
    assert.equal(ctx.state.mode, 'string');
    ctx.otherHand.pos.z = 0.8; B.update(ctx, 0.014);
    assert.ok(ctx.state.draw > 0.9);
    g.time.frame += gap ? 6 : 1;
    ctx.otherHand.buttons.trigger.pressed = false; B.update(ctx, 0.014);
    assert.equal(ctx.state.mode, null);
    return commits;
  };
  assert.equal(run(false), 1, 'normal release looses');
  assert.equal(run(true), 0, 'release after a gap does not loose');
});

test('catalogue: 301 entries (spell 150 / weapon 100 / item 25 / tool 26), unique ids / names / glyphs, 10 core', async () => {
  const ids = new Set(CATALOGUE.map((c) => c.id));
  assert.equal(CATALOGUE.length, 301);
  assert.equal(ids.size, CATALOGUE.length);
  assert.equal(new Set(CATALOGUE.map((c) => c.name)).size, CATALOGUE.length, 'names unique');
  assert.equal(new Set(CATALOGUE.map((c) => c.glyph)).size, CATALOGUE.length, 'glyphs unique (one kanji per card)');
  const per = {}; for (const c of CATALOGUE) per[c.kind] = (per[c.kind] || 0) + 1;
  assert.deepEqual(per, { spell: 150, weapon: 100, item: 25, tool: 26 });
  assert.equal(CATALOGUE.filter((c) => c.core).length, 10);
});

test('catalogue categories: 17 spell schools, 12 weapon kinds, every category labelled and ordered in the UI', async () => {
  const { CATEGORIES, CATEGORY_LABELS: GEN_LABELS } = await import('../../src/arsenal/catalogue.js');
  const { CATEGORY_LABELS, CATEGORY_ORDER } = await import('../../src/ui/strings.js');
  assert.equal(CATEGORIES.spell.length, 17);
  assert.equal(CATEGORIES.weapon.length, 12);
  for (const c of ['time', 'sound', 'metal', 'shadow', 'morph', 'summon']) assert.ok(CATEGORIES.spell.includes(c), c);
  for (const c of ['axe', 'dagger', 'chain', 'fist']) assert.ok(CATEGORIES.weapon.includes(c), c);
  const want = { time: '刻', sound: '響', metal: '鋼', shadow: '影', morph: '変', summon: '召', axe: '斧', dagger: '短剣', chain: '鎖鞭', fist: '拳' };
  for (const [c, l] of Object.entries(want)) { assert.equal(CATEGORY_LABELS[c], l, c); assert.equal(GEN_LABELS[c], l, c); }
  for (const e of CATALOGUE) {
    assert.ok(CATEGORIES[e.kind].includes(e.category), `${e.id}: category ${e.category}`);
    assert.ok(CATEGORY_LABELS[e.category], `${e.id}: no UI label for ${e.category}`);
    assert.ok(CATEGORY_ORDER.includes(e.category), `${e.id}: ${e.category} not in CATEGORY_ORDER`);
  }
  // every category is populated (no empty chip)
  for (const [k, cats] of Object.entries(CATEGORIES)) for (const c of cats) assert.ok(CATALOGUE.some((e) => e.kind === k && e.category === c), `${k}/${c} empty`);
  // UI chip order follows the generator order within each kind
  for (const cats of Object.values(CATEGORIES)) assert.deepEqual(cats.slice().sort((a, b) => CATEGORY_ORDER.indexOf(a) - CATEGORY_ORDER.indexOf(b)), cats);
});

const { readdirSync } = await import('node:fs');
const { createRequire } = await import('node:module');
const require = createRequire(import.meta.url);
const dir = new URL('../../src/arsenal/content/', import.meta.url);
const seen = new Set();
for (const f of readdirSync(dir).filter((x) => x.endsWith('.js')).sort()) {
  const mod = await import(new URL(f, dir));
  test(`content/${f}: known, unique, hooked ids`, () => {
    assert.ok(Array.isArray(mod.default));
    for (const d of mod.default) {
      const meta = CATALOGUE.find((c) => c.id === d.id);
      assert.ok(meta && !meta.core, `unknown / core id ${d.id}`);
      assert.ok(!seen.has(d.id), `duplicate ${d.id}`); seen.add(d.id);
      assert.ok(['press', 'hold', 'release', 'update', 'execute', 'equip'].some((h) => typeof d[h] === 'function'), `${d.id} has no hooks`);
      if (d.model) { const m = d.model(THREE, d); assert.ok(m && m.isObject3D, `${d.id} model`); assert.ok(m.geometry.attributes.position.count < 20000, `${d.id} model too heavy`); }
    }
  });
}
test('spell content creates no lazy PBR (MeshStandard / MeshPhysical) materials', () => {
  // The rest of the game is Lambert / Phong / Basic / Shader; a PBR program compiled at first cast hitches Quest.
  const { readFileSync } = require('node:fs');
  for (const f of readdirSync(dir).filter((x) => x.startsWith('spells-') && x.endsWith('.js'))) {
    const src = readFileSync(new URL(f, dir), 'utf8');
    assert.ok(!/Mesh(Standard|Physical)Material/.test(src), `${f} uses a PBR material`);
  }
});
console.log(`${n} tests passed`);
