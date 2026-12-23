package dev.kiso.ninkai.jutsu;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 術装モード。大扇を構える・墨鷹に乗る・白磁竜を操るなど、HUDが専用スロットに切り替わり操作が置き換わる状態。
 * 1〜5 / Q / ホイールでスロット選択、左クリック=primary、右クリック=secondary、F=special、X=解除。
 */
public abstract class JutsuMode {
    /**
     * @param langKey 例 {@code mode.ninkai.ohougi.slot1}
     * @param icon    例 {@code textures/jutsu/mode/ohougi_1.png}
     */
    public record Slot(String langKey, ResourceLocation icon) {}

    public abstract ResourceLocation id();

    public abstract List<Slot> slots();

    /** 弾数制のモードなら最大弾数（HUDに n/max と丸印で表示）。0なら無し */
    public int maxAmmo() { return 0; }

    /** 三人称視点へ自動で切り替えるか（騎乗系） */
    public boolean prefersThirdPerson() { return false; }

    public void enter(ServerPlayer player, JutsuContext ctx) {}
    public void tick(ServerPlayer player, int slot, int ticks) {}
    public void slotChanged(ServerPlayer player, int oldSlot, int newSlot) {}
    public void primary(ServerPlayer player, int slot, boolean pressed) {}
    public void secondary(ServerPlayer player, int slot, boolean pressed) {}
    public void special(ServerPlayer player, int slot, boolean pressed) {}
    public void exit(ServerPlayer player) {}
}
