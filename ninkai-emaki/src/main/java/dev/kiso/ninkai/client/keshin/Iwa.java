package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 磐戸（土）: 左右の袖に浮く、石の門の半分ずつ。押し、打ち合わせ、閉じる */
final class Iwa extends Hashira {
    static final FxRamp TSUCHI = FxRamp.stops(0F, 0x241A12, 0.30F, 0x5A4630, 0.55F, 0x8E7650, 0.78F, 0xC4AA78, 1F, 0xF0DFB4);
    static final FxRamp TSUCHI_DEEP = FxRamp.stops(0F, 0x140E0A, 0.45F, 0x3A2C1E, 0.8F, 0x6A5638, 1F, 0x9C845A);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x5A3410, 0.35F, 0xC08428, 0.65F, 0xF4CC5C, 0.88F, 0xFFF2BC, 1F, 0xFFFFFF);
    private static final FxRamp KOKE = FxRamp.stops(0F, 0x1E2E12, 0.45F, 0x4C6A28, 0.8F, 0x86A048, 1F, 0xC8D68A);
    private static final SkyTone SKY = SkyTone.of(0x1C140E, 0x5E4630, 0xD8AC68).glow(0xFFE2A0, 0.75F).streak(0xE8C890, 0.25F).cloud(0.75F, 0x2A2018, 0xB89468).land(0xD8B47C, 0.36F, 0.22F);
    private static final Kage KAGE = Kage.of(0xF0DCA8, 0x1A110A, 0xB8641E, 2).flip(1);
    /** 門の半分。幅・高さ・厚みの半分 */
    static final float HW = 1.12F, HH = 2.25F, HT = 0.20F;
    private static final float[] FRONT = {4, 4, 504, 504}, REAR = {516, 4, 504, 504}, STONE = {8, 520, 490, 112}, IRON = {780, 530, 230, 90};
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();

    Iwa(Odori o) {
        super(o, TSUCHI, TSUCHI_DEEP, "noise");
        lamp = 0xFFD890;
        ink = 0x1A110A;
        paper = 0xE8D0A0;
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit(c.random.nextInt(3) == 0 ? "leaf_1" : "dust_kick").ramp(c.random.nextInt(3) == 0 ? KOKE : TSUCHI).matte().tumble().size(0.09F, 0.20F);
    }

    // ------------------------------------------------------------ 石の門

    /** 門の半分。合わせ目は +X の側、表は +Z。left なら鏡 */
    static void gate(Nui.Fude f, Matrix4f q, boolean left, float hw, float hh, float ht) {
        float e = left ? -1 : 1;
        Katachi.box(f, q, 0, 0, 0, hw, hh, ht, FRONT, REAR, STONE, left);
        // 欠けた外の縁に継いだ石と、鉄の帯・肘金
        Katachi.box(f, q, -e * hw * 1.03F, hh * 0.42F, -ht * 0.15F, hw * 0.10F, hh * 0.36F, ht * 0.86F, STONE, STONE, STONE, false);
        Katachi.box(f, q, -e * hw * 1.04F, -hh * 0.46F, ht * 0.05F, hw * 0.12F, hh * 0.28F, ht * 0.80F, STONE, STONE, STONE, false);
        for (int i = 0; i < 2; i++) Katachi.box(f, q, -e * hw * 0.30F, (i == 0 ? 0.68F : -0.68F) * hh, 0, hw * 0.74F, hh * 0.035F, ht * 1.16F, IRON, IRON, IRON, false);
        // 引き手の鉄の環
        for (int i = 0; i < 8; i++) {
            float a = i * Mth.TWO_PI / 8, r = hw * 0.15F;
            Katachi.box(f, q, e * hw * 0.62F + Mth.sin(a) * r, -hh * 0.10F + Mth.cos(a) * r, ht * 1.25F, hw * 0.045F, hw * 0.045F, ht * 0.16F, IRON, IRON, IRON, false);
        }
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        for (int s = 0; s < 2; s++) {
            o.now.propMatrix(s, m);
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            gate(f, m, s == 1, HW, HH, HT);
        }
    }

    // ------------------------------------------------------------ 立っている間

    /** 裾の下は、ゆっくり回る石の輪と砂の流れ */
    @Override
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        FxStyle sand = paint(true, 5, 1.4F, 0.012F).edge(0.20F, 0.35F).soft(0.35F).erode(0.18F + 0.8F * (1 - Math.min(1, p)));
        d.at(at).lathe(sand, 38, 7, (u, h, n) -> {
            n.set(rad * (1.30F - 0.62F * h + 0.05F * Mth.sin(u * Mth.TWO_PI * 6 + age * 0.05F)), 0.04F + (1.5F + flare) * h, 1, 0.70F - 0.35F * h);
            n.erode = 0.7F * h * h;
            n.du = h * 0.5F;
        });
        BlockState b = ground(at);
        FxStyle rock = FxStyle.block(b, BlockPos.containing(at)).lit(1).glow(0).bloom(0);
        for (int i = 0; i < 9; i++) {
            float a = i * Mth.TWO_PI / 9 + age * (i % 2 == 0 ? 0.021F : 0.016F), r = rad * (1.02F + 0.16F * (i % 3)), y = 0.35F + 0.45F * (i % 3) + 0.12F * Mth.sin(age * 0.06F + i * 2);
            Vec3 q = at.add(Mth.cos(a) * r, y * Math.min(1, p), Mth.sin(a) * r);
            d.at(q).litFrom(q.add(0, 0.8, 0)).crag(rock, 0.20F + 0.05F * (i % 3), 0.42F + 0.10F * (i % 2), 5, 0.1F, -0.08F, 31 + i * 7);
        }
    }

    private BlockState ground(Vec3 at) {
        BlockState s = FxDebris.below(Minecraft.getInstance().level, at);
        return s == null || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) ? Blocks.STONE.defaultBlockState() : s;
    }

    @Override
    void living(int age) {
        FxContext c = at(o.rootAt(1), UP);
        // 空の襟と袖口から、砂だけがさらさら落ちる
        if (age % 3 == 0) c.emit("item_scrap").ramp(TSUCHI).matte().at(age % 9 == 0 ? collar() : cuff(age / 3 % 2)).sphere(0.2F).speed(0.0F, 0.03F).gravity(0.02F).drag(0.98F).life(16, 30).size(0.03F, 0.06F).burst(2);
        if (age % 9 == 0) c.emit("dust_ring_side").ramp(TSUCHI).matte().at(o.rootAt(1).add(0, 0.3, 0)).ring(2.2F, 0.4F).orbit(UP, 2).speed(0.01F, 0.03F).drag(0.96F).life(24, 40).size(0.4F, 0.8F).alpha(0.5F, Curve.PUFF).burst(1);
    }

    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        // 閉じた門の合わせ目から漏れる日の光
        float g = o.guard();
        if (g < 0.4F || o.fallAge >= 0) return;
        now.propMatrix(0, m);
        m.transformPosition(HW, -HH, HT, v);
        m.transformPosition(HW, HH, HT, w);
        Vec3 a = r.add(v.x, v.y, v.z), b = r.add(w.x, w.y, w.z);
        d.beam(FxStyle.strip().ramp(KIN).glow(1).bloom(1), a, b, 0.10F * g * (0.8F + 0.2F * Mth.sin(age * 0.7F)));
        d.billboard(FxStyle.glow().ramp(KIN).heat(0.9F).bloom(0.5F).alpha(0.45F * g), a.add(b).scale(0.5), 2.6F, 0);
    }

    // ------------------------------------------------------------ 石の波

    /** 薙ぎ: 扉に押された地面が、弧になってめくれ上がり、端から崩れていく */
    @Override
    void sweep(int side) {
        Vec3 f = forward(), me = o.who.position(), l = new Vec3(f.z, 0, -f.x);
        FxContext c = at(me.add(f.scale(3)), f);
        FxGround g = c.ground(13);
        float yaw = o.yaw();
        FxStyle rock = FxStyle.block(ground(me), BlockPos.containing(me)).lit(1).glow(0).bloom(0);
        for (int row = 0; row < 3; row++) {
            int n = 9 + row * 2;
            float r = 4.2F + 1.9F * row;
            for (int i = 0; i < n; i++) {
                float u = i / (n - 1F), a = (yaw + side * (66 - 132 * u)) * Mth.DEG_TO_RAD, tall = (2.5F - 0.45F * row) * (0.45F + 0.75F * Mth.sin((0.10F + 0.85F * u) * Mth.PI)) * (0.8F + 0.4F * Enrai.hash(i * 7 + row * 31));
                double x = me.x - Mth.sin(a) * r, z = me.z + Mth.cos(a) * r;
                Vec3 p = new Vec3(x, g.height(x, z), z);
                int seed = i * 13 + row * 101;
                float lx = -Mth.sin(a) * 0.9F * tall * 0.5F, lz = Mth.cos(a) * 0.9F * tall * 0.5F;
                c.draw(row * 2 + (int) (u * 4), 26, (d, t, age) -> {
                    float up = CoreCurve.back(CoreCurve.clamp(age / 3F)), down = CoreCurve.in(CoreCurve.clamp((age - 13) / 13F));
                    if (up * (1 - down) < 0.03F) return;
                    d.at(p.add(0, -0.35 - tall * down, 0)).litFrom(p.add(0, 1.6, 0)).crag(rock, 0.55F + 0.22F * tall * 0.4F, (tall + 0.3F) * up, 6, lx, lz, seed);
                });
            }
        }
        c.after(2, () -> {
            c.debris(me.add(f.scale(5.5)).add(0, 0.4, 0), l.scale(side).add(f).add(0, 0.8, 0).normalize(), 34, 0.55F, 16, 0.26F);
            c.emit("dust_kick").ramp(c.dustRamp(me.add(f.scale(5)))).matte().at(me.add(f.scale(5.5)).add(0, 0.4, 0)).box(3.6F, 0.3F, 2).dir(l.scale(side).add(f).add(0, 0.4, 0).normalize(), 40).speed(0.2F, 0.6F).drag(0.88F).life(18, 34).size(0.9F, 1.9F).burst(24);
        });
        FxScreen.shake(0.45F, 9, me.add(f.scale(5)), 40);
        if (o.mine()) FxScreen.radialBlur(0.10F, 5);
    }

    /** 打ち下ろし: 二枚の扉が打ち合い、合わせ目から日の光。地は放射に割れ起きる */
    @Override
    void slam() {
        Vec3 f = forward(), me = o.who.position(), p = me.add(f.scale(5.5));
        FxContext c = at(p, f);
        FxGround g = c.ground(13);
        Vec3 hit = new Vec3(p.x, g.height(p.x, p.z), p.z);
        sound(hit, "otoshi", 1.6F, 1F);
        FxStyle rock = FxStyle.block(ground(hit), BlockPos.containing(hit)).lit(1).glow(0).bloom(0), beam = FxStyle.strip().ramp(KIN).glow(1).bloom(1);
        c.draw(8, (d, t, age) -> {
            d.beam(beam, hit.add(0, 0.2, 0), hit.add(0, 7.5, 0), 0.55F * (1 - t) * (1 - t));
            d.billboard(FxStyle.flare().ramp(KIN).glow(1).bloom(1).alpha(1 - t), hit.add(0, 3.6, 0), 5.5F * (0.6F + CoreCurve.out(t)), 12);
        });
        for (int ring = 0; ring < 3; ring++) {
            int n = 8 + ring * 4;
            float r = 1.7F + 1.9F * ring;
            for (int i = 0; i < n; i++) {
                float a = i * Mth.TWO_PI / n + ring * 0.4F, tall = (2.9F - 0.75F * ring) * (0.7F + 0.5F * Enrai.hash(i * 11 + ring * 57));
                double x = hit.x + Mth.cos(a) * r, z = hit.z + Mth.sin(a) * r;
                Vec3 q = new Vec3(x, g.height(x, z), z);
                int seed = i * 17 + ring * 211;
                float lx = Mth.cos(a) * tall * 0.75F, lz = Mth.sin(a) * tall * 0.75F;
                c.draw(ring * 2, 30, (d, t, age) -> {
                    float up = CoreCurve.back(CoreCurve.clamp(age / 3F)), down = CoreCurve.in(CoreCurve.clamp((age - 16) / 14F));
                    if (up * (1 - down) < 0.03F) return;
                    d.at(q.add(0, -0.35 - tall * down, 0)).litFrom(q.add(0, 1.6, 0)).crag(rock, 0.62F, (tall + 0.3F) * up, 6, lx, lz, seed);
                });
            }
        }
        quake(c, hit, 7);
        c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x120C08, 0.6F, 0x2A1E14, 0.9F, 0xA8742A, 1F, 0xF4CC5C)).glow(0.1F), hit.add(0, 0.02, 0), 7.5F, c.rand(0, 360), 200);
        FxScreen.shake(1.1F, 16, hit, 56);
        if (o.mine()) {
            FxScreen.flash(0xFFF0C8, 0.20F, 4);
            FxScreen.radialBlur(0.24F, 7);
        }
    }

    private void quake(FxContext c, Vec3 at, float wide) {
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 1.4, 0), wide * 1.2F, CoreCurve.out(t) * 0.9F, 0.18F, 0.8F * (1 - t)));
        c.emit("dust_ring_side").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.6, 0)).ring(wide * 0.3F, 0.8F).outward().speed(0.45F, 0.95F).drag(0.86F).life(22, 44).size(1.2F, 2.6F).burst(34);
        c.debris(at.add(0, 0.2, 0), UP, 80, 0.8F, 34, 0.32F);
        c.light(14, lamp, 2.6F, 12);
    }

    @Override
    void fall() {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 0.82F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.3F, 0.75F));
        for (int i = 0; i < 8; i++) c.after(i * 2, () -> c.emit("dust_kick").ramp(TSUCHI).matte().at(r.add(0, 3.6, 0)).box(1.4F, 3, 1.4F).speed(0.02F, 0.08F).gravity(0.012F).drag(0.96F).life(20, 40).size(0.5F, 1.1F).alpha(0.8F, Curve.PUFF).burst(6));
        c.debris(r.add(0, 4, 0), UP, 30, 0.25F, 26, 0.24F);
    }

    // ------------------------------------------------------------ 舞納め「地の戸閉て」

    @Override
    void osame(FxContext c) {
        Vec3 at = c.target, dir = c.dir;
        FxEngine.add(new Tojime(this, at, dir, at(at, dir).ground(18)));
        at(at, dir).after(56, () -> sound(at.add(0, 2, 0), "fumi", 2.0F, 1F));
        if (!stage(c, SKY, KAGE, "tojime")) return;
        CutList l = CutList.of(o.who, JutsuRank.S);
        l.cut(14).from(l.me(1.6, 0.8, 8.4)).to(l.me(0.6, 0.6, 9.2)).look(l.me(-3.0, 4.6, -1.0)).lookTo(l.me(-3.0, 5.6, -1.0)).roll(4, -1).fov(0.0F, 0.02F).wipe(Sakuga.Wipe.HARAI, 6, paper);
        // 地面が二枚の戸になって持ち上がる。戸の間から、光が天へ抜ける
        l.cut(17).from(CutList.at(rel(at, dir, 3, 1.4, -17))).to(CutList.at(rel(at, dir, 1, 2.6, -14.5))).look(CutList.at(rel(at, dir, 0, 3.6, 0))).lookTo(CutList.at(rel(at, dir, 0, 5.4, 0))).fov(0.08F, 0.12F).roll(-3, 2).free();
        // 戸の内から見上げる。空が細くなる
        l.cut(HIT - 32).from(CutList.at(rel(at, dir, 0.3, 1.0, -7.4))).to(CutList.at(rel(at, dir, 0, 0.9, -8.4))).look(CutList.at(rel(at, dir, 0, 9.5, 1))).lookTo(CutList.at(rel(at, dir, 0, 8.6, 1))).fov(0.26F, 0.32F).ease(CutList::linear).free();
        l.cut(24).from(CutList.at(rel(at, dir, 14, 2.6, -13))).to(CutList.at(rel(at, dir, 15, 1.4, -15))).look(CutList.at(rel(at, dir, 0, 3.4, 0))).lookTo(CutList.at(rel(at, dir, 0, 5.8, 0))).fov(0.10F, 0.18F).roll(4, 0).free().wipe(Sakuga.Wipe.SUMI, 5, ink);
        farewell(l, Sakuga.Wipe.KIRI);
        l.gaze(4, 8, () -> at.add(0, 2.5, 0), 0.7F).gaze(26, 9, () -> at.add(0, 6.5, 0), 0.7F, -3, 0).gaze(HIT, 3, () -> at.add(0, 1.5, 0), 0.9F, 0, 0.35F).gaze(56, 4, () -> at.add(0, 6, 0), 0.7F, 0, 0.25F).gaze(70, 9, () -> o.who.position().add(dir.scale(5)).add(0, 6.2, 0), 0.7F).gaze(84, 10, null, 0);
        l.play();
    }

    /** 的の地面そのものが、本のように開く二枚の大戸になる。立ち上がり、溜め、閉まり、その上を踏む */
    private static final class Tojime extends FxNode {
        private static final float W = 7.0F, D = 7.6F, T = 0.75F;
        private final Iwa k;
        private final Vec3 at, dir;
        private final FxGround ground;
        private final Matrix4f m = new Matrix4f();
        private final FxStyle light = FxStyle.tile("noise", "smoke").uvA(3, 1).scrollA(0.01F, -0.03F).uvB(2, 2).scrollB(-0.008F, -0.02F).ramp(KIN).glow(0.9F).bloom(0.6F).edge(0.05F, 0.4F).soft(0.4F);

        Tojime(Iwa k, Vec3 at, Vec3 dir, FxGround g) {
            super(KeshinLogic.MAI_TICKS + 20);
            this.k = k;
            this.at = at;
            this.dir = dir;
            ground = g;
        }

        /** 蝶番まわりの角度（0=地に伏せて、合わせ目が外 → 90 で立つ → 180 で反対へ伏せて蓋になる） */
        private static float swing(float t) {
            float up = CoreCurve.smooth((t - 12) / 14F) * 96, hold = 6 * Mth.sin(CoreCurve.clamp((t - 27) / 12F) * Mth.PI), shut = CoreCurve.clamp((t - 40) / 6F);
            float a = up + hold * -1 + (180 - 96) * shut * shut * shut;
            return t > HIT ? 180 - 7 * (float) Math.exp(-(t - HIT) * 0.4F) * Math.abs(Mth.sin((t - HIT) * 0.8F)) : a;
        }

        @Override
        protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
            float t = age + partial, sink = CoreCurve.in(CoreCurve.clamp((t - 88) / 22F));
            if (t < 6 || sink >= 1) return;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Nui.Fude f = Nui.fude(buffers, Keshin.IWATO, Nui.FAN, LevelRenderer.getLightColor(k.o.who.level(), BlockPos.containing(at.add(0, 5, 0))));
            f.inner = 0.6F;
            float a = swing(t) * Mth.DEG_TO_RAD, rise = CoreCurve.out(CoreCurve.clamp((t - 6) / 6F)), yaw = (float) Mth.atan2(dir.x, dir.z);
            float jolt = t > 56 && t < 64 ? 0.14F * Mth.sin(t * 2.5F) * (1 - (t - 56) / 8F) : t < 14 ? 0.05F * Mth.sin(t * 3) : 0, low = t > 56 ? 0.45F * CoreCurve.out(CoreCurve.clamp((t - 56) / 2F)) : 0;
            for (int s = 0; s < 2; s++) {
                float e = s == 0 ? 1 : -1;
                // 蝶番は、開いた口の外の縁。合わせ目は中央で出会う
                Vec3 h = rel(at, dir, e * W, 0, 0).subtract(cam);
                m.translation((float) h.x, (float) (h.y - T * (1 - rise) * 1.4F + jolt - low - sink * 3.2F), (float) h.z).rotateY(yaw + Mth.PI)
                    // 局所: +X は舞い手から見て右。蝶番から、外へ伏せた板を内へ回す。日輪の面は、閉じた時に上を向く
                    .rotateZ(e * a).translate(e * W / 2, 0, 0).rotateX(Mth.HALF_PI);
                Iwa.gate(f, m, s == 1, W / 2, D, T / 2);
            }
        }

        @Override
        protected void tick() {
            FxContext c = k.at(at, UP);
            FxGround g = ground;
            if (age == 8 || age == 12 || age == 16 || age == 20) {
                FxScreen.shake(0.35F, 6, at, 50);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 p = rel(at, dir, s * W, 0.3, 0);
                    c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p).box(2, 0.3F, 5).upward(40).speed(0.10F, 0.35F).drag(0.9F).life(20, 38).size(0.9F, 1.8F).burst(12);
                    c.debris(p, UP, 14, 0.45F, 12, 0.26F);
                }
            }
            if (age > 14 && age < 42 && age % 2 == 0) {
                c.emit("item_scrap").ramp(KIN).glow(0.6F).at(at.add(0, 0.2, 0)).box(5, 0.2F, 6).upward(8).speed(0.10F, 0.35F).drag(0.98F).life(20, 36).size(0.05F, 0.12F).burst(6);
                c.emit("item_scrap").ramp(TSUCHI).matte().at(at.add(0, 7 * Mth.sin(swing(age) * Mth.DEG_TO_RAD), 0)).box(6.6F, 0.6F, 6).speed(0, 0.04F).gravity(0.035F).life(16, 26).size(0.05F, 0.12F).burst(8);
            }
            if (age == HIT) {
                k.quake(k.at(at, dir), at.add(0, 0.6, 0), 11);
                FxScreen.shake(1.6F, 22, at, 80);
                FxScreen.flash(0xFFF2CC, c.mine() ? 0.32F : 0.15F, 4);
            }
            if (age == 56) {   // 踏み下ろし。合わせ目から光が割れて出る
                FxStyle rock = FxStyle.block(k.ground(at), BlockPos.containing(at)).lit(1).glow(0).bloom(0);
                for (int i = 0; i < 22; i++) {
                    float a = i * Mth.TWO_PI / 22, r = 9.2F + 1.4F * (i % 3), tall = 2.2F + 2.4F * Enrai.hash(i * 19);
                    double x = at.x + Mth.cos(a) * r, z = at.z + Mth.sin(a) * r;
                    Vec3 q = new Vec3(x, g.height(x, z), z);
                    float lx = Mth.cos(a) * tall * 0.6F, lz = Mth.sin(a) * tall * 0.6F;
                    int seed = 77 + i * 5;
                    c.draw(i % 3, 44, (d, t, age) -> {
                        float up = CoreCurve.back(CoreCurve.clamp(age / 3.5F)), down = CoreCurve.in(CoreCurve.clamp((age - 24) / 20F));
                        if (up * (1 - down) < 0.03F) return;
                        d.at(q.add(0, -0.4 - tall * down, 0)).litFrom(q.add(0, 2, 0)).crag(rock, 0.8F, (tall + 0.4F) * up, 6, lx, lz, seed);
                    });
                }
                k.quake(k.at(at, dir), at.add(0, 0.8, 0), 13);
                c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x120C08, 0.6F, 0x2A1E14, 0.9F, 0xA8742A, 1F, 0xF4CC5C)).glow(0.1F), at.add(0, 0.02, 0), 15, 20, 260);
                FxScreen.shake(1.3F, 18, at, 80);
                // 苔と若草が、割れ目から一斉に芽吹く
                for (int i = 0; i < 5; i++) c.after(6 + i * 3, () -> c.emit("leaf_" + (1 + c.random.nextInt(4))).ramp(KOKE).matte().tumble().at(at.add(0, 1.0, 0)).box(6, 0.2F, 7).upward(30).speed(0.06F, 0.2F).gravity(0.004F).drag(0.95F).life(30, 60).size(0.10F, 0.20F).burst(14));
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = swing(age) * Mth.DEG_TO_RAD, gap = age < HIT ? CoreCurve.smooth((age - 12) / 10F) * CoreCurve.clamp((180 - a * Mth.RAD_TO_DEG) / 60F) : 0;
            Vec3 r = rel(Vec3.ZERO, dir, 1, 0, 0);
            if (gap > 0.01F) {
                // 開いた口の底にたまった日の光が、壁になって立ちのぼる
                for (int q = 0; q < 3; q++) {
                    float x = (q - 1) * W * 0.55F, high = (9 + 3 * (q % 2)) * gap;
                    d.at(at.add(r.scale(x))).cloth(light.alpha(0.42F * gap), 14, 10, (u, v, n) -> {
                        float z = (u * 2 - 1) * D * 0.92F;
                        n.set((float) (dir.x * z) + (float) r.x * 0.5F * Mth.sin(u * 7 + age * 0.12F), high * v, (float) (dir.z * z) + (float) r.z * 0.5F * Mth.sin(u * 7 + age * 0.12F));
                        n.heat = 1.05F - 0.65F * v;
                        n.erode = Mth.clamp(v * v + 0.8F * Math.abs(u * 2 - 1) * v, 0, 1);
                    });
                }
                d.at(at.add(0, 0.10, 0)).cloth(light.alpha(gap), 10, 10, (u, v, n) -> {
                    float x = (u * 2 - 1) * W * 0.96F, z = (v * 2 - 1) * D * 0.96F;
                    n.set((float) (r.x * x + dir.x * z), 0, (float) (r.z * x + dir.z * z));
                    n.heat = 1.1F;
                });
                d.light(at.add(0, 2, 0), 16, 0xFFD890, 2.0F * gap);
            }
            // 閉じた合わせ目に残る光
            float seam = age > HIT ? (float) Math.exp(-(age - HIT) * 0.10F) + (age > 56 ? 1.6F * (float) Math.exp(-(age - 56) * 0.09F) : 0) : 0;
            if (seam > 0.03F) {
                Vec3 p = rel(at, dir, 0, 0.95, -D), q = rel(at, dir, 0, 0.95, D);
                d.beam(FxStyle.strip().ramp(KIN).glow(1).bloom(1), p, q, 0.28F * Math.min(1.4F, seam));
                float up = 5.5F * Math.min(1.5F, seam);
                d.at(at.add(0, 0.9, 0)).cloth(light.alpha(0.6F * Math.min(1, seam)), 16, 8, (u, v, n) -> {
                    float z = (u * 2 - 1) * D;
                    n.set((float) dir.x * z, up * v * (0.7F + 0.3F * Mth.sin(u * 23 + age * 0.4F)), (float) dir.z * z);
                    n.heat = 1.1F - 0.7F * v;
                    n.erode = v * v;
                });
            }
        }
    }
}
