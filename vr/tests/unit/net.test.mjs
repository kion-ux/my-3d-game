// Unit tests for the network protocol (src/net/protocol.js). Run: node tests/unit/net.test.mjs
import assert from 'node:assert/strict';
import { WORLD, applyWorldProfile } from '../../src/core/config.js';
import {
  encode, decode, validate, makeCode, normalizeCode, isCode, hostPeerId, sanitizeName, sanitizeAvatar, sanitizeExtra,
  Bucket, MAX_MSG, MAP_HALF, MAP_Y, mapHalf, clampPos, MAX_DMG_MSG, CODE_CHARS, ALLY_TYPES, ENEMY_TYPES, MAX_ALLIES, MAX_ENEMY_ROWS,
  LIMITS, NET_PROTOCOL, cutPlane, cutHit, planeWire, matchDesc, rateTier, teleportDist, interpDelay, IM, RULES,
} from '../../src/net/protocol.js';
import { Stroke, quantDir, dequantDir, encodeStroke, decodeStrokes } from '../../src/magic/trace.js';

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
  assert.equal(s.t, 's'); assert.equal(s.id, 'peer-1'); assert.equal(s.a, 1); assert.equal(s.iv, 0);   // 0 / 1 (relay size) assert.deepEqual(s.lo, ['fireball', 'ward']);
  const far = decode(encode(snap({ f: [1e6, -1e6, 5, 99], h: [0, 0, 0, 0, 0, 0, 0] })));
  assert.equal(far.f[0], MAP_HALF); assert.equal(far.f[1], MAP_Y[0]); assert.equal(far.f[3], 10);
  assert.deepEqual(far.h.slice(3), [0, 0, 0, 1]);                 // degenerate quaternion → identity
  const q = decode(encode(snap({ h: [0, 1, 0, 0, 0, 0, 2] }))); assert.equal(q.h[6], 1);
  const q3 = decode(encode(snap({ h: [0, 1, 0, 0.123, -0.457, 0.789, 0.391] }))); assert.deepEqual(q3.h.slice(3), [0.123, -0.457, 0.789, 0.391]);   // already unit to 1e-3: kept
  const qn = decode(encode(snap({ h: [0, 1, 0, 0.1, 0.2, 0.3, 0.4] }))); assert.deepEqual(qn.h.slice(3), [0.1826, 0.3651, 0.5477, 0.7303]);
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
  // protocol 3: with a hit point the plane's d is relative to it (dRel = d + n·hit): n (0,1,0), dRel 4/2 = 2, hit y 1 → d = 1
  const kc = decode(encode({ t: 'k', by: 'a', cause: 'cut', plane: [0, 2, 0, 4], hit: [1e6, 1, 0, 99] }));
  assert.deepEqual(kc.plane, [0, 1, 0, 1]); assert.equal(kc.hit[0], MAP_HALF); assert.equal(kc.hit[3], 3); assert.equal(kc.cause, 'cut');
  assert.deepEqual(decode(encode({ t: 'k', by: 'a', plane: [0, 2, 0, 4] })).plane, [0, 1, 0, 2]);      // no hit: absolute (legacy)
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
  assert.deepEqual(ok.l[0], [7, 1, MAP_HALF, MAP_Y[1], -MAP_HALF, 7, 1, 255, 0]);           // clamped to the map / ranges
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

// ====================================================================================== protocol 3 (open world, WP5)
const withProfile = (name, fn) => { const was = WORLD.profile; applyWorldProfile(name); try { fn(); } finally { applyWorldProfile(was); } };

test('protocol 3: version, mapHalf from the world profile (classic 96 / open 544), MAP_Y', () => {
  assert.equal(NET_PROTOCOL, 3);
  withProfile('classic', () => { assert.equal(mapHalf(), 96); assert.equal(MAP_HALF, 96); assert.deepEqual(clampPos([1e4, 1e4, -1e4]), [96, MAP_Y[1], -96]); });
  withProfile('open', () => {
    assert.equal(mapHalf(), 544); assert.equal(MAP_HALF, 544);                // live binding follows the profile
    assert.deepEqual(clampPos([500, 200, -1e4]), [500, 200, -544]);
    const s = decode(encode(snap({ f: [500, 30, -480, 0] }))); assert.deepEqual(s.f.slice(0, 3), [500, 30, -480]);
  });
  assert.deepEqual(MAP_Y, [-60, 220]);
  assert.equal(mapHalf(), 96);
});

test('cut planes: relative to the hit point, exact (< 1 mm) at x = 500; absolute without a hit', () => {
  withProfile('open', () => {
    let worst = 0, worstAbs = 0;
    for (let i = 0; i < 200; i++) {
      // a blade plane through a point near (500, y, -300) with an arbitrary normal; the hit is within 1 m of it
      const nx = Math.sin(i * 1.3) * 0.8, ny = Math.cos(i * 0.7), nz = Math.sin(i * 2.1) * 0.6, l = Math.hypot(nx, ny, nz);
      const n = [nx / l, ny / l, nz / l], P = [500 + (i % 7) * 0.3, 1.2 + (i % 3) * 0.4, -300 - (i % 5) * 0.2];
      const d = -(n[0] * P[0] + n[1] * P[1] + n[2] * P[2]);
      const hit = [P[0] + 0.31, P[1] - 0.22, P[2] + 0.17, 0.5].map((x) => Math.round(x * 1000) / 1000);
      const m = decode(encode({ t: 'd', to: 'b', a: 5, ty: 'cut', pl: planeWire([...n, d], hit), hi: hit }));
      const [mx, my, mz, md] = m.pl;
      assert.ok(Math.abs(Math.hypot(mx, my, mz) - 1) < 1e-9);
      // signed distance of points around the hit (<= 1.5 m) from the decoded vs the original plane
      for (const o of [[0, 0, 0], [1, 0, 0], [0, 1, 0], [0, 0, 1], [-0.8, 0.5, -0.6]]) {
        const X = hit[0] + o[0], Y = hit[1] + o[1], Z = hit[2] + o[2];
        const e = Math.abs((mx * X + my * Y + mz * Z + md) - (n[0] * X + n[1] * Y + n[2] * Z + d));
        if (e > worst) worst = e;
      }
      // protocol 2 (absolute d, normal rounded to mm): the same plane decoded without the hit
      const r3 = (x) => Math.round(x * 1000) / 1000, abs = cutPlane([r3(n[0]), r3(n[1]), r3(n[2]), r3(d)]);
      worstAbs = Math.max(worstAbs, Math.abs(abs[0] * hit[0] + abs[1] * hit[1] + abs[2] * hit[2] + abs[3] - (n[0] * hit[0] + n[1] * hit[1] + n[2] * hit[2] + d)));
    }
    console.log(`  relative plane error at x 500: ${(worst * 1000).toFixed(3)} mm (absolute encoding: ${(worstAbs * 1000).toFixed(1)} mm)`);
    assert.ok(worst < 1e-3, `relative round trip error ${worst}`);
    // sv / k carry the same relative planes
    const hit = [500, 1, -300, 0.4], pw = planeWire([1, 0, 0, -499.5], hit);
    assert.deepEqual(pw, [1, 0, 0, 0.5]);
    assert.deepEqual(decode(encode({ t: 'sv', plane: pw, hit })).plane, [1, 0, 0, -499.5]);
    assert.deepEqual(decode(encode({ t: 'k', by: null, plane: pw, hit })).plane, [1, 0, 0, -499.5]);
    // no hit: legacy absolute d, clamped to the map diagonal
    assert.deepEqual(cutPlane([1, 0, 0, -500]), [1, 0, 0, -500]);
    assert.equal(cutPlane([1, 0, 0, -1e4])[3], -Math.hypot(544, 544, 220));
    assert.equal(cutPlane([0, 0, 0, 1], hit), null);
    assert.equal(cutHit([1e6, 0, 0, 1])[0], 544);
  });
});

test('quaternions are rounded to 4 decimals; relayed snapshot <= 400 chars on average (200 samples, +-500 m)', () => {
  withProfile('open', () => {
    const r3 = (x) => Math.round(x * 1000) / 1000;
    let seed = 12345;
    const rnd = () => ((seed = (Math.imul(seed, 1103515245) + 12345) >>> 0) / 4294967296);
    const quat = () => { const a = [rnd() - 0.5, rnd() - 0.5, rnd() - 0.5, rnd() - 0.5], l = Math.hypot(...a); return a.map((x) => r3(x / l)); };
    const peer = '3f1c9a52-7d4e-4b8a-9c21-5e6f7a8b9c0d';     // PeerJS broker ids are UUIDs (36 chars)
    let sum = 0, sumIn = 0, max = 0;
    const r2 = (x) => Math.round(x * 100) / 100;
    for (let i = 0; i < 200; i++) {
      // as Net._sendSnapshot builds it: feet absolute (mm), head / hands relative to the feet (mm), quats r3, cosmetic values r2
      const x = r3((rnd() - 0.5) * 1000), z = r3((rnd() - 0.5) * 1000), y = r3(rnd() * 40);
      const rel = (dx, dy, dz) => [r3(dx + (rnd() - 0.5) * 0.3), r3(dy + (rnd() - 0.5) * 0.3), r3(dz + (rnd() - 0.5) * 0.3)];
      const s = {
        t: 's', n: 1000 + i, ts: Math.round(3.6e6 + i * 50.3), /* the sender's performance.now() */ h: [...rel(0, 1.6, 0), ...quat()], l: [...rel(-0.3, 1.1, -0.2), ...quat()], r: [...rel(0.3, 1.1, -0.2), ...quat()],
        f: [x, y, z, r3((rnd() - 0.5) * 6)], v: [r2((rnd() - 0.5) * 8), r2((rnd() - 0.5) * 2), r2((rnd() - 0.5) * 8)],
        hp: r2(rnd() * 100), mhp: 100, a: 1, iv: 0, st: [0, r2(rnd()), 0, r2(rnd())], lo: ['fireball', 'sky_wings'], u: r2(rnd()), g: [r2(rnd()), 0, 1, 0],
      };
      const wire = encode(s);                       // guest → host
      const m = decode(wire); m.id = peer;          // the host stamps the sender id and re-encodes for the others
      const relay = encode(m);
      for (const q of [m.h, m.l, m.r]) for (let k = 3; k < 7; k++) assert.equal(Math.round(q[k] * 1e4) / 1e4, q[k]);
      sum += relay.length; sumIn += wire.length; max = Math.max(max, relay.length);
    }
    console.log(`  snapshot: sent ${(sumIn / 200).toFixed(0)} chars, relayed ${(sum / 200).toFixed(0)} avg / ${max} max`);
    assert.ok(sum / 200 <= 400, `relayed snapshot ${sum / 200} chars`);
  });
});

test("snapshot sp / df, welcome wp / tod / hp", () => {
  const s = decode(encode(snap({ sp: 1, df: 2 }))); assert.equal(s.sp, 1); assert.equal(s.df, 2);
  const s0 = decode(encode(snap({ sp: 'x', df: 0 }))); assert.equal(s0.sp, undefined); assert.equal(s0.df, undefined);   // absent: ffa snapshots unchanged
  assert.equal(decode(encode(snap({ df: 9 }))).df, 2);
  const W = { t: 'welcome', yourId: 'g1', seed: 7, players: [{ id: 'h', name: 'host', isHost: true }], match: { active: false } };
  const w = decode(encode({ ...W, wp: { id: 'open', ext: 1024 }, tod: 0.42, hp: [500, 3, -1e5] }));
  assert.deepEqual(w.wp, { id: 'open', ext: 1024 }); assert.equal(w.tod, 0.42); assert.deepEqual(w.hp, [MAP_HALF, 3, -MAP_HALF]);
  assert.deepEqual(decode(encode({ ...W, wp: { id: 'open', ext: 1e9 } })).wp, { id: 'open', ext: 4096 });
  const bad = decode(encode({ ...W, wp: { id: '<x>' }, tod: 'x', hp: [1, 2], match: { active: true, md: { rules: 'nuke' } } }));
  assert.ok(bad && bad.wp === undefined && bad.tod === undefined && bad.hp === undefined && bad.match.md === undefined, 'malformed optional fields are dropped, the welcome stays valid');
  assert.equal(decode(encode({ ...W, tod: 5 })).tod, 1);
  const wm = decode(encode({ ...W, match: { active: true, kw: 10, md: { rules: 'tdm', poi: 'colosseum', teams: [['h', 0], ['g1', 1]] } } }));
  assert.equal(wm.match.md.rules, 'tdm'); assert.deepEqual(wm.match.md.teams, [['h', 0], ['g1', 1]]);
});

test('match descriptor: valid / invalid / clamped; lms r0 81 rejected, 80 accepted', () => withProfile('open', () => {
  assert.deepEqual(RULES, ['ffa', 'tdm', 'koth', 'lms']);
  const ffa = matchDesc({});
  assert.deepEqual(ffa, { rules: 'ffa', poi: null, kw: 5, tl: 360, ff: 0, flight: 1, teams: [], hill: null, ring: null, pv: null });
  const full = {
    rules: 'lms', poi: 'colosseum', kw: 10, tl: 240, ff: 1, flight: 0, teams: [['a', 0], ['b', 1]],
    hill: { pts: [[-96, -160], [1e5, 3]], r: 6, rot: 60 },
    ring: { x: -96, z: -160, r0: 72, r1: 10, steps: [[0, -96, -160, 72], [60, -90, -150, 40], [240, -90, -150, 10]], dps: 4 },
    pv: { fl: 1, ms: [1.2, 0.8], dk: [24, 2, 1, 1], aa: 1 },
  };
  const md = decode(encode({ t: 'm', op: 'start', kw: 10, tl: 240, md: full })).md;
  assert.equal(md.rules, 'lms'); assert.equal(md.poi, 'colosseum'); assert.equal(md.ff, 1); assert.equal(md.flight, 0);
  assert.deepEqual(md.hill.pts, [[-96, -160], [MAP_HALF, 3]]);                                  // clamped to the map
  assert.deepEqual(md.ring, full.ring); assert.deepEqual(md.pv, full.pv);
  // clamped numbers
  const cl = matchDesc({ ...full, kw: 1e9, tl: 1, hill: { pts: [[0, 0]], r: 99, rot: -5 }, ring: { ...full.ring, r1: 500, dps: 1e3 }, pv: { fl: 7, ms: [9, 0.1], dk: [1, 99, -1, 3.4], aa: 'x' } });
  assert.equal(cl.kw, 99); assert.equal(cl.tl, 30); assert.deepEqual([cl.hill.r, cl.hill.rot], [12, 0]); assert.deepEqual([cl.ring.r1, cl.ring.dps], [60, 40]);
  assert.deepEqual(cl.pv, { fl: 2, ms: [2, 0.5], dk: [8, 8, 0, 3], aa: 0 });
  assert.equal(matchDesc({ ...full, pv: { fl: 0, dk: null } }).pv.dk, null);
  // lms ring r0: 10-80 (the ring stays inside the 80 m arena disc)
  assert.equal(matchDesc({ ...full, ring: { ...full.ring, r0: 81 } }), null);
  assert.equal(matchDesc({ ...full, ring: { ...full.ring, r0: 80 } }).ring.r0, 80);
  assert.equal(matchDesc({ ...full, ring: { ...full.ring, r0: 9.9 } }), null);
  assert.equal(matchDesc({ ...full, ring: { ...full.ring, steps: [[0, 0, 0, 81]] } }), null);   // every step r <= 80
  assert.equal(decode(encode({ t: 'm', op: 'start', md: { ...full, ring: { ...full.ring, r0: 81 } } })), null);   // a bad descriptor rejects the start
  // invalid shapes
  for (const bad of [{ rules: 'nuke' }, { poi: '<x>' }, { poi: 'x'.repeat(25) }, { teams: 'x' }, { teams: [['a', 2]] }, { teams: [['a', 0], ['a', 1]] },
    { teams: new Array(9).fill(0).map((_, i) => [`p${i}`, i & 1]) }, { hill: { pts: [] } }, { hill: { pts: [[0, 0], [1, 1], [2, 2], [3, 3], [4, 4]] } },
    { hill: { pts: [[0, 'x']] } }, { ring: { r0: 'x' } }, { ring: { r0: 40, steps: new Array(9).fill([0, 0, 0, 10]) } }, { pv: { ms: [1] } }, { pv: { dk: [1, 2, 3] } }, { pv: 5 }, 'x', null, []]) {
    assert.equal(matchDesc(bad), null, JSON.stringify(bad));
  }
  // end: 6-column scoreboard rows + team totals
  const end = decode(encode({ t: 'm', op: 'end', players: [['a', 3, 1, 120, 1, 0], ['b', 1, 2, 1e6, 5, 99]], tm: [7, 1e9], reason: 'end' }));
  assert.deepEqual(end.players, [['a', 3, 1, 120, 1, 0], ['b', 1, 2, 9999, 1, 9]]); assert.deepEqual(end.tm, [7, 9999]);
}));

test("scoreboard rows [id, kills, deaths, score, team, lives] + tm; 'w' / 'z' / 'tj' / 'ap' / 'ek'", () => {
  const sc = decode(encode({ t: 'sc', players: [['a', 1, 2], ['b', 3, 4, 50, 0, 1], ['c', 1, 1, 1, 1], ['d', 1, 1, 1, -7, 1]], time: 12, tm: [3, 4] }));
  assert.deepEqual(sc.players, [['a', 1, 2], ['b', 3, 4, 50, 0, 1], ['d', 1, 1, 1, -1, 1]]);     // 5 columns: dropped
  assert.deepEqual(sc.tm, [3, 4]);
  assert.equal(decode(encode({ t: 'sc', players: [], tm: [1] })).tm, undefined);
  // world clock (host → all)
  assert.deepEqual(decode(encode({ t: 'w', tod: 0.25, ds: 1440, wx: 2 })), { t: 'w', tod: 0.25, ds: 1440, wx: 2 });
  assert.deepEqual(decode(encode({ t: 'w', tod: 7, ds: 1, wx: 99 })), { t: 'w', tod: 1, ds: 60, wx: 7 });
  assert.equal(decode(encode({ t: 'w', ds: 600 })), null);
  // hill state: owner = team, peer id or nobody
  assert.deepEqual(decode(encode({ t: 'z', i: 1, o: 1, p: 0.5, c: 1 })), { t: 'z', i: 1, o: 1, p: 0.5, c: 1 });
  assert.deepEqual(decode(encode({ t: 'z', i: 9, o: 'peer-1', p: 3, c: 'x' })), { t: 'z', i: 3, o: 'peer-1', p: 1, c: 0 });
  assert.deepEqual(decode(encode({ t: 'z', i: 0, o: null })), { t: 'z', i: 0, o: null, p: 0, c: 0 });
  assert.equal(decode(encode({ t: 'z', o: '../x' })), null);
  assert.equal(decode(encode({ t: 'z', o: { a: 1 } })), null);
  assert.equal(decode(encode({ t: 'z', o: -5 })).o, -1);
  // team join (guest → host → all)
  assert.deepEqual(decode(encode({ t: 'tj', team: 1 })), { t: 'tj', id: null, team: 1 });
  assert.deepEqual(decode(encode({ t: 'tj', id: 'b', team: 0 })), { t: 'tj', id: 'b', team: 0 });
  for (const bad of [{ t: 'tj', team: 2 }, { t: 'tj', team: '1' }, { t: 'tj' }, { t: 'tj', id: '../x', team: 0 }]) assert.equal(decode(encode(bad)), null);
  // enemy projectile visual + enemy kill
  withProfile('open', () => {
    const ap = decode(encode({ t: 'ap', u: 17, ty: 'enemyFireball', o: [500, 2, -1e4], v: [30, 999, -1e9] }));
    assert.deepEqual(ap, { t: 'ap', u: 17, ty: 'enemyFireball', o: [500, 2, -544], v: [30, 120, -120] });
  });
  for (const bad of [{ u: 0 }, { u: 70000 }, { ty: '<x>' }, { o: [1, 2] }, { v: 'x' }]) assert.equal(decode(encode({ t: 'ap', u: 3, ty: 'arrow', o: [0, 1, 0], v: [1, 0, 0], ...bad })), null);
  assert.deepEqual(decode(encode({ t: 'ek', u: 4, by: 'a' })), { t: 'ek', u: 4, by: 'a' });
  assert.deepEqual(decode(encode({ t: 'ek', u: 4 })), { t: 'ek', u: 4, by: null });
  assert.equal(decode(encode({ t: 'ek', u: 0, by: 'a' })), null);
  assert.equal(decode(encode({ t: 'ek', u: 4, by: 5 })), null);
  assert.deepEqual([LIMITS.w, LIMITS.z, LIMITS.tj, LIMITS.ap, LIMITS.ek], [[1, 3], [6, 10], [4, 8], [20, 30], [10, 20]]);
});

test("'d' en (host-owned enemy hit): u required (1-65535); en without u rejected", () => {
  assert.deepEqual(decode(encode({ t: 'd', to: 'b', from: 'h', a: 12, ty: 'impact', en: 1, u: 9 })), { t: 'd', to: 'b', from: 'h', a: 12, ty: 'impact', en: 1, u: 9 });
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 12, en: 1 })), null);
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 12, en: 1, u: 0 })), null);
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 12, en: 1, u: 70000 })), null);
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 12, en: 2, u: 9 })), null);
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 12, en: 'x', u: 9 })), null);
  const pvp = decode(encode({ t: 'd', to: 'b', a: 12, en: 0, u: 9 }));
  assert.equal(pvp.en, undefined); assert.equal(pvp.u, undefined);                // en 0 / absent: ordinary PvP damage
  assert.equal(decode(encode({ t: 'd', to: 'b', a: 1e9, en: 1, u: 9 })).a, MAX_DMG_MSG);
});

test("'as' kind column: ally rows (k absent / 0) and up to 24 enemy rows (k 1); 24 enemy rows <= 1.5 KB", () => {
  assert.deepEqual(ENEMY_TYPES, ['golem', 'wisp', 'brute', 'archer', 'bomber', 'knight', 'shaman', 'wolf', 'serpent', 'colossus']);
  const mix = decode(encode({ t: 'as', n: 2, l: [[7, 1, 1, 2, 3, 0.5, 1, 1, 0.2], [8, 2, 1, 2, 3, 0.5, 1, 0, 0, 0], [7, ENEMY_TYPES.length - 1, 4, 5, 6, 1, 0.5, 2, 0.3, 1]] }));
  assert.deepEqual(mix.l, [[7, 1, 1, 2, 3, 0.5, 1, 1, 0.2], [8, 2, 1, 2, 3, 0.5, 1, 0, 0], [7, 9, 4, 5, 6, 1, 0.5, 2, 0.3, 1]]);   // uid unique per kind
  assert.equal(decode(encode({ t: 'as', l: [[7, ENEMY_TYPES.length, 0, 0, 0, 0, 1, 0, 0, 1]] })), null);       // unknown enemy type
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 0, 0, 0, 0, 1, 0, 0, 2]] })), null);                        // unknown kind
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 0, 0, 0, 0, 1, 0, 0, 1], [7, 2, 0, 0, 0, 0, 1, 0, 0, 1]] })), null);   // duplicate enemy uid
  assert.equal(decode(encode({ t: 'as', l: [[7, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0]] })), null);                     // 11 columns
  withProfile('open', () => {
    const r2 = (x) => Math.round(x * 100) / 100, r3 = (x) => Math.round(x * 1000) / 1000;
    const rows = [];
    for (let i = 0; i < MAX_ENEMY_ROWS; i++) rows.push([1000 + i * 37, i % ENEMY_TYPES.length, r2(-480 + i * 17.37), r2(12.5 + i * 0.37), r2(390 - i * 13.13), r3(Math.sin(i) * 3), r3(0.5 + 0.02 * i), i % 7, r2(i / 24), 1]);
    for (let i = 0; i < MAX_ALLIES; i++) rows.push([i + 1, i % ALLY_TYPES.length, r2(400 + i), 3.25, r2(-400 - i), 1.234, 1, 0, 0.5]);
    const enemies = encode({ t: 'as', id: '3f1c9a52-7d4e-4b8a-9c21-5e6f7a8b9c0d', n: 123456, l: rows.slice(0, MAX_ENEMY_ROWS) });
    console.log(`  'as' with ${MAX_ENEMY_ROWS} enemy rows: ${enemies.length} chars`);
    assert.ok(enemies.length <= 1536, `${enemies.length} chars`);
    const all = decode(encode({ t: 'as', n: 1, l: rows }));
    assert.equal(all.l.length, MAX_ENEMY_ROWS + MAX_ALLIES);
    assert.equal(decode(encode({ t: 'as', n: 1, l: [...rows, [999, 0, 0, 0, 0, 0, 1, 0, 0, 1]] })), null);      // 25 enemy rows
    assert.equal(decode(encode({ t: 'as', n: 1, l: [...rows, [999, 0, 0, 0, 0, 0, 1, 0, 0]] })), null);         // 9 ally rows
  });
});

test('interest tiers: 20 / 5 / 1 Hz by distance with 10 m hysteresis; rate-aware teleport distance and interpolation delay', () => {
  assert.deepEqual(IM.hz, [20, 5, 1]);
  assert.deepEqual([0, 79, 80, 249, 250, 1000].map((d) => rateTier(d)), [0, 0, 1, 1, 2, 2]);
  assert.equal(rateTier(NaN), 0); assert.equal(rateTier(undefined, 2), 0);
  assert.equal(rateTier(85, 0), 0); assert.equal(rateTier(90, 0), 1);        // near → mid only beyond 80 + 10
  assert.equal(rateTier(79.9, 1), 0); assert.equal(rateTier(85, 1), 1);       // mid → near below 80
  assert.equal(rateTier(255, 1), 1); assert.equal(rateTier(260, 1), 2); assert.equal(rateTier(255, 2), 2); assert.equal(rateTier(249, 2), 1);
  assert.equal(rateTier(300, 0), 2); assert.equal(rateTier(5, 2), 0);        // jumps (teleports) skip tiers
  assert.equal(teleportDist(50), 4); assert.equal(teleportDist(200), 5.2); assert.ok(Math.abs(teleportDist(1000) - 22) < 1e-9);
  assert.equal(interpDelay(50), 100); assert.equal(interpDelay(200), 300); assert.equal(interpDelay(1000), 1500);
});

test('traced cut keeps working far from the origin (stroke offsets relative to the clamped origin)', () => {
  // trace.js clamps the stroke origin with protocol clampPos BEFORE encoding: with mapHalf from the profile a player at
  // x 400 in the open world still gets every stroke through (protocol 2: dropped beyond 73 m)
  const strokeAt = (E) => {
    const s = new Stroke();
    s.E[0] = E[0]; s.E[1] = E[1]; s.E[2] = E[2]; s.d0 = 1.2;
    for (let i = 0; i < 3; i++) { quantDir(Math.sin(i * 0.3), 0.1 * i, -Math.cos(i * 0.3), s.q, i); dequantDir(s.q, i, s.u); }
    s.n = 3; s.measure();
    return s;
  };
  const roundTrip = (E) => {
    const O = clampPos([Math.round(E[0] * 1000) / 1000, Math.round(E[1] * 1000) / 1000, Math.round(E[2] * 1000) / 1000]);
    const k = [encodeStroke(strokeAt(E), O)];
    return decodeStrokes(k, O, [new Stroke()]);
  };
  withProfile('classic', () => { assert.equal(roundTrip([60, 1.6, -40]), 1); });
  withProfile('open', () => { assert.equal(roundTrip([400, 12.6, -300]), 1); assert.equal(roundTrip([-510, 150, 505]), 1); });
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
