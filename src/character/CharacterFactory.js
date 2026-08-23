// ============================================================
// キャラクター組み立て
//   リグ + 各パーツのスキンドメッシュ + マテリアル + 揺れ骨 + 武器
// ============================================================
import * as THREE from 'three';
import { Rig, SKELETON_DEF, SpringChain, SpringSystem } from './Rig.js';
import {
  BODY, buildHead, buildEars, buildNeck, buildTorso, buildArm, buildHand,
  buildLeg, buildFoot, buildEyes, buildHair,
} from './Body.js';
import { buildJuban, buildJinbaori, buildObi, buildHakama, buildWraps, buildTasuki } from './Outfit.js';
import { mergeGeos } from './MeshLab.js';
import { faceMaps, irisMap } from './FaceArt.js';
import { skinMaps, hairMaps, silkMaps, twillMaps, leatherMaps, metalMaps } from '../gfx/Textures.js';
import { clamp01, lerp } from '../core/util.js';

/** キャラクター定義のプリセット */
export const CHAR_PRESETS = {
  // 主人公: 鷹倉 玄 (たかくら げん) — 20代半ば、黒髪の高い束ね髪、隻眼の傷
  gen: {
    body: 'hero',
    skin: { hue: 27, sat: 34, light: 68 },
    face: {
      browColor: '#100b0e', browThick: 1.05, browAngle: -0.16, browLen: 1.04,
      lashStrength: 1.0, lipTone: '#9c5658', lipStrength: 0.42,
      scar: 0.75, stubble: 0.0, sharp: 1.15, eyeSocket: 1.0, seed: 5,
    },
    iris: { color: '#2f2419', ring: '#0a0806', pupil: 0.30 },
    hair: { base: '#0f0c0e', hi: '#3d3036', ponytail: true, tailLen: 1.0, seed: 7 },
    outfit: {
      juban: { color: '#14161c', pattern: 'none' },
      coat: { color: '#1b1f28', accent: 'rgba(198,168,108,0.22)', pattern: 'asanoha', patScale: 5 },
      obi: { color: '#5c1418', accent: 'rgba(230,200,150,0.16)', pattern: 'seigaiha', patScale: 7 },
      hakama: { color: '#0d0f14' },
      wraps: { color: '#23262e' },
      tasuki: false,
    },
    katana: { hamon: 'notare', ito: '#101418', lacquer: '#07080b', fittingColor: '#8a7444' },
    height: 1.0,
  },
};

function stdMat(maps, extra = {}) {
  return new THREE.MeshStandardMaterial({
    map: maps.map ?? null,
    normalMap: maps.normalMap ?? null,
    roughnessMap: maps.roughnessMap ?? null,
    metalnessMap: maps.metalnessMap ?? null,
    ...extra,
  });
}

/**
 * キャラクターを構築する。
 * @returns {{root, rig, springs, meshes, materials, parts, dispose}}
 */
export function createCharacter(def, opts = {}) {
  const { envIntensity = 1.0, quality = 'mid', castShadow = true } = opts;
  const cfg = { ...BODY[def.body ?? 'hero'] };
  if (def.bodyOverride) Object.assign(cfg, def.bodyOverride);
  const rig = new Rig(SKELETON_DEF, 1);
  const root = new THREE.Group();
  root.name = def.name ?? 'character';
  root.add(rig.root);

  const meshes = {};
  const materials = {};
  const all = [];

  const mkSkinned = (geo, mat, name) => {
    if (!geo || geo.attributes.position.count === 0) return null;
    const m = new THREE.SkinnedMesh(geo, mat);
    m.name = name;
    m.castShadow = castShadow;
    m.receiveShadow = true;
    m.frustumCulled = false;
    root.add(m);
    m.bind(rig.skeleton, new THREE.Matrix4());
    meshes[name] = m;
    all.push(m);
    return m;
  };

  // ── 肌 ──
  const sk = skinMaps({ hue: def.skin?.hue ?? 26, sat: def.skin?.sat ?? 36, light: def.skin?.light ?? 67, seed: def.skinSeed ?? 11 });
  for (const t of Object.values(sk)) { t.repeat.set(5, 5); t.needsUpdate = true; }
  materials.skin = stdMat(sk, {
    roughness: 0.62, metalness: 0.0, envMapIntensity: envIntensity * 0.55,
    normalScale: new THREE.Vector2(0.42, 0.42),
  });
  // ── 顔 ──
  const fm = faceMaps({ skin: def.skin ?? { hue: 26, sat: 36, light: 67 }, ...(def.face ?? {}) });
  materials.face = stdMat(fm, {
    roughness: 0.58, metalness: 0.0, envMapIntensity: envIntensity * 0.55,
    normalScale: new THREE.Vector2(0.55, 0.55),
  });

  const skinParts = [];
  skinParts.push(buildTorso(rig, cfg, { inflate: -0.004 }));   // 衣装の隙間から覗く素体
  skinParts.push(buildNeck(rig, cfg));
  skinParts.push(buildArm(rig, cfg, 1, { from: 'elbow' }));
  skinParts.push(buildArm(rig, cfg, -1, { from: 'elbow' }));
  skinParts.push(buildHand(rig, cfg, 1));
  skinParts.push(buildHand(rig, cfg, -1));
  if (def.bareLegs) { skinParts.push(buildLeg(rig, cfg, 1)); skinParts.push(buildLeg(rig, cfg, -1)); }
  skinParts.push(buildEars(rig, cfg));
  mkSkinned(mergeGeos(skinParts), materials.skin, 'skin');

  mkSkinned(buildHead(rig, cfg), materials.face, 'head');

  // ── 目 ──
  const eyeGeo = buildEyes(rig, cfg);
  materials.eye = new THREE.MeshStandardMaterial({
    map: irisMap(def.iris ?? {}), roughness: 0.09, metalness: 0.0,
    envMapIntensity: envIntensity * 2.2,
  });
  mkSkinned(eyeGeo.eyes, materials.eye, 'eyes');
  mkSkinned(eyeGeo.lids, materials.face, 'lids');

  // ── 髪 ──
  const hm = hairMaps({ base: def.hair?.base ?? '#141013', hi: def.hair?.hi ?? '#3d3036', seed: def.hair?.seed ?? 7 });
  // カード用 (アルファ抜き)
  materials.hair = new THREE.MeshStandardMaterial({
    map: hm.map, alphaMap: hm.alphaMap, normalMap: hm.normalMap,
    transparent: true, alphaTest: 0.30, depthWrite: true,
    side: THREE.DoubleSide, roughness: 0.74, metalness: 0.0,
    envMapIntensity: envIntensity * 0.28,
  });
  // 頭皮用 (不透明)
  materials.hairCap = new THREE.MeshStandardMaterial({
    map: hm.map, normalMap: hm.normalMap, alphaMap: hm.capAlphaMap,
    transparent: true, alphaTest: 0.38, depthWrite: true,
    side: THREE.FrontSide, roughness: 0.74, metalness: 0.0,
    envMapIntensity: envIntensity * 0.28,
  });
  const hairGeo = buildHair(rig, { ...cfg, ...(def.hair ?? {}) });
  mkSkinned(hairGeo.cap, materials.hairCap, 'hairCap');
  mkSkinned(hairGeo.cards, materials.hair, 'hair');

  // ── 衣装 ──
  const oc = def.outfit ?? {};
  if (oc.juban !== false) {
    const t = oc.juban?.pattern && oc.juban.pattern !== 'none'
      ? silkMaps({ color: oc.juban.color ?? '#14161c', pattern: oc.juban.pattern, accent: oc.juban.accent, patScale: oc.juban.patScale ?? 10 })
      : twillMaps({ color: oc.juban?.color ?? '#14161c', ribs: 120, seed: 41 });
    materials.juban = stdMat(t, { roughness: 0.80, metalness: 0.0, envMapIntensity: envIntensity * 0.35, normalScale: new THREE.Vector2(0.8, 0.8) });
    mkSkinned(buildJuban(rig, cfg, oc.jubanShape ?? {}), materials.juban, 'juban');
  }
  if (oc.coat !== false) {
    const t = silkMaps({
      color: oc.coat?.color ?? '#1c2029', accent: oc.coat?.accent ?? 'rgba(200,170,110,0.20)',
      pattern: oc.coat?.pattern ?? 'asanoha', patScale: oc.coat?.patScale ?? 5, seed: 21,
    });
    materials.coat = stdMat(t, {
      roughness: 0.66, metalness: 0.0, envMapIntensity: envIntensity * 0.5,
      side: THREE.DoubleSide, normalScale: new THREE.Vector2(0.9, 0.9),
    });
    mkSkinned(buildJinbaori(rig, cfg, oc.coatShape ?? {}), materials.coat, 'coat');
  }
  if (oc.obi !== false) {
    const t = silkMaps({
      color: oc.obi?.color ?? '#5c1418', accent: oc.obi?.accent ?? 'rgba(230,200,150,0.18)',
      pattern: oc.obi?.pattern ?? 'seigaiha', patScale: oc.obi?.patScale ?? 12, seed: 29,
    });
    materials.obi = stdMat(t, { roughness: 0.58, metalness: 0.0, envMapIntensity: envIntensity * 0.6, side: THREE.DoubleSide });
    mkSkinned(buildObi(rig, cfg, oc.obiShape ?? {}), materials.obi, 'obi');
  }
  if (oc.hakama !== false) {
    const t = twillMaps({ color: oc.hakama?.color ?? '#0d0f14', seed: 33, ribs: 88 });
    materials.hakama = stdMat(t, { roughness: 0.86, metalness: 0.0, envMapIntensity: envIntensity * 0.3, side: THREE.DoubleSide, normalScale: new THREE.Vector2(1.0, 1.0) });
    mkSkinned(buildHakama(rig, cfg, oc.hakamaShape ?? {}), materials.hakama, 'hakama');
  }
  if (oc.wraps !== false) {
    const t = twillMaps({ color: oc.wraps?.color ?? '#23262e', seed: 55, ribs: 150, contrast: 0.34 });
    materials.wraps = stdMat(t, { roughness: 0.88, metalness: 0.0, envMapIntensity: envIntensity * 0.3 });
    mkSkinned(buildWraps(rig, cfg, oc.wrapsShape ?? {}), materials.wraps, 'wraps');
  }
  if (oc.tasuki) {
    materials.tasuki = stdMat(twillMaps({ color: oc.tasuki.color ?? '#c8b48a', seed: 77 }), { roughness: 0.8, side: THREE.DoubleSide });
    mkSkinned(buildTasuki(rig, cfg, {}), materials.tasuki, 'tasuki');
  }
  // ── 足袋 ──
  {
    const t = twillMaps({ color: def.tabiColor ?? '#191c22', seed: 61, ribs: 120 });
    materials.tabi = stdMat(t, { roughness: 0.84, metalness: 0.0, envMapIntensity: envIntensity * 0.3 });
    mkSkinned(mergeGeos([buildFoot(rig, cfg, 1), buildFoot(rig, cfg, -1)]), materials.tabi, 'feet');
  }

  // ── 揺れ骨 ──
  const springs = new SpringSystem();
  springs.add(new SpringChain(rig, ['hairRoot', 'hair1', 'hair2', 'hair3'], {
    stiffness: 34, damping: 5.4, gravity: -2.2, maxAngle: 1.35, inertia: 0.05, tipLength: 0.1,
  }));
  springs.add(new SpringChain(rig, ['bangL', 'bangL2'], { stiffness: 60, damping: 8, gravity: -0.9, maxAngle: 0.5, inertia: 0.02, tipLength: 0.06 }));
  springs.add(new SpringChain(rig, ['bangR', 'bangR2'], { stiffness: 60, damping: 8, gravity: -0.9, maxAngle: 0.5, inertia: 0.02, tipLength: 0.06 }));
  for (const k of ['coatFL', 'coatFR', 'coatBL', 'coatBR']) {
    springs.add(new SpringChain(rig, [k, k + '2'], {
      stiffness: 26, damping: 4.6, gravity: -3.4, maxAngle: 1.0, inertia: 0.045, windScale: 1.5, tipLength: 0.24,
    }));
  }
  springs.add(new SpringChain(rig, ['obiKnot'], { stiffness: 40, damping: 6, gravity: -1.2, maxAngle: 0.45, inertia: 0.02, tipLength: 0.12 }));

  // ── アタッチ用ノード ──
  const weaponSocket = new THREE.Group();
  weaponSocket.name = 'weaponSocket';
  rig.bone('weaponR').add(weaponSocket);
  const sayaSocket = new THREE.Group();
  sayaSocket.name = 'sayaSocket';
  rig.bone('saya').add(sayaSocket);

  const dispose = () => {
    for (const m of all) { m.geometry.dispose(); }
    for (const mt of Object.values(materials)) mt.dispose?.();
  };

  return { root, rig, cfg, springs, meshes, materials, weaponSocket, sayaSocket, dispose, def };
}

/** 全マテリアルに環境マップを設定 */
export function applyEnv(character, envMap) {
  for (const m of Object.values(character.materials)) {
    if (m && 'envMap' in m) { m.envMap = envMap; m.needsUpdate = true; }
  }
}
