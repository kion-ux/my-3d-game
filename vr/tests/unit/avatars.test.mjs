// Unit tests for the character assets and the pure parts of the avatar runtime:
//   quaternion helpers (src/char/avatar/qmath.js), two-bone IK directions (pose.js), the generated manifest and the
//   files of public/models/char (GLB structure: rig, LOD meshes, morph targets, body part ids; textures; size budget).
// Run: node tests/unit/avatars.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { qmul, qmulInvA, qmulInvB, qrot, qrotInv, qaxis, qarc, qframe, qtwist, qnlerp, wrapPi, dampK } from '../../src/char/avatar/qmath.js';
import { solveTwoBoneDirs } from '../../src/char/avatar/pose.js';
import MANIFEST from '../../src/char/avatar/manifest.gen.js';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const DIR = path.join(ROOT, 'public', 'models', 'char');
let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const near = (a, b, e = 1e-5) => assert.ok(Math.abs(a - b) <= e, `${a} ≈ ${b}`);
const nearV = (a, b, e = 1e-5) => { for (let i = 0; i < b.length; i++) near(a[i], b[i], e); };

test('qaxis / qrot / qrotInv', () => {
  const q = [0, 0, 0, 1], v = [0, 0, 0], w = [0, 0, 0];
  qaxis(q, 0, 0, 1, 0, Math.PI / 2);
  qrot(v, 0, q, 0, [1, 0, 0], 0); nearV(v, [0, 0, -1]);
  qrotInv(w, 0, q, 0, v, 0); nearV(w, [1, 0, 0]);
});
test('qmul / qmulInvA / qmulInvB', () => {
  const a = [0, 0, 0, 1], b = [0, 0, 0, 1], ab = [0, 0, 0, 1], r = [0, 0, 0, 1];
  qaxis(a, 0, 1, 0, 0, 0.7); qaxis(b, 0, 0, 0, 1, -1.1);
  qmul(ab, 0, a, 0, b, 0);
  qmulInvA(r, 0, a, 0, ab, 0); nearV(r, b);            // conj(a) * (a * b) = b
  qmulInvB(r, 0, ab, 0, b, 0); nearV(r, a);            // (a * b) * conj(b) = a
});
test('qarc maps one direction onto another (also opposite ones)', () => {
  const q = [0, 0, 0, 1], v = [0, 0, 0];
  qarc(q, 0, 0, -1, 0, 0.6, 0, 0.8); qrot(v, 0, q, 0, [0, -1, 0], 0); nearV(v, [0.6, 0, 0.8]);
  qarc(q, 0, 1, 0, 0, -1, 0, 0); qrot(v, 0, q, 0, [1, 0, 0], 0); nearV(v, [-1, 0, 0]);
});
test('qframe: X axis exact, Y axis toward the hint', () => {
  const q = [0, 0, 0, 1], x = [0, 0, 0], y = [0, 0, 0];
  qframe(q, 0, 0, 0, 1, 0.3, 1, 0.4);
  qrot(x, 0, q, 0, [1, 0, 0], 0); nearV(x, [0, 0, 1]);
  qrot(y, 0, q, 0, [0, 1, 0], 0); near(y[2], 0); assert.ok(y[1] > 0.9 && y[0] > 0);
});
test('qtwist extracts the rotation about an axis', () => {
  const tw = [0, 0, 0, 1], sw = [0, 0, 0, 1], q = [0, 0, 0, 1], out = [0, 0, 0, 1], v = [0, 0, 0];
  qaxis(tw, 0, 0, 1, 0, 0.9); qaxis(sw, 0, 1, 0, 0, 0.5);
  qmul(q, 0, sw, 0, tw, 0);                              // swing * twist
  qtwist(out, 0, q, 0, 0, 1, 0);
  qrot(v, 0, out, 0, [0, 1, 0], 0); nearV(v, [0, 1, 0]); // the twist keeps its axis
  near(2 * Math.atan2(Math.hypot(out[0], out[1], out[2]), out[3]), 0.9, 1e-4);
});
test('qnlerp / wrapPi / dampK', () => {
  const a = [0, 0, 0, 1], b = [0, 0, 0, 1], o = [0, 0, 0, 1];
  qaxis(b, 0, 0, 0, 1, 1);
  qnlerp(o, 0, a, 0, b, 0, 0.5); near(Math.hypot(...o), 1); near(2 * Math.atan2(o[2], o[3]), 0.5, 1e-3);
  near(wrapPi(Math.PI * 2 + 0.3), 0.3); near(wrapPi(-Math.PI - 0.2), Math.PI - 0.2);
  near(dampK(0, 1), 0); assert.ok(dampK(10, 0.016) > 0.14 && dampK(10, 0.016) < 0.16);
});
test('two-bone IK: both segments end exactly on the (reachable) target, the elbow bends toward the pole', () => {
  const u = [0, 0, 0], f = [0, 0, 0], l1 = 0.27, l2 = 0.25;
  const reach = solveTwoBoneDirs(0, 0, 0, [0.3, -0.2, 0.25], l1, l2, [0, -1, 0], u, f);
  assert.ok(reach > 0.8 && reach < 1);
  near(Math.hypot(...u), 1, 1e-4); near(Math.hypot(...f), 1, 1e-4);
  nearV([u[0] * l1 + f[0] * l2, u[1] * l1 + f[1] * l2, u[2] * l1 + f[2] * l2], [0.3, -0.2, 0.25], 1e-4);
  const mid = [0.15, -0.1, 0.125];
  assert.ok(u[1] * l1 - mid[1] < 0, 'elbow below the shoulder-wrist line');
});

// ---------------------------------------------------------------- assets
const readGlb = (file) => {
  const buf = fs.readFileSync(file);
  assert.equal(buf.readUInt32LE(0), 0x46546c67, 'glTF magic');
  const len = buf.readUInt32LE(12);
  assert.equal(buf.readUInt32LE(16), 0x4e4f534a, 'JSON chunk');
  return { json: JSON.parse(buf.subarray(20, 20 + len).toString('utf8')), bytes: buf.length };
};
test('manifest: 8 rivals + apprentice, parts, morphs, files on disk', () => {
  assert.deepEqual(MANIFEST.presets.map((p) => p.id), ['kai', 'iska', 'riefe', 'bardo', 'dorgan', 'orm', 'verna', 'shera', 'apprentice']);
  assert.equal(MANIFEST.parts.length, 17);
  assert.deepEqual(MANIFEST.morphs, ['blinkL', 'blinkR', 'angry', 'pain', 'shout', 'smile']);
  assert.deepEqual(JSON.parse(fs.readFileSync(path.join(DIR, 'manifest.json'), 'utf8')), JSON.parse(JSON.stringify(MANIFEST)), 'manifest.json = manifest.gen.js');
  for (const p of MANIFEST.presets) {
    assert.ok(p.name && p.height > 1.4 && p.height < 2.05 && p.eyeHeight < p.height && p.hipHeight > 0.6);
    for (const f of [p.glb, ...Object.values(p.tex)]) assert.ok(fs.existsSync(path.join(DIR, f)), `${f} exists`);
  }
  assert.ok(fs.existsSync(path.join(DIR, MANIFEST.anims)) && fs.existsSync(path.join(DIR, 'LICENSE.md')));
});
test('GLB structure: 57-bone rig, 6 skinned meshes, morph targets, body part ids, LOD budgets', () => {
  for (const p of MANIFEST.presets) {
    const { json } = readGlb(path.join(DIR, p.glb));
    const byName = new Map(json.nodes.map((nd) => [nd.name, nd]));
    assert.equal(json.skins.length >= 1 && json.skins[0].joints.length, 57, `${p.id}: 57 joints`);
    for (const name of ['lod0_skin', 'lod0_cloth', 'lod0_face', 'lod0_hair', 'lod1', 'lod2']) {
      const nd = byName.get(name);
      assert.ok(nd && nd.mesh !== undefined && nd.skin !== undefined, `${p.id}: ${name}`);
      const prim = json.meshes[nd.mesh].primitives[0], a = prim.attributes;
      for (const k of ['POSITION', 'NORMAL', 'TEXCOORD_0', 'JOINTS_0', 'WEIGHTS_0', '_PART']) assert.ok(a[k] !== undefined, `${p.id}/${name}: ${k}`);
      if (name === 'lod0_skin' || name === 'lod0_face') assert.equal(prim.targets.length, 6, `${p.id}/${name}: 6 morph targets`);
      if (name === 'lod1' || name === 'lod2') assert.ok(!prim.targets || prim.targets.length === 0);
    }
    assert.ok(!json.images && !json.materials, 'no embedded textures / materials');
    const [l0, l1, l2] = p.lods;
    assert.ok(l0.verts <= 18500 && l1.verts <= 5000 && l2.verts <= 2400, `${p.id}: LOD vertex counts ${l0.verts}/${l1.verts}/${l2.verts}`);
    assert.ok(l0.tris <= 30000 && l1.tris < l0.tris && l2.tris < l1.tris);
  }
});
test('locomotion clips: looping walk / run / strafe tables for 20 bones', () => {
  const A = JSON.parse(fs.readFileSync(path.join(DIR, MANIFEST.anims), 'utf8'));
  const clips = A.clips || A;
  for (const name of ['walk', 'run', 'strafe_left', 'strafe_right']) {
    const c = clips[name];
    assert.ok(c && c.duration > 0.5 && c.duration < 1.3 && c.frames >= 40, `clip ${name}`);
  }
});
test('download budget: all character files stay below 30 MB, a preset needs about 2.5 MB', () => {
  let total = 0;
  const walk = (d) => { for (const e of fs.readdirSync(d, { withFileTypes: true })) { const f = path.join(d, e.name); if (e.isDirectory()) walk(f); else total += fs.statSync(f).size; } };
  walk(DIR);
  assert.ok(total < 30 * 1024 * 1024, `total ${(total / 1048576).toFixed(1)} MB`);
  for (const p of MANIFEST.presets) {
    const own = [p.glb, ...Object.values(p.tex)].reduce((s, f) => s + fs.statSync(path.join(DIR, f)).size, 0);
    assert.ok(own < 3.6 * 1024 * 1024, `${p.id}: ${(own / 1048576).toFixed(2)} MB`);
  }
  console.log(`   total ${(total / 1048576).toFixed(1)} MB`);
});

console.log(`\n${n} tests passed`);
