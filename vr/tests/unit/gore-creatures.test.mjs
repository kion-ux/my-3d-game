// Unit tests for src/gore/creatures.js (G8): body class of every built-in actor type (design gore.md 2.12, D8), noGore /
// neutral guard rail (D17), registerBodyClass, hitFx routing by body class and level. Run: timeout 60 node tests/unit/gore-creatures.test.mjs
import { BODY, TYPE_BODY, bodyOf, bodyKey, noGore, registerBodyClass, Creatures } from '../../src/gore/creatures.js';
import { Gore } from '../../src/gore/Gore.js';

let failed = 0, passed = 0;
function check(cond, msg) { if (cond) passed++; else { failed++; console.error('  FAIL:', msg); } }

const ROSTER = {
  rival: 'human', bomber: 'chitin',
  golem: 'stone', guardian: 'stone', brute: 'stone', archer: 'stone', knight: 'stone', 'knight.shield': 'stone', shaman: 'stone', colossus: 'stone', serpent: 'stone',
  wisp: 'spirit', wolf: 'spirit', drake: 'spirit', spirit_knight: 'spirit', dummy: 'wood',
};
check(Object.keys(ROSTER).length === 16, '16 built-in actor types');
for (const [type, k] of Object.entries(ROSTER)) check(bodyKey({ type, def: {} }) === k && bodyOf({ type, def: {} }) === BODY[k], `${type} -> ${k}`);
for (const k of ['stone', 'wood', 'spirit', 'inert']) check(BODY[k].bleed === null, `${k} never bleeds`);
check(BODY.human.bleed === 'red' && BODY.flesh.bleed === 'red' && BODY.chitin.bleed === 'ichor', 'human / flesh red, chitin ichor');
check(bodyKey({ type: 'unknown', avatar: {} }) === 'human' && bodyKey({ type: 'unknown' }) === 'stone', 'fallbacks: avatar -> human, else stone');
check(bodyKey({ type: 'golem', def: { body: 'flesh' } }) === 'flesh', 'def.body wins (beast forms)');
check(noGore({ team: 'neutral' }) && noGore({ def: { noGore: true } }) && bodyOf({ type: 'rival', avatar: {}, noGore: true }) === BODY.inert, 'noGore / neutral -> inert');
check(BODY.inert.cut === 'none', 'inert bodies are not cut into flesh');
check(registerBodyClass('beast_x', 'flesh') && bodyKey({ type: 'beast_x' }) === 'flesh', 'register by key');
check(registerBodyClass('slime_x', { bleed: 'ichor' }) && bodyOf({ type: 'slime_x' }).bleed === 'ichor' && bodyOf({ type: 'slime_x' }).hit === 'ichorBurst', 'register by row');
check(!registerBodyClass('bad', 'nope'), 'unknown key refused');
check(registerBodyClass('ghost_x', { bleed: 'acid' }) && bodyOf({ type: 'ghost_x' }).bleed === null, 'unknown bleed kind -> no blood');

// hitFx: stone / wood / spirit never call bleedAt; humans bleed at standard, light burst at magic / off
const bursts = [];
const game = { settings: { gore: 'standard' }, qualityName: 'quest', events: null, time: { now: 0 },
  particles: { bloodCount: 0, emit() {}, burst(p) { bursts.push(p); }, clearType() {} } };
const gore = new Gore(game); gore.init();
let bleeds = [];
gore.modules.blood.bleedAt = (p, d, a, kind) => bleeds.push(kind);
const P = { x: 0, y: 1, z: 0 };
for (const [type] of Object.entries(ROSTER)) {
  bleeds = []; bursts.length = 0;
  gore.hitFx({ type, def: { hitBurst: type === 'dummy' ? 'woodSplinters' : 'stoneChips' }, avatar: type === 'rival' ? {} : null }, P, null, 0.5);
  const k = ROSTER[type];
  if (k === 'human') check(bleeds.join() === 'red', `${type}: red blood at standard`);
  else if (k === 'chitin') check(bleeds.join() === 'ichor', `${type}: ichor at standard`);
  else check(bleeds.length === 0 && bursts.length === 1 && bursts[0] !== 'bloodBurst', `${type}: no blood (${bursts[0]})`);
}
for (const lv of ['magic', 'off']) {
  gore.setLevel(lv); bleeds = []; bursts.length = 0;
  gore.hitFx({ type: 'rival', avatar: {}, def: {} }, P, null, 0.5);
  gore.hitFx({ type: 'bomber', def: {} }, P, null, 0.5);
  check(bleeds.length === 0 && bursts.every((b) => b === 'bloodless'), `${lv}: light burst instead of blood`);
}
check(TYPE_BODY.rival === 'human' && new Creatures(game, gore).bodyOf({ type: 'wolf' }) === BODY.spirit, 'module surface');
console.log(`gore-creatures: ${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
