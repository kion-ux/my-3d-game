// Avatars test + visual QA (game.avatars, CONTRACTS section 14): loads every preset, checks the API, bake() counts
// and timing, sever(), LOD switching, dispose (no leaks), and saves tests/shots/avatars-*.png:
//   lineup, face close-ups (front + 3/4) per preset, hands, walk / run / cast sequence, expressions, LOD comparison,
//   sever, first-person arms.
// Usage: node tests/avatars.cjs [quick]      (quick: API checks + lineup only)
const H = require('./lib/harness.cjs');
const quick = process.argv.includes('quick');

const HELPERS = () => {
  const G = window.__game, g = G.game, T = G.THREE;
  for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none';
  const cam = new T.PerspectiveCamera(30, innerWidth / innerHeight, 0.05, 600);
  const gameCam = g.camera;
  const p0 = g.player.position.clone();
  window.__av = {
    list: [], cam, gameCam,
    ground(x, z) { return g.terrain.heightAt(x, z); },
    /** Create an avatar at offset (dx, dz) from the player start, facing yaw. */
    make(preset, dx, dz, yaw = 0, opts = {}) {
      const a = g.avatars.create({ preset, ...opts });
      const x = p0.x + dx, z = p0.z + dz;
      a.setTransform(new T.Vector3(x, this.ground(x, z), z), yaw);
      this.list.push(a);
      return a;
    },
    clear() { for (const a of this.list) a.dispose(); this.list.length = 0; },
    studio(on) { g.camera = on ? cam : gameCam; },
    /** Camera relative to an avatar: position offset + look-at offset (avatar space: +z = in front of the avatar). */
    view(a, px, py, pz, tx, ty, tz, fov = 30) {
      const s = Math.sin(a.yaw), c = Math.cos(a.yaw);
      const w = (x, y, z) => new T.Vector3(a.pos.x + c * x - s * z * -1 * -1, a.pos.y + y, a.pos.z - s * x * -1 * -1 - c * z);
      // avatar forward = (-sin yaw, 0, -cos yaw), right = (cos yaw, 0, -sin yaw)
      const W = (x, y, z) => new T.Vector3(a.pos.x + c * x - s * z, a.pos.y + y, a.pos.z - s * x - c * z);
      void w;
      cam.fov = fov; cam.updateProjectionMatrix();
      cam.position.copy(W(px, py, pz)); cam.lookAt(W(tx, ty, tz)); cam.updateMatrixWorld(true);
    },
    mem() { const m = g.renderer.info.memory; return { geometries: m.geometries, textures: m.textures }; },
  };
};

H.run('avatars', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  const shot = async (name) => { await t.step(2); await t.page.waitForTimeout(120); await t.shot(`avatars-${name}`); };
  try {
    await t.step(20);
    await t.eval(HELPERS);
    // ---------------------------------------------------------------- presets + API
    const presets = await t.eval(() => window.__game.game.avatars.presets.map((p) => ({ id: p.id, name: p.name, gender: p.gender, age: p.age })));
    console.log('presets', presets.map((p) => p.id).join(' '));
    H.assert(presets.length >= 9, 'at least 9 presets (8 rivals + apprentice)');
    const api = await t.eval(async () => {
      const g = window.__game.game, A = window.__av;
      const a = A.make('apprentice', 0, -3, 0);
      const before = { loaded: a.loaded, hasRoot: !!a.root && a.root.parent === g.scene, placeholder: !!a.placeholder, assetReady: a.asset.state === 'ready' };
      const need = ['setTransform', 'setVelocity', 'lookAt', 'setHead', 'setHandTargets', 'setFingerPose', 'attach', 'gesture', 'handWorld', 'expression', 'hit', 'die', 'respawn', 'setTint', 'setVisible', 'dispose', 'partAt', 'partBounds', 'bake', 'sever'];
      const missing = need.filter((n) => typeof a[n] !== 'function');
      await a.ready;
      return { before, missing, loaded: a.loaded, parts: a.PARTS.length, severed: a.severed instanceof Set, ready: a.ready instanceof Promise };
    });
    console.log('api', JSON.stringify(api));
    H.assert(api.missing.length === 0, `API complete (missing ${api.missing})`);
    // usable at once: a placeholder while the preset loads, the real model at once when it is already loaded
    H.assert(api.before.hasRoot && (api.before.assetReady ? api.before.loaded && !api.before.placeholder : api.before.placeholder && !api.before.loaded), 'usable at once (placeholder, or built at once when loaded)');
    await t.eval(() => window.__av.clear());

    // ---------------------------------------------------------------- asset lifecycle: reuse, sync build, retry, LOD2 clock
    const life = await t.eval(async () => {
      const G = window.__game, g = G.game, A = window.__av, out = {};
      const ids = g.avatars.presets.map((p) => p.id).filter((id) => id !== 'apprentice' && !g.avatars._assets.has(id));
      // a preset that is not in use any more stays loaded for a while: the next round's rival is built at once
      const a1 = A.make(ids[0], 0, -3, 0); await a1.ready;
      const asset1 = a1.asset; a1.dispose(); A.list.length = 0; G.step(70, 1 / 72);
      const a2 = A.make(ids[0], 0, -3, 0);
      out.reuse = { sameAsset: a2.asset === asset1, state: asset1.state, loadedAtCreate: a2.loaded, placeholder: !!a2.placeholder };
      // LOD2 avatars pose every other frame but their clock runs at real speed
      a2.lodForced = 2; G.step(4, 1 / 72);
      const t0 = a2.time; G.step(72, 1 / 72);
      out.lod2 = { lod: a2.lod, dt: +(a2.time - t0).toFixed(3) };
      A.clear();
      // a preset whose download fails once is fetched again after a cooldown
      const bad = ids[1], f0 = window.fetch;
      window.fetch = function (input, init) { const u = String((input && input.url) || input); if (u.includes(`${bad}.glb`)) return Promise.reject(new TypeError('test: network down')); return f0.call(this, input, init); };
      const b = A.make(bad, 1, -3, 0); await b.ready;
      out.failed = { loaded: b.loaded, state: b.asset.state };
      window.fetch = f0;
      await new Promise((r) => setTimeout(r, 5300));
      G.step(130, 1 / 72);
      await b.ready; for (let q = 0; q < 100 && !b.loaded; q++) { await new Promise((r) => setTimeout(r, 50)); G.step(1, 1 / 72); }
      out.retried = { loaded: b.loaded, state: b.asset.state, placeholder: !!b.placeholder };
      A.clear();
      return out;
    });
    console.log('lifecycle', JSON.stringify(life));
    H.assert(life.reuse.sameAsset && life.reuse.state === 'ready' && life.reuse.loadedAtCreate && !life.reuse.placeholder, 'an idle preset is reused and the avatar is built at once');
    H.assert(life.lod2.lod === 2 && Math.abs(life.lod2.dt - 1) < 0.05, `LOD2 clock runs at real speed (${life.lod2.dt} s in 1 s)`);
    H.assert(life.failed.loaded === false && life.failed.state === 'error', 'a failed download leaves the placeholder');
    H.assert(life.retried.loaded && life.retried.state === 'ready' && !life.retried.placeholder, 'a failed preset is loaded again after a cooldown');
    H.assert(api.loaded && api.parts === 17 && api.severed && api.ready, 'loaded, PARTS, severed, ready');
    await t.eval(() => window.__av.clear());

    // ---------------------------------------------------------------- every preset loads; line-up
    const load = await t.eval(async () => {
      const g = window.__game.game, A = window.__av, ids = g.avatars.presets.map((p) => p.id);
      await g.avatars.preload(ids, true);
      ids.forEach((id, i) => A.make(id, (i - (ids.length - 1) / 2) * 0.82, -4.2, 0, { lod: 0 }));
      await Promise.all(A.list.map((a) => a.ready));
      return A.list.map((a) => ({ id: a.id, loaded: a.loaded, h: +(a.preset.height * a.scale).toFixed(2) }));
    });
    console.log('loaded', JSON.stringify(load));
    H.assert(load.every((a) => a.loaded), 'every preset loads');
    await t.page.waitForTimeout(1500);
    await t.step(10);
    await t.page.waitForTimeout(600);
    const lodState = await t.eval(() => window.__av.list.map((a) => a.lod));
    H.assert(lodState.every((l) => l === 0), `forced LOD0 after textures loaded (${lodState})`);
    await t.eval(() => { const A = window.__av; A.studio(true); A.view(A.list[4], 0, 1.1, 7.4, 0, 0.92, 0, 36); });
    await shot('lineup');
    await t.eval(() => { const A = window.__av; A.view(A.list[4], 3.6, 1.3, 5.6, 0, 0.95, 0, 36); });
    await shot('lineup-34');
    const lineStats = await t.eval(() => ({ ...window.__game.game.avatars.stats() }));
    console.log('lineup stats (9 forced LOD0)', JSON.stringify(lineStats));
    // the dismemberment piece programs are compiled ahead of the first cut (sever.prewarm from avatars.update)
    const warm = await t.eval(() => {
      const g = window.__game.game, av = g.avatars, fl = g.sever?.flesh;
      const out = { warmed: { ...av._warmed }, hasSever: !!(fl && fl.batches), inBatches: 0, compiled: 0 };
      if (out.hasSever) for (const a of av._assets.values()) for (const list of Object.values(a.pieceMaterials || {})) for (const m of list) {
        if (fl.batches.has(m)) { out.inBatches++; if (g.renderer.properties.get(m).currentProgram) out.compiled++; }
      }
      return out;
    });
    console.log('piece prewarm', JSON.stringify(warm));
    if (warm.hasSever) H.assert(warm.warmed.lod && warm.warmed.lod0 && warm.inBatches >= 5 && warm.compiled === warm.inBatches, `piece materials prewarmed before the first cut (${JSON.stringify(warm)})`);
    else console.log('SKIP piece prewarm check: sever is a stub');

    if (!quick) {
      // -------------------------------------------------------------- faces: front + 3/4, with the look-at on the camera
      for (let i = 0; i < presets.length; i++) {
        await t.eval((i) => {
          const A = window.__av, a = A.list[i], e = a.preset.eyeHeight * a.scale;
          A.list.forEach((o) => o.setVisible(o === a));              // one at a time: the software renderer is slow
          A.view(a, 0, e - 0.01, 0.56, 0, e - 0.035, 0, 30);
          a.lookAt(A.cam.position);
          window.__game.step(12, 1 / 36);
        }, i);
        await shot(`face-${presets[i].id}`);
        await t.eval((i) => {
          const A = window.__av, a = A.list[i], e = a.preset.eyeHeight * a.scale;
          A.view(a, 0.36, e + 0.01, 0.46, 0, e - 0.035, 0, 30);
          for (let k = 0; k < 10; k++) { a.lookAt(A.cam.position); window.__game.step(1, 1 / 36); }
        }, i);
        await shot(`face34-${presets[i].id}`);
      }
      // -------------------------------------------------------------- hands close-up + expressions
      await t.eval(() => { const A = window.__av, a = A.list[8]; A.list.forEach((o) => o.setVisible(o === a)); A.view(a, 0.75, 0.82, 0.55, 0.3, 0.8, 0.02, 26); });
      await shot('hands');
      const exprs = ['smile', 'angry', 'pain', 'shout', 'blink'];
      for (const ex of exprs) {
        await t.eval((ex) => {
          const A = window.__av, a = A.list[6], e = a.preset.eyeHeight * a.scale;
          A.view(a, 0.1, e, 0.5, 0, e - 0.035, 0, 30);
          A.list.forEach((o) => o.setVisible(o === a));
          a.expression('neutral'); a.expression(ex, 1);
          for (let k = 0; k < 12; k++) { a.expression(ex, 1); a.lookAt(A.cam.position); window.__game.step(1, 1 / 72); }
        }, ex);
        await shot(`expr-${ex}`);
      }
      await t.eval(() => window.__av.list[6].expression('neutral'));
    }
    await t.eval(() => window.__av.clear());

    // ---------------------------------------------------------------- motion: walk / run / strafe / cast / ward, hand IK
    const motion = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, A = window.__av;
      const a = A.make('verna', 0, -5, 0, { lod: 0 });
      await a.ready;
      for (let k = 0; k < 120 && a.asset.lod0State !== 'ready'; k++) await new Promise((r) => setTimeout(r, 50));
      G.step(5, 1 / 72);
      const out = {};
      const p = a.pos.clone(), v = new T.Vector3();
      const run = (frames, vx, vz, each) => {
        for (let i = 0; i < frames; i++) {
          v.set(vx, 0, vz); p.addScaledVector(v, 1 / 72); p.y = A.ground(p.x, p.z);
          a.setTransform(p, a.yaw); a.setVelocity(v);
          A.view(a, 1.9, 1.05, 2.9, 0, 0.9, 0, 34);                  // keep it on screen (off-screen avatars are not posed)
          if (each) each(i);
          G.step(1, 1 / 72);
        }
      };
      window.__run = run; window.__a = a;
      // foot sliding: world displacement of a planted foot while walking (should stay small)
      const foot = new T.Vector3(), last = new T.Vector3(); let slide = 0, n = 0, planted = 0;
      run(40, 0, -1.35);
      for (let i = 0; i < 80; i++) {
        run(1, 0, -1.35);
        a._ensureWorld();
        let low = null, lowY = 1e9;
        for (const s of ['left', 'right']) { const b = a.bones[a.asset.side[s].iFoot]; foot.setFromMatrixPosition(b.matrixWorld); if (foot.y - A.ground(foot.x, foot.z) < lowY) { lowY = foot.y - A.ground(foot.x, foot.z); low = s; } }
        const b = a.bones[a.asset.side[low].iFoot]; foot.setFromMatrixPosition(b.matrixWorld);
        if (planted === low) { slide += Math.hypot(foot.x - last.x, foot.z - last.z); n++; }
        planted = low; last.copy(foot);
      }
      out.walkSlidePerFrame = +(slide / Math.max(1, n) * 1000).toFixed(2);     // mm per frame (walk speed = 18.75 mm per frame)
      return out;
    });
    console.log('motion', JSON.stringify(motion));
    H.assert(motion.walkSlidePerFrame < 9, `planted foot slides less than half the walking speed (${motion.walkSlidePerFrame} mm/frame)`);
    if (!quick) {
      for (const [name, frames, vx, vz] of [['walk-1', 20, 0, -1.35], ['walk-2', 20, 0, -1.35], ['walk-3', 20, 0, -1.35], ['run-1', 44, 0, -4.4], ['run-2', 12, 0, -4.4], ['strafe', 40, 2.2, -0.4], ['back', 40, 0, 1.2]]) {
        await t.eval(([frames, vx, vz]) => { const A = window.__av, a = window.__a; window.__run(frames, vx, vz); A.view(a, 1.9, 1.05, 2.9, 0, 0.9, 0, 34); }, [frames, vx, vz]);
        await shot(name);
      }
      // stop, then gestures
      await t.eval(() => { window.__run(36, 0, 0); });
      for (const [gname, frames] of [['cast', 34], ['ward', 40], ['swing', 26], ['throw', 30]]) {
        await t.eval(([gname, frames]) => {
          const G = window.__game, T = G.THREE, A = window.__av, a = window.__a;
          a.gesture(gname, { dir: new T.Vector3(-Math.sin(a.yaw), 0.1, -Math.cos(a.yaw)), power: 1 });
          window.__run(frames, 0, 0);
          A.view(a, 1.5, 1.25, 2.4, 0, 1.05, 0, 34);
        }, [gname, frames]);
        await shot(`gesture-${gname}`);
        await t.eval(() => window.__run(30, 0, 0));
      }
      // explicit hand targets (two-bone IK) + grip pose + attached item
      const ik = await t.eval(() => {
        const G = window.__game, T = G.THREE, A = window.__av, a = window.__a;
        const fwd = new T.Vector3(-Math.sin(a.yaw), 0, -Math.cos(a.yaw)), right = new T.Vector3(Math.cos(a.yaw), 0, -Math.sin(a.yaw));
        const R = { pos: a.pos.clone().addScaledVector(fwd, 0.42).addScaledVector(right, 0.2).setY(a.pos.y + 1.32), quat: new T.Quaternion().setFromEuler(new T.Euler(0.25, a.yaw, 0, 'YXZ')) };
        const L = { pos: a.pos.clone().addScaledVector(fwd, 0.3).addScaledVector(right, -0.24).setY(a.pos.y + 1.12), quat: new T.Quaternion().setFromEuler(new T.Euler(0.1, a.yaw + 0.3, 0, 'YXZ')) };
        const rod = new T.Mesh(new T.CylinderGeometry(0.012, 0.014, 0.6, 10), new T.MeshLambertMaterial({ color: 0x8a6a3a }));
        rod.rotation.x = Math.PI / 2; rod.position.z = -0.12;
        a.attach('left', rod);
        a.setFingerPose('left', 'grip', 1); a.setFingerPose('right', 'cast', 1);
        for (let i = 0; i < 40; i++) { a.setHandTargets(L, R); G.step(1, 1 / 72); }
        const hp = new T.Vector3(), hq = new T.Quaternion();
        a.handWorld('right', hp, hq);
        const err = hp.distanceTo(R.pos), aim = new T.Vector3(0, 0, -1).applyQuaternion(hq), want = new T.Vector3(0, 0, -1).applyQuaternion(R.quat);
        A.view(a, 1.3, 1.3, 2.0, 0, 1.12, 0.1, 34);
        window.__ikT = { L, R };
        return { err: +err.toFixed(4), aimDot: +aim.dot(want).toFixed(3) };
      });
      console.log('hand IK', JSON.stringify(ik));
      H.assert(ik.err < 0.03, `IK reaches the hand target (${ik.err} m)`);
      H.assert(ik.aimDot > 0.9, `handWorld orientation matches the target convention (${ik.aimDot})`);
      await shot('hand-ik');
      await t.eval(() => { window.__a.setHandTargets(null, null); window.__a.setFingerPose('left', 'relax', 1); window.__a.setFingerPose('right', 'relax', 1); window.__run(30, 0, 0); });
    }

    // ---------------------------------------------------------------- bake + parts + sever
    const cut = await t.eval(() => {
      const G = window.__game, T = G.THREE, A = window.__av, a = window.__a;
      const out = {};
      const check = (b) => { let bad = 0; for (let i = 0; i < b.positions.length; i++) if (!Number.isFinite(b.positions[i])) bad++; let maxI = 0; for (let i = 0; i < b.indices.length; i++) if (b.indices[i] > maxI) maxI = b.indices[i]; return { n: b.positions.length / 3, tris: b.indices.length / 3, bad, maxI, groups: b.groups.length, mats: b.materials.length, parts: b.parts.length, uvs: b.uvs.length / 2, normals: b.normals.length / 3 }; };
      a.bake();
      let t0 = performance.now(); let b; for (let i = 0; i < 5; i++) b = a.bake(); out.bake0ms = +((performance.now() - t0) / 5).toFixed(2);
      out.bake0 = check(b);
      // world-space check: the baked head top must be near the avatar's head
      let top = -1e9; for (let i = 1; i < b.positions.length; i += 3) if (b.positions[i] > top) top = b.positions[i];
      out.topErr = +Math.abs(top - (a.pos.y + a.preset.height * a.scale)).toFixed(3);
      a.lodForced = 1; G.step(2, 1 / 72);
      a.bake(); t0 = performance.now(); for (let i = 0; i < 5; i++) b = a.bake(); out.bake1ms = +((performance.now() - t0) / 5).toFixed(2);
      out.bake1 = check(b);
      a.lodForced = 0; G.step(2, 1 / 72);
      // parts
      const sph = new T.Sphere();
      out.bounds = {};
      for (const p of ['head', 'chest', 'forearmL', 'handR', 'shinL']) { a.partBounds(p, sph); out.bounds[p] = [+(sph.center.y - a.pos.y).toFixed(2), +sph.radius.toFixed(2)]; }
      a.partBounds('head', sph); out.partAtHead = a.partAt(sph.center);
      a.partBounds('forearmL', sph); out.partAtArm = a.partAt(sph.center);
      out.partAtFar = a.partAt(new T.Vector3(a.pos.x + 5, a.pos.y, a.pos.z));
      // sever the left forearm with a plane through its middle, perpendicular to the bone
      a._ensureWorld();
      const S = a.asset.side.left, e = new T.Vector3().setFromMatrixPosition(a.bones[S.iFore].matrixWorld), w = new T.Vector3().setFromMatrixPosition(a.bones[S.iHand].matrixWorld);
      const n = w.clone().sub(e).normalize(), mid = e.clone().lerp(w, 0.45);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, mid);
      const before = a.bake().indices.length;
      out.sever = a.sever('forearmL', plane);
      out.severed = [...a.severed];
      out.again = a.sever('handL', new T.Plane().setFromNormalAndCoplanarPoint(n, e.clone().lerp(w, 0.9)));     // beyond the stump: nothing left to cut
      out.stump = !!a._stumps[0];
      out.afterIdx = a.bake().indices.length < before;
      out.invalid = a.sever('chest', plane);
      // right leg at the shin, head stays
      const S2 = a.asset.side.right, k = new T.Vector3().setFromMatrixPosition(a.bones[S2.iLeg].matrixWorld), f = new T.Vector3().setFromMatrixPosition(a.bones[S2.iFoot].matrixWorld);
      out.severLeg = a.sever('shinR', new T.Plane().setFromNormalAndCoplanarPoint(f.clone().sub(k).normalize(), k.clone().lerp(f, 0.4)));
      out.severed2 = [...a.severed];
      A.view(a, 1.2, 1.2, 2.3, 0, 0.95, 0, 34);
      return out;
    });
    console.log('bake/sever', JSON.stringify(cut));
    H.assert(cut.bake0.bad === 0 && cut.bake0.maxI < cut.bake0.n && cut.bake0.groups === 4 && cut.bake0.mats === 4 && cut.bake0.parts === cut.bake0.n && cut.bake0.uvs === cut.bake0.n && cut.bake0.normals === cut.bake0.n, 'LOD0 bake is consistent');
    H.assert(cut.bake1.bad === 0 && cut.bake1.groups === 1 && cut.bake1.n < 6000, 'LOD1 bake is consistent');
    H.assert(cut.topErr < 0.08, `bake is in world space (${cut.topErr})`);
    H.assert(cut.bake0ms < 25 && cut.bake1ms < 8, `bake takes a few ms (${cut.bake0ms} / ${cut.bake1ms})`);
    H.assert(cut.partAtHead === 'head' && cut.partAtArm === 'forearmL' && cut.partAtFar === null, `partAt (${cut.partAtHead}, ${cut.partAtArm}, ${cut.partAtFar})`);
    H.assert(cut.sever === true && cut.severed.includes('forearmL') && cut.severed.includes('handL') && !cut.severed.includes('upperArmL'), `sever forearm (${cut.severed})`);
    H.assert(cut.again === false && cut.invalid === false && cut.stump && cut.afterIdx, 'sever edge cases, stump cap, bake without the lost limb');
    H.assert(cut.severLeg === true && cut.severed2.includes('shinR') && cut.severed2.includes('footR'), 'sever shin');
    await shot('sever');
    // head off, then death + respawn
    const death = await t.eval(() => {
      const G = window.__game, T = G.THREE, A = window.__av, a = window.__a, out = {};
      const sph = new T.Sphere(); a.partBounds('neck', sph);
      out.head = a.sever('head', new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.1, 1, 0).normalize(), sph.center));
      G.step(3, 1 / 72);
      return out;
    });
    H.assert(death.head === true, 'sever head');
    await shot('sever-head');
    const resp = await t.eval(() => {
      const G = window.__game, T = G.THREE, A = window.__av, a = window.__a, out = {};
      a.respawn(); out.severedAfterRespawn = a.severed.size;
      a.hit(new T.Vector3(0, 0, 1), 1); G.step(6, 1 / 72);
      a.die({ dir: new T.Vector3(0.3, 0, 1) });
      A.view(a, 2.0, 1.4, 3.0, 0, 0.4, 0, 34);
      G.step(36, 1 / 36);
      return out;
    });
    await shot('death');
    const resp2 = await t.eval(() => {
      const G = window.__game, a = window.__a, out = {};
      G.step(66, 1 / 25); out.fadedOut = a.root.visible === false;
      a.respawn(); G.step(3, 1 / 72); out.back = a.root.visible === true && a.fade === 1;
      return out;
    });
    console.log('death/respawn', JSON.stringify({ ...resp, ...resp2 }));
    H.assert(resp.severedAfterRespawn === 0 && resp2.fadedOut && resp2.back, 'die dissolves, respawn restores');
    await t.eval(() => window.__av.clear());

    // ---------------------------------------------------------------- the local player's hidden body (lethal cut)
    const local = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, A = window.__av, out = {};
      const a = g.avatars.create({ preset: 'apprentice', name: '', lod: 0, local: true }); A.list.push(a);
      a.setVisible(false);
      await a.ready;
      for (let k = 0; k < 120 && a.asset.lod0State !== 'ready'; k++) await new Promise((r) => setTimeout(r, 50));
      G.step(10, 1 / 72);
      out.hiddenStats = { ...g.avatars.stats() };
      out.rootVisible = a.root.visible;
      const p = g.player.position.clone(); p.x += 1.5; p.z -= 2; p.y = A.ground(p.x, p.z);
      a.respawn?.(); a.setTransform(p, 0.7); a.setVisible(true); out.posed = g.avatars.pose?.(a);
      const b = a.bake();
      let top = -1e9, cx = 0, cz = 0; const n = b.positions.length / 3;
      for (let i = 0; i < n; i++) { cx += b.positions[i * 3]; cz += b.positions[i * 3 + 2]; if (b.positions[i * 3 + 1] > top) top = b.positions[i * 3 + 1]; }
      out.n = n; out.groups = b.groups.length; out.topErr = +Math.abs(top - (p.y + a.preset.height * a.scale)).toFixed(3);
      out.centreErr = +Math.hypot(cx / n - p.x, cz / n - p.z).toFixed(3);
      // arms hang down in the baked pose (wrist well below the shoulder), i.e. not the bind A-pose
      a._ensureWorld();
      const S = a.asset.side.left, sh = new T.Vector3().setFromMatrixPosition(a.bones[S.iArm].matrixWorld), wr = new T.Vector3().setFromMatrixPosition(a.bones[S.iHand].matrixWorld);
      out.armDrop = +(sh.y - wr.y).toFixed(2); out.armSide = +Math.hypot(sh.x - wr.x, sh.z - wr.z).toFixed(2);
      a.setVisible(false); G.step(2, 1 / 72);
      return out;
    });
    console.log('local body', JSON.stringify(local));
    H.assert(local.hiddenStats.drawCalls === 0 && local.hiddenStats.lod0 === 0 && local.rootVisible === false, 'hidden local avatar draws nothing and takes no LOD0 slot');
    H.assert(local.posed === true && local.groups === 4 && local.n > 9000, `hidden local avatar bakes at LOD0 (${local.n} verts, ${local.groups} groups)`);
    H.assert(local.topErr < 0.08 && local.centreErr < 0.12 && local.armDrop > 0.4, `baked standing pose is placed correctly (${local.topErr}, ${local.centreErr}, drop ${local.armDrop})`);
    await t.eval(() => window.__av.clear());

    // ---------------------------------------------------------------- LOD switching with hysteresis + comparison shot
    const lod = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, A = window.__av, out = { seq: [] };
      A.studio(false);
      const cp = new T.Vector3().setFromMatrixPosition(g.camera.matrixWorld);
      const dir = new T.Vector3(0, 0, -1).applyQuaternion(g.camera.getWorldQuaternion(new T.Quaternion())); dir.y = 0; dir.normalize();
      const a = g.avatars.create({ preset: 'iska' }); A.list.push(a);
      await a.ready;
      const at = (d) => { const p = cp.clone().addScaledVector(dir, d); p.y = A.ground(p.x, p.z); a.setTransform(p, 0); G.step(3, 1 / 72); return a.lod; };
      at(3);
      for (let k = 0; k < 160 && a.asset.lod0State !== 'ready'; k++) await new Promise((r) => setTimeout(r, 50));
      out.lod0State = a.asset.lod0State; G.step(3, 1 / 72);
      for (const d of [3, 6.6, 8, 6.6, 5, 12, 18, 21, 18, 15]) out.seq.push([d, at(d)]);
      // max 4 LOD0 at once
      const more = [];
      for (let i = 0; i < 6; i++) { const b = g.avatars.create({ preset: 'iska' }); A.list.push(b); more.push(b); const p = cp.clone().addScaledVector(dir, 2.5 + i * 0.5); p.x += (i - 2.5) * 0.6; p.y = A.ground(p.x, p.z); b.setTransform(p, 0); }
      await Promise.all(more.map((b) => b.ready));
      at(3); G.step(4, 1 / 72);
      out.lod0Count = A.list.filter((x) => x.lod === 0).length;
      out.stats = { ...g.avatars.stats() };
      return out;
    });
    console.log('lod', JSON.stringify(lod));
    const seq = lod.seq.map((s) => s[1]).join('');
    H.assert(seq === '0011011221'.slice(0, seq.length) || seq === '0001011221', `LOD sequence with hysteresis (${seq})`);
    H.assert(lod.lod0Count <= 4 && lod.lod0Count >= 1, `at most 4 LOD0 avatars (${lod.lod0Count})`);
    await t.eval(() => window.__av.clear());
    if (!quick) {
      await t.eval(async () => {
        const A = window.__av;
        A.studio(true);
        [0, 1, 2].forEach((l, i) => A.make('riefe', (i - 1) * 0.95, -5, 0, { lod: l }));
        await Promise.all(A.list.map((a) => a.ready));
        window.__game.step(6, 1 / 72);
        A.view(A.list[1], 0, 1.05, 3.9, 0, 0.9, 0, 34);
      });
      await t.page.waitForTimeout(500);
      await shot('lod-compare');
      await t.eval(() => window.__av.clear());
    }

    // ---------------------------------------------------------------- perf: 1 and 4 avatars (LOD0, animated), leaks
    const perf = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, A = window.__av, out = {};
      A.studio(false);
      const cp = new T.Vector3().setFromMatrixPosition(g.camera.matrixWorld);
      const dir = new T.Vector3(0, 0, -1).applyQuaternion(g.camera.getWorldQuaternion(new T.Quaternion())); dir.y = 0; dir.normalize();
      const measure = async (n) => {
        const list = [];
        for (let i = 0; i < n; i++) { const a = g.avatars.create({ preset: ['kai', 'verna', 'dorgan', 'iska'][i % 4] }); list.push(a); const p = cp.clone().addScaledVector(dir, 3 + (i % 2)); p.x += (i - (n - 1) / 2) * 0.9; p.y = A.ground(p.x, p.z); a.setTransform(p, 0); a.setVelocity(new T.Vector3(0, 0, 1.3)); a.lookAt(cp); }
        await Promise.all(list.map((a) => a.ready));
        G.step(5, 1 / 72);
        for (let k = 0; k < 160 && list.some((a) => a.asset.lod0State !== 'ready'); k++) await new Promise((r) => setTimeout(r, 50));
        G.step(5, 1 / 72);
        const base = g.renderer.info.render.calls;
        let ms = 0; const N = 120;
        for (let i = 0; i < N; i++) { for (const a of list) { a.setVelocity(new T.Vector3(0, 0, 1.3)); a.lookAt(cp); } const t0 = performance.now(); g.avatars.update(1 / 72, 1 / 72); ms += performance.now() - t0; }
        G.step(1, 1 / 72);
        const st = { ...g.avatars.stats() };
        const r = { n, updateMs: +(ms / N).toFixed(3), drawCalls: st.drawCalls, tris: st.tris, lod0: st.lod0, frameCalls: g.renderer.info.render.calls, frameTris: g.renderer.info.render.triangles };
        for (const a of list) a.dispose();
        G.step(2, 1 / 72);
        r.callsWithout = g.renderer.info.render.calls; void base;
        return r;
      };
      out.one = await measure(1);
      out.four = await measure(4);
      // leaks: create + dispose cycles must not grow GPU resource counts
      G.step(2, 1 / 72);
      const m0 = A.mem();
      for (let k = 0; k < 3; k++) { const a = g.avatars.create({ preset: 'orm' }); a.setTransform(cp.clone().addScaledVector(dir, 3), 0); await a.ready; G.step(3, 1 / 72); for (let q = 0; q < 160 && a.asset.lod0State !== 'ready'; q++) await new Promise((r) => setTimeout(r, 50)); G.step(3, 1 / 72); a.dispose(); G.step(2, 1 / 72); }
      out.resident = g.avatars._assets.get('orm')?.state || 'none';
      g.avatars._flushIdle(true);                // idle presets are freed after a grace time; force it here
      out.mem0 = m0; out.mem1 = A.mem(); out.left = g.avatars.list.filter((o) => o !== g.player?._corpse).length; out.flushed = g.avatars._assets.get('orm')?.state || 'none';
      return out;
    });
    console.log('perf', JSON.stringify(perf));
    H.assert(perf.one.drawCalls <= 4 && perf.four.drawCalls <= 16, 'draw-call budget (4 per LOD0 avatar)');
    H.assert(perf.left === 0, 'no avatars left after dispose');
    H.assert(perf.resident === 'ready' && perf.flushed === 'none', `idle preset kept, then freed (${perf.resident} -> ${perf.flushed})`);
    H.assert(perf.mem1.geometries <= perf.mem0.geometries + 1 && perf.mem1.textures <= perf.mem0.textures + 1, `no GPU leaks (${JSON.stringify(perf.mem0)} -> ${JSON.stringify(perf.mem1)})`);

    // ---------------------------------------------------------------- first-person arms cut from the same body
    const arms = await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE, A = window.__av, out = {};
      A.studio(false);
      out.ok = await g.avatars.armsReady;
      G.step(20, 1 / 72);
      const L = g.arms.sides.left;
      out.provider = g.arms.providerId; out.stats = { ...g.arms.stats() };
      out.verts = L ? L.model.vertices : 0;
      const b = g.arms.bake ? g.arms.bake('left') : null;
      if (b) {
        let bad = 0; for (let i = 0; i < b.positions.length; i++) if (!Number.isFinite(b.positions[i])) bad++;
        const W = new T.Vector3().setFromMatrixPosition(L.model.bones.wrist.matrixWorld);
        let best = 1e9; for (let i = 0; i < b.positions.length; i += 3) best = Math.min(best, Math.hypot(b.positions[i] - W.x, b.positions[i + 1] - W.y, b.positions[i + 2] - W.z));
        const parts = new Set(b.parts);
        out.bake = { n: b.positions.length / 3, tris: b.indices.length / 3, bad, nearWrist: +best.toFixed(3), parts: [...parts].sort(), groups: b.groups.length, mats: b.materials.length };
      }
      // a cut arm stays cut when a new arm model is swapped in (arms.severed must match player.handDisabled)
      const Lb = L.model.bones, pa = new T.Vector3().setFromMatrixPosition(Lb.forearm.matrixWorld), pb = new T.Vector3().setFromMatrixPosition(Lb.wrist.matrixWorld);
      out.cut = g.arms.sever('left', new T.Plane().setFromNormalAndCoplanarPoint(pb.clone().sub(pa).normalize(), pa.lerp(pb, 0.5)));
      out.swapOk = await g.arms.setModelProvider(g.arms.provider);
      out.afterSwap = { severed: g.arms.severed.left, armSevered: !!g.arms.sides.left?.severed, attachVisible: g.arms.attach.left.visible, newArm: g.arms.sides.left !== L };
      g.arms.restore('left');
      out.restored = !g.arms.severed.left && !g.arms.sides.left.severed;
      return out;
    });
    console.log('arms', JSON.stringify(arms));
    H.assert(arms.cut === true && arms.swapOk === true && arms.afterSwap.newArm && arms.afterSwap.severed && arms.afterSwap.armSevered && !arms.afterSwap.attachVisible && arms.restored, 'a severed arm stays severed across an arm-model swap');
    H.assert(arms.ok === true && /^magia-char-arms:/.test(arms.provider), `realistic arm provider installed (${arms.provider})`);
    H.assert(arms.bake && arms.bake.bad === 0 && arms.bake.nearWrist < 0.05 && arms.bake.groups === 2 && arms.bake.mats === 2 && arms.bake.parts.every((p) => p >= 5 && p <= 7), 'arms.bake(left) is a consistent world-space mesh of the left arm');
    if (!quick) {
      await t.step(10); await shot('arms-fp');
      for (const p of ['cast', 'grip', 'point']) {
        for (let i = 0; i < 24; i++) await t.eval((p) => { const g = window.__game.game; g.arms.setPose('left', p, 1); g.arms.setPose('right', p, 1); window.__game.step(1, 1 / 72); }, p);
        await t.eval((p) => {
          const G = window.__game, g = G.game, T = G.THREE, A = window.__av, cam = A.cam;
          const hp = new T.Vector3().setFromMatrixPosition(A.gameCam.matrixWorld), q = A.gameCam.getWorldQuaternion(new T.Quaternion());
          const f = new T.Vector3(0, 0, -1).applyQuaternion(q), r = new T.Vector3(1, 0, 0).applyQuaternion(q);
          cam.fov = 38; cam.updateProjectionMatrix();
          cam.position.copy(hp).addScaledVector(f, 1.2).addScaledVector(r, 0.5); cam.position.y += 0.12;
          cam.lookAt(hp.clone().addScaledVector(f, 0.3).add(new T.Vector3(0, -0.35, 0))); cam.updateMatrixWorld(true);
          A.studio(true);
          for (let i = 0; i < 3; i++) { g.arms.setPose('left', p, 1); g.arms.setPose('right', p, 1); G.step(1, 1 / 72); }
        }, p);
        await shot(`arms-${p}`);
        await t.eval(() => window.__av.studio(false));
      }
    }

    const errors = await t.errors();
    console.log('errors', JSON.stringify(errors));
    H.assert(errors.length === 0, `no runtime errors (${errors.join(' | ')})`);
  } finally { await t.close(); }
});
