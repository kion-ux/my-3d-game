// 六花・天蓋の共通部。結晶の座標（芯=0 先=1）を、枝一本の片側の楔へ折り畳んで絵を引く。
uniform sampler2D Kata;      // R=盛り上がり G=生まれる時刻 B=彫り A=濃さ
uniform vec4 Mawari;         // cos, sin（いまの向き）, 大きさ（ブロック）, 育ち 0..1.02
const float TAN30 = 0.57735;
const float ROKU = 1.04719755;

// 世界の横の位置（芯から）→ 結晶の座標
vec2 kesshou(vec2 xz) {
    return vec2(Mawari.x * xz.x + Mawari.y * xz.y, -Mawari.y * xz.x + Mawari.x * xz.y) / Mawari.z;
}

// 結晶の座標での向き → 世界の横の向き
vec2 sekai(vec2 d) {
    return vec2(Mawari.x * d.x - Mawari.y * d.y, Mawari.y * d.x + Mawari.x * d.y);
}

// 楔へ折る。back は楔での向きを結晶の向きへ戻す
vec2 oru(vec2 p, out mat2 back, out float side) {
    float k = floor(atan(p.y, p.x) / ROKU + 0.5) * ROKU, c = cos(k), n = sin(k);
    vec2 q = vec2(c * p.x + n * p.y, -n * p.x + c * p.y);
    side = q.y < 0.0 ? -1.0 : 1.0;
    back = mat2(c, n, -n, c) * mat2(1.0, 0.0, 0.0, side);
    return vec2(q.x, abs(q.y));
}

vec4 hiku(vec2 q, float lod) {
    return q.x > 0.998 ? vec4(0.0) : textureLod(Kata, vec2(q.x, q.y / TAN30), lod);
}

vec4 kata(vec2 p, float lod) {
    mat2 b;
    float s;
    return hiku(oru(p, b, s), lod);
}

// 膜の虹。phase が 1 進むと一巡り
vec3 niji(float phase) {
    return 0.5 + 0.5 * cos(6.2831853 * (phase + vec3(0.0, 0.33, 0.67)));
}

float zatsu(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float mura(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(zatsu(i), zatsu(i + vec2(1, 0)), f.x), mix(zatsu(i + vec2(0, 1)), zatsu(i + vec2(1, 1)), f.x), f.y);
}
