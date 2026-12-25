package dev.kiso.ninkai.client.item.gaitou;

import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 滑空している人の、曲がり具合と上げ下げ。動いた跡から求めるので、本人にも他人にも同じように出る */
public final class Glide {
    private static final class Track {
        Vec3 pos;
        float yaw, bank, bankO, rise, riseO;
        int tick = -1;
        boolean fly;
        float slap, busy;
    }

    private static final Map<LivingEntity, Track> TRACKS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private Glide() {}

    static void clear() {
        TRACKS.clear();
    }

    static void tick(LivingEntity e) {
        Track t = TRACKS.computeIfAbsent(e, k -> new Track());
        Vec3 at = e.position();
        Vec3 d = t.pos == null ? Vec3.ZERO : at.subtract(t.pos);
        t.pos = at;
        boolean fly = NinjaStatus.of(e).move == MoveState.GLIDE && !e.isRemoved();
        if (fly != t.fly) {
            t.fly = fly;
            NkSounds.play(e.level(), at, fly ? "item.gaitou_open" : "item.gaitou_fold", fly ? 0.95F : 0.7F, 1F, 0.05F);
            if (fly) WingFx.open(e);
        }
        flap(e, t);
        double h = d.horizontalDistance();
        t.bankO = t.bank;
        t.riseO = t.rise;
        float bank = 0F, rise = 0F;
        if (h > 0.08) {
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            if (t.tick == e.tickCount - 1) bank = Mth.clamp(Mth.wrapDegrees(yaw - t.yaw) / 4.2F, -1F, 1F);
            t.yaw = yaw;
            rise = Mth.clamp((float) (d.y / h) * 1.3F + 0.12F, -1F, 1F);
        } else rise = 0.6F;
        t.tick = e.tickCount;
        t.bank += (bank - t.bank) * 0.30F;
        t.rise += (rise - t.rise) * 0.25F;
    }

    static boolean flying(LivingEntity e) {
        Track t = TRACKS.get(e);
        return t != null && t.fly;
    }

    /** 布が大きく翻った時（急な向き変え・跳ぶ・着地・打たれる）に、ひとつはためく */
    private static void flap(LivingEntity e, Track t) {
        t.slap = Math.max(0F, t.slap - 1F);
        var s = dev.kiso.ninkai.client.cloth.Cloths.state(e, GaitouCloth.OUTFIT);
        float busy = s == null ? 0F : s.busy();
        boolean snap = busy > 6.5F && busy > t.busy * 1.18F && t.slap <= 0F && !t.fly;
        t.busy += (busy - t.busy) * 0.35F;
        if (!snap) return;
        t.slap = 9F;
        NkSounds.play(e.level(), e.position().add(0, 1, 0), "item.gaitou_flap", Mth.clamp(busy / 26F, 0.22F, 0.6F), 1F, 0.08F);
    }

    /** 曲がり -1..1（+=本人の右へ） */
    public static float bank(LivingEntity e, float partial) {
        Track t = TRACKS.get(e);
        return t == null ? 0F : Mth.lerp(partial, t.bankO, t.bank);
    }

    /** 上げ下げ -1..1（+=機首上げ） */
    public static float rise(LivingEntity e, float partial) {
        Track t = TRACKS.get(e);
        return t == null ? 0F : Mth.lerp(partial, t.riseO, t.rise);
    }
}
