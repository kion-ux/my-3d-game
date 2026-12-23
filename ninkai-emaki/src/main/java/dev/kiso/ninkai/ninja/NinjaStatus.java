package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.core.NkAttachments;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 他人からも見える忍の状態。変化時に周囲のクライアントへ配信される（保存はしない）。 */
public final class NinjaStatus {
    /** 忍モード（術HUD表示・手甲表示・操作切替） */
    public boolean ninjaMode;
    public MoveState move = MoveState.NONE;
    /** オンになっている TOGGLE 術 */
    public final Set<ResourceLocation> toggles = new LinkedHashSet<>();
    /** 現在の術装モード */
    @Nullable public ResourceLocation mode;
    public int modeSlot;
    public int modeAmmo;

    public static NinjaStatus of(Entity entity) {
        return entity.getData(NkAttachments.STATUS);
    }

    public boolean toggled(ResourceLocation jutsu) {
        return toggles.contains(jutsu);
    }
}
