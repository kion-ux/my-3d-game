package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影喰い。
 * 題: 術者の影が地を走って敵の足元で口になり、逆さの顔の顎がひと口で呑む。
 * 流れ: 溜めの間、足元の影に歯が覗く → 影が走る → 円い影の縁に歯が立つ → 下から二刻みで噛む → もぐもぐ・ごくり → 瘤が影の帯を伝って戻る → 術者の前へ吐き出す。
 * 見せ場: 口の中から見上げた、閉じる歯の列。
 */
public final class Kagegui extends Jutsu {
    /** 円が開き始める / 顎が閉じる / 呑み下す / 瘤が戻り始める / 術者の前に頭が出る / 吐く / 終わり */
    public static final int HIRAKU = 10, KAMU = 27, NOMU = 45, MODORU = 52, DERU = 61, HAKU = 71, OWARI = 92;
    /** 模型の口の半径（px）。横と、顔の向く方 */
    public static final float YOKO = 24, TATE = 30;
    /** 吐く頭が出る、術者からの距離 */
    public static final double MAE = 3.5;

    public Kagegui(Properties p) {
        super(p);
    }

    /** 口に入っている者と、そこから奪った命 */
    private static final class Kuchi {
        final List<LivingEntity> naka = new ArrayList<>();
        float ubau;
        boolean haita;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(26, 12F);
        Vec3 from = who.position(), at = foe == null ? ctx.aimGround(16) : ctx.groundOr(foe.position().add(0, 0.2, 0), 1, 12);
        Vec3 flat = at.subtract(from).multiply(1, 0, 1), f = flat.length() < 0.5 ? ctx.forward().multiply(1, 0, 1).normalize() : flat.normalize();
        // 自分の足まで噛まないだけ離す
        float size = ctx.byCharge(2.3F, 3.3F);
        double near = TATE / 16 * size * 1.02 + 0.7;
        Vec3 mouth = flat.length() < near ? ctx.groundOr(from.add(f.scale(near)).add(0, at.y - from.y + 1, 0), 2, 12) : at;
        Kuchi k = new Kuchi();
        CutGuard.offer(ctx, MODORU + 1);
        ctx.fxOn("kuchi").dir(f).target(mouth).scale(size).range(96).send();
        ctx.sound("eiton.kagegui.hashiru", 1.3F, 1F);
        // 放っても腕は開いたまま。顎と同じ刻に、体ごと噛み合わせる
        ctx.anim("cast_embrace_hold");
        ctx.later(KAMU - 3, () -> {
            NkAnim.stop(ctx.caster, "cast_embrace_hold");
            ctx.anim("cast_embrace");
        });
        // 歯が立つと、影が足に粘りつく
        ctx.later(HIRAKU + 3, () -> {
            for (LivingEntity t : naka(ctx, mouth, f, size)) {
                Hit.of(ctx).share(0.03F).silent().noCombo().effect(NkEffects.BOUND, KAMU - HIRAKU).apply(t);
                t.setDeltaMovement(0, Math.min(0, t.getDeltaMovement().y), 0);
            }
        });
        ctx.detached(KAMU, 1, 1, i -> kamu(ctx, k, mouth, f, size));
        ctx.detached(KAMU + 1, 1, HAKU - KAMU, i -> fukumu(ctx, k, KAMU + 1 + i)).onEnd(() -> haku(ctx, k));
    }

    private static List<LivingEntity> naka(JutsuContext ctx, Vec3 at, Vec3 f, float size) {
        double a = YOKO / 16 * size * 0.95, b = TATE / 16 * size * 0.95;
        List<LivingEntity> l = ctx.enemies(at.add(0, 1, 0), b + 1);
        l.removeIf(t -> {
            Vec3 q = t.position().subtract(at);
            double s = q.dot(f) / b, r = (q.x * -f.z + q.z * f.x) / a;
            return s * s + r * r > 1 || q.y < -1.5 || q.y > b;
        });
        return l;
    }

    /** 噛む。体の大きすぎる者とぬしは呑めず、歯形だけが残る */
    private static void kamu(JutsuContext ctx, Kuchi k, Vec3 at, Vec3 f, float size) {
        ctx.soundAt(at, "eiton.kagegui.kamu", 3F, 1F);
        for (LivingEntity t : naka(ctx, at, f, size)) {
            Hit.Result r = Hit.of(ctx).share(0.36F).from(at).heavy().unblockable().effect(NkEffects.TERROR, 60).apply(t);
            if (!r.landed() || !t.isAlive()) continue;
            if (Boss.is(t) || t.getBbWidth() > 3.2F || t.getBbHeight() > TATE / 16 * size || t.isPassenger() || t.isVehicle() || k.naka.size() >= 8) {
                Hit.of(ctx).share(0.34F).from(at).heavy().effect(NkEffects.STAGGER, 40).apply(t);
                continue;
            }
            k.naka.add(t);
            t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, HAKU - KAMU + 4, 0, false, false), ctx.caster);
            NkEffects.apply(t, NkEffects.SEALED, HAKU - KAMU, ctx.caster);
        }
        float[] id = new float[k.naka.size()];
        for (int i = 0; i < id.length; i++) id[i] = k.naka.get(i).getId();
        if (id.length > 0) ctx.fx("nomu", at).params(id).range(96).send();
        Terrain.by(ctx).strength(3F).noRim().debris(12, 0.5F).crater(at, YOKO / 16 * size * 0.62, 0.9);
    }

    /** 口の中。姿は無く、動けず、少しずつ溶かされる */
    private static void fukumu(JutsuContext ctx, Kuchi k, int t) {
        k.naka.removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != ctx.level);
        for (LivingEntity e : k.naka) {
            e.setInvisible(true);
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0;
            e.clearFire();
            CombatState.hitstun(e, 4);
            Melee.bar(e, 3);
            if (e instanceof Mob m) {
                m.getNavigation().stop();
                m.setTarget(null);
            }
            if (t % 7 == 0) Hit.of(ctx).share(0.055F).knockback(0).silent().noCombo().unblockable().then((x, r) -> k.ubau += r.dealt()).apply(e);
        }
        // 帯の先まで運ばれる
        if (t == DERU + 2 && ctx.caster.isAlive() && ctx.caster.level() == ctx.level) {
            Vec3 f = ctx.forward().multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
            int n = k.naka.size();
            for (int i = 0; i < n; i++) {
                LivingEntity e = k.naka.get(i);
                Vec3 to = ctx.groundOr(ctx.caster.position().add(f.scale(MAE + 0.4)).add(r.scale((i - (n - 1) / 2.0) * 0.7)).add(0, 0.6, 0), 0.6, 4);
                Mobility.blink(e, to.add(0, 0.05, 0), e.getYRot(), 0, 0);
            }
        }
    }

    /** 吐き出す。術が途中で終わっても必ず通り、口に人を残さない */
    private static void haku(JutsuContext ctx, Kuchi k) {
        if (k.haita) return;
        k.haita = true;
        LivingEntity who = ctx.caster;
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize();
        for (LivingEntity e : k.naka) {
            if (e.isRemoved()) continue;
            e.setInvisible(e.hasEffect(MobEffects.INVISIBILITY));
            if (!e.isAlive()) continue;
            Mobility.noFall(e, 40);
            Hit.of(ctx).share(0.16F).dir(f).knockback(1.0).launch(0.62).heavy().unblockable().effect(NkEffects.EXHAUST, 120).effect(NkEffects.STAGGER, 24).apply(e);
        }
        if (k.ubau > 0 && who.isAlive()) {
            who.heal(k.ubau);
            ctx.fxOn("ubau").params(k.ubau).send();
        }
    }
}
