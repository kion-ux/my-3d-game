package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.combat.CombatState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 近接の軌跡。刀は細く鋭い三日月、拳は短い突きの光条、蹴り上げ・叩き落としは縦の弧。
 * アニメの当たりの瞬間にちょうど振り抜かれるよう、サーバーから届いた当たりtickに合わせて描く。
 */
public final class MeleeArcs {
    private static final List<Arc> ARCS = new ArrayList<>();

    private MeleeArcs() {}

    /**
     * @param tilt  面の傾き（度）。0=水平、90=縦
     * @param from  始まりの角度（度、正面が0、右が正）
     * @param to    終わりの角度
     * @param width 弧の太さの割合
     */
    private record Shape(float tilt, float from, float to, float radius, float width, int color, boolean thrust) {}

    private static final int STEEL = 0xDCEBFF, CHI = 0xFFE9B8;
    private static final Shape[] SWORD = {
        new Shape(24, 105, -100, 2.5F, 0.30F, STEEL, false), new Shape(-20, -110, 105, 2.5F, 0.30F, STEEL, false),
        new Shape(58, 110, -115, 2.7F, 0.34F, STEEL, false), new Shape(84, 125, -80, 3.0F, 0.42F, STEEL, false)};
    private static final Shape[] FIST = {
        new Shape(0, 0, 0, 1.7F, 0.12F, CHI, true), new Shape(0, 0, 0, 1.7F, 0.12F, CHI, true),
        new Shape(14, 100, -70, 1.7F, 0.22F, CHI, false), new Shape(-12, -120, 90, 2.0F, 0.30F, CHI, false)};
    private static final Shape LAUNCH = new Shape(88, -95, 100, 2.0F, 0.32F, CHI, false), SLAM = new Shape(90, 125, -75, 2.2F, 0.36F, CHI, false);

    private static final class Arc {
        final Entity who;
        final Shape shape;
        final int hit;
        final float yaw, pitch, scale;
        int age;

        Arc(Entity who, Shape shape, int hit, float yaw, float pitch, float scale) {
            this.who = who;
            this.shape = shape;
            this.hit = hit;
            this.yaw = yaw;
            this.pitch = pitch;
            this.scale = scale;
        }
    }

    private static Shape shape(MeleeCut c) {
        int set = c.style.net, step = Math.min(c.step, 4);
        return switch (c.move.kind) {
            case LAUNCH -> LAUNCH;
            case SLAM -> SLAM;
            case SPRINT -> set == 0 ? FIST[3] : SWORD[2];
            default -> set == 0 ? FIST[step - 1] : SWORD[step - 1];
        };
    }

    /** 刃の走る面の傾き（度）。正なら右が上がる */
    public static float tilt(MeleeCut c) {
        float[] way = dev.kiso.ninkai.client.combat.melee.BladeTrail.way(c);
        return way != null ? way[0] : shape(c).tilt;
    }

    /** 右から左へ振る手か */
    public static boolean leftward(MeleeCut c) {
        float[] way = dev.kiso.ninkai.client.combat.melee.BladeTrail.way(c);
        return way != null ? way[1] > 0 : shape(c).from > shape(c).to;
    }

    public static void play(MeleeCut c) {
        Entity e = c.who;
        int set = c.style.net;
        Shape s = shape(c);
        Vec3 d = c.fx.dir;
        ARCS.add(new Arc(e, s, c.hit, (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), (float) (-Math.asin(Mth.clamp(d.y, -1, 1)) * Mth.RAD_TO_DEG),
            (set == 2 ? 0.72F : set == 3 ? 1.12F : 1F) * Mth.clamp(e.getBbHeight() / 1.8F, 0.6F, 3F)));
    }

    static void tick() {
        ARCS.removeIf(a -> {
            // 当たって止まっている間は軌跡も残る
            if (!(a.who instanceof LivingEntity l) || !CombatState.stiff(l)) a.age++;
            return a.age > a.hit + 6 || a.who.isRemoved();
        });
    }

    static void clear() {
        ARCS.clear();
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        if (ARCS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        VertexConsumer vc = buffers.getBuffer(CombatRenderTypes.GLOW);
        for (Arc a : ARCS) {
            float t = a.age + (a.who instanceof LivingEntity l && CombatState.stiff(l) ? 0 : partial);
            // 当たりの2tick前から振り始め、当たった瞬間に振り抜き、4tickで細く消える
            float sweep = Mth.clamp((t - (a.hit - 2F)) / 2.4F, 0F, 1F);
            float gone = Mth.clamp((t - a.hit - 0.6F) / 4.4F, 0F, 1F);
            if (sweep <= 0 || gone >= 1) continue;
            boolean own = a.who == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            Vec3 o = a.who.getPosition(partial).add(0, a.who.getBbHeight() * (own ? 0.74 : 0.66), 0).subtract(cam);
            pose.pushPose();
            pose.translate(o.x, o.y, o.z);
            pose.mulPose(new Quaternionf().rotateY((180 - a.yaw) * Mth.DEG_TO_RAD).rotateX(-a.pitch * Mth.DEG_TO_RAD * (a.shape.tilt > 80 ? 0.3F : 0.8F)));
            if (a.shape.thrust) thrust(pose, vc, a, sweep, gone, own);
            else crescent(pose, vc, a, sweep, gone, own);
            pose.popPose();
        }
    }

    /** 正面は -Z。弧の面を Z 軸まわりに傾ける */
    private static void crescent(PoseStack pose, VertexConsumer vc, Arc a, float sweep, float gone, boolean own) {
        Shape s = a.shape;
        pose.mulPose(new Quaternionf().rotateZ(s.tilt * Mth.DEG_TO_RAD));
        PoseStack.Pose m = pose.last();
        float r = s.radius * a.scale;
        float eased = 1F - (1F - sweep) * (1F - sweep);
        // 尾も追いついてくるので、消える時は先端へ吸い込まれるように細る
        float head = eased, tail = Math.max(0F, eased - 0.95F) + gone * 0.75F;
        int n = 22;
        Vector3f[] outer = new Vector3f[n + 1], inner = new Vector3f[n + 1], mid = new Vector3f[n + 1];
        for (int i = 0; i <= n; i++) {
            float k = Mth.lerp(i / (float) n, tail, head), u = i / (float) n;
            float ang = Mth.lerp(k, s.from, s.to) * Mth.DEG_TO_RAD;
            // 頭が太く、尾が細い三日月
            float w = s.width * r * (float) Math.pow(Math.sin(Math.PI * Math.pow(u, 1.9)), 0.8) * (1F - gone * 0.7F);
            float x = Mth.sin(ang), z = -Mth.cos(ang);
            // 横から見ても線にならないよう、少しだけ反らせる
            float lift = 0.10F * r * Mth.cos(ang);
            outer[i] = new Vector3f(x * r, lift, z * r);
            mid[i] = new Vector3f(x * (r - w * 0.22F), lift * 0.9F, z * (r - w * 0.22F));
            inner[i] = new Vector3f(x * (r - w), lift * 0.5F, z * (r - w));
        }
        float fade = (1F - gone) * (own ? 0.62F : 0.95F);
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1) / (float) n;
            int a0 = (int) (255 * fade * u0), a1 = (int) (255 * fade * u1);
            strip(m, vc, outer[i], outer[i + 1], mid[i + 1], mid[i], 0xFFFFFF, a0, a1, a1, a0);
            strip(m, vc, mid[i], mid[i + 1], inner[i + 1], inner[i], s.color, (int) (a0 * 0.62F), (int) (a1 * 0.62F), 0, 0);
        }
    }

    /** 拳の突き: 先細りの光条を数本、前へ走らせる */
    private static void thrust(PoseStack pose, VertexConsumer vc, Arc a, float sweep, float gone, boolean own) {
        PoseStack.Pose m = pose.last();
        float r = a.shape.radius * a.scale, side = a.hashCode() % 2 == 0 ? 0.22F : -0.22F;
        float fade = (1F - gone) * (own ? 0.5F : 0.85F);
        for (int i = 0; i < 5; i++) {
            float ang = i * Mth.TWO_PI / 5F + a.yaw, d = 0.10F + 0.05F * (i % 2);
            float x = side + Mth.cos(ang) * d, y = Mth.sin(ang) * d;
            float z0 = -Mth.lerp(gone, 0.35F, 0.9F) * r, z1 = -(0.35F + 0.65F * sweep) * r * (i % 2 == 0 ? 1F : 0.88F);
            float w = 0.026F * a.scale;
            int c = (int) (255 * fade);
            strip(m, vc, new Vector3f(x, y - w, z1), new Vector3f(x, y + w, z1), new Vector3f(x * 0.6F, y * 0.6F, z0), new Vector3f(x * 0.6F, y * 0.6F, z0), 0xFFFFFF, c, c, 0, 0);
            strip(m, vc, new Vector3f(x - w, y, z1), new Vector3f(x + w, y, z1), new Vector3f(x * 0.6F, y * 0.6F, z0), new Vector3f(x * 0.6F, y * 0.6F, z0), a.shape.color, c, c, 0, 0);
        }
    }

    private static void strip(PoseStack.Pose m, VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, int ca, int cb, int cc, int cd) {
        v(m, vc, a, rgb, ca); v(m, vc, b, rgb, cb); v(m, vc, c, rgb, cc); v(m, vc, d, rgb, cd);
    }

    private static void v(PoseStack.Pose m, VertexConsumer vc, Vector3f p, int rgb, int alpha) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(Mth.clamp(alpha, 0, 255) << 24 | rgb);
    }
}
