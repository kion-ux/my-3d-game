package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.hiden.HidenItems;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.jutsu.hiden.sumi.FudeStyle;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 大筆と墨の首巻の見た目。墨の量で穂が染まり、滴り、振れば空に筆跡が残る */
public final class OofudeFx {
    private static final int STAGES = 5;
    /** 墨の量で描き分ける骨の親 */
    private static final String[] HAIR = new String[19];

    static {
        for (int i = 0; i < 16; i++) HAIR[i] = "fusa_" + i;
        for (int i = 0; i < 3; i++) HAIR[16 + i] = "ho_" + (i + 1);
    }

    private static final Map<NkModelInstance, Integer> SHOWN = new WeakHashMap<>();
    /** いま手にしている大筆の模型。穂先の場所を読む */
    private static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();

    private OofudeFx() {}

    public static void register() {
        Wield.register(new Wield(HidenStyle.SUMIZOME::is).stance("fude_kamae").run("fude_run").grip(8F).seal("fude_in"));
        NkItemRenderer.register(HidenItems.OOFUDE, "item/oofude", (stack, holder, ctx, m) -> {
            soak(m, OofudeItem.ink(stack));
            m.visible("himo1", !NkItemRenderer.eye() && !ctx.firstPerson()); // 房は目の前を塞ぐので、一人称では出さない
            if (holder != null && (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) HELD.put(holder, m);
        });
        NkWearables.item(HidenItems.SUMI_NO_KUBIMAKI, EquipmentSlot.HEAD, "wear/sumi_no_kubimaki");
        NkWearables.provide((e, out) -> {
            NinjaStatus s = NinjaStatus.of(e);
            // 手に取った瞬間に背から消す（サーバーの知らせは数tick遅れて来る）
            if (s.back != null && s.back.equals(HidenStyle.SUMIZOME.weapon) && !HidenStyle.SUMIZOME.is(e.getMainHandItem())) out.add("wear/oofude_back", m -> soak(m, s.backInk));
        });
        MeleeTrails.register(FudeStyle.ID, OofudeFx::sweep);
        FxRegistry.register("hiden/oofude/dip", OofudeFx::dip);
        FxRegistry.register("hiden/oofude/wash", OofudeFx::wash);
        FxRegistry.register("hiden/oofude/slam", OofudeFx::slam);
        FxRegistry.register("hiden/oofude/drops", c -> {
            Vec3 at = tip(c.entity());
            if (wet(c.entity()) > 0) SumiInk.drops(c, at == null ? c.pos : at, 0.15F, new Vec3(0, 0.2, 0), 80, 0.05F, 0.22F, 0.05F, 0.11F, 9);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> drip());
    }

    /** 墨の量に合う穂だけを見せる */
    private static void soak(NkModelInstance m, int ink) {
        int stage = ink <= 0 ? 0 : Mth.clamp((ink + 24) / 25, 1, STAGES - 1);
        Integer now = SHOWN.get(m);
        if (now != null && now == stage) return;
        if (now == null) m.onRebind(x -> show(x, SHOWN.getOrDefault(x, 0)));
        SHOWN.put(m, stage);
        show(m, stage);
    }

    private static void show(NkModelInstance m, int stage) {
        for (String b : HAIR) for (int i = 0; i < STAGES; i++) m.visible(b + "_s" + i, i == stage);
    }

    /** 穂先（または首）の場所。描かれていなければ null */
    @Nullable
    static Vec3 spot(@Nullable Entity e, String locator) {
        NkModelInstance m = e instanceof LivingEntity l && HidenStyle.SUMIZOME.wields(l) ? HELD.get(l) : null;
        return m == null || m.model() == null ? null : m.worldPos(locator);
    }

    @Nullable
    static Vec3 tip(@Nullable Entity e) {
        return spot(e, "tip");
    }

    static int wet(@Nullable Entity e) {
        return e instanceof LivingEntity l ? OofudeItem.ink(l.getMainHandItem()) : 0;
    }

    private static FxContext at(Entity e, Vec3 p) {
        return new FxContext(new FxPayload(NkId.of("hiden/oofude/drip"), p, SumiInk.UP, Vec3.ZERO, 1F, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    /** 含ませすぎた墨は、構えているだけで滴る */
    private static void drip() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (LivingEntity e : new ArrayList<>(HELD.keySet())) {
            if (e.isRemoved() || e.level() != mc.level || !HidenStyle.SUMIZOME.wields(e) || wet(e) < 30 || e.getRandom().nextInt(wet(e) > 70 ? 9 : 16) != 0) continue;
            Vec3 p = tip(e);
            if (p == null || p.distanceToSqr(e.position()) > 25 || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(p) > 40 * 40) continue;
            FxContext c = at(e, p);
            SumiInk.drops(c, p, 0.03F, new Vec3(0, -1, 0), 12, 0, 0.03F, 0.05F, 0.10F, 1);
            if (c.random.nextInt(3) == 0) {
                double y = Targets.groundY(c.level, p.x, p.y, p.z, 1, 3);
                if (!Double.isNaN(y)) c.after(6, () -> c.decal(SumiInk.sprite("ink_blot", SumiInk.KOI).lit(0.6F).frameAt(0.5F), new Vec3(p.x, y, p.z), c.rand(0.10F, 0.2F), c.rand(0, 360), 70));
            }
        }
    }

    // ------------------------------------------------------------ 振り

    private static void sweep(MeleeCut cut) {
        if (!cut.move.anim.startsWith("fude")) {
            MeleeTrails.common().play(cut);
            return;
        }
        boolean wet = wet(cut.who) > 0, own = cut.own();
        BrushTrail band = SumiInk.trail(wet, own ? 7 : 11);
        if (own) band.layer(0).alpha(0.25F);
        List<Vec3> shed = new ArrayList<>();
        Vec3[] last = new Vec3[1];
        cut.draw(16, (d, age) -> {
            Vec3 tip = tip(cut.who), neck = spot(cut.who, "kubi");
            if (tip != null && neck != null && age > cut.hit - 3.4F && age < cut.hit + 1.5F) {
                Vec3 hair = tip.subtract(neck);
                if (own) {
                    // 手元の穂は画面の端を通る。筆跡だけ、少し先の目の前の空へ引く
                    Vec3 eye = cut.who.getEyePosition(d.partial()), look = cut.who.getViewVector(d.partial());
                    Vec3 v = neck.lerp(tip, 0.62).subtract(eye).normalize().scale(2.7).add(look.scale(0.5)).add(0, 0.18, 0);
                    // 幅は、目の前の面の中で運びに直角。線に痩せない
                    if (last[0] != null && v.distanceToSqr(last[0]) > 1.0E-3) band.add(d.time(), eye.add(v), v.subtract(last[0]).cross(v), 0.36F);
                    last[0] = v;
                } else
                // 毛の腹が面を擦る。先ほど濃く、付け根は掠れる
                band.add(d.time(), neck.lerp(tip, 0.62), hair, (float) hair.length() * 0.62F);
                if (shed.size() < 8 && (shed.isEmpty() || shed.getLast().distanceToSqr(tip) > 0.5)) {
                    if (wet && !shed.isEmpty()) {
                        Vec3 v = tip.subtract(shed.getLast()).normalize();
                        SumiInk.drops(cut.fx, tip, 0.12F, v.add(0, 0.12, 0), 34, 0.08F, 0.34F, own ? 0.02F : 0.04F, own ? 0.05F : 0.11F, 4);
                    }
                    shed.add(tip);
                }
            } else band.lift();
            band.draw(d);
        });
        if (wet) cut.fx.after(cut.hit, () -> {
            for (int i = 1; i < shed.size(); i += 2) SumiInk.stain(cut.fx, shed.get(i), cut.fx.rand(0.4F, 0.9F), 100);
        });
    }

    /** 叩き伏せた穂から、墨が王冠のように跳ね上がる */
    private static void slam(FxContext c) {
        Entity e = c.entity();
        Vec3 p = tip(e);
        if (p == null) p = c.pos.add(c.dir.scale(1.4));
        double y = Targets.groundY(c.level, p.x, p.y + 1, p.z, 1, 4);
        Vec3 at = new Vec3(p.x, Double.isNaN(y) ? p.y : y, p.z);
        boolean fp = c.mine() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        FxScreen.shake(0.26F, 7, at, 14);
        c.debris(at.add(0, 0.1, 0), SumiInk.UP, 0.9F, 0.24F, 9, 0.09F);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.15, 0)).ring(0.8F, 0.4F).outward().speed(0.08F, 0.2F).drag(0.86F).life(10, 20).size(0.35F, 0.7F).burst(8);
        if (wet(e) <= 0) return;
        FxStyle ink = SumiInk.brush(SumiInk.KOI, 0.8F, 0.05F), wash = SumiInk.brush(SumiInk.USU, 0.8F, 0.10F).alpha(0.7F);
        int seed = c.random.nextInt(999);
        float r = fp ? 1.25F : 1.7F;
        c.draw(11, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.9F) / 3.2F), gone = CoreCurve.smooth((age - 2.5F) / 7.5F);
            SumiInk.crown(d, ink, at, r, k, gone, seed);
            SumiInk.crown(d, wash, at, r * 0.72F, k, gone, seed + 71);
        });
        SumiInk.drops(c, at.add(0, 0.2, 0), 0.4F, SumiInk.UP, 58, 0.16F, 0.58F, 0.05F, 0.16F, fp ? 20 : 34);
        SumiInk.stain(c, at, 2.3F, 170);
        for (int i = 0; i < 5; i++) SumiInk.stain(c, at.add(c.rand(-2.2F, 2.2F), 0, c.rand(-2.2F, 2.2F)), c.rand(0.3F, 0.8F), 130);
    }

    // ------------------------------------------------------------ 墨を含む・流す

    private static void dip(FxContext c) {
        Entity e = c.entity();
        c.every(9, i -> {
            Vec3 p = tip(e);
            if (p == null) return;
            // 気の墨が四方から穂へ寄り、吸われて消える
            c.emit("water_droplet").ramp(SumiInk.KOI).matte().lit(0.35F).at(p).sphere(0.75F, 0.8F).inward().speed(0.05F, 0.11F).attract(() -> tip(e) == null ? p : tip(e), 0.05F, 0.10F).drag(0.9F).life(6, 11).size(0.05F, 0.12F).streak(0.9F).rotation(0, 360).pickFrame().burst(4);
            if (i == 3) SumiInk.mist(c, p, 0.12F, Vec3.ZERO, 0.25F, 0.5F, 3, 0.6F);
            if (i == 6) SumiInk.drops(c, p, 0.10F, new Vec3(0, -0.6, 0), 60, 0.02F, 0.10F, 0.04F, 0.08F, 5);
        });
    }

    /** 水の中へ、墨が煙のように抜けていく */
    private static void wash(FxContext c) {
        Vec3 p = tip(c.entity());
        if (p == null) p = c.pos;
        float k = c.param(0, 1);
        c.emit("ink_cloud").ramp(SumiInk.KOI).matte().lit(0.4F).soft(0.5F).at(p).sphere(0.2F).outward().speed(0.01F, 0.05F).gravity(-0.0006F).drag(0.93F).turbulence(0.006F, 0.6F).life(26, 50).size(0.4F, 0.9F).sizeCurve(Curve.of(0, 0.3F, 1, 1.5F))
            .erode(Curve.of(0, 0.05F, 1, 1)).alpha(0.7F * k, Curve.HOLD_FADE).rotation(-90, 90).burst(3);
    }
}
