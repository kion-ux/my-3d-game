// Human fighters (design sandbox.md 2.3.2): a fighter is a Rival (src/actors/Rival.js) with a KIT — avatar look,
// right / left arsenal ids and spells — driven by the generic archetype scripts of src/actors/rivalScripts.js.
// Kits resolve their weapons at registration as "the first def of category X whose archetype the AI supports", so
// the list follows the arsenal expansion without edits. Each kit is a spawn-book entry 'core:kit.<id>' (cat
// 'fighter', sub 'kit'); 自由編成 'core:kit.custom' builds a kit from params (weapon kind + number per hand, spell
// set, fighting style). Weapons the AI cannot use (bow, chain, tether, untagged items / tools) are listed by
// 'core:kit.unsupported' as 「AI未対応」 and never put into a fighter's hands.
//
//   sandbox.fighters.registerKit(kit)        kit = { id, name, glyph, desc, look, right, left, spells, style, skill }
//                                            right / left = arsenal id, or { cat: 'blade' | ..., n: 0, twoHanded?: bool }
//   sandbox.fighters.kits() -> FighterKit[]  resolved (right / left are ids or null)
//   sandbox.fighters.spawnFighter(pos, yaw, kit, opts) -> Rival | null     opts = { team, hpScale, ai }
//   sandbox.fighters.supported(def) -> bool  sandbox.fighters.unsupported() -> [{ id, name, arch }]
//   sandbox.fighters.alive -> number         (Quest: more than 2 alive -> avatars.maxLod0 = 2, restored after)
import { aiSupport, archOf, SUPPORTED_ARCHS } from '../actors/rivalScripts.js';
import { S } from '../ui/strings.js';

const T = S.sbx;
const SPELLSETS = [
  { id: 'none', label: 'なし', spells: [] },
  { id: 'fire', label: '火', spells: ['fireball', 'ward'] },
  { id: 'storm', label: '雷', spells: ['lightning', 'gust'] },
  { id: 'frost', label: '氷', spells: ['frost', 'ward'] },
  { id: 'guard', label: '守り', spells: ['ward', 'gust'] },
];
const HAND_CATS = ['none', 'blade', 'blunt', 'polearm', 'wand', 'throwing', 'gun', 'shield'];
const CAT_LABEL = { none: 'なし', blade: '刀剣', blunt: '鈍器', polearm: '長柄', wand: '杖', throwing: '投擲', gun: '銃', shield: '盾' };

/** The core kits (original names). Weapons are resolved against the live arsenal. */
export const CORE_KITS = [
  { id: 'swordsman', name: '剣士', glyph: '剣', desc: '片手剣で斬り込み、結界で身を守る', right: { cat: 'blade' }, left: null, spells: ['ward'], style: 'rush', look: 0, colors: { primary: '#3a4a6a', secondary: '#d8d0c0', accent: '#9adfff' } },
  { id: 'shieldbearer', name: '盾兵', glyph: '盾', desc: '鈍器と盾。守りを固めてにじり寄る', right: { cat: 'blunt' }, left: { cat: 'shield' }, spells: [], style: 'guard', look: 1, colors: { primary: '#5a4a32', secondary: '#c8b890', accent: '#e8c060' } },
  { id: 'lancer', name: '槍兵', glyph: '槍', desc: '長柄の武器の間合いで戦い、突風で押し返す', right: { cat: 'polearm' }, left: null, spells: ['gust'], style: 'rush', look: 2, colors: { primary: '#2a5a3a', secondary: '#d0d8c0', accent: '#8fe08a' } },
  { id: 'gunner', name: '魔銃士', glyph: '銃', desc: '魔銃で間合いを取りつつ撃つ', right: { cat: 'gun' }, left: null, spells: ['ward'], style: 'skirmish', look: 3, colors: { primary: '#2a2a34', secondary: '#c0c4cc', accent: '#ff9a4a' } },
  { id: 'thrower', name: '投擲兵', glyph: '投', desc: '両手の投げ物を次々に投げる', right: { cat: 'throwing' }, left: { cat: 'throwing', n: 1 }, spells: [], style: 'skirmish', look: 4, colors: { primary: '#6a3a2a', secondary: '#e0c8a8', accent: '#ffd27a' } },
  { id: 'wandmage', name: '杖術士', glyph: '杖', desc: '杖の術と氷・結界の魔法', right: 'thunder_caller_rod', left: null, spells: ['frost', 'ward'], style: 'skirmish', look: 5, colors: { primary: '#3a2a5a', secondary: '#d8d0e8', accent: '#c09aff' } },
  { id: 'mage', name: '魔導士', glyph: '術', desc: '火球・雷・結界・突風を使い分ける', right: null, left: null, spells: ['fireball', 'lightning', 'ward', 'gust'], style: 'caster', look: 6, colors: { primary: '#5a2a2a', secondary: '#e8dcd0', accent: '#ff7a5a' } },
  { id: 'berserker', name: '狂戦士', glyph: '狂', desc: '剣と鈍器の二刀流で暴れ回る', right: { cat: 'blade', n: 1 }, left: { cat: 'blunt', n: 2 }, spells: [], style: 'rush', skill: 0.5, look: 7, colors: { primary: '#4a1a1a', secondary: '#c8a890', accent: '#ff4a3a' } },
];

export class Fighters {
  constructor(game, sandbox) {
    this.game = game;
    this.sb = sandbox;
    this._kits = new Map();
    this._resolved = null; this._resVer = -1;
    this._lod = null;            // saved avatars.maxLod0 while the Quest cap is lowered
    this.alive = 0;
    this._t = 0;
    for (const k of CORE_KITS) this._kits.set(`core:kit.${k.id}`, k);
  }

  // ------------------------------------------------------------------ arsenal queries
  _defs() { return this.game.spells?.defs; }

  /** True when a held def has a generic AI script (spells: always). */
  supported(def) { return !!def && aiSupport(def).ok; }

  /** Weapons the AI can use, by category, in arsenal order, one-handed first when asked. */
  weapons(cat, oneHanded = false) {
    const out = [], defs = this._defs();
    if (!defs) return out;
    defs.forEach((d) => {
      if (!d || d.hidden || d.kind !== 'weapon' || d.category !== cat || !this.supported(d)) return;
      if (oneHanded && d.twoHanded) return;
      out.push(d);
    });
    return out;
  }

  /** Arsenal entries (weapon / item / tool) a fighter cannot hold (shown as 「AI未対応」). */
  unsupported() {
    const out = [], defs = this._defs();
    if (!defs) return out;
    defs.forEach((d) => {
      if (!d || d.hidden || (d.kind !== 'weapon' && d.kind !== 'item' && d.kind !== 'tool')) return;
      if (!this.supported(d)) out.push({ id: d.id, name: d.name || d.id, arch: archOf(d) || '-', kind: d.kind, category: d.category });
    });
    return out;
  }

  _resolveHand(spec, twoOk) {
    if (!spec) return null;
    const defs = this._defs();
    if (typeof spec === 'string') { const d = defs?.get(spec); return d && this.supported(d) ? spec : null; }
    let list = this.weapons(spec.cat, !twoOk);
    if (!list.length) list = this.weapons(spec.cat, false);
    if (!list.length) return null;
    return list[Math.min(list.length - 1, spec.n || 0)].id;
  }

  /** A kit with its weapons resolved to arsenal ids (null hands when nothing fits). */
  resolve(k) {
    const right = this._resolveHand(k.right, !!k.right?.twoHanded);
    const rd = right ? this._defs()?.get(right) : null;
    const left = rd?.twoHanded ? null : this._resolveHand(k.left, false);
    const defs = this._defs();
    const spells = (k.spells || []).filter((s) => defs?.has?.(s)).slice(0, 4);
    return { ...k, right, left, spells, style: k.style || 'rush', skill: k.skill ?? 0.6, resolved: true };
  }

  registerKit(kit) {
    if (!kit || typeof kit.id !== 'string' || !/^[a-z0-9_.-]{2,24}$/.test(kit.id.replace(/^[a-z0-9_-]+:/, ''))) return null;
    const id = kit.id.includes(':') ? kit.id : `core:kit.${kit.id}`;
    this._kits.set(id, kit);
    this._registerEntry(id, kit);
    return id;
  }

  /** Remove a kit (mods unloading, sandbox SB15); its spawn-book entry is removed with the registry namespace. */
  unregisterKit(id) { const ok = this._kits.delete(id); if (ok) this.sb.registry.unregister(id); return ok; }

  kits() { return [...this._kits.values()].map((k) => this.resolve(k)); }

  /** Spawn one fighter (a Rival with the kit). */
  spawnFighter(pos, yaw, kit, opts = {}) {
    const A = this.game.actors;
    if (!A || A.__null || !A.types?.has?.('rival')) return null;
    const k = kit.resolved ? kit : this.resolve(kit);
    const lo = { id: k.id, name: k.name, right: k.right, left: k.left, spells: k.spells, style: k.style, skill: k.skill, look: k.look ?? 'random', colors: k.colors };
    const a = A.spawn('rival', pos, { team: opts.team || 'enemy', yaw, hpScale: opts.hpScale ?? 1, difficulty: k.skill, loadout: lo, name: k.name });
    return a || null;
  }

  // ------------------------------------------------------------------ spawn-book entries
  _registerEntry(id, kit) {
    const reg = this.sb.registry, self = this;
    const r = this.resolve(kit);
    const rn = r.right ? this._defs()?.get(r.right)?.name : null, ln = r.left ? this._defs()?.get(r.left)?.name : null;
    const desc = `${kit.desc || ''}（${T.fighterWeapon(rn, ln)}）`.slice(0, 60);
    reg.register({
      id: id.length <= 40 ? id : id.slice(0, 40), cat: 'fighter', sub: 'kit', name: kit.name, glyph: kit.glyph || String(kit.name).charAt(0), desc,
      source: 'custom', kit: id, override: true,
      footprint: { shape: 'disc', r: 0.34, h: 1.78 }, cost: { actors: 1, fighters: 1 },
      place: { snap: 'ground', face: 'player', front: '-z', maxCount: 4 },
      uses: ['count', 'team', 'ai', 'hp', 'formation'], net: 'actor',
      spawn: (ctx, pos, yaw, o) => self.spawnFighter(pos, yaw, self._kits.get(id) || kit, { team: o.team, hpScale: o.hp }),
    });
  }

  /** Register / refresh every kit entry + 自由編成 + the AI未対応 list (idempotent; the sandbox calls it on sync). */
  registerAll() {
    const reg = this.sb.registry, defs = this._defs();
    if (!defs || !defs.size) return;
    const ver = defs.size;
    if (this._resVer === ver && reg.get('core:kit.custom')) return;
    this._resVer = ver;
    for (const [id, k] of this._kits) this._registerEntry(id, k);
    const self = this;
    const handParam = (key, label, def) => ({ key, label, type: 'segment', def, options: HAND_CATS.filter((c) => c === 'none' || self.weapons(c).length).map((c) => ({ id: c, label: CAT_LABEL[c] })) });
    reg.register({
      id: 'core:kit.custom', cat: 'fighter', sub: 'custom', name: '自由編成', glyph: '自', source: 'custom', override: true,
      desc: '右手・左手の武器の種類と番号、魔法、戦い方を選ぶ（AIが使える武器だけ）',
      footprint: { shape: 'disc', r: 0.34, h: 1.78 }, cost: { actors: 1, fighters: 1 },
      place: { snap: 'ground', face: 'player', front: '-z', maxCount: 4 },
      uses: ['count', 'team', 'ai', 'hp', 'formation'], net: 'actor',
      params: [
        handParam('rc', '右手', 'blade'), { key: 'rn', label: '右手の番号', type: 'int', min: 1, max: 12, def: 1 },
        handParam('lc', '左手', 'none'), { key: 'ln', label: '左手の番号', type: 'int', min: 1, max: 12, def: 1 },
        { key: 'sp', label: '魔法', type: 'segment', def: 'none', options: SPELLSETS.map((s) => ({ id: s.id, label: s.label })) },
        { key: 'st', label: '戦い方', type: 'segment', def: 'rush', options: ['rush', 'guard', 'skirmish', 'caster'].map((s) => ({ id: s, label: T.styles[s] })) },
      ],
      spawn: (ctx, pos, yaw, o) => {
        const k = self.customKit(o.par || {});
        const a = self.spawnFighter(pos, yaw, k, { team: o.team, hpScale: o.hp });
        if (a && !ctx.sandbox._quietKit) ctx.say(`${k.name}：${T.fighterWeapon(defs.get(k.right)?.name, defs.get(k.left)?.name)}`);
        return a;
      },
    });
    const un = this.unsupported();
    reg.register({
      id: 'core:kit.unsupported', cat: 'fighter', sub: 'custom', name: T.aiUnsupported, glyph: '未', source: 'custom', override: true,
      desc: `戦士に持たせられない ${un.length} 種（弓・鎖・投網・道具など。自分で持てば使える）`,
      footprint: { shape: 'disc', r: 0.3, h: 1 }, uses: [], place: { snap: 'ground', maxCount: 1 },
      spawn: (ctx) => { ctx.say(`${T.aiUnsupported}：${un.slice(0, 8).map((x) => x.name).join('・')}${un.length > 8 ? ' …' : ''}`, 4); return null; },
    });
  }

  /** Kit from the 自由編成 params. */
  customKit(par) {
    const pick = (cat, n) => {
      if (!cat || cat === 'none') return null;
      const list = this.weapons(cat);
      return list.length ? list[Math.min(list.length - 1, Math.max(0, (n | 0) - 1))].id : null;
    };
    const right = pick(par.rc ?? 'blade', par.rn ?? 1);
    const rd = right ? this._defs()?.get(right) : null;
    const left = rd?.twoHanded ? null : pick(par.lc ?? 'none', par.ln ?? 1);
    const set = SPELLSETS.find((s) => s.id === par.sp) || SPELLSETS[0];
    return { id: 'custom', name: '傭兵', right, left, spells: set.spells.slice(), style: par.st || 'rush', skill: 0.6, look: 'random' };
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    this._t += dt;
    if (this._t < 0.5) return;
    this._t = 0;
    let n = 0;
    for (const th of this.sb.things) if (th.kind === 'actor' && th.ref.kit && th.ref.alive) n++;
    this.alive = n;
    // Quest: only the nearest 2 fighters get LOD0 avatars when more than 2 are alive (design 2.3.2 caps)
    const av = this.game.avatars;
    if (!av || av.__null || this.sb.tier !== 'quest') return;
    if (n > 2 && this._lod === null) { this._lod = av.maxLod0; av.maxLod0 = Math.min(2, av.maxLod0); }
    else if (n <= 2 && this._lod !== null) { av.maxLod0 = this._lod; this._lod = null; }
  }
}

export { SUPPORTED_ARCHS };
