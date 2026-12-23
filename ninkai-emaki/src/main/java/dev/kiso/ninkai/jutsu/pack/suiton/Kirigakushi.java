package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 水遁・霧隠れ: 半径14の濃霧。敵は術者と仲間を見失い、最後に見た所をさまよう。間合いに入れば気づかれる。
 * 霧の中から、こちらに気づいていない相手を討つと「霧討ち」になり威力が増す。霧は敵を濡らすので雷もよく通る。
 */
public final class Kirigakushi extends Jutsu {
    public static final float RADIUS = 14;
    private static final double NOTICE = 3.2;
    private static final float AMBUSH = 1.5F;
    /** いま立ちこめている霧（サーバー側だけ） */
    private static final List<JutsuZone> MISTS = new ArrayList<>();

    public Kirigakushi(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, Kirigakushi::blind);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Kirigakushi::ambush);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 g = ctx.ground(ctx.caster.position(), 1, 3), at = g == null ? ctx.caster.position() : g;
        MISTS.removeIf(z -> z.isRemoved() || z.owner() == ctx.caster);
        JutsuZone z = JutsuZone.make(ctx, "suiton/kirigakushi/mist").cylinder(RADIUS, 7).grow(0.12F, 16).life(200).fade(36).onTick(Kirigakushi::tick).place(at.subtract(0, 0.5, 0));
        MISTS.add(z);
        ctx.sound("suiton.kirigakushi.cast", 1.3F, 1F);
    }

    private static void tick(JutsuZone z) {
        LivingEntity who = z.owner();
        if (z.ending() || who == null) return;
        boolean wet = z.tickCount % 20 == 10;
        for (LivingEntity t : z.inside()) {
            if (wet) NkEffects.apply(t, NkEffects.WET, 60, who);
            if (z.tickCount % 5 == 0 && t instanceof Mob m) lose(m);
        }
    }

    /** 見失わせる。最後に見た所へは歩いていく */
    private static void lose(Mob m) {
        LivingEntity t = m.getTarget();
        if (t == null || !hidden(m, t)) return;
        Vec3 last = t.position();
        m.setTarget(null);
        m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        m.setAggressive(false);
        m.getNavigation().moveTo(last.x + m.getRandom().nextGaussian() * 2.5, last.y, last.z + m.getRandom().nextGaussian() * 2.5, 0.8);
    }

    /** seer から t が霧で見えないか */
    private static boolean hidden(LivingEntity seer, LivingEntity t) {
        for (JutsuZone z : MISTS) {
            LivingEntity who = z.owner();
            if (z.isRemoved() || z.ending() || who == null || z.level() != t.level() || !z.contains(Targets.center(t))) continue;
            if (who != t && !Allies.isAlly(who, t) || who == seer || Allies.isAlly(who, seer)) continue;
            // 頭目は気配で追ってくる。間合いは広めに取る
            return seer.distanceTo(t) > NOTICE * (Boss.is(seer) ? 2.4 : 1);
        }
        return false;
    }

    private static void blind(LivingChangeTargetEvent e) {
        if (MISTS.isEmpty() || e.getEntity().level().isClientSide) return;
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t != null && hidden(e.getEntity(), t)) e.setNewAboutToBeSetTarget(null);
    }

    private static void ambush(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        if (MISTS.isEmpty() || v.level().isClientSide || !(e.getSource().getEntity() instanceof LivingEntity who) || who == v) return;
        for (JutsuZone z : MISTS) {
            if (z.isRemoved() || z.ending() || z.owner() != who || z.level() != v.level() || !z.contains(Targets.center(who)) || !z.contains(Targets.center(v))) continue;
            boolean unaware = v instanceof Mob m ? m.getTarget() != who : v.getLookAngle().dot(who.position().subtract(v.position()).normalize()) < 0.2;
            if (!unaware || e.getAmount() < 1) return;
            e.setAmount(e.getAmount() * AMBUSH);
            Vec3 at = Targets.center(v), dir = at.subtract(who.getEyePosition()).normalize();
            Fx.at((net.minecraft.server.level.ServerLevel) v.level(), "suiton/kirigakushi/ambush", at).dir(dir).scale(Math.max(0.7F, v.getBbHeight() / 1.8F)).send();
            NkSounds.play(v.level(), at, "suiton.kirigakushi.ambush", 1.2F, 0.95F + v.getRandom().nextFloat() * 0.1F);
            return;
        }
    }
}
