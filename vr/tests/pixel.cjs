// Classic-profile pixel identity guard (open-world WP1 and later): renders 4 fixed views of the hub into a
// 640 x 360 WebGLRenderTarget with time frozen and compares the pixels with a baseline captured on the commit
// BEFORE the terrain was split into sections. A view fails when more than 0.1 % of its pixels differ by more
// than 2/255 in any channel.
//   capture:  BASELINE=1 timeout 1200 nice -n 10 node tests/pixel.cjs
//   compare:  timeout 1200 nice -n 10 node tests/pixel.cjs
// Baselines: tests/shots/pixel-<view>.bin (raw RGBA, git-ignored) and a committed gzip copy in
// tests/pixel-baseline/pixel-<view>.bin.gz (used when the raw file is missing). PIXEL_QUALITY (default quest)
// selects the tier; WORLD is forwarded by the harness (the baseline is a classic capture).
// Freeze: `__game.freezeTime(12.5)` when the build has it, plus the same test-only page script on every build
// (time.now pinned to 12.5 and paused, PerfGuard off, grass re-centred at the capture head), so a baseline taken
// on a commit without freezeTime matches a candidate that has it.
const H = require('./lib/harness.cjs');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const W = 640, HGT = 360;
const Q = process.env.PIXEL_QUALITY || 'quest';
const BASELINE = !!process.env.BASELINE;
const COMMITTED = path.join(H.ROOT, 'tests', 'pixel-baseline');
// [name, x, z, yaw, pitch, y (feet height, 0 = on the ground)]
const VIEWS = [
  ['meadow', 0, 10, 0.5, -0.12, 0],
  ['river', 20.5, 1, -1.35, -0.42, 0],
  ['sun', -6, 20, 0.62, 0.05, 0],
  ['aerial', 0, 60, 0, -Math.PI / 4, 60],      // 60 m above the south shore, looking down 45 deg at the plaza
];
const TOL = 2, MAX_FRAC = 0.001;

function rawPath(name) { return path.join(H.SHOTS, `pixel-${name}${Q === 'quest' ? '' : '-' + Q}.bin`); }
function gzPath(name) { return path.join(COMMITTED, `pixel-${name}${Q === 'quest' ? '' : '-' + Q}.bin.gz`); }

function loadBaseline(name) {
  const r = rawPath(name);
  if (fs.existsSync(r)) return fs.readFileSync(r);
  const g = gzPath(name);
  if (fs.existsSync(g)) return zlib.gunzipSync(fs.readFileSync(g));
  return null;
}

H.run('pixel', async () => {
  const t = await H.start({ query: `test&mode=sandbox&quality=${Q}`, width: W, height: HGT });
  try {
    await t.step(1);                                   // manual stepping from here on (stops the realtime loop)
    await t.step(240);                                 // boot transients (mood blend, shade bake, player settle)
    const freeze = await t.eval(() => {
      const G = window.__game, g = G.game;
      const has = typeof G.freezeTime === 'function';
      if (has) G.freezeTime(12.5);
      // the same test-only freeze on every build (the baseline commit has no freezeTime)
      g.time.now = 12.5; g.time.paused = true;
      if (g.perfGuard) g.perfGuard.enabled = false;
      // the player's own hands / arms / held items / HUD are not world visuals: they animate on their own clocks and
      // the first-person arm model arrives asynchronously (procedural gauntlet until the GLB is in), so a capture
      // with them depends on load timing. Switched off through their systems (arms, focus crystal, palm glow, held
      // model) and hidden again right before each capture (belt and braces: the systems re-show what they own).
      if (g.arms && !g.arms.__null) g.arms.visible = false;
      if (g.spells?.handView) g.spells.handView.visible = false;
      window.__pixelHide = () => {
        const hide = (o) => { if (o && o.isObject3D) o.visible = false; };
        for (const s of ['left', 'right']) {
          const hd = g.rig?.hands?.[s];
          if (hd) { hide(hd.root); hide(hd.aimRoot); }
          hide(g.arms?.attach?.[s]); hide(g.arms?.sides?.[s]?.root);
        }
        hide(g.ui?.root);
      };
      for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none';
      return { has, world: new URLSearchParams(location.search).get('world') || 'default' };
    });
    console.log(`quality ${Q}, world ${freeze.world}, freezeTime ${freeze.has ? 'used' : 'absent (page script only)'}`);
    // classic draws the terrain with ONE mesh (one draw call per eye)
    const terr = await t.eval(() => {
      const g = window.__game.game, out = [];
      g.scene.traverse((o) => { if (o.isMesh && o.visible && o.name && o.name.startsWith('terrain')) out.push(o.name); });
      return { meshes: out, sections: g.terrain.sections ? g.terrain.sections.length : null };
    });
    console.log('terrain meshes', JSON.stringify(terr));
    if (freeze.world !== 'open') H.assert(terr.meshes.length === 1, `classic terrain = 1 mesh (${terr.meshes.length})`);

    fs.mkdirSync(H.SHOTS, { recursive: true });
    if (BASELINE) fs.mkdirSync(COMMITTED, { recursive: true });
    const fails = [];
    for (const [name, x, z, yaw, pitch, y] of VIEWS) {
      await t.eval(([x, y, z, yaw, pitch]) => {
        const G = window.__game, g = G.game;
        G.teleport(x, y, z, 0); G.look(yaw, pitch);
        if (g.grass) g.grass._forceRecenter = true;
      }, [x, y, z, yaw, pitch]);
      await t.step(6);                                 // time paused: rig / grass / sky follow the new head only
      const b64 = await t.eval(([W, H]) => {
        const G = window.__game, g = G.game, T = G.THREE, r = g.renderer;
        const rt = new T.WebGLRenderTarget(W, H);
        const cam = g.camera, aspect = cam.aspect;
        cam.aspect = W / H; cam.updateProjectionMatrix();
        window.__pixelHide();
        r.setRenderTarget(rt);
        r.render(g.scene, cam);
        r.setRenderTarget(null);
        cam.aspect = aspect; cam.updateProjectionMatrix();
        const buf = new Uint8Array(W * H * 4);
        r.readRenderTargetPixels(rt, 0, 0, W, H, buf);
        rt.dispose();
        // PNG for eyeballing (rows flipped: GL origin is bottom-left)
        const c = document.createElement('canvas'); c.width = W; c.height = H;
        const ctx = c.getContext('2d'), img = ctx.createImageData(W, H);
        for (let row = 0; row < H; row++) img.data.set(buf.subarray((H - 1 - row) * W * 4, (H - row) * W * 4), row * W * 4);
        ctx.putImageData(img, 0, 0);
        window.__pixelPng = c.toDataURL('image/png');
        let s = '';
        for (let i = 0; i < buf.length; i += 0x8000) s += String.fromCharCode.apply(null, buf.subarray(i, i + 0x8000));
        return btoa(s);
      }, [W, HGT]);
      const px = Buffer.from(b64, 'base64');
      const png = await t.eval(() => window.__pixelPng);
      fs.writeFileSync(path.join(H.SHOTS, `pixel-${name}${BASELINE ? '-base' : ''}.png`), Buffer.from(png.split(',')[1], 'base64'));
      if (BASELINE) {
        fs.writeFileSync(rawPath(name), px);
        fs.writeFileSync(gzPath(name), zlib.gzipSync(px, { level: 9 }));
        console.log(`baseline ${name}: ${px.length} bytes -> ${path.relative(H.ROOT, gzPath(name))}`);
        continue;
      }
      fs.writeFileSync(path.join(H.SHOTS, `pixel-${name}-cand.bin`), px);
      const base = loadBaseline(name);
      H.assert(base && base.length === px.length, `baseline for ${name} exists (run with BASELINE=1 on the reference commit)`);
      let bad = 0, maxD = 0;
      const n = W * HGT;
      for (let i = 0; i < n; i++) {
        let d = 0;
        for (let c = 0; c < 4; c++) { const e = Math.abs(px[i * 4 + c] - base[i * 4 + c]); if (e > d) d = e; }
        if (d > maxD) maxD = d;
        if (d > TOL) bad++;
      }
      const frac = bad / n;
      console.log(`${name}: ${bad} px differ by > ${TOL}/255 (${(frac * 100).toFixed(4)} %), max diff ${maxD}`);
      if (frac > MAX_FRAC) fails.push(`${name} ${(frac * 100).toFixed(3)} %`);
    }
    const errs = await t.errors();
    H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    H.assert(fails.length === 0, `pixel identity: ${fails.join(', ')}`);
  } finally { await t.close(); }
});
