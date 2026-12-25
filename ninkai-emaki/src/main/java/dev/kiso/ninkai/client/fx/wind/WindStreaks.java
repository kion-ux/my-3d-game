package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.client.model.NkClock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 宙に浮いて止まっている風の筋。画面の縁の線と違って世界の中に置くので、飛ぶ体の脇を実際に追い越されていく。
 * まわりに建物のない高い空でも、速さが目で分かる。
 */
final class WindStreaks {
    private record Streak(Vec3 at, Vec3 dir, float length, float width, double born, float life, float bend) {}

    private static final List<Streak> ALL = new ArrayList<>();
    private static final FxStyle STYLE = FxStyle.strip().ramp(FxRamp.WHITE).glow(0F).bloom(0F).lit(0.35F).edgeSoft(0.55F);
    private static final FxPath PATH = new FxPath();
    private static float open;
    private static double owed;

    private WindStreaks() {}

    /** まわりがどれだけ開けているか 0..1。高い空ほど風を強く見せる */
    static float open() {
        return open;
    }

    static void tick(Minecraft mc) {
        double now = NkClock.now();
        ALL.removeIf(s -> now - s.born > s.life);
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) return;
        MoveState m = MoveEngine.state();
        boolean fly = m == MoveState.SWING || m == MoveState.WIRE_AIR || m == MoveState.DIVE || m == MoveState.FLOW_AIR;
        Vec3 v = MoveEngine.motion();
        double speed = v.length();
        double high = fly && p.level().isLoaded(p.blockPosition()) ? p.getY() - p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) : 0;
        open += ((fly ? (float) Mth.clamp((high - 7) / 16, 0, 1) : 0F) - open) * 0.2F;
        double option = MoveClientConfig.SPEED_LINES.get();
        if (!fly || speed < 0.7 || option <= 0) return;
        owed += Mth.clamp((speed - 0.6) / 0.9, 0, 1) * (0.7 + 2.3 * open) * option;
        RandomSource r = p.getRandom();
        Vec3 dir = v.scale(1 / speed), side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), up = side.cross(dir);
        for (; owed >= 1; owed--) {
            // 体の通り道を囲む筒の壁に置く。真正面は空けておく
            double a = r.nextDouble() * Math.PI * 2, far = 3.2 + 7.5 * r.nextDouble();
            Vec3 at = p.getEyePosition().add(dir.scale(7 + speed * 9 * r.nextDouble() + 6)).add(side.scale(Math.cos(a) * far)).add(up.scale(Math.sin(a) * far));
            if (!p.level().getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) continue;
            ALL.add(new Streak(at, dir.add(side.scale(r.nextGaussian() * 0.03)).add(up.scale(r.nextGaussian() * 0.03)).normalize(), (float) (1.6 + 3.4 * r.nextDouble() * speed), 0.012F + 0.022F * r.nextFloat(), now, 11 + r.nextInt(6), (r.nextFloat() - 0.5F) * 0.35F));
        }
        while (ALL.size() > 70) ALL.remove(0);
    }

    static void render(FxDraw d, double now) {
        for (Streak s : ALL) {
            float t = (float) ((now - s.born) / s.life);
            if (t <= 0 || t >= 1) continue;
            Vec3 bow = s.dir.cross(new Vec3(0, 1, 0));
            float show = Math.min(1, t * 6) * Math.min(1, (1 - t) * 3);
            PATH.clear();
            for (int i = 0; i <= 8; i++) {
                float u = i / 8F, hump = 4 * u * (1 - u);
                Vec3 q = s.at.add(s.dir.scale((u - 0.5) * s.length)).add(0, hump * s.bend, 0).add(bow.scale(hump * s.bend * 0.5));
                PATH.add(q.x, q.y, q.z, s.width * (0.15F + 0.85F * hump), hump * show * 0.75F);
            }
            d.ribbon(STYLE, PATH);
        }
    }
}
