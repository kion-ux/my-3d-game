package dev.kiso.ninkai.combat.clash;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;

/**
 * 決め手の一組: 攻め手と受け手の道筋・時刻・構図・絵の出る所（{@code assets/ninkai/nk_kimete/<id>.json}）。
 * tools/nk/content/kimete.py が動きと一緒に書き出す。jar に入っているので両サイドで同じ物を読む。
 * 場所は二人の座標（ブロック）: 原点=受け手の足元、x=攻め手から見て右、z=攻め手から受け手への向き。
 */
public final class KimePair {
    /** 三人称の構図一枚 */
    public record Shot(int ticks, Vec3 from, Vec3 to, Vec3 look, Vec3 lookTo, float fov0, float fov1, float roll0, float roll1) {}

    /** 絵と音の出る所。kind = ha tsuki te ji ashi。power 1 が決めの一撃 */
    public record Mark(float at, String kind, Vec3 pos, float lean, float power) {}

    private static final Map<String, Optional<KimePair>> ALL = new ConcurrentHashMap<>();

    public final String id;
    public final int length, hit, deal, kage, kageNear, slow;
    private final boolean prone;
    /** 受け手にも動きがあるか（人の形の相手だけ） */
    public final boolean victim;
    /** tick ごとの {x, y, z, yaw}。yaw は左回りが正で 0=奥を向く */
    final float[][] a, v;
    /** tick ごとの受け手の胸 */
    public final Vec3[] chest;
    /** tick ごとの、一人称の視線の先 */
    public final Vec3[] eyes;
    public final List<Shot> shots = new ArrayList<>();
    public final List<Mark> marks = new ArrayList<>();

    private KimePair(String id, JsonObject o) {
        this.id = id;
        length = o.get("length").getAsInt();
        hit = o.get("hit").getAsInt();
        deal = o.get("deal").getAsInt();
        kage = o.get("kage").getAsInt();
        // 一人称では相手の体が目の前にあるので、形の読める瞬間に影絵を出す
        kageNear = o.get("kagef").getAsInt();
        slow = o.get("slow").getAsInt();
        victim = o.get("victim").getAsBoolean();
        prone = o.get("prone").getAsBoolean();
        a = rows(o.getAsJsonArray("a"));
        v = rows(o.getAsJsonArray("v"));
        chest = points(o.getAsJsonArray("chest"));
        eyes = points(o.getAsJsonArray("eyes"));
        for (JsonElement e : o.getAsJsonArray("cams")) {
            JsonObject s = e.getAsJsonObject();
            float[] fov = floats(s.getAsJsonArray("fov")), roll = floats(s.getAsJsonArray("roll"));
            shots.add(new Shot(s.get("ticks").getAsInt(), vec(s, "frm"), vec(s, "to"), vec(s, "look"), vec(s, "look2"), fov[0], fov[1], roll[0], roll[1]));
        }
        for (JsonElement e : o.getAsJsonArray("marks")) {
            JsonArray m = e.getAsJsonArray();
            marks.add(new Mark(m.get(0).getAsFloat(), m.get(1).getAsString(), new Vec3(m.get(2).getAsDouble(), m.get(3).getAsDouble(), m.get(4).getAsDouble()), m.get(5).getAsFloat(), m.get(6).getAsFloat()));
        }
    }

    /** 受け手がうつ伏せで終わるか（起き上がり方が変わる） */
    public boolean prone() {
        return prone;
    }

    @Nullable
    public static KimePair get(String id) {
        return ALL.computeIfAbsent(id, KimePair::read).orElse(null);
    }

    private static Optional<KimePair> read(String id) {
        if (!id.matches("[a-z]{1,24}")) return Optional.empty();
        try (InputStream in = Ninkai.class.getResourceAsStream("/assets/ninkai/nk_kimete/" + id + ".json")) {
            if (in == null) return Optional.empty();
            return Optional.of(new KimePair(id, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()));
        } catch (IOException | RuntimeException e) {
            Ninkai.LOG.warn("ninkai: 決め手 {} を読めない", id, e);
            return Optional.empty();
        }
    }

    private static Vec3[] points(JsonArray l) {
        float[][] c = rows(l);
        Vec3[] r = new Vec3[c.length];
        for (int i = 0; i < c.length; i++) r[i] = new Vec3(c[i][0], c[i][1], c[i][2]);
        return r;
    }

    private static float[][] rows(JsonArray l) {
        float[][] r = new float[l.size()][];
        for (int i = 0; i < r.length; i++) r[i] = floats(l.get(i).getAsJsonArray());
        return r;
    }

    private static float[] floats(JsonArray l) {
        float[] r = new float[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i).getAsFloat();
        return r;
    }

    private static Vec3 vec(JsonObject o, String key) {
        float[] f = floats(o.getAsJsonArray(key));
        return new Vec3(f[0], f[1], f[2]);
    }
}
