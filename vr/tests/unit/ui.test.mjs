// Node unit test for UI logic (no browser): spell-wheel sector mapping, room-code sanitising and the
// arsenal registry adapter (filters, favourites add / replace-oldest / swap, persistence).
// Run: timeout 60 node tests/unit/ui.test.mjs
import { sectorOf } from '../../src/ui/SpellWheel.js';
import { sanitizeCode, sanitizePlayerName } from '../../src/ui/Menus.js';
import { Registry, FAV_SLOTS } from '../../src/ui/Registry.js';

let fails = 0;
const ok = (c, m) => { console.log(`${c ? 'ok  ' : 'FAIL'} ${m}`); if (!c) fails++; };

// --- wheel sectors: 9 sectors clockwise from the top
ok(sectorOf(0, 1) === 0, 'up -> sector 0');
ok(sectorOf(1, 0) === 2, 'right -> sector 2 (80..100 deg)');
ok(sectorOf(0, -1) === 4 || sectorOf(0, -1) === 5, 'down -> sector 4/5 boundary');
ok(sectorOf(-1, 0.05) === 7, 'left -> sector 7');
ok(sectorOf(-0.8, 0.8) === 8, 'up-left -> sector 8 (すべて…)');
ok(sectorOf(-0.3, 1) === 0, 'slightly left of up -> still sector 0');

// --- room codes
ok(sanitizeCode('ab-c1 0io9xyz') === 'ABC9XY', `sanitizeCode strips I/O/0/1 and limits to 6 (${sanitizeCode('ab-c1 0io9xyz')})`);
ok(sanitizeCode('') === '', 'sanitizeCode empty');

// --- registry with a 150-entry mock
const kinds = [['spell', 60, ['fire', 'frost', 'wind']], ['weapon', 40, ['blade', 'bow']], ['item', 25, ['potion']], ['tool', 25, ['build', 'utility']]];
const defs = [];
for (const [kind, n, cats] of kinds) for (let i = 0; i < n; i++) defs.push({ id: `${kind}_${i}`, kind, category: cats[i % cats.length], name: `${kind}${i}`, glyph: '火', color: '#ff8800' });
let saves = 0;
const equipped = [];
const game = {
  settings: { favorites: null }, saveSettings() { saves++; }, reportError(w, e) { throw e; },
  spells: { list: defs, defs: new Map(defs.map((d) => [d.id, d])), favorites: null,
    localCaster: { loadout: { left: 'spell_1', right: 'spell_0' }, setSpell(side, id) { this.loadout[side] = id; equipped.push([side, id]); } } },
};
const reg = new Registry(game);
ok(reg.size === 150, 'registry indexes 150 entries');
ok(reg.kinds().map((k) => k.id).join() === 'spell,weapon,item,tool', 'kinds in canonical order');
ok(reg.filtered('spell', 'fire').length === 20 && reg.filtered('spell', 'fire') === reg.filtered('spell', 'fire'), 'category filter is cached');
ok(reg.equippedId('right') === 'spell_0', 'equipped id from loadout');
ok(reg.equip('left', 'weapon_3') && equipped[0][1] === 'weapon_3' && reg.equippedId('left') === 'weapon_3', 'equip goes through setSpell');

const right = reg.favorites('right');
ok(right.length === FAV_SLOTS && right[0] === 'spell_0', 'default favourites (right) are the first spells');
ok(reg.favorites('left')[0] === 'spell_8', 'default favourites (left) are the next spells');
// fill: no empty slots -> replaces the oldest (slot 0 by default stamps)
const s1 = reg.addFavorite('right', 'weapon_0');
ok(s1 === 0 && reg.favorites('right')[0] === 'weapon_0', `addFavorite replaces the oldest slot (${s1})`);
const s2 = reg.addFavorite('right', 'weapon_1');
ok(s2 === 1, `next add replaces the next-oldest (${s2})`);
ok(reg.addFavorite('right', 'weapon_1') === -1, 'adding a present id is a no-op');
ok(game.settings.favorites && game.settings.favorites.right[1] === 'weapon_1' && saves >= 2, 'favourites persisted via settings + saveSettings()');
// swap: putting an existing id in another slot moves it (an id appears once)
reg.setFavorite('right', 5, 'weapon_0');
const r2 = reg.favorites('right');
ok(r2[5] === 'weapon_0' && r2[0] === 'spell_5' && r2.filter((x) => x === 'weapon_0').length === 1, 'setFavorite swaps duplicates');
// unknown ids are hidden but kept in the store
game.spells.favorites.left[2] = 'nope';
ok(reg.favorites('left')[2] === null && game.spells.favorites.left[2] === 'nope', 'unknown ids read as empty without wiping the store');
// empty (or unknown) slots are preferred over replacing the oldest
game.spells.favorites.left[4] = null;
ok(reg.addFavorite('left', 'tool_3') === 2, 'addFavorite fills the first empty/unknown slot');
ok(reg.addFavorite('left', 'tool_4') === 4, 'then the next empty slot');

// restore from persisted settings in a fresh registry
const game2 = { settings: JSON.parse(JSON.stringify(game.settings)), saveSettings() {}, spells: { list: defs, defs: game.spells.defs, favorites: null } };
const reg2 = new Registry(game2);
ok(reg2.favorites('right')[5] === 'weapon_0', 'favourites restored from settings.favorites');

// fallback registry while the magic system is a stub
const reg3 = new Registry({ settings: {}, spells: { __null: true } });
ok(reg3.isFallback && reg3.size >= 10 && reg3.favorites('right').filter(Boolean).length === FAV_SLOTS, 'fallback registry has 8 favourites');

// online display name (settings.playerName)
ok(sanitizePlayerName('  黎明の<カイ>\u200b  ') === '黎明のカイ', 'player name strips markup / invisible chars and trims');
ok(Array.from(sanitizePlayerName('あいうえおかきくけこさしすせそ')).length === 12, 'player name capped at 12 characters');
ok(sanitizePlayerName('A B ', false) === 'A B ', 'untrimmed while typing');

if (fails) { console.log(`FAIL ui unit (${fails})`); process.exit(1); }
console.log('PASS ui unit');
