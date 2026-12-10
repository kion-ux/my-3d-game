// Actors subsystem test: spawn / AI / damage / shatter / cut for every creature type + perf + screenshots.
// Usage: node tests/actors.cjs [quick] [only=golem|extra|roster|wisp|brute|guardian|dummy|bomber|archer|knight|shaman|rubble|elite|perf]
//   quick = boot + golem checks only
const H = require('./lib/harness.cjs');
const QUICK = process.argv.includes('quick');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);

H.run('actors', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(30);
    const info = await t.eval(() => {
      const g = window.__game.game;
      return { stub: !g.actors || !!g.actors.__null || !g.actors.registerType, types: g.actors?.types ? [...g.actors.types.keys()] : [], pieces: !!g.pieces?.spawnConvex, proj: !!g.projectiles?.spawn && !g.projectiles.__null };
    });
    console.log('info', JSON.stringify(info));
    H.assert(!info.stub, 'actors system loaded');
    // flat open ground near the player; everything is spawned relative to it
    await t.eval(() => {
      const G = window.__game, g = G.game, T = G.THREE;
      g.player.invulnerable = true;
      window.A = {
        base: new T.Vector3(g.player.position.x, 0, g.player.position.z),
        at(dx, dz) { const p = new T.Vector3(this.base.x + dx, 0, this.base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; },
        spawn(type, dx, dz, o = {}) { return g.actors.spawn(type, this.at(dx, dz), { yaw: 0, instant: true, ...o }); },
        clear() { g.actors.clear(); g.pieces?.clearAll?.(); g.projectiles?.clear?.(); },
        look(dx, dy, dz, dist = 5, h = 1.4) {
          // place the player so that the camera looks at base+(dx,dy,dz) from `dist` metres (from +Z side)
          const p = this.at(dx, dz + dist); G.teleport(p.x, p.y, p.z, 0); G.look(0, Math.atan2(dy - h, dist) * 0.9);
        },
      };
    });
    const shot = async (name) => { await t.step(2); await t.shot(`actors-${name}`); };
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 5)); H.assert(e.length === 0, `no runtime errors (${where})`); };

    // ---------------------------------------------------------------- golem: walk + punch
    if (!ONLY || ONLY === 'golem') {  // (only=extra skips this block)
      await t.eval(() => { A.clear(); const g = window.__game.game; g.player.invulnerable = false; g.player.hp = 100; A.look(0, 1, -4, 4); window.G1 = A.spawn('golem', 0, -9, { yaw: Math.PI }); });
      const d0 = await t.eval(() => G1.position.distanceTo(window.__game.game.player.position));
      await t.step(72 * 5);
      const r = await t.eval(() => ({ d: G1.position.distanceTo(window.__game.game.player.position), hp: window.__game.game.player.hp, state: G1.state, alive: G1.alive }));
      console.log('golem walk', d0.toFixed(1), '->', r.d.toFixed(1), 'player hp', r.hp.toFixed(0));
      H.assert(r.d < d0 - 3, 'golem walked toward the player');
      await t.step(72 * 3);
      const hp = await t.eval(() => window.__game.game.player.hp);
      H.assert(hp < 100, 'golem punched the player');
      await shot('golem-attack');
      // portrait
      await t.eval(() => { A.clear(); const g = window.__game.game; g.player.invulnerable = true; g.player.hp = 100; A.look(0, 1.0, -3.2, 3.2); A.spawn('golem', -0.9, -3.2, { yaw: 0.5, team: 'dummy' }); A.spawn('guardian', 1.0, -3.4, { yaw: -0.4 }); });
      await t.step(40);
      await shot('golem');
      // kill -> dynamic pieces
      const k = await t.eval(() => {
        A.clear(); const g = window.__game.game; const a = A.spawn('golem', 0, -5); window.__game.step(5);
        const before = g.pieces.stats().dynamic; let kills = 0; g.events.on('kill', (e) => { if (e.target === a) kills++; });
        g.worldFX.damage(a, 999, 'blast', g.player, a.center, null); window.__game.step(3);
        return { alive: a.alive, dyn: g.pieces.stats().dynamic - before, kills, listed: g.actors.list.includes(a) };
      });
      console.log('golem kill', JSON.stringify(k));
      H.assert(!k.alive && k.kills === 1, 'golem died with one kill event');
      if (info.pieces) H.assert(k.dyn >= 10, 'golem chunks became dynamic pieces');
      await t.step(60);
      await shot('golem-rubble');
      H.assert(await t.eval(() => window.__game.game.actors.list.length === 0), 'dead golem removed from the list');
      // cut -> split along the plane
      const c = await t.eval(() => {
        A.clear(); const G = window.__game, g = G.game, T = G.THREE; const a = A.spawn('golem', 0, -5); G.step(5);
        const before = g.pieces.stats().total;
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(new T.Vector3(0.2, 1, 0).normalize(), a.center);
        g.worldFX.cut(plane, a.center, 3, { owner: g.player, damage: 45, trenchDepth: 0 }); G.step(3);
        return { alive: a.alive, pieces: g.pieces.stats().total - before };
      });
      console.log('golem cut', JSON.stringify(c));
      H.assert(!c.alive, 'cut killed the golem');
      if (info.pieces) H.assert(c.pieces >= 14, 'cut golem split into more pieces than chunks crossing');
      await t.step(50);
      await shot('golem-cut');
      await errs('golem');
    }
    if (QUICK) return;
    const want = (n) => !ONLY || ONLY === 'extra' || ONLY === n;
    await t.eval(() => {
      const G = window.__game, g = G.game;
      /** Step until f() is true (or max frames); returns the number of frames used. */
      A.until = (f, max = 300, dt = 1 / 36) => { let i = 0; for (; i < max; i++) { if (f()) break; G.step(1, dt); } return i; };
      A.reset = (inv = true) => { A.clear(); g.player.invulnerable = inv; g.player.hp = g.player.maxHp ?? 100; A.look(0, 1.2, -6, 7); };
      A.pose = (type, dx, dz, yaw, o = {}) => { const a = A.spawn(type, dx, dz, { yaw, ...o }); if (a) { a.think = () => {}; } return a; };
      A.alive = () => g.actors.list.filter((a) => a.alive && !a.isProp).length;
      const st = document.createElement('style'); st.textContent = '.mf-banner{display:none !important}'; document.head.appendChild(st);
    });

    // ---------------------------------------------------------------- every type spawns, lives, renders, cleans up
    if (want('roster')) {
      const r = await t.eval(() => {
        const g = window.__game.game; A.reset();
        const types = ['golem', 'guardian', 'brute', 'wisp', 'archer', 'bomber', 'knight', 'shaman', 'dummy', 'wolf', 'drake', 'spirit_knight'];
        const made = types.map((ty, i) => A.spawn(ty, (i - 4) * 2.5, -14 - (i % 2) * 2, { yaw: Math.PI, instant: i % 2 === 0 }));
        window.__game.step(40, 1 / 36);
        const out = { ok: made.map((a, i) => (a ? (a.alive ? 1 : 0) : `null:${types[i]}`)), stats: g.actors.stats(), n: g.actors.list.length };
        A.clear();
        out.after = g.actors.stats();
        return out;
      });
      console.log('roster', JSON.stringify(r));
      H.assert(r.ok.every((v) => v === 1), 'every type spawned and is alive');
      H.assert(r.after.actors === 0 && r.after.stone === 0 && r.after.glow === 0, 'clear() releases every actor and render instance');
      await errs('roster');
      // portraits (AI off)
      await t.eval(() => {
        A.reset(); A.look(0, 1.1, -4.2, 3.9);
        A.pose('knight', -2.6, -4.4, Math.PI + 0.35); A.pose('golem', -0.9, -4.0, Math.PI + 0.15);
        A.pose('archer', 0.8, -4.0, Math.PI - 0.25); A.pose('shaman', 2.4, -4.6, Math.PI - 0.4);
      });
      await t.step(30);
      await shot('roster1');
      await t.eval(() => {
        A.reset(); A.look(0, 1.3, -5.5, 6);
        A.pose('brute', -2.4, -6.5, Math.PI + 0.3); A.pose('dummy', 0.6, -4.2, Math.PI - 0.1);
        A.pose('bomber', 2.0, -3.6, Math.PI - 0.5); A.pose('guardian', 3.6, -5.5, Math.PI - 0.4);
        const w = A.pose('wisp', 0.3, -5.5, Math.PI); if (w) { w.position.y += 2.3; }
      });
      await t.step(30);
      await shot('roster2');
      await errs('portraits');
    }

    // ---------------------------------------------------------------- wisp shoots
    if (want('wisp')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game; const w = A.spawn('wisp', 0, -10); w.cool = 0.2;
        const n = A.until(() => w.shots > 0, 360);
        const hp0 = w.hp; g.worldFX.damage(w, 5, 'cold', g.player, w.center, null);
        return { frames: n, shots: w.shots, y: w.position.y - A.at(0, -10).y, cold: hp0 - w.hp, alive: w.alive };
      });
      console.log('wisp', JSON.stringify(r));
      H.assert(r.shots > 0, 'wisp fired a fireball');
      H.assert(r.cold > 10, 'wisp is weak to cold');
      await errs('wisp');
    }

    // ---------------------------------------------------------------- brute throws a boulder
    if (want('brute')) {
      const r = await t.eval(() => {
        A.reset(); const b = A.spawn('brute', 0, -17, { yaw: Math.PI }); b.cool = 0;
        const n = A.until(() => b.state === 'lift', 400);
        return { frames: n, state: b.state };
      });
      await shot('brute-lift');
      const r2 = await t.eval(() => { const b = window.__game.game.actors.list.find((a) => a.type === 'brute'); const n = A.until(() => b.throws > 0, 300); return { frames: n, throws: b.throws }; });
      console.log('brute', JSON.stringify(r), JSON.stringify(r2));
      H.assert(r2.throws > 0, 'brute threw a boulder');
      await t.step(40, 1 / 36);
      // a brute without its throwing arm only slams; its hidden boulder never becomes debris
      const r3 = await t.eval(() => {
        A.reset(); const g = window.__game.game, T = window.__game.THREE;
        const b = A.spawn('brute', 0, -17, { yaw: Math.PI }); b.cool = 99; window.__game.step(3);
        const right = new T.Vector3(); b.forward(right); right.set(-right.z, 0, right.x);
        const at = b.rig.bones.find((x) => x.name === 'elR').wp.clone();
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(right, at);
        b._severLimbs(plane, g.player, { center: at, radius: 0.2 });
        const lost = [...b.lost];
        b.cool = 0; const t0 = b.throws; window.__game.step(300);
        const out = { lost, noThrow: !!b.noThrow, throws: b.throws - t0, rockVis: b.rock.visible, states: b.state };
        // kill an idle brute: no boulder piece out of thin air (spawnConvex count = visible stone chunks)
        const k = A.spawn('brute', 8, -17, { yaw: Math.PI }); k.cool = 99; window.__game.step(3);
        const want = k.rig.chunks.filter((c) => c.alive && c.layer === 0 && c.visible !== false && c.entry.hull).length;
        let calls = 0; const sc0 = g.pieces.spawnConvex, sc = sc0.bind(g.pieces); g.pieces.spawnConvex = (o) => { calls++; return sc(o); };
        try { g.worldFX.damage(k, 1e4, 'blast', g.player, k.center, null); window.__game.step(2); } finally { g.pieces.spawnConvex = sc0; }
        out.want = want; out.calls = calls; out.rockAlive = k.rock.alive; out.rockInst = k.rock.inst;
        return out;
      });
      console.log('brute armless + death', JSON.stringify(r3));
      H.assert(r3.lost.includes('armR') && r3.noThrow && r3.throws === 0 && !r3.rockVis, 'brute without its throwing arm no longer rips / throws');
      H.assert(r3.calls === r3.want && !r3.rockAlive && r3.rockInst === -1, 'hidden boulder does not become a piece on death');
      await errs('brute');
    }

    // ---------------------------------------------------------------- guardian fights for the player
    if (want('guardian')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game;
        const e = A.spawn('golem', 3, -9, { yaw: Math.PI }), gd = A.spawn('guardian', -1, -6, { summoner: g.player });
        const n = A.until(() => e.hp < e.maxHp, 500);
        return { frames: n, enemyHp: e.hp, max: e.maxHp, team: gd.team, target: gd.target === e };
      });
      console.log('guardian', JSON.stringify(r));
      H.assert(r.team === 'player' && r.enemyHp < r.max, 'guardian attacked the enemy golem');
      await errs('guardian');
    }

    // ---------------------------------------------------------------- dummy shows damage and never dies
    if (want('dummy')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game; const d = A.spawn('dummy', 0, -4, { team: 'enemy' });
        let n = 0, amount = 0; g.events.on('damage', (e) => { if (e.target === d) { n++; amount += e.amount; } });
        g.worldFX.damage(d, 37, 'fire', g.player, d.center, null); window.__game.step(3);
        g.worldFX.damage(d, 99999, 'blast', g.player, d.center, null); window.__game.step(3);
        return { n, amount, alive: d.alive, hp: d.hp, team: d.team, wob: Math.hypot(d.wx, d.wz) + Math.hypot(d.vx, d.vz) };
      });
      console.log('dummy', JSON.stringify(r));
      H.assert(r.alive && r.n >= 2 && r.amount > 37 && r.wob > 0, 'dummy takes (and reports) damage, wobbles, never dies');
      await errs('dummy');
    }

    // ---------------------------------------------------------------- bomber rushes and explodes
    if (want('bomber')) {
      const r = await t.eval(() => {
        A.reset(false); const g = window.__game.game; const b = A.spawn('bomber', 0, -11, { yaw: Math.PI });
        const n = A.until(() => !b.alive, 400); window.__game.step(4);
        const r1 = { frames: n, alive: b.alive, hp: g.player.hp };
        // killed early: pops (deferred small blast), no player damage needed
        g.player.invulnerable = true; const c = A.spawn('bomber', 6, -20); window.__game.step(3);
        g.worldFX.damage(c, 999, 'magic', g.player, c.center, null); window.__game.step(6);
        r1.pop = !c.alive;
        return r1;
      });
      console.log('bomber', JSON.stringify(r));
      H.assert(!r.alive && r.hp < 100, 'bomber blew up next to the player');
      await errs('bomber');
    }

    // ---------------------------------------------------------------- archer shoots bolts
    if (want('archer')) {
      const r = await t.eval(() => {
        A.reset(); const a = A.spawn('archer', 0, -17, { yaw: Math.PI }); a.cool = 0.2;
        const n = A.until(() => a.shots > 0, 400);
        return { frames: n, shots: a.shots, d: a.targetDist };
      });
      console.log('archer', JSON.stringify(r));
      H.assert(r.shots > 0, 'archer loosed a bolt');
      await t.step(30, 1 / 36);
      // crossbow arm cut off: no more bolts
      const r2 = await t.eval(() => {
        A.reset(); const g = window.__game.game, T = window.__game.THREE;
        const a = A.spawn('archer', 0, -17, { yaw: Math.PI }); a.cool = 99; window.__game.step(3);
        // blade across the arbalest forearm, halfway down the stock (well away from the legs)
        const mz = a._muzzle(new T.Vector3()), dir = mz.clone().sub(a.elR.wp).normalize(), mid = a.elR.wp.clone().lerp(mz, 0.45);
        const plane = new T.Plane().setFromNormalAndCoplanarPoint(dir, mid);
        a._severLimbs(plane, g.player, { center: mid, radius: 0.08 });
        const lost = [...a.lost];
        a.cool = 0; const s0 = a.shots; window.__game.step(240);
        return { lost, alive: a.alive, disarmed: !!a.disarmed, shots: a.shots - s0 };
      });
      console.log('archer armless', JSON.stringify(r2));
      H.assert(r2.lost.length === 1 && r2.lost[0] === 'armR' && r2.alive && r2.disarmed && r2.shots === 0, 'archer without its crossbow arm stops shooting');
      await errs('archer');
    }

    // ---------------------------------------------------------------- shield knight
    if (want('knight')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game; const k = A.spawn('knight', 0, -8, { yaw: Math.PI }); window.__game.step(4);
        const sh = k.shield, out = { shield: !!(sh && sh.alive), counted: g.actors.count() };
        const front = k.center.clone(); front.z += 1.5;
        const h0 = k.hp, s0 = sh.hp; g.worldFX.damage(k, 40, 'fire', g.player, front, null);
        out.front = h0 - k.hp; out.soak = s0 - sh.hp;
        const back = k.center.clone(); back.z -= 1.5; const h1 = k.hp; g.worldFX.damage(k, 40, 'blast', g.player, back, null); out.back = h1 - k.hp;
        const dyn0 = g.pieces.stats().dynamic;
        g.worldFX.damage(sh, 999, 'blast', g.player, sh.center, null); window.__game.step(4);
        out.broken = !sh.alive; out.rage = k.rage; out.dyn = g.pieces.stats().dynamic - dyn0; out.pstats = JSON.stringify(g.pieces.stats());
        // telekinesis rip on a second knight
        const k2 = A.spawn('knight', 4, -9, { yaw: Math.PI }); window.__game.step(3);
        const s2 = k2.shield; out.grab = s2.grabbable === true && s2.tkGrab(null) !== false; s2.tkGrab({ hands: [], owner: g.player }); window.__game.step(3);
        out.ripped = !s2.alive && k2.rage && k2.alive;
        g.worldFX.damage(k2, 9999, 'blast', g.player, k2.center, null); window.__game.step(3);
        out.dead = !k2.alive;
        return out;
      });
      console.log('knight', JSON.stringify(r));
      H.assert(r.shield && r.counted === 1, 'knight carries a shield prop (not counted as an enemy)');
      H.assert(r.front < r.back * 0.6 && r.soak > 0, 'frontal blasts are soaked by the shield');
      H.assert(r.broken && r.rage && r.dyn > 0, 'broken shield becomes debris and enrages the knight');
      H.assert(r.grab && r.ripped && r.dead, 'telekinesis rips the shield away');
      await errs('knight');
    }

    // ---------------------------------------------------------------- shaman heals and summons
    if (want('shaman')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game;
        const s = A.spawn('shaman', 0, -19, { yaw: Math.PI }), a = A.spawn('golem', 2, -15, { yaw: Math.PI });
        a.hp = 8; s.summonT = 2.5; s.barrierT = 0.5;
        const n = A.until(() => s.healed > 6, 300);
        const n2 = A.until(() => s.summons > 0, 400);
        return { frames: n, healed: s.healed, hp: a.hp, frames2: n2, summons: s.summons, wisps: g.actors.list.filter((x) => x.type === 'wisp' && x.team === 'enemy').length, barrier: a.barrier > 0 || a.hp > 8 };
      });
      console.log('shaman', JSON.stringify(r));
      H.assert(r.healed > 6, 'shaman healed its ally');
      H.assert(r.summons > 0 && r.wisps > 0, 'shaman summoned a wisp');
      await errs('shaman');
    }

    // ---------------------------------------------------------------- rubble: walking through debris is harmless, thrown debris hurts
    if (want('rubble')) {
      const r = await t.eval(() => {
        A.reset(); const G = window.__game, g = G.game;
        const a = A.spawn('golem', 0, -6); G.step(3);
        g.worldFX.damage(a, 999, 'blast', g.player, a.center, null); G.step(50, 1 / 36);
        const b = A.spawn('golem', 0, -10, { yaw: Math.PI });
        G.step(170, 1 / 36);
        const out = { walkHp: b.hp, max: b.maxHp, d: b.position.distanceTo(g.player.position) };
        b.think = () => { b.stop(); }; G.step(10, 1 / 36);
        let rock = null; for (const p of g.pieces.dyn) if (p.alive && !p.fading && (!rock || p.mass > rock.mass)) rock = p;
        if (rock) {
          const from = b.center.clone(); from.x += 4; from.y += 0.3;
          rock.body.setTranslation({ x: from.x, y: from.y, z: from.z }, true); rock.body.setLinvel({ x: -15, y: 0.8, z: 0 }, true); rock.thrower = g.player;
          G.step(30, 1 / 72);
        }
        out.rock = rock ? +rock.mass.toFixed(0) : 0; out.hitHp = b.hp;
        return out;
      });
      console.log('rubble', JSON.stringify(r));
      H.assert(r.walkHp === r.max, 'walking through rubble does not hurt an actor');
      H.assert(r.rock > 0 && r.hitHp < r.max, 'debris thrown at an actor hurts it');
      // a kill dealt by a telekinesis-thrown actor carries via = that actor (Progress: thrown kills / golem toss)
      const tk = await t.eval(() => {
        A.reset(); const G = window.__game, g = G.game;
        const gol = A.spawn('golem', 0, -6), w = A.spawn('wisp', 1.5, -6); G.step(3);
        let ev = null; const off = g.events.on('kill', (e) => { if (e.target === w) ev = e; });
        w.hp = 1; gol.thrower = g.player; gol.onThrownImpact(16, w);
        off?.();
        let late = null; const b = A.spawn('golem', 3, -8); G.step(40);
        const off2 = g.events.on('kill', (e) => { if (e.target === b) late = e; });
        g.worldFX.damage(b, 9999, 'blast', g.player, b.center, null); off2?.();
        return { killed: !w.alive, via: ev ? (ev.via ? ev.via.type : 'none') : 'noevent', viaThrower: !!(ev && ev.via && ev.via.thrower === g.player), lateVia: late ? !!late.via : 'noevent' };
      });
      console.log('thrown kill', JSON.stringify(tk));
      H.assert(tk.killed && tk.via === 'golem' && tk.viaThrower, 'kill by a thrown golem carries via = the golem');
      H.assert(tk.lateVia === false, 'an ordinary kill carries no via');
      await errs('rubble');
    }

    // ---------------------------------------------------------------- elites + level
    if (want('elite')) {
      const r = await t.eval(() => {
        A.reset(); const g = window.__game.game;
        const kinds = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];
        const as = kinds.map((e, i) => A.spawn('golem', (i - 2) * 2.2, -9, { yaw: Math.PI, elite: e, level: 3 }));
        window.__game.step(30, 1 / 36);
        const base = 60, out = { names: as.map((a) => a.name), hp: as[0].maxHp > base };
        const arm = as[3], h0 = arm.hp; g.worldFX.damage(arm, 50, 'fire', g.player, arm.center, null); out.armored = h0 - arm.hp;
        const n0 = A.alive(); g.worldFX.damage(as[4], 99999, 'blast', g.player, as[4].center, null); window.__game.step(4);
        out.split = A.alive() - (n0 - 1);
        return out;
      });
      console.log('elite', JSON.stringify(r));
      await shot('elites');
      H.assert(r.hp && r.armored < 20 && r.split >= 2, 'elite modifiers (armored soak, splitting) work');
      await errs('elite');
    }

    // ---------------------------------------------------------------- perf: 12 golems + 4 wisps + 2 brutes
    if (want('perf')) {
      const r = await t.eval(() => {
        A.reset(); const G = window.__game, g = G.game;
        for (let i = 0; i < 12; i++) A.spawn('golem', (i % 6 - 2.5) * 3, -14 - Math.floor(i / 6) * 4, { yaw: Math.PI });
        for (let i = 0; i < 4; i++) A.spawn('wisp', (i - 1.5) * 5, -18);
        for (let i = 0; i < 2; i++) A.spawn('brute', (i - 0.5) * 12, -26, { yaw: Math.PI });
        G.step(50, 1 / 36);
        let frame = 0, ai = 0, n = 60;
        for (let i = 0; i < n; i++) { G.step(1, 1 / 72); frame += g.frameMs; ai += g.actors.stats().ms; }
        return { frameMs: +(frame / n).toFixed(2), actorsMs: +(ai / n).toFixed(3), calls: g.renderer.info.render.calls, tris: g.renderer.info.render.triangles, stats: g.actors.stats() };
      });
      console.log('perf 12 golems + 4 wisps + 2 brutes', JSON.stringify(r));
      await shot('horde');
      H.assert(r.actorsMs < 6, 'actor update stays cheap');
      const base = await t.eval(() => { A.clear(); const G = window.__game, g = G.game; G.step(20, 1 / 72); let f = 0; for (let i = 0; i < 30; i++) { G.step(1, 1 / 72); f += g.frameMs; } return { frameMs: +(f / 30).toFixed(2), calls: g.renderer.info.render.calls }; });
      console.log('perf empty scene', JSON.stringify(base), 'actor draw calls', r.calls - base.calls);
      await errs('perf');
    }
    await errs('end');
  } finally { await t.close(); }
});
