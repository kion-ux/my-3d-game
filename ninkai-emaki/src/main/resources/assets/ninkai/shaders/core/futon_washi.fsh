#version 330 core
// 和紙と竹。表と裏で柄が違い、背から光が来れば透けて灯る。層 0..15=小さな千代紙 16..19=大風車の貼り継ぎ紙
#moj_import <ninkai:fx_common.glsl>
in vec3 vPos;
in vec3 vNrm;
in vec2 vUv;
in vec2 vLight;
in float vAo;
in float vSeed;
in float vGone;
flat in int vMat;

uniform sampler2DArray Ko;
uniform sampler2DArray Oo;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform float NoiseLayer;
uniform vec3 SunDir;    // 光の来る向き
uniform vec3 SunCol;
uniform vec3 SkyCol;    // 影の側に回り込む色
uniform float Tear;     // 0..1 大風車が裂けていく
uniform float Erode;    // 0..1 崩れて消える
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 o;

void main() {
    bool front = gl_FrontFacing;
    vec3 n = normalize(front ? vNrm : -vNrm);
    bool paper = vMat != 12 && vMat != 13;
    vec3 c;
    float seam = 0.0;
#ifdef PETAL
    // 手で千切った紙: 不揃いな多角形で、縁が毛羽立って白い
    vec2 q = vUv * 2.0 - 1.0;
    float r = -1.0;
    for (int i = 0; i < 5; i++) {
        float h = fract(vSeed * (37.0 + 19.0 * float(i))), an = (float(i) + 0.75 * h) * 1.2566 + vSeed * 40.0;
        r = max(r, dot(q, vec2(cos(an), sin(an))) - 0.22 - 0.50 * fract(h * 7.7));
    }
    r += 0.16 * (vnoise(q * 2.6 + vSeed * 90.0) - 0.5) + 0.07 * (vnoise(q * 9.0 + vSeed * 50.0) - 0.5);
    if (r > 0.0 || max(abs(q.x), abs(q.y)) > 0.99) discard;
    int m = vMat;
    if (!front && m < 12) m ^= 1;
    vec2 at = fract(vec2(vSeed * 17.0, vSeed * 31.0)) * 0.5 + vUv * 0.30;
    c = m >= 16 ? texture(Oo, vec3(at * 0.5, float(m - 16))).rgb : texture(Ko, vec3(at, float(m))).rgb;
    float torn = smoothstep(-0.11, -0.04, r);
    c = mix(c, vec3(0.97, 0.94, 0.87), torn);
    if (vGone > 0.0 && vnoise(vUv * 7.0 + vSeed * 40.0) < vGone * 1.05) discard;
#else
    if (vMat >= 16) {
        int m = vMat - 16;
        if (!front) m ^= 1;
        c = texture(Oo, vec3(vUv, float(m))).rgb;
        // 近くで見ても粗くならないよう、紙の繊維を重ねる
        float f = texture(Tiles, vec3(vUv * 9.0, NoiseLayer)).b, g = texture(Tiles, vec3(vUv.yx * 31.0, NoiseLayer)).b;
        c *= 0.86 + 0.16 * f + 0.12 * g;
        if (Tear > 0.0) {
            float t = texture(Tiles, vec3(vUv * vec2(1.7, 1.3), NoiseLayer)).b * 0.6 + texture(Tiles, vec3(vUv * 5.3 + 0.3, NoiseLayer)).b * 0.4;
            float cut = Tear * 1.08 - 0.04;
            if (t < cut) discard;
            c = mix(vec3(1.0, 0.97, 0.90), c, smoothstep(cut + 0.015, cut + 0.05, t));
        }
    } else {
        int m = vMat;
        if (!front && m < 12) m ^= 1;
        c = texture(Ko, vec3(vUv, float(m))).rgb;
    }
#endif
    if (Erode > 0.0) {
        float t = vnoise(vUv * vec2(9.0, 23.0) + vSeed * 50.0) * 0.7 + vnoise(vPos.yx * 1.7) * 0.3;
        if (t < Erode * 1.05) discard;
    }
    float nl = dot(n, SunDir);
    // 影の境をくっきり分ける（アニメ塗り）。その中でわずかに回り込む
    float lit = smoothstep(-0.02, 0.16, nl) * 0.72 + 0.28 * max(nl, 0.0);
    vec3 amb = SkyCol * (0.80 + 0.26 * n.y) * vAo;
    vec3 world = texture(LightMap, (vLight + 0.5) / 16.0).rgb;
    vec3 col = c * world * (amb + SunCol * lit * mix(vAo, 1.0, 0.4));
    if (paper) {
        // 透過光。紙の色を二度くぐるので、濃く、温かくなる
        float thru = smoothstep(0.0, 0.55, -nl) * (0.65 + 0.35 * vAo);
        col += c * c * SunCol * world * thru * 0.95 + c * SunCol * world * thru * 0.22;
    } else {
        vec3 v = normalize(-vPos);
        col += SunCol * world * pow(max(dot(n, normalize(SunDir + v)), 0.0), 24.0) * (vMat == 13 ? 0.65 : 0.18);
        if (vMat == 13) col += c * world * 0.34;
    }
    float fog = clamp((length(vPos) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o = vec4(mix(col, FogColor.rgb, fog), 1.0);
}
