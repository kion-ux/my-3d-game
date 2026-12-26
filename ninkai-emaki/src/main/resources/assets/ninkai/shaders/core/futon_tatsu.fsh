#version 330 core
// 雲の柱の塗り。4段の色で塗り分け、縁は千切れ、内側の稲妻で薄い所が透けて光る
#moj_import <ninkai:fx_common.glsl>
#moj_import <ninkai:futon_tatsu.glsl>
in vec3 vPos;
in vec3 vAt;
in vec3 vNrm;
in vec2 vUv;
in float vH;
in float vC;
in float vLump;

uniform sampler2DArray Tiles;
uniform vec4 Names;     // 雑音, 煙, 筆, 風 の層
uniform vec4 Layer;
uniform vec4 Tear;      // 千切れ(柱), 千切れ(天井の縁), 現れ 0..1, 層の暗さ
uniform vec3 Kage0;     // 雲の4段（暗→明）
uniform vec3 Kage1;
uniform vec3 Kage2;
uniform vec3 Kage3;
uniform vec3 Tsuchi;    // 巻き上げた土の色
uniform vec3 Fuchi;     // 逆光の縁
uniform vec3 SunDir;
uniform vec4 Rai[3];    // 内側の稲妻: 根元からの位置, 強さ
uniform vec3 RaiCol;
uniform float Suna;
uniform float Eye;      // 目の中から見ている 0..1
uniform vec4 Haze;      // 遠くで溶ける色, 強さ(1ブロックあたり)
layout(location = 0) out vec4 o;

float tile(vec2 p, float l) { return texture(Tiles, vec3(p, l)).b; }
float tone(vec2 p, float l) { return texture(Tiles, vec3(p, l)).r; }

void main() {
    // 幕に沿った座標。上るほど、模様が斜めに巻く
    vec2 p = vec2(vUv.x * 3.0 + vUv.y * 0.020, vUv.y * 0.034 + vUv.x * 1.0);
    float seed = Layer.w * 0.173;
    float big = tile(p * vec2(1.0, 1.0) + seed, Names.y), mid = tone(p * vec2(2.0, 2.3) + seed * 1.7, Names.y), mass = tile(p * vec2(1.0, 0.8) + seed * 2.0, Names.x);
    float streak = tile(vec2(vUv.x * 2.0 + vUv.y * 0.012, vUv.y * 0.075 + vUv.x * 1.0 + seed), Names.w), fine = tile(vec2(vUv.x * 4.0, vUv.y * 0.11 + vUv.x * 2.0 + seed), Names.z);
    float d = big * 0.34 + mass * 0.34 + streak * 0.32;

    // 千切れ: 根元と、天井の縁と、崩れ始めた下の方
    float cut = mix(Tear.x, Tear.y, smoothstep(0.15, 1.0, vC));
    cut += 0.30 * smoothstep(0.10, 0.0, vH) * step(0.5, Layer.x) * step(Suna, 0.0);
    cut += smoothstep(0.55, 1.0, vC) * 0.75;
    cut = max(cut, (Kumo.z - vH) * 2.6 + 0.2 * step(0.001, Kumo.z));
    cut = max(cut, 1.02 - Tear.z * 1.7 + vC * 0.5 * (1.0 - Tear.z));
    float v = d * 0.82 + fine * 0.18;
    if (v < cut) discard;

    vec3 n = normalize(gl_FrontFacing ? vNrm : -vNrm), eye = normalize(-vPos);
    if (dot(n, eye) < 0.0) n = -n;
    float nl = dot(n, SunDir), nv = clamp(dot(n, eye), 0.0, 1.0);
    float x = 0.40 + 0.26 * nl + 0.34 * (mid - 0.55) + 0.36 * (d - 0.5) + 0.14 * vLump + 0.10 * (streak - 0.5) - Tear.w;
    x -= 0.16 * vC;
    float a = smoothstep(0.24, 0.27, x), b = smoothstep(0.43, 0.46, x), c = smoothstep(0.63, 0.66, x);
    // 目の中は、上の青空から光が落ちてくる。底は暗い
    x += Eye * (0.62 * smoothstep(0.18, 0.95, vH) - 0.20);
    a = mix(a, smoothstep(0.24, 0.27, x), Eye);
    b = mix(b, smoothstep(0.43, 0.46, x), Eye);
    c = mix(c, smoothstep(0.63, 0.66, x), Eye);
    vec3 col = mix(mix(mix(Kage0, Kage1, a), Kage2, b), Kage3, c);
    // 下は、巻き上げた土の色
    float soil = smoothstep(0.62, 0.0, vH + (mass - 0.5) * 0.40) * (1.0 - vC);
    vec3 earth = Tsuchi * (0.34 + 0.30 * a + 0.34 * b + 0.32 * c);
    if (Suna > 0.0) soil = 1.0;
    col = mix(col, earth, soil * mix(0.86, 0.55, Eye));
    col = mix(col, vec3(0.80, 0.93, 1.0), Eye * 0.55 * smoothstep(0.45, 1.0, vH));
    // 逆光の縁。筆で引いたように、模様で途切れる
    float rim = smoothstep(0.42, 0.10, nv) * smoothstep(0.35, 0.60, d + 0.25 * nl) * (1.0 - vC * 0.7);
    col = mix(col, Fuchi, rim * 0.62);
    // 千切れた縁は明るく薄い
    col = mix(col, mix(Kage3, Fuchi, 0.4), smoothstep(0.045, 0.0, v - cut) * 0.55 * (1.0 - vC * 0.6));
    // 内側からの稲妻。薄い所ほど透ける
    float glow = 0.0;
    for (int i = 0; i < 3; i++) {
        vec3 q = vAt - Rai[i].xyz;
        glow += Rai[i].w * exp(-dot(q, q) / 150.0);
    }
    float thin = smoothstep(0.85, 0.35, d);
    glow = min(glow, 1.3);
    // 光っても、雲の濃い筋は影のまま残る
    col += RaiCol * glow * (0.05 + 0.80 * thin) * (0.55 + 0.45 * c);
    col = min(col, vec3(1.0, 0.985, 0.93));
    float far = length(vPos);
    col = mix(col, Haze.rgb, (1.0 - exp(-far * Haze.a)));
    o = vec4(col, 1.0);
}
