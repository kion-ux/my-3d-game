#version 330 core
// 風鈴の吊り糸・舌・短冊
layout(location = 0) in vec3 Pos;   // 短冊: 横 -1..1, 縦 0..1 / 糸: 角度, 縦 / 舌: 半径1の球
layout(location = 1) in vec3 Nrm;   // x=糸の何本目か
layout(location = 2) in vec4 Uv;    // u, v, 素材（0=短冊 1=糸 2=舌）
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec4 Se[16];    // 短冊の背骨: 位置, ねじれ
uniform vec4 Ito[4];    // 糸の節: 結び目, 硝子のてっぺん, 舌, 短冊の穴
uniform vec4 Haba;      // 短冊の半幅, 先のとがり 0..1, 伸び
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

void main() {
    vec3 p;
    if (Uv.z < 0.5) {
        vec4 s = spine(Pos.y);
        vec3 t = normalize(spine(min(Pos.y + 0.03, 1.0)).xyz - spine(max(Pos.y - 0.03, 0.0)).xyz);
        // 横の向きは一枚で一つに決める（節ごとに決めると、真下を向いた所で紙が裏返って折れる）
        vec3 w0 = vec3(0.90, 0.0, 0.43), w1 = vec3(Se[0].z - Se[15].z, 0.0, Se[15].x - Se[0].x);
        w1 *= (dot(w0, w1) < 0.0 ? -1.0 : 1.0) / max(length(w1), 0.05);
        vec3 a = mix(w0, w1, smoothstep(0.0, 0.3, Haba.z)), b;
        a = normalize(a - t * dot(a, t)); b = cross(t, a);
        vec3 side = a * cos(s.w) + b * sin(s.w);
        float w = Haba.x * mix(1.0, sqrt(max(1.0 - Pos.y, 0.0)) * (0.55 + 0.45 * smoothstep(0.0, 0.12, Pos.y)), Haba.y);
        p = s.xyz + side * Pos.x * w;
        vNrm = cross(t, side);
    } else if (Uv.z < 1.5) {
        int i = int(Nrm.x + 0.5);
        vec3 a = Ito[i].xyz, b = Ito[i + 1].xyz, t = normalize(b - a + vec3(0.0, 1e-5, 0.0)), x = normalize(cross(t, vec3(0.31, 0.2, 0.93))), y = cross(t, x);
        vNrm = x * cos(Pos.x) + y * sin(Pos.x);
        p = mix(a, b, Pos.y) + vNrm * 0.011;
    } else {
        vNrm = Pos;
        p = Ito[2].xyz + Pos * vec3(0.052, 0.075, 0.052);
    }
    vPos = p + Off;
    vUv = Uv;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
