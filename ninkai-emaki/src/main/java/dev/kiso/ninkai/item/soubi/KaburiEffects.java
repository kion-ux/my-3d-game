package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 面と笠の、ひとつずつの小さな力（サーバー側）。面は頭の横へ上げている間も効く */
final class KaburiEffects {
    private static final ResourceLocation ID = NkId.of("kaburi");
    static final float ONI = 1.15F, TENGU = 0.6F, HYOTTOKO = 0.7F, HACHI = 0.7F, AMI = 0.85F, ZUKIN = 0.88F;
    private static final double OKINA = 0.4, SANDO = 0.08, PLATE = 2;
    /** 笠で歩く間に戻るスタミナ（毎 tick） */
    private static final float SANDO_BREATH = 0.12F;

    private static final class State {
        Vec3 last = Vec3.ZERO;
        int still, caw;
    }

    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();

    private KaburiEffects() {}

    static void init() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) tick(p);
        });
        bus.addListener(LivingIncomingDamageEvent.class, KaburiEffects::damage);
        bus.addListener(LivingFallEvent.class, e -> {
            if (Kaburi.wearing(e.getEntity(), SoubiItems.TENGU_MEN)) e.setDamageMultiplier(e.getDamageMultiplier() * TENGU);
        });
        bus.addListener(LivingEvent.LivingVisibilityEvent.class, e -> {
            if (Kaburi.wearing(e.getEntity(), SoubiItems.AMIGASA)) e.modifyVisibility(AMI);
            if (Kaburi.wearing(e.getEntity(), SoubiItems.YAMAOKA_ZUKIN)) e.modifyVisibility(ZUKIN);
        });
        bus.addListener(LivingEquipmentChangeEvent.class, e -> {
            if (e.getSlot() == EquipmentSlot.HEAD) changed(e.getEntity());
        });
    }

    /** 着け替えた時に、体の属性を合わせる */
    static void changed(LivingEntity who) {
        put(who, Attributes.ARMOR, Kaburi.wearing(who, SoubiItems.HACHIGANE) ? PLATE : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void put(LivingEntity who, Holder<Attribute> attribute, double value, AttributeModifier.Operation op) {
        AttributeInstance a = who.getAttribute(attribute);
        if (a == null) return;
        if (value == 0) a.removeModifier(ID);
        else if (!a.hasModifier(ID)) a.addTransientModifier(new AttributeModifier(ID, value, op));
    }

    private static void damage(LivingIncomingDamageEvent e) {
        LivingEntity who = e.getEntity();
        var src = e.getSource();
        if (src.is(DamageTypeTags.IS_FIRE) && Kaburi.wearing(who, SoubiItems.HYOTTOKO_MEN)) e.setAmount(e.getAmount() * HYOTTOKO);
        if (src.is(DamageTypeTags.IS_PROJECTILE) && Kaburi.wearing(who, SoubiItems.HACHIGANE)) {
            e.setAmount(e.getAmount() * HACHI);
            if (who.level() instanceof ServerLevel level && src.getSourcePosition() != null) {
                Vec3 eye = who.getEyePosition(), to = src.getSourcePosition().subtract(eye);
                to = to.lengthSqr() < 1.0E-4 ? who.getLookAngle() : to.normalize();
                Fx.on(who, "soubi/hachigane").pos(eye.add(to.scale(0.4))).dir(to).range(32).send();
                NkSounds.play(level, eye, "soubi.hachigane_hajiku", 0.7F, 1F, 0.06F);
            }
        }
        // 鬼面: 手負いほど、直に打つ手が重くなる
        if (src.getEntity() instanceof LivingEntity by && src.getDirectEntity() == by && by.getHealth() <= by.getMaxHealth() * 0.5F && Kaburi.wearing(by, SoubiItems.ONI_MEN)) e.setAmount(e.getAmount() * ONI);
    }

    private static void tick(ServerPlayer p) {
        if (p.isSpectator() || !p.isAlive()) return;
        State s = STATES.computeIfAbsent(p, k -> new State());
        Vec3 at = p.position();
        double go = at.subtract(s.last).horizontalDistance();
        s.still = go < 0.01 && Math.abs(at.y - s.last.y) < 0.01 ? s.still + 1 : 0;
        s.last = at;
        // 翁面: 二呼吸じっとしていると、気の巡りが良くなる
        put(p, NkAttributes.CHAKRA_REGEN, s.still > 30 && Kaburi.wearing(p, SoubiItems.OKINA_MEN) ? OKINA : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // 三度笠: 歩く旅は速く、疲れない
        boolean walk = Kaburi.wearing(p, SoubiItems.SANDOGASA) && !p.isSprinting();
        put(p, Attributes.MOVEMENT_SPEED, walk ? SANDO : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (walk && go > 0.05 && p.onGround()) NinjaLogic.addStamina(p, SANDO_BREATH);
        // 火男面: 移った火は、ふうと吹いて早く消す
        if (p.getRemainingFireTicks() > 0 && Kaburi.wearing(p, SoubiItems.HYOTTOKO_MEN) && !p.isInLava() && p.level().getBlockStatesIfLoaded(p.getBoundingBox().deflate(0.001)).noneMatch(b -> b.is(BlockTags.FIRE))) {
            p.setRemainingFireTicks(p.getRemainingFireTicks() - 2);
            if (p.getRemainingFireTicks() <= 0) {
                p.clearFire();
                Fx.on(p, "soubi/hyottoko").range(32).send();
                NkSounds.play(p.level(), p.getEyePosition(), "soubi.hyottoko_fuku", 0.8F, 1F, 0.06F);
            }
        }
        if (s.caw > 0) s.caw--;
        else if ((p.tickCount & 7) == 0 && Kaburi.wearing(p, SoubiItems.KARASU_MEN)) warn(p, s);
    }

    /** 烏面: 見えない所から狙う者がいると、烏が一声鳴く（本人にだけ聞こえる） */
    private static void warn(ServerPlayer p, State s) {
        Vec3 look = p.getViewVector(1F).multiply(1, 0, 1).normalize();
        Mob near = null;
        double best = 14 * 14;
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14, 6, 14), m -> m.isAlive() && m.getTarget() == p)) {
            Vec3 to = m.position().subtract(p.position()).multiply(1, 0, 1);
            double d = to.lengthSqr();
            if (d >= best || to.normalize().dot(look) > 0.2) continue;
            best = d;
            near = m;
        }
        if (near == null) return;
        s.caw = 160;
        Vec3 to = near.position().subtract(p.position()).multiply(1, 0, 1).normalize();
        Fx.on(p, "soubi/karasu").pos(p.getEyePosition().add(to.scale(1.1))).dir(to).sendTo(p);
        Vec3 from = p.getEyePosition().add(to.scale(4));
        p.connection.send(new ClientboundSoundPacket(Holder.direct(NkSounds.of("soubi.karasu_naku")), SoundSource.PLAYERS, from.x, from.y, from.z, 0.9F, 1F, p.getRandom().nextLong()));
    }
}
