// Rhythm helper (pure, unit tested): a beat clock for on-beat gestures (thunder_beat, war_drum).
//   const clock = beatClock(bpm, window = 0.12)      window = half width (s) of the on-beat zone around each beat
//   clock.start(t)            beat 0 falls on game time t (call at press)
//   clock.phase(t) -> 0..1    position inside the current beat (0 = on the beat)
//   clock.beat(t) -> index    nearest beat index
//   clock.offset(t) -> s      signed distance to the nearest beat (negative = early)
//   clock.onBeat(t) -> 1 | 0 | -1
//        1  = a strike inside the window of a beat not used yet (the beat is consumed)
//        0  = inside the window of a beat already used (double strike: ignore it, no penalty)
//       -1  = off beat (a miss)
//   clock.tick(t) -> true once per beat when t crosses a beat (metronome pulse / visuals), false otherwise
// Everything uses the caller's game time (ctx.game.time.now), so pauses / slow motion stay in sync. No allocation.
export function beatClock(bpm = 90, window = 0.12) {
  const period = 60 / Math.max(1, bpm);
  const c = {
    bpm, window: Math.min(window, period * 0.45), period, t0: 0, used: -1e9, lastTick: -1,
    start(t) { this.t0 = t; this.used = -1e9; this.lastTick = -1; return this; },
    phase(t) { const x = (t - this.t0) / this.period; return x - Math.floor(x); },
    beat(t) { return Math.round((t - this.t0) / this.period); },
    offset(t) { return (t - this.t0) - this.beat(t) * this.period; },
    onBeat(t) {
      const b = this.beat(t), off = Math.abs((t - this.t0) - b * this.period);
      if (off > this.window) return -1;
      if (b === this.used) return 0;
      this.used = b;
      return 1;
    },
    tick(t) {
      const b = Math.floor((t - this.t0) / this.period + 1e-9);
      if (b > this.lastTick) { this.lastTick = b; return true; }
      return false;
    },
  };
  return c;
}
