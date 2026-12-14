// Gore G6 (design gore.md 2.7 / 2.8): the strike outcome table and the pure wound-slot helpers.
// Run: node tests/unit/gore-strike.test.mjs
import { strikeOutcome } from '../../src/gore/strike.js';
import { pickSlot, partMask, woundShape, flickStep, autoKind, WOUND_KIND, WOUND_PRIO, PART_PARENT_IDX } from '../../src/gore/wounds.js';
import { TUNE } from '../../src/gore/Gore.js';
import { PARTS, PART_PARENT } from '../../src/sever/standin.js';

let pass = 0, fail = 0;
const ok = (c, msg) => { if (c) pass++; else { fail++; console.error('FAIL', msg); } };
const T = TUNE.strike;
const S = (o) => ({ kind: 'slash', sharp: 1, speed: 4, edge: 1, assist: false, lethal: false, crossesLimb: true, damage: 10, hp: 40, maxHp: 100,
  practice: false, force: false, noCut: false, canCut: true, thrust: false, ...o });

// ---- slash
ok(strikeOutcome(S({}), T) === 'limb', 'edge-on fast slash at <= 50 % hp through a limb severs it');
ok(strikeOutcome(S({ hp: 90 }), T) === 'slash', 'healthy target, light hit: wound only');
ok(strikeOutcome(S({ hp: 90, damage: 25 }), T) === 'limb', 'heavy hit (>= 22 % maxHp) severs at full hp');
ok(strikeOutcome(S({ hp: 90, practice: true }), T) === 'limb', 'practice bodies skip the hp thresholds');
ok(strikeOutcome(S({ hp: 90, force: true }), T) === 'limb', 'force (magic blades) skips the hp thresholds');
ok(strikeOutcome(S({ speed: 2.0 }), T) === 'slash', 'below cutSpeed: wound only');
ok(strikeOutcome(S({ speed: 2.0, assist: true }), T) === 'limb', 'desktop / AI assist ignores the speed threshold');
ok(strikeOutcome(S({ edge: 0.3 }), T) === 'bruise', 'flat of the blade leading: bruise, no cut');
ok(strikeOutcome(S({ edge: 0.3, lethal: true }), T) === 'bruise', 'flat of the blade never cuts, even lethal');
ok(strikeOutcome(S({ sharp: 0.4 }), T) === 'slash', 'dull edge (sharp < 0.5) never severs');
ok(strikeOutcome(S({ crossesLimb: false }), T) === 'slash', 'plane crosses no limb: wound');
ok(strikeOutcome(S({ crossesLimb: false, lethal: true }), T) === 'cut', 'lethal slash: death cut on the blade plane');
ok(strikeOutcome(S({ lethal: true, canCut: false }), T) === 'slash', 'no authority / no onCut: wound only');
ok(strikeOutcome(S({ noCut: true, lethal: true }), T) === 'slash', 'noCut: wound only');
// ---- stab / blunt
ok(strikeOutcome(S({ kind: 'stab' }), T) === 'stab', 'stab weapon: stab wound');
ok(strikeOutcome(S({ thrust: true, lethal: true }), T) === 'stab', 'a thrust never severs, even lethal');
ok(strikeOutcome(S({ kind: 'blunt', lethal: true }), T) === 'bruise', 'blunt: bruise');
ok(strikeOutcome(S({ kind: null }), T) === null, 'no kind: no outcome');

// ---- slots: free first, then lowest priority (bruise < smear < burn < slash < stab), then oldest
const K = WOUND_KIND;
ok(WOUND_PRIO[K.bruise] < WOUND_PRIO[K.smear] && WOUND_PRIO[K.smear] < WOUND_PRIO[K.burn] && WOUND_PRIO[K.burn] < WOUND_PRIO[K.slash] && WOUND_PRIO[K.slash] < WOUND_PRIO[K.stab], 'priority order');
const kinds = new Uint8Array(6), born = new Float64Array(6);
ok(pickSlot(kinds, born, 0, 6, K.slash) === 0 && pickSlot(kinds, born, 5, 6, K.slash) === 5, 'free slot = n');
ok(pickSlot(kinds, born, 2, 0, K.slash) === -1, 'cap 0: none');
kinds.set([K.slash, K.stab, K.bruise, K.slash, K.burn, K.bruise]); born.set([1, 2, 5, 3, 4, 0.5]);
ok(pickSlot(kinds, born, 6, 6, K.slash) === 5, 'full: the oldest bruise is recycled');
kinds.set([K.slash, K.stab, K.stab, K.slash, K.burn, K.slash]); born.set([1, 2, 5, 3, 4, 0.5]);
ok(pickSlot(kinds, born, 6, 6, K.slash) === 4, 'full without bruises: the burn goes');
ok(pickSlot(kinds, born, 6, 6, K.bruise) === -1, 'a bruise never replaces stronger wounds');
kinds.fill(K.stab); born.set([3, 1, 2, 6, 5, 4]);
ok(pickSlot(kinds, born, 6, 6, K.stab) === 1, 'all stabs: the oldest stab');
ok(pickSlot(kinds, born, 6, 4, K.slash) === -1 && pickSlot(kinds, born, 3, 4, K.slash) === 3, 'cap below 6 (low tier) respected');
// 6-slot recycling simulation: 40 mixed wounds never exceed 6 slots, and the newest wound of the highest kind is present
{
  const kk = new Uint8Array(6), bb = new Float64Array(6); let n = 0, placed = 0;
  for (let i = 0; i < 40; i++) {
    const k = [K.slash, K.bruise, K.stab, K.burn, K.smear][i % 5];
    const s = pickSlot(kk, bb, n, 6, k);
    if (s < 0) continue;
    kk[s] = k; bb[s] = i; if (s >= n) n = s + 1; placed++;
  }
  ok(n === 6 && placed > 6, `recycling keeps 6 slots (placed ${placed})`);
  ok([...kk].filter((k) => k === K.stab).length >= 3, 'stabs survive recycling');
}

// ---- part masks match standin.js PART_PARENT
ok(PART_PARENT_IDX.every((p, i) => (p < 0 ? PART_PARENT[PARTS[i]] === null : PART_PARENT[PARTS[i]] === PARTS[p])), 'PART_PARENT_IDX mirrors PART_PARENT');
const bit = (n) => PARTS.indexOf(n);
const fm = partMask(bit('forearmL'));
ok((fm & (1 << bit('forearmL'))) && (fm & (1 << bit('upperArmL'))) && (fm & (1 << bit('handL'))), 'forearm mask: itself, parent, child');
ok(!(fm & (1 << bit('forearmR'))) && !(fm & (1 << bit('chest'))), 'forearm mask excludes the other arm and the chest');
const th = partMask(bit('thighL'));
ok(!(th & (1 << bit('thighR'))), 'a thigh wound cannot print on the other thigh');
ok(partMask(-1) === 0x1ffff, 'unknown part: all parts');
ok(8 * 0x1ffff + 7 < 2 ** 24, 'kind + 8 * mask is exact in float32');

// ---- shapes, auto kinds, flick
const sh = [0, 0];
woundShape(K.slash, 1, sh); ok(sh[0] > 0.005 && sh[0] < 0.012 && sh[1] >= 0.025 && sh[1] <= 0.08, `slash shape ${sh}`);
woundShape(K.slash, 1.6, sh); ok(sh[1] === 0.08, 'slash max length 16 cm');
woundShape(K.burn, 1, sh); ok(sh[0] >= 0.04 && sh[0] <= 0.09, 'burn radius 4-9 cm');
woundShape(K.bruise, 3, sh); ok(sh[0] <= 0.07, 'bruise radius <= 7 cm');
ok(autoKind('fire') === 'burn' && autoKind('impact') === 'bruise' && autoKind('blast') === 'bruise' && autoKind('cut') === 'slash' && autoKind('cold') === null && autoKind('magic') === null, 'auto wound kinds');
{
  const st = { w: 0, peak: 0, t: 0 };
  let fired = 0;
  for (const w of [2, 6, 16, 20, 9, 2, 1]) if (flickStep(st, w, 1 / 72)) fired++;
  ok(fired === 1, 'sharp turn that stops = one flick');
  const st2 = { w: 0, peak: 0, t: 0 }; let f2 = 0;
  for (let i = 0; i < 100; i++) if (flickStep(st2, 8, 1 / 72)) f2++;
  ok(f2 === 0, 'steady rotation is not a flick');
  const st3 = { w: 0, peak: 0, t: 0 }; let f3 = 0;
  for (const w of [20, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 2]) if (flickStep(st3, w, 1 / 72)) f3++;
  ok(f3 === 0, 'a turn that does not stop within 0.25 s is not a flick');
}

console.log(`gore-strike: ${pass} passed, ${fail} failed`);
if (fail) process.exit(1);
