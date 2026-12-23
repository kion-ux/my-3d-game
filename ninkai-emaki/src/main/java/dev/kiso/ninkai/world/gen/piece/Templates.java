package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.mixin.world.StructureTemplateAccessor;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** 雛形の中身を、複製せずに読む */
final class Templates {
    private Templates() {}

    static List<StructureTemplate.StructureBlockInfo> blocks(StructureTemplate t) {
        List<StructureTemplate.Palette> l = ((StructureTemplateAccessor) t).ninkai$palettes();
        return l.isEmpty() ? List.of() : l.getFirst().blocks();
    }
}
