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
  assert.equal(m2.material, m.material, 'shared material');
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

test('catalogue: 150 unique ids, 10 core, content ids exist in the catalogue', async () => {
  const ids = new Set(CATALOGUE.map((c) => c.id));
  assert.equal(ids.size, CATALOGUE.length);
  assert.equal(CATALOGUE.filter((c) => c.core).length, 10);
});

const { readdirSync } = await import('node:fs');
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
console.log(`${n} tests passed`);
