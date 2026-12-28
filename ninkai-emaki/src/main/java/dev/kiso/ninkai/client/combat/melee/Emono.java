package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/** 組み込みの得物の型（刀・短刀・大物・長柄）の、構えと身なり。型ごとの構えは忍モードの間だけ */
public final class Emono {
    private Emono() {}

    public static void register() {
        wield(MeleeStyles.SWORD, "sword", 4.4F).swell(1.12F).overhead().rest("sword_osame", "sword_run_osame");
        wield(MeleeStyles.KUNAI, "tanto", 0F);
        wield(MeleeStyles.HEAVY, "oomono", 4.4F).swell(1.2F);
        wield(MeleeStyles.SPEAR, "yari", 7F).slide(Items.TRIDENT, 5F);
        // 腰の鞘。刀を手にしている間だけ帯びる
        NkWearables.provide((e, out) -> {
            if (e instanceof Player && NinjaStatus.of(e).ninjaMode && MeleeStyles.of(e.getMainHandItem()) == MeleeStyles.SWORD) out.add(e.getMainArm() == HumanoidArm.LEFT ? "wear/saya_l" : "wear/saya");
        });
    }

    /** @param grip 柄の上で反対の手が握る所までの距離(px)。0=片手 */
    private static Wield wield(MeleeStyle style, String clips, float grip) {
        Wield w = new Wield(s -> MeleeStyles.of(s) == style).stance(clips + "_kamae").run(clips + "_run").grip(grip).ninja();
        Wield.register(w);
        return w;
    }
}
