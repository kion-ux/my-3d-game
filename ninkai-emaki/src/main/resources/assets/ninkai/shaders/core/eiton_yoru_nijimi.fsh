#version 330 core
// 型紙をぼかす。R=濃さ G=濃さ×距離。Way が 0 の時は 1/4 へ縮めるだけ
in vec2 uv;
uniform sampler2D Src;
uniform vec2 Way;
layout(location = 0) out vec4 o;
void main() {
    if (Way.x == 0.0 && Way.y == 0.0) {
        vec2 px = 1.0 / vec2(textureSize(Src, 0));
        vec2 s = vec2(0.0);
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            vec2 m = textureLod(Src, uv + (vec2(i, j) - 1.5) * px, 0.0).rg;
            s += vec2(m.r, m.r * m.g);
        }
        o = vec4(s / 16.0, 0.0, 1.0);
        return;
    }
    const float W[6] = float[6](0.1964, 0.1747, 0.1210, 0.0656, 0.0278, 0.0092);
    vec2 s = textureLod(Src, uv, 0.0).rg * W[0];
    for (int i = 1; i < 6; i++) s += (textureLod(Src, uv + Way * float(i), 0.0).rg + textureLod(Src, uv - Way * float(i), 0.0).rg) * W[i];
    o = vec4(s, 0.0, 1.0);
}
