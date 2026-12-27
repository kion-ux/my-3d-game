#version 330 core
// 六花の光と霜。世界の奥行きから場所を起こし、結晶より下には透けた光と影の模様を、結晶が通り過ぎた所には霜を掛ける。
#moj_import <ninkai:hyoton_rikka.glsl>
in vec2 uv;
uniform mat4 InvViewProj;
uniform sampler2D Scene, Depth;
uniform vec3 Shin, Hi, Yoke;   // 芯, 日の向き, 術者の足もと（どれも目から）
uniform vec4 Kage;             // 影の濃さ, 光の濃さ, にじみ, 時刻
uniform vec4 Shimo;            // 霜の濃さ, 這い下りる深さ, 地に写る模様の育ち, 融ける 0..1
uniform float Noboru;          // 霜の掛かる一番上（芯から）
layout(location = 0) out vec4 o;

vec3 okosu(vec2 at, float z) {
    vec4 p = InvViewProj * vec4(vec3(at, z) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    vec3 c = texture(Scene, uv).rgb;
    float z = texture(Depth, uv).r;
    if (z >= 0.99999) {
        o = vec4(c, 1.0);
        return;
    }
    vec3 p = okosu(uv, z), q = p - Shin;
    float S = Mawari.z, up = q.y, r = length(q.xz) / S;
    if (r > 1.75) {
        o = vec4(c, 1.0);
        return;
    }
    vec3 dx = dFdx(p), dy = dFdy(p), n = normalize(cross(dx, dy));
    if (dot(n, p) > 0.0) n = -n;
    float lum = dot(c, vec3(0.30, 0.55, 0.15));
    // ---- 光と影: 日の向きに結晶までさかのぼる
    if (up < 0.0 && Kage.x > 0.0) {
        float h = -up;
        vec2 s = kesshou(q.xz + Hi.xz / max(Hi.y, 0.2) * h);
        float sr = length(s);
        if (sr < 1.06) {
            float lod = clamp(log2(1.0 + h * Kage.z * 1024.0 / S), 0.0, 6.0), T = Mawari.w, zure = 0.003 + 0.007 * smoothstep(0.0, 14.0, h);
            vec4 k = kata(s, lod), a = kata(s * (1.0 - zure), lod), b = kata(s * (1.0 + zure), lod);
            float g = smoothstep(T + 0.01, T - 0.02, k.g), men = 0.18 + 0.82 * clamp(dot(n, Hi) * 1.5 - 0.1, 0.0, 1.0);
            float kage = smoothstep(0.02, 0.62, k.a) * g * Kage.x * (1.0 - smoothstep(0.99, 1.06, sr));
            vec3 cold = c * vec3(0.44, 0.60, 0.92);
            c = mix(c, cold, kage * 0.78);
            // 稜が集めた光。色ごとに少しずれて、虹の縁になる
            vec3 hi = vec3(b.r, k.r, a.r) * vec3(smoothstep(T + 0.01, T - 0.02, b.g), g, smoothstep(T + 0.01, T - 0.02, a.g));
            hi = pow(clamp(hi * 1.35, 0.0, 1.0), vec3(1.25)) + vec3(b.a - k.a, 0.0, a.a - k.a) * 0.35;
            c += (0.30 + 0.70 * texture(Scene, uv).rgb) * max(hi, vec3(0.0)) * vec3(1.05, 1.0, 1.05) * Kage.y * men;
        }
    }
    // ---- 霜: 結晶が通り過ぎた高さから上と、そこから這い下りた所
    float yoke = smoothstep(0.55, 1.00, length((p - Yoke).xz)) + step(2.6, p.y - Yoke.y) + step(p.y - Yoke.y, 0.02);
    if (Shimo.x > 0.0 && r < 1.03 && yoke > 0.0) {
        vec3 w = p - Shin;
        vec2 t = abs(n.y) > 0.5 ? w.xz : vec2(w.x + w.z, w.y);
        float naname = mura(vec2(t.x * 3.2, t.y * 0.9)) * 0.6 + mura(t * 9.0) * 0.4, ha = 1.0 - smoothstep(0.90 + 0.10 * naname, 1.02, r);
        float f = smoothstep(-0.10, 0.12, up + Shimo.y * (0.35 + 0.9 * naname)) * step(up, Noboru);
        // 触れている所の、細い光の線
        float sen = exp(-abs(up) * 9.0) * step(0.0, Noboru - up) * (1.0 - Shimo.w);
        // 地に写る結晶の形
        vec2 s = kesshou(q.xz);
        vec4 k = kata(s, 1.0);
        float kata2 = Shimo.z <= 0.0 || n.y < 0.5 ? 0.0 : smoothstep(Shimo.z + 0.01, Shimo.z - 0.03, k.g) * clamp(k.a * 1.5 + k.b * 0.8, 0.0, 1.0) * step(up, 0.6);
        f = max(f, kata2);
        float toke = smoothstep(0.0, 0.18, 1.18 * (1.0 - Shimo.w) - (0.65 * naname + 0.35 * mura(t * 1.7)));
        f *= ha * Shimo.x * toke * min(yoke, 1.0);
        // 色が抜けて、青い影と白い霜だけになる。上を向く面ほど白い
        float ue = smoothstep(-0.2, 0.9, n.y), l = clamp(lum * 1.55 + 0.22 * ue + 0.16 * (naname - 0.5), 0.0, 1.0);
        vec3 yuki = l < 0.35 ? mix(vec3(0.045, 0.13, 0.24), vec3(0.24, 0.47, 0.66), l / 0.35) : l < 0.7 ? mix(vec3(0.24, 0.47, 0.66), vec3(0.70, 0.87, 0.95), (l - 0.35) / 0.35) : mix(vec3(0.70, 0.87, 0.95), vec3(0.985, 1.0, 1.0), (l - 0.7) / 0.3);
        // 霜の針: 細い斜めの筋と、きらめき
        float hari = smoothstep(0.62, 0.95, mura(vec2(t.x * 26.0 + t.y * 13.0, t.y * 5.0 - t.x * 2.0))) * 0.30;
        yuki += hari * vec3(0.8, 0.95, 1.0) * (0.3 + 0.7 * l);
        vec2 cell = floor(t * 14.0);
        float kira = step(0.985, zatsu(cell)) * pow(max(0.0, sin(Kage.w * 0.21 + zatsu(cell + 7.0) * 40.0)), 12.0);
        yuki += kira * niji(zatsu(cell + 3.0)) * 0.9;
        c = mix(c, yuki, f * 0.94);
        c += vec3(0.70, 0.93, 1.0) * sen * ha * Shimo.x * 0.85;
    }
    o = vec4(c, 1.0);
}
