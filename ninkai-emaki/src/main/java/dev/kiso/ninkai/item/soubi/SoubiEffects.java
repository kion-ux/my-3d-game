package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.core.BodyTraits;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/** 一式を揃えた時の働き（サーバー側）。数は小さく、手触りは大きく */
public final class SoubiEffects {
    static final float QUIET = 0.22F, HIDDEN = 0.68F, BREATH = 0.75F, STEADY = 0.62F;
    static final int PARRY = 2;
    private static final ResourceLocation SET = NkId.of("soubi_set");
    /** 具足の鳴る間 */
    private static final Map<LivingEntity, Long> CLANK = new WeakHashMap<>();

    private SoubiEffects() {}

    static void init() {
        BodyTraits.stamina(e -> SoubiSet.SHINOBI.full(e) ? BREATH : 1F);
        BodyTraits.midare(e -> SoubiSet.KUROGANE.full(e) ? STEADY : 1F);
        BodyTraits.parry(e -> SoubiSet.KUSARI.full(e) ? PARRY : 0F);
        BodyTraits.onDeflect(SoubiEffects::deflected);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PlayLevelSoundEvent.AtPosition.class, SoubiEffects::step);
        bus.addListener(VanillaGameEvent.class, SoubiEffects::tremor);
        bus.addListener(LivingEvent.LivingVisibilityEvent.class, e -> {
            if (SoubiSet.SHINOBI.full(e.getEntity())) e.modifyVisibility(HIDDEN);
        });
        bus.addListener(LivingEquipmentChangeEvent.class, SoubiEffects::changed);
        bus.addListener(EventPriority.LOWEST, LivingDamageEvent.Post.class, SoubiEffects::struck);
        bus.addListener(EventPriority.LOWEST, LivingFallEvent.class, SoubiEffects::landed);
        bus.addListener(JutsuCastEvent.Post.class, e -> {
            if (SoubiSet.JOUNIN.full(e.caster())) Fx.on(e.caster(), "soubi/jinbaori").params(e.jutsu().school().ordinal(), e.jutsu().rank().ordinal()).range(48).send();
        });
    }

    /** 足音を絞る。音は場所だけで届くので、そこに立つ人が忍装束かを見る（クライアントとサーバーの両方で呼ばれる） */
    private static void step(PlayLevelSoundEvent.AtPosition e) {
        if (e.getSound() == null || !e.getSound().value().getLocation().getPath().endsWith(".step")) return;
        Vec3 at = e.getPosition();
        Player p = e.getLevel().getNearestPlayer(at.x, at.y, at.z, 0.7, false);
        if (p != null && SoubiSet.SHINOBI.full(p)) e.setNewVolume(e.getNewVolume() * QUIET);
    }

    /** 足の響きを、響きを聞く者（スカルクなど）へ渡さない */
    private static void tremor(VanillaGameEvent e) {
        if ((e.getVanillaEvent().is(GameEvent.STEP) || e.getVanillaEvent().is(GameEvent.HIT_GROUND)) && e.getCause() instanceof LivingEntity l && SoubiSet.SHINOBI.full(l)) e.setCanceled(true);
    }

    private static void changed(LivingEquipmentChangeEvent e) {
        if (!e.getSlot().isArmor()) return;
        LivingEntity who = e.getEntity();
        put(who, NkAttributes.CHAKRA_COST, SoubiSet.JOUNIN.full(who) ? -0.12 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        put(who, Attributes.KNOCKBACK_RESISTANCE, SoubiSet.KUROGANE.full(who) ? 0.35 : 0, AttributeModifier.Operation.ADD_VALUE);
        put(who, Attributes.SNEAKING_SPEED, SoubiSet.SHINOBI.full(who) ? 0.2 : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void put(LivingEntity who, Holder<Attribute> attribute, double value, AttributeModifier.Operation op) {
        AttributeInstance a = who.getAttribute(attribute);
        if (a == null) return;
        if (value == 0) a.removeModifier(SET);
        else a.addOrUpdateTransientModifier(new AttributeModifier(SET, value, op));
    }

    private static void deflected(LivingEntity who, Vec3 spot) {
        if (!SoubiSet.KUSARI.full(who) || !(who.level() instanceof ServerLevel level)) return;
        Fx.at(level, "soubi/kusari", spot).entity(who).dir(who.getLookAngle()).range(40).send();
        NkSounds.play(level, spot, "soubi.kusari_hajiku", 0.7F, 1F, 0.06F);
    }

    /** 胴丸が受けた: 緒が走り、札が鳴る */
    private static void struck(LivingDamageEvent.Post e) {
        LivingEntity who = e.getEntity();
        if (!(who.level() instanceof ServerLevel level) || e.getNewDamage() <= 0F || !SoubiSet.KUROGANE.full(who) || !ready(who, 7)) return;
        Vec3 from = e.getSource().getSourcePosition(), mid = who.position().add(0, who.getBbHeight() * 0.62, 0);
        if (from == null) return;
        Vec3 to = from.subtract(mid).multiply(1, 0.3, 1);
        to = to.lengthSqr() < 1.0E-4 ? who.getLookAngle() : to.normalize();
        Fx.on(who, "soubi/doumaru").pos(mid.add(to.scale(0.42))).dir(to).scale(Mth.clamp(0.7F + e.getNewDamage() * 0.06F, 0.7F, 1.5F)).range(40).send();
        NkSounds.play(level, mid, "soubi.doumaru_uke", 0.75F, 1F, 0.08F);
    }

    /** 重い着地 */
    private static void landed(LivingFallEvent e) {
        LivingEntity who = e.getEntity();
        if (!(who.level() instanceof ServerLevel level) || e.getDistance() < 2.6F || !SoubiSet.KUROGANE.full(who) || !ready(who, 7)) return;
        Fx.on(who, "soubi/doumaru_ochiru").scale(Mth.clamp(e.getDistance() / 6F, 0.6F, 1.4F)).range(40).send();
        NkSounds.play(level, who.position(), "soubi.doumaru_chakuchi", 0.8F, 1F, 0.06F);
    }

    private static boolean ready(LivingEntity who, int gap) {
        long now = who.level().getGameTime();
        Long last = CLANK.get(who);
        if (last != null && now - last < gap && now >= last) return false;
        CLANK.put(who, now);
        return true;
    }
}
