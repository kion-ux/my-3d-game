#version 330 core
// 木漏れ日。世界の奥行きから場所を起こし、木の影を地面と生き物に掛け、葉の隙間から射す光の筋を足す。
// 出力: rgb=足す光, a=元の画面に掛ける量（影は色つきなので、足す側で補う）
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform mat4 InvViewProj, LightProj;
uniform sampler2D Depth, Shade;
uniform vec4 Center;
uniform float Tall, Steps;
uniform vec3 SunCol, ShadeCol, SunDir;
uniform vec4 Power;   // 影の濃さ, 筋の濃さ, 時刻
layout(location = 0) out vec4 o;

float lit(vec3 p) {
    vec3 s = (LightProj * vec4(p, 1.0)).xyz * 0.5 + 0.5;
    if (any(lessThan(s, vec3(0.0))) || any(greaterThan(s, vec3(1.0)))) return 1.0;
    return step(s.z - 0.0010, texture(Shade, s.xy).r);
}

float lit4(vec3 p) {
    vec3 s = (LightProj * vec4(p, 1.0)).xyz * 0.5 + 0.5;
    if (any(lessThan(s, vec3(0.0))) || any(greaterThan(s, vec3(1.0)))) return 1.0;
    vec2 e = 1.2 / vec2(textureSize(Shade, 0));
    float z = s.z - 0.0010, l = 0.0;
    for (int i = 0; i < 9; i++) l += step(z, texture(Shade, s.xy + vec2(i % 3 - 1, i / 3 - 1) * e).r);
    return l / 9.0;
}

void main() {
    float z = textureLod(Depth, uv, 0.0).r;
    vec3 p = rebuildPos(InvViewProj, uv, z), far = rebuildPos(InvViewProj, uv, 0.9);
    vec3 d = normalize(far);
    float dist = z >= 1.0 ? 1e4 : length(p);
    // 影: 森の縁で薄れる
    float mul = 1.0;
    vec3 add = vec3(0.0);
    if (z < 1.0) {
        float edge = 1.0 - smoothstep(Center.w * 0.95, Center.w * 1.30, length(p.xz - Center.xz));
        float s = (1.0 - lit4(p + SunDir * 0.12)) * edge * Power.x;
        mul = mix(1.0, dot(ShadeCol, vec3(0.333)), s);
        add += (ShadeCol - dot(ShadeCol, vec3(0.333))) * s * 0.30;
    }
    // 光の筋: 目から奥へ歩き、日の届く所だけ光の塵を集める
    if (Power.y > 0.01) {
        float end = min(dist, 60.0), j = hash12(gl_FragCoord.xy + fract(Power.z) * 61.0), sum = 0.0, step1 = end / Steps;
        for (float i = 0.0; i < Steps; i += 1.0) {
            vec3 q = d * (i + j) * step1;
            vec3 r = q - Center.xyz;
            float in1 = (1.0 - smoothstep(Center.w * 0.8, Center.w * 1.25, length(r.xz))) * (1.0 - smoothstep(Tall * 0.35, Tall * 0.75, r.y));
            if (in1 > 0.01) sum += lit(q) * in1;
        }
        float ph = 0.35 + 0.65 * pow(max(dot(d, SunDir), 0.0), 3.0);
        add += SunCol * (1.0 - exp(-sum * step1 * 0.030)) * ph * Power.y;
    }
    o = vec4(add, mul);
}
