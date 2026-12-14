// Player rig: dolly (play-space origin), camera (head), two hands with unified button state.
// Works in immersive-vr (Quest Touch controllers via xr-standard gamepads) and in flat desktop mode
// (mouse + keyboard drive the same Hand objects). Gameplay code ONLY reads Hand / Rig fields.
import * as THREE from 'three';
import { clamp, damp } from './math.js';

const HIST = 32;            // hand position history samples
const _m = new THREE.Matrix4();
const _v = new THREE.Vector3();
const _v2 = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _qInv = new THREE.Quaternion();
const _e = new THREE.Euler(0, 0, 0, 'YXZ');
const _sc = new THREE.Vector3();
const AIM_OFFSET_Q = new THREE.Quaternion().setFromEuler(new THREE.Euler(-0.55, 0, 0)); // flat-mode aim tilt

export class Button {
  constructor() { this.value = 0; this.pressed = false; this.down = false; this.up = false; this.held = 0; this.consumed = false; }
  set(pressed, value, dt) {
    const was = this.pressed;
    this.value = value; this.pressed = pressed;
    this.down = pressed && !was; this.up = !pressed && was;
    this.held = pressed ? this.held + dt : 0;
    if (!pressed) this.consumed = false;
  }
  /** Mark as used (e.g. by the UI) so gameplay ignores it until released. */
  consume() { this.consumed = true; this.down = false; }
  get active() { return this.pressed && !this.consumed; }
  get fresh() { return this.down && !this.consumed; }
}

export class Hand {
  constructor(rig, side) {
    this.rig = rig;
    this.side = side;                    // 'left' | 'right'
    this.connected = false;
    this.pos = new THREE.Vector3();      // world grip position
    this.quat = new THREE.Quaternion();  // world grip orientation
    this.aimPos = new THREE.Vector3();   // world target-ray origin
    this.aimDir = new THREE.Vector3(0, 0, -1); // world target-ray direction (unit)
    this.aimQuat = new THREE.Quaternion();
    this.vel = new THREE.Vector3();      // world-axis velocity relative to the rig (m/s), smoothed
    this.speed = 0;
    this.localPos = new THREE.Vector3(); // position in rig (dolly) space (tracking metres: dolly scale divided out)
    this.buttons = {
      trigger: new Button(), grip: new Button(), primary: new Button(), secondary: new Button(),
      stick: new Button(), thumbrest: new Button(),
    };
    this.stick = new THREE.Vector2();
    /** Root object placed at the grip pose every frame: attach hand/wand visuals here. */
    this.root = new THREE.Group();
    this.root.name = `hand-${side}`;
    this.aimRoot = new THREE.Group();
    this.source = null;
    this.gamepad = null;
    this._hist = new Float32Array(HIST * 4);   // local x,y,z,t
    this._histHead = 0;
    this._histCount = 0;
    this._prevLocal = new THREE.Vector3();
    this._hasPrev = false;
    this.hapticEnabled = true;
  }

  /** Pulse haptics (0..1, ms). No-op in flat mode or when unsupported. */
  haptic(intensity = 0.5, ms = 40) {
    if (!this.hapticEnabled) return;
    const gp = this.gamepad;
    if (!gp) return;
    try {
      const a = gp.hapticActuators && gp.hapticActuators[0];
      if (a && a.pulse) { a.pulse(clamp(intensity, 0, 1), ms); return; }
      if (gp.vibrationActuator && gp.vibrationActuator.playEffect) {
        gp.vibrationActuator.playEffect('dual-rumble', { duration: ms, strongMagnitude: intensity, weakMagnitude: intensity });
      }
    } catch (e) { /* ignore */ }
  }

  _pushHistory(t) {
    const i = this._histHead * 4, h = this._hist;
    h[i] = this.localPos.x; h[i + 1] = this.localPos.y; h[i + 2] = this.localPos.z; h[i + 3] = t;
    this._histHead = (this._histHead + 1) % HIST;
    if (this._histCount < HIST) this._histCount++;
  }

  /** World position the hand had `secondsAgo` ago (expressed in the CURRENT rig frame). */
  pastPosition(secondsAgo, out) {
    const h = this._hist, now = this.rig.time;
    let best = -1;
    for (let k = 1; k <= this._histCount; k++) {
      const idx = ((this._histHead - k) % HIST + HIST) % HIST;
      best = idx;
      if (now - h[idx * 4 + 3] >= secondsAgo) break;
    }
    if (best < 0) return out.copy(this.pos);
    out.set(h[best * 4], h[best * 4 + 1], h[best * 4 + 2]);
    return out.applyMatrix4(this.rig.dolly.matrixWorld);
  }

  resetHistory() { this._histCount = 0; this._hasPrev = false; this.vel.set(0, 0, 0); this.speed = 0; }

  _updateKinematics(dt, t) {
    // local position relative to the rig. The dolly scale (morph view scale, Rig.setWorldScale) is divided out so the
    // history is in tracking space and pastPosition maps it back through the full dolly matrix exactly once; the
    // velocity is scaled back to world metres (a giant's hand moves s times faster), and a scale ease alone causes none
    const ds = this.rig.dolly.scale.x || 1;
    _qInv.copy(this.rig.dolly.quaternion).invert();
    this.localPos.copy(this.pos).sub(this.rig.dolly.position).applyQuaternion(_qInv).divideScalar(ds);
    if (this._hasPrev && dt > 0) {
      _v.copy(this.localPos).sub(this._prevLocal).multiplyScalar(ds / dt).applyQuaternion(this.rig.dolly.quaternion);
      if (_v.lengthSq() > 40 * 40) _v.setLength(40);   // tracking glitch guard
      this.vel.lerp(_v, 1 - Math.exp(-dt * 30));
    }
    this.speed = this.vel.length();
    this._prevLocal.copy(this.localPos);
    this._hasPrev = true;
    this._pushHistory(t);
    this.root.position.copy(this.pos);
    this.root.quaternion.copy(this.quat);
    this.aimRoot.position.copy(this.aimPos);
    this.aimRoot.quaternion.copy(this.aimQuat);
  }
}

export class Rig {
  constructor(game) {
    this.game = game;
    this.renderer = game.renderer;
    this.dolly = new THREE.Group();
    this.dolly.name = 'dolly';
    this.camera = new THREE.PerspectiveCamera(72, innerWidth / innerHeight, 0.05, 400);
    this.dolly.add(this.camera);
    this.head = new THREE.Vector3();        // world head (eye centre) position
    this.headQuat = new THREE.Quaternion(); // world head orientation
    this.headForward = new THREE.Vector3(0, 0, -1);
    this.headYaw = 0;
    this.time = 0;
    this.hands = { left: new Hand(this, 'left'), right: new Hand(this, 'right') };
    this.xrControllers = [];
    this.mode = 'flat';                     // 'flat' | 'xr'
    // global actions (rebuilt every frame)
    this.move = new THREE.Vector2();        // x = right, y = forward
    this.moveSide = 'left';                 // XR: which hand's stick moves (the other turns), from settings.dominant
    this.turnSnap = 0;                      // -1 / 0 / +1 this frame (positive = turn right)
    this.turnSmooth = 0;                    // -1..1 stick value
    this.jump = new Button();
    this.sprint = false;
    this.menu = new Button();
    this.slotKey = 0;                       // flat: digit pressed this frame (1..9), 0 = none
    this.slotShift = false;
    this._stickTurnLatch = false;
    // flat-mode state
    this.flat = { yaw: 0, pitch: 0, keys: new Set(), mouse: [false, false, false], wheel: 0, locked: false, lagL: new THREE.Vector3(), lagR: new THREE.Vector3(), mdx: 0, mdy: 0 };
    this.eyeHeight = 1.62;
    this.inputBlocked = false;              // set by UI when a modal menu owns the input
    // morph view scale (setWorldScale): uniform dolly scale + world-y eye shift, eased in real time
    this.eyeShift = 0;                      // world metres the dolly sits above the feet (Player adds it)
    this._ws = { from: 1, to: 1, eFrom: 0, eTo: 0, t: 0, dur: 0, near: 0.05, far: 400 };
    this._fade = null;                      // comfort fade sphere (lazy)
    this._fadeT = 0; this._fadeDur = 0;
  }

  init(scene) {
    scene.add(this.dolly);
    scene.add(this.hands.left.root, this.hands.right.root, this.hands.left.aimRoot, this.hands.right.aimRoot);
    this.camera.position.set(0, this.eyeHeight, 0);
    const xr = this.renderer.xr;
    for (let i = 0; i < 2; i++) {             // always create 0 AND 1 (three quirk)
      const ray = xr.getController(i), grip = xr.getControllerGrip(i);
      this.dolly.add(ray, grip);
      const c = { ray, grip, hand: null };
      ray.addEventListener('connected', (e) => {
        const side = e.data.handedness === 'left' ? 'left' : 'right';
        c.hand = this.hands[side];
        c.hand.source = e.data; c.hand.gamepad = e.data.gamepad || null; c.hand.connected = true;
        c.hand.resetHistory();
      });
      ray.addEventListener('disconnected', () => {
        if (c.hand) { c.hand.connected = false; c.hand.source = null; c.hand.gamepad = null; }
        c.hand = null;
      });
      this.xrControllers.push(c);
    }
    xr.addEventListener('sessionstart', () => { this.mode = 'xr'; this.camera.position.set(0, 0, 0); });
    xr.addEventListener('sessionend', () => { this.mode = 'flat'; this.camera.position.set(0, this.eyeHeight, 0); this.camera.quaternion.identity(); });
    this._bindFlat();
  }

  _bindFlat() {
    const f = this.flat, el = this.renderer.domElement;
    addEventListener('keydown', (e) => {
      if (e.repeat) return;
      f.keys.add(e.code);
      if (e.code.startsWith('Digit')) { const n = +e.code.slice(5); if (n >= 1 && n <= 9) { this.slotKey = n; this.slotShift = e.shiftKey; } }
      if (e.code === 'Tab') e.preventDefault();
    });
    addEventListener('keyup', (e) => f.keys.delete(e.code));
    addEventListener('blur', () => { f.keys.clear(); f.mouse[0] = f.mouse[1] = f.mouse[2] = false; });
    el.addEventListener('contextmenu', (e) => e.preventDefault());
    el.addEventListener('mousedown', (e) => {
      if (this.mode !== 'flat') return;
      if (!f.locked && this.game.wantsPointerLock && this.game.wantsPointerLock()) {
        // the click that recaptures the mouse must not also cast a spell
        try { const r = el.requestPointerLock?.(); if (r && r.catch) r.catch(() => {}); } catch (err) { /* ignore */ }
        return;
      }
      f.mouse[e.button] = true;
    });
    addEventListener('mouseup', (e) => { f.mouse[e.button] = false; });
    addEventListener('wheel', (e) => { f.wheel += Math.sign(e.deltaY); }, { passive: true });
    document.addEventListener('pointerlockchange', () => {
      const was = f.locked;
      f.locked = document.pointerLockElement === el;
      // Esc releases pointer lock (the browser eats that key press): treat losing the lock mid-match as a pause
      if (was && !f.locked && this.mode === 'flat') {
        f.mouse[0] = f.mouse[1] = f.mouse[2] = false;
        f.keys.delete('Escape');            // the same Esc must not toggle the pause menu shut again next frame
        const g = this.game, ui = g.ui, cur = g.modes?.current?.id;
        if (cur && cur !== 'title' && cur !== 'online' && !ui?.isMenuOpen?.()) ui?.showPause?.();
      }
    });
    addEventListener('mousemove', (e) => {
      if (!f.locked) return;
      f.mdx += e.movementX; f.mdy += e.movementY;
    });
  }

  get isXR() { return this.mode === 'xr'; }

  /** Called at the top of the frame (before any gameplay). */
  update(dt, frame) {
    this.time += dt;
    if (this._ws.t < this._ws.dur) this._stepScale(dt);
    if (this._fadeDur > 0) this._stepFade(dt);
    this.dolly.updateMatrixWorld(true);
    if (this.isXR) this._updateXR(dt);
    else this._updateFlat(dt);
    this.headForward.set(0, 0, -1).applyQuaternion(this.headQuat);
    this.headYaw = Math.atan2(-this.headForward.x, -this.headForward.z);
    this.hands.left._updateKinematics(dt, this.time);
    this.hands.right._updateKinematics(dt, this.time);
  }

  _updateXR(dt) {
    const xr = this.renderer.xr;
    xr.updateCamera(this.camera);
    const cams = xr.getCamera().cameras;
    if (cams.length >= 2) {
      _v.setFromMatrixPosition(cams[0].matrixWorld);
      _v2.setFromMatrixPosition(cams[1].matrixWorld);
      this.head.addVectors(_v, _v2).multiplyScalar(0.5);
      cams[0].matrixWorld.decompose(_v, this.headQuat, _sc);   // decompose: the dolly may carry a uniform scale
    } else {
      this.camera.getWorldPosition(this.head);
      this.camera.getWorldQuaternion(this.headQuat);
    }
    for (const c of this.xrControllers) {
      const hand = c.hand;
      if (!hand) continue;
      c.grip.matrixWorld.decompose(hand.pos, hand.quat, _v);
      c.ray.matrixWorld.decompose(hand.aimPos, hand.aimQuat, _v);
      hand.aimDir.set(0, 0, -1).applyQuaternion(hand.aimQuat);
      const gp = hand.gamepad;
      const b = hand.buttons;
      if (gp) {
        const B = gp.buttons;
        const b0 = B[0] || NULL_BTN, b1 = B[1] || NULL_BTN, b3 = B[3] || NULL_BTN;
        const b4 = B[4] || NULL_BTN, b5 = B[5] || NULL_BTN, b6 = B[6] || NULL_BTN;
        b.trigger.set(b0.value > 0.55 || (b0.pressed && b0.value === 0), b0.value, dt);
        b.grip.set(b1.value > 0.5 || (b1.pressed && b1.value === 0), b1.value, dt);
        b.stick.set(b3.pressed, b3.value, dt);
        b.primary.set(b4.pressed, b4.value, dt);
        b.secondary.set(b5.pressed, b5.value, dt);
        b.thumbrest.set(b6.touched || b6.pressed, 0, dt);
        const ax = gp.axes;
        const sx = ax.length >= 4 ? (ax[2] || 0) : (ax[0] || 0);
        const sy = ax.length >= 4 ? (ax[3] || 0) : (ax[1] || 0);
        hand.stick.set(Math.abs(sx) > 0.12 ? sx : 0, Math.abs(sy) > 0.12 ? -sy : 0); // y: forward = +
      }
    }
    const L = this.hands.left, R = this.hands.right;
    // stick roles follow settings.dominant: right-handed = move on the left stick, turn on the right (swapped for
    // left-handed players). moveSide is public so the spell wheel can tell which role a stick has.
    const lefty = this.game.settings?.dominant === 'left';
    const MV = lefty ? R : L, TN = lefty ? L : R;
    this.moveSide = MV.side;
    this.move.copy(MV.stick);
    if (this.move.lengthSq() > 1) this.move.normalize();
    this.sprint = MV.buttons.stick.pressed || this.move.length() > 0.97 && MV.buttons.stick.held > 0;
    // turn
    const rx = TN.stick.x;
    this.turnSnap = 0;
    if (!this._stickTurnLatch && Math.abs(rx) > 0.7) { this.turnSnap = Math.sign(rx); this._stickTurnLatch = true; }
    if (Math.abs(rx) < 0.35) this._stickTurnLatch = false;
    this.turnSmooth = Math.abs(rx) > 0.2 ? rx : 0;
    this.jump.set(R.buttons.secondary.pressed, 0, dt);
    this.menu.set(L.buttons.secondary.pressed, 0, dt);
    if (this.inputBlocked) { this.move.set(0, 0); this.turnSnap = 0; this.turnSmooth = 0; }
  }

  _updateFlat(dt) {
    const f = this.flat, k = f.keys;
    // look
    const sens = 0.0022;
    f.yaw -= f.mdx * sens; f.pitch -= f.mdy * sens;
    f.pitch = clamp(f.pitch, -1.45, 1.45);
    const lookDX = f.mdx, lookDY = f.mdy;
    f.mdx = 0; f.mdy = 0;
    if (k.has('ArrowLeft')) f.yaw += 2.2 * dt;
    if (k.has('ArrowRight')) f.yaw -= 2.2 * dt;
    _e.set(f.pitch, f.yaw, 0, 'YXZ');
    this.camera.quaternion.setFromEuler(_e);
    this.camera.position.set(0, this.eyeHeight, 0);
    this.camera.updateMatrixWorld(true);
    this.camera.getWorldPosition(this.head);
    this.camera.getWorldQuaternion(this.headQuat);
    // move
    let mx = 0, my = 0;
    if (k.has('KeyW') || k.has('ArrowUp')) my += 1;
    if (k.has('KeyS') || k.has('ArrowDown')) my -= 1;
    if (k.has('KeyD')) mx += 1;
    if (k.has('KeyA')) mx -= 1;
    this.move.set(mx, my);
    if (this.move.lengthSq() > 1) this.move.normalize();
    this.sprint = k.has('ShiftLeft') || k.has('ShiftRight');
    this.turnSnap = 0; this.turnSmooth = 0;
    this.jump.set(k.has('Space'), 0, dt);
    this.menu.set(k.has('Tab') || k.has('KeyM') || k.has('Escape') && !f.locked, 0, dt);
    // hands: offsets in head space, lagging behind fast look motion so swings produce velocity
    const L = this.hands.left, R = this.hands.right;
    L.connected = R.connected = true;
    const swingX = clamp(-lookDX * 0.004, -0.5, 0.5), swingY = clamp(lookDY * 0.004, -0.4, 0.4);
    for (let i = 0; i < 2; i++) {
      const hand = i === 0 ? L : R;
      const sx = hand.side === 'left' ? -1 : 1;
      const lag = hand.side === 'left' ? f.lagL : f.lagR;
      lag.x = damp(lag.x, swingX, 6, dt); lag.y = damp(lag.y, swingY, 6, dt);
      _v.set(0.22 * sx + lag.x, -0.28 + lag.y, -0.42).multiplyScalar(this.worldScale).applyQuaternion(this.headQuat).add(this.head);
      hand.pos.copy(_v);
      hand.quat.copy(this.headQuat).multiply(AIM_OFFSET_Q);
      hand.aimPos.copy(hand.pos);
      // aim at the crosshair point 30 m ahead so both hands converge on the screen centre
      _v2.set(0, 0, -30).applyQuaternion(this.headQuat).add(this.head);
      hand.aimDir.copy(_v2).sub(hand.pos).normalize();
      _m.lookAt(hand.aimPos, _v2, _v.set(0, 1, 0));
      hand.aimQuat.setFromRotationMatrix(_m);
    }
    const b = R.buttons, a = L.buttons;
    b.trigger.set(f.mouse[0], f.mouse[0] ? 1 : 0, dt);
    a.trigger.set(f.mouse[2], f.mouse[2] ? 1 : 0, dt);
    b.grip.set(k.has('KeyE'), k.has('KeyE') ? 1 : 0, dt);
    a.grip.set(k.has('KeyQ'), k.has('KeyQ') ? 1 : 0, dt);
    b.primary.set(k.has('KeyF'), 0, dt);
    a.primary.set(k.has('KeyG'), 0, dt);
    b.secondary.set(false, 0, dt); a.secondary.set(false, 0, dt);
    b.stick.set(f.mouse[1], 0, dt); a.stick.set(false, 0, dt);
    // mouse wheel acts like the right stick horizontally (spell wheel scrolling)
    R.stick.set(f.wheel > 0 ? 1 : f.wheel < 0 ? -1 : 0, 0); L.stick.set(0, 0);
    f.wheel = 0;
    if (this.inputBlocked) this.move.set(0, 0);
  }

  /** Clear per-frame one-shot inputs (call at the very end of the frame). */
  endFrame() { this.slotKey = 0; this.slotShift = false; }

  /**
   * Rotate the play space around the head by `angle` radians (positive = turn right).
   * resetHistory=false keeps hand velocity/history (smooth turn: velocity is tracked in dolly-local space).
   */
  turn(angle, resetHistory = true) {
    const p = this.dolly.position, h = this.head;
    const a = -angle, c = Math.cos(a), s = Math.sin(a);
    const dx = p.x - h.x, dz = p.z - h.z;
    p.x = h.x + dx * c + dz * s; p.z = h.z - dx * s + dz * c;
    this.dolly.rotation.y += a;
    this.dolly.updateMatrixWorld(true);
    if (!this.isXR) this.flat.yaw += 0; // flat yaw is independent of dolly
    if (resetHistory) { this.hands.left.resetHistory(); this.hands.right.resetHistory(); }
  }

  // ------------------------------------------------------------------ morph view scale (docs/CONTRACTS.md §Morph)
  /** Current uniform view scale (1 = human). */
  get worldScale() { return this.dolly.scale.x; }

  /**
   * Scale the player's view (stereo baseline, eye height, hand reach) uniformly to `s` (0.2..5) over `ease` seconds
   * (smoothstep, real time; 0 = now), pivoting on the head so it does not slide sideways. `eyeShift` = world metres
   * added to the dolly height above the feet (forms with a low / high eye). Camera near / far are divided by the scale
   * so the clip distances stay the same in world metres.
   */
  setWorldScale(s, ease = 0, eyeShift = 0) {
    const w = this._ws;
    s = clamp(+s || 1, 0.2, 5);
    w.from = this.dolly.scale.x; w.to = s; w.eFrom = this.eyeShift; w.eTo = +eyeShift || 0;
    w.t = 0; w.dur = Math.max(0, +ease || 0);
    if (w.dur <= 0) { w.dur = 1; w.t = 1; this._applyScale(s, w.eTo); }
    return s;
  }

  /** True while a setWorldScale ease is running. */
  get scaling() { return this._ws.t < this._ws.dur; }

  _stepScale(dt) {
    const w = this._ws;
    w.t = Math.min(w.dur, w.t + dt);
    const x = w.t / w.dur, k = x * x * (3 - 2 * x);
    this._applyScale(w.from + (w.to - w.from) * k, w.eFrom + (w.eTo - w.eFrom) * k);
  }

  _applyScale(s, eye) {
    const d = this.dolly, old = d.scale.x;
    if (old === 1 && s !== 1) { this._ws.near = this.camera.near; this._ws.far = this.camera.far; }
    if (s !== old) {
      // pivot on the head (xz): the head stays above the same world point, the capsule does not have to chase it
      const k = s / old, p = d.position, hx = this.head.x, hz = this.head.z;
      p.x = hx + (p.x - hx) * k; p.z = hz + (p.z - hz) * k;
      d.scale.setScalar(s);
      this.camera.near = this._ws.near / s; this.camera.far = this._ws.far / s;
      this.camera.updateProjectionMatrix();
    }
    d.position.y += eye - this.eyeShift;
    this.eyeShift = eye;
    d.updateMatrixWorld(true);
  }

  /** Comfort fade-through-tint (r, g, b 0..1): a head-locked veil that peaks at 45 % opacity mid-way. */
  comfortFade(r, g, b, seconds = 0.5) {
    if (!this._fade) {
      const mat = new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0, side: THREE.BackSide, depthTest: false, depthWrite: false, fog: false, toneMapped: false });
      const m = this._fade = new THREE.Mesh(new THREE.SphereGeometry(0.3, 12, 8), mat);
      m.name = 'morph-fade'; m.renderOrder = 998; m.frustumCulled = false; m.visible = false;
      this.camera.add(m);
    }
    this._fade.material.color.setRGB(r, g, b);
    this._fadeT = 0; this._fadeDur = Math.max(0.1, seconds);
    this._fade.visible = true;
  }

  /** Current comfort fade opacity (tests). */
  get fadeOpacity() { return this._fade && this._fade.visible ? this._fade.material.opacity : 0; }

  _stepFade(dt) {
    this._fadeT += dt;
    const x = this._fadeT / this._fadeDur, m = this._fade;
    if (x >= 1) { m.material.opacity = 0; m.visible = false; this._fadeDur = 0; return; }
    m.material.opacity = 0.45 * Math.sin(Math.PI * x);
  }

  /** Head position relative to the dolly, in dolly-local XZ (for the body capsule). */
  headLocal(out) {
    _q.copy(this.dolly.quaternion).invert();
    return out.copy(this.head).sub(this.dolly.position).applyQuaternion(_q);
  }
}

const NULL_BTN = { pressed: false, touched: false, value: 0 };
