package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.futon.Kazenori;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 風乗りの操作。速さと高さを取り替えながら飛ぶ: 下を向いて稼いだ速さは、上を向くと高さに戻る。
 * 向きは体を傾けてから付いてくる。地面すれすれでは風が支えて、草の上を長く滑れる。
 */
final class KazenoriRide {
    private static final ResourceLocation ID = NkId.of("futon/kazenori"), TORNADO = NkId.of("futon/senpuujin/tornado");
    private static final double CRUISE = 0.58, TOP = 1.45;
    private static double speed, vy;
    private static float heading, turn, bank, bankO, wide, wideO;
    private static int ticks = -1, boost, breaths, rest;
    private static boolean jumpHeld, hooked;

    private KazenoriRide() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, KazenoriRide::input);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, e -> {
            float b = Mth.lerp((float) e.getPartialTick(), bankO, bank);
            if (Math.abs(b) > 0.05F && Minecraft.getInstance().getCameraEntity() == Minecraft.getInstance().player) e.setRoll(e.getRoll() + b * (Minecraft.getInstance().options.getCameraType().isFirstPerson() ? 0.42F : 0.25F));
        });
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, e -> {
            float w = Mth.lerp((float) e.getPartialTick(), wideO, wide);
            if (w > 0.002F && e.usedConfiguredFov()) e.setFOV(e.getFOV() * (1 + 0.16F * w * Minecraft.getInstance().options.fovEffectScale().get().floatValue()));
        });
    }

    static boolean active(Player p) {
        return NinjaStatus.of(p).toggled(ID) && p.isAlive() && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isFallFlying() && !p.isInWater() && !p.isInLava() && Mobility.canAct(p);
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!hooked) {
            // 他の乗り物の術と席を分け合う
            hooked = true;
            var before = MoveEngine.carried;
            MoveEngine.carried = q -> before.test(q) || active(q);
        }
        bankO = bank;
        wideO = wide;
        if (!active(p)) {
            ticks = -1;
            turn = 0;
            bank *= 0.7F;
            wide *= 0.75F;
            return;
        }
        Input in = e.getInput();
        ride(p, in);
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }

    private static void ride(LocalPlayer p, Input in) {
        Vec3 v = p.getDeltaMovement();
        if (++ticks == 0) {
            heading = p.getYRot();
            turn = 0;
            float yaw = heading * Mth.DEG_TO_RAD;
            speed = Math.max(0, -Mth.sin(yaw) * v.x + Mth.cos(yaw) * v.z);
            breaths = Kazenori.BREATHS;
            rest = 0;
            jumpHeld = true;
        }
        if (ticks <= Kazenori.CROUCH) { // 膝を沈めて風を溜める
            p.setDeltaMovement(v.x * 0.6, p.onGround() ? v.y : v.y * 0.5, v.z * 0.6);
            speed = Math.max(speed, 0.25);
            vy = Kazenori.RISE;
            boost = 1;
            return;
        }
        if (p.horizontalCollision) speed = Math.min(speed, Math.max(0.1, Math.hypot(v.x, v.z)));
        if (p.verticalCollision && !p.verticalCollisionBelow && vy > 0) vy = 0;
        Level l = p.level();
        double x = p.getX(), y = p.getY(), z = p.getZ(), floor = Targets.groundY(l, x, y, z, 1, 14), high = Double.isNaN(floor) ? 99 : y - floor;
        boolean fold = in.shiftKeyDown;
        // 一息吹いて昇る
        if (rest > 0) rest--;
        if (in.jumping && !jumpHeld && breaths > 0 && rest == 0 && ticks > 8) {
            breaths--;
            rest = 9;
            vy = Math.max(vy, 0) * 0.5 + 0.70;
            speed = Math.min(TOP, speed + 0.24);
            boost = 1;
        }
        jumpHeld = in.jumping;
        double cruise = CRUISE * Mth.lerp(0.5, 1, Mobility.agility(p)) * (in.forwardImpulse < -0.1F ? 0.45 : in.forwardImpulse > 0.1F ? 1.12 : 1);
        float pitch = Mth.clamp(p.getXRot(), -55, 72) * Mth.DEG_TO_RAD, dive = Mth.sin(pitch);
        if (boost > 0 && !fold) {
            // 吹き上がりの勢い。頂でふわりと浮いてから滑り出す
            vy = vy * 0.90 - 0.030;
            speed = Mth.lerp(0.07, speed, Math.max(speed, cruise));
            if (vy < 0.02) boost = 0;
        } else {
            boost = 0;
            double lift = Mth.clamp((speed - 0.26) / 0.5, 0, 1), want = -0.080;
            if (dive > 0) {
                want -= speed * dive * 0.95;
                speed += 0.034 * dive;
            } else {
                want += -dive * speed * 0.88 * lift;
                speed += 0.036 * dive * lift;
            }
            speed += (cruise - speed) * (speed > cruise ? 0.011 : 0.035);
            if (fold) want = -1.35;
            else {
                want += heat(l, x, floor, z, high);
                if (dive < 0.35F && high < 2.4) want *= want < 0 ? 0.25 + 0.75 * Math.max(0, high - 0.4) / 2 : 1;
                want = Math.max(want, tornado(l, p.position()));
            }
            vy = Mth.lerp(fold ? 0.20 : 0.17, vy, want);
        }
        // 傾けて曲がる。速いほど大きな弧になる
        float to = Mth.wrapDegrees(p.getYRot() - in.leftImpulse * 34 - heading), most = 9.5F - 4.0F * (float) Math.min(1, speed);
        turn = Mth.lerp(0.34F, turn, Mth.clamp(to * 0.17F, -most, most));
        heading += turn;
        speed = Mth.clamp(speed * (1 - 0.0022 * Math.abs(turn)), 0.06, TOP);
        bank = Mth.lerp(0.22F, bank, Mth.clamp(turn * 4.2F, -26, 26));
        wide = Mth.lerp(0.12F, wide, (float) Mth.clamp((speed - 0.5) / 0.9 + (fold ? 0.3 : 0), 0, 1));
        float h = heading * Mth.DEG_TO_RAD;
        p.setDeltaMovement(-Mth.sin(h) * speed, vy, Mth.cos(h) * speed);
        p.resetFallDistance();
        p.setSprinting(false);
    }

    /** 火・溶岩・焚き火の上は熱で昇る */
    private static double heat(Level l, double x, double floor, double z, double high) {
        if (high > 13) return 0;
        int hot = 0;
        for (int i = -1; i <= 1; i++) {
            for (int k = -1; k <= 1; k++) {
                BlockPos b = BlockPos.containing(x + i * 1.5, floor + 0.1, z + k * 1.5);
                if (hot(l.getBlockState(b)) || hot(l.getBlockState(b.below()))) hot++;
            }
        }
        return hot == 0 ? 0 : (0.22 + 0.05 * Math.min(4, hot)) * (1 - high / 15);
    }

    private static boolean hot(BlockState s) {
        return s.getBlock() instanceof BaseFireBlock || s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.MAGMA_BLOCK) || s.is(BlockTags.CAMPFIRES);
    }

    /** 旋風陣の渦は、上へ運んでくれる */
    private static double tornado(Level l, Vec3 at) {
        for (JutsuEntity j : JutsuEntity.all(l)) {
            if (j instanceof JutsuZone q && !q.ending() && TORNADO.equals(q.fxKind()) && at.y < q.getY() + q.height() + 2 && at.subtract(q.position()).horizontalDistance() < q.radius() + 1.2) return 0.72;
        }
        return -9;
    }
}
