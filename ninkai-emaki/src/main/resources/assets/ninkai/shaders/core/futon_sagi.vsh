#version 330 core
// 白鷺。1羽が1インスタンス。OO=一羽の大鳥（羽ばたきの角度を術の時計からもらう） MIZU=水面に映った逆さの姿
layout(location = 0) in vec3 Pos;   // +Z が嘴、+X が右の翼
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;    // 翼の付け根からの割合, 前縁からの割合, 素材（0=体 1=翼 2=嘴 3=脚 4=目 5=早苗）, 陰
layout(location = 3) in vec4 I0;    // 位置, 大きさ
layout(location = 4) in vec4 I1;    // 向き, 仰ぎ, 傾き, 羽ばたきの位相
layout(location = 5) in vec4 I2;    // 明るさ(ブロック+空*16), 種, 翼のたたみ, 欠け
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec4 Tsubasa;   // OO: 付け根の角度, 先の角度, たたみ, しなり
uniform vec4 Kagami;    // 水面の高さ(カメラから), 中心xz(カメラから), 半径
out vec3 vPos;
out vec3 vNrm;
out vec4 vUv;
out vec2 vLight;
out float vSeed;
out float vErode;
out vec3 vLoc;

void main() {
    vec3 p = Pos, n = Nrm;
    float mat_ = Uv.z, fold = I2.z;
#ifdef OO
    float a1 = Tsubasa.x, a2 = Tsubasa.y;
    fold = Tsubasa.z;
#else
    // 打ち下ろしは速く、返しは緩い
    float ph = I1.w + 0.35 * sin(I1.w);
    float a1 = (0.10 + 0.72 * sin(ph)) * (1.0 - 0.8 * fold), a2 = (-0.10 + 0.62 * sin(ph - 1.15)) * (1.0 - 0.8 * fold);
#endif
    if (mat_ > 0.5 && mat_ < 1.5) {
        float sg = sign(p.x), x = abs(p.x), xe = 0.42, s = Uv.x;
        float in_ = min(x, xe), out_ = max(x - xe, 0.0);
#ifdef OO
        a2 += Tsubasa.w * s * s;
#endif
        // 先へ行くほど、後ろの縁が遅れてしなう
        float lag = (Uv.y - 0.3) * 0.16 * s;
        vec2 q = vec2(in_ * cos(a1) + out_ * cos(a1 + a2), in_ * sin(a1) + out_ * sin(a1 + a2));
        q.x *= 1.0 - 0.50 * fold;
        p.x = sg * q.x;
        p.y += q.y - lag * a1;
        p.z -= fold * (0.10 + 0.62 * s) * smoothstep(0.0, 0.4, s);
        float t = x > xe ? a1 + a2 : a1;
        n = normalize(vec3(-sg * sin(t), cos(t), 0.18 * (Uv.y - 0.3)));
    }
#ifndef OO
    if (mat_ > 2.5 && mat_ < 3.5) p.yz = mix(p.yz, vec2(-0.01, -0.34), smoothstep(0.1, 0.4, fold));    // 大鳥の羽になった鷺は脚をしまう
#endif
    if (mat_ > 4.5) p.x += 0.10 * Uv.x * sin(I1.w) * Pos.y; // 早苗のそよぎ
    vLoc = p;
    float cy = cos(I1.x), sy = sin(I1.x), cx = cos(I1.y), sx = sin(I1.y), cz = cos(I1.z), sz = sin(I1.z);
    mat3 Rz = mat3(cz, sz, 0.0, -sz, cz, 0.0, 0.0, 0.0, 1.0), Rx = mat3(1.0, 0.0, 0.0, 0.0, cx, -sx, 0.0, sx, cx), Ry = mat3(cy, 0.0, -sy, 0.0, 1.0, 0.0, sy, 0.0, cy);
    mat3 R = Ry * Rx * Rz;
    vec3 w = I0.xyz + Off + R * p * I0.w;
    n = R * n;
#ifdef MIZU
    w.y = 2.0 * Kagami.x - w.y;
    n.y = -n.y;
#endif
    vPos = w;
    vNrm = n;
    vUv = Uv;
    vSeed = I2.y;
    vErode = I2.w;
    vLight = vec2(floor(mod(I2.x, 16.0)), floor(I2.x / 16.0));
    gl_Position = ViewProj * vec4(w, 1.0);
}
