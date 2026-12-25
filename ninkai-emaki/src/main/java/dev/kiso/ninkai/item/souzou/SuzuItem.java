package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 活殺の鈴。鳴らせば自分と近くの味方が癒え、しゃがんで鳴らせばまわりの敵が墨の煙に還る */
public final class SuzuItem extends SouzouItem {
    private static final double HEAL = 12, BANISH = 32;
    /** 鈴の輪が広がる速さ(ブロック/tick)。遠い敵ほど遅れて消える */
    public static final double SPEED = 2.2;
    /** 振り下ろして鳴るまで */
    private static final int RING = 4;

    private record Doomed(Mob mob, long at) {}

    private static final List<Doomed> DOOMED = new ArrayList<>();

    public SuzuItem(Properties p) {
        super(p);
    }

    @Override
    protected int wait(Player p) {
        return 20;
    }

    @Override
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {
        NkAnim.play(p, sneak ? "suzu_harau" : "suzu_narasu");
        NkSounds.play(p, sneak ? "souzou.suzu_satsu" : "souzou.suzu_katsu", 1F, 1F);
        Fx.on(p, sneak ? "souzou/suzu_satsu" : "souzou/suzu_katsu").range(64).send();
        if (sneak) {
            long now = p.serverLevel().getGameTime();
            int n = 0;
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(BANISH), m -> m instanceof Enemy && m.isAlive() && m.distanceTo(p) <= BANISH)) {
                m.setNoAi(true);
                DOOMED.add(new Doomed(m, now + RING + (long) (m.distanceTo(p) / SPEED)));
                n++;
            }
            p.displayClientMessage(Component.translatable(n > 0 ? "message.ninkai.souzou.suzu_satsu" : "message.ninkai.souzou.suzu_none", n), true);
            return;
        }
        int n = 0;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(HEAL), e -> e.isAlive() && !(e instanceof Enemy) && !(e instanceof KeikoDummy) && (e == p || Allies.canHelp(p, e)))) {
            heal(e);
            Fx.on(e, "souzou/iyasu").params((float) Math.min(8, e.distanceTo(p) / SPEED * 2)).range(48).send();
            if (e != p) n++;
        }
        p.displayClientMessage(Component.translatable(n > 0 ? "message.ninkai.souzou.suzu_katsu" : "message.ninkai.souzou.suzu_self", n), true);
    }

    private static void heal(LivingEntity e) {
        e.setHealth(e.getMaxHealth());
        e.clearFire();
        e.setTicksFrozen(0);
        e.setAirSupply(e.getMaxAirSupply());
        for (MobEffectInstance i : List.copyOf(e.getActiveEffects())) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) e.removeEffect(i.getEffect());
        if (!(e instanceof ServerPlayer p)) return;
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20F);
        NinjaData d = NinjaData.of(p);
        NinjaLogic.addChakra(p, d.maxChakra());
        NinjaLogic.addStamina(p, d.maxStamina());
    }

    static void tick() {
        if (DOOMED.isEmpty()) return;
        DOOMED.removeIf(d -> {
            if (d.mob.isRemoved()) return true;
            long left = d.at - d.mob.level().getGameTime();
            if (left == 1) {
                Fx.on(d.mob, "souzou/kaeru").params(d.mob.getBbWidth(), d.mob.getBbHeight()).range(64).send();
                NkSounds.play(d.mob, "souzou.suzu_kieru", 0.7F, 0.9F + d.mob.getRandom().nextFloat() * 0.2F);
            }
            if (left > -1) return false;
            d.mob.discard();
            return true;
        });
    }

    static void reset() {
        DOOMED.clear();
    }
}
