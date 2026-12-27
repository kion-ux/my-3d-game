package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.fx.gl.BoxBatch;
import dev.kiso.ninkai.client.fx.gl.QuadBatch;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * メッシュ系エフェクトの描画窓口。
 *
 * <p>位置の決め方は2通り。{@code Vec3} を取るもの（beam, ribbon, bolt, tube, decal, light …）は常にワールド座標。
 * それ以外（sphere, ring, cylinder, slash …）は {@link #at} / {@link #face} で置いた局所座標に描く。
 * 局所座標は +Y が上、+Z が正面、-X が右手側。
 *
 * <p>一人称の手元に描く時は {@link #anchor} が自動で「手元の層」へ切り替える（視点座標。手より後、手の奥行きで描かれる）。
 */
public final class FxDraw {
    final QuadBatch quads = new QuadBatch();
    final QuadBatch warps = new QuadBatch();
    final BoxBatch lights = new BoxBatch();
    /** 地面への投影。手元の層では使わない */
    final BoxBatch decals = new BoxBatch();
    /** 手元の層か（座標が視点基準になる） */
    public final boolean hand;
    /** もう一方の層 */
    FxDraw world, handLayer;

    double camX, camY, camZ;
    final Vector3f right = new Vector3f(1, 0, 0), up = new Vector3f(0, 1, 0), fwd = new Vector3f(0, 0, -1);
    private float time;
    float partial;
    final float[] lightPos = new float[64], lightCol = new float[64];
    int lightCount;

    private final Matrix4f m = new Matrix4f();
    private final ArrayDeque<Matrix4f> stack = new ArrayDeque<>();
    private final Vector3f tmp = new Vector3f(), tn = new Vector3f();
    private int frameLight = -1;

    // 現在の素材を詰めた値
    private FxStyle st;
    private int tint, p1, p2Base, lgt, ext;
    private float offAu, offAv, offBu, offBv, ru0, rv0, ru1, rv1, su0, sv0, su1, sv1, blend, warpB, shade;
    private boolean sheet;
    private QuadBatch target = quads;
    // 書きかけの四角形
    private long q;
    private float kx, ky, kz;
    private int vi;

    FxDraw(boolean hand) {
        this.hand = hand;
    }

    void begin(Vec3 cam, Quaternionf rot, float time, float partial) {
        this.time = time;
        this.partial = partial;
        if (hand) {
            camX = camY = camZ = 0;
        } else {
            camX = cam.x;
            camY = cam.y;
            camZ = cam.z;
            rot.transform(right.set(1, 0, 0));
            rot.transform(up.set(0, 1, 0));
            rot.transform(fwd.set(0, 0, -1));
        }
        quads.clear();
        warps.clear();
        lights.clear();
        decals.clear();
        lightCount = 0;
        stack.clear();
        m.identity();
    }

    /** 経過時間（tick、小数つき）。脈動や回転に使う */
    public float time() {
        return time;
    }

    public float partial() {
        return partial;
    }

    // ------------------------------------------------------------ 置き場所

    /** ワールド座標 pos を原点にする（向きは世界のまま） */
    public FxDraw at(Vec3 pos) {
        return at(pos.x, pos.y, pos.z);
    }

    public FxDraw at(double x, double y, double z) {
        m.translation((float) (x - camX), (float) (y - camY), (float) (z - camZ));
        frameLight = -1;
        return this;
    }

    /** 直前の {@link #at} の向きを dir に合わせる（+Z が dir を向く） */
    public FxDraw face(Vec3 dir) {
        double h = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        m.rotateY((float) Math.atan2(dir.x, dir.z)).rotateX((float) -Math.atan2(dir.y, h));
        return this;
    }

    /** -Z が dir を向く縦の円盤などのために、+Y を dir に合わせる */
    public FxDraw standOn(Vec3 normal) {
        m.rotate(new Quaternionf().rotationTo(0, 1, 0, (float) normal.x, (float) normal.y, (float) normal.z));
        return this;
    }

    /** カメラに正対させる（+Z がカメラ側、+Y が画面の上） */
    public FxDraw faceCamera() {
        Vector3f t = m.getTranslation(new Vector3f());
        m.set(-right.x, -right.y, -right.z, 0, up.x, up.y, up.z, 0, -fwd.x, -fwd.y, -fwd.z, 0, t.x, t.y, t.z, 1);
        m.scale(-1, 1, 1);
        return this;
    }

    public FxDraw move(double x, double y, double z) { m.translate((float) x, (float) y, (float) z); return this; }
    /** 度 */
    public FxDraw rotX(float deg) { m.rotateX(deg * Mth.DEG_TO_RAD); return this; }
    public FxDraw rotY(float deg) { m.rotateY(deg * Mth.DEG_TO_RAD); return this; }
    public FxDraw rotZ(float deg) { m.rotateZ(deg * Mth.DEG_TO_RAD); return this; }
    public FxDraw scale(float s) { m.scale(s); return this; }
    public FxDraw scale(float x, float y, float z) { m.scale(x, y, z); return this; }
    public FxDraw push() { stack.push(new Matrix4f(m)); return this; }
    public FxDraw pop() { m.set(stack.pop()); return this; }
    /** 局所座標→カメラ相対の行列（モデル描画などの受け渡し用） */
    public Matrix4f matrix() { return m; }

    /** カメラの右向き・上向き（この層の座標で） */
    public Vec3 right() { return new Vec3(right.x, right.y, right.z); }
    public Vec3 up() { return new Vec3(up.x, up.y, up.z); }

    /** 手や骨に付ける。一人称の自分の手なら手元の層を返すので、必ず戻り値に対して描くこと */
    public FxDraw anchor(FxPose pose) {
        FxDraw d = pose.view == hand ? this : pose.view ? handLayer : world;
        d.m.translation((float) (pose.x - d.camX), (float) (pose.y - d.camY), (float) (pose.z - d.camZ)).rotate(pose.rot);
        d.frameLight = -1;
        return d;
    }

    /** 局所座標の点をワールド座標（手元の層では視点座標）で得る */
    public Vec3 toWorld(float x, float y, float z) {
        m.transformPosition(tmp.set(x, y, z));
        return new Vec3(tmp.x + camX, tmp.y + camY, tmp.z + camZ);
    }

    // ------------------------------------------------------------ 素材の準備と頂点

    private static int b(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255F)));
    }

    private static int nb(float v) {
        return Math.round(Math.max(-1, Math.min(1, v)) * 127F) & 255;
    }

    private void use(FxStyle s) {
        use(s, 0);
    }

    private void use(FxStyle s, int frameOffset) {
        st = s;
        target = quads;
        tint = s.tint >> 16 & 255 | s.tint & 0xFF00 | (s.tint & 255) << 16;
        int mode = s.mode, la = 0, lb = 255, flags = 0;
        ext = 0;
        sheet = false;
        blend = 0;
        warpB = s.warp;
        ru0 = rv0 = 0;
        ru1 = rv1 = 1;
        switch (mode) {
            case FxStyle.SPRITE -> {
                FxSprite sp = s.sprite;
                if (!sp.ready) {
                    FxTextures.warnMissing(sp);
                    mode = FxStyle.SHAPE;
                } else {
                    sheet = true;
                    float f = s.frame >= 0 ? s.frame : time * sp.fps / 20F;
                    int i = Mth.floor(f), a = sp.wrap(i + frameOffset), n = sp.wrap(i + 1 + frameOffset);
                    la = sp.layer[a];
                    lb = sp.layer[n];
                    ru0 = sp.u0[a]; rv0 = sp.v0[a]; ru1 = sp.u1[a]; rv1 = sp.v1[a];
                    su0 = sp.u0[n]; sv0 = sp.v0[n]; su1 = sp.u1[n]; sv1 = sp.v1[n];
                    if (s.blend && !sp.pixel && a != n) blend = f - i;
                    if (sp.pixel) flags |= FxStyle.F_PIXEL;
                    if (sp.color) mode = FxStyle.COLOR;
                }
            }
            case FxStyle.SHAPE -> la = s.shape;
            case FxStyle.TILE, FxStyle.GHOST -> {
                la = FxTextures.tile(s.tileA);
                lb = s.tileB == null ? 255 : FxTextures.tile(s.tileB);
                blend = s.calm;
                if (mode == FxStyle.GHOST) {
                    ext = FxEngine.textureId(s.texture);
                    ru0 = s.ru0; rv0 = s.rv0; ru1 = s.ru1; rv1 = s.rv1;
                }
            }
            case FxStyle.EXT -> {
                ext = FxEngine.textureId(s.texture);
                ru0 = s.ru0; rv0 = s.rv0; ru1 = s.ru1; rv1 = s.rv1;
            }
            case FxStyle.STRIP -> lb = FxTextures.noiseLayer;
            default -> { }
        }
        offAu = wrap(s.asu * time);
        offAv = wrap(s.asv * time);
        offBu = wrap(s.bsu * time);
        offBv = wrap(s.bsv * time);
        if (s.refract) flags |= FxStyle.F_REFRACT;
        if (s.front || hand) flags |= FxStyle.F_FRONT;
        if (s.solid) flags |= FxStyle.F_SOLID;
        p1 = mode | flags | s.ramp.row() << 8 | la << 16 | lb << 24;
        p2Base = b(hand ? 0 : (float) Math.sqrt(s.soft / 4F)) | b(s.bloom * 0.5F) << 8 | b(s.fresPow) << 16 | b(s.fresAmt) << 24;
        lgt = light(s) | b(s.lit) << 8 | (Math.round(Math.min(0.5F, s.edgeU) * 30) << 4 | Math.round(Math.min(0.5F, s.edgeV) * 30)) << 16 | b(s.edgeSoft) << 24;
        shade = 1;
    }

    private static float wrap(float v) {
        return v - (float) Math.floor(v);
    }

    /** 原点のブロック光と空光（0xBS） */
    private int light(FxStyle s) {
        if (s.lit <= 0) return 0xFF;
        if (frameLight < 0) {
            Vector3f t = m.getTranslation(tmp);
            frameLight = hand ? lightAt(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())
                : lightAt(t.x + camX, t.y + camY + 0.2, t.z + camZ);
        }
        return frameLight;
    }

    /** 直前の {@link #at} の物を、ここの明るさで描く。壁や地面に埋まった岩が真っ黒にならないように使う */
    public FxDraw litFrom(Vec3 p) {
        if (!hand) frameLight = lightAt(p);
        return this;
    }

    static int lightAt(Vec3 p) {
        return lightAt(p.x, p.y, p.z);
    }

    static int lightAt(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0xFF;
        BlockPos pos = BlockPos.containing(x, y, z);
        int l = LevelRenderer.getLightColor(mc.level, pos);
        // 術が積んだ岩などに原点が埋まっていたら、上へ抜けた所の明るさを借りる（埋まったまま読むと真っ黒になる）
        BlockPos.MutableBlockPos up = null;
        for (int i = 0; i < 14 && l == 0 && mc.level.getBlockState(up == null ? pos : up).canOcclude(); i++) {
            if (up == null) up = pos.mutable();
            l = LevelRenderer.getLightColor(mc.level, up.move(0, 1, 0));
        }
        return (l >> 4 & 15) << 4 | l >> 20 & 15;
    }

    private void begin4() {
        q = target.quad();
        vi = 0;
        kx = ky = kz = 0;
    }

    private void end4() {
        kx *= 0.25F;
        ky *= 0.25F;
        kz *= 0.25F;
        target.key(Mth.sqrt(kx * kx + ky * ky + kz * kz) - st.bias, ext, st.solid);
    }

    /** カメラ相対の頂点。u,v は形の座標（0..1） */
    private void vert(float x, float y, float z, float u, float v, float alpha, float erode, float heat, float nx, float ny, float nz) {
        float u0, v0, u1 = 0, v1 = 0;
        if (sheet) {
            u0 = ru0 + (ru1 - ru0) * u;
            v0 = rv0 + (rv1 - rv0) * v;
            u1 = su0 + (su1 - su0) * u;
            v1 = sv0 + (sv1 - sv0) * v;
        } else {
            switch (st.mode) {
                case FxStyle.TILE -> {
                    u0 = u * st.au - offAu;
                    v0 = v * st.av - offAv;
                    u1 = u * st.bu - offBu;
                    v1 = v * st.bv - offBv;
                }
                case FxStyle.STRIP -> {
                    u0 = v0 = 0;
                    u1 = u * st.bu - offBu;
                    v1 = v * st.bv - offBv;
                }
                case FxStyle.SHAPE -> {
                    u0 = st.a0;
                    v0 = st.a1;
                    u1 = st.b0;
                    v1 = st.b1;
                }
                default -> {
                    u0 = ru0 + (ru1 - ru0) * u;
                    v0 = rv0 + (rv1 - rv0) * v;
                }
            }
        }
        raw(x, y, z, u0, v0, u1, v1, u, v, alpha, erode, heat, nx, ny, nz);
    }

    private void raw(float x, float y, float z, float u0, float v0, float u1, float v1, float pu, float pv,
                     float alpha, float erode, float heat, float nx, float ny, float nz) {
        int c = tint;
        if (shade != 1F) {
            c = (int) ((c & 255) * shade) | (int) ((c >> 8 & 255) * shade) << 8 | (int) ((c >> 16 & 255) * shade) << 16;
        }
        QuadBatch.vertex(q + (long) vi++ * QuadBatch.STRIDE, x, y, z, u0, v0, u1, v1,
            c | b(alpha * st.alpha) << 24,
            b(1F - (1F - erode) * (1F - st.erode)) | b(heat * st.heat * 0.25F) << 8 | b(st.glow) << 16 | b(blend) << 24,
            p1, nb(nx) | nb(ny) << 8 | nb(nz) << 16 | nb(warpB) << 24, p2Base, pu, pv, lgt);
        kx += x;
        ky += y;
        kz += z;
    }

    /** 局所座標の頂点 */
    private void local(float x, float y, float z, float u, float v, float alpha, float erode, float heat, float nx, float ny, float nz) {
        m.transformPosition(tmp.set(x, y, z));
        m.transformDirection(tn.set(nx, ny, nz)).normalize();
        vert(tmp.x, tmp.y, tmp.z, u, v, alpha, erode, heat, tn.x, tn.y, tn.z);
    }

    // ------------------------------------------------------------ 板

    /** カメラを向く板。size は一辺の半分（ブロック）、rot は度 */
    public FxDraw billboard(FxStyle s, Vec3 pos, float size, float rot) {
        double ox = pos.x - camX, oy = pos.y - camY, oz = pos.z - camZ;
        if (s.lit > 0) at(pos);
        use(s);
        float c = Mth.cos(rot * Mth.DEG_TO_RAD) * size, n = Mth.sin(rot * Mth.DEG_TO_RAD) * size;
        plate((float) ox, (float) oy, (float) oz, right.x * c + up.x * n, right.y * c + up.y * n, right.z * c + up.z * n,
            up.x * c - right.x * n, up.y * c - right.y * n, up.z * c - right.z * n);
        return this;
    }

    /** 局所座標の原点に、カメラを向く板 */
    public FxDraw billboard(FxStyle s, float size, float rot) {
        m.transformPosition(tmp.set(0, 0, 0));
        return billboard(s, new Vec3(tmp.x + camX, tmp.y + camY, tmp.z + camZ), size, rot);
    }

    /** 中心と2本の半軸で板を1枚 */
    private void plate(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz) {
        float asp = 1, l = -1, r = 1, bot = -1, top = 1;
        if (sheet) {
            FxSprite sp = st.sprite;
            asp = sp.aspect;
            l = sp.tx0 * 2 - 1;
            r = sp.tx1 * 2 - 1;
            top = 1 - sp.ty0 * 2;
            bot = 1 - sp.ty1 * 2;
        }
        l *= asp;
        r *= asp;
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float len = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-12F);
        nx *= len;
        ny *= len;
        nz *= len;
        begin4();
        vert(x + ax * l + bx * bot, y + ay * l + by * bot, z + az * l + bz * bot, 0, 1, 1, 0, 1, nx, ny, nz);
        vert(x + ax * r + bx * bot, y + ay * r + by * bot, z + az * r + bz * bot, 1, 1, 1, 0, 1, nx, ny, nz);
        vert(x + ax * r + bx * top, y + ay * r + by * top, z + az * r + bz * top, 1, 0, 1, 0, 1, nx, ny, nz);
        vert(x + ax * l + bx * top, y + ay * l + by * top, z + az * l + bz * top, 0, 0, 1, 0, 1, nx, ny, nz);
        end4();
    }

    /** 粒子用。素材は {@link #particleStyle} で決めておく */
    void particle(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz,
                  float frame, int rgb, float alpha, float heat, float erode, int light) {
        FxStyle s = st;
        if (sheet) {
            FxSprite sp = s.sprite;
            int i = (int) frame, a = sp.wrap(i), n = sp.wrap(i + 1);
            ru0 = sp.u0[a]; rv0 = sp.v0[a]; ru1 = sp.u1[a]; rv1 = sp.v1[a];
            su0 = sp.u0[n]; sv0 = sp.v0[n]; su1 = sp.u1[n]; sv1 = sp.v1[n];
            blend = s.blend && !sp.pixel && a != n ? frame - i : 0;
            p1 = p1 & 0xFFFF | sp.layer[a] << 16 | sp.layer[n] << 24;
        }
        tint = rgb >> 16 & 255 | rgb & 0xFF00 | (rgb & 255) << 16;
        lgt = lgt & ~0xFF | light;
        s.alpha = alpha;
        s.heat = heat;
        s.erode = erode;
        plate(x, y, z, ax, ay, az, bx, by, bz);
    }

    void particleStyle(FxStyle s) {
        use(s);
    }

    /** 局所座標の XY 面に置く板（+Z が表）。w,h は半分の寸法 */
    public FxDraw quad(FxStyle s, float w, float h) {
        use(s);
        begin4();
        local(-w, -h, 0, 1, 1, 1, 0, 1, 0, 0, 1);
        local(w, -h, 0, 0, 1, 1, 0, 1, 0, 0, 1);
        local(w, h, 0, 0, 0, 1, 0, 1, 0, 0, 1);
        local(-w, h, 0, 1, 0, 1, 0, 1, 0, 0, 1);
        end4();
        return this;
    }

    /** 局所座標の XZ 面（床）に置く板 */
    public FxDraw floor(FxStyle s, float w, float d) {
        return push().rotX(-90).quad(s, w, d).pop();
    }

    // ------------------------------------------------------------ 帯

    /** カメラを向く帯。u=進む方向, v=幅方向 */
    public FxDraw ribbon(FxStyle s, FxPath p) {
        if (p.n < 2) return this;
        if (s.lit > 0) at(p.x[p.n / 2], p.y[p.n / 2], p.z[p.n / 2]);
        use(s);
        strip(p, 0, 1, 1);
        return this;
    }

    /** 2点を結ぶ光線 */
    public FxDraw beam(FxStyle s, Vec3 a, Vec3 b, float width) {
        path.clear();
        int n = 8;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            path.add(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.y, b.y), Mth.lerp(t, a.z, b.z), width, 1);
        }
        return ribbon(s, path);
    }

    private final FxPath path = new FxPath();

    private void strip(FxPath p, float bend, float widthMul, float alphaMul) {
        float px0 = 0, py0 = 0, pz0 = 0, px1 = 0, py1 = 0, pz1 = 0;
        for (int i = 0; i < p.n; i++) {
            float x = (float) (p.x[i] - camX), y = (float) (p.y[i] - camY), z = (float) (p.z[i] - camZ);
            int i0 = Math.max(0, i - 1), i1 = Math.min(p.n - 1, i + 1);
            float tx = (float) (p.x[i1] - p.x[i0]), ty = (float) (p.y[i1] - p.y[i0]), tz = (float) (p.z[i1] - p.z[i0]);
            float sx = ty * z - tz * y, sy = tz * x - tx * z, sz = tx * y - ty * x;
            float l = sx * sx + sy * sy + sz * sz;
            l = l < 1e-12F ? 0 : p.w[i] * widthMul * Mth.invSqrt(l);
            sx *= l;
            sy *= l;
            sz *= l;
            if (i > 0) {
                float u0 = (i - 1F) / (p.n - 1), u1 = i / (p.n - 1F), a0 = p.a[i - 1] * alphaMul, a1 = p.a[i] * alphaMul;
                float inv = Mth.invSqrt(x * x + y * y + z * z + 1e-9F), nx = -x * inv, ny = -y * inv, nz = -z * inv;
                begin4();
                vert(px0, py0, pz0, u0, 0, a0, 0, 1, nx, ny, nz);
                vert(px1, py1, pz1, u0, 1, a0, 0, 1, nx, ny, nz);
                vert(x - sx, y - sy, z - sz, u1, 1, a1, 0, 1, nx, ny, nz);
                vert(x + sx, y + sy, z + sz, u1, 0, a1, 0, 1, nx, ny, nz);
                end4();
            }
            px0 = x + sx;
            py0 = y + sy;
            pz0 = z + sz;
            px1 = x - sx;
            py1 = y - sy;
            pz1 = z - sz;
        }
    }

    /**
     * 枝分かれする稲妻。seed が同じなら同じ形。{@code (int)(time/2)} などを足して「打ち直し」を作る。
     * 太い光のにじみと細い白い芯を自動で重ねる。
     *
     * @param jag 折れの大きさ（長さに対する割合。0.12 前後） @param branches 枝の数
     */
    public FxDraw bolt(FxStyle s, Vec3 a, Vec3 b, float width, float jag, int branches, int seed) {
        java.util.Random r = new java.util.Random(seed * 7919L + 13);
        bolt(s, a, b, width, jag, branches, r, 1F, true);
        return this;
    }

    private void bolt(FxStyle s, Vec3 a, Vec3 b, float width, float jag, int branches, java.util.Random r, float alpha, boolean root) {
        double len = a.distanceTo(b);
        int n = Mth.clamp((int) (len * 2.2), 5, 40);
        Vec3 d = b.subtract(a).scale(1 / Math.max(len, 1e-4));
        Vec3 sd = Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 e1 = d.cross(sd).normalize(), e2 = d.cross(e1);
        float[] ox = new float[n + 1], oy = new float[n + 1];
        displace(ox, 0, n, (float) (len * jag), r);
        displace(oy, 0, n, (float) (len * jag), r);
        FxPath p = new FxPath();
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            Vec3 v = a.add(d.scale(len * t)).add(e1.scale(ox[i])).add(e2.scale(oy[i]));
            p.add(v.x, v.y, v.z, width * (root ? 1.15F - 0.45F * t : 1F - 0.85F * t), alpha);
        }
        float al = s.alpha, h = s.heat, bl = s.bloom, bi = s.bias;
        s.alpha = al * 0.42F;
        s.heat = h * 0.55F;
        use(s);
        strip(p, 0, 4.2F, 1);
        s.alpha = al;
        s.heat = h * 1.5F;
        s.bias = bi + 0.15F;
        use(s);
        strip(p, 0, 1, 1);
        s.heat = h;
        s.bias = bi;
        s.bloom = bl;
        for (int i = 0; i < branches; i++) {
            int k = 1 + r.nextInt(Math.max(1, n - 2));
            double bl2 = len * (0.12 + 0.28 * r.nextFloat()) * (1.1 - k / (double) n * 0.5);
            Vec3 dir = d.scale(0.7 + r.nextFloat() * 0.5).add(e1.scale(r.nextGaussian() * 0.75)).add(e2.scale(r.nextGaussian() * 0.75)).normalize();
            Vec3 from = p.point(k);
            bolt(s, from, from.add(dir.scale(bl2)), width * 0.55F, jag * 1.25F, root && r.nextFloat() < 0.45F ? 1 : 0, r, alpha * 0.8F, false);
        }
    }

    private static void displace(float[] o, int a, int b, float amp, java.util.Random r) {
        if (b - a < 2) return;
        int c = (a + b) / 2;
        o[c] = (o[a] + o[b]) * 0.5F + (r.nextFloat() * 2 - 1) * amp;
        displace(o, a, c, amp * 0.52F, r);
        displace(o, c, b, amp * 0.52F, r);
    }

    // ------------------------------------------------------------ 円もの（局所座標）

    /**
     * 斬撃の弧。局所 XZ 面、角度 0=正面(+Z)、正=右。u=弧の進み, v=内→外。
     * 刃らしく両端が細る。from→to の順に描かれ、新しい側(to)が濃い。
     */
    public FxDraw slash(FxStyle s, float inner, float outer, float fromDeg, float toDeg) {
        use(s);
        int n = Math.max(6, (int) (Math.abs(toDeg - fromDeg) / 7F));
        for (int i = 0; i < n; i++) {
            slashEdge(i / (float) n, inner, outer, fromDeg, toDeg, 0);
            slashEdge((i + 1F) / n, inner, outer, fromDeg, toDeg, 2);
        }
        return this;
    }

    private void slashEdge(float t, float inner, float outer, float from, float to, int k) {
        float an = (from + (to - from) * t) * Mth.DEG_TO_RAD, sn = -Mth.sin(an), cs = Mth.cos(an);
        // 先端(to)側が一番太く、尾へ向かって細る三日月
        float body = (float) Math.pow(Math.sin(Math.PI * Math.min(1F, t * 0.86F + 0.06F)), 0.75);
        float in = outer - (outer - inner) * body, fade = Mth.clamp(t * 1.5F, 0, 1);
        if (k == 0) {
            begin4();
            local(sn * in, 0, cs * in, t, 0, fade, 0, 1, 0, 1, 0);
            local(sn * outer, 0, cs * outer, t, 1, fade, 0, 1, 0, 1, 0);
        } else {
            local(sn * outer, 0, cs * outer, t, 1, fade, 0, 1, 0, 1, 0);
            local(sn * in, 0, cs * in, t, 0, fade, 0, 1, 0, 1, 0);
            end4();
        }
    }

    /** 平らな輪（XZ面）。u=周方向, v=内→外 */
    public FxDraw ring(FxStyle s, float inner, float outer) {
        return lathe(s, segments(outer), 1, (u, v, o) -> o.set(inner + (outer - inner) * v, 0, 1, 1));
    }

    public FxDraw discFlat(FxStyle s, float r) {
        return ring(s, 0, r);
    }

    /** 立ち上がる輪（衝撃波の壁）。外へ反る */
    public FxDraw wave(FxStyle s, float radius, float width, float height) {
        return lathe(s, segments(radius), 3, (u, v, o) -> o.set(radius - width * (1 - v) * (1 - v), height * v * (1.6F - 0.6F * v), 1, 1));
    }

    /** 筒。u=周方向, v=下→上 */
    public FxDraw cylinder(FxStyle s, float r0, float r1, float height) {
        return lathe(s, segments(Math.max(r0, r1)), Math.max(2, (int) (height / 2)), (u, v, o) -> o.set(r0 + (r1 - r0) * v, height * v, 1, 1));
    }

    /** 口が +Z へ開く円錐（息吹・衝撃の円錐）。v=根元→先 */
    public FxDraw cone(FxStyle s, float r0, float r1, float length) {
        push().rotX(90);
        lathe(s, segments(Math.max(r0, r1)), Math.max(3, (int) length), (u, v, o) -> o.set(r0 + (r1 - r0) * (float) Math.pow(v, 0.8), length * v, 1, 1));
        return pop();
    }

    /** 球の殻。u=経度, v=下→上 */
    public FxDraw sphere(FxStyle s, float r) {
        return lathe(s, segments(r) + 4, Math.max(8, segments(r) / 2), (u, v, o) -> {
            float an = (v - 0.5F) * Mth.PI;
            o.set(Mth.cos(an) * r, Mth.sin(an) * r, 1, 1);
        });
    }

    /** 半球（結界・闇の帳）。v=裾→頂 */
    public FxDraw dome(FxStyle s, float r, float height) {
        return lathe(s, segments(r) + 4, Math.max(6, segments(r) / 4), (u, v, o) -> o.set(Mth.cos(v * Mth.HALF_PI) * r, Mth.sin(v * Mth.HALF_PI) * height, 1, 1));
    }

    /** 竜巻の漏斗。sway=うねりの大きさ、twist=模様の傾き */
    public FxDraw tornado(FxStyle s, float r0, float r1, float height, float sway, float twist) {
        float t = time;
        int rows = Mth.clamp((int) (height * 1.4F), 8, 40);
        return lathe(s, segments(r1), rows, (u, v, o) -> {
            float bulge = 1F + 0.10F * Mth.sin(v * 21 - t * 0.35F) + 0.06F * Mth.sin(u * 6 * Mth.PI + v * 9 + t * 0.2F);
            o.set((r0 + (r1 - r0) * (float) Math.pow(v, 1.6)) * bulge, height * v, 1, 1);
            o.dx = Mth.sin(v * 3.4F + t * 0.09F) * sway * v;
            o.dz = Mth.cos(v * 2.7F + t * 0.075F) * sway * v;
            o.du = twist * v;
        });
    }

    /** 回転体の輪郭。{@link #lathe} に渡す */
    @FunctionalInterface
    public interface Profile {
        void at(float u, float v, Rim out);
    }

    public static final class Rim {
        /** 半径 / 高さ / 濃さ / 熱 / 中心のずれ / 模様のずれ / 侵食 */
        public float r, y, alpha, heat, dx, dz, du, erode;

        public void set(float r, float y, float alpha, float heat) {
            this.r = r;
            this.y = y;
            this.alpha = alpha;
            this.heat = heat;
        }
    }

    private int segments(float r) {
        return Mth.clamp((int) (12 + r * 5), 14, FxQuality.current().ordinal() == 0 ? 28 : 56);
    }

    /** 好きな輪郭の回転体。殻・壺・花・渦などを自作する時に */
    public FxDraw lathe(FxStyle s, int segs, int rows, Profile f) {
        use(s);
        Rim[] a = new Rim[segs + 1], b = new Rim[segs + 1];
        for (int i = 0; i <= segs; i++) {
            a[i] = new Rim();
            b[i] = new Rim();
        }
        for (int j = 0; j <= rows; j++) {
            float v = j / (float) rows;
            for (int i = 0; i <= segs; i++) {
                Rim r = b[i];
                r.dx = r.dz = r.du = r.erode = 0;
                f.at(i / (float) segs, v, r);
            }
            if (j > 0) {
                float v0 = (j - 1F) / rows;
                for (int i = 0; i < segs; i++) {
                    float u0 = i / (float) segs, u1 = (i + 1F) / segs;
                    begin4();
                    rim(a[i], u0, v0, a[i], b[i]);
                    rim(a[i + 1], u1, v0, a[i + 1], b[i + 1]);
                    rim(b[i + 1], u1, v, a[i + 1], b[i + 1]);
                    rim(b[i], u0, v, a[i], b[i]);
                    end4();
                }
            }
            Rim[] t = a;
            a = b;
            b = t;
        }
        return this;
    }

    private void rim(Rim p, float u, float v, Rim lo, Rim hi) {
        float an = u * Mth.TWO_PI, sn = Mth.sin(an), cs = Mth.cos(an);
        float dy = hi.y - lo.y, dr = hi.r - lo.r;
        float nl = Mth.invSqrt(dy * dy + dr * dr + 1e-9F);
        m.transformPosition(tmp.set(sn * p.r + p.dx, p.y, cs * p.r + p.dz));
        m.transformDirection(tn.set(sn * dy * nl, -dr * nl, cs * dy * nl)).normalize();
        float uu = u + p.du, vv = v, saveU = 0;
        // 模様だけをずらし、縁の形(prof)は動かさない
        float u0 = uu * st.au - offAu, v0 = vv * st.av - offAv, u1 = uu * st.bu - offBu, v1 = vv * st.bv - offBv;
        if (st.mode == FxStyle.TILE) {
            raw(tmp.x, tmp.y, tmp.z, u0, v0, u1, v1, u, v, p.alpha, p.erode, p.heat, tn.x, tn.y, tn.z);
        } else {
            vert(tmp.x, tmp.y, tmp.z, u, v, p.alpha, p.erode, p.heat, tn.x, tn.y, tn.z);
        }
    }

    // ------------------------------------------------------------ 地面をなめる輪

    /** 地形の高さに沿って広がる輪（塵の輪・水の波紋・炎の輪）。{@code ground} は {@link FxGround#around} で一度だけ作る */
    public FxDraw groundRing(FxStyle s, Vec3 center, float inner, float outer, float height, FxGround ground) {
        at(center);
        use(s);
        int n = segments(outer);
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            float s0 = Mth.sin(a0), c0 = Mth.cos(a0), s1 = Mth.sin(a1), c1 = Mth.cos(a1);
            for (int k = 0; k < 2; k++) {
                float v0 = k * 0.5F, v1 = v0 + 0.5F, r0 = Mth.lerp(v0, inner, outer), r1 = Mth.lerp(v1, inner, outer);
                float h0 = k == 0 ? 0.03F : height, h1 = k == 0 ? height : 0.03F;
                begin4();
                hug(center, ground, s0 * r0, c0 * r0, h0, i / (float) n, v0);
                hug(center, ground, s1 * r0, c1 * r0, h0, (i + 1F) / n, v0);
                hug(center, ground, s1 * r1, c1 * r1, h1, (i + 1F) / n, v1);
                hug(center, ground, s0 * r1, c0 * r1, h1, i / (float) n, v1);
                end4();
            }
        }
        return this;
    }

    private void hug(Vec3 c, FxGround g, float dx, float dz, float h, float u, float v) {
        double y = g.height(c.x + dx, c.z + dz);
        vert((float) (c.x + dx - camX), (float) (y + h - camY), (float) (c.z + dz - camZ), u, v, 1, 0, 1, 0, 1, 0);
    }

    // ------------------------------------------------------------ 立体

    /** 経路に沿った管（大蛇・龍の胴・木の根・水の柱）。u=進む方向, v=周方向。w が半径 */
    public FxDraw tube(FxStyle s, FxPath p, int sides) {
        if (p.n < 2) return this;
        if (s.lit > 0) at(p.x[p.n / 2], p.y[p.n / 2], p.z[p.n / 2]);
        use(s);
        Vector3f t = new Vector3f(), prev = new Vector3f(), e1 = new Vector3f(), e2 = new Vector3f();
        float[] ring0 = new float[(sides + 1) * 6], ring1 = new float[(sides + 1) * 6];
        for (int i = 0; i < p.n; i++) {
            int i0 = Math.max(0, i - 1), i1 = Math.min(p.n - 1, i + 1);
            t.set((float) (p.x[i1] - p.x[i0]), (float) (p.y[i1] - p.y[i0]), (float) (p.z[i1] - p.z[i0]));
            if (t.lengthSquared() < 1e-10F) t.set(prev);
            t.normalize();
            if (i == 0) {
                e1.set(0, 1, 0);
                if (Math.abs(t.y) > 0.95F) e1.set(1, 0, 0);
                e1.sub(new Vector3f(t).mul(e1.dot(t))).normalize();
            } else {
                // 捻れない枠を引き継ぐ
                e1.sub(new Vector3f(t).mul(e1.dot(t)));
                if (e1.lengthSquared() < 1e-6F) e1.set(1, 0, 0).sub(new Vector3f(t).mul(t.x));
                e1.normalize();
            }
            prev.set(t);
            t.cross(e1, e2);
            float x = (float) (p.x[i] - camX), y = (float) (p.y[i] - camY), z = (float) (p.z[i] - camZ);
            for (int k = 0; k <= sides; k++) {
                float an = k * Mth.TWO_PI / sides, c = Mth.cos(an), n = Mth.sin(an);
                float nx = e1.x * c + e2.x * n, ny = e1.y * c + e2.y * n, nz = e1.z * c + e2.z * n;
                int o = k * 6;
                ring1[o] = x + nx * p.w[i];
                ring1[o + 1] = y + ny * p.w[i];
                ring1[o + 2] = z + nz * p.w[i];
                ring1[o + 3] = nx;
                ring1[o + 4] = ny;
                ring1[o + 5] = nz;
            }
            if (i > 0) {
                float u0 = (i - 1F) / (p.n - 1), u1 = i / (p.n - 1F);
                for (int k = 0; k < sides; k++) {
                    float v0 = k / (float) sides, v1 = (k + 1F) / sides;
                    begin4();
                    ringVert(ring0, k, u0, v0, p.a[i - 1]);
                    ringVert(ring0, k + 1, u0, v1, p.a[i - 1]);
                    ringVert(ring1, k + 1, u1, v1, p.a[i]);
                    ringVert(ring1, k, u1, v0, p.a[i]);
                    end4();
                }
            }
            float[] sw = ring0;
            ring0 = ring1;
            ring1 = sw;
        }
        return this;
    }

    private void ringVert(float[] r, int k, float u, float v, float a) {
        int o = k * 6;
        vert(r[o], r[o + 1], r[o + 2], u, v, a, 0, 1, r[o + 3], r[o + 4], r[o + 5]);
    }

    /** 面ごとに陰影を付けた三角（i3=i2 の四角形）。局所座標 */
    private void facet(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                       float u0, float v0, float u1, float v1) {
        float nx = (by - ay) * (cz - az) - (bz - az) * (cy - ay), ny = (bz - az) * (cx - ax) - (bx - ax) * (cz - az), nz = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        float l = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-12F);
        nx *= l;
        ny *= l;
        nz *= l;
        if (st.lit > 0) {
            m.transformDirection(tn.set(nx, ny, nz)).normalize();
            shade = 0.62F + 0.30F * Math.max(-0.6F, tn.y) + 0.14F * tn.x * tn.x + 0.06F * tn.z;
        }
        begin4();
        local(ax, ay, az, u0, v1, 1, 0, 1, nx, ny, nz);
        local(bx, by, bz, u1, v1, 1, 0, 1, nx, ny, nz);
        local(cx, cy, cz, u1, v0, 1, 0, 1, nx, ny, nz);
        local(dx, dy, dz, u0, v0, 1, 0, 1, nx, ny, nz);
        end4();
        shade = 1;
    }

    // ------------------------------------------------------------ 曲げた布・花弁

    /** 布の1点。局所座標の位置と、濃さ・熱・侵食 */
    public static final class Node {
        public float x, y, z, alpha, heat, erode;
        private float nx, ny, nz;

        public void set(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** 布の形。u=幅方向 v=長さ方向（どちらも 0..1）から位置を決める */
    @FunctionalInterface
    public interface Cloth {
        void at(float u, float v, Node out);
    }

    private Node[] nodes = new Node[0];

    /** 好きな形に曲げた1枚布（花弁・羽・ひれ・外套・紙）。厚みは無く、裏からも見える */
    public FxDraw cloth(FxStyle s, int cols, int rows, Cloth f) {
        use(s);
        int w = cols + 1, h = rows + 1;
        if (nodes.length < w * h) {
            nodes = new Node[w * h];
            for (int i = 0; i < nodes.length; i++) nodes[i] = new Node();
        }
        Node[] g = nodes;
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                Node n = g[j * w + i];
                n.alpha = n.heat = 1;
                n.erode = 0;
                f.at(i / (float) cols, j / (float) rows, n);
            }
        }
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                Node n = g[j * w + i], l = g[j * w + Math.max(0, i - 1)], r = g[j * w + Math.min(cols, i + 1)], b = g[Math.max(0, j - 1) * w + i], t = g[Math.min(rows, j + 1) * w + i];
                float ax = r.x - l.x, ay = r.y - l.y, az = r.z - l.z, bx = t.x - b.x, by = t.y - b.y, bz = t.z - b.z;
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, k = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-12F);
                n.nx = nx * k;
                n.ny = ny * k;
                n.nz = nz * k;
            }
        }
        boolean lit = s.lit > 0;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                Node a = g[j * w + i], b = g[j * w + i + 1], c = g[(j + 1) * w + i + 1], e = g[(j + 1) * w + i];
                m.transformDirection(tn.set(a.nx, a.ny, a.nz)).normalize();
                shade = lit ? 0.72F + 0.24F * Math.abs(tn.y) + 0.06F * tn.x : 0.84F + 0.16F * Math.abs(tn.y);
                begin4();
                node(a, i / (float) cols, j / (float) rows);
                node(b, (i + 1F) / cols, j / (float) rows);
                node(c, (i + 1F) / cols, (j + 1F) / rows);
                node(e, i / (float) cols, (j + 1F) / rows);
                end4();
            }
        }
        shade = 1;
        return this;
    }

    private void node(Node n, float u, float v) {
        local(n.x, n.y, n.z, u, v, n.alpha, n.erode, n.heat, n.nx, n.ny, n.nz);
    }

    /**
     * 花弁1枚。局所原点を根元に +Z の側へ伸びる。open=根元の起き上がり（度。90で真上、0で水平、負で垂れる）、
     * bend=先までに加わる曲がり（正で内へ閉じ、負で外へ反る）、cup=縁の立ち上がり 0..1、hot=縁の熱さ、burn=先から燃え尽きる進み 0..1。
     */
    public FxDraw petal(FxStyle s, float length, float width, float open, float bend, float cup, float hot, float burn) {
        int rows = 9;
        float[] cy = new float[rows + 1], cz = new float[rows + 1], an = new float[rows + 1];
        for (int j = 0; j <= rows; j++) {
            float v = j / (float) rows;
            an[j] = (open + bend * v) * Mth.DEG_TO_RAD;
            if (j > 0) {
                float mid = (an[j] + an[j - 1]) * 0.5F;
                cy[j] = cy[j - 1] + Mth.sin(mid) * length / rows;
                cz[j] = cz[j - 1] + Mth.cos(mid) * length / rows;
            }
        }
        return cloth(s, 6, rows, (u, v, o) -> {
            int j = Math.round(v * rows);
            float x = u * 2 - 1, w = width * (0.20F * (1 - v) + 2.49F * (float) (Math.pow(v, 0.55) * Math.pow(1 - v, 0.8))) * 0.5F, lift = cup * w * x * x;
            o.set(x * w, cy[j] + Mth.cos(an[j]) * lift, cz[j] - Mth.sin(an[j]) * lift);
            // 根元は明るく、中ほどは深く、縁だけ細く光る。中央には溝の影
            float e = Math.abs(x), g = 1 - e;
            o.heat = 1.35F - 1.22F * v + 0.50F * v * v - 0.12F * g * g * g * v + hot * e * e * e * e;
            o.erode = Mth.clamp(burn * (0.45F + 1.25F * v), 0, 1);
        });
    }

    /** 花弁を n 枚、+Y の軸のまわりに円く並べる。root=軸から根元までの距離 */
    public FxDraw petals(FxStyle s, int n, float root, float length, float width, float open, float bend, float cup, float hot, float burn) {
        for (int i = 0; i < n; i++) push().rotY(i * 360F / n).move(0, 0, root).petal(s, length, width, open, bend, cup, hot, burn).pop();
        return this;
    }

    // ------------------------------------------------------------ 岩

    /** 欠けた岩の槍。段ごとに太さと向きが不揃いで、面が荒く割れている。局所原点から +Y へ伸びる */
    public FxDraw crag(FxStyle s, float radius, float length, int sides, float leanX, float leanZ, int seed) {
        use(s);
        int rows = 4;
        float[] hs = {0, 0.26F, 0.54F, 0.80F, 1F}, rs = {1F, 0.80F, 0.56F, 0.27F, 0.015F};
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < sides; i++) {
                cragPoint(radius, length, sides, leanX, leanZ, seed, hs[j], rs[j], j, i, 0);
                cragPoint(radius, length, sides, leanX, leanZ, seed, hs[j], rs[j], j, i + 1, 3);
                cragPoint(radius, length, sides, leanX, leanZ, seed, hs[j + 1], rs[j + 1], j + 1, i + 1, 6);
                cragPoint(radius, length, sides, leanX, leanZ, seed, hs[j + 1], rs[j + 1], j + 1, i, 9);
                float u0 = (i % 2) * 0.5F, v1 = 1 - (j % 2) * 0.5F;
                facet(cp[0], cp[1], cp[2], cp[3], cp[4], cp[5], cp[6], cp[7], cp[8], cp[9], cp[10], cp[11], u0, v1 - 0.5F, u0 + 0.5F, v1);
            }
        }
        return this;
    }

    private final float[] cp = new float[12];

    private void cragPoint(float radius, float length, int sides, float leanX, float leanZ, int seed, float h, float r, int row, int i, int o) {
        int k = Math.floorMod(i, sides);
        float jr = 0.80F + 0.42F * hash(seed + row * 53 + k * 19), ja = (hash(seed + row * 31 + k * 7) - 0.5F) * 0.42F, jh = row == 0 || row == 4 ? 0 : (hash(seed + row * 11 + k * 3) - 0.5F) * 0.12F;
        float a = (k + ja + row * 0.22F) * Mth.TWO_PI / sides, y = h + jh, l = y * y;
        cp[o] = Mth.sin(a) * radius * r * jr + leanX * l;
        cp[o + 1] = length * y;
        cp[o + 2] = Mth.cos(a) * radius * r * jr + leanZ * l;
    }

    /** 角錐の棘（岩槍・氷柱・剣山）。局所原点から +Y へ伸びる */
    public FxDraw spike(FxStyle s, float radius, float length, int sides, float leanX, float leanZ) {
        use(s);
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides + 0.4F, a1 = (i + 1) * Mth.TWO_PI / sides + 0.4F;
            float x0 = Mth.sin(a0) * radius, z0 = Mth.cos(a0) * radius, x1 = Mth.sin(a1) * radius, z1 = Mth.cos(a1) * radius;
            float k = 0.62F, mx = leanX * k * k, mz = leanZ * k * k, r = 0.55F;
            facet(x0, 0, z0, x1, 0, z1, x1 * r + mx, length * k, z1 * r + mz, x0 * r + mx, length * k, z0 * r + mz, 0, 0.38F, 1, 1);
            facet(x0 * r + mx, length * k, z0 * r + mz, x1 * r + mx, length * k, z1 * r + mz, leanX, length, leanZ, leanX, length, leanZ, 0.2F, 0, 0.8F, 0.38F);
        }
        return this;
    }

    /** 両端の尖った結晶・破片（原点中心、+Y が長軸） */
    public FxDraw crystal(FxStyle s, float radius, float length, int sides) {
        use(s);
        float hy = length * 0.12F;
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides, a1 = (i + 1) * Mth.TWO_PI / sides;
            float x0 = Mth.sin(a0) * radius, z0 = Mth.cos(a0) * radius, x1 = Mth.sin(a1) * radius, z1 = Mth.cos(a1) * radius;
            facet(x0, hy, z0, x1, hy, z1, 0, length * 0.55F, 0, 0, length * 0.55F, 0, 0, 0, 1, 0.5F);
            facet(x1, hy, z1, x0, hy, z0, 0, -length * 0.45F, 0, 0, -length * 0.45F, 0, 0, 0.5F, 1, 1);
        }
        return this;
    }

    /** 箱。寸法は半分の長さ */
    public FxDraw box(FxStyle s, float x, float y, float z) {
        use(s);
        facet(-x, -y, z, x, -y, z, x, y, z, -x, y, z, 0, 0, 1, 1);
        facet(x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z, 0, 0, 1, 1);
        facet(x, -y, z, x, -y, -z, x, y, -z, x, y, z, 0, 0, 1, 1);
        facet(-x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z, 0, 0, 1, 1);
        facet(-x, y, z, x, y, z, x, y, -z, -x, y, -z, 0, 0, 1, 1);
        facet(-x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, 0, 0, 1, 1);
        return this;
    }

    /** 術者のまわりを巡る破片。n 個を半径 r で回す */
    public FxDraw orbitShards(FxStyle s, int n, float r, float size, float degPerTick, float bob, int seed) {
        for (int i = 0; i < n; i++) {
            float h = hash(seed + i * 17), h2 = hash(seed + i * 31 + 5);
            push().rotY(i * 360F / n + time * degPerTick * (0.85F + 0.3F * h)).move(0, (h2 - 0.5F) * bob + Mth.sin(time * 0.08F + h * 9) * 0.08F, r * (0.85F + 0.3F * h))
                .rotX(h * 360 + time * 2.4F).rotZ(h2 * 360 + time * 1.7F).crystal(s, size * (0.3F + 0.25F * h2), size * (1.4F + h), 4).pop();
        }
        return this;
    }

    /** 面の荒い固体（岩の彫刻など）。v は1面=4頂点×6個（x y z u v 陰）を局所座標で並べた物。陰 0..1 は素材の色に掛ける暗さ */
    public FxDraw mesh(FxStyle s, float[] v) {
        use(s);
        for (int i = 0; i + 24 <= v.length; i += 24) {
            tn.set(v[i + 12] - v[i], v[i + 13] - v[i + 1], v[i + 14] - v[i + 2]).cross(v[i + 18] - v[i + 6], v[i + 19] - v[i + 7], v[i + 20] - v[i + 8]);
            float l = Mth.invSqrt(tn.lengthSquared() + 1e-12F), nx = tn.x * l, ny = tn.y * l, nz = tn.z * l, sun = 1;
            if (s.lit > 0) {
                m.transformDirection(tn.set(nx, ny, nz)).normalize();
                sun = 0.70F + 0.30F * Math.max(-0.6F, tn.y) + 0.14F * tn.x * tn.x + 0.06F * tn.z;
            }
            begin4();
            for (int k = i; k < i + 24; k += 6) {
                shade = Mth.clamp(sun * v[k + 5], 0, 1);
                local(v[k], v[k + 1], v[k + 2], v[k + 3], v[k + 4], 1, 0, 1, nx, ny, nz);
            }
            end4();
        }
        shade = 1;
        return this;
    }

    /**
     * 点ごとに濃さ・熱・欠けを持つ面の荒い固体（氷・割れた欠片）。1面=4頂点×9個（x y z u v 陰 熱 濃さ 欠け）、n=使う個数。
     * sun の向きの光を受けた面だけが熱を gain まで上げてきらめく（氷・硝子・刃。gain 0 で無し）。
     */
    public FxDraw facets(FxStyle s, float[] v, int n, float sunX, float sunY, float sunZ, float gain) {
        use(s);
        Vector3f o = m.transformPosition(new Vector3f()), w = new Vector3f();
        for (int i = 0; i + 36 <= n; i += 36) {
            tn.set(v[i + 18] - v[i], v[i + 19] - v[i + 1], v[i + 20] - v[i + 2]).cross(v[i + 27] - v[i + 9], v[i + 28] - v[i + 10], v[i + 29] - v[i + 11]);
            float l = Mth.invSqrt(tn.lengthSquared() + 1e-12F), nx = tn.x * l, ny = tn.y * l, nz = tn.z * l, spark = 0;
            if (gain > 0) {
                m.transformDirection(w.set(nx, ny, nz)).normalize();
                m.transformPosition(o.set((v[i] + v[i + 18]) * 0.5F, (v[i + 1] + v[i + 19]) * 0.5F, (v[i + 2] + v[i + 20]) * 0.5F));
                float d = -Mth.invSqrt(o.lengthSquared() + 1e-6F), hx = o.x * d + sunX, hy = o.y * d + sunY, hz = o.z * d + sunZ;
                float k = Math.abs(w.x * hx + w.y * hy + w.z * hz) * Mth.invSqrt(hx * hx + hy * hy + hz * hz + 1e-6F);
                k *= k;
                k *= k;
                k *= k;
                spark = gain * k * k;
            }
            begin4();
            for (int j = i; j < i + 36; j += 9) {
                shade = v[j + 5];
                local(v[j], v[j + 1], v[j + 2], v[j + 3], v[j + 4], v[j + 7], v[j + 8], v[j + 6] + spark, nx, ny, nz);
            }
            end4();
        }
        shade = 1;
        return this;
    }

    /** 鎖。経路に沿って輪を1つずつ、90度ずつ向きを変えて並べる。link=輪の長さ */
    public FxDraw chain(FxStyle s, FxPath p, float link) {
        double total = 0;
        for (int i = 1; i < p.n; i++) total += p.point(i).distanceTo(p.point(i - 1));
        int n = Math.max(1, (int) (total / (link * 0.72)));
        int seg = 1;
        double acc = 0, segLen = p.point(0).distanceTo(p.point(1));
        for (int i = 0; i < n; i++) {
            double want = (i + 0.5) * total / n;
            while (seg < p.n - 1 && acc + segLen < want) {
                acc += segLen;
                seg++;
                segLen = p.point(seg).distanceTo(p.point(seg - 1));
            }
            Vec3 a = p.point(seg - 1), b = p.point(seg);
            Vec3 c = a.lerp(b, (want - acc) / Math.max(segLen, 1e-5));
            push().at(c).face(b.subtract(a)).rotZ(i % 2 * 90 + 20);
            float w = link * 0.30F, l = link * 0.5F, t = link * 0.085F;
            move(w, 0, 0).box(s, t, t, l - t).move(-2 * w, 0, 0).box(s, t, t, l - t).move(w, 0, l - t).box(s, w + t, t, t).move(0, 0, -2 * (l - t)).box(s, w + t, t, t);
            pop();
        }
        return this;
    }

    static float hash(int i) {
        int h = i * 374761393;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 8 & 0xFFFF) / 65535F;
    }

    // ------------------------------------------------------------ 面（氾濫・津波）

    /**
     * 高さの格子を滑らかな面として描く。foam は泡・白波用の素材（null なら省く）。
     * 泡の素材は {@code FxSurface.foam} の大きい所ほど濃く現れる。
     */
    public FxDraw surface(FxStyle s, @javax.annotation.Nullable FxStyle foam, FxSurface f) {
        at(f.x(f.cols() / 2, f.rows() / 2), camY, f.z(f.cols() / 2, f.rows() / 2));
        surfacePass(s, f, false);
        if (foam != null) surfacePass(foam, f, true);
        return this;
    }

    private void surfacePass(FxStyle s, FxSurface f, boolean foam) {
        use(s);
        int w = f.cols(), h = f.rows();
        float[] x = new float[w * h], y = new float[w * h], z = new float[w * h], d = new float[w * h];
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                int a = j * w + i;
                double v = f.height(i, j, partial);
                x[a] = (float) (f.x(i, j) - camX);
                z[a] = (float) (f.z(i, j) - camZ);
                y[a] = Double.isNaN(v) ? Float.NaN : (float) (v - camY) + (foam ? 0.02F : 0);
                d[a] = foam ? f.foam(i, j, partial) : Mth.clamp(f.depth(i, j, partial), 0, 1);
            }
        }
        // 模様は世界の座標に貼り、格子が動いても滑らない
        float wx = (float) (camX - Math.floor(camX / 256) * 256), wz = (float) (camZ - Math.floor(camZ / 256) * 256);
        for (int j = 0; j < h - 1; j++) {
            for (int i = 0; i < w - 1; i++) {
                int a = j * w + i;
                if (Float.isNaN(y[a] + y[a + 1] + y[a + w] + y[a + w + 1])) continue;
                if (d[a] + d[a + 1] + d[a + w] + d[a + w + 1] <= 0.01F) continue;
                float fx = f.flowX(i, j) * time, fz = f.flowZ(i, j) * time;
                begin4();
                for (int k = 0; k < 4; k++) {
                    int c = a + (k == 1 || k == 2 ? 1 : 0) + (k >= 2 ? w : 0);
                    int l = c % w > 0 && !Float.isNaN(y[c - 1]) ? c - 1 : c, r = c % w < w - 1 && !Float.isNaN(y[c + 1]) ? c + 1 : c;
                    int u = c >= w && !Float.isNaN(y[c - w]) ? c - w : c, b = c < w * (h - 1) && !Float.isNaN(y[c + w]) ? c + w : c;
                    // 縦の差×横の差 = 上向きの法線
                    float ax = x[b] - x[u], ay = y[b] - y[u], az = z[b] - z[u], bx = x[r] - x[l], by = y[r] - y[l], bz = z[r] - z[l];
                    tn.set(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx);
                    if (tn.lengthSquared() < 1e-9F) tn.set(0, 1, 0);
                    if (tn.y < 0) tn.negate();
                    tn.normalize();
                    float su = wx + x[c], sv = wz + z[c];
                    raw(x[c], y[c], z[c], (su - fx) * st.au - offAu, (sv - fz) * st.av - offAv, su * st.bu - offBu, sv * st.bv - offBv, 0.5F, 0.5F,
                        1, 1 - d[c], 1, tn.x, tn.y, tn.z);
                }
                end4();
            }
        }
    }

    // ------------------------------------------------------------ 頂点の格子（FxSerpent の胴とひれ）

    /** 格子1頂点の要素数: x y z（カメラ相対） nx ny nz u v 濃さ 侵食 熱 */
    static final int NET = 11;

    /**
     * 計算済みの頂点を格子に張る。列 i=幅方向、行 j=長さ方向。u,v は絵の繰り返し座標（絵は横=長さ・縦=幅）。
     * 絵の上に流す模様(flow)は、縦を skin=胴なら長さ方向（尾へ流れる）、ひれなら先の方へ向ける
     */
    void net(FxStyle s, float[] v, int cols, int rows, boolean tube) {
        use(s);
        boolean ext = st.mode != FxStyle.TILE && st.mode != FxStyle.STRIP;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                int a = (j * (cols + 1) + i) * NET, b = a + NET, c = a + (cols + 1) * NET;
                // 完全に欠けた所は送らない
                if (v[a + 9] >= 1F && v[b + 9] >= 1F && v[c + 9] >= 1F && v[c + NET + 9] >= 1F) continue;
                begin4();
                netVert(v, a, i, j, cols, rows, ext, tube);
                netVert(v, b, i + 1, j, cols, rows, ext, tube);
                netVert(v, c + NET, i + 1, j + 1, cols, rows, ext, tube);
                netVert(v, c, i, j + 1, cols, rows, ext, tube);
                end4();
            }
        }
    }

    private void netVert(float[] d, int o, int i, int j, int cols, int rows, boolean ext, boolean tube) {
        float u = d[o + 6], v = d[o + 7], bu = ext && tube ? v : u, bv = !ext ? v : tube ? u : i / (float) cols;
        raw(d[o], d[o + 1], d[o + 2], ext ? u : u * st.au - offAu, ext ? v : v * st.av - offAv, bu * st.bu - offBu, bv * st.bv - offBv,
            j / (float) rows, i / (float) cols, d[o + 8], d[o + 9], d[o + 10], d[o + 3], d[o + 4], d[o + 5]);
    }

    // ------------------------------------------------------------ 捕まえたモデル

    /** {@link FxCapture} で採ったモデルを、この素材で描く（残像・炎や水でできた龍頭など） */
    public FxDraw captured(FxStyle s, FxCapture c) {
        return captured(s, c, null);
    }

    /** 採ったモデルの点ごとの欠け具合 0..1（局所座標 → erode）。体の端から変わっていく変化に使う */
    public interface Eaten {
        float at(float x, float y, float z);
    }

    public FxDraw captured(FxStyle s, FxCapture c, @javax.annotation.Nullable Eaten eaten) {
        use(s);
        float[] v = c.data;
        for (int i = 0; i + 32 <= c.size; i += 32) {
            begin4();
            for (int k = 0; k < 4; k++) {
                int o = i + k * 8;
                float gone = eaten == null ? 0 : eaten.at(v[o], v[o + 1], v[o + 2]);
                m.transformPosition(tmp.set(v[o], v[o + 1], v[o + 2]));
                m.transformDirection(tn.set(v[o + 5], v[o + 6], v[o + 7])).normalize();
                float nu = (v[o] + v[o + 2]) * 0.9F, nv = v[o + 1] * 0.9F;
                if (st.mode == FxStyle.TILE) {
                    raw(tmp.x, tmp.y, tmp.z, nu * st.au - offAu, nv * st.av - offAv, nu * st.bu - offBu, nv * st.bv - offBv, 0.5F, 0.5F, 1, gone, 1, tn.x, tn.y, tn.z);
                } else {
                    raw(tmp.x, tmp.y, tmp.z, v[o + 3], v[o + 4], nu - offBu, nv - offBv, 0.5F, 0.5F, 1, gone, 1, tn.x, tn.y, tn.z);
                }
            }
            end4();
        }
        return this;
    }

    // ------------------------------------------------------------ 歪み

    /** 広がる輪の歪み（衝撃波）。カメラを向く板。r は 0..1 の輪の位置 */
    public FxDraw warpRing(Vec3 pos, float size, float r, float width, float power) {
        FxStyle s = WARP;
        s.shape = 0;
        s.a0 = r;
        s.a1 = width;
        return warp(s, pos, size, power);
    }

    /** 陽炎 */
    public FxDraw warpHeat(Vec3 pos, float size, float power) {
        FxStyle s = WARP;
        s.shape = 1;
        s.a0 = (float) (pos.x * 0.21 % 1);
        s.a1 = wrap((float) (pos.y * 0.21) - time * 0.02F);
        s.b0 = (float) (pos.z * 0.17 % 1);
        s.b1 = wrap(-time * 0.031F);
        return warp(s, pos, size, power);
    }

    /** 重力レンズ（吸い込む歪み）。負の power で膨らむ */
    public FxDraw warpLens(Vec3 pos, float size, float power) {
        WARP.shape = 2;
        return warp(WARP, pos, size, power);
    }

    private static final FxStyle WARP = FxStyle.disc();

    private FxDraw warp(FxStyle s, Vec3 pos, float size, float power) {
        if (hand) return this;
        s.alpha = Math.min(1, Math.abs(power));
        s.heat = 1;
        use(s);
        p1 = p1 & 0x00FFFFFF | FxTextures.noiseLayer << 24;
        target = warps;
        float x = (float) (pos.x - camX), y = (float) (pos.y - camY), z = (float) (pos.z - camZ);
        boolean heatKind = s.shape == 1;
        begin4();
        for (int k = 0; k < 4; k++) {
            int i = k == 1 || k == 2 ? 1 : -1, j = k >= 2 ? 1 : -1;
            raw(x + (right.x * i + up.x * j) * size, y + (right.y * i + up.y * j) * size, z + (right.z * i + up.z * j) * size,
                heatKind ? s.a0 + i * 0.35F : s.a0, heatKind ? s.a1 + j * 0.35F : s.a1, heatKind ? s.b0 + i * 0.6F : 0, heatKind ? s.b1 + j * 0.6F : 0,
                i * 0.5F + 0.5F, j * 0.5F + 0.5F, 1, 0, 1, 0, 0, 1);
        }
        end4();
        target = quads;
        return this;
    }

    // ------------------------------------------------------------ 投影デカールと灯り

    /** 地面へ投影する（ひび・焦げ・墨・霜・影）。size=半径, yaw=度, depth=上下に効く厚み */
    public FxDraw decal(FxStyle s, Vec3 pos, float size, float yaw, float depth) {
        return decal(s, pos, new Vec3(0, 1, 0), size, size, yaw, depth);
    }

    /** 任意の面へ投影する。normal は面の法線（壁のひびなど） */
    public FxDraw decal(FxStyle s, Vec3 pos, Vec3 normal, float w, float h, float yaw, float depth) {
        if (hand || !FxQuality.decals()) return this;
        at(pos).use(s);
        Quaternionf r = new Quaternionf().rotationTo(0, 1, 0, (float) normal.x, (float) normal.y, (float) normal.z).rotateY(yaw * Mth.DEG_TO_RAD);
        Vector3f x = r.transform(new Vector3f(1, 0, 0)), y = r.transform(new Vector3f(0, 1, 0)), z = r.transform(new Vector3f(0, 0, 1));
        float asp = sheet ? s.sprite.aspect : 1;
        float r0 = 0, r1 = 0, r2 = 1, r3 = 1;
        int mode = p1 & 15, layer = p1 >> 16 & 255;
        float cx = (float) (pos.x - camX), cy = (float) (pos.y - camY), cz = (float) (pos.z - camZ);
        w *= asp;
        if (sheet) {
            // 余白を落とした絵の範囲だけの箱にする
            FxSprite sp = s.sprite;
            float ox = (sp.tx0 + sp.tx1 - 1) * w, oz = (sp.ty0 + sp.ty1 - 1) * h;
            cx += x.x * ox + z.x * oz;
            cy += x.y * ox + z.y * oz;
            cz += x.z * ox + z.z * oz;
            w *= sp.tx1 - sp.tx0;
            h *= sp.ty1 - sp.ty0;
            r0 = ru0;
            r1 = rv0;
            r2 = ru1;
            r3 = rv1;
        } else if (s.mode == FxStyle.TILE) {
            r0 = s.au;
            r1 = s.av;
            r2 = -offAu;
            r3 = -offAv;
        } else if (s.shape == 2) {
            mode = 6;
            layer = FxTextures.noiseLayer;
            r0 = s.a0;
            r1 = s.a1;
            r2 = s.warp;
            r3 = s.b1;
        } else {
            mode = 2;
        }
        int packed = p1 & 0xFF30 | mode | layer << 16 | (s.mode == FxStyle.TILE ? p1 & 0xFF000000 : 0xFF000000);
        // 地面の明るさ。塗りの跡が夜に浮かないように
        float lv = s.lit <= 0 ? 1 : FxEngine.lightLevel(lgt & 255);
        int lit = b(lv) * 0x010101;
        decals.add(cx, cy, cz, x.x * w, x.y * w, x.z * w, y.x * depth, y.y * depth, y.z * depth, z.x * h, z.y * h, z.z * h,
            r0, r1, r2, r3, tint | b(s.alpha) << 24, b(s.erode) | b(s.heat * 0.25F) << 8 | b(s.glow) << 16 | b(s.bloom * 0.5F) << 24, packed, lit);
        return this;
    }

    /** 周囲の地形と生き物を実際に照らす灯り。power 1 で焚き火ほど、4 で閃光 */
    public FxDraw light(Vec3 pos, float radius, int rgb, float power) {
        if (power <= 0.01F || radius <= 0.05F) return this;
        float x = (float) (pos.x - camX), y = (float) (pos.y - camY), z = (float) (pos.z - camZ);
        if (lightCount < 16) {
            int i = lightCount++ * 4;
            lightPos[i] = x;
            lightPos[i + 1] = y;
            lightPos[i + 2] = z;
            lightPos[i + 3] = radius;
            lightCol[i] = (rgb >> 16 & 255) / 255F * power * 0.5F;
            lightCol[i + 1] = (rgb >> 8 & 255) / 255F * power * 0.5F;
            lightCol[i + 2] = (rgb & 255) / 255F * power * 0.5F;
        }
        if (!FxQuality.lights() || lights.size() >= FxQuality.maxLights()) return this;
        // 画面の外に完全に出ている灯りは描かない
        if (x * fwd.x + y * fwd.y + z * fwd.z < -radius) return this;
        lights.add(x, y, z, radius, 0, 0, 0, radius, 0, 0, 0, radius, radius, 0, 0, 0,
            rgb >> 16 & 255 | rgb & 0xFF00 | (rgb & 255) << 16 | b(power * 0.25F) << 24, 0, 0, 0);
        return this;
    }
}
