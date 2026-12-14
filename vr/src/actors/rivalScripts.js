// Generic Rival archetype scripts (design sandbox.md 2.3.2): lets a Rival fight with ANY arsenal weapon whose def
// carries an archetype tag (def.arch, stamped by the arsenal lib factories: melee / grip2 / stick / paired / gun /
// throw / shield / bow / chain / tether ...). Untagged wands (category 'wand') use the 'wand' script when the def has
// def.ai = { range, hold } (their gestures are custom; without hints they are AI未対応); spells
// keep the Rival's own scripts (core ids) or today's 'tap' fallback. A fighter KIT is a Rival + loadout:
//
//   actors.spawn('rival', pos, { team, loadout: { id, name, right, left, spells, style, skill, look, colors } })
//     right / left  arsenal ids held in the hands (VirtualHand: press = act), null = free hand for spells
//     spells        <= 4 spell ids cast by the free hand(s) (the Rival's behaviour tree)
//     style         'rush' (keep reach) | 'guard' (hold ground, slow advance, shield up) | 'skirmish' (keep 0.6 x the
//                   weapon range, strafe) | 'caster' (the Rival's own movement)
//     skill 0..1    aim / timing quality (the Rival's difficulty)     look  avatar preset id | index | 'random'
//
// Scripts (VirtualHand pose + trigger per frame, see kitPose):
//   melee   close to 0.85 x engage distance; wind-up 0.25 s, one of 5 arcs (袈裟 L / R, 唐竹, 斬り上げ, 突き) in 0.22 s
//           with the blade pointing out from the shoulder (tip >= 4.5 m/s, weapons need 3), recover 0.35 - 0.8 s by skill
//   shield  held up toward the target / an incoming threat (<= 1.5 s), a short bash thrust when the target is < 1.2 m
//   gun     aim at the lead point (error 1.5 deg x (1 - skill) x 4), bursts of 1 - 3 presses of 0.08 s, 0.25 s apart
//   wand    point and tap (0.1 s press, or hold def.ai.hold s)
//   throw   0.25 s wind-up behind the shoulder, forward arc, release at the end with the hand velocity
// Unsupported archetypes (bow, chain, tether, untagged weapons / items / tools) are reported by aiSupport() so the
// spawn book lists them as 「AI未対応」 instead of letting them misbehave.
import * as THREE from 'three';
import { clamp } from '../core/math.js';

export const MELEE_ARCHS = Object.freeze(['melee', 'grip2', 'stick', 'paired']);
// Hints for core wands whose gesture an AI hand can perform (hold time, aim at the target's feet). Content may
// instead carry def.ai = { hold, ground, range }.
const WAND_AI = { thunder_caller_rod: { hold: 1.9, ground: true, range: 30 } };
const wandAi = (def) => def?.ai || WAND_AI[def?.id] || null;
export const SUPPORTED_ARCHS = Object.freeze([...MELEE_ARCHS, 'gun', 'wand', 'throw', 'shield']);
export const STYLES = Object.freeze({
  rush: { aggression: 0.85, defence: 0.25, mobility: 0.55, trickery: 0.05 },
  guard: { aggression: 0.45, defence: 0.9, mobility: 0.25, trickery: 0.05 },
  skirmish: { aggression: 0.5, defence: 0.4, mobility: 0.8, trickery: 0.1 },
  caster: { aggression: 0.55, defence: 0.5, mobility: 0.5, trickery: 0.35 },
});
const ARCS = ['kesaL', 'kesaR', 'karatake', 'kiriage', 'tsuki'];
const lerp = (a, b, t) => a + (b - a) * t;
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3(), _piv = new THREE.Vector3(), _t = new THREE.Vector3();
const _box = new THREE.Box3();

/** Archetype of a def for the AI (null when it has none the AI understands). */
export function archOf(def) {
  if (!def) return null;
  if (def.arch) return def.arch;
  if (def.kind === 'weapon' && def.category === 'wand' && (def.ai || WAND_AI[def.id])) return 'wand';  // custom gestures: hints needed
  if (def.kind === 'spell') return 'tap';
  return null;
}

/** { ok, arch } for a def held by a fighter: ok = a generic script exists (spells always: the Rival casts them). */
export function aiSupport(def) {
  const arch = archOf(def);
  if (!def) return { ok: false, arch: null };
  if (def.kind === 'spell') return { ok: true, arch };
  return { ok: SUPPORTED_ARCHS.includes(arch), arch };
}

const _len = new WeakMap();
/** Blade / shaft length of a held def from its model (m along the grip -Z), cached. */
export function weaponLength(game, def) {
  if (!def) return 0.9;
  if (_len.has(def)) return _len.get(def);
  let L = def.ai?.reach ?? 0;
  if (!L) {
    try {
      const m = game.spells?.getModel?.(def.id);
      if (m) { m.updateMatrixWorld?.(true); _box.setFromObject(m); L = Math.max(0.2, -_box.min.z); }
    } catch (e) { L = 0; }
  }
  if (!(L > 0.15)) L = def.category === 'polearm' ? 1.7 : def.category === 'blunt' ? 0.8 : 0.9;
  L = clamp(L, 0.25, 2.4);
  _len.set(def, L);
  return L;
}

// ---------------------------------------------------------------------------------------------- loadout
/** Constructor hook: turn a kit into the Rival's profile (name, spells, personality, look). */
export function applyLoadout(r, lo) {
  const kit = {
    id: String(lo.id || 'custom'), name: lo.name || null, right: lo.right || null, left: lo.left || null,
    spells: Array.isArray(lo.spells) ? lo.spells.slice(0, 4) : [], style: STYLES[lo.style] ? lo.style : 'rush',
    skill: clamp(Number.isFinite(lo.skill) ? lo.skill : 0.6, 0, 1), look: lo.look ?? 'random', colors: lo.colors || null,
  };
  r.kit = kit;
  r.kitArch = { right: null, left: null };
  r.kitT = { swing: 0, arcI: (Math.random() * ARCS.length) | 0 };
  const base = r.entry || {};
  r.entry = {
    ...base, id: `kit.${kit.id}`, name: kit.name || base.name, loadout: kit.spells, difficulty: kit.skill,
    personality: STYLES[kit.style], colors: kit.colors || base.colors, avatarPreset: kit.look,
    taunts: base.taunts,
  };
  if (kit.name) r.name = kit.name;
}

/** build() hook: equip the held weapons (after the spells), remember their archetypes. */
export function equipKit(r) {
  const g = r.game, kit = r.kit, defs = g.spells?.defs, c = r.caster;
  if (!kit || !defs || !c) return;
  for (const side of ['right', 'left']) {
    const id = kit[side];
    const def = id ? defs.get(id) : null;
    if (!def) { r.kitArch[side] = null; continue; }
    if (c.setSpell(side, id)) {
      r.kitArch[side] = archOf(def);
      if (!r.loadout.includes(id)) r.loadout.push(id);
      if (def.twoHanded) r.kitArch[side === 'right' ? 'left' : 'right'] = 'busy';
    }
  }
  // a free hand with no spell to hold keeps the first spell (or ward) ready
  const free = freeSide(r);
  const sp = kit.spells.find((s) => defs.has(s) && s !== 'ward') || kit.spells.find((s) => defs.has(s));
  if (free && sp) c.setSpell(free, sp);
  r._kitModels = null;
}

/** The hand without a kit weapon (prefers the left), or null. */
export function freeSide(r) {
  const k = r.kitArch;
  if (!k) return 'right';
  if (!k.left && !r.armLost('left')) return 'left';
  if (!k.right && !r.armLost('right')) return 'right';
  return null;
}

/** Held models of the kit weapons in the avatar's hands (same placement as RemotePlayer). */
export function attachKitModels(r) {
  const av = r.avatar, sp = r.game.spells;
  if (!av || av.loaded === false || typeof av.attach !== 'function' || r._kitModels || !sp?.modelInstance) return;
  r._kitModels = [];
  for (const side of ['right', 'left']) {
    const id = r.kit[side];
    const def = id ? sp.defs.get(id) : null;
    if (!def || r.kitArch[side] === 'busy') continue;
    let obj = null;
    try { obj = sp.modelInstance(id); } catch (e) { obj = null; }
    if (!obj) continue;
    const off = def.modelOffset, L = side === 'left';
    if (off || (L && def.mirrorLeft)) {
      const holder = new THREE.Group();
      if (off && Array.isArray(off.pos)) { obj.position.fromArray(off.pos); if (L) obj.position.x = -obj.position.x; }
      if (off && Array.isArray(off.rot)) obj.rotation.set(off.rot[0], L ? -off.rot[1] : off.rot[1], L ? -off.rot[2] : off.rot[2]);
      if (L && def.mirrorLeft) obj.scale.x *= -1;
      holder.add(obj); obj = holder;
    }
    try { av.attach(side, obj); r._kitModels.push(obj); } catch (e) { /* avatar without grips */ }
  }
}

export function detachKitModels(r) {
  if (!r._kitModels) return;
  for (const o of r._kitModels) o.removeFromParent();
  r._kitModels = null;
}

// ---------------------------------------------------------------------------------------------- think
/** Engage distance (centre to centre) for a melee weapon against a target. */
function engageDist(r, side, tg) {
  const def = r.game.spells.defs.get(r.kit[side]);
  return 0.5 + 0.85 * weaponLength(r.game, def) + (tg?.radius || 0.4) * 0.7;
}

function rangeOf(r, side) {
  const def = r.game.spells.defs.get(r.kit[side]), a = r.kitArch[side];
  if (def?.ai?.range) return def.ai.range;
  if (a === 'gun') return [4, 30];
  if (a === 'wand') return [3, wandAi(def)?.range || def?.range || 22];
  if (a === 'throw') return [4, 16];
  return [0, 2];
}

/** The weapon side that sets the movement (melee first, then ranged). */
function mainSide(r) {
  const k = r.kitArch;
  for (const s of ['right', 'left']) if (MELEE_ARCHS.includes(k[s]) && !r.armLost(s)) return s;
  for (const s of ['right', 'left']) if ((k[s] === 'gun' || k[s] === 'wand' || k[s] === 'throw') && !r.armLost(s)) return s;
  return null;
}

/**
 * Think hook (8 Hz) for kit fighters. Returns true when the kit handled movement + decisions (style != 'caster'
 * or a held weapon), false to let the Rival's own think continue (pure caster kits).
 */
export function kitThink(r, tg, dist, now) {
  const kit = r.kit, ms = mainSide(r);
  if (kit.style === 'caster' && !ms) return false;
  if (!r._kitModels && r.avatar) attachKitModels(r);
  kitMove(r, tg, dist, ms);
  // spells on the free hand (the Rival's own behaviour tree, forced to that side), alongside the weapon hand
  const free = freeSide(r);
  if (free && !r.action[free] && kit.spells.length && now >= (r.kitT.spellAt || 0)) {
    r.kitT.spellAt = now + lerp(2.2, 1.1, kit.skill) * (0.7 + Math.random() * 0.6);
    const keep = r.nextCast;
    r._decide(tg, dist, now, free);
    if (ms) r.nextCast = keep;                 // the weapon hand keeps its own rhythm
  }
  if (now < r.nextCast) return true;
  // weapon hands
  for (const side of ['right', 'left']) {
    const a = r.kitArch[side];
    if (!a || a === 'busy' || r.action[side] || r.armLost(side)) continue;
    if (MELEE_ARCHS.includes(a)) {
      if (dist <= engageDist(r, side, tg) * 1.05) { startKit(r, side, 'kmelee'); r.nextCast = now + 0.25 + 0.22 + lerp(0.8, 0.35, kit.skill) * (0.8 + Math.random() * 0.4); return true; }
    } else if (a === 'gun' || a === 'wand') {
      const [lo, hi] = rangeOf(r, side);
      if (dist >= lo * 0.5 && dist <= hi && r.canSee(tg)) { startKit(r, side, a === 'gun' ? 'kshoot' : 'kwand'); r.nextCast = now + lerp(1.2, 0.55, kit.skill) * (0.8 + Math.random() * 0.4); return true; }
    } else if (a === 'throw') {
      const [lo, hi] = rangeOf(r, side);
      if (dist >= lo && dist <= hi && r.canSee(tg)) { startKit(r, side, 'kthrow'); r.nextCast = now + lerp(1.6, 0.9, kit.skill); return true; }
    } else if (a === 'shield') {
      const near = dist < 3.2, ms2 = ms && r.action[ms];
      if (near && dist < 1.25 && Math.random() < 0.4) { startKit(r, side, 'kbash'); r.nextCast = now + 0.6; return true; }
      if (near && !ms2 && Math.random() < 0.3 + 0.4 * (kit.style === 'guard' ? 1 : 0)) { startKit(r, side, 'kblock', { hold: lerp(0.7, 1.4, Math.random()) }); }
    }
  }
  return true;
}

const _mv = { x: 0, z: 0 };
function kitMove(r, tg, dist, ms) {
  const kit = r.kit, P = r.position, sp = r.def.speed * (r.legLost() ? 0.45 : 1);
  const dx = tg.position.x - P.x, dz = tg.position.z - P.z, l = Math.hypot(dx, dz) || 1, fx = dx / l, fz = dz / l;
  r.strafeT -= 1 / r.def.thinkHz;
  if (r.strafeT <= 0 || r.blocked) { r.strafeT = 1 + Math.random() * 2; if (Math.random() < 0.6 || r.blocked) r.strafeDir *= -1; }
  let want = 0, strafe = 0, k = 1;
  const a = ms ? r.kitArch[ms] : null;
  if (a && MELEE_ARCHS.includes(a)) {
    const D = engageDist(r, ms, tg);
    want = dist > D * 0.85 ? 1 : dist < D * 0.5 ? -0.7 : 0;
    strafe = want === 0 ? 0.25 : 0.1;
    if (kit.style === 'guard') k = dist > D * 2 ? 0.55 : 0.4;
    if (r.action[ms] && r.action[ms].kind === 'kmelee') k *= 0.45;
  } else if (a) {
    const [lo, hi] = rangeOf(r, ms), keep = clamp(hi * 0.6, lo + 1, hi);
    want = dist > keep * 1.15 ? 1 : dist < Math.max(lo, keep * 0.6) ? -1 : 0;
    strafe = 0.5 + 0.4 * r.pers.mobility;
  } else {
    // shield-only / unarmed kit: close in behind the shield
    want = dist > 1.6 ? 1 : 0; strafe = 0.1; k = 0.6;
  }
  // a throw plants the feet: the thrown archetype takes the hand's world velocity, body motion included
  if (r.action.right?.kind === 'kthrow' || r.action.left?.kind === 'kthrow') { r.stop(); r.faceTarget(tg); return; }
  _mv.x = fx * want + -fz * r.strafeDir * strafe;
  _mv.z = fz * want + fx * r.strafeDir * strafe;
  if (Math.hypot(_mv.x, _mv.z) < 0.05) r.stop();
  else r.steer(_mv.x, _mv.z, sp * k, true);
  r.faceTarget(tg);
}

// ---------------------------------------------------------------------------------------------- actions
/** Start a kit weapon action on a hand (the hand already holds the weapon). */
export function startKit(r, side, kind, o = {}) {
  if (r.armLost(side)) return null;
  r._endAction(side);
  const sk = r.kit.skill;
  const a = { id: r.kit[side], side, t: 0, kind, press: 0, release: 0, end: 0.5, point: null, o, fired: false, err: new THREE.Vector3() };
  a.err.set(Math.random() - 0.5, (Math.random() - 0.5) * 0.6, Math.random() - 0.5).multiplyScalar(lerp(0.1, 0.012, sk));
  switch (kind) {
    case 'kmelee': {
      a.arc = r.kitArch[side] === 'stick' && Math.random() < 0.6 ? 'tsuki' : ARCS[(r.kitT.arcI++) % ARCS.length];
      a.wind = 0.25; a.swing = 0.22; a.press = a.wind - 0.02; a.release = a.wind + a.swing + 0.02; a.end = a.release + lerp(0.35, 0.15, sk);
      a.mirror = side === 'left' ? -1 : 1;
      break;
    }
    case 'kshoot': {
      a.shots = 1 + ((Math.random() * (1 + 2 * sk)) | 0); a.press = 0.15; a.end = 0.15 + a.shots * 0.25 + 0.1;
      a.err.multiplyScalar(0.6);
      break;
    }
    case 'kwand': {
      const def = r.game.spells.defs.get(a.id);
      a.press = 0.12; a.release = a.press + (wandAi(def)?.hold ?? 0.12); a.ground = !!wandAi(def)?.ground; a.end = a.release + 0.3;
      break;
    }
    case 'kthrow': a.press = 0.05; a.wind = 0.3; a.swing = 0.16; a.release = a.wind + a.swing; a.end = a.release + 0.3; break;
    case 'kblock': a.press = 0.05; a.release = Math.min(1.5, o.hold ?? 1); a.end = a.release + 0.1; a.from = o.from ? o.from.clone() : null; break;
    case 'kbash': a.press = 0.02; a.release = 0.3; a.end = 0.45; break;
    default: return null;
  }
  r.action[side] = a;
  return a;
}

/**
 * Rival._start hook for kit fighters: a spell may not replace a held kit weapon. Returns null (refuse) when the side
 * holds a weapon and id is another def, the action for kit kinds, undefined to continue with the Rival's own script.
 */
export function kitStartGuard(r, side, id) {
  const k = r.kitArch?.[side];
  if (!k) return undefined;
  if (id === r.kit[side]) return undefined;
  return null;
}

/** Rival._doReact hook: ward reactions use the shield (or the free hand); returns true when handled. */
export function kitReact(r, react) {
  if (react.kind !== 'ward') return false;
  for (const side of ['left', 'right']) if (r.kitArch[side] === 'shield' && !r.armLost(side)) {
    if (r.action[side] && r.action[side].kind === 'kblock') return true;
    startKit(r, side, 'kblock', { hold: Math.max(0.5, react.eta - r.game.time.now + 0.35), from: react.from });
    return true;
  }
  const free = freeSide(r);
  if (!free) return true;                    // no hand for a ward: the reaction is dropped (dodges still happen)
  if (r.action[free] && r.action[free].id !== 'ward') r._endAction(free);
  const tti = Math.max(0, react.eta - r.game.time.now);
  r._start(free, 'ward', { raise: Math.random() < r.difficulty * 0.75 ? Math.max(0, tti - 0.11) : 0, lower: tti + 0.35, from: react.from });
  r.wardCd = 0.6;
  return true;
}

// ---------------------------------------------------------------------------------------------- poses
/**
 * Pose of a kit action this frame (Rival._driveHands default branch). sh = shoulder, f = forward, rt = right,
 * up = world up, s = side sign (+1 right, -1 left). Writes outP / outAim; returns flags 1 trigger, 2 grip, 4 exact.
 */
export function kitPose(r, a, T, s, sh, f, rt, up, outP, outAim) {
  const tg = r.target;
  if (tg && tg.alive) { tg.getAimPoint ? tg.getAimPoint(_t) : _t.copy(tg.center || tg.position); }
  else _t.copy(r.center).addScaledVector(f, 5);
  switch (a.kind) {
    case 'kmelee': {
      const m = a.mirror, arc = a.arc;
      // start / end hand positions of the arc (relative to the shoulder)
      if (arc === 'kesaL' || arc === 'kesaR') {
        const k = (arc === 'kesaR' ? 1 : -1) * m;
        _a.copy(sh).addScaledVector(up, 0.35).addScaledVector(rt, 0.4 * k).addScaledVector(f, 0.12);
        _b.copy(sh).addScaledVector(up, -0.4).addScaledVector(rt, -0.35 * k).addScaledVector(f, 0.5);
      } else if (arc === 'kiriage') {
        _a.copy(sh).addScaledVector(up, -0.5).addScaledVector(rt, 0.3 * m).addScaledVector(f, 0.25);
        _b.copy(sh).addScaledVector(up, 0.35).addScaledVector(rt, -0.3 * m).addScaledVector(f, 0.45);
      } else if (arc === 'karatake') {
        _a.copy(sh).addScaledVector(up, 0.5).addScaledVector(rt, -0.12 * s).addScaledVector(f, 0.05);
        _b.copy(sh).addScaledVector(up, -0.45).addScaledVector(rt, -0.12 * s).addScaledVector(f, 0.55);
      } else {     // tsuki: thrust along the line to the target
        _a.copy(sh).addScaledVector(up, -0.2).addScaledVector(f, 0.0);
        _b.copy(sh).addScaledVector(up, -0.12).addScaledVector(f, 0.8);
      }
      let flags = 0;
      if (T < a.wind) {
        outP.copy(sh).addScaledVector(up, -0.5).addScaledVector(f, 0.2).lerp(_a, ease(T / a.wind));
      } else {
        const k = clamp((T - a.wind) / a.swing, 0, 1);
        outP.lerpVectors(_a, _b, k < 1 ? k * k * (3 - 2 * k) * 0.35 + k * 0.65 : 1);
        if (T <= a.wind + a.swing + 0.02) flags |= 4;
      }
      // blade direction: out from a pivot behind the shoulder through the hand (sweeps through the target);
      // the thrust points at the target
      if (arc === 'tsuki') outAim.subVectors(_t, outP).addScaledVector(a.err, outP.distanceTo(_t));
      else { _piv.copy(sh).addScaledVector(f, -0.35).addScaledVector(up, -0.1); outAim.subVectors(outP, _piv); }
      if (outAim.lengthSq() < 1e-6) outAim.copy(f);
      outAim.normalize();
      if (T >= a.press && T < a.release) flags |= 1;
      return flags;
    }
    case 'kshoot': case 'kwand': {
      _v.copy(_t);
      if (a.ground && tg?.pos) _v.copy(tg.pos);
      if (tg && tg.alive && a.kind === 'kshoot') r.leadPoint(tg, sh, 60, _v, 0.8 + 0.2 * r.kit.skill);
      _v.addScaledVector(a.err, _v.distanceTo(sh));
      outAim.subVectors(_v, sh).normalize();
      outP.copy(sh).addScaledVector(outAim, 0.55).addScaledVector(up, -0.06);
      let on = false;
      if (a.kind === 'kshoot') { for (let i = 0; i < a.shots; i++) { const t0 = a.press + i * 0.25; if (T >= t0 && T < t0 + 0.08) on = true; } }
      else on = T >= a.press && T < a.release;
      return (on ? 1 : 0) | 4;
    }
    case 'kthrow': {
      // lob: aim above the target by the drop of a ~20 m/s throw (what a 6 m/s hand swing gives the thrown
      // archetype); the hand moves ALONG that line (the archetype blends the aim with the hand velocity), from
      // behind the shoulder to an arm's length in front
      _v.copy(_t).addScaledVector(a.err, _t.distanceTo(sh));
      const d = _v.distanceTo(sh);
      _v.y += 0.5 * 9.81 * (d / 20) * (d / 20);
      outAim.subVectors(_v, sh).normalize();
      _a.copy(sh).addScaledVector(outAim, -0.35).addScaledVector(up, 0.08).addScaledVector(rt, 0.1 * s);
      _b.copy(sh).addScaledVector(outAim, 0.65);
      if (T < a.wind) outP.copy(sh).addScaledVector(up, -0.4).addScaledVector(f, 0.2).lerp(_a, ease(T / a.wind));
      else outP.lerpVectors(_a, _b, clamp((T - a.wind) / a.swing, 0, 1));
      return (T >= a.press && T < a.release ? 1 : 0) | (T >= a.wind ? 4 : 0);
    }
    case 'kblock': {
      if (a.from) outAim.subVectors(a.from, sh); else outAim.subVectors(_t, sh);
      outAim.y *= 0.4; if (outAim.lengthSq() < 1e-4) outAim.copy(f); outAim.normalize();
      outP.copy(sh).addScaledVector(outAim, 0.42).addScaledVector(up, -0.12).addScaledVector(rt, -0.05 * s);
      return T >= a.press && T < a.release ? 1 : 0;
    }
    case 'kbash': {
      outAim.subVectors(_t, sh).normalize();
      const k = ease(T / 0.2);
      outP.copy(sh).addScaledVector(up, -0.15).addScaledVector(outAim, lerp(0.2, 0.7, k));
      return 4;                 // shield bash = a thrust with the trigger up (shield() onBash)
    }
    default:
      outP.copy(sh).addScaledVector(up, -0.5).addScaledVector(f, 0.22); outAim.copy(f);
      return 0;
  }
}
