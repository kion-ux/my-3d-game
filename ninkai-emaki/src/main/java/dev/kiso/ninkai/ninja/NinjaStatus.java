package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.core.NkAttachments;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 他人からも見える忍の状態。変化時に周囲のクライアントへ配信される（保存はしない）。
 * サーバーで書き換えたら {@link NinjaLogic#syncStatus} を呼ぶ。同じtickの変更は1つのパケットにまとまる。
 */
public final class NinjaStatus {
    /** 忍モード（術HUD表示・手甲表示・操作切替） */
    public boolean ninjaMode;
    public MoveState move = MoveState.NONE;
    /** オンになっている TOGGLE 術 */
    public final Set<ResourceLocation> toggles = new LinkedHashSet<>();
    /** 現在の術装モード（{@code JutsuMode.id()}）。定義は {@code JutsuModes.byId} で引ける */
    @Nullable public ResourceLocation mode;
    public int modeSlot;
    public int modeAmmo;
    /** 背に負っている得物（秘伝の得物を持っているが、手にはしていない時）。{@code jutsu.hiden.HidenBack} が決める */
    @Nullable public ResourceLocation back;
    /** 背の大筆が含んでいる墨 0〜100 */
    public int backInk;
    /** 手にはしていないが、手元の欄に差している刀や武器の id。{@code item.buki.BukiCarry} が決め、腰と背の鞘に見せる */
    public List<ResourceLocation> carry = List.of();
    /** 羽織っている外套の見た目。0=無し。下位4bit=染め+1、その上=縁の光の系統+1。{@code item.gaitou.Gaitou} が決める */
    public int cloak;

    public static NinjaStatus of(Entity entity) {
        return entity.getData(NkAttachments.STATUS);
    }

    public boolean toggled(ResourceLocation jutsu) {
        return toggles.contains(jutsu);
    }

    /** 何も特別な状態でない（追跡開始時に送る必要がない） */
    public boolean isPlain() {
        return !ninjaMode && move == MoveState.NONE && toggles.isEmpty() && mode == null && back == null && carry.isEmpty() && cloak == 0;
    }
}
