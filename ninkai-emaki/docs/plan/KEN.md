# KEN.md: the way of the sword


You own the player's swordplay (katana, ninjatou, oodachi, named blades). What exists: combat/melee (MeleeStyle SWORD: 3 branches of 4, air, slam, launcher, sprint, charged, iai after sheathing), combat/clash (deflect, posture 乱れ, 鍔迫り, 決め手, 斬り結び), Guard (hold F), BladeTrail, item/buki. Read docs/api/combat.md, docs/MOTION.md, docs/api/stage.md, docs/api/cast.md 1, making.md, icons.md first, and film what is there before you change it.

## 1. Real cuts (first, about a third of the time)
- Every katana cut of the SWORD style in third AND first person: the cut comes from the ground: rear foot, hip, shoulder, then the blade lagging behind; edge leads (the flat never faces the path); both hands on the hilt; distinct 袈裟, 逆袈裟, 胴, 唐竹, 突き, 左右の持ち替え; the blade stops where a real cut stops, zanshin follows. 1–2 ticks of real speed, not a floaty swing. First person is its own composition: hands low, blade crossing the view, slight head turn into the cut, small camera lean, target always visible.
- The hit reads as a cut: thin bright line on the body along the real blade path, delayed opening, a spray of sparks/paper-ink (no gore), hit stop 2/4/6, cloth and hair react, the enemy's body turns with the direction of the cut.
- 構え: 中段 (default), 上段 (heavy, breaks guards, slower), 下段/脇構え (counter, upward cuts), 居合腰 (sheathed). Change with one key (free key, in the key list, default `Z`; mouse wheel while holding it chooses directly). Each stance: own idle in both persons, own guard, own chain of 3–4, own charged cut. A small elegant HUD mark.
- ガード: hold F: own guard pose per stance and per side of the incoming blow (high/low/left/right), walking guard, 受け流し (turn the blow aside when you move sideways while guarding, attacker stumbles past), 弾き stays the best answer, guard counter (attack right after a guard: a short riposte of its own). Sparks at the real contact point, the blade shakes, feet slide.

## 2. 居合
Sheathe (own key use or stop fighting), 居合腰 with hand on the hilt, 鯉口 click. Hold attack = the ring of breath closes; release on the click = 居合斬り: three kinds (standing 一文字 to 6 blocks, step-through 抜け to 10 blocks, rising against jumpers), perfect timing gives the white line and world hush. After it blood-shake (血振り) and noutou by itself, skippable.

## 3. 剣技: sword arts
- New school 剣術 (KENJUTSU) inside the existing technique system: same slots, same emaki, levels, scrolls, icons, cooldowns, chakra; no hand signs: the stance and the breath are the signs (Sign list empty; a short stance animation instead); needs a sword in hand (katana/ninjatou/oodachi/tantou as makes sense), a friendly message otherwise. NPC kumigashira and later yasha may use some.
- 16 arts in the end: S 3, A 4, B 3, C 3, D 2, E 1. First round (commit one after another, in this order): the school with E/D/C basics (4 arts), then one S, two A, then the rest.
- Every art has its own silhouette and rhythm; A and S exactly to the standard of docs/MOTION.md 四 and docs/api/stage.md (A 3–4 cuts, S 5–7 cuts, world change, own wipes, freeze at the hit), S clearly above A. Third and first person.
- 100 % original names, looks, poses and lines. Do NOT use names, stances or pictures from Demon Slayer (breathing styles!), Naruto, Bleach, Rurouni Kenshin, Sekiro, Ghost of Tsushima, Onimusha or any other work. Classical kenjutsu vocabulary (袈裟, 燕返し as a historical word, 霞) is fine as a basis but the technique must be ours. Check names against tools/data/jutsu_master.json.
- Ideas to beat: the moon in the sky is cut and slides apart, and the light goes out on one half of the field; a hundred paper doors (襖) slam shut one after another in front of the enemy and one cut opens them all; the cut is so late that the enemy walks three steps before the line appears; a waterfall is cut upwards and stands still; eight brush strokes write one character around the enemy, the last stroke is the blade.
- Sword arts must feel physical (steel, breath, feet, cloth), not like fire magic.

## Files
combat/melee/**, combat/Guard, client/combat/melee/**, jutsu/pack/kenjutsu/**, jutsu/pack/KenjutsuPack, client/jutsu/kenjutsu/**, School enum + everything that must know a new school (grep School.values and switch over School, emaki, docs), tools/data for the 16 entries (see plus_teiban.py how a pack of new techniques is declared), clips_ken*.py, fx_ken*.py, icons/schools/kenjutsu.py, audio/content/ken.py, lang. combat/clash is shared with the yasha lane: additive changes only.
