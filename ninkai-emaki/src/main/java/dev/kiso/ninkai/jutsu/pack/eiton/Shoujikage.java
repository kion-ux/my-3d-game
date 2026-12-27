package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・障子影。
 * 題: 閉ざされた障子に映る、灯の影芝居。斬り合いは影だけで見せる。
 * 流れ: 枠が建つ → 四方の障子が「スッ、タン」 → 灯がともり、敵の影 → 術者の影が抜き身で現れる → 三太刀 → 灯が消える → 障子が開くと、術者は背を向けている → 納刀の音で、敵が崩れる。
 */
public final class Shoujikage extends Jutsu {
    /** 四面が閉まり始める時刻（一面ごとに SHIME ずつ遅れる）/ 灯 / 影が現れる / 一の太刀 / 二 / 三 / 灯が消える / 開く / 納刀 / 終わり */
    public static final int TOJI = 2, SHIME = 3, HI = 17, DERU = 20, ICHI = 30, NI = 39, SAN = 52, KESHI = 60, AKI = 66, CHIN = 80, OWARI = 98;

    public Shoujikage(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(19, 12F);
        Vec3 at = ctx.groundOr((foe == null ? ctx.aimGround(9) : foe.position()).add(0, 0.4, 0), 1, 6), from = who.position();
        Vec3 d = at.subtract(from).multiply(1, 0, 1), f = d.lengthSqr() < 0.6 ? ctx.forward() : d.normalize();
        // 大きな相手には、大きな座敷を建てる
        double han = foe == null ? 2.65 : Mth.clamp(foe.getBbWidth() * 0.5 + 2.35, 2.65, 5.2), taka = foe == null ? 1 : Mth.clamp(foe.getBbHeight() * 1.25 / 2.5, 1, 2.6);
        Mobility.root(who, AKI + 6);
        CutGuard.offer(ctx, OWARI);
        ctx.fxOn("zashiki").target(at).dir(f).params((float) han, (float) taka, foe == null ? -1 : foe.getId()).range(96).send();
        List<LivingEntity> naka = new ArrayList<>();
        ctx.later(TOJI + SHIME, () -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), han * 1.6)) {
                Vec3 v = e.position().subtract(at);
                double x = Math.abs(v.x * f.x + v.z * f.z), z = Math.abs(v.x * -f.z + v.z * f.x);
                if (Math.max(x, z) > han + 0.35) continue;
                naka.add(e);
                // 敷居の上に居る者は、戸に押されて座敷の内へ
                double soto = Math.max(x, z) - (han - 0.35 - e.getBbWidth() * 0.5);
                if (soto > 0 && soto < 1.6 && !Boss.is(e)) {
                    Vec3 u = e.position().subtract(v.multiply(1, 0, 1).normalize().scale(Math.min(v.horizontalDistance(), soto * 1.15)));
                    if (ctx.level.noCollision(e, e.getBoundingBox().move(u.subtract(e.position())))) e.teleportTo(u.x, u.y, u.z);
                }
                Hit.of(ctx).damage(0).silent().knockback(0).hitstop(0).effect(NkEffects.BOUND, CHIN - TOJI - SHIME).apply(e);
            }
        });
        // 術者は影になって座敷の中にいる
        ctx.later(HI - 3, () -> Mobility.iframes(who, AKI - HI + 6));
        ctx.later(HI - 1, () -> who.setInvisible(true));
        ctx.detached(AKI + 1, 1, 1, i -> who.setInvisible(who.hasEffect(MobEffects.INVISIBILITY)));
        int[] toki = {ICHI, NI, SAN};
        for (int i = 0; i < 3; i++) {
            int k = i;
            Vec3 side = i == 1 ? new Vec3(f.z, 0, -f.x) : new Vec3(-f.z, 0, f.x);
            ctx.later(toki[i], () -> {
                for (LivingEntity e : naka) if (e.isAlive() && e.position().distanceTo(at) < han * 2 + 2) Hit.of(ctx).share(k == 2 ? 0.26F : 0.18F).slash().plain().from(at.add(side.scale(-3)).add(0, 1, 0)).knockback(0).hitstop(0).hitstun(8).apply(e);
            });
        }
        ctx.later(AKI, () -> {
            // 敵の向こう側に、背を向けて立つ
            for (double r : new double[] {han + 1.3, han + 0.5, 1.6}) {
                Vec3 p = ctx.ground(at.add(f.scale(r)).add(0, 0.4, 0), 1.4, 3);
                if (p != null && Math.abs(p.y - at.y) < 1.8 && Mobility.blink(who, p.add(0, 0.02, 0), (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG), 4, 0)) break;
            }
            // 自分の足で座敷を出たのは、守りが破られたのとは違う。出た所から改めて守り、まだカットの最中なら本人の画面が応える
            CutGuard.offer(ctx, OWARI - AKI);
        });
        ctx.later(CHIN + 2, () -> {
            for (LivingEntity e : naka) if (e.isAlive() && e.position().distanceTo(at) < han * 2 + 4) Hit.of(ctx).share(0.55F).heavy().plain().from(at.subtract(f)).dir(f.scale(-1)).knockback(0.15).effect(NkEffects.STAGGER, 40).apply(e);
        });
    }
}
