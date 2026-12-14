// Remote player = a Combatant (kind 'remote', team = its peer id → free-for-all) driven by network snapshots.
//
// - Snapshot interpolation: a small ring buffer of timestamped poses rendered `delay` ms behind the newest data
//   (sender clock mapped to the local clock with a jitter-tolerant offset estimate); short extrapolation, then hold.
//   The sender's rate varies with distance (interest tiers 20 / 5 / 1 Hz, protocol.js IM): the snapshot interval is
//   measured per remote, the delay is interpDelay(interval) (>= INTERP_MS) and a jump counts as a teleport only beyond
//   teleportDist(interval) (a broom at 20 m/s moves 4 m between two 5 Hz snapshots).
// - Snapshot poses: head / hands relative to the feet on the wire (protocol 3); `netPos` = the newest feet position
//   (interest decisions use it, not the delayed interpolated `position`); `spectator` (sp): hidden, no collider, no
//   damage, casts ignored (Net); `duelFlag` (df 0 / 1 / 2) is stored for the duel rules; `extras` (x) = small
//   validated per-player state for features (morph form, body scale, combat flags), null when absent.
// - Collision: kinematic capsule (COLLIDE.actor, owner {kind:'actorPart', combatant}) so spells, projectiles and
//   debris hit it; disabled while dead.
// - Visuals: the realistic avatar from game.avatars.create({preset, colors, name}) when available (retried
//   periodically, so it switches automatically once the character system is ready), else a cheap placeholder:
//   robed body (1 draw call per player) + head/hat/hands in shared InstancedMeshes (2 draw calls for everybody).
//   Japanese name tag + hp bar (canvas sprite, 1 draw call). Held weapon models follow the remote hands.
// - Damage: the VICTIM's machine is authoritative. damage() here only gives instant hit feedback and returns the
//   amount so WorldFX → net.onLocalDamage can tell the victim; hp/alive come from the victim's snapshots.
import * as THREE from 'three';
import { COLLIDE } from '../core/config.js';
import { RAPIER } from '../physics/Physics.js';
import { FLAT_AIM } from '../char/gripSpace.js';
import { teleportDist, interpDelay } from './protocol.js';

export const INTERP_MS = 100;         // render delay behind the newest snapshot at 20 Hz (minimum)
const EXTRAP_MS = 150;                // max extrapolation past the newest snapshot
const BUF = 12;                       // ring buffer size (20 Hz → 600 ms, 1 Hz → 12 s)
const GAP_MIN = 25, GAP_MAX = 2000;   // snapshot gaps (ms) used for the interval estimate / the teleport threshold
const MAX_REMOTES = 8;
const RADIUS = 0.28, HEIGHT = 1.7;

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const _m = new THREE.Matrix4(), _s = new THREE.Vector3(), _e = new THREE.Euler();
const _c = new THREE.Color();
const FWD = new THREE.Vector3(0, 0, -1);
const _aq = new THREE.Quaternion();
/** Def of a spell id, or null (no id, spells not ready, lookup error). Module scope: no per-frame closure. */
const defOf = (sp, id) => { if (!id || !sp || !sp.get) return null; try { return sp.get(id); } catch (e) { return null; } };
const SIDES = ['left', 'right'];
const live = (s) => (s && !s.__null ? s : null);

// ============================================================================================ shared visuals
/** Shared placeholder resources (one per game): robe geometry, instanced heads/hands/hats. */
export class RemoteVisuals {
  constructor(game) {
    this.game = game;
    this.scene = null;
    this.slots = new Array(MAX_REMOTES).fill(null);
  }
  init(scene) {
    this.scene = scene;
    this.robeGeo = makeRobeGeometry();
    this.robeMats = [];
    const sphere = new THREE.SphereGeometry(1, 12, 8);
    const skin = new THREE.MeshLambertMaterial({ color: 0xffffff });
    // per slot: head, left hand, right hand
    this.balls = new THREE.InstancedMesh(sphere, skin, MAX_REMOTES * 3);
    this.balls.frustumCulled = false;
    this.balls.count = MAX_REMOTES * 3;
    const hatGeo = new THREE.ConeGeometry(1, 1, 10, 1).translate(0, 0.5, 0);
    this.hats = new THREE.InstancedMesh(hatGeo, new THREE.MeshLambertMaterial({ color: 0xffffff }), MAX_REMOTES);
    this.hats.frustumCulled = false;
    this.hats.count = MAX_REMOTES;
    _m.makeScale(0, 0, 0);
    for (let i = 0; i < MAX_REMOTES * 3; i++) { this.balls.setMatrixAt(i, _m); this.balls.setColorAt(i, _c.set(0xe0b090)); }
    for (let i = 0; i < MAX_REMOTES; i++) { this.hats.setMatrixAt(i, _m); this.hats.setColorAt(i, _c.set(0x303050)); }
    this.balls.visible = this.hats.visible = false;
    scene.add(this.balls, this.hats);
  }
  alloc(rp) { const i = this.slots.indexOf(null); if (i >= 0) this.slots[i] = rp; return i; }
  free(i) {
    if (i < 0 || !this.balls) return;
    this.slots[i] = null;
    _m.makeScale(0, 0, 0);
    for (let k = 0; k < 3; k++) this.balls.setMatrixAt(i * 3 + k, _m);
    this.hats.setMatrixAt(i, _m);
    this.balls.instanceMatrix.needsUpdate = this.hats.instanceMatrix.needsUpdate = true;
  }
  /** Called once per frame after every remote wrote its instances. */
  flush() {
    if (!this.balls) return;
    // only remotes drawn with the placeholder need the instanced heads / hands / hats (2 draw calls)
    let any = false;
    for (let i = 0; i < this.slots.length; i++) { const r = this.slots[i]; if (r && !r.avatar) { any = true; break; } }
    this.balls.visible = this.hats.visible = any;
    if (!any) return;
    this.balls.instanceMatrix.needsUpdate = true; this.hats.instanceMatrix.needsUpdate = true;
    if (this.balls.instanceColor) this.balls.instanceColor.needsUpdate = true;
    if (this.hats.instanceColor) this.hats.instanceColor.needsUpdate = true;
  }
}

/** Robe: lathe from hem to neck (1.5 m tall), vertex colours with hem trim, belt and a front stole (shows facing). */
function makeRobeGeometry() {
  const pts = [[0.0, 0], [0.34, 0.0], [0.33, 0.12], [0.27, 0.6], [0.21, 0.95], [0.23, 1.2], [0.24, 1.36], [0.17, 1.45], [0.07, 1.5], [0.0, 1.5]]
    .map(([r, y]) => new THREE.Vector2(r, y));
  const g = new THREE.LatheGeometry(pts, 18);
  const pos = g.attributes.position, n = pos.count, col = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    const x = pos.getX(i), y = pos.getY(i), z = pos.getZ(i);
    let k = 1;                                                        // 1 = robe colour (multiplied by material colour)
    const front = z < 0 && Math.abs(x) < 0.09 && y > 0.15;             // lathe starts at +Z; robe faces −Z
    if (y < 0.13) k = 1.9;                                             // hem trim (brighter)
    else if (y > 0.9 && y < 1.0) k = 0.45;                             // belt
    else if (front) k = 1.7;                                           // stole
    col[i * 3] = col[i * 3 + 1] = col[i * 3 + 2] = Math.min(k, 1);
    if (k > 1) { col[i * 3] = 1; col[i * 3 + 1] = 0.85; col[i * 3 + 2] = 0.45; }   // gold trim
  }
  g.setAttribute('color', new THREE.BufferAttribute(col, 3));
  return g;
}

// ============================================================================================ name tag
function makeTag() {
  const canvas = document.createElement('canvas');
  canvas.width = 256; canvas.height = 72;
  const tex = new THREE.CanvasTexture(canvas);
  tex.colorSpace = THREE.SRGBColorSpace;
  const mat = new THREE.SpriteMaterial({ map: tex, transparent: true, depthWrite: false, fog: false });
  const sprite = new THREE.Sprite(mat);
  sprite.scale.set(0.72, 0.2, 1);
  sprite.renderOrder = 20;
  return { canvas, ctx: canvas.getContext('2d'), tex, sprite, name: null, hp: -1, alive: null };
}
function drawTag(tag, name, hp, maxHp, alive, color) {
  const c = tag.ctx, W = 256;
  c.clearRect(0, 0, W, 72);
  c.font = 'bold 30px sans-serif';
  c.textAlign = 'center'; c.textBaseline = 'middle';
  c.lineWidth = 6; c.strokeStyle = 'rgba(0,0,0,0.75)';
  c.strokeText(name, W / 2, 22, W - 12);
  c.fillStyle = alive ? '#ffffff' : '#9a9a9a';
  c.fillText(name, W / 2, 22, W - 12);
  const k = Math.max(0, Math.min(1, hp / (maxHp || 100)));
  c.fillStyle = 'rgba(0,0,0,0.6)'; c.fillRect(38, 48, 180, 14);
  c.fillStyle = k > 0.5 ? '#6fdc6f' : k > 0.25 ? '#f2c94c' : '#ff5a4a';
  c.fillRect(40, 50, 176 * k, 10);
  c.fillStyle = color; c.fillRect(38, 64, 180, 3);
  tag.tex.needsUpdate = true;
}

// ============================================================================================ hand stand-in
/** HandLike for spells.remoteCast (ctx.hand follows the remote's interpolated hand). */
class RemoteHand {
  constructor(side) {
    this.side = side; this.connected = true;
    this.pos = new THREE.Vector3(); this.quat = new THREE.Quaternion();
    this.aimPos = this.pos; this.aimQuat = this.quat; this.aimDir = new THREE.Vector3(0, 0, -1);
    this.vel = new THREE.Vector3(); this.speed = 0;
    this.trigger = { value: 0, pressed: false, active: false, fresh: false, held: 0 };
    this.grip = { value: 0, pressed: false, active: false, fresh: false, held: 0 };
    this.buttons = { trigger: this.trigger, grip: this.grip };
    this.root = null;
  }
  pastPosition(s, out) { return out.copy(this.pos); }
  haptic() {}
  resetHistory() {}
}

// ============================================================================================ RemotePlayer
let _colorIdx = 0;
const COLORS = [0x3a4f9a, 0x8a2f3a, 0x2f7a52, 0x6a3a8a, 0x9a6a2a, 0x2a7a8a, 0x7a7a2a, 0x5a5a5a];

export class RemotePlayer {
  constructor(net, info) {
    const game = this.game = net.game;
    this.net = net;
    // ---- Combatant interface
    this.kind = 'remote';
    this.id = info.id; this.peerId = info.id;
    this.name = info.name;
    this.team = info.id;
    this.isRemote = true;
    this.grabbable = false;
    this.alive = false;          // until the first snapshot arrives
    this.maxHp = 100; this.hp = 100;
    this.position = new THREE.Vector3();
    this.center = new THREE.Vector3();
    this.velocity = new THREE.Vector3();
    this.radius = RADIUS; this.height = HEIGHT; this.mass = 75;
    this.status = { burn: 0, frozen: 0, shock: 0, wet: 0, burnSource: null };
    this.invulnerable = false;
    this.ult = 0;
    this.loadout = { left: null, right: null };
    this.hands = { left: new RemoteHand('left'), right: new RemoteHand('right') };
    this.head = new THREE.Vector3(); this.headQuat = new THREE.Quaternion(); this.yaw = 0;
    this.avatarInfo = info.avatar || null;
    this.color = COLORS[_colorIdx++ % COLORS.length];
    this.colorCss = `#${new THREE.Color(this.color).getHexString()}`;
    // ---- snapshot buffer: [h7 l7 r7 f4 v3] per entry
    this.buf = []; for (let i = 0; i < BUF; i++) this.buf.push({ t: 0, n: 0, d: new Float32Array(28), tp: false });
    this.count = 0; this.head_i = -1; this.lastN = -1;
    this.offset = null;          // local clock - sender clock estimate (ms)
    this.lastRecv = 0;
    this.hasData = false;
    this.recvN = 0;              // snapshots accepted (tests / stats)
    this.netPos = new THREE.Vector3();   // newest snapshot's feet position (no interpolation delay)
    this.interval = 50;          // measured snapshot interval (ms, sender clock)
    this.delay = INTERP_MS;      // current interpolation delay (ms), eases toward interpDelay(interval)
    this._lastTs = -1;
    this.spectator = false; this.duelFlag = 0;
    /** Validated snapshot extras of this player ('s'.x, protocol.js EXTRAS: mf morph form, sc body scale, cx combat
     *  flags ...) or null. Never interpreted by the netcode: features read it. A new object per snapshot. */
    this.extras = null;
    this.grips = new Float32Array(4);
    // ---- physics
    this.body = null; this.collider = null;
    this.owner = { kind: 'actorPart', combatant: this, part: null };
    // ---- visuals
    this.avatar = null; this._avFail = 0; this._avRetry = 0;
    this.slot = -1; this.robe = null; this.tag = null;
    this.models = { left: null, right: null }; this.modelIds = { left: null, right: null }; this.modelHolders = { left: null, right: null };
    this._flash = 0;
    this._cut = false;           // died from a lethal cut: the sever system owns the body until respawn
    this._tagT = 0;
  }

  // ------------------------------------------------------------------ lifecycle
  init(scene) {
    const g = this.game, vis = this.net.visuals;
    this.scene = scene;
    try {
      const ph = g.physics;
      this.body = ph.createBody(RAPIER.RigidBodyDesc.kinematicPositionBased().setTranslation(0, -100, 0));
      const half = (HEIGHT - 2 * RADIUS) / 2;
      this.collider = ph.createCollider(RAPIER.ColliderDesc.capsule(half, RADIUS).setCollisionGroups(COLLIDE.actor), this.body, this.owner);
    } catch (e) { g.reportError('net.remote.body', e); }
    if (vis && vis.robeGeo) {
      this.slot = vis.alloc(this);
      const mat = new THREE.MeshLambertMaterial({ color: this.color, vertexColors: true, emissive: 0x000000 });
      this.robe = new THREE.Mesh(vis.robeGeo, mat);
      this.robe.visible = false;
      scene.add(this.robe);
      if (this.slot >= 0) {
        vis.balls.setColorAt(this.slot * 3, _c.set(0xe8b896));
        vis.balls.setColorAt(this.slot * 3 + 1, _c.set(0xe8b896));
        vis.balls.setColorAt(this.slot * 3 + 2, _c.set(0xe8b896));
        vis.hats.setColorAt(this.slot, _c.set(this.color).multiplyScalar(0.7));
      }
    }
    this.tag = makeTag();
    this.tag.sprite.visible = false;
    scene.add(this.tag.sprite);
    for (const side of ['left', 'right']) { const h = new THREE.Group(); h.visible = false; scene.add(h); this.modelHolders[side] = h; }
    this._tryAvatar();
  }

  dispose() {
    const g = this.game;
    try { if (this.body) g.physics.removeBody(this.body); } catch (e) { /* ignore */ }
    this.body = this.collider = null;
    if (this.robe) { this.robe.removeFromParent(); this.robe.material.dispose(); this.robe = null; }
    if (this.slot >= 0) { this.net.visuals.free(this.slot); this.slot = -1; }
    if (this.tag) { this.tag.sprite.removeFromParent(); this.tag.tex.dispose(); this.tag.sprite.material.dispose(); this.tag = null; }
    for (const side of ['left', 'right']) { this.modelHolders[side]?.removeFromParent(); this.modelHolders[side] = null; }
    this._dropAvatar();
    this.alive = false;
    this.disposed = true;
  }

  // ------------------------------------------------------------------ avatar
  _tryAvatar() {
    const g = this.game, av = live(g.avatars);
    if (this.avatar || this._avFail >= 3 || !av || typeof av.create !== 'function') return;
    let a = null;
    try {
      const info = this.avatarInfo || {};
      a = av.create({ preset: info.preset || undefined, colors: info.colors || undefined, name: this.name, seed: hash(this.id) });
    } catch (e) { this._avFail++; g.reportError('net.avatar.create', e); return; }
    if (!a || !a.root) return;
    this.avatar = a;
    try {
      if (!a.root.parent) this.scene.add(a.root);
      a.setVisible?.(this.alive);
    } catch (e) { g.reportError('net.avatar', e); }
    // held models move from the placeholder holders to the avatar's hands
    for (const side of ['left', 'right']) { if (this.models[side]) this._attachModel(side, this.models[side]); }
  }
  _dropAvatar() {
    const a = this.avatar;
    this.avatar = null;
    if (!a) return;
    try { if (typeof a.dispose === 'function') a.dispose(); else a.root?.removeFromParent(); } catch (e) { /* ignore */ }
  }
  /** Run an avatar call; a throwing avatar is dropped (placeholder takes over). */
  _av(fn) {
    try { fn(this.avatar); } catch (e) { this.game.reportError('net.avatar', e); this._avFail++; this._dropAvatar(); }
  }

  _attachModel(side, obj) {
    if (this.avatar && typeof this.avatar.attach === 'function') {
      this._av((a) => a.attach(side, obj));
      if (this.avatar) return;
    }
    this.modelHolders[side]?.add(obj);
  }

  /** Equip the held models of the remote's loadout (weapons etc. with a procedural model). */
  _syncModels() {
    const sp = live(this.game.spells);
    for (let k = 0; k < 2; k++) {
      const side = SIDES[k];
      // as the local HandView: a hand locked by a twoHanded def in the other hand shows nothing of its own, or a
      // second instance of that def's model when it has offhandModel (paired daggers, a pair of gauntlets)
      let id = this.loadout[side];
      const otherId = this.loadout[SIDES[1 - k]], od = defOf(sp, otherId), own = defOf(sp, id);
      if (od && od.twoHanded && !(own && own.twoHanded)) id = od.offhandModel && od.model ? otherId : null;
      if (id === this.modelIds[side]) continue;
      this.modelIds[side] = id;
      const old = this.models[side];
      if (old) { old.removeFromParent(); this.models[side] = null; }
      if (!id || !sp || typeof sp.modelInstance !== 'function') continue;
      let obj = null;
      try { obj = defOf(sp, id) ? sp.modelInstance(id) : null; } catch (e) { obj = null; }
      if (!obj) continue;
      const def = sp.get(id), off = def && def.modelOffset, L = side === 'left';
      // same placement as the local HandView: the left grip space is the mirror image of the right one
      // (pos.x / rot.y / rot.z mirrored), and def.mirrorLeft also mirrors the geometry (AIM_HOLD guns, bows, shields)
      if (off || (L && def.mirrorLeft)) {
        const holder = new THREE.Group();
        if (off && Array.isArray(off.pos)) { obj.position.fromArray(off.pos); if (L) obj.position.x = -obj.position.x; }
        if (off && Array.isArray(off.rot)) obj.rotation.set(off.rot[0], L ? -off.rot[1] : off.rot[1], L ? -off.rot[2] : off.rot[2]);
        if (L && def.mirrorLeft) obj.scale.x *= -1;
        holder.add(obj); obj = holder;
      }
      this.models[side] = obj;
      this._attachModel(side, obj);
    }
  }

  // ------------------------------------------------------------------ snapshots
  /** Push a validated snapshot (protocol 's'). nowMs = local performance.now(). Returns true for a teleport, a death
   *  or a respawn (the host relays such a snapshot past its rate gates). */
  push(s, nowMs) {
    if (s.n <= this.lastN && this.lastN - s.n < 1000) return false;     // stale / duplicate (allow sender restart)
    this.lastN = s.n;
    this.recvN++;
    // sender rate (interest tiers): interval estimate from the sender clock; forced snapshots right after a regular
    // one (teleport / death) do not count
    const gap = this._lastTs >= 0 ? s.ts - this._lastTs : -1;
    this._lastTs = s.ts;
    if (gap >= GAP_MIN && gap <= GAP_MAX * 2.5) this.interval += (Math.min(gap, GAP_MAX) - this.interval) * 0.5;
    // sender clock → local clock: track the minimum transit offset, drifting slowly upward
    const off = nowMs - s.ts;
    if (this.offset === null || off < this.offset || Math.abs(off - this.offset) > 2000) this.offset = off;
    else this.offset += (off - this.offset) * 0.02;
    const t = s.ts + this.offset;
    this.head_i = (this.head_i + 1) % BUF;
    const e = this.buf[this.head_i], d = e.d;
    e.t = t; e.n = s.n;
    // head / hands are relative to the feet on the wire
    const f = s.f;
    for (let i = 0; i < 7; i++) { d[i] = s.h[i]; d[7 + i] = s.l[i]; d[14 + i] = s.r[i]; }
    for (let i = 0; i < 3; i++) { d[i] += f[i]; d[7 + i] += f[i]; d[14 + i] += f[i]; }
    for (let i = 0; i < 4; i++) d[21 + i] = f[i];
    for (let i = 0; i < 3; i++) d[25 + i] = s.v[i];
    this.netPos.set(f[0], f[1], f[2]);
    // teleport detection (respawn / blink): no interpolation across it; the threshold follows the sender's rate
    if (this.count > 0) {
      const p = this.buf[(this.head_i + BUF - 1) % BUF].d;
      e.tp = Math.hypot(d[21] - p[21], d[22] - p[22], d[23] - p[23]) > teleportDist(Math.max(this.interval, Math.min(gap, GAP_MAX)));
    } else e.tp = true;
    this.count = Math.min(BUF, this.count + 1);
    this.lastRecv = nowMs;
    // discrete state: newest wins
    this.hp = s.hp; this.maxHp = s.mhp; this.invulnerable = !!s.iv; this.ult = s.u;
    this.spectator = s.sp === 1; this.duelFlag = s.df || 0;
    this.extras = s.x || null;
    const st = this.status; st.burn = s.st[0]; st.frozen = s.st[1]; st.shock = s.st[2]; st.wet = s.st[3];
    for (let i = 0; i < 4; i++) this.grips[i] = s.g[i];
    this.loadout.left = s.lo[0]; this.loadout.right = s.lo[1];
    if (!this.hasData) { this.alive = !!s.a; this.hasData = true; return true; }
    const was = this.alive;
    if (s.a && !this.alive) this._respawn();
    else if (!s.a && this.alive) this.kill();
    return e.tp || this.alive !== was;
  }

  /** Interpolate the buffer at local time rt into position/head/hands. */
  _sample(rt) {
    const n = this.count;
    if (!n) return;
    let newer = null, older = null;
    for (let k = 0; k < n; k++) {
      const e = this.buf[(this.head_i - k + BUF) % BUF];
      if (e.t > rt) newer = e;
      else { older = e; break; }
    }
    let a, b, f;
    if (older && newer) {
      a = older; b = newer;
      f = b.tp ? 1 : (rt - a.t) / Math.max(1, b.t - a.t);
    } else if (older) {           // past the newest snapshot: extrapolate a little with the velocity
      a = b = older;
      f = 0;
      const ex = Math.min(rt - older.t, EXTRAP_MS) / 1000;
      this._apply(a.d, b.d, 0, ex);
      return;
    } else { a = b = newer; f = 0; }  // older than everything: oldest known
    this._apply(a.d, b.d, Math.min(1, Math.max(0, f)), 0);
  }

  _apply(A, B, f, ex) {
    this.head.set(lerp(A, B, f, 0), lerp(A, B, f, 1), lerp(A, B, f, 2));
    this.headQuat.set(A[3], A[4], A[5], A[6]).slerp(_q2.set(B[3], B[4], B[5], B[6]), f);
    const L = this.hands.left, R = this.hands.right;
    L.pos.set(lerp(A, B, f, 7), lerp(A, B, f, 8), lerp(A, B, f, 9)); L.quat.set(A[10], A[11], A[12], A[13]).slerp(_q2.set(B[10], B[11], B[12], B[13]), f);
    R.pos.set(lerp(A, B, f, 14), lerp(A, B, f, 15), lerp(A, B, f, 16)); R.quat.set(A[17], A[18], A[19], A[20]).slerp(_q2.set(B[17], B[18], B[19], B[20]), f);
    this.position.set(lerp(A, B, f, 21), lerp(A, B, f, 22), lerp(A, B, f, 23));
    // yaw: shortest-arc lerp
    let dy = B[24] - A[24]; dy -= Math.round(dy / (Math.PI * 2)) * Math.PI * 2;
    this.yaw = A[24] + dy * f;
    this.velocity.set(lerp(A, B, f, 25), lerp(A, B, f, 26), lerp(A, B, f, 27));
    if (ex > 0) {
      this.position.addScaledVector(this.velocity, ex);
      this.head.addScaledVector(this.velocity, ex); L.pos.addScaledVector(this.velocity, ex); R.pos.addScaledVector(this.velocity, ex);
    }
    const sp = this.velocity.length();
    // the sent quat is a grip (XR, and flat senders send the grip a Touch controller aimed along the ray would
    // report): the ray is grip x FLAT_AIM, so remote beams and channels follow the sender's actual aim
    L.aimDir.copy(FWD).applyQuaternion(_aq.copy(L.quat).multiply(FLAT_AIM.left)); L.vel.copy(this.velocity); L.speed = sp;
    R.aimDir.copy(FWD).applyQuaternion(_aq.copy(R.quat).multiply(FLAT_AIM.right)); R.vel.copy(this.velocity); R.speed = sp;
    this.center.set(this.position.x, this.position.y + HEIGHT * 0.62, this.position.z);
  }

  // ------------------------------------------------------------------ frame
  update(dt, nowMs) {
    if (this._corpseAt > 0 && (this.game.time?.now ?? 0) >= this._corpseAt) {
      this._corpseAt = 0;
      const sev = this.game.sever;
      if (!this.alive && !this._cut && this.avatar && this.avatar.visible !== false && sev?.makeCorpse) this._av((a) => sev.makeCorpse(this, a, {}));
    }
    if (!this.hasData) return;
    this.delay += (interpDelay(this.interval) - this.delay) * Math.min(1, dt * 4);
    this._sample(nowMs - this.delay);
    const g = this.game;
    // hand buttons (for replays / visuals)
    const gr = this.grips;
    this.hands.left.trigger.value = gr[0]; this.hands.left.grip.value = gr[1];
    this.hands.right.trigger.value = gr[2]; this.hands.right.grip.value = gr[3];
    const hl = this.hands.left, hr = this.hands.right;
    hl.trigger.pressed = hl.trigger.value > 0.5; hl.grip.pressed = hl.grip.value > 0.5;
    hr.trigger.pressed = hr.trigger.value > 0.5; hr.grip.pressed = hr.grip.value > 0.5;
    // physics capsule
    if (this.body) {
      try {
        const solid = this.alive && !this.spectator;
        _v.set(this.position.x, this.position.y + HEIGHT * 0.5 + 0.02, this.position.z);
        if (solid) this.body.setNextKinematicTranslation(_v); else this.body.setTranslation(_v.set(0, -100, 0), false);
        if (this.collider && this.collider.isEnabled() !== solid) this.collider.setEnabled(solid);
      } catch (e) { /* body removed */ }
    }
    this._syncModels();
    // avatar retry (character system may finish loading later / still be a stub)
    if (!this.avatar && (this._avRetry -= dt) <= 0) { this._avRetry = 2; this._tryAvatar(); }
    if (this._flash > 0) this._flash = Math.max(0, this._flash - dt * 4);
    if (this.avatar) this._driveAvatar(dt); else this._drivePlaceholder();
    this._updateHolders();
    this._updateTag(dt);
  }

  _driveAvatar(dt) {
    const L = this.hands.left, R = this.hands.right, gr = this.grips, a = this.avatar;
    // inline try/catch instead of _av(closure): no per-frame allocation. A throwing avatar is dropped.
    try {
      // dead: never re-show the body (a lethal cut hid it and left flesh pieces; die() fades it out itself);
      // a spectator is hidden from the others
      if (this.spectator) a.setVisible?.(false);
      else if (this.alive) a.setVisible?.(true);
      if (this.alive || !this._cut) {
        a.setTransform?.(this.position, this.yaw);
        a.setVelocity?.(this.velocity);
        a.setHead?.(this.head, this.headQuat);
        a.setHandTargets?.(this.alive ? L : null, this.alive ? R : null);
        if (a.setFingerPose) { this._finger(a, 'left', gr[0], gr[1]); this._finger(a, 'right', gr[2], gr[3]); }
        if (a.setTint) a.setTint(0xff3020, this._flash * 0.6);
      }
    } catch (e) { this.game.reportError('net.avatar', e); this._avFail++; this._dropAvatar(); }
    if (this.robe) this.robe.visible = false;
    this._hideInstances();
  }

  _finger(a, side, tr, gp) {
    const held = !!this.models[side];
    if (held || gp > 0.3) { a.setFingerPose(side, 'grip', held ? 1 : gp); return; }
    // an entry with its own finger sign (rift: the two-finger sword sign while tracing) shows it, trigger or not
    const id = this.loadout ? this.loadout[side] : null;
    const fp = id ? this.game.spells?.get?.(id)?.fingerPose : null;
    if (fp) a.setFingerPose(side, fp, 1);
    else if (tr > 0.3) a.setFingerPose(side, 'cast', tr);
    else a.setFingerPose(side, 'relax', 1);
  }

  _hideInstances() {
    const vis = this.net.visuals;
    if (this.slot < 0 || !vis.balls) return;
    _m.makeScale(0, 0, 0);
    for (let k = 0; k < 3; k++) vis.balls.setMatrixAt(this.slot * 3 + k, _m);
    vis.hats.setMatrixAt(this.slot, _m);
  }

  _drivePlaceholder() {
    const vis = this.net.visuals, robe = this.robe;
    if (!robe || this.slot < 0) return;
    if (!this.alive || this.spectator) { robe.visible = false; this._hideInstances(); return; }
    robe.visible = true;
    // robe from the feet to just below the head (crouching squashes it)
    const top = Math.max(0.6, this.head.y - this.position.y - 0.16);
    robe.position.copy(this.position);
    robe.rotation.set(0, this.yaw, 0);
    robe.scale.set(1, Math.min(1.25, top / 1.5), 1);
    robe.material.emissive.setRGB(this._flash * 0.8, this._flash * 0.15, this._flash * 0.1);
    const b = vis.balls, base = this.slot * 3;
    _s.setScalar(0.115); _m.compose(this.head, this.headQuat, _s); b.setMatrixAt(base, _m);
    _s.setScalar(0.048);
    _m.compose(this.hands.left.pos, this.hands.left.quat, _s); b.setMatrixAt(base + 1, _m);
    _m.compose(this.hands.right.pos, this.hands.right.quat, _s); b.setMatrixAt(base + 2, _m);
    // pointed hat: slightly back on the head, following its tilt
    _v.set(0, 0.06, 0.02).applyQuaternion(this.headQuat).add(this.head);
    _e.setFromQuaternion(this.headQuat, 'YXZ'); _e.x *= 0.6; _e.z *= 0.6; _q.setFromEuler(_e);
    _s.set(0.17, 0.34, 0.17); _m.compose(_v, _q, _s); vis.hats.setMatrixAt(this.slot, _m);
  }

  _updateHolders() {
    for (let k = 0; k < 2; k++) {
      const side = SIDES[k];
      const h = this.modelHolders[side];
      if (!h) continue;
      const show = !this.avatar && this.alive && !this.spectator && !!this.models[side];
      h.visible = show;
      if (show) { h.position.copy(this.hands[side].pos); h.quaternion.copy(this.hands[side].quat); }
    }
  }

  _updateTag(dt) {
    const tag = this.tag;
    if (!tag) return;
    tag.sprite.visible = !this.spectator;
    tag.sprite.position.set(this.head.x, this.head.y + 0.42, this.head.z);
    this._tagT -= dt;
    const hp = Math.round(this.hp);
    if (tag.name !== this.name || tag.alive !== this.alive || (tag.hp !== hp && this._tagT <= 0)) {
      tag.name = this.name; tag.alive = this.alive; tag.hp = hp; this._tagT = 0.15;
      drawTag(tag, this.name, this.alive ? hp : 0, this.maxHp, this.alive, this.colorCss);
    }
  }

  // ------------------------------------------------------------------ Combatant interface
  getAimPoint(out) { return this.hasData ? out.copy(this.head).setY(this.head.y - 0.25) : out.copy(this.center); }

  /**
   * Local hit on this remote (prediction / feedback only; the victim applies the real damage). Returns the amount so
   * WorldFX forwards it to net.onLocalDamage. Emits 'damage' for hit markers and mode stats.
   */
  damage(amount, type = 'magic', source = null, point = null, dir = null, quiet = false) {
    if (!this.alive || this.invulnerable || this.spectator || !(amount > 0)) return 0;
    if (source && source.team === this.team && source !== this && !this.game.friendlyFire) return 0;
    if (!quiet) {
      this._flash = 1;
      if (this.avatar && this.avatar.hit) this._av((a) => a.hit(dir || _v2.set(0, 0, 0), Math.min(1, amount / 40)));
      this.game.events.emit('damage', { target: this, amount, type, source, point, predicted: true });
    }
    return amount;
  }
  /** Knockback is simulated by the victim's own machine (its replay of the cast). */
  applyImpulse() {}
  heal() {}
  addUlt() {}

  /** Blade crossed this remote on the local machine: the plane goes to the victim with the damage message. */
  onCut(plane, owner, hit) { this.net.noteCut(this, plane, owner, hit); }

  /** Death (from a death message or a snapshot). cut=true: the dismemberment system already took the body. */
  kill(cut = false) {
    if (!this.alive) return;
    this.alive = false; this.hp = 0;
    this._cut = !!cut;
    if (cut) { /* sever.handleCut hid / cut the avatar */ }
    else if (this.avatar && this.avatar.die) {
      this._av((a) => a.die());
      // gore G7: a cut during the fall slices the body; after it the body becomes a local cuttable corpse
      const sev = this.game.sever;
      if (sev && !sev.__null && typeof sev.noteDying === 'function') { sev.noteDying(this, this.avatar); this._corpseAt = (this.game.time?.now ?? 0) + 1.2; }
    }
    else if (this.avatar) this._av((a) => a.setVisible?.(false));
    for (const side of ['left', 'right']) if (this.modelHolders[side]) this.modelHolders[side].visible = false;
  }

  _respawn() {
    this.alive = true; this._cut = false; this._corpseAt = 0;
    this.count = Math.min(this.count, 1);   // keep only the newest pose: no interpolation from the death spot
    if (this.avatar) {
      if (typeof this.avatar.respawn === 'function') this._av((a) => a.respawn());
      else { this._dropAvatar(); this._avFail = 0; this._tryAvatar(); }
    }
  }
}

function lerp(A, B, f, i) { return A[i] + (B[i] - A[i]) * f; }

function hash(s) { let h = 2166136261; for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); } return h >>> 0; }
