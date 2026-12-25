package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiTora;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 墨染流・墨虎三連の見た目。
 * 題: 「絵の虎が、描き終えた途端に走り出した」。輪郭は引かず、薄墨のにじみと掠れた縞だけで虎を見せる。尾は筆で、走ると空に一筆を引く。
 * 流れ: 跳びながら引く大きな弧(7〜10) → 弧から三筋の墨が落ち、その筆が背すじ→縞→尾→爪と走って線だけの虎になり、最後に紙の白が満ちる(9〜18)
 * → 弧が破れ、こちらに顔を見せていた三頭が身を翻して交差しながら躍り出る(18/20/22) → 襲歩 → 沈んで跳ぶ(8) → 抱えて噛む(13) → 墨の飛沫。締めの一頭は敵の足元に墨の牡丹を開かせ、大きな虎の影が浮かんで消える
 * 見せ場: 線だけの虎に白が満ち、目が開いた次の瞬間に三頭が弧を破る所
 */
public final class SumiToraFx {
    private static final float SIZE = 0.98F;
    private static final String[] FEET = {"foot_a_r", "foot_a_l", "foot_c_r", "foot_c_l"};
    private static final String[] PARTS = {"head", "neck", "chest", "body", "hip", "leg_a", "shin_a", "leg_c", "shin_c"};
    private static final int STROKES = 7, STEPS = 25;

    private SumiToraFx() {}

    public static void register() {
        FxRegistry.registerEntity("hiden/sumi_tora/tiger", (JutsuZone e) -> new Tiger(e));
        FxRegistry.register("hiden/sumi_tora/arch", SumiToraFx::arch);
        FxRegistry.register("hiden/sumi_tora/bite", SumiToraFx::bite);
        FxRegistry.register("hiden/sumi_tora/burst", SumiToraFx::burst);
        FxRegistry.register("hiden/sumi_tora/blind", c -> {
            if (c.mine()) FxScreen.ink(0.85F, 22, 46);
        });
    }

    // ------------------------------------------------------------ 弧

    /** 弧の中心線。u=0 が右の地、1 が左の地。冠は前へ倒れかかる */
    private static Vec3 along(Vec3 o, Vec3 f, Vec3 r, float u) {
        double a = Math.PI * (0.03 + 0.96 * u), s = Math.sin(a), c = Math.cos(a);
        return o.add(r.scale(c * (3.75 + 0.25 * s))).add(0, 0.05 + 4.25 * Math.pow(s, 0.82), 0).add(f.scale(2.5 + 2.3 * s - 0.35 * c));
    }

    private static void arch(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), r = f.cross(SumiInk.UP), o = c.pos;
        float ink = c.param(0, 1);
        FxStyle rim = SumiInk.brush(SumiInk.KAMI, 0.62F, 0.10F).lit(0.55F).uvA(3, 0.5F).uvB(3, 1).alpha(0.85F);
        FxStyle wash = SumiInk.brush(SumiInk.USU, 0.75F, 0.30F).uvA(2.2F, 0.9F).uvB(3, 1.2F).alpha(0.62F), body = SumiInk.brush(SumiInk.KOI, 0.8F, 0.13F).uvA(2.6F, 0.8F).uvB(3.4F, 1.4F).alpha(0.7F + 0.3F * ink), wet = SumiInk.brush(SumiInk.KOI, 1.15F, 0.42F).uvA(1.8F, 0.5F).uvB(3, 1).alpha(0.8F);
        int hold = SumiTora.SHOW + SumiTora.PAINTING - SumiTora.STROKE;
        c.draw(SumiTora.STROKE, hold + 9, (d, t, age) -> {
            float head = CoreCurve.clamp((age + 0.35F) / (SumiTora.DRAWN - SumiTora.STROKE)), gone = CoreCurve.smooth((age - hold - 0.5F) / 7F);
            // 破れる時は、内側から外へ押し出される
            float push = 0.9F * CoreCurve.out((age - hold) / 7F);
            Vec3 at = o.add(f.scale(push));
            band(d, wash, at, f, r, head, 0.92F, -0.10F, 0.10F + 0.9F * gone, 0);
            band(d, body, at, f, r, head, 0.66F, 0, 0.02F + 0.98F * gone, 0.03F);
            band(d, wet, at, f, r, head, 0.30F, 0.16F, 0.12F + 0.88F * gone, 0.06F);
            // 両の縁に細く残る紙の白。夜でも弧の形が沈まない
            for (int k = -1; k <= 1; k += 2) band(d, rim, at, f, r, head, 0.055F, k * 12.2F, 0.10F + 0.90F * gone, 0.04F);
        });
        // 筆の走る先から飛沫が散る
        c.after(SumiTora.STROKE, () -> c.every(3, i -> {
            float u = Math.min(1, (i + 1) / 3F);
            Vec3 p = along(o, f, r, u), v = p.subtract(along(o, f, r, Math.max(0, u - 0.08F))).normalize();
            SumiInk.drops(c, p, 0.35F, v.add(0, 0.1, 0), 34, 0.15F, 0.55F, 0.05F, 0.15F, 9);
        }));
        // 乾く前の弧から垂れる
        c.after(SumiTora.DRAWN, () -> c.every(hold - 3, i -> {
            if (i % 2 == 0) SumiInk.drops(c, along(o, f, r, c.rand(0.2F, 0.8F)).add(0, -0.5, 0), 0.1F, new Vec3(0, -1, 0), 8, 0, 0.04F, 0.06F, 0.13F, 1);
        }));
        for (int k = -1; k <= 1; k += 2) {
            Vec3 foot = o.add(r.scale(k * 3.7)).add(f.scale(2.5));
            c.after(k > 0 ? SumiTora.STROKE + 1 : SumiTora.DRAWN, () -> SumiInk.stain(c, foot, 1.5F, 150));
        }
        c.after(SumiTora.STROKE + hold, () -> {
            for (int i = 0; i < 9; i++) {
                Vec3 p = along(o, f, r, 0.08F + i * 0.105F);
                SumiInk.drops(c, p, 0.5F, f.scale(0.9).add(0, 0.25, 0), 48, 0.10F, 0.46F, 0.05F, 0.17F, 7);
            }
            for (int i = 0; i < 4; i++) SumiInk.mist(c, along(o, f, r, 0.2F + i * 0.2F), 0.4F, f.scale(0.05), 0.7F, 1.3F, 1, 0.45F);
            FxScreen.shake(0.16F, 6, o.add(f.scale(3)), 14);
        });
    }

    /** 弧の帯。幅は弧の面の中に取り、少しだけ前後へ反らせて厚みを見せる */
    private static void band(FxDraw d, FxStyle s, Vec3 o, Vec3 f, Vec3 r, float head, float half, float slip, float erode, float lift) {
        int n = Math.max(6, Math.round(44 * head));
        d.at(o).cloth(s, n, 5, (u, v, p) -> {
            float w = u * head, press = (float) (Math.min(1, 0.55 + w * 5) * (1 - 0.55 * Math.pow(w, 3))) * (1 + 0.10F * Mth.sin(w * 17));
            Vec3 a = along(Vec3.ZERO, f, r, w), t = along(Vec3.ZERO, f, r, Math.min(1, w + 0.02F)).subtract(along(Vec3.ZERO, f, r, Math.max(0, w - 0.02F))).normalize();
            Vec3 across = t.cross(f).normalize();
            float x = (v * 2 - 1), h = (x + slip) * half * press;
            Vec3 q = a.add(across.scale(h)).subtract(f.scale(lift + 0.30 * (1 - x * x) * half));
            p.set((float) q.x, (float) q.y, (float) q.z);
            p.heat = 1.05F - 0.25F * w;
            // 運びの終わりほど毛が割れて、紙が透ける
            p.erode = Mth.clamp(erode + 0.34F * w * w * Math.abs(x) + (u > 0.94F && head < 1 ? 0.3F : 0), 0, 1);
        });
    }

    // ------------------------------------------------------------ 虎

    private static final class Tiger extends BodyFx<JutsuZone> {
        private final FxModel tora = new FxModel("jutsu/sumi_tora").wind(0.5F);
        /** 描いている間だけ使う、線だけの虎 */
        private final FxModel sen = new FxModel("jutsu/sumi_tora_sen").wind(0.5F);
        private final FxStyle line = sen.plain().lit(0.75F).glow(0).bloom(0);
        private final FxStyle fall = SumiInk.brush(SumiInk.KOI, 0.9F, 0.16F);
        /** 描く間の体の向き（跳ぶ向きから。+で右へ）。術者から顔が見える */
        private float turn;
        private final FxStyle skin = tora.plain().lit(0.75F).glow(0).bloom(0).flow("noise", 0.30F).uvB(2, 2);
        private final BrushTrail tail = SumiInk.trail(true, 8), back = SumiInk.trail(true, 5);
        private final boolean[] down = new boolean[FEET.length];
        private int phase = -1, since, shown;
        /** 墨が足りないまま描いた虎。縞が半分しか入らない */
        private final boolean thin;
        private float bank, bankO, pitch, pitchO;
        private Vec3 dir = new Vec3(0, 0, 1), dirO = dir;

        Tiger(JutsuZone e) {
            super(e);
            thin = e.fxParam() % 1 > 0.25F;
            Vec3 v = e.velocity().multiply(1, 0, 1);
            if (v.lengthSqr() > 1.0E-6) dir = dirO = v.normalize();
            if (thin) for (int k = 1; k < STROKES * 2; k += 2) stripe(tora, k, false);
            // 途中から見えた虎は、もう描き上がっている
            if (state() == SumiTora.PAINT) {
                for (int k = 0; k < STEPS; k++) draw(k, false);
                Vec3 from = e.owner() == null ? e.position().subtract(dir) : e.owner().position(), f = e.owner() == null ? dir : Vec3.directionFromRotation(0, e.owner().getYRot());
                double side = e.position().subtract(from).dot(f.cross(SumiInk.UP));
                turn = side > 1 ? -48 : side < -1 ? 48 : 112;
            } else shown = STEPS;
            LoopSound.follow(e, "hiden.sumi_tora.run", 0.9F, () -> !e.ending() && (state() == SumiTora.RUN)).fade(3, 4);
        }

        private int state() {
            return (int) e.fxParam();
        }

        /** 縞を一筆の半分ずつ。a=背から腹の中ほど b=腹 */
        private void stripe(FxModel tora, int k, boolean on) {
            on &= !thin || k % 2 == 0;
            String n = "shima" + k / 2 + (k % 2 == 0 ? "a_" : "b_");
            for (String p : PARTS) {
                tora.body.visible(n + p + "_r", on);
                tora.body.visible(n + p + "_l", on);
            }
        }

        /** 線だけの虎を描く順。背すじ4 → 縞14 → 尾5 → 爪2 */
        private void draw(int k, boolean on) {
            if (k < 4) {
                sen.body.visible("suji" + k, on);
                if (k == 0) for (String h : new String[] {"ear", "side", "jside"}) for (String s : new String[] {"_r", "_l"}) sen.body.visible(h + s, on);
            } else if (k < 18) stripe(sen, k - 4, on);
            else if (k < 23) sen.body.visible("o" + (k - 17), on);
            else for (String s : new String[] {"_r", "_l"}) sen.body.visible((k == 23 ? "paw_a" : "paw_c") + s, on);
        }

        private void enter(int to) {
            phase = to;
            since = 0;
            switch (to) {
                case SumiTora.PAINT -> {
                    tora.play("matsu");
                    sen.play("sumi_tora/matsu");
                }
                case SumiTora.EMERGE -> {
                    tora.play("tobidasu", 1.35F);
                    Vec3 at = e.position().add(0, 1.1, 0);
                    SumiInk.drops(c, at, 0.7F, dir.add(0, 0.3, 0), 62, 0.10F, 0.45F, 0.05F, 0.15F, 14);
                    SumiInk.mist(c, at, 0.5F, dir.scale(0.05), 0.6F, 1.1F, 3, 0.5F);
                }
                case SumiTora.RUN -> tora.play("run", 1.55F);
                case SumiTora.LEAP -> tora.play("leap", 1.4F);
                case SumiTora.CLING -> tora.play("kamu", 1.25F);
                default -> { }
            }
        }

        @Override
        protected void update() {
            int now = state();
            if (now != phase) enter(now);
            else since++;
            dirO = dir;
            bankO = bank;
            pitchO = pitch;
            Vec3 v = e.velocity(), flat = v.multiply(1, 0, 1);
            if (flat.lengthSqr() > 1.0E-6) {
                Vec3 f = flat.normalize();
                double turn = dir.x * f.z - dir.z * f.x;
                dir = dir.lerp(f, phase == SumiTora.CLING ? 0.15 : 0.55).normalize();
                bank += (Mth.clamp((float) (turn * 95), -28, 28) - bank) * 0.4F;
            } else bank *= 0.7F;
            float up = phase == SumiTora.RUN || phase == SumiTora.EMERGE || phase == SumiTora.LEAP ? (float) Mth.atan2(v.y, flat.horizontalDistance() + 0.25) * Mth.RAD_TO_DEG : 0;
            pitch += (Mth.clamp(up, -34, 36) - pitch) * 0.42F;
            if (e.ending()) return;
            Vec3 at = e.position();
            if (phase == SumiTora.PAINT) {
                // 落ちてきた墨が背に着いたら、一筆ずつ一気に
                int want = Mth.clamp((int) ((since - 1) * 4.6F), 0, STEPS);
                while (shown < want) draw(shown++, true);
                if (since % 2 == 1 && since < 9) SumiInk.drops(c, at.add(dir.scale(1.3 - since * 0.35)).add(0, 1.5, 0), 0.35F, new Vec3(0, -0.4, 0), 70, 0.02F, 0.12F, 0.04F, 0.09F, 3);
                return;
            }
            if (phase != SumiTora.EMERGE) turn = 0;
            feet();
            if (phase != SumiTora.CLING && age % 2 == 0) SumiInk.drops(c, at.add(dir.scale(c.rand(-1.2F, 0.4F))).add(0, 0.8, 0), 0.35F, dir.scale(-0.5).add(0, 0.25, 0), 40, 0.04F, 0.18F, 0.04F, 0.10F, 2);
            if (phase == SumiTora.RUN && age % 4 == 0) SumiInk.mist(c, at.subtract(dir.scale(1.0)).add(0, 0.5, 0), 0.2F, v.scale(0.25), 0.4F, 0.8F, 1, 0.38F);
        }

        /** 弧から落ちてくる一筋の墨。頭の上から首へ着き、背をなぞって尾の付け根で切れる */
        private void fall(FxDraw d, Vec3 at, Vec3 f, float t) {
            if (t > 7) return;
            float head = CoreCurve.clamp((t + 0.6F) / 3.2F), end = CoreCurve.smooth((t - 1.8F) / 4.5F);
            float wide = 0.23F;
                d.at(at).cloth(fall, 26, 3, (u, v, p) -> {
                    float w = u * head;
                    // 0..0.55 は落ちる所、残りは背すじ
                    Vec3 a = path(f, w), g = path(f, Math.min(1, w + 0.02F)).subtract(path(f, Math.max(0, w - 0.02F))).normalize();
                    Vec3 cross = g.cross(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(at.add(a))).normalize();
                    float h = (v * 2 - 1) * wide * (0.45F + 0.75F * Mth.sin(w * 2.6F + 0.3F));
                    p.set((float) (a.x + cross.x * h), (float) (a.y + cross.y * h), (float) (a.z + cross.z * h));
                    p.heat = 1;
                    p.erode = Mth.clamp((end * 1.9F - w) * 1.4F, 0, 1);
                });
        }

        private static Vec3 path(Vec3 f, float w) {
            if (w < 0.55F) {
                float q = w / 0.55F;
                return f.scale(0.9 - 0.9 * (1 - q) * (1 - q)).add(0, 1.45 + 2.3 * (1 - q * q), 0);
            }
            float q = (w - 0.55F) / 0.45F;
            return f.scale(0.9 - 2.0 * q).add(0, 1.45 - 0.12 * Mth.sin(q * 3), 0);
        }

        private void feet() {
            for (int i = 0; i < FEET.length; i++) {
                Vec3 q = tora.at(FEET[i]);
                if (q == null) continue;
                double y = Targets.groundY(c.level, q.x, q.y + 0.4, q.z, 1, 2);
                boolean on = !Double.isNaN(y) && q.y - y < 0.16;
                if (on && !down[i] && phase != SumiTora.CLING) {
                    Vec3 p = new Vec3(q.x, y, q.z);
                    c.decal(SumiInk.sprite("ink_splash_" + (1 + c.random.nextInt(5)), SumiInk.KOI).lit(0.6F).frameAt(0.6F).alpha(0.9F), p, c.rand(0.28F, 0.46F), c.rand(0, 360), 90);
                    SumiInk.drops(c, p.add(0, 0.06, 0), 0.08F, dir.scale(-0.35).add(0, 0.8, 0), 38, 0.06F, 0.20F, 0.035F, 0.085F, 3);
                }
                down[i] = on;
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial);
            float now = since + partial;
            Vec3 at = e.at(partial), f = dirO.lerp(dir, partial).normalize();
            float gone;
            if (e.ending()) gone = 0.25F + 0.75F * CoreCurve.out(e.fade(partial) * 1.6F);
            else if (phase == SumiTora.PAINT) gone = 0.98F * (1 - CoreCurve.smooth((t - 5) / 4F)); // 線が先、紙の白は最後に満ちる
            else gone = 0;
            if (gone >= 1) return;
            // 弧の下では顔を見せて待ち、跳びながら身を翻す
            float yaw = phase == SumiTora.PAINT ? turn : phase == SumiTora.EMERGE ? turn * (1 - CoreCurve.smooth((now - 0.6F) / 5.5F)) : 0;
            if (yaw != 0) f = f.yRot(-yaw * Mth.DEG_TO_RAD);
            if (phase == SumiTora.PAINT) {
                fall(d, at, f, t);
                if (t > 1) sen.draw(d.at(at).face(f), SIZE, line);
                if (t < 5) return;
            }
            tora.draw(d.at(at).face(f).rotX(-Mth.lerp(partial, pitchO, pitch)).rotZ(Mth.lerp(partial, bankO, bank)), SIZE * (e.ending() ? 1 + 0.25F * gone : 1), skin.tint(e.ending() ? 0x17151C : 0xFFFFFF).erode(gone)); // 砕ける時は墨に戻る
            // 尾は筆。走った跡に、細い一筆が残る
            Vec3 ho = tora.at("ho"), sh = tora.at("shiri");
            boolean fast = !e.ending() && (phase == SumiTora.RUN || phase == SumiTora.EMERGE || phase == SumiTora.LEAP);
            if (fast && ho != null && sh != null) {
                // 尾の振りをそのまま追うと折れ線になる。腰の後ろの滑らかな道筋に、振りを少しだけ混ぜる
                Vec3 root = sh.subtract(f.scale(1.7)).add(0, 0.35, 0);
                tail.add(d.time(), root.lerp(ho, 0.22), SumiInk.UP, 0.15F);
                back.add(d.time(), sh.add(0, 0.25, 0), SumiInk.UP, 0.24F);
            } else {
                tail.lift();
                back.lift();
            }
            back.draw(d);
            tail.draw(d);
        }
    }

    // ------------------------------------------------------------ 噛む・砕ける

    /** 上下から閉じる牙の筆跡と、短い飛沫 */
    private static void bite(FxContext c) {
        Vec3 f = c.dir.normalize(), at = c.pos;
        FxStyle ink = SumiInk.brush(SumiInk.KOI, 0.85F, 0.10F);
        c.draw(7, (d, t, age) -> {
            float shut = CoreCurve.out((age + 0.9F) / 2F), gone = CoreCurve.smooth((age - 1.5F) / 5.5F);
            for (int j = -1; j <= 1; j += 2) for (int i = -1; i <= 1; i += 2)
                d.at(at.subtract(f.scale(0.45)).add(0, j * (1.0 - 0.62 * shut), 0)).face(f).move(i * 0.24F, 0, 0).rotZ(j > 0 ? 180 : 0).petal(ink.erode(gone), 0.70F, 0.24F, 86, -24, 0.3F, 0, gone);
        });
        SumiInk.drops(c, at.subtract(f.scale(0.3)), 0.15F, f.scale(-1).add(0, 0.4, 0), 60, 0.10F, 0.36F, 0.04F, 0.11F, 12);
        FxScreen.shake(0.10F, 4, at, 9);
    }

    /** 虎が破裂する。四方へ伸びる棘が一瞬だけ立ち、粒になって降り、地と壁に染みる */
    private static void burst(FxContext c) {
        Vec3 at = c.pos;
        float ink = 0.6F + 0.4F * c.param(0, 1);
        int seed = c.random.nextInt(9999), n = 17;
        FxStyle koi = SumiInk.brush(SumiInk.KOI, 0.85F, 0.05F), usu = SumiInk.brush(SumiInk.USU, 0.8F, 0.12F).alpha(0.75F), blot = SumiInk.sprite("ink_splash_" + (1 + c.random.nextInt(5)), SumiInk.KOI).bias(0.3F);
        float rot = c.rand(0, 360);
        c.draw(10, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.9F) / 2.4F), gone = CoreCurve.smooth((age - 1.8F) / 7.5F);
            if (age < 5) d.billboard(blot.frameAt(Math.min(0.9F, 0.30F + t * 1.1F)).erode(CoreCurve.smooth((age - 1) / 4F)), at, 1.5F * k * ink, rot);
            for (int i = 0; i < n; i++) {
                // 球の上に散らした向き。長短をはっきり変える
                float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), y = 1 - (i + 0.5F) * 1.55F / n, a = i * 2.4F + seed, s = Mth.sqrt(Math.max(0, 1 - y * y));
                Vec3 v = new Vec3(Mth.cos(a) * s, y, Mth.sin(a) * s);
                float len = (0.9F + 2.1F * h * h + (i % 4 == 0 ? 0.6F : 0)) * k * ink;
                d.at(at.add(v.scale(0.18 + 0.5 * gone))).face(v).rotZ(h * 360).petal((i % 3 == 2 ? usu : koi).erode(gone), len, 0.34F + 0.24F * h, 0, -10, 0.5F, 0, gone);
            }
        });
        SumiInk.drops(c, at, 0.35F, SumiInk.UP, 118, 0.14F, 0.68F, 0.05F, 0.19F, 38);
        SumiInk.mist(c, at, 0.5F, Vec3.ZERO, 0.8F, 1.5F, 4, 0.5F);
        SumiInk.stain(c, at, 2.1F * ink, 170);
        for (int i = 0; i < 6; i++) SumiInk.stain(c, at.add(c.rand(-2.6F, 2.6F), 0, c.rand(-2.6F, 2.6F)), c.rand(0.3F, 0.95F), 140);
        FxScreen.shake(0.24F, 8, at, 18);
        if (c.param(1, 0) > 0) close(c, at, ink);
    }

    /** 締め。足元から墨の牡丹が開き、その上に大きな虎の影が一瞬浮かぶ。あとに肉球の跡が歩いて去る */
    private static void close(FxContext c, Vec3 hit, float ink) {
        Vec3 f = c.dir.multiply(1, 0, 1).lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : c.dir.multiply(1, 0, 1).normalize();
        double y = Targets.groundY(c.level, hit.x, hit.y + 0.5, hit.z, 1, 5);
        Vec3 at = new Vec3(hit.x, (Double.isNaN(y) ? hit.y - 0.9 : y) + 0.04, hit.z);
        FxStyle koi = SumiInk.brush(SumiInk.KOI, 0.95F, 0.07F), usu = SumiInk.brush(SumiInk.USU, 0.72F, 0.10F).alpha(0.9F);
        float rot = c.rand(0, 360);
        int seed = c.random.nextInt(999);
        c.draw(17, (d, t, age) -> {
            for (int ring = 0; ring < 4; ring++) {
                int n = 11 - ring * 2;
                float late = ring * 0.5F, k = CoreCurve.out((age + 0.8F - late) / 4.2F), gone = CoreCurve.smooth((age - 6.5F + ring * 0.4F) / 9.5F);
                if (k <= 0) continue;
                for (int i = 0; i < n; i++) {
                    float h = Mth.frac(Mth.sin(seed + (ring * 31 + i) * 12.99F) * 437.5F), len = (3.0F - ring * 0.62F) * (0.86F + 0.26F * h) * k * ink, open = Mth.lerp(k, 88, 14 + ring * 21) + 7 * h;
                    d.at(at).rotY(rot + ring * 19 + (i + 0.35F * h) * 360F / n).move(0, 0, 0.14F * k);
                    d.petal((i + ring) % 3 == 0 ? usu.erode(gone) : koi.erode(gone), len, len * 0.54F, open, 4 + ring * 9 - 34 * gone, 0.30F, 0.42F, gone);
                }
            }
        });
        FxModel kage = new FxModel("jutsu/sumi_tora_sen").wind(0.2F).play("sumi_tora/leap", 0.9F);
        FxStyle line = kage.plain().lit(0.5F).glow(0).bloom(0);
        c.after(2, () -> c.draw(11, (d, t, age) -> {
            float a = CoreCurve.smooth(age / 2F) * (1 - CoreCurve.smooth((age - 5.5F) / 5.5F));
            kage.draw(d.at(at.add(f.scale(0.9)).add(0, 0.5 + 0.09 * age, 0)).face(f.scale(-1)), (1.55F + 0.03F * age) * ink, line.alpha(a));
        }));
        SumiInk.drops(c, at.add(0, 0.3, 0), 0.8F, SumiInk.UP, 74, 0.22F, 0.72F, 0.06F, 0.20F, 30);
        SumiInk.stain(c, at, 3.0F * ink, 190);
        Vec3 r = f.cross(SumiInk.UP);
        for (int i = 0; i < 7; i++) {
            Vec3 p = at.add(f.scale(1.5 + i * 0.74)).add(r.scale((i % 2 == 0 ? 0.34 : -0.34) + 0.015 * i * i));
            c.after(9 + i * 4, () -> SumiInk.paw(c, p, f, 0.52F, 80));
        }
        FxScreen.shake(0.30F, 9, at, 20);
    }
}
