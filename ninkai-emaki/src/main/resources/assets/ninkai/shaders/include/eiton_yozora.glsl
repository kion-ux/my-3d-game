// 夜の巨人の中身。向きだけで決まる本物の夜空（体の表面に絵を貼るのではなく、体の形の窓から覗く）。
uniform sampler2DArray Tiles;
uniform vec4 Layers;   // 雑音, 流れ, 筆, 煙 の層
uniform vec4 Mune;     // 胸の場所（カメラ相対）, 時刻(秒)
uniform vec3 Jiku;     // 銀河の傾きの基準になる軸
uniform vec4 Hoshi;    // 星の明るさ, 銀河の濃さ, 流れ星, 渦（胸へ吸い込む）

float YPX = 0.001;     // 1画素の角度。main の頭で入れる（枝の中で微分を取らない）

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float neb(vec2 p, float layer, int ch) {
    vec4 c = textureLod(Tiles, vec3(p, layer), 0.0);
    return ch == 0 ? c.r : c.b;
}

// 升ごとに星をひとつ。遠近に応じて画素より小さくせず、その分だけ暗くする
vec3 hoshi(vec3 q, float cells, float size, float many, float t) {
    vec3 p = q * cells, c = floor(p), h = hash33(c);
    if (h.x > many) return vec3(0.0);
    vec3 at = (hash33(c + 17.0) - 0.5) * 0.62;
    float d = length(p - c - 0.5 - at), px = YPX * cells * 0.62, r = max(size, px);
    float k = smoothstep(r, r * 0.15, d) * pow(size / r, 1.3) * (0.45 + 0.75 * h.y);
    k *= 0.72 + 0.28 * sin(t * (1.6 + 5.0 * h.z) + h.y * 40.0);
    vec3 col = h.z < 0.20 ? vec3(1.0, 0.72, 0.48) : h.z < 0.42 ? vec3(1.0, 0.93, 0.80) : h.z < 0.78 ? vec3(0.86, 0.92, 1.0) : vec3(0.60, 0.76, 1.0);
    return col * k;
}

vec3 yozora(vec3 d) {
    float t = Mune.w;
    vec3 g = normalize(Mune.xyz), ux = normalize(cross(Jiku, g)), uy = cross(g, ux);
    vec3 q = vec3(dot(d, ux), dot(d, uy), dot(d, g));
    float a = 0.86 + t * 0.006, sw = Hoshi.w * 2.6 * exp(-dot(q.xy, q.xy) * 5.0);
    a += sw;
    q.xy = mat2(cos(a), -sin(a), sin(a), cos(a)) * q.xy;
    float lon = atan(q.x, q.z), lat = q.y;
    vec2 p = vec2(lon * 0.62 + t * 0.0006, lat * 0.90);
    float n1 = neb(p * vec2(1.0, 1.25) + 0.13, Layers.x, 2), n2 = neb(p * 2.3 + vec2(0.4, 0.71), Layers.w, 0), n3 = neb(p * vec2(0.55, 0.8) + 0.62, Layers.w, 0), n4 = neb(p * 5.1 + 0.3, Layers.x, 2);
    float w = lat + 0.16 * (n1 - 0.5) + 0.05 * (n4 - 0.5);
    float band = exp(-w * w / 0.050), core = exp(-w * w / 0.022) * exp(-lon * lon / 0.20);
    float dust = smoothstep(0.40, 0.66, n2 * 0.7 + n4 * 0.35) * exp(-pow(w + 0.03, 2.0) / 0.010);
    vec3 c = mix(vec3(0.010, 0.013, 0.052), vec3(0.030, 0.050, 0.170), clamp(0.5 + 0.55 * q.y + 0.5 * (n3 - 0.5), 0.0, 1.0));
    c += Hoshi.y * band * (vec3(0.045, 0.060, 0.215) * (0.35 + n1) + vec3(0.21, 0.09, 0.30) * smoothstep(0.42, 0.80, n1 * 0.55 + n2 * 0.55));
    c += Hoshi.y * core * vec3(0.74, 0.44, 0.40) * (0.18 + 0.72 * n2 * n2 * 1.5);
    c += Hoshi.y * vec3(0.01, 0.13, 0.18) * smoothstep(0.52, 0.80, n3) * exp(-pow(abs(w) - 0.24, 2.0) / 0.018);
    c *= 1.0 - 0.80 * dust;
    float dim = 1.0 - 0.6 * dust;
    vec3 s = hoshi(q, 17.0, 0.085, 0.50, t) * 2.0 + hoshi(q, 41.0, 0.125, 0.62, t) * 1.35 + hoshi(q.yzx + 3.1, 92.0, 0.17, 0.35 + 0.6 * band, t) * 0.95;
    c += s * dim * Hoshi.x;
    // 流れ星がいくつか、胸を横切る
    for (int i = 0; i < 3; i++) {
        float tt = t * (0.55 + 0.13 * float(i)) + float(i) * 0.37, id = floor(tt), ph = fract(tt) * 2.6;
        if (ph > 1.0) continue;
        vec3 h = hash33(vec3(id, float(i) * 7.0, 3.0));
        vec2 from = (h.xy - 0.5) * vec2(0.9, 0.7), dir = normalize(vec2(0.9, -0.25 - 0.5 * h.z));
        vec2 v = q.xy - from - dir * ph * 0.42;
        float al = -dot(v, dir), ac = abs(dot(v, vec2(-dir.y, dir.x)));
        float th = max(0.0016, YPX * 0.7);
        c += Hoshi.z * vec3(0.90, 0.95, 1.0) * smoothstep(th, 0.0, ac) * step(0.0, al) * exp(-al * 11.0) * sin(ph * 3.14159) * step(0.0, q.z);
    }
    return c;
}
