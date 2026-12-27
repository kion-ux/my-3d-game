package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 口寄せ・精霊馬。迎え火で先祖の武者七騎を呼び、横一列で駆け抜ける。敵が残っていれば折り返してもう一度。
 *
 * <p>拍: 置く 4、火 8、馬 13、棹立ち 19、駆け出す 31、駆け抜ける 53、折り返し 64〜86。終わりに一礼して、茄子の牛で帰る（絵だけ）。
 */
public final class Shouryouuma extends Jutsu {
    public static final int KI = 7;
    /** 隣との間、列の始まり（術者から前へ）、駆ける長さ */
    public static final double AIDA = 2.1, MAE = 3.2, NAGASA = 26;
    public static final int OKU = 4, HI = 8, DERU = 13, TATU = 19, KAKERU = 31, HASIRI = 22, ORI = KAKERU + HASIRI + 11;

    private static final class Jin {
        Vec3 moto, f;
        final Set<LivingEntity> iti = new HashSet<>(), ni = new HashSet<>();
        boolean kage;
    }

    public Shouryouuma(Properties p) {
        super(p);
    }

    /** 駆け出してから x tick で進んだ長さ。止まるまで少し滑る */
    public static double susumi(float x) {
        double k = Mth.clamp(x / HASIRI, 0, 1), s = Mth.clamp((x - HASIRI) / 7, 0, 1);
        return NAGASA * k * k * (1.6 - 0.6 * k) + 2.4 * (1 - (1 - s) * (1 - s));
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, foe = ctx.target(26);
        CutGuard.offer(ctx, KAKERU + HASIRI + 6);
        Jin j = ctx.data(Jin.class, Jin::new);
        Vec3 d = foe == null ? ctx.forward() : foe.position().subtract(me.position()).multiply(1, 0, 1);
        j.f = d.lengthSqr() < 0.01 ? ctx.forward() : d.normalize();
        j.moto = ctx.groundOr(me.position().add(j.f.scale(MAE)), 2, 5);
        ctx.fxOn("oku").pos(me.position()).dir(j.f).target(j.moto).params(foe == null ? 14 : (float) d.length() - (float) MAE).range(112).send();
        ctx.later(OKU, () -> ctx.sound("kuchiyose.shouryouuma.oku", 1, 1));
        ctx.later(HI, () -> ctx.sound("kuchiyose.shouryouuma.hi", 1, 1));
        ctx.later(DERU, () -> ctx.soundAt(j.moto.add(0, 1, 0), "kuchiyose.shouryouuma.sodatu", 1.3F, 1));
        ctx.later(TATU + 1, () -> ctx.soundAt(j.moto.add(0, 2, 0), "kuchiyose.shouryouuma.inanaki", 1.8F, 1));
        ctx.later(KAKERU, () -> ctx.soundAt(j.moto.add(j.f.scale(4)), "kuchiyose.shouryouuma.kakeru", 2.2F, 1));
        ctx.every(KAKERU + HASIRI, t -> {
            if (t >= KAKERU) kakeru(ctx, j, susumi(t - KAKERU), susumi(t + 1 - KAKERU), 1, j.iti);
        });
        ctx.later(KAKERU + HASIRI + 3, () -> {
            boolean nokori = j.iti.stream().anyMatch(e -> e.isAlive() && !e.isRemoved() && e.level() == ctx.level);
            ctx.fxOn(nokori ? "ori" : "kaeri").pos(me.position()).params(0).range(112).send();
            if (!nokori) {
                kaeri(ctx, j.moto.add(j.f.scale(NAGASA)));
                return;
            }
            double hasi = susumi(HASIRI + 7);
            int mada = ORI - (KAKERU + HASIRI + 3);
            ctx.later(mada, () -> ctx.soundAt(j.moto.add(j.f.scale(hasi - 4)), "kuchiyose.shouryouuma.kakeru", 2.2F, 1.06F));
            ctx.every(mada + HASIRI, t -> {
                if (t >= mada) kakeru(ctx, j, hasi - susumi(t - mada), hasi - susumi(t + 1 - mada), -1, j.ni);
            });
            ctx.later(mada + HASIRI + 6, () -> {
                ctx.fxOn("kaeri").pos(me.position()).params(1).range(112).send();
                kaeri(ctx, j.moto);
            });
        });
    }

    private static void kaeri(JutsuContext ctx, Vec3 at) {
        ctx.later(12, () -> {
            LivingEntity me = ctx.caster; // 手があいていれば、礼を返す
            if (me.isAlive() && me.onGround() && me.hurtTime == 0 && me.position().distanceToSqr(at) < 48 * 48) NkAnim.play(me, "jutsu_shouryouuma_rei");
        });
        ctx.later(44, () -> ctx.soundAt(at.add(0, 1, 0), "kuchiyose.shouryouuma.kaeru", 1.4F, 1));
    }

    /** 列の前線が s0 から s1 へ進む間に触れた敵を、槍で貫く。一度の駆けで一人一回 */
    private static void kakeru(JutsuContext ctx, Jin j, double s0, double s1, int muki, Set<LivingEntity> hit) {
        Vec3 yoko = new Vec3(-j.f.z, 0, j.f.x), v = j.f.scale(muki);
        double a = Math.min(s0, s1) - (muki > 0 ? s0 <= 0 ? MAE - 0.6 : 0.8 : 2.6), // 駆け出しは、術者のすぐ前に居る敵もさらう
             b = Math.max(s0, s1) + (muki > 0 ? 2.6 : 0.8), haba = AIDA * (KI - 1) / 2 + 0.9;
        for (LivingEntity e : ctx.enemies(j.moto.add(j.f.scale(s1)).add(0, 1, 0), 14)) {
            if (hit.contains(e)) continue;
            Vec3 d = e.position().subtract(j.moto);
            double mae = d.dot(j.f), w = e.getBbWidth() / 2;
            if (mae < a - w || mae > b + w || Math.abs(d.dot(yoko)) > haba + w) continue;
            double g = Targets.groundY(ctx.level, e.getX(), e.getY() + 0.5, e.getZ(), 1, 5);
            if (Double.isNaN(g) || e.getY() - g > 3.6) continue;
            hit.add(e);
            boolean ni = muki < 0;
            Hit.of(ctx).share(ni ? 0.62F : 0.66F).from(e.position().subtract(v)).knockback(0).push(v.scale(ni ? 0.62 : 0.50).add(0, 0.36, 0)).stagger(ni ? 26 : 18).hitstop(1).heavy().apply(e);
            Vec3 at = e.position().add(0, e.getBbHeight() * 0.6, 0);
            ctx.fxOn("tuku").pos(ctx.caster.position()).dir(v).target(at).params(j.kage ? 0 : 1).range(96).send();
            ctx.soundAt(at, "kuchiyose.shouryouuma.tuku", 1.3F, 1);
            j.kage = true;
            Terrain.by(ctx).clearPlants(e.position(), 1.5);
        }
    }
}
