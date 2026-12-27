package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・飯綱落とし: 蹴り上げた敵を追い、背から抱えて逆さになり、きりもみで真っ逆さまに落とす。寸前で自分だけ離れて宙返り。
 * もともと宙にいる敵（打ち上げた敵、鉤糸で引き寄せた敵）はそのまま掴む。大物は持ち上げず、自分が登って首へ落ちる。
 */
public final class Izunaotoshi extends Jutsu {
    /** 蹴り / 跳ぶ / 抱える / 返る / 離れる / 落ちる / 敵が倒れきる / 自分が降り立つ */
    public static final int KERI = 3, TOBU = 5, DAKU = 12, KAERU = 17, HANARE = 24, OTIRU = 27, TAORE = 39, ORITATU = 35;
    /** 抱える間合い（相手の芯から自分の芯まで） */
    private static final double SENAKA = 0.52;

    /** 二人の道筋。サーバーも見る人も、これを同じ時刻で引く */
    public record Michi(Vec3 me, Vec3 teki, Vec3 jimen, double ue, double takasa, boolean omoi) {
        /** 術者から敵への水平の向き */
        public Vec3 f() {
            Vec3 d = teki.subtract(me).multiply(1, 0, 1);
            return d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
        }

        /** 敵の足もと */
        public Vec3 teki(float t) {
            if (omoi || t <= KERI) return teki;
            double x, y;
            if (t < DAKU) {
                float u = (t - KERI) / (DAKU - KERI);
                x = u;
                y = Mth.lerp(1 - Math.pow(1 - u, 2.4), teki.y, ue);
            } else if (t < KAERU) {
                x = 1;
                y = ue + 0.35 * Math.sin((t - DAKU) / (KAERU - DAKU) * Math.PI);
            } else {
                x = 1;
                y = Mth.lerp(Math.pow(Mth.clamp((t - KAERU) / (OTIRU - KAERU), 0, 1), 1.9), ue, jimen.y);
            }
            return new Vec3(Mth.lerp(x, teki.x, jimen.x), y, Mth.lerp(x, teki.z, jimen.z));
        }

        /** 術者の足もと */
        public Vec3 me(float t) {
            Vec3 f = f(), fumi = teki.subtract(f.scale(omoi ? 1.6 : 1.15));
            fumi = new Vec3(fumi.x, me.y, fumi.z);
            if (t < KERI) return me.lerp(fumi, Math.pow(t / KERI, 0.7));
            if (t < TOBU) return fumi;
            Vec3 ato = omoi ? new Vec3(0, takasa, 0) : f.scale(-SENAKA);
            if (t < DAKU) {
                float u = (t - TOBU) / (DAKU - TOBU);
                Vec3 to = omoi ? teki.add(0, takasa + 3.2, 0) : teki(t).add(ato);
                double y = omoi ? Mth.lerp(1 - (1 - u) * (1 - u), fumi.y, to.y) : Mth.lerp(u * u, fumi.y, to.y);
                return new Vec3(Mth.lerp(u, fumi.x, to.x), y, Mth.lerp(u, fumi.z, to.z));
            }
            float hanare = omoi ? OTIRU : HANARE;
            if (t < hanare) {
                if (!omoi) return teki(t).add(ato);
                if (t < KAERU) return teki.add(0, takasa + 3.2 + 0.5 * Math.sin((t - DAKU) / (KAERU - DAKU) * Math.PI), 0);
                return teki.add(0, takasa + 3.2 * (1 - Math.pow((t - KAERU) / (OTIRU - KAERU), 1.8)), 0);
            }
            Vec3 a = me(hanare - 0.01F), b = oriru();
            float u = Mth.clamp((t - hanare) / (ORITATU - hanare), 0, 1);
            return a.lerp(b, u).add(0, 4 * 1.7 * u * (1 - u), 0);
        }

        /** 術者の降り立つ所 */
        public Vec3 oriru() {
            Vec3 b = jimen.subtract(f().scale(omoi ? 3.4 : 2.9));
            return new Vec3(b.x, omoi ? me.y : jimen.y, b.z);
        }

        /** 逆さの度合い(度)。180 で頭が真下 */
        public float sakasa(float t, boolean teki) {
            if (t < DAKU) return 0;
            if (t < KAERU) return 180 * smooth((t - DAKU) / (KAERU - DAKU));
            if (!teki) {
                float h = omoi ? OTIRU : HANARE;
                return t < h ? 180 : 180 + 180 * smooth((t - h) / (ORITATU - 3 - h));
            }
            return t < OTIRU + 6 ? 180 : t < OTIRU + 9 ? 180 - 90 * (t - OTIRU - 6) / 3 : t < TAORE - 1 ? 90 : 90 * Mth.clamp(TAORE + 3 - t, 0, 4) / 4;
        }

        /** きりもみの回り(度) */
        public float mawari(float t) {
            float u = Mth.clamp((t - KAERU + 2) / (OTIRU - KAERU + 2), 0, 1);
            return 1080 * u * u * (0.5F + 0.5F * u);
        }

        private static float smooth(float v) {
            v = Mth.clamp(v, 0, 1);
            return v * v * (3 - 2 * v);
        }
    }

    private static final class Kumi {
        Michi m;
        LivingEntity teki;
        boolean owari;
    }

    public Izunaotoshi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, e = ctx.target(6.5, 28);
        if (e == null || e.isPassenger()) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.taijutsu.izunaotoshi.nashi"));
            NkAnim.stop(me, "jutsu_izunaotoshi");
            return;
        }
        boolean omoi = Boss.is(e) || e.getBbWidth() > 1.7F || e.getBbHeight() > 3.1F;
        Vec3 a = me.position(), b = e.position();
        Vec3 g = ctx.groundOr(b.add(0, 0.3, 0), 0.6, 14);
        Vec3 f = b.subtract(a).multiply(1, 0, 1);
        f = f.lengthSqr() < 1.0E-4 ? ctx.forward() : f.normalize();
        Vec3 saki = omoi ? null : ctx.ground(g.add(f.scale(0.9)).add(0, 0.5, 0), 1.2, 2.5);
        Vec3 jimen = saki == null ? g : saki;
        // 天井の下で返る
        double want = Math.max(g.y + 7.2, b.y + 1.4), top = want;
        HitResult r = ctx.level.clip(new ClipContext(b.add(0, 0.5, 0), new Vec3(jimen.x, want + e.getBbHeight() + 0.6, jimen.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
        if (r.getType() != HitResult.Type.MISS) top = Math.max(b.y + 0.3, r.getLocation().y - e.getBbHeight() - 0.4);
        Kumi k = ctx.data(Kumi.class, Kumi::new);
        k.teki = e;
        k.m = new Michi(a, b, jimen, top, e.getBbHeight(), omoi);
        CutGuard.offer(ctx, ORITATU);
        ctx.fxOn("kumu").pos(a).target(b).scale((float) e.getBbHeight()).params((float) (jimen.x - b.x), (float) (jimen.y - b.y), (float) (jimen.z - b.z), (float) (top - b.y), omoi ? 1 : 0, e.getId()).range(80).send();
        ctx.sound("taijutsu.izunaotoshi.keri", 1F, 1F);
        ctx.every(TAORE, t -> tick(ctx, k, t + 1));
    }

    private static void tick(JutsuContext ctx, Kumi k, int t) {
        LivingEntity me = ctx.caster, e = k.teki;
        if (k.owari) return;
        if (e.isRemoved() || e.level() != ctx.level || !e.isAlive() && t < OTIRU) {
            k.owari = true;
            ctx.fxOn("hodoku").send();
            return;
        }
        if (t == KERI) Hit.of(ctx).share(0.2F).from(me.position()).knockback(0).hitstun(TAORE - KERI).hitstop(k.m.omoi ? 2 : 0).heavy().flare(0.7).apply(e);
        if (t == DAKU) ctx.soundAt(e.position(), "taijutsu.izunaotoshi.maku", 1.2F, 1F);
        if (t <= ORITATU) hakobu(me, k.m.me(t));
        if (!k.m.omoi && t >= KERI && t < TAORE - 1) hakobu(e, k.m.teki(t));
        if (t == OTIRU) otosu(ctx, k);
        if (t == TAORE) {
            k.owari = true;
            e.setDeltaMovement(k.m.f().scale(0.12));
            e.hurtMarked = true;
        }
    }

    /** 道筋の上へ運ぶ。プレイヤーは本人の画面が自分で歩く（サーバーは落下だけ消す） */
    private static void hakobu(LivingEntity e, Vec3 to) {
        e.fallDistance = 0;
        e.setDeltaMovement(Vec3.ZERO);
        if (e instanceof ServerPlayer p) {
            if (p.position().distanceToSqr(to) > 9) p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
            return;
        }
        e.setPos(to);
        e.hasImpulse = true;
    }

    private static void otosu(JutsuContext ctx, Kumi k) {
        LivingEntity e = k.teki;
        Vec3 at = k.m.omoi ? e.position().add(0, e.getBbHeight(), 0) : k.m.jimen;
        ctx.soundAt(at, "taijutsu.izunaotoshi.otosu", 1.6F, 1F);
        Hit.of(ctx).share(0.95F).from(at.add(0, 1, 0)).knockback(0).push(new Vec3(0, -0.2, 0)).stagger(k.m.omoi ? 24 : 34).guardBreak(2).heavy().apply(e);
        if (!k.m.omoi) {
            Terrain.by(ctx).debris(14, 0.45F).crater(at, 1.9, 1.1);
            for (LivingEntity o : ctx.enemies(at, 3.4)) if (o != e) Hit.of(ctx).share(0.3F).from(at).knockback(0.9).launch(0.36).apply(o);
        }
        ctx.fx("otosu", at).entity(ctx.caster).dir(k.m.f()).params(k.m.omoi ? 1 : 0).range(80).send();
    }
}
