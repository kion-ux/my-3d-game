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
        wield(MeleeStyles.SWORD, "sword", 4.4F).rest("sword_osame", "sword_run_osame");
        wield(MeleeStyles.KUNAI, "tanto", 0F);
        wield(MeleeStyles.HEAVY, "oomono", 4.4F);
        wield(MeleeStyles.SPEAR, "yari", 7F).slide(Items.TRIDENT, 5F);
        // 腰の鞘。刀を手にしている間だけ帯びる
        NkWearables.provide((e, out) -> {
            if (e.tickCount % 40 == 0) { // TMP
                org.joml.Matrix4f h = new org.joml.Matrix4f(), f = new org.joml.Matrix4f(), g = new org.joml.Matrix4f();
                if (dev.kiso.ninkai.client.model.BoneSources.matrix(e, "hips", 1F, h) && dev.kiso.ninkai.client.model.BoneSources.matrix(e, "forearm_r", 1F, f) && dev.kiso.ninkai.client.model.BoneSources.matrix(e, "hand_r", 1F, g)) {
                    org.joml.Vector3f a = f.transformDirection(new org.joml.Vector3f(0, -1.8F, 0)).add(g.transformPosition(new org.joml.Vector3f())), d = g.transformDirection(new org.joml.Vector3f(0, 0, -1)), u = g.transformDirection(new org.joml.Vector3f(0, 1, 0));
                    h.invert();
                    dev.kiso.ninkai.Ninkai.LOG.info("SAYA {} {} {} {}", e.tickCount, h.transformPosition(a), h.transformDirection(d), h.transformDirection(u));
                }
            }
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
