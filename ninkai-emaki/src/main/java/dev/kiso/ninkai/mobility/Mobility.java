package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.mobility.MobilityNet.CommandPayload;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 他分野（術・戦闘・NPC）が体を動かすための窓口。すべてサーバー側で呼ぶ。プレイヤーにもモブにも使える。
 * プレイヤーの動きは本人のクライアントが計算するため、{@code setDeltaMovement} ではなくここを通すこと。
 */
public final class Mobility {
    /** これらの状態異常の間は瞬身・跳躍・壁の動きができない（combat が登録する） */
    private static final List<String> BINDING = List.of("bound", "frozen", "paralysis", "slumber", "stagger");

    private Mobility() {}

    // ------------------------------------------------------------ 動かす

    /** 初速 v で打ち出す。落下ダメージは graceTicks の間なし。跳躍・突進の終わり・打ち上げに使う */
    public static void launch(LivingEntity who, Vec3 v, int graceTicks) {
        noFall(who, graceTicks);
        if (who instanceof ServerPlayer p) {
            send(p, MoveCommand.LAUNCH, v, 0F, 0);
        } else {
            who.setDeltaMovement(v);
            who.hasImpulse = true;
        }
    }

    /**
     * 一定速度の突進（重力なし・モブをすり抜ける・壁では滑る）。
     * @param velocity ブロック/tick
     * @param keep 終わった後に残す速度の割合 0..1
     */
    public static void rush(LivingEntity who, Vec3 velocity, int ticks, float keep) {
        noFall(who, ticks + 40);
        if (who instanceof ServerPlayer p) {
            p.getData(MobilityInit.RUNTIME).rushUntil = p.level().getGameTime() + ticks + 10;
            send(p, MoveCommand.RUSH, velocity, keep, ticks);
        } else {
            who.setDeltaMovement(velocity);
            who.hasImpulse = true;
        }
    }

    /** ticks の間、その場から動けなくする（自分の術の硬直用。敵の拘束は状態異常 bound を使う）。0 で解除 */
    public static void root(LivingEntity who, int ticks) {
        if (who instanceof ServerPlayer p) send(p, MoveCommand.ROOT, Vec3.ZERO, 0F, ticks);
        else if (who instanceof Mob m) m.getNavigation().stop();
    }

    /** 滑空。オンの間は落下がゆるみ、向いた方へ流れる（しゃがむと急降下）。{@link MoveState#GLIDE} になる */
    public static void glide(ServerPlayer player, boolean on) {
        player.getData(MobilityInit.RUNTIME).glide = on;
        send(player, MoveCommand.GLIDE, Vec3.ZERO, on ? 1F : 0F, 0);
    }

    /** 空中跳躍と空中瞬身を回復させる（敵を踏んだ・術で浮いた時のごほうび） */
    public static void refreshAir(ServerPlayer player) {
        MobilityRuntime rt = player.getData(MobilityInit.RUNTIME);
        rt.airJumpsUsed = 0;
        rt.airDashUsed = false;
        send(player, MoveCommand.REFRESH, Vec3.ZERO, 0F, 0);
    }

    /**
     * 瞬間移動。カメラは滑らかに追いつき、着いた先で hoverTicks だけ宙に留まる。
     * @return 行き先に体が入らなければ false（何もしない）
     */
    public static boolean blink(LivingEntity who, Vec3 to, float yaw, float pitch, int hoverTicks) {
        if (!fits(who, to)) return false;
        who.fallDistance = 0F;
        noFall(who, hoverTicks + 40);
        if (who instanceof ServerPlayer p) {
            p.connection.teleport(to.x, to.y, to.z, yaw, pitch);
            p.setDeltaMovement(Vec3.ZERO);
            send(p, MoveCommand.BLINKED, new Vec3(0, pitch, 0), yaw, hoverTicks);
        } else {
            who.moveTo(to.x, to.y, to.z, yaw, pitch);
            who.setYHeadRot(yaw);
            who.setDeltaMovement(Vec3.ZERO);
        }
        return true;
    }

    // ------------------------------------------------------------ 守る

    /** ticks の間、攻撃を受けない（奈落・/kill・窒息・溺れなどは防がない） */
    public static void iframes(LivingEntity who, int ticks) {
        MobilityRuntime rt = who.getData(MobilityInit.RUNTIME);
        rt.invulnerableUntil = Math.max(rt.invulnerableUntil, who.level().getGameTime() + ticks);
    }

    public static boolean hasIframes(LivingEntity who) {
        return who.getData(MobilityInit.RUNTIME).invulnerableUntil > who.level().getGameTime();
    }

    /** ticks の間、落下ダメージを受けない */
    public static void noFall(LivingEntity who, int ticks) {
        MobilityRuntime rt = who.getData(MobilityInit.RUNTIME);
        rt.noFallUntil = Math.max(rt.noFallUntil, who.level().getGameTime() + ticks);
        who.fallDistance = 0F;
    }

    // ------------------------------------------------------------ 変わり身

    /**
     * 変わり身。元の場所に煙と丸太を残し、attacker の背後か頭上へ移る。術「空蝉」とNPCもこれを使う。
     * チャクラ・再使用時間は呼び出し側で扱う。
     * @return 移れる場所が無ければ false
     */
    public static boolean substitute(LivingEntity who, @Nullable LivingEntity attacker) {
        ServerLevel level = (ServerLevel) who.level();
        Vec3 from = who.position();
        Vec3 to = substituteSpot(who, attacker);
        if (to == null) return false;
        Vec3 look = who.getLookAngle();
        // 相手の胴を見る向きで現れる。次の一手をすぐ当てられるように
        Vec3 face = attacker != null ? attacker.position().add(0, attacker.getBbHeight() * 0.6, 0) : from.add(0, 1, 0);
        Vec3 d = face.subtract(to.add(0, who.getEyeHeight(Pose.STANDING), 0));
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F;
        float pitch = Mth.clamp((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), -80F, 80F);
        boolean airborne = to.y > (attacker != null ? attacker.getY() : from.y) + 1.0;
        if (!blink(who, to, yaw, pitch, airborne ? 7 : 0)) return false;
        iframes(who, 14);
        who.clearFire();
        Fx.at(level, "ninpo/utsusemi/poof", from).dir(look).entity(who).send();
        Fx.at(level, "move/reappear", to).dir(d.normalize()).entity(who).send();
        dev.kiso.ninkai.anim.NkAnim.play(who, "substitute");
        NkSounds.play(level, from, "move.substitute", 1F, 1F, 0.05F);
        if (attacker instanceof Mob m) {
            // 相手は一瞬、丸太のほうを見失ったまま見ている
            m.getNavigation().stop();
            m.getLookControl().setLookAt(from.x, from.y + 1, from.z, 30F, 30F);
        }
        return true;
    }

    /** 背後 → 斜め後ろ → 頭上 → その場から後退、の順に、体が入って落ちすぎない場所を探す */
    @Nullable
    private static Vec3 substituteSpot(LivingEntity who, @Nullable LivingEntity attacker) {
        if (attacker == null || attacker.distanceToSqr(who) > 24 * 24) {
            Vec3 back = Vec3.directionFromRotation(0, who.getYRot()).scale(-4);
            for (double up : new double[] {0, 1, 2, -1}) {
                Vec3 p = who.position().add(back).add(0, up, 0);
                if (fits(who, p) && WallProbe.groundBelow(who, box(who, p), 4) < 4) return p;
            }
            Vec3 above = who.position().add(0, 3, 0);
            return fits(who, above) ? above : fits(who, who.position()) ? who.position() : null;
        }
        Vec3 base = attacker.position();
        double r = attacker.getBbWidth() * 0.5 + who.getBbWidth() * 0.5 + 1.1;
        float facing = attacker.getYHeadRot();
        for (double up : new double[] {0, 1.0, 2.0}) {
            for (float turn : new float[] {180, 150, 210, 120, 240}) {
                Vec3 p = base.add(Vec3.directionFromRotation(0, facing + turn).scale(r)).add(0, up, 0);
                if (!fits(who, p) || !clear(who, base.add(0, attacker.getBbHeight() * 0.7, 0), p.add(0, 1, 0))) continue;
                double drop = WallProbe.groundBelow(who, box(who, p), 3.0);
                if (drop < 3.0) return up == 0 ? p : p.add(0, -Math.max(0, drop - 1.2), 0);
            }
        }
        Vec3 above = base.add(0, attacker.getBbHeight() + 1.6, 0);
        return fits(who, above) ? above : fits(who, who.position()) ? who.position() : null;
    }

    private static AABB box(LivingEntity who, Vec3 at) {
        return who.getDimensions(Pose.STANDING).makeBoundingBox(at);
    }

    static boolean fits(LivingEntity who, Vec3 at) {
        AABB b = box(who, at).deflate(1.0E-3);
        return who.level().hasChunkAt(net.minecraft.core.BlockPos.containing(at)) && who.level().getWorldBorder().isWithinBounds(b)
            && at.y > who.level().getMinBuildHeight() && who.level().noBlockCollision(who, b) && !who.level().containsAnyLiquid(b.contract(0, 1.2, 0));
    }

    private static boolean clear(LivingEntity who, Vec3 a, Vec3 b) {
        return who.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------ 両サイドで使える問い合わせ

    /** 自力で動ける状態か（拘束・凍結・痺れ・眠り・崩しでない） */
    public static boolean canAct(LivingEntity who) {
        if (!who.isAlive() || who.isSleeping()) return false;
        for (String id : BINDING) {
            Holder<MobEffect> h = BuiltInRegistries.MOB_EFFECT.getHolder(NkId.of(id)).orElse(null);
            if (h != null && who.hasEffect(h)) return false;
        }
        return true;
    }

    /** 使える空中跳躍の回数。1回目は最初から、2回目はレベルか能力「速」3で解放 */
    public static int maxAirJumps(Player p) {
        int max = MobilityConfig.airJumps();
        if (max <= 1 || p.isCreative()) return max;
        NinjaData d = NinjaData.of(p);
        return d.level >= MobilityConfig.secondAirJumpLevel() || d.stats[NinjaStat.HAYA.ordinal()] >= 3 ? max : 1;
    }

    /** 能力「速」による機動の倍率（速さ・壁を走れる長さ） */
    public static double agility(Player p) {
        return 1.0 + Math.min(30, NinjaData.of(p).stats[NinjaStat.HAYA.ordinal()]) * 0.008;
    }

    public static boolean onWall(LivingEntity who) {
        return switch (NinjaStatus.of(who).move) {
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB, WALL_CLING -> true;
            default -> false;
        };
    }

    /** 滑り込みの間だけ、体の当たりを高さ 0.6 にする（両サイドで呼ぶ） */
    public static void fitBody(Player p, MoveState s) {
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        boolean low = s == MoveState.SLIDE;
        if (rt.low == low) return;
        rt.low = low;
        // 狭い所でバニラが「這う姿」に変えないよう、姿は立ったまま大きさだけを変える
        p.setForcedPose(low ? Pose.STANDING : null);
        p.refreshDimensions();
    }

    static void onSize(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof Player p) || e.getPose() != Pose.STANDING || !p.hasData(MobilityInit.RUNTIME) || !p.getData(MobilityInit.RUNTIME).low) return;
        e.setNewSize(EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.5F));
    }

    static void send(ServerPlayer p, MoveCommand c, Vec3 v, float a, int ticks) {
        PacketDistributor.sendToPlayer(p, new CommandPayload(c, v, a, ticks));
    }
}
