#version 330 core
// 鯉のぼり。口の通った道（背骨 16 点）に沿って、布の筒が風をはらんで波打つ
layout(location = 0) in vec3 Pos;   // 頭からの割合, まわりの角度, 鰭の丈
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;    // u, v(背0→腹1), 素材（0=胴 1=鰭 2=口の輪）, 輪の管の角度
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec4 Se[16];    // 背骨: 位置, 太さの倍率
uniform vec4 Fuku;      // 大きさ, 呑んだ物の場所(頭からの割合), ふくらみ, 口の開き
uniform float Time;
out vec3 vPos;
out vec3 vNrm;
out vec4 vUv;

vec4 spine(float u) {
    float x = clamp(u, 0.0, 1.0) * 15.0;
    int i = int(min(floor(x), 14.0));
    float t = x - float(i);
    vec4 a = Se[max(i - 1, 0)], b = Se[i], c = Se[i + 1], d = Se[min(i + 2, 15)];
    return 0.5 * (2.0 * b + (c - a) * t + (2.0 * a - 5.0 * b + 4.0 * c - d) * t * t + (3.0 * b - a - 3.0 * c + d) * t * t * t);
}

vec3 cloth(float u, float th, float fin) {
    vec4 s = spine(u);
    vec3 t = normalize(spine(max(u - 0.03, 0.0)).xyz - spine(min(u + 0.03, 1.0)).xyz), r = normalize(cross(vec3(0.0, 1.0, 0.0), t) + vec3(1e-5, 0.0, 0.0)), up = cross(t, r);
    // 口は丸い輪、胴は縦長、尾は平たい
    float h = mix(0.80, 1.0, smoothstep(0.0, 0.16, u)) * mix(1.0, 0.40, smoothstep(0.24, 0.80, u)) + 0.46 * smoothstep(0.82, 1.0, u);
    float w = mix(0.80, 0.66, smoothstep(0.0, 0.30, u)) * mix(1.0, 0.05, smoothstep(0.30, 0.86, u));
    float open = Fuku.w * exp(-u * u * 90.0);
    h *= 1.0 + 0.38 * open;
    w *= 1.0 + 0.38 * open;
    // 呑んだ物の形。もがくので、ふくらみは丸くない
    float q = (u - Fuku.y) / 0.115, b = Fuku.z * exp(-q * q);
    float kick = 1.0 + 0.30 * sin(th * 3.0 + Time * 1.9) * sin(q * 2.4 + Time * 1.3) + 0.14 * sin(th * 5.0 - Time * 2.7);
    h = max(h, 0.0) + b * 0.62 * kick;
    w = w + b * 0.78 * kick;
    // 風の波。尾へ行くほど大きく、折り目が走る
    float amp = smoothstep(0.05, 1.0, u);
    float fold = 1.0 + (0.035 + 0.075 * amp) * sin(u * 34.0 - Time * 1.5 + 1.6 * sin(th * 2.0)) + 0.05 * amp * sin(u * 17.0 - Time * 0.9 + th * 3.0);
    vec3 p = s.xyz;
    p += r * Fuku.x * (0.42 * amp * amp * sin(u * 7.0 - Time * 0.62) + 0.10 * amp * sin(u * 15.0 - Time * 1.1 + cos(th)));
    p += up * Fuku.x * 0.14 * amp * sin(u * 6.0 - Time * 0.47 + 1.0);
    float c = cos(th), d = sin(th);
    p += (up * c * h + r * d * w) * fold * s.w * Fuku.x;
    if (fin > 0.0) {
        // 鰭: 付け根から外へ、後ろへ流れてはためく
        vec3 out_ = normalize(up * c + r * d * 1.4);
        p += Fuku.x * s.w * (out_ * fin * 0.62 - t * fin * 0.55 + cross(t, out_) * 0.22 * fin * sin(u * 26.0 - Time * 1.3 + fin * 2.0));
    }
    return p;
}

void main() {
    float u = Pos.x, th = Pos.y, e = 0.012;
    vec3 p, n;
    if (Uv.z > 1.5) {
        // 口の輪（竹を曲げて布を縫い付けたもの）
        vec3 c0 = cloth(0.0, th, 0.0), mid = spine(0.0).xyz, t = normalize(spine(0.0).xyz - spine(0.04).xyz), o = normalize(c0 - mid);
        n = o * cos(Uv.w) + t * sin(Uv.w);
        p = c0 + n * 0.060 * Fuku.x * Se[0].w;
    } else {
        p = cloth(u, th, Pos.z);
        vec3 a = cloth(min(u + e, 1.0), th, Pos.z) - cloth(max(u - e, 0.0), th, Pos.z), b = Uv.z > 0.5 ? cloth(u, th, Pos.z + 0.05) - cloth(u, th, max(Pos.z - 0.05, 0.001)) : cloth(u, th + 0.08, 0.0) - cloth(u, th - 0.08, 0.0);
        n = cross(b, a);
        float l = length(n);
        n = l < 1e-7 ? vec3(0.0, 1.0, 0.0) : n / l;
        if (Uv.z < 0.5 && dot(n, p - spine(u).xyz) < 0.0) n = -n;
    }
    vPos = p + Off;
    vNrm = n;
    vUv = Uv;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
