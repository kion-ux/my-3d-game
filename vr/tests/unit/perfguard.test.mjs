// PerfGuard: steps only after sustained slow VR frames, honours grace periods, stays off unless enabled.
import assert from 'node:assert/strict';
import { PerfGuard } from '../../src/core/PerfGuard.js';
import { patchTerrainMaterial } from '../../src/world/skyShared.js';
import * as THREE from 'three';

function fakeGame() {
  const handlers = {};
  const g = {
    renderer: { xr: { isPresenting: true, fov: null, setFoveation(v) { this.fov = v; } } },
    xrHidden: false, time: { paused: false },
    terrain: { material: patchTerrainMaterial(new THREE.MeshLambertMaterial({ vertexColors: true }), 'quest') },
    events: { on(n, f) { (handlers[n] ||= []).push(f); }, emit(n, d) { for (const f of handlers[n] || []) f(d); } },
    reportError(w, e) { throw e; },
  };
  return g;
}
const run = (pg, fps, seconds) => { for (let i = 0; i < Math.round(fps * seconds); i++) pg.update(1 / fps); };
const quiet = console.info; console.info = () => {};
try {
  // disabled: never steps
  { const g = fakeGame(); const pg = new PerfGuard(g, false); pg.onSession({ frameRate: 72 }); run(pg, 30, 60); assert.equal(pg.level, 0); }
  // healthy frame rate: never steps
  { const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 72 }); run(pg, 70, 60); assert.equal(pg.level, 0); }
  // sustained slow: grace 8 windows + 5 slow -> step 1 (foveation 1), then grace 6 + 5 -> step 2 (terrain light tier)
  {
    const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 72 });
    run(pg, 50, 12.5); assert.equal(pg.level, 0, 'not before 8 grace + 5 slow windows');
    run(pg, 50, 1.5); assert.equal(pg.level, 1); assert.equal(g.renderer.xr.fov, 1.0);
    assert.equal(g.terrain.material.defines.TERRAIN_TIER, 1);
    run(pg, 50, 12); assert.equal(pg.level, 2); assert.equal(g.terrain.material.defines.TERRAIN_TIER, 0);
    assert.equal(g.terrain.material.customProgramCacheKey(), 'terrain-look-v4-0');
    run(pg, 20, 30); assert.equal(pg.level, 2, 'max level');
  }
  // short dips (a loading hitch, a big explosion) do not count; a world rebuild opens a grace period
  {
    const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 72 });
    run(pg, 72, 9);
    for (let k = 0; k < 6; k++) { run(pg, 40, 3); run(pg, 72, 1); }
    assert.equal(pg.level, 0, 'interrupted slow streaks');
    run(pg, 40, 4); g.events.emit('world:built'); run(pg, 40, 4); assert.equal(pg.level, 0, 'grace after world rebuild');
    run(pg, 40, 3); assert.equal(pg.level, 0, 'a fresh slow streak needs 5 windows');
    run(pg, 40, 2.5); assert.equal(pg.level, 1);
  }
  // not presenting / hidden / paused: frames are not measured
  { const g = fakeGame(); g.renderer.xr.isPresenting = false; const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 90 }); run(pg, 30, 60); assert.equal(pg.level, 0); }
  { const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 90 }); g.time.paused = true; run(pg, 30, 60); assert.equal(pg.level, 0); }
  // a new XR session (enterVR sets the tier's foveation first): step 1 is re-applied, step 2 stays in the material;
  // a guard that never stepped leaves the tier's foveation alone
  {
    const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 72 });
    g.renderer.xr.setFoveation(0.8); pg.onSession({ frameRate: 72 }); assert.equal(g.renderer.xr.fov, 0.8, 'level 0 keeps the tier value');
    pg.step(40); assert.equal(pg.level, 1);
    g.renderer.xr.setFoveation(0.8); pg.onSession({ frameRate: 72 }); assert.equal(g.renderer.xr.fov, 1.0, 'step 1 re-applied');
    pg.step(40); assert.equal(pg.level, 2);
    g.renderer.xr.setFoveation(0.8); pg.onSession({ frameRate: 72 });
    assert.equal(g.renderer.xr.fov, 1.0); assert.equal(g.terrain.material.defines.TERRAIN_TIER, 0, 'step 2 persists');
  }
  // target from the session (90 Hz): 70 fps is slow there
  { const g = fakeGame(); const pg = new PerfGuard(g, true); pg.onSession({ frameRate: 90 }); run(pg, 70, 14); assert.equal(pg.level, 1); }
} finally { console.info = quiet; }
console.log('PASS perfguard unit');
