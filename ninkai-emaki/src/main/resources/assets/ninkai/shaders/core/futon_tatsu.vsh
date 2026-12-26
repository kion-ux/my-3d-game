#version 330 core
// 雲の柱。地面から天井の縁まで1枚の続いた幕で、天井が漏斗になって引き降ろされる。4枚を重ね、互いに違う速さと向きで回す
#moj_import <ninkai:futon_tatsu.glsl>
layout(location = 0) in vec3 Pos;   // x=まわり 0..1, y=地面 0 → 天井の縁 1
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec4 Layer;     // 太さの倍率, 回る速さ, でこぼこ, 種
uniform float Suna;     // 0 より大きければ、地から伸びる砂の柱（その高さ）

out vec3 vPos;          // カメラから
out vec3 vAt;           // 根元から
out vec3 vNrm;
out vec2 vUv;           // まわり(回り込み済み), 幕に沿った長さ(ブロック)
out float vH;
out float vC;
out float vLump;

const float TAU = 6.2831853;

vec3 shape(float u, float v, out float len, out float lump) {
    float vc = clamp(v / 0.66, 0.0, 1.0), c = clamp((v - 0.66) / 0.34, 0.0, 1.0);
    float H = Katachi.x, y = mix(Katachi.y, H, vc), h = y / H;
    float r = mix(Katachi.z, Katachi.w, pow(h, 1.55)) * mix(0.55, 1.0, Kumo.y);
    // 地に触れるまでは、先の尖った漏斗
    r *= mix(1.0, pow(smoothstep(0.0, 0.85, vc), 0.8), smoothstep(0.0, 3.0, Katachi.y));
    r *= Layer.x;
    if (Suna > 0.0) {
        c = 0.0;
        y = Suna * vc;
        h = y / H;
        r = Layer.x * (0.45 + Katachi.z * 1.35 * pow(1.0 - vc, 2.3)) * (1.0 - smoothstep(0.80, 1.0, vc));
    }
    float a = u * TAU, q = a - Layer.y * T;
    lump = sin(q * 3.0 + y * 0.17 + Layer.w) * 0.46 + sin(q * 5.0 - y * 0.31 + Layer.w * 2.3) * 0.32 + sin(q * 8.0 + y * 0.52 + Layer.w * 3.1) * 0.22;
    r *= 1.0 + Layer.z * lump * (1.0 - 0.6 * c);
    len = y;
    if (c > 0.0) {
        float out_ = pow(c, 1.7) * (Kumo.x - Katachi.w);
        r += out_;
        len += out_ + c * 4.0;
        y += H * (0.17 * sqrt(c) - 0.05 * c) + (lump * 2.4 + 1.6 * sin(q * 2.0 + r * 0.12)) * c * Layer.x;
    }
    vec2 s = sway(clamp(h, 0.0, 1.0)) * (1.0 - c);
    return vec3(cos(a) * r + s.x, y, sin(a) * r + s.y);
}

void main() {
    float len, l2, lump, k;
    vec3 p = shape(Pos.x, Pos.y, len, lump);
    vec3 du = shape(Pos.x + 0.008, Pos.y, l2, k) - p, dv = shape(Pos.x, Pos.y + 0.008, l2, k) - p;
    vNrm = normalize(cross(dv, du) + vec3(0.0, 1e-5, 0.0));
    vC = Suna > 0.0 ? 0.0 : clamp((Pos.y - 0.66) / 0.34, 0.0, 1.0);
    vH = Suna > 0.0 ? p.y / Katachi.x : clamp(mix(Katachi.y, Katachi.x, clamp(Pos.y / 0.66, 0.0, 1.0)) / Katachi.x, 0.0, 1.0);
    vAt = p;
    vPos = p + Off;
    vUv = vec2(Pos.x - Layer.y * T / TAU, len);
    vLump = lump;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
