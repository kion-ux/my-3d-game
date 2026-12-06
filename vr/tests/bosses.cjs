// Boss test (colossus 巨像ガルム, serpent 天蛇ヴァルナ): spawn + boss:start, attacks happen and are telegraphed, part
// destruction detaches debris, phase 2, rift severing, death cleans up all bodies (physics back to baseline), perf.
// Usage: node tests/bosses.cjs [only=colossus|serpent] [noshots]
const H = require('./lib/harness.cjs');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);
const SHOTS = !process.argv.includes('noshots');
const want = (k) => !ONLY || ONLY === k;

H.run('bosses', async () => {
  const t = await H.start({ query: 'test&mode=sandbox', width: 960, height: 540 });
  try {
    await t.step(30);
    await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      if (!g.actors.types.has('colossus') || !g.actors.types.get('colossus').prepare) { const m = await import('/src/actors/registerBosses.js'); m.default(g.actors); }
      const ev = window.EV = { start: 0, phase: 0, part: 0, end: 0, tel: 0, parts: [] };
      g.events.on('boss:start', () => ev.start++);
      g.events.on('boss:phase', () => ev.phase++);
      g.events.on('boss:partDestroyed', (e) => { ev.part++; ev.parts.push(e.name); });
      g.events.on('boss:end', () => ev.end++);
      const tel = g.vfx.telegraph.bind(g.vfx);
      g.vfx.telegraph = (...a) => { ev.tel++; return tel(...a); };
      window.B = {
        base: new T.Vector3(g.player.position.x, 0, g.player.position.z),
        at(dx, dz) { const p = new T.Vector3(this.base.x + dx, 0, this.base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; },
        clear() { g.actors.clear(); g.projectiles?.clear?.(); g.pieces?.clearAll?.(); g.spells?.clear?.(); },
        phys() { const s = g.physics.stats(); return { bodies: s.bodies, colliders: s.colliders }; },
        view(S, dist = 34) {
        const G = window.__game, c = S.position, p = this.at(c.x - this.base.x + dist * 0.7, c.z - this.base.z + dist * 0.7);
        G.teleport(p.x, p.y, p.z, 0);
        const dx = c.x - p.x, dz = c.z - p.z, dy = c.y - p.y - 1.6, yaw = Math.atan2(-dx, -dz);
        G.teleport(p.x, p.y, p.z, yaw); G.look(yaw, Math.atan2(dy, Math.hypot(dx, dz)) * 0.9);
      },
      reset() { const G = window.__game, p = this.at(0, 0); G.teleport(p.x, p.y, p.z, 0); g.player.invulnerable = false; g.player.maxHp = g.player.hp = 1e5; g.player.alive = true; },
        perf(n = 40) { let f = 0, a = 0; for (let i = 0; i < n; i++) { G.step(1, 1 / 72); f += g.frameMs; a += g.actors.stats().ms; } return { frameMs: +(f / n).toFixed(2), actorsMs: +(a / n).toFixed(3), calls: g.renderer.info.render.calls, tris: g.renderer.info.render.triangles, stats: g.actors.stats() }; },
      };
    });
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 6)); H.assert(e.length === 0, `no runtime errors (${where})`); };

    // ------------------------------------------------------------------ colossus
    if (want('colossus')) {
      const base = await t.eval(() => { B.clear(); window.__game.step(5); B.reset(); const p = B.perf(20); return { phys: B.phys(), perf: p }; });
      console.log('baseline', JSON.stringify(base));
      const s = await t.eval(() => {
        const g = window.__game.game;
        const c = window.C = g.actors.spawn('colossus', B.at(0, -26), { yaw: 0, instant: true, difficulty: 0.6 });
        window.__game.step(10);
        return { ok: !!c, alive: c?.alive, hp: c?.hp, boss: c?.boss && { name: c.boss.name, parts: c.boss.parts.map((p) => p.name) }, start: EV.start, stats: g.actors.stats(), lib: g.actors.lib.verts };
      });
      console.log('colossus spawn', JSON.stringify(s));
      H.assert(s.ok && s.alive && s.start >= 1 && s.boss.parts.length === 4, 'colossus spawned with boss data and boss:start');
      // let it act on its own for a while (walks, attacks, telegraphs)
      const a = await t.eval(() => {
        const g = window.__game.game, kinds = [];
        const o = C._startAttack.bind(C); C._startAttack = (k, tg) => { kinds.push(k); return o(k, tg); };
        const tel0 = EV.tel, hp0 = g.player.hp, d0 = C.position.distanceTo(g.player.position);
        window.__game.step(72 * 10, 1 / 36);
        return { kinds, tel: EV.tel - tel0, dmg: hp0 - g.player.hp, walked: d0 - C.position.distanceTo(g.player.position) };
      });
      console.log('colossus free play', JSON.stringify(a));
      H.assert(a.kinds.length >= 1 && a.tel >= 1, 'colossus attacked with telegraphs');
      // each attack on demand
      const forced = await t.eval(() => {
        const g = window.__game.game, out = {};
        C.position.copy(B.at(0, -11)); C.yaw = C.faceYaw = 0; C.gait.reset();
        for (const k of ['stomp', 'sweep', 'throw', 'summon']) {
          C.attack = null; C.cool = 99; const tel0 = EV.tel, hp0 = g.player.hp, dyn0 = g.pieces.stats().dynamic;
          C._startAttack(k, g.player);
          window.__game.step(72 * 3.5, 1 / 36);
          out[k] = { tel: EV.tel - tel0, dmg: Math.round(hp0 - g.player.hp), golems: C._golems() };
        }
        return out;
      });
      console.log('colossus attacks', JSON.stringify(forced));
      H.assert(forced.stomp.tel >= 1 && forced.sweep.tel >= 1 && forced.throw.tel >= 1, 'attacks are telegraphed');
      H.assert(forced.stomp.dmg > 0 || forced.sweep.dmg > 0, 'melee attacks hurt the player');
      H.assert(forced.summon.golems >= 1, 'summon brings golems');
      if (SHOTS) {
        await t.eval(() => { const G = window.__game, g = G.game; C.cool = 99; C.attack = null; for (const a of g.actors.list) if (a !== C) a.dispose(); g.actors.list.length = 0; g.actors.list.push(C); const p = B.at(-6, -11 + 22); G.teleport(p.x, p.y, p.z, -0.25); G.look(-0.25, 0.32); C._startAttack('sweep', g.player); });
        await t.step(28, 1 / 36);
        await t.shot('boss-colossus');
      }
      // part destruction: blast the left arm core
      const p = await t.eval(() => {
        const g = window.__game.game, T = window.__game.THREE, L = C.cores.armL;
        const dyn0 = g.pieces.stats().dynamic, part0 = EV.part, cols0 = B.phys().colliders;
        const pt = new T.Vector3().copy(L.coreOff).applyQuaternion(L.coreBone.wq).add(L.coreBone.wp);
        for (let i = 0; i < 6 && L.alive; i++) g.worldFX.damage(C, 120, 'blast', g.player, pt, null);
        window.__game.step(4);
        return { alive: L.alive, parts: EV.part - part0, dyn: g.pieces.stats().dynamic - dyn0, lost: [...C.lost], colsFreed: cols0 - B.phys().colliders, hp: Math.round(C.hp), bossPart: C.boss.parts.find((x) => x.key === 'armL') };
      });
      console.log('colossus part', JSON.stringify(p));
      H.assert(!p.alive && p.parts === 1 && p.dyn >= 5 && p.lost.includes('armL'), 'arm core destroyed -> arm detached as debris');
      // a cut through a healthy limb (core > 50 %) on the living boss: chips the core, no sever error
      const hc = await t.eval(() => {
        const g = window.__game.game, T = window.__game.THREE, L = C.cores.armR, e0 = g.errors.length, hp0 = L.hp;
        const a = L.bones[0].wp, b = L.bones[2].wp, mid = new T.Vector3().lerpVectors(a, b, 0.5);
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0.1).normalize(), mid);
        C.onCut(plane, g.player, { center: mid, radius: 2 });
        window.__game.step(2);
        return { errs: g.errors.slice(e0).map(String), alive: L.alive, hurt: hp0 - L.hp, limbs: C.limbs().length };
      });
      console.log('colossus healthy-limb cut', JSON.stringify(hc));
      H.assert(hc.errs.length === 0 && hc.alive && hc.hurt > 0 && hc.limbs === 0, 'cut through a healthy limb hurts its core without errors');
      // shock spam: the boss is never stunned for long and a running attack keeps going (telegraph stays honest)
      const sh = await t.eval(() => {
        const g = window.__game.game;
        C.attack = null; C.cool = 99; C.stagger = 0; C._startAttack('sweep', g.player);
        const atk = C.attack;
        let stunS = 0, strikeT = -1, gameS = 0;          // game seconds (a slow-mo may still be running)
        for (let i = 0; i < 72 * 3; i++) {
          if (i % 22 === 0) g.worldFX.damage(C, 2, 'shock', g.player, C.center, null);
          window.__game.step(1, 1 / 72); gameS += g.time.dt; if (C.stunned) stunS += g.time.dt;
          if (strikeT < 0 && atk.done) strikeT = +gameS.toFixed(3);       // game time from wind-up start to the strike
        }
        return { stunnedS: +stunS.toFixed(2), gameS: +gameS.toFixed(2), strikeT, wind: atk.wind };
      });
      console.log('colossus shock spam', JSON.stringify(sh));
      H.assert(sh.stunnedS <= 0.35 && sh.strikeT >= 0 && sh.strikeT <= sh.wind + 0.05, 'lightning spam cannot stun-lock the colossus (strike lands on its telegraph)');
      // rift through a weakened leg severs it
      const cut = await t.eval(() => {
        const g = window.__game.game, T = window.__game.THREE, L = C.cores.legR;
        L.hp = L.maxHp * 0.4;
        const a = L.bones[1].wp, b = L.bones[3].wp, mid = new T.Vector3().lerpVectors(a, b, 0.5);
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0, 1, 0.15).normalize(), mid);
        g.worldFX.cut(plane, mid, 4, { owner: g.player, damage: 45 });
        window.__game.step(4);
        return { alive: L.alive, lost: [...C.lost] };
      });
      console.log('colossus rift sever', JSON.stringify(cut));
      H.assert(!cut.alive && cut.lost.includes('legR'), 'rift severed the weakened leg');
      // both leg cores gone: it crawls on, the rig stays finite (no NaN pose)
      const nl = await t.eval(() => {
        const g = window.__game.game, T = window.__game.THREE, L = C.cores.legL;
        const pt = new T.Vector3().copy(L.coreOff).applyQuaternion(L.coreBone.wq).add(L.coreBone.wp);
        for (let i = 0; i < 6 && L.alive; i++) g.worldFX.damage(C, 120, 'blast', g.player, pt, null);
        window.__game.step(30);
        const fin = (v) => Number.isFinite(v.x) && Number.isFinite(v.y) && Number.isFinite(v.z);
        const hand = C.arms.find((a) => a.limb.alive);
        return { alive: C.alive, lost: [...C.lost], legs: C.gait.legs.length, spread: C.gait.spread, pelvisY: C.pelvis.wp.y, ok: fin(C.pelvis.wp) && fin(C.headB.wp) && (!hand || fin(hand.ha.wp)) };
      });
      console.log('colossus no legs', JSON.stringify(nl));
      H.assert(nl.alive && nl.legs === 0 && nl.ok && Number.isFinite(nl.spread), 'colossus without legs keeps a finite pose');
      // phase 2
      const ph = await t.eval(() => {
        const g = window.__game.game, T = window.__game.THREE;
        C.attack = null; C.cool = 0;
        C.hp = C.maxHp * 0.52; g.worldFX.damage(C, C.maxHp * 0.06, 'blast', g.player, C.center, null);
        window.__game.step(72 * 2, 1 / 36);
        const tel0 = EV.tel; C.attack = null; C.cool = 99; C._startAttack('slam', g.player); window.__game.step(72 * 4, 1 / 36);
        return { phase: C.phase, events: EV.phase, mood: g.sky?.mood, slamTel: EV.tel - tel0, hp: Math.round(C.hp) };
      });
      console.log('colossus phase 2', JSON.stringify(ph));
      H.assert(ph.phase === 2 && ph.events === 1, 'phase 2 triggered once');
      const perf = await t.eval(() => B.perf(40));
      console.log('colossus perf', JSON.stringify(perf), 'vs baseline', JSON.stringify(base.perf));
      if (SHOTS) { await t.eval(() => { const G = window.__game, p = B.at(5, C.position.z - B.base.z + 20); G.teleport(p.x, p.y, p.z, 0.2); G.look(0.2, 0.3); }); await t.step(6); await t.shot('boss-colossus-phase2'); }
      // death: collapse then rubble, then everything cleaned up
      const d = await t.eval(() => {
        const g = window.__game.game;
        const end0 = EV.end;
        // summoned golems would crumble with their master and blur the per-frame rubble count: remove them first
        for (const a of g.actors.list) if (a !== C) a.dispose();
        g.actors.list.length = 0; g.actors.list.push(C);
        g.worldFX.damage(C, 1e5, 'blast', g.player, C.center, null);
        window.__game.step(72 * 1.5, 1 / 36);
        const mid = { listed: g.actors.list.includes(C), shattered: C._shattered };
        // rubble is staggered: count stone chunks turned into pieces per frame (and log the worst frame time)
        let maxDet = 0, worst = 0, last = C.rig.chunks.filter((c) => c.alive && c.layer === 0).length; const stone0 = last;
        for (let i = 0; i < 72 * 3; i++) {
          const t0 = performance.now(); window.__game.step(1, 1 / 72); worst = Math.max(worst, performance.now() - t0);
          const d = C.rig.chunks.filter((c) => c.alive && c.layer === 0).length; maxDet = Math.max(maxDet, last - d); last = d;
        }
        return { mid, listed: g.actors.list.includes(C), end: EV.end - end0, dyn: g.pieces.stats().dynamic, stone0, maxDet, worstMs: +worst.toFixed(1) };
      });
      console.log('colossus death', JSON.stringify(d));
      H.assert(d.mid.listed && !d.mid.shattered, 'collapse plays before the rubble');
      H.assert(!d.listed && d.end === 1 && d.dyn > 20, 'colossus died into rubble with boss:end');
      H.assert(d.stone0 > 20 && d.maxDet <= 16, `death rubble is staggered over several frames (max ${d.maxDet} of ${d.stone0} chunks in one frame)`);
      if (SHOTS) { await t.step(30, 1 / 36); await t.shot('boss-colossus-rubble'); }
      const after = await t.eval(() => { B.clear(); window.__game.step(5); return B.phys(); });
      console.log('physics after cleanup', JSON.stringify(after), 'baseline', JSON.stringify(base.phys));
      H.assert(after.bodies === base.phys.bodies && after.colliders === base.phys.colliders, 'physics back to baseline');
      await errs('colossus');
    }

    // ------------------------------------------------------------------ serpent
    if (want('serpent')) {
      const ok = await t.eval(() => !!window.__game.game.actors.types.get('serpent')?.prototype?._diveImpact);
      if (!ok) console.log('serpent not implemented yet: skipped');
      else {
        const base = await t.eval(() => { B.clear(); window.__game.step(5); B.reset(); return B.phys(); });
        const s = await t.eval(() => {
          const g = window.__game.game;
          EV.start = 0; EV.phase = 0; EV.part = 0; EV.end = 0;
          const S = window.S = g.actors.spawn('serpent', B.at(0, -30), { instant: true, difficulty: 0.6 });
          window.__game.step(10);
          return { ok: !!S && S.alive, start: EV.start, segs: S?.segs?.length, parts: S?.boss?.parts?.length, stats: g.actors.stats() };
        });
        console.log('serpent spawn', JSON.stringify(s));
        H.assert(s.ok && s.start >= 1 && s.segs >= 20, 'serpent spawned with boss:start and its segments');
        const a = await t.eval(() => {
          const g = window.__game.game, kinds = [];
          const o = S._startAttack.bind(S); S._startAttack = (k) => { kinds.push(k); return o(k); };
          const tel0 = EV.tel, hp0 = g.player.hp;
          window.__game.step(72 * 14, 1 / 36);
          return { kinds, tel: EV.tel - tel0, dmg: Math.round(hp0 - g.player.hp), dives: S.dives };
        });
        console.log('serpent free play', JSON.stringify(a));
        H.assert(a.kinds.length >= 2 && a.tel >= 1, 'serpent attacks with telegraphs');
        if (SHOTS) {
          await t.eval(() => { const G = window.__game, g = G.game; S.attack = null; S.whip = null; S.mode = 'circle'; S.cool = 99; });
          await t.step(20, 1 / 36);
          await t.eval(() => B.view(S));
          await t.step(1);
          await t.shot('boss-serpent');
        }
        // tail cut: segments behind the cut fall as debris
        const cut = await t.eval(() => {
          const g = window.__game.game, T = window.__game.THREE;
          const n0 = S.segs.length, dyn0 = g.pieces.stats().dynamic, part0 = EV.part;
          // a real rift blade cast by the player through a body segment far behind the head
          const seg = S.segs[Math.floor(n0 * 0.6)], at = seg.bone.wp.clone();
          const side = new T.Vector3(-seg.dir.z, 0, seg.dir.x).normalize();
          const origin = at.clone().addScaledVector(side, -10), F = side.clone();
          const Sv = new T.Vector3(0, 1, 0), nv = new T.Vector3().crossVectors(Sv, F).normalize();
          const cst = g.spells.localCaster; cst.setSpell('right', 'rift');
          cst._cast(cst.ctx.right, origin, F, 1, { n: nv.toArray(), s: Sv.toArray() });
          S.cool = 99; S.attack = null;
          window.__game.step(36);
          return { n0, n1: S.segs.length, dyn: g.pieces.stats().dynamic - dyn0, parts: EV.part - part0 };
        });
        console.log('serpent tail cut', JSON.stringify(cut));
        H.assert(cut.n1 < cut.n0 && cut.dyn > 3 && cut.parts >= 1, 'cut severed the tail into falling debris');
        const ph = await t.eval(() => {
          const g = window.__game.game;
          const h0 = S.hp, inv = S.invulnerable, mode = S.mode, team = S.team;
          const ap = g.worldFX.damage(S, S.hp - S.maxHp * 0.45, 'blast', g.player, S.position.clone(), null);   // head hit: body hits are scaled ×0.6 by absorb()
          const h1 = S.hp;
          window.__game.step(72 * 2, 1 / 36);
          return { phase: S.phase, events: EV.phase, mood: g.sky?.mood, h0, h1, max: S.maxHp, ap, inv, mode, team };
        });
        console.log('serpent phase 2', JSON.stringify(ph));
        H.assert(ph.phase === 2 && ph.events === 1, 'serpent phase 2');
        const perf = await t.eval(() => B.perf(40));
        console.log('serpent perf', JSON.stringify(perf));
        if (SHOTS) { await t.step(30, 1 / 36); await t.eval(() => B.view(S, 28)); await t.step(1); await t.shot('boss-serpent-phase2'); }
        const d = await t.eval(() => {
          const g = window.__game.game;
          g.worldFX.damage(S, 1e5, 'blast', g.player, S.center, null);
          window.__game.step(72 * 4, 1 / 36);
          return { listed: g.actors.list.includes(S), end: EV.end };
        });
        console.log('serpent death', JSON.stringify(d));
        H.assert(!d.listed && d.end >= 1, 'serpent died with boss:end');
        const after = await t.eval(() => { B.clear(); window.__game.step(5); return B.phys(); });
        console.log('physics after serpent', JSON.stringify(after), 'baseline', JSON.stringify(base));
        H.assert(after.bodies === base.bodies && after.colliders === base.colliders, 'physics back to baseline (serpent)');
        await errs('serpent');
      }
    }
  } finally { await t.close(); }
});
