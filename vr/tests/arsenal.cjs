// ARSENAL generic robustness test: drives EVERY registered arsenal def (or --only ids) through the same gesture
// battery on both hands, on desktop (mouse) and with scripted "VR" hands (fake XR: tracked hand poses + triggers),
// then unequip, death / respawn and a mode-change clear. Asserts: no errors / unknown sounds, no NaN, player
// inside the map, mana / cooldowns sane, motion modifiers back to defaults, arsenal entities / buffs / ghosts,
// spell effects and wards back to baseline after the clear, per-def frame cost under a generous threshold.
// Prints coverage N/total, the catalogue ids without a content def yet (arsenal.missing) and the worst offenders.
// Run: timeout 900 nice -n 10 node tests/arsenal.cjs [--only id1,id2] [--kind k] [--cat c] [--shard i/n] [--strict]
//      [--scripts-only] [--shots]   (options: tests/lib/arsenal-select.cjs; at ~300 entries run 3 shards: 1/3 2/3 3/3)
// Behaviour scripts: the EX table below + every tests/arsenal-scripts/*.cjs (module.exports = { id: 'code' }), one
// file per content batch so batch authors never edit the same lines (docs/ARSENAL-IMPL.md 'Tests').
const H = require('./lib/harness.cjs');
const path = require('node:path'), fs = require('node:fs');
const SEL = require('./lib/arsenal-select.cjs');

const OPT = SEL.parseArgs(process.argv.slice(2));
const ONLY = OPT.only;
const SHOTS = OPT.shots;
const DT = 1 / 60;
const COST_FAIL_MS = 6;      // avg spells.update ms per frame while a def is exercised (SwiftShader CPU; generous)
const COST_SPIKE_MS = 60;    // single-frame spike (2nd worst frame: the very first use of a system may compile / allocate)

H.run('arsenal', async () => {
  const t = await H.start({ query: 'test&mode=sandbox', echo: false });
  try {
    await t.step(30);
    // ------------------------------------------------------------------------------------------ page helpers
    await t.eval(([DT]) => {
      const G = window.__game, g = G.game, T = G.THREE, rig = g.rig;
      const W = window.__ars = {
        G, g, T, dt: DT, warns: [], fakeXR: false, inRig: false, scripts: { left: null, right: null }, st: 0,
        ms: { sum: 0, n: 0, max: 0, max2: 0 }, frameMs: { sum: 0, n: 0 },
        render0: g.render,
      };
      g.render = () => {};
      // count unknown sounds / arsenal warnings
      const warn0 = console.warn.bind(console);
      console.warn = (...a) => { const s = a.join(' '); if (/unknown sound|\[arsenal\]/.test(s)) W.warns.push(s.slice(0, 160)); warn0(...a); };
      // time spells.update (casters + effects ticker + wards)
      const su = g.spells.update.bind(g.spells);
      g.spells.update = (dt) => { const t0 = performance.now(); su(dt); const ms = performance.now() - t0; W.ms.sum += ms; W.ms.n++; if (ms > W.ms.max) { W.ms.max2 = W.ms.max; W.ms.max = ms; } else if (ms > W.ms.max2) W.ms.max2 = ms; };
      // ---- fake XR: isXR is true for gameplay, false inside rig.update (flat input path keeps running)
      Object.defineProperty(rig, 'isXR', { configurable: true, get() { return W.fakeXR && !W.inRig; } });
      const ru = rig.update.bind(rig);
      rig.update = (dt, f) => { W.inRig = true; try { ru(dt, f); } finally { W.inRig = false; } };
      const uf = rig._updateFlat.bind(rig);
      const _o = new T.Vector3(), _d = new T.Vector3(), _m = new T.Matrix4(), _q = new T.Quaternion(), _up = new T.Vector3(0, 1, 0);
      rig._updateFlat = (dt) => {
        W.st += dt;
        // buttons come from the flat input (mouse = triggers, E/Q = grips) so edges stay consistent
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = s(W.st, W);
          rig.flat.mouse[side === 'right' ? 0 : 2] = !!k.trig;
          if (k.grip) rig.flat.keys.add(side === 'right' ? 'KeyE' : 'KeyQ'); else rig.flat.keys.delete(side === 'right' ? 'KeyE' : 'KeyQ');
          W['_k' + side] = k;
        }
        uf(dt);
        const yaw = rig.flat.yaw;
        _q.setFromAxisAngle(_up, yaw);
        for (const side of ['left', 'right']) {
          const s = W.scripts[side]; if (!s) continue;
          const k = W['_k' + side], h = rig.hands[side];
          _o.fromArray(k.p).applyQuaternion(_q).add(rig.head);
          h.pos.copy(_o); h.aimPos.copy(_o);
          if (k.target) _d.fromArray(k.target).sub(_o); else _d.fromArray(k.d).applyQuaternion(_q);
          _d.normalize();
          h.aimDir.copy(_d);
          _m.lookAt(_o, _d.clone().add(_o), _up);
          h.quat.setFromRotationMatrix(_m);
          if (k.roll) h.quat.multiply(new T.Quaternion().setFromAxisAngle(new T.Vector3(0, 0, 1), k.roll));
          h.aimQuat.copy(h.quat);
        }
      };
      W.tel = { casts: 0, shots: 0, fizz: {}, dmg: 0, dmgTypes: {} };
      g.events.on('spell:cast', (pl) => { if (!pl.remote) W.tel.casts++; });
      const sp = g.projectiles.spawn.bind(g.projectiles);
      g.projectiles.spawn = (...a) => { const p = sp(...a); if (p && a[3] === g.player) W.tel.shots++; return p; };
      g.events.on('spell:fizzle', (e) => { const r = e.reason || '?'; W.tel.fizz[r] = (W.tel.fizz[r] || 0) + 1; });
      g.events.on('damage', (e) => { if (e.source === g.player && e.target !== g.player) { W.tel.dmg += e.amount || 0; W.tel.dmgTypes[e.type] = 1; } });
      W.step = (n) => { for (let i = 0; i < n; i++) { const t0 = performance.now(); G.step(1, DT); W.frameMs.sum += performance.now() - t0; W.frameMs.n++; } };
      W.secs = (s) => W.step(Math.max(1, Math.round(s / DT)));
      W.home = g.player.position.clone();
      W.dummy = null;
      W.dist = 6;
      W.spawnDummy = (fresh) => {
        if (fresh && W.dummy) { const i = g.actors.list.indexOf(W.dummy); if (i >= 0) { try { W.dummy.dispose(); } catch (e) { /* */ } g.actors.list.splice(i, 1); } W.dummy = null; }
        if (W.dummy && W.dummy.alive) return W.dummy;
        const x = W.home.x, z = W.home.z - W.dist, y = g.terrain.heightAt(x, z);
        W.dummy = g.actors?.spawn?.('dummy', new T.Vector3(x, y, z), { team: 'enemy' }) || null;
        return W.dummy;
      };
      W.reset = (dist = 6) => {
        W.dist = dist;
        const p = g.player;
        if (!p.alive) p.respawn?.();
        G.teleport(W.home.x, g.terrain.heightAt(W.home.x, W.home.z) + 0.1, W.home.z, 0);
        G.look(0, -0.05);
        p.hp = p.maxHp; p.mana = p.maxMana; p.infiniteMana = false;
        for (const s of ['left', 'right']) { g.spells.localCaster.cooldowns[s] = 0; }
        W.spawnDummy(true);
      };
      W.dummyAim = () => { const d = W.spawnDummy(); const v = new T.Vector3(); if (d) (d.getAimPoint ? d.getAimPoint(v) : v.copy(d.center || d.position)); else v.set(W.home.x, W.home.y + 1, W.home.z - 6); return v.toArray(); };
      W.groundAim = () => [W.home.x + 0.5, g.terrain.heightAt(W.home.x + 0.5, W.home.z - 3), W.home.z - 3];
      W.counts = () => {
        const a = g.arsenal;
        return {
          ents: a.entities.size, buffs: a.buffs.count, ghosts: a.ghosts.mesh ? a.ghosts.mesh.count : 0,
          effects: g.spells.effects.list.filter((e) => !e.arsenal).length, wards: g.spells.wards.length,
          proj: g.projectiles.list.filter((p) => p.alive).length, particles: g.particles.stats?.().total ?? 0,
          vfx: g.vfx.stats?.() ?? {}, pieces: g.pieces.stats?.().total ?? g.pieces.stats?.().pieces ?? 0,
        };
      };
      W.sane = (tag) => {
        const p = g.player, bad = [];
        const fin = (v) => Number.isFinite(v);
        if (![p.position.x, p.position.y, p.position.z, p.hp, p.mana, p.vy, p.extVel.x, p.extVel.z].every(fin)) bad.push('player NaN');
        if (p.alive && g.terrain.inside && !g.terrain.inside(p.position.x, p.position.z)) bad.push('player outside map');
        if (p.alive && p.position.y < g.terrain.heightAt(p.position.x, p.position.z) - 1.5) bad.push(`player under ground ${p.position.y.toFixed(2)}`);
        if (p.mana < -1e-6 || p.mana > p.maxMana + 1e-6) bad.push(`mana ${p.mana}`);
        for (const s of ['left', 'right']) { const c = g.spells.localCaster.cooldowns[s]; if (!fin(c) || c < 0 || c > 120) bad.push(`cooldown ${s} ${c}`); }
        for (const c of g.combatants()) if (c.position && ![c.position.x, c.position.y, c.position.z].every(fin)) bad.push(`NaN combatant ${c.name || c.kind}`);
        for (const pr of g.projectiles.list) if (pr.alive && ![pr.pos.x, pr.pos.y, pr.pos.z].every(fin)) bad.push('NaN projectile');
        for (const e of g.arsenal.entities.list) if (![e.pos.x, e.pos.y, e.pos.z].every(fin)) bad.push(`NaN entity ${e.key}`);
        return bad.map((b) => `${tag}: ${b}`);
      };
      W.motionDefault = () => { const m = g.player.motion; return m.gravityScale === 1 && m.speedScale === 1 && m.jumpScale === 1 && m.airControl === 1 && m.airJumps === 0 && !m.noFallDamage; };
    }, [DT]);

    const info = await t.eval(() => {
      const a = window.__ars.g.arsenal;
      const meta = {};
      for (const d of window.__ars.g.spells.list) meta[d.id] = { kind: d.kind || 'spell', category: d.category || '' };
      return { count: a.count, total: a.total, implemented: a.implemented.slice(), missing: a.missing.slice(), problems: a.problems.slice(), meta };
    });
    console.log(`coverage ${info.count}/${info.total} (missing ${info.missing.length})`);
    if (info.missing.length) console.log(`missing (no content def yet${OPT.strict ? '' : '; listed, not failed: --strict fails'}):\n  ${info.missing.join(' ')}`);
    if (info.problems.length) console.log(`problems:\n  ${info.problems.join('\n  ')}`);
    H.assert(info.problems.length === 0, 'arsenal problems');
    if (OPT.strict) H.assert(info.missing.length === 0, `--strict: ${info.missing.length} catalogue id(s) without a content def`);
    const ids = SEL.selectIds(info.implemented, info.meta, OPT);
    console.log(`selected ${ids.length} id(s)${OPT.shard ? ` (shard ${OPT.shard.i}/${OPT.shard.n})` : ''}${OPT.kinds ? ` kind ${OPT.kinds}` : ''}${OPT.cats ? ` cat ${OPT.cats}` : ''}${OPT.scriptsOnly ? ' (behaviour scripts only)' : ''}`);
    for (const id of ids) H.assert(info.implemented.includes(id), `not registered: ${id}`);
    const base = await t.eval(() => window.__ars.counts());

    // ------------------------------------------------------------------------------------------ gesture battery
    // VR scripts: hand offsets in the head's yaw frame (x right, y up, -z forward), d = aim dir, target = world point.
    const battery = async (id, side) => t.eval(([id, side]) => {
      const W = window.__ars, g = W.g, G = W.G, other = side === 'right' ? 'left' : 'right';
      const sx = side === 'right' ? 1 : -1, ox = -sx;
      const out = [];
      const run = (name, secs, fnSide, fnOther, dist = 6, at = null) => {
        W.reset(dist);
        W.scripts[side] = fnSide; W.scripts[other] = fnOther || null; W.st = 0;
        if (at) { W.secs(at.t); at.fn(); W.secs(secs - at.t); } else W.secs(secs);
        W.scripts.left = W.scripts.right = null;
        G.mouse(0, false); G.mouse(2, false); G.press('KeyE', false); G.press('KeyQ', false);
        W.secs(0.25);
        out.push(...W.sane(`${id}/${side}/vr-${name}`));
      };
      const rest = [0.22 * sx, -0.3, -0.4], fwd = [0, 0, -1];
      const lerp = (a, b, k) => [a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k];
      const seg = (t0, t1, a, b, t) => lerp(a, b, Math.min(1, Math.max(0, (t - t0) / (t1 - t0))));
      W.fakeXR = true;
      try {
        g.spells.localCaster.setSpell(side, id);
        W.secs(0.2);
        // tap
        run('tap', 0.6, (t) => ({ p: rest, d: fwd, trig: t < 0.1 }));
        // long hold aimed at the ground / at the dummy
        run('hold-ground', 2, (t) => ({ p: rest, target: W.groundAim(), trig: t < 1.5 }));
        run('hold-dummy', 2, (t) => ({ p: rest, target: W.dummyAim(), trig: t < 1.5 }));
        // fast horizontal swing arc (with and without trigger), vertical chop, upswing
        const arc = (t, t0, dur, trig) => {
          const k = Math.min(1, Math.max(0, (t - t0) / dur)), a = (0.9 - 1.8 * k) * sx;
          const p = [Math.sin(a) * 0.6, -0.25, -0.15 - Math.cos(a) * 0.45];
          return { p, d: [Math.sin(a) * 0.7, -0.05, -Math.cos(a)], trig };
        };
        run('swing', 1.4, (t) => (t < 0.3 ? arc(t, 0, 1, false) : t < 0.7 ? arc(t, 0.3, 0.22, false) : arc(t, 0.9, 0.22, t > 0.85 && t < 1.2)), null, 1.4);
        run('chop', 1.2, (t) => ({ p: seg(0.3, 0.5, [0.15 * sx, 0.35, -0.25], [0.15 * sx, -0.75, -0.55], t), d: t < 0.3 ? [0, 0.6, -0.8] : seg(0.3, 0.5, [0, 0.6, -0.8], [0, -0.85, -0.5], t), trig: false }), null, 1.4);
        run('upswing', 1.0, (t) => ({ p: seg(0.3, 0.45, [0.2 * sx, -0.8, -0.4], [0.2 * sx, 0.3, -0.5], t), d: seg(0.3, 0.45, [0, -0.6, -0.8], [0, 0.6, -0.8], t), trig: false }), null, 1.4);
        // incoming hostile bolt at the held hand: plain block, then a late swat (parry)
        const shoot = () => { const d = W.spawnDummy(), h = g.rig.hands[side], from = new W.T.Vector3().fromArray(W.dummyAim()); const v = h.pos.clone().sub(from).setLength(18); g.projectiles.spawn('custom', from, v, d, { style: 'orb', radius: 0.08, damage: 4, dmgType: 'magic', life: 2 }); };
        run('block', 1.2, () => ({ p: rest, d: fwd, trig: false }), null, 6, { t: 0.2, fn: shoot });
        run('parry', 1.2, (t) => ({ p: t < 0.45 ? rest : seg(0.45, 0.6, rest, [0.0, -0.2, -0.45], t), d: fwd, trig: t > 0.42 && t < 0.5 }), null, 6, { t: 0.2, fn: shoot });
        // punch (trigger held, fast forward thrust), throw (wind-up, fast forward, release mid-swing)
        run('punch', 1.0, (t) => ({ p: seg(0.25, 0.37, [0.2 * sx, -0.2, -0.1], [0.2 * sx, -0.12, -0.62], t), d: fwd, trig: t < 0.6 }));
        run('throw', 3.2, (t) => ({ p: seg(0.3, 0.42, [0.25 * sx, 0.05, 0.15], [0.25 * sx, 0.0, -0.55], t), d: [0, 0.15, -1], trig: t < 0.4, roll: 0.4 * sx }));
        // draw apart: this hand holds forward, the other pinches near it and pulls back to the cheek
        run('draw', 2.4, () => ({ p: [0.08 * sx, -0.1, -0.6], d: fwd, trig: false }),
          (t) => ({ p: seg(0.2, 1.0, [0.08 * sx, -0.1, -0.5], [0.04 * ox, -0.06, -0.02], t), d: fwd, trig: t > 0.1 && t < 1.8 }));
        // hand to the mouth (drink / breathe), held
        run('mouth', 2.2, (t) => ({ p: seg(0, 0.35, rest, [0.02 * sx, -0.1, -0.1], t), d: fwd, trig: t > 0.05 && t < 1.7 }));
        // grip press (material cycle / alt actions) while aiming
        run('grip', 0.6, (t) => ({ p: rest, d: fwd, trig: false, grip: t > 0.1 && t < 0.2 }));
      } finally { W.fakeXR = false; W.scripts.left = W.scripts.right = null; }
      // desktop gestures (mouse button 0 = right hand, 2 = left hand)
      const btn = side === 'right' ? 0 : 2;
      const desk = (name, frames, fn, dist = 6) => { W.reset(dist); W.st = 0; for (let i = 0; i < frames; i++) { fn(i); W.step(1); } G.mouse(btn, false); W.secs(0.3); out.push(...W.sane(`${id}/${side}/desk-${name}`)); };
      desk('click', 30, (i) => G.mouse(btn, i < 3));
      desk('hold-dummy', 110, (i) => G.mouse(btn, i < 80));
      desk('hold-ground', 110, (i) => { if (i === 0) G.look(0, -0.7); G.mouse(btn, i < 80); });
      desk('flick-down', 90, (i) => { G.mouse(btn, i < 50); if (i === 30) G.swing(0, 260); }, 1.4);
      desk('flick-up', 90, (i) => { G.mouse(btn, i < 50); if (i === 30) G.swing(0, -260); }, 1.4);
      desk('click-x3', 90, (i) => G.mouse(btn, i % 30 < 3), 1.4);
      return out;
    }, [id, side]);

    const results = [];
    let shotsPending = [];
    for (const id of (OPT.scriptsOnly ? [] : ids)) {
      const r0 = await t.eval(() => { const W = window.__ars; W.ms = { sum: 0, n: 0, max: 0, max2: 0 }; W.frameMs = { sum: 0, n: 0 }; W.warns.length = 0; W.g.worldgen?.reset?.(); W.tel = { casts: 0, shots: 0, fizz: {}, dmg: 0, dmgTypes: {} }; W.p0 = W.counts().pieces; return W.g.errors.length; });
      const bad = [];
      for (const side of ['right', 'left']) bad.push(...await battery(id, side));
      // unequip + death / respawn
      bad.push(...await t.eval((id) => {
        const W = window.__ars, g = W.g, G = W.G, out = [];
        g.spells.localCaster.setSpell('right', 'fireball'); g.spells.localCaster.setSpell('left', 'frost');
        W.secs(0.3);
        W.reset();
        g.spells.localCaster.setSpell('right', id);
        W.secs(0.1);
        G.mouse(0, true); W.secs(0.3);
        g.player.damage(1e6, 'magic', null, null, null, true);
        W.secs(0.5);
        G.mouse(0, false);
        if (!g.player.alive) g.player.respawn();
        W.secs(0.5);
        out.push(...W.sane(`${id}/death`));
        g.spells.localCaster.setSpell('right', 'fireball');
        W.secs(3);
        if (!W.motionDefault()) out.push(`${id}: player.motion not back to defaults after unequip`);
        return out;
      }, id));
      const after = await t.eval(() => window.__ars.counts());
      // mode-change clear (what Modes._prepare does to world-level effects)
      const cleared = await t.eval(() => {
        const W = window.__ars, g = W.g;
        g.worldFX.clear(); g.projectiles.clear?.(); g.vfx.clear?.(); g.fire.clear?.();
        g.events.emit('mode:start', { mode: g.modes.current });
        W.secs(0.5);
        return W.counts();
      });
      if (cleared.ents) bad.push(`${id}: ${cleared.ents} arsenal entities after clear`);
      if (cleared.buffs) bad.push(`${id}: ${cleared.buffs} buffs after clear`);
      if (cleared.ghosts) bad.push(`${id}: ${cleared.ghosts} ghosts after clear`);
      if (cleared.effects > base.effects) bad.push(`${id}: spell effects ${cleared.effects} > baseline ${base.effects}`);
      if (cleared.wards > base.wards) bad.push(`${id}: wards ${cleared.wards} > baseline ${base.wards}`);
      const m = await t.eval(() => { const W = window.__ars; return { avg: W.ms.sum / Math.max(1, W.ms.n), max: W.ms.max2, max1: W.ms.max, frame: W.frameMs.sum / Math.max(1, W.frameMs.n), warns: W.warns.slice(0, 5), errs: W.g.errors.slice(), tel: W.tel, dp: W.counts().pieces - W.p0 }; });
      const errs = m.errs.slice(r0);
      if (errs.length) bad.push(`${id}: errors: ${errs.slice(0, 4).join(' | ')}`);
      if (m.warns.length) bad.push(`${id}: warnings: ${m.warns.join(' | ')}`);
      if (m.avg > COST_FAIL_MS) bad.push(`${id}: spells.update avg ${m.avg.toFixed(2)} ms > ${COST_FAIL_MS}`);
      if (m.max > COST_SPIKE_MS) bad.push(`${id}: spells.update spike ${m.max.toFixed(1)} ms > ${COST_SPIKE_MS}`);
      results.push({ id, avg: m.avg, max: m.max, frame: m.frame, leftover: after.ents, proj: after.proj, bad });
      console.log(`${bad.length ? 'FAIL' : 'ok  '} ${id.padEnd(26)} spells ${m.avg.toFixed(2)} ms avg / ${m.max.toFixed(1)} max, frame ${m.frame.toFixed(1)} ms, left ents ${after.ents} proj ${after.proj} | casts ${m.tel.casts} shots ${m.tel.shots} dmg ${m.tel.dmg.toFixed(0)} [${Object.keys(m.tel.dmgTypes)}] pieces ${m.dp >= 0 ? '+' : ''}${m.dp} fizz ${JSON.stringify(m.tel.fizz)}${bad.length ? '\n     ' + bad.slice(0, 6).join('\n     ') : ''}`);
      if (SHOTS) shotsPending.push(id);
    }
    const worst = results.slice().sort((a, b) => b.avg - a.avg).slice(0, 5);
    console.log(`worst offenders (spells.update avg ms): ${worst.map((r) => `${r.id} ${r.avg.toFixed(2)}`).join(', ')}`);
    console.log(`coverage ${info.count}/${info.total}`);

    // ------------------------------------------------------------------------------------------ exemplar behaviour
    // Spot checks that the reference implementations really do their thing (desktop input, right hand).
    const EX = {
      bolt_step: `G.mouse(0, true); W.secs(0.1); G.mouse(0, false); W.secs(0.3); const d = g.player.position.distanceTo(W.home); ok(d > 3, 'blinked ' + d.toFixed(1) + ' m');`,
      haze_ichimonji_katana: `W.reset(1.3); const h0 = W.dummy.hp; for (let i = 0; i < 3; i++) { G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.45); } ok(W.tel.dmg > 0, 'swings hit the dummy (' + W.tel.dmg.toFixed(0) + ')');`,
      skyquake_warhammer: `G.look(0, -0.5); W.secs(0.1); for (let i = 0; i < 2; i++) { G.swing(0, 200); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.9); } ok(W.tel.casts > 0, 'slam cast ' + W.tel.casts);`,
      distant_song_longbow: `G.mouse(0, true); W.secs(1.2); G.mouse(0, false); W.secs(0.6); ok(W.tel.shots === 1, 'arrow loosed'); ok(W.tel.dmg > 25, 'full-draw arrow hit (' + W.tel.dmg.toFixed(0) + ')');`,
      azure_flash_pistol: `for (let i = 0; i < 9; i++) { G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.25); } ok(W.tel.shots === 8, '8-shot cell (' + W.tel.shots + ')'); W.secs(1.5); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.2); ok(W.tel.shots === 9, 'auto reload');`,
      afterglow_buckler: `ok(g.spells.wards.length > 0, 'ward raised'); const c = g.spells.localCaster.ctx.right; const w0 = c.state.ward; g.arsenal.epoch++; W.step(2); ok(c.state.ward && c.state.ward !== w0 && !c.state.ward.lowered && w0.lowered, 'ward re-announced on mode/session change'); c.state.charges = 2; G.mouse(0, true); W.secs(0.5); G.mouse(0, false); W.secs(0.3); ok(c.state.charges === 0 && W.tel.dmg > 0, 'discharge beam hit (' + W.tel.dmg.toFixed(0) + ')');`,
      swallow_boomerang: `G.mouse(0, true); W.secs(0.2); G.mouse(0, false); W.secs(0.05); ok(g.arsenal.entities.size === 1, 'returning entity'); let caught = false; for (let i = 0; i < 240 && !caught; i++) { W.step(1); const e = g.arsenal.entities.list[0]; if (e && e.data.back && e.data.p.pos.distanceTo(g.rig.hands.right.pos) < 1.0) { G.mouse(0, true); W.step(1); G.mouse(0, false); caught = true; } } W.step(2); ok(caught && g.spells.localCaster.ctx.right.state.combo >= 0, 'came back');`,
      bloom_draught: `g.player.hp = 40; G.mouse(0, true); W.secs(0.7); G.mouse(0, false); W.secs(2); ok(g.player.hp > 55, 'healed to ' + g.player.hp.toFixed(0)); ok(g.arsenal.buffs.count === 1, 'regen buff');`,
      inferno_jar: `G.look(0, 0.25); W.secs(0.1); G.mouse(0, true); W.secs(0.3); G.mouse(0, false); W.secs(2.5); ok(W.tel.shots >= 7, 'jar + droplets (' + W.tel.shots + ')');`,
      spring_glyph: `G.look(0, -1.2); W.secs(0.1); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.1); ok(g.arsenal.entities.size === 1, 'rune placed'); const e = g.arsenal.entities.list[0]; const y0 = g.player.position.y; W.secs(0.8); ok(g.player.position.y > y0 + 0.5 || g.player.vy > 3, 'launched (dy ' + (g.player.position.y - y0).toFixed(2) + ')');`,
      block_trowel: `G.look(0, -0.6); W.secs(0.1); const n0 = g.pieces.stats().total; G.mouse(0, true); W.step(2); G.look(0.25, -0.45); W.secs(0.3); G.mouse(0, false); W.step(2); ok(g.pieces.stats().total === n0 + 1, 'box placed');`,
      // review fixes: cumulative decoy absorption, no cooldown bypass by swapping, early release on desktop,
      // ult spent at the wave cast (and the snap still works), orbit cooldown kept across a swap
      hollow_double: `G.look(0, -0.6); W.secs(0.1); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.2); const e = g.arsenal.entities.find('hollow_double', g.player); ok(!!(e && e.data.actor), 'decoy planted'); if (e && e.data.actor) { for (let i = 0; i < 3; i++) { e.data.actor.damage(25, 'magic', null); W.secs(0.3); } ok(e.data.absorbed >= 60, 'absorbed ' + e.data.absorbed); ok(!g.arsenal.entities.find('hollow_double', g.player), 'imploded after 3 x 25'); } W.secs(1); const c = g.spells.localCaster; c.cooldowns.right = 0; G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.2); ok(!!g.arsenal.entities.find('hollow_double', g.player), 're-planted'); c.setSpell('right', 'fireball'); c.setSpell('right', 'hollow_double'); ok(c.cooldowns.right > 5, 'swap keeps cooldown (' + c.cooldowns.right.toFixed(1) + ')');`,
      orbit_stones: `G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.5); const c = g.spells.localCaster; ok(g.arsenal.entities.size > 0, 'stones raised'); c.setSpell('right', 'fireball'); c.setSpell('right', 'orbit_stones'); ok(c.cooldowns.right > 1, 'swap keeps cooldown (' + c.cooldowns.right.toFixed(1) + ')');`,
      puppet_ivy: `W.dummy.position.y -= 50; const T = W.T, x = W.home.x, z = W.home.z - 5; const gol = g.actors.spawn('golem', new T.Vector3(x, g.terrain.heightAt(x, z), z), { team: 'enemy' }); ok(!!gol, 'golem'); W.step(1); const v = new T.Vector3(); gol.getAimPoint ? gol.getAimPoint(v) : v.copy(gol.position).setY(gol.position.y + 1.2); const h = g.rig.head; G.look(Math.atan2(-(v.x - h.x), -(v.z - h.z)), Math.atan2(v.y - h.y, Math.hypot(v.x - h.x, v.z - h.z))); W.secs(0.1); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.6); const c = g.spells.localCaster; ok(!!g.arsenal.entities.find('puppet_ivy', g.player) && gol.team === g.player.team, 'golem bound'); ok(c.cooldowns.right === 0, 'hand free while bound'); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.2); ok(!g.arsenal.entities.find('puppet_ivy', g.player) && gol.team === 'enemy', 're-press released'); ok(!W.tel.fizz.cooldown, 'no cooldown fizzle'); ok(c.cooldowns.right > 10, 'cooldown after release (' + c.cooldowns.right.toFixed(1) + ')'); const i = g.actors.list.indexOf(gol); if (i >= 0) { gol.dispose?.(); g.actors.list.splice(i, 1); }`,
      white_zero_hour: `g.player.ult = 1; G.mouse(0, true); W.secs(1); G.mouse(0, false); W.secs(0.1); ok(!!g.arsenal.entities.find('white_zero_hour', g.player), 'wave out'); ok(g.player.ult < 1e-6, 'ult spent at cast (' + g.player.ult + ')'); W.secs(0.6); G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.2); ok(!g.arsenal.entities.find('white_zero_hour', g.player), 'snap shattered'); ok(g.player.ult < 0.9, 'ult not refunded (only hit gain: ' + g.player.ult.toFixed(2) + ')');`,
      // review fixes: halo cooldown survives a swap; sky_reel gust is temporary; fort recall spares a reused slot;
      // frost pillars never encase the shooter
      rubble_halo: `G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.3); ok(g.arsenal.buffs.has(g.player, 'rubble_halo'), 'halo buff'); const C = g.spells.localCaster; C.setSpell('right', 'fireball'); W.step(2); C.setSpell('right', 'rubble_halo'); W.step(2); ok(C.cooldowns.right > 30, 'cooldown kept across swap (' + C.cooldowns.right.toFixed(1) + ' s)');`,
      sky_reel: `const wf = g.worldFX, w0 = wf.wind.clone(); const c = g.spells.localCaster.ctx.right; g.spells.get('sky_reel').execute(c, { extra: { op: 'clear' }, origin: g.player.position.clone(), dir: new W.T.Vector3(0, 0, -1), power: 1 }); ok(Math.abs(wf.wind.z + 6) < 1e-6, 'gust set (' + wf.wind.z.toFixed(1) + ')'); g.arsenal.clear(); ok(wf.wind.distanceTo(w0) < 1e-6, 'wind restored after clear'); g.spells.get('sky_reel').execute(c, { extra: { op: 'clear' }, origin: g.player.position.clone(), dir: new W.T.Vector3(1, 0, 0), power: 1 }); W.secs(26); ok(wf.wind.distanceTo(w0) < 1e-6, 'wind restored after expiry');`,
      throwable_fort: `G.look(0, -0.15); W.secs(0.1); G.mouse(0, true); W.secs(0.5); G.mouse(0, false); W.secs(2); const e = g.arsenal.entities.find('throwable_fort'); ok(e && e.data.mode === 'wall', 'fort deployed (' + (e && e.data.mode) + ')'); const old = e && e.data.p; const q = g.projectiles.spawn('custom', g.player.position.clone().setY(40), new W.T.Vector3(0, 1, 0), null, { style: 'orb', radius: 0.05, damage: 0, life: 3 }); ok(q === old, 'pool slot reused (precondition)'); G.mouse(0, true); W.step(2); G.mouse(0, false); W.step(2); ok(q.alive, 'recall spared the unrelated projectile'); ok(e.data.mode === 'return' && e.pos.y < 20, 'return starts from the fort');`,
      frost_pillar_bow: `const pillars = () => { const pp = g.player.position; let bad = 0, n = 0; for (const e of g.arsenal.entities.list) if (e.key === 'frost_spikes') for (const sp of e.data.list) { if (!sp.body) continue; n++; const t = sp.body.translation(); if (Math.hypot(t.x - pp.x, t.z - pp.z) < 0.6) bad++; } return [n, bad]; }; const shot = (pitch) => { G.look(0, pitch); W.secs(0.1); G.mouse(0, true); W.secs(1.2); G.mouse(0, false); W.secs(0.6); }; shot(-0.5); const a = pillars(); ok(a[0] > 0, 'pillars spawn ahead (' + a[0] + ')'); g.arsenal.clear(); W.reset(6); shot(-1.5); const b = pillars(); ok(b[1] === 0, 'no pillar on the shooter (' + b[0] + ' pillars, ' + b[1] + ' on player)');`,
      tow_hook: `G.look(0, -0.25); W.secs(0.1); const p0 = g.player.position.clone(); G.mouse(0, true); W.secs(1.0); const moved = g.player.position.distanceTo(p0); G.mouse(0, false); W.secs(0.5); ok(moved > 1, 'reeled ' + moved.toFixed(1) + ' m');`,
    };
    // per-batch script files (tests/arsenal-scripts/*.cjs) merged after the in-file table
    const loaded = SEL.loadScripts(path.join(__dirname, 'arsenal-scripts'), EX);
    if (loaded.files.length) console.log(`behaviour script files: ${loaded.files.join(', ')}`);
    H.assert(loaded.conflicts.length === 0, `behaviour script conflicts: ${loaded.conflicts.join(' | ')}`);
    const unknown = Object.keys(loaded.scripts).filter((id) => !info.implemented.includes(id) && !info.missing.includes(id));
    H.assert(unknown.length === 0, `behaviour scripts for ids not in the catalogue: ${unknown.join(', ')}`);
    const exIds = ids.filter((id) => loaded.scripts[id]);
    console.log(`behaviour scripts: ${exIds.length} of the selected ids (${Object.keys(loaded.scripts).length} scripts in total)`);
    for (const id of exIds) {
      const res = await t.eval(([id, code]) => {
        const W = window.__ars, g = W.g, G = W.G, out = [];
        const ok = (c, msg) => out.push((c ? 'ok: ' : 'FAIL: ') + msg);
        W.g.worldgen?.reset?.();
        g.spells.localCaster.setSpell('left', 'fireball');
        W.reset(6); W.secs(0.2);
        g.spells.localCaster.setSpell('right', id); W.secs(0.2);
        W.tel = { casts: 0, shots: 0, fizz: {}, dmg: 0, dmgTypes: {} };
        try { new Function('W', 'g', 'G', 'ok', code)(W, g, G, ok); } catch (e) { out.push('FAIL: threw ' + e.message); }
        g.spells.localCaster.setSpell('right', 'fireball'); W.secs(0.3);
        g.worldFX.clear(); g.events.emit('mode:start', { mode: g.modes.current }); W.secs(0.2);
        return out;
      }, [id, loaded.scripts[id]]);
      const fails = res.filter((r) => r.startsWith('FAIL'));
      console.log(`${fails.length ? 'FAIL' : 'ok  '} behaviour ${id.padEnd(24)} ${res.join('; ')}`);
      if (fails.length) results.push({ id: id + ' (behaviour)', avg: 0, bad: fails });
    }

    // ------------------------------------------------------------------------------------------ contact sheet
    if (SHOTS && shotsPending.length) {
      fs.mkdirSync(H.SHOTS, { recursive: true });
      const per = 7;
      for (let s = 0; s * per < shotsPending.length; s++) {
        const chunk = shotsPending.slice(s * per, (s + 1) * per);
        const url = await t.eval(async (chunk) => {
          const W = window.__ars, g = W.g, G = W.G;
          const TW = 400, TH = 225, cols = 6, rows = Math.ceil(chunk.length * 3 / cols);
          const cv = document.createElement('canvas'); cv.width = TW * cols; cv.height = TH * rows;
          const c2 = cv.getContext('2d'); c2.fillStyle = '#111'; c2.fillRect(0, 0, cv.width, cv.height);
          let k = 0;
          const tile = (label) => {
            W.render0.call(g);
            const x = (k % cols) * TW, y = Math.floor(k / cols) * TH;
            c2.drawImage(g.renderer.domElement, x, y, TW, TH);
            c2.fillStyle = 'rgba(0,0,0,0.6)'; c2.fillRect(x, y, TW, 22);
            c2.fillStyle = '#fff'; c2.font = '15px sans-serif'; c2.fillText(label, x + 6, y + 16);
            k++;
          };
          for (const id of chunk) {
            g.worldFX.clear(); g.fire.clear?.(); g.worldgen?.reset?.(); g.events.emit('mode:start', { mode: g.modes.current });
            W.reset(3); W.secs(0.2);
            g.spells.localCaster.setSpell('right', id);
            W.secs(0.3);
            const def = g.spells.get(id);
            G.mouse(0, true); W.secs(0.12);
            tile(`${id} ${def?.name || ''} (press)`);
            W.secs(0.4);
            tile(`${id} (hold)`);
            W.secs(0.4); G.mouse(0, false); W.secs(0.12);
            tile(`${id} (release)`);
            W.secs(0.5);
            g.spells.localCaster.setSpell('right', 'fireball');
          }
          return cv.toDataURL('image/png');
        }, chunk);
        const file = path.join(H.SHOTS, `arsenal-${s + 1}.png`);
        fs.writeFileSync(file, Buffer.from(url.split(',')[1], 'base64'));
        console.log(`shot ${file}`);
      }
    }
    const failed = results.filter((r) => r.bad.length);
    const finalErr = await t.errors();
    H.assert(finalErr.length === 0, `errors: ${finalErr.slice(0, 5).join(' | ')}`);
    H.assert(failed.length === 0, `${failed.length} def(s) failed: ${failed.map((r) => r.id).join(', ')}`);
  } finally {
    await t.close();
  }
});
