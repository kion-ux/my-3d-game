// Duel 決闘: best of 3 against an AI rival mage from the 8-mage ladder (modes.rivals).
// Flow: [setup panel: rival] → (round intro → 3-2-1 → fight → round end)* → match end → result panel.
// Round reset: actors / projectiles / effects cleared, the arena is rebuilt (worldgen.rebuildNear(arena, 30), falling back
// to a full world reset), both mages return to their marks with full hp / mana.
// The rival gets `actor.passive = true` (and setPassive?.(true)) during countdowns and after the bell; the player is
// invulnerable during those windows, so a rival AI that ignores the flag still cannot score outside a round.
import * as THREE from 'three';
import { Mode, live } from './Mode.js';
import { formatTime, formatNum } from './waves.js';

const _v = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0);
const clampI = (v, lo, hi) => Math.max(lo, Math.min(hi, v | 0));

export class DuelMode extends Mode {
  static id = 'duel';
  constructor(game, modes) {
    super(game, modes);
    this.label = '決闘'; this.skyMood = 'dusk'; this.musicScene = 'duel';
    this.winsNeeded = 2;
    this.roundTime = 99;
    this.wins = { player: 0, rival: 0 };
    this.round = 0; this.roundLeft = 0;
    this.rival = null; this.rivalDef = null; this.rivalIndex = 0;
    this._score = { left: { name: 'あなた', wins: 0, max: 2 }, right: { name: '', wins: 0, max: 2 } };
    this._musicT = 0;
  }

  playerSpawn() { return this.modes.points().duel[0]; }
  onPlayerDeath() {}                                    // roundOver() shows the round banner
  allowsAutoRespawn() { return false; }                 // the mode respawns the player at the next round
  spawnPointFor(c) { const d = this.modes.points().duel; return c === this.game.player ? d[0].pos : d[1].pos; }

  // ------------------------------------------------------------------ enter / setup
  enter(opts) {
    const g = this.game, m = this.modes, list = m.rivals, n = list.length;
    const beaten = clampI(m.record('duel:ladder') || 0, 0, n);
    if (typeof opts.roundTime === 'number') this.roundTime = opts.roundTime;
    let idx = -1;
    const want = opts.setup === true ? null : (opts.rivalId ?? g.params?.get?.('rival'));
    if (want !== undefined && want !== null && want !== '') {
      idx = list.findIndex((r) => String(r.id) === String(want));
      if (idx < 0 && Number.isInteger(+want)) idx = clampI(+want, 0, n - 1);
    }
    if (typeof opts.rival === 'number' && opts.setup !== true) idx = clampI(opts.rival, 0, n - 1);
    if (idx < 0) {
      idx = Math.min(beaten, n - 1);                    // next unbeaten rival
      if (opts.setup === true || (opts.setup !== false && !g.testMode)) {
        this.rivalIndex = typeof opts.browse === 'number' ? clampI(opts.browse, 0, n - 1) : idx;
        this.setState('setup');
        this.showSetup(beaten);
        return;
      }
    }
    this.rivalIndex = idx;
    this.rivalDef = list[idx];
    this.begin();
  }

  showSetup(beaten) {
    const m = this.modes, list = m.rivals, n = list.length, i = this.rivalIndex, r = list[i];
    const browse = (j) => () => { this.rivalIndex = (j + n) % n; this.showSetup(beaten); };
    this.showPanel({
      title: this.label, subtitle: '対戦相手を選ぶ',
      lines: [
        `第${i + 1}席  ${r.title ? `${r.title} ` : ''}${r.name}${i < beaten ? '  ✓ 撃破済み' : ''}`,
        `勝ち抜き ${beaten} / ${n}`,
        '三本勝負 ・ 二本先取 ・ 一本ごとに闘技場は元に戻る',
      ],
      buttons: [
        { label: `${r.name} に挑む`, action: () => m.start(this.id, Object.assign({}, this.opts, { rival: i, setup: false })) },
        { label: '次の相手 ▶', action: browse(i + 1) },
        { label: '◀ 前の相手', action: browse(i - 1) },
        { label: 'モード選択に戻る', action: () => m.start('title') },
      ],
    });
  }

  begin() {
    this.wins.player = this.wins.rival = 0;
    this.round = 0;
    this._score.right.name = this.rivalDef.name;
    this._score.left.max = this._score.right.max = this.winsNeeded;
    this.startRound();
  }

  // ------------------------------------------------------------------ rounds
  startRound() {
    if (this.ended) return;
    const g = this.game, m = this.modes, p = g.player, d = this.rivalDef;
    this.round++;
    const first = this.round === 1;
    const safe = (fn) => { try { fn(); } catch (e) { g.reportError('duel.reset', e); } };
    safe(() => g.telekinesis?.releaseAll?.());
    safe(() => g.actors?.clear?.());
    safe(() => g.projectiles?.clear?.());
    safe(() => g.worldFX?.clear?.());
    safe(() => g.vfx?.clear?.());
    safe(() => g.fire?.clear?.());
    this.rival = null;
    m.hud.setBoss(null);
    if (!first) {
      const wg = live(g.worldgen);
      if (wg && typeof wg.rebuildNear === 'function') safe(() => wg.rebuildNear(m.points().arena, 30));
      else m.resetWorld();
    }
    const pts = m.points(), a = pts.duel[0], b = pts.duel[1];
    p.invulnerable = true;
    if (!first) m.teleportPlayer(a.pos, a.yaw, true);
    this.blockCasting(true);
    const final = this.wins.player === this.winsNeeded - 1 && this.wins.rival === this.winsNeeded - 1;
    this.sky(final ? 'ember' : 'dusk', 3);
    this.banner(`第${this.round}回戦`, first ? `${d.title ? `${d.title} ` : ''}${d.name}` : `あなた ${this.wins.player} - ${this.wins.rival} ${d.name}`, 2);
    this.objective(`${d.name} を倒せ ・ ${this.winsNeeded}本先取`);
    this.intensity(0.25 + 0.15 * (this.round - 1));
    this.roundLeft = this.roundTime;
    this._score.left.wins = this.wins.player; this._score.right.wins = this.wins.rival;
    m.hud.set({ title: final ? '決着の一本' : `第${this.round}回戦`, sub: '', score: this._score, timer: this.roundLeft });
    this.setState('intro');
    _v.copy(b.pos); _v.y += 0.08;
    try { g.vfx?.runeCircle?.(_v, UP, 1.6, 2.2, d.color || 0xff5a6a); } catch (e) { /* cosmetic */ }
    this.sfx('summon', b.pos, { volume: 0.5 });
    // Build the rival (avatar creation is one long frame) inside this already-heavy reset frame, passive and
    // invulnerable, instead of 1.4 s later right in front of the player as the 3-2-1 countdown appears.
    this._spawnRival();
    this.after(1.4, () => {
      if (this.rival) { safe(() => g.telekinesis?.releaseAll?.()); safe(() => this.rival?.taunt?.('start')); this.countdown(3, { onDone: () => this._fight() }); return; }
      // the rival type is not available in this build: leave gracefully
      this.blockCasting(false);
      this.toast('対戦相手を呼び出せません（準備中）', 3);
      this.finish({ outcome: 'quit', mode: this.id, reason: 'no-rival' });
      this.after(2.5, () => this.modes.start('title'));
    });
  }

  _spawnRival() {
    const b = this.modes.points().duel[1], d = this.rivalDef;
    // closeUp: the duel is fought face to face; the rival's close-up face textures load now, not when the camera arrives
    const r = this.rival = this.spawnActor('rival', b.pos, { team: 'rival', yaw: b.yaw, rivalId: d.id, difficulty: d.difficulty ?? 0.5, level: 1, name: d.name, closeUp: true });
    if (!r) return;
    this._hold(true);
    this.modes.hud.setBoss(r, { name: d.name, color: d.color || null });
  }

  /** Ask the rival AI to stand down / resume (optional actor API). */
  _hold(b) {
    const r = this.rival;
    if (!r) return;
    r.passive = b;
    // a passive (non-reacting) rival must not take damage either: no round can be won before 'はじめ'
    if (r.alive !== false) r.invulnerable = b;
    try { r.setPassive?.(b); } catch (e) { /* optional */ }
  }

  _fight() {
    const g = this.game;
    if (this.ended || !this.rival) return;
    g.player.invulnerable = false;
    this._hold(false);
    this.setState('fight');
  }

  roundOver(winner, timeout = false) {
    if (this.state !== 'fight' || this.ended) return;
    this.setState('roundEnd');
    const d = this.rivalDef;
    this.wins[winner]++;
    const matchOver = this.wins[winner] >= this.winsNeeded;
    this.game.player.invulnerable = true;
    this._hold(true);
    this._score.left.wins = this.wins.player; this._score.right.wins = this.wins.rival;
    const line = `あなた ${this.wins.player} - ${this.wins.rival} ${d.name}`;
    if (winner === 'player') {
      this.slowMo(matchOver ? 1.3 : 0.7, 0.25);          // the duel-winning hit is the decisive moment
      this.banner(timeout ? '判定勝ち' : '一本！', line, 2.4);
      this.stinger('kill');
      this.haptic(0.7, 120);
    } else this.banner(timeout ? '判定負け' : '一本取られた…', line, 2.4);
    this.modes.hud.data.title = winner === 'player' ? '一本！' : '一本取られた';
    if (matchOver) this.after(2.3, () => this.endMatch(winner));
    else this.after(3, () => this.startRound());
  }

  update(dt) {
    if (this.ended || this.state !== 'fight') return;
    const g = this.game, p = g.player, r = this.rival;
    this.roundLeft -= dt;
    this.modes.hud.data.timer = this.roundLeft;
    if (!r || !r.alive) { this.roundOver('player'); return; }      // also covers actors that emit no 'kill' event
    if (!p.alive) { this.roundOver('rival'); return; }
    if (this.roundLeft <= 0) {
      const pf = p.hp / p.maxHp, rf = r.hp / Math.max(1, r.maxHp);
      this.roundOver(pf > rf ? 'player' : 'rival', true);
      return;
    }
    this._musicT -= dt;
    if (this._musicT <= 0) {
      this._musicT = 0.5;
      const low = 1 - Math.min(p.hp / p.maxHp, r.hp / Math.max(1, r.maxHp));
      this.intensity(0.3 + 0.15 * (this.round - 1) + 0.4 * low);
    }
  }

  onKill(victim) {
    if (this.state !== 'fight') return;
    if (victim === this.rival) this.roundOver('player');
    else if (victim === this.game.player) this.roundOver('rival');
  }

  // ------------------------------------------------------------------ match end
  endMatch(winner) {
    if (this.ended) return;
    const m = this.modes, d = this.rivalDef, idx = this.rivalIndex, won = winner === 'player';
    const streak = m._memo.duelStreakNow = won ? (m._memo.duelStreakNow || 0) + 1 : 0;
    let ladderUp = false;
    if (won) { ladderUp = m.setRecord('duel:ladder', idx + 1); m.setRecord('duel:streak', streak); }
    this.finish({
      outcome: won ? 'victory' : 'defeat', mode: this.id, rival: d.id, rivalIndex: idx, rounds: [this.wins.player, this.wins.rival],
      time: this.time, damageDealt: Math.round(this.stats.damageDealt), damageTaken: Math.round(this.stats.damageTaken), streak, ladderUp,
    });
    this.note(won ? 'duelWin' : 'duelLoss', { rival: d.id, index: idx, rounds: this.result.rounds });
    this.banner(won ? '勝利' : '敗北', won ? `${d.name} を下した` : `${d.name} に敗れた`, 3.2);
    this.stinger(won ? 'victory' : 'defeat'); this.sfx(won ? 'victory' : 'defeat', null, { volume: 0.9 });
    this.intensity(0.1);
    this.objective('');
    m.hud.reset();
    this.after(3, () => this.showResultPanel());
  }

  showResultPanel() {
    const m = this.modes, r = this.result, d = this.rivalDef, idx = this.rivalIndex, list = m.rivals;
    const won = r.outcome === 'victory', next = won && idx + 1 < list.length ? list[idx + 1] : null;
    const lines = [
      `第${idx + 1}席  ${d.title ? `${d.title} ` : ''}${d.name}`,
      `${r.rounds[0]} - ${r.rounds[1]}`,
      `与ダメージ ${formatNum(r.damageDealt)}  ・  被ダメージ ${formatNum(r.damageTaken)}  ・  時間 ${formatTime(r.time)}`,
    ];
    if (next) lines.push(`次の相手  第${idx + 2}席 ${next.name}`);
    else if (won) lines.push('全ての魔導士を下した！');
    if (won && r.streak > 1) lines.push(`${r.streak}連勝中`);
    const buttons = [];
    if (next) buttons.push({ label: `${next.name} に挑む`, action: () => m.start(this.id, { rival: idx + 1, setup: false }) });
    buttons.push({ label: won ? 'もう一度' : '再戦', action: () => m.start(this.id, { rival: idx, setup: false }) });
    buttons.push({ label: '相手を選ぶ', action: () => m.start(this.id, { setup: true, browse: idx }) });
    buttons.push({ label: 'モード選択に戻る', action: () => m.start('title') });
    this.showPanel({ title: won ? '勝利' : '敗北', subtitle: `${this.label} ・ 三本勝負`, lines, buttons });
  }
}
