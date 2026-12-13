// Node unit test for the world frame + terrain sections (open-world WP1): classic = ONE 128 m section with the old
// origin / bounds / cull values; open = 4 x 4 sections of 64 m whose surface matches heightAt to < 1 mm on Rapier
// rays (incl. the seams), a crater on a seam rebuilds exactly the 2 touching heightfields, LOD/skirt index buffers
// face the right way, Terrain.shiftArray moves window arrays correctly, the base-height provider answers outside
// the window.
// Run: timeout 120 node tests/unit/terrain-window.test.mjs
import * as THREE from 'three';
import { WORLD, applyWorldProfile, DEFAULT_WORLD, OPEN_WORLD } from '../../src/core/config.js';
import { Terrain } from '../../src/world/Terrain.js';
import { Physics } from '../../src/physics/Physics.js';
import { SHARED } from '../../src/world/skyShared.js';
import { fbm2 } from '../../src/core/math.js';

let fails = 0, passes = 0;
const ok = (c, m) => { if (c) passes++; else { fails++; console.log(`FAIL ${m}`); } if (!c || process.env.VERBOSE) console.log(`${c ? 'ok  ' : ''}${c ? m : ''}`); };
const t0 = performance.now();

async function makeTerrain(profile, gen) {
  applyWorldProfile(profile);
  const game = { seed: 7, quality: { grassDensity: 0.7 }, qualityName: 'quest', time: { now: 0 }, reportError: (w, e) => { throw e; },
    events: { on() {} }, pieces: null, rig: { head: new THREE.Vector3(0, 1.6, 0) } };
  game.physics = new Physics(game);
  await game.physics.init();
  // spy: count heightfield colliders created
  const ph = game.physics, orig = ph.createCollider.bind(ph);
  game.hfCreated = [];
  ph.createCollider = (desc, body, owner) => {
    const c = orig(desc, body, owner);
    if (owner && owner.kind === 'terrain') game.hfCreated.push(c);
    return c;
  };
  const t = new Terrain(game);
  game.terrain = t;
  t.init(new THREE.Scene());
  t.generate(gen || t.defaultGenerator(7));
  t.update();
  ph.step(1 / 72);                                   // query structures see the new colliders
  return { game, t, ph };
}

const down = { x: 0, y: -1, z: 0 }, org = { x: 0, y: 0, z: 0 };
function rayY(ph, x, z) {
  org.x = x; org.y = 120; org.z = z;
  const hit = ph.raycast(org, down, 300);
  return hit ? hit.point.y : null;
}

// ------------------------------------------------------------------ classic profile
ok(DEFAULT_WORLD === 'classic', 'DEFAULT_WORLD is classic');
{
  const { game, t, ph } = await makeTerrain('classic');
  ok(WORLD.profile === 'classic' && WORLD.extent === 128 && WORLD.chunk === 128 && WORLD.shiftAt === Infinity, 'classic WORLD values');
  ok(t.N === 129 && t.size === 128 && t.half === 64 && t.worldHalf === 64, `classic window 129 verts, half 64 (N ${t.N}, worldHalf ${t.worldHalf})`);
  ok(t.ox === -64 && t.oz === -64, `classic origin -64 (${t.ox}, ${t.oz})`);
  ok(t.sections.length === 1, `classic builds exactly 1 section (${t.sections.length})`);
  ok(game.hfCreated.length === 1 && t.collider === t.sections[0].collider, `classic builds exactly 1 heightfield (${game.hfCreated.length})`);
  ok(t.mesh.isMesh && t.mesh.name === 'terrain' && t.mesh.geometry.index.array instanceof Uint32Array, 'classic: one mesh, Uint32 index');
  ok(t.mesh.geometry.attributes.position === t.aPos && t.mesh.geometry.attributes.color === t.aCol, 'classic: the section draws the masters');
  ok(t.mesh.geometry.index.count === 128 * 128 * 6, 'classic: LOD0 grid only, no skirts');
  ok(t.inWorld(63.9, 0) === true && t.inWorld(64.1, 0) === false && t.inWorld(0, -64.1) === false, 'classic inWorld edges');
  ok(t.outsideCull(399, 0) === false && t.outsideCull(401, 0) === true && t.outsideCull(0, -401) === true, 'classic outsideCull = +-400');
  const r = t.windowRect({});
  ok(r.x0 === -64 && r.z0 === -64 && r.x1 === 64 && r.z1 === 64, 'classic windowRect');
  ok(SHARED.uGrid.value.x === 64 && SHARED.uGrid.value.y === 129 && SHARED.uGrid.value.z === 1, 'classic uGrid (64, 129, 1)');
  ok(SHARED.uGridO.value.x === -64 && SHARED.uGridO.value.y === -64, 'classic uGridO (-64, -64)');
  ok(SHARED.uShadeO.value.x === -64 && SHARED.uShadeO.value.z === 128 && t.shade.tx === 0.5, 'classic uShadeO (-64, -64, 128), shade texel 0.5 m');
  // index helpers identical to the old -half math
  ok(t.ix(-64) === 0 && t.ix(64) === 128 && t.xOf(0) === -64 && t.zOf(128) === 64 && t.indexAt(0, 0) === 64 * 129 + 64, 'classic index helpers');
  // heightAt outside clamps to the edge (no provider)
  ok(t.heightAt(80, 0) === t.heightAt(63.99999, 0) || Math.abs(t.heightAt(80, 0) - t.heightAt(64, 0)) < 1e-3, 'classic heightAt clamps to the edge outside');
  let worst = 0;
  for (let k = 0; k < 300; k++) {
    const x = -63 + Math.random() * 126, z = -63 + Math.random() * 126, y = rayY(ph, x, z);
    if (y !== null) worst = Math.max(worst, Math.abs(y - t.heightAt(x, z)));
  }
  ok(worst < 1e-3, `classic: heightAt = ray (worst ${(worst * 1000).toFixed(3)} mm)`);
  // a crater rebuilds the single heightfield
  game.hfCreated.length = 0;
  t.crater(10, 10, 3, 1);
  t.update();
  ok(game.hfCreated.length === 1, `classic crater rebuilds 1 heightfield (${game.hfCreated.length})`);
  // as before the split, an edit that moves no vertex still rebuilds the classic heightfield (it wakes the bodies)
  game.hfCreated.length = 0;
  t.crater(10.5, 10.5, 0.3, 1);
  t.update();
  ok(game.hfCreated.length === 1, `classic: a no-op edit still rebuilds the heightfield (${game.hfCreated.length})`);
  // the bounds walls: inner face at +-64
  const walls = [];
  ph.world.forEachCollider((c) => { if (ph.ownerOf(c)?.kind === 'bounds') walls.push(c); });
  const wx = walls.map((c) => Math.abs(c.translation().x) + Math.abs(c.translation().z)).sort();
  ok(walls.length === 4 && wx.every((v) => Math.abs(v - 65) < 1e-6), `classic bounds walls at +-65 (${wx.join(',')})`);
}

// ------------------------------------------------------------------ open profile
// bumpy generator so seams are not flat
const bumpy = (x, z, out) => {
  out.h = fbm2(x * 0.03, z * 0.03, 4, 3) * 9 + fbm2(x * 0.21, z * 0.21, 2, 5) * 1.4 - 1;
  out.soil = 0; out.grass = 0.8;
};
{
  const { game, t, ph } = await makeTerrain('open', bumpy);
  ok(WORLD.profile === 'open' && WORLD.extent === OPEN_WORLD.extent && WORLD.size === 256 && WORLD.chunk === 64, 'open WORLD values');
  ok(t.worldHalf === 512 && t.N === 257 && t.size === 256 && t.ox === -128 && t.oz === -128, `open: worldHalf 512, window 257 verts at -128 (${t.worldHalf}, ${t.N}, ${t.ox})`);
  ok(t.sections.length === 16 && game.hfCreated.length === 16, `open: 16 sections / heightfields (${t.sections.length}, ${game.hfCreated.length})`);
  ok(t.mesh.isGroup && t.mesh.children.length === 16, 'open: 16 section meshes under the terrain group');
  ok(t.inWorld(511, 0) && !t.inWorld(513, 0) && t.inside(127, 0) && !t.inside(129, 0), 'open: inWorld vs inside');
  ok(!t.outsideCull(140, 0) && t.outsideCull(145, 0), 'open: debris culled 16 m outside the window');
  ok(SHARED.uGrid.value.x === 128 && SHARED.uGrid.value.y === 257 && SHARED.uGridO.value.x === -128 && SHARED.uShadeO.value.z === 256, 'open grid uniforms');
  // surface = heightAt at 2000 points, 200 of them on seams
  let worst = 0, worstSeam = 0, miss = 0;
  const seams = [-64, 0, 64];
  for (let k = 0; k < 2000; k++) {
    let x = -127 + Math.random() * 254, z = -127 + Math.random() * 254;
    const seam = k < 200;
    if (seam) { if (k & 1) x = seams[k % 3] + (k % 7 === 0 ? 0 : (Math.random() - 0.5) * 1e-3); else z = seams[k % 3]; }
    const y = rayY(ph, x, z);
    if (y === null) { miss++; continue; }
    const d = Math.abs(y - t.heightAt(x, z));
    if (seam) worstSeam = Math.max(worstSeam, d); else worst = Math.max(worst, d);
  }
  ok(miss === 0, `open: every ray hits the terrain (${miss} misses)`);
  ok(worst < 1e-3 && worstSeam < 1e-3, `open: heightAt = ray, |dh| < 1 mm (worst ${(worst * 1000).toFixed(3)} mm, seams ${(worstSeam * 1000).toFixed(3)} mm)`);
  // sections copy the masters; seam vertices agree in both sections
  const V = t.secV, SN = V + 1;
  let copyBad = 0;
  for (const sec of t.sections) {
    const P = sec.mesh.geometry.attributes.position.array, C = sec.mesh.geometry.attributes.color.array;
    for (let lz = 0; lz < SN; lz += 8) for (let lx = 0; lx < SN; lx += 8) {
      const i = (sec.iz0 + lz) * t.N + sec.ix0 + lx, d = lz * SN + lx;
      if (P[d * 3] !== t.aPos.array[i * 3] || P[d * 3 + 1] !== t.h[i] || P[d * 3 + 2] !== t.aPos.array[i * 3 + 2] || C[d * 3 + 1] !== t.aCol.array[i * 3 + 1]) copyBad++;
    }
    if (!(sec.maxY >= sec.minY && sec.mesh.geometry.boundingBox.max.y >= sec.maxY)) copyBad++;
  }
  ok(copyBad === 0, `open: section attributes equal the masters (${copyBad} mismatches)`);
  // LOD + skirt index buffers: grid faces up, skirts face outward, all indices in range
  let badTri = 0;
  for (const idx of t._lodIdx) {
    const a = idx.array, P = t.sections[0].mesh.geometry.attributes.position.array, nv = P.length / 3;
    const nGrid = (a.length - 0) / 3;
    for (let k = 0; k < nGrid; k++) {
      const i0 = a[k * 3], i1 = a[k * 3 + 1], i2 = a[k * 3 + 2];
      if (i0 >= nv || i1 >= nv || i2 >= nv) { badTri++; continue; }
      const skirt = i0 >= SN * SN || i1 >= SN * SN || i2 >= SN * SN;
      // flat reference positions: y = 0 for grid, -1 for skirts
      const p = (i) => [P[i * 3], i >= SN * SN ? -1 : 0, P[i * 3 + 2]];
      const A = p(i0), B = p(i1), Cc = p(i2);
      const u = [B[0] - A[0], B[1] - A[1], B[2] - A[2]], v = [Cc[0] - A[0], Cc[1] - A[1], Cc[2] - A[2]];
      const n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]];
      if (!skirt) { if (!(n[1] > 0)) badTri++; continue; }
      const cx = (A[0] + B[0] + Cc[0]) / 3 - (t.sections[0].x0 + 32), cz = (A[2] + B[2] + Cc[2]) / 3 - (t.sections[0].z0 + 32);
      if (!(n[0] * cx + n[2] * cz > 0)) badTri++;
    }
  }
  ok(badTri === 0, `open: LOD0/1/2 index buffers wound correctly (grid up, skirts outward; ${badTri} bad)`);
  ok(t._lodIdx[0].count === 64 * 64 * 6 + 4 * 64 * 6 && t._lodIdx[2].count === 16 * 16 * 6 + 4 * 16 * 6, 'open: LOD index sizes');
  // LOD choice follows the head: the head's section LOD0, far corner LOD2
  game.rig.head.set(-100, 2, -100);
  t.update();
  const lod = (sx, sz) => t.sections[sz * 4 + sx].lod;
  ok(lod(0, 0) === 0 && lod(1, 1) === 1 && lod(3, 3) === 2, `open: section LODs by distance (${lod(0, 0)}, ${lod(1, 1)}, ${lod(3, 3)})`);
  // a crater on a seam rebuilds exactly the 2 touching heightfields
  game.hfCreated.length = 0;
  const before = t.sections.map((s) => s.collider);
  t.crater(0, -96, 3, 1.2);           // x = 0 is the seam between section columns 1 and 2; z -96 = middle of row 0
  t.update();
  const rebuilt = t.sections.filter((s, k) => s.collider !== before[k]).map((s) => `${s.sx},${s.sz}`);
  ok(game.hfCreated.length === 2 && rebuilt.join(' ') === '1,0 2,0', `open: seam crater rebuilds exactly 2 heightfields (${game.hfCreated.length}: ${rebuilt.join(' ')})`);
  ph.step(1 / 72);
  let cw = 0;
  for (let k = 0; k < 200; k++) {
    const x = (Math.random() - 0.5) * 9, z = -96 + (Math.random() - 0.5) * 9, y = rayY(ph, x, z);
    if (y !== null) cw = Math.max(cw, Math.abs(y - t.heightAt(x, z)));
  }
  ok(cw < 1e-3, `open: crater surface = ray across the seam (worst ${(cw * 1000).toFixed(3)} mm)`);
  // a crater inside one section rebuilds 1; a crater on a 4-section corner rebuilds 4
  game.hfCreated.length = 0;
  t.crater(-96, 32, 2, 0.5); t.update();
  ok(game.hfCreated.length === 1, `open: interior crater rebuilds 1 heightfield (${game.hfCreated.length})`);
  game.hfCreated.length = 0;
  t.crater(64, 64, 2, 0.5); t.update();
  ok(game.hfCreated.length === 4, `open: corner crater rebuilds 4 heightfields (${game.hfCreated.length})`);
  // state-only paint rebuilds nothing
  game.hfCreated.length = 0;
  t.paint(10, 10, 3, 'scorch', 1); t.update();
  ok(game.hfCreated.length === 0, 'open: paint rebuilds no heightfield');
  // an edit that moves no vertex (outside the window, or between vertices) rebuilds nothing in a multi-section window
  game.hfCreated.length = 0;
  t.crater(64, 220, 3, 1.5); t.raise(-300, 0, 4, 1); t.trench(200, 200, 210, 200, 1, 1); t.crater(10.5, 10.5, 0.3, 1); t.update();
  ok(game.hfCreated.length === 0, `open: edits that move no vertex rebuild no heightfield (${game.hfCreated.length})`);
  // base-height provider outside the window; null answer keeps the edge clamp
  const edge = t.heightAt(200, 0);
  t.setBaseHeightProvider((x, z) => (x > 300 ? null : 7.25 + z * 0));
  ok(t.heightAt(200, 0) === 7.25 && t.isWater(200, 0) === false && t.heightAt(0, 0) === t.heightAt(0, 0), 'open: provider answers outside the window');
  ok(t.heightAt(400, 0) === edge, 'open: provider null -> edge clamp');
  const nrm = t.normalAt(200, 0, new THREE.Vector3());
  ok(Math.abs(nrm.y - 1) < 1e-6, 'open: normalAt uses the provider');
  t.setBaseHeightProvider(null);
  ok(t.heightAt(200, 0) === edge, 'open: provider removed');
  // bounds walls with their inner face at +-512
  const walls = [];
  ph.world.forEachCollider((c) => { if (ph.ownerOf(c)?.kind === 'bounds') walls.push(c); });
  const wx = walls.map((c) => Math.abs(c.translation().x) + Math.abs(c.translation().z));
  ok(walls.length === 4 && wx.every((v) => Math.abs(v - 513) < 1e-6), `open bounds walls at +-513 (${wx.join(',')})`);
  // inert window controls
  t.setAnchor(10, 20); t.follow({}); t.pin(1, 2); t.unpin();
  ok(t.recenter(200, 0) === false && t.ox === -128, 'open: recenter is inert while shiftAt stays unimplemented');
  let shifted = 0; t.onShift(() => shifted++);
  ok(t.shiftListeners.length === 1 && shifted === 0, 'onShift registers without firing');
}
applyWorldProfile('classic');

// ------------------------------------------------------------------ shiftArray
{
  const N = 257;
  const pat = (ix, iz, c) => ((ix * 7 + iz * 131 + c * 17) % 1000) + 1;
  for (const stride of [1, 3]) {
    let bad = 0, cases = 0;
    for (const dix of [-64, 0, 64]) for (const diz of [-64, 0, 64]) {
      const a = new Float32Array(N * N * stride);
      for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) for (let c = 0; c < stride; c++) a[(iz * N + ix) * stride + c] = pat(ix, iz, c);
      Terrain.shiftArray(a, N, stride, dix, diz, -5);
      cases++;
      for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) for (let c = 0; c < stride; c++) {
        const sx = ix + dix, sz = iz + diz;
        const want = sx >= 0 && sx < N && sz >= 0 && sz < N ? pat(sx, sz, c) : -5;
        if (a[(iz * N + ix) * stride + c] !== want) bad++;
      }
    }
    ok(bad === 0, `shiftArray stride ${stride}: ${cases} shifts in {-64, 0, 64}^2 correct (${bad} bad cells)`);
  }
  // small shifts and a full-window shift on a Uint8Array
  const n = 9, u = new Uint8Array(n * n);
  for (let i = 0; i < n * n; i++) u[i] = i + 1;
  Terrain.shiftArray(u, n, 1, 1, -1, 0);
  let bad = 0;
  for (let iz = 0; iz < n; iz++) for (let ix = 0; ix < n; ix++) {
    const sx = ix + 1, sz = iz - 1, want = sx < n && sz >= 0 ? sz * n + sx + 1 : 0;
    if (u[iz * n + ix] !== want) bad++;
  }
  ok(bad === 0, 'shiftArray (1, -1) on a Uint8Array');
  Terrain.shiftArray(u, n, 1, n, 0, 3);
  ok(u.every((v) => v === 3), 'shiftArray beyond the window fills everything');
}

console.log(`${fails ? 'FAIL' : 'PASS'} terrain-window: ${passes} passed, ${fails} failed (${(performance.now() - t0).toFixed(0)} ms)`);
process.exit(fails ? 1 : 0);
