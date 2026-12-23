package dev.kiso.ninkai.combat.terrain;

import dev.kiso.ninkai.util.NkId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;

/**
 * 地形変化から守る場所の登録口。里・町・ボスの間などを作る担当が使う。
 * <pre>{@code TerrainGuard.protect((level, pos, actor) -> Villages.at(level, pos) != null);}</pre>
 */
public final class TerrainGuard {
    @FunctionalInterface
    public interface Rule {
        /** true なら、その場所は術で変わらない。actor は術者（いなければ null） */
        boolean isProtected(ServerLevel level, BlockPos pos, @Nullable Entity actor);
    }

    /** 術で決して壊れないブロック */
    public static final TagKey<Block> UNBREAKABLE = TagKey.create(Registries.BLOCK, NkId.of("terrain_protected"));
    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();

    private TerrainGuard() {}

    public static void protect(Rule rule) {
        RULES.add(rule);
    }

    public static boolean isProtected(ServerLevel level, BlockPos pos, @Nullable Entity actor) {
        if (actor instanceof Player p && (!p.mayBuild() || !level.mayInteract(p, pos))) return true;
        for (Rule r : RULES) if (r.isProtected(level, pos, actor)) return true;
        return false;
    }
}
