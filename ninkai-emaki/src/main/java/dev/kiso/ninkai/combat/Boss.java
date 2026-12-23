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

    public static final TagKey<EntityType<?>> TAG = TagKey.create(Registries.ENTITY_TYPE, NkId.of("bosses"));

    private Boss() {}

    public static boolean is(Entity e) {
        return e instanceof Marker || e.getType().is(TAG) || e.getType().is(Tags.EntityTypes.BOSSES);
    }
}
