// Character subsystem test: first-person arms (XR emulation + flat), avatar gallery, animation, sky moods, perf.
// Usage: node tests/char.cjs [arms] [flat] [gallery] [anim] [moods] [perf]   (no args = everything)
const H = require('./lib/harness.cjs');
const want = process.argv.slice(2);
const on = (k) => (want.length === 0 && k !== 'studio') || want.includes(k);

/** In-page helpers (stringified into the page). */
const HELPERS = () => {
  const G = window.__game, g = G.game, T = G.THREE;
  window.__ch = {
    /** Place an emulated controller: grip-space pose from a target-ray position + euler (YXZ, radians). */
    ctrl(side, x, y, z, rx = 0, ry = 0, rz = 0) {
      const c = window.__xrDevice.controllers[side];
      c.position.set(x, y, z);
      const q = new T.Quaternion().setFromEuler(new T.Euler(rx, ry, rz, 'YXZ')); c.quaternion.set(q.x, q.y, q.z, q.w);
    },
    btn(side, id, v) { window.__xrDevice.controllers[side].updateButtonValue(id, v); },
    head(x, y, z, rx = 0, ry = 0) { const d = window.__xrDevice; d.position.set(x, y, z); const q = new T.Quaternion().setFromEuler(new T.Euler(rx, ry, 0, 'YXZ')); d.quaternion.set(q.x, q.y, q.z, q.w); },
    rod(side, on = true) {
      const ap = g.arms.attachPoint(side);
      let r = ap.getObjectByName('test-rod');
      if (!r && on) {
        r = new T.Group(); r.name = 'test-rod';
        const m = new T.Mesh(new T.CylinderGeometry(0.014, 0.016, 0.5, 12), new T.MeshLambertMaterial({ color: 0x8a6a3a }));
        m.rotation.x = Math.PI / 2; m.position.z = -0.13; r.add(m);
        const tip = new T.Mesh(new T.OctahedronGeometry(0.03), new T.MeshLambertMaterial({ color: 0x66ddff, emissive: 0x2288aa }));
        tip.position.z = -0.41; r.add(tip);
        ap.add(r);
      }
      if (r) r.visible = on;
    },
    hideWorldUI() { try { g.ui?.hideMenu?.(); } catch (e) {} },
    info() { const i = g.renderer.info.render; return { calls: i.calls, tris: i.triangles, arms: g.arms.stats?.(), errors: G.errors.slice() }; },
  };
};

H.run('char', async () => {
  // ---------------------------------------------------------------- (1) XR arms
  if (on('arms')) {
    const t = await H.start({ query: 'test&emu=1&mode=sandbox' });
    try {
      await t.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
      await t.eval(HELPERS);
      await t.step(20);
      const st = await t.eval(() => ({ active: window.__magia.arms.active, source: window.__magia.arms.source, xr: window.__magia.rig.isXR }));
      console.log('arms', JSON.stringify(st));
      H.assert(st.xr, 'presenting');
      H.assert(st.active === true, 'arms active after load');
      H.assert(st.source === 'glb', `hands loaded from the GLB files (got ${st.source})`);
      const poses = {
        rest: () => { __ch.head(0, 1.62, 0, -0.5, 0); __ch.ctrl('left', -0.2, 1.05, -0.32, 0.2, 0.15, 0); __ch.ctrl('right', 0.2, 1.05, -0.32, 0.2, -0.15, 0); },
        reach: () => { __ch.head(0, 1.62, 0, -0.25, 0); __ch.ctrl('left', -0.16, 1.32, -0.6, 0.1, 0.1, 0); __ch.ctrl('right', 0.14, 1.4, -0.66, 0.25, -0.1, 0); __ch.btn('right', 'trigger', 1); },
        face: () => { __ch.head(0, 1.62, 0, -0.1, 0); __ch.ctrl('left', -0.22, 1.1, -0.3, 0.2, 0.1, 0); __ch.ctrl('right', 0.1, 1.52, -0.3, 0.9, -0.5, 0.4); __ch.btn('right', 'trigger', 0); __ch.btn('right', 'squeeze', 1); },
        crossed: () => { __ch.head(0, 1.62, 0, -0.45, 0); __ch.ctrl('left', 0.14, 1.22, -0.36, 0.3, -0.5, 0); __ch.ctrl('right', -0.12, 1.16, -0.4, 0.3, 0.5, 0); __ch.btn('left', 'squeeze', 1); __ch.btn('left', 'trigger', 1); },
        palmup: () => { __ch.head(0, 1.62, 0, -0.4, 0); __ch.ctrl('left', -0.2, 1.2, -0.4, 0.2, 0.1, 1.4); __ch.ctrl('right', 0.2, 1.2, -0.4, 0.2, -0.1, -1.4); __ch.btn('left', 'squeeze', 0); __ch.btn('left', 'trigger', 0); __ch.btn('right', 'squeeze', 0); },
        behind: () => { __ch.head(0, 1.62, 0, -0.6, -0.9); __ch.ctrl('left', -0.25, 1.0, -0.2, 0.2, 0, 0); __ch.ctrl('right', 0.3, 0.95, 0.25, -0.2, -2.6, 0); },
      };
      for (const [name, fn] of Object.entries(poses)) {
        await t.eval(`(${fn.toString()})()`);
        await t.step(40);
        if (name === 'reach') await t.eval(() => __ch.rod('right', true));
        if (name === 'palmup') await t.eval(() => { __ch.rod('right', false); window.__magia.arms.setPose('left', 'cast', 1); window.__magia.arms.setPose('right', 'point', 1); });
        if (name === 'palmup') { for (let i = 0; i < 20; i++) { await t.eval(() => { window.__magia.arms.setPose('left', 'cast', 1); window.__magia.arms.setPose('right', 'point', 1); }); await t.step(1); } }
        await t.step(4);
        await t.shot(`char-arms-xr-${name}`);
      }
      const info = await t.eval(() => __ch.info());
      console.log('xr arms info', JSON.stringify(info));
      H.assert(info.errors.length === 0, `no runtime errors: ${info.errors.join(' | ')}`);
    } finally { await t.close(); }
  }

  // ---------------------------------------------------------------- (1b) hand / arm studio: close-ups with a free camera
  if (on('studio')) {
    const t = await H.start({ query: 'test&mode=sandbox' });
    try {
      await t.eval(HELPERS);
      await t.eval(() => {
        const g = window.__magia, T = window.__game.THREE;
        const cam = new T.PerspectiveCamera(40, innerWidth / innerHeight, 0.01, 200);
        g.scene.add(cam);
        window.__studio = {
          pose: { left: null, right: null },
          /** Look at a hand from an offset given in head space (metres). */
          view(side, ox, oy, oz, fov = 40, tx = 0, ty = 0, tz = 0) {
            const hq = g.rig.headQuat, at = g.arms.attachPoint(side).position.clone().add(new T.Vector3(tx, ty, tz).applyQuaternion(hq));
            cam.fov = fov; cam.updateProjectionMatrix();
            cam.position.copy(new T.Vector3(ox, oy, oz).applyQuaternion(hq)).add(at);
            cam.up.set(0, 1, 0); cam.lookAt(at); g.camera = cam;
          },
          eye() { g.camera = g.rig.camera; },
        };
        const orig = g.arms.update.bind(g.arms);
        g.arms.update = (dt) => { for (const s of ['left', 'right']) { const p = window.__studio.pose[s]; if (p) g.arms.setPose(s, p, 1); } orig(dt); };
        try { g.ui?.hideMenu?.(); } catch (e) {}
      });
      const shots = [
        ['eye-hold', null, () => __studio.view('right', -0.22, 0.28, 0.42, 24)],
        ['eye-fist', 'fist', () => __studio.view('right', -0.22, 0.28, 0.42, 24)],
        ['eye-left', null, () => __studio.view('left', 0.22, 0.28, 0.42, 24)],
        ['hold-back', null, () => __studio.view('right', 0.16, 0.1, 0.12, 38)],
        ['hold-palm', null, () => __studio.view('right', -0.2, 0.02, -0.1, 38)],
        ['hold-front', null, () => __studio.view('right', 0.0, 0.05, -0.24, 38)],
        ['arm-side', null, () => __studio.view('right', 0.9, 0.15, 0.25, 40, 0, 0, 0.25)],
        ['arm-back', null, () => __studio.view('right', 0.25, 0.35, 0.95, 40, -0.2, 0, 0.2)],
        ['fist', 'fist', () => __studio.view('right', 0.15, 0.1, -0.12, 38)],
        ['grip', 'grip', () => { __ch.rod('right', true); __studio.view('right', 0.14, 0.12, 0.14, 44); }],
        ['grip-palm', 'grip', () => __studio.view('right', -0.2, 0.0, -0.06, 44)],
        ['point', 'point', () => { __ch.rod('right', false); __studio.view('right', 0.16, 0.12, 0.1, 38); }],
        ['cast', 'cast', () => __studio.view('right', 0.02, 0.14, 0.22, 38)],
        ['cast-palm', 'cast', () => __studio.view('right', -0.16, 0.02, -0.18, 38)],
        ['pinch', 'pinch', () => __studio.view('right', -0.1, 0.12, -0.16, 38)],
        ['draw', 'draw', () => __studio.view('right', -0.18, 0.06, 0.02, 38)],
        ['relax-left', 'relax', () => __studio.view('left', -0.16, 0.1, 0.12, 38)],
        ['flat-nails', 'flat', () => __studio.view('right', 0.1, 0.16, -0.02, 30)],
      ];
      const only = process.env.STUDIO ? process.env.STUDIO.split(',') : null;
      for (const [name, pose, fn] of shots) {
        if (only && !only.includes(name)) continue;
        await t.eval(([p]) => { window.__studio.pose.right = p; window.__studio.pose.left = p; }, [pose]);
        await t.step(30);
        await t.eval(`(${fn.toString()})()`);
        await t.step(2);
        await t.shot(`char-studio-${name}`);
      }
      const errs = await t.errors();
      H.assert(errs.length === 0, `no runtime errors: ${errs.join(' | ')}`);
    } finally { await t.close(); }
  }
  // ---------------------------------------------------------------- (2) flat arms
  if (on('flat')) {
    const t = await H.start({ query: 'test&mode=sandbox' });
    try {
      await t.eval(HELPERS);
      await t.step(30);
      await t.shot('char-arms-flat');
      await t.eval(() => { __game.look(0.3, -0.75); });
      await t.step(30);
      await t.shot('char-arms-flat-down');
      await t.eval(() => { __game.look(0, 0); __game.mouse(0, true); __game.press('KeyQ', true); __ch.rod('left', true); });
      await t.step(30);
      await t.shot('char-arms-flat-cast');
      await t.eval(() => { __game.mouse(0, false); __game.press('KeyQ', false); });
      const info = await t.eval(() => __ch.info());
      console.log('flat arms info', JSON.stringify(info));
      H.assert(info.errors.length === 0, `no runtime errors: ${info.errors.join(' | ')}`);
    } finally { await t.close(); }
  }
});
