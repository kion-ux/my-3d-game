package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.kiso.ninkai.client.anim.rig.Rig;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 印1つの両腕の組み方（{@code nk_anims/signs.json}）。「印アンカー」座標で、一人称・三人称が同じデータを使う。
 * アンカー: 両腕の先が合わさる点。+X=術者の右、+Y=上、-Z=術者の前方。
 */
public record SignPose(Arm right, Arm left) {
    /** @param pos 手首（腕の先の面から 3px 手前）  @param rot 腕の向き。-Y が腕の先 */
    public record Arm(Vector3f pos, Quaternionf rot) {
        Arm mirror() {
            return new Arm(new Vector3f(-pos.x, pos.y, pos.z), new Quaternionf(rot.x, -rot.y, -rot.z, rot.w));
        }
    }

    /** {@code {"both": 腕}}（左右対称。右腕で書く）か {@code {"r": 腕, "l": 腕}} */
    public static SignPose parse(JsonObject o) {
        if (!o.has("both")) return new SignPose(arm(o.getAsJsonObject("r")), arm(o.getAsJsonObject("l")));
        Arm r = arm(o.getAsJsonObject("both"));
        return new SignPose(r, r.mirror());
    }

    /** {@code tip}=腕の先の面の中心(px)、{@code dir}=肘から先へ向かう向き、{@code roll}=腕の軸まわりのひねり(度) */
    private static Arm arm(JsonObject o) {
        Vector3f tip = vec(o, "tip"), y = vec(o, "dir").normalize().negate();
        // 腕を前へ振り上げただけの向き（ひねり無し）: 曲げ軸の X は水平のまま
        Vector3f z = new Vector3f(1F, 0F, 0F).cross(y);
        if (z.lengthSquared() < 1.0e-4F) z.set(0F, -1F, 0F);
        z.normalize();
        Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(y).cross(z), y, z));
        q.rotateY(GsonHelper.getAsFloat(o, "roll", 0F) * Mth.DEG_TO_RAD);
        return new Arm(tip.fma(Rig.HAND, y), q);
    }

    private static Vector3f vec(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }
}
