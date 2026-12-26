package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/**
 * 砂遁・砂の守人・埴輪。
 * 題: 千年ぶりの寝起き。砂の丘から埴輪の武人が起き上がり、四十秒だけ隣を歩いてくれる。
 * 流れ: 砂が丘に盛り上がる → 丸い目がのぞいて右を見て左を見る → 一息に立ち上がって砂が滝になる → 身震い → 首をかしげる → 胸いっぱいに吸って、低いひと声 → あとは自分で歩き、叩き、鳴り、薙ぐ。
 * 見せ場: 三人称は、丘からのぞく目と、砂をかぶって立つ七ブロックの背。一人称は、目の前の丘と目が合ってから、見上げるまで伸びていく体。倒れたあとの砂山には、小さな踊る埴輪が一つ残る。
 */
public final class SunaKyojin extends Jutsu {
    /** 初めの声が始まる / 響く / 見せ場が終わる（放ってからの tick） */
    public static final int KOE = Haniwa.Waza.OKIRU.owari, HIBIKU = KOE + Haniwa.Waza.KOE.atari, OWARI = 86;
    /** 主から丘の中心まで */
    public static final double HANARE = 5.4;

    public SunaKyojin(Properties p) {
        super(p);
    }

    /** 実体の種類を登録する */
    public static void register(IEventBus bus) {
        Haniwa.register(bus);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize();
        Haniwa.Basho at = Haniwa.basho(ctx, ctx.caster.position(), f, HANARE, true);
        if (at == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.saton.suna_kyojin.semai"));
            return;
        }
        CutGuard.offer(ctx, OWARI + 4);
        Haniwa h = Haniwa.okosu(ctx, at, f);
        ctx.fxOn(h, "okiru").pos(at.pos()).dir(f).scale(at.scale()).range(96).send();
        ctx.fxOn("maku").dir(f).target(h).target(at.pos()).scale(at.scale()).range(96).send();
        ctx.later(Haniwa.ORITATSU, () -> {
            // 降り立った足もと
            if (!h.isAlive()) return;
            for (LivingEntity e : ctx.enemies(h.position(), 4 * at.scale())) Hit.of(ctx).via(h).share(0.16F).from(h.position()).knockback(0.8).launch(0.35).heavy().hitstop(2).effect(NkEffects.STAGGER, 24).apply(e);
        });
    }
}
