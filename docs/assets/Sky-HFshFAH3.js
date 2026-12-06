import{Et as e,I as t,K as n,T as r,V as i,X as a,a as o,en as s,et as c,g as l,in as u,o as d,r as f,s as p,v as m,w as h,y as g}from"./index-DE3g1eIk.js";var _={dusk:{zenith:2778753,mid:8825510,horizon:0xf8c79c,fog:0xd9b49a,sunDisc:0xfff3dc,sunGlow:0xffa058,sunLight:0xffc48a,hemiSky:0xf2dcc4,hemiGround:6179379,cloudLit:0xffe0c2,cloudShade:0x9f8398,mountain:3818598,waterDeep:1526360,waterShallow:4164228,foam:0xfff0e0,sunIntensity:2.5,hemiIntensity:2.15,fogNear:18,fogFar:190,cloudCover:.5,stars:0,sunSize:.99935,glow:1,sunElev:15,sunAz:-38},day:{zenith:3440576,mid:8830432,horizon:0xd8ecf0,fog:0xc4dce4,sunDisc:0xffffff,sunGlow:0xfff0c8,sunLight:0xfff1dc,hemiSky:0xd6e8ff,hemiGround:6249020,cloudLit:0xffffff,cloudShade:0xa9b8c9,mountain:5929624,waterDeep:1727604,waterShallow:5025964,foam:0xffffff,sunIntensity:2.7,hemiIntensity:1.8,fogNear:30,fogFar:260,cloudCover:.45,stars:0,sunSize:.99955,glow:.55,sunElev:52,sunAz:28},storm:{zenith:2236205,mid:3880775,horizon:6117225,fog:4999256,sunDisc:0x9d97b0,sunGlow:6971520,sunLight:0xaaa4c6,hemiSky:9999540,hemiGround:3025450,cloudLit:6775164,cloudShade:2828087,mountain:2762806,waterDeep:1318440,waterShallow:3360078,foam:0xa8a8b8,sunIntensity:.7,hemiIntensity:1.6,fogNear:16,fogFar:160,cloudCover:.78,stars:0,sunSize:.99965,glow:.25,sunElev:30,sunAz:0},ember:{zenith:1837834,mid:5381912,horizon:0xbc532c,fog:7221024,sunDisc:0xffb878,sunGlow:0xff5a20,sunLight:0xff8a4a,hemiSky:0xe08a5e,hemiGround:3807760,cloudLit:0xff8448,cloudShade:4397074,mountain:2888980,waterDeep:1969932,waterShallow:6958108,foam:0xffc090,sunIntensity:1.7,hemiIntensity:1.5,fogNear:16,fogFar:190,cloudCover:.72,stars:0,sunSize:.9984,glow:1.4,sunElev:7,sunAz:-38},crimson:{zenith:1377034,mid:4459030,horizon:0xa41c2a,fog:5115930,sunDisc:0xffd8c8,sunGlow:0xff2a30,sunLight:0xff6a60,hemiSky:0xc85e66,hemiGround:2755600,cloudLit:0xd8404e,cloudShade:3803666,mountain:2230031,waterDeep:1705224,waterShallow:5903392,foam:0xff9a9a,sunIntensity:1.5,hemiIntensity:1.4,fogNear:16,fogFar:180,cloudCover:.62,stars:0,sunSize:.9987,glow:1.2,sunElev:14,sunAz:-20},night:{zenith:264472,mid:726835,horizon:2110552,fog:1517124,sunDisc:0xeef3ff,sunGlow:5929144,sunLight:9349887,hemiSky:6123166,hemiGround:1185314,cloudLit:3951730,cloudShade:659490,mountain:725798,waterDeep:330776,waterShallow:1585226,foam:9085128,sunIntensity:.85,hemiIntensity:1.2,fogNear:24,fogFar:220,cloudCover:.3,stars:1,sunSize:.99968,glow:.35,sunElev:34,sunAz:30}},v=Object.keys(_),y=[`zenith`,`mid`,`horizon`,`fog`,`sunDisc`,`sunGlow`,`sunLight`,`hemiSky`,`hemiGround`,`cloudLit`,`cloudShade`,`mountain`,`waterDeep`,`waterShallow`,`foam`],b=[`sunIntensity`,`hemiIntensity`,`fogNear`,`fogFar`,`cloudCover`,`stars`,`sunSize`,`glow`],x={};y.forEach((e,t)=>{x[e]=t*3});var S={};b.forEach((e,t)=>{S[e]=y.length*3+t});var C=y.length*3+b.length,w=C+3,T=new i;function E(e){let t=new Float32Array(w);for(let n of y)T.setHex(e[n]),t[x[n]]=T.r,t[x[n]+1]=T.g,t[x[n]+2]=T.b;for(let n of b)t[S[n]]=e[n];let n=e.sunElev*l,r=e.sunAz*l;return t[C]=Math.sin(r)*Math.cos(n),t[C+1]=Math.sin(n),t[C+2]=-Math.cos(r)*Math.cos(n),t}var D={};for(let e of v)D[e]=E(_[e]);var O=`
varying vec3 vDir;
void main() {
  vDir = position;
  vec4 p = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  gl_Position = vec4(p.xy, p.w * 0.99999, p.w);   // at the far plane: drawn after opaques, early-z culled
}`,k=`
#include <common>
${f}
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
}`,A=`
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
}`,j=`
#include <common>
uniform vec3 uMountain, uHorizon, uGround, uSunDir, uSunGlow, uMid;
uniform float uGlow;
varying vec3 vN;
varying vec3 vWorld;
varying float vHaze;
void main() {
  vec3 n = normalize(vN);
  float sunK = max(dot(n, uSunDir), 0.0);
  vec3 base = uMountain * (0.72 + 0.55 * sunK);
  // atmospheric perspective: further layers and lower parts are hazier
  float haze = clamp(vHaze + (1.0 - smoothstep(-8.0, 55.0, vWorld.y)) * 0.3, 0.0, 1.0);
  haze = pow(haze, 1.7);                                   // linear-space mix: keep silhouettes readable
  vec3 dir = normalize(vWorld - cameraPosition);
  vec3 hz = mix(uGround, mix(uHorizon, uMid, 0.25), smoothstep(0.0, 0.22, dir.y));
  hz += uSunGlow * pow(max(dot(dir, uSunDir), 0.0), 3.0) * 0.3 * uGlow;
  vec3 col = mix(base, hz, haze);
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
}`;function M(e){let n=h(e^23063),r=[{R:150,n:72,hMin:18,hMax:44,haze:.16},{R:205,n:64,hMin:28,hMax:64,haze:.36},{R:268,n:56,hMin:40,hMax:92,haze:.55}],i=[],o=[],s=(e,t,n,r)=>{i.push(...e,...t,...n),o.push(r,r,r)};for(let e of r){let t=e.n,r=n()*6.28,i=n()*6.28,a=n()*6.28,o=[],c=[],l=[];for(let s=0;s<t;s++){let u=s/t*Math.PI*2,d=.5+.28*Math.sin(u*3+r)+.17*Math.sin(u*7+i)+.1*Math.sin(u*13+a)+(n()-.5)*.28;n()<.12&&(d+=.35);let f=e.hMin+(e.hMax-e.hMin)*g(d),p=e.R+(n()-.5)*16,m=e.R-10+(n()-.5)*14,h=f*(.38+.22*n());o.push([Math.cos(u)*p,f,Math.sin(u)*p]),c.push([Math.cos(u)*m,h,Math.sin(u)*m]),l.push([Math.cos(u)*(e.R-18),-30,Math.sin(u)*(e.R-18)])}for(let n=0;n<t;n++){let r=(n+1)%t;s(l[n],c[n],l[r],e.haze),s(l[r],c[n],c[r],e.haze),s(c[n],o[n],c[r],e.haze),s(c[r],o[n],o[r],e.haze)}}let c=new t;c.setAttribute(`position`,new a(i,3)),c.setAttribute(`aHaze`,new a(o,1)),c.computeVertexNormals();let l=c.attributes.position.array,u=c.attributes.normal.array;for(let e=0;e<l.length;e+=9){let t=l[e]+l[e+3]+l[e+6],n=l[e+2]+l[e+5]+l[e+8];if(u[e]*t+u[e+2]*n>0)for(let t=0;t<9;t++)u[e+t]=-u[e+t]}return c}var N=class{constructor(e){this.game=e,this.mood=`dusk`,this.cur=new Float32Array(w),this.from=new Float32Array(w),this.to=new Float32Array(w),this.blendT=1,this.blendDur=1,this.flashT=0,this.flashAmt=0,this.flashColor=new i(1,1,1),this.hemi=null,this.sun=null,this.dome=null,this.mountains=null}init(t){let r=this.game;this.tier=p(r),d(),this.hemi=new c(0xf2dcc4,6179379,2),this.hemi.name=`sky-hemi`,this.sun=new n(0xffc48a,2.5),this.sun.name=`sky-sun`,t.add(this.hemi,this.sun);let a=this.u={uZenith:o.uZenith,uHorizon:o.uHorizon,uSunGlow:o.uSunGlow,uSunDir:o.uSunDir,uMid:{value:new i},uGround:{value:new i},uSunDisc:{value:new i},uCloudLit:{value:new i},uCloudShade:{value:new i},uFlash:{value:new i(0,0,0)},uSunSize:{value:.9993},uGlow:{value:1},uCloudCover:{value:.45},uStars:{value:0},uTime:o.uTime,uWind:o.uWind,uNoise:o.uNoise,uMountain:{value:new i}},l=new s({uniforms:a,vertexShader:O,fragmentShader:k,defines:this.tier===`high`?{HIGH:1}:{},side:1,depthWrite:!1,depthTest:!0,fog:!1});this.dome=new e(new u(100,32,16),l),this.dome.name=`sky-dome`,this.dome.frustumCulled=!1,this.dome.renderOrder=3,t.add(this.dome);let f=new s({uniforms:{uMountain:a.uMountain,uHorizon:a.uHorizon,uGround:a.uGround,uMid:a.uMid,uSunDir:a.uSunDir,uSunGlow:a.uSunGlow,uGlow:a.uGlow},vertexShader:A,fragmentShader:j,side:2,fog:!1});this.mountains=new e(M(r.seed||1),f),this.mountains.name=`sky-mountains`,this.mountains.renderOrder=1,this.mountains.frustumCulled=!1,this.mountains.matrixAutoUpdate=!1,t.add(this.mountains),this.cur.set(D.dusk),this.to.set(D.dusk),this._apply()}setMood(e,t=2){let n=D[e];n&&(this.mood=e,this.from.set(this.cur),this.to.set(n),this.blendDur=Math.max(0,t||0),this.blendT=0,this.blendDur<=0&&(this.blendT=1,this.cur.set(n),this._apply()))}flash(e=0xffffff,t=1){this.flashColor.set(e),this.flashAmt=m(t,0,1.5),this.flashT=.15}update(e){let t=this.game;o.uTime.value=t.time.now;let n=t.worldFX?.wind;if(n&&o.uWind.value.set(n.x,n.z),this.blendT<1){this.blendT=Math.min(1,this.blendT+e/Math.max(1e-4,this.blendDur));let t=r(0,1,this.blendT),n=this.from,i=this.to,a=this.cur;for(let e=0;e<w;e++)a[e]=n[e]+(i[e]-n[e])*t}this.flashT>0&&(this.flashT=Math.max(0,this.flashT-e)),this._apply();let i=t.rig?.head;i&&this.dome.position.copy(i)}_c(e,t){let n=x[e],r=this.cur;return t.setRGB(r[n],r[n+1],r[n+2])}_n(e){return this.cur[S[e]]}_apply(){let e=this.u,t=this.cur,n=this.game.scene;this._c(`zenith`,e.uZenith.value),this._c(`mid`,e.uMid.value),this._c(`horizon`,e.uHorizon.value),this._c(`fog`,e.uGround.value),this._c(`sunDisc`,e.uSunDisc.value),this._c(`sunGlow`,e.uSunGlow.value),this._c(`cloudLit`,e.uCloudLit.value),this._c(`cloudShade`,e.uCloudShade.value),this._c(`mountain`,e.uMountain.value),e.uSunSize.value=this._n(`sunSize`),e.uGlow.value=this._n(`glow`),e.uCloudCover.value=this._n(`cloudCover`),e.uStars.value=this._n(`stars`);let r=o.uSunDir.value.set(t[C],t[C+1],t[C+2]).normalize(),i=this.flashT>0?(this.flashT/.15)**2*this.flashAmt:0;e.uFlash.value.copy(this.flashColor).multiplyScalar(i*.08);let a=this._n(`hemiIntensity`)*(1+i*.9);this._c(`hemiSky`,this.hemi.color),i>0&&this.hemi.color.lerp(this.flashColor,i*.4),this._c(`hemiGround`,this.hemi.groundColor),this.hemi.intensity=a,this._c(`sunLight`,this.sun.color),this.sun.intensity=this._n(`sunIntensity`),this.sun.position.copy(r).multiplyScalar(100),o.uSunColor.value.copy(this.sun.color).multiplyScalar(this.sun.intensity),o.uHemiSky.value.copy(this.hemi.color).multiplyScalar(a),o.uHemiGround.value.copy(this.hemi.groundColor).multiplyScalar(a),n&&(n.fog&&(this._c(`fog`,n.fog.color),n.fog.near=this._n(`fogNear`),n.fog.far=this._n(`fogFar`)),n.background&&n.background.isColor&&this._c(`fog`,n.background))}color(e,t){return x[e]===void 0?t:this._c(e,t)}};export{v as SKY_MOODS,N as Sky};