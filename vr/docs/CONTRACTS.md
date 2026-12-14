# MAGIA FRACTA — System Contracts (the API every module must implement / may rely on)

Project root: `/home/user/my-3d-game/vr` (Vite, ES modules, plain JS). Read `docs/DESIGN.md` for the game design.
Library cheat sheets (verified): `/tmp/claude-0/s/896674506612/scratchpad/kb/three-r187.md`, `.../kb/rapier-0.21.md`.

## 0. Ground rules (all modules)
- **File ownership.** Each agent edits ONLY the files its brief assigns (plus new files in its own folders and its
  own tests). Shared core files (`src/core/*`, `src/physics/*`, `src/player/*`, `src/magic/WorldFX.js`,
  `src/main.js`, `index.html`, `package.json`, `docs/*`) are owned by the lead: if you need a change there, describe it
  precisely in your final report (exact code) instead of editing. No new npm dependencies.
- Every system is a class `export class X { constructor(game) {...}; init(scene) {...}; update(dt) {...} }` loaded by
  `src/core/Game.js` (see `SYSTEMS` there). `init` may be async. A system that throws during load/init is replaced by
  a null proxy, so **always call other systems defensively** (`game.fire?.ignite?.(...)`) and never assume optional
  systems exist at construction time (they exist by `init`).
- **No per-frame allocations in hot paths** (reuse module-level `THREE.Vector3` temporaries; pools; typed arrays).
- **Draw-call discipline** (no multiview in three r187 WebGLRenderer: every draw call is paid twice in VR):
  one InstancedMesh / BatchedMesh / merged mesh per material family; `frustumCulled = false` on pooled
  instanced/batched meshes; target < 80 draw calls per eye for the whole frame.
- No post-processing, no shadow maps, no `scene.environment`. Lambert for lit world, Basic/ShaderMaterial for FX.
  `transparent: true, depthWrite: false` + explicit `renderOrder` for every FX material. Create all materials at
  init and never dispose them during play. `CanvasTexture.colorSpace = THREE.SRGBColorSpace`.
- Use `game.rng` (seeded) for gameplay randomness that must agree between network peers (world generation);
  `Math.random()` is fine for cosmetic effects.
- Comments and identifiers in English; player-facing strings in Japanese (`src/ui/strings.js` holds shared ones).
- VR comfort: never move/rotate the camera or dolly except via `player.teleport` / locomotion; no screen shake;
  no full-screen flashes; use haptics (`hand.haptic(intensity, ms)`), audio and world-space VFX for feedback.
- Rapier rules (see kb): never mutate the world inside query callbacks; never use a removed body/collider (only
  through `game.physics.removeBody/removeCollider`); scene queries see the world as of the last step.

## 1. Game object (`src/core/Game.js`)
```
game.params (URLSearchParams) game.seed game.rng() game.settings game.saveSettings() game.quality game.qualityName
game.time = { now (game seconds, scaled), dt, real, frame, scale (time scale, sandbox), paused }
game.renderer (THREE.WebGLRenderer, xr.enabled) game.scene game.camera (= rig.camera) game.rig
game.physics game.events game.terrain game.player game.worldFX
game.sky game.water game.grass game.fire game.particles game.vfx game.audio game.pieces game.worldgen
game.projectiles game.spells game.telekinesis game.actors game.net game.modes game.ui
game.combatants() -> reused array of living combatants (player, actors.list alive, net.remotes alive)
game.isHostile(a, b) -> bool (teams differ, or friendlyFire)
game.reportError(where, err)
game.xrHidden (true while the XR session is not visible: the simulation is frozen; time.paused is written only by the UI)
game.perfGuard (PerfGuard.js, quality 'auto' only): in a visible XR session, 5 one-second windows in a row below 85 % of the
  session frame rate take one step: 1 = foveation 1.0, 2 = terrain detail tier 'low' (setTerrainTier in skyShared.js).
  Grace windows after session start, 'world:built' / 'world:reset' / 'mode:start' and each step. .level, .step(fps), event
  'perf:guard' {level}. onSession(session) (main.js enterVR, after its own setFoveation) re-applies step 1 in every new
  session; step 2 persists in the terrain material.
window.__game (debug/test): step(n, dt), resume(), state(), look(yaw, pitch), teleport(x,y,z,yaw), press(code, down),
  mouse(button, down), swing(dx, dy), game, THREE, errors
```
Frame order (`Game.frame`): rig.update → ui.update → [if not paused] player.update → spells.update →
telekinesis.update → actors.update → projectiles.update → modes.update → worldFX.update → net.update →
physics.step → pieces.postStep → actors.postStep → projectiles.postStep → terrain.update → fire.update(gdt) →
grass.update → water.update → particles.update(gdt) → vfx.update(gdt, realDt) → sky.update → audio.update →
ui.lateUpdate → render → rig.endFrame. (`gdt` = dt × time.scale; ui/rig/net/visual systems use real dt.)

Events (`game.events.on/emit`): see `src/core/Events.js` catalogue: `spell:cast`, `damage`, `kill`, `piece:break`,
`explosion`, `mode:start`, `mode:end`, `player:respawn`, `ui:toast`, `net:status`, `xr:start`, `flat:start`.

## 2. Rig & hands (`src/core/Rig.js`) — read-only for gameplay
```
rig.isXR  rig.head (Vector3 world eye centre)  rig.headQuat  rig.headForward (unit)  rig.headYaw
rig.dolly (Group, play-space origin)  rig.camera
rig.move (Vector2: x right, y forward)  rig.turnSnap  rig.jump (Button)  rig.sprint  rig.menu (Button)
rig.slotKey (flat: digit 1..9 pressed this frame, else 0)  rig.slotShift  rig.inputBlocked (UI sets to block locomotion)
rig.hands.left / rig.hands.right : Hand
Hand: side, connected, pos (world grip), quat, aimPos, aimDir (unit), aimQuat, vel (world m/s relative to rig,
  smoothed), speed, localPos, stick (Vector2, y forward +), root (Group at grip: attach visuals),
  aimRoot (Group at aim pose), haptic(intensity 0..1, ms), pastPosition(secondsAgo, out), resetHistory()
Hand.buttons.{trigger, grip, primary (A/X), secondary (B/Y), stick, thumbrest}: Button
Button: value, pressed, down (this frame), up (this frame), held (s), consume(), active (pressed && !consumed), fresh (down && !consumed)
rig.turn(angle, resetHistory = true)   rig.moveSide ('left' | 'right': which XR stick moves; the other turns; follows
  settings.dominant — right-handed = move on the left stick). UI that borrows a stick cancels the matching rig.move / turn.
```
UI must `consume()` buttons it uses so gameplay ignores them. Gameplay should use `active`/`fresh`.
Flat mode maps: LMB→right.trigger, RMB→left.trigger, E→right.grip, Q→left.grip, F→right.primary, G→left.primary,
mouse wheel→right.stick.x (±1 for one frame), Space→rig.jump, Tab/M→rig.menu.

## 3. Combatant interface (player, actors, remote players)
```
kind: 'player' | 'actor' | 'remote'    id: string    name: string    team: string
alive: bool  hp  maxHp  position (Vector3 feet)  center (Vector3 torso)  radius  height  mass (kg)
status: { burn, frozen, shock (seconds), wet (0..1), burnSource }
damage(amount, type, source, point?, dir?, quiet?) -> applied   (types: magic fire cold shock impact cut blast fall)
applyImpulse(vec3 kg·m/s)   getAimPoint(out) -> out   onCut?(plane, owner)
```
Always deal damage through `game.worldFX.damage(target, amount, type, owner, point, dir)` (team check, elemental
multipliers, ult charge, net replication). Teams: local player `'player'`; PvE enemies `'enemy'`; duel rival `'rival'`;
summoned allies take their summoner's team; online players use their peer id.

### 3.1 Player motion API (`src/player/Player.js`) — for movement spells / tools / items
`Player.applyImpulse(imp)` is for discrete knockback only (kg·m/s; small upward parts are ignored). For everything else:
```
player.motion = { gravityScale:1, maxFall:40, speedScale:1, jumpScale:1, airControl:1, airJumps:0, noFallDamage:false }
    PER-FRAME modifiers: write them EVERY frame while your effect is active (def.update / hold hook); Player consumes
    and resets them in its update, so nothing leaks on cancel. Combine multiplicatively (m.speedScale *= 1.4) or with
    Math.min/max (m.gravityScale = Math.min(m.gravityScale, 0.15); m.maxFall = Math.min(m.maxFall, 2.5)).
player.addVelocity(v)              add m/s: horizontal decays like knockback, vertical adds to fall/jump speed (any size)
player.setVelocity(x|null, y|null, z|null)   launch pads / dashes (null keeps the component)
player.pullToward(point, speed, accel, dt) -> distance    grapples / tethers; call every frame while pulling
player.canStandAt(pos) -> bool     capsule fits with feet at pos (inside the map, above ground, nothing solid inside)
player.teleportSafe(pos, yaw?) -> bool   nearest free spot around pos (use for blinks; plain teleport() does not check)
player.noFallDamageUntil           game time; teleports set +0.5 s; motion.noFallDamage extends it while written
events: 'player:airjump' {player,count}   'player:land' {player,speed}
```
VR comfort: never rotate the camera, never move the player faster than ~14 m/s horizontally for more than a moment,
prefer blinks (teleportSafe) or short eased dashes; the comfort vignette follows artificial speed automatically.

## 4. Physics (`src/physics/Physics.js`)
```
physics.world (RAPIER.World)  physics.RAPIER  import { RAPIER } from '../physics/Physics.js'
physics.createBody(desc)  physics.createCollider(desc, body?, owner?)  physics.register(collider, owner)
physics.removeBody(body) (fast; safe twice; unregisters owners)  physics.removeCollider(collider)
physics.ownerOf(colliderOrHandle)
physics.raycast(origin, dir(unit), maxDist, {groups, excludeCollider, excludeBody, solid, flags, predicate}) -> reused hit
   {collider, owner, point, normal, distance} | null  (COPY what you keep)
physics.overlapSphere(center, r, groups) -> reused collider array ; physics.ownersInSphere(center, r, groups) -> Set
physics.sphereCast(origin, dir, r, maxDist, groups, excludeBody) -> {collider, owner, distance, point, normal} | null
physics.createCharacterController(offset)  physics.setGravityScale(s)  physics.stats()
```
Owner callbacks (called after the step, outside Rapier callbacks — mutation allowed):
`owner.onContactForce(impulse /*N·s*/, otherOwner, otherHandle)` needs `ActiveEvents.CONTACT_FORCE_EVENTS` and a
threshold on one collider (`setContactForceEventThreshold(impulse / (1/72))`); `owner.onCollision(otherOwner, started, otherHandle)`
needs `ActiveEvents.COLLISION_EVENTS`. Owner objects have `kind` ('terrain','bounds','piece','player','actor','actorPart',
'projectile','ward','held') and optionally `combatant` (the Combatant they belong to).
Collision groups: `GROUP` / `COLLIDE` in `src/core/config.js` (use `COLLIDE.debris`, `COLLIDE.proj`, ...).

## 5. Terrain (`src/world/Terrain.js`)
Grid N×N vertices (N = 129) over 128 m, 1 m spacing, index `iz*N+ix`, world x = -64 + ix.
```
terrain.heightAt(x,z)  terrain.normalAt(x,z,out)  terrain.isWater(x,z)  terrain.waterLevel  terrain.inside(x,z)
terrain.indexAt(x,z) -> i | -1   terrain.posOf(i, out)   terrain.forEachInRadius(x,z,r, cb(i, ix, iz, dist))
state arrays (Float32Array, length N*N): terrain.h, grass (0..1), scorch, wet, frozen, soil (Uint8: SOIL.*), tint
terrain.crater(x,z,r,depth,{rim,scorch,soil}) terrain.raise(x,z,r,height) terrain.trench(ax,az,bx,bz,width,depth)
terrain.paint(x,z,r, field, value, mode 'max'|'min'|'add'|'set')  terrain.touchIndex(i) (after writing arrays directly)
terrain.generate(fn(x,z,out{h,soil,grass}))  terrain.restore()  terrain.onChange(fn(x0,z0,x1,z1))  (vertex-index rect)
terrain.version (heights changed) terrain.stateVersion (state changed)  terrain.mesh  terrain.material
terrain.shade (TerrainShade: baked ground shadows / AO, see §12.0 Ground shading; null before init)  terrain.aGround
```

## 6. WorldFX (`src/magic/WorldFX.js`) — the systemic layer (use it instead of poking systems one by one)
```
worldFX.damage(target, amount, type, owner, point, dir) -> applied
worldFX.explode(pos, {radius, force, damage, owner, crater, fire, cold, shock, type, vfx:'fire'|'ice'|'earth'|'void'|'shock'|'magic'|'none', sound, selfDamage, selfKnock})
worldFX.impulse(pos, radius, strength, {dir, coneCos, up, owner, affectPlayer, damage, breakStatic})
worldFX.heat(pos, r, amount, owner)  worldFX.cold(pos, r, amount, owner)  worldFX.shock(pos, r, damage, owner, {pieces:false, ignite:false}?) -> hit[]
  (explode opts also: pieces:false = combatants only, breakStatic:false = shove loose debris but leave structures standing)
worldFX.wet(pos, r, owner)  worldFX.cut(plane: THREE.Plane, center, radius, {owner, damage, trenchDepth, trenchWidth, pushApart}) -> pieces cut
worldFX.crater(pos, r, depth, {scorch, clods, flood=false})  worldFX.gravityWell(pos, r, strength, life, owner, burst)
  crater flood false: on dry land the bowl is made shallower so every vertex above the water table stays >= 0.2 m above
  terrain.waterLevel (a blast leaves a dry crater, not a pond); true (digging tools): may dig below it and flood.
worldFX.dryDepth(terrain, x, z, r, depth) -> depth   the dry-land clamp used by crater (and by Net for received edits)
worldFX.combatantOf(physicsOwner)  worldFX.wind (Vector3 m/s)
```
WorldFX calls (all optional, null-safe): `pieces.applyImpulseSphere/heatSphere/coldSphere/slice/pullSphere`,
`fire.ignite/extinguish`, `water.freeze/melt/disturb`, `grass.push/cut/refresh`, `projectiles.deflect`,
`particles.burst`, `vfx.flash/ring/light`, `audio.play`, `net.onLocalDamage`.

## 7. Pieces — destructible world (`src/destruct/Pieces.js`, `Convex.js`, `materials.js`)
```
pieces.materials: { [name]: { name, color:THREE.Color, cutColor, density, strength (impulse to knock loose, N·s),
   hp, flammable (0..1), friction, restitution, brittle (bool), sound ('stone'|'wood'|'glass'|'earth'|'leaf') } }
   names: stone, brick, wood, plank, thatch, plaster, slate, ice, crystal, leaves, earth, bone, iron, tile, shingle, reed
pieces.createStructure(name) -> structure { id, name, pieces:Set }
pieces.spawnBox({ pos, quat?, size (Vector3 full extents), material, static=true, structure?, color?, hp? }) -> piece | null
pieces.spawnConvex({ points (Float32Array xyz, any frame), pos, quat?, material, static=false, linvel?, angvel?, color? }) -> piece | null
pieces.finalizeStructure(structure)     // builds the support graph (contacts between pieces / ground)
pieces.makeDynamic(piece, impulse?: Vector3, point?: Vector3)   // budgeted; queued if over the per-frame budget
pieces.applyImpulseSphere(center, radius, impulse, {dir, coneCos, up, owner, damage, breakStatic=true}) -> count
pieces.pullSphere(center, radius, strength, dt)   // gravity well pull on dynamic pieces (and loosens light statics)
pieces.slice(plane: THREE.Plane, center, radius, {owner, separation (m/s), maxPieces}) -> number of pieces cut
pieces.shatter(piece, point, energy) -> fragments[]
pieces.damagePiece(piece, amount, type, point)  pieces.heatSphere(center, r, amount)  pieces.coldSphere(center, r, amount)
pieces.forEachInSphere(center, r, cb(piece, dist))  pieces.pick(origin, dir, maxDist) -> piece | null
pieces.remove(piece)  pieces.clearAll()  pieces.postStep(dt)  pieces.stats() -> {total, dynamic, static, slots, burning}
pieces.burning (Set of burning pieces)  pieces.list (array of live pieces)
piece: { id, kind:'piece', material (def), static, body, collider, structure, hp, mass, size? (box), radius (bounding),
  position (Vector3 world, kept in sync), quaternion, heat (0..1+), burning (0..1), frozen (0..1),
  thrower (combatant that last threw/launched it, for damage credit), heldBy (telekinesis hold or null), combatant? }
```
Responsibilities: rendering all pieces (BatchedMesh slots with fallback), static→dynamic conversion with budget,
support graph collapse, slicing convex polyhedra by planes (cut faces use `cutColor`), shattering, burning/charring of
flammable pieces (flame visuals are drawn by Fire using `pieces.burning`), frozen tint + brittleness, recycling/caps
(`game.quality.maxDynamicPieces`, `maxDebrisSlots`): oldest/farthest small debris is removed first, removal below
`WORLD.killY`, **impact damage**: a dynamic piece hitting a combatant with impulse > 60 N·s deals
`clamp((impulse-60)*0.12, 0, 45)` 'impact' damage via worldFX.damage credited to `piece.thrower`; impact sounds/particles.

### 7.1 Pieces additions (implemented)
```
pieces.makeDynamic(piece, impulse, point, {immediate, key})   (immediate skips the per-frame budget, e.g. telekinesis)
pieces.slicePiece(piece, plane, opts)   pieces.slice(..., {maxPieces (default 8 when radius < 2, else 96), includeCombatants})
   big cuts are time-capped per frame (3–4 ms): the rest finishes over the next frames; the returned count includes it
pieces.damagePiece(piece, amount, type, point, owner?)   pieces.structures (Set)   stats() adds queued, fading, structures
piece extra fields: maxHp, volume, char, wet, friction, shapeKind, shape, alive
applyImpulseSphere(center, radius, impulse, …): `impulse` is a velocity change in m/s; small spheres act locally (pushed mass is
   capped at 600·r² kg), so a melee hit (impulse 60, r 0.35) knocks out bricks/planks but only dents a 1-ton block
Sleeping debris becomes static rubble after 3 s. Rendering: two BatchedMeshes (static + dynamic), ~1 draw call per batch.
roof coverings tile, shingle, reed (PATTERN ids 14 / 15 / 16; slabs: x along the courses, +z down the slope, +y = weather
   side)
pieces.renderer (PieceRenderer): instance colour alpha packs a = pattern(0..31) + 32*isBox + 64*frostQ(0..7)
   + 512*charQ(0..7) + glow(0..0.95); program cache key 'magia-pieces-v2' ('magia-pieces-v2-hq' on tier high)
pieces.renderer.setPatternOrigin(piece, x, y, z)   the procedural pattern is evaluated at piece-local position + origin
   (piece axes), so neighbours given consistent origins share one seamless pattern; piece.patO is packed into instance
   matrix elements 3 / 7 / 11 (the shader takes it out again); cut / shattered children inherit it; static ice is
   world-anchored. The batches therefore carry huge preset bounds (±1e4): never computeBoundingSphere/Box or raycast them.
pieces.renderer.addGlow(piece, {halo=0.75, pool=3.6 (0 = none), strength=1})   light source (lantern, lit window): halo
   + ground pool fitted to the terrain slope, the pool only while the piece is in the static batch; max 32 glowing pieces,
   dropped when the piece is removed; one InstancedMesh draw call at night, none by day (count 0). The glow level follows
   game.sky.hemi / game.sky.sun, and the piece shader's emissive level reads hemisphereLights[0] / directionalLights[0]:
   Sky must keep those two lights.
```

## 8. Fire, Grass, Water, Sky (`src/world/`)
```
fire.ignite(pos, r, intensity 0..1, owner)  fire.extinguish(pos, r)  fire.intensityAt(x,z)  fire.enabled  fire.clear()
  Cellular automaton on the terrain vertex grid: fuel = terrain.grass; burning consumes fuel → terrain.scorch;
  spreads to neighbours (wind = game.worldFX.wind); ignites flammable pieces (pieces.heatSphere), renders flames on
  burning cells AND burning pieces (instanced billboards), smoke/embers via particles, crackle loop audio; standing
  in fire sets combatant status.burn (credited to the igniting owner).
grass.push(pos, r, strength) (shockwave bend)  grass.cut(plane, center, r)  grass.refresh(pos, r)  grass.update(dt)
  Instanced blades following terrain heights/state (burnt = black stubble, frozen = white, removed where grass=0).
water.isWater(x,z) water.levelAt(x,z) water.freeze(pos, r, owner) (spawns ice-sheet pieces at the surface via
  pieces.spawnBox material 'ice', walkable, breakable) water.melt(pos, r) water.splash(pos, size) water.disturb(pos, r)
sky.setMood('day'|'dusk'|'storm'|'ember'|'crimson'|'night', seconds)  sky.flash(color, intensity)  sky.sun (DirectionalLight)
  sky.hemi (HemisphereLight). Owns scene.background/fog colour. Lights are created once (no add/remove later); keep
  both: the piece shader reads hemisphereLights[0] / directionalLights[0] (§7.1).
additions: sky.color(key, out), SKY_MOODS export; water.isFrozen(x,z), water.clear(), water.tiles (ice tiles are dropped
  when piece.alive === false / piece.removed / body === null); grass.rebuild(), grass.stats;
  fire.fan(pos, r, dir, strength) (gusts fan flames; called by worldFX.impulse), fire.stats, fire.activeCount, fire.smoulderCount
```

## 9. FX (`src/fx/`)
```
particles.emit(type, pos, count, {dir, spread, speed:[a,b], size:[a,b], life:[a,b], color, gravity, drag})
   types: 'spark' 'ember' 'fire' 'smoke' 'dust' 'magic' 'frost' 'water' 'chip' (solid tiny cube) 'clod' (solid dirt)
particles.burst(preset, pos, scale=1, dir=null) presets: 'explosion' 'fireHit' 'iceHit' 'shockHit' 'dustPuff' 'dirtSpray'
   'woodSplinters' 'stoneChips' 'glassShards' 'splash' 'smokePlume' 'magicSparkle' 'emberShower' 'leafBurst' 'bloodless' (generic hit)
vfx.beam(from, to, {color, width, life, jagged, segments}) (lightning/laser)
vfx.trail({color, width, life}) -> { push(pos), end(), alive }   (ribbon trail for projectiles/blades)
vfx.ring(pos, normal|null, {color, radius, life, width})  (expanding shockwave ring; normal null = horizontal)
vfx.runeCircle(pos, normal, radius, life, color) -> { kill() }   (rotating rune circle canvas texture)
vfx.flash(pos, color, radius, life) (additive glow sphere/billboard)  vfx.light(pos, color, intensity, life) (pooled point lights, max 3)
vfx.telegraph(pos, radius, life, color) -> { kill() } (ground danger marker)  vfx.floatText(pos, text, color, size) (damage numbers)
vfx.clear()
audio.unlock() (call from a user gesture)  audio.play(name, pos|null, {volume, pitch, loop}) -> handle {stop, setPosition, setVolume, setPitch}
audio.setMasterVolume(v)   names: see src/fx/Audio.js header (all procedural)
```

### 9.1 FX additions (implemented)
```
particles.emit extra opts: colorEnd, alpha, radius, vel, wind, stretch, sizeEnd, shape, mode ('cone'|'ring'|'swirl'|'column'),
  ringRadius, axial, height, swirl; extra types: flash glow mist splinter leaf shard
particles.burst(preset, pos, scale=1, dir=null, {color, color2, count})  — color = energy colour, color2 = smoke/dust/debris
  recolourable generic presets: impactRing swirl pillar sparkleTrail shardBurst healAura smokeRing muzzle
particles.flash(pos, color, radius, life)  particles.clear()  particles.stats()  exports PARTICLE_TYPES, BURST_PRESETS
vfx.runeCircle(...) -> {kill, alive, setPosition}; vfx.stats()
audio.prewarm(names)   // render these sounds ahead of the background queue (call from equip / mode start)
audio.play(name, pos, {volume, pitch, loop, filter (Hz | {type,freq,q,gain}), ref, priority}) -> {stop(fade), setPosition,
  setVolume, setPitch, setFilter, playing};  audio.ctx, audio.musicBus, audio.unlocked, audio.duck(amount, seconds), event 'audio:unlock'
sound names (62): fireball_cast fireball_fly explosion_small explosion_big lightning frost_loop ice_crack gust slash rift_whoosh
  earth_rumble meteor_fall gravity_hum ward_block parry charge_loop summon magic_generic fizzle freeze fusion_charge | stone_hit
  wood_hit stone_break wood_break glass_break fire_loop splash | ui_click ui_hover ui_open | hurt death spawn whoosh tk_grab tk_throw
  heartbeat footstep jump land punch | boss_roar boss_stomp golem_step wisp_hum | victory defeat wave_start | sword_swing sword_hit
  bow_draw bow_release arrow_hit hammer_hit gun_shot potion_drink heal pickup equip build_place teleport
  (vary shared sounds with opts.pitch / opts.filter instead of adding new ones)
A sound loops only when the caller passes {loop: true}; loop-designed names (fire_loop, gravity_hum, charge_loop, wisp_hum,
  frost_loop, fireball_fly) are one-shots otherwise. A loop can be stolen (voice limit) or refused (suspended context): owners of
  long-lived loops re-play when !handle.playing (Fire, Wisp do so at most once a second).
```

## 10. Magic (`src/magic/`)
```
spells.defs: Map id -> def { id, name, glyph, color (css), cost, ult?, description }   spells.list (wheel order)
spells.createCaster(combatant, handsProvider) -> SpellCaster   spells.localCaster (player's)
SpellCaster: { owner, loadout:{left, right}, setSpell(side, id), update(dt), cooldowns }
handsProvider: { hands: {left: HandLike, right: HandLike} } — HandLike has pos, quat, aimPos, aimDir, vel, speed,
   buttons.trigger/grip (Button-like), haptic()  (AI casters provide virtual hands with the same fields)
projectiles.spawn(type, pos, vel, owner, opts) -> projectile   projectiles.deflect(pos, r, dir, strength, owner)
projectiles.reflect(projectile, newOwner)  projectiles.list  projectiles.clear()
telekinesis.grab(hand, target) telekinesis.release(hand, throwVel)  telekinesis.releaseAll()  telekinesis.holds
```
### 10.2 Magic — implemented API (authoritative reference: header comments of src/magic/Spells.js, kit.js, Projectiles.js)
```
spells.register(def) / registerAll([]) / get(id) / fusions / findFusion(r, l) / saveFavorites() / removeCaster(c)
spells.createCaster(owner, {hands}, {local, fusion})  spells.remoteCast(owner, payload)  spells.getModel(id) / modelInstance(id)
def extras: costMode 'press' (pay on press, default) | 'cast' (entry calls ctx.commit() itself) | 'channel' (cost per second while held),
  aimsGround?, hidden?, usesGrip? (telekinesis ignores that hand), claimsGrip?(ctx) (same, only while it returns true),
  input?(ctx, dt) (pre-pass, both hands, may consume buttons), fingerPose? (remote avatars), handle? (false = no grip pose),
  modelOffset {pos, rot, yaw?}, mirrorLeft?, desktopPitch? (rad, flat mode), offhandModel? (§10.1)
hooks: equip unequip press hold(ctx,dt) update(ctx,dt) release (check ctx.cancelled) cancel execute(ctx, payload) (deterministic effect,
  reached through ctx.cast(...): runs locally AND on remote peers) model(THREE, def) (grip space, −Z forward) remote(owner, payload, ctx)
ctx: game spells caster owner side hand otherHand def state (state.charge 0..1 drives crystal/HUD; state.pose/poseWeight → arms)
  t active cancelled starved authority local kit;  commit(cost?, cooldown?) -> bool, drain(n) -> bool, fizzle(reason), finish(),
  cast(origin, dir, power=1, extra=null), haptic(i, ms), sound(name, pos?, opts), origin(out, fwd=.12), aim(out, assistDeg=6, range=60)
authority: when ctx.authority === false (network replay) effects are visual/physical only; damage only hits the local player.
kit: shootProjectile beam cone area meleeBlade aimGround aimDir assistDir originOf raycast lineOfSight sweepCombatant hurt explode
  chain stun cutWorld(game, plane, center, r, {owner, pushApart, trenchDepth, trenchWidth}) combatantsCopy aimPointOf colorOf Q
events: 'spell:cast' {spellId, side, origin, dir, power, extra, owner, caster, remote} (reused object) 'spell:equip' 'spell:fizzle'
  'ward:block' 'ward:parry'
projectiles 'custom' opts: radius size style(orb|shard|arrow|bolt|disc|rock) color haloColor emissive mode(0 void|1 hot|2 crystal|3 plain)
  heat spin trail{color,width,core} light particles{type,rate,size,color} gravity drag homing bounce pierce life maxDist stick damage
  dmgType explode{radius,damage,force,fire,cold,shock,crater,vfx} onHit(p, hit) status{frozen,burn,wet,shock} power debris
  well{radius,strength,life,burst} sound hitSound data;  named presets: fireball enemyFireball iceShard boulder voidCore meteor arrow
telekinesis: grab release releaseAll holds isHolding holdOf pickTarget; actor hooks: grabbable, tkGrab, tkMove, tkRelease
worldFX.cut(plane, center, r, {…, combatants: false}) = world-only cut; worldFX.clear()
spells.forgetOwner(owner): lowers that owner's wards and drops its replay contexts and summons (Net calls it when a peer
  leaves; RemotePlayer.dispose() also sets owner.disposed = true, which Ward.update checks as a backstop).
spells.clear() runs automatically on 'mode:end' and 'mode:start'.
def.ultArmed?(ctx): an ult spell whose second press must work after the meter was spent (white_zero_hour's snap) returns
  true while armed, and SpellCaster skips the ult-meter fizzle for that press.
spells.fx.glows (MagicFX.js Glows): add(x,y,z, size, r,g,b, a=1, core=0) billboard; addFlat(x,y,z, nx,ny,nz, size, r,g,b,
  a=1, core=0) world-space disc normal to the unit (nx,ny,nz) (pools of light); glows.groundOf(x, z) -> height | NaN (set
  by Spells.init from the terrain): billboards with size >= 0.4 whose centre is within 1.5 x size of the ground fade out
  there instead of being cut by it.
export groundGlow(glows, terrain, x,y,z, size, r,g,b, a=1, core=0) (MagicFX.js): addFlat fitted to the terrain slope (4
  samples) and lifted above the bumps; a horizontal disc at y + 0.06 off the map or > 0.6 m above the ground.
spells.fx.wards.add(matrix, r,g,b,a, flash=0, seed=0, hitU=0, hitV=0): hitU / hitV = last impact point in disc space
  (-1..1 across the radius); the flash ripples out from it.
export summonSpot(game, point, fromX, fromZ, out) -> out | null (spells/summon.js): the point when a guardian fits there
  (no static structure inside its body spheres), else the nearest clear ground stepping back toward (fromX, fromZ) in
  0.3 m steps (and ±0.6 m sideways), up to 3 m, never closer than 1 m to (fromX, fromZ).
```

### 10.3 Trace cut — 断弧 ゆびでなぞる切断 (`src/magic/trace.js`, `src/magic/spells/rift.js`)
```
Local player, rift equipped: the hand shows the two-finger sword sign (def.fingerPose 'sword'). TRIGGER held = draw a
  stroke (VR: the sword-sign fingertips = hand.aimPos + aimDir * TRACE.TIP_FWD + aim-frame offset (TIP_SIDE, TIP_UP);
  desktop: the crosshair point head + forward * 0.55, LMB drag), trigger up = the stroke is stacked (<= 6, crossing
  allowed, they hover world-anchored). RELEASE = VR grip of the same hand; desktop the OTHER mouse button or the hand's
  grip key (E / Q). A tap / quick click with nothing stacked fires the classic crescent (RiftBlade), with strokes
  stacked it removes the last one; idle 12 s = fade, no cost.
  AI casters and network replays of classic payloads always fly the crescent.
Geometry: each stroke = eye E, fingertip distance d0, unit rays u0..um-1 (angular RDP 0.45 deg on the great-circle arc,
  <= 30 rays). Segment (u, w) -> a PANEL in the plane through E spanned by u, w, bounded by the two rays and by the near
  (d0) / far (TRACE.RANGE 40 m) chords: what lies under the line as the caster SAW it is cut, at any distance.
Release payload (one ctx.cast, power 1): extra = { tc: 1, k: [S...] }, S = [ex, ey, ez (eye - origin, cm), d0 (cm),
  a0, b0, a1, b1, ...] with a = round(1000 atan2(x, -z)), b = round(1000 asin(y)) (mrad). origin = stroke 0's eye rounded
  to mm and clampPos'd BEFORE the local execute: caster and peers decode the same integers and cut identical planes.
  Previews (power 0, net.broadcastCast only, never cut / damage): { tc: 2, i, k: [S] } add stroke i, { tc: 3, i } drop
  strokes >= i (the opponent sees the lines while they are drawn). decodeStrokes() validates everything (never throws).
Cost costOf(L) = clamp(25 + 16 * max(0, L - 0.35), 25, 95) (L = total angular length, rad), paid at release with
  ctx.commit(cost, cooldownOf(n)), cooldown min(1.6, 0.9 + 0.12 n). Damage 42 for the first stroke through a target,
  +18 per further stroke (cap 78), <= 2 onCut per target per cast; victim authoritative as every cast (on the victim's
  machine the replay also calls game.player.onCut once: its own arm is cut where the stroke crossed it).
TraceCut (pooled effect, <= 4 live): flash 0.12 s, then the front sweeps from the fingertips to 40 m in 0.30 s; work is
  time-sliced per frame (cuts 12 / 8 / 5, ms 2.5 / 2.0 / 1.5 by game.qualityName), nearest pieces first, and may lag up
  to 1 s; per cast caps 160 / 96 / 56 piece cuts, 4 flesh cuts (sever.cutAt), 40 trench segments (one terrain batch at
  the end), 6 splashes. Past the cut cap or the 1 s catch-up the remaining pieces under the line are KNOCKED LOOSE
  (pieces.makeDynamic + a push off the plane; <= 120 / 80 / 48 per cast, 24 per frame, for at most 2 s more) so a
  structure always breaks along the drawn line (traceStats.loosened). A cut band is <= 8 m of eye distance per frame
  (TRACE.BAND_MAX: a machine that fell behind never gathers a whole stroke at once). The glowing SEAMS (cross-section
  outlines in the panel plane, i.e. the drawn line burnt onto the surfaces as the caster sees it) follow the FRONT, not
  the cut backlog: once the cut budget is spent a seams-only pass (own budget TRACE.SEAM_MS 1.0 / 0.8 / 0.6 ms) visits
  the band the front just crossed; <= 96 seams live, a young one (< 0.35 s) is never overwritten.
  Pieces: pieces.slicePiece(p, plane, {owner, separation 2, out}) for every piece a panel really crosses (straddle >= 2 cm
  + no boundary half-plane separates its cut face from the quad: the face = hull of the crossing points of its vertex
  pairs on opposite sides, f1..f4 interpolated; halves are re-tested against the remaining panels of the chunk,
  so curves and crossings cut as drawn). Combatants: c.onCut(plane, owner, hit) with the CUT REGION
  hit = { center: the crossing point clamped into the panel quad, radius: inscribed distance to the quad edge,
  clamped [0.25, 3] }: Actor._severLimbs / Sever.limbsCrossed / Player.onCut take only what lies under the stroke.
  Serpent-like bodies (c.segs) are tested per segment, chunk rigs (no avatar) per chunk centroid, others by capsule.
  Wards between the eye and a hit block it; a ward crossed by a panel clamps that panel (pieces behind it are spared).
SpellCaster additions: def.input(ctx, dt) pre-pass (both hands, before fusion detection / triggers: consume buttons of
  either hand), ctx.commit(cost?, cooldown?) (cooldown overrides def.cooldown), def.claimsGrip(ctx) -> bool (Telekinesis
  leaves that hand's grip alone while true; def.usesGrip = always), def.fingerPose (remote avatars show it: RemotePlayer).
Exports (trace.js): TRACE, costOf, cooldownOf, angForCost, Stroke, quantDir, dequantDir, simplifyDirs, encodeStroke,
  decodeStrokes, buildPanels, panelF, panelSD, panelHitVerts, panelHitSphere, panelHitCapsule, panelRegion, panelPlane,
  panelClampFar, StrokeBuilder, TraceSet, TraceCut, startTraceCut(spells, owner, authority, strokes, n, {local, side,
  range}), traceExecute, traceThreat(e, center, r, outN) -> seconds | -1 (AI dodge, Rival), LocalTrace, traceStats.
'spell:cast' listeners: payloads with extra.tc are NOT crescents (Serpent / Rival handle them; others ignore extra).
```

### 10.1 Arsenal — generic equipment registry (301 catalogue entries: spells, weapons, items, tools)
```
spells.register(def)  spells.defs (Map)  spells.list (all, ordered)  spells.byKind(kind)  spells.byCategory(cat)
spells.favorites = { left: [8 ids], right: [8 ids] } (persisted in settings.favorites)
def: { id, kind: 'spell'|'weapon'|'item'|'tool', category, name (ja), glyph (1 kanji), color (css), cost (mana), cooldown (s),
       ult?, rarity 1..5, description (ja), twoHanded?,
       // hooks (all optional) — ctx = { game, caster, owner, side, hand, otherHand, def, state (per-hand scratch) }
       equip(ctx) unequip(ctx) press(ctx) hold(ctx, dt) release(ctx) update(ctx, dt)
       model(THREE, def) -> Object3D (procedural held model, cached; HandView attaches it to the hand)
       remote(owner, payload) (network replay) }
categories: spell elements fire frost storm wind earth void light rift water nature arcane |
  weapon blade blunt polearm bow wand throwing shield gun | item potion bomb scroll rune charm | tool build move terrain utility
  (catalogue 301, 2026-12: spell schools + time sound metal shadow morph summon (刻 響 鋼 影 変 召) = 17;
   weapon kinds + axe dagger chain fist (斧 短剣 鎖鞭 拳) = 12, chip order = CATEGORY_ORDER in src/ui/strings.js.
   Catalogue ids without a content def are not registered (hidden from the book / wheel) and listed in arsenal.missing.)
SpellCaster wraps hooks with mana/cooldown/ult checks, haptics, 'spell:cast' events and net.broadcastCast.
Helper kit (src/magic/kit.js): shootProjectile, beam, cone, area, meleeBlade (swept blade → hits + optional worldFX.cut), aimGround …
projectiles.spawn('custom', pos, vel, owner, { radius, color, emissive, style: orb|shard|arrow|bolt|disc|rock, size, gravity,
  drag, homing, bounce, pierce, life, trail, light, onHit(p, hit) | explode {...}, damage, dmgType, sound })
```
Content files live in `src/arsenal/content/*.js`, each exporting an array of defs that `src/arsenal/index.js` registers.
arsenal.epoch: counter bumped on 'mode:start' (stale timers and entities compare it before acting).
weapons.js exports frameGap(ctx, st) (per-hand frame gap helper for swing sampling).
Held-model hold frames (src/arsenal/lib/models.js; grip convention as Arms.js: +Y wrist, -Z thumb end, +X back of the right
  hand): exports AIM_HOLD (guns, bows, shields: the model's -Z follows the aim ray in XR), GRIP_IN_AIM, FIST_AXIS,
  AIM_DESKTOP_PITCH, NECK_HOLD (potions, held by the neck), ORB_HOLD (bombs, orb on a stem), fistPoint().
  def.modelOffset.yaw (baked into the geometry; mirrored per hand with mirrorLeft). gripPose / gripPoint / gripDir return
  points in the def's model frame (modelOffset pos/rot/yaw). ModelBuilder adds frame(at, rot, fn, scale), gripFrame(fn),
  fistRod(t0, t1, r0, r1), orbStem({r, color, knob}), shieldMount({face, r, color}). One shared material, one draw call per
  model (procedural surface detail in the shader, tinted bounded specular).
  Re-authored for the hold frames: bow({height, depth, r, tipR, tipColor, segs, grip}) (AIM_HOLD: stave along ±Y, riser
  on the fist channel, tips returned in b.bowTips {top, bottom}); flask({r, neck, liquid, liquidGlow, glass, cork})
  (NECK_HOLD: bulb below y 0.1, neck y 0.10..0.19 in the fist, cork above); scroll({w, r, sheet, paper, knob, ink}) (rod
  in the fist along Z, roll out of the top of the fist, sheet unfurls toward the palm side −X).
  Archetype defaults (a def may override them): potion() modelOffset NECK_HOLD; bomb() modelOffset ORB_HOLD with spawn
  [0,0,0] / wick [0,0.065,0] (model space); scroll() mirrorLeft: true.
  gripPose on AI hands: a hand whose quat equals its aimQuat (VirtualHand: separate quaternion, same value within 0.01
  rad) has no grip frame, so for defs whose modelOffset carries a yaw (AIM_HOLD) the aim frame itself is used (looking
  along aimDir; not during a desktop swing) and muzzle / string points stay on the shot ray. RemotePlayer hands (aimQuat
  is the same object as quat) are not affected.
  Twohanded defs (local HandView): the hand locked by a twoHanded def in the other hand shows nothing of its own entry
  (no crystal, no model); a bow's string hand stays empty and gets the 'draw' pose (weight = the bow hand's state.draw).
  def.offhandModel?: true shows a second, purely visual instance of the def's model in that locked hand (gripped; offset
  mirrored for the left hand, the geometry too with mirrorLeft); hooks and hit tests run for the main hand only. Set on
  twin_fang_daggers and pressure_fist_gauntlets. RemotePlayer follows the same rule (locked hand: nothing, or the
  offhand instance).
  Grip space (src/char/gripSpace.js): FLAT_GRIP[side] = Quest Touch grip relative to the target ray (grip = aim x
  FLAT_GRIP), FLAT_AIM[side] its inverse. Net snapshots carry a grip for both rig modes: XR sends hand.quat, flat mode
  sends aimQuat x FLAT_GRIP[side]; RemotePlayer derives RemoteHand.aimDir = FWD x (quat x FLAT_AIM[side]).
The full catalogue (names, behaviour specs) is `docs/ARSENAL.md`.

## 11. Actors (`src/actors/`)
```
actors.spawn(type, pos, {team, yaw, summoner, ...}) -> actor (Combatant)   types: golem wisp brute colossus rival dummy guardian
  rival opts.closeUp: passed to avatars.create (DuelMode sets it: the duel rival preloads its LOD0 textures)
actors.list  actors.clear()  actors.update(dt)  actors.postStep(dt)  actors.count(team?)
implemented types: golem guardian wisp brute archer bomber knight (+ prop 'knight.shield') shaman dummy; ACTORS-B adds
  rival colossus serpent.   actors.registerType(name, Class)  actors.stats()  actors.lib  actors.renderer  actors.types
spawn opts: team yaw summoner level elite('burning'|'freezing'|'shocking'|'armored'|'splitting') scale life instant
  hpScale damageScale glow name.   Unknown type -> null + one console.warn.   MAX_ACTORS 72.
'kill' event: {target, source, type} + {victim, killer, actorType, elite, via?} (not emitted for props). via = the
  telekinesis-thrown actor or piece that dealt the killing blow within the last 0.2 s (via.thrower === source); thrown
  actors and pieces set victim._thrownVia / _thrownViaT just before their impact damage. The player's own death emits the
  same shape with actorType 'player'.   Wave logic must use actors.count('enemy') (props excluded), not
  actors.list.length.   'damage' event: {target, amount, type, source, point}.
Colossus: colossus.cores {armL, armR, legL, legR}; colossus.limbs() returns []. Actor.def gains stunMax (s, default
  Infinity), stunImmune (s, default 0), stunInAttack (default true); actor.stunned is a read-only per-frame flag.
spawn opt eliteLook ('burning'|'freezing'|'shocking'|'armored'|'splitting'): an elite's look (glow, tint, frost) without its
  stats (actor.eliteLook; the knight passes its elite to its shield prop).
Detached sculpted chunks keep their look: actors.adoptChunk(piece, chunk, scale, rig) (called by ChunkRig.detach) lends the
  chunk's BatchedMesh instance to its physics piece (the piece's own hull is hidden with piece.vis = 0.001);
  actors.releaseChunk(piece) gives the hull back; actors.ghosts lists lent instances. While lent, piece.lent is true and a
  fade-out writes piece.lentFade (1 → 0.02) instead of piece.vis, so the lent instance shrinks in place of the hull.
  Lending needs >= 200 free stone instances; at most 360 are lent (oldest first back to plain hulls), and debris older than
  30 s lying > 22 m from the eye gets its hull back. actors.renderer.onStarve (ChunkRenderer hook): called by alloc() when
  the stone pool is empty; Actors sets it to give back the oldest lent instance.
  ChunkRig.setState(frost, char, flash, wet = 0, burn = 0) (burn > 0.5 = burning look). Limb severing tests each chunk's
  real hull against the cut plane (not a joint sphere).
Damage numbers: follow-up hits on one target within 0.45 s are summed into one number.
```

### 11.1 Actor primitives for morph / summons (MS2: `src/actors/Actor.js`, `allyOrders.js`, `allyAI.js`)
```
DRIVEN BODY (any actor; lifted from Drake):  actor.setMounted(on) | actor.mounted = on
  AI (think / act) and own movement off; the caller writes actor.position (feet) + actor.yaw every frame (and the class'
  animation fields, e.g. drake flapRate / bank / pitch / breath); velocity / wish / grounded are derived from the motion
  (actor.mountGrounded = true|false overrides grounded, null = from the terrain). noTarget, not grabbable, no knockback,
  colliders (capsule + rig parts) only meet projectiles (Actor.js MOUNT_GROUPS). Damage that reaches it (after dmgMul /
  barrier) goes to actor.onMountedDamage(amount, type, source, point, dir) if set, else to morphHost.damage(...); its hp
  never changes. Hook for subclasses: onMountChange(on). RemoteAllies skips mounted actors.
spawn opt morphHost: combatant -> the actor is born mounted as that combatant's body (morph forms). Pass life: 0 and
  instant: true for a form body. actor.morphHost is kept.
actor.setScale(s)  s clamped to SCALE_MIN 0.2 .. SCALE_MAX 5; radius / height = def x s, mass = def x s^3, hp FRACTION kept
  (maxHp x s / old), dmgScale x (s<1 ? s : 0.6+0.4s) relative to the old scale, rig.scale = s (chunks, gait, IK), capsule
  and part colliders rebuilt once on their bodies, feet stay. Emits 'actor:scale' {actor, scale, from}.
actor.hidden = on | setHidden(on)   chunks invisible, colliders disabled, noTarget (AI NOT paused: set aiPaused too).
  An actor that dies while hidden is shown first (move it before killing it).
actor.setStone(level 0..1, owner) / addStone(rate, owner) -> level   tint -> stone grey, glow / moss fade; props whose
  host is the actor follow. level 1 = actor.petrified: aiPaused, pose frozen (animate skipped), statuses ignored, damage x
  Actor.js STONE_DMG[type] (cut 0 / impact, blast 2.5 / fire, cold, shock 0.25). Lethal -> stone debris only; the 'kill'
  event gets e.stone = true (gore: stay clean when e.stone or target.petrified). 'actor:petrify' {actor, owner, on} (once per actor; carried props such as the knight's shield turn to stone silently). A mounted body ignores one-frame jumps > 60 m/s when deriving its velocity (teleports).
  Lowering below 1 restores aiPaused as it was.
actor.shatter(kind = 'stone', source)   petrify (kind 'stone') + die(source, 'blast'): breaks into stone pieces now.
DECOYS (allyAI.js): addDecoy(d) / removeDecoy(d), decoys[]   d = { position, alive, team, damage(amount, type, source,
  point, dir) (required), center?, getAimPoint?(out), radius?, noTarget?, invulnerable?, applyImpulse?, lure? (distance
  factor, default 1, < 1 = more attractive) }. Actor.findTarget (every enemy type) and allyTarget consider decoys.
ALLY ORDERS (allyOrders.js, pure):  ORDER_KINDS follow | hold | stay | guard | focus   ORDER_RADIUS {hold 9, stay 3.5, guard 7}
  set(summoner, kind, {target, point, radius, yaw, actors}) -> record | null   setFor(actor, kind, opts) (per-actor
  override)   clear(summoner)   clearFor(actor)   get(actor) -> {kind, target, point, radius, anchor, version}
  kindOf(actor)   anchorFor(actor) (summoner, or {position, alive, isOrderAnchor} for hold / stay)   leashFor(actor, def)
  zoneFor(actor, out{x,z,r}) -> bool   inZone(actor, c)   focusOf(actor)   slotFor(actor, out) (formation slot: rings of
  6 at 2.2 / 3.0 / 3.8 m behind the summoner, golden-angle circle around a hold point)   orderVersion()
  follow (default) = the old behaviour; focus = that target at any range (reverts to follow when it is gone); hold / stay /
  guard = only hostiles inside the zone (around the point / the summoner). set() pokes the summoner's creatures
  (thinkT = 0, focus target assigned): the switch shows on the next frame.
  allyAI.allyTarget(a, skip) (alias targetFor) is order-aware; keepPrey(a, c) = stillPrey unless a different focus was
  ordered (committed attacks). Summon AIs use followTarget() = anchorFor(this), leash = leashFor(this, LEASH).
```

### 11.2 Morph core — transformation forms (MS1: `src/arsenal/lib/morph.js`, `Rig.js`, `Player.js`)
```
import * as morph from 'src/arsenal/lib/morph.js'  (also `morph` from src/arsenal/lib/index.js)
morph.registerForm(def) -> frozen def   throws on bad id ([a-z0-9_]{1,24}) / duplicate / unknown kind / body form without
  body.type / attack without fn.   morph.unregisterForm(id)  morph.formOf(id)  morph.formIds()  morph.active(who) -> def|null
MorphDef { id, kind 'self'|'body'|'critter', name,
  body { type (actor type), scale 1, hideNear 0.45, follow 'yaw', fpParts, bind }   (body / critter only)
  view { scale 1 (0.25..3.5), eye null|world eye m, capsule null|{r,h} (m at view.scale; null = human x scale), fade 0.25,
         ease 0.6 (s), tint [r,g,b] }
  motion { speedScale 1, jumpScale 1 (both x max(0.55, sqrt(scale))), gravityScale 1 (min), airControl 1 (x), maxFall 40
         (min), airJumps 0 (max), noFallDamage false (forced at scale >= 1.8), fly (free data for the def) }
  hp 0 (form HP pool, 0 = none)  bleed 0.5 (overflow factor)  duration 20|Infinity  upkeep 0 (mana/s)
  damageTypes {type: factor} (before the pool)  canCast false (true keeps spells / weapons)  canGrip false
  attacks { key: { on 'trigger'|'hold'|'release'|'grip'|'swing'|'punch', fn(st, who, hand, dt), cd s, speed m/s,
            hand 'left'|'right' } }   onBegin(st, who)  onEnd(st, who, reason)  tick(st, who, dt) }
morph.begin(who, id, {scale, duration, hp, source, quiet}) -> MorphState | null; who.morph.lastRefusal =
  'unknown'|'already'|'dead'|'room' (no room for the bigger capsule, e.g. under a roof)|'slot' (body actor spawn failed).
  Local player: capsule rebuilt (moved to a free spot next to a wall), rig.setWorldScale(scale, ease, eyeShift),
  comfort fade (settings.morphComfort), spells suspended unless canCast (localCaster.enabled false, handView hidden),
  net extras mf = id / sc = scale. Body forms spawn actors.spawn(body.type, feet, {morphHost: who, life: 0, instant}).
morph.end(who, reason) -> bool   reasons: revert timeout hp death respawn mode mana body net (+ any string). Everything
  restored (capsule, view, hands, extras); body actor die() on hp / death, expire() otherwise. Ends automatically on
  'kill' (target), 'player:respawn', 'mode:start' / 'mode:end' (instant view reset), form HP 0, duration, upkeep.
morph.update(who, dt) (Player.update, before movement; no allocations)  morph.tick(game, dt) (timed effects on others)
morph.absorb(who, amount, type) -> amount reaching the player (Player.damage calls it after damageScale / types):
  form type factors, then the pool absorbs; the overflow passes x bleed and the form ends ('hp') on the next update.
Revert: both tracked hands within 0.26 m x max(0.5, scale) of the head for 0.6 s (after leaving the face once); desktop R.
morph.curse(actor, critterFormId, t, owner) -> bool  original hidden + aiPaused, critter (team neutral) takes its place,
  damage to the critter x1.5 to the original, which reappears at the critter's spot (status.dizzy 1 s). Local player:
  begins that form on itself.
morph.setScaleTimed(target, s, t, owner) -> bool  actor.setScale (0.3..2) then restored; local player: built-in self form
  '_scale' (keeps casting).   morph.petrify(target, rate, owner) -> level  actor.addStone, decays 0.25/s when not
  refreshed, full stone 6 s; players only status.frozen 3 s (never shattered).   morph.timedCount(game)
morph.ik2(root, target, l1, l2, pole, outMid) -> reach (analytic two-bone IK, plain {x,y,z})
Events: 'morph:begin' {who,id,scale}  'morph:end' {who,id,reason}  'morph:hit' {who,amount,type,hp}
  'morph:refuse' {who,id,reason}  'morph:curse' {target,owner,formId,t}
Rig: rig.setWorldScale(s 0.2..5, ease s, eyeShift m) uniform dolly scale pivoting on the head; camera near / far and Sky fog
  range are divided by the scale (constant in world metres)   rig.worldScale  rig.scaling  rig.eyeShift (dolly height
  above the feet; Player adds it)   rig.comfortFade(r, g, b, seconds)  rig.fadeOpacity.
  Hand.localPos is in tracking metres (dolly scale divided out); vel / pastPosition are world (scaled once).
Player: setBody({radius, height}) capsule rebuild (feet fixed; autostep / snap scale with the height)  bodyFits(pos, r, h)
  findBodySpot(r, h, out, wide) -> out|null  shiftTo(pos) (feet + view, keeps velocities)  player.morph (MorphState)
Settings: morphComfort 'fade'|'none' (default fade), morphFpBody true. Strings: S.morph (src/ui/strings.js).
```

## 12. Modes, UI, Net, WorldGen
```
modes.start(id, opts) ids: 'title' 'sandbox' 'pve' 'duel' 'online'   modes.current {id, ...}  modes.update(dt)
modes.allowsAutoRespawn() modes.spawnPointFor(combatant) -> Vector3|null
ui.isMenuOpen() ui.toast(text, s) ui.banner(title, subtitle, s) ui.setObjective(text) ui.showMainMenu() ui.hideMenu()
ui.showResult({title, lines[], buttons[]}) ui.update(dt) ui.lateUpdate(dt)
net.remotes (array of remote Combatants)  net.state ('offline'|'hosting'|'joining'|'connected')  net.host() net.join(code)
net.leave()  net.onLocalDamage(target, amount, type, owner)  net.broadcastCast(...)  net.broadcastEdit(...)
net.broadcastEdit('crater', {flood}): a negative depth on the wire means flood; receivers apply worldFX.dryDepth on
  their own pre-edit terrain for the rest (same rule as the sender's worldFX.crater). No caller in src yet.
worldgen.build(seed) worldgen.spawnBlueprint(name, pos, yaw, opts) -> structure  worldgen.reset()
worldgen.spawnPoints {player, duel:[a,b], pveEnemy:[...], online:[...]}  worldgen.arenaCenter
net join errors include kind 'p2p' (direct connection to the host timed out: 'ホストに直接接続できませんでした。別のネットワーク
  でお試しください'); guests rate-limit relayed traffic per original sender.
```

### 12.00 Modes — implemented API (`src/modes/`)
```
modes.start(id, opts)  modes.current {id}  modes.update(dt)  modes.allowsAutoRespawn()  modes.spawnPointFor(c)
modes.register(id, Class) / has(id) / ids   modes.restart(extra)   modes.points()   modes.resetWorld()
modes.teleportPlayer(pos, yaw, respawn)   modes.hud (ModeHud)   modes.rivals   modes.worldDirty
modes.record(key) / setRecord(key, v, higherIsBetter)      events: 'mode:start' {mode}, 'mode:end' {mode, result}
opts: pve {difficulty, setup, wave, restTime}  duel {rival, rivalId, setup, browse, roundTime}
      online {killsToWin=5, timeLimit=360, fromNet}  sandbox {infiniteMana, dummies, hints}   URL: difficulty, wave, rival
hud.set({title, sub, lives, score, timer})  hud.setBoss(actor|null, {name, color})  hud.reset()
  In XR the panel moves below the eye line only for a giant boss (height ≥ 4 or radius ≥ 1.2) that fills its band.
   boss bar reads actor.boss {name, hp, maxHp, phase, parts[]} when present, else hp/maxHp
Extra modes (tutorial, challenges): subclass Mode (static id; enter/exit/update/onKill/onDamage/onPlayerDeath/onRespawn/
   onBoss) and register them from src/modes/registerExtra.js: `export default function (modes, game) { modes.register(id, C) }`
Actors side: rivals honour actor.passive / setPassive(b) during countdowns and accept spawn opts {team:'rival', rivalId,
   difficulty, name}; bosses emit 'boss:start|phase|partDestroyed|end' {actor} and expose actor.boss.
Net side: peers call modes.start('online', {fromNet:true}); end with modes.current.endMatch?.({players, reason}) or emit
   'net:matchEnd'; OnlineMode reads net.players [{id, name, isHost, isLocal, kills, deaths}], net.isHost, net.matchTime,
   net.startMatch().   progress.note names used by modes: waveClear, duelWin, duelLoss.
```

### 12.0 WorldGen — implemented API (`src/world/WorldGen.js`, `src/world/blueprints/`)
```
await worldgen.build(seed)   re-entrant; sets player.spawnPoint (title knoll with no mode / mode=title, else plaza)
worldgen.reset() -> ms       restore terrain + grass/soil/wet (own snapshot; Terrain.restore() alone does not) + all pieces
worldgen.rebuildNear(pos, r) -> number of structures rebuilt
worldgen.spawnBlueprint(name, pos, yaw, opts) -> structure | null   opts: blueprint options + seed, flatten:false
worldgen.blueprintNames      house barn tower windmill well stall bridge ruins wall tree pine boulder bush barrel crates
                             fence lamp bench woodpile hay scarecrow sign cart
worldgen.spawnPoints { player, duel[2] (20 m apart, facing), pveEnemy[8], online[8], title }  each a Vector3 with .yaw
worldgen.arenaCenter  worldgen.titleView {pos, yaw}  worldgen.instances  worldgen.anchors  worldgen.info  worldgen.seed
worldgen.stats { pieces, hulls, loose, buildMs, resetMs, byName }      events: 'world:built', 'world:reset'
blueprint kit Builder (src/world/blueprints/kit.js): b.patternAt(p, x, y, z) (= pieces.renderer.setPatternOrigin, §7.1),
   b.patternShift(p, dx, dy, dz) (shift the current origin, e.g. roof courses to the drip edge), b.glowAt(p, opts)
   (= pieces.renderer.addGlow); b.box() anchors brick / plaster / stone patterns to the structure frame by itself.
```
Ground shading: terrain.shade (src/world/terrainShade.js) bakes sun visibility + ambient occlusion of static pieces into a
256² RG8 texture on 'world:built' / 'world:reset' and re-bakes changed 16×16 tiles incrementally (destruction, terrain edits,
sky mood): sample(x, z, channel = 1) -> 0..1 (channel 0 = sun visibility, 1 = AO; 1 = open), rebuild() (synchronous full
bake), update() (called by terrain.update: piece scan, queued bands under a 1 ms budget, upload), onTerrain(ix0, iz0, ix1,
iz1) (vertex rect; called by Terrain on height edits), tex (DataTexture = SHARED.uShadeTex.value), stats {records, bakeMs,
bands, lastFullMs}. Terrain attribute aGround vec4 (x bare ground, y sand / riverbed, z rock soil, w detail allowed).
sky.sunTarget (unit Vector3: the sun direction of the current mood; the bake follows it).
skyShared.js: SHARED.uShadeTex / uShadeK / uShadowTint, GLSL_SHADE vec2 groundShade(vec2 xz) (sun visibility, AO),
worldIrradianceShaded(N, sunVis, ao). Only terrain and grass receive the baked shading (pieces, actors, avatars do not).
No real-time shadow maps (Quest budget).
Trees, pines, boulders and bushes (PvP cover) and terrain heights are identical on every tier; only small village props
and piece granularity differ. terrain.updateSeq increments once per terrain.update; listeners may be called several times
per update (one call per dirty rect, up to 4).
Same terrain and structure positions on every quality tier (only piece granularity and prop counts differ), so per-piece
network ids do not match between peers on different tiers: net syncs destruction by position/plane, not by piece id.

## 12.1 Music, Progress, Arsenal loader (added systems)
```
music.setScene('title'|'explore'|'combat'|'boss'|'duel'|'tutorial'|'silence', {fade})  music.setIntensity(0..1)
music.stinger('wave'|'kill'|'victory'|'defeat'|'unlock'|'slowmo'|'rankup')  music.update(dt)   (settings.musicVolume)
progress.addXp(n, reason)  progress.note(eventName, data)  progress.rank {level, xp, next, title}
progress.mastery(id) -> {uses, kills, stars}  progress.tried(id) -> bool  progress.achievements (list with done flags)
progress.records  progress.setRecord(key, value, higherIsBetter=true) -> isNew   progress.reset()
events: 'progress:rankup' {level,title}  'progress:achievement' {id,name}  'progress:mastery' {id,stars}
arsenal (src/arsenal/index.js): init() registers all content defs into game.spells; arsenal.count
game.slowMo(seconds, scale=0.25) (lead: Game.js) — decisive-moment slow motion; ignored in online mode
```
Frame order additions: progress.update after modes.update; music.update after audio.update.

## 13. Testing
- Harness: `tests/lib/harness.cjs` (Vite dev server + headless Chromium SwiftShader). `?test` skips the boot screen,
  `&mode=sandbox` starts a mode, `&emu=1` installs IWER (Quest 3 emulation) — see `tests/xr-smoke.cjs`.
  Drive deterministic frames with `t.step(n)` (calls `window.__game.step`). Screenshots go to `tests/shots/`.
- Pure logic can be tested in Node directly (`node tests/unit/xxx.test.mjs`; Rapier and three import fine in Node).
- Wrap every command in `timeout`; never leave servers/browsers running; the machine has 4 cores shared with other agents.
- `npm run build` must succeed. Existing tests `tests/smoke.cjs` and `tests/xr-smoke.cjs` must keep passing.

## 14. Characters (`src/char/`) — REALISTIC human models (user requirement, top priority)
User requirement (verbatim intent): arms and humans must be realistic 3D models, every body part modelled in detail, the
face parts (eyes, lids, brows, lashes, nose, lips, teeth, ears) modelled in detail, with real textures; and players /
mobs must be cut apart as finely as buildings are.
Source assets: the CC0 MakeHuman-derived data set (npm devDependency `ara3d-data`: base body, shape targets, skeleton,
20 skins, eyes, brows, lashes, teeth, tongue, hair, outfits, LOD proxies). They are converted OFFLINE by
`tools/build-characters.mjs` into `public/models/char/` (GLB + textures); the shipped game loads only those files.
```
game.arms (first-person arms of the local player: realistic skinned arms + hands with textures, IK-driven, XR + flat)
  arms.active (bool: when true, other systems must NOT draw their own hand geometry)  arms.visible
  arms.setPose(side, 'relax'|'fist'|'grip'|'point'|'cast'|'pinch'|'draw', weight)  (finger pose hint; default from trigger/grip)
  arms.attachPoint(side) -> Object3D in the palm for held models (handle along local −Z through the fist, like XR grip space)
  arms.sever(side, planeWorld) / arms.restore(side)   (stump at the plane on that arm; hand + held model hidden; the cap
  is a layered stumpMaterial disc, seared when settings.dismember is 'magic')
  arms.severed {left, right}   arms.gripWorld(side, pos, quat)   arms.focusLocal(side, out)   arms.stats()
  arms.setModelProvider(provider) -> Promise<bool>    swap the arm model (another rig) without touching IK/pose code:
     provider = { id, load({ game }) -> Promise<{ left: ArmModel, right: ArmModel }> }; ArmModel = { root, meshes?, scale?,
     bones {wrist, forearm?, upperArm?, twist?, shoulder?, cuff?}, fingers {thumb[3], index[3], middle, ring, pinky},
     rest {dorsal, toElbow?}, grip Matrix4, axes?, poseBase?, open?, capRadius?, setSkinTone?, setAccent?, dispose? }
     — the full description is the header of src/char/Arms.js (finger poses are 20 curl/spread angles, rig-independent).
  arms.update(dt)
game.avatars (realistic humans: rival mages, remote players, NPCs, the local player's own body when it must be seen)
  avatars.presets -> [{ id, name (ja), gender, age, build, ... }]     avatars.preload(ids?) -> Promise
  avatars.create({ preset | seed, height, colors, name, lod, closeUp }) -> Avatar | null   (usable at once: shows a neutral
      placeholder silhouette until its GLB is loaded, then swaps in place; avatar.ready is a Promise)
  avatars.update(dt, gdt)     avatars.stats() -> { avatars, drawCalls, tris, ms }
  Avatar: root (Object3D), ready, loaded,
    setTransform(pos, yaw), setVelocity(vec3), lookAt(point), setHandTargets(left|null, right|null) ({pos, quat} world),
    setHead(pos, quat) (tracked VR head for remote players), setFingerPose(side, name, w), attach(side, object3D),
    gesture(name, {dir, power}) (cast/swing/ward motions for AI), handWorld(side, outPos, outQuat),
    expression(name, w) ('blink'|'angry'|'pain'|'shout'|'smile'|'neutral'), hit(dir, strength), die(opts), respawn(),
    setTint(color, amount), setVisible(b), dispose(),
    // --- dismemberment support (consumed by game.sever, see §15)
    PARTS: head neck chest abdomen pelvis upperArmL forearmL handL upperArmR forearmR handR thighL shinL footL thighR shinR footR
    partAt(worldPoint) -> part name | null         partBounds(part, outSphere {center, radius}) (world, current pose)
    bake() -> BakedMesh   CPU-skinned snapshot of the CURRENT pose in WORLD space, everything visible merged
        { positions Float32Array(3n), normals Float32Array(3n), uvs Float32Array(2n), indices Uint32Array,
          parts Uint8Array(n) (index into PARTS per vertex), groups [{ start, count, materialIndex }], materials [THREE.Material] }
    sever(part, planeWorld, opts?) -> bool   the LIVE avatar loses everything beyond the plane along that limb chain (the
        plane is stored in the limb bone's local space and follows the animation; fragments beyond it are discarded and a
        cap is drawn on the stump); `avatar.severed` (Set of parts). Valid for arm and leg parts and 'head'.
        opts.seared: charred 'magic' cap instead of flesh (Sever.severLimb passes mode === 'magic').
```
Implemented additions (src/char/Avatars.js, src/char/avatar/*, src/char/Arms.js):
```
avatars.pose(avatar) -> bool          force one pose + LOD update now (bake() calls it itself for hidden / stale avatars)
avatars.create({ ..., local: true })  never takes an LOD0 slot; hidden avatars cost nothing in update
avatars.create({ ..., closeUp: true })  starts loading the preset's LOD0 textures as soon as the base asset is ready (LOD rules
  unchanged; about 19 MB GPU per preset, freed by IDLE_KEEP); used for the duel rival
avatars.preload(ids?, withLod0?)      the settings.avatar preset is preloaded at init (the local body must be ready)
avatars.armsReady -> Promise<bool>    the realistic first-person arm provider (src/char/avatar/armProvider.js) is
                                      installed from Avatars.init; settings.realArms === false or ?arms=builtin keeps the
                                      built-in generic hand. arms.providerId names the active provider.
arms.bake(side) -> BakedMesh | null   whole visible arm in world space (ignores the stump clip); delegates to the
                                      optional ArmModel.bake(); the built-in hand returns null
settings.avatar                       preset id (or { preset, colors }) of the local player's body; default 'apprentice'
avatars._flushIdle(force)             frees presets unused for 40 game seconds (idle presets stay resident until then);
                                      a preset that fails to load is retried after a 5 s cooldown
arms.setGripPitch(side, rad)          tilt of the closed hand about the attach X axis around the fist centre (clamped
                                      ±π) for a held model tilted the same way inside the attach frame. Call every frame
                                      while it applies (like setPose); acts only while a 'grip' hint is live (no menu) and
                                      eases back to 0 otherwise. Past -0.3 rad the fist also rolls about the handle axis
                                      (attach Z, mirrored per hand) by 1.3 x the excess; the attach point itself is not
                                      tilted. HandView sends def.desktopPitch in flat mode for a gripped main-hand model.
makeMaterial(kind, tex, tier, shared, a2c, extra = null)   (avatar/materials.js) extra.mouth: AV_MOUTH variant that
                                      darkens the mouth interior by the per-vertex '_mouth' attribute (0 open .. 1 black);
                                      Avatar passes it for 'skin' / 'face' when the geometry carries '_mouth'.
                                      CharAsset (avatar/assets.js, _fixMouth) sets '_mouth' on geo.face (teeth, tongue) and
                                      geo.skin (mouth cavity), makes the tongue follow the jaw morphs, and exposes
                                      asset.mouth = { zF (front of the teeth), yLo, yHi (teeth height range) } (bind
                                      space).
stumpMaterial(seared = false)         shared stump-cap material per variant (layered flesh / charred 'magic' cut)
```
Assets: `npm run build:chars` (tools/build-characters.mjs) rebuilds public/models/char/ (9 presets, ~2.5 MB each,
lazy-loaded per preset); licences in public/models/char/LICENSE.md.
Frame order additions: avatars.update and arms.update run after ui.lateUpdate, right before render.
Budgets (Quest 3S): LOD0 ≤ ~15k vertices and ≤ 4 draw calls per avatar within ~6 m, LOD1 ≤ ~5k / 2 draw calls,
LOD2 ≤ ~1.2k / 1 draw call; at most 4 LOD0 avatars at once; textures ≤ 1024² (2048² only on tier 'high').
Enemies other than humans stay sculpted from irregular rock / wood / metal chunks (physically destructible).

## 15. Dismemberment (`src/sever/`) — bodies are cut like buildings (user requirement)
```
game.sever
  sever.cutBaked(baked, plane, { owner, vel, sourceAvatar }) -> pieces[]   slice a BakedMesh by a world plane, cap the cuts,
        split into connected components, spawn each as a physical, re-cuttable flesh piece
  sever.cutAvatar(avatar, plane, { owner }) -> pieces[]   bake → hide the avatar → cutBaked (lethal cuts / corpses)
  sever.severLimb(avatar, part, plane, { owner }) -> piece | null   LIVE avatar keeps animating with a stump (avatar.sever)
  sever.cutAt(plane, center, radius, { owner }) -> n    re-cut existing flesh pieces in a region (called by worldFX.cut)
  sever.handleCut(combatant, avatar, plane, owner, hit) -> 'limb' | 'body' | null   the standard policy for humanoids:
        dead / lethal → cutAvatar; alive → sever the limb the blade region (hit.center, hit.radius) actually crossed
  sever.clear()   sever.stats() -> { pieces, tris, drawCalls, ms }   sever.update(dt)
settings.dismember: 'full' (default) | 'magic' (seared, glowing cuts, embers) | 'off' (bodies dissolve, nothing is cut)
sliceMesh(mesh, plane, opts) (src/sever/slice.js, header documents it) cap options: capRoles ([materialIndex] -> 'shell'
  (a garment: its loop stays open when it encloses another cut loop, capped when it is the only surface) | 'none' (hair
  cards: never capped)), fillHoles (inner loops are filled, e.g. the mouth cavity), capDist (Steiner points; every cap
  vertex's normal LENGTH = 2 + its distance to the rim, plain caps keep 1; recuts keep it), debugLoops (array that
  receives {mat, area, n, open, hole} per cut loop). Body cuts pass capRoles from makePieceMaterials' material.userData
  .capRole (cloth 'shell', hair 'none') with fillHoles and capDist.
```
Combatant.onCut(plane, owner, hit) — `hit = { center: Vector3, radius }` is the finite blade region (third argument, added
for limb selection; older callers may omit it). Flesh pieces are capped (≤ ~28 live, oldest dissolve), re-cuttable down
to a minimum size, and never carry gameplay state. Chunk-built mobs (golems …) are cut by the convex slicer of Pieces:
a blade through a limb severs that limb (chunks beyond the plane fall, crossing chunks are sliced), the mob lives on
without it when the limb is not vital.

### 15.1 Local player (implemented in src/player/Player.js)

- `player.onCut(plane, owner, hit)` -> 'limb' | 'body' | null. Alive: the arm whose forearm is inside the blade
  region is cut (`arms.bake?.(side)` -> `sever.cutBaked(..., { sides })` for the flying piece, then
  `arms.sever(side, plane)` for the stump); `player.handDisabled[side]` = 4 s (SpellCaster cancels and ignores that
  hand, Telekinesis drops what it holds), then the arm is conjured back (`arms.restore`). Emits
  `'player:limb' { player, side, owner }`. Dead (lethal cut): a hidden body avatar (`settings.avatar` or
  'apprentice') is posed at the player's feet and sliced with `sever.cutAvatar`.
- Respawn restores both arms. `settings.dismember === 'off'` disables all of it.

## 16. Gore (`src/gore/`) — gore levels, blood, wounds, strikes, cut reports (owner request: more gore)
Design: gore levels are COSMETIC and LOCAL (never sent on the wire, never readable by peers). Limb-loss GAMEPLAY (hand
disabled 4 s, rival / actor limb lost, death) is identical at every level; only the presentation changes.
```
settings.gore: 'off' | 'magic' | 'standard' (default) | 'max'     settings.goreSeen: the one-time notice was confirmed
settings.dismember: LEGACY mirror ('off' | 'magic' | 'full'), written by game.gore; a direct write is still honoured
  (old saves without settings.gore migrate on load: full -> standard, magic -> magic, off -> off)

src/gore/levels.js (pure):
  GORE_LEVELS, GORE[level] = { cut, anat, blood, wound, spill, corpse, pool, spillMax, fleshMul, bloodMul, decals }
  goreLevel(settings)  legacyDismember(level)  dismemberToGore(v)  normLevel(v)  levelOf(game)   <- use levelOf in systems
  goreCaps(level, tier, perfLv, out?) -> { fleshMax, organMax, corpses, spillMax, bloodParticles, emitters, decals, pools,
        wounds, rays, anatLod0, anatLod1, newPools, corpseDissolve }   (tier = game.qualityName; perfGuard.level >= 2 -> x0.6)

game.gore (src/gore/Gore.js, system after 'sever'; update after sever.update)
  gore.level  gore.cfg (GORE row)  gore.caps (goreCaps, re-read on 'perf:guard')  gore.tune.strike
  gore.setLevel(level)     persist + mirror; lowering clears blood ('all' incl. flesh pieces at 'off'); emits 'gore:level'
  gore.strike(target, opts) -> reused { cut, lethal, parts[], wound, point }   weapons / blades reaching a body
  gore.hitFx(target, point, dir, k)          hit feedback by body class (default: 'bloodless' burst)
  gore.bleedAt(point, dir, amount=1, kind='red')   gore.bleedFrom(host, lp, ld, opts) -> handle | -1   gore.stopBleed(h)
  gore.splat(point, normal, radius, kind, opts)    gore.pool(point, litres, kind)
  gore.bloodNear(point, r) -> litres   gore.consume(point, r, maxLitres) -> litres   (work at every level: virtual litres)
  gore.wound(target, kind 'slash'|'stab'|'burn'|'bruise', point, dir, size) -> bool   gore.smear(target, part, amount)
  gore.bloodyWeapon(model, amount)
  gore.bodyOf(actor) -> { bleed, hit, cut, wounds }   gore.registerBodyClass(typeId, 'flesh' | row)   (mods, content)
  gore.clear('all' | 'blood' | 'pieces' | 'wounds' | 'corpses')     ('all' on 'mode:start' / 'world:reset')
  gore.stats() -> reused { level, blood, emitters, decals, pools, flesh, small, corpses, wounds, cutMs, lastCut }
  gore.register(name, module)   feature modules: 'blood' (blood.js), 'wounds' (wounds.js), 'strike' (strike.js),
        'creatures' (creatures.js), 'report' (report.js); optional module methods init(gore), update(dt), clear(what),
        setLevel(level, prev), stats(out) plus the delegated methods above. Gore checks cfg switches before delegating
        (blood / splat / bleedFrom / bloodyWeapon need cfg.blood, wound / smear need cfg.wound).
Events: 'gore:level' { level, prev }   'gore:cut' (cut report, src/gore/report.js)
```
- `sever.mode` = `legacyDismember(levelOf(game))`. At level 'off' `sever.handleCut` still severs crossed limbs of a living
  avatar (seared stump + light motes, no flesh piece, 'actor:limb' emitted) and returns 'limb'; a lethal cut returns
  null (the caller dissolves the body). `player.onCut` at 'off' disables the hand exactly as at the other levels (§15.1)
  without spawning the flying piece. This supersedes "`settings.dismember === 'off'` disables all of it" in §15.1.
- Settings row 流血・切断表現 (src/ui/Menus.js): 4-way segment, note per level, 最大 asks first, online note; the
  one-time notice (main menu, skipped in ?test) sets goreSeen.

### 16.1 Procedural anatomy (`src/sever/anatomy.js`, gore G2) — pure data, no three.js
```
buildAnatomy(asset, detail = 'A' | 'B') -> {
  position Float32Array(3n), normal Float32Array(3n)     bind space of the CharAsset (same space as its skin)
  uv Float32Array(2n)       u = tissue + 0.5 (tissue id per vertex), v = loft parameter 0..1 along the element
  bone Uint8Array(n)        rig bone index (asset.names order); constant over an element (rigid, no weights)
  part Uint8Array(n)        body-part id of that bone (the 17 partSeg parts); constant over an element
  index Uint16Array(3t)     triangles; element e owns index[e.i0 .. e.i1) and vertices [e.v0 .. e.v1)
  elements [{ id, name, tissue, part, bone, v0, v1, i0, i1, closed: true, spill, center[3], volume }]
           every element is a closed, outward-oriented 2-manifold (the cranium also carries an inward cavity shell);
           spill = soft organ (brain, eyes, heart, lungs, liver, stomach, spleen, kidneys, gut) that may fall out of a cut
  vessels  [{ name, part, bone, a[3], b[3], radius, flow }]   14 segments (aorta thoracic / abdominal; carotid, iliac,
           brachial, radial, femoral, tibial per side .L / .R) for spurting stumps
  boneSeg  [{ part, element, a[3], b[3], r }]                  long-bone axes (stump bone ends, cut reports)
}
TISSUE { BONE 0, CARTILAGE 1, BRAIN 2, HEART 3, LUNG 4, LIVER 5, STOMACH 6, GUT 7, KIDNEY 8, VESSEL 9, EYE 10 }, TISSUE_NAMES
ANATOMY_BUDGET { A: { tris 4200, verts 3400 }, B: { tris 1200, verts 1200 } }   anatomyBytes(rec) -> bytes
```
- Deterministic (byte-identical per preset); first build of a preset ~16 ms (surface analysis, cached per asset), later
  builds A ~5.5 ms / B ~2 ms on desktop: build once per preset at load or on first cut, never per frame.
- Every vertex lies inside the real body surface (skin + cloth + face) of all 9 presets (tests/unit/anatomy.test.mjs).
- Node loader for tests: `loadPreset(id)` in tests/unit/charglb.mjs.

### 16.2 Slicer cap role `'inner'` (`src/sever/slice.js`, gore G3) — nested anatomy in the same `sliceMesh` call
```
sliceMesh(mesh, plane, { ...today's opts,
  capRoles[g] = 'inner'      material group g holds nested closed meshes (bones, organs); other roles unchanged
  elementOf  Uint16Array(n)  element id per input vertex (default mesh.elementOf, else 0)
  innerTag   [element] -> tissue   tag source (recommended, required for recuts: cap UVs are planar and carry no tag);
                                   default floor(uv.x) of the cut edge's vertex (G2 meshes: uv.x = tissue + 0.5)
  innerOffset (m, 4e-4)      inner caps + the inner rims move this far out of each piece along the cap normal
}) -> res + { stray (inner loops dropped: centre outside every body loop of the plane), strayDropped (components),
              caps: { tags[], elements[], tris[] } per capped loop (debug; tag 0 = body, 1 + tissue = inner) }
Component (inner only): inner: true, elements: [ids], elementOf Uint16Array(verts); hullPoints is computed on first read.
Body components get inner: false. Arrays of inner components are views into shared per-cut buffers.
Cap normal length: body |n| = 2 + rimDist (capDist) or 1; inner |n| = 2 + 2 * (1 + tissue) + d, d = min(.999, rimDist/.05)
  (inner caps have no Steiner points, d = 0 there). Decode: t = floor((|n| - 2) / 2 + 0.01) (float32 lengths), t <= 0 body.
Inner cap triangles use the same cap material index as body caps.
```
- Without any `'inner'` role the output is byte-identical to the pre-G3 slicer (101 golden slices in
  tests/unit/sever-slice.test.mjs); body components are byte-identical with or without anatomy in the mesh.
- Inner loops never take part in fillHoles / 'shell' coverage or body hole ownership; they nest only with loops of the
  SAME element (hollow cranium: ring cap; brain: own disc). Inner components are never merged by mergeContained; the
  inward cavity surface of a hollow element joins the outer surface of the same element that encloses it.
- Stray rule only applies when the plane cut at least one body loop (an inner-only mesh, e.g. a spilled organ, is capped).
- `mergeComponents(list)` keeps `elementOf` / `elements` / `inner` when every input has them.

### 16.3 Blood (`src/gore/blood.js`, gore G5) and the shared decal pool (`src/fx/Decals.js`)
- `game.gore` blood surface (section 16): `bleedAt(point, dir, amount = 1, kind 'red'|'ichor')` = budgeted drop burst
  (8-14 x amount x cfg.bloodMul, 50 deg cone) + 2 (standard) / 3 (max) queued probe rays (2.5 m, terrain + static + resting
  pieces) that leave splats (walls: elongated splat + a drip growing 0.25 m down in 4 s); `bleedFrom(host, localPoint,
  localDir, { flow (>= 0.6 arterial: pulses 1.6 Hz, amplitude exp(-t/2.5), 5 s / 9 s at max, then 1 drip/s for 10 s;
  < 0.6 venous drips), life, drip, kind, world (point / dir given in world space) }) -> handle | -1`; host = Object3D
  (stops when it or an ancestor is hidden / leaves the scene), an object with `position` / `quaternion` / `alive` /
  `fading` (flesh piece), or null (world); any other object -> -1. `stopBleed(h)`, `splat(point, normal, radius, kind,
  { cell (decal kind), dir, aspect, rot, host, ground, life, growT, grow0 })`, `pool(point, litres, kind)` (merges within
  0.5 m; r = min(rMax, 0.36 sqrt(L)), rMax 0.6 / 0.8 at max, x0.7 on soaking soil; litres-only at off / magic),
  `bloodNear(p, r)`, `consume(p, r, maxL)`.
- Budgets = `gore.caps`: `bloodParticles` (token bucket: a token is released >= 1.2 s after use; drop life <= 1.2 s, so
  live blood particles never exceed it), `emitters` (oldest replaced), `decals` (blood quota of the decal pool, oldest
  blood mark recycled, other groups never evicted, max 3 blood marks over one spot), `pools`, `rays` per frame,
  `newPools`. Lifetimes: splats 45 / 90 s, pools 60 / 120 s, wall drips 30 s, 3 s fade; drying 20 s (darker, no gloss).
- Sources wired: `Sever._cutFx` ('full' mode -> bleedAt), `Sever.cutBaked` (lethal: `blood.onCutPieces(pieces, plane,
  center)`: arterial on the largest piece, 1.5 s drip on the largest piece of the other side, 0.35 L seed pool),
  `Sever.severLimb` (`blood.onSever(avatar, plane, distalSign, piece, center)`: arterial on the avatar's stump cap),
  resting flesh pieces (capMode 'full', volume >= 2 L) feed a pool 0.05 L/s for 8 s (0.09 / 14 s at max),
  `gore.hitFx` (body classes, 16.4). G4 may replace the cut-centre emitters with vessel-driven ones.
- Cleanup: `gore.clear('all' | 'blood')` stops emitters, removes pools, blood decals and blood / ichor particles in the
  same frame; Gore clears on `mode:start` / `world:reset`; lowering the level clears. `gore.stats()` adds `blood` (live
  drops), `emitters`, `decals` (blood marks), `pools` (drawn), `poolLitres`, `poolsVirtual`.
- Particles (`src/fx/Particles.js`): types `blood`, `ichor` (alpha pool, shape `SHAPE.BLOOD` 8), presets `bloodBurst
  bloodSpray bloodDrip bloodMist ichorBurst` (unbudgeted, for content); `particles.onSplat = (x, y, z, vx, vy, vz, size,
  typeId) => void` (landing of a blood / ichor drop on the ground, <= 3 calls per frame); `particles.bloodCount`;
  `particles.clearType(type)`.
- Decal pool `game.decals` (created by blood on first use when nothing else made one; one InstancedMesh `fx-decal`, one
  draw call, hidden = 0 draws when empty; pool 64 / 112 / 192 by tier): `add(kind, pos, normal, opts) -> handle | -1`
  (opts: radius, aspect, rot | dir, color, life, fade, grow0, growT, wetT, alpha, host (removed when it moves > 0.15 m
  or dies), ground (removed when the terrain under it changes > 8 cm), quota, maxCover), `setRadius`, `remove`, `alive`,
  `clear(group?)`, `count(group?)`, `cover(group, x, y, z)`, `stats()`, `update(dt)`. Kinds (`KINDS`): `blood_splat_a/b/c`,
  `blood_pool`, `blood_streak`, `blood_drip` (group 'blood'); new kinds / atlas cells (2 free) for other groups go here.
  Atlas: `bakeDecalAtlas()` (pure, 512 x 256 RGBA, R coverage, G thickness), no image files.

### 16.4 Body classes (`src/gore/creatures.js`, gore G8)
- `BODY` rows `{ bleed: 'red'|'ichor'|null, hit, cut: 'anatomy'|'chunk'|'none', wounds }`: human, flesh (organic chunk
  creatures), chitin, stone, wood, spirit, inert. `TYPE_BODY`: rival human; bomber chitin; golem guardian brute archer
  knight knight.shield shaman colossus serpent stone; wisp wolf drake spirit_knight spirit; dummy wood.
- `bodyOf(actor)` / `bodyKey(actor)`: `noGore(actor)` (actor.noGore, def.noGore, team 'neutral') -> inert; else
  `def.body` ?? `TYPE_BODY[type]` ?? (avatar ? human : stone). New creatures / forms declare `static def = { body:
  'flesh' }` (beasts) or `'spirit'` (elementals), or call `game.gore.registerBodyClass(typeId, key | row)`.
- `gore.hitFx(target, point, dir, k)`: bleeding bodies -> `bleedAt` (standard / max) or the light 'bloodless' burst
  (magic / off); other bodies -> their own `def.hitBurst` as before. `Actor` routes every hit / limb / death burst
  through it (`Actor._hitFx`); the bomber's sac burst plays it once (ichor).
- Piece materials `flesh` (PATTERN.MEAT 28: muscle bundles, fascia, fat marbling on cut faces; mottled hide outside) and
  `organ` (PATTERN.ORGAN 29) in `src/destruct/materials.js` for organic chunk creatures (`rig.add({ piece: 'flesh' })`).

### 16.5 True cross-sections, organ spill, real-bone stumps (gore G4: `src/sever/Sever.js`, `assemble.js`, `FleshPieces.js`, `src/char/avatar/bake.js`)
```
avatar.bake({ anatomy: 'A' | 'B' })   (Avatar.bake(opts) -> bakeAvatar(av, opts)); default / null = today's BakedMesh
  + one group [anatomy, materialIndex = materials.length - 1] with anatomyMaterial() (userData.capRole 'inner'),
  + elementOf Uint16Array (element id per vertex, 0 for the skin), anat (record), anatIndex, skinVerts.
  Rigid posing (one bone per element, same bone matrices as the skin); elements beyond an existing stump plane of
  their chain are left out.
anatomyOf(asset, 'A'|'B') -> record (+ tags Uint8Array element -> tissue, detail) | null; cached on asset._anat;
  anatomyBuilt(asset, detail). Sever prebuilds the presets that are loaded (one per 0.25 s) while gore.cfg.anat.
assemble(res, ctx) (src/sever/assemble.js, pure): body + inner components of a slice -> { bodies, organs, stats }
  piece meshes carry groups (for the next slice: ..., [bodyCap, cap], [cavities, cap + 1 ('none')], [inner caps +
  inner surfaces, anatIndex ('inner')]) and renderGroups (drawn: body groups + [bodyCap + cavities + inner caps, cap]).
  Inner caps: cap normal length 2 + 2 * (1 + tissue); cavity (caps left by a spilled organ) = 32 (tag 15).
sever.lastCut { ms, pieces, detail, inner, bones, organs, spilled, cavities, innerCapTris, tissues[16] (inner caps per
  tissue id), bodyCapTris, prof [slice, assemble, spawn ms] }   (also in sever.stats().lastCut)
sever.stats() += { organs, anatVerts, spillQueue }; flesh.organCount(), flesh.anatVerts
piece: anat (record | null), anatIndex, cavIndex, organ (spilled organ), anatVerts
buildStump(asset, chain, plane, origin, part, { seared, stub })  avatar.sever(part, plane, { seared, stub })
  stump mesh userData { bones, sections }: true sections of the chain's anatomy (bones with marrow, airway, vessels,
  skull ring + brain) instead of the painted bone; stub (m, ragged losses) extrudes the bones as broken stubs.
ANAT_GLSL / anatomyMaterial() (src/char/avatar/materials.js, program 'flesh-anat-v1'); cap material 'flesh-cap-v3'.
```
- Levels: anatomy only at `standard` / `max` (`gore.cfg.anat`, detail `gore.caps.anatLod0/1` by LOD); `magic` / `off`
  never bake, slice or draw anatomy (the old paths run unchanged). Seared (magic / off) stumps keep the painted cap.
- Bones, cartilage and vessels stay inside the flesh piece that contains them (CPU-side only, never drawn); soft organs
  that the plane cut spill as their own pieces: <= `gore.caps.spillMax` per cut (standard 2, max 6, also uncut organs
  within 9 cm at max), <= `caps.organMax` alive, spawned <= 2 per frame (queue); organ pieces collide with the ground
  and buildings only; they are drawn in one extra BatchedMesh (+1 draw call only while one exists).
- Pool: anatomy vertices held by live pieces <= 6k / 12k / 24k (low / quest / high); above it new cuts bake without
  anatomy (painted cross-section fallback). `gore.caps.fleshMax` -> `flesh.maxLive`.
- Recuts (`sever.cutAt`, also the finger-traced cut of trace.js) slice the stored anatomy again: true sections on every
  later cut; a spilled organ is re-cut into organ halves.

### 16.6 Strikes and wounds (gore G6: `src/gore/strike.js`, `src/gore/wounds.js`, avatar shader)
- `gore.contact(target, a, b, out) -> part | -1`: contact point of a blade segment a..b (world) written to `out` (the
  touched part's capsule surface on a loaded human avatar, else the aim point). Call it BEFORE damaging: that hit's
  `'damage'` event then adds no automatic wound.
- `gore.strike(target, opts) -> { cut, lethal, parts, wound, point }` (reused object). opts: `kind 'slash'|'stab'|'blunt'`,
  `a, b` (blade now), `pa, pb`, `dir` (unit travel), `speed` (m/s), `axis` (blade, base -> tip), `flat` (blade flat normal or
  null), `edge` (0..1 when no flat), `sharp`, `damage` (applied amount), `owner`, `authority`, `model` (held mesh, blood),
  optional `point`/`part` (from contact), `assist` (desktop / AI: no speed threshold), `thrust`, `practice`, `force`
  (skip the hp thresholds), `noCut` (wound only), `dmgType` (wound by type when kind is null), `length`, `side`.
  Outcome (`TUNE.strike`: cutSpeed 2.4 m/s, edgeMin 0.55; pure `strikeOutcome(s, T)`): slash with sharp >= 0.5, speed and
  edge ok, authority -> lethal: death cut on the blade plane (`target.onCut`); limb crossed (`sever.limbsCrossed`) and
  (force | practice | damage >= 22 % maxHp | hp <= 50 % maxHp) -> limb off (`target.onCut`, replicated as before);
  otherwise a slash wound; the flat leading (edge < 0.55) -> bruise; a blade moving along its own axis = a thrust ->
  stab wound + 3 s bleed on the part's bone, never severs; blunt -> bruise (+ blood on heavy / head hits). Cuts are
  gameplay (every level); wounds / blood follow the level. Inert bodies (noGore, neutral): nothing. Limbs come off
  living human avatars only; chunk creatures get lethal blade-plane cuts. `gore.modules.strike.last` = { outcome,
  part, edge, speed, normal, point } of the latest strike (tests, 試し斬り).
- Arsenal: `melee()` (and `paired()`) call `gore.contact` + `gore.strike` for every body hit (`src/arsenal/lib/weapons.js`
  `goreStrike`); the def exposes `def.meleeGore = { wound, sharp, dmgType, reach, base, thrust }` (read-only). Weapon
  def options `wound` / `sharp` (melee) default from dmgType (cut -> slash / 1, impact / blast -> blunt / 0).
  `kit.meleeBlade` without `opts.cut` strikes with `noCut` (wounds); with `opts.cut` it severs through `onCut` as before.
  `kit.meleeReplay` (remote melee hits on third peers) plays `gore.hitFx` of the body at the contact point.
- `gore.wound(target, kind, worldPoint, worldDir, size = 1) -> bool`: kinds 'slash' | 'stab' | 'burn' | 'bruise' | 'smear'
  on a living human avatar (target with `.avatar` or an Avatar). Up to `gore.caps.wounds` (6; 4 on 'low') slots per
  avatar; full -> the lowest priority (bruise < smear < burn < slash < stab), then the oldest, is replaced; a weaker
  wound never replaces a stronger one. Repeated burn / bruise / smear on the same spot grows the existing wound.
  `gore.smear(target, part, amount)`; automatic wounds from `'damage'` events: fire / shock -> burn, impact / blast /
  fall -> bruise, cut -> slash (<= 1 per target per 0.25 s). Levels off / magic: no wounds (cleared when lowered).
- Avatar (`src/char/avatar/Avatar.js`): `closestPart(a, b, out) -> { part, point, normal, dist }` (segment vs the 17
  posed part capsules; point query = nearest surface), `worldToBind(part, p, out)`, `dirToBind(part, d, out)`,
  `bindToWorld(part, p, out)`, `clearWounds()` (also on `respawn()`).
- Shader (`src/char/avatar/materials.js`): `avatarUniforms()` adds `uWoundN` (int) and `uWoundA/B/C/D[6]` (vec4; layout
  in the file header: centre + radius, axis + kind/part mask, age / strength / half length / seed, surface normal), all
  in bind space (fixed to the bones: no drift through animation, no per-frame cost when `uWoundN = 0`). Skin, face,
  cloth (cloth: dark wet stain, burns scorch) and LOD materials; hair excluded. No draw call, no texture.
  First-person arms share the patch (no wound source for the player's own arms yet).
- Weapon blood: `gore.bloodyWeapon(model, amount)` swaps the held mesh to a per-model copy of the arsenal material
  (`modelMaterialBloody(src)` in `src/arsenal/lib/models.js`, program key `arsenal-model-v2-blood`, level in
  `material.userData.blood.value`); `gore.modules.wounds.bloodOf(model)`. 血振り: in VR a sharp wrist turn (>= 14 rad/s)
  that stops within 0.25 s (not within 0.4 s of the bloody hit) flings 80 % off with a few drops; desktop: automatic
  1.2 s after the last bloody hit. Clean -> the shared material again.

### 16.7 Corpses, practice body, cut report, limb loss (gore G7: `src/gore/report.js`, `src/sever/Sever.js`, `Rival.js`)
- **Corpses** (D13): a human that dies WITHOUT a body cut plays its fall (`avatar.die()`); during the fall it is listed in
  `sever.dying` (`sever.noteDying(actor, avatar)`, entries expire after 2.5 s) and any `sever.cutAt` that reaches it
  (every world cut: `worldFX.cut` -> rift, `kit.cutWorld` blades, traced cut) slices it at once as a lethal body cut.
  At 1.2 s `sever.makeCorpse(actor, avatar, { seared, owner }) -> piece | null` bakes the pose once (with anatomy) and
  spawns ONE flesh piece: `piece.corpse = true`, `piece.source = actor`, `piece.life` 25 s ('standard') / 40 s ('max'),
  fire deaths `seared` (charred caps); the avatar is hidden. Not at 'off' / 'magic', under PerfGuard >= 2
  (`caps.corpseDissolve`), for LOD2 avatars or beyond 25 m from the camera (they dissolve as before). Cap
  `gore.caps.corpses` (low 2, quest 3, high 5; oldest dissolves). `FleshPieces` cap: oldest NON-corpse pieces go first,
  pinned remains last. Callers: `Rival._shatter / updateDead`, `RemotePlayer.kill / update`. `sever.corpseCount()`,
  `sever.stats().corpses / corpsesMade / dying`, `gore.stats().corpses`.
- Melee blades cut flesh pieces and corpses: the melee ray (`kit.Q.pieces`) now accepts colliders whose owner has
  `kind === 'flesh'` (`weapons.js meleeHitPieces`, `kit.meleeBlade` with `opts.cut`); the cut goes through the normal
  replicated world cut (`kit.cutWorld` -> `worldFX.cut` -> `sever.cutAt`). No impulse / stick on flesh.
- **Flesh piece fields** (new): `source` (actor), `corpse`, `life` (s, 0 = `FLESH.life`), `fixed` / `pinned` (FIXED Rapier
  body), `flesh.setSeared(piece, v)`. Spawn options `source`, `fixed`.
- **Practice body** (稽古体, sandbox D23): `actor.practice = true` (set by `tameshigiri._respawnBody`). `gore.strike`: a
  good blade pass whose contact is head / neck / torso kills it by the cut (`target.die(owner, 'cut')`, then the death
  cut on the blade plane), limbs still come off on limb contact, no hp thresholds. The death cut uses
  `cutBaked(..., { pin })`: every component that stands on the ground (lowest, plus any whose bottom is within 5 cm;
  each >= 8 % of the cut's volume) is spawned FIXED (`piece.pinned`), and every recut of a pinned piece pins its
  standing part again, so the remainder can be cut again and again from the top down.
- `sever.clear(filter)`: no filter = everything (as before); `{ source: actor }` removes only that actor's pieces /
  corpse / organs / queued spills / dying entry; `{ corpses: true }` only corpses; `dissolve: true` = ember dissolve
  instead of instant removal. The sandbox respawn of the practice body clears the old body's remains this way.
- **Cut report** `'gore:cut'` (one reused object, read synchronously; `gore.modules.report.last`): emitted once per
  body cut (`kind 'body'`), severed limb (`'limb'`), recut of a piece (`'recut'`) and cut of a corpse (`'corpse'`):
  `{ target, owner, kind, label, parts (Uint8Array 17, ids first nParts), nParts, bones (Uint16Array 16: anatomy
  element ids, largest first), nBones, organs (Uint16Array 8), nOrgans, pieces, spilled, tilt (deg from horizontal),
  edge, speed (from the `gore.strike` of this frame on this target, else -1), through, ms, level, anat, t, count }`.
  `label` = `classifyCut(nBody, entryHigh, parts, { n, stab, lowStart })`: 'kesa' | 'gyaku_kesa' | 'yoko' | 'kiriage' |
  'karatake' | 'kubi' | 'kote' | 'ude' | 'ashi' | 'tsuki' | 'other' (ids shared with the sandbox judge). Readout line
  `gore.modules.report.line(report)` -> 「胴斬り — 胸椎・肋骨4本・心臓ほかを両断」 (strings `S.cut*`, `S.cutReadout`,
  `GORE_BONE_NAMES`, `GORE_ORGAN_NAMES` in `src/ui/strings.js`). Pure helpers (`report.js`, Node-tested in
  `tests/unit/gore-report.test.mjs`): `classifyCut`, `partsCrossed`, `elementKey`, `fillElements`, `elementNames`,
  `readout`, `tiltOf`. The 試し斬り readout of the practice body uses the line (bones / organs named) for limb, body and
  recut events. `gore.modules.strike.last` also carries `dir`, `t`, `target`.
- **Limb-loss behaviour** (rivals; gameplay, every gore level): one arm lost -> cast interval x1.4; both arms lost -> no
  attacks, it backs away and bleeds out (6 % maxHp / s: dead within 17 s); a leg lost -> speed x0.45 (as before); both
  leg chains lost -> it falls dead (corpse). Player limb loss is unchanged (4 s hand disable, the player never loses legs).

### 16.8 Flesh creature kit (gore G9: `src/gore/fleshkit.js`, module `gore.modules.fleshkit`)
- **Which actors**: chunk-rig actors (no human avatar) whose body class is `'flesh'` — `def.body: 'flesh'` or
  `gore.registerBodyClass(type, 'flesh')` before spawn. `isFlesh(actor)`. No built-in type is flesh today: the kit only
  acts on types that opt in; stone / spirit / armour bodies are untouched.
- **At spawn** (`Actor.init` after `build()` -> `fleshKit(actor)` -> `applyFleshKit(actor)`): layer-0 chunks get
  `piece: 'flesh'`; every arm / leg / tail chain gets hidden bone cores (`chunk.core = true`, `coreLimb`, `coreDepth`
  = index of the chain bone the core ends at minus one, `piece: 'bone'`, ivory tint, one shared chunk key
  `gore.boneCore`). Cores are part of the existing rig batch: 0 extra draw calls. Bones with a zero rest offset (IK leg
  bones) get no core, so legs only have a root core.
- **Limb cut** (`Actor._severLimbs` -> `onStump(actor, limb, k)` -> `revealStump`): shows the deepest surviving core of
  that limb with `coreDepth <= k-1` (bone stub of the stump, sticks out `KIT.past` = 6 cm) and bleeds when blood is on.
  Cores never decide the cut depth (skipped in the depth search).
- **Death** (`Actor._shatter` -> `onDeath(actor, plane)`): a cut / blast / planar death spills 2-4 organs (4 at max) and
  2 rib / long bones as `Pieces.spawnConvex` pieces (`material` 'organ' / 'bone'), capped by `goreCaps().organMax`
  (live list, oldest removed). `spawnViscera(game, center, n, opts)` is exported for other users.
- **Levels**: everything is gated on `gore.cfg.anat` (standard / max). magic / off: no stub, no viscera (cores stay
  hidden). `clear('all' | 'pieces')` removes live viscera. Stats: `viscera`, `fleshKit {kits, stumps, viscera}`.
- Test: `GORE_ONLY=flesh node tests/gore.cjs`.

## 17. World layouts (maps) and world reset (`src/world/layouts/`, `src/world/WorldGen.js`) — sandbox SB1 / SB8
- **Layouts** = maps of the classic 128 m window. Registry `src/world/layouts/index.js`: `registerLayout(def)` (`def = { id
  ([a-z0-9_:.-]{1,24}, mods '<modId>:<name>'), name, glyph, genMap(seed, N, half) -> { N, half, H, S, G, T }, populate(gen,
  map) (fills gen.instances / anchors), points(gen, P) -> LayoutPoints, info: { buildings, water, floorY, maxDig } }`),
  `getLayout(id)`, `layoutIds()` (village first), `unregisterLayout(id)`. Built-in: `'village'` (はじまりの村, registered by
  WorldGen.js, output unchanged) and `'arena'` (闘技場, `layouts/arena.js`: sand floor y 6.00 r <= 24, terraced earth
  bank to a 9.6 m crest, destructible podium wall (20 `arena_wall` arcs) with 4 `arena_gate`s, 12 `banner_pole`s,
  8 braziers, the dojo deck `dojo_deck` at (-17, 0); no buildings; about 570 static pieces / 50 hulls; `arenaRows('full' |
  'poi')` is shared with the open world's `PREFABS.arena`).
- **WorldGen**: `layout` (selected id), `builtLayout`, `layoutDef`, `layoutInfo`, `layoutPoints { player, duel[2],
  pveEnemy[], online[], gates[], center, floorR, dojo | null, title }` (Vector3 with `.yaw`, yaw 0 looks toward -Z);
  `setLayout(id) -> changed` (unknown -> village; non-village only in the classic profile), `hasLayout(id)`,
  `switchLayout(id)` (rebuild now, clear actors / projectiles, respawn the player), `build(seed)` (async wrapper of the
  synchronous `_build(seed)`). `spawnPoints / arenaCenter / titleView` describe the built layout.
- **Mode maps**: `modes.start(id, { map })`; `modes.mapFor(mode)`: title / online / net -> village; else `opts.map`, URL
  `?map=` (debug, any offline mode), `settings.sandboxMap` (sandbox, the last map used), class `static map`; allowed =
  class `static maps` | `MODE_MAPS[id]` (`sandbox: '*'`) | village. A different map is built in `_prepare` behind the veil.
  Debug: `window.__game.worldgen.setLayout(id)`, `.layout`, `.reset(opts)`.
- **Reset**: `worldgen.resetWorld({ terrain = true, structures = true, debris = true, spawned = false, actors = false,
  center = null, r = 16, user = false }) -> { ms, cells, structures, pieces, actors }`: terrain = heights / grass / soil /
  wet / scorch / frozen (+ `terrain.editDepth` when present; regional: disc r + 3); structures = rebuild the layout's
  stored instances (regional: anchor within r) and drop their old pieces; debris = loose pieces (regional: r + 2);
  spawned = also spawnBlueprint extras + `game.sandbox` objects / pick-ups (`sandbox.ownsStructure(id)` decides what was
  placed); actors = `sandbox.clear('actors', true)` else `actors.clear()`; user = a player-requested reset: a scored
  mode's run becomes assisted. Held pieces and combatant bodies are kept; static pieces whose ground changed are released
  by the Pieces terrain listener; loose pieces / actors / the player under the restored ground are lifted; the player is
  moved out of a rebuilt piece (8 directions, up to 12 m). Shortcuts: `resetTerrain(center, r)`, `resetStructures(center,
  r)`, `reset()` (= everything incl. spawned, returns ms), `rebuildNear(pos, r)` (= regional incl. spawned, returns the
  rebuilt count). Event `'world:reset' { worldgen, opts, result }`.
- **Records**: `Mode.scored` (pve, duel, ch_*; class `static scored` overrides), `Mode.assisted`: while assisted,
  `modes.setRecord` writes nothing (returns false), `mode.note` drops 'challenge' / 'challengeGold' / 'waveClear', and
  `mode.showPanel` puts 「記録なし（リセット使用）」 first.
- Strings (`src/ui/strings.js`): `MAP_NAMES`, `MAP_NOTES`, `RESET_TEXT` (the 「リセット」 screen wording). Setting:
  `sandboxMap` ('village').

## 18. Sandbox system (`src/sandbox/`) — spawn registry, placed-thing bookkeeping, placer (SB2 / SB3)
`game.sandbox` (Sandbox.js, in SYSTEMS after `modes`; `update(dt)` runs right after `ui.update` so the placer consumes
the placing hand's trigger before gameplay). Also `window.__game.sandbox`.
- `sandbox.registry` (registry.js, pure): `register(entry)` (throws on invalid / duplicate unless `override`), `tryRegister`,
  `unregister(id)`, `unregisterNamespace(ns)`, `get(id)`, `list(cat, sub?)` (cached per `version`), `visible(cat, sub, game)`,
  `categories()` -> `[{id, name, glyph, order, subs:[{id, name, order}]}]`, `registerCategory({id, name, glyph, order, ns})`
  (<= 8), `registerSub(cat, {id, name, order, ns})` (<= 16), `cleanOpts(entry, opts)` -> SpawnOpts, `version`, `errors`.
  SpawnEntry shape: header of registry.js (id `'<ns>:<name>'`, cat, sub, name, glyph, desc, footprint, cost, place, params,
  uses, spawn(ctx, pos, yaw, opts), remove?, available?, source). Core categories: enemy / fighter / object / weapon /
  target / preset (names in `S.sbx`).
- Automatic mirrors (`sandbox.sync()`, idempotent): every actor type -> `core:actor.<type>` (namespaced types
  `mod:x` -> `mod:actor.x`; optional `def.sandbox = {sub, glyph, desc, hidden}`), every blueprint -> `core:bp.<id>`, every
  non-hidden arsenal def -> `core:arm.<id>` (sub = weapon category, unknown weapon categories get their own sub-tab, or
  item / tool / spell), every rival profile -> `core:rival.<id>`.
- Placing: `arm(entryId, opts) -> bool` (ghost + pointing; opts = SpawnOpts + `side`), `disarm()`, `armRemove(side)`,
  `armed`, `placer.setOpts(opts)`; `placeAt(entryId, pos, yaw, opts) -> batchId | 0` (opts.quiet, opts.now = spawn all units
  now, opts.mask = bit per formation unit); formations `cluster | line | ring` (formation.js, pure).
  SpawnOpts `{count 1..12, team 'enemy'|'player'|'red'|'blue', ai, hp 0.25..5, level 1..10, elite, scale, formation, respawn, par}`.
- Bookkeeping: `things` (`{batch, entry, kind: 'actor'|'structure'|'pieces'|'pickup'|'other', ref, pos, yaw, opts}`),
  `batches`, `undo() -> bool`, `removeBatch(id) -> n`, `removePointed(origin, dir) -> 'actor'|'batch'|'structure'|'piece'|null`,
  `clear('enemies'|'allies'|'actors'|'objects'|'debris'|'pickups'|'all', quiet) -> n`, `counts()`, `thingOf(ref)`,
  `ownsStructure(structureId) -> bool` (a live sandbox batch owns it; worldgen.resetWorld keeps those unless `spawned`).
- Caps (`tune.js` SBX, `sandbox.tier` 'quest' | 'desktop'): `canPlace(entry, n) -> {n, reason}` (reused object),
  `budget()`. Refusals toast 「これ以上は置けません（…）」.
- Battle (minimal): `battle` ('setup'|'countdown'|'live'), `startBattle(s)`, `freezeAll(on)`, `spectate(on)`, `toggleBattle()`,
  `holdUntilStart`; `openBook()` (screen `sbx_book` when registered, else the pause menu's sandbox tools).
- Enable: `enable(on)` (SandboxMode.enter / exit), `enabled` is false while a network session is active.
- Events: `'sandbox:placed' {batch, entry, n}`, `'sandbox:removed' {batch, n}`, `'sandbox:enabled' {on}`.
- Engine additions: `actors.remove(a)` (instant, no effects / kill event, props of `a` go too, sets `a.removed`),
  `actors.budget()` / `actors.maxActors`; `actor.aiPaused` (no think / act / steering; physics, damage, cuts still apply;
  hook `onAiPaused(on)`, Rival -> `setPassive`); `pieces.removeStructure(structure | id) -> n`, `pieces.clearDebris() -> n`,
  getters `pieces.staticFree`, `pieces.hullFree`, `pieces.dynamicFree`.
- Desktop shortcuts while enabled: K book, Z undo, X remove pointed, L 開戦 / AI停止, C cancel, R / Shift+R rotate, wheel = count
  (UI skips its wheel quick-equip while `placer.capturesWheel`). VR: turn-hand stick click = book; grip of the placing hand cancels.

## 19. Weapon archetypes (`src/arsenal/lib/grips.js` + `melee()` hooks in `weapons.js`) — 100-weapon plan WA
Shared by the weapon batches (details and examples: `docs/ARSENAL-IMPL.md` §9). All from `src/arsenal/lib/index.js`.
- **def fields** (local to the def, not in arsenal.json): `arch` (stamped by the factories: `melee()` -> `'melee'` |
  `'grip2'` | `'stick'`, `paired()` -> `'paired'`, `bow` `'bow'`, `gun` `'gun'` (wands built on gun() too),
  `thrown` `'throw'`, `shield` `'shield'`; the sandbox fighter AI keys its scripts on it), `ai {range, weight, hold,
  when, arcs}` (content), `flat [x,y,z]` (blade flat normal in grip space, default [1,0,0]).
- **melee() options**: `sharp` 0..1, `wound` 'slash'|'stab'|'blunt' (gore.strike metadata; defaults from dmgType),
  `edge {flat, min .55, clean .85, wedgeMul, cleanMul, cleanRadius, cleanPushApart .15, lag .08, maxDeg 30,
  onQuality(ctx,q,info)}`, `grip2 {shaft [z0,z1], tol .08, lever [.8,1.4], spacing, capWithout .6, droop .26, lag .06,
  blend .7}`, `stick {on 'thrust'|'wedge'|'both', hold true, time .4, maxTime 2.5, pull 1.8, tear .35, dragSpeed 3,
  pieces, bodies, ground, onStick, onStuck, onRelease}`, `kMul(ctx, info, k)`.
- **swing info** (shared, reused; onHit / onPiece / onSwing / onQuality): `k speed dir vel thrust upswing point piece
  target q edge steady flat (Vector3|null) wedge clean axis sharp wound a b pa pb side def lever` — a/b = blade
  base/tip now, pa/pb = one frame earlier (gore.strike sweep).
- **events** (payload = `kit.BLADE_CUT`, ONE reused object, vectors as `[x,y,z]` arrays):
  `'blade:cut'` `{kind 'piece'|'body', side, owner, def, local, authority, speed, k, q, edge, steady, clean, wedge,
  thrust, sharp, wound, hasFlat, dir, axis, point, normal, flat, piece, target, time}` — melee() piece cut (emitted
  before the replicated cut, i.e. before `piece:cut`), melee() edged body hit, `kit.meleeBlade` piece / body cut
  (q 1). `'blade:wedge'` (same payload): a bad-edge swing (q < edge.min) met a piece without cutting.
- **pieces**: `piece.cutRadius` / `piece.cutLock` (optional) override a melee cut's radius / lockout (practice targets).
- **pose override**: `ctx.state.pose = {on, p, q}` (grip-local) is applied by `gripPose` / `heldPose`;
  `gripPose(ctx, pos, quat, flags)` with `POSE_RAW` (ignore it) / `POSE_NOHOLD` (stop before the def's hold frame).
- **stick state** `ctx.state.stuck = {kind 'piece'|'body'|'ground', piece, target, point, entry, axis, depth, t, max,
  twist, twistRate, pullV, thrust}`; `stickRelease(ctx, reason)`.
- **paired**: `paired(o)` (catalogue twoHanded) -> both hands swing, `offhandModel: true`, `pairSub(ctx)` proxy ctx of
  the other hand (`ctx.paired === 'other'`), `pairedMirror(ctx)`, `pairedAlternate(ctx)`; desktop LMB / RMB.
- **Actor weapon timers** (`src/actors/Actor.js`, every actor): `disarm(side, s)` `isDisarmed(side)` (Rival: the hand
  goes limp), `pin(point, by, s = .3, dragSpeed = 0)` `unpin(by?)` `pinned` (AI thinks, movement = pull toward the pin
  point + start offset), `bind(part, s)` `isBound(part?)`, `knockdown(s)` `knocked` (no AI; Rival hands idle).
- **assists** (W8): desktop and AI hands get edge q 0.9 (`EDGE_ASSIST`), grip2 = mid-shaft grip without droop.
- **strings**: `WEAPON_TEXT` in `src/ui/strings.js` (一刀 / 食い込んだ / 武器を落とした / ... / AI未対応).

## 20. Spell helper layer (`src/arsenal/lib/`: stroke charge query rhythm status timefx zones tether spellrt) — spells S1/S2
All exported from `src/arsenal/lib/index.js`. World-changing helpers are called inside `execute` (every peer); they apply
the authority rules themselves (puppet actors skipped, each peer moves only its own player, remote players get statuses
as information only). One runtime ticker (`spellrt.js`, an entity in `spells.effects`, after player.update and before
actors / projectiles) updates statuses, time scales, zones and tethers; it does nothing while nothing is active and ends
everything on `mode:start` / `mode:end`, `worldFX.clear`, `spells.clear`, per target on `kill` / `player:respawn`.
```
H3 status   applyStatus(ctxOrGame, c, kind, seconds, amount?, owner?) -> seconds applied (0 = refused)
            kinds slow(amount .5, max .9) root daze blind veil mark(+amount dmg taken, .1) magnet charged
                  withered(amount of dealt dmg refunded, .3) muddy float(amount 1) stasis
            hasStatus statusLeft statusAmount statusOwner clearStatus(c, kind?) capStatus PVP_CAP statusCount
            storage: c.status[kind] = seconds left, c.statusK[kind] = amount, c.statusBy[kind] = owner
            caps: players root 1.2 s, daze .6 s, stasis 1.2 s, slow amount <= .5; all <= 12 s; actors with finite
                  def.stunMax: root / daze / stasis <= min(1, stunMax) (def.stasisMax) + def.stunImmune s immunity
            effects: actor slow = time scale x (1 - amount); root = no steering; daze = stagger + actor.interrupt();
                  blind = targets within 3 m only; veil = hostile actors target it within 4 m only (Actor.findTarget,
                  allyAI.allyTarget); float = rises 1.5 m/s to 2.5 m; players: motion speed / jump / gravity,
                  blind vignette .8, stasis + daze block casting (SpellCaster)
            events 'status:apply' {target, kind, seconds, amount, owner}  'status:end' {target, kind, reason}
H7 time     setTimeScale(game, obj, k, seconds, owner?, key?) -> handle{end()}   obj: actor | projectile | dynamic piece
            freeze(game, obj, seconds, {owner, cap, accumulate=true, key}) actors store damage + impulses (actor._stasis)
                  and take them as ONE hit when the freeze ends (event 'time:release' {target, damage, hits});
                  players -> status stasis; projectiles stop; pieces kinematic (pieces.setTimeFreeze)
            stored(actor) unfreeze(game, obj) setCooldownRate(game, owner, k, seconds, key?) timeScaleOf touchTime timeCount
            pieceHistory(game) = pieces.history (src/destruct/PieceHistory.js): sample(piece, ago, outPos, outQuat)
                  has span forEachNear(pos, r, cb) count clear; 10 Hz, 60 samples, 96 pieces, first sample = static pose
H2 zones    zone(ctx, {key, cap=4, life=8, pos, radius=3, height=3, shape, tags, tick=.1, who, move, onEnter, onTick,
                  onFrame, onExit, onEnd, mesh 'dome'|'disc'|'column', color, opacity, data}) -> z; zonesAt(game, pos,
                  tag?) forEachZone zoneCount endZones inZone; 8 live zones max, 8 pooled meshes (1 draw each, none idle)
H4 tether   tether(ctx, {a, b, mode 'pair'|'leash'|'rope', length, pull=4, life=4, tick, onTick, onMeet, onEnd,
                  breakAt=18, cuttable, color, width, sag, wobble, key, cap=3}) -> t; tetherRef(thing) (JSON end for
                  cast extras, resolved to the nearest combatant / piece within 1.5 m) cutTethers(game, a, b, r)
                  tetherCount endTethers resolveEnd; 6 live tethers max; drawn on the ribbon batch (0 draws)
H1 stroke   traceGesture(o) hooks (StrokeBuilder sampling, live line, classify + project on release -> onStroke(ctx, res))
            classifyStroke(pts2, n, out?) -> {kind line|circle|triangle|square|zigzag|loop|null, score, closed, gap,
                  area, size, centroid, corners, poly, np}; projectStroke(ctx, res, 'plane'|'eye'|'ground', out, max,
                  range); encodePts / decodePts (cm ints, <= 24 numbers); convexParts(pts2, n, 6); polygonArea
                  simplifyPoly resample triangulate convexHull2D selfIntersects traceTip
H6 charge   twoHandCharge({mode 'stages'|'gap'|'lift'|'clap', ...callbacks}) hooks; pure chargeState / chargeStart /
                  chargeStep / chargeEvents / CHARGE_DEFAULTS
H5 query    forEachPiece(game, pos, r, cb, {material, dynamic, static, max, metal}) forEachProjectile(game, pos, r,
                  cb, {owner, hostileTo, parked}) metalOf MATERIAL_PITCH pitchOf pitchMatch matchMaterial
rhythm      beatClock(bpm, window) -> {start(t), phase(t), beat(t), offset(t), onBeat(t) 1|0|-1, tick(t)}
```
Engine hooks: `actor.timeScale` (Actors.update runs `update(dt x k)`, 0 = not updated), `actor._stasis`, `actor.interrupt()`,
`projectile.timeScale` (reset to 1 at spawn), `pieces.history`, `pieces.setTimeFreeze(p, on)` (`p.timeFrozen`; never
settles into rubble while frozen), `pieces.settle(p)` (dynamic -> static rubble now), `caster.cooldownRate`.
SpellCaster emits `'spell:cast'` with the payload (spellId, origin, dir, power, extra, owner, caster) for every cast.

## 21. Flexible weapons + imbue (`src/arsenal/lib/flexcore.js` `flex.js` `ropeMesh.js` `imbue.js`) — weapons WB / WF
All exported from `src/arsenal/lib/index.js` (`imbue` as a namespace). Full guide: header comments of each file.
- `flexcore.js` (pure, no three): `createFlex(o)`, `createFlexEnv()`, `flexStep(st, ax, ay, az, dt, env)` (fixed
  sub-steps, rope / rigid / bend constraints, LRA, ground + boxes + capsules, velocity clamp, never adds energy),
  `flexReset/flexPin/flexUnpin/flexKick/flexSetLength/flexTipSpeed/flexStretch/flexEnergy/flexPathLength`.
- `chain(o)` archetype (`def.arch = 'chain'`): whips (crack + tip hit), flails, chain wrap + pull, reel. Simulated on
  every peer from replicated hand poses; hits only where `ctx.authority !== false`. State `ctx.state.flex`
  { st, tip, tipSpeed, wrap {target, limb, point} | null, tension }. Hooks: onTipHit, onTipPiece, onTouch,
  crack.onCrack, wrap.onWrap / wrap.onPull, onUpdate, onExecute. Crack is a cast with `extra.crk = 1`.
  `flexModel(base, spec)` puts a `FlexView` (self-simulated rope, used for remote hands) into the held model.
- `ropeTether(o)` -> controller T: `T.hook(projOpts)`, `T.spawn(ctx, {proj} | {point, piece, target})` (inside execute),
  `T.update(ctx, dt)` (yank = pull light piece / combatant, zip the player to heavy or static ends),
  `T.list/count/cut/cutAll/zip/zipping`. Entities carry `spec.isTether`; at most 8 ropes in the world, all drawn by one
  `RopeBatch` (1 draw call). Named `ropeTether` because `tether` is the spell helper of section 20.
- `ropeTube(o)` / `RopeBatch` / `ropeMaterial()`: CPU-deformed tube meshes (styles braid / links / twist / plain).
- `imbue`: `ctx.state.imbue = { el, n, until, src }`. `imbue.set(ctx, el, n, {life, src, sync})`, `give`, `get`, `el`,
  `clear`, `spend`, `hit(ctx, target, point, dir, {k}) -> damage multiplier` (+ element riders: fire burn, frost freeze,
  storm chain, wind / void / water / earth shove or pull, nature root, rift / light / arcane bonus), `absorbNear(ctx, a,
  b, r, flatN)` (blade flat catches projectiles), `touchSpell(ctx, a, b)` (other hand's spell commits into the weapon),
  `wardAbsorb(ward, accept, onAbsorb)`, `fx`, `onExecute`. ELEMENTS: fire frost storm wind void light earth water
  nature arcane rift.
- `projectiles.absorb(p, by) -> info` (REUSED { el, def, power, damage, type, style, color, pos }): removes the
  projectile without exploding or damaging, emits `'projectile:absorb'` { p, by, el }. Wards with
  `ward.absorbs(p) -> bool` absorb instead of blocking; then `ward.onAbsorb(p, info, point)` is called.

## 22. Terrain destruction upgrade (`src/magic/craterDims.js`, `WorldFX` crater / ejecta / queue, `Terrain` limits) — sandbox SB9
```
craterDims(blastR, want, power=1, soilK=1, out) -> out {r, depth, rim}    pure (src/magic/craterDims.js)
  r = clamp(blastR * 0.75 * s, 0.5, 12), depth = clamp(max(want, 0.22 r) * s * soilK, 0.1, 3), s = clamp(cbrt(power), 0.7, 1.26)
soilFactor(soil, frozen, wet) / SOIL_K[soil]    SAND 1.25, DIRT 1.1, GRASS/PATH 1, SUBSOIL 1.05, RIVERBED 0.9, ROCK 0.6; frozen x0.7, wet x1.1
worldFX.explode(pos, {..., crater: depth, power=1})   crater size = craterDims(radius, crater, power, soil at pos); settings.terrainFx
  'lite' scales r / depth by 0.7. Direct worldFX.crater / terrain.crater callers are unchanged.
worldFX.crater(pos, r, depth, {scorch, rim=0.25, clods, ejecta=true, flood}) -> removed m^3 (0 when skipped or deferred)
  at most CRATER_FX.editsPerFrame (6) terrain edits per frame (game.time.frame); later ones wait in a FIFO ring of 32 that
  worldFX.update drains (a full ring applies at once: peers must end identical). Impulse / fire / dust are immediate.
worldFX.ejecta [{p, t}]   cosmetic clods / rocks (earth or stone hull pieces, p.ejecta = p.cosmetic = p.small = true, collision
  group COLLIDE.small = world only, no contact events, no damage, never rubble); <= 10 per blast (V x 0.9), 16 / s, 40 alive
  (oldest shrinks out), none while awake debris > 160/220 of quality.maxDynamicPieces or V < 0.4 m^3; removed after 18 s.
  Local only (Math.random), never on the wire. worldFX.clear() empties the queue and the ejecta.
worldFX.craterStats {applied, queued, ejecta, lastVolume, lastEjecta, maxQueue}   CRATER_FX (frozen tunables)
terrain.crater / raise / trench: heights stay in [base - terrain.digLimit(), base + terrain.maxRaise (6)] (and [H_MIN, H_MAX]);
  a vertex already outside never moves further out. digLimit() = terrain.maxDig ?? worldgen.layoutInfo.maxDig ?? DIG.maxDig (5).
  crater's rim rises at most to base + this blast's rim height (no cumulative walls). One slope pass per edit: neighbouring
  cells differ by <= DIG.slope (2.4 m per 1 m cell) - the edit's own vertices move back toward their pre-edit height only.
  crater / trench return the removed volume (m^3, sum of lowered heights x cell area).
terrain.editDepth Uint8Array   dm dug below base (0..255); strata: dug >= 0.8 m -> SOIL.SUBSOIL (6, red clay; keeps its colour on
  steep walls), >= 2 m -> SOIL.ROCK; SAND / shallow cells keep the old rule. restore() clears it (heights = base exactly);
  WorldGen._restoreTerrain clears it regionally.
terrain.maxStep(x0, z0, x1, z1) -> max |step| between 4-neighbours (vertex rect; tests)   DIG (frozen tunables, Terrain.js)
Collider rebuild re-sleep: dynamic pieces asleep before a heightfield rebuild and outside the edited box + 2 m are put back to
  sleep in the next terrain.update() after a physics step (the new contact pairs wake them in that step); terrain.stats.resleep.
settings.terrainFx 'full' | 'lite' (DEFAULT_SETTINGS; no menu button yet).
```
Tests: `tests/unit/crater-dims.test.mjs`, `tests/unit/terrain-limits.test.mjs`, `tests/craters.cjs`.

## 23. Spawn book 召喚書 and the sandbox / reset screens (`src/sandbox/book.js`) — sandbox SB4 + SB8 UI
- Screens (merged into `SCREENS` by `registerScreens(extra)`, a new export of `src/ui/Menus.js`; mods / later packages may
  call it too): `sbx_book` (categories = tabs, subs = chips, cards 12 per page, options, 指して置く / 目の前に置く, battle row
  開戦 / AI停止 ・ 観戦 ・ 開戦まで待機 ・ 世界, footer ひとつ戻す / 指して消す / 消去… / もう一度), `sbx_clear`, `sbx_world` (the old
  world tab + 「場所」 = restart the sandbox on another layout), `sbx_reset`. The old id `sandbox` forwards (tab `world` ->
  `sbx_world`, otherwise `sbx_book`; tab `build` selects the 物 category). `sandbox.openBook()` opens `sbx_book`.
- Option memory (per session, not persisted): `game.sandbox.ui = { cat, sub:{cat}, page:{'cat|sub'}, sel:{cat}, opts:{cat: raw},
  last:{id, opts} }`; the shown values are always `registry.cleanOpts(entry, opts[cat])` (1:1 with SpawnOpts).
- Entry params (`entry.params`) are rendered generically: segment, int (stepper), toggle; `pick` shows its value only.
  `entry.arsenalId` adds 右手に装備 / 左手に装備 (`ui.equipFromArsenal`) and turns 指して置く into 台座を置く; an entry
  `core:rack.<sub>` (SB5) shows 「武器棚を置く」 under the cards of that sub.
- Cards: Panel / FlatUI card fields `noStars` (no rarity stars) and `stat` (text instead of the mana cost) — used for the
  alive count 「×3」.
- Pause menu: `pauseRows(ui)` adds 召喚書 (while `sandbox.enabled`) and リセット (every mode except title / online / net active).
- Reset screen: four actions on `worldgen.resetWorld({..., user: true})` (地形だけ `{terrain:true, structures:false, debris:false}`,
  建物だけ `{terrain:false}`, すべて `{}`, 自分のまわり `{center: player, r: 8|16|32}`) + toggles `spawned` / `actors`; every
  action asks はい / いいえ; scored modes show 「この挑戦は記録に残らなくなります」 (resetWorld marks the run assisted);
  すべて / 建物だけ run behind `modes.hud.fadeIn()` (XR veil). Exported helper `runReset(ui, kind, {r, spawned, actors})`.
- Main menu: `mainMapRow(ui)` = segment 「サンドボックスの場所」 (村 / 闘技場 / mod layouts, at most 4) writing
  `settings.sandboxMap` (read by `modes.mapFor`).
- Settings (DEFAULT_SETTINGS, tab サンドボックス of 設定): `sbxHold` 'auto' | 'on' | 'off' (applied to `sandbox.holdUntilStart`
  once per mode run when the book first opens; 'auto' = on in the arena), `terrainFx` 'full' | 'lite', `tameReadout`
  'board' | 'popup' | 'off', `tameRespawn` 1 | 3 | 0 (0 = manual).
- Strings: `S.sbx.*` (book / clear / world / reset / settings wording), `SPAWN_ENEMIES` gained 霊狼 / 飛竜 / 鎧霊 / 石守.
- Test: `tests/sandbox.cjs` parts `bookDesktop` / `bookXR` (`SBX_ONLY=book | book-desktop | book-xr`).

## 24. Sandbox things and fighters (`src/sandbox/content/`, `pickups.js`, `fighters.js`, `src/actors/rivalScripts.js`) — sandbox SB5 / SB6
- Toys (`content/toys.js`, entries `core:toy.<id>`, cat 物 / sub toy): blocks ball bigball ramp seesaw domino crates barrels
  pillar_ice pillar_crystal plate wall_brick; all built from pieces (static ones in a structure, loose bodies dynamic) and
  destroyable. A toy ref is `{ kind:'sbxGroup', st, dyn[], alive }` (removed through the entry).
- Explosives (`content/explosives.js`): `sandbox.explosives` — `ignite(piece)`, `disarm(piece)`, `detonated`, `list`; a
  charge piece goes off when it burns, drops under 60 % hp, is cut / hit hard, or is inside 0.9 × the radius of another
  explosion (at most 4 per frame, queued). Entries `core:exp.keg | core:exp.stone | core:exp.row`; caps `capsFor(tier).kegs`.
- Pick-ups (`pickups.js`): `sandbox.pickups` — `add(pedestal piece, arsenalId)`, `remove(pk)`, `clear()`, `grab(pk, side)`,
  `list`, `grabs`; all plates are one InstancedMesh (one draw). VR: grip within 0.35 m of a plate equips that hand (the grip
  is consumed); desktop: look at it within 3.5 m, V = right, Shift+V = left. Emits `'sandbox:pickup' { id, side, pk }`.
  `core:arm.<id>` entries place a pedestal; `core:rack.<sub>` places 5 pedestals of that sub.
- Fighters (`fighters.js`): `sandbox.fighters` — `registerKit(kit)` -> entry id (`core:kit.<id>`, cat fighter / sub kit),
  `kits()`, `resolve(kit)`, `spawnFighter(pos, yaw, kit, { team, hpScale })`, `weapons(cat, oneHanded)`, `supported(def)`,
  `unsupported()` -> [{ id, name, arch }], `alive`. Kit = { id, name, glyph, desc, right, left (arsenal id | { cat, n,
  twoHanded } | null), spells [ids], style 'rush'|'guard'|'skirmish'|'caster', skill 0..1, look (avatar preset id / index /
  'random'), colors }. 自由編成 `core:kit.custom` (params rc rn lc ln sp st), 「AI未対応」 `core:kit.unsupported` (info only).
  Quest: more than 2 fighters alive -> `avatars.maxLod0 = 2` (restored after).
- Rival loadout (`Rival.js`, additive): `actors.spawn('rival', pos, { loadout: { id, name, right, left, spells, style, skill,
  look, colors } })` -> `rival.kit`, `rival.kitArch { right, left }`; the held arsenal models are attached to the avatar hands.
- Generic archetype scripts (`rivalScripts.js`): `archOf(def)` (def.arch stamped by the arsenal factories; untagged wands
  -> 'wand' when the def has `ai: { hold, ground, range }` or a core hint), `aiSupport(def)` -> { ok, arch },
  `SUPPORTED_ARCHS` (melee grip2 stick paired gun wand throw shield); bow / chain / tether / items / tools are AI未対応.
  A new weapon gets fighter AI for free by being built with a tagged factory (or carrying `def.ai` for a custom wand).
- Test: `tests/sandbox.cjs` parts `things` / `things-xr` / `fighters` (`SBX_ONLY=...`; `SBX_KITS=a,b` limits the kit loop).

## 25. 試し斬り practice targets, cut judge and the 試し斬り challenge (`src/sandbox/judge.js` `targets.js` `tameshigiri.js`, `src/modes/challenges/Tameshigiri.js`) — sandbox SB10 / SB11
- Piece tags (set by `buildTarget`, copied onto both halves of every slice): `piece.tame` (the owning Target),
  `piece.tameAx` (body axis [x,y,z], arms [1,0,0], disc [0,0,1]), `piece.tameRole` ('rope' | 'disc' | null),
  `piece.cutRadius` (blade reach for this piece, default 0.3 m) and `piece.cutLock` (blade re-cut lockout, default 0.05 s).
  `kit.meleeBlade` and the arsenal melee read `cutRadius` / `cutLock` when present. `piece.tameHold` (time): until then
  `Pieces.slice` skips the piece and blade impulses do not knock it loose (the fresh halves of the same swing).
- Event `'piece:cut' { piece, tame, plane, a, b, owner }` — emitted by `Pieces` for every slice (or crumble: a/b null) of a
  piece with `piece.tame`; the payload object is shared and cleared after the emit (copy what you keep).
- `game.sandbox.tame` (Tameshigiri): `spawn(id, pos, yaw, { socket, respawn, batch })` -> Target | null (ids `tame.mat`
  `tame.mat3` `tame.matwide` `tame.bamboo` `tame.bamboo5` `tame.rope` `tame.log` `tame.ice` `tame.stone` `tame.figure`
  `shoot.board` `tame.body`), `remove(t)`, `clear()`, `respawnNow(t?)`, `targets`, `list()`, `log` (last 32 results),
  `streak` ({ streak, best, lastT, total, cuts }), `course` (`{ wanted: { name?, tilt? } }` | null), `respawnDelay`
  (null = setting | seconds | 0 manual), `autoDojo`, `dojoLayout()` -> { sockets, front, board, rack }, `setupDojo()`,
  `setSocket(i, id)`. Spawn-book entries `core:<id>` (cat target, sub tame / shoot). Target ref `kind: 'tameTarget'`.
- Events: `'tame:judged' { target, result }` (result: id t side blade tilt name label speed hasuji follow clean graze
  pieces multi multiName score rank angleScore wantedOk spell rope disc streak)
  `'tame:body' { target, actor, what: 'limb' | 'death', limb }` (practice body), `'tame:respawn' { target }`.
- Judge (`judge.js`, pure): `judgeCut(cut, ringSamples|null, course, out?)`, `classify`, `rankOf`, `multiName`,
  `newRing/ringWrite`, `newStreak/updateStreak/missStreak`, `NAMES`, `RANK_COLORS`. Score = 35 % 刃筋 + 25 % 速さ + 25 %
  角度 + 15 % 抜け (spells: 60 % angle + 40 % clean); a graze (< 4 % volume split) scores 0. Grazes of loose fragments
  are not judged; a fast blade passing within 0.3 m of a fresh target's core without cutting it breaks the streak.
- Settings (DEFAULT_SETTINGS): `tameReadout` 'board' | 'popup' | 'off', `tameRespawn` 1 | 3 | 0 (manual).
- Dojo: the arena's `layoutPoints.dojo` deck gets 6 sockets, a fixed readout board and a blade rack, built lazily when
  the player comes within 10 m in sandbox mode (offline only, like the rest of the sandbox).
- Challenge `ch_tameshigiri` (CHALLENGES id 'tameshigiri', map arena): 10 orders (`TAME_ORDERS`), score = sum of the
  order scores x (1 + 0.1 x final streak, max 2.0); medals `TAME_THRESHOLDS` [500, 900, 1300, 1650]; record key
  `challenge:tameshigiri:score`. Spell cuts score 0. `orderScore(order, cuts)` is pure. Mode state for tests:
  `mode.order`, `mode.phase` ('wait' | 'order' | 'gap' | 'done'), `mode.target`, `mode.orderScores`, `mode.finalScore`.
- Tests: `tests/unit/sandbox-judge.test.mjs`, `tests/tameshigiri.cjs [--only registry,cut,rift,trace,multi,respawn,dojo,
  judge,challenge] [--shots]`.

## 26. Sandbox battle control and presets 編成 (`src/sandbox/presets.js`, `content/presets.js`, `presetPane.js`, battle in `Sandbox.js`) — sandbox SB7
- Battle: `sandbox.battle` 'setup' | 'countdown' | 'live'. `startBattle(countdown = 3)`: banners 3-2-1 (game time; the
  menu pauses it), then every sandbox actor whose option `ai` is on gets `aiPaused = false`, banner 「はじめ！」,
  music intensity 0.6. `freezeAll(on)` (AI停止 / AI再開), `spectate(on)` (= `player.noTarget`; forced OFF on
  'mode:end' and `enable(false)`), `holdUntilStart` (placed actors stay frozen in 'setup'). While 'live', when a fight
  that had both 紅組 and 蒼組 sandbox actors loses one side: banner 「紅組の勝ち」 / 「蒼組の勝ち」 / 「相打ち」,
  `sandbox.lastWinner` 'red' | 'blue' | 'draw', battle back to 'setup'. Event `'sandbox:battle' { state: 'live' | 'over', winner? }`.
- Presets: `sandbox.presets` = `PresetStore` (user presets in `localStorage['mf.sbx.presets.v1'] = { v: 1, list }`,
  <= 12, <= 64 items, names <= 12 chars, default names 「編成1」…). Item `{ e, x, z, yaw, n, f, t, ai, hp, lv, el, par,
  tier? }`, positions relative to `sandbox.presetAnchor(out) -> yaw` (arena layout: floor centre, yaw 0; else the
  player's feet and facing snapped to 15 degrees; anchor forward = -Z). Items with `tier: 'desktop'` are skipped on
  the Quest tier (the toast says so).
- `sandbox.loadPreset(id | preset, { quiet, anchor, anchorYaw }) -> { placed, skipped, refused, scaled, name } | null`
  (clear('all'), units queued 4 per frame through `placeAt(..., { defer: true })`, battle 'setup', hold from the
  preset, 観戦 auto ON for presets with red / blue and no enemy / player actors); `savePreset(name?) -> preset | null`;
  `overwritePreset(id)`; `deletePreset(id)`; `capturePreset(name) -> Preset`. Event `'sandbox:preset' { id, result }`.
- Store API: `list() builtins() user() get(id) isBuiltin(id) save(name, p) overwrite(id, p) rename(id, name) delete(id)
  registerBuiltin(p) unregisterBuiltin(id) unregisterNamespace(ns) nextName() full version`. Built-ins (read-only, id
  '<ns>:preset.<name>'): knights_golems, wolfpack, twin_mages, giant, redblue (desktop 4 v 4, Quest 2 v 2), cutting,
  demolition. Pure helpers: `validate(obj, registry) capture(things, anchor, yaw) toWorld toLocal summary unitCount
  wantsSpectate`.
- Spawn book: presets are mirrored as cards of category 'preset' (sub 'builtin' / 'user', entry ids = preset id or
  'user:preset.u<n>', entry field `preset`); the right pane is `presetRows` (読み込む with confirmation, いまの配置を保存,
  上書き / 名前を変える (desktop) / 削除 for user presets).
- `placeAt` option `defer: true`: queue every unit (no unit spawned in the call).
- Tests: `tests/unit/sandbox-presets.test.mjs`, `SBX_ONLY=battle node tests/sandbox.cjs`.

## 27. Sandbox mod surface (`src/sandbox/modapi.js`) — sandbox SB15
- Loader-agnostic: the mod system calls `makeSandboxApi(game, modId)` (or `game.sandbox.modApi(modId)`, cached per
  mod) and `disableSandboxMod(game, modId)` (= `game.sandbox.disableMod(modId)`) when the mod is disabled. Mod id
  `[a-z][a-z0-9_]{2,11}` (mods.md D4). Every call validates, namespaces and never throws: a rejection logs
  `[mod <id>] <what> <id>: <field> ...` with console.error, is kept in `api.errors` and returns null.
- `api.registerActor(name, Class, { sandbox: { sub, glyph, desc, hidden } }) -> '<mod>_<name>'` (actors.registerType;
  the registry mirror lists it under 敵 as 'core:actor.<mod>_<name>').
- `api.registerEntry(entry)` (alias `registerSpawn`) `-> '<mod>:<name>'`: a SpawnEntry (section 18); `entry.id` may be
  the short name; `entry.jp` is accepted as the display name; `cat` / `sub` may name the mod's own category / sub by
  their short ids; `spawn` is wrapped (a throwing spawn places nothing and logs).
- `api.registerKit(kit) -> '<mod>:kit.<name>'` (section 24 kit shape), `api.registerTarget(def) -> '<mod>:tame.<name>'`
  (target def of `targets.js`: `{ name, glyph, desc, footprint, build(B, T), cutRadius?, cutLock? }`, listed under
  的 / 試し斬り), `api.registerPreset(preset) -> '<mod>:preset.<name>'` (section 26 JSON, read-only),
  `api.registerCategory({ id, name, glyph, order }) -> '<mod>:<id>'` (8 categories at most, the core uses 6),
  `api.registerSub(catId, { id, name, order }) -> '<mod>.<id>'`, `api.registerLayout(def) -> '<mod>:<name>'`
  (section 17 layout, <= 24 chars; shown in the 「場所」 rows), `api.ids()`.
- `disableSandboxMod` removes the live things placed from the mod's entries (and actors of its types), then the
  entries / categories / subs (registry namespace), kits (`fighters.unregisterKit(id)`, new), targets, presets,
  layouts and actor types registered through the api, and re-syncs the book. Returns counts.
- Tests: `SBX_ONLY=mods node tests/sandbox.cjs` (sample mod with an actor, a toy in its own category, a target, a kit,
  a preset and a layout; 9 invalid definitions; disable).

## 28. Mod core (`src/mods/manifest.js` `hash.js` `loader.js` `archetypes.js`) — mods MD1
Pure modules (no DOM / IndexedDB / three.js import; node test `tests/unit/mods.test.mjs`). Error / reason texts are
Japanese, in `MOD_ERRORS` of `src/ui/strings.js` (functions take the variable part).
- `manifest.js`: `MOD_API = 1`, `MOD_API_MIN = 1`, `LIMITS` (files 8, bytes 2 MB, mods 24, name 40, description 120),
  `validateManifest(obj) -> { ok, manifest, errors, warnings }` (manifest = `{ id, name, version, author, description,
  apiVersion, type 'data'|'script', main, script, data (object | file name), requires { id: major }, loadAfter [id],
  online 'gameplay'|'cosmetic', icon { glyph, color } }`; unknown keys ignored), `ensureCompatible(m, api) -> null | reason`,
  `isModId` (`/^[a-z][a-z0-9_]{2,11}$/`, reserved: core mod mods game magia test constructor prototype ...),
  `cleanText(v, max)` (control / bidi characters removed, code-point cap), `majorOf(v)`, `isFileName(n)`.
- `hash.js`: `canonicalJSON`, `modHash(manifest, files) -> 12 hex` (CRLF = LF), `netId(pkg) -> 'id@hash'` (fits
  protocol `MOD_RE`), `parseNetId`, `diffMods(host, mine) -> { hostOnly, mineOnly, differ }` (ids, sorted; for the
  'mods' reject screen).
- `loader.js`: `parsePackage({ files: { name: text } } | text) -> Package | { ok:false, errors }` with Package =
  `{ ok, form 'modjson'|'json'|'js', manifest, files, main, data, hash, netId, warnings }` (an inline `script` becomes
  `files['main.js']`; `.js` packages start with `/*@mf-mod { manifest } */`), `fromText(text)`, `fromFiles(FileList)`,
  `fromUrl(url, { fetch, timeoutMs = 10000 })` (siblings fetched relative to mod.json, `cache:'no-store'`; Package gets
  `source { type:'url', url }`), `orderMods(pkgs [{ manifest, order? }], { api }) -> { order: [id], blocked: { id: reason } }`
  (`requires` hard: missing / other major / blocked dependency / cycle -> blocked; `loadAfter` soft; ties by `order`
  then id), `parseJSON(text)` (reason names the line).
- `archetypes.js`: `normalizeData(data, modId) -> { data: { spells, weapons, items, spawns, presets, waves, texts }, errors }`
  (clamped params, ids `<mod>:<name>`, entry name `/^[a-z0-9_]{1,28}$/`, categories of `KIND_CATEGORIES`, caps `CAPS`),
  archetypes `ARCHETYPES.spell` bolt beam cone area chain / `.weapon` melee bow gun thrown shield / `.item` potion bomb
  scroll rune charm (param ranges in the table), model ops `MODEL_OPS` (object `{ op, ...named }` or `[op, ...args]`;
  `frame` / `gripFrame` take `children`; <= 64 ops, depth 4), `normalizeModel`, `runModel(builder, ops)`,
  `buildDefs(norm, modId, { lib, kit }) -> { defs, errors }` (complete arsenal defs with hooks + `model`, `def.mod`,
  `def.source = 'mod:<id>'`; > 6000 vertices -> 「モデルが大きすぎます」), `spawnEntry(spec, registry)` (SpawnEntry
  delegating to `core:actor.<type>` / `core:bp.<id>` / `<ns>:arm.<name>`; null when the target is not registered).
