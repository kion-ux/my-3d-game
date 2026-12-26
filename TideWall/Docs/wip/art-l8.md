# art-l8 (gen_l8.py)
- env: `. scratchpad/work-l8/env.sh`. Geometry complete (all solid). draft: `python gen_l8.py --draft a` -> prev/art-l8/draft_a.png
- next: judge drafts, fix, then full bake `python gen_l8.py > work-l8/full.log` (background), sheets: `--sheets ABC`, gen_defs, contract note.
- 06:02 drafts + poses judged OK, FBX exported once (final UVs come from the bake run). FULL BAKE running: work-l8/full.log (does bake body+mag, JSON, FBX, sheets A B C). If cut off: `python gen_l8.py --only mag --no-export` / `--no-bake`, then `--sheets ABC`.
- after: copy sheets to prev/art-l8 (already there), gen_defs, contract_changes line (MI_Arc_Glow, gauge UV, MagEmpty).
