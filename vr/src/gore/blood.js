// Blood (package G5, design gore.md 2.9): particles, bleed emitters, splats / decals, pools, cleanup.
// STUB created by G1: every method is a documented no-op. G5 fills this file in; keep the method signatures (they are
// what game.gore delegates to, see Gore.js). game.gore already checks the level switches (cfg.blood) before calling
// bleedAt / bleedFrom / splat / bloodyWeapon, so the module only needs to respect its caps (gore.caps).
export class Blood {
  constructor(game, gore) { this.game = game; this.gore = gore; }
  /** Once, when registered with game.gore (after Gore.init). */
  init(gore) {}
  /** Every simulated frame. Must not allocate. */
  update(dt) {}
  /** One burst + splats at a hit (amount 1 = one sword hit). kind 'red' | 'ichor'. */
  bleedAt(point, dir, amount, kind) {}
  /** Attached emitter (host = avatar bone / flesh piece / actor chunk; see design 2.9). Returns a handle or -1. */
  bleedFrom(host, localPoint, localDir, opts) { return -1; }
  stopBleed(handle) {}
  /** Decal on ground / wall / piece. */
  splat(point, normal, radius, kind, opts) {}
  /** Growing ground pool; merges with a pool within 0.5 m. Simulated (as litres) even at 'off' / 'magic' (2.16). */
  pool(point, litres, kind) {}
  /** Litres of spilled blood within radius. */
  bloodNear(point, radius) { return 0; }
  /** Remove up to maxLitres within radius; returns litres removed. */
  consume(point, radius, maxLitres) { return 0; }
  /** what: 'all' | 'blood' | 'pieces' | 'wounds' | 'corpses' */
  clear(what) {}
  /** Add counters: out.blood (live particles), out.emitters, out.decals, out.pools. */
  stats(out) {}
  /** Level changed (gore.cfg / gore.caps already updated). */
  setLevel(level, prev) {}
}
