package dev.kiso.ninkai.client.sound;

import dev.kiso.ninkai.client.core.CastWatch;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;

/** 印・溜め・発動・崩れの音。本人にも、見えている他の忍にも同じように鳴る */
public final class CastSounds implements CastWatch {
    private CastSounds() {}

    public static void init() {
        CastWatch.register(new CastSounds());
    }

    @Override
    public void sign(LivingEntity who, CastState state, HandSign sign, int index) {
        // 結び進むほど少しずつ高く、強く
        NkSounds.play(who, "cast.sign", 0.75F + Math.min(0.3F, index * 0.06F), 0.94F + Math.min(0.3F, index * 0.055F));
    }

    @Override
    public void phase(LivingEntity who, CastState state, CastState.Phase before, CastState.Phase now, @Nullable Jutsu jutsu, boolean broken) {
        if (now == CastState.Phase.CHARGE && jutsu != null) {
            LoopSound.follow(who, gather(jutsu.school()), 0.9F, () -> CastState.of(who).phase == CastState.Phase.CHARGE).fade(6, 5)
                .pitch(() -> 0.82 + 0.36 * CastState.of(who).charge()).swell(() -> 0.45 + 0.55 * CastState.of(who).charge());
        }
        if (broken) NkSounds.play(who, "cast.fizzle", 0.9F, 1F);
        else if (now == CastState.Phase.RELEASE && before != CastState.Phase.RELEASE) NkSounds.play(who, "cast.release", 0.85F, 1F);
    }

    private static String gather(School s) {
        return switch (s) {
            case KATON, YOTON -> "cast.charge_fire";
            case FUTON -> "cast.charge_wind";
            case RAITON -> "cast.charge_lightning";
            case DOTON, SATON, MOKUTON -> "cast.charge_earth";
            default -> "cast.charge";
        };
    }
}
