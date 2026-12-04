// Rendering of every destructible piece with two BatchedMeshes (one draw call each per eye):
//   [0] static pieces  - matrices written once at spawn (its big matrix texture rarely re-uploads)
//   [1] dynamic pieces - matrices written every frame for awake bodies (small texture)
// Each batch holds one shared unit box geometry (boxes = instances scaled by their size) plus fixed-size
// convex slots (MAX_VERTS vertices) re-filled with setGeometryAt. All instances are pre-created hidden at init
// (setColorAt on all of them, so the colour program variant exists before the first frame).
//
// Instance colour rgb = the piece's base colour; instance colour ALPHA packs per-piece state for the shader:
//   a = pattern + 16*isBox + 32*frostQ(0..7) + 256*charQ(0..7) + glow(0..0.95)
// Vertex colour = 1 on outer faces and cutColor/baseColor on fresh cut faces (so cut faces show the cut colour).
// The Lambert shader adds object-space procedural detail per material (stone speckle, brick courses, wood grain,
// thatch streaks, ...), faux-AO edge darkening on boxes, frost (snow on up-facing faces), charring with glowing
// ember cracks. Quality 'high' enables extra noise octaves / sparkle.
import * as THREE from 'three';
import { MAX_VERTS, writeRender } from './Convex.js';

const _m = new THREE.Matrix4();
const _s = new THREE.Vector3();
const _c4 = new THREE.Vector4();

// ------------------------------------------------------------------ shader snippets
const VERT_PARS = /* glsl */`
varying vec3 vPLocal;
varying float vPUp;
flat varying vec4 vPState;   // x pattern, y isBox, z frost 0..1, w char 0..1
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying float vPCut;
`;
const VERT_COLOR = /* glsl */`
#ifdef USE_BATCHING_COLOR
{
  float pa = vColor.a + 0.0005;
  float pi = floor(pa);
  vPGlow = clamp(pa - pi - 0.0005, 0.0, 1.0);
  float charQ = floor(pi / 256.0); pi -= charQ * 256.0;
  float frostQ = floor(pi / 32.0); pi -= frostQ * 32.0;
  float isBox = floor(pi / 16.0); pi -= isBox * 16.0;
  vPState = vec4(pi, isBox, frostQ / 7.0, charQ / 7.0);
  vColor.a = 1.0;
}
#else
  vPState = vec4(0.0); vPGlow = 0.0;
#endif
#ifdef USE_COLOR
  vPCut = step(0.004, abs(color.r - 1.0) + abs(color.g - 1.0) + abs(color.b - 1.0));
#else
  vPCut = 0.0;
#endif
`;
const VERT_BEGIN = /* glsl */`
{
#ifdef USE_BATCHING
  vec3 bs = vec3(length(batchingMatrix[0].xyz), length(batchingMatrix[1].xyz), length(batchingMatrix[2].xyz));
  vec3 wn = mat3(batchingMatrix) * (normal / max(bs * bs, vec3(1e-8)));
#else
  vec3 bs = vec3(1.0);
  vec3 wn = normal;
#endif
  // boxes are a unit geometry scaled by the matrix; hulls are metric (scale only used for the shrink-out fade)
  vPLocal = vPState.y > 0.5 ? position * bs : position;
  vPHalf = 0.5 * bs;
  vPUp = normalize(wn).y;
}
`;
const FRAG_PARS = /* glsl */`
uniform float uPieceTime;
varying vec3 vPLocal;
varying float vPUp;
flat varying vec4 vPState;
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying float vPCut;
float pHash(vec3 p) {
  p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
  p *= 17.0;
  return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float pNoise(vec3 x) {
  vec3 i = floor(x); vec3 f = fract(x); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(pHash(i), pHash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(pHash(i + vec3(0.0, 1.0, 0.0)), pHash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
             mix(mix(pHash(i + vec3(0.0, 0.0, 1.0)), pHash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(pHash(i + vec3(0.0, 1.0, 1.0)), pHash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
`;
const FRAG_COLOR = /* glsl */`
{
  vec3 lp = vPLocal;
  float pat = vPState.x;
  bool isBox = vPState.y > 0.5;
  bool cutFace = vPCut > 0.5;
  vec3 base = diffuseColor.rgb;
  float shade = 1.0;
  if (pat < 0.5) {
  } else if (pat < 1.5) {                                   // stone: blotches + speckle (+ fine grit)
    float n1 = pNoise(lp * 2.7);
    shade = 0.84 + 0.24 * n1;
#ifdef PIECE_HQ
    shade += 0.10 * (pNoise(lp * 13.0 + 3.7) - 0.5);
#endif
    float sp = pHash(floor(lp * 70.0));
    shade *= 1.0 + 0.10 * step(0.9, sp) - 0.10 * step(sp, 0.07);
    if (cutFace) shade *= 1.0 + 0.08 * (pHash(floor(lp * 140.0)) - 0.5);
  } else if (pat < 2.5) {                                   // brick courses + mortar
    if (cutFace) {
      shade = 0.9 + 0.2 * pHash(floor(lp * 60.0));
    } else {
      float by = lp.y / 0.22; float row = floor(by); float fy = fract(by);
      float bx = (lp.x + lp.z) / 0.46 + 0.5 * mod(row, 2.0); float fx = fract(bx);
      float edge = min(min(fy, 1.0 - fy) * 0.22, min(fx, 1.0 - fx) * 0.46);
      float mortar = 1.0 - smoothstep(0.007, 0.015, edge);
      float bv = pHash(vec3(floor(bx), row, 3.0));
      shade = 0.80 + 0.34 * bv;
#ifdef PIECE_HQ
      shade *= 0.93 + 0.14 * pNoise(lp * 9.0);
#endif
      base = mix(base, vec3(0.52, 0.49, 0.45), mortar * 0.9);
      shade = mix(shade, 0.85, mortar);
    }
  } else if (pat < 4.5) {                                   // wood (3) / plank (4): grain along the long axis
    vec2 q;
    vec3 h = vPHalf;
    float along;
    if (isBox && h.x >= h.y && h.x >= h.z) { q = lp.yz; along = lp.x; }
    else if (isBox && h.z >= h.y && h.z >= h.x) { q = lp.xy; along = lp.z; }
    else { q = lp.xz; along = lp.y; }
    float warp = pNoise(vec3(q * 3.0, along * 0.6)) * 5.0;
    float rings = sin(length(q + vec2(0.37, 0.21)) * (pat < 3.5 ? 55.0 : 85.0) + warp);
    shade = 0.88 + 0.07 * rings;
#ifdef PIECE_HQ
    shade += 0.06 * (pNoise(vec3(q * 40.0, along * 2.0)) - 0.5);
#endif
    if (pat > 3.5 && !cutFace) shade *= 0.92 + 0.1 * pHash(vec3(floor(q * 4.0), 1.0));
    if (cutFace) shade = 0.95 + 0.05 * rings;
  } else if (pat < 5.5) {                                   // thatch: streaks along Y
    shade = 0.74 + 0.4 * pNoise(vec3(lp.x * 38.0, lp.y * 1.5, lp.z * 38.0));
    base *= mix(vec3(1.0), vec3(0.85, 0.8, 0.65), pNoise(lp * 3.0) * 0.6);
  } else if (pat < 6.5) {                                   // plaster: soft mottling
    shade = 0.93 + 0.09 * pNoise(lp * 1.8);
#ifdef PIECE_HQ
    shade += 0.04 * (pNoise(lp * 11.0) - 0.5);
#endif
  } else if (pat < 7.5) {                                   // slate: thin layers
    shade = 0.82 + 0.26 * pNoise(vec3(lp.x * 2.0, lp.y * 28.0, lp.z * 2.0));
  } else if (pat < 8.5) {                                   // ice: bright veins
    float v = abs(pNoise(lp * 4.5) - 0.5);
    shade = 0.95 + 0.35 * (1.0 - smoothstep(0.0, 0.05, v));
    base = mix(base, vec3(0.85, 0.97, 1.0), 0.25 * (1.0 - vPUp * 0.5));
  } else if (pat < 9.5) {                                   // crystal: facet sparkle
    shade = 0.85 + 0.45 * pow(pNoise(lp * 7.0), 3.0);
  } else if (pat < 10.5) {                                  // leaves: dapples, warmer highlights
    float n = pNoise(lp * 5.5);
    shade = 0.68 + 0.55 * n;
    base = mix(base, base * vec3(1.25, 1.2, 0.7), smoothstep(0.6, 0.9, n) * 0.6);
#ifdef PIECE_HQ
    shade *= 0.9 + 0.2 * pHash(floor(lp * 24.0));
#endif
  } else if (pat < 11.5) {                                  // earth: clumps
    shade = 0.78 + 0.38 * pNoise(lp * 4.0);
  } else if (pat < 12.5) {                                  // bone
    shade = 0.92 + 0.1 * pNoise(lp * 10.0);
  } else {                                                  // iron: rust patches
    float r = smoothstep(0.55, 0.78, pNoise(lp * 2.6));
    base = mix(base, vec3(0.32, 0.12, 0.04), r * 0.8);
    shade = 0.9 + 0.15 * pNoise(lp * 20.0);
  }
  // faux ambient occlusion: darken near box edges / corners (distance to the nearest edge on this face)
  if (isBox && !cutFace) {
    vec3 e = vPHalf - abs(lp);
    float mn = min(e.x, min(e.y, e.z)); float mx = max(e.x, max(e.y, e.z));
    float mid = e.x + e.y + e.z - mn - mx;
    float ao = mix(0.6, 1.0, smoothstep(0.0, 0.08, mid));
#ifdef PIECE_HQ
    ao *= mix(0.86, 1.0, smoothstep(0.0, 0.4, mid));
    ao *= 1.0 + 0.12 * (1.0 - smoothstep(0.0, 0.012, mid));  // thin bright bevel catching the light
#endif
    shade *= ao;
  }
  if (cutFace) shade *= 1.06;                               // fresh cuts read a touch brighter
  // frost: tint + snow on up-facing surfaces
  float frost = vPState.z;
  if (frost > 0.0) {
    float fnz = pNoise(lp * 6.0);
    float top = smoothstep(0.3, 0.85, vPUp);
    base = mix(base, vec3(0.78, 0.9, 1.0), clamp(frost * (0.35 + 0.35 * fnz) + frost * top * 0.5, 0.0, 0.92));
#ifdef PIECE_HQ
    shade += frost * 0.25 * step(0.93, pHash(floor(lp * 90.0)));
#endif
  }
  // charring: black crackled crust
  float charA = vPState.w;
  if (charA > 0.0) {
    float cn = pNoise(lp * 8.0);
    base = mix(base, vec3(0.03, 0.025, 0.022), clamp(charA * (0.8 + 0.35 * cn), 0.0, 0.97));
  }
  diffuseColor.rgb = base * shade;
}
`;
const FRAG_EMISSIVE = /* glsl */`
if (vPGlow > 0.001) {
  float fl = 0.75 + 0.25 * sin(uPieceTime * 9.0 + dot(vPLocal, vec3(7.1, 3.3, 5.7)));
  float n = pNoise(vPLocal * 8.0 + vec3(0.0, uPieceTime * 0.35, 0.0));
  float crack = 1.0 - smoothstep(0.015, 0.11, abs(n - 0.5));
  totalEmissiveRadiance += vec3(1.0, 0.32, 0.05) * vPGlow * (0.2 + 1.8 * crack) * fl;
}
`;

function makePieceMaterial(hq, uTime) {
  const mat = new THREE.MeshLambertMaterial({ vertexColors: true });
  mat.name = 'pieces';
  mat.onBeforeCompile = (shader) => {
    shader.uniforms.uPieceTime = uTime;
    const def = hq ? '#define PIECE_HQ\n' : '';
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', `#include <common>\n${VERT_PARS}`)
      .replace('#include <color_vertex>', `#include <color_vertex>\n${VERT_COLOR}`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>\n${VERT_BEGIN}`);
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', `${def}#include <common>\n${FRAG_PARS}`)
      .replace('#include <color_fragment>', `#include <color_fragment>\n${FRAG_COLOR}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>\n${FRAG_EMISSIVE}`);
  };
  mat.customProgramCacheKey = () => (hq ? 'magia-pieces-v1-hq' : 'magia-pieces-v1');
  return mat;
}

// ------------------------------------------------------------------ geometry templates
function makeBoxGeometry() {
  const g = new THREE.BoxGeometry(1, 1, 1).toNonIndexed();
  g.deleteAttribute('uv');
  g.setAttribute('color', new THREE.Float32BufferAttribute(new Float32Array(g.attributes.position.count * 3).fill(1), 3));
  return g;
}
function makeSeedGeometry() {
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(new Float32Array(9), 3));
  g.setAttribute('normal', new THREE.Float32BufferAttribute(new Float32Array([0, 1, 0, 0, 1, 0, 0, 1, 0]), 3));
  g.setAttribute('color', new THREE.Float32BufferAttribute(new Float32Array(9).fill(1), 3));
  return g;
}

/** One BatchedMesh with a shared box geometry, `slots` reserved convex slots and `instances` pre-made instances. */
class Batch {
  constructor(instances, slots, material, name, boxGeo, seedGeo) {
    const verts = boxGeo.attributes.position.count + slots * MAX_VERTS;
    const bm = this.mesh = new THREE.BatchedMesh(instances, verts, 0, material);
    bm.name = name;
    bm.frustumCulled = false; bm.perObjectFrustumCulled = false; bm.sortObjects = false;
    bm.matrixAutoUpdate = false;
    this.boxGid = bm.addGeometry(boxGeo);
    this.slotGid = new Int32Array(slots);
    for (let i = 0; i < slots; i++) this.slotGid[i] = bm.addGeometry(seedGeo, MAX_VERTS);
    _c4.set(1, 1, 1, 0);
    this.freeInst = new Int32Array(instances);
    for (let i = 0; i < instances; i++) {
      const id = bm.addInstance(this.boxGid);
      bm.setVisibleAt(id, false);
      bm.setColorAt(id, _c4);
      this.freeInst[instances - 1 - i] = id;          // pop() hands out low ids first
    }
    this.nFreeInst = instances;
    this.freeSlot = new Int32Array(slots);
    for (let i = 0; i < slots; i++) this.freeSlot[slots - 1 - i] = i;
    this.nFreeSlot = slots;
    this.instances = instances; this.slots = slots;
  }
  canHold(needSlot) { return this.nFreeInst > 0 && (!needSlot || this.nFreeSlot > 0); }
}

export class PieceRenderer {
  constructor(game) {
    this.game = game;
    this.uTime = { value: 0 };
    this.batches = [];
    this._staging = new Map();             // vertexCount -> BufferGeometry (reused for setGeometryAt)
    this.hq = game.qualityName === 'high';
    this.multiDraw = true;
  }

  /** caps: { staticInstances, staticSlots, dynamicInstances, dynamicSlots } */
  init(scene, caps) {
    this.material = makePieceMaterial(this.hq, this.uTime);
    const box = makeBoxGeometry(), seed = makeSeedGeometry();
    this.batches = [
      new Batch(caps.staticInstances, caps.staticSlots, this.material, 'pieces-static', box, seed),
      new Batch(caps.dynamicInstances, caps.dynamicSlots, this.material, 'pieces-dynamic', box, seed),
    ];
    for (const b of this.batches) scene.add(b.mesh);
    try {
      this.multiDraw = !!this.game.renderer?.extensions?.has?.('WEBGL_multi_draw');
      if (!this.multiDraw) console.warn('[pieces] WEBGL_multi_draw missing: BatchedMesh falls back to one draw per piece');
    } catch (e) { /* ignore */ }
  }

  /** Free capacity summary. */
  stats() {
    const [s, d] = this.batches;
    return { staticFree: s.nFreeInst, staticSlotsFree: s.nFreeSlot, dynFree: d.nFreeInst, dynSlotsFree: d.nFreeSlot, dynSlots: d.slots };
  }

  /** Can batch `bi` hold a piece of this shape kind? */
  canHold(bi, isHull) { return this.batches[bi].canHold(isHull); }

  /**
   * Give the piece an instance (and a convex slot for hulls) in batch `prefer` (falls back to the other batch).
   * Returns false when both batches are full.
   */
  add(piece, prefer) {
    const isHull = piece.shapeKind === 'hull';
    let bi = prefer;
    if (!this.batches[bi].canHold(isHull)) { bi = 1 - prefer; if (!this.batches[bi].canHold(isHull)) return false; }
    const b = this.batches[bi];
    const inst = b.freeInst[--b.nFreeInst];
    piece.rb = bi; piece.ri = inst; piece.rs = -1;
    if (isHull) {
      piece.rs = b.freeSlot[--b.nFreeSlot];
      this._writeHull(b, piece.rs, piece);
      b.mesh.setGeometryIdAt(inst, b.slotGid[piece.rs]);
    } else if (b.mesh.getGeometryIdAt(inst) !== b.boxGid) b.mesh.setGeometryIdAt(inst, b.boxGid);
    this.setMatrix(piece);
    this.setColor(piece);
    b.mesh.setVisibleAt(inst, true);
    return true;
  }

  /** Release the piece's instance/slot. */
  remove(piece) {
    if (piece.rb < 0) return;
    const b = this.batches[piece.rb];
    b.mesh.setVisibleAt(piece.ri, false);
    b.freeInst[b.nFreeInst++] = piece.ri;
    if (piece.rs >= 0) b.freeSlot[b.nFreeSlot++] = piece.rs;
    piece.rb = -1; piece.ri = -1; piece.rs = -1;
  }

  /** Move a piece to batch `bi` if it has room (static <-> dynamic). Keeps it where it is otherwise. */
  transfer(piece, bi) {
    if (piece.rb === bi || piece.rb < 0) return;
    if (!this.batches[bi].canHold(piece.shapeKind === 'hull')) return;
    const old = this.batches[piece.rb], oi = piece.ri, os = piece.rs;
    this.add(piece, bi);                                  // lands in bi (checked above)
    old.mesh.setVisibleAt(oi, false);
    old.freeInst[old.nFreeInst++] = oi;
    if (os >= 0) old.freeSlot[old.nFreeSlot++] = os;
  }

  /** Re-upload a hull piece's geometry (shape changed in place). */
  refreshShape(piece) {
    if (piece.rb < 0 || piece.rs < 0) return;
    this._writeHull(this.batches[piece.rb], piece.rs, piece);
  }

  _writeHull(b, slot, piece) {
    const sh = piece.shape;
    const n = sh.t * 3;
    let g = this._staging.get(n);
    if (!g) {
      g = new THREE.BufferGeometry();
      g.setAttribute('position', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      g.setAttribute('normal', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      g.setAttribute('color', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      this._staging.set(n, g);
    }
    const c = piece.color, cc = piece.material.cutColor;
    const cr = cc.r / Math.max(c.r, 0.02), cg = cc.g / Math.max(c.g, 0.02), cb = cc.b / Math.max(c.b, 0.02);
    writeRender(sh, cr, cg, cb, g.attributes.position.array, g.attributes.normal.array, g.attributes.color.array);
    b.mesh.setGeometryAt(b.slotGid[slot], g);
  }

  /** Write the instance matrix from piece.position / quaternion (and size for boxes, times piece.vis). */
  setMatrix(piece) {
    if (piece.rb < 0) return;
    const k = piece.vis;
    if (piece.shapeKind === 'box') _s.set(piece.size.x * k, piece.size.y * k, piece.size.z * k);
    else _s.set(k, k, k);
    _m.compose(piece.position, piece.quaternion, _s);
    this.batches[piece.rb].mesh.setMatrixAt(piece.ri, _m);
  }

  /** Write instance colour + packed state (pattern, box flag, frost, char, glow). */
  setColor(piece) {
    if (piece.rb < 0) return;
    const c = piece.color;
    const frostQ = Math.min(7, Math.round(piece.frozen * 7));
    const charQ = Math.min(7, Math.round(piece.char * 7));
    const glow = Math.min(0.95, Math.max(0, piece.burning * 0.95));
    const a = piece.material.pattern + (piece.shapeKind === 'box' ? 16 : 0) + 32 * frostQ + 256 * charQ + glow;
    _c4.set(c.r, c.g, c.b, a);
    this.batches[piece.rb].mesh.setColorAt(piece.ri, _c4);
  }

  clear() {
    for (const b of this.batches) {
      for (let i = 0; i < b.instances; i++) b.mesh.setVisibleAt(i, false);
      b.nFreeInst = b.instances;
      for (let i = 0; i < b.instances; i++) b.freeInst[b.instances - 1 - i] = i;
      b.nFreeSlot = b.slots;
      for (let i = 0; i < b.slots; i++) b.freeSlot[b.slots - 1 - i] = i;
    }
  }
}
