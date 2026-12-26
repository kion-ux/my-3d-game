package dev.kiso.ninkai.client.jutsu.mokuton;

import java.util.Arrays;
import java.util.SplittableRandom;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * 木を育てる設計図。幹から枝、枝から小枝へと何度も分かれる骨組みを作り、皮（{@link #wood}）と葉の房（{@link #leaf}）の頂点に直す。
 * どの点も「根元から何番目に生まれるか」(0..1) を持ち、伸びる・太る・しなる・散るは、描く時に GPU が一度に動かす（{@link MoriGl}）。
 * 重い計算なので、別の糸（スレッド）で作ってよい。世界には触らない。
 */
final class Ki {
    /** 皮の頂点: 芯xyz 別の形の芯xyz 芯からの隔たりxyz 向きxyz | u v 生まれ 陰 | しなり 木の番号 種 高さ */
    static final int WOOD = 20;
    /** 葉の頂点: 付け根xyz 生まれ | 樹冠の向きxyz 大きさ | 角xy 種 しなり | 落ちる所xyz 木の番号 */
    static final int LEAF = 16;

    /** 頂点の並び。4つで1面 */
    static final class Buf {
        float[] v = new float[1 << 14];
        int n;

        void add(float... f) {
            if (n + f.length > v.length) v = Arrays.copyOf(v, v.length * 2);
            System.arraycopy(f, 0, v, n, f.length);
            n += f.length;
        }
    }

    /** 地面の高さ（木の根元からの差） */
    interface Ground {
        float at(float x, float z);
    }

    /** 木の性格 */
    static final class Shape {
        int depth = 4;
        int[] rings = {14, 10, 6, 4, 3}, sides = {20, 10, 6, 4, 3}, kids = {4, 5, 4, 3};
        /** 段ごとの長さ・根元の半径・親からの開き(度) */
        float[] length = {12, 14, 8.4F, 4.8F, 2.4F}, radius = {2.1F, 1.05F, 0.46F, 0.18F, 0.065F}, angle = {0, 46, 48, 50, 48};
        /** 曲がり / 上へ向く力 / 先の垂れ */
        float wiggle = 0.16F, up = 0.10F, droop = 0.02F;
        /** 幹のうねり / 根元の広がり / 根の数と長さ */
        float ridge = 0.10F, flare = 1.15F;
        int roots = 9;
        float rootLength = 9;
        /** 小枝1本あたりの葉の房と大きさ、散らす幅 */
        float clusters = 9, leafSize = 0.62F, spread = 0.9F;
        /** 枝先にまとまる、丸い花の雲: 半径 / 1つあたりの房の数 / 縦のつぶれ */
        float puff, fill = 40, flat = 0.62F;
        /** 枝が付き始める所（枝の長さの割合） */
        float first = 0.36F;

        Shape copy() {
            Shape s = new Shape();
            s.depth = depth;
            s.rings = rings.clone();
            s.sides = sides.clone();
            s.kids = kids.clone();
            s.length = length.clone();
            s.radius = radius.clone();
            s.angle = angle.clone();
            s.wiggle = wiggle;
            s.up = up;
            s.droop = droop;
            s.ridge = ridge;
            s.flare = flare;
            s.roots = roots;
            s.rootLength = rootLength;
            s.clusters = clusters;
            s.leafSize = leafSize;
            s.spread = spread;
            s.puff = puff;
            s.fill = fill;
            s.flat = flat;
            s.first = first;
            return s;
        }

        Shape scale(float k) {
            for (int i = 0; i < length.length; i++) {
                length[i] *= k;
                radius[i] *= k;
            }
            rootLength *= k;
            puff *= k;
            return this;
        }
    }

    final Buf wood = new Buf(), leaf = new Buf();
    SplittableRandom rnd;
    /** 一番高い所（木ごと） */
    float top;
    private Shape s;
    private int id, woodFrom, leafFrom;
    private float reach;
    private final Vector3f crown = new Vector3f();
    private Ground ground = (x, z) -> 0;

    Ki(long seed) {
        rnd = new SplittableRandom(seed);
    }

    /** ここから先の乱れを決め直す。姿の良い一本を、いつも同じ形で立てたい時に */
    Ki seed(long seed) {
        rnd = new SplittableRandom(seed);
        return this;
    }

    private float r(float a, float b) {
        return a + (b - a) * (float) rnd.nextDouble();
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** 木を1本。座標は根元が原点 */
    void tree(int id, Shape shape, Ground g) {
        s = shape;
        ground = g;
        this.id = id;
        woodFrom = wood.n;
        leafFrom = leaf.n;
        reach = 0;
        crown.set(0, s.length[0] + s.length[1] * 0.55F, 0);
        roots();
        Vector3f dir = new Vector3f(r(-0.10F, 0.10F), 1, r(-0.10F, 0.10F)).normalize();
        limb(new Vector3f(0, -0.6F, 0), dir, 0, 0, 1, r(0, 6.28F));
        settle(1);
    }

    /** 生まれの順を 0..1 にそろえる。gamma を下げるほど、幹は早く小枝は遅く伸びる */
    private void settle(float gamma) {
        for (int i = woodFrom; i < wood.n; i += WOOD) wood.v[i + 14] = (float) Math.pow(Mth.clamp(wood.v[i + 14] / reach, 0, 1), gamma);
        for (int i = leafFrom; i < leaf.n; i += LEAF) leaf.v[i + 3] = (float) Math.pow(Mth.clamp(leaf.v[i + 3] / reach, 0, 1), gamma);
    }

    /** 直前の {@link #tree} の向きを決める。木の x を (sx,sz) へ、奥 z を (fx,fz) へ写す（左右が入れ替わってもよい） */
    void turn(float sx, float sz, float fx, float fz) {
        for (int i = woodFrom; i < wood.n; i += WOOD) for (int k = 0; k < 12; k += 3) turn(wood.v, i + k, sx, sz, fx, fz);
        for (int i = leafFrom; i < leaf.n; i += LEAF) {
            turn(leaf.v, i, sx, sz, fx, fz);
            turn(leaf.v, i + 4, sx, sz, fx, fz);
            turn(leaf.v, i + 12, sx, sz, fx, fz);
        }
    }

    private static void turn(float[] v, int i, float sx, float sz, float fx, float fz) {
        float x = v[i], z = v[i + 2];
        v[i] = x * sx + z * fx;
        v[i + 2] = x * sz + z * fz;
    }

    // ------------------------------------------------------------ 幹と枝

    private void limb(Vector3f from, Vector3f dir, int level, float birth, float size, float turn) {
        int n = s.rings[level], sides = s.sides[level];
        float len = s.length[level] * size, r0 = s.radius[level] * (float) Math.sqrt(size), r1 = level == s.depth ? 0.004F : r0 * (level == 0 ? 0.66F : 0.34F), seg = len / n;
        Vector3f p = new Vector3f(from), d = new Vector3f(dir), e1 = new Vector3f(), e2 = new Vector3f(), bend = new Vector3f(r(-1, 1), r(-0.4F, 0.4F), r(-1, 1)).mul(s.wiggle);
        Vector3f[] at = new Vector3f[n + 1], way = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            at[i] = new Vector3f(p);
            way[i] = new Vector3f(d);
            if (i % 3 == 2) bend.set(r(-1, 1), r(-0.4F, 0.4F), r(-1, 1)).mul(s.wiggle);
            d.fma(level == 0 ? 0.5F : 1, bend).add(0, level == 0 ? s.up * 0.6F : s.up * (1 - t) - s.droop * level * t, 0).normalize();
            p.fma(seg, d);
        }
        top = Math.max(top, at[n].y);
        float phase = r(0, 6.28F), twist = r(-0.5F, 0.5F);
        tube(at, way, n, sides, i -> {
            float t = i / (float) n;
            return level == 0 ? lerp(r0, r1, (float) Math.pow(t, 0.8)) : lerp(r0, r1, t) * (1 + 0.35F * Math.max(0, 1 - t * 9));
        }, i -> birth + len * i / n, level, phase, twist);
        reach = Math.max(reach, birth + len);
        // 枝分かれ
        if (level < s.depth) {
            int kids = s.kids[level];
            if (level > 0 && size < 0.62F) kids = Math.max(2, kids - 1);
            frame(way[n], e1, e2);
            for (int k = 0; k < kids; k++) {
                float t = level == 0 ? (k == kids - 1 ? 0.99F : r(0.74F, 0.97F)) : lerp(s.first, 0.98F, (k + r(0.1F, 0.9F)) / kids);
                int i = Math.min(n - 1, (int) (t * n));
                float f = t * n - i;
                Vector3f q = new Vector3f(at[i]).lerp(at[i + 1], f), w = new Vector3f(way[i]);
                float az = turn + k * 2.39996F + r(-0.35F, 0.35F), open = s.angle[level + 1] * Mth.DEG_TO_RAD * r(0.72F, 1.22F);
                frame(w, e1, e2);
                Vector3f out = new Vector3f(e1).mul(Mth.cos(az)).fma(Mth.sin(az), e2);
                Vector3f nd = new Vector3f(w).mul(Mth.cos(open)).fma(Mth.sin(open), out).normalize();
                float small = size * r(0.72F, 1.05F) * (level == 0 ? (k == kids - 1 ? 0.72F : 1.06F) : lerp(1.12F, 0.62F, t));
                limb(q, nd, level + 1, birth + len * t, small, r(0, 6.28F));
            }
            // 先はそのまま細い枝へ続く
            if (level > 0) limb(at[n], way[n], level + 1, birth + len, size * 0.92F, r(0, 6.28F));
        }
        if (level == s.depth - 1 && s.puff > 0) cloud(at[n], birth + len, s.puff * lerp(0.75F, 1.1F, size) * r(0.8F, 1.2F));
        if (level >= s.depth - 1 && s.clusters > 0) {
            float many = s.clusters * (level == s.depth ? 1 : 0.7F) * size;
            int m = (int) many + (rnd.nextDouble() < many % 1 ? 1 : 0);
            for (int k = 0; k < m; k++) {
                float t = level == s.depth ? r(0.15F, 1.05F) : r(0.45F, 1);
                int i = Math.min(n - 1, (int) (t * n));
                Vector3f q = new Vector3f(at[i]).lerp(at[i + 1], t * n - i).add(r(-1, 1) * s.spread, r(-0.6F, 0.7F) * s.spread, r(-1, 1) * s.spread);
                bunch(q, birth + len * Math.min(1, t), s.leafSize * r(0.7F, 1.3F), 0.75F + 0.25F * t);
            }
        }
    }

    /** 花の雲。上面は丸く明るく、下は空いていて枝が覗く */
    private void cloud(Vector3f c, float birth, float r) {
        Vector3f d = new Vector3f(), n = new Vector3f();
        for (int k = 0; k < s.fill; k++) {
            float y = r(-0.30F, 1), a = r(0, 6.28F), h = (float) Math.sqrt(1 - y * y), in = (float) Math.sqrt(r(0.55F, 1.08F));
            d.set(Mth.cos(a) * h, y, Mth.sin(a) * h);
            Vector3f q = new Vector3f(c).add(d.x * r * in, d.y * r * s.flat * in, d.z * r * in);
            n.set(q).sub(crown).normalize().mul(0.45F).add(d.x, d.y * 1.2F, d.z).normalize();
            fall(q, new Vector3f(n), birth + r(0, 1.5F), s.leafSize * r(0.75F, 1.3F), 0.9F);
        }
    }

    interface Num {
        float at(int i);
    }

    static void frame(Vector3f w, Vector3f e1, Vector3f e2) {
        e1.set(Math.abs(w.y) > 0.9F ? 1 : 0, Math.abs(w.y) > 0.9F ? 0 : 1, 0);
        e1.fma(-e1.dot(w), w).normalize();
        w.cross(e1, e2).normalize();
    }

    /** 節に沿って皮を巻く。level 0 は縄のようにうねる太い幹で、根元が裾のように広がる */
    void tube(Vector3f[] at, Vector3f[] way, int n, int sides, Num radius, Num birth, int level, float phase, float twist) {
        Vector3f e1 = new Vector3f(), e2 = new Vector3f(), old = new Vector3f();
        float[][] ring = new float[n + 1][];
        float round = Math.max(1, Math.round(radius.at(0) * 6.283F / 3.2F)), along = 0, seed = (float) rnd.nextDouble();
        for (int i = 0; i <= n; i++) {
            Vector3f w = way[i];
            if (i == 0) frame(w, e1, e2);
            else {
                e1.fma(-e1.dot(w), w);
                if (e1.lengthSquared() < 1e-6F) frame(w, e1, e2);
                e1.normalize();
                w.cross(e1, e2).normalize();
                along += old.distance(at[i]);
            }
            old.set(at[i]);
            float r = Math.max(0.003F, radius.at(i)), h = at[i].y, b = birth.at(i);
            float[] f = ring[i] = new float[(sides + 1) * WOOD];
            // 根元: 根へ続く裾。根の数だけ畝が立つ
            float skirt = level == 0 ? s.flare * (float) Math.exp(-Math.max(0, h + 0.4F) / (s.radius[0] * 1.15F)) : 0;
            for (int k = 0; k <= sides; k++) {
                float an = k * Mth.TWO_PI / sides;
                float lobe = 1, dl = 0;
                if (level <= 1) {
                    float a = an * 5 + phase + twist * i, c = an * 2 - phase + i * 0.35F, q = level == 0 ? s.ridge : s.ridge * 0.5F;
                    lobe = 1 + q * Mth.sin(a) + q * 0.8F * Mth.sin(c);
                    dl = q * 5 * Mth.cos(a) + q * 1.6F * Mth.cos(c);
                    if (skirt > 0.01F) {
                        float g = an * s.roots + rootPhase;
                        lobe += skirt * (0.42F + 0.58F * (0.5F + 0.5F * Mth.cos(g)));
                        dl += -skirt * 0.29F * s.roots * Mth.sin(g);
                    }
                }
                float c = Mth.cos(an), m = Mth.sin(an);
                float ox = e1.x * c + e2.x * m, oy = e1.y * c + e2.y * m, oz = e1.z * c + e2.z * m;
                float tx = -e1.x * m + e2.x * c, ty = -e1.y * m + e2.y * c, tz = -e1.z * m + e2.z * c;
                float nx = ox * lobe - tx * dl, ny = oy * lobe - ty * dl + (level == 0 ? skirt * 0.6F : 0), nz = oz * lobe - tz * dl, l = Mth.invSqrt(nx * nx + ny * ny + nz * nz);
                float ao = level <= 1 ? Mth.clamp(0.80F + (lobe - 1 - skirt * 0.6F) * 1.3F, 0.45F, 1) : 1;
                if (level > 0) ao *= i == 0 ? 0.62F : 1;
                float flex = Mth.clamp((h - s.length[0] * 0.5F) / Math.max(1, crown.y * 1.7F), 0, 1) * (0.35F + 0.65F * level / Math.max(1, s.depth));
                put(f, k * WOOD, at[i], ox * r * lobe, oy * r * lobe, oz * r * lobe, nx * l, ny * l, nz * l, k * round / sides, along / 3.2F, b, ao, flex, seed, h);
            }
        }
        quads(ring, n, sides);
    }

    private void put(float[] f, int o, Vector3f p, float x, float y, float z, float nx, float ny, float nz, float u, float v, float birth, float ao, float flex, float seed, float h) {
        f[o] = p.x;
        f[o + 1] = p.y;
        f[o + 2] = p.z;
        f[o + 3] = p.x;
        f[o + 4] = p.y;
        f[o + 5] = p.z;
        f[o + 6] = x;
        f[o + 7] = y;
        f[o + 8] = z;
        f[o + 9] = nx;
        f[o + 10] = ny;
        f[o + 11] = nz;
        f[o + 12] = u;
        f[o + 13] = v;
        f[o + 14] = birth;
        f[o + 15] = ao;
        f[o + 16] = flex;
        f[o + 17] = id;
        f[o + 18] = seed;
        f[o + 19] = h;
    }

    private void quads(float[][] ring, int n, int sides) {
        float[] q = new float[WOOD];
        for (int i = 0; i < n; i++) for (int k = 0; k < sides; k++) {
            copy(ring[i], k, q);
            copy(ring[i], k + 1, q);
            copy(ring[i + 1], k + 1, q);
            copy(ring[i + 1], k, q);
        }
    }

    private void copy(float[] ring, int k, float[] q) {
        System.arraycopy(ring, k * WOOD, q, 0, WOOD);
        wood.add(q);
    }

    // ------------------------------------------------------------ 根

    private float rootPhase;

    /** 幹の裾から這い出し、地面の起伏をなめて先細る根 */
    private void roots() {
        rootPhase = r(0, 6.28F);
        for (int k = 0; k < s.roots; k++) {
            float an = (k * Mth.TWO_PI - rootPhase) / s.roots, len = s.rootLength * r(0.6F, 1.25F);
            root(new Vector3f(Mth.cos(an), 0, Mth.sin(an)), s.radius[0] * 1.05F, len, s.radius[0] * r(0.26F, 0.40F), 1);
        }
    }

    private void root(Vector3f out, float start, float len, float r0, int fork) {
        int n = Math.max(6, (int) (len / 0.8F));
        Vector3f[] at = new Vector3f[n + 1], way = new Vector3f[n + 1];
        float an = (float) Math.atan2(out.z, out.x), x = out.x * start, z = out.z * start, seg = len / n, turn = r(-0.10F, 0.10F);
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, rr = lerp(r0, 0.03F, t);
            float y = ground.at(x, z) + rr * lerp(0.75F, 0.1F, t) + (1 - t) * (1 - t) * r0 * 0.9F + 0.10F * r0 * Mth.sin(i * 1.3F + an * 5);
            at[i] = new Vector3f(x, y, z);
            if (i % 3 == 0) turn = r(-0.22F, 0.22F);
            an += turn;
            x += Mth.cos(an) * seg;
            z += Mth.sin(an) * seg;
            if (fork > 0 && i == n / 2) {
                Vector3f o = new Vector3f(Mth.cos(an + 0.6F), 0, Mth.sin(an + 0.6F));
                branchRoot(new Vector3f(x, 0, z), o, len * 0.45F, rr * 0.7F, len * t);
            }
        }
        ways(at, way);
        int m = n;
        float f0 = r0;
        tube(at, way, n, 8, i -> lerp(f0, 0.02F, (float) Math.pow(i / (float) m, 0.75)), i -> s.length[0] * 0.10F + len * 0.9F * i / m, 2, 0, 0);
        reach = Math.max(reach, s.length[0] * 0.10F + len * 0.9F);
    }

    private void branchRoot(Vector3f p, Vector3f out, float len, float r0, float birth) {
        int n = 6;
        Vector3f[] at = new Vector3f[n + 1], way = new Vector3f[n + 1];
        float x = p.x, z = p.z, an = (float) Math.atan2(out.z, out.x);
        for (int i = 0; i <= n; i++) {
            at[i] = new Vector3f(x, ground.at(x, z) + lerp(r0 * 0.5F, 0, i / (float) n), z);
            an += r(-0.25F, 0.25F);
            x += Mth.cos(an) * len / n;
            z += Mth.sin(an) * len / n;
        }
        ways(at, way);
        tube(at, way, n, 5, i -> lerp(r0, 0.02F, i / 6F), i -> s.length[0] * 0.10F + (birth + len * i / 6F) * 0.9F, 2, 0, 0);
    }

    static void ways(Vector3f[] at, Vector3f[] way) {
        int n = at.length - 1;
        for (int i = 0; i <= n; i++) way[i] = new Vector3f(at[Math.min(n, i + 1)]).sub(at[Math.max(0, i - 1)]).normalize();
    }

    /**
     * 自分で決めた道筋の根や蔓を1本。生まれは道のりに沿って b0→b1。
     * @param alt 別の形（閉じた姿）。null なら動かない
     */
    void vine(int id, Shape shape, Vector3f[] at, Vector3f[] alt, Num radius, int sides, float b0, float b1) {
        s = shape;
        this.id = id;
        int n = at.length - 1, from = wood.n;
        crown.set(0, 1000, 0);
        Vector3f[] way = new Vector3f[n + 1];
        ways(at, way);
        tube(at, way, n, sides, radius, i -> lerp(b0, b1, i / (float) n), 2, 0, 0);
        if (alt == null) return;
        // 別の形の芯を書き込む。面は (i,k)(i,k+1)(i+1,k+1)(i+1,k) の順に並んでいる
        int o = from;
        for (int i = 0; i < n; i++) for (int k = 0; k < sides; k++) for (int c = 0; c < 4; c++, o += WOOD) {
            Vector3f q = alt[c < 2 ? i : i + 1];
            wood.v[o + 3] = q.x;
            wood.v[o + 4] = q.y;
            wood.v[o + 5] = q.z;
        }
    }

    // ------------------------------------------------------------ 葉

    /** 葉の房を1つ。向きは樹冠の外 */
    void bunch(Vector3f q, float birth, float size, float flex) {
        Vector3f o = new Vector3f(q).sub(crown).add(0, 1.5F, 0);
        if (o.lengthSquared() < 0.01F) o.set(0, 1, 0);
        fall(q, o.normalize(), birth, size, flex);
    }

    /** 散った時に落ちる所を、地形から決めて置く */
    private void fall(Vector3f q, Vector3f o, float birth, float size, float flex) {
        float a = r(0, 6.28F), far = r(0.2F, 1) * 4.5F, lx = q.x + Mth.cos(a) * far, lz = q.z + Mth.sin(a) * far;
        bunch(id, q, o, birth, size, (float) rnd.nextDouble(), Mth.clamp((q.y - s.length[0] * 0.5F) / Math.max(1, crown.y * 1.7F), 0, 1) * flex + 0.10F, new Vector3f(lx, ground.at(lx, lz), lz));
    }

    /** 葉を1房、向きも別に決めて置く（垂れる帳・合歓の羽など） */
    void bunch(int id, Vector3f q, Vector3f normal, float birth, float size, float seed, float flex, Vector3f land) {
        for (int k = 0; k < 4; k++) leaf.add(q.x, q.y, q.z, birth, normal.x, normal.y, normal.z, size, k == 0 || k == 3 ? -1 : 1, k < 2 ? -1 : 1, seed, flex, land.x, land.y, land.z, id);
    }
}
