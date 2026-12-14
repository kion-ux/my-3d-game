// =====================================================================================================
// MAGIA FRACTA — Morph core (変身). Transformation forms are DATA (MorphDef) registered here; one MorphState per
// combatant (player.morph). The player stays the simulated entity (capsule, controller, hp, net snapshot): a form
// only swaps the capsule size, the view scale, the movement set, the attack bindings and adds a form HP pool that
// absorbs damage first. Pure-ish: no three.js import (vectors are plain {x,y,z} or whatever the caller passes).
//
// API (docs/CONTRACTS.md §Morph)
//   registerForm(def) -> frozen def (throws on bad / duplicate id)   unregisterForm(id)   formOf(id)   formIds()
//   begin(who, id, opts?) -> MorphState | null (refused: who.morph.lastRefusal = 'unknown'|'already'|'dead'|'room'|'slot')
//   end(who, reason) -> bool          reason: 'revert'|'timeout'|'hp'|'death'|'respawn'|'mode'|'mana'|'body'|'net'|...
//   update(who, dt)                   per frame, from Player.update before movement (no allocations)
//   absorb(who, amount, type) -> amount that reaches the player (Player.damage hook)
//   curse(target, formId, t, owner) / setScaleTimed(target, s, t, owner) / petrify(target, rate, owner)
//   tick(game, dt)                    timed effects on others (curses, scales, stone decay); from Player.update
//   ik2(root, target, l1, l2, pole, outMid) -> reach 0..1 (analytic two-bone IK, plain {x,y,z})
//   active(who) -> def | null         createState() -> MorphState
// Events: 'morph:begin' {who, id, scale}  'morph:end' {who, id, reason}  'morph:hit' {who, amount, type, hp}
//         'morph:refuse' {who, id, reason}
// =====================================================================================================
import { S } from '../../ui/strings.js';

const FORMS = new Map();
const ID_RE = /^[a-z0-9_]{1,24}$/;
const KINDS = ['body', 'self', 'critter'];
export const SCALE_MIN = 0.25, SCALE_MAX = 3.5;
export const EYE_REF = 1.62;                // standing eye height the rig assumes (flat eyeHeight, XR reference)
export const REVERT_HOLD = 0.6;             // s both hands at the face
export const REVERT_RADIUS = 0.26;          // m (x view scale) hand to head
const BASE_R = 0.28, BASE_H = 1.7;          // PLAYER.radius / height (fallback when `who` has no prev values)
const SIDES = ['left', 'right'];
const ATTACK_ON = ['trigger', 'hold', 'release', 'swing', 'punch', 'grip'];

const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);

function deepFreeze(o) {
  if (!o || typeof o !== 'object' || Object.isFrozen(o)) return o;
  Object.freeze(o);
  for (const k of Object.keys(o)) { const v = o[k]; if (v && typeof v === 'object' && !ArrayBuffer.isView(v)) deepFreeze(v); }
  return o;
}

/**
 * Register a form. Missing fields get defaults; the stored def is frozen. See the MorphDef doc in docs/CONTRACTS.md.
 * Throws on a bad id, an unknown kind or a duplicate id (mods: unregisterForm first to replace one).
 */
export function registerForm(def) {
  if (!def || typeof def !== 'object') throw new Error('morph.registerForm: def must be an object');
  const id = def.id;
  if (typeof id !== 'string' || !ID_RE.test(id)) throw new Error(`morph.registerForm: bad id '${id}' ([a-z0-9_]{1,24})`);
  if (FORMS.has(id)) throw new Error(`morph.registerForm: duplicate id '${id}'`);
  const kind = def.kind || 'self';
  if (!KINDS.includes(kind)) throw new Error(`morph.registerForm: '${id}' unknown kind '${kind}'`);
  if (kind !== 'self' && !(def.body && typeof def.body.type === 'string')) throw new Error(`morph.registerForm: '${id}' (${kind}) needs body.type`);
  const v = def.view || {};
  const scale = clamp(+v.scale || 1, SCALE_MIN, SCALE_MAX);
  const cap = v.capsule || null;
  const m = def.motion || {};
  const attacks = {};
  if (def.attacks) {
    for (const k of Object.keys(def.attacks)) {
      const a = def.attacks[k];
      if (!a || typeof a.fn !== 'function') throw new Error(`morph.registerForm: '${id}' attack '${k}' needs fn`);
      const on = a.on || 'trigger';
      if (!ATTACK_ON.includes(on)) throw new Error(`morph.registerForm: '${id}' attack '${k}' unknown on '${on}'`);
      attacks[k] = { on, fn: a.fn, cd: Math.max(0, +a.cd || 0), speed: +a.speed || (on === 'punch' ? 3 : 2.5), hand: a.hand || (k === 'left' || k === 'right' ? k : 'right') };
    }
  }
  const out = {
    ...def,
    id, kind,
    name: def.name || id,
    body: def.body ? { scale: 1, hideNear: 0.45, follow: 'yaw', ...def.body } : null,
    view: {
      scale,
      eye: v.eye === undefined || v.eye === null ? null : +v.eye,          // world eye height (m); null = EYE_REF x scale
      capsule: cap ? { r: +cap.r || BASE_R * scale, h: Math.max(+cap.h || BASE_H * scale, 2 * (+cap.r || BASE_R * scale) + 0.05) } : null,
      fade: v.fade === undefined ? 0.25 : Math.max(0, +v.fade),
      ease: v.ease === undefined ? 0.6 : Math.max(0, +v.ease),
      tint: Array.isArray(v.tint) ? v.tint.slice(0, 3) : (Array.isArray(def.tint) ? def.tint.slice(0, 3) : null),
    },
    // all numeric with neutral defaults (no null checks in update: a null|number phi would box doubles every frame)
    motion: {
      speedScale: m.speedScale === undefined ? 1 : +m.speedScale,      // x max(0.55, sqrt(view scale))
      jumpScale: m.jumpScale === undefined ? 1 : +m.jumpScale,         // x max(0.55, sqrt(view scale))
      gravityScale: m.gravityScale === undefined ? 1 : +m.gravityScale,
      airControl: m.airControl === undefined ? 1 : +m.airControl,
      maxFall: m.maxFall === undefined ? 40 : +m.maxFall,
      airJumps: m.airJumps === undefined ? 0 : +m.airJumps,
      noFallDamage: !!m.noFallDamage,
      fly: m.fly || null,
    },
    hp: Math.max(0, +def.hp || 0),
    bleed: def.bleed === undefined ? 0.5 : clamp(+def.bleed, 0, 1),
    duration: def.duration === undefined ? 20 : (def.duration === Infinity ? Infinity : Math.max(0.1, +def.duration)),
    upkeep: Math.max(0, +def.upkeep || 0),
    damageTypes: def.damageTypes || null,
    canCast: !!def.canCast,
    canGrip: !!def.canGrip,
    attacks,
    attackKeys: Object.keys(attacks),
  };
  deepFreeze(out);
  FORMS.set(id, out);
  return out;
}

export function unregisterForm(id) { return FORMS.delete(id); }
export function formOf(id) { return FORMS.get(id) || null; }
export function formIds() { return [...FORMS.keys()]; }

/** One per combatant (Player creates it in its constructor). */
export function createState() {
  return {
    def: null, id: null, who: null, t: 0, left: 0, hp: 0, maxHp: 0, scale: 1,
    body: null, prevRadius: BASE_R, prevHeight: BASE_H,
    suspended: false, savedEnabled: true, savedHandsVisible: true,
    revertHold: 0, revertArmed: false, keyWas: false,
    cd: Object.create(null),               // attack key -> game time it is ready again
    trigWas: { left: false, right: false }, gripWas: { left: false, right: false },
    lastRefusal: null, lastEnd: null, ending: false, pendingEnd: null, data: Object.create(null),
  };
}

export function active(who) { return who && who.morph && who.morph.def ? who.morph.def : null; }

// ------------------------------------------------------------------ event wiring (once per game)
const _wired = new WeakSet();
function wire(game) {
  if (!game || _wired.has(game) || !game.events || typeof game.events.on !== 'function') return;
  _wired.add(game);
  const endPlayer = (reason) => { const p = game.player; if (p && p.morph && p.morph.def) end(p, reason); };
  game.events.on('mode:start', () => { endPlayer('mode'); clearTimed(game); });
  game.events.on('mode:end', () => { endPlayer('mode'); clearTimed(game); });
  game.events.on('player:respawn', () => endPlayer('respawn'));
  game.events.on('kill', (e) => { const t = e && e.target; if (t && t.morph && t.morph.def) end(t, 'death'); });
}

function emit(game, name, payload) { try { game.events?.emit?.(name, payload); } catch (e) { game.reportError?.(`morph ${name}`, e); } }

const REFUSE_TEXT = { room: 'refuseRoom', already: 'refuseAlready', slot: 'refuseSlot', dead: 'refuseDead', unknown: 'refuseUnknown' };
function refuse(who, st, id, reason, quiet) {
  st.lastRefusal = reason;
  if (who.isLocal && !quiet) { try { who.game.ui?.toast?.(S.morph[REFUSE_TEXT[reason]] || reason, 2); } catch (e) { /* ui optional */ } }
  emit(who.game, 'morph:refuse', { who, id, reason });
  return null;
}

/** Capsule (radius, height) a form gives at view scale s (opts.scale may override the def scale). */
export function capsuleFor(def, s) {
  const c = def.view.capsule;
  if (!c) return { r: BASE_R * s, h: BASE_H * s };
  const k = s / def.view.scale;
  return { r: c.r * k, h: c.h * k };
}

/** World eye height for a form at scale s and the matching rig eye shift (dolly y offset above the feet). */
export function eyeFor(def, s) {
  const eye = def.view.eye === null ? EYE_REF * s : def.view.eye * (s / def.view.scale);
  return { eye, shift: eye - EYE_REF * s };
}

const _spot = { x: 0, y: 0, z: 0 };
const _hinted = new WeakSet();

/**
 * Transform `who` into form `id`. opts: { scale, duration, hp, source, silent }. Returns the MorphState or null.
 * Order: validate -> room for the new capsule (moves the player to a free spot next to walls; refuses under a roof)
 * -> body actor -> commit (capsule, view scale + comfort fade, hands suspended, net extras) -> def.onBegin.
 */
export function begin(who, id, opts = {}) {
  if (!who) return null;
  const game = who.game;
  wire(game);
  const st = who.morph || (who.morph = createState());
  st.lastRefusal = null;
  const def = typeof id === 'object' && id ? FORMS.get(id.id) || null : FORMS.get(id) || null;
  if (!def) return refuse(who, st, id, 'unknown', opts.quiet);
  if (st.def) return refuse(who, st, def.id, 'already', opts.quiet);
  if (who.alive === false) return refuse(who, st, def.id, 'dead', opts.quiet);
  const s = clamp(opts.scale === undefined ? def.view.scale : +opts.scale || 1, SCALE_MIN, SCALE_MAX);
  const cap = capsuleFor(def, s);
  // room for the new capsule (growing): a free spot nearby or refuse
  let moveTo = null;
  if (typeof who.findBodySpot === 'function' && (cap.r > who.radius + 1e-3 || cap.h > who.height + 1e-3)) {
    moveTo = who.findBodySpot(cap.r, cap.h, _spot);
    if (!moveTo) return refuse(who, st, def.id, 'room', opts.quiet);
  }
  // body actor (creature forms)
  let body = null;
  if (def.kind !== 'self' && def.body && game.actors && typeof game.actors.spawn === 'function' && !opts.noBody) {
    try {
      body = game.actors.spawn(def.body.type, who.position, {
        team: who.team, summoner: who, yaw: game.rig && who.isLocal ? game.rig.headYaw : (who.yaw || 0),
        scale: (def.body.scale || 1) * (s / def.view.scale), morphHost: who, instant: true, life: 0,
      });
    } catch (e) { game.reportError?.('morph body spawn', e); body = null; }
    if (!body) return refuse(who, st, def.id, 'slot', opts.quiet);
    attachBody(body, who);
  }
  // commit
  st.def = def; st.id = def.id; st.who = who; st.t = 0; st.ending = false;
  st.left = opts.duration === undefined ? def.duration : +opts.duration;
  st.maxHp = st.hp = opts.hp === undefined ? def.hp : Math.max(0, +opts.hp);
  st.scale = s; st.body = body;
  st.prevRadius = who.radius || BASE_R; st.prevHeight = who.height || BASE_H;
  st.revertHold = 0; st.revertArmed = false; st.keyWas = true;
  for (const k in st.cd) st.cd[k] = 0;
  for (const k in st.data) delete st.data[k];
  st.trigWas.left = st.trigWas.right = true; st.gripWas.left = st.gripWas.right = true;   // no attack on the casting press
  st.source = opts.source || null;
  if (moveTo && typeof who.shiftTo === 'function') who.shiftTo(moveTo);
  if (typeof who.setBody === 'function') who.setBody({ radius: cap.r, height: cap.h });
  if (who.isLocal) {
    const rig = game.rig, ey = eyeFor(def, s);
    if (rig && typeof rig.setWorldScale === 'function') rig.setWorldScale(s, def.view.ease, ey.shift);
    comfort(game, def, opts.silent);
    if (!def.canCast) suspendHands(game, st);
    try { game.net?.setExtra?.('mf', def.id); game.net?.setExtra?.('sc', s === 1 ? null : Math.round(s * 1000) / 1000); } catch (e) { /* offline */ }
    // the revert rule once per session (first transformation)
    if (!_hinted.has(game) && !opts.quiet && def.id !== '_scale') {
      _hinted.add(game);
      try { game.ui?.toast?.(rig && rig.isXR ? S.morph.hintVR : S.morph.hintPC, 3.5); } catch (e) { /* ui optional */ }
    }
  }
  try { def.onBegin?.(st, who); } catch (e) { game.reportError?.(`morph ${def.id}.onBegin`, e); }
  emit(game, 'morph:begin', { who, id: def.id, scale: s });
  return st;
}

function comfort(game, def, silent) {
  const rig = game.rig;
  if (silent || !rig || typeof rig.comfortFade !== 'function') return;
  if (game.settings?.morphComfort === 'none') return;
  const t = def.view.tint;
  rig.comfortFade(t ? t[0] : 0.55, t ? t[1] : 0.4, t ? t[2] : 0.9, Math.max(0.25, def.view.fade + def.view.ease * 0.5));
}

function attachBody(body, who) {
  try {
    if (typeof body.setMounted === 'function') body.setMounted(true);
    else body.mounted = true;
    body.morphHost = who;
    body.noTarget = true;
  } catch (e) { /* duck-typed actor */ }
}

function suspendHands(game, st) {
  const c = game.spells?.localCaster;
  if (c && !c.__null) {
    try { c.cancelAll?.(); } catch (e) { /* ignore */ }
    st.savedEnabled = c.enabled !== false;
    c.enabled = false;
  }
  const hv = game.spells?.handView;
  if (hv && typeof hv.setVisible === 'function') { st.savedHandsVisible = hv.visible !== false; hv.setVisible(false); }
  try { game.telekinesis?.releaseAll?.(); } catch (e) { /* ignore */ }
  st.suspended = true;
}

function resumeHands(game, st) {
  if (!st.suspended) return;
  st.suspended = false;
  const c = game.spells?.localCaster;
  if (c && !c.__null) c.enabled = st.savedEnabled;
  const hv = game.spells?.handView;
  if (hv && typeof hv.setVisible === 'function') hv.setVisible(st.savedHandsVisible);
}

/** End the current form of `who`. Safe to call when not transformed (returns false). */
export function end(who, reason = 'revert') {
  const st = who && who.morph;
  if (!st || !st.def || st.ending) return false;
  st.ending = true;
  const def = st.def, game = who.game;
  const dead = who.alive === false;
  // body actor: burst on hp / death, quiet expiry otherwise
  const body = st.body; st.body = null;
  if (body) {
    try {
      body.morphHost = null;
      if (typeof body.setMounted === 'function') body.setMounted(false); else body.mounted = false;
      if ((reason === 'hp' || reason === 'death') && typeof body.die === 'function' && body.alive) body.die(who);
      else if (typeof body.expire === 'function') body.expire();
      else if (game.actors?.remove) game.actors.remove(body);
    } catch (e) { game.reportError?.('morph body end', e); }
  }
  // capsule back (growing back from a tiny form needs room: nudge to a free spot when alive)
  if (typeof who.setBody === 'function') {
    if (!dead && typeof who.findBodySpot === 'function' && (st.prevRadius > who.radius + 1e-3 || st.prevHeight > who.height + 1e-3)) {
      const spot = who.findBodySpot(st.prevRadius, st.prevHeight, _spot, true);
      if (spot && typeof who.shiftTo === 'function') who.shiftTo(spot);
    }
    who.setBody({ radius: st.prevRadius, height: st.prevHeight });
  }
  if (who.isLocal) {
    const rig = game.rig, instant = reason === 'mode' || reason === 'net';
    if (rig && typeof rig.setWorldScale === 'function') rig.setWorldScale(1, instant ? 0 : def.view.ease, 0);
    if (!instant && !dead) comfort(game, def, false);
    resumeHands(game, st);
    try { game.net?.setExtra?.('mf', null); game.net?.setExtra?.('sc', null); } catch (e) { /* offline */ }
    if ((reason === 'hp' || reason === 'timeout') && def.id !== '_scale') { try { game.ui?.toast?.(reason === 'hp' ? S.morph.broken : S.morph.ended, 1.6); } catch (e) { /* ui optional */ } }
  }
  st.def = null; st.id = null; st.scale = 1; st.hp = st.maxHp = 0; st.lastEnd = reason;
  try { def.onEnd?.(st, who, reason); } catch (e) { game.reportError?.(`morph ${def.id}.onEnd`, e); }
  st.ending = false;
  emit(game, 'morph:end', { who, id: def.id, reason });
  return true;
}

/**
 * Damage hook: returns the part of `amount` that reaches the player. Form damage-type factors apply first, the form
 * HP pool absorbs, the overflow passes x def.bleed and the form ends ('hp', deferred to the next update so no collider
 * is rebuilt inside a physics callback).
 */
export function absorb(who, amount, type = 'magic') {
  const st = who && who.morph;
  if (!st || !st.def || !(amount > 0)) return amount;
  const def = st.def;
  const k = def.damageTypes && def.damageTypes[type] !== undefined ? +def.damageTypes[type] : 1;
  amount *= k;
  if (!(amount > 0)) return 0;
  if (!(st.maxHp > 0)) return amount;                      // no pool (self forms): only the type factors
  if (st.hp <= 0) return amount * def.bleed;              // pool already broken, ending this frame
  if (st.hp > amount) {
    st.hp -= amount;
    emit(who.game, 'morph:hit', { who, amount, type, hp: st.hp });
    return 0;
  }
  const over = amount - st.hp;
  st.hp = 0;
  st.pendingEnd = 'hp';
  emit(who.game, 'morph:hit', { who, amount: amount - over, type, hp: 0 });
  return over * def.bleed;
}

/** Per-frame form logic (from Player.update before movement). No allocations. */
export function update(who, dt) {
  const st = who && who.morph;
  if (!st || !st.def) return;
  const def = st.def, game = who.game;
  if (st.pendingEnd) { const r = st.pendingEnd; st.pendingEnd = null; end(who, r); return; }
  if (who.alive === false) { end(who, 'death'); return; }
  st.t += dt;
  if (def.upkeep > 0 && typeof who.spendMana === 'function' && !who.spendMana(def.upkeep * dt)) { end(who, 'mana'); return; }
  if (st.left !== Infinity) { st.left -= dt; if (st.left <= 0) { end(who, 'timeout'); return; } }
  if (st.body && st.body.alive === false) { end(who, 'body'); return; }
  // movement set: multiplies into the per-frame motion record (consumed by this same Player.update)
  const mo = who.motion;
  if (mo) {
    const M = def.motion, rs = Math.max(0.55, Math.sqrt(st.scale));
    mo.speedScale *= M.speedScale * rs;
    mo.jumpScale *= M.jumpScale * rs;
    mo.gravityScale = Math.min(mo.gravityScale, M.gravityScale);
    mo.airControl *= M.airControl;
    mo.maxFall = Math.min(mo.maxFall, M.maxFall);
    mo.airJumps = Math.max(mo.airJumps, M.airJumps);
    // a big body falls further before it hurts; noFallDamage removes it
    if (M.noFallDamage || st.scale >= 1.8) mo.noFallDamage = true;
  }
  if (who.isLocal && game.rig) {
    if (revertGesture(who, st, game.rig, dt)) { end(who, 'revert'); return; }
    if (def.attackKeys.length && !game.rig.inputBlocked && !game.ui?.isMenuOpen?.()) dispatchAttacks(who, st, game.rig, dt);
    latchButtons(st, game.rig);
  }
  if (st.body) glueBody(who, st, game);
  if (def.tick) { try { def.tick(st, who, dt); } catch (e) { game.reportError?.(`morph ${def.id}.tick`, e); } }
}

/** Revert: both hands at the face for REVERT_HOLD s (tracked hands) / desktop R. Hands must leave the face once first. */
function revertGesture(who, st, rig, dt) {
  if (!rig.isXR) {
    const keys = rig.flat && rig.flat.keys, down = !!(keys && keys.has && keys.has('KeyR'));
    const fresh = down && !st.keyWas;
    st.keyWas = down;
    return fresh && !rig.inputBlocked;
  }
  const L = rig.hands.left, R = rig.hands.right, h = rig.head;
  if (!L || !R || L.connected === false || R.connected === false) { st.revertHold = 0; return false; }
  const r = REVERT_RADIUS * Math.max(0.5, st.scale);
  const dl = Math.hypot(L.pos.x - h.x, L.pos.y - h.y, L.pos.z - h.z), dr = Math.hypot(R.pos.x - h.x, R.pos.y - h.y, R.pos.z - h.z);
  const near = dl < r && dr < r;
  if (!near) { st.revertArmed = true; st.revertHold = 0; return false; }
  if (!st.revertArmed) return false;
  st.revertHold += dt;
  const k = st.revertHold / REVERT_HOLD;
  if (k < 1) { L.haptic?.(0.15 + 0.4 * k, 20); R.haptic?.(0.15 + 0.4 * k, 20); return false; }
  L.haptic?.(0.9, 80); R.haptic?.(0.9, 80);
  st.revertHold = 0;
  return true;
}

function dispatchAttacks(who, st, rig, dt) {
  const def = st.def, now = who.game.time ? who.game.time.now : 0;
  for (let i = 0; i < def.attackKeys.length; i++) {
    const key = def.attackKeys[i], a = def.attacks[key], side = a.hand, hand = rig.hands[side];
    if (!hand || hand.connected === false || (who.handDisabled && who.handDisabled[side] > 0)) continue;
    if ((st.cd[key] || 0) > now) continue;
    const tp = hand.buttons.trigger.pressed, tw = st.trigWas[side], gp = hand.buttons.grip.pressed, gw = st.gripWas[side];
    let fire = false;
    switch (a.on) {
      case 'trigger': fire = tp && !tw; break;
      case 'hold': fire = tp; break;
      case 'release': fire = !tp && tw; break;
      case 'grip': fire = gp && !gw; break;
      case 'swing': fire = tp && hand.speed > a.speed * Math.max(0.6, Math.sqrt(st.scale)); break;
      case 'punch': {
        const v = hand.vel, d = hand.aimDir;
        fire = (v.x * d.x + v.y * d.y + v.z * d.z) > a.speed * Math.max(0.6, Math.sqrt(st.scale)) && (tp || gp);
        break;
      }
      default: break;
    }
    if (!fire) continue;
    if (a.cd > 0) st.cd[key] = now + a.cd;
    try { a.fn(st, who, hand, dt); } catch (e) { who.game.reportError?.(`morph ${def.id}.${key}`, e); }
  }
}

function latchButtons(st, rig) {
  for (let s = 0; s < 2; s++) {
    const side = SIDES[s], h = rig.hands[side];
    if (!h || !h.buttons) continue;
    st.trigWas[side] = !!h.buttons.trigger.pressed; st.gripWas[side] = !!h.buttons.grip.pressed;
  }
}

function glueBody(who, st, game) {
  const b = st.body, p = who.position;
  try {
    if (typeof b.setMorphPose === 'function') b.setMorphPose(p, game.rig && who.isLocal ? game.rig.headYaw : (who.yaw || 0), who);
    else {
      if (b.position && typeof b.position.set === 'function') b.position.set(p.x, p.y, p.z);
      b.yaw = game.rig && who.isLocal ? game.rig.headYaw : (who.yaw || 0);
    }
  } catch (e) { game.reportError?.('morph glue', e); }
}

// ------------------------------------------------------------------ others: curse / scale / petrify
// Timed records per game (a handful at most): { kind, target, owner, t, data... }
const _timed = new WeakMap();
function timedList(game) { let l = _timed.get(game); if (!l) { l = []; _timed.set(game, l); } return l; }
function clearTimed(game) {
  const l = _timed.get(game); if (!l) return;
  for (let i = l.length - 1; i >= 0; i--) finishTimed(game, l[i], 'clear');
  l.length = 0;
}

function isPlayer(game, t) { return !!t && (t === game.player || t.kind === 'player'); }

/**
 * Turn an actor into a harmless critter for t seconds (critter form `formId`, kind 'critter'). The original is
 * frozen and hidden; damage to the critter passes x1.5 to it; when the critter dies or the time ends the original
 * reappears where the critter stands. On the local player it begins the form on itself. -> true | false
 */
export function curse(target, formId, t, owner = null) {
  const game = target && target.game;
  if (!game || target.alive === false) return false;
  const def = FORMS.get(formId);
  if (!def || !def.body) return false;
  if (isPlayer(game, target)) return target === game.player ? !!begin(target, formId, { duration: t }) : false;
  if (target.cursedBy || target.morphHost) return false;
  const list = timedList(game);
  if (list.length >= 12) return false;
  let critter = null;
  try { critter = game.actors?.spawn?.(def.body.type, target.position, { team: 'neutral', life: t + 0.5, cursedOf: target, scale: def.body.scale || 1, instant: true }); } catch (e) { critter = null; }
  if (!critter) return false;
  target.aiPaused = true;
  if (typeof target.setHidden === 'function') target.setHidden(true); else target.hidden = true;
  target.cursedBy = owner || true;
  const orig = critter.damage;
  if (typeof orig === 'function') {
    critter.damage = function cursedDamage(d, type, src, pt, dir, quiet) {
      const r = orig.call(this, d, type, src, pt, dir, quiet);
      if (target.alive !== false && typeof target.damage === 'function' && d > 0) target.damage(d * 1.5, type, src, pt, dir, true);
      return r;
    };
  }
  list.push({ kind: 'curse', target, owner, t, critter });
  emit(game, 'morph:curse', { target, owner, formId, t });
  return true;
}

/**
 * Resize an actor (Actor.setScale, clamped 0.3-2.0) for t seconds, then restore. On the local player it begins a
 * plain scale form ('scale' self form registered below). -> true | false
 */
export function setScaleTimed(target, s, t, owner = null) {
  const game = target && target.game;
  if (!game || target.alive === false) return false;
  if (isPlayer(game, target)) {
    if (target !== game.player) return false;
    if (target.morph && target.morph.def) return false;
    return !!begin(target, '_scale', { scale: s, duration: t });
  }
  if (typeof target.setScale !== 'function') return false;
  const list = timedList(game);
  for (const r of list) if (r.kind === 'scale' && r.target === target) { r.t = Math.max(r.t, t); return true; }
  const prev = target.scale || 1;
  try { target.setScale(clamp(s, 0.3, 2)); } catch (e) { game.reportError?.('morph setScale', e); return false; }
  list.push({ kind: 'scale', target, owner, t, prev });
  return true;
}

/**
 * Add `rate` (0..1) of stone to a target. At 1 an actor is frozen (aiPaused) and takes cut 0 / blunt x2.5; stone
 * decays 0.25/s when not refreshed. Players are only locked 3 s, never shattered. Returns the stone level.
 */
export function petrify(target, rate, owner = null) {
  const game = target && target.game;
  if (!game || target.alive === false) return 0;
  const list = timedList(game);
  let r = null;
  for (const x of list) if (x.kind === 'stone' && x.target === target) { r = x; break; }
  if (!r) { if (list.length >= 24) return target.stone || 0; r = { kind: 'stone', target, owner, t: 0, fresh: 0, locked: false }; list.push(r); }
  r.fresh = 0.6;
  // actors (Actor.setStone / addStone, CONTRACTS 11.1) own the look, aiPaused and the stone damage table at level 1
  if (typeof target.addStone === 'function') target.addStone(rate, owner);
  else target.stone = clamp((target.stone || 0) + rate, 0, 1);
  if (target.stone >= 1 && !r.locked) {
    r.locked = true;
    if (isPlayer(game, target)) { r.t = 3; if (target.status) target.status.frozen = Math.max(target.status.frozen || 0, 3); }
    else { r.t = 6; if (typeof target.setStone !== 'function') target.aiPaused = true; }
  }
  return target.stone;
}

function finishTimed(game, r, why) {
  const tg = r.target;
  try {
    if (r.kind === 'curse') {
      const c = r.critter;
      if (c && c.position && tg.alive !== false) {
        if (typeof tg.teleport === 'function') tg.teleport(c.position);
        else if (tg.position && typeof tg.position.copy === 'function') tg.position.copy(c.position);
      }
      if (typeof tg.setHidden === 'function') tg.setHidden(false); else tg.hidden = false;
      tg.aiPaused = false; tg.cursedBy = null;
      if (tg.status && why !== 'clear') tg.status.dizzy = Math.max(tg.status.dizzy || 0, 1);
      if (c && c.alive !== false) { if (typeof c.expire === 'function') c.expire(); else c.alive = false; }
    } else if (r.kind === 'scale') {
      if (tg.alive !== false && typeof tg.setScale === 'function') tg.setScale(r.prev);
    } else if (r.kind === 'stone') {
      if (typeof tg.setStone === 'function') tg.setStone(0, r.owner);          // restores aiPaused as it was
      else { tg.stone = 0; if (!isPlayer(game, tg)) tg.aiPaused = false; }
    }
  } catch (e) { game.reportError?.(`morph ${r.kind} end`, e); }
}

/** Timed effects on others. Called once per frame (Player.update). */
export function tick(game, dt) {
  const l = _timed.get(game);
  if (!l || !l.length) return;
  for (let i = l.length - 1; i >= 0; i--) {
    const r = l[i], tg = r.target;
    let done = false;
    if (r.kind === 'stone' && !r.locked) {
      r.fresh -= dt;
      if (r.fresh <= 0) {
        const lv = Math.max(0, (tg.stone || 0) - 0.25 * dt);
        if (typeof tg.setStone === 'function') tg.setStone(lv, r.owner); else tg.stone = lv;
        done = lv <= 0;
      }
    } else {
      r.t -= dt;
      done = r.t <= 0 || (r.kind === 'curse' && r.critter && r.critter.alive === false);
    }
    if (tg.alive === false && r.kind !== 'curse') done = true;
    if (done) { finishTimed(game, r, 'done'); l.splice(i, 1); }
  }
}

/** Debug / tests: number of timed effects on others. */
export function timedCount(game) { const l = _timed.get(game); return l ? l.length : 0; }

// ------------------------------------------------------------------ two-bone IK (analytic, plain {x,y,z})
/**
 * Mid joint of a two-bone chain root -> mid -> tip with lengths l1, l2 reaching for target, bending toward pole
 * (a point). Writes outMid; returns reach (|target-root| / (l1+l2), clamped to 1 when out of reach).
 */
export function ik2(root, target, l1, l2, pole, outMid) {
  let dx = target.x - root.x, dy = target.y - root.y, dz = target.z - root.z;
  let d = Math.hypot(dx, dy, dz);
  const reach = d / (l1 + l2);
  if (d < 1e-6) { dx = 0; dy = -1; dz = 0; d = 1e-6; } else { dx /= d; dy /= d; dz /= d; }
  const dc = clamp(d, Math.abs(l1 - l2) + 1e-5, l1 + l2 - 1e-5);
  // distance along the root->target axis to the mid joint's foot, and the bend height
  const a = (l1 * l1 - l2 * l2 + dc * dc) / (2 * dc);
  const h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
  // bend direction: pole projected off the axis
  let px = pole.x - root.x, py = pole.y - root.y, pz = pole.z - root.z;
  const dot = px * dx + py * dy + pz * dz;
  px -= dx * dot; py -= dy * dot; pz -= dz * dot;
  let pl = Math.hypot(px, py, pz);
  if (pl < 1e-6) { // pole on the axis: any perpendicular
    if (Math.abs(dy) < 0.9) { px = -dz; py = 0; pz = dx; } else { px = 1; py = 0; pz = 0; }
    pl = Math.hypot(px, py, pz);
  }
  px /= pl; py /= pl; pz /= pl;
  outMid.x = root.x + dx * a + px * h; outMid.y = root.y + dy * a + py * h; outMid.z = root.z + dz * a + pz * h;
  return Math.min(1, reach);
}

// built-in plain scale form used by setScaleTimed on the local player (no body, keeps casting)
registerForm({ id: '_scale', kind: 'self', name: '縮尺', canCast: true, canGrip: true, hp: 0, duration: 10, view: { scale: 1, fade: 0.2, ease: 0.8 } });
