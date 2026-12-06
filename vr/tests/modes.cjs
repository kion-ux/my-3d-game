// Modes test: every mode starts cleanly; PvE waves / rest / lives / victory / defeat; duel rounds; online rules;
// transitions leave no leaked actors / bodies. Run: nice -n 10 timeout 420 node tests/modes.cjs
// Enemy / rival types that are not registered yet are replaced by minimal fake combatants (test-only), so the flow is
// tested whatever the state of src/actors. Checks that need a missing system are skipped (logged as SKIP).
const H = require('./lib/harness.cjs');

H.run('modes', async () => {
  const t = await H.start({ query: 'test' });
  const DT = 0.05;
  const adv = (sec) => t.step(Math.max(1, Math.ceil(sec / DT)), DT);
  const noErrors = async (where) => { const e = await t.errors(); H.assert(e.length === 0, `no runtime errors after ${where}: ${e.slice(0, 3).join(' | ')}`); };
  const M = (fn, arg) => t.eval(fn, arg);
  try {
    // ------------------------------------------------------------------ page helpers
    const env = await M(() => {
      const g = window.__game.game, T = window.__game.THREE;
      const real = g.render.bind(g);
      let fakeN = 0;
      const h = window.__mt = {
        g,
        render(on) { g.render = on ? real : () => {}; },
        actorsOk: !!g.actors && !g.actors.__null && typeof g.actors.spawn === 'function' && Array.isArray(g.actors.list),
        fakes: 0,
        fake(type, pos, opts = {}) {
          const a = {
            kind: 'actor', id: `fake${fakeN++}`, type, name: opts.name || type, team: opts.team || 'enemy', alive: true, fake: true,
            hp: type === 'rival' ? 100 : 50, maxHp: type === 'rival' ? 100 : 50, isProp: false,
            position: new T.Vector3().copy(pos), center: new T.Vector3().copy(pos).setY(pos.y + 1), radius: 0.4, height: 1.8, mass: 100,
            status: { burn: 0, frozen: 0, shock: 0, wet: 0 },
            // fields real actors read on their neighbours (separation / targeting)
            def: { flying: true, radius: 0.4 }, noTarget: false, velocity: new T.Vector3(), yaw: 0, rising: 0, scale: 1, level: 1,
            damage(amount, dtype, source) {
              if (!this.alive || !(amount > 0)) return 0;
              this.hp -= amount;
              g.events.emit('damage', { target: this, amount, type: dtype, source });
              if (this.hp <= 0) { this.alive = false; g.events.emit('kill', { target: this, source, type: dtype }); }
              return amount;
            },
            applyImpulse() {}, getAimPoint(out) { return out.copy(this.center); },
            update() {}, updateDead() { return true; }, postStep() {}, dispose() {},
          };
          g.actors.list.push(a);
          h.fakes++;
          return a;
        },
        enemies(team = 'enemy') { return g.actors.list.filter((a) => a.alive && a.team === team && !a.isProp); },
        // (repeats because 'splitting' elites spawn children when they die)
        killAll(team = 'enemy') { let n = 0; for (let k = 0; k < 6; k++) { const l = h.enemies(team); if (!l.length) break; for (const a of l) { a.damage(1e7, 'impact', g.player); n++; } } return n; },
        mode() {
          const m = g.modes.current, p = g.player;
          return {
            id: m.id, state: m.state, ended: m.ended, wave: m.wave, lives: m.lives, kills: m.kills, pending: m.pendingSpawns,
            outcome: m.result?.outcome ?? null, rank: m.result?.rank ?? null, score: m.result?.score ?? null,
            enemies: Array.isArray(g.actors?.list) ? h.enemies().length : 0, hp: p.hp, mana: p.mana, alive: p.alive,
            menu: g.ui.isMenuOpen?.() === true, top: g.ui.stack?.length ? g.ui.stack[g.ui.stack.length - 1].id : null,
            panelTitle: g.ui.stack?.[0]?.st?.title ?? null, buttons: (g.ui.stack?.[0]?.st?.buttons || []).map((b) => b.label),
            objective: g.ui.objective, hud: g.modes.hud.state(), slow: g.time.slow, cast: g.spells?.localCaster?.enabled,
            wins: m.wins ? [m.wins.player, m.wins.rival] : null, inv: p.invulnerable, pos: p.position.toArray(),
          };
        },
        click(label) {            // press a result-panel button by (partial) label
          const b = (g.ui.stack?.[0]?.st?.buttons || []).find((x) => x.label.includes(label));
          if (!b) return false;
          g.ui.resultAction(b.action);
          return true;
        },
        leak() { const s = g.physics.stats(); return { bodies: s.bodies, colliders: s.colliders, actors: g.actors?.list?.length ?? 0, proj: g.projectiles?.list?.length ?? 0, pieces: g.pieces?.stats?.().total ?? 0, dyn: g.pieces?.stats?.().dynamic ?? 0 }; },
      };
      if (h.actorsOk) {
        const spawn = g.actors.spawn.bind(g.actors);
        g.actors.spawn = (type, pos, opts) => spawn(type, pos, opts) || h.fake(type, pos, opts);
      }
      return { actorsOk: h.actorsOk, types: g.actors?.types ? [...g.actors.types.keys()] : [], ids: g.modes.ids(), worldgen: !!g.worldgen?.rebuildNear };
    });
    console.log('env', JSON.stringify(env));
    H.assert(['title', 'sandbox', 'pve', 'duel', 'online'].every((id) => env.ids.includes(id)), 'all five modes registered');

    // ------------------------------------------------------------------ title
    await t.step(30);
    let s = await M(() => window.__mt.mode());
    H.assert(s.id === 'title' && s.menu && s.top === 'main', 'title shows the main menu');
    const titleDist = await M(() => { const g = window.__mt.g, p = g.modes.points().title.pos; return Math.hypot(g.player.position.x - p.x, g.player.position.z - p.z); });
    H.assert(titleDist < 1.5, `player stands at the title viewpoint (${titleDist.toFixed(2)} m)`);
    H.assert(await M(() => window.__mt.g.sky?.mood === 'dusk' || !window.__mt.g.sky?.setMood), 'title sky is dusk');
    await t.shot('modes-title');
    const base = await M(() => window.__mt.leak());
    console.log('baseline', JSON.stringify(base));
    await noErrors('title');
    await M(() => window.__mt.render(false));

    // ------------------------------------------------------------------ sandbox
    await M(() => { window.__mt.g.ui.startMode('sandbox'); });
    await adv(1);
    s = await M(() => window.__mt.mode());
    H.assert(s.id === 'sandbox' && !s.menu, 'sandbox started, menu closed');
    H.assert(await M(() => window.__mt.g.player.infiniteMana === true), 'sandbox: infinite mana on');
    const spDist = await M(() => { const g = window.__mt.g, p = g.modes.points().player.pos; return Math.hypot(g.player.position.x - p.x, g.player.position.z - p.z); });
    H.assert(spDist < 1.5, `sandbox: player at the spawn point (${spDist.toFixed(2)} m)`);
    if (env.types.includes('dummy')) {
      const d = await M(() => { const g = window.__mt.g; g.modes.start('sandbox', { dummies: true, hints: true }); return g.actors.list.filter((a) => a.type === 'dummy').length; });
      H.assert(d >= 1, `sandbox spawns training dummies (${d})`);
      await adv(4);
    } else console.log('SKIP sandbox dummies (type not registered)');
    // default death feedback: an in-view banner naming the killer (sandbox has no own death UI)
    const db = await M(() => {
      const g = window.__mt.g, ui = g.ui, orig = ui.banner; let got = null;
      ui.banner = (t, sub) => { got = { t, sub }; };
      try { g.modes.current.onPlayerDeath({ name: '試験の敵' }, null); } finally { ui.banner = orig; }
      return got;
    });
    H.assert(db && db.t === '戦闘不能' && /試験の敵/.test(db.sub), `sandbox death shows a banner with the killer (${JSON.stringify(db)})`);
    await noErrors('sandbox');

    // ------------------------------------------------------------------ pve: setup panel
    await M(() => { window.__mt.g.modes.start('pve', { setup: true }); });
    await adv(0.3);
    s = await M(() => window.__mt.mode());
    H.assert(s.state === 'setup' && s.top === 'result' && s.buttons.length === 5, `pve setup panel with 4 difficulties (${s.buttons.join(',')})`);
    H.assert(await M(() => window.__mt.click('難')), 'click 難');
    await adv(0.3);
    H.assert(await M(() => window.__mt.g.modes.current.diff.id === 'hard' && window.__mt.g.modes.current.state === 'intro'), 'difficulty 難 selected → intro');

    // ------------------------------------------------------------------ pve: full run (victory)
    if (!env.actorsOk) console.log('SKIP pve/duel flow: actors system unavailable');
    else {
      await M(() => { window.__mt.g.modes.start('pve', { difficulty: 'normal' }); });
      s = await M(() => window.__mt.mode());
      H.assert(s.id === 'pve' && s.state === 'intro' && s.lives === 3, 'pve intro, 3 lives');
      H.assert(await M(() => window.__mt.g.player.infiniteMana === false), 'pve: infinite mana off');
      await adv(3.2);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'fight' && s.wave === 1 && s.pending === 4, `wave 1 telegraphs 4 spawns (pending ${s.pending})`);
      H.assert(s.hud.title === '第1波' && s.hud.lives.n === 3, 'HUD shows wave 1 and lives');
      await adv(3.6);
      s = await M(() => window.__mt.mode());
      H.assert(s.enemies === 4 && s.pending === 0, `wave 1 spawned 4 enemies (${s.enemies})`);
      await M(() => window.__mt.render(true)); await t.step(20);
      const perf = await t.state();
      console.log(`perf pve wave 1 (flat): frame ${perf.frameMs.toFixed(1)} ms, draw calls ${perf.draw.calls}, actors ${perf.actors}`);
      await M(() => window.__mt.render(false));
      H.assert(s.objective === '残り敵: 4', `objective chip (${s.objective})`);
      const far = await M(() => { const g = window.__mt.g; return window.__mt.enemies().map((a) => a.position.distanceTo(g.player.position)); });
      H.assert(far.every((d) => d > 8 && d < 45), `enemies spawn at a fair distance (${far.map((d) => d.toFixed(0))})`);
      await M(() => window.__mt.render(true)); await t.step(2); await t.shot('modes-pve-wave1'); await M(() => window.__mt.render(false));
      // hurt the player, kill the wave → slow motion, rest heals 50 %
      await M(() => { const g = window.__mt.g, p = g.player; p.hp = 30; p.mana = 10; p.lastDamageTime = g.time.now + 30; p.lastManaSpend = g.time.now + 30; });
      const killed = await M(() => window.__mt.killAll());
      s = await M(() => window.__mt.mode());
      H.assert(killed === 4 && s.kills === 4, 'kills counted');
      await t.step(2, DT);
      s = await M(() => window.__mt.mode());
      H.assert(s.slow < 1, `decisive-moment slow motion on the last kill (time.slow ${s.slow})`);
      await adv(2.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'rest', `rest after wave 1 (${s.state})`);
      H.assert(Math.abs(s.hp - 80) < 1.5 && s.mana === 100, `rest heals 50 % hp and refills mana (hp ${s.hp}, mana ${s.mana})`);
      H.assert(s.hud.timer > 4 && s.hud.timer <= 8, `rest countdown on the HUD (${s.hud.timer})`);
      await adv(5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'rest', 'still resting after 5 s of an 8 s rest');
      await adv(3.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'fight' && s.wave === 2, `wave 2 starts after the rest (${s.state} ${s.wave})`);
      // fast-forward waves 2..5
      // (real enemies fight back and bombers blow themselves up: protect the player, count spawned = alive + dead)
      await M(() => { window.__mt.g.modes.current.restTime = 0.5; window.__mt.g.player.invulnerable = true; });
      let prevKills = 4;
      for (let w = 2; w <= 5; w++) {
        await adv(6.5);
        s = await M(() => window.__mt.mode());
        H.assert(s.state === 'fight' && s.wave === w && s.pending === 0, `wave ${w} in play (${s.state} ${s.wave})`);
        H.assert(s.enemies + s.kills - prevKills >= 6, `wave ${w} spawned ${s.enemies + s.kills - prevKills} enemies`);
        await M(() => window.__mt.killAll());
        await adv(2.2);
        prevKills = (await M(() => window.__mt.mode())).kills;
      }
      // boss wave
      await adv(4.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.wave === 6 && s.state === 'fight' && s.hud.title === '最終波', `boss wave (${s.wave} ${s.state})`);
      // (≥ 0.95: leftover rubble or fire from the previous wave can chip the boss for a point or two as it lands)
      H.assert(s.enemies >= 1 && s.hud.boss && s.hud.boss.frac >= 0.95, `boss spawned with a health bar (enemies ${s.enemies}, boss ${JSON.stringify(s.hud.boss)})`);
      const bossFrac0 = s.hud.boss.frac;
      await M(() => { const m = window.__mt.g.modes.current; m.boss.damage((m.boss.boss?.hp ?? m.boss.hp) * 0.4, 'impact', window.__mt.g.player); });
      await M(() => window.__mt.render(true)); await t.step(3); await t.shot('modes-pve-boss'); await M(() => window.__mt.render(false));
      s = await M(() => window.__mt.mode());
      H.assert(s.hud.boss.frac < bossFrac0 - 0.05, `boss bar follows damage (${bossFrac0} -> ${s.hud.boss.frac})`);
      await M(() => { const m = window.__mt.g.modes.current; for (let i = 0; i < 40 && m.boss.alive; i++) m.boss.damage(1e7, 'impact', window.__mt.g.player); });
      await t.step(2, DT);
      s = await M(() => window.__mt.mode());
      H.assert(s.ended && s.outcome === 'victory', `killing the colossus wins (${s.outcome})`);
      H.assert(['S', 'A', 'B'].includes(s.rank) && s.score > 3000, `score ${s.score}, rank ${s.rank}`);
      await adv(5.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.top === 'result' && s.panelTitle === '勝利' && s.buttons.length === 3, `victory result panel (${s.panelTitle}; ${s.buttons})`);
      await M(() => window.__mt.render(true)); await t.step(3); await t.shot('modes-pve-result'); await M(() => window.__mt.render(false));
      await noErrors('pve victory');
      // back to title: nothing leaks
      H.assert(await M(() => window.__mt.click('モード選択')), 'click back to title');
      await adv(0.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.id === 'title' && s.top === 'main', 'back on the title menu');
      const after = await M(() => window.__mt.leak());
      console.log('after title→sandbox→pve→title', JSON.stringify(after));
      H.assert(after.actors === 0 && after.proj === 0, 'no leaked actors / projectiles');
      H.assert(after.bodies === base.bodies && after.colliders === base.colliders, `no leaked physics bodies (${after.bodies}/${base.bodies}, colliders ${after.colliders}/${base.colliders})`);
      H.assert(after.pieces === base.pieces, `world restored (${after.pieces}/${base.pieces} pieces)`);

      // ---------------------------------------------------------------- pve: defeat (3 lives)
      await M(() => { window.__mt.g.modes.start('pve', { difficulty: 'easy' }); });
      await adv(6.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'fight' && s.enemies === 3, `易: wave 1 has 3 enemies (${s.enemies})`);
      for (let life = 2; life >= 1; life--) {
        await M(() => { const p = window.__mt.g.player; p.invulnerable = false; p.damage(1e6, 'magic', null); });
        s = await M(() => window.__mt.mode());
        H.assert(!s.alive && s.lives === life && !s.ended && s.hud.lives.n === life, `death costs a life (${s.lives} left)`);
        await adv(4.4);
        s = await M(() => window.__mt.mode());
        H.assert(s.alive && s.inv, 'respawned after 4 s with spawn protection');
        await adv(2.8);
      }
      await M(() => { const p = window.__mt.g.player; p.invulnerable = false; p.damage(1e6, 'magic', null); });
      s = await M(() => window.__mt.mode());
      H.assert(s.lives === 0 && s.ended && s.outcome === 'defeat', 'losing all lives is a defeat');
      H.assert(await M(() => window.__mt.g.modes.allowsAutoRespawn() === false), 'no respawn after the last life');
      await adv(4.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.top === 'result' && s.panelTitle === '敗北' && !s.alive, 'defeat result panel');
      H.assert(await M(() => window.__mt.click('もう一度')), 'retry');
      await adv(0.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.id === 'pve' && s.state === 'intro' && s.alive && s.lives === 3 && s.enemies === 0, 'retry restarts cleanly');
      await noErrors('pve defeat');

      // ---------------------------------------------------------------- duel: best of 3
      await M(() => { window.__mt.g.modes.start('duel', { rival: 0 }); });
      s = await M(() => window.__mt.mode());
      H.assert(s.id === 'duel' && s.state === 'intro' && s.cast === false && s.inv, 'duel intro: casting blocked, player protected');
      const duelDist = await M(() => { const g = window.__mt.g, p = g.modes.points().duel[0].pos; return Math.hypot(g.player.position.x - p.x, g.player.position.z - p.z); });
      H.assert(duelDist < 1.5, 'player on the duel mark');
      await adv(2.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'intro' && s.cast === false && await M(() => window.__mt.enemies('rival').length === 1), 'rival appears during the countdown');
      H.assert(await M(() => window.__mt.g.modes.current.rival?.invulnerable === true), 'passive rival is invulnerable during the countdown');
      await adv(2.5);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'fight' && s.cast === true && !s.inv && s.hud.boss, `fight starts after 3-2-1 (${s.state})`);
      H.assert(await M(() => window.__mt.g.modes.current.rival?.invulnerable === false), 'rival vulnerable once the fight starts');
      await M(() => window.__mt.render(true)); await t.step(2); await t.shot('modes-duel'); await M(() => window.__mt.render(false));
      // round 1: the rival wins
      await M(() => { window.__mt.g.player.damage(1e6, 'magic', window.__mt.g.modes.current.rival); });
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'roundEnd' && s.wins[1] === 1, 'player death gives the rival a round');
      await adv(7.6);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'fight' && s.alive && s.hp > 90 && await M(() => window.__mt.g.modes.current.round === 2), `round 2: player restored (${s.state}, hp ${s.hp})`);
      // rounds 2 and 3: the player wins
      for (let r = 2; r <= 3; r++) {
        await M(() => { const m = window.__mt.g.modes.current; for (let i = 0; i < 40 && m.rival.alive; i++) m.rival.damage(1e7, 'impact', window.__mt.g.player); });
        await t.step(2, DT);
        s = await M(() => window.__mt.mode());
        H.assert(s.wins[0] === r - 1, `killing the rival wins round ${r}`);
        if (r === 2) { await adv(8.4); s = await M(() => window.__mt.mode()); H.assert(s.state === 'fight', `round 3 starts (${s.state})`); }
      }
      H.assert(s.slow < 1, 'slow motion on the duel-winning hit');
      await adv(3.2);
      s = await M(() => window.__mt.mode());
      H.assert(s.ended && s.outcome === 'victory' && s.wins[0] === 2 && s.wins[1] === 1, '2 rounds win the match');
      await adv(4);
      s = await M(() => window.__mt.mode());
      H.assert(s.top === 'result' && s.panelTitle === '勝利' && s.buttons.length === 4, `duel result panel (${s.buttons})`);
      H.assert(await M(() => window.__mt.g.modes.record('duel:ladder') >= 1), 'ladder progress recorded');
      await noErrors('duel');
      H.assert(await M(() => window.__mt.click('相手を選ぶ')), 'open the rival select');
      await adv(0.3);
      s = await M(() => window.__mt.mode());
      H.assert(s.state === 'setup' && s.top === 'result', 'rival select panel');
      await M(() => window.__mt.click('次の相手'));
      await adv(0.3);
      H.assert(await M(() => window.__mt.g.modes.current.rivalIndex === 1 && window.__mt.g.ui.stack[0]?.id === 'result'), 'browsing the ladder re-opens the panel');
    }

    // ------------------------------------------------------------------ online (local rules)
    await M(() => { window.__mt.g.modes.start('online'); });
    await adv(5);
    s = await M(() => window.__mt.mode());
    H.assert(s.id === 'online' && s.state === 'fight' && !s.menu, `online: fight after the countdown (${s.state})`);
    const netOk = await M(() => Array.isArray(window.__mt.g.net?.remotes) && !Array.isArray(window.__mt.g.net?.players));
    if (!netOk) console.log('SKIP online scoreboard simulation (net system present: covered by tests/net.cjs)');
    else {
      await M(() => {
        const g = window.__mt.g, T = window.__game.THREE;
        const r = { kind: 'remote', id: 'p2', name: 'テスト', team: 'p2', alive: true, hp: 100, maxHp: 100, position: new T.Vector3(5, 0, 5), center: new T.Vector3(5, 1, 5) };
        g.net.remotes.push(r);
        for (let i = 0; i < 5; i++) g.events.emit('kill', { target: r, source: g.player });
        g.net.remotes.length = 0;
      });
      await adv(1.2);
      s = await M(() => window.__mt.mode());
      H.assert(s.ended && s.outcome === 'victory', 'online: first to 5 kills ends the match');
      await adv(4);
      s = await M(() => window.__mt.mode());
      H.assert(s.top === 'result', 'online result panel');
    }
    await noErrors('online');

    // ------------------------------------------------------------------ final transition + unknown id
    await M(() => { window.__mt.g.modes.start('no-such-mode'); });
    await adv(3);                       // also exercises the title's ambient sparkles
    s = await M(() => window.__mt.mode());
    H.assert(s.id === 'title' && s.top === 'main', 'unknown mode id falls back to the title');
    const end = await M(() => window.__mt.leak());
    console.log('final', JSON.stringify(end), 'fakes used', await M(() => window.__mt.fakes), 'last world reset ms', await M(() => Math.round(window.__mt.g.modes.lastResetMs || 0)));
    H.assert(end.actors === 0 && end.bodies === base.bodies && end.pieces === base.pieces, `clean after all modes (bodies ${end.bodies}/${base.bodies})`);
    await noErrors('all modes');
  } finally { await t.close(); }
});
