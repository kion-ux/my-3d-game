package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.gen.piece.GroundPiece;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** 装飾中のチャンクに掛かる里の地面。装飾は1チャンク1スレッドなので、スレッドごとに持てばよい */
public final class SiteMask {
    private static final ThreadLocal<GroundPiece[]> CURRENT = new ThreadLocal<>();

    private SiteMask() {}

    public static void enter(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        CURRENT.remove();
        if (!structures.shouldGenerateStructures() || !chunk.hasAnyStructureReferences()) {
            return;
        }
        List<StructureStart> l = structures.startsForStructure(chunk.getPos(), s -> s instanceof SiteStructure);
        if (l.isEmpty()) {
            return;
        }
        java.util.ArrayList<GroundPiece> out = new java.util.ArrayList<>(2);
        for (StructureStart s : l) {
            for (StructurePiece p : s.getPieces()) {
                if (p instanceof GroundPiece g && g.isCloseToChunk(chunk.getPos(), 0)) {
                    out.add(g);
                }
            }
        }
        if (!out.isEmpty()) {
            CURRENT.set(out.toArray(new GroundPiece[0]));
        }
    }

    public static void leave() { CURRENT.remove(); }

    public static boolean blocks(BlockPos p) {
        GroundPiece[] l = CURRENT.get();
        if (l == null) {
            return false;
        }
        for (GroundPiece g : l) {
            if (g.blocks(p)) {
                return true;
            }
        }
        return false;
    }
}
