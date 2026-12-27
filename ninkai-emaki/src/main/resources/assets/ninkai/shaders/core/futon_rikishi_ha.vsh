#version 330 core
// 見えずの力士に貼りつく葉。体は芯の棒 18 本。葉は棒のまわりを風に流れ、輪郭の所でだけ姿を見せる
layout(location = 0) in vec3 Pos;   // 葉の形 x=幅 y=長さ z=反り
layout(location = 1) in vec3 Nrm;
layout(location = 2) in vec4 Uv;
layout(location = 3) in vec4 I0;    // 棒の番号, 棒に沿う割合, まわりの角度, 浮き
layout(location = 4) in vec4 I1;    // 大きさ, 絵, 位相, 種
layout(location = 5) in vec4 I2;    // 寄ってくる元の角度, 高さ, いつも見えるか, 色
uniform mat4 ViewProj;
uniform vec3 Off;
uniform vec4 A[18];     // 棒の根元と太さ
uniform vec4 B[18];
uniform vec4 Yose;      // 集まり具合, ほどけてからの tick, 叩かれた強さ, 地面の高さ（原点から）
uniform vec4 Mae;       // 進む向き xz, 大きさ, 明るさ
uniform float Time;
out vec3 vPos;
out vec3 vNrm;
out vec2 vUv;
out float vTile;
out float vIro;
out float vSeed;
out float vKie;

float sdf(vec3 p, int skip) {
    float d = 9.0;
    for (int i = 0; i < 18; i++) {
        if (i == skip) continue;
        vec3 pa = p - A[i].xyz, ba = B[i].xyz - A[i].xyz;
        float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-4), 0.0, 1.0);
        d = min(d, length(pa - ba * h) - mix(A[i].w, B[i].w, h));
    }
    return d;
}

void main() {
    int i = int(I0.x);
    vec4 a = A[i], b = B[i];
    vec3 ax = b.xyz - a.xyz;
    float len = max(length(ax), 1e-3);
    ax /= len;
    vec3 ref = abs(ax.y) < 0.8 ? vec3(0.0, 1.0, 0.0) : vec3(Mae.y, 0.0, -Mae.x), u = normalize(cross(ref, ax)), v = cross(ax, u);
    // 棒の端は丸い。割合を、端の丸みまで含めた道のりで測る
    float ea = a.w * 1.45, eb = b.w * 1.45, s = fract(I0.y + 0.0016 * Time * (I1.w - 0.35)) * (ea + len + eb) - ea, th = I0.z + Time * (0.045 + 0.05 * I1.w);
    float r = mix(a.w, b.w, clamp(s / len, 0.0, 1.0)), over = s < 0.0 ? -s / a.w : max(s - len, 0.0) / b.w, sg = s < 0.0 ? -1.0 : 1.0;
    vec3 side = u * cos(th) + v * sin(th), n = normalize(side * cos(over) + ax * sg * sin(over));
    vec3 p = a.xyz + ax * clamp(s, 0.0, len) + n * (r + I0.w * Mae.z);
    float in_ = sdf(p, i);
    vec3 view = normalize(p + Off);
    float ndv = abs(dot(n, view));
    // 縁ほど濃い。踏み込みや突きの一瞬は、風が乱れて全身がのぞく
    float rim = 1.0 - smoothstep(0.34 + 0.42 * Yose.z, 0.64 + 0.36 * Yose.z, ndv);
    float show = max(rim, I2.z) * smoothstep(-0.10, -0.03, in_);
    // 集まる: 足もとを巡っていた葉が、巻き上がって体になる
    float g = clamp(Yose.x * 1.7 - 0.7 * I1.w, 0.0, 1.0);
    g = g * g * (3.0 - 2.0 * g);
    float fa = I2.x + Time * 0.16 * (1.3 - g), fr = (2.6 + 3.2 * I1.w) * Mae.z;
    vec3 far = vec3(cos(fa) * fr, Yose.w + 0.2 + I2.y * 2.4, sin(fa) * fr);
    show = mix(0.8 * smoothstep(0.0, 0.12, Yose.x), show, g);
    p = mix(far, p, g);
    // 風の向きに寝かせ、裏表をひらひらさせる
    vec3 e1 = normalize(cross(ax, n) + 0.25 * ax * sin(I1.z));
    float fl = 0.55 * sin(Time * 0.7 + I1.z * 6.0) + 0.35;
    vec3 e2 = cross(n, e1), up = normalize(n * cos(fl) + e2 * sin(fl));
    e2 = cross(up, e1);
    vKie = 0.0;
    if (Yose.y > 0.0) {
        // ほどける: 風が抜けて、上から順に落ちる
        float w = max(Yose.y - 7.0 * (1.0 - clamp((p.y - Yose.w) / (7.0 * Mae.z), 0.0, 1.0)) - 3.0 * I1.w, 0.0);
        show = mix(show, 0.75, smoothstep(0.0, 3.0, w) * step(-0.12, in_));
        float drop = 0.020 * w * w / (1.0 + 0.045 * w), y0 = p.y;
        p += n * 0.06 * w * vec3(1.0, 0.2, 1.0) + e1 * 0.35 * sin(w * 0.35 + I1.z);
        p.y = max(y0 - drop, Yose.w + 0.03 + 0.03 * I1.w);
        float land = smoothstep(0.5, 0.0, p.y - Yose.w);
        up = normalize(mix(up, vec3(0.1 * sin(I1.z), 1.0, 0.1 * cos(I1.z)), land));
        e2 = normalize(cross(up, e1));
        e1 = cross(e2, up);
        vKie = smoothstep(26.0, 44.0, Yose.y + 8.0 * I1.w);
    }
    // 目のすぐ前を舞う葉は、小さくして景色をふさがない
    show *= smoothstep(0.7, 3.4, length(p + Off));
    float size = I1.x * Mae.z * show;
    vec3 q = (e1 * Pos.y + e2 * Pos.x + up * Pos.z) * size;
    vPos = p + Off + q;
    vNrm = normalize(e1 * Nrm.y + e2 * Nrm.x + up * Nrm.z);
    vUv = Uv.xy;
    vTile = I1.y;
    vIro = I2.w;
    vSeed = I1.w;
    gl_Position = show < 0.05 ? vec4(2.0, 2.0, 2.0, 1.0) : ViewProj * vec4(vPos, 1.0);
}
