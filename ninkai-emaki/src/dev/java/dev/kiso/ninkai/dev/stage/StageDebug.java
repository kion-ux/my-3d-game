package dev.kiso.ninkai.dev.stage;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Ribbon;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 舞台装置を部品ごとに撮るための入口: call dev.kiso.ninkai.dev.stage.StageDebug#sky arashi 40 */
public final class StageDebug {
    public static final Map<String, SkyTone> TONES = Map.of(
        "arashi", SkyTone.of(0x080A1C, 0x1D2550, 0x8093D8).cloud(0.95F, 0x12152E, 0x86A0F0).swirl(0.8F).glow(0xBFD4FF, 0.7F).streak(0x3A4690, 0.4F).land(0x8FA6E8, 0.62F, 0.30F),
        "hi", SkyTone.of(0x5A0E18, 0xD8401C, 0xFFC060).streak(0xFFE0A0, 0.8F).swirl(0.3F).glow(0xFFE8B0, 1F).cloud(0.45F, 0x6A1420, 0xFFB060).land(0xFFA058, 0.6F, 0.30F),
        "kin", SkyTone.of(0x060818, 0x101C46, 0x2C4C96).stars(1F).glow(0xFFD070, 0.7F).streak(0x203A80, 0.5F).land(0xD8C080, 0.5F, 0.25F));

    private StageDebug() {}

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    private static FxContext ctx() {
        LocalPlayer p = me();
        return new FxContext(new FxPayload(NkId.of("dev/stage"), p.position(), p.getLookAngle(), p.position().add(p.getLookAngle().scale(12)), 1, -1, p.getId(), -1, 7, new float[0]));
    }

    /** sky 名前 保つtick */
    public static void sky(String[] a) {
        Vec3 g = me().position().add(me().getLookAngle().multiply(1, 0, 1).normalize().scale(60)).add(0, 45, 0);
        Stage.sky(me().position(), 120, TONES.get(a[0]), 10, Integer.parseInt(a[1]), 60).glowAt(g);
    }

    /** light rgb(16進) 前 上 右 tick */
    public static void light(String[] a) {
        Vec3 f = Vec3.directionFromRotation(0, me().getYRot()), at = me().position().add(f.scale(Double.parseDouble(a[1]))).add(new Vec3(-f.z, 0, f.x).scale(Double.parseDouble(a[3]))).add(0, Double.parseDouble(a[2]), 0);
        int rgb = Integer.parseInt(a[0], 16), t = Integer.parseInt(a[4]);
        Stage.shine(() -> at, 24, rgb, 1.8F, 2, t, 10);
        Stage.bloom(ctx(), () -> at, 60, rgb, 1, 2, t, 10);
        ctx().draw(t, (d, k, age) -> d.billboard(FxStyle.glow().ramp(FxRamp.from(rgb)).heat(1.4F).bloom(1), at, 1.6F, 0));
    }

    /** kage 地 影 光 tick */
    public static void kage(String[] a) {
        Vec3 at = me().position().add(0, 3, 0).add(me().getLookAngle().scale(9));
        Stage.kage(Kage.of(Integer.parseInt(a[0], 16), Integer.parseInt(a[1], 16), Integer.parseInt(a[2], 16), Integer.parseInt(a[3])), () -> at);
    }

    public static void cloth(String[] a) {
        Ribbon r = new Ribbon(14, 3F).width(Curve.of(0, 0.16F, 0.7F, 0.24F, 1, 0.03F)).wind(0.5F), r2 = new Ribbon(16, 3.6F).width(t -> 0.14F * (1.2F - t)).wind(0.7F).side(new Vec3(0, 0, 1), 200);
        BrushTrail b = new BrushTrail(FxRamp.stops(0F, 0x2A0508, 0.3F, 0xB01418, 0.55F, 0xF0501C, 0.8F, 0xFFC050, 1F, 0xFFF6D0), 16);
        FxStyle c = FxStyle.tile("nuno", "noise").uvA(3, 1).calm(0.6F).ramp(FxRamp.VERMILION).glow(0).bloom(0.05F).lit(0.6F).soft(0);
        Vec3 o = me().position();
        ctx().draw(200, (d, t, age) -> {
            float an = age * 0.42F;
            Vec3 tip = o.add(Mth.cos(an) * 1.4, 1.6 + 0.5 * Mth.sin(an * 0.5F), Mth.sin(an) * 1.4), out = new Vec3(Mth.cos(an), 0, Mth.sin(an));
            r.root(tip, out).draw(d, c);
            r2.root(o.add(3, 3.4, 1), new Vec3(0, -1, 0)).draw(d, c);
            b.add(d.time(), tip.add(out.scale(0.8)), out, 0.7F).draw(d);
        });
    }

    public static void cuts(String[] a) {
        CutList l = CutList.of(me(), JutsuRank.S);
        l.cut(14).from(l.me(1.6, 0.5, 3.6)).to(l.me(1.0, 0.4, 2.8)).look(l.me(0, 1.5, 0)).roll(-6, 0).fov(-0.1F, -0.15F);
        l.cut(20).from(l.me(-1.2, 0.5, -4.5)).to(l.me(-1.4, 0.4, -5.2)).look(l.me(0, 14, 30)).fov(0.1F, 0.25F);
        Vec3 at = me().position().add(me().getLookAngle().multiply(1, 0, 1).normalize().scale(16));
        l.cut(20).from(l.aim(at, 9, 4, 9)).to(l.aim(at, 11, 5, 11)).look(CutList.at(at.add(0, 2, 0))).free();
        l.gaze(2, 10, l.me(0, 30, 20), 0.85F, 3, 0).gaze(28, 5, null, 0, 0, 1.2F).gaze(40, 12, null, 0);
        l.play();
    }

    /** 作画の部品: men obi|kaigan 系統 / wipe kiri 6 / hold 4 0.06 / look hanga 1A1030 F2B050 40 / daiji katon/insei_otoshi */
    public static void sakuga(String[] a) {
        dev.kiso.ninkai.client.fx.stage.Sakuga.arm(400);
        switch (a[0]) {
            case "men" -> dev.kiso.ninkai.client.fx.stage.Sakuga.cutin(net.minecraft.client.Minecraft.getInstance().player, dev.kiso.ninkai.client.fx.stage.Sakuga.Men.valueOf(a[1].toUpperCase()), dev.kiso.ninkai.jutsu.School.valueOf(a[2].toUpperCase()));
            case "wipe" -> dev.kiso.ninkai.client.fx.stage.Sakuga.wipe(dev.kiso.ninkai.client.fx.stage.Sakuga.Wipe.valueOf(a[1].toUpperCase()), Integer.parseInt(a[2]), a.length > 3 ? Integer.parseInt(a[3], 16) : 0xFFFFFF);
            case "hold" -> dev.kiso.ninkai.client.fx.stage.Sakuga.hold(Integer.parseInt(a[1]), Float.parseFloat(a[2]));
            case "look" -> dev.kiso.ninkai.client.fx.stage.Sakuga.look(dev.kiso.ninkai.client.fx.stage.Sakuga.Look.valueOf(a[1].toUpperCase()), 3, Integer.parseInt(a[4]), 6, Integer.parseInt(a[2], 16), Integer.parseInt(a[3], 16));
            case "daiji" -> dev.kiso.ninkai.client.hud.Daiji.show(dev.kiso.ninkai.jutsu.NkJutsu.REGISTRY.get(dev.kiso.ninkai.util.NkId.of(a[1])));
            default -> { }
        }
    }

    public static void skip(String[] a) {
        CameraCinematic.skip();
    }
}
