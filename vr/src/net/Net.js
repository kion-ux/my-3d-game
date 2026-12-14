// MAGIA FRACTA — online PvP netcode (game.net). Star topology: the host is the hub and relays everything.
//
// PUBLIC API (CONTRACTS §12 + additions)
//   state 'offline'|'hosting'|'joining'|'connected'|'error'   errorText   code / roomCode   id (my peer id)   isHost
//   players [{id, name, isHost, isLocal, kills, deaths, color}] (join order; host first)   remotes [RemotePlayer]
//   host() -> Promise<code>   join(code) -> Promise<code>   leave()   update(dt)
//   onLocalDamage(target, amount, type, owner)   broadcastCast(payload)   broadcastEdit(op, {pos, to, radius, value, field, flood})
//   additions: matchTime, match {active, ended, killsToWin, timeLimit, md, tm}, startMatch({killsToWin, timeLimit, md})
//   (host), rtt (ms), transportKind ('peer'|'loop'), stats(), remoteById(id)
//   protocol 3: extras / setExtra(key, value) (small per-player state in every snapshot, RemotePlayer.extras on the
//   others: morph form, body scale, combat flags ...), modList (enabled mods 'id@hash'; host and guest must match),
//   lastReject {reason, version, mods?, wp?} (why the last join was refused), hostWorld / hostPos / hostTod / hostMods
//   (guest: the host's welcome), clock {tod, ds, wx} + setClock(tod, ds, wx) (host publishes the world clock),
//   sendEnemyDamage(toId, u, amount, type) (host: a host-owned enemy hit that guest)
//   events: 'net:status' {state, text}, 'net:matchEnd' {players, reason} (OnlineMode listens), 'kill' for remote victims,
//   'net:reject' {reason, version, mods?, wp?}, 'net:clock' {tod, ds, wx}, 'net:hill' {i, o, p, c},
//   'net:teamJoin' {id, team}, 'net:enemyShot' {u, ty, o, v}, 'net:enemyKill' {u, by} (carriers for the rule / co-op
//   code: Net only validates, routes and emits them)
//
// TRANSPORT: PeerJS cloud broker (default) or BroadcastChannel loopback (?net=loop, tests; ?netlag=ms adds latency).
// Host peer id = 'mfracta-' + code.toLowerCase(); guests get broker-assigned ids. See transports.js / protocol.js.
//
// REPLICATION
//   - Snapshots 20 Hz: head/hand poses (relative to the feet), feet + body yaw, velocity, hp, alive, statuses,
//     loadout, ult, trigger/grip, optional spectator / duel flag / extras.
//   - Casts: SpellCaster → net.broadcastCast(payload); peers replay with spells.remoteCast(remotePlayer, payload)
//     (ctx.authority=false: visuals + local physics everywhere, damage only to the receiver's own player).
//     Destruction is never synced by piece id: every peer replays the same casts on its own pieces.
//   - Damage, victim authoritative: a peer's replay already hurts its own player. In addition, damage dealt locally
//     to a RemotePlayer by the local player (or its summons / thrown objects) is sent to that victim, who applies
//     only the part its own replays did not already account for (short hold + per-attacker credit), capped per
//     message and per second. Deaths are broadcast by the victim with the killer id; the host keeps the
//     scoreboard and the end rule (first to killsToWin kills or timeLimit seconds) and broadcasts the results.
//   - Summoned creatures (RemoteAllies.js, game.net.allies): simulated by their summoner's game only, streamed as
//     'as' at 10 Hz, shown elsewhere as puppet actors; damage dealt to a puppet returns to the owner as 'ad'.
//   - Match flow with OnlineMode: host's OnlineMode.enter → net.startMatch → every guest runs
//     modes.start('online', {fromNet:true}); the end goes out as 'm' end → 'net:matchEnd' + current.endMatch().
//     The optional match descriptor (protocol.js matchDesc: rules, arena POI, teams, hill, ring, pv) rides along
//     ('m' start, welcome.match) and is handed to the mode as opts.md / this.match.md.
// INTEREST MANAGEMENT (protocol 3, open world; protocol.js IM)
//   - Self-throttle on every peer: own snapshots / ally states go out at 20 / 5 / 1 Hz by the distance to the NEAREST
//     other player (< 80 / < 250 / beyond, 10 m hysteresis, re-evaluated at 2 Hz); a death, limb loss, respawn or
//     teleport sends one snapshot at once.
//   - Host relay gating per receiver: 's' / 'as' with the same tiers by distance(sender, receiver); 'c' / 'e' only to
//     receivers within 160 m of the origin; everything else ('k', 'sv', 'sc', 'm', 'd', 'ad', join / leave, ...)
//     always. Distances use the host's own player and RemotePlayer.netPos (newest snapshot).
//   - Receiver guard: a cast whose origin and origin + dir x 45 m are both > 140 m from the local player is not
//     replayed (no physics for far casts). Casts of a spectator are ignored.
//   - The two cast / edit gates apply only in a STREAMED world (WORLD.rOut finite: the open profile), where a peer
//     does not hold the far area anyway (local truth + healing). The classic map is loaded as a whole on every peer:
//     there every cast and edit is still relayed and replayed, so all peers keep the same village (as before).
//   - Host-owned enemies (co-op roam): 'd' with en 1 from the host is applied at once to the local player (no hold, no
//     replay credit, ENEMY_DMG_PER_SEC); a guest's 'd' / 'as' rows that claim an enemy are dropped by the host.
// SECURITY: every incoming message is size-checked, parsed in try, validated + clamped (protocol.js), rate-limited
//   per peer and type; the host stamps sender ids on relays; unknown types are dropped; names are sanitised and
//   only drawn as canvas text. Nothing about the user except the display name and avatar preset is sent.
import * as THREE from 'three';
import { VERSION, WORLD } from '../core/config.js';
import {
  encode, decode, makeCode, normalizeCode, isCode, sanitizeName, sanitizeAvatar, sanitizeExtra, Bucket, LIMITS,
  DMG_PER_SEC, MAX_PLAYERS, MAX_DMG_MSG, NET_PROTOCOL, ENEMY_DMG_PER_SEC, IM, rateTier, planeWire, matchDesc,
  sanitizeMods, modsEqual, DAMAGE_TYPES,
} from './protocol.js';
import { createTransport } from './transports.js';
import { RemotePlayer, RemoteVisuals } from './RemotePlayer.js';
import { RemoteAllies } from './RemoteAllies.js';
import { FLAT_GRIP } from '../char/gripSpace.js';

const SNAP_HZ = 20;
const PING_S = 2;
const TIMEOUT_MS = 20000;            // silent peer → dropped
const WELCOME_MS = 12000;
const HOLD_S = 0.3;                  // incoming damage waits this long for the local replay to account for it
const CREDIT_S = 1.5;                // replay damage from an attacker stays creditable this long
const SCORE_S = 1;
const TIER_S = 0.5;                  // own send tier re-evaluated at 2 Hz (and at once after a teleport)
const GATE_TOL = 0.025;              // self-throttle tolerance of the own ally stream (s): half a 20 Hz tick
const JUMP2 = 16;                    // own move > 4 m in one frame = teleport → immediate snapshot
const GATE_S = 1, GATE_AS = 2, GATE_ORIGIN = 3;   // host relay gates: snapshot / actor states / cast + edit origin
const live = (s) => (s && !s.__null ? s : null);
const r3 = (x) => Math.round(x * 1000) / 1000;
const r2 = (x) => Math.round(x * 100) / 100;
const _sq = new THREE.Quaternion();     // flat-mode grip sent in snapshots (putPose() copies at once)
/** Pose into a snapshot array: position relative to the feet f (mm), quaternion to 3 decimals. */
function putPose(arr, pos, q, f) {
  arr[0] = r3(pos.x - f.x); arr[1] = r3(pos.y - f.y); arr[2] = r3(pos.z - f.z);
  arr[3] = r3(q.x); arr[4] = r3(q.y); arr[5] = r3(q.z); arr[6] = r3(q.w);
}
/** Squared distance between an [x, y, z] array and a Vector3. */
const dist2 = (a, v) => { const dx = a[0] - v.x, dy = a[1] - v.y, dz = a[2] - v.z; return dx * dx + dy * dy + dz * dz; };
/** Mod ids for a message ('id@hash' → id; at most 3, then the count). */
const modNames = (list) => (list.length ? list.slice(0, 3).map((m) => m.split('@')[0]).join('、') + (list.length > 3 ? ` ほか${list.length - 3}件` : '') : 'なし');
const WORLD_NAMES = { classic: '箱庭の世界', open: '広い世界' };
const now = () => (typeof performance !== 'undefined' ? performance.now() : Date.now());
/** Does this world stream its content around each player (open profile)? Only then far casts / edits may be skipped. */
const streamed = () => Number.isFinite(WORLD.rOut);

const ERR = {
  taken: 'ルームコードが使用中です。もう一度お試しください',
  unavailable: 'ルームが見つかりません。コードを確認してください',
  p2p: 'ホストに直接接続できませんでした。別のネットワークでお試しください',
  network: 'サーバーに接続できません。ネットワークを確認してください',
  browser: 'このブラウザはオンライン対戦に対応していません',
  fatal: '接続エラーが発生しました',
  timeout: 'ホストから応答がありません',
  full: 'ルームが満員です',
  closed: 'ホストが参加を受け付けていません',
  badcode: 'コードは6文字です',
};

export class Net {
  constructor(game) {
    this.game = game;
    this.state = 'offline';
    this.errorText = '';
    this.code = '';
    this.id = null;
    this.isHost = false;
    this.players = [];
    this.remotes = [];
    this.matchTime = 0;
    this.match = { active: false, ended: false, killsToWin: 5, timeLimit: 360, md: null, tm: null };
    this.rtt = 0;
    this.transport = null;
    this.transportKind = game.params?.get?.('net') === 'loop' ? 'loop' : 'peer';
    this.visuals = new RemoteVisuals(game);
    this.allies = new RemoteAllies(this);     // summoned creatures: ours are streamed, the others' shown as puppets
    this._session = 0;
    this._peers = new Map();         // peerId -> {buckets, bad, lastSeen, joined, dmgT, dmgSum}
    this._senders = new Map();       // guest: original sender id -> per-type buckets (the host relays everybody)
    this._snapAcc = 0; this._snapN = 0; this._pingT = 0; this._scoreT = 0;
    this._welcomeWait = null;        // {resolve, reject, deadline}
    this._outDmg = new Map();        // remote id -> {amount, type}
    this._inDmg = [];                // pending incoming damage {from, a, ty, at}
    this._credit = new Map();        // attacker id -> {amount, t}
    this._dmgBudget = new Map();     // attacker id -> {t, sum} accepted message damage in the current second
    this._debt = new Map();          // attacker id -> {amount, t} message damage applied before the replay arrived
    this._clock = 0;                 // net clock (s, real dt summed in update): damage hold / credit windows
    this._lastCut = null;            // {plane, hit, t} newest blade plane that hit the local player
    this._applyingNet = false;
    this._editN = 0; this._edits = new Set(); this._editQ = [];
    this._castPl = { spellId: '', side: 'right', origin: [0, 0, 0], dir: [0, 0, -1], power: 1, extra: null };
    this._snap = { t: 's', n: 0, ts: 0, h: new Array(7), l: new Array(7), r: new Array(7), f: new Array(4), v: new Array(3), hp: 100, mhp: 100, a: 1, iv: 0, st: [0, 0, 0, 0], lo: [null, null], u: 0, g: [0, 0, 0, 0], sp: undefined, df: undefined };
    // interest management: own send tier (0 / 1 / 2 = 20 / 5 / 1 Hz) by the nearest other player
    this._tier = 0; this._tierT = 0; this._snapSkip = 0; this._allyT = -1e9;
    this._forceSnap = false; this._lastPos = new THREE.Vector3(); this._lastAlive = null;
    this._force = false;             // the message being broadcast passes the rate gates (teleport / death / "all gone")
    this._enemyBudget = { t: -1e9, sum: 0 };   // host-owned enemy damage accepted in the current second
    // guest: optional welcome fields of the host (protocol 3): world profile {id, ext}, time of day, host position, mods
    this.hostWorld = null; this.hostTod = null; this.hostPos = null; this.hostMods = null;
    this.clock = null;               // world clock {tod, ds, wx}: set by the host (setClock), received by guests ('w')
    /** Small per-player state sent in every snapshot as 's'.x (protocol.js EXTRAS; use setExtra). */
    this.extras = {};
    /** Enabled mods as 'id@hash' strings (protocol.js MODS): sent in hello / welcome; host and guest must match. */
    this.modList = [];
    this.lastReject = null;          // {reason, version, mods?, wp?} of the last refused join
    this.sent = 0; this.received = 0; this.dropped = 0; this.bytesOut = 0; this.bytesIn = 0;
    this.relayed = 0; this.gated = 0; this.selfGated = 0; this.skippedCasts = 0; this.enemyDmg = 0;
  }

  get roomCode() { return this.code; }

  init(scene) {
    this.scene = scene;
    try { this.visuals.init(scene); } catch (e) { this.game.reportError('net.visuals', e); }
    const ev = this.game.events;
    ev.on('kill', (e) => this._onKillEvent(e));
    ev.on('damage', (e) => this._onDamageEvent(e));
    ev.on('mode:end', (e) => {
      // the host's OnlineMode ended (rule reached, or the host left it mid-match) → end it for everybody
      if (!this.isHost || !this.match.active || this.match.ended || e?.mode?.id !== 'online') return;
      this._checkEnd(false);
      if (!this.match.ended) this._endMatch(e.mode.result?.outcome === 'quit' ? 'host' : 'end');
    });
    if (typeof addEventListener === 'function') addEventListener('pagehide', () => { if (this.state !== 'offline') this.leave(); });
  }

  // ================================================================== session control
  _setState(state, text = '') {
    this.state = state;
    if (state === 'error') this.errorText = text;
    else if (state !== 'offline') this.errorText = '';
    this.game.events.emit('net:status', { state, text });
  }

  _localPlayerInfo() {
    const s = this.game.settings || {};
    return { id: this.id, name: sanitizeName(s.playerName || ''), isHost: this.isHost, isLocal: true, kills: 0, deaths: 0, color: '#ffb35a', avatar: sanitizeAvatar(s.avatar) };
  }

  _newTransport() {
    const lag = +(this.game.params?.get?.('netlag') || 0);
    const t = createTransport(this.transportKind, { lag });
    const sid = this._session;
    t.onConnect = (pid) => { if (sid === this._session) this._onConnect(pid); };
    t.onData = (pid, str) => { if (sid === this._session) this._onData(pid, str); };
    t.onDisconnect = (pid) => { if (sid === this._session) this._onDisconnect(pid); };
    t.onError = (kind) => { if (sid === this._session) this._onTransportError(kind); };
    return t;
  }

  /** Create a room. Resolves with the 6-char code. */
  async host() {
    if (this.state !== 'offline' && this.state !== 'error') this.leave();
    const sid = ++this._session;
    this.isHost = true; this.code = ''; this.id = null;
    this._setState('hosting', 'ルームを作成中…');
    let lastErr = null;
    for (let attempt = 0; attempt < 4; attempt++) {
      const code = makeCode();
      const t = this.transport = this._newTransport();
      try {
        const id = await t.host(code);
        if (sid !== this._session) { t.close(); return ''; }
        this.id = id; this.code = code;
        this.players.length = 0;
        this.players.push(this._localPlayerInfo());
        this._resetMatch();
        this._setState('hosting', `ルーム ${code} を作成しました`);
        return code;
      } catch (e) {
        t.close();
        if (sid !== this._session) return '';
        lastErr = e;
        if (e?.kind !== 'taken') break;
      }
    }
    const text = ERR[lastErr?.kind] || ERR.fatal;
    this._teardown();
    this.isHost = false;
    this._setState('error', text);
    throw new Error(text);
  }

  /** Join a room by code. Resolves once the host's welcome arrived. */
  async join(code) {
    code = normalizeCode(code);
    if (!isCode(code)) { this._setState('error', ERR.badcode); throw new Error(ERR.badcode); }
    if (this.state !== 'offline' && this.state !== 'error') this.leave();
    const sid = ++this._session;
    this.isHost = false; this.code = code; this.id = null;
    this._setState('joining', `ルーム ${code} に接続中…`);
    const t = this.transport = this._newTransport();
    try {
      const id = await t.join(code);
      if (sid !== this._session) { t.close(); return ''; }
      this.id = id;
      this._peer(t.hostId || t.id);
      const s = this.game.settings || {};
      const welcome = new Promise((resolve, reject) => { this._welcomeWait = { resolve, reject, deadline: now() + WELCOME_MS }; });
      this.lastReject = null;
      const mods = sanitizeMods(this.modList);
      this._send(t.hostId, { t: 'hello', name: sanitizeName(s.playerName || ''), version: VERSION, protocol: NET_PROTOCOL, avatar: sanitizeAvatar(s.avatar), mods: mods.length ? mods : undefined, wp: WORLD.profile });
      await welcome;
      return code;
    } catch (e) {
      if (sid !== this._session) return '';
      const text = e?.netText || ERR[e?.kind] || ERR.fatal;
      this._teardown();
      this._setState('error', text);
      throw new Error(text);
    }
  }

  /** Leave the room (or stop hosting); removes every remote player. */
  leave() {
    const was = this.state;
    this._session++;
    if (this.transport) {
      const bye = encode({ t: 'bye' });
      if (this.isHost) for (const pid of this._peers.keys()) this.transport.send(pid, bye);
      else if (this.transport.hostId) this.transport.send(this.transport.hostId, bye);
    }
    if (this._welcomeWait) { const w = this._welcomeWait; this._welcomeWait = null; w.reject(Object.assign(new Error('left'), { kind: 'fatal' })); }
    this._teardown();
    this.isHost = false;
    if (was !== 'offline') this._setState('offline', was === 'error' ? '' : 'オンラインから退出しました');
  }

  _teardown() {
    try { this.transport?.close(); } catch (e) { /* ignore */ }
    this.transport = null;
    try { this.allies.clear(true); } catch (e) { this.game.reportError('net.allies.clear', e); }
    for (const r of this.remotes) {
      try { r.dispose(); } catch (e) { this.game.reportError('net.remote.dispose', e); }
      try { live(this.game.spells)?.forgetOwner?.(r); } catch (e) { this.game.reportError('net.spells.forget', e); }
    }
    this.remotes.length = 0;
    this.players.length = 0;
    this._peers.clear(); this._senders.clear();
    this._outDmg.clear(); this._inDmg.length = 0; this._credit.clear(); this._dmgBudget.clear(); this._debt.clear(); this._lastCut = null;
    this.code = ''; this.id = null;
    this.match.active = false; this.match.ended = false; this.match.md = null; this.matchTime = 0;
    this.match.tm = null;
    this._tier = 0; this._tierT = 0; this._snapSkip = 0; this._forceSnap = false; this._force = false; this._lastAlive = null;
    this._allyT = -1e9; this._enemyBudget.sum = 0;
    this.hostWorld = null; this.hostTod = null; this.hostPos = null; this.hostMods = null; this.clock = null;
    this.visuals.flush();
  }

  get inSession() { return (this.state === 'hosting' && !!this.id) || this.state === 'connected'; }
  remoteById(id) { for (const r of this.remotes) if (r.id === id) return r; return null; }
  _playerById(id) { for (const p of this.players) if (p.id === id) return p; return null; }

  // ================================================================== transport callbacks
  _peer(pid) {
    let p = this._peers.get(pid);
    if (!p) {
      p = { buckets: {}, bad: 0, lastSeen: now(), joined: false, gate: new Map() };   // gate: sender id -> relay tier state
      for (const k in LIMITS) p.buckets[k] = new Bucket(LIMITS[k][0], LIMITS[k][1]);
      this._peers.set(pid, p);
    }
    return p;
  }

  /** Guest: buckets of the player who originated a relayed message (known players only), else null. */
  _senderBuckets(m) {
    const sid = m.t === 'd' || m.t === 'ad' ? m.from : m.id;
    if (!sid || typeof sid !== 'string' || sid === this.transport?.hostId) return null;
    let b = this._senders.get(sid);
    if (!b) {
      if (!this._playerById(sid)) return null;
      b = {};
      for (const k in LIMITS) if (k !== 'all') b[k] = new Bucket(LIMITS[k][0], LIMITS[k][1]);
      this._senders.set(sid, b);
    }
    return b;
  }

  _onConnect(pid) {
    if (!this.isHost) return;
    if (this._peers.size >= MAX_PLAYERS * 2) { this.transport?.drop(pid); return; }   // flood guard (not yet joined)
    this._peer(pid);
  }

  _onDisconnect(pid) {
    if (this.isHost) { this._removePlayer(pid, true); this._peers.delete(pid); return; }
    // guest: the host is gone
    if (this.state === 'joining' && this._welcomeWait) { const w = this._welcomeWait; this._welcomeWait = null; w.reject(Object.assign(new Error('closed'), { kind: 'unavailable' })); return; }
    if (this.state === 'connected') this._hostLost();
  }

  _onTransportError(kind) {
    if (this.state === 'joining' && this._welcomeWait) { const w = this._welcomeWait; this._welcomeWait = null; w.reject(Object.assign(new Error(kind), { kind })); return; }
    // non-fatal while hosting (e.g. a guest's failed negotiation, broker hiccup)
    if (kind === 'browser') { this._teardown(); this._setState('error', ERR.browser); }
  }

  _hostLost() {
    const was = this.match.active && !this.match.ended;
    const players = this._modePlayers();
    this._teardown();
    this.isHost = false;
    this._setState('offline', 'ホストとの接続が切れました');
    if (was) this._emitMatchEnd(players, 'host');
  }

  // ================================================================== send helpers
  _send(pid, msg) {
    const s = encode(msg);
    if (!s || !this.transport) return false;
    this.transport.send(pid, s);
    this.sent++; this.bytesOut += s.length;
    return true;
  }
  _sendStr(pid, s) { if (this.transport && s) { this.transport.send(pid, s); this.sent++; this.bytesOut += s.length; } }
  /**
   * Host: to every joined guest except `except` (the original sender of a relayed message), through the interest
   * gates: 's' / 'as' per receiver by distance(sender, receiver), 'c' / 'e' only within IM.castRelay of the origin;
   * every other type always. Guest: to the host. The own 'as' stream is self-throttled here on every peer.
   */
  _broadcast(msg, except = null) {
    const t = msg.t;
    // the host stamps its own id on what it originates (relayed messages already carry the sender id)
    if (this.isHost && !msg.id && (t === 's' || t === 'c' || t === 'e' || t === 'k' || t === 'sv' || t === 'as' || t === 'tj')) msg.id = this.id;
    if (t === 'as' && except === null) {
      // own summons: 10 Hz near, the snapshot tier rate beyond (an empty list = "all gone" is sent exactly once: never dropped)
      if (this._tier > 0 && msg.l.length && this._clock - this._allyT < 1 / IM.hz[this._tier] - GATE_TOL) { this.selfGated++; return; }
      this._allyT = this._clock;
    }
    const s = encode(msg);
    if (!s || !this.transport) return;
    if (!this.isHost) { if (this.transport.hostId) this._sendStr(this.transport.hostId, s); return; }
    const kind = t === 's' ? GATE_S : t === 'as' ? GATE_AS : t === 'c' || t === 'e' ? GATE_ORIGIN : 0;
    const force = this._force || (kind === GATE_AS && !msg.l.length);
    for (const [pid, p] of this._peers) {
      if (!p.joined || pid === except) continue;
      if (kind && !this._gate(kind, msg, pid, p, force)) { this.gated++; continue; }
      this._sendStr(pid, s);
      if (except !== null) this.relayed++;
    }
  }

  /**
   * Host relay gate (IM-B): may this 's' / 'as' / 'c' / 'e' of sender msg.id go to receiver pid now? Rate tiers by
   * distance(sender, receiver) for 's' / 'as' (20 / 5 / 1 Hz, hysteresis per pair), origin distance for 'c' / 'e'.
   * A receiver without a snapshot yet gets everything. force = this message passes the rate tiers (a teleport / death
   * / respawn snapshot, an empty "all gone" ally list).
   */
  _gate(kind, msg, pid, p, force) {
    const rcv = this.remoteById(pid);
    if (!rcv || !rcv.hasData) return true;
    const rp = rcv.netPos;
    if (kind === GATE_ORIGIN) {
      if (!streamed()) return true;             // whole map loaded on every peer (classic): everybody replays everything
      const lim = IM.castRelay * IM.castRelay;
      if (msg.t === 'c') return dist2(msg.p.o, rp) <= lim;
      return dist2(msg.p, rp) <= lim || (!!msg.q && dist2(msg.q, rp) <= lim);
    }
    const sid = msg.id;
    let d2;
    if (kind === GATE_S) d2 = dist2(msg.f, rp);
    else {
      const sp = sid === this.id ? this.game.player?.position : this.remoteById(sid)?.netPos;
      d2 = sp ? sp.distanceToSquared(rp) : 0;
    }
    let g = p.gate.get(sid);
    if (!g) { g = { tier: -1, s: -1e9, a: -1e9 }; p.gate.set(sid, g); }      // s / a = next allowed relay time
    g.tier = rateTier(Math.sqrt(d2), g.tier);
    // Leaky bucket per pair: one message per tier interval I in the long run, with I / 2 of slack. A sender that is
    // FASTER than the tier (near the host, far from this receiver) is thinned to exactly the tier rate; a sender that
    // already throttles itself to this rate passes completely even when its messages arrive up to +-I / 2 off the beat
    // (network jitter; an elapsed-time test would drop every early one and halve the rate).
    const t = this._clock, I = 1 / IM.hz[g.tier], J = I * 0.5, next = kind === GATE_S ? g.s : g.a;
    if (g.tier > 0 && !force && t < next - J) return false;
    const n = Math.max(next, t - J) + I;
    if (kind === GATE_S) g.s = n; else g.a = n;
    return true;
  }

  // ================================================================== receive
  _onData(pid, str) {
    this.received++; this.bytesIn += typeof str === 'string' ? str.length : 0;
    // guests only talk to the host
    if (!this.isHost && pid !== this.transport?.hostId) return;
    const p = this._peer(pid);
    const t = now() / 1000;
    if (!this.isHost) {
      // the host relays every player's traffic: its overall flood guard scales with the number of other players
      const k = Math.max(1, this.players.length - 1), all = p.buckets.all;
      all.rate = LIMITS.all[0] * k; all.burst = LIMITS.all[1] * k;
    }
    if (!p.buckets.all.take(t)) { this.dropped++; return; }
    const m = decode(str);
    if (!m) {
      this.dropped++;
      if (++p.bad > 60 && this.isHost) { this.transport?.drop(pid); this._removePlayer(pid, true); this._peers.delete(pid); }
      return;
    }
    // per-type limits: per peer on the host; on a guest per ORIGINAL sender (relayed messages carry its id)
    const lim = (this.isHost ? p.buckets : this._senderBuckets(m) || p.buckets)[m.t];
    if (lim && !lim.take(t)) { this.dropped++; return; }
    p.lastSeen = now();
    try {
      if (this.isHost) this._hostMsg(pid, p, m); else this._guestMsg(m);
    } catch (e) { this.game.reportError(`net.msg ${m.t}`, e); }
  }

  _hostMsg(pid, p, m) {
    if (m.t === 'hello') { if (!p.joined) this._acceptGuest(pid, p, m); return; }
    if (m.t === 'pi') { this._send(pid, { t: 'po', ts: m.ts }); return; }
    if (m.t === 'po') { this.rtt = Math.max(0, now() - m.ts); return; }
    if (!p.joined) return;
    switch (m.t) {
      // a teleport / death / respawn passes the relay rate gates at once
      case 's': m.id = pid; this._force = this._applySnap(m); this._broadcast(m, pid); this._force = false; break;
      case 'c': m.id = pid; this._applyCast(m); this._broadcast(m, pid); break;
      case 'd':
        m.from = pid;
        if (m.en) break;                                    // only the host owns enemies
        if (m.to === this.id) this._queueDamage(m);
        else {
          const q = this._peers.get(m.to);
          // validate() made the plane absolute: back to the wire form (relative to the hit) for the victim
          if (q && q.joined && m.to !== pid) { if (m.pl) m.pl = planeWire(m.pl, m.hi); if (this._send(m.to, m)) this.relayed++; }
        }
        break;
      case 'k': {
        m.id = pid;
        if (m.by !== null && (m.by === pid || !this._playerById(m.by))) m.by = null;
        this._applyDeath(m.id, m.by, false, m);
        if (m.plane) m.plane = planeWire(m.plane, m.hit);
        this._broadcast(m, pid);
        this._sendScore();
        break;
      }
      case 'e': m.id = pid; this._applyEdit(m); this._broadcast(m, pid); break;
      case 'sv': m.id = pid; this._applySever(m); m.plane = planeWire(m.plane, m.hit); this._broadcast(m, pid); break;
      case 'as': {
        m.id = pid;
        // enemy rows (kind column 1) are the host's alone: a guest's are dropped
        let n = 0;
        for (let i = 0; i < m.l.length; i++) if (m.l[i].length < 10) m.l[n++] = m.l[i];
        m.l.length = n;
        this.allies.apply(m); this._broadcast(m, pid);
        break;
      }
      case 'tj': m.id = pid; this._onTeamJoin(m); break;
      case 'ad':
        m.from = pid;
        if (m.to === this.id) this.allies.onDamageMsg(m);
        else { const q = this._peers.get(m.to); if (q && q.joined && m.to !== pid && this._send(m.to, m)) this.relayed++; }
        break;
      case 'bye': this._removePlayer(pid, true); this._peers.delete(pid); this.transport?.drop(pid); break;
      default: break;     // guests may not send welcome / join / leave / sc / m / reject / w / z / ap / ek
    }
  }

  /** 'tj' (team join request / announcement): Net only routes it; the rule code listens to 'net:teamJoin'. */
  _onTeamJoin(m) {
    if (!this._playerById(m.id)) return;
    this.game.events.emit('net:teamJoin', m);
    if (this.isHost) this._broadcast(m);
  }

  _acceptGuest(pid, p, m) {
    if (m.protocol !== NET_PROTOCOL || m.version !== VERSION) {
      this._send(pid, { t: 'reject', reason: 'version', version: VERSION });
      setTimeout(() => this.transport?.drop(pid), 300);
      return;
    }
    if (m.wp && m.wp !== WORLD.profile) {
      // another world profile = another terrain under the same seed: the guest reloads with the host's (?world=)
      this._send(pid, { t: 'reject', reason: 'world', version: VERSION, wp: { id: WORLD.profile, ext: WORLD.extent } });
      setTimeout(() => this.transport?.drop(pid), 300);
      return;
    }
    if (!modsEqual(m.mods, this.modList)) {
      // different content (spells / creatures / rules): replays would diverge
      this._send(pid, { t: 'reject', reason: 'mods', version: VERSION, mods: sanitizeMods(this.modList) });
      setTimeout(() => this.transport?.drop(pid), 300);
      return;
    }
    if (this.players.length >= MAX_PLAYERS) {
      this._send(pid, { t: 'reject', reason: 'full' });
      setTimeout(() => this.transport?.drop(pid), 300);
      return;
    }
    p.joined = true;
    const info = { id: pid, name: m.name, isHost: false, isLocal: false, kills: 0, deaths: 0, avatar: m.avatar };
    const r = this._addRemote(info);
    info.color = r ? r.colorCss : '#7fd38a';
    this.players.push(info);
    const wg = live(this.game.worldgen);
    const seed = (wg && Number.isFinite(wg.seed) ? wg.seed : this.game.seed) >>> 0;
    const active = this.match.active && !this.match.ended, hp = this.game.player?.position, mods = sanitizeMods(this.modList);
    this._send(pid, {
      t: 'welcome', yourId: pid, seed,
      players: this.players.map((q) => ({ id: q.id, name: q.name, isHost: q.isHost, kills: q.kills, deaths: q.deaths, avatar: q.avatar || null })),
      match: { active, time: this.matchTime, kw: this.match.killsToWin, tl: this.match.timeLimit, md: (active && this.match.md) || undefined },
      wp: { id: WORLD.profile, ext: WORLD.extent },
      tod: this.clock ? this.clock.tod : undefined,
      hp: hp ? [r2(hp.x), r2(hp.y), r2(hp.z)] : undefined,
      mods: mods.length ? mods : undefined,
    });
    if (this.clock) this._send(pid, { t: 'w', tod: this.clock.tod, ds: this.clock.ds, wx: this.clock.wx });
    this._broadcast({ t: 'join', player: { id: pid, name: info.name, isHost: false, kills: 0, deaths: 0, avatar: info.avatar || null } }, pid);
    this._toast(`「${info.name}」が参加しました`);
    this.game.events.emit('net:status', { state: this.state, text: '' });
  }

  _guestMsg(m) {
    switch (m.t) {
      case 'welcome': this._onWelcome(m); break;
      case 'reject': {
        const w = this._welcomeWait;
        if (!w) return;
        this._welcomeWait = null;
        let text;
        if (m.reason === 'version') text = `バージョンが違います（ホスト ${m.version} / あなた ${VERSION}）。両方のページを再読み込みしてください`;
        else if (m.reason === 'mods') text = `MODの構成がホストと違います（ホスト: ${modNames(m.mods || [])} / あなた: ${modNames(sanitizeMods(this.modList))}）。同じMODを有効にしてください`;
        else if (m.reason === 'world') text = `世界の設定がホストと違います（ホスト: ${WORLD_NAMES[m.wp?.id] || '?'} / あなた: ${WORLD_NAMES[WORLD.profile] || '?'}）`;
        else text = ERR[m.reason] || ERR.closed;
        this.lastReject = { reason: m.reason, version: m.version, mods: m.mods || null, wp: m.wp || null };
        this.game.events.emit('net:reject', this.lastReject);
        w.reject(Object.assign(new Error(text), { netText: text }));
        break;
      }
      case 'join':
        if (this.state !== 'connected' || m.player.id === this.id || this._playerById(m.player.id)) return;
        if (this.players.length >= MAX_PLAYERS) return;
        this._addPlayerInfo(m.player);
        this._toast(`「${m.player.name}」が参加しました`);
        break;
      case 'leave': if (m.id !== this.id) this._removePlayer(m.id, false); break;
      case 's': if (m.id && m.id !== this.id) this._applySnap(m); break;
      case 'c': if (m.id && m.id !== this.id) this._applyCast(m); break;
      case 'd': if (m.to === this.id && m.from) this._queueDamage(m); break;
      case 'k': if (m.id && m.id !== this.id) this._applyDeath(m.id, m.by, false, m); break;
      case 'sv': if (m.id && m.id !== this.id) this._applySever(m); break;
      case 'as': if (m.id && m.id !== this.id) this.allies.apply(m); break;
      case 'ad': if (m.to === this.id && m.from) this.allies.onDamageMsg(m); break;
      case 'sc': this._applyScore(m); break;
      case 'm': this._onMatchMsg(m); break;
      case 'e': if (m.id && m.id !== this.id) this._applyEdit(m); break;
      // carriers for the rule / co-op code (host → all): stored where trivial, then handed on as events
      case 'w': this.clock = { tod: m.tod, ds: m.ds, wx: m.wx }; this.game.events.emit('net:clock', this.clock); break;
      case 'z': this.game.events.emit('net:hill', m); break;
      case 'tj': if (m.id) this._onTeamJoin(m); break;
      case 'ap': this.game.events.emit('net:enemyShot', m); break;
      case 'ek': this.game.events.emit('net:enemyKill', m); break;
      case 'pi': this._send(this.transport.hostId, { t: 'po', ts: m.ts }); break;
      case 'po': this.rtt = Math.max(0, now() - m.ts); break;
      case 'bye': this._hostLost(); break;
      default: break;
    }
  }

  async _onWelcome(m) {
    const w = this._welcomeWait;
    if (!w || this.state !== 'joining') return;
    this._welcomeWait = null;
    if (m.wp && m.wp.id !== WORLD.profile) {
      // safety net (the host refuses a hello from another world profile itself): the same seed gives another world
      // here, so do not stay. join() tears the session down.
      const text = `世界の設定がホストと違います（ホスト: ${WORLD_NAMES[m.wp.id] || '?'} / あなた: ${WORLD_NAMES[WORLD.profile] || '?'}）`;
      this.lastReject = { reason: 'world', version: VERSION, mods: null, wp: m.wp };
      this.game.events.emit('net:reject', this.lastReject);
      this._send(this.transport.hostId, { t: 'bye' });
      w.reject(Object.assign(new Error(text), { netText: text }));
      return;
    }
    const sid = this._session;
    this.id = m.yourId;
    this.players.length = 0;
    for (const p of m.players) {
      if (p.id === this.id) { const me = this._localPlayerInfo(); me.kills = p.kills; me.deaths = p.deaths; this.players.push(me); } else this._addPlayerInfo(p);
    }
    if (!this._playerById(this.id)) this.players.push(this._localPlayerInfo());
    this.match.killsToWin = m.match.kw; this.match.timeLimit = m.match.tl;
    this.match.active = m.match.active; this.match.ended = false; this.matchTime = m.match.time;
    this.match.md = m.match.md || null;
    // optional protocol-3 fields of the host: world profile, time of day, host position, mod list
    this.hostWorld = m.wp || null; this.hostTod = m.tod ?? null; this.hostPos = m.hp || null; this.hostMods = m.mods || null;
    this._setState('connected', `ルーム ${this.code} に参加しました`);
    w.resolve();
    // same world as the host
    const wg = live(this.game.worldgen);
    if (wg && typeof wg.build === 'function' && Number.isFinite(wg.seed) && wg.seed !== m.seed) {
      this._setState('connected', '同じ世界を生成中…');
      try { await wg.build(m.seed); } catch (e) { this.game.reportError('net.worldgen', e); }
      // left, or the host vanished during the build (_hostLost → offline): do not resurrect a dead session
      if (sid !== this._session || this.state !== 'connected' || !this.transport) return;
      const modes = live(this.game.modes);
      if (modes) { modes._points = null; if (!this.match.active) { const sp = modes.points?.().player; if (sp) modes.teleportPlayer?.(sp.pos, sp.yaw, true); } }
      this._setState('connected', '');
    }
    if (this.match.active) this._startOnlineMode();
  }

  _addPlayerInfo(p) {
    const info = { id: p.id, name: p.name, isHost: p.isHost, isLocal: false, kills: p.kills || 0, deaths: p.deaths || 0, avatar: p.avatar || null };
    const r = this._addRemote(info);
    info.color = r ? r.colorCss : '#7fd38a';
    this.players.push(info);
    return info;
  }

  _addRemote(info) {
    if (info.id === this.id) return null;
    let r = this.remoteById(info.id);
    if (r) return r;
    try {
      r = new RemotePlayer(this, info);
      r.init(this.scene || this.game.scene);
      this.remotes.push(r);
      return r;
    } catch (e) { this.game.reportError('net.addRemote', e); return null; }
  }

  _removePlayer(id, announce) {
    const i = this.players.findIndex((p) => p.id === id && !p.isLocal);
    const r = this.remoteById(id);
    if (r) {
      r.dispose(); this.remotes.splice(this.remotes.indexOf(r), 1);
      try { live(this.game.spells)?.forgetOwner?.(r); } catch (e) { this.game.reportError('net.spells.forget', e); }
    }
    try { this.allies.forget(id); } catch (e) { this.game.reportError('net.allies.forget', e); }
    this._senders.delete(id);
    for (const q of this._peers.values()) q.gate.delete(id);
    this._tierT = 0;
    if (i < 0) return;
    const [p] = this.players.splice(i, 1);
    this._toast(`「${p.name}」が退出しました`);
    if (announce && this.isHost) { this._broadcast({ t: 'leave', id }); this._sendScore(); }
    this.game.events.emit('net:status', { state: this.state, text: '' });
  }

  _toast(text) { try { live(this.game.ui)?.toast?.(text, 2.5); } catch (e) { /* ui optional */ } }

  // ================================================================== snapshots
  /** A snapshot of a remote arrived. Returns true when it is a teleport / death / respawn (passes the relay gates). */
  _applySnap(m) {
    const r = this.remoteById(m.id);
    if (!r) return false;
    const jump = r.push(m, now()) === true;
    if (jump) this._tierT = 0;         // somebody moved far at once: re-evaluate the own send tier now
    return jump;
  }

  /** Own send tier (0 / 1 / 2 = 20 / 5 / 1 Hz) from the distance to the nearest other player (unknown position: 20 Hz). */
  _ownTier() {
    const p = this.game.player;
    if (!p || !this.remotes.length) return 0;
    let best = Infinity;
    for (let i = 0; i < this.remotes.length; i++) {
      const r = this.remotes[i];
      if (!r.hasData) return 0;
      const d2 = r.netPos.distanceToSquared(p.position);
      if (d2 < best) best = d2;
    }
    return rateTier(Math.sqrt(best), this._tier);
  }

  /** Set (or with null / undefined: remove) one entry of the snapshot extras (protocol.js EXTRAS: key 1-3 chars). */
  setExtra(key, value) {
    if (value === null || value === undefined) delete this.extras[key]; else this.extras[key] = value;
  }

  _sendSnapshot(force = false) {
    const g = this.game, rig = g.rig, p = g.player, s = this._snap;
    if (!rig || !p) return;
    // head / hands relative to the feet: short numbers anywhere in a 1 km world
    const f = p.position;
    putPose(s.h, rig.head, rig.headQuat, f);
    // flat mode: send the grip a Touch controller aimed along the ray would report, so peers place held models
    // (AIM_HOLD guns, bows, shields ...) and derive the ray exactly as for an XR sender
    const hq = (h) => (rig.isXR ? h.quat : _sq.copy(h.aimQuat).multiply(FLAT_GRIP[h.side]));
    putPose(s.l, rig.hands.left.pos, hq(rig.hands.left), f);
    putPose(s.r, rig.hands.right.pos, hq(rig.hands.right), f);
    s.f[0] = r3(f.x); s.f[1] = r3(f.y); s.f[2] = r3(f.z); s.f[3] = r3(rig.headYaw || 0);
    s.v[0] = r2(p.velocity.x); s.v[1] = r2(p.velocity.y); s.v[2] = r2(p.velocity.z);
    s.n = ++this._snapN; s.ts = Math.round(now()); s.id = this.isHost ? this.id : undefined;
    s.hp = r2(Math.max(0, p.hp)); s.mhp = p.maxHp; s.a = p.alive ? 1 : 0; s.iv = p.invulnerable ? 1 : 0; s.u = r2(p.ult || 0);
    const st = p.status || {};
    s.st[0] = r2(st.burn || 0); s.st[1] = r2(st.frozen || 0); s.st[2] = r2(st.shock || 0); s.st[3] = r2(st.wet || 0);
    const lo = live(g.spells)?.localCaster?.loadout;
    s.lo[0] = lo?.left || null; s.lo[1] = lo?.right || null;
    const L = rig.hands.left.buttons, R = rig.hands.right.buttons;
    s.g[0] = r2(L?.trigger?.value || 0); s.g[1] = r2(L?.grip?.value || 0); s.g[2] = r2(R?.trigger?.value || 0); s.g[3] = r2(R?.grip?.value || 0);
    // optional fields (undefined = not on the wire): spectator, duel flag, extras
    s.sp = p.spectator ? 1 : undefined;
    s.df = p.duelFlag === 1 || p.duelFlag === 2 ? p.duelFlag : undefined;
    let hasX = false;
    for (const k in this.extras) { hasX = true; break; }
    s.x = hasX ? this.extras : undefined;
    this._force = force;
    this._broadcast(s);
    this._force = false;
  }

  // ================================================================== casts
  /** SpellCaster / kit call this for every local cast (payload is a reused object: copied here). */
  broadcastCast(pl) {
    if (!this.inSession || !pl || typeof pl.spellId !== 'string') return;
    const o = pl.origin, d = pl.dir;
    const vec = (v) => (v && v.isVector3 ? [r3(v.x), r3(v.y), r3(v.z)] : Array.isArray(v) ? v.slice(0, 3).map((x) => r3(+x || 0)) : [0, 0, 0]);
    const msg = { t: 'c', p: { s: pl.spellId, sd: pl.side, o: vec(o), d: vec(d), pw: Number.isFinite(pl.power) ? pl.power : 1, x: pl.extra == null ? null : sanitizeExtra(pl.extra) } };
    if (!encode(msg)) msg.p.x = null;      // too large: replay without extra rather than not at all
    this._broadcast(msg);
  }

  _applyCast(m) {
    const r = this.remoteById(m.id), sp = live(this.game.spells);
    if (!r || !r.alive || r.spectator || !sp || typeof sp.remoteCast !== 'function') return;
    if (!sp.get?.(m.p.s)) return;                 // unknown def id (other build / content): ignore gracefully
    // receiver guard (IM-A): no replay (no physics) for a cast that starts and reaches > IM.castSkip m away; only
    // where the world streams (on the classic map every peer holds everything and must stay in step)
    const pp = this.game.player?.position;
    if (pp && streamed()) {
      const o = m.p.o, d = m.p.d, R = IM.castReach, far2 = IM.castSkip * IM.castSkip;
      const ex = o[0] + d[0] * R - pp.x, ey = o[1] + d[1] * R - pp.y, ez = o[2] + d[2] * R - pp.z;
      if (dist2(o, pp) > far2 && ex * ex + ey * ey + ez * ez > far2) { this.skippedCasts++; return; }
    }
    const pl = this._castPl;
    pl.spellId = m.p.s; pl.side = m.p.sd; pl.origin = m.p.o; pl.dir = m.p.d; pl.power = m.p.pw; pl.extra = m.p.x;
    try { sp.remoteCast(r, pl); } catch (e) { this.game.reportError(`net.remoteCast ${m.p.s}`, e); }
  }

  // ================================================================== damage
  /** WorldFX calls this after damage was applied locally. */
  onLocalDamage(target, amount, type, owner) {
    if (!this.inSession || !target || target.kind !== 'remote' || !(amount > 0) || this._applyingNet) return;
    if (this._creditOf(owner) !== this.game.player) return;
    let o = this._outDmg.get(target.id);
    if (!o) { o = { amount: 0, type }; this._outDmg.set(target.id, o); }
    o.amount += amount; o.type = type;
  }

  /** Resolve summons / thrown objects to their owner. */
  _creditOf(c) {
    for (let i = 0; i < 3 && c; i++) {
      if (c.summoner && typeof c.summoner === 'object') c = c.summoner;
      else if (c.thrower && typeof c.thrower === 'object') c = c.thrower;
      else if (c.combatant && typeof c.combatant === 'object' && c.combatant !== c) c = c.combatant;
      else break;
    }
    return c || null;
  }

  _flushDamage() {
    if (!this._outDmg.size) return;
    for (const [id, o] of this._outDmg) {
      if (o.amount > 0) {
        const msg = { t: 'd', to: id, a: r3(Math.min(o.amount, MAX_DMG_MSG)), ty: o.type };
        if (o.pl) { msg.pl = o.pl; msg.hi = o.hi; }
        if (this.isHost) { msg.from = this.id; this._send(id, msg); } else this._broadcast(msg);
      }
    }
    this._outDmg.clear();
  }

  /** Replay damage the local player took from a remote attacker counts as credit against that attacker's messages. */
  _onDamageEvent(e) {
    if (!this.inSession || this._applyingNet || !e || e.target !== this.game.player || !(e.amount > 0)) return;
    const src = this._creditOf(e.source);
    if (!src || src.kind !== 'remote') return;
    const t = this._clock;
    let amount = e.amount;
    // message damage from this attacker was applied before its replay caught up: give that part back
    const debt = this._debt.get(src.id);
    if (debt && t - debt.t <= CREDIT_S && debt.amount > 0) {
      const back = Math.min(debt.amount, amount);
      debt.amount -= back; amount -= back;
      this.game.player.hp += back;            // runs inside Player.damage before its death check
    }
    if (!(amount > 0)) return;
    // credit is compared with RAW message damage: undo the victim's damage scaling (buffs / resistances)
    const pl = this.game.player;
    const sc = (Number.isFinite(pl.damageScale) ? pl.damageScale : 1) * (pl.damageTypeScale?.[e.type] ?? 1);
    if (sc > 0) amount /= sc;
    let c = this._credit.get(src.id);
    if (!c) { c = { amount: 0, t }; this._credit.set(src.id, c); }
    if (t - c.t > CREDIT_S) c.amount = 0;
    c.amount += amount; c.t = t;
  }

  _queueDamage(m) {
    if (!this._playerById(m.from)) return;
    if (m.en) { this._applyEnemyDamage(m); return; }
    if (this._inDmg.length > 64) return;
    this._inDmg.push({ from: m.from, a: m.a, ty: m.ty, pl: m.pl || null, hi: m.hi || null, at: this._clock + HOLD_S });
  }

  /**
   * 'd' with en 1: an enemy the HOST simulates hit the local player (co-op roam, D14). Host-authoritative: applied at
   * once (no hold: guests replay nothing for host-owned enemies, so there is no replay credit to wait for), with its
   * own budget per second. The source is the enemy's puppet when the allies module knows net id u (else anonymous).
   */
  _applyEnemyDamage(m) {
    if (this.isHost || m.from !== this.transport?.hostId) return;
    const g = this.game, p = g.player, t = this._clock, b = this._enemyBudget;
    if (!p || !p.alive) return;
    if (t - b.t >= 1 || t < b.t) { b.t = t; b.sum = 0; }
    const a = Math.min(m.a, MAX_DMG_MSG, ENEMY_DMG_PER_SEC - b.sum);
    if (!(a > 0)) return;
    b.sum += a;
    let src = null;
    try { src = this.allies.enemyByUid?.(m.u) || null; } catch (e) { src = null; }
    this._applyingNet = true;
    let applied = 0;
    try { applied = p.damage(a, m.ty, src, null, null) || 0; } catch (e) { g.reportError('net.enemyDamage', e); }
    this._applyingNet = false;
    this.enemyDmg += applied;
  }

  /** Host: an enemy it owns (net id u, an 'as' row with kind 1) dealt `amount` to the guest `toId` ('d' with en 1). */
  sendEnemyDamage(toId, u, amount, type = 'impact') {
    if (!this.isHost || !this.inSession || !(amount > 0)) return false;
    const q = this._peers.get(toId);
    if (!q || !q.joined) return false;
    return this._send(toId, { t: 'd', to: toId, from: this.id, a: r3(Math.min(amount, MAX_DMG_MSG)), ty: DAMAGE_TYPES.includes(type) ? type : 'impact', en: 1, u });
  }

  _applyIncomingDamage() {
    if (!this._inDmg.length) return;
    const t = this._clock, g = this.game, p = g.player;
    for (let i = 0; i < this._inDmg.length; i++) {       // arrival order (credit is consumed first-come)
      const d = this._inDmg[i];
      if (d.at > t) break;                                  // queued in order, same hold for all
      this._inDmg.splice(i--, 1);
      let a = d.a;
      if (d.pl) this._lastCut = { plane: d.pl, hit: d.hi, t };
      const c = this._credit.get(d.from);
      if (c && t - c.t <= CREDIT_S + HOLD_S) { const use = Math.min(c.amount, a); c.amount -= use; a -= use; }
      if (a < 0.5 || !p || !p.alive) { if (d.pl && p && p.alive) this._sendSever(d.pl, d.hi); continue; }
      // per-attacker damage budget per second
      let b = this._dmgBudget.get(d.from);
      if (!b || t - b.t > 1) { b = { t, sum: 0 }; this._dmgBudget.set(d.from, b); }
      a = Math.min(a, DMG_PER_SEC - b.sum);
      if (a <= 0) continue;
      b.sum += a;
      const src = this.remoteById(d.from);
      if (!src) continue;
      this._applyingNet = true;
      let applied = 0;
      try { applied = live(g.worldFX)?.damage?.(p, a, d.ty, src, null, null) || 0; } catch (e) { g.reportError('net.damage', e); }
      this._applyingNet = false;
      if (applied > 0) {
        let db = this._debt.get(d.from);
        if (!db || t - db.t > CREDIT_S) { db = { amount: 0, t }; this._debt.set(d.from, db); }
        db.amount += applied; db.t = t;
      }
      if (d.pl && p.alive) this._sendSever(d.pl, d.hi);     // non-lethal limb loss
    }
  }

  /** The local player lost a limb to the blade plane `pl` (absolute [nx, ny, nz, d]) at `hi`: tell everybody. */
  _sendSever(pl, hi) {
    this._broadcast({ t: 'sv', plane: planeWire(pl, hi), hit: hi });
    this._forceSnap = true;
  }

  // ================================================================== deaths / scoreboard
  _onKillEvent(e) {
    if (!this.inSession || !e || e.target !== this.game.player) return;
    const src = this._creditOf(e.source);
    const by = src && src.kind === 'remote' && this._playerById(src.id) ? src.id : null;
    const msg = { t: 'k', by };
    if (typeof e.type === 'string') msg.cause = e.type;
    const lc = this._lastCut;
    if (lc && this._clock - lc.t < 1) { msg.cause = 'cut'; msg.plane = planeWire(lc.plane, lc.hit); msg.hit = lc.hit; }
    this._lastCut = null;
    this._applyDeath(this.id, by, true);
    this._broadcast(msg);
    this._forceSnap = true;
    if (this.isHost) this._sendScore();
  }

  /** Attacker side: a blade of the local player crossed a remote (RemotePlayer.onCut) → plane rides on the damage message. */
  noteCut(remote, plane, owner, hit) {
    if (!this.inSession || !remote || !plane || this._creditOf(owner) !== this.game.player) return;
    let o = this._outDmg.get(remote.id);
    if (!o) { o = { amount: 0, type: 'cut' }; this._outDmg.set(remote.id, o); }
    const n = plane.normal;
    // on the wire the plane is relative to the hit point (exact anywhere in the world); absolute without a hit
    o.hi = hit && hit.center ? [r3(hit.center.x), r3(hit.center.y), r3(hit.center.z), r3(hit.radius || 0.5)] : null;
    o.pl = planeWire([n.x, n.y, n.z, plane.constant], o.hi);
  }

  /** Run the dismemberment policy on a remote's avatar (null-safe: game.sever / avatar may not exist). */
  _sever(r, plane, hit, owner, lethal) {
    const sv = live(this.game.sever);
    if (!sv || typeof sv.handleCut !== 'function' || !r) return null;
    const P = this._plane || (this._plane = new THREE.Plane());
    P.normal.set(plane[0], plane[1], plane[2]); P.constant = plane[3];
    const h = this._hit || (this._hit = { center: new THREE.Vector3(), radius: 0.5 });
    if (hit) { h.center.set(hit[0], hit[1], hit[2]); h.radius = hit[3]; } else { h.center.copy(r.center); h.radius = 0.6; }
    if (lethal) r.alive = false;            // handleCut treats dead combatants as a whole-body cut
    let res = null;
    try { res = sv.handleCut(r, r.avatar, P, owner, h) || null; } catch (e) { this.game.reportError('net.sever', e); }
    if (lethal) r.alive = true;             // r.kill() finishes the death
    return res;
  }

  _applySever(m) {
    const r = this.remoteById(m.id);
    if (r && r.alive) this._sever(r, m.plane, m.hit, null, false);
  }

  /** Book a death on the scoreboard (host: authoritative; guests: optimistic until the next 'sc'). */
  _applyDeath(victimId, byId, local = false, msg = null) {
    const v = this._playerById(victimId);
    if (!v) return;
    v.deaths++;
    const k = byId && byId !== victimId ? this._playerById(byId) : null;
    if (k) k.kills++;
    if (local) return;
    // remote victim: mark dead + let the mode show the kill
    const r = this.remoteById(victimId);
    if (r && r.alive) {
      const source = byId === this.id ? this.game.player : (byId && this.remoteById(byId)) || null;
      // a lethal cut: let the dismemberment system cut the body (victim-authoritative plane), else the normal death
      const cut = msg && msg.plane ? this._sever(r, msg.plane, msg.hit, source, true) : null;
      r.kill(!!cut);
      this.game.events.emit('kill', { target: r, source, type: 'net' });
    }
  }

  _sendScore() {
    if (!this.isHost) return;
    this._scoreT = 0;
    this._broadcast({ t: 'sc', players: this.players.map((p) => [p.id, p.kills, p.deaths]), time: r3(this.matchTime) });
  }

  /** Scoreboard rows onto the player list: [id, kills, deaths] or + [score, team, lives] (rule sets with teams). */
  _applyRows(rows) {
    for (let i = 0; i < rows.length; i++) {
      const row = rows[i], p = this._playerById(row[0]);
      if (!p) continue;
      p.kills = row[1]; p.deaths = row[2];
      if (row.length > 3) { p.score = row[3]; p.team = row[4]; p.lives = row[5]; }
    }
  }

  _applyScore(m) {
    this._applyRows(m.players);
    if (m.tm) this.match.tm = m.tm;
    if (this.match.active && !this.match.ended) this.matchTime = m.time;
  }

  _modePlayers() {
    return this.players.map((p) => ({ id: p.id, name: p.name, kills: p.kills, deaths: p.deaths, isLocal: !!p.isLocal, isHost: p.isHost }));
  }

  // ================================================================== match flow
  _resetMatch() {
    this.match.active = false; this.match.ended = false; this.matchTime = 0; this.match.md = null; this.match.tm = null;
    for (const p of this.players) { p.kills = 0; p.deaths = 0; }
  }

  /**
   * Host: start (or restart) the online match for everybody. OnlineMode.enter calls this on the host.
   * opts.md = optional match descriptor (protocol.js matchDesc: rules, arena POI, teams, hill, ring, pv): validated,
   * stored as match.md and sent along; a malformed descriptor is dropped (the match starts as plain ffa).
   */
  startMatch(opts = {}) {
    if (!this.isHost || this.state !== 'hosting') return false;
    const kw = Number.isFinite(opts.killsToWin) ? Math.max(1, Math.min(99, Math.round(opts.killsToWin))) : 5;
    const tl = Number.isFinite(opts.timeLimit) ? Math.max(30, Math.min(7200, opts.timeLimit)) : 360;
    this._resetMatch();
    this.match.active = true; this.match.killsToWin = kw; this.match.timeLimit = tl;
    const md = opts.md ? matchDesc({ ...opts.md, kw, tl }) : null;
    this.match.md = md;
    this._broadcast({ t: 'm', op: 'start', kw, tl, md: md || undefined });
    this._sendScore();
    return true;
  }

  _onMatchMsg(m) {
    if (this.state !== 'connected') return;
    if (m.op === 'start') {
      this._resetMatch();
      this.match.active = true; this.match.killsToWin = m.kw; this.match.timeLimit = m.tl; this.match.md = m.md || null;
      this._startOnlineMode();
    } else {
      this._applyRows(m.players);
      if (m.tm) this.match.tm = m.tm;
      this.match.ended = true; this.match.active = false;
      this._emitMatchEnd(this._modePlayers(), m.reason);
    }
  }

  _startOnlineMode() {
    const g = this.game, modes = live(g.modes);
    if (!modes || typeof modes.start !== 'function') return;
    try { const ui = live(g.ui); if (ui?.isMenuOpen?.()) ui.hideMenu?.(); } catch (e) { /* ui optional */ }
    try { modes.start('online', { fromNet: true, killsToWin: this.match.killsToWin, timeLimit: this.match.timeLimit, md: this.match.md }); } catch (e) { g.reportError('net.modes.start', e); }
  }

  /** Host: publish the world clock (time of day 0..1, seconds per day, weather / mood 0..7): 'w' now, `tod` in welcomes. */
  setClock(tod, ds = 1440, wx = 0) {
    if (!Number.isFinite(tod)) return;
    this.clock = { tod: r3(Math.max(0, Math.min(1, tod))), ds, wx };
    if (this.isHost && this.inSession) this._broadcast({ t: 'w', tod: this.clock.tod, ds, wx });
  }

  _endMatch(reason) {
    if (!this.isHost || this.match.ended) return;
    this.match.ended = true; this.match.active = false;
    this._broadcast({ t: 'm', op: 'end', kw: this.match.killsToWin, tl: this.match.timeLimit, players: this.players.map((p) => [p.id, p.kills, p.deaths]), reason });
    this._emitMatchEnd(this._modePlayers(), reason);
  }

  _emitMatchEnd(players, reason) {
    const g = this.game;
    g.events.emit('net:matchEnd', { players, reason });
    const cur = live(g.modes)?.current;
    if (cur && cur.id === 'online' && !cur.ended && typeof cur.endMatch === 'function') { try { cur.endMatch({ players, reason }); } catch (e) { g.reportError('net.endMatch', e); } }
  }

  _checkEnd(viaMode = true) {
    if (!this.isHost || !this.match.active || this.match.ended) return;
    let top = 0;
    for (const p of this.players) if (p.kills > top) top = p.kills;
    const cur = live(this.game.modes)?.current;
    if (top >= this.match.killsToWin) this._endMatch('kills');
    else if (this.matchTime >= this.match.timeLimit) this._endMatch('time');
    else if (viaMode && cur && cur.id === 'online' && cur.ended) this._endMatch('end');      // OnlineMode decided first
  }

  // ================================================================== world edits
  /**
   * Replicate a terrain edit made OUTSIDE a cast (casts replay themselves). Idempotent per (sender, n).
   * op: 'crater' {pos, radius, value=depth, flood} | 'raise' {pos, radius, value=height} | 'trench' {pos, to, radius=width, value=depth}
   *     | 'paint' {pos, radius, field:'scorch'|'wet'|'frozen'|'grass', value 0..1}
   * 'crater' follows WorldFX.crater: send the REQUESTED depth; every receiver applies the same dry-land clamp to its
   * own (identical, pre-edit) terrain as the sender's worldFX.crater did, so a blast never digs a pond on one peer
   * only. flood: true (a crater the sender dug below the water table: worldFX.crater(..., {flood: true}) or
   * terrain.crater directly) skips the clamp; on the wire it is a negative depth.
   */
  broadcastEdit(op, params = {}) {
    if (!this.inSession || typeof op !== 'string') return;
    const v = (p) => (p ? [r3(+p.x || 0), r3(+p.y || 0), r3(+p.z || 0)] : null);
    const pos = v(params.pos || params.position || params.center);
    if (!pos) return;
    let value = +params.value || 0;
    if (op === 'crater') { value = Math.max(0, Math.min(3, value)); if (params.flood && value > 0) value = -value; }
    this._broadcast({ t: 'e', n: ++this._editN, op, p: pos, q: v(params.to), r: +params.radius || 1, v: value, f: params.field || null });
  }

  _applyEdit(m) {
    const key = `${m.id}:${m.n}`;
    if (this._edits.has(key)) return;
    this._edits.add(key); this._editQ.push(key);
    if (this._editQ.length > 128) this._edits.delete(this._editQ.shift());
    const t = this.game.terrain;
    if (!t) return;
    const [x, , z] = m.p;
    switch (m.op) {
      case 'crater': {
        // negative depth = flood crater (no clamp); otherwise the dry-land clamp of WorldFX.crater (see broadcastEdit)
        let d = Math.min(3, Math.abs(m.v));
        const wf = live(this.game.worldFX);
        if (m.v >= 0 && wf && typeof wf.dryDepth === 'function' && t.inside?.(x, z)) d = wf.dryDepth(t, x, z, m.r, d);
        t.crater?.(x, z, m.r, Math.max(0, d), {});
        break;
      }
      case 'raise': t.raise?.(x, z, m.r, Math.max(-3, Math.min(3, m.v))); break;
      case 'trench': if (m.q) t.trench?.(x, z, m.q[0], m.q[2], Math.min(4, m.r), Math.max(0, Math.min(3, m.v))); break;
      case 'paint': if (m.f) t.paint?.(x, z, m.r, m.f, Math.max(0, Math.min(1, m.v)), 'max'); break;
      default: break;
    }
  }

  // ================================================================== frame
  update(dt) {
    const tNow = now();
    this._clock += dt;
    // remotes (interpolation, colliders, visuals) — also while offline nothing to do
    for (let i = 0; i < this.remotes.length; i++) {
      const r = this.remotes[i];
      try { r.update(dt, tNow); } catch (e) { this.game.reportError('net.remote', e); }
    }
    this.visuals.flush();
    if (this._welcomeWait && tNow > this._welcomeWait.deadline) {
      const w = this._welcomeWait; this._welcomeWait = null;
      w.reject(Object.assign(new Error('timeout'), { kind: 'timeout', netText: ERR.timeout }));
    }
    if (!this.inSession) return;
    this._flushDamage();
    this._applyIncomingDamage();
    // interest (self-throttle): own send tier by the nearest other player, re-evaluated at 2 Hz and at once after a
    // teleport; a teleport / death / respawn / limb loss sends one snapshot immediately
    const pl = this.game.player;
    if (pl) {
      if (this._lastAlive !== null && (pl.alive !== this._lastAlive || pl.position.distanceToSquared(this._lastPos) > JUMP2)) { this._forceSnap = true; this._tierT = 0; }
      this._lastAlive = pl.alive; this._lastPos.copy(pl.position);
    }
    this._tierT -= dt;
    if (this._tierT <= 0) { this._tierT = TIER_S; this._tier = this._ownTier(); }
    this.allies.update(dt);
    // snapshots: 20 Hz ticks, of which tier 1 / 2 use every 4th / 20th (5 / 1 Hz)
    this._snapAcc += dt;
    let due = this._forceSnap;
    if (this._snapAcc >= 1 / SNAP_HZ) {
      this._snapAcc = Math.min(this._snapAcc - 1 / SNAP_HZ, 1 / SNAP_HZ);
      if (!due) { if (++this._snapSkip >= SNAP_HZ / IM.hz[this._tier]) due = true; else this.selfGated++; }
    }
    if (due) {
      const force = this._forceSnap;
      this._forceSnap = false; this._snapSkip = 0;
      if (this.isHost ? this.players.length > 1 : true) this._sendSnapshot(force);
    }
    // ping / timeouts
    this._pingT -= dt;
    if (this._pingT <= 0) {
      this._pingT = PING_S;
      this._broadcast({ t: 'pi', ts: Math.round(tNow) });
      for (const [pid, p] of this._peers) {
        if (tNow - p.lastSeen < TIMEOUT_MS) continue;
        if (this.isHost) { this.transport?.drop(pid); this._removePlayer(pid, true); this._peers.delete(pid); } else { this._hostLost(); return; }
      }
    }
    // match clock + scoreboard
    if (this.match.active && !this.match.ended) {
      this.matchTime += dt;
      if (this.isHost) {
        this._scoreT += dt;
        if (this._scoreT >= SCORE_S) this._sendScore();
        this._checkEnd();
      }
    }
  }

  stats() {
    return {
      state: this.state, code: this.code, id: this.id, isHost: this.isHost, players: this.players.length, remotes: this.remotes.length,
      sent: this.sent, received: this.received, dropped: this.dropped, bytesOut: this.bytesOut, bytesIn: this.bytesIn, rtt: this.rtt,
      matchTime: this.matchTime, match: { ...this.match },
      // interest management: messages relayed by the host / withheld by its per-receiver gates / own snapshots and
      // ally states withheld by the self-throttle / far casts not replayed / host-owned enemy damage applied
      relayed: this.relayed, gated: this.gated, selfGated: this.selfGated, skippedCasts: this.skippedCasts, enemyDmg: this.enemyDmg, tier: this._tier,
    };
  }
}

