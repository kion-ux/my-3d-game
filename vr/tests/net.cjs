// Net test: TWO pages in ONE browser context over the BroadcastChannel loopback (?test&net=loop).
// A hosts, B joins with the code; both see each other; B's head motion shows up (interpolated) on A; the host starts
// the online match (B follows via OnlineMode fromNet); A casts a fireball at B → B takes damage once (no double
// count), A traces a 断弧 stroke across B (B sees the preview, the release hurts B once, hostile trace payloads are
// rejected), kill credited on the host scoreboard on both peers; hostile garbage does not break anything; leave() cleans up.
// Run: timeout 300 nice -n 10 node tests/net.cjs
const path = require('node:path');
const fs = require('node:fs');
const { chromium } = require('playwright');
const H = require('./lib/harness.cjs');

const ARGS = ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl', '--autoplay-policy=no-user-gesture-required'];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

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
      await page.goto(`${url}?test&net=loop`);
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
    await netA(() => { window.__game.game.modes.start('online'); });
    await sleep(100);
    await stepBoth(6);
    const modeB = await netB(() => window.__game.game.modes.current?.id);
    H.assert(modeB === 'online', `B entered the online mode with the host (${modeB})`);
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
