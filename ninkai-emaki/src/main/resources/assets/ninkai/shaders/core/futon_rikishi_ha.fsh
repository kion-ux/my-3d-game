#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec2 vUv;
in float vTile;
in float vIro;
in float vSeed;
in float vKie;
uniform sampler2DArray Ha;
uniform sampler2D LightMap;
uniform vec4 Mae;
uniform vec4 Iro[5];    // 葉の色。最後は砂
uniform vec2 LightOne;
layout(location = 0) out vec4 o;

void main() {
    vec4 t = texture(Ha, vec3(vUv, vTile));
    if (t.a < 0.45) discard;
    if (vKie > 0.0 && fract(sin(dot(floor(vUv * 9.0), vec2(12.9, 78.2)) + vSeed * 40.0) * 43758.5) < vKie) discard;
    vec3 n = normalize(gl_FrontFacing ? vNrm : -vNrm), base = Iro[int(vIro)].rgb;
    float k = clamp(t.r * (0.66 + 0.34 * n.y) + 0.10 + (gl_FrontFacing ? 0.0 : 0.10), 0.0, 1.0);
    vec3 c = k < 0.5 ? mix(base * vec3(0.30, 0.34, 0.42), base, k * 2.0) : mix(base, mix(base, vec3(1.0, 0.97, 0.82), 0.62), k * 2.0 - 1.0);
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.40, 0.42, 0.42)); // 夜も形が読めるだけの、ほのかな明るさ
    o = vec4(c * (world * 0.96 + 0.05), 1.0);
}
