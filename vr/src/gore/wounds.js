// Wounds on living bodies (package G6, design gore.md 2.8): 'slash' | 'stab' | 'burn' | 'bruise' | smear, uniform slots
// evaluated in the avatar shader in bind space (src/char/avatar/materials.js WOUND_FRAG); blood on held weapons
// (bloodyWeapon) and the blood flick (血振り).
//
// Per avatar: up to gore.caps.wounds (<= 6) slots packed in avatar.uniforms.uWound{N,A,B,C} (layout in materials.js).
// A full avatar recycles the lowest-priority slot (bruise < smear < burn < slash < stab), then the oldest. Bind space
// is fixed to the bones, so a wound follows every animation with zero drift and costs no per-frame skinning work.
// Automatic wounds: the 'damage' event (hits that did not come through gore.strike) -> fire: burn, shock: small burn,
// impact / blast / fall: bruise, cut: slash; at most one per target per 0.25 s. Wounds are purely visual (D17: no
// extra suffering animation, no change to damage).
//
// Pure helpers (WOUND_KIND, WOUND_PRIO, pickSlot, partMask, woundShape, flickStep) are exported for
// tests/unit/gore-strike.test.mjs. No allocation per frame.
import * as THREE from 'three';
import { modelMaterialBloody } from '../arsenal/lib/models.js';

export const WOUND_KIND = { slash: 0, stab: 1, burn: 2, bruise: 3, smear: 4 };
export const WOUND_NAMES = ['slash', 'stab', 'burn', 'bruise', 'smear'];
/** Recycle priority by kind index (lower = replaced first): bruise < smear < burn < slash < stab. */
export const WOUND_PRIO = [3, 4, 2, 0, 1];
export const MAX_SLOTS = 6;

/** Part index -> parent part index (src/sever/standin.js PART_PARENT in index form; -1 = pelvis / root). */
export const PART_PARENT_IDX = [1, 2, 3, 4, -1, 2, 5, 6, 2, 8, 9, 4, 11, 12, 4, 14, 15];

/** 17-bit mask of the parts a wound on `part` may print on: the part, its parent and its children. */
export function partMask(part) {
  if (!(part >= 0 && part < 17)) return 0x1ffff;
  let m = 1 << part;
  const par = PART_PARENT_IDX[part];
  if (par >= 0) m |= 1 << par;
  for (let i = 0; i < 17; i++) if (PART_PARENT_IDX[i] === part) m |= 1 << i;
  return m;
}

/**
 * Slot for a new wound: a free slot (n < cap), else the lowest-priority one with the oldest birth time; a new wound
 * of LOWER priority than every occupied slot is dropped (-1), so bruises never push out stabs.
 * kinds / born: per-slot arrays; n: used slots; cap: slot limit (gore.caps.wounds).
 */
export function pickSlot(kinds, born, n, cap, kind) {
  if (cap <= 0) return -1;
  if (n < cap) return n;
  let best = -1, bp = 99, bt = Infinity;
  for (let i = 0; i < Math.min(n, cap); i++) {
    const p = WOUND_PRIO[kinds[i]];
    if (p < bp || (p === bp && born[i] < bt)) { bp = p; bt = born[i]; best = i; }
  }
  return WOUND_PRIO[kind] < bp ? -1 : best;
}

/** Radius (m) and half length (m) of a wound kind at size `size` (1 = typical). out = [radius, half]. */
export function woundShape(kind, size, out) {
  const s = Math.max(0.3, Math.min(2.5, size || 1));
  switch (kind) {
    case 0: out[0] = 0.0075 * Math.min(1.5, Math.max(0.7, s)); out[1] = Math.max(0.025, Math.min(0.08, 0.05 * s)); break;   // slash: lip width, half length
    case 1: out[0] = 0.018 * Math.min(1.4, Math.max(0.7, s)); out[1] = 0; break;                                           // stab: halo radius
    case 2: out[0] = Math.max(0.04, Math.min(0.09, 0.06 * s)); out[1] = 0; break;                                         // burn
    case 3: out[0] = Math.max(0.03, Math.min(0.07, 0.045 * s)); out[1] = 0; break;                                        // bruise
    default: out[0] = Math.max(0.03, Math.min(0.1, 0.055 * s)); out[1] = 0; break;                                        // smear
  }
  return out;
}

/** 'damage' event type -> automatic wound kind (or null). */
export function autoKind(type) {
  switch (type) {
    case 'fire': return 'burn';
    case 'shock': return 'burn';
    case 'impact': case 'blast': case 'fall': return 'bruise';
    case 'cut': return 'slash';
    default: return null;
  }
}

/**
 * Blood flick (血振り) detector, one step. st = { w: smoothed angular speed, peak, t } ; w = angular speed now (rad/s).
 * A flick = a sharp turn (peak >= 14 rad/s) that stops (< 4 rad/s) within 0.25 s. Returns true on the frame it ends.
 */
export function flickStep(st, w, dt) {
  st.w = w;
  if (w >= 14) { st.peak = Math.max(st.peak, w); st.t = 0; return false; }
  if (st.peak > 0) {
    st.t += dt;
    if (w < 4) { st.peak = 0; st.t = 0; return true; }
    if (st.t > 0.25) { st.peak = 0; st.t = 0; }
  }
  return false;
}

const BLOOD_FLICK_KEEP = 0.2;          // share of the blade blood left after a flick
const DESKTOP_FLICK_AFTER = 1.2;
const FLICK_GRACE = 0.4;               // s after a bloody hit before a turn counts as a flick (the swing's own stop)       // s after the last bloody hit (desktop: automatic 血振り)

const _res = { part: -1, point: new THREE.Vector3(), normal: new THREE.Vector3(), dist: 0 };
const _c = new THREE.Vector3(), _ax = new THREE.Vector3(), _nb = new THREE.Vector3(), _t = new THREE.Vector3(), _sh = [0, 0];
const _q = new THREE.Quaternion(), _p = new THREE.Vector3(), _d = new THREE.Vector3();
const _sph = new THREE.Sphere();

export class Wounds {
  constructor(game, gore) {
    this.game = game; this.gore = gore;
    this.live = [];                 // avatars with >= 1 wound (ages updated per frame)
    this.blades = [];               // bloody held meshes (flick / desktop auto flick)
    this.pending = null;            // target of the gore.strike in progress (its 'damage' event is not an auto wound)
    this.counters = { placed: 0, auto: 0, dropped: 0, recycled: 0, flicks: 0 };
    this._off = null;
  }

  init(gore) {
    const ev = this.game.events;
    if (ev?.on && !this._off) this._off = ev.on('damage', (e) => this._onDamage(e));
  }

  // ------------------------------------------------------------------ wounds
  /** Avatar of a target (a combatant with .avatar, or an Avatar itself). */
  _avatarOf(target) {
    if (!target) return null;
    if (target.uniforms && typeof target.closestPart === 'function') return target;
    const av = target.avatar;
    return av && typeof av.closestPart === 'function' ? av : null;
  }

  /**
   * Place a wound. kind 'slash'|'stab'|'burn'|'bruise'|'smear'; worldPoint near the body (snapped to the nearest part
   * surface); worldDir: slash direction (slash) / hit direction. size: 1 typical. opts.part forces the part,
   * opts.strength 0..1. Returns true when placed.
   */
  wound(target, kind, worldPoint, worldDir, size = 1, opts = null) {
    const k = typeof kind === 'number' ? kind : WOUND_KIND[kind];
    if (!(k >= 0 && k <= 4) || !worldPoint) return false;
    const av = this._avatarOf(target);
    if (!av || !av.loaded || av.dead || !av.uniforms?.uWoundN) return false;
    if (av !== target && !this.gore.bodyOf(target)?.wounds) return false;
    const cap = Math.min(MAX_SLOTS, this.gore.caps?.wounds ?? MAX_SLOTS);
    if (cap <= 0) return false;
    const r = av.closestPart(worldPoint, worldPoint, _res);
    if (!r || r.dist > 0.3) return false;
    const part = opts?.part >= 0 ? opts.part : r.part;
    // bind-space centre, axis, surface normal
    av.worldToBind(part, r.point, _c);
    if (worldDir && worldDir.lengthSq() > 1e-8) { _ax.copy(worldDir).addScaledVector(r.normal, -worldDir.dot(r.normal)); }
    else _ax.set(0, 0, 0);
    if (_ax.lengthSq() < 1e-6) _ax.set(0, 1, 0).addScaledVector(r.normal, -r.normal.y);
    if (_ax.lengthSq() < 1e-6) _ax.set(1, 0, 0);
    av.dirToBind(part, _ax.normalize(), _ax);
    av.dirToBind(part, r.normal, _nb);
    woundShape(k, size, _sh);
    const W = av._wounds || (av._wounds = { n: 0, kind: new Uint8Array(MAX_SLOTS), born: new Float64Array(MAX_SLOTS), part: new Int8Array(MAX_SLOTS) });
    const U = av.uniforms, now = this.game.time?.now ?? 0;
    if (W.n !== U.uWoundN.value) W.n = Math.min(W.n, U.uWoundN.value);           // clearWounds() from outside
    // repeated burn / bruise / smear on the same spot: refresh instead of spending a slot (fire ticks, combos)
    if (k >= 2) {
      for (let i = 0; i < W.n; i++) {
        if (W.kind[i] !== k) continue;
        const A = U.uWoundA.value[i];
        _t.set(A.x, A.y, A.z);
        if (_t.distanceTo(_c) < A.w * 0.8) {
          A.w = Math.min(_sh[0] * 1.5, Math.max(A.w, _sh[0]) * 1.08);
          const C = U.uWoundC.value[i]; C.y = Math.min(1, C.y + 0.25);
          return true;
        }
      }
    }
    const s = pickSlot(W.kind, W.born, W.n, cap, k);
    if (s < 0) { this.counters.dropped++; return false; }
    if (s < W.n) this.counters.recycled++;
    U.uWoundA.value[s].set(_c.x, _c.y, _c.z, _sh[0]);
    U.uWoundB.value[s].set(_ax.x, _ax.y, _ax.z, k + 8 * partMask(part));
    U.uWoundC.value[s].set(0, Math.max(0.2, Math.min(1, opts?.strength ?? 1)), _sh[1], (this.counters.placed * 0.618) % 1 * 6.28);
    U.uWoundD?.value[s].set(_nb.x, _nb.y, _nb.z, 0);
    W.kind[s] = k; W.born[s] = now; W.part[s] = part;
    if (s >= W.n) W.n = s + 1;
    U.uWoundN.value = W.n;
    if (!W.listed) { W.listed = true; this.live.push(av); }
    this.counters.placed++;
    return true;
  }

  /** Blood on one body part of target (e.g. the hands after a close cut). part: index or name ('handL'...). */
  smear(target, part, amount = 0.5) {
    const av = this._avatarOf(target);
    if (!av || !av.loaded) return;
    const name = typeof part === 'number' ? av.PARTS?.[part] : part;
    const b = name && av.partBounds?.(name, _sph);
    if (!b) return;
    this.wound(target, 'smear', _sph.center, null, 0.6 + amount, { part: av.PARTS.indexOf(name), strength: Math.min(1, 0.4 + amount) });
  }

  _onDamage(e) {
    if (!e || !e.target || !(e.amount > 0) || !this.gore.cfg.wound) return;
    const tg = e.target;
    if (tg === this.pending || !tg.avatar) return;
    const kind = autoKind(e.type);
    if (!kind) return;
    const now = this.game.time?.now ?? 0;
    if (now - (tg._goreWoundT ?? -9) < 0.25) return;
    const av = this._avatarOf(tg);
    if (!av || !av.loaded) return;
    tg._goreWoundT = now;
    _p.copy(e.point || tg.center || tg.position);
    if (!e.point && tg.lastHitDir) _p.addScaledVector(tg.lastHitDir, -0.2);       // the side the hit came from
    const mhp = tg.maxHp || 100;
    const size = kind === 'burn' ? (e.type === 'shock' ? 0.6 : 0.8 + Math.min(0.8, e.amount / mhp * 4)) : 0.8 + Math.min(1, e.amount / mhp * 3);
    if (this.wound(tg, kind, _p, tg.lastHitDir || null, size)) this.counters.auto++;
    if ((kind === 'bruise' && e.amount >= 0.25 * mhp)) this.gore.bleedAt?.(_res.point, tg.lastHitDir, 0.4, this.gore.bodyOf(tg)?.bleed || 'red');
  }

  // ------------------------------------------------------------------ weapon blood
  /** The mesh of a held model that carries the arsenal material (model itself when it is a Mesh). */
  _bladeMesh(model) {
    if (!model) return null;
    if (model.isMesh) return model;
    let found = null;
    model.traverse?.((o) => { if (!found && o.isMesh) found = o; });
    return found;
  }

  /** amount 0..1 added to the held model's blood level (model.userData.blood). */
  bloodyWeapon(model, amount) {
    const mesh = this._bladeMesh(model);
    if (!mesh || !(amount > 0)) return;
    const ud = mesh.userData;
    if (!ud.bloodMat) {
      ud.bloodMat = modelMaterialBloody(mesh.material);
      if (!ud.bloodMat) return;
      ud.cleanMat = mesh.material;
    }
    if (mesh.material !== ud.bloodMat) mesh.material = ud.bloodMat;
    ud.blood = Math.min(1, (ud.blood || 0) + amount);
    ud.bloodMat.userData.blood.value = ud.blood;
    ud.bloodT = this.game.time?.now ?? 0;
    if (!ud.flick) ud.flick = { w: 0, peak: 0, t: 0, q: new THREE.Quaternion(), has: false };
    if (!this.blades.includes(mesh)) this.blades.push(mesh);
  }

  /** Blood level of a held model (0..1). */
  bloodOf(model) { const m = this._bladeMesh(model); return m?.userData?.blood || 0; }

  _flick(mesh, dir) {
    const ud = mesh.userData;
    const was = ud.blood || 0;
    ud.blood = was * BLOOD_FLICK_KEEP;
    if (ud.blood < 0.02) ud.blood = 0;
    ud.bloodMat.userData.blood.value = ud.blood;
    this.counters.flicks++;
    // the flung drops leave from the blade tip
    mesh.getWorldPosition(_p);
    mesh.getWorldQuaternion(_q);
    _t.set(0, 0, -0.7).applyQuaternion(_q).add(_p);
    if (was > 0.05) this.gore.bleedAt?.(_t, dir || _d.set(0, -1, 0), Math.min(1, 0.3 + was), 'red');
    if (!ud.blood) this._restore(mesh);
  }

  _restore(mesh) {
    const ud = mesh.userData;
    if (ud.cleanMat && mesh.material === ud.bloodMat) mesh.material = ud.cleanMat;
    ud.blood = 0;
    const i = this.blades.indexOf(mesh);
    if (i >= 0) this.blades.splice(i, 1);
  }

  update(dt) {
    const now = this.game.time?.now ?? 0;
    // wound ages (only avatars that carry wounds)
    const L = this.live;
    for (let i = L.length - 1; i >= 0; i--) {
      const av = L[i], W = av._wounds;
      const n = av._disposed ? 0 : Math.min(W.n, av.uniforms.uWoundN.value);
      if (!n) { W.n = 0; W.listed = false; L.splice(i, 1); continue; }
      const C = av.uniforms.uWoundC.value;
      for (let s = 0; s < n; s++) C[s].x = now - W.born[s];
    }
    // bloody blades: VR flick (sharp turn that stops), desktop: automatic 1.2 s after the last bloody hit
    const B = this.blades;
    if (!B.length) return;
    const xr = !!this.game.rig?.isXR;
    for (let i = B.length - 1; i >= 0; i--) {
      const m = B[i], ud = m.userData, f = ud.flick;
      if (!m.parent || !(ud.blood > 0)) { this._restore(m); continue; }
      if (!xr) { if (now - ud.bloodT > DESKTOP_FLICK_AFTER) this._flick(m, null); continue; }
      m.getWorldQuaternion(_q);
      if (f.has && dt > 0) {
        const dot = Math.min(1, Math.abs(f.q.dot(_q)));
        const w = 2 * Math.acos(dot) / dt;
        if (flickStep(f, w, dt) && now - ud.bloodT > FLICK_GRACE) {           // not the end of the bloody swing itself
          // fling direction: where the tip was heading
          _d.set(0, 0, -1).applyQuaternion(f.q); _t.set(0, 0, -1).applyQuaternion(_q);
          this._flick(m, _t.sub(_d).normalize());
          if (!B.includes(m)) { continue; }
        }
      }
      f.q.copy(_q); f.has = true;
    }
  }

  clear(what) {
    if (what !== 'all' && what !== 'wounds' && what !== 'blood') return;
    if (what !== 'blood') for (const av of this.live) { av.clearWounds?.(); if (av._wounds) { av._wounds.n = 0; av._wounds.listed = false; } }
    if (what !== 'blood') this.live.length = 0;
    if (what !== 'wounds') for (let i = this.blades.length - 1; i >= 0; i--) this._restore(this.blades[i]);
  }

  /** Add out.wounds (wound slots in use). */
  stats(out) {
    let n = 0;
    for (const av of this.live) n += av._wounds?.n | 0;
    out.wounds = (out.wounds | 0) + n;
  }

  setLevel(level) {
    if (!this.gore.cfg.wound) this.clear('wounds');
    if (!this.gore.cfg.blood) this.clear('blood');
  }
}
