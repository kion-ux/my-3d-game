package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.client.combat.HitStopClient;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.combat.clash.Mokujin;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/** 打ち込み木人の動き。胴の回り・跳ね返り・軋み・空回りを、サーバーから届く「出来事」から毎フレーム計算する。止めの間は時計ごと止まる。 */
final class MokujinRenderer extends NkEntityRenderer<Mokujin> {
    private static final float TAU = Mth.TWO_PI;

    /** 胴1本ぶんの動きの記憶 */
    private static final class Trunk {
        int event;
        Mokujin.Move move = Mokujin.Move.NONE;
        int spin = 1;
        float hitIn, from, goal, age, angle, was, speed;
        double at = Double.NaN;
        /** 傾き(度)と、その速さ */
        float tx, tz, vx, vz;
        float whip;
    }

    private final Map<Mokujin, Trunk> trunks = new WeakHashMap<>();

    MokujinRenderer(EntityRendererProvider.Context c) {
        super(c, "combat/uchikomi_mokujin", 0.55F);
    }

    @Override
    protected void setup(Mokujin e, NkModelInstance m) {
        m.animator.add((mm, motion, time, dt) -> pose(e, mm));
    }

    @Override
    protected void animate(Mokujin e, NkModelInstance m, float partial) {
        int g = e.grade().ordinal();
        for (int i = 0; i < 3; i++) m.visible("fuda_" + (i + 1), i == g);
        step(e, trunks.computeIfAbsent(e, k -> new Trunk()));
    }

    private static float rest(Mokujin e) {
        return 45F + 90F * e.turn();
    }

    private static float out(float t) {
        float k = 1F - Mth.clamp(t, 0F, 1F);
        return 1F - k * k * k;
    }

    /** 減衰する揺れ。始まりは 0 */
    private static float ring(float t, float period, float life) {
        return t <= 0F ? 0F : Mth.sin(t * TAU / period) * (float) Math.exp(-t / life);
    }

    private static void step(Mokujin e, Trunk k) {
        double now = NkClock.now();
        float dt = Double.isNaN(k.at) ? 0F : Mth.clamp((float) (now - k.at), 0F, 3F);
        if (Double.isNaN(k.at)) {
            k.event = e.event();
            k.angle = k.was = k.goal = k.from = rest(e);
        }
        k.at = now;
        dt *= HitStopClient.timeScale(e);
        if (e.event() != k.event) {
            k.event = e.event();
            k.move = Mokujin.move(k.event);
            k.spin = Mokujin.spin(k.event);
            k.hitIn = Math.max(1.5F, Mokujin.hitIn(k.event));
            k.goal = rest(e);
            // 何周回っていても、いちばん近い向きから始める
            k.from = k.goal + Mth.wrapDegrees(k.angle - k.goal);
            k.was = k.angle = k.from;
            k.age = 0F;
            kick(k);
        }
        if (dt <= 0F) return;
        k.age += dt;
        k.angle = angle(k);
        float v = (k.angle - k.was) / dt;
        k.was = k.angle;
        k.speed += (v - k.speed) * Math.min(1F, dt * 0.9F);
        // 腕は胴に遅れてしなる
        k.whip += (Mth.clamp(-k.speed * 0.22F, -13F, 13F) - k.whip) * Math.min(1F, dt * 0.7F);
        // 傾きのばね。土台に立つ丸太なので、小さく固く戻る
        for (float left = dt; left > 0F; left -= 0.25F) {
            float h = Math.min(0.25F, left);
            k.vx += (-0.62F * k.tx - 0.30F * k.vx) * h;
            k.vz += (-0.62F * k.tz - 0.30F * k.vz) * h;
            k.tx += k.vx * h;
            k.tz += k.vz * h;
        }
    }

    /** 出来事の瞬間に、胴へ加わる力。+x=後ろへ傾く */
    private static void kick(Trunk k) {
        switch (k.move) {
            case BOUNCE -> { k.vx += 2.6F; k.vz += 2.2F * k.spin; }
            case STRONG_BOUNCE -> { k.vx += 7F; k.vz += 5F * k.spin; }
            case DEFLECT -> { k.vx += 1.6F; k.vz -= 1.8F * k.spin; }
            case STRONG_DEFLECT -> { k.vx -= 3.2F; k.vz -= 3F * k.spin; }
            case JOLT -> { k.vx += 4.2F; k.vz += 1.5F * k.spin; }
            case COLLAPSE -> { k.vx += 6F; k.vz += 6F; }
            case FINISHED -> { k.vx += 13F; k.vz += 3F; }
            default -> { }
        }
    }

    private static float angle(Trunk k) {
        float t = k.age, s = k.spin;
        return switch (k.move) {
            case STRIKE, HEAVY -> {
                boolean heavy = k.move == Mokujin.Move.HEAVY;
                float hit = k.hitIn, run = Math.min(hit * 0.62F, heavy ? 2.4F : 1.9F), wind = heavy ? 34F : 15F, meet = k.goal - s * 45F;
                float back = k.from - s * wind;
                if (t < hit - run) yield Mth.lerp(Mth.sin(Mth.clamp(t / (hit - run), 0F, 1F) * Mth.HALF_PI), k.from, back);
                if (t < hit) {
                    float u = (t - hit + run) / run;
                    yield Mth.lerp(u * u * (1.6F - 0.6F * u), back, meet);
                }
                float x = t - hit;
                yield k.goal - s * 45F * (float) Math.exp(-x / 0.75F) + s * ring(x, 7F, 3.2F) * (heavy ? 22F : 13F);
            }
            case BOUNCE -> k.goal + (k.from - k.goal) * (float) Math.exp(-t / 0.9F) + s * ring(t, 7F, 3.4F) * 17F;
            case STRONG_BOUNCE -> k.goal + (k.from - k.goal) * (float) Math.exp(-t / 0.8F) + s * ring(t, 11F, 6F) * 46F;
            case DEFLECT -> k.goal + (k.from - k.goal) * (float) Math.exp(-t / 1.4F) - s * ring(t, 6.5F, 2.6F) * 24F;
            // 強い弾き: 一回転して払いのける
            case STRONG_DEFLECT -> {
                float turn = k.goal - s * 360F;
                yield Mth.lerp(out(t / 9F), k.from, turn) - s * ring(t - 9F, 7F, 3F) * 9F;
            }
            case JOLT -> k.goal + (k.from - k.goal) * (float) Math.exp(-t / 1.2F) + s * ring(t, 5F, 2.6F) * 13F;
            // 芯が外れて空回り
            case COLLAPSE -> Mth.lerp(out(t / 34F), k.from, k.goal + 720F);
            case FINISHED -> Mth.lerp(out(t / 26F), k.from, k.goal + 1080F);
            default -> k.goal;
        };
    }

    private void pose(Mokujin e, NkModelInstance m) {
        Trunk k = trunks.get(e);
        if (k == null) return;
        int mi = m.bone("mi");
        double now = NkClock.now();
        boolean loose = k.move == Mokujin.Move.COLLAPSE && k.age < 32F;
        float sway = loose ? 6.5F * Mth.sin(k.age * 0.62F) * (1F - k.age / 32F) : 0F, sway2 = loose ? 6.5F * Mth.cos(k.age * 0.62F) * (1F - k.age / 32F) : 0F;
        // 骨は親（台）の向きで傾いてから回る
        org.joml.Quaternionf q = new org.joml.Quaternionf().rotateX((k.tx + sway) * Mth.DEG_TO_RAD).rotateZ((k.tz + sway2) * Mth.DEG_TO_RAD).rotateY(k.angle * Mth.DEG_TO_RAD);
        org.joml.Vector3f a = q.getEulerAnglesZYX(new org.joml.Vector3f());
        m.setRotation(mi, a.x * Mth.RAD_TO_DEG, a.y * Mth.RAD_TO_DEG, a.z * Mth.RAD_TO_DEG, 1F);
        // 風のない所でも、垂れや腕はわずかに落ち着かない
        float idle = (float) Math.sin(now * 0.05 + e.getId()) * 0.5F;
        for (int i = 1; i <= 4; i++) {
            float droop = loose ? (i % 2 == 1 ? -10F : -6F) * (1F - k.age / 32F) : 0F;
            m.setRotation(m.bone("ude_" + i), 0F, k.whip + idle, i % 2 == 1 && (i == 1 || i == 3) ? (i == 1 ? droop : -droop) : 0F, 1F);
        }
    }
}
