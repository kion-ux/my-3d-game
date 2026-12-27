# CHIKEI.md: the land of the shinobi (terrain for the grapple thread 鉤糸)

Client (12-27): 「高低差がある地形など、山や山脈など、忍者の鉤糸が爽快感で使えるような地形で。やりすぎない」
= height differences, mountains, mountain ranges where the grapple thread is a joy, WITHOUT overdoing it. The last words are as important as the first.

## What the player gets
1. World type 「忍びの国」 (`ninkai:shinobi_no_kuni`): a WorldPreset in the "world type" button of the create-world screen (tag minecraft:normal), also usable as `level-type` on servers. Preselected in the create-world screen (config `world.preselect`, default on; only the initial selection, the player can change it; never touches existing worlds). Name and one-line description in ja/en.
2. Ordinary worlds (existing ones, other world types): only small additions through biome modifiers: giant cedars and single crags in windswept/taiga/old-growth/meadow-edge biomes, rare enough that a forest stays a forest (config switch).

## The land (numbers follow the thread: reach 48, it looks upwards, max 40 blocks/s)
- Keep the vanilla biome source (`multi_noise`, preset overworld), sea level 63, height -64..320, vanilla caves, ores, surface rules as the base, so every vanilla structure, our villages and other mods' biome modifiers keep working. Own `noise_settings` = vanilla overworld with our own DensityFunction type(s) in the terrain part (`dev.kiso.ninkai.world.chikei`): Java functions registered in Registries.DENSITY_FUNCTION_TYPE, sampled per column and cached (FlatCache/Cache2D), deterministic from the world seed.
- 山脈 (ranges): long wandering ridge lines with real peaks and saddles, relief 60-120 above the valley floor, ridge to ridge 120-220 blocks. Every range has a pass (峠) within ~300 blocks that a horse can walk.
- 谷 (gorges): 24-44 wide, 30-60 deep, a stream on the floor, broken ledges at 3-4 heights on both walls, bends every 60-120 blocks, the walls lean so that one wall is always within the reach of the thread. They run between ranges and end in open basins.
- 岩峰 (rock needles): groups of 5-11, each 10-22 thick and 35-75 high, 18-34 apart (never the same height next to each other), pines and grass on top, narrower feet, strata bands. Rare: one group per ~1000 blocks.
- 岩の鼻・岩門: overhanging noses and a natural arch now and then: something to swing under.
- 大杉 (giant cedars): 24-38 high, trunk 2x2 to 3x3, strong side branches at 10/16/22 that carry the thread, in loose rows along slopes and streams 14-26 apart (a flight path), with moss, dead branches, shimenawa on one in ~40.
- 盆地と平地 (basins and plains): AT LEAST 55 % of the land area stays as gentle as vanilla (slope under ~20° over 16 blocks): room for villages, building, farming. The start is always gentle ground with a range in sight (150-450 blocks away).
- NOT wanted: floating islands, spikes everywhere, walls without a way up, holes you cannot see, terrain that looks like noise. Someone who has not learned the thread (level 5) must be able to travel everywhere on foot.
- Look: strata of stone/andesite/tuff with moss and hanging roots on ledges, scree at the feet, waterfalls from side valleys into gorges (feature), snow above ~190, valley mist at dawn (client: soft low fog sheets in basins below the ridge line, 04:30-07:30, config) if time allows.

## Prove it with numbers (a headless tool, `tools/dev/chikei_probe`, run on the dev server or in a unit main, < 60 s per run, 3 seeds)
- Share of gentle land >= 55 %; walkable path between random gentle points <= 2.2x the straight distance in 90 % of cases.
- 糸の道: on lines through ranges and gorges, from points 10-40 above the floor flying along: a hold within 48 blocks and 10-60° above the view exists at >= 85 % of samples every 12 blocks; longest gap <= 40 blocks.
- Our villages/towns/camps (Settlements, ikazuchi etc.) and vanilla villages still find sites: count per 4000x4000 blocks not below 80 % of the vanilla-noise count.
- Chunk generation time <= 1.3x vanilla (same machine, same seeds, single thread, 400 chunks).

## Prove it with pictures
- Height map + hillshade 2048x2048 of 3 seeds next to vanilla (own small PNG writer in the tool), then real client: (1) spawn view with the range, (2) gorge, (3) needles, (4) cedar row, (5) village in a basin: sheets/chikei/.
- Film `work/p-chikei/mv/ito_no_michi.mp4`, 720p60 with sound, 35-45 s: one continuous thread flight, third person then first person: from a cedar row into a gorge, under an arch, around a needle, over a ridge with the wide view opening, dive, glide with the cloak, land with a roll. Scripted input through the normal dev script (C, Space, view turns), not a faked camera. If the thread itself feels bad somewhere (chooses a silly hold, sticks at ledges, no lift at the end of a swing), fix it in client/input/move/WireEngine and mobility/wire and say so.

## Order
probe tool + density function -> hillshade -> tune -> preset + screen -> cedars, needles' tops, waterfalls, strata -> villages check -> flight tuning + film -> small additions for ordinary worlds -> docs (docs/CHIKEI.md in Japanese: what, numbers, how to make a server with it). Commit after every step.
