#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec4 vUv;
uniform sampler2DArray E;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec3 SunDir;
uniform vec4 Kami;      // 紙の番号, 刃の冴え 0..1, ほどけ 0..1, 雑音の層
uniform vec3 Iro;
layout(location = 0) out vec4 o;

void main() {
    vec3 n = normalize(vNrm), v = normalize(-vPos), c;
    float back = dot(n, v) < 0.0 ? 1.0 : 0.0;
    if (back > 0.5) n = -n;
    if (vUv.z < 0.5) {
        c = texture(E, vec3(back > 0.5 ? 1.0 - vUv.x : vUv.x, vUv.y, Kami.x)).rgb;
        if (back > 0.5) c = mix(c, vec3(0.95, 0.92, 0.84), 0.45);
        // 刃になる間、縁が白く冴える
        float e = abs(vUv.x - 0.5) * 2.0;
        c = mix(c, vec3(1.0, 0.995, 0.95), Kami.y * smoothstep(0.62, 0.80, e));
        c = mix(c, vec3(0.12, 0.22, 0.26), Kami.y * smoothstep(0.92, 0.98, e) * 0.8);
        if (Kami.z > 0.0 && texture(Tiles, vec3(vUv.x * 0.4, vUv.y * 0.9, Kami.w)).g < Kami.z * 1.1) discard;
    } else {
        if (Kami.z > 0.0) discard;
        c = vUv.z < 1.5 ? vec3(0.86, 0.80, 0.68) : mix(Iro, vec3(1.0), 0.25 + 0.6 * smoothstep(0.86, 0.93, dot(n, normalize(SunDir + v))));
    }
    float l = dot(n, SunDir), k = 0.62 + 0.12 * n.y + 0.30 * abs(l);
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.42, 0.44, 0.47)); // 夜も形が読めるだけの、ほのかな明るさ
    o = vec4(c * k * (world * 1.04 + 0.04), 1.0);
}
