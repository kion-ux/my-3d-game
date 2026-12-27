#version 330 core
// 風鞠。胴のくびれた鹿革の鞠の形（丸を二つ、腰で縫い合わせた形）
layout(location = 0) in vec3 Pos;   // 中心から見た向き
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
uniform mat4 ViewProj;
uniform vec3 Off;
uniform mat4 Muki;      // 回転・つぶれ・大きさ
out vec3 vPos;
out vec3 vNrm;
out vec3 vLoc;

vec3 mari(vec3 d) {
    float w = exp(-d.y * d.y / 0.012);
    return d * (1.0 - 0.17 * w) * vec3(1.0, 0.90, 1.0);
}

void main() {
    vec3 a = normalize(abs(Pos.y) > 0.99 ? vec3(1.0, 0.0, 0.0) : cross(vec3(0.0, 1.0, 0.0), Pos)), b = cross(Pos, a);
    vec3 p = mari(Pos), n = cross(mari(normalize(Pos + a * 0.02)) - mari(normalize(Pos - a * 0.02)), mari(normalize(Pos + b * 0.02)) - mari(normalize(Pos - b * 0.02)));
    if (dot(n, Pos) < 0.0) n = -n;
    vPos = (Muki * vec4(p, 1.0)).xyz + Off;
    vNrm = normalize(transpose(inverse(mat3(Muki))) * n);
    vLoc = Pos;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
