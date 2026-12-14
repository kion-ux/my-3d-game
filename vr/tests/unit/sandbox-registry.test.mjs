// Unit tests: sandbox spawn registry (src/sandbox/registry.js), core mirrors (content/core.js) and formations.
// Run: node tests/unit/sandbox-registry.test.mjs
import assert from 'node:assert/strict';
import { SpawnRegistry } from '../../src/sandbox/registry.js';
import { mirrorAll, registerCoreCategories } from '../../src/sandbox/content/core.js';
import { formationOffsets, snapAngle } from '../../src/sandbox/formation.js';
import { SBX, capsFor } from '../../src/sandbox/tune.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok', name); };
const noop = () => null;

test('categories: core table, order, subs, caps of 8', () => {
  const r = new SpawnRegistry();
  registerCoreCategories(r);
  const cats = r.categories();
  assert.deepEqual(cats.map((c) => c.id), ['enemy', 'fighter', 'object', 'weapon', 'target', 'preset']);
  assert.deepEqual(cats[0].subs.map((s) => s.id), ['grunt', 'spirit', 'boss']);
  assert.equal(cats[3].subs.length, 11, 'weapon subs');
  r.registerCategory({ id: 'mod1', name: 'A', ns: 'm' });
  r.registerCategory({ id: 'mod2', name: 'B', ns: 'm' });
  assert.equal(r.registerCategory({ id: 'mod3' }), null, 'ninth category refused');
  assert.ok(r.errors.some((e) => e.includes('at most 8')));
  // same version -> cached array
  assert.equal(r.categories(), r.categories());
});

test('register: id validation, duplicate rejection, override, frozen', () => {
  const r = new SpawnRegistry();
  registerCoreCategories(r);
  const ok = { id: 'core:toy.ball', cat: 'object', sub: 'toy', name: '石の球', spawn: noop };
  const e = r.register(ok);
  assert.ok(Object.isFrozen(e) && Object.isFrozen(e.footprint));
  assert.equal(e.ns, 'core');
  assert.throws(() => r.register(ok), /duplicate/);
  assert.equal(r.register({ ...ok, name: '球2', override: true }).name, '球2');
  for (const [bad, field] of [
    [{ ...ok, id: 'Bad Id' }, 'id'], [{ ...ok, id: 'nons' }, 'id'], [{ ...ok, id: 'x:' + 'a'.repeat(40) }, 'id'],
    [{ ...ok, id: 'core:a1', cat: 'nope' }, 'cat'], [{ ...ok, id: 'core:a2', sub: 'nope' }, 'sub'],
    [{ ...ok, id: 'core:a3', name: '' }, 'name'], [{ ...ok, id: 'core:a4', spawn: 3 }, 'spawn'],
    [{ ...ok, id: 'core:a5', footprint: { r: -1 } }, 'footprint'], [{ ...ok, id: 'core:a6', footprint: { shape: 'tri' } }, 'footprint'],
  ]) {
    assert.throws(() => r.register(bad), new RegExp(field), `rejects bad ${field}`);
  }
  assert.equal(r.tryRegister({ ...ok, id: 'core:a7', cat: 'nope' }), null, 'tryRegister never throws');
});

test('list cache invalidation by version, unregister, namespace unregister', () => {
  const r = new SpawnRegistry();
  registerCoreCategories(r);
  r.register({ id: 'core:t1', cat: 'object', sub: 'toy', name: 'a', spawn: noop });
  const l1 = r.list('object', 'toy');
  assert.equal(l1.length, 1);
  assert.equal(r.list('object', 'toy'), l1, 'cached');
  const v = r.version;
  r.register({ id: 'mymod:t2', cat: 'object', sub: 'toy', name: 'b', spawn: noop });
  assert.ok(r.version > v);
  assert.equal(r.list('object', 'toy').length, 2);
  assert.equal(r.list('object').length, 2);
  assert.equal(r.list('enemy').length, 0);
  r.registerSub('object', { id: 'machine', name: '機械', ns: 'mymod' });
  r.register({ id: 'mymod:t3', cat: 'object', sub: 'machine', name: 'c', spawn: noop });
  assert.equal(r.unregisterNamespace('mymod'), 2);
  assert.equal(r.list('object').length, 1);
  assert.ok(!r.categories().find((c) => c.id === 'object').subs.some((s) => s.id === 'machine'), 'mod sub removed');
  assert.equal(r.unregister('core:t1'), true);
  assert.equal(r.unregister('core:t1'), false);
  assert.equal(r.get('core:t1'), null);
});

test('cleanOpts clamps and drops unknown keys', () => {
  const r = new SpawnRegistry();
  registerCoreCategories(r);
  const e = r.register({ id: 'core:x', cat: 'enemy', sub: 'grunt', name: 'x', spawn: noop, uses: ['count', 'team', 'ai', 'hp', 'level', 'elite', 'formation'],
    params: [{ key: 'n', type: 'int', min: 1, max: 5, def: 2 }, { key: 'm', type: 'segment', options: ['a', 'b'], def: 'a' }, { key: 't', type: 'toggle', def: true }] });
  const o = r.cleanOpts(e, { count: 99, team: 'pirates', ai: 0, hp: 3.1, level: 0, elite: 'golden', formation: 'square', bogus: 1, par: { n: 9, m: 'z', zz: 1 } });
  assert.equal(o.count, 12); assert.equal(o.team, 'enemy'); assert.equal(o.ai, false); assert.equal(o.hp, 2);
  assert.equal(o.level, 1); assert.equal(o.elite, false); assert.equal(o.formation, 'cluster'); assert.equal(o.bogus, undefined);
  assert.deepEqual(o.par, { n: 5, m: 'a', t: true });
  const o2 = r.cleanOpts(e, { count: 3, team: 'blue', elite: 'burning', hp: 0.2, level: 4.4, formation: 'ring' });
  assert.equal(o2.count, 3); assert.equal(o2.team, 'blue'); assert.equal(o2.elite, 'burning'); assert.equal(o2.hp, 0.25); assert.equal(o2.level, 4); assert.equal(o2.formation, 'ring');
  const boss = r.register({ id: 'core:b', cat: 'enemy', sub: 'boss', name: 'b', spawn: noop, uses: ['count'], place: { maxCount: 2 } });
  assert.equal(r.cleanOpts(boss, { count: 9 }).count, 2, 'place.maxCount');
  const dummy = r.register({ id: 'core:d', cat: 'target', sub: 'dummy', name: 'd', spawn: noop, defTeam: 'dummy', uses: ['ai'] });
  assert.equal(r.cleanOpts(dummy, {}).team, 'dummy', 'entry default team');
  assert.equal(r.cleanOpts(dummy, { count: 5 }).count, 1, 'count only when used');
});

// ---- mirrors with fake game tables
class A { static def = { name: '石兵', radius: 0.42, height: 1.9 }; }
class Boss { static def = { name: '巨像', radius: 2, height: 11 }; }
class Prop { static def = { name: '盾', isProp: true }; }
class Dum { static def = { name: '木人', team: 'dummy', radius: 0.4, height: 1.9 }; }
class Wolfy { static def = { name: '霊狼', team: 'player', radius: 0.36, height: 0.98 }; }
class Riv { static def = { name: '魔導士', radius: 0.34, height: 1.78 }; }
class Fly { static def = { name: '火霊', flying: true, radius: 0.36, height: 0.72 }; }
class ModBeast { static def = { name: '獣', radius: 0.5, height: 1, sandbox: { glyph: '獣', sub: 'grunt' } }; }
const fakeGame = () => ({
  actors: { types: new Map([['golem', A], ['colossus', Boss], ['knight.shield', Prop], ['dummy', Dum], ['wolf', Wolfy], ['rival', Riv], ['wisp', Fly], ['mymod:beast', ModBeast]]) },
  spells: { defs: new Map([
    ['fireball', { id: 'fireball', kind: 'spell', category: 'fire', name: '火球', glyph: '火' }],
    ['katana', { id: 'katana', kind: 'weapon', category: 'blade', name: '刀', glyph: '刀' }],
    ['bomb', { id: 'bomb', kind: 'item', category: 'bomb', name: '爆弾' }],
    ['secret', { id: 'secret', kind: 'spell', hidden: true, name: 'x' }],
    ['hatchet', { id: 'hatchet', kind: 'weapon', category: 'axe', name: '手斧' }],
  ]) },
});
const BP = {
  house: { build() {}, prep(o, r) { o.w = r.range(5.8, 7.4); o.d = 5; }, pad: (o) => [o.w / 2 + 1, o.d / 2 + 1, 2.5] },
  tree: { build() {} }, crates: { build() {} }, broken: {},
};
const RIV = [{ id: 'r1', name: 'ルカ', title: '灯火の見習い' }, { id: 'r2', name: 'セツ' }];

test('mirrors: actors, blueprints, arsenal, rivals', () => {
  const r = new SpawnRegistry();
  const g = fakeGame();
  r.syncFromGame(g, mirrorAll, { blueprints: BP, rivals: RIV });
  const ids = [...r.entries.keys()];
  for (const id of ['core:actor.golem', 'core:actor.colossus', 'core:actor.dummy', 'core:actor.wolf', 'core:actor.rival', 'core:actor.wisp', 'mymod:actor.beast',
    'core:bp.house', 'core:bp.tree', 'core:bp.crates', 'core:arm.fireball', 'core:arm.katana', 'core:arm.bomb', 'core:rival.r1', 'core:rival.r2']) {
    assert.ok(ids.includes(id), `mirrored ${id}`);
  }
  assert.ok(!ids.includes('core:actor.knight.shield'), 'props skipped');
  assert.ok(!ids.includes('core:arm.secret'), 'hidden defs skipped');
  assert.ok(!ids.some((i) => i.includes('broken')), 'blueprint without build skipped');
  const get = (id) => r.get(id);
  assert.equal(get('core:actor.golem').cat, 'enemy'); assert.equal(get('core:actor.golem').sub, 'grunt');
  assert.equal(get('core:actor.colossus').sub, 'boss'); assert.equal(get('core:actor.colossus').cost.bosses, 1);
  assert.equal(get('core:actor.dummy').cat, 'target'); assert.equal(get('core:actor.wolf').sub, 'spirit');
  assert.equal(get('core:actor.rival').cat, 'fighter'); assert.equal(get('core:actor.rival').cost.fighters, 1);
  assert.equal(get('core:actor.wisp').place.snap, 'air');
  assert.equal(get('mymod:actor.beast').ns, 'mymod'); assert.equal(get('mymod:actor.beast').glyph, '獣');
  assert.equal(get('core:bp.house').sub, 'structure'); assert.equal(get('core:bp.tree').sub, 'nature'); assert.equal(get('core:bp.crates').sub, 'prop');
  assert.ok(Math.abs(get('core:bp.house').footprint.sx - 2 * (6.6 / 2 + 1)) < 1e-9, 'house footprint from the prepared pad');
  assert.equal(get('core:arm.hatchet').sub, 'axe', 'new weapon kinds get their own sub-tab');
  assert.ok(r.categories().find((c) => c.id === 'weapon').subs.some((s) => s.id === 'axe' && s.name === '斧'));
  assert.equal(get('core:arm.katana').sub, 'blade'); assert.equal(get('core:arm.fireball').sub, 'spell'); assert.equal(get('core:arm.bomb').sub, 'item');
  assert.equal(get('core:rival.r1').sub, 'named'); assert.equal(get('core:rival.r1').rivalId, 'r1');
  // idempotent: a second sync changes nothing
  const v = r.version;
  r.syncFromGame(g, mirrorAll, { blueprints: BP, rivals: RIV });
  assert.equal(r.version, v, 'second sync does not bump the version');
  // a removed source drops its mirror, a new one appears; custom entries survive
  r.register({ id: 'core:toy.x', cat: 'object', sub: 'toy', name: 'x', spawn: noop });
  g.spells.defs.delete('bomb');
  g.actors.types.set('brute', A);
  r.syncFromGame(g, mirrorAll, { blueprints: BP, rivals: RIV });
  assert.equal(r.get('core:arm.bomb'), null);
  assert.ok(r.get('core:actor.brute'));
  assert.ok(r.get('core:toy.x'), 'custom entry kept');
});

test('mirrored actor spawn maps options', () => {
  const r = new SpawnRegistry();
  let got = null;
  const g = fakeGame();
  g.actors.spawn = (type, pos, o) => { got = { type, pos, o }; return { kind: 'actor' }; };
  r.syncFromGame(g, mirrorAll, { blueprints: BP, rivals: RIV });
  const e = r.get('core:actor.golem');
  const opts = r.cleanOpts(e, { team: 'red', hp: 2, level: 3, elite: 'armored' });
  e.spawn({ game: g, sandbox: null, batch: 1 }, { x: 1, y: 0, z: 2 }, 0.5, opts);
  assert.equal(got.type, 'golem'); assert.equal(got.o.team, 'red'); assert.equal(got.o.hpScale, 2); assert.equal(got.o.level, 3);
  assert.equal(got.o.elite, 'armored'); assert.equal(got.o.yaw, 0.5); assert.equal(got.o.life, 0);
  r.get('core:rival.r2').spawn({ game: g, batch: 1 }, { x: 0, y: 0, z: 0 }, 0, r.cleanOpts(r.get('core:rival.r2'), {}));
  assert.equal(got.type, 'rival'); assert.equal(got.o.rivalId, 'r2');
});

test('formations', () => {
  const out = new Float32Array(24);
  for (const kind of ['cluster', 'line', 'ring']) {
    for (const cnt of [1, 2, 5, 12]) {
      assert.equal(formationOffsets(cnt, kind, 1.5, 0.7, out), cnt);
      let minD = Infinity;
      for (let i = 0; i < cnt; i++) for (let j = i + 1; j < cnt; j++) minD = Math.min(minD, Math.hypot(out[2 * i] - out[2 * j], out[2 * i + 1] - out[2 * j + 1]));
      if (cnt > 1) assert.ok(minD >= 1.5 * 0.85, `${kind} x${cnt}: units not closer than the spacing (${minD.toFixed(2)})`);
      if (cnt === 1) assert.ok(out[0] === 0 && out[1] === 0);
    }
  }
  // line is perpendicular to the heading
  formationOffsets(3, 'line', 2, 0, out);
  assert.ok(Math.abs(out[1]) < 1e-6 && Math.abs(out[0] + 2) < 1e-6, 'heading +Z: line along X');
  assert.equal(formationOffsets(40, 'cluster', 1, 0, out), 12, 'bounded by the output array');
  assert.ok(Math.abs(snapAngle(0.27, Math.PI / 12) - Math.PI / 12) < 1e-9);
});

test('tune caps', () => {
  assert.equal(capsFor('quest').actors, 24); assert.equal(capsFor('high').actors, 40); assert.equal(capsFor('low').fighters, 4);
  assert.ok(Object.isFrozen(SBX) && Object.isFrozen(SBX.caps.quest));
});

console.log(`sandbox-registry: ${n} tests passed`);
