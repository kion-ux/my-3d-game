#version 330 core
// 六花の骨: 面ごとに後ろの景色を曲げる硝子の棒。稜は白く、面は青から虹へ移る
#moj_import <ninkai:hyoton_rikka.glsl>
in vec3 vPos;
in vec4 vIn;
uniform mat4 ViewProj;
uniform sampler2D Scene;
uniform vec2 ScreenSize;
uniform vec3 Shin, Hi;
uniform vec4 Ware, Hikari;
layout(location = 0) out vec4 o;

void main() {
    if (vIn.y * Mawari.z < Ware.z) discard;
    vec3 v = normalize(-vPos), n = normalize(cross(dFdx(vPos), dFdy(vPos)));
    if (dot(n, v) < 0.0) n = -n;
    float ndv = clamp(dot(n, v), 0.0, 1.0), akari = Ware.w;
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec4 np = ViewProj * vec4(vPos - n * min(0.55, Mawari.z * 0.2), 1.0);
    vec2 bend = clamp((np.xy / max(np.w, 0.05) * 0.5 + 0.5 - uv) * 1.6, -0.10, 0.10);
    vec3 c;
    c.r = texture(Scene, clamp(uv + bend * 0.92, 0.002, 0.998)).r;
    c.g = texture(Scene, clamp(uv + bend, 0.002, 0.998)).g;
    c.b = texture(Scene, clamp(uv + bend * 1.08, 0.002, 0.998)).b;
    float lam = dot(n, Hi), tou = max(dot(-v, Hi), 0.0), kagami = max(dot(reflect(-v, n), Hi), 0.0);
    vec3 ao = mix(vec3(0.10, 0.30, 0.56), vec3(0.86, 0.965, 1.0), smoothstep(-0.7, 0.9, lam + 0.35 * tou));
    c = mix(mix(c, dot(c, vec3(0.30, 0.55, 0.15)) * vec3(0.62, 1.00, 1.34), 0.45) * vec3(0.78, 0.92, 1.0), ao * akari, 0.52);
    float phase = dot(n, vec3(0.9, 1.7, 0.6)) + vIn.y * 1.6 + vIn.z * 0.013 + 0.012 * Hikari.w;
    c += (niji(phase) - 0.36) * (0.07 + 0.30 * max(smoothstep(0.40, 1.0, tou), 0.6 * smoothstep(0.80, 1.0, kagami))) * Hikari.x * akari;
    // 稜と、下の縁の白い線
    float ryou = 1.0 - smoothstep(0.03, 0.03 + max(fwidth(vIn.x) * 1.5, 0.05), abs(vIn.x)), fuchi = smoothstep(0.86 - fwidth(vIn.x), 0.97, abs(vIn.x));
    c = mix(c, vec3(0.97, 0.995, 1.0) * akari, clamp(max(ryou * 0.85, fuchi * 0.70) + pow(1.0 - ndv, 3.0) * 0.45, 0.0, 1.0));
    c += pow(kagami, 60.0) * vec3(1.0, 0.98, 0.93) * 1.4;
    c += vec3(0.62, 0.90, 1.0) * exp(-max(vIn.w, 0.0) * 30.0) * Hikari.y * 1.4;
    if (Ware.x > 0.0) c += vec3(0.8, 0.95, 1.0) * exp(-abs(Ware.x - vIn.y) * 60.0) * 0.6 * step(vIn.y, Ware.x + 0.05);
    if (Ware.x > 0.0 && vIn.y < Ware.x) {
        float k = vIn.y * 24.0 + 0.45 * vIn.x * sin(vIn.z * 3.1) + 0.3 * mura(vPos.xz * 3.0 + vIn.z), d = abs(fract(k) - 0.5);
        c = mix(c, vec3(1.0), smoothstep(0.055, 0.02, d) * 0.9 * step(0.35, zatsu(vec2(floor(k), vIn.z))));
    }
    if (Ware.y > 0.0) {
        float jun = 0.6 * zatsu(floor(vPos.xz * 23.0 + vec2(vIn.z, vPos.y * 27.0))) + 0.4 * fract(vIn.z * 0.137), z = Ware.y * 2.0 - jun;
        if (z > 0.16) discard;
        c = mix(c, vec3(1.0), smoothstep(-0.30, 0.02, z));
    }
    o = vec4(c, 1.0);
}
