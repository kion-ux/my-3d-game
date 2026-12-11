// Per-frame GPU upload accounting for streaming code (open world): buffer-attribute update ranges and texture
// uploads queued by terrain / piece / far-view streaming add their byte counts here (`game.uploadMeter?.add(n)`);
// Game resets the counter at the start of every frame, so `bytes` = what the last (or current) frame queued.
// Read by tests through `__game.uploadBytes()`. No allocation.
export class UploadMeter {
  constructor() {
    this.bytes = 0;        // bytes queued in the current / last frame
    this.max = 0;          // largest single-frame total seen since the last resetMax()
    this.total = 0;        // bytes since boot
  }

  /** Count n bytes queued for upload this frame. */
  add(n) {
    if (!(n > 0)) return;
    this.bytes += n; this.total += n;
    if (this.bytes > this.max) this.max = this.bytes;
  }

  /** Start of a frame (Game.frame). */
  begin() { this.bytes = 0; }

  resetMax() { this.max = 0; }
}
