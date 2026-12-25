package dev.kiso.ninkai.jutsu.pack.doton;

import net.minecraft.world.entity.player.Player;
import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・岩鎧: 大地から岩の装甲板を呼び寄せ、玄武（亀）の甲を背負った武者鎧に組み上げる。
 * 受けるダメージを大きく減らし、押されない。受け止めるたびに、撃たれた側の板が割れて落ち、しばらくすると新しい板が飛んできてはまる。
 * 重いので足は少し遅いが、跳んで降りるだけで地面が震え、周りの敵の足が止まる。解くと残りの板が四方へ弾け飛ぶ。
 */
public final class Iwayoroi extends Jutsu {
    /** 部位の番号。見た目（IwayoroiFx）と同じ並び */
    public static final int KABUTO = 0, DOU = 1, KOURA = 2, SODE_R = 3, SODE_L = 4, KOTE_R = 5, KOTE_L = 6, KUSAZURI = 7, HAIDATE_R = 8, HAIDATE_L = 9, SUNE_R = 10, SUNE_L = 11, COUNT = 12;
    public static final int ALL = (1 << COUNT) - 1;
    /** この印が立っていれば、残りの板は弾け飛ぶ。無ければその場に崩れ落ちる */
    public static final int CAST_OFF = 1 << COUNT;
    /** すべての板がはまるtick */
    public static final int READY = 24;
    /** 部位ごとの、板がはまるtick。見た目と音が同じ物を使う */
    public static final int[] LOCK = {23, 15, 16, 20, 21, 18, 19, 13, 11, 12, 8, 9};
    /** 割れた板が戻るまで */
    private static final int REGROW = 70;
    private static final int[] FRONT = {DOU, KABUTO, KOTE_R, KOTE_L, HAIDATE_R, HAIDATE_L, SUNE_R, SUNE_L}, BACK = {KOURA, KUSAZURI}, RIGHT = {SODE_R, KOTE_R, HAIDATE_R, SUNE_R}, LEFT = {SODE_L, KOTE_L, HAIDATE_L, SUNE_L};
    private static final String ID = "iwayoroi";
    private static final AttributeModifier HEAVY = new AttributeModifier(NkId.of("iwayoroi_heavy"), -0.14, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier FIRM = new AttributeModifier(NkId.of("iwayoroi_firm"), 1, AttributeModifier.Operation.ADD_VALUE);

    public Iwayoroi(Properties p) {
        super(p);
    }

    private static final class Suit {
        @Nullable JutsuZone plates;
        int mask = ALL;
        final int[] back = new int[COUNT];
        float strain;
        double peak;
        boolean air;
        int quake, clink;
        boolean dirty;
    }

    private static void modify(LivingEntity who, Holder<Attribute> h, AttributeModifier m, boolean on) {
        AttributeInstance a = who.getAttribute(h);
        if (a == null) return;
        a.removeModifier(m.id());
        if (on) a.addTransientModifier(m);
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        Suit s = ctx.data(Suit.class, Suit::new);
        LivingEntity who = ctx.caster;
        s.peak = who.getY();
        s.plates = JutsuZone.make(ctx, "doton/iwayoroi/armor").cylinder(1, 2).param(ALL).life(1_000_000).fade(26).attach(who).place();
        ctx.sound("doton.iwayoroi.don", 1.2F, 1F);
        modify(who, Attributes.MOVEMENT_SPEED, HEAVY, true);
        modify(who, Attributes.KNOCKBACK_RESISTANCE, FIRM, true);
        // 脛から兜へ、噛み合うたびに高くなる
        for (int i = 0; i < COUNT; i++) {
            float up = (LOCK[i] - 8) / 15F;
            ctx.later(LOCK[i], () -> ctx.sound("doton.iwayoroi.lock", 0.62F + 0.3F * up, 0.82F + 0.42F * up));
        }
        ctx.later(READY + 1, () -> ctx.sound("doton.iwayoroi.tie", 1.2F, 1F));
        ctx.later(3, () -> { // 噴き出す岩が周りを払う
            for (LivingEntity t : ctx.enemies(who.position(), 2.4)) Hit.of(ctx).share(0.25F).from(who.position()).knockback(0.7).launch(0.25).apply(t);
        });
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Suit s = ctx.data(Suit.class);
        LivingEntity who = ctx.caster;
        if (s == null || s.plates == null || s.plates.isRemoved()) {
            ctx.endToggle();
            return;
        }
        if (ctx.tick >= 6 && ctx.tick % 10 == 6) Defense.add(who, ID, 24, (w, src, amount) -> guard(ctx, s, src, amount));
        if (s.clink > 0) s.clink--;
        for (int i = 0; i < COUNT; i++) if (s.back[i] > 0 && --s.back[i] == 0) {
            s.mask |= 1 << i;
            s.dirty = true;
            ctx.sound("doton.iwayoroi.lock", 0.6F, 1F);
        }
        if (s.dirty) {
            s.dirty = false;
            s.plates.setParam(s.mask);
        }
        fall(ctx, s, who);
    }

    // ------------------------------------------------------------ 受け止める

    private static float guard(JutsuContext ctx, Suit s, DamageSource src, float amount) {
        if (amount <= 0 || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypeTags.BYPASSES_EFFECTS)) return amount;
        LivingEntity who = ctx.caster;
        int n = Integer.bitCount(s.mask);
        if (n == 0) return amount;
        float left = amount * (1 - 0.62F * (0.35F + 0.65F * n / COUNT));
        s.strain += amount - left;
        Vec3 from = src.getSourcePosition();
        Vec3 d = from == null ? null : from.subtract(Targets.center(who));
        int hit = pick(ctx, s, who, d);
        boolean broke = false;
        while (s.strain > 3.2F && s.mask != 0) {
            s.strain -= 3.2F;
            int i = broke ? pick(ctx, s, who, d) : hit;
            if (i < 0) break;
            s.mask &= ~(1 << i);
            s.back[i] = REGROW + 9 * (COUNT - Integer.bitCount(s.mask));
            s.dirty = broke = true;
            if (s.strain > 9) s.strain = 9; // 大技1発で全部は割れない
        }
        if (broke) ctx.sound("doton.iwayoroi.chip", 1.1F, 1F);
        else if (s.clink == 0) {
            s.clink = 4;
            ctx.sound("doton.iwayoroi.clink", 0.9F, 1F);
        }
        if (hit >= 0) ctx.fxOn("chip").params(hit, broke ? 1 : 0).dir(d == null || d.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : d.normalize()).send();
        return left;
    }

    /** 撃たれた側で残っている板を選ぶ */
    private static int pick(JutsuContext ctx, Suit s, LivingEntity who, @Nullable Vec3 d) {
        int[] side = null;
        if (d != null && d.horizontalDistanceSqr() > 0.01) {
            float yaw = who.yBodyRot * Mth.DEG_TO_RAD;
            double f = -Mth.sin(yaw) * d.x + Mth.cos(yaw) * d.z, r = -Mth.cos(yaw) * d.x - Mth.sin(yaw) * d.z;
            side = Math.abs(f) > Math.abs(r) * 0.8 ? f > 0 ? FRONT : BACK : r > 0 ? RIGHT : LEFT;
        }
        for (int[] set : side == null ? new int[][] {FRONT, BACK} : new int[][] {side, FRONT, BACK, RIGHT, LEFT}) {
            int o = ctx.random.nextInt(set.length);
            for (int k = 0; k < set.length; k++) {
                int i = set[(o + k) % set.length];
                if ((s.mask >> i & 1) != 0) return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------ 着地の震動

    private static void fall(JutsuContext ctx, Suit s, LivingEntity who) {
        if (s.quake > 0) s.quake--;
        if (!who.onGround()) {
            // はしごや飛行でゆっくり降りた分は、落差に数えない
            boolean soft = who.onClimbable() || who.isInWater() || who.isPassenger() || who instanceof Player p && p.getAbilities().flying;
            s.peak = !s.air || soft ? who.getY() : Math.max(s.peak, who.getY());
            s.air = true;
            Mobility.noFall(who, 4);
            return;
        }
        if (!s.air) return;
        s.air = false;
        double drop = s.peak - who.getY();
        if (drop < 0.9 || s.quake > 0 || ctx.tick < READY || who.isInWater()) return;
        s.quake = 14;
        float k = (float) Mth.clamp((drop - 0.9) / 6, 0, 1), r = 2.4F + 3.2F * k;
        Vec3 at = ctx.groundOr(who.position(), 0.5, 1);
        for (LivingEntity t : ctx.enemies(at, r)) if (t.onGround()) Hit.of(ctx).share(0.18F + 0.75F * k).from(at).knockback(0.35 + 0.6 * k).launch(0.22 + 0.4 * k).hitstun(8 + (int) (10 * k)).apply(t);
        if (k > 0.35F) Terrain.by(ctx).debris(6, 0.4F).crater(at, 1.4 + 1.4 * k, 1);
        ctx.fx("quake", at).entity(who).scale(r).params(k).send();
        ctx.soundAt(at, "doton.iwayoroi.quake", 0.8F + 0.7F * k, 1.1F - 0.25F * k);
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Suit s = ctx.data(Suit.class);
        LivingEntity who = ctx.caster;
        modify(who, Attributes.MOVEMENT_SPEED, HEAVY, false);
        modify(who, Attributes.KNOCKBACK_RESISTANCE, FIRM, false);
        Defense.remove(who, ID);
        if (s == null || s.plates == null) return;
        boolean off = !ctx.aborted() && ctx.tick >= READY;
        s.plates.setParam(s.mask | (off ? CAST_OFF : 0));
        s.plates.finish();
        if (ctx.aborted()) return;
        ctx.sound("doton.iwayoroi.off", 1.1F, 1F);
        if (!off) return;
        float full = Integer.bitCount(s.mask) / (float) COUNT;
        ctx.anim("cast_seal_cross");
        for (LivingEntity t : ctx.enemies(Targets.center(who), 3.4)) Hit.of(ctx).share(0.15F + 0.35F * full).from(who.position()).knockback(0.6 + 0.6 * full).launch(0.3).apply(t);
    }
}
