package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.world.chikei.ChikeiInit;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.WorldTypeEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** 世界を作る画面: 「忍びの国」をはじめから選んでおき、ボタンに一行の説明を添える */
final class WorldChoice {
    private static final Set<CreateWorldScreen> SEEN = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Component ABOUT = Component.translatable("generator.ninkai.shinobi_no_kuni.about");

    private WorldChoice() {}

    static void open(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof CreateWorldScreen s) || !SEEN.add(s) || !WorldConfig.PRESELECT.get()) return;
        WorldCreationUiState ui = s.getUiState();
        // 種が入っているのは「今ある世界を作り直す」時なので、触らない
        if (!ui.getSeed().isEmpty() || ui.getWorldType().preset() == null || !ui.getWorldType().preset().is(WorldPresets.NORMAL)) return;
        for (WorldTypeEntry t : ui.getNormalPresetList()) if (ours(t)) ui.setWorldType(t);
    }

    static void draw(ScreenEvent.Render.Pre e) {
        if (!(e.getScreen() instanceof CreateWorldScreen s)) return;
        for (GuiEventListener c : s.children()) {
            if (c instanceof CycleButton<?> b && b.getValue() instanceof WorldTypeEntry t) {
                if (ours(t) == (b.getTooltip() == null)) b.setTooltip(ours(t) ? Tooltip.create(ABOUT) : null);
            }
        }
    }

    private static boolean ours(WorldTypeEntry t) {
        return t.preset() != null && t.preset().is(ChikeiInit.PRESET);
    }
}
