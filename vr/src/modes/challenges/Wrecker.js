// 壊し屋 (mode 'ch_wrecker'): 90 s to wreck the fresh village. Every piece knocked loose / shattered scores its mass,
// continuous destruction (breaks less than 1.5 s apart) builds a chain of 0.2 s beats: ×1 → ×5 (+0.5 per 5 beats). Infinite mana.
import * as THREE from 'three';
import { TimedChallenge } from './common.js';
import { formatNum } from '../waves.js';

export const WRECKER_THRESHOLDS = [2000, 6000, 15000, 30000];
const CHAIN_WINDOW = 1.5;
const _p = new THREE.Vector3();

/** Multiplier for a chain of n breaks. */
export const chainMult = (n) => Math.min(5, 1 + Math.floor(n / 5) * 0.5);

export class WreckerChallenge extends TimedChallenge {
  static id = 'ch_wrecker';
  constructor(game, modes) {
    super(game, modes);
    this.label = '壊し屋'; this.limit = 90;
    this.introText = '90秒で村をどれだけ壊せるか ・ 連続破壊で倍率アップ';
    this.broken = 0; this.mass = 0; this.chain = 0; this.bestChain = 0; this._lastT = -9; this._floatT = 0; this._acc = 0;
  }

  setup() {
    const g = this.game;
    g.player.infiniteMana = true;
    this.listen('piece:break', (e) => this.onBreak(e?.piece));
  }

  /** Score a broken piece (called from the event; cheap: collapses emit hundreds per frame). */
  onBreak(piece) {
    if (this.state !== 'play' || this.ended || !piece || piece.combatant) return;
    const now = this.game.time.now;
    // the chain counts destruction "beats" (at most one per 0.2 s), so one collapse does not max it out
    if (now - this._lastT > CHAIN_WINDOW) { this.chain = 1; this._beatT = now; }
    else if (now - (this._beatT ?? -9) >= 0.2) { this.chain++; this._beatT = now; }
    this._lastT = now;
    if (this.chain > this.bestChain) this.bestChain = this.chain;
    const mass = Math.max(1, Math.min(3000, piece.mass || 20));
    const pts = (mass / 100) * chainMult(this.chain);
    this.score += pts; this._acc += pts;
    this.broken++; this.mass += mass;
    if (piece.position && this._floatT <= 0) { this._floatT = 0.25; _p.copy(piece.position); this._floatPos = _p; }
  }

  onPlay(dt) {
    this._floatT -= dt;
    if (this._floatPos && this._acc > 0 && this._floatT <= 0.05) {
      try { this.game.vfx?.floatText?.(this._floatPos, `+${formatNum(this._acc)}`, this.chain >= 10 ? '#ffd27a' : '#f4ecdc', 0.35 + Math.min(0.3, this._acc / 3000)); } catch (e) { /* cosmetic */ }
      this._acc = 0; this._floatPos = null;
    }
    if (this.game.time.now - this._lastT > CHAIN_WINDOW) this.chain = 0;
    this.intensity(0.3 + Math.min(0.6, this.chain / 40));
  }

  hudText() { const m = chainMult(this.chain); return `スコア ${formatNum(this.score)}${this.chain > 1 ? `  ・  連鎖 ${this.chain}（×${m}）` : ''}`; }

  resultInfo() {
    return {
      key: 'wrecker', value: Math.round(this.score), thresholds: WRECKER_THRESHOLDS, higher: true, cleared: true,
      bannerSub: `スコア ${formatNum(this.score)}`,
      lines: [`破壊した部材 ${formatNum(this.broken)} 個 ・ 総質量 ${(this.mass / 1000).toFixed(1)} t`, `最大連鎖 ${this.bestChain}（×${chainMult(this.bestChain)}）`, `スコア ${formatNum(this.score)}`],
    };
  }
}
