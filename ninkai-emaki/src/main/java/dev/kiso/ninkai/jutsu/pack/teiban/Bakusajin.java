package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 封印・縛鎖陣。地面に筆で封印式が書かれ、八つの墨の穴から鎖が躍り出て敵に絡み、二度の引きで真ん中へ束ねて縛る。
 * 縛っている間に追撃すると、鎖が一斉に天へ張って吊り上げ、地へ叩き落とす。
 */
public final class Bakusajin extends Jutsu {
    /** 書き終わる / 鎖が出る / 絡む / 一度目の引き / 二度目の引き / ほどける */
    public static final int KAKU = 9, DERU = 10, KARAMU = 19, HIKU = 23, HIKU2 = 31, TOKERU = 124;
    /** 締め上げ: 吊る / 叩き落とす */
    public static final int TURU = 5, OTOSU = 14;
    /** 式の広さ / 鎖の穴の輪 / 吊る高さ */
    public static final float HAN = 6.2F, ANA = 5.7F, TAKA = 3.1F;
    private static final int NIN = 8;

    private static final class Jin {
        Vec3 at;
        long moto;
        int simeta = -1;
        boolean owari;
        final List<LivingEntity> l = new ArrayList<>();
        final List<Vec3> kara = new ArrayList<>();
    }

    public Bakusajin(Properties p) {
        super(p);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** t tick 目に、どこまで真ん中へ引かれているか 0..1。見た目と共有 */
    public static float hiki(float t) {
        return 0.56F * smooth((t - HIKU) / 3.2F) + 0.44F * smooth((t - HIKU2) / 3.2F);
    }

    /** 束ねられた時の、i 人目の立つ場所 */
    public static Vec3 naka(int i, int n) {
        float r = n < 2 ? 0 : 0.62F + 0.13F * n, a = i * Mth.TWO_PI / Math.max(1, n) + 0.4F;
        return new Vec3(Mth.cos(a) * r, 0, Mth.sin(a) * r);
    }

    /** 締め上げてから t tick 目の高さ */
    public static float turi(float t) {
        if (t <= 0 || t >= OTOSU) return 0;
        float x = 1 - Mth.clamp(t / TURU, 0, 1), y = Mth.clamp((t - OTOSU + 3) / 3, 0, 1);
        return TAKA * (1 - x * x * x) * (1 - y * y);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Jin j = ctx.data(Jin.class, Jin::new);
        LivingEntity prey = ctx.target(24, 18);
        j.at = prey != null ? ctx.groundOr(prey.position().add(0, 0.5, 0), 0.5, 8) : ctx.aimGround(16);
        j.moto = ctx.level.getGameTime();
        ctx.fx("jin", j.at).entity(ctx.caster).dir(j.at.subtract(ctx.caster.position()).multiply(1, 0, 1).normalize()).range(96).send();
        ctx.soundAt(j.at, "fuuin.bakusajin.kaku", 1.4F, 1);
        ctx.later(DERU, () -> ctx.soundAt(j.at, "fuuin.bakusajin.deru", 1.8F, 1));
        ctx.detached(1, 1, TOKERU, i -> maitoki(ctx, j, i + 1));
        ctx.openFollowUp(HIKU2 + 5, TOKERU - HIKU2 - 14);
    }

    private static void maitoki(JutsuContext ctx, Jin j, int t) {
        if (j.owari) return;
        if (t < KARAMU && t >= KAKU) for (LivingEntity e : ctx.enemies(j.at.add(0, 1, 0), HAN)) e.setDeltaMovement(e.getDeltaMovement().multiply(0.6, 1, 0.6));
        if (t == KARAMU) karamu(ctx, j);
        if (t < KARAMU) return;
        j.l.replaceAll(e -> e == null || e.isRemoved() || !e.isAlive() || e.level() != ctx.level ? null : e);
        boolean hiku = t == HIKU || t == HIKU2, owari = t >= TOKERU - 1 && j.simeta < 0;
        if (hiku) ctx.soundAt(j.at, "fuuin.bakusajin.hiku", 1.6F, t == HIKU ? 1 : 0.92F);
        if (j.simeta < 0 && t > HIKU2 && (t - HIKU2) % 22 == 0) ctx.soundAt(j.at, "fuuin.bakusajin.kisimu", 0.8F, 0.94F + 0.12F * ctx.random.nextFloat());
        int n = j.l.size(), s = j.simeta < 0 ? -1 : t - j.simeta;
        if (s == TURU - 3) ctx.soundAt(j.at, "fuuin.bakusajin.turu", 1.8F, 1);
        if (s == OTOSU) ctx.soundAt(j.at, "fuuin.bakusajin.otosu", 2.2F, 1);
        for (int i = 0; i < n; i++) {
            LivingEntity e = j.l.get(i);
            if (e == null) continue;
            boolean oo = Makuragaeshi.oomono(e);
            if (e instanceof Mob m) m.getNavigation().stop();
            if (oo) e.setDeltaMovement(e.getDeltaMovement().multiply(0.15, 1, 0.15));
            else {
                e.fallDistance = 0;
                CombatState.hitstun(e, 3);
                Melee.bar(e, 3);
                Vec3 g = j.kara.get(i).lerp(j.at.add(naka(i, n)), hiki(t + 1)).add(0, turi(s + 1), 0).subtract(e.position());
                e.setDeltaMovement(g.x * 0.7, s >= 0 && s <= OTOSU ? Mth.clamp(g.y, -2.2, 1.4) : Math.min(0, e.getDeltaMovement().y), g.z * 0.7);
            }
            e.hurtMarked = true;
            if (hiku) Hit.of(ctx).share(0.13F).from(j.at).knockback(0).noCombo().unblockable().apply(e);
            else if (s == TURU) Hit.of(ctx).share(0.18F).knockback(0).noCombo().unblockable().apply(e);
            else if (s == OTOSU) {
                Mobility.noFall(e, 20);
                Hit.of(ctx).share(0.72F).dir(new Vec3(0, -1, 0)).knockback(0).launch(oo ? 0 : 0.32).heavy().unblockable().effect(NkEffects.STAGGER, 26).apply(e);
            } else if (owari) Hit.of(ctx).share(0.22F).from(j.at).knockback(0.4).apply(e);
            else if (s < 0 && t > HIKU2 && (t - HIKU2) % 22 == 0) Hit.of(ctx).share(0.05F).knockback(0).silent().noCombo().unblockable().apply(e);
        }
        if (s == OTOSU) for (LivingEntity e : ctx.enemies(j.at.add(0, 1, 0), 4)) if (!j.l.contains(e)) Hit.of(ctx).share(0.34F).from(j.at).knockback(0.7).launch(0.2).apply(e);
        if (s == OTOSU || owari) {
            j.owari = true;
            ctx.closeFollowUp();
            ctx.fx("toku", j.at).entity(ctx.caster).range(96).send();
            ctx.soundAt(j.at, "fuuin.bakusajin.toku", 1.3F, 1);
        }
    }

    private static void karamu(JutsuContext ctx, Jin j) {
        List<LivingEntity> l = ctx.enemies(j.at.add(0, 1, 0), HAN);
        l = new ArrayList<>(l);
        l.sort(Comparator.comparingDouble(e -> e.distanceToSqr(j.at)));
        for (LivingEntity e : l) {
            if (j.l.size() >= NIN || e.isPassenger() || e.isVehicle()) continue;
            if (!Hit.of(ctx).share(0.16F).from(j.at).knockback(0).noCombo().effect(NkEffects.SEALED, TOKERU - KARAMU).apply(e).landed()) continue;
            j.l.add(e);
            j.kara.add(e.position());
        }
        float[] p = new float[1 + j.l.size()];
        p[0] = j.l.size();
        for (int i = 0; i < j.l.size(); i++) p[1 + i] = j.l.get(i).getId() * (Makuragaeshi.oomono(j.l.get(i)) ? -1 : 1);
        ctx.fx("karamu", j.at).entity(ctx.caster).params(p).range(96).send();
        ctx.soundAt(j.at, "fuuin.bakusajin.karamu", 1.7F, 1);
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.fuuin.bakusajin.follow", HIKU2 + 5, TOKERU - HIKU2 - 14, Bakusajin::simeru);
    }

    private static void simeru(JutsuContext ctx) {
        Jin j = ctx.data(Jin.class);
        if (j == null || j.owari || j.simeta >= 0 || !ctx.caster.isAlive()) return;
        int t = (int) (ctx.level.getGameTime() - j.moto);
        if (t < HIKU2 + 3 || t > TOKERU - OTOSU - 2) return;
        j.simeta = t;
        ctx.closeFollowUp();
        ctx.anim("jutsu_bakusa_simeru");
        ctx.fx("simeru", j.at).entity(ctx.caster).range(96).send();
    }
}
