package dev.shirushi.lab;

import dev.shirushi.engine.fx.FxWorld;
import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.math.Noise;
import dev.shirushi.engine.math.Rand;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** 小さなボクセルの庭。足場の高さは y=0。+Z 方向に標的、右手に段差と石垣、左手に池。 */
final class LabWorld implements FxWorld {
    static final int R = 40, H = 24, BASE = -6;
    static final int AIR = 0, GRASS = 1, DIRT = 2, STONE = 3, LOG = 4, LEAF = 5, WATER = 6, PLANK = 7, SAND = 8;
    private static final int[] COLOR = {0, 0x6E9A44, 0x86623F, 0x7D7D7D, 0x6A5232, 0x4C7A2C, 0x3A62C8, 0x9C7C4A, 0xD9CC98};
    private final byte[][][] b = new byte[R * 2][H][R * 2];
    boolean night;
    Tex atlas;
    final TreeSet<String> sounds = new TreeSet<>();

    static final class Debris { double x, y, z; float vx, vy, vz, size, life, age, rx, ry; int color; }

    final List<Debris> debris = new ArrayList<>();

    LabWorld(boolean flat) {
        for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) {
            int top = -1;
            if (!flat) {
                float d = (float) Math.hypot(x, z - 4);
                float hill = Math.max(0, d - 17) * 0.16f + Noise.fbm(x * 0.07f, 3, z * 0.07f, 3) * Math.max(0, d - 14) * 0.22f;
                top += Math.max(0, Math.round(hill));
                if (x >= 9 && x < 16 && z > 0 && z < 12) top = Math.max(top, x >= 12 ? 1 : 0);
            }
            for (int y = BASE; y <= top; y++) set(x, y, z, y == top ? GRASS : y > top - 3 ? DIRT : STONE);
        }
        if (flat) return;
        for (int x = -15; x <= -9; x++) for (int z = 3; z <= 10; z++) { // 池
            double d = Math.pow((x + 12) / 3.6, 2) + Math.pow((z - 6.5) / 4.0, 2);
            if (d < 1) { set(x, -1, z, WATER); set(x, -2, z, d < 0.5 ? WATER : SAND); set(x, -3, z, SAND); }
        }
        for (int x = -6; x <= 6; x++) for (int y = 0; y < (x % 3 == 0 ? 4 : 3); y++) set(x, y, 21, STONE); // 奥の石垣
        tree(-9, 14, 5); tree(9, 17, 6); tree(-16, -4, 6); tree(17, -7, 5); tree(-7, -14, 5);
    }

    private void tree(int x, int z, int h) {
        int g = 0;
        while (get(x, g, z) != AIR) g++;
        for (int y = 0; y < h; y++) set(x, g + y, z, LOG);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = h - 3; dy <= h; dy++) {
            int r = dy >= h - 1 ? 1 : 2;
            if (Math.abs(dx) > r || Math.abs(dz) > r || (Math.abs(dx) == r && Math.abs(dz) == r && ((dx * 7 + dz * 13 + dy) & 1) == 0)) continue;
            if (get(x + dx, g + dy, z + dz) == AIR) set(x + dx, g + dy, z + dz, LEAF);
        }
    }

    void set(int x, int y, int z, int v) { if (in(x, y, z)) b[x + R][y - BASE][z + R] = (byte) v; }

    int get(int x, int y, int z) { return in(x, y, z) ? b[x + R][y - BASE][z + R] : AIR; }

    private static boolean in(int x, int y, int z) { return x >= -R && x < R && z >= -R && z < R && y >= BASE && y < BASE + H; }

    private static boolean solid(int t) { return t != AIR && t != WATER; }

    // ---- 描画 ----

    /** 16pxの簡単な地形テクスチャ。横に種類が並ぶ。 */
    void makeAtlas() {
        int n = 10, s = 16;
        ByteBuffer px = MemoryUtil.memAlloc(n * s * s * 4);
        for (int t = 0; t < n; t++) for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
            Rand r = new Rand(t * 9176L + y * 131L + x * 7919L);
            float k = 0.86f + r.next() * 0.24f;
            int c = t == 9 ? COLOR[DIRT] : COLOR[Math.min(t, COLOR.length - 1)], a = 255;
            if (t == 9 && y < 3 + r.nextInt(2)) { c = COLOR[GRASS]; }
            if (t == STONE) k = 0.88f + 0.2f * (Noise.fbm(x * .3f, y * .5f, 2, 2) * .5f + .5f);
            if (t == LOG) k = 0.72f + 0.34f * ((x * 5 + (y >> 3)) % 4) / 3f;
            if (t == PLANK) k = (y % 4 == 3 ? 0.68f : 0.92f) + r.next() * 0.08f;
            if (t == LEAF) { k = 0.62f + r.next() * 0.5f; if (r.next() < 0.18f) a = 0; }
            if (t == WATER) { k = 0.9f + 0.12f * MathX.sin(x * .8f + y * .4f); }
            int o = (y * n * s + t * s + x) * 4;
            px.put(o, (byte) Math.min(255, ((c >> 16) & 255) * k)).put(o + 1, (byte) Math.min(255, ((c >> 8) & 255) * k)).put(o + 2, (byte) Math.min(255, (c & 255) * k)).put(o + 3, (byte) a);
        }
        atlas = Tex.of(px, n * s, s, false, false, false);
        MemoryUtil.memFree(px);
    }

    private static final int[][] DIR = {{0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}};
    private static final float[] FACE = {1f, 0.5f, 0.8f, 0.8f, 0.6f, 0.6f};
    private static final int[][][] CORNER = {
            {{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}}, {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
            {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}}, {{1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}},
            {{1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}}, {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}}};

    void emit(SceneDraw d) {
        for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) for (int y = BASE; y < BASE + H; y++) {
            int t = get(x, y, z);
            if (t == AIR) continue;
            for (int f = 0; f < 6; f++) {
                int o = get(x + DIR[f][0], y + DIR[f][1], z + DIR[f][2]);
                if (solid(o) && o != LEAF || o == t || (y == BASE && f == 1)) continue;
                int tile = t == GRASS ? (f == 0 ? GRASS : f == 1 ? DIRT : 9) : t;
                float lower = t == WATER && f == 0 ? 0.12f : 0;
                for (int c = 0; c < 4; c++) {
                    int[] q = CORNER[f][c];
                    float ao = t == WATER ? 1 : ao(x, y, z, f, q);
                    int g = (int) (255 * FACE[f] * ao);
                    float u = (tile + (c == 1 || c == 2 ? 0.999f : 0.001f)) / 10f, v = c < 2 ? 0.999f : 0.001f;
                    d.vertex(x + q[0], y + q[1] - lower, z + q[2], u, v, 0xFF000000 | g << 16 | g << 8 | g, 0, 0, DIR[f][0], DIR[f][1], DIR[f][2]);
                }
            }
        }
    }

    private float ao(int x, int y, int z, int f, int[] q) {
        int[] n = DIR[f];
        int sx = n[0] != 0 ? 0 : q[0] * 2 - 1, sy = n[1] != 0 ? 0 : q[1] * 2 - 1, sz = n[2] != 0 ? 0 : q[2] * 2 - 1;
        int bx = x + n[0], by = y + n[1], bz = z + n[2];
        boolean a, b2, c = solid(get(bx + sx, by + sy, bz + sz));
        if (n[0] != 0) { a = solid(get(bx, by + sy, bz)); b2 = solid(get(bx, by, bz + sz)); }
        else if (n[1] != 0) { a = solid(get(bx + sx, by, bz)); b2 = solid(get(bx, by, bz + sz)); }
        else { a = solid(get(bx + sx, by, bz)); b2 = solid(get(bx, by + sy, bz)); }
        int k = a && b2 ? 3 : (a ? 1 : 0) + (b2 ? 1 : 0) + (c ? 1 : 0);
        return 1f - k * 0.16f;
    }

    void emitDebris(SceneDraw d) {
        for (Debris p : debris) {
            float s = p.size / 2 * (1 - MathX.phase(p.age, p.life * .8f, p.life));
            float c = MathX.cos(p.ry), q = MathX.sin(p.ry);
            for (int f = 0; f < 6; f++) {
                int g = (int) (255 * FACE[f]);
                for (int k = 0; k < 4; k++) {
                    int[] v = CORNER[f][k];
                    float x = (v[0] * 2 - 1) * s, y = (v[1] * 2 - 1) * s, z = (v[2] * 2 - 1) * s;
                    float u = (p.color + (k == 1 || k == 2 ? 0.45f : 0.05f)) / 10f, w = k < 2 ? 0.45f : 0.05f;
                    d.vertex((float) p.x + x * c + z * q, (float) p.y + y, (float) p.z - x * q + z * c, u, w, 0xFF000000 | g << 16 | g << 8 | g, 0, 0, DIR[f][0], DIR[f][1], DIR[f][2]);
                }
            }
        }
    }

    void update(float dt) {
        for (Debris p : debris) {
            p.age += dt; p.vy -= 20 * dt;
            p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; p.ry += p.rx * dt;
            double g = groundY(p.x, p.y, p.z, 1.0, 0.2);
            if (!Double.isNaN(g) && p.y < g + p.size / 2) { p.y = g + p.size / 2; p.vy *= -0.3f; p.vx *= 0.6f; p.vz *= 0.6f; p.rx *= 0.5f; }
        }
        debris.removeIf(p -> p.age >= p.life);
    }

    // ---- FxWorld ----

    @Override public double groundY(double x, double y, double z, double up, double down) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int by = (int) Math.floor(y + up); by >= Math.floor(y - down) - 1; by--)
            if (solid(get(bx, by, bz)) && !solid(get(bx, by + 1, bz)) && by + 1 <= y + up && by + 1 >= y - down) return by + 1;
        return Double.NaN;
    }

    @Override public double ray(Vector3d from, Vector3f dir, double max, Vector3f normal) {
        double px = from.x, py = from.y, pz = from.z;
        int x = (int) Math.floor(px), y = (int) Math.floor(py), z = (int) Math.floor(pz);
        int sx = dir.x > 0 ? 1 : -1, sy = dir.y > 0 ? 1 : -1, sz = dir.z > 0 ? 1 : -1;
        double dx = Math.abs(1 / (dir.x + 1e-12)), dy = Math.abs(1 / (dir.y + 1e-12)), dz = Math.abs(1 / (dir.z + 1e-12));
        double tx = (sx > 0 ? x + 1 - px : px - x) * dx, ty = (sy > 0 ? y + 1 - py : py - y) * dy, tz = (sz > 0 ? z + 1 - pz : pz - z) * dz, t = 0;
        int face = 1;
        while (t <= max) {
            if (solid(get(x, y, z))) {
                if (normal != null) normal.set(face == 0 ? -sx : 0, face == 1 ? -sy : 0, face == 2 ? -sz : 0);
                return t;
            }
            if (tx < ty && tx < tz) { t = tx; tx += dx; x += sx; face = 0; }
            else if (ty < tz) { t = ty; ty += dy; y += sy; face = 1; }
            else { t = tz; tz += dz; z += sz; face = 2; }
        }
        return -1;
    }

    @Override public int groundColor(double x, double y, double z) {
        for (int by = (int) Math.floor(y + 0.2); by > y - 6; by--) { int t = get((int) Math.floor(x), by, (int) Math.floor(z)); if (t != AIR) return COLOR[t]; }
        return 0x808080;
    }

    @Override public Vector3f light(double x, double y, double z, Vector3f out) { return night ? out.set(0.20f, 0.23f, 0.36f) : out.set(1f, 1f, 0.98f); }

    @Override public void sound(String id, double x, double y, double z, float volume, float pitch) { sounds.add(id); }

    @Override public void debris(double x, double y, double z, float vx, float vy, float vz, float size, float life) {
        Debris d = new Debris();
        d.x = x; d.y = y; d.z = z; d.vx = vx; d.vy = vy; d.vz = vz; d.size = size; d.life = life;
        d.rx = (float) Math.sin(x * 91 + z * 37 + vx * 13) * 9;
        int t = get((int) Math.floor(x), (int) Math.floor(y - 0.4), (int) Math.floor(z));
        d.color = t == AIR || t == WATER ? DIRT : t == GRASS ? (((int) (Math.abs(vx) * 100) & 1) == 0 ? DIRT : GRASS) : t;
        debris.add(d);
    }

    @Override public boolean isWater(double x, double y, double z) { return get((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) == WATER; }
}
