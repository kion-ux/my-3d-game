#version 330 core
// 葉と花。絵の濃淡と光の当たりを足して、季節の色階段から色を引く。
#moj_import <ninkai:mokuton_mori.glsl>
in vec3 rel;
in vec3 nrm;
in vec2 uv;
flat in vec4 kind;
in float high;
layout(location = 0) out vec4 o;

vec3 three(vec3 a, vec3 b, vec3 c, float t) { return t < 0.5 ? mix(a, b, t * 2.0) : mix(b, c, t * 2.0 - 1.0); }

void main() {
    vec4 b = texture(Skin, uv);
    if (b.a < 0.35 || b.b < kind.w) discard;
#ifdef SHADE
    // 光は葉を透ける。影の地図では房を間引く
    if (fract(kind.y * 57.0) < 0.38) discard;
    o = vec4(1.0);
#else
    vec3 n = normalize(nrm), v = normalize(rel);
    float shadow = sunlit(rel, n * 2.0), lit = mix(0.30, 1.0, shadow);
    float d = clamp(dot(n, SunDir) * 0.62 + 0.38, 0.0, 1.0) * lit;
    float up = n.y * 0.5 + 0.5;
    float t = clamp(b.r * 0.62 + d * 0.42 + up * 0.16 - 0.14 + (kind.y - 0.5) * 0.12, 0.0, 1.0);
    float k = kind.x, h = clamp(kind.z + (kind.y - 0.5) * 0.35, 0.0, 1.0);
    vec3 c;
    if (k < 0.5) c = three(vec3(0.76, 0.36, 0.50), vec3(0.97, 0.70, 0.79), vec3(1.0, 0.95, 0.96), t);
    else if (k < 1.5) c = three(vec3(0.04, 0.15, 0.09), mix(vec3(0.13, 0.42, 0.16), vec3(0.24, 0.48, 0.12), h), vec3(0.70, 0.86, 0.30), t);
    else if (k < 3.5) {
        vec3 red = three(vec3(0.34, 0.03, 0.07), vec3(0.84, 0.16, 0.08), vec3(1.0, 0.62, 0.24), t);
        vec3 gold = three(vec3(0.50, 0.17, 0.03), vec3(0.95, 0.52, 0.08), vec3(1.0, 0.88, 0.40), t);
        c = mix(red, gold, smoothstep(0.35, 0.75, h));
    } else if (k < 4.5) c = three(vec3(0.05, 0.20, 0.12), vec3(0.22, 0.50, 0.24), vec3(0.72, 0.88, 0.50), t);
    else if (k < 5.5) c = three(vec3(0.86, 0.22, 0.46), vec3(1.0, 0.56, 0.70), vec3(1.0, 0.96, 0.94), b.r);
    else if (k < 6.5) c = three(vec3(0.05, 0.22, 0.08), vec3(0.28, 0.56, 0.16), vec3(0.82, 0.93, 0.46), t);
    else c = three(vec3(0.12, 0.34, 0.08), vec3(0.42, 0.72, 0.18), vec3(0.88, 0.98, 0.52), t);
    vec3 l = mix(LandCol, SkyCol, up) * 0.95 + SunCol * (0.25 + 0.75 * d) * mix(0.35, 1.0, lit);
    vec3 col = c * l;
    // 透ける光: 日を背にした葉は内から灯る
    float through = (0.16 + 0.84 * pow(max(dot(v, SunDir), 0.0), 2.0)) * lit;
    col += c * c * SunCol * through * 0.95;
    o = vec4(mist(col, rel), 1.0);
#endif
}
