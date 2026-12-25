package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Element;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 雷遁・雷鎧: 稲妻で綴った大鎧を身にまとう。足も手も速くなり、打ち込むたびに鎧から雷が追いかけて刺さる。
 * 三度目の追い打ちは近くの敵へ飛び火する。近くで殴ってきた者・触れた者は痺れる。もう一度使うと鎧を弾き飛ばして脱ぐ。
 */
public final class Raigai extends Jutsu {
    /** 兜が締まり、鎧が閉じきる時 */
    public static final int CLOSED = 6;
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "raigai");
    /** 鎧を着ている者（サーバー側だけ） */
    private static final Map<LivingEntity, Worn> WORN = WorldLeftovers.track(new WeakHashMap<>());

    public Raigai(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Raigai::struck);
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, Raigai::hurt);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Raigai::soften);
    }

    private static final class Worn {
        final JutsuContext ctx;
        final Map<Integer, Integer> chased = new HashMap<>(), shocked = new HashMap<>();
        @Nullable JutsuZone armor;
        int blows, now;

        Worn(JutsuContext ctx) {
            this.ctx = ctx;
        }
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Worn w = ctx.data(Worn.class, () -> new Worn(ctx));
        WORN.put(me, w);
        set(me, Attributes.MOVEMENT_SPEED, 0.38, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(me, Attributes.ATTACK_SPEED, 0.45, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(me, Attributes.STEP_HEIGHT, 0.5, AttributeModifier.Operation.ADD_VALUE);
        set(me, Attributes.JUMP_STRENGTH, 0.08, AttributeModifier.Operation.ADD_VALUE);
        set(me, Attributes.SAFE_FALL_DISTANCE, 4, AttributeModifier.Operation.ADD_VALUE);
        w.armor = JutsuZone.make(ctx, "raiton/raigai/yoroi").cylinder(1, 2).life(1_000_000).fade(18).attach(me).place();
        ctx.sound("raiton.raigai.don", 1.4F, 1F);
        // 鎧が閉じた勢いで、まわりを押しのける
        ctx.later(CLOSED, () -> {
            for (LivingEntity t : ctx.enemies(ctx.center(), 3.2)) Hit.of(ctx).share(0.3F).from(me.position()).knockback(0.9).launch(0.3).effect(NkEffects.PARALYSIS, 20).apply(t);
        });
    }

    private static void set(LivingEntity who, Holder<Attribute> a, double v, AttributeModifier.Operation op) {
        AttributeInstance i = who.getAttribute(a);
        if (i != null) i.addOrUpdateTransientModifier(new AttributeModifier(ID, v, op));
    }

    private static void clear(LivingEntity who, Holder<Attribute> a) {
        AttributeInstance i = who.getAttribute(a);
        if (i != null) i.removeModifier(ID);
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Worn w = ctx.data(Worn.class);
        if (w == null || w.armor == null || w.armor.isRemoved()) {
            ctx.endToggle();
            return;
        }
        w.now++;
        if (w.now % 3 != 0 || w.now < CLOSED) return;
        // 体が触れた敵
        for (LivingEntity t : ctx.enemies(ctx.center(), 1.0)) shock(w, t, 0.10F, 0.35, 14);
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        WORN.remove(me);
        clear(me, Attributes.MOVEMENT_SPEED);
        clear(me, Attributes.ATTACK_SPEED);
        clear(me, Attributes.STEP_HEIGHT);
        clear(me, Attributes.JUMP_STRENGTH);
        clear(me, Attributes.SAFE_FALL_DISTANCE);
        Worn w = ctx.data(Worn.class);
        if (w == null || w.armor == null) return;
        w.armor.finish();
        ctx.sound("raiton.raigai.off", 1.3F, 1F);
        if (ctx.aborted()) return;
        for (LivingEntity t : ctx.enemies(ctx.center(), 3.4)) Hit.of(ctx).share(0.4F).from(me.position()).knockback(1.1).launch(0.35).effect(NkEffects.PARALYSIS, 24).apply(t);
    }

    // ------------------------------------------------------------ 追い打ちと跳ね返し

    /** 術・体術・忍具の当たり */
    private static void struck(HitEvent.Post e) {
        LivingEntity who = e.hit.attacker;
        if (who == null || WORN.isEmpty() || !e.result.landed() || e.hit.element() == Element.LIGHTNING) return;
        Worn w = WORN.get(who);
        if (w != null) chase(w, e.target);
    }

    private static void hurt(LivingDamageEvent.Post e) {
        if (WORN.isEmpty() || e.getEntity().level().isClientSide) return;
        LivingEntity victim = e.getEntity();
        DamageSource src = e.getSource();
        if (!(src.getDirectEntity() instanceof LivingEntity foe) || foe == victim) return;
        // バニラの武器や素手
        Worn mine = src instanceof NkDamage.Source ? null : WORN.get(foe);
        if (mine != null) chase(mine, victim);
        Worn w = WORN.get(victim);
        if (w != null && foe.distanceTo(victim) < 4.2F + foe.getBbWidth() && w.ctx.isEnemy(foe)) shock(w, foe, 0.16F, 0.75, 16);
    }

    /** 近くからの打撃は、板が受け流す */
    private static void soften(LivingIncomingDamageEvent e) {
        if (WORN.isEmpty() || !WORN.containsKey(e.getEntity())) return;
        if (e.getSource().getDirectEntity() instanceof LivingEntity foe && foe != e.getEntity() && foe.distanceTo(e.getEntity()) < 5) e.setAmount(e.getAmount() * 0.78F);
    }

    /** 打ち込んだ所へ、二拍おいて鎧から雷が追いかける。三度目は飛び火する */
    private static void chase(Worn w, LivingEntity t) {
        JutsuContext ctx = w.ctx;
        if (w.now < CLOSED || t == ctx.caster || t.distanceTo(ctx.caster) > 7 || w.chased.getOrDefault(t.getId(), -99) > w.now - 6) return;
        if (w.chased.size() > 64) w.chased.clear();
        w.chased.put(t.getId(), w.now);
        boolean third = ++w.blows % 3 == 0;
        ctx.later(2, () -> {
            if (!t.isAlive() || t.level() != ctx.level) return;
            bolt(ctx, null, t, third ? 0.26F : 0.17F, third);
            if (!third) return;
            List<LivingEntity> more = ctx.enemies(Targets.center(t), 5);
            int n = 0;
            for (LivingEntity o : more) {
                if (o == t || n++ >= 2) continue;
                bolt(ctx, t, o, 0.16F, false);
            }
        });
    }

    private static void bolt(JutsuContext ctx, @Nullable LivingEntity from, LivingEntity t, float share, boolean big) {
        Vec3 at = Targets.center(t), a = from == null ? ctx.center() : Targets.center(from);
        ctx.fxOn(from == null ? ctx.caster : from, "chase").pos(a).target(t).dir(at.subtract(a).normalize()).scale(big ? 1.5F : 1).params(from == null ? 1 : 0).send();
        ctx.soundAt(at, "raiton.raigai.chase", big ? 1.3F : 0.9F, big ? 0.86F : 1F + ctx.random.nextFloat() * 0.08F);
        Hit.of(ctx).share(share).from(a).knockback(0.12).hitstop(big ? 2 : 1).effect(NkEffects.PARALYSIS, big ? 22 : 10).silent().apply(t);
    }

    private static void shock(Worn w, LivingEntity t, float share, double push, int rest) {
        if (w.shocked.getOrDefault(t.getId(), -99) > w.now - rest) return;
        if (w.shocked.size() > 64) w.shocked.clear();
        w.shocked.put(t.getId(), w.now);
        JutsuContext ctx = w.ctx;
        ctx.fxOn("retort").pos(ctx.center()).target(t).scale(Mth.clamp(t.getBbHeight() / 1.9F, 0.7F, 1.8F)).send();
        ctx.soundAt(Targets.center(t), "raiton.raigai.retort", 1F, 0.96F + ctx.random.nextFloat() * 0.1F);
        Hit.of(ctx).share(share).from(ctx.caster.position()).knockback(push).effect(NkEffects.PARALYSIS, 24).apply(t);
    }
}
