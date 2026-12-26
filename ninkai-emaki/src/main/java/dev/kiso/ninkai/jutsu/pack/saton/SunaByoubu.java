package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import javax.annotation.Nullable;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂屏風。
 * 題: 六曲の砂の屏風。面には風紋で描いた老松と波が動く。
 * 流れ: 足もとの砂から六枚の扇が右から順に立つ → 攻撃の来る方へ、折りたたみながら音もなく立ち回る → 受けた所の絵が崩れて砂がこぼれ、だんだん薄くなる → 左クリックで前へ倒すと、折れ目の形のまま低い砂の波になって押し流す。
 * 見せ場: 三人称は、矢の来る側へ屏風がすっと回りこむ所。一人称は、縁の向こうに敵が見え、倒れた屏風が波になって走っていく所。
 */
public final class SunaByoubu extends Jutsu {
    public static final int MAI = 6;
    /** 術者から屏風までの距離 / 立ち上がるまで / 倒してから立て直すまで */
    public static final double KYORI = 1.75;
    public static final int TATSU = 14, TAOSU = 7, NAOSU = 64;
    private static final String ID = "sunabyoubu";
    /** 一枚ぶんの絵が受け止められる痛さ */
    private static final float ATSUMI = 4.5F;

    public SunaByoubu(Properties p) {
        super(p);
    }

    private static final class Ie {
        @Nullable JutsuZone ban;
        float yaw, nokori = MAI * ATSUMI;
        /** 0=立っている。正なら立て直すまで */
        int taoreta, oto, uketa;
        boolean hirakareta;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.saton.sunabyoubu.follow", 0, 200, SunaByoubu::taosu);
    }

    /** 見た目へ渡す数: 向き(度) + 360 × 残った絵の枚数 + 2520 × 倒れているか */
    private static float param(Ie s) {
        return Math.floorMod(Math.round(s.yaw), 360) + 360 * mai(s) + (s.taoreta > 0 ? 2520 : 0);
    }

    private static int mai(Ie s) {
        return Mth.clamp(Mth.ceil(s.nokori / ATSUMI), 0, MAI);
    }

    private static Vec3 muki(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        Ie s = ctx.data(Ie.class, Ie::new);
        s.yaw = ctx.caster.getYHeadRot();
        s.ban = JutsuZone.make(ctx, "saton/sunabyoubu/byoubu").cylinder(2, 2).param(param(s)).life(1_000_000).fade(24).attach(ctx.caster).place();
        ctx.sound("saton.byoubu.tatsu", 1.3F, 1F);
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Ie s = ctx.data(Ie.class);
        if (s == null || s.ban == null || s.ban.isRemoved()) {
            ctx.endToggle();
            return;
        }
        LivingEntity who = ctx.caster;
        if (ctx.tick >= 5 && ctx.tick % 10 == 5) Defense.add(who, ID, 24, (w, src, amount) -> ukeru(ctx, s, src, amount));
        boolean suna = ctx.level.getBlockState(who.getBlockPosBelowThatAffectsMyMovement()).is(BlockTags.SAND);
        if (s.oto > 0) s.oto--;
        if (s.uketa > 0) s.uketa--;
        if (s.taoreta > 0) {
            if (--s.taoreta == 0) {
                s.nokori = Math.max(s.nokori, 3 * ATSUMI);
                ctx.sound("saton.byoubu.tatsu", 1.1F, 1.08F);
            }
        } else {
            // 絵は、少しずつ描き直される。砂地では速い
            if (s.uketa == 0) s.nokori = Math.min(MAI * ATSUMI, s.nokori + ATSUMI / (suna ? 9F : 42F));
            float want = kuru(ctx, who), d = Mth.wrapDegrees(want - s.yaw), step = Mth.clamp(d * 0.5F, -30, 30);
            if (Math.abs(d) > 70 && s.oto == 0) {
                s.oto = 16;
                ctx.sound("saton.byoubu.mawaru", 0.7F, 1F);
            }
            if (Math.abs(d) > 3) s.yaw = Mth.wrapDegrees(s.yaw + step);
        }
        // 追撃の札は、立っている間だけ
        if (ctx.tick >= TATSU && s.taoreta == 0 && (!s.hirakareta || ctx.tick % 190 == 0)) {
            s.hirakareta = true;
            ctx.openFollowUp(0, 200);
        }
        float p = param(s);
        if (p != s.ban.fxParam()) s.ban.setParam(p);
    }

    /** 攻撃の来る向き。飛んでくる物 → こちらを狙う敵 → 見ている先 */
    private static float kuru(JutsuContext ctx, LivingEntity who) {
        Vec3 c = who.position().add(0, who.getBbHeight() * 0.5, 0), best = null;
        double near = 1e9;
        for (Entity e : ctx.level.getEntities(who, who.getBoundingBox().inflate(14), e -> e instanceof Projectile || e instanceof JutsuProjectile)) {
            Entity owner = e instanceof Projectile q ? q.getOwner() : ((JutsuProjectile) e).getOwner();
            if (owner == who || owner != null && ctx.isAlly(owner)) continue;
            Vec3 to = c.subtract(e.position()), v = e.getDeltaMovement();
            double l = to.length();
            if (v.lengthSqr() < 0.04 || v.normalize().dot(to.scale(1 / Math.max(0.1, l))) < 0.86 || l > near) continue;
            near = l;
            best = to.scale(-1);
        }
        if (best == null) for (LivingEntity e : ctx.enemies(who.position(), 9)) {
            double l = e.distanceTo(who);
            if (e instanceof Mob m && m.getTarget() != who && l > 4 || l > near) continue;
            near = l;
            best = e.position().subtract(who.position());
        }
        if (best == null || best.horizontalDistanceSqr() < 0.05) return who.getYHeadRot();
        return (float) (Mth.atan2(-best.x, best.z) * Mth.RAD_TO_DEG);
    }

    private static float ukeru(JutsuContext ctx, Ie s, DamageSource src, float amount) {
        if (amount <= 0 || s.taoreta > 0 || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS) || src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypeTags.IS_FALL)) return amount;
        Vec3 from = src.getSourcePosition();
        int n = mai(s);
        if (from == null || n == 0) return amount;
        Vec3 d = from.subtract(ctx.caster.position()).multiply(1, 0, 1);
        if (d.lengthSqr() < 0.01 || d.normalize().dot(muki(s.yaw)) < 0.42) return amount;
        float tomeru = Math.min(amount * (0.45F + 0.07F * n), s.nokori);
        s.nokori -= tomeru;
        s.uketa = 30;
        Vec3 at = ctx.caster.position().add(muki(s.yaw).scale(KYORI));
        double r = d.normalize().dot(new Vec3(-muki(s.yaw).z, 0, muki(s.yaw).x));
        ctx.fxOn("ukeru").dir(muki(s.yaw)).params((float) Mth.clamp(r * 1.7, -1.6, 1.6), Math.min(1, tomeru / 8)).send();
        ctx.soundAt(at, "saton.byoubu.ukeru", 1.2F, 1.1F - 0.03F * Math.min(8, tomeru));
        return amount - tomeru;
    }

    // ------------------------------------------------------------ 前へ倒す

    private static void taosu(JutsuContext ctx) {
        Ie s = ctx.data(Ie.class);
        if (s == null || s.ban == null || s.ban.isRemoved() || s.taoreta > 0) return;
        float k = 0.45F + 0.55F * mai(s) / MAI;
        s.taoreta = NAOSU;
        s.yaw = Mth.wrapDegrees(ctx.caster.getYHeadRot());
        s.ban.setParam(param(s));
        s.nokori = 0;
        s.hirakareta = false;
        ctx.anim("sunabyoubu_taosu");
        ctx.sound("saton.byoubu.taosu", 1.5F, 1F);
        Vec3 f = muki(s.yaw), from = ctx.groundOr(ctx.caster.position().add(f.scale(KYORI + 0.6)).add(0, 0.6, 0), 1, 2.5);
        ctx.later(TAOSU, () -> JutsuZone.make(ctx, "saton/sunabyoubu/nami").box(2.3F, 1.1F).life(17).fade(14).scale(0.7F + 0.3F * k).move(f.scale(0.62)).followGround()
            .onHit((z, t) -> z.hit().share(0.85F * k).dir(f).knockback(1.15 * k + 0.3).launch(0.22).stagger(16).apply(t)).place(from.add(0, 0.05, 0)));
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Ie s = ctx.data(Ie.class);
        Defense.remove(ctx.caster, ID);
        ctx.closeFollowUp();
        if (s == null || s.ban == null) return;
        s.ban.finish();
        if (!ctx.aborted()) ctx.sound("saton.byoubu.kuzure", 1.1F, 1F);
    }
}
