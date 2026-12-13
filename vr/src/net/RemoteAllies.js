// Replication of summoned creatures in online play (docs/CONTRACTS.md §13).
//
// Actors are simulated only by the game of the player who summoned them. That owner sends 'as' (ally states: position,
// facing, hp, flags, one animation scalar per creature) at ALLY_HZ; every other peer shows a PUPPET of the same actor
// class (actors.spawn(type, pos, { puppet: true, team: <owner peer id>, summoner: <RemotePlayer> })): no AI, no
// attacks of its own, it follows the stream and animates from its motion + the flags (Actor._updatePuppet /
// applyNet). Damage:
//   - a summon that bites a remote player is ordinary damage on the owner's game → the existing 'd' path;
//   - damage a peer deals to a puppet is NOT applied there (the puppet only flinches): the raw amount goes back to
//     the owner as 'ad' and the real actor takes it there, credited to the attacker;
//   - when an entry disappears from the owner's list the puppet crumbles (killed when its last hp was ~0).
// Everything here is bounded: MAX_ALLIES per player, per-attacker damage budget, no allocations per frame.
import { MAX_ALLIES, ALLY_FLAG, MAX_DMG_MSG, DMG_PER_SEC, allyTypeOf, allyWire } from './protocol.js';

export const ALLY_HZ = 10;
const r2 = (x) => Math.round(x * 100) / 100;
const r3 = (x) => Math.round(x * 1000) / 1000;

export class RemoteAllies {
  constructor(net) {
    this.net = net; this.game = net.game;
    this._acc = 0; this._n = 0; this._sentAny = false;
    this._rows = [];                 // pooled row arrays [u, type, x, y, z, yaw, hp, flags, anim]
    this._msg = { t: 'as', n: 0, l: [] };
    this._uid = new WeakMap();       // local actor -> uid
    this._next = 1;
    this._mine = new Map();          // uid -> local actor (rebuilt every send)
    this.puppets = new Map();        // owner id -> Map(uid -> actor)
    this._seen = new Set();
    this._out = new Map();           // puppet actor -> { amount, type }
    this._budget = new Map();        // attacker id -> { t, sum }
    this.sent = 0; this.applied = 0;
  }

  /** Puppets currently shown (all owners). */
  get count() { let n = 0; for (const m of this.puppets.values()) n += m.size; return n; }

  // ------------------------------------------------------------------ owner side
  /** Is this actor one of the local player's replicated summons? */
  _isMine(a) {
    if (!a || !a.alive || a.puppet || a.isProp || a.mounted) return false;
    if (a.summoner !== this.game.player) return false;
    return allyWire(a.type) !== null;       // builtin (ALLY_TYPES) or registered at runtime (registerAllyType)
  }

  _send() {
    const list = this.game.actors?.list, msg = this._msg, rows = this._rows;
    msg.l.length = 0; this._mine.clear();
    if (Array.isArray(list)) {
      for (let i = 0; i < list.length && msg.l.length < MAX_ALLIES; i++) {
        const a = list[i];
        if (!this._isMine(a)) continue;
        let u = this._uid.get(a);
        if (!u) { u = this._next; this._next = this._next >= 65535 ? 1 : this._next + 1; this._uid.set(a, u); }
        const k = msg.l.length;
        const row = rows[k] || (rows[k] = new Array(9));
        const p = a.position;
        row[0] = u; row[1] = allyWire(a.type);              // table index, or the string id of a registered type
        row[2] = r2(p.x); row[3] = r2(p.y); row[4] = r2(p.z);
        row[5] = r3(Math.atan2(Math.sin(a.yaw), Math.cos(a.yaw)));
        row[6] = r3(Math.max(0, Math.min(1, a.hp / (a.maxHp || 1))));
        row[7] = (typeof a.netFlags === 'function' ? a.netFlags() : 0) & 255;
        row[8] = r2(Math.max(0, Math.min(1, +a.netAnim || 0)));
        msg.l.push(row);
        this._mine.set(u, a);
      }
    }
    if (!msg.l.length && !this._sentAny) return;      // nothing to say (an empty list is sent once: "all gone")
    this._sentAny = msg.l.length > 0;
    msg.n = ++this._n;
    delete msg.id;                                    // _broadcast stamps the host id; guests are stamped by the host
    this.net._broadcast(msg);
    this.sent++;
  }

  /** 'ad' from a peer: its attack on the puppet of one of OUR summons. */
  onDamageMsg(m) {
    const a = this._mine.get(m.u), from = this.net.remoteById(m.from);
    if (!a || !a.alive || !from || !(m.a > 0)) return;
    // per-attacker budget (same ceiling as player damage)
    const t = this.net._clock;
    let b = this._budget.get(m.from);
    if (!b) { b = { t, sum: 0 }; this._budget.set(m.from, b); }
    if (t - b.t >= 1) { b.t = t; b.sum = 0; }
    const amount = Math.min(m.a, MAX_DMG_MSG, DMG_PER_SEC - b.sum);
    if (!(amount > 0)) return;
    b.sum += amount;
    a.damage(amount, m.ty, from, null, null);
  }

  // ------------------------------------------------------------------ peer side
  /** 'as' from another player. */
  apply(m) {
    const owner = this.net.remoteById(m.id), actors = this.game.actors;
    if (!owner || !actors || typeof actors.spawn !== 'function') return;
    let map = this.puppets.get(m.id);
    if (!map) { if (!m.l.length) return; map = new Map(); this.puppets.set(m.id, map); }
    const seen = this._seen; seen.clear();
    for (let i = 0; i < m.l.length; i++) {
      const e = m.l[i], u = e[0], type = allyTypeOf(e[1]);
      if (e.length > 9 || !type) continue;                // host-owned enemy row (kind column) / a type this build does not know
      seen.add(u);
      let a = map.get(u);
      if (a && (!a.alive || a.type !== type)) { if (a.alive) a.netGone(false); map.delete(u); a = null; }
      if (!a) {
        if (!(e[6] > 0)) continue;
        _pos.x = e[2]; _pos.y = e[3]; _pos.z = e[4];
        a = actors.spawn(type, _pos, { puppet: true, team: owner.team, summoner: owner, yaw: e[5] });
        if (!a) continue;
        a.netOwner = m.id; a.netUid = u;
        map.set(u, a);
      }
      a.applyNet(e[2], e[3], e[4], e[5], e[6], e[7], e[8]);
      this.applied++;
    }
    for (const [u, a] of map) {
      if (seen.has(u)) continue;
      if (a.alive) a.netGone(a.hp <= a.maxHp * 0.12 || (a.netF & ALLY_FLAG.DEAD) !== 0);
      map.delete(u);
    }
    if (!map.size) this.puppets.delete(m.id);
  }

  /** Actor.damage of a puppet: remember what the LOCAL player (or its summons / thrown things) dealt. */
  onPuppetDamage(a, amount, type, source) {
    const net = this.net;
    if (!net.inSession || !a || !a.netOwner || !(amount > 0)) return;
    if (net._creditOf(source) !== this.game.player) return;
    let o = this._out.get(a);
    if (!o) { o = { amount: 0, type }; this._out.set(a, o); }
    o.amount += amount; o.type = type;
  }

  _flushDamage() {
    if (!this._out.size) return;
    const net = this.net;
    for (const [a, o] of this._out) {
      if (!(o.amount > 0) || !a.netOwner) continue;
      const msg = { t: 'ad', to: a.netOwner, u: a.netUid, a: r3(Math.min(o.amount, MAX_DMG_MSG)), ty: o.type };
      if (net.isHost) { msg.from = net.id; net._send(a.netOwner, msg); } else net._broadcast(msg);
    }
    this._out.clear();
  }

  // ------------------------------------------------------------------ lifetime
  update(dt) {
    this._acc += dt;
    if (this._acc < 1 / ALLY_HZ) return;
    this._acc = Math.min(this._acc - 1 / ALLY_HZ, 1 / ALLY_HZ);
    this._flushDamage();
    if (this.net.isHost ? this.net.players.length > 1 : true) this._send();
  }

  /** A player left: its summons crumble here. */
  forget(id) {
    const map = this.puppets.get(id);
    if (map) { for (const a of map.values()) if (a.alive) a.netGone(false); this.puppets.delete(id); }
    this._budget.delete(id);
  }

  /** Session over / mode change (the actor list itself is cleared by the mode transition). */
  clear(crumble = false) {
    if (crumble) for (const map of this.puppets.values()) for (const a of map.values()) if (a.alive) a.netGone(false);
    this.puppets.clear(); this._out.clear(); this._budget.clear(); this._mine.clear();
    this._sentAny = false; this._acc = 0;
  }
}

const _pos = { x: 0, y: 0, z: 0 };
