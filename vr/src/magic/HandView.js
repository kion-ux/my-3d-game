// HandView: the local player's procedural hands — a gloved fist with gold knuckle plates, an engraved
// steel bracer with a glowing rune band, and a floating faceted crystal in the equipped entry's colour
// with its glyph. The crystal charges up (glow, size, orbiting motes), dims + refills during cooldown,
// shakes red on a fizzle and flares on every cast. Entries with def.model() get their held model attached
// to the grip instead of the crystal. 2 draw calls per hand (body+crystal mesh, glyph) + shared glows.
// Realistic arms (game.arms, src/char/Arms.js): while game.arms.active === true the gauntlet geometry is
// hidden (only the focus crystal, glyph, glows and held models remain), the focus floats above the palm of
// game.arms.attachPoint(side), held models attach to that point (handle along local -Z, XR grip convention;
// re-parented whenever it changes), and finger pose hints are sent every frame:
//   arms.setPose(side, 'grip', 1)       a held model with a handle (def.model, def.handle !== false)
//   arms.setPose(side, 'cast', 0..1)    charging / holding a spell (weight = charge), telekinesis hold (0.7)
//   arms.setPose(side, 'draw', 0..1)    the string hand of a two-handed bow (ctx.state.draw of the bow hand)
//   ctx.state.pose = name, ctx.state.poseWeight = w   explicit override from an entry's hooks
//   arms.setGripPitch(side, rad)        flat mode: def.desktopPitch of a gripped model (core.js heldPose tilts the
//                                       model by it inside the attach frame), so the fist turns with its handle
// def.modelOffset {pos, rot} is placed in the grip space of the hand; the left grip space is the mirror image of the
// right one, so pos.x / rot.y / rot.z are mirrored for the left hand (def.mirrorLeft also mirrors the geometry).
// The hand locked by a twoHanded def in the other hand shows nothing of its own entry: a bow's string hand stays
// empty, and a def with offhandModel: true (paired daggers, a pair of gauntlets) shows a second instance of its
// model there (gripped, mirrored like a left-hand model when the off hand is the left one).
// Casts repeated within CHANNEL_GAP seconds (channel pulses: lightning arc, frost spray ...) or with
// payload.extra.channel only flicker the focus a little and cap its halo, so a held channel does not bury the hand.
// Without game.arms (stub / load failure) the procedural gauntlets are the fallback.
import * as THREE from 'three';
import { colorOf } from './spells/common.js';

const PART = { LEATHER: 0, GOLD: 1, STEEL: 2, RUNE: 3, CRYSTAL: 4 };
const CRYSTAL_POS = new THREE.Vector3(0.008, 0.088, 0.004);
const GLYPH_POS = new THREE.Vector3(0.008, 0.145, 0.004);
const ARMS_CRYSTAL = new THREE.Vector3(0, 0.07, -0.015), ARMS_GLYPH = new THREE.Vector3(0, 0.122, -0.015);   // relative to arms.attachPoint
const _p = new THREE.Vector3(), _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _v = new THREE.Vector3();
const _c = new THREE.Color(), _red = new THREE.Color(1, 0.12, 0.08), _white = new THREE.Color(1, 1, 1);
const _wp = new THREE.Vector3(), _wq = new THREE.Quaternion(), _ws = new THREE.Vector3();
const CHANNEL_GAP = 0.3, CHANNEL_HOLD = 0.25;   // s: re-cast gap that counts as a channel pulse / channel look after the last pulse

// ------------------------------------------------------------------------------------ geometry
/** Collects non-indexed triangles with a part id and a base colour. */
class Builder {
  constructor() { this.pos = []; this.nrm = []; this.col = []; this.part = []; }
  add(geo, part, color, matrix) {
    const g = geo.index ? geo.toNonIndexed() : geo;
    if (matrix) g.applyMatrix4(matrix);
    g.computeVertexNormals();
    const p = g.attributes.position, n = g.attributes.normal;
    for (let i = 0; i < p.count; i++) {
      this.pos.push(p.getX(i), p.getY(i), p.getZ(i));
      this.nrm.push(n.getX(i), n.getY(i), n.getZ(i));
      this.col.push(color[0], color[1], color[2]);
      this.part.push(part);
    }
    return this;
  }
  /** Mirror in X (left hand); flips winding. */
  build(mirror) {
    const pos = new Float32Array(this.pos), nrm = new Float32Array(this.nrm);
    const col = new Float32Array(this.col), part = new Float32Array(this.part);
    if (mirror) {
      for (let i = 0; i < pos.length; i += 3) { pos[i] = -pos[i]; nrm[i] = -nrm[i]; }
      for (let t = 0; t < pos.length / 9; t++) {           // swap vertices 1 and 2 of each triangle
        for (const arr of [pos, nrm, col]) for (let k = 0; k < 3; k++) { const a = t * 9 + 3 + k, b = t * 9 + 6 + k; const s = arr[a]; arr[a] = arr[b]; arr[b] = s; }
        const a = t * 3 + 1, b = t * 3 + 2; const s = part[a]; part[a] = part[b]; part[b] = s;
      }
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    g.setAttribute('normal', new THREE.BufferAttribute(nrm, 3));
    g.setAttribute('color', new THREE.BufferAttribute(col, 3));
    g.setAttribute('aPart', new THREE.BufferAttribute(part, 1));
    g.computeBoundingSphere();
    return g;
  }
}

/** Rounded box: a box whose vertices are pushed toward a superellipsoid. */
function roundedBox(sx, sy, sz, round = 0.35, seg = 3) {
  const g = new THREE.BoxGeometry(1, 1, 1, seg, seg, seg);
  const p = g.attributes.position;
  for (let i = 0; i < p.count; i++) {
    _v.set(p.getX(i), p.getY(i), p.getZ(i));
    const len = _v.length() || 1;
    const sph = _v.clone().multiplyScalar(0.5 * Math.sqrt(3) / len * 0.82);
    _v.lerp(sph, round);
    p.setXYZ(i, _v.x * sx, _v.y * sy, _v.z * sz);
  }
  return g;
}

function tubeAlong(a, b, r0, r1, sides = 8, part, color, builder) {
  const d = _v.subVectors(b, a), len = d.length();
  const geo = new THREE.CylinderGeometry(r1, r0, len, sides, 1, false);
  const q = new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 1, 0), d.clone().normalize());
  const m = new THREE.Matrix4().compose(a.clone().add(b).multiplyScalar(0.5), q, new THREE.Vector3(1, 1, 1));
  builder.add(geo, part, color, m);
}

const LEATHER = [0.055, 0.042, 0.04], LEATHER2 = [0.085, 0.064, 0.055], GOLD = [0.8, 0.55, 0.2], STEEL = [0.11, 0.125, 0.17];
const RUNE = [0.05, 0.05, 0.06], CRYS = [0.35, 0.35, 0.4];

function buildHand(mirror) {
  const B = new Builder();
  const M = (x, y, z, rx = 0, ry = 0, rz = 0, s = 1) => new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromEuler(new THREE.Euler(rx, ry, rz)), new THREE.Vector3(s, s, s));
  // fist (right hand: back of the hand faces +X, thumb on top, fingers wrap the grip tube along Z)
  B.add(roundedBox(0.05, 0.068, 0.088, 0.45), PART.LEATHER, LEATHER, M(0.014, -0.004, 0.006, 0, 0, -0.18));
  // curled fingers: four rounded segments on the palm side
  for (let i = 0; i < 4; i++) {
    const z = -0.03 + i * 0.02, s = 1 - i * 0.06;
    B.add(roundedBox(0.03 * s, 0.026, 0.019, 0.55), PART.LEATHER, LEATHER2, M(-0.016, -0.024 + i * 0.002, z, 0, 0, 0.35));
  }
  // knuckle plates (gold) along the top-outer edge
  for (let i = 0; i < 4; i++) {
    const z = -0.03 + i * 0.02;
    B.add(roundedBox(0.012, 0.016, 0.016, 0.3, 1), PART.GOLD, GOLD, M(0.036, 0.022 - i * 0.002, z, 0, 0, -0.5));
  }
  // back-of-hand plate (steel) + gold rim
  B.add(roundedBox(0.008, 0.048, 0.07, 0.3, 1), PART.STEEL, STEEL, M(0.04, -0.006, 0.01, 0, 0, -0.2));
  B.add(roundedBox(0.004, 0.02, 0.02, 0.2, 1), PART.RUNE, RUNE, M(0.0445, -0.004, 0.01, 0.785, 0, -0.2));
  // thumb over the top
  tubeAlong(new THREE.Vector3(0.0, 0.026, 0.035), new THREE.Vector3(-0.012, 0.034, -0.012), 0.012, 0.011, 7, PART.LEATHER, LEATHER2, B);
  B.add(new THREE.SphereGeometry(0.0115, 7, 5), PART.LEATHER, LEATHER2, M(-0.013, 0.034, -0.014));
  // bracer along the forearm (down-back from the fist)
  const dir = new THREE.Vector3(0.06, -0.48, 0.875).normalize();
  const a = new THREE.Vector3(0.012, -0.02, 0.045);
  const at = (t) => a.clone().addScaledVector(dir, t);
  tubeAlong(at(0.0), at(0.03), 0.031, 0.034, 10, PART.LEATHER, LEATHER, B);          // wrist
  tubeAlong(at(0.03), at(0.15), 0.038, 0.045, 8, PART.STEEL, STEEL, B);              // bracer body
  tubeAlong(at(0.026), at(0.036), 0.041, 0.041, 8, PART.GOLD, GOLD, B);              // trims
  tubeAlong(at(0.145), at(0.155), 0.048, 0.048, 8, PART.GOLD, GOLD, B);
  tubeAlong(at(0.082), at(0.094), 0.0435, 0.0445, 8, PART.RUNE, RUNE, B);            // rune band
  // emblem diamond on the outer face of the bracer
  const em = at(0.06).add(new THREE.Vector3(0.042, 0.004, 0.0));
  B.add(new THREE.OctahedronGeometry(0.014, 0), PART.GOLD, GOLD, new THREE.Matrix4().compose(em, new THREE.Quaternion(), new THREE.Vector3(0.35, 1, 0.7)));
  B.add(new THREE.OctahedronGeometry(0.008, 0), PART.RUNE, RUNE, new THREE.Matrix4().compose(em.clone().add(new THREE.Vector3(0.003, 0, 0)), new THREE.Quaternion(), new THREE.Vector3(0.4, 1, 0.7)));
  // crystal (centred at the origin; the vertex shader spins + places it): elongated hexagonal bipyramid
  const cg = new THREE.CylinderGeometry(0.016, 0.016, 0.026, 6, 1, true);
  const top = new THREE.ConeGeometry(0.016, 0.026, 6, 1, true); top.translate(0, 0.026, 0);
  const bot = new THREE.ConeGeometry(0.016, 0.02, 6, 1, true); bot.rotateX(Math.PI); bot.translate(0, -0.023, 0);
  B.add(cg, PART.CRYSTAL, CRYS); B.add(top, PART.CRYSTAL, CRYS); B.add(bot, PART.CRYSTAL, CRYS);
  return B.build(mirror);
}

// ------------------------------------------------------------------------------------ material
function makeMaterial(u) {
  const mat = new THREE.MeshPhongMaterial({ vertexColors: true, shininess: 48, specular: new THREE.Color(0.5, 0.46, 0.4), fog: false });
  mat.onBeforeCompile = (shader) => {
    Object.assign(shader.uniforms, u);
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', `#include <common>
attribute float aPart;
uniform float uSpin; uniform vec3 uCrystalPos; uniform float uCrystalScale; uniform float uBodyVis;
varying float vPart; varying vec3 vLocal;
vec3 spinY(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z); }`)
      .replace('#include <beginnormal_vertex>', `#include <beginnormal_vertex>
if (aPart > 3.5) objectNormal = spinY(objectNormal, uSpin);`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>
vPart = aPart; vLocal = position;
if (aPart > 3.5) transformed = spinY(transformed, uSpin) * uCrystalScale + uCrystalPos;
else transformed *= uBodyVis;   // realistic arms active: collapse the gauntlet (degenerate triangles)`);
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', `#include <common>
uniform vec3 uColor; uniform float uGlow; uniform float uDim; uniform float uFill; uniform float uFlash; uniform float uTime;
varying float vPart; varying vec3 vLocal;`)
      .replace('#include <specularmap_fragment>', `#include <specularmap_fragment>
specularStrength = vPart > 3.5 ? 1.4 : (vPart > 0.5 && vPart < 2.5 ? 1.0 : (vPart > 2.5 ? 0.3 : 0.12));`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
{
  vec3 V = normalize(vViewPosition);
  float rim = pow(1.0 - abs(dot(V, normal)), 2.0);
  if (vPart > 3.5) {
    float h = clamp(vLocal.y / 0.098 + 0.5, 0.0, 1.0);
    float filled = smoothstep(h - 0.04, h + 0.04, uFill);
    float lit = mix(0.18, 1.0, filled) * (1.0 - 0.55 * uDim);
    float facet = 0.75 + 0.25 * sin(vLocal.y * 160.0 + uTime * 2.0);
    diffuseColor.rgb = uColor * 0.25;
    totalEmissiveRadiance += uColor * (0.55 + 1.6 * uGlow + 2.5 * uFlash) * lit * facet;
    totalEmissiveRadiance += mix(uColor, vec3(1.0), 0.5) * rim * (0.6 + uGlow) * lit;
    totalEmissiveRadiance += vec3(1.0) * uFlash * 0.6 + vec3(1.0) * uGlow * uGlow * 0.35 * filled;
  } else if (vPart > 2.5) {
    float flow = 0.55 + 0.45 * sin(uTime * 3.0 + (vLocal.x + vLocal.z) * 140.0);
    totalEmissiveRadiance += uColor * (0.35 + 1.3 * uGlow + 1.8 * uFlash) * flow * (1.0 - 0.5 * uDim);
  } else if (vPart > 0.5 && vPart < 1.5) {
    totalEmissiveRadiance += vec3(0.25, 0.16, 0.05) * rim + uColor * uFlash * 0.25;
  } else {
    totalEmissiveRadiance += uColor * rim * (0.05 + 0.25 * uGlow);
  }
}`);
  };
  mat.customProgramCacheKey = () => 'magic-handview-v1';
  return mat;
}

// ------------------------------------------------------------------------------------ glyph
function makeGlyph() {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 128;
  const tex = new THREE.CanvasTexture(canvas);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.generateMipmaps = true; tex.minFilter = THREE.LinearMipmapLinearFilter;
  // normal blending: an additive white glyph over the bright halo saturates into a white block for pale colours
  const mat = new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false, toneMapped: false, fog: false, opacity: 0.7 });
  const mesh = new THREE.Mesh(new THREE.PlaneGeometry(0.036, 0.036), mat);
  mesh.renderOrder = 15; mesh.name = 'hand-glyph'; mesh.frustumCulled = false;
  return { canvas, tex, mesh, glyph: '' };
}
function drawGlyph(G, glyph, css) {
  if (G.glyph === glyph + css) return;
  G.glyph = glyph + css;
  const ctx = G.canvas.getContext('2d');
  ctx.clearRect(0, 0, 128, 128);
  ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
  ctx.font = 'bold 84px "Noto Serif JP", "Hiragino Mincho ProN", "Yu Mincho", serif';
  ctx.lineJoin = 'round';
  // coloured aura around a dark ink outline keeps every stroke readable over the halo, then the spell colour with a
  // pale sheen on its upper half (inside the strokes only)
  ctx.shadowColor = css; ctx.shadowBlur = 16;
  ctx.lineWidth = 11; ctx.strokeStyle = 'rgba(14,9,24,0.82)'; ctx.strokeText(glyph, 64, 68);
  ctx.shadowBlur = 0;
  ctx.lineWidth = 5; ctx.strokeStyle = 'rgba(8,5,14,0.9)'; ctx.strokeText(glyph, 64, 68);
  ctx.fillStyle = css; ctx.fillText(glyph, 64, 68);
  ctx.globalCompositeOperation = 'source-atop';
  const gr = ctx.createLinearGradient(0, 26, 0, 70);
  gr.addColorStop(0, 'rgba(255,255,255,0.6)'); gr.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = gr; ctx.fillRect(0, 0, 128, 128);
  ctx.globalCompositeOperation = 'source-over';
  G.tex.needsUpdate = true;
}

// ------------------------------------------------------------------------------------ HandView
export class HandView {
  constructor(spells) {
    this.spells = spells; this.game = spells.game;
    this.hands = {};
    this.visible = true;
  }
  init() {
    const rig = this.game.rig;
    if (!rig) return;
    const time = { value: 0 };
    this.time = time;
    for (const side of ['left', 'right']) {
      const u = {
        uColor: { value: new THREE.Color(1, 1, 1) }, uGlow: { value: 0 }, uDim: { value: 0 }, uFill: { value: 1 }, uFlash: { value: 0 },
        uTime: time, uSpin: { value: 0 }, uCrystalPos: { value: CRYSTAL_POS.clone() }, uCrystalScale: { value: 1 }, uBodyVis: { value: 1 },
      };
      const body = new THREE.Mesh(buildHand(side === 'left'), makeMaterial(u));
      body.name = `magic-hand-${side}`; body.frustumCulled = false;
      const glyph = makeGlyph();
      glyph.mesh.position.copy(GLYPH_POS); if (side === 'left') glyph.mesh.position.x *= -1;
      const group = new THREE.Group(); group.name = `magic-handview-${side}`;
      group.add(body, glyph.mesh);
      rig.hands[side].root.add(group);
      this.hands[side] = {
        side, group, body, u, glyph, shownId: null, key: null, keyLocked: false, keyOff: null, dirty: false, defId: undefined, model: null, mdef: null, offhand: false,
        models: new Map(), flash: 0, equipT: 99, castAt: -9, chanAt: -9,
        charge: 0, spin: Math.random() * 6, color: new THREE.Color(1, 1, 1),
      };
    }
    this.game.events?.on?.('spell:cast', (pl) => {
      if (!pl || pl.remote || pl.caster !== this.spells.localCaster) return;
      if (pl.side === 'both') { this._flash('left', pl); this._flash('right', pl); } else this._flash(pl.side, pl);
    });
  }
  /** Cast flare of a hand's focus; channel pulses (rapid re-casts) only flicker it. */
  _flash(side, pl) {
    const h = this.hands[side];
    if (!h) return;
    const now = this.game.time?.now ?? 0;
    const pulse = now - h.castAt < CHANNEL_GAP || !!(pl && pl.extra && pl.extra.channel);
    h.castAt = now;
    if (pulse) { h.chanAt = now; h.flash = Math.max(h.flash, 0.3); } else h.flash = 1;
  }
  onEquip(side) { const h = this.hands[side]; if (h) h.dirty = true; }
  setVisible(v) { this.visible = !!v; for (const s in this.hands) this.hands[s].group.visible = this.visible; }

  /**
   * Shown entry of a hand: its own def, or (locked by a twoHanded def in the other hand) nothing / offDef's model.
   * h.shownId = id of the def whose model is shown (core.js heldModel animates it only for that def's own hand).
   */
  _sync(h, def, locked, offDef) {
    const id = def ? def.id : null, offId = offDef ? offDef.id : null;
    if (!h.dirty && h.key === id && h.keyLocked === locked && h.keyOff === offId) return;
    h.dirty = false; h.key = id; h.keyLocked = locked; h.keyOff = offId;
    if (h.defId !== id) { h.defId = id; h.equipT = 0; }
    if (h.model) { h.model.parent?.remove(h.model); h.model = null; }
    h.color.set(def ? def.color : '#ffffff');
    if (def) drawGlyph(h.glyph, def.glyph || '?', def.color || '#ffffff');
    const md = locked ? offDef : def;
    h.model = md && md.model ? this._model(h, md) : null;
    h.mdef = h.model ? md : null;
    h.offhand = !!(h.model && locked);
    h.shownId = h.model ? md.id : id;
    if (h.offhand) {                                  // a cached instance may still carry its last animated pose
      const b = h.model.userData.base;
      if (b) { h.model.position.copy(b.pos); h.model.quaternion.copy(b.quat); h.model.scale.copy(b.scale); }
    }
  }
  _model(h, def) {
    if (h.models.has(def.id)) return h.models.get(def.id);
    let m = this.spells.modelInstance(def.id);
    if (m) {
      // grip spaces of the two hands are mirror images (+X = back of the hand): mirror the offset for the left hand
      const off = def.modelOffset, L = h.side === 'left';
      if (off?.pos) { m.position.fromArray(off.pos); if (L) m.position.x = -m.position.x; }
      if (off?.rot) m.rotation.set(off.rot[0], L ? -off.rot[1] : off.rot[1], L ? -off.rot[2] : off.rot[2]);
      if (L && def.mirrorLeft) m.scale.x *= -1;
      m.traverse((o) => { o.frustumCulled = false; });
    }
    h.models.set(def.id, m || null);
    return m || null;
  }

  /** Arms attach point of a hand (Object3D) or null. */
  _attach(side) {
    const arms = this.game.arms;
    if (!arms || arms.__null || typeof arms.attachPoint !== 'function') return null;
    let ap = null;
    try { ap = arms.attachPoint(side); } catch (e) { ap = null; }
    return ap && ap.isObject3D ? ap : null;
  }

  /** Finger pose hint for the realistic arms (null-safe). */
  _pose(side, ctx, h, def, holding, xr) {
    const arms = this.game.arms;
    if (!arms || arms.__null || arms.active !== true || typeof arms.setPose !== 'function') return;
    const st = ctx.state || {};
    let name = null, w = 0;
    const md = h.mdef;
    if (st.pose && !h.offhand) { name = st.pose; w = st.poseWeight ?? 1; }
    else if (h.model && md && md.handle !== false) {
      name = 'grip'; w = 1;
      // flat mode: heldPose (core.js) tilts the model by def.desktopPitch inside the attach frame (it has run once
      // the model has its base pose); the fist turns with it so the handle stays in the fist channel
      const dp = md.desktopPitch;
      if (dp && !xr && !h.offhand && h.model.userData.base && typeof arms.setGripPitch === 'function') { try { arms.setGripPitch(side, dp); } catch (e) { /* older arms */ } }
    }
    else if (holding) { name = 'cast'; w = 0.7; }
    else {
      const other = this.spells.localCaster.ctx[side === 'left' ? 'right' : 'left'];
      const od = other.def;
      if (od && od.twoHanded && od.category === 'bow' && !(def && def.twoHanded)) { name = 'draw'; w = other.state?.draw ?? (other.active ? 1 : 0); }
      else if (def && def.kind === 'spell' && (ctx.active || h.charge > 0.02)) { name = 'cast'; w = Math.max(0.15, Math.min(1, h.charge)); }
    }
    if (name) { try { arms.setPose(side, name, w); } catch (e) { /* arms in progress */ } }
  }

  update(dt) {
    const g = this.game, caster = this.spells.localCaster, rig = g.rig;
    if (!caster || !rig || !this.hands.right) return;
    this.time.value = g.time.real;
    const menu = !!g.ui?.isMenuOpen?.();
    const fx = this.spells.fx, now = g.time.now;
    const xr = !!rig.isXR;
    const armsOn = g.arms?.active === true && !g.arms.__null;
    for (const side of ['left', 'right']) {
      const h = this.hands[side], hand = rig.hands[side], ctx = caster.ctx[side];
      const show = this.visible && hand.connected !== false && g.player?.alive !== false && !(armsOn && g.arms.severed?.[side]);   // a severed arm shows no focus / glow / held model
      const def = ctx.def;
      const otherDef = caster.ctx[side === 'left' ? 'right' : 'left'].def;
      const locked = !!(otherDef && otherDef.twoHanded && !(def && def.twoHanded));   // SpellCaster ignores this hand
      this._sync(h, def, locked, locked && otherDef.offhandModel && otherDef.model ? otherDef : null);
      // parenting: the focus group follows the realistic hand when arms are active, held models follow the
      // arms attach point whenever there is one (re-attached if it changes)
      const ap = this._attach(side);
      const groupParent = armsOn && ap ? ap : hand.root;
      if (h.group.parent !== groupParent) groupParent.add(h.group);
      if (h.model) { const mp = ap || hand.root; if (h.model.parent !== mp) mp.add(h.model); h.model.visible = show; }
      h.group.visible = show;
      if (!show) continue;
      const onArms = groupParent !== hand.root;
      h.u.uBodyVis.value = armsOn ? 0 : 1;
      const crystalOn = !h.model && !locked;
      // state
      const target = Math.max(ctx.active ? (ctx.state.charge ?? 0.35) : 0, caster.fusion ? 0.8 : 0);
      h.charge += (target - h.charge) * (1 - Math.exp(-dt * (target > h.charge ? 14 : 6)));
      h.flash = Math.max(0, h.flash - dt * 5);
      h.equipT += dt;
      const holding = !!g.telekinesis?.isHolding?.(hand);
      this._pose(side, ctx, h, def, holding, xr);
      const fizz = now - ctx.fizzleAt < 0.35 ? 1 - (now - ctx.fizzleAt) / 0.35 : 0;
      const cdFrac = caster.cooldownFrac(side);
      const afford = def ? caster.canAfford(def) : true;
      const u = h.u;
      _c.copy(h.color);
      if (fizz > 0) _c.lerp(_red, fizz * 0.85);
      if (h.flash > 0) _c.lerp(_white, h.flash * 0.25);
      u.uColor.value.copy(_c);
      u.uGlow.value = h.charge;
      u.uFlash.value = h.flash;
      u.uDim.value = (afford ? 0 : 0.75) + (menu ? 0.3 : 0);
      u.uFill.value = 1 - cdFrac;
      h.spin += dt * (1.2 + 9 * h.charge + 14 * h.flash);
      u.uSpin.value = h.spin;
      const pop = h.equipT < 0.3 ? 0.6 + 0.4 * Math.sin(Math.min(1, h.equipT / 0.3) * Math.PI * 0.5) + 0.25 * Math.sin(h.equipT / 0.3 * Math.PI) : 1;
      u.uCrystalScale.value = crystalOn ? (1 + 0.35 * h.charge + 0.3 * h.flash) * pop * (def && def.ult ? 1.15 : 1) * (onArms ? 0.85 : 1) : 0;
      const cp = u.uCrystalPos.value;
      cp.copy(onArms ? ARMS_CRYSTAL : CRYSTAL_POS); if (side === 'left' && !onArms) cp.x = -cp.x;
      cp.y += Math.sin(g.time.real * 2.1 + (side === 'left' ? 1.3 : 0)) * 0.004 + (onArms ? 0.02 * h.charge : 0);
      if (fizz > 0) { cp.x += (Math.random() - 0.5) * 0.008 * fizz; cp.z += (Math.random() - 0.5) * 0.008 * fizz; }
      // world pose of the group's parent (hand grip or arms attach point)
      if (onArms) { groupParent.updateWorldMatrix(true, false); groupParent.matrixWorld.decompose(_wp, _wq, _ws); }
      else { _wp.copy(hand.pos); _wq.copy(hand.quat); }
      // glyph billboard (faces the head)
      const gm = h.glyph.mesh;
      gm.visible = crystalOn && !!def;
      if (gm.visible) {
        gm.position.copy(onArms ? ARMS_GLYPH : GLYPH_POS); if (side === 'left' && !onArms) gm.position.x *= -1;
        _q.copy(_wq).invert();
        gm.quaternion.copy(_q).multiply(rig.headQuat);
        const k = h.equipT < 1.5 ? 1 : 0.55;
        gm.material.opacity = (menu ? 0.25 : k) * (afford ? 1 : 0.5);
        const s = h.equipT < 0.25 ? 0.5 + 2 * h.equipT : 1;
        gm.scale.setScalar(s * (xr ? 1 : 0.9) * (onArms ? 0.85 : 1));
      }
      // halo + charge motes (shared glow batch), hidden while a menu is open
      if (menu || !crystalOn) continue;
      _p.copy(cp).applyQuaternion(_wq).add(_wp);
      const c = u.uColor.value, lit = (afford ? 1 : 0.35) * (0.35 + 0.65 * (1 - cdFrac));
      // while channelling, the spell draws its own palm glow: keep the focus halo small and soft under it
      const chan = now - h.chanAt < CHANNEL_HOLD ? 1 : 0;
      // a cast flash only swells the halo a little and softens its core: the spell's own release burst sits right
      // here (a charged fireball leaves the palm on that frame), and a big white core on top of it glares
      const hr = 0.05 + 0.09 * h.charge + 0.05 * h.flash;
      const core = chan ? 0.25 : (0.2 + 0.6 * h.charge) * (1 - 0.6 * h.flash);
      fx.glows.add(_p.x, _p.y, _p.z, chan ? Math.min(hr, 0.085) : hr, c.r, c.g, c.b, (0.4 + 0.6 * h.charge) * lit * (chan ? 0.55 : 1), core);
      if (h.charge > 0.05) {
        const n = 2 + Math.round(h.charge * 4), t = g.time.real;
        for (let i = 0; i < n; i++) {
          const a = t * (4 + 6 * h.charge) + i * 6.283 / n, r = 0.03 + 0.012 * Math.sin(t * 5 + i);
          _v.set(Math.cos(a) * r, Math.sin(a * 2 + i) * 0.012, Math.sin(a) * r).applyQuaternion(_wq).add(_p);
          fx.glows.add(_v.x, _v.y, _v.z, 0.012, c.r * 1.3, c.g * 1.3, c.b * 1.3, 0.9 * h.charge, 0.9);
        }
      }
    }
  }
}
