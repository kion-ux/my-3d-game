// PvE 迎撃戦: waves 1–5 escalate, wave 6 is the colossus. 3 lives, 8 s rest + 50 % heal between waves, score + rank.
// Flow: [setup panel: difficulty] → intro → (fight → rest)* → boss fight → victory / defeat → result panel.
// Written to be subclassed (endless waves, boss time attack): override planFor(n), totalWaves, parScore(), onWaveCleared(n).
import * as THREE from 'three';
import { Mode, live } from './Mode.js';
import { WORLD } from '../core/config.js';
import {
  DIFFICULTIES, DIFFICULTY_ORDER, difficultyOf, planWave, describeWave, PVE_WAVES, ENEMY_INFO,
  pveScore, pvePar, rankFor, RANK_VALUE, formatTime, formatNum,
} from './waves.js';

const _a = new THREE.Vector3();
const _b = new THREE.Vector3();

export class PveMode extends Mode {
  static id = 'pve';
  constructor(game, modes) {
    super(game, modes);
    this.label = '迎撃戦'; this.skyMood = 'day'; this.musicScene = 'combat'; this.combo = true;
    this.totalWaves = PVE_WAVES;
    this.restTime = 8;
    this.diff = DIFFICULTIES.normal;
    this.startWave = 1;
    this.wave = 0; this.lives = 3; this.kills = 0; this.damage = 0; this.elapsed = 0;
    this.plan = null; this.waveTotal = 0; this.boss = null;
    this._livesHud = { n: 3, max: 3 };
    this._refreshT = 0; this._emptyT = 0; this._guideT = 0; this._lastProgress = 0; this._bossDone = false; this._guided = false;
  }

  // ------------------------------------------------------------------ overridables
  planFor(n) { return planWave(n, this.diff.id); }
  parScore() { return pvePar(this.diff.id); }
  onWaveCleared(n) {}

  allowsAutoRespawn() { return this.lives > 0; }
  spawnPointFor(c) {
    if (c !== this.game.player) return null;
    const pts = this.modes.points();
    return this.safestPoint([pts.player, pts.duel[0], pts.duel[1], pts.arena]) || pts.player.pos;
  }

  // ------------------------------------------------------------------ enter / setup
  enter(opts) {
    const g = this.game;
    const forced = opts.setup === true;
    const d = forced ? null : difficultyOf(opts.difficulty ?? g.params?.get?.('difficulty'));
    const w = Number(opts.wave ?? g.params?.get?.('wave') ?? 1) | 0;
    this.startWave = Math.max(1, Math.min(this.totalWaves, w || 1));
    if (typeof opts.restTime === 'number') this.restTime = opts.restTime;
    if (!d && (forced || (opts.setup !== false && !g.testMode))) { this.setState('setup'); this.showSetup(); return; }
    this.diff = d || DIFFICULTIES.normal;
    this.begin();
  }

  showSetup() {
    const m = this.modes;
    const lines = ['押し寄せる軍勢と巨像ガルムから村を守れ', `全${this.totalWaves}波 ・ 残機3 ・ 波の合間に体力回復`];
    const recs = DIFFICULTY_ORDER.map((id) => { const s = m.record(`${this.id}:${id}:score`); return s ? `${DIFFICULTIES[id].label} ${formatNum(s)}` : null; }).filter(Boolean);
    if (recs.length) lines.push(`最高記録  ${recs.join(' ・ ')}`);
    const buttons = DIFFICULTY_ORDER.map((id) => ({
      label: `${DIFFICULTIES[id].label} ・ ${DIFFICULTIES[id].name}`,
      action: () => m.start(this.id, Object.assign({}, this.opts, { difficulty: id, setup: false })),
    }));
    buttons.push({ label: 'モード選択に戻る', action: () => m.start('title') });
    this.showPanel({ title: this.label, subtitle: '難易度を選ぶ', lines, buttons });
  }

  begin() {
    this.lives = this._livesHud.n = this._livesHud.max = this.diff.lives;
    this.wave = this.startWave - 1;
    this.setState('intro');
    this.banner(this.label, `難易度 ${this.diff.label} ・ 村を守り抜け`, 2.6);
    this.objective('敵の襲来に備えよ');
    this.intensity(0.15);
    this.after(2.8, () => this.beginWave(this.startWave));
  }

  // ------------------------------------------------------------------ waves
  beginWave(n) {
    if (this.ended) return;
    this.wave = n;
    const plan = this.plan = this.planFor(n);
    this.boss = null; this._bossDone = false; this._emptyT = 0; this._guided = false;
    this.sky(plan.sky, 4);
    const hud = this.modes.hud;
    if (plan.boss) {
      const name = ENEMY_INFO[plan.boss]?.name || 'ボス';
      this.banner('最終波', `${name} 襲来`, 3.2);
      this.music('boss', { fade: 1.5 });
      this.objective(`${name} を倒せ`);
      hud.set({ title: '最終波', sub: '光る核を砕け', lives: this._livesHud, timer: null });
    } else {
      this.banner(`第${n}波`, describeWave(plan), 2.8);
      if (this.musicScene) this.music(this.musicScene, { fade: 1 });
      hud.set({ title: `第${n}波`, sub: '', lives: this._livesHud, timer: null });
    }
    this.sfx('wave_start', null, { volume: 0.9 });
    this.stinger('wave');
    this.haptic(0.4, 60);
    this.waveTotal = plan.entries.length;
    this.spawnWave(plan.entries, { delay: plan.boss ? 3 : 2, extra: { difficulty: this.diff.ai }, onSpawn: (a, rec) => this._onSpawned(a, rec) });
    this.setState('fight');
    this._lastProgress = 0;
    this._refreshT = 0;
  }

  _onSpawned(actor, rec) {
    if (!actor) return;
    if (this.plan?.boss && (ENEMY_INFO[rec.type]?.boss || actor.boss)) {
      this.boss = actor;
      if (!actor.boss && actor.type !== rec.type && typeof actor.maxHp === 'number') {
        // the boss type is not registered in this build: its stand-in at least gets a boss-sized health pool
        actor.maxHp = Math.max(actor.maxHp, 600 * this.diff.level); actor.hp = actor.maxHp;
      }
      this.modes.hud.setBoss(actor, actor.boss ? null : { name: ENEMY_INFO[rec.type]?.name });
      try { this.game.ui?.setBoss?.(actor.boss || null); } catch (e) { /* optional */ }
    }
  }

  waveCleared() {
    const n = this.wave, g = this.game, p = g.player;
    this.note('waveClear', { wave: n, difficulty: this.diff.id, mode: this.id });
    try { this.onWaveCleared(n); } catch (e) { g.reportError('pve.onWaveCleared', e); }
    if (this.ended) return;
    if (n >= this.totalWaves) { this.victory(); return; }
    this.setState('rest');
    if (p.alive) {
      p.heal(p.maxHp * 0.5); p.mana = p.maxMana;
      try { live(g.particles)?.burst?.('healAura', p.position, 1); } catch (e) { /* cosmetic */ }
      this.sfx('heal', null, { volume: 0.7 });
    }
    this.banner(`第${n}波 撃破`, `休息 ${Math.round(this.restTime)}秒 ・ 体力と魔力が回復`, 2.6);
    this.objective('休息中 ・ 次の波に備えよ');
    this.intensity(0.12);
    this.modes.hud.set({ title: `第${n}波 撃破`, sub: '次の波まで', timer: this.restTime });
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    if (this.ended || this.state === 'setup' || this.state === 'init') return;
    const hud = this.modes.hud;
    if (this.state !== 'intro') this.elapsed += dt;
    if (this.state === 'fight') {
      const alive = this.enemiesAlive('enemy');
      if (this.pendingSpawns === 0) {
        if (this.plan.boss && this.boss) { if (!this.boss.alive) this._bossDown(); }
        else if (alive === 0) { this._emptyT += dt; if (this._emptyT > 0.6) { this.waveCleared(); return; } }
        else this._emptyT = 0;
      }
      this._guide(dt, alive);
      this._refreshT -= dt;
      if (this._refreshT <= 0) { this._refreshT = 0.4; this._refresh(alive); }
    } else if (this.state === 'rest') {
      const left = this.restTime - this.stateTime;
      hud.data.timer = left;
      if (left <= 0) this.beginWave(this.wave + 1);
    }
  }

  /** Throttled HUD / objective / music threat update. */
  _refresh(alive) {
    const g = this.game, p = g.player, hud = this.modes.hud.data;
    const n = alive + this.pendingSpawns;
    const low = p.alive && p.hp / p.maxHp < 0.35 ? 0.15 : 0;
    if (this.plan.boss) {
      const b = this.boss, bd = b?.boss;
      const frac = b ? Math.max(0, (bd?.hp ?? b.hp) / Math.max(1, bd?.maxHp ?? b.maxHp ?? 1)) : 1;
      this.intensity(0.55 + 0.45 * (1 - frac) + low);
      if (!b && this.pendingSpawns === 0) { hud.sub = `残り敵 ${n}`; this.objective(`残り敵: ${n}`); }
    } else {
      hud.sub = `残り敵 ${n}`;
      this.objective(`残り敵: ${n}`);
      this.intensity(0.28 + 0.1 * (this.wave - 1) + 0.3 * Math.min(1, n / Math.max(1, this.waveTotal)) + low);
    }
  }

  /** Stragglers: remove enemies that left the world, and point out the last few when the fight stalls. */
  _guide(dt, alive) {
    if (alive === 0 || this.pendingSpawns > 0) return;
    this._guideT -= dt;
    if (this._guideT > 0) return;
    this._guideT = 5;
    const g = this.game, list = g.actors?.list;
    if (!Array.isArray(list)) return;
    const stalled = alive <= 3 && this.stateTime - this._lastProgress > 25;
    for (let i = list.length - 1; i >= 0; i--) {
      const a = list[i];
      if (!a || !a.alive || a.team !== 'enemy' || !a.position) continue;
      if (a.position.y < WORLD.killY + 8 || Math.abs(a.position.x) > 70 || Math.abs(a.position.z) > 70) { try { a.damage(1e6, 'fall', null); } catch (e) { /* ignore */ } continue; }
      if (stalled) {
        _a.copy(a.center || a.position); _b.copy(_a); _b.y += 28;
        try { g.vfx?.beam?.(_a, _b, { color: 0xff5040, width: 0.3, life: 1.8 }); } catch (e) { /* cosmetic */ }
      }
    }
    if (stalled && !this._guided) { this._guided = true; this.toast('残りの敵の位置を光の柱で示した', 3); }
  }

  // ------------------------------------------------------------------ hooks
  onKill(victim, killer) {
    const g = this.game;
    if (this.ended || victim === g.player || victim.team !== 'enemy') return;
    this.kills++;
    this._lastProgress = this.stateTime;
    if (this.state !== 'fight' || !this.plan) return;
    if (this.plan.boss) { if (victim === this.boss || (!this.boss && victim.boss)) this._bossDown(); return; }
    // decisive moment: the last enemy of the wave
    if (this.pendingSpawns === 0 && this.enemiesAlive('enemy', victim) === 0) { this.slowMo(1.0, 0.25); this.stinger('kill'); }
  }

  onDamage(target, amount, source) {
    const p = this.game.player;
    if (this.ended || target.team !== 'enemy' || !source || (source !== p && source.team !== p.team)) return;
    this.damage += amount;
    this._lastProgress = this.stateTime;
  }

  onPlayerDeath() {
    if (this.ended || this.state === 'setup' || this.state === 'init') return;
    this.lives = Math.max(0, this.lives - 1);
    this._livesHud.n = this.lives;
    if (this.lives > 0) this.banner('戦闘不能', `残機 ${this.lives} ・ まもなく復活`, 3);
    else this.defeat();
  }

  onRespawn() {
    const p = this.game.player;
    p.invulnerable = true;                         // brief spawn protection
    this.after(2.5, () => { p.invulnerable = false; });
    this.toast(`復活！ 残機 ${this.lives}`, 2.5);
  }

  onBoss(kind, e, actor) {
    if (kind === 'start' && actor && this.plan?.boss && !this.boss) this.boss = actor;
    if (kind === 'end' && this.state === 'fight' && this.plan?.boss && actor && actor === this.boss && !actor.alive) this._bossDown();
  }

  // ------------------------------------------------------------------ endings
  _bossDown() {
    if (this._bossDone || this.ended) return;
    this._bossDone = true;
    this.slowMo(1.4, 0.25);
    this.note('waveClear', { wave: this.wave, difficulty: this.diff.id, mode: this.id, boss: this.plan.boss });
    try { this.onWaveCleared(this.wave); } catch (e) { this.game.reportError('pve.onWaveCleared', e); }
    if (!this.ended) this.victory();
  }

  victory() {
    if (this.ended) return;
    const g = this.game;
    this.finish(this._result('victory'));
    this.banner('勝利', '村は守られた', 3.6);
    this.stinger('victory'); this.sfx('victory', null, { volume: 0.9 });
    this.sky('dusk', 5); this.intensity(0.1); this.music('explore', { fade: 3 });
    this.objective('');
    this.modes.hud.reset();
    // the magic binding the remaining enemies fades
    this.after(0.7, () => {
      const list = g.actors?.list;
      if (!Array.isArray(list)) return;
      for (const a of list.slice()) if (a && a.alive && a.team === 'enemy') { try { a.damage(1e6, 'magic', null); } catch (e) { /* ignore */ } }
    });
    this.after(3.4, () => this.showResultPanel());
  }

  defeat() {
    if (this.ended) return;
    this.finish(this._result('defeat'));
    this.banner('敗北', '村は陥落した…', 3.2);
    this.stinger('defeat'); this.sfx('defeat', null, { volume: 0.9 });
    this.sky('night', 4); this.intensity(0);
    this.objective('');
    this.modes.hud.setBoss(null);
    this.after(3, () => this.showResultPanel());
  }

  _result(outcome) {
    const victory = outcome === 'victory', m = this.modes;
    const s = pveScore({ damage: this.damage, kills: this.kills, lives: this.lives, time: this.elapsed, victory, difficulty: this.diff.id });
    const ratio = Math.min(1, s.base / Math.max(1, this.parScore()));
    const rank = rankFor(ratio, victory);
    const key = `${this.id}:${this.diff.id}`;
    const newRecord = m.setRecord(`${key}:score`, s.total) && s.total > 0;
    m.setRecord(`${key}:rank`, RANK_VALUE[rank]);
    m.setRecord(`${key}:wave`, victory ? this.totalWaves : Math.max(0, this.wave - 1));
    return {
      outcome, mode: this.id, difficulty: this.diff.id, wave: this.wave, waves: this.totalWaves, kills: this.kills,
      damage: Math.round(this.damage), lives: this.lives, time: this.elapsed, score: s.total, breakdown: s, rank, ratio, newRecord,
    };
  }

  showResultPanel() {
    const r = this.result, s = r.breakdown, m = this.modes;
    const victory = r.outcome === 'victory';
    const lines = [
      victory ? `全${r.waves}波 突破` : `第${r.wave}波で力尽きた`,
      `与ダメージ ${formatNum(s.damagePts)}  ・  撃破 ${r.kills} × 100 = ${formatNum(s.killPts)}`,
      `残機 ${r.lives} × 500 = ${formatNum(s.lifePts)}  ・  時間 ${formatTime(r.time)}  +${formatNum(s.timePts)}`,
      `難易度補正 ×${s.mult}`,
      `スコア ${formatNum(r.score)}${r.newRecord ? '  ★新記録' : ''}`,
      `ランク ${r.rank}`,
    ];
    this.showPanel({
      title: victory ? '勝利' : '敗北', subtitle: `${this.label} ・ 難易度 ${this.diff.label}`, lines,
      buttons: [
        { label: 'もう一度', action: () => m.restart({ difficulty: this.diff.id, setup: false }) },
        { label: '難易度を変える', action: () => m.start(this.id, Object.assign({}, this.opts, { difficulty: undefined, setup: true })) },
        { label: 'モード選択に戻る', action: () => m.start('title') },
      ],
    });
  }
}
