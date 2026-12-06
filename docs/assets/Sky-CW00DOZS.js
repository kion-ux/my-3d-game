import{Dt as e,H as t,L as n,Z as r,a as i,an as a,b as o,c as s,d as c,l,m as u,p as d,q as f,tn as p,tt as m,u as h,y as g,yn as _}from"./index-ByduW5jm.js";var v={dusk:{zenith:2778753,mid:8825510,horizon:0xf8c79c,fog:0xd9b49a,sunDisc:0xfff3dc,sunGlow:0xffa058,sunLight:0xffc48a,hemiSky:0xf2dcc4,hemiGround:6179379,cloudLit:0xffe0c2,cloudShade:0x9f8398,mountain:3818598,waterDeep:1526360,waterShallow:4164228,foam:0xfff0e0,sunIntensity:2.5,hemiIntensity:2.15,fogNear:18,fogFar:190,cloudCover:.5,stars:0,sunSize:.99935,glow:1,sunElev:15,sunAz:-38},day:{zenith:3440576,mid:8830432,horizon:0xd8ecf0,fog:0xc4dce4,sunDisc:0xffffff,sunGlow:0xfff0c8,sunLight:0xfff1dc,hemiSky:0xd6e8ff,hemiGround:6249020,cloudLit:0xffffff,cloudShade:0xa9b8c9,mountain:5929624,waterDeep:1727604,waterShallow:5025964,foam:0xffffff,sunIntensity:2.7,hemiIntensity:1.8,fogNear:30,fogFar:260,cloudCover:.45,stars:0,sunSize:.99955,glow:.55,sunElev:52,sunAz:28},storm:{zenith:2236205,mid:3880775,horizon:6117225,fog:4999256,sunDisc:0x9d97b0,sunGlow:6971520,sunLight:0xaaa4c6,hemiSky:9999540,hemiGround:3025450,cloudLit:6775164,cloudShade:2828087,mountain:2762806,waterDeep:1318440,waterShallow:3360078,foam:0xa8a8b8,sunIntensity:.7,hemiIntensity:1.6,fogNear:16,fogFar:160,cloudCover:.78,stars:0,sunSize:.99965,glow:.25,sunElev:30,sunAz:0},ember:{zenith:1837834,mid:5381912,horizon:0xbc532c,fog:7221024,sunDisc:0xffb878,sunGlow:0xff5a20,sunLight:0xff8a4a,hemiSky:0xe08a5e,hemiGround:3807760,cloudLit:0xff8448,cloudShade:4397074,mountain:2888980,waterDeep:1969932,waterShallow:6958108,foam:0xffc090,sunIntensity:1.7,hemiIntensity:1.5,fogNear:16,fogFar:190,cloudCover:.72,stars:0,sunSize:.9984,glow:1.4,sunElev:7,sunAz:-38},crimson:{zenith:1377034,mid:4459030,horizon:0xa41c2a,fog:5115930,sunDisc:0xffd8c8,sunGlow:0xff2a30,sunLight:0xff6a60,hemiSky:0xc85e66,hemiGround:2755600,cloudLit:0xd8404e,cloudShade:3803666,mountain:2230031,waterDeep:1705224,waterShallow:5903392,foam:0xff9a9a,sunIntensity:1.5,hemiIntensity:1.4,fogNear:16,fogFar:180,cloudCover:.62,stars:0,sunSize:.9987,glow:1.2,sunElev:14,sunAz:-20},night:{zenith:264472,mid:726835,horizon:2110552,fog:1517124,sunDisc:0xeef3ff,sunGlow:5929144,sunLight:9349887,hemiSky:6123166,hemiGround:1185314,cloudLit:3951730,cloudShade:659490,mountain:725798,waterDeep:330776,waterShallow:1585226,foam:9085128,sunIntensity:.85,hemiIntensity:1.2,fogNear:24,fogFar:220,cloudCover:.3,stars:1,sunSize:.99968,glow:.35,sunElev:34,sunAz:30}},y=Object.keys(v),b=[`zenith`,`mid`,`horizon`,`fog`,`sunDisc`,`sunGlow`,`sunLight`,`hemiSky`,`hemiGround`,`cloudLit`,`cloudShade`,`mountain`,`waterDeep`,`waterShallow`,`foam`],x=[`sunIntensity`,`hemiIntensity`,`fogNear`,`fogFar`,`cloudCover`,`stars`,`sunSize`,`glow`],S={};b.forEach((e,t)=>{S[e]=t*3});var C={};x.forEach((e,t)=>{C[e]=b.length*3+t});var w=b.length*3+x.length,T=w+3,E=new t,D=new t(1,1,1);function O(e){let t=new Float32Array(T);for(let n of b)E.setHex(e[n]),t[S[n]]=E.r,t[S[n]+1]=E.g,t[S[n]+2]=E.b;for(let n of x)t[C[n]]=e[n];let n=e.sunElev*c,r=e.sunAz*c;return t[w]=Math.sin(r)*Math.cos(n),t[w+1]=Math.sin(n),t[w+2]=-Math.cos(r)*Math.cos(n),t}var k={};for(let e of y)k[e]=O(v[e]);var A=`
varying vec3 vDir;
void main() {
  vDir = position;
  vec4 p = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  gl_Position = vec4(p.xy, p.w * 0.99999, p.w);   // at the far plane: drawn after opaques, early-z culled
}`,j=`
#include <common>
${i}
uniform vec3 uZenith, uMid, uHorizon, uGround, uSunDir, uSunDisc, uSunGlow, uCloudLit, uCloudShade, uFlash;
uniform float uSunSize, uGlow, uCloudCover, uStars, uTime;
uniform vec2 uWind;
uniform sampler2D uNoise;
varying vec3 vDir;

float cloudField(vec2 uv) {
  return texture2D(uNoise, uv).r * 0.62 + texture2D(uNoise, uv * 2.7 + vec2(0.31, 0.77)).a * 0.38;
}

void main() {
  vec3 d = normalize(vDir);
  float y = d.y;
  float sd = dot(d, uSunDir);
  // --- gradient: horizon -> mid -> zenith, warm glow toward the sun near the horizon
  vec3 col = mix(uHorizon, uMid, smoothstep(0.0, 0.30, y));
  col = mix(col, uZenith, smoothstep(0.18, 0.92, y));
  float sunSide = max(sd, 0.0);
  col += uSunGlow * (pow(sunSide, 3.0) * 0.30 * (1.0 - smoothstep(0.0, 0.6, y)) + pow(sunSide, 24.0) * 0.45 + pow(sunSide, 300.0) * 0.8) * uGlow;
  // below the horizon: blend into the fog/ground haze
  col = mix(col, uGround, smoothstep(0.0, -0.06, y));
  // --- stars (night)
  if (uStars > 0.01 && y > 0.0) {
    vec3 sp = d * 160.0;
    vec3 cell = floor(sp);
    float h = hash12(cell.xz + cell.y * 17.13);
    if (h > 0.985) {
      float r = length(fract(sp) - 0.5);
      float tw = 0.6 + 0.4 * sin(uTime * (1.5 + h * 4.0) + h * 80.0);
      col += vec3(0.85, 0.9, 1.0) * (1.0 - smoothstep(0.05, 0.28, r)) * tw * uStars * smoothstep(0.02, 0.3, y) * (h - 0.985) * 60.0;
    }
  }
  // --- sun / moon disc (soft edge)
  float disc = smoothstep(uSunSize - 0.00025, uSunSize + 0.00008, sd);
  col = mix(col, uSunDisc, disc * smoothstep(-0.02, 0.01, y));
  // --- clouds: projected on a dome-shaped layer, toon lit from the sun side
  if (y > 0.0) {
    vec2 p = d.xz / (y + 0.10);
    vec2 drift = uWind * uTime * 0.0035;
    vec2 uv = p * 0.075 + drift;
    float n = cloudField(uv);
    float edge = 1.0 - uCloudCover;
    float cov = smoothstep(edge, edge + 0.09, n);
#ifdef HIGH
    // second, higher wispy layer
    vec2 uv2 = p * 0.034 - drift * 1.7 + vec2(0.5, 0.2);
    float n2 = texture2D(uNoise, uv2 * vec2(1.0, 2.6)).a;
    float cov2 = smoothstep(edge + 0.12, edge + 0.32, n2) * 0.55;
#endif
    if (cov > 0.001) {
      float nl = cloudField(uv + uSunDir.xz * 0.018);
      float lit = clamp((n - nl) * 9.0 + 0.55, 0.0, 1.0);
      lit = smoothstep(0.25, 0.75, lit);
      vec3 cc = mix(uCloudShade, uCloudLit, lit);
      cc += uSunGlow * pow(sunSide, 6.0) * 0.55 * (1.0 - cov * 0.6) * uGlow;  // silver lining near the sun
      float fade = smoothstep(0.0, 0.22, y);                                   // distant clouds melt into the haze
      cc = mix(mix(uHorizon, uMid, 0.3), cc, 0.35 + 0.65 * fade);
      col = mix(col, cc, cov * (0.55 + 0.45 * fade));
    }
#ifdef HIGH
    vec3 c2 = mix(uCloudLit, uSunGlow, pow(sunSide, 4.0) * 0.6);
    col = mix(col, c2, cov2 * smoothstep(0.03, 0.35, y) * (1.0 - cov));
#endif
  }
  col += uFlash;
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  gl_FragColor.rgb += (hash12(gl_FragCoord.xy + fract(uTime) * 61.0) - 0.5) / 255.0;   // dither (no banding)
}`,M=`
attribute float aHaze;
varying vec3 vN;
varying vec3 vWorld;
varying float vHaze;
void main() {
  vN = normal;
  vHaze = aHaze;
  vec4 wp = modelMatrix * vec4(position, 1.0);
  vWorld = wp.xyz;
  gl_Position = projectionMatrix * viewMatrix * wp;
}`,N=`
#include <common>
uniform vec3 uMountain, uHorizon, uGround, uSunDir, uSunGlow, uMid, uSunColor, uHemiSky;
uniform float uGlow;
uniform sampler2D uNoise;
varying vec3 vN;
varying vec3 vWorld;
varying float vHaze;
void main() {
  vec3 n = normalize(vN);
  float sunK = max(dot(n, uSunDir), 0.0);
  float y = vWorld.y;
  // breakup: broad patches + gullies streaking down the faces. The gully noise runs around the ring
  // (angle, an integer number of texture repeats per turn so it wraps seamlessly; LOD 0 avoids the
  // derivative jump at the atan seam) and is stretched along the height.
  vec4 nz = texture2D(uNoise, vWorld.xz * 0.0045 + 0.31);
  float ang = atan(vWorld.z, vWorld.x) * 1.1140846;       // 7 repeats per turn
  vec4 ng = textureLod(uNoise, vec2(ang, y * 0.0042 + 0.57), 0.0);
  float wob = (nz.r - 0.5) * 18.0 + (ng.r - 0.5) * 8.0;
  // vertical zones: dark forested foot -> rock -> pale weathered crest
  float zone = smoothstep(-4.0, 34.0, y + wob);
  vec3 forest = uMountain * vec3(0.4, 0.6, 0.44);
  vec3 rockc = uMountain * vec3(1.22, 1.12, 1.06);
  vec3 base = mix(forest, rockc, zone);
  float gl = 1.0 - abs(ng.r * 2.0 - 1.0);                  // ridged: gully lines down the faces
  float det = (1.0 - 0.42 * smoothstep(0.5, 0.93, gl) * zone) * (0.88 + 0.24 * ng.a)
            * (0.72 + 0.28 * smoothstep(-12.0, 30.0, y));  // gullies, streaks, occluded foot
  float lit = 0.62 + 0.75 * sunK + 0.12 * n.y;              // facets read as volume, not cardboard
  base *= (0.78 + 0.42 * nz.a) * det * lit;
  // snow on the highest, gentler parts, lit by the sky and the sun of the mood
  float snow = smoothstep(36.0, 52.0, y + wob * 0.9) * smoothstep(0.15, 0.5, n.y + (ng.a - 0.5) * 0.4);
  vec3 snowC = uHemiSky * 0.16 + uSunColor * sunK * 0.22;
  base = mix(base, snowC, snow * 0.85);
  // atmospheric perspective: further layers and lower parts are hazier
  float haze = clamp(vHaze + (1.0 - smoothstep(-8.0, 55.0, y)) * 0.3, 0.0, 1.0);
  haze = pow(haze, 1.7);                                   // linear-space mix: keep silhouettes readable
  vec3 dir = normalize(vWorld - cameraPosition);
  vec3 hz = mix(uGround, mix(uHorizon, uMid, 0.25), smoothstep(0.0, 0.22, dir.y));
  hz += uSunGlow * pow(max(dot(dir, uSunDir), 0.0), 3.0) * 0.3 * uGlow;
  vec3 col = mix(base, hz, haze);
  // the base is dark next to the haze in linear space: carry part of the relief through the haze
  col *= mix(1.0, det * (0.8 + 0.2 * lit), 0.55 * (1.0 - haze));
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
}`;function P(e){let t=g(e^23063),i=[{R:150,n:72,hMin:18,hMax:44,haze:.16},{R:205,n:64,hMin:28,hMax:64,haze:.36},{R:268,n:56,hMin:40,hMax:92,haze:.55}],a=[],o=[],s=(e,t,n,r)=>{a.push(...e,...t,...n),o.push(r,r,r)};for(let e of i){let n=e.n,r=t()*6.28,i=t()*6.28,a=t()*6.28,o=[],c=[],l=[];for(let s=0;s<n;s++){let d=s/n*Math.PI*2,f=.5+.28*Math.sin(d*3+r)+.17*Math.sin(d*7+i)+.1*Math.sin(d*13+a)+(t()-.5)*.28;t()<.12&&(f+=.35);let p=e.hMin+(e.hMax-e.hMin)*u(f),m=e.R+(t()-.5)*16,h=e.R-10+(t()-.5)*14,g=p*(.38+.22*t());o.push([Math.cos(d)*m,p,Math.sin(d)*m]),c.push([Math.cos(d)*h,g,Math.sin(d)*h]),l.push([Math.cos(d)*(e.R-18),-30,Math.sin(d)*(e.R-18)])}for(let t=0;t<n;t++){let r=(t+1)%n;s(l[t],c[t],l[r],e.haze),s(l[r],c[t],c[r],e.haze),s(c[t],o[t],c[r],e.haze),s(c[r],o[t],o[r],e.haze)}}let c=new n;c.setAttribute(`position`,new r(a,3)),c.setAttribute(`aHaze`,new r(o,1)),c.computeVertexNormals();let l=c.attributes.position.array,d=c.attributes.normal.array;for(let e=0;e<l.length;e+=9){let t=l[e]+l[e+3]+l[e+6],n=l[e+2]+l[e+5]+l[e+8];if(d[e]*t+d[e+2]*n>0)for(let t=0;t<9;t++)d[e+t]=-d[e+t]}return c}var F=class{constructor(e){this.game=e,this.mood=`dusk`,this.cur=new Float32Array(T),this.from=new Float32Array(T),this.to=new Float32Array(T),this.blendT=1,this.blendDur=1,this.flashT=0,this.flashAmt=0,this.flashColor=new t(1,1,1),this.hemi=null,this.sun=null,this.dome=null,this.mountains=null,this.sunTarget=new _(0,1,0)}init(n){let r=this.game;this.tier=h(r),l(),this.hemi=new m(0xf2dcc4,6179379,2),this.hemi.name=`sky-hemi`,this.sun=new f(0xffc48a,2.5),this.sun.name=`sky-sun`,n.add(this.hemi,this.sun);let i=this.u={uZenith:s.uZenith,uHorizon:s.uHorizon,uSunGlow:s.uSunGlow,uSunDir:s.uSunDir,uMid:{value:new t},uGround:{value:new t},uSunDisc:{value:new t},uCloudLit:{value:new t},uCloudShade:{value:new t},uFlash:{value:new t(0,0,0)},uSunSize:{value:.9993},uGlow:{value:1},uCloudCover:{value:.45},uStars:{value:0},uTime:s.uTime,uWind:s.uWind,uNoise:s.uNoise,uMountain:{value:new t}},o=new p({uniforms:i,vertexShader:A,fragmentShader:j,defines:this.tier===`high`?{HIGH:1}:{},side:1,depthWrite:!1,depthTest:!0,fog:!1});this.dome=new e(new a(100,32,16),o),this.dome.name=`sky-dome`,this.dome.frustumCulled=!1,this.dome.renderOrder=3,n.add(this.dome);let c=new p({uniforms:{uMountain:i.uMountain,uHorizon:i.uHorizon,uGround:i.uGround,uMid:i.uMid,uSunDir:i.uSunDir,uSunGlow:i.uSunGlow,uGlow:i.uGlow,uNoise:s.uNoise,uSunColor:s.uSunColor,uHemiSky:s.uHemiSky},vertexShader:M,fragmentShader:N,side:2,fog:!1});this.mountains=new e(P(r.seed||1),c),this.mountains.name=`sky-mountains`,this.mountains.renderOrder=1,this.mountains.frustumCulled=!1,this.mountains.matrixAutoUpdate=!1,n.add(this.mountains),this.cur.set(k.dusk),this.to.set(k.dusk),this._setSunTarget(k.dusk),this._apply()}setMood(e,t=2){let n=k[e];n&&(this.mood=e,this.from.set(this.cur),this.to.set(n),this._setSunTarget(n),this.blendDur=Math.max(0,t||0),this.blendT=0,this.blendDur<=0&&(this.blendT=1,this.cur.set(n),this._apply()))}flash(e=0xffffff,t=1){this.flashColor.set(e),this.flashAmt=d(t,0,1.5),this.flashT=.15}update(e){let t=this.game;s.uTime.value=t.time.now;let n=t.worldFX?.wind;if(n&&s.uWind.value.set(n.x,n.z),this.blendT<1){this.blendT=Math.min(1,this.blendT+e/Math.max(1e-4,this.blendDur));let t=o(0,1,this.blendT),n=this.from,r=this.to,i=this.cur;for(let e=0;e<T;e++)i[e]=n[e]+(r[e]-n[e])*t}this.flashT>0&&(this.flashT=Math.max(0,this.flashT-e)),this._apply();let r=t.rig?.head;r&&this.dome.position.copy(r)}_setSunTarget(e){this.sunTarget.set(e[w],e[w+1],e[w+2]).normalize()}_c(e,t){let n=S[e],r=this.cur;return t.setRGB(r[n],r[n+1],r[n+2])}_n(e){return this.cur[C[e]]}_apply(){let e=this.u,t=this.cur,n=this.game.scene;this._c(`zenith`,e.uZenith.value),this._c(`mid`,e.uMid.value),this._c(`horizon`,e.uHorizon.value),this._c(`fog`,e.uGround.value),this._c(`sunDisc`,e.uSunDisc.value),this._c(`sunGlow`,e.uSunGlow.value),this._c(`cloudLit`,e.uCloudLit.value),this._c(`cloudShade`,e.uCloudShade.value),this._c(`mountain`,e.uMountain.value),e.uSunSize.value=this._n(`sunSize`),e.uGlow.value=this._n(`glow`),e.uCloudCover.value=this._n(`cloudCover`),e.uStars.value=this._n(`stars`);let r=s.uSunDir.value.set(t[w],t[w+1],t[w+2]).normalize(),i=this.flashT>0?(this.flashT/.15)**2*this.flashAmt:0;e.uFlash.value.copy(this.flashColor).multiplyScalar(i*.08);let a=this._n(`hemiIntensity`)*(1+i*.9);this._c(`hemiSky`,this.hemi.color),i>0&&this.hemi.color.lerp(this.flashColor,i*.4),this._c(`hemiGround`,this.hemi.groundColor),this.hemi.intensity=a,this._c(`sunLight`,this.sun.color),this.sun.intensity=this._n(`sunIntensity`),this.sun.position.copy(r).multiplyScalar(100),s.uSunColor.value.copy(this.sun.color).multiplyScalar(this.sun.intensity),s.uHemiSky.value.copy(this.hemi.color).multiplyScalar(a),s.uHemiGround.value.copy(this.hemi.groundColor).multiplyScalar(a);let o=this.sun.intensity,c=o/Math.max(.001,o+a),l=d(c*(1.75-r.y),0,.9);this._c(`zenith`,E).lerp(D,.55);let u=Math.max(.001,(E.r+E.g+E.b)/3);s.uShadowTint.value.setRGB(1-l*(1-E.r/u*.64),1-l*(1-E.g/u*.64),1-l*(1-E.b/u*.64)),n&&(n.fog&&(this._c(`fog`,n.fog.color),n.fog.near=this._n(`fogNear`),n.fog.far=this._n(`fogFar`)),n.background&&n.background.isColor&&this._c(`fog`,n.background))}color(e,t){return S[e]===void 0?t:this._c(e,t)}};export{y as SKY_MOODS,F as Sky};