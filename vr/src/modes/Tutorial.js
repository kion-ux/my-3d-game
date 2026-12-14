// 修練場 (mode id 'tutorial'): guided, skippable onboarding (~3 min) in the village plaza.
// Steps advance on success detection; each step shows the objective line, a toast, a floating instruction board near
// the task (Japanese, VR or desktop wording from game.rig.isXR) and, in VR, a ghost hand looping the gesture
// (opts.ghost = true shows it on desktop too).
//   move 3 m → turn → fireball the training dummy → trace strokes over the practice wall with 断弧 and release them
//   (pieces cut; the quick-swing crescent still counts) → telekinesis throw →
//   ward against a slow orb → equip from the spell wheel / favourites → open 魔導書・武具庫 → spar with one golem.
// Never blocks the player: [N] (desktop) or holding the left stick click (VR) skips a step, and a step that is not done
// after 90 s advances by itself. Completion: progress.note('tutorialDone') (+ achievement, XP).
// Test hooks: mode.stepIndex, mode.stepId, mode.skipStep(), mode.steps (ids).
import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';
import { Mode, live } from './Mode.js';
import { CanvasPlane } from '../ui/Panel.js';
import { C, font, wrapBalanced, panelBg, goldText } from '../ui/draw.js';
import { clamp, damp } from '../core/math.js';
import { saveLoadout, restoreLoadout } from './challenges/common.js';

const _v = new THREE.Vector3();
const _w = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _q2 = new THREE.Quaternion();
const _e = new THREE.Euler();
const UP = new THREE.Vector3(0, 1, 0);
const AUTO_SKIP = 90;
const BOARD_W = 760, BOARD_H = 320, BOARD_MPP = 0.0034;
// height of what stands at each anchor (m): the board floats above it, never inside it (the practice wall is 2.5 m)
const ANCHOR_TOP = { marker: 0.2, dummy: 1.95, wall: 2.5, crates: 1.3, turret: 1.95, golem: 2.6 };
const KNUCKLE_Z = -0.045;        // ghost hand: finger bend starts at the knuckle line (hand-local z)
const SKIP_HOLD = 2;             // seconds of left-stick press (stick centred) that skip a VR tutorial step

/**
 * Step table. vr / pc: instruction text; gesture: ghost-hand animation; at: board anchor key.
 * check(mode, st, dt) -> true when done. setup(mode, st) runs on entry.
 */
const STEPS = [
  {
    id: 'move', title: '移動', gesture: 'stick', at: 'marker',
    vr: '左スティックを倒して歩こう。光る円まで進め（3m）', pc: 'WASD で歩こう。光る円まで進め（3m）',
    setup(m, st) { st.from = m.game.player.position.clone(); m.marker('marker'); },
    check(m, st) { const p = m.game.player.position; return Math.hypot(p.x - st.from.x, p.z - st.from.z) >= 3; },
  },
  {
    id: 'turn', title: '向きを変える', gesture: 'turn', at: 'head',
    vr: '右スティックを左右に倒すと向きが変わる（スナップターン）。左右を見回そう', pc: 'マウスを動かして振り向こう。左右を見回そう',
    setup(m, st) { st.acc = 0; st.last = m.game.rig.headYaw; st.snaps = 0; },
    check(m, st) {
      const rig = m.game.rig;
      if (rig.turnSnap) st.snaps++;
      let d = rig.headYaw - st.last; st.last = rig.headYaw;
      d = Math.atan2(Math.sin(d), Math.cos(d));
      st.acc += Math.abs(d);
      return st.snaps >= 2 || st.acc >= 1.4;
    },
  },
  {
    id: 'fireball', title: '火球', gesture: 'throw', at: 'dummy',
    vr: '右トリガーを握って溜め、腕を振って木人へ投げつけろ', pc: '左クリックで右手の火球。照準を木人に合わせて撃て',
    setup(m, st) { m.equip('right', 'fireball'); m.ensureDummy(); st.hit = false; },
    onDamage(m, st, target, amount, source) { if (target === m.dummy && source === m.game.player) st.hit = true; },
    check(m, st) { return st.hit; },
  },
  {
    id: 'rift', title: '断弧', gesture: 'trace', at: 'wall',
    vr: '断弧：二本指の剣印。トリガーを引いたまま壁の上に線をなぞり、離して一筆（重ねてもよい）。グリップで解き放つと、なぞった形どおりに斬れる',
    pc: '断弧：左ドラッグで壁の上に線をなぞる（何本でも重ねられる）。右クリックで解き放つと、なぞった形どおりに斬れる',
    setup(m, st) { m.equip('right', 'rift'); m.ensureWall(); st.base = m.wallCuts(); },
    progress(m, st) { return `切断 ${Math.min(3, m.wallCuts() - st.base)}/3`; },
    check(m, st) { return m.wallCuts() - st.base >= 3; },
  },
  {
    id: 'telekinesis', title: '念動', gesture: 'grab', at: 'crates',
    vr: '瓦礫や木箱に手を向けてグリップで掴み、腕を振って離すと投げられる', pc: 'E（右手）で瓦礫や木箱を掴み、マウスを振って離すと投げられる',
    setup(m, st) { m.ensureCrates(); st.held = new Set(); st.thrown = false; },
    check(m, st) {
      const tk = live(m.game.telekinesis);
      const holds = tk && Array.isArray(tk.holds) ? tk.holds : [];
      const now = new Set();
      for (const h of holds) if (h && h.target) now.add(h.target);
      for (const t of st.held) {
        if (now.has(t)) continue;
        const lv = t.body && t.alive !== false ? t.body.linvel?.() : t.velocity;
        if (lv && Math.hypot(lv.x, lv.y, lv.z) > 4) st.thrown = true;
      }
      st.held = now;
      return st.thrown;
    },
  },
  {
    id: 'ward', title: '結界', gesture: 'push', at: 'turret',
    vr: '左トリガーで結界を構えよ。飛来する光弾が当たる瞬間に押し出すと弾き返せる', pc: '右クリックで左手の結界を構えよ。光弾が当たる直前に構えると弾き返せる',
    setup(m, st) { m.equip('left', 'ward'); m.ensureTurret(); st.blocks = 0; st.parry = false; st.shotT = 1.5; },
    progress(m, st) { return st.blocks ? `防御 ${st.blocks}/2` : ''; },
    update(m, st, dt) { st.shotT -= dt; if (st.shotT <= 0) { st.shotT = 3.2; m.shootOrb(); } },
    check(m, st) { return st.parry || st.blocks >= 2; },
  },
  {
    id: 'wheel', title: '魔法環', gesture: 'wheel', at: 'head',
    vr: 'A / X ボタン長押しで魔法環を開き、手を動かして選び、離して装備しよう', pc: '数字キー 1〜8 でお気に入りの魔法を装備しよう',
    setup(m, st) { st.done = false; },
    onEquip(m, st, e) { if (!m._equipping && e && e.caster === m.game.spells?.localCaster) st.done = true; },
    check(m, st) { return st.done; },
  },
  {
    id: 'arsenal', title: '魔導書・武具庫', gesture: 'button', at: 'head',
    vr: 'Y ボタンでメニュー →「魔導書・武具庫」。300種を超える魔法・武器・道具を見てみよう（閉じると次へ）', pc: 'B キーで「魔導書・武具庫」を開こう。300種を超える魔法・武器・道具を見られる（閉じると次へ）',
    setup(m, st) { st.seen = false; m.pollArsenal(st); },
    check(m, st) { if (m.arsenalOpen()) st.seen = true; return st.seen && !m.game.ui?.isMenuOpen?.(); },
  },
  {
    id: 'fight', title: '実戦', gesture: 'slash', at: 'golem',
    vr: '学んだ全てで石兵を倒せ。刃は敵の手足をも断つ', pc: '学んだ全てで石兵を倒せ。断弧の刃は敵の手足をも断つ',
    setup(m, st) { m.equip('right', 'rift'); m.equip('left', 'fireball'); st.dead = false; m.spawnGolem(st); },
    check(m, st) { return st.dead; },
  },
];

export class TutorialMode extends Mode {
  static id = 'tutorial';
  constructor(game, modes) {
    super(game, modes);
    this.label = '修練場'; this.skyMood = 'day'; this.musicScene = 'tutorial';
    this.steps = STEPS.map((s) => s.id);
    this.stepIndex = -1; this.step = null; this.st = {};
    this.anchors = {}; this.dummy = null; this.turret = null; this.golem = null; this.wall = null;
    this._equipping = false; this._skipHold = 0; this._nPrev = false; this._warned = false; this._limbHint = false;
    this._board = null; this._ghost = null; this._boardSig = ''; this._markerFx = null; this._poll = null;
  }

  get stepId() { return this.step ? this.step.id : null; }

  // ------------------------------------------------------------------ lifecycle
  enter() {
    const g = this.game, p = g.player;
    this._saved = saveLoadout(g);
    p.infiniteMana = true;
    this.modes.worldDirty = true;
    // task anchors around the spawn (forward f, right r)
    const sp = this.playerSpawn(), yaw = sp.yaw || 0, o = sp.pos;
    const f = new THREE.Vector3(-Math.sin(yaw), 0, -Math.cos(yaw)), r = new THREE.Vector3(Math.cos(yaw), 0, -Math.sin(yaw));
    const at = (fw, rt) => { const v = o.clone().addScaledVector(f, fw).addScaledVector(r, rt); v.y = g.terrain ? g.terrain.heightAt(v.x, v.z) : o.y; return v; };
    this.yaw = yaw;
    this.anchors = { marker: at(3.6, -1.2), dummy: at(7, -2), wall: at(8, 3.2), crates: at(3.2, 3), turret: at(12, 0), golem: at(13, -1), origin: o.clone() };
    try { this._buildVisuals(); } catch (e) { g.reportError('tutorial.visuals', e); }
    this.listen('damage', (e) => { const s = this.step; if (s?.onDamage && e) s.onDamage(this, this.st, e.target, e.amount, this.modes._credit(e.source || null)); });
    this.listen('spell:equip', (e) => { const s = this.step; if (s?.onEquip) s.onEquip(this, this.st, e); });
    this.listen('ward:parry', (e) => { if (this.step?.id === 'ward' && e?.owner === g.player) this.st.parry = true; });
    this.listen('ward:block', (e) => { if (this.step?.id === 'ward' && e?.owner === g.player) { this.st.blocks++; if (this.st.blocks === 1) this.toast('防いだ！ 当たる瞬間に押し出せば弾き返せる', 3); } });
    this.listen('actor:limb', (e) => {
      if (this._limbHint || !e || e.owner !== g.player) return;
      this._limbHint = true;
      this.toast(`${e.kind === 'leg' ? '脚' : '腕'}を斬り落とした！ 刃は敵の手足を断ち、動きを鈍らせる`, 4);
    });
    this.banner('修練場', '魔法の基本を身につけよう', 2.8);
    this.after(g.testMode ? 0 : 2.4, () => this.goto(0));
  }

  exit() {
    if (this._poll) { clearInterval(this._poll); this._poll = null; }
    this._markerFx?.kill?.(); this._markerFx = null;
    const root = this._root;
    if (root) { root.parent?.remove(root); root.traverse((o) => { if (o.isMesh && o.geometry !== this._planeGeo) { o.geometry?.dispose?.(); } }); }
    if (this._board) { this._board.tex.dispose(); this._board.material.dispose(); }
    this._ghostMat?.dispose?.();
    restoreLoadout(this.game, this._saved);
  }

  update(dt) {
    if (this.ended) { this._animate(dt); return; }
    const s = this.step;
    if (s) {
      try { s.update?.(this, this.st, dt); } catch (e) { this.game.reportError(`tutorial.${s.id}`, e); }
      let done = false;
      try { done = !!s.check(this, this.st, dt); } catch (e) { this.game.reportError(`tutorial.${s.id}`, e); }
      if (done) this.complete();
      else {
        this._skipInput(dt);
        if (this.stateTime > AUTO_SKIP * 0.5 && !this._warned) { this._warned = true; this.toast(`難しければ ${this.game.rig.isXR ? '左スティックを倒さずに押し込み長押し' : 'N キー'} でスキップできる`, 4); }
        if (this.stateTime > AUTO_SKIP) this.skipStep();
      }
    }
    this._animate(dt);
  }

  // ------------------------------------------------------------------ flow
  goto(i) {
    if (this.ended) return;
    this._markerFx?.kill?.(); this._markerFx = null;
    if (this._poll) { clearInterval(this._poll); this._poll = null; }
    if (i >= STEPS.length) { this.done(); return; }
    this.stepIndex = i; this.step = STEPS[i]; this.st = {}; this._warned = false; this._skipHold = 0;
    this.setState(this.step.id);
    try { this.step.setup?.(this, this.st); } catch (e) { this.game.reportError(`tutorial.setup ${this.step.id}`, e); }
    const text = this.text();
    this.objective(`修練 ${i + 1}/${STEPS.length}：${this.step.title}`);
    this.toast(text, 4.5);
    // XR: the floating instruction board already shows step number and title, and the head-locked strip (drawn on top,
    // no depth test) would cover the board's right end, so the strip is only used on desktop.
    const xr = !!this.game.rig.isXR;
    this.modes.hud.set({ title: xr ? '' : '修練場', sub: xr ? '' : `${i + 1}/${STEPS.length} ${this.step.title}`, lives: null, score: null, timer: null });
    this._boardSig = '';
  }

  /** The current step succeeded. */
  complete() {
    const s = this.step;
    this.step = null;
    this.sfx('pickup', null, { volume: 0.7, pitch: 1.2 });
    this.haptic(0.5, 60);
    try { this.game.particles?.burst?.('magicSparkle', this.game.player.center, 1); } catch (e) { /* cosmetic */ }
    this.toast(`${s.title}：達成！`, 1.6);
    this.after(this.game.testMode ? 0 : 1.2, () => this.goto(this.stepIndex + 1));
  }

  skipStep() {
    if (!this.step || this.ended) return;
    this.toast(`${this.step.title}：スキップ`, 1.5);
    this.step = null;
    this.goto(this.stepIndex + 1);
  }

  done() {
    const g = this.game;
    this.step = null;
    this.note('tutorialDone', {});
    try { g.progress?.addXp?.(150, '修練場'); } catch (e) { /* progress optional */ }
    try { localStorage.setItem('magia-tutorial-done', '1'); } catch (e) { /* ignore */ }
    this.modes.setRecord('tutorial:done', 1);
    this.finish({ outcome: 'victory', mode: this.id });
    this.dismissEnemies();                    // a skipped 実戦 step must not leave the training golem chasing the player
    this.stinger('victory'); this.sfx('victory', null, { volume: 0.8 });
    this.banner('修練完了', '基本は身についた。次は試練だ', 3.2);
    this.objective('');
    this.modes.hud.reset();
    if (this._board) this._board.hide();
    if (this._ghost) this._ghost.visible = false;
    this.after(g.testMode ? 0.1 : 3, () => this.showPanel({
      title: '修練完了', subtitle: '修練場',
      lines: ['移動・火球・断弧・念動・結界・魔法環・武具庫', '全ての基本を身につけた', '経験値 +150'],
      buttons: [
        { label: '試練に挑む', action: () => this.modes.start('challenge') },
        { label: 'サンドボックス', action: () => this.modes.start('sandbox') },
        { label: 'もう一度', action: () => this.modes.restart() },
        { label: 'モード選択に戻る', action: () => this.modes.start('title') },
      ],
    }));
  }

  text() { const s = this.step || STEPS[Math.max(0, this.stepIndex)]; return this.game.rig.isXR ? s.vr : s.pc; }

  _skipInput(dt) {
    const rig = this.game.rig;
    if (rig.isXR) {
      const b = rig.hands?.left?.buttons?.stick;
      // The same press is sprint (Rig: stick pressed while moving), so the skip hold only counts while the
      // stick is centred; holding the stick in while walking/sprinting never skips a step.
      const centred = !rig.move || rig.move.lengthSq() < 0.04;
      this._skipHold = b && b.pressed && centred ? this._skipHold + dt : 0;
      if (this._skipHold > SKIP_HOLD) { this._skipHold = 0; this.skipStep(); }
    } else {
      const n = !!rig.flat?.keys?.has?.('KeyN');
      if (n && !this._nPrev) this.skipStep();
      this._nPrev = n;
    }
  }

  // ------------------------------------------------------------------ step helpers (also used by tests)
  equip(side, id) {
    const c = this.game.spells?.localCaster;
    if (!c || typeof c.setSpell !== 'function') return false;
    this._equipping = true;
    try { return c.setSpell(side, id); } catch (e) { return false; } finally { this._equipping = false; }
  }

  marker(key) {
    const p = this.anchors[key];
    _v.copy(p); _v.y += 0.06;
    try { this._markerFx = this.game.vfx?.runeCircle?.(_v, UP, 1.1, 600, 0x8fe3ff) || null; } catch (e) { this._markerFx = null; }
  }

  ensureDummy() {
    if (this.dummy && this.dummy.alive) return this.dummy;
    const p = this.anchors.dummy, o = this.anchors.origin;
    this.dummy = this.spawnActor('dummy', p, { yaw: Math.atan2(-(o.x - p.x), -(o.z - p.z)) });
    if (!this.dummy) this.toast('（木人を準備できませんでした ・ N でスキップ）', 3);
    return this.dummy;
  }

  ensureWall() {
    if (this.wall) return this.wall;
    try { this.wall = this.game.worldgen?.spawnBlueprint?.('wall', this.anchors.wall, this.yaw, { len: 4, h: 2.5 }) || null; } catch (e) { this.game.reportError('tutorial.wall', e); }
    return this.wall;
  }

  /** Pieces cut / knocked out of the practice wall so far (pieces multiply when sliced). */
  wallCuts() {
    const w = this.wall;
    if (!w) return 0;
    if (w._n0 === undefined) { w._n0 = w.pieces.size; w._cuts = 0; w._t = w.lastCut?.t ?? 0; }
    const t = w.lastCut?.t ?? 0;
    if (t !== w._t) { w._t = t; w._cuts++; }
    return Math.max(w._cuts, w.pieces.size - w._n0);
  }

  ensureCrates() {
    if (this._crates) return;
    this._crates = true;
    try { this.game.worldgen?.spawnBlueprint?.('crates', this.anchors.crates, this.yaw, {}); } catch (e) { this.game.reportError('tutorial.crates', e); }
  }

  ensureTurret() {
    if (this.turret && this.turret.alive) return;
    const p = this.anchors.turret, o = this.anchors.origin;
    this.turret = this.spawnActor('dummy', p, { yaw: Math.atan2(-(o.x - p.x), -(o.z - p.z)) });
  }

  /** A slow glowing orb from the turret dummy toward the player (weak; meant to be blocked / parried). */
  shootOrb() {
    const g = this.game, pr = live(g.projectiles);
    if (!pr || typeof pr.spawn !== 'function') return;
    const from = _v.copy(this.anchors.turret); from.y += 1.6;
    const to = _w.copy(g.player.center || g.player.position);
    const dir = to.sub(from).normalize();
    try {
      pr.spawn('custom', from, dir.multiplyScalar(5.5), this.turret || null, {
        style: 'orb', radius: 0.2, size: 0.2, color: '#ffe9a8', emissive: 1, gravity: 0, life: 6, damage: 3, dmgType: 'magic',
        trail: { color: '#ffe9a8', width: 0.08, core: 0.4 }, light: false,
      });
    } catch (e) { this.game.reportError('tutorial.orb', e); }
    this.sfx('magic_generic', from, { volume: 0.5, pitch: 1.4 });
  }

  spawnGolem(st) {
    this.spawnTelegraphed('golem', this.anchors.golem, { team: 'enemy', level: 0.6, onSpawn: (a) => {
      this.golem = a;
      if (!a) { st.dead = true; return; }
      this.modes.hud.setBoss(a, { name: '石兵（修練用）' });
    } }, this.game.testMode ? 0.1 : 2);
  }

  onKill(victim) { if (this.step?.id === 'fight' && victim && victim === this.golem) this.st.dead = true; }

  onPlayerDeath() { this.toast('倒れた… すぐに復活する', 2.5); }

  arsenalOpen() { const s = this.game.ui?.stack; return Array.isArray(s) && s.some((x) => x && x.id === 'arsenal'); }

  /** The game is paused while the arsenal is open, so watch for it on a real-time timer. */
  pollArsenal(st) {
    if (this._poll) clearInterval(this._poll);
    this._poll = setInterval(() => { if (this.arsenalOpen()) st.seen = true; }, 100);
  }

  // ------------------------------------------------------------------ visuals: instruction board + ghost hand
  _buildVisuals() {
    const g = this.game;
    const root = this._root = new THREE.Group();
    root.name = 'tutorial';
    g.scene.add(root);
    // the board lives in a holder: CanvasPlane.tick() owns the board group's scale (pop animation), the holder carries
    // the placement and the distance scale that keeps far boards legible
    const holder = this._boardHolder = new THREE.Group();
    holder.name = 'tutorial-board-holder';
    root.add(holder);
    const b = this._board = new CanvasPlane(g.renderer, { w: BOARD_W, h: BOARD_H, mpp: BOARD_MPP, renderOrder: 21, name: 'tutorial-board' });
    holder.add(b.group);
    b.group.visible = false;
    this._bScale = 0;
    // ghost hand: one mesh (palm, thumb, four capsule fingers) with a holographic fresnel shader; the fingers curl in the
    // vertex shader (uCurl) so a gesture never re-uploads geometry
    const mat = this._ghostMat = ghostMaterial();
    const ghost = this._ghost = new THREE.Mesh(ghostHandGeometry(), mat);
    ghost.name = 'tutorial-ghost-hand';
    ghost.renderOrder = 22;
    ghost.frustumCulled = false;
    ghost.scale.setScalar(1.35);
    ghost.visible = false;
    root.add(ghost);
    this._gt = 0;
  }

  _animate(dt) {
    const g = this.game, b = this._board;
    if (!b) return;
    b.tick(dt);
    const s = this.step || (this.ended ? null : STEPS[this.stepIndex]);
    if (!s || this.ended) { if (this._ghost) this._ghost.visible = false; return; }
    // ---- board: redraw on content change, placed above the task anchor (or ahead of the player), facing the head
    const prog = s.progress ? s.progress(this, this.st) : '';
    const sig = `${this.stepIndex}|${g.rig.isXR}|${prog}`;
    if (sig !== this._boardSig) { this._boardSig = sig; this._drawBoard(s, prog); b.show(); }
    const head = g.rig.head;
    const a = this.anchors[s.at];
    const grp = this._boardHolder;
    let scale = 0.8;                                   // a head-anchored board is 2.6 m ahead: 0.8 keeps it ~40° wide
    if (a && s.at !== 'head') {
      // above the task: scaled with distance so the text keeps a legible angular size (~1.2° per line from far away),
      // lifted clear of what stands there and pulled a little toward the player so it never sits inside it
      _w.set(head.x - a.x, 0, head.z - a.z);
      const dist = _w.length();
      scale = clamp(dist / 5.5, 1, 2.4);
      this._bScale = this._bScale > 0 ? damp(this._bScale, scale, 3, dt) : scale;
      const halfH = 0.5 * BOARD_H * BOARD_MPP * this._bScale;
      _w.multiplyScalar(dist > 1e-3 ? Math.min(0.9, dist * 0.25) / dist : 0);
      _v.set(a.x + _w.x, a.y + Math.max(2.6, (ANCHOR_TOP[s.at] ?? 2) + halfH + 0.3), a.z + _w.z);
      grp.position.copy(_v);
    } else {
      const yaw = g.rig.headYaw;
      this._bScale = this._bScale > 0 ? damp(this._bScale, scale, 3, dt) : scale;
      _v.set(head.x - Math.sin(yaw) * 2.6, head.y + 0.35, head.z - Math.cos(yaw) * 2.6);
      grp.position.lerp(_v, grp.position.lengthSq() < 0.01 ? 1 : Math.min(1, dt * 3));
    }
    grp.scale.setScalar(this._bScale);
    grp.rotation.set(0, Math.atan2(head.x - grp.position.x, head.z - grp.position.z), 0);
    // ---- ghost hand, ~0.55 m ahead-right of the head, looping the gesture
    this._gt += dt;
    const gh = this._ghost;
    gh.visible = g.rig.isXR || this.opts.ghost === true;   // desktop players get the key text instead
    if (!gh.visible) return;
    const u = (this._gt % 1.8) / 1.8;
    const ease = (x) => x * x * (3 - 2 * x);
    let x = 0.22, y = -0.2, z = -0.55, rx = -0.3, ry = 0, rz = 0, curl = 0;
    switch (s.gesture) {
      case 'stick': z -= 0.08 * Math.sin(u * Math.PI * 2); rx -= 0.25 * Math.sin(u * Math.PI * 2); break;
      case 'turn': ry = 0.6 * Math.sin(u * Math.PI * 2); curl = 0.6; break;
      case 'throw': { const k = u < 0.6 ? ease(u / 0.6) : 1 - ease((u - 0.6) / 0.4); z += 0.14 - 0.5 * (u < 0.6 ? 0 : 1) * ease(Math.min(1, (u - 0.6) / 0.15)) + 0.0 * k; y += 0.12 * k; curl = u < 0.6 ? 0.9 : 0; rx = -0.3 - 0.5 * k; break; }
      case 'slash': { const k = u < 0.5 ? 0 : ease(Math.min(1, (u - 0.5) / 0.25)); x = 0.35 - 0.6 * k; y = -0.05 - 0.3 * k; rz = 0.8 - 1.6 * k; curl = 0.9; break; }
      case 'trace': {
        // two crossing strokes (trigger held, fingers half curled like the sword sign), then a grip squeeze releases them
        if (u < 0.32) { const k = ease(u / 0.32); x = 0.08 + 0.3 * k; y = -0.02 - 0.26 * k; }
        else if (u < 0.4) { const k = ease((u - 0.32) / 0.08); x = 0.38; y = -0.28 + 0.26 * k; }
        else if (u < 0.72) { const k = ease((u - 0.4) / 0.32); x = 0.38 - 0.3 * k; y = -0.02 - 0.26 * k; }
        else { const k = ease(Math.min(1, (u - 0.72) / 0.28)); x = 0.08; y = -0.28 + 0.26 * k; }
        rx = -0.15; curl = 0.45;
        if (u > 0.76) { const k = ease(Math.min(1, (u - 0.76) / 0.08)) * (1 - ease(Math.max(0, (u - 0.9) / 0.1))); curl = 0.45 + 0.55 * k; z -= 0.12 * k; }
        break;
      }
      case 'grab': { const reach = u < 0.35 ? ease(u / 0.35) : 1; z -= 0.2 * reach; curl = u > 0.35 ? 1 : 0; if (u > 0.55) { const k = ease(Math.min(1, (u - 0.55) / 0.3)); z += 0.2 + -0.45 * k; y += 0.15 * k; curl = u > 0.8 ? 0 : 1; } break; }
      case 'push': { const k = u < 0.6 ? 0 : ease(Math.min(1, (u - 0.6) / 0.2)); x = -0.15; rx = -1.4; z -= 0.3 * k; break; }
      case 'wheel': x += 0.1 * Math.cos(u * Math.PI * 2); y += 0.06 * Math.sin(u * Math.PI * 2); curl = 0.4; break;
      default: y += 0.03 * Math.sin(u * Math.PI * 4); curl = 0.5; break;
    }
    _q.copy(g.rig.headQuat);
    _e.setFromQuaternion(_q, 'YXZ'); _e.x *= 0.3; _e.z = 0; _q.setFromEuler(_e);
    gh.position.set(x, y, z).applyQuaternion(_q).add(head);
    gh.quaternion.copy(_q);
    _e.set(rx, ry, rz, 'YXZ');
    gh.quaternion.multiply(_q2.setFromEuler(_e));
    const gu = this._ghostMat.uniforms;
    gu.uCurl.value = clamp(curl, 0, 1);
    gu.uOpacity.value = 0.55 + 0.25 * (0.5 + 0.5 * Math.sin(this._gt * 4));
  }

  _drawBoard(s, prog) {
    const b = this._board, W = BOARD_W, H = BOARD_H;
    const ctx = b.begin(W, H);
    panelBg(ctx, 4, 4, W - 8, H - 8, { radius: 24, accent: '#8fe3ff' });
    ctx.textAlign = 'left'; ctx.textBaseline = 'alphabetic';
    ctx.font = font(26); ctx.fillStyle = C.inkDim;
    ctx.fillText(`修練 ${this.stepIndex + 1} / ${STEPS.length}`, 40, 58);
    goldText(ctx, s.title, W / 2, 66, 44);
    ctx.font = font(30, '700'); ctx.fillStyle = C.ink; ctx.textAlign = 'left';
    const lines = wrapBalanced(ctx, this.game.rig.isXR ? s.vr : s.pc, W - 80, 4);
    lines.forEach((ln, i) => ctx.fillText(ln, 40, 124 + i * 42));
    if (prog) { ctx.font = font(30); ctx.fillStyle = '#ffd27a'; ctx.textAlign = 'right'; ctx.fillText(prog, W - 40, H - 34); }
    ctx.font = font(20, '600'); ctx.fillStyle = C.inkFaint; ctx.textAlign = 'left';
    ctx.fillText(this.game.rig.isXR ? 'スキップ：左スティック押し込み長押し' : 'スキップ：N キー', 40, H - 34);
    b.end();
  }
}

/** Holographic ghost-hand material: additive fresnel rim (edges glow, the face-on middle stays faint) + vertex finger curl. */
function ghostMaterial() {
  return new THREE.ShaderMaterial({
    uniforms: { uColor: { value: new THREE.Color(0x5cc4ff) }, uOpacity: { value: 0.6 }, uCurl: { value: 0 }, uK: { value: 2.3 / 0.07 }, uKnuckle: { value: KNUCKLE_Z } },
    vertexShader: `uniform float uCurl; uniform float uK; uniform float uKnuckle;
      attribute float aBend;
      varying vec3 vN; varying vec3 vV;
      void main() {
        vec3 p = position, n = normal;
        // bend the fingers toward the palm (-y) around the knuckle line: a constant-curvature curl, full fist at uCurl = 1
        float k = uCurl * uK * aBend, d = max(0.0, uKnuckle - p.z);
        if (k > 1e-3 && d > 0.0) {
          float r = 1.0 / k, ph = k * d, c = cos(ph), s = sin(ph);
          p.y = -r + (r + p.y) * c; p.z = uKnuckle - (r + position.y) * s;
          n = vec3(n.x, n.y * c + n.z * s, -n.y * s + n.z * c);
        }
        vec4 mv = modelViewMatrix * vec4(p, 1.0);
        vN = normalize(normalMatrix * n); vV = -mv.xyz;
        gl_Position = projectionMatrix * mv;
      }`,
    fragmentShader: `uniform vec3 uColor; uniform float uOpacity;
      varying vec3 vN; varying vec3 vV;
      void main() {
        float f = 1.0 - abs(dot(normalize(vN), normalize(vV)));
        float a = uOpacity * (0.12 + 0.88 * f * f);
        gl_FragColor = vec4(uColor * (0.55 + 1.1 * f * f), a);
        #include <colorspace_fragment>
      }`,
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, toneMapped: false, fog: false,
  });
}

/**
 * Right hand, palm down, fingers along -z, thumb toward -x (hand-local metres): rounded palm, two-part thumb and four
 * capsule fingers merged into one indexed geometry (~1.6k vertices) with an aBend weight (1 = finger, curls).
 */
function ghostHandGeometry() {
  const parts = [];
  const add = (geo, bend, q, x, y, z) => { if (q) geo.applyQuaternion(q); geo.translate(x, y, z); parts.push([geo, bend]); };
  add(new RoundedBoxGeometry(0.082, 0.026, 0.09, 2, 0.011), 0, null, 0, 0, 0);
  const alongZ = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), Math.PI / 2);
  const fingers = [[-0.0285, 0.066, 0.0092], [-0.0095, 0.075, 0.0096], [0.0095, 0.071, 0.0091], [0.0285, 0.056, 0.0082]];
  for (const [x, len, r] of fingers) add(new THREE.CapsuleGeometry(r, len - 2 * r, 4, 10), 1, alongZ, x, -0.002, KNUCKLE_Z + 0.006 - len / 2);
  // thumb: metacarpal + phalanx, out to the side and forward, slightly below the palm
  const t1 = new THREE.Vector3(-0.6, -0.18, -0.78).normalize(), t2 = new THREE.Vector3(-0.25, -0.2, -0.95).normalize();
  const up = new THREE.Vector3(0, 1, 0);
  const b1 = new THREE.Vector3(-0.03, -0.004, 0.02), m1 = b1.clone().addScaledVector(t1, 0.022), b2 = b1.clone().addScaledVector(t1, 0.042);
  const m2 = b2.clone().addScaledVector(t2, 0.02);
  add(new THREE.CapsuleGeometry(0.0118, 0.03, 4, 10), 0, new THREE.Quaternion().setFromUnitVectors(up, t1), m1.x, m1.y, m1.z);
  add(new THREE.CapsuleGeometry(0.0102, 0.024, 4, 10), 0, new THREE.Quaternion().setFromUnitVectors(up, t2), m2.x, m2.y, m2.z);
  let nv = 0, ni = 0;
  for (const [g] of parts) { nv += g.attributes.position.count; ni += g.index ? g.index.count : g.attributes.position.count; }
  const pos = new Float32Array(nv * 3), nor = new Float32Array(nv * 3), bend = new Float32Array(nv), idx = new Uint16Array(ni);
  let ov = 0, oi = 0;
  for (const [g, bw] of parts) {
    const n = g.attributes.position.count;
    pos.set(g.attributes.position.array, ov * 3); nor.set(g.attributes.normal.array, ov * 3); bend.fill(bw, ov, ov + n);
    if (g.index) for (let i = 0; i < g.index.count; i++) idx[oi++] = g.index.array[i] + ov;
    else for (let i = 0; i < n; i++) idx[oi++] = i + ov;
    ov += n;
    g.dispose();
  }
  const out = new THREE.BufferGeometry();
  out.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  out.setAttribute('normal', new THREE.BufferAttribute(nor, 3));
  out.setAttribute('aBend', new THREE.BufferAttribute(bend, 1));
  out.setIndex(new THREE.BufferAttribute(idx, 1));
  return out;
}
