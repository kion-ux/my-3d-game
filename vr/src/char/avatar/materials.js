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
varying vec3 vBind;          // gore G6: bind-space position (wounds)
flat varying float vPart;
#ifdef AV_MOUTH
attribute float _mouth;
varying float vMouth;
#endif
`;
// chains: 0 left arm (parts 5..7), 1 right arm (8..10), 2 left leg (11..13), 3 right leg (14..16), 4 head + neck (0..1)
const VERT_MAIN = `
{
	float avP = _part + 0.5;
	int avC = avP < 2.0 ? 4 : avP < 5.0 ? -1 : avP < 8.0 ? 0 : avP < 11.0 ? 1 : avP < 14.0 ? 2 : 3;
	vCut = -1.0;
	vBind = position; vPart = floor( avP );
	if ( avC >= 0 ) { vec4 avPl = uCut[ avC ]; vCut = dot( avPl.xyz, position ) + avPl.w; }
	#ifdef AV_MOUTH
	vMouth = _mouth;
	#endif
}
`;
// gore G6: wounds on living bodies (src/gore/wounds.js). 6 slots per avatar, bind space (fixed to the bones):
//   A = xyz centre, w radius (m); B = xyz slash axis (unit), w = kind + 8 * part mask (17-bit, parts it may print on);
//   C = x age (s), y strength 0..1, z half length (m), w seed; D = xyz outward surface normal (bind space).
// The distance ignores up to 7 cm along the normal (1.5 cm inward): loose garments and skin lie off the part capsules.
// Kinds: 0 slash, 1 stab, 2 burn, 3 bruise, 4 smear. Cloth (AV_CLOTH): a dark wet stain instead (burn: scorched).
const WOUND_PARS = `
#ifdef AV_WOUND
uniform int uWoundN;
uniform vec4 uWoundA[ 6 ];
uniform vec4 uWoundB[ 6 ];
uniform vec4 uWoundC[ 6 ];
uniform vec4 uWoundD[ 6 ];
float avWHash( vec2 p ) { return fract( sin( dot( p, vec2( 127.1, 311.7 ) ) ) * 43758.5453 ); }
float avWNoise( vec2 p ) {
	vec2 i = floor( p ), f = fract( p );
	f = f * f * ( 3.0 - 2.0 * f );
	return mix( mix( avWHash( i ), avWHash( i + vec2( 1.0, 0.0 ) ), f.x ), mix( avWHash( i + vec2( 0.0, 1.0 ) ), avWHash( i + vec2( 1.0, 1.0 ) ), f.x ), f.y );
}
#endif
`;
const WOUND_FRAG = `
#ifdef AV_WOUND
if ( uWoundN > 0 ) {
	vec2 avWP = vec2( vBind.x + vBind.z * 0.71, vBind.y - vBind.z * 0.37 );
	float avWn = avWNoise( avWP * 140.0 ) * 0.65 + avWNoise( avWP * 420.0 ) * 0.35;
	for ( int i = 0; i < 6; i++ ) {
		if ( i >= uWoundN ) break;
		vec4 wA = uWoundA[ i ];
		vec4 wB = uWoundB[ i ];
		vec4 wC = uWoundC[ i ];
		vec3 wN = uWoundD[ i ].xyz;
		float wK = floor( mod( wB.w, 8.0 ) + 0.5 );
		float wMask = floor( wB.w / 8.0 + 0.01 );
		if ( mod( floor( wMask / exp2( vPart ) + 0.01 ), 2.0 ) < 0.5 ) continue;
		vec3 wd = vBind - wA.xyz;
		float wReach = wA.w + wC.z + 0.22;
		if ( dot( wd, wd ) > wReach * wReach ) continue;
		float wH = dot( wd, wN );
		if ( wH < -0.05 ) continue;                     // the far side of the limb / body
		wd -= wN * clamp( wH, -0.015, 0.07 );
		float wT = clamp( dot( wd, wB.xyz ), -wC.z, wC.z );
		float wDist = length( wd - wB.xyz * wT );
		float wS = wC.y;
		float wBlood = 0.0;
		// trickle (slash, stab): runs down bind -Y from the wound, grows to 0.12 m in 6 s, on the wound's side only
		float wRun = 0.0;
		if ( wK < 1.5 && wS > 0.2 ) {
			vec3 wo = wA.xyz + ( wK < 0.5 ? wB.xyz * ( wB.y < 0.0 ? wC.z : -wC.z ) * 0.6 : vec3( 0.0 ) );
			vec3 wr = vBind - wo;
			float wL = 0.12 * clamp( wC.x / 6.0, 0.0, 1.0 ) * wS;
			float wy = -wr.y;
			vec2 wNh = normalize( wN.xz + vec2( 1e-4, 0.0 ) );
			wr -= wN * clamp( dot( wr, wN ), -0.015, 0.07 );
			if ( wy > 0.0 && wy < wL ) {
				float wx = abs( dot( wr.xz, vec2( -wNh.y, wNh.x ) ) + sin( wy * 70.0 + wC.w * 5.0 ) * 0.0025 ) + abs( dot( wr.xz, wNh ) ) * 0.3;
				float ww = 0.0032 * ( 1.0 - 0.55 * wy / max( wL, 1e-4 ) );
				wRun = smoothstep( ww, ww * 0.35, wx );
			}
		}
		#ifdef AV_CLOTH
			float wSt = 0.0;
			if ( wK < 0.5 ) wSt = smoothstep( wA.w * 2.6, wA.w * 1.2, wDist + ( avWn - 0.5 ) * wA.w * 1.4 );
			else if ( wK < 1.5 || wK > 3.5 ) wSt = smoothstep( wA.w * 1.5, wA.w * 0.6, wDist + ( avWn - 0.5 ) * wA.w * 0.8 );
			else if ( wK < 2.5 ) {
				float wE = wDist / max( wA.w, 1e-4 ) + ( avWn - 0.5 ) * 0.45;
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.07, 0.05, 0.04 ), smoothstep( 1.0, 0.7, wE ) * 0.85 * wS );
			}
			wSt = max( wSt, wRun * 0.8 ) * wS;
			// torn edge of a slash: 1-pixel noise line along the cut
			if ( wK < 0.5 ) wSt = max( wSt, step( 0.55, avWn ) * smoothstep( wA.w * 0.5, wA.w * 0.2, wDist ) * wS );
			diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.17, 0.02, 0.02 ), wSt * 0.7 );
			avWet = max( avWet, wSt * 0.5 * clamp( 1.0 - wC.x / 10.0, 0.0, 1.0 ) );
		#else
			if ( wK < 0.5 ) {
				// slash: dark core and a red lip, tapering to the ends, slightly jagged
				float wTap = wC.z > 0.0 ? sqrt( max( 0.0, 1.0 - ( wT / wC.z ) * ( wT / wC.z ) ) ) : 1.0;
				float wLip = wA.w * ( 0.35 + 0.65 * wTap );
				float wCore = wLip * 0.32;
				float wJ = wDist + ( avWn - 0.5 ) * wLip * 0.5;
				float mLip = smoothstep( wLip, wLip * 0.45, wJ );
				float mCore = smoothstep( wCore, wCore * 0.4, wDist );
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.48, 0.05, 0.04 ), mLip * 0.92 * wS );
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.235, 0.024, 0.024 ), mCore * wS );
				// a faint bruised halo around the lip
				diffuseColor.rgb *= 1.0 - 0.18 * smoothstep( wLip * 3.0, wLip, wDist ) * wS;
				wBlood = max( mLip, wRun );
			} else if ( wK < 1.5 ) {
				// stab: dark puncture with a red halo
				float wJ = wDist + ( avWn - 0.5 ) * wA.w * 0.3;
				float mHalo = smoothstep( wA.w, wA.w * 0.45, wJ );
				float mHole = smoothstep( wA.w * 0.44, wA.w * 0.3, wDist );
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.42, 0.045, 0.04 ), mHalo * 0.85 * wS );
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.13, 0.012, 0.012 ), mHole * wS );
				wBlood = max( mHalo, wRun );
			} else if ( wK < 2.5 ) {
				// burn: charred centre, inflamed rim, noise-broken edge
				float wE = wDist / max( wA.w, 1e-4 ) + ( avWn - 0.5 ) * 0.5;
				float wIn = clamp( wC.x / 0.3, 0.0, 1.0 ) * wS;
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.54, 0.19, 0.125 ), smoothstep( 1.05, 0.7, wE ) * 0.75 * wIn );
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.10, 0.07, 0.063 ), smoothstep( 0.62, 0.42, wE ) * 0.95 * wIn );
				avWet = max( avWet, smoothstep( 0.8, 0.62, wE ) * smoothstep( 0.42, 0.6, wE ) * 0.35 * wIn );
			} else if ( wK < 3.5 ) {
				// bruise: purple hue shift, fades in over 1.5 s
				float wB2 = smoothstep( wA.w, wA.w * 0.25, wDist + ( avWn - 0.5 ) * wA.w * 0.35 ) * clamp( wC.x / 1.5, 0.0, 1.0 ) * wS;
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.353, 0.227, 0.416 ) * ( 0.6 + 0.5 * dot( diffuseColor.rgb, vec3( 0.33 ) ) ), wB2 * 0.45 );
			} else {
				// smear: a noisy film of blood
				float wF = smoothstep( wA.w, wA.w * 0.4, wDist + ( avWn - 0.5 ) * wA.w * 0.9 ) * wS;
				diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.36, 0.03, 0.03 ), wF * 0.68 );
				wBlood = wF * 0.8;
			}
			diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.33, 0.025, 0.022 ), wRun * 0.85 * wS );
			avWet = max( avWet, wBlood * wS * clamp( 1.0 - wC.x / 10.0, 0.0, 1.0 ) );
		#endif
	}
}
#endif
`;
const FRAG_PARS = `
uniform vec4 uTint;
uniform float uFade;
uniform vec4 uShade;     // x wrap, y specular strength, z gloss exponent, w rim strength
uniform vec3 uSss;
uniform vec4 uEye;       // x catch-light strength, y eye region (u <) limit, z gloss outside the eye region, w unused
varying float vCut;
varying vec3 vBind;
flat varying float vPart;
#ifdef AV_MOUTH
varying float vMouth;
#endif
${WOUND_PARS}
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
float avLit = 1.0;
float avWet = 0.0;
${WOUND_FRAG}
#ifdef AV_MOUTH
	avLit = 1.0 - vMouth;                          // mouth interior: occluded from sky and sun
	diffuseColor.rgb *= avLit;
	#ifdef AV_EYE
	if ( vMapUv.x > 0.5 && vMapUv.x < 0.75 ) diffuseColor.rgb *= vec3( 1.14, 1.07, 0.94 );    // ivory teeth, not grey
	#endif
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
		outgoingLight += vec3( avCatch ) * ( 0.35 + irradiance ) * avLit * avLit;
		outgoingLight += irradiance * avF * 0.35 * avEye * avLit;
	#endif
	#if NUM_DIR_LIGHTS > 0
	if ( uShade.y > 0.0 ) {
		vec3 avL = directionalLights[ 0 ].direction;
		float avNL = saturate( dot( normal, avL ) );
		vec3 avH = normalize( avL + avV );
		float avS = pow( saturate( dot( normal, avH ) ), uShade.z ) * avNL * ( 0.45 + 0.55 * avF );
		outgoingLight += directionalLights[ 0 ].color * avS * uShade.y * avLit * avLit;
	}
	#endif
	outgoingLight += irradiance * avF * uShade.w * ( 0.2 + diffuseColor.rgb ) * avLit;
	#if NUM_DIR_LIGHTS > 0
	if ( avWet > 0.0 ) {                           // gore G6: wet highlight on fresh blood
		vec3 avHw = normalize( directionalLights[ 0 ].direction + avV );
		outgoingLight += directionalLights[ 0 ].color * pow( saturate( dot( normal, avHw ) ), 60.0 ) * avWet * 0.6;
	}
	#endif
	outgoingLight = mix( outgoingLight, uTint.rgb, uTint.a );
}
`;

/** Wound slots per avatar (gore G6, src/gore/wounds.js writes them). */
export const WOUND_SLOTS = 6;

/** Per-avatar uniform objects shared by all of its materials. */
export function avatarUniforms() {
  const cut = [];
  for (let i = 0; i < 5; i++) cut.push(new THREE.Vector4(0, 0, 0, -1));
  const wa = [], wb = [], wc = [], wd = [];
  for (let i = 0; i < WOUND_SLOTS; i++) { wa.push(new THREE.Vector4()); wb.push(new THREE.Vector4()); wc.push(new THREE.Vector4()); wd.push(new THREE.Vector4(0, 0, 1, 0)); }
  return { uCut: { value: cut }, uTint: { value: new THREE.Vector4(1, 0, 0, 0) }, uFade: { value: 1 },
    uWoundN: { value: 0 }, uWoundA: { value: wa }, uWoundB: { value: wb }, uWoundC: { value: wc }, uWoundD: { value: wd } };
}

function patch(mat, shared, o) {
  const local = {
    uShade: { value: new THREE.Vector4(o.wrap ?? 0.3, o.spec ?? 0, o.gloss ?? 24, o.rim ?? 0) },
    uSss: { value: new THREE.Color(o.sss ?? 0x000000) },
    uEye: { value: new THREE.Vector4(o.catchLight ?? 0, o.eyeU ?? 0.5, o.wet ?? 0.3, 0) },
  };
  mat.userData.av = local;
  const wound = !!(o.wound && shared.uWoundN);
  const defs = (o.eye ? '#define AV_EYE\n' : '') + (o.premult ? '#define AV_PREMULT\n' : '') + (o.mouth ? '#define AV_MOUTH\n' : '')
    + (wound ? '#define AV_WOUND\n' : '') + (wound && o.cloth ? '#define AV_CLOTH\n' : '');
  mat.onBeforeCompile = (sh) => {
    sh.uniforms.uCut = shared.uCut; sh.uniforms.uTint = shared.uTint; sh.uniforms.uFade = shared.uFade;
    if (o.wound && shared.uWoundN) { sh.uniforms.uWoundN = shared.uWoundN; sh.uniforms.uWoundA = shared.uWoundA; sh.uniforms.uWoundB = shared.uWoundB; sh.uniforms.uWoundC = shared.uWoundC; sh.uniforms.uWoundD = shared.uWoundD; }
    sh.uniforms.uShade = local.uShade; sh.uniforms.uSss = local.uSss; sh.uniforms.uEye = local.uEye;
    sh.vertexShader = (o.mouth ? '#define AV_MOUTH\n' : '') + sh.vertexShader
      .replace('#include <common>', `#include <common>\n${VERT_PARS}`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>\n${VERT_MAIN}`);
    sh.fragmentShader = defs + sh.fragmentShader
      .replace('#include <common>', `#include <common>\n${FRAG_PARS}`)
      .replace('#include <lights_lambert_pars_fragment>', WRAP_LIGHT)
      .replace('#include <clipping_planes_fragment>', `#include <clipping_planes_fragment>\n${FRAG_DISCARD}`)
      .replace('#include <map_fragment>', `#include <map_fragment>\n${FRAG_UNPREMULT}`)
      .replace('#include <envmap_fragment>', `#include <envmap_fragment>\n${FRAG_LIGHT}`);
  };
  mat.customProgramCacheKey = () => `av1|${o.eye ? 1 : 0}|${o.premult ? 1 : 0}|${o.mouth ? 1 : 0}|w${wound ? (o.cloth ? 2 : 1) : 0}`;
  return mat;
}

/**
 * Materials of one avatar. kind: 'skin' | 'cloth' | 'face' | 'hair' | 'lod'. `tex` are the asset's textures.
 * extra.mouth: darken the mouth interior by the geometry's `_mouth` attribute (LOD0 skin / face only).
 */
export function makeMaterial(kind, tex, tier, shared, a2c, extra = null) {
  const high = tier === 'high', low = tier === 'low';
  const q = low ? 0 : 1;
  const mouth = !!(extra && extra.mouth);            // the geometry carries the `_mouth` occlusion attribute (assets.js)
  switch (kind) {
    case 'skin':
      return patch(new THREE.MeshLambertMaterial({ map: tex.skin, name: 'av-skin' }), shared,
        { wrap: 0.42, sss: new THREE.Color(0.2, 0.045, 0.02), spec: q * (high ? 0.16 : 0.12), gloss: 22, rim: q * 0.3, mouth, wound: true });
    case 'cloth': {
      const m = new THREE.MeshLambertMaterial({ map: tex.cloth, side: THREE.DoubleSide, name: 'av-cloth' });
      if (high && tex.clothN) { m.normalMap = tex.clothN; m.normalScale = new THREE.Vector2(0.7, 0.7); }
      return patch(m, shared, { wrap: 0.25, spec: q * 0.03, gloss: 9, rim: q * 0.22, wound: true, cloth: true });
    }
    case 'face':
      return patch(new THREE.MeshLambertMaterial({ map: tex.face, name: 'av-face' }), shared,
        { wrap: 0.5, spec: 0.5, gloss: 160, rim: 0, eye: true, catchLight: low ? 0.6 : 0.9, eyeU: 0.5, wet: 0.3, mouth, wound: true });
    case 'hair': {
      const m = new THREE.MeshLambertMaterial({ map: tex.hair, side: THREE.DoubleSide, alphaTest: 0.42, name: 'av-hair' });
      m.alphaToCoverage = !!a2c;
      return patch(m, shared, { wrap: 0.5, spec: q * 0.1, gloss: 14, rim: q * 0.25, premult: true });
    }
    default: {
      const m = new THREE.MeshLambertMaterial({ map: tex.lod, side: THREE.DoubleSide, alphaTest: 0.45, name: 'av-lod' });
      return patch(m, shared, { wrap: 0.4, sss: new THREE.Color(0.06, 0.015, 0.008), spec: 0, rim: q * 0.2, premult: true, wound: true });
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
    // userData.capRole: cut policy of the slicer (src/sever/slice.js capRoles): garments stay open around a cut limb,
    // hair cards are never capped
    const cloth = new THREE.MeshLambertMaterial({ map: t.cloth, side: THREE.DoubleSide, name: 'av-piece-cloth' });
    cloth.userData.capRole = 'shell';
    const hair = fix(new THREE.MeshLambertMaterial({ map: t.hair, side: THREE.DoubleSide, alphaTest: 0.42, name: 'av-piece-hair' }));
    hair.userData.capRole = 'none';
    return [
      new THREE.MeshLambertMaterial({ map: t.skin, name: 'av-piece-skin' }),
      cloth,
      new THREE.MeshLambertMaterial({ map: t.face, name: 'av-piece-face' }),
      hair,
    ];
  }
  return [fix(new THREE.MeshLambertMaterial({ map: t.lod, side: THREE.DoubleSide, alphaTest: 0.45, name: 'av-piece-lod' }))];
}

const _stump = [null, null];
/**
 * Shared materials of stump caps (bake.js buildStump): vertex colours give the anatomical layers (marrow, bone,
 * muscle, fat, skin); the shader adds muscle marbling + fascia lines (weighted by the `capW` attribute) and a wet
 * highlight. seared: the charred 'magic' cut (charcoal, faint ember-red core, matte).
 */
export function stumpMaterial(seared = false) {
  const k = seared ? 1 : 0;
  if (_stump[k]) return _stump[k];
  const m = new THREE.MeshPhongMaterial({ vertexColors: true, side: THREE.DoubleSide, specular: seared ? 0x0a0806 : 0x4a3030, shininess: seared ? 8 : 38, name: seared ? 'av-stump-seared' : 'av-stump' });
  m.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nattribute float capW;\nvarying float vCapW;\nvarying vec2 vCapUv;')
      .replace('#include <uv_vertex>', '#include <uv_vertex>\nvCapW = capW; vCapUv = uv;');
    sh.fragmentShader = (seared ? '#define AV_SEARED\n' : '') + sh.fragmentShader
      .replace('#include <common>', `#include <common>
varying float vCapW;
varying vec2 vCapUv;
float stHash( vec2 p ) { return fract( sin( dot( p, vec2( 127.1, 311.7 ) ) ) * 43758.5453 ); }
float stNoise( vec2 p ) { vec2 i = floor( p ), f = fract( p ); f = f * f * ( 3.0 - 2.0 * f );
	return mix( mix( stHash( i ), stHash( i + vec2( 1, 0 ) ), f.x ), mix( stHash( i + vec2( 0, 1 ) ), stHash( i + vec2( 1, 1 ) ), f.x ), f.y ); }`)
      .replace('#include <color_fragment>', `#include <color_fragment>
	float stN = stNoise( vCapUv * 1.3 ) * 0.6 + stNoise( vCapUv * 3.7 ) * 0.4;
	vec2 stW = mat2( 0.8, -0.6, 0.6, 0.8 ) * vCapUv;
	float stFascia = 1.0 - smoothstep( 0.012, 0.05, abs( stNoise( stW * 0.52 + 7.3 ) * 0.62 + stNoise( stW.yx * 1.12 + 1.9 ) * 0.38 - 0.5 ) );
	diffuseColor.rgb *= mix( 1.0, 0.72 + 0.56 * stN, vCapW );
	diffuseColor.rgb = mix( diffuseColor.rgb, vec3( 0.46, 0.24, 0.2 ), stFascia * 0.5 * vCapW );
	#ifdef AV_SEARED
		diffuseColor.rgb = mix( vec3( 0.05, 0.043, 0.038 ) * ( 0.7 + 0.6 * stN ), diffuseColor.rgb * 0.35, 0.18 );
	#endif`)
      .replace('#include <specularmap_fragment>', `float specularStrength = 0.55 + 0.45 * stNoise( vCapUv * 2.3 + 3.1 );`);
  };
  m.customProgramCacheKey = () => `av-stump2|${k}`;
  _stump[k] = m;
  return m;
}

let _ph = null;
/** Shared material of the placeholder silhouette shown while a preset loads. */
export function placeholderMaterial() {
  if (!_ph) _ph = new THREE.MeshLambertMaterial({ color: 0x4a4f5c, transparent: true, opacity: 0.72, name: 'av-placeholder' });
  return _ph;
}

// ------------------------------------------------------------------------------------------- anatomy (gore G4)
/**
 * GLSL: base colour of an anatomy tissue (src/sever/anatomy.js TISSUE: 0 bone, 1 cartilage, 2 brain, 3 heart, 4 lung,
 * 5 liver, 6 stomach, 7 gut, 8 kidney, 9 vessel, 10 eye), linear. Shared by the organ material below and the
 * cross-section cap shader (src/sever/FleshPieces.js makeCapMaterial).
 */
export const ANAT_GLSL = `
vec3 anatColor( float t ) {
	if ( t < 0.5 ) return vec3( 0.74, 0.66, 0.5 );
	if ( t < 1.5 ) return vec3( 0.62, 0.58, 0.52 );
	if ( t < 2.5 ) return vec3( 0.62, 0.38, 0.36 );
	if ( t < 3.5 ) return vec3( 0.3, 0.03, 0.03 );
	if ( t < 4.5 ) return vec3( 0.52, 0.22, 0.22 );
	if ( t < 5.5 ) return vec3( 0.16, 0.022, 0.016 );
	if ( t < 6.5 ) return vec3( 0.52, 0.26, 0.22 );
	if ( t < 7.5 ) return vec3( 0.56, 0.32, 0.24 );
	if ( t < 8.5 ) return vec3( 0.2, 0.035, 0.025 );
	if ( t < 9.5 ) return vec3( 0.22, 0.012, 0.014 );
	return vec3( 0.8, 0.8, 0.76 );
}
float anatWet( float t ) { return t < 0.5 ? 0.18 : t < 1.5 ? 0.35 : t > 9.5 ? 0.9 : 0.75; }
`;

let _anatMat = null;
/**
 * Shared material of anatomy surfaces that are DRAWN: organs that fell out of a cut (src/sever/Sever.js spill). The
 * anatomy inside intact flesh pieces is never drawn (CPU-side only). uv.x = tissue + 0.5, uv.y = along the element.
 * Procedural detail from the object-space position (sulci, lobules, haustra, pores), wet specular per tissue.
 * userData.capRole 'inner': the slicer caps it per element (src/sever/slice.js).
 */
export function anatomyMaterial() {
  if (_anatMat) return _anatMat;
  const m = new THREE.MeshPhongMaterial({ color: 0xffffff, specular: 0x6a4a4a, shininess: 46, name: 'flesh-anat' });
  m.userData.capRole = 'inner';
  m.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nvarying vec2 vAnUv;\nvarying vec3 vAnP;')
      .replace('#include <uv_vertex>', '#include <uv_vertex>\n\tvAnUv = uv; vAnP = position;');
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', `#include <common>
varying vec2 vAnUv;
varying vec3 vAnP;
${ANAT_GLSL}
float anHash( vec2 p ) { return fract( sin( dot( p, vec2( 127.1, 311.7 ) ) ) * 43758.5453 ); }
float anNoise( vec2 p ) { vec2 i = floor( p ), f = fract( p ); f = f * f * ( 3.0 - 2.0 * f );
	return mix( mix( anHash( i ), anHash( i + vec2( 1, 0 ) ), f.x ), mix( anHash( i + vec2( 0, 1 ) ), anHash( i + vec2( 1, 1 ) ), f.x ), f.y ); }`)
      .replace('#include <color_fragment>', `#include <color_fragment>
	float anT = floor( vAnUv.x );
	vec2 anQ = vAnP.xy * 1.0 + vec2( vAnP.z * 0.71, -vAnP.z * 0.43 );
	float anN1 = anNoise( anQ * 90.0 ), anN2 = anNoise( anQ * 260.0 + 3.7 );
	vec3 anC = anatColor( anT ) * ( 0.82 + 0.3 * anN1 );
	if ( anT > 1.5 && anT < 2.5 ) anC *= 1.0 - 0.45 * ( 1.0 - smoothstep( 0.02, 0.09, abs( anNoise( anQ * 55.0 ) - 0.5 ) ) );
	else if ( anT > 3.5 && anT < 5.5 ) anC *= 0.85 + 0.25 * smoothstep( 0.3, 0.7, anN2 );
	else if ( anT > 6.5 && anT < 7.5 ) anC *= 0.8 + 0.2 * abs( sin( vAnUv.y * 90.0 ) );
	else if ( anT < 0.5 ) anC *= 0.9 + 0.1 * anN2;
	diffuseColor.rgb = anC;`)
      .replace('#include <specularmap_fragment>', 'float specularStrength = anatWet( anT ) * ( 0.6 + 0.4 * anN2 );');
  };
  m.customProgramCacheKey = () => 'flesh-anat-v1';
  _anatMat = m;
  return m;
}
