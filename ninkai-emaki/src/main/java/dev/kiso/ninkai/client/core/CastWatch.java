package dev.kiso.ninkai.client.core;

import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;

/**
 * 詠唱の「変わり目」をクライアントで知らせる。毎tick CastState を見張らなくても、印の音・手元の漢字・アニメの切替を書ける。
 * 本人だけでなく、見えている全員（NPC を含む）について呼ばれる。
 */
public interface CastWatch {
    /** 新しい印に入った。index は 0 始まり。自動でも手動でも同じ */
    default void sign(LivingEntity who, CastState state, HandSign sign, int index) {}

    /** 段階が変わった。詠唱が終わった・消えた時は now=NONE。broken=攻撃などで崩れた */
    default void phase(LivingEntity who, CastState state, CastState.Phase before, CastState.Phase now, @Nullable Jutsu jutsu, boolean broken) {}

    List<CastWatch> ALL = new CopyOnWriteArrayList<>();

    static void register(CastWatch watch) {
        ALL.add(watch);
    }
}
