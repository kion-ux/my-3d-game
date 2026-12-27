#version 330 core
// 風でできた体。向こうの景色が、体の丸みで曲がって見える。縁にだけ、砂を含んだ風の筋が流れる
in vec3 vPos;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec3 Lo;
uniform vec3 Hi;
uniform vec4 A[18];
uniform vec4 B[18];
uniform vec4 Yose;
uniform vec4 Mae;
uniform sampler2D Scene;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec2 ScreenSize;
uniform vec4 Layers;
uniform vec3 Suna;
uniform float Time;
layout(location = 0) out vec4 o;

float map(vec3 p) {
    float d = 9.0, k = 0.15 * Mae.z;
    for (int i = 0; i < 18; i++) {
        vec3 pa = p - A[i].xyz, ba = B[i].xyz - A[i].xyz;
        float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-4), 0.0, 1.0), e = length(pa - ba * h) - mix(A[i].w, B[i].w, h);
        float m = max(k - abs(d - e), 0.0) / k;
        d = min(d, e) - m * m * k * 0.25;
    }
    return d;
}

float hone(vec3 p, int i) {
    vec3 pa = p - A[i].xyz, ba = B[i].xyz - A[i].xyz;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-4), 0.0, 1.0);
    return length(pa - ba * h) - mix(A[i].w, B[i].w, h);
}

float koshi(vec3 p) {
    return min(min(hone(p, 0), hone(p, 2)), min(min(hone(p, 11), hone(p, 12)), hone(p, 17)));
}

/** 廻しの色と、そこに布があるか */
vec4 mawashi(vec3 p, float iro, vec2 r, vec2 w) {
    vec3 q = (p - 0.5 * (A[2].xyz + B[2].xyz)) / Mae.z;
    float x = dot(q.xz, r), obi = q.y + 0.16 * clamp(dot(q.xz, w), -0.6, 1.4);
    float mawa = smoothstep(-0.44, -0.40, obi) * (1.0 - smoothstep(0.30, 0.34, obi));
    float mata = (1.0 - smoothstep(0.34, 0.38, abs(x))) * (1.0 - smoothstep(-0.36, -0.30, obi)) * smoothstep(-1.25, -1.05, q.y);
    float ori = mawa > 0.5 ? abs(fract(obi * 5.4) - 0.5) : abs(fract(x * 5.0) - 0.5), fuchi = mawa > 0.5 ? max(smoothstep(-0.34, -0.42, obi), smoothstep(0.24, 0.32, obi)) : smoothstep(0.26, 0.35, abs(x));
    vec3 c = mix(vec3(0.07, 0.20, 0.13), vec3(0.24, 0.46, 0.20), smoothstep(0.25, 0.75, iro)) * (0.70 + 0.40 * smoothstep(0.02, 0.12, ori));
    c = mix(c, vec3(0.78, 0.52, 0.16), mawa * smoothstep(0.10, 0.07, abs(obi + 0.05)) * 0.85);
    return vec4(mix(c, vec3(0.04, 0.09, 0.09), fuchi * 0.75), max(mawa, mata));
}

void main() {
    vec3 dir = normalize(vPos), cam = -Off;
    vec3 t0 = (Lo - cam) / dir, t1 = (Hi - cam) / dir, mn = min(t0, t1), mx = max(t0, t1);
    float t = max(max(mn.x, max(mn.y, mn.z)), 0.05), far = min(mx.x, min(mx.y, mx.z)), d = 1.0, best = 9.0;
    if (far <= t) discard;
    for (int i = 0; i < 44; i++) {
        d = map(cam + dir * t);
        best = min(best, d);
        if (d < 0.012 || t > far) break;
        t += d * 0.92;
    }
    if (d > 0.05) discard;
    vec3 p = cam + dir * t;
    vec2 e = vec2(0.02, -0.02);
    vec3 n = normalize(e.xyy * map(p + e.xyy) + e.yyx * map(p + e.yyx) + e.yxy * map(p + e.yxy) + e.xxx * map(p + e.xxx));
    vec4 cp = ViewProj * vec4(dir * t, 1.0);
    gl_FragDepth = cp.z / cp.w * 0.5 + 0.5;
    float ndv = clamp(-dot(n, dir), 0.0, 1.0), rim = 1.0 - ndv, k = smoothstep(0.55, 1.0, Yose.x) * (1.0 - smoothstep(0.0, 9.0, Yose.y));
    // 丸い硝子のように、縁ほど強く曲がる
    vec4 np = ViewProj * vec4(dir * t + (n + dir * ndv) * 0.9 * Mae.z, 1.0);
    vec2 uv = gl_FragCoord.xy / ScreenSize, bend = np.xy / np.w * 0.5 + 0.5 - uv;
    uv = clamp(uv - bend * k * (0.10 + 0.85 * rim * rim), vec2(0.003), vec2(0.997));
    vec3 c = texture(Scene, uv).rgb;
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.40, 0.43, 0.46)); // 夜も形が読めるだけの、ほのかな明るさ
    // 風の筋。体の丸みに沿って流れる
    float an = atan(n.x, n.z) / 6.2832;
    vec4 f = texture(Tiles, vec3(an * 2.0 + Time * 0.014, p.y * 0.30 + 0.12 * sin(p.y * 2.0), Layers.x));
    float suji = f.a * smoothstep(0.34, 0.80, f.r) * smoothstep(0.36, 0.80, rim) * k;
    float dark = smoothstep(0.62, 0.98, rim) * k;
    c *= 1.0 - 0.34 * dark * (0.55 - 0.45 * n.y);
    c = mix(c, Suna * world, clamp(0.62 * suji + 0.20 * dark * max(n.y, 0.0) + 0.34 * Yose.z * f.a * k * smoothstep(0.15, 0.7, rim), 0.0, 0.8));
    float z = Mae.z;
    vec4 g = texture(Tiles, vec3(an * 5.0 - Time * 0.010, p.y * 0.8, Layers.x));
    // どの骨の上か。胴・腕・頭で、塗る物も線の太さも違う
    float dou = koshi(p), ude = min(min(min(hone(p, 5), hone(p, 6)), min(hone(p, 7), hone(p, 8))), min(hone(p, 9), hone(p, 10)));
    float men = hone(p, 3), futo = 1.0 - smoothstep(0.0, 0.25 * z, min(hone(p, 0), min(hone(p, 1), hone(p, 2))));
    // 筆で引いた輪郭。太さが息をし、ところどころ掠れる
    float hoso = mix(0.52, 0.64, futo);
    float fude = smoothstep(hoso + 0.10 - 0.12 * g.r, hoso + 0.17 - 0.08 * g.r, rim) * (0.55 + 0.45 * smoothstep(0.18, 0.42, g.r + 0.3 * f.r)) * k;
    // 体の丸みだけ、うすい胡粉でわかる
    c = mix(c, Suna * world * (0.70 + 0.34 * n.y), (0.07 + 0.10 * smoothstep(0.2, 0.6, rim)) * k);
    c = mix(c, vec3(0.09, 0.15, 0.16) * world, 0.90 * fude);
    // 廻し。葉を織った色の帯が腰を巻き、股の下をくぐる。腕や足が前にあれば、その硝子ごしに見える
    vec2 w = Mae.xy, r = vec2(-w.y, w.x);
    vec4 ha = mawashi(p, g.r * 0.6 + f.r * 0.5, r, w);
    ha.a *= (1.0 - smoothstep(0.06, 0.12, dou / z)) * smoothstep(-0.02, 0.05, (ude - dou) / z);
    if (ha.a < 0.5 && dou > 0.06 * z && men > 0.1 * z) {
        float u = t, e2 = 9.0;
        for (int i = 0; i < 18 && u < far; i++) {
            e2 = koshi(cam + dir * u);
            if (e2 < 0.02) break;
            u += e2 * 0.95;
        }
        if (e2 < 0.06) {
            vec3 p2 = cam + dir * u;
            vec4 oku = mawashi(p2, g.r * 0.6 + f.r * 0.5, r, w);
            c = mix(c, oku.rgb * 0.98 * world, 0.72 * oku.a * k * (1.0 - fude));
        }
    }
    float nuno = ha.a;
    // 髪と大銀杏。額の生え際から後ろを墨でべたに
    vec3 h = (p - B[3].xyz) / z;
    float hx = dot(h.xz, r), hz = dot(h.xz, w), hay = h.y - 0.34 * hz;
    float kami = max(1.0 - smoothstep(0.05, 0.12, hone(p, 4) / z), (1.0 - smoothstep(0.08, 0.14, men / z)) * smoothstep(0.03, 0.09, hay + 0.05 * (g.r - 0.5)) * smoothstep(-0.52, -0.42, h.y));
    vec3 sumi = vec3(0.07, 0.09, 0.10) * (0.8 + 1.6 * smoothstep(0.5, 0.9, f.r) * smoothstep(0.3, 0.8, n.y));
    // 顔は眉・目・口の五筆
    float ax = abs(hx), kao = 0.0;
    if (hz > 0.05 && men < 0.08 * z) {
        kao = 1.0 - smoothstep(0.030, 0.052, max(abs(h.y - 0.055 - 0.42 * (ax - 0.20) + 1.2 * (ax - 0.20) * (ax - 0.20)), (abs(ax - 0.20) - 0.13) * 1.0));
        kao = max(kao, 1.0 - smoothstep(0.014, 0.032, max(abs(h.y + 0.075 - 0.25 * (ax - 0.19)), abs(ax - 0.19) - 0.09)));
        kao = max(kao, 1.0 - smoothstep(0.016, 0.034, max(abs(h.y + 0.31 + 0.45 * ax), ax - 0.13)));
        kao = max(kao, (1.0 - smoothstep(0.012, 0.028, abs(length(vec2(hx, h.y + 0.17)) - 0.07))) * smoothstep(0.17, 0.19, -h.y));
    }
    float kage = 0.66 + 0.30 * n.y + 0.26 * ndv;
    c = mix(c, ha.rgb * kage * 1.25 * world, 0.95 * nuno * (0.80 + 0.20 * smoothstep(0.25, 0.5, g.r)) * k);
    c = mix(c, sumi * kage * 1.3 * world, 0.94 * max(kami, kao) * k);
    o = vec4(c, 1.0);
}
