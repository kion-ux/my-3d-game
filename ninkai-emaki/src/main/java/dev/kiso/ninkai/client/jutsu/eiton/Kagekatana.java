package dev.kiso.ninkai.client.jutsu.eiton;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 障子影の術者が持つ、影の刀。黒い身に、刃先だけが灯の色を映す。局所は px、-Z が切っ先、-Y が刃 */
final class Kagekatana {
    static final float KISSAKI = 23, TSUKA = 4.5F;
    private final Matrix4f hone = new Matrix4f();
    private final FxPose me = new FxPose();
    private final FxStyle mi = FxStyle.tile("noise").uvA(1, 4).calm(0.75F).ramp(Kage.HA).glow(0.05F).bloom(0.15F).lit(0).soft(0).solid(true).edgeSoft(0.03F);

    /** 手に持った姿。一人称なら自分の腕に付ける。gone=欠けて消える具合 */
    void te(FxDraw d, LivingEntity e, float gone) {
        if (gone >= 1) return;
        FxDraw o = d;
        if (FxAnchor.firstPerson(e)) {
            if (!FirstPerson.arm(0, hone)) return;
            o = d.anchor(me.set(true, 0, 0, 0));
            o.matrix().mul(hone).translate(0, -5F, 0);
        } else {
            if (!BoneSources.matrix(e, "item_r", d.partial(), hone)) return;
            d.at(e.getPosition(d.partial())).matrix().mul(hone);
        }
        FxStyle s = mi.erode(gone);
        // 身: 菱形の断面。棟は暗く、刃先は明るい
        o.cloth(s, 4, 12, (u, v, n) -> {
            double a = u * Math.PI * 2, w = v < 0.86 ? 1 : Math.sqrt(Math.max(0, 1 - (v - 0.86) / 0.14)), y = -Math.cos(a) * 0.82 * w;
            n.set((float) (Math.sin(a) * 0.26 * w), (float) (y + 1.5 * v * v + (v > 0.86 ? 0.4 * (1 - w) : 0)), (float) (-1.2 - (KISSAKI - 1.2) * v));
            n.heat = y < -0.2 ? 1.75F : 0.45F;
        });
        // 鍔と柄
        o.cloth(s, 8, 1, (u, v, n) -> {
            double a = u * Math.PI * 2, r = v * 1.7;
            n.set((float) (Math.sin(a) * r * 0.8), (float) (Math.cos(a) * r), -1.1F);
            n.heat = v > 0.5 ? 1.3F : 0.5F;
        });
        o.cloth(s, 6, 4, (u, v, n) -> {
            double a = u * Math.PI * 2;
            n.set((float) (Math.sin(a) * 0.42), (float) (Math.cos(a) * 0.62), (float) (-1.1 + (TSUKA + 1.1) * v));
            n.heat = ((int) (v * 4) & 1) == 0 ? 0.7F : 0.35F;
        });
    }

    /** 影絵用: 柄頭・鍔・切っ先の場所（足元から、世界の軸、ブロック）。骨が無ければ null */
    Vector3f[] ten(LivingEntity e, float partial) {
        if (!BoneSources.matrix(e, "item_r", partial, hone)) return null;
        return new Vector3f[] {hone.transformPosition(new Vector3f(0, 0, TSUKA)), hone.transformPosition(new Vector3f(0, 0, -1.2F)), hone.transformPosition(new Vector3f(0, 1.5F, -KISSAKI))};
    }

    static float kieru(float age, float at, float n) {
        return CoreCurve.smooth((age - at) / n);
    }

    static Vec3 muki(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }
}
