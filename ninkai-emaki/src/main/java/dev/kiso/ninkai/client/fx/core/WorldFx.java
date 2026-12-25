package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.world.phys.Vec3;

/** 煙・破片・墨・地面 */
final class WorldFx {
    private WorldFx() {}

    static void register() {
        FxRegistry.register("core/smoke_poof", WorldFx::smokePoof);
        FxRegistry.register("core/debris", WorldFx::debris);
        FxRegistry.register("core/restore", WorldFx::restore);
        FxRegistry.register("core/ink_splash", WorldFx::inkSplash);
        FxRegistry.register("core/steam", WorldFx::steam);
        FxRegistry.register("core/fan_flame", WorldFx::fanFlame);
    }

    /** 口寄せ・分身・変わり身の白い煙。ぼんっと膨らみ、ちぎれて消える */
    private static void smokePoof(FxContext c) {
        float s = c.scale;
        FxRamp ramp = c.ramp(FxRamp.SMOKE);
        FxStyle main = FxStyle.sprite("smoke_poof").ramp(ramp).matte().soft(0.4F * s);
        Vec3 mid = c.pos.add(0, 0.9 * s, 0);
        c.draw(16, (d, t, age) -> d.billboard(main.frameAt(t), mid, 1.35F * s * (0.75F + 0.35F * CoreFx.out(t)), 0));
        c.emit("smoke_poof_b").ramp(ramp).matte().soft(0.4F).at(mid).sphere(0.35F * s, 0.6F).speed(0.10F * s, 0.26F * s).drag(0.80F).gravity(-0.002F).life(11, 20)
            .size(0.45F * s, 0.85F * s).rotation(-40, 40).core().burst(11);
        // 足元を這う輪
        c.emit("smoke_poof_small").ramp(ramp).matte().at(c.pos.add(0, 0.2, 0)).ring(0.4F * s, 0.2F).speed(0.16F * s, 0.30F * s).drag(0.82F).life(9, 16).size(0.25F * s, 0.42F * s)
            .rotation(-30, 30).burst(14);
        // 名残: 細くちぎれて昇る
        c.emit("smoke_trail").ramp(ramp).matte().at(mid).sphere(0.8F * s).speed(0.01F, 0.05F).gravity(-0.0025F).drag(0.95F).turbulence(0.003F, 0.8F).life(24, 42).size(0.16F * s, 0.34F * s)
            .alpha(0.6F, Curve.HOLD_FADE).after(5).burst(9);
        FxStyle flash = FxStyle.glow().ramp(FxRamp.WHITE).soft(0);
        c.draw(3, (d, t, age) -> d.billboard(flash.alpha(0.7F * (1 - t)), mid, 1.5F * s, 0));
        c.draw(6, (d, t, age) -> d.warpRing(mid, 2.4F * s, t, 0.25F, 0.7F * (1 - t)));
    }

    /** 地面が弾ける。debris と slam が共用 */
    static void quake(FxContext c, float r, float power) {
        quake(c, r, power, c.dustRamp(c.pos));
    }

    static void quake(FxContext c, float r, float power, FxRamp dust) {
        FxGround g = c.ground(r * 2.2F);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(Math.round(r * 5), 1).uvB(Math.round(r * 3), 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(14, (d, t, age) -> {
            float k = 0.4F * r + 1.6F * r * CoreFx.out(t);
            d.groundRing(wave.erode(t * t).alpha(0.95F), c.pos, k * 0.62F, k, 0.42F * r * (1 - t) * power + 0.1F, g);
        });
        int n = Math.round(9 + 6 * r);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.25, 0)).ring(0.35F * r, 0.3F * r).speed(0.10F * r, 0.24F * r).lift(0.03F).drag(0.82F).life(14, 26)
            .size(0.25F * r, 0.5F * r).rotation(-50, 50).core().burst(n);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.3, 0)).sphere(0.4F * r).upward(40).speed(0.05F * r, 0.16F * r).drag(0.86F).life(26, 44).size(0.35F * r, 0.65F * r)
            .alpha(0.85F, Curve.HOLD_FADE).burst(5);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.15, 0)).sphere(0.4F * r).upward(55).speed(0.18F, 0.30F + 0.12F * r).gravity(0.045F).drag(0.98F).bounce(0.42F).life(24, 46)
            .size(0.05F, 0.11F).playSpeed().randomStart().sizeCurve(Curve.of(0, 1, 0.8F, 1, 1, 0)).burst(12 + (int) (6 * r));
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F);
        float yaw = c.rand(0, 360);
        c.draw(130, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 5F)).erode(CoreFx.smooth((t - 0.7F) / 0.3F)), c.pos, r * 1.15F, yaw, 1.5F));
    }

    /** 地形が砕けた所。scale=壊れた半径 params=[破片数, ブロックID, 勢い] */
    private static void debris(FxContext c) {
        float r = Math.max(0.8F, Math.min(9, c.scale));
        quake(c, Math.min(r, 5), 1);
        int n = Math.round(Math.min(26, 6 + r * 4));
        c.debris(c.pos.add(0, 0.2, 0), c.dir.add(0, 0.9, 0), 0.75F, 0.32F + 0.07F * r, n, 0.24F + 0.035F * r);
        FxScreen.shake(Math.min(0.9F, 0.18F * r), 6 + (int) (r * 2), c.pos, 10 + r * 6);
    }

    /** 壊れた地形が戻る。塵の粒が集まって土に還る */
    private static void restore(FxContext c) {
        float r = Math.max(0.8F, Math.min(6, c.scale));
        FxRamp dust = c.dustRamp(c.pos);
        c.emit("rock_pebble").ramp(dust).matte().sphere(r * 1.5F, 0.7F).inward().speed(0.05F * r, 0.10F * r).drag(0.98F).life(12, 17).size(0.04F, 0.09F).playSpeed().randomStart()
            .sizeCurve(Curve.of(0, 0, 0.3F, 1, 0.85F, 1, 1, 0)).burst(16 + (int) (r * 6));
        FxStyle ring = FxStyle.tile("noise", "noise").uvA(9, 0.5F).uvB(7, 0.5F).ramp(FxRamp.GOLD).heat(1.3F).glow(1).edge(0, 0.5F).bloom(0.4F);
        FxGround g = c.ground(r * 1.6F);
        c.draw(16, (d, t, age) -> {
            float k = r * 1.4F * (1 - CoreFx.smooth(t) * 0.8F);
            d.groundRing(ring.erode(0.25F + 0.75F * Math.abs(t * 2 - 1)).alpha(0.8F), c.pos, k * 0.8F, k, 0.06F, g);
        });
        c.emit(FxStyle.glow()).ramp(FxRamp.GOLD).glow(1).bloom(0.6F).box(r * 0.8F, 0.2F, r * 0.8F).upward(20).speed(0.02F, 0.06F).drag(0.97F).life(16, 30).size(0.02F, 0.035F)
            .alpha(Curve.BELL).after(10).burst(10 + (int) (r * 3));
        c.emit("smoke_poof_small").ramp(dust).matte().box(r * 0.7F, 0.15F, r * 0.7F).upward(60).speed(0.01F, 0.05F).drag(0.9F).life(12, 20).size(0.2F, 0.4F).alpha(0.7F, Curve.HOLD_FADE)
            .after(11).burst(5 + (int) r);
    }

    /** 墨の飛沫。宙で筆を振った形に散り、落ちた所に染みを残す */
    private static void inkSplash(FxContext c) {
        float s = c.scale;
        FxStyle blot = FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(FxRamp.INK).glow(0).bloom(0).lit(0.6F).bias(0.3F);
        float rot = c.rand(0, 360);
        c.draw(12, (d, t, age) -> d.billboard(blot.frameAt(t), c.pos, 0.95F * s * (0.7F + 0.4F * CoreFx.out(t)), rot));
        FxStyle stain = FxStyle.sprite("ink_blot").ramp(FxRamp.INK).glow(0).bloom(0).lit(0.7F);
        FxStyle tail = FxStyle.strip().ramp(FxRamp.INK).glow(0).bloom(0).lit(0.6F).soft(0);
        c.emit("water_droplet").ramp(FxRamp.INK).glow(0).bloom(0).lit(0.6F).sphere(0.15F * s).dir(c.dir.add(0, 0.5, 0), 75).speed(0.12F * s, 0.42F * s).gravity(0.045F).drag(0.97F).dieOnHit()
            .life(24, 40).size(0.05F * s, 0.13F * s).alpha(Curve.ONE).streak(0.6F).trail(tail, 0.05F * s, 4)
            .onHit(c.emit(stain).flat().glow(0).size(0.10F * s, 0.26F * s).life(60, 110).rotation(0, 360).pickFrame().alpha(0.9F, Curve.HOLD_FADE).soft(0), 1).burst(20);
    }

    static void steam(FxContext c) {
        float s = Math.max(0.6F, c.scale);
        c.emit("smoke_steam").ramp(FxRamp.WHITE).matte().sphere(0.5F * s).upward(50).speed(0.04F, 0.16F).gravity(-0.003F).drag(0.92F).life(22, 40).size(0.5F * s, 1.0F * s).alpha(0.75F, Curve.PUFF).burst(12);
        c.emit("smoke_poof_small").ramp(FxRamp.WHITE).matte().sphere(0.3F * s).speed(0.1F, 0.25F).drag(0.82F).life(8, 14).size(0.2F * s, 0.35F * s).burst(8);
    }

    /** 風が炎を煽った瞬間 */
    static void fanFlame(FxContext c) {
        float s = c.scale;
        FxStyle ring = FxStyle.sprite("fire_ring").ramp(FxRamp.FIRE).bloom(0.8F);
        c.draw(10, (d, t, age) -> d.at(c.pos).face(c.dir).quad(ring.frameAt(t), 1.4F * s * (0.7F + t), 1.4F * s * (0.7F + t)));
        c.emit("fire_wisp").ramp(FxRamp.FIRE).glow(0.7F).bloom(0.8F).sphere(0.4F * s).spread(50).speed(0.15F, 0.5F).drag(0.88F).gravity(-0.006F).life(8, 16).size(0.2F * s, 0.4F * s).burst(14);
        c.light(6 * s, 0xFF8A3A, 2, 10);
    }
}
