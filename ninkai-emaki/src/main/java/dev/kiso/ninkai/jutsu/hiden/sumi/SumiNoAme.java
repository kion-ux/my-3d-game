package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** 墨の雨。穂の墨を天へ撒き、辺りを水墨画に変える。濡れた敵は墨染みになり、大筆の一打で弾ける。雨の下の大筆は墨が涸れない */
public final class SumiNoAme extends Jutsu {
    /** 撒き上げる・降りだす（player/fude_ame と同じ） */
    public static final int SCOOP = 7, FALL = 15;
    public static final int LIFE = 200;
    public static final float RADIUS = 12F;
    private static final int INK = 20, STEP = 20;

    public SumiNoAme(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float ink = 0.6F + 0.4F * OofudeItem.spend(ctx.caster, INK);
        ctx.fxOn("scoop").dir(ctx.forward()).range(80).send();
        ctx.later(SCOOP - 1, () -> ctx.sound("hiden.ame.scoop", 1.3F, 1F));
        ctx.later(FALL, () -> {
            Vec3 at = ctx.groundOr(ctx.caster.position(), 1, 4);
            JutsuZone.make(ctx, "hiden/sumi_no_ame/ame").cylinder(RADIUS, 9).grow(0.3F, 12).life(LIFE).fade(24).every(STEP).onHit((z, t) -> wet(ctx, z, t, ink)).onTick(z -> refill(ctx, z)).place(at);
        });
    }

    private static void wet(JutsuContext ctx, JutsuZone z, LivingEntity t, float ink) {
        if (!t.level().canSeeSky(t.blockPosition()) && t.level().getHeight(Heightmap.Types.MOTION_BLOCKING, t.getBlockX(), t.getBlockZ()) > z.getY() + 9) return; // 屋根の下は濡れない
        z.hit().share(0.075F * ink).knockback(0).silent().apply(t);
        SumiShimi.soak(ctx.caster, t, 90);
        if (z.age() % 40 < STEP) ctx.soundAt(t.position(), "hiden.ame.soak", 0.8F, 0.94F + 0.12F * ctx.random.nextFloat());
    }

    private static void refill(JutsuContext ctx, JutsuZone z) {
        if (z.age() % 5 != 0 || !z.contains(ctx.caster.position().add(0, 0.5, 0))) return;
        ItemStack s = ctx.caster.getMainHandItem();
        if (HidenStyle.SUMIZOME.is(s) && OofudeItem.ink(s) < OofudeItem.MAX) OofudeItem.ink(s, OofudeItem.ink(s) + 1);
    }
}
