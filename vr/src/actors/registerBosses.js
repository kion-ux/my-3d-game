// ACTORS-B registration: the rival mage and the two bosses plug into the actor system through the public extension
// point (actors.registerType). Actors.init calls this once (see the import line requested from the lead); it is
// idempotent, so tests may also call it directly: (await import('/src/actors/registerBosses.js')).default(game.actors).
import { Rival } from './Rival.js';
import { Colossus } from './Colossus.js';
import { Serpent } from './Serpent.js';

export const BOSS_TYPES = [['rival', Rival], ['colossus', Colossus], ['serpent', Serpent]];

export default function registerBosses(actors) {
  if (!actors || typeof actors.registerType !== 'function') return 0;
  let n = 0;
  for (const [name, cls] of BOSS_TYPES) {
    if (actors.types?.get?.(name) === cls) continue;
    actors.registerType(name, cls);
    n++;
  }
  return n;
}

export { Rival, Colossus, Serpent };
