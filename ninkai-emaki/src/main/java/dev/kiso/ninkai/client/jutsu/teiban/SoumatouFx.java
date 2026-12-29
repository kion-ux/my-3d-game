package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.Soumatou;
import dev.kiso.ninkai.ninja.MoveState;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;

import static dev.kiso.ninkai.jutsu.pack.teiban.Soumatou.*;

/**
 * 瞳術・走馬灯「時戻し」の見た目。
 * 題: 大きな走馬灯の中を、いましがたの自分が逆さに駆けていく。
 * 流れ: 空から灯籠が下りて術者を呑み、六枚の戸が順に閉じる(〜13) → 灯がともり、紙に影絵が浮く(14)
 *   → 世界の色が抜け、灯籠だけが来た道を帰る。道に残った自分の面影を、行き着くたびに吸って影絵に変える(18〜44)
 *   → 四秒前に着き、紙が内から破れて、影の人たちが外へ下り、一人ずつ手を振って消える(48〜84)。
 * 見せ場: 灰色の世界を走る、一つきりの灯。地面いっぱいに伸びて回る影。
 */
public final class SoumatouFx {
    /** 紙と灯。消えた紙は冷たい枯れ色、ともれば橙から白 */
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x15100F, 0.22F, 0x4A3A2E, 0.40F, 0x8E7354, 0.55F, 0xD8923C, 0.72F, 0xFFC464, 0.88F, 0xFFE8A8, 1F, 0xFFFBEA);
    private static final FxRamp KAGE = FxRamp.stops(0F, 0x120706, 0.6F, 0x1C0C09, 1F, 0x36190F);
    /** 道に残る面影: 墨の体に、灯の色の縁 */
    private static final FxRamp OMOKAGE = FxRamp.stops(0F, 0x2A1A14, 0.35F, 0x6E4420, 0.62F, 0xD08A3C, 0.85F, 0xFFD88C, 1F, 0xFFF8DE);
    private static final FxRamp KIRI = FxRamp.stops(0F, 0x7A3A18, 0.34F, 0xD89A54, 0.62F, 0xFFE0A0, 0.8F, 0xFFF6D8, 1F, 0xFFFFFF);
    private static final FxRamp HAI = FxRamp.stops(0F, 0x4A4A50, 0.5F, 0x9C9A98, 1F, 0xE4E0D8);
    private static final SkyTone IRONUKE = SkyTone.of(0x34363E, 0x74767C, 0xB4B2AC).cloud(0.55F, 0x44464E, 0xD2CEC4).glow(0xFFE2B0, 0.12F).land(0xBEBCB6, 0.94F, 0.16F).dim(0.30F).haze(0.22F);
    /** 模型は 8px で1ブロック。辺までの半径と、紙の半幅・下・上 */
    private static final float OO = 2, HEN = 17 / 8F, HABA = 1.05F, SITA = 0.62F, UE = 2.80F;
    /** 影絵どうしの角度と、一度に回る数 */
    private static final int KAKU = 45, HITO = 8;
    /** 影の人が下り立つ所と、一人ずつ消えはじめる時 */
    private static final float WA = 4.1F;
    private static final int WAKARE = 58;

    private SoumatouFx() {}

    public static void register() {
        FxRegistry.register("doujutsu/soumatou/mawaru", c -> {
            if (c.entity() instanceof LivingEntity e) FxEngine.add(new Tou(c, e));
        });
        FxRegistry.register("doujutsu/soumatou/kiwa", SoumatouFx::kiwa);
        FxRegistry.register("doujutsu/soumatou/kaeru", SoumatouFx::kaeru);
    }

    private static float ease(float t, float a, float b) {
        return CoreCurve.smooth((t - a) / (b - a));
    }

    /** 影絵の肌 */
    private static FxStyle kage(FxCapture p) {
        return FxStyle.ghost(p.texture).ramp(KAGE).glow(0).bloom(0).lit(0).soft(0).solid(true);
    }

    // ------------------------------------------------------------ 灯籠

    private static final class Tou extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final Vec3[] michi = new Vec3[KAZU + 1];
        final float[] muki = new float[KAZU + 1];
        final int[] nani = new int[KAZU + 1];
        final FxModel waku = new FxModel("jutsu/soumatou").play("soumatou/tojiru"), kami = new FxModel("jutsu/soumatou_kami").play("soumatou_kami/tojiru");
        final FxStyle ki = waku.plain().lit(0.94F).soft(0), washi = kami.skin(KAMI).soft(0);
        final FxStyle akari = FxStyle.tile("noise", "smoke").uvA(1, 1).uvB(0.8F, 1.2F).scrollB(0, -0.01F).calm(0.45F).ramp(KAMI).glow(0.35F).bloom(0.3F).lit(0).soft(0).edge(0.16F, 0.30F).edgeSoft(0.35F).bias(0.2F);
        final FxStyle halo = FxStyle.glow().ramp(KIRI).glow(0.8F).bloom(0.6F).soft(0), honoo = FxStyle.sprite("rousoku_hi").ramp(KIRI).glow(0.9F).bloom(0.9F).lit(0).soft(0);
        final FxStyle tuki = FxStyle.disc().ramp(KIRI).heat(0.92F).glow(0.35F).bloom(0.3F).lit(0).soft(0), susuki = FxStyle.sprite("susuki_kage").ramp(KAGE).glow(0).bloom(0).lit(0).soft(0), kari = FxStyle.tile("noise").calm(1).ramp(KAGE).glow(0).bloom(0).lit(0).soft(0);
        final Hitokage[] hito = new Hitokage[HITO + 1];
        final FxCapture[] omokage = new FxCapture[KAZU + 1];
        final float yaw, oo;
        final Vec3 mae;
        /** 帰る向き。動いていなければ、術者の前 */
        final Vec3 michiMuki;
        /** 窓の光が落ちる地面までの深さ */
        float fukasa, fukasaO;
        float hane, haneO;
        int t;

        /** 影絵の一人。毎 tick、時をさかのぼる形に固めて写す */
        private final class Hitokage {
            final Utsushi u;
            @Nullable FxCapture p;
            int n = -1;

            Hitokage(Utsushi u) {
                this.u = u;
            }

            void utusu(String clip, float time) {
                u.katameru(clip, time);
                u.ugoku(michi[0], 0, 0, true, MoveState.NONE);
                p = FxCapture.entity(u.e, 1);
            }
        }

        Tou(FxContext c, LivingEntity me) {
            super(OWARI + 4);
            this.c = c;
            this.me = me;
            michi[0] = c.pos;
            Vec3 d = me.getLookAngle().multiply(1, 0, 1);
            mae = d.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : d.normalize();
            yaw = (float) Math.toDegrees(Math.atan2(mae.x, mae.z));
            muki[0] = me.getYRot();
            for (int i = 1; i <= KAZU; i++) {
                int k = i * 4 - 4;
                michi[i] = c.pos.add(c.param(k, 0), c.param(k + 1, 0), c.param(k + 2, 0));
                float q = c.param(k + 3, 0);
                nani[i] = Math.round((q - 180) / 1000F + 0.18F);
                muki[i] = q - 1000 * nani[i];
            }
            nani[0] = nani[1];
            Vec3 g = michi[KAZU].subtract(michi[0]).multiply(1, 0, 1);
            michiMuki = g.length() < 2 ? mae.scale(-1) : g.normalize();
            oo = Math.max(1, me.getBbHeight() / 2.3F);
            for (int i = 0; i < hito.length; i++) {
                Utsushi u = Utsushi.of(me);
                if (u == null) break;
                u.oku(c.pos, 0);
                hito[i] = new Hitokage(u);
            }
            waku.body.animator.add((m, motion, time, dt) -> m.rotate(m.bone("hane"), 0, Mth.lerp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), haneO, hane), 0));
            if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(c.pos) < 90) Stage.sky(michi[0].lerp(michi[KAZU], 0.5), 44 + (float) michi[0].distanceTo(michi[KAZU]) * 0.5F, IRONUKE, 6, YABURU - 3, 16);
            cuts();
        }

        private void cuts() {
            CutList l = CutList.of(me, JutsuRank.A);
            Vec3 a = michi[0], z = michi[KAZU], w = new Vec3(mae.z, 0, -mae.x), q = michiMuki, r = new Vec3(q.z, 0, -q.x);
            double g = l.side(a, 5, 1, 8);
            // 一: 地べたから。下りてきた灯籠が人を呑み、戸が順に閉じて、灯がともる
            l.cut(17).from(CutList.at(a.add(mae.scale(-8.8)).add(w.scale(5.4 * g)).add(0, 0.7, 0))).to(CutList.at(a.add(mae.scale(-7.6)).add(w.scale(3.2 * g)).add(0, 1.2, 0))).look(CutList.at(a.add(0, 3.2, 0))).lookTo(CutList.at(a.add(0, 2.7, 0))).fov(0.02F, -0.06F).roll(-3, 1).free();
            // 二: 灯籠の中。紙の向こうを、さっきの自分が逆さに駆けていく
            l.cut(11).from(() -> ima(1).add(mae.scale(-1.35)).add(w.scale(0.95 * g)).add(0, 1.75, 0)).to(() -> ima(1).add(mae.scale(-1.05)).add(w.scale(1.20 * g)).add(0, 1.85, 0)).look(() -> ima(1).add(mae.scale(2.1)).add(w.scale(-0.35 * g)).add(0, 1.65, 0)).lookTo(() -> ima(1).add(mae.scale(2.1)).add(w.scale(-0.15 * g)).add(0, 1.70, 0)).fov(0.10F, 0.04F).roll(2, -2).wipe(Sakuga.Wipe.YABURE, 4, 0x2A1408).free();
            // 三: 帰り着く先で待つ。色の抜けた道を、灯だけがこちらへ走ってくる
            l.cut(19).from(() -> z.lerp(ima(1), 0.45).add(q.scale(9.6)).add(r.scale(5.2)).add(0, 1.0, 0)).to(CutList.at(z.add(q.scale(9.2)).add(r.scale(3.6)).add(0, 1.3, 0))).look(() -> ima(1).add(0, 2.4, 0)).lookTo(CutList.at(z.add(0, 2.6, 0))).fov(-0.10F, 0.02F).roll(4, 0).free();
            // 四: 紙が破れ、影の人が下りてきて手を振る
            l.cut(29).from(CutList.at(z.add(q.scale(7.6)).add(r.scale(-2.6)).add(0, 0.8, 0))).to(CutList.at(z.add(q.scale(8.8)).add(r.scale(-4.8)).add(0, 1.9, 0))).look(CutList.at(z.add(0, 2.3, 0))).lookTo(CutList.at(z.add(0, 1.9, 0))).fov(-0.04F, 0.04F).roll(-2, 0).free();
            l.out(8);
            l.gaze(1, 5, () -> a.add(mae.scale(3)).add(0, 3.4, 0), 0.6F).gaze(TOMOSU, 5, () -> ima(1).add(mae.scale(3)).add(0, 1.7, 0), 0.6F).gaze(YABURU + 14, 10, null, 0);
            l.play();
        }

        /** 灯籠の今の足もと。身と同じ道を、同じ速さで帰る */
        Vec3 ima(float p) {
            float a = t + p - 1;
            float u = susumi(a) * KAZU;
            int i = Math.min(KAZU - 1, (int) u);
            float k = u - i;
            Vec3 v = michi[i].distanceToSqr(michi[i + 1]) > 36 ? k < 0.5F ? michi[i] : michi[i + 1] : michi[i].lerp(michi[i + 1], k);
            float up = a < 7 ? 8.5F * (1 - CoreCurve.out(a / 6.5F)) : 0, uku = a < MODORU - 1 ? 0 : 0.34F * ease(a, MODORU - 2, MODORU + 4) * (1 - CoreCurve.in(CoreCurve.clamp((a - MODOTTA + 4) / 4F)));
            return v.add(0, up + uku + noboru(a), 0);
        }

        /** 役目を終えた枠は、ふわりと昇る */
        private float noboru(float a) {
            return 2.6F * CoreCurve.in(CoreCurve.clamp((a - 62) / 22F));
        }

        /** 影絵の n 番目は、いつ・どんな形か */
        private void katati(Hitokage h, int n, float u) {
            float d = n - u;
            Vec3 v = michi[n].subtract(michi[Math.max(0, n - 1)]);
            if (nani[n] == UTU) h.utusu("combo_1", Mth.clamp(8 + d * 9, 0, 19));
            else if (nani[n] == ITAMI) h.utusu("hajikare_tsuyoi", Mth.clamp(9 + d * 12, 0, 26));
            else if (Math.abs(v.y) > 0.5) h.utusu(v.y < 0 ? "leap" : "fall", v.y < 0 ? Mth.clamp(9 + d * 9, 0, 18) : Mth.positiveModulo(d * 5, 20));
            else if (v.horizontalDistance() > 0.3) h.utusu("ninja_run", Mth.positiveModulo(d * 6.5F + n * 2, 10));
            else h.utusu("idle_ninja", 12 * n);
        }

        @Override
        protected void tick() {
            t++;
            float u = susumi(t) * KAZU, haya = (susumi(t) - susumi(t - 1)) * KAZU;
            haneO = hane;
            hane -= t < TOMOSU ? 1.2F : t < MODOTTA ? 5 + haya * 30 : 6 * (float) Math.exp(-(t - MODOTTA) * 0.08F);
            Vec3 o = ima(1), s = o.add(0, 1.8, 0);
            fukasaO = fukasa;
            HitResult h = c.level.clip(new ClipContext(o.add(0, 1.2, 0), o.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
            fukasa = h.getType() == HitResult.Type.MISS ? 9 : (float) (o.y - h.getLocation().y);
            if (t == 1) fukasaO = fukasa;
            if (t >= TOZIRU && t < YABURU + 2) for (int k = 0; k <= HITO; k++) {
                int n = Mth.ceil(u - 4.2F) + k;
                Hitokage w = hito[k];
                if (w == null) break;
                w.n = n;
                if (n < 0 || n > KAZU) w.p = null;
                else katati(w, n, u);
            }
            if (t == 7) {
                FxScreen.shake(0.45F, 8, o, 30);
                c.emit("smoke_poof_small").ramp(c.dustRamp(o)).matte().soft(0.5F).at(o.add(0, 0.2, 0)).ring(2.6F * oo, 0.4F).outward().speed(0.10F, 0.26F).drag(0.86F).life(14, 26).size(0.4F, 0.8F).erode(Curve.of(0, 0.1F, 1, 1)).burst(20);
            }
            if (t == TOMOSU) tomosu(o);
            if (t == MODORU && c.mine()) {
                FxScreen.radialBlur(0.35F, 8);
                FxScreen.chroma(0.4F, 8);
            }
            if (t >= MODORU - 2 && t < MODOTTA) gyaku(o, s);
            if (t == MODOTTA) {
                FxScreen.shake(0.55F, 10, o, 34);
                c.emit("smoke_poof_small").ramp(c.dustRamp(o)).matte().soft(0.5F).at(o.add(0, 0.15, 0)).ring(2.5F * oo, 0.4F).outward().speed(0.14F, 0.34F).drag(0.86F).life(14, 28).size(0.4F, 0.9F).erode(Curve.of(0, 0.1F, 1, 1)).burst(24);
            }
            if (t == YABURU - 2) {
                waku.play("soumatou/hiraku");
                kami.play("soumatou_kami/hiraku");
            }
            if (t == YABURU) yabureru(o);
            if (t > YABURU + 1) wakare(o);
            if (t > 64 && t < OWARI - 2 && t % 2 == 0) c.emit("light_sparkle").ramp(KIRI).glow(0.6F).bloom(0.6F).at(o.add(0, 2.6, 0)).sphere(2.0F).upward(30).speed(0.01F, 0.05F).drag(0.95F).life(14, 26).size(0.05F, 0.12F).burst(3);
        }

        /** 灯がともる: 四秒の面影が、来た道に立つ */
        private void tomosu(Vec3 o) {
            Stage.shine(() -> ima(1).add(0, 1.8, 0), 20, 0xFFB45A, 0.55F, 3, YABURU - TOMOSU, 20);
            if (hito[0] == null) return;
            Vec3 last = o;
            for (int n = 1; n <= KAZU; n++) {
                if (michi[n].distanceTo(last) < 1.9 || michi[n].distanceTo(o) < 3) continue;
                last = michi[n];
                katati(hito[0], n, n);
                omokage[n] = hito[0].p;
            }
        }

        /** 塵も葉も、落ちた所から舞い上がって灯へ吸われる */
        private void gyaku(Vec3 o, Vec3 s) {
            c.emit("leaf_" + (1 + t % 4)).ramp(HAI).matte().at(o.add(0, 0.4, 0)).ring(6.5F, 2.5F).inward().speed(0.16F, 0.30F).lift(0.02F).turbulence(0.03F, 0.6F).attract(() -> ima(1).add(0, 1.6, 0), 0.05F, 2.3F).life(14, 24).size(0.12F, 0.24F).playSpeed().randomStart().rotation(0, 360).spin(-14, 14).burst(3);
            c.emit("light_sparkle").ramp(KIRI).glow(0.6F).bloom(0.7F).at(s).sphere(5.5F, 0.4F).inward().speed(0.20F, 0.42F).attract(() -> ima(1).add(0, 1.6, 0), 0.06F, 2.0F).life(9, 16).size(0.05F, 0.13F).streak(1.4F).burst(4);
            if (t % 3 == 0) c.emit("dust_kick").ramp(HAI).matte().soft(0.4F).at(o.add(0, -fukasa + 0.1, 0)).ring(3.6F, 0.8F).inward().speed(0.08F, 0.16F).drag(0.95F).life(8, 14).size(0.35F, 0.6F).sizeCurve(Curve.of(0, 1.3F, 1, 0.3F)).alpha(0.6F, Curve.BELL).burst(4);
        }

        private void yabureru(Vec3 o) {
            FxScreen.shake(0.40F, 9, o, 32);
            if (c.mine()) FxScreen.flash(0xFFE8B8, 0.35F, 5);
            for (int i = 0; i < 6; i++) {
                Vec3 n = way(60 * i), p = o.add(n.scale(HEN * oo)).add(0, 1.8 * oo, 0);
                c.emit("item_scrap").ramp(KIRI).glow(0.16F).bloom(0.25F).lit(0.45F).soft(0).at(p).sphere(0.9F).dir(n.add(0, 0.35, 0), 34).speed(0.16F, 0.42F).drag(0.90F).gravity(0.012F).turbulence(0.02F, 0.5F).life(26, 52).size(0.10F, 0.26F).playSpeed().randomStart().rotation(0, 360).spin(-9, 9).burst(15);
                c.emit("fire_ember").ramp(KIRI).glow(0.8F).bloom(0.9F).at(p).sphere(0.8F).dir(n.add(0, 0.5, 0), 30).speed(0.12F, 0.34F).drag(0.93F).lift(0.004F).life(16, 32).size(0.04F, 0.09F).burst(6);
            }
        }

        /** 影の人が下り立って手を振る。消える時は墨の煙 */
        private void wakare(Vec3 o) {
            for (int k = 0; k < HITO; k++) {
                Hitokage w = hito[k];
                if (w == null) return;
                float kie = kie(k, t);
                if (kie >= 1) w.p = null;
                else w.utusu("jutsu_soumatou_wakare", Mth.clamp(t - YABURU - 2 - k * 0.8F, 0, 40));
                if (t == Mth.floor(WAKARE + k * 2.6F) + 2) c.emit("shadow_wisp").ramp(KAGE).glow(0).bloom(0).lit(0).soft(0.2F).at(tatu(k).add(0, 1.0, 0)).box(0.35F, 0.9F, 0.35F).upward(20).speed(0.02F, 0.07F).drag(0.95F).life(12, 22).size(0.16F, 0.34F).erode(Curve.of(0, 0.1F, 1, 1)).burst(7);
            }
        }

        private float kie(int k, float a) {
            return CoreCurve.clamp((a - WAKARE - k * 2.6F) / 7F);
        }

        private Vec3 way(float deg) {
            float a = (yaw + deg) * Mth.DEG_TO_RAD;
            return new Vec3(Mth.sin(a), 0, Mth.cos(a));
        }

        private Vec3 tatu(int k) {
            return michi[KAZU].add(way(KAKU * k + 22.5F).scale(WA * oo));
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p;
            if (t < 1 || a > OWARI) return;
            Vec3 o = ima(1 + p - 0), v = ima(1 + p + 0.6F).subtract(ima(p + 0.4F));
            float tomo = a < TOMOSU ? 0 : a < YABURU ? 0.86F + 0.14F * CoreCurve.back((a - TOMOSU) / 5F) + 0.05F * Mth.sin(a * 1.9F) * Mth.sin(a * 0.73F) + 0.5F * (float) Math.exp(-(a - TOMOSU) * 0.6F) : 1 - ease(a, YABURU, YABURU + 16);
            float yabu = CoreCurve.clamp((a - YABURU) / 8F), saru = ease(a, 64, OWARI - 2);
            omokage(d, a);
            // 走る向きへ前のめり、止まれば揺り返す
            Vec3 ax = new Vec3(v.z, 0, -v.x);
            float lean = (float) Math.min(13, v.horizontalDistance() * 15), yure = a > MODOTTA && a < YABURU + 10 ? -7 * (float) Math.exp(-(a - MODOTTA) * 0.22F) * Mth.sin((a - MODOTTA) * 0.9F) : 0;
            if (lean < 0.2F) {
                ax = new Vec3(michiMuki.z, 0, -michiMuki.x);
                lean = -yure;
            }
            Matrix4f suwari = new Matrix4f().rotate(lean * Mth.DEG_TO_RAD, new org.joml.Vector3f((float) ax.x, 0, (float) ax.z).normalize()).rotateY(yaw * Mth.DEG_TO_RAD);
            if (saru < 1) {
                d.at(o).litFrom(o.add(0, a < TOMOSU || a > YABURU ? 9 : 1.9, 0)).push();
                d.matrix().mul(suwari);
                waku.draw(d, OO * oo, ki.erode(saru).glow(0.10F * tomo));
                d.pop();
            }
            if (yabu < 1) {
                d.at(o).push();
                d.matrix().mul(suwari);
                kami.draw(d, OO * oo, washi.heat(0.62F + 0.17F * tomo + 0.5F * yabu).glow(0.16F * tomo + 0.5F * yabu).bloom(0.16F * tomo + 0.5F * yabu).lit(1 - 0.90F * Math.min(1, tomo)).erode(yabu <= 0 ? 0 : 0.12F + 0.88F * yabu));
                d.pop();
            }
            if (tomo > 0.02F) {
                if (a < YABURU) kagee(d, o, suwari, a);
                if (a < YABURU + 6) yuka(d, o, a, tomo * (1 - yabu));
                Vec3 hi = o.add(0, 0.9 * oo, 0);
                d.billboard(honoo.frameAt(Mth.frac(a * 0.11F)), hi, 0.42F * tomo * oo, 0);
                d.billboard(halo.heat(0.6F).alpha(0.34F * Math.min(1, tomo)), o.add(0, 1.9 * oo, 0), 3.6F * oo, 0);
                d.light(o.add(0, 1.8, 0), 13, 0xFFAE58, 1.7F * tomo);
            }
            if (a > YABURU) tatiko(d, a);
        }

        /** 紙の上を逆さに回る影絵。月は高くゆっくり、芒は足もとを速く */
        private void kagee(FxDraw d, Vec3 o, Matrix4f suwari, float a) {
            float u = susumi(a) * KAZU, deru = ease(a, TOMOSU, TOMOSU + 4), mizu = u * KAKU;
            for (Hitokage h : hito) if (h != null && h.p != null && !h.p.isEmpty()) {
                float f = (h.n - u) * KAKU;
                if (Math.abs(f) > 186) continue;
                float ma = Mth.clamp((186 - Math.abs(f)) / 14F, 0, 1);
                int i = Math.round(f / 60F);
                float x = HEN * (float) Math.tan((f - 60 * i) * Mth.DEG_TO_RAD), sx = CoreCurve.clamp((HABA - Math.abs(x)) / 0.42F);
                if (sx < 0.04F) continue;
                men(d, o, suwari, i).move(x, SITA + 0.10F, HEN + omote(o, i) * 0.035F).scale(sx * 1.05F, 1.05F, 0.012F).rotY(-90);
                d.captured(kage(h.p).erode(1 - deru * ma), h.p);
            }
            for (int k = 0; k < 9; k++) hari(d, o, suwari, susuki.frame(k % 3), k * 40 - mizu * 1.35F, SITA + 0.34F, 0.36F, 0.36F, deru, k % 2 == 0 ? 1 : -1);
            for (int k = 0; k < 2; k++) hari(d, o, suwari, tuki, 74 + k * 180 - mizu * 0.35F, UE - 0.42F, 0.24F, 0.24F, deru, 1);
            for (int k = 0; k < 7; k++) kari(d, o, suwari, a, k, 100 + (k + 1) / 2 * (k % 2 == 0 ? 5.5F : -5.5F) - mizu * 0.6F, UE - 0.34F - 0.085F * ((k + 1) / 2), deru);
        }

        private FxDraw men(FxDraw d, Vec3 o, Matrix4f suwari, int i) {
            d.at(o);
            d.matrix().mul(suwari).rotateY(60 * i * Mth.DEG_TO_RAD).scale(oo);
            return d;
        }

        /** 雁の列。鉤になって、後ろ向きに飛んでいく */
        private void kari(FxDraw d, Vec3 o, Matrix4f suwari, float a, int k, float f, float y, float deru) {
            f = Mth.wrapDegrees(f);
            int i = Math.round(f / 60F);
            float x = HEN * (float) Math.tan((f - 60 * i) * Mth.DEG_TO_RAD), hane = Mth.sin(a * 0.9F + k * 1.7F);
            if (Math.abs(x) > HABA - 0.10F || deru < 0.5F) return;
            men(d, o, suwari, i).move(x, y, HEN + omote(o, i) * 0.03F).cloth(kari, 8, 1, (u, v, n) -> {
                float q = u * 2 - 1, w = Math.abs(q);
                n.set(q * 0.105F, (0.052F * hane + 0.02F) * w * (1.6F - w) + (v - 0.5F) * 0.036F * (1 - w * 0.85F), 0);
            });
        }

        /** カメラから見て、その面は外側か(1)、灯籠の中から見ているか(-1) */
        private int omote(Vec3 o, int i) {
            Vec3 n = way(60 * i);
            return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(o.add(n.scale(HEN * oo))).dot(n) > 0 ? 1 : -1;
        }

        /** 切り絵を一枚。桟のきわでは細くなって、次の面へ渡る */
        private void hari(FxDraw d, Vec3 o, Matrix4f suwari, FxStyle s, float f, float y, float w, float h, float deru, int ura) {
            f = Mth.wrapDegrees(f);
            int i = Math.round(f / 60F);
            float x = HEN * (float) Math.tan((f - 60 * i) * Mth.DEG_TO_RAD), sx = CoreCurve.clamp((HABA - Math.abs(x)) / w);
            if (sx < 0.05F) return;
            men(d, o, suwari, i).move(x, y, HEN + omote(o, i) * 0.014F).scale(ura * sx, 1, 1);
            d.quad(s.erode(1 - deru), w, h);
        }

        /** 窓の光が地面へ伸び、影の人もその上を長く回る */
        private void yuka(FxDraw d, Vec3 o, float a, float tomo) {
            float h = Mth.lerp(d.partial(), fukasaO, fukasa);
            if (h > 3.2F || h < -0.6F || tomo < 0.05F) return;
            Vec3 g = o.add(0, -h + 0.05, 0);
            float u = susumi(a) * KAZU, nobi = 1 - 0.18F * h;
            for (int i = 0; i < 6; i++) d.at(g).rotY(yaw + 60 * i).cloth(akari.alpha(0.46F * Math.min(1, tomo) * nobi).heat(0.78F), 6, 8, (s, v, n) -> {
                float r = 2.5F * oo + v * 5.2F, w = 1.02F * oo * (1 + 1.25F * v);
                n.set((s * 2 - 1) * w, 0, r);
                n.alpha = (1 - v) * (1 - v * 0.4F);
            });
            for (Hitokage w : hito) if (w != null && w.p != null && !w.p.isEmpty()) {
                float f = (w.n - u) * KAKU;
                int i = Math.round(f / 60F);
                float x = HEN * (float) Math.tan((f - 60 * i) * Mth.DEG_TO_RAD), sx = CoreCurve.clamp((HABA - Math.abs(x)) / 0.42F);
                if (sx < 0.05F || Math.abs(f) > 180) continue;
                d.at(g.add(0, 0.02, 0)).rotY(yaw + 60 * i);
                // 足もとは灯籠の際、頭は外。遠いほど広がる
                d.matrix().mul(new Matrix4f(1.55F * sx * oo, 0, 0, 0, x * 0.42F, 0.002F, 2.25F * oo, 0, 0, 0.004F, 0, 0, x * 1.25F * oo, 0, 2.75F * oo, 1)).rotateY(-90 * Mth.DEG_TO_RAD);
                d.captured(kage(w.p).solid(false).alpha(0.42F * Math.min(1, tomo) * nobi).bias(0.25F), w.p);
            }
        }

        /** 来た道に立つ、いましがたの自分。灯籠が着くと、墨がほどけて紙へ移る */
        private void omokage(FxDraw d, float a) {
            float u = susumi(a) * KAZU;
            for (int n = 1; n <= KAZU; n++) {
                FxCapture p = omokage[n];
                if (p == null || p.isEmpty()) continue;
                float de = ease(a, TOMOSU + n * 0.35F, TOMOSU + 5 + n * 0.35F), sui = CoreCurve.clamp((u - n + 1.5F) / 1.1F);
                if (de <= 0 || sui >= 1) continue;
                Vec3 at = michi[n].lerp(ima(d.partial()), 0.6 * sui * sui);
                d.at(at).scale(1 - 0.25F * sui, 1 + 0.15F * sui, 1 - 0.25F * sui).rotY(-muki[n]);
                d.captured(FxStyle.ghost(p.texture).ramp(OMOKAGE).heat(0.85F).glow(0.22F).bloom(0.35F).lit(0.1F).soft(0).fresnel(0.30F, 0.15F).alpha(0.92F).solid(true).erode(Math.max(0.16F + 0.84F * (1 - de), sui)), p);
            }
        }

        /** 紙から下りた影の人。真ん中の自分へ手を振る */
        private void tatiko(FxDraw d, float a) {
            float de = CoreCurve.out((a - YABURU) / 8F), tobi = CoreCurve.clamp((a - YABURU) / 8F);
            for (int k = 0; k < HITO; k++) {
                Hitokage w = hito[k];
                float kie = kie(k, a);
                if (w == null || w.p == null || w.p.isEmpty() || kie >= 1) continue;
                float f = KAKU * k + 22.5F;
                Vec3 at = michi[KAZU].add(way(f).scale(Mth.lerp(de, HEN, WA) * oo)).add(0, 0.7 * (1 - tobi) + 1.1 * 4 * tobi * (1 - tobi) * 0.5, 0);
                // 紙を離れると、墨の体に厚みが戻る
                d.at(at).rotY(yaw + f).scale(oo, oo, oo * Mth.lerp(tobi, 0.03F, 0.55F)).rotY(180);
                d.captured(kage(w.p).erode(kie), w.p);
                d.at(at.add(0, 0.03, 0)).rotY(yaw + f);
                d.matrix().mul(new Matrix4f(oo, 0, 0, 0, 0, 0.002F, 1.5F * oo, 0, 0, 0.004F, 0, 0, 0, 0, 0, 1)).rotateY(180 * Mth.DEG_TO_RAD);
                d.captured(kage(w.p).solid(false).alpha(0.32F * tobi).erode(kie).bias(0.25F), w.p);
            }
        }
    }

    // ------------------------------------------------------------ 瀬戸際

    /** 倒れる一撃の、その手前。色が抜け、消えかけの灯が一つ、六枚の紙に囲まれて揺れる */
    private static void kiwa(FxContext c) {
        LivingEntity e = c.entity() instanceof LivingEntity l ? l : null;
        if (e == null) return;
        if (c.mine()) {
            FxScreen.mode(FxScreen.Grade.MONO, 1, 9, 6).power = 0.85F;
            FxScreen.vignette(0x0A0504, 0.8F, 8, 8);
            FxScreen.wave(0.25F, 8, 6);
        }
        FxStyle washi = FxStyle.sprite("shouji_washi").ramp(KAMI).glow(0.25F).bloom(0.3F).lit(0.2F).soft(0.1F), hi = FxStyle.sprite("rousoku_hi").ramp(KIRI).glow(0.9F).bloom(1).lit(0).soft(0), halo = FxStyle.glow().ramp(KIRI).glow(0.7F).bloom(0.5F).soft(0);
        c.draw(16, (d, u, age) -> {
            Vec3 o = e.getPosition(d.partial());
            float de = CoreCurve.out(u / 0.25F), ki = CoreCurve.smooth((u - 0.65F) / 0.35F), r = Mth.lerp(de, 2.6F, 1.55F) * (1 + 0.3F * ki), yure = 0.55F + 0.30F * Mth.sin(age * 2.7F) * Mth.sin(age * 1.1F);
            for (int i = 0; i < 6; i++) d.at(o.add(0, e.getBbHeight() * 0.55, 0)).rotY(60 * i - 34 * u).move(0, 0, r).cloth(washi.heat(0.7F + 0.3F * yure).alpha(0.75F).erode(1 - 0.72F * de * (1 - ki)), 1, 4, (x, y, n) -> n.set((x - 0.5F) * 1.45F, (0.5F - y) * 2.5F, 0));
            Vec3 h = o.add(0, e.getBbHeight() + 0.45, 0);
            d.billboard(halo.alpha(0.5F * yure * (1 - ki)), h, 1.1F, 0);
            d.billboard(hi.frameAt(Mth.frac(age * 0.21F)), h, 0.30F * (0.55F + 0.6F * yure) * (1 - ki), 0);
            d.light(h, 6, 0xFFAE58, 1.2F * yure * (1 - ki));
        });
        c.emit("fire_ember").ramp(KIRI).glow(0.8F).bloom(0.8F).at(e.position().add(0, 1, 0)).sphere(2.2F, 0.3F).inward().speed(0.10F, 0.20F).life(8, 14).size(0.04F, 0.08F).burst(14);
    }

    // ------------------------------------------------------------ 帰る飛び道具

    /** 放たれた物が宙で止まり、逆さに巻かれて、来た方へ帰る */
    private static void kaeru(FxContext c) {
        FxStyle wa = FxStyle.brushRing(0.80F, 0.16F).ramp(KIRI).glow(0.6F).bloom(0.6F).lit(0).soft(0);
        for (int i = 0; i < 2; i++) {
            int k = i;
            c.draw(i * 2, 9, (d, u, age) -> {
                float s = (1.25F - 0.35F * k) * (1 - 0.75F * CoreCurve.smooth(u));
                d.at(c.pos).face(c.dir).rotZ(-260 * u - 90 * k).quad(wa.brush(1, 0.2F).erode(0.08F + 0.92F * u * u), s, s);
            });
        }
        c.emit("item_scrap").ramp(KIRI).glow(0.3F).bloom(0.4F).lit(0.3F).at(c.pos).sphere(0.3F).dir(c.dir, 40).speed(0.08F, 0.22F).drag(0.9F).gravity(0.01F).life(12, 22).size(0.07F, 0.16F).playSpeed().randomStart().tumble().burst(5);
        c.emit("light_sparkle").ramp(KIRI).glow(0.7F).bloom(0.7F).at(c.pos).dir(c.dir, 16).speed(0.2F, 0.45F).drag(0.9F).life(8, 14).size(0.05F, 0.10F).streak(1.6F).burst(6);
    }
}
