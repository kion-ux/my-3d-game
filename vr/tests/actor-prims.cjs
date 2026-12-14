// Actor primitives (MS2) + ally orders: driven / mounted bodies (drake, morph host), setScale, hidden, petrify ->
// stone shatter, decoys, and the follow / hold / stay / guard / focus orders on the existing summons.
// Usage: timeout 900 nice -n 10 node tests/actor-prims.cjs [only=mount|scale|stone|hidden|decoy|orders] [noshots]
// Screenshots go to $SHOTS_DIR (default tests/shots) as prims-*.png.
const H = require('./lib/harness.cjs');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);
const SHOTS = !process.argv.includes('noshots');
const on = (k) => !ONLY || ONLY.split(',').includes(k);

H.run('actor-prims', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    await t.step(30);
    await t.eval(async () => {
      const G = window.__game, g = G.game, T = G.THREE;
      window.ORD = await import('/src/actors/allyOrders.js');
      window.AAI = await import('/src/actors/allyAI.js');
      g.player.invulnerable = true;
      window.A = {
        base: new T.Vector3(g.player.position.x, 0, g.player.position.z),
        at(dx, dz) { const p = new T.Vector3(this.base.x + dx, 0, this.base.z + dz); p.y = g.terrain.heightAt(p.x, p.z); return p; },
        spawn(type, dx, dz, o = {}) { return g.actors.spawn(type, this.at(dx, dz), { yaw: 0, instant: true, ...o }); },
        clear() { g.actors.clear(); g.pieces?.clearAll?.(); g.projectiles?.clear?.(); },
        look(dx, dy, dz, dist = 5, h = 1.4) { const p = this.at(dx, dz + dist); G.teleport(p.x, p.y, p.z, 0); G.look(0, Math.atan2(dy - h, dist) * 0.9); },
        h(a) { return a.position.y - g.terrain.heightAt(a.position.x, a.position.z); },
      };
    });
    const shot = async (name) => { if (!SHOTS) return; await t.step(2); await t.shot(`prims-${name}`); };
    const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 5)); H.assert(e.length === 0, `no runtime errors (${where})`); };

    // ------------------------------------------------------------------ mounted drake (drake_rider API) + morph host
    if (on('mount')) {
      const r = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE;
        A.clear(); A.look(0, 3, -8, 10);
        const d = A.spawn('drake', 0, -8, { summoner: g.player, team: g.player.team, life: 0 });
        const foe = A.spawn('golem', 6, -8, { team: 'enemy' });
        G.step(30);
        let fwd = 0; d.onMountedDamage = (amt) => { fwd += amt; };
        d.mounted = true;
        const st0 = { state: d.state, noTarget: d.noTarget, mounted: d.mounted };
        // the rider spell writes position + yaw + attitude every frame: a straight climbing path at 6 m/s
        const p0 = d.position.clone(); let maxErr = 0;
        for (let i = 1; i <= 72; i++) {
          d.position.set(p0.x, p0.y + 3 + i * 0.02, p0.z - i * (6 / 72)); d.yaw = 0; d.flapRate = 0.6; d.bank = 0.2; d.pitch = 0.1;
          const want = d.position.clone();
          G.step(1);
          maxErr = Math.max(maxErr, d.position.distanceTo(want));
        }
        const vel = d.velocity.length();
        const hp0 = d.hp;
        g.worldFX.damage(d, 20, 'fire', foe, d.center, null);
        const foeTarget = foe.findTarget();
        const res = { st0, maxErr, vel, hpKept: d.hp === hp0, fwd, foeTargetIsDrake: foeTarget === d, groups: d.collider.collisionGroups() };
        d.mounted = false;
        G.step(2);
        res.after = { state: d.state, noTarget: d.noTarget, groups: d.collider.collisionGroups() };
        const q = d.position.clone();
        G.step(72 * 2);
        res.movedAlone = d.position.distanceTo(q);
        window.__drake = d;
        return res;
      });
      console.log('mounted drake', JSON.stringify(r));
      H.assert(r.st0.state === 'mounted' && r.st0.noTarget && r.st0.mounted, 'mounted: state mounted, noTarget');
      H.assert(r.maxErr < 1e-4, 'mounted: the caller drives the position exactly (no AI / own motion)');
      H.assert(Math.abs(r.vel - Math.hypot(6, 1.44)) < 0.3, `mounted: velocity derived from the driven motion (${r.vel.toFixed(2)})`);
      H.assert(r.hpKept && Math.abs(r.fwd - 20 * 1) < 1e-6, 'mounted: damage forwarded to onMountedDamage, hp untouched');
      H.assert(!r.foeTargetIsDrake, 'mounted: enemies do not target the mount');
      H.assert(r.after.state === 'climb' && !r.after.noTarget && r.after.groups !== r.groups, 'unmounted: climbs away, targetable, normal collision groups');
      H.assert(r.movedAlone > 3, 'unmounted: flies on its own again');
      // morph host: a wolf as the body of the player
      const m = await t.eval(() => {
        const G = window.__game, g = G.game;
        A.clear(); A.look(0, 0.6, -4, 4);
        g.player.invulnerable = false; g.player.hp = 100;
        const w = A.spawn('wolf', 0, -4, { morphHost: g.player, summoner: g.player, team: g.player.team, life: 0 });
        G.step(5);
        const res = { mounted: w.mounted, noTarget: w.noTarget, life: w.life };
        const p0 = w.position.clone(); let ground = 0, n = 0;
        for (let i = 1; i <= 120; i++) {
          const x = p0.x + i * (4 / 72); w.position.set(x, g.terrain.heightAt(x, p0.z), p0.z); w.yaw = -Math.PI / 2;
          G.step(1);
          if (w.grounded) ground++; n++;
        }
        res.groundedFrac = ground / n; res.speed = Math.hypot(w.velocity.x, w.velocity.z);
        const hp0 = g.player.hp;
        g.worldFX.damage(w, 15, 'magic', null, w.center, null);
        res.playerLost = hp0 - g.player.hp; res.wolfHp = w.hp === w.maxHp;
        res.isMine = g.net?.allies?._isMine ? g.net.allies._isMine(w) : null;
        g.player.invulnerable = true; g.player.hp = 100;
        window.__mw = w;
        return res;
      });
      console.log('morph host wolf', JSON.stringify(m));
      H.assert(m.mounted && m.noTarget && m.life === 0, 'morphHost: born mounted, noTarget, no lifetime');
      H.assert(m.groundedFrac > 0.9 && Math.abs(m.speed - 4) < 0.4, 'morphHost: driven along the ground, grounded, speed from motion');
      H.assert(m.playerLost > 10 && m.wolfHp, 'morphHost: hits on the body go to the host (player) hp');
      H.assert(m.isMine !== true, 'morph body not replicated as an ally row');
      await t.eval(() => { const w = window.__mw, p = A.at(0.6, -3); w.position.copy(p); w.yaw = 2.4; window.__game.step(2); });
      await shot('morph-wolf');
      await errs('mount');
    }

    // ------------------------------------------------------------------ setScale
    if (on('scale')) {
      const types = ['golem', 'knight', 'wolf', 'brute'];
      for (const s of [0.4, 2.5]) {
        const r = await t.eval(([types, s]) => {
          const G = window.__game, g = G.game, T = G.THREE;
          const out = [];
          for (const type of types) {
            A.clear();
            const a = A.spawn(type, 0, -10, { team: 'dummy' });
            a.aiPaused = true;
            G.step(10);
            a.hp = a.maxHp * 0.5;
            const r0 = a.radius, h0 = a.height, m0 = a.mass, max0 = a.maxHp, parts0 = a.rig.parts.map((p) => p.radius);
            a.setScale(s);
            const frac = a.hp / a.maxHp;
            G.step(72 * 2);
            const col = a.collider;
            const half = col.shape.halfHeight ?? 0, rad = col.shape.radius;
            // hit volume: a ray at chest height from 6 m in front must hit this actor's capsule at 6 - radius
            const o = new T.Vector3(a.position.x + 6 + a.radius, a.position.y + a.height * 0.45, a.position.z), dir = new T.Vector3(-1, 0, 0);
            const hit = g.physics.raycast(o, dir, 20, {});
            const hitMe = hit && hit.owner && hit.owner.combatant === a;
            const hitD = hit ? hit.distance : -1;
            // above the head: nothing of this actor
            const o2 = new T.Vector3(a.position.x + 6, a.position.y + a.height * 1.25 + 0.15, a.position.z);
            const hit2 = g.physics.raycast(o2, dir, 20, {});
            const over = !!(hit2 && hit2.owner && hit2.owner.combatant === a);
            out.push({ type, s, ground: +A.h(a).toFixed(3), frac: +frac.toFixed(3), r: +(a.radius / r0).toFixed(3), h: +(a.height / h0).toFixed(3), m: +(a.mass / m0).toFixed(3), maxHp: [max0, a.maxHp], capH: +(2 * half + 2 * rad).toFixed(3), height: +a.height.toFixed(3), rad: +rad.toFixed(3), hitMe, hitD: +hitD.toFixed(3), over, parts: a.rig.parts.map((p, i) => +(p.radius / parts0[i]).toFixed(3)), partColR: a.rig.parts.map((p) => +p.collider.shape.radius.toFixed(3)), rigS: a.rig.scale, alive: a.alive });
          }
          return out;
        }, [types, s]);
        for (const x of r) {
          console.log('scale', JSON.stringify(x));
          H.assert(x.alive, `${x.type} x${s}: alive`);
          H.assert(Math.abs(x.ground) < 0.12 * Math.max(1, s), `${x.type} x${s}: feet on the ground (${x.ground})`);
          H.assert(Math.abs(x.frac - 0.5) < 0.01, `${x.type} x${s}: hp fraction kept`);
          H.assert(Math.abs(x.r - s) < 1e-3 && Math.abs(x.h - s) < 1e-3 && Math.abs(x.m - s * s * s) < 1e-2 && x.rigS === s, `${x.type} x${s}: radius / height / mass / rig`);
          H.assert(Math.abs(x.capH - Math.max(x.height, 2 * x.rad)) < 0.12 * s + 0.02, `${x.type} x${s}: capsule spans the height (${x.capH} vs ${x.height})`);
          H.assert(x.hitMe && Math.abs(x.hitD - 6) < 0.15 * s + 0.1, `${x.type} x${s}: ray hits the scaled capsule surface (${x.hitD})`);
          H.assert(!x.over, `${x.type} x${s}: nothing of it above its head`);
          H.assert(x.parts.every((k) => Math.abs(k - s) < 1e-3), `${x.type} x${s}: part colliders scaled`);
        }
      }
      // AI still walks at the new scale; portrait of 0.4 / 1 / 2.5
      const w = await t.eval(() => {
        const G = window.__game, g = G.game;
        A.clear(); g.player.invulnerable = true;
        const a = A.spawn('golem', 0, -14, { team: 'enemy' }); a.setScale(0.4);
        const b = A.spawn('golem', 3, -16, { team: 'enemy' }); b.setScale(2.5);
        const p0 = a.position.clone(), q0 = b.position.clone();
        G.step(72 * 3);
        const r = { tinyMoved: a.position.distanceTo(p0), bigMoved: b.position.distanceTo(q0), tinyGround: A.h(a), bigGround: A.h(b) };
        A.clear(); A.look(0, 1.6, -7, 9);
        A.spawn('golem', -2.2, -7, { team: 'dummy', yaw: 0.3 }).setScale(0.4);
        A.spawn('golem', -0.6, -7, { team: 'dummy', yaw: 0.1 });
        A.spawn('golem', 2.4, -8, { team: 'dummy', yaw: -0.3 }).setScale(2.5);
        for (const x of g.actors.list) x.aiPaused = true;
        return r;
      });
      console.log('scaled walk', JSON.stringify(w));
      H.assert(w.tinyMoved > 1 && w.bigMoved > 1, 'scaled golems still walk');
      H.assert(Math.abs(w.tinyGround) < 0.15 && Math.abs(w.bigGround) < 0.3, 'walking scaled golems stay on the ground');
      await t.step(30);
      await shot('scale-0.4-1-2.5');
      await errs('scale');
    }

    // ------------------------------------------------------------------ petrify -> stone shatter
    if (on('stone')) {
      const r = await t.eval(() => {
        const G = window.__game, g = G.game;
        A.clear(); A.look(0, 1.2, -4, 5);
        const k = A.spawn('knight', -0.9, -4, { team: 'enemy', yaw: 0.3 });
        const k2 = A.spawn('knight', 1.1, -4.4, { team: 'enemy', yaw: -0.3 });
        G.step(20);
        k2.setStone(0.5);
        const ev = []; g.events.on('actor:petrify', (e) => ev.push(e.on));
        k.setStone(1, g.player);
        for (const x of g.actors.list) if (x !== k) x.aiPaused = true;
        return { petrified: k.petrified, paused: k.aiPaused, ev, half: k2.petrified, halfStone: k2.stone };
      });
      console.log('petrify', JSON.stringify(r));
      H.assert(r.petrified && r.paused && r.ev.length === 1 && r.ev[0] === true && !r.half && r.halfStone === 0.5, 'setStone(1) petrifies (aiPaused, event); 0.5 does not');
      await t.step(30);
      await shot('stone-statue');
      const s = await t.eval(() => {
        const G = window.__game, g = G.game;
        const k = g.actors.list.find((a) => a.petrified && a.type === 'knight');
        g.player.invulnerable = false; g.player.hp = 100;
        const p0 = k.position.clone();
        G.step(72 * 2);
        const moved = k.position.distanceTo(p0);
        const hp0 = k.hp;
        const cut = g.worldFX.damage(k, 30, 'cut', g.player, k.center, null);
        const imp = g.worldFX.damage(k, 4, 'impact', g.player, k.center, null);
        const kills = []; g.events.on('kill', (e) => { if (e.target === k) kills.push({ stone: e.stone, type: e.type }); });
        const dyn0 = g.pieces.stats().dynamic;
        g.worldFX.damage(k, 999, 'blast', g.player, k.center, null);
        G.step(3);
        const dyn = g.pieces.stats().dynamic - dyn0;
        g.player.invulnerable = true; g.player.hp = 100;
        return { moved, playerHp: g.player.hp, cut, imp: +imp.toFixed(2), hpDrop: +(hp0 - k.hp).toFixed(2), alive: k.alive, kills, dyn, listed: g.actors.list.includes(k) };
      });
      console.log('statue', JSON.stringify(s));
      H.assert(s.moved < 0.05, 'statue does not move');
      H.assert(s.cut === 0 && Math.abs(s.imp - 10) < 0.6, 'blades skate off stone, blows x2.5');
      H.assert(!s.alive && s.kills.length === 1 && s.kills[0].stone === true, 'lethal hit: one kill event marked stone');
      H.assert(s.dyn >= 8, `statue shattered into pieces (${s.dyn})`);
      await t.step(20);
      await shot('stone-shattered');
      const c = await t.eval(() => {
        const G = window.__game, g = G.game;
        G.step(72);
        const k = g.actors.list.find((a) => a.petrified && a.type === 'knight');
        return { stillListed: !!k, n: g.actors.list.length };
      });
      H.assert(!c.stillListed, 'shattered statue removed from the actor list');
      // shatter('stone') on a living actor + debris cleanup
      const d = await t.eval(() => {
        const G = window.__game, g = G.game;
        A.clear();
        const a = A.spawn('golem', 0, -6, { team: 'enemy' });
        G.step(5);
        const dyn0 = g.pieces.stats().dynamic;
        a.shatter('stone', g.player);
        G.step(3);
        const dyn = g.pieces.stats().dynamic - dyn0;
        G.step(72);
        const listed = g.actors.list.includes(a);
        g.pieces.clearAll?.();
        G.step(2);
        return { dyn, alive: a.alive, petrified: a.petrified, listed, after: g.pieces.stats().dynamic };
      });
      console.log('shatter(stone)', JSON.stringify(d));
      H.assert(!d.alive && d.petrified && d.dyn >= 8 && !d.listed, 'shatter("stone") kills, petrifies, makes pieces, removes the actor');
      H.assert(d.after === 0, 'stone debris cleaned up by pieces.clearAll');
      await errs('stone');
    }

    // ------------------------------------------------------------------ hidden
    if (on('hidden')) {
      const r = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE;
        A.clear();
        const a = A.spawn('golem', 0, -6, { team: 'enemy' });
        const w = A.spawn('wolf', 2, -2, { team: g.player.team, summoner: g.player });
        G.step(10);
        a.hidden = true;
        G.step(2);
        const o = new T.Vector3(a.position.x + 5, a.position.y + a.height * 0.5, a.position.z);
        const hit = g.physics.raycast(o, new T.Vector3(-1, 0, 0), 10, {});
        const res = { noTarget: a.noTarget, enabled: a.collider.isEnabled(), rayHits: !!(hit && hit.owner && hit.owner.combatant === a), wolfTarget: w.findTarget() === a, vis: a.rig.chunks.filter((c) => c.alive && c.inst >= 0).some((c) => g.actors.renderer.batches[c.layer].getVisibleAt(c.inst)) };
        a.hidden = false;
        G.step(2);
        const hit2 = g.physics.raycast(o, new T.Vector3(-1, 0, 0), 10, {});
        res.after = { noTarget: a.noTarget, enabled: a.collider.isEnabled(), rayHits: !!(hit2 && hit2.owner && hit2.owner.combatant === a), vis: a.rig.chunks.filter((c) => c.alive && c.inst >= 0 && c.visible).every((c) => g.actors.renderer.batches[c.layer].getVisibleAt(c.inst)) };
        return res;
      });
      console.log('hidden', JSON.stringify(r));
      H.assert(r.noTarget && !r.enabled && !r.rayHits && !r.wolfTarget && !r.vis, 'hidden: invisible, no collider, not targeted');
      H.assert(!r.after.noTarget && r.after.enabled && r.after.rayHits && r.after.vis, 'unhidden: back to normal');
      await errs('hidden');
    }

    // ------------------------------------------------------------------ decoys
    if (on('decoy')) {
      const r = await t.eval(() => {
        const G = window.__game, g = G.game, T = G.THREE;
        A.clear();
        g.player.invulnerable = false;
        const a = A.spawn('golem', 0, -12, { team: 'enemy' });
        G.step(5);
        const before = a.findTarget() === g.player;
        let hits = 0;
        const d = { position: A.at(0, -9), center: A.at(0, -9).setY(A.at(0, -9).y + 1), alive: true, team: g.player.team, radius: 0.3,
          getAimPoint(out) { return out.copy(this.center); }, damage(x) { hits += x; return x; }, applyImpulse() {} };
        AAI.addDecoy(d);
        const lured = a.findTarget() === d;
        G.step(72 * 4);
        const res = { before, lured, hits, golemTarget: a.target === d };
        AAI.removeDecoy(d);
        res.afterRemove = a.findTarget() === g.player;
        g.player.invulnerable = true; g.player.hp = 100;
        return res;
      });
      console.log('decoy', JSON.stringify(r));
      H.assert(r.before && r.lured && r.afterRemove, 'enemy target choice includes registered decoys');
      H.assert(r.hits > 0, 'the golem attacked the decoy');
      await errs('decoy');
    }

    // ------------------------------------------------------------------ ally orders on the existing summons
    if (on('orders')) {
      // setup: player at base, 2 wolves + spirit knight + drake; enemies: near (7 m) and far (24 m), frozen
      const setup = async () => t.eval(() => {
        const G = window.__game, g = G.game;
        A.clear(); ORD.clear(g.player);
        const pp = A.at(0, 0); G.teleport(pp.x, pp.y, pp.z, 0);
        const S = { summoner: g.player, team: g.player.team };
        window.AL = [A.spawn('wolf', 1.5, 1, S), A.spawn('wolf', -1.5, 1, S), A.spawn('spirit_knight', 0, 2, S), A.spawn('drake', 0, 4, { ...S, life: 0 })];
        window.EN = { near: A.spawn('golem', 0, -7, { team: 'enemy' }), far: A.spawn('golem', 14, -20, { team: 'enemy' }) };
        for (const e of Object.values(EN)) { e.aiPaused = true; e.maxHp = e.hp = 1e6; }
        G.step(10);
      });
      // follow (default): everyone goes for the near one
      await setup();
      const f = await t.eval(() => {
        const G = window.__game; G.step(36);
        return AL.map((a) => a.target === EN.near);
      });
      console.log('follow targets near', JSON.stringify(f));
      H.assert(f.filter(Boolean).length >= 3, 'follow (default): the summons engage the near enemy');
      // focus: switch to the far one in < 0.2 s
      const fo = await t.eval(() => {
        const G = window.__game, g = G.game;
        ORD.set(g.player, 'focus', { target: EN.far });
        let frames = -1;
        for (let i = 1; i <= 14; i++) { G.step(1); if (frames < 0 && AL.every((a) => a.target === EN.far)) frames = i; }
        G.step(72 * 9);           // the spirit knight walks ~3 m/s: 26 m away
        const dist = AL.map((a) => +Math.hypot(a.position.x - EN.far.position.x, a.position.z - EN.far.position.z).toFixed(1));
        const dmg = 1e6 - EN.far.hp;
        return { frames, dist, dmg, nearDmg: 1e6 - EN.near.hp };
      });
      console.log('focus', JSON.stringify(fo));
      H.assert(fo.frames > 0 && fo.frames / 72 < 0.2, `focus: every summon switched within ${(fo.frames / 72).toFixed(3)} s`);
      H.assert(fo.dist.slice(0, 3).every((d) => d < 6), 'focus: the walkers reached the far target (beyond the knight leash)');
      H.assert(fo.dmg > 0, 'focus: the far target took damage');
      await shot('order-focus');
      // hold: at a point 10 m east; the player walks 25 m west; the summons stay at the point
      await setup();
      const ho = await t.eval(() => {
        const G = window.__game, g = G.game;
        EN.near.aiPaused = true; EN.far.die(null, 'magic'); EN.near.die(null, 'magic');
        G.step(5);
        const P = A.at(10, 0);
        ORD.set(g.player, 'hold', { point: P });
        const q = A.at(-25, 0); G.teleport(q.x, q.y, q.z, 0);
        G.step(72 * 8);
        const dP = AL.map((a) => +Math.hypot(a.position.x - P.x, a.position.z - P.z).toFixed(1));
        const dPl = AL.map((a) => +Math.hypot(a.position.x - g.player.position.x, a.position.z - g.player.position.z).toFixed(1));
        // an enemy inside the zone is engaged, one outside is not
        const inZ = A.spawn('golem', 14, 4, { team: 'enemy' }), outZ = A.spawn('golem', -20, 0, { team: 'enemy' });
        inZ.aiPaused = outZ.aiPaused = true; inZ.maxHp = inZ.hp = 1e6; outZ.maxHp = outZ.hp = 1e6;
        G.step(72 * 3);
        return { dP, dPl, inTargets: AL.filter((a) => a.target === inZ).length, outTargets: AL.filter((a) => a.target === outZ).length, inDmg: 1e6 - inZ.hp, outDmg: 1e6 - outZ.hp };
      });
      console.log('hold', JSON.stringify(ho));
      H.assert(ho.dP.slice(0, 3).every((d) => d < 4.5), 'hold: walkers keep to the hold point');
      H.assert(ho.dP[3] < 16, 'hold: the drake circles the hold point');
      H.assert(ho.dPl.slice(0, 3).every((d) => d > 25), 'hold: they did not follow the player');
      H.assert(ho.inTargets >= 2 && ho.outTargets === 0 && ho.outDmg === 0, 'hold: only the enemy inside the zone is engaged');
      await shot('order-hold');
      // guard: an enemy 12 m from the player next to the summons is ignored; one 4 m from the player is engaged
      await setup();
      const gu = await t.eval(() => {
        const G = window.__game, g = G.game;
        EN.near.die(null, 'magic'); EN.far.die(null, 'magic');
        G.step(5);
        ORD.set(g.player, 'guard');
        const away = A.spawn('golem', 12, 0, { team: 'enemy' }); away.aiPaused = true; away.maxHp = away.hp = 1e6;
        G.step(72 * 3);
        const r = { awayTargets: AL.filter((a) => a.target === away).length, awayDmg: 1e6 - away.hp };
        const close = A.spawn('golem', -3, -2, { team: 'enemy' }); close.aiPaused = true; close.maxHp = close.hp = 1e6;
        G.step(72 * 3);
        r.closeTargets = AL.filter((a) => a.target === close).length; r.closeDmg = 1e6 - close.hp;
        r.dPl = AL.slice(0, 3).map((a) => +Math.hypot(a.position.x - g.player.position.x, a.position.z - g.player.position.z).toFixed(1));
        // back to follow: the one 12 m away is engaged again
        ORD.set(g.player, 'follow'); close.die(null, 'magic');
        G.step(72 * 2);
        r.followAway = AL.filter((a) => a.target === away).length;
        return r;
      });
      console.log('guard', JSON.stringify(gu));
      H.assert(gu.awayTargets === 0 && gu.awayDmg === 0, 'guard: threats away from the summoner are ignored');
      H.assert(gu.closeTargets >= 3 && gu.closeDmg > 0, 'guard: a threat next to the summoner is engaged');
      H.assert(gu.followAway >= 3, 'follow again: back to the default behaviour');
      // stay: the summons stand where they are told and only fight what comes close
      await setup();
      const sy = await t.eval(() => {
        const G = window.__game, g = G.game;
        EN.near.die(null, 'magic'); EN.far.die(null, 'magic');
        G.step(5);
        const P = A.at(0, 3);
        ORD.set(g.player, 'stay', { point: P });
        const q = A.at(15, 15); G.teleport(q.x, q.y, q.z, 0);
        const e = A.spawn('golem', 6, 3, { team: 'enemy' }); e.aiPaused = true; e.maxHp = e.hp = 1e6;
        G.step(72 * 4);
        return { dP: AL.slice(0, 3).map((a) => +Math.hypot(a.position.x - P.x, a.position.z - P.z).toFixed(1)), eTargets: AL.filter((a) => a.target === e).length };
      });
      console.log('stay', JSON.stringify(sy));
      H.assert(sy.dP.every((d) => d < 4) && sy.eTargets === 0, 'stay: keep to the point, ignore a foe 6 m away');
      await t.eval(() => { ORD.clear(window.__game.game.player); A.clear(); });
      await errs('orders');
    }
  } finally {
    await t.close();
  }
});
