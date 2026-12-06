import{C as e,D as t,E as n,Et as r,F as i,H as a,Ht as o,J as s,Jt as c,L as l,M as u,P as d,S as f,Ut as p,Z as m,bn as h,gn as g,in as _,it as v,k as y,kt as b,m as x,ot as S,p as C,r as w,tn as ee,yn as T}from"./index-ByduW5jm.js";import{a as E,c as D,n as O,o as te,r as k,s as ne,t as re}from"./Convex-Cb4Hi-Ve.js";var A={NONE:0,STONE:1,BRICK:2,WOOD:3,PLANK:4,THATCH:5,PLASTER:6,SLATE:7,ICE:8,CRYSTAL:9,LEAVES:10,EARTH:11,BONE:12,IRON:13,TILE:14,SHINGLE:15,REED:16},ie={stone:[9801604,0xb7afa1,2400,900,260,0,.85,.05,!1,`stone`,A.STONE],brick:[0xa5583b,0xe0a27f,1900,700,200,0,.85,.05,!1,`stone`,A.BRICK],wood:[7753775,0xe2bf86,600,450,150,.75,.7,.1,!1,`wood`,A.WOOD],plank:[0x9a6f45,0xeccf98,520,250,90,.9,.7,.1,!1,`wood`,A.PLANK],thatch:[0xc29b4f,0xeed99a,180,120,50,1,.9,0,!1,`leaf`,A.THATCH],plaster:[0xe6d8bd,0xfbf5e8,1500,300,110,0,.8,.05,!1,`stone`,A.PLASTER],slate:[5003107,9872304,2700,500,120,0,.7,.05,!0,`stone`,A.SLATE],ice:[0xa9dcf0,0xf0fcff,900,200,70,0,.04,.05,!0,`glass`,A.ICE],crystal:[9400278,0xeadcff,2600,350,90,0,.3,.1,!0,`glass`,A.CRYSTAL],leaves:[4885042,0x9fd06a,80,60,25,1,.9,0,!1,`leaf`,A.LEAVES],earth:[7228206,0x9a7350,1600,300,80,0,.95,0,!1,`earth`,A.EARTH],bone:[0xe4d9bd,0xfff7e2,1900,500,120,0,.6,.1,!0,`stone`,A.BONE],iron:[5922662,0xc4c9d0,7800,2500,600,0,.5,.05,!1,`stone`,A.IRON],tile:[0xb5573a,0xc98a68,1900,500,120,0,.75,.05,!0,`stone`,A.TILE],shingle:[5200745,7568e3,2700,500,120,0,.7,.05,!0,`stone`,A.SHINGLE],reed:[0xb7954a,0xd9c07e,180,120,50,1,.9,0,!1,`leaf`,A.REED]},ae={stone:{hit:`stone_hit`,brk:`stone_break`,burst:`stoneChips`,hitVol:1},wood:{hit:`wood_hit`,brk:`wood_break`,burst:`woodSplinters`,hitVol:1},glass:{hit:`stone_hit`,brk:`glass_break`,burst:`glassShards`,hitVol:.7,pitch:1.6},earth:{hit:`stone_hit`,brk:`stone_break`,burst:`dustPuff`,hitVol:.6,pitch:.7},leaf:{hit:null,brk:`wood_hit`,burst:`leafBurst`,hitVol:.3,pitch:1.4}};function oe(){let e={};for(let[t,n]of Object.entries(ie))e[t]={name:t,color:new a(n[0]),cutColor:new a(n[1]),density:n[2],strength:n[3],hp:n[4],flammable:n[5],friction:n[6],restitution:n[7],brittle:n[8],sound:n[9],pattern:n[10],fx:ae[n[9]]};return e}Object.keys(ie);var j=new r,M=new T,N=new T,P=new c,se=new h,ce=new T(0,1,0),F=12,le=e=>.2126*e.r+.7152*e.g+.0722*e.b,ue=`
varying vec3 vPLocal;        // pattern coordinates: piece-local metres + pattern origin
varying vec3 vPN;            // piece-local face normal
varying float vPUp;
flat varying vec4 vPState;   // x pattern, y isBox, z frost 0..1, w char 0..1
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying vec3 vPOrg;     // pattern origin (vPLocal - vPOrg = box-centred / hull-local position)
flat varying float vPCut;
`,de=`
#ifdef USE_BATCHING_COLOR
{
  float pa = vColor.a + 0.0005;
  float pi = floor(pa);
  vPGlow = clamp(pa - pi - 0.0005, 0.0, 1.0);
  float charQ = floor(pi / 512.0); pi -= charQ * 512.0;
  float frostQ = floor(pi / 64.0); pi -= frostQ * 64.0;
  float isBox = floor(pi / 32.0); pi -= isBox * 32.0;
  vPState = vec4(pi, isBox, frostQ / 7.0, charQ / 7.0);
  vColor.a = 1.0;
}
#else
  vPState = vec4(0.0); vPGlow = 0.0;
#endif
#ifdef USE_COLOR
  vPCut = step(0.004, abs(color.r - 1.0) + abs(color.g - 1.0) + abs(color.b - 1.0));
#else
  vPCut = 0.0;
#endif
`,fe=`
#ifdef USE_BATCHING
  vPOrg = vec3(batchingMatrix[0][3], batchingMatrix[1][3], batchingMatrix[2][3]);
  batchingMatrix[0][3] = 0.0; batchingMatrix[1][3] = 0.0; batchingMatrix[2][3] = 0.0;
#else
  vPOrg = vec3(0.0);
#endif
`,pe=`
{
#ifdef USE_BATCHING
  vec3 bs = vec3(length(batchingMatrix[0].xyz), length(batchingMatrix[1].xyz), length(batchingMatrix[2].xyz));
  vec3 wn = mat3(batchingMatrix) * (normal / max(bs * bs, vec3(1e-8)));
#else
  vec3 bs = vec3(1.0);
  vec3 wn = normal;
#endif
  // boxes are a unit geometry scaled by the matrix; hulls are metric (scale only used for the shrink-out fade)
  vPLocal = (vPState.y > 0.5 ? position * bs : position) + vPOrg;
  vPHalf = 0.5 * bs;
  vPN = normal;
  vPUp = normalize(wn).y;
}
`,me=`
uniform float uPieceTime;
varying vec3 vPLocal;
varying vec3 vPN;
varying float vPUp;
flat varying vec4 vPState;
flat varying float vPGlow;
flat varying vec3 vPHalf;
flat varying vec3 vPOrg;
flat varying float vPCut;
float pHash(vec3 p) {
  p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
  p *= 17.0;
  return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float pNoise(vec3 x) {
  vec3 i = floor(x); vec3 f = fract(x); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(pHash(i), pHash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(pHash(i + vec3(0.0, 1.0, 0.0)), pHash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
             mix(mix(pHash(i + vec3(0.0, 0.0, 1.0)), pHash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(pHash(i + vec3(0.0, 1.0, 1.0)), pHash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
// anti-aliased thin line: coverage of a line of half width w at distance d (fades to its mean when sub-pixel)
float pLine(float d, float w, float aa) {
  float c = 1.0 - smoothstep(w - aa, w + aa, d);
  return mix(c, min(1.0, 2.0 * w), smoothstep(w * 0.8, w * 3.0, aa));
}
// 2D cellular noise: x = distance to the nearest feature point, y = F2 - F1 (0 on a cell border)
vec2 pCells(vec2 p) {
  vec2 i = floor(p), f = fract(p);
  float d1 = 8.0, d2 = 8.0;
  for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
    vec2 g = vec2(float(x), float(y));
    vec2 r = g + vec2(pHash(vec3(i + g, 1.7)), pHash(vec3(i + g, 5.3))) - f;
    float d = dot(r, r);
    if (d < d1) { d2 = d1; d1 = d; } else if (d < d2) d2 = d;
  }
  d1 = sqrt(d1);
  return vec2(d1, sqrt(d2) - d1);
}
`,he=`
vec3 pEmis = vec3(0.0);
{
  vec3 lp = vPLocal;
  vec3 bp = vPLocal - vPOrg;                                // box-centred (boxes) / hull-local position
  vec3 nl = normalize(vPN);
  float pat = vPState.x;
  bool isBox = vPState.y > 0.5;
  bool cutFace = vPCut > 0.5;
  vec3 base = diffuseColor.rgb;
  float shade = 1.0;
  float aoK = 1.0;                                          // strength of the box-edge faux AO
  float minH = min(vPHalf.x, min(vPHalf.y, vPHalf.z));
  bool pane = isBox && minH < 0.03 && (pat > 8.5 && pat < 9.5);   // thin crystal box = a window pane
  // colours brighter than white are light sources (lanterns, lit panes, glowing crystals)
  float mxc = max(base.r, max(base.g, base.b));
  float lum = smoothstep(1.05, 1.6, mxc);
  if (lum > 0.0) {
    // scene light level from the mood's lights: the glow reads strong at night, warm at dusk, subtle by day
    float amb = 0.0;
#if NUM_HEMI_LIGHTS > 0
    amb += dot(hemisphereLights[0].skyColor, vec3(0.2126, 0.7152, 0.0722));
#endif
#if NUM_DIR_LIGHTS > 0
    amb += 0.5 * dot(directionalLights[0].color, vec3(0.2126, 0.7152, 0.0722));
#endif
    float glowL = clamp(1.25 - 0.32 * amb, 0.38, 1.15);
    vec3 hue = base / mxc;
    float lit = 1.0, sh = 1.0;
    if (isBox && !cutFace) {
      vec3 q = bp / max(vPHalf, vec3(1e-3));
      float r2 = clamp((dot(q, q) - 1.0) * 0.5, 0.0, 1.0);   // 0 at a face centre .. 1 at its corners
      sh = 1.12 - 0.42 * r2;
      vec3 e = vPHalf - abs(bp);
      float mn = min(e.x, min(e.y, e.z)), mx = max(e.x, max(e.y, e.z));
      float mid = e.x + e.y + e.z - mn - mx;
      if (pane) {                                           // glazing bars: mullion + transom (lead cames)
        float bar = min(abs(bp.x), abs(bp.y - 0.1 * vPHalf.y));
        lit = smoothstep(0.011, 0.019, bar);
        sh *= 0.9 + 0.2 * smoothstep(-1.0, 0.6, -q.y);      // the room light pools low in the window
      } else {
        lit = smoothstep(0.014, 0.026, mid);                // dark iron frame along a lantern's edges
      }
    } else if (!isBox) {
      sh = 0.8 + 0.28 * dot(nl, vec3(0.3, 0.83, 0.47));    // glowing crystal shards keep their facets
    }
    pEmis = hue * glowL * sh * lit * lum * (pane ? 0.85 : 1.0);
    base = mix(min(base, vec3(1.0)), mix(vec3(0.06, 0.045, 0.035), hue * 0.5, lit), lum);
    aoK = 0.0;
  } else if (pane) {                                        // unlit window: dark glass with a sky sheen and bars
    vec3 q = bp / max(vPHalf, vec3(1e-3));
    float bar = min(abs(bp.x), abs(bp.y - 0.1 * vPHalf.y));
    float glass = smoothstep(0.011, 0.019, bar);
    float streak = smoothstep(0.75, 1.0, sin((q.x + q.y) * 2.4 + 0.6));
    shade = mix(0.35, 0.78 + 0.32 * smoothstep(-0.6, 1.0, q.y) + 0.25 * streak, glass);
    aoK = 0.4;
  } else if (pat < 0.5) {
  } else if (pat < 1.5) {                                   // stone: blotches + speckle (+ fine grit)
    float n1 = pNoise(lp * 2.7);
    shade = 0.84 + 0.24 * n1;
#ifdef PIECE_HQ
    shade += 0.10 * (pNoise(lp * 13.0 + 3.7) - 0.5);
#endif
    float sp = pHash(floor(lp * 70.0));
    shade *= 1.0 + 0.10 * step(0.9, sp) - 0.10 * step(sp, 0.07);
    if (cutFace) shade *= 1.0 + 0.08 * (pHash(floor(lp * 140.0)) - 0.5);
  } else if (pat < 2.5) {                                   // brick courses + mortar
    if (cutFace) {
      shade = 0.9 + 0.2 * pHash(floor(lp * 60.0));
    } else {
      float by = lp.y / 0.22; float row = floor(by); float fy = fract(by);
      float bx = (lp.x + lp.z) / 0.46 + 0.5 * mod(row, 2.0); float fx = fract(bx);
      float edge = min(min(fy, 1.0 - fy) * 0.22, min(fx, 1.0 - fx) * 0.46);
      float mortar = 1.0 - smoothstep(0.007, 0.015, edge);
      float bv = pHash(vec3(floor(bx), row, 3.0));
      shade = 0.80 + 0.34 * bv;
#ifdef PIECE_HQ
      shade *= 0.93 + 0.14 * pNoise(lp * 9.0);
#endif
      base = mix(base, vec3(0.52, 0.49, 0.45), mortar * 0.9);
      shade = mix(shade, 0.85, mortar);
    }
  } else if (pat < 4.5) {                                   // wood (3) / plank (4): grain along the long axis
    vec2 q;
    vec3 h = vPHalf;
    float along;
    if (isBox && h.x >= h.y && h.x >= h.z) { q = lp.yz; along = lp.x; }
    else if (isBox && h.z >= h.y && h.z >= h.x) { q = lp.xy; along = lp.z; }
    else { q = lp.xz; along = lp.y; }
    float warp = pNoise(vec3(q * 3.0, along * 0.6)) * 5.0;
    float rings = sin(length(q + vec2(0.37, 0.21)) * (pat < 3.5 ? 55.0 : 85.0) + warp);
    shade = 0.88 + 0.07 * rings;
#ifdef PIECE_HQ
    shade += 0.06 * (pNoise(vec3(q * 40.0, along * 2.0)) - 0.5);
#endif
    if (pat > 3.5 && !cutFace) shade *= 0.92 + 0.1 * pHash(vec3(floor(q * 4.0), 1.0));
    if (cutFace) shade = 0.95 + 0.05 * rings;
  } else if (pat < 5.5) {                                   // thatch / straw / cloth: streaks along Y
    shade = 0.74 + 0.4 * pNoise(vec3(lp.x * 38.0, lp.y * 1.5, lp.z * 38.0));
    base *= mix(vec3(1.0), vec3(0.85, 0.8, 0.65), pNoise(lp * 3.0) * 0.6);
  } else if (pat < 6.5) {                                   // plaster: soft mottling
    shade = 0.93 + 0.09 * pNoise(lp * 1.8);
#ifdef PIECE_HQ
    shade += 0.04 * (pNoise(lp * 11.0) - 0.5);
#endif
  } else if (pat < 7.5) {                                   // slate: split courses on sloped / vertical faces (spires)
    float layers = pNoise(vec3(lp.x * 2.0, lp.y * 28.0, lp.z * 2.0));
    vec3 t = vec3(-nl.z, 0.0, nl.x);
    float tl = length(t);
    if (!cutFace && tl > 0.3) {
      float u = dot(lp, t / tl);
      float by = lp.y / 0.2; float row = floor(by); float fy = fract(by);
      float bx = u / 0.28 + 0.5 * mod(row, 2.0); float col = floor(bx);
      float aa = fwidth(by);
      float h = pHash(vec3(col, row, 7.0));
      shade = (0.78 + 0.28 * h) * (0.9 + 0.1 * layers);
      shade *= 1.0 - 0.35 * smoothstep(0.55, 1.0, fy) - 0.25 * pLine(min(fy, 1.0 - fy), 0.03, aa);
      shade *= 1.0 - 0.5 * pLine(min(fract(bx), 1.0 - fract(bx)), 0.021, fwidth(bx));
    } else {
      shade = 0.82 + 0.26 * layers;
    }
  } else if (pat < 8.5) {                                   // ice: fracture plates, frosty patches, fine veins
    vec2 uv = abs(nl.y) > 0.5 ? lp.xz : (abs(nl.x) > abs(nl.z) ? lp.zy : lp.xy);
    vec2 c = pCells(uv * 1.35);
    float aa = fwidth(uv.x * 1.35) + fwidth(uv.y * 1.35);
    float crack = pLine(c.y, 0.026, aa) * (0.3 + 0.7 * smoothstep(0.3, 0.72, pNoise(vec3(uv * 0.7, 2.0))));  // some fractures fade out
    float v = abs(pNoise(lp * 3.3) - 0.5);
    float vein = 1.0 - smoothstep(0.0, 0.03 + aa, v);
    float frosty = smoothstep(0.3, 0.8, pNoise(lp * 0.9 + 4.0)) * (0.55 + 0.45 * max(vPUp, 0.0));
    base = mix(base * vec3(0.62, 0.78, 0.86), vec3(0.86, 0.95, 1.0), frosty * 0.7);
    shade = 0.92 + 0.12 * c.x + 0.42 * crack + 0.18 * vein * (1.0 - frosty);
    if (cutFace) shade = 1.0 + 0.1 * pNoise(lp * 9.0);
    aoK = 0.0;
  } else if (pat < 9.5) {                                   // crystal: facet sparkle
    shade = 0.85 + 0.45 * pow(pNoise(lp * 7.0), 3.0);
  } else if (pat < 10.5) {                                  // leaves: dapples, warmer highlights
    float n = pNoise(lp * 5.5);
    shade = 0.68 + 0.55 * n;
    base = mix(base, base * vec3(1.25, 1.2, 0.7), smoothstep(0.6, 0.9, n) * 0.6);
#ifdef PIECE_HQ
    shade *= 0.9 + 0.2 * pHash(floor(lp * 24.0));
#endif
  } else if (pat < 11.5) {                                  // earth: clumps
    shade = 0.78 + 0.38 * pNoise(lp * 4.0);
  } else if (pat < 12.5) {                                  // bone
    shade = 0.92 + 0.1 * pNoise(lp * 10.0);
  } else if (pat < 13.5) {                                  // iron: rust patches
    float r = smoothstep(0.55, 0.78, pNoise(lp * 2.6));
    base = mix(base, vec3(0.32, 0.12, 0.04), r * 0.8);
    shade = 0.9 + 0.15 * pNoise(lp * 20.0);
  } else {                                                  // roof coverings: tile (14), slate shingle (15), reed thatch (16)
    float kind = pat - 14.0;
    float ROW = kind < 0.5 ? 0.24 : kind < 1.5 ? 0.22 : 0.32;
    aoK = 0.0;
    if (cutFace) {
      shade = kind > 1.5 ? 0.78 + 0.4 * pNoise(vec3(lp.x * 40.0, lp.y * 40.0, lp.z * 3.0)) : 0.9 + 0.16 * pHash(floor(lp * 90.0));
    } else if (nl.y > 0.45) {                               // weather side
      float up = -lp.z / ROW;
      float row = floor(up), fr = fract(up);                // fr: 0 at a course's butt .. 1 where the next course covers it
      float aaR = fwidth(up);
      float occ = smoothstep(0.55, 1.0, fr);                // tucked under the course above
      float lipW = kind > 1.5 ? 0.12 : 0.06;
      float lip = pLine(fr, lipW, aaR);                     // butt edge catching the light
      float under = pLine(1.0 - fr, 0.05, aaR);             // dark line right under the next butt
      // moss / lichen: low-frequency, continuous over the whole roof side, settles in the lower parts of courses
      float moss = smoothstep(0.58, 0.86, pNoise(vec3(lp.x * 0.75, 3.0, lp.z * 1.3)) + 0.12 * pNoise(lp * 6.0));
      if (kind > 1.5) {                                     // thatch: straw streaks down the slope, ragged course butts
        float st = pNoise(vec3(lp.x * 44.0, row * 3.7, lp.z * 1.6));
#ifdef PIECE_HQ
        st = st * 0.75 + 0.25 * pNoise(vec3(lp.x * 110.0, row * 1.3, lp.z * 3.0));
#endif
        float rag = pNoise(vec3(lp.x * 9.0, row, 0.5));     // uneven course length
        float fr2 = clamp(fr + 0.18 * (rag - 0.5), 0.0, 1.0);
        shade = (0.66 + 0.44 * st) * (1.0 - 0.38 * smoothstep(0.5, 1.0, fr2)) * (1.0 + 0.16 * pLine(fr2, lipW, aaR) * st);
        float weather = smoothstep(0.3, 0.85, pNoise(vec3(lp.x * 0.35, 1.0, lp.z * 0.6)));
        base = mix(base, base * vec3(0.66, 0.62, 0.55), weather * 0.55);
        base = mix(base, vec3(0.16, 0.19, 0.07), moss * 0.45 * (0.4 + 0.6 * occ));
      } else {
        float TW = kind < 0.5 ? 0.27 : 0.3;
        float tx = lp.x / TW + 0.5 * mod(row, 2.0);
        float col = floor(tx), fx = fract(tx);
        float h = pHash(vec3(col, row, 7.0)), h2 = pHash(vec3(col, row, 13.0));
        float gap = pLine(min(fx, 1.0 - fx), (kind < 0.5 ? 0.007 : 0.005) / TW, fwidth(tx));
        if (kind < 0.5) {                                   // clay plain tiles: cambered, kiln-varied
          float camber = 1.0 - 0.2 * (2.0 * fx - 1.0) * (2.0 * fx - 1.0);
          shade = (0.82 + 0.26 * h) * camber;
          base *= mix(vec3(1.0), vec3(1.1, 0.86, 0.74), h2 * 0.7);
          base = mix(base, vec3(0.2, 0.22, 0.08), moss * 0.5 * (0.35 + 0.65 * occ));
        } else {                                            // slate: flat, cool, the odd lighter / greener slate
          shade = (0.76 + 0.3 * h) * (0.94 + 0.08 * pNoise(vec3(lp.x * 7.0, row, fr * 2.0)));
          base *= mix(vec3(1.0), vec3(0.9, 1.04, 1.02), h2);
          base = mix(base, vec3(0.34, 0.36, 0.27), moss * moss * 0.3);   // the odd pale lichen patch
        }
        shade *= (1.0 - 0.4 * occ * occ) * (1.0 + 0.12 * lip) * (1.0 - 0.45 * under) * (1.0 - 0.6 * gap);
      }
    } else if (nl.y < -0.45) {                              // underside: battens / straw bed in shadow
      shade = 0.55 + 0.1 * pNoise(lp * 5.0);
    } else {                                                // drip edge / verge: stacked course ends
      shade = 0.7 + 0.2 * pNoise(vec3(lp.x * 12.0, lp.y * 40.0, lp.z * 12.0));
    }
  }
  // faux ambient occlusion: darken near box edges / corners (distance to the nearest edge on this face)
  if (isBox && !cutFace && aoK > 0.0) {
    vec3 e = vPHalf - abs(bp);
    float mn = min(e.x, min(e.y, e.z)); float mx = max(e.x, max(e.y, e.z));
    float mid = e.x + e.y + e.z - mn - mx;
    float ao = mix(0.6, 1.0, smoothstep(0.0, 0.08, mid));
#ifdef PIECE_HQ
    ao *= mix(0.86, 1.0, smoothstep(0.0, 0.4, mid));
    ao *= 1.0 + 0.12 * (1.0 - smoothstep(0.0, 0.012, mid));  // thin bright bevel catching the light
#endif
    shade *= mix(1.0, ao, aoK);
  }
  if (cutFace) shade *= 1.06;                               // fresh cuts read a touch brighter
  // frost: tint + snow on up-facing surfaces
  float frost = vPState.z;
  if (frost > 0.0) {
    float fnz = pNoise(lp * 6.0);
    float top = smoothstep(0.3, 0.85, vPUp);
    base = mix(base, vec3(0.78, 0.9, 1.0), clamp(frost * (0.35 + 0.35 * fnz) + frost * top * 0.5, 0.0, 0.92));
#ifdef PIECE_HQ
    shade += frost * 0.25 * step(0.93, pHash(floor(lp * 90.0)));
#endif
  }
  // charring: black crackled crust (a charred light source goes out)
  float charA = vPState.w;
  if (charA > 0.0) {
    float cn = pNoise(lp * 8.0);
    base = mix(base, vec3(0.03, 0.025, 0.022), clamp(charA * (0.8 + 0.35 * cn), 0.0, 0.97));
    pEmis *= 1.0 - charA;
  }
  diffuseColor.rgb = base * shade;
}
`,ge=`
totalEmissiveRadiance += pEmis;
if (vPGlow > 0.001) {
  float fl = 0.75 + 0.25 * sin(uPieceTime * 9.0 + dot(vPLocal, vec3(7.1, 3.3, 5.7)));
  float n = pNoise(vPLocal * 8.0 + vec3(0.0, uPieceTime * 0.35, 0.0));
  float crack = 1.0 - smoothstep(0.015, 0.11, abs(n - 0.5));
  totalEmissiveRadiance += vec3(1.0, 0.32, 0.05) * vPGlow * (0.2 + 1.8 * crack) * fl;
}
`,_e=64,ve=`
attribute vec4 aGlow;     // x kind (0 halo, 1 ground pool), y seed, z radius (m), w strength
attribute vec3 aCol;
uniform float uK;
uniform float uTime;
varying vec2 vQ;
varying vec3 vCol;
varying float vKind;
varying float vDepth;
void main() {
  vQ = position.xy;
  float fl = 0.9 + 0.06 * sin(uTime * 11.0 + aGlow.y * 40.0) + 0.04 * sin(uTime * 23.0 + aGlow.y * 17.0);
  vCol = aCol * aGlow.w * uK * fl;
  vKind = aGlow.x;
  vec4 mv;
  if (aGlow.x < 0.5) {
    mv = modelViewMatrix * (instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0));
    mv.xyz += normalize(-mv.xyz) * min(0.35, 0.5 * length(mv.xyz));   // in front of the lantern box
    mv.xy += position.xy * aGlow.z;
  } else {
    mv = modelViewMatrix * (instanceMatrix * vec4(position.x * aGlow.z, 0.0, position.y * aGlow.z, 1.0));
  }
  vDepth = -mv.z;
  gl_Position = projectionMatrix * mv;
}`,ye=`
uniform float fogNear;
uniform float fogFar;
varying vec2 vQ;
varying vec3 vCol;
varying float vKind;
varying float vDepth;
void main() {
  float r2 = dot(vQ, vQ);
  if (r2 > 1.0) discard;
  float a;
  if (vKind < 0.5) a = exp(-r2 * 4.0) * 0.45 + exp(-r2 * 22.0) * 0.55;
  else { float f = 1.0 - r2; a = f * (0.25 + 0.75 * f * f); }
  a *= 1.0 - smoothstep(fogNear, fogFar, vDepth);
  gl_FragColor = vec4(vCol * a, 1.0);
}`;function be(e,t){let n=new b({vertexColors:!0});return n.name=`pieces`,n.onBeforeCompile=n=>{n.uniforms.uPieceTime=t;let r=e?`#define PIECE_HQ
`:``;n.vertexShader=n.vertexShader.replace(`#include <common>`,`#include <common>\n${ue}`).replace(`#include <color_vertex>`,`#include <color_vertex>\n${de}`).replace(`#include <batching_vertex>`,`#include <batching_vertex>\n${fe}`).replace(`#include <begin_vertex>`,`#include <begin_vertex>\n${pe}`),n.fragmentShader=n.fragmentShader.replace(`#include <common>`,`${r}#include <common>\n${me}`).replace(`#include <color_fragment>`,`#include <color_fragment>\n${he}`).replace(`#include <emissivemap_fragment>`,`#include <emissivemap_fragment>\n${ge}`)},n.customProgramCacheKey=()=>e?`magia-pieces-v2-hq`:`magia-pieces-v2`,n}function xe(){let e=new i(1,1,1).toNonIndexed();return e.deleteAttribute(`uv`),e.setAttribute(`color`,new m(new Float32Array(e.attributes.position.count*3).fill(1),3)),e}function Se(){let e=new l;return e.setAttribute(`position`,new m(new Float32Array(9),3)),e.setAttribute(`normal`,new m(new Float32Array([0,1,0,0,1,0,0,1,0]),3)),e.setAttribute(`color`,new m(new Float32Array(9).fill(1),3)),e}var Ce=class{constructor(e,t,n,r,i,a){let o=i.attributes.position.count+t*132,s=this.mesh=new u(e,o,0,n);s.name=r,s.frustumCulled=!1,s.perObjectFrustumCulled=!1,s.sortObjects=!1,s.matrixAutoUpdate=!1,s.boundingSphere=new _(new T,1e4),s.boundingBox=new d(new T(-1e4,-1e4,-1e4),new T(1e4,1e4,1e4)),this.boxGid=s.addGeometry(i),this.slotGid=new Int32Array(t);for(let e=0;e<t;e++)this.slotGid[e]=s.addGeometry(a,132);se.set(1,1,1,0),this.freeInst=new Int32Array(e);for(let t=0;t<e;t++){let n=s.addInstance(this.boxGid);s.setVisibleAt(n,!1),s.setColorAt(n,se),this.freeInst[e-1-t]=n}this.nFreeInst=e,this.freeSlot=new Int32Array(t);for(let e=0;e<t;e++)this.freeSlot[t-1-e]=e;this.nFreeSlot=t,this.instances=e,this.slots=t}canHold(e){return this.nFreeInst>0&&(!e||this.nFreeSlot>0)}},we=class{constructor(e){this.game=e,this.uTime={value:0},this.batches=[],this._staging=new Map,this.hq=e.qualityName===`high`,this.multiDraw=!0,this._rm=new Float64Array(120),this._rmMat=Array(F).fill(null),this._rmHead=0,this._rmN=0,this.glows=[],this._glowDirty=!1}init(e,t){this.material=be(this.hq,this.uTime);let n=xe(),r=Se();this.batches=[new Ce(t.staticInstances,t.staticSlots,this.material,`pieces-static`,n,r),new Ce(t.dynamicInstances,t.dynamicSlots,this.material,`pieces-dynamic`,n,r)];for(let t of this.batches)e.add(t.mesh);this._initGlow(e);try{this.multiDraw=!!this.game.renderer?.extensions?.has?.(`WEBGL_multi_draw`),this.multiDraw||console.warn(`[pieces] WEBGL_multi_draw missing: BatchedMesh falls back to one draw per piece`)}catch{}}_initGlow(e){let t=new p(2,2);t.deleteAttribute(`normal`),t.deleteAttribute(`uv`),this._glowData=new v(new Float32Array(256),4),this._glowCol=new v(new Float32Array(192),3),t.setAttribute(`aGlow`,this._glowData),t.setAttribute(`aCol`,this._glowCol);let n=new ee({vertexShader:ve,fragmentShader:ye,uniforms:g.merge([y.fog,{uK:{value:0}}]),transparent:!0,depthWrite:!1,blending:2,fog:!0,polygonOffset:!0,polygonOffsetFactor:-2,polygonOffsetUnits:-4});n.uniforms.uTime=this.uTime,n.name=`piece-glow`;let r=this.glowMesh=new S(t,n,_e);r.name=`piece-glow`,r.count=0,r.frustumCulled=!1,r.renderOrder=6,r.instanceMatrix.setUsage(s),this._glowN=0,r.onBeforeRender=()=>{this._glowDirty&&this._rebuildGlow();let e=this._glowLevel();n.uniforms.uK.value=e,r.count=e>.01?this._glowN:0},e.add(r)}_glowLevel(){let e=this.game.sky,t=e&&e.hemi,n=e&&e.sun;if(!t||!n||!t.color||!n.color)return .5;let r=le(t.color)*t.intensity+.5*le(n.color)*n.intensity,i=Math.min(1,Math.max(0,(2.5-r)/1.9));return i*i*(3-2*i)}addGlow(e,t={}){if(!e||e.glowRec||this.glows.length*2+2>_e)return;let n={piece:e,halo:t.halo??.75,pool:t.pool??3.6,strength:t.strength??1,seed:Math.random()};e.glowRec=n,this.glows.push(n),this._glowDirty=!0}_rebuildGlow(){this._glowDirty=!1;let e=this.glowMesh,t=this.game.terrain,n=0;for(let e of this.glows){let r=e.piece;if(j.makeTranslation(r.position.x,r.position.y,r.position.z),n=this._putGlow(n,0,e,e.halo,.9*e.strength),e.pool>0&&r.rb===0&&t&&t.heightAt){let i=r.position.x,a=r.position.z,o=.6,s=t.heightAt(i+o,a)-t.heightAt(i-o,a),c=t.heightAt(i,a+o)-t.heightAt(i,a-o);N.set(-s,2*o,-c).normalize(),P.setFromUnitVectors(ce,N),M.set(1,1,1),j.compose(N.set(i,t.heightAt(i,a)+.05,a),P,M),n=this._putGlow(n,1,e,e.pool,.42*e.strength)}}this._glowN=n,this._glowData.needsUpdate=!0,this._glowCol.needsUpdate=!0,e.instanceMatrix.needsUpdate=!0}_putGlow(e,t,n,r,i){let a=this._glowData.array,o=this._glowCol.array,s=n.piece.color,c=Math.max(s.r,s.g,s.b,.001);return a[e*4]=t,a[e*4+1]=n.seed,a[e*4+2]=r,a[e*4+3]=i,o[e*3]=s.r/c,o[e*3+1]=s.g/c,o[e*3+2]=s.b/c,this.glowMesh.setMatrixAt(e,j),e+1}_dropGlow(e){let t=this.glows.indexOf(e.glowRec);t>=0&&(this.glows[t]=this.glows[this.glows.length-1],this.glows.pop()),e.glowRec=null,this._glowDirty=!0}stats(){let[e,t]=this.batches;return{staticFree:e.nFreeInst,staticSlotsFree:e.nFreeSlot,dynFree:t.nFreeInst,dynSlotsFree:t.nFreeSlot,dynSlots:t.slots}}canHold(e,t){return this.batches[e].canHold(t)}add(e,t){let n=e.shapeKind===`hull`,r=t;if(!this.batches[r].canHold(n)&&(r=1-t,!this.batches[r].canHold(n)))return!1;let i=this.batches[r],a=i.freeInst[--i.nFreeInst];return e.patO||this._initPattern(e),e.rb=r,e.ri=a,e.rs=-1,n?(e.rs=i.freeSlot[--i.nFreeSlot],this._writeHull(i,e.rs,e),i.mesh.setGeometryIdAt(a,i.slotGid[e.rs])):i.mesh.getGeometryIdAt(a)!==i.boxGid&&i.mesh.setGeometryIdAt(a,i.boxGid),this.setMatrix(e),this.setColor(e),i.mesh.setVisibleAt(a,!0),!0}remove(e){if(e.rb<0)return;this._remember(e),e.glowRec&&this._dropGlow(e);let t=this.batches[e.rb];t.mesh.setVisibleAt(e.ri,!1),t.freeInst[t.nFreeInst++]=e.ri,e.rs>=0&&(t.freeSlot[t.nFreeSlot++]=e.rs),e.rb=-1,e.ri=-1,e.rs=-1}transfer(e,t){if(e.rb===t||e.rb<0||!this.batches[t].canHold(e.shapeKind===`hull`))return;let n=this.batches[e.rb],r=e.ri,i=e.rs;this.add(e,t),n.mesh.setVisibleAt(r,!1),n.freeInst[n.nFreeInst++]=r,i>=0&&(n.freeSlot[n.nFreeSlot++]=i)}setPatternOrigin(e,t,n,r){let i=e.patO||=[0,0,0];i[0]=t,i[1]=n,i[2]=r,this.setMatrix(e)}_initPattern(e){let t=e.patO=[0,0,0];if(e.shapeKind===`hull`){let n=e.shape,r=n.ox||0,i=n.oy||0,a=n.oz||0;t[0]=r,t[1]=i,t[2]=a;let o=e.quaternion,s=e.position,c=this._rm;for(let n=0;n<this._rmN;n++){let l=(this._rmHead-1-n+F)%F,u=l*10;if(this._rmMat[l]===e.material&&!(Math.abs(c[u+3]-o.x)+Math.abs(c[u+4]-o.y)+Math.abs(c[u+5]-o.z)+Math.abs(c[u+6]-o.w)>1e-6)&&(N.set(r,i,a).applyQuaternion(P.set(c[u+3],c[u+4],c[u+5],c[u+6])),!(Math.abs(c[u]+N.x-s.x)+Math.abs(c[u+1]+N.y-s.y)+Math.abs(c[u+2]+N.z-s.z)>.002))){t[0]=c[u+7]+r,t[1]=c[u+8]+i,t[2]=c[u+9]+a;break}}}else e.material.pattern===A.ICE&&e.static&&(N.copy(e.position).applyQuaternion(P.copy(e.quaternion).invert()),t[0]=N.x,t[1]=N.y,t[2]=N.z)}_remember(e){let t=this._rmHead,n=t*10,r=this._rm,i=e.quaternion,a=e.patO;r[n]=e.position.x,r[n+1]=e.position.y,r[n+2]=e.position.z,r[n+3]=i.x,r[n+4]=i.y,r[n+5]=i.z,r[n+6]=i.w,r[n+7]=a?a[0]:0,r[n+8]=a?a[1]:0,r[n+9]=a?a[2]:0,this._rmMat[t]=e.material,this._rmHead=(t+1)%F,this._rmN<F&&this._rmN++}refreshShape(e){e.rb<0||e.rs<0||this._writeHull(this.batches[e.rb],e.rs,e)}_writeHull(e,t,n){let r=n.shape,i=r.t*3,a=this._staging.get(i);a||(a=new l,a.setAttribute(`position`,new m(new Float32Array(i*3),3)),a.setAttribute(`normal`,new m(new Float32Array(i*3),3)),a.setAttribute(`color`,new m(new Float32Array(i*3),3)),this._staging.set(i,a));let o=n.color,s=n.material,c=s.cutColor,u=s.color,d=Math.min(1.35,Math.max(.85,le(c)/Math.max(le(u),.01))),f=Math.max(o.r+o.g+o.b,.001),p=Math.max(u.r+u.g+u.b,.001),h=Math.abs(o.r/f-u.r/p)+Math.abs(o.g/f-u.g/p)+Math.abs(o.b/f-u.b/p),g=Math.min(1,Math.max(0,(h-.04)/.12)),_=.35+.65*g*g*(3-2*g),v=(c.r+(o.r*d-c.r)*_)/Math.max(o.r,.02),y=(c.g+(o.g*d-c.g)*_)/Math.max(o.g,.02),b=(c.b+(o.b*d-c.b)*_)/Math.max(o.b,.02);Math.abs(v-1)+Math.abs(y-1)+Math.abs(b-1)<.03&&(v*=1.03,y*=1.03,b*=1.03),D(r,v,y,b,a.attributes.position.array,a.attributes.normal.array,a.attributes.color.array),e.mesh.setGeometryAt(e.slotGid[t],a)}setMatrix(e){if(e.rb<0)return;let t=e.vis;e.shapeKind===`box`?M.set(e.size.x*t,e.size.y*t,e.size.z*t):M.set(t,t,t),j.compose(e.position,e.quaternion,M);let n=e.patO;if(n){let e=j.elements;e[3]=n[0],e[7]=n[1],e[11]=n[2]}this.batches[e.rb].mesh.setMatrixAt(e.ri,j),e.glowRec&&(this._glowDirty=!0)}setColor(e){if(e.rb<0)return;let t=e.color,n=Math.min(7,Math.round(e.frozen*7)),r=Math.min(7,Math.round(e.char*7)),i=Math.min(.95,Math.max(0,e.burning*.95)),a=e.material.pattern+(e.shapeKind===`box`?32:0)+64*n+512*r+i;se.set(t.r,t.g,t.b,a),this.batches[e.rb].mesh.setColorAt(e.ri,se)}clear(){for(let e of this.glows)e.piece.glowRec=null;this.glows.length=0,this._glowDirty=!0,this._rmN=0;for(let e of this.batches){for(let t=0;t<e.instances;t++)e.mesh.setVisibleAt(t,!1);e.nFreeInst=e.instances;for(let t=0;t<e.instances;t++)e.freeInst[e.instances-1-t]=t;e.nFreeSlot=e.slots;for(let t=0;t<e.slots;t++)e.freeSlot[e.slots-1-t]=t}}},I={convBudget:50,sliceBudget:40,sliceMs:4,supportGap:.045,minContactArea:.003,groundTol:.15,refMass:220,maxDv:28,maxSpin:18,rubbleAfter:3,rubbleMinVolume:.02,smallVolume:.004,fadeTime:.3,fxPerFrame:6,burnCap:140,collapseDelay:.035,shatterBudget:8,rubbleReserve:.25},Te=new T(0,1,0),Ee=t(65535,e.TERRAIN|e.STATIC|e.DEBRIS|e.SMALL),L=2,De=(e,t)=>(e+4096)*8192+(t+4096),R=new T,z=new T,B=new T,V=new T,H=new c,U={x:0,y:0,z:0},W={x:0,y:0,z:0},G={x:0,y:0,z:0},K=new Float64Array(144),q=new Float64Array(144),J=new Float64Array(768),Y=[0,0,0];function X(e,t,n,r,i,a){let o=e.x,s=e.y,c=e.z,l=e.w,u=2*(s*r-c*n),d=2*(c*t-o*r),f=2*(o*n-s*t);i[a]=t+l*u+(s*f-c*d),i[a+1]=n+l*d+(c*u-o*f),i[a+2]=r+l*f+(o*d-s*u)}var Oe=class{constructor(e,t){this.sys=e,this.id=t,this.kind=`piece`,this.alive=!0,this.material=null,this.static=!0,this.body=null,this.collider=null,this.structure=null,this.hp=1,this.maxHp=1,this.mass=1,this.volume=0,this.size=null,this.radius=.5,this.position=new T,this.quaternion=new c,this.heat=0,this.burning=0,this.frozen=0,this.char=0,this.wet=0,this.thrower=null,this.heldBy=null,this.combatant=null,this.shapeKind=`box`,this.shape=null,this.color=new a,this.rb=-1,this.ri=-1,this.rs=-1,this.vis=1,this.links=[],this.grounded=!1,this.gref=0,this.anchors=null,this.dependents=null,this.aabb=new Float32Array(6),this.gx0=0,this.gz0=0,this.gx1=-1,this.gz1=-1,this.listIndex=-1,this.dynIndex=-1,this.bornAt=0,this.sleepT=0,this.fade=0,this.fading=!1,this.lent=!1,this.lentFade=1,this.queued=!1,this.small=!1,this.rubble=!1,this.breakEmitted=!1,this.pendingBreak=!1,this.lastImpactT=-9,this.lastImpact=0,this.lastHitT=-9,this.lastHitTarget=null,this.qstamp=0,this.bstamp=0,this.cutStamp=0,this.madeStamp=0,this.madeSide=0,this.supportA=0,this.colorQueued=!1,this._sd=0,this.colorT=0,this.spreadT=0,this.frostQ=0,this.charQ=0}onContactForce(e,t){this.alive&&!this.static&&this.sys._onContact(this,e,t)}},ke=class{constructor(e){this.game=e,this.materials=oe(),this.list=[],this.dyn=[],this.burning=new Set,this.structures=new Set,this.renderer=new we(e),this._warm=new Set,this._frosty=new Set,this._grid=new Map,this._nextId=0,this._nextStruct=0,this._qstamp=1,this._bstamp=1,this._cutStamp=1,this._queue=[],this._queuePool=[],this._queueDirty=!1,this._pendingCuts=[],this._silent=!1,this._dirtyStructs=new Set,this._budget=I.convBudget,this._sliceBudget=I.sliceBudget,this._sliceMs=I.sliceMs,this._fxLeft=I.fxPerFrame,this._fading=0,this._shatterBudget=I.shatterBudget,this._pendingBreaks=[],this._breakPool=[],this._rubble=new Set,this._gatherStack=[],this._gatherDepth=0,this._cP=Array(512).fill(null),this._cO=Array(512).fill(null),this._cI=new Float32Array(512),this._cN=0,this._colorDirty=[],this._warned={},this._queueSort=(e,t)=>e.t-t.t||e.key-t.key}init(e){let t=this.game,n=t.quality||{},r=t.qualityName;this.maxDynamic=n.maxDynamicPieces||220,this.hq=r===`high`,r!==`high`&&(I.sliceBudget=r===`low`?16:24,I.sliceMs=r===`low`?2:3,I.burnCap=r===`low`?60:90,I.shatterBudget=4),this._sliceBudget=I.sliceBudget,this._sliceMs=I.sliceMs;let i=r===`high`?1024:r===`low`?512:768;this._rubbleReserve=Math.round(i*I.rubbleReserve),this.renderer.init(e,{staticInstances:r===`low`?3072:4096,staticSlots:i,dynamicInstances:this.maxDynamic+160,dynamicSlots:n.maxDebrisSlots||340}),t.terrain?.onChange?.((e,t,n,r)=>this._onTerrainChange(e,t,n,r)),this._prewarm()}_prewarm(){if(this.game.physics?.world){this._silent=!0;try{let e=new T(0,-900,0),t=new T(.8,.6,.5),n=this.createStructure(`prewarm`);for(let r=0;r<3;r++){let r=this.spawnBox({pos:e,size:t,material:`stone`,structure:n}),i=this.spawnBox({pos:R.set(.8,-900,0),size:t,material:`stone`,structure:n});this.finalizeStructure(n);let a=new o().setFromNormalAndCoplanarPoint(z.set(.6,1,.2).normalize(),e);this.slice(a,e,2);for(let e of this.list.slice())if(e.alive&&e.position.y<-800&&e.shapeKind===`hull`&&e.volume>.02){this.shatter(e,null,50);break}for(let e of this.list.slice())e.position.y<-800&&this._destroy(e);r&&this._destroy(r),i&&this._destroy(i)}this.structures.delete(n),this._dirtyStructs.clear(),this._pendingCuts.length=0;for(let e of this._queue)e.p=null,this._queuePool.push(e);this._queue.length=0}catch(e){this.game.reportError?.(`pieces prewarm`,e)}this._silent=!1,this._budget=I.convBudget,this._sliceBudget=I.sliceBudget,this._sliceMs=I.sliceMs,this._fxLeft=I.fxPerFrame,this._shatterBudget=I.shatterBudget}}createStructure(e=`structure`){let t={id:++this._nextStruct,name:e,pieces:new Set,dirty:!1,finalized:!1};return this.structures.add(t),t}spawnBox(e){let t=e.size;return!t||!(t.x>.005&&t.y>.005&&t.z>.005)?null:this._spawn(e,`box`,null,e.pos,e.quat,e.static!==!1)}spawnConvex(e){let t=e.points;if(!t||t.length<12)return null;let n=k(t,t.length/3|0);if(!n)return null;let r=e.quat||H.identity();return X(r,n.ox,n.oy,n.oz,Y,0),B.set(e.pos.x+Y[0],e.pos.y+Y[1],e.pos.z+Y[2]),this._spawn(e,`hull`,n,B,r,e.static===!0)}_material(e){return e&&typeof e==`object`?e:this.materials[e]||this.materials.stone}_spawn(e,t,n,r,i,a){let o=this.game,s=o.physics;if(!s?.world||s.dead)return null;let c=t===`hull`,l=this._material(e.material),u=this.renderer;if(a&&!u.canHold(0,c)&&(this._evictRubble(c),c&&!u.canHold(0,!0)&&(a=!1)),!a&&!u.canHold(1,c)&&this._makeRoom(c),!u.canHold(+!a,c)&&!u.canHold(+!!a,c)&&!this._makeRoom(c))return this._warnOnce(`full`,`[pieces] render capacity exhausted`),null;let d=new Oe(this,++this._nextId);d.material=l,d.shapeKind=t,d.static=a,d.position.copy(r),i?d.quaternion.copy(i):d.quaternion.identity(),d.color.copy(e.color?e.color.isColor?e.color:Ae.set(e.color):l.color);let p;c?(d.shape=n,p=n.volume,d.radius=n.radius):(d.size=new T().copy(e.size),p=d.size.x*d.size.y*d.size.z,d.radius=.5*d.size.length()),d.volume=p,d.mass=Math.max(.05,p*l.density),d.small=p<I.smallVolume,d.maxHp=e.hp??l.hp*C(Math.cbrt(p/.125),.35,2.5),d.hp=d.maxHp,d.bornAt=o.time.now;let m=(a?w.RigidBodyDesc.fixed():w.RigidBodyDesc.dynamic()).setTranslation(d.position.x,d.position.y,d.position.z).setRotation(d.quaternion);a||(m.setLinearDamping(.02).setAngularDamping(.12),e.linvel&&m.setLinvel(e.linvel.x,e.linvel.y,e.linvel.z),e.angvel&&m.setAngvel(e.angvel));let h=s.createBody(m);h.userData=d;let g;g=c?w.ColliderDesc.convexHull(n.pts):w.ColliderDesc.cuboid(d.size.x/2,d.size.y/2,d.size.z/2),d.friction=e.friction??l.friction,g.setDensity(l.density).setFriction(d.friction).setRestitution(l.restitution).setCollisionGroups(a?f.staticPiece:d.small?f.small:f.debris),a||this._setEvents(g,d.mass,!0);let _=null;try{_=s.createCollider(g,h,d)}catch{_=null}return!_||!(_.volume()>1e-7)?(s.removeBody(h),null):(d.body=h,d.collider=_,d.listIndex=this.list.length,this.list.push(d),u.add(d,+!a)?(a?(this._computeAabb(d),this._gridInsert(d),e.structure&&(d.structure=e.structure,e.structure.pieces.add(d))):(this._capOne(),d.dynIndex=this.dyn.length,this.dyn.push(d),d.structure=e.structure||null),d):(this._destroy(d),null))}_setEvents(e,t,n){let r=Math.max(15,t*.6)*72;n?e.setActiveEvents(w.ActiveEvents.CONTACT_FORCE_EVENTS).setContactForceEventThreshold(r):(e.setActiveEvents(w.ActiveEvents.CONTACT_FORCE_EVENTS),e.setContactForceEventThreshold(r))}remove(e){e&&e.alive&&this._destroy(e)}_destroy(e){if(!e.alive)return;e.alive=!1,e.rubble&&this._rubble.delete(e),e.static?this._leaveStatic(e):this._dynRemove(e),e.fading&&(this._fading--,e.fading=!1,e.fade=0),this.burning.delete(e),this._warm.delete(e),this._frosty.delete(e),e.body&&this.game.physics.removeBody(e.body),e.body=null,e.collider=null,this.renderer.remove(e);let t=e.listIndex,n=this.list.pop();n!==e&&t>=0&&(this.list[t]=n,n.listIndex=t),e.listIndex=-1}_dynRemove(e){let t=e.dynIndex;if(t<0)return;let n=this.dyn.pop();n!==e&&(this.dyn[t]=n,n.dynIndex=t),e.dynIndex=-1}_leaveStatic(e){this._gridRemove(e);let t=e.structure;if(t){for(let t=0;t<e.links.length;t++){let n=e.links[t],r=n.links.indexOf(e);r>=0&&(n.links[r]=n.links[n.links.length-1],n.links.pop())}t.pieces.delete(e),t.finalized&&(t.dirty=!0,this._dirtyStructs.add(t))}if(e.links.length=0,e.dependents){for(let t of e.dependents){if(!t.anchors)continue;let n=t.anchors.indexOf(e);n>=0&&t.anchors.splice(n,1),t.structure&&t.alive&&t.static&&(t.structure.dirty=!0,this._dirtyStructs.add(t.structure))}e.dependents=null}if(e.anchors){for(let t of e.anchors)if(t.dependents){let n=t.dependents.indexOf(e);n>=0&&t.dependents.splice(n,1)}e.anchors=null}this._wakeRubbleAbove(e)}_wakeRubbleAbove(e){let t=e.aabb,n=.06,r=this._gatherBox(t[0]-n,t[2]-n,t[3]+n,t[5]+n);for(let i=0;i<r.length;i++){let a=r[i];if(a===e||!a.alive||!a.static||a.structure||!a.rubble)continue;let o=a.aabb;o[1]<t[1]+.05||o[1]>t[4]+n||o[0]>t[3]+n||o[3]<t[0]-n||o[2]>t[5]+n||o[5]<t[2]-n||this._enqueue(a,null,null,.04+Math.random()*.05,0)}this._gatherEnd()}makeDynamic(e,t=null,n=null,r=null){return!e||!e.alive?!1:e.static?r&&r.immediate||this._budget>0?(this._convert(e,t,n),!0):(this._enqueue(e,t,n,0,r?.key??0),!0):(t&&this._applyImpulse(e,t,n),!0)}_convert(e,t,n){if(!e.alive||!e.static)return;this._budget--,this._leaveStatic(e),e.rubble&&this._rubble.delete(e),e.static=!1,e.rubble=!1,e.grounded=!1,e.body.setBodyType(w.RigidBodyType.Dynamic,!0),e.body.setLinearDamping(.02),e.body.setAngularDamping(.12),e.collider.setCollisionGroups(e.small?f.small:f.debris),this._setEvents(e.collider,e.mass,!1),this._capOne(),e.dynIndex=this.dyn.length,this.dyn.push(e),e.sleepT=0,e.bornAt=this.game.time.now;let r=e.shapeKind===`hull`;this.renderer.canHold(1,r)||this._makeRoom(r,1,e),this.renderer.transfer(e,1),t&&this._applyImpulse(e,t,n)}_toRubble(e){e.alive&&!e.static&&!e.fading&&e.body&&(this._dynRemove(e),e.static=!0,e.rubble=!0,e.structure=null,this._rubble.add(e),e.body.setBodyType(w.RigidBodyType.Fixed,!1),e.collider.setCollisionGroups(f.staticPiece),e.collider.setActiveEvents(w.ActiveEvents.NONE),e.body.translation(e.position),e.body.rotation(e.quaternion),this._computeAabb(e),this._gridInsert(e),this.renderer.transfer(e,0),this.renderer.setMatrix(e))}_applyImpulse(e,t,n){let r=e.body;if(!r)return;let i=Math.max(e.mass,.2),a=t.length();if(!(a>0)||!Number.isFinite(a))return;let o=a/i>I.maxDv?I.maxDv*i/a:1;G.x=t.x*o,G.y=t.y*o,G.z=t.z*o,n?r.applyImpulseAtPoint(G,n,!0):r.applyImpulse(G,!0);let s=r.angvel(W),c=Math.hypot(s.x,s.y,s.z);if(c>I.maxSpin){let e=I.maxSpin/c;W.x=s.x*e,W.y=s.y*e,W.z=s.z*e,r.setAngvel(W,!0)}}_enqueue(e,t,n,r,i){if(!e.alive||!e.static)return;let a=this.game.time.now;if(e.queued){for(let i of this._queue)if(i.p===e){t&&(!i.hasImp||t.lengthSq()>i.imp.lengthSq())&&(i.imp.copy(t),i.hasImp=!0,n&&i.pt.copy(n),i.hasPt=!!n),i.t=Math.min(i.t,a+r),this._queueDirty=!0;break}return}let o=this._queuePool.pop()||{p:null,t:0,key:0,imp:new T,pt:new T,hasImp:!1,hasPt:!1};o.p=e,o.t=a+r,o.key=i,o.hasImp=!!t,t&&o.imp.copy(t),o.hasPt=!!n,n&&o.pt.copy(n),e.queued=!0,this._queue.push(o),this._queueDirty=!0}_processQueue(){let e=this._queue;if(!e.length)return;this._queueDirty&&=(e.sort(this._queueSort),!1);let t=this.game.time.now,n=0;for(;n<e.length&&this._budget>0;){let r=e[n];if(r.t>t)break;let i=r.p;i.queued=!1,i.alive&&i.static&&this._convert(i,r.hasImp?r.imp:null,r.hasImp&&r.hasPt?r.pt:null),r.p=null,this._queuePool.push(r),n++}n>0&&(e.copyWithin(0,n),e.length-=n)}_computeAabb(e){let t=this._worldPoints(e,K),n=e.aabb;n[0]=n[1]=n[2]=1/0,n[3]=n[4]=n[5]=-1/0;for(let e=0;e<t;e++){let t=K[e*3],r=K[e*3+1],i=K[e*3+2];t<n[0]&&(n[0]=t),r<n[1]&&(n[1]=r),i<n[2]&&(n[2]=i),t>n[3]&&(n[3]=t),r>n[4]&&(n[4]=r),i>n[5]&&(n[5]=i)}}_gridInsert(e){let t=e.aabb;e.gx0=Math.floor(t[0]/L),e.gz0=Math.floor(t[2]/L),e.gx1=Math.min(e.gx0+16,Math.floor(t[3]/L)),e.gz1=Math.min(e.gz0+16,Math.floor(t[5]/L));for(let t=e.gx0;t<=e.gx1;t++)for(let n=e.gz0;n<=e.gz1;n++){let r=De(t,n),i=this._grid.get(r);i||(i=[],this._grid.set(r,i)),i.push(e)}}_gridRemove(e){if(!(e.gx1<e.gx0)){for(let t=e.gx0;t<=e.gx1;t++)for(let n=e.gz0;n<=e.gz1;n++){let r=this._grid.get(De(t,n));if(!r)continue;let i=r.indexOf(e);i>=0&&(r[i]=r[r.length-1],r.pop())}e.gx1=e.gx0-1}}_gatherArr(){let e=this._gatherStack[this._gatherDepth];return e||(e=[],this._gatherStack[this._gatherDepth]=e),this._gatherDepth++,e.length=0,e}_gatherEnd(){this._gatherDepth--}_gatherBox(e,t,n,r){let i=this._gatherArr(),a=++this._qstamp,o=Math.floor(e/L),s=Math.floor(n/L),c=Math.floor(t/L),l=Math.floor(r/L);for(let e=o;e<=s;e++)for(let t=c;t<=l;t++){let n=this._grid.get(De(e,t));if(n)for(let e=0;e<n.length;e++){let t=n[e];t.qstamp!==a&&(t.qstamp=a,i.push(t))}}return i}_gather(e,t){let n=this._gatherBox(e.x-t,e.z-t,e.x+t,e.z+t),r=0;for(let i=0;i<n.length;i++){let a=n[i],o=a.aabb,s=Math.max(o[0]-e.x,0,e.x-o[3]),c=Math.max(o[1]-e.y,0,e.y-o[4]),l=Math.max(o[2]-e.z,0,e.z-o[5]);s*s+c*c+l*l<=t*t&&a.alive&&(n[r++]=a)}n.length=r;let i=this.dyn,a=e.x,o=e.y,s=e.z;for(let e=0;e<i.length;e++){let r=i[e],c=r.position,l=c.x-a,u=c.y-o,d=c.z-s,f=t+r.radius;l*l+u*u+d*d<=f*f&&!r.fading&&n.push(r)}return n}forEachInSphere(e,t,n){let r=this._gather(e,t);try{for(let t=0;t<r.length;t++){let i=r[t];i.alive&&n(i,i.position.distanceTo(e))}}finally{this._gatherEnd()}}_worldPoints(e,t){let n=e.quaternion,r=e.position;if(e.shapeKind===`box`){let i=e.size.x/2,a=e.size.y/2,o=e.size.z/2;for(let e=0;e<8;e++)X(n,e&1?i:-i,e&2?a:-a,e&4?o:-o,t,e*3),t[e*3]+=r.x,t[e*3+1]+=r.y,t[e*3+2]+=r.z;return 8}let i=e.shape,a=i.pts;for(let e=0;e<i.n;e++)X(n,a[e*3],a[e*3+1],a[e*3+2],t,e*3),t[e*3]+=r.x,t[e*3+1]+=r.y,t[e*3+2]+=r.z;return i.n}_worldAxes(e,t,n){let r=e.quaternion;if(e.shapeKind===`box`)return X(r,1,0,0,t,n*3),X(r,0,1,0,t,n*3+3),X(r,0,0,1,t,n*3+6),n+3;let i=E(e.shape),a=Math.min(i.length/3,80);for(let e=0;e<a;e++)X(r,i[e*3],i[e*3+1],i[e*3+2],t,(n+e)*3);return n+a}_touchArea(e,t,n=I.supportGap){let r=e.aabb,i=t.aabb;if(r[0]>i[3]+n||i[0]>r[3]+n||r[1]>i[4]+n||i[1]>r[4]+n||r[2]>i[5]+n||i[2]>r[5]+n)return 0;let a=this._worldPoints(e,K),o=this._worldPoints(t,q),s=this._worldAxes(e,J,0);s=this._worldAxes(t,J,s);let c=1/0;for(let e=0;e<s;e++){let t=J[e*3],r=J[e*3+1],i=J[e*3+2],s=1/0,l=-1/0,u=1/0,d=-1/0;for(let e=0;e<a;e++){let n=t*K[e*3]+r*K[e*3+1]+i*K[e*3+2];n<s&&(s=n),n>l&&(l=n)}for(let e=0;e<o;e++){let n=t*q[e*3]+r*q[e*3+1]+i*q[e*3+2];n<u&&(u=n),n>d&&(d=n)}if(Math.max(u-l,s-d)>n)return 0;let f=Math.min(l,d)-Math.max(s,u);Z[e*5]=f,Z[e*5+1]=s,Z[e*5+2]=l,Z[e*5+3]=u,Z[e*5+4]=d,f<c&&(c=f)}let l=0;for(let n=0;n<s;n++){if(Z[n*5]>c+.01)continue;let r=J[n*3],i=J[n*3+1],s=J[n*3+2],u=Z[n*5+1],d=Z[n*5+2],f=Z[n*5+3],p=Z[n*5+4],m=u+d<f+p,h=m?d:u,g=m?f:p,_=(h+g)*.5,v=Math.max(.012,Math.abs(h-g)*.5+.006);Math.abs(r)<.9?z.set(0,s,-i):z.set(-s,0,r),z.normalize(),B.set(i*z.z-s*z.y,s*z.x-r*z.z,r*z.y-i*z.x);let y=Be(e,K,a,r,i,s,z,B,_-v,_+v,Me);if(y<3)continue;let b=Be(t,q,o,r,i,s,z,B,_-v,_+v,Ne);if(b<3)continue;let x=He(Me,y,Pe),S=He(Ne,b,Fe);if(x<3||S<3)continue;let C=Ge(Pe,x,Fe,S);C>l&&(l=C)}let u=Math.max(e.volume,1e-6)**(2/3),d=Math.max(t.volume,1e-6)**(2/3);return l>=.04*Math.min(u,d)?l:0}_computeGround(e){let t=this.game.terrain;if(!t){e.grounded=!1;return}let n=this._worldPoints(e,K),r=1/0;for(let e=0;e<n;e++)r=Math.min(r,K[e*3+1]);let i=1/0,a=-1/0;for(let e=0;e<n;e++){let n=K[e*3+1];if(n>r+.08)continue;let o=t.heightAt(K[e*3],K[e*3+2]);i=Math.min(i,n-o),a=Math.max(a,o)}let o=t.heightAt(e.position.x,e.position.z);i=Math.min(i,r-o),e.grounded=i<I.groundTol,e.gref=a}_extentAlong(e,t,n,r,i){let a=this._worldPoints(e,K),o=-1/0;for(let e=0;e<a;e++)o=Math.max(o,t*K[e*3]+n*K[e*3+1]+r*K[e*3+2]+i);return o}_bottomArea(e,t){let n=this._worldPoints(e,K),r=0;for(let e=0;e<n;e++)K[e*3+1]>t+.03||(je[r*2]=K[e*3],je[r*2+1]=K[e*3+2],r++);return We(je,r)}_shapeOf(e){return e.shapeKind===`hull`?e.shape:O(e.size.x,e.size.y,e.size.z)}finalizeStructure(e){if(!e)return;let t=[];for(let n of e.pieces)n.alive&&n.static&&t.push(n);for(let e of t)e.links.length=0,this._computeGround(e);let n=I.supportGap;for(let r=0;r<t.length;r++){let i=t[r],a=i.aabb,o=this._gatherBox(a[0]-n,a[2]-n,a[3]+n,a[5]+n);for(let t=0;t<o.length;t++){let n=o[t];n.structure!==e||n.id<=i.id||!n.alive||!n.static||this._touchArea(i,n)>I.minContactArea&&(i.links.push(n),n.links.push(i))}this._gatherEnd()}for(let n of t){if(n.grounded)continue;let t=n.aabb,r=I.supportGap,i=this._gatherBox(t[0]-r,t[2]-r,t[3]+r,t[5]+r);for(let r=0;r<i.length;r++){let a=i[r];a.structure===e||!a.alive||!a.static||a.aabb[1]>t[1]+.05||this._touchArea(n,a)>I.minContactArea&&((n.anchors||=[]).push(a),(a.dependents||=[]).push(n))}this._gatherEnd()}e.finalized=!0,this._checkStructure(e,!0)}_checkStructure(e,t=!1){e.dirty=!1;let n=++this._bstamp,r=this._gatherArr();for(let t of e.pieces)t.alive&&t.static&&(t.grounded||t.anchors&&t.anchors.length)&&(t.bstamp=n,r.push(t));for(let e=0;e<r.length;e++){let t=r[e];for(let e=0;e<t.links.length;e++){let i=t.links[e];i.bstamp!==n&&i.alive&&i.static&&(i.bstamp=n,r.push(i))}}this._gatherEnd();let i=1/0,a=this._gatherArr();for(let t of e.pieces)t.alive&&t.static&&t.bstamp!==n&&!t.queued&&(a.push(t),i=Math.min(i,t.aabb[1]));let o=e.lastCut&&this.game.time.now-e.lastCut.t<.6?e.lastCut:null;for(let e=0;e<a.length;e++){let n=a[e],r=t?0:(n.aabb[1]-i)*I.collapseDelay+Math.random()*.03,s=null;if(o){let e=o.n.dot(n.position)+o.d>=0?1:-1;s=V.copy(o.n).multiplyScalar(e*Math.min(1,o.sep*.35)),o.n.y*e>.05&&o.n.y*e<.97&&(z.set(0,-1,0).addScaledVector(o.n,o.n.y).normalize(),s.addScaledVector(z,Math.min(2.5,o.sep*.8))),s.multiplyScalar(n.mass)}this._enqueue(n,s,null,r,n.aabb[1])}this._gatherEnd()}_onTerrainChange(e,t,n,r){let i=this.game.terrain;if(!i||!this.list.length||i.version===this._terrainVersion)return;this._terrainVersion=i.version;let a=i.xOf(e)-.5,o=i.xOf(n)+.5,s=i.zOf(t)-.5,c=i.zOf(r)+.5,l=this._gatherBox(a,s,o,c).slice();this._gatherEnd();for(let e of l){if(!e.alive||!e.static||e.combatant)continue;let t=e.aabb;if(t[3]<a||t[0]>o||t[5]<s||t[2]>c)continue;let n=e.grounded,r=e.gref;if(this._computeGround(e),n&&e.gref-r>.3){let t=e.gref-r;e.gref=r,V.set(0,Math.min(8,t*6+3)*e.mass,0),this.makeDynamic(e,V,null,{key:0})}else n!==e.grounded&&e.structure&&(e.structure.dirty=!0,this._dirtyStructs.add(e.structure)),!e.grounded&&n&&!e.structure&&!e.rubble&&this._enqueue(e,null,null,.02,0),!e.grounded&&e.rubble&&this._enqueue(e,null,null,.02,0),e.grounded&&(e.gref=Math.min(e.gref,r))}}_strength(e){let t=e.material,n=t.strength*C((e.mass/400)**.35,.5,3);return e.frozen>.3?n*=.5:t.brittle&&(n*=.85),n}_looseDv(e){let t=e.material,n=t.strength/I.refMass*C((e.mass/400)**.25,.6,2);return e.frozen>.3?n*=.5:t.brittle&&(n*=.85),n}applyImpulseSphere(e,t,n,r={}){if(!(t>0)||!(n>0))return 0;let i=r.dir||null,a=r.coneCos??.5,o=r.up??.15,s=r.owner??null,c=r.damage||0,l=r.breakStatic!==!1,u=Math.max(25,600*t*t),d=this._sortByDistance(this._gather(e,t),e),f=0;try{for(let r=0;r<d.length;r++){let p=d[r];if(!p.alive||p.heldBy||p.combatant&&p.combatant.alive||p.fading)continue;R.copy(p.position).sub(e);let m=R.length(),h=Math.max(0,m-p.radius*.6);if(h>t||(m>1e-4?R.multiplyScalar(1/m):R.copy(Te),i&&R.dot(i)<a&&m>p.radius))continue;let g=1-h/t;z.copy(i||R).multiplyScalar(1-o).addScaledVector(Te,o).normalize();let _=p.mass,v=n*g*(Math.min(_,u)/_)/(1+_/5e3);if(p.static){let t=this._looseDv(p);if(l&&v>t)V.copy(z).multiplyScalar(Math.min(v,I.maxDv)*_),s&&(p.thrower=s),this._knockLoose(p,V,e,h);else{let n=c*g*.7+v/t*30*g;n>.5&&this._damage(p,n,`blast`,e,s,l)}}else V.copy(z).multiplyScalar(Math.min(v,I.maxDv)*_),s&&(p.thrower=s),this._applyImpulse(p,V,null),c>0&&this._damage(p,c*g*.6,`blast`,e,s,!0);f++}}finally{this._gatherEnd()}return f}_sortByDistance(e,t){if(e.length>1){for(let n=0;n<e.length;n++)e[n]._sd=e[n].position.distanceToSquared(t);e.sort(Ke)}return e}_knockLoose(e,t,n,r=0){e.alive&&e.static&&(e.queued||(this._emitBreak({piece:e,point:n?n.clone():e.position.clone()}),this._fx(e.material.fx.burst,e.material.fx.brk,e.position,Math.min(1.5,.4+e.radius*.5),.6)),this.makeDynamic(e,t,null,{key:r}))}damagePiece(e,t,n=`impact`,r=null,i=null){e&&e.alive&&t>0&&this._damage(e,t,n,r,i,!0)}_damage(e,t,n,r,i,a){if(e.combatant&&e.combatant.alive){this.game.worldFX?.damage?.(e.combatant,t,n,i,r||e.position,null);return}if(n===`fire`){this._addHeat(e,t*.04);return}if(n===`cold`){this._addFrost(e,t*.03);return}let o=e.material,s=(o.brittle?1.6:1)*(e.frozen>.3?1.5:1);n===`cut`&&(s*=1.3),n===`shock`&&o.sound===`wood`&&this._addHeat(e,t*.02),e.hp-=t*s,e.hp<=0&&a&&this._break(e,r,t*s)}_break(e,t,n){if(e.alive){if(e.material.sound===`leaf`||e.volume<.012)this._crumble(e,t);else if(this._shatterBudget<=0){if(!e.static&&this.dyn.length-this._fading>=this.maxDynamic){this._crumble(e,t);return}this._deferBreak(e,t,n)}else this._shatterBudget--,this.shatter(e,t||e.position,Math.max(n,40))}}_deferBreak(e,t,n){if(e.pendingBreak||this._pendingBreaks.length>=64)return;let r=this._breakPool.pop()||{p:null,pt:new T,e:0};r.p=e,r.pt.copy(t||e.position),r.e=n,e.pendingBreak=!0,this._pendingBreaks.push(r)}_processPendingBreaks(){let e=this._pendingBreaks,t=0;for(;t<e.length&&this._shatterBudget>0;){let n=e[t++],r=n.p;n.p=null,this._breakPool.push(n),r.alive&&(r.pendingBreak=!1,r.hp<=0&&this._break(r,n.pt,n.e))}t>0&&(e.copyWithin(0,t),e.length-=t)}_crumble(e,t){let n=t||e.position;e.static&&this._emitBreak({piece:e,point:n.clone()}),this._fx(e.material.fx.burst,e.material.fx.brk,n,Math.min(1.6,.5+e.radius),.7,!0),this._destroy(e)}shatter(e,t=null,n=100){let r=e;if(!r||!r.alive)return[];let i=r.material;if(r.volume<.00375)return this._crumble(r,t),[];let a=Math.round(2+r.volume/.02)+(i.brittle?2:0);i.sound===`wood`&&(a=Math.min(a,3)),a=C(a,2,this.hq?8:6);let o=this._shapeOf(r),s=null;t&&(H.copy(r.quaternion).invert(),R.copy(t).sub(r.position).applyQuaternion(H),s=[R.x,R.y,R.z]);let c=te(o,s,a,Math.random,{minVolume:re,minThickness:.03});if(c.length<2)return this._crumble(r,t),[];if(this._makeRoom(!0,c.length,r),!r.alive||!r.static&&!r.body)return[];let l=0,u=0,d=0;if(!r.static){let e=r.body.linvel(U);l=e.x,u=e.y,d=e.z}let f=B.copy(r.position),p=H.copy(r.quaternion),m=f.clone(),h=p.clone(),g=t?t.clone():m.clone(),_=r.static,v=r.structure,y=r.thrower,b=r.char,x=r.frozen,S=r.color.clone(),w=C(n/Math.max(r.mass,1)*.6,1.2,7);_&&this._emitBreak({piece:r,point:g.clone()}),this._destroy(r);let ee=[],E=new T,D={x:0,y:0,z:0};for(let e of c){X(h,e.ox,e.oy,e.oz,Y,0);let t=new T(m.x+Y[0],m.y+Y[1],m.z+Y[2]);E.copy(t).sub(g);let n=E.length()||1;E.multiplyScalar(w*(.6+Math.random()*.6)/n),E.x+=l,E.y+=u+w*.35,E.z+=d,D.x=(Math.random()-.5)*8,D.y=(Math.random()-.5)*8,D.z=(Math.random()-.5)*8;let r=this._spawn({material:i,color:S,linvel:E,angvel:D,structure:v},`hull`,e,t,h,!1);r&&(r.thrower=y,r.char=b,r.frozen=x,(b>0||x>0)&&this.renderer.setColor(r),ee.push(r))}return this._fx(i.fx.burst,i.fx.brk,g,Math.min(1.8,.6+Math.cbrt(r.volume)),.9,!0),i.fx.burst!==`dustPuff`&&r.volume>.05&&this.game.particles?.burst?.(`dustPuff`,g,Math.min(1.5,Math.cbrt(r.volume)*1.2)),ee}slice(e,t,n,r={}){if(!(n>0)||!e)return 0;let i=performance.now(),a=this._sortByDistance(this._gather(t,n),t),o=++this._cutStamp,s=r.maxPieces??(n<2?8:96),c=0,l=null;try{let t=0;for(let n=0;n<a.length;n++){let i=a[n];!i.alive||i.heldBy||i.fading||i.combatant&&i.combatant.alive&&!r.includeCombatants||Math.abs(e.distanceToPoint(i.position))>i.radius||(i.cutStamp=o,a[t++]=i)}a.length=Math.min(t,s);for(let t=0;t<a.length;t++){let s=a[t];if(s.alive){if(this._sliceBudget<=0||performance.now()-i>this._sliceMs){this._pendingCuts.length<(n<2?6:16)&&(l={plane:e.clone(),opts:{owner:r.owner??null,separation:r.separation},stamp:o,list:a.slice(t)},this._pendingCuts.push(l));break}this._slicePiece(s,e,r,o)&&(c++,this._sliceBudget--)}}}finally{this._gatherEnd()}return this._sliceMs-=performance.now()-i,c+(l?l.list.length:0)}_processPendingCuts(){let e=this._pendingCuts,t=performance.now(),n=I.sliceMs*1.5;for(;e.length;){let r=e[0];for(;r.list.length;){if(performance.now()-t>n)return;let e=r.list.pop();!e.alive||e.heldBy||e.fading||Math.abs(r.plane.distanceToPoint(e.position))>e.radius||this._slicePiece(e,r.plane,r.opts,r.stamp)}e.shift()}}slicePiece(e,t,n={}){if(!e||!e.alive)return!1;let r=++this._cutStamp;return e.cutStamp=r,this._slicePiece(e,t,n,r)}_slicePiece(e,t,n,r){H.copy(e.quaternion).invert(),R.copy(t.normal).applyQuaternion(H);let i=t.constant+t.normal.dot(e.position),a=this._shapeOf(e),o=ne(a,R.x,R.y,R.z,i);if(!o.cut)return!1;let s=e.material,c=B.copy(e.position).addScaledVector(t.normal,-t.distanceToPoint(e.position)).clone();if(!o.pos&&!o.neg)return this._crumble(e,c),!0;if(o.pos&&o.neg||this._fx(s.fx.burst,null,c,.3,0),this._makeRoom(!0,o.pos&&o.neg?2:1,e),!e.alive||!e.static&&!e.body)return!0;let l=e.static,u=e.position.clone(),d=e.quaternion.clone(),f=e.aabb[1],p=0,m=0,h=0,g=0,_=0,v=0;if(!l){let t=e.body.linvel(U);p=t.x,m=t.y,h=t.z;let n=e.body.angvel(W);g=n.x,_=n.y,v=n.z}let y=l?e.links.slice():null,b=l?this._bottomArea(e,f):0,x=l&&e.anchors?e.anchors.slice():null,S=e.grounded,C=e.structure,w={thrower:n.owner||e.thrower,heat:e.heat,burning:e.burning,frozen:e.frozen,char:e.char,wet:e.wet},ee=e.hp/e.maxHp,E=e.material.friction,D=e.color.clone();this._destroy(e);let O=o.pos&&o.neg?n.separation??1.5:0,te=[o.pos,o.neg],k=[null,null];for(let e=0;e<2;e++){let n=te[e];if(!n)continue;X(d,n.ox,n.oy,n.oz,Y,0);let i=new T(u.x+Y[0],u.y+Y[1],u.z+Y[2]),a=null,o=null;if(!l){let n=Y[0],r=Y[1],i=Y[2],s=e===0?1:-1;a=new T(p+(_*i-v*r),m+(v*n-g*i),h+(g*r-_*n)).addScaledVector(t.normal,s*O*.5),o={x:g,y:_,z:v}}let c=this._spawn({material:s,color:D,structure:l?C:null,linvel:a,angvel:o,friction:Math.max(.25,E*.6)},`hull`,n,i,d,l);c&&(c.madeStamp=r,c.madeSide=e,c.thrower=w.thrower,c.heat=w.heat,c.frozen=w.frozen,c.char=w.char,c.wet=w.wet,c.hp=Math.max(1,c.maxHp*ee),l||(c.structure=C),w.burning>0&&(c.burning=w.burning,this.burning.add(c)),c.frozen>0&&this._frosty.add(c),(c.char>0||c.frozen>0||c.burning>0)&&this.renderer.setColor(c),k[e]=c)}if(l){let e=t.normal.x,n=t.normal.y,r=t.normal.z,i=t.constant;for(let t=0;t<2;t++){let a=k[t];if(!a||!a.static)continue;let o=t===0?1:-1;if(y)for(let t of y)t.alive&&t.static&&(this._extentAlong(t,e*o,n*o,r*o,i*o)<.01||this._touchArea(a,t)>I.minContactArea&&(a.links.push(t),t.links.push(a)));if(x)for(let t of x)!t.alive||!t.static||this._extentAlong(t,e*o,n*o,r*o,i*o)<.01||this._touchArea(a,t)>I.minContactArea&&((a.anchors||=[]).push(t),(t.dependents||=[]).push(a));S&&this._computeGround(a),a.supportA=this._bottomArea(a,f)}let a=k[0]&&k[0].static?k[0].supportA:-1,o=k[1]&&k[1].static?k[1].supportA:-1;for(let t=0;t<2;t++){let i=k[t];if(!i||!i.static)continue;let s=t===0?a:o,c=t===0?o:a;if(b<.001||s>=.25*b||s>=c)continue;this._convert(i,null,null),this._budget++;let l=t===0?1:-1;G.x=e*l*O*.5,G.y=n*l*O*.5,G.z=r*l*O*.5,i.body.setLinvel(G,!0),G.x=(Math.random()-.5)*.4,G.y=(Math.random()-.5)*.4,G.z=(Math.random()-.5)*.4,i.body.setAngvel(G,!0)}if(C&&C.finalized){C.dirty=!0,this._dirtyStructs.add(C);let e=C.lastCut||={n:new T,d:0,t:0,sep:0};e.n.copy(t.normal),e.d=t.constant,e.t=this.game.time.now,e.sep=O}}return this._fx(s.fx.burst,s.fx.brk,c,Math.min(1.2,.35+e.radius*.4),.45),!0}_addHeat(e,t){if(t<=0||!e.alive)return;let n=e.material;e.wet>.2?e.wet=Math.max(0,e.wet-t):(e.frozen>0&&(e.frozen=Math.max(0,e.frozen-t*1.5),this._markColor(e)),n.name===`ice`?(e.hp-=t*70,e.hp<=0&&this._melt(e)):n.flammable<=0||(e.heat+=t*(.4+n.flammable),this._warm.add(e),e.heat>=1&&e.burning<=0&&this._ignite(e)))}_ignite(e){this.burning.size>=I.burnCap||e.burning>0||!e.alive||(e.burning=.12,e.spreadT=.3+Math.random()*.4,this.burning.add(e),this._markColor(e))}_extinguish(e){e.burning<=0||(e.burning=0,e.heat=0,this.burning.delete(e),this._markColor(e),this.game.particles?.emit?.(`smoke`,e.position,4,{speed:[.3,1],life:[1,2]}))}_addFrost(e,t){!e.alive||t<=0||(e.burning>0&&this._extinguish(e),e.heat=0,e.frozen=Math.min(1,Math.max(e.frozen,t)),this._frosty.add(e),this._markColor(e))}_melt(e){this.game.particles?.burst?.(`splash`,e.position,Math.min(1.5,.4+e.radius)),this.game.particles?.emit?.(`water`,e.position,6,{speed:[.5,2],life:[.4,.9]}),e.static&&this._emitBreak({piece:e,point:e.position.clone()}),this._destroy(e)}heatSphere(e,t,n=1){if(!(t>0)||!(n>0))return;let r=this._gather(e,t);for(let i=0;i<r.length;i++){let a=r[i];if(a.combatant&&a.combatant.alive)continue;let o=a.position.distanceTo(e),s=x(1-Math.max(0,o-a.radius*.5)/t);s>0&&this._addHeat(a,n*s)}this._gatherEnd()}coldSphere(e,t,n=1){if(!(t>0)||!(n>0))return;let r=this._gather(e,t);for(let i=0;i<r.length;i++){let a=r[i];if(a.combatant&&a.combatant.alive)continue;let o=a.position.distanceTo(e),s=x(1-Math.max(0,o-a.radius*.5)/t);s>0&&this._addFrost(a,n*s)}this._gatherEnd()}pullSphere(e,t,n,r){if(!(t>0))return;let i=this.dyn;for(let a=0;a<i.length;a++){let o=i[a];if(o.heldBy||o.fading||o.combatant&&o.combatant.alive)continue;R.copy(e).sub(o.position);let s=R.length();if(s>t||s<.3)continue;R.multiplyScalar(1/s);let c=1-s/t,l=o.body.linvel(U);if(l.x*R.x+l.y*R.y+l.z*R.z>14)continue;let u=n*(.5+1.5*c)*r;V.copy(R).multiplyScalar(u*o.mass),G.x=V.x,G.y=V.y,G.z=V.z,o.body.applyImpulse(G,!0)}if((this.game.time.frame+(e.x*13|0))%9==0){let n=this._gather(e,t*.7);for(let t=0;t<n.length;t++){let r=n[t];!r.static||r.mass>300||r.combatant&&r.combatant.alive||this.makeDynamic(r,null,null,{key:r.position.distanceTo(e)})}this._gatherEnd()}}pick(e,t,n=30){let r=this.game.physics?.raycast?.(e,t,n,{groups:Ee}),i=r&&r.owner;return i&&i.kind===`piece`&&i.alive?i:null}_onContact(e,t,n){let r=this._cN;r>=this._cP.length||(this._cP[r]=e,this._cO[r]=n,this._cI[r]=t,this._cN=r+1)}_processContacts(){let e=this.game,t=e.time.now,n=this._cN;this._cN=0;for(let r=0;r<n;r++){let n=this._cP[r],i=this._cO[r],a=this._cI[r];if(this._cP[r]=null,this._cO[r]=null,!n||!n.alive||n.static||!n.body||t-n.lastImpactT<.1&&a<n.lastImpact*1.5)continue;n.lastImpactT=t,n.lastImpact=a;let o=n.body.linvel(U);R.set(o.x,o.y,o.z);let s=R.length();s>.001?R.multiplyScalar(1/s):R.set(0,-1,0);let c=e.worldFX?.combatantOf?.(i);if(c&&c!==n.combatant&&c!==n.thrower&&a>60&&!(n.lastHitTarget===c&&t-n.lastHitT<.4)){let r=C((a-60)*.12,0,Math.min(45,4+n.mass*.45));t-c._impactT<.6||(c._impactT=t,c._impactSum=0),r=Math.min(r,45-c._impactSum),r>.5&&(c._impactSum+=r,n.thrower&&(c._thrownVia=n,c._thrownViaT=t),e.worldFX.damage(c,r,`impact`,n.thrower||null,n.position,R)),V.copy(R).multiplyScalar(Math.min(a*.5,(c.mass||80)*7)),V.y=Math.max(V.y,0),c.applyImpulse?.(V),n.lastHitTarget=c,n.lastHitT=t}if(i&&i.kind===`piece`&&i!==n&&i.alive&&i.static&&!(i.combatant&&i.combatant.alive)){let e=this._strength(i);a>e?(i.thrower=n.thrower||i.thrower,V.copy(R).multiplyScalar(a*.5),this._knockLoose(i,V,n.position,0)):a>e*.12&&this._damage(i,a/e*45,`impact`,n.position,n.thrower,!0)}let l=n.material,u=l.strength*(l.brittle?.4:.9)*(n.frozen>.3?.5:1);if(a>u&&n.volume>.003&&this._damage(n,(a-u)/u*60+5,`impact`,n.position,n.thrower,!0),n.alive&&a>Math.max(25,n.mass*1.5)&&this._fxLeft>0){let t=C(Math.log10(a)/3.2,.12,1)*(l.fx.hitVol||1);l.fx.hit&&e.audio?.play?.(l.fx.hit,n.position,{volume:t,pitch:(l.fx.pitch||1)*(.85+Math.random()*.3)*(n.mass<30?1.25:n.mass>600?.75:1)}),a>250&&e.particles?.burst?.(a>1200?`dustPuff`:l.fx.burst,n.position,C(a/1500,.25,1.2)),this._fxLeft--}}}_fx(e,t,n,r=1,i=.6,a=!1){if(this._fxLeft<=0&&!a||this._silent)return;this._fxLeft--;let o=this.game;e&&o.particles?.burst?.(e,n,r),t&&i>0&&o.audio?.play?.(t,n,{volume:i,pitch:.9+Math.random()*.2})}_emitBreak(e){if(this._silent)return;let t=e.piece;if(t){if(t.breakEmitted)return;t.breakEmitted=!0}this.game.events?.emit?.(`piece:break`,e)}_markColor(e){e.colorQueued||(e.colorQueued=!0,this._colorDirty.push(e))}_makeRoom(e,t=1,n=null){let r=this.renderer;for(let i=0;i<t+8;i++){let i=r.stats();if((e?Math.min(i.dynFree,i.dynSlotsFree):i.dynFree)>=t)return!0;let a=this._worstDebris(e,n,!0);if(!a)return r.canHold(0,e)||r.canHold(1,e);!a.fading&&!a.small&&a.volume>=I.rubbleMinVolume&&a.body.isSleeping()&&this._canRubble(a)?this._toRubble(a):(a.fading||this.game.particles?.burst?.(`dustPuff`,a.position,.4),this._destroy(a))}return r.canHold(1,e)}_canRubble(e){let t=this.renderer.batches[0];return t?e.shapeKind===`hull`?t.nFreeInst>64&&t.nFreeSlot>(this._rubbleReserve||0):t.nFreeInst>64:!1}_evictRubble(e){let t=this.renderer,n=0;for(let r of this._rubble){if(t.canHold(0,e)||n>=4)break;!r.alive||!r.rubble||!r.static?this._rubble.delete(r):r.structure||r.rb!==0||e&&r.rs<0||r.combatant&&r.combatant.alive||(this._silent||this.game.particles?.burst?.(`dustPuff`,r.position,Math.min(1,.3+r.radius)),this._destroy(r),n++)}return t.canHold(0,e)}_worstDebris(e,t=null,n=!1){let r=this.game.player?.position,i=this.game.time.now,a=null,o=-1/0;for(let s=0;s<this.dyn.length;s++){let c=this.dyn[s];if(c===t||c.heldBy||c.combatant&&c.combatant.alive||e&&c.rs<0)continue;let l=this._evictScore(c,r,i)+(n&&c.fading?2e3:0);l>o&&(o=l,a=c)}return a}_evictScore(e,t,n){return n-e.bornAt+(t?e.position.distanceTo(t):0)*.35+(e.small?25:0)+6/(1+e.volume*40)+(e.fading?-1e3:0)}_enforceCaps(){let e=this.dyn.length-this._fading-this.maxDynamic;if(e<=0)return;let t=this.game.player?.position,n=this.game.time.now,r=Math.min(e,24);for(let e=this.dyn.length-1;e>=0&&r>0;e--){let t=this.dyn[e];t.fading||t.heldBy||t.small||t.burning>0||t.combatant&&t.combatant.alive||t.volume>=I.rubbleMinVolume&&t.body.isSleeping()&&this._canRubble(t)&&(this._toRubble(t),r--)}for(;r>0;){let e=null,i=-1/0;for(let r=0;r<this.dyn.length;r++){let a=this.dyn[r];if(a.fading||a.heldBy||a.combatant&&a.combatant.alive)continue;let o=this._evictScore(a,t,n);o>i&&(i=o,e=a)}if(!e)break;this._startFade(e),r--}}_capOne(){if(this.dyn.length-this._fading<this.maxDynamic)return;let e=this._worstDebris(!1);e&&!e.fading&&(e.body.isSleeping()&&!e.small&&e.volume>=I.rubbleMinVolume&&this._canRubble(e)?this._toRubble(e):this._startFade(e))}_startFade(e){e.fading||(e.fade=I.fadeTime,e.fading=!0,this._fading++,e.collider?.setCollisionGroups(f.small),e.collider?.setActiveEvents(w.ActiveEvents.NONE))}postStep(e){let t=this.game.time.now;if(this.renderer.uTime.value=t,this._pendingBreaks.length&&this._processPendingBreaks(),this._cN&&this._processContacts(),this._pendingCuts.length&&this._processPendingCuts(),this._processQueue(),this._dirtyStructs.size&&!this._pendingCuts.length){let e=0;for(let t of this._dirtyStructs)if(this._dirtyStructs.delete(t),t.dirty&&this._checkStructure(t),++e>=4)break}this._updateElements(e);let r=this.dyn,i=this.renderer,a=n.killY,o=8;for(let t=r.length-1;t>=0;t--){let n=r[t],s=n.body;if(n.fading){if(n.fade-=e,n.fade<=0){this._destroy(n);continue}n.lent?n.lentFade=Math.max(.02,n.fade/I.fadeTime):n.vis=Math.max(.02,n.fade/I.fadeTime),s.translation(n.position),s.rotation(n.quaternion),i.setMatrix(n)}else s.isSleeping()?(n.sleepT+=e,n.sleepT>I.rubbleAfter&&o>0&&!n.heldBy&&!n.small&&n.burning<=0&&n.volume>=I.rubbleMinVolume&&!(n.combatant&&n.combatant.alive)&&this._canRubble(n)&&(this._toRubble(n),o--)):(n.sleepT=0,s.translation(n.position),s.rotation(n.quaternion),!(n.position.y>a)||Math.abs(n.position.x)>400||Math.abs(n.position.z)>400?this._destroy(n):i.setMatrix(n))}this._enforceCaps();let s=this._colorDirty;for(let e=0;e<s.length;e++){let t=s[e];t.colorQueued=!1,t.alive&&i.setColor(t)}s.length=0,this._budget=I.convBudget,this._sliceBudget=I.sliceBudget,this._sliceMs=I.sliceMs,this._fxLeft=I.fxPerFrame,this._shatterBudget=I.shatterBudget}_updateElements(e){let t=this.game,n=t.time.now;if(this.burning.size)for(let t of this.burning){if(!t.alive){this.burning.delete(t);continue}let r=t.material;t.wet>.3||t.frozen>.4?this._extinguish(t):(t.burning=Math.min(1,t.burning+e*.3*(.4+r.flammable)),t.char=Math.min(1,t.char+e*.06*(.5+r.flammable)),t.hp-=e*(2.5+8*r.flammable)*(.4+t.burning)*(150/Math.max(60,t.maxHp))*.5,n-t.colorT>.25&&(t.colorT=n,this._markColor(t)),t.spreadT-=e,t.spreadT<=0&&(t.spreadT=.5+Math.random()*.5,this._spreadFire(t)),t.hp<=0&&this._burnOut(t))}if(this._warm.size)for(let t of this._warm)!t.alive||t.burning>0?this._warm.delete(t):(t.heat-=e*.12,t.heat<=0&&(t.heat=0,this._warm.delete(t)));if(this._frosty.size&&!(t.time.frame&7)){let t=e*8;for(let e of this._frosty){if(!e.alive){this._frosty.delete(e);continue}e.frozen=Math.max(0,e.frozen-t*.012);let n=Math.round(e.frozen*7);n!==e.frostQ&&(e.frostQ=n,this._markColor(e)),e.frozen<=0&&this._frosty.delete(e)}}}_spreadFire(e){let t=this.game,n=e.burning;for(let t=0;t<e.links.length;t++){let r=e.links[t];r.alive&&r.material.flammable>0&&r.burning<=0&&this._addHeat(r,.3*n)}let r=this._gather(e.position,e.radius+.7);for(let t=0;t<r.length;t++){let i=r[t];i!==e&&i.burning<=0&&i.material.flammable>0&&this._addHeat(i,.16*n)}this._gatherEnd();let i=t.terrain;if(i&&t.fire?.ignite){let r=i.heightAt(e.position.x,e.position.z);e.position.y-e.radius-r<.6&&(R.set(e.position.x,r,e.position.z),t.fire.ignite(R,Math.min(2,.6+e.radius),.5*n,null))}}_burnOut(e){let t=this.game,n=e.position.clone();if(this.burning.delete(e),e.burning=0,t.particles?.burst?.(`smokePlume`,n,Math.min(1.6,.5+e.radius)),t.particles?.burst?.(`emberShower`,n,Math.min(1.2,.4+e.radius*.5)),e.volume>.02&&e.material.sound!==`leaf`){let t=this.shatter(e,n,20);for(let e of t)e.char=1,e.hp=Math.min(e.hp,20),this._markColor(e)}else e.static&&this._emitBreak({piece:e,point:n}),this._destroy(e)}clearAll(){let e=this.game.physics;for(let t of this.list)t.alive=!1,t.body&&e.removeBody(t.body),t.body=null,t.collider=null,t.rb=-1;this.list.length=0,this.dyn.length=0,this.burning.clear(),this._warm.clear(),this._frosty.clear(),this._grid.clear();for(let e of this._queue)e.p=null,this._queuePool.push(e);this._queue.length=0,this._dirtyStructs.clear(),this._pendingCuts.length=0;for(let e of this._pendingBreaks)e.p=null,this._breakPool.push(e);this._pendingBreaks.length=0,this._rubble.clear();for(let e of this.structures)e.pieces.clear();this.structures.clear();for(let e=0;e<this._cN;e++)this._cP[e]=null,this._cO[e]=null;this._cN=0,this._colorDirty.length=0,this._fading=0,this.renderer.clear()}stats(){let e=this.renderer.stats();return{total:this.list.length,dynamic:this.dyn.length,static:this.list.length-this.dyn.length,slots:e.dynSlots-e.dynSlotsFree,burning:this.burning.size,queued:this._queue.length,fading:this._fading,structures:this.structures.size}}_warnOnce(e,t){this._warned[e]||(this._warned[e]=!0,console.warn(t))}},Ae=new a,je=new Float64Array(96),Z=new Float64Array(2560),Me=new Float64Array(512),Ne=new Float64Array(512),Pe=new Float64Array(512),Fe=new Float64Array(512),Ie=new Float64Array(1024),Le=new Float64Array(1024),Q=new Int32Array(256),$=new Int32Array(512),Re=new Uint8Array([0,1,2,3,4,5,6,7,0,2,1,3,4,6,5,7,0,4,1,5,2,6,3,7]);function ze(e){if(e.edges)return e.edges;let t=e.t,n=e.tris,r=[];for(let e=0;e<t;e++)for(let t=0;t<3;t++){let i=n[e*3+t],a=n[e*3+(t+1)%3];i<a&&r.push(i,a)}return e.edges=new Uint8Array(r),e.edges}function Be(e,t,n,r,i,a,o,s,c,l,u){let d=0;for(let e=0;e<n;e++){let n=t[e*3],f=t[e*3+1],p=t[e*3+2],m=r*n+i*f+a*p;m>=c&&m<=l&&d<250&&(u[d*2]=o.x*n+o.y*f+o.z*p,u[d*2+1]=s.x*n+s.y*f+s.z*p,d++)}let f=e.shapeKind===`box`?Re:ze(e.shape);for(let e=0;e<f.length;e+=2){let n=f[e]*3,p=f[e+1]*3,m=r*t[n]+i*t[n+1]+a*t[n+2],h=r*t[p]+i*t[p+1]+a*t[p+2];for(let e=0;e<2;e++){let r=e?l:c;if(m<r==h<r||d>=250)continue;let i=(r-m)/(h-m),a=t[n]+(t[p]-t[n])*i,f=t[n+1]+(t[p+1]-t[n+1])*i,g=t[n+2]+(t[p+2]-t[n+2])*i;u[d*2]=o.x*a+o.y*f+o.z*g,u[d*2+1]=s.x*a+s.y*f+s.z*g,d++}}return d}function Ve(e,t,n,r){return(e[n*2]-e[t*2])*(e[r*2+1]-e[t*2+1])-(e[n*2+1]-e[t*2+1])*(e[r*2]-e[t*2])}function He(e,t,n){if(t<3)return 0;for(let e=0;e<t;e++)Q[e]=e;for(let n=1;n<t;n++){let t=Q[n],r=e[t*2],i=e[t*2+1],a=n-1;for(;a>=0&&(e[Q[a]*2]>r||e[Q[a]*2]===r&&e[Q[a]*2+1]>i);)Q[a+1]=Q[a],a--;Q[a+1]=t}let r=0;for(let n=0;n<t;n++){let t=Q[n];for(;r>=2&&Ve(e,$[r-2],$[r-1],t)<=1e-12;)r--;$[r++]=t}for(let n=t-2,i=r+1;n>=0;n--){let t=Q[n];for(;r>=i&&Ve(e,$[r-2],$[r-1],t)<=1e-12;)r--;$[r++]=t}r--;for(let t=0;t<r;t++)n[t*2]=e[$[t]*2],n[t*2+1]=e[$[t]*2+1];return r}function Ue(e,t){let n=0;for(let r=0;r<t;r++){let i=(r+1)%t;n+=e[r*2]*e[i*2+1]-e[i*2]*e[r*2+1]}return Math.abs(n)*.5}function We(e,t){let n=He(e,t,Pe);return n>=3?Ue(Pe,n):0}function Ge(e,t,n,r){let i=Ie,a=Le,o=t;for(let n=0;n<t*2;n++)i[n]=e[n];for(let e=0;e<r&&o>0;e++){let t=n[e*2],s=n[e*2+1],c=n[(e+1)%r*2],l=n[(e+1)%r*2+1],u=c-t,d=l-s,f=0;for(let e=0;e<o;e++){let n=(e+1)%o,r=i[e*2],c=i[e*2+1],l=i[n*2],p=i[n*2+1],m=u*(c-s)-d*(r-t),h=u*(p-s)-d*(l-t);if(m>=0&&(a[f*2]=r,a[f*2+1]=c,f++),m>=0!=h>=0){let e=m/(m-h);a[f*2]=r+(l-r)*e,a[f*2+1]=c+(p-c)*e,f++}if(f>500)break}let p=i;i=a,a=p,o=f}return o>=3?Ue(i,o):0}function Ke(e,t){return e._sd-t._sd}export{ke as Pieces};