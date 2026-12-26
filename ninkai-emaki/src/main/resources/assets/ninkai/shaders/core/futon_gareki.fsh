#version 330 core
// 巻かれる瓦礫。光の側・影の側をはっきり分ける
in vec3 vPos;
in vec3 vNrm;
in vec2 vUv;
in float vShade;
uniform sampler2D Atlas;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec3 SunDir;
uniform vec3 SunCol;
uniform vec3 SkyCol;
uniform vec4 Haze;
layout(location = 0) out vec4 o;

void main() {
    vec4 c = textureLod(Atlas, vUv, 0.0);
    if (c.a < 0.3) discard;
    vec3 n = normalize(vNrm);
    float nl = dot(n, SunDir);
    vec3 l = SkyCol * (0.80 + 0.22 * n.y) + SunCol * (smoothstep(-0.02, 0.10, nl) * 0.75 + 0.25 * max(nl, 0.0));
    vec3 col = c.rgb * l * texture(LightMap, (LightOne + 0.5) / 16.0).rgb;
    col = mix(col, Haze.rgb, 1.0 - exp(-length(vPos) * Haze.a));
    o = vec4(col, 1.0);
}
