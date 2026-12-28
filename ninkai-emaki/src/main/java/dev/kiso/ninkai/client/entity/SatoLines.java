package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.mise.Bubbles;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.sato.Jumin;
import dev.kiso.ninkai.sato.SatoNet;
import dev.kiso.ninkai.sato.Yaku;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;

/**
 * 里の人の言葉を選んで、頭の横の札に出す。lang の {@code sato.say.<誰>.<束>.<番号>}。
 * 「誰」は役（{@code okami} …）、子ども {@code child}、年寄り {@code old}、里 {@code homura}、だれでも {@code any}。
 * {@code any_yamazato} のように里の名を付けた束があれば、その里ではそちらだけを使う。
 */
public final class SatoLines {
    private SatoLines() {}

    public static void say(SatoNet.Talk t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(t.entity());
        if (!(e instanceof Jumin j) || j.away() || e.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 28 * 28) return;
        List<String> all = lines(e, j, t.key());
        if (!all.isEmpty()) Bubbles.show(e, I18n.get(all.get(Math.floorMod(t.pick(), all.size()))));
    }

    private static List<String> lines(Entity e, Jumin j, String key) {
        List<String> out = new ArrayList<>();
        boolean child = e instanceof Dressed d && d.npcLook().who.child(), old = e instanceof Dressed d && d.npcLook().who.old();
        // 掛け合いは、だれが言っても同じ番号の話になるよう、共通の束だけを使う
        boolean fixed = key.equals("hanasu") || key.equals("kaesu") || key.equals("matome") || key.startsWith("ko_");
        if (!fixed) {
            Yaku y = j.yaku();
            add(out, j, y.id, key);
            if (child && out.isEmpty()) add(out, j, "child", key);
            if (key.equals("talk") && !child && !y.stays() && !y.master() && y != Yaku.NINJA) {
                // 世間話は、役の話・年寄りの話・里の話・どこでもする話を混ぜる
                if (old) add(out, j, "old", key);
                if (!j.village().isEmpty()) add(out, j, j.village(), key);
                if (!y.guards()) add(out, j, "any", key);
            } else if (old && out.isEmpty()) add(out, j, "old", key);
            if (!out.isEmpty()) return out;
        }
        add(out, j, "any", key);
        return out;
    }

    private static void add(List<String> out, Jumin j, String who, String key) {
        if (!j.village().isEmpty() && I18n.exists("sato.say." + who + "_" + j.village() + "." + key + ".0")) who += "_" + j.village();
        String base = "sato.say." + who + "." + key + ".";
        for (int i = 0; i < 60 && I18n.exists(base + i); i++) out.add(base + i);
    }
}
