package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.phys.Vec3;

/** 弧を描いて落ちる熔岩の弾。出所・落ちる所・弧の高さ・飛ぶ長さだけを一度送り、道はサーバーと見た目が同じ式で求める。 */
public final class Dan {
    private Dan() {}

    /** 弾の通り道。k = 0..1 */
    public static Vec3 arc(Vec3 from, Vec3 to, double high, double k) {
        return from.lerp(to, k).add(0, 4 * high * k * (1 - k) * (1 - 0.25 * k), 0);
    }

    /** 術の「dan」の見た目を飛ばし、落ちた時に hit を呼ぶ。@param land 地面の点 */
    public static void hurl(JutsuContext ctx, Vec3 from, Vec3 land, float high, int fly, float big, Runnable hit) {
        ctx.fx("dan", land).target(from).scale(big).params(fly, high).range(180).send();
        ctx.later(fly, hit);
    }
}
