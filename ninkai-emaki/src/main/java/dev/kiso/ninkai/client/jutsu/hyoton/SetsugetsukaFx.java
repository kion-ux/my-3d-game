package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.hyoton.Setsugetsuka;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;

/**
 * 雪月花。題: 一太刀ごとに、世界が一枚の絵に替わる。
 * 流れ: 踏み込みに合わせて紙が刷かれ、降る雪だけが斬れる(9) → 夜が滲み下り、月を背に跳んで、月を三日月に斬る(32)
 *   → 斬り上げた線から薄紅の世界が開く(47) → 納刀の音(64)で、太刀傷から花が咲き満ちる → 絵が花びらになって散り、もとの景色へ戻る(80〜)。
 * 絵は術者本人の画面だけに掛かる。まわりの者には、氷の太刀筋と、空に残る三日月と、咲く花が見える。
 */
final class SetsugetsukaFx {
    private static final int YUKI = Setsugetsuka.YUKI, TOBU = Setsugetsuka.TOBU, TSUKI = Setsugetsuka.TSUKI, HANA = Setsugetsuka.HANA, CHIN = Setsugetsuka.CHIN, CHIRU = Setsugetsuka.CHIRU, OWARI = Setsugetsuka.OWARI;
    private static final FxRamp AI = FxRamp.stops(0F, 0x061233, 0.30F, 0x123A86, 0.55F, 0x3F7FCB, 0.76F, 0xA9D3F4, 0.90F, 0xF2FAFF, 1F, 0xFFFFFF), GETSU = FxRamp.stops(0F, 0x13245E, 0.28F, 0x3D5AA6, 0.52F, 0x9DB0D8, 0.72F, 0xF0E6BE, 0.88F, 0xFFFBEA, 1F, 0xFFFFFF);
    private static final SkyTone YORU = SkyTone.of(0x060C36, 0x1D3A90, 0x7C9BD8).glow(0xFFF6D8, 0.6F).stars(0.7F).dim(0.2F);
    private static final ResourceLocation EDA = ResourceLocation.fromNamespaceAndPath("ninkai", "textures/jutsu/hyoton/setsugetsuka_eda.png"), SUSUKI = ResourceLocation.fromNamespaceAndPath("ninkai", "textures/jutsu/hyoton/setsugetsuka_susuki.png");

    private SetsugetsukaFx() {}

    static void register() {
        FxRegistry.register("hyoton/setsugetsuka/mai", SetsugetsukaFx::mai);
        FxRegistry.register("hyoton/setsugetsuka/kizu", SetsugetsukaFx::kizu);
        FxRegistry.register("hyoton/setsugetsuka/tsubomi", SetsugetsukaFx::tsubomi);
    }

    private static float ease(float t, float a, float b) {
        return CoreCurve.smooth((t - a) / (b - a));
    }

    private static void mai(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x), foe = c.target, sun = f.scale(-0.35).add(right.scale(0.4)).add(0, 0.85, 0).normalize();
        boolean one = c.mine() && FxAnchor.firstPerson(who);
        float far = c.param(0, 3);
        Vec3 stand = c.pos.add(f.scale(far));
        // ---- 太刀と鞘
        Tachi tachi = new Tachi();
        Matrix4f te = new Matrix4f(), koshi = new Matrix4f(), saya = new Matrix4f();
        FxPose view = new FxPose();
        boolean[] osame = {false};
        c.draw(OWARI - 2, (d, t, age) -> {
            float len = age < CHIN - 10 ? CoreCurve.clamp((age - 6.8F) / 1.6F) : 1 - ease(age, CHIN - 3.4F, CHIN), gone = CoreCurve.clamp((age - OWARI + 14) / 11);
            float flash = (float) (Math.exp(-Math.abs(age - YUKI) * 0.5) + Math.exp(-Math.abs(age - TSUKI) * 0.5) + Math.exp(-Math.abs(age - HANA) * 0.5) + 0.8 * Math.exp(-Math.abs(age - CHIN) * 0.6));
            if (FxAnchor.firstPerson(who)) {
                if (!FirstPerson.arm(0, te)) return;
                FxDraw v = d.anchor(view.set(true, 0, 0, 0));
                v.matrix().mul(te).translate(0, -5, 0);
                tachi.draw(v, len, gone, flash, new Vec3(0.3, 0.8, 0.5).normalize());
                return;
            }
            if (who.isInvisible() || !BoneSources.matrix(who, "item_r", d.partial(), te)) return;
            Vec3 at = who.getPosition(d.partial());
            d.at(at).matrix().mul(te);
            tachi.draw(d, len, gone, flash, sun);
            if (!BoneSources.matrix(who, "hips", d.partial(), koshi)) return;
            // 鞘は、納まっている間の手と腰の間柄を覚えておいて、抜いた後も腰に付いていく
            if (age < 6.5F || !osame[0]) {
                saya.set(koshi).invert().mul(te);
                osame[0] = true;
            }
            d.at(at).matrix().mul(koshi).mul(saya);
            tachi.saya(d, gone, sun);
        });
        // ---- 音
        NkSounds.play(who, "hyoton.setsugetsuka.kamae", 1.6F, 1);
        c.after(YUKI - 2, () -> NkSounds.play(who, "hyoton.setsugetsuka.yuki", 2.6F, 1));
        c.after(TSUKI - 8, () -> NkSounds.play(who, "hyoton.setsugetsuka.tsuki", 2.8F, 1));
        c.after(HANA - 2, () -> NkSounds.play(who, "hyoton.setsugetsuka.hana", 2.6F, 1));
        c.after(CHIN, () -> NkSounds.play(who, "hyoton.setsugetsuka.chin", 2.4F, 1));
        c.after(CHIN + 1, () -> NkSounds.play(c.level, foe.add(0, 1.2, 0), "hyoton.setsugetsuka.saku", 3.2F, 1));
        c.after(CHIRU, () -> NkSounds.play(c.level, foe.add(0, 1.5, 0), "hyoton.setsugetsuka.chiru", 2.6F, 1));
        // ---- 雪の太刀: 横一文字
        fumikomi(c, who, f);
        c.after(YUKI, () -> {
            Vec3 at = who.position().add(0, 1.12, 0);
            tachisuji(c, at, f, -5, 1.35F, 3.95F, -112, 108, AI, 15);
            kirikona(c, at, f, right, AI, 0);
            // 斬れた雪が、足もとからめくれる
            Koori.yukikemuri(c, who.position().add(f.scale(1.2)), 1.5F, 9, 0.24F, c.mine() ? 0 : 1);
            if (c.mine()) FxScreen.shake(0.28F, 5);
        });
        // ---- 月の太刀: 天から円く。跡は氷の三日月になって残る
        c.after(TOBU, () -> Koori.yukikemuri(c, who.position(), 0.8F, 8, 0.26F, c.mine() ? 0 : 1));
        c.after(TSUKI, () -> {
            Vec3 at = who.position().add(0, 0.7, 0).add(f.scale(0.4));
            tachisuji(c, at, f, 90, 1.5F, 4.2F, 172, -62, GETSU, 12);
            mikazuki(c, at, f, sun);
            kirikona(c, at, f, new Vec3(0, 1, 0), GETSU, 1);
            if (c.mine()) FxScreen.shake(0.40F, 6);
        });
        c.after(TSUKI + 4, () -> Koori.yukikemuri(c, HakuginSekaiFx.ground(c, who.position(), 1, 5), 1.0F, 10, 0.30F, c.mine() ? 0 : 1));
        // ---- 花の太刀: 低い脇から斬り上げる
        c.after(HANA, () -> {
            Vec3 at = who.position().add(0, 1.15, 0);
            tachisuji(c, at, f, -52, 1.30F, 3.8F, 104, -100, Hanagoori.BENI, 15);
            kirikona(c, at, f, right.scale(-0.7).add(0, 0.7, 0), Hanagoori.BENI, 2);
            if (c.mine()) FxScreen.shake(0.30F, 5);
        });
        // 納刀: 鍔元の小さな光
        c.after(CHIN, () -> {
            FxPose o = new FxPose();
            Vec3 p = one ? null : c.bone("hand_r").resolve(1, o) && !o.view ? o.pos() : who.position().add(0, 0.9, 0);
            if (p != null) c.draw(7, (d, t, age) -> d.billboard(FxStyle.flare().ramp(Koori.SHIMO).glow(1).bloom(1.4F).lit(0).soft(0).alpha(1 - t), p, 0.62F * (1 - 0.6F * t), 20));
        });
        if (!c.mine()) {
            c.after(TOBU - 4, () -> Stage.sky(stand, 46, YORU, 6, 18, 12));
            return;
        }
        Stage.quiet(OWARI - 4);
        if (KooriGl.usable()) KooriGl.add(new Kakejiku(c, who, f, right, stand, foe, one));
        cuts(c, who, f, right, stand, foe);
    }

    private static void cuts(FxContext c, LivingEntity who, Vec3 f, Vec3 right, Vec3 stand, Vec3 foe) {
        CutList l = CutList.of(who, JutsuRank.A);
        Vec3 mid = stand.lerp(foe, 0.5);
        double s = l.side(mid, 4.8, 1.5, 0.2) < 0 ? -1 : 1;
        // 一: 真横。余白の紙に、踏み込みと横一文字
        l.cut(21).from(CutList.at(mid.add(right.scale(5.2 * s)).add(f.scale(-0.7)).add(0, 1.75, 0))).to(CutList.at(mid.add(right.scale(4.5 * s)).add(f.scale(0.1)).add(0, 1.95, 0))).look(CutList.at(mid.add(f.scale(-0.4)).add(0, 1.15, 0))).lookTo(CutList.at(mid.add(0, 1.2, 0))).fov(0, -0.06F).roll(0, 2).free();
        // 二: 相手の足もとから見上げる。月を背に跳ぶ影
        l.cut(24).from(CutList.at(foe.add(right.scale(1.25 * s)).add(f.scale(0.55)).add(0, 0.34, 0))).to(CutList.at(foe.add(right.scale(1.7 * s)).add(f.scale(0.35)).add(0, 0.48, 0))).look(CutList.at(stand.add(0, 2.95, 0))).lookTo(CutList.at(stand.add(0, 1.65, 0))).fov(0.02F, -0.02F).roll(-4, 1).free();
        // 三: 斬り上げから納刀まで。手もとへ寄っていく
        l.cut(17).from(l.me(2.1 * s, 1.10, 2.3)).to(l.me(1.35 * s, 1.05, 1.75)).look(l.me(0, 1.20, 0.2)).lookTo(l.me(-0.1 * s, 1.00, 0.2)).fov(0.04F, -0.16F).roll(3, 0).wipe(Sakuga.Wipe.HARAI, 6, 0xF7D9DF);
        // 四: 引き。花の下の二人
        l.cut(38).from(CutList.at(mid.add(right.scale(5.4 * s)).add(f.scale(-0.9)).add(0, 1.15, 0))).to(CutList.at(mid.add(right.scale(7.2 * s)).add(f.scale(-1.6)).add(0, 1.55, 0))).look(CutList.at(mid.add(f.scale(0.5)).add(0, 1.9, 0))).lookTo(CutList.at(mid.add(f.scale(0.3)).add(0, 2.3, 0))).fov(0, 0.04F).roll(-1, 0).free();
        l.out(8);
        // 一人称: 相手 → 月 → 見下ろす → 斬り上げに引かれて空 → 鯉口 → 咲く花 → 散る花びら
        l.gaze(0, 5, () -> foe.add(0, 1.15, 0), 0.92F).gaze(YUKI, 4, () -> foe.add(0, 1.25, 0).add(right.scale(0.5)), 0.85F, 5, 0).gaze(TOBU - 2, 7, () -> foe.add(0, 1.9, 0), 0.85F, 0, 0).gaze(TSUKI, 4, () -> foe.add(0, 0.7, 0), 0.88F, -2, 0).gaze(HANA - 1, 5, () -> foe.add(0, 1.6, 0).add(right.scale(-0.3)), 0.80F, -5, 0)
            .gaze(CHIN - 10, 7, () -> foe.add(0, 1.0, 0), 0.90F, 0, 0).gaze(CHIN + 1, 7, () -> foe.add(0, 1.6, 0), 0.88F, 0, 0.35F).gaze(CHIRU + 4, 10, () -> foe.add(0, 2.3, 0), 0.7F, 0, 0.35F).gaze(OWARI - 10, 9, null, 0);
        l.play();
        c.after(CHIN - 5, () -> Stage.hush(5));
        c.after(CHIN - 3, () -> Sakuga.hold(3, 0.04F));
        c.after(CHIN, () -> FxScreen.flash(0xFFF1F4, 0.22F, 5));
    }

    /** 踏み込み: 蹴った所の雪と、体の後ろへ流れる冷気 */
    private static void fumikomi(FxContext c, LivingEntity who, Vec3 f) {
        c.after(Setsugetsuka.FUMU, () -> {
            Koori.yukikemuri(c, who.position(), 0.7F, 8, 0.22F, c.mine() ? 0 : 1);
            c.every(4, i -> c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).lit(c.mine() ? 0 : 1).soft(0.8F).at(who.position().add(0, 0.35, 0)).sphere(0.35F).dir(f.scale(-1).add(0, 0.2, 0), 24).speed(0.06F, 0.20F).drag(0.88F).life(10, 18).size(0.25F, 0.55F).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(3));
        });
    }

    /** 太刀筋: 濃い筆の胴と、刃先の白い一線。走ってから、入りの側から消える */
    private static void tachisuji(FxContext c, Vec3 at, Vec3 f, float roll, float in, float out, float from, float to, FxRamp r, int life) {
        FxStyle fude = FxStyle.sprite("setsu_tachi").ramp(r).heat(1).glow(0).bloom(0.15F).lit(0).soft(0.05F).edgeSoft(0.12F), sen = FxStyle.strip().ramp(r).heat(1.3F).glow(0.9F).bloom(0.9F).lit(0).soft(0);
        c.draw(life, (d, t, age) -> {
            float run = CoreCurve.out((age + 0.9F) / 2.2F), a = Mth.lerp(run, from, to), gone = CoreCurve.clamp((age - 3.5F) / (life - 4.5F));
            d.at(at).face(f).rotZ(roll).slash(fude.heat(1 + 0.5F * (float) Math.exp(-age * 0.7)).erode(gone * gone * 0.98F), in, out, from, a);
            if (age < 6) d.at(at).face(f).rotZ(roll).slash(sen.alpha((1 - age / 6) * (1 - age / 6)), out - 0.10F, out + 0.10F, Mth.lerp(CoreCurve.clamp(age / 6), from, to), a);
            if (age < 3) d.warpHeat(at.add(f.scale(out * 0.6)), 2.2F, 0.30F * (1 - age / 3));
        });
        c.light(FxAnchor.at(at.add(f.scale(1.5))), 7, 0xDCEBFF, 1.2F, 6);
    }

    /** 斬った刃から散る粉。k=0 雪、1 月の光、2 花びら */
    private static void kirikona(FxContext c, Vec3 at, Vec3 f, Vec3 go, FxRamp r, int k) {
        Vec3 p = at.add(f.scale(2.2));
        c.emit(FxStyle.spark()).ramp(r).glow(0.8F).bloom(0.7F).lit(0).at(p).sphere(1.2F).dir(go.scale(k == 0 ? 1 : k == 1 ? -1 : 1).add(f.scale(0.4)), 34).speed(0.14F, 0.42F).gravity(0.012F).drag(0.90F).life(8, 18).size(0.02F, 0.045F).streak(2.6F).burst(22);
        if (k == 2) for (int i = 1; i <= 4; i++) c.emit("petal_" + i).ramp(Hanagoori.BENI).glow(0.02F).lit(0).at(p).sphere(1.0F).dir(go.add(f.scale(0.4)), 46).speed(0.10F, 0.34F).gravity(0.004F).drag(0.92F).turbulence(0.010F, 0.6F).life(24, 46).size(0.07F, 0.13F).tumble().burst(5);
        else c.emit("ice_shard").ramp(Koori.USUI).glow(0.2F).lit(0).at(p).sphere(1.2F).dir(go.add(f.scale(0.5)), 50).speed(0.08F, 0.26F).gravity(0.025F).drag(0.94F).life(14, 26).size(0.03F, 0.09F).spin(-20, 20).rotation(0, 360).pickFrame().burst(12);
    }

    /** 斬った跡が三日月の氷になって立ち、花の太刀で崩れる */
    private static void mikazuki(FxContext c, Vec3 at, Vec3 f, Vec3 sun) {
        Kata k = new Kata().sheet(0.5F);
        int n = 30;
        float R = 3.5F, r = 3.25F, dx = -0.62F;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float a = Mth.lerp(i / (float) n, 150, -72) * Mth.DEG_TO_RAD, w = Mth.sin(Mth.PI * i / n), j = 1 + 0.012F * (Koori.hash(i * 3 + 5) - 0.5F);
            float x = Mth.sin(a), z = Mth.cos(a), in = Mth.lerp((float) Math.pow(w, 0.8), 0.985F, 0.80F);
            p[i] = new float[]{x * R * j, z * R * j, x * R * in, z * R * in, 0.13F * w + 0.01F, i / (float) n};
        }
        for (int i = 0; i < n; i++) {
            float[] a = p[i], b = p[i + 1];
            for (int s = -1; s <= 1; s += 2) {
                float am = 0.62F, ax = Mth.lerp(am, a[2], a[0]), az = Mth.lerp(am, a[3], a[1]), bx = Mth.lerp(am, b[2], b[0]), bz = Mth.lerp(am, b[3], b[1]);
                k.erode = a[5];
                k.paint(0.90F + 0.10F * Koori.hash(i * 7 + s), 1.30F, 1).quad(ax, s * a[4], az, bx, s * b[4], bz, b[0], 0, b[1], a[0], 0, a[1], 0.95F, 1.6F);
                k.paint(0.84F + 0.12F * Koori.hash(i * 9 + s), 0.90F, 0.9F).quad(a[2], 0, a[3], b[2], 0, b[3], bx, s * b[4], bz, ax, s * a[4], az, 1.2F, 0.85F);
            }
        }
        k.erode = 0;
        float[] order = HyoujintouFx.order(k);
        FxStyle ice = FxStyle.tile("koori", "noise").uvB(0.31F, 0.27F).calm(0.25F).ramp(GETSU).heat(1.25F).glow(0.10F).bloom(0.45F).lit(0).soft(0.03F).edgeSoft(0.10F).alpha(0.86F).solid(true);
        Kudake[] ware = {null};
        int kuzu = HANA - TSUKI + 1;
        c.draw(kuzu + 26, (d, t, age) -> {
            d.at(at).face(f).rotZ(90);
            if (age < kuzu) {
                HyoujintouFx.open(k, order, CoreCurve.out((age - 0.5F) / 3.5F) * 1.15F);
                Koori.facets(d, ice.heat(1.25F + 0.8F * (float) Math.exp(-age * 0.35)), k, sun, 1.6F);
                return;
            }
            if (ware[0] == null) {
                HyoujintouFx.open(k, order, 2);
                ware[0] = new Kudake(k, 0.26F, 260, 7, (x, y, z, i, o) -> {
                    o[0] = -0.01F - 0.02F * Koori.hash(i);
                    o[1] = 0.05F * (Koori.hash(i * 3) - 0.5F);
                    o[2] = z * 0.012F;
                    o[3] = 1.5F * Koori.hash(i * 5);
                });
                ware[0].gravity = 0;
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - kuzu - 8) / 16)), age - kuzu, 0.7F, 0.3F, 0.8F, 0.4F, 1.6F);
        });
        c.light(FxAnchor.at(at.add(f.scale(2))), 8, 0xFFF3CF, 1.1F, 14);
    }

    // ------------------------------------------------------------ 斬られた者

    /** 傷は血ではなく、霜の細い線になって残り、花が咲くのを待つ */
    private static void kizu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int k = (int) c.param(0, 0);
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x);
        float w = Math.max(0.5F, e.getBbWidth()) * 0.95F, h = e.getBbHeight();
        Vec3 u = k == 0 ? right.add(0, 0.06, 0) : k == 1 ? new Vec3(0, 1, 0).add(right.scale(0.10)) : right.scale(-0.75).add(0, 0.75, 0);
        float l = k == 1 ? h * 0.46F : w * 0.80F;
        FxStyle hi = FxStyle.strip().ramp(Koori.SHIMO).heat(1.3F).glow(1).bloom(1).lit(0).soft(0), sen = FxStyle.strip().ramp(Koori.SHIMO).heat(1.1F).glow(0.25F).bloom(0.4F).lit(0).soft(0).bias(0.1F);
        int until = (k == 0 ? CHIN - YUKI : k == 1 ? CHIN - TSUKI : CHIN - HANA) + 2;
        c.draw(until, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial()).add(0, h * 0.56, 0).subtract(f.scale(w * 0.56));
            float g = CoreCurve.out((age + 0.5F) / 2);
            d.beam(sen, p.add(u.scale(-l)), p.add(u.scale(l * (2 * g - 1))), 0.030F);
            if (age < 5) d.beam(hi.alpha(1 - age / 5), p.add(u.scale(-l * 2.6)), p.add(u.scale(l * 2.6)), 0.075F * (1 - age / 5));
        });
        Vec3 p = e.position().add(0, h * 0.56, 0).subtract(f.scale(w * 0.5));
        c.emit("ice_shard").ramp(Koori.USUI).glow(0.35F).bloom(0.4F).at(p).line(p.add(u.scale(l)), 0.1F).dir(f.scale(-0.4).add(u), 46).speed(0.06F, 0.22F).gravity(0.03F).drag(0.94F).life(12, 22).size(0.03F, 0.08F).spin(-20, 20).rotation(0, 360).pickFrame().burst(10);
        c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.4F).at(p).sphere(w * 0.3F).dir(f, 40).speed(0.04F, 0.12F).drag(0.88F).life(8, 15).size(0.18F, 0.36F).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(4);
    }

    /** 太刀傷から霜の小枝が伸び、納刀の音で満開になり、風に散る */
    private static void tsubomi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int saku = (int) c.param(0, 17), chiru = (int) c.param(1, 33);
        float h = e.getBbHeight(), s = Mth.clamp(h / 1.8F, 0.75F, 1.7F);
        Vec3 f = c.dir, right = new Vec3(-f.z, 0, f.x), sun = f.scale(-0.4).add(right.scale(0.3)).add(0, 0.85, 0).normalize();
        Hanagoori ki = new Hanagoori((c.raw.seed() & 1023) + 3, s, (int) c.param(2, 1));
        Vec3[] at = {e.position().add(0, h * 0.56, 0)};
        c.draw(chiru + 26, (d, t, age) -> {
            if (e.isAlive() && age < chiru) at[0] = e.getPosition(d.partial()).add(0, h * 0.56, 0);
            float nobi = 0.42F * ease(age, 5, saku - 1) + 0.58F * CoreCurve.out((age - saku + 0.5F) / 4), saki = CoreCurve.clamp((age - saku) / 7), chiri = CoreCurve.clamp((age - chiru) / 22);
            ki.draw(d, at[0], nobi, saki, chiri, age, sun);
            if (saki > 0 && chiri < 1) d.light(at[0].add(0, 1, 0), 7, 0xFFD9E2, 1.1F * (1 - chiri) * (0.6F + 0.8F * (float) Math.exp(-(age - saku) * 0.2)));
        });
        c.after(saku, () -> {
            Vec3 p = at[0].add(0, 0.6, 0);
            for (int i = 1; i <= 4; i++) c.emit("petal_" + i).ramp(Hanagoori.BENI).heat(1.05F).glow(0.02F).lit(0).at(p).sphere(1.1F * s).outward().speed(0.12F, 0.34F).lift(0.05F).gravity(0.004F).drag(0.90F).turbulence(0.012F, 0.6F).life(34, 70).size(0.07F, 0.14F).tumble().burst(12);
            c.emit(FxStyle.flare()).ramp(Hanagoori.BENI).heat(1.3F).glow(1).bloom(1).at(p).sphere(1.8F * s).outward().speed(0.02F, 0.10F).drag(0.92F).life(10, 26).size(0.05F, 0.13F).alpha(Curve.BELL).burst(26);
            FxStyle wa = FxStyle.ring(0.90F, 0.06F).ramp(Hanagoori.BENI).heat(1.1F).glow(0.4F).bloom(0.5F).soft(0.3F);
            c.draw(10, (d, t, age) -> d.billboard(wa.alpha((1 - t) * 0.6F), p, (0.5F + 3.6F * CoreCurve.out(t)) * s, 0));
            FxScreen.shake(0.25F, 7, p, 20);
        });
        // 散る: 花びらが風下へ流れ、地に積もる
        c.after(chiru, () -> c.every(20, i -> {
            Vec3 wind = right.scale(0.8).add(f.scale(0.5)).add(0, 0.12, 0);
            for (int j = 1; j <= 4; j++) c.emit("petal_" + j).ramp(Hanagoori.BENI).heat(1.05F).glow(0).lit(0.25F).at(at[0].add(0, 0.7 * s, 0)).sphere(1.9F * s, 0.4F).dir(wind, 34).speed(0.05F, 0.17F).gravity(0.0052F).drag(0.965F).turbulence(0.012F, 0.5F).stick().life(60, 130).size(0.06F, 0.13F).tumble().burst(i < 10 ? 3 : 1);
        }));
    }

    // ------------------------------------------------------------ 三枚の絵

    /** 術者の画面に掛かる三枚の絵。人だけを残して世界を塗り替える */
    private static final class Kakejiku implements KooriGl.Scene {
        private final FxContext c;
        private final LivingEntity who;
        private final Vec3 f, right, stand, foe;
        private final boolean one;
        private final long born = dev.kiso.ninkai.client.fx.FxEngine.ticks();
        private final float[] nokosu = new float[32], se = new float[32];
        private Vec3 moto;

        Kakejiku(FxContext c, LivingEntity who, Vec3 f, Vec3 right, Vec3 stand, Vec3 foe, boolean one) {
            this.c = c;
            this.who = who;
            this.f = f;
            this.right = right;
            this.stand = stand;
            this.foe = foe;
            this.one = one;
        }

        private static int tex(ResourceLocation r) {
            AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(r);
            t.setFilter(true, false);
            return t.getId();
        }

        /** 画面での場所（縦の半分=1、横は縦横比）。後ろにあれば null */
        private static float[] utsusu(KooriGl.Frame m, Vec3 p, float aspect) {
            Vector4f q = new Vector4f((float) (p.x - m.cam.x), (float) (p.y - m.cam.y), (float) (p.z - m.cam.z), 1).mul(m.viewProj);
            return q.w <= 0.01F ? null : new float[]{q.x / q.w * aspect, q.y / q.w};
        }

        private static float[] or(float[] a, float x, float y) {
            return a == null ? new float[]{x, y} : a;
        }

        @Override
        public boolean draw(KooriGl.Frame m) {
            float t = m.tick - born + m.partial;
            if (t > OWARI - 2 || !who.isAlive()) return false;
            FxShader s = KooriGl.shader("fx_screen", "hyoton_setsugetsuka");
            if (s == null) return false;
            if (t < 4.5F) return true;
            var main = Minecraft.getInstance().getMainRenderTarget();
            float a = main.width / (float) main.height;
            // 視線が動いた分だけ、絵も奥にあるように動く。カットが切り替われば掛け直す
            Vector3f l = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
            Vec3 look = new Vec3(l.x, l.y, l.z);
            if (moto == null || !one && look.dot(moto) < 0.90) moto = look;
            float[] v = or(utsusu(m, m.cam.add(moto.scale(20)), a), 0, 0);
            float vx = Mth.clamp(-v[0] * (one ? 1 : 0.6F), -4, 4), vy = Mth.clamp(-v[1] * 0.35F, -0.45F, 0.45F);
            nokosu(m);
            Vec3 me = who.getPosition(m.partial);
            float[] k = or(utsusu(m, stand.add(f.scale(1.4)).add(0, 1.15, 0), a), 0, 0), tsuki = or(one ? utsusu(m, m.cam.add(f.scale(30)).add(right.scale(9)).add(0, 11, 0), a) : utsusu(m, stand.add(0, 3.05, 0), a), 0.2F, 0.4F);
            KooriGl.copy(true);
            KooriGl.plain();
            com.mojang.blaze3d.platform.GlStateManager._depthFunc(GL11C.GL_ALWAYS);
            m.use(s).set("Scene", 0).set("Depth", 1).set("Eda", 2).set("Susuki", 3);
            KooriGl.bind(2, tex(EDA));
            KooriGl.bind(3, tex(SUSUKI));
            KooriGl.bindCopy(0, 1);
            s.set("Toki", t, a, vx, vy)
                .set("Utsu", ease(t, 5, 9.5F), ease(t, 20.5F, 26), ease(t, HANA - 1.2F, HANA + 2.4F), CoreCurve.clamp((t - CHIRU - 1) / 21))
                .set("Kiri", k[1], one ? 0.05F : -0.05F, 0.065F * (1 - (float) Math.exp(-Math.max(0, t - YUKI) * 0.6)), t < YUKI - 0.4F ? 0 : (float) Math.exp(-Math.max(0, t - YUKI - 0.5F) * 0.16))
                .set("Tsuki", tsuki[0] + (one ? 0 : 0.12F), tsuki[1] + (one ? 0 : 0.10F), one ? 0.44F : 0.62F, ease(t, TSUKI - 1.5F, TSUKI + 3))
                .set("Hana", k[0], k[1], 0.9F, t < CHIN - 1 ? 0 : 1.1F * CoreCurve.clamp((t - CHIN + 1) / 9))
                .set("Kaze", Math.max(0, t - 45) * 0.018F + Math.max(0, t - CHIN) * 0.022F, t < CHIN ? 0.35F : 1, Math.max(0, t - CHIN) * 0.1F, 0)
                .setArray4("Nokosu", nokosu).setArray4("Se", se);
            KooriGl.screen();
            KooriGl.plain();
            return true;
        }

        /** 残す者: 術者と相手を先に、あとは近い順 */
        private void nokosu(KooriGl.Frame m) {
            List<LivingEntity> all = new ArrayList<>(c.level.getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(16, 8, 16), e -> !e.isInvisible() && !e.isSpectator()));
            all.sort(Comparator.comparingDouble(e -> e == who ? -1 : e.distanceToSqr(foe)));
            java.util.Arrays.fill(nokosu, 0);
            for (int i = 0; i < 8 && i < all.size(); i++) {
                LivingEntity e = all.get(i);
                Vec3 p = e.getPosition(m.partial).subtract(m.cam);
                nokosu[i * 4] = (float) p.x;
                nokosu[i * 4 + 1] = (float) p.y;
                nokosu[i * 4 + 2] = (float) p.z;
                nokosu[i * 4 + 3] = e == who ? 1.15F : e.getBbWidth() * 0.9F + 0.35F;
                se[i * 4] = e == who && one ? 0 : e.getBbHeight() + 0.55F;
                se[i * 4 + 1] = 1;
            }
        }
    }
}
