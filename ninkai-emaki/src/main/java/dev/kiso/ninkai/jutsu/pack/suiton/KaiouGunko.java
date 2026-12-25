package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・海皇・群鯱: 柏手ひとつで半径16の大地を海の丘に変え、術者は足元の水柱に押し上げられる（歩けば柱も付いてくる。しゃがむと水面まで下りる）。
 * 海は沖まで広がり、海の太鼓が一打ちごとに輪の波を走らせる。鯱はその拍に合わせて跳ぶ。
 * 6頭の鯱が12秒のあいだ狩りを続ける。二度、太鼓の連打とともに六頭が一列になって術者を跳び越える（二度目は術者の見ている敵へ次々に落ちる）。
 * 下から獲物を宙へ放り上げ、浮いた獲物は次の鯱が空中で受け止め、皇は上から喰らいついて沈める。
 * 終わりに海が中心へ引き、6頭もろとも巨大な水柱になって噴き上がる。
 */
public final class KaiouGunko extends Jutsu {
    public static final float RADIUS = 16F, PILLAR = 4.4F;
    /** 海が湧くまで / 海の寿命（湧いてから） / 引くのにかかる tick / 柱が立っている tick */
    public static final int RISE = 4, LIFE = 236, DRAW = 18, COLUMN = 34;
    /** 皇が最初に頭上を跳ぶ tick と、その長さ（海が湧いてから） */
    public static final int BREACH = 17, BREACH_LONG = 34;
    /** 鯱の fxParam: 泳ぐ / 跳ぶ / 噛む / 柱を昇る */
    public static final int SWIM = 0, LEAP = 1, BITE = 2, CLIMB = 3, CROSS = 4;
    /** 見た目の海が届く沖の半径 */
    public static final float OKI = 84F;
    /** 術者が水柱に乗ったまま沖へ出られる半径 */
    public static final float ROAM = 42F;
    /** 太鼓の拍。最初の一打ちと間隔 */
    public static final int BEAT0 = 10, BEAT = 20;
    /** 六頭の一列の渡り: 始まる tick 二度 / 一頭ごとの遅れ / 跳んでいる長さ */
    public static final int ROW1 = 50, ROW2 = 150, STEP = 5, CROSS_LONG = 34;
    /** 模型の大きさ（16px を何ブロックにするか）。体長はこの 4.6 倍 */
    private static final float KING = 4.6F, HOST = 2.05F;

    public KaiouGunko(Properties p) {
        super(p);
    }

    /** 海の丘。q=中心からの割合 0..1、open=湧き具合、draw=引き具合。足元の地面からの水面の高さ。演出と判定の両方が使う */
    public static float level(float q, float open, float draw) {
        float c = Mth.cos(Mth.clamp(q, 0, 1) * Mth.HALF_PI);
        return (1.25F + 3.1F * c * c) * open * (1 + 0.55F * draw * c);
    }

    /** 丘の外、沖の水面の高さ */
    public static float off(float r, float open, float draw) {
        float t = Mth.clamp((r - RADIUS) / 16F, 0, 1);
        return level(1, open, draw) - 0.40F * open * t * t * (3 - 2 * t);
    }

    /** 沖の海の半径。丘が湧いた後に外へ走り、引く時は丘へ駆け戻る */
    public static float far(float age, float draw) {
        float t = 1 - Mth.clamp((age - 4) / 34F, 0, 1);
        return Mth.lerp(draw, RADIUS + (OKI - RADIUS) * (1 - t * t * t), 9);
    }

    public static boolean beat(int age) {
        return age >= BEAT0 && age < LIFE - 8 && (age - BEAT0) % BEAT == 0;
    }

    /** 海の半径 */
    public static float reach(float open, float draw) {
        return RADIUS * (0.25F + 0.75F * open) * (1 - 0.60F * draw);
    }

    public static float open(float age) {
        float t = 1 - Mth.clamp(age / 16F, 0, 1);
        return 1 - t * t * t;
    }

    public static float draw(float age) {
        float t = Mth.clamp((age - LIFE) / DRAW, 0, 1);
        return t * t;
    }

    private static final class Shachi {
        JutsuSerpent body;
        float size;
        int id, t, mode, rest;
        double an, orbit;
        int turn;
        @Nullable LivingEntity prey;
        /** 跳躍: 始点・終点・弓なりの高さ・長さ・噛む時の割合 */
        Vec3 s = Vec3.ZERO, e = Vec3.ZERO;
        double arc, kh;
        int T;
        boolean bitten, slam, row;
        /** 一列の渡りで跳ぶ tick */
        int launch = -1;
    }

    private static final class Umi {
        Vec3 at = Vec3.ZERO, fwd = Vec3.ZERO, right = Vec3.ZERO;
        JutsuZone zone;
        final List<Shachi> host = new ArrayList<>();
        /** 空の広さ 0.3..1 */
        float k;
        int cool, round, show;
        boolean column;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Umi u = new Umi();
        u.at = ctx.groundOr(ctx.caster.position().add(0, 0.5, 0), 1, 12);
        u.fwd = ctx.forward();
        LivingEntity prey = ctx.target(RADIUS + 6, 25F);
        if (prey != null) {
            Vec3 d = prey.position().subtract(ctx.caster.position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 1) u.fwd = d.normalize();
        }
        u.right = new Vec3(-u.fwd.z, 0, u.fwd.x);
        u.k = Mth.clamp((float) (room(ctx, u.at) - 3) / 15F, 0.18F, 1);
        if (u.k > 0.7F) CutGuard.offer(ctx, 124);
        ctx.fxOn("call").dir(u.fwd).params(u.k).range(150).send();
        ctx.sound("suiton.kaiou_gunko.call", 1.8F, 1F);
        ctx.later(RISE, () -> {
            u.zone = JutsuZone.make(ctx, "suiton/kaiou_gunko/umi").cylinder(RADIUS, 4).param(u.k).life(LIFE + DRAW + COLUMN + 40).fade(16).onTick(z -> tide(ctx, u, z)).place(u.at);
            ctx.soundAt(u.at, "suiton.kaiou_gunko.rise", 3F, 1F);
            for (LivingEntity t : ctx.enemies(u.at.add(0, 1, 0), RADIUS)) Hit.of(ctx).share(0.12F).from(u.at).knockback(0.35).launch(0.75).effect(NkEffects.WET, 200).heavy().apply(t);
        });
        ctx.later(15, () -> ctx.anim("kaiou_shiki"));
    }

    private static double room(JutsuContext ctx, Vec3 p) {
        Vec3 a = p.add(0, 1.2, 0), b = p.add(0, 24, 0);
        HitResult h = ctx.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        return h.getType() == HitResult.Type.MISS ? 99 : h.getLocation().y - p.y;
    }

    // ------------------------------------------------------------ 海

    private static void tide(JutsuContext ctx, Umi u, JutsuZone z) {
        int age = z.age();
        if (z.ending()) return;
        LivingEntity who = ctx.caster;
        if (!who.isAlive() || who.level() != z.level()) {
            for (Shachi s : u.host) s.body.finish();
            z.finish();
            return;
        }
        float open = open(age), draw = draw(age), reach = reach(open, draw);
        if (age == 5) spawn(ctx, u);
        if (beat(age)) ctx.soundAt(u.at.add(0, 2, 0), "suiton.kaiou_gunko.drum", 3.2F, 1F);
        if (u.k > 0.7F && (age == ROW1 - 28 || age == ROW2 - 13)) for (Shachi s : u.host) {
            s.prey = null;
            s.launch = (age < ROW1 ? ROW1 : ROW2) + STEP * (s.id == 0 ? 5 : s.id - 1);
        }
        if (age == LIFE) {
            ctx.soundAt(u.at, "suiton.kaiou_gunko.draw", 2.6F, 1F);
            if (u.k > 0.7F) CutGuard.offer(ctx, 50);
            for (Shachi s : u.host) {
                s.prey = null;
                set(s, CLIMB);
            }
        }
        if (age == LIFE + DRAW + 3) column(ctx, u);
        if (age >= LIFE + DRAW + COLUMN) {
            z.finish();
            Mobility.noFall(who, 80);
            return;
        }
        float ebb = age < LIFE + DRAW + 6 ? 1 : 1 - (age - LIFE - DRAW - 6) / (COLUMN - 6F);
        carry(who, u, z, reach, open * u.k, draw, ebb);
        if (age < LIFE + DRAW + 3) for (LivingEntity t : ctx.enemies(u.at.add(0, 2, 0), RADIUS + 4)) afloat(ctx, u, t, open, draw, reach, age);
        for (Shachi s : u.host) if (!s.body.isRemoved()) swim(ctx, u, s, age, open, draw);
        if (age >= 14 && age < LIFE - 16) hunt(ctx, u, age);
    }

    /** 術者は水の柱に乗る。プレイヤーの体は本人の画面が持ち上げるので、ここでは飛行の疑いと落下だけを消す */
    private static void carry(LivingEntity who, Umi u, JutsuZone z, float reach, float open, float draw, float ebb) {
        Vec3 d = who.position().subtract(u.at);
        double r = d.horizontalDistance();
        if (r > (u.k > 0.7F && draw <= 0 ? ROAM : reach) + 1.5) return;
        Mobility.noFall(who, 30);
        if (who instanceof ServerPlayer p) {
            ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            return;
        }
        double y = u.at.y + ((r > RADIUS ? off((float) r, open, draw) : level((float) (r / RADIUS), open, draw)) + PILLAR * open) * ebb;
        if (who.getY() < y + 0.4) {
            Vec3 v = who.getDeltaMovement();
            who.setDeltaMovement(v.x * 0.5, Mth.clamp((y - who.getY()) * 0.35, -0.4, 0.7), v.z * 0.5);
            who.hurtMarked = true;
        }
    }

    /** 敵は海に浮かされ、うねりに回される。引く時は中心へ引きずられる */
    private static void afloat(JutsuContext ctx, Umi u, LivingEntity t, float open, float draw, float reach, int age) {
        double x = t.getX() - u.at.x, z = t.getZ() - u.at.z, r = Math.max(0.3, Math.sqrt(x * x + z * z));
        if (r > (draw > 0 || age > 16 ? RADIUS + 3 : reach) || t.getY() < u.at.y - 6) return;
        double top = u.at.y + level((float) (r / RADIUS), open * u.k, draw), y = top - t.getBbHeight() * 0.52;
        if (t.getY() > top + 0.9 && draw <= 0) return;
        double hold = Boss.is(t) ? 0.25 : 1, dy = Mth.clamp((y - t.getY()) * 0.26, -0.34, 0.40), spin = 0.045, in = draw > 0 ? 0.16 + 0.55 * Math.min(1, Math.max(0, r - 4.6) / 5) : r > 11 ? 0.10 : 0.012;
        Vec3 v = t.getDeltaMovement(), want = new Vec3(v.x * 0.72 - z / r * spin - x / r * in, dy, v.z * 0.72 + x / r * spin - z / r * in);
        t.setDeltaMovement(hold < 1 ? v.lerp(new Vec3(want.x, v.y, want.z), hold) : want);
        t.hurtMarked = true;
        t.resetFallDistance();
        if (age % 20 == 7) NkEffects.apply(t, NkEffects.WET, 100, ctx.caster);
    }

    // ------------------------------------------------------------ 鯱

    private static void spawn(JutsuContext ctx, Umi u) {
        for (int i = 0; i < 6; i++) {
            Shachi s = new Shachi();
            s.id = i;
            s.size = (i == 0 ? KING : HOST * (0.88F + 0.09F * (i % 4))) * Math.max(0.5F, u.k);
            s.turn = i % 2 == 0 ? 1 : -1;
            s.orbit = new double[]{20, 8.5, 11, 23, 14, 28}[i];
            s.an = i * Math.PI / 3 + 0.4;
            s.rest = 14 + i * 5;
            Vec3 p = u.at.add(Math.sin(s.an) * s.orbit * 0.6, -s.size * 0.9, Math.cos(s.an) * s.orbit * 0.6);
            s.body = JutsuSerpent.make(ctx, "suiton/kaiou_gunko/shachi").length(4).radius(1).speed(0.6F).scale(s.size).color(i).life(LIFE + 200).fade(12).start(p, new Vec3(Math.cos(s.an) * s.turn, 0, -Math.sin(s.an) * s.turn));
            u.host.add(s);
        }
    }

    private static void set(Shachi s, int mode) {
        s.mode = mode;
        s.t = 0;
        s.body.setParam(mode);
    }

    private static double surface(Umi u, Vec3 p, float open, float draw) {
        float r = (float) p.subtract(u.at).horizontalDistance();
        return u.at.y + (r > RADIUS ? off(r, open * u.k, draw) : level(r / RADIUS, open * u.k, draw));
    }

    private static void swim(JutsuContext ctx, Umi u, Shachi s, int age, float open, float draw) {
        Vec3 pos = s.body.position(), v = s.body.velocity();
        s.t++;
        if (s.rest > 0) s.rest--;
        if (s.launch >= 0 && age >= s.launch && s.mode == SWIM) {
            cross(ctx, u, s, age);
            return;
        }
        // 皇の一跳び: 海の右手から、術者の前の空を横切って左へ落ちる
        if (s.id == 0 && age == BREACH && u.k > 0.5F) {
            s.s = u.at.add(u.fwd.scale(9)).add(u.right.scale(14)).add(0, -4, 0);
            s.e = u.at.add(u.fwd.scale(8)).subtract(u.right.scale(16)).add(0, -5, 0);
            s.body.setPos(s.s);
            s.arc = 18.5 * u.k;
            s.T = BREACH_LONG;
            s.kh = 9;
            s.prey = null;
            s.bitten = true;
            set(s, LEAP);
            ctx.soundAt(u.at.add(u.fwd.scale(9)).add(0, 8, 0), "suiton.kaiou_gunko.song", 4F, 1F);
        }
        if (s.mode == CLIMB) {
            climb(u, s, age, pos);
            return;
        }
        if (s.mode == LEAP || s.mode == BITE || s.mode == CROSS) {
            leap(ctx, u, s, open, draw);
            return;
        }
        Vec3 want;
        double top = surface(u, pos, open, draw), quick = 0.62;
        if (s.prey != null) {
            LivingEntity t = s.prey;
            Vec3 c = Targets.center(t), out = c.subtract(u.at).multiply(1, 0, 1);
            if (!t.isAlive() || t.level() != s.body.level() || out.length() > RADIUS + 5) {
                s.prey = null;
                s.rest = 10;
                return;
            }
            // 獲物の外側へ回り込み、沖から中へ向かって跳ぶ
            out = out.lengthSqr() < 0.5 ? new Vec3(Math.sin(s.an), 0, Math.cos(s.an)) : out.normalize();
            double run = 4.2 + s.size * 1.1;
            Vec3 from = c.add(out.yRot(0.5F * s.turn).scale(run));
            want = new Vec3(from.x, top - s.size * 0.85, from.z);
            quick = 1.15;
            double far = pos.subtract(c).horizontalDistance();
            // 跳ぶのは太鼓の拍か、その裏
            if (s.t > 6 && (age - BEAT0) % (BEAT / 2) == 0 && (want.distanceTo(pos) < 2.2 || far < run * 1.1 && far > run * 0.6 || s.t > 30)) {
                jump(ctx, u, s, c, top);
                return;
            }
        } else {
            // 輪を描いて泳ぐ。背びれと背だけが水を切り、ときどき深く沈む
            double r = pos.subtract(u.at).horizontalDistance();
            s.an = Math.atan2(pos.x - u.at.x, pos.z - u.at.z);
            double a = s.an + s.turn * (3.4 / Math.max(3, s.orbit)), dip = 0.40 + 0.30 * Math.sin(age * 0.075 + s.id * 1.9);
            want = new Vec3(u.at.x + Math.sin(a) * s.orbit, top - s.size * dip, u.at.z + Math.cos(a) * s.orbit);
            if (Math.abs(r - s.orbit) > 5) quick = 0.95;
            // 渡りの前は揃って深く潜る
            if (s.launch - age > 0 && s.launch - age < 12) want = want.add(0, -s.size * 1.5, 0);
        }
        Vec3 d = want.subtract(pos);
        double len = Math.max(1.0E-3, d.length());
        s.body.drive(v.lerp(d.scale(Math.min(quick, len) / len), s.prey == null ? 0.16 : 0.24));
    }

    /** 跳ぶ道を決める。浮いている獲物は空中で受け、水面の獲物は下から放り上げるか、上から喰らいつく */
    private static void jump(JutsuContext ctx, Umi u, Shachi s, Vec3 prey, double top) {
        boolean air = prey.y > top + 1.8;
        s.slam = !air && (s.id == 0 || u.round % 3 == 2);
        s.kh = s.slam ? 0.80 : 0.50;
        s.s = s.body.position();
        aim(u, s, prey);
        s.T = Mth.clamp((int) Math.round(s.e.distanceTo(s.s) / (s.id == 0 ? 0.85 : 0.95)), s.id == 0 ? 18 : 14, s.id == 0 ? 26 : 20);
        s.bitten = false;
        set(s, LEAP);
        ctx.soundAt(s.s.add(0, 1.5, 0), "suiton.kaiou_gunko.leap", s.id == 0 ? 2.6F : 1.7F, s.id == 0 ? 0.72F : 1F);
    }

    /** 一列の渡り。一度目は術者の行く手を横に渡る大きな弧、二度目は背後から術者を跳び越えて、見ている敵へ落ちる */
    private static void cross(JutsuContext ctx, Umi u, Shachi s, int age) {
        int n = s.id == 0 ? 5 : s.id - 1;
        boolean first = age < ROW2 - 20;
        double low = 0.6 - s.size * 1.3, side = n == 5 ? 0 : n % 2 == 0 ? -1.5 : 1.5;
        Vec3 me = ctx.caster.position().subtract(u.at).multiply(1, 0, 1), way, from, to;
        if (me.length() > 9) me = me.normalize().scale(9);
        me = u.at.add(me);
        if (first) {
            way = u.right;
            me = me.add(u.fwd.scale(5 + side));
            from = me.subtract(way.scale(17));
            to = me.add(way.scale(17));
        } else {
            double yaw = ctx.caster.getYRot() * Mth.DEG_TO_RAD;
            way = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            LivingEntity t = ctx.target(RADIUS + 8, 35F);
            double reach = 13;
            if (t != null && t.position().subtract(me).horizontalDistance() > 2) {
                Vec3 d = t.position().subtract(me).multiply(1, 0, 1);
                reach = Mth.clamp(d.length(), 7, 20);
                way = d.normalize();
            }
            Vec3 across = new Vec3(-way.z, 0, way.x).scale(side * 1.3);
            from = me.subtract(way.scale(16)).add(across);
            to = me.add(way.scale(reach + 2.5)).add(across);
        }
        s.s = new Vec3(from.x, u.at.y + low, from.z);
        s.e = new Vec3(to.x, u.at.y + low, to.z);
        s.arc = (s.id == 0 ? 19.5 : 17.5 + 0.5 * (n % 3)) - low;
        s.kh = 9;
        s.T = CROSS_LONG;
        s.prey = null;
        s.bitten = true;
        s.row = true;
        s.launch = -1;
        s.body.setPos(s.s);
        set(s, CROSS);
        ctx.soundAt(u.at.add(0, 3, 0), "suiton.kaiou_gunko.drum", 2.6F, 1.12F + 0.07F * n);
        ctx.soundAt(s.s.add(0, 2, 0), s.id == 0 ? "suiton.kaiou_gunko.song" : "suiton.kaiou_gunko.leap", s.id == 0 ? 3F : 1.8F, s.id == 0 ? 1.1F : 0.95F);
    }

    /** 渡りの一頭が海へ落ちた所。水面ごと敵を叩く */
    private static void crash(JutsuContext ctx, Umi u, Shachi s, Vec3 at) {
        double r = 2.4 + s.size * 0.7;
        for (LivingEntity t : ctx.enemies(at, r + 1)) {
            Vec3 way = s.body.velocity().multiply(1, 0, 1).normalize();
            Hit.of(ctx).share(s.id == 0 ? 0.09F : 0.045F).via(s.body).effect(NkEffects.WET, 160).every("shachi_row", 4).heavy().hitstop(s.id == 0 ? 5 : 2).dir(way).knockback(0.15).launch(s.id == 0 ? 0.95 : 0.4).apply(t);
        }
    }

    private static void aim(Umi u, Shachi s, Vec3 prey) {
        // 口は体の芯より前にあるので、噛む瞬間の芯を少し手前に置く
        Vec3 flat = prey.subtract(s.s).multiply(1, 0, 1);
        double far = Math.max(1.5, flat.length() - s.size * (s.slam ? 1.0 : 0.7));
        Vec3 h = flat.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : flat.normalize();
        s.e = s.s.add(h.scale(far / s.kh));
        s.e = new Vec3(s.e.x, u.at.y + 0.6 - s.size * 1.3, s.e.z);
        double line = Mth.lerp(s.kh, s.s.y, s.e.y);
        s.arc = Math.max(s.size * 1.6, (prey.y + (s.slam ? s.size * 0.5 : 0) - line) / (4 * s.kh * (1 - s.kh)));
        if (s.slam) s.arc = Math.min(s.arc, 9.5);
    }

    private static Vec3 path(Shachi s, double k) {
        return s.s.lerp(s.e, k).add(0, 4 * s.arc * k * (1 - k), 0);
    }

    private static void leap(JutsuContext ctx, Umi u, Shachi s, float open, float draw) {
        double k = s.t / (double) s.T;
        if (!s.bitten && s.prey != null && s.prey.isAlive() && k < s.kh - 0.12) {
            Vec3 c = Targets.center(s.prey).add(s.prey.getDeltaMovement().scale(Math.max(0, (s.kh - k) * s.T * 0.4)));
            if (c.distanceTo(s.body.position()) < 18) aim(u, s, c);
        }
        Vec3 now = path(s, k), was = s.body.position();
        s.body.drive(now.subtract(was));
        if (k > 0.5 && was.y > surface(u, was, open, draw) && now.y <= surface(u, now, open, draw)) {
            ctx.soundAt(now, "suiton.kaiou_gunko.splash", s.id == 0 ? 3F : 1.6F, s.id == 0 ? 0.75F : 1.05F);
            if (s.row) crash(ctx, u, s, now);
        }
        if (!s.bitten && s.prey != null && k >= s.kh - 2.6 / s.T && s.body.fxParam() != BITE) s.body.setParam(BITE);
        if (!s.bitten && k >= s.kh) {
            s.bitten = true;
            bite(ctx, u, s);
        }
        if (s.t >= s.T) {
            s.prey = null;
            s.row = false;
            s.rest = s.id == 0 ? 34 : 20;
            set(s, SWIM);
        }
    }

    private static void bite(JutsuContext ctx, Umi u, Shachi s) {
        Vec3 mouth = s.body.position().add(s.body.velocity().normalize().scale(s.size * 1.6));
        boolean any = false;
        double r = 1.7 + s.size * 0.55;
        for (LivingEntity t : ctx.enemies(mouth, r + 1.2)) {
            if (t != s.prey && Targets.center(t).distanceTo(mouth) > r) continue;
            boolean air = t.getY() > u.at.y + 5;
            Vec3 in = u.at.subtract(t.position()).multiply(1, 0, 1), way = s.body.velocity().multiply(1, 0, 1).normalize();
            Hit h = Hit.of(ctx).share(s.id == 0 ? 0.13F : 0.065F).via(s.body).effect(NkEffects.WET, 160).every("shachi", s.id == 0 ? 0 : 6).heavy().hitstop(s.id == 0 ? 5 : 2);
            // 皇は沈め、群れは放り上げる。沖へ飛ばさず、海の中へ返す
            if (s.slam) h.push(new Vec3(way.x * 0.35, -0.7, way.z * 0.35)).knockback(0);
            else h.dir(in.length() > 9 ? in.normalize() : way).knockback(air ? 0.5 : 0.35).launch(air ? 0.72 : 1.05);
            any |= h.apply(t).landed();
        }
        if (!any) return;
        Fx.at(ctx.level, "suiton/kaiou_gunko/bite", mouth).dir(s.body.velocity().normalize()).scale(s.size).range(90).send();
        ctx.soundAt(mouth, "suiton.kaiou_gunko.bite", s.id == 0 ? 2.4F : 1.6F, s.id == 0 ? 0.78F : 1F);
    }

    /** 海が引く間は中心を巡って集まり、柱が立つと六頭が螺旋を描いて天へ昇る */
    private static void climb(Umi u, Shachi s, int age, Vec3 pos) {
        int up = age - (LIFE + DRAW + 3);
        double a0 = s.id * Math.PI / 3;
        if (up < 0) {
            double k = Mth.clamp((age - LIFE) / (double) DRAW, 0, 1), a = s.an + 0.24, r = Mth.lerp(k, Math.max(5, pos.subtract(u.at).horizontalDistance()), 5.4);
            s.an = a + Mth.wrapDegrees((a0 + age * 0.24 - a) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * 0.25 * k;
            Vec3 want = u.at.add(Math.sin(s.an) * r, 0.4 - s.size * 0.7 * k, Math.cos(s.an) * r), d = want.subtract(pos);
            s.body.drive(d.length() > 1.5 ? d.normalize().scale(1.5) : d);
            return;
        }
        double t = up + 1, a = s.an + 0.115 * t, y = (s.id == 0 ? 27 : 21 + s.id) * u.k * (1 - Math.pow(1 - Math.min(1, t / 26), 2.2)) - s.size * 0.6, r = 5.0 + 0.004 * t * t;
        s.body.drive(u.at.add(Math.sin(a) * r, y, Math.cos(a) * r).subtract(pos));
        if (up == 27) s.body.finish();
    }

    /** 手の空いた鯱に獲物を割り当てる。獲物が少なくても、つねに誰かが襲っている */
    private static void hunt(JutsuContext ctx, Umi u, int age) {
        // 狩りの合間にも、手の空いた一頭が術者の目の前を跳ぶ
        for (Shachi s : u.host) if (s.launch >= 0) return;
        if (age > BREACH + BREACH_LONG + 4 && beat(age)) play(ctx, u);
        if (u.cool-- > 0) return;
        List<LivingEntity> prey = ctx.enemies(u.at.add(0, 2, 0), RADIUS + 1.5);
        if (prey.isEmpty()) return;
        int busy = 0;
        for (Shachi s : u.host) if (s.prey != null) busy++;
        if (busy >= Math.min(4, 2 + prey.size() / 2)) return;
        LivingEntity t = prey.get(u.round % prey.size());
        Shachi best = null;
        double near = 1.0E9;
        for (Shachi s : u.host) {
            if (s.prey != null || s.rest > 0 || s.mode != SWIM || s.id == 0 && age < BREACH + BREACH_LONG + 10) continue;
            double d = s.body.distanceToSqr(t) * (s.id == 0 ? 0.5 : 1);
            if (d < near) {
                near = d;
                best = s;
            }
        }
        if (best == null) return;
        best.prey = t;
        best.t = 0;
        u.round++;
        u.cool = 8;
    }

    /** 術者の見ている先で、潜っていた一頭が海をまたいで跳ぶ。獲物がいなくても海は静まらない */
    private static void play(JutsuContext ctx, Umi u) {
        if (u.k < 0.4F) return;
        double yaw = ctx.caster.getYRot() * Mth.DEG_TO_RAD, look = Math.atan2(-Math.sin(yaw), Math.cos(yaw));
        Vec3 ahead = new Vec3(Math.sin(look), 0, Math.cos(look));
        // 術者の背の側にいる一頭を選び、水の下を通して前へ回す
        Shachi s = null;
        double back = 1.0E9;
        for (Shachi o : u.host) {
            double d = o.body.position().subtract(u.at).dot(ahead);
            if (o.id == 0 || o.prey != null || o.mode != SWIM || d >= back) continue;
            back = d;
            s = o;
        }
        if (s == null) return;
        u.show++;
        double sg = u.show % 2 == 0 ? 1 : -1, a = look + 0.28 * ((u.show % 3) - 1), half = 5.5 + s.size * 1.4, low = 0.6 - s.size * 1.3;
        Vec3 way = new Vec3(Math.cos(a) * sg, 0, -Math.sin(a) * sg), mid = u.at.add(Math.sin(a) * 9.0, low, Math.cos(a) * 9.0);
        s.s = mid.subtract(way.scale(half));
        s.e = mid.add(way.scale(half));
        s.body.setPos(s.s);
        s.arc = (11 + 1.6 * (u.show % 3)) * u.k;
        s.kh = 9;
        s.T = 24;
        s.bitten = true;
        set(s, LEAP);
        ctx.soundAt(s.s.add(0, 1.5, 0), "suiton.kaiou_gunko.leap", 1.4F, 1F);
    }

    // ------------------------------------------------------------ 柱

    private static void column(JutsuContext ctx, Umi u) {
        Fx.at(ctx.level, "suiton/kaiou_gunko/column", u.at).dir(u.fwd).params(u.k).range(170).send();
        ctx.soundAt(u.at, "suiton.kaiou_gunko.column", 4F, 1F);
        ctx.anim("cast_raise");
        for (LivingEntity t : ctx.enemies(u.at.add(0, 2, 0), 10.5)) {
            double r = t.position().subtract(u.at).horizontalDistance();
            Hit.of(ctx).share(r < 8 ? 0.42F : 0.26F).from(u.at).knockback(r < 8 ? 0.35 : 1.2).launch(r < 8 ? 1.35 : 0.7).effect(NkEffects.WET, 260).heavy().hitstop(6).apply(t);
        }
        ctx.detached(16, 1, 1, i -> Flood.soak(ctx, u.at, 13, 0.28F, 340));
    }
}
