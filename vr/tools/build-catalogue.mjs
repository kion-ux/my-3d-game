// Builds docs/arsenal.json, docs/ARSENAL.md and src/arsenal/catalogue.js from designed entry lists.
// Usage: node tools/build-catalogue.mjs <journal.jsonl | arsenal.json>
// (journal.jsonl = workflow journal with agents labelled design:<kind> / critique:<kind>; the critique wins.)
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
// args: one or more sources (journal.jsonl or arsenal.json; later sources win per kind), optional `--fixes fixes.json`
// (array of { id, fix: { field: value } } patches applied after loading, e.g. from a design review).
const argv = process.argv.slice(2);
const fixIdx = argv.indexOf('--fixes');
const fixesFile = fixIdx >= 0 ? argv.splice(fixIdx, 2)[1] : null;
const sources = argv;
if (!sources.length) { console.error('usage: node tools/build-catalogue.mjs <journal.jsonl|arsenal.json>... [--fixes fixes.json]'); process.exit(1); }

const KINDS = ['spell', 'weapon', 'item', 'tool'];
const CATEGORIES = {
  spell: ['fire', 'frost', 'storm', 'wind', 'earth', 'void', 'light', 'rift', 'water', 'nature', 'arcane', 'time', 'sound', 'metal', 'shadow', 'morph', 'summon'],
  weapon: ['blade', 'axe', 'dagger', 'blunt', 'polearm', 'chain', 'fist', 'bow', 'wand', 'throwing', 'shield', 'gun'],
  item: ['potion', 'bomb', 'scroll', 'rune', 'charm'],
  tool: ['build', 'move', 'terrain', 'utility'],
};
const CATEGORY_LABELS = { fire: '炎', frost: '氷', storm: '雷', wind: '風', earth: '地', void: '虚', light: '光', rift: '断', water: '水', nature: '森', arcane: '秘', time: '刻', sound: '響', metal: '鋼', shadow: '影', morph: '変', summon: '召', blade: '剣', axe: '斧', dagger: '短剣', chain: '鎖鞭', fist: '拳', blunt: '鈍器', polearm: '長柄', bow: '弓', wand: '杖', throwing: '投擲', shield: '盾', gun: '魔銃', potion: '薬', bomb: '爆弾', scroll: '巻物', rune: '符', charm: '護符', build: '建築', move: '移動', terrain: '地形', utility: '便利' };
const KIND_LABELS = { spell: '魔法', weapon: '武器', item: 'アイテム', tool: '道具' };

// The 10 core spells implemented in src/magic/spells (numbers from docs/DESIGN.md).
const CORE = [
  { id: 'fireball', category: 'fire', name: '火球', glyph: '火', color: '#ff7a2a', cost: 12, cooldown: 0.35, rarity: 1, description: 'ためて投げる火の玉。爆発して燃え広がる' },
  { id: 'lightning', category: 'storm', name: '雷撃', glyph: '雷', color: '#c9b8ff', cost: 15, cooldown: 0.4, rarity: 1, description: '稲妻を放つ。敵へ連鎖し、濡れた相手に特効' },
  { id: 'frost', category: 'frost', name: '氷霜', glyph: '氷', color: '#8fe3ff', cost: 10, cooldown: 0.1, rarity: 1, description: '冷気の円錐。水を凍らせ、敵を凍結させる' },
  { id: 'gust', category: 'wind', name: '突風', glyph: '風', color: '#d8f5e6', cost: 10, cooldown: 0.5, rarity: 1, description: '衝撃波で吹き飛ばす。引けば引き寄せる' },
  { id: 'rift', category: 'rift', name: '断弧', glyph: '断', color: '#ff3b4e', cost: 25, cooldown: 0.8, rarity: 3, description: '振った軌道の刃が飛び、万物を両断する' },
  { id: 'earth', category: 'earth', name: '隆起', glyph: '岩', color: '#d0a060', cost: 15, cooldown: 0.5, rarity: 1, description: '地面から石柱を突き上げる。引けば壁になる' },
  { id: 'gravity', category: 'void', name: '重力核', glyph: '重', color: '#8a6bff', cost: 30, cooldown: 2, rarity: 3, description: '全てを吸い寄せる核を投げ、最後に炸裂させる' },
  { id: 'ward', category: 'arcane', name: '結界', glyph: '盾', color: '#ffe9a8', cost: 4, cooldown: 0, rarity: 1, description: '障壁を張る。出した直後に受ければ跳ね返す' },
  { id: 'summon', category: 'earth', name: '召喚：石守', glyph: '召', color: '#9ad07a', cost: 45, cooldown: 3, rarity: 3, description: '味方の石の守護者を呼び出す（最大2体）' },
  { id: 'meteor', category: 'fire', name: '隕星', glyph: '星', color: '#ffb347', cost: 0, cooldown: 1, rarity: 5, ult: true, description: '必殺。魔法陣の地点へ隕石を落とす' },
].map((e) => ({ kind: 'spell', core: true, gesture: 'see docs/DESIGN.md', behaviour: 'core spell implemented in src/magic/spells', visuals: '', fun: '', ...e }));

function loadLists(files) {
  const labels = new Map(); // key/agentId -> label
  const results = new Map(); // label -> entries
  for (const file of files) {
   const text = fs.readFileSync(file, 'utf8');
   if (file.endsWith('.json')) {
     for (const kind of KINDS) { const l = JSON.parse(text).filter((e) => !e.core && e.kind === kind); if (l.length) results.set(`design:${kind}`, l); }
     continue;
   }
   for (const line of text.split('\n')) {
    if (!line.trim()) continue;
    let o; try { o = JSON.parse(line); } catch { continue; }
    if (o.type === 'started') { if (o.key) labels.set(o.key, o.label); if (o.agentId) labels.set(o.agentId, o.label); }
    if (o.type === 'result') {
      const label = o.label || labels.get(o.key) || labels.get(o.agentId);
      let v = o.result ?? o.value ?? o.output ?? o.data;
      if (typeof v === 'string') { try { v = JSON.parse(v); } catch { /* keep */ } }
      const entries = v && v.entries;
      if (label && Array.isArray(entries) && entries.length) results.set(label, entries);
    }
   }
  }
  const out = [];
  for (const kind of KINDS) {
    const list = results.get(`critique:${kind}`) || results.get(`design:${kind}`) || [];
    console.log(`${kind}: ${list.length} entries (${results.has(`critique:${kind}`) ? 'critiqued' : results.has(`design:${kind}`) ? 'design only' : 'MISSING'})`);
    for (const e of list) out.push({ ...e, kind });
  }
  return out;
}

const snake = (s) => String(s || '').trim().toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '');
const problems = [];
const seen = new Set(CORE.map((e) => e.id));
const entries = [...CORE];
const fixes = new Map();
if (fixesFile) for (const f of JSON.parse(fs.readFileSync(fixesFile, 'utf8'))) if (f && f.id && f.fix) fixes.set(f.id, { ...(fixes.get(f.id) || {}), ...f.fix });
for (const raw of loadLists(sources)) {
  const e = { ...raw, ...(fixes.get(raw.id) || {}) };
  if (fixes.has(raw.id)) problems.push(`review fix applied: ${raw.id} (${Object.keys(fixes.get(raw.id)).join(', ')})`);
  e.id = snake(e.id) || snake(e.name);
  if (!KINDS.includes(e.kind)) { problems.push(`bad kind ${e.id}`); continue; }
  if (!CATEGORIES[e.kind].includes(e.category)) {
    const guess = CATEGORIES[e.kind].find((c) => String(e.category || '').toLowerCase().includes(c));
    problems.push(`category ${e.id}: '${e.category}' -> '${guess || CATEGORIES[e.kind][0]}'`);
    e.category = guess || CATEGORIES[e.kind][0];
  }
  let id = e.id, n = 2;
  while (seen.has(id)) id = `${e.id}_${n++}`;
  if (id !== e.id) problems.push(`duplicate id ${e.id} -> ${id}`);
  e.id = id; seen.add(id);
  e.glyph = [...String(e.glyph || e.name || '?')][0];
  if (!/^#[0-9a-fA-F]{6}$/.test(e.color || '')) { problems.push(`colour ${e.id}: '${e.color}'`); e.color = '#cfd8ff'; }
  e.cost = Math.max(0, +e.cost || 0); e.cooldown = Math.max(0, +e.cooldown || 0);
  e.rarity = Math.min(5, Math.max(1, Math.round(+e.rarity || 1)));
  e.ult = !!e.ult; e.twoHanded = !!e.twoHanded;
  entries.push(e);
}
// display order: kind, then core first, then category order, then rarity
const kOrder = (e) => KINDS.indexOf(e.kind) * 1e6 + (e.core ? 0 : 1e5) + CATEGORIES[e.kind].indexOf(e.category) * 1e3 + e.rarity * 10;
entries.sort((a, b) => kOrder(a) - kOrder(b));
const names = new Map();
for (const e of entries) { if (names.has(e.name)) problems.push(`duplicate name ${e.name}: ${names.get(e.name)} / ${e.id}`); names.set(e.name, e.id); }

fs.mkdirSync(path.join(ROOT, 'src/arsenal'), { recursive: true });
fs.writeFileSync(path.join(ROOT, 'docs/arsenal.json'), JSON.stringify(entries, null, 1));

const meta = entries.map((e) => {
  const m = { id: e.id, kind: e.kind, category: e.category, name: e.name, glyph: e.glyph, color: e.color, cost: e.cost, cooldown: e.cooldown, rarity: e.rarity, description: e.description };
  if (e.ult) m.ult = true; if (e.twoHanded) m.twoHanded = true; if (e.core) m.core = true;
  return m;
});
fs.writeFileSync(path.join(ROOT, 'src/arsenal/catalogue.js'),
  `// GENERATED by tools/build-catalogue.mjs from docs/arsenal.json — metadata of all ${entries.length} arsenal entries (display order).\n` +
  `// Behaviour lives in src/magic/spells (core) and src/arsenal/<kind>/*.js; specs in docs/ARSENAL.md.\n` +
  `export const CATALOGUE = [\n${meta.map((m) => '  ' + JSON.stringify(m)).join(',\n')},\n];\n` +
  `export const CATEGORY_LABELS = ${JSON.stringify(CATEGORY_LABELS)};\n` +
  `export const KIND_LABELS = ${JSON.stringify(KIND_LABELS)};\n` +
  `export const CATEGORIES = ${JSON.stringify(CATEGORIES)};\n` +
  `export const CATALOGUE_BY_ID = new Map(CATALOGUE.map((e) => [e.id, e]));\n`);

const count = (f) => entries.filter(f).length;
let md = `# MAGIA FRACTA — アーセナル全${entries.length}種（魔導書・武具庫）\n\n` +
  `GENERATED by \`tools/build-catalogue.mjs\`. Metadata: \`src/arsenal/catalogue.js\`. Full data: \`docs/arsenal.json\`.\n\n` +
  `| 種別 | 数 | カテゴリ内訳 |\n|---|---|---|\n` +
  KINDS.map((k) => `| ${KIND_LABELS[k]} | ${count((e) => e.kind === k)} | ${CATEGORIES[k].map((c) => `${CATEGORY_LABELS[c]} ${count((e) => e.kind === k && e.category === c)}`).join(' / ')} |`).join('\n') + '\n';
for (const k of KINDS) {
  md += `\n## ${KIND_LABELS[k]}（${k}）\n\n| id | 名前 | 字 | 分類 | 消費 | CT | ★ | 説明 |\n|---|---|---|---|---|---|---|---|\n`;
  for (const e of entries.filter((x) => x.kind === k)) {
    md += `| \`${e.id}\` | ${e.name}${e.ult ? '（必殺）' : ''} | ${e.glyph} | ${CATEGORY_LABELS[e.category]} | ${e.cost} | ${e.cooldown} | ${e.rarity} | ${String(e.description).replace(/\|/g, '/')} |\n`;
  }
  md += `\n### Implementation notes — ${k}\n`;
  for (const e of entries.filter((x) => x.kind === k && !x.core)) {
    md += `\n**\`${e.id}\` ${e.name}** (${e.category}, cost ${e.cost}, cd ${e.cooldown}s${e.twoHanded ? ', two-handed' : ''}${e.ult ? ', ULT' : ''})\n` +
      `- Gesture: ${e.gesture}\n- Behaviour: ${e.behaviour}\n- Visuals: ${e.visuals}\n- Fun: ${e.fun}\n`;
  }
}
fs.writeFileSync(path.join(ROOT, 'docs/ARSENAL.md'), md);

console.log(`total ${entries.length}:`, KINDS.map((k) => `${k} ${count((e) => e.kind === k)}`).join(', '));
if (problems.length) console.log('fixed/flagged:\n - ' + problems.join('\n - '));
