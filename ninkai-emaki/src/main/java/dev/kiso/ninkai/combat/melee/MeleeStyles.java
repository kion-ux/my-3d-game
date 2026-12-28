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
    public static final TagKey<Item> SWORD_TAG = tag("sword"), KUNAI_TAG = tag("kunai"), HEAVY_TAG = tag("heavy"), SPEAR_TAG = tag("yari");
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

    /** 刀: 両手で握り、腰で斬る。その場は袈裟から唐竹へ、前へは突いて抜けて諸手突き、後ろへは引き面から大車。納めて間を置くと、次の一打は抜き打ちになる */
    public static final MeleeStyle SWORD = register(MeleeStyle.of("katana").net(1).priority(0).tag(SWORD_TAG).timing(MeleeStyle.Timing.SWORD).edge("item_r:3,15.5").flourish("sword_nuki", null)
        .iai(MeleeMove.strike("sword_iai", S).power(1.9).reach(4.1).arc(95).step(0.62).track(6.5).crowd(1).knockback(0.30).stamina(4).timing(6, 0, 0), "sword_noutou")
        .ground(MeleeMove.strike("sword_1", S).power(1.2).reach(3.6).arc(75).step(0.26).track(5.5).crowd(0.8).knockback(0.12),
            MeleeMove.strike("sword_2", S).power(1.2).reach(3.6).arc(85).step(0.26).track(5.5).crowd(0.8).knockback(0.12),
            MeleeMove.strike("sword_3", S).power(1.45).reach(3.8).arc(110).step(0.34).track(6).crowd(1).knockback(0.18).stamina(3.5),
            MeleeMove.finish("sword_4", S).power(2.3).reach(4.1).arc(70).step(0.55).track(6.5).crowd(1).knockback(1.1).launch(0.2).whoosh("sword.swing_heavy"))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("sword_f1", S).power(1.2).reach(4.2).arc(35).step(0.60).track(6.5).crowd(0.3).knockback(0.10),
            MeleeMove.strike("sword_f2", S).power(1.3).reach(3.8).arc(85).step(0.52).track(6).crowd(1).knockback(0.10),
            MeleeMove.strike("sword_f3", S).power(1.35).reach(3.7).arc(80).step(0.40).track(6).crowd(0.8).knockback(0.12),
            MeleeMove.finish("sword_f4", S).power(2.5).reach(4.6).arc(35).step(0.95).track(7.5).crowd(0.6).knockback(1.7).launch(0.18).whoosh("sword.swing_heavy"))
        .ground(MeleeDir.BACK, MeleeMove.strike("sword_b1", S).power(1.15).reach(3.9).arc(65).step(0).crowd(0.7).knockback(0.45),
            MeleeMove.strike("sword_b2", S).power(1.2).reach(3.8).arc(115).step(0.12).crowd(1).knockback(0.10),
            MeleeMove.strike("sword_b3", S).power(1.4).reach(3.6).arc(65).step(0.24).crowd(0.7).knockback(0.10).launch(0.32),
            MeleeMove.finish("sword_b4", S).power(2.3).reach(4.0).arc(150).step(0.34).track(5.5).crowd(1).knockback(1.3).launch(0.22).whoosh("sword.swing_heavy"))
        .air(MeleeMove.air("sword_air1", S).power(1.1).reach(3.7).arc(85).track(6).crowd(0.8), MeleeMove.air("sword_air2", S).power(1.15).reach(3.7).arc(110).track(6).crowd(0.8))
        .slam(MeleeMove.slam("sword_slam").power(2.1).reach(3.8).arc(80).track(6).crowd(0.8).quake(2.6).whoosh("sword.swing_heavy"))
        .launcher(MeleeMove.launcher("sword_age").power(1.4).reach(3.6).arc(65).step(0.34).track(5).crowd(0.7))
        .sprint(MeleeMove.sprint("sword_dash", S).power(2).reach(3.8).arc(120).step(1.05).track(8).crowd(1).knockback(0.5).launch(0.2).through(2.2))
        .charged(MeleeMove.charged("sword_tame", S).power(2.8).reach(4.6).arc(100).step(1.15).track(8).crowd(1).knockback(1.2).launch(0.24).whoosh("sword.draw"))
        .form(Kamae.CHUUDAN, MeleeStyle.Form.of(MeleeMove.charged("ken_c_tame", S).power(2.7).reach(5.6).arc(24).step(1.25).track(8).crowd(1).knockback(1.6).launch(0.12).whoosh("sword.swing_heavy"),
            MeleeMove.strike("ken_c_kaeshi", S).power(1.8).reach(4.0).arc(60).step(0.5).track(5.5).crowd(0.4).knockback(0.4).timing(4, 0, 0), 14, null))
        .form(Kamae.JOUDAN, MeleeStyle.Form.of(MeleeMove.charged("ken_j_tame", S).power(3.7).reach(4.5).arc(55).step(1.25).track(7).crowd(1).knockback(1.2).launch(0.22).stamina(10).quake(3.6).whoosh("sword.swing_heavy"),
            MeleeMove.strike("ken_j_kaeshi", S).power(2.3).reach(3.9).arc(55).step(0.45).track(5.5).crowd(0.6).knockback(0.5).stamina(4.5).timing(4, 0, 0).whoosh("sword.swing_heavy"), 14, new MeleeStyle.Timing(7, 12, 15, 22),
            MeleeMove.strike("ken_j1", S).power(1.95).reach(4.0).arc(50).step(0.50).track(6).crowd(0.7).knockback(0.16).stamina(4.5).whoosh("sword.swing_heavy"),
            MeleeMove.strike("ken_j2", S).power(2.0).reach(4.0).arc(90).step(0.42).track(6).crowd(1).knockback(0.20).stamina(4.5).whoosh("sword.swing_heavy"),
            MeleeMove.finish("ken_j3", S).power(3.3).reach(4.2).arc(60).step(0.85).track(7).crowd(1).knockback(1.2).launch(0.26).stamina(8).quake(2.6).whoosh("sword.swing_heavy")))
        .form(Kamae.WAKI, MeleeStyle.Form.of(MeleeMove.charged("ken_w_tame", S).power(2.8).reach(4.8).arc(60).step(1.1).track(7.5).crowd(1).knockback(0.35).launch(0.92).whoosh("sword.swing_heavy"),
            MeleeMove.strike("ken_w_kaeshi", S).power(2.2).reach(4.0).arc(130).step(0.7).track(6).crowd(1).knockback(0.2).timing(4, 0, 0).through(1.8), 24, null,
            MeleeMove.strike("ken_w1", S).power(1.4).reach(3.9).arc(75).step(0.36).track(6).crowd(0.8).knockback(0.10).launch(0.10),
            MeleeMove.strike("ken_w2", S).power(1.4).reach(3.8).arc(85).step(0.36).track(6).crowd(0.8).knockback(0.12),
            MeleeMove.finish("ken_w3", S).power(2.5).reach(4.1).arc(170).step(0.55).track(6.5).crowd(1).knockback(1.1).launch(0.18).whoosh("sword.swing_heavy")))
        .form(Kamae.IAI, MeleeStyle.Form.of(MeleeMove.charged("sword_tame", S).power(3.0).reach(6.4).arc(85).step(0.55).track(6.5).crowd(1).knockback(0.9).launch(0.2).whoosh("sword.draw"),
            MeleeMove.strike("ken_i_kaeshi", S).power(1.15).reach(3.9).arc(70).step(0.45).track(5.5).crowd(0.6).knockback(0.2).timing(3, 0, 0).again(4).whoosh("taijutsu.whoosh_light"), 16, new MeleeStyle.Timing(5, 9, 13, 18),
            MeleeMove.strike("sword_iai", S).power(1.9).reach(4.1).arc(95).step(0.62).track(6.5).crowd(1).knockback(0.30).stamina(4).timing(5, 0, 0).whoosh("sword.draw"),
            MeleeMove.strike("ken_i2", S).power(1.5).reach(3.9).arc(60).step(0.42).track(6).crowd(0.6).knockback(0.12),
            MeleeMove.finish("ken_i3", S).power(2.4).reach(4.0).arc(90).step(0.50).track(6.5).crowd(1).knockback(1.1).launch(0.2).whoosh("sword.swing_heavy"))
            .with(MeleeMove.charged("ken_iai_nuke", S).power(3.0).reach(4.2).arc(130).step(1.5).track(10.5).crowd(1).knockback(0.03).launch(0.06).through(3.6).whoosh("sword.draw"),
                MeleeMove.charged("ken_iai_nobori", S).power(2.9).reach(5.2).arc(70).step(0.6).track(6).crowd(1).knockback(0.25).launch(0.86).whoosh("sword.draw")))
        .build());

    /** 逆手: 短刀とクナイ。低い足で懐へ入り、二太刀を続け、独楽のように回って締める。締めは血を流させる */
    public static final MeleeStyle KUNAI = register(MeleeStyle.of("kunai").net(2).priority(1).tag(KUNAI_TAG).timing(MeleeStyle.Timing.SHORT).edge("item_r:2.5,12").flourish("tanto_mawashi", null)
        .ground(MeleeMove.strike("tanto_1", S).power(0.85).reach(2.9).arc(60).step(0.34).track(5.5).crowd(0.3).knockback(0.06).stamina(2),
            MeleeMove.strike("tanto_2", S).power(0.85).reach(2.9).arc(60).step(0.34).track(5.5).crowd(0.3).knockback(0.06).stamina(2),
            MeleeMove.strike("tanto_3", S).power(0.55).reach(3.0).arc(65).step(0.30).track(5.5).crowd(0.3).knockback(0.06).stamina(2.5).again(3),
            MeleeMove.finish("tanto_4", S).power(1.7).reach(3.2).arc(130).step(0.50).track(6).crowd(0.8).knockback(0.75).launch(0.16).stamina(4.5))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("tanto_f1", S).power(0.95).reach(3.2).arc(45).step(0.62).track(6.5).crowd(0.2).knockback(0.06).stamina(2.5),
            MeleeMove.strike("tanto_f2", S).power(0.9).reach(3.0).arc(70).step(0.46).track(6).crowd(0.4).knockback(0.08).stamina(2),
            MeleeMove.finish("tanto_f3", S).power(2.0).reach(3.4).arc(50).step(0.85).track(7).crowd(0.3).knockback(0.9).launch(0.12).stamina(5))
        .ground(MeleeDir.BACK, MeleeMove.strike("tanto_b1", S).power(0.8).reach(3.0).arc(60).step(0).crowd(0.3).knockback(0.40).stamina(2),
            MeleeMove.strike("tanto_b2", S).power(0.9).reach(3.0).arc(100).step(0.14).crowd(0.7).knockback(0.06).stamina(2.5),
            MeleeMove.finish("tanto_b3", S).power(1.7).reach(3.2).arc(90).step(0.24).crowd(0.6).knockback(0.45).launch(0.46).stamina(5))
        .air(MeleeMove.air("tanto_air1", S).power(0.85).reach(3.2).arc(80).track(6).crowd(0.4), MeleeMove.air("tanto_air2", S).power(0.55).reach(3.2).arc(100).track(6).crowd(0.6).again(4))
        .slam(MeleeMove.slam("tanto_slam").power(1.8).reach(3.4).arc(75).track(6).crowd(0.5).quake(1.6))
        .launcher(MeleeMove.launcher("tanto_age").power(1.2).reach(3.0).arc(65).step(0.36).track(5).crowd(0.4))
        .sprint(MeleeMove.sprint("tanto_dash", S).power(1.6).reach(3.4).arc(130).step(1.15).track(8.5).crowd(1).knockback(0.25).launch(0.12).through(2.8))
        .charged(MeleeMove.charged("tanto_tame", S).power(1.0).reach(3.6).arc(75).step(1.0).track(8).crowd(0.5).knockback(0.5).launch(0.10).stamina(7).again(3, 6))
        .hooks(new MeleeHooks() {
            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL) hit.effect(NkEffects.BLEED, 100);
            }
        }).build());

    /** 大物: 大太刀・金砕棒・斧。先を地に引きずり、重さに引かれて体ごと振る。締めは地を割る */
    public static final MeleeStyle HEAVY = register(MeleeStyle.of("oomono").net(3).priority(-1).tag(HEAVY_TAG).tool().timing(MeleeStyle.Timing.HEAVY).edge("item_r:4,16").whoosh("sword.swing_heavy").flourish("oomono_katsugi", null)
        .ground(MeleeMove.strike("oomono_1", H).power(1.5).reach(3.8).arc(95).step(0.30).track(5).crowd(1).knockback(0.24).launch(0.10).stamina(4.5),
            MeleeMove.strike("oomono_2", H).power(1.6).reach(3.9).arc(130).step(0.30).track(5).crowd(1).knockback(0.28).stamina(4.5),
            MeleeMove.finish("oomono_3", H).power(2.9).reach(4.1).arc(75).step(0.50).track(5.5).crowd(1).knockback(1.4).launch(0.32).stamina(8).quake(4.2))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("oomono_f1", H).power(1.6).reach(3.9).arc(60).step(0.62).track(6).crowd(0.8).knockback(0.20).stamina(4.5),
            MeleeMove.strike("oomono_f2", H).power(1.6).reach(3.9).arc(120).step(0.44).track(5.5).crowd(1).knockback(0.22).stamina(4.5),
            MeleeMove.finish("oomono_f3", H).power(3.1).reach(4.1).arc(85).step(0.75).track(7).crowd(1).knockback(1.6).launch(0.30).stamina(8.5).quake(4.2))
        .ground(MeleeDir.BACK, MeleeMove.strike("oomono_b1", H).power(1.1).reach(3.3).arc(50).step(0.10).crowd(0.3).knockback(0.38).edge("item_l:4,9").stamina(3.5).whoosh("taijutsu.whoosh_heavy"),
            MeleeMove.strike("oomono_b2", H).power(1.6).reach(3.9).arc(130).step(0.34).track(5.5).crowd(1).knockback(0.12).stamina(4.5),
            MeleeMove.finish("oomono_b3", H).power(1.5).reach(4.0).arc(180).step(0.40).track(6).crowd(1).knockback(0.9).launch(0.22).stamina(8.5).again(6))
        .air(MeleeMove.air("oomono_air1", H).power(1.3).reach(3.8).arc(95).track(5.5).crowd(1), MeleeMove.air("oomono_air2", H).power(1.4).reach(3.8).arc(80).track(5.5).crowd(0.8))
        .slam(MeleeMove.slam("oomono_slam").power(2.6).reach(4.0).arc(90).track(5.5).crowd(1).stamina(6.5).quake(3.8))
        .launcher(MeleeMove.launcher("oomono_age").power(1.8).reach(3.8).arc(70).step(0.30).track(4.5).crowd(0.9).stamina(7.5))
        .sprint(MeleeMove.sprint("oomono_dash", H).power(2.5).reach(4.0).arc(120).step(1.0).track(7.5).crowd(1).knockback(0.9).launch(0.42).stamina(7).timing(8, 0, 0).through(1.8))
        .charged(MeleeMove.charged("oomono_tame", H).power(3.6).reach(4.4).arc(85).step(0.9).track(6.5).crowd(1).knockback(1.7).launch(0.42).stamina(10).quake(5.4))
        .build());

    /** 長柄: 槍・薙刀・棒・三叉。遠くから突き、薙ぎ、体の前で回す。間合いの内へ入られたら石突きで押し返す */
    public static final MeleeStyle SPEAR = register(MeleeStyle.of("nagae").net(4).priority(0).tag(SPEAR_TAG).timing(MeleeStyle.Timing.SPEAR).edge("item_r:9,20").flourish("yari_mawashi", null)
        .ground(MeleeMove.strike("yari_1", S).power(1.25).reach(4.8).arc(32).step(0.40).track(6.5).crowd(0.5).knockback(0.14),
            MeleeMove.strike("yari_2", S).power(1.25).reach(4.6).arc(110).step(0.24).track(6).crowd(1).knockback(0.16),
            MeleeMove.strike("yari_3", S).power(0.75).reach(4.3).arc(70).step(0.30).track(6).crowd(1).knockback(0.10).stamina(4).whoosh("sword.twirl").again(5),
            MeleeMove.finish("yari_4", S).power(2.5).reach(4.8).arc(45).step(0.80).track(7.5).crowd(0.7).knockback(1.2).launch(0.14).stamina(6.5).whoosh("sword.swing_heavy").quake(2.2))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("yari_f1", S).power(1.25).reach(5.0).arc(30).step(0.70).track(7).crowd(0.5).knockback(0.12),
            MeleeMove.strike("yari_f2", S).power(0.55).reach(4.8).arc(34).step(0.34).track(6.5).crowd(0.5).knockback(0.07).stamina(4).again(3, 6),
            MeleeMove.finish("yari_f3", S).power(2.6).reach(5.4).arc(30).step(1.1).track(8).crowd(0.8).knockback(1.9).launch(0.16).stamina(6.5).whoosh("sword.swing_heavy"))
        .ground(MeleeDir.BACK, MeleeMove.strike("yari_b1", H).power(1.0).reach(3.4).arc(60).step(0).crowd(0.4).knockback(0.80).edge("item_l:4,11").whoosh("taijutsu.whoosh_heavy"),
            MeleeMove.strike("yari_b2", S).power(1.3).reach(4.6).arc(180).step(0.10).crowd(1).knockback(0.14).stamina(3.5),
            MeleeMove.finish("yari_b3", S).power(2.4).reach(4.7).arc(65).step(0.36).track(6).crowd(1).knockback(1.2).launch(0.28).stamina(6.5).whoosh("sword.swing_heavy").quake(3.0))
        .air(MeleeMove.air("yari_air1", S).power(1.1).reach(4.5).arc(100).track(6.5).crowd(1), MeleeMove.air("yari_air2", S).power(1.2).reach(4.5).arc(180).track(6.5).crowd(1))
        .slam(MeleeMove.slam("yari_slam").power(2.2).reach(4.4).arc(75).track(6.5).crowd(0.8).quake(2.6).whoosh("sword.swing_heavy"))
        .launcher(MeleeMove.launcher("yari_age").power(1.4).reach(4.4).arc(60).step(0.30).track(5.5).crowd(0.8))
        .sprint(MeleeMove.sprint("yari_dash", S).power(2.0).reach(4.8).arc(70).step(1.15).track(8.5).crowd(1).knockback(0.45).launch(0.22).through(2.6))
        .charged(MeleeMove.charged("yari_tame", S).power(3.0).reach(6.2).arc(28).step(1.3).track(9).crowd(1).knockback(1.8).launch(0.18).stamina(8).whoosh("sword.swing_heavy"))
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
