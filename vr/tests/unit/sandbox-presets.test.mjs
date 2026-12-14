// Unit tests: sandbox presets 編成 (src/sandbox/presets.js, content/presets.js) - SB7.
// Run: node tests/unit/sandbox-presets.test.mjs
import assert from 'node:assert/strict';
import { PresetStore, PRESET_KEY, PRESET_LIMITS, capture, validate, toWorld, toLocal, summary, unitCount, wantsSpectate, cleanName } from '../../src/sandbox/presets.js';
import { BUILTIN_PRESETS, registerBuiltinPresets } from '../../src/sandbox/content/presets.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok', name); };
const mem = () => { const m = new Map(); return { m, getItem: (k) => (m.has(k) ? m.get(k) : null), setItem: (k, v) => m.set(k, String(v)) }; };
const fakeReg = (ids) => ({ get: (id) => (ids.includes(id) ? { id, name: id.split('.').pop() } : null) });

test('toWorld / toLocal are inverse for any anchor yaw; yaw 0 keeps axes, forward of the anchor is -z', () => {
  const a = { x: 3, z: -7 };
  for (const yaw of [0, 0.3, -1.2, Math.PI, 2.9]) {
    const w = toWorld({ x: 1.5, z: -4, yaw: 0.4 }, a, yaw, {});
    const l = toLocal(w.x, w.z, w.yaw, a, yaw, {});
    assert.ok(Math.abs(l.x - 1.5) < 1e-9 && Math.abs(l.z + 4) < 1e-9, `inverse at ${yaw}`);
    assert.ok(Math.abs(Math.sin(l.yaw - 0.4)) < 1e-9);
  }
  const w0 = toWorld({ x: 0, z: -5 }, { x: 0, z: 0 }, 0, {});
  assert.ok(Math.abs(w0.x) < 1e-9 && Math.abs(w0.z + 5) < 1e-9);
  // the player looks toward +X: headYaw = atan2(-fx, -fz) = -PI/2; "5 m ahead" must land at +X
  const w1 = toWorld({ x: 0, z: -5 }, { x: 0, z: 0 }, -Math.PI / 2, {});
  assert.ok(Math.abs(w1.x - 5) < 1e-9 && Math.abs(w1.z) < 1e-9, `ahead -> +X (${w1.x}, ${w1.z})`);
});

test('validate: clamps numbers, drops unknown entries (counted), caps 64 items, cleans names and params', () => {
  const reg = fakeReg(['core:actor.golem']);
  const items = [
    { e: 'core:actor.golem', x: 9999, z: 'x', yaw: 7, n: 40, f: 'zigzag', t: 'purple', ai: 0, hp: 3, lv: 99, el: 'nope', par: { a: 1, 'bad key': 2, s: 'ok', o: {} } },
    { e: 'mymod:actor.beast', x: 1, z: 1 },
    { e: 'BAD ID' },
  ];
  const v = validate({ id: 'u3', name: '  とても長い名前の編成です、十二文字を超える  ', items }, reg);
  assert.equal(v.items.length, 1);
  assert.equal(v.skipped, 2);
  const it = v.items[0];
  assert.equal(it.x, PRESET_LIMITS.coord); assert.equal(it.z, 0);
  assert.ok(it.yaw <= Math.PI && it.yaw >= -Math.PI);
  assert.equal(it.n, 12); assert.equal(it.f, 'cluster'); assert.equal(it.t, 'enemy'); assert.equal(it.ai, 0);
  assert.equal(it.hp, 2); assert.equal(it.lv, 10); assert.equal(it.el, 0);
  assert.deepEqual(it.par, { a: 1, s: 'ok' });
  assert.equal([...v.name].length, 12);
  assert.equal(cleanName(''), '編成');
  // without a registry unknown namespaced ids are kept (user presets survive a disabled mod)
  assert.equal(validate({ items }, null).items.length, 2);
  const many = Array.from({ length: 80 }, (_, i) => ({ e: 'core:actor.golem', x: i }));
  const vm = validate({ items: many }, reg);
  assert.equal(vm.items.length, 64); assert.equal(vm.skipped, 16);
  assert.equal(validate({ items: [] }), null);
  assert.equal(validate(null), null);
  assert.equal(validate({ items: 'x' }), null);
});

test('capture: one item per placed unit at its spawn position, relative to the anchor, duplicates of a unit once', () => {
  const things = [
    { batch: 1, entry: { id: 'core:actor.golem' }, pos: { x: 10, z: 5 }, yaw: 1, opts: { team: 'red', ai: true, hp: 2, level: 3, elite: 'armored', par: {} } },
    { batch: 1, entry: { id: 'core:actor.golem' }, pos: { x: 10, z: 5 }, yaw: 1, opts: { team: 'red' } },          // same unit, 2nd ref
    { batch: 2, entry: { id: 'core:toy.blocks' }, pos: { x: 4, z: 1 }, yaw: 0, opts: { team: 'enemy', ai: false } },
    { batch: 3, entry: { id: 'core:actor.wolf' }, pos: { x: 0, z: 0 }, yaw: 0, opts: {}, dead: true },
    { batch: 4, entry: { id: 'core:preset.x', cat: 'preset' }, pos: { x: 0, z: 0 }, yaw: 0, opts: {} },
  ];
  const p = capture(things, { x: 4, z: 5 }, 0, { name: '編成1', alive: (t) => !t.dead });
  assert.equal(p.items.length, 2);
  assert.deepEqual([p.items[0].x, p.items[0].z, p.items[0].t, p.items[0].hp, p.items[0].lv, p.items[0].el], [6, 0, 'red', 2, 3, 'armored']);
  assert.deepEqual([p.items[1].x, p.items[1].z, p.items[1].ai], [0, -4, 0]);
  // capture with a rotated anchor, then toWorld with the same anchor gives the same world positions
  const a = { x: -3, z: 2 }, yaw = 0.7;
  const p2 = capture(things, a, yaw, { alive: (t) => !t.dead });
  const w = toWorld(p2.items[0], a, yaw, {});
  assert.ok(Math.abs(w.x - 10) < 0.002 && Math.abs(w.z - 5) < 0.002, 'round trip within 2 mm');
  assert.ok(Math.abs(Math.sin(w.yaw - 1)) < 1e-3);
});

test('PresetStore: save / reload from storage / overwrite / rename / delete / limit 12 / names 編成N', () => {
  const s = mem();
  const st = new PresetStore(s);
  const pre = { items: [{ e: 'core:actor.golem', x: 1.234, z: -2.5, yaw: 0.5, t: 'blue' }] };
  assert.equal(st.nextName(), '編成1');
  const a = st.save(null, pre);
  assert.equal(a.id, 'u1'); assert.equal(a.name, '編成1');
  const b = st.save('試合', pre);
  assert.equal(b.id, 'u2');
  const raw = JSON.parse(s.getItem(PRESET_KEY));
  assert.equal(raw.v, 1); assert.equal(raw.list.length, 2);
  // a new store (page reload) reads the same presets back, positions identical
  const st2 = new PresetStore(s);
  assert.equal(st2.user().length, 2);
  assert.equal(st2.get('u1').items[0].x, 1.234);
  assert.equal(st2.get('u1').items[0].z, -2.5);
  assert.ok(st2.overwrite('u1', { items: [{ e: 'core:actor.wolf', x: 0, z: -3 }] }));
  assert.equal(st2.get('u1').name, '編成1');
  assert.equal(st2.get('u1').items[0].e, 'core:actor.wolf');
  assert.ok(st2.rename('u2', '決戦'));
  assert.equal(new PresetStore(s).get('u2').name, '決戦');
  assert.ok(st2.delete('u1'));
  assert.equal(new PresetStore(s).user().length, 1);
  for (let i = 0; i < 20; i++) st2.save(null, pre);
  assert.equal(st2.user().length, 12); assert.ok(st2.full);
  assert.equal(st2.save('x', pre), null, '13th refused');
  assert.equal(st2.save('x', { items: [] }), null, 'empty refused');
  // corrupt storage -> empty list, no throw
  s.setItem(PRESET_KEY, '{oops');
  assert.equal(new PresetStore(s).user().length, 0);
});

test('built-ins: 7 presets of the design, read-only, namespaced, valid; mod presets unregister by namespace', () => {
  assert.equal(BUILTIN_PRESETS.length, 7);
  const st = new PresetStore(mem());
  assert.equal(registerBuiltinPresets(st), 7);
  assert.equal(registerBuiltinPresets(st), 0, 'idempotent');
  const ids = st.builtins().map((p) => p.id.split('.').pop());
  assert.deepEqual(ids, ['knights_golems', 'wolfpack', 'twin_mages', 'giant', 'redblue', 'cutting', 'demolition']);
  assert.equal(st.get('core:preset.knights_golems').name, '騎士三人 対 石兵三体');
  assert.equal(st.delete('core:preset.wolfpack'), false, 'built-ins cannot be deleted');
  assert.equal(st.overwrite('core:preset.wolfpack', { items: [{ e: 'core:actor.golem' }] }), null);
  // wolfpack: 6 wolves on a ring of radius 12 looking at the centre
  for (const it of st.get('core:preset.wolfpack').items) {
    assert.ok(Math.abs(Math.hypot(it.x, it.z) - 12) < 0.02);
    const fx = -Math.sin(it.yaw), fz = -Math.cos(it.yaw);            // actor forward at yaw
    assert.ok(fx * -it.x + fz * -it.z > 11.9, 'faces the centre');
  }
  // unit counts per tier: the Quest tier keeps at most 4 human fighters in 紅蒼戦 / 巨像と援軍
  const rb = st.get('core:preset.redblue');
  assert.equal(unitCount(rb, 'desktop'), 8); assert.equal(unitCount(rb, 'quest'), 4);
  assert.equal(rb.items.filter((i) => i.tier !== 'desktop').length, 4);
  assert.ok(wantsSpectate(st.get('core:preset.knights_golems')));
  assert.ok(!wantsSpectate(st.get('core:preset.wolfpack')));
  assert.equal(summary(st.get('core:preset.knights_golems'), (id) => ({ 'core:actor.knight': '盾騎士', 'core:actor.golem': '石兵' })[id]), '盾騎士 ×3（紅組） 対 石兵 ×3（蒼組）');
  assert.ok(st.registerBuiltin({ id: 'mymod:preset.tower', name: '櫓攻め', items: [{ e: 'mymod:toy.tower' }] }));
  assert.equal(st.registerBuiltin({ id: 'nonamespace', items: [{ e: 'core:actor.golem' }] }), null);
  assert.ok(st.errors.some((e) => e.includes('<ns>:preset')));
  assert.equal(st.unregisterNamespace('mymod'), 1);
  assert.equal(st.get('mymod:preset.tower'), null);
  assert.equal(st.builtins().length, 7);
});

console.log(`${n} passed`);
