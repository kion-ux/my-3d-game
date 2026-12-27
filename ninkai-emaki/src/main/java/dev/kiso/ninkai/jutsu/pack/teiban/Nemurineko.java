package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・眠り猫。木彫りの猫があくびをする。見ていた敵へ、近い順にうつっていき、その場で眠る。
 *
 * <p>猫の方を向いていなければうつらない。眠った敵は打たれると起きる（{@link NkEffects#SLUMBER} の決まり）。
 * 猫は二度あくびをする。二度目は、まだ眠っていない敵へ。
 */
public final class Nemurineko extends Jutsu {
    public static final int AKUBI = 16, UTURU = 24, NIDOME = 64, USUME = 104, KIERU = 122;
    /** 眠りの長さ、届く距離、うつる間 */
    private static final int NEMURI = 80, AIDA = 4, OOSA = 6;
    private static final double TODOKU = 11;

    private static final class Neko {
        final Set<LivingEntity> neta = new HashSet<>();
    }

    public Nemurineko(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, foe = ctx.target(16);
        Vec3 f = foe != null ? foe.position().subtract(me.position()).multiply(1, 0, 1) : ctx.forward();
        double far = f.length();
        f = far < 0.01 ? ctx.forward() : f.normalize();
        // 正面をふさがず、背中越しの視点でも見えるように、少し左へ置く
        Vec3 at = ctx.groundOr(me.position().add(f.scale(foe == null ? 2.4 : Math.min(2.4, Math.max(1.0, far * 0.5)))).add(f.z * 0.75, 0, -f.x * 0.75), 1.5, 4);
        Neko n = ctx.data(Neko.class, Neko::new);
        ctx.fx("neko", at).entity(me).dir(f).range(64).send();
        ctx.soundAt(at, "doujutsu.nemurineko.deru", 1, 1);
        ctx.later(AKUBI, () -> ctx.soundAt(at.add(0, 0.6, 0), "doujutsu.nemurineko.akubi", 1.2F, 1));
        ctx.later(UTURU, () -> akubi(ctx, n, at));
        ctx.later(NIDOME, () -> akubi(ctx, n, at));
        ctx.later(USUME - 3, () -> ctx.soundAt(at.add(0, 1.5, 0), "doujutsu.nemurineko.suzume", 0.9F, 1));
        ctx.later(KIERU, () -> ctx.soundAt(at, "doujutsu.nemurineko.kieru", 0.9F, 1));
    }

    private static void akubi(JutsuContext ctx, Neko n, Vec3 at) {
        Vec3 me = at.add(0, 0.6, 0);
        List<LivingEntity> l = new ArrayList<>(ctx.enemies(me, TODOKU));
        l.removeIf(e -> n.neta.contains(e) || !miteiru(e, me) || !Targets.clear(ctx.level, me.add(0, 0.3, 0), e.getEyePosition(), e));
        l.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        LivingEntity mae = null;
        for (int i = 0; i < Math.min(OOSA, l.size()); i++) {
            LivingEntity e = l.get(i);
            n.neta.add(e);
            Vec3 kara = mae == null ? me.add(0, 0.25, 0) : mae.getEyePosition();
            mae = e;
            ctx.later(1 + i * AIDA, () -> {
                if (!e.isAlive()) return;
                ctx.fx("uturu", kara).entity(ctx.caster).target(e).params(UTURI, NEMURI).range(64).send();
                ctx.soundAt(e.getEyePosition(), "doujutsu.nemurineko.uturu", 0.9F, 1);
                ctx.later(UTURI, () -> {
                    if (e.isAlive()) NkEffects.apply(e, NkEffects.SLUMBER, NEMURI, ctx.caster);
                });
            });
        }
    }

    /** あくびが飛んでから瞼が落ちるまで */
    private static final int UTURI = 10;

    /** 猫の方を見ているか。人は視線で、人でない物は体の向きでゆるく見る */
    private static boolean miteiru(LivingEntity e, Vec3 at) {
        Vec3 d = at.subtract(e.getEyePosition());
        if (d.lengthSqr() < 1) return true;
        return e.getViewVector(1).dot(d.normalize()) > (e instanceof Player ? 0.45 : -0.10);
    }
}
