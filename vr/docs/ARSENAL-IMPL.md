# ARSENAL-IMPL — how to implement arsenal entries

Briefing for content engineers. Specs: `docs/arsenal.json` / `docs/ARSENAL.md`. Engine API: `docs/CONTRACTS.md` §10
and the header of `src/magic/Spells.js`. Reference code: `src/arsenal/content/exemplar-*.js` (13 entries, one per
archetype). Helpers: `src/arsenal/lib/*.js` (each file's header documents it; one import: `../lib/index.js`).

## 1. Adding content
- Create `src/arsenal/content/<anything>.js` with `export default [def, def, ...]`. The loader
  (`src/arsenal/index.js`, `import.meta.glob`) picks it up — no registration code, no edits elsewhere.
- `def.id` must exist in the catalogue (`catalogue.js`, non-core). The catalogue **wins** for
  `id kind category name glyph color cost cooldown rarity description ult twoHanded`; to change one, put it in
  `def.override = { cooldown: 2 }` and say why in a comment. Everything else (hooks, `costMode`, `model`,
  `modelOffset`, `mirrorLeft`, `offhandModel`, `usesGrip`, `desktopPitch`) comes from your def.
- Unknown / duplicate / core ids and defs without hooks are skipped and listed in `game.arsenal.problems`
  (console warning). `game.arsenal.count / total / implemented / missing` report coverage.
- One file per ~5–15 entries (e.g. `weapons-blade.js`). Spec deviations: a comment block above the def.

## 2. Def anatomy
```js
const def = {
  id: 'haze_ichimonji_katana',
  costMode: 'press',          // 'press' (default: cost+cooldown at press) | 'cast' (you call ctx.commit()) | 'channel' (cost/s)
  usesGrip: false,            // true: grip belongs to you (telekinesis ignores this hand) — alt actions, material cycling
  // claimsGrip(ctx) { return bool },  // optional, per frame: claim the grip only while true (telekinesis then
  //                                   // neither grabs nor highlights; e.g. rift trace cut while strokes are stacked)
  // input(ctx) { },          // optional pre-pass before telekinesis each frame (local hands only): consume buttons here
  // fingerPose: 'sword',     // optional HandModel / remote-avatar finger pose while the hand is empty (POSES key)
  desktopPitch: 0,            // rad, desktop only: tilt the held model/grip from the arms' upright "ready" grip toward the aim
  ...melee({ ... }),          // archetype factory → equip/unequip/press/hold/release/cancel/update/execute hooks
  model: makeModel((b) => { ... }),   // ONE merged mesh, built once, cached, cloned per hand
  // optional hold frame (models.js presets): modelOffset: AIM_HOLD + mirrorLeft: true + desktopPitch: AIM_DESKTOP_PITCH
  // (guns, bows, shields) | NECK_HOLD (potion() default) | ORB_HOLD (bomb() default); scroll() sets mirrorLeft
  // offhandModel: true,      // twoHanded only: visual 2nd model in the locked off hand (hooks / hits: main hand only)
};
```
The hand locked by a twoHanded def in the other hand shows nothing of its own entry (no crystal, no model); a bow's
string hand stays empty and takes the 'draw' finger pose.
Hooks (`this` = def, `ctx` = HandCtx, per hand): `equip unequip press hold(ctx,dt) release cancel update(ctx,dt)
execute(ctx,pl)`. `ctx`: `game spells caster owner side hand otherHand def state t active cancelled authority local
inExecute payload`; `commit(cost?, cooldown?) drain(n) fizzle(reason) finish() cast(origin,dir,power,extra) haptic(i,ms)
sound(name,pos?,opts) origin(out,fwd) aim(out,assistDeg)`. `ctx.state` is per-hand scratch, reset on equip.
`ctx.state.charge` (0..1) drives the crystal/HUD. `update` is not called while dead or in a menu.
Grip space: −Z forward (blade/barrel), +Y up, metres; `gripPoint(ctx,x,y,z,out)` maps it to world. With a
`modelOffset` the points you pass to `gripPose / gripPoint / gripDir` are in the def's MODEL frame (pos / rot / yaw,
mirrored per hand with `mirrorLeft`), i.e. the coordinates you authored the model in.

## 3. Archetypes (factories — spread into the def, pass options + callbacks)
| factory | use for | key options | callbacks |
|---|---|---|---|
| `melee(o)` | blades, clubs, polearms | `base reach radius damage dmgType minSpeed kDiv kMin kMax perTarget shove pieceDv pieceRadius cut{speed,radius,pushApart,lockout,trenchDepth} slam{speed,at,radius,lockout,onSlam(ctx,point,k,pl)} thrust{speed,damageMul} twoHand{dist,capWithout} swingSound hitSound color trail arcDuration arc(ctx)` | `onHit(ctx,c,p,k,info) onPiece onSwing onPress(→false skips desktop swing) onHold onRelease onUpdate onExecute(ctx,pl)` |
| `bow(o)` (def `costMode:'cast'`, catalogue `twoHanded`) | bows, crossbows | `drawMin drawMax drawTime nockRadius minLoose top bottom restZ stringColor assist fullHold speed(d) arrow(ctx,d)→projectile opts` | `onLoose(ctx,p,d) onFullDraw(ctx) onDraw(ctx,d,dt)` |
| `gun(o)` | guns, wands | `muzzle speed projectile(ctx)|obj spread assist ammo reload flick auto recoil[back,pitch,haptic,ms] sound pitch volume flash cell{from,to}` | `onShot(ctx,p) onEmpty onReload` |
| `thrown(o)` (`costMode:'cast'`) | knives, discs, boomerangs | `base gain maxSpeed conjure spawn projectile(fctx,pl) returning{after,catchRadius,desktopCatch,curve,life}` | `onThrow onCatch(ctx,combo) onHit(fctx,p,hit) onMiss` |
| `shield(o)` | shields, parry tools | `radius offset parrySpeed parryWindow reflectSpeed reflectPower charges chargeOnParry bash{speed,lockout} thrustSpeed` | `onBlock onParry(ctx,p,point) onBash(ctx,k) onThrust(ctx,charges) onPress onRelease(ctx,held) onUpdate onExecute`; `shieldSpend(ctx)` |
| `potion(o)` (`costMode:'cast'`) | drinks | `drinkTime nearHead desktopHold conjure sound` | `onDrink(ctx,pl)` (execute side) |
| `bomb(o)` (`costMode:'cast'`) | grenades, jars | `base gain maxSpeed conjure spawn wick projectile(ctx,pl)` | `onExplode(fctx,point,pl,p)` |
| `scroll(o)` (`costMode:'cast'`) | area scrolls | `unroll range radius surface` | `onCast(ctx,point,pl)` |
| `rune(o)` (`costMode:'cast'`) | traps, pads, glyphs | `range radius life max rearm ground who{owner,hostiles,friends,pieces}` | `onTrigger(ctx,e,victims,pieces) onPlace onUpdate(ctx,e,dt)` |
| `charm(o)` | passive / activated buffs | `passive{buff opts} active{buff opts} gesture(ctx)` | `onActivate(ctx,buff)` |
| `channel(o)` (`costMode:'channel'`) | breaths, beams, auras | `interval sound volume pitch(ctx)` | `onStart onTick(ctx) onFrame(ctx,dt) onEnd` |
Custom behaviour (bolt_step, tow_hook, block_trowel) = plain hooks + core helpers; read those exemplars.

### Examples (trimmed from the exemplars)
```js
// melee + world cut + execute-side extra (haze_ichimonji_katana)
...melee({ reach: 1.0, damage: 16, dmgType: 'cut', cut: { speed: 3, radius: 2.2, pushApart: 1.5, lockout: 0.3 },
  onUpdate(ctx) { if (armed && ctx.state.sw.vel.length() > 3.5) ctx.cast(p, planeNormal, 1, { qd: 1 }); },
  onExecute(ctx, pl) { if (pl.extra?.qd) kit.cutWorld(ctx.game, plane, pl.origin, 6, { owner: ctx.owner, trenchDepth: 0.3 }); } })
// blunt slam (skyquake_warhammer): runs on every peer, damage honours ctx.authority
slam: { speed: 3, lockout: 0.8, onSlam(ctx, point, k) { kit.explode(ctx, point, { radius: 5, force: Math.min(18, 9 * k), damage: 20 * k, crater: 0.7, vfx: 'earth' }); } }
// bow (distant_song_longbow): arrow options built at loose; onHit adds distance bonus with kit.hurtAs
...bow({ speed: (d) => 25 + 65 * d, arrow: (ctx, d) => ({ style: 'arrow', gravity: 0.6, pierce: 1, stick: true, damage: 10 + 22 * d,
  onHit(p, hit) { if (hit.kind === 'combatant') kit.hurtAs(g, p.owner, p.authority, hit.target, bonus, 'impact', hit.point, p.vel); } }) })
// gun (azure_flash_pistol)
...gun({ ammo: 8, reload: 1.2, flick: 2.5, speed: 95, cell: { from: [0, .052, .02], to: [0, .052, -.12] }, projectile: (ctx) => ({ style: 'bolt', damage: 9, onHit }) })
// shield (afterglow_buckler): charges from blocks, discharge replicated via ctx.cast → onExecute
...shield({ radius: 0.32, charges: 3, onThrust: discharge, onRelease(ctx, held) { if (desktop(ctx) && held > 0.35) discharge(ctx); },
  onExecute(ctx, pl) { if (pl.extra?.beam) kit.beam(ctx, { origin: pl.origin, dir: pl.dir, damage: 14 * pl.power, impulse: 5 * pl.power }); } })
// thrown returning (swallow_boomerang)
...thrown({ base: 14, gain: 2, returning: { after: 0.9, curve: 18 }, projectile: (fctx, pl) => ({ style: 'disc', damage: 14 * (1 + .25 * pl.extra.combo), pierce: 3 }),
  onCatch(ctx) { ctx.state.holding = true; ctx.state.conj = 1; } })   // instant rethrow
// potion (bloom_draught)
...potion({ onDrink(ctx, pl) { if (ctx.authority !== false) arsenalOf(ctx.game).buffs.add(ctx.owner, 'bloom_draught', { duration: 4, regen: 10, clear: ['burn'] }); ctx.game.fire?.extinguish?.(pl.origin, 5); } })
// bomb (inferno_jar)
...bomb({ projectile: () => ({ style: 'rock', radius: .14, gravity: 1 }), onExplode(ctx, point) { kit.explode(ctx, point, { radius: 2.2, damage: 12, fire: 1, vfx: 'fire' }); } })
// rune (spring_glyph): entity runs on every peer; each peer launches ITS local player
...rune({ radius: 1.1, max: 3, life: 90, rearm: 1.2, who: { owner: true, hostiles: true, friends: true, pieces: true },
  onTrigger(ctx, e, victims) { for (const c of victims) c === ctx.game.player ? ctx.game.player.setVelocity(L.x * 13, L.y * 13, L.z * 13) : shove(ctx, c, L, 11, 0); } })
// channel (ember_breath)
costMode: 'channel', ...channel({ interval: 0.1, sound: 'fire_loop', onTick(ctx) { kit.cone(ctx, { origin, dir, range: 7, angle: 32, heat: .35, impulse: 1.5 }); }, onFrame(ctx, dt) { /* particles */ } })
```

## 4. Helper reference (`src/arsenal/lib/core.js`, all take the HandCtx)
- Environment: `tracked(ctx)` (VR or AI hands) · `desktop(ctx)` (local, mouse) · `isLocalPlayer(ctx)` · `arsenalOf(game)` ·
  `headOf(ctx,out)` · `lookDir(ctx,out)` · `now(ctx)`.
- Timers (game time, per hand): `ready(ctx,key,s)` → true at most every s · `lock(ctx,key,s)` / `locked(ctx,key)` ·
  `ticks(ctx,key,interval,dt)` → due tick count · `resetTicks(ctx,key)` · `startCooldown(ctx,s)`.
- Gestures: `nearHead(ctx,r=.25)` · `headDistance(ctx)` · `radialSpeed(ctx)` · `thrusting(ctx,min=2)` · `yanking(ctx,min=1.5)` ·
  `still(ctx,max=.4)` · `handGap(ctx)` · `swingDir(ctx,out,s=.12)` → displacement · `flickUp(ctx)` · `edge(ctx,key,pressed)` → 1/-1/0 ·
  `throwVelocity(ctx,outDir,base=10,gain=1.6,max=40)` → speed.
- Desktop swing: `ARCS` · `startSwing(ctx,kind,dur=.24)` · `desktopArc(ctx)` · `animStep(ctx,dt)` · `swinging(ctx)` · `animating(ctx)`.
- Grip / model: `gripPose(ctx,outPos,outQuat)` · `gripPoint(ctx,x,y,z,out)` · `gripDir(ctx,x,y,z,out)` · `heldModel(ctx)` ·
  `heldPose(ctx,dt)` (call every update: swing anim, recoil, show scale) · `kick(ctx,back,pitch,haptic,ms)` · `show(ctx,0..1)`.
- Effects ctx: `fxCtx(ctx)` (snapshot for callbacks that outlive the hook; kit calls never re-broadcast).
- Combat: `forEachCombatant(ctx,pos,r,cb(c,p,d),{hostile=true,self,friends})` · `forEachAlongSegment(ctx,a,b,r,cb)` ·
  `forEachInCone(ctx,o,dir,range,deg,cb(c,p,d,k))` · `hurt(ctx,c,amount,type,point,dir)` · `shove(ctx,c,dir,dv,up=.15)` · `heal(c,amt)`.
- Player: `blink(ctx,dest)` (teleportSafe) · `motion(ctx)` → `player.motion` (write every frame) or null.
- World: `aimSurface(ctx,max=30,mask,origin?,dir?)` → reused `{point,normal,piece,owner,terrain,distance}` · `groundAt(game,pos,up,maxDown)`.
- Feedback: `burst(game,preset,pos,scale,dir,color,color2)` · `glow(ctx,pos,size,color,a,core)` · `line(ctx,a,b,color,w,alpha,sag,segs)` ·
  `hapticPulse(ctx,key,interval,intensity,ms)` · `hitStop(ctx,s=.25,scale=.35)` (rare finishers only).
- Pure (`pure.js`, unit tested): `clamp clamp01 lerp ease kFactor(v,div=3,min=.3,max=2) drawAmount(sep,min,max) snap1 snapVec
  boxFromCorners(a,b,grid,min,max,outC,outS) rollOf(quat) segmentDistance(p,a,b,out) boxesOverlap(c1,s1,c2,s2,m) PointTrail(max,spacing)`.
- Tools (`tools.js`): `ghostBox(ctx,center,size,quat,color)` (per frame) · `boxEdges` · `snapPoint(v,grid)` · `buildStructure(ctx,name)` ·
  `overlapsPlayer(game,c,s,m)` · `placeBox(ctx,{pos,size,quat,material,structure,color,finalize})` → piece|null · `materialColor(game,name,out)` ·
  `materialSound(game,name)` · `terrainEdit(ctx,hz=4)` → may edit now · `rope(ctx,a,b,color,{width,sag,segs,alpha,core,wobble})` ·
  `pickTarget(ctx,range)` → reused `{kind,point,normal,piece,combatant,owner,distance}` · `pieceAlive(p)`.
- Buffs (`game.arsenal.buffs`): `add(owner,id,{duration,stack:'refresh'|'extend'|'replace',motion{speedScale,jumpScale,airControl,
  gravityScale,maxFall,airJumps,noFallDamage},damageScale,damageTypes{fire:0},regen,manaRegen,clear[],tick,interval,onInterval,onEnd,color,data})`,
  `get has remove clear(owner?) count`. Ends on death / respawn / mode change.
- Entities (`game.arsenal.entities`): `spawn(ctx,{key,cap=8,life=10,pos,data,update(e,dt)→false ends,end(e,reason)})` (spawn INSIDE
  execute so every peer has it), `count(key,owner) find(key,owner) clear(key,owner)`; global cap 48, oldest evicted.
- Models (`models.js`): `makeModel((b, def) => ...)` (bakes `def.modelOffset.yaw` into the geometry); `ModelBuilder`: `color glow
  shine paint(c,glow,shine) add box rbox cyl rod path cone sphere torus lathe oct frame(at,rot,fn,scale=1) gripFrame(fn)
  fistRod(t0,t1,r0,r1) orbStem({r,color,knob}) shieldMount({face,r,color}) grip({length,r,z,wrap,bands,pommel})
  blade({length,width,thick,start,curve,tip,edge,edgeGlow,double}) bow({height,depth,r,tipR,tipColor,segs,grip})→b.bowTips
  flask({r,neck,liquid,liquidGlow,glass,cork}) scroll({w,r,sheet,paper,knob,ink}) tablet({w,h,d,rune,at}) staff({length,head})`.
  Hold frames: `AIM_HOLD` (−Z along the XR target ray; author the handle on the fist channel with `gripFrame` / `fistRod` /
  `fistPoint(t)`, `FIST_AXIS`, `GRIP_IN_AIM`; pair with `mirrorLeft: true`, `desktopPitch: AIM_DESKTOP_PITCH`), `NECK_HOLD`
  (bottle standing on +Y, neck y 0.10..0.19 in the fist: `flask()`), `ORB_HOLD` (orb centred on the origin, top +Y, on
  `orbStem()`). bow / flask / scroll are authored for those frames. Keep < ~6k vertices; glow > 0 for emissive parts.

## 5. Rules (non-negotiable)
- **Units**: `worldFX.impulse/explode force`, `applyImpulseSphere`, `gravityWell`, `shove` are VELOCITY CHANGES (m/s):
  shove 2–4, knock loose 6–10, big blast 12–20 (clamp ~28), wells 6–14. Spec numbers like "1100" are ÷ ~100.
- **Authority / net**: damage only via `hurt` / `kit.*` / `kit.hurtAs` / projectiles — they honour `ctx.authority`. Anything
  others must see goes through `ctx.cast(origin,dir,power,extra)` → `execute(ctx,pl)` (runs locally AND on peers);
  keep execute deterministic from `pl` (no Math.random for gameplay). `extra` must be plain JSON. kit helpers outside
  execute auto-broadcast. Effects on the player are applied by each peer to ITS `game.player`.
- **Player movement**: motion API only — `player.motion` (write every frame), `addVelocity`, `setVelocity`,
  `pullToward(point,speed,accel,dt)`, `canStandAt`, `teleportSafe`/`blink`. `applyImpulse` only for discrete knockback.
  Never rotate the camera / dolly. Blinks never into walls (teleportSafe; fizzle without paying if it fails).
- **Perf**: no allocations per frame (module-level scratch vectors; `fxCtx`/closures only per cast). Terrain edits
  ≤ 4 Hz (`terrainEdit`), small radii. Entities pooled ≤ ~8 per def and always expiring. Held model = one mesh.
  Target < 0.1 ms/frame per active def (test prints it).
- **Cleanup**: everything ends on unequip / cancel / death / mode change / `worldFX.clear` — use entities & buffs (auto) or
  clean in `unequip` + `cancel`. No `setTimeout` / `setInterval`; use `ticks`, `ready`, entities.
- **Both hands + desktop + AI**: no side assumptions; every gesture needs a desktop fallback (`desktop(ctx)`: tap / hold /
  mouse flick via `ctx.hand.vel` / `startSwing`); AI callers drive `VirtualHand` (press = act).
- **Input**: trigger is yours. Grip only with `usesGrip: true` (or while `claimsGrip(ctx)` returns true; read and
  `consume()` it in `input(ctx)`, which runs before telekinesis). Never use stick / primary / secondary (turning, jump,
  menu; F/G open the wheel on desktop).
- **VR comfort**: no particles/lights within 0.5 m of the eyes; no flashes filling the view; `hitStop` rarely.
- **Text**: player-facing strings Japanese (`floatText`, `ui.toast`). Original content only.
- **Sounds** (unknown names warn and fail the test): fireball_cast fireball_fly explosion_small explosion_big lightning
  frost_loop ice_crack gust slash rift_whoosh earth_rumble meteor_fall gravity_hum ward_block parry charge_loop summon
  magic_generic fizzle freeze fusion_charge stone_hit wood_hit stone_break wood_break glass_break fire_loop splash ui_click
  ui_hover ui_open hurt death spawn whoosh tk_grab tk_throw heartbeat footstep jump land punch boss_roar boss_stomp golem_step
  wisp_hum victory defeat wave_start sword_swing sword_hit bow_draw bow_release arrow_hit hammer_hit gun_shot potion_drink heal
  pickup equip build_place teleport.
- **Particles**: presets `explosion fireHit iceHit shockHit dustPuff dirtSpray woodSplinters stoneChips glassShards splash
  smokePlume magicSparkle emberShower leafBurst bloodless impactRing swirl pillar sparkleTrail shardBurst healAura smokeRing muzzle`
  (`burst(game,preset,pos,scale,dir,color)`); raw `particles.emit(type,pos,n,opts)` types `spark ember fire smoke dust magic frost
  water chip clod flash glow mist splinter leaf shard` with a reused opts object.
- **VFX**: `vfx.beam(a,b,{color,width,life,jagged})` `vfx.ring(pos,normal,{color,radius,life,width})` `vfx.flash(pos,color,r,life)`
  `vfx.light(pos,color,intensity,life)` `vfx.runeCircle(pos,normal,r,life,hex)`→handle.kill() `vfx.floatText(pos,text,css,size)`
  `vfx.trail(opts)`; per-frame glows/ribbons: `glow`, `line`, `rope`, `spells.fx.glows.add(...)`.
- **Cutting weapons**: use `melee({cut})` / `kit.meleeBlade` / `worldFX.cut` / `kit.cutWorld` only — the sever system hooks those.

## 6. Testing
- `timeout 900 nice -n 10 node tests/arsenal.cjs [--only id1,id2] [--shots]` — every registered def through: VR tap, hold at
  ground / dummy, swings / chop / upswing (dummy at 1.4 m), incoming bolt block + parry, punch, throw, two-hand draw, hand to
  mouth, grip; desktop click / hold / flick / triple click; both hands; unequip; death + respawn; mode clear. Fails on errors,
  unknown sounds, NaN, leaving the map, mana/cooldown out of range, `player.motion` not reset, leftover entities / buffs /
  ghosts / effects / wards after the clear, spells.update avg > 6 ms or 2nd-worst frame > 60 ms. Per-def line shows cost,
  casts, shots, damage dealt, piece delta and fizzles — check they make sense for YOUR entry. `--shots` writes
  `tests/shots/arsenal-N.png` (press / hold / release tiles, right hand, desktop) — look at them.
- `node tests/unit/arsenal.test.mjs` — pure helpers, ModelBuilder, entities/buffs, and every content file (ids, hooks, model builds).
- Add a behaviour spot check for new mechanics in the `EX` table of `tests/arsenal.cjs` when cheap.

### 6.1 Tests at ~300 entries (catalogue 301: spell 150 / weapon 100 / item 25 / tool 26)
- **Options** (`tests/lib/arsenal-select.cjs`, unit test `tests/unit/arsenal-select.test.mjs`): `--only id1,id2`,
  `--kind spell|weapon|item|tool`, `--cat time,sound`, `--shard i/n` (deterministic by a hash of the id: an id keeps its
  shard when others are added), `--strict` (fail when catalogue ids have no content def yet; default: they are listed as
  `missing (...)` and not failed), `--scripts-only` (skip the gesture battery, run only behaviour scripts), `--shots`.
  The whole arsenal no longer fits one 900 s run: use three shards `--shard 1/3`, `2/3`, `3/3` (one at a time).
- **Behaviour scripts per batch**: put spot checks in YOUR file `tests/arsenal-scripts/<batch>.cjs`
  (`module.exports = { id: 'code', ... }`, same body form as the in-file `EX` table: `new Function('W','g','G','ok', code)`;
  right hand equipped with the id, left hand fireball, dummy at 6 m, `W.tel` reset). Files are merged after `EX`; an id
  scripted twice, or a script for an id outside the catalogue, fails the run. Never edit the `EX` table for a new batch.
  See `tests/arsenal-scripts/README.md`.
- **Your batch**: `timeout 900 nice -n 10 node tests/arsenal.cjs --only <your ids> --shots` (+ `--scripts-only` while
  iterating on a script).
- **Catalogue ids without a def** are not registered: they never appear in the book, the wheel or the spawn menus, and
  `arsenal.missing` lists them (the boot is not affected). They appear automatically when your content file registers them.
- **Categories**: spell schools fire frost storm wind earth void light rift water nature arcane time 刻 sound 響 metal 鋼
  shadow 影 morph 変 summon 召; weapon kinds blade axe 斧 dagger 短剣 blunt polearm chain 鎖鞭 fist 拳 bow wand throwing
  shield gun. A new category must be added to `tools/build-catalogue.mjs` (CATEGORIES + CATEGORY_LABELS) AND
  `src/ui/strings.js` (CATEGORY_LABELS + CATEGORY_ORDER) before regenerating, or the generator silently remaps it.
  Regenerate with `node tools/build-catalogue.mjs docs/arsenal.json` (idempotent); it must print no `fixed/flagged` lines.
  `tests/unit/arsenal.test.mjs` asserts the totals, unique ids / names / glyphs and that every category is labelled.

## 7. Definition of done (per entry)
1. Spec behaviour + visuals implemented; deviations commented above the def. 2. Works on right AND left hand, desktop and
VR, and for AI casters. 3. Effects visible to others go through `ctx.cast`/kit. 4. All units per §5. 5. Model: one mesh,
readable silhouette, `desktopPitch` set if it must face forward on desktop (shields, guns, stamps). 6. `tests/arsenal.cjs
--only <ids> --shots` passes and the tiles look right. 7. Unit test passes.

## 8. Pitfalls
- `ctx.payload` is reused per hand: copy what you need before the next cast. `pl.extra` constants: OK if not mutated later.
- `aimSurface` / `pickTarget` / `kit.aimGround` return REUSED objects — copy before storing.
- Desktop visual grip points the handle ~60° up (arms "ready" pose); `gripPose` follows the visual grip. Swords look fine;
  give stamps / tools that must face forward a `desktopPitch` (≈ -0.4 .. -1); AIM_HOLD defs (guns, bows, shields) use
  `AIM_DESKTOP_PITCH` (-0.3). The fist turns with the model (`arms.setGripPitch`). Shots fire along `ctx.hand.aimDir`
  (crosshair) regardless.
- AI hands (VirtualHand: quat == aimQuat) have no grip frame: for AIM_HOLD defs `gripPose` uses the aim frame itself,
  so muzzle / string points stay on the shot ray.
- `costMode:'press'` blocks press during cooldown (fizzle 'cooldown'); use `'cast'` + `ctx.commit()` when paying on success.
- Twohanded defs: the other hand's trigger is ignored by its own caster — read `ctx.otherHand.buttons.trigger` yourself.
- Hooks are skipped while dead or in menus: anything persistent must live in an entity/buff, not in `update`.
- `worldFX.impulse` damage is direct (not scaled by strength); `explode` never damages/knocks the owner unless `selfDamage/selfKnock`.
- Projectiles: `onHit` runs after the built-in damage; return `'continue'` to keep flying; functions are dropped on broadcast
  (remote replays deal only base damage).


## Addendum (lead, after the first batches)

- `game.audio.prewarm(['fire_loop', ...])` renders sounds ahead of the background queue. Call it from `equip`
  instead of the private `_ensureRaw` so the first `play()` of a loop does not spike.
- `worldFX.shock(pos, r, dmg, owner, { pieces: false, ignite: false })` is the cheap form for repeated ticks
  (no debris shove, no ignition). `worldFX.explode(pos, { ..., breakStatic: false })` shoves loose debris but
  leaves structures standing; `pieces: false` touches combatants only.

## 9. Weapon archetypes (100-weapon plan): edgeCut, grip2, paired, stick
`src/arsenal/lib/grips.js` (exported through `../lib/index.js`) adds four shared archetypes on top of `melee()`.
Use them instead of hand-rolled physics; chain / tether (`lib/flex.js`) and imbue (`lib/imbue.js`) come from their
own packages. Contract summary: `docs/CONTRACTS.md` §19.

**Def metadata** (all optional): `sharp` 0..1 and `wound` `'slash'|'stab'|'blunt'` are melee OPTIONS (defaults from
`dmgType`: cut -> slash / 1, impact / blast -> blunt / 0; thrusts report `'stab'`). PIERCE = `dmgType 'cut'` +
`wound 'stab'`, BLUNT = `'impact'` + `'blunt'` (no new damage types). `flat: [x,y,z]` = blade flat normal in the
model / grip frame (default `[1,0,0]`, what `blade()` builds). `arch` is stamped by the factory you spread (put your
own after the spread only to override); `ai: { range: [min, max], weight, hold, when, arcs: ['kesa','up','thrust'] }`
is yours to fill for the sandbox fighters (no `ai` = archetype defaults).

**edgeCut** — `melee({ edge: { min 0.55, clean 0.85, wedgeMul 1, cleanMul 1, cleanRadius, cleanPushApart 0.15,
flat, lag 0.08, maxDeg 30, onQuality(ctx, q, info) } })`. Every swing frame computes ONCE
`q = edge alignment (1 - |flat . dir|) x plane steadiness (1 - angle(plane now, plane 0.08 s ago) / 30 deg)`:
`info.q / edge / steady / clean / wedge`. `q < min`: no piece cut — the blade wedges (`'blade:wedge'`; add `stick:
{ on: 'wedge', hold: false, time: 0.4 }` to keep it in), body damage x `wedgeMul`. `q >= clean`: clean cut (body
damage x `cleanMul`, cut radius `cleanRadius`, halves pushed apart only `cleanPushApart`). Desktop and AI: q = 0.9.
Every issued cut emits `'blade:cut'` with q (試し斬り judge, gore).

**grip2** (catalogue `twoHanded: true`) — `melee({ grip2: { shaft: [z0, z1], tol 0.08, lever [0.8, 1.4], spacing,
capWithout 0.6, droop 0.26, lag 0.06, blend 0.7 } })`. Shaft in grip space (main hand at z 0, blade toward -Z). The
other hand presses grip within `tol` of the shaft: the press is consumed (no telekinesis; `claimsGrip` while held),
`ctx.state.g2 = { on, s, lever }`, k x lever (`info.lever`), the blade points from the rear hand to the front hand
(70 % blend). One hand: k capped at `capWithout`, the blade droops `droop` rad and lags `lag` s. Desktop / AI:
mid-shaft grip, no droop.

**paired** (catalogue `twoHanded: true`) — `...paired({ ...melee options, left: { overrides }, paired: { combo 0.8,
comboStep 0.12, comboMax 1.6, mirrorSpeed 3, mirrorWindow 0.2, mirrorMin 0.7, lockout 1, onMirror(ctx, score, M),
onAlternate(ctx, n, side) } })` replaces `melee()`. Both hands run a full melee (the other hand through a proxy
ctx: `ctx.paired === 'other'`, `ctx.side` = that hand); the model is shown mirrored in the other hand
(`offhandModel: true` is set for you). Alternating hits raise a k bonus; a mirrored swing of both hands (or desktop
LMB + RMB together) calls `onMirror` with `M = { mid, tipMain, tipOther, velMain, velOther }`. Desktop: RMB swings
the off hand.

**stick** — `melee({ stick: { on 'both'|'thrust'|'wedge', hold true, time 0.4, maxTime 2.5, pull 1.8, tear 0.35,
dragSpeed 3, pieces true, bodies true, ground false, onStick(ctx, s), onStuck(ctx, s, dt), onRelease(ctx, s,
reason) } })`. A thrust (`thrust: {speed}` option) or a wedge binds the blade: `ctx.state.stuck = { kind, piece,
target, point, entry, axis, depth, t, max, twist, twistRate, pullV, thrust }`. While stuck the drawn weapon stays at
the binding, no new hits; dynamic pieces follow the hand (<= dragSpeed), bodies are `actor.pin()`ned and dragged;
release on trigger up (`hold`), pull-back faster than `pull`, hand > `tear` m from the binding, `maxTime`, target
gone ('pull' | 'release' | 'tear' | 'time' | 'gone' | 'unequip'); `stickRelease(ctx, reason)` from content.
`ground: true` anchors in the terrain (climbing picks: read `s.kind === 'ground'` + `s.point` in `onStuck`).

**Actor timers** for weapon effects (any actor): `disarm(side, s)`, `pin(point, by, s, dragSpeed)` / `unpin(by)`,
`bind(part, s)`, `knockdown(s)`; read `isDisarmed(side)`, `pinned`, `isBound(part)`, `knocked`.
Float texts: `WEAPON_TEXT` in `src/ui/strings.js`.

```js
import { melee, paired, makeModel } from '../lib/index.js';
// edge-sensitive katana that wedges on a bad edge
{ id: 'x_katana', ...melee({ reach: 0.72, damage: 15, cut: { speed: 3, radius: 1.4 }, sharp: 1,
    edge: { wedgeMul: 0.4, cleanMul: 1.5, onQuality(ctx, q, info) { if (info.clean) { /* chime */ } } },
    stick: { on: 'wedge', hold: false, time: 0.4 } }), model }
// two-hand slide grip
{ id: 'x_odachi', ...melee({ reach: 1.25, damage: 24, kDiv: 2.6, kMax: 2.2, cut: { speed: 2.6, radius: 2.4 },
    edge: {}, grip2: { shaft: [0.12, -0.45], spacing: 0.45, capWithout: 0.6 } }), model }
// twin swords
{ id: 'x_twins', ...paired({ reach: 0.62, damage: 9, cut: { speed: 3.2, radius: 1 }, edge: {},
    paired: { onMirror(ctx, score, M) { /* double cut through M.mid */ } } }), model }
// stabbing dagger that stays in while held
{ id: 'x_piercer', ...melee({ reach: 0.27, damage: 16, thrust: { speed: 2, damageMul: 1 }, wound: 'stab', sharp: 0.6,
    stick: { on: 'thrust', maxTime: 2.5, onStuck(ctx, s, dt) { /* s.twistRate deg/s */ }, onRelease(ctx, s, why) {} } }), model }
```
Tests: `node tests/unit/weapon-archetypes.test.mjs` (pure parts), `tests/weapon-archetypes.cjs` (probe weapons in the
game: edge vs flat cut, two-hand grip, paired mirror, stab into a block / an enemy and pull out).
