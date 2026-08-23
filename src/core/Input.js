// ============================================================
// 入力: キーボード / マウス(ポインタロック) / ゲームパッド
// バッファリング付き — 先行入力を受け付けてコンボを繋げやすくする
// ============================================================
import { clamp } from './util.js';

const DEFAULT_BINDS = {
  forward: ['KeyW', 'ArrowUp'],
  back: ['KeyS', 'ArrowDown'],
  left: ['KeyA', 'ArrowLeft'],
  right: ['KeyD', 'ArrowRight'],
  jump: ['Space'],
  dash: ['ShiftLeft', 'ShiftRight'],
  attack: ['Mouse0'],
  heavy: ['Mouse2'],           // 強斬り (長押しで溜め)
  parry: ['KeyQ'],             // 見切り / 弾き
  lockon: ['KeyE', 'Mouse1'],
  sheathe: ['KeyR'],           // 納刀 → 居合構え
  skill1: ['Digit1'], skill2: ['Digit2'], skill3: ['Digit3'], skill4: ['Digit4'],
  focus: ['KeyF'],             // 閃 (集中/時間減速)
  tree: ['Tab'],
  pause: ['Escape'],
  interact: ['KeyG'],
};

export class Input {
  constructor(canvas) {
    this.canvas = canvas;
    this.binds = structuredClone(DEFAULT_BINDS);
    this.down = new Set();          // 現在押下中の生キー
    this.pressedThisFrame = new Set();
    this.releasedThisFrame = new Set();
    this.holdTime = new Map();      // action -> 押し続けている秒数
    this.buffer = new Map();        // action -> 残り有効秒数 (先行入力)
    this.bufferWindow = 0.28;
    this.mouse = { dx: 0, dy: 0, locked: false, wheel: 0 };
    this.sensitivity = 1;
    this.invertY = false;
    this.gamepadIndex = null;
    this.usingGamepad = false;
    this.axes = { moveX: 0, moveY: 0, lookX: 0, lookY: 0 };
    this.enabled = true;
    this._onLockChange = null;
    this._install();
  }

  _install() {
    const kd = (e) => {
      if (e.code === 'Tab') e.preventDefault();
      if (e.repeat) return;
      this._raw(e.code, true);
    };
    const ku = (e) => this._raw(e.code, false);
    window.addEventListener('keydown', kd);
    window.addEventListener('keyup', ku);
    window.addEventListener('blur', () => this.releaseAll());

    const md = (e) => { if (this.mouse.locked || e.target === this.canvas) { this._raw('Mouse' + e.button, true); } };
    const mu = (e) => this._raw('Mouse' + e.button, false);
    window.addEventListener('mousedown', md);
    window.addEventListener('mouseup', mu);
    window.addEventListener('contextmenu', (e) => e.preventDefault());
    window.addEventListener('wheel', (e) => { this.mouse.wheel += Math.sign(e.deltaY); }, { passive: true });

    document.addEventListener('mousemove', (e) => {
      if (!this.mouse.locked) return;
      this.usingGamepad = false;
      this.mouse.dx += e.movementX || 0;
      this.mouse.dy += e.movementY || 0;
    });

    document.addEventListener('pointerlockchange', () => {
      this.mouse.locked = document.pointerLockElement === this.canvas;
      if (!this.mouse.locked) this.releaseAll();
      this._onLockChange?.(this.mouse.locked);
    });

    window.addEventListener('gamepadconnected', (e) => { this.gamepadIndex = e.gamepad.index; });
    window.addEventListener('gamepaddisconnected', () => { this.gamepadIndex = null; this.usingGamepad = false; });
  }

  onLockChange(fn) { this._onLockChange = fn; }
  requestLock() { this.canvas.requestPointerLock?.(); }
  exitLock() { document.exitPointerLock?.(); }

  _raw(code, isDown) {
    if (!this.enabled) return;
    if (isDown) {
      if (this.down.has(code)) return;
      this.down.add(code);
      this.pressedThisFrame.add(code);
      // このキーに紐づく action をバッファへ
      for (const [action, codes] of Object.entries(this.binds)) {
        if (codes.includes(code)) {
          this.buffer.set(action, this.bufferWindow);
          this.holdTime.set(action, 0);
        }
      }
    } else {
      this.down.delete(code);
      this.releasedThisFrame.add(code);
      for (const [action, codes] of Object.entries(this.binds)) {
        if (codes.includes(code) && !codes.some((c) => this.down.has(c))) this.holdTime.delete(action);
      }
    }
  }

  releaseAll() {
    for (const c of [...this.down]) this._raw(c, false);
    this.holdTime.clear();
  }

  /** action が現在押されているか */
  held(action) {
    if (this.usingGamepad && this._padHeld(action)) return true;
    const codes = this.binds[action];
    return !!codes && codes.some((c) => this.down.has(c));
  }
  /** このフレームで押されたか */
  pressed(action) {
    const codes = this.binds[action];
    return !!codes && codes.some((c) => this.pressedThisFrame.has(c));
  }
  released(action) {
    const codes = this.binds[action];
    return !!codes && codes.some((c) => this.releasedThisFrame.has(c));
  }
  /** 押し続けている秒数 (溜め攻撃用) */
  hold(action) { return this.holdTime.get(action) ?? 0; }

  /** 先行入力を消費 (成功したら true) */
  consume(action) {
    if ((this.buffer.get(action) ?? 0) > 0) { this.buffer.delete(action); return true; }
    return false;
  }
  peek(action) { return (this.buffer.get(action) ?? 0) > 0; }
  clearBuffer(action) { if (action) this.buffer.delete(action); else this.buffer.clear(); }

  /** 移動入力ベクトル (-1..1、円クランプ済み) */
  moveVector(out) {
    let x = 0, y = 0;
    if (this.held('right')) x += 1;
    if (this.held('left')) x -= 1;
    if (this.held('forward')) y += 1;
    if (this.held('back')) y -= 1;
    if (this.usingGamepad) { x += this.axes.moveX; y += this.axes.moveY; }
    const len = Math.hypot(x, y);
    if (len > 1) { x /= len; y /= len; }
    out.x = x; out.y = y;
    return out;
  }

  _padHeld(action) {
    const gp = this.gamepadIndex !== null ? navigator.getGamepads?.()[this.gamepadIndex] : null;
    if (!gp) return false;
    const B = gp.buttons;
    switch (action) {
      case 'attack': return B[2]?.pressed;   // X / □
      case 'heavy': return B[3]?.pressed;    // Y / △
      case 'jump': return B[0]?.pressed;     // A / ×
      case 'dash': return B[1]?.pressed || B[7]?.pressed;
      case 'parry': return B[5]?.pressed;    // RB
      case 'lockon': return B[10]?.pressed;  // R3
      case 'focus': return B[4]?.pressed;    // LB
      case 'sheathe': return B[9]?.pressed;
      default: return false;
    }
  }

  _pollGamepad(dt) {
    const gp = this.gamepadIndex !== null ? navigator.getGamepads?.()[this.gamepadIndex] : null;
    if (!gp) { this.axes.moveX = this.axes.moveY = this.axes.lookX = this.axes.lookY = 0; return; }
    const dz = (v) => (Math.abs(v) < 0.18 ? 0 : (v - Math.sign(v) * 0.18) / 0.82);
    const mx = dz(gp.axes[0] || 0), my = dz(-(gp.axes[1] || 0));
    const lx = dz(gp.axes[2] || 0), ly = dz(gp.axes[3] || 0);
    if (Math.abs(mx) + Math.abs(my) + Math.abs(lx) + Math.abs(ly) > 0.05) this.usingGamepad = true;
    this.axes.moveX = mx; this.axes.moveY = my;
    this.axes.lookX = lx; this.axes.lookY = ly;
    // パッドのボタン→バッファ
    if (!this._padPrev) this._padPrev = {};
    const map = { attack: 2, heavy: 3, jump: 0, dash: 1, parry: 5, lockon: 10, focus: 4, sheathe: 9 };
    for (const [action, idx] of Object.entries(map)) {
      const now = !!gp.buttons[idx]?.pressed;
      if (now && !this._padPrev[action]) { this.buffer.set(action, this.bufferWindow); this.holdTime.set(action, 0); }
      if (!now && this._padPrev[action]) this.holdTime.delete(action);
      this._padPrev[action] = now;
    }
  }

  /** 視点デルタ (ラジアン)。呼ぶと消費される */
  look(out, dt) {
    const s = 0.0022 * this.sensitivity;
    let yaw = -this.mouse.dx * s;
    let pitch = -this.mouse.dy * s * (this.invertY ? -1 : 1);
    if (this.usingGamepad) {
      const gs = 2.6 * this.sensitivity * dt;
      yaw += -this.axes.lookX * gs;
      pitch += -this.axes.lookY * gs * (this.invertY ? -1 : 1);
    }
    this.mouse.dx = 0; this.mouse.dy = 0;
    out.x = yaw; out.y = pitch;
    return out;
  }

  /** フレーム末に呼ぶ */
  update(dt) {
    this._pollGamepad(dt);
    for (const [a, t] of this.buffer) {
      const nt = t - dt;
      if (nt <= 0) this.buffer.delete(a); else this.buffer.set(a, nt);
    }
    for (const [a, t] of this.holdTime) {
      if (this.held(a)) this.holdTime.set(a, t + dt); else this.holdTime.delete(a);
    }
  }
  endFrame() {
    this.pressedThisFrame.clear();
    this.releasedThisFrame.clear();
    this.mouse.wheel = 0;
  }

  setSensitivity(v) { this.sensitivity = clamp(v, 0.1, 5); }
}

export const CONTROL_HELP = [
  { sec: '移動' },
  { k: 'W A S D', d: '移動' },
  { k: 'Space', d: 'ジャンプ / 空中二段ジャンプ(習得後)' },
  { k: 'Shift', d: '縮地 — 高速ダッシュ。移動中は残像を曳く' },
  { k: 'Shift + 方向', d: '回避ステップ (無敵フレーム有)' },
  { sec: '斬撃' },
  { k: '左クリック', d: '斬り — 連打で連撃。段が進むほど踏み込みが深くなる' },
  { k: '右クリック', d: '強斬り — 長押しで溜め、ガード崩し' },
  { k: '空中 + 左クリック', d: '空中連撃 / 落下斬り' },
  { k: '↓ + 右クリック', d: '兜割り — 急降下叩きつけ' },
  { sec: '防技' },
  { k: 'Q', d: '見切り — 被弾直前に押すと「弾き」成立、反撃の刃が開く' },
  { k: 'E / ホイールクリック', d: '敵を注視 (ロックオン切替)' },
  { k: 'R', d: '納刀 — 構えると次の一撃が居合斬りになる' },
  { sec: '奥義' },
  { k: 'F', d: '閃 — 集中。世界が減速し斬撃が伸びる' },
  { k: '1 2 3 4', d: '習得した奥義を放つ' },
  { sec: 'その他' },
  { k: 'Tab', d: '心・技・体 (技能習得)' },
  { k: 'Esc', d: '休息 / 設定' },
];
