package dev.kiso.ninkai.client.jutsu.doton;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.util.NkId;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 角の立った岩の寄せ木（tools/nk/content/fx_doton_iwa.py で切り出す）。塊ごとに分かれているので、崩れる時は塊のまま転がる。
 * 肌はその場のブロックの絵。割れ口の面は、組んでいる間は描かない。
 */
final class Iwakumi {
    static final int IWA = 0, KUSA = 1, TUTI = 2, MIKI = 3, HA = 4, SHU = 5, KURO = 6, NAWA = 7, KAMI = 8, KUTI = 9;
    private static final Map<String, Iwakumi> CACHE = new HashMap<>();

    /** 塊の重心 */
    final float[][] heart;
    /** [塊][素材] の面。無ければ null */
    private final float[][][] faces;
    /** ばらけた時の面。隣の塊に隠れて暗かった所にも光が当たるので、焼き込んだ陰を浅くする */
    private final float[][][] loose;
    /** 組んだままの面。素材ごと */
    private final float[][] whole = new float[KUTI][];
    /** ここから先の塊は「組んだまま全部」に入れない（松のように、一つずつ動かす物） */
    final int still;

    private Iwakumi(float[][] heart, float[][][] faces, int still) {
        this.heart = heart;
        this.faces = faces;
        this.still = still;
        loose = new float[faces.length][KUTI + 1][];
        for (int g = 0; g < faces.length; g++) for (int m = 0; m <= KUTI; m++) if (faces[g][m] != null) {
            float[] f = loose[g][m] = faces[g][m].clone();
            for (int k = 5; k < f.length; k += 6) f[k] = 0.52F + 0.48F * f[k];
        }
        for (int m = 0; m < KUTI; m++) {
            int n = 0, at = 0;
            for (int i = 0; i < still; i++) n += faces[i][m] == null ? 0 : faces[i][m].length;
            if (n == 0) continue;
            whole[m] = new float[n];
            for (int i = 0; i < still; i++) if (faces[i][m] != null) {
                float[][] g = faces[i];
                System.arraycopy(g[m], 0, whole[m], at, g[m].length);
                at += g[m].length;
            }
        }
    }

    static Iwakumi of(String name) {
        return CACHE.computeIfAbsent(name, Iwakumi::load);
    }

    private static Iwakumi load(String name) {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(NkId.of("fx_mesh/doton/" + name + ".json"))) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            JsonArray g = o.getAsJsonArray("groups"), p = o.getAsJsonArray("parts");
            float[][] heart = new float[g.size()][3];
            for (int i = 0; i < heart.length; i++) for (int k = 0; k < 3; k++) heart[i][k] = g.get(i).getAsJsonArray().get(k).getAsInt() / 512F;
            float[][][] faces = new float[heart.length][10][];
            for (int i = 0; i < p.size(); i++) {
                JsonObject q = p.get(i).getAsJsonObject();
                JsonArray v = q.getAsJsonArray("v");
                float[] f = new float[v.size()];
                for (int k = 0; k < f.length; k++) f[k] = v.get(k).getAsInt() / (k % 6 < 3 ? 512F : 255F);
                faces[q.get("g").getAsInt()][q.get("m").getAsInt()] = f;
            }
            return new Iwakumi(heart, faces, o.has("loose") ? o.get("loose").getAsInt() : heart.length);
        } catch (Exception e) {
            Ninkai.LOG.error("岩組 {} が読めない", name, e);
            return new Iwakumi(new float[0][], new float[0][][], 0);
        }
    }

    /** その場の地面の高さ。無ければ or */
    static double ground(Level level, Vec3 at, double or) {
        double g = Targets.groundY(level, at.x, at.y, at.z, 1, 4);
        return Double.isNaN(g) ? or : g;
    }

    int size() {
        return heart.length;
    }

    /** その場の地面から作った素材一式 */
    static FxStyle[] skins(FxContext c, Vec3 at) {
        Vec3 on = at.add(0, 0.2, 0);
        BlockState stone = IwayariFx.stone(c, on);
        FxStyle[] s = new FxStyle[10];
        s[IWA] = RockMesh.skin(stone, at);
        s[KUTI] = RockMesh.skin(stone, at).tint(0xD8D0C8);
        s[KUSA] = MoguriFx.turf(c, on);
        s[TUTI] = RockMesh.skin(RockMesh.soil(c, on), at);
        s[MIKI] = RockMesh.skin(Blocks.SPRUCE_LOG.defaultBlockState(), at);
        s[HA] = RockMesh.skin(Blocks.MOSS_BLOCK.defaultBlockState(), at).tint(0x6C9A72);
        s[SHU] = RockMesh.skin(Blocks.RED_CONCRETE.defaultBlockState(), at).tint(0xFFFFFF);
        s[KURO] = RockMesh.skin(Blocks.BLACK_CONCRETE.defaultBlockState(), at);
        s[NAWA] = RockMesh.skin(Blocks.HAY_BLOCK.defaultBlockState(), at);
        s[KAMI] = RockMesh.skin(Blocks.WHITE_WOOL.defaultBlockState(), at);
        return s;
    }

    static FxStyle[] erode(FxStyle[] s, float v) {
        for (FxStyle f : s) f.erode(v);
        return s;
    }

    /** 組んだまま全部 */
    void draw(FxDraw d, FxStyle[] s) {
        for (int m = 0; m < KUTI; m++) if (whole[m] != null) d.mesh(s[m], whole[m]);
    }

    /** 高さ over より上の塊だけ（土から頭だけ覗く時） */
    void top(FxDraw d, FxStyle[] s, float over) {
        for (int g = 0; g < heart.length; g++) if (heart[g][1] > over) draw(d, s, g, false);
    }

    /** 塊ひとつ。open なら割れ口も描く */
    void draw(FxDraw d, FxStyle[] s, int g, boolean open) {
        float[][] f = open ? loose[g] : faces[g];
        for (int m = 0; m < (open ? 10 : 9); m++) if (f[m] != null) d.mesh(s[m], f[m]);
    }

    /** 今の置き方のまま、塊ごとに砕けて飛ぶ。push は模型の座標での勢い、fall は落ちる速さ */
    void shatter(FxDraw d, FxStyle[] s, float age, float life, Vec3 push, float burst, float fall, int seed) {
        float keep = 1 - Math.clamp((age - life * 0.6F) / (life * 0.4F), 0, 1);
        if (keep <= 0) return;
        float slow = (1 - (float) Math.pow(0.92, age)) / 0.08F;
        for (int i = 0; i < heart.length; i++) {
            float[] c = heart[i];
            float h1 = RockMesh.hash(seed + i * 17), h2 = RockMesh.hash(seed + i * 31 + 3), h3 = RockMesh.hash(seed + i * 47 + 5);
            float l = (float) Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]) + 0.05F, b = burst * (0.6F + 0.9F * h1);
            d.push().move(c[0] + (c[0] / l * b + push.x * (0.4F + h2)) * slow, c[1] + (c[1] / l * b + burst * 0.5F + push.y * (0.5F + h3)) * slow - fall * age * age, c[2] + (c[2] / l * b + push.z * (0.4F + h3)) * slow)
                .rotX((h1 - 0.5F) * 40 * slow).rotZ((h2 - 0.5F) * 40 * slow).scale(keep).move(-c[0], -c[1], -c[2]);
            draw(d, s, i, true);
            d.pop();
        }
    }
}
