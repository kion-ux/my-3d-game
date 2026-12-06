// Online 対戦: free-for-all, first to 5 kills or 6 minutes. Network specifics live in game.net; this mode only runs the
// local flow (spawn / respawn points, kill banners, scoreboard HUD, end condition, result panel) and never pauses.
//
// What it reads from game.net (all optional, null-safe): state, isHost | state === 'hosting', id | localId | peerId,
// players [{id, name, isHost, isLocal?, kills, deaths}], remotes, matchTime, startMatch?.({killsToWin, timeLimit}).
// How net can drive it: `game.modes.start('online', { fromNet: true })` on every peer when the host starts, and
// `game.modes.current.endMatch?.({ players, reason })` (or the event 'net:matchEnd' with the same payload) when the host
// ends the match. Without those calls every peer applies the same end rule to the replicated scoreboard itself.
import { Mode, live } from './Mode.js';
import { formatTime } from './waves.js';

export class OnlineMode extends Mode {
  static id = 'online';
  constructor(game, modes) {
    super(game, modes);
    this.label = 'オンライン対戦'; this.skyMood = 'day'; this.musicScene = 'combat';
    this.killsToWin = 5;
    this.timeLimit = 360;
    this.matchTime = 0;
    this.tally = new Map();          // id -> { id, name, kills, deaths } local fallback scoreboard
    this._boardT = 0; this._endT = 0;
  }

  net() { return live(this.game.net); }
  isHost() { const n = this.net(); return !n || n.isHost === true || n.state === 'hosting' || n.state === 'offline' || n.state === undefined; }
  myId() { const n = this.net(); return (n && (n.id || n.localId || n.peerId)) || 'local'; }
  idOf(c) { return c === this.game.player ? this.myId() : (c && (c.id ?? c.name)) ?? '?'; }

  playerSpawn() {
    const pts = this.modes.points().online, n = this.net();
    let slot = 0;
    if (n && Array.isArray(n.players)) slot = Math.max(0, n.players.findIndex((p) => p && (p.isLocal || p.id === this.myId())));
    return pts[slot % pts.length];
  }
  spawnPointFor(c) { return c === this.game.player ? this.safestPoint(this.modes.points().online) : null; }
  onPlayerDeath() {}                                    // onKill() shows the death banner with the killer
  allowsAutoRespawn() { return true; }

  enter(opts) {
    const n = this.net();
    if (typeof opts.killsToWin === 'number') this.killsToWin = opts.killsToWin;
    if (typeof opts.timeLimit === 'number') this.timeLimit = opts.timeLimit;
    if (n && this.isHost() && !opts.fromNet && typeof n.startMatch === 'function') {
      try { n.startMatch({ killsToWin: this.killsToWin, timeLimit: this.timeLimit }); } catch (e) { this.game.reportError('online.startMatch', e); }
    }
    this.listen('net:matchEnd', (e) => this.endMatch(e));
    this.banner(this.label, `${this.killsToWin}撃破 先取 ・ 制限 ${Math.round(this.timeLimit / 60)}分`, 2.4);
    this.objective(`${this.killsToWin}撃破 先取`);
    this.intensity(0.3);
    if (!n || n.state === 'offline') this.after(2.6, () => this.toast('オフラインです ・ ルームを作るか参加すると対戦できます', 4));
    this.setState('intro');
    this.game.player.invulnerable = true;
    this.after(1.2, () => this.countdown(3, { onDone: () => { this.game.player.invulnerable = false; this.setState('fight'); } }));
  }

  /** Sorted scoreboard [{id, name, kills, deaths, me}] from net.players, or from the local tally. */
  scoreboard() {
    const n = this.net(), me = this.myId(), out = [];
    const players = n && Array.isArray(n.players) ? n.players : null;
    if (players && players.length && players.every((p) => p && typeof p.kills === 'number')) {
      for (const p of players) out.push({ id: p.id, name: p.name || String(p.id), kills: p.kills, deaths: p.deaths || 0, me: !!p.isLocal || p.id === me });
    } else {
      if (!this.tally.has(me)) this.tally.set(me, { id: me, name: this.game.settings?.playerName || 'あなた', kills: 0, deaths: 0 });
      const remotes = n && Array.isArray(n.remotes) ? n.remotes : [];
      for (const r of remotes) { const id = this.idOf(r); if (!this.tally.has(id)) this.tally.set(id, { id, name: r.name || String(id), kills: 0, deaths: 0 }); }
      for (const t of this.tally.values()) out.push({ id: t.id, name: t.name, kills: t.kills, deaths: t.deaths, me: t.id === me });
    }
    out.sort((a, b) => b.kills - a.kills || a.deaths - b.deaths);
    return out;
  }

  _bump(c, field) {
    if (!c || c.kind === 'actor') return;
    const id = this.idOf(c);
    let t = this.tally.get(id);
    if (!t) { t = { id, name: c === this.game.player ? (this.game.settings?.playerName || 'あなた') : (c.name || String(id)), kills: 0, deaths: 0 }; this.tally.set(id, t); }
    t[field]++;
  }

  onKill(victim, killer) {
    if (this.ended || !victim || victim.kind === 'actor') return;
    const p = this.game.player;
    if (killer && killer !== victim) this._bump(killer, 'kills');
    this._bump(victim, 'deaths');
    if (killer === p && victim !== p) {
      const mine = this.scoreboard().find((s) => s.me);
      this.banner(`${victim.name || '相手'} を撃破！`, `${mine ? mine.kills : '?'} / ${this.killsToWin}`, 2.2);
      this.stinger('kill');
    } else if (victim === p) this.banner('やられた…', killer && killer !== p ? `${killer.name || '相手'} に倒された ・ まもなく復活` : 'まもなく復活', 2.6);
    else this.toast(`${killer?.name || '？'} が ${victim.name || '？'} を撃破`, 2.5);
    this._boardT = 0;
  }

  onRespawn() {
    const p = this.game.player;
    p.invulnerable = true;
    this.after(2, () => { p.invulnerable = false; });
  }

  update(dt) {
    if (this.ended) return;
    const n = this.net();
    if (this.state === 'fight') this.matchTime = n && typeof n.matchTime === 'number' ? n.matchTime : this.matchTime + dt;
    const hud = this.modes.hud.data;
    hud.timer = Math.max(0, this.timeLimit - this.matchTime);
    this._boardT -= dt;
    if (this._boardT > 0) return;
    this._boardT = 0.5;
    const board = this.scoreboard(), top = board[0], mine = board.find((s) => s.me);
    hud.title = `撃破 ${mine ? mine.kills : 0} / ${this.killsToWin}`;
    hud.sub = board.length > 1 ? board.slice(0, 4).map((s) => `${s.name} ${s.kills}`).join(' ・ ') : '対戦相手を待っています…';
    this.intensity(0.3 + 0.6 * Math.min(1, (top ? top.kills : 0) / this.killsToWin));
    if (this.state !== 'fight') return;
    const over = (top && top.kills >= this.killsToWin) || this.matchTime >= this.timeLimit;
    if (!over) { this._endT = 0; return; }
    // the host ends at once; guests give the host's official result a moment to arrive first
    this._endT += 0.5;
    if (this.isHost() || this._endT > 2) this.endMatch({ players: board, reason: this.matchTime >= this.timeLimit ? 'time' : 'kills' });
  }

  /** End the match and show the ranking. results.players = [{id, name, kills, deaths}] (optional). */
  endMatch(results) {
    if (this.ended) return;
    const me = this.myId();
    let board = Array.isArray(results?.players) && results.players.length ? results.players.map((p) => ({ id: p.id, name: p.name || String(p.id), kills: p.kills || 0, deaths: p.deaths || 0, me: !!p.me || !!p.isLocal || p.id === me })) : this.scoreboard();
    board = board.slice().sort((a, b) => b.kills - a.kills || a.deaths - b.deaths);
    const place = Math.max(0, board.findIndex((s) => s.me)) + 1;
    const winner = board[0];
    this.finish({ outcome: place === 1 ? 'victory' : 'defeat', mode: this.id, place, board, time: this.matchTime, reason: results?.reason || 'end' });
    this.banner('試合終了', winner ? `${winner.name} の勝利` : '', 3);
    this.stinger(place === 1 ? 'victory' : 'defeat'); this.sfx(place === 1 ? 'victory' : 'defeat', null, { volume: 0.9 });
    this.objective('');
    this.modes.hud.reset();
    this.after(3, () => {
      const m = this.modes, host = this.isHost();
      const lines = board.slice(0, 4).map((s, i) => `${i + 1}位  ${s.name}${s.me ? '（あなた）' : ''}  ・  ${s.kills} 撃破 / ${s.deaths} 被撃破`);
      lines.push(`試合時間 ${formatTime(this.matchTime)}`);
      if (!host) lines.push('次の試合はホストが開始します');
      const buttons = [];
      if (host) buttons.push({ label: 'もう一度', action: () => m.start('online') });
      buttons.push({ label: 'モード選択に戻る', action: () => m.start('title') });
      this.showPanel({ title: place === 1 ? '勝利' : `${place}位`, subtitle: this.label, lines, buttons });
    });
  }
}
