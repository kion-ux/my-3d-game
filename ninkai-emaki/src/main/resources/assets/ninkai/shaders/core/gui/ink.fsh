#version 150

// 墨の絵を描く。出力は乗算済みアルファ（ONE, ONE_MINUS_SRC_ALPHA で重ねる）。
// par.x = 進み具合 0..1000、par.y = 種類（0:色つきの絵 1:墨の型 2:色つき・丸く抜く） + 8*縁の荒れ(0..100)
// aux   = 型なら (見せ始めの位置, 未使用)、丸抜きなら 絵の中の位置 0..1

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 ColorModulator;
uniform vec4 NoiseRect;

in vec4 tint;
in vec2 uv;
flat in ivec2 par;
in vec2 aux;

out vec4 fragColor;

void main() {
    vec4 t = texture(Sampler0, uv);
    int kind = par.y & 7;
    float a = t.a * tint.a;
    vec3 c;
    float glow = 0.0;
    if (kind == 1) {
        c = t.r < 0.5 ? tint.rgb * t.r * 2.0 : mix(tint.rgb, vec3(1.0), t.r * 2.0 - 1.0);
        glow = t.b;
        float jag = float(par.y >> 3) * 0.01;
        float r = float(par.x) * 0.001;
        if (r < 1.0 || aux.x > 0.0) {
            vec2 q = fract(gl_FragCoord.xy / vec2(300.0, 96.0));
            float n = textureLod(Sampler1, NoiseRect.xy + q * NoiseRect.zw, 0.0).g;
            float e = t.g + (n - 0.5) * jag;
            float span = 1.0 + jag + 0.05;
            float p = r * span - jag * 0.5 - 0.025;
            a *= smoothstep(-0.02, 0.02, p - e);
            if (r < 1.0) c *= 1.0 + 0.55 * (1.0 - smoothstep(0.0, 0.07, p - e));   // 濡れた穂先
            if (aux.x > 0.0) a *= smoothstep(-0.02, 0.02, e - (aux.x * span - jag * 0.5 - 0.025));
        }
    } else {
        c = t.rgb * tint.rgb;
        if (kind == 2) {
            float d = length(aux - 0.5);
            float w = fwidth(d);
            a *= 1.0 - smoothstep(0.5 - w * 1.5, 0.5, d);
        }
    }
    a *= ColorModulator.a;
    c *= ColorModulator.rgb;
    if (a < 0.003) discard;
    fragColor = vec4(min(c, vec3(1.0)) * a, a * (1.0 - glow));
}
