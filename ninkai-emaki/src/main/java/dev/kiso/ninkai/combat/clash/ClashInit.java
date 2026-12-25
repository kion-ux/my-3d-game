package dev.kiso.ninkai.combat.clash;

import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.jutsu.School;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 弾き合いの登録 */
public final class ClashInit {
    private ClashInit() {}

    public static void init(IEventBus modBus, IEventBus bus) {
        Midare.ATTACHMENTS.register(modBus);
        Mokujin.register(modBus);
        bus.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) Midare.tick(level);
        });
        bus.addListener(EntityJoinLevelEvent.class, ExchangeMobs::join);
        bus.addListener(EntityLeaveLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide && e.getEntity() instanceof LivingEntity l) ExchangeBrain.forget(l);
        });
        bus.addListener(HitEvent.Post.class, ClashInit::hit);
        bus.addListener(LivingDamageEvent.Post.class, ClashInit::vanilla);
    }

    /** 術や打撃がまともに当たった */
    private static void hit(HitEvent.Post e) {
        if (!e.result.landed() || e.result.killed() || e.hit.style() == Hit.Style.NONE || !(attacker(e.hit) instanceof LivingEntity foe)) return;
        boolean melee = e.hit.direct() == null && (e.hit.jutsu() == null || e.hit.school() == School.TAIJUTSU);
        Clash.landed(e.target, foe, melee ? 1F : Mth.clamp(e.result.dealt() / 12F, 0.2F, 1F));
    }

    private static net.minecraft.world.entity.Entity attacker(Hit h) {
        return h.attacker;
    }

    /** バニラの攻撃がまともに当たった */
    private static void vanilla(LivingDamageEvent.Post e) {
        if (e.getSource() instanceof NkDamage.Source || e.getNewDamage() <= 0 || !(e.getSource().getEntity() instanceof LivingEntity foe) || e.getSource().getDirectEntity() != foe) return;
        if (e.getEntity() instanceof net.minecraft.world.entity.player.Player || ExchangeBrain.get(e.getEntity()) != null) Clash.landed(e.getEntity(), foe, 1F);
    }
}
