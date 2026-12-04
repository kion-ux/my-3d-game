// The 10 core spells in wheel order + fusions. Registered by Spells.js (everything else comes from src/arsenal).
import fireball from './fireball.js';
import lightning from './lightning.js';
import frost from './frost.js';
import gust from './gust.js';
import rift from './rift.js';
import earth from './earth.js';
import gravity from './gravity.js';
import ward from './ward.js';
import summon from './summon.js';
import meteor from './meteor.js';
import { FUSIONS } from './fusions.js';

export const CORE_SPELLS = [fireball, lightning, frost, gust, rift, earth, gravity, ward, summon, meteor];
export { FUSIONS };
export { voidWell, VoidWell } from './gravity.js';
export { Ward, wardHit } from './ward.js';
export { RiftBlade, swingBasis } from './rift.js';
export { EarthPillar, erupt } from './earth.js';
export { MeteorStrike } from './meteor.js';
