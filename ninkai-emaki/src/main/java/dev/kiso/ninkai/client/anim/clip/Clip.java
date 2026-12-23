package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

/**
 * アニメーション1本（{@code assets/ninkai/nk_anims/**.json}）。書式は docs/FORMATS.md。
 * 角度は度、位置は px(1/16ブロック)、時間は tick。骨の回転は R = Rz·Ry·Rx、束縛姿勢の角度へ加算。
 */
public final class Clip {
    public enum Loop { ONCE, LOOP, HOLD }

    /** AUTO=移動中は上半身だけ / FULL=常に全身 / UPPER=上半身 / ARMS=両腕だけ / ADD=他へ加算 */
    public enum Mask { AUTO, FULL, UPPER, ARMS, ADD }

    public record Bone(@Nullable Track rot, @Nullable Track pos, @Nullable Track scl) {}

    /** 手首の目標（胸アンカー座標）。weight 0..1 で骨トラックとブレンドする */
    public record Hand(@Nullable Track pos, @Nullable Track rot, @Nullable Track weight) {}

    /** 指の形のキー列 */
    public record Fingers(float[] times, String[] poses, Ease[] eases) {}

    /** 一人称専用の上書き。座標は視点座標(px, +X右 +Y上 -Z前方) */
    public record FirstPerson(@Nullable Hand right, @Nullable Hand left, @Nullable Fingers fingersRight, @Nullable Fingers fingersLeft,
                              @Nullable Track camRot, @Nullable Track camPos, boolean hidden) {}

    /** 例: [6, "sound:taijutsu.whoosh"] [8, "fx:core/step_dust"] [8, "shake:0.4"] */
    public record Event(float time, String id) {}

    public final ResourceLocation id;
    public final float length;
    public final float fadeIn;
    public final float fadeOut;
    public final Loop loop;
    public final Mask mask;
    public final Map<String, Bone> bones = new LinkedHashMap<>();
    @Nullable public final Hand handRight;
    @Nullable public final Hand handLeft;
    @Nullable public final Fingers fingersRight;
    @Nullable public final Fingers fingersLeft;
    @Nullable public final FirstPerson firstPerson;
    public final List<Event> events = new ArrayList<>();

    private Clip(ResourceLocation id, JsonObject o) {
        this.id = id;
        this.length = GsonHelper.getAsFloat(o, "length");
        this.loop = Loop.valueOf(GsonHelper.getAsString(o, "loop", "once").toUpperCase(Locale.ROOT));
        this.mask = Mask.valueOf(GsonHelper.getAsString(o, "mask", "auto").toUpperCase(Locale.ROOT));
        JsonArray fade = o.has("fade") ? o.getAsJsonArray("fade") : null;
        this.fadeIn = fade == null ? 2F : fade.get(0).getAsFloat();
        this.fadeOut = fade == null ? 4F : fade.get(1).getAsFloat();
        boolean looping = loop == Loop.LOOP;
        if (o.has("bones")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("bones").entrySet()) {
                JsonObject b = e.getValue().getAsJsonObject();
                bones.put(e.getKey(), new Bone(track(b, "rot", looping), track(b, "pos", looping), track(b, "scl", looping)));
            }
        }
        JsonObject ik = o.has("ik") ? o.getAsJsonObject("ik") : new JsonObject();
        this.handRight = hand(ik, "r", looping);
        this.handLeft = hand(ik, "l", looping);
        JsonObject fingers = o.has("hands") ? o.getAsJsonObject("hands") : new JsonObject();
        this.fingersRight = fingers(fingers, "r");
        this.fingersLeft = fingers(fingers, "l");
        this.firstPerson = o.has("fp") ? firstPerson(o.getAsJsonObject("fp"), looping) : null;
        if (o.has("events")) {
            for (JsonElement e : o.getAsJsonArray("events")) {
                JsonArray a = e.getAsJsonArray();
                events.add(new Event(a.get(0).getAsFloat(), a.get(1).getAsString()));
            }
        }
    }

    public static Clip parse(ResourceLocation id, JsonObject json) {
        return new Clip(id, json);
    }

    /** 再生開始からの経過tick → クリップ内の時刻 */
    public float localTime(float elapsed) {
        return switch (loop) {
            case LOOP -> length <= 0F ? 0F : elapsed % length;
            case ONCE, HOLD -> Math.min(elapsed, length);
        };
    }

    public boolean finished(float elapsed) {
        return loop == Loop.ONCE && elapsed >= length;
    }

    @Nullable
    private static Track track(JsonObject o, String key, boolean loop) {
        return o.has(key) ? Track.parse(o.getAsJsonArray(key), loop) : null;
    }

    @Nullable
    private static Hand hand(JsonObject o, String side, boolean loop) {
        if (!o.has(side)) return null;
        JsonObject h = o.getAsJsonObject(side);
        return new Hand(track(h, "pos", loop), track(h, "rot", loop), track(h, "w", loop));
    }

    @Nullable
    private static Fingers fingers(JsonObject o, String side) {
        if (!o.has(side)) return null;
        JsonArray keys = o.getAsJsonArray(side);
        int n = keys.size();
        float[] times = new float[n];
        String[] poses = new String[n];
        Ease[] eases = new Ease[n];
        for (int i = 0; i < n; i++) {
            JsonArray k = keys.get(i).getAsJsonArray();
            times[i] = k.get(0).getAsFloat();
            poses[i] = k.get(1).getAsString();
            eases[i] = k.size() > 2 ? Ease.of(k.get(2).getAsString()) : Ease.INOUT_SINE;
        }
        return new Fingers(times, poses, eases);
    }

    private static FirstPerson firstPerson(JsonObject o, boolean loop) {
        JsonObject fingers = o.has("hands") ? o.getAsJsonObject("hands") : new JsonObject();
        JsonObject cam = o.has("cam") ? o.getAsJsonObject("cam") : new JsonObject();
        return new FirstPerson(hand(o, "r", loop), hand(o, "l", loop), fingers(fingers, "r"), fingers(fingers, "l"),
            track(cam, "rot", loop), track(cam, "pos", loop), GsonHelper.getAsBoolean(o, "hidden", false));
    }
}
