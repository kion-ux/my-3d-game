// Short-lived magic effect entities drawn through MagicFX (pooled, allocation-free per frame):
//   bolt(from, to, color, width, life, branches)       jagged flickering lightning
//   marker(pos, radius, color, life) -> handle          terrain-hugging glowing ring + orbiting motes
//   streak(origin, dir, opts)                           wind / speed lines that fly forward
//   delayedBlast(point, delay, opts, owner, authority) telegraphed area blast (kit.area with delay)
//   add(entity)                                         generic: entity.update(dt) -> false when finished
import * as THREE from 'three';
import { clamp01 } from '../core/math.js';
import { areaNow } from './kit.js';
import { groundGlow } from './MagicFX.js';

const _d = new THREE.Vector3(), _u = new THREE.Vector3(), _w = new THREE.Vector3(), _p = new THREE.Vector3();
const _c = new THREE.Color();
const MAXP = 48;
const _pts = new Float32Array(MAXP * 3);
const _off = new Float32Array(MAXP * 2);

class Bolt {
  constructor() { this.from = new THREE.Vector3(); this.to = new THREE.Vector3(); this.color = new THREE.Color(); this.alive = false; }
}
class Marker {
  constructor() { this.pos = new THREE.Vector3(); this.color = new THREE.Color(); this.alive = false; this.radius = 1; this.life = 1; this.age = 0; this.killAge = -1; }
  kill() { if (this.alive && this.killAge < 0) this.killAge = this.age; }
}
class Streak {
  constructor() { this.pos = new THREE.Vector3(); this.dir = new THREE.Vector3(); this.side = new THREE.Vector3(); this.color = new THREE.Color(); this.alive = false; }
}
class Delayed {
  constructor() { this.pos = new THREE.Vector3(); this.opts = {}; this.alive = false; this.marker = null; }
}

export class Effects {
  constructor(spells) {
    this.spells = spells;
    this.game = spells.game;
    this.bolts = Array.from({ length: 40 }, () => new Bolt());
    this.markers = Array.from({ length: 16 }, () => new Marker());
    this.streaks = Array.from({ length: 64 }, () => new Streak());
    this.delayed = Array.from({ length: 16 }, () => new Delayed());
    this.list = [];
  }

  bolt(from, to, color, width = 0.05, life = 0.16, branches = 2) {
    const b = this.bolts.find((x) => !x.alive) || this.bolts[(Math.random() * this.bolts.length) | 0];
    b.alive = true; b.from.copy(from); b.to.copy(to); b.color.copy(color); b.width = width; b.life = life; b.age = 0; b.branches = branches;
    return b;
  }

  marker(pos, radius, color, life = 1) {
    const m = this.markers.find((x) => !x.alive) || this.markers[0];
    m.alive = true; m.pos.copy(pos); m.radius = radius; m.life = life; m.age = 0; m.killAge = -1;
    if (color && color.isColor) m.color.copy(color); else m.color.set(color ?? '#ffffff');
    return m;
  }

  /** Speed/wind line: flies along dir at opts.speed for opts.life, curling by opts.curl. */
  streak(origin, dir, opts = {}) {
    const s = this.streaks.find((x) => !x.alive);
    if (!s) return null;
    s.alive = true; s.pos.copy(origin); s.dir.copy(dir).normalize();
    s.side.set(-s.dir.z, 0, s.dir.x); if (s.side.lengthSq() < 1e-4) s.side.set(1, 0, 0); s.side.normalize();
    s.speed = opts.speed ?? 20; s.life = opts.life ?? 0.35; s.age = 0; s.len = opts.length ?? 2; s.width = opts.width ?? 0.035;
    s.curl = opts.curl ?? 0; s.phase = Math.random() * 6.28;
    if (opts.color && opts.color.isColor) s.color.copy(opts.color); else s.color.set(opts.color ?? '#dff8ee');
    return s;
  }

  delayedBlast(point, delay, opts, owner, authority) {
    const d = this.delayed.find((x) => !x.alive);
    if (!d) { areaNow(this.game, owner, authority, point, opts); return; }
    d.alive = true; d.pos.copy(point); d.t = delay; d.owner = owner; d.authority = authority;
    Object.assign(d.opts, opts); d.opts.delay = 0;
    _c.set(opts.color ?? '#ff5040');
    d.marker = opts.telegraph === false ? null : this.marker(point, opts.radius ?? 3, _c, delay + 0.2);
    if (opts.telegraph !== false) this.game.vfx?.telegraph?.(point, opts.radius ?? 3, delay, _c.getHex());
  }

  add(entity) { this.list.push(entity); return entity; }

  clear() {
    for (const b of this.bolts) b.alive = false;
    for (const m of this.markers) m.alive = false;
    for (const s of this.streaks) s.alive = false;
    for (const d of this.delayed) d.alive = false;
    for (const e of this.list) e.dispose?.();
    this.list.length = 0;
  }

  update(dt) {
    const fx = this.spells.fx, rib = fx.ribbons, gl = fx.glows;
    for (const b of this.bolts) if (b.alive) { b.age += dt; if (b.age >= b.life) b.alive = false; else this._drawBolt(b, rib, gl); }
    for (const m of this.markers) if (m.alive) { m.age += dt; if (m.age >= m.life || (m.killAge >= 0 && m.age - m.killAge > 0.25)) m.alive = false; else this._drawMarker(m, rib, gl); }
    for (const s of this.streaks) if (s.alive) { s.age += dt; if (s.age >= s.life) s.alive = false; else this._drawStreak(s, rib, dt); }
    for (const d of this.delayed) if (d.alive) {
      d.t -= dt;
      if (d.t <= 0) { d.alive = false; d.marker?.kill(); areaNow(this.game, d.owner, d.authority, d.pos, d.opts); }
    }
    for (let i = this.list.length - 1; i >= 0; i--) {
      let keep = false;
      try { keep = this.list[i].update(dt) !== false; } catch (e) { this.game.reportError('magic effect', e); keep = false; }
      if (!keep) { this.list[i].dispose?.(); this.list[i] = this.list[this.list.length - 1]; this.list.pop(); }
    }
  }

  _drawBolt(b, rib, gl) {
    _d.subVectors(b.to, b.from);
    const len = _d.length();
    if (len < 0.05) return;
    _d.divideScalar(len);
    _u.set(0, 1, 0); if (Math.abs(_d.y) > 0.9) _u.set(1, 0, 0);
    _w.crossVectors(_d, _u).normalize(); _u.crossVectors(_w, _d).normalize();
    const n = Math.max(4, Math.min(MAXP - 1, Math.round(len / 0.65)));
    const amp = Math.min(0.85, 0.08 + len * 0.05);
    let ou = 0, ow = 0;
    for (let i = 0; i <= n; i++) {
      const t = i / n, env = Math.pow(Math.sin(Math.PI * t), 0.7);
      ou = ou * 0.35 + (Math.random() - 0.5) * 2 * amp; ow = ow * 0.35 + (Math.random() - 0.5) * 2 * amp;
      _off[i * 2] = ou * env; _off[i * 2 + 1] = ow * env;
      _p.copy(b.from).addScaledVector(_d, len * t).addScaledVector(_u, ou * env).addScaledVector(_w, ow * env);
      _pts[i * 3] = _p.x; _pts[i * 3 + 1] = _p.y; _pts[i * 3 + 2] = _p.z;
    }
    const k = 1 - b.age / b.life;
    const a = k * (0.65 + 0.35 * Math.random());
    const c = b.color;
    // outer glow, then hot core
    for (let pass = 0; pass < 2; pass++) {
      const w = pass === 0 ? b.width * 3.5 : b.width, al = pass === 0 ? a * 0.25 : a, core = pass === 0 ? 0 : 1;
      rib.start();
      // taper near the origin (usually the caster's hand, right in front of the eyes) to avoid a white-out
      for (let i = 0; i <= n; i++) { const taper = Math.max(0.2, Math.min(1, (len * i / n) / 1.5)); rib.point(_pts[i * 3], _pts[i * 3 + 1], _pts[i * 3 + 2], w * taper, c.r, c.g, c.b, al * (0.5 + 0.5 * taper), core); }
      rib.end();
    }
    // forks
    for (let f = 0; f < b.branches; f++) {
      const i0 = Math.floor(n * (0.2 + 0.5 * Math.random()));
      const m = Math.max(3, Math.floor(n * 0.25));
      let x = _pts[i0 * 3], y = _pts[i0 * 3 + 1], z = _pts[i0 * 3 + 2];
      const bu = (Math.random() - 0.5) * 2, bw = (Math.random() - 0.5) * 2;
      const step = len / n;
      rib.start();
      rib.point(x, y, z, b.width * 0.55, c.r, c.g, c.b, a * 0.8, 0.8);
      for (let j = 1; j <= m; j++) {
        x += (_d.x + _u.x * bu * 0.9 + _w.x * bw * 0.9) * step + (Math.random() - 0.5) * amp * 0.5;
        y += (_d.y + _u.y * bu * 0.9 + _w.y * bw * 0.9) * step + (Math.random() - 0.5) * amp * 0.5;
        z += (_d.z + _u.z * bu * 0.9 + _w.z * bw * 0.9) * step + (Math.random() - 0.5) * amp * 0.5;
        rib.point(x, y, z, b.width * 0.55 * (1 - j / (m + 1)), c.r, c.g, c.b, a * 0.8 * (1 - j / (m + 1)), 0.8);
      }
      rib.end();
    }
    gl.add(b.to.x, b.to.y, b.to.z, 0.55 + 0.25 * Math.random(), c.r, c.g, c.b, a * 0.9, 0.9);
    gl.add(b.from.x, b.from.y, b.from.z, 0.09, c.r, c.g, c.b, a * 0.7, 0.6);
  }

  _drawMarker(m, rib, gl) {
    const ter = this.game.terrain;
    const appear = clamp01(m.age / 0.2);
    const fade = m.killAge >= 0 ? clamp01(1 - (m.age - m.killAge) / 0.25) : clamp01((m.life - m.age) / 0.25);
    const a = appear * fade;
    const c = m.color, R = m.radius * (0.85 + 0.15 * appear);
    const seg = 40, t = this.game.time.real;
    for (let ring = 0; ring < 2; ring++) {
      const r = ring === 0 ? R : R * 0.72;
      rib.start();
      for (let i = 0; i <= seg; i++) {
        const ang = (i / seg) * Math.PI * 2 + (ring ? -t * 0.8 : t * 0.5);
        const x = m.pos.x + Math.cos(ang) * r, z = m.pos.z + Math.sin(ang) * r;
        const y = (ter ? Math.max(ter.heightAt(x, z), m.pos.y - 2) : m.pos.y) + 0.06;
        rib.point(x, y, z, ring ? 0.035 : 0.06, c.r, c.g, c.b, a * (ring ? 0.6 : 0.95), ring ? 0.2 : 0.5);
      }
      rib.end();
    }
    for (let k = 0; k < 6; k++) {
      const ang = t * 1.6 + k * Math.PI / 3;
      const x = m.pos.x + Math.cos(ang) * R * 0.86, z = m.pos.z + Math.sin(ang) * R * 0.86;
      const y = (ter ? ter.heightAt(x, z) : m.pos.y) + 0.12 + 0.08 * Math.sin(t * 5 + k);
      gl.add(x, y, z, 0.12, c.r, c.g, c.b, a, 0.6);
    }
    // soft pool of light on the ground (a disc fitted to the terrain: a camera-facing sprite this big gets sliced
    // by the ground along a hard line)
    groundGlow(gl, ter, m.pos.x, m.pos.y, m.pos.z, R * 0.8, c.r, c.g, c.b, a * 0.16, 0);
  }

  _drawStreak(s, rib, dt) {
    const k = s.age / s.life, a = Math.sin(Math.PI * k) * 0.55;
    const head = s.speed * s.age, c = s.color;
    rib.start();
    for (let i = 0; i <= 6; i++) {
      const tt = i / 6, d = Math.max(0, head - s.len * (1 - tt));
      const curl = Math.sin(s.phase + d * 0.9) * s.curl * tt;
      rib.point(s.pos.x + s.dir.x * d + s.side.x * curl, s.pos.y + s.dir.y * d + Math.cos(s.phase + d) * s.curl * 0.4 * tt, s.pos.z + s.dir.z * d + s.side.z * curl,
        s.width * (0.3 + 0.7 * tt), c.r, c.g, c.b, a * tt, 0.2);
    }
    rib.end();
  }
}
