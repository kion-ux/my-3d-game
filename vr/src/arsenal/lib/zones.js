// H2 — spell zones: domes, pools, fog, whirls, walls of sound ... a volume with a membership set and callbacks.
//
//   zone(ctx, spec) -> z        call INSIDE execute (every peer runs its own copy; effects follow the authority rules
//                               of the helpers you call: applyStatus / setTimeScale skip what this machine does not own)
//   spec: { key (default def id), cap (per key + owner, default 4), life (s, default 8), pos (Vector3 | [x,y,z]),
//           radius (m, default 3), height (m, default 3; shape 'cylinder': from pos.y - 1 to pos.y + height),
//           shape: 'cylinder' | 'sphere' (default cylinder), tags: ['slow' | 'light' | 'dark' | 'fog' | ...],
//           tick (s between membership updates, default 0.1), who: { owner = true, hostiles = true, friends = true },
//           move(z, dt) (moves z.pos each frame), onEnter(z, c), onTick(z, dt, members) (every tick; dt = tick time),
//           onFrame(z, dt), onExit(z, c), onEnd(z, reason),
//           mesh: 'dome' | 'disc' | 'column' | null (one shared transparent mesh from a pool of 8, no draw when null),
//           color (css / hex), opacity (0.18), data }
//   z: { key, owner, ctx (fxCtx: authority-aware kit ctx), pos, radius, height, shape, tags, age, life, alive, data,
//        members (array of combatants inside, reused), has(c), contains(point, pad = 0), kill(reason = 'killed') }
//   zonesAt(game, pos, tag = null) -> the newest live zone containing pos (with that tag) or null
//   forEachZone(game, tag, cb(z)) -> count      zoneCount(game, key = null) -> count
//   endZones(game, key = null, owner = null)    ends matching zones (reason 'clear')
// Caps: 8 live zones in total (the oldest is ended with reason 'evicted'), `cap` per key + owner. Membership runs at
// 1 / tick Hz (default 10 Hz) over game.combatants(); onExit is called for every member when a zone ends. Zones end
// with their life, on mode start / end, world reset and spells.clear (reason 'clear').
import * as THREE from 'three';
import { rt, rtIf } from './spellrt.js';
import { fxCtx } from './core.js';

export const ZONE_CAP = 8;
const MESHES = 8;

class Zone {
  constructor(sys, ctx, spec) {
    this.sys = sys;
    this.ctx = ctx._fx || !ctx.state ? ctx : fxCtx(ctx);
    this.game = ctx.game;
    this.owner = ctx.owner || null;
    this.key = spec.key || ctx.def?.id || 'zone';
    this.spec = spec;
    this.pos = new THREE.Vector3();
    if (spec.pos) { if (Array.isArray(spec.pos)) this.pos.fromArray(spec.pos); else this.pos.copy(spec.pos); }
    this.radius = spec.radius ?? 3; this.height = spec.height ?? 3; this.shape = spec.shape || 'cylinder';
    this.tags = spec.tags || [];
    this.tick = spec.tick ?? 0.1; this._tickT = 0;
    this.age = 0; this.life = spec.life ?? 8; this.alive = true;
    this.data = spec.data || {};
    this.members = []; this._seen = 0;      // stamp per membership pass
    this.mesh = null;
    const w = spec.who || {};
    this.wOwner = w.owner !== false; this.wHost = w.hostiles !== false; this.wFriend = w.friends !== false;
  }
  has(c) { return this.members.indexOf(c) >= 0; }
  /** Is a point inside (pad grows the volume)? */
  contains(p, pad = 0) { return inZone(this, p, pad); }
  kill(reason = 'killed') { this.sys.end(this, reason); }
}

/** Pure membership test (unit tested): z { pos, radius, height, shape }. */
export function inZone(z, p, pad = 0) {
  const dx = p.x - z.pos.x, dz = p.z - z.pos.z, r = z.radius + pad;
  if (z.shape === 'sphere') { const dy = p.y - z.pos.y; return dx * dx + dy * dy + dz * dz <= r * r; }
  if (dx * dx + dz * dz > r * r) return false;
  return p.y >= z.pos.y - 1 - pad && p.y <= z.pos.y + z.height + pad;
}

class ZoneSystem {
  constructor(game) {
    this.name = 'zones';
    this.game = game;
    this.list = [];
    this.meshes = null;      // pool (lazy)
    this.stamp = 0;
  }
  active() { return this.list.length > 0; }

  _meshPool() {
    if (this.meshes) return this.meshes;
    this.meshes = [];
    const scene = this.game.scene;
    if (!scene) return this.meshes;
    const geo = {
      dome: new THREE.SphereGeometry(1, 28, 12, 0, Math.PI * 2, 0, Math.PI / 2),
      disc: new THREE.CircleGeometry(1, 36).rotateX(-Math.PI / 2),
      column: new THREE.CylinderGeometry(1, 1, 1, 28, 1, true).translate(0, 0.5, 0),
    };
    this.geo = geo;
    for (let i = 0; i < MESHES; i++) {
      const m = new THREE.Mesh(geo.dome, new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.18, depthWrite: false, side: THREE.DoubleSide, fog: true }));
      m.visible = false; m.renderOrder = 3; m.frustumCulled = true; m.matrixAutoUpdate = true; m.name = 'spell-zone';
      m.userData.free = true;
      scene.add(m);
      this.meshes.push(m);
    }
    return this.meshes;
  }

  spawn(ctx, spec) {
    const z = new Zone(this, ctx, spec);
    const cap = spec.cap ?? 4;
    let n = 0, oldest = null;
    for (const x of this.list) if (x.key === z.key && x.owner === z.owner) { n++; if (!oldest || x.age > oldest.age) oldest = x; }
    if (n >= cap && oldest) this.end(oldest, 'evicted');
    if (this.list.length >= ZONE_CAP) { let o = this.list[0]; for (const x of this.list) if (x.age > o.age) o = x; this.end(o, 'evicted'); }
    if (spec.mesh) {
      const pool = this._meshPool();
      const m = pool.find((x) => x.userData.free);
      if (m) {
        m.userData.free = false;
        m.geometry = this.geo[spec.mesh] || this.geo.dome;
        m.material.color.set(spec.color ?? '#9fe8ff');
        m.material.opacity = spec.opacity ?? 0.18;
        m.userData.base = m.material.opacity;
        z.mesh = m; this._placeMesh(z); m.visible = true;
      }
    }
    this.list.push(z);
    this._members(z);                         // immediate first pass (enter callbacks this frame)
    return z;
  }

  _placeMesh(z) {
    const m = z.mesh; if (!m) return;
    const kind = z.spec.mesh;
    m.position.copy(z.pos);
    if (kind === 'disc') { m.position.y += 0.06; m.scale.set(z.radius, 1, z.radius); }
    else if (kind === 'column') { m.position.y -= 0.2; m.scale.set(z.radius, z.height + 0.2, z.radius); }
    else m.scale.set(z.radius, z.shape === 'sphere' ? z.radius : Math.max(0.5, Math.min(z.radius, z.height)), z.radius);
    // fade in 0.3 s / out over the last 0.5 s
    const k = Math.min(1, z.age / 0.3, (z.life - z.age) / 0.5);
    m.material.opacity = (m.userData.base ?? 0.18) * Math.max(0, k);
  }

  _members(z) {
    const g = this.game, s = ++this.stamp, M = z.members, o = z.owner;
    const list = g.combatants ? g.combatants() : [];
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (!c.alive) continue;
      const allow = c === o ? z.wOwner : (o && g.isHostile?.(o, c)) ? z.wHost : z.wFriend;
      if (!allow || !inZone(z, c.position, c.radius || 0.3)) continue;
      c._zs = s;
      if (M.indexOf(c) < 0) { M.push(c); try { z.spec.onEnter?.(z, c); } catch (e) { g.reportError?.(`zone ${z.key}.onEnter`, e); } }
    }
    for (let i = M.length - 1; i >= 0; i--) {
      const c = M[i];
      if (c._zs === s) continue;
      M[i] = M[M.length - 1]; M.pop();
      try { z.spec.onExit?.(z, c); } catch (e) { g.reportError?.(`zone ${z.key}.onExit`, e); }
    }
  }

  update(dt) {
    const L = this.list, g = this.game;
    for (let i = L.length - 1; i >= 0; i--) {
      const z = L[i];
      if (!z || !z.alive) continue;
      z.age += dt;
      if (z.age >= z.life) { this.end(z, 'expired'); continue; }
      try {
        z.spec.move?.(z, dt);
        z._tickT -= dt;
        if (z._tickT <= 0) {
          const step = z.tick;
          z._tickT += step; if (z._tickT < 0) z._tickT = 0;
          this._members(z);
          z.spec.onTick?.(z, step, z.members);
        }
        z.spec.onFrame?.(z, dt);
      } catch (e) { g.reportError?.(`zone ${z.key}`, e); this.end(z, 'error'); continue; }
      if (z.mesh) this._placeMesh(z);
    }
  }

  end(z, reason) {
    if (!z.alive) return;
    z.alive = false;
    const i = this.list.indexOf(z); if (i >= 0) this.list.splice(i, 1);
    const g = this.game;
    for (const c of z.members) { try { z.spec.onExit?.(z, c); } catch (e) { g.reportError?.(`zone ${z.key}.onExit`, e); } }
    z.members.length = 0;
    try { z.spec.onEnd?.(z, reason); } catch (e) { g.reportError?.(`zone ${z.key}.onEnd`, e); }
    if (z.mesh) { z.mesh.visible = false; z.mesh.userData.free = true; z.mesh = null; }
  }
  clear(reason) { for (const z of this.list.slice()) this.end(z, reason === 'mode' || reason === 'world' || reason === 'effects' ? 'clear' : reason); }
  forget(c) { for (const z of this.list) { const i = z.members.indexOf(c); if (i >= 0) { z.members.splice(i, 1); try { z.spec.onExit?.(z, c); } catch (e) { /* ignore */ } } } }
}

function sysOf(game) { const r = rt(game); return r.get('zones') || r.add('zones', new ZoneSystem(game)); }

export function zone(ctx, spec = {}) {
  const game = ctx.game;
  const z = sysOf(game).spawn(ctx, spec);
  rt(game).ensure();
  return z;
}

export function zonesAt(game, pos, tag = null) {
  const s = rtIf(game)?.get('zones');
  if (!s) return null;
  const L = s.list;
  for (let i = L.length - 1; i >= 0; i--) {
    const z = L[i];
    if (!z.alive || (tag && z.tags.indexOf(tag) < 0)) continue;
    if (inZone(z, pos)) return z;
  }
  return null;
}
export function forEachZone(game, tag, cb) {
  const s = rtIf(game)?.get('zones');
  if (!s) return 0;
  let n = 0;
  for (const z of s.list) { if (!z.alive || (tag && z.tags.indexOf(tag) < 0)) continue; n++; if (cb(z) === false) break; }
  return n;
}
export function zoneCount(game, key = null) {
  const s = rtIf(game)?.get('zones');
  if (!s) return 0;
  let n = 0; for (const z of s.list) if (z.alive && (!key || z.key === key)) n++;
  return n;
}
export function endZones(game, key = null, owner = null) {
  const s = rtIf(game)?.get('zones');
  if (!s) return;
  for (const z of s.list.slice()) if ((!key || z.key === key) && (!owner || z.owner === owner)) s.end(z, 'clear');
}
