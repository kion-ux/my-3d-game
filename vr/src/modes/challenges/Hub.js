// 試練 hub (mode id 'challenge'): the challenge list over the calm title village.
//   modes.start('challenge')                      → list panel (medals, records; boss challenges only when their type exists)
//   modes.start('challenge', { id, ...opts })     → forwards to the challenge's own mode on the next tick
//   modes.start('challenge', { list: 'forbidden' }) → the 禁術縛り puzzle list
import { Mode } from '../Mode.js';
import { CHALLENGES, challengeAvailable, bestMedal, medalLabel } from './common.js';
import { PUZZLES } from './Forbidden.js';

export class ChallengeHub extends Mode {
  static id = 'challenge';
  constructor(game, modes) {
    super(game, modes);
    this.label = '試練'; this.skyMood = 'dusk'; this.musicScene = 'title';
    this.freshWorld = true;
  }

  playerSpawn() { return this.modes.points().title; }
  spawnPointFor() { return this.modes.points().title.pos; }

  enter(opts) {
    const p = this.game.player;
    p.infiniteMana = true; p.invulnerable = true;
    // URL: ?mode=challenge&challenge=<id>[&puzzle=<id>] (used once, at boot)
    if (!opts.id && !opts.list && !ChallengeHub.urlUsed) {
      ChallengeHub.urlUsed = true;
      const q = this.game.params;
      if (q?.get?.('challenge')) { opts = Object.assign({}, opts, { id: q.get('challenge') }); if (q.get('puzzle')) opts.puzzle = q.get('puzzle'); if (q.get('boss')) opts.boss = q.get('boss'); }
    }
    const c = opts.id && CHALLENGES.find((x) => x.id === opts.id);
    if (c) {
      if (!challengeAvailable(this.game, c)) { this.toast(`「${c.name}」は準備中です`, 2.5); this.showList(); return; }
      const fwd = Object.assign({}, c.opts || {}, opts);
      delete fwd.id;
      this.after(0, () => this.modes.start(c.mode, fwd));
      return;
    }
    if (opts.list === 'forbidden') this.showForbidden(); else this.showList();
  }

  /** Main challenge list (availability re-checked every time it opens). */
  showList() {
    const g = this.game, m = this.modes;
    const avail = CHALLENGES.filter((c) => challengeAvailable(g, c));
    const lines = avail.map((c) => `${c.glyph} ${c.name}：${c.desc}`);
    const buttons = avail.map((c) => {
      const med = c.id === 'forbidden' ? this._forbiddenMedals() : medalLabel(bestMedal(m, c.id));
      return {
        label: `${c.name}  〔${med}〕`,
        action: () => (c.id === 'forbidden' ? m.start('challenge', { list: 'forbidden' }) : m.start(c.mode, Object.assign({}, c.opts || {}))),
      };
    });
    buttons.push({ label: '修練場（チュートリアル）', action: () => m.start('tutorial') });
    buttons.push({ label: 'モード選択に戻る', action: () => m.start('title') });
    this.showPanel({ title: '試練', subtitle: '銅・銀・金・極のメダルを集めよ', lines, buttons });
  }

  showForbidden() {
    const m = this.modes;
    const lines = PUZZLES.map((pz, i) => `${i + 1}. ${pz.name}：${pz.goal}`);
    const buttons = PUZZLES.map((pz, i) => ({
      label: `${i + 1}. ${pz.name}  〔${medalLabel(bestMedal(m, `forbidden:${pz.id}`))}〕`,
      action: () => m.start('ch_forbidden', { puzzle: pz.id }),
    }));
    buttons.push({ label: '試練一覧に戻る', action: () => m.start('challenge') });
    this.showPanel({ title: '禁術縛り', subtitle: '決められた魔法だけで解け', lines, buttons });
  }

  _forbiddenMedals() {
    let n = 0;
    for (const pz of PUZZLES) if (bestMedal(this.modes, `forbidden:${pz.id}`) >= 0) n++;
    return `${n}/${PUZZLES.length}`;
  }
}
