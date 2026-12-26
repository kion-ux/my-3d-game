#version 330 core
// 目元のカットイン: 筆で引いた帯の中に、術者本人の顔をセル画調で抜く。後ろは系統の色と、流れる筆の筋。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D Face;
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform vec4 Band;    // 中心 xy, 半分の高さ(画面の高さ=1), 傾き
uniform vec4 Move;    // 現れ, 消え, 顔のずれ, まわりの暗さ
uniform vec4 Eyes;    // 両目の位置（顔の絵の中）
uniform vec4 Glint;   // 目の光, 秒, 顔の縮尺, 全面化
uniform vec4 Main;
uniform vec4 Bright;  // a = 白い閃き
uniform vec4 Dark;    // a = S級
uniform vec2 Lid;     // まぶた 0=閉 1=開, 背景の柄（0=筋 1=炎 2=雷 3=波 4=煙）
layout(location = 0) out vec4 o;

float fude(vec2 p) { return textureLod(Tiles, vec3(p, Layers.z), 0.0).r; }
float cloud(vec2 p) { return textureLod(Tiles, vec3(p, Layers.x), 0.0).b * 0.62 + textureLod(Tiles, vec3(p * 2.1 + 0.37, Layers.w), 0.0).r * 0.38; }

// 系統の柄。x=主の色で塗る量 y=明るい色で塗る量
vec2 motif(vec2 q, float v, float tm) {
    if (Lid.y < 0.5) return vec2(0.0);
    if (Lid.y < 1.5) {
        float n = cloud(vec2(q.x * 0.62 - tm * 0.16, q.y * 0.55 - tm * 0.85));
        float k = n * 1.75 - (v * 0.5 + 0.5) * 0.85 - 0.28;
        return vec2(smoothstep(0.0, 0.03, k), smoothstep(0.22, 0.26, k));
    }
    if (Lid.y < 2.5) {
        float seed = floor(tm * 14.0) * 0.173, a = 0.0;
        for (int i = 0; i < 2; i++) {
            vec2 r = vec2(q.x * (0.55 + 0.4 * float(i)) + seed * 3.1, q.y * 0.9 + seed + 0.41 * float(i));
            float n = cloud(r) - 0.5;
            a = max(a, 1.0 - smoothstep(0.006, 0.030, abs(n)));
        }
        return vec2(a, a * a);
    }
    if (Lid.y < 3.5) {
        float a = 0.0, c = 0.0;
        for (int i = 0; i < 4; i++) {
            float f = float(i), y = 0.75 - f * 0.55 + 0.26 * sin(q.x * (3.0 + f * 0.7) + tm * (3.2 - f * 0.4) + f * 2.1) + 0.10 * sin(q.x * 9.0 - tm * 4.0 + f);
            float k = y - v;
            a = mix(a, 0.25 + 0.25 * f, smoothstep(0.0, 0.02, k));
            float foam = 0.075 + 0.055 * sin(q.x * 6.0 + f * 1.9 + tm * 2.0) * cloud(vec2(q.x * 0.8 + tm * 0.3, f * 0.3)) * 2.0;
            c = max(c * (1.0 - smoothstep(0.0, 0.02, k)), smoothstep(0.0, 0.02, k) * (1.0 - smoothstep(foam, foam + 0.02, k)));
        }
        return vec2(a, c);
    }
    float n = cloud(vec2(q.x * 0.42 - tm * 0.35, q.y * 0.5 + 0.2)), m = cloud(vec2(q.x * 0.9 - tm * 0.7, q.y * 1.0));
    return vec2(smoothstep(0.50, 0.52, n) * 0.6 + smoothstep(0.58, 0.60, m) * 0.3, smoothstep(0.66, 0.68, n) * 0.6);
}

float shape(vec2 q) { return texture(Face, clamp(q, 0.0, 1.0)).a; }

// 帯の中では顔だけを見せる。目の高さで横から入る腕は描かない（笠や髪は上なので残る）
float only(vec2 q, vec2 eu, vec2 ev, float ps, float asp) {
    vec2 k = (q - (Eyes.xy + Eyes.zw) * 0.5) * vec2(asp, 1.0);
    vec2 f = vec2(dot(k, eu), dot(k, ev)) / ps;
    return Glint.w > 0.02 || f.y > 2.6 || abs(f.x) < 5.0 ? 1.0 : 0.0;
}

void main() {
    float asp = ScreenSize.x / ScreenSize.y;
    float big = Dark.a, full = Glint.w, tm = Glint.y;
    vec2 p = (uv - Band.xy) * vec2(asp, 1.0);
    float cs = cos(Band.w), sn = sin(Band.w);
    vec2 q = vec2(p.x * cs + p.y * sn, -p.x * sn + p.y * cs);
    float h = Band.z, len = asp * 0.62;

    // 帯の縁: 筆のかすれ。左端は細く入り、右端は払って抜ける
    float rough = (fude(vec2(q.x * 0.55, q.y > 0.0 ? 0.21 : 0.68)) - 0.5) * 0.045 + (fude(vec2(q.x * 2.3, q.y > 0.0 ? 0.43 : 0.87)) - 0.5) * 0.012;
    float taper = mix(1.0 - 0.42 * smoothstep(0.25, 1.05, abs(q.x) / len), 1.0, max(full, big * 0.75));
    float d = h * taper + rough * min(1.0, h * 9.0) * (1.0 - full) - abs(q.y);
    float px = 1.4 / ScreenSize.y;
    float inside = smoothstep(-px, px, d);
    float front = mix(-len * 1.25, len * 1.25, Move.x) + (fude(vec2(q.y * 2.6, 0.31)) - 0.5) * 0.5;
    inside *= smoothstep(-0.01, 0.01, front - q.x);
    float back = mix(-len * 1.3, len * 1.3, Move.y) + (fude(vec2(q.y * 2.2, 0.77)) - 0.5) * 0.6;
    if (Move.y > 0.0) inside *= smoothstep(-0.01, 0.01, q.x - back);

    // 地: 暗い色から主の色へ。筆の筋が横へ飛び去る
    float v = q.y / max(h, 0.02);
    float s1 = fude(vec2(q.x * 0.30 - tm * 1.9, q.y * 1.7 + 0.13));
    float s2 = fude(vec2(q.x * 0.62 - tm * 3.4, q.y * 4.1 + 0.57));
    float lines = smoothstep(0.50, 0.80, s1) * 0.75 + smoothstep(0.62, 0.86, s2) * 0.55;
    vec3 deep = Dark.rgb * 0.42;
    vec3 col = mix(deep, mix(Dark.rgb, Main.rgb, 0.62), smoothstep(-1.1, 1.0, -v * 0.7 + 0.25 * sin(q.x * 1.3)));
    float plain = Lid.y < 0.5 ? 1.0 : 0.42;
    vec2 mo = motif(q, v, tm);
    col = mix(col, Main.rgb, mo.x * 0.72);
    col = mix(col, Bright.rgb, mo.y * 0.85);
    col = mix(col, Main.rgb, clamp(lines, 0.0, 1.0) * 0.78 * plain);
    col = mix(col, Bright.rgb, smoothstep(0.80, 1.25, lines) * 0.75 * plain);

    // 人物
    vec2 fuv = (uv - Band.xy) / Glint.z + vec2(0.5) + vec2(Move.z, 0.0);
    // 顔の上の座標: 目と目の真ん中が原点、1 = スキンの1画素
    vec2 eu = (Eyes.zw - Eyes.xy) * vec2(asp, 1.0);
    float ps = max(length(eu) * 0.25, 1e-4);
    eu /= ps * 4.0;
    vec2 ev = vec2(-eu.y, eu.x), fk = (fuv - (Eyes.xy + Eyes.zw) * 0.5) * vec2(asp, 1.0);
    vec2 fp = vec2(dot(fk, eu), dot(fk, ev)) / ps;
    vec4 f = texture(Face, clamp(fuv, 0.0, 1.0));
    f.a *= only(fuv, eu, ev, ps, asp);
    float onFace = step(abs(fp.x), 4.05) * step(abs(fp.y - 0.0), 4.6);
    // 閉じたまぶた: 額の色を目の上へ引き下ろし、縁にまつ毛の線
    float ax = abs(fp.x), shut = 1.0 - Lid.x, lidEdge = mix(0.62, -0.62, shut);
    if (shut > 0.001 && ax > 0.85 && ax < 3.15 && abs(fp.y) < 0.62) {
        if (fp.y > lidEdge) f.rgb = texture(Face, fuv + ev * ps * 1.15 / vec2(asp, 1.0)).rgb * 0.92;
        if (fp.y > lidEdge && fp.y < lidEdge + 0.20) f.rgb = vec3(0.05, 0.03, 0.04);
    }
    float w = 3.2 / 720.0;
    float ring = 0.0;
    for (int i = 0; i < 8; i++) {
        float a = 0.7853982 * float(i);
        vec2 e = fuv + vec2(cos(a) / asp, sin(a)) * w;
        ring = max(ring, shape(e) * only(e, eu, ev, ps, asp));
    }
    float l = dot(f.rgb, vec3(0.30, 0.56, 0.14));
    // 明るさを3段に。影には系統の暗い色を差す
    float cel = l < 0.16 ? 0.62 : l < 0.40 ? 0.88 : 1.14;
    vec3 skin = f.rgb * cel;
    float dark3 = smoothstep(0.42, 0.10, l);
    skin = mix(skin, skin * (0.45 + 1.1 * Dark.rgb) + Dark.rgb * 0.10, 0.45 * dark3 + 0.12);
    // 額から目元へ落ちる影。眉間へ向かって下がり、にらむ顔になる
    float brow = smoothstep(-0.03, 0.03, fp.y - (0.52 + 0.30 * ax)) * (1.0 - smoothstep(1.8, 4.4, fp.y) * 0.5);
    float half2 = smoothstep(-0.04, 0.04, (big > 0.5 ? 1.0 : -1.0) * -fp.x - 1.0 - 0.42 * fp.y);
    float shade2 = onFace * max(brow, half2 * 0.62);
    skin = mix(skin, skin * (0.34 + 0.55 * Dark.rgb) + Dark.rgb * 0.07, shade2 * 0.86);
    // 片側の縁に系統の光
    float rim = f.a * (1.0 - shape(fuv + vec2((big > 0.5 ? 1.0 : -1.0) * 0.011 / asp, 0.007)));
    skin = mix(skin, Bright.rgb, rim * 0.92);
    // 上から差す光の帯が顔を横切る
    float sweep = exp(-pow((q.x * 0.8 + q.y * 0.9 - mix(-1.0, 1.4, fract(tm * 0.75))) * 7.0, 2.0));
    skin += Main.rgb * sweep * 0.10;
    col = mix(col, vec3(0.035, 0.03, 0.05), ring);
    col = mix(col, skin, f.a);

    // 目の光: 芯と、横へ走る尾
    float g = 0.0, core = 0.0;
    for (int i = 0; i < 2; i++) {
        vec2 e = i == 0 ? Eyes.xy : Eyes.zw;
        vec2 k = (fuv - e) * vec2(asp, 1.0);
        g += exp(-abs(k.y) * 95.0) * exp(-abs(k.x - 0.02) * mix(9.0, 4.2, big)) * Glint.x;
        core += exp(-dot(k, k) * 1500.0);
        // 目尻から流れる光の尾
        float sg = i == 0 ? -1.0 : 1.0;
        vec2 t2 = vec2(dot(k, eu) * sg, dot(k, ev)) / ps;
        float bend = t2.y - 0.05 - 0.10 * t2.x - 0.05 * t2.x * t2.x + 0.22 * (fude(vec2(t2.x * 0.10 - tm * 2.2, 0.2 + 0.3 * float(i))) - 0.5) * t2.x;
        float tail = step(0.0, t2.x) * exp(-pow(abs(bend) * (3.0 + max(t2.x, 0.0) * 0.5), 1.4) * 2.2) * (1.0 - smoothstep(0.5, 9.0, t2.x)) * big;
        g += tail * 1.5;
        // 瞳の色
        core += 0.30 * exp(-pow(length(vec2(abs(fp.x) - 1.5, fp.y) * vec2(1.6, 1.3)), 4.0) * 3.0) * float(i);
    }
    col += (Bright.rgb * g * 0.95 + Main.rgb * g * 0.5 + vec3(core) * 0.85) * Glint.x;

    // 縁取り: 白い線、その内に系統の色
    float e1 = 1.0 - smoothstep(0.0, 0.0065, abs(d - 0.0065)), e2 = 1.0 - smoothstep(0.0, 0.0045, abs(d - 0.021));
    col = mix(col, mix(vec3(1.0), Bright.rgb, 0.35), e1 * (1.0 - full));
    col = mix(col, Main.rgb, e2 * 0.9 * (1.0 - full));
    col = mix(col, vec3(1.0), clamp(Bright.a, 0.0, 1.0));

    float dim = Move.w * (1.0 - 0.35 * exp(-max(-d, 0.0) * 7.0));
    float a = inside + (1.0 - inside) * dim;
    vec3 shade = Dark.rgb * 0.10;
    o = vec4((col * inside + shade * (1.0 - inside) * dim) / max(a, 1e-4), a);
}
