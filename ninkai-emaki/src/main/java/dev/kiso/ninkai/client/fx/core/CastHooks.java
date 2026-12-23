package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.core.CastWatch;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 印・溜め・発動の共通演出を、詠唱の変わり目につなぐ。見えている全員（NPC も）に出る */
public final class CastHooks implements CastWatch {
    private static final int ORB_TICKS = 600;

    public static void init() {
        CastWatch.register(new CastHooks());
    }

    @Override
    public void sign(LivingEntity who, CastState state, HandSign sign, int index) {
        play("core/sign_flash", who, state.jutsu, sign.ordinal());
    }

    @Override
    public void phase(LivingEntity who, CastState state, CastState.Phase before, CastState.Phase now, @Nullable Jutsu jutsu, boolean broken) {
        if (jutsu == null || jutsu.signs().isEmpty()) return;
        if (before == CastState.Phase.CHARGE) play("core/charge_orb", who, jutsu, 0);
        if (now == CastState.Phase.CHARGE) {
            // 専用の溜めを持つ術は自前の演出だけにする
            if (!ChargeFx.has(jutsu)) play("core/charge_orb", who, jutsu, ORB_TICKS);
        }
        else if (now == CastState.Phase.RELEASE || now == CastState.Phase.CHANNEL) play("core/cast_release", who, jutsu, Math.min(4, jutsu.rank().ordinal()));
    }

    private static void play(String id, LivingEntity who, @Nullable Jutsu j, float param) {
        Vec3 at = who.position().add(0, who.getBbHeight() * 0.7, 0);
        FxRegistry.handle(new FxPayload(NkId.of(id), at, who.getLookAngle(), Vec3.ZERO, Math.max(0.5F, who.getBbHeight() / 1.8F), j == null ? -1 : j.school().main, who.getId(), -1,
            who.getRandom().nextInt(), new float[] {param}));
    }
}
