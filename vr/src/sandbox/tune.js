// Sandbox tunables (SBX). Pure data, no imports: read by the sandbox system, the registry, the placer and tests.
// Caps follow the design (sandbox.md 2.2.1): 'quest' = the Quest tier (also 'low'), 'desktop' = the 'high' tier.

export const SBX = Object.freeze({
  caps: Object.freeze({
    quest: Object.freeze({ actors: 24, bosses: 2, fighters: 4, things: 160, pickups: 12, targets: 16, kegs: 24 }),
    desktop: Object.freeze({ actors: 40, bosses: 2, fighters: 8, things: 320, pickups: 24, targets: 32, kegs: 48 }),
  }),
  staticReserve: 300,         // static piece instances always kept free (cuts must still be able to add pieces)
  hullReserve: 40,            // static hull slots always kept free
  maxPiecesPerPlacement: 400, // one placement may cost at most this many static pieces
  blueprintCostGuess: 120,    // pieces assumed for a blueprint before its first real spawn told the count
  actorReserve: 4,            // slots of actors.MAX kept free for the running mode (summons, shields)
  maxBatches: 64,             // undo history length
  unitsPerFrame: 4,           // formation / preset spawns per frame
  livenessPerFrame: 8,        // things checked for death per frame (round robin)
  maxCount: 12,               // units per placement
  // placer
  rayRange: 40,               // m
  missDist: 12,               // m along the ray when nothing is hit
  edgeMargin: 4,              // m kept from the terrain border
  minPlayerDist: 1.5,         // m between the player and the placement point
  playerClear: 0.6,           // m added to the footprint when testing overlap with the player
  maxSlope: 0.6,              // rise / run over the footprint
  padRangeBuilding: 0.6,      // m height range allowed under a building pad (no flattening in the sandbox)
  padRangeNature: 1.2,        // m height range allowed under nature / props
  faceSnap: Math.PI / 12,     // 15 degrees
  dragMin: 0.5,               // m the pointed ground must move from the locked point before it sets the facing
  ghostInstances: 64,         // boxes in the ghost InstancedMesh (12 units x 3 + arrow 3 + team rings)
  removeRange: 60,            // m for 'remove pointed'
  teamColors: Object.freeze({ enemy: 0xff5a3a, player: 0x5ad0ff, red: 0xff3a6a, blue: 0x4a7dff, dummy: 0xd8c8a0 }),
  ghostValid: 0x5ad0ff,
  ghostInvalid: 0xff4a4a,
  ghostRemove: 0xff6a4a,
  // option values (SpawnOpts)
  teams: Object.freeze(['enemy', 'player', 'red', 'blue']),
  hpSteps: Object.freeze([0.25, 0.5, 1, 2, 5]),
  scaleSteps: Object.freeze([0.6, 1, 1.5, 2]),
  formations: Object.freeze(['cluster', 'line', 'ring']),
  maxLevel: 10,
  bossTypes: Object.freeze(['colossus', 'serpent']),
  fighterTypes: Object.freeze(['rival']),
  summonTypes: Object.freeze(['wolf', 'drake', 'spirit_knight']),
});

/** Cap table for a game quality name ('high' = desktop, everything else = quest). */
export function capsFor(tier) { return tier === 'desktop' || tier === 'high' ? SBX.caps.desktop : SBX.caps.quest; }
