// Unit tests of tests/lib/arsenal-select.cjs (option parsing, deterministic sharding, filters, script files).
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import { CATALOGUE } from '../../src/arsenal/catalogue.js';

const require = createRequire(import.meta.url);
const SEL = require('../lib/arsenal-select.cjs');
let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };

const ids = CATALOGUE.filter((c) => !c.core).map((c) => c.id);
const meta = Object.fromEntries(CATALOGUE.map((c) => [c.id, { kind: c.kind, category: c.category }]));

test('parseArgs: defaults and every option', () => {
  const d = SEL.parseArgs([]);
  assert.deepEqual([d.only, d.kinds, d.cats, d.shard, d.strict, d.shots, d.scriptsOnly], [null, null, null, null, false, false, false]);
  const o = SEL.parseArgs(['--only', 'a,b', '--kind', 'spell', '--cat', 'time,sound', '--shard', '2/3', '--strict', '--shots', '--scripts-only']);
  assert.deepEqual(o.only, ['a', 'b']); assert.deepEqual(o.kinds, ['spell']); assert.deepEqual(o.cats, ['time', 'sound']);
  assert.deepEqual(o.shard, { i: 2, n: 3 }); assert.ok(o.strict && o.shots && o.scriptsOnly);
  for (const bad of ['0/3', '4/3', 'x', '1/']) assert.throws(() => SEL.parseArgs(['--shard', bad]));
});

test('shards partition the ids (disjoint, complete, balanced, stable)', () => {
  for (const nShards of [2, 3, 4]) {
    const parts = [];
    for (let i = 1; i <= nShards; i++) parts.push(SEL.selectIds(ids, meta, { shard: { i, n: nShards } }));
    const all = parts.flat();
    assert.equal(all.length, ids.length); assert.equal(new Set(all).size, ids.length);
    const avg = ids.length / nShards;
    for (const p of parts) assert.ok(Math.abs(p.length - avg) < avg * 0.25, `shard size ${p.length} vs ${avg.toFixed(0)}`);
  }
  // an id stays in its shard when other ids come and go
  const s = SEL.selectIds(ids, meta, { shard: { i: 1, n: 3 } });
  const fewer = SEL.selectIds(ids.slice(0, 100), meta, { shard: { i: 1, n: 3 } });
  for (const id of fewer) assert.ok(s.includes(id));
  // order follows the input (catalogue order)
  assert.deepEqual(s, ids.filter((id) => s.includes(id)));
});

test('kind / cat / only filters', () => {
  assert.equal(SEL.selectIds(ids, meta, { kinds: ['weapon'] }).length, 100);
  assert.equal(SEL.selectIds(ids, meta, { cats: ['time'] }).length, 8);
  assert.equal(SEL.selectIds(ids, meta, { kinds: ['spell'], cats: ['axe'] }).length, 0);
  assert.deepEqual(SEL.selectIds(ids, meta, { only: ['nope', 'tardy_dome'] }), ['nope', 'tardy_dome']);
  const a = SEL.selectIds(ids, meta, { only: ids.slice(0, 30), shard: { i: 2, n: 2 } });
  assert.ok(a.length > 0 && a.length < 30);
});

test('loadScripts merges files after the base table and reports conflicts', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'ars-scripts-'));
  fs.writeFileSync(path.join(dir, 'a.cjs'), "module.exports = { x1: 'ok(1, \"a\");', base1: 'dup' };");
  fs.writeFileSync(path.join(dir, 'b.cjs'), "module.exports = { x2: 'ok(1, \"b\");', x1: 'dup', bad: 3 };");
  fs.writeFileSync(path.join(dir, 'notes.md'), 'ignored');
  const r = SEL.loadScripts(dir, { base1: 'ok(1, "base");' });
  assert.deepEqual(r.files, ['a.cjs', 'b.cjs']);
  assert.equal(r.scripts.base1, 'ok(1, "base");'); assert.equal(r.scripts.x1, 'ok(1, "a");'); assert.equal(r.scripts.x2, 'ok(1, "b");');
  assert.equal(r.conflicts.length, 3, r.conflicts.join(' | '));
  assert.equal(r.origin.x2, 'tests/arsenal-scripts/b.cjs');
  assert.deepEqual(SEL.loadScripts(path.join(dir, 'missing-dir'), {}).files, []);
  fs.rmSync(dir, { recursive: true, force: true });
});

test('the repo script folder loads without conflicts and only names catalogue ids', () => {
  const r = SEL.loadScripts(new URL('../arsenal-scripts/', import.meta.url).pathname, {});
  assert.deepEqual(r.conflicts, []);
  for (const id of Object.keys(r.scripts)) assert.ok(meta[id] && !CATALOGUE.find((c) => c.id === id).core, `unknown id ${id} in ${r.origin[id]}`);
});

console.log(`${n} tests passed`);
