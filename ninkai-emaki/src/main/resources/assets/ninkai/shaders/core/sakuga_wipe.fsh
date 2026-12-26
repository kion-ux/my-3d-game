#version 330 core
// 場面転換: 控えておいた前の絵を、斬る・にじむ・破る・刷く・焼く で片づける。Kind 9 は止め絵。
#moj_import <ninkai:fx_common.glsl>
in vec2 uv;
uniform sampler2D Prev;
uniform sampler2DArray Tiles;
uniform vec4 Layers;
uniform vec4 Time;  // 進み 0..1, 種, 寄り, 経過 tick
uniform vec4 Tint;
uniform float Kind;
layout(location = 0) out vec4 o;

float fude(vec2 p) { return textureLod(Tiles, vec3(p, Layers.z), 0.0).r; }
float cloud(vec2 p) { return textureLod(Tiles, vec3(p, Layers.x), 0.0).b * 0.6 + textureLod(Tiles, vec3(p * 2.3 + 0.3, Layers.w), 0.0).r * 0.4; }
vec3 prev(vec2 q) { return texture(Prev, clamp(q, 0.001, 0.999)).rgb; }

void main() {
    float asp = ScreenSize.x / ScreenSize.y, t = Time.x, s = Time.y;
    vec2 p = (uv - 0.5) * vec2(asp, 1.0);
    float px = 1.5 / ScreenSize.y;
    if (Kind > 8.5) { // 止め絵: じりっと寄り、最初だけ震える
        float z = 1.0 - Time.z * (1.0 - pow(1.0 - t, 2.0));
        float k = max(0.0, 1.0 - Time.w * 0.45) * 0.010;
        vec2 j = vec2(sin(Time.w * 23.0 + s * 9.0), cos(Time.w * 29.0)) * k;
        o = vec4(prev((uv - 0.5) * z + 0.5 + j), 1.0);
        return;
    }
    if (Kind < 0.5) { // 斬
        float a = mix(-0.50, -0.95, fract(s * 3.7)) * (fract(s * 7.1) < 0.5 ? 1.0 : -1.0);
        vec2 dir = vec2(cos(a), sin(a)), nor = vec2(-dir.y, dir.x);
        float draw = clamp(t / 0.22, 0.0, 1.0), part = clamp((t - 0.20) / 0.80, 0.0, 1.0);
        float slide = part * part * part * 1.5 + part * 0.10, gap = part * part * part * 1.25 + part * 0.030;
        float hot = 0.0, along = dot(p, dir), n0 = dot(p, nor);
        // 走る刃の線。中ほどが太く、端は針のように細い
        float reach = mix(-1.3, 1.5, draw), wid = 0.012 * exp(-along * along * 0.9) * (1.0 - part);
        if (along < reach) hot = smoothstep(wid + px, wid * 0.4, abs(n0)) + 0.55 * exp(-abs(n0) * 46.0) * (1.0 - part);
        hot *= 1.0 - smoothstep(0.10, 0.45, part);
        vec3 col = vec3(0.0);
        float al = 0.0;
        for (int i = 0; i < 2; i++) {
            float sg = i == 0 ? 1.0 : -1.0;
            vec2 q = p - sg * (dir * slide + nor * gap);
            float n = dot(q, nor) * sg;
            if (n < 0.0) continue;
            vec2 c = 1.0 - abs(mod(q / vec2(asp, 1.0) + 0.5, 2.0) - 1.0);   // 端の外は折り返した絵で埋める
            col = prev(c) * (1.0 - 0.25 * part);
            float edge = exp(-n * 55.0) * step(0.001, part) * (1.0 - part);
            col = mix(col, mix(Tint.rgb, vec3(1.0), 0.6), clamp(edge * 1.2, 0.0, 1.0));
            al = 1.0;
        }
        col = mix(col, vec3(1.0), clamp(hot, 0.0, 1.0));
        o = vec4(col, max(al, clamp(hot, 0.0, 1.0) * (1.0 - part)));
        return;
    }
    if (Kind < 1.5) { // 墨
        float n = cloud(p * 0.42 + s), r = length(p) / length(vec2(asp, 1.0) * 0.5);
        float cover = t < 0.42 ? t / 0.42 : 1.0, open = t < 0.42 ? 0.0 : (t - 0.42) / 0.58;
        float k1 = smoothstep(0.0, 0.10, cover * 1.75 - (1.0 - r) * 0.85 - n * 0.75);   // 外から中へ染みる
        float k2 = smoothstep(0.0, 0.07, open * 1.95 - r * 0.85 - n * 0.80);            // 中から外へ引く
        float grain = 0.85 + 0.3 * fude(uv * vec2(1.6, 1.0) + s);
        vec3 ink = vec3(0.045, 0.040, 0.055) * grain;
        float lip = k2 * (1.0 - smoothstep(0.0, 0.30, open * 1.95 - r * 0.85 - n * 0.80));
        if (t < 0.42) o = vec4(mix(prev(uv), ink, k1), 1.0);
        else o = vec4(mix(ink, mix(ink, Tint.rgb, 0.65), lip), (1.0 - k2) + lip * 0.55);
        return;
    }
    if (Kind < 2.5) { // 破
        float a = mix(-0.35, 0.35, fract(s * 5.3));
        vec2 nor = vec2(cos(a), sin(a)), dir = vec2(-nor.y, nor.x);
        float go = pow(clamp((t - 0.12) / 0.88, 0.0, 1.0), 1.7), crack = clamp(t / 0.16, 0.0, 1.0);
        float al = 0.0;
        vec3 col = vec3(0.0);
        for (int i = 0; i < 2; i++) {
            float sg = i == 0 ? 1.0 : -1.0, rot = -sg * go * 0.34;
            vec2 q = p - nor * sg * (go * 1.5 + 0.012 * crack);
            q = vec2(q.x * cos(rot) - q.y * sin(rot), q.x * sin(rot) + q.y * cos(rot));
            float y = dot(q, dir);
            float jag = (vnoise(vec2(y * 6.0 + s * 40.0, 1.0)) - 0.5) * 0.17 + (vnoise(vec2(y * 31.0, 3.0 + s)) - 0.5) * 0.035;
            float n = (dot(q, nor) - jag) * sg;
            float fib = 0.016 + 0.022 * vnoise(vec2(y * 17.0 + sg * 5.0, 8.0));   // 破れ目の白い繊維
            if (n < -fib) { // 落ちる影
                if (n > -0.12 && al < 0.5) { col = vec3(0.0); al = max(al, (1.0 + n / 0.12) * 0.42 * (1.0 - go)); }
                continue;
            }
            vec2 c = q / vec2(asp, 1.0) + 0.5;
            if (c.x < 0.0 || c.x > 1.0 || c.y < 0.0 || c.y > 1.0) continue;
            vec3 paper = vec3(0.96, 0.93, 0.86) * (0.86 + 0.18 * vnoise(q * 150.0));
            col = n < 0.0 ? paper : prev(c);
            al = 1.0;
        }
        o = vec4(col, al);
        return;
    }
    if (Kind < 3.5) { // 刷毛
        float a = fract(s * 9.1) < 0.5 ? 0.16 : -0.16;
        vec2 q = vec2(p.x * cos(a) + p.y * sin(a), -p.x * sin(a) + p.y * cos(a));
        float br = fude(vec2(q.x * 0.35 + s, q.y * 1.4)), br2 = fude(vec2(q.x * 0.8, q.y * 5.0 + s));
        float head = mix(-asp * 0.85, asp * 1.05, 1.0 - pow(1.0 - t, 1.6)), lag = 0.26;
        float wet = smoothstep(0.0, 0.012, head - q.x + (br - 0.5) * 0.07);
        float tail = (head - lag - q.x) / 0.55, bris = fude(vec2(q.x * 0.22 + s, q.y * 2.6 + 0.4)) * 0.6 + fude(vec2(q.x * 0.5, q.y * 7.0)) * 0.4;
        float dry = smoothstep(-0.10, 0.10, tail - (1.0 - bris) * 0.9);
        vec3 paint = mix(Tint.rgb * 0.34, Tint.rgb, smoothstep(0.25, 0.75, br * 0.6 + br2 * 0.5));
        o = vec4(mix(prev(uv), paint, wet), 1.0 - dry);
        return;
    }
    // 焼き付き
    float r = length(p);
    float burn = smoothstep(0.0, 0.30, t), gone = smoothstep(0.30, 1.0, t);
    vec3 c = prev((uv - 0.5) * (1.0 - 0.08 * t) + 0.5);
    c = mix(c, c * 2.2 + Tint.rgb * 0.5, burn);
    c = mix(c, vec3(1.0), clamp(burn * (1.25 - r * 0.7), 0.0, 1.0));
    float n = cloud(p * 0.5 + s);
    o = vec4(c, 1.0 - smoothstep(0.0, 0.25, gone * 1.5 - (1.0 - r * 0.6) * 0.25 - n * 0.5));
}
