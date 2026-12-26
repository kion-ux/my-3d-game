package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影手裏剣 乱舞。
 * 題: 空を飛ぶのは一枚だけ。増えるのは、地面に落ちた影のほう。
 * 流れ: 横投げの一枚が弧を描く → 地の影が一、三、九と枝分かれして走る → 的の足もとで黒い手裏剣が次々に立ち上がり、下から斬り抜ける → 本物は大きく回って手に戻る。
 * 見せ場: 敵を囲んで、紙の薄さの黒い手裏剣が九枚、地面から生えて回る一枚。
 */
public final class Kageshuriken extends Jutsu {
    /** 影の枚数。受け止めるたびに三枚ずつ増える */
    public static final int MAISUU = 9, MASU = 3, SAIDAI = 18;
    private static final int TSUGI = 260;

    private record Uketa(int zou, long until) {}

    private static final Map<LivingEntity, Uketa> UKETA = WorldLeftovers.track(new WeakHashMap<>());

    public Kageshuriken(Properties p) {
        super(p);
    }

    /** i 枚目の影が立ち上がる時刻（着いてから） */
    public static float tatsu(int i, int n) {
        return i * 11F / n;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(28, 16);
        Vec3 to = foe == null ? ctx.aimGround(18) : ctx.groundOr(foe.position(), 1, 8);
        long now = ctx.level.getGameTime();
        Uketa u = UKETA.remove(who);
        int n = Math.min(SAIDAI, MAISUU + (u == null || u.until < now ? 0 : u.zou));
        int tobu = Mth.clamp((int) Math.ceil(to.distanceTo(who.position()) / 1.7), 5, 14), kaeru = tobu * 2 + 6;
        var fx = ctx.fxOn("nageru").pos(ctx.groundOr(who.position(), 0.6, 4));
        if (foe != null) fx.target(foe);
        fx.target(to).dir(ctx.forward()).params(tobu, n, kaeru).range(80).send();
        ctx.sound("eiton.kageshuriken.nageru", 1.1F, 1F);
        ctx.later(tobu / 3, () -> ctx.soundAt(ctx.caster.position().lerp(to, 0.4), "eiton.kageshuriken.fueru", 1.2F, 1F));
        // 本物の一枚は胸の高さを斬って抜ける
        ctx.later(tobu, () -> {
            for (LivingEntity t : ctx.enemies(ima(ctx, foe, to).add(0, 1, 0), 1.6)) Hit.of(ctx).share(0.18F).from(who.position()).slash().knockback(0.05).apply(t);
        });
        for (int i = 0; i < n; i++) {
            int k = i;
            ctx.later(tobu + 2 + Math.round(tatsu(i, n)), () -> {
                Vec3 p = ima(ctx, foe, to);
                boolean owari = k == n - 1;
                for (LivingEntity t : ctx.enemies(p.add(0, 0.7, 0), 2.0)) Hit.of(ctx).share(owari ? 0.26F : 0.075F).from(p).slash().hitstop(owari ? 3 : 0).knockback(owari ? 0.35 : 0).launch(owari ? 0.55 : 0.03).apply(t);
                if (k % 2 == 0 || owari) ctx.soundAt(p, "eiton.kageshuriken.kiru", owari ? 1.4F : 0.8F, 1F);
            });
        }
        ctx.later(kaeru, () -> {
            if (CombatState.incapacitated(who)) return;
            UKETA.put(who, new Uketa(Math.min(SAIDAI - MAISUU, n - MAISUU + MASU), ctx.level.getGameTime() + TSUGI));
            ctx.fxOn("ukeru").params(n).send();
            ctx.sound("eiton.kageshuriken.ukeru", 1F, 1F);
        });
    }

    /** 影は敵の足から離れない。ただし四歩より先へは追わない */
    private static Vec3 ima(JutsuContext ctx, LivingEntity foe, Vec3 to) {
        if (foe == null || !foe.isAlive() || foe.level() != ctx.level || Targets.center(foe).distanceTo(to) > 5) return to;
        return ctx.groundOr(foe.position(), 0.8, 4);
    }
}
