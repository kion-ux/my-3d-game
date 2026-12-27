package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.sound.NkSounds;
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
import dev.kiso.ninkai.client.yasha.Kyoku;
import dev.kiso.ninkai.client.yasha.Mizukagami;
import dev.kiso.ninkai.client.yasha.YashaClient;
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
    /** 三の段の空。雲が天の一点へ巻き上げられ、その奥に星が覗く */
    private static final SkyTone AGARI = SkyTone.of(0x0A0B22, 0x222A52, 0x7FA3B8).cloud(0.50F, 0x0B1024, 0x9FB6D8).stars(0.75F).swirl(0.75F).streak(0x8FB0D0, 0.10F).glow(0xE6F0FA, 0.70F).land(0xA8C6EC, 0.46F, 0.94F).haze(0.30F);
    /** 最後の一太刀の空。雲がひとつ残らず消え、星だけになる */
    private static final SkyTone SEIJAKU = SkyTone.of(0x03050F, 0x0A1430, 0x2C4A6A).cloud(0.06F, 0x080D1A, 0x4A6A88).stars(1F).glow(0xCFE4F4, 0.50F).land(0x9CBCE8, 0.50F, 0.84F).haze(0.20F);
    /** 雨上がり。洗われた夜空に月が出て、水に星が映る */
    private static final SkyTone HARE = SkyTone.of(0x060C20, 0x16294E, 0x4A6E94).cloud(0.10F, 0x0C1428, 0x6C8CB0).stars(1F).glow(0xE8F2FA, 0.75F).land(0xB4CCEE, 0.56F, 0.96F).haze(0.22F);
    private static final FxStyle KASA = FxStyle.tile("nuno", "noise").ramp(FxRamp.stops(0F, 0x0E1210, 0.35F, 0x343B36, 0.7F, 0x67706A, 1F, 0x98A29A)).glow(0).bloom(0).lit(0.75F).uvA(9, 2).uvB(3, 1).soft(0);
    private static final FxStyle TACHI = FxStyle.tile("flow", "water").ramp(MIZU).glow(0.16F).bloom(0.18F).uvA(1.2F, 1.6F).uvB(1, 2).scrollA(0, -0.10F).scrollB(0, -0.06F).edge(0.10F, 0).edgeSoft(0.10F).soft(0);
    @Nullable private Sky sky;
    @Nullable private Glow rim, face;
    private int age, duel = -1000;
    private boolean fallen;

    ShinoButai(Yasha who) {
        super(who);
    }

    static void register() {
        AmayamiFx.register();
        FxRegistry.register("yasha/shino/ito", c -> {
            int n = Math.round(c.param(1, 3)), life = Math.round(c.param(2, 68));
            for (Ito i : Ito.draw(c.pos, Math.round(c.param(0, 0)), n)) {
                Ame.line(i, life, 380);
                suji(c, i, life);
            }
        });
        FxRegistry.register("yasha/shino/nobori", c -> nobori(c, Math.round(c.param(0, 20)), c.param(1, 1.2F)));
        FxRegistry.register("yasha/shino/hamon", c -> c.after(Math.max(1, Math.round(c.param(0, 6))), () -> {
            float k = c.param(1, 1);
            Mizukagami.ripple(c.pos, 0.22F + 0.22F * k);
            Ame.flash(0.28F * k);
            fumi(c, c.pos, 0.45F * k);
        }));
        FxRegistry.register("yasha/shino/owari", c -> {
            if (YashaClient.stage(c.entity()) instanceof ShinoButai b) b.owari(Math.round(c.param(0, 13)));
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
                kyoku(phase >= 3 ? 1 : 40);
            }
            case SHIFT -> {
                Kyoku.stop(16);
                shift(who.phase(), late);
            }
            case FAREWELL -> {
                // 最後の一太刀の後なら、雨は斬られたまま、まだ宙にある
                if (age - duel > 40) Ame.rate(1, 20);
                Kyoku.stop(20);
                fx(who.position(), UP).after(Math.max(1, 62 - late), () -> {
                    if (mine()) Kyoku.once("yasha.shino.kyoku.wakare", 0.7F);
                });
                fx(who.position(), UP).after(Math.max(1, 92 - late), () -> {
                    Ame.rain(0);
                    Mizukagami.calm();
                    Mizukagami.still(true);
                    sora(HARE, 44);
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

    /** 最後の一太刀の間は、帯も消える。見る物は相手だけ */
    @Override
    protected boolean obi() {
        return super.obi() && move != ShinoShibai.OWARI;
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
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
            // 水ぎわから。芒を分けて来た影の全身から、雨の輪へ入ってくる爪先へ
            Vec3 near = who.position().add(forward().scale(38 * ShinoShibai.WALK + 1.30));
            Vec3 f = forward(), r = new Vec3(-f.z, 0, f.x);
            l.cut(38).from(() -> near.add(r.scale(0.75)).add(0, 0.24, 0)).to(() -> near.add(r.scale(0.55)).add(0, 0.20, 0)).look(() -> at(0, 1.02, 0)).lookTo(() -> at(0, 0.36, 0)).fov(0.04F, -0.14F).roll(-3, 0).ease(CutList::linear).free();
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
            c.after(Math.max(1, 14 - late), () -> Ame.rate(0, 12));
            c.after(Math.max(1, 42 - late), () -> kasa(c));
            c.after(Math.max(1, 46 - late), () -> {
                Ame.rate(-0.85F, 14);
                sound("yasha.shino.noboru", 1.3F, 1);
                kyoku(30);
                Mizukagami.ripple(who.position(), 0.7F);
                agari();
            });
            c.after(Math.max(1, 70 - late), () -> {
                Ame.flash(0.7F);
                sound("yasha.shino.hitoshizuku", 1, 1);
                hitomi();
            });
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        if (to == 2) {
            l.gaze(2, 10, () -> at(0, 1.7, 0), 0.8F).gaze(56, 10, null, 0);
            l.cut(60).from(() -> at(-1.3, 1.25, 2.1)).to(() -> at(-0.9, 1.45, 1.8)).look(() -> at(0, 1.65, 0)).fov(-0.10F, -0.16F).free();
        } else {
            Vec3 h = who.position(), f = forward(), r = new Vec3(-f.z, 0, f.x);
            l.gaze(2, 10, () -> at(0, 1.7, 0), 0.8F).gaze(96, 12, null, 0);
            // 笠の下から仰ぐ。雨が止まる
            l.cut(38).from(() -> at(-0.95, 1.05, 1.75)).to(() -> at(-0.70, 1.20, 1.55)).look(() -> at(0, 1.86, 0)).fov(-0.10F, -0.18F).roll(-4, -1).free();
            // 引いて、笠が雨ごと空へ吸われていく
            l.cut(30).from(CutList.at(h.add(r.scale(-4.2)).add(f.scale(4.6)).add(0, 0.35, 0))).to(CutList.at(h.add(r.scale(-4.6)).add(f.scale(5.2)).add(0, 0.55, 0))).look(CutList.at(h.add(0, 1.6, 0))).lookTo(CutList.at(h.add(0, 3.1, 0))).fov(0.04F, 0.10F).free();
            // 目を開く
            l.cut(34).from(() -> at(-0.42, 1.72, 1.25)).to(() -> at(-0.34, 1.74, 1.02)).look(() -> at(0, 1.78, 0)).fov(-0.34F, -0.42F).roll(2, 0).free();
        }
        l.out(to == 2 ? 12 : 1).play();
    }

    /** 段ごとの曲。雨が止まれば曲も息を止め、居合の間は、鯉口を聴けるように遠のく */
    private void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == ShinoShibai.IAI ? 0.34 : move == ShinoShibai.KIRU || move == ShinoShibai.AMADOME ? Mth.clamp(0.16 + 1.1 * Math.abs(Ame.rate()), 0, 1) : 1);
        Kyoku.play("yasha.shino.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), phase >= 3 ? 0.62F : 0.55F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    private void agari() {
        sora(AGARI, 40);
        Mizukagami.sky(0x86A8BC, 0x232B55, 0.35F);
    }

    private void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        sky = Stage.sky(who.home().add(0, 8, 0), 120, t, in, -1, 60).glowAt(() -> who.home().add(-8, 70, -10));
    }

    /** 笠が、昇る雨にさらわれる */
    private void kasa(FxContext c) {
        Vec3 from = at(0, 2.18, 0.02), f = forward();
        c.draw(70, (d, t, a) -> {
            float up = 0.012F * a * a * (1 - 0.35F * t), gone = CoreCurve.clamp((a - 46) / 24F);
            d.at(from.add(-f.x * 0.022 * a + f.z * 0.4 * Mth.sin(a * 0.07F), Math.min(up, 26), -f.z * 0.022 * a - f.x * 0.4 * Mth.sin(a * 0.07F))).rotX(7 * Mth.sin(a * 0.21F) + a * 0.7F).rotY(a * 11).cloth(KASA.alpha(1 - gone), 24, 4, (u, v, q) -> {
                float p = u * Mth.TWO_PI, r = 0.94F * v;
                q.set(Mth.cos(p) * r, 0.36F * (1 - v) * (1 - 0.25F * v), Mth.sin(p) * r);
                q.heat = 0.55F + 0.45F * (1 - v);
            });
        });
    }

    /** 開いた目に、昇る雨の光が映る */
    private void hitomi() {
        FxContext c = fx(who.position(), UP);
        Stage.shine(() -> at(-0.7, 2.25, 1.5), 3.4F, 0xD4EAF6, 0.85F, 5, 34, 10).shade(0);
        FxStyle s = FxStyle.flare().ramp(MIZU).glow(0.9F).bloom(0.7F);
        c.draw(26, (d, t, a) -> {
            float k = Mth.sin(Mth.PI * Math.min(1, t * 1.15F));
            for (int i = -1; i <= 1; i += 2) d.billboard(s.alpha(0.75F * k), at(i * 0.125, 1.86, 0.37), 0.055F + 0.05F * k, 45);
        });
    }

    /** 逆さ雨の一太刀。輪がすぼみ、集まった水が一枚の刃になって昇る */
    private static void nobori(FxContext c, int wait, float r) {
        Vec3 at = c.pos;
        FxGround g = c.ground(5);
        float yaw = c.random.nextFloat() * 360, lean = c.random.nextFloat() * 0.5F - 0.25F, tall = 4.6F + 1.2F * c.random.nextFloat();
        NkSounds.play(c.level, at, "yasha.shino.waku", 0.7F, 1);
        c.draw(wait, (d, t, a) -> {
            // 縁は動かず、内へ内へと輪が寄る。縮み切った時に斬れる
            d.groundRing(WA.erode(0.10F + 0.5F * (1 - CoreCurve.out(a / 5F))).alpha(0.9F), at, r - 0.05F, r + 0.09F, 0.02F, g);
            for (int i = 0; i < 2; i++) {
                float q = CoreCurve.clamp(t * 1.5F - i * 0.5F), w = r * (1 - q * q);
                if (q > 0 && q < 1) d.groundRing(NAMI.erode(0.10F).alpha(0.5F + 0.5F * q), at, w, w + 0.22F * (1 - 0.6F * q), 0.05F + 0.08F * q, g);
            }
        });
        c.emit(FxStyle.spark().ramp(MIZU)).glow(0.5F).bloom(0.3F).at(at.add(0, 0.05, 0)).ring(r, 0.3F).upward(4).speed(0.03F, 0.08F).gravity(-0.002F).life(10, 18).size(0.018F, 0.034F).playSpeed().rate(1.5F, wait - 3);
        c.after(wait, () -> {
            NkSounds.play(c.level, at, "yasha.shino.nobori", 0.9F, 1);
            c.draw(20, (d, t, a) -> {
                float grow = CoreCurve.out(CoreCurve.clamp((a + 0.7F) / 2.6F)), gone = CoreCurve.clamp((a - 4) / 15F);
                d.at(at).rotY(yaw).cloth(TACHI.alpha(0.96F), 7, 18, (u, v, q) -> {
                    float w = 0.62F * (float) Math.pow(1 - v, 0.55) * (0.75F + 0.25F * Mth.sin(v * 3)), h = v * tall * grow;
                    q.set((u - 0.5F) * w * 1.5F + lean * v * v * 3 + 0.5F * v * v, h, 0.10F * Mth.sin(v * 6 + a * 0.4F) * (1 - v) + 0.22F * (0.25F - (u - 0.5F) * (u - 0.5F)));
                    // 根から裂けて、切っ先が最後まで残る
                    q.erode = Mth.clamp(gone * 1.9F - v * 0.95F, 0, 1);
                    q.heat = 0.42F + 0.5F * v + (u > 0.8F ? 0.4F : 0);
                });
                d.at(at).rotY(yaw).cloth(SEN.alpha(1 - gone), 2, 16, (u, v, q) -> {
                    float w = 0.62F * (float) Math.pow(1 - v, 0.55) * (0.75F + 0.25F * Mth.sin(v * 3)), h = v * tall * grow;
                    q.set(0.5F * w * 1.5F + (u - 0.5F) * 0.045F + lean * v * v * 3 + 0.5F * v * v, h, 0.10F * Mth.sin(v * 6 + a * 0.4F) * (1 - v));
                    q.erode = Mth.clamp(gone * 1.9F - v * 0.95F, 0, 1);
                });
                d.at(at).groundRing(NAMI.erode(0.15F + 0.85F * t).alpha(1), at, 2.1F * CoreCurve.out(t), 2.1F * CoreCurve.out(t) + 0.4F, 0.22F * (1 - t), g);
            });
            c.emit(FxStyle.spark().ramp(MIZU)).glow(0.35F).bloom(0.2F).at(at.add(0, 0.1, 0)).ring(0.3F, 0.3F).upward(16).speed(0.14F, 0.46F).gravity(-0.004F).drag(0.93F).life(14, 28).size(0.02F, 0.05F).streak(1.6F).burst(34);
            FxScreen.shake(0.22F, 4, at, 9);
        });
    }

    // ---- 最後の一太刀

    /** 雨も風も止む。波ひとつない水に、二人が逆さに立っている */
    private void shizuka(int late) {
        FxContext c = fx(who.position(), UP);
        Ame.rate(0, 26);
        Mizukagami.still(true);
        Mizukagami.sky(0x33506E, 0x070C1E, 1);
        sora(SEIJAKU, 36);
        Kyoku.stop(22);
        sound("yasha.shino.shizuka", 1.2F, 1);
        if (mine()) FxScreen.vignette(0x02060E, 0.62F, 150, 40);
        c.after(Math.max(1, 5 - late), () -> fumi(fx(who.position(), UP), who.position(), 0.8F));
        // 水鏡に、ひと雫ずつ
        for (int k : new int[] {30, 64}) c.after(Math.max(1, k - late), () -> {
            if (move != ShinoShibai.OWARI) return;
            Mizukagami.ripple(at(0.6, 0, 2.6), 0.16F);
            sound("yasha.shino.hitoshizuku", 0.8F, 1);
        });
    }

    /** 鯉口が鳴った。wait 後に、場をまるごと割る一本が走る */
    void owari(int wait) {
        duel = age;
        glint();
        FxContext c = fx(who.position(), UP);
        c.after(wait - 3, () -> {
            Ame.flash(0.9F);
            if (mine()) Sakuga.arm(8);
        });
        c.after(wait, () -> {
            slash(13, 1.4F, 5);
            Mizukagami.still(false);
            Mizukagami.ripple(who.position(), 1.5F);
        });
        c.after(wait + 22, () -> {
            Ame.rate(scene == Scene.FAREWELL ? 1.7F : -1.3F, 2);
            if (scene != Scene.FAREWELL) {
                agari();
                kyoku(20);
            }
            sound("yasha.shino.modoru", 1.3F, 0.94F);
        });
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
            case ShinoShibai.SAKASA -> {
                Ame.rate(normal * 1.35F, 20);
                c.after(Math.max(1, 24 - late), () -> Mizukagami.ripple(who.position(), 0.8F));
            }
            case ShinoShibai.OWARI -> shizuka(late);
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
            default -> {
                if (scene == Scene.FIGHT) Mizukagami.still(false);
                if (scene != Scene.FAREWELL && scene != Scene.SHIFT) Ame.rate(normal, 10);
            }
        }
    }

    /** 間合いの輪。水面に細い筆の輪が張り、息のたびに波紋がひとつ、足元から縁まで届く */
    private void maai(int late) {
        FxContext c = fx(who.position(), UP);
        FxGround g = c.ground(phase >= 3 ? 14 : 9);
        float r = (float) ShinoShibai.RING;
        c.draw(-1, (d, t, a) -> {
            float in = CoreCurve.out((a + late) / 14F), gone = move == ShinoShibai.IAI ? 0 : 1;
            if (gone > 0) return;
            Vec3 at = feet();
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
        slash((float) ShinoShibai.RING, 1, 2);
        Mizukagami.ripple(who.position(), 0.75F);
    }

    private void slash(float far, float k, int print) {
        Vec3 at = who.position().add(0, 1.18, 0), f = forward();
        FxContext c = fx(at, f);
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
            Sakuga.hold(2, 0.03F * k);
            FxScreen.shake(0.30F * k, 5, at, 24);
            c.after(2, () -> Sakuga.look(Sakuga.Look.HANGA, 0, print, 3, 0x0A1420, 0xCDE8F2));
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
        Vec3 a = i.at().add(i.dir().scale(-i.half())), b = i.at().add(i.dir().scale(i.half()));
        FxGround g = c.ground(13);
        c.draw(life + 14, (d, t, age) -> {
            float in = CoreCurve.out(age / 12F), cut = age - life, warn = Mth.clamp((cut + 12) / 12F, 0, 1);
            Vec3 m = i.at(), p = m.add(i.dir().scale(-i.half() * in)), q = m.add(i.dir().scale(i.half() * in));
            if (cut < 0) {
                float side = i.tilt() * 0.35F;
                d.at(m).cloth(MAKU.alpha((0.09F + 0.10F * warn) * in), 24, 5, (u, v, n) -> {
                    double s = (u * 2 - 1) * i.half() * in, h = v * 2.9 - 0.05, w = (h - 1.2) * side;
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
