package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.Tags;

/** ボス判定。{@code ninkai:bosses} か {@code c:bosses} タグ、または {@link Marker} を実装した実体。 */
public final class Boss {
    public interface Marker {}

    /** 段を持つボス。決め手（構えを崩しての止め）は、体力ではなくこの段をひとつ奪う */
    public interface Phased {
        /** 今の段を終わらせる。最後の段なら倒れる。奪えない時（変わり目など）は false を返せば、体力の四割の傷になる */
        boolean breakPhase(net.minecraft.world.entity.LivingEntity by);
    }

    public static final TagKey<EntityType<?>> TAG = TagKey.create(Registries.ENTITY_TYPE, NkId.of("bosses"));

    private Boss() {}

    public static boolean is(Entity e) {
        return e instanceof Marker || e.getType().is(TAG) || e.getType().is(Tags.EntityTypes.BOSSES);
    }
}
