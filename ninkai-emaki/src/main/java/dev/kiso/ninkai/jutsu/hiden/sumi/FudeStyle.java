package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.hiden.HidenItems;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/**
 * 大筆の型「永字八法」。五打で「永」の八画を空へ書く: 点・横・縦・はねと策・掠と啄と磔。
 * 墨があれば画は空に残り、書き上がった字が前へ飛ぶ。当てた画が多いほど字は重い。
 */
public final class FudeStyle {
    public static final String ID = "sumizome/fude";
    /** 一打・締め・溜めで減る墨 */
    private static final int STROKE = 2, SLAM = 6;
    /** 今の連撃で当てた打の数 */
    private static final Map<LivingEntity, Integer> LANDED = new WeakHashMap<>();

    private FudeStyle() {}

    private static MeleeMove stroke(String anim, Hit.Style style, double power, int hit) {
        return MeleeMove.strike(anim, style).power(power).reach(4.0).crowd(1).stamina(3).timing(hit, 0, 0);
    }

    public static void init() {
        MeleeStyles.register(MeleeStyle.of(ID).item(HidenItems.OOFUDE).timing(MeleeStyle.Timing.HEAVY)
            .ground(stroke("fude_ten", Hit.Style.LIGHT, 0.75, 5).arc(50).step(0.34).track(5),
                stroke("fude_yoko", Hit.Style.SLASH, 0.9, 8).arc(120).step(0.24).knockback(0.10),
                stroke("fude_tate", Hit.Style.SLASH, 1.1, 8).arc(70).step(0.28).knockback(0.10).quake(2),
                stroke("fude_hane", Hit.Style.SLASH, 1.0, 7).arc(100).step(0.22).knockback(0.05).launch(0.26),
                MeleeMove.finish("fude_harai", Hit.Style.HEAVY).power(1.7).reach(4.2).arc(130).step(0.40).track(5.5).crowd(1).knockback(0.9).launch(0.22).stamina(7).timing(11, 0, 0))
            .air(MeleeMove.air("fude_air_1", Hit.Style.SLASH).power(0.95).reach(3.8).arc(100).track(6).crowd(0.8).launch(0.18).timing(4, 0, 0),
                MeleeMove.air("fude_air_2", Hit.Style.SLASH).power(1.1).reach(3.8).arc(90).track(6).crowd(0.8).timing(8, 0, 0))
            .slam(MeleeMove.slam("fude_air_3").power(1.9).reach(3.9).arc(80).track(6).crowd(0.9).timing(6, 0, 0))
            .launcher(MeleeMove.launcher("kick_launch").power(1.2).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
            .sprint(MeleeMove.sprint("fude_dash", Hit.Style.SLASH).power(1.4).reach(4.4).arc(110).step(1.2).track(8).crowd(1).knockback(0.8).launch(0.15))
            .charged(MeleeMove.charged("fude_tame", Hit.Style.HEAVY).power(1.9).reach(4.4).arc(130).step(0.7).track(6).crowd(1).knockback(1.4).launch(0.2).stamina(9))
            .edge("item_r:16,28").color(0x26242C).dust(0x3A3742).whoosh("taijutsu.whoosh_heavy").sound("hiden.oofude.hit").flourish("fude_draw", "fude_rest")
            .hooks(new Hooks()).build());
    }

    private static final class Hooks implements MeleeHooks {
        private static boolean wet(MeleeSwing s) {
            return OofudeItem.ink(s.weapon) > 0;
        }

        private static boolean ei(MeleeSwing s) {
            return s.move.anim.equals("fude_harai");
        }

        private static boolean tame(MeleeSwing s) {
            return s.move.anim.equals("fude_tame");
        }

        @Override
        public void onStart(MeleeSwing s) {
            if (s.step == 0) LANDED.remove(s.who);
        }

        @Override
        public void onStrike(MeleeSwing s) {
            if (!wet(s)) return;
            if (s.move.anim.startsWith("fude")) NkSounds.play(s.who, "hiden.fude.kaku", s.move.isFinisher() ? 0.9F : 0.7F, 0.94F + 0.12F * s.who.getRandom().nextFloat());
            if (ei(s)) tobu(s, 4 + 2 * LANDED.getOrDefault(s.who, 0), 10, 1.15F, 1.7);
            else if (tame(s)) tobu(s, 9 + 9 * s.charge, 14, 1.5F, 2.4);
        }

        @Override
        public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
            if (!s.move.anim.startsWith("fude") || !wet(s)) return;
            hit.plain();
            Vec3 at = Hit.contact(target, s.who.getEyePosition());
            Fx.at(s.level, "hiden/fude/hit", at).dir(s.aim).params(s.move.isFinisher() || tame(s) ? 1.7F : 1.1F).range(40).send();
            if (ei(s)) hit.effect(MobEffects.BLINDNESS, 40);
        }

        @Override
        public void onHit(MeleeSwing s, LivingEntity target, Hit.Result result) {
            SumiShimi.burst(s.who, target, 4);
        }

        @Override
        public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
            if (!struck.isEmpty()) LANDED.merge(s.who, 1, Integer::sum);
        }

        @Override
        public void onEnd(MeleeSwing s, boolean cut) {
            if (!cut) OofudeItem.spend(s.who, s.move.isFinisher() || tame(s) ? SLAM : STROKE);
        }
    }

    /** 書いた字を前へ飛ばす。印を捺す 6 tick の間があり、壁で止まる */
    private static void tobu(MeleeSwing s, float damage, double reach, float speed, double radius) {
        LivingEntity who = s.who;
        ServerLevel level = s.level;
        Vec3 dir = s.aim.multiply(1, 0, 1).normalize();
        Fx.on(who, "hiden/fude/fly").dir(dir).params(speed, (float) reach).range(64).send();
        float amount = (float) (damage * CombatConfig.taijutsu());
        Set<LivingEntity> done = new HashSet<>();
        Vec3[] at = {who.position().add(0, 1.3, 0).add(dir.scale(1.6))};
        Vec3 end = level.clip(new ClipContext(at[0], at[0].add(dir.scale(reach + 1.6)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getLocation();
        double far = end.distanceTo(at[0]);
        double[] gone = {0};
        Later.run(level, 8, () -> NkSounds.play(who, "hiden.fude.tobu", 1F, 1F));
        Later.repeat(level, 8, i -> {
            if (!who.isAlive() || who.level() != level) return false;
            Vec3 next = at[0].add(dir.scale(Math.min(speed, far - gone[0])));
            for (LivingEntity t : Targets.capsule(who, level, at[0], next, radius)) {
                if (!done.add(t)) continue;
                Hit.by(who).damage(amount).from(at[0]).dir(dir).style(Hit.Style.HEAVY).hitstop(2).knockback(1.1).launch(0.24).plain().sound("hiden.oofude.hit").effect(MobEffects.BLINDNESS, 40)
                    .then((x, r) -> {
                        if (r.landed()) SumiShimi.burst(who, x, 5);
                    }).apply(t);
                Fx.at(level, "hiden/fude/hit", Targets.center(t)).dir(dir).params(1.7F).range(48).send();
            }
            at[0] = next;
            gone[0] += speed;
            return gone[0] < far;
        });
    }
}
