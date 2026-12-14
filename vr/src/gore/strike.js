// Strikes (package G6, design gore.md 2.7, D14): how a weapon / blade hit reaches a body: contact part, edge alignment,
// cut plane, outcome table (limb off / death cut / wound / stab / bruise).
// game.gore.strike(target, opts) resets the reused result object `out` ({ cut, lethal, parts: string[], wound, point })
// and passes it here. Thresholds live in Gore.js TUNE.strike (gore.tune.strike).
//
// Outcome table (kind from the weapon def: wound 'slash'|'stab'|'blunt', sharp 0..1):
//   slash, sharp >= 0.5, speed >= cutSpeed (or opts.assist: desktop / AI swings), edge >= edgeMin, authority:
//       lethal hit                               -> death cut along the real blade plane (target.onCut, body)
//       plane crosses a limb (sever.limbsCrossed) and (force | practice | damage >= 22 % maxHp | hp <= 50 % maxHp)
//                                                -> limb off (target.onCut, the replicated path)
//   slash otherwise                              -> 'slash' wound along the blade's travel, length 5..16 cm by speed
//   stab (or a thrust)                           -> 'stab' wound + a 3 s bleed at the contact part; never severs
//   blunt                                        -> 'bruise' (size by damage) + a little blood on heavy / head hits
// Limb cuts and lethal cuts are GAMEPLAY (every gore level, D10); wounds and blood follow the level (cfg.wound / blood).
// Bodies that do not bleed (stone, wood, spirits) still get lethal cuts on the blade plane but no wounds; 'inert'
// bodies (noGore, neutral) get nothing (D17). Limbs come off living HUMAN avatars only (chunk creatures keep their
// existing cut paths: rift, traced cuts).
import * as THREE from 'three';
import { autoKind } from './wounds.js';

/** Pure outcome decision (tests/unit/gore-strike.test.mjs). Returns 'cut' | 'limb' | 'slash' | 'stab' | 'bruise' | null. */
export function strikeOutcome(s, T) {
  // s: { kind, sharp, speed, edge, assist, lethal, crossesLimb, damage, hp, maxHp, practice, force, noCut, canCut }
  const kind = s.thrust ? 'stab' : s.kind;
  if (kind === 'slash') {
    const blade = (s.sharp ?? 1) >= 0.5 && (s.assist || (s.speed || 0) >= T.cutSpeed) && (s.edge ?? 1) >= T.edgeMin;
    if (blade && !s.noCut && s.canCut !== false) {
      if (s.lethal) return 'cut';
      const mhp = s.maxHp || 100;
      if (s.crossesLimb && (s.force || s.practice || (s.damage || 0) >= 0.22 * mhp || (s.hp ?? mhp) <= 0.5 * mhp)) return 'limb';
      if (s.practice) return 'cut';           // 稽古体 (G7): a torso / head pass cuts the body through (it dies by the cut)
    }
    // the flat of the blade (edge < edgeMin) only bruises
    return (s.edge ?? 1) < T.edgeMin ? 'bruise' : 'slash';
  }
  if (kind === 'stab') return 'stab';
  if (kind === 'blunt') return 'bruise';
  return null;
}

const _res = { part: -1, point: new THREE.Vector3(), normal: new THREE.Vector3(), dist: 0 };
const _n = new THREE.Vector3(), _pt = new THREE.Vector3(), _loc = new THREE.Vector3(), _ld = new THREE.Vector3(), _hp = new THREE.Vector3();
const _plane = new THREE.Plane(), _q = new THREE.Quaternion();
const _hit = { center: new THREE.Vector3(), radius: 0.45, strike: true };
const _st = { kind: null, sharp: 1, speed: 0, edge: 1, assist: false, lethal: false, crossesLimb: false, damage: 0, hp: 100, maxHp: 100,
  practice: false, force: false, noCut: false, canCut: true, thrust: false };
const SIDES = ['left', 'right'];

export class Strike {
  constructor(game, gore) {
    this.game = game; this.gore = gore;
    this.counters = { strikes: 0, cuts: 0, limbs: 0, slash: 0, stab: 0, bruise: 0 };
    this.last = { outcome: null, part: -1, edge: 1, speed: 0, normal: new THREE.Vector3(), point: new THREE.Vector3(),
      dir: new THREE.Vector3(), t: -1, target: null };       // dir / t / target: read by the cut report (G7, report.js)
  }
  init(gore) {}

  /**
   * Contact point of a blade segment a..b on target (world, written to out): the touched part's surface for a loaded
   * human avatar, else the target's aim point. Marks `target` as being struck so its 'damage' event does not add a
   * second (automatic) wound. Returns the part index or -1.
   */
  contact(target, a, b, out) {
    const w = this.gore.modules.wounds;
    if (w) w.pending = target;
    const av = target?.avatar;
    if (av && av.loaded && a && typeof av.closestPart === 'function' && av.closestPart(a, b || a, _res)) {
      out.copy(_res.point);
      return _res.part;
    }
    if (target?.getAimPoint) target.getAimPoint(out);
    else { const c = target && (target.center || target.position); if (c) out.copy(c); }   // a target with no position keeps out as it was
    return -1;
  }

  /** opts: { kind 'slash'|'stab'|'blunt', a, b, pa, pb, dir, speed, axis, flat, sharp, damage, owner, authority, model,
   *  point?, part?, edge?, assist?, thrust?, practice?, force?, noCut?, dmgType?, length?, side? } */
  strike(target, o, out) {
    const gore = this.gore, g = this.game, T = gore.tune.strike;
    const wm = gore.modules.wounds;
    if (wm && wm.pending === target) wm.pending = null;
    this.counters.strikes++;
    const body = gore.bodyOf(target);
    if (!body || body.cut === 'none') return;                         // inert (D17)
    // contact
    let part = o.part ?? -1;
    if (o.point) _pt.copy(o.point);
    else part = this.contact(target, o.a, o.b, _pt);
    if (wm && wm.pending === target) wm.pending = null;
    const av = target.avatar && target.avatar.loaded ? target.avatar : null;
    if (av && part < 0 && av.closestPart(_pt, _pt, _res)) part = _res.part;
    out.point = _pt; out.lethal = !target.alive;
    const dir = o.dir;
    const speed = o.speed || 0;
    // edge alignment: 1 - |flat . dir| (1 = edge leads); no flat (desktop, AI, magic blades) -> opts.edge or 1
    let edge = o.edge ?? 1;
    if (o.flat && dir) edge = 1 - Math.abs(o.flat.dot(dir));
    const kind = o.kind || (o.dmgType ? ({ slash: 'slash', bruise: 'blunt' })[autoKind(o.dmgType)] || null : null);
    // cut plane through the contact point: blade axis x travel direction
    let nOk = false, along = false;
    if (o.axis && dir) {
      _n.crossVectors(o.axis, dir); const l = _n.length();
      if (l > 0.2) { _n.divideScalar(l); nOk = true; }
      along = l < 0.35 && o.axis.dot(dir) > 0;               // the blade moves along its own axis, point first: a thrust
    }
    const mhp = target.maxHp || 100, dmg = o.damage || 0;
    const canCut = nOk && o.authority !== false && typeof target.onCut === 'function';
    let crosses = false, parts = null;
    if (kind === 'slash' && canCut) {
      _plane.setFromNormalAndCoplanarPoint(_n, _pt);
      _hit.center.copy(_pt); _hit.radius = Math.max(0.3, (o.length || 0.9) * 0.5);
      if (target.alive && av && g.sever && !g.sever.__null && typeof g.sever.limbsCrossed === 'function') {
        parts = g.sever.limbsCrossed(av, _plane, _hit);
        crosses = parts.length > 0;
      }
    }
    Object.assign(_st, { kind, sharp: o.sharp ?? (kind === 'slash' ? 1 : 0), speed, edge, assist: !!o.assist, lethal: out.lethal,
      // 稽古体 (G7): a pass whose contact is the head / neck / torso cuts the whole body, arms included
      crossesLimb: crosses && !((o.practice || target.practice) && part >= 0 && part <= 4), damage: dmg, hp: target.hp ?? mhp, maxHp: mhp, practice: !!(o.practice || target.practice),
      force: !!o.force, noCut: !!o.noCut, canCut, thrust: !!o.thrust || (kind === 'slash' && along) });
    const res = strikeOutcome(_st, T);
    const L = this.last;
    L.outcome = res; L.part = part; L.edge = edge; L.speed = speed; L.point.copy(_pt); if (nOk) L.normal.copy(_n);
    L.t = g.time?.now ?? 0; L.target = target; if (dir) L.dir.copy(dir); else L.dir.set(0, 0, 0);
    if (!res) {
      // weapons without a wound kind (fire / shock blades ...): the wound their damage type leaves
      const ak = autoKind(o.dmgType);
      if (ak && target.alive && gore.cfg.wound && gore.wound(target, ak, _pt, dir || null, 1)) out.wound = 1;
      return;
    }
    const bleeds = !!body.bleed;
    let woundKind = null, size = 1;
    if (res === 'cut' || res === 'limb') {
      // 稽古体 (practice body, G7): a torso pass kills it by the cut, then the death cut follows the blade plane
      if (res === 'cut' && target.alive && typeof target.die === 'function') { try { target.die(o.owner || null, 'cut'); } catch (e) { g.reportError?.('gore.strike practice', e); } out.lethal = true; }
      let r = null;
      try { r = target.onCut(_plane, o.owner || null, _hit); } catch (e) { g.reportError?.('gore.strike cut', e); }
      if (res === 'cut' || r === 'limb' || r === 'body') {
        out.cut = true;
        if (parts) for (let i = 0; i < parts.length && i < 2; i++) out.parts.push(parts[i]);
        this.counters[res === 'cut' ? 'cuts' : 'limbs']++;
      } else woundKind = 'slash';                                   // the plane missed the remaining limb: a cut wound
    } else woundKind = res;
    if (woundKind === 'slash') size = Math.max(0.05, Math.min(0.16, speed * 0.035 || 0.08)) / 0.1;
    else if (woundKind === 'bruise') size = 0.7 + Math.min(1.2, dmg / mhp * 3);
    else if (woundKind === 'stab') size = 0.8 + Math.min(0.6, dmg / mhp * 2);
    if (woundKind) {
      this.counters[woundKind] = (this.counters[woundKind] || 0) + 1;
      if (target.alive && gore.cfg.wound && gore.wound(target, woundKind, _pt, woundKind === 'slash' ? dir : (dir || null), size)) out.wound = 1;
      if (woundKind === 'stab' && target.alive && bleeds && av && part >= 0) this._stabBleed(av, part, _pt, dir, out.lethal);
      if (woundKind === 'bruise' && bleeds && (dmg >= 0.25 * mhp || part === 0)) gore.bleedAt(_pt, dir, 0.4, body.bleed);
    }
    // blood on the blade and the attacker's hand
    if (bleeds && gore.cfg.blood && (out.cut || woundKind === 'slash' || woundKind === 'stab')) {
      if (o.model) gore.bloodyWeapon(o.model, 0.12 + 0.3 * Math.min(1, dmg / mhp) + (out.cut ? 0.25 : 0));
      const ow = o.owner, oav = ow?.avatar;
      if (oav && oav.loaded && typeof oav.handWorld === 'function') {
        for (const s of SIDES) {
          if (o.side && o.side !== s && o.side !== 'both') continue;
          oav.handWorld(s, _hp);
          if (_hp.distanceTo(_pt) < 0.35) gore.smear(ow, s === 'left' ? 'handL' : 'handR', 0.3);
        }
      }
    }
  }

  /** 3 s bleed at the stab, riding on the part's bone (follows the animation). */
  _stabBleed(av, part, point, dir, lethal) {
    const bone = av.bones?.[av.asset.partSeg[part * 8]];
    if (!bone) return;
    bone.updateWorldMatrix(true, false);
    _loc.copy(point); bone.worldToLocal(_loc);
    _ld.copy(dir || _n).negate();
    // local direction: world -> bone (rotation only)
    _ld.applyQuaternion(bone.getWorldQuaternion(_q).invert());
    const flow = lethal && (part === 1 || part === 2) ? 1.0 : 0.35;
    this.gore.bleedFrom(bone, _loc, _ld, { flow, life: 3, drip: 2 });
  }
}
