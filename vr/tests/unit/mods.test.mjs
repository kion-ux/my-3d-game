// Unit tests: pure mod core (src/mods/manifest.js, hash.js, loader.js, archetypes.js; design mods.md MD1).
// Run: node tests/unit/mods.test.mjs   (no DOM, no IndexedDB; the real arsenal lib is used for buildDefs)
import assert from 'node:assert/strict';
import { validateManifest, ensureCompatible, isModId, cleanText, majorOf, MOD_API, LIMITS } from '../../src/mods/manifest.js';
import { canonicalJSON, modHash, netId, parseNetId, diffMods, hashText } from '../../src/mods/hash.js';
import { parsePackage, fromText, fromFiles, fromUrl, orderMods, parseJSON, readHeader } from '../../src/mods/loader.js';
import { normalizeData, normalizeModel, runModel, buildDefs, clampVal, spawnEntry, MAX_OPS, ARCHETYPES } from '../../src/mods/archetypes.js';
import { CATEGORY_LABELS, MOD_ERRORS } from '../../src/ui/strings.js';
import * as lib from '../../src/arsenal/lib/index.js';
import * as THREE from 'three';

const t0 = performance.now();
let n = 0;
const tests = [];
const test = (name, fn) => tests.push([name, fn]);
const PROTO_MOD_RE = /^[A-Za-z0-9_.@-]{1,64}$/;          // net/protocol.js MOD_RE
const good = (o = {}) => ({ id: 'hotaru', name: '蛍火の連弾', version: '1.2.0', apiVersion: 1, type: 'data', data: { spells: [] }, ...o });

// ------------------------------------------------------------------------------------------- manifest
test('manifest: valid data + script manifests normalize', () => {
  const r = validateManifest(good({ author: '  作者  ', description: 'x'.repeat(500), icon: { glyph: '蛍火', color: '#C8FF6A' }, online: 'cosmetic', data: { texts: { ja: {} } } }));
  assert.ok(r.ok, r.errors.join());
  assert.equal(r.manifest.author, '作者');
  assert.equal(r.manifest.description.length, LIMITS.description);
  assert.deepEqual(r.manifest.icon, { glyph: '蛍', color: '#c8ff6a' });
  const s = validateManifest({ id: 'abc', name: 'A', type: 'script', main: 'main.js', apiVersion: 1, requires: { other_id: '^1.2' }, loadAfter: ['zzz', 'zzz', 'abc'] });
  assert.ok(s.ok, s.errors.join());
  assert.deepEqual(s.manifest.requires, { other_id: 1 });
  assert.deepEqual(s.manifest.loadAfter, ['zzz']);
  assert.equal(s.manifest.online, 'gameplay');
});
test('manifest: id rules (length, first char, charset, reserved)', () => {
  for (const id of ['ab', 'a'.repeat(13), '1abc', 'Abc', 'ab-c', 'ab c', '', null, 7, ['abc'], 'core', 'constructor', '__proto__'])
    assert.equal(validateManifest(good({ id })).ok, false, `id ${String(id)}`);
  for (const id of ['abc', 'a_b_c', 'z12345678901']) assert.ok(validateManifest(good({ id })).ok, id);
  assert.ok(isModId('abc') && !isModId('core') && !isModId('prototype'));
  assert.ok(validateManifest(good({ id: 'Abc' })).errors.includes(MOD_ERRORS.id));
});
test('manifest: type / main / data / apiVersion / online errors', () => {
  assert.equal(validateManifest(good({ type: 'binary' })).ok, false);
  assert.ok(validateManifest({ id: 'abc', name: 'x', type: 'script' }).errors.includes(MOD_ERRORS.main), 'missing main');
  assert.equal(validateManifest({ id: 'abc', name: 'x', type: 'script', main: '../evil.js' }).ok, false, 'path traversal');
  assert.equal(validateManifest({ id: 'abc', name: 'x', type: 'script', main: 'a/b.js' }).ok, false, 'subdir');
  assert.equal(validateManifest({ id: 'abc', name: 'x', type: 'script', main: 'main.exe' }).ok, false);
  assert.ok(validateManifest({ id: 'abc', name: 'x', type: 'data' }).errors.includes(MOD_ERRORS.dataMissing));
  assert.equal(validateManifest(good({ data: 42 })).ok, false);
  assert.equal(validateManifest(good({ apiVersion: 1.5 })).ok, false);
  assert.equal(validateManifest(good({ apiVersion: '1' })).ok, false);
  assert.equal(validateManifest(good({ online: 'yes' })).ok, false);
  assert.ok(validateManifest(good({ online: 'cosmetic', data: { spells: [] } })).errors.includes(MOD_ERRORS.cosmeticData));
  assert.equal(validateManifest(good({ version: 'banana' })).ok, false);
  assert.equal(validateManifest(good({ requires: { core: '1' } })).ok, false, 'reserved dep');
  assert.equal(validateManifest(good({ requires: { hotaru: '1' } })).ok, false, 'self dep');
  assert.equal(validateManifest(good({ loadAfter: 'abc' })).ok, false);
});
test('manifest: ensureCompatible (apiVersion > MOD_API is too new)', () => {
  assert.equal(ensureCompatible(validateManifest(good()).manifest), null);
  const m = validateManifest(good({ apiVersion: MOD_API + 1 })).manifest;
  assert.ok(m, 'a newer apiVersion is a valid manifest');
  assert.equal(ensureCompatible(m), MOD_ERRORS.tooNew);
  assert.equal(ensureCompatible(m, MOD_API + 1), null);
});
test('manifest: hostile inputs never throw (wrong types, huge numbers, prototype keys, long strings)', () => {
  for (const v of [null, undefined, 0, 'x', [], [1, 2], true, () => 1, new Date(), Object.create(null)]) {
    const r = validateManifest(v);
    assert.equal(r.ok, false);
  }
  const hostile = JSON.parse('{"__proto__": {"polluted": 1}, "constructor": {"prototype": {"x": 1}}, "id": "abc", "name": "n", "type": "data", "data": {}, "apiVersion": 1e308, "version": 1e308}');
  const r = validateManifest(hostile);
  assert.equal(r.ok, false);
  assert.equal({}.polluted, undefined); assert.equal(Object.prototype.x, undefined);
  const r2 = validateManifest(JSON.parse('{"id":"abc","name":"n","type":"data","data":{},"requires":{"constructor":"1","__proto__":"1"}}'));
  assert.equal(r2.ok, false, 'requires with prototype keys refused');
  const long = 'あ'.repeat(5e6);
  const t = performance.now();
  const r3 = validateManifest(good({ name: long, author: long, description: long + '‮\u0000' }));
  assert.ok(r3.ok);
  assert.equal(Array.from(r3.manifest.name).length, LIMITS.name);
  assert.ok(performance.now() - t < 200, 'long strings are cut before processing');
  assert.equal(cleanText('a\u0000b‮c\n\n d', 20), 'a b c d');
  assert.equal(cleanText('😀😀😀', 2), '😀😀', 'surrogate pairs not split');
  assert.equal(majorOf('2.3.4'), 2); assert.equal(majorOf('^1'), 1); assert.ok(Number.isNaN(majorOf('x'))); assert.ok(Number.isNaN(majorOf(1e9)));
});

// ------------------------------------------------------------------------------------------- hash
test('hash: stable across key order and file order, differs on a 1-byte change', () => {
  const a = { id: 'abc', name: 'A', data: { x: 1, y: [1, { b: 2, a: 1 }] } };
  const b = { data: { y: [1, { a: 1, b: 2 }], x: 1 }, name: 'A', id: 'abc' };
  assert.equal(canonicalJSON(a), canonicalJSON(b));
  const f1 = { 'main.js': 'export default 1', 'data.json': '{}' }, f2 = { 'data.json': '{}', 'main.js': 'export default 1' };
  const h = modHash(a, f1);
  assert.match(h, /^[0-9a-f]{12}$/);
  assert.equal(modHash(b, f2), h);
  assert.equal(modHash(a, { 'main.js': 'export default 1\r\n', 'data.json': '{}' }), modHash(a, { 'main.js': 'export default 1\n', 'data.json': '{}' }), 'CRLF = LF');
  assert.notEqual(modHash(a, { ...f1, 'main.js': 'export default 2' }), h);
  assert.notEqual(modHash({ ...a, name: 'B' }, f1), h);
  assert.notEqual(modHash(a, { 'main.js': 'export default 1', 'data.json': '{} ' }), h);
  assert.equal(hashText('magia'), hashText('magia'));
  assert.equal(hashText(''), 'bcbe4eaa10b1', 'known value (same in every runtime)');
  assert.equal(canonicalJSON({ a: NaN, b: Infinity, c: undefined, d: () => 1 }), '{"a":null,"b":null}');
  let deep = {}; for (let i = 0; i < 200; i++) deep = { d: deep };
  assert.ok(canonicalJSON(deep).length < 1000, 'depth capped');
});
test('hash: netId matches protocol MOD_RE, parseNetId, diffMods', () => {
  const pkg = parsePackage({ files: { 'mod.json': JSON.stringify(good()) } });
  assert.ok(pkg.ok);
  assert.equal(netId(pkg), pkg.netId);
  assert.match(pkg.netId, PROTO_MOD_RE);
  assert.ok(pkg.netId.length <= 64);
  assert.deepEqual(parseNetId(pkg.netId), { id: 'hotaru', hash: pkg.hash });
  assert.equal(parseNetId('abc@123'), null); assert.equal(parseNetId({}), null);
  const d = diffMods(['aaa@000000000001', 'bbb@000000000002', 'ccc@000000000003', 'junk', 5], ['bbb@000000000002', 'ccc@00000000000f', 'ddd@000000000004']);
  assert.deepEqual(d, { hostOnly: ['aaa'], mineOnly: ['ddd'], differ: ['ccc'] });
  assert.deepEqual(diffMods(null, undefined), { hostOnly: [], mineOnly: [], differ: [] });
});

// ------------------------------------------------------------------------------------------- loader
const SCRIPT = 'export default function (api) { api.log("hi"); }\n';
test('loader: the three package forms', () => {
  // 1. mod.json + files
  const m1 = parsePackage({ files: { 'mod.json': JSON.stringify({ id: 'quartz', name: '水晶', type: 'script', main: 'main.js', data: 'data.json' }), 'main.js': SCRIPT, 'data.json': '{"texts":{"ja":{"a":"あ"}}}' } });
  assert.ok(m1.ok, m1.errors?.join());
  assert.equal(m1.form, 'modjson'); assert.equal(m1.main, 'main.js'); assert.deepEqual(m1.data, { texts: { ja: { a: 'あ' } } });
  assert.ok(!('mod.json' in m1.files), 'the manifest is not a file of the package');
  // 2. single .json with inline script / inline data
  const m2 = parsePackage(JSON.stringify({ id: 'quartz', name: '水晶', type: 'script', script: SCRIPT }));
  assert.ok(m2.ok, m2.errors?.join()); assert.equal(m2.form, 'json'); assert.equal(m2.files['main.js'], SCRIPT); assert.equal(m2.manifest.script, null);
  const m2d = parsePackage(JSON.stringify(good()));
  assert.ok(m2d.ok); assert.deepEqual(m2d.data, { spells: [] });
  // 3. single .js with the header
  const js = `/*@mf-mod {"id":"quartz","name":"水晶","type":"script","apiVersion":1} */\n${SCRIPT}`;
  const m3 = parsePackage({ files: { 'quartz.js': js } });
  assert.ok(m3.ok, m3.errors?.join()); assert.equal(m3.form, 'js'); assert.equal(m3.main, 'quartz.js');
  const m3t = parsePackage(js);
  assert.ok(m3t.ok); assert.equal(m3t.main, 'main.js');
  assert.equal(m3t.hash, parsePackage({ files: { 'main.js': js } }).hash);
  assert.equal(m2.hash === m1.hash, false);
});
test('loader: header and JSON errors are reported in Japanese with the line', () => {
  assert.deepEqual(parsePackage({ files: { 'a.js': SCRIPT } }).errors, [MOD_ERRORS.header]);
  assert.deepEqual(parsePackage({ files: { 'a.js': '/*@mf-mod {"id":"abc","name":"x","type":"data","data":{}} */' } }).errors, [MOD_ERRORS.headerType]);
  const bad = parsePackage('{\n "id": "abc",\n "name": x\n}');
  assert.equal(bad.ok, false); assert.equal(bad.errors[0], MOD_ERRORS.json(3));
  assert.equal(parseJSON('{"a":').ok, false);
  assert.equal(readHeader('/*@mf-mod {bad} */').ok, false);
  assert.equal(parsePackage('hello').ok, false);
  assert.equal(parsePackage(null).ok, false);
  assert.equal(parsePackage({ files: { 'mod.json': '{"id":"abc","name":"x","type":"script","main":"main.js"}' } }).errors[0], MOD_ERRORS.mainMissing('main.js'));
});
test('loader: package limits (files, size, file types, names)', () => {
  const many = {}; for (let i = 0; i < 9; i++) many[`f${i}.js`] = '';
  assert.deepEqual(parsePackage({ files: many }).errors, [MOD_ERRORS.tooManyFiles]);
  assert.deepEqual(parsePackage({ files: { 'a.png': 'x' } }).errors, [MOD_ERRORS.fileType('a.png')]);
  assert.equal(parsePackage({ files: { '../a.js': 'x' } }).ok, false);
  assert.equal(parsePackage({ files: { 'mod.json': JSON.stringify(good()), 'big.js': 'x'.repeat(LIMITS.bytes + 1) } }).ok, false);
  assert.deepEqual(parsePackage('x'.repeat(LIMITS.bytes + 1)).errors, [MOD_ERRORS.tooBig]);
  assert.equal(parsePackage({ files: { 'mod.json': 5 } }).ok, false);
});
test('loader: fromText / fromFiles (async, File-like)', async () => {
  assert.ok((await fromText(JSON.stringify(good()))).ok);
  const file = (name, text) => ({ name, size: text.length, text: async () => text });
  const r = await fromFiles([file('mod.json', JSON.stringify({ id: 'quartz', name: 'q', type: 'script', main: 'main.js' })), file('main.js', SCRIPT)]);
  assert.ok(r.ok, r.errors?.join());
  const one = await fromFiles([file('hotaru.json', JSON.stringify(good()))]);
  assert.ok(one.ok); assert.equal(one.form, 'json');
  assert.equal((await fromFiles([{ name: 'a.js', size: LIMITS.bytes + 5, text: async () => '' }])).errors[0], MOD_ERRORS.tooBig);
  assert.equal((await fromFiles([])).ok, false);
  assert.equal((await fromFiles([file('x.txt', '')])).ok, false);
});
test('loader: fromUrl fetches siblings relative to mod.json; CORS / HTTP / timeout errors', async () => {
  const served = {
    'https://ex.test/m/mod.json': JSON.stringify({ id: 'quartz', name: 'q', type: 'script', main: 'main.js', data: 'data.json' }),
    'https://ex.test/m/main.js': SCRIPT, 'https://ex.test/m/data.json': '{}',
  };
  const calls = [];
  const fetch = async (url, o) => { calls.push([url, o.cache]); if (!(url in served)) return { ok: false, status: 404 }; return { ok: true, status: 200, headers: { get: () => null }, text: async () => served[url] }; };
  const r = await fromUrl('https://ex.test/m/mod.json', { fetch });
  assert.ok(r.ok, r.errors?.join());
  assert.deepEqual(r.source, { type: 'url', url: 'https://ex.test/m/mod.json' });
  assert.deepEqual(calls.map((c) => c[0]), ['https://ex.test/m/mod.json', 'https://ex.test/m/main.js', 'https://ex.test/m/data.json']);
  assert.ok(calls.every((c) => c[1] === 'no-store'));
  assert.equal((await fromUrl('https://ex.test/none.json', { fetch })).errors[0], MOD_ERRORS.fetch('HTTP 404'));
  assert.equal((await fromUrl('https://ex.test/x.json', { fetch: async () => { throw new TypeError('Failed to fetch'); } })).errors[0], MOD_ERRORS.cors);
  assert.equal((await fromUrl('https://ex.test/x.json', { fetch: () => new Promise(() => {}), timeoutMs: 30 })).errors[0], MOD_ERRORS.timeout);
  assert.equal((await fromUrl('javascript:alert(1)', { fetch })).ok, false);
  assert.equal((await fromUrl('not a url', { fetch })).ok, false);
});
test('loader: orderMods — requires, loadAfter, ties by order, missing / wrong major / cycles', () => {
  const P = (id, extra = {}, order) => ({ manifest: { id, version: '1.0.0', apiVersion: 1, requires: {}, loadAfter: [], ...extra }, order });
  let r = orderMods([P('ccc', { requires: { bbb: 1 } }, 0), P('bbb', { requires: { aaa: 1 } }, 1), P('aaa', {}, 2), P('ddd', {}, 3)]);
  assert.deepEqual(r.order, ['aaa', 'bbb', 'ccc', 'ddd']);
  assert.deepEqual(r.blocked, {});
  r = orderMods([P('zzz', {}, 0), P('aaa', { loadAfter: ['zzz', 'nothere'] }, 1), P('mmm', {}, 2)]);
  assert.deepEqual(r.order, ['zzz', 'aaa', 'mmm'], 'soft order, missing soft dep ignored');
  r = orderMods([P('aaa', { loadAfter: ['bbb'] }, 0), P('bbb', { loadAfter: ['aaa'] }, 1)]);
  assert.deepEqual(r.order, ['aaa', 'bbb'], 'soft cycle broken by order');
  r = orderMods([P('aaa', { requires: { bbb: 1 } }), P('bbb', { requires: { aaa: 1 } }), P('ccc', { requires: { aaa: 1 } }), P('ddd')]);
  assert.deepEqual(r.order, ['ddd']);
  assert.equal(r.blocked.aaa, MOD_ERRORS.cycle); assert.equal(r.blocked.bbb, MOD_ERRORS.cycle);
  assert.equal(r.blocked.ccc, MOD_ERRORS.depBlocked('aaa'));
  r = orderMods([P('aaa', { requires: { bbb: 2 } }), P('bbb'), P('ccc', { requires: { zzz: 1 } }), P('ddd', { apiVersion: 9 }), P('eee', { requires: { ddd: 1 } })]);
  assert.deepEqual(r.order, ['bbb']);
  assert.equal(r.blocked.aaa, MOD_ERRORS.depVersion('bbb', 2));
  assert.equal(r.blocked.ccc, MOD_ERRORS.missingDep('zzz'));
  assert.equal(r.blocked.ddd, MOD_ERRORS.tooNew);
  assert.equal(r.blocked.eee, MOD_ERRORS.depBlocked('ddd'));
  r = orderMods([P('aaa'), P('aaa')]);
  assert.deepEqual(r.order, []); assert.equal(r.blocked.aaa, MOD_ERRORS.duplicate('aaa'), 'an ambiguous id loads neither');
  assert.deepEqual(orderMods(null), { order: [], blocked: {} });
  assert.deepEqual(orderMods([null, 5, {}]).order, []);
  // a 3-cycle and a long chain
  r = orderMods([P('aaa', { requires: { bbb: 1 } }), P('bbb', { requires: { ccc: 1 } }), P('ccc', { requires: { aaa: 1 } })]);
  assert.deepEqual(r.order, []); assert.equal(Object.keys(r.blocked).length, 3);
  const chain = []; for (let i = 0; i < 24; i++) chain.push(P(`m${String(i).padStart(2, '0')}x`, i ? { requires: { [`m${String(i - 1).padStart(2, '0')}x`]: 1 } } : {}, 24 - i));
  assert.equal(orderMods(chain).order.join(), chain.map((p) => p.manifest.id).join());
});

// ------------------------------------------------------------------------------------------- archetypes
const DATA = {
  spells: [
    { name: 'stone_shot', jp: '石礫', kind: 'spell', category: 'earth', archetype: 'bolt', cost: 8, cooldown: 0.3, params: { damage: 999, speed: -5, count: 3.6, dmgType: 'nuke', color: '#abc' } },
    { name: 'frost_fan', category: 'frost', archetype: 'cone', params: { status: 'freeze', angle: 400 } },
    { name: 'bad_cat', category: 'summon', archetype: 'bolt' },
  ],
  weapons: [
    { name: 'kurogane', jp: '黒鉄の大鉈', category: 'axe', archetype: 'melee', cost: 1e300, rarity: 99, params: { reach: 50, damage: 'lots', cut: true, onHit: 'evil()' },
      model: [{ op: 'paint', c: '#333344' }, ['grip', { length: 0.3 }], { op: 'blade', length: 1.1, width: 0.09, edge: '#ffffff' }, { op: 'frame', at: [0, 0, -0.5], children: [['oct', 0.03]] }] },
    { name: 'engetsu', category: 'throwing', archetype: 'thrown', params: { returning: true } },
    { name: 'evil_model', category: 'blade', archetype: 'melee', model: [{ op: 'add', geo: 'x' }] },
  ],
  items: [{ name: 'tonic', archetype: 'potion', params: { heal: 500, duration: 5, speedScale: 9 } }],
  spawns: [{ name: 'moss', cat: 'enemy', jp: '苔の番兵', make: { actor: 'golem', count: 99, team: 'red', elite: 'lava' } }, { name: 'x', cat: 'enemy', make: { actor: 'golem', blueprint: 'house' } }],
  waves: [{ name: 'siege', jp: '攻城', waves: [[{ type: 'golem', count: 30 }, { type: 'knight', count: 30 }]] }],
  texts: { ja: { 'hello.world': 'こんにちは', 'BAD KEY': 'x', other: 5 } },
  unknownGroup: [1, 2, 3],
};
test('archetypes: clamping, defaults, namespacing, unknown keys dropped', () => {
  const { data, errors } = normalizeData(DATA, 'smith');
  const s = data.spells.find((x) => x.name === 'stone_shot');
  assert.equal(s.id, 'smith:stone_shot');
  assert.equal(s.params.damage, 80, 'damage 999 -> 80');
  assert.equal(s.params.speed, 4); assert.equal(s.params.count, 4); assert.equal(s.params.dmgType, 'magic'); assert.equal(s.params.color, '#abc');
  assert.equal(data.spells.find((x) => x.name === 'frost_fan').params.angle, 90);
  assert.ok(!data.spells.find((x) => x.name === 'bad_cat'), 'summon is script-only');
  assert.ok(errors.some((e) => e.includes('bad_cat') && e.includes(MOD_ERRORS.category('summon'))));
  const w = data.weapons.find((x) => x.name === 'kurogane');
  assert.equal(w.cost, 100); assert.equal(w.rarity, 5); assert.equal(w.params.reach, 2.2); assert.equal(w.params.damage, 15);
  assert.deepEqual(w.params.cut, { radius: 2, pushApart: 1.5 }); assert.equal(w.params.slam, null);
  assert.ok(!('onHit' in w.params), 'no callbacks from data');
  assert.equal(data.weapons.find((x) => x.name === 'engetsu').params.returning, true);
  assert.ok(errors.some((e) => e.includes('evil_model') && e.includes(MOD_ERRORS.modelOp('add'))));
  assert.equal(data.items[0].params.heal, 100); assert.equal(data.items[0].params.speedScale, 1.8); assert.equal(data.items[0].category, 'potion');
  assert.deepEqual(data.spawns[0].make, { kind: 'actor', ref: 'golem', count: 8, team: 'red', elite: null, scale: 1 });
  assert.equal(data.spawns.length, 1);
  assert.equal(data.waves[0].waves[0].reduce((a, g) => a + g.count, 0), 40, '<= 40 enemies per wave');
  assert.deepEqual(data.texts, { 'hello.world': 'こんにちは' });
  assert.ok(!('unknownGroup' in data));
  for (const k of Object.keys(ARCHETYPES.weapon)) assert.ok(k);
  for (const cats of [['earth', 'frost'], ['axe', 'throwing'], ['potion']]) for (const c of cats) assert.ok(CATEGORY_LABELS[c], c);
  assert.equal(clampVal(Infinity, { t: 'n', lo: 0, hi: 1, d: 0.5 }), 0.5);
  assert.equal(clampVal('0.7', { t: 'n', lo: 0, hi: 1, d: 0.5 }), 0.7);
});
test('archetypes: hostile data (prototype keys, wrong types, caps, duplicates)', () => {
  const hostile = JSON.parse('{"__proto__":{"polluted":1},"spells":{"0":1},"weapons":[null,7,"x",{"name":"__proto__"},{"name":"aa","archetype":"constructor","category":"blade"}],"items":[{"name":"p1","archetype":"potion","params":{"__proto__":{"heal":5}}}],"texts":{"ja":{"__proto__":"x"}}}');
  const { data, errors } = normalizeData(hostile, 'evil');
  assert.equal({}.polluted, undefined);
  assert.equal(data.weapons.length, 0); assert.equal(data.items.length, 1); assert.equal(data.items[0].params.heal, 30);
  assert.ok(errors.length >= 5);
  const many = { spells: Array.from({ length: 40 }, (_, i) => ({ name: `s${i}`, category: 'fire', archetype: 'bolt' })) };
  assert.equal(normalizeData(many, 'abc').data.spells.length, 24);
  const dup = normalizeData({ spells: [{ name: 'a', category: 'fire', archetype: 'bolt' }], weapons: [{ name: 'a', category: 'blade', archetype: 'melee' }] }, 'abc');
  assert.equal(dup.data.weapons.length, 0, 'one name per mod across groups');
  for (const v of [null, undefined, 5, 'x', []]) assert.doesNotThrow(() => normalizeData(v, 'abc'));
  const longName = normalizeData({ spells: [{ name: 'a'.repeat(29), category: 'fire', archetype: 'bolt' }] }, 'abc');
  assert.equal(longName.data.spells.length, 0);
});
test('archetypes: model ops whitelist, op cap, nesting depth', () => {
  assert.ok(normalizeModel([['box', 0.1, 0.1, 0.1]]).ops);
  assert.equal(normalizeModel([['eval', 'x']]).error, MOD_ERRORS.modelOp('eval'));
  assert.equal(normalizeModel([['constructor']]).error, MOD_ERRORS.modelOp('constructor'));
  assert.equal(normalizeModel([['__proto__']]).error, MOD_ERRORS.modelOp('__proto__'));
  assert.equal(normalizeModel(Array.from({ length: MAX_OPS + 1 }, () => ['box', 0.1, 0.1, 0.1])).error, MOD_ERRORS.modelOps);
  let deep = [['box', 0.1, 0.1, 0.1]]; for (let i = 0; i < 6; i++) deep = [{ op: 'frame', children: deep }];
  assert.equal(normalizeModel(deep).error, MOD_ERRORS.modelOps);
  const m = normalizeModel([['box', 99, -1, 'x', [1e9, 0, 0], [0, 0]], ['sphere', 0.1, null, [1, 1e9, -2], 1e6, 1e6]]);
  assert.deepEqual(m.ops[0], ['box', 2.5, 0.001, 0.1, [3, 0, 0], null]);
  assert.deepEqual(m.ops[1], ['sphere', 0.1, null, [1, 10, 2], 32, 24]);
});
test('archetypes: buildDefs with the real arsenal lib (hooks, model, vertex cap)', () => {
  const { data } = normalizeData(DATA, 'smith');
  const calls = [];
  const kit = { shootProjectile: (ctx, o) => calls.push(['shoot', o.damage, o.power, o.speed]), beam: (c, o) => calls.push(['beam', o]), cone: (c, o) => calls.push(['cone', o]),
    area: () => calls.push(['area']), aimGround: () => ({ x: 0, y: 0, z: 0 }), explode: () => calls.push(['explode']) };
  const { defs, errors } = buildDefs(data, 'smith', { lib, kit });
  assert.deepEqual(errors, []);
  const byId = Object.fromEntries(defs.map((d) => [d.id, d]));
  const bolt = byId['smith:stone_shot'];
  assert.equal(bolt.kind, 'spell'); assert.equal(bolt.name, '石礫'); assert.equal(bolt.mod, 'smith'); assert.equal(bolt.source, 'mod:smith');
  assert.equal(bolt.costMode, 'press');
  bolt.press({ state: {} });
  assert.equal(calls.filter((c) => c[0] === 'shoot').length, 4, 'count 4 projectiles');
  assert.deepEqual(calls[0].slice(1), [80, 1, 4]);
  const fan = byId['smith:frost_fan'];
  assert.equal(fan.costMode, 'channel'); assert.equal(typeof fan.press, 'function');
  const axe = byId['smith:kurogane'];
  assert.equal(axe.arch, 'melee'); assert.equal(axe.meleeGore.reach, 2.2); assert.equal(axe.category, 'axe');
  assert.equal(typeof axe.model, 'function');
  const mesh = axe.model(THREE, axe);
  assert.ok(mesh.isMesh && mesh.geometry.attributes.position.count > 100 && mesh.geometry.attributes.position.count <= 6000);
  assert.equal(byId['smith:engetsu'].arch, 'throw');
  const tonic = byId['smith:tonic'];
  assert.equal(tonic.costMode, 'cast'); assert.ok(tonic.modelOffset, 'potion hold frame');
  // a model above 6000 vertices is rejected; one just under is accepted
  const big = normalizeData({ weapons: [{ name: 'huge', category: 'blunt', archetype: 'melee', model: [['sphere', 0.1, null, 1, 32, 24], ['sphere', 0.1, [0, 0, -0.3], 1, 32, 24]] },
    { name: 'ok', category: 'blunt', archetype: 'melee', model: [['sphere', 0.1, null, 1, 32, 24]] }] }, 'abc');
  const bd = buildDefs(big.data, 'abc', { lib, kit });
  assert.deepEqual(bd.defs.map((d) => d.id), ['abc:ok']);
  assert.equal(bd.errors.length, 1); assert.ok(bd.errors[0].includes(MOD_ERRORS.modelBig));
  const b = runModel(new lib.ModelBuilder(), big.data.weapons[0].model);
  assert.ok(b.vertexCount > 6000);
  assert.deepEqual(buildDefs(data, 'smith', {}).defs, []);
});
test('archetypes: every archetype builds with defaults (and the charged bolt commits on release)', () => {
  const groups = { spells: [], weapons: [], items: [] };
  const catOf = { spell: 'arcane', weapon: { melee: 'blade', bow: 'bow', gun: 'gun', thrown: 'throwing', shield: 'shield' } };
  for (const a of Object.keys(ARCHETYPES.spell)) groups.spells.push({ name: `s_${a}`, category: catOf.spell, archetype: a });
  for (const a of Object.keys(ARCHETYPES.weapon)) groups.weapons.push({ name: `w_${a}`, category: catOf.weapon[a], archetype: a });
  for (const a of Object.keys(ARCHETYPES.item)) groups.items.push({ name: `i_${a}`, archetype: a });
  groups.spells.push({ name: 'charged', category: 'light', archetype: 'bolt', params: { charge: 1 } });
  const { data, errors } = normalizeData(groups, 'allx');
  assert.deepEqual(errors, []);
  const shots = [];
  const kit = { shootProjectile: (c, o) => shots.push(o.power) };
  const { defs, errors: e2 } = buildDefs(data, 'allx', { lib, kit });
  assert.deepEqual(e2, []);
  assert.equal(defs.length, 5 + 5 + 5 + 1);
  for (const d of defs) {
    assert.ok(d.press || d.update || d.equip, `${d.id} has hooks`);
    if (d.model) { const mesh = d.model(THREE, d); assert.ok(mesh.geometry.attributes.position.count > 0, d.id); }
  }
  const ch = defs.find((d) => d.id === 'allx:charged');
  const ctx = { state: {}, t: 0, cancelled: false, commit: () => true };
  ch.press(ctx); ctx.t = 0.5; ch.hold(ctx, 0.5); ch.release(ctx);
  assert.deepEqual(shots, [0.4 + 0.6 * 0.5]);
});
test('archetypes: spawnEntry delegates to the mirrored core entry', () => {
  const { data } = normalizeData({ spawns: [{ name: 'moss', cat: 'enemy', sub: 'grunt', jp: '苔の番兵', make: { actor: 'golem', count: 3 } }, { name: 'tw', cat: 'object', make: { blueprint: 'tower' } }] }, 'mossy');
  const got = [];
  const base = { id: 'core:actor.golem', footprint: { shape: 'disc', r: 1, h: 2 }, place: { snap: 'ground' }, uses: ['count'], spawn: (ctx, pos, yaw, o) => { got.push(o); return 'ref'; } };
  const reg = { get: (id) => (id === 'core:actor.golem' ? base : null) };
  const e = spawnEntry(data.spawns[0], reg);
  assert.equal(e.id, 'mossy:moss'); assert.equal(e.name, '苔の番兵'); assert.equal(e.sub, 'grunt'); assert.equal(e.footprint, base.footprint);
  assert.equal(e.spawn({}, {}, 0, { team: 'blue' }), 'ref');
  assert.deepEqual(got[0], { team: 'blue', count: 3 });
  assert.equal(spawnEntry(data.spawns[1], reg), null, 'unknown target');
});

test('purity: the core modules touch no DOM / IndexedDB / storage / crypto.subtle', async () => {
  const { readFileSync } = await import('node:fs');
  for (const f of ['manifest', 'hash', 'loader', 'archetypes']) {
    const src = readFileSync(new URL(`../../src/mods/${f}.js`, import.meta.url), 'utf8').replace(/\/\/.*$/gm, '');
    for (const bad of ['document.', 'window.', 'indexedDB', 'localStorage', 'crypto.subtle', "from 'three'"]) assert.ok(!src.includes(bad), `${f}.js uses ${bad}`);
  }
});

// ------------------------------------------------------------------------------------------- run
for (const [name, fn] of tests) {
  try { await fn(); n++; console.log('ok', name); } catch (e) { console.error('FAIL', name); throw e; }
}
const ms = performance.now() - t0;
console.log(`mods: ${n} tests passed in ${ms.toFixed(0)} ms`);
