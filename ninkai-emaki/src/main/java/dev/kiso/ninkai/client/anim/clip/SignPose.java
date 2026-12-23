package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.joml.Vector3f;

/**
 * 印1つの手の形（{@code nk_anims/signs.json}）。両手首の位置(px)と回転(度)は「印アンカー」座標で、一人称・三人称が同じデータを使う。
 * アンカー: 両手が合わさる点。+X=術者の右、+Y=上、-Z=術者の前方。
 */
public record SignPose(Vector3f posRight, Vector3f rotRight, String shapeRight, Vector3f posLeft, Vector3f rotLeft, String shapeLeft) {
    public static SignPose parse(JsonObject o) {
        JsonObject r = o.getAsJsonObject("r"), l = o.getAsJsonObject("l");
        return new SignPose(vec(r, "pos"), vec(r, "rot"), r.get("hand").getAsString(), vec(l, "pos"), vec(l, "rot"), l.get("hand").getAsString());
    }

    private static Vector3f vec(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }
}
