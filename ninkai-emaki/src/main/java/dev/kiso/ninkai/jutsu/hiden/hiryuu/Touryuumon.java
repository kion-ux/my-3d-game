package dev.kiso.ninkai.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.hiden.Hiden;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 登龍門。緋龍槍を手に、落ちる水の中を {@link #HEIGHT} ブロック登りきった者は龍に認められ、緋龍流を授かる。
 * 4 ブロックごとに吹き流しが鳴り、滝に緋が差す。水から離れるか足を着くと、はじめから。
 */
public final class Touryuumon {
    public static final int HEIGHT = 16;
    private static final int STEP = 4;
    private static final Map<ServerPlayer, Climb> CLIMBS = new WeakHashMap<>();

    private static final class Climb {
        double from;
        int rung, dry;
    }

    private Touryuumon() {}

    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !HidenStyle.HIRYUU.wields(p) || p.isSpectator() || p.getAbilities().flying || p.isPassenger()) return;
        Climb c = CLIMBS.get(p);
        boolean in = falls(p.level(), p.blockPosition()) || falls(p.level(), p.blockPosition().above());
        if (!in || p.onGround()) {
            // 水しぶきの切れ目ひとつは見逃す
            if (c != null && (p.onGround() || ++c.dry > 12)) CLIMBS.remove(p);
            return;
        }
        if (c == null) {
            if (knowsAll(p)) return;
            c = new Climb();
            c.from = p.getY();
            CLIMBS.put(p, c);
        }
        c.dry = 0;
        c.from = Math.min(c.from, p.getY());
        int rung = (int) ((p.getY() - c.from) / STEP);
        if (rung <= c.rung) return;
        c.rung = rung;
        boolean top = rung * STEP >= HEIGHT;
        Fx.on(p, "hiden/hiryuu/taki").params(rung, top ? 1 : 0).range(96).send();
        NkSounds.play(p, "hiden.hiryuusou.spin", 1.2F, 0.85F + 0.12F * rung);
        if (!top) return;
        CLIMBS.remove(p);
        NkSounds.play(p.level(), p.position().add(0, 6, 0), "hiden.hiryuu_tenshou.kumo", 2F, 1.15F);
        Hiden.teach(p, HidenStyle.HIRYUU, null);
    }

    private static boolean knowsAll(ServerPlayer p) {
        NinjaData d = NinjaData.of(p);
        for (Jutsu j : Hiden.of(HidenStyle.HIRYUU)) if (!d.knows(j.id())) return false;
        return true;
    }

    /** 落ちている水か（湧き口と、平らに流れる水は滝ではない） */
    private static boolean falls(Level level, BlockPos at) {
        FluidState f = level.getFluidState(at);
        return f.is(FluidTags.WATER) && f.hasProperty(FlowingFluid.FALLING) && f.getValue(FlowingFluid.FALLING);
    }
}
