#version 150

// 文字を描く。par.x = 筆の進み 0..1000、par.y = 掠れ 0..1000、aux = 字の中の位置 0..1
// Smooth=1 は輪郭フォント（256x256・赤だけの頁）。縮小時に欠けないよう、画素の広さぶんを平均して読む。

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 ColorModulator;
uniform vec4 NoiseRect;
uniform float Smooth;

in vec4 tint;
in vec2 uv;
flat in ivec2 par;
in vec2 aux;

out vec4 fragColor;

float glyph(vec2 p) {
    vec2 dx = dFdx(p), dy = dFdy(p);
    float k = max(length(dx), length(dy)) * 256.0;
    if (k < 1.15) return texture(Sampler0, p).r;
    float s = 0.0;
    for (int i = 0; i < 3; i++) {
        for (int j = 0; j < 3; j++) {
            s += textureLod(Sampler0, p + dx * (float(i) - 1.0) * 0.333 + dy * (float(j) - 1.0) * 0.333, 0.0).r;
        }
    }
    return s / 9.0;
}

void main() {
    vec3 c = tint.rgb;
    float a = tint.a;
    if (Smooth > 0.5) {
        a *= glyph(uv);
    } else {
        vec4 t = texture(Sampler0, uv);
        c *= t.rgb;
        a *= t.a;
    }
    float r = float(par.x) * 0.001;
    float dry = float(par.y) * 0.001;
    if (r < 1.0) {
        float n = textureLod(Sampler1, NoiseRect.xy + fract(aux * vec2(0.35, 0.8) + gl_FragCoord.x * 0.0004) * NoiseRect.zw, 0.0).g;
        float e = aux.x * 0.60 + aux.y * 0.24 + n * 0.30;
        a *= smoothstep(-0.05, 0.05, r * 1.24 - 0.05 - e);
    }
    if (dry > 0.0) {
        float n = textureLod(Sampler1, NoiseRect.xy + fract(gl_FragCoord.xy / vec2(420.0, 130.0)) * NoiseRect.zw, 0.0).g;
        float m = textureLod(Sampler1, NoiseRect.xy + fract(gl_FragCoord.xy / 260.0) * NoiseRect.zw, 0.0).r;
        a *= smoothstep(dry - 0.07, dry + 0.05, n * 0.62 + m * 0.38 + 0.08);
    }
    a *= ColorModulator.a;
    if (a < 0.004) discard;
    fragColor = vec4(c * ColorModulator.rgb * a, a);
}
