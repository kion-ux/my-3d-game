package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 鉄心の舞台の素材: 月の光・木っ端・三日月の刃・持ち主の影・道具の模型 */
final class Akari {
    static final Vec3 UP = new Vec3(0, 1, 0);
    static final ResourceLocation E = Ohashi.E, HITO = NkId.of("textures/yasha/nananin.png");
    /** 月の光。白から、藍の影へ */
    static final FxRamp TSUKI = FxRamp.stops(0F, 0x12204C, 0.28F, 0x3C5CA8, 0.55F, 0x9DB8EA, 0.80F, 0xE8F0FF, 1F, 0xFFFFFF);
    static final FxRamp SHIRO = FxRamp.stops(0F, 0x565C68, 0.4F, 0xB8C0CC, 0.75F, 0xF2F2EC, 1F, 0xFFFFFF);
    static final FxRamp KURO = FxRamp.stops(0F, 0x030306, 0.5F, 0x0C0D14, 0.85F, 0x1E2230, 1F, 0x40485C);
    static final FxRamp SHU = FxRamp.stops(0F, 0x3A0808, 0.35F, 0xA8281A, 0.65F, 0xE8583A, 0.88F, 0xFFC4A0, 1F, 0xFFFFFF);
    static final FxRamp KI = FxRamp.stops(0F, 0x2C2320, 0.4F, 0x7A6856, 0.75F, 0xC4AE90, 1F, 0xF0E4CC);
    static final FxRamp HOKORI = FxRamp.stops(0F, 0x3C4256, 0.45F, 0x8C94A8, 0.8F, 0xC8CCD8, 1F, 0xF0F2F6);
    static final FxRamp TETSU = FxRamp.stops(0F, 0x0C0E14, 0.35F, 0x343A48, 0.7F, 0x8890A4, 1F, 0xE8ECF4);
    /** 七人の色（{@link Dougu} の順） */
    static final int[] IRO = {0x7FA4F0, 0xF2C04C, 0xFF86AC, 0x7ED08A, 0xBE94F2, 0xFF9A50, 0xF0F2F8};
    static final FxRamp[] NANA = new FxRamp[7];
    static final FxModel[] DOUGU = new FxModel[7];
    static final FxModel YA = new FxModel("item/dougu_ya"), FUNDOU = new FxModel("item/dougu_fundou"), KETA = new FxModel("item/dougu_keta"), OI = new FxModel("item/nanatsudougu");

    static {
        for (int i = 0; i < 7; i++) {
            int c = IRO[i];
            NANA[i] = FxRamp.stops(0F, FxRamp.mix(0x060A1C, c, 0.25F), 0.4F, FxRamp.mix(0x1C2A5C, c, 0.6F), 0.7F, c, 0.9F, FxRamp.mix(c, 0xFFFFFF, 0.7F), 1F, 0xFFFFFF);
            DOUGU[i] = new FxModel("item/dougu_" + Dougu.at(i).id);
        }
    }

    private Akari() {}

    static Vec3 cam() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    static void sound(FxContext c, Vec3 at, String id, float volume, float pitch) {
        NkSounds.play(c.level, at, "yasha.tetsu." + id, volume, pitch);
    }

    static float hash(int i) {
        return Mth.frac(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F);
    }

    static float u(float t) {
        return CoreCurve.clamp(t);
    }

    // ------------------------------------------------------------ 台紙

    /** 大橋の台紙 1024x512 から、一片 */
    static FxStyle e(int x, int y, int w, int h) {
        return FxStyle.texture(E).window(x / 1024F, y / 512F, (x + w) / 1024F, (y + h) / 512F);
    }

    /** 飛ぶ木っ端 */
    static FxEmitter koppa(FxContext c, Vec3 at, float r, Vec3 dir, float spread, float slow, float fast, float size) {
        return c.emit(e(672 + 32 * c.random.nextInt(4), 384, 32, 24).glow(0.06F).bloom(0).lit(0.75F).soft(0)).at(at).sphere(r).dir(dir, spread).speed(slow, fast).gravity(0.042F).drag(0.965F).tumble().spin(-26, 26).bounce(0.35F).life(22, 48).size(size * 0.5F, size * 1.3F).alpha(Curve.HOLD_FADE);
    }

    /** 大小の木っ端をまとめて */
    static void koppa(FxContext c, Vec3 at, float r, Vec3 dir, float power, int n) {
        for (int i = 0; i < 4; i++) koppa(c, at, r, dir, 55, 0.08F * power, 0.42F * power, 0.13F + 0.05F * i).burst(Math.max(1, n / 4));
    }

    /** 橋板の白い埃 */
    static FxEmitter hokori(FxContext c, Vec3 at, float r, float slow, float fast, float size) {
        return c.emit("dust_kick").ramp(HOKORI).matte().at(at.add(0, 0.14, 0)).ring(r, 0.5F).outward().lift(0.02F).speed(slow, fast).drag(0.87F).life(12, 28).size(size * 0.5F, size).alpha(0.8F, Curve.HOLD_FADE).playSpeed();
    }

    /** 月の光の粒 */
    static FxEmitter tsubu(FxContext c, FxRamp ramp, Vec3 at, float r, float slow, float fast) {
        return c.emit(FxStyle.spark().ramp(ramp)).glow(1).bloom(0.7F).at(at).sphere(r).outward().speed(slow, fast).drag(0.91F).turbulence(0.006F, 0.5F).life(12, 30).size(0.014F, 0.046F).streak(1.4F);
    }

    /** 青白い火花（鉄と鉄） */
    static void hibana(FxContext c, Vec3 at, Vec3 dir, float power, int n) {
        c.emit(FxStyle.spark().ramp(TSUKI)).glow(1).bloom(0.9F).at(at).sphere(0.08F).dir(dir, 65).speed(0.12F * power, 0.55F * power).gravity(0.03F).drag(0.93F).life(7, 18).size(0.012F, 0.034F).streak(2.4F).bounce(0.4F).burst(n);
    }

    /** 光の帯（板の面に寝かせる・立てる） */
    static FxStyle obi(FxRamp r, float alpha) {
        return FxStyle.strip().ramp(r).glow(0.95F).bloom(0.6F).edge(0, 0.42F).alpha(alpha).soft(0);
    }

    /** 毛筋の通った刃の跡 */
    static FxStyle ha(FxRamp r) {
        return FxStyle.tile("fude", "noise").ramp(r).glow(0.95F).bloom(0.7F).uvA(2, 1).uvB(3, 1).calm(0.35F).edge(0.05F, 0.30F).edgeSoft(0.12F).soft(0);
    }

    /** 三日月の輪の一片。水平に、中が厚く両の端が細い */
    static void mikazuki(FxDraw d, FxStyle s, Vec3 at, Vec3 dir, float r, float w, float arc, float tilt) {
        FxPath p = new FxPath();
        float yaw = (float) Mth.atan2(-dir.x, dir.z);
        int n = Math.max(12, Math.round(arc / 7));
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n * 2 - 1, a = yaw + q * arc * Mth.DEG_TO_RAD / 2, k = Mth.cos(q * Mth.HALF_PI);
            p.add(at.x - Mth.sin(a) * r, at.y + Mth.sin(q * Mth.HALF_PI) * tilt, at.z + Mth.cos(a) * r, w * k, Math.min(1, k * 2.2F));
        }
        d.ribbon(s, p);
    }

    // ------------------------------------------------------------ 持ち主の影

    static final int TATSU = 0, UTSU = 1, ARUKU = 2;

    /**
     * 持ち主の一人。月の光で透ける。目の方を向く一枚絵
     * @param dir その人の向いている方。画面で左右が決まる
     */
    static void hito(FxDraw d, int who, int sugata, Vec3 at, Vec3 dir, float size, float alpha, float erode) {
        Vec3 to = cam().subtract(at).multiply(1, 0, 1);
        if (to.lengthSqr() < 0.01 || alpha <= 0.01F) return;
        to = to.normalize();
        Vec3 right = new Vec3(-to.z, 0, to.x);
        // 絵の人は、画面の左を向いている。+Z から見た quad は裏返るので、right は画面の左
        boolean flip = dir.dot(right) < 0;
        float u0 = who * 128 / 1024F, u1 = (who + 1) * 128 / 1024F, v0 = sugata * 128 / 512F, v1 = (sugata + 1) * 128 / 512F, w = 54 / 16F * size, shin = sugata < 2 ? 0.16F : 0;
        FxStyle s = FxStyle.texture(HITO).window(flip ? u1 : u0, v0, flip ? u0 : u1, v1).tint(FxRamp.mix(IRO[who], 0xFFFFFF, 0.35F)).glow(0.85F).bloom(0.35F).lit(0).soft(0).alpha(alpha).erode(erode);
        d.at(at.add(0, w * (0.5 - 0.115), 0)).face(to.scale(-1)).move((flip ? 1 : -1) * w * shin, 0, 0).quad(s, w / 2, w / 2);
    }

    // ------------------------------------------------------------ 道具

    /** 道具の模型をそのままの絵で描く。d は握りの場所と向き（+Z が先の方）。size=1 で人の寸法、鉄心は 1.52 */
    static void dougu(FxDraw d, int i, float size, boolean saki, boolean ore) {
        FxModel m = DOUGU[i];
        m.body.springsEnabled = false;
        for (int k = 1; k <= 3; k++) m.body.visible("hibi" + k, false);
        m.body.visible("saki", saki).visible("ore", ore).visible("te_ya", false);
        m.draw(d, size, m.plain().lit(0.9F).glow(0.05F).solid(true));
    }

    /** 月の光で継いだ道具 */
    static void tsugi(FxDraw d, int i, float size, float alpha, float erode) {
        FxModel m = DOUGU[i];
        m.body.springsEnabled = false;
        for (int k = 1; k <= 3; k++) m.body.visible("hibi" + k, false);
        m.body.visible("saki", true).visible("ore", false).visible("te_ya", false);
        m.draw(d, size, m.skin(NANA[i]).heat(1.15F).glow(1).bloom(0.6F).solid(false).fresnel(0.5F, 2).alpha(alpha).erode(erode).soft(0));
    }

    /** 鎖。a から b へ、弛み sag（下へ） */
    static void kusari(FxDraw d, Vec3 a, Vec3 b, float sag, float link, FxStyle s) {
        FxPath p = new FxPath();
        int n = Math.max(4, (int) (a.distanceTo(b) * 2));
        for (int i = 0; i <= n; i++) {
            double q = i / (double) n;
            p.add(a.lerp(b, q).add(0, -sag * 4 * q * (1 - q), 0), 0.05F);
        }
        d.chain(s, p, link);
    }

    static FxStyle tetsu() {
        return FxStyle.tile("noise").uvA(1, 1).calm(0.75F).ramp(TETSU).heat(1.2F).glow(0.05F).bloom(0).lit(0.9F).soft(0).solid(true);
    }
}
