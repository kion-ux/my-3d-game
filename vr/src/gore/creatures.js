// Creature body classes (package G8, design gore.md 2.12): who bleeds what. Stone, wood and spirit bodies never bleed.
// STUB created by G1 with the BODY table of the design; G8 completes TYPE_BODY, hitFx and the flesh materials.
export const BODY = {
  human: { bleed: 'red', hit: 'bloodBurst', cut: 'anatomy', wounds: true },
  flesh: { bleed: 'red', hit: 'bloodBurst', cut: 'chunk', wounds: false },
  chitin: { bleed: 'ichor', hit: 'ichorBurst', cut: 'chunk', wounds: false },
  stone: { bleed: null, hit: 'stoneChips', cut: 'chunk', wounds: false },
  wood: { bleed: null, hit: 'woodSplinters', cut: 'chunk', wounds: false },
  spirit: { bleed: null, hit: 'magicSparkle', cut: 'chunk', wounds: false },
};
/** actor type id -> BODY key (G8 fills the roster). */
export const TYPE_BODY = { rival: 'human' };

/** Body class row: actor.def.body ?? TYPE_BODY[actor.type] ?? (actor.avatar ? human : stone). */
export function bodyOf(actor) {
  if (!actor) return BODY.stone;
  const k = actor.def?.body ?? TYPE_BODY[actor.type];
  if (k && BODY[k]) return BODY[k];
  if (k && typeof k === 'object') return k;
  return actor.avatar ? BODY.human : BODY.stone;
}

/** Content packs, mods, open-world creatures: typeId -> a BODY key or a row object. */
export function registerBodyClass(typeId, cls) {
  if (!typeId || !cls) return false;
  if (typeof cls === 'string') { if (!BODY[cls]) return false; TYPE_BODY[typeId] = cls; return true; }
  const key = `_${typeId}`;
  BODY[key] = { bleed: cls.bleed ?? null, hit: cls.hit || 'bloodless', cut: cls.cut || 'chunk', wounds: !!cls.wounds };
  TYPE_BODY[typeId] = key;
  return true;
}

export class Creatures {
  constructor(game, gore) { this.game = game; this.gore = gore; }
  init(gore) {}
  bodyOf(actor) { return bodyOf(actor); }
  registerBodyClass(typeId, cls) { return registerBodyClass(typeId, cls); }
  // hitFx(target, point, dir, k) -> return false to fall back to the default burst. Not defined in the stub: game.gore
  // then plays today's 'bloodless' burst. G8 adds it.
}
