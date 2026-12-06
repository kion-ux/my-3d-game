// Avatar assets: lazy loading and caching of the files written by tools/build-characters.mjs (public/models/char/).
// One CharAsset per preset holds the shared GPU resources (geometries of the three LODs, textures) and the rig data
// every Avatar instance of that preset needs (bone tables, hand frames, body-part segments, retargeted clips).
// A preset loads only its own files: <id>.glb + the LOD atlas first; the four LOD0 textures when an avatar of
// that preset first comes close.
import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';
import MANIFEST from './manifest.gen.js';
import { qarc, qmul, qmulInvA, qrot, qnorm, qframe } from './qmath.js';

export const BASE = `${import.meta.env.BASE_URL}models/char/`;
export { MANIFEST };
export const PARTS = MANIFEST.parts;
export const MORPHS = MANIFEST.morphs;

/** Limb chains for dismemberment: index -> part ids (proximal to distal). */
export const CHAINS = [[5, 6, 7], [8, 9, 10], [11, 12, 13], [14, 15, 16], [1, 0]];
export const CHAIN_OF_PART = new Int8Array(17).fill(-1);
CHAINS.forEach((c, i) => { for (const p of c) CHAIN_OF_PART[p] = i; });

const FINGERS = ['Thumb', 'Index', 'Middle', 'Ring', 'Pinky'];
const CLIP_PARENT = {
  Hips: null, LeftUpLeg: 'Hips', LeftLeg: 'LeftUpLeg', LeftFoot: 'LeftLeg', RightUpLeg: 'Hips', RightLeg: 'RightUpLeg', RightFoot: 'RightLeg',
  Spine: 'Hips', Spine1: 'Spine', Spine2: 'Spine1', Neck: 'Spine2', Head: 'Neck',
  LeftShoulder: 'Spine2', LeftArm: 'LeftShoulder', LeftForeArm: 'LeftArm', LeftHand: 'LeftForeArm',
  RightShoulder: 'Spine2', RightArm: 'RightShoulder', RightForeArm: 'RightArm', RightHand: 'RightForeArm',
};

let _gltfLoader = null, _bitmapOK = typeof createImageBitmap === 'function';
const _texCache = new Map();        // url -> Promise<Texture>
let _animsPromise = null;

function loadTexture(url, { alpha = false, srgb = true, maxSize = 0, aniso = 1 } = {}) {
  const key = `${url}|${maxSize}`;
  let p = _texCache.get(key);
  if (p) return p;
  const finish = (tex) => {
    tex.flipY = false;
    tex.colorSpace = srgb ? THREE.SRGBColorSpace : THREE.NoColorSpace;
    tex.wrapS = tex.wrapT = THREE.ClampToEdgeWrapping;
    tex.minFilter = THREE.LinearMipmapLinearFilter; tex.magFilter = THREE.LinearFilter;
    tex.generateMipmaps = true; tex.anisotropy = aniso;
    tex.premultiplyAlpha = false;                 // alpha textures are premultiplied at decode time (see below)
    tex.needsUpdate = true;
    return tex;
  };
  if (_bitmapOK) {
    p = fetch(url).then((r) => { if (!r.ok) throw new Error(`${url}: HTTP ${r.status}`); return r.blob(); })
      .then((blob) => {
        // textures with alpha are decoded PREMULTIPLIED: bilinear / mip filtering then never bleeds the (black)
        // colour of fully transparent texels into hair edges; the shader divides by alpha again
        const o = { imageOrientation: 'none', premultiplyAlpha: alpha ? 'premultiply' : 'none', colorSpaceConversion: 'none' };
        if (maxSize) { o.resizeWidth = maxSize; o.resizeHeight = maxSize; o.resizeQuality = 'medium'; }
        return createImageBitmap(blob, o);
      })
      .then((bmp) => finish(new THREE.Texture(bmp)));
  } else {
    p = new Promise((res, rej) => new THREE.TextureLoader().load(url, (t) => { finish(t); t.premultiplyAlpha = alpha; res(t); }, undefined, rej));
  }
  p = p.catch((e) => { if (_texCache.get(key) === p) _texCache.delete(key); throw e; });   // a failed load is retried next time
  _texCache.set(key, p);
  return p;
}

// ---- GPU upload pacing: freshly decoded LOD0 textures (4-5 x 1024², mipmapped) are uploaded one per frame by
// Avatars.update (pumpTextureUploads) before the preset's lod0State turns 'ready', instead of all in the first frame
// that draws them. With no pump running (headless test stepping, hidden tab) the job resolves at once / after a timeout.
const _uploads = [];                // { asset, list: Texture[], i, done }
let _lastPump = 0;                  // performance.now() of the last pump (0 = never)

function queueUploads(asset, list) {
  if (!list.length || !_lastPump || performance.now() - _lastPump > 1000) return Promise.resolve();
  return new Promise((res) => {
    let timer = 0;
    const job = { asset, list, i: 0, done: null };
    job.done = () => {
      if (timer) clearTimeout(timer);
      const k = _uploads.indexOf(job); if (k >= 0) _uploads.splice(k, 1);
      res();
    };
    timer = setTimeout(job.done, 1500);           // the frame loop stalled: let the first draw upload them (old path)
    _uploads.push(job);
  });
}

/** Upload at most one queued avatar texture to the GPU (called once per frame by Avatars.update). */
export function pumpTextureUploads(renderer) {
  _lastPump = performance.now();
  const job = _uploads[0];
  if (!job) return;
  const tex = job.list[job.i++];
  if (tex && job.asset.state !== 'disposed') { try { renderer?.initTexture?.(tex); } catch (e) { /* uploaded at first draw instead */ } }
  if (job.i >= job.list.length) job.done();
}

function b64ToInt16(s) {
  const bin = atob(s), n = bin.length, u8 = new Uint8Array(n);
  for (let i = 0; i < n; i++) u8[i] = bin.charCodeAt(i);
  return new Int16Array(u8.buffer);
}

/** Locomotion clips (anims.json): decoded once, retargeted per asset in CharAsset._retarget. */
function loadAnims() {
  if (!_animsPromise) {
    _animsPromise = fetch(`${BASE}${MANIFEST.anims || 'anims.json'}`).then((r) => { if (!r.ok) throw new Error(`anims: HTTP ${r.status}`); return r.json(); })
      .then((j) => {
        const out = {};
        for (const [name, c] of Object.entries(j.clips)) out[name] = { ...c, rot: b64ToInt16(c.rot), hips: b64ToInt16(c.hips) };
        return out;
      })
      .catch((e) => { console.warn('[avatars] locomotion clips unavailable, using procedural gait', e); return null; });
  }
  return _animsPromise;
}

export class CharAsset {
  constructor(info, tier) {
    this.id = info.id; this.info = info; this.tier = tier;
    this.state = 'loading'; this.refs = 0;
    this.geo = null; this.tex = { lod: null, skin: null, cloth: null, face: null, hair: null, clothN: null };
    this.lod0State = 'none';                     // LOD0 textures: none | loading | ready | error
    this.pieceMaterials = null;                  // plain (unskinned) materials for baked pieces, per LOD kind
    this.promise = this._load();
  }

  async _load() {
    try {
      if (!_gltfLoader) _gltfLoader = new GLTFLoader();
      const low = this.tier === 'low';
      const [gltf, lodTex, clips] = await Promise.all([
        _gltfLoader.loadAsync(BASE + this.info.glb),
        loadTexture(BASE + this.info.tex.lod, { alpha: true, maxSize: low ? 512 : 0, aniso: low ? 1 : 2 }),
        loadAnims(),
      ]);
      this.tex.lod = lodTex;
      this._parse(gltf);
      this.clips = clips ? this._retarget(clips) : null;
      this.state = 'ready';
    } catch (e) {
      this.state = 'error'; this.error = e; this.failedAt = performance.now();   // Avatars._asset retries after a cooldown
      console.warn(`[avatars] preset ${this.id} failed to load`, e);
    }
    return this;
  }

  /** Start loading the LOD0 textures (skin, cloth, face atlas, hair atlas [+ cloth normal map on 'high']); resolves when done. */
  requestLod0() {
    // a failed LOD0 load is retried after a 5 s cooldown (network blip)
    const retry = this.lod0State === 'error' && performance.now() - (this.lod0FailedAt || 0) > 5000;
    if (this.lod0State !== 'none' && !retry) return this.lod0Promise || Promise.resolve(this);
    this.lod0State = 'loading';
    const t = this.info.tex, low = this.tier === 'low', high = this.tier === 'high';
    const o = { maxSize: low ? 512 : 0, aniso: high ? 4 : low ? 1 : 2 };
    const jobs = [loadTexture(BASE + t.skin, o), loadTexture(BASE + t.cloth, o), loadTexture(BASE + t.face, o), loadTexture(BASE + t.hair, { ...o, alpha: true })];
    if (high && MANIFEST.shared?.clothNormal) jobs.push(loadTexture(BASE + MANIFEST.shared.clothNormal, { srgb: false, aniso: 4 }));
    this.lod0Promise = Promise.all(jobs).then((texs) => queueUploads(this, texs.filter(Boolean)).then(() => texs)).then(([skin, cloth, face, hair, clothN]) => {
      Object.assign(this.tex, { skin, cloth, face, hair, clothN: clothN || null });
      this.lod0State = 'ready';
      return this;
    }).catch((e) => { this.lod0State = 'error'; this.lod0FailedAt = performance.now(); console.warn(`[avatars] LOD0 textures of ${this.id} failed`, e); return this; });
    return this.lod0Promise;
  }

  _parse(gltf) {
    const scene = gltf.scene, geo = {};
    for (const [key, node] of [['skin', 'lod0_skin'], ['cloth', 'lod0_cloth'], ['face', 'lod0_face'], ['hair', 'lod0_hair'], ['lod1', 'lod1'], ['lod2', 'lod2']]) {
      const m = scene.getObjectByName(node);
      if (!m || !m.geometry) throw new Error(`${this.id}: mesh ${node} missing`);
      const g = m.geometry;
      g.morphTargetsRelative = true;
      g.boundingSphere = new THREE.Sphere(new THREE.Vector3(0, 0.9, 0), 2.2);     // avatars are culled by Avatars.update
      geo[key] = g;
      geo[key].userData.morphDict = m.morphTargetDictionary || null;
      if (!this._skeleton) this._skeleton = m.skeleton;
    }
    this.geo = geo;
    const sk = this._skeleton, nb = sk.bones.length;
    this.nb = nb;
    this.boneInverses = sk.boneInverses;
    this.names = sk.bones.map((b) => b.name);
    this.idx = {}; this.names.forEach((n, i) => { this.idx[n] = i; });
    this.parent = new Int8Array(nb); this.part = new Uint8Array(nb);
    this.head = new Float32Array(nb * 3); this.tail = new Float32Array(nb * 3); this.offset = new Float32Array(nb * 3);
    const v = new THREE.Vector3();
    scene.updateMatrixWorld(true);
    sk.bones.forEach((b, i) => {
      this.parent[i] = b.parent && b.parent.isBone ? this.idx[b.parent.name] : -1;
      v.setFromMatrixPosition(b.matrixWorld); v.toArray(this.head, i * 3);
      const t = b.userData.tail || [v.x, v.y + 0.05, v.z];
      this.tail.set(t, i * 3); this.part[i] = b.userData.part ?? 0;
    });
    for (let i = 0; i < nb; i++) {
      const p = this.parent[i];
      for (let k = 0; k < 3; k++) this.offset[i * 3 + k] = this.head[i * 3 + k] - (p < 0 ? 0 : this.head[p * 3 + k]);
    }
    this._skeleton = null;
    this._buildFrames();
    this._buildParts();
    try { this._fixMouth(); } catch (e) { console.warn(`[avatars] ${this.id}: mouth fix skipped`, e); }
  }

  /**
   * Mouth interior, once per asset (bind space, before the first upload):
   *  - the tongue follows the jaw in the open-mouth expressions (the source tongue does not move with the
   *    'mouth-open' unit, so it ended up as a pink slab in front of the upper teeth): its morph deltas are the rigid
   *    motion (rotation in the sagittal plane + translation) fitted to the lower teeth of the same morph;
   *  - per-vertex mouth occlusion `_mouth` (0 = open air .. 1 = black) for the face (teeth deeper in the mouth are
   *    darker, the tongue more) and for the skin's mouth cavity (UV island of the base mesh + behind the incisors).
   */
  _fixMouth() {
    const face = this.geo.face, skin = this.geo.skin;
    const fa = face.attributes, uv = fa.uv.array, pos = fa.position.array, si = fa.skinIndex.array, sw = fa.skinWeight.array;
    const n = fa.position.count, jaw = this.idx.Jaw;
    const kind = new Uint8Array(n);                     // 0 eye, 1 upper teeth, 2 lower teeth, 3 tongue
    let zF = -Infinity, yLo = Infinity, yHi = -Infinity;
    for (let v = 0; v < n; v++) {
      const u = uv[v * 2];
      if (u < 0.5) continue;
      if (u >= 0.75) { kind[v] = 3; continue; }
      let b = 0; for (let k = 1; k < 4; k++) if (sw[v * 4 + k] > sw[v * 4 + b]) b = k;
      kind[v] = si[v * 4 + b] === jaw ? 2 : 1;
      zF = Math.max(zF, pos[v * 3 + 2]); yLo = Math.min(yLo, pos[v * 3 + 1]); yHi = Math.max(yHi, pos[v * 3 + 1]);
    }
    if (!(zF > -Infinity)) return;
    // ---- tongue rides on the jaw opening of each morph
    const mt = face.morphAttributes.position || [];
    const seen = new Set();
    for (let m = 0; m < mt.length; m++) {
      let attr = mt[m];
      if (seen.has(attr.array)) { attr = mt[m] = attr.clone(); }       // never write through an array shared by two targets
      seen.add(attr.array);
      const d = attr.array;
      // centroids of the lower teeth before / after (sagittal plane y,z) + mean x shift
      let cnt = 0, py = 0, pz = 0, qy = 0, qz = 0, dx = 0, mag = 0;
      for (let v = 0; v < n; v++) {
        if (kind[v] !== 2) continue;
        cnt++; py += pos[v * 3 + 1]; pz += pos[v * 3 + 2];
        qy += pos[v * 3 + 1] + d[v * 3 + 1]; qz += pos[v * 3 + 2] + d[v * 3 + 2]; dx += d[v * 3];
        mag += Math.hypot(d[v * 3], d[v * 3 + 1], d[v * 3 + 2]);
      }
      if (!cnt || mag / cnt < 5e-4) continue;
      py /= cnt; pz /= cnt; qy /= cnt; qz /= cnt; dx /= cnt;
      let sc = 0, cc = 0;                                // best rotation angle (2D Procrustes)
      for (let v = 0; v < n; v++) {
        if (kind[v] !== 2) continue;
        const ay = pos[v * 3 + 1] - py, az = pos[v * 3 + 2] - pz;
        const by = pos[v * 3 + 1] + d[v * 3 + 1] - qy, bz = pos[v * 3 + 2] + d[v * 3 + 2] - qz;
        cc += ay * by + az * bz; sc += ay * bz - az * by;
      }
      const th = Math.atan2(sc, cc), c = Math.cos(th), s = Math.sin(th);
      const drop = (qy - py) * 0.22;                     // and it settles a little lower in the open mouth
      for (let v = 0; v < n; v++) {
        if (kind[v] !== 3) continue;
        const ay = pos[v * 3 + 1] - py, az = pos[v * 3 + 2] - pz;
        d[v * 3] = dx;
        d[v * 3 + 1] = qy + drop + c * ay - s * az - pos[v * 3 + 1];
        d[v * 3 + 2] = qz + s * ay + c * az - pos[v * 3 + 2];
      }
      attr.needsUpdate = true;
    }
    // ---- occlusion: face (teeth / tongue)
    const occ = new Float32Array(n);
    const sat = (x) => (x < 0 ? 0 : x > 1 ? 1 : x);
    for (let v = 0; v < n; v++) {
      const z = pos[v * 3 + 2];
      if (kind[v] === 1 || kind[v] === 2) occ[v] = 0.05 + 0.62 * sat((zF - 0.003 - z) / 0.022);
      else if (kind[v] === 3) occ[v] = 0.64 + 0.3 * sat((zF - 0.012 - z) / 0.05);
    }
    face.setAttribute('_mouth', new THREE.BufferAttribute(occ, 1));
    // ---- occlusion: the skin's mouth cavity (MakeHuman UV island of the mouth bag, behind the front teeth)
    const sa = skin.attributes, sp = sa.position.array, su = sa.uv.array, ns = sa.position.count;
    const socc = new Float32Array(ns);
    const yMid = (yLo + yHi) * 0.5, yHalf = (yHi - yLo) * 0.5 + 0.035;
    for (let v = 0; v < ns; v++) {
      const u = su[v * 2], w = su[v * 2 + 1];
      if (u < 0.735 || u > 0.95 || w < 0.835) continue;
      const x = sp[v * 3], y = sp[v * 3 + 1], z = sp[v * 3 + 2];
      if (Math.abs(x) > 0.065 || Math.abs(y - yMid) > yHalf || z > zF + 0.012) continue;
      socc[v] = 0.42 + 0.5 * sat((zF + 0.004 - z) / 0.035);
    }
    skin.setAttribute('_mouth', new THREE.BufferAttribute(socc, 1));
    this.mouth = { zF, yLo, yHi };
  }

  /** Bind-pose position of bone `name` head (array view). */
  h(name, out = []) { const i = this.idx[name] * 3; out[0] = this.head[i]; out[1] = this.head[i + 1]; out[2] = this.head[i + 2]; return out; }

  /** Anatomical frames of hands / limbs in bind (model) space, used by IK, finger poses and attach points. */
  _buildFrames() {
    const I = this.idx, H = this.head, T = this.tail;
    const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
    const nrm = (a) => { const l = Math.hypot(a[0], a[1], a[2]) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
    const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
    const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const hd = (n) => { const i = I[n] * 3; return [H[i], H[i + 1], H[i + 2]]; };
    const tl = (n) => { const i = I[n] * 3; return [T[i], T[i + 1], T[i + 2]]; };
    this.dir = new Float32Array(this.nb * 3);                 // unit bone directions (head -> tail)
    for (let i = 0; i < this.nb; i++) { const d = nrm([T[i * 3] - H[i * 3], T[i * 3 + 1] - H[i * 3 + 1], T[i * 3 + 2] - H[i * 3 + 2]]); this.dir.set(d, i * 3); }
    this.side = {};
    for (const [key, S, sgn] of [['left', 'Left', 1], ['right', 'Right', -1]]) {
      const wrist = hd(`${S}Hand`), fd = nrm(sub(hd(`${S}HandMiddle1`), wrist));
      const across = nrm(sub(hd(`${S}HandIndex1`), hd(`${S}HandPinky1`)));          // toward the thumb side
      let dorsal = nrm(cross(fd, across));
      if (dorsal[1] < 0) dorsal = dorsal.map((x) => -x);                             // back of the hand faces up in the A-pose
      const palmLen = Math.hypot(...sub(hd(`${S}HandMiddle1`), wrist));
      const arm = hd(`${S}Arm`), fore = hd(`${S}ForeArm`);
      const dArm = nrm(sub(fore, arm)), dFore = nrm(sub(wrist, fore));
      const up = hd(`${S}UpLeg`), knee = hd(`${S}Leg`), ankle = hd(`${S}Foot`);
      const dThigh = nrm(sub(knee, up)), dShin = nrm(sub(ankle, knee));
      // finger joints: flexion axis (positive angle curls toward the palm) and spread axis, in bind space
      const fingers = [];
      const palmCenter = [0, 1, 2].map((k) => wrist[k] + fd[k] * palmLen * 0.62 - dorsal[k] * 0.02);
      FINGERS.forEach((f, fi) => {
        const joints = [];
        for (let k = 1; k <= 3; k++) {
          const bi = I[`${S}Hand${f}${k}`];
          const d = [this.dir[bi * 3], this.dir[bi * 3 + 1], this.dir[bi * 3 + 2]];
          let toward;
          if (fi === 0) { // thumb: curls toward the palm centre / index base
            const tip = tl(`${S}HandThumb3`), to = nrm(sub(palmCenter, tip));
            toward = nrm([to[0] - dorsal[0] * 0.35, to[1] - dorsal[1] * 0.35, to[2] - dorsal[2] * 0.35]);
          } else toward = dorsal.map((x) => -x);
          const axis = nrm(cross(d, toward));
          joints.push({ bone: bi, axis });
        }
        fingers.push({ joints, spread: dorsal.map((x) => x * sgn) });
      });
      const qBind = [0, 0, 0, 1]; qframe(qBind, 0, fd[0], fd[1], fd[2], dorsal[0], dorsal[1], dorsal[2]);
      // closed-hand grip frame (WebXR grip-space convention): +X out of the back of the RIGHT hand (-X left),
      // +Y toward the wrist, -Z along a held handle toward the thumb
      const gx = dorsal.map((x) => x * -sgn), gy = fd.map((x) => -x);
      const qGrip = [0, 0, 0, 1]; qframe(qGrip, 0, gx[0], gx[1], gx[2], gy[0], gy[1], gy[2]);
      this.side[key] = {
        sgn, wrist, fd, dorsal, across, palmLen, qBind, qGrip,
        gripOff: [0, 1, 2].map((k) => fd[k] * palmLen * 0.82 - dorsal[k] * 0.03),      // wrist -> grip origin (closed hand)
        palmOff: [0, 1, 2].map((k) => fd[k] * palmLen * 0.66 - dorsal[k] * 0.012),     // wrist -> palm centre (open hand)
        iShoulder: I[`${S}Shoulder`], iArm: I[`${S}Arm`], iFore: I[`${S}ForeArm`], iTwist: I[`${S}ForeArmTwist`], iHand: I[`${S}Hand`],
        iUpLeg: I[`${S}UpLeg`], iLeg: I[`${S}Leg`], iFoot: I[`${S}Foot`], iToe: I[`${S}ToeBase`],
        lArm: Math.hypot(...sub(fore, arm)), lFore: Math.hypot(...sub(wrist, fore)),
        lThigh: Math.hypot(...sub(knee, up)), lShin: Math.hypot(...sub(ankle, knee)),
        dArm, dFore, dThigh, dShin,
        nArm: nrm(cross(dArm, [0, 0, 1])),            // elbow hinge axis in the bind pose (the forearm flexes forward)
        nLeg: nrm(cross(dThigh, [0, 0, -1])),         // knee hinge axis (the shin flexes backward)
        fingers,
      };
    }
    this.hipHeight = H[I.Hips * 3 + 1];
    this.eyeMid = [0, 1, 2].map((k) => (H[I.LeftEye * 3 + k] + H[I.RightEye * 3 + k]) / 2);
    this.heightM = this.info.height;
    void dot;
  }

  /** Body-part capsules: [bone, ax, ay, az, bx, by, bz, radius] with a/b relative to the bone head (bind space). */
  _buildParts() {
    const I = this.idx, H = this.head, T = this.tail, seg = new Float32Array(17 * 8);
    const rel = (bone, p) => [p[0] - H[I[bone] * 3], p[1] - H[I[bone] * 3 + 1], p[2] - H[I[bone] * 3 + 2]];
    const hd = (n) => [H[I[n] * 3], H[I[n] * 3 + 1], H[I[n] * 3 + 2]];
    const tl = (n) => [T[I[n] * 3], T[I[n] * 3 + 1], T[I[n] * 3 + 2]];
    const k = this.info.height / 1.72;
    const R = this.info.partRadius || null;
    const DEF = [0.105, 0.062, 0.15, 0.135, 0.15, 0.052, 0.042, 0.045, 0.052, 0.042, 0.045, 0.085, 0.058, 0.05, 0.085, 0.058, 0.05];
    const set = (part, bone, a, b) => { const o = part * 8; seg[o] = I[bone]; seg.set(rel(bone, a), o + 1); seg.set(rel(bone, b), o + 4); seg[o + 7] = R ? R[part] : DEF[part] * k; };
    const mid = (a, b) => [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2];
    const headC = hd('Head'), headTop = [headC[0], this.info.height - 0.09 * k, headC[2] + 0.02];
    set(0, 'Head', [headC[0], headC[1] + 0.07 * k, headC[2] + 0.02], headTop);
    set(1, 'Neck', hd('Neck'), hd('Head'));
    set(2, 'Spine1', hd('Spine1'), hd('Neck'));
    set(3, 'Spine', hd('Spine'), hd('Spine1'));
    set(4, 'Hips', hd('Spine'), mid(hd('LeftUpLeg'), hd('RightUpLeg')));
    for (const [S, o] of [['Left', 5], ['Right', 8]]) {
      set(o, `${S}Arm`, hd(`${S}Arm`), hd(`${S}ForeArm`));
      set(o + 1, `${S}ForeArm`, hd(`${S}ForeArm`), hd(`${S}Hand`));
      set(o + 2, `${S}Hand`, hd(`${S}Hand`), tl(`${S}HandMiddle3`));
    }
    for (const [S, o] of [['Left', 11], ['Right', 14]]) {
      set(o, `${S}UpLeg`, hd(`${S}UpLeg`), hd(`${S}Leg`));
      set(o + 1, `${S}Leg`, hd(`${S}Leg`), hd(`${S}Foot`));
      set(o + 2, `${S}Foot`, hd(`${S}Foot`), tl(`${S}ToeBase`));
    }
    this.partSeg = seg;
  }

  /**
   * Retarget the locomotion clips to this skeleton: per clip, LOCAL bone rotations per frame for the clip's bones
   * (+ the two toe bones, bent so the toes stay on the ground) and the hip offset per frame (model space, metres).
   * The clips store WORLD rotation deltas relative to a reference pose: W = rot(t) * bias * arc(bindDir -> refDir).
   */
  _retarget(clips) {
    const out = {}, I = this.idx, L = this.hipHeight;
    const rest = new Float32Array(4), arc = new Float32Array(4), W = new Float32Array(24 * 4), P = new Float32Array(24 * 3), v = new Float32Array(3), q = new Float32Array(4);
    for (const [name, c] of Object.entries(clips)) {
      const nbc = c.bones.length, ch = nbc + 2, F = c.frames;
      const bones = new Int16Array(ch), par = new Int8Array(ch), restQ = new Float32Array(nbc * 4);
      c.bones.forEach((bn, b) => {
        bones[b] = I[bn]; par[b] = CLIP_PARENT[bn] ? c.bones.indexOf(CLIP_PARENT[bn]) : -1;
        const bi = I[bn] * 3, d = c.dir[bn];
        if (d) qarc(arc, 0, this.dir[bi], this.dir[bi + 1], this.dir[bi + 2], d[0], d[1], d[2]); else { arc[0] = arc[1] = arc[2] = 0; arc[3] = 1; }
        const bias = c.bias[bn];
        if (bias) { rest.set(bias); qmul(restQ, b * 4, rest, 0, arc, 0); } else restQ.set(arc, b * 4);
      });
      bones[nbc] = I.LeftToeBase; par[nbc] = c.bones.indexOf('LeftFoot');
      bones[nbc + 1] = I.RightToeBase; par[nbc + 1] = c.bones.indexOf('RightFoot');
      const loc = new Float32Array(F * ch * 4), hip = new Float32Array(F * 3);
      const iHips = c.bones.indexOf('Hips');
      let minAnkle = Infinity;
      const footL = c.bones.indexOf('LeftFoot'), footR = c.bones.indexOf('RightFoot');
      const toeLen = [0, 0].map((_, s) => { const t = bones[nbc + s] * 3; return Math.hypot(this.tail[t] - this.head[t], this.tail[t + 1] - this.head[t + 1], this.tail[t + 2] - this.head[t + 2]); });
      const toeTailY = [0, 1].map((s) => this.tail[bones[nbc + s] * 3 + 1]);
      for (let pass = 0; pass < 2; pass++) {
        const ground = pass ? this.head[I.LeftFoot * 3 + 1] - minAnkle : 0;
        for (let f = 0; f < F; f++) {
          for (let b = 0; b < nbc; b++) {
            const o = (f * nbc + b) * 4;
            q[0] = c.rot[o] / 32767; q[1] = c.rot[o + 1] / 32767; q[2] = c.rot[o + 2] / 32767; q[3] = c.rot[o + 3] / 32767;
            qmul(W, b * 4, q, 0, restQ, b * 4); qnorm(W, b * 4);
          }
          // model-space joint positions of the clip bones (FK with this skeleton's offsets)
          P[iHips * 3] = this.head[I.Hips * 3] + c.hips[f * 3] / 1e4 * L;
          P[iHips * 3 + 1] = c.hips[f * 3 + 1] / 1e4 * L + ground;
          P[iHips * 3 + 2] = this.head[I.Hips * 3 + 2] + c.hips[f * 3 + 2] / 1e4 * L;
          for (let b = 0; b < nbc; b++) {
            if (par[b] < 0) continue;
            // offset from the clip parent's head to this bone's head in bind space
            const bi = bones[b] * 3, pi = bones[par[b]] * 3;
            v[0] = this.head[bi] - this.head[pi]; v[1] = this.head[bi + 1] - this.head[pi + 1]; v[2] = this.head[bi + 2] - this.head[pi + 2];
            qrot(v, 0, W, par[b] * 4, v, 0);
            P[b * 3] = P[par[b] * 3] + v[0]; P[b * 3 + 1] = P[par[b] * 3 + 1] + v[1]; P[b * 3 + 2] = P[par[b] * 3 + 2] + v[2];
          }
          if (!pass) { minAnkle = Math.min(minAnkle, P[footL * 3 + 1], P[footR * 3 + 1]); continue; }
          hip[f * 3] = P[iHips * 3] - this.head[I.Hips * 3]; hip[f * 3 + 1] = P[iHips * 3 + 1] - this.head[I.Hips * 3 + 1]; hip[f * 3 + 2] = P[iHips * 3 + 2] - this.head[I.Hips * 3 + 2];
          for (let b = 0; b < nbc; b++) {
            const o = (f * ch + b) * 4;
            if (par[b] < 0) { loc[o] = W[b * 4]; loc[o + 1] = W[b * 4 + 1]; loc[o + 2] = W[b * 4 + 2]; loc[o + 3] = W[b * 4 + 3]; } else qmulInvA(loc, o, W, par[b] * 4, W, b * 4);
          }
          // toes: follow the foot, but bend up so the toe tip does not sink into the ground
          for (let s = 0; s < 2; s++) {
            const fb = s ? footR : footL, o = (f * ch + nbc + s) * 4, ti = bones[nbc + s] * 3, fi = bones[fb] * 3;
            v[0] = this.head[ti] - this.head[fi]; v[1] = this.head[ti + 1] - this.head[fi + 1]; v[2] = this.head[ti + 2] - this.head[fi + 2];
            qrot(v, 0, W, fb * 4, v, 0);
            const ty = P[fb * 3 + 1] + v[1];                         // toe joint height
            v[0] = this.dir[ti]; v[1] = this.dir[ti + 1]; v[2] = this.dir[ti + 2];
            qrot(v, 0, W, fb * 4, v, 0);                              // toe direction when it just follows the foot
            loc[o] = loc[o + 1] = loc[o + 2] = 0; loc[o + 3] = 1;
            const tipY = ty + v[1] * toeLen[s];
            if (tipY < toeTailY[s] - 0.002) {
              const want = Math.max(-1, Math.min(1, (toeTailY[s] - ty) / toeLen[s])), hl = Math.hypot(v[0], v[2]) || 1, kk = Math.sqrt(1 - want * want) / hl;
              qarc(q, 0, v[0], v[1], v[2], v[0] * kk, want, v[2] * kk);       // world-space correction
              qmul(arc, 0, q, 0, W, fb * 4);                                   // corrected toe world rotation
              qmulInvA(loc, o, W, fb * 4, arc, 0);
            }
          }
        }
      }
      out[name] = { duration: c.duration, frames: F, ch, bones, loc, hip, speed: Math.hypot(c.travel[0], c.travel[2]) * L / c.duration };
    }
    return out;
  }

  dispose() {
    if (this.geo) for (const g of Object.values(this.geo)) g.dispose();
    for (const t of Object.values(this.tex)) if (t && t !== this.tex.clothN) t.dispose();    // the bitmap is not closed: dropping it is enough, and a closed bitmap breaks any late re-upload
    for (const k of Object.keys(this.info.tex)) for (const key of [..._texCache.keys()]) if (key.startsWith(BASE + this.info.tex[k])) _texCache.delete(key);
    if (this.pieceMaterials) for (const list of Object.values(this.pieceMaterials)) for (const m of list) m.dispose();
    this.geo = null; this.state = 'disposed';
  }
}
