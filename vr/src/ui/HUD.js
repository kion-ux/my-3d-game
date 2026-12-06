// World-space HUD for VR (and the shared comfort/low-HP vignette):
//  - WristHUD: small panel on the inside of the left wrist (HP / mana / ultimate bars, status, equipped L/R,
//    objective). Visible only while the wrist faces the eyes and is looked at; redraws only on value change.
//  - Banner: big title ~3 m ahead at head yaw, pops in and fades (world-fixed, not head-locked).
//  - Toast: one line near the bottom of the view, lazily following head yaw.
//  - Vignette: ring mesh at the head with a radial-alpha shader (comfort tunnel + slow red low-HP pulse).
import * as THREE from 'three';
import { CanvasPlane } from './Panel.js';
import { C, font, fit, wrap, rr, rgba, bar, glyphOrb, panelBg, goldText, diamond, spacedText } from './draw.js';
import { S } from './strings.js';
import { clamp, damp, smoothstep } from '../core/math.js';

const _v = new THREE.Vector3();
const _v2 = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _qi = new THREE.Quaternion();
const _m = new THREE.Matrix4();
const _tv = new THREE.Vector3();
const _up = new THREE.Vector3();
const _side = new THREE.Vector3();
const X = new THREE.Vector3(1, 0, 0);

// =====================================================================================================
export class WristHUD {
  constructor(ui) {
    this.ui = ui;
    const dpr = ui.highDpr ? 2 : 1.5;
    this.plane = new CanvasPlane(ui.game.renderer, { w: 560, h: 300, mpp: 0.00028, dpr, renderOrder: 27, name: 'ui-wrist' });
    this.plane.popScale = 0.94;
    this.vis = 0;
    this.sig = '';
    this.redrawT = 0;
    this.side = 1;
  }

  init() {
    this.ui.game.rig.hands.left.root.add(this.plane.group);
    this.plane.group.visible = true;   // visible for shader prewarm; hidden on the first update
  }

  /** Values snapshot -> signature (quantised so we redraw only on visible change). */
  _signature() {
    const g = this.ui.game, p = g.player, st = p.status || {};
    const reg = this.ui.registry;
    const l = reg.equipped('left'), r = reg.equipped('right');
    return `${Math.ceil(p.hp)}|${Math.floor(p.mana)}|${Math.floor((p.ult || 0) * 100)}|${p.alive ? 1 : 0}|${st.burn > 0 ? 1 : 0}${st.frozen > 0 ? 1 : 0}${st.wet > 0.2 ? 1 : 0}${st.shock > 0 ? 1 : 0}|${l?.id}|${r?.id}|${this.ui.objective}|${p.infiniteMana ? 1 : 0}${p.invulnerable ? 1 : 0}`;
  }

  _draw() {
    const g = this.ui.game, p = g.player, st = p.status || {};
    const pl = this.plane, ctx = pl.begin(560, 300);
    panelBg(ctx, 2, 2, 556, 296, { radius: 24, ornaments: false, grain: 0.35, shadow: 0 });
    const rows = [
      [S.hp, p.hp / (p.maxHp || 100), C.hp, `${Math.max(0, Math.ceil(p.hp))}`, p.hp / (p.maxHp || 100) < 0.3],
      [S.mana, p.mana / (p.maxMana || 100), C.mana, p.infiniteMana ? '∞' : `${Math.floor(p.mana)}`, false],
      [S.ult, p.ult || 0, C.ult, `${Math.floor((p.ult || 0) * 100)}%`, (p.ult || 0) >= 1],
    ];
    rows.forEach(([label, frac, colors, text, glow], i) => {
      const y = 26 + i * 50;
      ctx.textBaseline = 'middle'; ctx.textAlign = 'left';
      ctx.font = font(26, '800'); ctx.fillStyle = i === 2 ? C.gold : C.ink;
      ctx.fillText(label, 24, y + 14);
      bar(ctx, 92, y + 1, 356, 26, frac, colors, { glow });
      ctx.textAlign = 'right'; ctx.font = font(26, '800'); ctx.fillStyle = C.ink;
      ctx.fillText(text, 538, y + 14);
    });
    // equipped spells
    const reg = this.ui.registry;
    const L = reg.equipped('left'), R = reg.equipped('right');
    const sy = 206;
    for (const [d, x, lab] of [[L, 24, S.leftHand], [R, 286, S.rightHand]]) {
      if (d) glyphOrb(ctx, x + 26, sy, 24, d.glyph, d.color, { fontScale: 1.0 });
      else { ctx.strokeStyle = C.lineFaint; ctx.lineWidth = 2; ctx.beginPath(); ctx.arc(x + 26, sy, 22, 0, Math.PI * 2); ctx.stroke(); }
      ctx.textAlign = 'left'; ctx.font = font(18, '700'); ctx.fillStyle = C.inkFaint;
      ctx.fillText(lab, x + 60, sy - 12);
      ctx.font = font(24, '800'); ctx.fillStyle = d ? C.ink : C.inkFaint;
      ctx.fillText(fit(ctx, d ? d.name : S.none, 180), x + 60, sy + 14);
    }
    // status icons (right of the objective line)
    const icons = [];
    if (st.burn > 0) icons.push([S.status.burn, '#ff7a2a']);
    if (st.frozen > 0) icons.push([S.status.frozen, '#8fe3ff']);
    if (st.wet > 0.2) icons.push([S.status.wet, '#5aa8ff']);
    if (st.shock > 0) icons.push([S.status.shock, '#d6c8ff']);
    if (p.invulnerable) icons.push(['無', '#ffe9a8']);
    // objective
    const oy = 266;
    ctx.strokeStyle = C.lineFaint; ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(20, 240); ctx.lineTo(540, 240); ctx.stroke();
    const iconsW = icons.length * 40;
    if (this.ui.objective) {
      ctx.fillStyle = C.gold; diamond(ctx, 30, oy, 6);
      ctx.textAlign = 'left'; ctx.font = font(22, '700'); ctx.fillStyle = C.ink;
      ctx.fillText(fit(ctx, this.ui.objective, 490 - iconsW), 46, oy + 1);
    }
    icons.forEach(([t, col], i) => {
      const cx = 540 - 18 - i * 40;
      ctx.beginPath(); ctx.arc(cx, oy, 17, 0, Math.PI * 2);
      ctx.fillStyle = rgba(col, 0.25); ctx.fill();
      ctx.strokeStyle = col; ctx.lineWidth = 2; ctx.stroke();
      ctx.font = font(20, '900'); ctx.textAlign = 'center'; ctx.fillStyle = col;
      ctx.fillText(t, cx, oy + 1);
    });
    if (!p.alive) {
      ctx.fillStyle = 'rgba(10,0,0,0.6)'; rr(ctx, 2, 2, 556, 296, 24); ctx.fill();
      goldText(ctx, '戦闘不能', 280, 170, 54, { weight: '900' });
    }
    pl.end();
  }

  lateUpdate(dt) {
    const ui = this.ui, g = ui.game, rig = g.rig, hand = rig.hands.left;
    const pl = this.plane;
    if (!rig.isXR || !hand.connected || ui.isMenuOpen() || !g.player) { this._fade(dt, 0); return; }
    // wrist point: from the grip toward the wrist (grip +Z), then out to the side of the wrist facing the eyes
    _q.copy(hand.quat);
    _v.set(0, -0.01, 0.085).applyQuaternion(_q).add(hand.pos);              // wrist centre (world)
    _side.copy(X).applyQuaternion(_q);                                        // across the wrist
    _v2.copy(rig.head).sub(_v);
    const dist = _v2.length();
    _v2.multiplyScalar(1 / Math.max(dist, 1e-4));                             // wrist -> head
    const f = _side.dot(_v2);
    if (Math.abs(f) > 0.25) this.side = f >= 0 ? 1 : -1;                      // which side faces the eyes
    const facing = smoothstep(0.35, 0.75, Math.abs(f));
    const gaze = smoothstep(0.82, 0.95, -rig.headForward.dot(_v2));
    const near = 1 - smoothstep(0.75, 0.95, dist);
    this._fade(dt, facing * gaze * near);
    if (!pl.group.visible) return;
    // world pose: on the facing side of the wrist, billboarded to the head (up = head up)
    _v.addScaledVector(_side, this.side * 0.05);
    _up.set(0, 1, 0).applyQuaternion(rig.headQuat);
    _m.lookAt(rig.head, _v, _up);                                             // +Z toward the head
    _q.setFromRotationMatrix(_m);
    // to the hand root's local frame (the panel is a child of hands.left.root)
    _qi.copy(hand.quat).invert();
    pl.group.position.copy(_v).sub(hand.pos).applyQuaternion(_qi);
    pl.group.quaternion.copy(_qi).multiply(_q);
    // redraw on change (max 10 Hz)
    this.redrawT -= dt;
    if (this.redrawT <= 0) {
      const sig = this._signature();
      this.redrawT = 0.1;                     // poll at 10 Hz even when nothing changed (no per-frame string)
      if (sig !== this.sig) { this.sig = sig; this._draw(); }
    }
  }

  _fade(dt, target) {
    this.vis = damp(this.vis, target, target > this.vis ? 10 : 7, dt);
    const pl = this.plane;
    if (this.vis < 0.02) { pl.group.visible = false; return; }
    if (!pl.group.visible) { pl.group.visible = true; this.sig = ''; this.redrawT = 0; }
    pl.material.opacity = this.vis;
    pl.group.scale.setScalar(0.92 + 0.08 * this.vis);
  }
}

// =====================================================================================================
export class Banner {
  constructor(ui) {
    this.ui = ui;
    this.plane = new CanvasPlane(ui.game.renderer, { w: 1200, h: 340, mpp: 0.0016, dpr: ui.highDpr ? 1.25 : 1, renderOrder: 24, depthTest: false, name: 'ui-banner' });
    this.t = 0; this.life = 0; this.sup = 0;
  }

  init(root) { root.add(this.plane.group); }

  show(title, subtitle, seconds) {
    const pl = this.plane, ctx = pl.begin(1200, 340);
    // dark band with fading ends for legibility against a bright sky
    const g = ctx.createLinearGradient(0, 0, 1200, 0);
    g.addColorStop(0, 'rgba(10,6,14,0)'); g.addColorStop(0.2, 'rgba(10,6,14,0.55)'); g.addColorStop(0.8, 'rgba(10,6,14,0.55)'); g.addColorStop(1, 'rgba(10,6,14,0)');
    ctx.fillStyle = g; ctx.fillRect(0, 70, 1200, subtitle ? 230 : 190);
    const lg = ctx.createLinearGradient(0, 0, 1200, 0);
    lg.addColorStop(0, 'rgba(242,196,109,0)'); lg.addColorStop(0.5, 'rgba(242,196,109,0.9)'); lg.addColorStop(1, 'rgba(242,196,109,0)');
    ctx.fillStyle = lg; ctx.fillRect(0, 70, 1200, 2); ctx.fillRect(0, (subtitle ? 300 : 260) - 2, 1200, 2);
    // title: outline + gold gradient + ember glow
    ctx.font = font(150, '900'); ctx.textAlign = 'center'; ctx.textBaseline = 'alphabetic';
    ctx.lineWidth = 10; ctx.strokeStyle = 'rgba(30,12,4,0.85)'; ctx.lineJoin = 'round';
    spacedText(ctx, String(title), 600, 225, 8, 'center', true);
    goldText(ctx, String(title), 600, 225, 150, { family: undefined, weight: '900', spacing: 8, glow: 40 });
    if (subtitle) {
      ctx.font = font(44, '700'); ctx.fillStyle = C.ink; ctx.textAlign = 'center';
      ctx.shadowColor = 'rgba(0,0,0,0.8)'; ctx.shadowBlur = 8;
      ctx.fillText(fit(ctx, subtitle, 1000), 600, 280);
      ctx.shadowBlur = 0;
    }
    pl.end();
    this.t = 0; this.life = seconds;
    pl.group.visible = this.ui.game.rig.isXR;
    if (pl.group.visible) this._place();
  }

  _place() {
    const rig = this.ui.game.rig, pl = this.plane.group;
    const yaw = rig.headYaw;
    pl.position.set(rig.head.x - Math.sin(yaw) * 3, rig.head.y + 0.35, rig.head.z - Math.cos(yaw) * 3);
    pl.rotation.set(0, yaw, 0);
  }

  lateUpdate(dt) {
    const pl = this.plane;
    if (!pl.group.visible) return;
    if (!this.ui.game.rig.isXR) { pl.group.visible = false; return; }
    this.t += dt;
    const fin = clamp(this.t / 0.3, 0, 1), fout = clamp((this.life - this.t) / 0.7, 0, 1);
    // fade out while a menu panel is up (the banner draws without depth test and would cover it)
    const menuUp = this.ui.menuPanel.group.visible ? 1 : 0;
    this.sup += (menuUp - this.sup) * Math.min(1, dt * 10);
    const a = Math.min(fin, fout) * (1 - this.sup);
    pl.material.opacity = a;
    const e = 1 - Math.pow(1 - fin, 3);
    pl.group.scale.setScalar(0.8 + 0.2 * e + 0.03 * (1 - fout));
    if (this.t >= this.life) pl.group.visible = false;
  }
}

// =====================================================================================================
export class Toast {
  constructor(ui) {
    this.ui = ui;
    // canvas tall enough for two wrapped lines; begin() crops to the used height, so one-line toasts stay compact
    this.plane = new CanvasPlane(ui.game.renderer, { w: 1100, h: 168, mpp: 0.0007, dpr: ui.highDpr ? 1.5 : 1.25, renderOrder: 25, depthTest: false, name: 'ui-toast' });
    this.t = 0; this.life = 0; this.yaw = 0;
    this.lines = [];            // lines drawn by the last show() (read by tests)
  }

  init(root) { root.add(this.plane.group); }

  show(text, seconds) {
    const pl = this.plane;
    text = String(text ?? '');
    // One line at 40 px when it fits, else wrap to two lines at 34 px. In VR the button controls are taught
    // only through these toasts (tutorial / first-run sandbox hints), so they must not be cut off.
    let ctx = pl.ctx, size = 40, lines = [text];
    ctx.font = font(size, '700');
    if (ctx.measureText(text).width > 980) {
      size = 34; ctx.font = font(size, '700');
      lines = wrap(ctx, text, 980);
      if (lines.length > 2) lines = [lines[0], fit(ctx, lines.slice(1).join(''), 980)];
    }
    const lh = Math.round(size * 1.25), boxH = 88 + (lines.length - 1) * lh;
    ctx = pl.begin(1100, boxH + 24);
    ctx.font = font(size, '700');
    let tw = 0;
    for (const l of lines) tw = Math.max(tw, ctx.measureText(l).width);
    tw = Math.min(980, tw);
    const w = tw + 120, x = (1100 - w) / 2, cy = 12 + boxH / 2;
    rr(ctx, x, 12, w, boxH, 44);
    const g = ctx.createLinearGradient(0, 12, 0, 12 + boxH);
    g.addColorStop(0, 'rgba(30,22,40,0.92)'); g.addColorStop(1, 'rgba(12,8,18,0.92)');
    ctx.fillStyle = g; ctx.fill();
    ctx.strokeStyle = 'rgba(242,196,109,0.7)'; ctx.lineWidth = 2; ctx.stroke();
    ctx.fillStyle = C.gold; diamond(ctx, x + 34, cy, 7); diamond(ctx, x + w - 34, cy, 7);
    ctx.fillStyle = C.ink; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    const y0 = cy + 2 - (lines.length - 1) * lh / 2;
    for (let i = 0; i < lines.length; i++) ctx.fillText(fit(ctx, lines[i], 980), 550, y0 + i * lh);
    this.lines = lines;
    pl.end();
    this.t = 0; this.life = seconds;
    const rig = this.ui.game.rig;
    if (!pl.group.visible) this.yaw = rig.headYaw;
    pl.group.visible = rig.isXR;
  }

  lateUpdate(dt) {
    const pl = this.plane;
    if (!pl.group.visible) return;
    const rig = this.ui.game.rig;
    if (!rig.isXR) { pl.group.visible = false; return; }
    this.t += dt;
    // lazily follow head yaw (comfortable: not rigidly head-locked)
    let dy = rig.headYaw - this.yaw;
    dy = Math.atan2(Math.sin(dy), Math.cos(dy));
    this.yaw += dy * Math.min(1, dt * (Math.abs(dy) > 0.5 ? 6 : 2.5));
    const fin = clamp(this.t / 0.2, 0, 1), fout = clamp((this.life - this.t) / 0.4, 0, 1);
    const menu = this.ui.menuPanel;
    if (menu.group.visible) {
      // a menu is up: dock just below its bottom edge, slightly in front, so it never covers buttons
      _tv.set(0, -(menu.heightM * 0.5 + pl.heightM * 0.5 + 0.02), 0.03).applyQuaternion(menu.group.quaternion).add(menu.group.position);
      pl.group.position.copy(_tv);
      pl.group.quaternion.copy(menu.group.quaternion);
      this.yaw = rig.headYaw;
    } else {
      const d = 1.4, h = rig.head;
      pl.group.position.set(h.x - Math.sin(this.yaw) * d, h.y - 0.42, h.z - Math.cos(this.yaw) * d);
      pl.group.rotation.set(0.26, this.yaw, 0, 'YXZ');
    }
    pl.material.opacity = Math.min(fin, fout);
    pl.group.position.y -= (1 - fin) * 0.03;
    if (this.t >= this.life) pl.group.visible = false;
  }
}

// =====================================================================================================
/** Comfort vignette + low-HP pulse: a ring around the view at the head (works in XR and flat). */
export class Vignette {
  constructor(ui) {
    this.ui = ui;
    const geo = new THREE.RingGeometry(1, 2, 64, 1);
    this.mat = new THREE.ShaderMaterial({
      uniforms: { uInner: { value: 1 }, uOuter: { value: 3 }, uDist: { value: 0.6 }, uColor: { value: new THREE.Color(0, 0, 0) }, uAlpha: { value: 0 }, uFade: { value: 0.35 } },
      vertexShader: `uniform float uInner; uniform float uOuter; uniform float uDist; varying float vR;
        void main() {
          float r = length(position.xy);
          float t = clamp(r - 1.0, 0.0, 1.0);
          vR = mix(uInner, uOuter, t);
          vec2 dir = position.xy / max(r, 1e-4);
          vec3 p = vec3(dir * vR, -uDist);
          gl_Position = projectionMatrix * modelViewMatrix * vec4(p, 1.0);
        }`,
      fragmentShader: `uniform vec3 uColor; uniform float uAlpha; uniform float uInner; uniform float uFade; varying float vR;
        void main() { float a = smoothstep(uInner, uInner + uFade, vR) * uAlpha; gl_FragColor = vec4(uColor, a);
          #include <colorspace_fragment>
        }`,
      transparent: true, depthWrite: false, depthTest: false, toneMapped: false, fog: false,
    });
    this.mesh = new THREE.Mesh(geo, this.mat);
    this.mesh.name = 'ui-vignette';
    this.mesh.renderOrder = 15;
    this.mesh.frustumCulled = false;
    this.comfort = 0;
    this.low = 0;
    this._dark = new THREE.Color(0, 0, 0);
    this._red = new THREE.Color('#5a0008');
  }

  init(root) { root.add(this.mesh); }

  lateUpdate(dt) {
    const g = this.ui.game, rig = g.rig, p = g.player;
    const want = p && g.settings.vignette !== false ? clamp(p.vignette || 0, 0, 1) : 0;
    this.comfort = damp(this.comfort, want, want > this.comfort ? 8 : 4, dt);
    const dead = !!p && !p.alive;
    const frac = p && p.alive ? p.hp / (p.maxHp || 100) : 1;
    let lowTarget = frac < 0.3 && !this.ui.isMenuOpen() ? (0.3 - frac) / 0.3 : 0;
    if (dead && !this.ui.isMenuOpen()) lowTarget = 1;          // dark red tunnel through the respawn wait
    this.low = damp(this.low, lowTarget, 3, dt);
    const pulse = this.low > 0.01 ? this.low * (0.32 + 0.16 * Math.sin(rig.time * 2.6)) : 0;
    const strength = Math.max(this.comfort, pulse);
    if (strength < 0.01) { this.mesh.visible = false; return; }
    this.mesh.visible = true;
    this.mesh.position.copy(rig.head);
    this.mesh.quaternion.copy(rig.headQuat);
    const u = this.mat.uniforms;
    // comfort tunnel narrows with strength; the low-HP pulse stays at the periphery
    const red = pulse > this.comfort ? 1 : 0;
    u.uColor.value.copy(this._dark).lerp(this._red, red);
    const s = red ? 0.35 + pulse * 0.4 : strength;
    u.uInner.value = 0.6 * (1.25 - s * 1.0);    // metres at uDist 0.6 (≈ 46° → 16° half-angle)
    u.uOuter.value = 3.0;
    u.uFade.value = red ? 0.4 : 0.3;
    u.uAlpha.value = red ? Math.min(0.75, pulse * 1.6) : Math.min(0.95, 0.4 + strength);
  }
}
