// Pooled projectile system used by spells, weapons, items AND enemies.
//
// projectiles.spawn(type, pos, vel, owner, opts) -> projectile | null
//   type: named preset ('fireball' 'iceShard' 'enemyFireball' 'boulder' 'voidCore' 'meteor' 'arrow') or
//   'custom' (fully parameterised). opts override the preset; every option is optional:
//     radius   collision radius (m)                       size     visual radius (m, default = radius)
//     style    'orb'|'shard'|'arrow'|'bolt'|'disc'|'rock' (visual family, 1 draw call per style)
//     color    css/hex/THREE.Color (instance colour)      emissive 0..1 (halo glow strength; 0 = no halo)
//     gravity  multiple of world gravity (0 = straight)   drag     1/s velocity damping
//     homing   0..1 steering toward the nearest hostile in front (re-targets every 0.25 s)
//     bounce   number of world bounces before impact      pierce   number of combatants passed through
//     life     seconds before it expires (default 4)      maxDist  metres before it expires (default 120)
//     trail    {color, width, core} | null  (ribbon trail) light    bool (pulsed point light, max 2 at once)
//     damage   direct hit damage (default 0)              dmgType  damage type (default 'magic')
//     explode  {radius, damage, force, fire, cold, shock, crater, vfx} — blast at impact (authority aware)
//     onHit(p, hit) -> 'continue' to keep flying; hit = {kind:'combatant'|'world'|'water'|'expire',
//              point, normal, target (Combatant|null), piece (piece|null), owner (physics owner|null)}
//     sound    looping audio name while flying            hitSound one-shot at impact
//     particles {type, rate (per s), size:[a,b], color} emitted along the flight
//     stick    bool: stays stuck where it hit (arrows)    spin     rad/s visual spin
//     status   {frozen, burn, wet, shock} applied to a combatant on direct hit
//     power    scale for damage / explosion (default 1)  data     free slot for content code
//   The projectile object: { type, style, pos, vel, owner, alive, age, radius, power, authority, data, ... }.
//   authority=false (network replays) => damage only to the local player (see kit.js).
// projectiles.deflect(pos, r, dir|null, strength, owner)   (gusts; reverses ownership when turned around)
// projectiles.reflect(p, newOwner)  (ward parry: sends it back at its caster)
// projectiles.absorb(p, by) -> {el, def, power, ...} (imbue: consumed silently; wards with absorbs(p) / onAbsorb)
// projectiles.list (live)  projectiles.clear()  projectiles.update(dt)  projectiles.postStep(dt)
import * as THREE from 'three';
import * as kit from './kit.js';
import { clamp, clamp01 } from '../core/math.js';

const MAX = 160;
const TRAIL_N = 12;
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _d = new THREE.Vector3(), _p1 = new THREE.Vector3();
const _t = new THREE.Vector3(), _n = new THREE.Vector3(), _rt = new THREE.Vector3();
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _e = new THREE.Euler();
const _c = new THREE.Color(), _c2 = new THREE.Color();
const Z_NEG = new THREE.Vector3(0, 0, -1), UP = new THREE.Vector3(0, 1, 0);
const WHITE = new THREE.Color(1, 1, 1);
const BURST_COL = { color: new THREE.Color() };      // reused burst colour override (no per-call allocation)

export const STYLES = ['orb', 'shard', 'arrow', 'bolt', 'disc', 'rock'];

/** Named presets (option defaults). Exported so content can derive from them. */
export const PRESETS = {
  custom: {},
  fireball: {
    style: 'orb', radius: 0.18, size: 0.17, color: '#ff7a2a', emissive: 1, gravity: 0, life: 3.2, damage: 0,
    explode: { radius: 3.2, damage: 28, force: 9, crater: 0.4, fire: 1, vfx: 'fire' },
    trail: { color: '#ff6a1a', width: 0.12, core: 0.5 }, particles: { type: 'fire', rate: 38, size: [0.18, 0.34] },
    sound: 'fireball_fly', hitSound: null, light: true, mode: 1,
  },
  enemyFireball: {
    style: 'orb', radius: 0.15, size: 0.13, color: '#ff5a1e', emissive: 0.9, gravity: 0, life: 4,
    explode: { radius: 1.6, damage: 8, force: 4, fire: 0.6, crater: 0, vfx: 'fire' },
    trail: { color: '#ff5014', width: 0.08, core: 0.35 }, particles: { type: 'fire', rate: 22, size: [0.12, 0.24] },
    sound: 'fireball_fly', mode: 1,
  },
  iceShard: {
    style: 'shard', radius: 0.08, size: 0.1, color: '#9fe8ff', emissive: 0.6, gravity: 0.12, life: 2.5,
    damage: 14, dmgType: 'cold', pierce: 2, status: { frozen: 1.2 },
    trail: { color: '#7fd8ff', width: 0.04, core: 0.6 }, particles: { type: 'frost', rate: 26, size: [0.05, 0.1] },
    hitSound: 'ice_hit', mode: 2,
  },
  boulder: {
    style: 'rock', radius: 0.55, size: 0.55, color: '#8a7f72', emissive: 0, gravity: 1, life: 6,
    explode: { radius: 2.6, damage: 25, force: 10, crater: 0.5, vfx: 'earth' }, debris: 3,
    trail: null, particles: { type: 'dust', rate: 10, size: [0.3, 0.6] }, spin: 3, sound: null,
  },
  voidCore: {
    style: 'orb', radius: 0.2, size: 0.2, color: '#8a6bff', emissive: 0.9, gravity: 0.35, life: 3, maxDist: 14,
    trail: { color: '#6a4bff', width: 0.07, core: 0.2 }, particles: { type: 'magic', rate: 30, size: [0.08, 0.16], color: '#a080ff' },
    sound: 'gravity_hum', mode: 0, well: { radius: 7, strength: 9, life: 3.5, burst: 12 },
  },
  meteor: {
    style: 'rock', radius: 1.1, size: 1.25, color: '#5a4436', emissive: 1, heat: 1, gravity: 0, life: 6,
    explode: { radius: 9, damage: 90, force: 22, crater: 2.2, fire: 1, vfx: 'fire' },
    trail: { color: '#ff7a1e', width: 0.9, core: 0.6 }, particles: { type: 'fire', rate: 140, size: [0.7, 1.4] },
    sound: 'meteor_fall', light: true, spin: 1.4, haloColor: '#ff8a30',
  },
  arrow: {
    style: 'arrow', radius: 0.05, size: 0.75, color: '#b08a5a', emissive: 0, gravity: 0.6, life: 8,
    damage: 22, dmgType: 'impact', stick: true, trail: { color: '#ffffff', width: 0.015, core: 0 }, hitSound: 'arrow_hit',
  },
};
/** Option keys copied from presets / opts into a projectile. */
const KEYS = ['style', 'radius', 'size', 'emissive', 'gravity', 'drag', 'homing', 'bounce', 'pierce', 'life', 'maxDist',
  'trail', 'light', 'damage', 'dmgType', 'explode', 'onHit', 'sound', 'hitSound', 'particles', 'stick', 'spin', 'status',
  'power', 'mode', 'heat', 'debris', 'well', 'glow'];
const DEFAULTS = {
  style: 'orb', radius: 0.15, size: 0, emissive: 0.8, gravity: 0, drag: 0, homing: 0, bounce: 0, pierce: 0, life: 4,
  maxDist: 120, trail: null, light: false, damage: 0, dmgType: 'magic', explode: null, onHit: null, sound: null,
  hitSound: null, particles: null, stick: false, spin: 0, status: null, power: 1, mode: 3, heat: 0, debris: 0, well: null, glow: 1,
};

class Projectile {
  constructor(i) {
    this.index = i;
    this.kind = 'projectile';
    this.alive = false;
    this.type = 'custom';
    this.pos = new THREE.Vector3();
    this.prev = new THREE.Vector3();
    this.vel = new THREE.Vector3();
    this.color = new THREE.Color();
    this.color2 = new THREE.Color();
    this.quat = new THREE.Quaternion();
    this.hits = [];
    this.trailPts = new Float32Array(TRAIL_N * 3);
    this.trailHead = 0; this.trailCount = 0;
    this.owner = null;
    this.authority = true;
    this.data = null;
    this.loop = null;
    for (const k of KEYS) this[k] = DEFAULTS[k];
  }
}

// ------------------------------------------------------------------------------------ visuals
const ENERGY_VS = `#include <common>
attribute vec4 aCol;
attribute float aSeed;
varying vec3 vN;
varying vec3 vV;
varying vec4 vCol;
varying vec3 vLocal;
varying float vSeed;
void main() {
  vec4 mv = modelViewMatrix * instanceMatrix * vec4(position, 1.0);
  vN = normalize(normalMatrix * mat3(instanceMatrix) * normal);
  vV = -mv.xyz;
  vLocal = position; vCol = aCol; vSeed = aSeed;
  gl_Position = projectionMatrix * mv;
}`;
const ENERGY_FS = `#include <common>
uniform float uTime;
varying vec3 vN;
varying vec3 vV;
varying vec4 vCol;
varying vec3 vLocal;
varying float vSeed;
float h3(vec3 p) { return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453); }
float vnoise(vec3 p) {
  vec3 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(h3(i), h3(i + vec3(1,0,0)), f.x), mix(h3(i + vec3(0,1,0)), h3(i + vec3(1,1,0)), f.x), f.y),
             mix(mix(h3(i + vec3(0,0,1)), h3(i + vec3(1,0,1)), f.x), mix(h3(i + vec3(0,1,1)), h3(i + vec3(1,1,1)), f.x), f.y), f.z);
}
void main() {
  float ndv = abs(dot(normalize(vN), normalize(vV)));
  float rim = 1.0 - ndv;
  float t = uTime * 2.6 + vSeed * 13.0;
  float n = vnoise(vLocal * 3.2 + vec3(0.0, -t * 1.3, t * 0.7)) * 0.62 + vnoise(vLocal * 7.5 + vec3(t, t * 0.6, -t)) * 0.38;
  vec3 col;
  float mode = vCol.a;
  if (mode < 0.5) {                 // void: black core, violet event-horizon rim
    float r = pow(rim, 2.2);
    col = vec3(0.012, 0.0, 0.03) + vCol.rgb * (r * 2.4 + n * r * 0.8) + vec3(0.9, 0.85, 1.0) * pow(rim, 7.0) * 1.5;
  } else if (mode < 1.5) {          // hot: white-hot heart -> colour -> deep rim, turbulent flames
    float heat = clamp(ndv * 1.15 - 0.12 + (n - 0.5) * 0.75, 0.0, 1.0);
    col = mix(vCol.rgb * 0.55, vCol.rgb * 1.5, smoothstep(0.05, 0.55, heat));
    col = mix(col, vec3(1.0, 0.95, 0.78) * 1.7, smoothstep(0.55, 0.98, heat));
  } else if (mode < 2.5) {          // crystal: cool facets, bright edges and glints
    float g = pow(rim, 1.6);
    col = vCol.rgb * (0.35 + g * 1.4) + vec3(1.0) * (pow(rim, 6.0) * 1.2 + step(0.93, n) * 0.6);
  } else {                          // plain energy
    col = vCol.rgb * (0.9 + n * 0.5) + vec3(1.0) * pow(ndv, 3.0) * 0.8;
  }
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
}`;

function arrowGeometry() {
  const parts = [];
  const shaft = new THREE.CylinderGeometry(0.012, 0.012, 0.8, 5, 1); shaft.rotateX(Math.PI / 2); parts.push(shaft);
  const head = new THREE.ConeGeometry(0.03, 0.12, 6, 1); head.rotateX(-Math.PI / 2); head.translate(0, 0, -0.46); parts.push(head);
  for (let k = 0; k < 3; k++) {
    const f = new THREE.BoxGeometry(0.002, 0.05, 0.13); f.translate(0, 0.03, 0.33); f.rotateZ(k * Math.PI * 2 / 3); parts.push(f);
  }
  const pos = [], nor = [], col = [];
  const colors = [[0.62, 0.45, 0.28], [0.75, 0.75, 0.78], [0.92, 0.9, 0.85], [0.92, 0.9, 0.85], [0.92, 0.9, 0.85]];
  parts.forEach((g, pi) => {
    const ng = g.index ? g.toNonIndexed() : g;
    ng.computeVertexNormals();
    const p = ng.attributes.position, n = ng.attributes.normal;
    for (let i = 0; i < p.count; i++) {
      pos.push(p.getX(i), p.getY(i), p.getZ(i)); nor.push(n.getX(i), n.getY(i), n.getZ(i));
      col.push(...colors[pi]);
    }
  });
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('normal', new THREE.Float32BufferAttribute(nor, 3));
  g.setAttribute('color', new THREE.Float32BufferAttribute(col, 3));
  return g;
}

function rockGeometry() {
  const g = new THREE.IcosahedronGeometry(1, 1);
  const p = g.attributes.position;
  const col = new Float32Array(p.count * 3);
  // jitter by position hash (identical shared vertices move together: non-indexed copies keep same coords)
  for (let i = 0; i < p.count; i++) {
    const x = p.getX(i), y = p.getY(i), z = p.getZ(i);
    const h = Math.sin(x * 12.9898 + y * 78.233 + z * 37.719) * 43758.5453;
    const k = 0.82 + 0.3 * (h - Math.floor(h));
    p.setXYZ(i, x * k, y * k * 0.92, z * k);
    const crack = (h * 7.3 - Math.floor(h * 7.3)) < 0.22 ? 0.35 : 1;
    col[i * 3] = col[i * 3 + 1] = col[i * 3 + 2] = (0.75 + 0.25 * k) * crack;
  }
  g.setAttribute('color', new THREE.BufferAttribute(col, 3));
  g.computeVertexNormals();
  return g;
}

class StyleMesh {
  constructor(name, geometry, material, max, lit) {
    this.lit = lit;
    this.max = max;
    if (!lit) {
      this.aCol = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
      this.aSeed = new THREE.InstancedBufferAttribute(new Float32Array(max), 1).setUsage(THREE.DynamicDrawUsage);
      geometry.setAttribute('aCol', this.aCol); geometry.setAttribute('aSeed', this.aSeed);
    } else {
      this.aHeat = new THREE.InstancedBufferAttribute(new Float32Array(max), 1).setUsage(THREE.DynamicDrawUsage);
      geometry.setAttribute('aHeat', this.aHeat);
    }
    this.mesh = new THREE.InstancedMesh(geometry, material, max);
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    if (lit) { this.mesh.setColorAt(0, WHITE); this.mesh.instanceColor.setUsage(THREE.DynamicDrawUsage); }
    this.mesh.frustumCulled = false; this.mesh.count = 0; this.mesh.visible = false; this.mesh.name = `proj-${name}`;
    this.n = 0;
  }
  add(m, color, mode, seed) {
    if (this.n >= this.max) return;
    const i = this.n++;
    this.mesh.setMatrixAt(i, m);
    if (this.lit) { this.mesh.setColorAt(i, color); this.aHeat.array[i] = mode; }
    else { const a = this.aCol.array; a[i * 4] = color.r; a[i * 4 + 1] = color.g; a[i * 4 + 2] = color.b; a[i * 4 + 3] = mode; this.aSeed.array[i] = seed; }
  }
  flush() {
    this.mesh.count = this.n; this.mesh.visible = this.n > 0;
    if (!this.n) return;
    this.mesh.instanceMatrix.needsUpdate = true;
    if (this.lit) { this.mesh.instanceColor.needsUpdate = true; this.aHeat.needsUpdate = true; }
    else { this.aCol.needsUpdate = true; this.aSeed.needsUpdate = true; }
  }
}

function litMaterial(key) {
  const m = new THREE.MeshLambertMaterial({ vertexColors: true, flatShading: true });
  m.onBeforeCompile = (shader) => {
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', '#include <common>\nattribute float aHeat;\nvarying float vHeat;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvHeat = aHeat;');
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', '#include <common>\nvarying float vHeat;')
      .replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\nfloat crackK = 1.0 - smoothstep(0.25, 0.5, vColor.r);\ntotalEmissiveRadiance += vec3(1.0, 0.42, 0.08) * vHeat * (0.25 + crackK * 2.2);');
  };
  m.customProgramCacheKey = () => key;
  return m;
}

// ------------------------------------------------------------------------------------ system
export class Projectiles {
  constructor(game) {
    this.game = game;
    this.list = [];
    this.pool = [];
    for (let i = 0; i < MAX; i++) this.pool.push(new Projectile(i));
    this.free = this.pool.slice().reverse();
    this.styles = {};
    this.time = { value: 0 };
    this._hit = { kind: 'world', point: new THREE.Vector3(), normal: new THREE.Vector3(), target: null, piece: null, owner: null, t: 0 };
    this._exOpts = { radius: 3, damage: 20, force: 8, crater: 0, fire: 0, cold: 0, shock: 0, vfx: 'fire', owner: null, type: undefined, sound: undefined };
    this._lightsActive = 0;
    this._pe = { dir: new THREE.Vector3(), spread: 0.6, speed: [0.3, 1.2], size: [0.2, 0.3], life: [0.25, 0.5], color: undefined, gravity: undefined, drag: undefined };
    this._accum = new Float32Array(MAX);
    this.stats = { live: 0, ms: 0 };
  }

  init(scene) {
    const energy = (name, geo, max) => {
      const mat = new THREE.ShaderMaterial({ vertexShader: ENERGY_VS, fragmentShader: ENERGY_FS, uniforms: { uTime: this.time }, fog: false, toneMapped: false });
      return new StyleMesh(name, geo, mat, max, false);
    };
    const shard = new THREE.OctahedronGeometry(1, 0); shard.scale(0.45, 0.45, 1.6);
    const disc = new THREE.CylinderGeometry(1, 1, 0.16, 20, 1); disc.rotateX(Math.PI / 2);
    this.styles.orb = energy('orb', new THREE.IcosahedronGeometry(1, 3), 96);
    this.styles.bolt = energy('bolt', new THREE.IcosahedronGeometry(1, 2), 64);
    this.styles.shard = energy('shard', shard, 96);
    this.styles.disc = energy('disc', disc, 32);
    this.styles.arrow = new StyleMesh('arrow', arrowGeometry(), litMaterial('proj-arrow-v1'), 96, true);
    this.styles.rock = new StyleMesh('rock', rockGeometry(), litMaterial('proj-rock-v1'), 48, true);
    for (const k of STYLES) scene.add(this.styles[k].mesh);
  }

  // ------------------------------------------------------------------ API
  spawn(type, pos, vel, owner, opts = {}) {
    if (type === 'thrown') return null;                      // thrown debris is simulated by Pieces/Telekinesis
    const p = this.free.pop();
    if (!p) return null;
    const preset = PRESETS[type] || PRESETS.custom;
    for (let i = 0; i < KEYS.length; i++) {
      const k = KEYS[i];
      const ov = opts ? opts[k] : undefined;
      p[k] = ov !== undefined ? ov : preset[k] !== undefined ? preset[k] : DEFAULTS[k];
    }
    if (!this.styles[p.style]) p.style = 'orb';
    if (!p.size) p.size = p.radius;
    kit.colorOf((opts && opts.color) ?? preset.color ?? '#ffffff', p.color);
    kit.colorOf((opts && opts.haloColor) ?? preset.haloColor ?? p.color, p.color2);
    p.type = type; p.alive = true; p.owner = owner || null; p.authority = opts?.authority !== false;
    p.pos.copy(pos); p.prev.copy(pos); p.vel.copy(vel);
    p.age = 0; p.travelled = 0; p.hits.length = 0; p.parked = false; p.stuck = false; p.homingTarget = null; p.homingT = 0;
    p.data = opts?.data ?? null; p.seed = Math.random(); p.lightT = 0; p.spinA = Math.random() * 6.28;
    p.trailHead = 0; p.trailCount = 0; p.wellPending = false;
    p.timeScale = 1;                                         // spell time scale (src/arsenal/lib/timefx.js)
    if (p.style === 'orb' && p.mode === 3 && (p.emissive > 0.5)) p.mode = 1;
    this._accum[p.index] = 0;
    this._pushTrail(p);
    p.loop = p.sound ? (this.game.audio?.play?.(p.sound, p.pos, { loop: true, volume: type === 'meteor' ? 1.2 : 0.55 }) || null) : null;
    this.list.push(p);
    return p;
  }

  /** Gust push on projectiles. dir (unit) = directional push; null = radial from pos. */
  deflect(pos, radius, dir, strength, owner) {
    for (const p of this.list) {
      if (!p.alive || p.parked || p.owner === owner) continue;
      _d.subVectors(p.pos, pos);
      const dist = _d.length();
      if (dist > radius) continue;
      const k = 1 - dist / radius;
      _v.copy(p.vel);
      if (dir) p.vel.addScaledVector(dir, strength * 2.2 * k);
      else p.vel.addScaledVector(_d.normalize(), strength * 2.2 * k);
      if (owner && p.vel.dot(_v) < 0) { p.owner = owner; p.authority = owner.kind !== 'remote'; p.hits.length = 0; }
    }
  }

  /** Send a projectile back at its caster (ward parry). */
  reflect(p, newOwner) {
    if (!p || !p.alive) return;
    const prevOwner = p.owner, speed = Math.max(p.vel.length(), 18) * 1.15;
    if (prevOwner && prevOwner.alive) {
      kit.aimPointOf(prevOwner, _rt);                  // own temp: callers hold the hit point in _t
      p.vel.subVectors(_rt, p.pos).normalize().multiplyScalar(speed);
    } else p.vel.multiplyScalar(-1.15);
    p.owner = newOwner || null; p.authority = !newOwner || newOwner.kind !== 'remote';
    p.age = 0; p.travelled = 0; p.hits.length = 0; p.homingTarget = prevOwner || null;
  }

  /**
   * Consume a projectile into a weapon / shield / palm (imbue, arsenal lib/imbue.js): no impact, no explosion, no
   * onHit. Returns a REUSED info object { el, def, power, damage, type, style, color (THREE.Color), pos (Vector3) }
   * (el: 'fire'|'frost'|'storm'|'water'|'void'|'earth'|'light'|'nature'|'wind'|'arcane'|'rift'|null for plain
   * arrows / bolts / rocks without magic) or null when p is not alive. Emits 'projectile:absorb' { p, by, el }.
   */
  absorb(p, by = null) {
    if (!p || !p.alive) return null;
    const info = this._absorbInfo || (this._absorbInfo = { el: null, def: null, power: 1, damage: 0, type: '', style: '', color: new THREE.Color(), pos: new THREE.Vector3() });
    const d = p.data, ex = p.explode, st = p.status, dt = p.dmgType;
    let el = d && typeof d.el === 'string' ? d.el : null;
    if (!el) {
      if (dt === 'fire' || (ex && ex.fire > 0) || (st && st.burn) || p.heat > 0 || p.type === 'fireball' || p.type === 'enemyFireball' || p.type === 'meteor') el = 'fire';
      else if (dt === 'cold' || (ex && ex.cold > 0) || (st && (st.frozen || st.frozenAdd)) || p.type === 'iceShard') el = 'frost';
      else if (dt === 'shock' || (ex && ex.shock > 0) || (st && st.shock)) el = 'storm';
      else if (st && st.wet) el = 'water';
      else if (p.well || p.type === 'voidCore' || (p.style === 'orb' && p.mode === 0)) el = 'void';
      else if (p.style === 'rock' || (ex && ex.vfx === 'earth')) el = (p.emissive > 0.3 || dt === 'magic') ? 'earth' : null;
      else if (dt === 'magic' && p.emissive > 0) el = 'arcane';
    }
    info.el = el; info.def = (d && d.def) || null; info.power = p.power ?? 1;
    info.damage = (p.damage || 0) + (ex ? ex.damage || 0 : 0); info.type = p.type; info.style = p.style;
    info.color.copy(p.color); info.pos.copy(p.pos);
    const g = this.game;
    BURST_COL.color.copy(p.color);
    g.particles?.burst?.('magicSparkle', p.pos, 0.45, null, BURST_COL);
    g.events?.emit?.('projectile:absorb', { p, by, el });
    this._kill(p, this.list.indexOf(p));
    return info;
  }

  clear() { for (let i = this.list.length - 1; i >= 0; i--) this._kill(this.list[i], i); }

  // ------------------------------------------------------------------ simulation (before the physics step)
  update(frameDt) {
    const t0 = performance.now();
    const g = this.game, wells = g.worldFX?.wells, grav = g.physics?.world?.gravity?.y ?? -9.81;
    for (let i = this.list.length - 1; i >= 0; i--) {
      const p = this.list[i];
      if (!p.alive) { this._kill(p, i); continue; }
      const dt = p.timeScale === 1 || p.timeScale === undefined ? frameDt : frameDt * p.timeScale;   // per-projectile time (timefx.js)
      p.age += dt;
      if (p.age > p.life) {
        if (p.well && !p.parked) { this._makeWell(p); continue; }
        this._expire(p, i); continue;
      }
      if (p.parked) continue;
      // forces
      if (p.gravity) p.vel.y += grav * p.gravity * dt;
      if (p.drag) p.vel.multiplyScalar(1 / (1 + p.drag * dt));
      if (wells && wells.length) {
        for (const w of wells) {
          if (w.owner === p.owner) continue;
          _d.subVectors(w.pos, p.pos);
          const dist = _d.length(), R = w.radius * 1.4;
          if (dist > R || dist < 0.2) continue;
          p.vel.addScaledVector(_d.divideScalar(dist), w.strength * 4.5 * (1 - dist / R) * dt);
        }
      }
      if (p.homing > 0) this._steer(p, dt);
      // sweep
      _d.copy(p.vel).multiplyScalar(dt);
      const len = _d.length();
      if (len < 1e-6) continue;
      _d.divideScalar(len);
      p.prev.copy(p.pos);
      const hit = this._sweep(p, p.pos, _d, len);
      if (hit) {
        if (hit.kind === 'ward') continue;                      // handled (blocked or reflected)
        p.pos.copy(p.prev).addScaledVector(_d, Math.max(0, hit.t - 0.02));
        p.travelled += hit.t;
        if (this._impact(p, hit, _d)) { this._kill(p, this.list.indexOf(p)); }
        continue;
      }
      p.pos.addScaledVector(_d, len);
      p.travelled += len;
      if (p.travelled > p.maxDist) {
        if (p.well) { this._makeWell(p); continue; }
        this._expire(p, i); continue;
      }
      if (p.pos.y < -40) { this._kill(p, i); continue; }
    }
    this.stats.ms = performance.now() - t0;
  }

  _steer(p, dt) {
    const g = this.game;
    p.homingT -= dt;
    if (p.homingT <= 0) {
      p.homingT = 0.25;
      const sp = p.vel.length() || 1;
      _v.copy(p.vel).divideScalar(sp);
      p.homingTarget = kit.assistDir(g, p.owner, p.pos, _v, 50, 45, _v2) ? kit.lastAssistTarget() : (p.homingTarget && p.homingTarget.alive ? p.homingTarget : null);
    }
    const tgt = p.homingTarget;
    if (!tgt || !tgt.alive) return;
    kit.aimPointOf(tgt, _t);
    const sp = p.vel.length();
    _v.subVectors(_t, p.pos).normalize().multiplyScalar(sp);
    p.vel.lerp(_v, clamp01(p.homing * 5 * dt)).setLength(sp);
  }

  /** Earliest hit along p0 + dir * [0, len]: wards, combatant capsules, world colliders, water. */
  _sweep(p, p0, dir, len) {
    const g = this.game, H = this._hit, owner = p.owner;
    let best = len + p.radius * 0.5, kind = null;
    H.target = null; H.piece = null; H.owner = null;
    // wards (analytic, follow the hands exactly)
    const wh = g.spells?.wardHit?.(p0, dir, best, owner, p.radius);
    if (wh) {
      const w = wh.ward;
      _t.copy(p0).addScaledVector(dir, wh.t);
      if (w.absorbs && w.absorbs(p)) {                             // absorbing ward (imbue sources: channel shields)
        p.pos.copy(_t);
        const info = this.absorb(p, w.owner);
        try { w.onAbsorb?.(p, info, _t); } catch (e) { g.reportError('ward.onAbsorb', e); }
        H.kind = 'ward';
        return H;
      }
      if (w.canParry && g.time.now - w.raisedAt <= w.parryWindow) {
        this.reflect(p, w.owner);
        p.pos.copy(_t).addScaledVector(w.normal, 0.25 * Math.sign(-dir.dot(w.normal)) || 0.25);
        w.onParry?.(p, _t);
      } else {
        p.pos.copy(_t);
        w.onBlock?.(p, _t);
        this._blockedBurst(p, w);
        this._kill(p, this.list.indexOf(p));
      }
      H.kind = 'ward';
      return H;
    }
    // combatants
    _p1.copy(p0).addScaledVector(dir, best);
    const list = kit.combatantsCopy(g);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === owner || !c.alive || (c.height || 1.7) > 4) continue;
      if (owner && !g.isHostile(owner, c)) continue;
      if (p.hits.indexOf(c) >= 0) continue;
      const s = kit.sweepCombatant(c, p0, _p1, p.radius);
      if (s < 0) continue;
      const d = s * best;
      if (d < best || kind === null) { best = d; kind = 'combatant'; H.target = c; }
    }
    // world colliders (terrain, pieces, actor parts)
    const rh = kit.raycast(g, p0, dir, best + p.radius * 0.5, kit.Q.solid, owner);
    if (rh && rh.distance - p.radius * 0.5 < best) {
      const cmb = g.worldFX?.combatantOf?.(rh.owner);
      if (cmb && (cmb === owner || (owner && !g.isHostile(owner, cmb)) || p.hits.indexOf(cmb) >= 0)) {
        // friendly/self body part: ignore (fly through)
      } else {
        best = Math.max(0, rh.distance - p.radius * 0.5);
        kind = cmb ? 'combatant' : 'world';
        H.target = cmb; H.owner = rh.owner; H.piece = rh.owner && rh.owner.kind === 'piece' ? rh.owner : null;
        H.normal.copy(rh.normal);
      }
    }
    // water surface
    const ter = g.terrain;
    if (ter && kind !== 'combatant') {
      const wl = ter.waterLevel;
      const y0 = p0.y, y1 = p0.y + dir.y * best;
      if (y0 >= wl && y1 < wl && dir.y < 0) {
        const tw = (y0 - wl) / -dir.y;
        _t.copy(p0).addScaledVector(dir, tw);
        if (tw < best && ter.isWater(_t.x, _t.z)) { best = tw; kind = 'water'; H.target = null; H.piece = null; H.normal.set(0, 1, 0); }
      }
    }
    if (!kind) return null;
    H.kind = kind; H.t = best;
    H.point.copy(p0).addScaledVector(dir, best);
    if (kind === 'combatant') H.normal.copy(dir).negate();
    return H;
  }

  /** Resolve a hit. Returns true when the projectile is consumed. */
  _impact(p, hit, dir) {
    const g = this.game;
    if (hit.kind === 'combatant' && hit.target) {
      const c = hit.target;
      if (p.damage) kit.hurtAs(g, p.owner, p.authority, c, p.damage * p.power, p.dmgType, hit.point, dir);
      if (p.status && c.status && (p.authority || c === g.player)) {
        const st = p.status;
        if (st.frozen) { c.status.burn = 0; c.status.frozen = Math.max(c.status.frozen || 0, st.frozen); }
        if (st.burn) { c.status.burn = Math.max(c.status.burn || 0, st.burn); c.status.burnSource = p.owner; }
        if (st.wet) c.status.wet = Math.max(c.status.wet || 0, st.wet);
        if (st.shock) c.status.shock = Math.max(c.status.shock || 0, st.shock);
      }
      if (p.type === 'iceShard') g.worldFX?.cold?.(hit.point, 0.6, 0.45, p.owner);
      if (p.pierce > 0 && !p.explode) {
        p.pierce--; p.hits.push(c);
        g.particles?.burst?.(p.type === 'iceShard' ? 'iceHit' : 'bloodless', hit.point, 0.5, dir);
        if (p.hitSound) g.audio?.play?.(p.hitSound, hit.point, { volume: 0.7 });
        if (p.onHit) this._callHit(p, hit);
        p.pos.copy(hit.point).addScaledVector(dir, 0.05);
        return false;
      }
    } else if (hit.kind === 'world' && p.bounce > 0) {
      p.bounce--;
      const vn = p.vel.dot(hit.normal);
      p.vel.addScaledVector(hit.normal, -2 * vn).multiplyScalar(0.7);
      p.pos.copy(hit.point).addScaledVector(hit.normal, p.radius + 0.02);
      g.particles?.burst?.('magicSparkle', hit.point, 0.3);
      g.audio?.play?.('stone_hit', hit.point, { volume: 0.35, pitch: 1.4 });
      return false;
    }
    if (p.onHit && this._callHit(p, hit) === 'continue') return false;
    if (p.well) { p.pos.copy(hit.point).addScaledVector(hit.normal, 0.6); this._makeWell(p); return false; }
    // impact
    const water = hit.kind === 'water';
    if (p.explode) {
      const e = p.explode, o = this._exOpts, s = p.power;
      _t.copy(hit.point).addScaledVector(dir, -Math.min(0.3, p.radius));
      o.radius = (e.radius ?? 3) * (s > 1 ? Math.sqrt(s) : s < 1 ? 0.55 + 0.45 * s : 1);
      o.damage = (e.damage ?? 20) * s; o.force = (e.force ?? 8) * Math.min(1.5, s);
      o.crater = water ? 0 : (e.crater ?? 0) * Math.min(1.6, s); o.fire = water ? 0 : (e.fire ?? 0);
      o.cold = e.cold ?? 0; o.shock = e.shock ?? 0; o.vfx = water ? 'none' : (e.vfx ?? 'magic'); o.type = e.type; o.sound = e.sound;
      kit.explodeAs(g, p.owner, p.authority, _t, o);
      if (water) { g.particles?.burst?.('splash', _t, o.radius * 0.6); g.particles?.burst?.('smokePlume', _t, 0.6, null, { color2: 0xd8e4ea }); g.audio?.play?.('splash', _t, { volume: 0.8, pitch: 0.7 }); }
      if (p.type === 'meteor') this._meteorExtras(_t, o.radius);
      if (p.debris && !water) this._debris(p, _t);
    } else if (hit.kind === 'world' || water) {
      if (hit.piece && p.damage) {
        g.pieces?.damagePiece?.(hit.piece, p.damage * p.power, p.dmgType, hit.point);
        g.pieces?.applyImpulseSphere?.(hit.point, 0.3, Math.min(40, p.vel.length() * 0.6), { dir, coneCos: -1, owner: p.owner, damage: 0, breakStatic: false });
      }
      if (p.type === 'iceShard' || p.style === 'shard') { g.particles?.burst?.('iceHit', hit.point, 0.6, hit.normal); if (p.type === 'iceShard') g.worldFX?.cold?.(hit.point, water ? 1.6 : 1.0, 0.5, p.owner); }
      else if (water) g.particles?.burst?.('splash', hit.point, 0.4);
      else g.particles?.burst?.(p.style === 'rock' ? 'dustPuff' : 'magicSparkle', hit.point, 0.5, hit.normal);
    } else {
      g.particles?.burst?.(p.style === 'shard' ? 'iceHit' : 'magicSparkle', hit.point, 0.5, dir);
    }
    if (p.hitSound) g.audio?.play?.(p.hitSound, hit.point, { volume: 0.8 });
    if (p.stick && hit.kind === 'world' && !water) {
      p.stuck = true; p.parked = true; p.pos.copy(hit.point).addScaledVector(dir, 0.1); p.life = p.age + 6;
      if (p.loop) { p.loop.stop(); p.loop = null; }
      return false;
    }
    return true;
  }

  _callHit(p, hit) {
    try { return p.onHit(p, hit); } catch (e) { this.game.reportError(`projectile ${p.type} onHit`, e); return null; }
  }

  _blockedBurst(p, ward = null) {
    const g = this.game;
    // the fizzle bursts on the far face of the ward. On the caster's own ward (0.6-0.9 m from the eyes) the full
    // explosion visuals (flash, shock ring, fire ball) would bloom over the view: there the ward's own ripple shows
    // the hit and only a small burst of sparks / embers goes off.
    const sp = p.vel.length();
    if (ward && sp > 1e-3) p.pos.addScaledVector(p.vel, -0.3 / sp);
    const near = !!ward?.local;
    if (p.explode) {
      const o = this._exOpts, v = p.explode.vfx ?? 'magic';
      o.radius = Math.min(1.6, (p.explode.radius ?? 2) * 0.4); o.damage = 0; o.force = 3; o.crater = 0; o.fire = 0; o.cold = 0; o.shock = 0;
      o.vfx = near ? 'none' : v; o.type = undefined; o.sound = undefined;
      kit.explodeAs(g, p.owner, true, p.pos, o);
      if (near) { BURST_COL.color.copy(p.color); g.particles?.burst?.(v === 'ice' ? 'iceHit' : v === 'fire' ? 'emberShower' : 'magicSparkle', p.pos, 0.35, null, BURST_COL); }
    } else g.particles?.burst?.('magicSparkle', p.pos, near ? 0.4 : 0.6);
  }

  _meteorExtras(pos, r) {
    const g = this.game;
    g.vfx?.ring?.(pos, null, { color: 0xffb060, radius: r * 2.2, life: 0.9, width: 1.2 });
    g.particles?.burst?.('emberShower', pos, 2.5);
    g.particles?.burst?.('smokePlume', pos, 2.5);
    g.vfx?.light?.(pos, 0xff7a30, 900, 0.8);
  }

  _debris(p, pos) {
    const pc = this.game.pieces;
    if (!pc?.spawnBox) return;
    for (let k = 0; k < p.debris; k++) {
      _v.set(pos.x + (Math.random() - 0.5) * 0.8, pos.y + 0.5 + Math.random() * 0.4, pos.z + (Math.random() - 0.5) * 0.8);
      _s.set(0.28 + Math.random() * 0.2, 0.22 + Math.random() * 0.2, 0.28 + Math.random() * 0.2);
      const piece = pc.spawnBox({ pos: _v, size: _s, material: 'stone', static: false });
      if (piece && piece.body) {
        _v2.set((Math.random() - 0.5) * 6, 3 + Math.random() * 4, (Math.random() - 0.5) * 6);
        try { piece.body.setLinvel(_v2, true); } catch (e) { /* removed */ }
        piece.thrower = p.owner;
      }
    }
  }

  _makeWell(p) {
    const g = this.game, w = p.well;
    p.parked = true; p.vel.set(0, 0, 0);
    p.life = p.age + (w.life ?? 3.5);
    if (p.loop) { p.loop.stop(); p.loop = null; }
    g.spells?.voidWell?.(p.pos, p.owner, p.authority, p.power, w, p);
  }

  _expire(p, i) {
    const g = this.game;
    if (p.onHit) {
      const H = this._hit;
      H.kind = 'expire'; H.point.copy(p.pos); H.normal.set(0, 1, 0); H.target = null; H.piece = null; H.owner = null;
      this._callHit(p, H);
    }
    if (!p.stuck && !p.parked) g.particles?.burst?.('magicSparkle', p.pos, 0.35);
    this._kill(p, i);
  }

  _kill(p, i) {
    if (p.loop) { try { p.loop.stop(); } catch (e) { /* ignore */ } p.loop = null; }
    p.alive = false; p.onHit = null; p.data = null; p.owner = null; p.homingTarget = null; p.hits.length = 0;
    if (i >= 0 && i < this.list.length && this.list[i] === p) {
      const last = this.list.pop();
      if (last !== p) this.list[i] = last;
      this.free.push(p);
    } else {
      const j = this.list.indexOf(p);
      if (j >= 0) { const last = this.list.pop(); if (last !== p) this.list[j] = last; this.free.push(p); }
    }
  }

  _pushTrail(p) {
    const a = p.trailPts, k = p.trailHead * 3;
    a[k] = p.pos.x; a[k + 1] = p.pos.y; a[k + 2] = p.pos.z;
    p.trailHead = (p.trailHead + 1) % TRAIL_N;
    if (p.trailCount < TRAIL_N) p.trailCount++;
  }

  // ------------------------------------------------------------------ visuals (after the physics step)
  postStep(dt) {
    const g = this.game, fx = g.spells?.fx;
    this.time.value = g.time.real;
    for (const k of STYLES) this.styles[k].n = 0;
    let lights = 0;
    for (const p of this.list) {
      if (!p.alive) continue;
      const st = this.styles[p.style];
      // orientation
      const sp = p.vel.length();
      p.spinA += (p.spin || 0) * dt;
      if ((p.style === 'shard' || p.style === 'arrow' || p.style === 'bolt') && sp > 0.5) {
        _v.copy(p.vel).divideScalar(sp);
        _q.setFromUnitVectors(Z_NEG, _v);
        if (p.spin) { _e.set(0, 0, p.spinA); _q.multiply(_q2.setFromEuler(_e)); }
      } else if (p.style === 'disc') {
        _e.set(Math.PI / 2, p.spinA, 0); _q.setFromEuler(_e);
      } else {
        _e.set(p.spinA * 0.7, p.spinA, p.spinA * 0.3); _q.setFromEuler(_e);
      }
      const fade = p.parked && !p.stuck ? 1 : p.stuck ? clamp01((p.life - p.age) / 1.0) : 1;
      let sz = p.size * (p.type === 'voidCore' && p.parked ? 1.6 + 0.25 * Math.sin(g.time.now * 9) : 1) * fade;
      if (p.style === 'bolt') _s.set(sz * 0.55, sz * 0.55, sz * 2.4); else if (p.style === 'arrow') _s.set(1, 1, 1).multiplyScalar(p.size / 0.75); else _s.set(sz, sz, sz);
      if (p.style === 'orb' && p.mode === 1) { const fl = 1 + 0.06 * Math.sin(g.time.real * 31 + p.seed * 20); _s.multiplyScalar(fl); }
      _m.compose(p.pos, _q, _s);
      st.add(_m, p.color, st.lit ? (p.heat || 0) : p.mode, p.seed);
      // halo glows
      if (fx && p.emissive > 0) {
        const e = p.emissive * p.glow, c = p.color2;
        if (p.mode === 0) {
          fx.glows.add(p.pos.x, p.pos.y, p.pos.z, sz * 3.4, c.r, c.g, c.b, 0.55 * e, 0);
        } else {
          fx.glows.add(p.pos.x, p.pos.y, p.pos.z, sz * 2.2, c.r * 1.2, c.g * 1.1, c.b, 0.9 * e, 0.5);
          fx.glows.add(p.pos.x, p.pos.y, p.pos.z, sz * 4.8, c.r, c.g * 0.8, c.b * 0.7, 0.35 * e, 0);
        }
      }
      // trail
      if (!p.parked) {
        _v.fromArray(p.trailPts, ((p.trailHead - 1 + TRAIL_N) % TRAIL_N) * 3);
        if (_v.distanceToSquared(p.pos) > 0.09) this._pushTrail(p);
      }
      if (fx && p.trail && p.trailCount > 0 && !p.parked) this._drawTrail(fx.ribbons, p);
      // particles along the flight
      if (p.particles && !p.parked && g.particles?.emit) {
        const acc = (this._accum[p.index] += dt * (p.particles.rate || 20));
        if (acc >= 1) {
          const n = Math.min(6, acc | 0);
          this._accum[p.index] -= n;
          const pe = this._pe, ps = p.particles;
          pe.dir.copy(p.vel).multiplyScalar(-1 / (sp || 1));
          pe.spread = 0.7; pe.speed[0] = 0.2; pe.speed[1] = 1.4;
          // grow in over the first 1.5 m: a fireball leaving the hand must not bloom a flame cloud in front of the eyes
          const grow = Math.min(1, Math.max(0.3, p.travelled / 1.5)), ss = p.power ** 0.5 * grow;
          pe.size[0] = ps.size ? ps.size[0] * ss : 0.15 * grow; pe.size[1] = ps.size ? ps.size[1] * ss : 0.3 * grow;
          pe.life[0] = 0.25; pe.life[1] = p.type === 'meteor' ? 1.0 : 0.55;
          pe.color = ps.color;
          g.particles.emit(ps.type || 'spark', p.pos, n, pe);
        }
      }
      // light
      if (p.light && !p.parked && lights < 2) {
        lights++;
        p.lightT -= dt;
        if (p.lightT <= 0) { p.lightT = 0.11; g.vfx?.light?.(p.pos, p.color2.getHex(), p.type === 'meteor' ? 300 : 26, 0.16); }
      }
      if (p.loop) p.loop.setPosition?.(p.pos);
    }
    for (const k of STYLES) this.styles[k].flush();
    if (fx) fx.flush();
    this.stats.live = this.list.length;
  }

  _drawTrail(rib, p) {
    const tr = p.trail;
    // parse the trail colour once per projectile (Color.set(string) runs a regex + allocates every call)
    const key = tr.color ?? '#ffffff';
    if (key.isColor) _c.copy(key);
    else {
      if (p._trailKey !== key) { (p._trailCol || (p._trailCol = new THREE.Color())).set(key); p._trailKey = key; }
      _c.copy(p._trailCol);
    }
    const w = (tr.width ?? 0.08) * Math.sqrt(p.power || 1), core = tr.core ?? 0.4;
    const n = p.trailCount;
    rib.start();
    for (let k = n - 1; k >= 0; k--) {
      const idx = ((p.trailHead - 1 - k) % TRAIL_N + TRAIL_N) % TRAIL_N;
      const a = 1 - k / n;
      rib.point(p.trailPts[idx * 3], p.trailPts[idx * 3 + 1], p.trailPts[idx * 3 + 2], w * (0.2 + 0.8 * a), _c.r, _c.g, _c.b, a * a * 0.9, core * a);
    }
    rib.point(p.pos.x, p.pos.y, p.pos.z, w, _c.r, _c.g, _c.b, 0.95, core);
    rib.end();
  }
}
const _q2 = new THREE.Quaternion();
