#version 330 core
#moj_import <ninkai:fx_common.glsl>
in vec3 vPos;
in vec3 vNrm;
in vec4 vUv;
in vec3 vLoc;
uniform sampler2D Atlas;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec3 Ha;       // 葉の色
uniform float Iro;
uniform float Kie;     // 崩れて消える 0..1
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 o;

void main() {
    vec4 t = texture(Atlas, vUv.xy);
    if (t.a < 0.3) discard;
    vec3 cell = floor(vLoc + 0.5);
    if (Kie > 0.0 && hash12(cell.xz + cell.y * 7.3) * 0.75 + 0.25 * hash12(floor(vLoc.xy * 8.0) + floor(vLoc.z * 8.0) * 3.1) < Kie * 1.02) discard;
    vec3 c = t.rgb;
    if (vUv.z > 0.5 && vUv.z < 1.5) c *= Ha;
    vec3 n = abs(vNrm);
    // バニラの面の明るさに合わせる
    float sh = vNrm.y > 0.0 ? mix(0.0, 1.0, n.y * n.y) : 0.5 * n.y * n.y;
    sh += 0.8 * n.z * n.z + 0.6 * n.x * n.x;
    c *= sh * vUv.w;
    if (vUv.z > 1.5) c = mix(c, vec3(1.0, 0.97, 0.90), 0.22);
    c *= texture(LightMap, (LightOne + 0.5) / 16.0).rgb;
    float g = dot(c, vec3(0.30, 0.56, 0.14));
    c = mix(vec3(g), c, Iro);
    float fog = clamp((length(vPos) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o = vec4(mix(c, FogColor.rgb, fog), 1.0);
}
