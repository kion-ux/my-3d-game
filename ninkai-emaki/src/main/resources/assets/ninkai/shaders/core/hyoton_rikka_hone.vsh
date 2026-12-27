#version 330 core
// 六花の骨。稜の立った氷の棒を、生まれる順に先へ伸ばす。12 個（六本×左右）を一度に並べる
layout(location = 0) in vec4 Ab;    // 始まり, 終わり（結晶の座標）
layout(location = 1) in vec4 Haba;  // 始まりの幅, 終わりの幅, 厚み, 種
layout(location = 2) in vec4 Toki;  // 生まれる時刻 始まり・終わり, 横 -1..1, 沿い 0..1
layout(location = 3) in float Tate; // 上下 -1..1
uniform mat4 ViewProj;
uniform vec3 Shin, Jx, Jy, Jz;
uniform vec4 Mawari;
uniform vec4 Hone;                  // 太さの倍率, 厚みの倍率, 鳴ってからの tick
out vec3 vPos;
out vec4 vIn;                       // 横, 芯からの遠さ, 種, 生まれてから

void main() {
    float t = Mawari.w, g = clamp((t - Toki.x) / max(Toki.y - Toki.x, 1e-4), 0.0, 1.0), u = min(Toki.w, g);
    vec2 d = normalize(Ab.zw - Ab.xy), q = mix(Ab.xy, Ab.zw, u);
    float age = t - mix(Toki.x, Toki.y, u), fat = 0.30 + 0.70 * smoothstep(0.0, 0.10, age);
    if (g <= 0.0) fat = 0.0;
    float w = mix(Haba.x, Haba.y, u) * fat * Hone.x;
    // 継ぎ目が開かないよう、棒の端を幅のぶんだけ重ねる
    q += d * (Toki.w * 2.0 - 1.0) * w * 0.35 + vec2(-d.y, d.x) * Toki.z * w;
    if (gl_InstanceID >= 6) q.y = -q.y;
    float a = float(gl_InstanceID % 6) * 1.04719755, c = cos(a), n = sin(a);
    q = vec2(c * q.x - n * q.y, n * q.x + c * q.y);
    vPos = Shin + (Jx * q.x + Jz * q.y + Jy * Tate * Haba.z * fat * Hone.y) * Mawari.z;
    if (Hone.z > 0.0) {
        float h = fract(Haba.w * 0.137 + float(gl_InstanceID) * 0.31), o = 1.0 - exp(-max(0.0, Hone.z - length(q) * 3.0) * 0.13);
        vPos += Jy * o * (0.5 + 3.4 * h) + normalize(Jx * q.x + Jz * q.y) * o * (0.6 + 1.8 * h);
    }
    vIn = vec4(Toki.z, length(q), Haba.w + float(gl_InstanceID) * 7.0, age);
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
