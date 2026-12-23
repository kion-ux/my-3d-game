package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * 五行の属性。相剋は 水→火→雷→風→土→水（矢印の先へ +20%、逆向きは -10%）。
 * 派生系統は親で数える（氷=水、熔=火、木=風、砂=土）。
 */
public enum Element {
    NONE, FIRE, WIND, LIGHTNING, EARTH, WATER;

    /** 自作モブなどが自分の属性を名乗るための口 */
    public interface Holder {
        Element combatElement();
    }

    private static final List<Function<LivingEntity, Element>> PROVIDERS = new CopyOnWriteArrayList<>();
    /** データパックで属性を足せるタグ {@code ninkai:element/<fire|wind|lightning|earth|water>} */
    private final TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, NkId.of("element/" + name().toLowerCase(java.util.Locale.ROOT)));

    /** 一時的に属性が付く術（雷鎧・灼岩鎧など）が登録する。null か NONE を返せば次の判定へ進む */
    public static void provide(Function<LivingEntity, Element> provider) {
        PROVIDERS.add(provider);
    }

    public static Element of(@Nullable School school) {
        if (school == null) return NONE;
        return switch (school) {
            case KATON, YOTON -> FIRE;
            case FUTON, MOKUTON -> WIND;
            case RAITON -> LIGHTNING;
            case DOTON, SATON -> EARTH;
            case SUITON, HYOTON -> WATER;
            default -> NONE;
        };
    }

    public static Element of(LivingEntity entity) {
        for (Function<LivingEntity, Element> p : PROVIDERS) {
            Element e = p.apply(entity);
            if (e != null && e != NONE) return e;
        }
        if (entity instanceof Holder h) return h.combatElement();
        for (Element e : values()) {
            if (e != NONE && entity.getType().is(e.tag)) return e;
        }
        return NONE;
    }

    /** この属性が打ち勝つ相手 */
    public Element beats() {
        return switch (this) {
            case WATER -> FIRE;
            case FIRE -> LIGHTNING;
            case LIGHTNING -> WIND;
            case WIND -> EARTH;
            case EARTH -> WATER;
            case NONE -> NONE;
        };
    }

    /** 攻め手がこの属性のときの倍率 */
    public float against(Element target) {
        if (this == NONE || target == NONE || this == target) return 1F;
        if (beats() == target) return 1.2F;
        return target.beats() == this ? 0.9F : 1F;
    }
}
