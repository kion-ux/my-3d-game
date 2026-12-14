// Global tunables. Systems keep their own detailed tunables in their own modules;
// this file holds values shared across systems and the quality tiers.

export const VERSION = '1.0.0';
// bump with any change to what a message means (2: hand quats are grips for flat senders too; crater edits carry
// flood as a negative depth and receivers apply the dry-land clamp)
export const NET_PROTOCOL = 2;

/**
 * World frame. `extent` = the world square (m, centred on the origin); `size` / `res` = the LIVE terrain window
 * (m / cells, 1 m cells always) that the Terrain keeps as one contiguous grid. Two profiles (applyWorldProfile):
 * 'classic' = today's 128 m island (window = world, one terrain section, never shifts, everything loaded at
 * build) and 'open' = the 1024 m open world (256 m live window of 64 m sections that slides with the player).
 * Modules read WORLD lazily (never cache size / res / extent at import): the profile is applied at boot.
 */
export const WORLD = {
  profile: 'classic',
  extent: 128,        // world square (m), centred on the origin
  size: 128,          // live terrain window (m); classic: the whole map
  res: 128,           // terrain cells per side of the window (1 m cells)
  chunk: 128,         // terrain section (mesh + heightfield) size (m); classic: ONE section
  tile: 32,           // instance planning / streaming tile (m)
  shiftAt: Infinity,  // window shift threshold (m off-centre); classic never shifts
  rIn: Infinity,      // instance load radius (m); classic loads everything at build
  rOut: Infinity,     // instance unload radius (m)
  heal: 600,          // s of game time before an unloaded edited instance / chunk heals
  cullMargin: 336,    // dynamic debris is culled this far outside the live window (classic: +-400 m)
  waterLevel: -0.6,   // y of water surface
  killY: -40,         // below this anything is removed / player respawned
  gravity: -9.81,
};

/** Profile used when the URL has no `?world=` (WP14 flips it to 'open'). */
export const DEFAULT_WORLD = 'classic';
/** Profile values (see the WORLD comment). flightCeiling stays unset in both. */
export const CLASSIC_WORLD = Object.freeze({ extent: 128, size: 128, res: 128, chunk: 128, tile: 32, shiftAt: Infinity, rIn: Infinity, rOut: Infinity, heal: 600, cullMargin: 336 });
export const OPEN_WORLD = Object.freeze({ extent: 1024, size: 256, res: 256, chunk: 64, tile: 32, shiftAt: 40, rIn: 56, rOut: 72, heal: 600, cullMargin: 16 });

/**
 * Select the world profile ('classic' | 'open'; anything else = classic). Mutates WORLD in place, so it must run
 * before any system is constructed (Game does it first thing). Returns the applied profile name.
 */
export function applyWorldProfile(name) {
  const open = name === 'open';
  Object.assign(WORLD, open ? OPEN_WORLD : CLASSIC_WORLD);
  WORLD.profile = open ? 'open' : 'classic';
  return WORLD.profile;
}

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
  gore: 'standard',        // 'off' | 'magic' | 'standard' | 'max' gore level (src/gore/levels.js; cosmetic and local only)
  goreSeen: false,         // the one-time gore notice was confirmed
  dismember: 'full',       // LEGACY mirror of gore (written by game.gore): 'full' | 'magic' | 'off'
  avatar: null,            // avatar customisation { preset, colors } (null = default)
  morphComfort: 'fade',    // 'fade' | 'none': tinted view fade while a transformation scales the view (morph.js)
  morphFpBody: true,       // show the creature's limbs in first person while transformed (body forms)
  terrainFx: 'full',       // 'full' | 'lite': crater ejecta pieces on / off, lite craters x0.7 (SB9, local only)
  sandboxMap: 'village',   // map the sandbox starts on ('village' | 'arena' | mod layout id; the last one used)
  sbxHold: 'auto',         // 'auto' | 'on' | 'off': spawned actors wait for 開戦 ('auto' = on in the arena) (spawn book, SB4)
  tameReadout: 'board',    // 'board' | 'popup' | 'off': 試し斬り score display (SB10)
  tameRespawn: 3,          // seconds until a cut target stands again (1 | 3 | 0 = manual) (SB10)
};
