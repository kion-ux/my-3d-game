package dev.kiso.ninkai.client.cloth;

import dev.kiso.ninkai.client.anim.rig.Rig;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人が着ている一組の布の、今の動き */
public final class ClothState {
    final ClothOutfit outfit;
    public final ClothGrid[] grids;
    final ClothMesh[] meshes;
    final ClothBody body = new ClothBody();
    /** モデル(px) → 足元原点・ワールド軸(ブロック) */
    public final Matrix4f root = new Matrix4f();
    ClothBody.Bones bones;

    private double at = Double.NaN;
    private float left;
    private boolean fresh = true;
    private int still;
    /** 眠っているか（計算を休む） */
    boolean asleep;
    private Vec3 pos = Vec3.ZERO;
    private float vx, vy, vz, ax, ay, az;
    private final Quaternionf turn = new Quaternionf(), turnO = new Quaternionf();
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f();
    private int frame = -1;
    /** 使う側が自由に使う値（外套の開き具合など） */
    public final float[] mem = new float[12];

    ClothState(ClothOutfit outfit) {
        this.outfit = outfit;
        int n = outfit.sheets.size();
        grids = new ClothGrid[n];
        meshes = new ClothMesh[n];
        for (int i = 0; i < n; i++) {
            grids[i] = outfit.sheets.get(i).grid();
            meshes[i] = new ClothMesh(outfit.sheets.get(i), grids[i]);
        }
    }

    /** 骨の行列(px → 足元原点・ワールド軸)。{@link ClothOutfit.Shaper} から呼ぶ */
    public boolean bone(String name, Matrix4f out) {
        if (!bones.bone(name, out)) return false;
        root.mul(out, out);
        return true;
    }

    /** 布の座標（足元原点・ワールド軸）→ モデル(px)。計算した時と違う所（試着人形など）へ描く時も、体にぴたりと付く */
    Matrix4f drawn() {
        return root.invert(new Matrix4f());
    }

    /** 体の速さ(ブロック/秒、なめらかにした値) */
    public float speed() {
        return (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
    }

    /** このこま（か直前のこま）に計算されたか。一人称などで描かれていない間は偽 */
    public boolean fresh() {
        return dev.kiso.ninkai.client.model.NkClock.now() - at < 2.5;
    }

    public float vx() { return vx; }
    public float vy() { return vy; }
    public float vz() { return vz; }

    /** 布がばたついている強さ(ブロック/秒) */
    public float busy() {
        float b = 0F;
        for (ClothGrid g : grids) b = Math.max(b, g.busy);
        return b;
    }

    /** 今のこまの計算。1こまに何度描かれても1回だけ */
    void update(LivingEntity e, Vec3 feet, double now, int frame, Matrix4f place, ClothBody.Bones bones, float distance, boolean real) {
        if (this.frame == frame) return;
        this.frame = frame;
        this.bones = bones;
        root.set(place);
        float dt = Double.isNaN(at) ? 9F : (float) ((now - at) / 20.0);
        at = now;
        if (dt < 0F || dt > 0.6F) fresh = true;
        dt = Mth.clamp(dt, 0F, 0.1F);

        // ---- 留める点
        float moved = 0F, sx = 1F;
        for (int i = 0; i < grids.length; i++) {
            ClothSheet s = outfit.sheets.get(i);
            ClothGrid g = grids[i];
            if (!bone(s.bone, m)) return;
            System.arraycopy(g.pin, 0, g.pinO, 0, g.pin.length);
            for (int c = 0; c < g.cols; c++) {
                m.transformPosition(s.pins[c][0], s.pins[c][1], s.pins[c][2], v);
                moved = Math.max(moved, Math.abs(g.pin[c * 3] - v.x) + Math.abs(g.pin[c * 3 + 1] - v.y) + Math.abs(g.pin[c * 3 + 2] - v.z));
                g.pin[c * 3] = v.x;
                g.pin[c * 3 + 1] = v.y;
                g.pin[c * 3 + 2] = v.z;
            }
            sx = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02());
            for (int c = 0; c < g.cols; c++) g.len[c] = s.length[c] / (g.rows - 1) * sx;
            for (int r = 0; r < g.rows; r++) {
                float t = r / (float) (g.rows - 1);
                g.wide[r] = s.wide(t) * sx;
                g.hang[r] = s.hang(t) * sx;
            }
            meshes[i].unit = sx;
        }
        body.margin = outfit.over;
        body.shapes(bones, root, 1F);

        // ---- 体の回り
        if (bone("chest", m)) {
            m.getUnnormalizedRotation(turn);
            m.transformDirection(across.set(1F, 0F, 0F)).normalize();
        }
        if (fresh) turnO.set(turn);

        // ---- 体の速さ
        double jump = feet.distanceToSqr(pos);
        if (fresh || jump > 36 || dt <= 0F) {
            if (dt > 0F || fresh) {
                Vec3 d = real ? feet.subtract(e.xo, e.yo, e.zo) : Vec3.ZERO;
                if (fresh) { // 描かれていなかった間の速さは、tick の動きから
                    vx = d.lengthSqr() > 9 ? 0F : (float) (e.getX() - e.xo) * 20F;
                    vy = d.lengthSqr() > 9 ? 0F : (float) (e.getY() - e.yo) * 20F;
                    vz = d.lengthSqr() > 9 ? 0F : (float) (e.getZ() - e.zo) * 20F;
                }
                ax = ay = az = 0F;
            }
        } else {
            float k = 1F - (float) Math.exp(-dt / 0.05F), ka = 1F - (float) Math.exp(-dt / 0.035F);
            float nx = vx + ((float) (feet.x - pos.x) / dt - vx) * k, ny = vy + ((float) (feet.y - pos.y) / dt - vy) * k, nz = vz + ((float) (feet.z - pos.z) / dt - vz) * k;
            ax += ((nx - vx) / dt - ax) * ka;
            ay += ((ny - vy) / dt - ay) * ka;
            az += ((nz - vz) / dt - az) * ka;
            vx = nx;
            vy = ny;
            vz = nz;
        }
        pos = feet;

        // ---- 風
        boolean near = distance < 24F;
        float wind = near && real ? breeze(e) : near ? 0.35F : 0F, t = (float) (now / 20.0 % 7200.0);
        float gust = wind * (0.55F + 0.45F * Mth.sin(t * 0.7F + e.getId()) + 0.35F * Mth.sin(t * 1.9F + e.getId() * 0.7F)), dir = 0.9F * Mth.sin(t * 0.05F) + t * 0.01F;
        body.motion(vx, vy, vz, ax, ay, az, gust * Mth.cos(dir), 0F, gust * Mth.sin(dir));
        body.ground = real ? floor(e, feet) : 0.02F;

        if (outfit.shaper != null) outfit.shaper.shape(e, this, fresh ? 0F : dt);

        // ---- 眠る
        boolean quiet = moved < 0.0012F && speed() < 0.05F && wind < 0.05F && !pulled() && busy() < 0.08F;
        still = quiet ? still + 1 : 0;
        asleep = still > 20;

        if (fresh) {
            for (ClothGrid g : grids) g.settle();
            for (int i = 0; i < 60; i++) advance(1F);
            fresh = false;
            left = 0F;
        } else if (!asleep) {
            carry();
            float h = ClothGrid.STEP;
            left += dt;
            int n = (int) (left / h);
            if (n > 13) { // 描画がとても遅い時は、時間を捨てて重さを抑える
                left = 13 * h;
                n = 13;
            }
            if (distance > 40F) n = Math.min(n, 3);
            left = Math.max(0F, left - n * h);
            if (left > h) left = 0F;
            for (int i = 1; i <= n; i++) advance(i / (float) n);
            for (ClothGrid g : grids) if (!g.sane()) g.settle();
        }
        turnO.set(turn);
        for (int i = 0; i < grids.length; i++) {
            grids[i].present(asleep ? 0F : left);
            meshes[i].stale();
        }
    }

    private void advance(float f) {
        for (ClothGrid g : grids) g.step(body, f);
        if (outfit.seam <= 0 || grids.length < 2) return;
        ClothGrid a = grids[0], b = grids[1];
        float x = across.x, y = across.y, z = across.z;
        for (int r = 1; r < Math.min(a.rows, b.rows); r++) {
            int i = a.at(0, r), j = b.at(0, r);
            float dx = a.p[i] - b.p[j], dy = a.p[i + 1] - b.p[j + 1], dz = a.p[i + 2] - b.p[j + 2];
            if (r > outfit.seam) { // 縫い目の下: 左右が入れ違いにならないだけ
                float d = dx * x + dy * y + dz * z;
                if (d >= 0F) continue;
                dx = x * d;
                dy = y * d;
                dz = z * d;
            }
            a.p[i] -= dx * 0.5F;
            a.p[i + 1] -= dy * 0.5F;
            a.p[i + 2] -= dz * 0.5F;
            b.p[j] += dx * 0.5F;
            b.p[j + 1] += dy * 0.5F;
            b.p[j + 2] += dz * 0.5F;
        }
    }

    /** 体の右の向き */
    private final Vector3f across = new Vector3f(1F, 0F, 0F);

    private boolean pulled() {
        for (ClothGrid g : grids) for (float k : g.pull) if (k > 0F) return true;
        return false;
    }

    private void carry() {
        Quaternionf d = new Quaternionf(turn).mul(turnO.conjugate(new Quaternionf())).normalize();
        if (d.w < 0F) d.set(-d.x, -d.y, -d.z, -d.w);
        float angle = 2F * (float) Math.acos(Math.min(1F, d.w));
        if (angle < 0.01F) return;
        // 速く回るほど、布も連れて回る割合を増やす（宙返りで体に巻き付かない）
        float share = 0.25F + 0.45F * Mth.clamp((angle - 0.05F) / 0.35F, 0F, 1F);
        Matrix3f r = new Matrix3f().rotation(new Quaternionf().slerp(d, share));
        float[] f = {r.m00(), r.m10(), r.m20(), r.m01(), r.m11(), r.m21(), r.m02(), r.m12(), r.m22()};
        if (!bone(Rig.NAMES[Rig.CHEST], m)) return;
        for (ClothGrid g : grids) g.carry(f, m.m30(), m.m31(), m.m32());
    }

    /** 屋外の風(ブロック/秒)。雨と嵐で強まり、屋内では止む */
    private float breeze(LivingEntity e) {
        if (still > 200 || (e.tickCount + e.getId()) % 20 == 0 || breeze < 0F) {
            boolean open = e.level().canSeeSky(e.blockPosition().above());
            breeze = !open ? 0.25F : (0.9F + perch(e)) + 1.6F * e.level().getRainLevel(1F) + 1.6F * e.level().getThunderLevel(1F);
        }
        return breeze;
    }

    /** 屋根や鳥居や崖の縁など、まわりより高い所では風が強い */
    private static float perch(LivingEntity e) {
        int y = e.getBlockY(), low = 0;
        for (int i = 0; i < 4; i++) {
            int x = e.getBlockX() + (i < 2 ? i * 16 - 8 : 0), z = e.getBlockZ() + (i < 2 ? 0 : i * 16 - 40);
            if (e.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) < y - 9) low++;
        }
        return low < 2 ? 0F : 1.1F * (low - 1);
    }

    private float breeze = -1F;
    private int floorTick = -1;
    private double floorY = Double.NEGATIVE_INFINITY;

    private float floor(LivingEntity e, Vec3 feet) {
        if (floorTick != e.tickCount) {
            floorTick = e.tickCount;
            var hit = e.level().clip(new net.minecraft.world.level.ClipContext(new Vec3(e.getX(), e.getY() + 0.4, e.getZ()), new Vec3(e.getX(), e.getY() - 2.2, e.getZ()),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
            floorY = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? Double.NEGATIVE_INFINITY : hit.getLocation().y;
        }
        return (float) (floorY - feet.y) + 0.02F;
    }
}
