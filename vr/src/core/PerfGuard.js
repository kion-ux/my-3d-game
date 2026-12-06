// Runtime frame-rate guard for VR on standalone headsets.
// Only with the quality setting 'auto' (a tier the player picked, or ?quality=, is left alone) and only while an
// immersive session is presenting and visible. The frame rate is measured in one-second windows; when it stays
// below 85 % of the session's target for 5 windows in a row, one step is taken, then the guard waits for things to
// settle before it judges again:
//   step 1  fixed foveation to the maximum (cheaper periphery, nothing in the centre of view changes)
//   step 2  terrain surface detail to the light tier (biplanar blend, fine grain, the finest ground octave, pebbles
//           and sand ripples go; rock strata stay; one shader compile)
// Loading moments (world rebuilds, mode changes, session start) open a grace period, so they never count.
// game.perfGuard.level is the number of steps taken; 'perf:guard' {level} is emitted on each step.
import { setTerrainTier } from '../world/skyShared.js';

const WINDOW = 1;            // seconds per measurement window
const LOW_K = 0.85;          // a window below LOW_K x target counts as slow
const NEED = 5;              // slow windows in a row before a step
const GRACE_START = 8;       // windows ignored after a session starts
const GRACE_EVENT = 4;       // windows ignored after a world rebuild / mode change
const GRACE_STEP = 6;        // windows ignored after a step (shader compile, settling)
const MAX_LEVEL = 2;

export class PerfGuard {
  constructor(game, enabled) {
    this.game = game;
    this.enabled = !!enabled;
    this.level = 0;
    this.target = 72;
    this._acc = 0; this._n = 0; this._slow = 0; this._grace = GRACE_START;
    const ev = game.events;
    if (ev && typeof ev.on === 'function') {
      const settle = () => { this._grace = Math.max(this._grace, GRACE_EVENT); this._slow = 0; };
      ev.on('world:built', settle); ev.on('world:reset', settle); ev.on('mode:start', settle);
    }
  }

  /** Called when an immersive session starts (main.js enterVR). */
  onSession(session) {
    const fr = session && +session.frameRate;
    this.target = fr > 30 && fr < 200 ? fr : 72;
    this._acc = 0; this._n = 0; this._slow = 0; this._grace = GRACE_START;
    // enterVR sets the tier's foveation on every session: re-apply step 1 (step 2 stays in the terrain material)
    if (this.level >= 1) { try { this.game.renderer.xr.setFoveation(1.0); } catch (e) { /* ignore */ } }
  }

  /** Per frame with the real frame time. */
  update(dt) {
    const g = this.game;
    if (!this.enabled || this.level >= MAX_LEVEL || !g.renderer?.xr?.isPresenting || g.xrHidden || g.time?.paused) {
      this._acc = 0; this._n = 0;
      return;
    }
    this._acc += dt; this._n++;
    if (this._acc < WINDOW) return;
    const fps = this._n / this._acc;
    this._acc = 0; this._n = 0;
    if (this._grace > 0) { this._grace--; return; }
    this._slow = fps < this.target * LOW_K ? this._slow + 1 : 0;
    if (this._slow >= NEED) this.step(fps);
  }

  /** Take the next step (public for tests). Returns the new level. */
  step(fps = 0) {
    const g = this.game;
    if (this.level >= MAX_LEVEL) return this.level;
    this.level++;
    this._slow = 0; this._grace = GRACE_STEP;
    try {
      if (this.level === 1) g.renderer.xr.setFoveation(1.0);
      else if (this.level === 2 && g.terrain?.material) setTerrainTier(g.terrain.material, 'low');
    } catch (e) { g.reportError?.('perf guard', e); }
    console.info(`[MAGIA] perf guard step ${this.level} (${fps ? fps.toFixed(1) : '?'} fps, target ${this.target})`);
    try { g.events?.emit?.('perf:guard', { level: this.level }); } catch (e) { /* ignore */ }
    return this.level;
  }
}
