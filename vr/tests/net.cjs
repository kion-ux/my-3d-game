// Net test: TWO pages in ONE browser context over the BroadcastChannel loopback (?test&net=loop).
// A hosts, B joins with the code; both see each other; B's head motion shows up (interpolated) on A; the host starts
// the online match (B follows via OnlineMode fromNet); A casts a fireball at B → B takes damage once (no double
// count), A traces a 断弧 stroke across B (B sees the preview, the release hurts B once, hostile trace payloads are
// rejected), kill credited on the host scoreboard on both peers; hostile garbage does not break anything; leave() cleans up.
// Protocol 3 (interest management, WP5): snapshot extras; B far away → both self-throttle (open 300 m: 1 Hz, classic
// map corner: 5 Hz), far casts are not replayed, upload drops; back together → 20 Hz at once; a THIRD page C (far):
// mod-list / world-profile refusals, the host gates B's relayed snapshots and its own per receiver, a host-sent enemy
// hit ('d' en 1) is applied once without the replay hold, a guest cannot claim one.
// Run: timeout 1200 nice -n 10 node tests/net.cjs        (WORLD=open runs the same on the open-world profile)
const path = require('node:path');
const fs = require('node:fs');
const { chromium } = require('playwright');
const H = require('./lib/harness.cjs');

const ARGS = ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl', '--autoplay-policy=no-user-gesture-required'];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const OPEN = process.env.WORLD === 'open';      // world profile of every page (the harness forwards WORLD the same way)

H.run('net', async () => {
  const { createServer } = await import('vite');
  const server = await createServer({ root: H.ROOT, logLevel: 'error', server: { port: 0, host: '127.0.0.1', hmr: false } });
  await server.listen();
  const url = server.resolvedUrls.local[0];
  const browser = await chromium.launch({ args: ARGS });
  try {
    const ctx = await browser.newContext({ viewport: { width: 960, height: 540 } });
    const open = async (name) => {
      const page = await ctx.newPage();
      page.on('pageerror', (e) => console.log(`[${name} pageerror]`, e.message));
      page.on('console', (m) => { if (m.type() === 'error') console.log(`[${name} console]`, m.text().slice(0, 300)); });
      await page.goto(`${url}?test&net=loop${OPEN ? '&world=open' : process.env.WORLD ? `&world=${process.env.WORLD}` : ''}`);
      await page.waitForFunction(() => window.__game || window.__bootError, null, { timeout: 120000 });
      const be = await page.evaluate(() => window.__bootError || null);
      if (be) throw new Error(`${name} boot error ${be}`);
      await page.evaluate(() => window.__game.step(2));
      return page;
    };
    const A = await open('A');
    const B = await open('B');
    /** Step both pages alternately (messages are delivered between evaluates). */
    const stepBoth = async (frames, chunk = 6) => {
      for (let i = 0; i < frames; i += chunk) {
        await A.evaluate((n) => window.__game.step(n), chunk);
        await B.evaluate((n) => window.__game.step(n), chunk);
        await sleep(5);
      }
    };
    const netA = (fn, arg) => A.evaluate(fn, arg);
    const netB = (fn, arg) => B.evaluate(fn, arg);

    // ---------------------------------------------------------------- host + join
    const code = await netA(() => window.__game.game.net.host());
    console.log('room code', code);
    H.assert(/^[A-Z2-9]{6}$/.test(code), 'host returns a 6-char code');
    H.assert(await netA(() => window.__game.game.net.state) === 'hosting', 'A hosting');
    const joined = await netB((c) => window.__game.game.net.join(c).then(() => 'ok', (e) => `ERR ${e.message}`), code);
    H.assert(joined === 'ok', `B joined (${joined})`);
    const summary = (page) => page.evaluate(() => { const n = window.__game.game.net; return { state: n.state, id: n.id, isHost: n.isHost, players: n.players.map((p) => [p.id, p.name, p.isHost, !!p.isLocal]), remotes: n.remotes.map((r) => r.id) }; });
    let sa = await summary(A), sb = await summary(B);
    console.log('A', JSON.stringify(sa)); console.log('B', JSON.stringify(sb));
    H.assert(sb.state === 'connected' && !sb.isHost, 'B connected');
    H.assert(sa.players.length === 2 && sb.players.length === 2, 'both list two players');
    H.assert(sa.remotes[0] === sb.id && sb.remotes[0] === sa.id, 'remotes point at each other');
    H.assert(sb.players[0][2] === true && sb.players[0][0] === sa.id, 'host listed first on B');

    // a wrong code fails with a Japanese error (on a third connection attempt from B would disturb; use a fresh page-less check)
    // ---------------------------------------------------------------- snapshots: B moves, A sees it
    await netA(() => { const g = window.__game.game; const p = g.modes.points().arena; window.__game.teleport(p.x, g.terrain.heightAt(p.x, p.z + 3), p.z + 3, 0); });
    await netB(() => { const g = window.__game.game; const p = g.modes.points().arena; window.__game.teleport(p.x + 0.5, g.terrain.heightAt(p.x + 0.5, p.z - 4), p.z - 4, Math.PI); });
    await stepBoth(48);
    await sleep(150);
    await stepBoth(12);
    const motion = async () => {
      const bh = await netB(() => window.__game.game.rig.head.toArray());
      const ah = await netA(() => { const r = window.__game.game.net.remotes[0]; return { head: r.head.toArray(), pos: r.position.toArray(), alive: r.alive, hasData: r.hasData }; });
      return { bh, ah, d: Math.hypot(bh[0] - ah.head[0], bh[1] - ah.head[1], bh[2] - ah.head[2]) };
    };
    let m1 = await motion();
    console.log('B head', m1.bh.map((x) => x.toFixed(2)).join(','), 'on A', m1.ah.head.map((x) => x.toFixed(2)).join(','), 'dist', m1.d.toFixed(3));
    H.assert(m1.ah.hasData && m1.ah.alive, 'A has B snapshots');
    H.assert(m1.d < 0.25, 'B head replicated on A');
    // move B's head sideways 1.5 m and check A follows
    await netB(() => { const g = window.__game.game; const p = g.player.position; window.__game.teleport(p.x + 1.5, p.y, p.z, Math.PI); });
    await stepBoth(30);
    await sleep(150);
    await stepBoth(12);
    const m2 = await motion();
    console.log('after move: dist', m2.d.toFixed(3), 'moved on A', (m2.ah.head[0] - m1.ah.head[0]).toFixed(2));
    H.assert(m2.d < 0.25 && Math.abs(m2.ah.head[0] - m1.ah.head[0] - 1.5) < 0.3, 'B head motion appears on A');

    // ================================================================ protocol 3: extras + interest management (WP5)
    {
      /**
       * Step pages alternately; hold = Map(page → [x, y, z]): that page's player is kept floating there (no ground far
       * out). Only the last frame of each chunk is rendered (step(n, dt, false)): the rates below are counted in game
       * time, and the long stretches would otherwise cost minutes of SwiftShader time.
       */
      const stepPages = async (pages, frames, hold = null, chunk = 6) => {
        for (let i = 0; i < frames; i += chunk) {
          for (const pg of pages) {
            await pg.evaluate(([n, h]) => {
              const G = window.__game, p = G.game.player;
              if (h) { G.move(h[0], h[1], h[2]); p.vy = 0; p.velocity.y = 0; p.extVel.set(0, 0, 0); }
              G.step(n, 1 / 72, false);
            }, [chunk, hold ? hold.get(pg) || null : null]);
          }
          await sleep(5);
        }
      };
      const netStat = (page) => page.evaluate(() => {
        const n = window.__game.game.net, s = n.stats(), recv = {};
        for (const r of n.remotes) recv[r.id] = r.recvN;
        return { recv, bytesOut: s.bytesOut, tier: s.tier, gated: s.gated, selfGated: s.selfGated, skippedCasts: s.skippedCasts, relayed: s.relayed, enemyDmg: s.enemyDmg, t: window.__game.game.net._clock };
      });
      /** Per-second rates between two netStat samples of the same page. */
      const rate = (a, b, id) => (b.recv[id] - a.recv[id]) / (b.t - a.t);
      const idA = sa.id, idB = sb.id;
      const world = await netA(() => ({ profile: window.__game.game.worldProfile, half: window.__game.game.net.hostWorld }));
      const wpB = await netB(() => window.__game.game.net.hostWorld);
      console.log('world profile', world.profile, 'welcome wp on B', JSON.stringify(wpB));
      H.assert(world.profile === (OPEN ? 'open' : 'classic') && wpB && wpB.id === world.profile && wpB.ext === (OPEN ? 1024 : 128), 'welcome carries the host world profile');
      H.assert(Array.isArray(await netB(() => window.__game.game.net.hostPos)), 'welcome carries the host position');

      // ---------------------------------------------------------------- snapshot extras ('s'.x): B sets, A reads; cleared again
      await netB(() => { const n = window.__game.game.net; n.setExtra('mf', 'spirit_wolf'); n.setExtra('sc', 1.5); n.setExtra('cx', [1, 0, 2]); n.setExtra('BAD', 1); });
      await stepBoth(18); await sleep(60); await stepBoth(6);
      const ex1 = await netA(() => window.__game.game.net.remotes[0].extras);
      console.log('extras of B on A', JSON.stringify(ex1));
      H.assert(JSON.stringify(ex1) === JSON.stringify({ mf: 'spirit_wolf', sc: 1.5, cx: [1, 0, 2] }), 'snapshot extras arrive validated (bad key dropped)');
      await netB(() => { const n = window.__game.game.net; for (const k of ['mf', 'sc', 'cx', 'BAD']) n.setExtra(k, null); });
      await stepBoth(18); await sleep(60); await stepBoth(6);
      H.assert(await netA(() => window.__game.game.net.remotes[0].extras) === null, 'extras gone when cleared');

      // ---------------------------------------------------------------- together: 20 Hz both ways (baseline for the upload ratios)
      let a0 = await netStat(A), b0 = await netStat(B);
      await stepPages([A, B], 360);
      await sleep(80);
      let a1 = await netStat(A), b1 = await netStat(B);
      const near = { aHz: rate(a0, a1, idB), bHz: rate(b0, b1, idA), aOut: (a1.bytesOut - a0.bytesOut) / (a1.t - a0.t), bOut: (b1.bytesOut - b0.bytesOut) / (b1.t - b0.t) };
      console.log('together: A receives B at', near.aHz.toFixed(2), 'Hz, B receives A at', near.bHz.toFixed(2), 'Hz; upload A', near.aOut.toFixed(0), 'B', near.bOut.toFixed(0), 'chars/s; tiers', a1.tier, b1.tier);
      H.assert(Math.abs(near.aHz - 20) < 2 && Math.abs(near.bHz - 20) < 2, 'together: snapshots at 20 Hz both ways');
      H.assert(a1.tier === 0 && b1.tier === 0 && a1.selfGated === a0.selfGated && b1.selfGated === b0.selfGated, 'together: nobody throttles');

      // ---------------------------------------------------------------- far apart: both self-throttle, far casts are not replayed
      // open profile: B 300 m away → 1 Hz tier; classic: positions are clamped to the 128 m map (+ 32 m), so B goes to the
      // farthest map corner (> 90 m, < 250 m) → 5 Hz tier
      const FAR = OPEN ? { hz: 1, tol: 0.3, tier: 2, up: 0.25, upGuest: 0.10 } : { hz: 5, tol: 1, tier: 1, up: 0.45, upGuest: 0.40 };
      const home = await netB(() => { const p = window.__game.game.player.position; return [p.x, p.y, p.z]; });
      const posA = await netA(() => window.__game.game.player.position.toArray());
      const farB = OPEN ? [posA[0] + 300, 60, posA[2]] : [posA[0] > 0 ? -95 : 95, 40, posA[2] > 0 ? -95 : 95];
      await netB((f) => window.__game.teleport(f[0], f[1], f[2], 0), farB);
      const holdB = new Map([[B, farB]]);
      await stepPages([A, B], 72, holdB);                       // the tiers settle (forced snapshot + 2 Hz re-evaluation)
      a0 = await netStat(A); b0 = await netStat(B);
      const hpA0 = await netA(() => window.__game.game.player.hp);
      // B throws a fireball where it stands: the host must not pay physics for it
      await netB(() => { const g = window.__game.game, T = window.__game.THREE, c = g.spells.localCaster; c.setSpell('right', 'fireball'); const o = g.rig.head.clone(); c.ctx.right.cast(o, new T.Vector3(0, 0, -1), 1, { speed: 24 }); });
      await stepPages([A, B], 360, holdB);
      await sleep(80);
      a1 = await netStat(A); b1 = await netStat(B);
      const far = { aHz: rate(a0, a1, idB), bHz: rate(b0, b1, idA), aOut: (a1.bytesOut - a0.bytesOut) / (a1.t - a0.t), bOut: (b1.bytesOut - b0.bytesOut) / (b1.t - b0.t) };
      const sepA = await netA(() => { const g = window.__game.game, r = g.net.remotes[0]; return { d: r.netPos.distanceTo(g.player.position), interval: r.interval, delay: r.delay }; });
      console.log(`far (${sepA.d.toFixed(0)} m): A receives B at`, far.aHz.toFixed(2), 'Hz, B receives A at', far.bHz.toFixed(2), 'Hz; upload A', far.aOut.toFixed(0), `(${(100 * far.aOut / near.aOut).toFixed(1)} %) B`, far.bOut.toFixed(0), `(${(100 * far.bOut / near.bOut).toFixed(1)} %)`,
        'tiers', a1.tier, b1.tier, 'selfGated', a1.selfGated - a0.selfGated, b1.selfGated - b0.selfGated, 'A skippedCasts', a1.skippedCasts - a0.skippedCasts, 'B on A: interval', sepA.interval.toFixed(0), 'ms, delay', sepA.delay.toFixed(0), 'ms');
      H.assert(a1.tier === FAR.tier && b1.tier === FAR.tier, `far: both peers chose the ${FAR.hz} Hz tier`);
      H.assert(Math.abs(far.aHz - FAR.hz) <= FAR.tol, `far: A receives B's snapshots at ${FAR.hz} +- ${FAR.tol} Hz (B's self-throttle; ${far.aHz.toFixed(2)})`);
      H.assert(Math.abs(far.bHz - FAR.hz) <= FAR.tol, `far: B receives A's snapshots at ${FAR.hz} +- ${FAR.tol} Hz (A's self-throttle; ${far.bHz.toFixed(2)})`);
      H.assert(far.aOut <= FAR.up * near.aOut, `far: host upload <= ${FAR.up * 100} % of together (${(100 * far.aOut / near.aOut).toFixed(1)} %)`);
      H.assert(far.bOut <= FAR.upGuest * near.bOut, `far: guest upload <= ${FAR.upGuest * 100} % of together (${(100 * far.bOut / near.bOut).toFixed(1)} %)`);
      if (OPEN) {
        H.assert(a1.skippedCasts - a0.skippedCasts === 1, `far: B's fireball is not replayed on A (skippedCasts +${a1.skippedCasts - a0.skippedCasts})`);
        H.assert(await netA(() => window.__game.game.player.hp) === hpA0, 'far: the far cast did nothing to A');
      } else {
        // the classic map is loaded as a whole on every peer: every cast is still replayed, however far (same village everywhere)
        H.assert(a1.skippedCasts === a0.skippedCasts, `far (classic): B's fireball is replayed on A as before (skippedCasts +${a1.skippedCasts - a0.skippedCasts})`);
      }
      // a far remote at 1 Hz is still interpolated, not teleported, when it moves at flight speed
      const tp = await netA(() => { const r = window.__game.game.net.remotes[0]; return { tp: r.buf[r.head_i].tp, pos: r.position.toArray() }; });
      H.assert(tp.tp === false && Math.hypot(tp.pos[0] - farB[0], tp.pos[2] - farB[2]) < 3, 'far: B is shown where it is (no teleport flag between slow snapshots)');

      // ---------------------------------------------------------------- back together: 20 Hz both ways within 1 s
      await netB((h) => window.__game.teleport(h[0], h[1], h[2], Math.PI), home);
      await stepPages([A, B], 72);                              // 1 s
      a0 = await netStat(A); b0 = await netStat(B);
      await stepPages([A, B], 144);
      await sleep(80);
      a1 = await netStat(A); b1 = await netStat(B);
      console.log('back together: A receives B at', rate(a0, a1, idB).toFixed(2), 'Hz, B receives A at', rate(b0, b1, idA).toFixed(2), 'Hz; tiers', a1.tier, b1.tier);
      H.assert(a0.tier === 0 && b0.tier === 0, 'back together: both peers are on the 20 Hz tier within 1 s');
      H.assert(Math.abs(rate(a0, a1, idB) - 20) < 2.5 && Math.abs(rate(b0, b1, idA) - 20) < 2.5, 'back together: 20 Hz both ways');
      // the interpolation delay follows the measured snapshot interval (wall clock) back to 100 ms: B is drawn at its place
      let backOnA = Infinity;
      for (let i = 0; i < 12 && !(backOnA < 0.5); i++) {
        await stepBoth(12); await sleep(150); await stepBoth(6);
        backOnA = await netA(() => { const g = window.__game.game, r = g.net.remotes[0]; return r.position.distanceTo(r.netPos); });
      }
      const backDelay = await netA(() => { const r = window.__game.game.net.remotes[0]; return { interval: r.interval, delay: r.delay }; });
      console.log('back together: B drawn', backOnA.toFixed(2), 'm from its newest snapshot on A; interval', backDelay.interval.toFixed(0), 'ms, delay', backDelay.delay.toFixed(0), 'ms');
      H.assert(backOnA < 0.5, `back together: B is shown at its place on A (${backOnA.toFixed(2)} m off)`);

      // ---------------------------------------------------------------- THREE pages: join refusals, relay gating, enemy damage
      // A and B keep running while the third page boots: peer timeouts (20 s of silence) run on the wall clock
      let C = null, bootErr = null;
      open('C').then((pg) => { C = pg; }, (e) => { bootErr = e || new Error('C boot failed'); });
      while (!C && !bootErr) await stepPages([A, B], 12);
      if (bootErr) throw bootErr;
      // an old build (protocol 2 hello) is still refused with reason 'version'
      const rejVer = await C.evaluate((c) => {
        const n = window.__game.game.net, send = n._send;
        n._send = function (pid, m) { if (m && m.t === 'hello') m.protocol = 2; return send.call(this, pid, m); };
        return n.join(c).then(() => ({ ok: true }), (e) => ({ msg: e.message, rej: n.lastReject, state: n.state })).finally(() => { n._send = send; });
      }, code);
      console.log('old protocol:', JSON.stringify(rejVer));
      H.assert(!rejVer.ok && rejVer.rej && rejVer.rej.reason === 'version' && /バージョン/.test(rejVer.msg) && rejVer.state === 'error', 'a protocol 2 hello is refused with reason version');
      // a guest with another mod list is refused with its own reason (the lists must match, any order)
      await netA(() => { window.__game.game.net.modList = ['b_mod@22', 'a_mod@11']; });
      const rejMods = await C.evaluate((c) => { const n = window.__game.game.net; n.modList = ['a_mod@11']; return n.join(c).then(() => ({ ok: true }), (e) => ({ msg: e.message, rej: n.lastReject, state: n.state })); }, code);
      console.log('mod mismatch:', JSON.stringify(rejMods));
      H.assert(!rejMods.ok && rejMods.rej && rejMods.rej.reason === 'mods' && /MOD/.test(rejMods.msg) && rejMods.state === 'error', 'a different mod list is refused with reason mods');
      H.assert(JSON.stringify(rejMods.rej.mods) === JSON.stringify(['b_mod@22', 'a_mod@11']) && /b_mod/.test(rejMods.msg), 'the refusal names the host mods');
      H.assert((await summary(A)).players.length === 2, 'the refused guest never became a player');
      // a guest on another world profile is refused too (it would generate another terrain from the same seed)
      const rejWorld = await C.evaluate(async (c) => {
        const n = window.__game.game.net, { WORLD } = await import('/src/core/config.js'), was = WORLD.profile;
        n.modList = ['a_mod@11', 'b_mod@22'];
        WORLD.profile = was === 'open' ? 'classic' : 'open';
        const r = await n.join(c).then(() => ({ ok: true }), (e) => ({ msg: e.message, rej: n.lastReject }));
        WORLD.profile = was;
        return r;
      }, code);
      console.log('world mismatch:', JSON.stringify(rejWorld));
      H.assert(!rejWorld.ok && rejWorld.rej && rejWorld.rej.reason === 'world' && rejWorld.rej.wp.id === world.profile && /世界/.test(rejWorld.msg), 'another world profile is refused with reason world');
      // the same mods in another order: welcome
      const joinedC = await C.evaluate((c) => window.__game.game.net.join(c).then(() => 'ok', (e) => `ERR ${e.message}`), code);
      H.assert(joinedC === 'ok', `C joined with the same mods in another order (${joinedC})`);
      const idC = await C.evaluate(() => window.__game.game.net.id);
      H.assert(JSON.stringify(await C.evaluate(() => window.__game.game.net.hostMods)) === JSON.stringify(['b_mod@22', 'a_mod@11']), 'welcome carries the host mod list');
      // C far from A and B (who stand together)
      const farC = OPEN ? [posA[0] - 300, 60, posA[2]] : farB;
      await C.evaluate((f) => window.__game.teleport(f[0], f[1], f[2], 0), farC);
      const holdC = new Map([[C, farC]]);
      await stepPages([A, B, C], 96, holdC);
      await sleep(80);
      let c0 = await netStat(C); a0 = await netStat(A); b0 = await netStat(B);
      await stepPages([A, B, C], 360, holdC);
      await sleep(80);
      let c1 = await netStat(C); a1 = await netStat(A); b1 = await netStat(B);
      const three = { cFromB: rate(c0, c1, idB), cFromA: rate(c0, c1, idA), aFromB: rate(a0, a1, idB), bFromA: rate(b0, b1, idA), aFromC: rate(a0, a1, idC), bFromC: rate(b0, b1, idC) };
      console.log('3 pages: C receives B at', three.cFromB.toFixed(2), 'Hz and A at', three.cFromA.toFixed(2), 'Hz; A receives B at', three.aFromB.toFixed(2), 'Hz, B receives A at', three.bFromA.toFixed(2),
        'Hz; A / B receive C at', three.aFromC.toFixed(2), '/', three.bFromC.toFixed(2), 'Hz; host gated', a1.gated - a0.gated, 'relayed', a1.relayed - a0.relayed, 'tiers A B C', a1.tier, b1.tier, c1.tier);
      H.assert(Math.abs(three.cFromB - FAR.hz) <= FAR.tol, `relay gating: C receives B's relayed snapshots at ${FAR.hz} +- ${FAR.tol} Hz (${three.cFromB.toFixed(2)})`);
      H.assert(Math.abs(three.cFromA - FAR.hz) <= FAR.tol, `relay gating: C receives the host's own snapshots at ${FAR.hz} +- ${FAR.tol} Hz (${three.cFromA.toFixed(2)})`);
      H.assert(Math.abs(three.aFromB - 20) < 2 && Math.abs(three.bFromA - 20) < 2, 'relay gating: A and B (together) still exchange 20 Hz');
      H.assert(Math.abs(three.aFromC - FAR.hz) <= FAR.tol && Math.abs(three.bFromC - FAR.hz) <= FAR.tol, `C throttles itself to ${FAR.hz} Hz (nearest player far)`);
      H.assert(a1.tier === 0 && b1.tier === 0 && c1.tier === FAR.tier && a1.gated > a0.gated, 'A / B stay on the 20 Hz tier, C on the far tier, the host gates per receiver');
      // ---- cast relay by origin: B (next to A) casts; A replays it; C (far) gets it only on the classic map, where every
      // peer holds the whole village (open world: the host does not relay a cast to a receiver > 160 m from its origin)
      const tapCasts = () => { const n = window.__game.game.net, o = n._applyCast; window.__casts = 0; n._applyCast = function (m) { window.__casts++; return o.call(this, m); }; };
      await A.evaluate(tapCasts); await C.evaluate(tapCasts);
      const gatedC0 = (await netStat(A)).gated;
      await stepPages([A, B, C], 24, holdC);
      const gatedSnaps = (await netStat(A)).gated - gatedC0;      // snapshots / ally states gated in the same time without a cast
      const gatedC1 = (await netStat(A)).gated;
      await netB(() => { const g = window.__game.game, T = window.__game.THREE, c = g.spells.localCaster; c.setSpell('right', 'fireball'); const o = g.rig.head.clone(); o.y += 1; c.ctx.right.cast(o, new T.Vector3(0, 0.6, -0.8), 1, { speed: 24 }); });
      await stepPages([A, B, C], 24, holdC);
      await sleep(80);
      await stepPages([A, B, C], 6, holdC);
      const castsA = await A.evaluate(() => window.__casts), castsC = await C.evaluate(() => window.__casts);
      console.log('cast relay: replayed on A', castsA, 'reached C', castsC, 'host gated', (await netStat(A)).gated - gatedC1, `(snapshots alone: ${gatedSnaps})`);
      H.assert(castsA === 1, "cast relay: the host replays B's cast");
      H.assert(castsC === (OPEN ? 0 : 1), OPEN ? 'cast relay: a cast is not relayed to a receiver > 160 m from its origin' : 'cast relay (classic): every peer still gets every cast');
      // ---- summons ('as' / 'ad'): a builtin type (table index) and a type registered at runtime (string id) that C does
      // not know: B shows both puppets, C only the builtin one (the unknown row is skipped silently); damage B deals to a
      // puppet reaches the real actor on A; when the summons go, the puppets go everywhere (the empty list is never gated)
      const reg = () => import('/src/net/protocol.js').then((m) => m.registerAllyType('dummy') && m.allyWire('dummy') === 'dummy' && m.allyWire('wolf') === 1);
      H.assert(await A.evaluate(reg) && await B.evaluate(reg), 'registerAllyType on A and B (not on C)');
      const spawned = await netA(() => {
        const g = window.__game.game, T = window.__game.THREE, p = g.player.position;
        const at = (dx) => new T.Vector3(p.x + dx, g.terrain.heightAt(p.x + dx, p.z + 2.5), p.z + 2.5);
        window.__sum = [g.actors.spawn('wolf', at(2), { team: g.player.team, summoner: g.player }), g.actors.spawn('dummy', at(-2), { summoner: g.player })];
        return window.__sum.map((a) => !!a && a.alive);
      });
      H.assert(spawned[0] && spawned[1], 'A summoned a wolf and a registered custom type');
      await stepPages([A, B, C], 132, holdC);
      await sleep(80);
      await stepPages([A, B, C], 12, holdC);
      const pups = (page, owner) => page.evaluate((id) => {
        const g = window.__game.game, map = g.net.allies.puppets.get(id);
        return { types: map ? [...map.values()].map((a) => a.type).sort() : [], pos: map ? [...map.values()].filter((a) => a.type === 'wolf').map((a) => a.position.toArray())[0] || null : null, errors: g.errors.length };
      }, owner);
      const pB = await pups(B, idA), pC = await pups(C, idA);
      const wolfA = await netA(() => { const w = window.__sum[0]; return { pos: w.position.toArray(), hp: w.hp, sent: window.__game.game.net.allies.sent }; });
      console.log('summons of A: puppets on B', JSON.stringify(pB.types), 'on C', JSON.stringify(pC.types), 'wolf on A', wolfA.pos.map((x) => x.toFixed(2)).join(','), 'on B', pB.pos && pB.pos.map((x) => x.toFixed(2)).join(','));
      H.assert(JSON.stringify(pB.types) === JSON.stringify(['dummy', 'wolf']), 'B shows both puppets (table index + registered string id)');
      H.assert(JSON.stringify(pC.types) === JSON.stringify(['wolf']) && pC.errors === 0, 'C (type not registered) skips the unknown row silently and shows the builtin one');
      H.assert(pB.pos && Math.hypot(pB.pos[0] - wolfA.pos[0], pB.pos[2] - wolfA.pos[2]) < 2, 'the puppet follows its actor');
      await netB((id) => { const g = window.__game.game, w = [...g.net.allies.puppets.get(id).values()].find((a) => a.type === 'wolf'); w.damage(20, 'magic', g.player); }, idA);
      await stepPages([A, B, C], 24, holdC);
      await sleep(80);
      await stepPages([A, B, C], 12, holdC);
      const wolfHp = await netA(() => window.__sum[0].hp);
      console.log('ally damage: wolf hp on A', wolfA.hp, '→', wolfHp);
      H.assert(wolfHp < wolfA.hp - 1, "damage dealt to a puppet reaches the owner's actor ('ad')");
      await netA(() => { for (const a of window.__sum) if (a.alive) a.expire(); });
      await stepPages([A, B, C], 36, holdC);
      await sleep(80);
      await stepPages([A, B, C], 12, holdC);
      const goneB = await B.evaluate(() => window.__game.game.net.allies.count), goneC = await C.evaluate(() => window.__game.game.net.allies.count);
      H.assert(goneB === 0 && goneC === 0, `summons gone: the puppets are gone on B and C (${goneB}, ${goneC})`);
      // ---- host-owned enemy damage: 'd' with en 1 from the host lowers the guest's HP once, at once (no replay hold)
      const en0 = await netB(() => { const p = window.__game.game.player; p.invulnerable = false; return { hp: p.hp, ds: (p.damageScale ?? 1) * (p.damageTypeScale?.impact ?? 1) }; });
      const sentEn = await netA((id) => window.__game.game.net.sendEnemyDamage(id, 7, 12, 'impact'), idB);
      await sleep(60);
      await B.evaluate(() => window.__game.step(2));             // 2 frames = 28 ms of game time: far less than the 0.3 s hold of PvP damage
      const en1 = await netB(() => ({ hp: window.__game.game.player.hp, enemyDmg: window.__game.game.net.stats().enemyDmg, queued: window.__game.game.net._inDmg.length }));
      await stepPages([A, B], 60);
      await sleep(60);
      const en2 = await netB(() => window.__game.game.player.hp);
      console.log('enemy damage: sent', sentEn, 'B hp', en0.hp, '→', en1.hp, '→', en2, 'scale', en0.ds, 'stat', en1.enemyDmg);
      H.assert(sentEn === true && Math.abs(en0.hp - en1.hp - 12 * en0.ds) < 0.01 && en1.queued === 0, 'a host-sent enemy hit lowers the guest HP by the sent amount at once (no hold)');
      H.assert(Math.abs(en2 - en1.hp) < 0.01 && Math.abs(en1.enemyDmg - 12 * en0.ds) < 0.01, 'the enemy hit is applied exactly once');
      // a guest cannot claim an enemy hit (only the host owns enemies), neither on the host nor through it on another guest
      const hpAen = await netA(() => { const p = window.__game.game.player; p.invulnerable = false; return p.hp; });
      await netB(([a, c]) => { const n = window.__game.game.net, t = n.transport; for (const to of [a, c]) t.send(t.hostId, JSON.stringify({ t: 'd', to, a: 50, ty: 'impact', en: 1, u: 3 })); }, [idA, idC]);
      await sleep(60);
      await stepPages([A, B, C], 36, holdC);
      await sleep(60);
      const enGuest = { a: await netA(() => window.__game.game.player.hp), c: await C.evaluate(() => window.__game.game.net.stats().enemyDmg) };
      H.assert(enGuest.a === hpAen && enGuest.c === 0, 'a guest cannot send enemy damage');
      await netB(() => { const p = window.__game.game.player; p.hp = p.maxHp; });
      // C leaves: the rest of the suite runs with two players as before
      await C.evaluate(() => window.__game.game.net.leave());
      await sleep(150);
      await stepBoth(12);
      const errsC = await C.evaluate(() => window.__game.game.errors.slice());
      if (errsC.length) console.log('errors C', errsC);
      H.assert(errsC.length === 0, 'no runtime errors on the third page');
      await C.close();
      await netA(() => { window.__game.game.net.modList = []; });
      H.assert((await summary(A)).remotes.length === 1 && (await summary(B)).remotes.length === 1, 'C left: two players again');
    }

    // ---------------------------------------------------------------- dead + cut remote: the intact avatar stays hidden
    const corpse = await netA(() => {
      const r = window.__game.game.net.remotes[0], a = r.avatar;
      if (!a || typeof a.setVisible !== 'function') return 'skip';
      r.alive = false; r._cut = true; a.setVisible(false);
      r._driveAvatar(0);
      const vis = a.visible;
      r.alive = true; r._cut = false; r._driveAvatar(0);
      return { dead: vis, alive: a.visible };
    });
    console.log('cut corpse visibility', JSON.stringify(corpse));
    if (corpse !== 'skip') H.assert(corpse.dead === false && corpse.alive === true, 'a cut remote corpse is not re-shown by _driveAvatar');

    // ---------------------------------------------------------------- guest rate limits are per original sender
    const rl = await netB(() => {
      const n = window.__game.game.net, host = n.transport.hostId, T = window.__game.THREE;
      n._addPlayerInfo({ id: 'fake-third', name: 'third', isHost: false });
      const snapOf = (id) => JSON.stringify({ t: 's', id, n: 0, ts: 1, h: [0, 1.6, 0, 0, 0, 0, 1], l: [0, 1, 0, 0, 0, 0, 1], r: [0, 1, 0, 0, 0, 0, 1], f: [0, 0, 0, 0], v: [0, 0, 0], hp: 100, mhp: 100, a: 1, iv: 0, st: [0, 0, 0, 0], lo: [null, null], u: 0, g: [0, 0, 0, 0] });
      const d0 = n.dropped, sa = snapOf(host), sf = snapOf('fake-third');
      for (let i = 0; i < 40; i++) { n._onData(host, sa); n._onData(host, sf); }      // 80 snapshots in one instant from 2 senders
      const dropped = n.dropped - d0;
      n._removePlayer('fake-third', false);
      return { dropped, senders: n._senders.size, remotes: n.remotes.length };
    });
    console.log('guest relay rate limit', JSON.stringify(rl));
    H.assert(rl.dropped === 0, `relayed snapshots of 2 senders are not dropped by one shared bucket (dropped ${rl.dropped})`);
    H.assert(rl.remotes === 1 && rl.senders <= 1, 'sender buckets / remote cleared when the player leaves');

    // ---------------------------------------------------------------- match start (host) → B follows
    // the optional match descriptor (protocol 3) rides along: 'm' start → match.md on every peer (plain ffa here, so the
    // match itself runs as before)
    const MD = { rules: 'ffa', poi: 'colosseum', pv: { fl: 1, ms: [1, 1.25], dk: null, aa: 1 }, junk: 1 };
    await netA((md) => { const g = window.__game.game, n = g.net, sm = n.startMatch; n.startMatch = function (o) { n.startMatch = sm; return sm.call(this, { ...o, md }); }; g.modes.start('online'); }, MD);
    await sleep(100);
    await stepBoth(6);
    const modeB = await netB(() => window.__game.game.modes.current?.id);
    H.assert(modeB === 'online', `B entered the online mode with the host (${modeB})`);
    const mdA = await netA(() => window.__game.game.net.match.md), mdB = await netB(() => window.__game.game.net.match.md);
    console.log('match descriptor on B', JSON.stringify(mdB));
    H.assert(mdB && mdB.rules === 'ffa' && mdB.poi === 'colosseum' && mdB.pv && mdB.pv.fl === 1 && mdB.pv.ms[1] === 1.25 && mdB.pv.aa === 1 && mdB.junk === undefined, 'the match descriptor reaches the guest validated');
    H.assert(JSON.stringify(mdA) === JSON.stringify(mdB), 'host and guest hold the same match descriptor');
    await stepBoth(380);         // intro + countdown (invulnerable)
    // place A and B 7 m apart on open ground facing each other
    const place = async () => {
      await netA(() => { const g = window.__game.game; const p = g.modes.points().arena; window.__game.teleport(p.x, g.terrain.heightAt(p.x, p.z + 3.5) + 0.05, p.z + 3.5, 0); g.player.invulnerable = false; });
      await netB(() => { const g = window.__game.game; const p = g.modes.points().arena; window.__game.teleport(p.x, g.terrain.heightAt(p.x, p.z - 3.5) + 0.05, p.z - 3.5, Math.PI); g.player.invulnerable = false; });
      await stepBoth(36); await sleep(150); await stepBoth(12);
    };
    await place();
    const castAtB = () => netA(() => {
      const g = window.__game.game, T = window.__game.THREE, r = g.net.remotes[0];
      const c = g.spells.localCaster; c.setSpell('right', 'fireball');
      const o = g.rig.head.clone(); o.y -= 0.2;
      const aim = r.getAimPoint(new T.Vector3());
      const d = aim.sub(o).normalize();
      o.addScaledVector(d, 0.5);
      c.ctx.right.cast(o, d, 1, { speed: 24 });
      return { remoteHp: r.hp, dist: o.distanceTo(r.center) };
    });
    // isolate the netcode from local debris tuning: B ignores debris 'impact' hits during this test (logged, not applied)
    await netB(() => { const p = window.__game.game.player, orig = p.damage.bind(p); p.damage = (a, ty, ...r) => (ty === 'impact' ? (window.__imp = (window.__imp || 0) + a, 0) : orig(a, ty, ...r)); });
    await netB(() => { const g = window.__game.game; window.__dmg = []; g.events.on('damage', (e) => { if (e.target === g.player) window.__dmg.push([+e.amount.toFixed(1), e.type, e.source?.kind || null, g.net._applyingNet]); }); g.events.on('kill', (e) => { if (e.target === g.player) window.__dmg.push(['KILL', e.type || null, e.source?.kind || null]); }); });
    await netA(() => { const g = window.__game.game, n = g.net, o = n._flushDamage.bind(n); window.__out = []; n._flushDamage = () => { for (const [id, x] of n._outDmg) window.__out.push(+x.amount.toFixed(1)); o(); }; });
    await netB(() => { const n = window.__game.game.net, q = n._queueDamage.bind(n); window.__in = []; n._queueDamage = (m) => { window.__in.push([m.a, JSON.stringify([...n._credit])]); q(m); }; });
    const hp0 = await netB(() => window.__game.game.player.hp);
    const c1 = await castAtB();
    console.log('cast 1', JSON.stringify(c1), 'B hp before', hp0);
    await stepBoth(90);
    await sleep(400);              // damage messages wait HOLD_S for the replay credit
    await stepBoth(12);
    const hp1 = await netB(() => window.__game.game.player.hp);
    const statsB = await netB(() => window.__game.game.net.stats());
    console.log('B hp after hit', hp1, 'B net', JSON.stringify(statsB), 'B damage log', JSON.stringify(await netB(() => window.__dmg)), 'ignored impact', await netB(() => window.__imp || 0), 'A out', JSON.stringify(await netA(() => window.__out)), 'B in', JSON.stringify(await netB(() => window.__in)));
    H.assert(hp1 < hp0, 'B took damage from A\'s fireball');
    H.assert(hp0 - hp1 < 30, `fireball damage counted once (lost ${hp0 - hp1})`);

    // ---------------------------------------------------------------- trace cut (断弧 なぞり切断): preview lines + one release
    // A drags one stroke across B's chest (desktop LMB): B sees it hovering (tc 2 preview); A's RMB releases it (tc 1):
    // B is hurt once (its own replay + held message credit, no double count) and the preview is gone on B.
    const tcB0 = await netB(() => ({ hp: window.__game.game.player.hp, n: window.__dmg.length, ds: window.__game.game.player.damageScale ?? 1 }));
    const tcA = await netA(() => {
      const G = window.__game, g = G.game, T = G.THREE, r = g.net.remotes[0], c = g.spells.localCaster;
      g.player.infiniteMana = true; c.setSpell('right', 'rift'); G.step(3, 1 / 60);
      const E = g.rig.head.clone(), aim = r.getAimPoint(new T.Vector3());
      const fw = aim.clone().sub(E).setY(0).normalize(), right = new T.Vector3(-fw.z, 0, fw.x);
      const a = aim.clone().addScaledVector(right, -1.1).sub(E).normalize(), b = aim.clone().addScaledVector(right, 1.1).sub(E).normalize(), d = new T.Vector3();
      const look = (v) => G.look(Math.atan2(-v.x, -v.z), Math.asin(Math.max(-1, Math.min(1, v.y))));
      look(a); G.step(2, 1 / 60); G.mouse(0, true); G.step(1, 1 / 60);
      for (let i = 1; i <= 24; i++) { look(d.copy(a).lerp(b, i / 24).normalize()); G.step(1, 1 / 60); }
      G.mouse(0, false); G.step(2, 1 / 60);
      const tr = c.ctx.right.state.tr;
      return { count: tr ? tr.set.count : -1 };
    });
    await stepBoth(18); await sleep(100); await stepBoth(6);
    const tcPv = await netB(() => { const g = window.__game.game, r = g.net.remotes[0], sl = g.spells._remote?.get(r); return { set: sl?.right?.state?.rset?.count ?? -1 }; });
    console.log('trace preview: A strokes', tcA.count, 'B sees', tcPv.set);
    H.assert(tcA.count === 1 && tcPv.set === 1, 'B sees the stroke A is holding (tc 2 preview, no cut)');
    await netA(() => { const G = window.__game; G.mouse(2, true); G.step(1, 1 / 60); G.mouse(2, false); G.step(1, 1 / 60); });
    await stepBoth(90); await sleep(400); await stepBoth(12);
    const tcB = await netB(async () => {
      const g = window.__game.game, r = g.net.remotes[0], sl = g.spells._remote?.get(r), m = await import('/src/magic/trace.js');
      return { hp: g.player.hp, log: window.__dmg, set: sl?.right?.state?.rset?.count ?? -1, casts: m.traceStats.casts, errors: g.errors.length };
    });
    const tcLost = tcB0.hp - tcB.hp, tcLog = tcB.log.slice(tcB0.n);
    console.log('trace release: B lost', tcLost, 'log', JSON.stringify(tcLog), 'B preview', tcB.set, 'B trace casts', tcB.casts);
    H.assert(tcB.casts >= 1 && tcB.set === 0, 'B replayed the release and dropped the preview');
    H.assert(tcLost > 0, 'the traced cut hurt B');
    H.assert(tcLost <= 42 * tcB0.ds + 1, `trace damage counted once (lost ${tcLost}, scale ${tcB0.ds})`);
    // hostile trace payloads relayed through the host: rejected without errors
    const tcErr0 = await netA(() => window.__game.game.errors.length);
    await netB(() => {
      const n = window.__game.game.net, t = n.transport, host = t.hostId;
      const c = (x, pw = 1) => JSON.stringify({ t: 'c', p: { s: 'rift', sd: 'right', o: [0, 1, 0], d: [0, 0, -1], pw, x } });
      const junk = [c({ tc: 1, k: [[1e9, 'a', null]] }), c({ tc: 1, k: 'x' }), c({ tc: 1, k: [new Array(999).fill(7)] }), c({ tc: 2, i: -5, k: [[0, 0, 0, 100, 0, 0, 10, 10]] }, 0),
        c({ tc: 3, i: 1e9 }, 0), c({ tc: 2, i: 99, k: [[0, 0, 0, 100, 0, 0, 10, 10]] }, 0), c({ tc: 1, k: [[0, 0, 0, 100, 0, 0, 0, 0]] }), c({ tc: 7 })];
      for (let i = 0; i < 40; i++) t.send(host, junk[i % junk.length]);
    });
    await sleep(200); await stepBoth(30);
    const tcErr1 = await netA(() => window.__game.game.errors.length);
    H.assert(tcErr1 === tcErr0, `hostile trace payloads raise no errors on the host (${tcErr1 - tcErr0})`);

    // ---------------------------------------------------------------- kill → host scoreboard
    await netB(() => { window.__game.game.player.hp = 4; });
    await stepBoth(12);
    await castAtB();
    await stepBoth(90); await sleep(400); await stepBoth(24);
    const boardA = await netA(() => window.__game.game.net.players.map((p) => [p.id, p.kills, p.deaths]));
    const boardB = await netB(() => window.__game.game.net.players.map((p) => [p.id, p.kills, p.deaths]));
    const deadOnA = await netA(() => window.__game.game.net.remotes[0].alive === false);
    console.log('board A', JSON.stringify(boardA), 'board B', JSON.stringify(boardB), 'B dead on A', deadOnA);
    H.assert(boardA[0][1] === 1 && boardA[1][2] === 1, 'host credits the kill to A and the death to B');
    H.assert(JSON.stringify(boardA) === JSON.stringify(boardB), 'scoreboards agree');
    const hud = await netA(() => window.__game.game.modes.current.scoreboard().map((s) => `${s.name}:${s.kills}${s.me ? '*' : ''}`).join(' '));
    console.log('OnlineMode scoreboard on A:', hud);
    await stepBoth(60);
    await A.screenshot({ path: path.join(H.SHOTS, 'net-a.png') });

    // ---------------------------------------------------------------- replay credit is stored in raw (unscaled) damage units
    const credit = await netB(() => {
      const g = window.__game.game, n = g.net, p = g.player, r = n.remotes[0];
      const ds = p.damageScale; n._debt.clear(); n._credit.clear();
      p.damageScale = 0.5;
      n._onDamageEvent({ target: p, amount: 20, type: 'fire', source: r });
      p.damageScale = ds;
      const c = n._credit.get(r.id)?.amount; n._credit.clear();
      return c;
    });
    console.log('credit for a 20 hp hit at damageScale 0.5:', credit);
    H.assert(Math.abs(credit - 40) < 1e-6, 'credit converted back to raw message units');
    // ---------------------------------------------------------------- the host's own limb loss ('sv') carries its id
    const svOut = await netA(() => { const n = window.__game.game.net, m = { t: 'sv', plane: [1, 0, 0, 0], hit: null }; const orig = n._sendStr; n._sendStr = () => {}; n._broadcast(m); n._sendStr = orig; return { id: m.id, me: n.id }; });
    H.assert(svOut.id === svOut.me, 'host stamps its id on its own sv');

    // ---------------------------------------------------------------- hostile input: garbage must not break A
    const before = await netA(() => window.__game.game.errors.length);
    await netB(() => {
      const n = window.__game.game.net, t = n.transport, host = t.hostId;
      const junk = ['{', '{"t":"s","h":[1e999]}', '{"t":"c","p":{"s":"__proto__","o":[0,0,0],"d":[0,0,1]}}', '{"t":"c","p":{"s":"nonexistent_def","o":[0,0,0],"d":[0,0,1]}}',
        '{"t":"d","to":"x","a":1e9}', '{"t":"welcome","yourId":"x","players":[]}', '{"t":"m","op":"end","players":[]}', 'x'.repeat(50000), '{"t":"k","by":"' + host + '"}', JSON.stringify({ t: 'hello', name: '<img src=x onerror=alert(1)>' })];
      for (let i = 0; i < 300; i++) t.send(host, junk[i % junk.length]);
    });
    await sleep(200);
    await stepBoth(12);
    const afterA = await netA(() => ({ errors: window.__game.game.errors.length, state: window.__game.game.net.state, players: window.__game.game.net.players.length, matchEnded: window.__game.game.net.match.ended, dropped: window.__game.game.net.dropped }));
    console.log('A after garbage', JSON.stringify(afterA));
    H.assert(afterA.errors === before, 'garbage did not raise errors on the host');
    H.assert(afterA.state === 'hosting' && afterA.matchEnded === false, 'host still running the match');

    // ---------------------------------------------------------------- leave cleans up
    await netB(() => window.__game.game.net.leave());
    await sleep(150);
    await stepBoth(6);
    sa = await summary(A); sb = await summary(B);
    console.log('after leave A', JSON.stringify(sa), 'B', JSON.stringify(sb));
    H.assert(sa.players.length === 1 && sa.remotes.length === 0, 'host removed B');
    H.assert(sb.state === 'offline' && sb.remotes.length === 0 && sb.players.length === 0, 'B cleaned up');
    // bad code → Japanese error
    const bad = await netB(() => window.__game.game.net.join('ZZZZZZ').then(() => 'joined?', (e) => e.message));
    console.log('bad code:', bad);
    H.assert(/ルーム/.test(bad), 'unknown room gives a Japanese error');
    await netA(() => window.__game.game.net.leave());
    const errsA = await netA(() => window.__game.game.errors.slice());
    const errsB = await netB(() => window.__game.game.errors.slice());
    if (errsA.length || errsB.length) console.log('errors A', errsA, 'errors B', errsB);
    H.assert(errsA.length === 0 && errsB.length === 0, 'no runtime errors on either page');
    const draws = await netA(() => window.__game.state().draw);
    console.log('A draw', JSON.stringify(draws));
  } finally {
    await browser.close().catch(() => {});
    await server.close();
  }
});
