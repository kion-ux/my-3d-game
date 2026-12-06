// Match HUD owned by the modes: a top-centre line (wave / round, sub text, lives, duel round pips, timer) and a
// boss / rival health bar with part segments. Self-contained so src/ui needs no boss-bar API:
//   flat mode: DOM inside #hud-root (hidden automatically in XR by the UI stylesheet)
//   XR:        one canvas panel ~3 m ahead, 13°–25° above the eye line, following head yaw lazily (1 draw call, no depth test),
//              fading out while a menu panel is open. Redrawn only when its content changes (max 10 Hz). While the boss
//              itself fills that band (Colossus cores 8-9 m up, the serpent's coils), the panel dips out and back in
//              6°–14° BELOW the eye line instead, so it never draws over the weak points the player is aiming at.
// API: hud.set({ title, sub, lives:{n,max}|null, score:{left:{name,wins,max}, right:{...}}|null, timer: seconds|null })
//      hud.setBoss(actor|null, { name, color })   (actor.boss = {name,hp,maxHp,phase,parts[]} is used when present)
//      hud.reset()   hud.update(dt)   hud.state() (debug/tests)
import * as THREE from 'three';
import { CanvasPlane } from '../ui/Panel.js';
import { C, font, fit, rr, bar, goldText } from '../ui/draw.js';
import { formatTime } from './waves.js';

const CSS = `
.mm-hud { position: absolute; left: 50%; top: 62px; transform: translateX(-50%); width: min(560px, 80vw); text-align: center;
  font-family: var(--jp, sans-serif); color: var(--ink, #f4ecdc); opacity: 0; transition: opacity .3s; text-shadow: 0 2px 6px #000; }
.mm-hud.show { opacity: 1; }
.mm-top { display: flex; align-items: center; justify-content: center; gap: 16px; min-height: 34px; }
.mm-title { font-size: 26px; font-weight: 900; letter-spacing: .08em; color: var(--gold, #f2c46d); }
.mm-side { font-size: 15px; font-weight: 800; min-width: 120px; white-space: nowrap; }
.mm-side.l { text-align: right; } .mm-side.r { text-align: left; }
.mm-pip { display: inline-block; width: 11px; height: 11px; margin: 0 3px; transform: rotate(45deg); border: 1.5px solid var(--gold, #f2c46d); }
.mm-pip.on { background: var(--ember, #ff8a3d); box-shadow: 0 0 8px var(--ember, #ff8a3d); }
.mm-pip.life { border-radius: 50%; transform: none; border-color: #ff8a7a; } .mm-pip.life.on { background: #ff5a4a; box-shadow: 0 0 8px #ff5a4a; }
.mm-sub { font-size: 16px; font-weight: 700; margin-top: 2px; min-height: 20px; }
.mm-boss { margin-top: 8px; display: none; }
.mm-boss.show { display: block; }
.mm-boss-name { font-size: 17px; font-weight: 900; letter-spacing: .1em; margin-bottom: 4px; }
.mm-track { height: 14px; border-radius: 8px; background: rgba(0,0,0,.6); border: 1px solid var(--line, rgba(242,196,109,.42)); overflow: hidden; }
.mm-fill { height: 100%; width: 100%; transform-origin: left center; background: linear-gradient(90deg, #ff3b4e, #ffae5c); transition: transform .15s; }
.mm-parts { display: flex; gap: 6px; margin-top: 5px; justify-content: center; }
.mm-part { flex: 1; max-width: 120px; font-size: 11px; font-weight: 700; }
.mm-part i { display: block; height: 5px; border-radius: 3px; background: rgba(0,0,0,.6); overflow: hidden; margin-top: 2px; }
.mm-part b { display: block; height: 100%; background: #ffd27a; transform-origin: left center; }
.mm-part.dead { opacity: .35; text-decoration: line-through; }
`;

const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text !== undefined) e.textContent = text; return e; };
const W = 900, H = 256, MPP = 0.002;      // 1.8 m wide at 3 m ≈ 33°: glanceable above the eye line

export class ModeHud {
  constructor(game) {
    this.game = game;
    this.data = { title: '', sub: '', lives: null, score: null, timer: null };
    this.bossActor = null; this.bossOpts = null;
    this._sig = ''; this._redrawT = 0;
    this._yaw = 0; this._vis = 0; this._frame = -1; this._lastReal = 0; this._deadTicks = 0; this._snap = true;
    this._low = 0; this._lowHold = 0; this._lowTarget = 0; this._hM = 0;      // 0 = above the eye line .. 1 = below
    this.plane = null; this.dom = null;
  }

  init(scene) {
    const g = this.game;
    // ---- flat DOM (appended before the UI adds its own layers, so menus draw above it)
    try {
      const style = el('style'); style.textContent = CSS; document.head.appendChild(style);
      let root = document.getElementById('hud-root');
      if (!root) { root = el('div'); root.id = 'hud-root'; document.body.appendChild(root); }
      const d = this.dom = { root: el('div', 'mm-hud') };
      d.left = el('span', 'mm-side l'); d.title = el('span', 'mm-title'); d.right = el('span', 'mm-side r');
      const top = el('div', 'mm-top'); top.append(d.left, d.title, d.right);
      d.sub = el('div', 'mm-sub');
      d.boss = el('div', 'mm-boss'); d.bossName = el('div', 'mm-boss-name'); d.fill = el('div', 'mm-fill');
      const track = el('div', 'mm-track'); track.appendChild(d.fill);
      d.parts = el('div', 'mm-parts');
      d.boss.append(d.bossName, track, d.parts);
      d.root.append(top, d.sub, d.boss);
      root.appendChild(d.root);
    } catch (e) { this.dom = null; }
    // ---- XR panel (top edge anchored at the group origin)
    const pl = this.plane = new CanvasPlane(g.renderer, { w: W, h: H, mpp: MPP, dpr: g.qualityName === 'high' ? 1.25 : 1, renderOrder: 23, depthTest: false, name: 'mode-hud' });
    pl.material.opacity = 0;
    pl.group.visible = true;            // visible once so renderer.compile() prewarms the program; hidden on first update
    // runs during render even while the game is paused: lazy head follow + menu fade
    pl.mesh.onBeforeRender = () => this._preRender();
    scene.add(pl.group);
    this._draw(this._model());
    // ---- XR transition veil: a black head-locked sphere that hides the mode-change teleport, then fades out
    try {
      const vm = this._veilMat = new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: 0, side: THREE.BackSide, depthTest: false, depthWrite: false, fog: false });
      const veil = this._veil = new THREE.Mesh(new THREE.SphereGeometry(0.3, 12, 8), vm);
      veil.name = 'mode-veil'; veil.renderOrder = 999; veil.frustumCulled = false; veil.visible = false;
      veil.onBeforeRender = () => this._veilTick();
      g.rig?.camera?.add?.(veil);
    } catch (e) { this._veil = null; }
    this._veilStart = -1;
  }

  /**
   * XR only: black out the view at once and fade back in (~0.45 s) from the first frame rendered after this call,
   * so a mode change's long reset frame and the 16-36 m teleport are never seen as a jump.
   */
  fadeIn() {
    if (!this._veil || !this.game.rig?.isXR) return;
    this._veilStart = -1; this._veilMat.opacity = 1; this._veil.visible = true;
  }

  get veilOpacity() { return this._veil && this._veil.visible ? this._veilMat.opacity : 0; }

  _veilTick() {
    const now = performance.now() / 1000;
    if (this._veilStart < 0) this._veilStart = now;        // the frame after the (slow) transition frame
    const t = now - this._veilStart;
    const o = t < 0.12 ? 1 : 1 - (t - 0.12) / 0.33;
    if (o <= 0 || !this.game.rig?.isXR) { this._veilMat.opacity = 0; this._veil.visible = false; return; }
    this._veilMat.opacity = o;
  }

  set(fields) { Object.assign(this.data, fields); }

  /** Track an actor's health as the boss / rival bar (null hides it). */
  setBoss(actor, opts = null) { this.bossActor = actor || null; this.bossOpts = opts; this._deadTicks = 0; }

  reset() {
    this.data.title = ''; this.data.sub = ''; this.data.lives = null; this.data.score = null; this.data.timer = null;
    this.bossActor = null; this.bossOpts = null;
    this._snap = true;
  }

  /** Face the panel toward the head at once (after a teleport) instead of drifting there. */
  snap() { this._snap = true; }

  /** Snapshot of everything drawn (also the change signature source). */
  _model() {
    const d = this.data, a = this.bossActor;
    let boss = null;
    if (a) {
      const b = a.boss && typeof a.boss === 'object' ? a.boss : null;
      const hp = Math.max(0, b?.hp ?? a.hp ?? 0), max = Math.max(1, b?.maxHp ?? a.maxHp ?? 1);
      boss = {
        name: this.bossOpts?.name || b?.name || a.name || '', color: this.bossOpts?.color || null,
        frac: Math.round(Math.min(1, hp / max) * 200) / 200, phase: b?.phase || 1,
        parts: Array.isArray(b?.parts) ? b.parts.slice(0, 6).map((p) => ({ name: p.name || '', frac: Math.round(Math.max(0, Math.min(1, (p.hp ?? 0) / Math.max(1, p.maxHp ?? 1))) * 20) / 20, alive: p.alive !== false && (p.hp ?? 1) > 0 })) : [],
      };
    }
    return { title: d.title || '', sub: d.sub || '', lives: d.lives, score: d.score, timer: d.timer === null || d.timer === undefined ? null : Math.max(0, Math.ceil(d.timer)), boss };
  }

  state() { const m = this._model(); m.visible = !!(m.title || m.sub || m.boss); return m; }

  update(dt) {
    this._redrawT -= dt;
    if (this._redrawT > 0) return;
    this._redrawT = 0.1;                 // poll at 10 Hz (no per-frame allocations)
    // drop a boss bar whose actor was removed, or 2 s after it died
    const a = this.bossActor;
    if (a) {
      const list = this.game.actors?.list;
      if (a.alive === false) { if (++this._deadTicks > 20) this.setBoss(null); }
      else if (a.kind === 'actor' && Array.isArray(list) && !list.includes(a)) this.setBoss(null);
    }
    const m = this._model();
    const sig = JSON.stringify(m);
    const xr = this.game.rig.isXR;
    const show = !!(m.title || m.sub || m.boss);
    // a boss whose body spans the panel's band above the eye line (10°..27°) pushes the panel below it
    // (switches down at once, back up only after 2.5 s clear, so it does not bounce while the boss moves)
    let low = false;
    const h = this.game.rig.head, b = this.bossActor;
    // only giant bosses (colossus, serpent): a person-sized target (training golem, duel rival) stays below the
    // panel, which must never be drawn over the face the player is aiming at
    const giant = b && ((b.height || 0) >= 4 || (b.radius || 0) >= 1.2);
    if (xr && giant && b.alive !== false && b.position && h) {
      const d = Math.max(1, Math.hypot(b.position.x - h.x, b.position.z - h.z));
      const topY = Math.max(b.position.y + (b.height || 0), (b.center ? b.center.y : b.position.y) + (b.radius || 0));
      low = Math.atan2(topY - h.y, d) > 0.21 && Math.atan2(b.position.y - h.y, d) < 0.47;
    }
    this._lowHold = low ? 2.5 : Math.max(0, this._lowHold - 0.1);
    this._lowTarget = this._lowHold > 0 ? 1 : 0;
    this.plane.group.visible = xr && (show || this._vis > 0.02);
    this._show = show;
    if (sig === this._sig && xr === this._wasXR) return;
    this._sig = sig; this._wasXR = xr;
    if (xr) { if (show) this._draw(m); } else this._dom(m, show);
  }

  // ------------------------------------------------------------------ flat DOM
  _dom(m, show) {
    const d = this.dom;
    if (!d) return;
    d.root.classList.toggle('show', show);
    d.title.textContent = m.title;
    d.sub.textContent = m.timer !== null && !m.score ? `${m.sub}${m.sub ? '  ・  ' : ''}${formatTime(m.timer)}` : m.sub;
    const pips = (side, n, max, cls) => { side.replaceChildren(); for (let i = 0; i < max; i++) side.appendChild(el('i', `mm-pip ${cls} ${i < n ? 'on' : ''}`)); };
    if (m.score) {
      pips(d.left, m.score.left.wins, m.score.left.max, ''); d.left.prepend(document.createTextNode(`${m.score.left.name} `));
      pips(d.right, m.score.right.wins, m.score.right.max, ''); d.right.append(document.createTextNode(` ${m.score.right.name}`));
      if (m.timer !== null) d.sub.textContent = `${m.sub}${m.sub ? '  ・  ' : ''}${formatTime(m.timer)}`;
    } else if (m.lives) { pips(d.left, m.lives.n, m.lives.max, 'life'); d.left.prepend(document.createTextNode('残機 ')); d.right.replaceChildren(); }
    else { d.left.replaceChildren(); d.right.replaceChildren(); }
    d.boss.classList.toggle('show', !!m.boss);
    if (m.boss) {
      d.bossName.textContent = m.boss.phase > 1 ? `${m.boss.name} ・ 第${m.boss.phase}形態` : m.boss.name;
      d.fill.style.transform = `scaleX(${m.boss.frac})`;
      d.fill.style.background = m.boss.color ? `linear-gradient(90deg, ${m.boss.color}, #fff0c8)` : '';
      d.parts.replaceChildren();
      for (const p of m.boss.parts) {
        const e = el('div', `mm-part ${p.alive ? '' : 'dead'}`, p.name);
        const tr = el('i'), f = el('b'); f.style.transform = `scaleX(${p.alive ? p.frac : 0})`; tr.appendChild(f); e.appendChild(tr);
        d.parts.appendChild(e);
      }
    }
  }

  // ------------------------------------------------------------------ XR canvas
  _draw(m) {
    const pl = this.plane;
    const hasTop = !!(m.title || m.sub);
    const topH = hasTop ? 116 : 0;
    const usedH = Math.max(40, topH + (m.boss ? (m.boss.parts.length ? 128 : 86) : 0));
    const ctx = pl.begin(W, usedH);
    // legibility band with fading ends
    const g = ctx.createLinearGradient(0, 0, W, 0);
    g.addColorStop(0, 'rgba(10,6,14,0)'); g.addColorStop(0.18, 'rgba(10,6,14,0.5)'); g.addColorStop(0.82, 'rgba(10,6,14,0.5)'); g.addColorStop(1, 'rgba(10,6,14,0)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, usedH);
    ctx.textBaseline = 'middle';
    if (hasTop) {
      goldText(ctx, fit(ctx, m.title, 420), W / 2, 62, 52, { weight: '900', family: undefined, glow: 14 });
      ctx.font = font(30, '700'); ctx.fillStyle = C.ink; ctx.textAlign = 'center';
      ctx.shadowColor = 'rgba(0,0,0,0.85)'; ctx.shadowBlur = 6;
      const sub = m.timer !== null ? `${m.sub}${m.sub ? '  ・  ' : ''}${formatTime(m.timer)}` : m.sub;
      ctx.fillText(fit(ctx, sub, 760), W / 2, 96);
      ctx.shadowBlur = 0;
      const pip = (x, y, on, life) => {
        ctx.save(); ctx.translate(x, y); if (!life) ctx.rotate(Math.PI / 4);
        ctx.beginPath(); if (life) ctx.arc(0, 0, 10, 0, Math.PI * 2); else ctx.rect(-8, -8, 16, 16);
        ctx.fillStyle = on ? (life ? '#ff5a4a' : C.ember) : 'rgba(0,0,0,0.55)'; ctx.fill();
        ctx.lineWidth = 2.5; ctx.strokeStyle = life ? '#ff9a8a' : C.gold; ctx.stroke(); ctx.restore();
      };
      ctx.font = font(28, '800'); ctx.fillStyle = C.ink;
      if (m.score) {
        const L = m.score.left, R = m.score.right;
        ctx.textAlign = 'right'; ctx.fillText(fit(ctx, L.name, 150), 196, 40);
        for (let i = 0; i < L.max; i++) pip(226 + i * 32, 40, i < L.wins, false);
        ctx.textAlign = 'left'; ctx.fillText(fit(ctx, R.name, 150), W - 196, 40);
        for (let i = 0; i < R.max; i++) pip(W - 226 - i * 32, 40, i < R.wins, false);
      } else if (m.lives) {
        ctx.textAlign = 'right'; ctx.fillText('残機', 150, 40);
        for (let i = 0; i < m.lives.max; i++) pip(176 + i * 30, 40, i < m.lives.n, true);
      }
    }
    if (m.boss) {
      const y = topH + 8;
      ctx.font = font(30, '900'); ctx.textAlign = 'center'; ctx.fillStyle = C.ink;
      ctx.shadowColor = 'rgba(0,0,0,0.85)'; ctx.shadowBlur = 6;
      ctx.fillText(fit(ctx, m.boss.phase > 1 ? `${m.boss.name} ・ 第${m.boss.phase}形態` : m.boss.name, 700), W / 2, y + 18);
      ctx.shadowBlur = 0;
      bar(ctx, 110, y + 40, W - 220, 28, m.boss.frac, m.boss.color ? [m.boss.color, '#fff0c8'] : ['#ff3b4e', '#ffae5c'], { glow: m.boss.frac < 0.25 });
      const n = m.boss.parts.length;
      if (n) {
        const pw = Math.min(150, (W - 220 - (n - 1) * 12) / n), x0 = W / 2 - (n * pw + (n - 1) * 12) / 2;
        m.boss.parts.forEach((p, i) => {
          const x = x0 + i * (pw + 12);
          ctx.globalAlpha = p.alive ? 1 : 0.35;
          bar(ctx, x, y + 78, pw, 12, p.alive ? p.frac : 0, ['#e0a030', '#fff0a0']);
          ctx.font = font(20, '700'); ctx.fillStyle = C.ink; ctx.textAlign = 'center';
          ctx.shadowColor = 'rgba(0,0,0,0.85)'; ctx.shadowBlur = 4;
          ctx.fillText(fit(ctx, p.name, pw), x + pw / 2, y + 102);
          ctx.shadowBlur = 0;
          ctx.globalAlpha = 1;
        });
      }
    }
    pl.end();
    this._hM = pl.usedH * MPP;                    // edge anchoring per placement: see _preRender
    pl.mesh.position.y = this._hM * 0.5 * (1 - 2 * this._low);
  }

  /** Per-frame placement (real time, also while paused): called from the mesh's onBeforeRender. */
  _preRender() {
    const g = this.game, rig = g.rig, pl = this.plane;
    if (this._frame === g.time.frame) return;
    this._frame = g.time.frame;
    const now = performance.now() / 1000;
    const dt = Math.min(0.1, Math.max(0, now - this._lastReal)); this._lastReal = now;
    const menu = g.ui?.isMenuOpen?.() ? 1 : 0;
    const target = this._show && rig.isXR && !menu ? 1 : 0;
    this._vis += (target - this._vis) * Math.min(1, dt * 8);
    // above <-> below the eye line: glide linearly, invisible half-way (never sweeps across the centre of view)
    const lt = this._lowTarget;
    if (this._snap || this._vis < 0.03) this._low = lt;
    else this._low += Math.sign(lt - this._low) * Math.min(Math.abs(lt - this._low), dt * 2.5);
    const k = this._low;
    pl.material.opacity = this._vis * (1 - Math.sin(Math.PI * k));
    let dy = rig.headYaw - this._yaw;
    dy = Math.atan2(Math.sin(dy), Math.cos(dy));
    if (this._snap || this._vis < 0.03) { this._snap = false; this._yaw = rig.headYaw; }
    else this._yaw += dy * Math.min(1, dt * (Math.abs(dy) > 0.6 ? 5 : 1.8));
    const h = rig.head;
    // high: bottom edge 0.7 m above the eye (the boss bar nearest the eye line), tilted down toward the eye;
    // low: top edge 0.3 m below the eye (title nearest the eye line, 6°-14° down: clear of the HUD toasts at ~17° down),
    // tilted up toward it
    pl.group.position.set(h.x - Math.sin(this._yaw) * 3, h.y + 0.7 - 1.0 * k, h.z - Math.cos(this._yaw) * 3);
    pl.group.rotation.set(0.28 - 0.56 * k, this._yaw, 0, 'YXZ');
    pl.mesh.position.y = this._hM * 0.5 * (1 - 2 * k);
  }
}
