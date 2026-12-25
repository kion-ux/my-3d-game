package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.fx.wind.Strand;
import dev.kiso.ninkai.client.fx.wind.Wires;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.ninja.MoveState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 鉤糸の間の体。クリップが決めた背骨と脚に、実際の糸の向きを重ねる:
 * 体の軸を糸へ吊り、糸を持つ腕（箱の腕）をまっすぐ糸の先へ向ける。
 */
final class WirePose {
    private static final Matrix4f ROOT = new Matrix4f();
    private static final Matrix3f INV = new Matrix3f();
    private static final Quaternionf Q = new Quaternionf(), CHEST = new Quaternionf(), ID = new Quaternionf();
    private static final Vector3f V = new Vector3f();

    private WirePose() {}

    /** 移動のクリップの代わりに使う名前。糸と関係なければ null */
    static String clip(LivingEntity e, MoveState m) {
        if (m == MoveState.WIRE_AIR) return e.getY() - e.yo < -0.75 ? "wire_dive" : "wire_air";
        Wires w = Wires.peek(e);
        return w == null ? "wire_air" : w.bow() ? "wire_bow" : w.zip() ? "wire_zip" : "wire_swing";
    }

    static boolean left(LivingEntity e) {
        Wires w = Wires.peek(e);
        return w != null && w.left();
    }

    static float phase(LivingEntity e) {
        Wires w = Wires.peek(e);
        return w == null ? 0.3F : w.phase();
    }

    /** すべての層の後、{@link Pose#solve} の前 */
    static void apply(LivingEntity e, Pose p, float partial) {
        Wires w = Wires.peek(e);
        if (w == null || !(e instanceof AbstractClientPlayer pl)) return;
        PlayerPoser.root(pl, partial, ROOT);
        ROOT.normal(INV).transpose(); // 回転だけの行列なので、転置が逆行列
        float k = w.blend(partial);
        if (k > 0.001F) {
            Vec3 up = w.up(partial);
            toModel(up);
            p.rot[Rig.HIPS].premul(Q.rotationTo(0F, 1F, 0F, V.x, V.y, V.z).slerp(ID, 1F - k, new Quaternionf()));
            // 頭は体ほど傾けず、行く先を見続ける
            p.rot[Rig.HEAD].premul(Q.slerp(ID, 1F - 0.45F * k).conjugate());
        }
        double now = NkClock.now();
        for (int h = 0; h < 2; h++) {
            Strand s = w.strand(h);
            float a = s == null ? 0F : s.arm(now);
            if (a <= 0.001F) continue;
            CHEST.set(p.rot[Rig.ROOT]).mul(p.rot[Rig.HIPS]).mul(p.rot[Rig.TORSO]).mul(p.rot[Rig.CHEST]);
            toModel(s.at(partial).subtract(e.getPosition(partial).add(0, WireRules.GRIP, 0)));
            int arm = h == 0 ? Rig.ARM_R : Rig.ARM_L;
            CHEST.transformInverse(V).normalize();
            p.rot[arm].slerp(Q.rotationTo(0F, -1F, 0F, V.x, V.y, V.z), a);
            p.rot[arm + 1].slerp(Q.rotationX(0.07F), a);
            p.ikWeight[h] *= 1F - a;
            // 引かれた肩が上がる
            p.pos[arm].lerp(V.mul(0.9F), a);
        }
    }

    /** 急降下: 体の軸を進む向き v へ倒す（頭が先）。顔は落ちていく先を見る */
    static void along(LivingEntity e, Pose p, float partial, Vec3 v, float k, float rise) {
        if (v.lengthSqr() < 0.01 || !(e instanceof AbstractClientPlayer pl)) return;
        PlayerPoser.root(pl, partial, ROOT);
        ROOT.normal(INV).transpose();
        toModel(v);
        float down = Math.max(0F, -V.y);
        // 真下へ落ちる時も、必ず前へ倒れて頭を下にする（後ろへ折れない）
        V.z = Math.min(V.z, -0.12F);
        V.normalize();
        Quaternionf to = Q.rotationTo(0F, 1F, 0F, V.x, V.y, V.z);
        p.rot[Rig.HIPS].premul(to.slerp(ID, 1F - k, new Quaternionf()));
        p.pos[Rig.HIPS].y += rise * down * k;
    }

    /** ワールドの向き → 模型の向き（正規化） */
    private static void toModel(Vec3 d) {
        INV.transform(V.set((float) d.x, (float) d.y, (float) d.z)).normalize();
    }

    /** 一人称: 糸を持つ手を、画面の中で糸の先へ伸ばす */
    static void firstPerson(LivingEntity e, FpFrame out) {
        Wires w = Wires.peek(e);
        if (w == null) return;
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        double now = NkClock.now();
        float partial = PlayerPoser.partial();
        for (int h = 0; h < 2; h++) {
            Strand s = w.strand(h);
            float a = s == null ? 0F : s.arm(now);
            if (a <= 0.001F) continue;
            Vec3 d = s.at(partial).subtract(cam.getPosition());
            cam.rotation().transformInverse(V.set((float) d.x, (float) d.y, (float) d.z)).normalize();
            float side = h == 0 ? 1F : -1F;
            // 糸の先が画面の外（真上や後ろ）でも、手首は画面の上の縁に残す
            float x = Mth.clamp(side * 9.5F + V.x * 5F, -13.5F, 13.5F), y = Mth.clamp(-6F + V.y * 8F, -9F, 1.4F), z = -13F + V.z * 1.2F;
            // 前腕は、画面の外にある肘から手首へ向ける（腕の切れ目を見せない）。そこへ糸の向きを混ぜて、引かれているように見せる
            Vector3f to = new Vector3f(V.x, V.y, Math.min(V.z, -0.6F)).normalize().mul(0.4F).add(new Vector3f(x - side * 14F, y + 18F, z + 4F).normalize()).normalize();
            out.pos[h].lerp(new Vector3f(x, y, z), a);
            out.rot[h].slerp(new Quaternionf().rotationTo(0F, -1F, 0F, to.x, to.y, to.z), a);
            out.busy[h] += (1F - out.busy[h]) * a;
        }
    }
}
