// XR laser pointer (one per hand): thin glowing laser from the aim pose, a cursor dot on the panel,
// and a glow highlight over the hovered widget. Trigger press/release on a widget = click (sliders drag).
// Hit tests are analytic ray/plane tests against Panel objects (no Raycaster, no allocations).
import * as THREE from 'three';

const _hit = { distance: 0, lx: 0, ly: 0, px: 0, py: 0, point: new THREE.Vector3() };

// ---------------------------------------------------------------- shared geometry / materials
let LASER_GEO = null, CURSOR_GEO = null;
function laserGeo() {
  if (LASER_GEO) return LASER_GEO;
  // open cylinder along -Z from 0 to -1 (uv.y = 0 at the hand, 1 at the far end)
  const g = new THREE.CylinderGeometry(1, 1, 1, 6, 1, true);
  g.translate(0, 0.5, 0);
  g.rotateX(-Math.PI / 2);
  LASER_GEO = g;
  return g;
}
function cursorGeo() { return CURSOR_GEO || (CURSOR_GEO = new THREE.CircleGeometry(1, 28)); }

export function makeLaserMaterial() {
  return new THREE.ShaderMaterial({
    uniforms: { uColor: { value: new THREE.Color('#ffc46d') }, uAlpha: { value: 0.8 }, uEnd: { value: 0.15 } },
    vertexShader: `varying float vT; void main() { vT = uv.y; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
    fragmentShader: `uniform vec3 uColor; uniform float uAlpha; uniform float uEnd; varying float vT;
      void main() { float a = mix(0.95, uEnd, pow(vT, 0.8)) * smoothstep(0.0, 0.04, vT) * uAlpha;
        gl_FragColor = vec4(uColor, a);
        #include <colorspace_fragment>
      }`,
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false,
  });
}

function makeCursorMaterial() {
  return new THREE.ShaderMaterial({
    uniforms: { uColor: { value: new THREE.Color('#ffe2a6') }, uAlpha: { value: 1 }, uPress: { value: 0 } },
    vertexShader: `varying vec2 vP; void main() { vP = position.xy; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
    fragmentShader: `uniform vec3 uColor; uniform float uAlpha; uniform float uPress; varying vec2 vP;
      void main() { float r = length(vP);
        float dot = 1.0 - smoothstep(0.28, 0.36, r);
        float ring = smoothstep(0.55 - uPress * 0.2, 0.62 - uPress * 0.2, r) * (1.0 - smoothstep(0.78, 0.9, r));
        float glow = (1.0 - smoothstep(0.3, 1.0, r)) * 0.35;
        float a = max(max(dot, ring), glow) * uAlpha;
        gl_FragColor = vec4(mix(uColor, vec3(1.0), dot * 0.6), a);
        #include <colorspace_fragment>
      }`,
    transparent: true, depthWrite: false, depthTest: false, toneMapped: false, fog: false,
  });
}

/** Rounded-rect glow outline used for hovered widgets (and the wheel/HUD accents). */
export function makeHighlightMaterial() {
  return new THREE.ShaderMaterial({
    uniforms: {
      uSize: { value: new THREE.Vector2(1, 1) }, uRadius: { value: 0.01 }, uPad: { value: 0.012 },
      uColor: { value: new THREE.Color('#ffc46d') }, uAlpha: { value: 1 }, uPress: { value: 0 },
    },
    vertexShader: `varying vec2 vUv; void main() { vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
    fragmentShader: `uniform vec2 uSize; uniform float uRadius; uniform float uPad; uniform vec3 uColor; uniform float uAlpha; uniform float uPress;
      varying vec2 vUv;
      float sdRound(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
      void main() {
        vec2 p = (vUv - 0.5) * uSize;
        float d = sdRound(p, uSize * 0.5 - uPad, uRadius);
        float edge = exp(-abs(d) / (uPad * 0.22));
        float outer = d > 0.0 ? exp(-d / (uPad * 0.45)) * 0.5 : 0.0;
        float fill = d < 0.0 ? 0.07 + 0.16 * uPress : 0.0;
        float a = (edge * 0.85 + outer + fill) * uAlpha;
        gl_FragColor = vec4(uColor, a);
        #include <colorspace_fragment>
      }`,
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false,
  });
}

export class Pointer {
  constructor(ui, side) {
    this.ui = ui;
    this.side = side;
    this.hand = ui.game.rig.hands[side];
    // laser (child of the hand's aim pose)
    this.laserMat = makeLaserMaterial();
    this.laser = new THREE.Mesh(laserGeo(), this.laserMat);
    this.laser.name = `ui-laser-${side}`;
    this.laser.renderOrder = 30;
    this.laser.frustumCulled = false;
    this.laser.scale.set(0.0016, 0.0016, 1);
    this.hand.aimRoot.add(this.laser);
    // cursor dot
    this.cursorMat = makeCursorMaterial();
    this.cursor = new THREE.Mesh(cursorGeo(), this.cursorMat);
    this.cursor.renderOrder = 32;
    this.cursor.frustumCulled = false;
    this.cursor.scale.setScalar(0.014);
    ui.root.add(this.cursor);
    // widget highlight
    this.hlMat = makeHighlightMaterial();
    this.highlight = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), this.hlMat);
    this.highlight.renderOrder = 21;
    this.highlight.frustumCulled = false;
    this.highlight.visible = false;
    this.hoverKey = null;
    this.hoverPanel = null;
    this.pressKey = null;
    this.pressPanel = null;
    this.pressDrag = false;  // the current press is dragging a slider (UI throttles its redraws until release)
    this.press = 0;          // press animation 0..1
    this.active = false;
    this.lastHit = false;
    this.best = { distance: 0, lx: 0, ly: 0, px: 0, py: 0, point: new THREE.Vector3(), panel: null };
  }

  /** Hide everything (menu closed or flat mode). */
  setIdle() {
    this.active = false;
    this.laser.visible = false;
    this.cursor.visible = false;
    this.highlight.visible = false;
    this.hoverKey = null; this.hoverPanel = null; this.pressKey = null; this.pressPanel = null;
    if (this.pressDrag) { this.pressDrag = false; this.ui.endDrag?.(); }
  }

  /**
   * Per-frame input: hit test, hover, press/click. Called from ui.update (before gameplay).
   * Returns true if this pointer is over a panel (its trigger was consumed).
   */
  update(dt, panels) {
    const hand = this.hand;
    if (!hand.connected) { this.setIdle(); return false; }
    this.active = true;
    // nearest panel hit
    const _best = this.best;
    _best.panel = null; _best.distance = Infinity;
    for (const p of panels) {
      if (p.intersect(hand.aimPos, hand.aimDir, _hit) && _hit.distance < _best.distance) {
        _best.distance = _hit.distance; _best.lx = _hit.lx; _best.ly = _hit.ly; _best.px = _hit.px; _best.py = _hit.py;
        _best.point.copy(_hit.point); _best.panel = p;
      }
    }
    const panel = _best.panel;
    const region = panel ? panel.hit(_best.px, _best.py) : null;
    const key = region ? region.key : null;
    this.lastHit = !!panel;
    // hover feedback
    if (key !== this.hoverKey || panel !== this.hoverPanel) {
      if (region) { this.ui.sound('ui_hover', 0.5); hand.haptic(0.12, 12); }
      this.hoverKey = key; this.hoverPanel = panel;
    }
    // trigger: read edges BEFORE consuming (consume clears .down)
    const trig = hand.buttons.trigger;
    const down = trig.down, pressed = trig.pressed, up = trig.up;
    if (panel && (down || (pressed && !trig.consumed))) trig.consume();
    if (down && panel && trig.consumed) {
      this.pressKey = key; this.pressPanel = panel;
      if (region && region.drag) this._fire(region, panel, true);
    } else if (pressed && this.pressKey && region && region.drag && key === this.pressKey && panel === this.pressPanel) {
      this._fire(region, panel, true);    // slider drag
    }
    if (up || (!pressed && this.pressKey)) {
      if (this.pressKey && region && !region.drag && key === this.pressKey && panel === this.pressPanel) this._fire(region, panel, false);
      this.pressKey = null; this.pressPanel = null;
      if (this.pressDrag) { this.pressDrag = false; this.ui.endDrag?.(); }
    }
    this.press += ((this.pressKey && pressed ? 1 : 0) - this.press) * Math.min(1, dt * 18);
    this._region = region;
    return !!panel;
  }

  _fire(region, panel, drag) {
    const _best = this.best;
    const fx = Math.max(0, Math.min(1, (_best.px - region.x) / region.w));
    const fy = Math.max(0, Math.min(1, (_best.py - region.y) / region.h));
    if (!drag) { this.ui.sound('ui_click', 0.8); this.hand.haptic(0.45, 24); }
    if (drag) this.pressDrag = true;
    this.ui.activate(region, fx, fy, this.side, drag);
  }

  /** Visuals (after everything moved this frame). */
  lateUpdate(dt) {
    if (!this.active) return;
    const hit = this.lastHit;
    const len = hit ? this.best.distance : 1.4;
    this.laser.visible = true;
    this.laser.scale.z = Math.max(0.01, len);
    this.laserMat.uniforms.uEnd.value = hit ? 0.55 : 0.0;
    this.laserMat.uniforms.uAlpha.value = hit ? 0.95 : 0.45;
    const panel = this.hoverPanel || (hit ? this.best.panel : null);
    if (hit && panel) {
      this.cursor.visible = true;
      this.cursor.position.copy(this.best.point);
      this.cursor.quaternion.copy(panel.group.quaternion);
      this.cursor.scale.setScalar(0.012 + 0.004 * (1 - this.press));
      this.cursorMat.uniforms.uPress.value = this.press;
    } else this.cursor.visible = false;
    // highlight over the hovered widget
    const r = this._region;
    if (r && panel) {
      const hl = this.highlight;
      if (hl.parent !== panel.group) panel.group.add(hl);
      const m = panel.mpp, pad = 0.012;
      const w = r.w * m + pad * 2, h = r.h * m + pad * 2;
      hl.position.set(panel.localX(r.x + r.w / 2), panel.localY(r.y + r.h / 2), 0.002);
      hl.scale.set(w, h, 1);
      const u = this.hlMat.uniforms;
      u.uSize.value.set(w, h);
      u.uRadius.value = Math.min((r.r ?? 12) * m, Math.min(r.w, r.h) * m / 2);
      u.uPad.value = pad;
      u.uPress.value = this.press;
      u.uAlpha.value = 0.75 + 0.25 * this.press;
      hl.visible = true;
    } else this.highlight.visible = false;
  }
}

