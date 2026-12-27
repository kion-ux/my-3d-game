#version 330 core
in vec3 vPos;
in vec3 vNrm;
in vec3 vLoc;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform vec2 LightOne;
uniform vec3 SunDir;
uniform vec4 Kaze;      // 時刻, ほどけ 0..1, 筆の層, 雑音の層
layout(location = 0) out vec4 o;

void main() {
    vec3 v = normalize(-vPos), n = normalize(vNrm), p = normalize(vLoc);
    float back = dot(n, v) < 0.0 ? 1.0 : 0.0;
    if (back > 0.5) n = -n;
    float an = atan(p.z, p.x) / 6.2831853, h = asin(clamp(p.y, -1.0, 1.0)) / 1.5707963, rim = 1.0 - abs(dot(n, v));
    // 縫い目: 腰の太い革紐と、腰から極へ走る八本の細い綴じ
    float koshi = 1.0 - smoothstep(0.055, 0.075, abs(h)), lune = abs(fract(an * 8.0) - 0.5) * 2.0;
    float nui = smoothstep(0.90, 0.94, lune) * step(abs(h), 0.86), toji = step(0.62, lune) * step(0.60, fract(abs(h) * 13.0)) * step(0.12, abs(h)) * step(abs(h), 0.80);
    float himo = step(0.42, fract(an * 26.0 + h * 3.2));
    // 革のかわりに、鞠を巻く風の筋
    float s = texture(Tiles, vec3(an * 3.0 + Kaze.x * 0.021 * (1.0 + 0.4 * sign(p.y)), h * 0.9 + 0.12 * sin(an * 12.566), Kaze.z)).r;
    float z = texture(Tiles, vec3(an * 2.0 - Kaze.x * 0.013, h * 1.3, Kaze.w)).g;
    float suji = s * 0.75 + z * 0.35 + 0.34 * rim * rim;
    float seam = max(koshi, max(nui, toji));
    if (seam < 0.5 && suji < 0.405 + 0.14 * back) discard;
    float toke = Kaze.y * 0.88 - 0.20 * (1.0 - abs(h)) * (1.0 - Kaze.y);
    if (toke > 0.0 && z * 0.8 + 0.30 * seam < toke) discard;
    vec3 c = mix(vec3(0.47, 0.55, 0.59), vec3(0.97, 0.94, 0.86), smoothstep(0.42, 0.74, suji));
    c = mix(c, vec3(1.0, 0.975, 0.90), max(nui, toji));
    c = mix(c, mix(vec3(0.70, 0.55, 0.36), vec3(1.0, 0.965, 0.87), himo), koshi);
    // 墨の縁
    c *= mix(1.0, 0.50, smoothstep(0.72, 0.95, rim) * (1.0 - back));
    float k = 0.60 + 0.20 * n.y + 0.34 * max(dot(n, SunDir), 0.0);
    if (back > 0.5) {
        c = mix(c, vec3(0.30, 0.38, 0.44), 0.55);
        k *= 0.70;
    }
    vec3 world = max(texture(LightMap, (LightOne + 0.5) / 16.0).rgb, vec3(0.46, 0.49, 0.54)); // 夜も形が読めるだけの、ほのかな明るさ
    o = vec4(c * k * (world * 1.02 + 0.04), 1.0);
}
