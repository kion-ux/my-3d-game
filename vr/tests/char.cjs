// Character subsystem test: first-person arms (game.arms) in XR emulation and flat mode: controller driven poses,
// attach point, arm severing / restore and a model-provider swap (a re-parented rig with derived finger axes).
// Usage: node tests/char.cjs [arms] [flat] [studio]   (no args = arms + flat; studio = close-up pose shots, STUDIO=a,b)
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
        if (name === 'reach') { await t.eval(() => __ch.rod('right', true)); for (let i = 0; i < 24; i++) { await t.eval(() => window.__magia.arms.setPose('right', 'grip', 1)); await t.step(1); } }
        if (name === 'palmup') await t.eval(() => { __ch.rod('right', false); window.__magia.arms.setPose('left', 'cast', 1); window.__magia.arms.setPose('right', 'point', 1); });
        if (name === 'palmup') { for (let i = 0; i < 20; i++) { await t.eval(() => { window.__magia.arms.setPose('left', 'cast', 1); window.__magia.arms.setPose('right', 'point', 1); }); await t.step(1); } }
        await t.step(4);
        await t.shot(`char-arms-xr-${name}`);
      }
      // ---- severing: stump at a plane through the left forearm, hand + held models hidden, attach point still valid
      await t.eval(`(${poses.reach.toString()})()`);
      await t.eval(() => { __ch.rod('right', false); __ch.btn('left', 'squeeze', 0); __ch.btn('left', 'trigger', 0); __ch.btn('right', 'squeeze', 0); __ch.btn('right', 'trigger', 0); });
      await t.step(30);
      const sev = await t.eval(() => {
        const g = window.__magia, T = window.__game.THREE, a = g.arms.sides.left, B = a.model.bones;
        const E = new T.Vector3().setFromMatrixPosition(B.forearm.matrixWorld), W = new T.Vector3().setFromMatrixPosition(B.wrist.matrixWorld);
        const n = W.clone().sub(E).normalize().add(new T.Vector3(0.25, 0.1, 0)).normalize().negate();      // oblique, normal pointing AWAY from the hand
        const ok = g.arms.sever('left', new T.Plane().setFromNormalAndCoplanarPoint(n, E.clone().lerp(W, 0.62)));
        const miss = g.arms.sever('right', new T.Plane(new T.Vector3(0, 1, 0), 50));
        return { ok, miss, severed: { ...g.arms.severed }, attachVisible: g.arms.attachPoint('left').visible, part: a.severPart, cap: !!a.cap && a.cap.parent === B.forearm };
      });
      console.log('sever', JSON.stringify(sev));
      H.assert(sev.ok === true && sev.severed.left === true && sev.severed.right === false, 'sever(left) cuts the left arm only');
      H.assert(sev.miss === false, 'a plane that misses the arm is rejected');
      H.assert(sev.part === 'forearm' && sev.cap, 'forearm stump with a cap on the forearm bone');
      H.assert(sev.attachVisible === false, 'held models / focus hidden while severed');
      await t.step(6);
      await t.shot('char-arms-xr-sever');
      const res = await t.eval(() => { const g = window.__magia; g.arms.restore('left'); return { severed: g.arms.severed.left, vis: g.arms.attachPoint('left').visible, w: g.arms.sides.left.materials[0].userData.uSever.value.w }; });
      H.assert(res.severed === false && res.vis === true && res.w === -1, 'restore(left)');
      // ---- provider swap: the same model as a HIERARCHICAL rig without finger axes (derived from the rest pose)
      const sw = await t.eval(async () => {
        const g = window.__magia, { BuiltinArmProvider } = await import('/src/char/Arms.js');
        const prov = { id: 'test-hierarchy', async load(ctx) {
          const m = await BuiltinArmProvider.load(ctx);
          for (const s of ['left', 'right']) {
            const a = m[s], B = a.bones; a.root.updateMatrixWorld(true);
            B.upperArm.attach(B.forearm); for (const tw of B.twist) B.forearm.attach(tw.bone); B.forearm.attach(B.cuff); B.forearm.attach(B.wrist);
            delete a.axes; a.source = 'test';
          }
          return m;
        } };
        const ok = await g.arms.setModelProvider(prov);
        const bad = await g.arms.setModelProvider({ id: 'broken', load: async () => ({ left: {}, right: {} }) });
        window.__game.errors.length = 0;                                   // the broken provider reports one error by design
        return { ok, bad, id: g.arms.providerId, active: g.arms.active, stats: g.arms.stats() };
      });
      console.log('provider', JSON.stringify(sw));
      H.assert(sw.ok === true && sw.id === 'test-hierarchy' && sw.active === true, 'setModelProvider swaps the model in place');
      H.assert(sw.bad === false, 'a broken provider is rejected and the current model stays');
      await t.eval(() => { __ch.btn('right', 'squeeze', 1); __ch.btn('right', 'trigger', 1); });
      await t.step(30);
      await t.shot('char-arms-xr-provider');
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
