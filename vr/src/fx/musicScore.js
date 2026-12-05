// MAGIA FRACTA — the score. Pure data (+ a few motif transforms) read by src/fx/musicEngine.js. Original music.
//
// Units: a "step" is a 16th note; `spb` = steps per bar (16 = 4/4, 14 = 7/8). Phrases are 4 bars; `form` is the
// sequence of phrase letters (A/B/...) and `prog[letter]` the 4 chord roots of that phrase as SCALE DEGREES (0-based,
// chords are stacked thirds inside the scene's scale). Melodies are lists of [beat, degree, beats, vel] over one
// 4-bar phrase (beat = quarter note). Degrees are scale degrees relative to the scene root (7 = octave).
//
// Layer kinds:
//   pad     voice-led chord per chord change (or per `hits` rhythm), `voices` notes inside [lo, hi] (MIDI)
//   seq     step pattern: '0'-'9' chord tones (0 root, 1 third, 2 fifth, 3 seventh, 4 root+8va, 5 third+8va, ...),
//           'a'-'h' = chord root + 0..7 scale steps, '-' holds the previous note, '.' rest. Patterns may span bars.
//   drum    { kick|snare|hat|ohat|taiko: 'x o g .' } (x = 1, o = 0.6, g = 0.3 ghost); `fill` replaces bar 4 of a phrase
//   melody  `phrases: {A: [...], B: [...]}`; missing letter = rest
//   gen     generative plucks on the `melScale` (random walk, density × mood)
// Gating: `on` = intensity threshold (layer fades in around it), `off` = fades out above it, `sections` = phrase letters
// that play, `phase` = minimum boss phase, `moods` = sky moods that enable it. `level` = layer gain, `rev`/`dly` = sends.
//
// THE MOTIF ("MA-GI-A FRAC-TA"): degrees 0 4 3 5 4 — root, up a fifth, step down, up to the (dorian) sixth, settle on
// the fifth. Title: slow bells. Explore: augmented flute. Combat: diminished lead. Boss: augmented brass in 7/8 and an
// inverted answer; choir sings it in phase 2. Duel: inverted & clipped. Tutorial: major, staccato. Stingers quote it.

export const SCALES = {
  dorian: [0, 2, 3, 5, 7, 9, 10],
  aeolian: [0, 2, 3, 5, 7, 8, 10],
  phrygian: [0, 1, 3, 5, 7, 8, 10],
  harmonic: [0, 2, 3, 5, 7, 8, 11],
  ionian: [0, 2, 4, 5, 7, 9, 11],
  pentaMin: [0, 3, 5, 7, 10],
  pentaMaj: [0, 2, 4, 7, 9],
};

// ------------------------------------------------------------------ motif + transforms
export const MOTIF = [[0, 0, 1.5, 1], [1.5, 4, 0.5, 0.8], [2, 3, 1, 0.85], [3, 5, 2, 1], [5, 4, 3, 0.8]];        // 8 beats
export const ANSWER = [[0, 5, 1, 0.85], [1, 4, 1, 0.8], [2, 2, 1.5, 0.85], [3.5, 1, 0.5, 0.7], [4, 0, 4, 0.9]];  // 8 beats
/** Move in time (beats) and pitch (degrees). */
const at = (notes, beat, deg = 0) => notes.map(([b, d, l, v]) => [b + beat, d + deg, l, v]);
/** Stretch time by k. */
const stretch = (notes, k) => notes.map(([b, d, l, v]) => [b * k, d, l * k, v]);
/** Mirror pitches around degree `axis`. */
const invert = (notes, axis) => notes.map(([b, d, l, v]) => [b, 2 * axis - d, l, v]);
/** Shorten notes to a fraction of their length (staccato). */
const clip = (notes, k) => notes.map(([b, d, l, v]) => [b, d, Math.max(0.25, l * k), v]);

// ------------------------------------------------------------------ instrument presets (fn = SynthKit method)
export const INSTRUMENTS = {
  pad: { fn: 'pad', attack: 1.4, release: 2.4 },
  warmPad: { fn: 'pad', attack: 0.6, release: 1.4 },
  choir: { fn: 'choir', attack: 1.3, release: 2.0 },
  brass: { fn: 'brass', attack: 0.06, release: 0.4 },
  trem: { fn: 'trem', attack: 0.5, release: 0.8, rate: 11 },
  bell: { fn: 'fm', ratio: 3.5, index: 2.2, decay: 2.6, modDecay: 0.35, indexEnd: 0.1 },
  kalimba: { fn: 'fm', ratio: 4.07, index: 1.3, decay: 0.85, modDecay: 0.04, indexEnd: 0.05 },
  glass: { fn: 'fm', ratio: 2.0, index: 0.9, decay: 1.6, modDecay: 0.2, indexEnd: 0.2 },
  pulse: { fn: 'pluck', cut: 650, env: 3.5, decay: 0.2, q: 3 },
  bass: { fn: 'bass', cut: 380, env: 2.2, sus: 0.7 },
  pluckBass: { fn: 'bass', cut: 520, env: 2.5, sus: 0.25, release: 0.07 },
  sub: { fn: 'bass', cut: 180, env: 0, sine: 1.6, attack: 0.6, release: 1.2, sus: 1 },
  flute: { fn: 'lead', wave: 'flute', breath: 1, vib: 14 },
  lead: { fn: 'lead', wave: 'reed', cut: 2400, breath: 0.6, vib: 18 },
  brassLead: { fn: 'brass', attack: 0.07, release: 0.5, bright: 1.3 },
  choirLead: { fn: 'choir', attack: 0.35, release: 1.2 },
};

// ------------------------------------------------------------------ scenes
export const SCENES = {
  // Dusk over the shattered world: slow D-dorian pads, a bell sings the motif, choir lifts the bridge.
  title: {
    bpm: 64, spb: 16, root: 50, scale: 'dorian', melScale: 'pentaMin', form: 'AABA', delaySteps: 6, gain: 1,
    prog: { A: [0, 3, 2, 6], B: [2, 6, 4, 3] },
    layers: [
      { name: 'pad', kind: 'pad', inst: 'pad', voices: 4, lo: 55, hi: 76, sevenths: true, level: 0.34, rev: 0.55, cutoff: 1500, lfo: [0.05, 650] },
      { name: 'sub', kind: 'seq', inst: 'sub', oct: -12, pattern: '0---------------', level: 0.12, gate: 1 },
      { name: 'bell', kind: 'melody', inst: 'bell', oct: 12, level: 0.53, rev: 0.6, dly: 0.32, hum: 0.012,
        phrases: {
          A: [...MOTIF, ...at(ANSWER, 8)],
          B: [...at(MOTIF, 0, 2), [8, 4, 1, 0.8], [9, 3, 1, 0.75], [10, 2, 1, 0.8], [11, 1, 1, 0.7], [12, 1, 4, 0.85]],
        } },
      { name: 'choir', kind: 'pad', inst: 'choir', voices: 3, lo: 60, hi: 76, level: 0.3, rev: 0.6, sections: 'B' },
      { name: 'sparkle', kind: 'gen', inst: 'glass', oct: 24, lo: 0, hi: 9, density: 0.16, level: 0.35, rev: 0.6, dly: 0.45, prio: 0 },
    ],
  },

  // Sandbox: gentle pentatonic ambience; follows the sky mood (day bright & busy, night sparse with choir).
  explore: {
    bpm: 80, spb: 16, root: 50, scale: 'dorian', melScale: 'pentaMin', form: 'AABA', delaySteps: 3, swing: 0.12, gain: 1,
    prog: { A: [0, 4, 6, 3], B: [2, 6, 0, 0] },
    moods: {
      day: { density: 1.0, bright: 1.35 }, dusk: { density: 0.75, bright: 1 }, night: { density: 0.45, bright: 0.65 },
      storm: { density: 0.55, bright: 0.8 }, ember: { density: 0.7, bright: 0.9 }, crimson: { density: 0.6, bright: 0.85 },
    },
    layers: [
      { name: 'pad', kind: 'pad', inst: 'pad', voices: 3, lo: 55, hi: 74, sevenths: true, level: 0.35, rev: 0.5, cutoff: 1200, lfo: [0.07, 500] },
      { name: 'sub', kind: 'seq', inst: 'sub', oct: -12, pattern: '0---------------', level: 0.1, gate: 1 },
      { name: 'pluck', kind: 'gen', inst: 'kalimba', oct: 12, lo: 0, hi: 10, density: 0.42, level: 0.63, rev: 0.45, dly: 0.35, prio: 0 },
      { name: 'flute', kind: 'melody', inst: 'flute', oct: 12, level: 0.34, rev: 0.45, dly: 0.25, sections: 'B', moods: ['day', 'dusk', 'ember', 'crimson'],
        phrases: { B: [...stretch(MOTIF, 1.5), [12, 2, 1, 0.7], [13, 1, 3, 0.75]] } },
      { name: 'choir', kind: 'pad', inst: 'choir', voices: 2, lo: 62, hi: 74, level: 0.25, rev: 0.6, moods: ['night', 'storm', 'dusk'] },
      { name: 'hand', kind: 'drum', on: 0.3, level: 0.28, rev: 0.25, taikoPitch: 1.6, hatF: 6000,
        drums: { taiko: 'x.......o.....g.', hat: '....g.......g.g.' } },
    ],
  },

  // Battle (PvE waves, online): 132 bpm; layers stack with intensity: pulse → drums → bass ostinato → lead → taiko.
  combat: {
    bpm: 132, spb: 16, root: 50, scale: 'aeolian', melScale: 'pentaMin', form: 'AABA', delaySteps: 3, gain: 1,
    prog: { A: [0, 5, 2, 6], B: [3, 5, 6, 4] },
    layers: [
      { name: 'pad', kind: 'pad', inst: 'warmPad', voices: 3, lo: 57, hi: 72, level: 0.22, rev: 0.4, cutoff: 900, lfo: [0.11, 350] },
      { name: 'pulse', kind: 'seq', inst: 'pulse', oct: 0, pattern: '0.4.2.4.0.4.2.4.', gate: 0.5, level: 0.7, dly: 0.22, cutI: 2.2, hum: 0.003 },
      { name: 'drums', kind: 'drum', on: 0.25, level: 0.57, rev: 0.12, hum: 0.003,
        drums: { kick: 'x.....x.x.......', snare: '....x.......x...', hat: '..x...x...x...x.' },
        fill: { kick: 'x.....x.x.....x.', snare: '....x...o.o.oxox', hat: '..x...x...x.....' } },
      { name: 'hats', kind: 'drum', on: 0.5, level: 1.0, hum: 0.002, drums: { hat: 'gg.ggg.ggg.ggg.g', ohat: '..............o.' } },
      { name: 'bass', kind: 'seq', inst: 'bass', oct: -12, on: 0.42, level: 0.42, hum: 0.002, pattern: 'a-.a.ae-d-.aa.f-' },
      { name: 'lead', kind: 'melody', inst: 'lead', oct: 12, on: 0.68, level: 0.3, rev: 0.32, dly: 0.28,
        phrases: {
          A: [...stretch(MOTIF, 0.5), ...at(stretch(MOTIF, 0.5), 4, 2), ...at(ANSWER, 8)],
          B: [...at(stretch(MOTIF, 0.5), 0, 3), ...at(stretch(MOTIF, 0.5), 4, 5), [8, 6, 2, 0.9], [10, 7, 2, 0.95], [12, 8, 1, 1], [13, 7, 1, 0.8], [14, 6, 2, 0.85]],
        } },
      { name: 'taiko', kind: 'drum', on: 0.84, level: 0.32, rev: 0.2, drums: { taiko: 'x.......x..x....' }, fill: { taiko: 'x.......x.x.x.xx' } },
    ],
  },

  // Colossus: 7/8 (2+2+3), low brass, taiko, choir. Phase 2: up a minor third, faster, the choir sings the motif.
  boss: {
    bpm: 138, spb: 14, root: 50, scale: 'phrygian', melScale: 'pentaMin', form: 'AABB', delaySteps: 4, gain: 1,
    prog: { A: [0, 0, 1, 0], B: [5, 6, 0, 1] },
    phases: { 2: { transpose: 3, bpm: 146 }, 3: { transpose: 5, bpm: 152 } },
    layers: [
      { name: 'brass', kind: 'pad', inst: 'brass', voices: 3, lo: 45, hi: 62, hits: 'x---x---x-----', level: 0.31, rev: 0.3 },
      { name: 'choir', kind: 'pad', inst: 'choir', voices: 3, lo: 57, hi: 74, level: 0.27, rev: 0.55 },
      { name: 'taiko', kind: 'drum', level: 0.31, rev: 0.2, drums: { taiko: 'x.......x.....' } },
      { name: 'taiko2', kind: 'drum', on: 0.4, level: 0.28, rev: 0.2, drums: { taiko: '....x.....o...' }, fill: { taiko: '..o.x.o...xox.' } },
      { name: 'bass', kind: 'seq', inst: 'bass', oct: -12, on: 0.3, level: 0.36, pattern: 'a-a-a-a-b-a-e-' },
      { name: 'drums', kind: 'drum', on: 0.5, level: 0.4, rev: 0.1, drums: { kick: 'x.......x.....', snare: '....x.......x.', hat: 'g.g.g.g.g.g.g.' } },
      { name: 'lead', kind: 'melody', inst: 'brassLead', oct: 12, on: 0.6, level: 0.42, rev: 0.35,
        phrases: {
          A: [[0, 0, 2, 0.9], [2, 4, 1.5, 0.85], [3.5, 3, 1.5, 0.85], [5, 5, 3.5, 1], [8.5, 4, 5.5, 0.9]],
          B: invert([[0, 0, 2, 0.9], [2, 4, 1.5, 0.85], [3.5, 3, 1.5, 0.85], [5, 5, 3.5, 1], [8.5, 4, 5.5, 0.9]], 4),
        } },
      { name: 'choirLead', kind: 'melody', inst: 'choirLead', oct: 12, phase: 2, level: 0.32, rev: 0.6,
        phrases: { A: stretch(MOTIF, 14 / 8) } },
    ],
  },

  // Duel: a trembling pedal and a ticking clock; frantic drums, bass and an inverted motif as it heats up.
  duel: {
    bpm: 112, spb: 16, root: 50, scale: 'harmonic', melScale: 'pentaMin', form: 'AABA', delaySteps: 3, gain: 1,
    prog: { A: [0, 0, 5, 4], B: [3, 3, 5, 4] },
    layers: [
      { name: 'pedal', kind: 'seq', inst: 'trem', oct: -12, pattern: '0---------------', gate: 1, level: 0.36, rate: 9 },
      { name: 'trem', kind: 'pad', inst: 'trem', voices: 3, lo: 57, hi: 72, level: 0.21, rev: 0.35, rate: 12 },
      { name: 'tick', kind: 'drum', level: 0.42, off: 0.7, hatF: 9000, drums: { hat: 'x...o...x...o...' } },
      { name: 'heart', kind: 'drum', on: 0.18, off: 0.72, level: 0.62, kickLo: 40, drums: { kick: 'x..o............' } },
      { name: 'taiko', kind: 'drum', on: 0.42, level: 0.37, rev: 0.2, drums: { taiko: '........x.....o.' } },
      { name: 'bass', kind: 'seq', inst: 'bass', oct: -12, on: 0.52, level: 0.42, pattern: 'a.aaa.aab.aaa.ae' },
      { name: 'drums', kind: 'drum', on: 0.62, level: 0.48, drums: { kick: 'x..x..x...x..x..', snare: '....x.......x..o', hat: 'x.g.x.g.x.g.x.gg' },
        fill: { kick: 'x..x..x...x.....', snare: '....x...o.oxoxox', hat: 'x.g.x.g.x.......' } },
      { name: 'lead', kind: 'melody', inst: 'lead', oct: 12, on: 0.74, level: 0.33, rev: 0.3, dly: 0.25,
        phrases: {
          A: [...clip(invert(stretch(MOTIF, 0.5), 4), 0.8), ...at(clip(invert(stretch(MOTIF, 0.5), 4), 0.8), 4, -1),
            [8, 7, 1, 0.9], [9, 6, 1, 0.85], [10, 5, 1, 0.85], [11, 4, 1, 0.8], [12, 4, 3, 0.95]],
        } },
    ],
  },

  // 修練場: light and playful, D major, the motif bounces on flute.
  tutorial: {
    bpm: 104, spb: 16, root: 50, scale: 'ionian', melScale: 'pentaMaj', form: 'AABA', delaySteps: 3, swing: 0.14, gain: 1,
    prog: { A: [0, 4, 5, 3], B: [3, 0, 1, 4] },
    layers: [
      { name: 'pad', kind: 'pad', inst: 'warmPad', voices: 3, lo: 57, hi: 74, level: 0.26, rev: 0.4, cutoff: 1600, lfo: [0.1, 500] },
      { name: 'bass', kind: 'seq', inst: 'pluckBass', oct: -12, pattern: '0...2...0...4.2.', gate: 0.6, level: 0.64 },
      { name: 'arp', kind: 'seq', inst: 'kalimba', oct: 12, pattern: '0..2..4.2..1..2.', level: 0.35, rev: 0.35, dly: 0.25, prio: 0 },
      { name: 'shaker', kind: 'drum', level: 0.28, hatF: 8000, drums: { kick: 'x.......x.......', hat: 'g.o.g.o.g.o.g.oo' } },
      { name: 'flute', kind: 'melody', inst: 'flute', oct: 12, level: 0.4, rev: 0.4, dly: 0.25,
        phrases: {
          A: [...clip(MOTIF, 0.6), ...at(clip(ANSWER, 0.7), 8, 2)],
          B: [...clip(at(stretch(MOTIF, 0.5), 0, 3), 0.6), ...clip(at(stretch(MOTIF, 0.5), 4, 0), 0.6), [8, 4, 1, 0.8], [9, 5, 1, 0.8], [10, 6, 1, 0.85], [11, 7, 3, 0.9]],
        } },
    ],
  },
};

/** Scene aliases (mode ids / alternative names → scene). */
export const SCENE_ALIASES = { sandbox: 'explore', pve: 'combat', online: 'combat', menu: 'title', training: 'tutorial', challenge: 'combat' };
/** Stinger names (implemented in musicEngine). */
export const STINGERS = ['wave', 'kill', 'victory', 'defeat', 'unlock', 'rankup', 'slowmo'];
