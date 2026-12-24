package dev.kiso.ninkai.client.item.tool;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.EntityFx;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.item.tool.PaperBomb;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 爆符・煙玉・閃光玉の見た目 */
final class BombFx {
    /** 火薬の火。中心は白に近い黄、縁は煤けた赤 */
    private static final FxRamp KAYAKU = FxRamp.stops(0F, 0x1C0B08, 0.18F, 0x5A1408, 0.40F, 0xD43C0C, 0.62F, 0xFF8C1E, 0.82F, 0xFFD66A, 1F, 0xFFFBE6);
    private static final FxRamp ASH = FxRamp.stops(0F, 0x1A1514, 0.35F, 0x3A322E, 0.7F, 0x6E635A, 1F, 0xA6998A);
    private static final FxRamp FLASH = FxRamp.stops(0F, 0x8A5A1C, 0.3F, 0xF0B848, 0.6F, 0xFFEDB0, 1F, 0xFFFFFF);

    private BombFx() {}

    static void register() {
        FxRegistry.register("item/smoke/pop", BombFx::smokePop);
        FxRegistry.register("item/flash", BombFx::flash);
        FxRegistry.register("item/bakufu/burst", BombFx::burst);
        FxRegistry.registerEntity("item/smoke", (JutsuZone e) -> new Bank(e));
        FxRegistry.registerEntity("item/kemuridama", (JutsuProjectile e) -> new Ball(e, false));
        FxRegistry.registerEntity("item/hikaridama", (JutsuProjectile e) -> new Ball(e, true));
        FxRegistry.registerEntity("item/bakufu", (PaperBomb e) -> new Fuse(e));
    }

    /** 忍の煙がぼんと湧く。白く、輪郭の丸い塊 */
    static void poof(FxContext c, Vec3 at, float s) {
        c.emit("smoke_poof").ramp(ItemBrush.KEMURI).matte().soft(0.6F).at(at).sphere(0.42F * s).outward().speed(0.05F * s, 0.15F * s).drag(0.84F).lift(0.012F).life(18, 32).size(0.50F * s, 0.82F * s).sizeCurve(Curve.POP).rotation(-40, 40).core().burst(Math.round(6 + 5 * s));
        c.emit("smoke_billow").ramp(ItemBrush.KEMURI).matte().soft(0.6F).at(at.subtract(0, 0.5 * s, 0)).ring(0.45F * s, 0.3F).outward().speed(0.06F * s, 0.13F * s).drag(0.86F).life(20, 34).size(0.38F * s, 0.60F * s).rotation(-30, 30).burst(Math.round(5 * s));
    }

    // ------------------------------------------------------------ 煙玉

    /** 玉が割れる: 小さな火花と紙片、地を這って走る白い輪 */
    private static void smokePop(FxContext c) {
        Vec3 at = c.pos;
        FxStyle star = FxStyle.sprite("blast_flash").ramp(FLASH).glow(0.6F).bloom(0.6F).soft(0).bias(0.2F);
        c.draw(5, (d, t, age) -> d.billboard(star.frameAt(t), at.add(0, 0.25, 0), 0.7F, 15));
        poof(c, at.add(0, 0.8, 0), 1.7F);
        c.emit("smoke_billow").ramp(ItemBrush.KEMURI).matte().soft(1).at(at.add(0, 0.4, 0)).ring(0.7F, 0.4F).outward().speed(0.30F, 0.48F).drag(0.87F).life(26, 42).size(0.9F, 1.4F).sizeCurve(Curve.of(0, 0.3F, 0.3F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.55F, 0.1F, 1, 1)).rotation(-40, 40).burst(16);
        ItemBrush.scraps(c, 0.035F, 0.07F).at(at.add(0, 0.2, 0)).upward(60).speed(0.12F, 0.30F).burst(9);
        ItemBrush.sparks(c, ItemBrush.STEEL).at(at.add(0, 0.15, 0)).upward(70).speed(0.10F, 0.28F).burst(8);
        c.decal(FxStyle.sprite("ink_blot").ramp(ItemBrush.SOOT).glow(0).bloom(0).lit(0.8F).alpha(0.6F).frameAt(0.7F), at, 0.7F, c.rand(0, 360), 240);
    }

    /** 投げた玉の導火線。火の粉をこぼし、煙の細い筋を引く。閃光玉は芯が白く瞬く */
    private static final class Ball extends BodyFx<JutsuProjectile> {
        private final boolean flash;
        private final FxStyle dot;

        Ball(JutsuProjectile e, boolean flash) {
            super(e);
            this.flash = flash;
            dot = FxStyle.glow().ramp(flash ? FLASH : KAYAKU).heat(1.1F).bloom(0.8F).soft(0).bias(0.1F);
        }

        @Override
        protected void update() {
            Vec3 at = e.position().add(0, 0.2, 0);
            ItemBrush.sparks(c, flash ? FLASH : KAYAKU).at(at).upward(60).speed(0.02F, 0.08F).life(4, 9).size(0.010F, 0.022F).burst(2);
            c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().at(at).upward(30).speed(0.004F, 0.014F).life(12, 20).size(0.06F, 0.12F).sizeCurve(Curve.of(0, 0.5F, 1, 1.6F)).alpha(0.5F, Curve.PUFF).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float beat = 0.6F + 0.4F * Mth.sin((age + partial) * (flash ? 2.6F : 1.5F));
            d.billboard(dot.alpha(beat), e.at(partial).add(0, 0.2, 0), (flash ? 0.16F : 0.11F) * beat, 0);
        }
    }

    /** 煙の溜まり。大きな塊を球の中に積み、塊ごとにゆっくり湧き返す。中に入った目の前だけ薄く空ける */
    private static final class Bank extends BodyFx<JutsuZone> {
        private static final int N = 58;
        private final float[] x = new float[N], y = new float[N], z = new float[N], size = new float[N], turn = new float[N], seed = new float[N];
        private final FxStyle puff = FxStyle.sprite("smoke_loop").ramp(ItemBrush.KEMURI).matte().soft(1.0F).edgeSoft(0.16F), top = FxStyle.sprite("smoke_poof_b").ramp(ItemBrush.KEMURI).matte().soft(1.0F).edgeSoft(0.12F);
        private FxGround ground;

        Bank(JutsuZone e) {
            super(e);
            for (int i = 0; i < N; i++) {
                // 裾に厚く、頂に丸く。黄金角で偏りなく散らす
                float a = i * 2.39996F, h = (float) Math.pow((i + 0.5F) / N, 1.35), r = (float) Math.sqrt(Math.max(0, 1 - h * h)) * (0.35F + 0.65F * (float) Math.sqrt(Mth.frac(i * 0.618F + 0.13F)));
                x[i] = Mth.cos(a) * r;
                z[i] = Mth.sin(a) * r;
                y[i] = h;
                size[i] = 1.05F + 0.55F * c.random.nextFloat();
                turn[i] = c.rand(-50, 50);
                seed[i] = c.random.nextFloat() * 32;
            }
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            if (ground == null) ground = FxGround.around(c.level, at, 7);
            if (e.ending() || age % 4 != 0) return;
            // 縁からほどけて流れる細い煙
            double a = c.rand(0, 6.28F), r = e.radius() * 0.92;
            Vec3 p = new Vec3(at.x + Math.cos(a) * r, 0, at.z + Math.sin(a) * r);
            p = new Vec3(p.x, ground.height(p.x, p.z) + c.rand(0.2F, 1.4F), p.z);
            c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().soft(1).at(p).dir(new Vec3(Math.cos(a), 0.25, Math.sin(a)), 25).speed(0.02F, 0.05F).drag(0.97F).life(30, 48).size(0.6F, 1.0F).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).alpha(0.45F, Curve.PUFF).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (ground == null) return;
            float a = age + partial, r = e.radius(partial), end = e.fade(partial), grow = CoreCurve.out(a / 9F);
            Vec3 at = e.at(partial), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double base = ground.height(at.x, at.z), ex = eye.x - at.x, ey = eye.y - base - 1, ez = eye.z - at.z;
            // 目が煙の中にあるほど全体を薄く。外からは向こうが見えない
            float inside = CoreCurve.smooth((float) (1.15 - Math.sqrt(ex * ex + ey * ey + ez * ez) / (r * 0.95)) * 2.2F);
            for (int i = 0; i < N; i++) {
                float drift = a * 0.0035F * (1 - 0.5F * y[i]), sx = x[i] * Mth.cos(drift) - z[i] * Mth.sin(drift), sz = x[i] * Mth.sin(drift) + z[i] * Mth.cos(drift), s = size[i] * grow * (1 + 0.06F * Mth.sin(a * 0.07F + seed[i]));
                double px = at.x + sx * r * 0.80, pz = at.z + sz * r * 0.80, py = ground.height(px, pz) + 0.35 + y[i] * r * 0.78 * grow + 0.10 * Mth.sin(a * 0.05F + seed[i] * 2);
                Vec3 p = new Vec3(px, py, pz);
                double near = eye.distanceTo(p);
                float clear = Mth.clamp(1.2F - (float) (near - s * 0.45) / 1.5F, 0, 1), late = CoreCurve.smooth(end * 1.7F - 0.7F * (1 - y[i]) * Mth.frac(seed[i]));
                float gone = Math.max(Math.max(clear, late), 0.22F * inside);
                if (gone >= 0.99F) continue;
                // 上ほど明るく、裾は青みの影。塊どうしに明暗の差を付けて量感を出す
                float heat = 0.62F + 0.40F * y[i] + 0.10F * Mth.sin(seed[i]);
                FxStyle st = (i & 3) == 3 ? top.frame(9 + (seed[i] % 4)) : puff.frame((a * 0.22F + seed[i]) % 32);
                d.billboard(st.heat(heat).alpha(0.97F - 0.30F * inside).erode(gone), p, s * (1 + 0.35F * end), turn[i] + Mth.sin(a * 0.02F + seed[i]) * 7);
            }
        }
    }

    // ------------------------------------------------------------ 閃光玉

    /** 白い閃光。向いている者の目を灼き、影のような光条が一瞬だけ四方へ伸びる */
    private static void flash(FxContext c) {
        Vec3 at = c.pos;
        FxStyle core = FxStyle.disc().ramp(FLASH).heat(1.6F).glow(0.6F).bloom(1.2F).soft(0).bias(0.3F), star = FxStyle.sprite("blast_flash").ramp(FLASH).heat(1.1F).glow(0.55F).bloom(1.0F).soft(0).bias(0.35F);
        FxStyle rays = FxStyle.spokes(17, 0.10F, 0.75F).ramp(FLASH).heat(0.9F).glow(0.65F).bloom(0.7F).soft(0), ring = FxStyle.brushRing(0.88F, 0.07F).ramp(FLASH).heat(0.7F).glow(0.4F).bloom(0.5F).soft(0);
        float turn = c.rand(0, 360);
        c.draw(16, (d, t, age) -> {
            float on = 1 - CoreCurve.smooth((age - 3) / 8F);
            if (on > 0) {
                d.billboard(rays.turn(age * 0.05F).alpha(on), at, 4.6F * CoreCurve.out((age + 1) / 4F), turn);
                d.billboard(core.alpha(on), at, 0.72F * on, 0);
            }
            if (age < 8) d.billboard(star.frameAt(age / 8F), at, 2.3F, turn);
            d.billboard(ring.brush(1, 0).erode(CoreCurve.smooth(t * 1.2F - 0.1F)), at, 0.6F + 4.4F * CoreCurve.out(t), turn);
            d.light(at, 20, 0xFFF4D8, 6F * (1 - CoreCurve.smooth(t)));
        });
        ItemBrush.sparks(c, FLASH).at(at).outward().speed(0.18F, 0.55F).life(10, 24).burst(26);
        c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().soft(0.5F).at(at).sphere(0.3F).outward().speed(0.02F, 0.07F).life(24, 40).size(0.3F, 0.55F).sizeCurve(Curve.of(0, 0.4F, 1, 1.5F)).alpha(0.6F, Curve.PUFF).after(3).burst(6);
        double g = Targets.groundY(c.level, at.x, at.y, at.z, 0, 2);
        if (!Double.isNaN(g)) c.decal(FxStyle.sprite("ink_splash_2").ramp(ItemBrush.SOOT).glow(0).bloom(0).lit(0.8F).alpha(0.7F).frameAt(0.9F), new Vec3(at.x, g, at.z), 0.8F, turn, 160);
        // 見ていた目だけが灼かれる
        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 to = at.subtract(cam.getPosition());
        double far = to.length();
        if (far > 24 || mc.getCameraEntity() == null || c.level.clip(new ClipContext(cam.getPosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.getCameraEntity())).getType() == HitResult.Type.BLOCK) return;
        float look = (float) Mth.clamp(to.normalize().dot(new Vec3(cam.getLookVector())) * 1.4 - 0.2, 0.08, 1), power = look * (float) (1 - far / 30);
        FxScreen.flash(0xFFFBEE, power, 9);
        if (look > 0.5F) FxScreen.vignette(0xFFF6DC, 0.5F * power, 6, 26);
        FxScreen.shake(0.14F * power, 5);
    }

    // ------------------------------------------------------------ 爆符

    /** 火のついた札の縁から、火の粉と細い煙 */
    static void fuse(FxContext c, Vec3 at, int age) {
        ItemBrush.sparks(c, KAYAKU).at(at).upward(55).speed(0.02F, 0.09F).life(4, 10).size(0.010F, 0.022F).burst(2);
        if (age % 2 == 0) c.emit("smoke_steam").ramp(ItemBrush.KEMURI).matte().at(at).upward(12).speed(0.015F, 0.035F).life(14, 24).size(0.035F, 0.07F).sizeCurve(Curve.of(0, 0.4F, 1, 1.8F)).alpha(0.5F, Curve.PUFF).burst(1);
    }

    private static final class Fuse implements EntityFx.Instance {
        private final PaperBomb e;
        private final FxContext c;
        private final FxStyle dot = FxStyle.glow().ramp(KAYAKU).heat(1.1F).bloom(0.9F).soft(0).bias(0.1F);
        private int age;

        Fuse(PaperBomb e) {
            this.e = e;
            c = ToolFx.context(e, "item/bakufu");
        }

        /** 燃え際。札の下の端から上へ上がっていく */
        private Vec3 edge(float partial) {
            Vec3 at = e.host() == null ? e.getPosition(partial) : e.hostedPos(e.host().getPosition(partial), e.host() instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : e.host().getYRot());
            Vec3 n = e.normal(partial);
            return Math.abs(n.y) > 0.9 ? at.add(n.scale(0.06)) : at.add(n.scale(0.06)).add(0, -0.30 + 0.5 * e.burnt(partial), 0);
        }

        @Override
        public void tick() {
            age++;
            if (e.fuse() >= 0) fuse(c, edge(1), age);
            else if (!e.stuck() && age % 2 == 0) c.emit("wind_streak").ramp(FxRamp.WIND).glow(0.1F).at(e.position()).outward().speed(0.002F, 0.01F).life(5, 8).size(0.06F, 0.10F).alpha(0.4F, Curve.PUFF).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (e.fuse() < 0) return;
            float late = e.burnt(partial), beat = 0.6F + 0.4F * Mth.sin((age + partial) * (1.2F + 2.4F * late));
            Vec3 at = edge(partial);
            d.billboard(dot.alpha(0.5F + 0.5F * beat), at, 0.10F + 0.13F * late * beat, 0);
            d.light(at, 2.6F, 0xFF8A34, 0.5F + 0.8F * late * beat);
        }
    }

    /**
     * 題: 菊の火花。鋭い白の一閃 → 黒い縁を持つ火の菊が一息に開く → 花びらが煤になって崩れる → 焦げた紙片が燃えながら舞い、地に焼け跡が残る。
     */
    private static void burst(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos;
        double g = Targets.groundY(c.level, at.x, at.y, at.z, 1, 3);
        boolean low = !Double.isNaN(g);
        Vec3 foot = low ? new Vec3(at.x, g, at.z) : at;
        FxStyle crack = FxStyle.sprite("blast_flash").ramp(KAYAKU).heat(1.5F).glow(0.7F).bloom(1.1F).soft(0).bias(0.6F), spike = FxStyle.sprite("blast_spike").ramp(KAYAKU).glow(0.25F).bloom(0.6F).soft(0.2F).bias(0.3F);
        FxStyle outer = petal(0.95F), inner = petal(1.35F), soot = FxStyle.tile("smoke", "noise").uvA(1, 0.7F).calm(0.55F).ramp(ASH).matte().edge(0.10F, 0);
        FxStyle heart = FxStyle.disc().ramp(KAYAKU).heat(1.5F).glow(0.5F).bloom(1.0F).soft(0.2F), ray = FxStyle.strip().ramp(KAYAKU).heat(1.1F).glow(0.5F).bloom(0.7F).soft(0), rayInk = FxStyle.strip().ramp(KAYAKU).heat(0.12F).glow(0).bloom(0).soft(0);
        float turn = c.rand(0, 360), lean = c.rand(-14, 14);
        FxPath line = new FxPath();
        int rays = 15, seed = c.random.nextInt(9999);
        Vec3[] dir = new Vec3[rays];
        for (int i = 0; i < rays; i++) {
            double y = low ? 0.05 + 0.95 * c.random.nextDouble() : c.random.nextDouble() * 2 - 1, a = i * 2.39996 + c.rand(-0.2F, 0.2F), q = Math.sqrt(Math.max(0, 1 - y * y));
            dir[i] = new Vec3(Math.cos(a) * q, y, Math.sin(a) * q);
        }
        c.draw(20, (d, t, age) -> {
            if (age < 3.5F) d.billboard(crack.frameAt(age / 4F), at, 2.1F * s, turn);
            if (age < 5) d.billboard(heart.alpha(1 - age / 5F), at, 0.95F * s * CoreCurve.out((age + 1) / 3F), 0);
            float open = CoreCurve.out((age + 0.8F) / 4.5F), burn = CoreCurve.smooth((age - 4) / 9F), cool = 1 - 0.75F * CoreCurve.smooth((age - 2) / 9F);
            // 菊: 三重の花びら。外ほど寝て、内ほど立つ。遅れて同じ形の煤が残る
            if (burn < 1) {
                d.at(at).rotY(turn).rotX(lean);
                for (int k = 0; k < 3; k++) {
                    float len = (2.55F - 0.35F * k) * s * open, wide = (0.74F - 0.08F * k) * s;
                    d.push().rotY(k * 13).petals((k == 2 ? inner : outer).heat((k == 2 ? 1.35F : 1.0F) * cool).erode(Math.max(0.03F, burn)), 13 - 2 * k, 0.12F * s, len, wide, 14 + k * 28, -22 - 12 * k, 0.45F, 0.9F, 0.35F).pop();
                    if (!low) d.push().rotX(180).rotY(k * 13).petals(outer.heat(cool).erode(Math.max(0.03F, burn)), 11, 0.12F * s, len, wide, 8 + k * 27, -26, 0.45F, 0.9F, 0.35F).pop();
                }
            }
            if (age > 2.5F && age < 20) {
                float gone = CoreCurve.smooth((age - 8) / 12F);
                d.at(at).rotY(turn + 9).rotX(lean).petals(soot.erode(Math.max(0.15F, gone)), 11, 0.2F * s, (1.25F + 0.4F * t) * s, 0.60F * s, 34 + 22 * t, -30, 0.4F, 0.5F, 0.3F);
            }
            // 折れた火の筋が四方へ突き抜ける
            if (age < 9) for (int i = 0; i < rays; i++) {
                float k = CoreCurve.out(age / 6F), len = (2.3F + 1.3F * Mth.frac(i * 0.618F)) * s, tail = CoreCurve.smooth(age / 9F);
                Vec3 a = at.add(dir[i].scale(len * tail)), b = at.add(dir[i].scale(len * k));
                float w = 0.060F * s * (1 - tail);
                line.clear();
                for (int j = 0; j <= 4; j++) line.add(a.lerp(b, j / 4.0), w * 1.7F * (1 - j / 4F));
                d.ribbon(rayInk, line);
                line.clear();
                for (int j = 0; j <= 4; j++) line.add(a.lerp(b, j / 4.0), w * (1 - j / 4F));
                d.ribbon(ray, line);
            }
            if (age < 8) d.warpRing(at, 4.2F * s, 0.15F + 0.10F * age, 0.12F, 0.7F * (1 - age / 8F));
            d.light(at, 13 * s, 0xFF9A3C, 5F * (1 - CoreCurve.smooth(t * 1.3F)));
        });
        FxStyle ball = FxStyle.sprite("blast_round").ramp(KAYAKU).glow(0.12F).bloom(0.5F).soft(0.5F);
        Vec3 heartAt = at.add(0, low ? 0.55 * s : 0, 0);
        // 火の玉の胴。黒く煮えながら昇る
        c.draw(24, (d, t, age) -> d.billboard(ball.frameAt(0.08F + 0.9F * t), heartAt.add(0, 0.9 * s * t, 0), 2.0F * s * (0.85F + 0.25F * CoreCurve.out(t)), turn * 0.1F));
        c.draw(16, (d, t, age) -> d.billboard(spike.frameAt(0.06F + 0.9F * t), heartAt, 2.7F * s * (0.9F + 0.2F * t), turn + 30));
        // 黒煙は冷えながら昇って崩れる
        c.emit("smoke_ash").ramp(ASH).matte().soft(0.8F).at(at).sphere(0.5F * s).outward().speed(0.05F * s, 0.13F * s).lift(0.05F).drag(0.90F).gravity(-0.0015F).life(30, 52).size(0.55F * s, 1.0F * s).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.5F)).rotation(-40, 40).after(3).burst(9);
        c.emit(FxStyle.spark()).ramp(KAYAKU).glow(1).bloom(0.9F).at(at).outward().speed(0.25F * s, 0.75F * s).drag(0.92F).gravity(0.022F).bounce(0.4F).life(12, 28).size(0.022F, 0.048F).sizeCurve(Curve.SHRINK).streak(1.3F).core().burst(26);
        // 燃え残りの札
        ItemBrush.scraps(c, 0.055F, 0.12F).at(heartAt).sphere(0.3F).outward().speed(0.08F * s, 0.24F * s).lift(0.09F).life(44, 90).burst(26);
        c.emit("fire_ember").ramp(KAYAKU).glow(0.7F).bloom(0.6F).at(at).sphere(0.8F * s).upward(40).speed(0.03F, 0.10F).gravity(-0.001F).turbulence(0.014F, 0.8F).life(24, 50).size(0.02F, 0.045F).after(2).burst(14);
        if (low) {
            FxGround ground = c.ground(5);
            FxRamp dust = c.dustRamp(foot);
            FxStyle ring = FxStyle.tile("smoke", "noise").uvA(8, 1).scrollA(0, 0.05F).ramp(dust).heat(0.8F).matte().calm(0.45F).edge(0, 0.35F).soft(0.5F);
            c.draw(16, (d, t, age) -> {
                float r = 0.5F + 3.6F * s * CoreCurve.out(t);
                d.groundRing(ring.erode(0.1F + 0.9F * t * t), foot, Math.max(0.1F, r - 0.9F * s), r, 0.55F * s * (1 - t * 0.6F), ground);
            });
            c.emit("dust_kick").ramp(dust).matte().soft(0.6F).at(foot.add(0, 0.25, 0)).ring(0.9F * s, 0.4F).outward().speed(0.12F * s, 0.30F * s).drag(0.87F).life(20, 36).size(0.35F * s, 0.65F * s).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).alpha(0.85F, Curve.PUFF).burst(12);
            c.decal(FxStyle.sprite("ink_splash_3").ramp(ItemBrush.SOOT).glow(0).bloom(0).lit(0.8F).alpha(0.9F).frameAt(0.95F), foot, 2.5F * s, turn, 260);
            c.decal(FxStyle.sprite("rock_crack_3").ramp(ItemBrush.SOOT).glow(0).bloom(0).frameAt(0.95F), foot, 1.7F * s, turn + 40, 260);
            c.decal(FxStyle.tile("crack", "noise").uvA(0.8F, 0.8F).ramp(KAYAKU).heat(0.9F).glow(0.9F).bloom(0.6F).erode(0.30F), foot, 1.5F * s, turn, 34);
        }
        float near = FxScreen.near(at, 16);
        FxScreen.shake(0.55F * s * near, 9);
        if (near > 0.55F) {
            FxScreen.flash(0xFFE2B0, 0.35F * near * s, 4);
            FxScreen.chroma(0.35F * near, 5);
        }
    }

    private static FxStyle petal(float heat) {
        return ItemBrush.flame(KAYAKU, 1.1F, 0.6F, 0.07F).heat(heat).calm(0.6F).edge(0.07F, 0).glow(0.15F).bloom(0.5F).soft(0.2F);
    }
}
