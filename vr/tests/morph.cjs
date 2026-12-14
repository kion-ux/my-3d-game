// Morph core (MS1): transformation forms registered by the test itself. Desktop: begin / end / death / respawn / mode
// change, capsule size + eye height at scale 0.3 / 1 / 3, movement set, form HP absorb + overflow, desktop revert (R),
// comfort fade, growing next to a wall / under a roof (no falling through, no getting stuck), a creature body form
// (morph host actor) and 100 begin / end cycles without leaks. Emulated XR (IWER): hands stay where the controllers
// are at scale 0.25 / 1 / 3.5 (no double scaling, history + velocity), eye height, the both-hands-at-the-face revert.
// Usage: timeout 900 nice -n 10 node tests/morph.cjs [only=desk|wall|body|xr] [noshots]
// Screenshots go to $SHOTS_DIR (default tests/shots) as morph-*.png. Later morph packages (MS4..MS6) extend this file.
const H = require('./lib/harness.cjs');
const ONLY = (process.argv.find((a) => a.startsWith('only=')) || '').slice(5);
const SHOTS = !process.argv.includes('noshots');
const on = (k) => !ONLY || ONLY.split(',').includes(k);

// in-page setup shared by both pages: test forms + helpers on window.MT
async function setup(t) {
  await t.eval(async () => {
    const G = window.__game, g = G.game;
    const M = window.MORPH = await import('/src/arsenal/lib/morph.js');
    window.CFG = await import('/src/core/config.js');
    window.PH = await import('/src/physics/Physics.js');
    const reg = (d) => { if (!M.formOf(d.id)) M.registerForm(d); };
    reg({ id: 't_giant', kind: 'self', name: '試験の巨人', hp: 50, bleed: 0.5, duration: Infinity, view: { scale: 3, ease: 0.6, tint: [0.9, 0.6, 0.3] } });
    reg({ id: 't_tiny', kind: 'self', name: '試験の小人', hp: 0, duration: Infinity, view: { scale: 0.3, ease: 0.6 } });
    reg({ id: 't_low', kind: 'self', name: '試験の低い目', hp: 0, duration: Infinity, view: { scale: 1, eye: 0.9, capsule: { r: 0.3, h: 0.95 }, ease: 0.3 }, motion: { speedScale: 1.8 } });
    reg({ id: 't_wolfbody', kind: 'body', name: '試験の獣', body: { type: 'wolf' }, hp: 80, duration: Infinity, view: { scale: 1, eye: 0.85, capsule: { r: 0.3, h: 0.95 }, ease: 0.3 } });
    g.player.infiniteMana = true;
    window.MT = {
      M, g, G,
      st() {
        const p = g.player, rig = g.rig, c = p.collider;
        return {
          form: M.active(p)?.id ?? null, lastEnd: p.morph.lastEnd, refusal: p.morph.lastRefusal,
          r: p.radius, h: p.height, colR: c.radius(), colHalf: c.halfHeight(), scale: rig.worldScale, shift: rig.eyeShift,
          eye: rig.head.y - p.position.y, feet: p.position.y, ground: g.terrain.heightAt(p.position.x, p.position.z),
          pos: p.position.toArray(), grounded: p.grounded, hp: p.hp, fhp: p.morph.hp, alive: p.alive,
          near: rig.camera.near, far: rig.camera.far, fog: g.scene.fog ? [g.scene.fog.near, g.scene.fog.far] : null,
          enabled: g.spells.localCaster.enabled, hands: g.spells.handView.visible, mf: g.net?.extras?.mf ?? null,
        };
      },
      clear() { g.actors.clear(); g.pieces?.clearAll?.(); g.projectiles?.clear?.(); },
      // a fixed box collider in the STATIC piece group (walls / roofs for the room tests)
      box(x, y, z, hx, hy, hz) {
        const R = window.PH.RAPIER, ph = g.physics;
        const b = ph.createBody(R.RigidBodyDesc.fixed().setTranslation(x, y, z));
        ph.createCollider(R.ColliderDesc.cuboid(hx, hy, hz).setCollisionGroups(window.CFG.COLLIDE.staticPiece), b, null);
        (this._boxes || (this._boxes = [])).push(b);
        return b;
      },
      unbox() { for (const b of this._boxes || []) g.physics.removeBody(b); this._boxes = []; },
    };
  });
}

H.run('morph', async () => {
  // =================================================================== desktop
  if (on('desk') || on('wall') || on('body')) {
    const t = await H.start({ query: 'test&mode=sandbox' });
    try {
      await t.step(30);
      await setup(t);
      const shot = async (name) => { if (!SHOTS) return; await t.step(2); await t.shot(`morph-${name}`); };
      const errs = async (where) => { const e = await t.errors(); if (e.length) console.log('errors', where, e.slice(0, 5)); H.assert(e.length === 0, `no runtime errors (${where})`); };

      if (on('desk')) {
        // ---------------------------------------------------------------- scale 0.3 / 1 / 3: capsule + eye + ground
        const sc = await t.eval(() => {
          const { M, g, G } = MT, p = g.player, out = {};
          MT.clear();
          G.teleport(p.position.x, null, p.position.z, 0); G.step(20);
          out.base = MT.st();
          for (const id of ['t_tiny', 't_giant']) {
            const st = M.begin(p, id);
            G.step(10);
            const mid = MT.st();
            G.step(60);
            out[id] = { ok: !!st, mid, end: MT.st(), fade: g.rig.fadeOpacity };
            M.end(p, 'revert'); G.step(60);
            out[id].back = MT.st();
          }
          return out;
        });
        for (const k of ['base', 't_tiny', 't_giant']) console.log(k, JSON.stringify(k === 'base' ? sc.base : { mid: { scale: sc[k].mid.scale, eye: sc[k].mid.eye }, end: sc[k].end, back: sc[k].back }));
        H.assert(Math.abs(sc.base.eye - 1.62) < 0.02 && sc.base.r === 0.28, `human eye 1.62 (${sc.base.eye.toFixed(3)})`);
        for (const [id, s] of [['t_tiny', 0.3], ['t_giant', 3]]) {
          const e = sc[id].end, b = sc[id].back;
          H.assert(sc[id].ok && e.form === id, `${id}: begins`);
          H.assert(Math.abs(e.scale - s) < 1e-6, `${id}: view scale ${s} after the ease (${e.scale})`);
          H.assert(sc[id].mid.scale > Math.min(1, s) && sc[id].mid.scale < Math.max(1, s), `${id}: eases (mid ${sc[id].mid.scale.toFixed(3)})`);
          H.assert(Math.abs(e.r - 0.28 * s) < 1e-4 && Math.abs(e.colR - 0.28 * s) < 1e-4, `${id}: capsule radius x${s} (${e.colR})`);
          H.assert(Math.abs(e.colHalf * 2 + e.colR * 2 - 1.7 * s) < 1e-3, `${id}: capsule height x${s}`);
          H.assert(Math.abs(e.eye - 1.62 * s) < 0.03, `${id}: eye height ${(1.62 * s).toFixed(2)} (${e.eye.toFixed(3)})`);
          H.assert(Math.abs(e.feet - e.ground) < 0.15 && e.grounded, `${id}: stands on the ground (feet ${e.feet.toFixed(2)} ground ${e.ground.toFixed(2)})`);
          H.assert(Math.abs(e.near - 0.05 / s) < 1e-6 && Math.abs(e.far - 400 / s) < 1e-3, `${id}: clip distances constant in world metres`);
          H.assert(e.fog && Math.abs(e.fog[0] * s - sc.base.fog[0]) < 0.5, `${id}: fog range constant in world metres (${e.fog[0].toFixed(1)} x ${s})`);
          H.assert(!e.enabled && !e.hands, `${id}: spells suspended while transformed`);
          H.assert(b.form === null && b.r === 0.28 && Math.abs(b.eye - 1.62) < 0.02 && b.scale === 1 && b.enabled && b.hands, `${id}: end restores everything`);
          H.assert(Math.abs(b.feet - b.ground) < 0.15, `${id}: back on the ground after the end`);
        }
        H.assert(sc.t_giant.fade === 0 && sc.t_tiny.fade === 0, 'fade gone after the ease');

        // shots: same spot, three scales, looking at the village
        if (SHOTS) {
          for (const [id, name] of [[null, 'scale1'], ['t_tiny', 'scale03'], ['t_giant', 'scale3']]) {
            await t.eval((id) => { const { M, g, G } = MT; G.look(0.6, -0.12); if (id) M.begin(g.player, id, { quiet: true }); G.step(90); }, id);
            await shot(name);
            await t.eval(() => { MT.M.end(MT.g.player, 'revert'); MT.G.step(60); });
          }
        }

        // ---------------------------------------------------------------- comfort fade on / off
        const fade = await t.eval(() => {
          const { M, g, G } = MT, p = g.player;
          M.begin(p, 't_giant'); G.step(12); const a = g.rig.fadeOpacity; G.step(80); const a2 = g.rig.fadeOpacity; M.end(p, 'revert'); G.step(80);
          g.settings.morphComfort = 'none';
          M.begin(p, 't_giant'); G.step(12); const b = g.rig.fadeOpacity; M.end(p, 'revert'); G.step(80);
          g.settings.morphComfort = 'fade';
          return { a, a2, b };
        });
        console.log('fade', JSON.stringify(fade));
        H.assert(fade.a > 0.1 && fade.a2 === 0, 'comfort fade shows during the ease and clears');
        H.assert(fade.b === 0, 'settings.morphComfort none: no fade');

        // ---------------------------------------------------------------- movement set swap
        const mv = await t.eval(() => {
          const { M, g, G } = MT, p = g.player;
          const run = (id) => {
            G.teleport(MT.g.player.position.x, null, MT.g.player.position.z, 0); G.look(0, 0); G.step(10);
            if (id) { M.begin(p, id, { quiet: true }); G.step(80); }
            const x0 = p.position.x, z0 = p.position.z;
            G.press('KeyW'); G.step(72); G.press('KeyW', false);
            const d = Math.hypot(p.position.x - x0, p.position.z - z0);
            if (id) M.end(p, 'revert');
            G.step(60);
            // walk back so the next run starts in open ground
            G.teleport(x0, null, z0, 0); G.step(5);
            return d;
          };
          return { human: run(null), giant: run('t_giant'), low: run('t_low') };
        });
        console.log('move', JSON.stringify(mv));
        H.assert(mv.human > 2.6 && mv.human < 3.6, `human walks ~3.2 m/s (${mv.human.toFixed(2)})`);
        H.assert(mv.giant / mv.human > 1.5 && mv.giant / mv.human < 1.9, `giant walks x sqrt(3) (${(mv.giant / mv.human).toFixed(2)})`);
        H.assert(mv.low / mv.human > 1.6 && mv.low / mv.human < 2.0, `form speedScale 1.8 (${(mv.low / mv.human).toFixed(2)})`);
        const low = await t.eval(() => { const { M, g, G } = MT; M.begin(g.player, 't_low', { quiet: true }); G.step(40); const s = MT.st(); M.end(g.player, 'revert'); G.step(40); return s; });
        H.assert(Math.abs(low.eye - 0.9) < 0.03 && Math.abs(low.colR - 0.3) < 1e-4 && Math.abs(low.shift - (0.9 - 1.62)) < 1e-3, `form eye 0.9 / capsule 0.3 x 0.95 (${low.eye.toFixed(3)})`);

        // ---------------------------------------------------------------- form HP absorb + overflow
        const hp = await t.eval(() => {
          const { M, g, G } = MT, p = g.player;
          p.hp = p.maxHp; M.begin(p, 't_giant', { quiet: true }); G.step(5);
          const r1 = p.damage(30, 'magic', null);
          const a = { hp: p.hp, fhp: p.morph.hp, r1 };
          const r2 = p.damage(40, 'magic', null);
          const b = { hp: p.hp, fhp: p.morph.hp, form: M.active(p)?.id ?? null, r2 };
          G.step(2);
          const c = MT.st();
          G.step(60);
          return { a, b, c };
        });
        console.log('absorb', JSON.stringify(hp));
        H.assert(hp.a.hp === 100 && hp.a.fhp === 20 && hp.a.r1 === 0, 'form HP absorbs the first 30');
        H.assert(Math.abs(hp.b.hp - 90) < 1e-6 && hp.b.fhp === 0, `overflow (40-20) x 0.5 reaches the player (${hp.b.hp})`);
        H.assert(hp.c.form === null && hp.c.lastEnd === 'hp' && hp.c.r === 0.28, 'pool broken -> form ends (hp)');

        // ---------------------------------------------------------------- death / respawn / mode change / desktop R
        const life = await t.eval(() => {
          const { M, g, G } = MT, p = g.player, out = {};
          M.begin(p, 't_tiny', { quiet: true }); G.step(5);
          p.damage(5000, 'magic', null);
          out.death = { form: M.active(p)?.id ?? null, lastEnd: p.morph.lastEnd, alive: p.alive, r: p.radius, scale: g.rig.worldScale };
          G.step(72 * 5);
          out.respawned = { alive: p.alive, st: MT.st() };
          M.begin(p, 't_giant', { quiet: true }); G.step(5);
          p.respawn(p.position.clone()); G.step(2);
          out.respawn = { form: M.active(p)?.id ?? null, lastEnd: p.morph.lastEnd };
          G.step(60);
          M.begin(p, 't_giant', { quiet: true }); G.step(30);
          g.modes.start('sandbox'); G.step(5);
          out.mode = { st: MT.st() };
          G.step(30);
          M.begin(p, 't_giant', { quiet: true }); G.step(3);
          G.press('KeyR'); G.step(2); G.press('KeyR', false);
          out.revert = { form: M.active(p)?.id ?? null, lastEnd: p.morph.lastEnd };
          G.step(60);
          return out;
        });
        console.log('life', JSON.stringify(life));
        H.assert(life.death.form === null && life.death.lastEnd === 'death' && !life.death.alive && life.death.r === 0.28, 'death ends the form');
        H.assert(life.respawned.alive && life.respawned.st.form === null && life.respawned.st.scale === 1 && Math.abs(life.respawned.st.eye - 1.62) < 0.02, 'respawns as a human');
        H.assert(life.respawn.form === null && life.respawn.lastEnd === 'respawn', 'respawn ends the form');
        H.assert(life.mode.st.form === null && life.mode.st.scale === 1 && life.mode.st.r === 0.28 && life.mode.st.enabled !== false, 'mode change ends it at once');
        H.assert(life.revert.form === null && life.revert.lastEnd === 'revert', 'desktop R reverts');
        await errs('desktop');
      }

      if (on('wall')) {
        // ---------------------------------------------------------------- growing next to a wall / under a roof
        const room = await t.eval(() => {
          const { M, g, G } = MT, p = g.player, out = {};
          MT.clear();
          const x = p.position.x, z = p.position.z, y = g.terrain.heightAt(x, z);
          G.teleport(x, y, z, 0); G.step(10);
          // wall 0.45 m to the right (x+), 6 m long, 6 m high
          MT.box(x + 0.45 + 0.2, y + 3, z, 0.2, 3, 3); G.step(2);
          const st = M.begin(p, 't_giant', { quiet: true }); G.step(80);
          const s1 = MT.st();
          out.wall = { ok: !!st, dx: p.position.x - x, fits: p.bodyFits(p.position, p.radius, p.height), st: s1 };
          // walk into the wall for 1 s, then away: never inside, never stuck
          G.look(-Math.PI / 2, 0); G.press('KeyW'); G.step(72); G.press('KeyW', false);
          out.push = { fits: p.bodyFits(p.position, p.radius, p.height), x: p.position.x - x };
          G.look(Math.PI / 2, 0); G.press('KeyW'); G.step(72); G.press('KeyW', false);
          out.away = { x: p.position.x - x, feet: p.position.y - g.terrain.heightAt(p.position.x, p.position.z) };
          M.end(p, 'revert'); G.step(60); MT.unbox(); G.step(2);
          // roof slab 2.2 m above the feet (6 x 6 m): a giant is refused, a tiny form fits and grows back
          G.teleport(x, y, z, 0); G.step(10);
          MT.box(x, y + 2.2 + 0.15, z, 3, 0.15, 3); G.step(2);
          const r = M.begin(p, 't_giant', { quiet: true }); G.step(30);
          out.roof = { refused: r === null, why: p.morph.lastRefusal, st: MT.st() };
          M.begin(p, 't_tiny', { quiet: true }); G.step(60);
          M.end(p, 'revert'); G.step(60);
          out.tinyBack = { st: MT.st(), fits: p.bodyFits(p.position, p.radius, p.height) };
          MT.unbox(); G.step(2);
          // low roof 1.0 m: tiny fits under it; growing back needs a spot outside (searched out to 4 m)
          G.teleport(x, y, z, 0); G.step(10);
          M.begin(p, 't_tiny', { quiet: true }); G.step(60);
          MT.box(x, y + 1.0 + 0.15, z, 2.5, 0.15, 2.5); G.step(2);
          M.end(p, 'revert'); G.step(60);
          out.lowBack = { st: MT.st(), d: Math.hypot(p.position.x - x, p.position.z - z), fits: p.bodyFits(p.position, p.radius, p.height) };
          MT.unbox(); G.step(2);
          return out;
        });
        console.log('room', JSON.stringify({ wall: { ok: room.wall.ok, dx: room.wall.dx, fits: room.wall.fits }, push: room.push, away: room.away, roof: { refused: room.roof.refused, why: room.roof.why, r: room.roof.st.r }, tinyBack: room.tinyBack.fits, lowBack: { d: room.lowBack.d, fits: room.lowBack.fits, feet: room.lowBack.st.feet - room.lowBack.st.ground } }));
        H.assert(room.wall.ok && room.wall.dx < -0.3 && room.wall.fits, `next to a wall the giant steps away from it (${room.wall.dx.toFixed(2)} m) and fits`);
        H.assert(Math.abs(room.wall.st.feet - room.wall.st.ground) < 0.15, 'giant next to the wall stands on the ground');
        H.assert(room.push.fits, 'walking into the wall never puts the capsule inside it');
        H.assert(room.away.x < room.push.x - 1 && Math.abs(room.away.feet) < 0.2, `not stuck: walks away from the wall (${room.push.x.toFixed(2)} -> ${room.away.x.toFixed(2)})`);
        H.assert(room.roof.refused && room.roof.why === 'room' && room.roof.st.r === 0.28 && room.roof.st.scale === 1, 'under a roof the giant is refused and nothing changes');
        H.assert(room.tinyBack.fits && room.tinyBack.st.r === 0.28, 'tiny under a 2.2 m roof grows back in place');
        H.assert(room.lowBack.fits && room.lowBack.d > 2.4 && Math.abs(room.lowBack.st.feet - room.lowBack.st.ground) < 0.2, `under a 1 m roof the end moves the player out (${room.lowBack.d.toFixed(2)} m)`);
        await errs('wall');
      }

      if (on('body')) {
        // ---------------------------------------------------------------- creature body form (morph host actor)
        const body = await t.eval(() => {
          const { M, g, G } = MT, p = g.player;
          MT.clear(); G.step(5);
          const n0 = g.actors.list.length;
          const st = M.begin(p, 't_wolfbody', { quiet: true }); G.step(40);
          const b = st && st.body;
          const a = { ok: !!st, type: b?.type, mounted: !!b?.mounted, host: b?.morphHost === p, noTarget: !!b?.noTarget, n: g.actors.list.length - n0 };
          G.look(0, 0); G.press('KeyW'); G.step(60); G.press('KeyW', false); G.step(2);
          a.follow = b ? Math.hypot(b.position.x - p.position.x, b.position.z - p.position.z) : -1;
          a.st = MT.st();
          // a hit on the body actor reaches the form HP pool through the player
          const f0 = p.morph.hp; b?.damage?.(10, 'magic', null); a.hit = f0 - p.morph.hp;
          M.end(p, 'revert'); G.step(40);
          a.after = g.actors.list.filter((x) => x.alive && x.morphHost).length;
          // 100 begin / end cycles
          for (let i = 0; i < 100; i++) { M.begin(p, i % 3 === 0 ? 't_wolfbody' : i % 3 === 1 ? 't_giant' : 't_tiny', { quiet: true }); G.step(2, 1 / 72, false); M.end(p, 'revert'); }
          G.step(60);
          a.loop = { hosts: g.actors.list.filter((x) => x.alive && x.morphHost).length, list: g.actors.list.length - n0, st: MT.st(), timed: M.timedCount(g) };
          return a;
        });
        console.log('body', JSON.stringify({ ...body, st: undefined, loop: { ...body.loop, st: undefined } }));
        H.assert(body.ok && body.type === 'wolf' && body.mounted && body.host && body.noTarget && body.n === 1, 'body form spawns one mounted wolf glued to the player');
        H.assert(body.follow < 0.05, `the body follows the feet (${body.follow.toFixed(3)} m)`);
        H.assert(Math.abs(body.st.eye - 0.85) < 0.03, `wolf eye height 0.85 (${body.st.eye.toFixed(3)})`);
        H.assert(body.hit > 9, `a hit on the body lands on the form HP (${body.hit})`);
        H.assert(body.after === 0, 'end removes the body actor');
        H.assert(body.loop.hosts === 0 && body.loop.timed === 0 && body.loop.st.r === 0.28 && body.loop.st.scale === 1 && body.loop.st.form === null, `100 begin / end leave nothing behind (${JSON.stringify({ hosts: body.loop.hosts, list: body.loop.list })})`);
        await errs('body');
      }
    } finally { await t.close(); }
  }

  // =================================================================== emulated XR
  if (on('xr')) {
    const x = await H.start({ query: 'test&mode=sandbox&emu=1' });
    try {
      await x.eval(async () => { const { enterVR } = await import('/src/main.js'); await enterVR(window.__magia); });
      await x.step(30);
      await setup(x);
      const xr = await x.eval(async () => {
        const { M, g, G } = MT, T = G.THREE, dev = window.__xrDevice, L = dev.controllers.left, R = dev.controllers.right;
        const sess = g.renderer.xr.getSession();
        const xrf = () => new Promise((res) => sess.requestAnimationFrame(() => res()));
        const tick = async (n = 1) => { for (let i = 0; i < n; i++) { await xrf(); G.step(1); } };
        const rig = g.rig, p = g.player, out = { scales: [] };
        await tick(5);
        const l0 = L.position.clone(), r0 = R.position.clone();
        const m = new T.Matrix4(), v = new T.Vector3(), v2 = new T.Vector3();
        for (const s of [0.25, 1, 3.5]) {
          rig.setWorldScale(s, 0.5);
          // hands still during the ease: the scale change alone must not read as hand velocity
          let maxSpeed = 0;
          for (let i = 0; i < 40; i++) { await tick(1); maxSpeed = Math.max(maxSpeed, rig.hands.right.speed); }
          await tick(10);
          // expected: the controller grip pose (tracking space, as the XR frame reports it; IWER's grip sits a few cm
          // from its controller origin) through the dolly transform, exactly once
          rig.dolly.updateMatrixWorld(true);
          const cR = rig.xrControllers.find((c) => c.hand === rig.hands.right), cL = rig.xrControllers.find((c) => c.hand === rig.hands.left);
          const gripOff = Math.max(cR.grip.position.distanceTo(R.position), cL.grip.position.distanceTo(L.position));
          v.copy(cR.grip.position).applyMatrix4(rig.dolly.matrixWorld);
          const err = v.distanceTo(rig.hands.right.pos);
          v2.copy(cL.grip.position).applyMatrix4(rig.dolly.matrixWorld);
          const errL = v2.distanceTo(rig.hands.left.pos);
          rig.hands.right.pastPosition(0.1, v);
          const past = v.distanceTo(rig.hands.right.pos);
          const eye = rig.head.y - (rig.dolly.position.y - rig.eyeShift);
          out.scales.push({ s, err, errL, gripOff, past, maxSpeed, eye, devY: dev.position.y, ws: rig.worldScale });
        }
        rig.setWorldScale(1, 0); await tick(10);
        // giant form in XR, revert by covering the face with both hands for 0.6 s
        M.begin(p, 't_giant', { quiet: true }); await tick(60);
        out.giant = MT.st();
        const hp = dev.position;
        L.position.set(hp.x - 0.07, hp.y - 0.02, hp.z - 0.12); R.position.set(hp.x + 0.07, hp.y - 0.02, hp.z - 0.12);
        await tick(36);                                          // 0.5 s: hands were never away -> armed? (they were away)
        out.at05 = M.active(p)?.id ?? null;
        await tick(14);
        out.revert = { form: M.active(p)?.id ?? null, lastEnd: p.morph.lastEnd };
        L.position.copy(l0); R.position.copy(r0); await tick(60);
        out.after = MT.st();
        out.errors = g.errors.slice(-3);
        return out;
      });
      for (const s of xr.scales) console.log('xr scale', JSON.stringify(s));
      console.log('xr giant', JSON.stringify({ eye: xr.giant.eye, scale: xr.giant.scale, r: xr.giant.r }), 'revert', JSON.stringify(xr.revert), 'at 0.5 s', xr.at05);
      for (const s of xr.scales) {
        H.assert(s.gripOff < 0.08, `XR x${s.s}: grip pose is the controller pose in tracking space, unscaled (${(s.gripOff * 100).toFixed(2)} cm)`);
        H.assert(s.err < 0.01 && s.errL < 0.01, `XR x${s.s}: hands where the controllers are (${(s.err * 100).toFixed(3)} cm)`);
        H.assert(s.past < 0.01, `XR x${s.s}: hand history maps back once (pastPosition ${(s.past * 100).toFixed(3)} cm)`);
        H.assert(s.maxSpeed < 0.3, `XR x${s.s}: a scale ease is no hand velocity (${s.maxSpeed.toFixed(3)} m/s)`);
        H.assert(Math.abs(s.eye - s.devY * s.s) < 0.02, `XR x${s.s}: eye height = headset height x scale (${s.eye.toFixed(3)})`);
      }
      H.assert(xr.giant.scale === 3 && Math.abs(xr.giant.r - 0.84) < 1e-4, 'XR giant form');
      H.assert(xr.at05 === 't_giant', 'not reverted before 0.6 s');
      H.assert(xr.revert.form === null && xr.revert.lastEnd === 'revert', 'both hands at the face 0.6 s revert in XR');
      H.assert(xr.after.scale === 1 && xr.after.r === 0.28, 'XR back to human');
      H.assert(xr.errors.length === 0, `XR errors: ${xr.errors.join(' | ')}`);
      if (SHOTS) {
        await x.eval(async () => { const { M, g } = MT; M.begin(g.player, 't_giant', { quiet: true }); window.__game.step(90); });
        await x.shot('morph-xr-giant');
      }
    } finally { await x.close(); }
  }
});
