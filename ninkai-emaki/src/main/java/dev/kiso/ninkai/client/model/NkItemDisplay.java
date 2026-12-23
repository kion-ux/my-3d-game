package dev.kiso.ninkai.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 3D忍具の持ち方・置き方 {@code nk_models/<path>.display.json}。書式は docs/api/model.md。
 * 何も書かなければ、手持ちは FORMATS の「item_r = 握り、刃は -Z」に従い、GUI は2Dアイコン、地面と額縁は形に合わせて自動で収める。
 */
public final class NkItemDisplay {
    record Pose(Vector3f pos, Vector3f rot, Vector3f scale, boolean fit) {
        Pose mirrored() {
            return new Pose(new Vector3f(-pos.x, pos.y, pos.z), new Vector3f(rot.x, -rot.y, -rot.z), scale, fit);
        }
    }

    public static final NkItemDisplay DEFAULT = new NkItemDisplay();
    private static final Vector3f ONE = new Vector3f(1F);

    private final Map<ItemDisplayContext, Pose> poses = new EnumMap<>(ItemDisplayContext.class);
    private final Set<ItemDisplayContext> flat = EnumSet.of(ItemDisplayContext.GUI);
    /** 常に再生するクリップ（空なら無し） */
    final String clip;

    private NkItemDisplay() {
        clip = "";
        defaults();
    }

    private NkItemDisplay(JsonObject o) {
        clip = GsonHelper.getAsString(o, "clip", "");
        defaults();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            if (e.getKey().equals("clip")) continue;
            ItemDisplayContext ctx = context(e.getKey());
            flat.remove(ctx);
            if (e.getValue().isJsonPrimitive()) {
                String s = e.getValue().getAsString();
                if (!s.equals("flat")) throw new IllegalArgumentException(e.getKey() + " は \"flat\" か {pos,rot,scale,fit}");
                flat.add(ctx);
                continue;
            }
            JsonObject p = e.getValue().getAsJsonObject();
            Pose base = poses.get(ctx);
            Pose pose = new Pose(vec(p, "pos", base.pos), vec(p, "rot", base.rot), vec(p, "scale", base.scale), GsonHelper.getAsBoolean(p, "fit", base.fit));
            poses.put(ctx, pose);
            // 左手は、書かれていなければ右手の鏡写し
            if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND && !o.has("firstperson_lefthand")) poses.put(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, pose.mirrored());
            if (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND && !o.has("thirdperson_lefthand")) poses.put(ItemDisplayContext.THIRD_PERSON_LEFT_HAND, pose.mirrored());
        }
    }

    private void defaults() {
        for (ItemDisplayContext c : ItemDisplayContext.values()) poses.put(c, pose(0, 0, 0, 0, 0, 0, 1, false));
        Pose fp = pose(-1.2F, 1.2F, 1.5F, 38, 14, 0, 0.85F, false);
        poses.put(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, fp);
        poses.put(ItemDisplayContext.FIRST_PERSON_LEFT_HAND, fp.mirrored());
        poses.put(ItemDisplayContext.GUI, pose(0, 0, 0, 30, 45, 0, 0.9F, true));
        poses.put(ItemDisplayContext.GROUND, pose(0, 2F, 0, 20, 0, 0, 0.55F, true));
        poses.put(ItemDisplayContext.FIXED, pose(0, 0, 0, 0, 90, 45, 0.95F, true));
    }

    static NkItemDisplay parse(JsonObject o) {
        return new NkItemDisplay(o);
    }

    private static ItemDisplayContext context(String name) {
        for (ItemDisplayContext c : ItemDisplayContext.values()) if (c.getSerializedName().equals(name)) return c;
        throw new IllegalArgumentException("知らない置き場所: " + name);
    }

    private static Pose pose(float x, float y, float z, float rx, float ry, float rz, float s, boolean fit) {
        return new Pose(new Vector3f(x, y, z), new Vector3f(rx, ry, rz), new Vector3f(s), fit);
    }

    private static Vector3f vec(JsonObject o, String key, Vector3f fallback) {
        if (!o.has(key)) return fallback;
        JsonElement e = o.get(key);
        if (e.isJsonPrimitive()) return new Vector3f(ONE).mul(e.getAsFloat());
        JsonArray a = e.getAsJsonArray();
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    /** この置き場所では2Dの絵を使うか */
    boolean isFlat(ItemDisplayContext ctx) {
        return flat.contains(ctx);
    }

    /** モデル座標(px) → 置き場所の座標(ブロック) */
    Matrix4f matrix(ItemDisplayContext ctx, NkModel model, Matrix4f out) {
        out.identity();
        if (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) NkHeldItems.vanillaToGrip(out);
        Pose p = poses.get(ctx);
        out.scale(1F / 16F).translate(p.pos).rotate(NkModel.euler(p.rot.x, p.rot.y, p.rot.z, new Quaternionf())).scale(p.scale);
        if (p.fit) {
            float x = model.max.x - model.min.x, y = model.max.y - model.min.y, z = model.max.z - model.min.z, longest = Math.max(x, Math.max(y, z));
            out.scale(16F / Math.max(longest, 0.01F)).translate(-(model.max.x + model.min.x) / 2F, -(model.max.y + model.min.y) / 2F, -(model.max.z + model.min.z) / 2F);
        }
        return out;
    }
}
