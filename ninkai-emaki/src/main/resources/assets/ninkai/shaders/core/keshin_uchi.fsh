#version 150

// 面の内側。木の裏が画面へ迫り、二つの目の穴だけが光になり、やがて押し広げられる
uniform sampler2D SceneColor;
uniform sampler2DArray Tiles;
uniform vec4 Layers;      // noise flow fude smoke の段
uniform vec2 ScreenSize;
uniform vec4 Place;       // x y=面の中心（画面の高さの半分が1） z=大きさ（1=顔に着いた時） w=傾き
uniform vec4 Eye;         // 目の穴: 中心の横 / 幅の半分 / 下の縁の高さ / 開き
uniform vec4 Lid;         // 弓なりの高さ / 外上がり / 角の丸さ / 1=左だけが開く 2=目は無く、七つの星の穴（北斗）
uniform vec4 Open;        // 押し広げ 0..1 / 闇 0..1 / 内からの火 0..1 / 時刻
uniform vec4 Wood;        // 木地の色 / 明るさ
uniform vec4 Power;       // 中の力の色

out vec4 fragColor;

float tile(vec2 p, float layer) {
    return texture(Tiles, vec3(p, layer)).r;
}

// 北辰の面の七つの穴。tools/nk/content/keshin_men_shiki.py の Hokushin と同じ並び（内から見るので左右は逆。一目で北斗と分かるように少し寄せてある）
const vec2 STAR[7] = vec2[7](vec2(-0.580, 0.674), vec2(-0.922, 0.449), vec2(-0.537, 0.082), vec2(-0.216, 0.221), vec2(0.250, 0.054), vec2(0.670, -0.060), vec2(0.868, -0.446));

// いちばん近い星の穴
vec2 star(vec2 q) {
    vec2 b = STAR[0];
    for (int i = 1; i < 7; i++) if (dot(q - STAR[i], q - STAR[i]) < dot(q - b, q - b)) b = STAR[i];
    return b;
}

// 目の穴までの距離（負=穴の中）。面の座標で
float hole(vec2 q, float grow) {
    if (Lid.w > 1.5) return length(q - star(q)) - 0.078 - grow * 2.6;
    float side = q.x < 0.0 ? -1.0 : 1.0;
    float shut = Lid.w > 0.5 && side > 0.0 ? 1.0 : 0.0;
    float x = (abs(q.x) - Eye.x) / (Eye.y * (1.0 + grow * 0.35));
    float arch = max(0.0, 1.0 - x * x);
    float low = Eye.z + Lid.x * arch + Lid.y * x, high = low + Eye.w * (1.0 - shut * 0.96) * pow(arch, Lid.z);
    float d = max(low - q.y, q.y - high);
    float ends = (abs(x) - 1.0) * Eye.y;
    d = max(d * 0.85, ends);
    return d - grow * 2.6;
}

// 面の外形（正=外）
float shape(vec2 q) {
    float w = 1.62 * sqrt(max(0.0, 1.0 - pow(abs(q.y - 0.12) / 2.15, 2.6))) * (1.0 - 0.13 * smoothstep(0.0, -2.0, q.y));
    return max(abs(q.x) - w, abs(q.y - 0.02) - 2.05);
}

// 裏の彫り。鼻のくぼみ、頬、額
float relief(vec2 q) {
    float h = 0.0;
    h += 0.60 * exp(-pow(q.x / 0.24, 2.0)) * smoothstep(-0.62, -0.30, q.y) * smoothstep(1.0, 0.1, q.y);
    h += 0.25 * exp(-dot(q - vec2(0.0, -0.95), q - vec2(0.0, -0.95)) * 1.6);
    h -= 0.22 * exp(-pow((abs(q.x) - 0.95) / 0.45, 2.0) - pow((q.y + 0.45) / 0.55, 2.0));
    h -= 0.35 * dot(q * vec2(0.55, 0.42), q * vec2(0.55, 0.42));
    // 鑿の跡
    vec2 c = q * vec2(5.2, 8.5) + vec2(0.0, 0.5 * sin(q.x * 3.0));
    float row = floor(c.y);
    c.x += row * 0.47;
    vec2 f = fract(c) - 0.5;
    h += 0.030 * (1.0 - clamp(dot(f * vec2(1.7, 2.0), f * vec2(1.7, 2.0)), 0.0, 1.0));
    return h;
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec3 scene = texture(SceneColor, uv).rgb;
    vec2 p = (uv * 2.0 - 1.0) * vec2(ScreenSize.x / ScreenSize.y, 1.0);
    float c = cos(Place.w), s = sin(Place.w);
    vec2 q = mat2(c, s, -s, c) * (p - Place.xy) / max(Place.z, 0.01);
    float grow = Open.x * Open.x;

    float jag = (tile(q * 0.55 + 0.3, Layers.x) - 0.5) * 0.30 * Open.x;
    float d = hole(q, grow) + jag, o = shape(q);
    if (o > 0.0 || Place.z <= 0.0) {
        fragColor = vec4(scene, 1.0);
        return;
    }

    // 木地: 縦の木目、鑿の面、拭き漆
    float e = 0.012;
    float h0 = relief(q);
    vec3 n = normalize(vec3(h0 - relief(q + vec2(e, 0.0)), h0 - relief(q + vec2(0.0, e)), e * 1.6));
    float grain = tile(vec2(q.x * 1.7 + 0.12 * tile(q * 0.4, Layers.x), q.y * 0.16), Layers.y) * 0.6 + tile(vec2(q.x * 4.0, q.y * 0.35), Layers.x) * 0.4;
    vec3 wood = Wood.rgb * (0.55 + 0.75 * grain);

    // 穴から差す光が、縁から奥へ回り込む
    float side = q.x < 0.0 ? -1.0 : 1.0;
    vec2 eye = vec2(side * Eye.x, Eye.z + Lid.x * 0.7 + Eye.w * 0.5);
    if (Lid.w > 1.5) {
        // 七つの光が、近いほど強く混ざり合う
        eye = vec2(0.0);
        float sum = 0.0;
        for (int i = 0; i < 7; i++) {
            float k = exp(-length(q - STAR[i]) * 7.0) + 1e-5;
            eye += STAR[i] * k;
            sum += k;
        }
        eye /= sum;
    }
    vec2 to = eye - q;
    float far = length(to);
    vec2 look = (eye * Place.z);
    look = mat2(c, -s, s, c) * look + Place.xy;
    vec3 day = textureLod(SceneColor, clamp(look / vec2(ScreenSize.x / ScreenSize.y, 1.0) * 0.5 + 0.5, 0.02, 0.98), 0.0).rgb * 0.6 + 0.4;
    float near = exp(-max(d, 0.0) * 5.0), wide = exp(-max(d, 0.0) * 1.7);
    float face = clamp(dot(n.xy, normalize(to + 1e-4)) * 0.9 + n.z * 0.35, 0.0, 1.0);
    float light = Wood.a * (0.05 + 1.15 * near * (0.35 + face) + 0.55 * wide * face);
    light = floor(light * 7.0 + 0.5 * tile(q * 3.0, Layers.x)) / 7.0 * 0.6 + light * 0.4;
    vec3 col = wood * day * light;
    // 漆の照り
    col += day * pow(clamp(n.z * 0.35 + dot(n.xy, normalize(to + 1e-4)) * 0.8, 0.0, 1.0), 9.0) * 0.35 * wide * Wood.a;

    // 厚みのある縁。下側の縁ほど光を受ける
    float rim = smoothstep(0.085, 0.060, d) * step(0.0, d);
    col = mix(col, wood * 2.6 * day * (0.45 + 0.75 * smoothstep(-0.10, 0.12, eye.y - q.y)), rim * 0.85);

    // 中の力が灯る: 木目の割れから漏れ、穴の縁が燃える
    float crack = tile(q * 0.62 + 0.17, Layers.z);
    float vein = smoothstep(0.05, 0.0, abs(tile(q * 0.33, Layers.x) - 0.5) - 0.012 * Open.z);
    if (Lid.w > 1.5) {
        // 木目の割れの代わりに、穴と穴を結ぶ光の糸
        vein = 0.0;
        for (int i = 0; i < 7; i++) {
            vec2 a = STAR[i], b = i == 6 ? STAR[0] : STAR[i + 1];
            if (i == 6) a = STAR[3];
            vec2 ab = b - a;
            float w = clamp(dot(q - a, ab) / dot(ab, ab), 0.0, 1.0);
            vein = max(vein, smoothstep(0.022, 0.004, length(q - a - ab * w)) * step(w, clamp(Open.z * 1.6 - 0.1 * float(i), 0.0, 1.0)));
        }
    }
    float lick = tile(vec2(q.x * 0.8, q.y * 0.5 - Open.w * 0.035), Layers.y);
    col += Power.rgb * Open.z * (vein * (0.35 + 0.65 * near) * 0.8 + smoothstep(0.32, 0.0, d - 0.10 * lick) * (0.7 + 0.6 * lick));
    col += vec3(1.0, 0.92, 0.72) * Open.z * smoothstep(0.045, 0.0, d);

    // 闇
    col *= 1.0 - Open.y * 0.85 * (1.0 - near * 0.7);

    // 穴の内: 外の世界。縁だけが暗く沈む
    float inside = smoothstep(0.012, -0.012, d);
    vec3 world = scene * mix(1.0, 0.45 + 0.55 * smoothstep(0.0, -0.22, d), 1.0 - Open.x);
    world = mix(world, world * (1.0 - Open.y), step(0.001, Open.y) * (1.0 - Open.x));
    world += Power.rgb * Open.z * 0.8 * smoothstep(-0.12, 0.0, d) * (1.0 - smoothstep(0.7, 1.0, Open.x));
    col = mix(col, world, inside);
    fragColor = vec4(col, 1.0);
}
