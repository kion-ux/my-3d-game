#version 330 core
// 六花の板: 後ろの景色を曲げ、日の光を虹に分ける、彫りのある氷。
#moj_import <ninkai:hyoton_rikka.glsl>
in vec3 vPos;
in vec2 vP;
flat in vec3 nX;
flat in vec3 nY;
flat in vec3 nZ;
flat in float vTane;
uniform mat4 ViewProj;
uniform sampler2D Scene;
uniform vec2 ScreenSize;
uniform vec3 Shin, Hi;      // 芯（目から）, 日の向き
uniform vec4 Ware;          // ひびの進み 0..1.1, 粉になる進み 0..1, 芯の穴（ブロック）, いまの明るさ
uniform vec4 Hikari;        // 虹の強さ, 育つ先の光, 薄さ 0..1, 時刻
layout(location = 0) out vec4 o;

// 棒きれ a→a+d*len までの遠さ
float suji(vec2 p, vec2 a, vec2 d, float len, out float u) {
    u = clamp(dot(p - a, d), 0.0, len);
    return length(p - a - d * u);
}

// 芯から六方へ走るひび。x=枝にそった所 y=枝の横（折る前の左右つき）
float hibi(vec2 q, float key, float run) {
    if (q.x > run + 0.02) return 0.0;
    float n = q.x * 21.0, i = floor(n), jag = mix(zatsu(vec2(i, key)), zatsu(vec2(i + 1.0, key)), fract(n)) - 0.5;
    float w = 0.0046 * (1.25 - q.x) + 0.0008, d = abs(q.y - jag * 0.030), e = step(q.x, run);
    float s = smoothstep(w, w * 0.35, d) * e;
    for (int k = 0; k < 9; k++) {
        float f = float(k), at = 0.07 + f * 0.098 + 0.05 * zatsu(vec2(f, key + 3.0)), lr = zatsu(vec2(f, key + 9.0)) < 0.5 ? -1.0 : 1.0, an = (0.55 + 0.75 * zatsu(vec2(f, key + 5.0))) * lr, len = 0.10 + 0.20 * zatsu(vec2(f, key + 7.0)) * (0.5 + at);
        float u, z = suji(q - vec2(0.0, 0.010 * (mura(q * 40.0) - 0.5)), vec2(at, 0.0), vec2(cos(an), sin(an)), len, u);
        float grow = step(at + u * 0.9, run);
        s = max(s, smoothstep(0.0032, 0.0011, z + 0.0016 * u / len) * grow * 0.9);
        // 孫のひび
        float bn = an * -0.35 + 0.9 * lr;
        vec2 b0 = vec2(at, 0.0) + vec2(cos(an), sin(an)) * len * 0.5;
        z = suji(q, b0, vec2(cos(bn), sin(bn)), len * 0.55, u);
        s = max(s, smoothstep(0.0022, 0.0008, z + 0.0010 * u / len) * step(at + (len * 0.5 + u) * 0.9, run) * 0.75);
    }
    return s;
}

void main() {
    vec2 p = vP;
    float r = length(p);
    if (r > 1.02 || r * Mawari.z < Ware.z) discard;
    // 斜めから見ても細い線が残るよう、つぶれる向きに何度か引いて均す
    vec2 dx = dFdx(p), dy = dFdy(p);
    float lx = dot(dx, dx), ly = dot(dy, dy);
    vec2 major = lx > ly ? dx : dy;
    float big = sqrt(max(lx, ly)) * 1024.0, small = max(abs(dx.x * dy.y - dx.y * dy.x) * 1024.0 * 1024.0 / max(big, 1e-4), 0.02);
    float taps = clamp(ceil(big / max(small, 0.75)), 1.0, 9.0), lod = max(0.0, log2(max(small, big / taps)));
    float T = Mawari.w;
    mat2 back;
    float side;
    vec2 q0 = oru(p, back, side);
    vec4 e = vec4(0.0);
    float saki = 0.0;
    for (float i = 0.0; i < taps; i += 1.0) {
        vec4 k = kata(p + major * ((i + 0.5) / taps - 0.5), lod);
        float g = smoothstep(T + 0.002, T - 0.010, k.g);
        saki += g * k.a * exp(-max(0.0, T - k.g) * 34.0);
        e += vec4(k.r, k.g, k.b, k.a) * vec4(g, 1.0, g, g);
    }
    e /= taps;
    saki /= taps;
    if (e.a < 0.004) discard;
    // 盛り上がりの傾き
    float s1 = max(lod, 0.6), ep = exp2(s1) / 1024.0;
    vec2 slope = vec2(hiku(q0 + vec2(ep, 0.0), s1).r - hiku(q0 - vec2(ep, 0.0), s1).r, hiku(q0 + vec2(0.0, ep), s1).r - hiku(abs(q0 - vec2(0.0, ep)), s1).r) / (2.0 * ep) * 0.018;
    slope = back * slope;
    vec3 v = normalize(-vPos);
    float ue = dot(v, nY) < 0.0 ? -1.0 : 1.0;
    vec3 yoko = -nX * slope.x - nZ * slope.y, n = normalize(yoko + nY * ue);
    float ndv = clamp(dot(n, v), 0.0, 1.0), rim = pow(1.0 - ndv, 3.0);
    // 後ろの景色を曲げる。赤と青で曲がり方が違う
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 np = ViewProj * vec4(vPos + (n - nY * ue * 0.75) * min(0.35 + 0.02 * Mawari.z, Mawari.z * 0.25), 1.0);
    vec2 bend = clamp(np.xy / max(np.w, 0.05) * 0.5 + 0.5 - uv, -0.035, 0.035);
    vec3 c;
    c.r = texture(Scene, clamp(uv + bend * 0.90, 0.002, 0.998)).r;
    c.g = texture(Scene, clamp(uv + bend, 0.002, 0.998)).g;
    c.b = texture(Scene, clamp(uv + bend * 1.10, 0.002, 0.998)).b;
    float akari = Ware.w;
    c = mix(c, dot(c, vec3(0.30, 0.55, 0.15)) * vec3(0.62, 1.00, 1.34), 0.45) * vec3(0.74, 0.86, 0.94) + vec3(0.020, 0.055, 0.090) * akari;
    // 日の側は明るく、虹が乗る
    float hiru = max(dot(-v, Hi), 0.0), kagami = max(dot(reflect(-v, n), Hi), 0.0);
    float mukou = max(smoothstep(0.35, 1.0, hiru) * step(ue, 0.0), smoothstep(0.80, 1.0, kagami) * 0.45), naname = smoothstep(0.02, 0.45, abs(dot(v, nY)));
    float phase = e.r * 0.9 + r * 2.1 + dot(slope, vec2(0.9, 0.5)) * 0.35 + (1.0 - abs(dot(v, nY))) * 1.4 + 0.012 * Hikari.w + mura(p * 7.0) * 0.5;
    c += (niji(phase) - 0.36) * (0.050 + 0.44 * mukou) * mix(0.35, 1.0, naname) * Hikari.x * akari;
    // 日のまわり: 細い刻みが光を分けて、輪の虹を作る
    float an = acos(clamp(dot(-v, Hi), -1.0, 1.0)) * 57.29578, wa = (an - 9.0) / 9.0;
    if (ue < 0.0 && wa > -0.2 && wa < 1.2) c += clamp(vec3(1.4 - abs(wa - 0.95) * 4.0, 1.4 - abs(wa - 0.55) * 4.0, 1.5 - abs(wa - 0.15) * 4.0), 0.0, 1.0) * 0.38 * Hikari.x * akari * (0.35 + 0.65 * e.b);
    // 棒: 稜の片側が明るく、もう片側が青く沈む
    float bou = smoothstep(0.45, 0.80, e.a), lam = dot(yoko, Hi) * 1.4 + 0.55 + 0.25 * max(dot(n, Hi), 0.0);
    vec3 hone = mix(vec3(0.17, 0.42, 0.68), vec3(0.97, 0.995, 1.0), smoothstep(-0.25, 0.80, lam + 0.25 * e.r)) * akari;
    c = mix(c, hone, bou * 0.86);
    // 彫りと縁
    c = mix(c, vec3(0.93, 0.985, 1.0) * akari, clamp(e.b * 0.62 + rim * 0.40, 0.0, 0.9) * (1.0 - bou * 0.6));
    c += pow(kagami, 90.0) * vec3(1.0, 0.97, 0.90) * 1.3 + pow(hiru, 220.0) * vec3(1.0, 0.98, 0.92) * step(ue, 0.0);
    // 描かれていく先の光
    c += vec3(0.62, 0.90, 1.0) * saki * Hikari.y * 1.7;
    float al = clamp(e.a * 3.0, 0.0, 1.0);
    // ひび
    if (Ware.x > 0.0) {
        float run = Ware.x, k = floor(atan(p.y, p.x) / ROKU + 0.5);
        vec2 sq = vec2(q0.x, q0.y * side);
        float h = hibi(sq, k * 13.0 + 2.0, run), h2 = hibi(sq + vec2(0.004, 0.003), k * 13.0 + 2.0, run);
        c = mix(c, c * 0.35, clamp(h2 - h, 0.0, 1.0) * 0.8);
        c = mix(c, vec3(1.0), h) + niji(r * 9.0 + sq.y * 30.0) * h * 0.25;
        c += vec3(0.75, 0.93, 1.0) * h * exp(-max(0.0, run - r) * 9.0) * 1.2;
        al = max(al, h * step(0.5, al * 4.0));
    }
    // 割れた片は面ごとに日を返し、縁から光の粉になる
    if (Ware.y > 0.0) {
        c += vec3(1.0, 0.98, 0.94) * pow(max(dot(reflect(-v, nY * ue), Hi), 0.0), 26.0) * 0.8;
        vec2 g = p * 150.0;
        float jun = 0.22 * zatsu(floor(g)) + 0.16 * mura(p * 60.0) + 0.30 * mura(p * 13.0) + 0.32 * vTane, z = Ware.y * 1.16 - jun;
        if (z > 0.10) discard;
        c = mix(c, vec3(0.93, 0.98, 1.0), smoothstep(-0.06, 0.09, z) * 0.9);
        al = max(al, smoothstep(0.0, 0.09, z) * 0.7);
    }
    o = vec4(c, al * (1.0 - Hikari.z));
}
