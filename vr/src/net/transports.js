// Network transports for the star topology (host = hub). Both expose the same small interface:
//
//   t.onConnect(peerId)            host: a guest's channel opened
//   t.onData(peerId, string)       a message arrived (raw string; Net validates it)
//   t.onDisconnect(peerId)         a channel closed (guest side: peerId = host id)
//   t.onError(kind, err)           kind: 'taken' | 'unavailable' | 'p2p' (join: connect timeout) | 'network' | 'browser' | 'fatal'
//   await t.host(code) -> myId     become the host of a room (id = hostPeerId(code))
//   await t.join(code) -> myId     connect to the host of a room
//   t.send(peerId, string)         t.drop(peerId) (host: kick a guest)   t.close()
//
// PeerTransport: PeerJS 1.5 + the public PeerJS cloud broker (WebRTC data channels, 'raw' serialization so Net
// controls encoding and can size-check before parsing). LoopbackTransport: BroadcastChannel between tabs of
// one browser (URL ?net=loop) for automated tests; ?netlag=ms adds artificial one-way latency.
import { hostPeerId } from './protocol.js';

const rid = () => Math.random().toString(36).slice(2, 10) + Math.random().toString(36).slice(2, 6);

class BaseTransport {
  constructor() {
    this.onConnect = () => {}; this.onData = () => {}; this.onDisconnect = () => {}; this.onError = () => {};
    this.id = null; this.isHost = false; this.closed = false;
  }
}

// =====================================================================================================
// Loopback (BroadcastChannel)
// =====================================================================================================
export class LoopbackTransport extends BaseTransport {
  constructor(opts = {}) {
    super();
    this.lag = Math.max(0, Math.min(1000, +opts.lag || 0));
    this.ch = null;
    this.peers = new Set();
    this.hostId = null;
  }

  _open(code) {
    if (typeof BroadcastChannel === 'undefined') throw Object.assign(new Error('BroadcastChannel unsupported'), { kind: 'browser' });
    this.ch = new BroadcastChannel(`mfracta-loop-${code}`);
    this.ch.onmessage = (ev) => {
      const m = ev.data;
      if (this.closed || !m || typeof m !== 'object' || typeof m.from !== 'string') return;
      if (m.to !== this.id && !(this._probeId && m.to === this._probeId)) return;
      if (this.lag > 0) setTimeout(() => this._recv(m), this.lag); else this._recv(m);
    };
  }

  _post(to, kind, data, from = this.id) {
    if (this.closed || !this.ch) return;
    try { this.ch.postMessage({ to, from, kind, data }); } catch (e) { /* channel closed */ }
  }

  _recv(m) {
    if (this.closed) return;
    switch (m.kind) {
      case 'probe': if (this.isHost && !this._probeId) this._post(m.from, 'here'); break;
      case 'here': if (this._probeWait) this._probeWait(); break;
      case 'connect':
        if (!this.isHost) return;
        if (!this.peers.has(m.from)) { this.peers.add(m.from); this._post(m.from, 'accept'); this.onConnect(m.from); }
        break;
      case 'accept': if (this._acceptWait) this._acceptWait(); break;
      case 'data':
        if (typeof m.data === 'string' && (this.isHost ? this.peers.has(m.from) : m.from === this.hostId)) this.onData(m.from, m.data);
        break;
      case 'close':
        if (this.isHost ? this.peers.delete(m.from) : m.from === this.hostId) this.onDisconnect(m.from);
        break;
      default: break;
    }
  }

  async host(code) {
    this.isHost = true;
    this.id = hostPeerId(code);
    this._open(code);
    // a host already owns this code? probe it first (like PeerJS 'unavailable-id')
    const taken = await new Promise((resolve) => {
      this._probeId = `probe-${rid()}`;
      const done = (v) => { clearTimeout(t); this._probeWait = null; this._probeId = null; resolve(v); };
      const t = setTimeout(() => done(false), 250 + this.lag * 2);
      this._probeWait = () => done(true);
      this._post(this.id, 'probe', null, this._probeId);
    });
    if (taken) { this.close(); throw Object.assign(new Error('room code taken'), { kind: 'taken' }); }
    return this.id;
  }

  async join(code) {
    this.isHost = false;
    this.id = `loop-${rid()}`;
    this.hostId = hostPeerId(code);
    this._open(code);
    await new Promise((resolve, reject) => {
      let tries = 0;
      const iv = setInterval(() => {
        if (this.closed) { clearInterval(iv); reject(Object.assign(new Error('closed'), { kind: 'fatal' })); return; }
        if (++tries > 12) { clearInterval(iv); this._acceptWait = null; reject(Object.assign(new Error('room not found'), { kind: 'unavailable' })); return; }
        this._post(this.hostId, 'connect');
      }, 250);
      this._acceptWait = () => { clearInterval(iv); this._acceptWait = null; resolve(); };
      this._post(this.hostId, 'connect');
    });
    return this.id;
  }

  send(peerId, str) { this._post(peerId, 'data', str); }
  drop(peerId) { if (this.peers.delete(peerId)) this._post(peerId, 'close'); }

  close() {
    if (this.closed) return;
    if (this.isHost) for (const p of this.peers) this._post(p, 'close');
    else if (this.hostId) this._post(this.hostId, 'close');
    this.closed = true;
    this.peers.clear();
    try { this.ch?.close(); } catch (e) { /* ignore */ }
    this.ch = null;
  }
}

// =====================================================================================================
// PeerJS (WebRTC) — public cloud broker
// =====================================================================================================
const PEER_OPTS = { debug: 1 };
const CONN_OPTS = { reliable: true, serialization: 'raw' };

export class PeerTransport extends BaseTransport {
  constructor() {
    super();
    this.peer = null;
    this.conns = new Map();      // peerId -> DataConnection (host: guests; guest: the host)
    this.hostId = null;
  }

  async _peer(id) {
    let Peer;
    try { Peer = (await import('peerjs')).Peer; } catch (e) { throw Object.assign(new Error('peerjs failed to load'), { kind: 'network' }); }
    return new Promise((resolve, reject) => {
      let settled = false;
      const peer = id ? new Peer(id, PEER_OPTS) : new Peer(PEER_OPTS);
      this.peer = peer;
      const timer = setTimeout(() => { if (!settled) { settled = true; reject(Object.assign(new Error('broker timeout'), { kind: 'network' })); } }, 15000);
      peer.on('open', (myId) => { if (settled) return; settled = true; clearTimeout(timer); resolve(myId); });
      peer.on('error', (err) => {
        const kind = mapPeerError(err?.type);
        if (!settled) { settled = true; clearTimeout(timer); reject(Object.assign(new Error(err?.message || String(err?.type)), { kind })); return; }
        // after open: a failed connect to the host is reported here too
        this.onError(kind, err);
      });
      // keep accepting joins when the signalling socket drops (existing data channels keep working)
      peer.on('disconnected', () => { if (!this.closed && this.isHost) { try { peer.reconnect(); } catch (e) { /* ignore */ } } });
    });
  }

  _wire(conn) {
    const pid = conn.peer;
    conn.on('data', (d) => { if (typeof d === 'string' && !this.closed) this.onData(pid, d); });
    conn.on('close', () => { if (this.conns.get(pid) === conn) { this.conns.delete(pid); if (!this.closed) this.onDisconnect(pid); } });
    conn.on('error', () => { /* followed by close */ });
  }

  async host(code) {
    this.isHost = true;
    this.id = await this._peer(hostPeerId(code));
    this.peer.on('connection', (conn) => {
      if (this.closed) { try { conn.close(); } catch (e) { /* ignore */ } return; }
      if (conn.serialization !== 'raw') { setTimeout(() => { try { conn.close(); } catch (e) { /* ignore */ } }, 0); return; }
      conn.on('open', () => {
        const old = this.conns.get(conn.peer);
        if (old && old !== conn) { try { old.close(); } catch (e) { /* ignore */ } }
        this.conns.set(conn.peer, conn);
        this._wire(conn);
        this.onConnect(conn.peer);
      });
    });
    return this.id;
  }

  async join(code) {
    this.isHost = false;
    this.hostId = hostPeerId(code);
    this.id = await this._peer(null);
    await new Promise((resolve, reject) => {
      let settled = false;
      const conn = this.peer.connect(this.hostId, CONN_OPTS);
      const fail = (kind, msg) => { if (settled) return; settled = true; clearTimeout(timer); this.onError = prevErr; reject(Object.assign(new Error(msg), { kind })); };
      // broker + host reachable but no data channel (strict NAT / firewall): not a wrong code
      const timer = setTimeout(() => fail('p2p', 'connect timeout'), 15000);
      const prevErr = this.onError;
      this.onError = (kind, err) => { if (!settled) fail(kind, err?.message || kind); else prevErr(kind, err); };
      conn.on('open', () => {
        if (settled) return;
        settled = true; clearTimeout(timer); this.onError = prevErr;
        this.conns.set(this.hostId, conn);
        this._wire(conn);
        resolve();
      });
    });
    return this.id;
  }

  send(peerId, str) {
    const c = this.conns.get(peerId);
    if (!c || !c.open) return;
    try { c.send(str); } catch (e) { /* buffer full / closing: drop (snapshots are disposable; reliable ones re-sent by state) */ }
  }
  drop(peerId) { const c = this.conns.get(peerId); if (c) { this.conns.delete(peerId); try { c.close(); } catch (e) { /* ignore */ } } }

  close() {
    if (this.closed) return;
    this.closed = true;
    for (const c of this.conns.values()) { try { c.close(); } catch (e) { /* ignore */ } }
    this.conns.clear();
    try { this.peer?.destroy(); } catch (e) { /* ignore */ }
    this.peer = null;
  }
}

function mapPeerError(type) {
  switch (type) {
    case 'unavailable-id': return 'taken';
    case 'peer-unavailable': return 'unavailable';
    case 'browser-incompatible': return 'browser';
    case 'network': case 'server-error': case 'socket-error': case 'socket-closed': case 'disconnected': case 'ssl-unavailable': return 'network';
    default: return 'fatal';
  }
}

export function createTransport(kind, opts) { return kind === 'loop' ? new LoopbackTransport(opts) : new PeerTransport(opts); }
