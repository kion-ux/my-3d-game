package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・百鬼夜行。
 * 題: 絵巻が道になり、描かれた妖が厚みを得て紙から立ち、囃子に乗って敵を踏んで行く。
 * 流れ: 巻物を投げ開く → 紙が地を走り空の赤い月まで届く → 絵が起き上がる → 行列 → 術者の背から大入道 → 掌 → 鶏の声で絵に戻り、巻き取られる。
 * 見せ場: のぞき込む大入道の顔と、落ちてくる掌。
 */
public final class Hyakkiyakou extends Jutsu {
    /** 絵が起き始める / 行列が踏み出す（以後 HAKU ごとに一拍） / 大入道の頭が出る / 掌が落ちる / 鶏が鳴く / 紐が締まる / 終わり */
    public static final int TATSU = 34, ARUKI = 50, HAKU = 10, NYUUDOU = 102, OTOSU = 160, TORI = 186, MUSUBU = 216, OWARI = 224;
    /** 一拍で進む長さと、行列の先頭・幅（ブロック） */
    public static final double STEP = 1.30, SENTOU = 21.5, HABA = 5.2;

    public Hyakkiyakou(Properties p) {
        super(p);
    }

    /** 行列が進んだ長さ */
    public static double susumi(double t) {
        return Math.max(0, t - ARUKI) * STEP / HAKU;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(40, 8F);
        Vec3 from = ctx.caster.position(), at = foe == null ? ctx.aimGround(18) : ctx.groundOr(foe.position().add(0, 0.2, 0), 1, 24);
        Vec3 flat = at.subtract(from).multiply(1, 0, 1);
        Vec3 f = flat.length() < 3 ? ctx.forward().multiply(1, 0, 1).normalize() : flat.normalize();
        // 掌の落ちる所。近すぎれば術者を巻き込むので少し先へ、遠すぎれば腕の届く所まで
        double far = Math.max(8, Math.min(30, flat.length()));
        Vec3 te = ctx.groundOr(from.add(f.scale(far)).add(0, at.y - from.y + 1, 0), 3, 24);
        CutGuard.offer(ctx, OWARI);
        ctx.fxOn("emaki").dir(f).target(te).range(224).send();
        ctx.sound("eiton.hyakkiyakou.hiraku", 1.6F, 1F);
        // 走る紙に足をすくわれる
        ctx.later(12, () -> {
            for (LivingEntity t : lane(ctx, from, f, 1, 32)) Hit.of(ctx).share(0.08F).dir(f).knockback(0.3).launch(0.25).effect(NkEffects.STAGGER, 24).apply(t);
        });
        ctx.later(TATSU + 6, () -> {
            for (LivingEntity t : lane(ctx, from, f, 0, 34)) t.addEffect(new net.minecraft.world.effect.MobEffectInstance(NkEffects.TERROR, 60), ctx.caster);
        });
        // 行列は拍ごとに踏む。踏まれた者は列に押されて進む
        for (int i = 0; ARUKI + i * HAKU < TORI; i++) {
            int t0 = ARUKI + i * HAKU;
            ctx.later(t0, () -> {
                double head = SENTOU + susumi(t0);
                for (LivingEntity t : lane(ctx, from, f, -4, head)) {
                    Hit.of(ctx).share(0.035F).dir(f).push(f.scale(0.26).add(0, 0.16, 0)).noCombo().silent().effect(NkEffects.TERROR, 40).apply(t);
                }
            });
        }
        // 大入道はもう立っている。術者が倒れても掌は落ちる
        ctx.detached(OTOSU, 1, 1, i -> otosu(ctx, te));
        ctx.later(MUSUBU - 13, () -> ctx.anim("emaki_musubu"));
        ctx.later(MUSUBU - 9, () -> ctx.sound("eiton.hyakkiyakou.musubu", 1.2F, 1F));
    }

    private static java.util.List<LivingEntity> lane(JutsuContext ctx, Vec3 from, Vec3 f, double back, double front) {
        Vec3 mid = from.add(f.scale((back + front) / 2)), r = new Vec3(-f.z, 0, f.x);
        java.util.List<LivingEntity> l = ctx.enemies(mid, (front - back) / 2 + HABA);
        l.removeIf(t -> {
            Vec3 q = t.position().subtract(from);
            double s = q.dot(f);
            return s < back || s > front || Math.abs(q.dot(r)) > HABA + t.getBbWidth() * 0.5 || Math.abs(q.y) > 9;
        });
        return l;
    }

    private static void otosu(JutsuContext ctx, Vec3 at) {
        ctx.soundAt(at, "eiton.hyakkiyakou.tenohira", 5F, 1F);
        for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 8)) {
            Hit.of(ctx).share(t.position().distanceTo(at) < 5 ? 0.62F : 0.42F).from(at).launch(0.75).knockback(1.0).heavy().effect(NkEffects.TERROR, 100).apply(t);
        }
        Terrain.by(ctx).strength(6F).debris(26, 0.8F).crater(at, 4.4, 1.6);
    }
}
