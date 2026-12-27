package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂帆。
 * 題: 反った船首と二股の帆柱を持つ砂の小舟。陸を海のように帆走する。
 * 流れ: 足もとの砂が盛り上がって舟になり、帆が上から落ちて開く → 前へ進むほど帆がはらんで速くなり、坂で跳ねる → 曲がると外側の船べりから砂の波が立って敵に浴びせる → 錨を投げて引っかけ、急に回りこむ。帆をはらませて突風の一押し → 降りると舟は砂に還る。
 * 見せ場: 三人称は、錨の縄がぴんと張って舟が弧を描き、砂の壁が立つ所。一人称は、二股の帆柱のあいだに行く手が開け、船首が坂で空を向く所。
 * 体の動きは操作する側で計算する（client/jutsu/saton/SunahoRide）。ここは当たりと後始末だけを受け持つ。
 */
public final class Sunaho extends Jutsu {
    public static final ResourceLocation MODE = NkId.of("sunaho");
    /** 甲板の高さ。乗り手の足はここに浮く */
    public static final double KANPAN = 0.62;
    /** 錨の届く先 / 引っかかっている長さ / 突風の次まで */
    public static final double NAGASA = 9;
    public static final int KAKARU = 24, TSUGI = 30, KAZE = 46;

    public Sunaho(Properties p) {
        super(p);
    }

    private static final class Fune {
        @Nullable JutsuZone tai;
        Vec3 last = Vec3.ZERO, way = Vec3.ZERO;
        int now, ikari, kaze, nami, mizu;
        final Map<Integer, Long> hit = new HashMap<>();
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        LivingEntity w = ctx.caster;
        if (w.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.saton.sunaho.noru"));
        return !w.isInWater() && !w.isInLava() || ctx.fail(Component.translatable("jutsu.ninkai.saton.sunaho.mizu"));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Fune s = ctx.data(Fune.class, Fune::new);
        s.last = ctx.caster.position();
        s.tai = JutsuZone.make(ctx, "saton/sunaho/fune").cylinder(1.6F, 2.4F).life(1_000_000).fade(26).attach(ctx.caster).place();
        ctx.sound("saton.sunaho.tatsu", 1.3F, 1F);
        ctx.later(8, () -> NkAnim.play(ctx.caster, "sunaho"));
    }

    @Override
    public JutsuMode mode() { return new Mode(); }

    private static final class Mode extends JutsuMode {
        @Override public ResourceLocation id() { return MODE; }

        @Override public List<Slot> slots() { return List.of(slot(1), slot(2)); }

        @Override public boolean prefersThirdPerson() { return true; }

        private static Slot slot(int n) {
            return new Slot("mode.ninkai.sunaho.slot" + n, NkId.of("textures/jutsu/mode/sunaho_" + n + ".png"));
        }

        @Override
        public void tick(ServerPlayer p, int slot, int ticks) {
            JutsuContext ctx = CastManager.modeContext(p);
            Fune s = ctx == null ? null : ctx.data(Fune.class);
            if (s == null) return;
            if (s.tai == null || s.tai.isRemoved() || p.isPassenger() || p.isFallFlying() || p.isInWater() || p.isInLava()) {
                CastManager.exitMode(p);
                return;
            }
            s.now = ticks;
            hashiru(ctx, s, p);
        }

        @Override
        public void primary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Fune s = ctx == null ? null : ctx.data(Fune.class);
            if (!pressed || s == null || s.tai == null || s.now < 10) return;
            if (slot == 0) ikari(ctx, s);
            else kaze(ctx, s);
        }

        @Override
        public void exit(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            Fune s = ctx == null ? null : ctx.data(Fune.class);
            if (s == null || s.tai == null) return;
            s.tai.finish();
            NkAnim.stop(p, "sunaho");
            Mobility.noFall(p, 40);
            if (!ctx.aborted()) ctx.sound("saton.sunaho.kuzure", 1.2F, 1F);
        }
    }

    /** 走っている間の当たり: 船首が掻き分け、曲がる外側へ砂の波を浴びせる */
    private static void hashiru(JutsuContext ctx, Fune s, ServerPlayer who) {
        who.resetFallDistance();
        ((ServerFlyingAccess) who.connection).ninkai$aboveGroundTicks(0);
        Vec3 at = who.position(), step = at.subtract(s.last);
        s.last = at;
        double v = step.horizontalDistance();
        if (v > 3) return; // 瞬身などで跳んだ
        // 水の上では舟が崩れる
        BlockPos under = BlockPos.containing(at.x, at.y - 0.9, at.z);
        if (!ctx.level.getFluidState(under).isEmpty()) {
            if (++s.mizu > 3) CastManager.exitMode(who);
            return;
        }
        s.mizu = 0;
        Vec3 way = v > 0.03 ? new Vec3(step.x / v, 0, step.z / v) : s.way;
        double cross = s.way.z * way.x - s.way.x * way.z, turn = Math.toDegrees(Math.asin(Mth.clamp(cross, -1, 1)));
        s.way = way;
        if (v < 0.2) return;
        long now = ctx.level.getGameTime();
        for (LivingEntity t : ctx.enemies(at.add(way.scale(1.7)).subtract(0, 0.2, 0), 1.7)) {
            if (s.hit.getOrDefault(t.getId(), 0L) > now) continue;
            s.hit.put(t.getId(), now + 14);
            Vec3 side = new Vec3(-way.z, 0, way.x), off = t.position().subtract(at);
            Hit.of(ctx).share((float) Math.min(0.62, 0.25 + 0.4 * v)).dir(way.add(side.scale(Math.signum(off.dot(side)) * 0.8)).normalize()).knockback(0.5 + v).launch(0.34).apply(t);
            ctx.fx("ataru", Targets.center(t)).dir(way).send();
            ctx.soundAt(Targets.center(t), "saton.sunaho.ataru", 1.2F, 1F);
        }
        // 曲がり: 進む向きが急に変わったら、外側へ砂の波が立つ
        if (s.nami > 0) s.nami--;
        else if (Math.abs(turn) > 3.6 && v > 0.32) {
            s.nami = 5;
            int out = turn > 0 ? 1 : -1; // 正 = 左へ曲がった → 外は右
            Vec3 o = new Vec3(-way.z, 0, way.x).scale(out);
            ctx.fxOn("nami").dir(o).params((float) Math.min(1, Math.abs(turn) / 11 * (0.5 + v)), out).send();
            ctx.sound("saton.sunaho.nami", 0.9F, 1F);
            ctx.later(2, () -> {
                for (LivingEntity t : ctx.enemies(at.add(o.scale(2.7)).subtract(way.scale(0.4)), 2.7)) {
                    if (s.hit.getOrDefault(t.getId(), 0L) > ctx.level.getGameTime()) continue;
                    s.hit.put(t.getId(), ctx.level.getGameTime() + 10);
                    Hit.of(ctx).share(0.46F).dir(o).knockback(0.9).launch(0.30).stagger(10).apply(t);
                }
            });
        }
    }

    /** 錨: 見ている先へ投げ、引っかかった所を軸に、舟ごと回る */
    private static void ikari(JutsuContext ctx, Fune s) {
        if (s.now < s.ikari) return;
        s.ikari = s.now + TSUGI + KAKARU;
        LivingEntity who = ctx.caster;
        Vec3 look = who.getLookAngle().multiply(1, 0, 1).normalize(), way = s.way.lengthSqr() < 0.1 ? look : s.way, side = new Vec3(-way.z, 0, way.x);
        // まっすぐ前を見ている時は、右前へ
        double k = look.dot(side);
        Vec3 dir = way.scale(0.45).add(side.scale(k < -0.12 ? -1 : 1)).normalize();
        LivingEntity prey = ctx.target(NAGASA + 3, 16);
        Vec3 to = prey != null ? prey.position() : who.position().add(dir.scale(NAGASA));
        Vec3 at = ctx.groundOr(to.add(0, 1, 0), 3, 6);
        ctx.anim("sunaho_ikari");
        ctx.fxOn("ikari").target(at).send();
        ctx.sound("saton.sunaho.nageru", 1.1F, 1F);
        ctx.later(6, () -> {
            for (LivingEntity t : ctx.enemies(at, 1.8)) Hit.of(ctx).share(0.6F).from(who.position()).knockback(-0.5).launch(0.25).stagger(16).apply(t);
            ctx.soundAt(at, "saton.sunaho.kakaru", 1.5F, 1F);
        });
    }

    /** 帆をはらませて一押し。前の敵は風で脇へ吹きのける */
    private static void kaze(JutsuContext ctx, Fune s) {
        if (s.now < s.kaze) return;
        s.kaze = s.now + KAZE;
        LivingEntity who = ctx.caster;
        Vec3 way = who.getLookAngle().multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
        ctx.anim("sunaho_kaze");
        ctx.sound("saton.sunaho.kaze", 1.5F, 1F);
        ctx.fxOn("kaze").dir(way).send();
        ctx.later(4, () -> {
            Vec3 at = who.position();
            for (LivingEntity t : ctx.enemies(at.add(way.scale(4)), 4.2)) {
                Vec3 d = t.position().subtract(at);
                if (d.dot(way) < 0) continue;
                Hit.of(ctx).share(0.40F).dir(way.scale(0.7).add(side.scale(d.dot(side) >= 0 ? 0.8 : -0.8)).normalize()).knockback(1.25).launch(0.32).apply(t);
            }
        });
    }
}
