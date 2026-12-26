#version 330 core
// 樹皮: 絵の高さから起こした凹凸に、日の光・天の光・苔・雪を置く。
#moj_import <ninkai:mokuton_mori.glsl>
in vec3 rel;
in vec3 nrm;
in vec3 loc;
in vec2 uv;
flat in vec4 kind;
in float ao;
uniform vec3 Bark0, Bark1, Bark2;
layout(location = 0) out vec4 o;

void main() {
    vec3 px = floor(loc * 16.0) / 16.0;
    if (kind.y > 0.001) {
        // 梢から順に、土くれになって落ちる
        float gone = kind.y * 1.95 - 0.95 * (1.0 - clamp(loc.y / 26.0, 0.0, 1.0)) - 0.35 * (1.0 - n3(loc * 1.7)) - 0.20 * h13(px * 16.0);
        if (gone > 0.42) discard;
    }
#ifdef SHADE
    o = vec4(1.0);
#else
    vec4 b = texture(Skin, uv);
    vec3 n = normalize(nrm);
    // 絵の濃淡を高さとみなして面を起こす
    vec3 dx = dFdx(rel), dy = dFdy(rel);
    vec2 ux = dFdx(uv), uy = dFdy(uv);
    float det = ux.x * uy.y - uy.x * ux.y;
    if (abs(det) > 1e-9) {
        vec3 T = normalize((dx * uy.y - dy * ux.y) * sign(det)), Q = normalize((dy * ux.x - dx * uy.x) * sign(det));
        float e = 1.0 / 128.0;
        float gu = texture(Skin, uv + vec2(e, 0)).r - texture(Skin, uv - vec2(e, 0)).r;
        float gv = texture(Skin, uv + vec2(0, e)).r - texture(Skin, uv - vec2(0, e)).r;
        float near = 1.0 - smoothstep(18.0, 46.0, length(rel));
        n = normalize(n - (T * gu + Q * gv) * 1.5 * near);
    }
    vec3 g = normalize(nrm);
    vec3 v = normalize(rel);
    float value = b.r;
    vec3 c = value < 0.5 ? mix(Bark0, Bark1, value * 2.0) : mix(Bark1, Bark2, value * 2.0 - 1.0);
    // 若い木は緑がかって滑らか
    float young = 1.0 - smoothstep(0.35, 0.95, kind.w);
    c = mix(c, vec3(0.42, 0.40, 0.20) * (0.55 + 0.7 * value), young * 0.45);
    // 苔: 上を向いた面と、根元と、谷に
    float mn = n3(px * 0.9) * 0.55 + n3(px * 3.1) * 0.45;
    float moss = smoothstep(0.46, 0.60, mn + g.y * 0.42 + (0.5 - value) * 0.25 + 0.30 * exp(-max(loc.y, 0.0) * 0.22) - 0.30) * Cover.x;
    vec3 mc = mix(vec3(0.10, 0.22, 0.07), vec3(0.44, 0.62, 0.20), h13(px * 16.0) * 0.45 + 0.55 * mn);
    c = mix(c, mc, moss * 0.92);
    // 雪: 上の面に積もり、風上に吹き付ける
    float sn = smoothstep(0.52, 0.60, g.y * 0.75 + 0.22 * dot(g.xz, -Wind.xy) + 0.40 * n3(px * 2.3) + 0.16 * value) * Cover.y;
    float occ = ao * (0.72 + 0.28 * smoothstep(0.0, 0.35, value));
    float lit = sunlit(rel, g);
    float d = max(dot(n, SunDir), 0.0) * lit;
    // 段のある塗り。絵の明暗を濁らせない
    d = mix(d, smoothstep(0.06, 0.24, d) * 0.45 + smoothstep(0.40, 0.62, d) * 0.55, 0.62);
    vec3 amb = mix(LandCol, SkyCol, n.y * 0.5 + 0.5) * occ;
    vec3 l = amb + SunCol * d;
    c = mix(c, vec3(0.93, 0.95, 1.0), sn);
    vec3 col = c * l;
    // 縁の光
    float rim = pow(1.0 - max(dot(-v, g), 0.0), 3.0) * (0.35 + 0.65 * max(dot(v, SunDir), 0.0));
    col += SunCol * rim * 0.34 * (0.35 + 0.65 * lit) * (0.6 + 0.4 * value);
    // 崩れ際は土色に
    if (kind.y > 0.001) col = mix(col, vec3(0.24, 0.16, 0.10) * l, smoothstep(0.1, 0.6, kind.y));
    o = vec4(mist(col, rel), 1.0);
#endif
}
