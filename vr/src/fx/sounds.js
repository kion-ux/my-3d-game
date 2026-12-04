// Procedural sound designs (pure data + DSP; no files). Each entry renders a mono Float32Array once
// (cached by Audio.js). Fields: dur (s), loop (seamless loop length when set), gen(L, s) where L = layer
// helpers bound to the output buffer and s = variant seed, vol (relative mix level), prio (0 low .. 3 high,
// voice stealing), cool (per-name cooldown s), vary (random pitch ± fraction), ref (PannerNode refDistance m),
// hrtf (HRTF panning), variants (number of differently-seeded renders picked at random).
import { noise, tone, crackle, pings, softclip, normalize, echo, loopify, fadeOut, makeRng } from './dsp.js';

export const SAMPLE_RATE = 32000;

// ------------------------------------------------------------------------------------------ designs
export const SOUNDS = {
  // ---------------------------------------------------------------- spells
  fireball_cast: { dur: 0.75, vol: 0.85, prio: 2, vary: 0.05, gen(L) {
    L.N({ filter: 'bp', f0: 250, f1: 2400, q: 1.2, a: 0.03, d: 0.22, gain: 0.8, color: 'pink' });   // whoosh up
    L.T({ f0: 150, f1: 55, a: 0.004, d: 0.16, gain: 0.9 });                                          // fwump
    L.N({ color: 'brown', f0: 1100, f1: 300, a: 0.01, d: 0.28, gain: 0.7 });                         // roar body
    L.C({ dur: 0.6, rate: 70, f0: 2600, q: 1.5, d: 0.25, gain: 0.35 });                              // ignition crackle
  } },
  fireball_fly: { dur: 2.0, loop: 1.6, vol: 0.55, prio: 1, vary: 0.06, ref: 3, hrtf: true, gen(L) {
    L.N({ color: 'brown', f0: 700, q: 0.8, d: 0, a: 0.001, gain: 1, am: 7.5, amDepth: 0.3 });
    L.N({ filter: 'bp', f0: 1800, q: 1.4, d: 0, gain: 0.3, am: 11.25, amDepth: 0.6, seed: 5 });
    L.C({ rate: 25, f0: 3000, d: 0, gain: 0.35, seed: 8 });
  } },
  explosion_small: { dur: 1.3, vol: 1.0, prio: 3, vary: 0.07, ref: 6, cool: 0.04, gen(L) {
    L.N({ filter: 'hp', f0: 2000, a: 0.0005, d: 0.012, gain: 1.1 });                                 // crack
    L.N({ f0: 4500, f1: 250, dur: 0.9, a: 0.002, d: 0.2, gain: 1.2, seed: 3 });                     // body
    L.T({ f0: 100, f1: 36, a: 0.002, d: 0.24, gain: 1.2 });                                         // sub thump
    L.N({ color: 'brown', f0: 420, a: 0.02, d: 0.45, gain: 0.7, am: 9, amDepth: 0.3, seed: 4 });     // rumble
    L.C({ t0: 0.05, dur: 0.9, rate: 70, f0: 2200, q: 1.5, d: 0.25, gain: 0.45 });                    // debris
    L.clip(1.6);
  } },
  explosion_big: { dur: 3.2, vol: 1.0, prio: 3, vary: 0.05, ref: 12, cool: 0.05, gen(L) {
    L.N({ filter: 'hp', f0: 1500, a: 0.0005, d: 0.02, gain: 1.1 });
    L.N({ f0: 3200, f1: 140, dur: 1.8, a: 0.003, d: 0.55, gain: 1.3, seed: 3 });
    L.T({ f0: 72, f1: 24, a: 0.003, d: 0.9, gain: 1.4 });
    L.N({ color: 'brown', f0: 230, a: 0.05, d: 1.2, gain: 1.0, am: 7, amDepth: 0.35, seed: 4 });
    L.C({ t0: 0.1, dur: 2.6, rate: 45, f0: 1800, q: 1.2, d: 0.7, gain: 0.5 });
    L.N({ t0: 0.38, f0: 700, a: 0.01, d: 0.35, gain: 0.4, seed: 9 });                                // far reflection
    L.clip(2.0);
  } },
  lightning: { dur: 2.2, vol: 0.95, prio: 3, vary: 0.06, ref: 8, cool: 0.05, gen(L, s) {
    L.N({ filter: 'hp', f0: 3000, a: 0.0003, d: 0.006, gain: 1.3, seed: s + 1 });                   // crack
    L.N({ filter: 'bp', f0: 5000, q: 0.8, a: 0.001, d: 0.04, gain: 0.7, seed: s + 2 });
    L.T({ dur: 0.35, wave: 'saw', f0: 120, jitter: 0.35, lp: 2600, lpq: 1.2, a: 0.002, d: 0.12, gain: 0.55, am: 37, amDepth: 0.8 });   // arc buzz
    L.C({ dur: 0.4, rate: 420, f0: 4200, q: 0.9, d: 0.12, gain: 0.5, seed: s + 3 });                 // sizzle
    L.N({ t0: 0.08, color: 'brown', f0: 320, f1: 110, a: 0.12, d: 0.8, gain: 1.0, am: 5.5, amDepth: 0.55, seed: s + 4 });   // thunder roll
    L.clip(1.3);
  } },
  frost_loop: { dur: 2.4, loop: 2.0, vol: 0.45, prio: 1, vary: 0.04, gen(L) {
    L.N({ filter: 'bp', f0: 7000, q: 1.2, d: 0, gain: 0.35, am: 3, amDepth: 0.4 });
    L.N({ filter: 'hp', f0: 3500, d: 0, gain: 0.14, seed: 3 });
    L.P({ dur: 2.3, count: 22, fmin: 2500, fmax: 6500, decay: 0.07, gain: 0.22, cluster: 1 });
    L.N({ color: 'pink', filter: 'bp', f0: 520, q: 0.7, d: 0, gain: 0.25, am: 0.5, amDepth: 0.5, seed: 5 });
  } },
  ice_crack: { dur: 0.75, vol: 0.8, prio: 2, vary: 0.08, variants: 2, gen(L, s) {
    for (const t0 of [0, 0.028, 0.065, 0.11]) L.N({ t0, dur: 0.05, filter: 'hp', f0: 2500, a: 0.0002, d: 0.004, gain: 1, seed: s + t0 * 1000 });
    L.P({ dur: 0.25, count: 7, fmin: 2000, fmax: 5500, decay: 0.11, gain: 0.5, seed: s + 7 });
    L.T({ f0: 1300, f1: 600, a: 0.001, d: 0.05, gain: 0.3 });
    L.N({ filter: 'bp', f0: 3200, q: 1, a: 0.002, d: 0.15, gain: 0.3, seed: s + 9 });
  } },
  gust: { dur: 1.1, vol: 0.8, prio: 2, vary: 0.08, gen(L) {
    L.N({ color: 'pink', filter: 'bp', f0: 380, fmid: 1300, f1: 520, q: 1.4, a: 0.25, ap: 1.6, d: 0.3, gain: 1.2, am: 13, amDepth: 0.22 });
    L.N({ filter: 'hp', f0: 2600, a: 0.2, d: 0.25, gain: 0.25, seed: 4 });
    L.N({ color: 'brown', f0: 260, a: 0.15, d: 0.35, gain: 0.5, seed: 6 });
  } },
  slash: { dur: 0.42, vol: 0.75, prio: 2, vary: 0.1, cool: 0.03, gen(L) {
    L.N({ filter: 'bp', f0: 900, f1: 5200, q: 2, a: 0.025, ap: 2, d: 0.07, gain: 1.1 });
    L.N({ filter: 'hp', f0: 4200, a: 0.01, d: 0.05, gain: 0.4, seed: 4 });
    L.T({ f0: 3400, a: 0.01, d: 0.1, gain: 0.08 }); L.T({ f0: 5150, a: 0.01, d: 0.07, gain: 0.05 });
  } },
  rift_whoosh: { dur: 1.1, vol: 0.95, prio: 3, vary: 0.05, gen(L) {
    L.N({ filter: 'bp', f0: 3800, f1: 280, q: 3, a: 0.03, d: 0.3, gain: 1.0 });
    L.T({ wave: 'saw', f0: 270, f1: 105, uni: 22, lp: 2200, lp1: 500, a: 0.02, d: 0.32, gain: 0.45 });
    L.T({ f0: 85, f1: 38, a: 0.02, d: 0.38, gain: 0.75 });
    L.N({ filter: 'hp', f0: 6000, a: 0.002, d: 0.05, gain: 0.35, seed: 6 });
    L.echo(0.09, 0.25);
  } },
  earth_rumble: { dur: 1.9, vol: 0.95, prio: 2, vary: 0.06, ref: 6, gen(L) {
    L.N({ color: 'brown', f0: 190, a: 0.1, d: 0.8, gain: 1.3, am: 14, amDepth: 0.45 });
    L.C({ rate: 55, f0: 900, q: 1, d: 0.7, a: 0.05, gain: 0.55 });
    L.T({ f0: 48, a: 0.1, d: 0.9, gain: 0.7, vib: 3, vibDepth: 0.06 });
    L.N({ filter: 'bp', f0: 600, q: 0.8, a: 0.02, d: 0.12, gain: 0.35, seed: 3 });
    L.clip(1.4);
  } },
  // ---------------------------------------------------------------- material impacts
  stone_hit: { dur: 0.35, vol: 0.75, prio: 1, vary: 0.1, cool: 0.03, variants: 3, gen(L, s) {
    L.N({ filter: 'bp', f0: 2000 + s % 7 * 150, q: 1.5, a: 0.0003, d: 0.012, gain: 0.9, seed: s });
    L.N({ f0: 1300, a: 0.0005, d: 0.045, gain: 1.0, seed: s + 1 });
    L.T({ f0: 230 + s % 5 * 15, f1: 150, a: 0.001, d: 0.06, gain: 0.55 });
    L.T({ wave: 'tri', f0: 1150 + s % 3 * 90, a: 0.001, d: 0.03, gain: 0.14 });
  } },
  wood_hit: { dur: 0.3, vol: 0.7, prio: 1, vary: 0.1, cool: 0.03, variants: 3, gen(L, s) {
    L.T({ f0: 520 + s % 4 * 30, f1: 470, a: 0.001, d: 0.05, gain: 0.6 });
    L.T({ f0: 310 + s % 3 * 20, a: 0.001, d: 0.08, gain: 0.5 });
    L.N({ filter: 'bp', f0: 1200, q: 2, a: 0.0003, d: 0.015, gain: 0.8, seed: s });
    L.N({ f0: 600, a: 0.001, d: 0.04, gain: 0.35, seed: s + 1 });
  } },
  stone_break: { dur: 1.1, vol: 0.9, prio: 2, vary: 0.08, cool: 0.04, variants: 2, gen(L, s) {
    const r = makeRng(s + 11);
    for (let k = 0; k < 6; k++) {
      const t0 = Math.pow(r(), 1.6) * 0.38;
      L.N({ t0, dur: 0.12, filter: 'bp', f0: 1400 + r() * 1800, q: 1.4, a: 0.0003, d: 0.015, gain: 0.8, seed: s + k });
      L.N({ t0, dur: 0.15, f0: 900, a: 0.0005, d: 0.04, gain: 0.7, seed: s + k + 20 });
    }
    L.C({ dur: 0.9, rate: 120, f0: 1500, q: 0.8, d: 0.3, gain: 0.6, seed: s + 3 });
    L.T({ f0: 125, f1: 60, a: 0.002, d: 0.2, gain: 0.7 });
    L.N({ color: 'brown', f0: 420, a: 0.01, d: 0.4, gain: 0.5, seed: s + 5 });
    L.clip(1.3);
  } },
  wood_break: { dur: 0.95, vol: 0.85, prio: 2, vary: 0.08, cool: 0.04, variants: 2, gen(L, s) {
    L.N({ filter: 'hp', f0: 1800, a: 0.0003, d: 0.01, gain: 1.1, seed: s });
    L.C({ dur: 0.55, rate: 230, f0: 3000, q: 1.5, d: 0.15, gain: 0.75, seed: s + 1 });
    L.T({ wave: 'saw', f0: 185, f1: 120, lp: 900, a: 0.005, d: 0.12, gain: 0.32, jitter: 0.08 });
    L.T({ f0: 300, f1: 250, a: 0.001, d: 0.1, gain: 0.45 });
    L.N({ f0: 800, a: 0.002, d: 0.2, gain: 0.45, seed: s + 2 });
    L.clip(2.2);
  } },
  glass_break: { dur: 1.3, vol: 0.85, prio: 2, vary: 0.07, cool: 0.04, gen(L) {
    L.N({ filter: 'hp', f0: 4000, a: 0.0002, d: 0.01, gain: 1.1 });
    L.P({ dur: 0.85, count: 30, fmin: 2500, fmax: 9000, decay: 0.14, gain: 0.42, cluster: 2 });
    L.N({ filter: 'hp', f0: 5000, a: 0.002, d: 0.25, gain: 0.4, seed: 3 });
    L.T({ f0: 1850, a: 0.001, d: 0.3, gain: 0.1 });
  } },
  fire_loop: { dur: 2.4, loop: 2.0, vol: 0.55, prio: 1, vary: 0.05, ref: 3, gen(L) {
    L.N({ color: 'brown', f0: 520, d: 0, gain: 0.85, am: 4, amDepth: 0.3 });
    L.N({ color: 'pink', filter: 'bp', f0: 1200, q: 0.8, d: 0, gain: 0.25, am: 9, amDepth: 0.5, seed: 4 });
    L.C({ rate: 18, f0: 2600, q: 1.2, d: 0, click: 0.005, gain: 0.6, seed: 5 });
    L.C({ rate: 90, f0: 5200, q: 1, d: 0, gain: 0.15, seed: 6 });
  } },
  splash: { dur: 0.95, vol: 0.8, prio: 2, vary: 0.1, cool: 0.04, variants: 2, gen(L, s) {
    L.N({ filter: 'bp', f0: 1600, f1: 650, q: 0.9, a: 0.003, d: 0.12, gain: 1.1, seed: s });
    const r = makeRng(s + 3);
    for (let k = 0; k < 7; k++) { const f = 380 + r() * 600; L.T({ t0: 0.02 + r() * 0.4, dur: 0.07, f0: f, f1: f * 1.7, a: 0.002, d: 0.03, gain: 0.22 }); }
    L.N({ t0: 0.04, filter: 'hp', f0: 3000, a: 0.01, d: 0.3, gain: 0.32, seed: s + 1 });
    L.T({ f0: 130, f1: 70, a: 0.002, d: 0.07, gain: 0.45 });
  } },
  // ---------------------------------------------------------------- UI
  ui_click: { dur: 0.08, vol: 0.5, prio: 3, vary: 0.02, cool: 0.02, gen(L) {
    L.T({ f0: 2100, f1: 1700, a: 0.0005, d: 0.012, gain: 0.6 });
    L.N({ filter: 'hp', f0: 3000, a: 0.0002, d: 0.003, gain: 0.4 });
    L.T({ f0: 820, a: 0.0005, d: 0.02, gain: 0.25 });
  } },
  ui_hover: { dur: 0.1, vol: 0.3, prio: 2, vary: 0.02, cool: 0.04, gen(L) {
    L.T({ f0: 900, f1: 1180, a: 0.004, d: 0.03, gain: 0.5 });
  } },
  ui_open: { dur: 0.6, vol: 0.5, prio: 3, vary: 0, cool: 0.1, gen(L) {
    L.T({ f0: 660, a: 0.003, d: 0.12, gain: 0.5, fmRatio: 2, fmIndex: 1.5, fmDecay: 0.1 });
    L.T({ t0: 0.07, f0: 990, a: 0.003, d: 0.18, gain: 0.45, fmRatio: 2, fmIndex: 1.2, fmDecay: 0.1 });
    L.T({ t0: 0.14, f0: 1320, a: 0.003, d: 0.25, gain: 0.3 });
  } },
  // ---------------------------------------------------------------- player / creatures
  hurt: { dur: 0.45, vol: 0.85, prio: 3, vary: 0.08, cool: 0.08, gen(L) {
    L.N({ f0: 900, a: 0.001, d: 0.06, gain: 0.9 });
    L.T({ wave: 'square', f0: 165, f1: 80, lp: 700, a: 0.003, d: 0.14, gain: 0.5 });
    L.T({ f0: 92, a: 0.002, d: 0.12, gain: 0.65 });
    L.N({ filter: 'bp', f0: 2400, q: 2, a: 0.001, d: 0.02, gain: 0.3, seed: 3 });
  } },
  death: { dur: 2.0, vol: 0.85, prio: 3, vary: 0, cool: 0.5, gen(L) {
    L.T({ wave: 'saw', f0: 330, f1: 60, uni: 15, lp: 1400, lp1: 200, a: 0.02, d: 0.7, gain: 0.6 });
    L.T({ f0: 112, f1: 40, a: 0.01, d: 0.8, gain: 0.65 });
    L.N({ color: 'brown', f0: 320, a: 0.05, d: 0.8, gain: 0.35 });
    L.echo(0.23, 0.3);
  } },
  spawn: { dur: 1.1, vol: 0.7, prio: 2, vary: 0.04, gen(L) {
    L.N({ filter: 'bp', f0: 800, f1: 5200, q: 1.5, a: 0.5, ap: 2, d: 0.18, gain: 0.4 });
    [523, 784, 1046, 1568].forEach((f, k) => L.T({ t0: k * 0.08, f0: f, a: 0.003, d: 0.28, gain: 0.3, fmRatio: 3.5, fmIndex: 1, fmDecay: 0.15 }));
    L.T({ f0: 80, f1: 170, a: 0.4, ap: 2, d: 0.25, gain: 0.35 });
    L.echo(0.11, 0.3);
  } },
  whoosh: { dur: 0.55, vol: 0.7, prio: 1, vary: 0.12, cool: 0.03, gen(L) {
    L.N({ color: 'pink', filter: 'bp', f0: 450, fmid: 1700, f1: 700, q: 1.5, a: 0.12, ap: 1.8, d: 0.12, gain: 1.2 });
    L.N({ filter: 'hp', f0: 3000, a: 0.1, d: 0.08, gain: 0.2, seed: 3 });
  } },
  tk_grab: { dur: 0.5, vol: 0.6, prio: 2, vary: 0.05, cool: 0.05, gen(L) {
    L.T({ f0: 180, f1: 320, a: 0.01, d: 0.15, gain: 0.6, am: 18, amDepth: 0.4 });
    L.N({ filter: 'bp', f0: 900, q: 2, a: 0.005, d: 0.1, gain: 0.3 });
    L.T({ f0: 640, f1: 920, a: 0.005, d: 0.08, gain: 0.16 });
  } },
  tk_throw: { dur: 0.55, vol: 0.7, prio: 2, vary: 0.06, cool: 0.05, gen(L) {
    L.N({ filter: 'bp', f0: 300, f1: 3600, q: 1.5, a: 0.015, ap: 1.5, d: 0.15, gain: 1.0 });
    L.T({ f0: 220, f1: 900, a: 0.005, d: 0.12, gain: 0.35 });
    L.N({ color: 'brown', f0: 300, a: 0.01, d: 0.1, gain: 0.4, seed: 4 });
  } },
  boss_roar: { dur: 2.6, vol: 1.0, prio: 3, vary: 0.04, ref: 14, hrtf: true, cool: 0.5, gen(L) { L.roar(); L.clip(2.5); } },
  boss_stomp: { dur: 1.9, vol: 1.0, prio: 3, vary: 0.05, ref: 14, cool: 0.1, gen(L) {
    L.T({ f0: 58, f1: 22, a: 0.002, d: 0.6, gain: 1.5 });
    L.N({ color: 'brown', f0: 260, a: 0.005, d: 0.7, gain: 1.1, seed: 2 });
    L.N({ f0: 2600, a: 0.0005, d: 0.03, gain: 0.9, seed: 3 });
    L.C({ t0: 0.05, dur: 1.6, rate: 40, f0: 1200, q: 1, d: 0.6, gain: 0.55 });
    L.clip(2.2);
  } },
  golem_step: { dur: 0.45, vol: 0.75, prio: 1, vary: 0.08, ref: 5, cool: 0.06, variants: 3, gen(L, s) {
    L.T({ f0: 88 + s % 3 * 6, f1: 52, a: 0.002, d: 0.1, gain: 1.0 });
    L.N({ f0: 700, a: 0.001, d: 0.06, gain: 0.85, seed: s });
    L.C({ dur: 0.16, rate: 130, f0: 1500, d: 0.06, gain: 0.35, seed: s + 1 });
    L.N({ filter: 'bp', f0: 2000, q: 1.2, a: 0.0003, d: 0.01, gain: 0.3, seed: s + 2 });
  } },
  wisp_hum: { dur: 2.4, loop: 2.0, vol: 0.4, prio: 1, vary: 0.08, ref: 3, gen(L) {
    L.T({ f0: 220, d: 0, gain: 0.35, am: 6.5, amDepth: 0.35 });
    L.T({ f0: 221.5, d: 0, gain: 0.3, phase: 0.3 });
    L.T({ wave: 'tri', f0: 110, d: 0, gain: 0.15 });
    L.N({ filter: 'bp', f0: 1500, q: 1, d: 0, gain: 0.16, am: 13, amDepth: 0.6, seed: 4 });
    L.C({ rate: 10, f0: 2800, d: 0, gain: 0.25, seed: 7 });
  } },
  meteor_fall: { dur: 2.0, vol: 1.0, prio: 3, vary: 0.03, ref: 16, hrtf: true, gen(L) {
    L.N({ filter: 'bp', f0: 180, f1: 1500, q: 1.2, a: 1.75, ap: 2.2, d: 0.08, gain: 1.1 });
    L.N({ color: 'brown', f0: 420, a: 1.7, ap: 1.6, d: 0.12, gain: 0.9, am: 12, amDepth: 0.3, seed: 3 });
    L.T({ wave: 'saw', f0: 85, f1: 170, lp: 650, a: 1.6, ap: 2, d: 0.15, gain: 0.35 });
    L.C({ rate: 70, f0: 3000, a: 1.5, ap: 2, d: 0.2, gain: 0.35 });
    L.clip(1.4);
  } },
  gravity_hum: { dur: 2.4, loop: 2.0, vol: 0.6, prio: 2, vary: 0.03, ref: 5, gen(L) {
    L.T({ f0: 50, d: 0, gain: 0.85, am: 2, amDepth: 0.55 });
    L.T({ f0: 75, d: 0, gain: 0.4 });
    L.N({ color: 'pink', filter: 'bp', f0: 380, q: 2, d: 0, gain: 0.3, am: 0.5, amDepth: 0.7 });
    L.T({ f0: 300, d: 0, gain: 0.05, vib: 2, vibDepth: 0.02 });
  } },
  ward_block: { dur: 0.8, vol: 0.8, prio: 2, vary: 0.05, cool: 0.04, gen(L) {
    L.T({ f0: 520, a: 0.001, d: 0.42, gain: 0.7, fmRatio: 1.41, fmIndex: 3, fmDecay: 0.18 });
    L.T({ f0: 1040, a: 0.001, d: 0.2, gain: 0.2 });
    L.N({ filter: 'bp', f0: 2500, q: 1, a: 0.0003, d: 0.02, gain: 0.6 });
    L.T({ f0: 135, f1: 90, a: 0.001, d: 0.08, gain: 0.5 });
  } },
  parry: { dur: 1.1, vol: 0.85, prio: 3, vary: 0.03, cool: 0.05, gen(L) {
    L.T({ f0: 1320, a: 0.001, d: 0.5, gain: 0.5, fmRatio: 2.76, fmIndex: 1.2, fmDecay: 0.2 });
    L.T({ t0: 0.02, f0: 1980, a: 0.001, d: 0.45, gain: 0.35 });
    L.N({ filter: 'hp', f0: 5000, a: 0.0003, d: 0.03, gain: 0.5 });
    L.P({ dur: 0.45, count: 9, fmin: 3000, fmax: 7500, decay: 0.15, gain: 0.2 });
    L.echo(0.13, 0.25);
  } },
  charge_loop: { dur: 1.9, loop: 1.5, vol: 0.45, prio: 2, vary: 0.02, gen(L) {
    L.T({ wave: 'saw', f0: 110, lp: 820, lpq: 2, d: 0, gain: 0.4, am: 8, amDepth: 0.3 });
    L.T({ wave: 'saw', f0: 112, lp: 820, d: 0, gain: 0.3 });
    L.C({ rate: 30, f0: 6000, d: 0, gain: 0.18, seed: 3 });
    L.N({ filter: 'bp', f0: 3000, q: 3, d: 0, gain: 0.12, seed: 4 });
  } },
  // ---------------------------------------------------------------- game flow
  victory: { dur: 2.6, vol: 0.75, prio: 3, vary: 0, cool: 1, gen(L) {
    [523.25, 659.25, 783.99, 1046.5].forEach((f, k) => { L.T({ t0: k * 0.12, f0: f, wave: 'tri', a: 0.004, d: 0.3, gain: 0.35 }); L.T({ t0: k * 0.12, f0: f * 2, a: 0.004, d: 0.15, gain: 0.08 }); });
    [523.25, 659.25, 783.99, 1046.5].forEach((f) => L.T({ t0: 0.55, f0: f, wave: 'tri', a: 0.02, d: 1.0, gain: 0.25, vib: 5, vibDepth: 0.004 }));
    L.P({ t0: 0.5, dur: 1.2, count: 14, fmin: 2000, fmax: 5000, decay: 0.12, gain: 0.08, cluster: 1 });
    L.echo(0.18, 0.25);
  } },
  defeat: { dur: 2.6, vol: 0.75, prio: 3, vary: 0, cool: 1, gen(L) {
    [440, 349.23, 293.66].forEach((f, k) => L.T({ t0: k * 0.35, f0: f, wave: 'tri', lp: 1800, a: 0.01, d: 0.45, gain: 0.4 }));
    [293.66, 349.23, 220].forEach((f) => L.T({ t0: 1.05, f0: f, wave: 'tri', lp: 1200, a: 0.05, d: 0.9, gain: 0.28 }));
    L.T({ t0: 1.05, f0: 73.4, a: 0.05, d: 0.9, gain: 0.3 });
    L.echo(0.21, 0.25);
  } },
  wave_start: { dur: 1.7, vol: 0.8, prio: 3, vary: 0, cool: 1, gen(L) {
    L.T({ wave: 'saw', f0: 196, uni: 10, lp: 1500, lpq: 1.2, a: 0.08, d: 0.3, gain: 0.45 });
    L.T({ t0: 0.4, wave: 'saw', f0: 261.6, uni: 10, lp: 1700, lpq: 1.2, a: 0.05, d: 0.6, gain: 0.5, vib: 5, vibDepth: 0.006 });
    L.T({ f0: 72, f1: 45, a: 0.002, d: 0.15, gain: 0.7 }); L.T({ t0: 0.4, f0: 72, f1: 45, a: 0.002, d: 0.15, gain: 0.7 });
    L.echo(0.2, 0.3);
  } },
  heartbeat: { dur: 0.9, vol: 0.8, prio: 2, vary: 0, cool: 0.3, gen(L) {
    L.T({ f0: 62, f1: 42, a: 0.004, d: 0.07, gain: 1.0 }); L.N({ f0: 200, a: 0.003, d: 0.05, gain: 0.5 });
    L.T({ t0: 0.22, f0: 54, f1: 38, a: 0.004, d: 0.09, gain: 0.8 });
  } },
  footstep: { dur: 0.2, vol: 0.4, prio: 0, vary: 0.12, ref: 2, cool: 0.09, variants: 4, gen(L, s) {
    L.N({ f0: 1300 + s % 4 * 150, a: 0.002, d: 0.03, gain: 0.85, seed: s });
    L.N({ filter: 'bp', f0: 3000, q: 1, a: 0.001, d: 0.008, gain: 0.25, seed: s + 1 });
    L.T({ f0: 110, a: 0.002, d: 0.03, gain: 0.3 });
    L.C({ dur: 0.07, rate: 300, f0: 4000, d: 0.03, gain: 0.15, seed: s + 2 });
  } },
  jump: { dur: 0.3, vol: 0.45, prio: 1, vary: 0.08, cool: 0.1, gen(L) {
    L.N({ color: 'pink', filter: 'bp', f0: 600, f1: 1500, q: 1.2, a: 0.03, d: 0.08, gain: 0.8 });
    L.T({ f0: 300, f1: 500, a: 0.005, d: 0.05, gain: 0.12 });
  } },
  land: { dur: 0.35, vol: 0.6, prio: 1, vary: 0.08, cool: 0.1, gen(L) {
    L.T({ f0: 92, f1: 58, a: 0.002, d: 0.08, gain: 0.85 }); L.N({ f0: 900, a: 0.001, d: 0.06, gain: 0.8 });
    L.C({ dur: 0.1, rate: 200, f0: 2500, d: 0.05, gain: 0.2 });
  } },
  punch: { dur: 0.3, vol: 0.8, prio: 2, vary: 0.1, cool: 0.03, variants: 3, gen(L, s) {
    L.N({ f0: 2500, a: 0.0003, d: 0.02, gain: 1.0, seed: s });
    L.T({ f0: 135 + s % 3 * 10, f1: 80, a: 0.001, d: 0.07, gain: 0.85 });
    L.N({ filter: 'bp', f0: 1500, q: 1, a: 0.001, d: 0.03, gain: 0.4, seed: s + 1 });
    L.clip(1.5);
  } },
  summon: { dur: 1.9, vol: 0.85, prio: 3, vary: 0.02, cool: 0.3, gen(L) {
    L.T({ f0: 40, f1: 82, a: 0.6, ap: 1.5, d: 0.5, gain: 0.85 });
    [220, 277.2, 329.6].forEach((f, k) => L.T({ wave: 'saw', f0: f, uni: 14, lp: 950, lpq: 2.5, a: 0.5, d: 0.7, gain: 0.22, vib: 4.5 + k, vibDepth: 0.005 }));
    L.C({ rate: 80, f0: 900, a: 0.3, d: 0.6, gain: 0.35 });
    L.N({ filter: 'bp', f0: 300, f1: 2200, q: 1.3, a: 0.8, ap: 2, d: 0.3, gain: 0.3 });
    L.echo(0.17, 0.3);
  } },
  // ---------------------------------------------------------------- weapons, items, tools (lead additions)
  sword_swing: { dur: 0.38, vol: 0.7, prio: 2, vary: 0.1, cool: 0.04, gen(L) {
    L.N({ filter: 'bp', f0: 1200, f1: 3800, q: 3, a: 0.03, ap: 2, d: 0.07, gain: 1.2 });
    L.N({ filter: 'bp', f0: 600, f1: 1400, q: 1.2, a: 0.03, d: 0.06, gain: 0.35, seed: 3 });
    L.T({ f0: 2600, a: 0.02, d: 0.06, gain: 0.07 });
  } },
  sword_hit: { dur: 0.8, vol: 0.85, prio: 2, vary: 0.08, cool: 0.03, variants: 2, gen(L, s) {
    L.T({ f0: 880 + s % 2 * 70, a: 0.0005, d: 0.34, gain: 0.6, fmRatio: 1.47, fmIndex: 4, fmDecay: 0.12 });
    L.T({ f0: 2240, a: 0.0005, d: 0.2, gain: 0.25 }); L.T({ f0: 3610, a: 0.0005, d: 0.12, gain: 0.15 });
    L.N({ filter: 'hp', f0: 3000, a: 0.0002, d: 0.015, gain: 0.8, seed: s });
    L.N({ f0: 1500, a: 0.0005, d: 0.03, gain: 0.45, seed: s + 1 });
  } },
  bow_draw: { dur: 0.85, vol: 0.55, prio: 1, vary: 0.05, cool: 0.2, gen(L) {
    L.T({ wave: 'saw', f0: 82, f1: 98, lp: 520, lpq: 2, a: 0.12, d: 0.45, gain: 0.45, am: 31, amDepth: 0.6, jitter: 0.04 });
    L.N({ filter: 'bp', f0: 2400, f1: 3200, q: 3, a: 0.25, d: 0.3, gain: 0.15 });
  } },
  bow_release: { dur: 0.5, vol: 0.75, prio: 2, vary: 0.06, cool: 0.05, gen(L) {
    L.T({ wave: 'tri', f0: 145, f1: 118, a: 0.001, d: 0.17, gain: 0.8, vib: 9, vibDepth: 0.025 });
    L.T({ f0: 290, a: 0.001, d: 0.09, gain: 0.3 });
    L.N({ filter: 'hp', f0: 2000, a: 0.0003, d: 0.02, gain: 0.55 });
    L.N({ filter: 'bp', f0: 1800, f1: 3000, q: 2, a: 0.02, d: 0.07, gain: 0.45, seed: 3 });
  } },
  arrow_hit: { dur: 0.45, vol: 0.75, prio: 1, vary: 0.1, cool: 0.03, variants: 2, gen(L, s) {
    L.N({ f0: 1800, a: 0.0003, d: 0.015, gain: 0.95, seed: s });
    L.T({ f0: 265, f1: 180, a: 0.001, d: 0.05, gain: 0.6 });
    L.T({ wave: 'tri', f0: 620 + s % 2 * 60, a: 0.002, d: 0.1, gain: 0.22, vib: 18, vibDepth: 0.05 });
  } },
  hammer_hit: { dur: 0.85, vol: 0.95, prio: 2, vary: 0.07, cool: 0.04, gen(L) {
    L.T({ f0: 165, f1: 98, a: 0.001, d: 0.12, gain: 1.1 });
    L.N({ f0: 2600, a: 0.0003, d: 0.03, gain: 1.0 });
    L.T({ f0: 420, a: 0.001, d: 0.3, gain: 0.35, fmRatio: 1.33, fmIndex: 2, fmDecay: 0.1 });
    L.C({ t0: 0.01, dur: 0.3, rate: 80, f0: 1800, d: 0.1, gain: 0.3 });
    L.clip(1.6);
  } },
  gun_shot: { dur: 0.95, vol: 1.0, prio: 3, vary: 0.05, ref: 6, cool: 0.04, gen(L) {
    L.N({ filter: 'hp', f0: 1000, a: 0.0002, d: 0.012, gain: 1.3 });
    L.N({ f0: 3600, f1: 800, a: 0.0005, d: 0.08, gain: 1.1, seed: 2 });
    L.T({ f0: 145, f1: 50, a: 0.0005, d: 0.1, gain: 1.1 });
    L.N({ t0: 0.02, color: 'brown', f0: 650, a: 0.005, d: 0.35, gain: 0.45, seed: 3 });
    L.clip(2.5);
    L.echo(0.15, 0.2);
  } },
  potion_drink: { dur: 0.95, vol: 0.6, prio: 1, vary: 0.05, cool: 0.4, gen(L) {
    for (const t0 of [0, 0.26, 0.52]) {
      L.T({ t0, dur: 0.15, f0: 210, f1: 430, a: 0.01, d: 0.05, gain: 0.5 });
      L.N({ t0, dur: 0.12, f0: 600, a: 0.005, d: 0.03, gain: 0.3, seed: 3 + t0 * 10 });
    }
    L.P({ dur: 0.85, count: 10, fmin: 300, fmax: 750, decay: 0.03, gain: 0.25, glide: 1.6, cluster: 1 });
  } },
  heal: { dur: 1.3, vol: 0.6, prio: 2, vary: 0.02, cool: 0.2, gen(L) {
    L.T({ f0: 784, a: 0.02, d: 0.55, gain: 0.4, fmRatio: 2, fmIndex: 0.8, fmDecay: 0.3 });
    L.T({ t0: 0.1, f0: 1174.7, a: 0.02, d: 0.55, gain: 0.3 });
    L.T({ t0: 0.2, f0: 1568, a: 0.02, d: 0.55, gain: 0.24 });
    L.N({ filter: 'hp', f0: 6000, a: 0.3, d: 0.4, gain: 0.07 });
    L.echo(0.16, 0.3);
  } },
  pickup: { dur: 0.35, vol: 0.55, prio: 2, vary: 0.03, cool: 0.05, gen(L) {
    L.T({ f0: 880, f1: 1320, a: 0.004, d: 0.08, gain: 0.5 });
    L.T({ t0: 0.06, f0: 1760, a: 0.003, d: 0.1, gain: 0.3 });
  } },
  equip: { dur: 0.45, vol: 0.55, prio: 2, vary: 0.04, cool: 0.08, gen(L) {
    L.T({ wave: 'tri', f0: 600, a: 0.001, d: 0.04, gain: 0.4 });
    L.N({ filter: 'bp', f0: 2500, q: 2, a: 0.0005, d: 0.02, gain: 0.45 });
    L.T({ t0: 0.05, f0: 1200, a: 0.002, d: 0.12, gain: 0.3, fmRatio: 2.5, fmIndex: 1, fmDecay: 0.05 });
  } },
  build_place: { dur: 0.6, vol: 0.75, prio: 2, vary: 0.06, cool: 0.05, gen(L) {
    L.T({ f0: 145, f1: 90, a: 0.001, d: 0.08, gain: 0.85 });
    L.N({ f0: 1200, a: 0.0005, d: 0.04, gain: 0.8 });
    L.C({ dur: 0.22, rate: 100, f0: 1500, d: 0.08, gain: 0.25 });
    L.T({ t0: 0.03, f0: 620, a: 0.002, d: 0.1, gain: 0.15 });
  } },
  teleport: { dur: 1.0, vol: 0.75, prio: 2, vary: 0.03, cool: 0.2, gen(L) {
    L.N({ filter: 'bp', f0: 6000, f1: 400, q: 1.5, dur: 0.38, a: 0.25, ap: 2, d: 0.1, gain: 0.55 });
    L.T({ dur: 0.38, f0: 300, f1: 1800, a: 0.3, ap: 2, d: 0.1, gain: 0.22, vib: 25, vibDepth: 0.03 });
    L.N({ t0: 0.36, filter: 'hp', f0: 3000, a: 0.0005, d: 0.05, gain: 0.6, seed: 3 });
    L.T({ t0: 0.36, f0: 1800, f1: 600, a: 0.002, d: 0.2, gain: 0.3 });
    L.echo(0.12, 0.3);
  } },
  magic_generic: { dur: 0.65, vol: 0.65, prio: 2, vary: 0.08, cool: 0.03, gen(L) {
    L.N({ filter: 'bp', f0: 1500, f1: 4200, q: 2, a: 0.02, d: 0.15, gain: 0.5 });
    L.T({ f0: 660, a: 0.002, d: 0.28, gain: 0.35, fmRatio: 1.5, fmIndex: 2, fmDecay: 0.1 });
    L.T({ t0: 0.05, f0: 990, a: 0.002, d: 0.24, gain: 0.2 });
  } },
  // ---------------------------------------------------------------- names already used by other modules
  fizzle: { dur: 0.5, vol: 0.55, prio: 1, vary: 0.08, cool: 0.15, gen(L) {
    L.C({ dur: 0.38, rate: 160, f0: 2000, d: 0.15, gain: 0.65 });
    L.T({ wave: 'saw', f0: 210, f1: 80, lp: 800, a: 0.003, d: 0.12, gain: 0.3 });
    L.N({ color: 'pink', filter: 'bp', f0: 900, a: 0.003, d: 0.1, gain: 0.4 });
  } },
  freeze: { dur: 0.95, vol: 0.7, prio: 2, vary: 0.06, cool: 0.08, gen(L) {
    L.N({ filter: 'hp', f0: 5000, a: 0.05, d: 0.3, gain: 0.35 });
    L.P({ dur: 0.5, count: 13, fmin: 2500, fmax: 7000, decay: 0.1, gain: 0.35 });
    for (const t0 of [0.02, 0.09, 0.2]) L.N({ t0, dur: 0.04, filter: 'hp', f0: 2500, a: 0.0002, d: 0.004, gain: 0.8, seed: t0 * 500 });
    L.T({ f0: 2000, f1: 3000, a: 0.1, d: 0.2, gain: 0.1 });
  } },
  fusion_charge: { dur: 1.3, vol: 0.7, prio: 2, vary: 0.02, cool: 0.3, gen(L) {
    L.T({ wave: 'saw', f0: 110, f1: 440, uni: 18, lp: 600, lp1: 3000, a: 0.85, ap: 1.5, d: 0.2, gain: 0.35 });
    L.N({ filter: 'bp', f0: 400, f1: 3200, q: 1.5, a: 0.9, ap: 2, d: 0.15, gain: 0.3 });
    L.C({ rate: 140, f0: 4000, a: 0.9, ap: 2, d: 0.2, gain: 0.22 });
  } },
};

/** Alternative names other systems may use (resolved before lookup). */
export const ALIASES = {
  melee_hit: 'sword_hit', hit: 'punch', impact: 'stone_hit', thunder: 'lightning', zap: 'lightning', ice_hit: 'ice_crack',
  fire_hit: 'explosion_small', explosion: 'explosion_small', click: 'ui_click', hover: 'ui_hover', step: 'footstep',
  arrow_shot: 'bow_release', shoot: 'gun_shot', cast: 'magic_generic', coin: 'pickup', quake: 'earth_rumble',
  swing: 'sword_swing', block: 'ward_block', roar: 'boss_roar', stomp: 'boss_stomp', frost: 'frost_loop', fire: 'fire_loop',
  crack: 'ice_crack', shatter: 'glass_break', blink: 'teleport',
};

export const SOUND_NAMES = Object.keys(SOUNDS);

/** Layer helpers bound to one output buffer. */
function layers(out, sr) {
  return {
    N: (o) => noise(out, sr, o),
    T: (o) => tone(out, sr, o),
    C: (o) => crackle(out, sr, o),
    P: (o) => pings(out, sr, o),
    clip: (d) => softclip(out, d),
    echo: (t, fb) => echo(out, sr, t, fb),
    /** Giant creature roar: jittery glottal saw through moving formants + breath + sub. */
    roar() {
      const n = out.length, rng = makeRng(31);
      const f1 = { ic1: 0, ic2: 0 }, f2 = { ic1: 0, ic2: 0 }, f3 = { ic1: 0, ic2: 0 };
      const svf = (st, x, fc, q) => {
        const g = Math.tan(Math.PI * fc / sr), k = 1 / q, a1 = 1 / (1 + g * (g + k)), a2 = g * a1, a3 = g * a2;
        const v3 = x - st.ic2, v1 = a1 * st.ic1 + a2 * v3, v2 = st.ic2 + a2 * st.ic1 + a3 * v3;
        st.ic1 = 2 * v1 - st.ic1; st.ic2 = 2 * v2 - st.ic2; return v1;
      };
      let ph = 0, jit = 0, br = 0;
      for (let i = 0; i < n; i++) {
        const t = i / sr, u = t / (n / sr);
        if ((i & 127) === 0) jit = (rng() * 2 - 1) * 0.06;
        const f = 62 * (1 + 0.25 * Math.sin(Math.PI * Math.min(1, u * 1.4))) * (1 + 0.035 * Math.sin(6.2832 * 5.2 * t) + jit);
        ph += f / sr;
        const src = 2 * (ph - Math.floor(ph)) - 1 + (rng() * 2 - 1) * 0.35;
        const open = Math.sin(Math.PI * Math.min(1, u * 1.2));
        let y = svf(f1, src, 380 + 260 * open, 3) * 1.0 + svf(f2, src, 850 + 400 * open, 4) * 0.8 + svf(f3, src, 2300 + 300 * open, 5) * 0.4;
        br = (br + 0.02 * (rng() * 2 - 1)) / 1.02;
        y += br * 2.5;
        const e = Math.min(1, t / 0.18) * (u < 0.65 ? 1 : Math.exp(-(u - 0.65) * 7));
        out[i] += y * e;
      }
      tone(out, sr, { f0: 44, f1: 36, a: 0.2, d: 1.2, gain: 0.7 });
    },
  };
}

/** Render one sound (variant k) to a Float32Array at `sr`. Loops are made seamless. */
export function renderSound(name, variant = 0, sr = SAMPLE_RATE) {
  const def = SOUNDS[name];
  if (!def) return null;
  const out = new Float32Array(Math.ceil(def.dur * sr));
  def.gen(layers(out, sr), 1 + variant * 7919);
  let res = out;
  if (def.loop) { res = loopify(out, sr, def.loop, def.dur - def.loop); normalize(res, 0.9); }
  else { normalize(res, 0.9); fadeOut(res, sr, 0.03); }     // fade after DC removal so one-shots end at exactly 0
  return res;
}
