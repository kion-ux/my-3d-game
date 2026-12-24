package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 型の登録所。手に持った物から型を引く。{@code #ninkai:combat/sword} などのタグにアイテムを足せば、組み込みの型になる。
 * 新しい型は、初期化のどこか（両サイドで通る所）で {@link #register} する。
 */
public final class MeleeStyles {
    public static final TagKey<Item> SWORD_TAG = tag("sword"), KUNAI_TAG = tag("kunai"), HEAVY_TAG = tag("heavy");
    private static final List<MeleeStyle> ALL = new ArrayList<>();
    private static final Map<Integer, MeleeStyle> BY_NET = new HashMap<>();
    private static final Hit.Style L = Hit.Style.LIGHT, H = Hit.Style.HEAVY, S = Hit.Style.SLASH;

    /** 剛: 素手・手甲。型の無い物を持っていても、敵が目の前なら拳と蹴りで戦う。その場は重ねて締めで地を打ち、前へは踏み込み、後ろへは間を切る蹴り */
    public static final MeleeStyle GOU = register(MeleeStyle.of("gou").net(0).bare().unarmed().timing(MeleeStyle.Timing.FIST).color(0xFFF1D6).flourish("gou_kamae", null)
        .ground(MeleeMove.strike("combo_1", L).power(1.25).reach(2.9).arc(55).step(0.22),
            MeleeMove.strike("combo_2", L).power(1.25).reach(2.8).arc(65).step(0.18).edge("hand_l"),
            MeleeMove.strike("combo_3", L).power(1.5).reach(3.1).arc(85).step(0.24).crowd(0.7).knockback(0.12),
            MeleeMove.strike("combo_4", H).power(1.7).reach(3.2).arc(80).step(0.26).crowd(0.7).knockback(0.16).edge("shin_l"),
            MeleeMove.finish("combo_5", H).power(2.6).reach(3.3).arc(75).step(0.40).track(5.5).crowd(0.8).knockback(1.1).launch(0.36).edge("hand_r+hand_l").quake(3.4))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("combo_f1", L).power(1.3).reach(3.4).arc(50).step(0.46).track(5.5).edge("hand_l"),
            MeleeMove.strike("combo_f2", H).power(1.5).reach(2.8).arc(60).step(0.34).track(5).edge("shin_r").knockback(0.10),
            MeleeMove.strike("combo_f3", H).power(1.6).reach(3.1).arc(60).step(0.30).track(5).edge("shin_l").knockback(0.10),
            MeleeMove.finish("combo_f4", H).power(2.8).reach(3.7).arc(65).step(0.62).track(6.5).crowd(0.8).knockback(1.7).launch(0.24).edge("hand_r+hand_l"))
        .ground(MeleeDir.BACK, MeleeMove.strike("combo_b1", H).power(1.2).reach(3.3).arc(55).step(0).edge("shin_l").knockback(0.55),
            MeleeMove.strike("combo_b2", L).power(1.3).reach(3.1).arc(110).step(0.10).crowd(0.8).edge("shin_r").knockback(0.10),
            MeleeMove.strike("combo_b3", H).power(1.6).reach(2.8).arc(60).step(0.24).knockback(0.10).launch(0.30),
            MeleeMove.finish("combo_b4", H).power(2.7).reach(3.6).arc(60).step(0.34).track(5).knockback(1.9).launch(0.20).edge("shin_r"))
        .air(MeleeMove.air("air_combo_1", L).power(1.1).reach(3.2).arc(70).track(6).crowd(0.5), MeleeMove.air("air_combo_2", L).power(1.15).reach(3.2).arc(70).track(6).crowd(0.5).edge("shin_r"))
        .slam(MeleeMove.slam("air_combo_3").power(2).reach(3.6).arc(80).track(6).crowd(0.8).edge("shin_r"))
        .launcher(MeleeMove.launcher("kick_launch").power(1.4).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6).edge("shin_r"))
        .sprint(MeleeMove.sprint("combo_dash", H).power(2).reach(3.4).step(1.05).track(7.5).crowd(0.8).knockback(1.5).launch(0.3).edge("shin_r"))
        .charged(MeleeMove.charged("tame_tsuki", H).power(2.4).reach(3.7).arc(60).step(0.75).track(6).crowd(0.9).knockback(1.8).launch(0.28).quake(2.4))
        .build());

    public static final MeleeStyle SWORD = register(MeleeStyle.of("katana").net(1).priority(0).tag(SWORD_TAG).timing(MeleeStyle.Timing.SWORD)
        .ground(MeleeMove.strike("sword_1", S).power(1.2).reach(3.6).arc(75).step(0.26).track(5.5).crowd(0.8).knockback(0.15),
            MeleeMove.strike("sword_2", S).power(1.2).reach(3.6).arc(85).step(0.26).track(5.5).crowd(0.8).knockback(0.15),
            MeleeMove.strike("sword_3", S).power(1.45).reach(3.8).arc(95).step(0.34).track(6).crowd(1).knockback(0.22).stamina(3.5),
            MeleeMove.finish("sword_4", S).power(2.3).reach(4.1).arc(80).step(0.55).track(6.5).crowd(1).knockback(1.1).launch(0.2))
        .air(MeleeMove.air("air_combo_1", L).power(0.8).reach(3.2).arc(70).track(6).crowd(0.5), MeleeMove.air("air_combo_2", L).power(0.85).reach(3.2).arc(70).track(6).crowd(0.5))
        .slam(MeleeMove.slam("air_combo_3").power(1.7).reach(3.6).arc(80).track(6).crowd(0.8))
        .launcher(MeleeMove.launcher("kick_launch").power(1.3).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
        .sprint(MeleeMove.sprint("sword_3", S).power(1.6).reach(4).arc(85).step(1.2).track(8).crowd(1).knockback(0.7).launch(0.15))
        .build());

    public static final MeleeStyle KUNAI = register(MeleeStyle.of("kunai").net(2).priority(1).tag(KUNAI_TAG).timing(MeleeStyle.Timing.SHORT).edge("item_r:1,8")
        .ground(MeleeMove.strike("sword_1", S).power(0.85).reach(2.8).arc(55).step(0.30).track(5.5).crowd(0.3).knockback(0.08).stamina(2),
            MeleeMove.strike("sword_2", S).power(0.85).reach(2.8).arc(55).step(0.30).track(5.5).crowd(0.3).knockback(0.08).stamina(2),
            MeleeMove.strike("sword_1", S).power(0.9).reach(2.8).arc(60).step(0.30).track(5.5).crowd(0.3).knockback(0.10).stamina(2),
            MeleeMove.finish("sword_3", S).power(1.6).reach(3).arc(65).step(0.55).track(6).crowd(0.5).knockback(0.65).launch(0.12).stamina(4.5))
        .air(MeleeMove.air("air_combo_1", L).power(0.8).reach(3.2).arc(70).track(6).crowd(0.5), MeleeMove.air("air_combo_2", L).power(0.85).reach(3.2).arc(70).track(6).crowd(0.5))
        .slam(MeleeMove.slam("air_combo_3").power(1.7).reach(3.6).arc(80).track(6).crowd(0.8))
        .launcher(MeleeMove.launcher("kick_launch").power(1.3).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
        .sprint(MeleeMove.sprint("sword_3", S).power(1.45).reach(4).arc(85).step(1.2).track(8).crowd(1).knockback(0.7).launch(0.15))
        .hooks(new MeleeHooks() {
            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL) hit.effect(NkEffects.BLEED, 100);
            }
        }).build());

    public static final MeleeStyle HEAVY = register(MeleeStyle.of("oomono").net(3).priority(-1).tag(HEAVY_TAG).tool().timing(MeleeStyle.Timing.HEAVY)
        .ground(MeleeMove.strike("sword_1", H).power(1.1).reach(3.5).arc(80).step(0.24).crowd(0.9).knockback(0.35).stamina(4.5),
            MeleeMove.strike("sword_2", H).power(1.1).reach(3.5).arc(90).step(0.24).crowd(0.9).knockback(0.35).stamina(4.5),
            MeleeMove.finish("sword_4", H).power(1.9).reach(3.8).arc(80).step(0.48).track(5.5).crowd(1).knockback(1.4).launch(0.3).stamina(7.5))
        .air(MeleeMove.air("air_combo_1", L).power(0.8).reach(3.2).arc(70).track(6).crowd(0.5), MeleeMove.air("air_combo_2", L).power(0.85).reach(3.2).arc(70).track(6).crowd(0.5))
        .slam(MeleeMove.slam("air_combo_3").power(1.7).reach(3.6).arc(80).track(6).crowd(0.8))
        .launcher(MeleeMove.launcher("kick_launch").power(1.3).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
        .sprint(MeleeMove.sprint("sword_3", S).power(1.45).reach(4).arc(85).step(1.2).track(8).crowd(1).knockback(0.7).launch(0.15))
        .build());

    private MeleeStyles() {}

    /** クラスを読み込ませ、組み込みの型を登録する */
    public static void init() {}

    private static TagKey<Item> tag(String n) {
        return TagKey.create(Registries.ITEM, NkId.of("combat/" + n));
    }

    public static synchronized MeleeStyle register(MeleeStyle s) {
        MeleeStyle old = BY_NET.putIfAbsent(s.net, s);
        if (old != null) throw new IllegalStateException("型の名前が重なっている: " + s.id + " と " + old.id);
        ALL.add(s);
        ALL.sort(Comparator.comparingInt((MeleeStyle m) -> -m.priority));
        return s;
    }

    /** 手の物に合う型。必ず何かを返す */
    public static MeleeStyle of(ItemStack stack) {
        if (stack.isEmpty()) return GOU;
        for (MeleeStyle s : ALL) if (s != GOU && s.matches(stack)) return s;
        return GOU;
    }

    public static MeleeStyle of(LivingEntity who) {
        return of(who.getMainHandItem());
    }

    @Nullable
    public static MeleeStyle byNet(int net) {
        return BY_NET.get(net);
    }

    @Nullable
    public static MeleeStyle byId(String id) {
        for (MeleeStyle s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    public static List<MeleeStyle> all() {
        return List.copyOf(ALL);
    }
}
