package dev.kiso.ninkai.client.jutsu.doton;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.doton.Iwayoroi;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 土遁・岩鎧の見た目。
 * 題: 玄武。苔むした亀の甲を背負い、峰のような肩岩と鍬形の兜をつけた岩の武者。腰には注連縄と紙垂。
 * 流れ: 足元が割れ、荒岩が輪になって浮き上がる(2〜6) → 岩がひとつずつ割れて中から彫り上がった板が飛び出し、脛から兜へ次々に噛み合う(8〜23) → 注連縄が締まり、割れ目に黄土の光が走る(25) → 板は蝶番で吊られ、歩けば草摺と大袖が別々に揺れ、着地すれば全部が跳ねる → 撃たれるたび板が割れ落ち、また飛んできてはまる → 四方へ弾け飛ぶ。
 * 見せ場: 12枚の板が体のまわりに分解図のように浮いた1枚と、組み上がって背の甲羅を見せる1枚。
 */
final class IwayoroiFx {
    /** 地の底の黄土の光 */
    private static final FxRamp OCHRE = FxRamp.stops(0F, 0x1A0A02, 0.3F, 0x7A3A08, 0.55F, 0xE08A1E, 0.8F, 0xFFD36A, 1F, 0xFFF8DC);
    /** 噛み合った熱。白くは飛ばさず、熾火の橙で止める */
    private static final FxRamp VEIN = FxRamp.stops(0F, 0x1A0A02, 0.4F, 0x6A2E08, 0.7F, 0xC46A18, 0.9F, 0xF0A040, 1F, 0xFFC868);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** 彫刻1つ: どの骨に付き、どの部品をどの石で塗るか。dark/light はそれぞれの石で塗る部品のビット */
    private record Piece(String mesh, String bone, int dark, int light) {}

    /** 部位（Iwayoroi の番号）ごとの彫刻。眠っていた荒岩の半径、浮く向き（正面=0、右=90）と高さ */
    private record Plate(float rock, float side, float high, float far, Piece... pieces) {}

    private static final Plate[] PLATES = {
        new Plate(0.46F, 0, 2.75F, 0.35F, new Piece("kabuto", "head", 0b00010001, 0b10000000)),
        new Plate(0.56F, 18, 1.45F, 1.65F, new Piece("dou", "chest", 0b010, 0b100), new Piece("hara", "torso", 0, 0)),
        new Plate(0.72F, 180, 1.35F, 1.75F, new Piece("koura", "chest", 0x3FFF01, 0)),
        new Plate(0.54F, 78, 2.05F, 1.55F, new Piece("sode_r", "arm_r", 0b01000, 0)),
        new Plate(0.54F, -78, 2.05F, 1.55F, new Piece("sode_l", "arm_l", 0b01000, 0)),
        new Plate(0.34F, 52, 1.25F, 1.75F, new Piece("kote_r", "forearm_r", 0b01100, 0)),
        new Plate(0.34F, -52, 1.25F, 1.75F, new Piece("kote_l", "forearm_l", 0b01100, 0)),
        new Plate(0.48F, 142, 0.85F, 1.6F, new Piece("kusazuri", "hips", 0b001100, 0)),
        new Plate(0.36F, 110, 0.75F, 1.65F, new Piece("haidate_r", "leg_r", 0b10, 0)),
        new Plate(0.36F, -110, 0.75F, 1.65F, new Piece("haidate_l", "leg_l", 0b10, 0)),
        new Plate(0.36F, 30, 0.45F, 1.5F, new Piece("sune_r", "shin_r", 0b0100, 0)),
        new Plate(0.36F, -30, 0.45F, 1.5F, new Piece("sune_l", "shin_l", 0b0100, 0)),
    };
    /**
     * 板を吊る蝶番。bits=揺れる部品、(x,y,z)=支点(px)、(nx,nz)=外へ開く向き、give=骨の動きに置いていかれる割合、stiff=戻る速さ、max=開く限り（度）。
     * chain なら前の蝶番の先に付く（大袖の三段）。leg があれば、その太ももに押されて開く。
     */
    private record Hinge(int bits, float x, float y, float z, float nx, float nz, float give, float stiff, float max, boolean chain, @Nullable String leg) {
        Hinge(int bits, float x, float y, float z, float nx, float nz, float give, float stiff, float max) {
            this(bits, x, y, z, nx, nz, give, stiff, max, false, null);
        }
    }

    private static final Map<String, Hinge[]> HINGES = Map.ofEntries(
        Map.entry("sode_r", sode(1)), Map.entry("sode_l", sode(-1)),
        Map.entry("kusazuri", new Hinge[] {
            new Hinge(1, 2.15F, 0.5F, -2.6F, 0, -1, 0.9F, 0.80F, 62, false, "leg_r"), new Hinge(2, -2.15F, 0.5F, -2.6F, 0, -1, 0.9F, 0.80F, 62, false, "leg_l"),
            new Hinge(4, 4.4F, 0.5F, 0, 1, 0, 1.0F, 0.72F, 44, false, null), new Hinge(8, -4.4F, 0.5F, 0, -1, 0, 1.0F, 0.76F, 44, false, null),
            new Hinge(16, 2.2F, 0.5F, 2.7F, 0, 1, 0.9F, 0.84F, 62, false, "leg_r"), new Hinge(32, -2.2F, 0.5F, 2.7F, 0, 1, 0.9F, 0.84F, 62, false, "leg_l")}),
        Map.entry("haidate_r", new Hinge[] {new Hinge(1, 0.2F, -1.8F, -2.2F, 0, -1, 0.55F, 1.0F, 26), new Hinge(2, 2.3F, -1.9F, 0, 1, 0, 0.65F, 0.9F, 30)}),
        Map.entry("haidate_l", new Hinge[] {new Hinge(1, -0.2F, -1.8F, -2.2F, 0, -1, 0.55F, 1.0F, 26), new Hinge(2, -2.3F, -1.9F, 0, -1, 0, 0.65F, 0.9F, 30)}),
        Map.entry("sune_r", new Hinge[] {new Hinge(1, 0.1F, -0.2F, -2.4F, 0, -1, 0.40F, 1.25F, 18), new Hinge(2, 2.2F, -0.4F, 0.1F, 1, 0, 0.45F, 1.15F, 20)}),
        Map.entry("sune_l", new Hinge[] {new Hinge(1, -0.1F, -0.2F, -2.4F, 0, -1, 0.40F, 1.25F, 18), new Hinge(2, -2.2F, -0.4F, 0.1F, -1, 0, 0.45F, 1.15F, 20)}),
        Map.entry("dou", new Hinge[] {new Hinge(0b101, 0, 6, -2.6F, 0, -1, 0.35F, 1.05F, 12)}),
        Map.entry("koura", new Hinge[] {new Hinge(-1, 0, 6.6F, 2.0F, 0, 1, 0.45F, 0.70F, 15)}),
        Map.entry("kabuto", new Hinge[] {new Hinge(0b00111000, 0, 4.6F, 1.5F, 0, 1, 0.55F, 0.95F, 22)}));

    /** 大袖: 肩岩は小さく跳ね、三段の板が鎖のように遅れて付いてくる */
    private static Hinge[] sode(int k) {
        return new Hinge[] {new Hinge(0b00011, k * 1.0F, 1.6F, 0, k, 0, 0.22F, 1.2F, 12), new Hinge(0b00100, k * 3.0F, 2.0F, 0, k, 0, 0.75F, 0.80F, 46, true, null),
            new Hinge(0b01000, k * 4.0F, -0.5F, 0, k, 0, 0.45F, 0.74F, 34, true, null), new Hinge(0b10000, k * 4.5F, -2.9F, 0, k, 0, 0.45F, 0.70F, 34, true, null)};
    }

    /** 浮き始めてから飛び込むまで（はまる何tick前に動き出すか） */
    private static final float SLAM = 3.4F;
    /** 注連縄が締まるtick */
    private static final int TIE = Iwayoroi.READY + 1;

    /** いま鎧を着ている者 → 鎧。一人称の籠手が使う */
    private static final Map<Integer, Armor> WORN = new HashMap<>();

    private IwayoroiFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/iwayoroi/armor", (JutsuZone e) -> new Armor(e));
        FxRegistry.register("doton/iwayoroi/chip", IwayoroiFx::chip);
        FxRegistry.register("doton/iwayoroi/quake", IwayoroiFx::quake);
        FirstPerson.LAYERS.add(IwayoroiFx::arm);
    }

    /** 骨の座標（px）をそのまま描ける行列。無ければ false */
    private static boolean bone(Entity who, String bone, float partial, Matrix4f out) {
        return BoneSources.matrix(who, bone, partial, out);
    }

    private static BlockState dark(BlockState stone) {
        if (stone.is(Blocks.STONE) || stone.is(Blocks.COBBLESTONE)) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        if (stone.is(Blocks.DEEPSLATE)) return Blocks.BASALT.defaultBlockState();
        if (stone.is(Blocks.SANDSTONE)) return Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState();
        if (stone.is(Blocks.PACKED_ICE)) return Blocks.BLUE_ICE.defaultBlockState();
        return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    }

    // ------------------------------------------------------------ 揺れ

    /** 骨に吊られた板の揺れ。骨が回れば板は元の向きに残ろうとし、ばねで戻る。骨の速さが変われば振られ、落ちれば跳ね上がる */
    private static final class Sway {
        final Hinge[] hinges;
        final float[] out, outV, side, sideV;
        private final Quaternionf was = new Quaternionf(), now = new Quaternionf(), turn = new Quaternionf();
        private final Vector3f vel = new Vector3f(), dv = new Vector3f(), tmp = new Vector3f(), spin = new Vector3f();
        private Vec3 at;
        private float time = Float.NaN;

        Sway(Hinge[] h) {
            hinges = h;
            out = new float[h.length];
            outV = new float[h.length];
            side = new float[h.length];
            sideV = new float[h.length];
        }

        /** bone=いまの骨の行列（足元基準）、legs=太ももの向きを求める関数 */
        void step(Matrix4f bone, Vec3 feet, float a, java.util.function.Function<String, Vector3f> legs) {
            bone.getNormalizedRotation(now);
            Vec3 p = feet.add(bone.m30(), bone.m31(), bone.m32());
            float dt = a - time;
            if (!(dt >= 0 && dt < 6) || at == null || p.distanceToSqr(at) > 9) { // 初めて・飛んだ
                time = a;
                at = p;
                was.set(now);
                vel.zero();
                return;
            }
            if (dt < 1.0E-3F) return;
            time = a;
            // 前からの回り（骨の座標）
            was.conjugate(turn).mul(now);
            float w = Mth.clamp(turn.w, -1, 1), ang = 2 * (float) Math.acos(Math.abs(w)), sn = Mth.sqrt(Math.max(1.0E-8F, 1 - w * w));
            spin.set(turn.x, turn.y, turn.z).mul((w < 0 ? -1 : 1) * ang / sn);
            was.set(now);
            // 速さの変わり（骨の座標）。こまの揺らぎを均す
            float k = 1 - (float) Math.exp(-dt * 0.9F);
            dv.set((float) ((p.x - at.x) / dt), (float) ((p.y - at.y) / dt), (float) ((p.z - at.z) / dt)).sub(vel).mul(k);
            vel.add(dv);
            at = p;
            float hop = Math.max(0, dv.y);
            now.transformInverse(dv);
            now.transformInverse(tmp.set(0, -1, 0));
            float gx = tmp.x, gz = tmp.z;
            for (int i = 0; i < hinges.length; i++) {
                Hinge h = hinges[i];
                float max = h.max * Mth.DEG_TO_RAD, hang = Mth.clamp((gx * h.nx + gz * h.nz) * 0.75F * h.give, -0.05F, max), min = -0.04F;
                if (h.leg != null) {
                    Vector3f l = legs.apply(h.leg);
                    if (l != null) min = Math.max(min, Math.min(max, 0.85F * (float) Math.asin(Mth.clamp(l.x * h.nx + l.z * h.nz, -1, 1))));
                }
                out[i] -= (-h.nz * spin.x + h.nx * spin.z) * h.give;
                side[i] -= (h.nx * spin.x + h.nz * spin.z) * h.give * 0.6F;
                outV[i] += (-(dv.x * h.nx + dv.z * h.nz) * 2.6F + hop * 1.5F) * h.give;
                sideV[i] += (dv.x * h.nz - dv.z * h.nx) * 1.6F * h.give;
                int n = Math.max(1, Mth.ceil(dt / 0.25F));
                float s = dt / n, ks = h.stiff * h.stiff, c = 0.44F * h.stiff;
                for (int q = 0; q < n; q++) {
                    outV[i] += ((hang - out[i]) * ks - outV[i] * c) * s;
                    out[i] += outV[i] * s;
                    sideV[i] += (-side[i] * ks * 1.4F - sideV[i] * c * 1.3F) * s;
                    side[i] += sideV[i] * s;
                }
                if (out[i] < min) { // 体に当たって小さく跳ね返る
                    out[i] = min;
                    outV[i] = Math.abs(outV[i]) * 0.32F;
                }
                if (out[i] > max) {
                    out[i] = max;
                    outV[i] *= -0.2F;
                }
                side[i] = Mth.clamp(side[i], -0.30F, 0.30F);
            }
        }

        /** 蝶番 i の動きを行列に掛ける */
        void bend(Matrix4f m, int i) {
            Hinge h = hinges[i];
            m.translate(h.x, h.y, h.z).rotate(out[i], -h.nz, 0, h.nx).rotate(side[i], h.nx, 0, h.nz).translate(-h.x, -h.y, -h.z);
        }
    }

    // ------------------------------------------------------------ 鎧

    private static final class Armor extends BodyFx<JutsuZone> {
        final BlockState stone, deep;
        final FxStyle main, dark, light, moss, straw, paper, vein, soil, trail;
        final FxRamp dust, chip;
        final Vec3 birth;
        /** 部位ごと: はまる時刻（小数の age）と、飛び始め。負なら無い */
        final float[] lock = new float[Iwayoroi.COUNT], start = new float[Iwayoroi.COUNT];
        final Vec3[] root = new Vec3[Iwayoroi.COUNT];
        int mask = Iwayoroi.ALL;
        boolean over;
        float flare;
        private final Matrix4f m = new Matrix4f(), w = new Matrix4f(), g = new Matrix4f();
        private final Quaternionf q = new Quaternionf(), r = new Quaternionf();
        private final Vector3f v = new Vector3f();

        Armor(JutsuZone e) {
            super(e);
            Vec3 at = e.position();
            stone = IwayariFx.stone(c, at.add(0, 0.2, 0));
            deep = IwayoroiFx.dark(stone);
            main = RockMesh.skin(stone, at);
            dark = RockMesh.skin(deep, at);
            light = RockMesh.skin(Blocks.CALCITE.defaultBlockState(), at).tint(0xF2E2BE);
            moss = RockMesh.skin(Blocks.MOSS_BLOCK.defaultBlockState(), at);
            straw = RockMesh.skin(Blocks.HAY_BLOCK.defaultBlockState(), at);
            paper = RockMesh.skin(Blocks.SNOW_BLOCK.defaultBlockState(), at);
            vein = FxStyle.tile("crack", "noise").uvA(1.6F, 1.6F).uvB(0.8F, 0.8F).ramp(VEIN).heat(1.0F).glow(0.7F).bloom(0.45F).soft(0);
            dust = RockMesh.dust(c, at);
            soil = RockMesh.skin(RockMesh.soil(c, at.add(0, 0.2, 0)), at);
            trail = FxStyle.tile("smoke", "noise").uvA(2, 1).uvB(1.4F, 1).ramp(dust).matte().calm(0.4F).edge(0.10F, 0.35F).edgeSoft(0.14F).soft(0);
            chip = FxRamp.from(stone.getMapColor(c.level, BlockPos.containing(at)).col);
            birth = at;
            // 途中から見え始めた時は、もう組み上がっている
            float now = Math.max(0, e.age() - 1);
            for (int i = 0; i < Iwayoroi.COUNT; i++) {
                lock[i] = Iwayoroi.LOCK[i] - now;
                start[i] = 1.2F + 0.17F * (Iwayoroi.LOCK[i] - 8) - now;
                root[i] = at;
            }
            tie = TIE - now;
            if (now < 3) ground();
        }

        float tie;
        /** 彫刻ごとの揺れ */
        private final Map<String, Sway> sways = new HashMap<>();

        float now(float partial) {
            return age + partial;
        }

        /** 足元が割れて、板が抜け出す */
        private void ground() {
            FxGround g = c.ground(4);
            FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
            float yaw = c.rand(0, 360);
            c.draw(150, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 4F)).erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), birth, 2.4F, yaw, 1.4F));
            FxStyle glow = FxStyle.sprite("rock_crack_2").ramp(OCHRE).heat(1.1F).glow(1).bloom(0.8F);
            c.draw(24, (d, t, age) -> {
                d.decal(glow.frameAt(Math.min(0.99F, age / 4F)).erode(CoreCurve.smooth(t)), birth, 2.4F, yaw, 1.6F);
                d.light(birth.add(0, 0.6, 0), 4.5F, 0xFFA040, 0.9F * (1 - t));
            });
            FxStyle soil = RockMesh.skin(RockMesh.soil(c, birth.add(0, 0.2, 0)), birth);
            int seed = e.seed();
            c.draw(54, (d, t, age) -> {
                float lift = CoreCurve.back((age - 1) / 3.5F) * (1 - CoreCurve.in((age - 40) / 14F));
                if (lift > 0.02F) for (int i = 0; i < 11; i++) {
                    float h = RockMesh.hash(seed + i * 3), a = i * 32.7F + 16 * h, ring = 1.35F + 0.35F * h;
                    Vec3 p = birth.add(Mth.sin(a * Mth.DEG_TO_RAD) * ring, 0, Mth.cos(a * Mth.DEG_TO_RAD) * ring);
                    d.at(p.x, g.height(p.x, p.z) - 0.10, p.z).litFrom(p.add(0, 0.9, 0)).rotY(a).rotX(58 - 22 * lift + 14 * h).scale(0.50F + 0.2F * h, (0.28F + 0.30F * h) * lift, 0.7F);
                    RockMesh.of("ita_" + (1 + i % 3)).draw(d, soil);
                }
            });
            c.after(1, () -> {
                FxStyle wave = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(6, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
                c.draw(14, (d, t, age) -> {
                    float k = 0.7F + 2.8F * CoreCurve.out(t);
                    d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.9F), birth, k * 0.62F, k, 0.55F * (1 - t) + 0.06F, g);
                });
                c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(birth.add(0, 0.25, 0)).ring(1.7F, 0.3F).outward().speed(0.06F, 0.18F).lift(0.02F).drag(0.85F).life(16, 30).size(0.35F, 0.85F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(7);
                c.emit("rock_pebble").ramp(chip).matte().at(birth.add(0, 0.1, 0)).ring(1.4F, 0.5F).upward(16).speed(0.25F, 0.55F).gravity(0.04F).bounce(0.4F).life(20, 36).size(0.04F, 0.09F).playSpeed().randomStart().burst(18);
                c.debris(birth.add(0, 0.2, 0), UP, 0.9F, 0.36F, 9, 0.18F);
                FxScreen.shake(0.28F, 8, birth, 10);
            });
        }

        @Nullable
        Entity who() {
            Entity h = e.host();
            return h != null ? h : e.owner();
        }

        boolean worn(int i, float a) {
            return (mask >> i & 1) != 0 && a >= lock[i];
        }

        @Override
        protected void update() {
            Entity who = who();
            if (who == null) return;
            if (e.ending()) {
                if (!over) scatter(who, ((int) e.fxParam() & Iwayoroi.CAST_OFF) != 0);
                over = true;
                WORN.remove(who.getId(), this);
                return;
            }
            WORN.put(who.getId(), this);
            flare *= 0.86F;
            int now = (int) e.fxParam() & Iwayoroi.ALL;
            for (int i = 0; i < Iwayoroi.COUNT; i++) {
                boolean was = (mask >> i & 1) != 0, is = (now >> i & 1) != 0;
                if (was && !is) drop(who, i, 26, 0.085F, false);
                if (!was && is) { // 新しい板が足元から飛んでくる
                    start[i] = age;
                    lock[i] = age + 9;
                    root[i] = who.position();
                    c.emit("rock_pebble").ramp(chip).matte().at(who.position().add(0, 0.1, 0)).ring(1.2F, 0.4F).upward(20).speed(0.2F, 0.4F).gravity(0.045F).life(12, 22).size(0.03F, 0.07F).playSpeed().randomStart().burst(5);
                }
                if (is && age >= lock[i] && age - 1 < lock[i]) clack(who, i);
                float crack = lock[i] - (again(i) ? 3 : SLAM);
                if (is && age >= crack && age - 1 < crack) split(who, i);
            }
            mask = now;
            if (age == (int) tie + 1) tied(who);
            boolean fp = FxAnchor.firstPerson(who);
            // 隙間からこぼれる砂
            if (!fp && age > tie && age % 5 == 0) c.emit("sand_grain").ramp(dust).matte().at(BoneSources.pos(who, age % 2 == 0 ? "arm_r" : "chest", 1)).sphere(0.35F).speed(0, 0.02F).gravity(0.03F).life(12, 20).size(0.02F, 0.045F).burst(2);
        }

        /** 荒岩が割れて板が飛び出す */
        private void split(Entity who, int i) {
            Plate p = PLATES[i];
            float an = (who.getVisualRotationYInDegrees() + p.side) * Mth.DEG_TO_RAD;
            Vec3 at = who.position().add(-Mth.sin(an) * p.far, p.high, Mth.cos(an) * p.far);
            c.emit("rock_pebble").ramp(chip).matte().at(at).sphere(p.rock * 0.7F).outward().speed(0.07F, 0.20F).gravity(0.04F).bounce(0.4F).life(12, 24).size(0.03F, 0.075F).playSpeed().randomStart().burst(7);
            c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(at).sphere(p.rock * 0.5F).outward().speed(0.03F, 0.09F).drag(0.84F).life(9, 17).size(0.2F, 0.42F).rotation(-40, 40).burst(3);
        }

        /** はまった瞬間の土煙と火花 */
        private void clack(Entity who, int i) {
            Vec3 at = BoneSources.pos(who, PLATES[i].pieces[0].bone, 1);
            boolean fp = FxAnchor.firstPerson(who);
            flare = 1;
            if (!fp) {
                c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(at).sphere(0.32F).outward().speed(0.03F, 0.10F).drag(0.84F).life(8, 15).size(0.14F, 0.30F).rotation(-40, 40).burst(4);
                c.emit(FxStyle.spark()).ramp(OCHRE).glow(1).bloom(0.9F).at(at).sphere(0.3F).outward().speed(0.12F, 0.30F).gravity(0.02F).drag(0.92F).life(5, 11).size(0.012F, 0.028F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(7);
            }
            c.emit("rock_pebble").ramp(chip).matte().at(at).sphere(0.35F).outward().speed(0.06F, 0.18F).gravity(0.045F).bounce(0.4F).life(12, 24).size(0.02F, 0.05F).playSpeed().randomStart().burst(fp ? 2 : 4);
            if (fp) FxScreen.shake(0.10F, 3);
        }

        /** 注連縄が締まり、鎧の割れ目に光が走る */
        private void tied(Entity who) {
            Vec3 at = BoneSources.pos(who, "hips", 1);
            flare = 1.6F;
            FxGround g = c.with(who.position(), UP, 1).ground(4);
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
            Vec3 feet = who.position();
            c.draw(13, (d, t, age) -> {
                float k = 0.5F + 2.6F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.15F + 0.85F * t).alpha(0.85F), feet, k * 0.66F, k, 0.36F * (1 - t) + 0.05F, g);
                if (age < 8) d.warpRing(at, 3.4F, age / 8F, 0.22F, 0.8F * (1 - age / 8F));
            });
            c.emit(FxStyle.spark()).ramp(OCHRE).glow(1).bloom(0.9F).at(at).ring(0.45F, 0.1F).outward().speed(0.10F, 0.26F).lift(0.05F).gravity(0.015F).drag(0.93F).life(8, 16).size(0.012F, 0.03F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(12);
            FxScreen.shake(0.26F, 7, at, 10);
        }

        // -------------------------------------------------------- 描く

        /** 板 i を、いまの骨の行列 m（足元基準）から、飛んでくる途中の行列へ変える。@return はまり具合 0..1（1=着ている） */
        private float fly(Entity who, int i, float a, Vec3 feet, float partial) {
            float end = lock[i], begin = start[i];
            if (a >= end) return 1;
            Plate p = PLATES[i];
            boolean again = again(i);
            float yaw = (who instanceof net.minecraft.world.entity.LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : who.getYRot()) * Mth.DEG_TO_RAD;
            float an = yaw + (p.side + (again ? 0 : (a - 6) * 1.6F)) * Mth.DEG_TO_RAD, sx = -Mth.sin(an), sz = Mth.cos(an);
            float slam = again ? 3 : SLAM, rise = CoreCurve.back((a - begin) / (again ? 4 : 4.6F)), go = CoreCurve.in((a - (end - slam)) / slam);
            float bob = 0.05F * Mth.sin(a * 0.5F + i);
            // 浮く所（足元からの相対）
            float hx = sx * p.far, hy = p.high + bob, hz = sz * p.far;
            float gx = sx * (p.far * 0.8F + 0.35F) + (float) (root[i].x - feet.x), gy = -0.7F + (float) (root[i].y - feet.y), gz = sz * (p.far * 0.8F + 0.35F) + (float) (root[i].z - feet.z);
            float x = Mth.lerp(rise, gx, hx), y = Mth.lerp(rise, gy, hy), z = Mth.lerp(rise, gz, hz);
            m.getTranslation(v);
            float[] o = RockMesh.of(p.pieces[0].mesh).center(0);
            Vector3f mid = m.transformPosition(o[0] * 16, o[1] * 16, o[2] * 16, new Vector3f());
            // 骨の向きへ、回りながら近づく
            m.getNormalizedRotation(q);
            float spin = 1 - go, turn = (1 - Math.min(1, rise)) * 200 + 14 * Mth.sin(a * 0.35F + i * 2);
            r.rotationAxis(spin * turn * Mth.DEG_TO_RAD, 0.35F, 1, 0.2F * (i % 3 - 1)).mul(q);
            float k = 0.9375F / 16 * (1 + 0.75F * spin);
            x = Mth.lerp(go, x, mid.x);
            y = Mth.lerp(go, y, mid.y);
            z = Mth.lerp(go, z, mid.z);
            m.translation(x, y, z).rotate(r).scale(k).translate(-o[0] * 16, -o[1] * 16, -o[2] * 16);
            return go * 0.999F;
        }

        private boolean again(int i) {
            return lock[i] - start[i] < 9.5F && start[i] > 5;
        }

        /** 太ももの伸びる向きを、腰の骨の座標で */
        @Nullable
        private Vector3f thigh(Entity who, String leg, float partial) {
            Matrix4f l = new Matrix4f(), h = new Matrix4f();
            if (!bone(who, leg, partial, l) || !bone(who, "hips", partial, h)) return null;
            Vector3f v = l.transformDirection(new Vector3f(0, -1, 0)).normalize();
            return h.getNormalizedRotation(new Quaternionf()).transformInverse(v);
        }

        /** 彫刻のうち bits の部品だけを、石の色を分けて描く */
        private void piece(FxDraw d, Vec3 feet, Matrix4f local, RockMesh mesh, Piece p, int bits, float hot) {
            at(d, feet, local);
            for (int b = 0; b < mesh.size(); b++) if ((bits >> b & 1) != 0) {
                mesh.draw(d, (p.dark >> b & 1) != 0 ? dark : main, b);
                if ((p.light >> b & 1) != 0) mesh.draw(d, light.bias(0.02F), b);
            }
            if (hot <= 0.10F) return;
            d.matrix().scale(1.025F);
            vein.heat(0.55F + 0.5F * Math.min(1, hot)).erode(1 - 0.72F * Math.min(1, hot));
            for (int b = 0; b < mesh.size(); b++) if ((bits >> b & 1) != 0) mesh.draw(d, vein, b);
        }

        /** 地面から抜けた荒岩。土を振り落としながら浮き、割れて中の板を放つ */
        private void boulder(FxDraw d, Entity who, int i, float a, float crack, Vec3 feet, float partial, Matrix4f bone) {
            m.set(bone);
            fly(who, i, Math.min(a, crack - 0.01F), feet, partial);
            float[] o = RockMesh.of(PLATES[i].pieces[0].mesh).center(0);
            float tremble = a > crack - 2.5F && a < crack ? 0.05F * Mth.sin(a * 11 + i) : 0, big = PLATES[i].rock * 2 / (0.9375F * 1.75F) * (1 + Math.max(0, tremble));
            RockMesh rock = RockMesh.of("araiwa_" + (1 + i % 2));
            Vector3f from = m.transformPosition(o[0] * 16, o[1] * 16, o[2] * 16, new Vector3f());
            at(d, feet, m).move(o[0], o[1], o[2]).scale(big);
            if (a < crack) {
                rock.draw(d, i % 3 == 0 ? dark : main, soil, 0b10010000 >> i % 4);
                if (a > crack - 2.5F) { // 割れ目が光る
                    d.scale(1.02F);
                    rock.draw(d, vein.heat(0.9F).erode(0.55F));
                }
            } else {
                Quaternionf q = m.getNormalizedRotation(new Quaternionf());
                Vector3f down = q.transformInverse(new Vector3f(0, -1, 0));
                rock.shatter(d, i % 3 == 0 ? dark : main, a - crack, 11, Vec3.ZERO, 0.13F, new Vec3(down.x, down.y, down.z), e.seed() + i * 31);
                // 板が抜けた跡に残る土煙の筋
                float t = (a - crack) / 6;
                if (t < 1) {
                    m.set(bone);
                    fly(who, i, Math.min(a, lock[i]), feet, partial);
                    Vec3 s = feet.add(from.x, from.y, from.z);
                    Vector3f to = a >= lock[i] ? bone.transformPosition(o[0] * 16, o[1] * 16, o[2] * 16, new Vector3f()) : m.transformPosition(o[0] * 16, o[1] * 16, o[2] * 16, new Vector3f());
                    Vec3 w = feet.add(to.x, to.y, to.z);
                    if (s.distanceToSqr(w) > 0.02) d.beam(trail.erode(0.15F + 0.85F * t), s, w, PLATES[i].rock * 0.75F * (1 - 0.4F * t));
                }
            }
            m.set(bone);
        }

        private FxDraw at(FxDraw d, Vec3 feet, Matrix4f local) {
            d.at(feet).litFrom(feet.add(0, 1.2, 0));
            d.matrix().mul(local).scale(16);
            return d;
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity who = who();
            if (who == null || over || e.ending() || who.isInvisible()) return;
            float a = age + partial;
            Vec3 feet = who.getPosition(partial);
            boolean fp = FxAnchor.firstPerson(who);
            float breath = 0.5F + 0.5F * Mth.sin(a * 0.09F);
            for (int i = 0; i < Iwayoroi.COUNT; i++) {
                if ((mask >> i & 1) == 0 || a < start[i]) continue;
                for (int n = 0; n < PLATES[i].pieces.length; n++) {
                    Piece p = PLATES[i].pieces[n];
                    if (!bone(who, p.bone, partial, m)) continue;
                    // 割れるまでは荒岩のまま浮いている
                    float crack = lock[i] - (again(i) ? 3 : SLAM);
                    if (n == 0 && a < crack + 11 && !(fp && a > crack)) boulder(d, who, i, a, crack, feet, partial, new Matrix4f(m));
                    if (a < crack) continue;
                    float in = fly(who, i, a, feet, partial);
                    if (fp && in > 0.55F) break; // 自分の目の前に来た板は描かない（籠手は腕の側で描く）
                    float since = a - lock[i], pop = in < 1 ? 1 : 1 + 0.20F * (float) Math.exp(-since * 0.9F) * Mth.cos(since * 1.9F);
                    if (n > 0 && in < 1) m.translate(0, -7, 0); // 腹の板は胸板の下に並んで飛ぶ
                    if (pop != 1) m.scale(pop);
                    // 噛み合った熱で割れ目が光り、冷めていく
                    float hot = in < 1 ? 0.35F * in : Math.max(0.9F * (float) Math.exp(-since * 0.16F), Math.max(flare * 0.45F, i == Iwayoroi.KOURA && a > tie ? 0.10F + 0.14F * breath : 0));
                    RockMesh mesh = RockMesh.of(p.mesh);
                    Hinge[] hs = in >= 1 && !fp ? HINGES.get(p.mesh) : null;
                    int left = -1;
                    if (hs != null) {
                        Sway s = sways.computeIfAbsent(p.mesh, q -> new Sway(hs));
                        s.step(m, feet, a, leg -> thigh(who, leg, partial));
                        g.set(m);
                        for (int q = 0; q < hs.length; q++) {
                            if (!hs[q].chain) g.set(m);
                            s.bend(g, q);
                            piece(d, feet, g, mesh, p, hs[q].bits, hot);
                            left &= ~hs[q].bits;
                        }
                        if (i == Iwayoroi.KOURA) RockMesh.of("koke").draw(at(d, feet, g), moss);
                    }
                    if (left != 0) piece(d, feet, m, mesh, p, left, hot);
                }
                if (i == Iwayoroi.KABUTO && a >= lock[i] && !fp && bone(who, "head", partial, m)) eyes(d, feet, a);
            }
            if (!fp && a > tie - 5) belt(d, who, feet, a, partial);
            // 板が飛び込む筋
            if (flare > 0.3F && !fp) d.light(feet.add(0, 1.2, 0), 3.2F, 0xFFA848, 0.35F * Math.min(1, flare));
        }

        /** 眉庇の影の中で灯る目 */
        private void eyes(FxDraw d, Vec3 feet, float a) {
            float on = CoreCurve.smooth((a - lock[Iwayoroi.KABUTO]) / 5F) * (Mth.frac(a / 97) > 0.975F ? 0.1F : 1);
            FxStyle s = FxStyle.disc().ramp(OCHRE).heat(1.05F).glow(0.7F).bloom(0.9F).edgeSoft(0.25F).soft(0).alpha(on);
            for (int k = -1; k <= 1; k += 2) {
                d.at(feet);
                d.matrix().mul(m).translate(k * 2.0F, 3.75F, -4.75F).rotateZ(k * 0.20F).rotateY(Mth.PI);
                d.quad(s, 1.05F, 0.36F * on);
            }
        }

        /** 腰の注連縄と紙垂。輪が縮んで締まる */
        private void belt(FxDraw d, Entity who, Vec3 feet, float a, float partial) {
            if (!bone(who, "torso", partial, m)) return;
            float k = CoreCurve.clamp((a - (tie - 5)) / 5F), wide = a < tie ? Mth.lerp(CoreCurve.in(k), 2.6F, 1) : 1 + 0.10F * (float) Math.exp(-(a - tie) * 0.7F) * Mth.cos((a - tie) * 2.2F);
            w.set(m).rotateY((1 - k) * 4).scale(wide, 1, wide);
            RockMesh.of("nawa").draw(at(d, feet, w), straw.erode(0));
            if (a < tie) return;
            // 紙垂は動きに遅れてなびく
            Vec3 mv = who.getPosition(1).subtract(who.getPosition(0));
            float run = (float) Math.min(1, mv.horizontalDistance() * 3.2), open = CoreCurve.back((a - tie) / 6F);
            RockMesh s = RockMesh.of("shide");
            for (int i = 0; i < 4; i++) {
                float an = new float[] {-52, 52, 128, -128}[i] * Mth.DEG_TO_RAD;
                w.set(m).translate(Mth.sin(an) * 6.6F, -0.2F, -Mth.cos(an) * 5.8F).rotateY(-an * 0.75F).rotateX((0.10F + 0.07F * Mth.sin(a * 0.17F + i * 1.7F) + run * (i < 2 ? -0.25F : 0.7F))).rotateZ(0.08F * Mth.sin(a * 0.13F + i)).scale(1, open, 1);
                s.draw(at(d, feet, w), paper);
            }
        }

        // -------------------------------------------------------- 外れる

        /** 板 i が割れて落ちる。いまの骨の場所を起点に、部品ごとに飛ぶ */
        private void drop(Entity who, int i, int life, float burst, boolean off) {
            boolean fp = FxAnchor.firstPerson(who);
            Vec3 feet = who.position();
            for (Piece p : PLATES[i].pieces) {
                Matrix4f at = new Matrix4f();
                if (!bone(who, p.bone, 1, at)) continue;
                if (age < lock[i]) return;
                Matrix4f inv = new Matrix4f(at).invert();
                Vector3f down = inv.transformDirection(new Vector3f(0, -1, 0)).normalize(), out = inv.transformDirection(v.set(at.m30(), 0, at.m32())).normalize(new Vector3f());
                Vec3 dn = new Vec3(down.x, down.y, down.z), push = off ? new Vec3(out.x, out.y, out.z).scale(0.16).subtract(dn.scale(0.12)) : dn.scale(-0.05);
                int seed = e.seed() + i * 101;
                RockMesh mesh = RockMesh.of(p.mesh);
                FxStyle st = (p.dark & 1) != 0 ? dark : main;
                c.draw(life, (d, t, a) -> {
                    if (fp && a < 1.5F) return;
                    at(d, feet, at);
                    mesh.shatter(d, st, a, life, push, burst, dn, seed);
                });
            }
            if (!off && !fp) c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(BoneSources.pos(who, PLATES[i].pieces[0].bone, 1)).sphere(0.3F).speed(0.02F, 0.08F).drag(0.86F).life(10, 18).size(0.16F, 0.34F).rotation(-40, 40).burst(4);
        }

        /** 解く: 残りの板が四方へ弾け飛ぶ。倒れた時はその場に崩れ落ちる */
        private void scatter(Entity who, boolean off) {
            for (int i = 0; i < Iwayoroi.COUNT; i++) if ((mask >> i & 1) != 0) drop(who, i, off ? 26 : 34, off ? 0.16F : 0.03F, off);
            Vec3 mid = who.position().add(0, 1, 0), feet = who.position();
            boolean fp = FxAnchor.firstPerson(who);
            if (!off) {
                c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(feet.add(0, 0.4, 0)).ring(0.6F, 0.4F).outward().speed(0.03F, 0.10F).drag(0.87F).life(18, 32).size(0.4F, 0.8F).rotation(-40, 40).burst(5);
                return;
            }
            FxGround g = c.with(feet, UP, 1).ground(5);
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(10, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
            c.draw(15, (d, t, age) -> {
                float k = 0.7F + 3.6F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.9F), feet, k * 0.64F, k, 0.6F * (1 - t) + 0.06F, g);
                if (age < 8) d.warpRing(mid, 5, age / 8F, 0.22F, 1.3F * (1 - age / 8F));
                d.light(mid, 5, 0xFFB060, 1.1F * (1 - t));
            });
            c.emit(FxStyle.spark()).ramp(OCHRE).glow(1).bloom(0.9F).at(mid).sphere(0.5F).outward().speed(0.3F, 0.6F).gravity(0.02F).drag(0.92F).life(7, 14).size(0.015F, 0.035F).sizeCurve(Curve.SHRINK).streak(1.1F).burst(fp ? 8 : 20);
            c.emit("smoke_billow").ramp(dust).matte().soft(0.5F).at(mid).sphere(0.7F).outward().speed(0.10F, 0.26F).drag(0.84F).life(14, 28).size(0.4F, 0.9F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(fp ? 3 : 7);
            c.emit("rock_pebble").ramp(chip).matte().at(mid).sphere(0.6F).outward().speed(0.25F, 0.55F).gravity(0.04F).bounce(0.4F).life(20, 36).size(0.04F, 0.09F).playSpeed().randomStart().burst(16);
            FxScreen.shake(0.34F, 8, mid, 12);
        }

        @Override
        public void end() {
            WORN.values().remove(this);
        }
    }

    // ------------------------------------------------------------ 一人称の籠手

    private static void arm(LocalPlayer p, int hand, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
        Armor a = WORN.get(p.getId());
        if (a == null || a.over) return;
        int i = hand == 0 ? Iwayoroi.KOTE_R : Iwayoroi.KOTE_L;
        float age = a.now(partial), since = age - a.lock[i];
        if ((a.mask >> i & 1) == 0 || since < -2.6F) return;
        // 画面の外から腕へ滑り込んで噛み合う
        float in = CoreCurve.in((since + 2.6F) / 2.6F), pop = since < 0 ? 1 : 1 + 0.16F * (float) Math.exp(-since * 0.9F) * Mth.cos(since * 1.9F);
        BlockModelShaper sh = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        pose.pushPose();
        pose.translate((hand == 0 ? 9 : -9) * (1 - in), Rig.LOWER - 5 * (1 - in), 0);
        pose.scale(pop, 1, pop);
        RockMesh.of(hand == 0 ? "kote_r" : "kote_l").emit(pose.last(), out, sh.getParticleIcon(a.stone), sh.getParticleIcon(a.deep), 0b01100, 16, light);
        pose.popPose();
    }

    // ------------------------------------------------------------ 受け止める・着地

    /** 撃たれた所: 岩片と火花 */
    private static void chip(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        int i = Mth.clamp((int) c.param(0, 1), 0, Iwayoroi.COUNT - 1);
        boolean broke = c.param(1, 0) > 0, fp = FxAnchor.firstPerson(who);
        Vec3 dir = c.dir.lengthSqr() < 0.01 ? UP : c.dir.normalize(), at = BoneSources.pos(who, PLATES[i].pieces[0].bone, 1).add(dir.scale(0.35));
        if (fp) at = who.getEyePosition().add(dir.scale(0.7)).add(0, -0.55, 0);
        Armor a = WORN.get(who.getId());
        FxRamp stone = a != null ? a.chip : FxRamp.GREY, dust = RockMesh.dust(c, who.position());
        if (a != null) a.flare = Math.max(a.flare, broke ? 1.1F : 0.6F);
        Vec3 p = at;
        FxStyle star = FxStyle.tile("smoke", "noise").uvA(1, 0.7F).uvB(0.8F, 0.5F).ramp(FxRamp.stops(0F, 0x4A3826, 0.32F, 0x9A7C56, 0.62F, 0xE0C896, 0.86F, 0xFFF2D0, 1F, 0xFFFDF4)).calm(0.72F).matte().glow(0).soft(0);
        int seed = c.raw.seed();
        float size = broke ? 0.75F : 0.45F;
        if (!fp) c.draw(7, (d, t, age) -> {
            float open = CoreCurve.out(age / 2F);
            d.at(p).standOn(dir);
            for (int k = 0; k < 9; k++) {
                float l = size * (0.6F + 0.9F * RockMesh.hash(seed + k * 7)) * open;
                d.push().rotY(k * 40 + 20 * RockMesh.hash(seed + k)).move(0, 0, 0.12F + size * 0.5F * open).petal(star.heat(0.95F - 0.4F * t), l, l * 0.16F, 10 + 26 * RockMesh.hash(seed + k * 3), -10, 0.2F, 0.3F, CoreCurve.smooth((t - 0.15F) / 0.85F)).pop();
            }
            d.light(p, 2.6F, 0xFFC070, 0.7F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(OCHRE).glow(1).bloom(0.9F).at(p).dir(dir, 55).speed(0.18F, 0.42F).gravity(0.025F).drag(0.93F).life(6, 12).size(0.012F, 0.03F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(broke ? 14 : 7);
        c.emit("rock_pebble").ramp(stone).matte().at(p).sphere(0.15F).dir(dir.add(0, 0.4, 0), 50).speed(0.12F, 0.32F).gravity(0.045F).bounce(0.45F).life(18, 34).size(0.025F, 0.065F).playSpeed().randomStart().burst(broke ? 12 : 5);
        c.emit("smoke_poof_small").ramp(dust).matte().soft(0.2F).at(p).sphere(0.12F).dir(dir, 50).speed(0.03F, 0.12F).drag(0.85F).life(8, 16).size(0.12F, broke ? 0.34F : 0.22F).rotation(-40, 40).burst(broke ? 4 : 2);
        if (broke && a != null) FxDebris.burst(c.level, a.stone, p, dir.add(0, 0.3, 0), 0.8F, 0.24F, 4, 0.13F, c.random);
        FxScreen.shake(broke ? 0.22F : 0.12F, 5, p, 5);
    }

    /** 着地の震動: 地面の板が輪になって跳ね上がる */
    private static void quake(FxContext c) {
        float r = c.scale, k = c.param(0, 0);
        FxGround g = c.ground(r + 1.5F);
        FxRamp dust = RockMesh.dust(c, c.pos);
        FxStyle soil = RockMesh.skin(RockMesh.soil(c, c.pos.add(0, 0.2, 0)), c.pos), crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        float yaw = c.rand(0, 360);
        int seed = c.raw.seed(), rows = k > 0.3F ? 3 : 2;
        c.draw(90, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(CoreCurve.smooth((t - 0.65F) / 0.35F)), c.pos, r * 0.9F, yaw, 1.6F));
        c.draw(22, (d, t, age) -> {
            for (int row = 0; row < rows; row++) {
                float a = age - row * 1.6F, up = a <= 0 ? 0 : a < 3 ? CoreCurve.out(a / 3F) : 1 - CoreCurve.in((a - 3) / 9F);
                if (up < 0.03F) continue;
                float ring = 1.0F + (r - 1.2F) * (row + 0.4F) / rows;
                int n = Math.round(ring * 5.2F);
                for (int i = 0; i < n; i++) {
                    float h = RockMesh.hash(seed + i * 3 + row * 71), an = (i + 0.5F * h + row * 0.5F) * 360F / n, q = an * Mth.DEG_TO_RAD, rr = ring * (0.92F + 0.16F * h);
                    double x = c.pos.x + Mth.sin(q) * rr, z = c.pos.z + Mth.cos(q) * rr;
                    d.at(x, g.height(x, z) - 0.25 + 0.30 * up * (0.7 + 0.6 * h + k), z).litFrom(new Vec3(x, c.pos.y + 1, z)).rotY(an).rotX(74 - 34 * up).scale(0.52F, 0.34F + 0.14F * h, 0.75F);
                    RockMesh.of("ita_" + (1 + i % 3)).draw(d, soil);
                }
            }
        });
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(10, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(14, (d, t, age) -> {
            float q = 0.5F + r * 1.05F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.12F + 0.88F * t).alpha(0.85F), c.pos, q * 0.68F, q, (0.35F + 0.5F * k) * (1 - t) + 0.05F, g);
        });
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.1, 0)).ring(r * 0.6F, r * 0.35F).upward(14).speed(0.12F, 0.26F + 0.2F * k).gravity(0.045F).bounce(0.4F).life(14, 28).size(0.03F, 0.08F).playSpeed().randomStart().burst(10 + (int) (14 * k));
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.2, 0)).ring(r * 0.55F, 0.4F).outward().speed(0.05F, 0.15F).drag(0.85F).life(14, 26).size(0.3F, 0.6F + 0.5F * k).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(4 + (int) (5 * k));
        FxScreen.shake(0.22F + 0.4F * k, 6 + (int) (6 * k), c.pos, 10 + 8 * k);
    }
}
