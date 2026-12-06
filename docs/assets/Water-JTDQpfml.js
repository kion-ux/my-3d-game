import{B as e,Et as t,G as n,Ht as r,O as i,V as a,Yt as o,a as s,en as c,gn as l,gt as u,hn as d,r as f,s as p,v as m,vn as h,yn as g}from"./index-DE3g1eIk.js";var _=8,v=600,y=new h(1,.25,1),b=new h,x=`
#include <common>
#include <fog_pars_vertex>
varying vec3 vWorld;
void main() {
  vec4 wp = modelMatrix * vec4(position, 1.0);
  vWorld = wp.xyz;
  vec4 mvPosition = viewMatrix * wp;
  gl_Position = projectionMatrix * mvPosition;
  #include <fog_vertex>
}`,S=`
#include <common>
#include <fog_pars_fragment>
${f}
uniform sampler2D uNoise;
uniform sampler2D uDepth;
uniform float uTime;
uniform vec4 uGrid;
uniform vec3 uSunDir, uSunColor, uZenith, uHorizon, uDeep, uShallow, uFoam, uHemiSky;
uniform vec4 uRipples[${_}];
varying vec3 vWorld;
void main() {
  vec2 xz = vWorld.xz;
  // ---- depth below the surface (outside the map = deep lake)
  float inside = step(abs(xz.x), uGrid.x - 0.5) * step(abs(xz.y), uGrid.x - 0.5);
  vec4 dt = texture2D(uDepth, (xz + uGrid.x + 0.5) / uGrid.y);
  float depth = mix(4.0, dt.r * 3.5 - 0.5, inside);
  float frost = dt.g * inside;
  // ---- waves: two scrolling gradient samples of the noise texture
  vec4 n1 = texture2D(uNoise, xz * 0.043 + vec2(uTime * 0.011, uTime * 0.006));
  vec4 n2 = texture2D(uNoise, xz * 0.12 + vec2(-uTime * 0.019, uTime * 0.023));
  vec2 grad = (n1.gb - 0.5) * 0.9 + (n2.gb - 0.5) * 0.55;
#ifdef HIGH
  vec4 n3 = texture2D(uNoise, xz * 0.31 + vec2(uTime * 0.031, -uTime * 0.017));
  grad += (n3.gb - 0.5) * 0.3;
#endif
  // ---- ripple rings (disturb / splash)
  float ring = 0.0;
  for (int i = 0; i < ${_}; i++) {
    vec4 r = uRipples[i];
    float age = uTime - r.z;
    if (age < 0.0 || age > 3.2 || r.w <= 0.0) continue;
    vec2 dv = xz - r.xy;
    float d = length(dv);
    float rad = 0.3 + age * (1.6 + r.w * 0.8);
    float w = exp(-(d - rad) * (d - rad) * 5.0) * r.w * exp(-age * 1.15);
    grad += dv / (d + 0.001) * w * 1.4 * sin((d - rad) * 9.0);
    ring += w;
  }
  vec3 N = normalize(vec3(-grad.x * 0.45, 1.0, -grad.y * 0.45));
  vec3 V = normalize(cameraPosition - vWorld);
  float ndv = max(dot(N, V), 0.0);
  float fres = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);
  vec3 R = reflect(-V, N);
  vec3 sky = mix(uHorizon * 0.75, uZenith * 1.1, smoothstep(-0.02, 0.3, R.y));
  // ---- body colour: shallow turquoise over the bed, deep teal
  float shallow = 1.0 - smoothstep(0.0, 1.8, depth);
  vec3 body = mix(uDeep, uShallow, shallow);
  body *= 0.85 + 0.3 * n1.r;                                  // gentle colour shift
  vec3 col = mix(body, sky, clamp(fres, 0.0, 0.55));
  // ---- sun glints / sparkles
  float spec = pow(max(dot(R, uSunDir), 0.0), 220.0);
  float spark = smoothstep(0.72, 0.95, n2.a) * pow(max(dot(R, uSunDir), 0.0), 18.0);
  col += uSunColor * (spec * 0.55 + spark * 0.35) * (1.0 - frost);
  // ---- shoreline foam (noisy, animated) + ripple foam
  float fn = texture2D(uNoise, xz * 0.33 + vec2(uTime * 0.025, -uTime * 0.018)).a;
  float shore = 1.0 - smoothstep(0.0, 0.13, depth + (fn - 0.5) * 0.12);
  float band = smoothstep(0.45, 0.55, fract(depth * 3.0 - uTime * 0.18 + fn * 0.6)) * smoothstep(0.08, 0.16, depth) * (1.0 - smoothstep(0.22, 0.45, depth));
  float foam = clamp(shore * 0.85 + band * 0.25 + ring * 0.45, 0.0, 1.0) * inside;
  col = mix(col, uFoam * (0.55 + 0.25 * uHemiSky), foam * 0.85);
  // ---- frost / ice sheet (pieces draw the real ice; this shows at the borders and without pieces)
  if (frost > 0.01) {
    float crack = 1.0 - smoothstep(0.0, 0.03, abs(n2.r - 0.5));
    vec3 ice = mix(vec3(0.62, 0.82, 0.9), vec3(0.88, 0.96, 1.0), n1.a) * (0.45 + 0.25 * uHemiSky);
    ice = mix(ice, ice * 0.7, crack * 0.5);
    col = mix(col, ice, smoothstep(0.25, 0.75, frost));
  }
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`,C=class{constructor(e){this.game=e,this.mesh=null,this.tiles=new Map,this.rippleSlot=0,this._tileCheckT=0,this._inWater=new WeakMap,this._pieceCursor=0}init(f){let m=this.game,h=m.terrain;this.tier=p(m),this.N=h.N;let v=h.N*h.N;this.frozen=new Uint8Array(v),this.depthData=new Uint8Array(v*4),this.depthTex=new n(this.depthData,h.N,h.N,o,l),this.depthTex.magFilter=u,this.depthTex.minFilter=u,this.depthTex.wrapS=this.depthTex.wrapT=e,this.depthTex.needsUpdate=!0;let y=[];for(let e=0;e<_;e++)y.push(new g(0,0,-99,0));this.uniforms={...d.clone(i.fog),uNoise:s.uNoise,uDepth:{value:this.depthTex},uTime:s.uTime,uGrid:s.uGrid,uSunDir:s.uSunDir,uSunColor:s.uSunColor,uZenith:s.uZenith,uHorizon:s.uHorizon,uHemiSky:{value:new a(1,1,1)},uDeep:{value:new a(1789276)},uShallow:{value:new a(5019277)},uFoam:{value:new a(0xfff0e0)},uRipples:{value:y}};let b=new c({uniforms:this.uniforms,vertexShader:x,fragmentShader:S,fog:!0,defines:this.tier===`high`?{HIGH:1}:{}}),C=new r(720,720,1,1);C.rotateX(-Math.PI/2),this.mesh=new t(C,b),this.mesh.name=`water`,this.mesh.position.y=h.waterLevel,this.mesh.renderOrder=2,this.mesh.frustumCulled=!1,this.mesh.matrixAutoUpdate=!1,this.mesh.updateMatrix(),f.add(this.mesh),this._depthVersion=-1,h.onChange((e,t,n,r)=>this._onTerrain(e,t,n,r)),this._writeDepth(0,0,h.N-1,h.N-1),this._freezeCb=(e,t,n)=>this._freezeVertex(e,t,n),this._meltCb=e=>this._meltVertex(e)}isWater(e,t){return this.game.terrain.isWater(e,t)}levelAt(e,t){return this.isWater(e,t)?this.game.terrain.waterLevel:-1/0}isFrozen(e,t){let n=this.game.terrain.indexAt(e,t);return n>=0&&this.frozen[n]>0}freeze(e,t,n=null){let r=this.game.terrain;return!r||t<=0?0:(this._frozeCount=0,this._owner=n,this._dirty=!1,r.forEachInRadius(e.x,e.z,t,this._freezeCb),this._dirty&&(this.depthTex.needsUpdate=!0),this._frozeCount>0&&(this.game.audio?.play?.(`freeze`,b.set(e.x,r.waterLevel,e.z),{volume:Math.min(1,.3+this._frozeCount*.02)}),this.game.particles?.emit?.(`frost`,b,Math.min(14,2+this._frozeCount),{speed:[.3,1.2],life:[.4,.9]})),this._frozeCount)}melt(e,t){let n=this.game.terrain;return!n||t<=0||this.tiles.size===0&&!this._anyFrozen?0:(this._meltCount=0,this._dirty=!1,n.forEachInRadius(e.x,e.z,t,this._meltCb),this._dirty&&(this.depthTex.needsUpdate=!0),this._meltCount>0&&(b.set(e.x,n.waterLevel+.1,e.z),this.game.particles?.emit?.(`smoke`,b,Math.min(8,1+(this._meltCount>>2)),{speed:[.3,.9],life:[.8,1.6],color:0xe8f2f8}),this.disturb(b,Math.min(4,t))),this._meltCount)}splash(e,t=1){let n=this.game,r=n.terrain.waterLevel;b.set(e.x,r+.02,e.z),n.particles?.burst?.(`splash`,b,t),n.vfx?.ring?.(b,null,{color:0xe6f6ff,radius:.8+t*1.2,life:.55,width:.15}),n.audio?.play?.(`splash`,b,{volume:m(.3+t*.4,.2,1)}),this.disturb(b,t)}disturb(e,t=1){let n=this.game.terrain;if(!n)return;let r=Math.max(.5,t);if(!n.isWater(e.x,e.z)&&!n.isWater(e.x+r,e.z)&&!n.isWater(e.x-r,e.z)&&!n.isWater(e.x,e.z+r)&&!n.isWater(e.x,e.z-r)||e.y>n.waterLevel+Math.max(3,r*1.5))return;let i=this.uniforms.uRipples.value[this.rippleSlot];this.rippleSlot=(this.rippleSlot+1)%_,i.set(e.x,e.z,s.uTime.value,m(.35+r*.25,.3,1.6))}update(e){let t=this.game,n=t.sky;n&&typeof n.color==`function`&&(n.color(`waterDeep`,this.uniforms.uDeep.value),n.color(`waterShallow`,this.uniforms.uShallow.value),n.color(`foam`,this.uniforms.uFoam.value));let r=s.uHemiSky.value;this.uniforms.uHemiSky.value.setRGB(Math.min(1.5,r.r*.45),Math.min(1.5,r.g*.45),Math.min(1.5,r.b*.45));for(let e of t.combatants())this._checkSubmerge(e,e.position,e.radius||.4,e.velocity);let i=t.pieces?.list;if(Array.isArray(i)&&i.length){let e=Math.min(24,i.length);for(let t=0;t<e;t++){this._pieceCursor=(this._pieceCursor+1)%i.length;let e=i[this._pieceCursor];e&&!e.static&&e.position&&this._checkSubmerge(e,e.position,e.radius||.3,null)}}if(this._tileCheckT-=e,this._tileCheckT<=0&&this.tiles.size){this._tileCheckT=.5;let e=!1;for(let[n,r]of this.tiles)if(!r||!r.static||r.removed||r.dead||r.alive===!1||r.body===null)this.tiles.delete(n),this.frozen[n]=0,this.depthData[n*4+1]=0,e=!0;else if(!this.frozen[n]){this.tiles.delete(n);try{t.pieces?.remove?.(r)}catch(e){t.reportError(`water.tile remove`,e)}}e&&(this.depthTex.needsUpdate=!0)}}clear(){let e=this.game.pieces;for(let t of this.tiles.values())try{e?.remove?.(t)}catch{}this.tiles.clear(),this.frozen.fill(0);for(let e=0;e<this.frozen.length;e++)this.depthData[e*4+1]=0;this._anyFrozen=!1,this.depthTex.needsUpdate=!0}_checkSubmerge(e,t,n,r){let i=this.game.terrain;if(!i.inside(t.x,t.z))return;let a=this._inWater.get(e)===!0,o=t.y<i.waterLevel+.05&&t.y>i.waterLevel-3&&i.isWater(t.x,t.z)&&!this.isFrozen(t.x,t.z);if(o!==a&&(this._inWater.set(e,o),o)){let e=r?Math.abs(r.y)+.3*Math.hypot(r.x,r.z):3;e>.8?this.splash(t,m(n*1.2+e*.12,.4,2.5)):this.disturb(t,n*2)}}_freezeVertex(e,t,n){if(this.frozen[e])return;let r=this.game.terrain,i=r.xOf(t),a=r.zOf(n);if(!r.isWater(i,a))return;let o=this.game.pieces;if(o&&!o.__null&&typeof o.spawnBox==`function`){let t=this.tiles.get(e);if(t){this.tiles.delete(e);try{o.remove?.(t)}catch{}}if(this.tiles.size>=v)return;let n=null;try{n=o.spawnBox({pos:new h(i,r.waterLevel+.06-y.y/2,a),size:y,material:`ice`,static:!0})}catch(e){this.game.reportError(`water.freeze spawnBox`,e)}if(!n)return;this.tiles.set(e,n)}this.frozen[e]=1,this._anyFrozen=!0,this.depthData[e*4+1]=255,this._dirty=!0,this._frozeCount++}_meltVertex(e){if(!this.frozen[e])return;this.frozen[e]=0,this.depthData[e*4+1]=0,this._dirty=!0,this._meltCount++;let t=this.tiles.get(e);if(t){this.tiles.delete(e);try{t.static&&this.game.pieces?.remove?.(t)}catch(e){this.game.reportError(`water.melt remove`,e)}}}_onTerrain(e,t,n,r){let i=this.game.terrain;(i.updateSeq===void 0||i.updateSeq!==this._seq)&&(this._seq=i.updateSeq,this._heightsChanged=i.version!==this._depthVersion),this._heightsChanged&&this._writeDepth(e,t,n,r)}_writeDepth(e,t,n,r){let i=this.game.terrain,a=i.N,o=i.h,s=i.waterLevel,c=this.depthData;for(let i=t;i<=r;i++)for(let t=e;t<=n;t++){let e=i*a+t,n=s-o[e];c[e*4]=Math.round(m((n+.5)/3.5,0,1)*255),c[e*4+1]=this.frozen[e]?255:0,c[e*4+3]=255,this.frozen[e]&&n<.02&&(this.frozen[e]=0,c[e*4+1]=0)}this._depthVersion=i.version,this.depthTex.needsUpdate=!0}};export{C as Water};