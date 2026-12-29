package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 忍法・折鶴の舞: 懐の千代紙を宙へ撒く。三十枚が一枚ずつ折られて鶴になり、体のまわりを舞う。
 * 舞っている鶴は攻めを代わりに受けて破れる。六羽ずつ五度、見ている敵へ飛んで紙の刃で切り抜ける。
 * 宙で使うと、先に折れた鶴が足の下へ集まり、一度だけ踏んで跳べる。
 */
public final class Orizuru extends Jutsu {
    /** 紙を撒く / 最初の波 / 波の間 / 波の数 / 一波の羽数 */
    public static final int MAKU = 6, NAMI = 38, AIDA = 9, KAI = 5, WA = 6, KAZU = KAI * WA, OWARI = NAMI + KAI * AIDA + 40;
    /** 飛ぶ速さ（ブロック/tick）と届く距離 */
    public static final double HAYASA = 1.05, HANI = 26;
    private static final Map<LivingEntity, Mure> IMA = WorldLeftovers.track(new WeakHashMap<>());

    public Orizuru(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Orizuru::ukeru);
    }

    /** ひとりのまわりを舞う群れ */
    private static final class Mure {
        final JutsuContext ctx;
        final boolean[] iru = new boolean[KAZU];
        int t, last = -9;
        LivingEntity mato;

        Mure(JutsuContext ctx) {
            this.ctx = ctx;
            java.util.Arrays.fill(iru, true);
        }

        /** まだ舞っている鶴を、後の波から n 羽。at の近くで破れる */
        boolean yabureru(int n, Vec3 at) {
            float[] p = new float[n];
            int k = 0;
            for (int i = KAZU - 1; i >= 0 && k < n; i--) if (iru[i]) {
                iru[i] = false;
                p[k++] = i;
            }
            if (k == 0) return false;
            float[] q = new float[k];
            System.arraycopy(p, 0, q, 0, k);
            ctx.fx("yabureru", at).entity(ctx.caster).params(q).range(48).send();
            if (t - last > 1) ctx.soundAt(at, "ninpo.orizuru.yabureru", 0.9F, 0.94F + 0.12F * ctx.random.nextFloat());
            last = t;
            return true;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        boolean sora = !me.onGround() && !me.isInWater();
        Mure m = new Mure(ctx);
        IMA.put(me, m);
        ctx.fx("mau", me.position()).entity(me).dir(ctx.forward()).params(sora ? 1 : 0).range(80).send();
        ctx.later(2, () -> ctx.sound("ninpo.orizuru.maku", 1.1F, 1));
        ctx.detached(MAKU + 6, 1, 1, i -> ctx.sound("ninpo.orizuru.oru", 1.1F, 1));
        if (sora) ctx.later(MAKU + 2, () -> { // 折れた鶴を踏む
            Vec3 v = me.getDeltaMovement(), f = ctx.forward();
            Mobility.launch(me, new Vec3(v.x * 0.6 + f.x * 0.22, 0.86, v.z * 0.6 + f.z * 0.22), 12);
            Mobility.noFall(me, 60);
            ctx.sound("ninpo.orizuru.humu", 1, 1);
        });
        ctx.detached(1, 1, OWARI, i -> {
            m.t++;
            if (IMA.get(me) != m) return;
            if (!me.isAlive() || me.level() != ctx.level) {
                IMA.remove(me, m);
                return;
            }
            if (m.t > MAKU + 8) tate(m);
            int k = m.t - NAMI;
            if (k >= 0 && k % AIDA == 0 && k / AIDA < KAI) nami(m, k / AIDA);
            if (k > KAI * AIDA) IMA.remove(me, m);
        });
    }

    /** 小さな飛び道具は、鶴が身代わりになる */
    private static void tate(Mure m) {
        JutsuContext ctx = m.ctx;
        for (Entity o : ctx.level.getEntities(ctx.caster, ctx.caster.getBoundingBox().inflate(3.2), o -> o instanceof Projectile || o instanceof JutsuProjectile)) {
            Entity n = o instanceof JutsuProjectile j ? j.owner() : ((Projectile) o).getOwner();
            if (o.isRemoved() || n == ctx.caster || !(n instanceof LivingEntity l) || !ctx.isEnemy(l)) continue;
            if (o instanceof JutsuProjectile j && j.radius() > 0.7F) continue;
            Vec3 to = ctx.caster.position().add(0, 1, 0).subtract(o.position());
            if (o.getDeltaMovement().dot(to) <= 0 || !m.yabureru(2, o.position())) continue;
            if (o instanceof JutsuProjectile j) j.finish();
            else o.discard();
        }
    }

    private static void ukeru(LivingIncomingDamageEvent e) {
        if (IMA.isEmpty() || e.getAmount() <= 0 || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || e.getSource().getEntity() == null) return;
        Mure m = IMA.get(e.getEntity());
        if (m == null || m.t < MAKU + 10) return;
        Vec3 from = e.getSource().getSourcePosition(), c = e.getEntity().position().add(0, 1.2, 0);
        if (m.yabureru(3, from == null ? c : c.add(from.subtract(c).normalize().scale(1.2)))) e.setAmount(e.getAmount() * 0.55F);
    }

    /** k 番目の波。六羽がばらばらの弧を描いて、同じ的へ */
    private static void nami(Mure m, int k) {
        JutsuContext ctx = m.ctx;
        int n = 0;
        float[] p = new float[2 + WA];
        for (int i = 0; i < WA; i++) if (m.iru[k * WA + i]) {
            m.iru[k * WA + i] = false;
            p[2 + n++] = k * WA + i;
        }
        if (n == 0) return;
        LivingEntity e = ctx.target(HANI, 26);
        if (e == null && m.mato != null && m.mato.isAlive() && m.mato.distanceTo(ctx.caster) < HANI) e = m.mato;
        m.mato = e;
        Vec3 saki = e != null ? e.position().add(0, e.getBbHeight() * 0.6, 0) : ctx.aim(18);
        int t = Mth.clamp((int) Math.round(saki.distanceTo(ctx.caster.position()) / HAYASA), 6, 26), kazu = n;
        p[0] = t;
        p[1] = e == null ? -1 : e.getId();
        float[] q = new float[2 + n];
        System.arraycopy(p, 0, q, 0, 2 + n);
        ctx.fx("tobu", ctx.caster.position()).entity(ctx.caster).target(saki).params(q).range(96).send();
        ctx.soundAt(ctx.caster.position().add(0, 1.6, 0), "ninpo.orizuru.tobu", 0.9F, 0.94F + 0.04F * k);
        LivingEntity mato = e;
        Map<Integer, Integer> atari = new HashMap<>();
        // 二羽ずつ切り抜ける
        ctx.detached(t, 2, (n + 1) / 2, i -> {
            Vec3 at = mato != null && mato.isAlive() ? mato.position().add(0, mato.getBbHeight() * 0.6, 0) : saki;
            int wa = Math.min(2, kazu - i * 2);
            boolean sime = k == KAI - 1 && i == (kazu - 1) / 2;
            ctx.soundAt(at, "ninpo.orizuru.kiru", 0.7F, 0.92F + 0.08F * i);
            for (LivingEntity o : ctx.enemies(at, 1.5)) {
                Vec3 out = o.position().subtract(ctx.caster.position()).multiply(1, 0, 1).normalize();
                Hit h = Hit.of(ctx).share((o == mato ? 0.040F : 0.026F) * wa * (sime ? 2.4F : 1)).from(at.subtract(out)).dir(out).slash().silent().hitstop(sime ? 4 : 1).knockback(sime ? 0.8 : 0.06);
                if (sime) h.launch(0.36).heavy();
                else if (atari.merge(o.getId(), 1, Integer::sum) > 1) h.noCombo();
                h.apply(o);
            }
        });
    }
}
