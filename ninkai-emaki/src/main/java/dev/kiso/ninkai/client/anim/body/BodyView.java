package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.model.NkClock;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** 一人称へも体の重さを伝える: 着地で目線と拳が沈み、急停止で腕が前へ流れ、殴られれば頭ごと持っていかれる */
public final class BodyView {
    private static final Quaternionf Q = new Quaternionf();

    private BodyView() {}

    public static void apply(LocalPlayer p, FpFrame f) {
        float k = BodyConfig.strength();
        BodyState s = BodyState.peek(p);
        if (k <= 0F || s == null || !s.footKnown) return;
        float rest = s.advance(NkClock.now());
        k *= Mth.clamp(s.all.at(rest), 0F, 1F);
        float dip = s.pelvis.at(rest) * k, brake = Mth.clamp(s.brake.at(rest), 0F, 1.2F) * k, lp = s.leanP.at(rest) * k, lr = s.leanR.at(rest) * k;
        float cp = s.chestP.at(rest) * k, cr = s.chestR.at(rest) * k, cy = s.chestY.at(rest) * k, air = Mth.clamp(s.air.at(rest), 0F, 1F) * k, rise = Mth.clamp(s.rise.at(rest), -1F, 1F);
        float tired = Mth.clamp(s.tired.at(rest), 0F, 1F) * k, breath = tired * (float) Math.sin(NkClock.now() * 0.3), out = Mth.clamp(s.armOut.at(rest), -12F, 40F) * k;
        // 目線。照準がずれて見えないよう小さく
        float eye = Math.min(1F, MoveClientConfig.KICK.get().floatValue());
        f.camRot.x += Mth.clamp(dip * 0.85F + brake * -1.6F + cp * 0.10F + breath * 0.5F, -5F, 3F) * eye;
        f.camRot.z += Mth.clamp(-lr * 0.16F - cr * 0.13F, -4F, 4F) * eye;
        for (int h = 0; h < 2; h++) {
            float side = h == 0 ? 1F : -1F, w = 1F - 0.7F * Mth.clamp(f.busy[h], 0F, 1F);
            f.pos[h].add((-lr * 0.13F - cr * 0.10F + cy * 0.10F + side * Math.max(0F, out) * 0.06F) * w,
                (dip * 0.55F + brake * (h == 0 ? 0.8F : 2.0F) + air * -rise * 1.6F + breath * 0.5F - tired * 0.6F + cp * 0.05F) * w,
                (brake * (h == 0 ? -0.6F : -2.6F) + lp * 0.10F + cp * 0.07F) * w);
            f.rot[h].premul(Q.rotationZYX(side * -Math.max(0F, out) * 0.006F * w, 0F, (brake * 0.22F + dip * 0.02F) * w));
        }
    }
}
