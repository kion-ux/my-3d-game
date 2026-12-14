// Rendering of every destructible piece with two BatchedMeshes (one draw call each per eye):
//   [0] static pieces  - matrices written once at spawn (its big matrix texture rarely re-uploads)
//   [1] dynamic pieces - matrices written every frame for awake bodies (small texture)
// Each batch holds one shared unit box geometry (boxes = instances scaled by their size) plus fixed-size
// convex slots (MAX_VERTS vertices) re-filled with setGeometryAt. All instances are pre-created hidden at init
// (setColorAt on all of them, so the colour program variant exists before the first frame).
//
// Instance colour rgb = the piece's base colour; instance colour ALPHA packs per-piece state for the shader:
//   a = pattern(0..31) + 32*isBox + 64*frostQ(0..7) + 512*charQ(0..7) + glow(0..0.95)
// Instance matrix ROW 3 (elements 3, 7, 11; unused by an affine transform) carries the piece's PATTERN ORIGIN: the
// shader reads it, zeroes it and adds it to the piece-local position, so procedural patterns live in a frame the
// piece shares with its neighbours (Builder.patternAt: roof courses from the drip edge, bricks continuous over a
// chimney, world-anchored water ice) and that cut / shattered children inherit (their pattern does not jump).
// Vertex colour = 1 on outer faces and a cut factor on fresh cut faces (so cut faces show the cut colour).
// The Lambert shader adds object-space procedural detail per material (stone speckle, brick courses, wood grain,
// roof courses, thatch straw, ice cracks, ...), faux-AO edge darkening on boxes, frost (snow on up-facing faces),
// charring with glowing ember cracks. Colours brighter than white (lanterns, lit window panes, glowing crystals)
// are light sources: emissive, scaled by the scene light level (warm glow at night / dusk, subtle in daylight).
// Quality 'high' enables extra noise octaves / sparkle.
import * as THREE from 'three';
import { MAX_VERTS, renderVerts, writeRender } from './Convex.js';
import { PATTERN } from './materials.js';

const _m = new THREE.Matrix4();
const _s = new THREE.Vector3();
const _v = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _c4 = new THREE.Vector4();
const _UP = new THREE.Vector3(0, 1, 0);
const REMOVED_RING = 12;                   // recently removed pieces remembered as possible parents of cut/shatter children

const lum = (c) => 0.2126 * c.r + 0.7152 * c.g + 0.0722 * c.b;

// ------------------------------------------------------------------ shader snippets
const VERT_PARS = /* glsl */`
varying vec3 vPLocal;        // pattern coordinates: piece-local metres + pattern origin
flat varying vec3 vPN;       // piece-local face normal (flat: one pattern plane per triangle, also under rounded decoration normals)
varying float vPUp;
flat varying vec4 vPState;   // x pattern, y isBox, z frost 0..1, w char 0..1
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying vec3 vPOrg;     // pattern origin (vPLocal - vPOrg = box-centred / hull-local position)
flat varying float vPCut;
`;
const VERT_COLOR = /* glsl */`
#ifdef USE_BATCHING_COLOR
{
  float pa = vColor.a + 0.0005;
  float pi = floor(pa);
  vPGlow = clamp(pa - pi - 0.0005, 0.0, 1.0);
  float charQ = floor(pi / 512.0); pi -= charQ * 512.0;
  float frostQ = floor(pi / 64.0); pi -= frostQ * 64.0;
  float isBox = floor(pi / 32.0); pi -= isBox * 32.0;
  vPState = vec4(pi, isBox, frostQ / 7.0, charQ / 7.0);
  vColor.a = 1.0;
}
#else
  vPState = vec4(0.0); vPGlow = 0.0;
#endif
#ifdef USE_COLOR
  // cut faces carry a colour factor; decoration triangles (normals of length 2, see Convex.writeRender) do too, but are no cuts
  vPCut = step(0.004, abs(color.r - 1.0) + abs(color.g - 1.0) + abs(color.b - 1.0)) * step(dot(normal, normal), 2.0);
#else
  vPCut = 0.0;
#endif
`;
// after <batching_vertex>: take the pattern origin out of the matrix' unused bottom row (restores an affine matrix)
const VERT_BATCH = /* glsl */`
#ifdef USE_BATCHING
  vPOrg = vec3(batchingMatrix[0][3], batchingMatrix[1][3], batchingMatrix[2][3]);
  batchingMatrix[0][3] = 0.0; batchingMatrix[1][3] = 0.0; batchingMatrix[2][3] = 0.0;
#else
  vPOrg = vec3(0.0);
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
  vPLocal = (vPState.y > 0.5 ? position * bs : position) + vPOrg;
  vPHalf = 0.5 * bs;
  vPN = normalize(normal);
  vPUp = normalize(wn).y;
}
`;
const FRAG_PARS = /* glsl */`
uniform float uPieceTime;
varying vec3 vPLocal;
flat varying vec3 vPN;
varying float vPUp;
flat varying vec4 vPState;
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying vec3 vPOrg;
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
// 2D value noise (4 hashes instead of 8: fine streak patterns that need no third axis)
float pNoise2(vec2 x) {
  vec2 i = floor(x); vec2 f = fract(x); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(pHash(vec3(i, 0.37)), pHash(vec3(i + vec2(1.0, 0.0), 0.37)), f.x),
             mix(pHash(vec3(i + vec2(0.0, 1.0), 0.37)), pHash(vec3(i + vec2(1.0, 1.0), 0.37)), f.x), f.y);
}
// cheap smooth low-frequency field (~1.5 m blobs, 0..1, mean 0.5): three crossed waves instead of a value noise
float pWave(vec3 p) {
  return 0.5 + 0.18 * (sin(dot(p, vec3(3.3, 1.2, 2.3))) + sin(dot(p, vec3(-1.4, 3.1, 2.7)) + 1.3) + sin(dot(p, vec3(1.9, -2.5, 3.6)) + 2.9));
}
// anti-aliased thin line: coverage of a line of half width w at distance d (fades to its mean when sub-pixel)
float pLine(float d, float w, float aa) {
  float c = 1.0 - smoothstep(w - aa, w + aa, d);
  return mix(c, min(1.0, 2.0 * w), smoothstep(w * 0.8, w * 3.0, aa));
}
// 2D cellular noise: x = distance to the nearest feature point, y = F2 - F1 (0 on a cell border), z = the cell's random id
vec3 pCells(vec2 p) {
  vec2 i = floor(p), f = fract(p);
  float d1 = 8.0, d2 = 8.0, id = 0.0;
  for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
    vec2 g = vec2(float(x), float(y));
    float hx = pHash(vec3(i + g, 1.7));
    vec2 r = g + vec2(hx, pHash(vec3(i + g, 5.3))) - f;
    float d = dot(r, r);
    if (d < d1) { d2 = d1; d1 = d; id = hx; } else if (d < d2) d2 = d;
  }
  d1 = sqrt(d1);
  return vec3(d1, sqrt(d2) - d1, id);
}
// leaf cells: x = F2 - F1 (0 on a leaf's outline), y = the leaf's random id, z = offset below (+) / above (-) the leaf's centre
// (one hash per cell: the feature point's second coordinate is derived from the first). The 3x3 search is written
// out and branch-free (min / select): no loop and no data-dependent branch per cell, which cost a software
// rasteriser (and some mobile compilers) far more than the arithmetic itself.
void pLeafCell(vec2 i, vec2 f, vec2 g, inout float d1, inout float d2, inout float id, inout float ry) {
  float hx = pHash(vec3(i + g, 1.7));
  vec2 r = g + vec2(hx, fract(hx * 61.37 + 0.29)) - f;
  float d = dot(r, r);
  float c = step(d, d1);                                    // 1: the new nearest point
  d2 = min(d2, max(d, d1));
  id = mix(id, hx, c); ry = mix(ry, r.y, c);
  d1 = min(d1, d);
}
vec3 pLeaf(vec2 p) {
  vec2 i = floor(p), f = fract(p);
  float d1 = 8.0, d2 = 8.0, id = 0.0, ry = 0.0;
  pLeafCell(i, f, vec2(-1.0, -1.0), d1, d2, id, ry); pLeafCell(i, f, vec2(0.0, -1.0), d1, d2, id, ry); pLeafCell(i, f, vec2(1.0, -1.0), d1, d2, id, ry);
  pLeafCell(i, f, vec2(-1.0, 0.0), d1, d2, id, ry); pLeafCell(i, f, vec2(0.0, 0.0), d1, d2, id, ry); pLeafCell(i, f, vec2(1.0, 0.0), d1, d2, id, ry);
  pLeafCell(i, f, vec2(-1.0, 1.0), d1, d2, id, ry); pLeafCell(i, f, vec2(0.0, 1.0), d1, d2, id, ry); pLeafCell(i, f, vec2(1.0, 1.0), d1, d2, id, ry);
  return vec3(sqrt(d2) - sqrt(d1), id, ry);
}
`;
// Roof coverings (TILE 14, SHINGLE 15, REED 16) use the convention of the roof blueprints: courses run along pattern x,
// +z points DOWN the slope (z = -distance up from the drip edge when anchored), +y is the weather side. The course
// height must match ROOF_ROW in src/world/blueprints/buildings.js so that slab joints fall on course lines.
const FRAG_COLOR = /* glsl */`
vec3 pEmis = vec3(0.0);
float pHgt = 0.0;                                           // surface relief (m) of the pattern: bump lighting, see FRAG_BUMP
{
  vec3 lp = vPLocal;
  vec3 bp = vPLocal - vPOrg;                                // box-centred (boxes) / hull-local position
  vec3 nl = normalize(vPN);
  float pat = vPState.x;
  bool isBox = vPState.y > 0.5;
  bool cutFace = vPCut > 0.5;
  vec3 base = diffuseColor.rgb;
  float shade = 1.0;
  float aoK = 1.0;                                          // strength of the box-edge faux AO
  float minH = min(vPHalf.x, min(vPHalf.y, vPHalf.z));
  bool pane = isBox && minH < 0.03 && (pat > 8.5 && pat < 9.5);   // thin crystal box = a window pane
  // colours brighter than white are light sources (lanterns, lit panes, glowing crystals)
  float mxc = max(base.r, max(base.g, base.b));
  float lum = smoothstep(1.05, 1.6, mxc);
  if (lum > 0.0) {
    // scene light level from the mood's lights: the glow reads strong at night, warm at dusk, subtle by day
    float amb = 0.0;
#if NUM_HEMI_LIGHTS > 0
    amb += dot(hemisphereLights[0].skyColor, vec3(0.2126, 0.7152, 0.0722));
#endif
#if NUM_DIR_LIGHTS > 0
    amb += 0.5 * dot(directionalLights[0].color, vec3(0.2126, 0.7152, 0.0722));
#endif
    float glowL = clamp(1.25 - 0.32 * amb, 0.38, 1.15);
    vec3 hue = base / mxc;
    float lit = 1.0, sh = 1.0;
    if (isBox && !cutFace) {
      vec3 q = bp / max(vPHalf, vec3(1e-3));
      float r2 = clamp((dot(q, q) - 1.0) * 0.5, 0.0, 1.0);   // 0 at a face centre .. 1 at its corners
      sh = 1.12 - 0.42 * r2;
      vec3 e = vPHalf - abs(bp);
      float mn = min(e.x, min(e.y, e.z)), mx = max(e.x, max(e.y, e.z));
      float mid = e.x + e.y + e.z - mn - mx;
      if (pane) {                                           // glazing bars: mullion + transom (lead cames)
        float bar = min(abs(bp.x), abs(bp.y - 0.1 * vPHalf.y));
        lit = smoothstep(0.011, 0.019, bar);
        sh *= 0.9 + 0.2 * smoothstep(-1.0, 0.6, -q.y);      // the room light pools low in the window
      } else {
        lit = smoothstep(0.014, 0.026, mid);                // dark iron frame along a lantern's edges
        vec3 an = abs(nl);                                  // + a glazing bar down the middle of every side pane
        float gb = an.y > 0.5 ? 1.0 : (an.x > an.z ? abs(bp.z) : abs(bp.x));
        lit *= smoothstep(0.007, 0.013, gb);
      }
    } else if (!isBox) {
      sh = 0.8 + 0.28 * dot(nl, vec3(0.3, 0.83, 0.47));    // glowing crystal shards keep their facets
    }
    pEmis = hue * glowL * sh * lit * lum * (pane ? 0.85 : 1.0);
    base = mix(min(base, vec3(1.0)), mix(vec3(0.06, 0.045, 0.035), hue * 0.5, lit), lum);
    aoK = 0.0;
  } else if (pane) {                                        // unlit window: dark glass with a sky sheen and bars
    vec3 q = bp / max(vPHalf, vec3(1e-3));
    float bar = min(abs(bp.x), abs(bp.y - 0.1 * vPHalf.y));
    float glass = smoothstep(0.011, 0.019, bar);
    float streak = smoothstep(0.75, 1.0, sin((q.x + q.y) * 2.4 + 0.6));
    shade = mix(0.35, 0.78 + 0.32 * smoothstep(-0.6, 1.0, q.y) + 0.25 * streak, glass);
    aoK = 0.4;
  } else if (pat < 0.5) {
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
  } else if (pat < 5.5) {                                   // thatch / straw / cloth: streaks along Y
    shade = 0.74 + 0.4 * pNoise(vec3(lp.x * 38.0, lp.y * 1.5, lp.z * 38.0));
    base *= mix(vec3(1.0), vec3(0.85, 0.8, 0.65), pNoise(lp * 3.0) * 0.6);
  } else if (pat < 6.5) {                                   // plaster: soft mottling
    shade = 0.93 + 0.09 * pNoise(lp * 1.8);
#ifdef PIECE_HQ
    shade += 0.04 * (pNoise(lp * 11.0) - 0.5);
#endif
  } else if (pat < 7.5) {                                   // slate: split courses on sloped / vertical faces (spires)
    float layers = pNoise(vec3(lp.x * 2.0, lp.y * 28.0, lp.z * 2.0));
    vec3 t = vec3(-nl.z, 0.0, nl.x);
    float tl = length(t);
    if (!cutFace && tl > 0.3) {
      float u = dot(lp, t / tl);
      float by = lp.y / 0.2; float row = floor(by); float fy = fract(by);
      float bx = u / 0.28 + 0.5 * mod(row, 2.0); float col = floor(bx);
      float aa = fwidth(by);
      float h = pHash(vec3(col, row, 7.0));
      shade = (0.78 + 0.28 * h) * (0.9 + 0.1 * layers);
      shade *= 1.0 - 0.35 * smoothstep(0.55, 1.0, fy) - 0.25 * pLine(min(fy, 1.0 - fy), 0.03, aa);
      shade *= 1.0 - 0.5 * pLine(min(fract(bx), 1.0 - fract(bx)), 0.021, fwidth(bx));
    } else {
      shade = 0.82 + 0.26 * layers;
    }
  } else if (pat < 8.5) {                                   // ice: fracture plates, frosty patches, fine veins
    vec2 uv = abs(nl.y) > 0.5 ? lp.xz : (abs(nl.x) > abs(nl.z) ? lp.zy : lp.xy);
    vec3 c = pCells(uv * 1.35);
    float aa = fwidth(uv.x * 1.35) + fwidth(uv.y * 1.35);
    float crack = pLine(c.y, 0.026, aa) * (0.3 + 0.7 * smoothstep(0.3, 0.72, pNoise(vec3(uv * 0.7, 2.0))));  // some fractures fade out
    float v = abs(pNoise(lp * 3.3) - 0.5);
    float vein = 1.0 - smoothstep(0.0, 0.03 + aa, v);
    float frosty = smoothstep(0.3, 0.8, pNoise(lp * 0.9 + 4.0)) * (0.55 + 0.45 * max(vPUp, 0.0));
    base = mix(base * vec3(0.62, 0.78, 0.86), vec3(0.86, 0.95, 1.0), frosty * 0.7);
    shade = 0.92 + 0.12 * c.x + 0.42 * crack + 0.18 * vein * (1.0 - frosty);
    if (cutFace) shade = 1.0 + 0.1 * pNoise(lp * 9.0);
    aoK = 0.0;
  } else if (pat < 9.5) {                                   // crystal: facet sparkle
    shade = 0.85 + 0.45 * pow(pNoise(lp * 7.0), 3.0);
  } else if (pat < 10.5) {                                  // leaves: irregular overlapping leaves (hanging cells) + sun dapples
    vec2 uv = abs(nl.y) > 0.6 ? lp.xz : (abs(nl.x) > abs(nl.z) ? lp.zy : lp.xy);
    float n = pWave(lp);
    uv = (uv + 0.04 * sin(vec2(dot(lp, vec3(4.1, 2.3, 5.7)), dot(lp, vec3(-3.7, 5.3, 3.1))) + 6.0 * n)) * vec2(8.2, 5.4);   // break the cell grid up (cheap warp)
    float dap = smoothstep(0.3, 0.72, n);                   // patches of sunlit / shaded foliage
    float fw = fwidth(uv.x) + fwidth(uv.y);                 // leaf cells per pixel
    float det = 1.0 - smoothstep(0.3, 0.95, fw);            // single leaves go sub-pixel far away
    vec3 c = vec3(0.13, 0.5, 0.0);
    if (det > 0.004) c = pLeaf(uv);                         // far crowns skip the cell search
    float w = clamp(0.5 + 0.9 * c.z, 0.0, 1.0);             // lit hanging tip (1) .. the root under the leaf above (0)
    float rim = smoothstep(0.0, 0.26, c.x);
    shade = mix(0.9, (0.68 + 0.4 * w) * (0.89 + 0.11 * rim) * (0.86 + 0.28 * c.y), det) * (0.78 + 0.32 * dap);
    base = mix(base, base * vec3(1.26, 1.14, 0.6), (0.25 + 0.75 * det * smoothstep(0.55, 0.95, c.y)) * dap * 0.5);
    base = mix(base, base * vec3(0.7, 0.9, 0.98), max(det * smoothstep(0.4, 0.1, c.y), 1.0 - dap) * 0.4);
    shade *= 0.82 + 0.18 * smoothstep(-0.7, 0.5, vPUp);
    pHgt = 0.006 * (1.0 - smoothstep(0.04, 0.14, fw)) * w * rim + 0.04 * n;   // leaf relief only while a leaf spans 10+ pixels
    if (cutFace) { shade = 0.8 + 0.3 * pNoise(lp * 14.0); pHgt = 0.0; }
  } else if (pat < 11.5) {                                  // earth: clumps
    shade = 0.78 + 0.38 * pNoise(lp * 4.0);
  } else if (pat < 12.5) {                                  // bone
    shade = 0.92 + 0.1 * pNoise(lp * 10.0);
  } else if (pat < 13.5) {                                  // iron: rust patches
    float r = smoothstep(0.55, 0.78, pNoise(lp * 2.6));
    base = mix(base, vec3(0.32, 0.12, 0.04), r * 0.8);
    shade = 0.9 + 0.15 * pNoise(lp * 20.0);
  } else if (pat < 16.5) {                                  // roof coverings: tile (14), slate shingle (15), reed thatch (16)
    float kind = pat - 14.0;
    float ROW = kind < 0.5 ? 0.24 : kind < 1.5 ? 0.22 : 0.32;
    aoK = 0.0;
    if (cutFace) {
      shade = kind > 1.5 ? 0.78 + 0.4 * pNoise(vec3(lp.x * 40.0, lp.y * 40.0, lp.z * 3.0)) : 0.9 + 0.16 * pHash(floor(lp * 90.0));
    } else if (nl.y > 0.45) {                               // weather side
      float up = -lp.z / ROW;
      float row = floor(up), fr = fract(up);                // fr: 0 at a course's butt .. 1 where the next course covers it
      float aaR = fwidth(up);
      float occ = smoothstep(0.55, 1.0, fr);                // tucked under the course above
      float lipW = kind > 1.5 ? 0.12 : 0.06;
      float lip = pLine(fr, lipW, aaR);                     // butt edge catching the light
      float under = pLine(1.0 - fr, 0.05, aaR);             // dark line right under the next butt
      // moss / lichen: low-frequency, continuous over the whole roof side, settles in the lower parts of courses
      float moss = smoothstep(0.58, 0.86, pNoise(vec3(lp.x * 0.75, 3.0, lp.z * 1.3)) + 0.12 * pNoise(lp * 6.0));
      if (kind > 1.5) {                                     // thatch: straw streaks down the slope, ragged course butts
        float st = pNoise(vec3(lp.x * 44.0, row * 3.7, lp.z * 1.6));
#ifdef PIECE_HQ
        st = st * 0.75 + 0.25 * pNoise(vec3(lp.x * 110.0, row * 1.3, lp.z * 3.0));
#endif
        float rag = pNoise(vec3(lp.x * 9.0, row, 0.5));     // uneven course length
        float fr2 = clamp(fr + 0.18 * (rag - 0.5), 0.0, 1.0);
        shade = (0.66 + 0.44 * st) * (1.0 - 0.38 * smoothstep(0.5, 1.0, fr2)) * (1.0 + 0.16 * pLine(fr2, lipW, aaR) * st);
        float weather = smoothstep(0.3, 0.85, pNoise(vec3(lp.x * 0.35, 1.0, lp.z * 0.6)));
        base = mix(base, base * vec3(0.66, 0.62, 0.55), weather * 0.55);
        base = mix(base, vec3(0.16, 0.19, 0.07), moss * 0.45 * (0.4 + 0.6 * occ));
      } else {
        float TW = kind < 0.5 ? 0.27 : 0.3;
        float tx = lp.x / TW + 0.5 * mod(row, 2.0);
        float col = floor(tx), fx = fract(tx);
        float h = pHash(vec3(col, row, 7.0)), h2 = pHash(vec3(col, row, 13.0));
        float gap = pLine(min(fx, 1.0 - fx), (kind < 0.5 ? 0.007 : 0.005) / TW, fwidth(tx));
        if (kind < 0.5) {                                   // clay plain tiles: cambered, kiln-varied
          float camber = 1.0 - 0.2 * (2.0 * fx - 1.0) * (2.0 * fx - 1.0);
          shade = (0.82 + 0.26 * h) * camber;
          base *= mix(vec3(1.0), vec3(1.1, 0.86, 0.74), h2 * 0.7);
          base = mix(base, vec3(0.2, 0.22, 0.08), moss * 0.5 * (0.35 + 0.65 * occ));
        } else {                                            // slate: flat, cool, the odd lighter / greener slate
          shade = (0.76 + 0.3 * h) * (0.94 + 0.08 * pNoise(vec3(lp.x * 7.0, row, fr * 2.0)));
          base *= mix(vec3(1.0), vec3(0.9, 1.04, 1.02), h2);
          base = mix(base, vec3(0.34, 0.36, 0.27), moss * moss * 0.3);   // the odd pale lichen patch
        }
        shade *= (1.0 - 0.4 * occ * occ) * (1.0 + 0.12 * lip) * (1.0 - 0.45 * under) * (1.0 - 0.6 * gap);
      }
    } else if (nl.y < -0.45) {                              // underside: battens / straw bed in shadow
      shade = 0.55 + 0.1 * pNoise(lp * 5.0);
    } else {                                                // drip edge / verge: stacked course ends
      shade = 0.7 + 0.2 * pNoise(vec3(lp.x * 12.0, lp.y * 40.0, lp.z * 12.0));
    }
  } else if (pat < 17.5) {                                  // bark (17): furrowed plates around the piece's Y axis
    vec2 q = lp.xz;
    float rad = length(q);
    if (cutFace || abs(nl.y) > 0.82) {                      // end grain on caps and fresh cuts: growth rings, heart checks
      float ring = sin(rad * 52.0 + 2.4 * pNoise(vec3(q * 6.0, 1.0)));
      float aa = fwidth(rad * 52.0);
      float chk = pLine(abs(pNoise(vec3(q / max(rad, 0.02) * 2.3, 4.0)) - 0.5), 0.02, 0.02) * smoothstep(0.01, 0.06, rad);
      shade = 0.95 + 0.1 * ring * (1.0 - smoothstep(0.8, 2.4, aa)) - 0.22 * chk;
      if (!cutFace) base = mix(base, vec3(0.62, 0.44, 0.25), 0.8);   // sawn log end: pale heartwood under the bark colour
    } else {
      float fw = fwidth(q.x * 20.0) + fwidth(q.y * 20.0) + fwidth(lp.y * 2.6);
      float det = 1.0 - smoothstep(0.5, 1.6, fw);
      float n1 = pNoise(vec3(q * 20.0, lp.y * 2.6));
      float fur = smoothstep(0.02, 0.3, abs(n1 - 0.5) * 2.0);            // 0 in a furrow .. 1 on a plate
      float n2 = pNoise(vec3(q * 7.0, lp.y * 9.0));
      shade = mix(0.9, mix(0.5, 1.0, fur) * (0.84 + 0.3 * n2), det);
      pHgt = 0.014 * (1.0 - smoothstep(0.12, 0.4, fw)) * smoothstep(0.0, 0.6, abs(n1 - 0.5) * 2.0);   // plates proud of broad V furrows (close up only)
      // weathering: pale lichen blotches, moss creeping up from the foot
      float w = pNoise(lp * 1.3 + 5.0);
      base = mix(base, base * vec3(1.25, 1.3, 1.2) + 0.03, smoothstep(0.62, 0.8, w) * 0.5 * fur);
      base = mix(base, vec3(0.19, 0.25, 0.08), smoothstep(0.42, 0.75, w + 0.2 * n2) * (1.0 - smoothstep(0.1, 1.3, lp.y)) * 0.75);
    }
  } else if (pat < 18.5) {                                  // needles (18): fans of bough sprays down the slope, around the Y axis
    float rad = length(lp.xz);
    float ang = atan(lp.z, lp.x);
    vec2 uv = vec2(ang * 2.6, (rad - 0.45 * lp.y) * 2.5);  // ~16 fans around the trunk, sprays ~40 cm long
    float fw = fwidth(uv.x) + fwidth(uv.y);
    float det = 1.0 - smoothstep(0.3, 0.95, fw);
    vec3 c = vec3(0.13, 0.5, 0.0);
    float fine = 0.5;
    if (det > 0.004) {                                      // far boughs skip the cell search and the needles
      c = pLeaf(uv);
      fine = pNoise2(vec2(ang * 70.0, uv.y * 2.0 + lp.y * 3.0));             // needles
    }
    float w = clamp(0.5 - 0.9 * c.z, 0.0, 1.0);            // pale outer tip (1) .. the root under the spray above (0)
    float n = pWave(lp * 0.9);
    shade = mix(0.86, (0.6 + 0.52 * w) * (0.84 + 0.3 * c.y) * (0.88 + 0.24 * fine), det) * (0.8 + 0.3 * n) * (0.74 + 0.26 * smoothstep(-0.6, 0.4, vPUp));
    base = mix(base, base * vec3(1.22, 1.26, 0.78), det * w * smoothstep(0.45, 0.9, c.y) * 0.65);   // new growth
    base = mix(base, base * vec3(0.75, 0.88, 1.0), (1.0 - w) * 0.35);
    pHgt = 0.012 * (1.0 - smoothstep(0.04, 0.14, fw)) * w * smoothstep(0.0, 0.26, c.x);
    if (cutFace) { shade = 0.8 + 0.3 * pNoise(lp * 14.0); pHgt = 0.0; }
  } else if (pat < 19.5) {                                  // natural rock (19): bedding, cracks, lichen, moss on top
    float n1 = pNoise(lp * 2.3);
    float bed = dot(lp, vec3(0.24, 1.0, 0.15)) * 8.0 + 1.6 * n1;
    float fb = fract(bed);
    float aa = fwidth(bed);
    float seam = pLine(min(fb, 1.0 - fb), 0.05, aa);
    float layer = pHash(vec3(floor(bed), 3.0, 7.0));
    float det = 1.0 - smoothstep(0.5, 1.5, aa);
    shade = (0.86 + 0.2 * n1) * mix(1.0, 0.84 + 0.26 * layer, det) * (1.0 - 0.34 * seam);
    float sp = pHash(floor(lp * 70.0));
    shade *= 1.0 + 0.10 * step(0.9, sp) - 0.10 * step(sp, 0.07);
    // relief: every bed bulges smoothly between its seams (continuous: no step at a seam, which would draw a
    // jagged dark line of pixel quads); only while a bed spans several pixels
    pHgt = 0.005 * (1.0 - cos(6.2832 * fb)) * (1.0 - smoothstep(0.03, 0.1, aa)) + 0.02 * n1;
    if (cutFace) {
      shade = (0.94 + 0.1 * pHash(floor(lp * 120.0))) * (1.0 - 0.15 * seam);
      pHgt = 0.0;
    } else {
      float m = smoothstep(0.25, 0.75, vPUp) * smoothstep(0.38, 0.7, pNoise(lp * 1.7 + 3.0) + 0.22 * pNoise(lp * 9.0));
      float li = smoothstep(0.66, 0.76, pNoise(lp * 3.3 + 11.0)) * (1.0 - m);
      base = mix(base, vec3(0.56, 0.57, 0.42), li * 0.55);
      base = mix(base, vec3(0.17, 0.25, 0.07), m * 0.8);
      shade *= mix(0.66, 1.0, smoothstep(0.0, 0.3, lp.y));  // damp, dark foot
    }
  } else if (pat < 21.5) {                                  // boards (20) / crate (21): joinery drawn on plank boxes
    // box axes by size: 'al' runs along the grain (longest), 'ac' across the boards (the wider of the other two)
    vec3 hh = isBox ? vPHalf : vec3(0.0, 1.0, 0.0);         // cut / shattered children are hulls: plain grain along Y
    float al, ac, hl, hw;
    if (hh.x >= hh.y && hh.x >= hh.z) { al = bp.x; hl = hh.x; if (hh.y >= hh.z) { ac = bp.y; hw = hh.y; } else { ac = bp.z; hw = hh.z; } }
    else if (hh.z >= hh.y) { al = bp.z; hl = hh.z; if (hh.y >= hh.x) { ac = bp.y; hw = hh.y; } else { ac = bp.x; hw = hh.x; } }
    else { al = bp.y; hl = hh.y; if (hh.x >= hh.z) { ac = bp.x; hw = hh.x; } else { ac = bp.z; hw = hh.z; } }
    float sd = fract(dot(vColor.rgb, vec3(37.1, 91.7, 53.3)));               // a seed per piece (its colour jitter)
    float joint = 0.0, tone = sd, raised = 0.0, iron = 0.0;
    if (isBox && !cutFace && pat > 20.5) {                  // crate: every face is a framed panel
      vec3 an = abs(nl);
      vec2 f, fh;
      if (an.x > an.y && an.x > an.z) { f = bp.zy; fh = vPHalf.zy; } else if (an.y > an.z) { f = bp.xz; fh = vPHalf.xz; } else { f = bp.xy; fh = vPHalf.xy; }
      vec2 e = fh - abs(f);
      float sz = min(fh.x, fh.y), fwid = min(0.085, 0.3 * sz), aa = fwidth(f.x) + fwidth(f.y);
      float em = min(e.x, e.y);
      float frame = 1.0 - smoothstep(fwid - aa, fwid + aa, em);
      float dg = abs(f.x / fh.x - f.y / fh.y) * 0.707 * sz;                  // distance from the face diagonal
      float bk = (1.0 - an.y) * step(0.6, sz / max(fh.x, fh.y));                // square side faces carry a diagonal brace
      float brace = (1.0 - smoothstep(0.045 - aa, 0.045 + aa, dg)) * bk;
      raised = max(frame, brace);
      // inner planks run along the face's longer side (a sign board: lengthwise; a crate side: upright)
      bool lx = fh.x > fh.y * 1.15;
      float cu = lx ? f.y : f.x, ch = lx ? fh.y : fh.x, cl = lx ? f.x : f.y;
      float np = clamp(floor(2.0 * ch / 0.15 + 0.5), 1.0, 5.0);
      float t = (cu + ch) / max(2.0 * ch, 1e-3) * np;
      joint = pLine(min(fract(t), 1.0 - fract(t)) * 2.0 * ch / np, 0.004, aa) * (1.0 - raised);
      joint = max(joint, pLine(abs(em - fwid), 0.004, aa) * 0.8);            // shadow line along the frame boards
      joint = max(joint, pLine(abs(dg - 0.045), 0.004, aa) * 0.7 * bk * (1.0 - frame));
      joint = max(joint, pLine(abs(e.x - e.y) * 0.707, 0.003, aa) * frame * 0.6);   // mitre joints of the frame
      tone = pHash(vec3(floor(t) * (1.0 - raised) + 7.0 * raised, sd * 31.0, 5.0));
      iron = (1.0 - smoothstep(0.03 - aa, 0.03 + aa, em)) * (1.0 - smoothstep(0.3 * sz - aa, 0.3 * sz + aa, max(e.x, e.y)));   // corner irons
      bool fv = raised > 0.5 && e.x < e.y;                  // on an upright frame board
      al = raised > 0.5 ? (fv ? f.y : f.x) : cl; ac = raised > 0.5 ? (fv ? f.x : f.y) : cu;
      shade = 0.8 + 0.2 * raised;
    } else if (isBox && !cutFace) {                         // boards of ~13 cm across the width
      float nb = max(1.0, floor(2.0 * hw / 0.13 + 0.5)), bw = 2.0 * hw / nb;
      float t = (ac + hw) / bw, bi = floor(t), ft = fract(t);
      float aa = fwidth(ac);
      joint = nb > 1.5 ? pLine(min(ft, 1.0 - ft) * bw, 0.005, aa) * step(0.012, hw - abs(ac)) : 0.0;
      tone = pHash(vec3(bi, sd * 31.0, 5.0));
      // nail heads: two per board end
      float nd = length(vec2(abs(al) - (hl - 0.05), abs(abs(ft - 0.5) * bw - 0.27 * bw)));
      joint = max(joint, (1.0 - smoothstep(0.006, 0.011 + aa, nd)) * step(0.2, hl) * 0.8);
      shade = 1.0;
    }
    float grain = pNoise(vec3(al * 2.5 + tone * 7.0, ac * 55.0, tone * 9.0));
    float rings = sin((ac + tone) * 85.0 + 5.0 * pNoise(vec3(al * 0.8, ac * 4.0, tone * 3.0)));
    shade *= (0.84 + 0.24 * tone) * (0.94 + 0.06 * rings) * (0.95 + 0.1 * grain) * (1.0 - 0.55 * joint);
    base = mix(base, vec3(0.085, 0.085, 0.095), iron * 0.92);
    pHgt = 0.012 * raised - 0.004 * joint + 0.004 * iron;
    if (cutFace) { shade = 0.95 + 0.05 * rings; pHgt = 0.0; }
  } else if (pat < 22.5) {                                  // round masonry (22): coursed rubble around the Y axis
    float rad = length(lp.xz), ang = atan(lp.z, lp.x);
    float n1 = pNoise(lp * 3.1);
    if (cutFace) {
      shade = 0.9 + 0.14 * pHash(floor(lp * 90.0));
    } else {
      bool cap = nl.y > 0.7;                                // top of the wall: capstones, radial joints only
      float v = lp.y / 0.18, row = cap ? 50.0 : floor(v), fy = fract(v);
      float per = cap ? 2.2 : 3.3;                          // stones per radian
      float u = ang * per + 0.5 * mod(row, 2.0) + pHash(vec3(row, 2.0, 1.0));
      float fx = fract(u), id = pHash(vec3(floor(u), row, 9.0));
      float aa = fwidth(lp.y) + fwidth(ang) * rad;
      float ed = min(fx, 1.0 - fx) * rad / per;
      if (!cap) ed = min(ed, min(fy, 1.0 - fy) * 0.18);
      float mortar = 1.0 - smoothstep(0.006, 0.014 + aa, ed);
      mortar *= 1.0 - smoothstep(0.02, 0.06, aa);          // joints melt into the wall tone far away
      shade = (0.8 + 0.3 * id) * (0.88 + 0.22 * n1);
      base *= mix(vec3(1.0), vec3(1.08, 0.98, 0.88), smoothstep(0.6, 0.95, id));     // the odd warm stone
      base = mix(base, vec3(0.34, 0.33, 0.3), mortar * 0.85);
      base = mix(base, vec3(0.2, 0.27, 0.1), smoothstep(0.5, 0.8, n1 + 0.5 * mortar) * (1.0 - smoothstep(0.05, 0.7, lp.y)) * 0.7);   // moss at the foot
      shade = mix(shade, 0.8, mortar);
      float sp = pHash(floor(lp * 70.0));
      shade *= 1.0 + 0.08 * step(0.9, sp) - 0.08 * step(sp, 0.07);
      pHgt = (0.004 + 0.006 * id) * (1.0 - mortar);
    }
  } else if (pat < 23.5) {                                  // canvas (23): billows down the slope (z), weave, stains
    float fold = sin(lp.x * 10.0 + 2.5 * pNoise(vec3(lp.x * 1.4, 1.0, lp.z * 1.1)));
    float st = pNoise(vec3(lp.x * 0.9, 3.0, lp.z * 2.2));
    shade = 0.93 + 0.06 * fold + 0.08 * (pNoise(lp * 3.3) - 0.5);
    base = mix(base, base * vec3(0.84, 0.8, 0.7), smoothstep(0.5, 0.85, st) * 0.55);   // rain streaks
#ifdef PIECE_HQ
    shade *= 0.95 + 0.1 * pNoise(lp * vec3(140.0, 60.0, 140.0));             // weave
#endif
    pHgt = 0.008 * fold;
    aoK = 0.5;
  } else if (pat < 24.5) {                                  // barrel (24): staves, iron hoops, boarded lid
    float rad = length(lp.xz), ang = atan(lp.z, lp.x);
    float joint, tone;
    if (cutFace) { joint = 0.0; tone = 0.5; }
    else if (abs(nl.y) > 0.8) {                             // lid: boards
      float t = lp.x / 0.09;
      joint = pLine(min(fract(t), 1.0 - fract(t)) * 0.09, 0.004, fwidth(lp.x));
      tone = pHash(vec3(floor(t), 3.0, 1.0));
    } else {
      float t = ang * 2.228;                                // 14 staves
      joint = pLine(min(fract(t), 1.0 - fract(t)) * rad * 0.449, 0.004, fwidth(ang) * rad);
      tone = pHash(vec3(floor(t), 5.0, 1.0));
      float hy = abs(bp.y);
      float hoop = step(0.25, hy) * step(hy, 0.315) + step(0.075, hy) * step(hy, 0.115);
      base = mix(base, vec3(0.1, 0.1, 0.11), hoop * 0.9);
      joint *= 1.0 - hoop;
      pHgt = 0.006 * hoop;
    }
    float grain = pNoise(vec3(lp.xz * 40.0, lp.y * 2.0 + tone * 5.0));
    shade = (0.84 + 0.24 * tone) * (0.94 + 0.12 * grain) * (1.0 - 0.55 * joint);
    pHgt -= 0.004 * joint;
  } else if (pat < 25.5) {                                  // cart wheel (25): felloe, ten spokes, hub; iron tyre on the tread
    float rad = length(bp.xz), ang = atan(bp.z, bp.x);
    float grain = pNoise(vec3(bp.xz * 30.0, 1.0));
    if (cutFace) { shade = 0.95 + 0.1 * grain; }
    else if (abs(nl.y) > 0.7) {
      float aa = fwidth(rad) + 1e-4;
      float fa = abs(fract(ang * 1.5915 + 0.5) - 0.5) * rad * 0.6283;        // distance from the nearest spoke's centre line
      float spoke = 1.0 - smoothstep(0.02 - aa, 0.02 + aa, fa);
      float hub = 1.0 - smoothstep(0.085 - aa, 0.085 + aa, rad);
      float felloe = smoothstep(0.335 - aa, 0.335 + aa, rad);
      float wood = max(max(spoke, hub), felloe);
      shade = mix(0.22, 0.86 + 0.2 * grain, wood);         // between the spokes: the dark of the gap
      shade *= 1.0 - 0.45 * pLine(abs(rad - 0.335), 0.005, aa) - 0.5 * pLine(abs(rad - 0.085), 0.005, aa) * (1.0 - hub * 0.5);
      base = mix(base, vec3(0.1, 0.1, 0.11), (1.0 - smoothstep(0.03 - aa, 0.03 + aa, rad)) * 0.9);   // axle pin
      base = mix(base * vec3(0.5, 0.55, 0.7), base, wood);
      pHgt = 0.012 * wood;
    } else {
      base = mix(base, vec3(0.11, 0.11, 0.12), 0.88);      // iron tyre
      shade = 0.9 + 0.2 * grain;
    }
  } else if (pat < 26.5) {                                  // rope (26): twisted strands along the long axis
    vec3 hh = isBox ? vPHalf : vec3(0.0, 1.0, 0.0);
    float al = hh.x >= hh.y && hh.x >= hh.z ? bp.x : (hh.z >= hh.y ? bp.z : bp.y);
    float tw = fract(al * 16.0 + (bp.x + bp.y + bp.z - al) * 14.0);
    shade = 0.7 + 0.42 * abs(tw * 2.0 - 1.0);
    shade *= 0.92 + 0.16 * pNoise(lp * 60.0);
    aoK = 0.0;
  } else if (pat > 27.5) {                                  // gore G8: flesh (28) muscle bundles + fat marbling, organ (29)
    if (pat < 28.5) {
      if (cutFace) {
        float cellN = pNoise(lp * 38.0);
        float fib = pNoise(vec3(lp.x * 90.0, lp.y * 12.0, lp.z * 90.0));
        float fat = smoothstep(0.6, 0.68, pNoise(lp * 8.0 + 3.1));
        float sheath = smoothstep(0.47, 0.5, cellN) * (1.0 - smoothstep(0.5, 0.53, cellN));   // fascia between bundles
        base = base * (0.78 + 0.32 * cellN) * (0.9 + 0.16 * fib);
        base = mix(base, vec3(0.62, 0.42, 0.4), sheath * 0.5);
        base = mix(base, vec3(0.93, 0.85, 0.7), fat * 0.85);
      } else {
        shade = 0.82 + 0.22 * pNoise(lp * 11.0);                // hide: mottled, slightly furred tone
        base = mix(base, base * vec3(0.75, 0.7, 0.68), smoothstep(0.55, 0.8, pNoise(lp * 3.0)));
      }
    } else {
      float m = pNoise(lp * 7.0);
      base *= 0.78 + 0.38 * m;
      base = mix(base, base * vec3(1.25, 0.8, 0.8), smoothstep(0.6, 0.75, pNoise(lp * 19.0)) * 0.5);   // vessels
      shade = 0.94 + 0.1 * pNoise(lp * 30.0);
    }
    aoK = 0.0;
  } else {                                                  // fluted column (27): flutes around the Y axis, weathered
    float ang = atan(lp.z, lp.x);
    float n1 = pNoise(lp * 2.7);
    shade = 0.84 + 0.24 * n1;
    float sp = pHash(floor(lp * 70.0));
    shade *= 1.0 + 0.10 * step(0.9, sp) - 0.10 * step(sp, 0.07);
    if (!cutFace && abs(nl.y) < 0.6) {
      float fl = cos(ang * 18.0);
      float det = 1.0 - smoothstep(0.5, 2.0, fwidth(ang) * 18.0);
      shade *= 1.0 + 0.13 * fl * det;
      pHgt = 0.012 * fl * det;
      float streak = smoothstep(0.55, 0.85, pNoise(vec3(ang * 4.0, lp.y * 0.5, 2.0)));
      base = mix(base, base * vec3(0.78, 0.8, 0.72), streak * 0.6);          // rain streaks down the shaft
    }
  }
  // faux ambient occlusion: darken near box edges / corners (distance to the nearest edge on this face)
  if (isBox && !cutFace && aoK > 0.0) {
    vec3 e = vPHalf - abs(bp);
    float mn = min(e.x, min(e.y, e.z)); float mx = max(e.x, max(e.y, e.z));
    float mid = e.x + e.y + e.z - mn - mx;
    float ao = mix(0.6, 1.0, smoothstep(0.0, 0.08, mid));
#ifdef PIECE_HQ
    ao *= mix(0.86, 1.0, smoothstep(0.0, 0.4, mid));
    ao *= 1.0 + 0.12 * (1.0 - smoothstep(0.0, 0.012, mid));  // thin bright bevel catching the light
#endif
    shade *= mix(1.0, ao, aoK);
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
  // charring: black crackled crust (a charred light source goes out)
  float charA = vPState.w;
  if (charA > 0.0) {
    float cn = pNoise(lp * 8.0);
    base = mix(base, vec3(0.03, 0.025, 0.022), clamp(charA * (0.8 + 0.35 * cn), 0.0, 0.97));
    pEmis *= 1.0 - charA;
  }
  diffuseColor.rgb = base * shade;
}
`;
// Bump lighting from the pattern's relief pHgt (metres): the surface gradient from screen-space derivatives
// (Mikkelsen's unparametrised bump mapping), so furrows / leaf sprays / bedding catch the sun on their flat facets.
// The gradient is taken in the plane of the triangle itself (geometric normal from the position derivatives), not
// around the bent shading normal of a rounded leaf mass: that one can stand almost edge-on to its triangle, and the
// determinant then flips sign from pixel quad to pixel quad (dark speckle). It is clamped (a groove or step narrower
// than a pixel cannot black out a quad) and fades out at grazing angles (a quad there spans a long strip of surface).
const FRAG_BUMP = /* glsl */`
{
  vec2 dH = vec2(dFdx(pHgt), dFdy(pHgt));
  vec3 sx = dFdx(-vViewPosition), sy = dFdy(-vViewPosition);
  if (dH.x != 0.0 || dH.y != 0.0) {                       // flat patterns (most masonry, plaster...) skip it
    vec3 ng = cross(sx, sy);                              // triangle normal * pixel footprint area
    float a2 = max(dot(ng, ng), 1e-28);
    vec3 bg = (dH.x * cross(sy, ng) + dH.y * cross(ng, sx)) / a2;          // relief slope along the triangle
    float fv = dot(ng, vViewPosition);
    float face2 = fv * fv / (a2 * max(dot(vViewPosition, vViewPosition), 1e-12));   // cos^2 of the view angle
    bg *= min(1.0, 0.6 * inversesqrt(max(dot(bg, bg), 1e-12))) * smoothstep(0.01, 0.2, face2);
    normal = normalize(normal - bg);
  }
}
`;
const FRAG_EMISSIVE = /* glsl */`
totalEmissiveRadiance += pEmis;
if (vPGlow > 0.001) {
  float fl = 0.75 + 0.25 * sin(uPieceTime * 9.0 + dot(vPLocal, vec3(7.1, 3.3, 5.7)));
  float n = pNoise(vPLocal * 8.0 + vec3(0.0, uPieceTime * 0.35, 0.0));
  float crack = 1.0 - smoothstep(0.015, 0.11, abs(n - 0.5));
  totalEmissiveRadiance += vec3(1.0, 0.32, 0.05) * vPGlow * (0.2 + 1.8 * crack) * fl;
}
`;

// Light-source glows (lanterns): one InstancedMesh of additive quads, two per glow: a camera-facing halo around the
// lantern and a warm pool of light on the ground below it (only while the lantern still hangs in its static slot).
// Strength follows the mood's light level (0 in daylight: no instances drawn), with a slow candle flicker.
const GLOW_MAX = 64;
const GLOW_VS = /* glsl */`
attribute vec4 aGlow;     // x kind (0 halo, 1 ground pool), y seed, z radius (m), w strength
attribute vec3 aCol;
uniform float uK;
uniform float uTime;
varying vec2 vQ;
varying vec3 vCol;
varying float vKind;
varying float vDepth;
void main() {
  vQ = position.xy;
  float fl = 0.9 + 0.06 * sin(uTime * 11.0 + aGlow.y * 40.0) + 0.04 * sin(uTime * 23.0 + aGlow.y * 17.0);
  vCol = aCol * aGlow.w * uK * fl;
  vKind = aGlow.x;
  vec4 mv;
  if (aGlow.x < 0.5) {
    mv = modelViewMatrix * (instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0));
    mv.xyz += normalize(-mv.xyz) * min(0.35, 0.5 * length(mv.xyz));   // in front of the lantern box
    mv.xy += position.xy * aGlow.z;
  } else {
    mv = modelViewMatrix * (instanceMatrix * vec4(position.x * aGlow.z, 0.0, position.y * aGlow.z, 1.0));
  }
  vDepth = -mv.z;
  gl_Position = projectionMatrix * mv;
}`;
const GLOW_FS = /* glsl */`
uniform float fogNear;
uniform float fogFar;
varying vec2 vQ;
varying vec3 vCol;
varying float vKind;
varying float vDepth;
void main() {
  float r2 = dot(vQ, vQ);
  if (r2 > 1.0) discard;
  float a;
  if (vKind < 0.5) a = exp(-r2 * 4.0) * 0.45 + exp(-r2 * 22.0) * 0.55;
  else { float f = 1.0 - r2; a = f * (0.25 + 0.75 * f * f); }
  a *= 1.0 - smoothstep(fogNear, fogFar, vDepth);
  gl_FragColor = vec4(vCol * a, 1.0);
}`;

function makePieceMaterial(hq, uTime) {
  const mat = new THREE.MeshLambertMaterial({ vertexColors: true });
  mat.name = 'pieces';
  mat.onBeforeCompile = (shader) => {
    shader.uniforms.uPieceTime = uTime;
    const def = hq ? '#define PIECE_HQ\n' : '';
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', `#include <common>\n${VERT_PARS}`)
      .replace('#include <color_vertex>', `#include <color_vertex>\n${VERT_COLOR}`)
      .replace('#include <batching_vertex>', `#include <batching_vertex>\n${VERT_BATCH}`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>\n${VERT_BEGIN}`);
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', `${def}#include <common>\n${FRAG_PARS}`)
      .replace('#include <color_fragment>', `#include <color_fragment>\n${FRAG_COLOR}`)
      .replace('#include <normal_fragment_maps>', `#include <normal_fragment_maps>\n${FRAG_BUMP}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>\n${FRAG_EMISSIVE}`);
  };
  mat.customProgramCacheKey = () => (hq ? 'magia-pieces-v2-hq' : 'magia-pieces-v2');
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
    // instance matrices carry the pattern origin in their bottom row: never derive bounds from them
    bm.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 1e4);
    bm.boundingBox = new THREE.Box3(new THREE.Vector3(-1e4, -1e4, -1e4), new THREE.Vector3(1e4, 1e4, 1e4));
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
    // ring of recently removed pieces: [x y z qx qy qz qw patO.xyz] (a cut / shatter child inherits its parent's pattern frame)
    this._rm = new Float64Array(REMOVED_RING * 10);
    this._rmMat = new Array(REMOVED_RING).fill(null);
    this._rmHead = 0; this._rmN = 0;
    this.glows = [];                       // [{ piece, halo, pool, strength, seed }]
    this._glowDirty = false;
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
    this._initGlow(scene);
    try {
      this.multiDraw = !!this.game.renderer?.extensions?.has?.('WEBGL_multi_draw');
      if (!this.multiDraw) console.warn('[pieces] WEBGL_multi_draw missing: BatchedMesh falls back to one draw per piece');
    } catch (e) { /* ignore */ }
  }

  _initGlow(scene) {
    const geo = new THREE.PlaneGeometry(2, 2);
    geo.deleteAttribute('normal'); geo.deleteAttribute('uv');
    this._glowData = new THREE.InstancedBufferAttribute(new Float32Array(GLOW_MAX * 4), 4);
    this._glowCol = new THREE.InstancedBufferAttribute(new Float32Array(GLOW_MAX * 3), 3);
    geo.setAttribute('aGlow', this._glowData);
    geo.setAttribute('aCol', this._glowCol);
    const mat = new THREE.ShaderMaterial({
      vertexShader: GLOW_VS, fragmentShader: GLOW_FS,
      uniforms: THREE.UniformsUtils.merge([THREE.UniformsLib.fog, { uK: { value: 0 } }]),
      transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, fog: true,
      polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -4,
    });
    mat.uniforms.uTime = this.uTime;
    mat.name = 'piece-glow';
    const mesh = this.glowMesh = new THREE.InstancedMesh(geo, mat, GLOW_MAX);
    mesh.name = 'piece-glow';
    mesh.count = 0; mesh.frustumCulled = false; mesh.renderOrder = 6;
    mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this._glowN = 0;
    // per frame (per eye): strength from the mood's light level; no instances in daylight (zero GPU work)
    mesh.onBeforeRender = () => {
      if (this._glowDirty) this._rebuildGlow();
      const k = this._glowLevel();
      mat.uniforms.uK.value = k;
      mesh.count = k > 0.01 ? this._glowN : 0;
    };
    scene.add(mesh);
  }

  /** 0 in daylight .. 1 at night, from the sky's hemisphere + sun light (same measure as the emissive shader). */
  _glowLevel() {
    const sky = this.game.sky, h = sky && sky.hemi, sun = sky && sky.sun;
    if (!h || !sun || !h.color || !sun.color) return 0.5;
    const amb = lum(h.color) * h.intensity + 0.5 * lum(sun.color) * sun.intensity;
    const k = Math.min(1, Math.max(0, (2.5 - amb) / 1.9));
    return k * k * (3 - 2 * k);
  }

  /**
   * Light-source glow for a piece (a lantern): halo radius, ground pool radius (0 = none), strength. The glow follows
   * the piece; the ground pool shows only while the piece is in the static batch; removing the piece removes it.
   */
  addGlow(piece, opts = {}) {
    if (!piece || piece.glowRec || this.glows.length * 2 + 2 > GLOW_MAX) return;
    const rec = { piece, halo: opts.halo ?? 0.75, pool: opts.pool ?? 3.6, strength: opts.strength ?? 1, seed: Math.random() };
    piece.glowRec = rec;
    this.glows.push(rec);
    this._glowDirty = true;
  }

  _rebuildGlow() {
    this._glowDirty = false;
    const mesh = this.glowMesh, t = this.game.terrain;
    let n = 0;
    // (allocation-free: a glowing piece that moves re-runs this every frame)
    for (const g of this.glows) {
      const p = g.piece;
      _m.makeTranslation(p.position.x, p.position.y, p.position.z);
      n = this._putGlow(n, 0, g, g.halo, 0.9 * g.strength);
      if (g.pool > 0 && p.rb === 0 && t && t.heightAt) {
        const x = p.position.x, z = p.position.z, e = 0.6;
        const hx = t.heightAt(x + e, z) - t.heightAt(x - e, z), hz = t.heightAt(x, z + e) - t.heightAt(x, z - e);
        _v.set(-hx, 2 * e, -hz).normalize();
        _q.setFromUnitVectors(_UP, _v);
        _s.set(1, 1, 1);
        _m.compose(_v.set(x, t.heightAt(x, z) + 0.05, z), _q, _s);
        n = this._putGlow(n, 1, g, g.pool, 0.42 * g.strength);
      }
    }
    this._glowN = n;
    this._glowData.needsUpdate = true; this._glowCol.needsUpdate = true;
    mesh.instanceMatrix.needsUpdate = true;
  }

  /** Write glow instance n (kind 0 = halo, 1 = ground pool) at matrix _m; returns n + 1. */
  _putGlow(n, kind, g, rad, str) {
    const d = this._glowData.array, cl = this._glowCol.array, c = g.piece.color, m = Math.max(c.r, c.g, c.b, 1e-3);
    d[n * 4] = kind; d[n * 4 + 1] = g.seed; d[n * 4 + 2] = rad; d[n * 4 + 3] = str;
    cl[n * 3] = c.r / m; cl[n * 3 + 1] = c.g / m; cl[n * 3 + 2] = c.b / m;
    this.glowMesh.setMatrixAt(n, _m);
    return n + 1;
  }

  _dropGlow(piece) {
    const i = this.glows.indexOf(piece.glowRec);
    if (i >= 0) { this.glows[i] = this.glows[this.glows.length - 1]; this.glows.pop(); }
    piece.glowRec = null;
    this._glowDirty = true;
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
    if (!piece.patO) this._initPattern(piece);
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
    this._remember(piece);
    if (piece.glowRec) this._dropGlow(piece);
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

  /**
   * Pattern origin of a piece (its procedural surface pattern is evaluated at piece-local position + origin, in the
   * piece's own axes). Builders use it to share one pattern frame between neighbouring pieces: e.g. pass
   * R^-1 * (piece centre - anchor) for every piece of a roof side so the courses run on across slab joints.
   * Cut / shattered children inherit the frame automatically.
   */
  setPatternOrigin(piece, x, y, z) {
    const o = piece.patO || (piece.patO = [0, 0, 0]);
    o[0] = x; o[1] = y; o[2] = z;
    this.setMatrix(piece);
  }

  /** Default pattern frame: hull = the frame its points were given in (a cut child: its parent's); ice = world. */
  _initPattern(piece) {
    const o = piece.patO = [0, 0, 0];
    if (piece.shapeKind === 'hull') {
      const sh = piece.shape, ox = sh.ox || 0, oy = sh.oy || 0, oz = sh.oz || 0;
      o[0] = ox; o[1] = oy; o[2] = oz;
      const q = piece.quaternion, P = piece.position, r = this._rm;
      for (let k = 0; k < this._rmN; k++) {
        const i = (this._rmHead - 1 - k + REMOVED_RING) % REMOVED_RING, j = i * 10;
        if (this._rmMat[i] !== piece.material) continue;
        if (Math.abs(r[j + 3] - q.x) + Math.abs(r[j + 4] - q.y) + Math.abs(r[j + 5] - q.z) + Math.abs(r[j + 6] - q.w) > 1e-6) continue;
        _v.set(ox, oy, oz).applyQuaternion(_q.set(r[j + 3], r[j + 4], r[j + 5], r[j + 6]));
        if (Math.abs(r[j] + _v.x - P.x) + Math.abs(r[j + 1] + _v.y - P.y) + Math.abs(r[j + 2] + _v.z - P.z) > 2e-3) continue;
        o[0] = r[j + 7] + ox; o[1] = r[j + 8] + oy; o[2] = r[j + 9] + oz;
        break;
      }
    } else if (piece.material.pattern === PATTERN.ICE && piece.static) {
      // ice sheets / walls (frozen water tiles): world-anchored cracks run on across neighbouring pieces
      _v.copy(piece.position).applyQuaternion(_q.copy(piece.quaternion).invert());
      o[0] = _v.x; o[1] = _v.y; o[2] = _v.z;
    }
  }

  _remember(p) {
    const i = this._rmHead, j = i * 10, r = this._rm, q = p.quaternion, o = p.patO;
    r[j] = p.position.x; r[j + 1] = p.position.y; r[j + 2] = p.position.z;
    r[j + 3] = q.x; r[j + 4] = q.y; r[j + 5] = q.z; r[j + 6] = q.w;
    r[j + 7] = o ? o[0] : 0; r[j + 8] = o ? o[1] : 0; r[j + 9] = o ? o[2] : 0;
    this._rmMat[i] = p.material;
    this._rmHead = (i + 1) % REMOVED_RING;
    if (this._rmN < REMOVED_RING) this._rmN++;
  }

  /** Re-upload a hull piece's geometry (shape changed in place). */
  refreshShape(piece) {
    if (piece.rb < 0 || piece.rs < 0) return;
    this._writeHull(this.batches[piece.rb], piece.rs, piece);
  }

  _writeHull(b, slot, piece) {
    const sh = piece.shape;
    const n = renderVerts(sh);                               // hull faces + render-only decoration (Convex.setDeco)
    let g = this._staging.get(n);
    if (!g) {
      g = new THREE.BufferGeometry();
      g.setAttribute('position', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      g.setAttribute('normal', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      g.setAttribute('color', new THREE.Float32BufferAttribute(new Float32Array(n * 3), 3));
      this._staging.set(n, g);
    }
    // cut faces: the material's cut colour, pulled toward the piece's own colour (more so for a differently tinted
    // piece) so tinted variants keep their hue and pale variants do not turn white
    const c = piece.color, m = piece.material, cc = m.cutColor, mc = m.color;
    const k = Math.min(1.35, Math.max(0.85, lum(cc) / Math.max(lum(mc), 0.01)));
    const sc = Math.max(c.r + c.g + c.b, 1e-3), sm = Math.max(mc.r + mc.g + mc.b, 1e-3);
    const d = Math.abs(c.r / sc - mc.r / sm) + Math.abs(c.g / sc - mc.g / sm) + Math.abs(c.b / sc - mc.b / sm);
    const t = Math.min(1, Math.max(0, (d - 0.04) / 0.12)), w = 0.35 + 0.65 * t * t * (3 - 2 * t);
    let cr = (cc.r + (c.r * k - cc.r) * w) / Math.max(c.r, 0.02);
    let cg = (cc.g + (c.g * k - cc.g) * w) / Math.max(c.g, 0.02);
    let cb = (cc.b + (c.b * k - cc.b) * w) / Math.max(c.b, 0.02);
    if (Math.abs(cr - 1) + Math.abs(cg - 1) + Math.abs(cb - 1) < 0.03) { cr *= 1.03; cg *= 1.03; cb *= 1.03; }   // keep cut faces flagged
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
    const o = piece.patO;
    if (o) { const e = _m.elements; e[3] = o[0]; e[7] = o[1]; e[11] = o[2]; }   // pattern origin (see header)
    this.batches[piece.rb].mesh.setMatrixAt(piece.ri, _m);
    if (piece.glowRec) this._glowDirty = true;
  }

  /** Write instance colour + packed state (pattern, box flag, frost, char, glow). */
  setColor(piece) {
    if (piece.rb < 0) return;
    const c = piece.color;
    const frostQ = Math.min(7, Math.round(piece.frozen * 7));
    const charQ = Math.min(7, Math.round(piece.char * 7));
    const glow = Math.min(0.95, Math.max(0, piece.burning * 0.95));
    const a = piece.pat + (piece.shapeKind === 'box' ? 32 : 0) + 64 * frostQ + 512 * charQ + glow;
    _c4.set(c.r, c.g, c.b, a);
    this.batches[piece.rb].mesh.setColorAt(piece.ri, _c4);
  }

  clear() {
    for (const g of this.glows) g.piece.glowRec = null;
    this.glows.length = 0; this._glowDirty = true;
    this._rmN = 0;
    for (const b of this.batches) {
      for (let i = 0; i < b.instances; i++) b.mesh.setVisibleAt(i, false);
      b.nFreeInst = b.instances;
      for (let i = 0; i < b.instances; i++) b.freeInst[b.instances - 1 - i] = i;
      b.nFreeSlot = b.slots;
      for (let i = 0; i < b.slots; i++) b.freeSlot[b.slots - 1 - i] = i;
    }
  }
}
