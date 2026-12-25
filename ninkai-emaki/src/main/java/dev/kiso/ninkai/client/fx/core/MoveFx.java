package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 足元と移動 */
public final class MoveFx {
    private MoveFx() {}

    static void register() {
        FxRegistry.register("core/step_dust", MoveFx::step);
        FxRegistry.register("core/land_dust", MoveFx::land);
        FxRegistry.register("core/dash", MoveFx::dash);
        FxRegistry.register("core/water_step", MoveFx::waterStep);
        FxRegistry.register("core/speedlines", c -> {
            if (c.mine() || c.raw.entityId() < 0) FxScreen.speedLines(c.param(1, 0.5F) * c.scale, Math.round(c.param(0, 12)), c.color(0xFFFFFF));
        });
    }

    /** 忍者走りの1歩。1秒に6回ほど出るので軽く */
    private static void step(FxContext c) {
        dev.kiso.ninkai.client.anim.body.BodyFx.sand(c, c.pos.add(0, 0.02, 0), c.dir.scale(-1), c.scale);
    }

    /** 着地。scale 1=普通 2=高所から */
    /** 地を舐めて外へ走る平たい砂の筋。8tick で消える */
    public static void scour(FxContext c, FxRamp dust, Vec3 at, float ring, float speed, int n) {
        c.emit("dust_kick").ramp(dust).matte().at(at.add(0, 0.07, 0)).ring(ring, 0.15F).outward().speed(speed * 0.5F, speed).drag(0.80F).life(4, 8).size(0.22F, 0.42F).burst(n);
        c.emit("sand_grain").ramp(dust).matte().at(at.add(0, 0.05, 0)).ring(ring, 0.2F).outward().speed(speed * 0.6F, speed * 1.3F).lift(0.03F).gravity(0.03F).drag(0.92F).streak(1.8F).life(4, 9).size(0.05F, 0.10F).randomStart().burst(n);
    }

    private static void land(FxContext c) {
        float s = c.scale;
        FxRamp dust = c.dustRamp(c.pos);
        if (s >= 1.7F) {
            WorldFx.quake(c, 0.9F * s, 0.7F);
            FxScreen.shake(0.2F * s, 7, c.pos, 9);
            return;
        }
        FxGround g = c.ground(2.5F * s);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(4, 1).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.3F);
        c.draw(9, (d, t, age) -> {
            float k = (0.35F + 1.35F * CoreFx.out(t)) * s;
            d.groundRing(wave.erode(0.1F + 0.9F * t * t), c.pos, k * 0.6F, k, 0.16F * s * (1 - t) + 0.05F, g);
        });
        c.emit("dust_kick").ramp(dust).matte().at(c.pos.add(0, 0.07, 0)).ring(0.3F * s, 0.1F).speed(0.12F * s, 0.24F * s).drag(0.8F).life(4, 8).size(0.2F * s, 0.32F * s).burst(9);
        c.emit("sand_grain").ramp(dust).matte().at(c.pos.add(0, 0.05, 0)).ring(0.3F, 0.2F).speed(0.08F, 0.2F).lift(0.03F).gravity(0.03F).streak(1.6F).life(4, 8).size(0.05F, 0.09F).randomStart().burst(8);
    }

    /** 踏み込み。dir=進む向き scale=距離の倍率 */
    private static void dash(FxContext c) {
        Entity e = c.entity();
        float s = c.scale;
        Vec3 from = c.pos, mid = from.add(0, 0.95, 0);
        FxRamp dust = c.dustRamp(from);
        // 蹴った場所: 風の輪と土埃
        FxStyle ring = FxStyle.sprite("wind_ring").ramp(c.ramp(FxRamp.WIND)).glow(0.6F).bloom(0.35F).lit(0.4F);
        c.draw(8, (d, t, age) -> d.at(mid.add(c.dir.scale(0.5 * t))).face(c.dir).quad(ring.frameAt(t), 1.1F * s, 1.1F * s));
        c.emit("smoke_poof_small").ramp(dust).matte().at(from.add(0, 0.15, 0)).dir(c.dir.scale(-1).add(0, 0.25, 0), 32).speed(0.12F, 0.34F).drag(0.8F).life(10, 17).size(0.2F * s, 0.4F * s)
            .rotation(-40, 40).burst(9);
        // 通り道に引く風の筋。体の位置から後ろへ伸びる
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        if (c.mine() && fp) FxScreen.speedLines(0.42F, 7, 0xFFFFFF);
        if (fp) return;
        FxStyle line = FxStyle.strip().ramp(c.ramp(FxRamp.WIND)).heat(0.9F).glow(0.8F).bloom(0.3F).soft(0);
        FxPath path = new FxPath();
        float[] off = new float[15];
        for (int i = 0; i < off.length; i++) off[i] = c.rand(-1, 1);
        Vec3 side = CoreFx.side(c.dir);
        c.draw(9, (d, t, age) -> {
            if (e.isRemoved()) return;
            Vec3 now = e.getPosition(d.partial());
            for (int i = 0; i < 5; i++) {
                Vec3 o = side.scale(off[i * 3] * 0.42).add(0, 0.95 + off[i * 3 + 1] * 0.75, 0);
                Vec3 head = now.add(o), tail = from.add(o).lerp(head, CoreFx.smooth(t * 1.1F));
                path.clear();
                for (int k = 0; k <= 8; k++) {
                    float f = k / 8F;
                    path.add(tail.x + (head.x - tail.x) * f, tail.y + (head.y - tail.y) * f, tail.z + (head.z - tail.z) * f, (0.02F + 0.02F * off[i * 3 + 2] * off[i * 3 + 2]) * f * (1.6F - f), f);
                }
                d.ribbon(line.alpha((1 - t) * 0.9F), path);
            }
        });
        FxStyle ghost = FxContext.ghostStyle(c.ramp(FxRamp.WIND), 0.4F).alpha(0.5F);
        for (int i = 0; i < 3; i++) c.after(1 + i, () -> {
            if (!e.isRemoved()) c.ghost(e, ghost, 6);
        });
    }

    /** 水面を踏む1歩 */
    private static void waterStep(FxContext c) {
        float s = c.scale;
        FxRamp ramp = FxRamp.WATER;
        Vec3 at = c.pos.add(0, 0.04, 0);
        FxStyle ripple = FxStyle.sprite("water_ripple").ramp(ramp).heat(1.3F).glow(0.3F).bloom(0.15F).lit(0.6F).soft(0);
        c.draw(16, (d, t, age) -> d.at(at).floor(ripple.frameAt(t).alpha(0.9F * (1 - t * t)), 0.85F * s * (0.5F + 0.6F * t), 0.85F * s * (0.5F + 0.6F * t)));
        FxStyle crown = FxStyle.sprite("water_crown_small").ramp(ramp).heat(1.2F).glow(0.2F).bloom(0.1F).lit(0.7F).soft(0);
        c.draw(9, (d, t, age) -> d.billboard(crown.frameAt(t), at.add(0, 0.24 * s, 0), 0.32F * s, 0));
        c.emit("water_droplet").ramp(ramp).heat(1.3F).glow(0.25F).lit(0.7F).at(at).dir(c.dir.scale(-0.5).add(0, 1, 0), 45).speed(0.08F, 0.22F).gravity(0.035F).life(8, 13).size(0.025F * s, 0.055F * s)
            .streak(0.5F).burst(7);
    }
}
