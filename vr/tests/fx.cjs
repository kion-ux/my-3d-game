// FX test: fires every particle preset and every VFX primitive in front of the camera, takes screenshots
// mid-effect, checks draw-call cost, caps, recycling, CPU cost, and procedural audio (every sound name).
// Run: timeout 300 nice -n 10 node tests/fx.cjs   (screenshots: tests/shots/fx-*.png)
const H = require('./lib/harness.cjs');

const GROUPS = [
  { name: 'fx-p1', presets: ['explosion', 'fireHit', 'iceHit', 'shockHit'], frames: 9 },
  { name: 'fx-p2', presets: ['dustPuff', 'dirtSpray', 'woodSplinters', 'stoneChips'], frames: 12 },
  { name: 'fx-p3', presets: ['glassShards', 'splash', 'smokePlume', 'magicSparkle'], frames: 22 },
  { name: 'fx-p4', presets: ['emberShower', 'leafBurst', 'bloodless', 'impactRing'], frames: 12 },
  { name: 'fx-p5', presets: ['swirl', 'pillar', 'sparkleTrail', 'shardBurst'], frames: 16 },
  { name: 'fx-p6', presets: ['healAura', 'smokeRing', 'muzzle', 'explosion'], frames: 14, opts: [null, null, null, { color: 0xb070ff, color2: 0x302040 }] },
  // close-up (typical VR combat distance) of the generic recolourable presets
  { name: 'fx-close', presets: ['fireHit', 'swirl', 'pillar', 'healAura'], frames: 18, dz: -4.5, xs: [-2.4, -0.8, 0.8, 2.4], opts: [null, { color: 0x60c8ff }, null, null] },
];

H.run('fx', async () => {
  const t = await H.start({ query: 'test&mode=sandbox' });
  try {
    // ---------------------------------------------------------------- setup: stand on the plaza, look north (-Z)
    const setup = await t.eval(() => {
      const G = window.__game, g = G.game;
      const x = 0, z = 14;
      G.teleport(x, g.terrain.heightAt(x, z) + 0.1, z, 0);
      G.look(0, -0.06);
      window.__fxAnchor = (dx, dz, up = 1.2) => {
        const p = new G.THREE.Vector3(x + dx, 0, z + dz);
        p.y = g.terrain.heightAt(p.x, p.z) + up;
        return p;
      };
      return { quality: g.qualityName, cap: g.particles.capacity, hasVfx: !!g.vfx?.stats, hasAudio: !!g.audio?.stats };
    });
    console.log('setup', JSON.stringify(setup));
    H.assert(setup.cap > 0 && setup.hasVfx && setup.hasAudio, 'fx systems loaded');
    await t.step(20);
    const clearAll = () => t.eval(() => { const g = window.__game.game; g.particles.clear(); g.vfx.clear(); });
    await clearAll(); await t.step(2);
    const base = await t.state();
    console.log('baseline draw calls', base.draw.calls);

    // ---------------------------------------------------------------- particle presets
    let maxCalls = 0;
    for (const grp of GROUPS) {
      await clearAll();
      await t.eval((grp) => {
        const g = window.__game.game, xs = grp.xs || [-4.5, -1.5, 1.5, 4.5];
        grp.presets.forEach((p, i) => {
          const pos = window.__fxAnchor(xs[i], grp.dz || -8, p === 'pillar' || p === 'healAura' || p === 'smokeRing' || p === 'impactRing' ? 0.05 : 1.2);
          const dir = p === 'muzzle' ? new window.__game.THREE.Vector3(1, 0.2, 0) : null;
          g.particles.burst(p, pos, 1, dir, grp.opts ? grp.opts[i] : null);
          if (p === 'sparkleTrail') for (let k = 1; k < 8; k++) g.particles.burst(p, pos.clone().add(new window.__game.THREE.Vector3(0, k * 0.15, 0)), 1);
        });
      }, grp);
      await t.step(grp.frames);
      const s = await t.state();
      maxCalls = Math.max(maxCalls, s.draw.calls);
      const st = await t.eval(() => window.__game.game.particles.stats());
      console.log(grp.name, grp.presets.join(','), 'particles', JSON.stringify(st), 'calls', s.draw.calls);
      await t.shot(grp.name);
    }
    // big meteor-scale explosion
    await clearAll();
    await t.eval(() => { const g = window.__game.game; const p = window.__fxAnchor(0, -14, 1); g.particles.burst('explosion', p, 2.25); g.vfx.flash(p, 0xffa040, 7, 0.3); g.vfx.ring(p, null, { radius: 12, life: 0.6 }); g.vfx.light(p, 0xff8833, 360, 0.5); });
    await t.step(6); await t.shot('fx-big-a');
    await t.step(70); await t.shot('fx-big-b');

    // ---------------------------------------------------------------- VFX primitives
    await clearAll();
    await t.eval(() => {
      const G = window.__game, g = G.game, V = G.THREE.Vector3, vfx = g.vfx;
      const a = window.__fxAnchor(-5, -6, 2.6), b = window.__fxAnchor(-2.5, -9, 0.1);
      vfx.beam(a, b, { color: 0xc9b8ff, width: 0.3, life: 2 });
      vfx.beam(window.__fxAnchor(5, -6, 1.6), window.__fxAnchor(1, -10, 1.0), { color: 0xff3b4e, width: 0.12, life: 2, jagged: false });
      vfx.ring(window.__fxAnchor(2.5, -7, 0.3), null, { color: 0xffd2a0, radius: 3, life: 2 });
      vfx.ring(window.__fxAnchor(-1, -7, 1.6), new V(0, 0, 1), { color: 0x8fe3ff, radius: 1.2, life: 2 });
      window.__rune = vfx.runeCircle(window.__fxAnchor(0, -9, 0.05), null, 2.2, 4, 0xff7a2a);
      window.__rune2 = vfx.runeCircle(window.__fxAnchor(4, -5, 1.7), new V(0, 0.3, 1).normalize(), 0.8, 4, 0x8a6bff);
      window.__tel = vfx.telegraph(window.__fxAnchor(-5, -11, 0), 3, 3, 0xff3020);
      vfx.flash(window.__fxAnchor(5.5, -9, 1.2), 0x9fe8ff, 1.2, 1.5);
      vfx.light(window.__fxAnchor(0, -8, 1.5), 0xff8833, 60, 2);
      vfx.floatText(window.__fxAnchor(-1.5, -5, 2.0), 128, '#ffd84a', 0.3);
      vfx.floatText(window.__fxAnchor(1.2, -5, 2.2), '弱点!', '#ff6a50', 0.3);
      vfx.floatText(window.__fxAnchor(3.4, -6, 2.4), 'パリィ', '#bfe8ff', 0.3);
      // trails: a projectile arc and a blade swing, pushed over the next frames
      window.__tr1 = vfx.trail({ color: 0xff7a2a, width: 0.25, life: 0.5 });
      window.__tr2 = vfx.trail({ color: 0xff3b4e, width: 0.5, life: 0.35, core: 0.9 });
      window.__trT = 0;
    });
    for (let f = 0; f < 24; f++) {
      await t.eval(() => {
        const g = window.__game.game, k = window.__trT++;
        const p1 = window.__fxAnchor(-6 + k * 0.45, -10 + k * 0.1, 1 + Math.sin(k * 0.13) * 2.5);
        window.__tr1.push(p1);
        const ang = -1.2 + k * 0.1, c = window.__fxAnchor(3, -6, 1.6);
        window.__tr2.push(c.clone().add(new window.__game.THREE.Vector3(Math.cos(ang) * 1.3, Math.sin(ang) * 1.3, 0)));
      });
      await t.step(1);
    }
    const vs = await t.eval(() => window.__game.game.vfx.stats());
    const vfxState = await t.state();
    maxCalls = Math.max(maxCalls, vfxState.draw.calls);
    console.log('vfx stats', JSON.stringify(vs), 'calls', vfxState.draw.calls);
    await t.shot('fx-vfx');
    H.assert(vs.beams === 2 && vs.trails === 2 && vs.runes === 2 && vs.telegraphs === 1 && vs.texts === 3, 'vfx primitives alive');

    // ---------------------------------------------------------------- everything at once: draw-call cost
    await t.eval(() => {
      const g = window.__game.game;
      for (const p of ['explosion', 'smokePlume', 'stoneChips', 'splash', 'magicSparkle']) g.particles.burst(p, window.__fxAnchor(0, -8, 1.2), 1);
    });
    await t.step(4);
    const all = await t.state();
    const fxCalls = all.draw.calls - base.draw.calls;
    console.log(`draw calls: baseline ${base.draw.calls}, with every FX batch active ${all.draw.calls} (+${fxCalls} mono, +${fxCalls * 2} in VR)`);
    // count only this subsystem's batches (fx-*): other systems (e.g. flesh/avatar LOD pieces) may add or swap
    // their own meshes between the two snapshots, which would otherwise be blamed on FX
    const fxOwn = await t.eval(() => { let n = 0; window.__game.game.scene.traverseVisible((o) => { if ((o.isMesh || o.isPoints || o.isLine) && /^fx-/.test(o.name || '') && o.count !== 0) n++; }); return n; });
    console.log(`fx-* batches drawn: ${fxOwn}`);
    H.assert(fxOwn <= 9, `FX adds at most 9 draw calls (got ${fxOwn} fx-* batches; total scene delta ${fxCalls})`);

    // ---------------------------------------------------------------- recycling: everything expires
    await t.eval(() => { window.__tr1.end(); window.__tr2.end(); });
    await t.step(72 * 7);
    const after = await t.eval(() => ({ p: window.__game.game.particles.stats(), v: window.__game.game.vfx.stats() }));
    console.log('after 7 s', JSON.stringify(after));
    H.assert(after.p.total === 0, 'all particles recycled');
    H.assert(after.v.beams === 0 && after.v.trails === 0 && after.v.ribbonSlots === 0 && after.v.rings === 0 && after.v.runes === 0 && after.v.telegraphs === 0 && after.v.texts === 0 && after.v.lights === 0, 'all vfx recycled');
    const idle = await t.state();
    // count only fx-* batches still drawn (other systems' meshes, e.g. debris or LOD swaps, may come and go meanwhile)
    const fxIdle = await t.eval(() => { let n = 0; window.__game.game.scene.traverseVisible((o) => { if ((o.isMesh || o.isPoints || o.isLine) && /^fx-/.test(o.name || '') && o.count !== 0) n++; }); return n; });
    H.assert(fxIdle === 0, `idle FX cost 0 draw calls (${fxIdle} fx-* batches drawn; scene ${idle.draw.calls} vs ${base.draw.calls})`);

    // ---------------------------------------------------------------- cap + CPU cost
    const cap = await t.eval(() => {
      const g = window.__game.game, P = g.particles, p = window.__fxAnchor(0, -8, 2);
      for (const ty of ['spark', 'smoke', 'chip']) P.emit(ty, p, 3000, { life: [20, 20] });
      const full = P.stats();
      P.clear();
      // ~1000 live particles with a realistic mix, long life, then time update()
      P.emit('spark', p, 260, { life: [30, 30], speed: [0.5, 2], gravity: 0 });
      P.emit('ember', p, 170, { life: [30, 30] });
      P.emit('fire', p, 70, { life: [30, 30] });
      P.emit('smoke', p, 220, { life: [30, 30] });
      P.emit('dust', p, 110, { life: [30, 30] });
      P.emit('chip', p, 120, { life: [30, 30] });
      P.emit('clod', p, 50, { life: [30, 30] });
      const live = P.stats().total;
      for (let i = 0; i < 30; i++) P.update(1 / 72);       // warm up JIT
      const N = 240, t0 = performance.now();
      for (let i = 0; i < N; i++) P.update(1 / 72);
      const ms = (performance.now() - t0) / N;
      P.clear();
      return { full, live, ms };
    });
    console.log(`cap: ${JSON.stringify(cap.full)}; particle update with ${cap.live} live: ${cap.ms.toFixed(3)} ms/frame`);
    H.assert(cap.full.total <= cap.full.capacity, 'particle count capped');
    H.assert(cap.live >= 900, 'perf scenario has ~1000 particles');

    // ---------------------------------------------------------------- rune pool: long-lived markers are stolen last
    const runeSteal = await t.eval(() => {
      const vfx = window.__game.game.vfx, p = window.__fxAnchor(0, -9, 0.05);
      const marker = vfx.runeCircle(p, null, 1.1, 600, 0x7fd0ff);
      const others = [];
      for (let i = 0; i < 9; i++) others.push(vfx.runeCircle(p, null, 0.5, 2, 0xff7a2a));
      const alive = marker.alive;
      marker.kill(); for (const o of others) o.kill();
      return alive;
    });
    H.assert(runeSteal, 'rune pool overflow keeps the long-lived marker');

    // ---------------------------------------------------------------- audio
    const au = await t.eval(async () => {
      const g = window.__game.game, A = g.audio;
      let unlockEvent = false;
      g.events.on('audio:unlock', () => { unlockEvent = true; });
      A.unlock();
      for (let i = 0; i < 50 && A.ctx?.state !== 'running'; i++) await new Promise((r) => setTimeout(r, 20));
      const names = Object.keys((await import('/src/fx/sounds.js')).SOUNDS);
      const pos = window.__fxAnchor(0, -4, 1.5);
      let ok = 0, playing = 0, maxVoices = 0;
      const errors = [];
      const loops = [];
      for (const n of names) {
        try {
          const isLoop = n.endsWith('_loop') || n.endsWith('_hum') || n === 'fireball_fly';
          const h = A.play(n, pos, { volume: 0.5, loop: isLoop });
          if (h && typeof h.stop === 'function') ok++;
          if (h.playing) playing++;
          if (h.playing && isLoop) loops.push(h);
          h.setPosition?.(pos); h.setVolume?.(0.4); h.setPitch?.(1.05);
          maxVoices = Math.max(maxVoices, A.voices.length);
        } catch (e) { errors.push(`${n}: ${e.message}`); }
        await new Promise((r) => setTimeout(r, 5));
      }
      // let the audio clock pass every per-name cooldown (headless audio clocks can lag wall time)
      const tPlay = A.ctx ? A.ctx.currentTime : 0;
      for (let i = 0; i < 40 && A.ctx && A.ctx.currentTime - tPlay < 0.4; i++) await new Promise((r) => setTimeout(r, 50));
      const filtered = A.play('teleport', null, { pitch: 1.4, filter: { type: 'bandpass', freq: 1800, q: 2 } });
      const filteredPlaying = filtered.playing;   // read now: the one-shot is over by the time we return
      for (const h of loops) h.stop(0.1);
      // a loop-designed sound played without {loop:true} is a one-shot (a discarded handle must not drone forever)
      for (let i = 0; i < 20 && A.ctx && A.ctx.currentTime - tPlay < 0.8; i++) await new Promise((r) => setTimeout(r, 50));
      const implicit = A.play('gravity_hum', pos, { volume: 0.1 });
      const implicitLoop = implicit.playing ? implicit._v.loop : null;
      implicit.stop(0.02);
      // voice stealing: a full voice table steals one-shots before a long-running loop
      const keep = A.play('fire_loop', pos, { loop: true, volume: 0.05 });
      const fill = names.filter((n) => !(n.endsWith('_loop') || n.endsWith('_hum') || n === 'fireball_fly'));
      for (const n of fill) { if (A.voices.length >= 24) break; A.play(n, pos, { volume: 0.02, pitch: 0.15 }); }
      const wasFull = A.voices.length >= 24;
      for (const n of fill.slice(-6)) A.play(n, pos, { volume: 0.02, pitch: 0.15, priority: 9 });
      const loopSurvived = keep.playing;
      keep.stop(0.02);
      for (const v of A.voices.slice()) A._stopVoice(v, 0.01);
      const unk = A.play('no_such_sound', null);
      A.duck(0.6, 0.3);
      // offline renders
      const rms = {};
      for (const n of ['explosion_big', 'lightning', 'fireball_cast', 'ui_click', 'fire_loop', 'gun_shot', 'heal']) {
        const buf = await A.renderOffline(n);
        const d = buf.getChannelData(0); let s = 0; for (let i = 0; i < d.length; i++) s += d[i] * d[i];
        rms[n] = Math.sqrt(s / d.length);
      }
      // wait for the background renderer to finish, report its total cost
      for (let i = 0; i < 200 && A.stats().rendered < A.stats().total; i++) await new Promise((r) => setTimeout(r, 20));
      return { state: A.ctx?.state, unlockEvent, musicBus: !!A.musicBus, names: names.length, ok, playing, maxVoices, errors, unkNoop: unk.playing === false, implicitLoop, wasFull, loopSurvived, filtered: filteredPlaying, rms, stats: A.stats() };
    });
    console.log('audio', JSON.stringify(au));
    H.assert(au.errors.length === 0, 'no audio exceptions');
    H.assert(au.ok === au.names, 'every sound name returns a handle');
    H.assert(au.maxVoices <= 24, 'voice limit respected');
    H.assert(au.unkNoop, 'unknown name -> no-op handle');
    H.assert(Object.values(au.rms).every((r) => r > 0.01), 'offline renders are non-silent');
    if (au.state === 'running') {
      H.assert(au.unlockEvent && au.musicBus, 'audio:unlock emitted, musicBus present');
      H.assert(au.playing >= au.names - 6, `sounds actually started (${au.playing}/${au.names})`);
      H.assert(au.filtered, 'filtered/pitched play starts a voice');
      H.assert(au.implicitLoop === false || au.implicitLoop === null, 'loop-designed sound without {loop:true} plays as a one-shot');
      if (au.implicitLoop === null) console.log('SKIP implicit-loop check: voice did not start');
      if (au.wasFull) H.assert(au.loopSurvived, 'voice stealing spares a running loop while one-shots are stealable');
      else console.log('SKIP loop-steal check: could not fill the voice table');
    } else console.log('SKIP live-playback checks: AudioContext state', au.state);

    // ---------------------------------------------------------------- errors
    await t.step(10);
    const errs = await t.errors();
    if (errs.length) console.log('errors:', errs);
    H.assert(errs.length === 0, 'no runtime errors');
    const pageErrs = t.logs.filter((l) => l.startsWith('[pageerror]') || (l.startsWith('[error]') && !l.includes('favicon')));
    if (pageErrs.length) console.log('page errors:', pageErrs.slice(0, 10));
    H.assert(pageErrs.length === 0, 'no page errors');
    const warns = t.logs.filter((l) => l.startsWith('[warning]') && /particles|audio|vfx/i.test(l));
    console.log('fx warnings:', warns);
    console.log('max draw calls during test', maxCalls);
  } finally { await t.close(); }
});
