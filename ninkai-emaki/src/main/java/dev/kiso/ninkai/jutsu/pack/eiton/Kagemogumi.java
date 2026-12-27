package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 影遁・影潜み。
 * 題: 体だけが消えて、影が残る。残った影は、本人とまったく同じに走る。
 * 流れ: 足元の影へとぷんと沈む → 地面の影だけが滑り、隙間もくぐる → 影の水面を割って立ち、最初の一撃が深く入る。
 * 見せ場: 誰もいない地面を、手足を振って駆けて行く人の影。
 */
public final class Kagemogumi extends Jutsu {
    /** 沈み切るまで / 浮かぶまで */
    public static final int SHIZUMU = 7, UKABU = 7;
    /** 浮かんでから、不意打ちになる間 */
    private static final int MA = 36;
    private static final float FUIUCHI = 1.9F;
    private static final AttributeModifier HAYASA = new AttributeModifier(NkId.of("kagemogumi_hayasa"), 0.35, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), DAN = new AttributeModifier(NkId.of("kagemogumi_dan"), 0.65, AttributeModifier.Operation.ADD_VALUE);
    /** 影から出たばかりの者と、その期限 */
    private static final Map<LivingEntity, Long> DETA = WorldLeftovers.track(new WeakHashMap<>());

    public Kagemogumi(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Kagemogumi::fuiuchi);
    }

    private static final class Hisomu {
        @Nullable JutsuZone kage;
        boolean naka;
        float life;
        int uku;
    }

    private static void fuiuchi(HitEvent.Pre e) {
        LivingEntity who = e.hit.attacker;
        Long until = who == null ? null : DETA.get(who);
        if (until == null || e.amount <= 0 || !(who.level() instanceof ServerLevel level)) return;
        DETA.remove(who);
        if (level.getGameTime() > until) return;
        e.amount *= FUIUCHI;
        Vec3 at = e.target.position().add(0, e.target.getBbHeight() * 0.6, 0), d = e.target.position().subtract(who.position()).multiply(1, 0, 1);
        Fx.at(level, "eiton/kagemogumi/fuiuchi", at).dir(d.lengthSqr() < 1e-4 ? who.getLookAngle() : d.normalize()).scale(Mth.clamp(e.target.getBbHeight() / 1.9F, 0.7F, 2.5F)).send();
        NkSounds.play(level, at, "eiton.kagemogumi.fuiuchi", 1.2F, 1F, 0.03F);
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        return !ctx.caster.isPassenger() && ctx.ground(ctx.caster.position(), 0.6, 2.2) != null;
    }

    private static void sei(LivingEntity who, Holder<Attribute> h, AttributeModifier m, boolean on) {
        AttributeInstance a = who.getAttribute(h);
        if (a == null) return;
        a.removeModifier(m.id());
        if (on) a.addTransientModifier(m);
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Hisomu h = ctx.data(Hisomu.class, Hisomu::new);
        h.life = who.getHealth();
        DETA.remove(who);
        NkAnim.play(who, "kage_shizumu");
        Mobility.root(who, SHIZUMU);
        Mobility.iframes(who, SHIZUMU + 2);
        h.kage = JutsuZone.make(ctx, "eiton/kagemogumi/kage").cylinder(0.8F, 0.4F).life(1_000_000).fade(10).attach(who).place();
        ctx.sound("eiton.kagemogumi.shizumu", 1F, 1F);
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Hisomu h = ctx.data(Hisomu.class);
        LivingEntity who = ctx.caster;
        if (h == null || h.kage == null || ctx.tick < SHIZUMU) return;
        // 傷を受けた・水に落ちた・足場を失った影は、保っていられない
        h.uku = who.isInWater() || who.isInLava() || ctx.ground(who.position(), 0.6, 3.2) == null ? h.uku + 1 : 0;
        if (h.uku > 8 || who.isPassenger() || h.naka && who.getHealth() < h.life - 0.01F) {
            ctx.endToggle();
            return;
        }
        h.life = who.getHealth();
        if (!h.naka) {
            h.naka = true;
            h.kage.setParam(1);
            sei(who, Attributes.MOVEMENT_SPEED, HAYASA, true);
            sei(who, Attributes.STEP_HEIGHT, DAN, true);
            if (who instanceof Player p) p.setForcedPose(Pose.SWIMMING);
        }
        // 状態異常の付け外しで姿が戻されることがあるので、毎回隠し直す
        who.setInvisible(true);
        Melee.bar(who, 3);
        who.resetFallDistance();
        if (ctx.tick % 6 == 0) for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(28), m -> m.getTarget() == who)) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Hisomu h = ctx.data(Hisomu.class);
        LivingEntity who = ctx.caster;
        if (h == null) return;
        sei(who, Attributes.MOVEMENT_SPEED, HAYASA, false);
        sei(who, Attributes.STEP_HEIGHT, DAN, false);
        if (who instanceof Player p) p.setForcedPose(null);
        if (h.naka) who.setInvisible(who.hasEffect(MobEffects.INVISIBILITY));
        if (h.kage != null) h.kage.finish();
        if (!h.naka || !who.isAlive()) return;
        DETA.put(who, ctx.level.getGameTime() + MA);
        NkAnim.stop(who, "kage_shizumu");
        NkAnim.play(who, "kage_deru");
        ctx.fxOn("ukabu").pos(ctx.groundOr(who.position(), 0.6, 3)).dir(ctx.forward()).send();
        ctx.sound("eiton.kagemogumi.ukabu", 1.1F, 1F);
    }
}
