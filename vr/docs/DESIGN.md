# MAGIA FRACTA（マギア・フラクタ）— Game Design

Original WebXR VR game for Meta Quest 3S (Meta Quest Browser). Physics-driven magic: every spell physically
changes the world. Modes: **Sandbox**, **PvE (迎撃戦 / wave defence + colossus boss)**, **PvP vs AI (決闘)**,
**Online PvP (2–4 players, room code)**. UI in Japanese. All assets procedural (geometry, canvas textures, WebAudio synthesis).

Originality rule: never use names/visuals from other games or anime (forbidden examples: "Small Magic", "Domain
Expansion", "Malevolent Shrine", "Mahoraga", "Compline"). Our names below are original.

## Pillars
1. **The world is the weapon** — houses, towers, trees and the ground itself break, slice, burn, freeze and fly.
   Debris is grabbable (telekinesis) and thrown back as ammunition.
2. **Hands-first casting** — each hand holds its own spell; casting uses real motion (throw, swing, push, raise).
3. **Systemic elements** — fire spreads through grass and wood (wind pushes it), water/wet conducts lightning,
   frost freezes water into walkable ice and makes things brittle, gusts fan flames and deflect projectiles.
4. **Readable, comfortable VR** — world-space effects, haptics, audio; no screen shake, no full-screen flashes,
   no forced camera motion; snap turn + optional comfort vignette.

## Art direction (original)
"Ember-dusk storybook": soft low-poly meadow island at late afternoon — warm peach sky gradient to teal zenith,
long hazy fog, ochre/green rolling hills, a winding river, a small village of plaster-and-timber houses with
terracotta and slate roofs, a stone watchtower, a windmill, broken ruins of pale stone, round deciduous trees
and dark pines. Magic palette: each element has a signature colour (fire amber, frost cyan, storm violet-white,
earth ochre, void indigo, rift crimson-gold). Fresh cut faces show a lighter "inner" colour so slices read clearly.

## Controls
### Quest (Touch Plus)
| Input | Action |
|---|---|
| Left stick | Move (head-relative). Click = sprint |
| Right stick L/R | Snap turn 30° (smooth turn option) |
| B (right) | Jump |
| Trigger (each hand) | Cast that hand's spell (hold / release / swing depending on spell) |
| Grip (each hand) | Telekinesis: point at debris/small enemy, grab, swing + release to throw |
| A / X (hold) | Spell wheel for that hand: move the hand (or stick) toward a spell, release to equip |
| Y (left) | Pause / wrist menu |
| Both triggers with hands together, then pull apart | Fusion cast (combines both hands' spells) |
| Point at UI + trigger | Menu interaction (laser) |
### Desktop (flat fallback)
WASD move, mouse look (pointer lock), Space jump, Shift sprint, LMB = right-hand cast, RMB = left-hand cast,
E / Q = right / left telekinesis, 1–9 = equip spell on right hand (Shift+1–9 = left hand), F / G = spell wheel
right / left, mouse wheel cycles right-hand spell, Tab / M = menu. Mouse motion while holding a cast swings the hand
(the flat rig lets hands lag behind fast look motion, producing hand velocity for swing gestures).

## Resources
- HP 100 (regen 2/s after 6 s without damage), Mana 100 (regen 14/s after 0.6 s), Ultimate charge 0–1
  (gained by dealing damage: +1 per 400 damage dealt, see WorldFX.damage).
- Status effects (seconds): burn (6 dps, removed by water/wet/cold), frozen (move ×0.45; brittle: impact/blast ×1.5),
  wet (shock ×1.6, cannot ignite), shock (brief).

## Spells (each hand equips one; ids are stable API names)
| id | Name | Glyph | Colour | Cost | Gesture / behaviour |
|---|---|---|---|---|---|
| `fireball` | 火球 | 火 | #ff7a2a | 12 | Hold trigger: orb grows (0.6 s). Release: thrown with hand velocity if the hand moves > 1.5 m/s (throw), otherwise launched along aim. Explodes: r 3.2, 28 dmg, impulse, ignites, small crater 0.4 m. |
| `lightning` | 雷撃 | 雷 | #c9b8ff | 15 | Tap: instant bolt along aim (40 m) to first hit; chains to up to 3 hostiles within 7 m; ×1.6 vs wet; water conducts. 20 dmg. Holding = continuous arc 25 mana/s. |
| `frost` | 氷霜 | 氷 | #8fe3ff | 10 /s | Hold: cone (8 m, 30°) of frost: freezes water into ice sheets (walkable, breakable pieces), extinguishes fire, frosts ground, slows → freezes enemies. Quick tap: ice shard projectile (pierces, 14 dmg). |
| `gust` | 突風 | 風 | #d8f5e6 | 10 | Push palm (trigger) — cone impulse 10 m: knocks debris/enemies/players, deflects projectiles, fans fire downwind. Pull hand back toward body while holding = pull variant. |
| `rift` | 断弧 | 断 | #ff3b4e | 25-95 | The signature spell: ゆびでなぞる切断. The hand takes the two-finger sword sign; hold the trigger and TRACE lines in the air with the fingertips (desktop: drag with the left button), up to 6 strokes, crossing allowed; the GRIP (desktop: right button / grip key) releases them: every stroke is projected from the eye and cuts houses, trees, ground, creatures and opponents exactly along the drawn shape, as seen, out to 40 m (42 dmg, +18 per extra stroke through the same target; cost grows with the drawn length). A quick flick / click with nothing drawn still throws the classic crescent blade (45 m at 38 m/s, 45 dmg). |
| `earth` | 隆起 | 岩 | #d0a060 | 15 | Point at ground, trigger: a stone pillar erupts (raises terrain + spawns stone blocks), launching anything above it. Hold and drag sideways to raise a wall (up to 6 segments). |
| `gravity` | 重力核 | 重 | #8a6bff | 30 | Throw a void core: it stops where it lands/after 14 m and pulls debris, enemies and projectiles for 3.5 s, then bursts outward (30 dmg). |
| `ward` | 結界 | 盾 | #ffe9a8 | 4 /s | Hold: hexagonal barrier in front of the hand blocks projectiles and debris. Block within 0.2 s of raising = **parry**: projectile is reflected back at its caster. |
| `meteor` | 隕星 | 星 | #ffb347 | Ultimate (needs charge 1.0) | Point at ground and trigger: rune circle appears, sky darkens to an ember dusk, after 1.6 s a meteor strikes: r 9 explosion, 90 dmg centre, big crater, wide fire. |
| `summon` | 召喚：石守 | 召 | #9ad07a | 45 | Raise a stone guardian ally (golem, 40 s) at the pointed spot; it fights hostiles. Max 2. |

Telekinesis (both grips, always available, 0 mana): grab any dynamic piece (or knock a static piece loose if
its mass < 600 kg), small enemies (wisps, soldiers when frozen) — hold it floating 1.2 m in front of the hand,
it follows hand motion; release while swinging = throw with hand velocity × 2.4 (+ aim assist). Thrown objects
deal impact damage = impulse based (see Pieces contract). Two grips on the same object = heavier objects (up to 2500 kg).

### Fusions (both hands together, both triggers, pull apart)
| pair | fusion |
|---|---|
| fireball + gust | 炎嵐 firestorm: moving fire tornado for 5 s, pulls debris, ignites path |
| frost + lightning | 雷氷 storm shards: fan of 7 ice shards that chain lightning on hit |
| earth + gravity | 岩核 meteor-lite: rips 6 boulders from the ground and hurls them along aim |
| rift + rift | 十字断 cross cut: two perpendicular blades |
| any other | doubled version of the right-hand spell (cost ×1.5) |

## Enemies (PvE) — sculpted from irregular rock/wood/metal chunks (realistic look) that break apart physically
| id | name | HP | Behaviour |
|---|---|---|---|
| `golem` | 石兵 (stone soldier, 1.9 m) | 60 | Walks to nearest hostile, punches (12 dmg, knockback). Dies → its blocks become debris. Slicing splits it in two halves. |
| `wisp` | 火霊 (ember wisp, flying) | 30 | Hovers 3–6 m up, strafes, shoots small fireballs (8 dmg, ignites). Telekinesis-grabbable. Water/frost kills fast. |
| `brute` | 岩投げ (boulder thrower, 3 m) | 160 | Rips a boulder from the ground (crater), throws it in an arc (25 dmg + debris). Slow. |
| `colossus` | 巨像ガルム (boss, ~11 m) | 4 cores × 300 | Built from ~120 blocks. Attacks: stomp (telegraphed ring → crater + shockwave), arm sweep, boulder throw, summons golems. Each arm/leg has a glowing core: destroying it detaches the limb as physical debris. Rift through a weakened limb severs it. Phase 2 at 50%: sky turns crimson, faster. |
| `rival` | 魔導士 (AI mage, same spell system as the player) | 100 | Duel AI: keeps 12–25 m, strafes, uses cover, wards incoming projectiles, throws debris with telekinesis, raises earth walls. |
| `dummy` | 木人 (training dummy) | ∞ (resets) | Sandbox target showing damage numbers. |

## Modes
- **Title** (`title`): calm village at dusk, floating main menu panel; light ambient magic.
- **Sandbox** (`sandbox`): all spells, infinite mana toggle, god mode toggle, spawn menu (enemies, dummies,
  structures: house / tower / wall / ruins / windmill / tree / pine / crate stack / boulder), world toggles
  (gravity 1 / 0.4 / 0, time 1 / 0.5 / 0.2, fire spread on/off, sky mood), "reset world".
- **PvE 迎撃戦** (`pve`): defend the village. Waves 1–5 escalate (golems → wisps → brutes), wave 6 = Colossus.
  Between waves 8 s rest + HP refill 50%. Score = damage + kills; result panel with rank.
- **Duel 決闘** (`duel`): vs AI rival mage, best of 3 rounds, arena = village plaza; round reset rebuilds nearby structures.
- **Online 対戦** (`online`): host creates room (6-char code), 1–3 friends join. Free-for-all, first to 5 kills
  (or 6 min). Same world seed; spells and world edits replicated; debris simulated locally.

## Numbers (balance starting point)
Projectiles speed: fireball 24 m/s (+throw), ice shard 40 m/s, enemy fireball 16 m/s, boulder arc 18 m/s.
Debris impact damage = clamp((impulse − 60) × 0.12, 0, 45) where impulse = |Δv|·m (kg·m/s).
Piece break threshold: material.strength (impulse) — stone 900, brick 700, wood 450, plank 250, thatch 120,
plaster 300, ice 200, crystal 350, leaves 60, earth 300.

## Arsenal — 150 kinds (魔導書・武具庫)
User requirement: **150 kinds of spells, weapons, items and tools** (10 core spells + 50 spells + 40 weapons + 25 items +
25 tools). All are entries in one generic equipment registry (CONTRACTS 10.1) so any of them can be equipped in either hand.
- Spells (60): 11 elements (fire, frost, storm, wind, earth, void, light, rift, water, nature, arcane); mana costs.
- Weapons (40): blades that physically slice the world along the swing, blunt weapons that smash, polearms (throw + recall),
  two-handed bows (draw the string with the other hand), wands, returning throwing blades, shields (bash / parry), magic guns.
- Items (25): potions (drink: bring to mouth), bombs (conjure + throw), scrolls (unroll with both hands), runes (place traps),
  charms (buffs). Cooldowns instead of inventory counts.
- Tools (25): building (ghost preview, place blocks / ramps / bridges, copy-paste), movement (grapple, blink, glide, comfort-safe),
  terrain shaping, utility (physics gun, magnet, tether, time-freeze field, resize, weather).
Selection: per-hand favourites on the spell wheel (8 + すべて…) and the browser panel 「魔導書・武具庫」 (tabs by kind, category
filter, paged cards, equip right/left, favourites). Full catalogue: `docs/ARSENAL.md` / `src/arsenal/catalogue.js`.

## Graphics quality goals (user requirement: high quality)
- Quality tiers `low / quest / high` (settings 画質: 自動 / 軽量 / 標準 / 高画質, applied on reload). Quest 3S default 'quest' must
  hold 72 fps; 'high' raises framebuffer scale (1.2), grass density, particles, debris and shader detail (for Quest 3 / PC).
- Premium stylised look: graded sky + fog, shaded water with foam, dense flowered grass, faux-AO edge darkening and procedural
  surface detail on pieces, crisp lighter cut faces, layered explosions with soft glow, polished hand models and weapons,
  readable crisp UI panels. Visual QA via screenshots in every subsystem test.

## Depth & quality bar (user requirement: an overwhelmingly high-quality game)
The bar: a stranger putting on the headset must say "wow" within 10 seconds, understand what to do within 60 seconds, and
still be finding new things after 10 hours.

### Game feel (every action answers back)
- Each cast = build-up (glow, rising pitch, haptic ramp) → release (punch, flash, recoil haptic) → world reaction (debris,
  craters, fire, rings in the grass) → aftermath (smoke, embers, settling rubble, ringing tail in the audio).
- Decisive moments: last enemy of a wave, boss limb severed, duel-winning hit → 1.0 s of slow motion (`time.scale` 0.25; head
  and hands stay real-time), a low boom, music stinger, banner. Never screen shake, never full-screen flashes.
- Damage numbers, hit sparks, kill pings, combo counter ("連鎖 ×5" when several enemies/pieces are destroyed within 2 s).
- Enemies telegraph every attack (ground markers, wind-up poses, audio cue) — deaths are never the game's fault.

### Adaptive music (`game.music`, `src/fx/Music.js`, fully procedural WebAudio)
Scenes: `title` (calm, wide pads + slow bell motif), `explore` (sandbox: gentle ambient that follows the time of day),
`combat` (layers added with `music.setIntensity(0..1)`: pulse → drums → bass ostinato → lead), `boss` (heavy, odd metre, choir-like
pads; phase 2 key change), `duel` (tense, sparse → frantic), `victory` / `defeat` stingers, `tutorial`. Crossfades on bar lines.
`music.setScene(name, {fade})`, `music.setIntensity(v)`, `music.stinger('wave'|'kill'|'victory'|'defeat'|'unlock'|'slowmo')`,
volume from `settings.musicVolume` (default 0.6).

### Long-term goals without locking freedom (`game.progress`, `src/meta/Progress.js`)
Everything in the arsenal is usable from the start (freedom first). Long-term goals come from:
- **魔導位階 (rank 1–50)**: XP from damage, kills, destruction, wave clears, duel wins, challenges. Each rank shows a title
  (見習い → … → 大魔導 → 界砕き) and unlocks cosmetics (focus crystal colours, cast trail styles, name-plate frames).
- **熟練度 (mastery, per arsenal entry, ★0–5)**: uses / kills / pieces destroyed with that entry. ★ shown in the browser;
  the browser also shows 「NEW」 until an entry has been tried and a counter 「使用済み N/150」.
- **実績 (achievements, ~60)**: skill, discovery and silly physics feats (cut a tower in one stroke, parry a boulder,
  burn 500 grass cells at once, kill a wisp with a thrown golem, cross the river on ice you froze, win a duel using only tools…).
- **記録 (records)**: best PvE score/rank per difficulty, best wave in endless, challenge medals, duel win streak.
- Save: localStorage `magia-save-v1` (versioned, corruption-safe); settings panel has データ消去 with confirmation.
`progress.addXp(n, reason)`, `progress.note(eventName, data)` (feeds achievements), `progress.mastery(id)`, `progress.rank`,
`progress.achievements`, `progress.records`, events `progress:rankup`, `progress:achievement`, `progress:mastery` (UI toasts).

### Onboarding — 修練場 (`tutorial` mode)
Guided, skippable, ~3 minutes: look/move/turn → fireball at dummies → rift: trace strokes over the practice wall with the
two-finger sign and release them (grip / right click) → telekinesis: throw the rubble → ward: parry a slow projectile →
spell wheel and 魔導書・武具庫 → "free play, then choose a mode". Ghost-hand hints show each gesture; steps advance on
success; never blocks the player.

### More to play
- **試練 (challenges)**: 壊し屋 (90 s destruction score attack in a fresh village), 的当て (moving targets, accuracy + speed),
  無限迎撃 (endless waves with elite modifiers), 巨像討伐 (boss time attack), 禁術縛り (preset loadout puzzles: e.g. clear a wave
  using only gust + telekinesis). Medals 銅/銀/金/極.
- **PvE difficulty** 易 / 普 / 難 / 極; elite modifiers on enemies from wave 3 (炎纏い burning aura, 氷纏い freezing aura,
  雷纏い shock on hit, 鋼体 armoured: only cut/impact hurt, 分裂 splits on death).
- **Enemy roster** (all block-built, all physically destructible): golem 石兵, wisp 火霊, brute 岩投げ, archer 石弓兵 (ranged,
  keeps distance, leads its shots), bomber 爆ぜ蟲 (rushes and explodes; can be thrown back with telekinesis), shield knight 盾騎士
  (blocks the front: flank it, break or steal the shield), shaman 祈祷師 (heals / shields others, summons wisps — priority
  target). Bosses: colossus 巨像ガルム and sky serpent 天蛇ヴァルナ (segmented flying body that dives through buildings; segments
  can be cut off; rides thunderclouds in phase 2).
- **Duel ranks**: rival AI ladder of 8 named mages with distinct loadouts and personalities (aggressive fire, defensive ward +
  earth, trickster with tools…).
- **Sandbox toys**: everything spawnable, time/gravity/weather control, destruction stats (破壊率), photo mode (hide HUD + slow time).

### Finish
No placeholder anywhere: every menu animated, every sound designed, every spell with its own look, consistent art direction,
loading screen with tips, credits, version. Zero console errors, graceful WebXR session loss handling, 72 fps on Quest 3S at 標準.

## Realistic arms and characters (user requirement)
- First-person arms: realistic rigged hands (public/models/hand-*.glb, MIT) with finger poses driven by trigger/grip, on IK arms
  with a mage robe sleeve and bracer (`game.arms`). Skin tone setting.
- Humans (rival mages, remote players): procedurally generated, realistically proportioned skinned mage avatars with robes,
  hoods, cloaks, faces/masks, spring-bone cloth, procedural locomotion with foot planting, and hands driven by IK (`game.avatars`).
- Creatures: sculpted chunk bodies with natural anatomy and a realistic stone shader; every chunk becomes a physical piece on death.
- Style: "stylised realism" — real proportions, smooth shading, detailed materials — inside the storybook world. No gore: mages
  dissolve into embers.
