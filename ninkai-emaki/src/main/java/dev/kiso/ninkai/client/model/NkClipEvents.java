package dev.kiso.ninkai.client.model;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * クリップの events を実行する。書式は {@code "種類:引数"}、位置を骨に合わせたい時は {@code "種類:引数@骨名"}。
 * 標準: {@code sound:<音ID>[@骨]} {@code fx:<FXのID>[@骨]}。{@code shake:0.4} などは担当分野が {@link #register} する。
 */
public final class NkClipEvents {
    @FunctionalInterface
    public interface Handler {
        /** @param entity ブロックやGUIで再生中なら null */
        void run(@Nullable Entity entity, Vec3 pos, String arg);
    }

    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<String, Handler> HANDLERS = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    static {
        register("sound", (e, pos, arg) -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level != null) NkSounds.play(level, pos, arg, 1F, 1F, 0.06F);
        });
        register("fx", (e, pos, arg) -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            Vec3 dir = e == null ? new Vec3(0, 0, 1) : e.getLookAngle();
            FxRegistry.handle(new FxPayload(NkId.of(arg), pos, dir, Vec3.ZERO, e == null ? 1F : Math.max(0.5F, e.getBbHeight() / 1.8F), -1, e == null ? -1 : e.getId(), -1,
                level.random.nextInt(), new float[0]));
        });
        register("release", (e, pos, arg) -> { }); // 忍具が手を離れる目安。投げる判定はサーバーが持つ
        register("hit", (e, pos, arg) -> { }); // 当たりの目安。判定はサーバーが持つので描画側では何もしない
    }

    private NkClipEvents() {}

    public static void register(String kind, Handler handler) {
        HANDLERS.put(kind, handler);
    }

    static void fire(String event, NkModelInstance model) {
        run(event, model.entity(), model::worldPos);
    }

    /** 人型アニメなど、自作モデル以外からも同じ書式のイベントを実行する。where は骨名（無指定は null）→ ワールド座標 */
    public static void run(String event, @Nullable Entity entity, java.util.function.Function<String, Vec3> where) {
        int colon = event.indexOf(':');
        String kind = colon < 0 ? event : event.substring(0, colon), arg = colon < 0 ? "" : event.substring(colon + 1);
        Handler h = HANDLERS.get(kind);
        if (h == null) {
            if (!kind.equals("shake") && WARNED.add(kind)) LOG.warn("ninkai: 未登録のアニメイベント {} ({})", kind, event);
            return;
        }
        int at = arg.lastIndexOf('@');
        String bone = at < 0 ? null : arg.substring(at + 1);
        Vec3 pos = where.apply(bone);
        if (pos == null) return; // GUI の試着人形など、場所の無い所では鳴らさない
        try {
            h.run(entity, pos, at < 0 ? arg : arg.substring(0, at));
        } catch (RuntimeException e) {
            if (WARNED.add(event)) LOG.error("ninkai: アニメイベント {} に失敗", event, e);
        }
    }
}
