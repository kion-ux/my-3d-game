package dev.kiso.ninkai.item.soubi;

import static dev.kiso.ninkai.combat.Hit.Style.SLASH;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.buki.BukiStyles;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 銘のある得物の型。手の運びは元の武器を借り、三手目の軌跡と、溜めた一手だけが銘ごとに違う */
public final class MeiStyles {
    /** 元の武器(20)より先に見る */
    private static final int FIRST = 21;

    /** 埋み火: 斬った跡が宙に残って燻り、一拍おいて熾きあがる */
    public static final MeleeStyle OKIBI = MeleeStyles.register(MeleeStyle.of("mei_okibi").priority(FIRST).item(Mei.OKIBI).like(BukiStyles.KATANA).edge("item_r:3,18").whoosh("buki.swing_katana").color(0xFFE9D2)
        .charged(MeleeMove.charged("sword_tame", SLASH).power(2.0).reach(4.9).arc(100).step(1.25).track(9).crowd(1).knockback(0.15).launch(0.08).stamina(9).whoosh("sword.draw"))
        .hooks(new Waza("soubi.haori_homura") {
            @Override
            void third(LivingEntity t, Hit hit) {
                hit.fire(60);
            }

            @Override
            void release(MeleeSwing s) {
                Vec3 at = s.who.position(), dir = flat(s);
                float k = s.charge;
                Fx.on(s.who, "soubi/mei_okibi").pos(at.add(dir.scale(1.0)).add(0, 1.05, 0)).dir(dir).scale(4.4F).params(k).range(80).send();
                NkSounds.play(s.who, "soubi.haori_homura", 0.6F, 0.8F);
                Later.run(s.level, 10, () -> {
                    NkSounds.play(s.level, at.add(dir.scale(2.5)), "soubi.mei_okibi", 1F, 1F);
                    Terrain.by(s.level, s.who).clearPlants(at.add(dir.scale(2.8)), 2.4);
                    if (!s.who.isAlive()) return;
                    for (LivingEntity t : Targets.cone(s.who, at.add(0, 1, 0), dir, 5.6, 58)) Hit.by(s.who).school(School.KATON).damage(5 + 5 * k).from(at).dir(dir).knockback(0.7).launch(0.30).fire(80).heavy().apply(t);
                });
            }
        }).build());

    /** 引き潮: 足もとから潮が広がり、返す波が敵を足もとへ連れ戻す */
    public static final MeleeStyle WASUREJIO = MeleeStyles.register(MeleeStyle.of("mei_wasurejio").priority(FIRST).item(Mei.WASUREJIO).like(BukiStyles.KODACHI).edge("item_r:2.5,13").whoosh("buki.swing_kodachi").color(0xDDF6FA)
        .charged(MeleeMove.charged("kodachi_tame", SLASH).power(1.1).reach(3.7).arc(150).step(0.5).track(6).crowd(0.8).knockback(0.2).stamina(8).again(5))
        .hooks(new Waza("soubi.haori_mio") {
            @Override
            void third(LivingEntity t, Hit hit) {
                hit.effect(NkEffects.WET, 120);
            }

            @Override
            void release(MeleeSwing s) {
                Vec3 at = s.who.position();
                float reach = 6F + s.charge * 1.5F;
                Fx.on(s.who, "soubi/mei_wasurejio").pos(at).dir(flat(s)).scale(reach).range(80).send();
                NkSounds.play(s.who, "soubi.mei_wasurejio", 1F, 1.12F);
                Terrain.by(s.level, s.who).clearPlants(at, reach * 0.8);
                List<LivingEntity> done = new ArrayList<>();
                // 寄せる波: 輪の届いた者から濡れる
                Later.times(s.level, 1, 2, 5, i -> {
                    for (LivingEntity t : Targets.cylinder(s.who, s.level, at.add(0, -1, 0), reach * (i + 1) / 5, 2.8)) {
                        if (done.contains(t)) continue;
                        done.add(t);
                        Hit.by(s.who).school(School.SUITON).damage(2 + 2 * s.charge).from(at).hitstun(8).silent().effect(NkEffects.WET, 160).apply(t);
                    }
                });
                // 返す波
                Later.run(s.level, 13, () -> {
                    NkSounds.play(s.level, at, "soubi.mei_wasurejio", 1F, 0.86F);
                    if (!s.who.isAlive()) return;
                    for (LivingEntity t : done) {
                        Vec3 gap = s.who.position().subtract(t.position());
                        double d = gap.horizontalDistance();
                        if (!t.isAlive() || t.level() != s.level || d < 1.4 || d > reach + 4) continue;
                        double pull = (Boss.is(t) ? 0.35 : 1) * Math.min(1.35, 0.22 + d * 0.16);
                        Hit.by(s.who).school(School.SUITON).damage(2).push(new Vec3(gap.x / d * pull, 0.20, gap.z / d * pull)).hitstun(14).silent().noCombo().apply(t);
                    }
                });
            }
        }).build());

    /** 野分立ち: 薙いだ先に小さな竜巻が立ち、草も矢も敵も巻き上げて前へ歩く */
    public static final MeleeStyle NOWAKI = MeleeStyles.register(MeleeStyle.of("mei_nowaki").priority(FIRST).item(Mei.NOWAKI).like(BukiStyles.NAGINATA).edge("item_r:16,30").whoosh("buki.swing_naginata").color(0xEEFFF6)
        .charged(MeleeMove.charged("nagi_tame", SLASH).power(1.3).reach(5.2).arc(180).step(0.5).track(6).crowd(1).knockback(0.3).launch(0.20).stamina(10).again(6).whoosh("buki.swing_oodachi"))
        .hooks(new Waza("soubi.haori_hayate") {
            @Override
            void third(LivingEntity t, Hit hit) {
                hit.launch(0.26);
            }

            @Override
            void release(MeleeSwing s) {
                Vec3 dir = flat(s), from = s.who.position().add(dir.scale(2.2));
                int life = 34 + Math.round(12 * s.charge);
                Fx.on(s.who, "soubi/mei_nowaki").pos(from).dir(dir).scale(1.9F).params(life, 0.11F).range(96).send();
                NkSounds.play(s.level, from, "soubi.mei_nowaki", 1F, 1F);
                Later.times(s.level, 3, 1, life - 6, i -> {
                    Vec3 at = from.add(dir.scale(i * 0.11));
                    double g = Targets.groundY(s.level, at.x, at.y + 0.5, at.z, 2, 4);
                    Vec3 c = Double.isNaN(g) ? at : new Vec3(at.x, g, at.z);
                    if (i % 4 == 0) {
                        Terrain.by(s.level, s.who).clearPlants(c, 1.8);
                        for (Entity e : s.level.getEntities(s.who, AABB.ofSize(c.add(0, 1.8, 0), 4.4, 4.2, 4.4), e -> e instanceof Projectile p && p.getOwner() != s.who || e instanceof JutsuProjectile j && j.owner() != s.who)) Guard.reflect(e, s.who);
                    }
                    if (i % 5 != 0) return;
                    boolean last = i + 5 >= life - 6;
                    for (LivingEntity t : Targets.cylinder(s.who, s.level, c.add(0, -0.5, 0), 2.1, 4.2)) {
                        Vec3 in = c.subtract(t.position());
                        Vec3 v = last ? dir.scale(0.7).add(0, 0.62, 0) : new Vec3(in.x * 0.22 - in.z * 0.20 + dir.x * 0.1, Boss.is(t) ? 0.05 : 0.24, in.z * 0.22 + in.x * 0.20 + dir.z * 0.1);
                        Hit.by(s.who).school(School.FUTON).damage(last ? 4 : 1.5F).from(c).push(v).hitstun(8).hitstop(0).silent().noCombo().apply(t);
                    }
                });
            }
        }).build());

    /** 寒雷: 駆け抜けて鞘に納めるころ、斬った相手から順に雷が落ちて渡る */
    public static final MeleeStyle YUKIOKOSHI = MeleeStyles.register(MeleeStyle.of("mei_yukiokoshi").priority(FIRST).item(Mei.YUKIOKOSHI).like(BukiStyles.NINJATOU).edge("item_r:4,15").whoosh("buki.swing_ninjatou").color(0xE6E4FF)
        .charged(MeleeMove.charged("ninja_tame", SLASH).power(1.9).reach(4.2).arc(120).step(1.7).track(9).crowd(1).knockback(0.1).launch(0.06).stamina(9).through(4.8).whoosh("sword.draw"))
        .hooks(new Waza("soubi.haori_ikazuchi") {
            @Override
            void third(LivingEntity t, Hit hit) {
                hit.effect(NkEffects.PARALYSIS, 16);
            }

            @Override
            public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
                if (s.move.kind != MeleeMove.Kind.CHARGED) return;
                Fx.on(s.who, "soubi/mei_yukiokoshi").pos(s.who.position()).dir(flat(s)).scale(1F).params(0).range(80).send();
                LivingEntity first = struck.isEmpty() ? Targets.inView(s.who, 9, 40) : struck.get(0);
                if (first == null) return;
                List<LivingEntity> line = Targets.chain(s.who, first, 3 + Math.round(s.charge * 2), 6);
                for (int i = 0; i < line.size(); i++) {
                    LivingEntity t = line.get(i);
                    Later.run(s.level, 7 + i * 3, () -> {
                        if (!t.isAlive() || t.level() != s.level || !s.who.isAlive()) return;
                        Fx.at(s.level, "soubi/mei_yukiokoshi", t.position()).entity(t).dir(new Vec3(0, 1, 0)).scale(1F).params(1).range(96).send();
                        NkSounds.play(s.level, t.position(), "soubi.mei_yukiokoshi", 1F, 1F);
                        Hit.by(s.who).school(School.RAITON).damage(5 + 3 * s.charge).from(t.position().add(0, 4, 0)).effect(NkEffects.PARALYSIS, 24).launch(0.12).heavy().noCombo().apply(t);
                    });
                }
            }
        }).build());

    /** 山起こし: 薙ぎ払った先から、三重の峰が奥へ順にせり上がる */
    public static final MeleeStyle YAMANEMURI = MeleeStyles.register(MeleeStyle.of("mei_yamanemuri").priority(FIRST).item(Mei.YAMANEMURI).like(BukiStyles.OODACHI).edge("item_r:5,27").whoosh("buki.swing_oodachi").color(0xF4EEDC).dust(0x8C7C62)
        .charged(MeleeMove.charged("oodachi_tame", SLASH).power(2.2).reach(5.6).arc(125).step(0.8).track(7.5).crowd(1).knockback(0.5).launch(0.20).stamina(11))
        .hooks(new Waza("soubi.haori_iwao") {
            @Override
            void third(LivingEntity t, Hit hit) {
                hit.stagger(14);
            }

            @Override
            void release(MeleeSwing s) {
                Vec3 at = s.who.position(), dir = flat(s);
                Fx.on(s.who, "soubi/mei_yamanemuri").pos(at).dir(dir).scale(1F + 0.25F * s.charge).range(96).send();
                List<LivingEntity> done = new ArrayList<>();
                Later.times(s.level, 2, 4, 3, i -> {
                    double r = ROW + i * STEP;
                    Vec3 mid = at.add(dir.scale(r));
                    NkSounds.play(s.level, mid, "soubi.mei_yamanemuri", 1F, 1.08F - i * 0.10F);
                    Terrain.by(s.level, s.who).clearPlants(mid, 2.4);
                    if (!s.who.isAlive()) return;
                    for (LivingEntity t : Targets.cone(s.who, at.add(0, 0.8, 0), dir, r + 1.2, 52)) {
                        if (done.contains(t) || t.position().distanceTo(at) < r - 1.6) continue;
                        done.add(t);
                        Hit.by(s.who).school(School.DOTON).damage(6 + 3 * s.charge + i).from(at).dir(dir).knockback(0.4).launch(0.55 + 0.05 * i).stagger(16).heavy().apply(t);
                    }
                });
            }
        }).build());

    /** 山起こしの一重目までの間合いと、峰と峰の間（絵と揃える） */
    public static final double ROW = 2.7, STEP = 1.9;

    private MeiStyles() {}

    static void init() {}

    private static Vec3 flat(MeleeSwing s) {
        Vec3 f = new Vec3(s.aim.x, 0, s.aim.z);
        return f.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, s.who.getYRot()) : f.normalize();
    }

    /** 三手目に系統を乗せ、溜めた一手で銘の技を放つ */
    private abstract static class Waza implements MeleeHooks {
        private final String sound;

        /** @param sound 三手目に重ねる音 */
        Waza(String sound) {
            this.sound = sound;
        }

        void third(LivingEntity target, Hit hit) {}

        void release(MeleeSwing s) {}

        @Override
        public void onStrike(MeleeSwing s) {
            if (s.move.kind == MeleeMove.Kind.CHARGED) release(s);
            else if (isThird(s)) NkSounds.play(s.who, sound, 0.55F, 1.18F);
        }

        @Override
        public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
            if (isThird(s)) third(target, hit);
        }

        private static boolean isThird(MeleeSwing s) {
            return s.step == 3 && s.move.kind == MeleeMove.Kind.NORMAL;
        }
    }
}
