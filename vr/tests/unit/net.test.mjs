// Unit tests for the network protocol (src/net/protocol.js). Run: node tests/unit/net.test.mjs
import assert from 'node:assert/strict';
import {
  encode, decode, validate, makeCode, normalizeCode, isCode, hostPeerId, sanitizeName, sanitizeAvatar, sanitizeExtra,
  Bucket, MAX_MSG, MAP_HALF, MAX_DMG_MSG, CODE_CHARS, ALLY_TYPES, MAX_ALLIES, LIMITS,
} from '../../src/net/protocol.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const pose = (x = 0) => [x, 1.6, 0, 0, 0, 0, 1];
const snap = (o = {}) => ({ t: 's', id: 'peer-1', n: 3, ts: 1000, h: pose(), l: pose(0.2), r: pose(-0.2), f: [0, 0, 0, 0.5], v: [1, 0, 0], hp: 80, mhp: 100, a: 1, iv: 0, st: [0, 0, 0, 0], lo: ['fireball', 'ward'], u: 0.3, g: [0, 0, 1, 0], ...o });

test('room codes', () => {
  for (let i = 0; i < 200; i++) { const c = makeCode(); assert.ok(isCode(c), c); for (const ch of c) assert.ok(CODE_CHARS.includes(ch)); }
  assert.equal(normalizeCode(' ab-c1o0x9z '), 'ABCX9Z');      // 1, O, 0 are not in the alphabet
  assert.equal(normalizeCode('abcdefgh'), 'ABCDEF');
  assert.equal(isCode('ABCDE'), false);
  assert.equal(hostPeerId('K7Q2MP'), 'mfracta-k7q2mp');
});

test('names are sanitised to ≤ 12 visible chars without control / bidi / markup', () => {
  assert.equal(sanitizeName('  Alice  '), 'Alice');
  assert.equal(sanitizeName('<b>x</b>'), 'bx/b');
  assert.equal(sanitizeName('a‮b​c\u0000d'), 'abcd');
  assert.equal(Array.from(sanitizeName('魔法使いの弟子でございますよろしく')).length, 12);
  assert.equal(Array.from(sanitizeName('🔥'.repeat(30))).length, 12);
  assert.equal(sanitizeName(''), 'まほうつかい');
  assert.equal(sanitizeName(12345), 'まほうつかい');
  assert.equal(sanitizeName('‮​'), 'まほうつかい');
  assert.ok(sanitizeName('e' + '́'.repeat(50)).length <= 4);
});

test('avatar sanitiser', () => {
  assert.deepEqual(sanitizeAvatar({ preset: 'sage', colors: { robe: '#ff0000', trim: 0x123456, bad: 'red', __proto__: { x: 1 } } }), { preset: 'sage', colors: { robe: '#ff0000', trim: 0x123456 } });
  assert.deepEqual(sanitizeAvatar('x'), { preset: 'x', colors: null });        // settings.avatar may be a plain preset id
  assert.equal(sanitizeAvatar('<script>'), null);
  assert.equal(sanitizeAvatar(42), null);
  assert.equal(sanitizeAvatar({ preset: '<script>' }), null);
});

test('snapshot round trip + clamping', () => {
  const s = decode(encode(snap()));
  assert.equal(s.t, 's'); assert.equal(s.id, 'peer-1'); assert.equal(s.a, true); assert.deepEqual(s.lo, ['fireball', 'ward']);
  const far = decode(encode(snap({ f: [1e6, -1e6, 5, 99], h: [0, 0, 0, 0, 0, 0, 0] })));
  assert.equal(far.f[0], 10000 > MAP_HALF ? MAP_HALF : 0); assert.equal(far.f[3], 10);
  assert.deepEqual(far.h.slice(3), [0, 0, 0, 1]);                 // degenerate quaternion → identity
  const q = decode(encode(snap({ h: [0, 1, 0, 0, 0, 0, 2] }))); assert.equal(q.h[6], 1);
  assert.equal(decode(encode(snap({ h: [0, 1] }))), null);
  assert.equal(decode(encode(snap({ l: [0, 1, 0, 0, 0, 0, 'x'] }))), null);
  assert.equal(decode(JSON.stringify(snap()).replace('"h":[0,1.6', '"h":[NaN,1.6')), null);    // invalid JSON
  const bad = decode(encode(snap({ lo: ['<img onerror>', { x: 1 }], hp: 1e9, g: [5, -5, 0, 0], st: [99, 0, 0, 9] })));
  assert.deepEqual(bad.lo, [null, null]); assert.equal(bad.hp, 1000); assert.deepEqual(bad.g, [1, 0, 0, 0]); assert.equal(bad.st[3], 1);
});

test('cast payloads: sanitised extra, unknown fields dropped', () => {
  const m = decode(encode({ t: 'c', id: 'p', p: { s: 'rift', sd: 'left', o: [0, 1, 0], d: [0, 0, -2], pw: 9, x: { kit: 'area', opts: { radius: 1e9, damage: 1e6, color: '#ff0000', fn: 'x', owner: { kind: 'player' } } }, evil: 1 } }));
  assert.equal(m.p.s, 'rift'); assert.equal(m.p.sd, 'left'); assert.deepEqual(m.p.d, [0, 0, -1]); assert.equal(m.p.pw, 4);
  assert.equal(m.p.x.opts.radius, 40); assert.equal(m.p.x.opts.damage, 150); assert.equal(m.p.x.opts.owner, undefined);
  assert.equal(m.p.evil, undefined);
  assert.equal(decode(encode({ t: 'c', p: { s: 'a b', o: [0, 0, 0], d: [0, 0, 1] } })), null);
  assert.equal(decode(encode({ t: 'c', p: { s: 'x', o: [0, 0, 0], d: [0, 0, 1], x: { kit: 5 } } })), null);
  // deep / huge structures are cut
  let deep = {}; const root = deep; for (let i = 0; i < 20; i++) { deep.a = {}; deep = deep.a; }
  const cut = sanitizeExtra(root); let d = 0; for (let o = cut; o && typeof o === 'object'; o = o.a) d++;
  assert.ok(d <= 6, `depth ${d}`);
  assert.equal(sanitizeExtra(new Array(1000).fill(1)).length, 64);
  const proto = sanitizeExtra(JSON.parse('{"__proto__":{"polluted":1},"a":1}'));
  assert.equal(({}).polluted, undefined); assert.equal(proto.a, 1); assert.ok(!Object.prototype.hasOwnProperty.call(proto, '__proto__'));
  // Vector3-likes are flattened
  assert.deepEqual(sanitizeExtra({ p: { isVector3: true, x: 1, y: 2, z: 3 } }), { p: [1, 2, 3] });
});

test('damage / death / match / misc validation', () => {
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 1e9, ty: 'fire' })).a, MAX_DMG_MSG);
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 10, ty: 'nuke' })).ty, 'magic');
  assert.equal(decode(encode({ t: 'd', to: '../x', a: 10 })), null);
  assert.deepEqual(decode(encode({ t: 'k', by: 'a' })), { t: 'k', id: null, by: 'a' });
  assert.equal(decode(encode({ t: 'k', by: 5 })), null);
  const kc = decode(encode({ t: 'k', by: 'a', cause: 'cut', plane: [0, 2, 0, 4], hit: [1e6, 1, 0, 99] }));
  assert.deepEqual(kc.plane, [0, 1, 0, 2]); assert.equal(kc.hit[0], 70); assert.equal(kc.hit[3], 3); assert.equal(kc.cause, 'cut');
  assert.equal(decode(encode({ t: 'k', by: 'a', cause: '<x>', plane: [0, 0, 0, 1] })).plane, undefined);
  assert.equal(decode(encode({ t: 'sv', plane: [0, 0, 0, 1] })), null);
  assert.equal(decode(encode({ t: 'sv', part: 'arm_l', plane: [1, 0, 0, 0] })).part, 'arm_l');
  assert.deepEqual(decode(encode({ t: 'd', to: 'b', a: 5, ty: 'cut', pl: [0, 0, 3, 0], hi: [0, 1, 0, 0.4] })).pl, [0, 0, 1, 0]);
  const end = decode(encode({ t: 'm', op: 'end', players: [['a', 3, 1], ['b', -4, 'x'], [1, 2, 3]], reason: 'kills' }));
  assert.deepEqual(end.players, [['a', 3, 1], ['b', 0, 0]]);
  assert.equal(decode(encode({ t: 'm', op: 'explode' })), null);
  const w = decode(encode({ t: 'welcome', yourId: 'g1', seed: -5, players: [{ id: 'h', name: '‮host', isHost: true }, { id: 'bad id' }], match: { active: true, kw: 1e9 } }));
  assert.equal(w.seed, 0); assert.equal(w.players.length, 1); assert.equal(w.players[0].name, 'host'); assert.equal(w.match.kw, 99);
  const h = decode(encode({ t: 'hello', name: 'x'.repeat(5000), version: '<script>', protocol: 1 }));
  assert.equal(h.name.length, 12); assert.equal(h.version, '?');
});

test('ally state / ally damage validation', () => {
  const ok = decode(encode({ t: 'as', n: 3, l: [[7, 1, 1e6, 500, -1e6, 99, 2, 999, -1], [8, 2, 1, 2, 3, 0.5, 0.25, 5, 0.5]] }));
  assert.equal(ok.l.length, 2);
  assert.deepEqual(ok.l[0], [7, 1, 70, 160, -70, 7, 1, 255, 0]);           // clamped to the map / ranges
  assert.deepEqual(ok.l[1], [8, 2, 1, 2, 3, 0.5, 0.25, 5, 0.5]);
  assert.deepEqual(decode(encode({ t: 'as', n: 1, l: [] })).l, []);             // "all my summons are gone"
  assert.equal(decode(encode({ t: 'as', l: [[7, ALLY_TYPES.length, 0, 0, 0, 0, 1, 0, 0]] })), null);   // unknown type
  assert.equal(decode(encode({ t: 'as', l: [[0, 1, 0, 0, 0, 0, 1, 0, 0]] })), null);                    // uid 0
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 0, 0, 0, 0, 1, 0, 0], [7, 1, 0, 0, 0, 0, 1, 0, 0]] })), null);   // duplicate uid
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 0, 0, 0, 0, 1, 0]] })), null);                       // short entry
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 'x', 0, 0, 0, 1, 0, 0]] })), null);
  assert.equal(decode(encode({ t: 'as', l: new Array(MAX_ALLIES + 1).fill(0).map((_, i) => [i + 1, 0, 0, 0, 0, 0, 1, 0, 0]) })), null);
  assert.equal(decode(encode({ t: 'as', l: 'x' })), null);
  assert.deepEqual(decode(encode({ t: 'ad', to: 'b', u: 7, a: 1e9, ty: 'nuke' })), { t: 'ad', to: 'b', from: null, u: 7, a: MAX_DMG_MSG, ty: 'magic' });
  assert.equal(decode(encode({ t: 'ad', to: 'b', u: 0, a: 5 })), null);
  assert.equal(decode(encode({ t: 'ad', to: '../x', u: 7, a: 5 })), null);
  assert.ok(LIMITS.as && LIMITS.ad);
});

test('decode rejects garbage without throwing', () => {
  for (const s of [null, 5, '', '[]', '"x"', '{', '{"t":"nope"}', '{"t":"s"}', 'x'.repeat(MAX_MSG + 1), `{"t":"pi","ts":${'9'.repeat(400)}}`, '{"t":"__proto__"}', '{"t":"constructor"}']) {
    const r = decode(s);
    if (s === `{"t":"pi","ts":${'9'.repeat(400)}}`) assert.equal(r.ts, 0); else assert.equal(r, null, String(s).slice(0, 40));
  }
  assert.equal(validate({ t: 'toString' }), null);
  assert.equal(encode({ big: 'x'.repeat(MAX_MSG) }), null);
});

test('token bucket rate limit', () => {
  const b = new Bucket(10, 5);
  let ok = 0; for (let i = 0; i < 20; i++) if (b.take(0)) ok++;
  assert.equal(ok, 5);
  assert.equal(b.take(0.05), false);
  assert.equal(b.take(0.2), true);     // 2 tokens refilled after 0.2 s at 10/s (0.15 s since the last call)
});

console.log(`# ${n} tests passed`);
