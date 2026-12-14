// Pose history of recently collapsed pieces (rewind spells, src/arsenal/lib/timefx.js pieceHistory()).
//
// A piece is tracked from the moment it stops being static (knocked loose / support lost: Pieces._convert) for
// TRACK_FOR seconds: its pose (position + quaternion) is recorded at HZ into a ring of SAMPLES; the first sample is
// the static pose it had before it fell. MAX pieces are tracked at once (the oldest track is recycled). Memory is one
// Float32Array pool (MAX x SAMPLES x 7 floats = 161 KB) allocated on first use; recording allocates nothing.
//   history.track(piece, now)          (Pieces calls it on static -> dynamic)
//   history.step(now)                  (Pieces.postStep; records at HZ, drops dead / expired tracks)
//   history.has(piece) -> bool         history.wasStatic(piece) -> bool (first sample = its static pose)
//   history.sample(piece, secondsAgo, outPos, outQuat) -> bool   interpolated pose secondsAgo before the newest
//        sample; clamped to the oldest sample (= the pose before it fell)
//   history.forEachNear(pos, r, cb(piece, slot)) -> count     tracked pieces whose CURRENT position is within r
//   history.count                      live tracks
//   history.clear()
import * as THREE from 'three';

export const HISTORY = { HZ: 10, SAMPLES: 60, MAX: 96, TRACK_FOR: 12 };
const F = 7;
const _qa = new THREE.Quaternion(), _qb = new THREE.Quaternion();

export class PieceHistory {
  constructor() {
    this.buf = null;                                   // Float32Array MAX * SAMPLES * F (lazy)
    this.piece = new Array(HISTORY.MAX).fill(null);
    this.pid = new Int32Array(HISTORY.MAX).fill(-1);
    this.head = new Int16Array(HISTORY.MAX);           // index of the newest sample
    this.n = new Int16Array(HISTORY.MAX);              // samples recorded
    this.t0 = new Float64Array(HISTORY.MAX);           // track start time
    this.used = new Float64Array(HISTORY.MAX);         // for recycling (start time)
    this.map = new Map();                              // piece -> slot
    this.count = 0;
    this.nextT = 0;
  }

  _rec(s, p) {
    const S = HISTORY.SAMPLES, b = this.buf;
    const h = this.n[s] === 0 ? 0 : (this.head[s] + 1) % S;
    const o = (s * S + h) * F;
    b[o] = p.position.x; b[o + 1] = p.position.y; b[o + 2] = p.position.z;
    b[o + 3] = p.quaternion.x; b[o + 4] = p.quaternion.y; b[o + 5] = p.quaternion.z; b[o + 6] = p.quaternion.w;
    this.head[s] = h;
    if (this.n[s] < S) this.n[s]++;
  }

  track(p, now) {
    if (!p || !p.alive) return;
    if (!this.buf) this.buf = new Float32Array(HISTORY.MAX * HISTORY.SAMPLES * F);
    let s = this.map.get(p);
    if (s !== undefined) return;                       // already tracked (keep its static first sample)
    // free slot or recycle the oldest
    s = -1;
    let oldest = Infinity, os = 0;
    for (let i = 0; i < HISTORY.MAX; i++) {
      if (!this.piece[i]) { s = i; break; }
      if (this.used[i] < oldest) { oldest = this.used[i]; os = i; }
    }
    if (s < 0) { this._drop(os); s = os; }
    this.piece[s] = p; this.pid[s] = p.id; this.n[s] = 0; this.head[s] = 0; this.t0[s] = now; this.used[s] = now;
    this.map.set(p, s); this.count++;
    this._rec(s, p);                                    // the static pose
  }

  _drop(s) {
    const p = this.piece[s];
    if (p) this.map.delete(p);
    this.piece[s] = null; this.pid[s] = -1; this.n[s] = 0;
    this.count--;
  }

  step(now) {
    if (!this.count || now + 1e-6 < this.nextT) return;
    this.nextT += 1 / HISTORY.HZ;                        // fixed 10 Hz grid (average spacing exact at any frame rate)
    if (this.nextT < now) this.nextT = now + 1 / HISTORY.HZ;
    for (let s = 0; s < HISTORY.MAX; s++) {
      const p = this.piece[s];
      if (!p) continue;
      if (!p.alive || p.id !== this.pid[s]) { this._drop(s); continue; }
      if (now - this.t0[s] > HISTORY.TRACK_FOR) continue;   // stop recording, keep the data until recycled
      if (p.static && this.n[s] > 1) continue;             // settled into rubble: nothing new to record
      this._rec(s, p);
    }
  }

  has(p) { const s = this.map.get(p); return s !== undefined && this.piece[s] === p && p.id === this.pid[s]; }
  wasStatic(p) { return this.has(p); }

  sample(p, ago, outPos, outQuat) {
    const s = this.map.get(p);
    if (s === undefined || this.piece[s] !== p) return false;
    const S = HISTORY.SAMPLES, n = this.n[s], b = this.buf;
    if (n <= 0) return false;
    const steps = Math.max(0, ago) * HISTORY.HZ;
    const i0 = Math.min(n - 1, Math.floor(steps)), i1 = Math.min(n - 1, i0 + 1), f = Math.min(1, steps - i0);
    const a = ((this.head[s] - i0 + S) % S), c = ((this.head[s] - i1 + S) % S);
    const oa = (s * S + a) * F, oc = (s * S + c) * F;
    const t = i0 === i1 ? 0 : f;
    outPos.set(b[oa] + (b[oc] - b[oa]) * t, b[oa + 1] + (b[oc + 1] - b[oa + 1]) * t, b[oa + 2] + (b[oc + 2] - b[oa + 2]) * t);
    if (outQuat) {
      _qa.set(b[oa + 3], b[oa + 4], b[oa + 5], b[oa + 6]); _qb.set(b[oc + 3], b[oc + 4], b[oc + 5], b[oc + 6]);
      outQuat.copy(_qa).slerp(_qb, t);
    }
    return true;
  }

  /** Seconds of history available for p (0 = none). */
  span(p) { const s = this.map.get(p); return s === undefined ? 0 : Math.max(0, this.n[s] - 1) / HISTORY.HZ; }

  forEachNear(pos, r, cb) {
    if (!this.count) return 0;
    const r2 = r * r;
    let k = 0;
    for (let s = 0; s < HISTORY.MAX; s++) {
      const p = this.piece[s];
      if (!p || !p.alive || p.id !== this.pid[s]) continue;
      if (p.position.distanceToSquared(pos) > r2) continue;
      k++;
      if (cb(p, s) === false) break;
    }
    return k;
  }

  clear() { for (let s = 0; s < HISTORY.MAX; s++) if (this.piece[s]) this._drop(s); this.count = 0; this.map.clear(); }
}
