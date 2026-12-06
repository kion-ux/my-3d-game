// Pure logic of the challenge modes: medals, wrecker chain multiplier, target points, puzzle table.
// Run: node tests/unit/challenges.test.mjs
import assert from 'node:assert/strict';
import { medalFor, CHALLENGES, MEDALS, reportChallenge } from '../../src/modes/challenges/common.js';
import { chainMult, WRECKER_THRESHOLDS } from '../../src/modes/challenges/Wrecker.js';
import { targetPoints } from '../../src/modes/challenges/Targets.js';
import { PUZZLES } from '../../src/modes/challenges/Forbidden.js';

assert.equal(medalFor(0, [10, 20, 30, 40]), -1);
assert.equal(medalFor(10, [10, 20, 30, 40]), 0);
assert.equal(medalFor(39, [10, 20, 30, 40]), 2);
assert.equal(medalFor(99, [10, 20, 30, 40]), 3);
// times: lower is better (thresholds descending)
assert.equal(medalFor(500, [420, 240, 150, 90], false), -1);
assert.equal(medalFor(200, [420, 240, 150, 90], false), 1);
assert.equal(medalFor(60, [420, 240, 150, 90], false), 3);
assert.equal(MEDALS.map((m) => m.label).join(''), '銅銀金極');
assert.equal(chainMult(1), 1);
assert.equal(chainMult(5), 1.5);
assert.equal(chainMult(1000), 5);
assert.ok(WRECKER_THRESHOLDS.every((v, i, a) => i === 0 || v > a[i - 1]));
assert.ok(targetPoints(18, 0.5, true) > targetPoints(18, 0.5, false));
assert.ok(targetPoints(18, 0.5, false) > targetPoints(7, 0.5, false));
assert.ok(targetPoints(10, 0.2, false) > targetPoints(10, 4, false));
assert.equal(PUZZLES.length, 6);
assert.equal(new Set(PUZZLES.map((p) => p.id)).size, 6);
for (const p of PUZZLES) assert.ok(p.name && p.goal && p.limit > 0 && typeof p.setup === 'function' && typeof p.loadout === 'function');
assert.ok(CHALLENGES.find((c) => c.id === 'colossus').requires === 'colossus');

// reportChallenge: time challenges / failed runs must not reach progress as a (higher-is-better) score, the medal is
// stored by progress (so it can detect a NEW medal), and reportChallenge grants no XP of its own.
{
  const notes = [], recs = {}; let xp = 0;
  const setRecord = (k, v, hi = true) => { const o = recs[k]; if (o === undefined || (hi ? v > o : v < o)) { recs[k] = v; return true; } return false; };
  const progress = { addXp: (n) => { xp += n; }, setRecord };
  const mode = {
    game: { progress },
    modes: { setRecord, record: (k) => recs[k] ?? null },
    note: (name, d) => {
      notes.push([name, d]);
      if (name === 'challenge') { // mimics Progress.note('challenge')
        const mv = { bronze: 1, silver: 2, gold: 3, platinum: 4 }[d.medal] || 0;
        const newMedal = mv > 0 && setRecord(`challenge:${d.id}:medal`, mv, true);
        if (typeof d.score === 'number') setRecord(`challenge:${d.id}:score`, d.score, !d.lowerIsBetter);
        d._newMedal = newMedal;
      }
    },
  };
  const th = [420, 240, 150, 90];
  reportChallenge(mode, { key: 'colossus', value: 300, thresholds: th, higher: false, cleared: false });
  let r = reportChallenge(mode, { key: 'colossus', value: 120, thresholds: th, higher: false, cleared: true });
  assert.equal(r.medal, 2);
  assert.equal(recs['challenge:colossus:score'], undefined, 'time challenge must not store a 最高点');
  assert.equal(recs['challenge:colossus:time'], 120);
  assert.equal(recs['challenge:colossus:medal'], 3);
  const ch = notes.filter((n) => n[0] === 'challenge');
  assert.equal(ch[0][1].score, undefined, 'failed run sends no score');
  assert.equal(ch[1][1]._newMedal, true, 'progress sees the new medal');
  assert.equal(xp, 0, 'XP is granted by progress only');
  r = reportChallenge(mode, { key: 'wrecker', value: 5000, thresholds: [1000, 4000, 9000, 15000], higher: true, cleared: true });
  assert.equal(r.newRecord, true);
  assert.equal(recs['challenge:wrecker:score'], 5000);
  assert.equal(recs['challenge:wrecker:medal'], 2);
}
console.log('PASS challenges unit');
