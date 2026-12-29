package dev.kiso.ninkai.jutsu.pack.kuchiyose;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/**
 * 口寄せ・大蝦蟇。
 * 題: 雨の主のお出まし。晴れていた空から雫がひとつ落ち、地に水の輪がひらいて、輪の真ん中へ蓮の傘を差した大蝦蟇が降ってくる。
 * 流れ: 手をつく → 最初の雫と、広がる水の輪 → 傘をおちょこにして落ちてくる → 地響きと、泥水の王冠 → 傘がぽんと戻る → 足もとに蓮がひらく
 * → 頭の池から雨蛙が一匹、二匹、三匹 → 薄目を開けて、一声。
 * そのあと九十秒、雨を連れて付いてくる。喉の太鼓、舌、大跳び、傘の雫。雨蛙の輪唱は味方の傷を癒す。主は背に乗れて、跳ねさせられる。
 * 見せ場: 三人称は、傘の下から大きな目が開くところ。一人称は、目の前の水の輪に影が落ちて、見上げるより先に降ってくる背中。
 */
public final class Ohgama extends Jutsu {
    /** 主からの距離 */
    public static final double HANARE = 6.2;

    public Ohgama(Properties p) {
        super(p);
    }

    /** 実体の種類を登録する */
    public static void register(IEventBus bus) {
        Gama.register(bus);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize();
        LivingEntity t = ctx.target(18, 26);
        // 狙う相手がいれば、その頭の上へ
        double d = t == null ? HANARE : Math.max(4.6, t.position().subtract(ctx.caster.position()).horizontalDistance());
        Vec3 g = t == null || d < 4.7 ? f : t.position().subtract(ctx.caster.position()).multiply(1, 0, 1).normalize();
        Gama.Basho at = Gama.basho(ctx, ctx.caster.position(), g, d, true);
        if (at == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.kuchiyose.ohgama.semai"));
            return;
        }
        Gama o = Gama.yobu(ctx, at, g);
        ctx.fxOn(o, "yobu").pos(at.pos()).dir(g).scale(at.scale()).range(96).send();
    }
}
