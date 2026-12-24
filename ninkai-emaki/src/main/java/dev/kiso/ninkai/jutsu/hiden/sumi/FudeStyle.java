package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.item.hiden.HidenItems;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** 大筆の構え。大きく払い、返し、墨の王冠を跳ね上げて叩き伏せる。墨があるうちは重く、締めの飛沫が目を塞ぐ */
public final class FudeStyle {
    public static final String ID = "sumizome/fude";
    /** 払い1回・叩き伏せ1回で減る墨 */
    private static final int SWEEP = 3, SLAM = 8;

    private FudeStyle() {}

    public static void init() {
        MeleeStyles.register(MeleeStyle.of(ID).item(HidenItems.OOFUDE).timing(MeleeStyle.Timing.HEAVY)
            .ground(MeleeMove.strike("fude_1", Hit.Style.SLASH).power(1.05).reach(4.0).arc(120).step(0.26).crowd(1).knockback(0.4).stamina(4),
                MeleeMove.strike("fude_2", Hit.Style.SLASH).power(1.1).reach(4.0).arc(120).step(0.26).crowd(1).knockback(0.45).stamina(4),
                MeleeMove.finish("fude_3", Hit.Style.HEAVY).power(1.8).reach(4.2).arc(80).step(0.44).track(5.5).crowd(1).knockback(1.2).launch(0.34).quake(3).stamina(7))
            .air(MeleeMove.air("air_combo_1", Hit.Style.LIGHT).power(0.8).reach(3.4).arc(80).track(6).crowd(0.6), MeleeMove.air("air_combo_2", Hit.Style.LIGHT).power(0.85).reach(3.4).arc(80).track(6).crowd(0.6))
            .slam(MeleeMove.slam("air_combo_3").power(1.6).reach(3.6).arc(80).track(6).crowd(0.8))
            .launcher(MeleeMove.launcher("kick_launch").power(1.2).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
            .sprint(MeleeMove.sprint("fude_dash", Hit.Style.SLASH).power(1.4).reach(4.4).arc(110).step(1.2).track(8).crowd(1).knockback(0.8).launch(0.15))
            .edge("item_r:16,28").color(0x26242C).whoosh("hiden.oofude.swing").sound("hiden.oofude.hit").flourish("fude_draw", "fude_rest")
            .hooks(new MeleeHooks() {
                @Override
                public void onStrike(MeleeSwing s) {
                    if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL && OofudeItem.ink(s.weapon) > 0) NkSounds.play(s.who, "hiden.oofude.slam", 1.1F, 1F);
                }

                @Override
                public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                    if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL && OofudeItem.ink(s.weapon) > 0) hit.effect(MobEffects.BLINDNESS, 50);
                }

                @Override
                public void onEnd(MeleeSwing s, boolean cut) {
                    if (!cut) OofudeItem.spend(s.who, s.move.isFinisher() ? SLAM : SWEEP);
                }
            }).build());
    }
}
