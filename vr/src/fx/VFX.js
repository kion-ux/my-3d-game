// Generic world-space VFX primitives (docs/CONTRACTS.md §9). Everything is pooled and batched:
//   ribbons  (lightning beams + lasers + projectile/blade trails) ... 1 draw call (merged dynamic geometry)
//   rings    (expanding shockwaves) ............................... 1 draw call (InstancedMesh, annulus shader)
//   runes    (rotating magic circles, canvas atlas) ............... 1 draw call (InstancedMesh, 2 layers each)
//   telegraphs (terrain-conforming danger markers) ................ 1 draw call (merged geometry, uniform arrays)
//   floatText (damage numbers / short words, glyph atlas) ......... 1 draw call (instanced glyph quads)
//   flash -> particles.flash (shares the additive particle draw call); light -> 3 fixed PointLights.
// Each batch is hidden (0 draw calls) while empty.
//
// API: beam(from, to, {color, width, life, jagged, segments, branches}) · trail({color, width, life, core}) ->
//   {push(pos), end(), alive} · ring(pos, normal|null, {color, radius, life, width}) ·
//   runeCircle(pos, normal, radius, life, color) -> {kill(), alive, setPosition(v)} · flash(pos, color, radius, life) ·
//   light(pos, color, intensity, life) · telegraph(pos, radius, life, color) -> {kill(), alive} ·
//   floatText(pos, text, color, size) · update(dt, realDt) · clear() · stats()
import * as THREE from 'three';

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _t = new THREE.Vector3();
const _side = new THREE.Vector3(), _prevSide = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _m = new THREE.Matrix4(), _s = new THREE.Vector3();
const _c = new THREE.Color();
const Z_AXIS = new THREE.Vector3(0, 0, 1), UP = new THREE.Vector3(0, 1, 0);
const TAU = Math.PI * 2;
const rnd = (a, b) => a + (b - a) * Math.random();
const setColor = (out, c) => (c && c.isColor ? out.copy(c) : out.set(c ?? 0xffffff));

// ===================================================================================== ribbons
const MAX_RIBBONS = 48;          // slots shared by beams (main + branches) and trails
const MP = 24;                   // max points per ribbon
const MAX_BEAMS = 14;
const MAX_TRAILS = 28;

const RIBBON_VS = /* glsl */`
attribute vec4 aColor;
attribute vec3 aUvw;      // u along, v across (-1..1), core strength
varying vec4 vColor;
varying vec3 vUvw;
void main() {
  vColor = aColor; vUvw = aUvw;
  gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
}`;
const RIBBON_FS = /* glsl */`
varying vec4 vColor;
varying vec3 vUvw;
void main() {
  float v = abs(vUvw.y);
  float glow = 1.0 - v; glow *= glow;
  float core = exp(-v * v * 26.0) * vUvw.z;
  vec3 col = vColor.rgb * glow * 1.25 + vec3(1.0, 0.98, 0.95) * core;
  gl_FragColor = vec4(col, vColor.a * min(1.0, glow * 1.6 + core));
  #include <colorspace_fragment>
}`;

class RibbonSlot {
  constructor(index) {
    this.index = index;
    this.active = false;
    this.n = 0;
    this.pts = new Float32Array(MP * 3);
    this.w = new Float32Array(MP);
    this.al = new Float32Array(MP);
    this.r = 1; this.g = 1; this.b = 1;
    this.core = 0.8;
    this.owner = null;
  }
  setPoint(j, x, y, z, w, a) { const k = j * 3; this.pts[k] = x; this.pts[k + 1] = y; this.pts[k + 2] = z; this.w[j] = w; this.al[j] = a; }
}

class Ribbons {
  constructor() {
    const NV = MAX_RIBBONS * MP * 2;
    this.pos = new Float32Array(NV * 3);
    this.col = new Float32Array(NV * 4);
    this.uvw = new Float32Array(NV * 3);
    const idx = new Uint16Array(MAX_RIBBONS * (MP - 1) * 6);
    let k = 0;
    for (let s = 0; s < MAX_RIBBONS; s++) for (let j = 0; j < MP - 1; j++) {
      const a = (s * MP + j) * 2;
      idx[k++] = a; idx[k++] = a + 1; idx[k++] = a + 2;
      idx[k++] = a + 1; idx[k++] = a + 3; idx[k++] = a + 2;
    }
    const g = new THREE.BufferGeometry();
    this.aPos = new THREE.BufferAttribute(this.pos, 3).setUsage(THREE.DynamicDrawUsage);
    this.aCol = new THREE.BufferAttribute(this.col, 4).setUsage(THREE.DynamicDrawUsage);
    this.aUvw = new THREE.BufferAttribute(this.uvw, 3).setUsage(THREE.DynamicDrawUsage);
    this._attrs = [this.aPos, this.aCol, this.aUvw];   // cached for build(): no per-frame array literals
    g.setAttribute('position', this.aPos); g.setAttribute('aColor', this.aCol); g.setAttribute('aUvw', this.aUvw);
    g.setIndex(new THREE.BufferAttribute(idx, 1));
    g.setDrawRange(0, 0);
    this.geometry = g;
    this.material = new THREE.ShaderMaterial({
      name: 'fx-ribbons', vertexShader: RIBBON_VS, fragmentShader: RIBBON_FS,
      blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, depthTest: true, side: THREE.DoubleSide, fog: false,
    });
    this.mesh = new THREE.Mesh(g, this.material);
    this.mesh.name = 'fx-ribbons';
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.renderOrder = 14;
    this.mesh.visible = false;
    this.slots = [];
    for (let i = 0; i < MAX_RIBBONS; i++) this.slots.push(new RibbonSlot(i));
    this.free = this.slots.slice().reverse();
    this.activeCount = 0;
  }

  acquire(owner) {
    const s = this.free.pop();
    if (!s) return null;
    s.active = true; s.n = 0; s.owner = owner;
    return s;
  }

  release(s) {
    if (!s || !s.active) return;
    s.active = false; s.n = 0; s.owner = null;
    this.free.push(s);
  }

  /** Rebuild the camera-facing strip vertices of every active slot (packed), set the draw range. */
  build(eye) {
    const P = this.pos, C = this.col, U = this.uvw;
    let packed = 0;
    for (let si = 0; si < MAX_RIBBONS; si++) {
      const s = this.slots[si];
      if (!s.active || s.n < 2) continue;
      const base = packed * MP * 2;
      const n = s.n, pts = s.pts;
      _prevSide.set(0, 0, 0);
      for (let j = 0; j < MP; j++) {
        const jj = j < n ? j : n - 1;
        const k = jj * 3;
        const x = pts[k], y = pts[k + 1], z = pts[k + 2];
        // tangent: central difference
        const a = (jj > 0 ? jj - 1 : 0) * 3, b = (jj < n - 1 ? jj + 1 : n - 1) * 3;
        _t.set(pts[b] - pts[a], pts[b + 1] - pts[a + 1], pts[b + 2] - pts[a + 2]);
        _v.set(eye.x - x, eye.y - y, eye.z - z);
        _side.crossVectors(_t, _v);
        const l = _side.length();
        if (l > 1e-6) _side.multiplyScalar(1 / l); else _side.copy(_prevSide);
        _prevSide.copy(_side);
        const hw = j < n ? s.w[jj] * 0.5 : 0, al = j < n ? s.al[jj] : 0;
        const v0 = (base + j * 2) * 3, v1 = v0 + 3;
        P[v0] = x - _side.x * hw; P[v0 + 1] = y - _side.y * hw; P[v0 + 2] = z - _side.z * hw;
        P[v1] = x + _side.x * hw; P[v1 + 1] = y + _side.y * hw; P[v1 + 2] = z + _side.z * hw;
        const c0 = (base + j * 2) * 4, c1 = c0 + 4;
        C[c0] = C[c1] = s.r; C[c0 + 1] = C[c1 + 1] = s.g; C[c0 + 2] = C[c1 + 2] = s.b; C[c0 + 3] = C[c1 + 3] = al;
        const u = n > 1 ? jj / (n - 1) : 0;
        U[v0] = U[v1] = u; U[v0 + 1] = -1; U[v1 + 1] = 1; U[v0 + 2] = U[v1 + 2] = s.core;
      }
      packed++;
    }
    this.activeCount = packed;
    this.geometry.setDrawRange(0, packed * (MP - 1) * 6);
    this.mesh.visible = packed > 0;
    if (packed > 0) {
      const nv = packed * MP * 2;
      for (const attr of this._attrs) {
        attr.clearUpdateRanges(); attr.addUpdateRange(0, nv * attr.itemSize); attr.needsUpdate = true;
      }
    }
  }
}

/** Lightning / laser beam (owns 1..3 ribbon slots). */
class Beam {
  constructor() {
    this.active = false;
    this.from = new THREE.Vector3(); this.to = new THREE.Vector3();
    this.color = new THREE.Color();
    this.slots = [null, null, null];
    this.age = 0; this.life = 0.2; this.width = 0.25; this.jagged = true; this.segments = 16;
    this.regen = 0; this.flicker = 1; this.branches = 2; this.spawnOrder = 0;
  }
}

/** Ribbon trail state (the public handle wraps it with a generation check). */
class TrailState {
  constructor() {
    this.active = false;
    this.slot = null;
    this.gen = 0;
    this.times = new Float32Array(MP);
    this.color = new THREE.Color();
    this.width = 0.15; this.life = 0.3; this.core = 0.5; this.alpha = 1;
    this.ended = false;
    this.lastPush = 0;
  }
}

// ===================================================================================== rings
const MAX_RINGS = 16;
const RING_VS = /* glsl */`
attribute vec4 aRingCol;
attribute float aRingInner;
varying vec4 vCol;
varying float vEdge;
void main() {
  float outer = step(0.75, length(position.xy));
  vec2 dir = normalize(position.xy);
  vec3 p = vec3(dir * mix(aRingInner, 1.0, outer), 0.0);
  vEdge = outer;
  vCol = aRingCol;
  gl_Position = projectionMatrix * modelViewMatrix * instanceMatrix * vec4(p, 1.0);
}`;
const RING_FS = /* glsl */`
varying vec4 vCol;
varying float vEdge;
void main() {
  float e = vEdge;
  float a = pow(e, 1.8) * (1.0 - smoothstep(0.8, 1.0, e)) * 2.2 + e * 0.15;
  vec3 col = mix(vCol.rgb, vec3(1.0), smoothstep(0.55, 0.8, e) * (1.0 - smoothstep(0.8, 1.0, e)) * 0.5);
  gl_FragColor = vec4(col, a * vCol.a);
  #include <colorspace_fragment>
}`;

// ===================================================================================== runes
const MAX_RUNES = 6;
const RUNE_VS = /* glsl */`
attribute vec4 aRuneCol;
attribute float aLayer;
varying vec4 vCol;
varying vec2 vUv;
varying vec2 vP;
varying float vLayer;
void main() {
  vCol = aRuneCol; vLayer = aLayer;
  vUv = vec2(uv.x * 0.5 + aLayer * 0.5, uv.y);
  vP = uv * 2.0 - 1.0;
  gl_Position = projectionMatrix * modelViewMatrix * instanceMatrix * vec4(position, 1.0);
}`;
const RUNE_FS = /* glsl */`
uniform sampler2D uMap;
varying vec4 vCol;
varying vec2 vUv;
varying vec2 vP;
varying float vLayer;
void main() {
  float r = length(vP);
  if (r > 1.0) discard;
  float a = texture2D(uMap, vUv).a;
  if (vLayer < 0.5) a += (1.0 - smoothstep(0.0, 1.0, r)) * 0.10;  // soft inner glow under the circle
  gl_FragColor = vec4(vCol.rgb, a * vCol.a);
  #include <colorspace_fragment>
}`;

// ===================================================================================== telegraphs
const MAX_TEL = 8, TEL_RINGS = 8, TEL_SEGS = 40;
const TEL_VPS = 1 + TEL_RINGS * TEL_SEGS;                       // vertices per slot
const TEL_IPS = (TEL_SEGS + (TEL_RINGS - 1) * TEL_SEGS * 2) * 3; // indices per slot
const TEL_VS = /* glsl */`
uniform vec4 uTel[${MAX_TEL}];
uniform vec3 uTelCol[${MAX_TEL}];
attribute vec3 aLocal;   // unit-disc x, y, slot
varying vec2 vLocal;
varying vec4 vP;
varying vec3 vC;
void main() {
  int s = int(aLocal.z + 0.5);
  vP = uTel[s]; vC = uTelCol[s];
  vLocal = aLocal.xy;
  gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
}`;
const TEL_FS = /* glsl */`
varying vec2 vLocal;
varying vec4 vP;   // progress, alpha, pulse, time
varying vec3 vC;
void main() {
  float r = length(vLocal);
  if (r > 1.0 || vP.y <= 0.001) discard;
  float prog = vP.x, pulse = vP.z;
  float edge = smoothstep(0.88, 0.95, r) * (1.0 - smoothstep(0.97, 1.0, r));
  float inside = 1.0 - step(prog, r);
  float front = smoothstep(prog - 0.1, prog, r) * inside;
  float ang = atan(vLocal.y, vLocal.x);
  float dash = smoothstep(0.35, 0.5, abs(fract(ang * 3.8197 + vP.w * 0.35) - 0.5));   // 24 rotating dashes
  float inner = smoothstep(0.80, 0.83, r) * (1.0 - smoothstep(0.84, 0.87, r)) * dash;
  float a = edge * (0.7 + 0.3 * pulse) + inner * 0.55 + inside * 0.22 + front * 0.55 + 0.06;
  vec3 col = mix(vC, vec3(1.0, 0.95, 0.85), front * 0.35 + edge * pulse * 0.25);
  gl_FragColor = vec4(col, min(a, 1.0) * vP.y);
  #include <colorspace_fragment>
}`;

// ===================================================================================== floating text
const MAX_TEXTS = 12, MAX_CHARS = 10, MAX_GLYPHS = MAX_TEXTS * MAX_CHARS;
const ATLAS_W = 1024, ATLAS_H = 512, CELL = 64;
const TEXT_VS = /* glsl */`
attribute vec4 aAnchor;   // world xyz, height (m)
attribute vec4 aGlyph;    // u0, v0, du, dv
attribute vec2 aOff;      // centre x offset (em), unused
attribute vec4 aColor;
varying vec2 vUv;
varying vec4 vColor;
void main() {
  vUv = aGlyph.xy + (position.xy + 0.5) * aGlyph.zw;
  vColor = aColor;
  vec4 mv = modelViewMatrix * vec4(aAnchor.xyz, 1.0);
  mv.xy += vec2(aOff.x + position.x, position.y) * aAnchor.w;
  gl_Position = projectionMatrix * mv;
}`;
const TEXT_FS = /* glsl */`
uniform sampler2D uMap;
varying vec2 vUv;
varying vec4 vColor;
void main() {
  vec4 t = texture2D(uMap, vUv);
  if (t.a < 0.02) discard;
  gl_FragColor = vec4(t.rgb * vColor.rgb, t.a * vColor.a);
  #include <colorspace_fragment>
}`;
const PREWARM_TEXT = '0123456789+-×!?.%弱点凍結感電炎上会心撃破回復吸収無効防御反射パリィミスガード倍';

class GlyphAtlas {
  constructor() {
    const c = document.createElement('canvas');
    c.width = ATLAS_W; c.height = ATLAS_H;
    this.canvas = c;
    this.ctx = c.getContext('2d');
    this.tex = new THREE.CanvasTexture(c);
    this.tex.colorSpace = THREE.SRGBColorSpace;
    this.tex.anisotropy = 4;
    this.map = new Map();
    this.next = 0;
    this.cols = ATLAS_W / CELL;
    this.capacity = this.cols * (ATLAS_H / CELL);
    this.font = `900 46px "Hiragino Kaku Gothic ProN","Hiragino Sans","Noto Sans JP","Noto Sans CJK JP","Yu Gothic","Meiryo",system-ui,sans-serif`;
  }

  /** Glyph record {u0, v0, du, dv, adv (em)}; draws new glyphs into the atlas on first use. */
  get(ch) {
    let g = this.map.get(ch);
    if (g) return g;
    if (this.next >= this.capacity) return this.map.get('?') || null;   // atlas full
    const i = this.next++, cx = i % this.cols, cy = (i / this.cols) | 0;
    const ctx = this.ctx, x = cx * CELL, y = cy * CELL;
    ctx.clearRect(x, y, CELL, CELL);
    ctx.font = this.font;
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    ctx.lineJoin = 'round';
    ctx.lineWidth = 9; ctx.strokeStyle = 'rgba(0,0,0,0.92)';
    ctx.strokeText(ch, x + CELL / 2, y + CELL / 2 + 2);
    ctx.fillStyle = '#ffffff';
    ctx.fillText(ch, x + CELL / 2, y + CELL / 2 + 2);
    const w = ctx.measureText(ch).width;
    g = { u0: x / ATLAS_W, v0: 1 - (y + CELL) / ATLAS_H, du: CELL / ATLAS_W, dv: CELL / ATLAS_H, adv: Math.min(1, Math.max(0.3, (w + 4) / CELL)) };
    this.map.set(ch, g);
    this.tex.needsUpdate = true;
    return g;
  }
}

class FloatTextItem {
  constructor() {
    this.active = false;
    this.pos = new THREE.Vector3();
    this.vy = 0; this.age = 0; this.life = 1.1; this.size = 0.25;
    this.color = new THREE.Color();
    this.glyphs = new Array(MAX_CHARS).fill(null);
    this.offs = new Float32Array(MAX_CHARS);
    this.n = 0;
    this.order = 0;
  }
}

// ===================================================================================== rune atlas drawing
/** Original glyph alphabet: 16 glyphs built from a stem/ring/bowl/twin base plus cap, hook and orbit dots. */
function drawGlyph(ctx, k, cx, cy, s, rot) {
  ctx.save();
  ctx.translate(cx, cy); ctx.rotate(rot); ctx.scale(s, s);
  ctx.beginPath();
  const L = (x1, y1, x2, y2) => { ctx.moveTo(x1, y1); ctx.lineTo(x2, y2); };
  const A = (x, y, r, a0, a1) => { ctx.moveTo(x + r * Math.cos(a0), y + r * Math.sin(a0)); ctx.arc(x, y, r, a0, a1); };
  const base = k & 3, cap = (k >> 2) & 1, hook = (k >> 3) & 1;
  if (base === 0) L(0, -0.42, 0, 0.42);
  else if (base === 1) { A(0, 0.06, 0.2, 0, TAU); L(0, -0.42, 0, -0.14); }
  else if (base === 2) { A(0, -0.12, 0.28, 0.1 * Math.PI, 0.9 * Math.PI); L(0, 0.16, 0, 0.42); }
  else { L(-0.14, -0.42, -0.14, 0.42); L(0.14, -0.2, 0.14, 0.42); }
  if (cap) A(0, -0.42, 0.16, Math.PI, TAU);
  else L(-0.2, -0.3, 0.2, -0.3);
  if (hook) A(0.22, 0.3, 0.12, -0.5 * Math.PI, 0.5 * Math.PI);
  else L(-0.24, 0.24, -0.06, 0.42);
  ctx.stroke();
  ctx.beginPath();
  const dots = 1 + ((k * 7) % 3);
  for (let d = 0; d < dots; d++) { const dx = (d - (dots - 1) / 2) * 0.16; ctx.moveTo(dx + 0.045, 0.56); ctx.arc(dx, 0.56, 0.045, 0, TAU); }
  ctx.fill();
  ctx.restore();
}

function drawRuneAtlas(canvas) {
  const W = 1024, H = 512, R = 248;
  canvas.width = W; canvas.height = H;
  const ctx = canvas.getContext('2d');
  ctx.clearRect(0, 0, W, H);
  let seed = 7;
  const rand = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
  const circle = (cx, cy, r, lw) => { ctx.lineWidth = lw; ctx.beginPath(); ctx.arc(cx, cy, r, 0, TAU); ctx.stroke(); };
  const pass = (glow) => {
    ctx.strokeStyle = '#fff'; ctx.fillStyle = '#fff';
    ctx.lineCap = 'round'; ctx.lineJoin = 'round';
    ctx.shadowColor = 'rgba(255,255,255,0.9)'; ctx.shadowBlur = glow ? 14 : 0;
    seed = 7;
    // ---- layer A (outer band), centred at (256, 256)
    let cx = 256, cy = 256;
    circle(cx, cy, R * 0.97, 5);
    circle(cx, cy, R * 0.905, 2);
    ctx.lineWidth = 2;
    ctx.beginPath();
    for (let i = 0; i < 120; i++) {
      const a = i / 120 * TAU, long = i % 10 === 0, r0 = R * 0.905, r1 = R * (long ? 0.965 : 0.935);
      ctx.moveTo(cx + Math.cos(a) * r0, cy + Math.sin(a) * r0); ctx.lineTo(cx + Math.cos(a) * r1, cy + Math.sin(a) * r1);
    }
    ctx.stroke();
    ctx.lineWidth = 0.075;
    const NG = 18;
    for (let i = 0; i < NG; i++) {
      const a = i / NG * TAU;
      drawGlyph(ctx, (rand() * 16) | 0, cx + Math.cos(a) * R * 0.795, cy + Math.sin(a) * R * 0.795, R * 0.115, a + Math.PI / 2);
    }
    circle(cx, cy, R * 0.68, 3.5);
    circle(cx, cy, R * 0.655, 1.5);
    for (let i = 0; i < 6; i++) {
      const a = i / 6 * TAU + Math.PI / 6;
      ctx.beginPath(); ctx.arc(cx + Math.cos(a) * R * 0.668, cy + Math.sin(a) * R * 0.668, R * 0.035, 0, TAU); ctx.fill();
    }
    // ---- layer B (inner geometry), centred at (768, 256)
    cx = 768;
    circle(cx, cy, R * 0.62, 2.5);
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    const SP = 7, step = 2;
    for (let i = 0; i <= SP; i++) {
      const a = ((i * step) % SP) / SP * TAU - Math.PI / 2;
      const x = cx + Math.cos(a) * R * 0.6, y = cy + Math.sin(a) * R * 0.6;
      if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
    }
    ctx.stroke();
    for (let i = 0; i < SP; i++) {
      const a = i / SP * TAU - Math.PI / 2;
      circle(cx + Math.cos(a) * R * 0.6, cy + Math.sin(a) * R * 0.6, R * 0.055, 2.5);
    }
    circle(cx, cy, R * 0.34, 3);
    ctx.lineWidth = 0.09;
    for (let i = 0; i < 7; i++) {
      const a = i / 7 * TAU;
      drawGlyph(ctx, (rand() * 16) | 0, cx + Math.cos(a) * R * 0.245, cy + Math.sin(a) * R * 0.245, R * 0.085, a + Math.PI / 2);
    }
    circle(cx, cy, R * 0.12, 2.5);
    ctx.beginPath(); ctx.arc(cx, cy, R * 0.045, 0, TAU); ctx.fill();
  };
  pass(true);
  pass(false);
  return canvas;
}

// ===================================================================================== handles
const DEAD_TRAIL = Object.freeze({ push() {}, end() {}, alive: false });
const DEAD_KILL = Object.freeze({ kill() {}, alive: false, setPosition() {} });

class TrailHandle {
  constructor(vfx, st) { this._vfx = vfx; this._st = st; this._gen = st.gen; }
  get alive() { return this._st.active && this._st.gen === this._gen; }
  push(pos) { if (this.alive) this._vfx._trailPush(this._st, pos); }
  end() { if (this.alive) this._st.ended = true; }
}

class SlotHandle {
  constructor(item) { this._item = item; this._gen = item.gen; }
  get alive() { return this._item.active && this._item.gen === this._gen; }
  kill() { if (this.alive && this._item.killAge < 0) this._item.killAge = this._item.age; }
  setPosition(v) { if (this.alive) this._item.pos.copy(v); }
}

// ===================================================================================== system
export class VFX {
  constructor(game) {
    this.game = game;
    this.time = 0;
    this.realTime = 0;
    this._order = 0;
  }

  init(scene) {
    this.scene = scene;
    // ---- ribbons (beams + trails)
    this.ribbons = new Ribbons();
    scene.add(this.ribbons.mesh);
    this.beams = []; for (let i = 0; i < MAX_BEAMS; i++) this.beams.push(new Beam());
    this.trails = []; for (let i = 0; i < MAX_TRAILS; i++) this.trails.push(new TrailState());
    this._tmpPts = new Float32Array(MP * 3);
    // ---- rings
    const ringGeo = new THREE.RingGeometry(0.5, 1, 56, 1);
    ringGeo.deleteAttribute('uv'); ringGeo.deleteAttribute('normal');
    this.ringCol = new THREE.InstancedBufferAttribute(new Float32Array(MAX_RINGS * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.ringInner = new THREE.InstancedBufferAttribute(new Float32Array(MAX_RINGS), 1).setUsage(THREE.DynamicDrawUsage);
    ringGeo.setAttribute('aRingCol', this.ringCol); ringGeo.setAttribute('aRingInner', this.ringInner);
    this.ringMesh = new THREE.InstancedMesh(ringGeo, new THREE.ShaderMaterial({
      name: 'fx-rings', vertexShader: RING_VS, fragmentShader: RING_FS,
      blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, depthTest: true, side: THREE.DoubleSide, fog: false,
    }), MAX_RINGS);
    this._prepInstanced(this.ringMesh, 'fx-rings', 11);
    this.rings = [];
    for (let i = 0; i < MAX_RINGS; i++) this.rings.push({ active: false, pos: new THREE.Vector3(), quat: new THREE.Quaternion(), color: new THREE.Color(), radius: 1, width: 0, life: 0.5, age: 0, order: 0 });
    // ---- rune circles
    const runeCanvas = drawRuneAtlas(document.createElement('canvas'));
    this.runeTex = new THREE.CanvasTexture(runeCanvas);
    this.runeTex.colorSpace = THREE.SRGBColorSpace;
    this.runeTex.anisotropy = Math.min(8, this.game.renderer?.capabilities?.getMaxAnisotropy?.() || 4);
    const runeGeo = new THREE.PlaneGeometry(2, 2);
    runeGeo.deleteAttribute('normal');
    this.runeCol = new THREE.InstancedBufferAttribute(new Float32Array(MAX_RUNES * 2 * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.runeLayer = new THREE.InstancedBufferAttribute(new Float32Array(MAX_RUNES * 2), 1).setUsage(THREE.DynamicDrawUsage);
    runeGeo.setAttribute('aRuneCol', this.runeCol); runeGeo.setAttribute('aLayer', this.runeLayer);
    this.runeMesh = new THREE.InstancedMesh(runeGeo, new THREE.ShaderMaterial({
      name: 'fx-runes', uniforms: { uMap: { value: this.runeTex } }, vertexShader: RUNE_VS, fragmentShader: RUNE_FS,
      blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, depthTest: true, side: THREE.DoubleSide, fog: false,
    }), MAX_RUNES * 2);
    this._prepInstanced(this.runeMesh, 'fx-runes', 12);
    this.runes = [];
    for (let i = 0; i < MAX_RUNES; i++) this.runes.push({ active: false, gen: 0, pos: new THREE.Vector3(), quat: new THREE.Quaternion(), color: new THREE.Color(), radius: 1, life: 1, age: 0, killAge: -1, order: 0, spin: 1 });
    // ---- telegraphs
    this._buildTelegraphs(scene);
    // ---- floating text
    this.atlas = new GlyphAtlas();
    for (const ch of PREWARM_TEXT) this.atlas.get(ch);
    const tg = new THREE.InstancedBufferGeometry();
    tg.setAttribute('position', new THREE.Float32BufferAttribute([-0.5, -0.5, 0, 0.5, -0.5, 0, 0.5, 0.5, 0, -0.5, 0.5, 0], 3));
    tg.setIndex([0, 1, 2, 0, 2, 3]);
    const ia = (n) => new THREE.InstancedBufferAttribute(new Float32Array(MAX_GLYPHS * n), n).setUsage(THREE.DynamicDrawUsage);
    this.tAnchor = ia(4); this.tGlyph = ia(4); this.tOff = ia(2); this.tColor = ia(4);
    this._textAttrs = [this.tAnchor, this.tGlyph, this.tOff, this.tColor];
    tg.setAttribute('aAnchor', this.tAnchor); tg.setAttribute('aGlyph', this.tGlyph); tg.setAttribute('aOff', this.tOff); tg.setAttribute('aColor', this.tColor);
    tg.instanceCount = 0;
    this.textGeo = tg;
    this.textMesh = new THREE.Mesh(tg, new THREE.ShaderMaterial({
      name: 'fx-text', uniforms: { uMap: { value: this.atlas.tex } }, vertexShader: TEXT_VS, fragmentShader: TEXT_FS,
      transparent: true, depthWrite: false, depthTest: false, fog: false,
    }));
    this.textMesh.name = 'fx-text';
    this.textMesh.frustumCulled = false; this.textMesh.matrixAutoUpdate = false; this.textMesh.renderOrder = 50; this.textMesh.visible = false;
    scene.add(this.textMesh);
    this.texts = []; for (let i = 0; i < MAX_TEXTS; i++) this.texts.push(new FloatTextItem());
    // ---- lights: exactly 3, created once, parked at intensity 0 (never added/removed: no shader recompiles)
    this.lights = [];
    for (let i = 0; i < 3; i++) {
      const l = new THREE.PointLight(0xffffff, 0, 12, 2);
      l.name = `fx-light-${i}`;
      l.position.set(0, -500, 0);
      scene.add(l);
      this.lights.push({ light: l, base: 0, life: 0, age: 0 });
    }
  }

  _prepInstanced(mesh, name, order) {
    mesh.name = name;
    mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    mesh.frustumCulled = false;
    mesh.matrixAutoUpdate = false;
    mesh.renderOrder = order;
    mesh.count = 0;
    mesh.visible = false;
    this.scene.add(mesh);
  }

  // ------------------------------------------------------------------------------- beams
  /** Lightning bolt (jagged, flickering, branching) or straight laser (jagged:false). */
  beam(from, to, opts = {}) {
    if (!this.ribbons || !from || !to) return;
    let b = null, oldest = null;
    for (const x of this.beams) {
      if (!x.active) { b = x; break; }
      if (!oldest || x.spawnOrder < oldest.spawnOrder) oldest = x;
    }
    if (!b) { this._freeBeam(oldest); b = oldest; }
    b.from.copy(from); b.to.copy(to);
    setColor(b.color, opts.color ?? 0xc9b8ff);
    b.width = opts.width ?? 0.25;
    b.life = Math.max(0.03, opts.life ?? 0.22);
    b.jagged = opts.jagged !== false;
    const len = b.from.distanceTo(b.to);
    // midpoint displacement works on power-of-two segment counts (4, 8 or 16)
    const want = Math.min(MP - 1, Math.max(4, opts.segments ?? Math.round(len / 0.9)));
    b.segments = want >= 12 ? 16 : want >= 6 ? 8 : 4;
    b.branches = b.jagged ? (opts.branches ?? (len > 3 ? 2 : len > 1.2 ? 1 : 0)) : 0;
    b.core = opts.core ?? (b.jagged ? 1 : 0.9);
    b.age = 0; b.regen = 0; b.active = true; b.spawnOrder = this._order++;
    const nSlots = 1 + b.branches;
    for (let k = 0; k < 3; k++) b.slots[k] = k < nSlots ? this.ribbons.acquire(b) : null;
    if (!b.slots[0]) { this._freeBeam(b); return; }
    this._shapeBeam(b);
  }

  _freeBeam(b) {
    if (!b) return;
    for (let k = 0; k < 3; k++) { if (b.slots[k]) this.ribbons.release(b.slots[k]); b.slots[k] = null; }
    b.active = false;
  }

  /** (Re)generate the bolt polyline(s) with midpoint displacement. */
  _shapeBeam(b) {
    const main = b.slots[0];
    const segs = b.jagged ? b.segments : 1;
    _v.copy(b.to).sub(b.from);
    const len = _v.length() || 1e-3;
    _t.copy(_v).divideScalar(len);
    // perpendicular basis
    _v2.set(Math.abs(_t.y) < 0.9 ? 0 : 1, Math.abs(_t.y) < 0.9 ? 1 : 0, 0).cross(_t).normalize();
    _v3.crossVectors(_t, _v2);
    const pts = this._tmpPts;
    this._displace(pts, b.from, b.to, segs, b.jagged ? len * 0.11 : 0);
    b.flicker = b.jagged ? rnd(0.55, 1) : 1;
    main.n = segs + 1;
    main.r = b.color.r; main.g = b.color.g; main.b = b.color.b; main.core = b.core;
    for (let j = 0; j <= segs; j++) {
      const w = b.width * (b.jagged ? rnd(0.75, 1.1) : 1);
      main.setPoint(j, pts[j * 3], pts[j * 3 + 1], pts[j * 3 + 2], w, 1);
    }
    // branches fork off the main bolt
    for (let k = 1; k < 3; k++) {
      const s = b.slots[k];
      if (!s) continue;
      const at = 2 + ((Math.random() * Math.max(1, segs - 4)) | 0);
      _s.set(main.pts[at * 3], main.pts[at * 3 + 1], main.pts[at * 3 + 2]);
      const bl = len * rnd(0.18, 0.35);
      _v.copy(_t).multiplyScalar(0.6).addScaledVector(_v2, rnd(-1, 1)).addScaledVector(_v3, rnd(-1, 1)).normalize().multiplyScalar(bl).add(_s);
      const bs = Math.min(MP - 1, 8);
      this._displace(pts, _s, _v, bs, bl * 0.14);
      s.n = bs + 1; s.r = b.color.r; s.g = b.color.g; s.b = b.color.b; s.core = b.core * 0.7;
      for (let j = 0; j <= bs; j++) s.setPoint(j, pts[j * 3], pts[j * 3 + 1], pts[j * 3 + 2], b.width * 0.55 * (1 - j / (bs + 1)), 0.8);
    }
  }

  /** Fill out[0..segs] with a midpoint-displaced polyline from a to b. */
  _displace(out, a, b, segs, amp) {
    for (let j = 0; j <= segs; j++) {
      const u = j / segs;
      out[j * 3] = a.x + (b.x - a.x) * u; out[j * 3 + 1] = a.y + (b.y - a.y) * u; out[j * 3 + 2] = a.z + (b.z - a.z) * u;
    }
    if (amp <= 0 || segs < 2) return;
    // perpendicular basis for this segment
    const dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, l = Math.hypot(dx, dy, dz) || 1;
    _side.set(dx / l, dy / l, dz / l);
    _prevSide.set(Math.abs(_side.y) < 0.9 ? 0 : 1, Math.abs(_side.y) < 0.9 ? 1 : 0, 0).cross(_side).normalize();
    const px = _prevSide.x, py = _prevSide.y, pz = _prevSide.z;
    const qx = _side.y * pz - _side.z * py, qy = _side.z * px - _side.x * pz, qz = _side.x * py - _side.y * px;
    // midpoint displacement over an implicit binary subdivision (segs must be a power of two)
    let step = segs, disp = amp;
    while (step > 1) {
      const half = step >> 1;
      for (let i = 0; i + step <= segs; i += step) {
        const m = i + half;
        const r1 = (Math.random() * 2 - 1) * disp, r2 = (Math.random() * 2 - 1) * disp;
        out[m * 3] = (out[i * 3] + out[(i + step) * 3]) * 0.5 + px * r1 + qx * r2;
        out[m * 3 + 1] = (out[i * 3 + 1] + out[(i + step) * 3 + 1]) * 0.5 + py * r1 + qy * r2;
        out[m * 3 + 2] = (out[i * 3 + 2] + out[(i + step) * 3 + 2]) * 0.5 + pz * r1 + qz * r2;
      }
      step = half; disp *= 0.58;
    }
  }

  _updateBeams(dt) {
    for (const b of this.beams) {
      if (!b.active) continue;
      b.age += dt;
      if (b.age >= b.life) { this._freeBeam(b); continue; }
      b.regen -= dt;
      if (b.jagged && b.regen <= 0) { b.regen = 0.05; this._shapeBeam(b); }
      const t = b.age / b.life;
      const a = Math.pow(1 - t, 1.3) * b.flicker * (b.jagged ? 1 : 0.85 + 0.15 * Math.sin(b.age * 60));
      for (let k = 0; k < 3; k++) {
        const s = b.slots[k];
        if (!s) continue;
        const ka = k === 0 ? a : a * 0.75;
        for (let j = 0; j < s.n; j++) s.al[j] = ka;
      }
    }
  }

  // ------------------------------------------------------------------------------- trails
  /** Ribbon trail; push the head position every frame, end() when done (it then fades out). */
  trail(opts = {}) {
    if (!this.ribbons) return DEAD_TRAIL;
    let st = null;
    for (const x of this.trails) if (!x.active) { st = x; break; }
    if (!st) return DEAD_TRAIL;
    const slot = this.ribbons.acquire(st);
    if (!slot) return DEAD_TRAIL;
    st.active = true; st.gen++; st.slot = slot; st.ended = false;
    setColor(st.color, opts.color ?? 0xffffff);
    st.width = opts.width ?? 0.15; st.life = Math.max(0.05, opts.life ?? 0.3); st.core = opts.core ?? 0.55; st.alpha = opts.alpha ?? 1;
    st.lastPush = this.time;
    slot.n = 0; slot.r = st.color.r; slot.g = st.color.g; slot.b = st.color.b; slot.core = st.core;
    return new TrailHandle(this, st);
  }

  _trailPush(st, pos) {
    const s = st.slot, now = this.time;
    st.lastPush = now;
    if (st.ended) return;
    const n = s.n;
    if (n >= 2) {
      // keep the head glued to the source; append a new point only after moving far enough
      const k = (n - 1) * 3, kp = (n - 2) * 3;
      const dx = pos.x - s.pts[kp], dy = pos.y - s.pts[kp + 1], dz = pos.z - s.pts[kp + 2];
      if (dx * dx + dy * dy + dz * dz < 0.0016) { s.pts[k] = pos.x; s.pts[k + 1] = pos.y; s.pts[k + 2] = pos.z; st.times[n - 1] = now; return; }
    }
    if (n >= MP) { s.pts.copyWithin(0, 3); st.times.copyWithin(0, 1); s.n = MP - 1; }
    const j = s.n;
    s.pts[j * 3] = pos.x; s.pts[j * 3 + 1] = pos.y; s.pts[j * 3 + 2] = pos.z;
    st.times[j] = now;
    s.n = j + 1;
  }

  _updateTrails() {
    const now = this.time;
    for (const st of this.trails) {
      if (!st.active) continue;
      const s = st.slot;
      // drop expired points from the tail
      let drop = 0;
      while (drop < s.n && now - st.times[drop] >= st.life) drop++;
      if (drop > 0 && s.n - drop < 2 && !st.ended && s.n >= 2) drop = Math.max(0, s.n - 2);   // keep a stub while alive
      if (drop > 0) { s.pts.copyWithin(0, drop * 3, s.n * 3); st.times.copyWithin(0, drop, s.n); s.n -= drop; }
      if (now - st.lastPush > st.life + 1) st.ended = true;                    // owner forgot end()
      if (st.ended && s.n < 2) { this.ribbons.release(s); st.slot = null; st.active = false; continue; }
      for (let j = 0; j < s.n; j++) {
        const f = Math.min(1, (now - st.times[j]) / st.life);
        const head = j === s.n - 1 ? 0.85 : 1;
        s.w[j] = st.width * (1 - f) * head;
        s.al[j] = st.alpha * Math.pow(1 - f, 1.4);
      }
    }
  }

  // ------------------------------------------------------------------------------- rings
  /** Expanding shockwave ring. normal null = horizontal. */
  ring(pos, normal = null, opts = {}) {
    if (!this.ringMesh || !pos) return;
    let r = null, oldest = null;
    for (const x of this.rings) { if (!x.active) { r = x; break; } if (!oldest || x.order < oldest.order) oldest = x; }
    r = r || oldest;
    r.active = true; r.order = this._order++;
    r.pos.copy(pos);
    _v.copy(normal || UP);
    if (_v.lengthSq() < 1e-8) _v.copy(UP);
    r.quat.setFromUnitVectors(Z_AXIS, _v.normalize());
    setColor(r.color, opts.color ?? 0xffd2a0);
    r.radius = Math.max(0.1, opts.radius ?? 3);
    r.width = opts.width ?? r.radius * 0.14;
    r.life = Math.max(0.05, opts.life ?? 0.45);
    r.age = 0;
  }

  _updateRings(dt) {
    let n = 0;
    const m = this.ringMesh, C = this.ringCol.array, I = this.ringInner.array;
    for (const r of this.rings) {
      if (!r.active) continue;
      r.age += dt;
      if (r.age >= r.life) { r.active = false; continue; }
      const t = r.age / r.life, u = 1 - t;
      const rad = Math.max(0.05, r.radius * (1 - u * u * u));
      const w = Math.min(rad * 0.95, r.width * (0.6 + 0.4 * u));
      _s.setScalar(rad);
      _m.compose(r.pos, r.quat, _s);
      m.setMatrixAt(n, _m);
      const a = Math.pow(u, 1.3);
      C[n * 4] = r.color.r; C[n * 4 + 1] = r.color.g; C[n * 4 + 2] = r.color.b; C[n * 4 + 3] = a;
      I[n] = 1 - w / rad;
      n++;
    }
    this._finishInstanced(m, n, this._ringAttrs || (this._ringAttrs = [this.ringCol, this.ringInner]));
  }

  _finishInstanced(m, n, attrs) {
    m.count = n;
    m.visible = n > 0;
    if (n === 0) return;
    m.instanceMatrix.clearUpdateRanges(); m.instanceMatrix.addUpdateRange(0, n * 16); m.instanceMatrix.needsUpdate = true;
    for (const a of attrs) { a.clearUpdateRanges(); a.addUpdateRange(0, n * a.itemSize); a.needsUpdate = true; }
  }

  // ------------------------------------------------------------------------------- rune circles
  /** Rotating magic circle (two counter-rotating layers). life = Infinity until kill(). */
  runeCircle(pos, normal = null, radius = 1.5, life = 1.5, color = 0xff5040) {
    if (!this.runeMesh || !pos) return DEAD_KILL;
    // pool full: steal the circle with the least life left (fading-out ones first, then the oldest), so long-lived
    // markers (tutorial objective, life = minutes / Infinity) are evicted last
    let r = null, victim = null, vRem = 0;
    for (const x of this.runes) {
      if (!x.active) { r = x; break; }
      const rem = x.killAge >= 0 ? -1 : x.life - x.age;
      if (!victim || rem < vRem || (rem === vRem && x.order < victim.order)) { victim = x; vRem = rem; }
    }
    r = r || victim;
    r.active = true; r.gen++; r.order = this._order++;
    r.pos.copy(pos);
    _v.copy(normal || UP);
    if (_v.lengthSq() < 1e-8) _v.copy(UP);
    _v.normalize();
    r.quat.setFromUnitVectors(Z_AXIS, _v);
    r.pos.addScaledVector(_v, 0.04);
    setColor(r.color, color ?? 0xff5040);
    r.radius = Math.max(0.05, radius);
    r.life = life > 0 ? life : Infinity;
    r.age = 0; r.killAge = -1;
    r.spin = Math.random() < 0.5 ? 1 : -1;
    return new SlotHandle(r);
  }

  _updateRunes(dt) {
    let n = 0;
    const m = this.runeMesh, C = this.runeCol.array, L = this.runeLayer.array;
    for (const r of this.runes) {
      if (!r.active) continue;
      r.age += dt;
      let fadeOut = 1;
      if (r.killAge >= 0) fadeOut = 1 - (r.age - r.killAge) / 0.35;
      else if (r.life !== Infinity) fadeOut = Math.min(1, (r.life - r.age) / 0.4);
      if (fadeOut <= 0) { r.active = false; continue; }
      const fin = Math.min(1, r.age / 0.35), pop = 1 - (1 - fin) * (1 - fin);
      const a = pop * Math.max(0, fadeOut);
      const scale = r.radius * (0.65 + 0.35 * pop) * (fadeOut < 1 ? 1 + (1 - fadeOut) * 0.12 : 1);
      for (let layer = 0; layer < 2; layer++) {
        const ang = (layer === 0 ? 0.35 : -0.7) * r.spin * r.age + (layer === 0 ? 0 : 1.3) * (1 - pop);
        _q2.setFromAxisAngle(Z_AXIS, ang);
        _q.copy(r.quat).multiply(_q2);
        _s.setScalar(scale);
        _m.compose(r.pos, _q, _s);
        m.setMatrixAt(n, _m);
        const k = n * 4, br = layer === 0 ? 1 : 1.15;
        C[k] = r.color.r * br; C[k + 1] = r.color.g * br; C[k + 2] = r.color.b * br; C[k + 3] = a;
        L[n] = layer;
        n++;
      }
    }
    this._finishInstanced(m, n, this._runeAttrs || (this._runeAttrs = [this.runeCol, this.runeLayer]));
  }

  // ------------------------------------------------------------------------------- flash & lights
  /** Additive glow billboard (fake bloom), rendered by the additive particle batch. */
  flash(pos, color = 0xfff0d0, radius = 1, life = 0.2) {
    this.game.particles?.flash?.(pos, color, radius, life);
  }

  /** Short-lived point light from a fixed pool of 3 (steals the dimmest). */
  light(pos, color = 0xffaa66, intensity = 20, life = 0.3) {
    if (!this.lights || !pos) return;
    let best = null, bestI = Infinity;
    for (const L of this.lights) {
      const cur = L.age >= L.life ? 0 : L.light.intensity;
      if (cur < bestI) { bestI = cur; best = L; }
    }
    const l = best.light;
    l.position.copy(pos);
    setColor(l.color, color);
    best.base = intensity; best.life = Math.max(0.03, life); best.age = 0;
    l.intensity = intensity;
    l.distance = Math.min(30, Math.max(6, Math.sqrt(Math.max(1, intensity)) * 2.2));
  }

  _updateLights(dt) {
    for (const L of this.lights) {
      if (L.age >= L.life) { if (L.light.intensity !== 0) L.light.intensity = 0; continue; }
      L.age += dt;
      const u = Math.max(0, 1 - L.age / L.life);
      L.light.intensity = L.base * u * u;
    }
  }

  // ------------------------------------------------------------------------------- telegraphs
  _buildTelegraphs(scene) {
    const NV = MAX_TEL * TEL_VPS;
    this.telPos = new Float32Array(NV * 3);
    const local = new Float32Array(NV * 3);
    const idx = new Uint16Array(MAX_TEL * TEL_IPS);
    let k = 0;
    for (let s = 0; s < MAX_TEL; s++) {
      const b = s * TEL_VPS;
      local[b * 3] = 0; local[b * 3 + 1] = 0; local[b * 3 + 2] = s;
      for (let r = 0; r < TEL_RINGS; r++) {
        const rr = (r + 1) / TEL_RINGS;
        for (let g = 0; g < TEL_SEGS; g++) {
          const a = g / TEL_SEGS * TAU, v = b + 1 + r * TEL_SEGS + g;
          local[v * 3] = Math.cos(a) * rr; local[v * 3 + 1] = Math.sin(a) * rr; local[v * 3 + 2] = s;
        }
      }
      for (let g = 0; g < TEL_SEGS; g++) { idx[k++] = b; idx[k++] = b + 1 + (g + 1) % TEL_SEGS; idx[k++] = b + 1 + g; }
      for (let r = 0; r < TEL_RINGS - 1; r++) for (let g = 0; g < TEL_SEGS; g++) {
        const a0 = b + 1 + r * TEL_SEGS + g, a1 = b + 1 + r * TEL_SEGS + (g + 1) % TEL_SEGS;
        const c0 = a0 + TEL_SEGS, c1 = a1 + TEL_SEGS;
        idx[k++] = a0; idx[k++] = a1; idx[k++] = c0;
        idx[k++] = a1; idx[k++] = c1; idx[k++] = c0;
      }
    }
    const g = new THREE.BufferGeometry();
    this.telAttr = new THREE.BufferAttribute(this.telPos, 3).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('position', this.telAttr);
    g.setAttribute('aLocal', new THREE.BufferAttribute(local, 3));
    g.setIndex(new THREE.BufferAttribute(idx, 1));
    g.setDrawRange(0, 0);
    this.telUniforms = {
      uTel: { value: Array.from({ length: MAX_TEL }, () => new THREE.Vector4()) },
      uTelCol: { value: Array.from({ length: MAX_TEL }, () => new THREE.Color()) },
    };
    this.telMesh = new THREE.Mesh(g, new THREE.ShaderMaterial({
      name: 'fx-telegraph', uniforms: this.telUniforms, vertexShader: TEL_VS, fragmentShader: TEL_FS,
      transparent: true, depthWrite: false, depthTest: true, fog: false,
      polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -4,
    }));
    this.telMesh.name = 'fx-telegraph';
    this.telMesh.frustumCulled = false; this.telMesh.matrixAutoUpdate = false; this.telMesh.renderOrder = 2; this.telMesh.visible = false;
    scene.add(this.telMesh);
    this.tels = [];
    for (let i = 0; i < MAX_TEL; i++) this.tels.push({ active: false, gen: 0, pos: new THREE.Vector3(), radius: 1, life: 1, age: 0, killAge: -1, color: new THREE.Color(), order: 0, conformT: 0, tv: -1 });
  }

  /** Ground danger marker conforming to the terrain; fills up as its life runs out. */
  telegraph(pos, radius = 3, life = 1, color = 0xff3020) {
    if (!this.telMesh || !pos) return DEAD_KILL;
    let t = null, oldest = null, slot = -1;
    for (let i = 0; i < MAX_TEL; i++) {
      const x = this.tels[i];
      if (!x.active) { t = x; slot = i; break; }
      if (!oldest || x.order < oldest.order) { oldest = x; slot = i; }
    }
    if (!t) { t = oldest; slot = this.tels.indexOf(oldest); }
    t.active = true; t.gen++; t.order = this._order++;
    t.slot = slot;
    t.pos.copy(pos); t.radius = Math.max(0.2, radius); t.life = Math.max(0.05, life); t.age = 0; t.killAge = -1;
    setColor(t.color, color ?? 0xff3020);
    this._conform(t);
    return new SlotHandle(t);
  }

  /** Write the slot's vertices draped over the terrain (lifted a little). */
  _conform(t) {
    const terr = this.game.terrain, P = this.telPos, b = t.slot * TEL_VPS;
    const lift = 0.06 + t.radius * 0.005;
    const write = (v, lx, lz) => {
      const x = t.pos.x + lx * t.radius, z = t.pos.z + lz * t.radius;
      let y = terr ? terr.heightAt(x, z) : t.pos.y;
      if (terr && y < terr.waterLevel) y = terr.waterLevel;
      P[v * 3] = x; P[v * 3 + 1] = y + lift; P[v * 3 + 2] = z;
    };
    write(b, 0, 0);
    for (let r = 0; r < TEL_RINGS; r++) {
      const rr = (r + 1) / TEL_RINGS;
      for (let g = 0; g < TEL_SEGS; g++) { const a = g / TEL_SEGS * TAU; write(b + 1 + r * TEL_SEGS + g, Math.cos(a) * rr, Math.sin(a) * rr); }
    }
    t.tv = terr ? terr.version : 0;
    t.conformT = 0;
    this.telAttr.addUpdateRange(b * 3, TEL_VPS * 3);
    this.telAttr.needsUpdate = true;
  }

  _updateTelegraphs(dt, realDt) {
    const U = this.telUniforms.uTel.value, UC = this.telUniforms.uTelCol.value;
    let maxSlot = -1;
    const terr = this.game.terrain;
    for (let i = 0; i < MAX_TEL; i++) {
      const t = this.tels[i];
      if (!t.active) { U[i].set(0, 0, 0, 0); continue; }
      t.age += dt;
      let fade = Math.min(1, t.age / 0.15);
      if (t.killAge >= 0) fade *= 1 - (t.age - t.killAge) / 0.2;
      else if (t.age > t.life) fade *= 1 - (t.age - t.life) / 0.2;
      if (fade <= 0) {
        t.active = false; U[i].set(0, 0, 0, 0);
        const b = i * TEL_VPS;
        this.telPos.fill(0, b * 3, (b + TEL_VPS) * 3);
        this.telAttr.addUpdateRange(b * 3, TEL_VPS * 3); this.telAttr.needsUpdate = true;
        continue;
      }
      t.conformT += realDt;
      if (terr && t.conformT > 0.25 && terr.version !== t.tv) this._conform(t);
      const prog = Math.min(1, t.age / t.life);
      const pulse = 0.5 + 0.5 * Math.sin(this.realTime * (8 + 10 * prog));
      U[i].set(prog, fade, pulse, this.realTime);
      UC[i].copy(t.color);
      maxSlot = i;
    }
    this.telMesh.geometry.setDrawRange(0, (maxSlot + 1) * TEL_IPS);
    this.telMesh.visible = maxSlot >= 0;
  }

  // ------------------------------------------------------------------------------- floating text
  /** Floating damage number / short word that rises, fades and always faces the camera. */
  floatText(pos, text, color = '#ffffff', size = 0.25) {
    if (!this.textMesh || !pos || text === undefined || text === null) return;
    let str = typeof text === 'number' ? String(Math.round(text)) : String(text);
    if (str.length > MAX_CHARS) str = str.slice(0, MAX_CHARS);
    let it = null, oldest = null;
    for (const x of this.texts) { if (!x.active) { it = x; break; } if (!oldest || x.order < oldest.order) oldest = x; }
    it = it || oldest;
    it.active = true; it.order = this._order++;
    it.pos.copy(pos); it.pos.x += (Math.random() - 0.5) * 0.25; it.pos.z += (Math.random() - 0.5) * 0.25;
    it.vy = 1.3; it.age = 0; it.life = 1.15; it.size = size || 0.25;
    setColor(it.color, color);
    // layout (em units, centred)
    let n = 0, w = 0;
    for (const ch of str) {
      if (n >= MAX_CHARS) break;
      const g = this.atlas.get(ch);
      if (!g) continue;
      it.glyphs[n] = g; it.offs[n] = w + g.adv / 2; w += g.adv * 0.92; n++;
    }
    for (let k = 0; k < n; k++) it.offs[k] -= w / 2;
    it.n = n;
  }

  _updateTexts(dt) {
    const A = this.tAnchor.array, Gl = this.tGlyph.array, O = this.tOff.array, C = this.tColor.array;
    const eye = this.game.rig?.head;
    let k = 0;
    for (const it of this.texts) {
      if (!it.active) continue;
      it.age += dt;
      if (it.age >= it.life) { it.active = false; continue; }
      it.pos.y += it.vy * dt;
      it.vy *= Math.exp(-2.5 * dt);
      const t = it.age / it.life;
      const a = t < 0.65 ? 1 : 1 - (t - 0.65) / 0.35;
      const pop = 1 + 0.45 * Math.max(0, 1 - it.age / 0.12);
      const dist = eye ? eye.distanceTo(it.pos) : 3;
      const h = it.size * Math.min(3.5, Math.max(1, dist / 5)) * pop;
      for (let j = 0; j < it.n; j++) {
        const g = it.glyphs[j];
        A[k * 4] = it.pos.x; A[k * 4 + 1] = it.pos.y; A[k * 4 + 2] = it.pos.z; A[k * 4 + 3] = h;
        Gl[k * 4] = g.u0; Gl[k * 4 + 1] = g.v0; Gl[k * 4 + 2] = g.du; Gl[k * 4 + 3] = g.dv;
        O[k * 2] = it.offs[j]; O[k * 2 + 1] = 0;
        C[k * 4] = it.color.r; C[k * 4 + 1] = it.color.g; C[k * 4 + 2] = it.color.b; C[k * 4 + 3] = a;
        k++;
      }
    }
    this.textGeo.instanceCount = k;
    this.textMesh.visible = k > 0;
    if (k > 0) for (const at of this._textAttrs) {
      at.clearUpdateRanges(); at.addUpdateRange(0, k * at.itemSize); at.needsUpdate = true;
    }
  }

  // ------------------------------------------------------------------------------- frame
  update(dt, realDt = dt) {
    if (!this.ribbons) return;
    this.time += dt;
    this.realTime += realDt;
    this._updateBeams(dt);
    this._updateTrails();
    const eye = this.game.rig?.head || this.game.camera?.position || _v.set(0, 0, 0);
    this.ribbons.build(eye);
    this._updateRings(dt);
    this._updateRunes(dt);
    this._updateLights(dt);
    this._updateTelegraphs(dt, realDt);
    this._updateTexts(realDt);
  }

  /** Kill every effect immediately (mode change / world reset). Outstanding handles become no-ops. */
  clear() {
    if (!this.ribbons) return;
    for (const b of this.beams) this._freeBeam(b);
    for (const st of this.trails) { if (st.active) { this.ribbons.release(st.slot); st.slot = null; st.active = false; st.gen++; } }
    for (const r of this.rings) r.active = false;
    for (const r of this.runes) if (r.active) { r.active = false; r.gen++; }
    for (const t of this.tels) if (t.active) { t.age = t.life + 1; t.killAge = 0; }
    for (const x of this.texts) x.active = false;
    for (const L of this.lights) { L.age = L.life; L.light.intensity = 0; }
    this.update(0, 0);
  }

  /** Debug/test counters. */
  stats() {
    const c = (arr) => arr.reduce((n, x) => n + (x.active ? 1 : 0), 0);
    return {
      beams: c(this.beams), trails: c(this.trails), ribbonSlots: MAX_RIBBONS - this.ribbons.free.length, rings: c(this.rings),
      runes: c(this.runes), telegraphs: c(this.tels), texts: c(this.texts), lights: this.lights.filter((L) => L.light.intensity > 0).length,
      glyphs: this.atlas.next,
    };
  }
}
