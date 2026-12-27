package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.doton.Shougidaoshi;
import dev.kiso.ninkai.jutsu.pack.doton.Shougidaoshi.Koma;
import dev.kiso.ninkai.jutsu.pack.doton.Shougidaoshi.Narabi;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 夕べの一局。見えない指が石の駒を打ち並べ、敵を巻く渦の列にする。最初の一枚を押せば、あとは止まらない。
 * 流れ: 駒が上から打たれて立つ「パチ、パチパチ」(3〜22) → 術者が一枚目を押す(24) → 倒れる波が渦を走り、駒は大きく、音は低く速くなる → 王に当たって、王がぐらつき、止まる(静けさ) → 王が真ん中へ倒れる → 渦の形に寝た駒と、まん中の「王」が残り、土に沈む。
 * 見せ場: 倒れていく駒の背の上を追いかけるカメラと、のしかかる王を敵の目で見上げる一枚。
 */
final class ShougidaoshiFx {
    private static final int PUSH = Shougidaoshi.PUSH, TEETER = Shougidaoshi.TEETER;
    /** 夕べの縁側。天は藍鼠、地平は飴色 */
    private static final SkyTone YUU = SkyTone.of(0x3C4058, 0xA97F58, 0xF2CE8E).cloud(0.35F, 0x5C5058, 0xF6DDB0).swirl(0.03F).glow(0xFFC070, 0.45F).land(0xE6CFA0, 0.45F, 0.10F).dim(0.16F).haze(0.16F);
    /** 彫りの溝に入れた墨と、王だけの朱 */
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x080505, 0.25F, 0x231712, 0.55F, 0x6E5638, 0.8F, 0xE8D2A0, 1F, 0xFFF4D8), SHU = FxRamp.stops(0F, 0x2A0604, 0.25F, 0x9C2414, 0.5F, 0xCE4A24, 0.65F, 0xE8B070, 0.8F, 0xF0DCB0, 1F, 0xFFF4D8);
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x8A7450, 0.5F, 0xE2CFA0, 1F, 0xFFF8E2);
    /** 模型の厚みの半分（足もと） */
    private static final float FOOT = 0.135F;

    private ShougidaoshiFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/shougidaoshi/ban", (JutsuZone e) -> new Ban(e));
    }

    private static final class Ban extends BodyFx<JutsuZone> {
        private final Iwakumi koma = Iwakumi.of("koma");
        private final float S;
        private Vec3 at, fwd, side;
        private Narabi row;
        private Koma oh;
        private FxStyle[] skin;
        private FxStyle moji, shade, streak, veil;
        private FxRamp dust;
        private FxGround near;
        private int endAge = -1;

        Ban(JutsuZone e) {
            super(e);
            S = e.fxScale();
        }

        private void begin() {
            at = e.position();
            row = Narabi.of(c.level, at, e.fxParam(), S);
            fwd = Vec3.directionFromRotation(0, Math.round(e.fxParam()) / 1000 / 10F);
            side = new Vec3(-fwd.z, 0, fwd.x);
            skin = Iwakumi.skins(c, at);
            // 黄楊に見立てた、磨いた黄土色の石
            skin[Iwakumi.IWA] = RockMesh.skin(Blocks.SMOOTH_SANDSTONE.defaultBlockState(), at).tint(0xF4E2BC);
            skin[Iwakumi.KUTI] = RockMesh.skin(Blocks.SANDSTONE.defaultBlockState(), at).tint(0xFFF4DC);
            dust = RockMesh.dust(c, at.add(0, 0.2, 0));
            moji = FxStyle.sprite("koma_moji").glow(0).bloom(0).lit(1).soft(0);
            shade = FxStyle.tile("noise").uvA(2, 1).calm(0.92F).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).edge(0.12F, 0.16F).edgeSoft(0.5F).soft(0);
            streak = FxStyle.tile("wind").uvA(1, 1).scrollA(0, -0.2F).ramp(KAZE).glow(0.05F).bloom(0).lit(0.6F).edge(0.25F, 0.3F).edgeSoft(0.15F).soft(0.2F);
            veil = FxStyle.tile("wind", "noise").uvA(6, 0.5F).uvB(4, 1).scrollA(0.004F, 0.03F).calm(0.5F).ramp(dust).matte().alpha(0.85F).edge(0.05F, 0.45F).edgeSoft(0.25F).soft(0.4F);
            near = FxGround.around(c.level, at, 22);
            if (!row.all.isEmpty() && row.all.get(row.all.size() - 1).kind() == 7) oh = row.all.get(row.all.size() - 1);
            Stage.sky(at.lerp(me(), 0.4), 90, YUU, 10, row.end + 14, 26).glowAt(at.add(fwd.scale(90)).add(side.scale(40)).add(0, 14, 0));
            scene();
        }

        private Vec3 me() {
            return e.owner() == null ? at.subtract(fwd.scale(12)) : e.owner().position();
        }

        // -------------------------------------------------- 舞台

        /** 倒れる波の先が、t の時にいる場所（駒の頭の高さ込み） */
        private Vec3 crest(float t) {
            List<Koma> l = row.all;
            int n = oh == null ? l.size() : l.size() - 1;
            if (n == 0) return at;
            for (int i = 0; i < n - 1; i++) {
                Koma a = l.get(i), b = l.get(i + 1);
                if (t < b.fall()) return a.at().lerp(b.at(), CoreCurve.clamp((t - a.fall()) / (b.fall() - a.fall()))).add(0, Mth.lerp(CoreCurve.clamp((t - a.fall()) / (b.fall() - a.fall())), a.tall(), b.tall()), 0);
            }
            return l.get(n - 1).at().add(0, l.get(n - 1).tall(), 0);
        }

        private void scene() {
            LivingEntity who = e.owner();
            if (who == null || row.all.isEmpty()) return;
            Bosom.keep(who, row.end + 20);
            CutList l = CutList.of(who, JutsuRank.A);
            int run = row.king - TEETER - PUSH - 2, lr = l.side(at, 8, 8, 0, at.add(0, 5, 0));
            // 一: 術者の肩ごしから上がっていく。駒が奥へ、渦を巻いて打たれていく
            l.cut(PUSH - 3).from(l.me(1.5, 1.5, -3.2)).to(l.me(2.4, 5.6 * S + 0.8, -5.4)).look(l.me(0, 1.4, 5)).lookTo(l.me(0, 1.0, 7)).fov(0.10F, 0.20F).roll(3, 0);
            // 二: 一枚目を押す手もとから、倒れていく駒の背を追って渦を走る
            l.cut(run + 5).from(() -> chase(0)).to(() -> chase(0)).look(() -> crest(age + 5).add(0, -0.4, 0)).fov(0.16F, 0.34F).roll(-3, 5).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 5, 0xF2CE8E);
            // 三: 寝た駒の輪の外から、ぐらつく王を見る。敵を挟んで、こちらへ倒れてくる（低く入ると駒の中になる）
            if (oh != null) {
                Vec3 o = oh.to(), r = new Vec3(-o.z, 0, o.x);
                l.cut(TEETER + Shougidaoshi.TOPPLE + 7).from(CutList.at(at.add(o.scale(12.0 * S)).add(r.scale(lr * 5 * S)).add(0, 6.4 * S, 0))).to(CutList.at(at.add(o.scale(13.0 * S)).add(r.scale(lr * 5.6 * S)).add(0, 5.4 * S, 0))).look(() -> oh.at().add(0, Mth.lerp(CoreCurve.smooth((age - row.king) / 8F), 5.2, 1.6) * S, 0).add(o.scale(Mth.lerp(CoreCurve.smooth((age - row.king) / 8F), 0, 3.4) * S))).fov(0.22F, 0.12F).roll(-5, 1).ease(CutList::linear).free().wipe(Sakuga.Wipe.SUMI, 6, 0xA97F58);
            }
            // 四: 真上から。渦の形に寝た駒と、真ん中の王
            l.cut(22).from(CutList.at(at.subtract(fwd.scale(8 * S)).add(0, 15 * S + 1, 0))).to(CutList.at(at.subtract(fwd.scale(10 * S)).add(0, 18 * S + 1, 0))).look(CutList.at(at)).fov(0.10F, 0.16F).roll(6, 2).free();
            l.out(12);
            l.gaze(3, 8, () -> crest(PUSH + (age - 3) * 1.6F), 0.45F).gaze(PUSH - 3, 5, () -> row.all.get(0).at().add(0, 1.6, 0), 0.6F, 2, 0).gaze(PUSH + 5, 8, () -> crest(age + 3), 0.65F).gaze(row.king - TEETER, 6, () -> oh == null ? at : oh.at().add(0, 7 * S, 0), 0.7F, -3, 0).gaze(row.end, 4, () -> at.add(0, 1.5, 0), 0.6F, 3, 0.4F).gaze(row.end + 14, 12, null, 0);
            l.play();
        }

        /** 波のすぐ後ろ、倒れた駒の上 */
        private Vec3 chase(float lag) {
            float t = age - lag, h = CoreCurve.smooth((t - PUSH) / 40F);
            Vec3 a = crest(t - 4), b = crest(t + 2), d = b.subtract(a).multiply(1, 0, 1);
            d = d.lengthSqr() < 0.01 ? fwd : d.normalize();
            Vec3 out = a.subtract(at).multiply(1, 0, 1);
            out = out.lengthSqr() < 0.01 ? side : out.normalize();
            return new Vec3(a.x, at.y, a.z).subtract(d.scale(3.4 + 3.0 * h)).add(out.scale(1.6 * h)).add(0, 2.3 + 4.6 * h * S, 0);
        }

        // -------------------------------------------------- 毎 tick

        @Override
        protected void update() {
            if (age == 0) begin();
            if (e.ending() && endAge < 0) endAge = age;
            for (int i = 0; i < row.all.size(); i++) {
                Koma k = row.all.get(i);
                if (age == k.rise()) planted(k);
                if (age == Math.round(k.fall() + k.time())) landed(k);
            }
            if (age == PUSH && c.mine()) FxScreen.shake(0.15F, 4);
            if (oh == null) return;
            if (age == row.king - 6 && c.mine()) Stage.hush(6);
            if (age == row.end - 3 && c.mine()) Sakuga.hold(3, 0.06F);
            if (age == row.end) down();
        }

        private void planted(Koma k) {
            float z = k.tall() / 5F;
            c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(k.at().add(0, 0.1, 0)).ring(0.42F * k.tall(), 0.2F).outward().speed(0.05F, 0.14F).drag(0.86F).life(9, 16).size(0.35F * z + 0.2F, 0.6F * z + 0.25F).burst(k.kind() == 7 ? 16 : 5);
            FxScreen.shake(0.08F + 0.03F * k.tall(), k.kind() == 7 ? 12 : 4, k.at(), 26);
            if (k.kind() == 7) c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.8F).frame(11.9F), k.at(), 5.4F * S, c.rand(0, 360), row.leave - 20);
        }

        /** 倒れた駒の両脇から、土煙が平たく吹き出す */
        private void landed(Koma k) {
            if (k.kind() == 7) return;
            Vec3 r = new Vec3(-k.to().z, 0, k.to().x);
            float z = k.tall() / 5F;
            for (int s = -1; s <= 1; s += 2) c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(k.at().add(k.to().scale(k.tall() * 0.6)).add(r.scale(s * k.tall() * 0.36)).add(0, 0.15, 0)).box(0.35F * k.tall() * (float) Math.abs(k.to().x) + 0.2F, 0.05F, 0.35F * k.tall() * (float) Math.abs(k.to().z) + 0.2F).dir(r.scale(s).add(0, 0.12, 0), 16).speed(0.12F * z + 0.05F, 0.30F * z + 0.05F).drag(0.86F).life(10, 20).size(0.5F * z + 0.15F, 0.95F * z + 0.2F).burst(2 + Math.round(2 * z));
            FxDebris.burst(c.level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), k.at().add(k.to().scale(k.tall() * 0.9)).add(0, 0.4, 0), k.to().add(0, 0.8, 0).normalize(), 0.7F, 0.32F, 2, 0.3F, c.random);
            FxScreen.shake(0.10F + 0.05F * k.tall(), 5, k.at(), 22);
        }

        private void down() {
            Vec3 g = oh.at().add(oh.to().scale(5 * S)).add(0, 0.2, 0);
            c.draw(18, (d, t, a) -> d.groundRing(veil.erode(0.08F + 0.92F * t), at, (4 + 12 * CoreCurve.out(t)) * S * 0.7F, (4 + 12 * CoreCurve.out(t)) * S, 1.5F * (1 - t) + 0.1F, near));
            c.draw(10, (d, t, a) -> d.warpRing(at.add(0, 1.5, 0), 12 * S, t, 0.2F, 1.1F * (1 - t)));
            for (int i = 0; i < 28; i++) {
                float a = i * 12.86F * Mth.DEG_TO_RAD;
                Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a)), p = at.add(o.scale(4.2 * S)).add(0, 0.2, 0);
                c.emit("dust_kick").ramp(dust).matte().soft(0.7F).at(p).sphere(0.6F).dir(o.add(0, 0.22, 0), 14).speed(0.25F, 0.6F).drag(0.87F).life(18, 32).size(0.9F * S, 1.9F * S).burst(2);
            }
            FxDebris.burst(c.level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), g, new Vec3(0, 1, 0), 0.9F, 0.7F, 22, 0.5F * S, c.random);
            FxDebris.burst(c.level, RockMesh.soil(c, g), g, new Vec3(0, 1, 0), 0.9F, 0.8F, 18, 0.5F * S, c.random);
            c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F), at, 9.5F * S, c.rand(0, 360), row.leave - row.end);
            FxScreen.shake(1.1F, 20, at, 50);
            if (FxScreen.near(at, 40) > 0.2F) {
                FxScreen.impact(2, false);
                FxScreen.radialBlur(0.35F, 6);
            }
        }

        // -------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (row == null) return;
            float q = Math.max(0, age - 1 + partial);
            // 打つ順に小さい物から。寝た駒は、後の駒ほど下になる
            for (int i = 0; i < row.all.size(); i++) piece(d, row.all.get(i), q, i);
        }

        private void piece(FxDraw d, Koma k, float q, int i) {
            float land = q - k.rise();
            if (land < -3) return;
            boolean king = k.kind() == 7;
            float gone = endAge < 0 ? 0 : CoreCurve.in((q - endAge - 5 * RockMesh.hash(i * 3)) / 20F);
            if (gone >= 1) return;
            // 見えない指が真上から打つ。着いた後に、こつんと一度だけ沈む
            double y = land < 0 ? (land * land * 0.55 + -land * 0.35) * (1 + k.tall() * 0.16) : -0.05 * k.tall() * Math.exp(-land * 0.8) * Math.sin(land * 2);
            float lean = Narabi.lean(k, q), deg = lean * (king ? 87.5F : 74F), after = q - k.fall() - k.time();
            // 着いて一度はずむ
            if (after > 0) deg -= (king ? 3.2F : 4.5F) * Mth.sin(Math.min(1, after / 5F) * Mth.PI) * (after < 5 ? 1 : 0);
            if (king) deg += Narabi.teeter(q - (k.fall() - TEETER));
            float t = k.tall(), sway = land < 0 ? 0 : 2.2F * Mth.sin(land * 1.3F) * (float) Math.exp(-land * 0.35F);
            Vec3 p = k.at().add(0, y - 0.03 * t - gone * (0.30 + 0.25 * lean) * t, 0);
            shadow(d, k, q, land, lean, gone);
            d.at(p).litFrom(k.at().add(0, 1.4 + (1 - lean) * t * 0.6, 0)).face(k.to()).rotZ((RockMesh.hash(i * 7) - 0.5F) * 3 + sway).scale(t).move(0, 0, FOOT).rotX(deg).move(0, 0, -FOOT);
            for (FxStyle s : skin) s.erode(0.55F * gone);
            if (king && after >= 0) {
                // 王は、割れ目が開いたまま形をとどめる
                for (int g = 0; g < koma.size(); g++) {
                    float[] h = koma.heart[g];
                    float w = 0.05F * CoreCurve.out(after / 3F);
                    d.push().move(h[0] * w, (h[1] - 0.45F) * w, -0.02F * RockMesh.hash(g)).rotZ((RockMesh.hash(g * 3) - 0.5F) * 5 * CoreCurve.out(after / 3F));
                    koma.draw(d, skin, g, true);
                    d.pop();
                }
            } else koma.draw(d, skin);
            // 彫った字。表と裏の両方に
            FxStyle m = moji.frame(k.kind()).ramp(king ? SHU : SUMI).erode(gone);
            float my = 0.43F, mz = FOOT - 0.060F * my + 0.004F;
            d.push().move(0, my, -mz).rotX(3.4F).quad(m, 0.255F, 0.255F).pop();
            d.push().rotY(180).move(0, my, -mz).rotX(3.4F).quad(m, 0.255F, 0.255F).pop();
            if (land < 1.5F) {
                // 打ち下ろす風
                float a = CoreCurve.clamp((1.5F - land) / 2F);
                for (int s = -1; s <= 1; s += 2) {
                    int sg = s;
                    Vec3 r = new Vec3(-k.to().z, 0, k.to().x);
                    d.at(k.at().add(r.scale(sg * t * 0.40))).face(k.to()).cloth(streak.alpha(0.8F * a), 1, 4, (u, v, o) -> o.set((u - 0.5F) * 0.12F * t, (float) (y + t * (0.5F + 1.3F * v)), 0));
                }
            }
        }

        /** 倒れてくる先に落ちる影。大きい駒ほど濃い */
        private void shadow(FxDraw d, Koma k, float q, float land, float lean, float gone) {
            if (land < 0 || gone > 0) return;
            float len = k.tall() * (0.16F + 0.86F * CoreCurve.smooth(lean * 2.4F)), w = k.tall() * 0.40F, a = 0.34F + (k.kind() == 7 ? 0.22F : 0);
            Vec3 r = new Vec3(-k.to().z, 0, k.to().x);
            if (lean >= 0.97F) return;
            d.at(at).cloth(shade.alpha(a), 4, 8, (u, v, o) -> {
                double x = k.at().x + r.x * (u - 0.5) * 2.3 * w + k.to().x * (v * 1.15 - 0.08) * len, z = k.at().z + r.z * (u - 0.5) * 2.3 * w + k.to().z * (v * 1.15 - 0.08) * len;
                o.set((float) (x - at.x), (float) (near.height(x, z) - at.y) + 0.05F, (float) (z - at.z));
            });
        }
    }
}
