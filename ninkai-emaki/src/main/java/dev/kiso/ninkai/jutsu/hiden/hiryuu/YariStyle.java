package dev.kiso.ninkai.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.item.hiden.HidenItems;
import net.minecraft.world.entity.LivingEntity;

/** 緋龍槍の構え。袈裟回し → 逆袈裟 → 二段突き → 石突払い → 頭上の大回し。間合いは長く、締めは周りを焼き払う */
public final class YariStyle {
    public static final String ID = "hiryuu";

    private YariStyle() {}

    public static void init() {
        MeleeStyles.register(MeleeStyle.of(ID).item(HidenItems.HIRYUUSOU).timing(MeleeStyle.Timing.HEAVY)
            .ground(MeleeMove.strike("hiryuu_1", Hit.Style.SLASH).power(1.0).reach(4.8).arc(120).step(0.28).track(5).crowd(1).knockback(0.35).stamina(4),
                MeleeMove.strike("hiryuu_2", Hit.Style.SLASH).power(1.0).reach(4.8).arc(120).step(0.24).track(5).crowd(1).knockback(0.35).launch(0.10).stamina(4),
                MeleeMove.strike("hiryuu_3", Hit.Style.LIGHT).power(0.8).reach(5.6).arc(34).step(0.34).track(6).crowd(0.7).knockback(0.1).stamina(3),
                MeleeMove.strike("hiryuu_4", Hit.Style.HEAVY).power(1.15).reach(6.0).arc(34).step(0.60).track(6.5).crowd(0.8).knockback(0.5).stamina(4),
                MeleeMove.strike("hiryuu_5", Hit.Style.HEAVY).power(0.95).reach(4.4).arc(130).step(0.22).track(5).crowd(1).knockback(0.3).launch(0.30).edge("item_r:-19,-8").stamina(4),
                MeleeMove.finish("hiryuu_6", Hit.Style.HEAVY).power(2.0).reach(5.2).arc(320).step(0.40).track(5.5).crowd(1).knockback(1.3).launch(0.38).stamina(8))
            .air(MeleeMove.air("air_combo_1", Hit.Style.LIGHT).power(0.8).reach(3.8).arc(80).track(6).crowd(0.6), MeleeMove.air("air_combo_2", Hit.Style.LIGHT).power(0.85).reach(3.8).arc(80).track(6).crowd(0.6))
            .slam(MeleeMove.slam("air_combo_3").power(1.6).reach(3.8).arc(80).track(6).crowd(0.8))
            .launcher(MeleeMove.launcher("kick_launch").power(1.2).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
            .sprint(MeleeMove.sprint("hiryuu_dash", Hit.Style.HEAVY).power(1.5).reach(6.0).arc(40).step(1.3).track(9).crowd(1).knockback(0.9).launch(0.12))
            .edge("item_r:20,34").color(0xE0402A).whoosh("hiden.hiryuusou.swing").sound("hiden.hiryuusou.hit").flourish("hiryuu_draw", "hiryuu_rest")
            .hooks(new MeleeHooks() {
                @Override
                public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                    // 締めの一閃は火を纏う
                    if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL) hit.fire(60);
                }
            }).build());
    }
}
