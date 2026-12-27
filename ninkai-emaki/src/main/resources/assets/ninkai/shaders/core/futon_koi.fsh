#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec4 vUv;
uniform sampler2DArray Nuno;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec3 SunDir;
uniform vec4 Kieru;     // ほつれ 0..1, 柄の番号, 雑音の層, 開き始め（この割合より後ろは、まだ布が無い）
uniform vec3 Iro;
layout(location = 0) out vec4 o;

void main() {
    vec3 v = normalize(-vPos), n = normalize(vNrm);
    float back = dot(n, v) < 0.0 ? 1.0 : 0.0;
    if (back > 0.5) n = -n;
    float u = vUv.x;
    vec3 c;
    if (vUv.z > 1.5) c = mix(vec3(0.42, 0.27, 0.12), vec3(0.90, 0.72, 0.42), 0.5 + 0.5 * n.y);
    else {
        vec4 t = texture(Nuno, vec3(u, vUv.y, Kieru.y));
        if (vUv.z > 0.5) {
            // 鰭の布: 白い筋と、縁へ抜ける染め
            float s = vUv.w, ray = abs(fract(u * 46.0) - 0.5);
            if (s > 0.94 - 0.16 * abs(fract(u * 23.0) - 0.5)) discard;
            c = mix(Iro, vec3(0.96, 0.92, 0.82), max(smoothstep(0.40, 0.46, ray), smoothstep(0.80, 0.86, s)) * 0.85) * (0.75 + 0.35 * s);
        } else {
            if (t.a < 0.5) discard;
            c = t.rgb;
        }
    }
    // ほどける: 尾から、たて糸を残してほつれていく
    float th = texture(Tiles, vec3(vUv.y * 3.0 + 0.2 * u, u * 0.35, Kieru.z)).b;
    if (Kieru.x > 0.0) {
        float w = Kieru.x * 1.5 - (1.0 - u) * 0.5, ito = fract(vUv.y * 46.0);
        if (w > th * 0.9 + (ito < 0.35 ? 0.22 : 0.0)) discard;
        c = mix(c, vec3(1.0, 0.98, 0.90), 0.6 * smoothstep(0.10, 0.0, th * 0.9 + (ito < 0.35 ? 0.22 : 0.0) - w));
    }
    if (u > Kieru.w && vUv.z < 1.5) discard;
    // 薄い木綿: 日の当たる側と、裏から透ける側
    float l = dot(n, SunDir), k = 0.56 + 0.18 * n.y + 0.36 * max(l, 0.0) + 0.30 * max(-l, 0.0);
    if (back > 0.5 && vUv.z < 0.5) {
        c = mix(vec3(dot(c, vec3(0.35, 0.5, 0.15))), c, 0.75) * vec3(1.0, 0.94, 0.84);
        k *= 0.62;
    }
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.40, 0.42, 0.46)); // 夜も形が読めるだけの、ほのかな明るさ
    o = vec4(c * k * (world * 1.02 + 0.03), 1.0);
}
