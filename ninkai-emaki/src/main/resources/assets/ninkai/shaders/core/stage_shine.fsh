#version 330 core
// 体に当たる術の光。面の向きで染め、光の側の輪郭だけを細く光らせ、影の側を沈める。out = 足す色 + 元の色 × a
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform mat4 InvViewProj;
uniform sampler2D Depth;
uniform sampler2D Mask;
uniform sampler2D SceneColor;
uniform vec4 Pos[4];   // カメラからの位置, 届く距離
uniform vec4 Col[4];   // 色 × 強さ, 影の沈み
uniform int Count;
uniform vec3 Right;
uniform vec3 Up;
uniform vec3 Fwd;
uniform float Focal;   // 1ブロック先の1ブロックが何画素か
layout(location = 0) out vec4 o;

vec3 at(ivec2 p) {
    p = clamp(p, ivec2(0), ivec2(ScreenSize) - 1);
    return rebuildPos(InvViewProj, (vec2(p) + 0.5) / ScreenSize, texelFetch(Depth, p, 0).r);
}
vec2 maskAt(ivec2 p) { return texelFetch(Mask, clamp(p, ivec2(0), ivec2(ScreenSize) - 1), 0).rg; }

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec2 m = maskAt(px);
    if (m.r + m.g < 0.5) discard;
    vec3 p = at(px);
    vec3 l = p - at(px - ivec2(1, 0)), r = at(px + ivec2(1, 0)) - p;
    vec3 b = p - at(px - ivec2(0, 1)), u = at(px + ivec2(0, 1)) - p;
    vec3 n = normalize(cross(dot(l, l) < dot(r, r) ? l : r, dot(b, b) < dot(u, u) ? b : u));
    float dist = max(dot(p, Fwd), 0.1);
    // 輪郭: 外側（体の無い所か、ずっと奥）がある向き
    float w = clamp(Focal * 0.050 / dist, 1.0, 7.0);
    vec2 dirs[8] = vec2[8](vec2(1, 0), vec2(-1, 0), vec2(0, 1), vec2(0, -1), vec2(0.7, 0.7), vec2(-0.7, 0.7), vec2(0.7, -0.7), vec2(-0.7, -0.7));
    float edge[8];
    for (int i = 0; i < 8; i++) {
        ivec2 q = px + ivec2(round(dirs[i] * w));
        vec2 mq = maskAt(q);
        float gap = mq.r + mq.g < 0.5 ? 1.0 : 0.0;
        float dq = dot(at(q), Fwd);
        // 自分の体どうしの段差（腕と胴）にも細い光を入れる
        edge[i] = max(gap, smoothstep(0.10, 0.35, dq - dist)) * step(dist - 0.05, dq + gap * 1e6);
    }
    vec3 scene = texelFetch(SceneColor, px, 0).rgb;
    float mx = max(max(scene.r, scene.g), max(scene.b, 0.004));
    vec3 albedo = scene / mx * pow(mx, 0.55);
    vec3 add = vec3(0.0);
    float keep = 1.0;
    for (int k = 0; k < Count; k++) {
        vec3 d = Pos[k].xyz - p;
        float len = length(d), q = len / Pos[k].w;
        if (q >= 1.0) continue;
        vec3 L = d / max(len, 1e-3);
        float att = (1.0 - q) * (1.0 - q);
        att = att / (att + 0.12) * 1.1;
        vec2 l2 = vec2(dot(L, Right), dot(L, Up));
        float back = max(dot(L, Fwd), 0.0);
        float rim = 0.0;
        for (int i = 0; i < 8; i++) rim = max(rim, edge[i] * clamp(dot(dirs[i], l2) * 1.15 + back * 0.45, 0.0, 1.0));
        float face = max(dot(n, L), 0.0);
        add += Col[k].rgb * att * (rim * (0.75 + 0.35 * back) + albedo * face * 0.55);
        keep *= 1.0 - Col[k].a * att * (1.0 - face) * (1.0 - rim);
    }
    o = vec4(add * (1.0 - scene * 0.55), keep);
}
