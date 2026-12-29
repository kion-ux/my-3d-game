package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 封印・四方結界: 柏手ひとつで足もとに式が書かれ、四隅から丹塗りの柱が突き上がり、注連縄が柱から柱へ走る。輪が閉じると、縄から麻の葉の壁が降りる。
 * 十五秒のあいだ、敵は入れず、外からの矢も術も壁で止まる。味方は自由に出入りできる。中にいた敵は、壁が降りる時に外へ押し出される。
 * 壁は受けた分だけすり減り、尽きれば砕ける。守り切ると麻の葉がいっせいに外れ、外へ散って敵を斬る。
 */
public final class ShihouKekkai extends Jutsu {
    /** 一辺の半分 / 縄の高さ / 鈴の高さ */
    public static final float H = 5, TAKASA = 4.4F, TEN = 5.9F;
    /** 一本目の柱 / 柱と柱の間 / 縄が隣へ届くまで / 壁が降りはじめる / 壁が降りきる / 守る長さ */
    public static final int TATU = 5, KAN = 3, NAWA = 4, KABE = TATU + 4 * KAN + NAWA, ORIRU = 7, MOTU = 300;
    private static final Map<LivingEntity, Kekkai> IMA = WorldLeftovers.track(new WeakHashMap<>());

    public ShihouKekkai(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(ShihouKekkai::ukeru);
    }

    private static final class Kekkai {
        final JutsuContext ctx;
        final Vec3 at, f, r;
        /** 壁の残り */
        float moti;
        int t, oto = -9;
        boolean tozita, owari;

        Kekkai(JutsuContext ctx, Vec3 at, Vec3 f) {
            this.ctx = ctx;
            this.at = at;
            this.f = f;
            r = new Vec3(-f.z, 0, f.x);
            moti = Math.max(60, ctx.damage(4));
        }

        double x(Vec3 p) {
            return (p.x - at.x) * r.x + (p.z - at.z) * r.z;
        }

        double z(Vec3 p) {
            return (p.x - at.x) * f.x + (p.z - at.z) * f.z;
        }

        boolean naka(Vec3 p) {
            return Math.abs(x(p)) < H && Math.abs(z(p)) < H && p.y > at.y - 2.5 && p.y < at.y + TEN;
        }

        /** いちばん近い壁の、外向き */
        Vec3 soto(Vec3 p) {
            double x = x(p), z = z(p);
            return Math.abs(x) > Math.abs(z) ? r.scale(Math.signum(x)) : f.scale(z < 0 ? -1 : 1);
        }

        /** 外 a から中 b へ向かう線が壁を越える所 */
        Vec3 koeru(Vec3 a, Vec3 b) {
            double ax = x(a), az = z(a), bx = x(b), bz = z(b), k = 0;
            if (Math.abs(ax) > H) k = Math.max(k, (Math.abs(ax) - H) / Math.max(1.0E-4, Math.abs(ax - bx)));
            if (Math.abs(az) > H) k = Math.max(k, (Math.abs(az) - H) / Math.max(1.0E-4, Math.abs(az - bz)));
            if (a.y > at.y + TEN) k = Math.max(k, (a.y - at.y - TEN) / Math.max(1.0E-4, a.y - b.y));
            return a.lerp(b, Mth.clamp(k, 0, 1));
        }

        /** 壁が受けた。k は波の強さ */
        void ateru(Vec3 p, float k, float heru) {
            moti -= heru;
            if (moti <= 0) {
                kowareru();
                return;
            }
            if (t - oto < 2 && k < 1) return;
            oto = t;
            ctx.fx("ateru", p).entity(ctx.caster).dir(soto(p)).params(k).range(80).send();
            ctx.soundAt(p, "fuuin.shihou_kekkai.ateru", 0.6F + 0.5F * k, 1.12F - 0.16F * k + 0.08F * ctx.random.nextFloat());
        }

        void kowareru() {
            if (owari) return;
            owari = true;
            IMA.remove(ctx.caster, this);
            ctx.fx("kowareru", at).entity(ctx.caster).dir(f).range(96).send();
            ctx.soundAt(at.add(0, 2, 0), "fuuin.shihou_kekkai.kowareru", 1.7F, 1);
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        Kekkai was = IMA.get(ctx.caster);
        if (was != null) was.kowareru();
        Vec3 look = ctx.forward();
        Kekkai k = new Kekkai(ctx, ctx.groundOr(ctx.caster.position().add(0, 0.5, 0), 1, 5), look);
        IMA.put(ctx.caster, k);
        ctx.fx("jin", k.at).entity(ctx.caster).dir(look).range(128).send();
        ctx.sound("fuuin.shihou_kekkai.kasiwade", 1.3F, 1);
        for (int i = 0; i < 4; i++) {
            Vec3 p = k.at.add(k.r.scale(i == 0 || i == 3 ? -H : H)).add(k.f.scale(i < 2 ? H : -H));
            float ne = 0.92F + 0.06F * i;
            ctx.detached(TATU + i * KAN, 1, 1, n -> {
                if (!k.owari) ctx.soundAt(p, "fuuin.shihou_kekkai.hasira", 1.5F, ne);
            });
        }
        ctx.detached(TATU + KAN, 1, 1, n -> {
            if (!k.owari) ctx.soundAt(k.at.add(0, 3, 0), "fuuin.shihou_kekkai.nawa", 1.2F, 1);
        });
        ctx.detached(1, 1, KABE + MOTU + 1, n -> {
            if (k.owari) return;
            k.t++;
            if (!ctx.caster.isAlive() || ctx.caster.level() != ctx.level) {
                k.kowareru();
                return;
            }
            if (k.t < KABE) return;
            if (k.t == KABE) tozasu(k);
            else if (k.t >= KABE + MOTU) hiraku(k);
            else mamoru(k);
        });
    }

    private static AABB hako(Kekkai k, double yo) {
        double w = (H + yo) * 1.4143;
        return new AABB(k.at.x - w, k.at.y - 2.5, k.at.z - w, k.at.x + w, k.at.y + TEN + yo, k.at.z + w);
    }

    /** 輪が閉じる。中の敵は外へ */
    private static void tozasu(Kekkai k) {
        k.tozita = true;
        k.ctx.soundAt(k.at.add(0, 3, 0), "fuuin.shihou_kekkai.kabe", 1.8F, 1);
        for (LivingEntity e : k.ctx.enemies(k.at.add(0, 1.5, 0), H * 1.5)) {
            if (!k.naka(e.position())) continue;
            Vec3 n = k.soto(e.position());
            Hit.of(k.ctx).share(0.4F).from(k.at).dir(n).push(n.scale(1.15).add(0, 0.30, 0)).hitstop(3).hitstun(10).apply(e);
        }
    }

    private static void mamoru(Kekkai k) {
        JutsuContext ctx = k.ctx;
        // 敵は越えられない
        for (LivingEntity e : ctx.enemies(k.at.add(0, 1.5, 0), H * 1.5 + 2)) {
            Vec3 p = e.position(), n = k.soto(p), v = e.getDeltaMovement();
            if (p.y > k.at.y + TEN || p.y < k.at.y - 2.5) continue;
            double oku = H - Math.max(Math.abs(k.x(p)), Math.abs(k.z(p))), haba = e.getBbWidth() * 0.5 + 0.10;
            if (oku > 0) HitStop.set(e, new Vec3(n.x * 0.62, Math.max(v.y, 0.06), n.z * 0.62));
            else if (-oku < haba) {
                double vn = v.x * n.x + v.z * n.z;
                HitStop.set(e, new Vec3(v.x + n.x * (0.16 - Math.min(vn, 0)), v.y, v.z + n.z * (0.16 - Math.min(vn, 0))));
                if (k.t % 9 == 0) k.ateru(p.add(n.scale(oku)).add(0, e.getBbHeight() * 0.6, 0), 0.45F, 0.5F);
            }
            if (k.owari) return;
        }
        // 飛んで来る物は壁で止まる
        for (Entity o : ctx.level.getEntities(ctx.caster, hako(k, 6), o -> o instanceof Projectile || o instanceof JutsuProjectile)) {
            if (o.isRemoved() || !teki(ctx, o)) continue;
            Vec3 p = o.position(), v = o.getDeltaMovement();
            double haba = o instanceof JutsuProjectile j ? Math.min(j.radius() * 0.6, 1.5) : 0;
            Vec3 saki = v.lengthSqr() < 1.0E-6 ? p : p.add(v).add(v.normalize().scale(haba));
            if (k.naka(p) || !k.naka(saki)) continue;
            Vec3 q = k.koeru(p, saki);
            if (o instanceof JutsuProjectile j) {
                k.ateru(q, Mth.clamp(0.7F + j.radius() * 0.6F, 0.8F, 2), 5 + 9 * j.radius());
                j.finish();
            } else {
                k.ateru(q, 0.7F, 2.5F);
                o.discard();
            }
            if (k.owari) return;
        }
    }

    private static boolean teki(JutsuContext ctx, Entity o) {
        Entity n = o instanceof JutsuProjectile j ? j.owner() : ((Projectile) o).getOwner();
        return n != ctx.caster && n instanceof LivingEntity l && ctx.isEnemy(l);
    }

    /** 守り切った。麻の葉が外れて、外へ散る */
    private static void hiraku(Kekkai k) {
        k.owari = true;
        IMA.remove(k.ctx.caster, k);
        k.ctx.fx("hiraku", k.at).entity(k.ctx.caster).dir(k.f).range(128).send();
        k.ctx.soundAt(k.at.add(0, 2.5, 0), "fuuin.shihou_kekkai.hiraku", 1.9F, 1);
        k.ctx.detached(4, 1, 1, i -> {
            for (LivingEntity e : k.ctx.enemies(k.at.add(0, 1.5, 0), H * 1.5 + 4.5)) {
                double d = Math.max(Math.abs(k.x(e.position())), Math.abs(k.z(e.position()))) - H;
                if (d > 4.5) continue;
                Vec3 n = k.soto(e.position());
                Hit.of(k.ctx).share(0.85F).from(k.at).dir(n).knockback(1.1).launch(0.34).slash().hitstop(3).hitstun(12).apply(e);
            }
        });
    }

    /** 中の味方へ、外から届くはずだった攻め */
    private static void ukeru(LivingIncomingDamageEvent e) {
        if (IMA.isEmpty() || e.getAmount() <= 0 || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity me = e.getEntity();
        Entity d = e.getSource().getDirectEntity();
        Vec3 from = d instanceof LivingEntity ? d.position().add(0, 1, 0) : e.getSource().getSourcePosition();
        if (from == null) return;
        for (Kekkai k : List.copyOf(IMA.values())) {
            if (!k.tozita || k.owari || k.ctx.level != me.level() || me != k.ctx.caster && !k.ctx.isAlly(me)) continue;
            Vec3 p = me.position().add(0, me.getBbHeight() * 0.6, 0);
            if (!k.naka(p) || k.naka(from)) continue;
            float ireru = Math.min(e.getAmount(), k.moti);
            k.ateru(k.koeru(from, p), Mth.clamp(0.6F + e.getAmount() * 0.08F, 0.7F, 2), e.getAmount());
            e.setAmount(e.getAmount() - ireru);
            return;
        }
    }
}
