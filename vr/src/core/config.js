// Global tunables. Systems keep their own detailed tunables in their own modules;
// this file holds values shared across systems and the quality tiers.

export const VERSION = '1.0.0';
// bump with any change to what a message means (2: hand quats are grips for flat senders too; crater edits carry
// flood as a negative depth and receivers apply the dry-land clamp)
export const NET_PROTOCOL = 2;

export const WORLD = {
  size: 128,          // terrain footprint (m), centred on the origin
  res: 128,           // terrain cells per side (1 m cells)
  waterLevel: -0.6,   // y of water surface
  killY: -40,         // below this anything is removed / player respawned
  gravity: -9.81,
};

/** Collision group bits (Rapier: high 16 bits membership, low 16 bits filter). */
export const GROUP = {
  TERRAIN: 1 << 0,
  STATIC: 1 << 1,     // fixed destructible pieces
  DEBRIS: 1 << 2,     // dynamic pieces
  SMALL: 1 << 3,      // tiny cosmetic fragments
  PLAYER: 1 << 4,
  ACTOR: 1 << 5,
  PROJ: 1 << 6,
  SENSOR: 1 << 7,
  HELD: 1 << 8,       // object held by telekinesis
};
export const groups = (membership, filter) => (((membership & 0xffff) << 16) | (filter & 0xffff)) >>> 0;
const ALL = 0xffff;
export const COLLIDE = {
  terrain: groups(GROUP.TERRAIN, ALL),
  staticPiece: groups(GROUP.STATIC, ALL),
  debris: groups(GROUP.DEBRIS, ALL),
  small: groups(GROUP.SMALL, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS),
  player: groups(GROUP.PLAYER, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.ACTOR | GROUP.PROJ),
  actor: groups(GROUP.ACTOR, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.PLAYER | GROUP.ACTOR | GROUP.PROJ | GROUP.HELD),
  proj: groups(GROUP.PROJ, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.PLAYER | GROUP.ACTOR | GROUP.HELD),
  sensor: groups(GROUP.SENSOR, GROUP.PLAYER | GROUP.ACTOR | GROUP.DEBRIS),
  held: groups(GROUP.HELD, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.ACTOR | GROUP.PROJ),
};

export const PLAYER = {
  radius: 0.28,
  height: 1.7,
  walkSpeed: 3.2,
  sprintSpeed: 5.6,
  airControl: 0.45,
  jumpSpeed: 5.2,
  maxHp: 100,
  maxMana: 100,
  manaRegen: 14,          // per second
  manaRegenDelay: 0.6,    // seconds after spending
  hpRegen: 2,             // per second after hpRegenDelay without damage
  hpRegenDelay: 6,
  snapTurnDeg: 30,
  respawnTime: 4,
};

/** Quality tiers; 'quest' is the default on Android/Quest, 'high' on desktop. */
export const QUALITY = {
  low: { framebufferScale: 0.85, foveation: 1.0, grassDensity: 0.45, maxDynamicPieces: 140, maxDebrisSlots: 220, maxParticles: 900, maxFlames: 160, msaa: false },
  quest: { framebufferScale: 1.0, foveation: 0.8, grassDensity: 0.7, maxDynamicPieces: 220, maxDebrisSlots: 340, maxParticles: 1400, maxFlames: 240, msaa: true },
  high: { framebufferScale: 1.2, foveation: 0.5, grassDensity: 1.0, maxDynamicPieces: 320, maxDebrisSlots: 480, maxParticles: 2400, maxFlames: 360, msaa: true },
};
/** Japanese labels for the settings menu (settings.quality: 'auto' | 'low' | 'quest' | 'high'). Changing it needs a reload. */
export const QUALITY_LABELS = { auto: '自動', low: '軽量', quest: '標準', high: '高画質' };

export function detectQuality(params, settings = null) {
  const q = params.get('quality');
  if (q && QUALITY[q]) return q;
  const s = settings && settings.quality;
  if (s && s !== 'auto' && QUALITY[s]) return s;
  const ua = navigator.userAgent || '';
  if (/OculusBrowser|Quest|Android/i.test(ua)) return 'quest';
  return 'high';
}

/** Settings persisted in localStorage. */
export const DEFAULT_SETTINGS = {
  turnMode: 'snap',        // 'snap' | 'smooth'
  snapDeg: 30,
  smoothTurnSpeed: 120,    // deg/s
  vignette: true,
  quality: 'auto',         // 'auto' | 'low' | 'quest' | 'high' (applied on reload)
  dominant: 'right',
  volume: 0.8,
  musicVolume: 0.6,
  playerName: '',
  seated: false,           // seated play: Arms stops estimating a standing chest height (toggle: settings menu)
  favorites: null,         // { left: [ids], right: [ids] } spell-wheel favourites (set by the UI / spells)
  favoriteStamps: null,    // per-slot timestamps used by the UI to replace the oldest favourite
  skinTone: 2,             // 0..5 hand/face skin tone of the local player's arms and avatar
  dismember: 'full',       // 'full' | 'magic' (seared glowing cuts) | 'off' (bodies dissolve instead of being cut)
  avatar: null,            // avatar customisation { preset, colors } (null = default)
};
