package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;

/**
 * 体術・巨身・だいだら法師: 踏ん張ると、体が三度に分けて膨れ上がり、背丈24の巨人になる。目も本当にその高さへ上がる。
 * 歩けるのは七歩だけ。足跡は沈んで水が湧き、池になる。左クリックで掌を打ち下ろし、右クリックで木や岩を引き抜いて投げる。
 * 七歩目で「どすん」と腰をおろし、輪の地揺れを残して縮む。F で、歩き切る前に座る。
 *
 * <p>大きさは属性 SCALE で配る（絵も骨も目の高さも付いてくる）。ぶつかる箱だけは人のまま残し、森や坂で引っかからないようにする。
 * 歩みは操作する側が進め（client/jutsu/teiban/DaidaraAruki）、サーバーは動いた分から一歩を読む。
 */
public final class Daidara extends Jutsu {
    public static final ResourceLocation MODE = NkId.of("daidara");
    /** 巨人の背丈が人の何倍か（1.8 → 24） */
    public static final float OO = 24F / 1.8F;
    /** 膨れ始める拍と、それぞれの大きさ。FUKURE は一度に膨れる長さ */
    private static final int[] HAKU = {10, 26, 42};
    private static final float[] SUN = {1, 3, 7, OO};
    public static final int FUKURE = 7, UGOKU = 66;
    /** 一歩: 長さ（ブロック）、tick、足が着く拍、歩数 */
    public static final double HOHABA = 7;
    public static final int ASI = 16, TSUKU = 12, HO = 7;
    /** 掌: 当たる拍と長さ、足もとからの距離 */
    public static final int UTU = 9, UTU_NAGASA = 20;
    public static final double TODOKU = 8.4;
    /** 引き抜いて投げる: 掴む・抜ける・放す・終わり */
    public static final int TUKAMU = 8, NUKU = 14, NAGE = 25, NAGE_NAGASA = 36;
    /** 座る: 尻が着く・縮み始める・縮みきる */
    public static final int DOSUN = 12, CHIJIMU = 40, CHIJIMI = 26;
    /** 池と足跡が残る長さ */
    private static final int IKE = 1200;
    private static final int KAGIRI = 900;
    private static final ResourceLocation FUDA = NkId.of("daidara");

    public Daidara(Properties p) {
        super(p);
        // 箱は人のまま、目だけを巨人の高さへ（両サイド）
        NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, e -> {
            if (!(e.getEntity() instanceof LivingEntity w)) return;
            float k = ookisa(w);
            if (k > 1) e.setNewSize(EntityDimensions.scalable(0.6F, 1.8F).withEyeHeight(1.62F * k));
        });
    }

    /** いま何倍か。だいだら法師でなければ 1（両サイド） */
    public static float ookisa(LivingEntity w) {
        if (w.getAttributes() == null) return 1; // 実体の組み立ての途中
        AttributeInstance a = w.getAttribute(Attributes.SCALE);
        AttributeModifier m = a == null ? null : a.getModifier(FUDA);
        return m == null ? 1 : 1 + (float) m.amount();
    }

    /** 術を放ってから t tick の大きさ。三度、行き過ぎて戻る */
    public static float fukuramu(float t) {
        float k = SUN[0];
        for (int i = 0; i < HAKU.length; i++) {
            float x = (t - HAKU[i]) / FUKURE;
            if (x <= 0) break;
            x = Math.min(1, x);
            float b = 1 + 2.2F * (x - 1) * (x - 1) * (x - 1) + 1.2F * (x - 1) * (x - 1);
            k = Mth.lerp(b, SUN[i], SUN[i + 1]);
        }
        return k;
    }

    /** 膨れる拍 */
    public static int haku(int i) {
        return HAKU[i];
    }

    /** 一歩の中で、体が進んだ割合 */
    public static float susumi(float t) {
        float x = Mth.clamp((t - 1) / 12F, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static final class Kyojin {
        @Nullable JutsuZone karada;
        Vec3 moto = Vec3.ZERO, way = new Vec3(0, 0, 1);
        int now, ho, fumi = -1, te, suwaru = -1, chijimu = -1;
        float size = 1;
        boolean migi, owari;
    }

    // ------------------------------------------------------------ 立つ

    @Override
    public boolean canCast(JutsuContext ctx) {
        LivingEntity w = ctx.caster;
        if (w.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.taijutsu.daidara.noru"));
        Vec3 a = w.position().add(0, 1.5, 0);
        BlockHitResult h = ctx.level.clip(new ClipContext(a, a.add(0, 23, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, w));
        BlockState s = ctx.level.getBlockState(h.getBlockPos());
        return h.getType() == HitResult.Type.MISS || ki(s) || ctx.fail(Component.translatable("jutsu.ninkai.taijutsu.daidara.tenjou"));
    }

    private static boolean ki(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Kyojin k = ctx.data(Kyojin.class, Kyojin::new);
        LivingEntity w = ctx.caster;
        k.moto = w.position();
        k.way = ctx.forward();
        CutGuard.offer(ctx, UGOKU - 2);
        k.karada = JutsuZone.make(ctx, "taijutsu/daidara/karada").cylinder(3, 24).life(1_000_000).fade(24).attach(w).place();
        Mobility.root(w, UGOKU);
        w.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, KAGIRI + 200, 1, false, false, false));
        tuke(w, Attributes.KNOCKBACK_RESISTANCE, 1);
        tuke(w, Attributes.STEP_HEIGHT, 4);
        ctx.soundAt(k.moto, "taijutsu.daidara.jinari", 1.6F, 1F);
        for (int i = 0; i < HAKU.length; i++) {
            int n = i;
            ctx.later(HAKU[i], () -> {
                ctx.soundAt(w.position().add(0, SUN[n + 1], 0), "taijutsu.daidara.fukureru", 1.3F + 0.3F * n, 1.18F - 0.16F * n);
                double r = 2.6 + 2.2 * n;
                for (LivingEntity t : ctx.enemies(w.position().add(0, 0.6, 0), r)) Hit.of(ctx).share(0.16F).from(w.position()).knockback(0.9 + 0.3 * n).launch(0.34 + 0.1 * n).hitstun(12).heavy().flare(0.4).apply(t);
                if (n > 0) harau(ctx, w.position(), w.position(), 1.4 + 1.1 * n, 8 + 8 * n);
            });
        }
        // 踏みしめた両足の下が沈む
        ctx.later(HAKU[2] + 4, () -> {
            Terrain.by(ctx).lasting(IKE).noRim().debris(14, 0.5F).crater(w.position().add(0, -0.1, 0), 4.6, 1.0);
            NkAnim.play(w, "daidara_tatsu_l");
        });
    }

    private static void tuke(LivingEntity w, Holder<Attribute> h, double v) {
        AttributeInstance a = w.getAttribute(h);
        if (a != null) a.addOrUpdateTransientModifier(new AttributeModifier(FUDA, v, AttributeModifier.Operation.ADD_VALUE));
    }

    private static void hazusu(LivingEntity w, Holder<Attribute> h) {
        AttributeInstance a = w.getAttribute(h);
        if (a != null) a.removeModifier(FUDA);
    }

    private static void ookiku(LivingEntity w, Kyojin k, float size) {
        k.size = size;
        if (size > 1.001F) tuke(w, Attributes.SCALE, size - 1);
        else hazusu(w, Attributes.SCALE);
    }

    private static void modosu(LivingEntity w, Kyojin k) {
        ookiku(w, k, 1);
        hazusu(w, Attributes.KNOCKBACK_RESISTANCE);
        hazusu(w, Attributes.STEP_HEIGHT);
        w.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        Mobility.noFall(w, 60);
    }

    // ------------------------------------------------------------ 地面

    /** a から b までの、巨人の足が通る筒の中の木を払う。人の背丈で乗り越えられない物は、低い所だけ抜く */
    private static void harau(JutsuContext ctx, Vec3 a, Vec3 b, double r, double h) {
        List<Terrain.Dab> l = new ArrayList<>();
        Vec3 d = b.subtract(a);
        double len = Math.max(1.0E-3, d.lengthSqr());
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(Math.min(a.x, b.x) - r, Math.min(a.y, b.y) - 1, Math.min(a.z, b.z) - r), BlockPos.containing(Math.max(a.x, b.x) + r, Math.max(a.y, b.y) + h, Math.max(a.z, b.z) + r))) {
            BlockState s = ctx.level.getBlockState(p);
            if (s.isAir()) continue;
            Vec3 c = Vec3.atCenterOf(p);
            double t = Mth.clamp(((c.x - a.x) * d.x + (c.z - a.z) * d.z) / len, 0, 1);
            double x = c.x - a.x - d.x * t, z = c.z - a.z - d.z * t, y = c.y - Math.max(a.y, b.y), off = Math.sqrt(x * x + z * z);
            if (off > r) continue;
            boolean kabe = off < 1.2 && y > 3.6 && y < 7 && !s.getCollisionShape(ctx.level, p).isEmpty();
            if (ki(s) || kabe || y > -0.5 && Terrain.isLight(s)) l.add(new Terrain.Dab(p.immutable(), null, off + y * 0.12));
        }
        if (!l.isEmpty()) Terrain.by(ctx).lasting(IKE).debris(16, 0.5F).spreadSpeed(3).paint(a, l);
    }

    /** 草鞋の形の足跡。縁は一段、土踏まずから先は二段沈み、遅れて水が湧く。鏡になる水面の真ん中を返す */
    private static Vec3 ashiato(JutsuContext ctx, Vec3 at, Vec3 way) {
        Vec3 side = new Vec3(-way.z, 0, way.x);
        List<Terrain.Dab> horu = new ArrayList<>(), doro = new ArrayList<>(), mizu = new ArrayList<>();
        Map<BlockPos, Integer> fukai = new HashMap<>();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            Vec3 c = new Vec3(Math.floor(at.x) + x + 0.5, at.y, Math.floor(at.z) + z + 0.5), d = c.subtract(at);
            double u = d.dot(way) / 3.7, v = d.dot(side) / (2.15 - 0.30 * Math.cos(u * 2.6 + 0.4)), q = u * u + v * v;
            if (q > 1) continue;
            double y = Targets.groundY(ctx.level, c.x, at.y + 0.2, c.z, 2, 3);
            if (Double.isNaN(y) || Math.abs(y - at.y) > 1.6) continue;
            fukai.put(BlockPos.containing(c.x, y - 0.05, c.z), q < 0.60 ? 2 : 1);
        }
        for (var e : fukai.entrySet()) {
            BlockPos top = e.getKey();
            int n = e.getValue();
            double o = Math.sqrt(top.distToCenterSqr(at.x, at.y, at.z));
            for (int i = 0; i < n; i++) horu.add(new Terrain.Dab(top.below(i), null, o + i));
            BlockPos soko = top.below(n);
            if (ctx.level.getBlockState(soko).isCollisionShapeFullBlock(ctx.level, soko)) doro.add(new Terrain.Dab(soko, ctx.random.nextInt(6) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.MUD.defaultBlockState(), o));
            // 水は、まわりが土で囲まれた所にだけ
            if (n == 2) {
                boolean moreru = false;
                for (BlockPos s : List.of(top.below().north(), top.below().south(), top.below().east(), top.below().west())) {
                    Integer m = fukai.get(s.above());
                    if (!(m != null && m == 2) && !ctx.level.getBlockState(s).isCollisionShapeFullBlock(ctx.level, s)) moreru = true;
                }
                if (!moreru) mizu.add(new Terrain.Dab(top.below(), Blocks.WATER.defaultBlockState(), o));
            }
        }
        if (horu.isEmpty()) return at;
        Terrain.by(ctx).lasting(IKE).debris(18, 0.55F).spreadSpeed(6).paint(at, horu);
        if (!doro.isEmpty()) Terrain.by(ctx).lasting(IKE).delay(2).spreadSpeed(6).paint(at, doro);
        if (!mizu.isEmpty()) Terrain.by(ctx).lasting(IKE).delay(9).spreadSpeed(0.35).paint(at, mizu);
        return at;
    }

    // ------------------------------------------------------------ 歩く

    /** 一歩ぶん動いたら、足が着く */
    private static void aruku(JutsuContext ctx, Kyojin k, ServerPlayer p) {
        Vec3 at = p.position(), d = at.subtract(k.moto).multiply(1, 0, 1);
        if (k.fumi < 0) {
            if (d.length() < 0.10 || k.now < k.te || k.ho >= HO) {
                if (k.now < k.te) k.moto = at;
                return;
            }
            if (d.length() > 5) { // 他の力で運ばれた
                k.moto = at;
                return;
            }
            k.fumi = k.now;
            k.te = k.now + ASI;
            k.way = d.normalize();
            k.migi = !k.migi;
            k.ho++;
            CastManager.setAmmo(p, HO - k.ho);
            NkAnim.play(p, asi("daidara_fumu", k));
            ctx.fxOn("aruku").dir(k.way).params(k.ho, k.migi ? 1 : 0).range(128).send();
            ctx.soundAt(at.add(0, 6, 0), "taijutsu.daidara.ageru", 1.2F, 0.96F + 0.02F * k.ho);
            harau(ctx, k.moto, k.moto.add(k.way.scale(HOHABA + 1.5)), 2.6, 15);
            return;
        }
        int t = k.now - k.fumi;
        if (t == TSUKU) {
            Vec3 side = new Vec3(-k.way.z, 0, k.way.x);
            Vec3 at2 = k.moto.add(k.way.scale(HOHABA + 2.2)).add(side.scale(k.migi ? 2.4 : -2.4)), g = ctx.groundOr(new Vec3(at2.x, at.y + 1, at2.z), 3, 8);
            ctx.soundAt(g, "taijutsu.daidara.ashi", 2.0F, 1.02F - 0.02F * k.ho);
            ctx.fx("ashi", g).entity(p).dir(k.way).params(k.ho, k.migi ? 1 : 0).range(128).send();
            for (LivingEntity e : ctx.enemies(g.add(0, 0.6, 0), 8.5)) {
                boolean fumareta = e.position().distanceTo(g) < 3.9;
                Hit.of(ctx).share(fumareta ? 0.42F : 0.12F).from(g).knockback(fumareta ? 0.5 : 0.35).launch(fumareta ? 0.62 : 0.36).stagger(fumareta ? 20 : 8).heavy().flare(0.6).apply(e);
            }
            ashiato(ctx, g, k.way);
            ctx.later(9, () -> ctx.soundAt(g, "taijutsu.daidara.waku", 1.2F, 1F));
        }
        if (t >= ASI) {
            k.fumi = -1;
            k.moto = at;
            if (k.ho >= HO) suwaru(ctx, k, p);
            else tatsu(p, k);
        }
    }

    // ------------------------------------------------------------ 掌

    private static void utsu(JutsuContext ctx, Kyojin k, ServerPlayer p) {
        k.te = k.now + UTU_NAGASA;
        Vec3 f = ctx.forward();
        LivingEntity mato = ctx.enemies(p.position().add(f.scale(TODOKU)), 5.5).stream().min(java.util.Comparator.comparingDouble(e -> e.position().distanceToSqr(p.position().add(f.scale(TODOKU))))).orElse(null);
        Vec3 d = mato == null ? f : mato.position().subtract(p.position()).multiply(1, 0, 1).normalize();
        Vec3 at = ctx.groundOr(p.position().add(d.scale(TODOKU)).add(0, 1, 0), 4, 8);
        NkAnim.play(p, asi("daidara_utsu", k));
        ctx.fx("utsu", at).entity(p).dir(d).range(128).send();
        ctx.soundAt(p.position().add(0, 16, 0), "taijutsu.daidara.ageru", 1.4F, 1.25F);
        ctx.later(UTU, () -> {
            ctx.soundAt(at, "taijutsu.daidara.tataku", 1.9F, 1F);
            for (LivingEntity e : ctx.enemies(at.add(0, 0.6, 0), 8)) {
                boolean shita = e.position().distanceTo(at) < 4.4;
                Hit.of(ctx).share(shita ? 0.55F : 0.18F).from(at).knockback(shita ? 0.4 : 0.8).launch(shita ? 0.5 : 0.4).stagger(shita ? 26 : 8).heavy().guardBreak(1.6F).flare(0.7).apply(e);
            }
            Terrain.by(ctx).lasting(IKE).debris(20, 0.7F).crater(at, 3.7, 1.5);
        });
        ctx.later(UTU_NAGASA, () -> tatsu(p, k));
    }

    /** 前に出ている足に合わせた動きの名 */
    private static String asi(String clip, Kyojin k) {
        return clip + (k.migi ? "_r" : "_l");
    }

    private static void tatsu(LivingEntity p, Kyojin k) {
        if (k.suwaru < 0 && !k.owari) NkAnim.play(p, asi("daidara_tatsu", k));
    }

    // ------------------------------------------------------------ 引き抜いて投げる

    private static void hiku(JutsuContext ctx, Kyojin k, ServerPlayer p) {
        k.te = k.now + NAGE_NAGASA;
        Vec3 me = p.position(), f = ctx.forward();
        BlockPos ne = null;
        double best = 1e9;
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(me.add(-13, -3, -13)), BlockPos.containing(me.add(13, 7, 13)))) {
            BlockState s = ctx.level.getBlockState(q);
            if (!s.is(BlockTags.LOGS)) continue;
            Vec3 d = Vec3.atBottomCenterOf(q).subtract(me).multiply(1, 0, 1);
            double l = d.length();
            if (l < 2.5 || l > 13 || d.dot(f) < l * 0.72) continue;
            double v = Math.abs(l - 8) + (q.getY() - me.y) * 0.5 + (1 - d.dot(f) / l) * 6;
            if (v < best) {
                best = v;
                ne = q.immutable();
            }
        }
        boolean matu = ne != null;
        Vec3 at = matu ? Vec3.atBottomCenterOf(ne) : ctx.groundOr(me.add(f.scale(7.6)).add(0, 1, 0), 4, 8);
        Vec3 way = at.subtract(me).multiply(1, 0, 1).normalize();
        LivingEntity mato = ctx.target(72, 14);
        Vec3 saki = mato != null ? mato.position() : ctx.aimGround(72);
        if (saki.subtract(me).horizontalDistance() < 14) saki = me.add(saki.subtract(me).multiply(1, 0, 1).add(f.scale(0.01)).normalize().scale(14));
        Vec3 ochiru = ctx.groundOr(saki.add(0, 1.5, 0), 4, 20);
        int tobu = tobu(me.distanceTo(ochiru));
        NkAnim.play(p, asi("daidara_hiku", k));
        ctx.fx("hiku", at).entity(p).dir(way).target(ochiru).params(matu ? 1 : 0, tobu).range(160).send();
        BlockPos moto = ne;
        ctx.later(TUKAMU, () -> ctx.soundAt(at, "taijutsu.daidara.hikinuku", 1.7F, matu ? 1F : 0.86F));
        ctx.later(NUKU, () -> {
            if (matu) nuku(ctx, moto);
            Terrain.by(ctx).lasting(IKE).debris(16, 0.8F).noRim().crater(at, matu ? 2.3 : 3.2, matu ? 1.4 : 2.2);
            for (LivingEntity e : ctx.enemies(at.add(0, 0.6, 0), 4)) Hit.of(ctx).share(0.2F).from(at).knockback(0.6).launch(0.6).heavy().apply(e);
        });
        ctx.later(NAGE, () -> ctx.soundAt(p.position().add(0, 18, 0), "taijutsu.daidara.nageru", 1.8F, 1F));
        ctx.detached(NAGE + tobu, 1, 1, x -> {
            ctx.soundAt(ochiru, "taijutsu.daidara.ochiru", 2.2F, matu ? 1.05F : 0.92F);
            for (LivingEntity e : ctx.enemies(ochiru.add(0, 0.8, 0), 7.5)) {
                boolean shita = e.position().distanceTo(ochiru) < 5;
                Hit.of(ctx).share(shita ? 0.68F : 0.3F).from(ochiru).knockback(shita ? 0.9 : 0.7).launch(shita ? 0.8 : 0.5).stagger(shita ? 24 : 10).heavy().guardBreak(1.8F).flare(0.8).apply(e);
            }
            Terrain.by(ctx).lasting(IKE).debris(24, 0.9F).crater(ochiru, matu ? 3.6 : 4.8, matu ? 1.3 : 2.4);
        });
        ctx.later(NAGE_NAGASA, () -> tatsu(p, k));
    }

    /** 投げた物が届くまでの tick */
    private static int tobu(double far) {
        return Mth.clamp((int) Math.round(far / 2.6), 9, 26);
    }

    /** 一本の木を、つながった幹と葉ごと消す */
    private static void nuku(JutsuContext ctx, BlockPos moto) {
        Set<BlockPos> mita = new HashSet<>();
        ArrayDeque<BlockPos> tugi = new ArrayDeque<>();
        List<Terrain.Dab> l = new ArrayList<>();
        tugi.add(moto);
        mita.add(moto);
        while (!tugi.isEmpty() && l.size() < 700) {
            BlockPos q = tugi.poll();
            boolean miki = ctx.level.getBlockState(q).is(BlockTags.LOGS);
            l.add(new Terrain.Dab(q, null, Math.max(0, q.getY() - moto.getY()) * 0.2));
            for (BlockPos n : BlockPos.betweenClosed(q.offset(-1, -1, -1), q.offset(1, 1, 1))) {
                BlockState s = ctx.level.getBlockState(n);
                if (!(miki ? ki(s) : s.is(BlockTags.LEAVES) && n.distManhattan(q) == 1) || Math.abs(n.getX() - moto.getX()) > 6 || Math.abs(n.getZ() - moto.getZ()) > 6) continue;
                BlockPos m = n.immutable();
                if (mita.add(m)) tugi.add(m);
            }
        }
        Terrain.by(ctx).lasting(IKE).debris(12, 0.7F).spreadSpeed(5).paint(Vec3.atCenterOf(moto), l);
    }

    // ------------------------------------------------------------ 座る

    private static void suwaru(JutsuContext ctx, Kyojin k, ServerPlayer p) {
        if (k.suwaru >= 0) return;
        k.suwaru = k.now;
        k.te = Integer.MAX_VALUE;
        if (k.karada != null) k.karada.setParam(1);
        CutGuard.offer(ctx, CHIJIMU + CHIJIMI + 4);
        NkAnim.play(p, "daidara_suwaru");
        Vec3 f = Vec3.directionFromRotation(0, p.getYRot());
        ctx.fxOn("suwaru").dir(f).range(160).send();
        ctx.soundAt(p.position().add(0, 14, 0), "taijutsu.daidara.ageru", 1.6F, 0.8F);
        ctx.later(DOSUN, () -> {
            Vec3 at = ctx.groundOr(p.position().add(f.scale(-1.5)).add(0, 1, 0), 3, 8);
            ctx.soundAt(at, "taijutsu.daidara.dosun", 2.6F, 1F);
            Set<Integer> ukete = new HashSet<>();
            for (int i = 0; i <= 6; i++) {
                double r = 7 + i * 2.2;
                int n = i;
                ctx.detached(i, 1, 1, x -> {
                    for (LivingEntity e : ctx.enemies(at.add(0, 0.6, 0), r)) if (ukete.add(e.getId())) Hit.of(ctx).share(n == 0 ? 0.95F : 0.55F - 0.04F * n).from(at).knockback(1.1).launch(n == 0 ? 1.05 : 0.8 - 0.05 * n).stagger(24).heavy().guardBreak(2F).flare(0.9).apply(e);
                });
            }
            Terrain.by(ctx).lasting(IKE).debris(36, 0.9F).crater(at, 6.2, 1.9);
        });
        ctx.later(CHIJIMU, () -> {
            k.chijimu = k.now;
            if (k.karada != null) k.karada.setParam(2);
            ctx.soundAt(p.position().add(0, 4, 0), "taijutsu.daidara.chijimu", 1.5F, 1F);
        });
    }

    /** 縮んでいく途中の大きさ */
    public static float shibomu(float from, float t, float len) {
        float x = Mth.clamp(t / len, 0, 1);
        return Mth.lerp(1 - (1 - x) * (1 - x) * (1 - x), from, 1);
    }

    @Override
    public JutsuMode mode() { return new Mode(); }

    private static final class Mode extends JutsuMode {
        @Override public ResourceLocation id() { return MODE; }

        @Override public List<Slot> slots() { return List.of(new Slot("mode.ninkai.daidara.slot1", NkId.of("textures/jutsu/mode/daidara_1.png"))); }

        @Override public int maxAmmo() { return HO; }

        @Override
        public void tick(ServerPlayer p, int slot, int ticks) {
            JutsuContext ctx = CastManager.modeContext(p);
            Kyojin k = ctx == null ? null : ctx.data(Kyojin.class);
            if (k == null) return;
            if (k.karada == null || k.karada.isRemoved() || p.isPassenger()) {
                CastManager.exitMode(p);
                return;
            }
            k.now = ticks;
            p.resetFallDistance();
            ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            if (k.chijimu >= 0) {
                int t = ticks - k.chijimu;
                ookiku(p, k, shibomu(OO, t, CHIJIMI));
                if (t >= CHIJIMI) {
                    k.owari = true;
                    CastManager.exitMode(p);
                }
                return;
            }
            if (ticks <= HAKU[2] + FUKURE + 1) ookiku(p, k, fukuramu(ticks));
            if (ticks < UGOKU || k.suwaru >= 0) {
                k.moto = p.position();
                return;
            }
            aruku(ctx, k, p);
            if (k.suwaru < 0 && k.now >= k.te && ticks > KAGIRI) suwaru(ctx, k, p);
        }

        @Nullable
        private static Kyojin aite(ServerPlayer p, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Kyojin k = ctx == null ? null : ctx.data(Kyojin.class);
            return !pressed || k == null || k.now < UGOKU || k.suwaru >= 0 || k.fumi >= 0 || k.now < k.te ? null : k;
        }

        @Override
        public void primary(ServerPlayer p, int slot, boolean pressed) {
            Kyojin k = aite(p, pressed);
            if (k != null) utsu(CastManager.modeContext(p), k, p);
        }

        @Override
        public void secondary(ServerPlayer p, int slot, boolean pressed) {
            Kyojin k = aite(p, pressed);
            if (k != null) hiku(CastManager.modeContext(p), k, p);
        }

        @Override
        public void special(ServerPlayer p, int slot, boolean pressed) {
            Kyojin k = aite(p, pressed);
            if (k != null) suwaru(CastManager.modeContext(p), k, p);
        }

        @Override
        public void exit(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            Kyojin k = ctx == null ? null : ctx.data(Kyojin.class);
            if (k == null) return;
            if (k.karada != null) k.karada.finish();
            NkAnim.stop(p, "daidara_tatsu_r");
            NkAnim.stop(p, "daidara_tatsu_l");
            if (k.owari || k.size <= 1.01F) {
                modosu(p, k);
                return;
            }
            // 途中でやめた: 湯気を立てて、すぐに縮む
            k.owari = true;
            float from = k.size;
            ctx.soundAt(p.position().add(0, 4, 0), "taijutsu.daidara.chijimu", 1.3F, 1.15F);
            ctx.detached(0, 1, 15, t -> {
                p.resetFallDistance();
                if (t >= 14) modosu(p, k);
                else ookiku(p, k, shibomu(from, t + 1, 14));
            });
        }
    }
}
