// Realistic first-person arms for game.arms (ArmModelProvider, see the header of src/char/Arms.js).
//
// The arms are CUT FROM THE PLAYER'S OWN BODY PRESET at load time: every skin / cloth triangle of the LOD0 meshes that
// is carried by the arm bones of one side (clavicle, upper arm, forearm, twist, hand, 15 finger bones) becomes one
// skinned mesh per arm (2 draw calls: skin + sleeve) with the preset's own textures and materials. Nothing extra is
// downloaded: the local player's avatar (dismemberment body) uses the same GLB and textures.
//
//   createArmProvider(game, presetId?) -> provider { id, presetId, load({ game }) -> Promise<{ left, right }> }
//   installArms(game, presetId?)       -> Promise<bool>   load the preset, then game.arms.setModelProvider(provider)
//
// ArmModel additions used by the game: model.bake() -> BakedMesh (CPU-skinned snapshot in world space, the whole
// arm without stump clipping; same shape as Avatar.bake(): parts = upperArm / forearm / hand ids of that side).
import * as THREE from 'three';
import { makeMaterial, makePieceMaterials, avatarUniforms } from './materials.js';

const FINGERS = ['Thumb', 'Index', 'Middle', 'Ring', 'Pinky'];
const KEYS = ['thumb', 'index', 'middle', 'ring', 'pinky'];
const SPREAD_GAIN = [1, 0.3, -0.4, -1];
const ARM_WEIGHT = 0.5;                       // a vertex belongs to the arm when the arm bones carry at least this much

const v3 = (a) => new THREE.Vector3(a[0], a[1], a[2]);
const clamp = (x, a, b) => (x < a ? a : x > b ? b : x);
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3();
function signedAngle(a, b, axis) { return Math.atan2(_c.crossVectors(a, b).dot(axis), a.dot(b)); }

/** Geometry of one arm: the arm-weighted triangles of the body's skin and cloth meshes, skin indices remapped. */
function cutArm(asset, ids, local, partBase) {
  const pos = [], nor = [], uv = [], si = [], sw = [], part = [], idx = [], groups = [];
  [asset.geo.skin, asset.geo.cloth].forEach((g, gi) => {
    const A = g.attributes, n = A.position.count, P = A.position.array, N = A.normal.array, U = A.uv.array;
    const SI = A.skinIndex.array, SW = A.skinWeight.array, PA = A._part ? A._part.array : null, I = g.index.array;
    const armW = new Float32Array(n);
    for (let v = 0; v < n; v++) {
      // (local index 0 = the clavicle: what it carries is the collar-bone region and stays with the body)
      let w = 0; for (let k = 0; k < 4; k++) if (local[SI[v * 4 + k]] >= 1) w += SW[v * 4 + k];
      // only vertices that belong to an arm part
      const p = PA ? PA[v] : partBase;
      armW[v] = p >= partBase && p <= partBase + 2 ? w : 0;
    }
    const map = new Int32Array(n).fill(-1), start = idx.length;
    const add = (v) => {
      if (map[v] >= 0) return map[v];
      const o = pos.length / 3; map[v] = o;
      pos.push(P[v * 3], P[v * 3 + 1], P[v * 3 + 2]); nor.push(N[v * 3], N[v * 3 + 1], N[v * 3 + 2]); uv.push(U[v * 2], U[v * 2 + 1]);
      // weights of bones outside the arm (spine) go to the clavicle, which follows the chest
      const bi = [0, 0, 0, 0], bw = [0, 0, 0, 0]; let m = 0, sum = 0;
      for (let k = 0; k < 4; k++) {
        const w = SW[v * 4 + k]; if (!(w > 0)) continue;
        const l = Math.max(0, local[SI[v * 4 + k]]);
        let j = 0; while (j < m && bi[j] !== l) j++;
        if (j === m) { bi[m] = l; m++; }
        bw[j] += w; sum += w;
      }
      for (let k = 0; k < 4; k++) { si.push(bi[k]); sw.push(sum > 0 ? bw[k] / sum : k === 0 ? 1 : 0); }
      const p = PA ? PA[v] : partBase;
      part.push(p >= partBase && p <= partBase + 2 ? p : partBase);
      return o;
    };
    for (let i = 0; i < I.length; i += 3) {
      const a = I[i], b = I[i + 1], c = I[i + 2];
      if (armW[a] < ARM_WEIGHT || armW[b] < ARM_WEIGHT || armW[c] < ARM_WEIGHT) continue;
      idx.push(add(a), add(b), add(c));
    }
    groups.push({ start, count: idx.length - start, materialIndex: gi });
  });
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  geo.setAttribute('normal', new THREE.Float32BufferAttribute(nor, 3));
  geo.setAttribute('uv', new THREE.Float32BufferAttribute(uv, 2));
  geo.setAttribute('skinIndex', new THREE.Uint16BufferAttribute(si, 4));
  geo.setAttribute('skinWeight', new THREE.Float32BufferAttribute(sw, 4));
  geo.setAttribute('_part', new THREE.Uint8BufferAttribute(part, 1));
  geo.setIndex(pos.length / 3 > 65535 ? new THREE.Uint32BufferAttribute(idx, 1) : new THREE.Uint16BufferAttribute(idx, 1));
  for (const gr of groups) geo.addGroup(gr.start, gr.count, gr.materialIndex);
  geo.boundingSphere = new THREE.Sphere(new THREE.Vector3(0, 1.2, 0), 2);
  geo.boundingBox = new THREE.Box3(new THREE.Vector3(-1.2, 0, -1.2), new THREE.Vector3(1.2, 2.2, 1.2));
  return { geo, groups };
}

/** One ArmModel (see Arms.js) of the preset `asset` for side 'left' | 'right'. */
function buildArm(asset, key, tier, a2c) {
  const S = asset.side[key], H = asset.head, names = asset.names, parent = asset.parent, nb = asset.nb;
  // the arm's bones: the clavicle and everything below it
  const ids = [], local = new Int16Array(nb).fill(-1);
  for (let i = 0; i < nb; i++) {
    let p = i; while (p >= 0 && p !== S.iShoulder) p = parent[p];
    if (p === S.iShoulder) { local[i] = ids.length; ids.push(i); }
  }
  const root = new THREE.Group(); root.name = `char-arm-${key}`;
  root.rotation.y = Math.PI;                       // model space faces +Z, the game's yaw 0 faces -Z
  const bones = ids.map((id) => { const b = new THREE.Bone(); b.name = names[id]; return b; });
  const inverses = [];
  ids.forEach((id, k) => {
    const pl = local[parent[id]], b = bones[k];
    if (k > 0 && pl >= 0) { const q = parent[id]; b.position.set(H[id * 3] - H[q * 3], H[id * 3 + 1] - H[q * 3 + 1], H[id * 3 + 2] - H[q * 3 + 2]); bones[pl].add(b); }
    else { b.position.set(H[id * 3], H[id * 3 + 1], H[id * 3 + 2]); root.add(b); }
    inverses.push(new THREE.Matrix4().makeTranslation(-H[id * 3], -H[id * 3 + 1], -H[id * 3 + 2]));
  });
  const partBase = key === 'left' ? 5 : 8;        // PARTS: upperArmL 5, forearmL 6, handL 7, upperArmR 8, ...
  const { geo, groups } = cutArm(asset, ids, local, partBase);
  const uniforms = avatarUniforms();
  const materials = [makeMaterial('skin', asset.tex, tier, uniforms, a2c), makeMaterial('cloth', asset.tex, tier, uniforms, a2c)];
  const skeleton = new THREE.Skeleton(bones, inverses);
  const mesh = new THREE.SkinnedMesh(geo, materials);
  mesh.name = `char-arm-mesh-${key}`; mesh.frustumCulled = false;
  root.add(mesh);
  mesh.bind(skeleton, new THREE.Matrix4());
  root.updateMatrixWorld(true);

  const B = (n) => bones[local[asset.idx[n]]];
  const P = key === 'left' ? 'Left' : 'Right';
  const fingers = {};
  FINGERS.forEach((f, i) => { fingers[KEYS[i]] = [1, 2, 3].map((k) => B(`${P}Hand${f}${k}`)); });
  // bone-local axes (rest rotations are identity, so bone space = model space)
  const dorsal = v3(S.dorsal), fd = v3(S.fd), across = v3(S.across);
  const dirOf = (bi) => new THREE.Vector3(asset.dir[bi * 3], asset.dir[bi * 3 + 1], asset.dir[bi * 3 + 2]);
  const headOf = (bi) => new THREE.Vector3(H[bi * 3], H[bi * 3 + 1], H[bi * 3 + 2]);
  const perp = (v, d) => v.addScaledVector(d, -v.dot(d)).normalize();
  const spreadAxis = new THREE.Vector3().crossVectors(fd, across).normalize();           // + angle: toward the thumb side
  const curl = [], spread = [], base = new Float32Array(20);
  for (let k = 0; k < 4; k++) {
    const J = S.fingers[k + 1].joints, d = J.map((j) => dirOf(j.bone)), ax = J.map((j) => v3(j.axis));
    curl.push(ax); spread.push(spreadAxis.clone());
    // finger angles already present in the bind pose (the MakeHuman hand is slightly curled and fanned)
    const o = 4 + k * 4;
    base[o] = clamp(Math.asin(clamp(-d[0].dot(dorsal), -1, 1)), -0.3, 0.6);
    base[o + 1] = clamp(signedAngle(d[0], d[1], ax[1]), -0.2, 0.8);
    base[o + 2] = clamp(signedAngle(d[1], d[2], ax[2]), -0.2, 0.8);
    _a.copy(d[0]).addScaledVector(dorsal, -d[0].dot(dorsal)).normalize();
    base[o + 3] = clamp(signedAngle(fd, _a, spreadAxis) / SPREAD_GAIN[k], -0.25, 0.5);
  }
  const T = S.fingers[0].joints.map((j) => j.bone), dT = T.map(dirOf);
  const indexBase = headOf(S.fingers[1].joints[0].bone), ringBase = headOf(S.fingers[3].joints[0].bone);
  const palm = ringBase.clone().addScaledVector(dorsal, -0.3 * ringBase.distanceTo(indexBase));
  const thumbCurl = [1, 2].map((j) => new THREE.Vector3().crossVectors(dT[j], perp(palm.clone().sub(headOf(T[j])), dT[j])).normalize());
  const axes = {
    thumbOpposition: new THREE.Vector3().crossVectors(dT[0], perp(dorsal.clone().negate(), dT[0])).normalize(),
    thumbAdduction: new THREE.Vector3().crossVectors(dT[0], perp(indexBase.clone().sub(headOf(T[0])), dT[0])).normalize(),
    thumbCurl, curl, spread, spreadGain: SPREAD_GAIN.slice(),
  };
  // thumb of the bind pose in pose-table terms [opposition, adduction, mcp, ip] (tuned by eye against POSES)
  base[0] = 0.05; base[1] = -0.12; base[2] = 0.05; base[3] = 0.1;

  const wrist = v3(S.wrist);
  const grip = new THREE.Matrix4().compose(
    new THREE.Vector3(wrist.x + S.gripOff[0], wrist.y + S.gripOff[1], wrist.z + S.gripOff[2]),
    new THREE.Quaternion(S.qGrip[0], S.qGrip[1], S.qGrip[2], S.qGrip[3]), new THREE.Vector3(1, 1, 1));

  // ---- CPU bake (dismemberment of the local player's arm)
  const n = geo.attributes.position.count;
  const baked = {
    positions: new Float32Array(n * 3), normals: new Float32Array(n * 3), uvs: geo.attributes.uv.array,
    indices: Uint32Array.from(geo.index.array), parts: geo.attributes._part.array,
    groups: groups.map((g) => ({ start: g.start, count: g.count, materialIndex: g.materialIndex })), materials: [],
  };
  const bake = () => {
    asset.pieceMaterials = asset.pieceMaterials || {};
    if (!asset.pieceMaterials.lod0) asset.pieceMaterials.lod0 = makePieceMaterials(asset, true);
    baked.materials = [asset.pieceMaterials.lod0[0], asset.pieceMaterials.lod0[1]];
    for (const b of bones) b.updateWorldMatrix(true, false);
    skeleton.update();
    const M = skeleton.boneMatrices, src = geo.attributes.position.array, srcN = geo.attributes.normal.array;
    const SI = geo.attributes.skinIndex.array, SW = geo.attributes.skinWeight.array, Pp = baked.positions, Nn = baked.normals;
    for (let v = 0; v < n; v++) {
      const a = v * 3, x = src[a], y = src[a + 1], z = src[a + 2], nx = srcN[a], ny = srcN[a + 1], nz = srcN[a + 2];
      let px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0;
      for (let k = 0; k < 4; k++) {
        const w = SW[v * 4 + k]; if (w === 0) continue;
        const o = SI[v * 4 + k] * 16;
        px += w * (M[o] * x + M[o + 4] * y + M[o + 8] * z + M[o + 12]);
        py += w * (M[o + 1] * x + M[o + 5] * y + M[o + 9] * z + M[o + 13]);
        pz += w * (M[o + 2] * x + M[o + 6] * y + M[o + 10] * z + M[o + 14]);
        qx += w * (M[o] * nx + M[o + 4] * ny + M[o + 8] * nz);
        qy += w * (M[o + 1] * nx + M[o + 5] * ny + M[o + 9] * nz);
        qz += w * (M[o + 2] * nx + M[o + 6] * ny + M[o + 10] * nz);
      }
      const l = 1 / (Math.hypot(qx, qy, qz) || 1);
      Pp[a] = px; Pp[a + 1] = py; Pp[a + 2] = pz; Nn[a] = qx * l; Nn[a + 1] = qy * l; Nn[a + 2] = qz * l;
    }
    return baked;
  };

  // stump radii from the body part capsules (sleeve included)
  const seg = asset.partSeg, rad = (p) => seg[p * 8 + 7];
  return {
    root, meshes: [mesh], scale: 1, source: 'glb', preset: asset.id,
    bones: { wrist: B(`${P}Hand`), forearm: B(`${P}ForeArm`), upperArm: B(`${P}Arm`), shoulder: B(`${P}Shoulder`), twist: [{ bone: B(`${P}ForeArmTwist`), weight: 0.6 }] },
    fingers, axes, poseBase: base,
    rest: { dorsal },
    grip,
    capRadius: (part) => (part === 'upperArm' ? rad(partBase) * 0.9 : part === 'forearm' ? rad(partBase + 1) * 0.85 : rad(partBase + 2) * 0.6),
    setSkinTone() {}, setAccent() {},
    bake,
    triangles: geo.index.count / 3, vertices: n,
    dispose() { geo.dispose(); for (const m of materials) m.dispose(); skeleton.dispose(); if (asset._armRefs) asset._armRefs--; },
  };
}

/** ArmModelProvider for one body preset (default: game.settings.avatar or the apprentice). */
export function createArmProvider(game, presetId) {
  const avatars = game.avatars;
  const preset = avatars._preset(presetId ?? game.settings?.avatar);
  return {
    id: `magia-char-arms:${preset.id}`, presetId: preset.id,
    async load() {
      const asset = avatars._asset(preset);
      asset._armRefs = (asset._armRefs || 0) + 2;             // keeps the preset loaded while the arms use it
      await asset.promise;
      if (asset.state !== 'ready') throw new Error(`arms: preset ${preset.id} is not available`);
      await asset.requestLod0();
      if (asset.lod0State !== 'ready') throw new Error(`arms: textures of ${preset.id} are not available`);
      return { left: buildArm(asset, 'left', avatars.tier, avatars.a2c), right: buildArm(asset, 'right', avatars.tier, avatars.a2c) };
    },
  };
}

/**
 * Give game.arms the realistic arms of a body preset. The built-in generic arms stay in use until the preset is
 * loaded (and for good when it cannot be loaded). Resolves to true when the realistic arms are in use.
 */
export async function installArms(game, presetId) {
  const arms = game.arms, avatars = game.avatars;
  if (!arms || typeof arms.setModelProvider !== 'function' || !avatars?._preset) return false;
  try {
    const preset = avatars._preset(presetId ?? game.settings?.avatar);
    const asset = avatars._asset(preset);
    await asset.promise;
    if (asset.state !== 'ready') return false;
    await asset.requestLod0();
    if (asset.lod0State !== 'ready') return false;
    return (await arms.setModelProvider(createArmProvider(game, preset.id))) === true;
  } catch (e) {
    console.warn('[avatars] realistic arms not installed', e);
    return false;
  }
}
