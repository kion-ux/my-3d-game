// Title screen and sandbox modes.
import { S } from '../ui/strings.js';   // sandbox book hint
import * as THREE from 'three';
import { Mode, live } from './Mode.js';

const _p = new THREE.Vector3();
const SPARK_COLORS = [0xff7a2a, 0x8fe3ff, 0xc9b8ff, 0xffe9a8, 0x9ad07a, 0xff3b4e];
const HINT_KEY = 'magia-hints-v1';

// ====================================================================================================== title
/** Calm village at dusk with the (non-modal) main menu; casting is free and nothing can hurt the player. */
export class TitleMode extends Mode {
  static id = 'title';
  constructor(game, modes) {
    super(game, modes);
    this.label = 'タイトル'; this.skyMood = 'dusk'; this.musicScene = 'title';
    this._sparkT = 0.6; this._k = 0;
  }

  playerSpawn() { return this.modes.points().title; }
  spawnPointFor() { return this.modes.points().title.pos; }

  enter() {
    const p = this.game.player;
    p.infiniteMana = true; p.invulnerable = true;
    try { this.game.ui?.showMainMenu?.(); } catch (e) { this.game.reportError('title.menu', e); }
  }

  update(dt) {
    // ambient magic: soft sparkles drifting around the viewpoint
    this._sparkT -= dt;
    if (this._sparkT > 0) return;
    this._sparkT = 0.45 + Math.random() * 0.5;
    const g = this.game, pt = live(g.particles);
    if (!pt || typeof pt.burst !== 'function') return;
    const h = g.rig.head, a = Math.random() * Math.PI * 2, r = 4 + Math.random() * 12;
    _p.set(h.x + Math.cos(a) * r, 0, h.z + Math.sin(a) * r);
    _p.y = (g.terrain ? g.terrain.heightAt(_p.x, _p.z) : 0) + 0.5 + Math.random() * 3.2;
    const color = SPARK_COLORS[this._k++ % SPARK_COLORS.length];
    try { pt.burst('magicSparkle', _p, 0.45, null, { color }); } catch (e) { /* cosmetic */ }
  }
}

// ====================================================================================================== sandbox
/** Free play: infinite mana by default, tools in the pause menu (UI), training dummies, control hints the first time. */
export class SandboxMode extends Mode {
  static id = 'sandbox';
  constructor(game, modes) {
    super(game, modes);
    this.label = 'サンドボックス'; this.skyMood = 'day'; this.musicScene = 'explore';
  }

  enter(opts) {
    const g = this.game, p = g.player, xr = g.rig.isXR;
    p.infiniteMana = opts.infiniteMana !== false;
    this.modes.worldDirty = true;         // spawned structures / tool edits are not reported by events
    this.banner('サンドボックス', '全ての魔法と道具で、世界を自由に壊そう', 3);
    const hints = [`無限マナ ON ・ ${xr ? 'Yボタン' : 'Tab'} でメニュー（サンドボックス道具・武具庫）`];
    let first = false;
    try { first = !localStorage.getItem(HINT_KEY); if (first && !g.testMode) localStorage.setItem(HINT_KEY, '1'); } catch (e) { first = false; }
    if (first || opts.hints === true) {
      if (xr) hints.push('トリガーで魔法 ・ 握って溜めて、投げる／振る／押し出す', 'グリップで念動：瓦礫や敵をつかんで投げつけよう', 'A / X 長押しで魔法環 ・ 手を動かして選び、離して装備', '左スティックで移動 ・ 右スティックで回転 ・ B でジャンプ');
      else hints.push('左クリック / 右クリックで右手 / 左手の魔法', 'E / Q で念動：瓦礫や敵をつかんで投げつけよう', '1〜8 でお気に入りを装備 ・ B で魔導書・武具庫', 'WASD で移動 ・ Space でジャンプ ・ Shift でダッシュ');
    }
    // sandbox 2.5.3: how to open the spawn book (turn-hand stick click in VR, K on desktop)
    try { const T = S.sbx; if (T && T.hintBookVR) hints.splice(1, 0, xr ? (g.rig?.moveSide === 'right' ? T.hintBookVRLeft : T.hintBookVR) : T.hintBookPC); } catch (e) { /* strings optional */ }
    hints.forEach((h, i) => this.after(3.4 + i * 4.4, () => this.toast(h, 4)));
    this.sandboxTools = true;
    try { live(g.sandbox)?.enable?.(true); } catch (e) { g.reportError('sandbox.enable', e); }
    if (opts.dummies === true || (opts.dummies !== false && !g.testMode)) this._spawnDummies();
  }

  /** Three training dummies in an arc ahead of the spawn (skipped silently while the type does not exist). */
  _spawnDummies() {
    const g = this.game, sp = this.playerSpawn();
    for (let i = -1; i <= 1; i++) {
      const yaw = sp.yaw + i * 0.42, d = 8.5 + Math.abs(i) * 0.8;
      _p.set(sp.pos.x - Math.sin(yaw) * d, 0, sp.pos.z - Math.cos(yaw) * d);
      if (!this._validSpawn(_p)) continue;
      const face = Math.atan2(-(sp.pos.x - _p.x), -(sp.pos.z - _p.z));
      // through the sandbox bookkeeping when it exists (undo / 「消す」 can take them away), else directly
      const sbx = live(g.sandbox);
      if (sbx?.placeAt && sbx.registry?.get?.('core:actor.dummy')) { if (!sbx.placeAt('core:actor.dummy', _p, face, { quiet: true, now: true })) break; }
      else if (!this.spawnActor('dummy', _p, { yaw: face })) break;
    }
  }

  exit() {
    // restore the world rules the sandbox tools may have changed
    const g = this.game;
    try { live(g.sandbox)?.enable?.(false); } catch (e) { g.reportError('sandbox.disable', e); }
    g.time.scale = 1;
    try { g.physics?.setGravityScale?.(1); } catch (e) { /* ignore */ }
    const fire = live(g.fire);
    if (fire) fire.enabled = true;
  }
}
