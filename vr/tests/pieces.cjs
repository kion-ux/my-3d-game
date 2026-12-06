// Destruction browser test: stone/brick house + trees built from pieces in the default world, diagonal rift
// cut (upper part severed and falls), explosion at the base, 300+ debris load (frame / physics ms, caps),
// tree felling, fire + charring. Screenshots in tests/shots/pieces-*.png (look at them).
// Run: timeout 600 nice -n 10 node tests/pieces.cjs        (QUALITY=quest to test the Quest tier)
const H = require('./lib/harness.cjs');

H.run('pieces', async () => {
  const t = await H.start({ query: `test${process.env.QUALITY ? '&quality=' + process.env.QUALITY : ''}` });
  // screenshots are diagnostics: long timeout (software GL under load), never fail the test on a timeout
  const shot = async (name) => {
    try { await t.page.screenshot({ path: require('path').join(H.SHOTS, `${name}.png`), timeout: 90000 }); } catch (e) { console.log(`WARN screenshot ${name}: ${e.message.split('\n')[0]}`); }
  };
  try {
    await t.eval(() => { for (const el of document.body.children) if (el.tagName !== 'CANVAS') el.style.display = 'none'; });
    await t.step(10);
    const ok = await t.eval(() => { const P = window.__game.game.pieces; return !!(P && !P.__null && P.spawnBox); });
    if (!ok) { console.log('SKIP: pieces system not available'); return; }

    // ------------------------------------------------------------ site: flattest dry spot near the spawn
    const site = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, tr = g.terrain;
      let best = null, bs = Infinity;
      for (let x = -40; x <= 40; x += 4) for (let z = -40; z <= 40; z += 4) {
        let lo = Infinity, hi = -Infinity;
        for (let dx = -10; dx <= 10; dx += 2) for (let dz = -6; dz <= 6; dz += 2) { const h = tr.heightAt(x + dx, z + dz); lo = Math.min(lo, h); hi = Math.max(hi, h); }
        if (lo < tr.waterLevel + 0.6) continue;
        const sc = hi - lo + Math.hypot(x, z) * 0.01;
        if (sc < bs) { bs = sc; best = { x, z }; }
      }
      // flatten the site (houses on a level pad), then let the terrain rebuild
      const cx = best.x, cz = best.z;
      let sum = 0, n = 0;
      for (let dx = -12; dx <= 12; dx++) for (let dz = -7; dz <= 7; dz++) { sum += tr.heightAt(cx + dx, cz + dz); n++; }
      const y0 = sum / n;
      const ix0 = Math.floor(tr.ix(cx - 12)), ix1 = Math.ceil(tr.ix(cx + 12)), iz0 = Math.floor(tr.iz(cz - 7)), iz1 = Math.ceil(tr.iz(cz + 7));
      for (let iz = iz0; iz <= iz1; iz++) for (let ix = ix0; ix <= ix1; ix++) tr.h[iz * tr.N + ix] = y0;
      tr.markDirty(ix0, iz0, ix1, iz1, true);
      tr.update();
      g.sky?.setMood?.('day', 0);
      return { x: cx, z: cz, y: y0, rough: bs };
    });
    console.log('site', JSON.stringify(site));
    await t.step(2);

    // ------------------------------------------------------------ build: house (walls, floor, gables, roof planks) + 2 trees
    const built = await t.eval((site) => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces;
      const callsBefore = g.renderer.info.render.calls;
      const staticBefore = P.stats().static;       // the default world may already hold piece-built structures
      const S = (window.__pt = { site });
      const yawH = 0.25, q = new T.Quaternion().setFromAxisAngle(new T.Vector3(0, 1, 0), yawH);
      const C = new T.Vector3(site.x, site.y, site.z);
      S.q = q; S.C = C;
      const house = P.createStructure('house');
      let count = 0;
      const add = (lx, ly, lz, sx, sy, sz, mat, rotZ = 0, st = house) => {
        const lp = new T.Vector3(lx, ly, lz).applyQuaternion(q);
        const qq = q.clone();
        if (rotZ) qq.multiply(new T.Quaternion().setFromAxisAngle(new T.Vector3(0, 0, 1), rotZ));
        const p = P.spawnBox({ pos: lp.add(C), quat: qq, size: new T.Vector3(sx, sy, sz), material: mat, structure: st });
        if (p) count++;
        return p;
      };
      // one course of a wall along x (axis 'x', at z = c) or along z (axis 'z', at x = c), split around gaps
      const course = (axis, c, a0, a1, y, h, len, off, mat, gaps = []) => {
        const segs = [[a0, a1]];
        for (const [g0, g1] of gaps) for (let i = segs.length - 1; i >= 0; i--) {
          const [s0, s1] = segs[i];
          if (g1 <= s0 || g0 >= s1) continue;
          segs.splice(i, 1, ...[[s0, g0], [g1, s1]].filter(([u, v]) => v - u > 0.05));
        }
        for (const [s0, s1] of segs) {
          let u = s0;
          let first = Math.min(s1, a0 + off > s0 ? a0 + off : s0 + len);
          while (u < s1 - 0.05) {
            let v = Math.min(s1, first);
            if (s1 - v < 0.15) v = s1;                       // no tiny end bricks
            const m = (u + v) / 2, w = v - u;
            if (axis === 'x') add(m, y + h / 2, c, w, h, 0.4, mat); else add(c, y + h / 2, m, 0.4, h, w, mat);
            u = v; first = u + len;
          }
        }
      };
      // stone ground floor (4 x 0.5 m), brick upper (4 x 0.25 m)
      for (let r = 0; r < 4; r++) {
        const y = r * 0.5, off = r % 2 ? 0.5 : 1.0;
        const door = y < 2 ? [[-0.6, 0.6]] : [];
        const win = y >= 1 ? [[-0.5, 0.5]] : [];
        course('x', 2.8, -3, 3, y, 0.5, 1.0, off, 'stone', door);
        course('x', -2.8, -3, 3, y, 0.5, 1.0, off, 'stone', win);
        course('z', 2.8, -2.6, 2.6, y, 0.5, 1.0, off, 'stone', win);
        course('z', -2.8, -2.6, 2.6, y, 0.5, 1.0, off, 'stone', win);
      }
      add(0, 2.125, 2.8, 1.8, 0.25, 0.4, 'wood');                    // lintels
      add(0, 2.125, -2.8, 1.6, 0.25, 0.4, 'wood');
      add(2.8, 2.125, 0, 0.4, 0.25, 1.6, 'wood');
      add(-2.8, 2.125, 0, 0.4, 0.25, 1.6, 'wood');
      for (let r = 0; r < 4; r++) {
        const y = 2 + r * 0.25, off = r % 2 ? 0.25 : 0.5;
        const gx = r === 0 ? [[-0.9, 0.9]] : [], gz = r === 0 ? [[-0.8, 0.8]] : [], gb = r === 0 ? [[-0.8, 0.8]] : [];
        course('x', 2.8, -3, 3, y, 0.25, 0.5, off, 'brick', gx);
        course('x', -2.8, -3, 3, y, 0.25, 0.5, off, 'brick', gb);
        course('z', 2.8, -2.6, 2.6, y, 0.25, 0.5, off, 'brick', gz);
        course('z', -2.8, -2.6, 2.6, y, 0.25, 0.5, off, 'brick', gz);
      }
      // gables (plaster) under the 18.4 deg roof
      const hw = [2.55, 1.8, 1.05, 0.35];
      for (let r = 0; r < 4; r++) for (const zc of [2.8, -2.8]) course('x', zc, -hw[r], hw[r], 3 + r * 0.25, 0.25, 0.7, r % 2 ? 0.35 : 0.7, 'plaster');
      // floor planks
      for (let i = 0; i < 10; i++) add(0, 0.04, -2.6 + 0.26 + i * 0.52, 5.2, 0.08, 0.5, 'plank');
      // roof: 2 x 6 plank strips along z
      const th = Math.atan2(1, 3), w = 0.58;
      for (const sg of [1, -1]) for (let i = 0; i < 6; i++) {
        const s = (i + 0.5) * w;
        add(sg * s * Math.cos(th), 4.08 - s * Math.sin(th), 0, w, 0.1, 6.6, 'plank', -sg * th);
      }
      P.finalizeStructure(house);
      S.house = house;
      // trees: 4 wood trunk boxes + leaf clusters (convex)
      const tree = (tx, tz, name) => {
        const st = P.createStructure(name);
        const trunk = [];
        for (let i = 0; i < 4; i++) {
          const r = 0.25 - i * 0.03;
          trunk.push(add(tx + (i % 2) * 0.03, 0.6 + i * 1.2, tz, r * 2, 1.2, r * 2, 'wood', 0, st));
        }
        const leaves = [];
        const rng = (k) => { const x = Math.sin(k * 127.1 + tx * 3.1) * 43758.5453; return x - Math.floor(x); };
        const centres = [[0, 5.2, 0, 1.5], [0.8, 4.6, 0.4, 1.0], [-0.7, 4.7, -0.5, 1.0], [0.2, 4.5, -0.9, 0.9]];
        centres.forEach(([ox, oy, oz, r], ci) => {
          const pts = new Float32Array(20 * 3);
          for (let k = 0; k < 20; k++) {
            const u = rng(ci * 100 + k * 3) * 2 - 1, a = rng(ci * 100 + k * 3 + 1) * Math.PI * 2, rr = r * (0.75 + 0.25 * rng(ci * 100 + k * 3 + 2));
            const sq = Math.sqrt(1 - u * u);
            pts[k * 3] = Math.cos(a) * sq * rr; pts[k * 3 + 1] = u * rr * 0.8; pts[k * 3 + 2] = Math.sin(a) * sq * rr;
          }
          const lp = new T.Vector3(tx + ox, oy, tz + oz).applyQuaternion(q).add(C);
          const p = P.spawnConvex({ points: pts, pos: lp, material: 'leaves', static: true, structure: st });
          if (p) { leaves.push(p); count++; }
        });
        P.finalizeStructure(st);
        return { st, trunk, leaves };
      };
      S.treeA = tree(-7.5, 1.5, 'treeA');
      S.treeB = tree(7.5, -1, 'treeB');
      // camera: 3/4 view of the house
      const eye = new T.Vector3(7.5, 0, 9.5).applyQuaternion(q).add(C);
      const d = C.clone().sub(eye);
      G.teleport(eye.x, 0, eye.z, 0);
      G.look(Math.atan2(-d.x, -d.z), -0.02);
      const st = P.stats();
      return { count, staticBefore, stats: st, callsBefore, links: [...house.pieces].reduce((a, p) => a + p.links.length, 0), grounded: [...house.pieces].filter((p) => p.grounded).length };
    }, site);
    console.log('built', JSON.stringify(built));
    H.assert(built.count > 300, 'house + trees spawned');
    await t.step(6);
    const s1 = await t.eval(() => {
      const g = window.__game.game, P = g.pieces;
      g.renderer.info.autoReset = true;
      return { stats: P.stats(), calls: g.renderer.info.render.calls, multiDraw: P.renderer.multiDraw, batches: P.renderer.batches.map((b) => b.mesh.visible) };
    });
    console.log('after build', JSON.stringify(s1));
    H.assert(s1.stats.dynamic === 0, `everything static after finalize (dynamic ${s1.stats.dynamic})`);
    H.assert(s1.stats.static === built.count + built.staticBefore, 'all pieces alive');
    if (s1.multiDraw) H.assert(s1.calls - built.callsBefore <= 3, `pieces add <= 3 draw calls (${built.callsBefore} -> ${s1.calls})`);
    else console.log('NOTE: WEBGL_multi_draw unavailable here: draw-call check skipped');
    await shot('pieces-house');

    // ------------------------------------------------------------ diagonal rift cut
    const cut = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      const n = new T.Vector3(0.75, 1, 0.1).normalize().applyQuaternion(S.q);   // stays above ground over the footprint
      const c = new T.Vector3(0, 2.95, 0).applyQuaternion(S.q).add(S.C);
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(n, c);
      S.plane = plane;
      // remember uncut static pieces clearly above the plane
      S.above = [];
      for (const p of S.house.pieces) if (plane.distanceToPoint(p.position) > p.radius + 0.05) S.above.push({ p, y: p.position.y });
      const t0 = performance.now();
      const k = g.worldFX.cut(plane, c, 7, { trenchDepth: 0, pushApart: 2 });
      return { cut: k, ms: performance.now() - t0, above: S.above.length, stats: P.stats() };
    });
    console.log('cut', JSON.stringify(cut));
    H.assert(cut.cut >= 10, `diagonal cut sliced many pieces (${cut.cut})`);
    await t.step(12);
    await shot('pieces-cut');
    await t.step(132);
    const fell = await t.eval(() => {
      const P = window.__game.game.pieces, S = window.__pt;
      let dyn = 0, drop = 0;
      for (const a of S.above) if (!a.p.static) { dyn++; drop += a.y - (a.p.alive ? a.p.position.y : -40); }
      return { above: S.above.length, dynamic: dyn, avgDrop: dyn ? drop / dyn : 0, stats: P.stats() };
    });
    console.log('after cut 2s', JSON.stringify(fell));
    H.assert(fell.dynamic >= fell.above * 0.8, `upper part severed (${fell.dynamic}/${fell.above} dynamic)`);
    H.assert(fell.avgDrop > 0.4, `upper part fell (avg drop ${fell.avgDrop.toFixed(2)} m)`);
    await shot('pieces-cut-2s');

    // ------------------------------------------------------------ explosion at the base
    const ex = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      const pos = new T.Vector3(-1.6, 0.6, 3.5).applyQuaternion(S.q).add(S.C);
      S.exPos = pos;
      const before = P.stats();
      g.worldFX.explode(pos, { radius: 3.2, force: 9, damage: 28, crater: 0, fire: 0, vfx: 'fire' });
      return { before, after: P.stats() };
    });
    await t.step(4);
    const ex2 = await t.eval(() => {
      const P = window.__game.game.pieces, S = window.__pt;
      let fast = 0; const v = { x: 0, y: 0, z: 0 };
      for (const p of P.dyn) { const l = p.body.linvel(); if (Math.hypot(l.x, l.y, l.z) > 2.5 && p.position.distanceTo(S.exPos) < 6) fast++; }
      return { fast, stats: P.stats() };
    });
    console.log('explosion', JSON.stringify(ex), JSON.stringify(ex2));
    H.assert(ex2.fast >= 8, `explosion throws pieces (${ex2.fast} fast)`);
    await t.step(14);
    await shot('pieces-explosion');
    await t.step(150);
    await shot('pieces-explosion-2s');

    // ------------------------------------------------------------ debris load: 320 rocks
    const load = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      let made = 0;
      const pts = new Float32Array(8 * 3);
      for (let i = 0; i < 320; i++) {
        const r = 0.12 + (i % 7) * 0.04;
        for (let k = 0; k < 8; k++) { pts[k * 3] = (Math.random() - 0.5) * r * 2; pts[k * 3 + 1] = (Math.random() - 0.5) * r * 2; pts[k * 3 + 2] = (Math.random() - 0.5) * r * 2; }
        const pos = new T.Vector3(((i % 16) - 8) * 0.9, 5 + Math.floor(i / 16) * 0.6, 6 + (i % 3)).applyQuaternion(S.q).add(S.C);
        if (P.spawnConvex({ points: pts, pos, material: i % 5 ? 'stone' : 'brick', angvel: { x: Math.random() * 4, y: 0, z: Math.random() * 4 } })) made++;
      }
      return { made, stats: P.stats() };
    });
    console.log('debris spawned', JSON.stringify(load));
    const perf = await t.eval(() => {
      const G = window.__game, g = G.game, P = g.pieces;
      let fm = 0, pm = 0, maxF = 0, n = 0, peakDyn = 0;
      for (let i = 0; i < 144; i++) {
        G.step(1);
        if (i >= 24) { fm += g.frameMs; pm += g.physics.lastStepMs; maxF = Math.max(maxF, g.frameMs); n++; }
        peakDyn = Math.max(peakDyn, P.stats().dynamic - P.stats().fading);
      }
      const st = P.stats(), rs = P.renderer.stats();
      return { frameMs: fm / n, physicsMs: pm / n, maxFrameMs: maxF, peakDyn, stats: st, render: rs, caps: { maxDynamic: P.maxDynamic, slots: g.quality.maxDebrisSlots }, calls: g.renderer.info.render.calls, tier: g.qualityName, phys: g.physics.stats() };
    });
    console.log('debris perf', JSON.stringify(perf));
    H.assert(perf.peakDyn <= perf.caps.maxDynamic + 24, `dynamic cap respected (${perf.peakDyn} <= ${perf.caps.maxDynamic})`);
    H.assert(perf.stats.slots <= perf.caps.slots, `debris slot cap respected (${perf.stats.slots} <= ${perf.caps.slots})`);
    await shot('pieces-debris');

    // ------------------------------------------------------------ tree A: cut the trunk -> top falls
    const tree = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      const A = S.treeA;
      const top = [A.trunk[2], A.trunk[3], ...A.leaves].filter((p) => p && p.alive);
      S.treeTop = top.map((p) => ({ p, y: p.position.y }));
      const c = A.trunk[1].position.clone(); c.y += 0.1;
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.65, 1, 0.2).normalize(), c);
      const k = P.slice(plane, c, 1.2, { separation: 1.5 });
      // view the tree
      const eye = c.clone().add(new T.Vector3(6, 0, 6));
      G.teleport(eye.x, 0, eye.z, 0);
      const d = c.clone().sub(eye);
      G.look(Math.atan2(-d.x, -d.z), 0.12);
      return { cut: k, top: top.length };
    });
    await t.step(150);
    const tree2 = await t.eval(() => {
      const S = window.__pt;
      let dyn = 0, drop = 0;
      for (const a of S.treeTop) if (!a.p.static) { dyn++; drop += a.y - (a.p.alive ? a.p.position.y : -40); }
      return { dynamic: dyn, avgDrop: dyn ? drop / dyn : 0, n: S.treeTop.length };
    });
    console.log('tree cut', JSON.stringify(tree), JSON.stringify(tree2));
    H.assert(tree.cut >= 1, 'trunk sliced');
    H.assert(tree2.dynamic >= tree2.n - 1 && tree2.avgDrop > 0.8, `tree top fell (${tree2.dynamic}/${tree2.n}, drop ${tree2.avgDrop.toFixed(2)})`);
    await shot('pieces-tree');

    // ------------------------------------------------------------ tree B: fire + charring
    const fire = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      const B = S.treeB;
      const c = B.trunk[0].position.clone();
      P.heatSphere(c, 1.6, 1.5);
      const eye = c.clone().add(new T.Vector3(-5, 0, 5.5));
      G.teleport(eye.x, 0, eye.z, 0);
      const d = c.clone().sub(eye);
      G.look(Math.atan2(-d.x, -d.z), 0.18);
      return { burning: P.burning.size };
    });
    await t.step(72 * 4);
    const fire2 = await t.eval(() => {
      const P = window.__game.game.pieces, S = window.__pt;
      const ch = [...S.treeB.st.pieces].concat(S.treeB.trunk).filter((p) => p.alive).map((p) => p.char);
      return { burning: P.burning.size, maxChar: Math.max(0, ...ch), stats: P.stats() };
    });
    console.log('fire', JSON.stringify(fire), JSON.stringify(fire2));
    H.assert(fire.burning > 0, 'heatSphere ignites wood');
    H.assert(fire2.maxChar > 0.1, `charring progresses (${fire2.maxChar.toFixed(2)})`);
    await shot('pieces-fire');

    // ------------------------------------------------------------ misc API
    const misc = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, S = window.__pt;
      const eye = g.camera.getWorldPosition(new T.Vector3()), dir = g.camera.getWorldDirection(new T.Vector3());
      const picked = P.pick(eye, dir, 40);
      let n = 0; P.forEachInSphere(S.C, 6, () => n++);
      P.coldSphere(S.treeB.trunk[0].position, 3, 1);
      const pulled = P.dyn.length; P.pullSphere(S.C, 6, 20, 1 / 72);
      P.clearAll();
      return { picked: !!picked, inSphere: n, pulled, cleared: P.stats(), errors: g.errors.slice() };
    });
    console.log('misc', JSON.stringify(misc));
    H.assert(misc.inSphere > 0, 'forEachInSphere finds pieces');
    H.assert(misc.cleared.total === 0, 'clearAll empties');

    // ------------------------------------------------------------ regressions (capacity / budgets / events)
    const reg = await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE, P = g.pieces, R = P.renderer, out = {};
      const cube = (s) => { const a = []; for (let i = 0; i < 8; i++) a.push(i & 1 ? s : -s, i & 2 ? s : -s, i & 4 ? s : -s); return new Float32Array(a); };
      const V = (x, y, z) => new T.Vector3(x, y, z);
      // 1) slicing the worst-scored debris while the dynamic hull slots are full must not evict it mid-cut
      const target = P.spawnConvex({ points: cube(0.3), pos: V(300, 200, 300), material: 'stone' });
      target.bornAt -= 60;
      for (let i = 0; i < 400 && R.stats().dynSlotsFree > 0; i++) P.spawnConvex({ points: cube(0.2), pos: V(i % 20, 200 + Math.floor(i / 20) * 0.5, 0), material: 'stone' });
      const plane = new T.Plane().setFromNormalAndCoplanarPoint(V(1, 0.2, 0).normalize(), target.position);
      try { out.sliceFull = P.slicePiece(target, plane, {}); } catch (e) { out.sliceFull = 'THREW ' + e.message; }
      P.clearAll();
      // 2) static hull slots: full of rubble -> a new static hull evicts the oldest rubble, never lands in batch 1
      const res = P._rubbleReserve; P._rubbleReserve = 0;
      for (let i = 0; i < 2000 && R.stats().staticSlotsFree > 0; i++) {
        const d = P.spawnConvex({ points: cube(0.2), pos: V((i % 40) * 0.6, 150 + Math.floor(i / 40) * 0.6, 0), material: 'stone' });
        if (d) P._toRubble(d);
      }
      P._rubbleReserve = res;
      out.rubbleFull = R.stats().staticSlotsFree;
      const sp = P.spawnConvex({ points: cube(0.25), pos: V(0, 120, 5), material: 'stone', static: true });
      out.staticSpawn = sp ? { static: sp.static, rb: sp.rb } : null;
      out.staticInDyn = P.list.filter((p) => p.static && p.rb === 1 && p.shapeKind === 'hull').length;
      P.clearAll();
      // 3) shatter budget: 30 hp-exhausting hits in one frame shatter at most the budget now, all of them later
      const boxes = [];
      for (let i = 0; i < 30; i++) boxes.push(P.spawnBox({ pos: V(i * 1.2, 180, 10), size: V(0.6, 0.6, 0.6), material: 'stone' }));
      for (const b of boxes) P.damagePiece(b, 1e4, 'blast', b.position);
      out.brokenNow = boxes.filter((b) => !b.alive).length;
      for (let k = 0; k < 12; k++) P.postStep(1 / 72);
      out.brokenLater = boxes.filter((b) => !b.alive).length;
      P.clearAll();
      // 4) 'piece:break' once per piece: burnt-out static plank, repeated knock-loose while queued
      let ev = 0; const on = () => ev++;
      g.events.on('piece:break', on);
      const w = P.spawnBox({ pos: V(0, 170, 20), size: V(0.6, 0.4, 0.4), material: 'wood' });
      P._burnOut(w);
      out.burnEvents = ev; ev = 0;
      const q = P.spawnBox({ pos: V(3, 170, 20), size: V(0.5, 0.5, 0.5), material: 'stone' });
      P._budget = 0;
      for (let k = 0; k < 3; k++) P._knockLoose(q, V(0, 1, 0), q.position, 0);
      out.knockEvents = ev;
      g.events.off('piece:break', on);
      P.clearAll();
      return out;
    });
    console.log('regressions', JSON.stringify(reg));
    H.assert(reg.sliceFull === true, `slicePiece with full dynamic hull slots does not evict its own piece (${reg.sliceFull})`);
    H.assert(reg.rubbleFull === 0 && reg.staticSpawn && reg.staticSpawn.static && reg.staticSpawn.rb === 0, `static hull spawn evicts old rubble (${JSON.stringify(reg.staticSpawn)})`);
    H.assert(reg.staticInDyn === 0, 'no static hull piece parked in the dynamic batch');
    H.assert(reg.brokenNow <= 8 && reg.brokenLater === 30, `shatters are budgeted per frame and deferred ones finish (${reg.brokenNow} -> ${reg.brokenLater})`);
    H.assert(reg.burnEvents === 1 && reg.knockEvents === 1, `piece:break emitted once per piece (burn ${reg.burnEvents}, knock ${reg.knockEvents})`);
    await t.step(10);
    const errs = await t.errors();
    if (errs.length) console.log('errors:', errs);
    H.assert(errs.length === 0, 'no runtime errors');
  } finally { await t.close(); }
});
