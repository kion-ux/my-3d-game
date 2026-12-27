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
    vec3 world = texture(LightMap, (LightOne + 0.5) / 16.0).rgb;
    // 風の筋。体の丸みに沿って流れる
    float an = atan(n.x, n.z) / 6.2832;
    vec4 f = texture(Tiles, vec3(an * 2.0 + Time * 0.014, p.y * 0.30 + 0.12 * sin(p.y * 2.0), Layers.x));
    float suji = f.a * smoothstep(0.34, 0.80, f.r) * smoothstep(0.36, 0.80, rim) * k;
    float dark = smoothstep(0.62, 0.98, rim) * k;
    c *= 1.0 - 0.34 * dark * (0.55 - 0.45 * n.y);
    c = mix(c, Suna * world, clamp(0.62 * suji + 0.20 * dark * max(n.y, 0.0) + 0.34 * Yose.z * f.a * k * smoothstep(0.15, 0.7, rim), 0.0, 0.8));
    // 筆で引いた輪郭。太さが息をし、ところどころ掠れる
    vec4 g = texture(Tiles, vec3(an * 5.0 - Time * 0.010, p.y * 0.8, Layers.x));
    float fude = smoothstep(0.80 - 0.10 * g.r, 0.90 - 0.06 * g.r, rim) * (0.45 + 0.55 * smoothstep(0.20, 0.45, g.r + 0.3 * f.r)) * k;
    c = mix(c, vec3(0.10, 0.17, 0.17) * world, 0.86 * fude);
    // 廻しと髷だけは、葉を織った色で見える
    float z = Mae.z, mawa = 1.0 - smoothstep(0.02, 0.07, hone(p, 2) / z), maeda = 1.0 - smoothstep(0.03, 0.09, hone(p, 17) / z), mage = 1.0 - smoothstep(0.05, 0.12, hone(p, 4) / z);
    float obi = (p.y - 0.5 * (A[2].y + B[2].y)) / z;
    mawa *= smoothstep(-0.46, -0.40, obi) * (1.0 - smoothstep(0.34, 0.40, obi));
    float ori = abs(fract(obi * 5.0) - 0.5), kage = 0.62 + 0.38 * n.y + 0.22 * ndv;
    vec3 ha = mix(vec3(0.10, 0.26, 0.13), vec3(0.42, 0.62, 0.22), smoothstep(0.25, 0.75, g.r * 0.6 + f.r * 0.5)) * (0.75 + 0.35 * smoothstep(0.02, 0.10, ori));
    ha = mix(ha, vec3(0.80, 0.36, 0.12), maeda * smoothstep(0.42, 0.40, abs(fract(an * 9.0) - 0.5)) * 0.55);
    float nuno = max(max(mawa, maeda) * (0.72 + 0.28 * smoothstep(0.25, 0.5, g.r)), mage) * k;
    c = mix(c, mix(ha, vec3(0.12, 0.14, 0.13), mage) * kage * 1.25 * world, 0.92 * nuno * (1.0 - 0.6 * fude));
    o = vec4(c, 1.0);
}
