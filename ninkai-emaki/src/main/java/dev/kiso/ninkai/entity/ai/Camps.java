package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.world.NpcSpawner;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * 野営・砦の目印に人を立たせる。設計図には {@code c.npc(x, y, z, "camp_grunt", faction="kikoku", level="8", post="fire")} のように書く。
 * <ul>
 * <li>役: {@code camp_grunt} 並の兵 / {@code camp_caster} 術者・弓手 / {@code camp_scout} 影走り・弓手 / {@code camp_brute} 剛力・金棒 / {@code camp_captain} 頭。
 *     エンティティの名（{@code kokujou_kage} など）をそのまま書いてもよい</li>
 * <li>faction: kokujou / kikoku。書かなければ集落と建物の名から決める</li>
 * <li>level: 数。書かなければ職能の幅から選ぶ。post: fire / watch / patrol / sleep。書かなければ気まぐれ</li>
 * </ul>
 */
public final class Camps {
    private Camps() {}

    public static boolean spawn(ServerLevelAccessor world, NpcSpawner.Spot spot) {
        String f = spot.data().getOrDefault("faction", spot.settlement().getPath().contains("kikoku") || spot.building().getPath().contains("kikoku") ? "kikoku" : "kokujou");
        boolean oni = f.equals("kikoku");
        RandomSource r = world.getRandom();
        EntityType<Shinobi> type = switch (spot.role()) {
            case "camp_grunt" -> oni ? EntityInit.KIKOKU_YATOU.get() : EntityInit.KOKUJOU_SHITAPPA.get();
            case "camp_caster" -> oni ? EntityInit.KIKOKU_YUMI.get() : EntityInit.KOKUJOU_JUTSUSHI.get();
            case "camp_scout" -> oni ? EntityInit.KIKOKU_YUMI.get() : EntityInit.KOKUJOU_KAGE.get();
            case "camp_brute" -> oni ? EntityInit.KIKOKU_KANABOU.get() : EntityInit.KOKUJOU_GOURIKI.get();
            case "camp_captain" -> oni ? EntityInit.KIKOKU_TAISHOU.get() : EntityInit.KOKUJOU_KUMIGASHIRA.get();
            default -> EntityInit.byName(spot.role());
        };
        if (type == null) return false;
        Shinobi s = type.create(world.getLevel());
        if (s == null) return false;
        var p = spot.pos();
        s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, spot.facing().toYRot(), 0F);
        s.yBodyRot = s.getYRot();
        s.setYHeadRot(s.getYRot());
        s.finalizeSpawn(world, world.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
        String lv = spot.data().get("level");
        if (lv != null) {
            try {
                s.setShinobiLevel(Mth.clamp(Integer.parseInt(lv.trim()) + r.nextInt(3) - 1, 1, 100));
            } catch (NumberFormatException e) {
                // 数でなければ職能の幅のまま
            }
        }
        s.station(p, spot.data().getOrDefault("post", ""));
        world.addFreshEntityWithPassengers(s);
        return true;
    }
}
