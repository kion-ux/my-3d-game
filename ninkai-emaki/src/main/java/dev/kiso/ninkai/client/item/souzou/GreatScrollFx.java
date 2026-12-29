package dev.kiso.ninkai.client.item.souzou;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.item.souzou.GreatRite;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 大絵巻の儀の見た目。絵巻が頭上へ跳ね、三本の紙が忍を巻いて走る → 太鼓一打ごとに一つの系統が灯り、術の名が紙を離れて胸へ飛び込み、
 * 頭上の輪にその紋が据わる → 十五の紋が揃った真ん中へ、朱の大印「皆伝」が押される → 紙は巻き戻り、両手へ帰る。
 */
final class GreatScrollFx {
    /** 紙の上の墨: にじみ → 芯 */
    private static final FxRamp BOKU = FxRamp.stops(0F, 0x8A7454, 0.25F, 0x4A3C30, 0.55F, 0x1C1718, 1F, 0x0A090C);
    /** 名を離したあとに残る薄墨 */
    private static final FxRamp USUZUMI = FxRamp.stops(0F, 0xC4AC80, 0.4F, 0x8C7048, 1F, 0x5C452C);
    private static final FxRamp SHUIN = FxRamp.stops(0F, 0x5E0C0C, 0.28F, 0xA41C16, 0.60F, 0xDE4428, 0.86F, 0xFFE6BE, 1F, 0xFFF6E2);
    private static final SkyTone YOI = SkyTone.of(0x0C0A1C, 0x33203C, 0xC07A40).streak(0xF0C680, 0.55F).swirl(0.45F).glow(0xFFDFA2, 0.60F).cloud(0.55F, 0x120C1C, 0xE0A45C).land(0xF0C894, 0.34F, 0.30F).dim(0.34F);
    private static final int FLY = 13;
    private static final Map<LivingEntity, Rite> RITES = new WeakHashMap<>();

    private GreatScrollFx() {}

    static void register() {
        FxRegistry.register("souzou/kamae", GreatScrollFx::kamae);
        FxRegistry.register("souzou/banjutsu", c -> {
            if (c.entity() instanceof LivingEntity e) new Rite(c, e).begin();
        });
        FxRegistry.register("souzou/banjutsu_skip", c -> {
            Rite r = c.entity() instanceof LivingEntity e ? RITES.get(e) : null;
            if (r != null) r.skip();
        });
    }

    /** 儀の最中（絵巻は手に無い） */
    static boolean away(@Nullable Entity e) {
        Rite r = e instanceof LivingEntity l ? RITES.get(l) : null;
        return r != null && !r.over() && r.now < r.seal + GreatRite.CATCH;
    }

    /** 帰ってきた絵巻を両手で受けている */
    static boolean caught(LivingEntity e) {
        Rite r = RITES.get(e);
        return r != null && !r.over() && !away(e) && r.now < r.seal + GreatRite.CATCH + 7;
    }

    static boolean running(LivingEntity e) {
        Rite r = RITES.get(e);
        return r != null && !r.over() && !r.skipped && r.now > 3 && r.now < GreatRite.end(r.beats);
    }

    // ------------------------------------------------------------ 押し頂く

    private static void kamae(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        NamePaper.of(null);
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor at = c.bone("palms");
        // 地から金の粉が掌へ昇る
        c.emit("fire_ember").ramp(ItemBrush.KINTSUGI).glow(0.8F).bloom(0.7F).ring(1.5F, 0.5F).upward(12).speed(0.04F, 0.10F).orbit(5F).gravity(-0.004F).drag(0.96F).life(12, 22).size(0.018F, 0.04F).sizeCurve(Curve.SHRINK).rate(fp ? 2 : 4, 16);
        FxStyle halo = FxStyle.glow().ramp(ItemBrush.KINTSUGI).bloom(0.6F).soft(0);
        c.draw(18, (d, t, age) -> {
            if (!(e instanceof LivingEntity l) || !l.isUsingItem() && age < 15) return;
            float k = CoreCurve.in(age / 16F);
            Vec3 p = e.getPosition(d.partial()).add(0, e.getBbHeight() * 1.05, 0);
            d.light(p, 5, 0xFFD890, 1.6F * k);
            if (!fp) d.billboard(halo.alpha(0.34F * k), p, 1.3F, 0);
        });
    }

    // ------------------------------------------------------------ 儀

    /** 輪の置き方。y=足元からの高さ */
    private record Hoop(float y, float r, float tilt, float spin) {}

    private static final Hoop[] OUT = {new Hoop(0.42F, 2.95F, 5F, 1.15F), new Hoop(2.45F, 2.55F, 16F, -1.45F), new Hoop(3.80F, 2.80F, 8F, 1.30F)};
    /** 一人称では、目の高さを空けて上下に渡す */
    private static final Hoop[] IN = {new Hoop(0.30F, 2.75F, 4F, 1.0F), new Hoop(1.28F, 3.05F, 5F, -1.2F), new Hoop(3.35F, 2.75F, 9F, 1.1F)};
    /** 印の前に、紙が身へ締まる時の置き方。頭の上の空が開いて、大印が隠れない */
    private static final Hoop[] SHUT = {new Hoop(0.50F, 1.30F, 4F, 1.15F), new Hoop(1.22F, 1.42F, 9F, -1.45F), new Hoop(1.90F, 1.30F, 6F, 1.30F)};
    private static final float TALL = 1.04F;

    private static final class Rite {
        final FxContext c;
        final LivingEntity e;
        @Nullable final School only;
        final NamePaper paper;
        final int beats, seal;
        final Vec3 fore;
        final FxGround ground;
        /** 進み。飛ばすと印の瞬間へ跳ぶ */
        float now, jump;
        final double born = NkClock.now();
        boolean skipped;
        final FxStyle washi = FxStyle.texture(NamePaper.washi()).lit(0.30F).soft(0).solid(true);
        final FxModel[] rolls;
        final FxModel scroll = new FxModel("item/banjutsu_no_emaki");
        final FxStyle scrollSkin, rollSkin;
        final float[] heat;
        final FxStyle name = FxStyle.ghost(NamePaper.washi()).uvB(1.4F, 1.4F).soft(0), glint = FxStyle.glow().bloom(0.5F).soft(0).glow(1);

        Rite(FxContext c, LivingEntity e) {
            this.c = c;
            this.e = e;
            int s = (int) c.param(0, -1);
            only = s < 0 || s >= School.values().length ? null : School.values()[s];
            paper = NamePaper.of(only);
            beats = GreatRite.beats(only);
            seal = GreatRite.seal(beats);
            fore = Vec3.directionFromRotation(0, e.getYRot());
            ground = c.ground(12);
            rolls = new FxModel[paper.rings.size()];
            for (int i = 0; i < rolls.length; i++) rolls[i] = new FxModel("souzou/makijiku");
            rollSkin = rolls[0].plain().lit(0.55F).soft(0);
            scrollSkin = scroll.plain().lit(0.55F).soft(0);
            heat = new float[beats];
            GreatScrollView.run(scroll.body, 26F);
        }

        boolean fp() {
            return FxAnchor.firstPerson(e);
        }

        Vec3 feet(float partial) {
            return e.getPosition(partial);
        }

        Vec3 chest(float partial) {
            return fp() ? e.getEyePosition(partial).add(0, -0.62, 0).add(e.getViewVector(partial).multiply(1, 0, 1).normalize().scale(0.30)) : feet(partial).add(0, e.getBbHeight() * 0.74, 0);
        }

        /** 忍の向きを基準にした場所 */
        Vec3 spot(float partial, double up, double ahead) {
            return feet(partial).add(fore.scale(ahead)).add(0, up, 0);
        }

        School school(int beat) {
            return only != null ? only : School.OPEN.get(beat);
        }

        /** 儀の時を過ぎたか。{@link #now} は描いたコマでしか進まないので、コマの粗い画面でも必ず終わるように時計で測る */
        boolean over() {
            return NkClock.now() - born + jump > GreatRite.end(beats);
        }

        void begin() {
            RITES.put(e, this);
            boolean me = c.mine(), fp = fp();
            float[] last = {0};
            c.draw(GreatRite.end(beats) + 4, (d, t, age) -> {
                now = age + jump;
                if (now > GreatRite.end(beats) + 4) return;
                float a = last[0];
                last[0] = now;
                for (int i = 0; i < beats; i++) {
                    if (GreatRite.beat(i) > a && GreatRite.beat(i) <= now && !skipped) beat(i);
                    heat[i] = Math.max(0, 1 - Math.max(0, now - GreatRite.beat(i)) / 9F) * (now >= GreatRite.beat(i) ? 1 : 0);
                }
                if (seal > a && seal <= now) stamp();
                paint(d, now);
            });
            Vec3 at = c.pos;
            Stage.sky(at, 56, YOI, 9, Math.max(6, seal - 4), 18).glowAt(() -> spot(1, 6.2, -14));
            wind(0.7F);
            c.after(3, () -> wind(1F));
            // 紙の走る間、足元の草と塵が輪に沿って流される
            c.emit("dust_kick").ramp(c.dustRamp(at)).matte().ring(2.6F, 0.7F).tangent().speed(0.05F, 0.13F).lift(0.012F).drag(0.95F).life(14, 26).size(0.10F, 0.24F).alpha(0.40F, Curve.BELL).soft(0.4F).rate(3, seal);
            ItemBrush.scraps(c, 0.03F, 0.07F).ring(2.4F, 0.6F).upward(35).speed(0.03F, 0.12F).orbit(4F).gravity(-0.002F).rate(1, seal);
            if (!me || !(e instanceof LocalPlayer)) return;
            Stage.quiet(GreatRite.end(beats));
            cuts();
        }

        private void cuts() {
            CutList l = CutList.of(e, JutsuRank.S);
            // 足もとから煽る近い一枚 → 渦の中から、巡る紙と灯っていく紋を見上げる → 締まった紙の上へ大印が落ちるのを正面から
            int a = 15, b = Math.max(8, seal - a - 3);
            l.cut(a).from(l.me(1.0, 0.30, 2.0)).to(l.me(0.75, 0.42, 2.55)).look(l.me(0, 1.55, 0)).lookTo(l.me(0, 2.7, 0)).fov(0.06F, 0.16F).roll(-3, 0);
            l.cut(b).from(l.me(1.95, 0.42, 1.25)).to(l.me(-1.2, 0.30, 2.35)).look(l.me(0, 2.3, 0)).lookTo(l.me(0, 3.05, 0)).fov(0.18F, 0.30F).roll(7, -4);
            l.cut(3 + GreatRite.CATCH + 1).from(l.me(0.7, 0.45, 5.4)).to(l.me(0.4, 0.55, 6.1)).look(l.me(0, 4.1, 0)).lookTo(l.me(0, 3.8, 0)).fov(0.10F, 0.16F);
            l.out(8);
            l.gaze(1, 6, () -> spot(1, 3.3, 2.3), 0.85F, 0, 0);
            l.gaze(11, 8, () -> spot(1, 1.75, 5), 0.9F);
            l.gaze(seal - 5, 4, () -> spot(1, 2.05, 3), 0.95F, 0, 0.10F);
            l.gaze(seal + 8, 9, null, 0);
            l.play();
        }

        void skip() {
            if (skipped) return;
            skipped = true;
            if (now < seal - 0.5F) jump += seal - 0.5F - now;
        }

        /** 風が地を押す */
        private void wind(float k) {
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(3, 1).warp(0.4F).ramp(c.dustRamp(c.pos)).matte().edge(0, 0.4F).edgeSoft(0.6F).soft(0.5F);
            Vec3 at = feet(1);
            c.draw(16, (d, t, age) -> {
                float r = 1 + 8.5F * k * CoreCurve.out(t);
                d.groundRing(wave.alpha(0.55F * (1 - t)).erode(0.15F + 0.85F * t), at, r * 0.60F, r, 0.42F * (1 - t) + 0.05F, ground);
            });
            c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().ring(1.1F, 0.3F).outward().speed(0.18F * k, 0.42F * k).lift(0.02F).drag(0.86F).life(12, 24).size(0.16F, 0.38F).sizeCurve(Curve.POP).alpha(0.5F, Curve.BELL).soft(0.5F).burst((int) (20 * k));
        }

        // -------------------------------------------------------- 一打

        private void beat(int i) {
            School s = school(i);
            FxRamp fire = ItemBrush.fire(s);
            boolean fp = fp();
            NamePaper.Ring ring = paper.rings.get(only != null ? 0 : i / 5);
            NamePaper.Span span = ring.spans.get(only != null ? 0 : i % 5);
            // 一枚の紙の、その系統の続きから火花が立つ
            for (int k = 0; k < 5; k++) {
                float u = Mth.lerp((k + 0.5F) / 5F, span.u0(), span.u1());
                Vec3 p = point(only != null ? 0 : i / 5, face(u), 0.4F, now, 1, fp);
                if (p == null) continue;
                c.emit("fire_ember").ramp(fire).glow(0.8F).bloom(0.8F).at(p).sphere(0.22F).outward().speed(0.03F, 0.12F).attract(() -> chest(1), 0.030F, 0.4F).drag(0.93F).life(12, 20).size(0.022F, 0.05F).sizeCurve(Curve.SHRINK).burst(3);
            }
            // 照り返しは身だけに。紙まで届くと、外の面が沈んで灰色になり、縁が白く焼ける
            Stage.shine(() -> feet(1).add(fore.scale(0.6)).add(0, 1.4, 0), 2.1F, s.bright, fp ? 0.42F : 0.95F, 1, 2, 7);
            FxStyle pulse = FxStyle.brushRing(0.82F, 0.05F).ramp(fire).glow(0.25F).bloom(0.35F).heat(0.72F).soft(0.3F), core = FxStyle.glow().ramp(fire).bloom(0.6F).soft(0);
            // 名が胸へ届いた時の、身の内の灯り
            c.draw(9, 9, (d, t, age) -> {
                Vec3 at = chest(d.partial());
                d.light(at, 6, s.main, (fp() ? 0.7F : 1.1F) * (1 - t));
                if (fp()) return;
                d.billboard(core.alpha(0.45F * (1 - t)).heat(0.95F - 0.4F * t), at, 0.30F + 0.35F * CoreCurve.out(t), 0);
                if (i % 3 == 2) d.billboard(pulse.erode(t * t).alpha(0.8F), at, 0.35F + 0.75F * CoreCurve.out(t), i * 40);
            });
            if (c.mine()) FxScreen.shake(0.05F + 0.07F * i / beats, 3);
        }

        // -------------------------------------------------------- 皆伝

        private void stamp() {
            boolean fp = fp();
            Vec3 at = wheel(1, fp);
            float k = fp ? 0.40F : 1;
            if (c.mine()) {
                FxScreen.flash(0xFFE2B0, 0.30F, 4);
                FxScreen.shake(0.42F, 9);
                FxScreen.radialBlur(0.35F, 6);
            } else {
                FxScreen.shake(0.35F, 9, at, 24);
            }
            Stage.bloom(c, () -> wheel(1, fp()), 40, 0xFF9A60, 0.40F, 1, 5, 14);
            Stage.shine(() -> wheel(1, fp()), 10, 0xFF8A50, 0.55F, 1, 4, 14);
            wind(1.25F);
            FxStyle rays = FxStyle.spokes(26, 0.16F, 0.9F).ramp(ItemBrush.KINTSUGI).glow(0.9F).bloom(0.6F).soft(0).bias(-0.3F);
            FxStyle splat = FxStyle.sprite("ink_splash_3").ramp(ItemBrush.SHU).glow(0.05F).lit(0.4F).soft(0).bias(-0.05F);
            c.draw(20, (d, t, age) -> {
                Vec3 p = wheel(d.partial(), fp());
                if (age < 8) d.warpRing(p, 4.4F * k, age / 8F, 0.20F, 1.1F * (1 - age / 8F));
                d.billboard(rays.turn(age * 0.05F).alpha(0.55F * (1 - t) * (1 - t)), p, (1.8F + 2.2F * CoreCurve.out(age / 7F)) * k, 0);
                d.billboard(splat.frameAt(Math.min(0.99F, age / 9F)).erode(CoreCurve.in(t)), p, 2.2F * k, 20);
                d.light(p, 12, 0xFFB070, (fp() ? 1.5F : 3.0F) * (1 - t));
            });
            c.emit("ink_splash_1").ramp(ItemBrush.SHU).glow(0.05F).lit(0.4F).at(at).sphere(0.7F * k).outward().speed(0.10F * k, 0.34F * k).gravity(0.016F * k).drag(0.93F).life(12, 24).size(0.05F * k, 0.13F * k).pickFrame().burst(18);
            ItemBrush.sparks(c, ItemBrush.KINTSUGI).at(at).sphere(0.8F * k).outward().speed(0.12F * k, 0.42F * k).burst(26);
            // 金の粉が降りて、身に付く
            c.emit("fire_ember").ramp(ItemBrush.KINTSUGI).glow(0.85F).bloom(0.7F).at(at).sphere(1.5F * k).outward().speed(0.01F, 0.05F).gravity(0.0035F).drag(0.96F).turbulence(0.010F, 0.7F).life(22, 44).size(0.016F, 0.038F).sizeCurve(Curve.SHRINK).burst(fp ? 18 : 40);
            ItemBrush.scraps(c, 0.03F, 0.08F).at(feet(1).add(0, 2.4, 0)).ring(2.4F, 0.4F).outward().speed(0.02F, 0.10F).lift(0.03F).burst(16);
        }

        /** 紋の輪の真ん中。三人称は頭上、一人称は目の前 */
        Vec3 wheel(float partial, boolean fp) {
            return fp ? spot(partial, e.getEyeHeight() + 0.42, 2.15) : spot(partial, 5.95, -0.35);
        }

        // -------------------------------------------------------- 描く

        /** 紙の右端から測った u を、輪に巻いた順番へ（外の面） */
        private float face(float u) {
            return fp() ? 1 - u : u;
        }

        private float open(int k, float t) {
            return CoreCurve.out((t - 1 - 2.0F * k) / 11F) * (1 - CoreCurve.in((t - seal - 1 - 1.2F * k) / 11F));
        }

        /** 巻かれている度合い。1 で絵巻の所に縮む */
        private float pull(int k, float t) {
            return Math.max(1 - CoreCurve.smooth((t - 1 - 2.0F * k) / 11F), CoreCurve.smooth((t - seal - 1 - 1.2F * k) / 13F));
        }

        private Vec3 scrollAt(float partial, float t, boolean fp) {
            Vec3 hand = fp ? e.getEyePosition(partial).add(fore.scale(0.75)).add(0, -0.12, 0) : spot(partial, 2.35, 0.45);
            Vec3 palms = fp ? e.getEyePosition(partial).add(fore.scale(0.70)).add(0, -0.34, 0) : spot(partial, 1.45, 0.62);
            Vec3 top = fp ? spot(partial, e.getEyeHeight() + 1.55, 2.6) : spot(partial, 3.05, 0);
            float up = CoreCurve.out(t / 7F), down = CoreCurve.in((t - seal - 5) / (GreatRite.CATCH - 5F));
            Vec3 at = hand.lerp(top, up).lerp(palms, down);
            // 一人称では大印の前を横切らず、右の外を回って手へ下りる
            return fp ? at.add(new Vec3(-fore.z, 0, fore.x).scale(1.7 * Mth.sin(Mth.PI * down))) : at;
        }

        private Hoop hoop(int k, boolean fp, float t) {
            int i = only != null ? 1 : k;
            Hoop h = (fp ? IN : OUT)[i], to = SHUT[i];
            float g = fp ? 0 : CoreCurve.smooth((t - seal + 8.5F) / 7F);
            return g <= 0 ? h : new Hoop(Mth.lerp(g, h.y, to.y), Mth.lerp(g, h.r, to.r), Mth.lerp(g, h.tilt, to.tilt), h.spin);
        }

        private Quaternionf lean(Hoop h, int k, float t) {
            float turn = (k * 125F + t * 1.6F) * Mth.DEG_TO_RAD;
            return new Quaternionf().rotateY(turn).rotateX(h.tilt * Mth.DEG_TO_RAD).rotateY(-turn);
        }

        /** 輪の上の点。s=0..1 は巻き始めから、v=0 が上 1 が下。解けていない所は null */
        @Nullable
        private Vec3 point(int k, float s, float v, float t, float partial, boolean fp) {
            Hoop h = hoop(k, fp, t);
            float len = open(k, t);
            if (len < 0.01F || s > len) return null;
            Vector3f q = new Vector3f();
            Vec3 feet = feet(partial);
            shape(q, h, k, lean(h, k, t), s, v, t, len, pull(k, t), 0, scrollAt(partial, t, fp).subtract(feet));
            return feet.add(q.x, q.y, q.z);
        }

        private void shape(Vector3f out, Hoop h, int k, Quaternionf lean, float s, float v, float t, float len, float pull, float lift, Vec3 scroll) {
            float a = (k * 137F + h.spin * t + s * 356F) * Mth.DEG_TO_RAD, wave = 0.055F * Mth.sin(s * 25F + t * 0.42F + k * 2) + 0.03F * Mth.sin(s * 61F - t * 0.7F);
            float bulge = 0.03F * Mth.sin(s * 40F - t * 0.5F) * (v - 0.5F) * 2;
            float r = h.r * (1 - 0.72F * pull) + wave * 0.6F + bulge + lift;
            out.set(Mth.sin(a) * r, (0.5F - v) * TALL * (1 - 0.25F * pull) + wave, Mth.cos(a) * r);
            lean.transform(out);
            out.y += Mth.lerp(pull, h.y, (float) scroll.y);
            // 巻き始めは絵巻の口につながっている
            float w = pull * (1 - s / Math.max(len, 0.01F));
            w = w * w * (3 - 2 * w);
            if (w > 0) out.lerp(new Vector3f((float) scroll.x, (float) scroll.y + (0.5F - v) * TALL * 0.7F, (float) scroll.z), w);
        }

        private void paint(FxDraw d, float t) {
            boolean fp = fp();
            float partial = d.partial();
            Vec3 feet = feet(partial), scroll = scrollAt(partial, t, fp), from = scroll.subtract(feet);
            boolean text = paper.ready();
            for (int k = 0; k < paper.rings.size(); k++) ring(d, k, t, fp, feet, from, text);
            if (t < seal + GreatRite.CATCH) {
                float spin = t < 9 ? 540 * CoreCurve.out(t / 9F) : 540 + (t - 9) * 7F, land = CoreCurve.smooth((t - seal - 7) / 9F);
                float yaw = -e.getYRot() + 90 + (1 - land) * spin;
                d.at(scroll).rotY(yaw).rotX((1 - land) * (14 + 8 * Mth.sin(t * 0.3F)));
                scroll(d, fp);
            }
            if (text) names(d, t, fp);
            crests(d, t, fp);
        }

        private void scroll(FxDraw d, boolean fp) {
            scroll.draw(d, fp ? 0.72F : 0.9375F, scrollSkin);
        }

        private void ring(FxDraw d, int k, float t, boolean fp, Vec3 feet, Vec3 from, boolean text) {
            Hoop h = hoop(k, fp, t);
            float len = open(k, t), pull = pull(k, t);
            if (len < 0.012F) return;
            Quaternionf lean = lean(h, k, t);
            NamePaper.Ring r = paper.rings.get(k);
            float repeat = hoop(k, fp, 0).r * Mth.TWO_PI / (TALL * 4F);
            Vector3f q = new Vector3f();
            FxDraw o = d.at(feet);
            o.cloth(washi.window(0, 0, repeat * len, 1), Math.max(6, (int) (92 * len)), 3, (u, v, n) -> {
                shape(q, h, k, lean, u * len, v, t, len, pull, 0, from);
                n.set(q.x, q.y, q.z);
            });
            if (text) {
                float show = 1 - 0.75F * pull;
                for (int j = 0; j < r.spans.size(); j++) {
                    NamePaper.Span s = r.spans.get(j);
                    int b = only != null ? 0 : k * 5 + j;
                    float left = only != null ? 1 : b < beats ? CoreCurve.smooth((t - GreatRite.beat(b)) / 5F) : CoreCurve.smooth((t - GreatRite.beat(beats - 1) - 2) / 5F), hot = only != null || b >= beats ? 0 : heat[b];
                    if (only != null) left = CoreCurve.smooth((t - seal + 4) / 5F) * 0.9F;
                    FxRamp fire = ItemBrush.fire(s.school());
                    for (int side = 0; side < 2; side++) {
                        if (hot > 0.02F) write(o, q, h, k, lean, t, len, pull, from, r, s, side, 0.045F, name.ramp(fire).glow(0.75F).bloom(1F).lit(0).alpha(hot * show).heat(1.25F).bias(0.06F), 0, NamePaper.TEXT);
                        write(o, q, h, k, lean, t, len, pull, from, r, s, side, 0.022F, name.ramp(left > 0.5F ? USUZUMI : BOKU).glow(0).bloom(0).lit(0.55F).alpha(show * (left > 0.5F ? 0.92F : 1 - left)).heat(1).bias(0.04F), 0, NamePaper.TEXT);
                        write(o, q, h, k, lean, t, len, pull, from, r, s, side, 0.022F, name.ramp(hanko(s.school())).glow(0).bloom(0.1F).lit(0.45F).alpha(show).heat(1).bias(0.04F), NamePaper.SEAL, 1);
                    }
                }
            }
            // 走る紙の先の軸
            shape(q, h, k, lean, len, 0.5F, t, len, pull, 0.02F, from);
            d.at(feet.add(q.x, q.y, q.z)).rotY((k * 125F + t * 1.6F)).rotX(h.tilt).rotY(-(k * 125F + t * 1.6F)).rotY(len * h.r * 420F + t * 2);
            rolls[k].draw(d, 1.28F * TALL * (1 - 0.25F * pull), rollSkin);
        }

        /** 系統ひとつ分の字を、紙のどちらかの面へ置く */
        private void write(FxDraw o, Vector3f q, Hoop h, int k, Quaternionf lean, float t, float len, float pull, Vec3 from, NamePaper.Ring r, NamePaper.Span s, int side, float lift, FxStyle ink, float v0, float v1) {
            float a = side == 0 ? s.u0() : 1 - s.u1(), b = side == 0 ? s.u1() : 1 - s.u0();
            float end = Math.min(b, len);
            if (end - a < 0.004F) return;
            float cut = (end - a) / (b - a), up = side == 0 ? lift : -lift;
            if (side == 0) ink.window(s.u0(), v0, Mth.lerp(cut, s.u0(), s.u1()), v1);
            else ink.window(s.u1(), v0, Mth.lerp(cut, s.u1(), s.u0()), v1);
            ink.paper(r.texture);
            o.cloth(ink, Math.max(3, (int) (20 * cut)), 2, (u, v, n) -> {
                shape(q, h, k, lean, a + (end - a) * u, Mth.lerp(v, v0, v1), t, len, pull, up, from);
                n.set(q.x, q.y, q.z);
            });
        }

        /** 紙を離れて胸へ飛ぶ名 */
        private void names(FxDraw d, float t, boolean fp) {
            if (t > seal) return;
            Vec3 chest = chest(d.partial());
            for (int i = 0; i < beats; i++) {
                float k = t - GreatRite.beat(i);
                if (k < 0 || k > FLY + 5) continue;
                int ri = only != null ? 0 : i / 5;
                NamePaper.Ring r = paper.rings.get(ri);
                if (only != null) {
                    for (NamePaper.Span s : r.spans) if (i + 1 < s.columns().size()) fly(d, r, 0, s.columns().get(i + 1), t, k, fp, chest, i);
                    continue;
                }
                NamePaper.Span s = r.spans.get(i % 5);
                int n = s.columns().size();
                for (int j = 0; j < n; j++) fly(d, r, ri, s.columns().get(j), t, k - 0.34F * j, fp, chest, j);
                // 秘伝は最後の系統と一緒に
                if (i == beats - 1 && r.spans.size() > 5) {
                    int m = 0;
                    for (NamePaper.Column q : r.spans.get(5).columns()) fly(d, r, ri, q, t, k - 1.5F - 0.2F * m++, fp, chest, m);
                }
            }
        }

        private void fly(FxDraw d, NamePaper.Ring r, int ring, NamePaper.Column n, float t, float k, boolean fp, Vec3 chest, int seed) {
            if (k <= 0 || k >= FLY) return;
            float u = (n.u0() + n.u1()) / 2;
            Vec3 p0 = point(ring, fp ? 1 - u : u, 0.4F, t, d.partial(), fp);
            if (p0 == null) return;
            float x = k / FLY, go = x * x * (3 - 2 * x), arc = Mth.sin(Mth.PI * Math.min(1, x * 1.05F));
            Vec3 in = chest.subtract(p0), side = new Vec3(-in.z, 0, in.x).normalize();
            Vec3 p = p0.add(in.scale(go * go * 0.6 + go * 0.4)).add(side.scale(arc * (fp ? 0.35 : 0.95) * (ring == 1 ? -1 : 1))).add(0, arc * (fp ? 0.30 : 0.55 + 0.12 * (seed % 3)), 0);
            float grow = (1 + 0.95F * CoreCurve.out(x * 2.4F)) * (1 - 0.80F * CoreCurve.in((x - 0.45F) / 0.55F)) * (fp ? 0.62F : 1);
            Hoop h = hoop(ring, fp, 0);
            float w = (n.u1() - n.u0()) * h.r * Mth.PI * grow, tall = TALL * NamePaper.TEXT * 0.5F * grow;
            float fade = Math.min(1, k / 1.2F) * (1 - CoreCurve.in((x - 0.86F) / 0.14F));
            FxRamp fire = ItemBrush.fire(n.school());
            FxDraw o = d.at(p).faceCamera().rotZ((float) Math.sin(seed * 2.4) * 16F * arc);
            name.window(n.u0(), 0, n.u1(), NamePaper.TEXT).paper(r.texture);
            // 墨の太い影の上に、系統色の芯
            ItemBrush.plate(o, name.ramp(ItemBrush.SUMI).glow(0).bloom(0).lit(0).heat(1).alpha(0.85F * fade).bias(0.10F), w * 1.16F, tall * 1.05F);
            ItemBrush.plate(o, name.ramp(fire).glow(0.45F).bloom(0.9F).heat(0.92F).alpha(fade).bias(0.16F), w, tall);
        }

        /** 頭上の輪に据わっていく紋と、その真ん中の大印 */
        private void crests(FxDraw d, float t, boolean fp) {
            float leave = CoreCurve.in((t - seal - 9) / 10F);
            if (leave >= 1 || t < GreatRite.FIRST - 3) return;
            float k = fp ? 0.40F : 1, rad = 1.72F * k, turn = 4F * Mth.sin(t * 0.05F);
            Vec3 at = wheel(d.partial(), fp);
            FxDraw o = d.at(at).faceCamera();
            float done = Mth.clamp((t - GreatRite.FIRST + 1) / (GreatRite.beat(beats - 1) - GreatRite.FIRST + 2), 0, 1), hit = Math.max(0, 1 - Math.abs(t - seal) / 5F);
            ItemBrush.plate(o, veil.alpha(0.62F * Math.min(1, done * 4)).erode(leave), rad * 1.48F, rad * 1.48F);
            // 筆は紋と同じ所から回り、終わりは始めに重なって閉じる
            for (int s = 0; s < 2; s++) {
                float part = s == 0 ? Math.min(1, done * 1.12F) : Math.max(0, (done - 0.90F) * 10F * 0.14F);
                if (part <= 0.01F) continue;
                o.push().rotZ(180 - s * 2);
                ItemBrush.plate(o, wheelInk.brush(part, 0.25F).erode(leave), rad * 1.42F, rad * 1.42F);
                ItemBrush.plate(o, wheelGold.brush(part, 0.25F).erode(leave).heat(0.85F + 0.8F * hit), rad * 1.30F, rad * 1.30F);
                o.pop();
            }
            for (int i = 0; i < beats; i++) {
                float a = t - GreatRite.beat(i) - 1.5F;
                if (a <= 0) continue;
                float ang = (i / (float) beats * 360F + turn) * Mth.DEG_TO_RAD, land = CoreCurve.out(a / 3.2F), size = (0.30F + 0.55F * (1 - land)) * k * (beats > 12 ? 1 : 1.15F), hot = Math.max(0, 1 - Math.abs(a - 3) / 4F);
                FxRamp fire = ItemBrush.fire(school(i));
                o.push().move(Mth.sin(ang) * rad, Mth.cos(ang) * rad, 0.02);
                ItemBrush.plate(o, plate.ramp(ItemBrush.SUMI).alpha(0.9F * land).erode(leave), size * 1.02F, size * 1.02F);
                ItemBrush.plate(o, ItemBrush.mon(school(i), fire).glow(0.35F).bloom(0.5F + 0.8F * hot + 0.6F * hit).heat(0.85F + 0.7F * hot + 0.4F * hit).soft(0).alpha(land).erode(leave).bias(0.05F), size, size);
                o.pop();
            }
            float s = t - seal + 2.4F;
            if (s <= 0) return;
            float fall = CoreCurve.in(s / 2.4F), size = (2.9F - 1.75F * fall + 0.05F * hit * Mth.sin(t * 3)) * k;
            float go = CoreCurve.in((t - seal - 11) / 9F);
            ItemBrush.plate(o, kaiden.alpha(Math.min(1, 0.15F + fall)).erode(go).heat(1 + 0.25F * hit).glow(0.10F + 0.35F * hit).bloom(0.30F + 0.9F * hit).bias(0.12F), size, size);
        }

        final FxStyle veil = FxStyle.glow().ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0).heat(0.4F), wheelInk = FxStyle.brushRing(0.80F, 0.10F).ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0).bias(0.01F),
            wheelGold = FxStyle.brushRing(0.80F, 0.025F).ramp(ItemBrush.KINTSUGI).glow(0.5F).bloom(0.5F).soft(0).bias(0.02F), plate = FxStyle.disc().glow(0).bloom(0).soft(0).bias(0.03F),
            kaiden = FxStyle.ghost(NamePaper.kaiden()).ramp(SHUIN).uvB(1.6F, 1.6F).lit(0).soft(0);
    }

    private static final Map<School, FxRamp> HANKO = new java.util.EnumMap<>(School.class);

    /** 系統色の角印: 濃い地と、紙色に抜いた字 */
    private static FxRamp hanko(School s) {
        return HANKO.computeIfAbsent(s, k -> {
            int main = k == School.NINPO ? 0x9A8A6C : k.main;
            return FxRamp.stops(0F, FxRamp.mix(main, 0x100808, 0.55F), 0.36F, FxRamp.mix(main, 0x200C08, 0.18F), 0.62F, FxRamp.mix(main, 0xF6EAD0, 0.5F), 1F, 0xF6EAD0);
        });
    }
}
