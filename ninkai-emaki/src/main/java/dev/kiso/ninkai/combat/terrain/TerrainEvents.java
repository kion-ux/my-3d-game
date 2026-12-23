package dev.kiso.ninkai.combat.terrain;

import dev.kiso.ninkai.combat.CombatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/** 地形変化の台帳と、ゲームの他の仕組みとの橋渡し。 */
public final class TerrainEvents {
    private TerrainEvents() {}

    public static void register(IEventBus bus) {
        bus.addListener(ChunkEvent.Load.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) TempBlocks.chunkLoaded(l, e.getChunk());
        });
        bus.addListener(ChunkEvent.Unload.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) TempBlocks.chunkUnloaded(l, e.getChunk());
        });
        bus.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) {
                TempBlocks.levelUnloaded(l);
                Terrain.clear(l);
            }
        });
        // 術で出した土や石を掘って増やせないようにする
        bus.addListener(BlockDropsEvent.class, e -> {
            if (TempBlocks.isPlaced(e.getLevel(), e.getPos(), e.getState())) e.setCanceled(true);
        });
        bus.addListener(ExplosionEvent.Detonate.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) {
                e.getAffectedBlocks().removeIf(p -> TempBlocks.isPlaced(l, p, l.getBlockState(p)));
            }
        });
        bus.addListener(PistonEvent.Pre.class, e -> {
            if (!(e.getLevel() instanceof ServerLevel l) || e.getStructureHelper() == null || !e.getStructureHelper().resolve()) return;
            for (BlockPos p : e.getStructureHelper().getToPush()) {
                if (TempBlocks.isPlaced(l, p, l.getBlockState(p))) {
                    e.setCanceled(true);
                    return;
                }
            }
        });
    }

    public static void tick(ServerLevel level) {
        Terrain.tick(level, CombatConfig.terrainBudget());
        TempBlocks.tick(level, CombatConfig.terrainBudget());
    }
}
