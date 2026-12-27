package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Glow;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Hokuto;
import dev.kiso.ninkai.client.yasha.Mizukagami;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.shino.Ito;
import dev.kiso.ninkai.entity.yasha.shino.ShinoShibai;
import dev.kiso.ninkai.jutsu.JutsuRank;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 篠突の舞台。夜の雨と、その静止 */
public final class ShinoButai extends Butai {
    /** 雨の色: 濡れた墨 → 藍鼠 → 月白 */
    static final FxRamp MIZU = FxRamp.stops(0F, 0x0B1420, 0.30F, 0x1E3850, 0.55F, 0x4C7F98, 0.80F, 0xA8D4E2, 1F, 0xF4FCFF), HAI = FxRamp.stops(0F, 0x0A0A0C, 0.4F, 0x2A2A2E, 0.75F, 0x6A6460, 1F, 0xB8B0A4);
    private static final FxStyle SEN = FxStyle.strip().ramp(MIZU).glow(0.75F).bloom(0.6F).soft(0), HADA = FxStyle.tile("slash", "water").ramp(MIZU).glow(0.12F).bloom(0.2F).uvA(2.4F, 1).uvB(3, 1).scrollB(0.02F, 0).soft(0),
        WA = FxStyle.tile("fude", "noise").ramp(MIZU).glow(0.25F).bloom(0.3F).uvA(5, 1).uvB(7, 1).edge(0, 0.3F).soft(0), NAMI = FxStyle.tile("nami", "noise").ramp(MIZU).glow(0.2F).bloom(0.2F).uvA(6, 1).uvB(5, 1).edge(0, 0.4F).soft(0);
    private static final FxStyle MAKU = FxStyle.tile("flow", "noise").ramp(MIZU).glow(0.55F).bloom(0.25F).uvA(6, 0.5F).uvB(5, 1).scrollA(0.004F, 0).edge(0.10F, 0.34F).soft(0);
    private static final SkyTone YORU = SkyTone.of(0x0A1220, 0x1B2C42, 0x4C6A82).cloud(0.9F, 0x0D1522, 0x6C8CA2).streak(0x4A6A80, 0.08F).glow(0xA8C8DC, 0.42F).land(0xA6C8E0, 0.46F, 0.86F).haze(0.40F);
    @Nullable private Sky sky;
    @Nullable private Glow rim, face;
    private int age;
    private boolean fallen;

    ShinoButai(Yasha who) {
        super(who);
    }

    static void register() {
        FxRegistry.register("yasha/shino/ito", c -> {
            int n = Math.round(c.param(1, 3)), life = Math.round(c.param(2, 68));
            for (Ito i : Ito.draw(c.pos, Math.round(c.param(0, 0)), n)) {
                Ame.line(i, life, 380);
                suji(c, i, life);
            }
        });
        FxRegistry.register("yasha/shino/fumi", c -> fumi(c, c.pos, 1));
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (sky == null && s != Scene.FAREWELL && s != Scene.LEAVE) {
            Vec3 c = who.home().add(0, 8, 0);
            sky = Stage.sky(c, 120, YORU, 50, -1, 60).glowAt(() -> who.home().add(-30, 46, -52));
            rim = Stage.shine(() -> feet().add(forward().scale(-2.6)).add(-1.4, 5.2, 0), 8.5F, 0xB4DCF0, 0.70F, 20, -1, 30).shade(0.05F);
            face = Stage.shine(() -> feet().add(forward().scale(3.4)).add(1.6, 3.0, 0), 9, 0x9DB8CA, 0.42F, 20, -1, 30).shade(0);
        }
        switch (s) {
            case BURN -> burn(late);
            case ARRIVAL -> {
                Mizukagami.open(who.home());
                Ame.rain(1);
                Ame.rate(1, 1);
                if (late < 4) arrive();
            }
            case BOW, FIGHT -> {
                Mizukagami.open(who.home());
                Ame.rain(1);
                if (phase < 3) Ame.rate(1, 6);
            }
            case SHIFT -> shift(who.phase(), late);
            case FAREWELL -> {
                Ame.rate(1, 20);
                fx(who.position(), UP).after(Math.max(1, 92 - late), () -> {
                    Ame.rain(0);
                    Mizukagami.calm();
                    if (sky != null) sky.end();
                });
                fx(who.position(), UP).after(Math.max(1, 150 - late), () -> {
                    if (!mine()) return;
                    Hokuto.kindle(who.star());
                    fx(who.position(), UP).after(18, () -> Sakuga.sound("yasha.hoshi", 1));
                });
            }
            case LEAVE -> Ame.rain(0);
        }
    }

    @Override
    protected void close() {
        Mizukagami.shut();
        Ame.rain(0);
        Ame.rate(1, 6);
        if (sky != null) sky.end();
        if (rim != null) rim.end();
        if (face != null) face.end();
    }

    @Override
    protected void tick() {
        age++;
        if (move == 0 && scene == Scene.FIGHT && age % 10 == 0) Ame.rate(phase >= 3 ? -0.85F : 1, 8);
        // 蓑と笠の縁から、しずくが落ちる
        if (scene != Scene.BURN && age % 3 == 0 && Ame.rate() > 0.4F) {
            FxContext c = fx(at(who.getRandom().nextGaussian() * 0.45, 1.0 + who.getRandom().nextDouble() * 1.0, who.getRandom().nextGaussian() * 0.4), UP);
            c.emit(FxStyle.spark().ramp(MIZU)).glow(0.3F).bloom(0.1F).at(c.pos).dir(new Vec3(0, -1, 0), 8).speed(0.02F, 0.06F).gravity(0.035F).life(8, 14).size(0.018F, 0.03F).streak(1.6F).dieOnHit().burst(1);
        }
    }

    // ---- 果たし状が燃える

    private void burn(int late) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (late > 6 || p == null || !(who.foe() instanceof net.minecraft.world.entity.player.Player by)) return;
        Vec3 f = Vec3.directionFromRotation(0, by.getYRot()), at = by.position().add(f.scale(0.9)).add(0, 1.25, 0);
        FxContext c = fx(at, UP);
        FxStyle kami = FxStyle.tile("nuno", "noise").ramp(FxRamp.stops(0F, 0x2A1408, 0.18F, 0xC24A18, 0.30F, 0x8A7A62, 0.6F, 0xD8CDB4, 1F, 0xF4EEDF)).glow(0.10F).uvA(1, 1).uvB(1.4F, 1.8F).edge(0.03F, 0.03F).edgeSoft(0.15F).lit(0.4F).soft(0);
        float yaw = by.getYRot();
        c.draw(28, (d, t, a) -> {
            float rise = 0.55F * CoreCurve.out(t), sway = Mth.sin(a * 0.16F) * 0.10F, gone = CoreCurve.clamp((a - 3) / 22F);
            d.at(at.add(sway, rise, 0)).rotY(180 - yaw + 14 * Mth.sin(a * 0.12F)).rotX(-12 + 16 * t).cloth(kami, 8, 14, (u, v, q) -> {
                q.set((u - 0.5F) * 0.26F, (v - 0.5F) * 0.58F, 0.05F * Mth.sin(v * 5 + a * 0.25F) + 0.04F * u);
                float edge = gone * 1.35F - v * 0.9F + 0.12F * Mth.sin(u * 9 + v * 4);
                q.erode = Mth.clamp(edge * 2.2F, 0, 1);
                q.heat = 1.0F - 0.8F * Mth.clamp(1 - Math.abs(edge - 0.02F) * 7, 0, 1);
            });
        });
        c.emit("fire_ember").ramp(FxRamp.FIRE).glow(0.8F).bloom(0.6F).at(at.add(0, 0.3, 0)).box(0.12F, 0.28F, 0.05F).upward(30).speed(0.01F, 0.05F).turbulence(0.012F, 0.8F).gravity(-0.002F).drag(0.96F).life(16, 40).size(0.012F, 0.03F).playSpeed().rate(2.4F, 23);
        c.light(4, 0xFF9A4A, 0.9F, 26);
        sound("yasha.hataki", 1, 1);
        c.after(14, () -> Mizukagami.open(who.home()));
        c.after(32, () -> Ame.rain(0.15F));
    }

    // ---- 登場

    private void arrive() {
        boolean full = who.fullArrival();
        FxContext c = fx(who.position(), UP);
        sound("yasha.shino.furidasu", 1.2F, 1);
        int name = full ? 128 : 30;
        c.after(name - 2, () -> sound("yasha.shino.koiguchi", 1.2F, 1));
        c.after(name, () -> {
            Ame.rate(0, 2);
            Ame.flash(0.8F);
            sound("yasha.shino.tomaru", 1, 1);
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), new Sakuga.Iro(0x4C7F98, 0xD8F2FA, 0x0C1826), null);
        });
        c.after(name + 27, () -> {
            Ame.rate(1.5F, 3);
            sound("yasha.shino.modoru", 1, 1);
        });
        c.after(name + 36, () -> Ame.rate(1, 6));
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 14, () -> at(0, 1.6, 0), 0.85F).gaze(full ? 160 : 52, 10, null, 0);
        if (full) {
            // 水たまりのそば。爪先が、雨の輪の中へ入ってくる
            Vec3 near = who.position().add(forward().scale(38 * ShinoShibai.WALK + 0.95));
            Vec3 f = forward(), r = new Vec3(-f.z, 0, f.x);
            l.cut(38).from(() -> near.add(r.scale(0.75)).add(0, 0.24, 0)).to(() -> near.add(r.scale(0.55)).add(0, 0.20, 0)).look(() -> at(0, 0.42, 0)).fov(-0.10F, -0.16F).roll(-3, 0).ease(CutList::linear).free();
            // 挑む者の肩ごし。遠くに、細く高い影がひとつ
            l.cut(40).from(l.me(1.10, 2.05, -4.6)).to(l.me(0.95, 1.95, -4.2)).look(() -> at(-0.35, 1.30, 0)).fov(-0.60F, -0.66F).ease(CutList::linear);
            // 笠の縁と、柄の上の手
            l.cut(38).from(() -> at(1.15, 1.45, 1.75)).to(() -> at(0.75, 1.62, 1.45)).look(() -> at(-0.05, 1.56, 0.1)).fov(-0.20F, -0.26F).roll(4, 1).ease(CutList::linear).free();
            // 足元から仰ぐ。鯉口が鳴り、雨が止まる
            l.cut(52).from(() -> at(-1.05, 0.40, 2.5)).to(() -> at(-0.75, 0.50, 3.0)).look(() -> at(0, 0.95, 0)).fov(0.02F, 0.06F).roll(-4, -1).free();
        } else l.cut(56).from(() -> at(-1.15, 0.6, 3.6)).to(() -> at(-0.8, 0.75, 4.2)).look(() -> at(0, 1.25, 0)).fov(0F, 0.05F).free();
        l.out(12).play();
    }

    // ---- 段の変わり目

    private void shift(int to, int late) {
        FxContext c = fx(who.position(), UP);
        if (to == 2) {
            c.after(Math.max(1, 20 - late), () -> Ame.rate(0, 8));
            c.after(Math.max(1, 58 - late), () -> Ame.rate(1.3F, 4));
        } else {
            c.after(Math.max(1, 16 - late), () -> Ame.rate(0, 10));
            c.after(Math.max(1, 46 - late), () -> {
                Ame.rate(-0.85F, 14);
                sound("yasha.shino.noboru", 1.3F, 1);
            });
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 10, () -> at(0, 1.7, 0), 0.8F).gaze(56, 10, null, 0);
        l.cut(to == 2 ? 60 : 78).from(() -> at(-1.3, 1.25, 2.1)).to(() -> at(-0.9, 1.45, 1.8)).look(() -> at(0, 1.65, 0)).fov(-0.10F, -0.16F).free();
        l.out(12).play();
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        float normal = phase >= 3 ? -0.85F : 1;
        FxContext c = fx(who.position(), UP);
        switch (m) {
            case ShinoShibai.IAI -> {
                Ame.rate(normal * 0.42F, 24);
                maai(late);
            }
            case ShinoShibai.KIRU -> {
                glint();
                c.after(Math.max(1, ShinoShibai.CLICK - 3 - late), () -> {
                    if (move != ShinoShibai.KIRU) return;
                    Ame.rate(0, 1);
                    Ame.flash(0.6F);
                    if (mine()) Sakuga.arm(8);
                });
                c.after(Math.max(1, ShinoShibai.CLICK - late), this::ittou);
                c.after(Math.max(1, ShinoShibai.CLICK + 25 - late), () -> {
                    Ame.rate(normal * 1.5F, 3);
                    sound("yasha.shino.modoru", 1, 1);
                });
                c.after(Math.max(1, ShinoShibai.CLICK + 36 - late), () -> Ame.rate(normal, 6));
            }
            case ShinoShibai.HIRAKU -> { }
            case ShinoShibai.AMAASHI -> amaashi(late);
            case ShinoShibai.AMADOME -> {
                c.after(Math.max(1, ShinoShibai.STOP - 2 - late), () -> {
                    Ame.rate(0, 3);
                    Ame.flash(0.9F);
                });
                c.after(Math.max(1, ShinoShibai.CUT - late), () -> {
                    if (move != ShinoShibai.AMADOME) return;
                    Ame.flash(1.4F);
                    if (mine()) {
                        FxScreen.flash(0xD8F0FA, 0.20F, 4);
                        FxScreen.shake(0.35F, 6);
                    }
                });
                c.after(Math.max(1, ShinoShibai.CUT + 5 - late), () -> {
                    Ame.rate(normal * 1.7F, 3);
                    sound("yasha.shino.modoru", 1.2F, 0.94F);
                });
                c.after(Math.max(1, ShinoShibai.CUT + 18 - late), () -> Ame.rate(normal, 8));
            }
            default -> Ame.rate(normal, 10);
        }
    }

    /** 間合いの輪。水面に細い筆の輪が張り、息のたびに波紋がひとつ、足元から縁まで届く */
    private void maai(int late) {
        FxContext c = fx(who.position(), UP);
        FxGround g = c.ground(9);
        Vec3 at = who.position();
        float r = (float) ShinoShibai.RING;
        c.draw(-1, (d, t, a) -> {
            float in = CoreCurve.out((a + late) / 14F), gone = move == ShinoShibai.IAI ? 0 : 1;
            if (gone > 0) return;
            d.groundRing(WA.erode(0.05F + 0.95F * (1 - in)).alpha(0.9F), at, r - 0.13F, r + 0.10F, 0.03F, g);
            float b = (a % 26) / 26F;
            if (a > 8) d.groundRing(NAMI.erode(0.25F + 0.75F * b * b).alpha(0.7F * (1 - b)), at, r * b, r * b + 0.35F, 0.02F, g);
        });
    }

    /** 鯉口の光。鍔元に一瞬、細い十字 */
    private void glint() {
        FxContext c = fx(who.position(), UP);
        FxStyle s = FxStyle.flare().ramp(MIZU).glow(1).bloom(1);
        c.draw(7, (d, t, a) -> d.billboard(s.alpha(1 - t), at(-0.28, 0.98, 0.52), 0.34F * (1 - 0.5F * t), 20 + a * 4));
        FxGround g = c.ground(8);
        Vec3 at = who.position();
        c.draw(10, (d, t, a) -> d.groundRing(NAMI.erode(0.1F + 0.9F * t * t).alpha(1), at, 7 * CoreCurve.out(t), 7 * CoreCurve.out(t) + 0.6F, 0.10F * (1 - t), g));
    }

    /** 一刀。止まった雨の中を、一本の線だけが走る */
    private void ittou() {
        if (move != ShinoShibai.KIRU && move != ShinoShibai.HIRAKU) return;
        Vec3 at = who.position().add(0, 1.18, 0), f = forward();
        FxContext c = fx(at, f);
        float far = (float) ShinoShibai.RING;
        c.draw(24, (d, t, a) -> {
            float run = CoreCurve.clamp((a + 0.6F) / 1.8F), gone = CoreCurve.smooth((a - 10) / 14F);
            float from = -96, to = -96 + 192 * run;
            d.at(at).face(f).rotZ(-3);
            d.slash(HADA.erode(0.50F + 0.50F * gone).alpha(0.24F * (1 - gone)), 1.1F, far - 0.05F, from, to);
            d.slash(SEN.alpha(1 - gone).erode(gone * 0.8F), far - 0.16F, far + 0.05F, from, to);
            d.slash(SEN.alpha(1 - gone).erode(gone * 0.8F), 2.55F, 2.67F, from, to);
        });
        // 線に触れた雨粒が割れて、白く散る
        c.emit(FxStyle.spark().ramp(MIZU)).glow(0.8F).bloom(0.5F).at(at.add(f.scale(3.4))).box(3.2F, 0.06F, 3.2F).dir(new Vec3(-f.z, 0.12, f.x), 26).speed(0.01F, 0.09F).drag(0.88F).gravity(0.004F).life(14, 26).size(0.02F, 0.045F).streak(1.2F).burst(90);
        c.light(9, 0xBFE4F2, 1.7F, 8);
        if (mine()) {
            Sakuga.hold(2, 0.03F);
            FxScreen.shake(0.30F, 5, at, 24);
            c.after(2, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 2, 3, 0x0A1420, 0xCDE8F2));
        }
    }

    /** 雨脚: 濃い雨の帳が走り抜け、過ぎた後には別の所に立っている */
    private void amaashi(int late) {
        FxContext c = fx(who.position(), UP);
        for (int k = 0; k < 2; k++) c.after(Math.max(1, k * ShinoShibai.VEIL + 1 - late), () -> {
            Vec3 at = who.position();
            FxContext q = fx(at, UP);
            FxStyle s = FxStyle.tile("flow", "noise").ramp(MIZU).glow(0.10F).bloom(0.1F).uvA(5, 0.5F).uvB(4, 1).scrollA(0, 0.22F).scrollB(0, 0.10F).edge(0, 0.35F).lit(0.4F);
            q.draw(16, (d, t, a) -> d.at(at).cylinder(s.alpha(0.55F * Mth.sin(Mth.PI * Math.min(1, t * 1.1F))).erode(0.35F + 0.5F * t), 0.9F + 0.6F * t, 0.7F + 0.8F * t, 5.5F));
            fumi(q, at, 1.3F);
        });
    }

    /** 踏んだ水が跳ねる */
    static void fumi(FxContext c, Vec3 at, float k) {
        FxGround g = c.ground(3);
        c.draw(12, (d, t, a) -> d.groundRing(NAMI.erode(0.15F + 0.85F * t * t).alpha(1), at, 1.7F * k * CoreCurve.out(t), 1.7F * k * CoreCurve.out(t) + 0.4F, 0.16F * (1 - t), g));
        c.emit(FxStyle.spark().ramp(MIZU)).glow(0.35F).bloom(0.2F).at(at.add(0, 0.08, 0)).ring(0.35F, 0.2F).upward(46).speed(0.07F * k, 0.20F * k).gravity(0.028F).drag(0.95F).life(10, 18).size(0.02F, 0.045F).streak(1.4F).burst((int) (22 * k));
    }

    /** 筋の面そのもの。粒の間に、ごく薄く光の膜が張り、斬れる瞬間に一本の白になる */
    private static void suji(FxContext c, Ito i, int life) {
        Vec3 a = i.at().add(i.dir().scale(-Ito.LONG)), b = i.at().add(i.dir().scale(Ito.LONG));
        FxGround g = c.ground(13);
        c.draw(life + 14, (d, t, age) -> {
            float in = CoreCurve.out(age / 12F), cut = age - life, warn = Mth.clamp((cut + 12) / 12F, 0, 1);
            Vec3 m = i.at(), p = m.add(i.dir().scale(-Ito.LONG * in)), q = m.add(i.dir().scale(Ito.LONG * in));
            if (cut < 0) {
                float side = i.tilt() * 0.35F;
                d.at(m).cloth(MAKU.alpha((0.09F + 0.10F * warn) * in), 24, 5, (u, v, n) -> {
                    double s = (u * 2 - 1) * Ito.LONG * in, h = v * 2.9 - 0.05, w = (h - 1.2) * side;
                    n.set((float) (i.dir().x * s - i.dir().z * w), (float) h, (float) (i.dir().z * s + i.dir().x * w));
                });
            }
            if (cut < 0) d.beam(SEN.alpha(0.40F + 0.5F * warn).erode(0), p.add(0, 0.05, 0), q.add(0, 0.05, 0), 0.030F + 0.03F * warn);
            else {
                float gone = cut / 14F;
                d.beam(SEN.alpha(1 - gone).erode(gone * 0.7F), a.add(0, 1.2 - i.tilt(), 0), b.add(0, 1.2 + i.tilt(), 0), 0.11F * (1 - gone * 0.7F));
                d.beam(SEN.alpha(0.8F * (1 - gone)).erode(gone * 0.7F), a.add(0, 0.05, 0), b.add(0, 0.05, 0), 0.05F);
            }
        });
        c.after(life, () -> c.emit(FxStyle.spark().ramp(MIZU)).glow(0.8F).bloom(0.4F).at(a.add(0, 1.0, 0)).line(b.add(0, 1.0, 0), 0.5F).upward(60).speed(0.03F, 0.16F).gravity(0.016F).drag(0.93F).life(10, 22).size(0.02F, 0.045F).streak(1.4F).burst(70));
    }
}
