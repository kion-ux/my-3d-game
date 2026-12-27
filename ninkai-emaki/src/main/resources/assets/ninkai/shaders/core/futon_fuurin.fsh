#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec3 vLoc;
uniform mat4 ViewProj;
uniform sampler2D Scene;
uniform sampler2DArray E;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec2 ScreenSize;
uniform vec3 SunDir;
uniform vec3 Me;        // 殻の中の座標で見た、目の位置
uniform vec4 Nari;      // 絵の番号, 鳴りの強さ, 鳴ってから, ひび 0..1
layout(location = 0) out vec4 o;

const float KUCHI = -0.74;

vec4 paint(vec3 p) {
    return texture(E, vec3(atan(p.z, p.x) / 6.2831853 + 0.5, acos(clamp(p.y, -1.0, 1.0)) / acos(KUCHI), Nari.x));
}

void main() {
    vec3 l = normalize(vLoc), d = normalize(l - Me), v = normalize(-vPos), n = normalize(vNrm);
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.44, 0.47, 0.52)); // 夜も形が読めるだけの、ほのかな明るさ
    bool front = dot(l, d) < 0.0;
    float ndv = abs(dot(n, v)), rim = 1.0 - ndv;
    // 後ろの景色。縁ほど強く曲がる
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 np = ViewProj * vec4(vPos + n * 0.25, 1.0);
    vec2 bend = np.xy / np.w * 0.5 + 0.5 - uv;
    vec3 c = texture(Scene, clamp(uv - bend * (0.10 + 0.95 * rim * rim), vec2(0.003), vec2(0.997))).rgb * vec3(0.90, 0.975, 0.975);
    float lit = 0.72 + 0.28 * max(dot(n, SunDir), 0.0);
    if (front) {
        vec3 q = l - 2.0 * dot(l, d) * d;
        if (q.y > KUCHI) {
            vec4 b = paint(q);
            c = mix(c, b.rgb * world * 0.66, b.a * 0.80);
        }
        vec4 f = paint(l);
        c = mix(c, f.rgb * world * lit, f.a * 0.94);
        // 硝子の厚み: 縁の内に淡い光、いちばん外に青墨の線
        c = mix(c, vec3(0.88, 0.97, 0.96) * world, 0.62 * smoothstep(0.50, 0.80, rim) * (1.0 - smoothstep(0.84, 0.92, rim)));
        c = mix(c, vec3(0.13, 0.27, 0.31) * world, 0.80 * smoothstep(0.86, 0.97, rim));
        // 窓の映り込みと、日の点
        vec3 r = reflect(-v, n);
        float s = max(dot(r, SunDir), 0.0);
        c = mix(c, vec3(1.0, 0.995, 0.96) * max(world, vec3(0.35)), smoothstep(0.955, 0.972, s));
        float mado = smoothstep(0.56, 0.60, dot(n, normalize(vec3(-0.5, 0.62, -0.4)))) * (1.0 - smoothstep(0.74, 0.78, dot(n, normalize(vec3(-0.5, 0.62, -0.4)))));
        c = mix(c, vec3(0.97, 1.0, 1.0) * world, 0.34 * mado);
        // 鳴ると、縁から輪の筋が走る
        float w = abs(fract(acos(clamp(l.y, -1.0, 1.0)) * 2.2 + Nari.z * 0.55) - 0.5);
        c = mix(c, vec3(1.0, 1.0, 0.94) * max(world, vec3(0.4)), Nari.y * smoothstep(0.40, 0.47, w) * 0.75);
    } else {
        // 口から見える内側
        vec4 b = paint(l);
        c = mix(c, b.rgb * world * 0.60, b.a * 0.80);
    }
    // 切り放しの口。ざらりとした白い縁
    float an = atan(l.z, l.x), lip = KUCHI + 0.055 + 0.016 * sin(an * 23.0) * sin(an * 7.0);
    c = mix(c, vec3(0.93, 1.0, 0.98) * world, smoothstep(lip + 0.012, lip - 0.012, l.y) * 0.85);
    if (Nari.w > 0.0) {
        float h = abs(sin(an * 5.0 + l.y * 9.0) + sin(an * 3.0 - l.y * 13.0) * 0.8);
        c = mix(c, vec3(1.0) * world, step(h, 0.16 * Nari.w));
    }
    o = vec4(c, 1.0);
}
