#version 330 core
// 芒の葉と穂。逆光で穂の毛が銀に透ける
in vec3 vPos;
in vec3 vNrm;
in vec2 vUv;
in vec2 vLight;
in vec3 vTint;
in float vH;
in float vKind;
in float vSeed;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform float NoiseLayer;
uniform vec4 Kiri;
uniform vec3 SunDir;
uniform float Iro;    // 色の残り 1=ふつう 0=抜けきった
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 o;

void main() {
    if (Kiri.y >= 0.0) {
#ifdef UE
        if (vH < Kiri.x) discard;
#else
        if (vH > Kiri.x) discard;
#endif
    }
    vec3 v = normalize(-vPos), n = normalize(gl_FrontFacing ? vNrm : -vNrm);
    float back = pow(max(dot(-v, SunDir), 0.0), 3.0), lit = abs(dot(n, SunDir));
    vec3 c;
    if (vKind > 0.5) {
        // 穂: 軸から斜めに出る長い毛。先ほど割れて透ける
        float x = vUv.x * 2.0 - 1.0, y = vUv.y;
        float hair = texture(Tiles, vec3(vec2(x * 0.55 + vSeed * 3.0, y * 0.9 - abs(x) * 0.42 + vSeed), NoiseLayer)).b;
        float wide = sin(3.1416 * pow(clamp(y, 0.0, 1.0), 0.62)) * 0.95;
        if (abs(x) > wide * (0.35 + 0.95 * hair) || hair < 0.26 * abs(x)) discard;
        vec3 dark = vec3(0.42, 0.37, 0.33), mid = vec3(0.74, 0.70, 0.62), high = vec3(1.0, 0.985, 0.93);
        float k = 0.30 + 0.38 * hair + 0.36 * back + 0.16 * lit + 0.18 * abs(x);
        c = k < 0.55 ? mix(dark, mid, k / 0.55) : mix(mid, high, clamp((k - 0.55) / 0.42, 0.0, 1.0));
    } else {
        float rib = 1.0 - 0.35 * smoothstep(0.35, 0.0, abs(vUv.x * 2.0 - 1.0));
        float k = clamp(vH / 1.35, 0.0, 1.0);
        vec3 low = vTint * vec3(0.24, 0.30, 0.34), mid = vTint * vec3(0.72, 0.80, 0.66), tip = mix(vTint, vec3(0.90, 0.86, 0.66), 0.62);
        c = k < 0.5 ? mix(low, mid, k * 2.0) : mix(mid, tip, k * 2.0 - 1.0);
        c *= (0.80 + 0.26 * lit) * rib * (0.90 + 0.22 * vSeed);
        c += vec3(0.95, 0.96, 0.74) * back * 0.34 * k;
    }
    // 斬り口は、白く濡れて光る
    if (Kiri.y >= 0.0) c = mix(c, vec3(1.0), smoothstep(0.035, 0.0, abs(vH - Kiri.x)) * exp(-max(Kiri.z, 0.0) * 0.05));
    vec3 world = texture(LightMap, (vLight + 0.5) / 16.0).rgb;
    c *= world * 1.06;
    float g = dot(c, vec3(0.30, 0.56, 0.14));
    c = mix(mix(vec3(g), vec3(g) * vec3(0.96, 1.0, 1.03), 0.6), c, Iro);
    float fog = clamp((length(vPos) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o = vec4(mix(c, FogColor.rgb, fog), 1.0);
}
