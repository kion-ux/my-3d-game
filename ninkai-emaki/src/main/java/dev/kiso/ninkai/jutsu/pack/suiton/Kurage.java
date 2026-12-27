package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.combat.WorldLeftovers;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 水遁・海月の衣: 頭上に大きな海月の傘をかぶり、長い触手に囲まれて漂う。
 * 傘は打撃をやわらかく受け（三割五分減）、触手に触れた敵は痺れる。跳べばふわりと漂い、水の中では息が続いて自在に泳げる。
 */
public final class Kurage extends Jutsu {
    /** 触手の届く半径 */
    public static final float REACH = 2.1F;
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "kurage");
    private static final Map<LivingEntity, Koromo> WORN = WorldLeftovers.track(new WeakHashMap<>());

    public Kurage(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Kurage::soften);
    }

    private static final class Koromo {
        final JutsuContext ctx;
        final Map<Integer, Integer> stung = new HashMap<>();
        @Nullable JutsuZone body;
        int now, air, lastSoft = -99;
        float bounces;
        boolean drifting;

        Koromo(JutsuContext ctx) {
            this.ctx = ctx;
        }
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Koromo k = ctx.data(Koromo.class, () -> new Koromo(ctx));
        WORN.put(me, k);
        set(me, Attributes.GRAVITY, -0.62, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(me, Attributes.JUMP_STRENGTH, -0.06, AttributeModifier.Operation.ADD_VALUE);
        set(me, Attributes.SAFE_FALL_DISTANCE, 64, AttributeModifier.Operation.ADD_VALUE);
        set(me, NeoForgeMod.SWIM_SPEED, 0.9, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(me, Attributes.WATER_MOVEMENT_EFFICIENCY, 0.8, AttributeModifier.Operation.ADD_VALUE);
        set(me, Attributes.KNOCKBACK_RESISTANCE, 0.4, AttributeModifier.Operation.ADD_VALUE);
        k.body = JutsuZone.make(ctx, "suiton/kurage/koromo").cylinder(REACH, 3.4F).life(1_000_000).fade(18).attach(me).place();
        ctx.sound("suiton.kurage.on", 1.2F, 1F);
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
        Koromo k = ctx.data(Koromo.class);
        if (k == null || k.body == null || k.body.isRemoved()) {
            ctx.endToggle();
            return;
        }
        LivingEntity me = ctx.caster;
        k.now++;
        me.resetFallDistance();
        if (me.isUnderWater()) me.setAirSupply(me.getMaxAirSupply());
        if (me instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
        // 宙に浮いている間は、手足を漂わせる
        k.air = me.onGround() || me.isInWater() || me.isPassenger() ? 0 : k.air + 1;
        boolean drift = k.air > 3;
        if (drift != k.drifting) {
            k.drifting = drift;
            if (drift) NkAnim.play(me, "jutsu_kurage_tadayou");
            else NkAnim.stop(me, "jutsu_kurage_tadayou");
        }
        if (k.now % 3 != 0 || k.now < 8) return;
        for (LivingEntity t : ctx.enemies(me.position().add(0, 1.1, 0), REACH)) sting(k, t);
    }

    /** 触手が巻き付いて刺す */
    private static void sting(Koromo k, LivingEntity t) {
        if (k.stung.getOrDefault(t.getId(), -99) > k.now - 24) return;
        if (k.stung.size() > 64) k.stung.clear();
        k.stung.put(t.getId(), k.now);
        JutsuContext ctx = k.ctx;
        ctx.fxOn(t, "sasu").target(ctx.caster.position().add(0, 2.0, 0)).range(48).send();
        ctx.soundAt(Targets.center(t), "suiton.kurage.sasu", 1F, 0.95F + ctx.random.nextFloat() * 0.1F);
        Hit.of(ctx).share(0.22F).from(ctx.caster.position()).knockback(0.15).effect(NkEffects.PARALYSIS, 34).silent().noCombo().apply(t);
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        WORN.remove(me);
        clear(me, Attributes.GRAVITY);
        clear(me, Attributes.JUMP_STRENGTH);
        clear(me, Attributes.SAFE_FALL_DISTANCE);
        clear(me, NeoForgeMod.SWIM_SPEED);
        clear(me, Attributes.WATER_MOVEMENT_EFFICIENCY);
        clear(me, Attributes.KNOCKBACK_RESISTANCE);
        Mobility.noFall(me, 60);
        NkAnim.stop(me, "jutsu_kurage_tadayou");
        Koromo k = ctx.data(Koromo.class);
        if (k == null || k.body == null) return;
        k.body.finish();
        ctx.sound("suiton.kurage.off", 1.1F, 1F);
    }

    /** 傘がたわんで、打撃を受け流す */
    private static void soften(LivingIncomingDamageEvent e) {
        if (WORN.isEmpty() || e.getSource().getDirectEntity() == null || e.getSource().getDirectEntity() == e.getEntity()) return;
        Koromo k = WORN.get(e.getEntity());
        if (k == null || k.body == null) return;
        e.setAmount(e.getAmount() * 0.65F);
        if (k.now - k.lastSoft < 4) return;
        k.lastSoft = k.now;
        // 数が増えるたび、見た目の傘が一度たわむ
        k.body.setParam(++k.bounces);
        k.ctx.sound("suiton.kurage.fuwa", 1F, 0.95F + k.ctx.random.nextFloat() * 0.1F);
    }
}
