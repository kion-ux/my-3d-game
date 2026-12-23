// 最終合成と画面演出
in vec2 vUv;
out vec4 fragColor;
uniform sampler2D uScene, uFx, uBloom, uDistort, uLight, uDepth, uNoise;
uniform float uHasBloom, uHasDistort, uHasLight;
uniform vec2 uScreen, uFocus;
uniform mat4 uInvViewProj;
uniform float uTime, uBlur, uChroma, uImpact, uImpactSeed, uInk, uDesat;
uniform int uImpactMode;
uniform vec4 uFlash, uLines, uVignette;

float sat(float v) { return clamp(v, 0.0, 1.0); }
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

// HDR → 表示。1まではそのまま、超えた分は白熱へ寄せて潰れないようにする
vec3 tone(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    if (m <= 0.75) return c;
    c = mix(c, vec3(m), sat((m - 1.0) * 0.16) * 0.85);
    float t = 0.75 + 0.27 * (1.0 - exp(-(m - 0.75) / 0.55));
    return c * (t / m);
}

vec3 base(vec2 uv) {
    vec2 d = uHasDistort > 0.0 ? texture(uDistort, uv).rg : vec2(0.0);
    vec2 q = clamp(uv + d, vec2(0.001), vec2(0.999));
    vec3 s = texture(uScene, q).rgb;
    if (uHasLight > 0.0) { vec3 l = texture(uLight, q).rgb; s = s + l * (1.0 - s * 0.55); }
    return s;
}

vec3 full(vec2 uv) {
    vec4 f = texture(uFx, uv);
    vec3 c = base(uv) * (1.0 - sat(f.a)) + tone(f.rgb);
    if (uHasBloom > 0.0) { vec3 b = texture(uBloom, uv).rgb * uHasBloom * 0.34; c = c + tone(b) * (1.0 - c * 0.6); }
    return c;
}

vec3 world(vec2 uv) {
    vec4 p = uInvViewProj * vec4(vec3(uv, texture(uDepth, uv).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// 深度と明度の段差から輪郭線を拾う
float edges(vec2 uv, float px) {
    vec2 e = px / uScreen;
    float c = length(world(uv)), l = length(world(uv - vec2(e.x, 0.))), r = length(world(uv + vec2(e.x, 0.)));
    float u = length(world(uv + vec2(0., e.y))), d = length(world(uv - vec2(0., e.y)));
    float dd = abs(l + r - 2.0 * c) + abs(u + d - 2.0 * c);
    float ed = smoothstep(0.02, 0.09, dd / max(c, 0.6));
    float a = luma(texture(uScene, uv - vec2(e.x, 0.)).rgb) - luma(texture(uScene, uv + vec2(e.x, 0.)).rgb);
    float b = luma(texture(uScene, uv - vec2(0., e.y)).rgb) - luma(texture(uScene, uv + vec2(0., e.y)).rgb);
    return max(ed, smoothstep(0.10, 0.30, sqrt(a * a + b * b)) * 0.75);
}

// 焦点へ向かう集中線。24コマで切り替わる手描き風
float focusLines(vec2 uv, float inner, float density) {
    vec2 p = (uv - uFocus) * vec2(uScreen.x / uScreen.y, 1.0);
    float r = length(p), a = atan(p.y, p.x) / 6.2831853;
    float k = floor(uTime * 24.0);
    float n = texture(uNoise, vec2(a * density, k * 0.137 + 0.5)).a;
    float n2 = texture(uNoise, vec2(a * density * 2.7 + 0.31, k * 0.071)).a;
    float th = 0.62 + 0.25 * n2;
    return smoothstep(th, th + 0.06, n) * smoothstep(inner * (0.7 + n2 * 0.8), inner * 2.4 + 0.25, r);
}

vec3 impactFrame(vec2 uv) {
    vec3 s = base(uv);
    vec4 f = texture(uFx, uv);
    float fxl = sat(f.a * 0.6 + luma(f.rgb) * 0.7);
    float grain = texture(uNoise, uv * uScreen / 256.0 + uImpactSeed).r - 0.5;
    float ink = max(step(luma(s) + grain * 0.18, 0.30), edges(uv, 1.6));
    ink = max(ink, focusLines(uv, 0.32, 5.0));
    float hot = smoothstep(0.30, 0.42, fxl + grain * 0.15);       // 術の芯
    float rim = smoothstep(0.08, 0.16, fxl + grain * 0.1) - hot;  // 術の縁
    vec3 paper = vec3(0.965, 0.945, 0.90), black = vec3(0.055, 0.048, 0.045), red = vec3(0.86, 0.20, 0.12);
    if (uImpactMode == 0) return mix(mix(paper, black, ink), black, rim) * (1.0 - hot) + (hot * paper);
    if (uImpactMode == 1) return mix(mix(black, paper, ink), paper, hot);
    return mix(mix(red, black, ink), paper, hot);
}

// 心眼：世界を墨の濃淡へ
vec3 inkWorld(vec2 uv, vec3 col) {
    vec3 p = world(uv);
    float dist = length(p);
    float fiber = texture(uNoise, uv * uScreen / 512.0).b * 0.6 + texture(uNoise, uv * uScreen / 190.0).r * 0.4;
    vec2 wob = (texture(uNoise, uv * 2.3).rg - 0.5) * 0.004;
    float l = luma(texture(uScene, clamp(uv + wob, 0.001, 0.999)).rgb);
    float wash = smoothstep(0.0, 0.75, l + (fiber - 0.5) * 0.22);
    float tones = floor(wash * 5.0 + 0.5) / 5.0;
    wash = mix(wash, tones, 0.7);
    float line = edges(uv + wob, 1.4) * smoothstep(0.25, 0.55, texture(uNoise, uv * 5.0).r + 0.25);
    float mist = 1.0 - exp(-dist * 0.018);
    vec3 paper = vec3(0.937, 0.902, 0.824) * (0.94 + 0.10 * fiber), ink = vec3(0.078, 0.067, 0.059);
    vec3 c = mix(ink, paper, mix(wash, 1.0, mist * 0.85));
    c = mix(c, ink, line * (1.0 - mist) * 0.92);
    return c;
}

void main() {
    vec2 uv = vUv;
    vec3 c;
    if (uImpact > 0.0) { fragColor = vec4(impactFrame(uv), 1.0); return; }
    if (uBlur > 0.0 || uChroma > 0.0) {
        vec2 dir = uv - uFocus;
        float j = texture(uNoise, uv * uScreen / 256.0).a;
        vec3 sum = vec3(0.0);
        const int N = 9;
        for (int i = 0; i < N; i++) {
            float k = (float(i) + j) / float(N);
            vec2 q = uv - dir * uBlur * k;
            float ca = uChroma * 0.014 * (0.35 + length(dir));
            vec2 o = normalize(dir + 1e-5) * ca;
            if (uChroma > 0.001) sum += vec3(full(q + o).r, full(q).g, full(q - o).b); else sum += full(q);
        }
        c = sum / float(N);
    } else c = full(uv);

    if (uInk > 0.0) {
        // 中心から墨が染みるように切り替わる
        vec2 p = (uv - 0.5) * vec2(uScreen.x / uScreen.y, 1.0);
        float n = texture(uNoise, uv * 1.7).r * 0.35 + texture(uNoise, uv * 6.0).g * 0.10;
        float m = smoothstep(0.0, 0.10, uInk * 1.55 - length(p) - n);
        vec4 f = texture(uFx, uv);
        vec3 w = inkWorld(uv, c) * (1.0 - sat(f.a)) + tone(f.rgb);
        c = mix(c, w, m);
    }
    c = mix(c, vec3(luma(c)), uDesat);
    if (uLines.a > 0.0) c = mix(c, uLines.rgb, focusLines(uv, 0.36, 4.0) * uLines.a);
    if (uVignette.a > 0.0) {
        vec2 p = (uv - 0.5) * 2.0;
        c = mix(c, uVignette.rgb, smoothstep(0.45, 1.55, length(p)) * uVignette.a);
    }
    c = mix(c, uFlash.rgb, sat(uFlash.a));
    fragColor = vec4(c, 1.0);
}
