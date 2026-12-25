package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.item.hiden.HidenItems;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.jutsu.hiden.hiryuu.YariStyle;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** 緋龍槍の見た目。持ち方・手を離れている間の消し方・緋と金の筆跡 */
public final class HiryuusouFx {
    /** 緋龍流の色。黒 → 臙脂 → 緋 → 橙 → 金 → 白金 */
    static final FxRamp HI = FxRamp.stops(0F, 0x0A0308, 0.07F, 0x22060F, 0.16F, 0x5A0A14, 0.25F, 0xA01418, 0.34F, 0xD62A1C, 0.42F, 0xEE5420, 0.48F, 0xB8641C, 0.56F, 0xD8932C, 0.66F, 0xF2BE4C, 0.78F, 0xFFE59A, 0.90F, 0xFFF7DC, 1F, 0xFFFFFF);
    /** 炎。金の帯を挟まず、緋から橙、白金へ昇る */
    static final FxRamp HONO = FxRamp.stops(0F, 0x16040A, 0.14F, 0x5A0A14, 0.30F, 0xB4161A, 0.46F, 0xE8381C, 0.60F, 0xFF7426, 0.74F, 0xFFB040, 0.87F, 0xFFE59A, 1F, 0xFFFBEA);
    static final FxRamp KIN = FxRamp.stops(0F, 0x3A1408, 0.3F, 0x9A4A14, 0.55F, 0xE8A030, 0.78F, 0xFFDC80, 1F, 0xFFFBE4);

    private static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();
    /** 槍が手を離れている間（ゲームの時刻） */
    private static final Map<LivingEntity, long[]> AWAY = new WeakHashMap<>();

    private HiryuusouFx() {}

    public static void register() {
        Wield.register(new Wield(HidenStyle.HIRYUU::is).stance("hiryuu_kamae").run("hiryuu_run").grip(9F).seal("hiryuu_in"));
        NkItemRenderer.register(HidenItems.HIRYUUSOU, "item/hiryuusou", (stack, holder, ctx, m) -> {
            boolean hand = holder != null && (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
            m.visible("root", !hand || !away(holder));
            if (hand) HELD.put(holder, m);
        });
        NkWearables.provide((e, out) -> {
            NinjaStatus s = NinjaStatus.of(e);
            if (s.back != null && s.back.equals(HidenStyle.HIRYUU.weapon) && !HidenStyle.HIRYUU.is(e.getMainHandItem())) out.add("wear/hiryuusou_back", m -> { });
        });
        MeleeTrails.register(YariStyle.ID, HiryuusouFx::sweep);
        HirinFx.register();
        TentouFx.register();
        TenshouFx.register();
        FxRegistry.register("hiden/hiryuu/taki", TakiFx::rung);
    }

    /** これから from tick 後〜to tick 後まで、手の槍を描かない */
    static void leave(@Nullable Entity e, int from, int to) {
        if (e instanceof LivingEntity l) AWAY.put(l, new long[]{e.level().getGameTime() + from, e.level().getGameTime() + to});
    }

    static void back(@Nullable Entity e) {
        if (e instanceof LivingEntity l) AWAY.remove(l);
    }

    static boolean away(LivingEntity e) {
        long[] w = AWAY.get(e);
        if (w == null) return false;
        long now = e.level().getGameTime();
        if (now >= w[1]) AWAY.remove(e);
        return now >= w[0] && now < w[1];
    }

    /** 槍の場所。tip=穂先 kubi=首 ishi=石突。描かれていなければ null */
    @Nullable
    static Vec3 spot(@Nullable Entity e, String locator) {
        NkModelInstance m = e instanceof LivingEntity l && HidenStyle.HIRYUU.wields(l) && !away(l) ? HELD.get(l) : null;
        Vec3 p = m == null || m.model() == null ? null : m.worldPos(locator);
        return p == null || p.distanceToSqr(e.position()) > 64 ? null : p;
    }

    static boolean eye(FxContext c) {
        return c.mine() && FxAnchor.firstPerson(c.entity());
    }

    /** 宙に浮いた槍。dir=穂先の向き */
    static void spear(FxDraw d, FxModel m, Vec3 at, Vec3 dir, float size, float heat) {
        m.draw(d.at(at).face(dir), size, m.plain().glow(0.06F + 0.5F * heat).bloom(0.2F + 0.6F * heat));
    }

    static BrushTrail hi(float life) {
        BrushTrail t = new BrushTrail(HONO, life);
        t.layer(0).heat(0.42F).glow(0).bloom(0.1F);
        t.layer(1).heat(0.92F).glow(0.12F).bloom(0.35F);
        t.layer(2).heat(1.5F).glow(0.4F).bloom(0.7F);
        return t;
    }

    static BrushTrail kin(float life) {
        BrushTrail t = new BrushTrail(KIN, life);
        t.layer(0).alpha(0);
        t.layer(1).heat(0.95F).glow(0.25F).bloom(0.5F);
        t.layer(2).heat(1.4F).glow(0.5F).bloom(0.8F);
        return t;
    }

    // ------------------------------------------------------------ 振り

    private static void sweep(MeleeCut cut) {
        if (!cut.move.anim.startsWith("hiryuu")) {
            MeleeTrails.common().play(cut);
            return;
        }
        boolean butt = cut.move.anim.equals("hiryuu_5"), stab = cut.move.anim.equals("hiryuu_3") || cut.move.anim.equals("hiryuu_4") || cut.move.anim.equals("hiryuu_dash"), big = cut.move.isFinisher() && cut.move.kind == MeleeMove.Kind.NORMAL, own = cut.own();
        if (stab) {
            thrust(cut, own);
            return;
        }
        // 穂の太い緋、その内側を追う金、反対の端の細い緋
        BrushTrail red = hi(own ? 7 : big ? 14 : 11), gold = kin(own ? 6 : 9), tail = hi(own ? 5 : 8);
        if (own) red.layer(0).alpha(0.3F);
        String head = butt ? "ishi" : "tip", other = butt ? "tip" : "ishi";
        float from = big ? 11.5F : 3.6F;
        Vec3[] last = new Vec3[1];
        cut.draw(16, (d, age) -> {
            Vec3 a = spot(cut.who, head), b = spot(cut.who, other);
            if (a != null && b != null && age > cut.hit - from && age < cut.hit + 1.6F) {
                Vec3 shaft = a.subtract(b).normalize();
                if (own) {
                    Vec3 e = cut.who.getEyePosition(d.partial()), look = cut.who.getViewVector(d.partial());
                    Vec3 v = a.subtract(e).normalize().scale(3.0).add(look.scale(0.4)).add(0, 0.15, 0);
                    if (last[0] != null && v.distanceToSqr(last[0]) > 1.0E-3) {
                        Vec3 across = v.subtract(last[0]).cross(v);
                        red.add(d.time(), e.add(v), across, 0.30F);
                        gold.add(d.time(), e.add(v.scale(0.93)).add(across.normalize().scale(-0.20)), across, 0.07F);
                    }
                    last[0] = v;
                } else {
                    red.add(d.time(), a.subtract(shaft.scale(0.45)), shaft, big ? 0.72F : 0.55F);
                    gold.add(d.time(), a.subtract(shaft.scale(1.25)), shaft, 0.16F);
                    tail.add(d.time(), b, shaft, 0.16F);
                }
            } else {
                red.lift();
                gold.lift();
                tail.lift();
            }
            red.draw(d);
            gold.draw(d);
            tail.draw(d);
        });
        cut.fx.after(cut.hit, () -> {
            Vec3 a = spot(cut.who, head);
            if (a == null) return;
            Vec3 out = cut.who.getForward();
            sparks(cut.fx, a, out, big ? 16 : 7, own ? 0.6F : 1F);
            if (big) HirinFx.ring(cut.fx, cut.who.position().add(0, 0.12, 0), 3.6F, 9, 0.7F, 0);
        });
    }

    /** 突き: 穂先へ集まる緋の筋と、抜けた先に開く小さな輪 */
    private static void thrust(MeleeCut cut, boolean own) {
        float len = cut.move.anim.equals("hiryuu_3") ? 3.0F : 4.2F;
        FxStyle red = FxStyle.tile("fude", "noise").uvA(1, 0.6F).uvB(1, 1).calm(0.2F).ramp(HONO).glow(0.25F).bloom(0.6F).edge(0.30F, 0.34F).edgeSoft(0.12F).soft(0), gold = red.copy().ramp(KIN).glow(0.6F).bloom(0.9F), ring = FxStyle.brushRing(0.82F, 0.12F).ramp(HONO).glow(0.4F).bloom(0.8F).soft(0);
        Vec3[] at = new Vec3[2];
        cut.draw(9, (d, age) -> {
            float u = (age - cut.hit + 1.6F) / 8F;
            if (u < 0) return;
            Vec3 tip = spot(cut.who, "tip"), ishi = spot(cut.who, "ishi");
            if (at[0] == null && tip != null && ishi != null || age < cut.hit + 0.5F && tip != null && ishi != null) {
                at[0] = own ? tip.add(cut.who.getViewVector(d.partial()).scale(1.2)) : tip;
                at[1] = tip.subtract(ishi).normalize();
            }
            if (at[0] == null) return;
            float k = CoreCurve.clamp(1 - u), w = own ? 0.5F : 1F;
            Vec3 front = at[0].add(at[1].scale(0.6 + 1.6 * CoreCurve.out(u))), root = front.subtract(at[1].scale(len * (0.6 + 0.4 * k)));
            if (!own) d.beam(red.heat(0.55F + 0.7F * k).erode(CoreCurve.smooth(u * 1.1F)), root, front, 0.42F * (0.4F + 0.6F * k));
            d.beam(gold.heat(0.7F + 0.8F * k).erode(CoreCurve.smooth(u * 1.3F)), root.lerp(front, 0.3), front, 0.13F * k * w);
            d.push().at(front.subtract(at[1].scale(0.5))).face(at[1]).quad(ring.brush(1, 0.2F).alpha(k).heat(0.6F + 0.6F * k), w * (0.35F + 0.85F * CoreCurve.out(u)), w * (0.35F + 0.85F * CoreCurve.out(u))).pop();
            d.light(front, 5, 0xFF7A30, 1.6F * k);
        });
        cut.fx.after(cut.hit, () -> {
            Vec3 a = spot(cut.who, "tip");
            if (a != null) sparks(cut.fx, a, cut.who.getForward(), 8, own ? 0.6F : 1F);
        });
    }

    /** 緋と金の火の粉。大きさはばらばら、尾を引いて落ちる */
    static void sparks(FxContext c, Vec3 at, Vec3 dir, int n, float k) {
        c.emit(FxStyle.spark()).ramp(HONO).glow(1).bloom(1).at(at).sphere(0.25F).dir(dir, 60).speed(0.10F * k, 0.42F * k).gravity(0.018F).drag(0.93F).life(8, 20).size(0.03F * k, 0.09F * k).sizeCurve(Curve.SHRINK).streak(1.8F).core().burst(n);
        c.emit("fire_ember").ramp(KIN).glow(1).bloom(0.8F).at(at).sphere(0.3F).dir(dir, 80).speed(0.04F * k, 0.2F * k).gravity(-0.002F).turbulence(0.010F, 0.6F).drag(0.94F).life(14, 30).size(0.05F * k, 0.13F * k).sizeCurve(Curve.SHRINK).rotation(0, 360).burst(n / 2);
    }
}
