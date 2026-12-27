package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 影遁・影法師。
 * 題: 日暮れの長い影が、自分で起き上がる。
 * 流れ: 足もとの影が三方へ伸びる → 端からゆっくり身を起こす → 半拍遅れで術者の動きを写し、殴り、術の影絵を放ち、身代わりになる → 残った影は足もとへ帰り、チャクラが戻る。
 * 見せ場: 夕日の中、術者の後ろに立つ三つの背の高い影。腰の結び目だけが朱い。
 */
public final class Kageboushi extends Jutsu {
    /** 伸びる / 起き上がる / 居る長さ / 帰る */
    public static final int NOBIRU = 8, OKIRU = 22, NAGASA = 400, KAERU = 12;
    /** 三人の立つ所（右、前） */
    public static final double[][] TOKORO = {{-1.9, -1.1}, {1.9, -1.1}, {0, -2.4}};
    /** 写しの遅れ */
    public static final int[] OKURE = {5, 7, 9};

    /** @param ikiru 残っている影 @param hanatsu まだ影絵を放っていない影（ビット） */
    private static final class Mure {
        JutsuContext ctx;
        @Nullable JutsuZone kage;
        int ikiru = 7, hanatsu = 7;
        long hajime, tsugiNaguru, tsugiKabau;
        /** 影自身の一撃を、また写さない */
        boolean utsushi;
    }

    private static final Map<LivingEntity, Mure> MURE = WorldLeftovers.track(new WeakHashMap<>());

    public Kageboushi(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Kageboushi::naguru);
        NeoForge.EVENT_BUS.addListener(JutsuCastEvent.Post.class, Kageboushi::utsusu);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LivingIncomingDamageEvent.class, Kageboushi::kabau);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Mure old = MURE.remove(who);
        if (old != null && old.kage != null) old.kage.finish();
        Mure m = new Mure();
        m.ctx = ctx;
        m.hajime = ctx.level.getGameTime() + OKIRU;
        MURE.put(who, m);
        m.kage = JutsuZone.make(ctx, "eiton/kageboushi/mure").cylinder(2.5F, 2F).life(NAGASA + KAERU).fade(KAERU).param(7).attach(who).onEnd(z -> {
            if (MURE.get(who) == m) owari(m);
        }).place();
        ctx.sound("eiton.kageboushi.nobiru", 1.1F, 1F);
        ctx.later(NOBIRU + 2, () -> ctx.sound("eiton.kageboushi.okiru", 1.2F, 1F));
        ctx.later(NAGASA, () -> {
            if (MURE.get(who) == m) owari(m);
        });
    }

    /** 残った影が足もとへ帰る。一人につき少しチャクラが戻る */
    private static void owari(Mure m) {
        LivingEntity who = m.ctx.caster;
        MURE.remove(who, m);
        int n = Integer.bitCount(m.ikiru);
        if (m.kage != null && !m.kage.ending()) m.kage.finish();
        if (n > 0 && who.isAlive() && who.level() == m.ctx.level) {
            if (who instanceof Player p) NinjaLogic.addChakra(p, 5F * n);
            m.ctx.sound("eiton.kageboushi.kaeru", 1F, 1F);
        }
    }

    @Nullable
    private static Mure iru(@Nullable LivingEntity who) {
        Mure m = who == null || MURE.isEmpty() ? null : MURE.get(who);
        return m == null || m.ikiru == 0 || who.level().getGameTime() < m.hajime ? null : m;
    }

    /** 影 i の立つ所 */
    private static Vec3 tokoro(LivingEntity who, int i) {
        Vec3 f = Vec3.directionFromRotation(0, who.getYRot()), r = new Vec3(-f.z, 0, f.x);
        return who.position().add(r.scale(TOKORO[i][0])).add(f.scale(TOKORO[i][1]));
    }

    // ------------------------------------------------------------ 殴る

    /** 術者の拳を、半拍ずつ遅れてなぞる */
    private static void naguru(HitEvent.Post e) {
        Mure m = iru(e.hit.attacker);
        if (m == null || m.utsushi || !e.result.landed() || e.hit.jutsu() != null || e.target == m.ctx.caster) return;
        long now = m.ctx.level.getGameTime();
        if (now < m.tsugiNaguru) return;
        m.tsugiNaguru = now + 6;
        LivingEntity t = e.target;
        for (int i = 0; i < 3; i++) {
            if ((m.ikiru >> i & 1) == 0) continue;
            int k = i;
            Fx.on(t, "eiton/kageboushi/naguru").entity(m.ctx.caster).target(t).params(k, OKURE[k]).send();
            m.ctx.later(OKURE[k], () -> {
                if ((m.ikiru >> k & 1) == 0 || !t.isAlive() || t.level() != m.ctx.level || t.distanceTo(m.ctx.caster) > 9) return;
                m.utsushi = true;
                try {
                    Hit.of(m.ctx).share(0.14F).from(tokoro(m.ctx.caster, k)).knockback(0.08).hitstop(1).apply(t);
                } finally {
                    m.utsushi = false;
                }
                m.ctx.soundAt(t.position().add(0, 1, 0), "eiton.kageboushi.naguru", 0.9F, 1F);
            });
        }
    }

    // ------------------------------------------------------------ 術の影絵

    /** 術者が術を放つと、まだ放っていない影が一人、その系統の影絵を放つ */
    private static void utsusu(JutsuCastEvent.Post e) {
        Mure m = iru(e.caster());
        if (m == null || e.jutsu() instanceof Kageboushi || (m.hanatsu & m.ikiru) == 0) return;
        int k = Integer.numberOfTrailingZeros(m.hanatsu & m.ikiru);
        m.hanatsu &= ~(1 << k);
        School s = e.jutsu().school();
        JutsuContext ctx = m.ctx;
        ctx.later(OKURE[k] + 3, () -> {
            if ((m.ikiru >> k & 1) == 0) return;
            Vec3 from = tokoro(ctx.caster, k).add(0, 1.2, 0);
            LivingEntity foe = ctx.target(24, 24);
            Vec3 to = foe == null ? ctx.aim(18) : foe.position().add(0, foe.getBbHeight() * 0.55, 0);
            int tobu = Mth.clamp((int) Math.ceil(from.distanceTo(to) / 1.5), 3, 16);
            var fx = ctx.fx("kagee", from).entity(ctx.caster);
            if (foe != null) fx.target(foe);
            fx.target(to).params(k, tobu, s.ordinal()).range(64).send();
            ctx.soundAt(from, "eiton.kageboushi.kagee", 1.2F, 1F);
            ctx.later(tobu, () -> {
                Vec3 p = foe != null && foe.isAlive() && foe.position().distanceTo(to) < 6 ? foe.position().add(0, foe.getBbHeight() * 0.55, 0) : to;
                for (LivingEntity t : ctx.enemies(p, 1.9)) Hit.of(ctx).share(0.42F).from(from).knockback(0.4).launch(0.15).apply(t);
                ctx.soundAt(p, "eiton.kageboushi.hajikeru", 1.2F, 1F);
            });
        });
    }

    // ------------------------------------------------------------ 身代わり

    private static void kabau(LivingIncomingDamageEvent e) {
        Mure m = iru(e.getEntity());
        if (m == null || !(e.getEntity().level() instanceof ServerLevel level) || e.getSource().getEntity() == null || e.getAmount() < 1.5F) return;
        long now = level.getGameTime();
        if (now < m.tsugiKabau) return;
        m.tsugiKabau = now + 12;
        // いちばん相手に近い影が割って入る
        Vec3 from = e.getSource().getEntity().position();
        int k = -1;
        for (int i = 0; i < 3; i++) if ((m.ikiru >> i & 1) != 0 && (k < 0 || tokoro(m.ctx.caster, i).distanceToSqr(from) < tokoro(m.ctx.caster, k).distanceToSqr(from))) k = i;
        m.ikiru &= ~(1 << k);
        e.setAmount(e.getAmount() * 0.25F);
        if (m.kage != null) m.kage.setParam(m.ikiru);
        Vec3 at = e.getEntity().position(), d = from.subtract(at).multiply(1, 0, 1);
        Fx.at(level, "eiton/kageboushi/kabau", at).entity(e.getEntity()).dir(d.lengthSqr() < 0.01 ? e.getEntity().getLookAngle() : d.normalize()).params(k).send();
        NkSounds.play(level, at, "eiton.kageboushi.kabau", 1.2F, 1F, 0.03F);
        if (m.ikiru == 0) owari(m);
    }
}
