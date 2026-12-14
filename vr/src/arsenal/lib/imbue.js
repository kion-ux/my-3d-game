// Imbue (design weapons.md W9): one tiny element charge per hand, ctx.state.imbue = { el, n, t, max, src }, read by
// melee / gun / bow / thrown content when it hits. Sources: projectiles.absorb (a blade flat / palm / shield face
// catching a spell), the other hand's spell touching the weapon (pays that spell's cost once), an absorbing ward
// (channel shields), or the entry itself (flint sparks, glacier frost).
//
//   import { imbue } from '../lib/index.js';          (namespace)  or  import * as imbue from '../lib/imbue.js'
//   imbue.set(ctx, el, n, { life 30, src, sync true })   charge this hand: element + uses (replaces another element)
//   imbue.give(ctxOther, el, n)                          charge another hand's ctx (shield -> sword transfer)
//   imbue.other(ctx) -> the other hand's HandCtx (or null)
//   imbue.get(ctx) -> state | null                       imbue.el(ctx) -> element | null      imbue.clear(ctx)
//   imbue.spend(ctx, n = 1) -> uses left                  one swing / shot / throw used
//   imbue.hit(ctx, target, point, dir, { bonus 4, k 1 }) -> damage multiplier (1, or 1.6 for light / arcane): applies
//        the rider of the element to one hit (authority-aware; does NOT spend a use): fire burn 3 s + heat, frost frozen
//        1.5 s, storm arc to 2 more targets (6), wind shove 6 m/s, void pull 4 m/s toward the wielder, water wet 4 s,
//        earth shove 3 + dust, nature root 0.8 s, rift +4 cut, light / arcane x1.6; plus `bonus` element damage.
//   imbue.piece(ctx, piece, point) -> element rider on a piece (fire heats, frost freezes)
//   imbue.absorbNear(ctx, a, b, r, flatN = null, { minDot 0.7, dt 1/60, elemental true }) -> info | null
//        a projectile (not the wielder's own) inside r of the segment a-b this frame (swept by its velocity) and, with
//        flatN, hitting the flat (|dot(flatN, dir)| >= minDot) is consumed (projectiles.absorb): returns its info
//        ({ el, def, power, damage, color, pos }, reused) or null. Does not imbue by itself.
//   imbue.touchSpell(ctx, a, b, r = 0.12, { n 3, els }) -> element | null   the other hand's equipped SPELL within r
//        of segment a-b: pays that spell's cost + cooldown once (otherCtx.commit()), imbues ctx, returns the element.
//   imbue.wardAbsorb(ward, accept(p) -> bool, onAbsorb(p, info, point))   make a ward (shield()'s ctx.state.ward or any
//        spells ward) absorb instead of block (Projectiles ward branch)
//   imbue.color(el) -> THREE.Color (shared, do not mutate)   imbue.elementOf(def) -> element of a spell def | null
//   imbue.fx(ctx, a, b)   per-frame glow motes along the imbued segment (call from update while charged)
//   imbue.sync(ctx) / imbue.onExecute(ctx, pl) -> bool   remote peers see an imbue as a burst ({im, n} cast extra)
// Online: the charge itself is local state of the wielder (hits are authoritative there); imbue.set broadcasts
// {im: el, n} through ctx.cast so peers show the element burst (design 4: cast extras, no snapshot key).
import * as THREE from 'three';
import { kit, ready, burst, shove, hurt, glow } from './core.js';
import { flexBindGame } from './flex.js';

export const ELEMENTS = Object.freeze({
  fire: { color: '#ff6a1e', type: 'fire' }, frost: { color: '#9fe8ff', type: 'cold' }, storm: { color: '#c8b8ff', type: 'shock' },
  wind: { color: '#d8fff0', type: 'impact' }, void: { color: '#8a5bff', type: 'magic' }, light: { color: '#fff2b0', type: 'magic' },
  earth: { color: '#c09060', type: 'impact' }, water: { color: '#5ab0ff', type: 'impact' }, nature: { color: '#7ad860', type: 'magic' },
  arcane: { color: '#d070ff', type: 'magic' }, rift: { color: '#ff5a8a', type: 'cut' },
});
const COLORS = {};
for (const k of Object.keys(ELEMENTS)) COLORS[k] = new THREE.Color(ELEMENTS[k].color);
const WHITE = new THREE.Color(1, 1, 1);
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3(), _v = new THREE.Vector3();
const SYNC = { im: '', n: 0 };

export function color(el) { return COLORS[el] || WHITE; }
/** Element of a spell def (its catalogue category) or null. */
export function elementOf(def) { return def && def.kind === 'spell' && ELEMENTS[def.category] ? def.category : null; }

export function get(ctx) {
  const s = ctx.state && ctx.state.imbue;
  if (!s || !s.el || s.n <= 0) return null;
  if (ctx.game?.time && ctx.game.time.now - s.t > s.life) { ctx.state.imbue = null; return null; }
  return s;
}
export function el(ctx) { const s = get(ctx); return s ? s.el : null; }
export function clear(ctx) { if (ctx.state) ctx.state.imbue = null; }

export function set(ctx, element, n = 3, o = {}) {
  if (!ELEMENTS[element] || !ctx.state) return null;
  flexBindGame(ctx.game);
  const s = ctx.state.imbue || (ctx.state.imbue = { el: null, n: 0, t: 0, max: 0, life: 30, src: '' });
  s.el = element; s.n = n; s.max = n; s.t = ctx.game.time.now; s.life = o.life ?? 30; s.src = o.src || '';
  ctx.state.charge = 1;
  const h = ctx.hand;
  if (h) { burst(ctx.game, 'swirl', h.pos, 0.35, null, color(element)); ctx.haptic?.(0.5, 40); }
  ctx.sound?.('magic_generic', h ? h.pos : null, { volume: 0.5, pitch: 1.3 });
  if (o.sync !== false) sync(ctx);
  return s;
}
/** The other hand's HandCtx of the same caster (null for replays / fusion). */
export function other(ctx) {
  const c = ctx.caster && ctx.caster.ctx;
  if (!c || (ctx.side !== 'left' && ctx.side !== 'right')) return null;
  return c[ctx.side === 'left' ? 'right' : 'left'] || null;
}
export function give(ctxOther, element, n = 5, o = {}) { return ctxOther ? set(ctxOther, element, n, { src: 'give', ...o }) : null; }
export function spend(ctx, n = 1) {
  const s = get(ctx); if (!s) return 0;
  s.n = Math.max(0, s.n - n);
  ctx.state.charge = s.max ? s.n / s.max : 0;
  if (s.n <= 0) ctx.state.imbue = null;
  return s.n;
}

/** Element rider on one hit. Returns the damage multiplier. */
export function hit(ctx, target, point, dir, o = {}) {
  const s = get(ctx); if (!s || !target) return 1;
  const g = ctx.game, e = s.el, k = o.k ?? 1, auth = ctx.authority !== false || target === g.player;
  const bonus = (o.bonus ?? 4) * k;
  if (dir) _d.copy(dir); else _d.set(0, 0, -1);
  if (_d.lengthSq() < 1e-8) _d.set(0, 0, -1); else _d.normalize();
  const P = point || target.position;
  if (bonus > 0) hurt(ctx, target, bonus, ELEMENTS[e].type, P, _d);
  const stt = target.status;
  let mul = 1;
  switch (e) {
    case 'fire': if (auth && stt) { stt.frozen = 0; stt.burn = Math.max(stt.burn || 0, 3 * k); stt.burnSource = ctx.owner; } g.worldFX?.heat?.(P, 0.6, 0.6, ctx.owner); break;
    case 'frost': if (auth && stt) { stt.burn = 0; stt.frozen = Math.max(stt.frozen || 0, 1.5 * k); } break;
    case 'storm': kit.chain(ctx, target, 2, 6, 6 * k, color(e), 0.03, 'shock'); break;
    case 'wind': shove(ctx, target, _d, 6 * k, 0.3); break;
    case 'void': if (ctx.owner?.position) { _v.subVectors(ctx.owner.position, target.position).setY(0); if (_v.lengthSq() > 1e-4) shove(ctx, target, _v.normalize(), 4 * k, 0.1); } break;
    case 'water': if (auth && stt) stt.wet = Math.max(stt.wet || 0, 4); shove(ctx, target, _d, 2 * k, 0.1); break;
    case 'earth': shove(ctx, target, _d, 3 * k, 0.2); burst(g, 'dustPuff', P, 0.4, _d); break;
    case 'nature': if (auth && stt) stt.root = Math.max(stt.root || 0, Math.min(1.2, 0.8 * k)); break;
    case 'rift': hurt(ctx, target, 4 * k, 'cut', P, _d); break;
    case 'light': case 'arcane': mul = 1.6; break;
    default: break;
  }
  burst(g, e === 'fire' ? 'fireHit' : e === 'frost' ? 'iceHit' : e === 'storm' ? 'shockHit' : 'magicSparkle', P, 0.4, _d, color(e));
  return mul;
}
/** Element rider on a piece the weapon struck / cut. */
export function piece(ctx, pc, point) {
  const s = get(ctx); if (!s || !pc) return;
  const g = ctx.game;
  if (s.el === 'fire') g.worldFX?.heat?.(point || pc.position, 0.8, 1.5, ctx.owner);
  else if (s.el === 'frost') g.worldFX?.cold?.(point || pc.position, 0.8, 1.5, ctx.owner);
  else if (s.el === 'storm') g.worldFX?.shock?.(point || pc.position, 0.8, 0, ctx.owner, { pieces: false, ignite: false });
}

const ABSORB = { minDot: 0.7, dt: 1 / 60, elemental: true };
/** Consume a projectile crossing segment a-b (see the header). */
export function absorbNear(ctx, a, b, r, flatN = null, o = ABSORB) {
  const g = ctx.game, pr = g.projectiles;
  if (!pr || !pr.list || !pr.absorb) return null;
  const minDot = o.minDot ?? 0.7, dt = o.dt ?? 1 / 60, elemental = o.elemental !== false;
  for (let i = pr.list.length - 1; i >= 0; i--) {
    const p = pr.list[i];
    if (!p || !p.alive || p.parked || p.stuck || p.owner === ctx.owner) continue;
    const sp = p.vel.length();
    _p.copy(p.pos).addScaledVector(p.vel, dt);                  // swept this frame
    const d = kit.segSegDist(a, b, p.pos, _p);
    if (d > r + (p.radius || 0.1)) continue;
    if (flatN && sp > 1e-3 && Math.abs(flatN.dot(_v.copy(p.vel).divideScalar(sp))) < minDot) continue;
    if (elemental && !probeElement(p)) continue;
    return pr.absorb(p, ctx.owner);
  }
  return null;
}
// cheap mirror of Projectiles.absorb's element rule (null = plain arrows / bolts / rocks)
function probeElement(p) {
  if (p.data && typeof p.data.el === 'string') return true;
  const ex = p.explode, st = p.status, dt = p.dmgType;
  return dt === 'fire' || dt === 'cold' || dt === 'shock' || (dt === 'magic' && p.emissive > 0) || p.heat > 0 || !!p.well
    || (ex && (ex.fire > 0 || ex.cold > 0 || ex.shock > 0)) || (st && (st.burn || st.frozen || st.shock || st.wet)) || p.type === 'voidCore';
}

/** The other hand's spell touching segment a-b imbues ctx (pays the spell). */
export function touchSpell(ctx, a, b, r = 0.12, o = {}) {
  const oc = other(ctx);
  if (!oc || !oc.def || !oc.hand) return null;
  const e = elementOf(oc.def);
  if (!e || (o.els && o.els.indexOf(e) < 0)) return null;
  if (kit.segSegDist(a, b, oc.hand.pos, oc.hand.pos) > r) return null;
  if (!ready(ctx, 'imbueTouch', 0.8)) return null;
  if (oc.caster && oc.caster.cooldowns && oc.caster.cooldowns[oc.side] > 0) return null;
  if (typeof oc.commit === 'function' && !oc.commit()) { oc.fizzle?.('mana'); return null; }
  set(ctx, e, o.n ?? 3, { src: 'touch' });
  return e;
}

/** Turn a ward into an absorber: accept(p) -> bool, onAbsorb(p, info, point). */
export function wardAbsorb(ward, accept, onAbsorb) {
  if (!ward) return ward;
  ward.absorbs = accept || ((p) => probeElement(p));
  ward.onAbsorb = onAbsorb || null;
  return ward;
}

/** Glow motes along an imbued blade / head (call each frame while charged). */
export function fx(ctx, a, b) {
  const s = get(ctx); if (!s) return;
  const g = ctx.game, c = color(s.el);
  const t = (g.time?.now ?? 0) * 3;
  for (let i = 0; i < 3; i++) {
    const u = (t * 0.37 + i / 3) % 1;
    _p.copy(a).lerp(b, u);
    glow(ctx, _p, 0.05 + 0.03 * Math.sin(t + i), c, 0.55, 0.4);
  }
}

export function sync(ctx) {
  const s = get(ctx);
  if (!s || !ctx.cast || ctx.inExecute || !ctx.hand) return;
  if (!ctx.local) return;
  SYNC.im = s.el; SYNC.n = s.n;
  ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, SYNC);
}
/** Call first in the def's execute / onExecute: true when the payload was an imbue announcement (handled). */
export function onExecute(ctx, pl) {
  const ex = pl && pl.extra;
  if (!ex || typeof ex.im !== 'string') return false;
  if (!ctx.local) {
    if (ELEMENTS[ex.im]) burst(ctx.game, 'swirl', pl.origin, 0.35, null, color(ex.im));
    const s = ctx.state.imbue || (ctx.state.imbue = { el: null, n: 0, t: 0, max: 0, life: 30, src: 'remote' });
    s.el = ELEMENTS[ex.im] ? ex.im : null; s.n = ex.n | 0; s.max = s.n; s.t = ctx.game.time.now;
  }
  return true;
}
