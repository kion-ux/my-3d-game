#!/usr/bin/env node
// MAGIA FRACTA character pipeline (step a: one realistic rigged human through the whole route).
// See tools/char/*.mjs. Usage: node tools/build-characters.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { readPack, readTargets, readCatalog, applyTargets, ASSETS } from './char/pack.mjs';
import { shapeWeights, expressionWeights } from './char/shape.mjs';
import { buildSkeleton, baseSkin, PARTS } from './char/rig.mjs';
import { basePart, proxyPart, filterFaces, buildPrimitive, mergePrimitives } from './char/meshutil.mjs';
import { GlbWriter } from './char/glbwrite.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(ROOT, 'public', 'models', 'char');
fs.mkdirSync(OUT, { recursive: true });

const base = readPack('base.pack');
const targets = readTargets();
const catalog = readCatalog();
const BODY_VERTS = 13380;

const EXPRESSIONS = {
  blinkL: { 'eye-left-closure': 1 },
  blinkR: { 'eye-right-closure': 1 },
  angry: { 'eyebrows-left-down': 1, 'eyebrows-right-down': 1, 'mouth-compression': 0.6, 'nose-left-elevation': 0.6, 'nose-right-elevation': 0.6, 'eye-left-slit': 0.3, 'eye-right-slit': 0.3 },
  pain: { 'eyebrows-left-inner-up': 0.9, 'eyebrows-right-inner-up': 0.9, 'eye-left-slit': 0.8, 'eye-right-slit': 0.8, 'mouth-retraction': 0.7, 'mouth-open': 0.25, 'nose-left-elevation': 0.5, 'nose-right-elevation': 0.5 },
  shout: { 'mouth-open': 0.9, 'eyebrows-left-down': 0.7, 'eyebrows-right-down': 0.7, 'mouth-part-later': 0.5, 'nose-left-elevation': 0.4, 'nose-right-elevation': 0.4 },
  smile: { 'mouth-corner-puller': 0.85, 'eye-left-slit': 0.3, 'eye-right-slit': 0.3, 'eyebrows-left-extern-up': 0.15, 'eyebrows-right-extern-up': 0.15 },
};
const MORPH_NAMES = Object.keys(EXPRESSIONS);

function buildCharacter(preset) {
  const weights = shapeWeights(preset.shape, catalog);
  const missing = [];
  const dm = applyTargets(base.arrays.positions, targets, weights, missing);
  if (missing.length) console.warn('missing targets', missing);
  // floor: lowest body vertex -> y = 0, decimetres -> metres
  let floor = Infinity;
  for (let i = 0; i < BODY_VERTS; i++) floor = Math.min(floor, dm[i * 3 + 1]);
  const toMetres = (a) => { const o = new Float32Array(a.length); for (let i = 0; i < a.length; i += 3) { o[i] = a[i] * 0.1; o[i + 1] = (a[i + 1] - floor) * 0.1; o[i + 2] = a[i + 2] * 0.1; } return o; };
  const toDelta = (a, b) => { const o = new Float32Array(a.length); for (let i = 0; i < a.length; i++) o[i] = (a[i] - b[i]) * 0.1; return o; };
  const pos = toMetres(dm);
  const skel = buildSkeleton(base.meta, dm);
  for (const b of skel.bones) { for (const k of ['head', 'tail']) b[k] = [b[k][0] * 0.1, (b[k][1] - floor) * 0.1, b[k][2] * 0.1]; }
  const skin = baseSkin(base, skel);
  const partOfBone = Uint8Array.from(skel.bones.map((b) => b.part));
  // expression morphs (base-mesh space, dm)
  const morphBases = MORPH_NAMES.map((n) => applyTargets(dm, targets, expressionWeights(EXPRESSIONS[n], preset.shape)));
  const morphDeltas = morphBases.map((mb) => toDelta(mb, dm));

  const px = (file, name) => proxyPart(readPack(file), dm, toMetres, skin, morphBases, name);
  // body, minus the vertices hidden by the outfit
  const outfit = readPack(`proxies/outfit_${preset.outfit}.pack`);
  const hidden = new Uint8Array(base.meta.vertexCount);
  for (const v of outfit.arrays.deleteVerts) hidden[v] = 1;
  let body = basePart(base, pos, skin);
  body.morphs = morphDeltas;
  body = filterFaces(body, (f, c) => !(hidden[c[0]] && hidden[c[1]] && hidden[c[2]] && hidden[c[3]]));
  const eyes = px('proxies/eyes_high-poly.pack', 'eyes');
  const brows = px(`proxies/eyebrows_${preset.brows}.pack`, 'brows');
  const lashes = px(`proxies/eyelashes_${preset.lashes}.pack`, 'lashes');
  const hair = px(`proxies/hair_${preset.hair}.pack`, 'hair');
  const cloth = px(`proxies/outfit_${preset.outfit}.pack`, 'outfit');
  const teeth = px('proxies/teeth_teeth_base.pack', 'teeth');
  const tongue = px('proxies/tongue_tongue01.pack', 'tongue');
  const opt = { partOfBone, morphCount: MORPH_NAMES.length };
  const prims = [buildPrimitive([body], opt), buildPrimitive([cloth], opt), buildPrimitive([eyes], opt), buildPrimitive([hair], opt), buildPrimitive([brows], opt), buildPrimitive([lashes], opt), buildPrimitive([teeth], opt), buildPrimitive([tongue], opt)];
  const names = ['skin', 'cloth', 'eyes', 'hair', 'brows', 'lashes', 'teeth', 'tongue'];
  return { skel, prims, names };
}

function writeGlb(file, ch) {
  const g = new GlbWriter();
  const root = g.node({ name: 'Armature' });
  const nodeOf = [];
  ch.skel.bones.forEach((b, i) => {
    const p = b.parent < 0 ? [0, 0, 0] : ch.skel.bones[b.parent].head;
    nodeOf[i] = g.node({ name: b.name, translation: [b.head[0] - p[0], b.head[1] - p[1], b.head[2] - p[2]], extras: { tail: b.tail.map((x) => +x.toFixed(5)), part: b.part } }, b.parent < 0 ? root : nodeOf[b.parent]);
  });
  const ibm = new Float32Array(ch.skel.bones.length * 16);
  ch.skel.bones.forEach((b, i) => { ibm.set([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -b.head[0], -b.head[1], -b.head[2], 1], i * 16); });
  const skin = g.skin(nodeOf, ibm, nodeOf[0]);
  ch.prims.forEach((p, i) => {
    const mesh = g.mesh(ch.names[i], [{ attributes: p.attributes, indices: p.indices, targets: p.targets }], MORPH_NAMES);
    g.node({ name: ch.names[i], mesh, skin });
  });
  fs.writeFileSync(file, g.toBuffer());
}

const preset = {
  id: 'test', outfit: 'female_elegantsuit01', hair: 'bob02', brows: 'eyebrow001', lashes: 'eyelashes02',
  shape: { gender: 0.05, age: 0.52, muscle: 0.45, weight: 0.42, height: 0.5, proportions: 0.8, caucasian: 1, breastSize: 0.45, modifiers: {} },
};
const ch = buildCharacter(preset);
writeGlb(path.join(OUT, 'test.glb'), ch);
const texdir = path.join(OUT, 'tex'); fs.mkdirSync(texdir, { recursive: true });
for (const [src, dst] of [['web/textures/skin_young_caucasian_female.jpg', 'skin.jpg'], ['web/textures/eyes_brown.png', 'eyes.png'], ['web/textures/hair_bob02.png', 'hair.png'],
  ['web/textures/eyebrows_eyebrow001.png', 'brows.png'], ['web/textures/eyelashes_eyelashes02.png', 'lashes.png'], ['web/textures/outfit_female_elegantsuit01.jpg', 'cloth.jpg'],
  ['web/textures/teeth_teeth_base.png', 'teeth.png'], ['web/textures/tongue_tongue01.jpg', 'tongue.jpg']]) fs.copyFileSync(path.join(ASSETS, src), path.join(texdir, dst));
console.log('test.glb', (fs.statSync(path.join(OUT, 'test.glb')).size / 1024).toFixed(0), 'KB', ch.prims.map((p, i) => `${ch.names[i]}:${p.vertexCount}v/${p.triCount}t`).join(' '));
console.log('bones', ch.skel.bones.length, 'height', Math.max(...ch.prims[0].attributes.POSITION.filter((_, i) => i % 3 === 1)).toFixed(3), PARTS.length);
