#version 330 core
in vec2 vQ;
in vec3 vPos;
in vec2 vMid;
in float vSeed;
in float vGap;
in vec2 vLight;
in vec3 vNrm;
in float vSize;
uniform sampler2D Scene;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform float NoiseLayer;
uniform vec2 ScreenSize;
uniform float Nobi;
uniform float Iro;
uniform vec3 SunDir;
layout(location = 0) out vec4 o;

void main() {
    vec2 q = vQ;
#ifdef HA
    // 紅葉: 七つに裂けた葉。斬られると、横一文字の隙間で上下に分かれる
    q *= 1.25;
    float cut = -0.05, g = vGap * 0.30;
    if (vGap > 0.0) {
        if (abs(q.y - cut) < g) discard;
        q.y -= q.y > cut ? g : -g;
        q.x += (q.y > cut ? 0.20 : -0.10) * vGap;
    }
    vec2 c = q - vec2(0.0, -0.30);
    float a = atan(c.x, c.y), r = length(c), w = a / 0.62;
    float k = clamp(floor(w + 0.5), -3.0, 3.0), f = abs(w - k);
    float len = (1.18 - 0.13 * abs(k)) * (abs(k) > 2.5 ? 0.62 : 1.0);
    float edge = mix(len, 0.46 * (abs(k) > 2.5 ? 0.75 : 1.0), pow(clamp(f * 2.0, 0.0, 1.0), 1.25));
    if (abs(w) > 3.45) edge = 0.13;
    edge += 0.06 * (abs(fract(r * 5.0 + f) - 0.5) * 2.0 - 0.5) * smoothstep(0.3, 0.6, r);
    bool stem = abs(c.x + 0.10 * c.y * c.y) < 0.035 && c.y < 0.05 && c.y > -0.52;
    if (r > edge && !stem) discard;
    float vein = smoothstep(0.075, 0.0, f * r) * smoothstep(edge, edge * 0.5, r);
    float n = texture(Tiles, vec3(q * 0.35 + vSeed * 7.0, NoiseLayer)).b;
    vec3 dark = vec3(0.30, 0.03, 0.05), mid = vec3(0.74, 0.10, 0.07), high = vec3(0.96, 0.36, 0.14);
    float h = clamp(0.35 + 0.45 * n + 0.35 * r / 1.2 + 0.25 * fract(vSeed * 5.0) - 0.2, 0.0, 1.0);
    vec3 col = h < 0.5 ? mix(dark, mid, h * 2.0) : mix(mid, high, h * 2.0 - 1.0);
    col = mix(col, high * 1.05, vein * 0.55);
    vec3 v = normalize(-vPos), nn = normalize(gl_FrontFacing ? vNrm : -vNrm);
    float thru = pow(max(dot(-v, SunDir), 0.0), 2.0);
    col *= 0.74 + 0.30 * abs(dot(nn, SunDir)) + 0.75 * thru;
    if (vGap > 0.0 && abs(q.y - cut) < 0.05) col = mix(col, vec3(1.0, 0.93, 0.85), 0.8);
    col *= texture(LightMap, (vLight + 0.5) / 16.0).rgb * 1.05;
    // 色が抜けても、紅葉の朱だけは残る
    float gr = dot(col, vec3(0.30, 0.56, 0.14));
    o = vec4(mix(vec3(gr), col, 0.55 + 0.45 * Iro), 1.0);
#else
    float g = vGap * 0.34, cutLine = 0.0;
    if (g > 0.0) {
        if (abs(q.y) < g) discard;
        q.y -= q.y > 0.0 ? g : -g;
        cutLine = smoothstep(0.10, 0.02, abs(q.y));
    }
    float r = length(q);
    if (r > 1.0) discard;
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float z = sqrt(1.0 - r * r);
    // 逆さまの景色。縁ほど遠くを映す
    vec2 asp = vec2(ScreenSize.y / ScreenSize.x, 1.0);
    vec2 to = -q * (0.16 + 0.30 * r * r) * asp;
    vec2 at = clamp(vMid + to, vec2(0.004), vec2(0.996));
    vec3 c = texture(Scene, at).rgb;
    vec3 sky = texture(Scene, vec2(clamp(vMid.x, 0.02, 0.98), 0.96)).rgb;
    // 上の縁は暗く、下は光を集めて明るい（水の玉）
    c *= 0.62 + 0.38 * smoothstep(1.0, 0.35, r);
    c = mix(c, vec3(0.10, 0.15, 0.20), smoothstep(0.72, 1.0, r) * smoothstep(-0.4, 0.7, q.y) * 0.62);
    c += (0.35 + 0.65 * sky) * smoothstep(0.45, 0.95, r) * smoothstep(0.1, -0.8, q.y) * 0.62;
    vec2 hl = q - vec2(-0.34, 0.42);
    c += vec3(1.0) * smoothstep(0.20, 0.13, length(hl * vec2(1.0, 1.7)));
    c += vec3(0.75) * smoothstep(0.075, 0.04, length(q - vec2(-0.08, 0.64)));
    c = mix(c, vec3(1.0), cutLine * 0.85);
    // 落ちている間は、ただの白い筋
    vec3 suji = 0.45 + 0.55 * sky;
    c = mix(c, suji, Nobi * 0.85);
    // 小さい粒は、明るい点に近づける
    float px = vSize / max(length(vPos), 0.01) * ScreenSize.y;
    c = mix(0.30 * c + 0.72 * sky + 0.10, c, smoothstep(1.5, 5.0, px));
    o = vec4(c, 1.0);
#endif
}
