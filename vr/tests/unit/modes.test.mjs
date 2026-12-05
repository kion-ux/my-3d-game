// Unit tests for the pure mode logic (src/modes/waves.js). Run: node tests/unit/modes.test.mjs
import assert from 'node:assert/strict';
import {
  DIFFICULTIES, DIFFICULTY_ORDER, difficultyOf, planWave, planEndlessWave, describeWave, PVE_WAVES, ENEMY_INFO, ELITES,
  pveScore, pvePar, rankFor, formatTime, FALLBACK_RIVALS, ladderFromModule,
} from '../../src/modes/waves.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const seq = (vals) => { let i = 0; return () => vals[i++ % vals.length]; };

test('difficultyOf accepts ids, labels and indices', () => {
  assert.equal(difficultyOf('hard').id, 'hard');
  assert.equal(difficultyOf('極').id, 'extreme');
  assert.equal(difficultyOf(0).id, 'easy');
  assert.equal(difficultyOf('nope'), null);
  assert.equal(difficultyOf(undefined), null);
});

test('six waves: 1–5 escalate, wave 6 is the colossus', () => {
  assert.equal(PVE_WAVES, 6);
  const sizes = [];
  for (let w = 1; w <= 5; w++) { const p = planWave(w, 'normal', seq([0.1, 0.7])); assert.equal(p.boss, null); sizes.push(p.entries.length); }
  for (let i = 1; i < sizes.length; i++) assert.ok(sizes[i] > sizes[i - 1], `wave ${i + 1} is bigger (${sizes})`);
  assert.deepEqual(planWave(1, 'normal').entries.map((e) => e.type), ['golem', 'golem', 'golem', 'golem']);
  assert.ok(planWave(2, 'normal').entries.some((e) => e.type === 'wisp'));
  assert.ok(planWave(4, 'normal').entries.some((e) => e.type === 'brute'));
  const boss = planWave(6, 'normal');
  assert.equal(boss.boss, 'colossus');
  assert.equal(boss.entries.length, 1);
  assert.ok(boss.entries[0].boss);
  for (let w = 1; w <= 6; w++) for (const e of planWave(w, 'extreme').entries) assert.ok(ENEMY_INFO[e.type], `known type ${e.type}`);
});

test('difficulty scales count, level and elites (elites only from wave 3)', () => {
  for (let w = 1; w <= 5; w++) {
    const c = DIFFICULTY_ORDER.map((d) => planWave(w, d).entries.length);
    assert.ok(c[0] <= c[1] && c[1] <= c[2] && c[2] <= c[3], `wave ${w}: ${c}`);
  }
  assert.ok(planWave(1, 'extreme').entries[0].level > planWave(1, 'easy').entries[0].level);
  for (const d of DIFFICULTY_ORDER) for (const w of [1, 2]) assert.equal(planWave(w, d).entries.filter((e) => e.elite).length, 0);
  assert.equal(planWave(3, 'normal').entries.filter((e) => e.elite).length, 1);
  assert.equal(planWave(5, 'extreme').entries.filter((e) => e.elite).length, 4);
  assert.equal(planWave(3, 'easy').entries.filter((e) => e.elite).length, 0);
  for (const e of planWave(5, 'extreme').entries) if (e.elite) assert.ok(ELITES.includes(e.elite));
  assert.match(describeWave(planWave(2, 'normal')), /石兵 ×4 ・ 火霊 ×3/);
});

test('endless waves grow and stay bounded', () => {
  let prev = 0;
  for (const w of [1, 4, 8, 14]) {
    const p = planEndlessWave(w, 'normal', seq([0.05, 0.35, 0.65, 0.95, 0.5]));
    const cost = p.entries.reduce((s, e) => s + ENEMY_INFO[e.type].cost, 0);
    assert.ok(cost > prev, `budget grows at wave ${w}`);
    assert.ok(p.entries.length > 0 && p.entries.length <= 26);
    prev = cost;
  }
  assert.ok(planEndlessWave(40, 'extreme').entries.length <= 26);
});

test('score = damage + kills×100 + lives×500 + time bonus, × difficulty', () => {
  const s = pveScore({ damage: 1000.4, kills: 10, lives: 2, time: 450, victory: true, difficulty: 'normal' });
  assert.deepEqual([s.damagePts, s.killPts, s.lifePts, s.timePts], [1000, 1000, 1000, 1500]);
  assert.equal(s.total, 4500);
  assert.equal(pveScore({ damage: 1000, kills: 10, lives: 2, time: 450, victory: true, difficulty: 'hard' }).total, 6300);
  assert.equal(pveScore({ damage: 500, kills: 3, lives: 0, time: 100, victory: false }).timePts, 0);
  assert.equal(pveScore({ time: 5000, victory: true }).timePts, 0);
});

test('par and ranks', () => {
  const par = pvePar('normal');
  assert.ok(par > 9000 && par < 16000, `par ${par}`);
  assert.ok(pvePar('extreme') > par);
  const flawless = pveScore({ damage: par - 4500 - 1500 - 3000, kills: 45, lives: 3, time: 240, victory: true });
  assert.equal(rankFor(flawless.base / par, true), 'S');
  assert.equal(rankFor(0.8, true), 'A');
  assert.equal(rankFor(0.6, true), 'B');
  assert.equal(rankFor(0.95, false), 'B');
  assert.equal(rankFor(0.2, false), 'C');
  assert.equal(formatTime(125.9), '2:05');
});

test('duel ladder data', () => {
  assert.equal(FALLBACK_RIVALS.length, 8);
  assert.equal(new Set(FALLBACK_RIVALS.map((r) => r.id)).size, 8);
  for (let i = 1; i < 8; i++) assert.ok(FALLBACK_RIVALS[i].difficulty > FALLBACK_RIVALS[i - 1].difficulty);
  assert.equal(ladderFromModule({ RIVALS: [{ id: 'a', name: 'A' }] }).length, 1);
  assert.equal(ladderFromModule({ foo: 1, list: [{ id: 'a', name: 'A' }, { id: 'b', name: 'B' }] }).length, 2);
  assert.equal(ladderFromModule({ foo: [1, 2] }), null);
  assert.equal(ladderFromModule(null), null);
  assert.equal(Object.keys(DIFFICULTIES).length, 4);
});

console.log(`PASS modes unit (${n} tests)`);
