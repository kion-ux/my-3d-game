// Music test: renders every scene through an OfflineAudioContext copy of the engine (deterministic), checks
// non-silence / no clipping / no DC / intensity changes the sound, prints a per-scene / per-layer RMS table, renders
// every stinger, then drives the real game music on the shared AudioContext (scene switches, stingers, unknown names,
// slow motion, voice counts, CPU per update) and checks a locked / missing context never throws.
// Run: timeout 300 nice -n 10 node tests/music.cjs
const H = require('./lib/harness.cjs');

const SR = 22050;
const db = (x) => (x > 0 ? (20 * Math.log10(x)).toFixed(1) : '-inf').padStart(6);

H.run('music', async () => {
  const t = await H.start({ query: 'test' });
  try {
    // ------------------------------------------------------------- offline renderer (in page)
    await t.eval(() => {
      window.__mr = async (o) => {
        const { MusicEngine } = await import('/src/fx/musicEngine.js');
        const sr = o.sr, dur = o.dur;
        const ctx = new OfflineAudioContext(2, Math.floor(sr * dur), sr);
        const eng = new MusicEngine(ctx, ctx.destination, { offline: true, solo: o.solo || null, seed: 7 });
        if (o.mood) eng.mood = o.mood;
        eng.setIntensity(o.intensity || 0, true);
        eng.setScene(o.scene, { fade: 0.05, phase: o.phase || 1 }, 0);
        if (o.switchTo) {} // handled below
        let stung = false, switched = false;
        for (let tt = 0; tt < dur; tt += 0.05) {
          if (o.stinger && !stung && tt >= o.stingAt) { eng.stinger(o.stinger, tt); stung = true; }
          if (o.switchTo && !switched && tt >= o.switchAt) { eng.setScene(o.switchTo, { fade: 1.5 }, tt); switched = true; }
          if (o.slowAt != null) eng.setSlow(tt >= o.slowAt && tt < o.slowAt + 1.5 ? 0.25 : 1, tt);
          eng.tick(tt);
        }
        const buf = await ctx.startRendering();
        const L = buf.getChannelData(0), R = buf.getChannelData(1);
        const from = Math.floor((o.skip ?? 0.5) * sr);
        let peak = 0, s2 = 0, d2 = 0, sum = 0, n = 0, prev = 0, lo2 = 0, lp = 0;
        for (let i = from; i < L.length; i++) {
          const m = (L[i] + R[i]) * 0.5;
          peak = Math.max(peak, Math.abs(L[i]), Math.abs(R[i]));
          s2 += m * m; sum += m; n++;
          const d = m - prev; d2 += d * d; prev = m;
          lp += (m - lp) * 0.035; lo2 += lp * lp;                 // ~120 Hz one-pole low band
        }
        // per-second RMS profile (for the eyes)
        const prof = [];
        for (let s = 0; s + sr <= L.length; s += sr) { let e = 0; for (let i = s; i < s + sr; i++) e += L[i] * L[i]; prof.push(Math.sqrt(e / sr)); }
        const st = eng.stats(dur);
        return { peak, rms: Math.sqrt(s2 / n), dc: sum / n, bright: Math.sqrt(d2 / (s2 || 1)), low: Math.sqrt(lo2 / (s2 || 1)),
          prof, peakVoices: st.peakVoices, notes: st.notes, skipped: st.skipped, layers: (eng.main ? eng.main.def.layers.map((l) => l.name) : []) };
      };
    });
    const render = (o) => t.eval((o) => window.__mr(o), Object.assign({ sr: SR, dur: 10 }, o));

    // ------------------------------------------------------------- scene renders
    const CASES = [
      { scene: 'title', intensity: 0, dur: 16 },
      { scene: 'explore', intensity: 0, mood: 'day', dur: 14 },
      { scene: 'explore', intensity: 0, mood: 'night', dur: 14 },
      { scene: 'combat', intensity: 0 }, { scene: 'combat', intensity: 0.5 }, { scene: 'combat', intensity: 1 },
      { scene: 'boss', intensity: 0 }, { scene: 'boss', intensity: 1 }, { scene: 'boss', intensity: 1, phase: 2 },
      { scene: 'duel', intensity: 0 }, { scene: 'duel', intensity: 1 },
      { scene: 'tutorial', intensity: 0 },
    ];
    const res = {}; const deferred = [];
    console.log('scene              I   ph  peak(dB) rms(dB)  bright  low   voices notes skip   dc');
    for (const c of CASES) {
      const r = await render(c);
      const key = `${c.scene}${c.mood ? '/' + c.mood : ''}@${c.intensity}${c.phase ? 'p' + c.phase : ''}`;
      res[key] = r;
      console.log(`${key.padEnd(18)} ${String(c.intensity).padEnd(4)}${String(c.phase || 1).padEnd(3)} ${db(r.peak)}  ${db(r.rms)}  ${r.bright.toFixed(3)}  ${r.low.toFixed(2)}  ${String(r.peakVoices).padStart(4)} ${String(r.notes).padStart(5)} ${String(r.skipped).padStart(4)}  ${r.dc.toExponential(1)}`);
      console.log('   rms/s:', r.prof.map((x) => (20 * Math.log10(x + 1e-9)).toFixed(0)).join(' '));
      H.assert(r.rms > 0.004, `${key} audible (rms ${r.rms})`);
      H.assert(r.peak < 1.0, `${key} no clipping (peak ${r.peak})`);
      H.assert(Math.abs(r.dc) < 0.01, `${key} no DC (${r.dc})`);
      H.assert(r.peakVoices <= 28, `${key} voice budget (${r.peakVoices})`);
    }
    // intensity must change the sound (level and/or spectrum)
    for (const [a, b] of [['combat@0', 'combat@1'], ['duel@0', 'duel@1'], ['boss@0', 'boss@1']]) {
      const A = res[a], B = res[b];
      const dRms = Math.abs(20 * Math.log10(B.rms / A.rms)), dBright = Math.abs(B.bright - A.bright) / A.bright;
      console.log(`intensity ${a} → ${b}: ΔRMS ${dRms.toFixed(1)} dB, Δbrightness ${(dBright * 100).toFixed(0)} %`);
      if (!(dRms > 2 || dBright > 0.15)) deferred.push(`${a} vs ${b} differ too little`);
    }

    // ------------------------------------------------------------- per-layer RMS table (solo renders, full intensity)
    console.log('\nper-layer RMS (dBFS, solo, intensity 1)');
    const LAYER_CASES = [
      { scene: 'title', dur: 16 }, { scene: 'explore', dur: 14, mood: 'day' }, { scene: 'combat' },
      { scene: 'boss', phase: 2 }, { scene: 'duel' }, { scene: 'tutorial' },
    ];
    for (const c of LAYER_CASES) {
      const key = `${c.scene}@1${c.phase ? 'p' + c.phase : ''}`;
      const full = res[key] || (c.scene === 'title' ? res['title@0'] : c.scene === 'explore' ? res['explore/day@0'] : c.scene === 'tutorial' ? res['tutorial@0'] : null);
      const layers = full ? full.layers : (await render({ ...c, intensity: 1, dur: 2 })).layers;
      const row = [];
      for (const name of layers) {
        const r = await render({ ...c, intensity: 1, solo: name });
        row.push(`${name} ${db(r.rms).trim()}`);
      }
      console.log(`  ${c.scene.padEnd(9)} | ${row.join(' | ')}`);
    }

    // ------------------------------------------------------------- stingers + transitions + slow motion
    console.log('\nstingers (over combat @0.3)');
    for (const name of ['wave', 'kill', 'victory', 'defeat', 'unlock', 'rankup', 'slowmo']) {
      const r = await render({ scene: 'combat', intensity: 0.3, dur: 5, stinger: name, stingAt: 0.6, skip: 0.6 });
      const base = await render({ scene: 'combat', intensity: 0.3, dur: 5, skip: 0.6 });
      console.log(`  ${name.padEnd(8)} peak ${db(r.peak)} dB  rms ${db(r.rms)} dB (scene alone ${db(base.rms)} dB)`);
      H.assert(r.peak < 1.0, `stinger ${name} no clipping`);
      H.assert(Math.abs(r.rms - base.rms) > 1e-4, `stinger ${name} audible`);
    }
    const tr = await render({ scene: 'title', switchTo: 'combat', switchAt: 2, intensity: 0.6, dur: 12 });
    console.log('  title → combat crossfade rms/s:', tr.prof.map((x) => (20 * Math.log10(x + 1e-9)).toFixed(0)).join(' '));
    H.assert(tr.peak < 1.0 && tr.rms > 0.004, 'scene transition renders');
    const sm = await render({ scene: 'combat', intensity: 1, dur: 6, slowAt: 2 });
    console.log(`  slow-mo combat: brightness ${sm.bright.toFixed(3)} vs ${res['combat@1'].bright.toFixed(3)} normal`);
    H.assert(sm.bright < res['combat@1'].bright, 'slow motion darkens the music');

    // ------------------------------------------------------------- live game music on the shared context
    const live = await t.eval(async () => {
      const g = window.__game.game;
      g.audio.unlock();
      for (let i = 0; i < 40 && !(g.audio.ctx && g.audio.ctx.state === 'running'); i++) await new Promise((r) => setTimeout(r, 50));
      return { state: g.audio.ctx?.state, unlocked: g.audio.unlocked };
    });
    console.log('\nlive context', JSON.stringify(live));
    if (live.state === 'running') {
      const wait = (ms) => t.page.waitForTimeout(ms);
      const drive = async (ms) => { const n = Math.ceil(ms / 100); for (let i = 0; i < n; i++) { await t.step(3); await wait(100); } };
      await drive(600);
      let s = await t.eval(() => window.__game.game.music.stats());
      console.log('after unlock', JSON.stringify(s));
      H.assert(s.scene === 'title' || s.scene === 'explore', `a scene plays after unlock (${s.scene})`);
      // every scene name / phase / alias / unknown name, intensity sweep, every stinger
      const seq = [['combat', 1], ['boss', 0.7], ['boss', 0.9, 2], ['duel', 1], ['tutorial', 0], ['explore', 0.1], ['online', 0.5], ['nope', 0.5], ['title', 0], ['silence', 0], ['combat', 1]];
      let peakVoices = 0;
      for (const [name, I, phase] of seq) {
        await t.eval(([name, I, phase]) => {
          const m = window.__game.game.music;
          m.setScene(name, { fade: 1, phase }); m.setIntensity(I);
          m.stinger('kill'); m.stinger('definitely-unknown'); m.setIntensity(NaN); m.setScene(undefined);
        }, [name, I, phase || 0]);
        await drive(1300);
        s = await t.eval(() => window.__game.game.music.stats());
        peakVoices = Math.max(peakVoices, s.peakVoices);
        console.log(`  ${String(name).padEnd(9)} → scene ${s.scene.padEnd(8)} I ${s.intensity} phase ${s.phase} voices ${s.voices} tracks ${s.tracks}`);
      }
      for (const st of ['wave', 'victory', 'defeat', 'unlock', 'rankup', 'slowmo']) { await t.eval((st) => window.__game.game.music.stinger(st), st); await drive(250); }
      await t.eval(() => window.__game.game.slowMo(1.0, 0.25));
      await drive(1500);
      // CPU: time spent in music.update over many frames at full combat
      const cpu = await t.eval(async () => {
        const m = window.__game.game.music; let tot = 0, n = 0, max = 0;
        for (let k = 0; k < 30; k++) {
          for (let i = 0; i < 3; i++) { const a = performance.now(); m.update(1 / 72); const d = performance.now() - a; tot += d; n++; if (d > max) max = d; }
          await new Promise((r) => setTimeout(r, 60));
        }
        return { avg: tot / n, max, stats: m.stats() };
      });
      console.log(`  CPU music.update avg ${cpu.avg.toFixed(3)} ms, max ${cpu.max.toFixed(2)} ms; ${JSON.stringify(cpu.stats)}`);
      H.assert(cpu.stats.peakVoices <= 28, `live voice budget (${cpu.stats.peakVoices})`);
      H.assert(cpu.stats.tracks <= 3, 'old tracks are disposed');
    } else console.log('SKIP live checks: AudioContext not running in this browser');

    // ------------------------------------------------------------- locked / missing context never throws
    const locked = await t.eval(async () => {
      const { Music } = await import('/src/fx/Music.js');
      const out = [];
      const ctx = new AudioContext();
      try { await ctx.suspend(); } catch (e) { /* ignore */ }
      const bus = ctx.createGain();
      const games = [
        { events: null, audio: { ctx, musicBus: bus }, settings: {}, time: { slow: 0.3 } },
        { events: null, audio: null },
        { events: { on() {} }, audio: { __null: true } },
        { audio: { ctx: null, musicBus: null }, settings: { musicVolume: 'x' } },
      ];
      for (const g of games) {
        try {
          const m = new Music(g); m.init();
          m.setScene('combat', { fade: 2 }); m.setIntensity(3); m.stinger('victory'); m.stinger('x');
          m.update(0.016); m.setScene('boss', { phase: 2 }); m.update(0.016); m.setScene('zzz'); m.stats();
          out.push(m.engine ? 'engine' : 'silent');
        } catch (e) { out.push('THREW ' + e.message); }
      }
      try { await ctx.close(); } catch (e) { /* ignore */ }
      return out;
    });
    console.log('locked/missing contexts:', locked.join(', '));
    H.assert(locked.every((x) => x === 'silent'), 'locked or missing context stays silent and never throws');

    H.assert(deferred.length === 0, deferred.join('; '));
    const errors = await t.errors();
    H.assert(errors.length === 0, `no game errors: ${errors.join(' | ')}`);
    const pageErr = t.logs.filter((l) => l.startsWith('[pageerror]'));
    H.assert(pageErr.length === 0, `no page errors: ${pageErr.join(' | ')}`);
  } finally { await t.close(); }
});
