#version 330 core
// 樹皮の頂点。生まれの順に太さが芽を吹き、先が細いまま伸びていく。
#moj_import <ninkai:mokuton_mori.glsl>
layout(location = 0) in vec3 C;
layout(location = 1) in vec3 P;
layout(location = 2) in vec3 Off;
layout(location = 3) in vec3 N;
layout(location = 4) in vec4 A;   // u, v, 生まれ, 陰
layout(location = 5) in vec4 B;   // しなり, 木の番号, 種, 高さ
uniform mat4 ViewProj;
out vec3 rel;
out vec3 nrm;
out vec3 loc;
out vec2 uv;
flat out vec4 kind;  // 種, 崩れ, 色の偏り, 伸び
out float ao;

void main() {
    int i = int(B.y + 0.5);
    vec4 t = Tree[i], f = Form[i], m = More[i];
    float age = t.w - A.z;
    // 先は針のように細く、後から太る
    float r = smoothstep(0.0, 0.09, age) * mix(0.50, 1.0, smoothstep(0.0, 0.85, age)) * f.y;
    vec3 c = mix(C, P, f.z);
    // 伸びている間は、身をよじる
    float young = 1.0 - smoothstep(0.0, 0.35, age);
    c.xz += B.x * young * vec2(sin(t.w * 31.0 + B.z * 6.0), cos(t.w * 27.0 + B.z * 9.0)) * 0.55;
    vec3 p = (c + Off * r) * f.x;
    p.y += m.x * smoothstep(0.0, 1.3, C.y);
    // 崩れる時は、上から順に土へ沈む
    p.y -= f.w * f.w * (1.0 + 5.0 * h11(B.z * 91.0));
    loc = c + Off;
    rel = t.xyz + p + sway(t.xyz - Center.xyz + p, B.x, B.z);
    nrm = N;
    uv = A.xy;
    ao = A.w;
    kind = vec4(B.z, f.w, m.y, t.w);
    gl_Position = ViewProj * vec4(rel, 1.0);
    if (r <= 0.0) gl_Position = vec4(0.0, 0.0, 2.0, 1.0);
}
