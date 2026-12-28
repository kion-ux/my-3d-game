package dev.kiso.ninkai.world;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * 構造物の「ここに人を立たせる」目印の受け口。NPC担当が {@link #register} で実装を足す(それまでは何もしない)。
 *
 * <p><b>生成スレッドから呼ばれる。</b> {@code level} は生成中のチャンクなので、エンティティは
 * {@code level.addFreshEntityWithPassengers} で足し、他のチャンクや ServerLevel の状態には触らないこと。
 */
@FunctionalInterface
public interface NpcSpawner {
    /**
     * @param role       役(shopkeeper, innkeeper, villager, guard, satoosa …)。設計図の npc(role=…)
     * @param pos        足元のブロック座標
     * @param facing     向き(回転済み)
     * @param data       目印に書かれた残りの値(name, school, level など)
     * @param building   建物のID
     * @param settlement 集落の定義のID
     */
    record Spot(String role, BlockPos pos, Direction facing, Map<String, String> data, ResourceLocation building, ResourceLocation settlement) {
        private static final String[] VILLAGES = {"homura", "mio", "hayate", "ikazuchi", "iwao", "yamazato"};

        /** どこの里の者として立つか。五つの隠れ里と、山里の村々 {@code yamazato}（設計図は {@code mura/…}）。どこでもなければ空 */
        public String village() {
            for (String v : VILLAGES) {
                if (settlement.getPath().contains(v) || building.getPath().startsWith(v + "/")) {
                    return v;
                }
            }
            return building.getPath().startsWith("mura/") ? "yamazato" : "";
        }
    }

    /** 担当する役なら立たせて true */
    boolean spawn(ServerLevelAccessor level, Spot spot);

    List<NpcSpawner> ALL = new CopyOnWriteArrayList<>();

    static void register(NpcSpawner s) { ALL.add(s); }

    static void dispatch(ServerLevelAccessor level, Spot spot) {
        for (NpcSpawner s : ALL) {
            if (s.spawn(level, spot)) {
                return;
            }
        }
    }
}
