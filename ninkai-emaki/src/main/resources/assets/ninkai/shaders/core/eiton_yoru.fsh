#version 330 core
// 夜の巨人。世界に人の形の穴をあけ、その向こうに夜空を見せる。縁は宇宙から見た夜明けの空気のように薄く光り、外へは墨がにじむ。
// 地面に落ちた影も同じ窓で、奥行きから場所を起こすので、丘や塀をなぞって伸びる。
#moj_import <ninkai:fx_common.glsl>
#moj_import <ninkai:eiton_yozora.glsl>
in vec2 uv;
uniform mat4 InvViewProj;
uniform sampler2D Mask, Nijimi, SceneDepth, Kage;
uniform vec4 Ashi;     // 足元（カメラ相対）, 背丈
uniform vec4 Ake;      // 夜明けの線の高さ 0..1.4, 千切れ, 墨のにじみ, 縁の光
uniform vec4 Ne;       // 地の影の足元（カメラ相対）, 長さ
uniform vec4 Naka;     // 星の海の中にいる度合い, 手前に残す半径（胸からブロック）
uniform vec4 Muki;     // 影の伸びる向き xz, 濃さ, 足元の幅
layout(location = 0) out vec4 o;

void main() {
    vec2 px = 1.0 / ScreenSize;
    float k = max(1.0, ScreenSize.y / 720.0);
    float z = textureLod(SceneDepth, uv, 0.0).r;
    vec3 scene = rebuildPos(InvViewProj, uv, z);
    float sd = z >= 1.0 ? 1e9 : length(scene);
    vec3 d = normalize(rebuildPos(InvViewProj, uv, 0.9));
    YPX = length(fwidth(d));
    vec3 m = textureLod(Mask, uv, 0.0).rgb;
    vec2 b = textureLod(Nijimi, uv, 0.0).rg;
    vec3 col = vec3(0.0);
    float a = 0.0;
    gl_FragDepth = z;
    bool sky = false;
    vec3 night = vec3(0.0);

    // ---- 地に落ちた影
    if (Muki.z > 0.001 && z < 1.0) {
        vec3 g = scene - Ne.xyz;
        float s = dot(g.xz, Muki.xy) / Ne.w, l = dot(g.xz, vec2(-Muki.y, Muki.x)) / Ne.w;
        float wide = mix(Muki.w, 1.0, smoothstep(0.0, 0.55, s));
        vec2 q = vec2(0.5 + l * 1.6 / wide, s);
        if (s > 0.0 && s < 1.0 && q.x > 0.0 && q.x < 1.0 && abs(g.y) < 16.0) {
            float n = neb(scene.xz * 0.05, Layers.x, 2) - 0.5, f = textureLod(Kage, vec2(q.x, 1.0 - q.y), 0.0).r - 0.5 + n * 0.03;
            float e = clamp(sd * YPX * 1.6 / Ne.w, 0.003, 0.05), in1 = smoothstep(-e, e, f), rim = exp(-abs(f) * 26.0);
            night = yozora(d);
            sky = true;
            vec3 c = night + vec3(0.16, 0.26, 0.62) * smoothstep(0.10, 0.0, f) * 0.8 + vec3(0.62, 0.78, 1.0) * rim * 0.55 * in1;
            float aa = max(in1, 0.62 * smoothstep(-0.055, 0.0, f)) * Muki.z;
            col = c * aa;
            a = aa;
        }
    }

    // ---- 立ち上がった体
    float bd = b.r > 0.002 ? b.g / b.r : 1e9;
    if (b.r > 0.002) {
        // 縁をならす
        float cov = 0.0, near = 1e9, far = 0.0;
        for (int i = 0; i < 8; i++) {
            float an = float(i) * 0.7853982;
            vec2 q = vec2(cos(an), sin(an));
            vec2 e = textureLod(Mask, uv + q * px * 0.75, 0.0).rg, w = textureLod(Mask, uv + q * px * 2.0 * k, 0.0).rg;
            cov += e.r;
            if (e.r > 0.5) near = min(near, e.g);
            if (w.r > 0.5) far = max(far, w.g);
        }
        cov = (cov + m.r * 2.0) / 10.0;
        float dist = m.r > 0.5 ? m.g : near;
        float h = (d.y * min(dist, 4000.0) - Ashi.y) / Ashi.w;
        float mie = dist < sd + 0.15 ? 1.0 : 0.0;
        // 千切れ
        float tear = Ake.y <= 0.0 ? 1.0 : smoothstep(Ake.y - 0.08, Ake.y + 0.02, neb(d.xz * 2.0 + d.y, Layers.w, 0) * 0.8 + 0.12);
        if (cov * mie * tear > 0.003) {
            if (!sky) night = yozora(d);
            sky = true;
            float lim = smoothstep(0.84, 0.40, b.r);
            vec3 c = night;
            c += vec3(0.012, 0.030, 0.110) * lim + vec3(0.10, 0.24, 0.56) * pow(lim, 4.0) * 0.42 * Ake.w;
            // 体の手前の縁（胸の前の腕、折った膝）を、星明かりの線で分ける
            float gap = (far - dist) / Ashi.w, line = smoothstep(0.030, 0.060, gap) * step(0.5, m.r);
            c += vec3(0.30, 0.52, 0.95) * line * 0.55 * Ake.w;
            float skin = step(0.5, m.r) * smoothstep(0.999, 0.90, cov);
            c += vec3(0.62, 0.82, 1.0) * skin * 0.62 * Ake.w;
            float al = cov;
            // 体の中で夜が明ける。金の線が足元から頭へ昇り、過ぎた所は昼の空に溶ける
            if (Ake.x > 0.0) {
                float n = neb(d.xz * 1.3 + d.y * 0.7, Layers.x, 2) - 0.5, q = h - Ake.x + 0.10 * n;
                vec3 blue = mix(vec3(0.98, 0.62, 0.36), mix(vec3(0.86, 0.52, 0.62), vec3(0.20, 0.27, 0.62), smoothstep(0.10, 0.45, q)), smoothstep(0.0, 0.16, q));
                float up = smoothstep(0.62, 0.0, q);
                c = mix(c, blue + night * 0.35, up);
                c += vec3(1.0, 0.86, 0.55) * exp(-q * q / 0.0011) * 1.2;
                al *= mix(1.0, 0.0, smoothstep(0.0, -0.30, q));
                c = mix(c, vec3(1.0, 0.90, 0.74), smoothstep(0.02, -0.10, q) * 0.8);
            }
            al *= mie * tear;
            col = mix(col, c, al);
            a = max(a, al);
            col = clamp(col, 0.0, 1.0);
            if (al > 0.6 && m.r > 0.5) gl_FragDepth = min(z, m.b);
        }
        // 外へにじむ墨。昼の空の上でも、体の輪郭が立つ
        float nz = neb(d.xz * 3.1 + vec2(d.y * 2.0, Mune.w * 0.01), Layers.w, 0);
        float ink = smoothstep(0.02 + 0.30 * nz, 0.62, b.r) * (1.0 - a) * Ake.z * (bd < sd ? 1.0 : 0.0) * tear;
        if (Ake.x > 0.0) ink *= smoothstep(-0.10, 0.20, (d.y * bd - Ashi.y) / Ashi.w - Ake.x);
        col = col + vec3(0.030, 0.034, 0.115) * ink;
        a = a + ink;
    }
    // ---- 胸の中に入った目には、近くの者のほか、世界がすべて夜空になる
    if (Naka.x > 0.0) {
        float out1 = z >= 1.0 ? 1.0 : smoothstep(Naka.y, Naka.y + 2.5, length(scene - Mune.xyz));
        vec3 c = sky ? night : yozora(d);
        float e = smoothstep(1.0 - Naka.x - 0.12, 1.0 - Naka.x + 0.02, neb(d.xz * 0.7 + d.y * 0.4, Layers.w, 0) * 0.8 + 0.1);
        e = Naka.x >= 1.0 ? out1 : out1 * e;
        col = mix(col, c, e);
        a = mix(a, 1.0, e);
    }
    if (a < 0.002) discard;
    col += (hash12(gl_FragCoord.xy) - 0.5) / 200.0 * a;
    o = vec4(max(col, 0.0), a);
}
