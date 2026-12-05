// Avatar materials. Every tier uses MeshLambertMaterial (lit by the world's hemisphere + directional light, no extra
// lights, no shadows) extended in onBeforeCompile with:
//   - wrap lighting + a reddish terminator (cheap subsurface look for skin), soft sun specular and a sky-coloured rim,
//   - glossy eyes: tight sun highlight + a fixed view-space catch light (the corneal highlight),
//   - straight-alpha recovery for the premultiplied hair / LOD atlases (no dark fringes), alpha test (+ coverage),
//   - per-avatar uniforms: sever planes (bind space, one per limb chain), tint, dither fade (dissolve).
// 'high' adds the cloth normal map and stronger speculars; 'low' drops specular and rim.
import * as THREE from 'three';

const WRAP_LIGHT = THREE.ShaderChunk.lights_lambert_pars_fragment.replace(
  /float dotNL = saturate\( dot\( geometryNormal, directLight\.direction \) \);\s*vec3 irradiance = dotNL \* directLight\.color;/,
  `float avNdl = dot( geometryNormal, directLight.direction );
	float dotNL = saturate( ( avNdl + uShade.x ) / ( 1.0 + uShade.x ) );
	vec3 irradiance = dotNL * directLight.color;
	irradiance += directLight.color * uSss * ( smoothstep( -0.5, 0.15, avNdl ) * ( 1.0 - smoothstep( 0.05, 0.75, avNdl ) ) );`,
);
if (!WRAP_LIGHT.includes('avNdl')) console.warn('[avatars] lambert chunk changed: wrap lighting patch not applied');

const VERT_PARS = `
attribute float _part;
uniform vec4 uCut[5];
varying float vCut;
`;
// chains: 0 left arm (parts 5..7), 1 right arm (8..10), 2 left leg (11..13), 3 right leg (14..16), 4 head + neck (0..1)
const VERT_MAIN = `
{
	float avP = _part + 0.5;
	int avC = avP < 2.0 ? 4 : avP < 5.0 ? -1 : avP < 8.0 ? 0 : avP < 11.0 ? 1 : avP < 14.0 ? 2 : 3;
	vCut = -1.0;
	if ( avC >= 0 ) { vec4 avPl = uCut[ avC ]; vCut = dot( avPl.xyz, position ) + avPl.w; }
}
`;
const FRAG_PARS = `
uniform vec4 uTint;
uniform float uFade;
uniform vec4 uShade;     // x wrap, y specular strength, z gloss exponent, w rim strength
uniform vec3 uSss;
uniform vec4 uEye;       // x catch-light strength, y eye region (u <) limit, z gloss outside the eye region, w unused
varying float vCut;
float avHash( vec2 p ) { return fract( sin( dot( p, vec2( 12.9898, 78.233 ) ) ) * 43758.5453 ); }
`;
const FRAG_DISCARD = `
if ( vCut > 0.0 ) discard;
if ( uFade < 0.999 && avHash( floor( gl_FragCoord.xy ) ) > uFade ) discard;
`;
const FRAG_UNPREMULT = `
#ifdef AV_PREMULT
	diffuseColor.rgb /= max( sampledDiffuseColor.a, 0.02 );
#endif
`;
const FRAG_LIGHT = `
{
	vec3 avV = normalize( vViewPosition );
	float avNV = saturate( dot( normal, avV ) );
	float avF = pow( 1.0 - avNV, 3.0 );
	#ifdef AV_EYE
		float avEye = vMapUv.x < uEye.y ? 1.0 : uEye.z;
		vec3 avKey = normalize( vec3( 0.32, 0.5, 0.8 ) );
		vec3 avH0 = normalize( avKey + avV );
		float avCatch = pow( saturate( dot( normal, avH0 ) ), 220.0 ) * uEye.x * avEye;
		outgoingLight += vec3( avCatch ) * ( 0.35 + irradiance );
		outgoingLight += irradiance * avF * 0.35 * avEye;
	#endif
	#if NUM_DIR_LIGHTS > 0
	if ( uShade.y > 0.0 ) {
		vec3 avL = directionalLights[ 0 ].direction;
		float avNL = saturate( dot( normal, avL ) );
		vec3 avH = normalize( avL + avV );
		float avS = pow( saturate( dot( normal, avH ) ), uShade.z ) * avNL * ( 0.45 + 0.55 * avF );
		outgoingLight += directionalLights[ 0 ].color * avS * uShade.y;
	}
	#endif
	outgoingLight += irradiance * avF * uShade.w * ( 0.2 + diffuseColor.rgb );
	outgoingLight = mix( outgoingLight, uTint.rgb, uTint.a );
}
`;

/** Per-avatar uniform objects shared by all of its materials. */
export function avatarUniforms() {
  const cut = [];
  for (let i = 0; i < 5; i++) cut.push(new THREE.Vector4(0, 0, 0, -1));
  return { uCut: { value: cut }, uTint: { value: new THREE.Vector4(1, 0, 0, 0) }, uFade: { value: 1 } };
}

function patch(mat, shared, o) {
  const local = {
    uShade: { value: new THREE.Vector4(o.wrap ?? 0.3, o.spec ?? 0, o.gloss ?? 24, o.rim ?? 0) },
    uSss: { value: new THREE.Color(o.sss ?? 0x000000) },
    uEye: { value: new THREE.Vector4(o.catchLight ?? 0, o.eyeU ?? 0.5, o.wet ?? 0.3, 0) },
  };
  mat.userData.av = local;
  const defs = (o.eye ? '#define AV_EYE\n' : '') + (o.premult ? '#define AV_PREMULT\n' : '');
  mat.onBeforeCompile = (sh) => {
    sh.uniforms.uCut = shared.uCut; sh.uniforms.uTint = shared.uTint; sh.uniforms.uFade = shared.uFade;
    sh.uniforms.uShade = local.uShade; sh.uniforms.uSss = local.uSss; sh.uniforms.uEye = local.uEye;
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', `#include <common>\n${VERT_PARS}`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>\n${VERT_MAIN}`);
    sh.fragmentShader = defs + sh.fragmentShader
      .replace('#include <common>', `#include <common>\n${FRAG_PARS}`)
      .replace('#include <lights_lambert_pars_fragment>', WRAP_LIGHT)
      .replace('#include <clipping_planes_fragment>', `#include <clipping_planes_fragment>\n${FRAG_DISCARD}`)
      .replace('#include <map_fragment>', `#include <map_fragment>\n${FRAG_UNPREMULT}`)
      .replace('#include <envmap_fragment>', `#include <envmap_fragment>\n${FRAG_LIGHT}`);
  };
  mat.customProgramCacheKey = () => `av1|${o.eye ? 1 : 0}|${o.premult ? 1 : 0}`;
  return mat;
}

/**
 * Materials of one avatar. kind: 'skin' | 'cloth' | 'face' | 'hair' | 'lod'. `tex` are the asset's textures.
 */
export function makeMaterial(kind, tex, tier, shared, a2c) {
  const high = tier === 'high', low = tier === 'low';
  const q = low ? 0 : 1;
  switch (kind) {
    case 'skin':
      return patch(new THREE.MeshLambertMaterial({ map: tex.skin, name: 'av-skin' }), shared,
        { wrap: 0.42, sss: new THREE.Color(0.2, 0.045, 0.02), spec: q * (high ? 0.16 : 0.12), gloss: 22, rim: q * 0.3 });
    case 'cloth': {
      const m = new THREE.MeshLambertMaterial({ map: tex.cloth, side: THREE.DoubleSide, name: 'av-cloth' });
      if (high && tex.clothN) { m.normalMap = tex.clothN; m.normalScale = new THREE.Vector2(0.7, 0.7); }
      return patch(m, shared, { wrap: 0.25, spec: q * 0.03, gloss: 9, rim: q * 0.22 });
    }
    case 'face':
      return patch(new THREE.MeshLambertMaterial({ map: tex.face, name: 'av-face' }), shared,
        { wrap: 0.5, spec: 0.5, gloss: 160, rim: 0, eye: true, catchLight: low ? 0.6 : 0.9, eyeU: 0.5, wet: 0.3 });
    case 'hair': {
      const m = new THREE.MeshLambertMaterial({ map: tex.hair, side: THREE.DoubleSide, alphaTest: 0.42, name: 'av-hair' });
      m.alphaToCoverage = !!a2c;
      return patch(m, shared, { wrap: 0.5, spec: q * 0.1, gloss: 14, rim: q * 0.25, premult: true });
    }
    default: {
      const m = new THREE.MeshLambertMaterial({ map: tex.lod, side: THREE.DoubleSide, alphaTest: 0.45, name: 'av-lod' });
      return patch(m, shared, { wrap: 0.4, sss: new THREE.Color(0.06, 0.015, 0.008), spec: 0, rim: q * 0.2, premult: true });
    }
  }
}

/** Plain (unskinned, world-space) materials for baked pieces: same textures, simple lighting. */
export function makePieceMaterials(asset, lod0) {
  const t = asset.tex;
  const fix = (m) => {
    m.onBeforeCompile = (sh) => { sh.fragmentShader = sh.fragmentShader.replace('#include <map_fragment>', '#include <map_fragment>\n\tdiffuseColor.rgb /= max( sampledDiffuseColor.a, 0.02 );'); };
    m.customProgramCacheKey = () => 'av-piece-premult';
    return m;
  };
  if (lod0) {
    return [
      new THREE.MeshLambertMaterial({ map: t.skin, name: 'av-piece-skin' }),
      new THREE.MeshLambertMaterial({ map: t.cloth, side: THREE.DoubleSide, name: 'av-piece-cloth' }),
      new THREE.MeshLambertMaterial({ map: t.face, name: 'av-piece-face' }),
      fix(new THREE.MeshLambertMaterial({ map: t.hair, side: THREE.DoubleSide, alphaTest: 0.42, name: 'av-piece-hair' })),
    ];
  }
  return [fix(new THREE.MeshLambertMaterial({ map: t.lod, side: THREE.DoubleSide, alphaTest: 0.45, name: 'av-piece-lod' }))];
}

let _stump = null;
/** Shared material of stump caps (vertex colours: dark flesh rim, lighter core). */
export function stumpMaterial() {
  if (!_stump) _stump = new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide, name: 'av-stump' });
  return _stump;
}

let _ph = null;
/** Shared material of the placeholder silhouette shown while a preset loads. */
export function placeholderMaterial() {
  if (!_ph) _ph = new THREE.MeshLambertMaterial({ color: 0x4a4f5c, transparent: true, opacity: 0.72, name: 'av-placeholder' });
  return _ph;
}
