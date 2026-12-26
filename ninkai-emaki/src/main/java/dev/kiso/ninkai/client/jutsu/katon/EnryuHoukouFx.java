package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.katon.EnryuHoukou;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・炎龍咆哮の見た目。
 * 題: 寺の天井に描かれた「八方睨みの龍」。術者の脇の地から躍り出て、長い胴で術者をひと巻きし、頭上から睨む。
 * 流れ: 右の地が裂けて龍が飛び出し、術者の背後をひと巻きして頭上へもたげ(9)、天を仰いで吼える(輪の衝撃、草と砂が伏せる) → 首を引いては突き出し、口を開くたび龍頭の炎が左右へ弧を描いて噛みつく(8tickおき) → 口へ赤い火の玉が5つ吸われ、白く育って縮む(14) → 影絵2こま、龍がまるごと頭上を抜けて飛び込む → 地と天から牙が閉じ、二匹の昇り龍になって爆ぜる → 黒煙と牙の焦げ跡。
 * 見せ場: 三人称は、口に白い玉をためた龍が術者を抱えて鬣を流す1枚。一人称は、視界の上の縁に龍の顎と牙が張り出し、そこから龍頭が左右へ飛ぶ1枚。
 */
final class EnryuHoukouFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 鱗: 墨を含んだ臙脂 → 緋 → 橙 → 金。影を深くして彫りを見せる */
    static final FxRamp RYUU = FxRamp.stops(0F, 0x100204, 0.15F, 0x3C0508, 0.32F, 0x8C120C, 0.49F, 0xD6360E, 0.66F, 0xFF801E, 0.83F, 0xFFC64C, 1F, 0xFFF8DE);
    /** 頭だけは一番上を白にしない。口の中が金の炉に見え、集まる白い玉が際立つ */
    private static final FxRamp KAO = FxRamp.stops(0F, 0x100204, 0.15F, 0x3C0508, 0.32F, 0x8C120C, 0.49F, 0xD6360E, 0.66F, 0xF9701A, 0.83F, 0xFF9A2C, 1F, 0xFFC04A);
    /** 溜めの間の頭: 喉の奥が暗い赤から橙へ灼け、白い玉だけが白い */
    private static final FxRamp NODO = FxRamp.stops(0F, 0x100204, 0.15F, 0x34040A, 0.32F, 0x7A100C, 0.49F, 0xB8280C, 0.66F, 0xD23C0E, 0.83F, 0xE65014, 1F, 0xFF6E1E);
    private static final FxRamp MANE = FxRamp.stops(0F, 0x1E0306, 0.18F, 0x6E0C0C, 0.38F, 0xD02C0C, 0.58F, 0xFF7418, 0.78F, 0xFFC244, 1F, 0xFFF6D2);
    private static final FxRamp BLAST = FxRamp.stops(0F, 0x0E0708, 0.24F, 0x340A0C, 0.44F, 0xA81A10, 0.62F, 0xF0581A, 0.82F, 0xFFC04C, 1F, 0xFFF9DC);
    private static final FxRamp SMOKE = FxRamp.stops(0F, 0x0A0607, 0.32F, 0x221719, 0.56F, 0x4A3733, 0.72F, 0x7C5A4C, 0.84F, 0xC0602E, 1F, 0xFFB45C);
    private static final FxStyle CHAR = FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.42F), HIBI = FxStyle.tile("crack", "noise").uvA(1.5F, 1.5F).ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.85F).erode(0.10F);
    /** 火山の夜のような煤の空。龍の背の側から赤く照る */
    private static final SkyTone SUSU = SkyTone.of(0x16060A, 0x4A1410, 0xD8602A).cloud(0.85F, 0x1C0A0C, 0xFF7A34).swirl(0.35F).glow(0xFF8A3C, 0.55F).land(0xFFA066, 0.50F, 0.26F).dim(0.36F);
    private static final Kage AKA = Kage.of(0xC4200E, 0x0E0406, 0xFFE4A0, 2).flip(1);
    private static final float LENGTH = 37F, GIRTH = 1.22F;
    /** 立っている龍を、飛び込む龍へ引き渡す（loom の実体番号 → 龍） */
    private static final Map<Integer, Dragon> READY = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Dragon> e) {
            return size() > 16;
        }
    };

    private EnryuHoukouFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/enryu_houkou/loom", (JutsuZone e) -> new Loom(e));
        FxRegistry.registerEntity("katon/enryu_houkou/head", (JutsuProjectile e) -> new Head(e));
        FxRegistry.registerEntity("katon/enryu_houkou/taiga", (JutsuProjectile e) -> new Taiga(e));
        FxRegistry.register("katon/enryu_houkou/bite", EnryuHoukouFx::bite);
        FxRegistry.register("katon/enryu_houkou/fall", EnryuHoukouFx::fall);
    }

    // ------------------------------------------------------------ 龍の体

    /** 炎の形をした鬣の房。根元は首に付き、先は胴の通った跡をなぞるので、首が動くと数こま遅れて流れる */
    private static void mane(FxDraw d, FxSerpent s, FxStyle st, int n, float from, float to, float len, float width, float t, float gone) {
        float shown = s.shown();
        for (int i = 0; i < n; i++) {
            float q = i / (float) n, s0 = Mth.lerp(q, from, to);
            if (s0 > shown * 0.8F) break;
            // 背から脇まで。左右交互に、段ごとにずらす
            float ang = ((i & 1) == 0 ? 1 : -1) * (8 + 104 * Mth.frac(i * 0.382F)) * Mth.DEG_TO_RAD, own = len * (0.70F + 0.60F * Mth.frac(i * 0.618F)) * (1 - 0.35F * q), wide = width * (0.75F + 0.5F * Mth.frac(i * 0.77F));
            Vec3 root = s.at(s0), dir = s.at(Math.max(0, s0 - 0.25F)).subtract(s.at(s0 + 0.25F)).normalize();
            Vec3 up = UP.subtract(dir.scale(dir.y));
            up = up.lengthSqr() < 0.03 ? s.heading().scale(-1) : up.normalize();
            Vec3 left = up.cross(dir).normalize(), out = up.scale(Mth.cos(ang)).add(left.scale(Mth.sin(ang))), across = out.cross(dir).normalize();
            float r = s.radiusAt(s0) * 0.80F, ph = i * 1.71F;
            d.at(root).cloth(st, 6, 7, (u, v, o) -> {
                float reach = r + own * (0.62F * v - 0.22F * v * v), sway = own * 0.17F * v * Mth.sin(t * 0.42F - v * 3.1F + ph), flick = own * 0.10F * v * v * Mth.sin(t * 0.83F - v * 5F + ph * 2);
                Vec3 spine = s.at(s0 + own * 0.86F * v).subtract(root);
                float w = wide * (float) Math.pow(Math.max(0, Mth.sin(Mth.PI * Math.min(1, 0.20F + 0.80F * v))), 0.75) , a = u * Mth.TWO_PI, side = Mth.cos(a) * w + sway, thick = Mth.sin(a) * w * 0.42F + reach + flick;
                o.set((float) (spine.x + across.x * side + out.x * thick), (float) (spine.y + across.y * side + out.y * thick + own * 0.20F * v * v), (float) (spine.z + across.z * side + out.z * thick));
                o.heat = 1.06F - 0.62F * v + 0.16F * Mth.sin(a);
                o.erode = Mth.clamp(gone * 1.2F + 0.55F * CoreCurve.smooth((v - 0.62F) / 0.38F), 0, 1);
            });
        }
    }

    private static final class Dragon {
        final FxModel head = new FxModel("jutsu/enryuu").play("fly"), claw = new FxModel("jutsu/enryuu_ashi").play("drift");
        final FxStyle skin = burn(head.skin(KAO)), back = burn(FxSerpent.skin("jutsu/enryuu_se", RYUU)), belly = FxSerpent.skin("jutsu/enryuu_hara", RYUU).flow("flame", 0.35F).uvB(0.8F, 0.6F).scrollB(0F, 0.04F).heat(1.12F).bloom(0.4F),
            arm = burn(claw.skin(RYUU)), ridge = burn(FxSerpent.skin("jutsu/enryuu_hire", RYUU)).heat(1.0F), tuft = Homura.fire(MANE, 1F, 0.6F, -0.07F).calm(0.55F).heat(1F).glow(0.16F).bloom(0.4F).edgeSoft(0.08F);
        final FxStyle eye = FxStyle.glow().ramp(FxRamp.GOLD).heat(1.1F).glow(1).bloom(0.9F).soft(0), ember = FxStyle.glow().ramp(MANE).heat(0.9F).glow(0.6F).bloom(0.5F).soft(0);
        final FxSerpent body;
        final float size;
        final int tufts;
        /** 吸った息。胸のふくらみ 0..1 */
        float breath;
        Vec3 base = Vec3.ZERO, seen;
        boolean taken;

        Dragon(float length, float girth, boolean whole) {
            size = girth;
            tufts = whole ? 30 : 11;
            FxStyle flames = Homura.fire(MANE, 1.2F, 0.7F, 0.07F).calm(0.35F).heat(1.0F).glow(0.25F).bloom(0.5F).edgeSoft(0.12F);
            body = new FxSerpent(length, girth).girth(u -> FxSerpent.DRAGON.at(u) * (1 + 0.42F * this.breath * (float) Math.exp(-(u - 0.20F) * (u - 0.20F) / 0.007F))).back(back).belly(belly)
                .fin(new FxSerpent.Fin(ridge).height(girth * 1.2F).range(0F, 0.95F).rake(0.4F).flutter(0.08F, 1.6F, 0.25F).tile(girth * 4F))
                .fin(new FxSerpent.Fin(flames).height(girth * 1.7F).range(0F, 0.98F).rake(1.2F).flutter(0.35F, 2.2F, 0.45F).heat(0.95F, 0.45F).fray(1F))
                .head(head, whole ? 1.12F : 1.35F, skin).swim(girth * 0.28F, whole ? 8.8F : length * 0.42F, 0.17F);
            if (whole) body.attach(claw, 0.13F, 0F, 1.08F, arm);
        }

        private static FxStyle burn(FxStyle s) {
            return s.flow("flame", 0.46F).uvB(1.3F, 0.55F).scrollB(0.006F, 0.045F).heat(0.90F).glow(0.30F).bloom(0.35F);
        }

        void heat(float k) {
            skin.heat(k);
            back.heat(k);
            arm.heat(k);
        }

        void draw(FxDraw d, float t, float gone) {
            body.dying(gone).draw(d);
            if (gone < 0.98F) mane(d, body, tuft, tufts, size * 0.15F, size * (tufts > 20 ? 5.2F : 3.4F), size * 2.7F, size * 0.34F, t, gone);
            Vec3 a = head.at("eye_r"), b = head.at("eye_l");
            if (a != null && gone < 0.7F) {
                d.billboard(eye.alpha(0.85F), a, size * 0.20F, 0);
                d.billboard(eye, b, size * 0.20F, 0);
            }
        }
    }

    // ------------------------------------------------------------ 術者を抱いて立つ龍

    private static final class Loom extends BodyFx<JutsuZone> {
        private final Dragon ryuu = new Dragon(LENGTH, GIRTH, true);
        private final Vec3[] way = new Vec3[8];
        private Vec3 f, hole;
        private float drawn, reach = 1;
        private int barks, barkAt = -99, gatherAt = -1, endAge = -1;
        private Sky sky;
        private final java.util.List<dev.kiso.ninkai.client.fx.stage.Glow> fires = new java.util.ArrayList<>();
        private final FxStyle red = FxStyle.disc().ramp(FxRamp.stops(0F, 0x5A0408, 0.5F, 0xD8140C, 0.8F, 0xFF5A20, 1F, 0xFFB060)).glow(0.15F).bloom(0.7F).soft(0), wisp = Homura.fire(MANE, 1.4F, 1F, 0.1F).heat(1.1F).glow(0.4F).bloom(0.6F).edge(0.1F, 0.3F),
            orb = FxStyle.tile("flame", "noise").uvA(3, 2).scrollA(0.05F, 0.03F).uvB(4, 3).scrollB(-0.07F, 0.05F).warp(0.4F).calm(0.6F).ramp(FxRamp.stops(0F, 0xFF9A3A, 0.4F, 0xFFD27A, 0.75F, 0xFFF2C8, 1F, 0xFFFFFF)).heat(1.5F).glow(0.85F).bloom(1.2F).soft(0).lit(0).edge(0, 0), glare = FxStyle.glow().ramp(MANE).heat(1.0F).glow(0.75F).bloom(0.5F).soft(0),
            tongue = Homura.fire(MANE, 1.2F, 0.55F, 0.06F).calm(0.60F).edge(0.05F, 0);

        Loom(JutsuZone e) {
            super(e);
            READY.put(e.getId(), ryuu);
            LoopSound.follow(e, "katon.enryu_houkou.loop", 1.5F, () -> endAge < 0 && gatherAt < 0).fade(4, 3);
        }

        /** 地の底から首をもたげる道。最後が頭の付け根。術者の左後ろから頭上へ回り込み、真後ろ（自分の三人称カメラ）を空ける */
        private void road(LivingEntity who, float partial, float now, boolean fp) {
            Vec3 look = who.getViewVector(partial), h = new Vec3(look.x, 0, look.z);
            h = h.lengthSqr() < 1e-4 ? f == null ? new Vec3(0, 0, 1) : f : h.normalize();
            f = f == null ? h : f.lerp(h, 1 - Math.pow(0.55, Mth.clamp(now - drawn, 0, 3))).normalize();
            drawn = now;
            Vec3 eye = who.getEyePosition(partial), side = new Vec3(-f.z, 0, f.x), maw = EnryuHoukou.maw(who, partial);
            float up = (float) (maw.y - eye.y), since = now - barkAt, wind, lunge;
            // 首の山: 引いて息を吸う(wind) → 突き出して吼える(lunge)。吼えるたび左右へ振る
            if (gatherAt >= 0) {
                wind = CoreCurve.smooth((now - gatherAt) / 8F);
                lunge = 0;
            } else if (barks == 0) {
                wind = CoreCurve.smooth((now - 3.5F) / 4.5F);
                lunge = 0;
            } else {
                lunge = CoreCurve.smooth((since + 0.4F) / 1.6F) * (1 - CoreCurve.smooth((since - 2F) / 3F));
                wind = since < 1.6F ? 1 - CoreCurve.smooth((since + 0.4F) / 1.6F) : barks < EnryuHoukou.HEADS ? CoreCurve.smooth((since - 3.4F) / 3.6F) : 0.4F * CoreCurve.smooth((since - 3.4F) / 4F);
            }
            float turn = (barks % 2 == 0 ? -1 : 1), swing = barks == 0 || gatherAt >= 0 ? 0 : 1, much = fp ? 0.55F : 1;
            ryuu.breath = gatherAt >= 0 ? wind * 1.2F : wind;
            // 放つ間、首は術者の頭上を越えて前へ出る。背中越しの目にも、もたげた頭が画面の上に入る。溜めでは術者の真上へ戻る
            float front = fp ? 0 : reach * Mth.clamp((up - 1.4F) / 1.6F, 0, 1) * (gatherAt < 0 ? 1 : 1 - CoreCurve.smooth((now - gatherAt) / 4F));
            // 一人称では顎が視界の上の縁にかかる所まで前へ出す
            double ahead = (fp ? 1.05 : 0.45 + 4.1 * front) + much * (Mth.lerp(front, 1.35, 1.9) * lunge - Mth.lerp(front, 1.35, 2.0) * wind);
            double high = (fp ? up * 0.80 : up * (1 - 0.34 * front)) + much * (1.15 * wind - Mth.lerp(front, 0.55, 0.45) * lunge) + 0.12 * Mth.sin(now * 0.19F);
            // 離れて見る目には、息を吸う首をもっと高くもたげる
            float afar = fp || gatherAt >= 0 ? 0 : CoreCurve.smooth((float) (net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(eye) - 8) / 6F) * Mth.clamp((up - 2.5F) / 1.5F, 0, 1);
            high += afar * (2.6 * wind - 0.4 * lunge);
            ahead -= afar * 1.3 * wind;
            float lean = much * (0.42F * Mth.sin(now * 0.13F) + swing * turn * (1.15F * lunge - 0.8F * wind)) + 0.9F * front;
            float roll = now * 0.17F;
            if (hole == null) hole = eye.add(f.scale(-2.2)).add(side.scale(6.4)).add(0, -who.getEyeHeight(), 0);
            Vec3 o = who.getPosition(partial), deep = new Vec3(hole.x, o.y, hole.z);
            way[0] = deep.add(0, -7, 0);
            way[1] = deep.add(0, -1.3, 0);
            way[2] = deep.add(f.scale(-2.6)).add(side.scale(-0.9 + 0.5 * Mth.sin(roll))).add(0, 2.4 + 0.8 * Mth.sin(roll + 0.6F), 0);
            way[3] = o.add(f.scale(-7.8 + 0.7 * Mth.sin(roll - 0.9F))).add(side.scale(0.6)).add(0, 1.45 + 0.5 * Mth.sin(roll - 0.8F), 0);
            way[4] = o.add(f.scale(-6.2 - 0.9 * wind + 0.9 * lunge)).add(side.scale(-5.9 - 0.6 * Mth.sin(roll - 2.0F))).add(0, 1.7 + 0.5 * Mth.sin(roll - 2.2F) + 0.5 * wind, 0);
            way[5] = eye.add(f.scale(-1.7 + 0.7 * front - 0.9 * wind + 0.7 * lunge)).add(side.scale(-5.4 - 0.5 * lean)).add(0, up * (0.62 + 0.12 * front) + 0.5 * wind, 0);
            way[6] = eye.add(f.scale(-1.35 + 2.9 * front + (0.45 + 0.6 * front) * lunge - (0.8 + 0.5 * front) * wind)).add(side.scale(-1.9 - 0.9 * front + 0.45 * lean)).add(0, high + 0.45 + 0.65 * front + 0.25 * wind, 0);
            way[7] = eye.add(f.scale(ahead)).add(side.scale(lean)).add(0, high - 0.12, 0);
        }

        private Vec3 along(float s) {
            int i = Mth.clamp((int) s, 0, 6);
            float k = s - i, k2 = k * k, k3 = k2 * k;
            Vec3 a = way[Math.max(0, i - 1)], b = way[i], c = way[i + 1], g = i + 2 > 7 ? way[7].add(way[7].subtract(way[6]).multiply(1, 0.2, 1)) : way[i + 2];
            return b.scale(2).add(c.subtract(a).scale(k)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(g).scale(k2)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(g).scale(k3)).scale(0.5);
        }

        @Override
        protected void update() {
            int p = Math.round(e.fxParam());
            if (p >= EnryuHoukou.GATHERING) {
                if (gatherAt < 0) {
                    gatherAt = age;
                    ryuu.head.play("roar", 1.6F);
                    Vec3 m = mouth();
                    stage();
                    FxStyle line = FxStyle.spark();
                    // 周りの火の粉が口へ吸われる
                    c.emit(line).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(m).sphere(4.2F, 0.5F).inward().speed(0.05F, 0.12F).attract(this::mouth, 0.10F, 0.35F).life(8, 12).size(0.03F, 0.06F).streak(1.5F).core().rate(9, 9);
                    c.emit("smoke_trail").ramp(SMOKE).matte().at(m).sphere(4.5F, 0.5F).inward().speed(0.05F, 0.1F).attract(this::mouth, 0.08F, 0.5F).life(8, 12).size(0.3F, 0.6F).alpha(0.5F, Curve.BELL).rate(2, 6);
                }
            } else if (p > barks) {
                barks = p;
                barkAt = age;
                Vec3 m = mouth(), g = f == null ? c.dir : f;
                c.emit("fire_tongue").ramp(MANE).glow(0.3F).bloom(0.45F).at(m).dir(g, 26).speed(0.25F, 0.6F).drag(0.86F).life(7, 13).size(0.35F, 0.75F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 0.5F)).heat(Curve.of(0, 1.2F, 1, 0.5F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-40, 40).burst(5);
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(m).dir(g, 34).speed(0.4F, 1.0F).drag(0.92F).gravity(0.012F).life(8, 18).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(12);
                FxScreen.shake(0.22F, 5, m, 12);
            }
            if (e.ending()) {
                if (endAge < 0) {
                    endAge = age;
                    if (sky != null) sky.end();
                }
                return;
            }
            if (hole == null) return;
            if (sky == null) {
                Vec3 far = hole.add(f.scale(-34)).add(0, 9, 0), low = hole.add(0, 1.4, 0);
                sky = Stage.sky(hole, 110, SUSU, 9, 105, 60).glowAt(far);
                // 裂け目の火が、龍と術者を下と後ろから照らす
                fires.add(Stage.shine(() -> low, 26, 0xFF7A2C, 0.85F, 5, 70, 14));
            }
            if (gatherAt >= 0 && age == gatherAt + EnryuHoukou.GATHER - 4 && c.mine()) Stage.hush(4);
            if (gatherAt >= 0 && age == gatherAt + EnryuHoukou.GATHER - 2 && c.mine()) Sakuga.hold(2, 0.05F);
            if (e.owner() != null) {
                // 行く手の壁に頭が埋まらないだけ前へ出す
                Vec3 a = e.owner().getEyePosition().add(0, 1, 0), b = a.add(f.scale(8));
                double free = c.level.clip(new net.minecraft.world.level.ClipContext(a, b, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e.owner())).getLocation().distanceTo(a);
                reach = Mth.lerp(0.3F, reach, (float) Mth.clamp((free - 2.5) / 5, 0, 1));
            }
            if (age <= 2) erupt();
            // 口は吼える4tick前から開き始め、撃った直後に噛み合う
            if (age == 3) ryuu.head.play("roar", 1.6F);
            if (gatherAt < 0 && barks > 0 && barks < EnryuHoukou.HEADS && age == barkAt + EnryuHoukou.EVERY - 4) ryuu.head.play("bite", 1.15F);
            if (age == 5) for (int i = 3; i <= 4; i++) c.decal(CHAR, new Vec3(way[i].x, hole.y + 0.05, way[i].z), 2.4F, i * 40, 62);
            if (age == 5 && c.mine() && e.owner() instanceof LivingEntity who) {
                // 一人称: 吼える口をひと目見上げ、撃つ前に的へ戻す
                CutList eyes = CutList.of(who, JutsuRank.A);
                eyes.gaze(0, 4, this::mouth, 0.42F).gaze(6, 4, null, 0);
                eyes.play();
            }
            if (age == EnryuHoukou.ROAR + 1) howl();
            Vec3 lip = new Vec3(hole.x, e.owner() == null ? hole.y : hole.y, hole.z);
            // 裂け目から立つ炎と黒煙
            c.emit("fire_tongue_b").ramp(MANE).glow(0.2F).bloom(0.4F).at(lip).ring(1.5F, 0.3F).upward(16).speed(0.05F, 0.14F).lift(0.01F).drag(0.93F).life(9, 16).size(0.45F, 0.95F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 0.5F)).erode(Curve.of(0, 0, 0.6F, 0.1F, 1, 1)).randomStart().burst(2);
            if (age % 5 == 0) c.emit("smoke_billow").ramp(SMOKE).glow(0.04F).lit(0.8F).soft(1.4F).at(lip.add(0, 0.4, 0)).ring(1.7F, 0.4F).upward(30).speed(0.05F, 0.11F).drag(0.95F).life(18, 30).size(0.7F, 1.5F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.6F)).heat(Curve.of(0, 1.25F, 0.25F, 0.8F, 1, 0.5F)).alpha(0.34F, Curve.HOLD_FADE).erode(Curve.of(0, 0.25F, 0.4F, 0.40F, 1, 1)).rotation(-60, 60).burst(1);
            Vec3 on = ryuu.body.at(c.rand(0.5F, 7));
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(on).sphere(0.9F).upward(60).speed(0.04F, 0.14F).lift(0.015F).drag(0.95F).turbulence(0.02F, 0.6F).life(14, 30).size(0.02F, 0.05F).sizeCurve(Curve.SHRINK).streak(0.8F).burst(3);
        }

        /** 溜め: 光が口へ集まり、三人称は龍の正面、撃ってからは真横から、放たれる姿と噛み砕くまでを追う2枚のカット */
        private void stage() {
            // 影側を沈めると、口の中の白と金まで濁る。溜めの間は沈めない
            for (var g : fires) g.shade(0);
            Stage.shine(this::mouth, 18, 0xFF7A2C, 0.75F, 9, 6, 6).shade(0);
            Stage.bloom(c, this::mouth, 30, 0xFFA050, 0.55F, 9, 5, 8);
            if (!(e.owner() instanceof LivingEntity who)) return;
            CutList cuts = CutList.of(who, JutsuRank.A);
            cuts.cut(EnryuHoukou.GATHER).from(cuts.me(3.6, 0.45, 8.4)).to(cuts.me(2.5, 0.35, 6.9)).look(cuts.me(-0.8, 4.0, 0.6)).roll(-4, 1).fov(0.06F, -0.06F);
            cuts.cut(27).from(cuts.me(10.5, 0.9, 3.0)).to(cuts.me(11.5, 1.5, 0.8)).look(() -> ryuu.seen == null ? ryuu.base : ryuu.seen).fov(0.18F, 0.26F).roll(4, 0).wipe(Sakuga.Wipe.HIKARI, 5, 0xFFC070);
            cuts.out(7);
            cuts.gaze(0, 8, this::mouth, 0.32F).gaze(EnryuHoukou.GATHER, 3, () -> ryuu.base, 0.35F, 0, 0.8F).gaze(EnryuHoukou.GATHER + 12, 10, null, 0);
            cuts.play();
        }

        private Vec3 mouth() {
            Vec3 m = ryuu.head.at("mouth"), t = ryuu.head.at("throat");
            return m == null || t == null ? e.position().add(0, 4, 0) : m.lerp(t, 0.35);
        }

        /** 最初の咆哮: 口から抜ける輪、地をなでて伏せる草と砂 */
        private void howl() {
            LivingEntity who = e.owner();
            if (who == null) return;
            Vec3 m = mouth(), o = who.position(), g = f == null ? c.dir : f;
            FxGround land = c.ground(15);
            c.draw(10, (d, t, age) -> d.warpRing(m, 9, t, 0.20F, 1.4F * (1 - t)));
            c.draw(3, 10, (d, t, age) -> d.warpRing(m, 6, t, 0.16F, 1.0F * (1 - t)));
            FxStyle gust = FxStyle.tile("wind", "noise").uvA(14, 1).uvB(9, 1).scrollA(0.02F, -0.05F).ramp(c.dustRamp(o)).matte().edge(0, 0.46F).edgeSoft(0.25F).soft(0.4F);
            for (int k = 0; k < 2; k++) c.draw(k * 4, 15, (d, t, age) -> {
                float R = 2 + 11F * CoreCurve.out(t);
                d.groundRing(gust.erode(0.20F + 0.80F * t).alpha(0.75F), o, R * 0.62F, R, 0.9F * (1 - t) + 0.12F, land);
            });
            c.emit("dust_kick").ramp(c.dustRamp(o)).matte().at(o.add(0, 0.1, 0)).ring(2.6F, 0.6F).outward().speed(0.35F, 0.75F).lift(0.02F).drag(0.86F).life(12, 22).size(0.35F, 0.8F).alpha(0.55F, Curve.HOLD_FADE).burst(12);
            c.emit("fire_tongue").ramp(MANE).glow(0.3F).bloom(0.45F).at(m).dir(g.add(0, 0.35, 0), 30).speed(0.3F, 0.7F).drag(0.86F).life(8, 14).size(0.35F, 0.8F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 0.4F)).heat(Curve.of(0, 1.2F, 1, 0.5F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-40, 40).burst(8);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(m).dir(g, 50).speed(0.4F, 1.1F).drag(0.92F).gravity(0.010F).life(10, 22).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(18);
            FxScreen.shake(0.55F, 12, m, 26);
            if (c.mine()) FxScreen.radialBlur(0.22F, 8);
        }

        private void erupt() {
            if (age != 1) return;
            Vec3 h = hole;
            FxGround g = c.ground(8);
            c.decal(CHAR, h, 3.0F, 0, 200);
            c.decal(HIBI, h, 2.9F, 25, 300);
            c.decal(FxStyle.tile("crack", "noise").uvA(1.4F, 1.4F).ramp(MANE).heat(0.95F).glow(0.8F).bloom(0.8F).erode(0.12F), h, 3.2F, c.rand(0, 360), 90);
            c.debris(h.add(0, 0.2, 0), UP, 55, 0.5F, 22, 0.28F);
            c.emit("smoke_poof").ramp(c.dustRamp(h)).matte().soft(0.5F).at(h).ring(1.6F, 0.4F).outward().speed(0.12F, 0.28F).lift(0.05F).drag(0.88F).life(18, 34).size(0.8F, 1.8F).alpha(Curve.of(0, 0.6F, 1, 0.45F)).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).burst(7);
            FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(c.dustRamp(h)).matte().alpha(0.7F).edgeSoft(0.4F);
            c.draw(16, (d, t, age) -> d.groundRing(dust.erode(0.25F + 0.75F * t), h, 1.2F + 4.6F * CoreCurve.out(t), 2.2F + 5.2F * CoreCurve.out(t), 0.8F * (1 - t) + 0.1F, g));
            FxScreen.shake(0.45F, 10, h, 18);
        }

        @Override
        public void render(FxDraw d, float partial) {
            LivingEntity who = e.owner();
            if (who == null || ryuu.taken) return;
            float now = age - 1 + partial;
            boolean fp = FxAnchor.firstPerson(who);
            road(who, partial, now, fp);
            float in = CoreCurve.clamp(now / 8F), go = Math.min(7F, 0.8F + 6.2F * (0.45F * in + 0.55F * CoreCurve.smooth(in))), gone = endAge < 0 ? 0 : CoreCurve.clamp((now - endAge + 1) / 14F);
            // 引き渡しを待つ間は消さない
            if (gatherAt >= 0 && now - gatherAt < EnryuHoukou.GATHER + 5) gone = 0;
            FxSerpent s = ryuu.body.start(along(0), UP);
            float clock = 0;
            for (float q = 0.12F; q < go; q += 0.12F) s.follow(along(q), clock += 0.4F);
            ryuu.base = along(go);
            s.follow(ryuu.base, clock + 0.4F);
            float g = gatherAt < 0 ? 0 : now - gatherAt, since = now - barkAt, flash = since < 0 ? 0 : (float) Math.exp(-since * 0.5F), charge = gatherAt < 0 ? 0 : CoreCurve.smooth(g / 8F);
            ryuu.heat(0.90F + 0.16F * flash + 0.14F * charge);
            ryuu.skin.ramp(gatherAt >= 0 ? NODO : KAO);
            // 前脚は、近い目からは的をふさぐ（一人称と、背中越しの三人称）。寄るほど炎へほどいて消す
            float close = (float) net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(way[6]);
            ryuu.arm.erode(fp ? 0.999F : 0.999F * (1 - CoreCurve.smooth((close - 8F) / 1.2F)));
            ryuu.draw(d, now, gone);
            // 裂け目のふちで外へめくれる炎
            float open = CoreCurve.back(now / 5F);
            for (int i = 0; i < 11; i++) {
                float q = Mth.frac(i * 0.618F);
                d.at(hole).rotY(i * 32.7F + 6 * Mth.sin(now * 0.3F + i)).move(0, -0.1, 1.15F).petal(tongue.heat(1.15F), (1.5F + 1.7F * q + 0.25F * Mth.sin(now * 0.6F + i * 2)) * open, 0.75F, 64 - 14 * q, -66, 0.3F, 0.4F, gone);
            }
            Vec3 m = mouth();
            d.billboard(glare.alpha((0.35F + 0.5F * flash + 0.4F * charge) * (1 - gone)), m, 0.9F + 0.5F * flash + 0.5F * charge, 0);
            d.light(m, 9 + 5 * charge, 0xFF7028, (1.6F + 1.8F * flash + 1.8F * charge) * (1 - gone));
            d.light(hole.add(0, 1.2, 0), 10, 0xFF5A1C, 1.8F * open * (1 - gone));
            if (gatherAt >= 0) orbs(d, m.add(ryuu.body.heading().scale(0.55)), g);
            if (!fp) d.warpHeat(m.add(0, 0.6, 0), 2.2F, 0.30F);
        }

        /** 赤い火の玉が5つ渦を巻いて口へ吸われ、白い玉が育ち、撃つ直前に縮む */
        private void orbs(FxDraw d, Vec3 m, float g) {
            float grow = 0.12F + 0.62F * CoreCurve.smooth(g / 7F), size = g < 8 ? grow : Mth.lerp(CoreCurve.in((g - 8) / 3F), grow, 0.16F);
            for (int i = 0; i < 5; i++) {
                float k = CoreCurve.clamp((g - i * 0.6F) / 6.2F);
                if (k >= 1) continue;
                FxPath p = new FxPath();
                for (int j = 0; j <= 6; j++) p.add(orbit(m, i, Math.max(0, k - 0.045F * (6 - j))), 0.20F * j / 6F);
                d.ribbon(wisp, p);
                d.billboard(red, orbit(m, i, k), 0.34F * CoreCurve.back(g / 2F) * (1 - 0.35F * k), 0);
            }
            d.billboard(glare.alpha(0.8F), m, size * 3.0F, 0);
            d.at(m).rotY(g * 31).rotX(g * 17).sphere(orb, size);
        }

        private Vec3 orbit(Vec3 m, int i, float k) {
            float r = 3.1F * (1 - k * k), a = i * 1.257F + k * 5.2F;
            Vec3 h = ryuu.body.heading(), s = h.cross(UP).normalize(), u = s.cross(h);
            return m.add(s.scale(Mth.cos(a) * r)).add(u.scale(Mth.sin(a) * r)).add(h.scale(0.9 * (1 - k)));
        }
    }

    // ------------------------------------------------------------ 飛ぶ龍頭

    private static final class Head extends BodyFx<JutsuProjectile> {
        private final Dragon ryuu = new Dragon(5.4F, 0.50F, false);
        private final FxStyle halo = FxStyle.glow().ramp(MANE).heat(0.75F).glow(0.4F).bloom(0.4F).soft(0.5F);
        private Vec3 way;
        private int bitten = -1;

        Head(JutsuProjectile e) {
            super(e);
            way = c.dir;
            ryuu.body.swim(0.22F, 3.2F, 0.5F);
            ryuu.head.play("roar", 2.2F);
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), at = e.position();
            c.emit("fire_tongue").ramp(MANE).glow(0.2F).bloom(0.4F).at(at.subtract(way.scale(1.6))).sphere(0.45F).outward().speed(0.02F, 0.07F).inherit(v.scale(0.3)).lift(0.03F).drag(0.92F).life(8, 15).size(0.28F, 0.60F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.3F)).heat(Curve.of(0, 1.1F, 1, 0.45F)).erode(Curve.of(0, 0, 0.5F, 0, 1, 1)).rotation(-30, 30).burst(2);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(at).sphere(0.5F).dir(way.scale(-1).add(0, 0.3, 0), 60).speed(0.05F, 0.3F).inherit(v.scale(0.4)).gravity(0.012F).drag(0.95F).life(10, 22).size(0.02F, 0.05F).sizeCurve(Curve.SHRINK).streak(1).burst(3);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 h = e.heading(partial), at = e.at(partial);
            if (h.lengthSqr() > 0.5) way = way.lengthSqr() < 1e-4 ? h : way.lerp(h, 0.5).normalize();
            Vec3 base = at.subtract(way.scale(1.15));
            d.billboard(halo.alpha(0.55F), at, 1.5F, 0);
            ryuu.body.follow(base, d.time());
            ryuu.draw(d, d.time() + e.seed() % 50, 0);
            d.light(at, 7, 0xFF6A24, 1.8F);
        }
    }

    // ------------------------------------------------------------ 飛び込む大龍

    private static final class Taiga extends BodyFx<JutsuProjectile> {
        private Dragon ryuu;
        private Vec3 way, from;
        private float look;
        private int endAge = -1;
        private final FxStyle halo = FxStyle.glow().ramp(MANE).heat(0.7F).glow(0.35F).bloom(0.4F).soft(1);

        Taiga(JutsuProjectile e) {
            super(e);
            way = c.dir;
        }

        private void take() {
            ryuu = READY.remove(Math.round(e.fxParam()));
            Vec3 v = e.velocity().normalize();
            if (ryuu == null) {
                ryuu = new Dragon(LENGTH, GIRTH, true);
                ryuu.body.start(e.position().subtract(v.scale(2.4)), v);
            } else {
                from = ryuu.base;
            }
            ryuu.taken = true;
            ryuu.heat(1.0F);
            ryuu.head.play("roar", 1.4F);
            ryuu.claw.play("grab");
            ryuu.skin.ramp(KAO);
            ryuu.breath = 0;
            ryuu.arm.erode(0);
            ryuu.body.swim(0.55F, 8.5F, 0.42F);
            LivingEntity who = e.owner();
            Vec3 m = e.position();
            // 撃った瞬間: 影絵2こまと、口から前へ抜ける圧の輪
            if (c.mine()) Stage.kage(AKA, () -> m);
            Stage.bloom(c, () -> m, 40, 0xFFC070, 0.6F, 1, 3, 10);
            Stage.shine(e::position, 26, 0xFF8A38, 0.9F, 1, 14, 8).shade(0.05F);
            FxScreen.shake(0.7F, 12, m, 30);
            if (c.mine()) {
                FxScreen.radialBlur(0.45F, 9);
                FxScreen.chroma(0.4F, 7);
            }
            c.draw(9, (d, t, age) -> d.warpRing(m, 5.5F, t, 0.22F, 1.3F * (1 - t)));
            if (who != null) c.emit("smoke_poof").ramp(c.dustRamp(who.position())).matte().soft(0.5F).at(who.position().add(0, 0.2, 0)).ring(0.9F, 0.3F).outward().speed(0.16F, 0.32F).drag(0.87F).life(14, 26).size(0.5F, 1.1F).alpha(Curve.of(0, 0.55F, 1, 0.4F)).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).burst(7);
        }

        @Override
        protected void update() {
            if (ryuu == null) take();
            if (e.ending()) {
                if (endAge < 0) endAge = age;
                return;
            }
            Vec3 at = e.position(), v = e.velocity();
            for (int i = 0; i < 3; i++) c.emit("fire_tongue").ramp(MANE).glow(0.2F).bloom(0.4F).at(ryuu.body.at(c.rand(1, 9))).sphere(1.0F, 0.4F).outward().speed(0.03F, 0.10F).inherit(v.scale(0.2)).lift(0.04F).drag(0.92F).life(7, 13).size(0.30F, 0.75F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.3F)).heat(Curve.of(0, 1.1F, 1, 0.45F)).erode(Curve.of(0, 0, 0.5F, 0, 1, 1)).rotation(-30, 30).burst(1);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(at).sphere(1.2F).dir(way.scale(-1).add(0, 0.2, 0), 55).speed(0.1F, 0.5F).inherit(v.scale(0.4)).gravity(0.012F).drag(0.95F).life(12, 28).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.1F).burst(7);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (ryuu == null) return;
            float now = age - 1 + partial;
            Vec3 h = e.heading(partial);
            if (endAge < 0 && h.lengthSqr() > 0.5) way = way.lengthSqr() < 1e-4 ? h : way.lerp(h, 0.4).normalize();
            Vec3 at = e.at(partial), base = at.subtract(way.scale(2.5));
            // 立っていた所から滑らかに飛び出す
            if (from != null && now < 3) base = from.lerp(base, CoreCurve.smooth(now / 3F));
            // 着弾の後も、胴が最後まで爆心へなだれ込む
            float sink = endAge < 0 ? 0 : now - endAge + 1, gone = CoreCurve.clamp((sink - 5) / 12F);
            if (sink > 0) base = base.add(way.scale(sink * 0.9)).add(0, -sink * 0.55, 0);
            ryuu.base = base;
            // カメラの目は龍を追い、着弾のあとは昇り龍を見上げる
            Vec3 eyes = sink <= 0 ? base : at.add(0, Math.min(9, sink * 0.9), 0);
            ryuu.seen = ryuu.seen == null ? base : ryuu.seen.lerp(eyes, 1 - Math.pow(0.72, Math.max(0, now - look)));
            look = now;
            ryuu.body.follow(base, d.time());
            ryuu.draw(d, d.time(), gone);
            if (sink <= 0) {
                d.billboard(halo.alpha(0.6F), at, 3.6F, 0);
                d.light(at, 16, 0xFF6A24, 3.0F);
                d.warpHeat(at.subtract(way.scale(4)), 3.0F, 0.35F);
            }
        }
    }

    // ------------------------------------------------------------ 牙

    /** 炎でできた牙の列。at を口の中心に、axis の側から閉じる。shut=0 開いている … 1 噛み合った */
    private static void fangs(FxDraw d, FxStyle s, Vec3 at, Vec3 axis, int n, float r, float len, float shut, float spin, float gone, float hot) {
        for (int i = 0; i < n; i++) {
            int no = i;
            float q = Mth.frac(i * 0.618F + spin), l = len * (0.72F + 0.42F * q), away = r * (1.05F - 0.20F * shut), far = len * (1.55F - 1.0F * shut);
            d.at(at).standOn(axis).rotY(spin * 57 + i * 360F / n).move(0, far, away).rotX(180 + 26 - 40 * (1 - shut)).lathe(s.heat(hot), 7, 6, (u, v, o) -> {
                float w = l * 0.17F * (float) Math.pow(1 - v, 0.72) * (1 + 0.10F * Mth.sin(u * Mth.TWO_PI * 2 + no));
                o.set(w, l * v, 1, 0.72F + 0.62F * v);
                o.dz = l * 0.24F * v * v;
                o.erode = Mth.clamp(gone * 1.25F + 0.55F * gone * (1 - v), 0, 1);
            });
        }
    }

    // ------------------------------------------------------------ 噛みつき

    private static void bite(FxContext c) {
        Vec3 f = c.dir.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0) : c.dir.normalize(), at = c.pos;
        FxModel head = new FxModel("jutsu/enryuu").play("bite", 3.0F);
        FxStyle skin = Dragon.burn(head.skin(KAO)), tooth = Homura.fire(MANE, 2, 0.6F, 0.05F).calm(0.7F).glow(0.25F).bloom(0.5F), tongue = Homura.fire(MANE, 1.2F, 0.5F, 0.06F).calm(0.6F).edge(0.05F, 0), star = FxStyle.flare().ramp(Homura.SPARKS).heat(1).bloom(0.9F).soft(0);
        Vec3 side = Math.abs(f.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), up = side.cross(f).normalize();
        if (up.y < 0) up = up.scale(-1);
        Vec3 top = up;
        float z = c.rand(0, 360), sp = c.rand(0, 1);
        c.draw(16, (d, t, age) -> {
            float shut = CoreCurve.in(age / 2F), gone = CoreCurve.smooth((age - 4) / 8F), pop = CoreCurve.out((age - 1.5F) / 6F);
            if (gone < 0.98F) {
                float s = 1.35F * (1 + 0.15F * pop);
                head.draw(d.at(at.subtract(f.scale(1.15 - 0.55 * CoreCurve.out(age / 2F)))).face(f), s, skin.heat(0.95F + 0.8F * CoreCurve.smooth(age / 6F)).erode(gone));
                fangs(d, tooth, at, top, 5, 0.95F, 1.15F, shut, sp, gone, 1.05F);
                fangs(d, tooth, at, top.scale(-1), 5, 0.95F, 1.15F, shut, sp + 0.4F, gone, 1.05F);
            }
            // 噛み合った隙間から、鬣の形の炎が後ろへ吹き抜ける
            float burn = CoreCurve.smooth((t - 0.40F) / 0.60F);
            if (age > 1.5F) for (int i = 0; i < 11; i++) {
                float q = Mth.frac(i * 0.618F), l = (1.2F + 1.5F * q) * pop;
                d.at(at).standOn(f).rotY(z + i * 32.7F).move(0, 0, 0.35F).petal(tongue.heat(1.25F - 0.6F * t), l, l * 0.30F, 12 + 46 * q, -52 - 40 * t, 0.3F, 0.4F, burn);
            }
            if (age > 1.5F && age < 4) d.billboard(star.alpha(1 - (age - 1.5F) / 2.5F), at, 1.5F, z);
            d.light(at, 9, 0xFF7830, 2.8F * (1 - t));
        });
        c.emit("blast_round").ramp(BLAST).glow(0.15F).bloom(0.35F).lit(0.35F).soft(0.6F).at(at).sphere(0.5F).outward().speed(0.10F, 0.24F).drag(0.84F).gravity(-0.004F).life(14, 24).size(0.5F, 1.25F).sizeCurve(Curve.of(0, 0.45F, 0.25F, 1, 1, 1.25F)).rotation(-70, 70).after(1).burst(5);
        c.emit("smoke_billow").ramp(SMOKE).glow(0.04F).lit(0.8F).soft(0.6F).at(at.add(0, 0.4, 0)).sphere(0.6F).upward(40).speed(0.05F, 0.12F).drag(0.93F).gravity(-0.003F).life(26, 44).size(0.5F, 1.1F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.4F)).heat(Curve.of(0, 1.2F, 0.3F, 0.75F, 1, 0.5F)).alpha(0.8F, Curve.HOLD_FADE).erode(Curve.of(0, 0.12F, 0.45F, 0.3F, 1, 1)).rotation(-50, 50).after(5).burst(3);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(at).sphere(0.3F).upward(85).speed(0.25F, 0.75F).drag(0.92F).gravity(0.022F).life(10, 24).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.2F).after(1).burst(18);
        double gy = dev.kiso.ninkai.combat.Targets.groundY(c.level, at.x, at.y, at.z, 1, 3);
        if (!Double.isNaN(gy)) {
            Vec3 g = new Vec3(at.x, gy, at.z);
            c.decal(CHAR, g, 1.7F, z, 260);
            c.decal(FxStyle.tile("crack", "noise").uvA(1, 1).ramp(MANE).heat(0.9F).glow(0.8F).bloom(0.6F).erode(0.2F), g, 1.6F, z, 45);
            c.debris(g.add(0, 0.1, 0), UP, 60, 0.32F, 7, 0.16F);
        }
        FxScreen.shake(0.20F, 5, at, 12);
    }

    // ------------------------------------------------------------ 大龍の着弾: 天と地から牙が閉じ、二匹の昇り龍になって爆ぜる

    /** 昇り龍の通り道。渦を巻いて昇りながら広がる */
    private static Vec3 climb(Vec3 o, float z, int k, float w) {
        double a = Math.toRadians(z) + k * Math.PI + w * 0.30, r = 1.4 + 3.6 * Math.sin(Math.min(1, w / 16) * Math.PI * 0.72), y = -2.5 + 21 * (1 - Math.pow(1 - Math.min(1, w / 30), 1.7));
        return o.add(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    private static void fall(FxContext c) {
        boolean grounded = c.param(0, 1) > 0.5F;
        Vec3 o = c.pos, mid = o.add(0, 2.2, 0);
        float z = c.rand(0, 360), sp = c.rand(0, 1);
        FxGround g = c.ground(16);
        FxStyle tooth = Homura.fire(MANE, 2, 0.8F, 0.05F).calm(0.72F).glow(0.2F).bloom(0.5F), flash = FxStyle.sprite("blast_flash").ramp(Homura.SPARKS).glow(0.9F).bloom(1.1F).soft(0).bias(0.8F), glare = FxStyle.glow().ramp(Homura.SPARKS).heat(1.0F).bloom(0.6F).soft(0);
        c.draw(20, (d, t, age) -> {
            float shut = CoreCurve.in(age / 2.2F), blow = CoreCurve.out((age - 3) / 7F), gone = CoreCurve.smooth((age - 5) / 11F);
            // 噛み合ったあと、内側の爆発に押し開かれて砕ける
            float k = shut * (1 - 0.75F * blow);
            fangs(d, tooth, o.add(0, 1.4, 0), UP.scale(-1), 9, 3.3F + 2.2F * blow, 4.4F, k, sp, gone, 1.0F);
            fangs(d, tooth, o.add(0, 2.4, 0), UP, 8, 3.1F + 2.4F * blow, 5.0F, k, sp + 0.33F, gone, 1.0F);
            if (age > 1.5F && age < 6) {
                float q = (age - 1.5F) / 4.5F;
                d.billboard(glare.alpha((1 - q) * 0.7F), mid, 5F + 2.5F * q, 0);
                d.billboard(flash.frameAt(q), mid, 7.5F + 3F * CoreCurve.out(q), 14);
            }
        });
        // 二匹の昇り龍: 爆心から絡み合って天へ昇り、尾から欠ける
        Dragon[] pair = {new Dragon(17F, 1.05F, false), new Dragon(12.5F, 0.74F, false)};
        for (Dragon r : pair) {
            r.head.play("roar", 1.3F);
            r.body.swim(0.16F, 4.2F, 0.4F);
        }
        c.draw(2, 38, (d, t, age) -> {
            for (int k = 0; k < 2; k++) {
                Dragon r = pair[k];
                float w = Math.max(0, age - k * 2.5F), gone = CoreCurve.smooth((w - 17) / 14F);
                if (w <= 0.2F || gone >= 0.99F) continue;
                r.body.start(climb(o, z, k, 0), UP);
                float clock = 0, step = Math.max(0.25F, w / 34F);
                for (float q = step; q < w; q += step) r.body.follow(climb(o, z, k, q), clock += 0.5F);
                r.body.follow(climb(o, z, k, w), clock + 0.5F);
                r.heat(1.30F - 0.36F * CoreCurve.smooth(w / 10F));
                r.draw(d, age + k * 7, gone);
            }
        });
        // 龍を押し上げる火柱。細く、龍より先に千切れる
        FxStyle column = Homura.fire(MANE, 4, 2.2F, -0.08F).calm(0.45F).glow(0.2F), sheath = Homura.fire(MANE, 1.2F, 0.6F, 0.08F).calm(0.6F).glow(0.1F).edge(0.05F, 0);
        c.draw(3, 19, (d, t, age) -> {
            float rise = CoreCurve.out(age / 6F), gone = CoreCurve.smooth((t - 0.30F) / 0.70F);
            Homura.body(d.at(o), column.heat(1.25F - 0.55F * t).erode(0.10F + 0.9F * gone), 18, 14, 1.7F * (1 + 0.5F * t), 9F * rise, age, z, 1.2F, 1.35F, 0.45F, 0.6F);
            Homura.curls(d.at(o).rotY(-age * 9), sheath.heat(1.15F - 0.45F * t), 12, 2.0F, 9F * rise, age, 0.035F, 2.8F, gone);
        });
        // 白 → 金 → 橙 → 赤 → 黒煙
        c.emit("blast_round").ramp(BLAST).glow(0.15F).bloom(0.35F).lit(0.35F).soft(1F).at(o.add(0, 1.0, 0)).ring(2.0F, 0.6F).outward().speed(0.28F, 0.60F).lift(0.08F).drag(0.84F).gravity(-0.004F).life(12, 20).size(2.2F, 4.2F).sizeCurve(Curve.of(0, 0.4F, 0.22F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 0.75F, 1, 1, 1)).rotation(-70, 70).after(2).burst(5);
        c.emit("blast_round").ramp(BLAST).glow(0.15F).bloom(0.35F).lit(0.35F).soft(1F).at(o.add(0, 0.6, 0)).ring(3.2F, 0.5F).outward().speed(0.30F, 0.7F).drag(0.84F).life(9, 16).size(0.8F, 1.7F).sizeCurve(Curve.of(0, 0.4F, 0.22F, 1, 1, 1.2F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 0.75F, 1, 1, 1)).rotation(-70, 70).after(3).burst(6);
        Homura.pall(c, o, 13F, 3.0F, 12, 74, z);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(18, 1).uvB(13, 1).scrollA(0, -0.02F).ramp(c.dustRamp(o)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F), ring = Homura.fire(MANE, 22, 0.8F, 0.05F).edge(0, 0.45F).glow(0.25F).bloom(0.5F);
        if (grounded) {
            // 二重の衝撃波
            for (int k = 0; k < 2; k++) {
                float big = k == 0 ? 13F : 9F;
                c.draw(2 + k * 5, 18, (d, t, age) -> {
                    float r = 2 + big * CoreCurve.out(t);
                    d.groundRing(dust.heat(0.62F).erode(0.26F + 0.74F * t).alpha(0.65F), o, r * 0.72F, r * 1.05F, 1.5F * (1 - t) + 0.15F, g);
                    if (t < 0.85F) d.groundRing(ring.heat(1.2F - 0.4F * t).erode(0.10F + 1.05F * t), o, r * 0.86F, r, 1.7F * (1 - t), g);
                });
            }
            c.decal(CHAR, o, 7.5F, 0, 460);
            c.decal(FxStyle.sprite("rock_crack_1").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.95F).frame(11.9F), o, 6.6F, z, 460);
            c.decal(FxStyle.tile("crack", "noise").uvA(2.2F, 2.2F).ramp(MANE).heat(0.95F).glow(0.9F).bloom(0.8F).erode(0.08F), o, 6.8F, z, 150);
            // 牙の跡
            for (int i = 0; i < 9; i++) {
                float a = i * 0.698F + sp;
                Vec3 p = o.add(Mth.cos(a) * 5.0, 0, Mth.sin(a) * 5.0);
                c.decal(FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).alpha(1), new Vec3(p.x, g.height(p.x, p.z) + 0.05, p.z), 0.75F, 0, 460);
                c.decal(FxStyle.glow().ramp(MANE).heat(0.9F).glow(0.5F).bloom(0.5F), new Vec3(p.x, g.height(p.x, p.z) + 0.05, p.z), 0.6F, 0, 110);
            }
            c.debris(o.add(0, 0.4, 0), UP, 60, 0.85F, 46, 0.42F);
        }
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1.0F).at(mid).sphere(1.6F).upward(80).speed(0.5F, 1.5F).gravity(0.030F).drag(0.965F).bounce(0.35F).life(24, 60).size(0.04F, 0.11F).sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0)).streak(1.1F).core().after(2).burst(60);
        c.emit("fire_ember").ramp(MANE).glow(0.8F).bloom(0.8F).at(mid).sphere(1.2F).upward(60).speed(0.6F, 1.2F).gravity(0.036F).drag(0.98F).bounce(0.3F).life(30, 56).size(0.10F, 0.22F).playSpeed().trail(FxStyle.strip().ramp(MANE).heat(1.1F).bloom(0.5F).soft(0), 0.09F, 7).after(2).burst(12);
        c.emit(FxStyle.glow()).ramp(Homura.SPARKS).glow(1).bloom(0.7F).at(mid).sphere(7F).upward(30).speed(0.02F, 0.08F).gravity(-0.002F).turbulence(0.008F, 0.5F).drag(0.98F).life(60, 130).size(0.02F, 0.05F).alpha(Curve.BELL).after(12).burst(40);
        c.draw(2, 11, (d, t, age) -> d.warpRing(mid, 17, t, 0.2F, 1.6F * (1 - t)));
        c.draw(60, (d, t, age) -> d.light(mid.add(0, 2, 0), 30, 0xFF6A28, (age < 5 ? 4F : 3.2F * (1 - t) * (1 - t)) * (0.9F + 0.1F * Mth.sin(age * 2.3F))));
        float near = FxScreen.near(o, 46);
        c.after(2, () -> {
            FxScreen.flash(0xFFB070, 0.35F * near, 6);
            FxScreen.shake(1.0F, 24, o, 60);
            if (near > 0.35F) FxScreen.chroma(0.6F * near, 10);
        });
        Stage.sky(o, 120, SUSU, 2, 24, 60).glowAt(mid);
        Stage.shine(() -> mid, 44, 0xFF9A48, 0.75F, 1, 5, 24).shade(0); // 沈めると、龍に重なった火球が灰色になる
        Stage.bloom(c, () -> mid, 60, 0xFFC890, 0.7F, 1, 4, 14);
    }
}
