#!/usr/bin/env node
// MAGIA FRACTA character pipeline: CC0 MakeHuman-derived data (npm devDependency `ara3d-data`) -> public/models/char/.
//
//   node tools/build-characters.mjs [--only id,id] [--force-tex] [--no-tex]        (npm run build:chars)
//
// Per preset of tools/char/cast.mjs:
//   1. shape targets are applied to the base mesh (tools/char/shape.mjs), the skeleton joints are measured on the
//      morphed mesh and the 163-bone source skin is folded onto the 57-bone game rig (tools/char/rig.mjs);
//   2. eyes, teeth, tongue, brows, lashes and hair proxies are fitted to the morphed face; expression targets
//      become sparse morph targets (blinkL blinkR angry pain shout smile) on every part that follows the face;
//   3. the mage outfit is tailored around the body (tools/char/garments.mjs) and covered skin faces are deleted;
//   4. three LODs are written to <id>.glb: lod0 = 4 meshes (skin, cloth, face atlas, hair atlas), lod1 / lod2 = one
//      mesh each that samples the per-preset LOD atlas; every vertex carries its body part id (_PART);
//   5. textures are resized / tinted / atlased / painted in headless Chromium (tools/char/texbake.mjs);
// The first-person arms (upper arm to fingertips, with the outfit's sleeve) are NOT separate files: the runtime cuts
// them out of the lod0 skin / cloth meshes of <id>.glb by bone weight (src/char/avatar/armProvider.js), so the
// player's arms and body share one download.
// Outputs: <id>.glb, tex/*, anims.json (mocap clips, see tools/char/mocap/), manifest.json, LICENSE.md
//          (+ src/char/avatar/manifest.gen.js, the manifest as a module).
// Sources and licences: tools/char/LICENSE.char.md (copied to public/models/char/LICENSE.md).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { readPack, readTargets, readCatalog, applyTargets } from './char/pack.mjs';
import { shapeWeights, expressionWeights } from './char/shape.mjs';
import { buildSkeleton, baseSkin, PARTS } from './char/rig.mjs';
import { basePart, proxyPart, filterFaces, buildPrimitive, clusterDecimate, vertexNormals } from './char/meshutil.mjs';
import { tailorOutfit, joinParts, REGION } from './char/garments.mjs';
import { GlbWriter } from './char/glbwrite.mjs';
import { bakeTextures } from './char/texbake.mjs';
import { CAST as CAST_RAW, ORDER } from './char/cast.mjs';

const CAST = ORDER.map((id) => CAST_RAW.find((p) => p.id === id));

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(ROOT, 'public', 'models', 'char');
const TEX = path.join(OUT, 'tex');
const args = process.argv.slice(2);
const only = args.includes('--only') ? args[args.indexOf('--only') + 1].split(',') : null;
fs.mkdirSync(TEX, { recursive: true });

const base = readPack('base.pack');
const targets = readTargets();
const catalog = readCatalog();
const BODY_VERTS = 13380;       // vertices below this index are the body; the rest are helper vertices (joints, hair, ...)

/** Expression morph targets: weights of the data set's facial action units. */
const EXPRESSIONS = {
  blinkL: { 'eye-left-closure': 1 },
  blinkR: { 'eye-right-closure': 1 },
  angry: { 'eyebrows-left-down': 1, 'eyebrows-right-down': 1, 'mouth-compression': 0.6, 'nose-left-elevation': 0.6, 'nose-right-elevation': 0.6, 'eye-left-slit': 0.3, 'eye-right-slit': 0.3 },
  pain: { 'eyebrows-left-inner-up': 0.9, 'eyebrows-right-inner-up': 0.9, 'eye-left-slit': 0.8, 'eye-right-slit': 0.8, 'mouth-retraction': 0.7, 'mouth-open': 0.25, 'nose-left-elevation': 0.5, 'nose-right-elevation': 0.5 },
  shout: { 'mouth-open': 0.9, 'eyebrows-left-down': 0.7, 'eyebrows-right-down': 0.7, 'mouth-part-later': 0.5, 'nose-left-elevation': 0.4, 'nose-right-elevation': 0.4 },
  smile: { 'mouth-corner-puller': 0.85, 'eye-left-slit': 0.3, 'eye-right-slit': 0.3, 'eyebrows-left-extern-up': 0.15, 'eyebrows-right-extern-up': 0.15 },
};
const MORPH_NAMES = Object.keys(EXPRESSIONS);

// UV transforms [su, sv, ou, ov] (glTF convention) into the atlases painted by tools/char/texpaint.js
const UVX = {
  eyes: [0.5, 1, 0, 0], teeth: [0.25, 0.5, 0.5, 0], tongue: [0.25, 0.5, 0.75, 0],            // face atlas 1024 x 512
  hair: [1, 0.75, 0, 0], brows: [0.5, 0.25, 0, 0.75], lashes: [0.5, 0.25, 0.5, 0.75],        // hair atlas 1024 x 1024
};
const LODX = { skin: [0.5, 0.5, 0, 0], cloth: [0.5, 0.5, 0.5, 0], face: [0.5, 0.25, 0, 0.5], hair: [0.5, 0.5, 0.5, 0.5] };   // LOD atlas quadrants

/** Low-poly body proxy as a part with a body region per vertex. */
function bodyProxy(file, dm, toMetres, skin) {
  const px = readPack(file), part = proxyPart(px, dm, toMetres, skin, null, 'body');
  const n = px.meta.vertexCount, region = new Uint8Array(n), { refs, weights } = px.arrays;
  for (let v = 0; v < n; v++) {
    let k = 0;
    for (let r = 1; r < 3; r++) if (weights[v * 3 + r] > weights[v * 3 + k]) k = r;
    region[v] = base.arrays.regions[refs[v * 3 + k]];
  }
  part.region = region;
  return part;
}

function buildCharacter(preset) {
  const weights = shapeWeights(preset.shape, catalog), missing = [];
  const dm = applyTargets(base.arrays.positions, targets, weights, missing);
  if (missing.length) console.warn(`  ${preset.id}: missing targets`, missing.join(' '));
  let floor = Infinity;
  for (let i = 0; i < BODY_VERTS; i++) floor = Math.min(floor, dm[i * 3 + 1]);
  const toMetres = (a) => { const o = new Float32Array(a.length); for (let i = 0; i < a.length; i += 3) { o[i] = a[i] * 0.1; o[i + 1] = (a[i + 1] - floor) * 0.1; o[i + 2] = a[i + 2] * 0.1; } return o; };
  const pos = toMetres(dm);
  const skel = buildSkeleton(base.meta, dm);
  for (const b of skel.bones) for (const k of ['head', 'tail']) b[k] = [b[k][0] * 0.1, (b[k][1] - floor) * 0.1, b[k][2] * 0.1];
  const skin = baseSkin(base, skel);
  const partOfBone = Uint8Array.from(skel.bones.map((b) => b.part));
  const morphBases = MORPH_NAMES.map((n) => applyTargets(dm, targets, expressionWeights(EXPRESSIONS[n], preset.shape)));
  const morphDeltas = morphBases.map((mb) => { const o = new Float32Array(mb.length); for (let i = 0; i < mb.length; i++) o[i] = (mb[i] - dm[i]) * 0.1; return o; });
  const regions = base.arrays.regions;
  const ctx = { pos, regions, faceVerts: base.arrays.faceVerts, skin, skel, bodyVerts: BODY_VERTS };
  const female = preset.gender === 'female';
  const proxyLow = bodyProxy(female ? 'proxies/body_female1605.pack' : 'proxies/body_male1591.pack', dm, toMetres, skin);
  const proxyMin = bodyProxy('proxies/body_proxy741.pack', dm, toMetres, skin);
  const px = (file, name, morph = true) => proxyPart(readPack(file), dm, toMetres, skin, morph ? morphBases : null, name);
  const opt = { partOfBone, morphCount: MORPH_NAMES.length };
  const optLod = (group) => ({ partOfBone, morphCount: 0, uvXform: () => LODX[group] });

  // ------------------------------------------------------------------ LOD 0
  const outfit0 = tailorOutfit(ctx, preset.outfit, { cols: 36, ringStep: 1, sleeveCols: 14, sleeveRings: 10, proxy: proxyLow });
  const hidden = (v) => outfit0.hide(regions[v], pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]);
  let body = basePart(base, pos, skin, 'skin');
  body.morphs = morphDeltas;
  body.normals = vertexNormals(body);                        // before deleting faces, so borders keep smooth normals
  body = filterFaces(body, (f, c) => !(hidden(c[0]) && hidden(c[1]) && hidden(c[2]) && hidden(c[3])));
  // eyes: the inner eyeballs only (the outer cornea shells of the high-poly eyes are replaced by a shader highlight)
  let eyes = px('proxies/eyes_high-poly.pack', 'eyes', false);
  { // drop the cornea shells (their UVs sit in the small corner patch of the eye texture) and the unseen back halves
    const src = eyes, ez = skel.bones[skel.index.get('LeftEye')].head[2]; let o = 0; const keep = [];
    for (let f = 0; f < src.faceSizes.length; f++) {
      const t = src.faceUVs[o]; let z = 0;
      for (let k = 0; k < src.faceSizes[f]; k++) z += src.pos[src.faceVerts[o + k] * 3 + 2];
      keep.push(!(src.uvs[t * 2] > 0.86 && src.uvs[t * 2 + 1] < 0.14) && z / src.faceSizes[f] > ez - 0.003); o += src.faceSizes[f];
    }
    eyes = filterFaces(src, (f) => keep[f]);
  }
  eyes.uvX = UVX.eyes;
  let teeth = px('proxies/teeth_teeth_base.pack', 'teeth');
  { // keep the front of the mouth only (molars are never seen)
    let zf = -Infinity; for (let i = 2; i < teeth.pos.length; i += 3) zf = Math.max(zf, teeth.pos[i]);
    const p = teeth.pos;
    teeth = filterFaces(teeth, (f, c) => { let z = 0; for (const v of c) z += p[v * 3 + 2]; return z / c.length > zf - 0.019; });
  }
  teeth.uvX = UVX.teeth;
  const tongue = px('proxies/tongue_tongue01.pack', 'tongue'); tongue.uvX = UVX.tongue;
  const brows = px(`proxies/eyebrows_${preset.brows}.pack`, 'brows'); brows.uvX = UVX.brows;
  const lashes = px(`proxies/eyelashes_${preset.lashes}.pack`, 'lashes'); lashes.uvX = UVX.lashes;
  const hair = preset.hair ? px(`proxies/hair_${preset.hair}.pack`, 'hair', false) : null;
  if (hair) hair.uvX = UVX.hair;
  const cloth0 = joinParts('cloth', outfit0.parts);
  const lod0 = {
    skin: buildPrimitive([body], opt),
    cloth: buildPrimitive([cloth0], { partOfBone, morphCount: 0 }),
    face: buildPrimitive([eyes, teeth, tongue], opt),
    hair: buildPrimitive(hair ? [hair, brows, lashes] : [brows, lashes], opt),
  };

  // ------------------------------------------------------------------ LOD 1 / LOD 2 (one mesh each, LOD atlas)
  // strict: a face is dropped as soon as ONE corner is covered (the coarse faces of the lowest LOD would poke through)
  const lowBody = (proxy, outfit, strict = false) => filterFaces(proxy, (f, c) => {
    const h = (v) => outfit.hide(proxy.region[v], proxy.pos[v * 3], proxy.pos[v * 3 + 1], proxy.pos[v * 3 + 2]);
    return strict ? !c.some(h) : !c.every(h);
  });
  const outfit1 = tailorOutfit(ctx, preset.outfit, { cols: 18, ringStep: 2, sleeveCols: 8, sleeveRings: 6, proxy: proxyMin });
  const eyesLow = px('proxies/eyes_low-poly.pack', 'eyes', false); eyesLow.uvX = UVX.eyes;
  const withX = (p, x) => ({ ...p, uvX: p.uvX ? [p.uvX[0] * x[0], p.uvX[1] * x[1], p.uvX[2] * x[0] + x[2], p.uvX[3] * x[1] + x[3]] : x });
  const lodParts = (bodyP, outfit, hairCell, withEyes) => {
    const list = [withX(bodyP, LODX.skin), withX(joinParts('cloth', outfit.parts), LODX.cloth)];
    if (withEyes) list.push(withX(eyesLow, LODX.face));
    if (hair) list.push(withX(clusterDecimate(hair, hairCell), LODX.hair));
    return list;
  };
  const lod1 = buildPrimitive(lodParts(lowBody(proxyLow, outfit1), outfit1, 0.022, true), { partOfBone, morphCount: 0 });
  const outfit2 = tailorOutfit(ctx, preset.outfit, { cols: 10, ringStep: 3.2, sleeveCols: 6, sleeveRings: 4, proxy: proxyMin, proxyShortOnly: true });
  const lod2 = buildPrimitive(lodParts(lowBody(proxyMin, outfit2, true), outfit2, 0.05, false), { partOfBone, morphCount: 0 });
  void optLod;

  // measurements for the runtime
  const B = (n) => skel.bones[skel.index.get(n)];
  let top = 0; for (let i = 0; i < BODY_VERTS; i++) top = Math.max(top, pos[i * 3 + 1]);
  const info = {
    height: +top.toFixed(4), eyeHeight: +B('LeftEye').head[1].toFixed(4), hipHeight: +B('Hips').head[1].toFixed(4),
    lods: [
      { verts: lod0.skin.vertexCount + lod0.cloth.vertexCount + lod0.face.vertexCount + lod0.hair.vertexCount, tris: lod0.skin.triCount + lod0.cloth.triCount + lod0.face.triCount + lod0.hair.triCount,
        parts: { skin: lod0.skin.vertexCount, cloth: lod0.cloth.vertexCount, face: lod0.face.vertexCount, hair: lod0.hair.vertexCount } },
      { verts: lod1.vertexCount, tris: lod1.triCount }, { verts: lod2.vertexCount, tris: lod2.triCount },
    ],
  };
  return { skel, lod0, lod1, lod2, info, ctx, outfit0, pos, skin, regions };
}

function writeSkeleton(g, skel) {
  const root = g.node({ name: 'Armature' });
  const nodeOf = [];
  skel.bones.forEach((b, i) => {
    const p = b.parent < 0 ? [0, 0, 0] : skel.bones[b.parent].head;
    nodeOf[i] = g.node({ name: b.name, translation: [b.head[0] - p[0], b.head[1] - p[1], b.head[2] - p[2]], extras: { tail: b.tail.map((x) => +x.toFixed(5)), part: b.part } }, b.parent < 0 ? root : nodeOf[b.parent]);
  });
  const ibm = new Float32Array(skel.bones.length * 16);
  skel.bones.forEach((b, i) => ibm.set([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -b.head[0], -b.head[1], -b.head[2], 1], i * 16));
  return g.skin(nodeOf, ibm, nodeOf[0]);
}

function writeCharacterGlb(file, ch) {
  const g = new GlbWriter();
  const skin = writeSkeleton(g, ch.skel);
  const add = (name, p, morphs) => {
    const mesh = g.mesh(name, [{ attributes: p.attributes, indices: p.indices, targets: morphs ? p.targets : null }], morphs ? MORPH_NAMES : null);
    g.node({ name, mesh, skin });
  };
  add('lod0_skin', ch.lod0.skin, true); add('lod0_cloth', ch.lod0.cloth, false); add('lod0_face', ch.lod0.face, true); add('lod0_hair', ch.lod0.hair, true);
  add('lod1', ch.lod1, false); add('lod2', ch.lod2, false);
  fs.writeFileSync(file, g.toBuffer());
  return fs.statSync(file).size;
}

// ---------------------------------------------------------------------------------------------- main
const manifest = { version: 1, generator: 'tools/build-characters.mjs', parts: PARTS, morphs: MORPH_NAMES, presets: [], shared: { clothNormal: 'tex/cloth_n.jpg' } };
const texJobs = [{ kind: 'clothNormal', out: 'cloth_n.jpg', type: 'image/jpeg', quality: 0.9, group: '_shared' }];
for (const preset of CAST) {
  if (only && !only.includes(preset.id)) continue;
  const t0 = Date.now();
  const ch = buildCharacter(preset);
  const size = writeCharacterGlb(path.join(OUT, `${preset.id}.glb`), ch);
  const id = preset.id;
  texJobs.push(
    { group: id, kind: 'resize', src: `skin_${preset.skin}.jpg`, size: 1024, out: `${id}_skin.jpg`, quality: 0.9 },
    { group: id, kind: 'face', eyes: `eyes_${preset.eyes}.png`, teeth: 'teeth_teeth_base.png', tongue: 'tongue_tongue01.jpg', out: `${id}_face.jpg`, quality: 0.9 },
    { group: id, kind: 'hair', hair: preset.hair ? `hair_${preset.hair}.png` : null, hairTint: preset.hairTint, brows: `eyebrows_${preset.brows}.png`, browTint: preset.browTint, lashes: `eyelashes_${preset.lashes}.png`, out: `${id}_hair.webp`, type: 'image/webp', quality: 0.9 },
    { group: id, kind: 'cloth', palette: preset.palette, motif: preset.motif, emblem: preset.emblem, pleatFreq: preset.outfit.robe.pleatFreq, seed: CAST.indexOf(preset) * 1000 + 17,
      design: { tabard: !!preset.outfit.tabard, frontBand: !preset.outfit.tabard }, out: `${id}_cloth.jpg`, quality: 0.9 },
    { group: id, kind: 'lod', skin: `${id}_skin.jpg`, cloth: `${id}_cloth.jpg`, face: `${id}_face.jpg`, hair: `${id}_hair.webp`, hairFill: preset.hairTint, out: `${id}_lod.webp`, type: 'image/webp', quality: 0.86 },
  );
  manifest.presets.push({
    id, name: preset.name, title: preset.title, gender: preset.gender, age: preset.age, build: preset.build,
    glb: `${id}.glb`, tex: { skin: `tex/${id}_skin.jpg`, cloth: `tex/${id}_cloth.jpg`, face: `tex/${id}_face.jpg`, hair: `tex/${id}_hair.webp`, lod: `tex/${id}_lod.webp` },
    colors: { robe: preset.palette.robe, layer: preset.palette.layer, trim: preset.palette.trim, accent: preset.palette.accent, hair: preset.hairTint },
    ...ch.info, bytes: size,
  });
  console.log(`${id.padEnd(11)} ${(size / 1024).toFixed(0).padStart(5)} KB  lod0 ${ch.info.lods[0].verts}v/${ch.info.lods[0].tris}t ${JSON.stringify(ch.info.lods[0].parts)}  lod1 ${ch.info.lods[1].verts}v  lod2 ${ch.info.lods[2].verts}v  h=${ch.info.height}  ${Date.now() - t0} ms`);
}
manifest.bones = buildSkeleton(base.meta, base.arrays.positions).bones.map((b) => ({ name: b.name, parent: b.parent, part: b.part }));
// locomotion clips (see tools/char/mocap/extract.mjs) are shipped as they are
fs.copyFileSync(path.join(ROOT, 'tools', 'char', 'mocap', 'clips.json'), path.join(OUT, 'anims.json'));
manifest.anims = 'anims.json';
fs.copyFileSync(path.join(ROOT, 'tools', 'char', 'LICENSE.char.md'), path.join(OUT, 'LICENSE.md'));
manifest.license = 'LICENSE.md';
if (!only) {
  fs.writeFileSync(path.join(OUT, 'manifest.json'), JSON.stringify(manifest, null, 1));
  // the runtime needs the preset list synchronously (avatars.presets), so the manifest is also emitted as a module
  const gen = path.join(ROOT, 'src', 'char', 'avatar', 'manifest.gen.js');
  fs.mkdirSync(path.dirname(gen), { recursive: true });
  fs.writeFileSync(gen, `// GENERATED by tools/build-characters.mjs (npm run build:chars) - do not edit.\nexport default ${JSON.stringify(manifest)};\n`);
}
if (!args.includes('--no-tex')) {
  await bakeTextures(texJobs, TEX, { force: args.includes('--force-tex'), log: (m) => console.log(m), cacheFile: path.join(ROOT, 'node_modules', '.cache', 'magia-char-tex.json') });
}
void REGION;
