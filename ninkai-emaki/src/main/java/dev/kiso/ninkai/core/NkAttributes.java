package dev.kiso.ninkai.core;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 忍の能力をバニラの属性として公開する。装備・状態異常・NPCは普通の属性補正として書くだけで術へ効く
 * （道具の説明文にも自動で出る）。すべての LivingEntity が持ち、クライアントへ同期される。
 */
public final class NkAttributes {
    public static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, Ninkai.MOD_ID);

    /** 術の威力の倍率（基準1） */
    public static final DeferredHolder<Attribute, Attribute> JUTSU_POWER = register("jutsu_power", 1.0, 0.0, 100.0, true);
    /** 印を結ぶ速さの倍率（基準1） */
    public static final DeferredHolder<Attribute, Attribute> SIGN_SPEED = register("sign_speed", 1.0, 0.1, 10.0, true);
    /** 消費チャクラの倍率（基準1。小さいほど良い） */
    public static final DeferredHolder<Attribute, Attribute> CHAKRA_COST = register("chakra_cost", 1.0, 0.0, 10.0, false);
    /** 最大チャクラへの加算（基準0） */
    public static final DeferredHolder<Attribute, Attribute> MAX_CHAKRA = register("max_chakra", 0.0, -1000.0, 10000.0, true);
    /** チャクラの自然回復の倍率（基準1） */
    public static final DeferredHolder<Attribute, Attribute> CHAKRA_REGEN = register("chakra_regen", 1.0, 0.0, 100.0, true);

    private NkAttributes() {}

    private static DeferredHolder<Attribute, Attribute> register(String name, double base, double min, double max, boolean higherIsBetter) {
        return ATTRIBUTES.register(name, () -> new RangedAttribute("attribute.name.ninkai." + name, base, min, max).setSyncable(true)
            .setSentiment(higherIsBetter ? Attribute.Sentiment.POSITIVE : Attribute.Sentiment.NEGATIVE));
    }

    static void addToAll(EntityAttributeModificationEvent e) {
        for (EntityType<? extends LivingEntity> type : e.getTypes()) {
            for (DeferredHolder<Attribute, ? extends Attribute> a : ATTRIBUTES.getEntries()) {
                e.add(type, a);
            }
        }
    }

    public static double value(LivingEntity who, Holder<Attribute> attribute, double fallback) {
        AttributeInstance a = who.getAttribute(attribute);
        return a == null ? fallback : a.getValue();
    }
}
