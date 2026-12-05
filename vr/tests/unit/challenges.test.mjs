// Pure logic of the challenge modes: medals, wrecker chain multiplier, target points, puzzle table.
// Run: node tests/unit/challenges.test.mjs
import assert from 'node:assert/strict';
import { medalFor, CHALLENGES, MEDALS } from '../../src/modes/challenges/common.js';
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
console.log('PASS challenges unit');
