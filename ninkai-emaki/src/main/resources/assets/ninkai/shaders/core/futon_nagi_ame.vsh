#version 330 core
// 宙に止まる雨粒（向こうの景色が逆さに映る）と、HA=止まった紅葉。斬られると同じ高さで二つに分かれ、風が帰ると横へ飛ぶ
layout(location = 0) in vec3 Pos;
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
layout(location = 3) in vec4 I0;    // 中心, 大きさ
layout(location = 4) in vec4 I1;    // 種, 落ちる速さ, 下端の高さ, 落ちる区間の長さ（0=落ちない主役）
layout(location = 5) in vec4 I2;    // 明るさ, 現れる時, -, -
uniform mat4 ViewProj;
uniform vec3 Off;
uniform float Fall;     // これまでに落ちた長さ
uniform float Nobi;     // 0=玉 1=雨の筋
uniform vec4 Kiri;      // 斬り口の高さ, 斬られてからの tick(負=まだ), 風が帰ってからの tick(負=まだ), 二つの隙間
uniform vec4 Wind;
uniform float Birth;
out vec2 vQ;
out vec3 vPos;
out vec2 vMid;      // 画面の上での中心
out float vSeed;
out float vGap;
out vec2 vLight;
out vec3 vNrm;
out float vSize;

mat3 spin(vec3 a, float t) {
    float c = cos(t), s = sin(t), k = 1.0 - c;
    return mat3(c + a.x * a.x * k, a.y * a.x * k + a.z * s, a.z * a.x * k - a.y * s, a.x * a.y * k - a.z * s, c + a.y * a.y * k, a.z * a.y * k + a.x * s, a.x * a.z * k + a.y * s, a.y * a.z * k - a.x * s, c + a.z * a.z * k);
}

void main() {
    float seed = I1.x, r = I0.w, span = I1.w;
    vec3 c = I0.xyz;
    if (span > 0.0) c.y = I1.z + mod(I0.y - I1.z - Fall * I1.y, span);
    float show = smoothstep(I2.y, I2.y + 5.0, Birth);
    float k = max(Kiri.z, 0.0);
    vSeed = seed;
    vLight = vec2(floor(mod(I2.x, 16.0)), floor(I2.x / 16.0));
    // 斬り口の近くにいる物だけが、二つに分かれる
    float near = smoothstep(0.75, 0.30, abs(c.y - I1.z - Kiri.x + 0.05));
    if (span <= 0.0) near = 1.0;
    vGap = Kiri.y > 0.0 ? near * Kiri.w : 0.0;
    float r1 = fract(seed * 17.3), r2 = fract(seed * 41.9);
#ifdef HA
    // 風が帰れば、舞いながら飛び去る
    float e = (1.0 - exp(-k * 0.05)) / 0.05;
    c += vec3(Wind.x, 0.0, Wind.y) * e * (0.45 + 0.4 * r1) + vec3(0.0, 1.2 * sin(k * 0.12 + r2 * 6.0) * min(k * 0.05, 1.0) + 0.03 * k, 0.0);
    r *= show * (1.0 - smoothstep(40.0, 60.0, k)) * (k > 0.0 ? smoothstep(0.8, 3.0, length(c + Off)) : 1.0);
    vec3 ax = normalize(vec3(r1 - 0.5, 0.35, r2 - 0.5));
    // 主役の一枚は、面をこちらへ向けて止まる
    float an = span > 0.0 ? seed * 40.0 + Fall * 1.7 + k * 0.33 * (0.5 + r1) : I2.z + k * 0.3;
    if (span <= 0.0) ax = vec3(0.0, 1.0, 0.0);
    mat3 R = spin(ax, an);
    vec3 loc = vec3(Pos.xy * 2.0, 0.0);
    vQ = loc.xy;
    vec3 p = R * vec3(loc.x, loc.y, 0.16 * loc.x * loc.x) * r;
    vNrm = R * normalize(vec3(-0.32 * loc.x, 0.0, 1.0));
    vPos = c + p + Off;
#else
    float gone = smoothstep(0.0, 14.0, k - 4.0 * r1);
    c += vec3(Wind.x, 0.12, Wind.y) * k * (0.9 + 0.5 * r1);
    vec3 at = c + Off, eye = normalize(-at);
    float streak = max(Nobi, clamp(k * 0.4, 0.0, 1.0));
    vec3 fly = k > 0.0 ? normalize(vec3(Wind.x, 0.12, Wind.y)) : vec3(0.0, 1.0, 0.0);
    vec3 side = normalize(cross(fly, eye) + 0.0001), up = streak > 0.0 ? fly : cross(eye, side);
    vec2 q = Pos.xy * 2.0 * 1.6;
    vQ = q;
    // 遠い粒は、画面の1画素を割らない大きさまで太らせる
    r = max(r, length(at) * 0.00075) * show * (1.0 - gone);
    vPos = at + side * q.x * r * mix(1.0, 0.20, streak) + up * q.y * r * mix(1.0, 13.0, streak);
    vNrm = eye;
    // 主役の粒を除き、鼻先の粒は消す
    if (span > 0.0) vPos = mix(at, vPos, smoothstep(0.5, 1.1, length(at)));
#endif
    vSize = r;
    vec4 m = ViewProj * vec4(c + Off, 1.0);
    vMid = m.xy / max(m.w, 0.001) * 0.5 + 0.5;
    gl_Position = ViewProj * vec4(vPos, 1.0);
}
