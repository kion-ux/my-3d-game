#version 330 core
// 術の空。天頂から地平への塗りに、筆の筋・渦・重なる雲・星を重ねる。バニラの空（太陽・月を含む）の直後に全面へ描く。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform mat4 InvViewProj;
uniform sampler2DArray Tiles;
uniform vec4 Layers;   // 雑音, 流れ, 筆, 煙 の層
uniform vec4 Tone[8];  // SkyTone.v をそのまま4つずつ
uniform vec4 Glow;     // 光の向き, 時刻(秒)
uniform float Weight;
layout(location = 0) out vec4 o;

vec4 tile(vec2 p, float layer) { return textureLod(Tiles, vec3(p, layer), 0.0); }

float cloudMass(vec2 p, float t) {
    float a = tile(p * 0.21 + vec2(t * 0.0021, 0.0), Layers.x).b;
    float b = tile(p * 0.53 + vec2(-t * 0.0034, t * 0.0017), Layers.w).r;
    float c = tile(p * 1.31 + vec2(t * 0.004, 0.31), Layers.w).r;
    return a * 0.52 + b * 0.32 + c * 0.16;
}

void main() {
    vec3 zen = Tone[0].rgb, mid = vec3(Tone[0].a, Tone[1].rg), hor = vec3(Tone[1].ba, Tone[2].r);
    vec3 glowC = Tone[2].gba, streakC = Tone[3].rgb, shade = vec3(Tone[3].a, Tone[4].rg), rimC = vec3(Tone[4].ba, Tone[5].r);
    float glowP = Tone[6].x, streak = Tone[6].y, swirl = Tone[6].z, cloud = Tone[6].w, stars = Tone[7].x;
    float t = Glow.w;
    vec3 d = normalize(rebuildPos(InvViewProj, uv, 0.9) - rebuildPos(InvViewProj, uv, 0.1));
    vec3 g = normalize(Glow.xyz);

    // 光の点を極とする極座標
    vec3 sx = normalize(abs(g.y) > 0.98 ? cross(g, vec3(0, 0, 1)) : cross(g, vec3(0, 1, 0))), sy = cross(sx, g);
    float cg = clamp(dot(d, g), -1.0, 1.0), r = acos(cg) / 3.14159;
    float an = atan(dot(d, sy), dot(d, sx)) / 6.2831853;
    float tw = an + swirl * (0.85 * exp(-r * 3.2) + t * 0.012) - swirl * r * 0.9;

    // 塗り。筆むらで段の境をゆらす
    float wob = tile(vec2(tw * 2.0, r * 1.7 - t * 0.004), Layers.y).r - 0.5;
    float e = d.y + wob * 0.10;
    vec3 c = e > 0.22 ? mix(mid, zen, smoothstep(0.22, 0.85, e)) : mix(hor, mid, smoothstep(-0.02, 0.22, e));
    c = mix(c, hor * 0.55 + zen * 0.12, smoothstep(0.0, -0.45, d.y));

    // 放射状の太い筆の筋。本数の違う2枚を重ねる
    if (streak > 0.001) {
        float s1 = tile(vec2(r * 0.80 - t * 0.012, tw * 3.0), Layers.z).r; // 筆の毛は模様の横向きに走っている
        float s2 = tile(vec2(r * 1.3 - t * 0.024, tw * 5.0 + 0.37), Layers.z).r;
        float body = smoothstep(0.26, 0.62, s1 * 0.75 + s2 * 0.45);
        float reach = smoothstep(0.02, 0.10, r) * (1.0 - smoothstep(0.30, 0.72, r));
        c = mix(c, streakC, body * reach * streak);
        c += glowC * smoothstep(0.5, 0.85, s2) * reach * streak * 0.16;
    }
    // 光のにじみ
    float halo = exp(-r * 9.0) + 0.45 * exp(-r * 3.4);
    c += glowC * halo * glowP * (0.85 + 0.3 * wob);

    // 重なる墨の雲。平らな天井に貼り、光の側の縁を明るくする
    if (cloud > 0.001 && d.y > -0.02) {
        float lift = max(d.y, 0.0) + 0.16;
        vec2 p = d.xz / lift, gp = g.xz / (max(g.y, 0.0) + 0.16);
        vec2 q = p - gp;
        float rr = length(q), sp = swirl * (2.2 * exp(-rr * 0.55) + t * 0.02);
        q = mat2(cos(sp), -sin(sp), sin(sp), cos(sp)) * q;
        vec2 lit = -q / max(rr, 0.001) * 0.16;
        float here = cloudMass(q, t), next = cloudMass(q + lit, t);
        float cover = 1.02 - cloud * 0.72;
        float m = smoothstep(cover - 0.16, cover + 0.02, here + 0.26 * exp(-rr * 1.1) * swirl);
        float edge = clamp((here - next) * 5.5 + 0.28, 0.0, 1.0) * (0.35 + 0.65 * exp(-rr * 0.45));
        float layer = smoothstep(cover + 0.02, cover + 0.20, here); // 奥の雲と手前の雲
        vec3 cc = mix(mix(shade, hor, 0.22), shade, layer);
        cc = mix(cc, rimC, edge * (0.55 + 0.45 * glowP));
        cc += glowC * halo * glowP * 0.5 * (1.0 - layer * 0.6);
        c = mix(c, cc, m * smoothstep(-0.02, 0.16, d.y) * 0.96);
    }
    // 星・金の粒
    if (stars > 0.001) {
        vec2 sp = vec2(an * 90.0, r * 70.0);
        float h = hash12(floor(sp));
        vec2 f = fract(sp) - 0.5;
        float tw2 = 0.6 + 0.4 * sin(t * (1.5 + h * 4.0) + h * 40.0);
        c += glowC * step(0.965, h) * smoothstep(0.22, 0.0, length(f * vec2(1.0, 1.3))) * tw2 * stars * smoothstep(0.0, 0.3, d.y);
    }
    c += (hash12(gl_FragCoord.xy) - 0.5) / 160.0; // 階調の縞を消す
    o = vec4(clamp(c, 0.0, 1.0), Weight);
}
