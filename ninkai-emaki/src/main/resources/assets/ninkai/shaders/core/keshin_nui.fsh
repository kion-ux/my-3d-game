#version 150

#moj_import <fog.glsl>

// 化身の衣・面・扇。塗り分けの影、絹を透ける中の灯り、金の照り、墨の輪郭、焼け落ちる縁
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec4 Inner;   // 中の力の色と強さ
uniform vec4 Rim;     // 縁の光
uniform vec4 Shade;   // 影の色と、暗い所でも見える底
uniform float Time;

in float vertexDistance;
in vec4 tint;
in vec3 lightMap;
in vec2 uv;
in vec3 at;
in vec3 normal;
in float inner;
flat in int kind;

out vec4 fragColor;

const vec3 KEY = vec3(-0.44, 0.74, 0.51);

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float value(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec2 t = uv;
    bool back = !gl_FrontFacing;
    vec3 N = normalize(normal);
    if (back) N = -N;
    vec3 V = normalize(-at);
    float lining = 0.0;
    if (kind == 0 && back) {
        vec2 q = uv * 1024.0 * vec2(0.5, 0.5);
        t = (vec2(512.5, 768.5) + mod(q, vec2(255.0, 127.0))) / 1024.0;
        lining = 1.0;
    } else if (kind == 2 && back && t.y < 0.4) {
        t.y += 0.4;
    }
    vec4 tex = lining > 0.5 ? textureLod(Sampler0, t, 0.0) : texture(Sampler0, t);
    if (tex.a < 0.5) discard;
    vec3 mat = (lining > 0.5 ? textureLod(Sampler3, t, 0.0) : texture(Sampler3, t)).rgb;

    // 焼け落ち
    float burn = tint.a, edge = 0.0;
    if (burn > 0.003) {
        vec2 c = uv * (kind == 1 ? 26.0 : 34.0);
        float n = value(c * 0.35) * 0.5 + value(c + 9.0) * 0.32 + value(c * 3.1 + 40.0) * 0.18;
        n = clamp((n - 0.17) / 0.66, 0.0, 0.999);
        if (n < burn) discard;
        edge = 1.0 - smoothstep(burn + 0.02, burn + 0.13, n);
    }

    float ndv = clamp(dot(N, V), 0.0, 1.0);
    float d = dot(N, KEY) * 0.5 + 0.5;
    float a = fwidth(d) + 0.012;
    float t1 = smoothstep(0.44 - a, 0.44 + a, d), t2 = smoothstep(0.78 - a, 0.78 + a, d);
    vec3 base = tex.rgb * tint.rgb;
    vec3 tone = mix(Shade.rgb, vec3(0.90), t1);
    tone = mix(tone, vec3(1.16, 1.12, 1.04), t2);
    vec3 lm = max(lightMap, vec3(Shade.a));
    vec3 c = base * tone * lm;

    // 金と漆の照り
    vec3 R = reflect(-V, N);
    float env = 0.52 + 0.55 * smoothstep(-0.35, 0.85, R.y) + 0.25 * smoothstep(0.02, 0.10, sin(R.y * 9.0 + R.x * 4.0) * 0.12);
    c = mix(c, base * env * 1.25 * lm, mat.r * 0.75);
    float sp = max(dot(N, normalize(KEY + V)), 0.0);
    float gl = smoothstep(0.955, 0.975, sp) * (0.25 + 0.75 * mat.r);
    c += gl * mix(vec3(1.0, 0.96, 0.90), vec3(1.0, 0.86, 0.52), mat.r) * (kind == 0 ? 0.35 * mat.r : 0.55) * lm;

    // 中の力が絹を透ける。正面を向いた薄い所ほど明るい
    float flick = 0.82 + 0.18 * value(vec2(Time * 0.11 + uv.x * 9.0, uv.y * 7.0 - Time * 0.16));
    float thin = mat.b * inner * Inner.a * flick;
    c += Inner.rgb * (base * 0.95 + 0.10) * thin * (0.25 + 0.75 * ndv * ndv) * (lining > 0.5 ? 1.5 : 1.0);
    c = mix(c, base * (1.05 + 0.30 * flick) + Inner.rgb * 0.10, clamp(mat.g * (0.35 + 0.65 * inner), 0.0, 1.0));

    // 輪郭の墨と、その内の縁光
    float w = kind == 0 ? 0.25 : 0.20;
    float ink = 1.0 - smoothstep(w * 0.55, w, ndv);
    float rim = smoothstep(w, w + 0.05, ndv) * (1.0 - smoothstep(w + 0.12, w + 0.24, ndv)) * smoothstep(-0.25, 0.45, N.y + 0.35 * dot(N, vec3(KEY.x, 0.0, -KEY.z)));
    c += Rim.rgb * Rim.a * rim * (0.35 + 0.65 * lm);
    c = mix(c, base * Shade.rgb * 0.28 + vec3(0.02, 0.008, 0.012), ink * (lining > 0.5 ? 0.35 : 0.80));

    vec3 fire = mix(Inner.rgb, vec3(1.0, 0.95, 0.80), smoothstep(0.55, 1.0, edge));
    c = mix(c, fire * 1.15, edge);
    float fog = linear_fog_fade(vertexDistance, FogStart, FogEnd);
    c = mix(FogColor.rgb, c, max(fog, 0.35));
    fragColor = vec4(c, 1.0) * ColorModulator;
}
