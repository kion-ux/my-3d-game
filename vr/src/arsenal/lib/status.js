// H3 — spell statuses on actors and players (slow root daze blind veil mark magnet charged withered muddy float stasis).
//
//   applyStatus(ctxOrGame, c, kind, seconds, amount = 1, owner = null) -> seconds actually applied (0 = refused)
//   hasStatus(c, kind) -> bool       statusLeft(c, kind) -> s       statusAmount(c, kind) -> amount (0 when inactive)
//   clearStatus(c, kind?)            (no kind = every spell status of c)
//   statusOwner(c, kind) -> who applied it (or null)
//   STATUS_KINDS, PVP_CAP, MAX_SECONDS, capStatus(c, kind, seconds, amount) (pure: the cap rules below)
//
// Storage: c.status[kind] = seconds left (0 = off; the same object as burn / frozen / shock / wet), amounts in
// c.statusK[kind] (created on first apply). Re-applying refreshes: max(left, seconds), max(amount).
// AUTHORITY (no checks needed in content): a status is applied only where the combatant is simulated:
//   actors that are puppets (another machine's copy) are skipped; the local player is affected on its own machine;
//   remote players get the status as INFORMATION only (c.status.veil etc. for visuals / aim rules), no effect.
// CAPS (players = the local player and remote players): root <= 1.2 s, daze <= 0.6 s, stasis <= 1.2 s, slow amount
//   <= 0.5 (speed never below 50 %). Every status <= 12 s. Actors with a finite def.stunMax (bosses): root / daze /
//   stasis <= stunMax (default 1 s) and, when def.stunImmune > 0, immune to those three for stunImmune s afterwards.
//   Actors with def.pvpCaps (the Rival mage, an AI duel opponent) get the player caps instead.
// EFFECTS (applied every frame by the spell runtime, nothing to do in content):
//   slow (amount 0..0.9)  actors: their time scale x (1 - amount) (walk, attacks, think rate; see timefx.js);
//                         players: motion speedScale x (1 - amount), jumpScale x (1 - 0.6 amount)
//   root                  actors: no steering (they still turn, attack and cast); players: speedScale 0, jumpScale 0
//   daze                  actors: stagger (AI paused) for the duration + the running attack is interrupted
//                         (actor.interrupt(), not for def.stunInAttack === false); players: both hands' running
//                         casts are cancelled once and casting is blocked while dazed
//   blind                 actors: see / target only within 3 m (current target dropped beyond); players: dark
//                         vignette (0.8)
//   veil                  hostile actors cannot target the veiled combatant beyond 4 m (current target dropped)
//   mark (amount = extra damage taken, default 0.1)   +amount x every damage the marked combatant takes
//   withered (amount = damage-dealt reduction, default 0.3)   hits dealt by it are refunded by amount
//   float (amount 0..1)   actors: rise at 1.5 x amount m/s up to 2.5 m above the ground, then hover; players: motion
//                         gravityScale <= -0.4 x amount
//   stasis                players: cannot move or cast (take damage normally); actors: use timefx.freeze()
//   magnet / charged / muddy   flags only (metalOf reads magnet; content reads the others)
// Events: game.events 'status:apply' { target, kind, seconds, amount, owner }, 'status:end' { target, kind, reason }
//   (reason 'expired' | 'cleared' | 'death' | 'respawn' | 'mode' | 'world').
// Cleanup: death (kill event), player respawn, mode start / end, world reset, spells.clear: all statuses end.
import { rt, rtIf } from './spellrt.js';
import { touchTime } from './timefx.js';

export const STATUS_KINDS = Object.freeze(['slow', 'root', 'daze', 'blind', 'veil', 'mark', 'magnet', 'charged', 'withered', 'muddy', 'float', 'stasis']);
export const PVP_CAP = Object.freeze({ root: 1.2, daze: 0.6, stasis: 1.2, slow: 0.5 });   // slow: max AMOUNT, others: seconds
export const MAX_SECONDS = 12;
const DEFAULT_AMOUNT = { slow: 0.5, mark: 0.1, withered: 0.3, float: 1 };
const CC = { root: 1, daze: 1, stasis: 1 };
const NK = STATUS_KINDS.length;

export const isPlayerLike = (c) => !!c && (c.kind === 'player' || c.kind === 'remote');

/**
 * Pure cap rules. Returns [seconds, amount] in out (array of 2) or null when refused.
 *  now: game time (for boss immunity), c: target (kind, def, _ccImmune).
 */
export function capStatus(c, kind, seconds, amount, now = 0, out = [0, 0]) {
  if (!(seconds > 0)) return null;
  let s = Math.min(seconds, MAX_SECONDS), a = amount;
  if (kind === 'slow') a = Math.max(0, Math.min(0.9, a));
  if (isPlayerLike(c) || c?.def?.pvpCaps) {   // def.pvpCaps: AI duel opponents (Rival) get the player caps
    if (kind === 'slow') a = Math.min(a, PVP_CAP.slow);
    else if (PVP_CAP[kind] !== undefined) s = Math.min(s, PVP_CAP[kind]);
  } else if (CC[kind] && c && c.def && Number.isFinite(c.def.stunMax)) {
    if ((c._ccImmune ?? -1) > now) return null;
    s = Math.min(s, c.def.stasisMax ?? Math.max(0.3, Math.min(1, c.def.stunMax)));
  }
  out[0] = s; out[1] = a;
  return out;
}

// ------------------------------------------------------------------------------------------------ system
class StatusSystem {
  constructor(game) {
    this.name = 'status';
    this.game = game;
    this.list = [];                 // combatants with at least one spell status
    this._guard = false;
    const ev = game.events;
    if (ev && typeof ev.on === 'function') ev.on('damage', (e) => this._onDamage(e));
  }
  active() { return this.list.length > 0; }

  _onDamage(e) {
    if (this._guard || !e || !this.list.length) return;
    const t = e.target, src = e.source, amt = e.amount;
    if (!(amt > 0)) return;
    this._guard = true;
    try {
      // mark: the marked target takes +amount (quiet extra hit, same type and source)
      if (t && t.status && t.status.mark > 0 && t.alive && t.kind !== 'remote' && !t.puppet) {
        const k = t.statusK?.mark ?? DEFAULT_AMOUNT.mark;
        if (k > 0) t.damage(amt * k, e.type, src, null, null, true);
      }
      // withered attacker: refund part of what it dealt
      if (src && src.status && src.status.withered > 0 && t && t.alive && typeof t.heal === 'function' && t.kind !== 'remote' && !t.puppet) {
        const k = src.statusK?.withered ?? DEFAULT_AMOUNT.withered;
        if (k > 0) t.heal(amt * Math.min(1, k));
      }
    } finally { this._guard = false; }
  }

  enlist(c) { if (!c._stIn) { c._stIn = true; this.list.push(c); } }

  update(dt) {
    const g = this.game, list = this.list, pl = g.player;
    for (let i = list.length - 1; i >= 0; i--) {
      const c = list[i], st = c.status;
      let any = false;
      for (let k = 0; k < NK; k++) {
        const kind = STATUS_KINDS[k];
        const v = st[kind];
        if (!(v > 0)) continue;
        const left = v - dt;
        if (left <= 0) { st[kind] = 0; this._ended(c, kind, 'expired'); continue; }
        st[kind] = left; any = true;
      }
      if (!any || c.alive === false) {
        if (c.alive === false) this._clearAll(c, 'death');
        c._stIn = false; list[i] = list[list.length - 1]; list.pop();
        continue;
      }
      if (c === pl) this._playerFrame(c, st);
      else if (c.kind === 'actor' && st.float > 0) this._actorFloat(c, st);
    }
  }

  _playerFrame(p, st) {
    const m = p.motion;
    if (!m) return;
    if (st.root > 0 || st.stasis > 0) { m.speedScale = 0; m.jumpScale = 0; }
    else if (st.slow > 0) { const a = p.statusK?.slow ?? DEFAULT_AMOUNT.slow; m.speedScale *= 1 - a; m.jumpScale *= 1 - 0.6 * a; }
    if (st.float > 0) { const a = p.statusK?.float ?? 1; m.gravityScale = Math.min(m.gravityScale ?? 1, -0.4 * a); }
    if (st.blind > 0 && typeof p.vignette === 'number') p.vignette = Math.max(p.vignette, 0.8);
  }

  _actorFloat(a, st) {
    const k = a.statusK?.float ?? 1, t = this.game.terrain;
    if (a.def?.flying || a._mounted) return;
    const ground = t ? t.heightAt(a.position.x, a.position.z) : a.position.y;
    const h = a.position.y - ground;
    a.extVel.y = h < 2.5 ? 1.5 * k : 0.25;
    a.grounded = false;
  }

  _ended(c, kind, reason) {
    if (CC[kind] && c.kind === 'actor' && c.def && Number.isFinite(c.def.stunMax) && c.def.stunImmune > 0) c._ccImmune = (this.game.time?.now ?? 0) + c.def.stunImmune;
    if (kind === 'slow' && c.kind === 'actor') touchTime(this.game, c);
    if (c.statusBy) c.statusBy[kind] = null;
    this.game.events?.emit?.('status:end', { target: c, kind, reason });
  }

  _clearAll(c, reason) {
    const st = c.status;
    if (!st) return;
    for (let k = 0; k < NK; k++) { const kind = STATUS_KINDS[k]; if (st[kind] > 0) { st[kind] = 0; this._ended(c, kind, reason); } }
  }

  clear(reason) {
    for (const c of this.list) { this._clearAll(c, reason); c._stIn = false; }
    this.list.length = 0;
  }
  forget(c, reason) {
    if (!c || !c._stIn) return;
    this._clearAll(c, reason);
    const i = this.list.indexOf(c); if (i >= 0) { this.list[i] = this.list[this.list.length - 1]; this.list.pop(); }
    c._stIn = false;
  }
}

function sysOf(game) {
  const r = rt(game);
  return r.get('status') || r.add('status', new StatusSystem(game));
}
const _cap = [0, 0];

export function applyStatus(ctxOrGame, c, kind, seconds, amount, owner = null) {
  const game = ctxOrGame?.game && ctxOrGame.game.events ? ctxOrGame.game : ctxOrGame;
  if (!game || !c || c.alive === false || !c.status) return 0;
  if (STATUS_KINDS.indexOf(kind) < 0) { game.reportError?.('applyStatus', new Error(`unknown status '${kind}'`)); return 0; }
  if (c.puppet) return 0;                                         // another machine simulates it
  if (c.petrified && kind !== 'mark') return 0;
  if (owner === null && ctxOrGame?.owner) owner = ctxOrGame.owner;
  const amt = amount ?? DEFAULT_AMOUNT[kind] ?? 1;
  const now = game.time?.now ?? 0;
  if (!capStatus(c, kind, seconds, amt, now, _cap)) return 0;
  const s = _cap[0], a = _cap[1];
  const sys = sysOf(game);
  const st = c.status;
  const was = st[kind] > 0;
  st[kind] = Math.max(st[kind] || 0, s);
  const K = c.statusK || (c.statusK = {});
  K[kind] = was ? Math.max(K[kind] ?? 0, a) : a;
  (c.statusBy || (c.statusBy = {}))[kind] = owner;
  sys.enlist(c);
  rt(game).ensure();
  if (c.kind !== 'remote') onApply(game, c, kind, s);
  game.events?.emit?.('status:apply', { target: c, kind, seconds: s, amount: K[kind], owner });
  return s;
}

/** One-shot effects at apply time. */
function onApply(game, c, kind, s) {
  if (c.kind === 'actor') {
    if (kind === 'slow') touchTime(game, c);
    else if (kind === 'daze') {
      c.stagger = Math.max(c.stagger || 0, s);
      if (c.def?.stunInAttack !== false && typeof c.interrupt === 'function') c.interrupt();
    } else if (kind === 'blind' || kind === 'root') {
      if (kind === 'blind' && c.target && c.target.position && c.position.distanceTo(c.target.position) > 3) { c.target = null; c.targetDist = Infinity; }
    }
  } else if (c === game.player && (kind === 'daze' || kind === 'stasis')) {
    for (const k of game.spells?.casters || []) if (k.owner === c) k.cancelAll?.();
  }
  if (kind === 'veil') {
    // hostile actors drop a veiled target they hold from beyond 4 m
    const list = game.actors?.list;
    if (list) for (const a of list) if (a.target === c && a.position.distanceTo(c.position) > 4) { a.target = null; a.targetDist = Infinity; }
  }
}

export function hasStatus(c, kind) { return !!c && !!c.status && c.status[kind] > 0; }
export function statusLeft(c, kind) { return c && c.status && c.status[kind] > 0 ? c.status[kind] : 0; }
export function statusAmount(c, kind) { return hasStatus(c, kind) ? (c.statusK?.[kind] ?? DEFAULT_AMOUNT[kind] ?? 1) : 0; }
export function statusOwner(c, kind) { return hasStatus(c, kind) ? (c.statusBy?.[kind] ?? null) : null; }

export function clearStatus(c, kind = null, reason = 'cleared') {
  if (!c || !c.status) return;
  const game = c.game || null;
  const r = game ? rtIf(game) : null;
  const sys = r?.get('status');
  if (kind) {
    if (c.status[kind] > 0) { c.status[kind] = 0; if (sys) sys._ended(c, kind, reason); }
  } else if (sys) sys._clearAll(c, reason);
  else for (const k of STATUS_KINDS) if (c.status[k] > 0) c.status[k] = 0;
}

/** Number of combatants with an active spell status (tests / perf HUD). */
export function statusCount(game) { const s = rtIf(game)?.get('status'); return s ? s.list.length : 0; }
