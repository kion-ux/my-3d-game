// SPELL WHEEL: hold A/X (F/G on desktop) -> radial wheel of that hand's 8 favourites + 「すべて…」.
// Select by moving the hand toward a sector (or tilting that hand's stick; desktop: move the mouse —
// the view is frozen while the wheel is open). Release equips via spells.localCaster.setSpell(side, id);
// 「すべて…」 opens the arsenal browser for that hand. Haptic tick + hover sound on sector change.
// Layout: sector i is centred at angle i * 40° clockwise from the top (9 sectors).
import * as THREE from 'three';
import { CanvasPlane } from './Panel.js';
import { C, font, fit, rgba, shade, goldText, glyphOrb } from './draw.js';
import { S, RARITY } from './strings.js';
import { FAV_SLOTS } from './Registry.js';
import { clamp, TAU } from '../core/math.js';

const RADIUS = 0.155;               // wheel radius (m)
const PX = 1024;                    // ring canvas (logical px)
const MPP = (RADIUS * 2) / PX;
const R_IN = 150, R_OUT = 500, R_MID = 330;   // px radii (sector content is centred on R_MID)
const WHEEL_SIDES = ['right', 'left'];   // hoisted: no per-frame array in update()
const NAME_W = 200;                 // max name width (px)
const N = FAV_SLOTS + 1;            // 8 favourites + すべて
const SECTOR = TAU / N;
const DEAD_XR = 0.035, DEAD_FLAT = 0.028;

const _v = new THREE.Vector3();
const _m = new THREE.Matrix4();
const _up = new THREE.Vector3();
const _e = new THREE.Euler(0, 0, 0, 'YXZ');

/** Sector index for a direction (x right, y up) — exported for tests/tools. */
export function sectorOf(x, y, n = N) {
  let a = Math.atan2(x, y);             // clockwise from the top
  if (a < 0) a += TAU;
  return Math.round(a / (TAU / n)) % n;
}

export class SpellWheel {
  constructor(ui) {
    this.ui = ui;
    this.isOpen = false;
    this.side = 'right';
    this.sel = -1;
    this.entries = [];          // [{ id, def, all, empty }]
    this.anim = 0;
    this.sig = '';
    this.labelSig = '';
    this.center = new THREE.Vector3();
    this.right = new THREE.Vector3(1, 0, 0);
    this.up = new THREE.Vector3(0, 1, 0);
    this.cursor2 = new THREE.Vector2();   // selection vector in the wheel plane (m)
    this.flatYaw = 0; this.flatPitch = 0;
    this.ultT = 0;
    this.opened = 0;            // count (tests)
  }

  init(root) {
    const ui = this.ui, r = ui.game.renderer;
    this.group = new THREE.Group();
    this.group.name = 'ui-wheel';
    root.add(this.group);
    this.ring = new CanvasPlane(r, { w: PX, h: PX, mpp: MPP, dpr: ui.highDpr ? 1.25 : 1, renderOrder: 26, name: 'ui-wheel-ring' });
    this.group.add(this.ring.group);
    this.label = new CanvasPlane(r, { w: 300, h: 300, mpp: MPP, dpr: ui.highDpr ? 2 : 1.5, renderOrder: 28, name: 'ui-wheel-label' });
    this.label.group.position.z = 0.002;
    this.group.add(this.label.group);
    // selected-sector glow wedge
    const inner = (R_IN + 6) * MPP, outer = (R_OUT - 4) * MPP;
    const geo = new THREE.RingGeometry(inner, outer, 24, 1, Math.PI / 2 - SECTOR / 2, SECTOR);
    this.wedgeMat = new THREE.ShaderMaterial({
      uniforms: { uColor: { value: new THREE.Color('#ffc46d') }, uAlpha: { value: 1 }, uIn: { value: inner }, uOut: { value: outer } },
      vertexShader: `varying float vR; varying vec2 vP; void main() { vP = position.xy; vR = length(position.xy); gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
      fragmentShader: `uniform vec3 uColor; uniform float uAlpha; uniform float uIn; uniform float uOut; varying float vR; varying vec2 vP;
        void main() {
          float t = clamp((vR - uIn) / (uOut - uIn), 0.0, 1.0);
          float rim = exp(-(1.0 - t) * 18.0) * 0.9 + exp(-t * 22.0) * 0.35;
          float a = (0.16 + 0.22 * t * t + rim) * uAlpha;
          gl_FragColor = vec4(uColor, a);
          #include <colorspace_fragment>
        }`,
      transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false,
    });
    this.wedge = new THREE.Mesh(geo, this.wedgeMat);
    this.wedge.renderOrder = 27;
    this.wedge.position.z = 0.001;
    this.wedge.frustumCulled = false;
    this.group.add(this.wedge);
    // hand cursor (glowing dot)
    this.dotMat = new THREE.ShaderMaterial({
      uniforms: { uColor: { value: new THREE.Color('#fff0c8') }, uAlpha: { value: 1 } },
      vertexShader: `varying vec2 vP; void main() { vP = position.xy; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
      fragmentShader: `uniform vec3 uColor; uniform float uAlpha; varying vec2 vP;
        void main() { float r = length(vP); float a = (1.0 - smoothstep(0.25, 0.4, r) + (1.0 - smoothstep(0.3, 1.0, r)) * 0.5) * uAlpha;
          gl_FragColor = vec4(uColor, a);
          #include <colorspace_fragment>
        }`,
      transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false,
    });
    this.dot = new THREE.Mesh(new THREE.CircleGeometry(1, 20), this.dotMat);
    this.dot.scale.setScalar(0.013);
    this.dot.renderOrder = 29;
    this.dot.frustumCulled = false;
    this.group.add(this.dot);
    this.group.visible = true;      // visible for shader prewarm (hidden on the first lateUpdate)
    this._prewarm = true;
  }

  // ------------------------------------------------------------------ data
  _buildEntries() {
    const reg = this.ui.registry;
    const fav = reg.favorites(this.side);
    this.entries.length = 0;
    for (let i = 0; i < FAV_SLOTS; i++) {
      const def = fav[i] ? reg.get(fav[i]) : null;
      this.entries.push(def ? { id: def.id, def, all: false, empty: false } : { id: null, def: null, all: false, empty: true });
    }
    this.entries.push({ id: '__all', def: null, all: true, empty: false });
  }

  _ringSignature() {
    const p = this.ui.game.player;
    let s = `${this.side}|${this.ui.registry.equippedId(this.side)}`;
    for (const e of this.entries) { s += `|${e.id}`; if (e.def && e.def.ult) s += `:${Math.floor((p?.ult || 0) * 100)}`; }
    return s;
  }

  // ------------------------------------------------------------------ drawing
  _drawRing() {
    const ring = this.ring, ctx = ring.begin(PX, PX), c = PX / 2;
    const p = this.ui.game.player;
    const equipped = this.ui.registry.equippedId(this.side);
    // base annulus
    ctx.save();
    ctx.beginPath(); ctx.arc(c, c, R_OUT, 0, TAU); ctx.arc(c, c, R_IN, 0, TAU, true);
    const g = ctx.createRadialGradient(c, c, R_IN, c, c, R_OUT);
    g.addColorStop(0, 'rgba(26,18,34,0.62)'); g.addColorStop(0.7, 'rgba(14,10,20,0.84)'); g.addColorStop(1, 'rgba(8,6,12,0.92)');
    ctx.fillStyle = g; ctx.fill();
    ctx.restore();
    this.entries.forEach((e, i) => {
      const a = i * SECTOR, a0 = a - SECTOR / 2, a1 = a + SECTOR / 2;
      // canvas angles: 0 = +x, clockwise (y down); our 0 = top, clockwise
      const ca0 = a0 - Math.PI / 2, ca1 = a1 - Math.PI / 2;
      const col = e.all ? C.gold : e.def ? e.def.color : '#6c6258';
      const rar = e.def ? (RARITY[e.def.rarity] || RARITY[1]) : null;
      // sector tint
      ctx.beginPath(); ctx.arc(c, c, R_OUT - 3, ca0, ca1); ctx.arc(c, c, R_IN + 3, ca1, ca0, true); ctx.closePath();
      const tg = ctx.createRadialGradient(c, c, R_IN, c, c, R_OUT);
      tg.addColorStop(0, rgba(rar ? rar.color : '#ffffff', 0.02)); tg.addColorStop(1, rgba(rar ? rar.color : col, e.empty ? 0.03 : 0.16));
      ctx.fillStyle = tg; ctx.fill();
      // rarity band at the rim
      if (rar || e.all) {
        ctx.beginPath(); ctx.arc(c, c, R_OUT - 12, ca0 + 0.03, ca1 - 0.03);
        ctx.strokeStyle = rgba(rar ? rar.color : C.gold, 0.85); ctx.lineWidth = 7;
        ctx.shadowColor = rar ? rar.color : C.gold; ctx.shadowBlur = 12; ctx.stroke(); ctx.shadowBlur = 0;
      }
      // divider
      ctx.strokeStyle = 'rgba(242,196,109,0.28)'; ctx.lineWidth = 2;
      ctx.beginPath(); ctx.moveTo(c + Math.cos(ca0) * (R_IN + 8), c + Math.sin(ca0) * (R_IN + 8)); ctx.lineTo(c + Math.cos(ca0) * (R_OUT - 22), c + Math.sin(ca0) * (R_OUT - 22)); ctx.stroke();
      // glyph / name / sub stacked vertically around the sector centre (never overlaps across sectors)
      const dx = Math.sin(a), dy = -Math.cos(a);
      const sx0 = c + dx * R_MID, sy0 = c + dy * R_MID;
      const gy = sy0 - 34, ny = sy0 + 42, suby = sy0 + 76;
      ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
      if (e.empty) {
        ctx.font = font(84, '700'); ctx.fillStyle = 'rgba(244,236,220,0.18)';
        ctx.fillText('空', sx0, gy);
      } else {
        const glyph = e.all ? '書' : e.def.glyph || '？';
        ctx.font = font(100, '900');
        ctx.shadowColor = rgba(col, 0.95); ctx.shadowBlur = 30;
        ctx.fillStyle = shade(col, 0.2);
        ctx.fillText(glyph, sx0, gy + 4);
        ctx.shadowBlur = 8; ctx.shadowColor = 'rgba(0,0,0,0.6)';
        ctx.fillText(glyph, sx0, gy + 4);
        ctx.shadowBlur = 0;
      }
      ctx.font = font(34, '800'); ctx.fillStyle = e.empty ? C.inkFaint : C.ink;
      ctx.shadowColor = 'rgba(0,0,0,0.9)'; ctx.shadowBlur = 6;
      ctx.fillText(fit(ctx, e.all ? S.allMore : e.empty ? '未登録' : e.def.name, NAME_W), sx0, ny);
      ctx.font = font(25, '700');
      if (e.def && e.def.ult) {
        const pct = Math.floor((p?.ult || 0) * 100);
        ctx.fillStyle = pct >= 100 ? '#fff0a0' : '#e0a030';
        ctx.fillText(`${S.charge} ${pct}%`, sx0, suby);
      } else if (e.def) {
        ctx.fillStyle = '#8fd0ff';
        ctx.fillText(e.def.cost ? `魔力 ${e.def.cost}` : '―', sx0, suby);
      } else if (e.all) {
        ctx.fillStyle = C.inkDim; ctx.fillText(fit(ctx, '魔導書・武具庫', NAME_W), sx0, suby);
      }
      ctx.shadowBlur = 0;
      // equipped marker
      if (e.id && e.id === equipped) {
        const mx = c + dx * (R_IN + 26), my = c + dy * (R_IN + 26);
        ctx.fillStyle = C.gold; ctx.shadowColor = 'rgba(255,170,70,1)'; ctx.shadowBlur = 12;
        ctx.beginPath(); ctx.arc(mx, my, 7, 0, TAU); ctx.fill(); ctx.shadowBlur = 0;
      }
    });
    // frame rings
    ctx.save();
    ctx.shadowColor = 'rgba(255,150,60,0.8)'; ctx.shadowBlur = 14;
    ctx.strokeStyle = 'rgba(242,196,109,0.9)'; ctx.lineWidth = 3;
    ctx.beginPath(); ctx.arc(c, c, R_OUT - 2, 0, TAU); ctx.stroke();
    ctx.lineWidth = 2; ctx.strokeStyle = 'rgba(242,196,109,0.7)';
    ctx.beginPath(); ctx.arc(c, c, R_IN, 0, TAU); ctx.stroke();
    ctx.restore();
    // fine tick marks between the rings
    ctx.strokeStyle = 'rgba(242,196,109,0.35)'; ctx.lineWidth = 1.5;
    for (let k = 0; k < 72; k++) {
      const a = k * TAU / 72, r0 = R_OUT - 26, r1 = R_OUT - (k % 2 ? 30 : 36);
      ctx.beginPath(); ctx.moveTo(c + Math.cos(a) * r0, c + Math.sin(a) * r0); ctx.lineTo(c + Math.cos(a) * r1, c + Math.sin(a) * r1); ctx.stroke();
    }
    ring.end();
  }

  _drawLabel() {
    const lab = this.label, ctx = lab.begin(300, 300), c = 150;
    const e = this.sel >= 0 ? this.entries[this.sel] : null;
    const cur = this.ui.registry.equipped(this.side);
    ctx.beginPath(); ctx.arc(c, c, 142, 0, TAU);
    const g = ctx.createRadialGradient(c, c, 10, c, c, 142);
    g.addColorStop(0, 'rgba(30,22,40,0.92)'); g.addColorStop(1, 'rgba(10,7,14,0.92)');
    ctx.fillStyle = g; ctx.fill();
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    ctx.font = font(24, '800'); ctx.fillStyle = C.gold;
    ctx.fillText(this.side === 'left' ? S.leftHand : S.rightHand, c, 62);
    let name, sub, col = C.ink;
    if (e) {
      if (e.all) { name = S.allMore; sub = S.arsenalTitle; col = C.gold; }
      else if (e.empty) { name = '未登録'; sub = '武具庫で登録'; col = C.inkFaint; }
      else { name = e.def.name; sub = e.def.ult ? '奥義' : e.def.cost ? `魔力 ${e.def.cost}` : ''; col = shade(e.def.color, 0.3); }
    } else { name = cur ? cur.name : S.none; sub = cur ? '装備中' : ''; col = cur ? shade(cur.color, 0.3) : C.inkFaint; }
    ctx.font = font(38, '900'); ctx.fillStyle = col;
    ctx.shadowColor = 'rgba(0,0,0,0.8)'; ctx.shadowBlur = 6;
    ctx.fillText(fit(ctx, name, 250), c, 150);
    ctx.shadowBlur = 0;
    ctx.font = font(22, '700'); ctx.fillStyle = C.inkDim;
    ctx.fillText(fit(ctx, sub, 240), c, 202);
    lab.end();
  }

  // ------------------------------------------------------------------ open / close
  open(side) {
    const ui = this.ui, rig = ui.game.rig, hand = rig.hands[side];
    this.isOpen = true; this.side = side; this.sel = -1; this.opened++;
    this.cursor2.set(0, 0);
    this._buildEntries();
    const sig = this._ringSignature();
    if (sig !== this.sig) { this.sig = sig; this._drawRing(); }
    this.labelSig = ''; this._drawLabel();
    this.group.visible = true;
    this.anim = 0;
    const flat = !rig.isXR;
    this.ring.material.depthTest = !flat;
    this.label.material.depthTest = !flat;
    this.wedgeMat.depthTest = !flat; this.dotMat.depthTest = !flat;
    if (flat) {
      this.flatYaw = rig.flat.yaw; this.flatPitch = rig.flat.pitch;
      this._placeFlat();
    } else {
      // centred on the hand, pushed slightly away from the head so the hand stays in front of it
      // (at least 0.45 m from the eyes so the whole ring fits comfortably in view)
      _v.copy(hand.pos).sub(rig.head);
      const dist = _v.length();
      _v.multiplyScalar(1 / Math.max(1e-4, dist));
      this.center.copy(rig.head).addScaledVector(_v, Math.max(0.45, dist + 0.04));
      _up.set(0, 1, 0).applyQuaternion(rig.headQuat);
      _m.lookAt(rig.head, this.center, _up);
      this.group.quaternion.setFromRotationMatrix(_m);
      this.group.position.copy(this.center);
    }
    this.right.set(1, 0, 0).applyQuaternion(this.group.quaternion);
    this.up.set(0, 1, 0).applyQuaternion(this.group.quaternion);
    this.wedge.visible = false;
    hand.haptic(0.25, 20);
    ui.sound('ui_hover', 0.7);
  }

  _placeFlat() {
    const rig = this.ui.game.rig;
    _v.set(0, -0.02, -0.62).applyQuaternion(rig.headQuat).add(rig.head);
    this.center.copy(_v);
    this.group.position.copy(_v);
    this.group.quaternion.copy(rig.headQuat);
  }

  close(commit) {
    if (!this.isOpen) return;
    this.isOpen = false;
    const ui = this.ui, side = this.side, e = this.sel >= 0 ? this.entries[this.sel] : null;
    if (!commit || !e) return;
    const hand = ui.game.rig.hands[side];
    if (e.all) { ui.sound('ui_click', 0.9); hand.haptic(0.4, 30); ui.openArsenal(side, true); return; }
    if (e.empty || !e.def) return;
    ui.registry.equip(side, e.id);
    ui.sound('ui_click', 0.9);
    hand.haptic(0.55, 35);
    ui.notifyEquip(side, e.def);
  }

  // ------------------------------------------------------------------ input (ui.update)
  update(dt) {
    const ui = this.ui, rig = ui.game.rig;
    if (ui.isMenuOpen()) { if (this.isOpen) this.close(false); return; }
    if (!this.isOpen) {
      for (const side of WHEEL_SIDES) {
        const b = rig.hands[side].buttons.primary;
        if (b.fresh && rig.hands[side].connected) { b.consume(); this.open(side); break; }
      }
      return;
    }
    const hand = rig.hands[this.side], b = hand.buttons.primary;
    if (!b.pressed) { this.close(true); return; }
    if (!b.consumed) b.consume();
    let x, y, dead;
    if (!rig.isXR) {
      // desktop: mouse motion moves a virtual cursor; the view stays frozen while the wheel is open
      const f = rig.flat;
      const dyaw = f.yaw - this.flatYaw, dp = f.pitch - this.flatPitch;
      this.cursor2.x += -dyaw * 0.42; this.cursor2.y += dp * 0.42;
      f.yaw = this.flatYaw; f.pitch = this.flatPitch;
      _e.set(this.flatPitch, this.flatYaw, 0, 'YXZ');
      rig.camera.quaternion.setFromEuler(_e);
      rig.camera.updateMatrixWorld(true);
      rig.camera.getWorldQuaternion(rig.headQuat);
      rig.headForward.set(0, 0, -1).applyQuaternion(rig.headQuat);
      rig.headYaw = Math.atan2(-rig.headForward.x, -rig.headForward.z);
      x = this.cursor2.x; y = this.cursor2.y; dead = DEAD_FLAT;
    } else {
      _v.copy(hand.pos).sub(this.center);
      x = _v.dot(this.right); y = _v.dot(this.up); dead = DEAD_XR;
      if (hand.stick.lengthSq() > 0.25) { x = hand.stick.x * 0.12; y = hand.stick.y * 0.12; }
      // the wheel owns this hand's stick while open: cancel the turn / locomotion Rig derived from it this frame
      // (Player.update runs after ui.update), so the world-fixed wheel never swings out of view
      if (this.side === (rig.moveSide || 'left')) rig.move.set(0, 0); else { rig.turnSnap = 0; rig.turnSmooth = 0; }
      this.cursor2.set(x, y);
    }
    const r = Math.hypot(x, y);
    if (r > RADIUS * 0.9) { this.cursor2.multiplyScalar(RADIUS * 0.9 / r); }
    const sel = r < dead ? -1 : sectorOf(x, y);
    if (sel !== this.sel) {
      this.sel = sel;
      if (sel >= 0) { hand.haptic(0.3, 14); ui.sound('ui_hover', 0.6); }
      this._drawLabel();
      const e = sel >= 0 ? this.entries[sel] : null;
      if (e && !e.empty) {
        this.wedge.rotation.z = -sel * SECTOR;
        this.wedgeMat.uniforms.uColor.value.set(e.all ? C.gold : e.def.color);
        this.wedge.visible = true;
      } else this.wedge.visible = false;
    }
  }

  // ------------------------------------------------------------------ visuals (ui.lateUpdate)
  lateUpdate(dt) {
    if (this._prewarm) { this._prewarm = false; this.group.visible = false; return; }
    if (!this.group.visible) return;
    const target = this.isOpen ? 1 : 0;
    this.anim += Math.sign(target - this.anim) * Math.min(Math.abs(target - this.anim), dt * (this.isOpen ? 7 : 10));
    if (!this.isOpen && this.anim <= 0) { this.group.visible = false; return; }
    if (this.isOpen && !this.ui.game.rig.isXR) this._placeFlat();
    const e = this.isOpen ? 1 - Math.pow(1 - this.anim, 3) : this.anim;
    this.group.scale.setScalar(0.82 + 0.18 * e);
    this.ring.material.opacity = e;
    this.label.material.opacity = e;
    this.wedgeMat.uniforms.uAlpha.value = e * (0.85 + 0.15 * Math.sin(this.ui.game.rig.time * 9));
    this.dotMat.uniforms.uAlpha.value = e;
    this.dot.position.set(this.cursor2.x, this.cursor2.y, 0.004);
    this.label.group.rotation.z = 0;
    // live ultimate charge in the ult sector (throttled)
    if (this.isOpen) {
      this.ultT -= dt;
      if (this.ultT <= 0) {
        this.ultT = 0.25;
        const sig = this._ringSignature();
        if (sig !== this.sig) { this.sig = sig; this._drawRing(); }
      }
    }
  }
}
