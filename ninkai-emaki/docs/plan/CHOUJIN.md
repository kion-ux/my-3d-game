# CHOUJIN.md: the seven yasha become legendary


So a yasha must feel like a superhuman legend: nobody can just stand and hit them. They sway out of the blade with an afterimage, cut arrows and techniques out of the air, appear behind you, flip over your head, fight in mid-air when you use the wire, and punish. Read docs/YASHA.md, entity/yasha/{Yasha,Kurai,Shibai,Yakusha}, client/yasha/Butai, your own yasha's package, docs/MOTION.md 四, docs/api/stage.md, docs/api/combat.md (打ち合い, 乱れ, 決め手).

## Shared layer (lane `yasha` builds it FIRST, within the first hour, commits, reports; lane `dai` starts with its own A/S techniques and adopts the layer when it is in wt/integ)

`entity/yasha/Migaru` (身のこなし), one per Shibai:
- `answer(source, by, amount)` is asked in `Yasha.hurt` BEFORE the damage. If the ExchangeBrain is awake, watching and the blow comes from the front, Migaru stays silent (the brain deflects as today). Otherwise it picks by situation:
  見切り (sway/lean by a hair, afterimage) for close blades; 弾き (sparks; projectiles and jutsu bullets are cut or sent back) ; 飛び退き / 側転 / バク転 (real acrobatics along an arc, never through walls or off the arena) for areas and big techniques; 背後取り (vanish and stand behind the attacker) for blows from behind or right after a whiff; 受け (heavy yasha: take it on the guard, 25 % damage).
- Never invulnerable forever: every answer adds posture (`Midare.add`) to the yasha, and after 3/4/5 answers in a row (phase 1/2/3) there is a real gap of about 24 ticks where blows land. Broken posture, declared openings (`Shibai.open()` = the current move is a punishable recovery) and the 決め手 always land. During other moves (`move != 0`) they have super-armour: 50 % damage, no answer. A- and S-rank techniques of the player cannot be dodged for free: at least 40 % of their damage lands.
- After an answer: chance 35/50/65 % (phase) for a counter: `Shibai.kaeshi(foe, how)` (each yasha has at least three own counters, each with its own clip and telegraph of 6+ ticks so the player can parry it).
- Acrobatics are shared moves with fixed numbers 100–119 so the client treats them the same for all seven: バク転, 側転 左右, 跳び越し (over the head with a twist), 瞬歩 (out/in), 壁・柱蹴り or 空蹴り, 空中戦 (jumps up to a player who is in the air or on the wire, two or three exchanges in mid-air, both fall). Clips: tools/nk/content/clips_yasha_migaru.py (weight, tuck, spotting, landing; arms are vanilla boxes). Client: afterimages, dash lines, dust of the real block, cloth/hair keeps moving. A yasha uses them on its own initiative too (approach, reposition, between patterns), about every 3–5 s, by character: 篠突 glides and turns, never hurries; 大鐘坊 is a mountain that suddenly jumps.
- Kiting is not safe: beyond 9 blocks for 40 ticks they close in or answer with a ranged move of their own.

Numbers (Kurai/Yakusha): 篠突 health 640, attack 9; 大鐘坊 health 980, attack 11 (vanilla caps max health at 1024: what is above it by level or players becomes damage reduction). One blow takes at most 4 % (was 8 %), 決め手 takes half of the current phase instead of the whole phase (Yasha.breakPhase; the phase ends only at its floor). bowTicks 200 → 40: they do not wait. `honki` stays stronger than the first time. Keep `mercy` rules out: they are legends. But every attack keeps a readable telegraph and at least two answers.

`Shibai.ougi(key, rank, ticks)` + client `YashaOugi`: A- and S-rank techniques of a yasha. Shows, like the player's own A/S techniques, eye close-up of the yasha, giant brush title of the technique (S bigger than A, in the yasha's colour), then the technique's cuts in the camera of everybody who is in the fight (CutList on the viewer's own player; skippable with X; respects the camera setting; never while the player must react: cuts cover the wind-up and the aftermath, the dangerous moment itself is played in the normal camera with a clear telegraph; the player cannot be hurt while a cut takes the view away). First person gets its own version (gaze, light, ink).

## Each yasha gets
- 3 A-rank and 2 S-rank techniques of its own (S1 opens phase 2, S2 opens phase 3; then in rotation), each with own body animation, hero model or landscape change, sky, sound, aftermath, exactly to the standard of docs/MOTION.md 四 (A: 3–4 cuts, S: 5–7 cuts, two acts or more). Original names and pictures that belong to this yasha's theme only. The player must be able to survive by skill (say how in docs/YASHA.md 見切り方).
- 3+ counters, 10+ attack patterns, 2+ ranged answers, one mid-air exchange, taunts.
- Fight length for a good player of the right level: 5–8 minutes.

篠突 (rain, silence, iai; never runs): ideas to improve on: the rain of the whole arena becomes blades that fall when he sheathes; a cut that parts rain and cloud so the stars show and the second half of the cloud falls as a wall; walking among eight still reflections in the water of which only one casts ripples; a cut that arrives before its sound.
大鐘坊 (beat, bells, weight): the 108th stroke that empties the sound of the world; a tower of seven bells dropped one per beat as stepping stones and hammers; riding the great bell like a top; the ground as a drum skin that throws everyone on the beat; swallowing the player's technique in the bell and giving it back in rhythm.

## Files
- lane `yasha`: entity/yasha/*.java, client/yasha/*.java (shared) + shino/** ; clips_yasha_migaru.py, clips_yasha_shino.py, sounds yasha.py + yasha_shino.py. NOT HatashijouItem, YashaItems, YashaCommands, YashaInit (director).
- lane `dai`: daishou/** on both sides, clips/sounds of daishoubou. Wishes for shared files go to lane `yasha` through the director.
- Film: python3 tools/dev/yasha_movie.py <out> <id> [--draft] [--part a-b]; add scenes for every new technique, answer and counter. In the end film the whole fight once without --draft.
- Test in play too: a scripted player who only attacks must NOT win; write the numbers you measured (damage per minute, answers, gaps) in your report.
