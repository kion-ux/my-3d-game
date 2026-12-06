import{Dt as e,H as t,J as n,L as r,Z as i,_ as a,at as o,b as s,bn as c,c as l,gn as u,it as d,k as f,o as p,p as m,s as h,tn as g,u as _,vn as v,y,yn as b}from"./index-ByduW5jm.js";var x=4,S=2.5,C=4,w={high:{perCellK:1.1,near:14,far:54,fade:46,minFrac:.2,nearBlades:8,farBlades:5,flowerRate:.07,flowerFar:36,capK:1.25},quest:{perCellK:1.2,near:12,far:44,fade:37,minFrac:.18,nearBlades:7,farBlades:4,flowerRate:.05,flowerFar:28,capK:1},low:{perCellK:1,near:9,far:34,fade:28,minFrac:.15,nearBlades:5,farBlades:3,flowerRate:.03,flowerFar:20,capK:.7}},T=[0xf6efe0,0xffd34e,0xb9a0ee,0xff8a6e,9226495].map(e=>new t(e)),E=new t(0xeaf6ff);function D(e,t,n){let a=y(n),o=[],s=[],c=[];for(let n=0;n<e;n++){let r=n/e*Math.PI*2+a()*.9,i=.04+.26*Math.sqrt(a()),l=Math.cos(r)*i,u=Math.sin(r)*i,d=a()*Math.PI*2,f=Math.cos(d),p=Math.sin(d),m=.62+.5*a(),h=(t===2?.038:.06)+.025*a(),g=Math.cos(r)+(a()-.5)*.9,_=Math.sin(r)+(a()-.5)*.9,v=Math.hypot(g,_)||1,y=.1+.22*a();g=g/v*y,_=_/v*y;let b=o.length/3;if(o.push(l-f*h*.5,0,u-p*h*.5,l+f*h*.5,0,u+p*h*.5),s.push(0,m,0,m),t===2){let e=l+g*.28,t=u+_*.28,n=h*.36;o.push(e-f*n,m*.5,t-p*n,e+f*n,m*.5,t+p*n,l+g,m,u+_),s.push(.5,m,.5,m,1,m),c.push(b,b+1,b+2,b+1,b+3,b+2,b+2,b+3,b+4)}else o.push(l+g,m,u+_),s.push(1,m),c.push(b,b+1,b+2)}let l=new r;return l.setAttribute(`position`,new i(o,3)),l.setAttribute(`aBlade`,new i(s,2)),l.setIndex(c),l}function O(){let e=[],t=[],n=[],a=.05;e.push(-.014,0,0,.014,0,0,.041600000000000005,1,0,.0584,1,0),t.push(0,0,0,0,1,0,1,0),n.push(0,1,2,1,3,2);let o=e.length/3;e.push(a,1.04,0),t.push(1,2);for(let n=0;n<10;n++){let r=n/10*Math.PI*2,i=n%2==0?.11:.045;e.push(a+Math.cos(r)*i,1+(n%2==0?.06:.01),Math.sin(r)*i),t.push(1,1)}for(let e=0;e<10;e++)n.push(o,o+1+e,o+1+(e+1)%10);let s=new r;return s.setAttribute(`position`,new i(e,3)),s.setAttribute(`aBlade`,new i(t,2)),s.setIndex(n),s}var k=`
#include <common>
#include <fog_pars_vertex>
${p}
attribute vec2 aBlade;      // x: height fraction (0 root .. 1 tip), y: blade unit height (flowers: part id)
attribute vec4 aOffset;     // world base xyz, w: LOD rank / random seed
attribute vec4 aColor;      // linear ground colour, a: height scale (0 = hidden)
uniform float uTime;
uniform vec2 uWind;
uniform vec3 uCenter;
uniform vec4 uLod;          // near, far, fade start, min LOD fraction
uniform vec4 uPush[${C}];      // x, z, radius, start time
uniform vec4 uPushS;        // strengths
uniform sampler2D uFireTex;
uniform float uFireOn;
uniform vec4 uGrid;
${h}
varying vec3 vCol;
void main() {
  vec3 base = aOffset.xyz;
  float seed = aOffset.w;
  float dist = distance(base.xz, uCenter.xz);
  float far01 = smoothstep(uLod.x, uLod.y, dist);
  float vis = 1.0 - smoothstep(uLod.z, uLod.y, dist);
#ifndef FLOWER
  float frac = 1.0 - (1.0 - uLod.w) * far01;
  vis *= 1.0 - smoothstep(frac - 0.07, frac, seed);
#endif
  float fire = 0.0;
  if (uFireOn > 0.5) fire = texture2D(uFireTex, (base.xz + uGrid.x + 0.5) / uGrid.y).r;
  float H = aColor.a * vis * (1.0 - fire * 0.45);
  float t = aBlade.x;
  float ang = fract(seed * 91.7 + base.x * 0.37 + base.z * 0.21) * 6.2831853;
  float ca = cos(ang), sa = sin(ang);
  vec3 p = position;
#ifndef FLOWER
  p.xz *= 1.0 + far01 * 1.25;            // wider far blades compensate the thinner LOD
  float bh = aBlade.y * H;
#else
  float bh = H;
#endif
  p.xz = vec2(ca * p.x - sa * p.z, sa * p.x + ca * p.z);
  p.y *= H;
  // wind: gusts travelling downwind + per-clump flutter
  float wl = length(uWind);
  vec2 wd = uWind / max(wl, 1e-3);
  float ph = dot(base.xz, wd) * 0.22 - uTime * (1.1 + wl * 0.5);
  float gust = 0.5 + 0.5 * sin(ph) * (0.6 + 0.4 * sin(ph * 0.43 + 1.7));
  vec2 bend = uWind * (0.05 + 0.12 * gust) + vec2(sin(uTime * 2.1 + seed * 40.0), cos(uTime * 1.7 + seed * 33.0)) * 0.04;
  // shockwave pushes: wavefront travels out at 24 m/s, flattens radially, recovers in ~1.5 s
  for (int k = 0; k < ${C}; k++) {
    vec4 P = uPush[k];
    float age = uTime - P.w;
    if (age < 0.0 || age > 2.4) continue;
    vec2 dv = base.xz - P.xy;
    float d = length(dv);
    if (d > P.z) continue;
    float a = age - d / 24.0;
    if (a < 0.0) continue;
    float env = min(a * 12.0, 1.0) * exp(-a * 2.4);
    bend += dv / (d + 0.05) * uPushS[k] * env * (1.0 - d / P.z) * 1.8;
  }
  float bl = length(bend);
  bend *= min(1.0, 1.0 / max(bl, 1e-4));
  bl = min(bl, 1.0);
  float k2 = t * t;
  p.xz += bend * k2 * bh;
  p.y *= 1.0 - 0.55 * bl * bl * k2;
  vec3 wp = base + p;
  vec4 mvPosition = viewMatrix * vec4(wp, 1.0);
  gl_Position = projectionMatrix * mvPosition;
  // ---- colour (ground colour at the root -> brighter, warmer tips) and per-vertex lighting
  vec3 baseCol = aColor.rgb;
#ifdef FLOWER
  vec3 col = aBlade.y < 0.5 ? mix(vec3(0.05, 0.12, 0.03), vec3(0.16, 0.32, 0.07), t)
           : (aBlade.y < 1.5 ? baseCol : vec3(0.85, 0.55, 0.1));
#else
  float shade = fract(seed * 13.7 + aBlade.y * 7.1);
  vec3 col = mix(baseCol * 0.8, baseCol * (1.4 + 0.3 * shade) + vec3(0.05, 0.045, 0.0), t * t * (3.0 - 2.0 * t));
#endif
  vec3 N = normalize(vec3(bend.x * 0.5, 1.0, bend.y * 0.5));
  // baked ground shading at the root: building / tree shadows and contact occlusion (tips see a bit more sky)
  vec2 shd = groundShade(base.xz);
  vec3 irr = worldIrradianceShaded(N, shd.x, mix(shd.y, 1.0, 0.35 * t) * mix(vec3(1.0), uShadowTint, 1.0 - shd.x));
  col *= irr * RECIPROCAL_PI;
  vec3 V = normalize(cameraPosition - wp);
  float back = pow(max(dot(-V, uSunDir), 0.0), 3.0) * shd.x;
  col += (baseCol + vec3(0.03, 0.03, 0.0)) * uSunColor * back * t * 0.6;   // translucent tips against a low sun
  col += vec3(1.0, 0.33, 0.06) * fire * (0.25 + t) * 1.3;  // burning blades glow
  vCol = col;
  #include <fog_vertex>
}`,A=`
#include <common>
#include <fog_pars_fragment>
varying vec3 vCol;
void main() {
  gl_FragColor = vec4(vCol, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`,j=new b,M=class{constructor(e){this.game=e,this.M=0,this.bufs=[],this.enabled=!0,this._center=new v(1e9,1e9),this._forceRecenter=!0,this._ver=-1,this.stats={instances:0,near:0,far:0,flowers:0,tris:0}}init(e){let t=this.game,n=t.terrain;this.terrain=n,this.tier=_(t);let r=w[this.tier],i=t.quality?.grassDensity??1;this.cfg=Object.assign({},r,{perCell:3.2*i*r.perCellK}),this.L=Math.ceil(n.N/x);let a=this.L*this.L;this.cStart=new Int32Array(a),this.cClumps=new Int32Array(a),this.cFlowers=new Int32Array(a),this.cMesh=new Int8Array(a).fill(-1),this.cGpu=new Int32Array(a),this.cGpuN=new Int32Array(a),this.cFl=new Int32Array(a),this.cFlN=new Int32Array(a);let o=Math.ceil(this.cfg.far/x)+1,s=[];for(let e=-o;e<=o;e++)for(let t=-o;t<=o;t++)s.push([t,e,Math.hypot(t,e)]);s.sort((e,t)=>e[2]-t[2]),this.ring=new Int16Array(s.length*2),s.forEach((e,t)=>{this.ring[t*2]=e[0],this.ring[t*2+1]=e[1]}),this.pushes=[];for(let e=0;e<C;e++)this.pushes.push(new c(0,0,1,-99));this.pushS=new c;let d={uTime:l.uTime,uWind:l.uWind,uCenter:{value:new b},uPush:{value:this.pushes},uPushS:{value:this.pushS},uFireTex:l.uFireTex,uFireOn:l.uFireOn,uGrid:l.uGrid,uShadeTex:l.uShadeTex,uShadeK:l.uShadeK,uShadowTint:l.uShadowTint,uSunDir:l.uSunDir,uSunColor:l.uSunColor,uHemiSky:l.uHemiSky,uHemiGround:l.uHemiGround};this.uCenter=d.uCenter;let p=this.cfg;this.grassMat=new g({uniforms:{...u.clone(f.fog),...d,uLod:{value:new c(p.near,p.far,p.fade,p.minFrac)}},vertexShader:k,fragmentShader:A,side:2,fog:!0}),this.flowerMat=new g({uniforms:{...u.clone(f.fog),...d,uLod:{value:new c(p.near,p.flowerFar,p.flowerFar-6,1)}},vertexShader:k,fragmentShader:A,side:2,fog:!0,defines:{FLOWER:1}});let m=p.perCell,h=Math.PI*(p.near+x*1.5)**2,v=Math.PI*(p.far+x)**2,y=Math.ceil(h*m*1.05*p.capK),S=Math.ceil((v-Math.PI*p.near*p.near)*m*.62*p.capK),T=Math.ceil(Math.PI*(p.flowerFar+x)**2*m*p.flowerRate*.7+64);this.bufs=[this._makeBuf(D(p.nearBlades,2,101),y,this.grassMat,`grass-near`),this._makeBuf(D(p.farBlades,1,202),S,this.grassMat,`grass-far`),this._makeBuf(O(),T,this.flowerMat,`grass-flowers`)];for(let t of this.bufs)e.add(t.mesh);n.onChange((e,t,n,r)=>this._onTerrain(e,t,n,r));for(let e=0;e<n.grass.length;e+=97)if(n.grass[e]>0){this._rebuild();break}}_makeBuf(t,r,i,a){let s=new o;s.setIndex(t.index),s.setAttribute(`position`,t.getAttribute(`position`)),s.setAttribute(`aBlade`,t.getAttribute(`aBlade`));let c=new Float32Array(r*4),l=new Float32Array(r*4),u=new d(c,4).setUsage(n),f=new d(l,4).setUsage(n);s.setAttribute(`aOffset`,u),s.setAttribute(`aColor`,f),s.instanceCount=0;let p=new e(s,i);return p.name=a,p.frustumCulled=!1,p.matrixAutoUpdate=!1,{geo:s,mesh:p,off:c,col:l,aOff:u,aCol:f,cap:r,count:0,tris:t.index.count/3}}push(e,t,n=1){if(!e||!(t>0)||!(n>0))return;let r=l.uTime.value,i=0,a=1/0;for(let e=0;e<C;e++){let t=this.pushes[e].w;t<a&&(a=t,i=e)}this.pushes[i].set(e.x,e.z,t,r),this.pushS.setComponent(i,m(n,0,2))}cut(e,t,n){if(!this.M||!e||!t)return 0;let r=e.normal,i=n*n,a=0;return this._forChunks(t.x,t.z,n,n=>{let o=this.cStart[n],s=o+this.cClumps[n]+this.cFlowers[n],c=!1;for(let n=o;n<s;n++){let o=n*4,s=this.mOff[o],l=this.mOff[o+1],u=this.mOff[o+2],d=s-t.x,f=u-t.z;if(d*d+f*f>i)continue;let p=e.distanceToPoint(j.set(s,l,u)),m=this.mH[n],h=1;if(Math.abs(r.y)>.25){let e=-p/r.y;e>0&&e<m&&(h=Math.max(.15,e/m))}else Math.abs(p)<.3&&(h=.18);h<this.mCut[n]&&(this.mCut[n]=h,this._refresh(n,!1),c=!0,a++)}c&&this._upload(n)}),a}refresh(e,t){if(!this.M||!e)return;let n=t*t;this._forChunks(e.x,e.z,t,t=>{let r=this.cStart[t],i=r+this.cClumps[t]+this.cFlowers[t];for(let t=r;t<i;t++){let r=this.mOff[t*4]-e.x,i=this.mOff[t*4+2]-e.z;r*r+i*i<=n&&this._refresh(t,!0)}this._upload(t)})}update(e){let t=this.game;l.uTime.value=t.time.now;let n=t.worldFX?.wind;n&&l.uWind.value.set(n.x,n.z);let r=t.rig?.head;if(!r||(this.uCenter.value.copy(r),!this.M))return;let i=r.x-this._center.x,a=r.z-this._center.y;(this._forceRecenter||i*i+a*a>S*S)&&this._recenter(r.x,r.z)}rebuild(){this._rebuild()}_rebuild(){let e=this.terrain,t=e.N,n=this.L,r=this.cfg,i=e.cell,o=e.half,c=y(((this.game.seed||1)^0x6a09e667)>>>0),l=[],u=[],d=[],f=[],p=[],h=[],g=[],_=[];for(let v=0;v<n;v++)for(let y=0;y<n;y++){let b=v*n+y;g.length=0,_.length=0;for(let n=v*x;n<Math.min(t,v*x+x);n++)for(let v=y*x;v<Math.min(t,y*x+x);v++){let y=n*t+v,b=e.grass[y];if(b<.05)continue;let x=e.xOf(v),S=e.zOf(n),C=a(x*.06,S*.06,2,5),w=Math.floor(r.perCell*(.4+.6*b)+c());for(let e=0;e<w;e++){let e=m(x+(c()-.5)*i,-o+.05,o-.05),t=m(S+(c()-.5)*i,-o+.05,o-.05);g.push(l.length),l.push(e),u.push(t),d.push(y),p.push(0),h.push(0),f.push((.3+.28*c())*(.8+.25*b)*(1+.32*C))}let E=r.flowerRate*s(-.15,.55,a(x*.045+3.1,S*.045-7.3,2,9));if(c()<E*Math.max(1,w)){let e=m(x+(c()-.5)*i,-o+.05,o-.05),t=m(S+(c()-.5)*i,-o+.05,o-.05),n=Math.floor((a(x*.03,S*.03,1,21)*.5+.5)*T.length*1.6+c()*1.2)%T.length;_.push(l.length),l.push(e),u.push(t),d.push(y),p.push(1+n),h.push(c()),f.push(.34+.2*c())}}for(let e=g.length-1;e>0;e--){let t=Math.floor(c()*(e+1)),n=g[e];g[e]=g[t],g[t]=n}for(let e=0;e<g.length;e++)h[g[e]]=(e+c())/g.length;this.cClumps[b]=g.length,this.cFlowers[b]=_.length,N.push(...g,..._)}let v=N.length;this.M=v,this.mOff=new Float32Array(v*4),this.mCol=new Float32Array(v*4),this.mCell=new Int32Array(v),this.mH=new Float32Array(v),this.mCut=new Float32Array(v).fill(1),this.mKind=new Uint8Array(v);let b=0;for(let e=0;e<n*n;e++)this.cStart[e]=b,b+=this.cClumps[e]+this.cFlowers[e];for(let e=0;e<v;e++){let t=N[e];this.mOff[e*4]=l[t],this.mOff[e*4+2]=u[t],this.mOff[e*4+3]=h[t],this.mCell[e]=d[t],this.mH[e]=f[t],this.mKind[e]=p[t]}N.length=0;for(let e=0;e<v;e++)this._refresh(e,!0);this._ver=e.version,this.stats.instances=v,this._forceRecenter=!0}_refresh(e,t){let n=this.terrain,r=e*4,i=this.mCell[e];t&&(this.mOff[r+1]=n.heightAt(this.mOff[r],this.mOff[r+2]));let a=n.grass[i],o=n.scorch[i],c=this.mKind[e],l=this.mCol;if(c===0){let t;t=a>.04?this.mH[e]*(.5+.5*Math.min(1,a*1.25))*(1-.72*s(.25,.75,o)):o>.25&&n.soil[i]===0?this.mH[e]*.24:0;let c=n.aCol?n.aCol.array:null;c?(l[r]=c[i*3],l[r+1]=c[i*3+1],l[r+2]=c[i*3+2]):(l[r]=.1,l[r+1]=.25,l[r+2]=.05),l[r+3]=t*this.mCut[e]}else{let t=T[c-1],s=n.frozen[i],u=1-n.wet[i]*.3;l[r]=(t.r+(E.r-t.r)*s*.8)*u,l[r+1]=(t.g+(E.g-t.g)*s*.8)*u,l[r+2]=(t.b+(E.b-t.b)*s*.8)*u,l[r+3]=a>.04&&o<.3?this.mH[e]*this.mCut[e]:0}}_recenter(e,t){this._forceRecenter=!1,this._center.set(e,t);let n=this.terrain,r=this.cfg,i=this.L,a=n.cell,o=n.half,c=x*a;this.cMesh.fill(-1),this.cFlN.fill(0);let[l,u,d]=this.bufs,f=0,p=0,m=0,h=Math.floor(Math.round((e+o)/a)/x),g=Math.floor(Math.round((t+o)/a)/x),_=this.ring;for(let n=0;n<_.length;n+=2){let v=h+_[n],y=g+_[n+1];if(v<0||y<0||v>=i||y>=i)continue;let b=y*i+v,x=this.cClumps[b],C=this.cFlowers[b];if(!x&&!C)continue;let w=-o+v*c-.5*a,T=-o+y*c-.5*a,E=Math.max(w-e,0,e-(w+c)),D=Math.max(T-t,0,t-(T+c)),O=Math.sqrt(E*E+D*D);if(O>r.far)continue;let k=this.cStart[b];if(x){if(O<r.near)f+x<=l.cap&&(this._copy(l,f,k,x),this.cMesh[b]=0,this.cGpu[b]=f,this.cGpuN[b]=x,f+=x);else{let e=1-(1-r.minFrac)*s(r.near,r.far,Math.max(0,O-S)),t=Math.min(x,Math.ceil(x*e+.5));t>0&&p+t<=u.cap&&(this._copy(u,p,k,t),this.cMesh[b]=1,this.cGpu[b]=p,this.cGpuN[b]=t,p+=t)}}C&&O<r.flowerFar&&m+C<=d.cap&&(this._copy(d,m,k+x,C),this.cFl[b]=m,this.cFlN[b]=C,m+=C)}let v=[f,p,m];for(let e=0;e<3;e++){let t=this.bufs[e];t.count=v[e],t.geo.instanceCount=v[e],v[e]>0&&(t.aOff.clearUpdateRanges(),t.aCol.clearUpdateRanges(),t.aOff.addUpdateRange(0,v[e]*4),t.aCol.addUpdateRange(0,v[e]*4),t.aOff.needsUpdate=!0,t.aCol.needsUpdate=!0)}this.stats.near=f,this.stats.far=p,this.stats.flowers=m,this.stats.tris=f*l.tris+p*u.tris+m*d.tris}_copy(e,t,n,r){e.off.set(this.mOff.subarray(n*4,(n+r)*4),t*4),e.col.set(this.mCol.subarray(n*4,(n+r)*4),t*4)}_upload(e){let t=this.cStart[e],n=this.cMesh[e];if(n>=0){let r=this.bufs[n],i=this.cGpu[e],a=this.cGpuN[e];this._copy(r,i,t,a),r.aOff.addUpdateRange(i*4,a*4),r.aCol.addUpdateRange(i*4,a*4),r.aOff.needsUpdate=!0,r.aCol.needsUpdate=!0}let r=this.cFlN[e];if(r>0){let n=this.bufs[2],i=this.cFl[e];this._copy(n,i,t+this.cClumps[e],r),n.aOff.addUpdateRange(i*4,r*4),n.aCol.addUpdateRange(i*4,r*4),n.aOff.needsUpdate=!0,n.aCol.needsUpdate=!0}}_forChunks(e,t,n,r){let i=this.terrain,a=this.L,o=Math.max(0,Math.floor(Math.floor(i.ix(e-n)-1)/x)),s=Math.min(a-1,Math.floor(Math.ceil(i.ix(e+n)+1)/x)),c=Math.max(0,Math.floor(Math.floor(i.iz(t-n)-1)/x)),l=Math.min(a-1,Math.floor(Math.ceil(i.iz(t+n)+1)/x));for(let e=c;e<=l;e++)for(let t=o;t<=s;t++)r(e*a+t)}_onTerrain(e,t,n,r){let i=this.terrain,a=i.N,o=this.L;if(e<=0&&t<=0&&n>=a-1&&r>=a-1){this._rebuild();return}if(!this.M)return;(i.updateSeq===void 0||i.updateSeq!==this._seq)&&(this._seq=i.updateSeq,this._heights=i.version!==this._ver,this._ver=i.version);let s=this._heights;e=Math.max(0,e-1),t=Math.max(0,t-1),n=Math.min(a-1,n+1),r=Math.min(a-1,r+1);let c=Math.floor(e/x),l=Math.min(o-1,Math.floor(n/x)),u=Math.floor(t/x),d=Math.min(o-1,Math.floor(r/x));for(let i=u;i<=d;i++)for(let u=c;u<=l;u++){let c=i*o+u,l=this.cStart[c],d=l+this.cClumps[c]+this.cFlowers[c];if(d!==l){for(let i=l;i<d;i++){let o=this.mCell[i],c=o%a,l=o/a|0;c<e||c>n||l<t||l>r||this._refresh(i,s)}this._upload(c)}}}},N=[];export{M as Grass};