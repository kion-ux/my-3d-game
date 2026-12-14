// Placer (design sandbox.md 2.4.1): pointing with a ghost. State machine idle -> armed -> locked -> armed ...
//   armed : every frame one ray (VR: the placing hand's aim ray; desktop: the screen centre) against terrain +
//           static pieces (40 m; no hit = 12 m along the ray dropped to the ground). The ghost (cyan = valid,
//           red = not) shows every unit of the formation, its height and a facing arrow.
//   locked: trigger down freezes the position; while held, pointing elsewhere (> 0.5 m) sets the facing (15 deg
//           steps). Release = sandbox.placeAt, then armed again (repeat placing).
//   cancel: the placing hand's grip (VR), C / right mouse button (desktop), opening the menu keeps the arm.
// The placing hand's trigger is consumed like the menu pointer does (it never casts while armed); the other hand
// keeps casting (VR). 'remove' mode (「指して消す」): red laser, trigger = sandbox.removePointed.
// Desktop shortcuts while the sandbox tools are enabled: K book, Z undo, X remove pointed, L 開戦 / AI停止,
// C cancel, R / Shift+R rotate, wheel = count. VR: turn-hand stick click opens the book.
// Draw calls: ghost (one InstancedMesh, also the team rings of placed actors during setup) + laser (VR) = 2.
// No allocation per frame (module temporaries).
import * as THREE from 'three';
import { SBX } from './tune.js';
import { formationOffsets, snapAngle } from './formation.js';
import { raycast, Q } from '../magic/kit.js';
import { S } from '../ui/strings.js';

const T = S.sbx;
const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _P = new THREE.Vector3(), _pos = new THREE.Vector3(), _scl = new THREE.Vector3();
const _q = new THREE.Quaternion(), _m = new THREE.Matrix4(), _c = new THREE.Color(), _Y = new THREE.Vector3(0, 1, 0);
const _off = new Float32Array(SBX.maxCount * 2);
const _ux = new Float32Array(SBX.maxCount), _uy = new Float32Array(SBX.maxCount), _uz = new Float32Array(SBX.maxCount);
const _uok = new Uint8Array(SBX.maxCount);
const KEYS = ['KeyK', 'KeyZ', 'KeyX', 'KeyL', 'KeyC', 'KeyR'];
const live = (s) => (s && !s.__null ? s : null);

export class Placer {
  constructor(game, sandbox) {
    this.game = game;
    this.sb = sandbox;
    this.state = 'idle';           // 'idle' | 'armed' | 'locked'
    this.mode = 'place';           // 'place' | 'remove'
    this.entry = null;
    this.opts = null;
    this.side = 'right';
    this.pos = new THREE.Vector3();       // current (armed) or locked placement point
    this.point = new THREE.Vector3();     // where the ray points now
    this.heading = 0;                     // group facing (0 = +Z)
    this.yaw = 0;                         // entry yaw for placeAt
    this.rot = 0;                         // desktop R offset to the default facing
    this.valid = false;
    this.reason = '';
    this.units = 0;                       // units shown in the ghost
    this.unitsOk = 0;                     // units that would be placed
    this.mask = 0;                        // bit i = unit i placeable
    this.lastBatch = 0;
    this.capturesWheel = false;           // desktop: the wheel changes the count (UI skips its quick-equip)
    this._pressed = false;                // trigger went down while armed (only that press places)
    this._keys = Object.create(null);
    this._prewarm = true;
    this._text = '';
    this.placedCount = 0;
  }

  init(scene) {
    const geo = new THREE.BoxGeometry(1, 1, 1);
    const mat = new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false });
    const mesh = this.ghost = new THREE.InstancedMesh(geo, mat, SBX.ghostInstances);
    mesh.name = 'sbx-ghost';
    mesh.frustumCulled = false;
    mesh.renderOrder = 14;
    mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    for (let i = 0; i < SBX.ghostInstances; i++) { mesh.setMatrixAt(i, _m.makeTranslation(0, -1000, 0)); mesh.setColorAt(i, _c.setRGB(0, 0, 0)); }
    mesh.count = 1;
    scene.add(mesh);
    const lgeo = new THREE.BoxGeometry(1, 1, 1); lgeo.translate(0, 0, 0.5);
    const lmat = new THREE.MeshBasicMaterial({ color: SBX.ghostValid, transparent: true, opacity: 0.85, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false });
    const laser = this.laser = new THREE.Mesh(lgeo, lmat);
    laser.name = 'sbx-laser';
    laser.frustumCulled = false;
    laser.renderOrder = 14;
    laser.position.set(0, -1000, 0);
    scene.add(laser);
    // visible for renderer.compile() (Game compiles after init); hidden on the first update
    mesh.visible = laser.visible = true;
  }

  // ------------------------------------------------------------------ public
  arm(entry, opts, side) {
    const g = this.game;
    this.mode = 'place';
    this.entry = entry; this.opts = opts;
    this.side = side === 'left' || side === 'right' ? side : (g.settings?.dominant === 'left' ? 'left' : 'right');
    if (this.state === 'locked') this.state = 'armed';
    this.state = 'armed';
    this._pressed = false;
    this.rot = 0;
    this._hint(true);
    return true;
  }

  armRemove(side) {
    const g = this.game;
    this.mode = 'remove'; this.entry = null; this.opts = null;
    this.side = side === 'left' || side === 'right' ? side : (g.settings?.dominant === 'left' ? 'left' : 'right');
    this.state = 'armed';
    this._pressed = false;
    this._hint(true);
    return true;
  }

  disarm(quiet = false) {
    const was = this.state !== 'idle';
    this.state = 'idle'; this.entry = null; this.opts = null; this.mode = 'place';
    this._pressed = false;
    this.capturesWheel = false;
    if (this.ghost) this.ghost.count = 0;
    this._setStrip('');
    this._hv = undefined; this._hr = undefined;
    if (was && !quiet) this.sb.say(T.cancelled, 1.2);
  }

  /** Change the armed options (book / wheel): count, team, ai, formation ... (cleaned by the registry). */
  setOpts(opts) {
    if (!this.entry) return;
    this.opts = this.sb.registry.cleanOpts(this.entry, Object.assign({}, this.opts, opts));
    this._hint(false);
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    const g = this.game, sb = this.sb, ui = live(g.ui), rig = g.rig;
    if (this._prewarm) { this._prewarm = false; this.ghost.visible = false; this.laser.visible = false; this.ghost.count = 0; }
    const menu = !!ui?.isMenuOpen?.();
    if (sb.enabled && !menu) this._shortcuts();
    if (this.state !== 'idle' && !sb.enabled) this.disarm(true);
    if (this.state === 'idle' || menu || g.time.paused) {
      if (this.state === 'locked') this.state = 'armed';
      this.laser.visible = false;
      this.capturesWheel = false;
      this._setStrip('');
      const rings = !menu && sb.enabled && sb.battle !== 'live' ? this._rings(0) : 0;
      this.ghost.count = rings;
      this.ghost.visible = rings > 0;
      if (rings) this._flush();
      return;
    }
    const xr = rig.isXR, hand = rig.hands[this.side];
    // ---- input (read the edges before consuming)
    const trig = hand.buttons.trigger;
    const down = trig.down, pressed = trig.pressed, up = trig.up;
    if (pressed && !trig.consumed) trig.consume();
    let cancel = false;
    if (xr) { const gr = hand.buttons.grip; if (gr.fresh) { gr.consume(); cancel = true; } }
    else {
      const lt = rig.hands.left.buttons.trigger;          // right mouse button
      if (lt.fresh) { lt.consume(); cancel = true; }
      if (lt.pressed && !lt.consumed) lt.consume();
    }
    if (cancel) { this.disarm(); return; }
    // ---- ray
    if (xr) { _o.copy(hand.aimPos); _d.copy(hand.aimDir); }
    else { _o.copy(rig.head); _d.copy(rig.headForward); }
    if (this.mode === 'remove') { this._updateRemove(down, xr); return; }
    this._pointGround(_o, _d, this.point);
    // desktop wheel = count, R = rotate
    this.capturesWheel = !xr;
    if (!xr) {
      const w = rig.hands.right.stick.x;
      if (w !== 0) this.setOpts({ count: this.opts.count + (w > 0 ? -1 : 1) });
    }
    if (this.state === 'armed') {
      this.pos.copy(this.point);
      this.heading = this._defaultHeading(this.pos);
      if (down) { this.state = 'locked'; this._pressed = true; }
    } else if (this.state === 'locked') {
      const dx = this.point.x - this.pos.x, dz = this.point.z - this.pos.z;
      this.heading = dx * dx + dz * dz > SBX.dragMin * SBX.dragMin ? snapAngle(Math.atan2(dx, dz), SBX.faceSnap) : this._defaultHeading(this.pos);
    }
    this.yaw = sb.yawOf(this.entry, this.heading);
    this._evaluate();
    this._draw(xr ? hand : null);
    if (this.valid !== this._hv || this.reason !== this._hr) { this._hv = this.valid; this._hr = this.reason; this._hint(false); }
    if (this.state === 'locked' && (up || !pressed)) {
      this.state = 'armed';
      if (this._pressed) this._place();
      this._pressed = false;
    }
  }

  _place() {
    const g = this.game, sb = this.sb;
    if (!this.valid || !this.mask) {
      try { g.audio?.play?.('ui_error', null, { volume: 0.6 }); } catch (e) { /* optional */ }
      sb.say(this.reason || T.badPlace, 1.6);
      return 0;
    }
    const id = sb.placeAt(this.entry, this.pos, this.yaw, Object.assign({}, this.opts, { mask: this.mask }));
    if (id) {
      this.lastBatch = id; this.placedCount++;
      try { g.audio?.play?.('ui_click', null, { volume: 0.5 }); } catch (e) { /* optional */ }
      g.rig.hands[this.side]?.haptic?.(0.4, 30);
    }
    return id;
  }

  /** Ground point of the ray (terrain / static pieces within 40 m, else 12 m along the ray), clamped to the map. */
  _pointGround(o, d, out) {
    const g = this.game, t = live(g.terrain), e = this.entry;
    const hit = raycast(g, o, d, SBX.rayRange, Q.ground, g.player);
    if (hit) out.copy(hit.point); else out.copy(o).addScaledVector(d, SBX.missDist);
    if (t) {
      const m = SBX.edgeMargin, x0 = t.ox + m, x1 = t.ox + t.size - m, z0 = t.oz + m, z1 = t.oz + t.size - m;
      if (Number.isFinite(x0)) { out.x = Math.min(x1, Math.max(x0, out.x)); out.z = Math.min(z1, Math.max(z0, out.z)); }
    }
    // keep 1.5 m from the player
    const p = g.player?.position;
    if (p) {
      let dx = out.x - p.x, dz = out.z - p.z;
      const L = Math.hypot(dx, dz);
      if (L < SBX.minPlayerDist) {
        if (L < 1e-3) { dx = d.x; dz = d.z; const k = Math.hypot(dx, dz) || 1; dx /= k; dz /= k; } else { dx /= L; dz /= L; }
        out.x = p.x + dx * SBX.minPlayerDist; out.z = p.z + dz * SBX.minPlayerDist;
      }
    }
    const surf = e && e.place.snap === 'surface' && hit && hit.normal.y > 0.7 && Math.hypot(hit.point.x - out.x, hit.point.z - out.z) < 1e-3;
    if (t && !surf) out.y = t.heightAt(out.x, out.z);
    if (e && e.place.snap === 'air') out.y += e.place.height || 1.5;
    return out;
  }

  _defaultHeading(pos) {
    const p = this.game.player?.position, e = this.entry;
    let h = 0;
    if (p && e) {
      const dx = p.x - pos.x, dz = p.z - pos.z;
      if (e.place.face === 'player') h = Math.atan2(dx, dz);
      else if (e.place.face === 'away') h = Math.atan2(-dx, -dz);
    }
    return snapAngle(h + this.rot, SBX.faceSnap);
  }

  /** Unit positions + validity of the current placement (fills _ux/_uy/_uz/_uok, mask, valid, reason). */
  _evaluate() {
    const g = this.game, sb = this.sb, e = this.entry, o = this.opts, t = live(g.terrain);
    const n = formationOffsets(o.count, o.formation, sb.spacingOf(e), this.heading, _off);
    const cap = sb.canPlace(e, n);
    const f = e.footprint, box = f.shape === 'box';
    const hx = box ? (f.sx || 1) / 2 : (f.r || 0.5), hz = box ? (f.sz || 1) / 2 : (f.r || 0.5);
    const c = Math.cos(this.heading), s = Math.sin(this.heading);
    const pp = g.player?.position, reach = Math.hypot(hx, hz) + SBX.playerClear + 0.35;
    let ok = 0, mask = 0, reason = '';
    for (let i = 0; i < n; i++) {
      const x = this.pos.x + _off[2 * i], z = this.pos.z + _off[2 * i + 1];
      _ux[i] = x; _uz[i] = z;
      _uy[i] = i === 0 ? this.pos.y : sb.groundY(e, x, z, this.pos.y);
      let why = '';
      if (t) {
        if (!t.inside(x, z)) why = T.badPlace;
        else if (!e.place.water && t.isWater(x, z)) why = T.badWater;
        else {
          // height range over the footprint: centre + 4 corners (rotated with the facing)
          let lo = t.heightAt(x, z), hi = lo;
          for (let k = 0; k < 4; k++) {
            const ax = (k & 1 ? hx : -hx), az = (k & 2 ? hz : -hz);
            const h = t.heightAt(x + ax * c + az * s, z - ax * s + az * c);
            if (h < lo) lo = h; if (h > hi) hi = h;
          }
          const range = hi - lo;
          if (e.place.pad) { if (range > (e.place.pad === 'building' ? SBX.padRangeBuilding : SBX.padRangeNature)) why = T.badSlope; }
          else if (range / (2 * Math.max(hx, hz)) > (e.place.maxSlope ?? SBX.maxSlope)) why = T.badSlope;
        }
      }
      if (!why && pp && Math.hypot(pp.x - x, pp.z - z) < reach) why = T.badPlayer;
      if (!why && ok >= cap.n) why = cap.reason || T.badPlace;
      _uok[i] = why ? 0 : 1;
      if (!why) { ok++; mask |= 1 << i; } else if (!reason) reason = why;
    }
    this.units = n; this.unitsOk = ok; this.mask = mask;
    this.valid = _uok[0] === 1 && ok > 0;
    this.reason = this.valid ? '' : (reason || T.badPlace);
  }

  // ------------------------------------------------------------------ visuals
  _box(i, x, y, z, sx, sy, sz, yaw, col, k) {
    if (i >= SBX.ghostInstances) return i;
    _pos.set(x, y, z); _q.setFromAxisAngle(_Y, yaw); _scl.set(sx, sy, sz);
    this.ghost.setMatrixAt(i, _m.compose(_pos, _q, _scl));
    this.ghost.setColorAt(i, _c.setHex(col).multiplyScalar(k));
    return i + 1;
  }

  _draw(hand) {
    const e = this.entry, f = e.footprint, box = f.shape === 'box';
    const hx = box ? (f.sx || 1) / 2 : (f.r || 0.5), hz = box ? (f.sz || 1) / 2 : (f.r || 0.5), H = f.h || 1.8;
    let i = 0;
    for (let u = 0; u < this.units; u++) {
      const col = _uok[u] ? SBX.ghostValid : SBX.ghostInvalid;
      const x = _ux[u], y = _uy[u], z = _uz[u];
      const gy = e.place.snap === 'air' ? y - (e.place.height || 1.5) : y;
      if (box) i = this._box(i, x, gy + 0.03, z, hx * 2, 0.05, hz * 2, this.heading, col, 0.7);
      else {
        i = this._box(i, x, gy + 0.03, z, hx * 2, 0.05, hx * 2, this.heading, col, 0.45);
        i = this._box(i, x, gy + 0.035, z, hx * 2, 0.05, hx * 2, this.heading + Math.PI / 4, col, 0.45);
      }
      i = this._box(i, x, y + H / 2, z, hx * 2, H, hz * 2, this.heading, col, 0.16);
    }
    // facing arrow in front of the group centre
    const col = this.valid ? SBX.ghostValid : SBX.ghostInvalid;
    const fx = Math.sin(this.heading), fz = Math.cos(this.heading), L = Math.max(0.8, hz + 0.6), y = this.pos.y + 0.08;
    const ax = this.pos.x + fx * (hz + 0.2 + L / 2), az = this.pos.z + fz * (hz + 0.2 + L / 2);
    i = this._box(i, ax, y, az, 0.1, 0.05, L, this.heading, col, 0.9);
    const tx = this.pos.x + fx * (hz + 0.2 + L), tz = this.pos.z + fz * (hz + 0.2 + L);
    for (let sgn = -1; sgn <= 1; sgn += 2) {
      const a = this.heading + Math.PI + sgn * 0.6;
      i = this._box(i, tx + Math.sin(a) * 0.22, y, tz + Math.cos(a) * 0.22, 0.1, 0.05, 0.5, a, col, 0.9);
    }
    i = this._rings(i);
    this.ghost.count = i;
    this.ghost.visible = i > 0;
    this._flush();
    // laser (VR)
    const las = this.laser;
    if (hand) {
      _P.copy(this.state === 'locked' ? this.point : this.pos);
      if (e.place.snap === 'air') _P.y -= e.place.height || 1.5;
      this._laserTo(hand.aimPos, _P, this.valid ? SBX.ghostValid : SBX.ghostInvalid);
    } else las.visible = false;
  }

  _laserTo(from, to, col) {
    const las = this.laser, len = from.distanceTo(to);
    las.position.copy(from);
    las.lookAt(to);
    las.scale.set(0.006, 0.006, Math.max(0.01, len));
    las.material.color.setHex(col);
    las.visible = true;
  }

  /** Team-colour rings under sandbox actors (setup phase / armed). Returns the next free instance. */
  _rings(i) {
    const sb = this.sb, th = sb.things;
    for (let k = 0; k < th.length && i < SBX.ghostInstances; k++) {
      const t = th[k];
      if (t.kind !== 'actor') continue;
      const a = t.ref;
      if (!a.alive || a.removed || a.team === 'dummy') continue;
      const r = (a.radius || 0.4) * 1.25;
      i = this._box(i, a.position.x, a.position.y + 0.04, a.position.z, r * 2, 0.04, r * 2, Math.PI / 4, SBX.teamColors[a.team] ?? 0xffffff, 0.5);
    }
    return i;
  }

  _flush() {
    this.ghost.instanceMatrix.needsUpdate = true;
    if (this.ghost.instanceColor) this.ghost.instanceColor.needsUpdate = true;
  }

  _updateRemove(down, xr) {
    const g = this.game, hand = g.rig.hands[this.side];
    const hit = raycast(g, _o, _d, SBX.removeRange, Q.solid, g.player);
    let i = 0;
    if (hit) {
      const p = hit.point;
      i = this._box(i, p.x, p.y, p.z, 0.35, 0.35, 0.35, 0, SBX.ghostRemove, 0.9);
    }
    i = this._rings(i);
    this.ghost.count = i; this.ghost.visible = i > 0;
    this._flush();
    if (xr && hit) this._laserTo(hand.aimPos, hit.point, SBX.ghostRemove);
    else if (xr) { _P.copy(hand.aimPos).addScaledVector(hand.aimDir, 6); this._laserTo(hand.aimPos, _P, SBX.ghostRemove); }
    else this.laser.visible = false;
    this.capturesWheel = false;
    if (this._hr !== 'remove') { this._hr = 'remove'; this._hint(false); }
    if (down) this.sb.removePointed(_o, _d);
  }

  // ------------------------------------------------------------------ hints
  _label() {
    if (this.mode === 'remove') return T.removeArmed;
    const e = this.entry, o = this.opts;
    if (!e) return '';
    const parts = [o.count > 1 ? `${e.name} x${o.count}` : e.name];
    if (e.cost.actors) parts.push(T.teams[o.team] || o.team, o.ai ? T.aiOn : T.aiOff);
    return parts.join(' ・ ');
  }

  _hint(arming) {
    const xr = this.game.rig.isXR;
    const label = this._label();
    const hint = this.mode === 'remove' ? (xr ? T.hintRemoveVR : T.hintRemovePC) : (xr ? T.hintVR : T.hintPC);
    if (xr) { this._setStrip(''); if (arming) this.sb.say(`${label}\n${hint}`, 3.5); return; }
    const extra = this.state !== 'idle' && !this.valid && this.reason && this.mode === 'place' ? `<br><span style="color:#ff9a8a">${this.reason}</span>` : '';
    this._setStrip(`${label}<br><span style="opacity:.75;font-size:12px">${hint}</span>${extra}`);
  }

  _setStrip(html) {
    if (html === this._text) return;
    this._text = html;
    if (typeof document === 'undefined') return;
    let el = this._strip;
    if (!el) {
      if (!html) return;
      el = this._strip = document.createElement('div');
      el.className = 'mf-sbx-strip';
      el.style.cssText = 'position:fixed;left:50%;top:calc(50% + 26px);transform:translateX(-50%);padding:4px 12px;border-radius:6px;'
        + 'background:rgba(10,14,22,.55);color:#e8f6ff;font:600 14px/1.45 system-ui,sans-serif;text-align:center;pointer-events:none;z-index:20;white-space:nowrap';
      (this.game.ui?.flat?.hud || document.body).appendChild(el);
    }
    el.innerHTML = html;
    el.style.display = html ? 'block' : 'none';
  }

  // ------------------------------------------------------------------ shortcuts
  _edge(code, on) {
    const was = this._keys[code] === true;
    this._keys[code] = on;
    return on && !was;
  }

  _shortcuts() {
    const g = this.game, rig = g.rig, sb = this.sb;
    if (rig.isXR) {
      const tn = rig.hands[rig.moveSide === 'left' ? 'right' : 'left'];
      const st = tn.buttons.stick;
      if (st.fresh) { st.consume(); sb.openBook(); }
      return;
    }
    if (g.ui?.flat?.inputFocused) return;
    const k = rig.flat.keys;
    const shift = k.has('ShiftLeft') || k.has('ShiftRight');
    for (let i = 0; i < KEYS.length; i++) {
      const code = KEYS[i];
      if (!this._edge(code, k.has(code))) continue;
      if (code === 'KeyK') sb.openBook();
      else if (code === 'KeyZ') sb.undo();
      else if (code === 'KeyX') sb.removePointed(rig.head, rig.headForward);
      else if (code === 'KeyL') sb.toggleBattle();
      else if (code === 'KeyC') { if (this.state !== 'idle') this.disarm(); }
      else if (code === 'KeyR' && this.state !== 'idle') { this.rot += shift ? -SBX.faceSnap : SBX.faceSnap; }
    }
  }
}
