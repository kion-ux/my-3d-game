package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・玻璃の原 一音。
 * 題: 硝子の野。砂鉄の大鏡が日を一点に集め、溶けた砂から桔梗と銀杏が立ち上がり、たった一つの音で砕ける。
 * 流れ: 天を掴む → 砂鉄の大鏡が蓮のように開く → 光の針が渦を描いて砂を溶かす → 硝子の草花と木が芽吹く → 鏡は夕日になって地平に座る → 一輪折って、弾く → 一音の輪が原を砕いていく → 光の雨。
 * 見せ場: 三人称は、沈む大鏡の日を透かして燃える硝子の野と小さな術者。一人称は、目の前の一輪ごしに見る、砕けていく地平。
 *
 * 時刻はすべて放ってからの tick。見た目（HariNoHaraFx・hari.vsh）と動き（player/jutsu_hari_no_hara）も同じ数を読む。
 */
public final class HariNoHara extends Jutsu {
    /** 砂鉄が昇る / 鏡が開き始める / 光を集め始める / 光の針が触れる / 針が描く長さ */
    public static final int NOBORU = 2, HIRAKU = 10, ATSUME = 34, HARI = 44, NUI = 46;
    /** 鏡が夕日になる / 一輪折る / 弾く（一音）/ 終わり */
    public static final int YUUHI = 92, ORU = 118, HAJIKU = 146, OWARI = 206;
    /** 原の広さ、針の渦の巻き数、音の輪の速さ（ブロック/tick） */
    public static final double HIROSA = 20, MAKI = 3, OTO = 1.55;

    private static final class Hara {
        Vec3 at = Vec3.ZERO, f = new Vec3(0, 0, 1);
        Vec3 utau = Vec3.ZERO;
        final Set<Integer> fused = new HashSet<>(), rung = new HashSet<>();
    }

    public HariNoHara(Properties p) {
        super(p);
    }

    /** 原の中の点（正面から測った右・前）を、光の針が通る tick。針は中心から渦を描いて外へ走る */
    public static double tokeru(double right, double ahead) {
        double r = Math.hypot(right, ahead) / HIROSA, th = Math.atan2(right, ahead) / (2 * Math.PI);
        if (th < 0) th += 1;
        double m = Math.round(r * MAKI - th), k = Mth.clamp((Math.max(m, 0) + th) / MAKI, 0, 1.02);
        // 線と線の間は、近い線から熱が伝わる分だけ遅れる
        return HARI + NUI * Math.pow(k, 1 / 1.25) + Math.abs(r - k) * MAKI * 5;
    }

    /** 光の針の先。t=tick、返すのは {右, 前} */
    public static double[] hari(double t) {
        double u = Mth.clamp((t - HARI) / NUI, 0, 1), k = Math.pow(u, 1.25), a = 2 * Math.PI * k * MAKI;
        return new double[] {Math.sin(a) * k * HIROSA, Math.cos(a) * k * HIROSA};
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(32, 7F);
        Vec3 mark = foe == null ? ctx.aimGround(32) : foe.position(), foot = ctx.groundOr(ctx.caster.position().add(0, 0.2, 0), 1, 6);
        Hara n = ctx.data(Hara.class, Hara::new);
        Vec3 way = mark.subtract(foot).multiply(1, 0, 1);
        n.f = way.lengthSqr() < 4 ? ctx.forward() : way.normalize();
        double far = Mth.clamp(way.length(), 9, 16);
        n.at = ctx.groundOr(foot.add(n.f.scale(far)), 5, 8);
        n.fused.clear();
        n.rung.clear();
        CutGuard.offer(ctx, 200);
        ctx.fxOn("hara").pos(n.at).dir(n.f).params((float) far).range(192).send();
        shiku(ctx, n);
        ctx.every(HARI + NUI + 8, 1, t -> tokasu(ctx, n, t));
        ctx.later(HAJIKU, () -> {
            // 弾いた音は、もう術者が倒れても止まらない
            n.utau = ctx.caster.position();
            ctx.detached(0, 1, 30, t -> hibiku(ctx, n, t));
        });
        ctx.later(HAJIKU + 34, () -> ichirin(ctx, n));
    }

    /** 地面が、外へ向かって白い砂に変わる */
    private static void shiku(JutsuContext ctx, Hara n) {
        List<Terrain.Dab> dabs = new ArrayList<>();
        BlockState suna = Blocks.WHITE_CONCRETE_POWDER.defaultBlockState(), kata = Blocks.CALCITE.defaultBlockState();
        int r = (int) HIROSA + 1;
        List<BlockPos> grass = new ArrayList<>();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.hypot(x, z);
                if (d > HIROSA + 0.4 - ctx.random.nextDouble() * 1.8) continue;
                double px = Mth.floor(n.at.x) + x + 0.5, pz = Mth.floor(n.at.z) + z + 0.5, y = Targets.groundY(ctx.level, px, n.at.y + 0.6, pz, 4, 7);
                if (Double.isNaN(y)) continue;
                BlockPos top = BlockPos.containing(px, y - 0.01, pz);
                BlockState now = ctx.level.getBlockState(top);
                // 土の道や耕した土（わずかに低い）も塗る
                if (!now.getFluidState().isEmpty() || !now.isSolid() || now.getCollisionShape(ctx.level, top).max(net.minecraft.core.Direction.Axis.Y) < 0.9) continue;
                for (int h = 1; h < 3; h++) grass.add(top.above(h));
                // 粉は、下が空いている所と水ぎわでは使わない（落ちる・固まる）
                boolean dry = ctx.level.getBlockState(top.below()).isCollisionShapeFullBlock(ctx.level, top.below());
                for (var side : net.minecraft.core.Direction.values()) dry &= ctx.level.getFluidState(top.relative(side)).isEmpty();
                dabs.add(new Terrain.Dab(top, dry ? suna : kata, d));
            }
        }
        if (Terrain.by(ctx).canDestroy()) ctx.later(8, () -> Terrain.sweepLight(ctx.level, ctx.caster, grass, new Vec3(0, 0.12, 0)));
        Terrain.by(ctx).lasting(OWARI + 24).spreadSpeed(1.3).paint(n.at, dabs);
    }

    /** 針が通った所の敵は、溶けた砂に足を取られ、膝まで硝子になる */
    private static void tokasu(JutsuContext ctx, Hara n, int t) {
        if (t < HARI) return;
        Vec3 r = new Vec3(-n.f.z, 0, n.f.x);
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, n.at.add(0, -5, 0), HIROSA, 12)) {
            Vec3 d = e.position().subtract(n.at);
            if (n.fused.contains(e.getId()) || t < tokeru(d.dot(r), d.dot(n.f))) continue;
            n.fused.add(e.getId());
            Hit.of(ctx).share(0.26F).from(e.position()).knockback(0).effect(NkEffects.SCORCH, 60).effect(NkEffects.BOUND, HAJIKU - t + 26).apply(e);
            ctx.fxOn(e, "hiza").params(HAJIKU - t).send();
        }
    }

    /** 一音の輪。触れた所の硝子が砕け、囚われた敵ごと弾ける */
    private static void hibiku(JutsuContext ctx, Hara n, int t) {
        double wa = (t + 1) * OTO;
        for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, n.at.add(0, -5, 0), HIROSA + 1, 14)) {
            if (e.position().subtract(n.utau).horizontalDistance() > wa || !n.rung.add(e.getId())) continue;
            boolean held = n.fused.contains(e.getId());
            Hit.of(ctx).share(held ? 0.84F : 0.6F).from(n.utau).knockback(held ? 1.3 : 0.8).launch(held ? 0.7 : 0.4).heavy().hitstop(4).effect(NkEffects.BLEED, 80).effect(NkEffects.STAGGER, 40).apply(e);
        }
    }

    /** 指をひらくと、一輪だけ本物の硝子の花が足もとへ落ちる */
    private static void ichirin(JutsuContext ctx, Hara n) {
        if (!(ctx.caster instanceof ServerPlayer)) return;
        Vec3 p = ctx.caster.position().add(n.f.scale(0.55)).add(0, 1.05, 0);
        ItemEntity e = new ItemEntity(ctx.level, p.x, p.y, p.z, HariNoHana.ITEM.toStack(), n.f.x * 0.05, 0.05, n.f.z * 0.05);
        e.setPickUpDelay(50);
        ctx.level.addFreshEntity(e);
    }
}
