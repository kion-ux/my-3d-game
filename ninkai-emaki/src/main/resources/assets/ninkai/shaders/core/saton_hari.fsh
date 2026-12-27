#version 330 core
// 硝子: 後ろの景色を色ごとに違う角度で曲げて映し、縁に虹を、面に空と日を映す。熱い間は飴色に光る
#moj_import <ninkai:fx_common.glsl>
uniform sampler2D SceneColor;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform float NoiseLayer;
uniform float Age;
uniform vec4 Oto;
uniform vec3 SunDir;    // 日（大鏡）の来る向き
uniform vec3 SunCol;
uniform vec3 Zenith;
uniform vec3 Horizon;
uniform vec4 FogColor;
uniform vec2 FogRange;
layout(location = 0) out vec4 o;

vec3 hot(float h) {
    vec3 c = mix(vec3(0.42, 0.04, 0.02), vec3(1.0, 0.27, 0.05), smoothstep(0.10, 0.42, h));
    c = mix(c, vec3(1.0, 0.66, 0.22), smoothstep(0.40, 0.72, h));
    return mix(c, vec3(1.0, 0.97, 0.84), smoothstep(0.70, 1.0, h));
}
vec3 rainbow(float t) { return 0.5 + 0.5 * cos(6.28318 * (t + vec3(0.0, 0.33, 0.67))); }
vec3 sky(vec3 r) {
    vec3 c = mix(Horizon, Zenith, smoothstep(0.0, 0.75, r.y));
    return mix(c, Horizon * vec3(0.80, 0.74, 0.68), smoothstep(0.02, -0.25, r.y));
}

#ifdef YUKA
uniform sampler2D SceneDepth;
uniform mat4 Inv;
uniform vec3 Off;
uniform vec2 Mae;       // 術者の正面（xz）
uniform float Shizumu;  // 1=床が消える
uniform vec2 Michi;     // 原点の高さの端数, 白く見せる濃さ。わずかに低い土の道を砂の色へ

float tokeru(vec2 q) {
    float r = length(q) / 20.0, th = atan(q.x, q.y) / 6.2831853;
    if (th < 0.0) th += 1.0;
    float m = max(round(r * 3.0 - th), 0.0), k = clamp((m + th) / 3.0, 0.0, 1.02);
    return 44.0 + 46.0 * pow(k, 1.0 / 1.25) + abs(r - k) * 15.0;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float z = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (z >= 1.0) discard;
    vec3 pos = rebuildPos(Inv, uv, z), p = pos - Off;
    if (abs(p.y) > 6.5) discard;
    float r = length(p.xz);
    vec3 n = normalize(cross(dFdx(pos), dFdy(pos)));
    if (dot(n, pos) > 0.0) n = -n;
    float nz = texture(Tiles, vec3(p.xz * 0.11, NoiseLayer)).b, nf = texture(Tiles, vec3(p.zx * 0.37, NoiseLayer)).b;
    if (r > 20.4 - 2.6 * nz || n.y < 0.35) discard;
    vec2 right = vec2(-Mae.y, Mae.x);
    float t = Age - tokeru(vec2(dot(p.xz, right), dot(p.xz, Mae))) - 1.5 * nf;
    vec3 base = texelFetch(SceneColor, ivec2(gl_FragCoord.xy), 0).rgb;
    // 線が来る直前、照り返しで砂が染まる
    float near = smoothstep(-5.0, 0.0, t);
    float michi = step(abs(fract(p.y + Michi.x) - 0.9375), 0.012) * step(0.9, n.y) * smoothstep(0.0, 1.5, Age - r / 1.3) * Michi.y;
    if (near <= 0.0 && michi <= 0.0) discard;
    base = mix(base, vec3(0.90, 0.885, 0.87) * (0.35 + 0.65 * dot(base, vec3(0.30, 0.59, 0.11)) / 0.46), michi);
    vec3 col = base + hot(0.45) * near * near * 0.35 * (1.0 - step(0.0, t));
    float hit = Age - Oto.z - length(p.xz - Oto.xy) / Oto.w;
    if (t > 0.0) {
        float h = exp(-t / 8.5) * (0.78 + 0.5 * nz);
        // 冷めた硝子の床: 砂の白が透け、空が映り、足もとに光の網が揺れる
        vec3 V = normalize(-pos), m = normalize(vec3((nz - 0.5) * 0.22, 1.0, (nf - 0.5) * 0.22)), R = reflect(-V, m);
        float ndv = max(dot(m, V), 0.0), f = 0.05 + 0.75 * pow(1.0 - ndv, 3.2);
        vec3 day = texelFetch(LightMap, ivec2(0, 15), 0).rgb;
        vec3 clear = base * vec3(0.84, 0.95, 0.94);
        float ami = 1.0 - abs(vnoise(p.xz * 1.7 + vec2(Age * 0.018, 0.0)) - vnoise(p.zx * 1.5 - vec2(0.0, Age * 0.015)));
        clear += SunCol * pow(ami, 14.0) * 0.20;
        clear = mix(clear, sky(R) * day, f);
        clear += SunCol * (pow(max(dot(R, SunDir), 0.0), 60.0) * 0.9 + pow(max(dot(R, SunDir), 0.0), 9.0) * 0.14);
        // 冷める時に入る細いひび
        float wa = abs(nf - 0.5);
        clear = mix(clear, vec3(1.0), smoothstep(0.012, 0.0, wa) * smoothstep(8.0, 30.0, t) * 0.30);
        float skin = smoothstep(0.30, 0.62, nf + 0.25 * nz);      // 溶けた面に張る膜
        vec3 molten = hot(clamp(h * (1.15 - 0.42 * skin * smoothstep(1.0, 6.0, t)), 0.0, 1.0)) * (0.75 + 0.55 * h);
        col = mix(clear, molten, smoothstep(0.05, 0.30, h));
        if (hit > 0.0) {
            // 砕けて光の粒になり、下の砂が戻る
            float gone = smoothstep(0.0, 3.0, hit - 3.0 * nf);
            vec3 crack = clear * 0.75 + step(abs(fract(nf * 7.0) - 0.5), 0.10) * vec3(0.45);
            col = mix(crack, base, gone);
        }
    }
    // 一音の輪そのもの
    float line = exp(-pow((hit - 0.4) * 1.6, 2.0));
    float tail = hit > 0.0 ? exp(-hit * 0.34) : 0.0;
    col += (vec3(1.0) * line * 0.55 + rainbow(hit * 0.16) * tail * 0.18) * step(Oto.z, Age);
    float edge = smoothstep(20.4, 17.5, r + 2.6 * nz);
    col = mix(base, col, edge * (1.0 - Shizumu));
    float fog = clamp((length(pos) - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o = vec4(mix(col, base, fog), 1.0);
}
#else
in vec3 vPos;
in vec3 vNrm;
in vec2 vLight;
in float vHeat;
in float vFlash;
in float vBroken;
flat in vec2 vSeed;
in float vTint;
in float vThick;
in float vHigh;
uniform vec3 Right;
uniform vec3 Up;
uniform float Ki;       // 1=木

void main() {
    float dist = length(vPos);
    if (dist < 0.55 + (vBroken > 0.5 ? 1.2 + 1.6 * vSeed.x : 0.0)) discard; // 飛ぶ欠片が目の前を塞がない
    vec3 V = -vPos / dist, n = normalize(vNrm);
    if (dot(n, V) < 0.0) n = -n;
    float ndv = clamp(dot(n, V), 0.0, 1.0), graze = 1.0 - ndv;
    vec3 world = texture(LightMap, (vLight + 0.5) / 16.0).rgb, day = max(world, vec3(0.22));
    // 屈折。赤・緑・青で曲がり方を変える
    vec2 off = -vec2(dot(n, Right), dot(n, Up)) * (0.045 + 0.075 * vThick) / max(dist * 0.16, 0.9);
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    off.x *= ScreenSize.y / ScreenSize.x;
    vec2 lo = vec2(0.002), hi = vec2(0.998);
    vec3 bg = vec3(texture(SceneColor, clamp(uv + off * 0.72, lo, hi)).r, texture(SceneColor, clamp(uv + off, lo, hi)).g, texture(SceneColor, clamp(uv + off * 1.30, lo, hi)).b);
    // 硝子の色: 厚い所ほど青緑。花は薄い藤色と桜色
    vec3 hana = mix(vec3(0.50, 0.54, 0.98), vec3(0.99, 0.56, 0.76), smoothstep(0.45, 0.95, fract(vSeed.y * 7.3)));
    vec3 glass = mix(vec3(0.74, 0.95, 0.92), vec3(0.34, 0.72, 0.72), clamp(vThick * (0.25 + 0.75 * graze), 0.0, 1.0));
    // 木の葉は琥珀、花は藤と桜
    glass = mix(glass, Ki > 0.5 ? mix(vec3(1.0, 0.80, 0.36), vec3(0.98, 0.56, 0.34), vSeed.x) : hana, smoothstep(0.30, 0.62, vTint) * 0.80);
    vec3 col = bg * glass;
    vec3 R = reflect(-V, n);
    float sun = max(dot(R, SunDir), 0.0), thru = max(dot(-V, SunDir), 0.0);
    float f = 0.05 + 0.50 * pow(graze, 3.0);
    col = mix(col, sky(R) * day, f);
    // 面ごとに光の受け方が違う（荒く割った硝子）
    float side = dot(n, SunDir);
    col *= 0.90 + 0.20 * vSeed.x;
    col += SunCol * glass * (pow(thru, 5.0) * (0.16 + 0.22 * graze) + max(side, 0.0) * 0.08 + 0.10 * pow(max(-side, 0.0), 1.5) * thru);
    col += SunCol * (pow(sun, 70.0) * 2.0 + pow(sun, 14.0) * 0.18);
    // 縁: 濃い一筋と、その内側の虹
    vec3 niji = rainbow(ndv * 1.5 + vSeed.x * 0.6 + vHigh * 0.4);
    col += niji * smoothstep(0.42, 0.80, graze) * (1.0 - smoothstep(0.86, 0.97, graze)) * 0.26 * day;
    col = mix(col, col * vec3(0.26, 0.42, 0.50), smoothstep(0.78, 0.95, graze) * 0.80);
    // 砕けた欠片は、回るたびに閃く
    if (vBroken > 0.5) {
        float g = pow(max(abs(dot(n, normalize(SunDir + V))), 0.0), 40.0);
        col += (vec3(1.0, 0.96, 0.88) + niji * 0.6) * g * 0.8 + vFlash * vec3(0.95, 0.98, 1.0) * 0.20;
    }
    // 熱
    float h = clamp(vHeat * (0.92 + 0.25 * vSeed.x), 0.0, 1.0);
    col = mix(col, hot(h) * (0.80 + 0.40 * h) + 0.15 * sky(R) * f, smoothstep(0.05, 0.34, h));
    float fog = clamp((dist - FogRange.x) / max(FogRange.y - FogRange.x, 0.01), 0.0, 1.0) * FogColor.a;
    o = vec4(mix(col, FogColor.rgb, fog), 1.0);
}
#endif
