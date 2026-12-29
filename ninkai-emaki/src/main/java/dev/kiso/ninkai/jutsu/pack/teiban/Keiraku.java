package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 封印・経絡断ち・灯消し。
 * 題: 人の体には、気の灯が五つともっている。指先で、ひとつずつ消していく。
 * 構えると七秒のあいだ、近くの敵の体に金の道と五つの灯（額・両肩・胸・腹）が透けて見える。攻撃のたびに二本の指で突き、狙いにいちばん近い灯を消す。
 * 三つ消えると術が使えず、五つ消えると膝から崩れて三秒動けない。
 * しゃがんで攻撃すると、味方（居なければ自分）の弱った灯をともし直す。ひとつともるごとに体力が戻り、封じや毒も一つほどける。
 */
public final class Keiraku extends Jutsu {
    /** 構えの長さ / 突いてから届くまで / 次の突きまで */
    public static final int KAMAE = 140, TODOKU = 2, AIDA = 6;
    /** 灯の数と番号: 額 右肩 左肩 胸 腹 */
    public static final int HI = 5, ZENBU = 31;
    /** 灯の場所 {右へ(幅の割合), 高さの割合}。胸の厚みの真ん中 */
    public static final float[][] BASYO = {{0, 0.90F}, {0.42F, 0.755F}, {-0.42F, 0.755F}, {0, 0.66F}, {0, 0.50F}};
    private static final double MIRU = 12, TE = 3.8;

    private static final class Miru {
        final JutsuContext ctx;
        /** 見えている相手と、その灯 */
        final Map<LivingEntity, JutsuZone> hi = new HashMap<>();
        final Map<LivingEntity, Integer> tomosita = new HashMap<>();
        int t, tugi, te;
        boolean yoyaku, yoyakuSyagami;

        Miru(JutsuContext ctx) {
            this.ctx = ctx;
        }
    }

    private static final Map<LivingEntity, Miru> KAMAETE = WorldLeftovers.track(new WeakHashMap<>());

    public Keiraku(Properties p) {
        super(p);
        Melee.uketoru(Keiraku::osu);
    }

    /** 灯の、世界の中の場所 */
    public static Vec3 basyo(LivingEntity e, int i, float partial) {
        float yaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD, w = e.getBbWidth() * BASYO[i][0];
        Vec3 migi = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return e.getPosition(partial).add(migi.scale(w)).add(0, e.getBbHeight() * BASYO[i][1], 0);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Miru mae = KAMAETE.remove(me);
        if (mae != null) owaru(mae);
        Miru m = new Miru(ctx);
        KAMAETE.put(me, m);
        ctx.fxOn("kamae").entity(me).params(KAMAE).range(48).send();
        ctx.sound("fuuin.keiraku.kamae", 1.1F, 1);
        ctx.detached(1, 1, KAMAE, i -> {
            if (KAMAETE.get(me) != m) return;
            m.t = i;
            if (i == KAMAE - 1 || !me.isAlive() || me.level() != ctx.level || CombatState.incapacitated(me)) {
                KAMAETE.remove(me, m);
                owaru(m);
                return;
            }
            if (i % 5 == 0) sagasu(m);
            if (m.yoyaku && i >= m.tugi) tuku(m, m.yoyakuSyagami);
            // 人でない術者は、自分で突く
            if (!(me instanceof net.minecraft.world.entity.player.Player) && i >= m.tugi + 3) {
                LivingEntity e = ctx.target(3.2, 60);
                if (e != null) tuku(m, false);
            }
        });
    }

    private static void owaru(Miru m) {
        m.ctx.fxOn("toku").entity(m.ctx.caster).range(48).send();
        for (JutsuZone z : m.hi.values()) if (!z.isRemoved()) z.finish();
    }

    /** 近くの敵の灯を見えるようにする。離れた相手の灯は、消えた数を覚えたまま見えなくなる */
    private static void sagasu(Miru m) {
        LivingEntity me = m.ctx.caster;
        int n = 0;
        for (LivingEntity e : m.ctx.enemies(me.position().add(0, 1, 0), MIRU)) {
            if (++n > 8) break;
            hi(m, e, ZENBU);
        }
    }

    private static JutsuZone hi(Miru m, LivingEntity e, int hajime) {
        JutsuZone z = m.hi.get(e);
        if (z != null && !z.isRemoved()) return z;
        z = JutsuZone.make(m.ctx, "fuuin/keiraku/hi").sphere(0.5F).life(KAMAE - m.t + 4).fade(12).attach(e).filter(t -> false).param(hajime).place();
        m.hi.put(e, z);
        return z;
    }

    // ------------------------------------------------------------ 突く

    /** 攻撃ボタン。構えているあいだは、いつもの連打の代わりに灯を突く */
    private static boolean osu(LivingEntity who) {
        Miru m = KAMAETE.get(who);
        if (m == null) return false;
        if (m.t < m.tugi) {
            m.yoyaku = true;
            m.yoyakuSyagami = who.isShiftKeyDown();
        } else tuku(m, who.isShiftKeyDown());
        return true;
    }

    private static void tuku(Miru m, boolean syagami) {
        JutsuContext ctx = m.ctx;
        LivingEntity me = ctx.caster;
        m.yoyaku = false;
        m.tugi = m.t + AIDA;
        if (syagami) {
            tomosu(m);
            return;
        }
        m.te++;
        ctx.anim(m.te % 2 == 1 ? "tai_keiraku_r" : "tai_keiraku_l");
        ctx.sound("fuuin.keiraku.tuku", 0.9F, 0.96F + 0.08F * ctx.random.nextFloat());
        LivingEntity e = ctx.target(TE + 1.2, 38);
        if (e != null) {
            // 半歩だけ踏みこむ
            Vec3 d = e.position().subtract(me.position()).multiply(1, 0, 1);
            double far = d.length() - e.getBbWidth() * 0.5 - 1.1;
            if (far > 0.2) Mobility.rush(me, d.normalize().scale(Math.min(0.6, far / 2)), 2, 0);
        }
        ctx.later(TODOKU, () -> {
            LivingEntity t = e != null && e.isAlive() && e.distanceTo(me) < TE + e.getBbWidth() ? e : ctx.target(TE, 34);
            if (t != null && ctx.isEnemy(t)) kesu(m, t);
        });
    }

    /** 視線にいちばん近い、まだともっている灯 */
    private static int nerau(LivingEntity me, LivingEntity t, int hi, boolean tomotteiru) {
        Vec3 eye = me.getEyePosition(), look = me.getLookAngle();
        int best = -1;
        double b = -2;
        for (int i = 0; i < HI; i++) {
            if ((hi >> i & 1) == (tomotteiru ? 0 : 1)) continue;
            double q = basyo(t, i, 1).subtract(eye).normalize().dot(look);
            if (q > b) {
                b = q;
                best = i;
            }
        }
        return best;
    }

    private static void kesu(Miru m, LivingEntity t) {
        JutsuContext ctx = m.ctx;
        LivingEntity me = ctx.caster;
        JutsuZone z = hi(m, t, ZENBU);
        int mae = (int) z.fxParam(), i = nerau(me, t, mae, true);
        boolean boss = Boss.is(t);
        if (!Hit.of(ctx).share(i < 0 ? 0.12F : 0.17F).from(me.position()).knockback(0.05).hitstop(2).hitstun(6).noCombo().apply(t).landed()) return;
        if (i < 0) return;
        int ato = mae & ~(1 << i), kieta = HI - Integer.bitCount(ato);
        z.setParam(ato);
        Vec3 at = basyo(t, i, 1);
        ctx.fx("kesu", at).entity(me).target(t).dir(at.subtract(me.getEyePosition()).normalize()).params(i, kieta).range(64).send();
        ctx.soundAt(at, "fuuin.keiraku.kesu", 1.1F, 1.12F - 0.06F * kieta);
        if (kieta == 3) {
            NkEffects.apply(t, NkEffects.SEALED, boss ? 60 : 140, me);
            ctx.fx("tatu", t.position()).entity(me).target(t).params(3).range(64).send();
            ctx.soundAt(at, "fuuin.keiraku.tatu", 1.1F, 1);
        } else if (kieta == HI) {
            Hit.of(ctx).share(0.34F).from(me.position()).silent().noCombo().apply(t);
            NkEffects.apply(t, NkEffects.BOUND, boss ? 24 : 60, me);
            if (!boss) NkAnim.play(t, "hiza_kuzure");
            ctx.fx("tatu", t.position()).entity(me).target(t).params(5).range(64).send();
            ctx.soundAt(at, "fuuin.keiraku.owari", 1.3F, 1);
            // しばらくすると、体は自分で灯をともし直す
            ctx.detached(boss ? 40 : 90, 1, 1, q -> {
                if (!z.isRemoved() && t.isAlive()) z.setParam(ZENBU);
            });
        }
    }

    // ------------------------------------------------------------ ともす

    private static void tomosu(Miru m) {
        JutsuContext ctx = m.ctx;
        LivingEntity me = ctx.caster, t = mikata(ctx);
        m.tugi = m.t + AIDA + 4;
        ctx.anim(t == me ? "tai_keiraku_jibun" : "tai_keiraku_r");
        ctx.sound("fuuin.keiraku.tuku", 0.6F, 1.15F);
        ctx.later(TODOKU + 1, () -> {
            if (!t.isAlive() || t.level() != ctx.level) return;
            // 弱っている人ほど、消えている灯が多い
            int ikutu = Mth.clamp(Mth.ceil(t.getHealth() / t.getMaxHealth() * HI), 1, HI);
            JutsuZone z = hi(m, t, (1 << ikutu) - 1);
            int mae = (int) z.fxParam(), i = nerau(me, t, mae, false), kai = m.tomosita.merge(t, 1, Integer::sum);
            if (i < 0 || kai > HI) return;
            z.setParam(mae | 1 << i);
            t.heal(Math.min(4, 1 + t.getMaxHealth() * 0.09F));
            hodoku(t);
            Vec3 at = basyo(t, i, 1);
            ctx.fx("tomosu", at).entity(me).target(t).params(i).range(64).send();
            ctx.soundAt(at, "fuuin.keiraku.tomosu", 1.1F, 0.94F + 0.05F * kai);
        });
    }

    /** 向いている先の味方。居なければ自分 */
    private static LivingEntity mikata(JutsuContext ctx) {
        LivingEntity me = ctx.caster, best = me;
        double b = 0.80;
        for (LivingEntity e : ctx.allies(me.position().add(0, 1, 0), 4.5)) {
            if (e == me) continue;
            double q = Targets.center(e).subtract(me.getEyePosition()).normalize().dot(me.getLookAngle());
            if (q > b) {
                b = q;
                best = e;
            }
        }
        return best;
    }

    /** 灯がひとつともるごとに、悪いものが一つほどける */
    private static void hodoku(LivingEntity t) {
        @Nullable net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> w = null;
        for (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> h : java.util.List.of(NkEffects.SEALED, NkEffects.BLEED, NkEffects.PARALYSIS, NkEffects.SCORCH, NkEffects.CHILL, MobEffects.POISON, MobEffects.WITHER, MobEffects.WEAKNESS)) {
            if (t.hasEffect(h)) {
                w = h;
                break;
            }
        }
        if (w != null) t.removeEffect(w);
    }
}
