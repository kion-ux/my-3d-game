package dev.kiso.ninkai.client.item.gaitou;

import dev.kiso.ninkai.client.cloth.ClothArt;
import dev.kiso.ninkai.client.cloth.ClothGrid;
import dev.kiso.ninkai.client.cloth.ClothOutfit;
import dev.kiso.ninkai.client.cloth.ClothSheet;
import dev.kiso.ninkai.client.cloth.ClothState;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 宵闇の外套の布。背の真ん中で割れた左右2枚で、ふだんは襞を畳んで垂れ、滑空では腕に沿って翼に開く。
 * 開いた形は「なりたい形」として渡すだけで、裾のはためき・遅れ・たわみは物理のまま残る。
 */
public final class GaitouCloth {
    static final int COLS = 4, ROWS = 7;
    private static final ResourceLocation MASK = NkId.of("textures/nk/wear/gaitou_glow.png");
    private static final Map<dev.kiso.ninkai.item.gaitou.GaitouColor, ResourceLocation> TEXTURES = new EnumMap<>(dev.kiso.ninkai.item.gaitou.GaitouColor.class);

    static {
        for (var c : dev.kiso.ninkai.item.gaitou.GaitouColor.values()) TEXTURES.put(c, NkId.of("textures/nk/wear/gaitou_" + c.id + ".png"));
    }

    /** {@link ClothState#mem} の使い道: 開き具合・その速さ・曲がりの傾き・引き起こし・前の向き・大きさ・加速の勢い */
    static final int OPEN = 0, OPEN_V = 1, BANK = 2, FLARE = 3, YAW = 4, SEEN = 5, GROW = 6, RUSH = 7;

    public static final ClothOutfit OUTFIT = new ClothOutfit("gaitou", TEXTURES.get(dev.kiso.ninkai.item.gaitou.GaitouColor.YOIYAMI), new Look(), GaitouCloth::shape,
        half(1), half(-1)).seam(2);

    private GaitouCloth() {}

    static ResourceLocation texture(LivingEntity e) {
        return TEXTURES.get(Gaitou.color(e));
    }

    static ResourceLocation glow(LivingEntity e) {
        return ClothArt.glow(MASK, Gaitou.glow(e));
    }

    private static ClothSheet half(int side) {
        float[][] pins = {{0.1F * side, 6.0F, 2.5F}, {2.1F * side, 6.35F, 2.95F}, {4.2F * side, 6.4F, 2.95F}, {6.3F * side, 6.1F, 2.3F}};
        return ClothSheet.of("chest", pins, ROWS, 24F).lengths(23F, 24.2F, 23.6F, 21F).flare(11.8F, 4.1F, 1.12F, 2.1F).fine(13)
            .uv(0.5F, 0F, 0.5F + 0.5F * side, 0.5F, 0.5F, 0.5F, 0.5F + 0.5F * side, 1F).thick(0.22F, 0.42F).phase(side > 0 ? 0F : 2.1F);
    }

    private static final class Look implements ClothOutfit.Look {
        @Override
        public ResourceLocation texture(LivingEntity e) {
            return GaitouCloth.texture(e);
        }

        @Nullable
        @Override
        public ResourceLocation glow(LivingEntity e) {
            return GaitouCloth.glow(e);
        }

        @Override
        public float glowing(LivingEntity e, ClothState s) {
            // 縁の光は、翼を開いた時と忍びの加速の時だけ。ふだんは布の色で見せる
            return Mth.clamp(Math.max(s.mem[OPEN], s.mem[RUSH]), 0F, 1F);
        }

        @Override
        public float pulse() {
            return 2.4F;
        }
    }

    // ------------------------------------------------------------ 翼の形

    private static final Matrix4f CHEST = new Matrix4f(), ARM = new Matrix4f(), FORE = new Matrix4f(), HAND = new Matrix4f();
    private static final Vector3f V = new Vector3f(), W = new Vector3f(), D = new Vector3f();
    /** 列ごとの広がる角度（背骨から外へ、度） */
    private static final float[] FAN = {5F, 29F, 55F};

    /** 開く・閉じるのばね、曲がりの傾き */
    static void feel(LivingEntity e, float[] m, float dt) {
        float want = NinjaStatus.of(e).move == MoveState.GLIDE ? 1F : 0F;
        if (dt <= 0F) {
            if (m[SEEN] == 0F) m[OPEN] = want;
            m[SEEN] = 1F;
            m[YAW] = e.yBodyRot;
            return;
        }
        int n = Math.max(1, Mth.ceil(dt / 0.01F));
        float h = dt / n, w = want > 0.5F ? 15F : 11F, z = want > 0.5F ? 0.55F : 0.95F;
        for (int i = 0; i < n; i++) {
            m[OPEN_V] += (w * w * (want - m[OPEN]) - 2F * z * w * m[OPEN_V]) * h;
            m[OPEN] += m[OPEN_V] * h;
        }
        if (want == 0F && Math.abs(m[OPEN]) < 0.004F && Math.abs(m[OPEN_V]) < 0.05F) m[OPEN] = m[OPEN_V] = 0F;
        float partial = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float bank = Glide.bank(e, partial), pitch = Glide.rise(e, partial);
        m[BANK] += (bank - m[BANK]) * (1F - (float) Math.exp(-dt * 9F));
        m[FLARE] += (pitch - m[FLARE]) * (1F - (float) Math.exp(-dt * 7F));
    }

    private static void shape(LivingEntity e, ClothState s, float dt) {
        feel(e, s.mem, dt);
        float open = s.mem[OPEN];
        // 動きが大きいほど布は大きく見える（絵の嘘）。立っていれば地に触れる丈、走れば三割、瞬身と疾駆では体の後ろに背丈ほど流れ、翼では五割ひろがる
        float flat = (float) Math.sqrt(s.vx() * s.vx() + s.vz() * s.vz()), rush = Mth.clamp((flat - 11.5F) / 4.5F, 0F, 1F) * (1F - Mth.clamp(open, 0F, 1F));
        s.mem[RUSH] += (rush - s.mem[RUSH]) * (1F - (float) Math.exp(-dt * (rush > s.mem[RUSH] ? 16F : 3.2F)));
        // 頭から落ちる時も、真上へ長く引かれる
        float stream = Math.max(s.mem[RUSH], Mth.clamp((Math.abs(s.vy()) - 13F) / 8F, 0F, 1F) * (1F - Mth.clamp(open, 0F, 1F)));
        float fast = Mth.clamp((s.speed() - 3.5F) / 9F, 0F, 1F), want = 1F + Math.max(0.34F * fast + 0.80F * stream, 0.50F * Mth.clamp(open, 0F, 1F));
        s.mem[GROW] = s.mem[GROW] == 0F ? want : s.mem[GROW] + (want - s.mem[GROW]) * (1F - (float) Math.exp(-dt * (want > s.mem[GROW] ? 12F : 4F)));
        for (int i = 0; i < 2; i++) {
            ClothGrid g = s.grids[i];
            grow(g, s.mem[GROW], 1F + (s.mem[GROW] - 1F) * (0.5F + 0.5F * Mth.clamp(open, 0F, 1F)));
            g.tempo = 1F - 0.42F * stream;
            g.behind = 1F - Mth.clamp(open * 2F, 0F, 1F);
            if (open <= 0.01F) {
                java.util.Arrays.fill(g.pull, 0F);
                continue;
            }
            int side = i == 0 ? 1 : -1;
            if (!s.bone("chest", CHEST) || !s.bone(i == 0 ? "arm_r" : "arm_l", ARM) || !s.bone(i == 0 ? "forearm_r" : "forearm_l", FORE) || !s.bone(i == 0 ? "hand_r" : "hand_l", HAND)) return;
            wing(g, side, open, s.mem[BANK] * side, s.mem[FLARE], s.mem[GROW]);
        }
    }

    /** @param k 丈の倍率 @param kw 幅の倍率 */
    static void grow(ClothGrid g, float k, float kw) {
        for (int c = 0; c < g.cols; c++) g.len[c] *= k;
        for (int r = 1; r < g.rows; r++) {
            float w = 1F + (kw - 1F) * Math.min(1F, r / 2F);
            g.wide[r] *= w;
            g.hang[r] *= w;
        }
    }

    /** @param in この翼の側へ曲がっている強さ -1..1（曲がる内側の翼は畳み気味に、外側は伸びる） */
    private static void wing(ClothGrid g, int side, float open, float in, float flare, float grow) {
        float k = Mth.clamp(open, 0F, 1.12F), reach = 1F - 0.20F * Math.max(0F, in) + 0.05F * Math.max(0F, -in);
        for (int r = 0; r < ROWS; r++) g.hang[r] = Mth.lerp(Math.min(1F, k), g.hang[r], g.wide[r] * 0.97F);
        for (int c = 0; c < COLS; c++) for (int r = 1; r < ROWS; r++) {
            float s = r / (float) (ROWS - 1);
            int at = (r * COLS + c) * 3;
            if (c < 3) {
                float a = FAN[c] * reach * Mth.DEG_TO_RAD, len = GLEN[c] * s * grow;
                float dome = 3.4F * grow * Mth.sin(Mth.PI * Math.min(1F, s * 0.86F)) * (c == 0 ? 0.35F : c == 1 ? 1F : 1.15F);
                float cup = flare * s * s * (c == 0 ? 3F : 5F);
                V.set(side * (PX[c] + Mth.sin(a) * len), 6.2F - Mth.cos(a) * len, 2.7F + dome + in * 2.6F * s * (c / 2F) - cup);
                CHEST.transformPosition(V);
            } else arm(r, reach, in, flare, grow);
            g.goal[at] = V.x;
            g.goal[at + 1] = V.y;
            g.goal[at + 2] = V.z;
            float hold = c == 3 ? (r <= 3 ? 0.42F : 0.13F - 0.02F * (r - 4)) : 0.10F - 0.066F * s * s;
            g.pull[r * COLS + c] = Math.min(1F, k) * Math.min(1F, k) * hold;
        }
    }

    private static final float[] GLEN = {22.6F, 23.6F, 23.2F}, PX = {0.1F, 2.1F, 4.2F};

    /** 外の縁は腕の背に沿い、手の先から後ろへ反って流れる */
    private static void arm(int r, float reach, float in, float flare, float grow) {
        float d = r * 3.5F * grow;
        if (d < 5F) ARM.transformPosition(V.set(0F, 1.4F - d, 2.5F));
        else if (d < 8.5F) FORE.transformPosition(V.set(0F, 5.4F - d, 2.5F));
        else {
            float ext = Math.max(0F, d - 11F);
            HAND.transformPosition(V.set(0F, 8.4F - Math.min(d, 11F), 2.4F));
            HAND.transformDirection(D.set(0F, -1F, 0F));
            CHEST.transformDirection(W.set(0F, -1F, 0.25F + in * 0.35F - flare * 0.3F));
            V.fma(ext * 0.80F * reach, D).fma(ext * 0.58F, W);
        }
    }
}
