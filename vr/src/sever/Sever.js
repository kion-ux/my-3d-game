// Dismemberment: bodies are cut like buildings (docs/CONTRACTS.md §15).
//
//  - cutBaked: slice a BakedMesh (Avatar.bake(), world space) by the real blade plane (slice.js), cap the cuts, split
//    into connected components, merge sub-meshes that belong together (skeleton-aware: components on the same side
//    whose part sets are equal / adjacent in the skeleton and whose bounds touch), spawn each as a flesh piece.
//  - cutAvatar: bake -> hide the avatar -> cutBaked (lethal cuts / corpses).
//  - severLimb: the live avatar keeps animating with a stump (avatar.sever); the severed limb chain beyond the plane
//    becomes a piece (bake filtered to that chain's vertices, sliced, far side kept).
//  - cutAt: re-cut flesh pieces inside a blade region (called by worldFX.cut), with a per-cut work budget; fragments
//    below the minimum size dissolve into embers instead of being cut further.
//  - handleCut: the standard policy for humanoid combatants (see attachSever in ./adapter.js).
// settings.dismember: 'full' (default) dark red cross-sections + short dark spray, 'magic' seared charcoal cuts with a
// cooling ember rim + embers, 'off' nothing is spawned (callers dissolve the body instead).
import * as THREE from 'three';
import { sliceMesh, mergeComponents } from './slice.js';
import { FleshPieces, FLESH } from './FleshPieces.js';
import { StandinAvatar, PARTS as STANDIN_PARTS, PART_PARENT, chainOf } from './standin.js';
import { levelOf, legacyDismember } from '../gore/levels.js';
import { assemble } from './assemble.js';
import { anatomyOf, anatomyBuilt } from '../char/avatar/bake.js';

export { PART_PARENT, chainOf };

const TUNE = {
  pushApart: 1.1,        // m/s: halves separate along ±normal
  recutPush: 0.8,
  minPieceSize: 0.07,    // m: smaller fragments dissolve instead of being re-cut
  minVolume: 2.5e-5,     // m³: smaller components are not spawned (ember puff)
  recutMax: 6,           // pieces re-cut per call
  recutMs: 7,            // ms budget per cutAt call (the rest of the region is left uncut)
  maxLimbsPerCut: 2,
  // gore G4 (anatomy): organ spill
  spillPerFrame: 2,      // organ pieces spawned per frame (the rest wait in a queue)
  spillOut: 0.6,         // m/s out of the cut face
  spillDown: 0.3,        // m/s down
  anatVerts: { low: 6000, quest: 12000, high: 24000 },   // anatomy vertices kept CPU-side in live pieces (pool)
};
/** Tissues that stay inside the body at 'standard' (brain, eyes: a cut skull shows bone ring + brain; they spill at 'max'). */
const KEEP_STD = [2, 10];
/** Placeholder material of the cavity group (re-tagged caps of spilled organs): never capped by the slicer. */
const CAV_MAT = { userData: { capRole: 'none' }, name: 'flesh-cavity' };
/** Parts that can be severed from a LIVING humanoid (most proximal first per chain). */
const LIMB_PARTS = ['upperArmL', 'forearmL', 'handL', 'upperArmR', 'forearmR', 'handR', 'thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR'];

const _pl = new THREE.Plane(), _n = new THREE.Vector3(), _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _w = new THREE.Vector3();
const _q = new THREE.Quaternion(), _qi = new THREE.Quaternion();
const _sph = { center: new THREE.Vector3(), radius: 0 };
const _lin = new THREE.Vector3(), _ang = new THREE.Vector3();

export class Sever {
  constructor(game) {
    this.game = game;
    this.flesh = new FleshPieces(game);
    this.capMaterial = null;
    this.lastMs = 0; this.totalMs = 0; this.cuts = 0;
    this._hooked = false;
    this.tune = TUNE;
    this.lastCut = null;           // gore G4: { ms, pieces, inner, bones, organs, spilled, cavities, innerCapTris, tissues[], detail }
    this._spillQ = [];             // organ pieces waiting to be spawned (<= TUNE.spillPerFrame per frame)
    this._prebuildT = 0;
    this.dying = [];               // gore G7: bodies in their death fall { actor, avatar, t } (a cut reaches them at once)
    this.corpses = 0;              // gore G7: corpses created (counter)
  }

  init(scene) {
    this.flesh.init(scene);
    this.capMaterial = this.flesh.capMaterial;
    const ev = this.game.events;
    ev?.on?.('mode:start', () => this.clear());
    ev?.on?.('world:reset', () => this.clear());
    this._hook();
    this._warmup();
  }

  /** JIT-warm the slicer at load time (the first cold cut measured ~200 ms in the browser, warm ~10 ms). */
  _warmup() {
    try {
      const geo = new THREE.SphereGeometry(0.3, 24, 16);
      const m = { positions: geo.attributes.position.array, normals: geo.attributes.normal.array, uvs: geo.attributes.uv.array,
        indices: new Uint32Array(geo.index.array), parts: new Uint8Array(geo.attributes.position.count) };
      for (let i = 0; i < 6; i++) {
        const r = sliceMesh(m, { nx: Math.sin(i), ny: 0.7, nz: Math.cos(i), d: 0.02 * i }, { capMaterial: 1 });
        mergeBySkeleton(r.pos);
      }
      geo.dispose();
    } catch (e) { /* warm-up only */ }
  }

  /** 'full' | 'magic' | 'off' from the gore level (game.gore; 'standard' and 'max' -> 'full'). */
  get mode() { return legacyDismember(levelOf(this.game)); }

  /** Forward the world's impulse / gravity-well primitives to flesh pieces (wraps pieces.* once; see report). */
  _hook() {
    if (this._hooked) return;
    const pcs = this.game.pieces;
    if (!pcs || typeof pcs.applyImpulseSphere !== 'function') return;
    this._hooked = true;
    const flesh = this.flesh;
    const ai = pcs.applyImpulseSphere.bind(pcs), pull = pcs.pullSphere?.bind(pcs);
    pcs.applyImpulseSphere = (c, r, imp, opts) => { const n = ai(c, r, imp, opts); return n + flesh.applyImpulseSphere(c, r, imp, opts || {}); };
    if (pull) pcs.pullSphere = (c, r, s, dt) => { pull(c, r, s, dt); flesh.pullSphere(c, r, s, dt); };
  }

  // ================================================================== cutting
  /**
   * Slice a world-space BakedMesh and spawn the pieces. opts: { owner, vel (Vector3 m/s), angvel, sourceAvatar,
   * center (cut centre for FX), push (m/s apart), sides ('both'|'pos'|'neg'), fx (default true), noPlayer (the local
   * player's own body: pieces ignore the player capsule) }
   */
  cutBaked(baked, plane, opts = {}) {
    const mode = this.mode;
    if (mode === 'off' || !baked || !baked.positions?.length) return [];
    const t0 = performance.now();
    const capIndex = baked.materials ? baked.materials.length : 1;
    const mats = (baked.materials || []).map((m) => (m === this.capMaterial ? null : m));
    const anat = baked.anat && baked.elementOf && mode === 'full' ? baked.anat : null;
    if (anat) mats[capIndex + 1] = CAV_MAT;
    const res = sliceMesh(baked, plane, { capMaterial: capIndex, minVolume: 1e-7, sides: opts.sides, ...capOpts(mats, anat, baked.elementOf) });
    const t1 = performance.now();
    let comps, asm = null;
    if (anat) {
      asm = assemble(res, this._asmCtx(anat, capIndex, baked.anatIndex, plane.normal.x, plane.normal.y, plane.normal.z, plane.constant, opts.partNames));
      comps = asm.bodies;
    } else comps = [...mergeBySkeleton(res.pos, opts.partNames), ...mergeBySkeleton(res.neg, opts.partNames)];
    const pieces = [];
    const t2 = performance.now();
    _n.copy(plane.normal);
    const anatOpts = anat ? { anat, anatIndex: baked.anatIndex, cavIndex: capIndex + 1 } : null;
    const pinC = opts.pin ? pinComp(comps, opts.pin) : null;
    for (const c of comps) {
      if (c.volume < TUNE.minVolume) { this._puff(_v.fromArray(c.centroid), mode); continue; }
      _lin.copy(opts.vel || _v2.set(0, 0, 0));
      if (res.pos.length && res.neg.length) _lin.addScaledVector(_n, c.side * (opts.push ?? TUNE.pushApart));
      _ang.set((Math.random() - 0.5) * 2, (Math.random() - 0.5) * 2, (Math.random() - 0.5) * 2);
      const p = this.flesh.spawn(c, null, null, {
        materials: mats, capIndex, capMode: mode, linvel: _lin, angvel: _ang, owner: opts.owner, sourceAvatar: opts.sourceAvatar, noPlayer: !!opts.noPlayer, ...anatOpts,
        source: opts.target || null, fixed: !!(pinC && pinC.has(c)),
      });
      if (p) { pieces.push(p); if (p.fixed) p.pinned = true; }
    }
    if (asm) this._queueOrgans(asm.organs, null, null, opts.vel, mats, capIndex, mode, anatOpts, opts, res.pos.length && res.neg.length ? (opts.push ?? TUNE.pushApart) : 0);
    this._account(t0);
    this._noteCut(res, asm, anat, pieces.length, t0);
    this.lastCut.prof = [+(t1 - t0).toFixed(2), +(t2 - t1).toFixed(2), +(performance.now() - t2).toFixed(2)];   // slice / assemble / spawn ms
    // gore G7: the cut report ('gore:cut'), once per body / limb cut
    if (opts.report !== false && pieces.length) this._report(opts.reportKind || 'body', opts.target, opts.owner, res, baked.positions, baked.parts, plane.normal.x, plane.normal.y, plane.normal.z, plane.constant, plane.normal.y, capIndex, anat, pieces.length, asm, t0);
    if (opts.fx !== false && pieces.length) {
      const c = opts.center || centerOnPlane(comps, plane, _w);
      this._cutFx(c, plane.normal, mode, 1);
      // gore G5: arterial emitter on the body-side piece, drip on the other side, seed pool (standard / max only)
      if (mode === 'full') this._goreBlood()?.onCutPieces?.(pieces, plane, c);
    }
    return pieces;
  }

  /** Lethal cut / corpse: bake the current pose, hide the avatar, slice the whole body. */
  cutAvatar(avatar, plane, opts = {}) {
    if (!avatar || this.mode === 'off') return [];
    let baked = null;
    try { baked = avatar.bake(this._bakeOpts(avatar)); } catch (e) { this.game.reportError?.('sever.cutAvatar bake', e); return []; }
    const pieces = this.cutBaked(baked, plane, { ...opts, sourceAvatar: avatar });
    if (pieces.length) { avatar.setVisible?.(false); this._undying(avatar); }
    return pieces;
  }

  /**
   * Sever one limb of a LIVE avatar: avatar.sever(part, plane) makes the stump; the chain beyond the plane is baked
   * (vertices of that chain only), sliced, and the far side becomes a piece. Returns the (largest) piece or null.
   */
  severLimb(avatar, part, plane, opts = {}) {
    if (!avatar || this.mode === 'off' || avatar.severed?.has?.(part)) return null;
    const names = avatar.PARTS || STANDIN_PARTS;
    const pi = names.indexOf(part);
    if (pi < 0) return null;
    const t0 = performance.now();
    let baked = null;
    try { baked = avatar.bake(this._bakeOpts(avatar)); } catch (e) { this.game.reportError?.('sever.severLimb bake', e); return null; }
    // the distal side is the one AWAY from the parent part (the body side of the joint)
    const chain = chainOf(part).filter((p) => names.includes(p));
    let distalSign = 1;
    const parent = PART_PARENT[part];
    if (parent && avatar.partBounds(parent, _sph)) distalSign = plane.distanceToPoint(_sph.center) >= 0 ? -1 : 1;
    else if (avatar.partBounds(chain[chain.length - 1], _sph)) distalSign = plane.distanceToPoint(_sph.center) >= 0 ? 1 : -1;
    const ok = avatar.sever(part, plane, { seared: this.mode === 'magic' });
    if (!ok) return null;
    const ids = new Set(chain.map((p) => names.indexOf(p)));
    const sub = filterParts(baked, ids);
    if (!sub) { this._account(t0); return null; }
    const pieces = this.cutBaked(sub, plane, { ...opts, sourceAvatar: avatar, sides: distalSign > 0 ? 'pos' : 'neg', push: 0, fx: false, partNames: names, reportKind: 'limb' });
    this._account(t0);
    let best = null; for (const p of pieces) if (!best || p.volume > best.volume) best = p;
    if (best) {
      _v.copy(plane.normal).multiplyScalar(distalSign * 1.3);
      for (const p of pieces) p.body?.applyImpulse({ x: _v.x * p.mass, y: (_v.y + 0.6) * p.mass, z: _v.z * p.mass }, true);
      this._cutFx(best.position, _v.copy(plane.normal).multiplyScalar(distalSign), this.mode, 0.7);
      // gore G5: arterial emitter on the stump, short drip on the severed limb
      if (this.mode === 'full') this._goreBlood()?.onSever?.(avatar, plane, distalSign, best, best.position);
    }
    return best;
  }

  /** Re-cut live flesh pieces inside the blade region. Returns the number of pieces cut. */
  cutAt(plane, center, radius, opts = {}) {
    const fl = this.flesh;
    const t0 = performance.now();
    const cand = [];
    if (fl.list.length) fl.forEachInSphere(center, radius, (p) => { if (Math.abs(plane.distanceToPoint(p.position)) < p.radius) cand.push(p); });
    // gore G7: a body in its death fall is cut at once (after collecting the candidates: its new pieces are not re-cut)
    const nd = this.dying.length ? this._cutDying(plane, center, radius, opts) : 0;
    if (!cand.length) return nd;
    cand.sort((a, b) => a.position.distanceToSquared(center) - b.position.distanceToSquared(center));
    let n = 0;
    for (const p of cand) {
      if (n >= TUNE.recutMax || performance.now() - t0 > TUNE.recutMs) break;
      if (!p.alive || p.fading) continue;
      if (p.size < TUNE.minPieceSize) { fl.remove(p, true); n++; continue; }
      if (this._recut(p, plane, opts)) n++;
    }
    this._account(t0);
    return n + nd;
  }

  _recut(p, plane, opts) {
    // plane -> piece local frame (body origin = mesh origin)
    _qi.copy(p.quaternion).invert();
    _n.copy(plane.normal).applyQuaternion(_qi);
    const d = plane.constant + plane.normal.dot(p.position);
    const anat = p.anat && p.mesh.elementOf ? p.anat : null;
    const res = sliceMesh(p.mesh, { nx: _n.x, ny: _n.y, nz: _n.z, d }, { capMaterial: p.capIndex, minVolume: 1e-8, ...capOpts(p.materials, anat, p.mesh.elementOf) });
    if (!res.pos.length || !res.neg.length) return false;        // the plane misses the actual surface
    let comps, asm = null;
    if (anat) {
      asm = assemble(res, this._asmCtx(anat, p.capIndex, p.anatIndex, _n.x, _n.y, _n.z, d, null, p.organ));
      comps = asm.bodies;
    } else comps = [...mergeBySkeleton(res.pos), ...mergeBySkeleton(res.neg)];
    const anatOpts = anat ? { anat, anatIndex: p.anatIndex, cavIndex: p.cavIndex } : null;
    const tr0 = performance.now();
    const lv = p.body.linvel(), av = p.body.angvel();
    const pos = _v.copy(p.position), quat = _q.copy(p.quaternion);
    const mats = p.materials, capIndex = p.capIndex, mode = p.capMode;
    const owner = opts.owner || p.thrower, src = p.sourceAvatar, noPlayer = p.noPlayer;
    const source = p.source, corpse = !!p.corpse, pinC = p.pinned ? pinComp(comps, 'recut') : null, seared = p.seared;
    const rP = p.mesh.positions, rParts = p.mesh.parts;           // kept for the report (the arrays outlive the piece)
    this.flesh.remove(p, false);
    let made = 0;
    for (const c of comps) {
      // world velocity of the new centroid: v + ω × r, plus a push apart
      _w.fromArray(c.centroid).applyQuaternion(quat);
      _lin.set(lv.x + av.y * _w.z - av.z * _w.y, lv.y + av.z * _w.x - av.x * _w.z, lv.z + av.x * _w.y - av.y * _w.x);
      _lin.addScaledVector(plane.normal, c.side * TUNE.recutPush);
      if (c.volume < TUNE.minVolume) { this._puff(_w.add(pos), mode); continue; }
      _ang.set(av.x, av.y, av.z);
      const np = this.flesh.spawn(c, pos, quat, { materials: mats, capIndex, capMode: mode, linvel: _lin, angvel: _ang, owner, sourceAvatar: src, glow: 1, noPlayer, ...anatOpts, source, fixed: !!(pinC && pinC.has(c)) });
      if (np) { made++; if (np.fixed) np.pinned = true; if (seared && mode !== 'magic') this.flesh.setSeared?.(np, seared); }
    }
    if (asm) {
      _v2.set(lv.x, lv.y, lv.z);
      this._queueOrgans(asm.organs, pos, quat, _v2, mats, capIndex, mode, anatOpts, { owner, sourceAvatar: src, noPlayer }, TUNE.recutPush, plane.normal);
      this._noteCut(res, asm, anat, comps.length, tr0);
    }
    this._report(corpse ? 'corpse' : 'recut', source, owner, res, rP, rParts, _n.x, _n.y, _n.z, d, plane.normal.y, capIndex, anat, made, asm, tr0);
    this._cutFx(_w.copy(p.position), plane.normal, mode, 0.45);
    return true;
  }

  /**
   * Standard humanoid policy. combatant: the Combatant (dead = lethal), avatar: its Avatar, hit = {center, radius}.
   * Returns 'body' | 'limb' | null.
   */
  handleCut(combatant, avatar, plane, owner, hit) {
    if (!avatar) return null;
    if (this.mode === 'off') return this._handleCutOff(combatant, avatar, plane, owner, hit);
    const lethal = !combatant || !combatant.alive || hit?.lethal;
    if (lethal) {
      const vel = combatant?.velocity || null;
      const pieces = this.cutAvatar(avatar, plane, { owner, vel, target: combatant || null, pin: combatant?.practice ? 'body' : null });
      return pieces.length ? 'body' : null;
    }
    const parts = this.limbsCrossed(avatar, plane, hit);
    let n = 0;
    for (const part of parts) {
      if (n >= TUNE.maxLimbsPerCut) break;
      if (this.severLimb(avatar, part, plane, { owner, vel: combatant?.velocity, target: combatant || null })) {
        n++;
        // same event the chunk-rig Actor path emits (stats, achievements, tutorial hint); the local player keeps
        // its own 'player:limb' path
        if (combatant && combatant !== this.game.player) {
          const kind = /^(thigh|shin|foot)/.test(part) ? 'leg' : 'arm';
          this.game.events?.emit?.('actor:limb', { actor: combatant, limb: part, kind, owner });
        }
      }
    }
    return n ? 'limb' : null;
  }

  /**
   * Gore level 'off': limb-loss GAMEPLAY is level-independent (D10), only the presentation changes. A crossed limb is
   * hidden beyond the plane (seared stump) and fades into light motes; no flesh piece is spawned. A lethal cut returns
   * null (the caller dissolves the body as before).
   */
  _handleCutOff(combatant, avatar, plane, owner, hit) {
    const lethal = !combatant || !combatant.alive || hit?.lethal;
    if (lethal || typeof avatar.sever !== 'function') return null;
    const parts = this.limbsCrossed(avatar, plane, hit);
    let n = 0;
    for (const part of parts) {
      if (n >= TUNE.maxLimbsPerCut) break;
      const b = avatar.partBounds?.(part, _sph);
      if (!avatar.sever(part, plane, { seared: true })) continue;
      n++;
      if (b) this.game.particles?.burst?.('magicSparkle', _sph.center, 0.6);
      if (combatant && combatant !== this.game.player) {
        const kind = /^(thigh|shin|foot)/.test(part) ? 'leg' : 'arm';
        this.game.events?.emit?.('actor:limb', { actor: combatant, limb: part, kind, owner });
      }
    }
    return n ? 'limb' : null;
  }

  /** Limb parts (most proximal per chain) whose bounds the plane crosses inside the blade region. */
  limbsCrossed(avatar, plane, hit) {
    const out = [];
    const severed = avatar.severed;
    for (const part of LIMB_PARTS) {
      if (severed?.has?.(part)) continue;
      // skip if a more proximal part of the same chain was already chosen
      let par = PART_PARENT[part], skip = false;
      while (par) { if (out.includes(par)) { skip = true; break; } par = PART_PARENT[par]; }
      if (skip) continue;
      const b = avatar.partBounds?.(part, _sph);
      if (!b) continue;
      if (Math.abs(plane.distanceToPoint(_sph.center)) > _sph.radius * 0.85) continue;
      if (hit && hit.center && _sph.center.distanceTo(hit.center) > (hit.radius || 0) + _sph.radius) continue;
      out.push(part);
    }
    return out;
  }

  // ================================================================== corpses, practice, report (gore G7)
  /** 'gore:cut' report (src/gore/report.js) of one cut; plane in the frame of P. */
  _report(kind, target, owner, res, P, parts, nx, ny, nz, d, upDot, capIndex, anat, pieces, asm, t0) {
    const gr = this.game.gore, rep = gr && !gr.__null ? gr.modules?.report : null;
    if (!rep || typeof rep.emit !== 'function') return;
    const c = this._repIn || (this._repIn = {});
    c.kind = kind; c.target = target || null; c.owner = owner || null; c.res = res; c.P = P; c.parts = parts;
    c.nx = nx; c.ny = ny; c.nz = nz; c.d = d; c.upDot = upDot; c.capIndex = capIndex; c.anat = anat || null;
    c.pieces = pieces; c.spilled = asm ? asm.stats.spilled : 0; c.ms = performance.now() - t0;
    try { rep.emit(c); } catch (e) { this.game.reportError?.('sever.report', e); }
    c.res = null; c.P = null; c.parts = null; c.target = null; c.owner = null; c.anat = null;
  }

  /**
   * A body began its death fall (Rival / RemotePlayer, no cut yet): until it becomes a corpse (or dissolves) a cut
   * that reaches it through cutAt slices it at once (lethal body cut). Returns true when registered.
   */
  noteDying(actor, avatar) {
    if (!avatar || this.mode === 'off') return false;
    for (const e of this.dying) if (e.avatar === avatar) return true;
    this.dying.push({ actor: actor || null, avatar, t: this.game.time?.now ?? 0 });
    return true;
  }

  _undying(avatar) { for (let i = this.dying.length - 1; i >= 0; i--) if (this.dying[i].avatar === avatar) this.dying.splice(i, 1); }

  _cutDying(plane, center, radius, opts) {
    let n = 0;
    for (let i = this.dying.length - 1; i >= 0; i--) {
      const e = this.dying[i], av = e.avatar;
      if (!av || av._disposed || !av.visible) { this.dying.splice(i, 1); continue; }
      const b = av.partBounds?.('chest', _sph) || av.partBounds?.('pelvis', _sph);
      if (!b) continue;
      if (_sph.center.distanceTo(center) > radius + 1.0) continue;     // whole body within ~1 m of its chest
      if (Math.abs(plane.distanceToPoint(_sph.center)) > 1.0) continue;
      this.dying.splice(i, 1);
      const pieces = this.cutAvatar(av, plane, { owner: opts.owner || null, target: e.actor });
      if (pieces.length) { n++; if (e.actor) e.actor._sliced = true; }
    }
    return n;
  }

  /**
   * Corpse (design 2.10, D13): a human body that died WITHOUT being cut becomes ONE rigid flesh piece (with anatomy)
   * after its fall; any later cut (sever.cutAt: rift, traced cut, blades) slices it like any flesh piece. Only at
   * gore levels with corpses (standard / max) and not under heavy PerfGuard load; far (> 25 m) or LOD2 bodies keep
   * the old dissolve. opts: { seared (fire death: charred caps), owner }. Returns the piece or null (caller dissolves).
   */
  makeCorpse(actor, avatar, opts = {}) {
    const g = this.game, gr = g.gore;
    this._undying(avatar);
    if (!avatar || this.mode !== 'full' || !gr || gr.__null || !gr.cfg?.corpse || gr.caps?.corpseDissolve) return null;
    const cap = gr.caps?.corpses | 0;
    if (cap <= 0 || avatar.lod >= 2 || avatar._disposed) return null;
    const cam = g.camera;
    if (cam && avatar.root) { cam.getWorldPosition(_v); avatar.root.getWorldPosition(_v2); if (_v.distanceTo(_v2) > 25) return null; }
    const t0 = performance.now();
    let baked = null;
    try { baked = avatar.bake(this._bakeOpts(avatar)); } catch (e) { g.reportError?.('sever.makeCorpse bake', e); return null; }
    if (!baked || !baked.positions?.length) return null;
    // the oldest corpse makes room (corpse cap of the tier / level)
    const fl = this.flesh;
    let live = 0, oldest = null;
    for (const p of fl.list) if (p.corpse && !p.fading) { live++; if (!oldest || p.bornAt < oldest.bornAt) oldest = p; }
    if (live >= cap && oldest) fl.remove(oldest, true);
    // one slice by a plane that misses the body: the same component / anatomy assembly as a cut, everything merged
    const capIndex = baked.materials ? baked.materials.length : 1;
    const mats = (baked.materials || []).map((m) => (m === this.capMaterial ? null : m));
    const anat = baked.anat && baked.elementOf ? baked.anat : null;
    if (anat) mats[capIndex + 1] = CAV_MAT;
    let maxY = -Infinity; const P = baked.positions;
    for (let i = 1; i < P.length; i += 3) if (P[i] > maxY) maxY = P[i];
    const res = sliceMesh(baked, { nx: 0, ny: -1, nz: 0, d: maxY + 1 }, { capMaterial: capIndex, minVolume: 1e-7, sides: 'pos', ...capOpts(mats, anat, baked.elementOf) });
    const mergeAll = (l) => (l.length > 1 ? [mergeComponents(l)] : l);
    let comp = null;
    if (anat) {
      const ctx = this._asmCtx(anat, capIndex, baked.anatIndex, 0, -1, 0, maxY + 1, null, false);
      ctx.spillMax = 0; ctx.merge = mergeAll;
      const asm = assemble(res, ctx);
      comp = asm.bodies[0] || null;
    } else comp = mergeAll(res.pos)[0] || null;
    if (!comp) return null;
    _lin.copy(actor?.velocity || _v2.set(0, 0, 0)); _lin.y = Math.min(_lin.y, 0);
    _ang.set(0, 0, 0);
    const p = fl.spawn(comp, null, null, {
      materials: mats, capIndex, capMode: 'full', linvel: _lin, angvel: _ang, owner: opts.owner || null, sourceAvatar: avatar,
      source: actor || null, anat, anatIndex: baked.anatIndex, cavIndex: capIndex + 1,
    });
    if (!p) return null;
    p.corpse = true;
    p.life = FLESH.life * (gr.level === 'max' ? 1.6 : 1);           // 25 s standard, 40 s max
    if (opts.seared) fl.setSeared(p, 1);
    avatar.setVisible?.(false);
    this.corpses++;
    this._account(t0);
    return p;
  }

  /** Live corpses. */
  corpseCount() { let n = 0; for (const p of this.flesh.list) if (p.corpse && !p.fading) n++; return n; }

  // ================================================================== anatomy (gore G4)
  /** Bake options for a body cut: the anatomy detail of the gore level / tier / LOD (null at 'magic' / 'off' or over the pool). */
  _bakeOpts(avatar) {
    const gr = this.game.gore;
    if (!gr || gr.__null || !gr.cfg?.anat || this.mode !== 'full' || !avatar?.asset) return null;
    const det = avatar.lod === 0 ? gr.caps?.anatLod0 : gr.caps?.anatLod1;
    if (!det) return null;
    const lim = TUNE.anatVerts[this.game.qualityName] || TUNE.anatVerts.quest;
    if (this.flesh.anatVerts > lim) return null;     // pool exhausted: painted cross-section fallback
    return { anatomy: det };
  }

  _asmCtx(anat, capIndex, anatIndex, nx, ny, nz, d, partNames, organ = false) {
    const gr = this.game.gore, caps = gr && !gr.__null ? gr.caps : null;
    let spill = caps ? caps.spillMax | 0 : 0;
    if (spill > 0) spill = Math.max(0, Math.min(spill, (caps.organMax | 0) - this.flesh.organCount() - this._spillQ.length));
    if (organ) spill = 0;
    return {
      anat, capIndex, anatIndex, cavIndex: capIndex + 1, plane: { nx, ny, nz, d }, spillMax: spill,
      near: !!(gr && gr.level === 'max'), keepTissue: gr && gr.level === 'max' ? null : KEEP_STD, merge: organ ? null : (l) => mergeBySkeleton(l, partNames || undefined),
    };
  }

  /** Spilled organs wait in a queue: <= TUNE.spillPerFrame Rapier bodies are created per frame (D18). */
  _queueOrgans(list, framePos, frameQuat, vel, mats, capIndex, mode, anatOpts, opts, push, normal = null) {
    if (!list || !list.length) return;
    const n = normal || _n;
    for (const m of list) {
      const side = m.side || 1;
      const lin = new THREE.Vector3();
      if (vel) lin.copy(vel);
      // with the host (pushed apart) but slower: the organ slides out of the cut face, then slumps
      lin.addScaledVector(n, side * Math.max(0, push - TUNE.spillOut)).y -= TUNE.spillDown;
      this._spillQ.push({ m, pos: framePos ? framePos.clone() : null, quat: frameQuat ? frameQuat.clone() : null, lin, mats, capIndex, mode, anatOpts, owner: opts?.owner || null, src: opts?.sourceAvatar || null, noPlayer: !!opts?.noPlayer });
    }
  }

  _spawnQueued() {
    const q = this._spillQ;
    let k = 0;
    while (q.length && k < TUNE.spillPerFrame) {
      const e = q.shift();
      _ang.set((Math.random() - 0.5) * 3, (Math.random() - 0.5) * 3, (Math.random() - 0.5) * 3);
      const p = this.flesh.spawn(e.m, e.pos, e.quat, { materials: e.mats, capIndex: e.capIndex, capMode: e.mode, linvel: e.lin, angvel: _ang, owner: e.owner, sourceAvatar: e.src, noPlayer: e.noPlayer, organ: true, ...e.anatOpts });
      if (p) this.spilled = (this.spilled | 0) + 1;
      k++;
    }
  }

  _noteCut(res, asm, anat, pieces, t0) {
    const tags = res.caps?.tags;
    const tissues = new Array(16).fill(0);
    if (tags) for (const t of tags) if (t > 0 && t < 16) tissues[t - 1]++;
    const st = asm ? asm.stats : null;
    this.lastCut = {
      ms: +(performance.now() - t0).toFixed(3), pieces, detail: anat ? anat.detail || null : null,
      inner: st ? st.inner : 0, bones: st ? st.bones : 0, organs: st ? st.organs : 0, spilled: st ? st.spilled : 0,
      cavities: st ? st.cavities : 0, innerCapTris: st ? st.innerCapTris : 0, tissues, bodyCapTris: res.capTris | 0,
    };
  }

  /** Build the anatomy of loaded presets ahead of the first cut (one preset per call, at most every 0.25 s). */
  _prebuild(dt) {
    this._prebuildT -= dt;
    if (this._prebuildT > 0) return;
    this._prebuildT = 0.25;
    const gr = this.game.gore, av = this.game.avatars;
    if (!gr || gr.__null || !gr.cfg?.anat || !av || !av._assets) return;
    for (const a of av._assets.values()) {
      if (a.state !== 'ready' || !a.geo) continue;
      for (const det of [gr.caps?.anatLod0, gr.caps?.anatLod1]) {
        if (!det || anatomyBuilt(a, det)) continue;
        anatomyOf(a, det);
        return;
      }
    }
  }

  // ================================================================== FX
  _cutFx(pos, dir, mode, scale) {
    const ps = this.game.particles;
    if (!ps || !pos) return;
    const gr = this.game.gore;
    if (mode === 'magic') {
      ps.burst?.('emberShower', pos, 0.22 * scale, dir, { count: 0.5 });
    } else if (gr && !gr.__null && gr.cfg?.blood && gr.modules?.blood) {
      gr.bleedAt(pos, dir, 1.4 * scale);          // gore G5: budgeted blood burst + wall / floor probes
    } else {
      ps.burst?.('splash', pos, 0.16 * scale, dir, { color: 0x4a0606, color2: 0x2a0303, count: 0.45 });
    }
  }

  /** The gore blood module (G5) when blood is shown, else null. */
  _goreBlood() {
    const gr = this.game.gore;
    return gr && !gr.__null && gr.cfg?.blood ? gr.modules?.blood || null : null;
  }

  _puff(pos, mode) {
    this.game.particles?.emit?.('ember', pos, 3, { radius: 0.05 });
    if (mode !== 'magic') this.game.particles?.emit?.('smoke', pos, 1, { size: [0.12, 0.2], alpha: 0.2 });
  }

  _account(t0) { const ms = performance.now() - t0; this.lastMs = ms; this.totalMs += ms; this.cuts++; }

  // ================================================================== lifecycle
  /**
   * Remove remains. No filter: everything. filter.source (an actor): only that actor's pieces / corpse / organs /
   * queued spills / dying entry (the sandbox respawn of the practice body); filter.corpses: only corpses.
   */
  clear(filter = null) {
    if (!filter || (!filter.source && !filter.corpses)) { this._spillQ.length = 0; this.dying.length = 0; this.flesh.clear(); return; }
    const src = filter.source || null, av = src?.avatar || null;
    const mine = (p) => (src ? p.source === src || (av && p.sourceAvatar === av) : true) && (!filter.corpses || p.corpse);
    for (let i = this.flesh.list.length - 1; i >= 0; i--) { const p = this.flesh.list[i]; if (mine(p)) this.flesh.remove(p, !!filter.dissolve); }
    if (src) {
      for (let i = this._spillQ.length - 1; i >= 0; i--) { const e = this._spillQ[i]; if (av && e.src === av) this._spillQ.splice(i, 1); }
      for (let i = this.dying.length - 1; i >= 0; i--) if (this.dying[i].actor === src || (av && this.dying[i].avatar === av)) this.dying.splice(i, 1);
    }
  }

  stats() {
    const s = this.flesh.stats();
    return { pieces: s.live, tris: s.tris, drawCalls: s.drawCalls, ms: this.lastMs, total: s.pieces, batches: s.batches, cuts: this.cuts, mode: this.mode,
      organs: s.organs, anatVerts: s.anatVerts, spillQueue: this._spillQ.length, lastCut: this.lastCut, corpses: this.corpseCount(), corpsesMade: this.corpses, dying: this.dying.length };
  }

  update(dt) {
    if (!this._hooked) this._hook();
    // gore caps: live flesh pieces (goreCaps fleshMax: 28 at 'magic' = today's value)
    const gr = this.game.gore;
    if (gr && !gr.__null && gr.caps && gr.caps.fleshMax > 0) this.flesh.maxLive = gr.caps.fleshMax;
    if (this._spillQ.length) this._spawnQueued();
    if (this.dying.length) { const now = this.game.time?.now ?? 0; for (let i = this.dying.length - 1; i >= 0; i--) if (now - this.dying[i].t > 2.5) this.dying.splice(i, 1); }
    this._prebuild(dt);
    this.flesh.update(dt);
  }
  postStep(dt) { this.flesh.postStep(dt); }

  /** Test / fallback helper: a stand-in humanoid implementing the Avatar dismemberment subset (§14). */
  createStandin(pos, yaw = 0) {
    const a = new StandinAvatar({ capMaterial: this.capMaterial });
    if (pos) a.setTransform(pos, yaw);
    this.game.scene?.add?.(a.root);
    return a;
  }

  /** Compile the batched program variants for avatar materials ahead of the first cut (call at loading time). */
  prewarm(materials = []) {
    const r = this.game.renderer, cam = this.game.camera, scene = this.game.scene;
    if (!r || !scene) return;
    for (const m of materials) this.flesh._batch(m);
    try { r.compile(scene, cam); } catch (e) { /* ignore */ }
  }
}

// ------------------------------------------------------------------ helpers
/** Keep only triangles whose vertices all belong to the given part ids (compacted BakedMesh). */
/**
 * Cap policy of a body cut (slice.js): garments (material.userData.capRole 'shell') stay open around a cut limb,
 * hair cards ('none') are never capped, body pockets (mouth) are filled, and caps carry their rim distance for the
 * layered cross-section shader (FleshPieces.makeCapMaterial).
 */
function capOpts(mats, anat = null, elementOf = null) {
  const capRoles = [];
  if (mats) for (let i = 0; i < mats.length; i++) { const r = mats[i]?.userData?.capRole; capRoles.push(r === 'shell' || r === 'none' || (anat && r === 'inner') ? r : null); }
  if (!anat) return { capRoles, fillHoles: true, capDist: true };
  // gore G4: nested anatomy ('inner' group) gets its own tissue-tagged caps (slice.js, CONTRACTS 16.2)
  return { capRoles, fillHoles: true, capDist: true, elementOf, innerTag: anat.tags };
}

function filterParts(baked, ids) {
  const P = baked.positions, I = baked.indices, parts = baked.parts;
  if (!parts) return null;
  const n = P.length / 3, map = new Int32Array(n).fill(-1);
  const groups = baked.groups && baked.groups.length ? baked.groups : [{ start: 0, count: I.length, materialIndex: 0 }];
  const idx = []; const outGroups = [];
  let nv = 0;
  for (const g of groups) {
    const start = idx.length;
    for (let j = g.start; j + 2 < g.start + g.count; j += 3) {
      const a = I[j], b = I[j + 1], c = I[j + 2];
      if (!ids.has(parts[a]) || !ids.has(parts[b]) || !ids.has(parts[c])) continue;
      for (const v of [a, b, c]) { if (map[v] < 0) map[v] = nv++; idx.push(map[v]); }
    }
    if (idx.length > start) outGroups.push({ start, count: idx.length - start, materialIndex: g.materialIndex });
  }
  if (!idx.length) return null;
  const out = { positions: new Float32Array(nv * 3), normals: new Float32Array(nv * 3), uvs: new Float32Array(nv * 2), parts: new Uint8Array(nv),
    indices: new Uint32Array(idx), groups: outGroups, materials: baked.materials };
  const EO = baked.elementOf;
  if (EO) { out.elementOf = new Uint16Array(nv); out.anat = baked.anat; out.anatIndex = baked.anatIndex; }
  for (let v = 0; v < n; v++) {
    const m = map[v]; if (m < 0) continue;
    out.positions[m * 3] = P[v * 3]; out.positions[m * 3 + 1] = P[v * 3 + 1]; out.positions[m * 3 + 2] = P[v * 3 + 2];
    out.normals[m * 3] = baked.normals[v * 3]; out.normals[m * 3 + 1] = baked.normals[v * 3 + 1]; out.normals[m * 3 + 2] = baked.normals[v * 3 + 2];
    if (baked.uvs) { out.uvs[m * 2] = baked.uvs[v * 2]; out.uvs[m * 2 + 1] = baked.uvs[v * 2 + 1]; }
    out.parts[m] = parts[v];
    if (EO) out.elementOf[m] = EO[v];
  }
  return out;
}

/**
 * Skeleton-aware merge of components of ONE side: separate closed sub-meshes of one body (clothing shells, eyes,
 * overlapping part meshes) belong together when their part sets are equal or adjacent in the skeleton AND their
 * bounds touch. Two legs below a waist cut stay separate (thighL / thighR are not adjacent).
 */
function mergeBySkeleton(comps, names = STANDIN_PARTS) {
  if (comps.length < 2) return comps;
  const sets = comps.map((c) => { const s = new Set(); for (let i = 0; i < c.parts.length; i += 7) s.add(c.parts[i]); return s; });
  const adj = (a, b) => {
    const pa = names[a], pb = names[b];
    return a === b || PART_PARENT[pa] === pb || PART_PARENT[pb] === pa;
  };
  const par = comps.map((_, i) => i);
  const find = (i) => { while (par[i] !== i) i = par[i] = par[par[i]]; return i; };
  for (let i = 0; i < comps.length; i++) for (let j = i + 1; j < comps.length; j++) {
    const a = comps[i], b = comps[j];
    let touch = true;
    for (let k = 0; k < 3 && touch; k++) touch = a.min[k] <= b.max[k] + 0.02 && b.min[k] <= a.max[k] + 0.02;
    if (!touch) continue;
    let linked = false;
    for (const x of sets[i]) { for (const y of sets[j]) if (adj(x, y)) { linked = true; break; } if (linked) break; }
    if (linked) par[find(i)] = find(j);
  }
  const groups = new Map();
  comps.forEach((c, i) => { const r = find(i); if (!groups.has(r)) groups.set(r, []); groups.get(r).push(c); });
  return [...groups.values()].map((l) => mergeComponents(l));
}

/**
 * gore G7 pinned remains (practice body): the components that stand on the ground (lowest min y, and every other
 * one whose bottom is within 5 cm of it: both legs; each >= 8 % of the cut's volume) are spawned FIXED, so the
 * standing remainder can be cut again and again from the top down. Returns a Set (or null).
 */
function pinComp(comps, pin) {
  if (!pin || !comps.length) return null;
  let tot = 0; for (const c of comps) tot += c.volume || 0;
  let low = Infinity;
  for (const c of comps) if ((c.volume || 0) >= 0.08 * tot && c.min[1] < low) low = c.min[1];
  const out = new Set();
  for (const c of comps) if ((c.volume || 0) >= 0.08 * tot && c.min[1] <= low + 0.05) out.add(c);
  return out;
}

function centerOnPlane(comps, plane, out) {
  out.set(0, 0, 0);
  let n = 0;
  for (const c of comps) { out.x += c.centroid[0]; out.y += c.centroid[1]; out.z += c.centroid[2]; n++; }
  if (n) out.multiplyScalar(1 / n);
  return plane.projectPoint(out, out);
}

export { FLESH };
