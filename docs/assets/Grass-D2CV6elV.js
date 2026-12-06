import{Et as e,I as t,O as n,S as r,T as i,V as a,X as o,_n as s,a as c,en as l,hn as u,i as d,it as f,q as p,rt as m,s as h,v as g,vn as _,w as v,yn as y}from"./index-DE3g1eIk.js";var b=4,x=2.5,S=4,C={high:{perCellK:1.1,near:14,far:54,fade:46,minFrac:.2,nearBlades:8,farBlades:5,flowerRate:.07,flowerFar:36,capK:1.25},quest:{perCellK:1.2,near:12,far:44,fade:37,minFrac:.18,nearBlades:7,farBlades:4,flowerRate:.05,flowerFar:28,capK:1},low:{perCellK:1,near:9,far:34,fade:28,minFrac:.15,nearBlades:5,farBlades:3,flowerRate:.03,flowerFar:20,capK:.7}},w=[0xf6efe0,0xffd34e,0xb9a0ee,0xff8a6e,9226495].map(e=>new a(e)),T=new a(0xeaf6ff);function E(e,n,r){let i=v(r),a=[],s=[],c=[];for(let t=0;t<e;t++){let r=t/e*Math.PI*2+i()*.9,o=.04+.26*Math.sqrt(i()),l=Math.cos(r)*o,u=Math.sin(r)*o,d=i()*Math.PI*2,f=Math.cos(d),p=Math.sin(d),m=.62+.5*i(),h=(n===2?.038:.06)+.025*i(),g=Math.cos(r)+(i()-.5)*.9,_=Math.sin(r)+(i()-.5)*.9,v=Math.hypot(g,_)||1,y=.1+.22*i();g=g/v*y,_=_/v*y;let b=a.length/3;if(a.push(l-f*h*.5,0,u-p*h*.5,l+f*h*.5,0,u+p*h*.5),s.push(0,m,0,m),n===2){let e=l+g*.28,t=u+_*.28,n=h*.36;a.push(e-f*n,m*.5,t-p*n,e+f*n,m*.5,t+p*n,l+g,m,u+_),s.push(.5,m,.5,m,1,m),c.push(b,b+1,b+2,b+1,b+3,b+2,b+2,b+3,b+4)}else a.push(l+g,m,u+_),s.push(1,m),c.push(b,b+1,b+2)}let l=new t;return l.setAttribute(`position`,new o(a,3)),l.setAttribute(`aBlade`,new o(s,2)),l.setIndex(c),l}function D(){let e=[],n=[],r=[],i=.05;e.push(-.014,0,0,.014,0,0,.041600000000000005,1,0,.0584,1,0),n.push(0,0,0,0,1,0,1,0),r.push(0,1,2,1,3,2);let a=e.length/3;e.push(i,1.04,0),n.push(1,2);for(let t=0;t<10;t++){let r=t/10*Math.PI*2,a=t%2==0?.11:.045;e.push(i+Math.cos(r)*a,1+(t%2==0?.06:.01),Math.sin(r)*a),n.push(1,1)}for(let e=0;e<10;e++)r.push(a,a+1+e,a+1+(e+1)%10);let s=new t;return s.setAttribute(`position`,new o(e,3)),s.setAttribute(`aBlade`,new o(n,2)),s.setIndex(r),s}var O=`
#include <common>
#include <fog_pars_vertex>
${d}
attribute vec2 aBlade;      // x: height fraction (0 root .. 1 tip), y: blade unit height (flowers: part id)
attribute vec4 aOffset;     // world base xyz, w: LOD rank / random seed
attribute vec4 aColor;      // linear ground colour, a: height scale (0 = hidden)
uniform float uTime;
uniform vec2 uWind;
uniform vec3 uCenter;
uniform vec4 uLod;          // near, far, fade start, min LOD fraction
uniform vec4 uPush[${S}];      // x, z, radius, start time
uniform vec4 uPushS;        // strengths
uniform sampler2D uFireTex;
uniform float uFireOn;
uniform vec4 uGrid;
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
  for (int k = 0; k < ${S}; k++) {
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
  vec3 irr = worldIrradiance(N);
  col *= irr * RECIPROCAL_PI;
  vec3 V = normalize(cameraPosition - wp);
  float back = pow(max(dot(-V, uSunDir), 0.0), 3.0);
  col += (baseCol + vec3(0.03, 0.03, 0.0)) * uSunColor * back * t * 0.6;   // translucent tips against a low sun
  col += vec3(1.0, 0.33, 0.06) * fire * (0.25 + t) * 1.3;  // burning blades glow
  vCol = col;
  #include <fog_vertex>
}`,k=`
#include <common>
#include <fog_pars_fragment>
varying vec3 vCol;
void main() {
  gl_FragColor = vec4(vCol, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`,A=new _,j=class{constructor(e){this.game=e,this.M=0,this.bufs=[],this.enabled=!0,this._center=new s(1e9,1e9),this._forceRecenter=!0,this._ver=-1,this.stats={instances:0,near:0,far:0,flowers:0,tris:0}}init(e){let t=this.game,r=t.terrain;this.terrain=r,this.tier=h(t);let i=C[this.tier],a=t.quality?.grassDensity??1;this.cfg=Object.assign({},i,{perCell:3.2*a*i.perCellK}),this.L=Math.ceil(r.N/b);let o=this.L*this.L;this.cStart=new Int32Array(o),this.cClumps=new Int32Array(o),this.cFlowers=new Int32Array(o),this.cMesh=new Int8Array(o).fill(-1),this.cGpu=new Int32Array(o),this.cGpuN=new Int32Array(o),this.cFl=new Int32Array(o),this.cFlN=new Int32Array(o);let s=Math.ceil(this.cfg.far/b)+1,d=[];for(let e=-s;e<=s;e++)for(let t=-s;t<=s;t++)d.push([t,e,Math.hypot(t,e)]);d.sort((e,t)=>e[2]-t[2]),this.ring=new Int16Array(d.length*2),d.forEach((e,t)=>{this.ring[t*2]=e[0],this.ring[t*2+1]=e[1]}),this.pushes=[];for(let e=0;e<S;e++)this.pushes.push(new y(0,0,1,-99));this.pushS=new y;let f={uTime:c.uTime,uWind:c.uWind,uCenter:{value:new _},uPush:{value:this.pushes},uPushS:{value:this.pushS},uFireTex:c.uFireTex,uFireOn:c.uFireOn,uGrid:c.uGrid,uSunDir:c.uSunDir,uSunColor:c.uSunColor,uHemiSky:c.uHemiSky,uHemiGround:c.uHemiGround};this.uCenter=f.uCenter;let p=this.cfg;this.grassMat=new l({uniforms:{...u.clone(n.fog),...f,uLod:{value:new y(p.near,p.far,p.fade,p.minFrac)}},vertexShader:O,fragmentShader:k,side:2,fog:!0}),this.flowerMat=new l({uniforms:{...u.clone(n.fog),...f,uLod:{value:new y(p.near,p.flowerFar,p.flowerFar-6,1)}},vertexShader:O,fragmentShader:k,side:2,fog:!0,defines:{FLOWER:1}});let m=p.perCell,g=Math.PI*(p.near+b*1.5)**2,v=Math.PI*(p.far+b)**2,x=Math.ceil(g*m*1.05*p.capK),w=Math.ceil((v-Math.PI*p.near*p.near)*m*.62*p.capK),T=Math.ceil(Math.PI*(p.flowerFar+b)**2*m*p.flowerRate*.7+64);this.bufs=[this._makeBuf(E(p.nearBlades,2,101),x,this.grassMat,`grass-near`),this._makeBuf(E(p.farBlades,1,202),w,this.grassMat,`grass-far`),this._makeBuf(D(),T,this.flowerMat,`grass-flowers`)];for(let t of this.bufs)e.add(t.mesh);r.onChange((e,t,n,r)=>this._onTerrain(e,t,n,r));for(let e=0;e<r.grass.length;e+=97)if(r.grass[e]>0){this._rebuild();break}}_makeBuf(t,n,r,i){let a=new f;a.setIndex(t.index),a.setAttribute(`position`,t.getAttribute(`position`)),a.setAttribute(`aBlade`,t.getAttribute(`aBlade`));let o=new Float32Array(n*4),s=new Float32Array(n*4),c=new m(o,4).setUsage(p),l=new m(s,4).setUsage(p);a.setAttribute(`aOffset`,c),a.setAttribute(`aColor`,l),a.instanceCount=0;let u=new e(a,r);return u.name=i,u.frustumCulled=!1,u.matrixAutoUpdate=!1,{geo:a,mesh:u,off:o,col:s,aOff:c,aCol:l,cap:n,count:0,tris:t.index.count/3}}push(e,t,n=1){if(!e||!(t>0)||!(n>0))return;let r=c.uTime.value,i=0,a=1/0;for(let e=0;e<S;e++){let t=this.pushes[e].w;t<a&&(a=t,i=e)}this.pushes[i].set(e.x,e.z,t,r),this.pushS.setComponent(i,g(n,0,2))}cut(e,t,n){if(!this.M||!e||!t)return 0;let r=e.normal,i=n*n,a=0;return this._forChunks(t.x,t.z,n,n=>{let o=this.cStart[n],s=o+this.cClumps[n]+this.cFlowers[n],c=!1;for(let n=o;n<s;n++){let o=n*4,s=this.mOff[o],l=this.mOff[o+1],u=this.mOff[o+2],d=s-t.x,f=u-t.z;if(d*d+f*f>i)continue;let p=e.distanceToPoint(A.set(s,l,u)),m=this.mH[n],h=1;if(Math.abs(r.y)>.25){let e=-p/r.y;e>0&&e<m&&(h=Math.max(.15,e/m))}else Math.abs(p)<.3&&(h=.18);h<this.mCut[n]&&(this.mCut[n]=h,this._refresh(n,!1),c=!0,a++)}c&&this._upload(n)}),a}refresh(e,t){if(!this.M||!e)return;let n=t*t;this._forChunks(e.x,e.z,t,t=>{let r=this.cStart[t],i=r+this.cClumps[t]+this.cFlowers[t];for(let t=r;t<i;t++){let r=this.mOff[t*4]-e.x,i=this.mOff[t*4+2]-e.z;r*r+i*i<=n&&this._refresh(t,!0)}this._upload(t)})}update(e){let t=this.game;c.uTime.value=t.time.now;let n=t.worldFX?.wind;n&&c.uWind.value.set(n.x,n.z);let r=t.rig?.head;if(!r||(this.uCenter.value.copy(r),!this.M))return;let i=r.x-this._center.x,a=r.z-this._center.y;(this._forceRecenter||i*i+a*a>x*x)&&this._recenter(r.x,r.z)}rebuild(){this._rebuild()}_rebuild(){let e=this.terrain,t=e.N,n=this.L,a=this.cfg,o=e.cell,s=e.half,c=v(((this.game.seed||1)^0x6a09e667)>>>0),l=[],u=[],d=[],f=[],p=[],m=[],h=[],_=[];for(let v=0;v<n;v++)for(let y=0;y<n;y++){let x=v*n+y;h.length=0,_.length=0;for(let n=v*b;n<Math.min(t,v*b+b);n++)for(let v=y*b;v<Math.min(t,y*b+b);v++){let y=n*t+v,b=e.grass[y];if(b<.05)continue;let x=e.xOf(v),S=e.zOf(n),C=r(x*.06,S*.06,2,5),T=Math.floor(a.perCell*(.4+.6*b)+c());for(let e=0;e<T;e++){let e=g(x+(c()-.5)*o,-s+.05,s-.05),t=g(S+(c()-.5)*o,-s+.05,s-.05);h.push(l.length),l.push(e),u.push(t),d.push(y),p.push(0),m.push(0),f.push((.3+.28*c())*(.8+.25*b)*(1+.32*C))}let E=a.flowerRate*i(-.15,.55,r(x*.045+3.1,S*.045-7.3,2,9));if(c()<E*Math.max(1,T)){let e=g(x+(c()-.5)*o,-s+.05,s-.05),t=g(S+(c()-.5)*o,-s+.05,s-.05),n=Math.floor((r(x*.03,S*.03,1,21)*.5+.5)*w.length*1.6+c()*1.2)%w.length;_.push(l.length),l.push(e),u.push(t),d.push(y),p.push(1+n),m.push(c()),f.push(.34+.2*c())}}for(let e=h.length-1;e>0;e--){let t=Math.floor(c()*(e+1)),n=h[e];h[e]=h[t],h[t]=n}for(let e=0;e<h.length;e++)m[h[e]]=(e+c())/h.length;this.cClumps[x]=h.length,this.cFlowers[x]=_.length,M.push(...h,..._)}let y=M.length;this.M=y,this.mOff=new Float32Array(y*4),this.mCol=new Float32Array(y*4),this.mCell=new Int32Array(y),this.mH=new Float32Array(y),this.mCut=new Float32Array(y).fill(1),this.mKind=new Uint8Array(y);let x=0;for(let e=0;e<n*n;e++)this.cStart[e]=x,x+=this.cClumps[e]+this.cFlowers[e];for(let e=0;e<y;e++){let t=M[e];this.mOff[e*4]=l[t],this.mOff[e*4+2]=u[t],this.mOff[e*4+3]=m[t],this.mCell[e]=d[t],this.mH[e]=f[t],this.mKind[e]=p[t]}M.length=0;for(let e=0;e<y;e++)this._refresh(e,!0);this._ver=e.version,this.stats.instances=y,this._forceRecenter=!0}_refresh(e,t){let n=this.terrain,r=e*4,a=this.mCell[e];t&&(this.mOff[r+1]=n.heightAt(this.mOff[r],this.mOff[r+2]));let o=n.grass[a],s=n.scorch[a],c=this.mKind[e],l=this.mCol;if(c===0){let t;t=o>.04?this.mH[e]*(.5+.5*Math.min(1,o*1.25))*(1-.72*i(.25,.75,s)):s>.25&&n.soil[a]===0?this.mH[e]*.24:0;let c=n.aCol?n.aCol.array:null;c?(l[r]=c[a*3],l[r+1]=c[a*3+1],l[r+2]=c[a*3+2]):(l[r]=.1,l[r+1]=.25,l[r+2]=.05),l[r+3]=t*this.mCut[e]}else{let t=w[c-1],i=n.frozen[a],u=1-n.wet[a]*.3;l[r]=(t.r+(T.r-t.r)*i*.8)*u,l[r+1]=(t.g+(T.g-t.g)*i*.8)*u,l[r+2]=(t.b+(T.b-t.b)*i*.8)*u,l[r+3]=o>.04&&s<.3?this.mH[e]*this.mCut[e]:0}}_recenter(e,t){this._forceRecenter=!1,this._center.set(e,t);let n=this.terrain,r=this.cfg,a=this.L,o=n.cell,s=n.half,c=b*o;this.cMesh.fill(-1),this.cFlN.fill(0);let[l,u,d]=this.bufs,f=0,p=0,m=0,h=Math.floor(Math.round((e+s)/o)/b),g=Math.floor(Math.round((t+s)/o)/b),_=this.ring;for(let n=0;n<_.length;n+=2){let v=h+_[n],y=g+_[n+1];if(v<0||y<0||v>=a||y>=a)continue;let b=y*a+v,S=this.cClumps[b],C=this.cFlowers[b];if(!S&&!C)continue;let w=-s+v*c-.5*o,T=-s+y*c-.5*o,E=Math.max(w-e,0,e-(w+c)),D=Math.max(T-t,0,t-(T+c)),O=Math.sqrt(E*E+D*D);if(O>r.far)continue;let k=this.cStart[b];if(S){if(O<r.near)f+S<=l.cap&&(this._copy(l,f,k,S),this.cMesh[b]=0,this.cGpu[b]=f,this.cGpuN[b]=S,f+=S);else{let e=1-(1-r.minFrac)*i(r.near,r.far,Math.max(0,O-x)),t=Math.min(S,Math.ceil(S*e+.5));t>0&&p+t<=u.cap&&(this._copy(u,p,k,t),this.cMesh[b]=1,this.cGpu[b]=p,this.cGpuN[b]=t,p+=t)}}C&&O<r.flowerFar&&m+C<=d.cap&&(this._copy(d,m,k+S,C),this.cFl[b]=m,this.cFlN[b]=C,m+=C)}let v=[f,p,m];for(let e=0;e<3;e++){let t=this.bufs[e];t.count=v[e],t.geo.instanceCount=v[e],v[e]>0&&(t.aOff.clearUpdateRanges(),t.aCol.clearUpdateRanges(),t.aOff.addUpdateRange(0,v[e]*4),t.aCol.addUpdateRange(0,v[e]*4),t.aOff.needsUpdate=!0,t.aCol.needsUpdate=!0)}this.stats.near=f,this.stats.far=p,this.stats.flowers=m,this.stats.tris=f*l.tris+p*u.tris+m*d.tris}_copy(e,t,n,r){e.off.set(this.mOff.subarray(n*4,(n+r)*4),t*4),e.col.set(this.mCol.subarray(n*4,(n+r)*4),t*4)}_upload(e){let t=this.cStart[e],n=this.cMesh[e];if(n>=0){let r=this.bufs[n],i=this.cGpu[e],a=this.cGpuN[e];this._copy(r,i,t,a),r.aOff.addUpdateRange(i*4,a*4),r.aCol.addUpdateRange(i*4,a*4),r.aOff.needsUpdate=!0,r.aCol.needsUpdate=!0}let r=this.cFlN[e];if(r>0){let n=this.bufs[2],i=this.cFl[e];this._copy(n,i,t+this.cClumps[e],r),n.aOff.addUpdateRange(i*4,r*4),n.aCol.addUpdateRange(i*4,r*4),n.aOff.needsUpdate=!0,n.aCol.needsUpdate=!0}}_forChunks(e,t,n,r){let i=this.terrain,a=this.L,o=Math.max(0,Math.floor(Math.floor(i.ix(e-n)-1)/b)),s=Math.min(a-1,Math.floor(Math.ceil(i.ix(e+n)+1)/b)),c=Math.max(0,Math.floor(Math.floor(i.iz(t-n)-1)/b)),l=Math.min(a-1,Math.floor(Math.ceil(i.iz(t+n)+1)/b));for(let e=c;e<=l;e++)for(let t=o;t<=s;t++)r(e*a+t)}_onTerrain(e,t,n,r){let i=this.terrain,a=i.N,o=this.L;if(e<=0&&t<=0&&n>=a-1&&r>=a-1){this._rebuild();return}if(!this.M)return;(i.updateSeq===void 0||i.updateSeq!==this._seq)&&(this._seq=i.updateSeq,this._heights=i.version!==this._ver,this._ver=i.version);let s=this._heights;e=Math.max(0,e-1),t=Math.max(0,t-1),n=Math.min(a-1,n+1),r=Math.min(a-1,r+1);let c=Math.floor(e/b),l=Math.min(o-1,Math.floor(n/b)),u=Math.floor(t/b),d=Math.min(o-1,Math.floor(r/b));for(let i=u;i<=d;i++)for(let u=c;u<=l;u++){let c=i*o+u,l=this.cStart[c],d=l+this.cClumps[c]+this.cFlowers[c];if(d!==l){for(let i=l;i<d;i++){let o=this.mCell[i],c=o%a,l=o/a|0;c<e||c>n||l<t||l>r||this._refresh(i,s)}this._upload(c)}}}},M=[];export{j as Grass};