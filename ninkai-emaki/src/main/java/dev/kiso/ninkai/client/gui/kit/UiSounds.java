package dev.kiso.ninkai.client.gui.kit;

import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** 画面とHUDの音。作品の音 {@code ninkai:ui.*} が用意されていればそれを、無ければバニラの近い音を鳴らす。 */
public enum UiSounds {
    /** 系統や項目へ移る */
    SELECT("ui.select", SoundEvents.UI_LOOM_SELECT_PATTERN, 0.35F, 1.5F),
    /** 決定・ボタン */
    CLICK("ui.click", SoundEvents.UI_STONECUTTER_SELECT_RECIPE, 0.5F, 1.1F),
    /** 頁や巻物を開く */
    OPEN("ui.open", SoundEvents.BOOK_PAGE_TURN, 0.8F, 0.85F),
    CLOSE("ui.close", SoundEvents.BOOK_PAGE_TURN, 0.6F, 1.15F),
    /** 札をめくる */
    TAB("ui.tab", SoundEvents.BOOK_PAGE_TURN, 0.5F, 1.35F),
    /** 印章を捺す（習得・印が灯る） */
    STAMP("ui.stamp", SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.5F, 0.8F),
    /** できない */
    DENY("ui.deny", SoundEvents.VILLAGER_WORK_LEATHERWORKER, 0.35F, 0.6F),
    /** 知らせが届く */
    NOTICE("ui.notice", SoundEvents.BOOK_PUT, 0.7F, 1.2F),
    /** 忍レベル上昇・称号 */
    LEVEL_UP("ui.level_up", SoundEvents.PLAYER_LEVELUP, 0.35F, 0.8F),
    /** 里に入った時の題字 */
    AREA("ui.area", SoundEvents.BELL_RESONATE, 0.3F, 0.7F),
    /** クールダウンが明けた */
    READY("ui.ready", SoundEvents.AMETHYST_BLOCK_CHIME, 0.18F, 1.4F);

    private final ResourceLocation id;
    private final SoundEvent fallback;
    private final float volume, pitch;

    UiSounds(String id, SoundEvent fallback, float volume, float pitch) {
        this.id = NkId.of(id);
        this.fallback = fallback;
        this.volume = volume;
        this.pitch = pitch;
    }

    public void play() {
        play(1F);
    }

    /** @param tone 音程の倍率。印が進むたびに少しずつ上げる、など */
    public void play(float tone) {
        Minecraft mc = Minecraft.getInstance();
        boolean own = mc.getSoundManager().getSoundEvent(id) != null;
        SoundEvent s = own ? SoundEvent.createVariableRangeEvent(id) : fallback;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(s, (own ? 1F : pitch) * tone, own ? 1F : volume));
    }

    @Nullable
    public static UiSounds byId(String id) {
        for (UiSounds s : values()) if (s.id.getPath().equals(id)) return s;
        return null;
    }
}
