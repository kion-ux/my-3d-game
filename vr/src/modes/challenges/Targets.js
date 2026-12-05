// 的当て (mode 'ch_targets'): 60 s. Crystal targets pop up at 7–18 m (they vanish after a few seconds) and from 15 s on
// clay "pigeons" are launched across the field. Hit = 100 + 6/m of range + quick-hit bonus (flying ×2); the total is
// scaled by accuracy (hits / casts): × (0.6 + 0.4 · accuracy). Targets are destructible pieces: any spell, thrown rock or
// blade that damages, shatters or knocks one counts.
import * as THREE from 'three';
import { TimedChallenge } from './common.js';
import { formatNum } from '../waves.js';
import { WORLD } from '../../core/config.js';

export const TARGET_THRESHOLDS = [1200, 2600, 4200, 6200];
const _p = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _s = new THREE.Vector3();
const _lv = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0);
const G = WORLD.gravity ?? -9.81;

/** Points for one hit. */
export function targetPoints(dist, age, flying) {
  return Math.round((100 + 6 * dist + 100 * Math.max(0, 1 - age / 3)) * (flying ? 2 : 1));
}

export class TargetsChallenge extends TimedChallenge {
  static id = 'ch_targets';
  constructor(game, modes) {
    super(game, modes);
    this.label = '的当て'; this.limit = 60;
    this.introText = '現れる的を撃ち抜け ・ 遠く、速く当てるほど高得点';
    this.targets = []; this.hits = 0; this.spawned = 0; this.raw = 0;
    this._popT = 0; this._flyT = 15;
  }

  setup() {
    const sp = this.playerSpawn();
    this.origin = sp.pos.clone(); this.yaw = sp.yaw || 0;
    this.game.player.infiniteMana = true;
  }

  onStart() { this._popT = 0; }

  exit() {
    super.exit();
    const P = this.game.pieces;
    for (const t of this.targets) if (t.piece && t.piece.alive !== false) { try { P?.remove?.(t.piece); } catch (e) { /* ignore */ } }
    this.targets.length = 0;
  }

  get accuracy() { return this.casts > 0 ? Math.min(1, this.hits / this.casts) : (this.hits > 0 ? 1 : 0); }

  hudText() { return `スコア ${formatNum(this.raw)}  ・  命中 ${this.hits}  ・  命中率 ${Math.round(this.accuracy * 100)}%`; }

  // ------------------------------------------------------------------ spawning
  _place(out, minD, maxD) {
    const g = this.game;
    for (let k = 0; k < 10; k++) {
      const a = this.yaw + (Math.random() - 0.5) * 2.4, d = minD + Math.random() * (maxD - minD);
      out.set(this.origin.x - Math.sin(a) * d, 0, this.origin.z - Math.cos(a) * d);
      if (this._validSpawn(out)) return true;
    }
    return false;
  }

  spawnPop() {
    const g = this.game, P = g.pieces;
    if (!P || typeof P.spawnBox !== 'function' || !this._place(_p, 7, 18)) return null;
    _p.y += 0.8 + Math.random() * 2.6;
    _q.setFromAxisAngle(UP, Math.atan2(this.origin.x - _p.x, this.origin.z - _p.z));
    const size = _s.set(0.85, 0.85, 0.14);
    let piece = null;
    try { piece = P.spawnBox({ pos: _p, quat: _q, size, material: 'crystal', static: true, color: 0xff5a4a }); } catch (e) { this.game.reportError('targets.spawn', e); }
    if (!piece) return null;
    const t = { piece, flying: false, born: this.stateTime, life: 4.5 + Math.random() * 1.5, dist: _p.distanceTo(this.origin), hp: piece.hp, last: null };
    this.targets.push(t); this.spawned++;
    try { g.vfx?.ring?.(piece.position, null, { color: 0xffc46d, radius: 1, life: 0.4 }); } catch (e) { /* cosmetic */ }
    this.sfx('pickup', piece.position, { volume: 0.4, pitch: 1.6 });
    return t;
  }

  spawnFly() {
    const g = this.game, P = g.pieces;
    if (!P || typeof P.spawnBox !== 'function' || !this._place(_p, 14, 20)) return null;
    _p.y += 0.6;
    let piece = null;
    try { piece = P.spawnBox({ pos: _p, size: _s.set(0.55, 0.16, 0.55), material: 'plaster', static: false, color: 0xffb35a }); } catch (e) { this.game.reportError('targets.fly', e); }
    if (!piece || !piece.body) return null;
    // launch across the player's view: sideways + up so it peaks ~5 m high
    const side = Math.random() < 0.5 ? -1 : 1;
    const rx = Math.cos(this.yaw), rz = -Math.sin(this.yaw);
    _lv.set(rx * side * 6, 10, rz * side * 6);
    try { piece.body.setLinvel(_lv, true); piece.body.setAngvel({ x: 0, y: 6, z: 0 }, true); } catch (e) { /* ignore */ }
    const t = { piece, flying: true, born: this.stateTime, life: 4, dist: _p.distanceTo(this.origin), hp: piece.hp, last: _lv.clone() };
    this.targets.push(t); this.spawned++;
    this.sfx('whoosh', piece.position, { volume: 0.6 });
    return t;
  }

  // ------------------------------------------------------------------ frame
  onPlay(dt) {
    this._popT -= dt;
    let pops = 0;
    for (const t of this.targets) if (!t.flying) pops++;
    if (this._popT <= 0 && pops < 3) { this._popT = 0.9 + Math.random() * 0.8; this.spawnPop(); }
    if (this.stateTime >= this._flyT) { this._flyT = this.stateTime + 4.5 + Math.random() * 2; this.spawnFly(); }
    const P = this.game.pieces, terrain = this.game.terrain;
    for (let i = this.targets.length - 1; i >= 0; i--) {
      const t = this.targets[i], p = t.piece, age = this.stateTime - t.born;
      let hit = !p || p.alive === false || p.removed || (typeof t.hp === 'number' && typeof p.hp === 'number' && p.hp < t.hp - 0.01);
      if (!hit && !t.flying && !p.static) hit = true;
      if (!hit && t.flying && p.body) {
        const lv = p.body.linvel();
        const ground = terrain ? terrain.heightAt(p.position.x, p.position.z) : 0;
        if (p.position.y > ground + 0.6) {
          const ex = t.last.x, ey = t.last.y + G * dt, ez = t.last.z;
          if (Math.hypot(lv.x - ex, lv.y - ey, lv.z - ez) > 3) hit = true;
        } else if (age > 0.5) { this._drop(i, false); continue; }
        t.last.set(lv.x, lv.y, lv.z);
      }
      if (hit) { this.registerHit(t, age); this.targets.splice(i, 1); continue; }
      if (age > t.life + (t.flying ? 2 : 0)) this._drop(i, true);
    }
  }

  registerHit(t, age) {
    const pts = targetPoints(t.dist, age, t.flying);
    this.raw += pts; this.hits++;
    this.score = Math.round(this.raw * (0.6 + 0.4 * this.accuracy));
    const pos = t.piece?.position;
    if (pos) {
      try { this.game.vfx?.floatText?.(pos, `+${pts}`, t.flying ? '#ffd27a' : '#f4ecdc', 0.4); } catch (e) { /* cosmetic */ }
      try { this.game.particles?.burst?.('glassShards', pos, 0.6); } catch (e) { /* cosmetic */ }
    }
    this.sfx('glass_break', pos || null, { volume: 0.6, pitch: 1.3 });
    this.haptic(0.3, 30);
    // a hit target that is still standing shatters for the feedback
    const p = t.piece;
    if (p && p.alive !== false && p.static) { try { this.game.pieces?.shatter?.(p, p.position, 10); } catch (e) { /* ignore */ } }
  }

  _drop(i, fade) {
    const t = this.targets[i];
    this.targets.splice(i, 1);
    const p = t.piece;
    if (p && p.alive !== false) {
      if (fade) { try { this.game.particles?.burst?.('magicSparkle', p.position, 0.4); } catch (e) { /* cosmetic */ } }
      try { this.game.pieces?.remove?.(p); } catch (e) { /* ignore */ }
    }
  }

  resultInfo() {
    this.score = Math.round(this.raw * (0.6 + 0.4 * this.accuracy));
    return {
      key: 'targets', value: this.score, thresholds: TARGET_THRESHOLDS, higher: true, cleared: true,
      bannerSub: `スコア ${formatNum(this.score)}`,
      lines: [`命中 ${this.hits} / 出現 ${this.spawned}`, `詠唱 ${this.casts} 回 ・ 命中率 ${Math.round(this.accuracy * 100)}%`, `素点 ${formatNum(this.raw)} × ${(0.6 + 0.4 * this.accuracy).toFixed(2)} = ${formatNum(this.score)}`],
    };
  }
}
