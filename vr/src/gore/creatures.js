// Creature body classes (package G8, design gore.md 2.12, decisions D7 / D8 / D17): who bleeds what.
// Stone constructs, wood and summoned spirit bodies NEVER bleed and stay exactly as they were (chips, splinters, motes);
// humans bleed red, chitin insects bleed ichor, organic chunk creatures ('flesh': beasts, beast transformation forms)
// bleed red and use the flesh / organ piece materials (src/destruct/materials.js, PATTERN.MEAT / ORGAN).
// Tone guard rail (D17): gore only on combatants. An actor with def.noGore / noGore, or on the 'neutral' team, is
// classed 'inert' (no blood, no wounds, never cut into flesh).
//
//   bodyOf(actor) -> row { bleed: 'red'|'ichor'|null, hit: burst preset, cut: 'anatomy'|'chunk'|'none', wounds }
//   bodyKey(actor) -> 'human' | 'flesh' | 'chitin' | 'stone' | 'wood' | 'spirit' | 'inert' | '_<type>' (registered)
//   registerBodyClass(typeId, 'flesh' | { bleed, hit, cut, wounds })   content packs, mods, open-world creatures
//   new Creatures(game, gore).hitFx(target, point, dir, k)   hit feedback by body class and gore level
export const BODY = {
  human: { bleed: 'red', hit: 'bloodBurst', cut: 'anatomy', wounds: true },
  flesh: { bleed: 'red', hit: 'bloodBurst', cut: 'chunk', wounds: false },  // organic chunk creatures (beasts)
  chitin: { bleed: 'ichor', hit: 'ichorBurst', cut: 'chunk', wounds: false },
  stone: { bleed: null, hit: 'stoneChips', cut: 'chunk', wounds: false },
  wood: { bleed: null, hit: 'woodSplinters', cut: 'chunk', wounds: false },
  spirit: { bleed: null, hit: 'magicSparkle', cut: 'chunk', wounds: false },
  inert: { bleed: null, hit: 'bloodless', cut: 'none', wounds: false },      // noGore / neutral (D17)
};

/** actor type id -> BODY key: the roster decision of design 2.12 (16 built-in types). */
export const TYPE_BODY = {
  rival: 'human',
  bomber: 'chitin',
  golem: 'stone', guardian: 'stone', brute: 'stone', archer: 'stone', knight: 'stone', 'knight.shield': 'stone',
  shaman: 'stone', colossus: 'stone', serpent: 'stone',
  wisp: 'spirit', wolf: 'spirit', drake: 'spirit', spirit_knight: 'spirit',
  dummy: 'wood',
};

/** Tone guard rail: true when the actor must never show gore (def.noGore, actor.noGore, neutral team). */
export function noGore(actor) {
  return !!(actor && (actor.noGore || actor.def?.noGore || actor.team === 'neutral'));
}

/** BODY key of an actor: noGore -> inert; def.body ?? TYPE_BODY[type] ?? (avatar ? human : stone). */
export function bodyKey(actor) {
  if (!actor) return 'stone';
  if (noGore(actor)) return 'inert';
  const k = actor.def?.body ?? TYPE_BODY[actor.type];
  if (typeof k === 'string' && BODY[k]) return k;
  return actor.avatar ? 'human' : 'stone';
}

/** Body class row: actor.def.body ?? TYPE_BODY[actor.type] ?? (actor.avatar ? human : stone). */
export function bodyOf(actor) {
  if (!actor) return BODY.stone;
  if (noGore(actor)) return BODY.inert;
  const k = actor.def?.body ?? TYPE_BODY[actor.type];
  if (k && typeof k === 'string' && BODY[k]) return BODY[k];
  if (k && typeof k === 'object') return k;
  return actor.avatar ? BODY.human : BODY.stone;
}

/** Content packs, mods, open-world creatures: typeId -> a BODY key or a row object. */
export function registerBodyClass(typeId, cls) {
  if (!typeId || !cls) return false;
  if (typeof cls === 'string') { if (!BODY[cls]) return false; TYPE_BODY[typeId] = cls; return true; }
  const key = `_${typeId}`;
  const bleed = cls.bleed === 'red' || cls.bleed === 'ichor' ? cls.bleed : null;
  BODY[key] = { bleed, hit: typeof cls.hit === 'string' ? cls.hit : (bleed === 'ichor' ? 'ichorBurst' : bleed ? 'bloodBurst' : 'bloodless'), cut: cls.cut || 'chunk', wounds: !!cls.wounds };
  TYPE_BODY[typeId] = key;
  return true;
}

export class Creatures {
  constructor(game, gore) { this.game = game; this.gore = gore; this.counters = { bled: 0, dry: 0 }; }
  init(gore) {}
  bodyOf(actor) { return bodyOf(actor); }
  registerBodyClass(typeId, cls) { return registerBodyClass(typeId, cls); }

  /**
   * Hit feedback at the contact point. Bleeding bodies: blood / ichor (standard, max) or today's light burst
   * ('bloodless', at magic / off). Non-bleeding bodies: the actor's own def.hitBurst (stone chips, splinters, motes),
   * exactly as before. k = burst scale (Actor passes its old burst scale).
   */
  hitFx(target, point, dir, k = 1) {
    if (!point) return true;
    const ps = this.game.particles;
    const body = bodyOf(target);
    if (body.bleed) {
      if (this.gore.cfg.blood) {
        this.counters.bled++;
        this.gore.bleedAt(point, dir, Math.max(0.4, Math.min(1.6, k * 1.6)), body.bleed);
        ps?.burst?.('bloodless', point, 0.35 * k, dir, { count: 0.4 });     // a short contact flash, readable impact
      } else ps?.burst?.('bloodless', point, 0.7 * k, dir);
      return true;
    }
    this.counters.dry++;
    // an actor with no body class at all (unknown / mod type, no def.body) keeps today's look
    const classed = !!(target && (target.def?.body || TYPE_BODY[target.type]));
    const hb = target?.def?.hitBurst;
    const preset = hb && hb !== 'bloodless' ? hb : (classed ? body.hit : (hb || 'bloodless'));
    ps?.burst?.(preset, point, k, dir);
    return true;
  }
}
