#version 330 core
// 雪月花の背景。術者と相手だけを残し、世界を一枚の絵に替える。
// 雪=余白の紙に降る雪（雪だけが斬れる） 月=群青の夜と、斬られて三日月になる月 花=薄紅に張り出した一枝
in vec2 uv;
uniform mat4 InvViewProj;
uniform sampler2D Scene, Depth, Eda, Susuki;
uniform vec4 Toki;    // 時刻(tick), 縦横比, 視線の横のずれ, 視線の縦のずれ（画面の高さの半分=1）
uniform vec4 Utsu;    // 雪・月・花の絵が覆う量 0..1, 散って世界へ戻る量 0..1
uniform vec4 Kiri;    // 斬り線の高さ, 傾き, 雪のずれ, 線の濃さ
uniform vec4 Tsuki;   // 月の中心, 半径, 斬られた角度 0..1
uniform vec4 Hana;    // 斬り上げの線の通る点 xy, 向き, 咲き具合 0..1.1
uniform vec4 Kaze;    // 風で流れた量, 花びらの多さ, 満開の光, 手元を残す
uniform vec4 Nokosu[8]; // 残す者の足もと（目から）と半径
uniform vec4 Se[8];     // 背丈, 足もとの影の濃さ
layout(location = 0) out vec4 o;

float ran(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float mura(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(ran(i), ran(i + vec2(1, 0)), f.x), mix(ran(i + vec2(0, 1)), ran(i + vec2(1, 1)), f.x), f.y);
}

float kumo(vec2 p) {
    return mura(p) * 0.5 + mura(p * 2.03 + 7.1) * 0.27 + mura(p * 4.1 + 3.7) * 0.15 + mura(p * 8.3) * 0.08;
}

vec2 mawasu(vec2 p, float a) {
    float c = cos(a), s = sin(a);
    return vec2(c * p.x + s * p.y, -s * p.x + c * p.y);
}

// 和紙の地: 細かな繊維と、むら
float washi(vec2 p) {
    return 1.0 - 0.030 * mura(p * vec2(150.0, 9.0)) - 0.022 * mura(p * vec2(11.0, 170.0)) - 0.035 * kumo(p * 2.3);
}

// 花びら一枚の形。1=内
float ben(vec2 q) {
    float v = q.y * 0.5 + 0.5, w = 0.80 * sqrt(clamp(v * (1.12 - v), 0.0, 1.0)) * (0.5 + 0.7 * v);
    return smoothstep(0.03, -0.03, max(abs(q.x) - w, abs(q.y) - 1.0 + 0.30 * exp(-q.x * q.x * 60.0) * step(0.0, q.y)));
}

// 舞う花びら。x=濃さ y=陰
vec2 chirashi(vec2 p, float n, float t, float many) {
    vec2 r = vec2(0.0);
    p.x -= t * 0.9;
    p.y += t * 0.42 + 0.05 * sin(p.x * 3.0 + t * 2.0);
    vec2 g = p * n, i = floor(g);
    float s = ran(i + n);
    if (s < many) {
        vec2 c = fract(g) - 0.5 - (vec2(ran(i + 3.1), ran(i + 5.7)) - 0.5) * 0.45;
        float turn = t * (3.0 + 5.0 * ran(i + 9.0)) + s * 40.0;
        c = mawasu(c, turn * 0.6) / (0.10 + 0.13 * ran(i + 2.0));
        c.x /= 0.35 + 0.65 * abs(cos(turn));
        r = vec2(ben(c), 0.5 + 0.5 * sin(turn));
    }
    return r;
}

// ---------------------------------------------------------------- 雪
vec3 yukiE(vec2 p, vec2 v) {
    // 雪明かりの空: 上ほど薄墨、下は紙のまま
    float yama = -0.30 + 0.16 * sin(v.x * 1.15 + 0.7) + 0.07 * sin(v.x * 2.7 + 2.0), oku = -0.10 + 0.11 * sin(v.x * 1.7 + 3.4) + 0.04 * sin(v.x * 4.1);
    float sora = smoothstep(-0.35, 1.15, v.y + 0.30 * (kumo(v * vec2(1.1, 2.4)) - 0.5));
    vec3 c = mix(vec3(0.975, 0.978, 0.970), vec3(0.640, 0.735, 0.830), sora * 0.95);
    // 遠い山と近い山。稜線に墨が溜まり、下へにじんで紙に消える
    float a = v.y - oku, b = v.y - yama;
    float s1 = smoothstep(0.006, -0.012, a) * exp(min(a, 0.0) * 4.2) * (0.55 + 0.45 * kumo(v * 5.0));
    c = mix(c, vec3(0.50, 0.62, 0.74), s1 * 0.62);
    c = mix(c, vec3(0.978, 0.980, 0.975), smoothstep(0.004, -0.010, b));
    float s2 = smoothstep(0.006, -0.010, b) * exp(min(b, 0.0) * 7.0) * (0.4 + 0.8 * kumo(v * 6.0 + 4.0));
    c = mix(c, vec3(0.30, 0.43, 0.60), s2 * 0.60);
    // 雪: 斬られた線の上と下で、雪だけがずれる
    float d = p.y - Kiri.x - Kiri.y * p.x, side = d > 0.0 ? 1.0 : -1.0;
    for (int k = 0; k < 4; k++) {
        float n = 3.2 + 2.4 * float(k), fall = Toki.x * (0.030 - 0.0045 * float(k));
        vec2 q = v * (1.0 + 0.12 * float(3 - k)) + vec2(side * Kiri.z * (1.0 - 0.12 * float(k)), 0.0);
        q = q * n + vec2(float(k) * 3.7 + 0.35 * sin(fall * 1.3 + float(k)), fall * n * 0.35);
        vec2 i = floor(q);
        float s = ran(i + float(k) * 17.0);
        vec2 e = fract(q) - 0.5 - (vec2(ran(i + 1.7), ran(i + 4.3)) - 0.5) * 0.62;
        float r = 0.055 + 0.105 * s * s, l = length(e * vec2(1.0, 1.06)) + 0.022 * (mura(q * 9.0) - 0.5);
        float m = smoothstep(r, r - 0.045, l) * step(0.30, s);
        // 白い紙の上では、雪は淡い藍の影で見える
        vec3 iro = mix(vec3(0.70, 0.79, 0.88), vec3(1.0), clamp(0.25 + sora * 1.6 + (e.y / r) * 0.35 + 0.2, 0.0, 1.0));
        c = mix(c, iro, m * (0.96 - 0.14 * float(k)));
    }
    // 斬り線: 紙が開いて、奥の藍が覗く
    float w = (0.0035 + 0.0125 * Kiri.w) * (0.75 + 0.5 * mura(vec2(p.x * 26.0, 1.0)));
    c = mix(c, vec3(0.055, 0.130, 0.330), smoothstep(w, w * 0.45, abs(d)) * smoothstep(0.0, 0.35, Kiri.w));
    return c * washi(p);
}

// ---------------------------------------------------------------- 月
vec3 tsukiE(vec2 p, vec2 v) {
    float h = v.y * 0.5 + 0.5;
    vec3 c = mix(vec3(0.300, 0.440, 0.760), vec3(0.030, 0.062, 0.250), smoothstep(-0.05, 0.95, h + 0.10 * (kumo(v * vec2(1.4, 3.0)) - 0.5)));
    vec2 q = p - Tsuki.xy;
    float l = length(q) / Tsuki.z, kake = Tsuki.w;
    // 欠ける所: ずらした円の内側。太刀の角度が過ぎた順に消える
    float inner = length(q - vec2(-0.30, 0.13) * Tsuki.z) / Tsuki.z, ang = fract((atan(q.x, q.y) + 3.1416) / 6.28318 + 0.5);
    float eaten = smoothstep(0.985, 0.955, inner) * smoothstep(0.012, -0.012, ang - kake * 1.03);
    float disc = smoothstep(1.0, 0.985, l);
    float umi = smoothstep(0.42, 0.66, kumo(q / Tsuki.z * 1.6 + 5.0));
    vec3 tsuki = mix(vec3(0.985, 0.975, 0.890), vec3(0.830, 0.860, 0.880), umi * 0.62) * (1.0 - 0.10 * smoothstep(0.75, 1.0, l));
    float hikaru = 1.0 - 0.55 * kake;
    c += vec3(0.36, 0.42, 0.50) * exp(-max(l - 1.0, 0.0) * 2.6) * 0.62 * hikaru * (1.0 - disc);
    // 星
    vec2 g = v * 13.0, i = floor(g);
    float s = ran(i);
    c += vec3(0.85, 0.90, 1.0) * smoothstep(0.075, 0.0, length(fract(g) - 0.5 - (vec2(ran(i + 2.0), ran(i + 6.0)) - 0.5) * 0.7)) * step(0.80, s) * smoothstep(0.30, 0.65, h) * (1.0 - disc);
    c = mix(c, tsuki, disc * (1.0 - eaten));
    c = mix(c, vec3(0.062, 0.110, 0.330), disc * eaten);
    // 斬り口の光
    float ha = smoothstep(0.045, 0.0, abs(inner - 0.970)) * step(l, 1.0) * step(ang, kake * 1.02);
    c += vec3(1.0, 0.96, 0.82) * ha * (0.35 + 1.6 * exp(-abs(kake - ang) * 7.0));
    // たなびく雲: 端の丸い、平らな帯
    for (int k = 0; k < 3; k++) {
        float y = Tsuki.y - Tsuki.z * (0.42 + 0.34 * float(k)), x = v.x * (1.0 + 0.2 * float(k)) + float(k) * 1.9 + Toki.x * 0.0016;
        float u = 0.5 + 0.5 * sin(x * (0.85 + 0.3 * float(k))), t = 0.026 * smoothstep(0.28, 0.72, u) * (1.0 + 0.5 * float(k));
        float m = smoothstep(t, t * 0.55, abs(p.y - y)) * step(0.001, t);
        c = mix(c, vec3(0.42, 0.54, 0.80), m * 0.78);
    }
    // 薄野。風に傾く
    float yk = 0.5 * (v.y + 1.02);
    c = mix(c, vec3(0.020, 0.034, 0.115), smoothstep(0.03, -0.04, yk));
    for (int k = 1; k >= 0; k--) {
        float z = k == 0 ? 0.42 : 0.33, e = max(yk, 0.0) / z;
        vec2 t = vec2((v.x * (k == 0 ? 1.0 : 0.82) + (0.055 + 0.050 * sin(v.x * 2.2 - Toki.x * 0.10 + float(k))) * e * e) * 0.52 / z * 0.42 + float(k) * 0.37, 1.0 - e);
        float m = e < 0.995 ? texture(Susuki, t)[k] : 0.0;
        m = smoothstep(0.44, 0.56, m);
        c = mix(c, k == 0 ? vec3(0.020, 0.034, 0.115) : vec3(0.100, 0.170, 0.420), m);
    }
    return c * mix(1.0, washi(p), 0.6);
}

// ---------------------------------------------------------------- 花
vec3 hanaE(vec2 p, vec2 v) {
    float h = v.y * 0.5 + 0.5;
    vec3 c = mix(vec3(0.992, 0.962, 0.945), vec3(0.955, 0.745, 0.785), smoothstep(0.05, 1.10, h + 0.16 * (kumo(v * vec2(1.2, 2.2) + 9.0) - 0.5)));
    // すやり霞: 端の丸い帯が左右から差し入る
    for (int k = 0; k < 5; k++) {
        float f = float(k), y = -0.92 + 0.40 * f, dir = mod(f, 2.0) < 0.5 ? 1.0 : -1.0, hw = 0.050 + 0.030 * ran(vec2(f, 2.0));
        float end = 0.10 + 0.75 * ran(vec2(f, 7.0)) - 0.0035 * Toki.x, x = v.x * dir;
        float m = x > end ? abs(v.y - y) : length(vec2(x - end, v.y - y));
        float a = smoothstep(hw, hw - 0.012, m);
        c = mix(c, mix(vec3(0.985, 0.860, 0.865), vec3(1.0, 0.985, 0.970), smoothstep(-hw, hw, v.y - y)), a * 0.88);
        // 金の砂子
        c = mix(c, vec3(0.86, 0.66, 0.30), a * step(0.982, ran(floor(v * 95.0))) * smoothstep(0.9, 0.0, abs(x - end)) * 0.9);
    }
    // 一枝。右上から張り出す
    float yure = 0.012 * sin(Toki.x * 0.11) + 0.030 * Kaze.z * exp(-Kaze.z);
    vec2 t = vec2((v.x - Toki.y) / 2.05 + 1.0, (1.0 - v.y) / 2.05);
    t += vec2(yure * (1.0 - t.x), yure * 1.7 * (1.0 - t.x));
    if (t.x > 0.0 && t.x < 1.0 && t.y > 0.0 && t.y < 1.0) {
        vec4 e = texture(Eda, t);
        float miki = smoothstep(0.44, 0.56, e.r), nij = kumo(t * 34.0);
        c = mix(c, mix(vec3(0.135, 0.085, 0.130), vec3(0.36, 0.25, 0.32), smoothstep(0.45, 0.75, nij) * 0.8), miki);
        // 咲く順に、蕾から開く
        float saku = clamp((Hana.w - e.b * 0.72) / 0.28, 0.0, 1.0), d = e.a * 1.6, open = 0.30 + 0.85 * saku;
        float f = smoothstep(0.44, 0.56, e.g) * smoothstep(open, open - 0.10, d);
        vec3 iro = mix(vec3(0.800, 0.205, 0.360), mix(vec3(0.930, 0.430, 0.560), vec3(1.0, 0.930, 0.935), smoothstep(0.12, 0.62, d)), saku);
        iro = mix(iro, vec3(0.90, 0.62, 0.25), saku * smoothstep(0.20, 0.12, abs(d - 0.05)) * 0.8);
        c = mix(c, iro * (0.90 + 0.14 * smoothstep(0.5, 0.85, e.g)), f);
    }
    // 舞う花びら。奥から手前へ三重
    for (int k = 0; k < 3; k++) {
        vec2 m = chirashi(v * (1.0 + 0.1 * float(k)) + float(k) * 4.4, 5.2 - 1.5 * float(k), Kaze.x * (0.7 + 0.25 * float(k)), Kaze.y * (0.55 - 0.08 * float(k)));
        c = mix(c, mix(vec3(0.905, 0.480, 0.590), vec3(1.0, 0.905, 0.915), m.y), m.x);
    }
    return c * washi(p);
}

void main() {
    vec3 c = texture(Scene, uv).rgb;
    float z = texture(Depth, uv).r;
    vec2 p = (uv * 2.0 - 1.0) * vec2(Toki.y, 1.0), v = p + vec2(Toki.z, Toki.w);
    vec4 w = InvViewProj * vec4(vec3(uv, z) * 2.0 - 1.0, 1.0);
    vec3 at = w.xyz / w.w;
    // 残す者と、その足もとの影
    float keep = 0.0, kage = 0.0;
    if (z < 0.99999) {
        for (int i = 0; i < 8; i++) {
            if (Nokosu[i].w <= 0.0) continue;
            vec3 q = at - Nokosu[i].xyz;
            float l = length(q.xz) / Nokosu[i].w;
            if (l < 1.0 && q.y > 0.03 && q.y < Se[i].x) keep = 1.0;
            else if (abs(q.y) < 0.9) kage = max(kage, smoothstep(1.15, 0.25, l) * Se[i].y);
        }
    }
    // ---- 三枚の入れ替わり
    float x = uv.x, ke = mura(vec2(p.x * 1.4, p.y * 24.0)) * 0.6 + mura(vec2(p.x * 3.0, p.y * 70.0)) * 0.4;
    float yu = Utsu.x <= 0.0 ? 0.0 : smoothstep(0.0, 0.03, Utsu.x * 1.75 - x - 0.55 * ke - 0.10);
    float nij = kumo(p * vec2(2.2, 1.6) + 2.0) * 0.8 + mura(p * 19.0) * 0.10;
    float ts = Utsu.y <= 0.0 ? 0.0 : smoothstep(0.0, 0.05, Utsu.y * 2.0 - (1.0 - uv.y) - nij);
    vec2 n = vec2(-sin(Hana.z), cos(Hana.z));
    float hd = abs(dot(p - Hana.xy, n)) / (Toki.y + 1.0), ha = Utsu.z <= 0.0 ? 0.0 : smoothstep(0.0, 0.012, Utsu.z * 1.45 - hd - 0.32 * mura(vec2(dot(p, vec2(n.y, -n.x)) * 13.0, 3.0)) * Utsu.z);
    float cover = max(max(yu, ts), ha);
    // ---- 散って戻る: 絵が花びらの形に千切れて、風下へ抜ける
    if (Utsu.w > 0.0) {
        float m = 0.0;
        for (int k = 0; k < 2; k++) {
            vec2 g = (p + vec2(-Utsu.w * 0.35, Utsu.w * 0.10)) * (6.5 + 3.5 * float(k)) + float(k) * 0.43, i = floor(g);
            float s = ran(i + 31.0 * float(k)), gone = clamp((Utsu.w * 1.75 - uv.x * 0.62 - 0.38 * s) / 0.40, 0.0, 1.0);
            vec2 e = mawasu(fract(g) - 0.5, s * 6.28 + gone * 2.0);
            m = max(m, gone <= 0.0 ? 1.0 : ben(e / (0.78 * (1.0 - gone) + 0.001)) * step(gone, 0.985));
        }
        cover *= m;
    }
    if (cover <= 0.003) {
        o = vec4(c, 1.0);
        gl_FragDepth = z;
        return;
    }
    vec3 e = vec3(1.0);
    if (yu > 0.0 && ts < 1.0 && ha < 1.0) e = yukiE(p, v);
    if (ts > 0.0 && ha < 1.0) e = mix(e, tsukiE(p, v), ts);
    // 滲みの際に墨が溜まる
    e = mix(e, vec3(0.045, 0.085, 0.290), ts * (1.0 - ts) * 2.6 * (1.0 - ha));
    if (ha > 0.0) e = mix(e, hanaE(p, v), ha);
    float yo = ts * (1.0 - ha), haru = ha, fuyu = yu * (1.0 - ts) * (1.0 - ha);
    e = mix(e, e * mix(vec3(0.46, 0.55, 0.72), vec3(0.30, 0.34, 0.50), yo), kage * 0.72 * (1.0 - 0.35 * yo));
    if (keep > 0.5) {
        // 絵の中の光で染める。夜は沈め、月の側の輪郭だけを光らせる
        float lum = dot(c, vec3(0.30, 0.55, 0.15));
        vec3 k = c;
        k = mix(k, mix(vec3(lum), c, 0.75) * vec3(0.93, 0.97, 1.04), fuyu * cover);
        k = mix(k, mix(vec3(lum), c, 0.55) * vec3(0.44, 0.58, 1.02) * 0.92, yo * cover);
        k = mix(k, c * vec3(1.05, 0.95, 0.96), haru * cover);
        vec2 px = 1.0 / vec2(textureSize(Depth, 0)), dir = normalize(Tsuki.xy - p + 1e-4) / vec2(Toki.y, 1.0);
        float s = texture(Depth, uv + dir * px * 3.5 * vec2(Toki.y, 1.0)).r, near = 0.05 / (1.0 - z), far = 0.05 / max(1.0 - s, 1e-6);
        k += vec3(0.80, 0.86, 0.86) * yo * cover * smoothstep(0.7, 2.0, far - near) * 0.75;
        o = vec4(k, 1.0);
        gl_FragDepth = z;
        return;
    }
    o = vec4(mix(c, e, cover), 1.0);
    gl_FragDepth = cover > 0.5 ? 1.0 : z;
}
