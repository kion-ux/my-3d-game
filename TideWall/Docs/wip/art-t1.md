# art-t1 (T1 SWALLOW + V4 VORTEX, Tools/Blender/gen_t1.py)
- env: source scratchpad/work-art-t1/env.sh ; python gen_t1.py --only t1|v4 --preview
- 05:50 brief read, design fixed: straight build in upright coords (gen_blades style), then bend(); 3 hex fuller cells = 3 charges; ceramic spine rail to z=47; sheath with 3 windows, swallow-tail fork; V4 = octagon yoke ring (7 cm high, 6.1 wide) round a 4.84 cm sphere with spiral slits
- 06:05 geometry + materials approved in previews (t1geo_sheet, v4pv_sheet). FINAL bakes running: work-art-t1/v4full.log, t1full.log. Next: python gen_t1.py --sheet (re-imports FBX), gen_defs.py, reimport check.
- 06:15 fit.py: no overlaps (seated sword/sheath, lever 0-95 deg, pin). Both FINAL bakes restarted (v4full.log, t1full.log); afterwards: python gen_t1.py --sheet
