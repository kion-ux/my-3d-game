// TIDEWALL の空: 積雲の体積レイマーチと巻雲の繊維。gen_sky.py が g++ で共有ライブラリにして呼ぶ
// 座標は UE 向き (x 前, y 右, z 上)、単位 m。z は雲底の高さを 0 とする
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>
#include <omp.h>
using std::max; using std::min; using std::vector;
typedef float F;
static const F PI = 3.14159265f, R0 = 6371e3f, BASE = 1250.f;
struct V3 { F x, y, z; };
static inline V3 operator+(V3 a, V3 b) { return {a.x + b.x, a.y + b.y, a.z + b.z}; }
static inline V3 operator*(V3 a, F s) { return {a.x * s, a.y * s, a.z * s}; }
static inline F dot(V3 a, V3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
static inline F sat(F x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
static inline F ss(F x, F a, F b) { x = sat((x - a) / (b - a)); return x * x * (3 - 2 * x); }
static inline F mix(F a, F b, F t) { return a + (b - a) * t; }
static inline uint32_t hsh(uint32_t x) { x ^= x >> 16; x *= 0x7feb352dU; x ^= x >> 15; x *= 0x846ca68bU; return x ^ (x >> 16); }
static inline F rnd(uint32_t x) { return (hsh(x) >> 8) * (1.f / 16777216.f); }
static inline F hg(F mu, F g) { F d = 1 + g * g - 2 * g * mu; return (1 - g * g) / (4 * PI * d * std::sqrt(d)); }

// ---------------------------------------------------------------- 周期 128 の 3D ノイズ
static const int N3 = 128, M3 = N3 - 1;
static vector<F> gB, gP, gW;                       // 瘤 (Worley を球面化)、Perlin fBm、別の種の瘤
static inline F tri(const vector<F>& t, F x, F y, F z) {
    F fx = std::floor(x), fy = std::floor(y), fz = std::floor(z);
    int i = (int)fx & M3, j = (int)fy & M3, k = (int)fz & M3, i1 = (i + 1) & M3, j1 = (j + 1) & M3, k1 = (k + 1) & M3;
    x -= fx; y -= fy; z -= fz;
    const F* p = t.data();
    const F *a = p + (i * N3 + j) * N3, *b = p + (i * N3 + j1) * N3, *c = p + (i1 * N3 + j) * N3, *d = p + (i1 * N3 + j1) * N3;
    F q0 = mix(mix(a[k], a[k1], z), mix(b[k], b[k1], z), y), q1 = mix(mix(c[k], c[k1], z), mix(d[k], d[k1], z), y);
    return mix(q0, q1, x);
}
static void make_worley(vector<F>& out, int cells, uint32_t seed) {
    out.resize((size_t)N3 * N3 * N3);
    vector<V3> pt(cells * cells * cells);
    for (size_t i = 0; i < pt.size(); i++) pt[i] = {rnd(seed + 3 * i), rnd(seed + 3 * i + 1), rnd(seed + 3 * i + 2)};
#pragma omp parallel for
    for (int i = 0; i < N3; i++) for (int j = 0; j < N3; j++) for (int k = 0; k < N3; k++) {
        F x = (F)i * cells / N3, y = (F)j * cells / N3, z = (F)k * cells / N3, sum = 0;
        int a = (int)x, b = (int)y, c = (int)z;
        for (int u = -1; u < 2; u++) for (int v = -1; v < 2; v++) for (int w = -1; w < 2; w++) {
            int A = (a + u + cells) % cells, B = (b + v + cells) % cells, C = (c + w + cells) % cells;
            V3 q = pt[(A * cells + B) * cells + C];
            F dx = a + u + q.x - x, dy = b + v + q.y - y, dz = c + w + q.z - z;
            sum += std::exp(-11 * (dx * dx + dy * dy + dz * dz));
        }
        F best = max(0.f, -std::log(sum) / 11);                                 // 谷を少しだけ丸める (筋状の割れ目を防ぐ)
        out[(i * N3 + j) * N3 + k] = std::sqrt(max(0.f, 1 - best / 1.15f));     // 丸い瘤と鋭い谷
    }
}
static void make_perlin(vector<F>& out, int freq, int oct, uint32_t seed) {
    out.assign((size_t)N3 * N3 * N3, 0);
    F amp = 1, tot = 0;
    for (int o = 0; o < oct; o++, freq *= 2, amp *= 0.55f) {
        tot += amp * amp;
#pragma omp parallel for
        for (int i = 0; i < N3; i++) for (int j = 0; j < N3; j++) for (int k = 0; k < N3; k++) {
            F x = (F)i * freq / N3, y = (F)j * freq / N3, z = (F)k * freq / N3;
            int a = (int)x, b = (int)y, c = (int)z;
            x -= a; y -= b; z -= c;
            F r = 0;
            for (int u = 0; u < 8; u++) {
                int du = u & 1, dv = (u >> 1) & 1, dw = u >> 2;
                uint32_t h = seed + o * 7919 + (((a + du) % freq) * freq + (b + dv) % freq) * freq + (c + dw) % freq;
                F gz = 2 * rnd(h * 2) - 1, ph = 2 * PI * rnd(h * 2 + 1), gr = std::sqrt(1 - gz * gz);
                auto f = [](F t) { return t * t * t * (t * (t * 6 - 15) + 10); };
                F w = (du ? f(x) : 1 - f(x)) * (dv ? f(y) : 1 - f(y)) * (dw ? f(z) : 1 - f(z));
                r += w * ((x - du) * gr * std::cos(ph) + (y - dv) * gr * std::sin(ph) + (z - dw) * gz);
            }
            out[(i * N3 + j) * N3 + k] += amp * r;
        }
    }
    for (auto& v : out) v *= 3.6f / std::sqrt(tot);                              // おおよそ -1..1
}

// ---------------------------------------------------------------- 雲の骨格 (球の滑らかな和の符号付き距離)
struct Level { F dx, half; int n, nz; vector<int16_t> f; int gn, gz; F gdx; vector<F> ts, tu, td; bool wrap; };
static Level LV[2];
static const F ZLO = -200.f, FS = 8.f, KS = 13.f, MARGIN = 320.f, DZG = 100.f;
static V3 SUN; static F KEXT = 0.045f;
static vector<F> WISP;                               // ちぎれ雲の (x, y, 半径)

static inline F lookup(const Level& L, V3 p) {
    F x = (p.x + L.half) / L.dx - 0.5f, y = (p.y + L.half) / L.dx - 0.5f, z = (p.z - ZLO) / L.dx - 0.5f;
    if (z < 0 || z > L.nz - 1.001f) return -MARGIN;
    F fx = std::floor(x), fy = std::floor(y); int i = (int)fx, j = (int)fy, k = (int)z;
    if (!L.wrap && (i < 0 || j < 0 || i > L.n - 2 || j > L.n - 2)) return -MARGIN;
    int m = L.n - 1; x -= fx; y -= fy; z -= k;
    const int16_t* d = L.f.data(); size_t nz = L.nz, n = L.n;
    const int16_t *a = d + ((i & m) * n + (j & m)) * nz + k, *b = d + ((i & m) * n + ((j + 1) & m)) * nz + k,
                  *c = d + (((i + 1) & m) * n + (j & m)) * nz + k, *e = d + (((i + 1) & m) * n + ((j + 1) & m)) * nz + k;
    F q0 = mix(mix(a[0], a[1], z), mix(b[0], b[1], z), y), q1 = mix(mix(c[0], c[1], z), mix(e[0], e[1], z), y);
    return mix(q0, q1, x) * (1 / FS);
}
static inline const Level& level_of(V3 p) { return max(std::fabs(p.x), std::fabs(p.y)) < LV[0].half - 60 ? LV[0] : LV[1]; }
static F gtri(const Level& L, const vector<F>& g, V3 p) {
    F x = (p.x + L.half) / L.gdx - 0.5f, y = (p.y + L.half) / L.gdx - 0.5f, z = min(max((p.z - ZLO) / DZG - 0.5f, 0.f), L.gz - 1.001f);
    F fx = std::floor(x), fy = std::floor(y); int m = L.gn - 1, i = (int)fx, j = (int)fy, k = (int)z; x -= fx; y -= fy; z -= k;
    if (!L.wrap) { i = min(max(i, 0), L.gn - 2); j = min(max(j, 0), L.gn - 2); }
    auto at = [&](int a, int b, int c) { return g[(((size_t)(a & m)) * L.gn + (b & m)) * L.gz + c]; };
    F r = 0;
    for (int u = 0; u < 8; u++) r += at(i + (u & 1), j + ((u >> 1) & 1), k + (u >> 2)) * ((u & 1) ? x : 1 - x) * ((u & 2) ? y : 1 - y) * ((u & 4) ? z : 1 - z);
    return r;
}
static void raster(Level& L, const F* sp, int ns, F rmin) {
    L.f.assign((size_t)L.n * L.n * L.nz, 0);
    const int SL = 32;
    vector<vector<int>> bin(L.n / SL);
    F period = 2 * L.half;
    auto marg = [](F r) { return min(MARGIN, 1.3f * r + 90); };
    for (int s = 0; s < ns; s++) {
        if (sp[s * 4 + 3] < rmin) continue;
        F r = sp[s * 4 + 3], e = r + marg(r), w = SL * L.dx;
        int a = (int)std::floor((sp[s * 4] - e + L.half) / w), b = (int)std::floor((sp[s * 4] + e + L.half) / w);
        for (int i = a; i <= b; i++) if (L.wrap) bin[((i % (int)bin.size()) + bin.size()) % bin.size()].push_back(s); else if (i >= 0 && i < (int)bin.size()) bin[i].push_back(s);
    }
#pragma omp parallel
    {
        vector<F> ac((size_t)SL * L.n * L.nz);
#pragma omp for schedule(dynamic)
        for (int sl = 0; sl < L.n / SL; sl++) {
            std::fill(ac.begin(), ac.end(), std::exp(-MARGIN / KS));
            for (int s : bin[sl]) {
                F cx = sp[s * 4], cy = sp[s * 4 + 1], cz = sp[s * 4 + 2], r = sp[s * 4 + 3], e = r + marg(r);
                F x0 = sl * SL * L.dx - L.half;
                if (L.wrap) cx -= period * std::round((cx - (x0 + SL * L.dx / 2)) / period);
                int i0 = max(0, (int)std::floor((cx - e - x0) / L.dx)), i1 = min(SL - 1, (int)std::ceil((cx + e - x0) / L.dx));
                int j0 = (int)std::floor((cy - e + L.half) / L.dx), j1 = (int)std::ceil((cy + e + L.half) / L.dx);
                int k0 = max(0, (int)std::floor((cz - e - ZLO) / L.dx)), k1 = min(L.nz - 1, (int)std::ceil((cz + e - ZLO) / L.dx));
                if (!L.wrap) { j0 = max(j0, 0); j1 = min(j1, L.n - 1); }
                for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) {
                    F dx = x0 + (i + 0.5f) * L.dx - cx, dy = (j + 0.5f) * L.dx - L.half - cy, q = dx * dx + dy * dy;
                    if (q > e * e) continue;
                    F* o = &ac[((size_t)i * L.n + ((j + L.n) & (L.n - 1))) * L.nz];
                    for (int k = k0; k <= k1; k++) { F dz = ZLO + (k + 0.5f) * L.dx - cz; o[k] += std::exp(min((r - std::sqrt(q + dz * dz)) / KS, 55.f)); }
                }
            }
            int16_t* o = &L.f[(size_t)sl * SL * L.n * L.nz];
            for (size_t i = 0; i < ac.size(); i++) o[i] = (int16_t)(min(std::log(ac[i]) * KS, 3000.f) * FS);
        }
    }
}
// 光の届きにくさの粗い格子: 太陽へ、真上へ、真下への光学的深さ
static void light_grids(Level& L) {
    L.gz = 32; size_t sz = (size_t)L.gn * L.gn * L.gz; L.ts.assign(sz, 0); L.tu.assign(sz, 0); L.td.assign(sz, 0);
    auto rho = [&](V3 p) { return p.z < 0 ? 0.f : ss(lookup(L, p), -25, 65) * 0.9f; };
    auto id = [&](int i, int j, int k) { return ((size_t)i * L.gn + j) * L.gz + k; };
    for (int k = L.gz - 1; k >= 0; k--) {
        F z = ZLO + (k + 0.5f) * DZG;
#pragma omp parallel for
        for (int i = 0; i < L.gn; i++) for (int j = 0; j < L.gn; j++) {
            V3 p = {(i + 0.5f) * L.gdx - L.half, (j + 0.5f) * L.gdx - L.half, z};
            F a = 0, b = 0, ds = DZG / SUN.z;
            for (int q = 0; q < 5; q++) a += rho(p + SUN * (ds * (q + 0.5f) / 5));
            for (int q = 0; q < 2; q++) b += rho(p + V3{0, 0, DZG * (q + 0.5f) / 2});
            a *= ds / 5 * KEXT; b *= DZG / 2 * KEXT;
            if (k < L.gz - 1) { a += gtri(L, L.ts, p + SUN * ds); b += L.tu[id(i, j, k + 1)]; }
            L.ts[id(i, j, k)] = a; L.tu[id(i, j, k)] = b;
        }
    }
#pragma omp parallel for
    for (int i = 0; i < L.gn; i++) for (int j = 0; j < L.gn; j++) {
        F t0 = L.tu[id(i, j, 0)];
        for (int k = 0; k < L.gz; k++) L.td[id(i, j, k)] = max(0.f, t0 - L.tu[id(i, j, k)]);
    }
    for (auto* g : {&L.tu, &L.td}) for (int it = 0; it < 2; it++) {               // 空は広がって見えるので水平に均す
        vector<F> o(sz);
#pragma omp parallel for
        for (int i = 0; i < L.gn; i++) for (int j = 0; j < L.gn; j++) for (int k = 0; k < L.gz; k++) {
            F s = 0; int m = L.gn - 1;
            for (int u = -1; u < 2; u++) for (int v = -1; v < 2; v++) s += std::log1p((*g)[id((i + u) & m, (j + v) & m, k)]);
            o[id(i, j, k)] = std::expm1(s / 9);
        }
        g->swap(o);
    }
}
extern "C" void sky_clouds(const F* sp, int ns, const F* sun, F kext, uint32_t seed, const F* wisp, int nw) {
    WISP.assign(wisp, wisp + nw * 3);
    SUN = {sun[0], sun[1], sun[2]}; KEXT = kext;
    make_worley(gB, 8, seed); make_worley(gW, 9, seed + 99991); make_perlin(gP, 5, 4, seed + 5);
    LV[0].dx = 25; LV[0].n = 1024; LV[0].nz = 128; LV[0].half = 12800; LV[0].gn = 256; LV[0].gdx = 100; LV[0].wrap = false;
    LV[1].dx = 50; LV[1].n = 2048; LV[1].nz = 64; LV[1].half = 51200; LV[1].gn = 512; LV[1].gdx = 200; LV[1].wrap = true;
    raster(LV[0], sp, ns, 0); raster(LV[1], sp, ns, 45);
    light_grids(LV[0]); light_grids(LV[1]);
}

// ---------------------------------------------------------------- 密度: 骨格 + 瘤 6 段 + ほつれ
static const int OC = 7;
static const F CELL[OC] = {460, 205, 96, 43, 19.5f, 9.0f, 4.2f}, AMP[OC] = {92, 72, 54, 29, 14, 6.8f, 3.2f};
static const F RT[4][9] = {{.36f, .48f, -.8f, -.8f, .6f, 0, .48f, .64f, .6f}, {.8f, .6f, 0, -.36f, .48f, .8f, .48f, -.64f, .6f},
                           {.6f, 0, .8f, 0, 1, 0, -.8f, 0, .6f}, {.707f, .5f, .5f, -.707f, .5f, .5f, 0, -.707f, .707f}};
struct Den { F rho, d, b, w; };                    // 密度、縁からの深さ、瘤の高まり (谷 0 山 1)、ほつれ具合
static inline F reach(F f) { return f + 108; }
static Den density(V3 p, F f, F px, int maxo) {
    Den r = {0, -1, 0.5f, 0};
    // ほつれる場所: 低い周波数のむら + 雲底の近く
    F lo = tri(gP, p.x * 0.0135f + 11, p.y * 0.0135f + 31, p.z * 0.0135f);
    F hz = sat(p.z / 1500);
    F ws = sat(0.06f + 0.66f * lo - 0.22f * hz + 0.95f * (1 - ss(p.z, 0, 260)));
    F thin = 1;
    for (size_t i = 0; i < WISP.size(); i += 3) {        // ちぎれ雲は全体をほつれさせる
        F dx = p.x - WISP[i], dy = p.y - WISP[i + 1], q = (dx * dx + dy * dy) / (WISP[i + 2] * WISP[i + 2]);
        if (q < 2.2f) { F a = 1 - ss(q, 1.5f, 2.2f); ws = max(ws, 0.95f * a); thin = 1 - 0.72f * a; }
    }
    // 渦による歪み
    F k1 = 128 / (5 * 210.f), k2 = 128 / (5 * 52.f);
    V3 c1 = {tri(gP, p.x * k1, p.y * k1, p.z * k1), tri(gP, p.y * k1 + 37, p.z * k1 + 11, p.x * k1 + 5), tri(gP, p.z * k1 + 71, p.x * k1 + 53, p.y * k1 + 23)};
    F a1 = 26 + 34 * ws;
    V3 q = {p.x + a1 * c1.x, p.y + a1 * c1.y, p.z + a1 * 0.7f * c1.z};
    if (px < 25) {
        F a2 = 4 + 13 * ws;
        q.x += a2 * tri(gP, q.y * k2 + 3, q.z * k2 + 91, q.x * k2 + 17); q.y += a2 * tri(gP, q.z * k2 + 47, q.x * k2 + 13, q.y * k2 + 77);
        q.z += a2 * tri(gP, q.x * k2 + 29, q.y * k2 + 61, q.z * k2 + 101);
    }
    F D = 0, B = 0, Bw = 0, am = 1 - 0.55f * ws, af = 1 - 0.88f * ws;
    for (int o = 0; o < maxo; o++) {
        if (CELL[o] < 1.6f * px) break;
        const F* m = RT[o & 3]; F s = 16.f / CELL[o];
        V3 u = {(m[0] * q.x + m[1] * q.y + m[2] * q.z) * s + o * 41.7f, (m[3] * q.x + m[4] * q.y + m[5] * q.z) * s + o * 17.3f, (m[6] * q.x + m[7] * q.y + m[8] * q.z) * s + o * 73.1f};
        F b = (o & 1) ? tri(gW, u.x * 1.f, u.y, u.z) : tri(gB, u.x, u.y, u.z);
        F bb = b - 0.72f;
        D += AMP[o] * bb * (o < 2 ? 1 : o < 4 ? am : af);
        F w = o < 1 ? 0.6f : o < 4 ? 1.f : 0.5f; B += w * b; Bw += w;
    }
    r.b = Bw > 0 ? B / Bw : 0.75f;
    // 平らな雲底 (ゆるくうねる)
    F un = 34 * tri(gP, p.x * 0.031f + 7, p.y * 0.031f, 9) + 16 * c1.x;
    F fb = (p.z - 30 - un) * 1.4f + 0.45f * D;
    F d = f + D;
    d = d < fb ? d - 6 * std::exp(-(fb - d) / 12) : fb - 6 * std::exp(-(d - fb) / 12);
    // ほつれ: 引き延ばした細かい乱れで削る
    F w = mix(17, 105, ws * ws);
    if (ws > 0.03f && d < w * 1.6f) {
        F k = 128 / (5 * 64.f);
        F e = 0.62f * tri(gP, q.x * k * 0.55f, q.y * k * 0.8f, q.z * k) + 0.38f * tri(gP, q.y * k * 2.7f + 5, q.x * k * 2.1f, q.z * k * 2.7f);
        d += ws * 58 * (e - 0.22f);
    }
    r.d = d; r.w = ws;
    if (d <= 0) return r;
    F t = sat(d / w);
    r.rho = t * t * (3 - 2 * t) * (0.72f + 0.28f * hz) * mix(1, 0.62f, ws * (1 - t)) * thin;
    return r;
}
static F light_tau(const Level& L, V3 p, F px, F jit, F& nearT) {
    static const F E[8] = {0, 9, 24, 50, 95, 170, 290, 460};
    F t = 0;
    for (int j = 0; j < 7; j++) {
        F h = E[j + 1] - E[j]; V3 q = p + SUN * (E[j] + h * (0.25f + 0.5f * jit));
        F f = lookup(L, q);
        if (reach(f) > 0) t += density(q, f, max(px, h * 0.35f), 6).rho * h * KEXT;
        if (j == 2) nearT = t;
        if (t > 26) return t;
    }
    return t + gtri(L, L.ts, p + SUN * 460);
}

// ---------------------------------------------------------------- 空全体
struct Par { F E0, ambx[3], gnd[3], sunL[3], cirL[3], haze[3], hcor[3], hmean[3], sunaz, sunel, expo; };
extern "C" void sky_render(int W, int y0, int y1, int spp, const Par* P, const F* IR, const F* IM, int ne, int na, const F* cir, int cn, F chalf, F* out) {
    int H = W / 2; F pxr = PI / H;
    auto sky = [&](F el, F dph, F mu, F* o) {
        F u = std::sqrt(max(el, 0.f) / (PI / 2)) * (ne - 1), a = std::fabs(dph) / PI * (na - 1);
        int i = min((int)u, ne - 2), j = min((int)a, na - 2); u -= i; a -= j;
        F pr = 3 / (16 * PI) * (1 + mu * mu), pm = 0.90f * hg(mu, 0.70f) + 0.10f * hg(mu, 0.93f), ms = 0.55f / (4 * PI);
        static const F kc[3] = {0.04f, -0.052f, 0.02f}; F hc = std::exp(-std::fabs(el) / 0.12217f), hk = std::exp(-el * el / (0.095f * 0.095f));
        for (int c = 0; c < 3; c++) {
            auto g = [&](const F* t) { return mix(mix(t[(i * na + j) * 3 + c], t[(i * na + j + 1) * 3 + c], a), mix(t[((i + 1) * na + j) * 3 + c], t[((i + 1) * na + j + 1) * 3 + c], a), u); };
            o[c] = P->E0 * (g(IR) * (pr + ms) + g(IM) * (pm + ms)) * (1 + hc * kc[c]) * (1 + hk * (P->hcor[c] - 1));
        }
    };
    auto ray = [&](F el, F az, uint32_t seed, F* res) {
        F dph = std::remainder(az - P->sunaz, 2 * PI), ce = std::cos(el);
        V3 d = {ce * std::cos(az), ce * std::sin(az), std::sin(el)}; F mu = dot(d, SUN);
        if (el < 0.0f) {                            // 地平線の下: 霞に溶けていく低い土地と水面
            F hzc[3]; F m0 = std::cos(dph) * std::cos(P->sunel); sky(0.0035f, dph, m0, hzc);
            F s = max(-d.z, 1e-4f), dist = 85 / s, x = dist * d.x / ce, y = dist * d.y / ce;
            F lod = 1 / (1 + dist * dist / (2600.f * 2600.f)), near_ = ss(dist, 95, 260);
            F n1 = tri(gP, x * 0.030f, y * 0.030f, 3) * near_ * lod, n2 = tri(gP, y * 0.0071f + 9, x * 0.0071f, 40) * near_;
            F t = std::exp(-dist / 2500), wet = ss(n2, 0.0f, 0.5f) * 0.6f, kh = std::exp(el / 0.05f);
            for (int c = 0; c < 3; c++) {
                static const F gn[3] = {0.62f, 0.71f, 0.68f};
                F land = P->gnd[c] * gn[c] * (0.94f + 0.24f * n1), water = P->ambx[c] * 0.27f + P->hmean[c] * 0.07f;
                F g = mix(land, water, wet), h = mix(0.56f * P->hmean[c] + 0.34f * P->ambx[c], hzc[c], kh);   // 見下ろすほど太陽側の輝きから離れる
                res[c] = g * t + h * (1 - t);
            }
            return;
        }
        F clear[3], col[3]; sky(max(el, 0.0035f), dph, mu, clear); std::memcpy(col, clear, sizeof(col));
        // 巻雲 (9 km の薄い層)
        F mz = d.z; auto dist_to = [&](F h) { return -R0 * mz + std::sqrt(R0 * mz * R0 * mz + 2 * R0 * h + h * h); };
        {
            F t = dist_to(9000), x = (d.x * t + chalf) / (2 * chalf) * cn - 0.5f, y = (d.y * t + chalf) / (2 * chalf) * cn - 0.5f;
            if (x > 1 && y > 1 && x < cn - 2 && y < cn - 2) {
                int i = (int)x, j = (int)y; x -= i; y -= j;
                F v = mix(mix(cir[(size_t)i * cn + j], cir[(size_t)i * cn + j + 1], y), mix(cir[(size_t)(i + 1) * cn + j], cir[(size_t)(i + 1) * cn + j + 1], y), x);
                F a = 1 - std::exp(-v * (1 + 0.5f * min(1 / max(mz, 0.2f) - 1, 3.f))), ph = 0.34f * hg(mu, 0.72f) + 0.66f * 1.7f / (4 * PI);
                for (int c = 0; c < 3; c++) { F ex = std::exp(-t * P->haze[c] * 0.42f); F Lc = P->cirL[c] * ph + P->ambx[c] * 0.34f; col[c] = mix(col[c], Lc * ex + clear[c] * (1 - ex), a * 0.93f); }
            }
        }
        if (el > 0.0055f) {
            F t = dist_to(BASE - 60), t1 = min(dist_to(BASE + 2750), 105e3f), T = 1, C[3] = {0, 0, 0}, wd = 0, ws = 0; 
            uint32_t n = seed; F ph[8], g = 0.84f;
            static const F AI[8] = {1.f, .74f, .56f, .41f, .28f, .18f, .11f, .06f}, BI[8] = {1.f, .48f, .24f, .12f, .062f, .033f, .018f, .010f};
            for (int i = 0; i < 8; i++, g *= 0.62f) ph[i] = AI[i] * (0.80f * hg(mu, g) + 0.20f * hg(mu, -0.25f * g));
            ph[0] = min(ph[0], 1.5f);
            t += rnd(n++) * 8;
            for (int it = 0; it < 1400 && t < t1 && T > 0.012f; it++) {
                V3 p = d * t; p.z += (p.x * p.x + p.y * p.y) / (2 * R0) - BASE;
                const Level& L = level_of(p); F f = lookup(L, p), px = t * pxr, fine = max(px * 0.9f, 6.5f);
                if (reach(f) < 0) { t += max(-reach(f) * 0.85f, fine); continue; }
                Den q = density(p, f, px, OC);
                if (q.rho <= 0.002f) { t += max(-q.d * 0.35f, fine) * (0.8f + 0.4f * rnd(n++)); continue; }
                F ds = fine * (1 + 2.5f * (1 - T)) * (q.rho < 0.25f ? 1.5f : 1.f), nt = 0;
                F ts = light_tau(L, p, px, rnd(n++), nt);
                F tu = gtri(L, L.tu, p + V3{0, 0, 70}), td = gtri(L, L.td, p + V3{0, 0, -50});
                F ms = 0.42f + 0.58f * (1 - std::exp(-0.16f * (ts + tu + td)));    // 薄い雲は多重散乱が育たない
                F S = ph[0] * std::exp(-ts); for (int i = 1; i < 8; i++) S += ms * ph[i] * std::exp(-BI[i] * ts);
                // 厚い雲の拡散反射は面の向きで変わる: 太陽側へ進んだときの浅くなり方 = cos。2 つの尺度で見る
                {
                    F co = 0, h[2] = {max(13.f, 1.6f * px), max(52.f, 4.f * px)}; static const F wt[2] = {0.62f, 0.38f};
                    for (int i = 0; i < 2; i++) {
                        V3 g = p + SUN * h[i]; F fg = lookup(L, g), dg = fg > -240 ? density(g, fg, i ? max(px, 14.f) : px, OC).d : fg;
                        co += wt[i] * min(max((q.d - dg) / h[i], -1.2f), 1.2f);
                    }
                    F lam = sat(0.30f + 0.70f * co), fac = mix(1.f, 0.29f + 1.19f * lam, (0.35f + 0.65f * ms) * (1 - 0.65f * q.w));
                    F s0 = ph[0] * std::exp(-ts); S = s0 + (S - s0) * fac;
                }
                // 粉砂糖効果: 浅く薄い所は多重散乱が足りず沈む (逆光側では弱める)
                F pw = 1 - (0.58f - 0.40f * max(mu, 0.f)) * std::exp(-1.6f * (nt + q.rho * 0.6f));
                S *= pw;
                // 谷は空を見る立体角が小さい
                F crev = mix(0.52f, 1.10f, ss(q.b, 0.42f, 0.90f)), hf = sat(p.z / 2000);
                F up = crev * (0.10f + 0.90f / (1 + 0.24f * tu)) * (0.72f + 0.28f * hf), dn = crev * 0.85f / (1 + 0.12f * td), sk = mix(0.74f, 1.07f, ss(q.b, 0.4f, 0.9f));
                F s = 1 - std::exp(-q.rho * KEXT * ds), w = T * s;
                for (int c = 0; c < 3; c++) C[c] += w * (P->sunL[c] * S * sk + P->ambx[c] * up * 0.66f + P->gnd[c] * dn * 0.55f);
                wd += w * t; ws += w; T *= 1 - s; t += ds;
            }
            F A = 1 - T;
            if (A > 0.001f) {
                if (T < 0.013f) { for (F& v : C) v /= A; A = 1; }
                F D = wd / ws, fd = ss(el, 0.0055f, 0.026f);
                for (int c = 0; c < 3; c++) { F h = std::exp(-D * P->haze[c]); col[c] = col[c] * (1 - A * fd) + (C[c] * h + clear[c] * A * (1 - h)) * fd; }
            }
        }
        for (int c = 0; c < 3; c++) res[c] = col[c];
    };
#pragma omp parallel for schedule(dynamic, 1)
    for (int y = y0; y < y1; y++) for (int x = 0; x < W; x++) {
        F s[3] = {0, 0, 0};
        for (int k = 0; k < spp; k++) {
            uint32_t h = hsh((uint32_t)y * 73856093u ^ (uint32_t)x * 19349663u ^ (uint32_t)k * 83492791u);
            F jx = spp > 1 ? (k + rnd(h)) / spp : 0.5f, jy = spp > 1 ? (((k * 5 + 1) % spp) + rnd(h + 1)) / spp : 0.5f, r[3];
            ray(PI / 2 - (y + jy) * pxr, ((x + jx) / W - 0.5f) * 2 * PI, h + 7, r);
            for (int c = 0; c < 3; c++) s[c] += r[c];
        }
        for (int c = 0; c < 3; c++) out[((size_t)(y - y0) * W + x) * 3 + c] = s[c] / spp;
    }
}

// ---------------------------------------------------------------- 巻雲の繊維を一本ずつ引く
// fib: x, y, 向き, 長さ, 幅, 濃さ, 鉤の曲がり, 種 (8 列)
extern "C" void sky_cirrus(const F* fib, int nf, int n, F half, F* out) {
    F px = 2 * half / n; const int SL = 256;
    auto n1 = [](F x, uint32_t s) { F f = std::floor(x); x -= f; x = x * x * (3 - 2 * x); return mix(rnd(s + (int)f), rnd(s + (int)f + 1), x); };
#pragma omp parallel for schedule(dynamic)
    for (int sl = 0; sl < n / SL; sl++) for (int q = 0; q < nf; q++) {
        const F* b = fib + q * 8; F lo = sl * SL * px - half, hi = lo + SL * px;
        if (b[0] + b[3] * 1.1f < lo || b[0] - b[3] * 1.1f > hi) continue;
        F x = b[0], y = b[1], L = b[3], st = max(b[4] * 0.5f, px * 0.9f); uint32_t sd = (uint32_t)b[7] * 131u;
        for (F s = 0; s < L; s += st) {
            F u = s / L, th = b[2] + b[6] * std::exp(-u / 0.10f) + 0.16f * tri(gP, x * 0.00125f + 5, y * 0.00125f + 60, 77) + 0.05f * tri(gP, x * 0.007f, y * 0.007f, 20);
            x += st * std::cos(th); y += st * std::sin(th);
            F w = b[4] * (0.65f + 1.5f * u) / px, R = min(2.4f * w + 1, 22.f);
            F X = (x + half) / px - 0.5f, Y = (y + half) / px - 0.5f;
            if (X < sl * SL - R || X > (sl + 1) * SL + R) continue;
            F o = b[5] * ss(u, 0, 0.22f) * std::pow(1 - u, 1.35f) * (0.25f + 1.1f * n1(u * 4.3f, sd)) * (0.5f + 0.9f * n1(u * 17, sd + 50)) * st / (w * px);
            if (o < 1e-5f) continue;
            int i0 = max(sl * SL, (int)std::ceil(X - R)), i1 = min((sl + 1) * SL - 1, (int)std::floor(X + R)), j0 = max(0, (int)std::ceil(Y - R)), j1 = min(n - 1, (int)std::floor(Y + R));
            F iw = 1 / (w * w), cut = std::exp(-0.5f * R * R * iw);
            for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) { F r = ((i - X) * (i - X) + (j - Y) * (j - Y)) * iw; F v = std::exp(-0.5f * r) - cut; if (v > 0) out[(size_t)i * n + j] += o * v * 0.40f; }
        }
    }
}
