// Spell runtime: the per-game tick + cleanup shared by the status (H3), time (H7), zone (H2) and tether (H4) helpers.
//
//   rt(game) -> runtime (one per game, created on first use; nothing runs and nothing is allocated before that)
//   runtime.add(name, system)  system: { update(dt, rt), clear(reason, rt), forget?(combatant, reason, rt), active() }
//   runtime.active             true while any system has work (the ticker costs one call per frame otherwise idle)
//
// The tick is a persistent entity in spells.effects (like the arsenal ticker): it runs inside spells.update, i.e.
// after player.update and BEFORE actors.update / projectiles.update, under game time (pauses, hit-stop slow motion).
// It is re-added lazily when spells.effects.clear() dropped it. Cleanup (every system's clear) on: mode:start,
// mode:end, worldFX.clear (world reset), spells.effects.clear (spells.clear). Per combatant (forget) on: 'kill'
// (death) and 'player:respawn'.
const RT = new WeakMap();

class SpellRuntime {
  constructor(game) {
    this.game = game;
    this.systems = [];
    this.byName = Object.create(null);
    this._ticker = null;
    this._listening = false;
    this.ms = 0;
    this.frames = 0;            // ticks that did work (tests: zero cost when idle)
  }
  add(name, sys) {
    if (this.byName[name]) return this.byName[name];
    this.byName[name] = sys; this.systems.push(sys);
    return sys;
  }
  get(name) { return this.byName[name] || null; }
  get active() { for (let i = 0; i < this.systems.length; i++) if (this.systems[i].active()) return true; return false; }

  /** Make sure the ticker and the cleanup listeners are installed (call whenever something is started). */
  ensure() {
    const g = this.game;
    if (!this._listening) {
      this._listening = true;
      const ev = g.events;
      if (ev && typeof ev.on === 'function') {
        ev.on('mode:start', () => this.clear('mode'));
        ev.on('mode:end', () => this.clear('mode'));
        ev.on('kill', (e) => { if (e && e.target) this.forget(e.target, 'death'); });
        ev.on('player:respawn', () => { if (g.player) this.forget(g.player, 'respawn'); });
      }
      const wfx = g.worldFX;
      if (wfx && typeof wfx.clear === 'function' && !wfx.__null) {
        const orig = wfx.clear.bind(wfx);
        wfx.clear = (...a) => { this.clear('world'); return orig(...a); };
      }
    }
    if (this._ticker && !this._ticker.gone) return;
    const fx = g.spells?.effects;
    if (!fx || typeof fx.add !== 'function') return;
    const self = this;
    this._ticker = fx.add({
      spellRuntime: true, gone: false,
      update(dt) { self.update(dt); return true; },
      dispose() { this.gone = true; self._ticker = null; self.clear('effects'); },
    });
  }

  update(dt) {
    const sys = this.systems;
    let any = false;
    for (let i = 0; i < sys.length; i++) if (sys[i].active()) { any = true; break; }
    if (!any) return;
    const t0 = performance.now();
    for (let i = 0; i < sys.length; i++) {
      const s = sys[i];
      if (!s.active()) continue;
      try { s.update(dt, this); } catch (e) { this.game.reportError?.(`spell runtime ${s.name || i}`, e); }
    }
    this.frames++;
    this.ms = performance.now() - t0;
  }

  clear(reason = 'clear') {
    for (const s of this.systems) { try { s.clear(reason, this); } catch (e) { this.game.reportError?.('spell runtime clear', e); } }
  }
  forget(c, reason) {
    for (const s of this.systems) { try { s.forget?.(c, reason, this); } catch (e) { this.game.reportError?.('spell runtime forget', e); } }
  }
}

export function rt(game) {
  let r = RT.get(game);
  if (!r) { r = new SpellRuntime(game); RT.set(game, r); }
  return r;
}
/** Runtime if it exists (no creation): for read-only queries that must stay free when nothing was ever cast. */
export function rtIf(game) { return RT.get(game) || null; }
