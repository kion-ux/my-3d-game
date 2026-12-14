// Flexible weapons + imbue in the running game (src/arsenal/lib/flex.js, ropeMesh.js, imbue.js, projectiles.absorb):
// probe weapons defined by this test and registered at runtime, driven by scripted "VR" hands (fake XR as in
// tests/weapon-archetypes.cjs) and by the desktop mouse:
//   whip:    a backswing + forward flick cracks the whip (tip > 28 m/s, replicated crack cast) and hits a dummy with the
//            TIP (hit point ~ the rope length away from the hand); desktop click lashes toward the crosshair
//   chain:   the chain tip touching a golem's limb while the trigger is held wraps it (3 nodes pinned around the limb,
//            following it); pulling the hand back pulls the golem toward the player and releases the wrap
//   tether:  a harpoon shot into a light crate + a yank reels the crate in; a shot into a static wall + a yank zips the
//            player toward the wall; at most 8 ropes alive
//   imbue:   a blade held flat against a fire bolt absorbs it (no explosion, no damage) -> imbue fire x3; the next cut
//            on a dummy burns it; an absorbing ward (left hand shield) catches a frost shard and gives frost to the
//            right hand's weapon
//   cost:    4 chains alive (both hands of the player + 2 rivals): chain update cost per frame
//   shots:   chain in motion (whirl), whip in flight, tether, imbued blade -> SHOTS_DIR
// Run: timeout 900 nice -n 10 node tests/weapon-flex.cjs [--only whip,chain,tether,imbue,cost] [--shots]
const path = require('node:path');
const SHOTDIR = process.env.WF_SHOTS || '/tmp/claude-0/s/896674506612/scratchpad/p1/work/wflex/shots';
if (!process.env.SHOTS_DIR) process.env.SHOTS_DIR = SHOTDIR;
const H = require('./lib/harness.cjs');

const args = process.argv.slice(2);
const oi = args.indexOf('--only');
const ONLY = oi >= 0 ? new Set(args[oi + 1].split(',')) : null;
const SHOTS = args.includes('--shots') || !!process.env.WF_SHOTS;
const want = (k) => !ONLY || ONLY.has(k);
const DT = 1 / 60;

H.run('weapon-flex', async () => {
  const t = await H.start({ query: 'test&mode=sandbox', echo: false });
  const shot = async (name) => { if (!SHOTS) return; await t.eval(() => window.__wf.render()); const p = await t.shot(`wf-${name}`); console.log('shot', path.basename(p)); };
  try {
    await t.step(30);
    await t.eval(async ([DT]) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const L = await import('/src/arsenal/lib/index.js');
      const W = window.__wf = { G, g, T, L, fakeXR: false, inRig: false, scripts: { left: null, right: null }, st: 0, log: {}, dmg: [] };
      Object.defineProperty(rig, 'isXR', { configurable: true, get() { return W.fakeXR && !W.inRig; } });
      const ru = rig.update.bind(rig);
      rig.update = (dt, f) => { W.inRig = true; try { ru(dt, f); } finally { W.inRig = false; } };
      const uf = rig._updateFlat.bind(rig);
      const _o = new T.Vector3(), _d = new T.Vector3(), _m = new T.Matrix4(), _q = new T.Quaternion(), _up = new T.Vector3(0, 1, 0), _r = new T.Quaternion(), _z = new T.Vector3(0, 0, 1);
      rig._updateFlat = (dt) => {
        W.st += dt;
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = s(W.st, W);
          rig.flat.mouse[side === 'right' ? 0 : 2] = !!k.trig;
          if (k.grip) rig.flat.keys.add(side === 'right' ? 'KeyE' : 'KeyQ'); else rig.flat.keys.delete(side === 'right' ? 'KeyE' : 'KeyQ');
          W['_k' + side] = k;
        }
        uf(dt);
        _q.setFromAxisAngle(_up, rig.flat.yaw);
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = W['_k' + side], h = rig.hands[side];
          _o.fromArray(k.p).applyQuaternion(_q).add(rig.head);
          h.pos.copy(_o); h.aimPos.copy(_o);
          _d.fromArray(k.d).applyQuaternion(_q).normalize();
          h.aimDir.copy(_d);
          _m.lookAt(_o, _d.clone().add(_o), _up);
          h.quat.setFromRotationMatrix(_m);
          if (k.roll) h.quat.multiply(_r.setFromAxisAngle(_z, k.roll));
          h.aimQuat.copy(h.quat);
        }
      };
      g.events.on('damage', (e) => { if (e.source === g.player && e.target !== g.player) W.dmg.push({ a: e.amount || 0, t: e.target?.type || e.target?.kind }); });
      W.step = (n) => G.step(Math.max(1, n), DT, false);
      W.secs = (s) => W.step(Math.round(s / DT));
      W.render = () => G.step(1, DT, true);
      W.home = g.player.position.clone();
      W.reset = () => {
        const p = g.player;
        if (!p.alive) p.respawn?.();
        W.scripts.left = W.scripts.right = null; W.fakeXR = false;
        G.teleport(W.home.x, g.terrain.heightAt(W.home.x, W.home.z) + 0.1, W.home.z, 0);
        G.look(0, -0.15);
        p.hp = p.maxHp; p.mana = p.maxMana;
        for (const s of ['left', 'right']) g.spells.localCaster.cooldowns[s] = 0;
        W.dmg.length = 0;
        W.step(2);
      };
      // whip crack motion (tuned offline with flexcore at 30/60/72 Hz: 35..41 m/s): rest low in front, fast backswing
      // up and back (0.2 s) so the thong extends behind, a short hang, forward flick (0.2 s, ~5 m/s) and a stop
      W.flick = (tt) => {
        const P0 = [0.25, -0.35, -0.3], PB = [0.25, 0.45, 0.35], PF = [0.25, 0.1, -0.6], PS = [0.25, -0.05, -0.45];
        const lerp = (a, b, k) => a.map((v, i) => v + (b[i] - v) * Math.min(1, Math.max(0, k)));
        let t = tt - 0.8; if (t > 1.4) t -= 1.4;      // two flicks (a crack from a whip lying in a heap is not certain)
        if (t < 0) return P0; if (t < 0.2) return lerp(P0, PB, t / 0.2); if (t < 0.25) return PB;
        if (t < 0.45) return lerp(PB, PF, (t - 0.25) / 0.2); if (t < 0.57) return lerp(PF, PS, (t - 0.45) / 0.12);
        return lerp(PS, P0, (t - 0.57) / 0.4);
      };
      W.at = (x, y, z) => new T.Vector3(x, y, z).applyAxisAngle(_up, rig.flat.yaw).add(rig.head);
      W.clearNear = (c, r) => { const del = []; g.pieces.forEachInSphere(c, r, (p) => del.push(p)); for (const p of del) g.pieces.remove(p); };
      W.actor = (type, c, team = 'enemy') => {
        const a = g.actors.spawn(type, new T.Vector3(c.x, g.terrain.heightAt(c.x, c.z), c.z), { team, instant: true });
        if (a) a.aiPaused = true;
        return a;
      };
      W.kill = (a) => { if (!a) return; const i = g.actors.list.indexOf(a); if (i >= 0) { try { a.dispose(); } catch (e) { /* */ } g.actors.list.splice(i, 1); } };
      W.killAll = () => { for (const a of g.actors.list.slice()) W.kill(a); };
      W.equip = (side, id) => { g.spells.localCaster.setSpell(side, id); W.step(3); };
      W.ctx = (side) => g.spells.localCaster.ctx[side];
      // ------------------------------------------------------------------ probe weapons
      const base = { kind: 'weapon', category: 'blade', cost: 0, cooldown: 0, rarity: 1, description: '', color: '#c8d8ff', glyph: '試' };
      W.log = { tip: [], crack: [], wrap: [], pull: [], yank: [], ward: [], cost: [] };
      W.WHIP = { nodes: 16, length: 3.2, mass: { root: 0.15, tip: 0.02, last: 0.005 }, elastic: 1, iters: 1, sub: 1 / 720, damping: 0.05, radius: 0.012,
        anchor: [0, 0, -0.3], tube: { r0: 0.011, r1: 0.0028, style: 'braid', colorA: '#a0703c', colorB: '#3a2412', period: 0.05 } };
      g.spells.register({ ...base, id: 'wf_probe_whip', name: '試験鞭',
        ...L.chain({ ...W.WHIP, hitSpeed: 9, tipRadius: 0.08, dmgType: 'impact', damage: () => 3,
          onTipHit(ctx, c, p, vt) { W.log.tip.push({ vt, d: p.distanceTo(ctx.hand.pos), who: c.type || c.kind }); },
          crack: { speed: 28, onCrack(ctx, p, vt) { W.log.crack.push(vt); } } }),
        model: L.flexModel(L.makeModel((b) => { b.color('#6a4426').grip({ length: 0.3 }); }), W.WHIP) });
      W.CHAIN = { nodes: 14, length: 2.8, mass: { root: 0.08, tip: 0.08, end: 0.6 }, radius: 0.02, anchor: [0, 0, -0.42],
        tube: { r0: 0.014, r1: 0.014, style: 'links', colorA: '#9aa2aa', colorB: '#2a2c30' } };
      g.spells.register({ ...base, id: 'wf_probe_chain', name: '試験鎖',
        ...L.chain({ ...W.CHAIN, hitSpeed: 6, damage: (vt) => 4 + 0.5 * vt, desktop: 'spin',
          wrap: { hold: 2, pull: 2.5, onWrap(ctx, c, limb) { W.log.wrap.push({ who: c.type, limb }); },
            onPull(ctx, c, limb, sp, dir) { W.log.pull.push({ limb, sp }); L.shove(ctx, c, dir, 5, 0.1); } } }),
        model: L.flexModel(L.makeModel((b) => { b.color('#2a2a2e').grip({ length: 0.42 }); }), W.CHAIN) });
      // short flail (1.1 m, heavy end) for the "chain in motion" overhead whirl screenshots
      W.FLAIL = { nodes: 10, length: 1.1, mass: { root: 0.08, tip: 0.08, end: 0.6 }, radius: 0.02, anchor: [0, 0, -0.42],
        tube: { r0: 0.014, r1: 0.014, style: 'links', colorA: '#9aa2aa', colorB: '#2a2c30' } };
      g.spells.register({ ...base, id: 'wf_probe_flail', name: '試験連枷',
        ...L.chain({ ...W.FLAIL, hitSpeed: 6, damage: (vt) => 4 + 0.5 * vt, desktop: 'spin' }),
        model: L.flexModel(L.makeModel((b) => { b.color('#2a2a2e').grip({ length: 0.42 }); }), W.FLAIL) });
      W.TT = L.ropeTether({ max: 18, nodes: 12, life: 8, onYank(ctx, e, kind) { W.log.yank.push(kind); } });
      g.spells.register({ ...base, id: 'wf_probe_harpoon', name: '試験銛', category: 'throwing',
        press(ctx) { ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, { h: 1 }); },
        update(ctx, dt) { W.TT.update(ctx, dt); L.heldPose(ctx, dt); },
        unequip(ctx) { W.TT.cutAll(ctx); },
        execute(ctx, pl) {
          if (!pl.extra?.h) return;
          const v = pl.dir.clone().multiplyScalar(32);
          const p = ctx.game.projectiles.spawn('custom', pl.origin.clone().addScaledVector(pl.dir, 0.3), v, ctx.owner,
            W.TT.hook({ style: 'arrow', color: '#9aa0a8', emissive: 0.05, glow: 0, radius: 0.05, size: 1.0, gravity: 0.2, damage: 4, dmgType: 'cut', life: 8, authority: ctx.authority }));
          if (p) W.TT.spawn(ctx, { proj: p });
        },
        model: L.makeModel((b) => { b.color('#4a3020').grip({ length: 0.5 }); b.color('#c8d0d8').shine(0.9).cone?.({ r: 0.03, h: 0.15, at: [0, 0, -0.6], rot: [-Math.PI / 2, 0, 0] }); }) });
      const A = new T.Vector3(), B = new T.Vector3(), N = new T.Vector3();
      g.spells.register({ ...base, id: 'wf_probe_eater', name: '試験魔喰い剣',
        ...L.melee({ base: 0.1, reach: 0.85, damage: 6, pieceDv: 0, perTarget: 0.3,
          onSwing(ctx) { ctx.state.spentAt = ctx.game.time.now; },
          onHit(ctx, c, p, k, info) { const m = L.imbue.hit(ctx, c, p, info.dir, { k }); W.log.hitEl = (L.imbue.el(ctx) || '') + ':' + m.toFixed(1); L.imbue.spend(ctx); },
          onUpdate(ctx) {
            L.gripPoint(ctx, 0, 0, -0.1, A); L.gripPoint(ctx, 0, 0, -0.95, B); L.gripDir(ctx, 1, 0, 0, N);
            const a = L.imbue.absorbNear(ctx, A, B, 0.1, N);
            if (a && a.el) { L.imbue.set(ctx, a.el, 3, { src: 'absorb' }); W.log.absorbed = a.el; }
            L.imbue.fx(ctx, A, B);
          },
          onExecute(ctx, pl) { L.imbue.onExecute(ctx, pl); } }),
        model: L.makeModel((b) => { b.color('#202028').grip({ length: 0.16 }); b.color('#d8e0ea').shine(0.9).blade({ length: 0.85, width: 0.042, edge: '#ffffff', edgeGlow: 0.2 }); }) });
      g.spells.register({ ...base, id: 'wf_probe_ward', name: '試験吸魔盾', category: 'shield',
        ...L.shield({ radius: 0.34, onUpdate(ctx) {
          const w = ctx.state.ward;
          if (w && !w.absorbs) L.imbue.wardAbsorb(w, null, (p, info) => { W.log.ward.push(info && info.el); if (info && info.el) L.imbue.give(L.imbue.other(ctx), info.el, 5); });
        } }),
        modelOffset: L.AIM_HOLD, mirrorLeft: true, desktopPitch: L.AIM_DESKTOP_PITCH,
        model: L.makeModel((b) => { b.gripFrame?.(() => {}); b.color('#dfe6ee').shine(0.5).shieldMount({ color: '#dfe6ee' }); }) });
    }, [DT]);

    await t.eval((s) => { window.__wf.SHOTS = s; }, SHOTS);
    const arch = await t.eval(() => ['wf_probe_whip', 'wf_probe_chain'].map((id) => window.__wf.g.spells.get(id)?.arch));
    H.assert(arch.join() === 'chain,chain', `def.arch stamps (${arch})`);

    // ------------------------------------------------------------------------------------------ whip
    if (want('whip')) {
      const r = await t.eval(() => {
        const W = window.__wf, g = W.g;
        W.reset(); W.killAll(); W.clearNear(W.at(0, -1, -1), 6);
        const dummy = W.actor('dummy', W.at(0.25, 0, -3.1), 'dummy');
        W.equip('right', 'wf_probe_whip');
        W.fakeXR = true; W.st = 0; W.log.tip.length = 0; W.log.crack.length = 0;
        let maxV = 0; const casts = [];
        const off = g.events.on?.('spell:cast', (pl) => { if (pl.extra?.crk) casts.push(1); });
        // rest (whip hangs and lies on the ground) -> backswing up/back -> forward flick at ~4 m/s -> stop
        const lerp = (a, b, k) => a.map((v, i) => v + (b[i] - v) * Math.min(1, Math.max(0, k)));
        W.scripts.right = (tt) => ({ p: W.flick(tt), d: [0, 0.2, -1], trig: false });
        const trace = []; for (let i = 0; i < 260; i++) { W.step(1); const f = W.ctx('right').state.flex; if (f) { maxV = Math.max(maxV, f.tipSpeed); if (i === 41) W.pos0 = { pos: Array.from(f.st.pos), prev: Array.from(f.st.prev || []), keys: Object.keys(f.st) }; if (i > 40 && i < 110) trace.push([f.st.ax, f.st.ay, f.st.az, f.tipSpeed, f.st.time, f.st.steps].map((v) => +v.toFixed(3))); } if (i === 118) W.shotWhip = true; }
        const f = W.ctx('right').state.flex;
        const out = { pos0: maxV > 28 ? null : W.pos0, env: f ? { caps: f.env.nCaps, boxes: f.env.nBoxes, who: f.meta.c.map((c) => c === g.player ? 'PLAYER' : (c.type || c.kind)), owner: typeof W.ctx('right').owner } : null, trace: maxV > 28 ? null : trace, gy: g.terrain.heightAt(W.home.x, W.home.z), maxV, crack: W.log.crack.slice(), casts: casts.length, tip: W.log.tip.slice(0, 3), dmg: W.dmg.filter((d) => d.t === 'dummy').length,
          len: f ? L_len(f) : 0, finite: f ? f.st.pos.every(Number.isFinite) : false };
        function L_len(f) { let l = 0; const P = f.st.pos; for (let i = 0; i < f.st.n - 1; i++) l += Math.hypot(P[i * 3 + 3] - P[i * 3], P[i * 3 + 4] - P[i * 3 + 1], P[i * 3 + 5] - P[i * 3 + 2]); return l; }
        if (typeof off === 'function') off();
        W.scripts.right = null; W.fakeXR = false;
        W.kill(dummy);
        return out;
      });
      console.log('whip VR', JSON.stringify(r));
      H.assert(r.finite, 'whip state finite');
      H.assert(r.maxV > 28, `whip tip speed > 28 m/s from the flick (${r.maxV.toFixed(1)})`);
      H.assert(r.crack.length >= 1, `crack fired (${r.crack.length})`);
      H.assert(r.tip.length >= 1 && r.tip[0].d > 2.2, `the dummy is hit by the TIP (${JSON.stringify(r.tip[0] || null)})`);
      H.assert(Math.abs(r.len - 3.2) < 0.15, `whip keeps its length (${r.len.toFixed(2)} m)`);
      // in flight screenshot: replay a flick and render mid-motion
      if (SHOTS) {
        await t.eval(() => {
          const W = window.__wf; W.reset(); W.equip('right', 'wf_probe_whip'); W.fakeXR = true; W.st = 0;
          W.G.look(-0.5, -0.1);
          const lerp = (a, b, k) => a.map((v, i) => v + (b[i] - v) * Math.min(1, Math.max(0, k)));
          W.scripts.right = (tt) => ({ p: W.flick(tt), d: [0, 0.2, -1] });
          W.step(96);
        });
        await shot('whip-flight');
        await t.eval(() => { const W = window.__wf; W.scripts.right = null; W.fakeXR = false; });
      }
      // desktop: click = lash toward the crosshair
      const d = await t.eval(() => {
        const W = window.__wf, G = W.G;
        W.reset(); W.equip('right', 'wf_probe_whip'); W.secs(1.0);
        let maxV = 0;
        for (let i = 0; i < 90; i++) { G.mouse(0, i < 3); W.step(1); maxV = Math.max(maxV, W.ctx('right').state.flex?.tipSpeed || 0); }
        G.mouse(0, false);
        return { maxV };
      });
      console.log('whip desktop', JSON.stringify(d));
      H.assert(d.maxV > 20, `desktop lash speeds the tip up (${d.maxV.toFixed(1)})`);
    }

    // ------------------------------------------------------------------------------------------ chain wrap + pull
    if (want('chain')) {
      const r = await t.eval(() => {
        const W = window.__wf, g = W.g, L = W.L, T = W.T;
        W.reset(); W.killAll();
        const golem = W.actor('golem', W.at(0.3, 0, -2.6));
        W.step(5);
        W.equip('right', 'wf_probe_chain');
        W.fakeXR = true; W.st = 0; W.log.wrap.length = 0; W.log.pull.length = 0;
        let pullT = -1;
        W.scripts.right = (tt) => {
          if (pullT >= 0 && tt > pullT) { const k = Math.min(1, (tt - pullT) / 0.15); return { p: [0.3, -0.25, -0.45 + 0.6 * k], d: [0, 0, -1], trig: true }; }
          return { p: [0.3, -0.25, -0.45], d: [0, 0, -1], trig: tt > 0.3 };
        };
        W.secs(0.6);
        const ctx = W.ctx('right'), f = ctx.state.flex;
        // throw the chain end at the golem's arm: kick the last nodes toward the nearest limb capsule each frame
        const tgt = new T.Vector3();
        let wrappedAt = -1, limbs = [];
        for (let i = 0; i < 90 && !f.wrap; i++) {
          let best = -1, bd = 1e9;
          for (let k = 0; k < f.meta.c.length; k++) {
            if (f.meta.c[k] !== golem || !f.meta.limb[k]) continue;
            const C = f.env.caps, o = k * 7;
            const m = new T.Vector3((C[o] + C[o + 3]) / 2, (C[o + 1] + C[o + 4]) / 2, (C[o + 2] + C[o + 5]) / 2);
            const d = m.distanceTo(f.tip); if (d < bd) { bd = d; best = k; tgt.copy(m); }
          }
          if (i === 0) limbs = [...new Set(f.meta.limb.filter(Boolean))];
          if (best >= 0) {
            const n = f.st.n;
            for (let j = n - 3; j < n; j++) { const p = new T.Vector3(f.st.pos[j * 3], f.st.pos[j * 3 + 1], f.st.pos[j * 3 + 2]); const v = tgt.clone().sub(p).setLength(9); L.flexKick(f.st, j, v.x, v.y, v.z); }
          }
          W.step(1);
          if (f.wrap) wrappedAt = i;
        }
        const wrap = f.wrap ? { limb: f.wrap.limb, who: f.wrap.target?.type } : null;
        // pinned nodes stay on the limb while the golem stands; then pull
        let pinErr = 0;
        if (f.wrap) { W.step(10); const n = f.st.n, w = f.wrap; if (w) { for (let j = n - 3; j < n; j++) pinErr = Math.max(pinErr, new T.Vector3(f.st.pos[j * 3], f.st.pos[j * 3 + 1], f.st.pos[j * 3 + 2]).distanceTo(w.point)); } }
        if (W.SHOTS) { W.G.look(0.15, -0.25); W.render(); W.shotChainWrap = true; }
        const g0 = golem.position.clone(), toP = g.player.position.clone().sub(g0).setY(0).normalize();
        pullT = W.st;
        W.secs(0.5);
        const moved = golem.position.clone().sub(g0).dot(toP);
        const out = { limbs, wrappedAt, wrap, pinErr, pull: W.log.pull.slice(), wrapLog: W.log.wrap.slice(), moved, after: !!f.wrap };
        W.scripts.right = null; W.fakeXR = false;
        return out;
      });
      console.log('chain wrap', JSON.stringify(r));
      if (SHOTS) await shot('chain-wrap');
      await t.eval(() => window.__wf.killAll());
      H.assert(r.limbs.length >= 2, `golem limb capsules gathered (${r.limbs})`);
      H.assert(r.wrap && r.wrap.who === 'golem', `chain wraps the golem (${JSON.stringify(r.wrap)})`);
      H.assert(r.wrap && /arm|leg/.test(r.wrap.limb), `wrapped around a limb (${r.wrap && r.wrap.limb})`);
      H.assert(r.pinErr < 0.6, `wrapped nodes stay around the limb (${r.pinErr.toFixed(2)} m)`);
      H.assert(r.pull.length === 1, `pull detected (${JSON.stringify(r.pull)})`);
      H.assert(r.moved > 0.15, `the golem is pulled toward the player (${r.moved.toFixed(2)} m)`);
      H.assert(!r.after, 'the wrap ends after the pull');
    }

    // ------------------------------------------------------------------------------------------ chain in motion (screenshots)
    if (want('chain') && SHOTS) {
      for (const [name, look, tt] of [['chain-whirl-a', [0.0, 0.45], 1.6], ['chain-whirl-b', [0.5, 0.35], 2.15]]) {
        await t.eval(([look, tt]) => {
          const W = window.__wf;
          W.reset(); W.killAll(); W.clearNear(W.at(0, 0, -0.5), 3); W.equip('right', 'wf_probe_flail');
          W.fakeXR = true; W.st = 0;
          // overhead whirl: the hand circles above the head (r 0.35 m, 2 rev/s; tuned offline: the end flies out ~1.4 m)
          W.scripts.right = (s) => { const a = s * Math.PI * 4; return { p: [0.35 * Math.cos(a), 0.4, -0.4 + 0.35 * Math.sin(a)], d: [0, 1, -0.3] }; };
          W.G.look(look[0], look[1]);
          W.secs(tt);
          // step on until the flying end is in front of the camera (the end circles the head)
          const f = W.ctx('right').state.flex, cam = W.g.camera, v = new W.T.Vector3();
          for (let i = 0; i < 40 && f; i++) {
            const k = (f.st.n - 1) * 3; v.set(f.st.pos[k], f.st.pos[k + 1], f.st.pos[k + 2]).project(cam);
            if (v.z < 1 && Math.abs(v.x) < 0.7 && Math.abs(v.y) < 0.7) break;
            W.step(1);
          }
        }, [look, tt]);
        await shot(name);
        const geo = await t.eval(() => {
          const W = window.__wf, f = W.ctx('right').state.flex, P = f.st.pos;
          let maxSeg = 0, minSeg = 9;
          for (let i = 0; i < f.st.n - 1; i++) { const d = Math.hypot(P[i * 3 + 3] - P[i * 3], P[i * 3 + 4] - P[i * 3 + 1], P[i * 3 + 5] - P[i * 3 + 2]) / f.st.rest[i]; maxSeg = Math.max(maxSeg, d); minSeg = Math.min(minSeg, d); }
          const hand = W.g.rig.hands.right.pos, a = new W.T.Vector3(P[0], P[1], P[2]);
          const cam = W.g.camera, k = (f.st.n - 1) * 3, ndc = (v) => v.clone().project(cam).toArray().map((x) => +x.toFixed(2));
          return { maxSeg, minSeg, anchorGap: a.distanceTo(hand), tipSpeed: f.tipSpeed, own: f.ownTube, view: !!f.view, ndcRoot: cam ? ndc(a) : null, ndcTip: cam ? ndc(new W.T.Vector3(P[k], P[k + 1], P[k + 2])) : null, vis: f.tube.mesh.visible, inScene: !!f.tube.mesh.parent, range: f.tube.mesh.geometry.drawRange.count };
        });
        console.log(name, JSON.stringify(geo));
        H.assert(geo.maxSeg < 1.08, `whirling chain: no stretched segment (${geo.maxSeg.toFixed(3)})`);
        H.assert(geo.tipSpeed > 6, `the whirled chain is in motion (tip ${geo.tipSpeed.toFixed(1)} m/s)`);
        H.assert(geo.anchorGap < 0.6, `chain attached at the handle (${geo.anchorGap.toFixed(2)} m from the hand)`);
      }
      await t.eval(() => { const W = window.__wf; W.scripts.right = null; W.fakeXR = false; });
    }

    // ------------------------------------------------------------------------------------------ tether
    if (want('tether')) {
      const r = await t.eval(() => {
        const W = window.__wf, g = W.g, T = W.T;
        W.reset(); W.killAll();
        // light crate 7 m ahead on the ground
        const c = W.at(0.2, 0, -7); const gy = g.terrain.heightAt(c.x, c.z);
        W.clearNear(c, 2.5);
        // (on the ground: on a pedestal the harpoon's hit knocks it down behind the pedestal, which then blocks the reel)
        const crate = g.pieces.spawnBox({ size: new T.Vector3(0.45, 0.45, 0.45), pos: new T.Vector3(c.x, gy + 0.23, c.z), material: 'wood', static: false });
        W.secs(0.5);
        W.equip('right', 'wf_probe_harpoon');
        W.fakeXR = true; W.st = 0; W.log.yank.length = 0;
        const head = g.rig.head.clone();
        const aim = crate.position.clone().sub(W.at(0.2, -0.2, -0.3)).normalize();
        const yaw = g.rig.flat.yaw, inv = new T.Quaternion().setFromAxisAngle(new T.Vector3(0, 1, 0), -yaw);
        const ad = aim.clone().applyQuaternion(inv);
        let yankT = 99;
        W.scripts.right = (tt) => {
          if (tt > yankT) { const k = Math.min(1, (tt - yankT) / 0.12); return { p: [0.2, -0.2, -0.3 + 0.45 * k], d: [ad.x, ad.y, ad.z], trig: false }; }
          return { p: [0.2, -0.2, -0.3], d: [ad.x, ad.y, ad.z], trig: tt > 0.2 && tt < 0.3 };
        };
        W.secs(0.9);
        const ents = W.TT.list(W.ctx('right'));
        const stuck = ents[0] ? { stuck: ents[0].data.stuck, piece: ents[0].data.piece === crate } : null;
        const c0 = crate.position.clone(), toP = head.clone().sub(c0).setY(0).normalize();
        if (W.shotsOn) { W.G.look(0.0, -0.1); W.render(); }
        yankT = W.st + 0.05;
        W.secs(0.9);
        const crateMoved = crate.position.clone().sub(c0).dot(toP);
        const yank1 = W.log.yank.slice();
        W.TT.cutAll(W.ctx('right')); W.step(2);
        // static wall 10 m ahead: the yank zips the player
        W.reset();
        const wc = W.at(0, 0, -10); W.clearNear(wc, 3);
        const wgy = g.terrain.heightAt(wc.x, wc.z);
        g.pieces.spawnBox({ size: new T.Vector3(3, 3, 0.4), pos: new T.Vector3(wc.x, wgy + 1.5, wc.z), material: 'stone', static: true });
        W.equip('right', 'wf_probe_harpoon');
        W.fakeXR = true; W.st = 0; W.log.yank.length = 0; yankT = 99;
        const aim2 = new T.Vector3(wc.x, wgy + 1.6, wc.z).sub(W.at(0.2, -0.2, -0.3)).normalize().applyQuaternion(inv);
        W.scripts.right = (tt) => {
          if (tt > yankT) { const k = Math.min(1, (tt - yankT) / 0.12); return { p: [0.2, -0.2, -0.3 + 0.45 * k], d: [aim2.x, aim2.y, aim2.z] }; }
          return { p: [0.2, -0.2, -0.3], d: [aim2.x, aim2.y, aim2.z], trig: tt > 0.2 && tt < 0.3 };
        };
        W.secs(0.8);
        const p0 = g.player.position.clone(), toW = new T.Vector3(wc.x, p0.y, wc.z).sub(p0).normalize();
        yankT = W.st + 0.05;
        W.secs(1.5);
        const zipped = g.player.position.clone().sub(p0).dot(toW);
        const yank2 = W.log.yank.slice();
        // cap: spam 12 shots -> <= 8 ropes alive (4 per owner)
        W.scripts.right = (tt) => ({ p: [0.2, -0.2, -0.3], d: [aim2.x, aim2.y + 0.2, aim2.x * 0 - 1], trig: Math.floor(tt * 10) % 2 === 0 });
        W.secs(1.2);
        const alive = W.L.arsenalOf(g).entities.list.filter((e) => e.spec?.isTether).length;
        W.scripts.right = null; W.fakeXR = false;
        W.TT.cutAll(W.ctx('right'));
        return { stuck, crateMoved, yank1, zipped, yank2, alive };
      });
      console.log('tether', JSON.stringify(r));
      H.assert(r.stuck && r.stuck.stuck && r.stuck.piece, `harpoon sticks in the crate (${JSON.stringify(r.stuck)})`);
      H.assert(r.yank1.includes('piece'), `yank on a light crate = pull (${r.yank1})`);
      H.assert(r.crateMoved > 1, `the crate is reeled toward the player (${r.crateMoved.toFixed(2)} m)`);
      H.assert(r.yank2.includes('heavy'), `yank on a static wall = zip (${r.yank2})`);
      H.assert(r.zipped > 3, `the player zips toward the wall (${r.zipped.toFixed(2)} m)`);
      H.assert(r.alive <= 8, `ropes capped (${r.alive} alive)`);
      if (SHOTS) {
        await t.eval(() => {
          const W = window.__wf, g = W.g, T = W.T; W.reset(); W.equip('right', 'wf_probe_harpoon'); W.fakeXR = true; W.st = 0;
          W.scripts.right = (tt) => ({ p: [0.2, -0.2, -0.3], d: [0.35, 0.12, -1], trig: tt > 0.2 && tt < 0.3 });
          W.secs(0.7); W.G.look(0.25, -0.05);
        });
        await shot('tether');
        await t.eval(() => { const W = window.__wf; W.scripts.right = null; W.fakeXR = false; W.TT.cutAll(W.ctx('right')); });
      }
    }

    // ------------------------------------------------------------------------------------------ imbue
    if (want('imbue')) {
      const r = await t.eval(() => {
        const W = window.__wf, g = W.g, T = W.T, L = W.L;
        W.reset(); W.killAll();
        W.equip('right', 'wf_probe_eater');
        W.fakeXR = true; W.st = 0; W.log.absorbed = null;
        // blade pointing left, flat facing forward, across the bolt's path
        W.scripts.right = () => ({ p: [0.2, -0.1, -0.4], d: [-1, 0, 0] });
        W.step(5);
        const hp0 = g.player.hp;
        const from = W.at(-0.3, -0.1, -6), to = W.at(-0.3, -0.1, 0.5);
        const p = g.projectiles.spawn('fireball', from, to.clone().sub(from).normalize().multiplyScalar(12), null, {});
        let exploded = false; const offE = g.events.on?.('explosion', () => { exploded = true; });
        W.secs(0.8);
        if (typeof offE === 'function') offE();
        const ctx = W.ctx('right');
        const im = L.imbue.get(ctx);
        const a = { absorbed: W.log.absorbed, alive: p.alive, el: im && im.el, n: im && im.n, hpLoss: hp0 - g.player.hp, exploded };
        if (W.SHOTS) { W.G.look(-0.35, -0.2); W.render(); }
        return a;
      });
      console.log('absorb', JSON.stringify(r));
      if (SHOTS) await shot('imbue-blade');
      H.assert(r.absorbed === 'fire' && !r.alive, `the flat of the blade absorbs the fire bolt (${r.absorbed})`);
      H.assert(r.el === 'fire' && r.n === 3, `imbue fire x3 (${r.el} ${r.n})`);
      H.assert(r.hpLoss <= 0, `no damage to the wielder (${r.hpLoss})`);
      const s = await t.eval(() => {
        const W = window.__wf, g = W.g, L = W.L;
        const dummy = W.actor('dummy', W.at(0, 0, -1.3), 'dummy');
        W.step(3);
        W.log.hitEl = null;
        const arc = (tt, t0, dur) => { const k = Math.min(1, Math.max(0, (tt - t0) / dur)), a = 0.9 - 1.8 * k; return { p: [Math.sin(a) * 0.6, -0.3, -0.15 - Math.cos(a) * 0.45], d: [Math.sin(a) * 0.7, -0.05, -Math.cos(a)], roll: Math.PI / 2 }; };
        W.st = 0;
        W.scripts.right = (tt) => (tt < 0.4 ? arc(0, 0, 1) : arc(tt, 0.4, 0.22));
        let burn = 0;
        for (let i = 0; i < 60; i++) { W.step(1); burn = Math.max(burn, dummy.status?.burn || 0); }
        const ctx = W.ctx('right'), im = L.imbue.get(ctx);
        const out = { hitEl: W.log.hitEl, burn, left: im ? im.n : 0 };
        W.scripts.right = null; W.fakeXR = false; W.kill(dummy);
        return out;
      });
      console.log('imbued cut', JSON.stringify(s));
      H.assert(s.hitEl && s.hitEl.startsWith('fire'), `the next cut carries fire (${s.hitEl})`);
      H.assert(s.burn > 0, `the dummy burns (${s.burn})`);
      H.assert(s.left === 2, `one use spent (${s.left} left)`);
      // absorbing ward: left-hand shield catches a frost shard, gives frost to the right hand
      const w = await t.eval(() => {
        const W = window.__wf, g = W.g, L = W.L;
        W.reset();
        W.equip('right', 'wf_probe_eater');
        W.equip('left', 'wf_probe_ward');
        W.fakeXR = true; W.st = 0; W.log.ward.length = 0;
        W.scripts.left = () => ({ p: [-0.25, -0.15, -0.35], d: [0, 0, -1] });
        W.scripts.right = () => ({ p: [0.25, -0.3, -0.3], d: [0, 0.3, -1] });
        W.secs(0.6);
        const from = W.at(-0.25, -0.15, -7), to = W.at(-0.25, -0.15, 0);
        g.spells.localCaster.ctx.left.state.ward && (g.spells.localCaster.ctx.left.state.ward.raisedAt = -99);
        const p = g.projectiles.spawn('iceShard', from, to.clone().sub(from).normalize().multiplyScalar(20), null, {});
        W.secs(0.6);
        const im = L.imbue.get(W.ctx('right'));
        const out = { ward: W.log.ward.slice(), alive: p.alive, el: im && im.el, n: im && im.n, hasWard: !!W.ctx('left').state.ward };
        W.scripts.left = W.scripts.right = null; W.fakeXR = false;
        g.spells.localCaster.setSpell('left', 'ward');
        return out;
      });
      console.log('ward absorb', JSON.stringify(w));
      H.assert(w.ward.includes('frost') && !w.alive, `the shield absorbs the frost shard (${w.ward})`);
      H.assert(w.el === 'frost' && w.n === 5, `frost given to the other hand x5 (${w.el} ${w.n})`);
    }

    // ------------------------------------------------------------------------------------------ cost: 4 chains
    // ------------------------------------------------------------------------------------------ remote view (W5)
    // a remote peer's hand holds a clone of the def's model: its FlexView simulates the chain from the hand's world
    // transform alone (no archetype, no hits)
    if (want('view')) {
      const v = await t.eval(() => {
        const W = window.__wf, g = W.g, T = W.T;
        W.reset(); W.killAll();
        const def = g.spells.get('wf_probe_flail');
        const m = def.model(T, def); g.scene.add(m);
        let view = null; m.traverse((o) => { if (o.isFlexView) view = o; });
        const c = W.at(0.3, 0, -2.2);
        let maxSeg = 0, moved = 0;
        for (let i = 0; i < 120; i++) {
          m.position.set(c.x + 0.3 * Math.sin(i * 0.08), c.y, c.z); m.updateMatrixWorld(true);
          W.render();
          const st = view && view.st; if (!st) continue;
          for (let j = 0; j < st.n - 1; j++) maxSeg = Math.max(maxSeg, Math.hypot(st.pos[j * 3 + 3] - st.pos[j * 3], st.pos[j * 3 + 4] - st.pos[j * 3 + 1], st.pos[j * 3 + 5] - st.pos[j * 3 + 2]) / st.rest[j]);
          moved = Math.max(moved, st.tipSpeed);
        }
        const st = view && view.st, k = st ? (st.n - 1) * 3 : 0;
        const out = { has: !!view, sim: !!st, finite: st ? st.pos.every(Number.isFinite) : false, maxSeg, moved,
          drop: st ? st.ay - st.pos[k + 1] : 0, driver: view ? view.driver : "x" };
        m.removeFromParent();
        return out;
      });
      console.log('remote view', JSON.stringify(v));
      H.assert(v.has && v.sim && v.finite, 'remote held model: FlexView self-simulates');
      H.assert(v.driver === null, 'remote view has no driver (no hits, no archetype)');
      H.assert(v.maxSeg < 1.08 && v.moved > 0.3, `remote chain swings without stretching (seg ${v.maxSeg.toFixed(3)}, tip ${v.moved.toFixed(2)} m/s)`);
      H.assert(v.drop > 0.6, `remote chain hangs from the handle (${v.drop.toFixed(2)} m)`);
    }

    if (want('cost')) {
      const c = await t.eval(() => {
        const W = window.__wf, g = W.g, L = W.L;
        W.reset(); W.killAll();
        const def = g.spells.get('wf_probe_chain');
        let ms = 0, calls = 0;
        const up = def.update;
        def.update = function (ctx, dt) { const t0 = performance.now(); up.call(this, ctx, dt); ms += performance.now() - t0; calls++; };
        W.equip('right', 'wf_probe_chain'); W.equip('left', 'wf_probe_chain');
        const rivals = [];
        for (const x of [-2, 2]) {
          const a = g.actors.spawn('rival', W.at(x, 0, -5), { team: 'enemy', instant: true });
          if (a) { a.aiPaused = true; a.caster?.setSpell('right', 'wf_probe_chain'); rivals.push(a); }
        }
        W.fakeXR = true; W.st = 0;
        W.scripts.right = (s) => { const a = s * 12; return { p: [0.25 + 0.2 * Math.cos(a), -0.1 + 0.2 * Math.sin(a), -0.45], d: [0, 0.3, -1] }; };
        W.scripts.left = (s) => { const a = s * 9; return { p: [-0.25 + 0.2 * Math.cos(a), -0.2, -0.45 + 0.2 * Math.sin(a)], d: [0, 0, -1] }; };
        W.secs(0.5);
        ms = 0; calls = 0;
        const F = 180; W.step(F);
        def.update = up;
        const per = calls / F;
        const out = { msPerFrame: ms / F, callsPerFrame: per, msPerChain: calls ? ms / calls : 0, rivals: rivals.length, rivalChain: rivals.map((a) => a.caster?.ctx?.right?.def?.id) };
        W.scripts.left = W.scripts.right = null; W.fakeXR = false;
        for (const a of rivals) W.kill(a);
        g.spells.localCaster.setSpell('left', 'ward');
        return out;
      });
      console.log('cost', JSON.stringify(c));
      H.assert(c.callsPerFrame >= 3.9, `4 chains alive and updated each frame (${c.callsPerFrame.toFixed(2)} per frame; rivals ${c.rivalChain})`);
      H.assert(c.msPerFrame < 1.0, `4 chains cost < 1 ms per frame in the test browser (${c.msPerFrame.toFixed(3)} ms, ${c.msPerChain.toFixed(3)} ms per chain)`);
    }

    const errs = t.logs.filter((l) => l.startsWith('[pageerror]') || (l.startsWith('[error]') && !/favicon|404/.test(l)));
    if (errs.length) console.log(errs.slice(0, 8).join('\n'));
    H.assert(errs.length === 0, `no page errors (${errs.length})`);
  } finally {
    await t.close();
  }
});
