// UI system (CONTRACTS §12): menus (VR world panels with laser pointers / flat DOM overlays), wrist HUD,
// spell wheel, arsenal browser 「魔導書・武具庫」, banners, toasts, objective, comfort & low-HP vignette.
//
// Menu model: a stack of screens [{ id, st, modal }]. The top screen's spec (Menus.js) is rendered to a
// world-space canvas Panel in XR or to DOM in flat mode, and re-rendered only when its content changes.
// A "modal" stack (pause, arsenal from gameplay, result) blocks locomotion and consumes hand buttons;
// the title main menu is non-modal (the title village stays walkable). Flat mode: any open menu consumes
// the mouse triggers and releases pointer lock.
//
// Public additions beyond the contract: open(id, opts), back(), refresh(force), showPause(), openArsenal(side),
// stack, registry, wheel, menuPanel, pointers, flat, activate(region, fx, fy, side), notifyEquip(side, def).
import * as THREE from 'three';
import { Panel } from './Panel.js';
import { Pointer } from './Pointer.js';
import { WristHUD, Banner, Toast, Vignette } from './HUD.js';
import { SpellWheel } from './SpellWheel.js';
import { FlatUI } from './FlatUI.js';
import { Registry } from './Registry.js';
import { SCREENS, sanitizeCode } from './Menus.js';
import { S, SPAWN_ENEMIES, SPAWN_STRUCTURES } from './strings.js';
import { GROUP, groups } from '../core/config.js';

const _v = new THREE.Vector3();
const _fwd = new THREE.Vector3();
const RAY_GROUPS = groups(0xffff, GROUP.TERRAIN | GROUP.STATIC);
const skipFns = (k, v) => (typeof v === 'function' ? undefined : v);
const UI_SIDES = ['left', 'right'];   // hoisted: no per-frame array in update()
const consumeIfPressed = (b) => { if (b && b.pressed && !b.consumed) b.consume(); };

export class UI {
  constructor(game) {
    this.game = game;
    this.stack = [];
    this.registry = new Registry(game);
    this.objective = '';
    this.netText = '';
    this.spec = null;
    this.sig = '';
    this._pollT = 0;
    this._pausedTime = false;
    this._wasXR = null;
    this._kb = false;
    this._inGesture = false;
    this._hostCode = '';
    this._resultMode = null;
    this.highDpr = game.qualityName === 'high';
    this.stats = { renders: 0 };
    this.dragging = false; this._dragRefreshT = -1; this._dragDirty = false; this._saveOnRelease = false;   // slider drag throttle
  }

  init(scene) {
    const g = this.game;
    this.root = new THREE.Group();
    this.root.name = 'ui-root';
    scene.add(this.root);
    // shared menu panel (largest screen: arsenal 1440 x ~1150 logical px)
    this.menuPanel = new Panel(this, { w: 1440, h: 1280, mpp: 0.001, dpr: this.highDpr ? 1.25 : 1, renderOrder: 20, name: 'ui-menu' });
    this.menuPanel.raycastable = true;
    this.root.add(this.menuPanel.group);
    this._panels = [this.menuPanel];
    this.pointers = [new Pointer(this, 'left'), new Pointer(this, 'right')];
    for (const p of this.pointers) this.root.add(p.highlight);     // parked here (prewarm) until hovering
    this.wrist = new WristHUD(this); this.wrist.init();
    this.bannerHud = new Banner(this); this.bannerHud.init(this.root);
    this.toastHud = new Toast(this); this.toastHud.init(this.root);
    this.vignette = new Vignette(this); this.vignette.init(this.root);
    this.wheel = new SpellWheel(this); this.wheel.init(this.root);
    this.flat = new FlatUI(this); this.flat.init();
    // Everything starts visible so renderer.compile() (run by Game after init) prewarms every UI program;
    // the first lateUpdate hides what is not needed.
    this._prewarm = true;
    for (const p of this.pointers) { p.laser.visible = p.cursor.visible = p.highlight.visible = true; }
    this.vignette.mesh.visible = true;
    // events
    const ev = g.events;
    ev.on('mode:start', (e) => this._onModeStart(e?.mode));
    ev.on('ui:toast', (e) => { if (e && e.text) this.toast(e.text, e.seconds ?? 2); });
    ev.on('net:status', (e) => { this.netText = e?.text || ''; if (e?.text && !this._isTop('lobby')) this.toast(e.text, 2.5); this.refresh(); });
    if (g.modes?.__null || g.modes?.current?.id === 'title') this.showMainMenu();
  }

  // ==================================================================== contract API
  isMenuOpen() { return this.stack.length > 0; }

  toast(text, seconds = 2) {
    if (!text) return;
    if (this.game.rig.isXR) this.toastHud.show(String(text), seconds);
    else this.flat.toast(String(text), seconds);
  }

  banner(title, subtitle = '', seconds = 2.5) {
    if (this.game.rig.isXR) this.bannerHud.show(String(title ?? ''), subtitle ? String(subtitle) : '', seconds);
    else this.flat.bannerShow(String(title ?? ''), subtitle ? String(subtitle) : '', seconds);
  }

  setObjective(text) {
    const t = text ? String(text) : '';
    if (t === this.objective) return;
    this.objective = t;
    this.flat.setObjective(t);
    if (t && this.game.rig.isXR) this.toast(t, 3);
  }

  showMainMenu() {
    const cur = this.game.modes?.current?.id;
    this._setStack([{ id: 'main', st: {}, modal: !!cur && cur !== 'title' }]);
  }

  hideMenu() {
    const was = this.stack.length > 0;
    this.stack.length = 0;
    this.spec = null; this.sig = '';
    this.menuPanel.hide();
    this.flat.hideMenu();
    for (const p of this.pointers) p.setIdle();
    this.game.rig.inputBlocked = false;
    if (this._pausedTime) { this._pausedTime = false; this.game.time.paused = false; }
    if (was) this._relock();
  }

  /** opts: { title, subtitle, lines: string[], buttons: [{label, action: fn | 'retry' | 'title' | 'close'}] } */
  showResult(opts = {}) {
    this._resultMode = this.game.modes?.current?.id || null;
    this._setStack([{ id: 'result', st: { title: opts.title, subtitle: opts.subtitle, lines: opts.lines || [], buttons: opts.buttons || [] }, modal: true }]);
    this.sound('ui_click', 0.6);
  }

  // ==================================================================== stack / screens
  _isTop(id) { return this.stack.length > 0 && this.stack[this.stack.length - 1].id === id; }
  isModal() { return this.stack.length > 0 && !!this.stack[0].modal; }

  _setStack(entries) {
    const wasOpen = this.stack.length > 0;
    this.stack.length = 0;
    this.stack.push(...entries);
    if (this.stack[0].pause) this._pauseTime();
    this._onStackChanged(!wasOpen);
  }

  /** Push a screen (or open it as the root of a new modal stack). opts are merged into its state. */
  open(id, opts = {}) {
    if (!SCREENS[id]) return;
    const wasOpen = this.stack.length > 0;
    const st = Object.assign({}, opts);
    if (!wasOpen) {
      this.stack.push({ id, st, modal: opts.modal ?? true, pause: !!opts.pause });
      if (opts.pause) this._pauseTime();
    } else this.stack.push({ id, st });
    this._onStackChanged(!wasOpen);
  }

  back() {
    if (this.stack.length <= 1) { if (this.stack.length && this.stack[0].id !== 'main') this.hideMenu(); return; }
    this.stack.pop();
    this._onStackChanged(false);
  }

  showPause() { this._setStack([{ id: 'pause', st: {}, modal: true, pause: true }]); }

  /** Open the arsenal browser for a hand (from the wheel's すべて…, the B key, or menus). */
  openArsenal(side = 'right') {
    if (this.stack.length) this.open('arsenal', { hand: side });
    else this.open('arsenal', { hand: side, modal: true, pause: true });
  }

  _onStackChanged(fresh) {
    this.sig = '';
    if (this.game.rig.isXR) {
      if (fresh || !this.menuPanel.shown) this._placeMenu();
      else this.menuPanel.anim = Math.min(this.menuPanel.anim, 0.55);   // subtle re-pop on screen change
    }
    this.refresh(true);
  }

  /** Rebuild the top screen's spec; redraw only if it changed (or force). */
  refresh(force = false) {
    if (!this.stack.length) return;
    const top = this.stack[this.stack.length - 1];
    let spec;
    try { spec = SCREENS[top.id](this, top.st); } catch (e) { this.game.reportError(`ui.screen ${top.id}`, e); return; }
    const xr = this.game.rig.isXR;
    const sig = (xr ? 'X' : 'F') + JSON.stringify(spec, skipFns);
    this.spec = spec;
    if (!force && sig === this.sig) return;
    this.sig = sig;
    this.stats.renders++;
    if (xr) { this.menuPanel.render(spec); this.menuPanel.show(); this.flat.hideMenu(); this._liftAboveGround(); }
    else { this.flat.renderMenu(spec); this.menuPanel.hide(true); }
  }

  /** Called by pointers when a panel region is clicked/dragged. */
  activate(region, fx, fy, side, drag = false) {
    this._actingSide = side;
    if (drag) this.dragging = true;
    try { region.onClick(fx, fy); } catch (e) { this.game.reportError('ui.action', e); }
    if (drag) {
      // slider drag: a full panel repaint + texture upload is costly on Quest; at most 10 per second,
      // the last value is painted by endDrag() on release
      const now = this.game.time?.real ?? 0;
      if (now - this._dragRefreshT < 0.1) { this._dragDirty = true; return; }
      this._dragRefreshT = now;
      this._dragDirty = false;
    }
    this.refresh();
  }

  /** Slider released (VR pointer or DOM range input): save deferred settings and paint the final value. */
  endDrag() {
    if (!this.dragging) return;
    this.dragging = false;
    if (this._saveOnRelease) { this._saveOnRelease = false; this.game.saveSettings?.(); }
    if (this._dragDirty) { this._dragDirty = false; this.refresh(); }
  }

  /** Persist settings now, or on release while a slider is being dragged (used by the settings screen). */
  saveSettingsSoon() {
    if (this.dragging) this._saveOnRelease = true;
    else this.game.saveSettings?.();
  }

  // ==================================================================== actions used by screens
  sound(name, volume = 1) { try { this.game.audio?.play?.(name, null, { volume }); } catch (e) { /* audio optional */ } }

  startMode(id) {
    const m = this.game.modes;
    this.hideMenu();
    if (m && !m.__null && typeof m.start === 'function') {
      try { m.start(id); } catch (e) { this.game.reportError('modes.start', e); }
    } else if (id === 'title') this.showMainMenu();
  }

  resultAction(a) {
    if (typeof a === 'function') {
      try { a(); } catch (e) { this.game.reportError('ui.result', e); }
      if (this._isTop('result')) this.hideMenu();
      return;
    }
    if (a === 'retry') this.startMode(this._resultMode && this._resultMode !== 'title' ? this._resultMode : 'sandbox');
    else if (a === 'title') this.startMode('title');
    else this.hideMenu();
  }

  equipFromArsenal(side, id) {
    const d = this.registry.get(id);
    if (!d) return;
    const ok = this.registry.equip(side, id);
    this.toast(ok ? `${side === 'left' ? S.leftHand : S.rightHand}に「${d.name}」を装備` : '装備できません（魔法システム準備中）', 1.8);
    if (ok) this.notifyEquip(side, d, true);
  }

  /** Feedback after an equip (HUD slot flash in flat mode, toast in XR unless quiet). */
  notifyEquip(side, def, quiet = false) {
    if (this.game.rig.isXR) { if (!quiet && def) this.toast(`${side === 'left' ? S.leftHand : S.rightHand}：${def.name}`, 1.2); }
    else this.flat.flashSlot(side);
    this.wrist.sig = '';
  }

  spawn(kind, id) {
    const g = this.game;
    const pos = this._spawnPoint(new THREE.Vector3());
    const head = g.rig.head;
    const yaw = Math.atan2(-(head.x - pos.x), -(head.z - pos.z));   // face the player
    let label = id;
    // forward to the sandbox system (bookkeeping, caps, undo): legacy ids map to the mirrored registry entries
    const sbx = g.sandbox && !g.sandbox.__null ? g.sandbox : null;
    const entryId = kind === 'actor' ? `core:actor.${id}` : `core:bp.${id}`;
    if (sbx?.placeAt && sbx.registry?.get?.(entryId)) {
      let ok = 0;
      try { ok = sbx.placeAt(entryId, pos, yaw, { team: 'enemy', quiet: false, now: true }); } catch (e) { this.game.reportError(`ui.spawn ${id}`, e); }
      if (ok) {
        label = (kind === 'actor' ? SPAWN_ENEMIES : SPAWN_STRUCTURES).find((e) => e.id === id)?.label || sbx.registry.get(entryId).name;
        g.particles?.burst?.('magicSparkle', pos, 1);
        this.toast(`${label} を出現させました`, 1.5);
      }
      this.lastSpawn = pos;
      return;
    }
    try {
      if (kind === 'actor') {
        label = SPAWN_ENEMIES.find((e) => e.id === id)?.label || id;
        g.actors?.spawn?.(id, pos, { team: id === 'rival' ? 'rival' : 'enemy', yaw });
      } else {
        label = SPAWN_STRUCTURES.find((e) => e.id === id)?.label || id;
        g.worldgen?.spawnBlueprint?.(id, pos, yaw, {});
      }
    } catch (e) { this.game.reportError(`ui.spawn ${id}`, e); }
    g.vfx?.ring?.(pos, null, { color: 0xffc46d, radius: 2.2, life: 0.6 });
    g.particles?.burst?.('magicSparkle', pos, 1);
    this.toast(`${label} を出現させました`, 1.5);
    this.lastSpawn = pos;
  }

  /** ~8 m ahead at head yaw, on the ground (nearer if a wall is in the way). */
  _spawnPoint(out) {
    const g = this.game, rig = g.rig;
    _fwd.set(-Math.sin(rig.headYaw), 0, -Math.cos(rig.headYaw));
    let d = 8;
    const hit = g.physics?.raycast?.(rig.head, _fwd, d, { groups: RAY_GROUPS, excludeCollider: g.player?.collider });
    if (hit && hit.distance < d) d = Math.max(2.5, hit.distance - 1.5);
    out.copy(rig.head).addScaledVector(_fwd, d);
    const t = g.terrain;
    if (t) { const lim = 60; out.x = Math.max(-lim, Math.min(lim, out.x)); out.z = Math.max(-lim, Math.min(lim, out.z)); out.y = t.heightAt(out.x, out.z); }
    return out;
  }

  reload() {
    const s = this.game.renderer?.xr?.getSession?.();
    const go = () => { try { location.reload(); } catch (e) { /* ignore */ } };
    if (s) { s.end().catch(() => {}).finally(go); } else go();
  }

  // ---- online lobby helpers
  _net() { const n = this.game.net; return n && !n.__null ? n : null; }

  roomCode() {
    const n = this._net();
    const c = n && (n.roomCode || n.code || n.room?.code || (typeof n.room === 'string' ? n.room : ''));
    return c || this._hostCode || '';
  }

  hostRoom(st) {
    const n = this._net();
    if (!n || typeof n.host !== 'function') return;
    st.phase = 'host';
    try {
      const r = n.host();
      if (typeof r === 'string') this._hostCode = r;
      else if (r && typeof r.then === 'function') r.then((c) => { if (typeof c === 'string') this._hostCode = c; else if (c?.code) this._hostCode = c.code; this.refresh(); }).catch((e) => this.toast(`ルームを作れませんでした: ${e?.message || e}`, 3));
    } catch (e) { this.toast(`ルームを作れませんでした: ${e?.message || e}`, 3); }
  }

  joinRoom(code) {
    const n = this._net();
    code = sanitizeCode(code);
    if (!n || typeof n.join !== 'function' || code.length !== 6) return;
    try {
      const r = n.join(code);
      if (r && typeof r.catch === 'function') r.catch((e) => this.toast(`参加できませんでした: ${e?.message || e}`, 3));
    } catch (e) { this.toast(`参加できませんでした: ${e?.message || e}`, 3); }
  }

  lobbyPlayers() {
    const n = this._net(), g = this.game;
    const host = n && (n.state === 'hosting' || n.isHost);
    const me = { name: g.settings.playerName || S.you, tag: host ? 'ホスト・あなた' : 'あなた', color: '#ffb35a' };
    const out = [me];
    const others = Array.isArray(n?.players) ? n.players.filter((p) => p && !p.isLocal && p.id !== 'local') : Array.isArray(n?.remotes) ? n.remotes : [];
    for (const p of others) out.push({ name: p.name || p.id || '？', tag: p.isHost ? 'ホスト' : '', color: p.color || '#7fd38a' });
    return out;
  }

  // ==================================================================== frame
  update(dt) {
    const g = this.game, rig = g.rig, xr = rig.isXR;
    if (xr !== this._wasXR) {
      this._wasXR = xr;
      this.flat.setXR(xr);
      if (this.stack.length) { if (xr) this._placeMenu(); this.refresh(true); }
    }
    const typing = !xr && this.flat.inputFocused;
    if (rig.menu.fresh && !typing) { rig.menu.consume(); this._onMenuButton(); }
    if (!xr) {
      const b = rig.flat.keys.has('KeyB');
      if (b && !this._kb && !typing) this._onArsenalKey();
      this._kb = b;
    }
    const open = this.stack.length > 0;
    if (!xr && open && document.pointerLockElement) { try { document.exitPointerLock(); } catch (e) { /* ignore */ } }
    if (open) {
      this._pollT -= dt;
      if (this._pollT <= 0) { this._pollT = 0.5; if (this.spec?.poll) this.refresh(); }
      const modal = this.isModal();
      if (xr) { for (const p of this.pointers) p.update(dt, this._panels); }
      else for (const p of this.pointers) if (p.active) p.setIdle();
      for (const side of UI_SIDES) {
        const b = rig.hands[side].buttons;
        if (!xr || modal) { consumeIfPressed(b.trigger); consumeIfPressed(b.grip); }
        consumeIfPressed(b.primary);
      }
      if (modal) consumeIfPressed(rig.jump);
      rig.inputBlocked = modal || typing;
    } else {
      for (const p of this.pointers) if (p.active) p.setIdle();
      if (rig.inputBlocked) rig.inputBlocked = false;
    }
    this.wheel.update(dt);
    if (!open && !this.wheel.isOpen && !xr && !(g.sandbox && !g.sandbox.__null && g.sandbox.placer?.capturesWheel)) this._quickEquip();   // placer: wheel = count
  }

  lateUpdate(dt) {
    const g = this.game, rig = g.rig, xr = rig.isXR;
    if (this._prewarm) {
      this._prewarm = false;
      for (const p of this.pointers) p.setIdle();
      if (!this.stack.length || !xr) this.menuPanel.hide(true);
    }
    this.menuPanel.tick(dt);
    if (xr && this.stack.length && this.menuPanel.group.visible) {
      // re-summon if the player walked away from a (non-modal) menu
      if (this.menuPanel.group.position.distanceToSquared(rig.head) > 3.8 * 3.8) this._placeMenu();
    }
    for (const p of this.pointers) p.lateUpdate(dt);
    this.wrist.lateUpdate(dt);
    this.bannerHud.lateUpdate(dt);
    this.toastHud.lateUpdate(dt);
    this.vignette.lateUpdate(dt);
    this.wheel.lateUpdate(dt);
    if (!xr) this.flat.lateUpdate(dt);
  }

  // ==================================================================== internals
  _onModeStart(mode) {
    const id = mode?.id;
    if (id === 'title') { this.setObjective(''); this.showMainMenu(); return; }
    if (this.stack.length && !this._isTop('result')) this.hideMenu();
  }

  _onMenuButton() {
    const cur = this.game.modes?.current?.id;
    if (!this.stack.length) {
      if (!cur || cur === 'title') this.showMainMenu(); else this.showPause();
      this.sound('ui_click', 0.6);
      return;
    }
    if (this.stack.length > 1) { this.back(); this.sound('ui_click', 0.5); return; }
    const root = this.stack[0].id;
    if (root === 'main') { if (this.game.rig.isXR) this._placeMenu(); return; }   // re-summon
    if (root === 'result') return;
    this.hideMenu();
  }

  _onArsenalKey() {
    if (this._isTop('arsenal')) { this.back(); return; }
    if (this.stack.length && this.stack[0].id === 'main' && !this.stack.some((e) => e.id === 'arsenal')) { this.open('arsenal', { hand: 'right' }); return; }
    if (!this.stack.length) this.openArsenal('right');
  }

  _quickEquip() {
    const rig = this.game.rig, reg = this.registry;
    const k = rig.slotKey;
    if (k >= 1 && k <= 8) {
      const side = rig.slotShift ? 'left' : 'right';
      const id = reg.favorites(side)[k - 1];
      if (id && reg.equip(side, id)) { this.sound('ui_click', 0.6); this.notifyEquip(side, reg.get(id)); }
    }
    const sx = rig.hands.right.stick.x;
    if (sx !== 0) {
      const fav = reg.favorites('right');
      const ids = fav.filter(Boolean);
      if (ids.length) {
        const cur = ids.indexOf(reg.equippedId('right'));
        const next = ids[((cur < 0 ? (sx > 0 ? -1 : 0) : cur) + (sx > 0 ? 1 : -1) + ids.length) % ids.length];
        if (reg.equip('right', next)) { this.sound('ui_hover', 0.6); this.notifyEquip('right', reg.get(next)); }
      }
    }
  }

  _pauseTime() {
    const g = this.game;
    const online = g.modes?.current?.id === 'online' || (this._net() && this._net().state !== 'offline');
    if (!online && !g.time.paused) { g.time.paused = true; this._pausedTime = true; }
  }

  /** Re-acquire pointer lock after closing a menu from a DOM click (needs the user gesture). */
  _relock() {
    const g = this.game;
    if (g.rig.isXR || g.testMode || !this._inGesture) return;
    try { const r = g.renderer.domElement.requestPointerLock?.(); if (r && r.catch) r.catch(() => {}); } catch (e) { /* ignore */ }
  }

  /** Place the menu panel ~1.5 m ahead at head yaw (closer if a wall is in the way), facing the head. */
  _placeMenu() {
    const g = this.game, rig = g.rig, pl = this.menuPanel;
    const head = rig.head, yaw = rig.headYaw;
    _fwd.set(-Math.sin(yaw), 0, -Math.cos(yaw));
    const wide = this.stack.length && this.stack[this.stack.length - 1].id === 'arsenal';
    let d = wide ? 1.7 : 1.5;
    const hit = g.physics?.raycast?.(head, _fwd, d + 0.3, { groups: RAY_GROUPS, excludeCollider: g.player?.collider });
    if (hit && hit.distance < d + 0.3) d = Math.max(0.75, hit.distance - 0.3);
    _v.copy(head).addScaledVector(_fwd, d);
    _v.y = head.y - 0.12;
    pl.group.position.copy(_v);
    pl.group.rotation.set(-Math.atan2(head.y - _v.y, d), yaw, 0, 'YXZ');
    pl.anim = 0;
    pl.show();
    this._menuDist = this._menuDist0 = d; this._menuBaseY = _v.y; this._menuHeadY = head.y;
    this._liftAboveGround();
    pl.updatePlacement();
  }

  /**
   * Keep the menu panel's bottom edge above the terrain (a tall screen opened facing uphill would otherwise sink its
   * lower buttons into the slope). Raised at most 0.45 m above the eyes and, when that is not enough, slid toward the
   * head (down to 0.9 m); re-tilted to face the head. Run after each placement and each repaint (the screen height
   * changes with the content).
   */
  _liftAboveGround() {
    const g = this.game, t = g.terrain, pl = this.menuPanel;
    if (!t || typeof t.heightAt !== 'function' || !g.rig.isXR) return;
    if (this._menuBaseY === undefined) return;
    const p = pl.group.position, half = pl.heightM * 0.5, headY = this._menuHeadY, cap = headY + 0.45;
    const yaw = pl.group.rotation.y, sx = -Math.sin(yaw), sz = -Math.cos(yaw), rx = Math.cos(yaw), rz = -Math.sin(yaw);
    const d0 = this._menuDist || 1.5, hx = p.x - sx * d0, hz = p.z - sz * d0;   // head (x, z) at placement
    let d = this._menuDist0 || d0, want = this._menuBaseY;
    for (let step = 0; step < 6; step++) {
      // highest ground under the panel's left edge, centre and right edge, at its plane and a little behind it
      // (a panel raised above the eyes leans back, its lower edge toward the slope)
      let ground = -Infinity;
      for (let i = -1; i <= 1; i++) {
        for (let b = 0; b <= 0.2; b += 0.2) {
          ground = Math.max(ground, t.heightAt(hx + sx * (d + b) + rx * i * pl.widthM * 0.5, hz + sz * (d + b) + rz * i * pl.widthM * 0.5));
        }
      }
      want = Math.max(this._menuBaseY, ground + 0.1 + half);
      if (want <= cap || d <= 0.9) break;
      d = Math.max(0.9, d - 0.12);
    }
    want = Math.min(cap, want);
    if (Math.abs(want - p.y) < 1e-3 && d === d0) return;
    p.set(hx + sx * d, want, hz + sz * d);
    this._menuDist = d;
    pl.group.rotation.set(-Math.atan2(headY - p.y, d), yaw, 0, 'YXZ');
    pl.updatePlacement();
  }
}
