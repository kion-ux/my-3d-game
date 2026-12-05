// PvE-based challenges (subclasses of PveMode):
//  - 無限迎撃 'ch_endless': endless waves (waves.planEndlessWave: budget grows, elites ramp), 3 lives, 6 s rests.
//    Score = wave reached (cleared waves). Medals 銅 5 / 銀 10 / 金 15 / 極 25.
//  - 巨像討伐 / 天蛇討伐 'ch_boss' {boss: 'colossus'|'serpent'}: a single boss wave, time attack (lower is better).
//    The boss type must be registered (game.actors.types); the hub hides missing ones and this mode falls back to the hub.
import { PveMode } from '../PveMode.js';
import { planEndlessWave, ENEMY_INFO, formatTime, formatNum, DIFFICULTIES } from '../waves.js';
import { reportChallenge, challengeButtons, medalLabel, thresholdLine } from './common.js';

export const ENDLESS_THRESHOLDS = [5, 10, 15, 25];
export const BOSS_THRESHOLDS = {
  colossus: [420, 240, 150, 90],
  serpent: [420, 240, 150, 90],
};

function resultLines(rep, thresholds, higher) {
  return [
    rep.medal >= 0 ? `獲得メダル  ${medalLabel(rep.medal)}${rep.newRecord ? '  ★新記録' : ''}` : 'メダルなし',
    thresholdLine(thresholds, higher),
  ];
}

// ====================================================================================================== endless
export class EndlessChallenge extends PveMode {
  static id = 'ch_endless';
  constructor(game, modes) {
    super(game, modes);
    this.label = '無限迎撃';
    this.totalWaves = 9999;
    this.restTime = 6;
  }

  enter(opts) { super.enter(Object.assign({ difficulty: 'normal' }, opts, { setup: false })); }

  planFor(n) { return planEndlessWave(n, this.diff.id); }
  parScore() { return 1; }
  onWaveCleared(n) {
    if (ENDLESS_THRESHOLDS.includes(n)) { const i = ENDLESS_THRESHOLDS.indexOf(n); this.toast(`第${n}波突破 ・ ${medalLabel(i)}メダル到達！`, 3); this.stinger('rankup'); }
  }

  begin() {
    super.begin();
    this.banner(this.label, '果てしない波を迎え撃て ・ 到達した波が記録', 2.6);
  }

  _result(outcome) {
    const cleared = Math.max(0, this.wave - 1);
    const rep = reportChallenge(this, { key: 'endless', value: cleared, thresholds: ENDLESS_THRESHOLDS, higher: true, cleared: true });
    this._rep = rep;
    return { outcome, mode: this.id, wave: this.wave, waves: cleared, kills: this.kills, damage: Math.round(this.damage), time: this.elapsed, score: cleared, medal: rep.medal, newRecord: rep.newRecord };
  }

  defeat() {
    if (this.ended) return;
    super.defeat();
    this.banner('力尽きた', `第${Math.max(0, this.wave - 1)}波まで突破`, 3.2);
  }

  showResultPanel() {
    const r = this.result;
    this.showPanel({
      title: this.label, subtitle: `突破 ${r.waves} 波`,
      lines: [`到達 第${r.wave}波 ・ 撃破 ${r.kills} ・ 与ダメージ ${formatNum(r.damage)}`, `時間 ${formatTime(r.time)}`, ...resultLines(this._rep, ENDLESS_THRESHOLDS, true)],
      buttons: challengeButtons(this),
    });
  }
}

// ====================================================================================================== boss time attack
export class BossChallenge extends PveMode {
  static id = 'ch_boss';
  constructor(game, modes) {
    super(game, modes);
    this.totalWaves = 1;
    this.restTime = 0;
    this.bossType = 'colossus';
  }

  enter(opts) {
    this.bossType = opts.boss === 'serpent' ? 'serpent' : 'colossus';
    this.label = this.bossType === 'serpent' ? '天蛇討伐' : '巨像討伐';
    const types = this.game.actors?.types;
    if (!(types && types.has?.(this.bossType))) {
      this.toast(`${this.label}は準備中です`, 2.5);
      this.after(0, () => this.modes.start('challenge'));
      return;
    }
    super.enter(Object.assign({ difficulty: 'normal' }, opts, { setup: false, wave: 1 }));
  }

  planFor() {
    return { index: 1, boss: this.bossType, sky: this.bossType === 'serpent' ? 'storm' : 'ember', entries: [{ type: this.bossType, elite: null, level: this.diff.level, boss: true }] };
  }
  parScore() { return 1; }

  begin() {
    super.begin();
    this.banner(this.label, `${ENEMY_INFO[this.bossType]?.name || 'ボス'} を最速で討て`, 2.6);
  }

  _result(outcome) {
    const victory = outcome === 'victory';
    const th = BOSS_THRESHOLDS[this.bossType];
    const rep = reportChallenge(this, { key: this.bossType, value: this.elapsed, thresholds: th, higher: false, cleared: victory });
    this._rep = rep;
    return { outcome, mode: this.id, boss: this.bossType, time: this.elapsed, score: victory ? this.elapsed : null, kills: this.kills, damage: Math.round(this.damage), lives: this.lives, medal: rep.medal, newRecord: rep.newRecord };
  }

  showResultPanel() {
    const r = this.result, victory = r.outcome === 'victory';
    const best = this.modes.record(`challenge:${this.bossType}:time`);
    this.showPanel({
      title: victory ? '討伐成功' : '討伐失敗', subtitle: this.label,
      lines: [
        victory ? `討伐タイム ${formatTime(r.time)}` : `${formatTime(r.time)} で力尽きた`,
        `残機 ${r.lives} ・ 与ダメージ ${formatNum(r.damage)}`,
        best ? `自己ベスト ${formatTime(best)}` : '',
        ...resultLines(this._rep, BOSS_THRESHOLDS[this.bossType], false),
      ].filter(Boolean),
      buttons: challengeButtons(this),
    });
  }
}

export { DIFFICULTIES };
