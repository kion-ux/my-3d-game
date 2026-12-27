#version 330 core
// 入道雲。丸い塊の集まりを雑音で膨らませ、一枚の傾いた面で上下に分ける。上の半分は、斬り口に沿ってゆっくり滑る
#moj_import <ninkai:fx_common.glsl>
in vec3 vPos;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec3 Migi;
uniform vec3 Oku;
uniform vec3 Hako;
uniform vec4 Lobe[18];  // 塊（中心, 半径）
uniform vec4 Men;       // 斬り口の面: 法線, 斬られたか（面は術者の目を通る。だから隙間に向こうの空が見える）
uniform float Taka;     // 芯の上で面の通る高さ
uniform vec4 Zure;      // 滑った長さ, 隙間, 崩れ, 現れ
uniform vec3 Sun;       // 雲の座標での光の向き
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform float Time;
uniform vec3 Iro0;
uniform vec3 Iro1;
uniform vec3 Iro2;
uniform vec3 Iro3;
uniform vec3 Sora;      // 地平の空の色（裾が溶ける）
layout(location = 0) out vec4 o;

float tex(vec2 p, float l) { return textureLod(Tiles, vec3(p, l), 0.0).b; }
float puff(vec3 p, float s, float l) {
    p /= s;
    return 0.5 * (tex(p.xy + p.z * 0.31, l) + tex(p.zy * 1.13 + 0.37 + p.x * 0.23, l)) - 0.5;
}

float shape(vec3 p) {
    float d = 1e5;
    for (int i = 0; i < 18; i++) {
        vec3 q = p - Lobe[i].xyz;
        float e = (length(q * vec3(1.0, 1.0, 0.86)) - Lobe[i].w);
        // なめらかに溶け合わせる
        float h = clamp(0.5 + 0.5 * (d - e) / 5.0, 0.0, 1.0);
        d = mix(d, e, h) - 5.0 * h * (1.0 - h);
    }
    // 底は平ら
    return max(d, 3.0 - p.y);
}

vec3 h33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

// 入道雲のもくもく: 散らした球の、いちばん近い一つの膨らみ
float moku(vec3 p) {
    vec3 i = floor(p - 0.5);
    float d = 9.0;
    for (int n = 0; n < 8; n++) {
        vec3 c = i + vec3(n & 1, n >> 1 & 1, n >> 2), q = c + 0.5 + (h33(c) - 0.5) * 0.75 - p;
        d = min(d, dot(q, q));
    }
    return 0.62 - sqrt(d);
}

float cloud(vec3 p, bool fine) {
    float d = shape(p);
    if (d > 9.0) return d - 5.0;
    float k = 1.0 + 1.4 * Zure.z;
    d -= 9.0 * moku(p / 17.0) * k;
    if (d < 5.0) d -= 3.4 * moku(p / 7.0 + 3.7) * k;
    if (fine) d -= 1.1 * moku(p / 2.9 + 9.1) * k;
    d += Zure.z * (13.0 + 9.0 * puff(p, 30.0, Layers.y)) + (1.0 - Zure.w) * 9.0;
    return d;
}

// x=距離 y=1なら上の半分 z=1なら斬り口の面
vec3 scene(vec3 p, bool fine) {
    if (Men.w < 0.5) return vec3(cloud(p, fine), 0.0, 0.0);
    vec3 n = Men.xyz, t = normalize(vec3(Men.y, -Men.x, 0.0));
    float cut = Taka * n.y, h = dot(p, n) - cut;
    vec3 q = p - t * Zure.x - n * Zure.y;
    float hu = dot(q, n) - cut;
    float cu = cloud(q, fine), cl = cloud(p, fine);
    float up = max(cu, -hu), lo = max(cl, h);
    return up < lo ? vec3(up, 1.0, step(cu, -hu)) : vec3(lo, 0.0, step(cl, h));
}

void main() {
    vec3 rd = normalize(vPos), ro = -vec3(dot(Off, Migi), Off.y, dot(Off, Oku));
    vec3 d = vec3(dot(rd, Migi), rd.y, dot(rd, Oku));
    // 箱は底が y=-Hako.y。雲の座標は、底を 0 にする
    vec3 inv = 1.0 / (d + vec3(1e-5)), a = (-Hako - ro) * inv, b = (Hako - ro) * inv;
    vec3 lo = min(a, b), hi = max(a, b);
    float t = max(max(lo.x, max(lo.y, lo.z)), 0.0), end = min(hi.x, min(hi.y, hi.z));
    if (end < t) discard;
    vec3 base = vec3(0.0, Hako.y, 0.0);
    float close = 1e5, tc = t;
    vec3 s = vec3(0.0);
    bool hit = false;
    for (int i = 0; i < 46; i++) {
        vec3 p = ro + base + d * t;
        s = scene(p, false);
        if (s.x < close) { close = s.x; tc = t; }
        if (s.x < 0.25) { hit = true; break; }
        t += max(s.x * 0.72, 0.5);
        if (t > end) break;
    }
    if (!hit) {
        t = tc;
        s = scene(ro + base + d * t, false);
    }
    vec3 p = ro + base + d * t;
    // 縁はやわらかく、千切れて空へ溶ける
    float fray = puff(p, 6.0, Layers.y);
    float alpha = hit ? 1.0 : smoothstep(1.5 + 1.6 * fray, 0.2, close);
    if (alpha < 0.01) discard;
    vec2 e = vec2(0.9, -0.9);
    vec3 n = normalize(e.xyy * scene(p + e.xyy, true).x + e.yyx * scene(p + e.yyx, true).x + e.yxy * scene(p + e.yxy, true).x + e.xxx * scene(p + e.xxx, true).x);
    float ao = clamp(0.5 + 0.5 * cloud(p + vec3(0.0, 5.0, 0.0) - (s.y > 0.5 ? (Men.xyz * Zure.y + normalize(vec3(Men.y, -Men.x, 0.0)) * Zure.x) : vec3(0.0)), false) / 5.0, 0.0, 1.0);
    float shade = clamp(cloud(p + Sun * 9.0 - (s.y > 0.5 ? (Men.xyz * Zure.y + normalize(vec3(Men.y, -Men.x, 0.0)) * Zure.x) : vec3(0.0)), false) / 9.0, 0.0, 1.0);
    float nl = dot(n, Sun), high = smoothstep(4.0, 74.0, p.y);
    // 塗りは四段。段の境は雑音で揺らす（筆の置き跡）
    float k = 0.02 + 0.46 * smoothstep(-0.55, 0.95, nl) + 0.22 * shade + 0.14 * ao + 0.14 * high + 0.07 * fray;
    float rim = pow(1.0 - max(dot(n, -d), 0.0), 3.0) * smoothstep(0.1, 0.8, nl);
    k += 0.25 * rim;
    if (s.z > 0.5 && Men.w > 0.5) {
        // 斬り口: 刃の走った向きの細い筋と、雲の中の淡い年輪
        float in_ = -cloud(p - (s.y > 0.5 ? (Men.xyz * Zure.y + normalize(vec3(Men.y, -Men.x, 0.0)) * Zure.x) : vec3(0.0)), false);
        float ring = 0.5 + 0.5 * sin(in_ * 1.25 + 2.0 * fray), suji = tex(vec2(p.x * 0.012, p.z * 0.09), Layers.z);
        k = s.y > 0.5 ? 0.10 + 0.12 * ring : 0.74 + 0.16 * ring + 0.12 * (suji - 0.5);
        k = mix(1.0, k, smoothstep(0.0, 1.1, in_));
    }
    k = clamp(k, 0.0, 1.0);
    float q = k * 3.0, band = floor(q), f = smoothstep(0.30, 0.70, fract(q));
    vec3 c0 = band < 1.0 ? Iro0 : band < 2.0 ? Iro1 : Iro2, c1 = band < 1.0 ? Iro1 : band < 2.0 ? Iro2 : Iro3;
    vec3 c = k >= 0.999 ? Iro3 : mix(c0, c1, f);
    // 裾は地平の霞へ
    float mist = smoothstep(26.0, 3.0, p.y);
    c = mix(c, Sora, mist * 0.80);
    alpha *= 1.0 - smoothstep(12.0, 3.2, p.y) * 0.85;
    vec4 cp = ViewProj * vec4(rd * t, 1.0);
    gl_FragDepth = clamp(cp.z / cp.w * 0.5 + 0.5, 0.0, 0.99999);
    o = vec4(c, alpha * smoothstep(0.0, 0.25, Zure.w));
}
