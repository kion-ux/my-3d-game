package dev.kiso.ninkai.item.buki;

import static dev.kiso.ninkai.combat.Hit.Style.HEAVY;
import static dev.kiso.ninkai.combat.Hit.Style.LIGHT;
import static dev.kiso.ninkai.combat.Hit.Style.SLASH;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeDir;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 武器10種の型。刀・逆手・大物・長柄は組み込みの型を {@link MeleeStyle.Builder#like} で借り、間・締め・決め手・音だけを変える。
 * 鎖鎌・手甲鉤・鉄扇は手まで自前。決め手（溜め技）が、その武器だけの一手になる。
 */
public final class BukiStyles {
    /** 型の優先。組み込み(-1〜1)より先に見る */
    private static final int FIRST = 20;

    /** 影抜き: 地を這って相手を抜け、抜ける間は斬られない */
    public static final MeleeStyle NINJATOU = MeleeStyles.register(MeleeStyle.of("ninjatou").priority(FIRST).item(BukiItems.NINJATOU).like(MeleeStyles.SWORD).bareBlade().form(dev.kiso.ninkai.combat.melee.Kamae.CHUUDAN, MeleeStyles.SWORD.form(dev.kiso.ninkai.combat.melee.Kamae.CHUUDAN).charged(null))
        .timing(new MeleeStyle.Timing(4, 8, 11, 16)).edge("item_r:4,13").whoosh("buki.swing_ninjatou").color(0xDCE6F2)
        .ground(MeleeMove.strike("sword_1", SLASH).power(1.1).reach(3.4).arc(75).step(0.32).track(6).crowd(0.7).knockback(0.10),
            MeleeMove.strike("sword_2", SLASH).power(1.1).reach(3.4).arc(85).step(0.32).track(6).crowd(0.7).knockback(0.10),
            MeleeMove.strike("sword_f2", SLASH).power(1.2).reach(3.5).arc(85).step(0.46).track(6.5).crowd(0.9).knockback(0.10),
            MeleeMove.finish("ninja_4", SLASH).power(2.1).reach(3.8).arc(140).step(0.55).track(6.5).crowd(1).knockback(0.8).launch(0.34))
        .charged(MeleeMove.charged("ninja_tame", SLASH).power(2.5).reach(4.2).arc(120).step(1.7).track(9).crowd(1).knockback(0.2).launch(0.12).stamina(8).through(4.6).whoosh("sword.draw"))
        .hooks(new MeleeHooks() {
            @Override
            public void onStart(MeleeSwing s) {
                if (!s.move.anim.equals("ninja_tame")) return;
                Defense.add(s.who, "kagenuki", 10, (who, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : Defense.BLOCK);
                Fx.at(s.level, "buki/kage", s.who.position()).dir(s.who.getLookAngle()).entity(s.who).send();
                NkSounds.play(s.who, "buki.kagenuki", 0.8F, 1F);
            }

            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.kind == MeleeMove.Kind.CHARGED) hit.effect(NkEffects.BLEED, 120);
            }
        }).build());

    /** 受け流し: 構えて間もない一太刀は、刃の背で流して斬り返す。長く構えれば半分に減らすだけ */
    public static final MeleeStyle KODACHI = MeleeStyles.register(MeleeStyle.of("kodachi").priority(FIRST).item(BukiItems.KODACHI).like(MeleeStyles.KUNAI).edge("item_r:2.5,11.5").whoosh("buki.swing_kodachi").color(0xE8F0EA)
        .timing(new MeleeStyle.Timing(3, 7, 9, 13))
        .charged(MeleeMove.charged("kodachi_tame", SLASH).power(1.25).reach(3.6).arc(150).step(0.7).track(6).crowd(0.8).knockback(0.5).launch(0.12).stamina(6).again(5))
        .hooks(new MeleeHooks() {
            @Override
            public void onCharge(LivingEntity who, int ticks) {
                boolean sharp = ticks <= UKE;
                Defense.add(who, "ukenagashi", 2, (me, source, amount) -> parry(me, source, amount, sharp));
            }

            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL) hit.effect(NkEffects.BLEED, 100);
                if (s.move.kind == MeleeMove.Kind.CHARGED && s.charge >= 1) hit.guardBreak(2F);
            }
        }).build());

    /** 居合一閃: 鯉口を切って溜め、一足で斬り抜ける */
    public static final MeleeStyle KATANA = MeleeStyles.register(MeleeStyle.of("katana_wazamono").priority(FIRST).item(BukiItems.KATANA).like(MeleeStyles.SWORD).edge("item_r:3,18").whoosh("buki.swing_katana").color(0xF2F6FF)
        .form(dev.kiso.ninkai.combat.melee.Kamae.IAI, MeleeStyles.SWORD.form(dev.kiso.ninkai.combat.melee.Kamae.IAI).charged(MeleeMove.charged("sword_tame", SLASH).power(3.3).reach(6.8).arc(100).step(0.6).track(7).crowd(1).knockback(0.9).launch(0.24).whoosh("sword.draw")))
        .hooks(new MeleeHooks() {
            @Override
            public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
                if (s.move.anim.equals("sword_tame") && s.charge > 0.6F) {
                    Fx.on(s.who, "buki/issen").pos(s.point(0.6)).dir(s.aim).scale(3.2F + s.charge * 1.4F).range(64).send();
                    mow(s, 4.2, 100);
                }
            }
        }).build());

    /** 三日月: 背まで引いた三尺の刃で、前の半円を一息に薙ぐ */
    public static final MeleeStyle OODACHI = MeleeStyles.register(MeleeStyle.of("oodachi").priority(FIRST).item(BukiItems.OODACHI).like(MeleeStyles.HEAVY).edge("item_r:5,27").whoosh("buki.swing_oodachi").sound(null).color(0xEAF0FA)
        .timing(new MeleeStyle.Timing(8, 13, 16, 24))
        .ground(MeleeMove.strike("oomono_1", SLASH).power(1.35).reach(4.5).arc(100).step(0.30).track(5.5).crowd(1).knockback(0.22).launch(0.08).stamina(4.5),
            MeleeMove.strike("oomono_2", SLASH).power(1.4).reach(4.6).arc(135).step(0.30).track(5.5).crowd(1).knockback(0.26).stamina(4.5),
            MeleeMove.finish("oomono_3", SLASH).power(2.6).reach(4.7).arc(75).step(0.50).track(6).crowd(1).knockback(1.2).launch(0.28).stamina(8).quake(3.2))
        .charged(MeleeMove.charged("oodachi_tame", SLASH).power(2.7).reach(6.0).arc(125).step(1.0).track(7.5).crowd(1).knockback(1.5).launch(0.36).stamina(10))
        .hooks(new MeleeHooks() {
            @Override
            public void onStrike(MeleeSwing s) {
                if (s.move.kind != MeleeMove.Kind.CHARGED) return;
                Fx.on(s.who, "buki/mikazuki").pos(s.point(0)).dir(flat(s)).scale(5.6F + s.charge).range(80).send();
                mow(s, 5.6, 110);
            }
        }).build());

    /** 円月: 低く一周、起き上がりながらもう一周。囲みを払う */
    public static final MeleeStyle NAGINATA = MeleeStyles.register(MeleeStyle.of("naginata").priority(FIRST).item(BukiItems.NAGINATA).like(MeleeStyles.SPEAR).edge("item_r:20,33").whoosh("buki.swing_naginata").color(0xF0F4FF)
        .ground(MeleeMove.strike("yari_2", SLASH).power(1.2).reach(4.9).arc(115).step(0.28).track(6.5).crowd(1).knockback(0.16),
            MeleeMove.strike("yari_1", SLASH).power(1.2).reach(5.1).arc(34).step(0.42).track(7).crowd(0.5).knockback(0.12),
            MeleeMove.strike("yari_3", SLASH).power(0.75).reach(4.6).arc(75).step(0.30).track(6).crowd(1).knockback(0.10).stamina(4).whoosh("sword.twirl").again(5),
            MeleeMove.finish("nagi_4", SLASH).power(2.4).reach(5.2).arc(80).step(0.70).track(7.5).crowd(1).knockback(1.2).launch(0.18).stamina(6.5).whoosh("buki.swing_oodachi"))
        .charged(MeleeMove.charged("nagi_tame", SLASH).power(1.45).reach(5.4).arc(180).step(0.5).track(6).crowd(1).knockback(0.9).launch(0.34).stamina(10).again(6).whoosh("buki.swing_oodachi"))
        .hooks(new MeleeHooks() {
            @Override
            public void onStrike(MeleeSwing s) {
                if (s.move.kind != MeleeMove.Kind.CHARGED) return;
                Vec3 at = s.who.position();
                Fx.on(s.who, "buki/engetsu").pos(at.add(0, 0.55, 0)).dir(flat(s)).scale(4.8F).range(80).send();
                Later.run(s.level, 6, () -> {
                    if (s.who.isAlive()) Fx.on(s.who, "buki/engetsu").pos(s.who.position().add(0, 1.15, 0)).dir(flat(s)).scale(5.4F).range(80).send();
                });
                mow(s, 5, 180);
            }
        }).build());

    /** 風車受け: 回す棒で矢も術の弾も弾き、その勢いで突き飛ばす。刃が無いぶん、崩しが利く */
    public static final MeleeStyle ROKUSHAKU = MeleeStyles.register(MeleeStyle.of("rokushaku").priority(FIRST).item(BukiItems.ROKUSHAKU).like(MeleeStyles.SPEAR).edge("item_r:9,17").whoosh("buki.swing_bou").sound("buki.hit_wood").color(0xEBDCBE)
        .timing(new MeleeStyle.Timing(5, 9, 12, 18))
        .ground(MeleeMove.strike("yari_1", LIGHT).power(1.15).reach(4.4).arc(34).step(0.40).track(6.5).crowd(0.5).knockback(0.18),
            MeleeMove.strike("bou_2", LIGHT).power(0.7).reach(4.0).arc(90).step(0.26).track(6).crowd(1).knockback(0.12).launch(0.06).stamina(3.5).again(4),
            MeleeMove.strike("yari_3", LIGHT).power(0.7).reach(4.1).arc(75).step(0.30).track(6).crowd(1).knockback(0.10).stamina(4).whoosh("buki.spin").again(5),
            MeleeMove.finish("bou_4", HEAVY).power(2.4).reach(4.5).arc(60).step(0.60).track(7).crowd(0.9).knockback(1.1).launch(0.30).stamina(6.5).quake(2.8))
        .ground(MeleeDir.FORWARD, MeleeMove.strike("yari_f1", LIGHT).power(1.2).reach(4.7).arc(32).step(0.70).track(7).crowd(0.5).knockback(0.16),
            MeleeMove.strike("yari_f2", LIGHT).power(0.5).reach(4.5).arc(36).step(0.34).track(6.5).crowd(0.5).knockback(0.08).stamina(4).again(3, 6),
            MeleeMove.finish("yari_f3", HEAVY).power(2.4).reach(5.0).arc(32).step(1.1).track(8).crowd(0.8).knockback(2.1).launch(0.18).stamina(6.5))
        .air(MeleeMove.air("yari_air1", LIGHT).power(1.1).reach(4.2).arc(100).track(6.5).crowd(1), MeleeMove.air("yari_air2", LIGHT).power(1.2).reach(4.2).arc(180).track(6.5).crowd(1))
        .slam(MeleeMove.slam("yari_slam").power(2.1).reach(4.2).arc(75).track(6.5).crowd(0.8).quake(2.4))
        .sprint(MeleeMove.sprint("yari_dash", HEAVY).power(1.9).reach(4.5).arc(70).step(1.15).track(8.5).crowd(1).knockback(0.7).launch(0.24).through(2.2))
        .charged(MeleeMove.charged("bou_tame", HEAVY).power(2.2).reach(5.4).arc(40).step(1.0).track(8).crowd(1).knockback(2.6).launch(0.22).stamina(7).whoosh("taijutsu.whoosh_heavy"))
        .hooks(new MeleeHooks() {
            @Override
            public void onCharge(LivingEntity who, int ticks) {
                if (ticks % 4 == 0) NkSounds.play(who, "buki.spin", 0.55F, 1F + Math.min(ticks, 30) * 0.008F);
                fend(who);
                Defense.add(who, "kazaguruma", 2, (me, source, amount) -> ahead(me, source, 70) ? amount * 0.55F : amount);
            }

            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                hit.guardBreak(1.8F);
            }
        }).build());

    /** 手繰り: 分銅を投げて巻き付け、鎖ごと引き寄せる。大きすぎる相手には、自分が飛び込む */
    public static final MeleeStyle KUSARIGAMA = MeleeStyles.register(MeleeStyle.of("kusarigama").priority(FIRST).item(BukiItems.KUSARIGAMA).family(MeleeStyles.KUNAI).timing(MeleeStyle.Timing.SWORD).edge("item_r:4,11").whoosh("buki.swing_kama").color(0xDFE4EA)
        .flourish("kusari_nuki", null)
        .ground(MeleeMove.strike("kusari_1", SLASH).power(1.15).reach(3.3).arc(75).step(0.32).track(6).crowd(0.6).knockback(0.10),
            MeleeMove.strike("kusari_2", LIGHT).power(1.1).reach(5.6).arc(24).step(0.18).track(6.5).crowd(0.3).knockback(0.16).edge("hand_l").whoosh("buki.fundou"),
            MeleeMove.strike("kusari_3", LIGHT).power(1.25).reach(5.0).arc(120).step(0.16).track(5.5).crowd(1).knockback(0.24).stamina(4).edge("hand_l").whoosh("buki.fundou"),
            MeleeMove.finish("kusari_4", SLASH).power(2.4).reach(4.0).arc(65).step(1.0).track(8).crowd(0.6).knockback(0.9).launch(0.2))
        .air(MeleeMove.air("kusari_air1", SLASH).power(1.05).reach(3.4).arc(85).track(6).crowd(0.6), MeleeMove.air("kusari_air2", LIGHT).power(1.15).reach(4.8).arc(180).track(6).crowd(1).edge("hand_l").whoosh("buki.fundou"))
        .slam(MeleeMove.slam("kusari_slam").power(2.0).reach(4.4).arc(70).track(6).crowd(0.7).quake(2.8).edge("hand_l").whoosh("buki.fundou"))
        .launcher(MeleeMove.launcher("kusari_age").power(1.35).reach(3.4).arc(65).step(0.34).track(5.5).crowd(0.5))
        .sprint(MeleeMove.sprint("kusari_dash", LIGHT).power(1.7).reach(5.0).arc(120).step(0.95).track(7.5).crowd(1).knockback(0.15).launch(0.34).edge("hand_l").whoosh("buki.fundou"))
        .charged(MeleeMove.charged("kusari_tame", LIGHT).power(1.3).reach(9.5).arc(14).step(0.1).track(3).crowd(0).knockback(0).launch(0).stamina(8).edge("hand_l").whoosh("buki.fundou"))
        .hooks(new MeleeHooks() {
            @Override
            public void onCharge(LivingEntity who, int ticks) {
                if (ticks % 8 == 0) NkSounds.play(who, "buki.fundou", 0.4F, 1.15F);
            }

            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.edge != null) hit.sound("buki.hit_fundou");
                if (s.move.isFinisher() && s.move.kind == MeleeMove.Kind.NORMAL) hit.effect(NkEffects.BLEED, 80);
                if (s.move.kind == MeleeMove.Kind.CHARGED) hit.hitstun(14).guardBreak(1.6F);
            }

            @Override
            public void onHit(MeleeSwing s, LivingEntity target, Hit.Result result) {
                if (s.move.kind == MeleeMove.Kind.CHARGED && result.landed() && target.isAlive()) reel(s, target);
            }
        }).build());

    /** 乱れ裂き: 踏み込みながら左右六度、締めに両爪を開く */
    public static final MeleeStyle TEKKOUKAGI = MeleeStyles.register(MeleeStyle.of("tekkoukagi").priority(FIRST).item(BukiItems.TEKKOUKAGI).family(MeleeStyles.KUNAI).timing(new MeleeStyle.Timing(4, 8, 10, 15)).edge("hand_r").whoosh("buki.swing_kagi").sound("buki.hit_kagi").color(0xE8ECF2)
        .flourish("kagi_nuki", null)
        .ground(MeleeMove.strike("kagi_1", SLASH).power(0.95).reach(3.0).arc(70).step(0.36).track(6).crowd(0.4).knockback(0.06).stamina(2),
            MeleeMove.strike("kagi_2", SLASH).power(0.95).reach(3.0).arc(70).step(0.36).track(6).crowd(0.4).knockback(0.06).stamina(2).edge("hand_l"),
            MeleeMove.strike("kagi_3", SLASH).power(1.2).reach(3.0).arc(60).step(0.40).track(6).crowd(0.4).knockback(0.08).stamina(2.5).edge("hand_r+hand_l"),
            MeleeMove.strike("kagi_4", SLASH).power(1.2).reach(3.1).arc(60).step(0.36).track(6).crowd(0.4).knockback(0.08).launch(0.16).stamina(2.5),
            MeleeMove.finish("kagi_5", SLASH).power(2.2).reach(3.4).arc(85).step(0.62).track(6.5).crowd(0.8).knockback(0.9).launch(0.2).stamina(5).edge("hand_r+hand_l"))
        .air(MeleeMove.air("kagi_air1", SLASH).power(0.95).reach(3.2).arc(80).track(6).crowd(0.4), MeleeMove.air("kagi_air2", SLASH).power(1.0).reach(3.2).arc(80).track(6).crowd(0.4).edge("hand_l"))
        .slam(MeleeMove.slam("kagi_slam").power(1.8).reach(3.4).arc(75).track(6).crowd(0.6).quake(1.8).edge("hand_r+hand_l"))
        .launcher(MeleeMove.launcher("kagi_age").power(1.2).reach(3.1).arc(65).step(0.36).track(5.5).crowd(0.4).edge("hand_r+hand_l"))
        .sprint(MeleeMove.sprint("kagi_dash", SLASH).power(1.6).reach(3.4).arc(130).step(1.2).track(9).crowd(1).knockback(0.2).launch(0.14).through(3.0).edge("hand_r+hand_l"))
        .charged(MeleeMove.charged("kagi_tame", SLASH).power(0.55).reach(3.4).arc(80).step(0.85).track(8).crowd(0.6).knockback(0.10).launch(0.02).stamina(9).again(3, 5, 8, 10, 13, 17).edge("hand_r+hand_l"))
        .hooks(new MeleeHooks() {
            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                if (s.move.isFinisher()) hit.effect(NkEffects.BLEED, 100);
                if (s.move.kind == MeleeMove.Kind.CHARGED) hit.hitstun(6).hitstop(1);
            }
        }).build());

    /** 地走り: 打った所から、地の裂け目が先へ先へと走る */
    public static final MeleeStyle KANASAIBOU = MeleeStyles.register(MeleeStyle.of("kanasaibou").priority(FIRST).item(BukiItems.KANASAIBOU).like(MeleeStyles.HEAVY).edge("item_r:8,23").whoosh("buki.swing_kanabou").sound("buki.hit_kanabou").color(0xC9C4BE)
        .timing(new MeleeStyle.Timing(9, 14, 18, 27))
        .charged(MeleeMove.charged("oomono_tame", HEAVY).power(2.6).reach(4.4).arc(75).step(0.8).track(6).crowd(1).knockback(1.4).launch(0.5).stamina(11).quake(4.4))
        .hooks(new MeleeHooks() {
            @Override
            public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
                hit.guardBreak(s.move.isFinisher() ? 3F : 2F);
            }

            @Override
            public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
                if (s.move.kind == MeleeMove.Kind.CHARGED && s.who.onGround()) split(s, struck);
            }
        }).build());

    /** 大扇ぎ: 開いた扇を振り抜き、前の空気を丸ごと押し出す。矢も煙も吹き返す */
    public static final MeleeStyle TESSEN = MeleeStyles.register(MeleeStyle.of("tessen").priority(FIRST).item(BukiItems.TESSEN).family(MeleeStyles.KUNAI).timing(new MeleeStyle.Timing(4, 8, 11, 15)).edge("item_r:4,14").whoosh("buki.swing_ougi").color(0xF6E9D2)
        .flourish("ougi_hiraki", null)
        .ground(MeleeMove.strike("ougi_1", LIGHT).power(1.0).reach(3.0).arc(60).step(0.30).track(5.5).crowd(0.3).knockback(0.10).stamina(2).whoosh("taijutsu.whoosh_light").edge("item_r:3,9"),
            MeleeMove.strike("ougi_2", SLASH).power(1.05).reach(3.2).arc(95).step(0.30).track(5.5).crowd(0.8).knockback(0.12).stamina(2.5),
            MeleeMove.strike("ougi_3", SLASH).power(0.65).reach(3.2).arc(80).step(0.28).track(5.5).crowd(0.7).knockback(0.08).launch(0.08).stamina(3).again(3),
            MeleeMove.finish("ougi_4", SLASH).power(2.0).reach(3.7).arc(150).step(0.50).track(6).crowd(1).knockback(1.3).launch(0.24).stamina(5))
        .air(MeleeMove.air("ougi_air1", SLASH).power(1.0).reach(3.3).arc(95).track(6).crowd(0.8), MeleeMove.air("ougi_air2", SLASH).power(1.05).reach(3.3).arc(80).track(6).crowd(0.7))
        .slam(MeleeMove.slam("ougi_slam").power(1.7).reach(3.6).arc(80).track(6).crowd(0.9).quake(2.0))
        .launcher(MeleeMove.launcher("ougi_age").power(1.2).reach(3.3).arc(75).step(0.30).track(5).crowd(0.8))
        .sprint(MeleeMove.sprint("ougi_dash", SLASH).power(1.6).reach(3.5).arc(130).step(1.15).track(8.5).crowd(1).knockback(0.3).launch(0.14).through(2.8))
        .charged(MeleeMove.charged("ougi_tame", LIGHT).power(1.1).reach(7.5).arc(42).step(0.35).track(5).crowd(1).knockback(2.6).launch(0.46).stamina(9).whoosh("buki.ooaogi"))
        .hooks(new MeleeHooks() {
            @Override
            public void onStrike(MeleeSwing s) {
                if (s.move.kind == MeleeMove.Kind.CHARGED) gale(s);
            }
        }).build());

    /** 受け流しが利く、構えてからの長さ(tick) */
    private static final int UKE = 14;
    /** 流したばかりの者。同じ一太刀で二度返さない */
    private static final Map<LivingEntity, Long> TURNED = new WeakHashMap<>();

    private BukiStyles() {}

    /** クラスを読み込ませ、型を登録する */
    public static void init() {}

    private static Vec3 flat(MeleeSwing s) {
        Vec3 f = new Vec3(s.aim.x, 0, s.aim.z);
        return f.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, s.who.getYRot()) : f.normalize();
    }

    /** 正面からの攻めか（half=片側の角度） */
    private static boolean ahead(LivingEntity who, DamageSource source, double half) {
        if (source.is(DamageTypeTags.BYPASSES_SHIELD)) return false;
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 d = new Vec3(from.x - who.getX(), 0, from.z - who.getZ());
        return d.lengthSqr() < 1.0E-4 || d.normalize().dot(Vec3.directionFromRotation(0, who.getYHeadRot())) > Math.cos(Math.toRadians(half));
    }

    private static float parry(LivingEntity who, DamageSource source, float amount, boolean sharp) {
        if (!ahead(who, source, 75)) return amount;
        ServerLevel level = (ServerLevel) who.level();
        long now = level.getGameTime();
        if (now - TURNED.getOrDefault(who, -99L) < 6) return Defense.BLOCK;
        if (!sharp) return amount * 0.5F;
        TURNED.put(who, now);
        Entity by = source.getDirectEntity();
        Vec3 at = who.getEyePosition().add(who.getLookAngle().scale(0.8)).add(0, -0.25, 0);
        Fx.at(level, "core/parry", at).dir(who.getLookAngle()).scale(1F).send();
        NkSounds.play(who, "buki.ukenagashi", 1F, 1F);
        if (by instanceof Projectile) by.setDeltaMovement(by.getDeltaMovement().scale(0.1).add(0, 0.2, 0));
        // 流した刃の勢いのまま、次の世界の刻みで斬り返す
        Later.run(level, 1, () -> {
            if (!who.isAlive()) return;
            if (source.getEntity() instanceof LivingEntity foe && foe.distanceToSqr(who) < 25) Hit.by(who).school(School.TAIJUTSU).damage(0).hitstun(10).silent().noCombo().apply(foe);
            Melee.release(who, 1F);
        });
        return Defense.BLOCK;
    }

    /** 回す棒に触れた矢・忍具・術の弾を、狙いの先へ弾き返す */
    private static void fend(LivingEntity who) {
        Vec3 c = who.getEyePosition().add(who.getLookAngle().scale(1.3)).add(0, -0.3, 0);
        for (Entity e : who.level().getEntities(who, AABB.ofSize(c, 3.4, 3.4, 3.4), e -> e instanceof Projectile || e instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile)) {
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 0.02 || v.dot(e.position().subtract(who.getEyePosition())) > 0 || mine(e, who) || e instanceof AbstractArrow a && a.onGround()) continue;
            Guard.reflect(e, who);
            Fx.at((ServerLevel) who.level(), "core/parry", e.position()).dir(who.getLookAngle()).scale(0.7F).send();
            NkSounds.play(who, "buki.hit_wood", 0.9F, 1.35F);
        }
    }

    private static boolean mine(Entity e, LivingEntity who) {
        return e instanceof Projectile p && p.getOwner() == who || e instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile j && j.owner() == who;
    }

    /** 刃の届く前の草や花を刈る */
    private static void mow(MeleeSwing s, double reach, double half) {
        if (half >= 180) {
            Terrain.by(s.level, s.who).clearPlants(s.who.position(), reach);
            return;
        }
        Terrain t = Terrain.by(s.level, s.who);
        for (double d = 1.4; d < reach; d += 1.6) t.clearPlants(s.who.position().add(flat(s).scale(d)), 0.8 + d * 0.35);
    }

    /** 巻き付いた鎖を、少し間を置いて引く */
    private static void reel(MeleeSwing s, LivingEntity target) {
        LivingEntity who = s.who;
        Fx.on(who, "buki/taguri").target(target).params(9).range(64).send();
        NkSounds.play(target, "buki.karamu", 0.9F, 1F);
        double big = target.getBbWidth() * target.getBbHeight();
        boolean fixed = big > 6 || dev.kiso.ninkai.combat.Boss.is(target);
        if (!fixed) target.addEffect(new net.minecraft.world.effect.MobEffectInstance(NkEffects.BOUND, 12, 0, false, false));
        Later.run(s.level, 8, () -> {
            if (!who.isAlive() || !target.isAlive() || who.level() != target.level() || who.distanceToSqr(target) > 18 * 18) return;
            NkSounds.play(who, "buki.taguru", 1F, 1F);
            Vec3 gap = target.position().subtract(who.position());
            double d = gap.horizontalDistance();
            if (d < 1.6) return;
            if (fixed) {
                Vec3 v = gap.normalize().scale(Math.min(1.7, 0.30 + d * 0.17)).add(0, 0.28, 0);
                who.setDeltaMovement(v);
                who.hurtMarked = true;
                who.resetFallDistance();
            } else {
                target.removeEffect(NkEffects.BOUND);
                Vec3 v = gap.scale(-1 / d).scale(Math.min(1.9, 0.18 + (d - 1.4) * 0.23));
                Hit.by(who).school(School.TAIJUTSU).damage(1).push(new Vec3(v.x, 0.26 + Math.min(0.2, -gap.y * 0.05), v.z)).hitstun(10).silent().noCombo().unblockable().apply(target);
            }
        });
    }

    /** 地の裂け目が、前へ順に走る */
    private static void split(MeleeSwing s, List<LivingEntity> struck) {
        Vec3 dir = flat(s), start = s.who.position().add(dir.scale(2.2));
        int n = 4 + Math.round(s.charge * 4);
        float damage = s.charge < 0.3F ? 5F : 7F;
        List<LivingEntity> done = new ArrayList<>(struck);
        double[] y = {s.who.getY()};
        boolean[] stop = {false};
        Later.times(s.level, 2, 2, n, i -> {
            if (stop[0] || !s.who.isAlive()) return;
            Vec3 p = start.add(dir.scale(i * 1.5));
            double g = Targets.groundY(s.level, p.x, y[0] + 0.5, p.z, 1, 3);
            if (Double.isNaN(g)) {
                stop[0] = true;
                return;
            }
            y[0] = g;
            Vec3 at = new Vec3(p.x, g, p.z);
            boolean last = i == n - 1;
            Fx.at(s.level, "buki/jibashiri", at).dir(dir).scale(last ? 1.7F : 0.9F + i * 0.06F).params(last ? 1 : 0).range(80).send();
            NkSounds.play(s.level, at, "taijutsu.ground_slam", last ? 0.9F : 0.45F, last ? 0.8F : 1.1F + i * 0.03F);
            for (LivingEntity t : Targets.cylinder(s.who, s.level, at.add(0, -0.5, 0), last ? 2.0 : 1.35, 2.4)) {
                if (done.contains(t)) continue;
                done.add(t);
                Hit.by(s.who).school(School.TAIJUTSU).weapon(s.weapon).damage(damage * (1 + s.charge * 0.6F)).from(at).dir(dir).knockback(last ? 0.9 : 0.35).launch(last ? 0.62 : 0.46).heavy().sound("buki.hit_kanabou").apply(t);
            }
        });
        if (s.charge >= 1) Terrain.by(s.level, s.who).strength(3).debris(6, 0.25F).trench(start, start.add(dir.scale((n - 1) * 1.5)), 1.1, 1);
    }

    /** 風: 矢と弾を吹き返し、軽い物を飛ばす */
    private static void gale(MeleeSwing s) {
        LivingEntity who = s.who;
        Vec3 eye = who.getEyePosition(), dir = s.aim;
        float reach = 7.5F + s.charge * 1.5F;
        Fx.on(who, "buki/ooaogi").pos(s.point(0.7)).dir(dir).scale(reach).range(80).send();
        for (Entity e : s.level.getEntities(who, AABB.ofSize(eye.add(dir.scale(reach * 0.5)), reach * 1.6, reach * 1.2, reach * 1.6), e -> true)) {
            Vec3 to = e.position().subtract(eye);
            if (to.length() > reach || to.normalize().dot(dir) < 0.55 || mine(e, who)) continue;
            if (e instanceof Projectile || e instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile) Guard.reflect(e, who);
            else if (!(e instanceof LivingEntity) && e.isPushable() || e instanceof net.minecraft.world.entity.item.ItemEntity) {
                e.setDeltaMovement(e.getDeltaMovement().add(dir.scale(0.7)).add(0, 0.25, 0));
                e.hurtMarked = true;
            }
        }
        List<BlockPos> light = new ArrayList<>();
        BlockPos c = BlockPos.containing(who.position());
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-7, -1, -7), c.offset(7, 2, 7))) {
            Vec3 to = Vec3.atCenterOf(b).subtract(eye);
            if (to.length() < reach && to.multiply(1, 0.3, 1).normalize().dot(dir.multiply(1, 0.3, 1).normalize()) > 0.72 && Terrain.isLight(s.level.getBlockState(b))) light.add(b.immutable());
        }
        if (!light.isEmpty()) Terrain.sweepLight(s.level, who, light, dir.scale(0.6).add(0, 0.2, 0));
    }
}
