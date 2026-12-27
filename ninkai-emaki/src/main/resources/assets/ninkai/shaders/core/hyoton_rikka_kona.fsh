#version 330 core
in vec2 vSumi;
in vec4 vCol;
layout(location = 0) out vec4 o;

void main() {
    // 六方へ細く伸びる、小さな瞬き
    float r = length(vSumi), a = atan(vSumi.y, vSumi.x), k = abs(cos(a * 3.0));
    float shin = smoothstep(0.34, 0.05, r), suji = smoothstep(1.0, 0.0, r) * pow(k, 14.0) * 0.7;
    float v = shin + suji * (1.0 - r);
    if (v < 0.01) discard;
    o = vec4(vCol.rgb * v + vec3(shin * shin * 0.5) * vCol.rgb, 1.0);
}
