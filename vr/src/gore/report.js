// Cut report and 試し斬り support (package G7, design gore.md 2.11): classifyCut, the reused 'gore:cut' report object.
// STUB created by G1 (pure part: no three.js import). G7 fills this file in and emits 'gore:cut' from the sever paths.

/** Stroke labels (ids shared with the sandbox judge). */
export const CUT_LABELS = ['kesa', 'gyaku_kesa', 'yoko', 'kiriage', 'karatake', 'kubi', 'kote', 'ude', 'ashi', 'tsuki', 'other'];

/** nBody: plane normal in the target's yaw frame; entryHigh: the blade entered high; parts: crossed part ids. */
export function classifyCut(nBody, entryHigh, parts) { return 'other'; }

export class Report {
  constructor(game, gore) {
    this.game = game; this.gore = gore;
    // reused report object (read synchronously in 'gore:cut' listeners)
    this.last = {
      target: null, owner: null, kind: 'limb', label: 'other', parts: new Uint8Array(17), nParts: 0,
      bones: new Uint16Array(16), nBones: 0, organs: new Uint16Array(8), nOrgans: 0, pieces: 0, spilled: 0,
      tilt: -1, edge: -1, speed: -1, through: 0, ms: 0, level: 'standard',
    };
  }
  init(gore) {}
  stats(out) { out.lastCut = this.last.nParts ? this.last : out.lastCut; }
}
