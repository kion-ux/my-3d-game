package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiSuberi;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 墨すべりの線。滑っている人の足の後ろに、地の起伏に沿った一筆が伸びていく */
final class SuberiFx {
    private static final Map<Player, Line> LIVE = new WeakHashMap<>();

    private SuberiFx() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            boolean on = NinjaStatus.of(p).move == MoveState.SLIDE && SumiSuberi.inked(p);
            Line l = LIVE.get(p);
            if (on && l == null) LIVE.put(p, l = new Line(p));
            if (!on && l != null) LIVE.remove(p).lift();
            if (on) l.step();
        }
    }

    /** 一回の滑りで引いた線 */
    private static final class Line {
        /** 1点につき 左・中・右 の世界座標と、置いた時刻 */
        private final List<float[]> dots = new ArrayList<>();
        private final Player who;
        private final FxContext fx;
        private final Vec3 zero;
        private final int seed;
        private final FxNode node;
        private Vec3 last;
        private int age, stop = -1;

        Line(Player p) {
            who = p;
            seed = p.getRandom().nextInt(9999);
            zero = p.position();
            fx = new FxContext(new FxPayload(NkId.of("hiden/suberi"), p.position(), SumiInk.UP, Vec3.ZERO, 1F, -1, p.getId(), -1, seed, new float[0]));
            node = fx.draw(-1, (d, t, a) -> render(d, a));
            LoopSound.follow(p, "hiden.suberi.loop", 1F, () -> stop < 0).fade(2, 5);
            fx.every(900, i -> {
                age++;
                if (stop >= 0 && age > stop + SumiSuberi.LIFE) node.kill();
            });
        }

        void lift() {
            stop = age;
        }

        void step() {
            Vec3 at = who.position(), v = last == null ? who.getDeltaMovement() : at.subtract(last);
            v = v.multiply(1, 0, 1);
            if (!who.onGround() || last != null && v.lengthSqr() < 0.20 * 0.20) return;
            if (v.lengthSqr() < 1.0E-4) return;
            v = v.normalize();
            Vec3 side = new Vec3(-v.z, 0, v.x);
            // 穂は体の右後ろを引きずる
            Vec3 c = at.subtract(v.scale(1.25)).add(side.scale(0.55));
            float[] q = new float[10];
            for (int i = 0; i < 3; i++) {
                Vec3 e = c.add(side.scale((i - 1) * 0.55));
                double y = Targets.groundY(who.level(), e.x, at.y + 0.6, e.z, 1, 2);
                q[i * 3] = (float) (e.x - zero.x);
                q[i * 3 + 1] = (float) ((Double.isNaN(y) ? at.y : y) - zero.y) + 0.035F;
                q[i * 3 + 2] = (float) (e.z - zero.z);
            }
            q[9] = age;
            if (dots.size() < 120) dots.add(q);
            last = at;
            // 穂の両脇へ、墨のしぶきが低く割れる
            for (int h = -1; h <= 1; h += 2) SumiInk.drops(fx, c.add(0, 0.08, 0), 0.10F, side.scale(h * 0.9).add(v.scale(0.55)).add(0, 0.45, 0), 18, 0.10F, 0.30F, 0.03F, 0.09F, 4);
            // 一人称では引いた線が背に隠れる。勢いで前へ飛んだ墨が、両脇の地を走る
            if (who == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                int h = dots.size() % 2 == 0 ? 1 : -1;
                Vec3 e = at.add(v.scale(1.5)).add(side.scale(h > 0 ? 0.95 : -0.85)).add(0, 0.06, 0);
                SumiInk.drops(fx, e, 0.12F, v.add(side.scale(h * 0.42)).add(0, 0.30, 0), 20, 0.30F, 0.75F, 0.018F, 0.06F, h > 0 ? 22 : 13);
                SumiInk.stain(fx, at.add(v.scale(fx.rand(3.2F, 6.0F))).add(side.scale(h * fx.rand(0.8F, 1.9F))), fx.rand(0.30F, 0.75F), SumiSuberi.LIFE - 20);
            }
            if (dots.size() % 3 == 0) SumiInk.mist(fx, c.add(0, 0.12, 0), 0.12F, v.scale(0.08), 0.25F, 0.5F, 1, 0.35F);
            if (dots.size() % 4 == 1) SumiInk.stain(fx, c.add(side.scale(fx.rand(-1.0F, 1.0F))), fx.rand(0.25F, 0.55F), SumiSuberi.LIFE - 20);
        }

        private void render(FxDraw d, float a) {
            int n = dots.size();
            if (n < 2) return;
            // 尾の方から先に乾いていく。にじみ → 紙の白 → 割れた毛の筋 → 濡れた芯
            band(d, SumiInk.brush(SumiInk.USU, 0.9F, 0.30F).edgeSoft(0.35F).lit(0.75F).alpha(0.42F).bias(0.01F).uvA(1 + n * 0.06F, 0.7F), n, 1.95F, 0, 0.30F, 0.3F, 1);
            band(d, SumiInk.brush(SumiInk.USU, 0.8F, 0.18F).lit(0.75F).alpha(0.55F).bias(0.02F).uvA(1 + n * 0.10F, 0.9F), n, 1.42F, 0.006F, 0.26F, 0.5F, 2);
            band(d, SumiInk.brush(SumiInk.KOI, 1.0F, 0.02F).lit(0.45F).bias(0.03F).uvA(1 + n * 0.05F, 1.5F), n, 1.16F, 0.012F, 0.20F, 1.15F, 3);
            band(d, SumiInk.brush(SumiInk.KOI, 1.0F, 0.10F).lit(0.45F).bias(0.04F).uvA(1 + n * 0.08F, 0.8F), n, 0.66F, 0.018F, 0.10F, 0.55F, 4);
        }

        private void band(FxDraw d, FxStyle s, int n, float wide, float lift, float dry, float split, int layer) {
            d.at(zero).cloth(s, n - 1, 18, (u, v, c) -> {
                int i = Math.min(n - 1, Math.round(u * (n - 1)));
                float[] q = dots.get(i);
                float e = (v * 2 - 1), old = Mth.clamp((age - q[9]) / SumiSuberi.LIFE, 0, 1), end = Math.min(1, 0.30F + i * 0.30F) * (stop >= 0 ? Math.min(1, 0.12F + (n - 1 - i) * 0.24F) : 1);
                float w = wide * end * (0.86F + 0.16F * FudeMoji.wob(i * 0.7F, seed + (e > 0 ? 40 : 0))), k = Math.abs(e) * w;
                int j = e < 0 ? 0 : 6;
                c.set(Mth.lerp(k, q[3], q[j]), Mth.lerp(Math.min(1, k), q[4], q[j + 1]) + lift, Mth.lerp(k, q[5], q[j + 2]));
                // 飛白: 毛の束ごとに墨の切れる所が違う。縁ほど、速いほど割れる
                float hair = Math.max(0, FudeMoji.wob(v * 15 + layer * 31, seed) + 0.35F * FudeMoji.wob(i * 0.22F + v * 6, seed + layer)), rim = CoreCurve.smooth((Math.abs(e) - 0.45F) / 0.55F);
                c.erode = Mth.clamp(split * hair * (0.22F + 0.50F * rim) + 0.16F * split * rim + dry + 0.30F * CoreCurve.smooth((i - n * 0.6F) / (n * 0.4F)) * (stop >= 0 ? 1 : 0) + CoreCurve.smooth((old - 0.72F) / 0.28F), 0, 1);
            });
        }
    }
}
