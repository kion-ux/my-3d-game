package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.Patterns;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.tool.Caltrops;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;

/** 職能ごとに一つの見せ技。必ず予告があり、返し方がある */
public final class Signatures {
    private Signatures() {}

    /** 見せ技。threatens の間、ほかの者は打たない */
    abstract static class Move extends Act {
        protected final LivingEntity foe;

        Move(Shinobi me, LivingEntity foe) {
            super(me);
            this.foe = foe;
        }

        boolean threatens() {
            return true;
        }
    }

    /** 今の間合いで出せるなら作る */
    @Nullable
    static Act make(Shinobi me, LivingEntity foe) {
        double d = foe.distanceTo(me);
        boolean level = Math.abs(foe.getY() - me.getY()) < 2.5;
        return switch (me.profile().signature()) {
            case "makibishi" -> d < 4.5 && me.onGround() ? new Maki(me, foe) : null;
            case "kasumi" -> d < 6 ? new Kasumi(me, foe) : null;
            case "kagewatari" -> d > 4 && d < 15 && me.onGround() && foe.onGround() ? new Kagewatari(me, foe) : null;
            case "jiwari" -> d > 4 && d < 11 && level ? jiwari(me, foe) : null;
            case "kuronawa" -> d > 4.5 && d < 11 && level ? new Kuronawa(me, foe) : null;
            case "sunakake" -> d < 4 && level ? new Sunakake(me, foe) : null;
            case "oomawashi" -> d < 6.5 && level ? new Oomawashi(me, foe) : null;
            case "kyokusha" -> d > 7 && d < 28 && me.level().canSeeSky(foe.blockPosition().above(2)) ? new Kyokusha(me, foe) : null;
            case "toki" -> d > 4 ? new Toki(me, foe) : null;
            default -> null;
        };
    }

    /** 受けられない攻めの予告。頭上の一字と朱の輪・太鼓 */
    private static void warn(Shinobi me, LivingEntity foe, Beat.Kind kind, int ticks) {
        Midare.warn(me, kind, ticks);
        Fx.on(me, "clash/warn").dir(Steps.to(me, foe)).params(ticks, kind.ordinal()).range(48).send();
        NkSounds.play(me, "hajiki.taiko", 1F, 1F);
    }

    // ------------------------------------------------------------ 下っ端: 撒き逃げ

    /** 跳び退きながら足元へ撒菱をばらまく。追えば踏む。横から回れ */
    private static final class Maki extends Move {
        private final Act back;

        Maki(Shinobi me, LivingEntity foe) {
            super(me, foe);
            back = new Acts.Dash(me, Steps.to(foe, me), 4.6, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 1) {
                NkAnim.play(me, "cast_sweep_down", 1.6F);
                NkSounds.play(me, "item.makibishi_throw", 0.9F, 1F);
                Vec3 to = Steps.to(me, foe);
                for (int i = 0; i < 3; i++) {
                    Vec3 v = to.yRot((i - 1) * 0.55F).scale(0.16 + 0.06 * me.getRandom().nextDouble()).add(0, 0.16, 0);
                    level().addFreshEntity(new Caltrops(me, me.position().add(0, 0.9, 0), v));
                }
            }
            return back.step();
        }

        @Override
        boolean threatens() {
            return false;
        }
    }

    // ------------------------------------------------------------ 術者: 霞の足

    /** 白い煙を残して味方の後ろへ移る。間合いを詰めた者への返し */
    private static final class Kasumi extends Move {
        Kasumi(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                NkAnim.play(me, "cast_clap", 1.4F);
                NkSounds.play(me, "people.kasumi", 0.8F, 1F);
            }
            if (t < 7) return true;
            if (t == 7) {
                Vec3 away = Steps.to(foe, me);
                for (int i = 0; i < 12; i++) {
                    Vec3 to = Steps.ground(me, me.position().add(away.yRot((me.getRandom().nextFloat() - 0.5F) * (1 + i * 0.25F)).scale(8 + me.getRandom().nextInt(4))), 4, 5);
                    if (to == null || !Steps.clear(me, to.add(0, 1.5, 0), foe.getEyePosition())) continue;
                    Fx.at(level(), "core/smoke_poof", me.position().add(0, 0.8, 0)).scale(1.2F).send();
                    Vec3 look = Steps.flat(foe.position().subtract(to));
                    Mobility.blink(me, to, (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG), 0F, 0);
                    Fx.at(level(), "move/reappear", to).dir(look).entity(me).send();
                    break;
                }
            }
            return t < 12;
        }

        @Override
        boolean threatens() {
            return false;
        }
    }

    // ------------------------------------------------------------ 影走り: 影渡り

    /** 足元の影へ沈み、墨の染みになって地を走り、背後から突く。染みを目で追えば振り向ける */
    private static final class Kagewatari extends Move {
        private static final int SINK = 8, RUN = 26;
        private Vec3 from = Vec3.ZERO;

        Kagewatari(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                from = me.position();
                Steps.still(me);
                Steps.face(me, foe.getEyePosition());
                NkAnim.play(me, "teki_shizumu");
                NkSounds.play(me, "people.kage_shizumu", 0.9F, 1F);
                Fx.at(level(), "people/kage", from).entity(me).target(foe).params(SINK, RUN).range(48).send();
            }
            me.setDeltaMovement(0, me.getDeltaMovement().y, 0);
            if (t == SINK) {
                me.setInvisible(true);
                Mobility.iframes(me, RUN + 4);
            }
            if (t < SINK + RUN) return true;
            if (t == SINK + RUN) {
                me.setInvisible(false);
                Vec3 back = Vec3.directionFromRotation(0, foe.yBodyRot).scale(-1.7), to = null;
                for (float turn : new float[] {0, 0.6F, -0.6F, 1.3F, -1.3F, 2.2F, -2.2F}) {
                    to = Steps.ground(me, foe.position().add(back.yRot(turn)), 1.5, 3);
                    if (to != null) break;
                }
                if (to == null || !Allies.canHarm(me, foe)) return false;
                Vec3 look = Steps.flat(foe.position().subtract(to));
                Mobility.blink(me, to, (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG), 0F, 0);
                NkSounds.play(me, "people.kage_deru", 1F, 1F);
                Acts.open(me, foe, Patterns.get(me.getRandom().nextFloat() < me.skill() ? "kasumi_tsuki" : "kasumi"));
                return false;
            }
            return false;
        }

        @Override
        public void stop(boolean cut) {
            me.setInvisible(false);
        }

        @Override
        public boolean breakable() {
            return t < SINK;
        }
    }

    // ------------------------------------------------------------ 剛力: 地割り

    @Nullable
    private static Act jiwari(Shinobi me, LivingEntity foe) {
        Vec3 to = Steps.ground(me, foe.position(), 1.5, 4);
        return to == null ? null : new Jiwari(me, foe, to);
    }

    /** 高く跳んで、朱の輪の落ちる所へ拳を落とす。跳ぶか、輪の外へ */
    private static final class Jiwari extends Acts.Leap {
        private static final float R = 3.6F;
        private final LivingEntity foe;

        Jiwari(Shinobi me, LivingEntity foe, Vec3 to) {
            super(me, to, 4.6, null, false);
            this.foe = foe;
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                me.voice("effort", 1F);
                warn(me, foe, Beat.Kind.SWEEP, 38);
            }
            if (t == 4) Fx.at(level(), "people/shirushi", to).scale(R).params(Steps.arc(me.position(), to, 4.6) == null ? 34 : Steps.arc(me.position(), to, 4.6).ticks()).range(48).send();
            return super.tick();
        }

        @Override
        protected void flying(int left) {
            if (left == 9) NkAnim.play(me, dev.kiso.ninkai.combat.melee.MeleeStyles.of(me).armed ? "oomono_slam" : "tai_tentsui", 1F);
        }

        @Override
        protected void landed() {
            Fx.at(level(), "melee/jiware", me.position()).dir(me.getLookAngle()).entity(me).scale(R).params(0, 1).range(48).send();
            NkSounds.play(me, "taijutsu.ground_slam", 1.2F, 0.95F);
            for (LivingEntity e : Targets.cylinder(me, level(), me.position().subtract(0, 0.6, 0), R, 1.8)) {
                // 宙にいれば当たらない
                if (!e.onGround() && e.getY() > me.getY() + 0.35) continue;
                me.strike(1.15F).school(dev.kiso.ninkai.jutsu.School.TAIJUTSU).unblockable().heavy().knockback(0.9).launch(0.42).sound("taijutsu.hit_heavy").apply(e);
            }
        }

        @Override
        protected int rest() {
            return 26; // 拳が地に刺さったまま。ここが隙
        }
    }

    // ------------------------------------------------------------ 組頭: 黒縄

    /** 黒い縄を頭上で回し、投げて絡め、手元へ引き寄せる。瞬身で横へ抜ける */
    private static final class Kuronawa extends Move {
        private static final int WIND = 20;
        private Vec3 dir = Vec3.ZERO;

        Kuronawa(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                warn(me, foe, Beat.Kind.GRAB, WIND + 3);
                NkAnim.play(me, "teki_nawa");
                Fx.on(me, "people/nawa_mawasu").params(WIND).range(48).send();
                NkSounds.play(me, "people.nawa_mawasu", 1F, 1F);
                me.voice("effort", 0.8F);
            }
            if (t < WIND - 4) Steps.face(me, foe.getEyePosition());
            if (t == WIND - 4) dir = Steps.to(me, foe);
            if (t == WIND) {
                Vec3 from = me.position().add(0, 1.2, 0), to = from.add(dir.scale(11));
                LivingEntity got = null;
                if (NinjaStatus.of(foe).move != MoveState.DASH && !Mobility.hasIframes(foe)) {
                    for (LivingEntity e : Targets.capsule(me, level(), from, to, 0.75)) {
                        if (e == foe) {
                            got = e;
                            break;
                        }
                    }
                }
                Fx.on(me, "people/nawa").pos(from).dir(dir).target(got != null ? got : foe).params(got != null ? 1 : 0, 11).range(48).send();
                NkSounds.play(me, "people.nawa_nageru", 1F, 1F);
                if (got == null) return true;
                me.strike(0.35F).unblockable().style(Hit.Style.LIGHT).knockback(0).effect(NkEffects.BOUND, 16).stagger(10).sound("people.nawa_shimaru").apply(got);
                LivingEntity g = got;
                Later.run(level(), 3, () -> {
                    if (!g.isAlive() || !me.isAlive()) return;
                    Vec3 pull = me.position().add(Steps.to(me, g).scale(1.9)).subtract(g.position());
                    Mobility.launch(g, new Vec3(pull.x * 0.24, 0.26, pull.z * 0.24), 30);
                    g.hurtMarked = true;
                });
                caught = true;
            }
            if (caught && t == WIND + 11) {
                Acts.open(me, foe, Patterns.get("nawa_nai"));
                return false;
            }
            return t < WIND + 24; // 外せば手繰る間が隙になる
        }

        private boolean caught;

        @Override
        public void stop(boolean cut) {
            NkAnim.stop(me, "teki_nawa");
        }
    }

    // ------------------------------------------------------------ 野盗: 砂かけ

    /** 足元の砂を蹴り上げて目を潰す。身を引くか、背ければ効かない */
    private static final class Sunakake extends Move {
        Sunakake(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                Steps.face(me, foe.getEyePosition());
                NkAnim.play(me, "teki_sunakake");
                me.voice("hm", 0.9F);
            }
            if (t == 11) {
                Vec3 dir = Steps.to(me, foe), from = me.position().add(dir.scale(0.5));
                Fx.at(level(), "people/suna", from).dir(dir).entity(me).send();
                NkSounds.play(me, "people.suna", 1F, 1F);
                for (LivingEntity e : Targets.cone(me, me.getEyePosition(), dir, 4.2, 34)) {
                    Vec3 back = me.getEyePosition().subtract(e.getEyePosition()).normalize();
                    if (back.dot(e.getLookAngle()) < 0.2 || Mobility.hasIframes(e)) continue;
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 34, 0, false, false, true), me);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, false), me);
                    Midare.add(e, 8F, me);
                }
            }
            if (t == 18 && foe.distanceToSqr(me) < 16) {
                Acts.open(me, foe, Patterns.get("ara_uchi"));
                return false;
            }
            return t < 18;
        }
    }

    // ------------------------------------------------------------ 金棒: 大車

    /** 金棒の重さに体を預けて三回りしながら迫る。跳べば足の下を抜ける */
    private static final class Oomawashi extends Move {
        private static final int WIND = 16, TURN = 11;
        private final Set<Integer> now = new HashSet<>();

        Oomawashi(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            int k = t - WIND, turn = Math.floorDiv(k, TURN), at = Math.floorMod(k, TURN);
            if (t == 0) {
                Steps.still(me);
                NkAnim.play(me, "teki_oomawashi");
                me.voice("effort", 1F);
            }
            if (t < WIND) Steps.face(me, foe.getEyePosition());
            if (turn >= 0 && turn < 3) {
                if (at == 0) {
                    now.clear();
                    warn(me, foe, Beat.Kind.SWEEP, 7);
                    NkSounds.play(me, "taijutsu.whoosh_heavy", 1F, 0.7F + turn * 0.06F);
                }
                Vec3 d = Steps.to(me, foe);
                double gap = foe.distanceTo(me);
                me.setDeltaMovement(d.x * (gap > 1.8 ? 0.17 : 0), me.getDeltaMovement().y, d.z * (gap > 1.8 ? 0.17 : 0));
                if (at >= 5 && at <= 8) {
                    Fx.on(me, "people/oomawashi").params(at).range(48).send();
                    for (LivingEntity e : Targets.cylinder(me, level(), me.position(), 3.3, 1.6)) {
                        if (e.getY() > me.getY() + 0.35 || !now.add(e.getId())) continue;
                        me.strike(0.7F).unblockable().heavy().knockback(1.1).launch(0.25).sound("taijutsu.hit_heavy").apply(e);
                    }
                }
                return true;
            }
            // 目が回って膝に手をつく
            return k < TURN * 3 + 26;
        }

        @Override
        public void stop(boolean cut) {
            NkAnim.stop(me, "teki_oomawashi");
        }
    }

    // ------------------------------------------------------------ 弓手: 曲射

    /** 天へ続けて射て、印の上へ降らせる。立ち止まらなければ当たらない */
    private static final class Kyokusha extends Move {
        private static final int WIND = 18, N = 5;

        Kyokusha(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                me.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
                NkSounds.play(me, "people.yumi_hiku", 1F, 0.85F);
            }
            Steps.face(me, me.getEyePosition().add(Steps.to(me, foe).scale(3)).add(0, 6, 0));
            if (t >= WIND && (t - WIND) % 4 == 0 && (t - WIND) / 4 < N) {
                if (t == WIND) me.stopUsingItem();
                NkSounds.play(me, "people.yumi_hanatsu", 0.9F, 1.1F);
                Vec3 v = foe.position().subtract(foe.xOld, foe.yOld, foe.zOld);
                int i = (t - WIND) / 4;
                Vec3 at = foe.position().add(v.multiply(16, 0, 16)).add((me.getRandom().nextDouble() - 0.5) * (i == 0 ? 0.4 : 3.4), 0, (me.getRandom().nextDouble() - 0.5) * (i == 0 ? 0.4 : 3.4));
                Vec3 g = Steps.ground(me, at, 3, 6), hit = g == null ? at : g;
                Fx.at(level(), "people/shirushi", hit).scale(0.75F).params(25).range(48).send();
                Later.run(level(), 19, () -> {
                    Arrow a = new Arrow(EntityType.ARROW, me.level());
                    a.setOwner(me);
                    a.setPos(hit.x, hit.y + 14, hit.z);
                    a.shoot(0, -1, 0, 2.4F, 0.6F);
                    a.setBaseDamage(me.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.3);
                    a.pickup = AbstractArrow.Pickup.DISALLOWED;
                    me.level().addFreshEntity(a);
                });
            }
            return t < WIND + N * 4 + 8;
        }

        @Override
        public void stop(boolean cut) {
            me.stopUsingItem();
        }

        @Override
        boolean threatens() {
            return false;
        }
    }

    // ------------------------------------------------------------ 大将: 鬨の声

    /** 得物を掲げて吠える。聞いた仲間は昂り、大将はそのまま突っ込む */
    private static final class Toki extends Move {
        Toki(Shinobi me, LivingEntity foe) {
            super(me, foe);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                Steps.face(me, foe.getEyePosition());
                NkAnim.play(me, "teki_toki");
            }
            if (t == 9) {
                me.voice("roar", 1.6F);
                Fx.on(me, "people/toki").range(48).send();
                me.fury(200);
                for (Shinobi s : me.comrades(16)) {
                    s.fury(200);
                    Later.run(level(), 4 + s.getRandom().nextInt(10), () -> {
                        if (s.isAlive()) s.voice("alarm", 0.8F);
                    });
                }
            }
            if (t == 28) {
                Act drop = Acts.dropStrike(me, foe);
                if (drop != null && foe.distanceTo(me) < 13) Later.run(level(), 0, () -> {
                    if (me.isAlive() && !me.acting()) me.act(drop);
                });
                return false;
            }
            return true;
        }

        @Override
        boolean threatens() {
            return t > 9;
        }
    }
}
