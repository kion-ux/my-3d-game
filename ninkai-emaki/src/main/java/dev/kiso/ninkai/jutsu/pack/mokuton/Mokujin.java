package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/**
 * 木遁・木人: 斜め前に丸太が立ち、術者の手刀に合わせて見えない鉈が三たび割る。三枚目の殻が倒れると、微笑む木像がこちらを向いている。
 * 拳を打ち合わせて挨拶し、敵へ向き直って共に戦う。
 */
public final class Mokujin extends Jutsu {
    /** 丸太が立ちきる / 鉈の三打ち / 胸を張る / 拳を打ち合わせる（起き始めてからの tick） */
    public static final int TATSU = 9, KATSU1 = 13, KATSU2 = 19, KATSU3 = 25, HARU = 35, UTSU = 43;

    public Mokujin(Properties p) {
        super(p);
    }

    public static void register(IEventBus bus) {
        Mokuzou.register(bus);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize(), at = Mokuzou.basho(ctx, f);
        if (at == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.mokuton.mokujin.semai"));
            return;
        }
        // 顔は術者のほうへ。彫り上がった顔を、まず彫り手が見る
        Vec3 to = ctx.caster.position().subtract(at).multiply(1, 0, 1), face = to.lengthSqr() < 0.04 ? f.scale(-1) : to.normalize();
        Mokuzou m = Mokuzou.okosu(ctx, at, face);
        ctx.later(1, () -> ctx.anim("horidashi"));
        ctx.fxOn(m, "maruta").pos(at).dir(face).target(ctx.caster).range(80).send();
        ctx.soundAt(at, "mokuton.mokujin.maruta", 1.8F, 1F);
        Terrain.by(ctx).lasting(200).noRim().debris(8, 0.3F).crater(at, 1.2, 0.5);
        int[] when = {KATSU1, KATSU2, KATSU3};
        for (int i = 0; i < 3; i++) {
            float pitch = 1.06F - 0.07F * i;
            ctx.later(when[i], () -> {
                if (m.isAlive()) ctx.soundAt(at.add(0, 1.4, 0), "mokuton.mokujin.katsu", 2.2F, pitch);
            });
        }
        ctx.later(HARU - 3, () -> {
            if (m.isAlive()) ctx.soundAt(at.add(0, 1.4, 0), "mokuton.mokujin.okiru", 1.6F, 1F);
        });
    }

}
