// Node unit test for progression logic (no browser): rank curve, titles, mastery thresholds, save / load / migration /
// corruption, XP + achievements from simulated events, records, debounced writes, reset.
// Run: timeout 60 node tests/unit/progress.test.mjs
import { MAX_LEVEL, stepXp, totalXpFor, levelForXp, rankInfo, titleFor, titleList, COSMETICS } from '../../src/meta/ranks.js';
import { ACHIEVEMENTS } from '../../src/meta/achievements.js';
import { Progress, SAVE_KEY, starsFor, parseSave, freshSave, STAR_USES, STAR_KILLS } from '../../src/meta/Progress.js';
import { Events } from '../../src/core/Events.js';
import { CATALOGUE } from '../../src/arsenal/catalogue.js';

let fails = 0, passes = 0;
const ok = (c, m) => { if (c) passes++; else { fails++; console.error('FAIL:', m); } };

// ------------------------------------------------------------------ rank curve
{
  ok(levelForXp(0) === 1 && levelForXp(-5) === 1 && levelForXp(NaN) === 1, 'level 1 at 0 xp');
  let prevStep = 0, mono = true;
  for (let L = 1; L < MAX_LEVEL; L++) {
    const st = stepXp(L);
    if (!(st > 0 && st >= prevStep)) mono = false;
    prevStep = st;
    if (levelForXp(totalXpFor(L)) !== L || levelForXp(totalXpFor(L + 1) - 1) !== L) mono = false;
  }
  ok(mono, 'step xp positive + non-decreasing, level boundaries exact');
  ok(stepXp(MAX_LEVEL) === 0 && levelForXp(1e9) === MAX_LEVEL, 'capped at 50');
  ok(totalXpFor(2) <= 120, 'rank 2 comes quickly');
  ok(totalXpFor(50) > 100000 && totalXpFor(50) < 300000, `rank 50 long haul (${totalXpFor(50)})`);
  const r = rankInfo(totalXpFor(10) + 5);
  ok(r.level === 10 && r.into === 5 && r.frac > 0 && r.frac < 1 && r.next === totalXpFor(11) && r.title === titleFor(10), 'rankInfo');
  const tl = titleList();
  ok(tl.length >= 38 && tl.length <= 45, `~40 titles (${tl.length})`);
  ok(titleFor(1) === '見習い' && titleFor(50) === '界砕き' && tl.some((t) => t.title === '大魔導'), 'title anchors');
  ok(new Set(tl.map((t) => t.title)).size === tl.length, 'titles unique');
  ok(COSMETICS.some((c) => c.level === 1 && c.kind === 'crystal') && COSMETICS.every((c) => c.level >= 1 && c.level <= 50), 'cosmetics data');
}

// ------------------------------------------------------------------ achievements data
{
  const ids = new Set(ACHIEVEMENTS.map((a) => a.id));
  ok(ids.size === ACHIEVEMENTS.length, 'achievement ids unique');
  ok(ACHIEVEMENTS.length >= 55, `~60 achievements (${ACHIEVEMENTS.length})`);
  ok(ACHIEVEMENTS.every((a) => a.name && a.desc && a.xp > 0 && (a.value || a.on)), 'every achievement has name/desc/xp/detection');
  ok(ACHIEVEMENTS.filter((a) => a.hidden).length >= 6, 'some hidden achievements');
}

// ------------------------------------------------------------------ mastery thresholds
{
  ok(starsFor({ uses: 0, kills: 0, broken: 0 }) === 0, '0 stars');
  ok(starsFor({ uses: STAR_USES[0] - 1 }) === 0 && starsFor({ uses: STAR_USES[0] }) === 1, 'star 1 by uses');
  ok(starsFor({ kills: STAR_KILLS[2] }) === 3, 'star 3 by kills');
  ok(starsFor({ uses: 1e6 }) === 5, 'max 5 stars');
}

// ------------------------------------------------------------------ save parsing
{
  ok(parseSave(null).status === 'fresh', 'fresh');
  ok(parseSave('{not json').status === 'corrupt', 'corrupt json');
  ok(parseSave('[1,2]').status === 'corrupt' && parseSave('"x"').status === 'corrupt', 'corrupt non-object');
  const bad = parseSave(JSON.stringify({ v: 1, xp: 'lots', mastery: { fireball: { uses: -3, kills: 'x' }, '': {} }, tried: ['fireball', 5, null, 'fireball'],
    achievements: { first_blood: 123, bogus: 1 }, records: { a: 5, b: 'no', c: Infinity }, stats: { kills: -1, cats: { fire: 3 } }, cosmetics: { crystal: 'trail.ink' } }));
  const s = bad.save;
  ok(bad.status === 'ok' && s.xp === 0 && s.mastery.fireball.uses === 0 && s.mastery.fireball.kills === 0 && !s.mastery[''], 'sanitized mastery/xp');
  ok(s.tried.length === 1 && s.achievements.first_blood === 123 && !s.achievements.bogus, 'sanitized tried/achievements');
  ok(s.records.a === 5 && !('b' in s.records) && !('c' in s.records), 'sanitized records');
  ok(s.stats.kills === 0 && s.stats.cats.fire === 3 && s.cosmetics.crystal === 'crystal.ember', 'sanitized stats/cosmetics');
  const mig = parseSave(JSON.stringify({ xp: 500, mastery: { frost: { u: 30, k: 2 } }, best: { 'pve:normal:score': 1200 } }));
  ok(mig.status === 'migrated' && mig.save.v === 1 && mig.save.xp === 500 && mig.save.mastery.frost.uses === 30 && mig.save.records['pve:normal:score'] === 1200, 'v0 -> v1 migration');
  const newer = parseSave(JSON.stringify({ v: 99, xp: 77 }));
  ok(newer.status === 'newer' && newer.save.xp === 77, 'newer version loads');
}

// ------------------------------------------------------------------ live system with fake game + storage
class MemStorage {
  constructor() { this.m = new Map(); this.writes = 0; }
  getItem(k) { return this.m.has(k) ? this.m.get(k) : null; }
  setItem(k, v) { this.m.set(k, String(v)); if (k === SAVE_KEY) this.writes++; }
  removeItem(k) { this.m.delete(k); }
}
function fakeGame() {
  const g = { toasts: [] };
  g.events = new Events(g);
  g.player = { team: 'player', position: { x: 0, y: 0, z: 0 }, alive: true, hp: 100, maxHp: 100, grounded: true, isLocal: true };
  g.isHostile = (a, b) => !!a && !!b && a !== b && a.team !== b.team;
  g.ui = { toast: (t) => g.toasts.push(t) };
  g.reportError = (w, e) => { throw e; };
  return g;
}
const enemy = (type, extra = {}) => ({ type, team: 'enemy', status: {}, ...extra });

{
  const store = new MemStorage();
  const g = fakeGame();
  const p = new Progress(g, { storage: store });
  p.init();
  const got = { rankup: [], ach: [], mastery: [] };
  g.events.on('progress:rankup', (e) => got.rankup.push(e));
  g.events.on('progress:achievement', (e) => got.ach.push(e));
  g.events.on('progress:mastery', (e) => got.mastery.push(e));
  ok(p.rank.level === 1 && p.loadStatus === 'fresh', 'starts at rank 1');

  // casts -> uses / tried / mastery stars / discovery xp
  const cast = (id) => g.events.emit('spell:cast', { spellId: id, owner: g.player, remote: false });
  for (let i = 0; i < 5; i++) { cast('fireball'); p.update(0.3); }
  ok(p.tried('fireball') && !p.tried('frost') && p.isNew('frost'), 'tried');
  ok(p.mastery('fireball').uses === 5 && p.mastery('fireball').stars === 1, 'mastery star 1 after 5 uses');
  ok(got.mastery.length === 1 && got.mastery[0].id === 'fireball' && got.mastery[0].stars === 1, 'progress:mastery event');
  ok(p.mastery('nope') === p.mastery('nope2') && p.mastery('nope').stars === 0, 'empty mastery shared (no alloc)');
  g.events.emit('spell:cast', { spellId: 'frost', owner: { other: 1 }, remote: false });
  g.events.emit('spell:cast', { spellId: 'frost', owner: g.player, remote: true });
  ok(!p.tried('frost'), 'other casters / remote replays ignored');
  // channel rate limit
  cast('frost'); cast('frost'); cast('frost');
  ok(p.mastery('frost').uses === 1, 'uses rate-limited per entry');

  // kills -> xp, first_blood, combo, mastery kill, rank-up
  const xp0 = p.rank.xp;
  cast('lightning');
  g.events.emit('kill', { target: enemy('golem'), source: g.player, type: 'shock', actorType: 'golem' });
  ok(p.stats.kills === 1 && p.rank.xp > xp0, 'kill gives xp');
  ok(p.mastery('lightning').kills === 1, 'kill credited to last cast');
  p.update(0.3);
  ok(got.ach.some((a) => a.id === 'first_blood'), 'first_blood unlocked');
  ok(got.rankup.length >= 1 && got.rankup[0].level === 2 && got.rankup[0].title, 'rank-up event');
  for (let i = 0; i < 5; i++) g.events.emit('kill', { target: enemy('wisp'), source: g.player, type: 'fire', actorType: 'wisp' });
  p.update(0.3);
  ok(p.stats.maxCombo >= 5 && p.achievementList().find((a) => a.id === 'combo_5').done, 'combo_5');
  // allies and dummies do not count
  g.events.emit('kill', { target: { type: 'guardian', team: 'player' }, source: g.player, actorType: 'guardian' });
  g.events.emit('kill', { target: enemy('dummy'), source: g.player, actorType: 'dummy' });
  ok(p.stats.kills === 6, 'allies / dummies not counted');
  // credited via summon / thrown; golem toss hidden achievement
  g.events.emit('kill', { target: enemy('wisp'), source: { type: 'golem', thrower: g.player }, type: 'impact', actorType: 'wisp' });
  ok(p.stats.thrownKills === 1 && p.save.achievements.golem_toss, 'thrown golem kills wisp');
  // real engine path: the thrower is the damage source, the thrown object rides along as `via`
  g.events.emit('kill', { target: enemy('wisp'), source: g.player, via: { type: 'golem', thrower: g.player }, type: 'impact', actorType: 'wisp' });
  ok(p.stats.thrownKills === 2, 'thrown kill credited via e.via');
  g.events.emit('kill', { target: enemy('golem'), source: { type: 'guardian', summoner: g.player }, actorType: 'golem' });
  ok(p.stats.summonKills === 1, 'summon kill credited');
  // wet shock
  g.events.emit('kill', { target: enemy('golem', { status: { wet: 1 } }), source: g.player, type: 'shock', actorType: 'golem' });
  ok(p.save.achievements.wet_shock, 'wet_shock');

  // damage + destruction
  g.events.emit('damage', { target: enemy('brute'), amount: 50, type: 'fire', source: g.player });
  ok(p.stats.damage === 50, 'damage stat');
  cast('rift');
  for (let i = 0; i < 22; i++) g.events.emit('piece:break', { piece: {}, point: null });
  ok(p.stats.pieces === 22 && p.save.achievements.tower_cut, 'pieces + tower_cut burst');
  ok(p.mastery('rift').broken === 22, 'broken credited to rift');

  // notes
  g.events.emit('damage', { target: g.player, amount: 5, type: 'fire', source: enemy('wisp') });
  p.note('waveClear', { wave: 1, difficulty: 'normal' });
  ok(!p.save.achievements.no_hit_wave, 'hurt wave is not untouched');
  p.note('waveClear', { wave: 10, difficulty: 'hard' });
  ok(p.save.achievements.no_hit_wave && p.save.achievements.wave_10 && p.stats.waveClears === 2, 'waveClear facts');
  p.note('tutorialDone');
  ok(p.save.tutorialDone && p.save.achievements.tutorial, 'tutorialDone');
  p.note('challenge', { id: 'wrecker', medal: 'gold', score: 9000 });
  ok(p.record('challenge:wrecker:medal') === 3 && p.record('challenge:wrecker:score') === 9000 && p.save.achievements.challenge_gold, 'challenge');
  // failed / medal-less runs and lower-is-better times never write a '最高点' score record
  p.note('challenge', { id: 'colossus', medal: null, score: 300 });
  p.note('challenge', { id: 'colossus2', medal: 'gold', score: 120, lowerIsBetter: true });
  ok(p.record('challenge:colossus:score') == null && p.record('challenge:colossus2:score') == null, 'no bogus challenge score record');
  p.note('someCustomFact', { a: 1 });
  ok(p.stats.notes.someCustomFact === 1, 'custom note counted');
  // hard landing: judged after the fall damage, so a fatal landing does not count
  g.events.emit('player:land', { player: g.player, speed: 30 }); g.player.alive = false; p.update(0.016); g.player.alive = true;
  ok(!p.save.achievements.hard_landing, 'fatal landing is not survived');
  g.events.emit('player:land', { player: g.player, speed: 22 }); p.update(0.016);
  ok(p.save.achievements.hard_landing, 'hard_landing after surviving');
  g.events.emit('ward:parry', { owner: g.player, projectile: { type: 'boulder' } });
  ok(p.save.achievements.parry_boulder && p.stats.parries === 1, 'parry boulder');
  // duel: tools only
  g.events.emit('mode:start', { mode: { id: 'duel' } });
  cast('stone_wall_tool_does_not_exist');
  const tool = CATALOGUE.find((e) => e.kind === 'tool').id;
  p._useT.clear(); cast(tool);
  g.player.hp = 8;
  p.note('duelWin', { rival: 'x', index: 0 });
  ok(p.stats.duelWins === 1 && p.save.achievements.duel_close && p.save.achievements.duel_tools, 'duel facts (close + tools only)');
  g.player.hp = 100;
  g.events.emit('mode:end', { mode: { id: 'duel' }, result: { outcome: 'victory', rivalIndex: 2 } });
  // bosses
  g.events.emit('boss:end', { actor: { type: 'colossus', alive: false, boss: { hp: 0 } } });
  g.events.emit('boss:end', { actor: { type: 'serpent', alive: true, boss: { hp: 100 } } });   // despawn, not a kill
  ok(p.save.achievements.boss_colossus && !p.save.achievements.boss_serpent, 'boss down only on death');
  // player death by own spell
  g.events.emit('kill', { target: g.player, source: g.player, type: 'fire' });
  ok(p.stats.deaths === 1 && p.save.achievements.self_hit, 'self kill');

  // records
  ok(p.setRecord('pve:normal:score', 100) === true && p.setRecord('pve:normal:score', 50) === false && p.setRecord('pve:normal:score', 150) === true, 'records higher');
  ok(p.setRecord('time', 30, false) === true && p.setRecord('time', 40, false) === false && p.setRecord('time', 20, false) === true, 'records lower');
  ok(p.records['pve:normal:score'] === 150 && p.record('missing') === null, 'records object');

  // summary / list
  const sum = p.summary();
  ok(sum.rank.level === p.rank.level && sum.achievements.done > 5 && sum.achievements.total === ACHIEVEMENTS.length && sum.tried.total === 156, 'summary');
  const list = p.achievementList();
  const hid = list.find((a) => a.id === 'inferno');
  ok(hid.name === '？？？' && !hid.done, 'hidden masked');
  ok(list.find((a) => a.id === 'kills_100').value === p.stats.kills && list.find((a) => a.id === 'kills_100').goal === 100, 'progress values');
  ok(p.achievements.length === list.length, 'achievements getter');
  ok(p._toasts.length <= 9, 'toast queue bounded');
  for (let i = 0; i < 20; i++) p.update(1);
  ok(g.toasts.length >= 3 && g.toasts.some((t) => t.includes('実績解除')), 'toasts drained over time');

  // debounced write: many events, few writes
  const w0 = store.writes;
  for (let i = 0; i < 300; i++) { g.events.emit('damage', { target: enemy('golem'), amount: 1, type: 'fire', source: g.player }); p.update(1 / 72); }
  ok(store.writes - w0 <= 2, `debounced writes (${store.writes - w0} in ~4 s)`);
  p.flush();
  const raw = JSON.parse(store.getItem(SAVE_KEY));
  ok(raw.v === 1 && raw.xp === p.rank.xp && raw.mastery.fireball.uses === 5 && raw.mastery.fireball.stars === undefined && raw.tried.includes('fireball'), 'save content');

  // persistence across a new instance
  const p2 = new Progress(fakeGame(), { storage: store });
  ok(p2.loadStatus === 'ok' && p2.rank.xp === p.rank.xp && p2.rank.level === p.rank.level && p2.mastery('fireball').stars === 1, 'reload restores rank + mastery');
  ok(p2.save.achievements.first_blood && p2.record('pve:normal:score') === 150 && p2.tried('fireball'), 'reload restores achievements / records / tried');

  // cosmetics
  ok(p2.equipCosmetic('crystal.ember') && !p2.equipCosmetic('trail.fracture') && p2.cosmetic('crystal').color, 'cosmetics gate by rank');

  // reset
  p2.reset();
  ok(p2.rank.level === 1 && p2.stats.kills === 0 && !p2.tried('fireball') && JSON.parse(store.getItem(SAVE_KEY)).xp === 0, 'reset wipes + writes');
}

// ------------------------------------------------------------------ corruption-safe load + no storage
{
  const store = new MemStorage();
  store.setItem(SAVE_KEY, '{"v":1,"xp":12');
  const p = new Progress(fakeGame(), { storage: store });
  ok(p.loadStatus === 'corrupt' && p.rank.level === 1 && store.getItem(`${SAVE_KEY}.corrupt`) === '{"v":1,"xp":12', 'corrupt save backed up + fresh');
  p.init(); p.update(4);
  ok(JSON.parse(store.getItem(SAVE_KEY)).v === 1, 'fresh save written over corrupt one');
  const throwing = { getItem() { throw new Error('denied'); }, setItem() { throw new Error('denied'); } };
  const p2 = new Progress(fakeGame(), { storage: throwing });
  p2.init(); p2.addXp(500); p2.update(5); p2.flush();
  ok(p2.loadStatus === 'nostorage' && p2.rank.level > 1, 'works without storage');
  const p3 = new Progress(fakeGame(), { storage: null });
  p3.init(); p3.update(1);
  ok(p3.loadStatus === 'nostorage', 'null storage');
  // newer save is read-only
  const st2 = new MemStorage();
  st2.setItem(SAVE_KEY, JSON.stringify({ v: 7, xp: 999 }));
  const p4 = new Progress(fakeGame(), { storage: st2 });
  p4.init(); p4.addXp(100); p4.update(5); p4.flush();
  ok(p4.readOnly && JSON.parse(st2.getItem(SAVE_KEY)).v === 7, 'newer save never overwritten');
}

console.log(`${fails ? 'FAIL' : 'PASS'} progress unit: ${passes} passed, ${fails} failed`);
process.exit(fails ? 1 : 0);
