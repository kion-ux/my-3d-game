// Spell helper layer (S2, src/arsenal/lib/status.js / timefx.js / zones.js / tether.js + engine hooks): every status on
// a golem, a rival and the player (effect, expiry, PvP caps, cleanup on death and on mode change), the time scale of an
// actor / a projectile / a falling piece, stasis storing hits and releasing the sum, the piece history ring, a zone
// (dome: the golem measured at ~50 % walking speed inside) and a tether life cycle, and zero cost when nothing is active.
// Usage: timeout 900 nice -n 10 node tests/spell-helpers.cjs [only=status|time|zone|cost] [noshots]
// Screenshots: $SHOTS_DIR (default tests/shots) spell-helpers-*.png
const H = require('./lib/harness.cjs');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);
const SHOTS = !process.argv.includes('noshots');
const on = (k) => !ONLY || ONLY.split(',').includes(k);

async function setup(t) {
  await t.eval(async () => {
    const G = window.__game, g = G.game;
    const L = window.SL = {
      st: await import('/src/arsenal/lib/status.js'),
      tf: await import('/src/arsenal/lib/timefx.js'),
      zn: await import('/src/arsenal/lib/zones.js'),
      te: await import('/src/arsenal/lib/tether.js'),
      rt: await import('/src/arsenal/lib/spellrt.js'),
    };
    if (!g.actors.types.has('rival')) { const m = await import('/src/actors/registerBosses.js'); m.default(g.actors); }
    g.player.infiniteMana = true;
    window.SH = {
      g, G, L,
      clear() { g.actors.clear(); g.projectiles.clear(); },
      at(x, z) { const T = G.THREE; const y = g.terrain.heightAt(x, z); return new T.Vector3(x, y, z); },
      flat(a, b) { return Math.hypot(a.x - b.x, a.z - b.z); },
      /** horizontal distance an actor walks in n frames */
      walk(a, n) { const p0 = a.position.clone(); G.step(n); return SH.flat(a.position, p0); },
      /** Clear the test lane x = 0, z -28..8 (the village has props / structures that may stop a walking golem). */
      lane() {
        const T = G.THREE, P = g.pieces, ss = new Set(), loose = [];
        for (let z = -28; z <= 8; z += 2) {
          const c = new T.Vector3(0, g.terrain.heightAt(0, z) + 1, z);
          P.forEachInSphere(c, 3, (pc) => { if (pc.structure) ss.add(pc.structure); else loose.push(pc); });
        }
        for (const st of ss) P.removeStructure(st);
        for (const pc of new Set(loose)) if (pc.alive) P.remove(pc);
        G.step(2);
        return ss.size + loose.length;
      },
      ctx() { return { game: g, owner: g.player, def: { id: 'spell_helpers_test' }, authority: true }; },
    };
  });
}

H.run('spell-helpers', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(30);
    await setup(t);
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 5)); H.assert(e.length === 0, `no runtime errors (${where})`); };
    const shot = async (name) => { if (!SHOTS) return; await t.step(2); const p = await t.shot(`spell-helpers-${name}`); console.log('shot', p); };

    // ======================================================================== zero cost while idle
    if (on('cost')) {
      const r = await t.eval(() => {
        const { g, G, L } = SH;
        SH.clear();
        const R = L.rt.rt(g);
        const f0 = R.frames, fx0 = g.spells.effects.list.length;
        G.step(120);
        return { frames: R.frames - f0, active: R.active, effects: g.spells.effects.list.length - fx0, status: L.st.statusCount(g), time: L.tf.timeCount(g), zones: L.zn.zoneCount(g), tethers: L.te.tetherCount(g) };
      });
      console.log('idle', JSON.stringify(r));
      H.assert(r.frames === 0 && !r.active, 'idle runtime does no work');
      H.assert(r.status === 0 && r.time === 0 && r.zones === 0 && r.tethers === 0, 'nothing active at start');
      await errs('cost');
    }

    // ======================================================================== statuses on golem / rival / player
    if (on('status')) {
      const r = await t.eval(() => {
        const { g, G, L } = SH, p = g.player, out = {};
        SH.clear(); SH.lane();
        G.teleport(0, null, 0, 0); G.step(10);
        // golem walks toward the player from 24 m
        const a = g.actors.spawn('golem', SH.at(0, -24), { team: 'enemy', instant: true });
        G.step(90);
        out.base = SH.walk(a, 72);
        // slow 0.5 -> about half
        L.st.applyStatus(g, a, 'slow', 3, 0.5, p);
        G.step(10);
        out.slowScale = a.timeScale;
        out.slow = SH.walk(a, 72);
        G.step(72 * 2.2);
        out.slowGone = !L.st.hasStatus(a, 'slow') && a.timeScale === 1;
        // root: no steering for its duration, still turns
        L.st.applyStatus(g, a, 'root', 1.5, 1, p);
        G.step(4);
        out.root = SH.walk(a, 60);
        G.step(72);
        out.rootAfter = SH.walk(a, 72);
        // daze: stagger + no attack
        L.st.applyStatus(g, a, 'daze', 0.8, 1, p);
        out.daze = { stagger: a.stagger, attack: a.attack ?? null, status: a.status.daze };
        G.step(72);
        // blind: drops a target beyond 3 m
        G.step(30);
        out.targetBefore = a.target === p;
        L.st.applyStatus(g, a, 'blind', 1.5, 1, p);
        G.step(30);
        out.blindTarget = a.target === p;
        G.step(130);
        out.blindAfter = a.target === p;
        // veil on the player: no target beyond 4 m
        L.st.applyStatus(g, p, 'veil', 1.5, 1, p);
        G.step(30);
        out.veilTarget = a.target === p;
        G.step(130);
        out.veilAfter = a.target === p;
        // mark: +10 %
        const hp0 = a.hp; g.worldFX.damage(a, 10, 'magic', p, a.center, null);
        const plain = hp0 - a.hp;
        L.st.applyStatus(g, a, 'mark', 3, 0.1, p);
        const hp1 = a.hp; g.worldFX.damage(a, 10, 'magic', p, a.center, null);
        out.mark = [plain, hp1 - a.hp];
        // float: rises
        const y0 = a.position.y;
        L.st.applyStatus(g, a, 'float', 1, 1, p);
        G.step(60);
        out.float = a.position.y - y0;
        // cleanup on death
        L.st.applyStatus(g, a, 'withered', 6, 0.3, p); L.st.applyStatus(g, a, 'magnet', 6, 1, p);
        out.beforeDeath = L.st.statusCount(g);
        a.die(p, 'magic');
        G.step(3);
        out.afterDeath = { withered: a.status.withered, magnet: a.status.magnet, count: L.st.statusCount(g) };
        // boss caps: a rival
        const rv = g.actors.spawn('rival', SH.at(6, -10), { team: 'rival', rivalId: 'r1', difficulty: 0.5 });
        G.step(60);
        const rp0 = rv.position.clone();
        L.st.applyStatus(g, rv, 'root', 5, 1, p);
        out.rivalRoot = rv.status.root;
        G.step(36);
        out.rivalMoved = SH.flat(rv.position, rp0);
        L.st.applyStatus(g, rv, 'daze', 3, 1, p);
        const cs = g.spells.casters.find((c) => c.owner === rv);
        out.rivalDaze = { st: rv.status.daze, stagger: rv.stagger, caster: !!cs };
        L.st.applyStatus(g, rv, 'slow', 2, 0.5, p); G.step(2);
        out.rivalScale = rv.timeScale;
        G.step(72 * 2.5);
        out.rivalEnd = { root: rv.status.root, daze: rv.status.daze, slow: rv.status.slow, scale: rv.timeScale };
        rv.die(p, 'magic'); G.step(2);
        return out;
      });
      console.log('status', JSON.stringify(r));
      H.assert(r.base > 1.2, `golem walks (${r.base.toFixed(2)} m/s)`);
      H.assert(Math.abs(r.slowScale - 0.5) < 1e-6, 'slow 0.5 -> time scale 0.5');
      const k = r.slow / r.base;
      H.assert(k > 0.35 && k < 0.65, `slowed golem walks at ~50 % (${(k * 100).toFixed(0)} %)`);
      H.assert(r.slowGone, 'slow expires, time scale back to 1');
      H.assert(r.root < 0.15, `root: golem does not walk (${r.root.toFixed(2)} m)`);
      H.assert(r.rootAfter > 0.8, 'root expired: walks again');
      H.assert(r.daze.stagger >= 0.8 && r.daze.attack === null && r.daze.status > 0, 'daze: stagger + attack dropped');
      H.assert(r.targetBefore && !r.blindTarget && r.blindAfter, 'blind drops the far target, which is retaken afterwards');
      H.assert(!r.veilTarget && r.veilAfter, 'veil: no target beyond 4 m, retaken after');
      H.assert(Math.abs(r.mark[1] - r.mark[0] * 1.1) < 0.6, `mark: +10 % damage (${r.mark.map((x) => x.toFixed(2))})`);
      H.assert(r.float > 0.6, `float lifts the golem (${r.float.toFixed(2)} m)`);
      H.assert(r.beforeDeath >= 1 && r.afterDeath.withered === 0 && r.afterDeath.magnet === 0, 'statuses end on death');
      H.assert(r.rivalRoot <= 1.2 + 1e-6 && r.rivalMoved < 0.2, `rooted rival (PvP cap 1.2 s: ${r.rivalRoot}) stays (${r.rivalMoved.toFixed(2)} m)`);
      H.assert(r.rivalDaze.st > 0 && r.rivalDaze.st <= 0.6 + 1e-6 && r.rivalDaze.stagger > 0, 'rival dazed (PvP cap 0.6 s)');
      H.assert(Math.abs(r.rivalScale - 0.5) < 1e-6, 'rival slowed');
      H.assert(r.rivalEnd.root === 0 && r.rivalEnd.daze === 0 && r.rivalEnd.slow === 0 && r.rivalEnd.scale === 1, 'rival statuses expire');
      await errs('status-actors');

      // ------------------------------------------------------------------ the player
      const q = await t.eval(() => {
        const { g, G, L } = SH, p = g.player, out = {};
        SH.clear(); SH.lane();
        G.teleport(0, null, 0, Math.PI); G.step(20);
        const run = (n) => { G.teleport(0, null, 0, Math.PI); G.step(4); const p0 = p.position.clone();   // walk +Z: the sandbox has a prop 1.7 m north of the origin
        G.press('KeyW'); G.step(n); G.press('KeyW', false); G.step(6); return SH.flat(p.position, p0); };
        out.base = run(60);
        L.st.applyStatus(g, p, 'slow', 3, 0.9, null);
        out.slowAmt = L.st.statusAmount(p, 'slow');
        out.slow = run(60);
        L.st.clearStatus(p, 'slow');
        out.root = L.st.applyStatus(g, p, 'root', 5, 1, null);
        out.rootWalk = run(40);
        G.step(72);
        out.rootAfter = run(40);
        out.daze = L.st.applyStatus(g, p, 'daze', 3, 1, null);
        out.stasis = (L.tf.freeze(g, p, 5), L.st.statusLeft(p, 'stasis'));
        // casting blocked while in stasis: press the right trigger
        const lc = g.spells.localCaster;
        lc.setSpell('right', 'fireball'); const n0 = (lc.lastCast ? 1 : 0);
        let casts = 0; const on = (e) => { if (e.owner === p) casts++; };
        g.events.on('spell:cast', on);
        G.mouse(0, true); G.step(3); G.mouse(0, false); G.step(10);
        out.castInStasis = casts;
        out.stasisWalk = run(30);
        G.step(72 * 1.4);
        G.mouse(0, true); G.step(3); G.mouse(0, false); G.step(20);
        out.castAfter = casts;
        g.events.off?.('spell:cast', on);
        L.st.applyStatus(g, p, 'blind', 2, 1, null); G.step(2);
        out.vignette = p.vignette;
        L.st.applyStatus(g, p, 'float', 1.2, 1, null);
        const y0 = p.position.y; G.step(50); out.float = p.position.y - y0;
        // respawn clears
        L.st.applyStatus(g, p, 'mark', 8, 0.1, null);
        p.respawn();
        G.step(2);
        out.afterRespawn = { mark: p.status.mark, blind: p.status.blind };
        return out;
      });
      console.log('player', JSON.stringify(q));
      H.assert(q.base > 2, `player walks (${q.base.toFixed(2)} m)`);
      H.assert(Math.abs(q.slowAmt - 0.5) < 1e-6, 'player slow capped at 50 %');
      H.assert(q.slow / q.base > 0.35 && q.slow / q.base < 0.65, `slowed player ~50 % (${(q.slow / q.base * 100).toFixed(0)} %)`);
      H.assert(Math.abs(q.root - 1.2) < 1e-6 && q.rootWalk < 0.1, `player root capped 1.2 s and holds (${q.rootWalk.toFixed(2)} m)`);
      H.assert(q.rootAfter > 1, 'player walks after root');
      H.assert(Math.abs(q.daze - 0.6) < 1e-6 && Math.abs(q.stasis - 1.2) < 1e-6, 'daze 0.6 s / stasis 1.2 s caps');
      H.assert(q.castInStasis === 0 && q.stasisWalk < 0.1, 'stasis: no cast, no walk');
      H.assert(q.castAfter >= 1, 'casting works again after stasis');
      H.assert(q.vignette >= 0.8, 'blind darkens the view');
      H.assert(q.float > 0.2, `float lifts the player (${q.float.toFixed(2)} m)`);
      H.assert(q.afterRespawn.mark === 0 && q.afterRespawn.blind === 0, 'respawn clears statuses');
      await errs('status-player');
    }

    // ======================================================================== time scale + stasis + history
    if (on('time')) {
      const r = await t.eval(() => {
        const { g, G, L } = SH, T = G.THREE, p = g.player, out = {};
        SH.clear(); SH.lane();
        G.teleport(0, null, 0, 0); G.step(10);
        // projectile: 20 m/s at 40 m altitude
        const y = g.terrain.heightAt(0, 0) + 40;
        const mk = (x) => g.projectiles.spawn('custom', new T.Vector3(x, y, -10), new T.Vector3(0, 0, -20), null, { gravity: 0, life: 30, maxDist: 400, radius: 0.1 });
        const a = mk(-3), b = mk(3);
        L.tf.setTimeScale(g, a, 0.2, 1, null, 'test');
        const za = a.pos.z, zb = b.pos.z;
        G.step(36);
        out.proj = [za - a.pos.z, zb - b.pos.z];
        L.tf.freeze(g, a, 0.5);
        G.step(2); const z1 = a.pos.z; G.step(20); out.projFrozen = Math.abs(a.pos.z - z1);
        G.step(72); out.projAfter = z1 - a.pos.z;   // 14 frames still frozen, then 58 at 20 m/s (~16 m)
        g.projectiles.clear();
        // falling pieces: one slowed, one control
        const pc = (x) => g.pieces.spawnBox({ pos: new T.Vector3(x, y, -6), size: new T.Vector3(0.6, 0.6, 0.6), material: 'stone', static: false });
        const s1 = pc(-2), s2 = pc(2);
        G.step(2);
        L.tf.setTimeScale(g, s1, 0.2, 2, null, 'test');
        const h1 = s1.position.y, h2 = s2.position.y;
        G.step(48);
        out.fall = [h1 - s1.position.y, h2 - s2.position.y];
        L.tf.freeze(g, s1, 0.6);
        G.step(3); const f1 = s1.position.y; G.step(30); out.pieceFrozen = Math.abs(s1.position.y - f1); out.pieceKin = !!s1.timeFrozen;
        G.step(150); out.pieceAfter = f1 - s1.position.y;   // freeze ends, then the 0.2 slow runs out (~63 frames), then free fall out.pieceKinAfter = !!s1.timeFrozen;
        // stasis on a golem: three hits stored, released as one
        const gm = g.actors.spawn('golem', SH.at(0, -6), { team: 'enemy', instant: true });
        gm.aiPaused = true;
        G.step(10);
        const hp0 = gm.hp;
        L.tf.freeze(g, gm, 2.5, { owner: p });
        G.step(2);
        const pos0 = gm.position.clone();
        g.worldFX.damage(gm, 6, 'magic', p, gm.center, null); g.worldFX.damage(gm, 9, 'cut', p, gm.center, null); g.worldFX.damage(gm, 12, 'fire', p, gm.center, null);
        out.stored = L.tf.stored(gm) ? { d: L.tf.stored(gm).damage, n: L.tf.stored(gm).hits } : null;
        out.hpDuring = hp0 - gm.hp;
        G.step(72);
        out.frozenMoved = SH.flat(gm.position, pos0); out.scaleDuring = gm.timeScale;
        let rel = null; g.events.on('time:release', (e) => { if (e.target === gm) rel = e.damage; });
        G.step(72 * 1.6);
        out.release = rel; out.hpAfter = hp0 - gm.hp; out.scaleAfter = gm.timeScale;
        // piece history: a static box knocked loose is tracked and can be sampled back to its static pose
        const st = g.pieces.spawnBox({ pos: new T.Vector3(4, g.terrain.heightAt(4, -4) + 3, -4), size: new T.Vector3(0.5, 0.5, 0.5), material: 'brick', static: true });
        const sp = st.position.clone();
        g.pieces.makeDynamic(st, new T.Vector3(2, 0, 0), null, { immediate: true });
        G.step(72);
        const hist = L.tf.pieceHistory(g), o = new T.Vector3();
        out.hist = { has: hist.has(st), span: hist.span(st), moved: st.position.distanceTo(sp) };
        hist.sample(st, 99, o, null); out.hist.back = o.distanceTo(sp);
        hist.sample(st, 0, o, null); out.hist.now = o.distanceTo(st.position);
        gm.die(p, 'magic'); G.step(2);
        return out;
      });
      console.log('time', JSON.stringify(r));
      const pk = r.proj[0] / r.proj[1];
      H.assert(pk > 0.15 && pk < 0.25, `projectile at time scale 0.2 travels ~20 % (${(pk * 100).toFixed(0)} %)`);
      H.assert(r.projFrozen < 1e-4 && r.projAfter > 9, 'frozen projectile stops, then flies on');
      H.assert(r.fall[0] < r.fall[1] * 0.5 && r.fall[1] > 1, `slowed piece falls slower (${r.fall.map((x) => x.toFixed(2))})`);
      H.assert(r.pieceKin && r.pieceFrozen < 0.01, 'frozen piece holds in the air (kinematic)');
      H.assert(!r.pieceKinAfter && r.pieceAfter > 0.5, 'unfrozen piece falls again');
      H.assert(r.stored && r.stored.n === 3 && Math.abs(r.stored.d - 27) < 1e-6 && r.hpDuring === 0, 'stasis stores 3 hits (27), no damage meanwhile');
      H.assert(r.frozenMoved < 0.01 && r.scaleDuring === 0, 'frozen golem holds still');
      H.assert(r.release !== null && Math.abs(r.hpAfter - 27 * 1) <= 1 + 27 * 0.6, `stasis releases the stored sum (${r.hpAfter.toFixed(1)})`);
      H.assert(Math.abs(r.release - 27) <= 1, `released sum 27 +-1 (${r.release})`);
      H.assert(r.scaleAfter === 1, 'time scale back to 1 after the stasis');
      H.assert(r.hist.has && r.hist.span > 0.5 && r.hist.moved > 0.3 && r.hist.back < 0.02 && r.hist.now < 0.5, `piece history (${JSON.stringify(r.hist)})`);
      await errs('time');
    }

    // ======================================================================== zone (dome) + tether life cycle, mode change cleanup
    if (on('zone')) {
      const r = await t.eval(() => {
        const { g, G, L } = SH, T = G.THREE, p = g.player, out = {};
        SH.clear(); SH.lane();
        G.teleport(0, null, 0, 0); G.step(10);   // same lane as the status section (the sandbox has props elsewhere)
        const a = g.actors.spawn('golem', SH.at(0, -24), { team: 'enemy', instant: true });
        G.step(90);
        out.base = SH.walk(a, 72);
        // a dome moving with the golem: everything inside slowed 50 % (re-applied every tick)
        const z = L.zn.zone(SH.ctx(), {
          key: 'test_dome', radius: 3.5, life: 3, tags: ['slow'], mesh: 'dome', color: '#7fe8d0', opacity: 0.22, who: { owner: false },
          move(z) { z.pos.copy(a.position); },
          onTick(z) { for (const c of z.members) L.st.applyStatus(z.ctx, c, 'slow', 0.25, 0.5, p); },
        });
        G.step(12);
        out.inside = z.has(a);
        out.dome = SH.walk(a, 72);
        out.mesh = !!z.mesh && z.mesh.visible;
        out.zonesAt = L.zn.zonesAt(g, a.position, 'slow') === z;
        // tether golem <-> a point behind it: pulled back
        const tp = a.position.clone(); tp.z -= 6; tp.y += 1;
        let endR = null;
        const te = L.te.tether(SH.ctx(), { a: tp, b: a, mode: 'leash', length: 3, pull: 6, life: 1.5, color: '#ffd27a', width: 0.04, onEnd: (t, r) => { endR = r; } });
        G.step(20);
        out.tether = { alive: te.alive, dist: te.dist, count: L.te.tetherCount(g) };
        out.mid = { zones: L.zn.zoneCount(g), meshVis: !!z.mesh?.visible };
        return out;
      });
      console.log('zone', JSON.stringify(r));
      const k = r.dome / r.base;
      H.assert(r.inside && r.mesh && r.zonesAt, 'dome zone holds the golem, mesh visible, zonesAt finds it');
      H.assert(k > 0.35 && k < 0.65, `golem inside the dome walks at ~50 % (${(k * 100).toFixed(0)} %, measured)`);
      H.assert(r.tether.alive && r.tether.count === 1, 'tether alive');
      if (SHOTS) {
        await t.eval(() => { const { g, G } = SH; const a = g.actors.list[0]; const p = g.player; G.teleport(a.position.x + 5, null, a.position.z + 4, 0); G.step(1); G.look(Math.atan2(-(a.position.x - p.position.x), -(a.position.z - p.position.z)), -0.15); });
        await shot('dome-tether');
      }
      const e = await t.eval(() => {
        const { g, G, L } = SH, out = {};
        G.step(72 * 2.5);
        out.after = { zones: L.zn.zoneCount(g), tethers: L.te.tetherCount(g), meshes: g.scene.children.filter((m) => m.name === 'spell-zone' && m.visible).length };
        // everything at once, then a mode change
        const a = g.actors.list.find((x) => x.alive);
        L.st.applyStatus(g, a, 'root', 5, 1, g.player); L.st.applyStatus(g, g.player, 'slow', 3, 0.5, null);
        L.tf.setTimeScale(g, a, 0.3, 5); L.tf.setCooldownRate(g, g.player, 1.25, 5);
        L.zn.zone(SH.ctx(), { radius: 2, life: 9, mesh: 'disc' });
        L.te.tether(SH.ctx(), { a: [a.position.x, a.position.y + 1, a.position.z + 2], b: a, mode: 'rope', length: 99, life: 9 });   // within breakAt (18 m)
        G.step(5);
        out.busy = { st: L.st.statusCount(g), tm: L.tf.timeCount(g), zn: L.zn.zoneCount(g), te: L.te.tetherCount(g) };
        g.modes.start('sandbox');
        G.step(30);
        const R = L.rt.rt(g);
        out.clean = { st: L.st.statusCount(g), tm: L.tf.timeCount(g), zn: L.zn.zoneCount(g), te: L.te.tetherCount(g), active: R.active, rate: g.spells.localCaster.cooldownRate, pslow: g.player.status.slow, meshes: g.scene.children.filter((m) => m.name === 'spell-zone' && m.visible).length };
        const f0 = R.frames; G.step(60); out.idleFrames = R.frames - f0;
        return out;
      });
      console.log('cleanup', JSON.stringify(e));
      H.assert(e.after.zones === 0 && e.after.tethers === 0 && e.after.meshes === 0, 'zone and tether end with their life (mesh hidden)');
      H.assert(e.busy.st >= 2 && e.busy.tm >= 1 && e.busy.zn === 1 && e.busy.te === 1, 'everything active');
      H.assert(e.clean.st === 0 && e.clean.tm === 0 && e.clean.zn === 0 && e.clean.te === 0 && !e.clean.active, 'mode change ends every status / scale / zone / tether');
      H.assert(e.clean.rate === 1 && e.clean.pslow === 0 && e.clean.meshes === 0, 'cooldown rate restored, player status cleared, meshes hidden');
      H.assert(e.idleFrames === 0, 'idle again: zero cost');
      await errs('zone');
    }
  } finally { await t.close(); }
});
