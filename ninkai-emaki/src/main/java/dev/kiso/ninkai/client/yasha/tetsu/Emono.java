package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.entity.yasha.tetsu.Nanatsu;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 手の中の道具: どの模型を描くか・罅と折れ・弓の引き・刃の場所 */
final class Emono {
    private static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();

    /** 人が「七つ道具」の、今どれを抜いているか */
    private static final class Ima {
        Dougu dougu = Dougu.NAGINATA;
        long at;
        float hiki;
    }

    private static final Map<LivingEntity, Ima> IMA = new WeakHashMap<>();
    private static final ResourceLocation[] KATA = new ResourceLocation[Dougu.KAZU];
    private static final ResourceLocation OI = NkId.of("item/nanatsudougu");

    static {
        for (int i = 0; i < KATA.length; i++) KATA[i] = NkId.of("item/dougu_" + Dougu.at(i).id);
    }

    private Emono() {}

    /** その者が手にしている道具。夜叉は品に刻まれた通り、人は流れている動きの通り */
    static Dougu motsu(LivingEntity e) {
        if (e instanceof Yasha) return Dougu.te(e).dougu();
        Ima i = IMA.computeIfAbsent(e, k -> new Ima());
        HumanAnimator a = HumanAnimator.peek(e);
        long now = e.level().getGameTime();
        if (a != null) for (int k = 0; k < Dougu.KAZU; k++) for (String s : Nanatsu.ugoki(Dougu.at(k))) if (a.playing(s)) {
            i.dougu = Dougu.at(k);
            i.at = now;
            return i.dougu;
        }
        // 振り終えてしばらくすると、薙刀に戻る
        if (now - i.at > 46) i.dougu = Dougu.NAGINATA;
        return i.dougu;
    }

    @Nullable
    static ResourceLocation kata(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx) {
        boolean hand = ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (!hand || holder == null) return OI;
        Dougu d = motsu(holder);
        return d == Dougu.SUDE ? null : KATA[d.ordinal()];
    }

    /** 毎フレーム: 罅・折れ・継ぎ・弦 */
    static void sugata(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        if (!m.id().getPath().startsWith("item/dougu_")) return;
        Dougu.Te t = Dougu.te(stack);
        int hibi = t == null ? 0 : t.hibi();
        boolean ore = t != null && t.ore(), tsugi = t != null && t.tsugi();
        for (int i = 1; i <= 3; i++) m.visible("hibi" + i, hibi >= i && !ore || tsugi);
        m.visible("saki", !ore);
        m.visible("ore", ore);
        m.color = tsugi ? 0xB0C8DCFF : 0xFFFFFFFF;
        m.glow = tsugi ? 1.6F : 1F;
        if (holder == null) return;
        if (motsu(holder) == Dougu.YUMI) {
            float h = hiku(holder);
            m.visible("te_tsuru", h <= 0.02F);
            m.visible("te_ya", h > 0.02F);
            // 矢は、引いた分だけ手前（+Y）へ下がる
            m.offset(m.bone("te_ya"), 0, 13F * h, 0);
        }
        HELD.put(holder, m);
    }

    /** 弓を引いている割合 0..1。放てば 0 */
    static float hiku(LivingEntity e) {
        HumanAnimator a = HumanAnimator.peek(e);
        if (a == null) return 0;
        float t = toki(a, "tetsu_yumi_hiku");
        if (!Float.isNaN(t)) return t < 6 || t >= 24 ? 0 : 0.05F + 0.95F * sm((t - 7) / 9F);
        t = toki(a, "tetsu_yumi_hanatsu");
        if (!Float.isNaN(t)) return t < 15 || t >= 36 ? 0 : 0.05F + 0.95F * sm((t - 18) / 10F);
        t = toki(a, "tetsu_shi_yumi");
        if (!Float.isNaN(t)) return t < 4 || t >= 18 ? 0 : 0.05F + 0.95F * sm((t - 5) / 7F);
        t = toki(a, "tetsu_tsukiotoshi");
        if (!Float.isNaN(t)) return t < 28 || t >= 64 ? 0 : 0.05F + 0.95F * sm((t - 34) / 14F);
        t = toki(a, "nanatsu_tame");
        if (!Float.isNaN(t)) return t < 4 ? 1 : 0;
        Ima i = IMA.get(e);
        boolean on = a.playing("nanatsu_tame_hold");
        if (i == null) return on ? 1 : 0;
        i.hiki += ((on ? 1 : 0) - i.hiki) * 0.18F;
        return on ? i.hiki : 0;
    }

    private static float sm(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static final Map<String, ResourceLocation> CLIPS = new HashMap<>();

    /** その動きの、今の時刻。流れていなければ NaN */
    private static float toki(HumanAnimator a, String clip) {
        Clip c = ClipLibrary.get(CLIPS.computeIfAbsent(clip, n -> NkId.of("player/" + n)));
        return c == null ? Float.NaN : a.clipTime(c);
    }

    /** 笈の、手にしている道具の所を空にする */
    static void seoi(LivingEntity e, NkModelInstance m) {
        Dougu d = motsu(e);
        for (int i = 0; i < Dougu.KAZU; i++) m.visible("oi_" + i, i != d.ordinal());
    }

    /** 刃の、握りから見た始まりと終わり（px）と、白い筋の太さ。軌跡がその長さで引かれる */
    private static final float[][] HA = {{17, 41, 0.14F}, {13, 22, 0.42F}, {28, 41, 0.12F}, {5, 15, 0.20F}, {24, 38, 0.18F}, {12, 33, 0.36F}, {4, 20, 0.10F}};

    static float[] ha(LivingEntity e) {
        Dougu d = motsu(e);
        return d == Dougu.SUDE ? null : HA[d.ordinal()];
    }

    // ------------------------------------------------------------ 場所

    @Nullable
    static Vec3 spot(@Nullable Entity e, String locator) {
        NkModelInstance m = e instanceof LivingEntity l && l.getMainHandItem().is(YashaItems.NANATSUDOUGU.get()) ? HELD.get(l) : null;
        return m == null || m.model() == null ? null : m.worldPos(locator);
    }

    /** 骨の場所。描かれていなければ胸の前 */
    static Vec3 hone(Entity e, String bone, float partial) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, bone).resolve(partial, p) && !p.view ? p.pos() : e.getPosition(partial).add(0, e.getBbHeight() * 0.7, 0);
    }

    /** 刃の先・真ん中。分からなければ手 */
    static Vec3 saki(Entity e, float partial) {
        Vec3 p = spot(e, "tip");
        return p != null ? p : hone(e, "hand_r", partial);
    }

    /** 手の物の指す方（握りから先へ） */
    static Vec3 muki(Entity e, float partial) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, "item_r").resolve(partial, p) && !p.view ? p.forward() : e.getViewVector(partial);
    }

    static Vec3 naka(Entity e, float partial) {
        Vec3 p = spot(e, "naka");
        return p != null ? p : hone(e, "hand_r", partial);
    }

    static boolean ichininshou(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    static boolean eye() {
        return NkItemRenderer.eye();
    }
}
