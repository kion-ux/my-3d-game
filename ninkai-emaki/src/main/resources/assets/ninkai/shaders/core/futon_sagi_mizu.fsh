#version 330 core
// 朝の水田の水面。空を映し、鷺の立った所から波紋が広がる
in vec3 vPos;
in vec3 vLoc;
in vec4 vUv;
uniform sampler2DArray Tiles;
uniform sampler2D LightMap;
uniform sampler2D Scene;
uniform mat4 ViewProj;
uniform vec4 Layers;
uniform vec4 Mon[24];   // 波紋: x, z, 生まれてからの tick, 強さ
uniform vec4 Hirogari;  // 広がり 0..1, 消え 0..1, 半径, 羽ばたきの風(輪の半径)
uniform vec3 Ten;       // 天の色
uniform vec3 Chi;       // 地平の色
uniform vec3 SunDir;
uniform float Time;
uniform vec2 LightOne;
layout(location = 0) out vec4 o;

float tex(vec2 p, float l) { return texture(Tiles, vec3(p, l)).b; }

void main() {
    vec2 q = vLoc.xz;
    float r = length(q) / Hirogari.z, e = tex(q * 0.045, Layers.x);
    // 中心から地をぬらして広がり、最後は縁から地に吸われる
    float reach = Hirogari.x * 1.08;
    if (r > (0.80 + 0.20 * e) || r > reach - 0.10 * e) discard;
    if (vUv.z > 0.35 + 0.5 * e) discard;
    if (Hirogari.y > 0.0 && tex(q * 0.07 + 0.3, Layers.x) < Hirogari.y * 1.1 - 0.35 * (1.0 - r)) discard;
    vec2 g = vec2(0.0);
    float crest = 0.0;
    for (int i = 0; i < 24; i++) {
        float a = Mon[i].z;
        if (a <= 0.0 || Mon[i].w <= 0.0) continue;
        vec2 d = q - Mon[i].xy;
        float l = length(d) + 0.001, w = l - a * 0.17;
        float k = Mon[i].w * exp(-a * 0.045) * exp(-w * w * 5.0) * step(l, a * 0.17 + 0.6);
        g += d / l * cos(w * 11.0) * k;
        crest += k * max(cos(w * 11.0), 0.0);
    }
    // 風の下では、水が輪になって逃げる
    float ring = exp(-pow((length(q) - Hirogari.w) * 0.8, 2.0)) * step(0.01, Hirogari.w);
    vec2 s1 = q * vec2(0.13, 0.22) + Time * vec2(0.0011, 0.0006), s2 = q.yx * vec2(0.31, 0.19) - Time * 0.0009;
    float n1 = tex(s1, Layers.x), n2 = tex(s2, Layers.x);
    g += 0.10 * vec2(n1 - 0.5, n2 - 0.5) + ring * normalize(q + 0.001) * 0.9;
    vec3 v = normalize(-vPos), n = normalize(vec3(-g.x * 0.55, 1.0, -g.y * 0.55));
    vec3 ref = reflect(-v, n);
    float h = clamp(ref.y, 0.0, 1.0), fr = 0.20 + 0.80 * pow(1.0 - max(dot(n, v), 0.0), 3.0);
    vec3 sky = mix(Chi, Ten, smoothstep(0.02, 0.75, h));
    // 遠くの景色も薄く映る（画面の写しを上下に折り返して読む）
    vec4 cp = ViewProj * vec4(vPos + ref * 26.0, 1.0);
    vec2 uv = cp.xy / max(cp.w, 0.01) * 0.5 + 0.5;
    float ok = step(0.01, cp.w) * smoothstep(0.0, 0.06, uv.y) * smoothstep(1.0, 0.86, uv.y) * smoothstep(0.0, 0.08, uv.x) * smoothstep(1.0, 0.92, uv.x);
    vec3 far = textureLod(Scene, clamp(uv, 0.0, 1.0), 0.0).rgb;
    sky = mix(sky, far, ok * 0.62);
    vec3 mud = mix(vec3(0.10, 0.13, 0.13), vec3(0.24, 0.26, 0.20), tex(q * 0.21, Layers.y));
    vec3 c = mix(mud, sky, clamp(fr + 0.22, 0.0, 0.94));
    c += (Chi * 0.9 + 0.1) * smoothstep(0.35, 0.95, crest) * 0.50;
    c += vec3(1.0, 0.95, 0.82) * pow(max(dot(ref, SunDir), 0.0), 180.0) * 0.9;
    // 岸の線
    float rim = smoothstep(0.05, 0.0, abs((0.80 + 0.20 * e) - r - 0.03));
    c = mix(c, Chi, 0.34 * rim + 0.30 * ring);
    vec3 world = texture(LightMap, (LightOne + 0.5) / 16.0).rgb;
    c *= world * 1.02;
    o = vec4(c, 1.0);
}
