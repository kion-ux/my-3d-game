// 禁術縛り (mode 'ch_forbidden' {puzzle}): six preset-loadout physics puzzles. The loadout is locked (other equips are
// reverted), telekinesis (grip) stays available. Clear before the limit; the medal comes from the clear time
// (極 ≤ 25 % of the limit, 金 ≤ 45 %, 銀 ≤ 70 %, 銅 = cleared). Arsenal entries are used when registered
// (game.spells.defs.has), core spells otherwise.
import * as THREE from 'three';
import { TimedChallenge, pickSpell, spellName, challengeButtons } from './common.js';
import { formatTime } from '../waves.js';

const _v = new THREE.Vector3();
const _q = new THREE.Quaternion();
const UP = new THREE.Vector3(0, 1, 0);

const kills = (m, n) => ({ hud: () => `撃破 ${Math.min(n, m.kills)}/${n}`, done: () => m.kills >= n });

/** Puzzle table: loadout(game) → {left, right}; setup(mode); state(mode) → {hud(), done()}. */
export const PUZZLES = [
  {
    id: 'kaze', name: '風と念', goal: '突風と念動力だけで石兵3体を倒せ', limit: 150,
    hint: '突風で吹き飛ばし、念動で掴んだ樽や木箱を叩きつけろ',
    loadout: (g) => ({ left: 'gust', right: pickSpell(g, 'rising_gale', 'gust') }),
    setup(m) {
      m.blueprint('crates', 5, 2.5); m.blueprint('barrel', 4, -1.5); m.blueprint('barrel', 6, 4);
      for (const r of [-1, 2.5, 6]) m.enemy('golem', 15, r, { level: 0.7 });
      return kills(m, 3);
    },
  },
  {
    id: 'hyoukyou', name: '氷の橋', goal: '氷霜で川を凍らせて渡り、対岸の的を壊せ', limit: 90,
    hint: '川に落ちると岸へ戻される。的は近づかないと壊れない',
    loadout: (g) => ({ left: 'frost', right: pickSpell(g, 'haze_ichimonji_katana', 'rift') }),
    spawn(m) { return m.riverSpot()?.start || null; },
    setup(m) {
      const spot = m.riverSpot();
      const at = spot ? spot.target : m.at(20, 0);
      m.targetStack(at, 3, 'crystal', 0x8fe3ff);
      m.river = spot;
      return {
        hud: () => (m.targetHit ? '的を破壊！' : '対岸の的を壊せ'),
        done: () => m.targetHit,
        update: () => m.riverRules(at),
      };
    },
  },
  {
    id: 'dankai', name: '断壁', goal: '断弧だけで壁ごと石兵3体を斬り伏せよ', limit: 120,
    hint: '両手の断弧を交差させると十字に断つ。崩れた壁も武器になる',
    loadout: () => ({ left: 'rift', right: 'rift' }),
    setup(m) {
      m.blueprint('wall', 8, 2, { len: 6, h: 3 });
      for (const r of [0, 2, 4]) m.enemy('golem', 11, r, { level: 0.7 });
      return kills(m, 3);
    },
  },
  {
    id: 'rensa', name: '炎の連鎖', goal: '火球3発だけで薪と干し草を燃やし尽くせ（7割）', limit: 90,
    hint: '火球は3発まで。突風で炎をあおれば燃え広がる',
    loadout: (g) => ({ left: 'gust', right: 'fireball' }),
    setup(m) {
      const set = [];
      for (const [name, f, r] of [['woodpile', 9, -1], ['hay', 9, 3], ['woodpile', 12, 5], ['hay', 13, 1], ['hay', 11, 7.5]]) {
        const s = m.blueprint(name, f, r);
        if (s && s.pieces) for (const p of s.pieces) set.push(p);
      }
      m.fireLimit = 3;
      const frac = () => { if (!set.length) return 1; let n = 0; for (const p of set) if (p.alive === false || p.removed || p.burning > 0 || p.char > 0.2) n++; return n / set.length; };
      return { hud: () => `延焼 ${Math.round(frac() * 100)}% ・ 火球 残り${Math.max(0, m.fireLimit - m.fireCasts)}発`, done: () => frac() >= 0.7 };
    },
  },
  {
    id: 'juuryoku', name: '引力崩し', goal: '重力核だけで木箱の塔を崩し、頂の的を地に落とせ', limit: 60,
    hint: '重力核は周囲を引き寄せる。塔の根元を狙え',
    loadout: () => ({ left: 'gravity', right: 'gravity' }),
    setup(m) {
      const top = m.column(m.at(11, 2.5), 5);
      const y0 = top ? top.position.y : 0;
      return { hud: () => '頂の的を落とせ', done: () => !top || top.alive === false || top.removed || top.position.y < y0 - 2 };
    },
  },
  {
    id: 'raisui', name: '雷水', goal: '雷撃だけで濡れた火霊5体を一掃せよ', limit: 90,
    hint: '濡れた敵には雷がよく通り、連鎖する',
    loadout: (g) => ({ left: pickSpell(g, 'storm_pearl', 'lightning'), right: 'lightning' }),
    setup(m) {
      for (let i = 0; i < 5; i++) m.enemy('wisp', 13 + (i % 2) * 2, -1 + i * 1.8, { level: 0.6 });
      let t = 0;
      return {
        ...kills(m, 5),
        update: (dt) => {
          t -= dt; if (t > 0) return; t = 2;
          for (const a of m.game.actors?.list || []) if (a && a.alive && a.team === 'enemy' && a.position) { try { m.game.worldFX?.wet?.(a.position, 1.5, null); } catch (e) { /* optional */ } }
        },
      };
    },
  },
];

export class ForbiddenChallenge extends TimedChallenge {
  static id = 'ch_forbidden';
  constructor(game, modes) {
    super(game, modes);
    this.label = '禁術縛り';
    this.timeoutClears = false;
    this.kills = 0; this.fireCasts = 0; this.fireLimit = Infinity; this.targetHit = false;
    this.puzzle = PUZZLES[0]; this.rules = null; this._warnT = 0; this._river = undefined;
  }

  _pz() { return PUZZLES.find((p) => p.id === this.opts.puzzle) || PUZZLES[0]; }

  playerSpawn() {
    const base = this.modes.points().player;
    const s = this._pz().spawn?.(this);
    return s || base;
  }

  setup() {
    const g = this.game, pz = this.puzzle = this._pz();
    const sp = this.playerSpawn();
    this.origin = sp.pos.clone(); this.yaw = sp.yaw || 0;
    this.limit = this.left = pz.limit;
    this.label = `禁術縛り ・ ${pz.name}`;
    this.introText = pz.goal;
    this.allowed = pz.loadout(g);
    this.applyLoadout();
    g.player.infiniteMana = true;
    this.rules = pz.setup(this) || { hud: () => '', done: () => false };
    this.listen('spell:cast', (e) => {
      if (!e || e.caster !== g.spells?.localCaster || e.spellId !== 'fireball' || this.state !== 'play') return;
      this.fireCasts++;
      if (this.fireCasts >= this.fireLimit) {
        this.allowed = { left: this.allowed.left, right: this.allowed.left };
        this.after(0.3, () => this.applyLoadout());
        this.toast('火球を使い切った ・ 突風で炎をあおれ', 3);
      }
    });
    this.after(3.4, () => this.toast(`${spellName(g, this.allowed.left)} ／ ${spellName(g, this.allowed.right)} ・ ${pz.hint}`, 5));
  }

  applyLoadout() {
    const c = this.game.spells?.localCaster;
    if (!c || typeof c.setSpell !== 'function') return;
    for (const side of ['left', 'right']) if (c.loadout?.[side] !== this.allowed[side]) { try { c.setSpell(side, this.allowed[side]); } catch (e) { /* ignore */ } }
  }

  onPlay(dt) {
    const c = this.game.spells?.localCaster;
    if (c && c.loadout && (c.loadout.left !== this.allowed.left || c.loadout.right !== this.allowed.right)) {
      this.applyLoadout();
      if (this._warnT <= 0) { this._warnT = 3; this.toast('この試練では決められた魔法しか使えない', 2.5); }
    }
    this._warnT -= dt;
    this.rules.update?.(dt);
    if (this.rules.done()) this.end(true);
  }

  update(dt) {
    super.update(dt);
    if (!this.ended && this.state === 'intro') this.applyLoadout();
  }

  hudText() { return this.rules?.hud?.() || ''; }

  onKill(victim) { if (victim && victim.team === 'enemy' && victim !== this.game.player) this.kills++; }

  resultInfo(cleared) {
    const pz = this.puzzle, t = this.stateTime;
    const th = [pz.limit, pz.limit * 0.7, pz.limit * 0.45, pz.limit * 0.25].map((x) => Math.round(x));
    return {
      key: `forbidden:${pz.id}`, value: cleared ? t : pz.limit, thresholds: th, higher: false, cleared,
      bannerSub: cleared ? `クリア ${formatTime(t)}` : '時間切れ',
      lines: [pz.goal, cleared ? `クリアタイム ${formatTime(t)}` : '時間切れ…', `使用：${spellName(this.game, this.allowed.left)} ／ ${spellName(this.game, this.allowed.right)}`],
    };
  }

  /** Result buttons: retry, next puzzle, lists. */
  resultButtons() {
    const m = this.modes, next = PUZZLES[PUZZLES.indexOf(this.puzzle) + 1];
    const b = challengeButtons(this);
    if (next) b.splice(1, 0, { label: `次へ：${next.name}`, action: () => m.start('ch_forbidden', { puzzle: next.id }) });
    b.splice(next ? 2 : 1, 0, { label: '禁術縛り一覧', action: () => m.start('challenge', { list: 'forbidden' }) });
    return b;
  }

  // ------------------------------------------------------------------ puzzle helpers
  /** Ground point `fw` metres ahead and `rt` metres right of the start. */
  at(fw, rt, out = new THREE.Vector3()) {
    const y = this.yaw, o = this.origin;
    out.set(o.x - Math.sin(y) * fw + Math.cos(y) * rt, 0, o.z - Math.cos(y) * fw - Math.sin(y) * rt);
    out.y = this.game.terrain ? this.game.terrain.heightAt(out.x, out.z) : o.y;
    return out;
  }

  blueprint(name, fw, rt, opts = {}) {
    try { return this.game.worldgen?.spawnBlueprint?.(name, this.at(fw, rt), this.yaw + Math.PI, opts) || null; } catch (e) { this.game.reportError(`forbidden.${name}`, e); return null; }
  }

  enemy(type, fw, rt, opts = {}) {
    const p = this.at(fw, rt);
    if (!this._validSpawn(p)) this.at(fw + 2, rt, p);
    return this.spawnTelegraphed(type, p, Object.assign({ team: 'enemy' }, opts), this.game.testMode ? 0.1 : 2.5);
  }

  /** A column of `n` wooden crates with a red crystal target on top. Returns the target piece. */
  column(at, n) {
    const P = this.game.pieces;
    if (!P || typeof P.spawnBox !== 'function') return null;
    const st = P.createStructure?.('ch-column') || null;
    _q.setFromAxisAngle(UP, this.yaw);
    let y = at.y + 0.4;
    for (let i = 0; i < n; i++) { P.spawnBox({ pos: _v.set(at.x, y, at.z), quat: _q, size: new THREE.Vector3(0.8, 0.8, 0.8), material: 'plank', static: true, structure: st }); y += 0.8; }
    const top = P.spawnBox({ pos: _v.set(at.x, y - 0.1, at.z), quat: _q, size: new THREE.Vector3(0.6, 0.6, 0.6), material: 'crystal', static: true, structure: st, color: 0xff4a3a });
    if (st) P.finalizeStructure?.(st);
    this.modes.worldDirty = true;
    return top;
  }

  /** A stack of target boxes; this.targetHit becomes true when one breaks while the player is close (< 7 m). */
  targetStack(at, n, material, color) {
    const P = this.game.pieces;
    if (!P || typeof P.spawnBox !== 'function') return;
    _q.setFromAxisAngle(UP, this.yaw);
    const list = this._targets = [];
    for (let i = 0; i < n; i++) {
      const p = P.spawnBox({ pos: _v.set(at.x, at.y + 0.35 + i * 0.7, at.z), quat: _q, size: new THREE.Vector3(0.7, 0.7, 0.7), material, static: true, color });
      if (p) list.push({ p, hp: p.hp });
    }
    this._targetAt = at.clone();
    this.modes.worldDirty = true;
  }

  /** Replace only target box `i` (knocked loose or broken from afar) at its original slot; the others stay. */
  respawnTarget(i, material, color) {
    const P = this.game.pieces, e = this._targets?.[i], at = this._targetAt;
    if (!e || !at || !P || typeof P.spawnBox !== 'function') return;
    if (e.p && e.p.alive !== false && !e.p.removed) { try { P.remove?.(e.p); } catch (err) { /* already gone */ } }
    _q.setFromAxisAngle(UP, this.yaw);
    const p = P.spawnBox({ pos: _v.set(at.x, at.y + 0.35 + i * 0.7, at.z), quat: _q, size: new THREE.Vector3(0.7, 0.7, 0.7), material, static: true, color });
    if (p) { e.p = p; e.hp = p.hp; } else this._targets.splice(i, 1);
    this.modes.worldDirty = true;
  }

  /** River rules: falling in the water sends the player back; breaking the target only counts from up close. */
  riverRules(at) {
    const g = this.game, pl = g.player, t = g.terrain;
    if (this._targets) {
      for (const e of this._targets) {
        const p = e.p, hit = p.alive === false || p.removed || !p.static || p.hp < e.hp - 0.01;
        if (!hit) continue;
        if (pl.position.distanceTo(at) < 7) { this.targetHit = true; return; }
        // hit from afar: restore it
        e.hp = p.hp;
        if (this._warnT <= 0) { this._warnT = 3; this.toast('遠くからでは壊れない ・ 川を渡れ！', 2.5); }
        if (p.alive === false || p.removed || !p.static) { this.respawnTarget(this._targets.indexOf(e), 'crystal', 0x8fe3ff); return; }
      }
    }
    if (t && this.river && t.isWater(pl.position.x, pl.position.z) && pl.position.y < t.waterLevel - 0.25) {
      this.toast('川に落ちた！ 凍らせて足場を作れ', 2.5);
      this.sfx('splash', pl.position, { volume: 0.7 });
      this.modes.teleportPlayer(this.river.start.pos, this.river.start.yaw, false);
    }
  }

  /** A river crossing away from the bridge: {start:{pos,yaw}, target: Vector3} or null. Cached. */
  riverSpot() {
    if (this._river !== undefined) return this._river;
    this._river = null;
    const g = this.game, wg = g.worldgen, rv = wg?.map?.river, t = g.terrain;
    if (!rv || !t || !rv.x?.length) return null;
    const bridge = wg.anchors?.bridge;
    let best = null, bestD = 1e9;
    for (let k = 2; k < rv.x.length - 2; k++) {
      const x = rv.x[k], z = rv.z[k];
      if (Math.abs(x) > 48 || Math.abs(z) > 48) continue;
      if (bridge && Math.hypot(x - bridge.x, z - bridge.z) < 16) continue;
      const d = Math.hypot(x, z);           // nearest to the village
      if (d < bestD) { bestD = d; best = k; }
    }
    if (best === null) return null;
    let tx = rv.x[best + 1] - rv.x[best - 1], tz = rv.z[best + 1] - rv.z[best - 1];
    const tl = Math.hypot(tx, tz) || 1; tx /= tl; tz /= tl;
    let ax = tz, az = -tx;
    const x = rv.x[best], z = rv.z[best], hw = rv.hw[best] || 3;
    // the start bank is the one nearer to the village centre
    if (Math.hypot(x - ax * 5, z - az * 5) > Math.hypot(x + ax * 5, z + az * 5)) { ax = -ax; az = -az; }
    const dry = (s, step) => { for (let k = 0; k < 8; k++) { const px = x - ax * s, pz = z - az * s; if (!t.isWater(px, pz)) return new THREE.Vector3(px, t.heightAt(px, pz), pz); s += step; } return null; };
    const start = dry(hw + 2.5, 1), target = dry(-(hw + 3.5), -1);
    if (!start || !target) return null;
    this._river = { start: { pos: start, yaw: Math.atan2(-(target.x - start.x), -(target.z - start.z)) }, target };
    return this._river;
  }
}
