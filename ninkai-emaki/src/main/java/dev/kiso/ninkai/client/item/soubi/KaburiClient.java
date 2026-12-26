package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.soubi.Kaburi;
import dev.kiso.ninkai.item.soubi.KaburiItem;
import dev.kiso.ninkai.item.soubi.SoubiItems;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Quaternionf;

/** 面と笠の見た目。頭の横へ上げる動き、目の光、面ごとの小さな目印 */
final class KaburiClient {
    private static final FxRamp KITSUNEBI = FxRamp.stops(0F, 0x0E2A5E, 0.35F, 0x2F7FD0, 0.7F, 0x9FE4F4, 1F, 0xF8FFFF),
        KIN = FxRamp.stops(0F, 0x4A2A0A, 0.35F, 0xB87A22, 0.7F, 0xF4CE72, 1F, 0xFFF8E0), IRON = FxRamp.stops(0F, 0x4A1E0A, 0.3F, 0xC2581A, 0.65F, 0xFFC25A, 1F, 0xFFF6DC),
        HANE = FxRamp.stops(0F, 0x07070E, 0.5F, 0x1C2034, 1F, 0x5C6A92), IBUKI = FxRamp.stops(0F, 0x2A0608, 0.4F, 0x8A1A14, 0.75F, 0xE0502A, 1F, 0xFFC890);
    private static final Map<Entity, FxNode> LAMPS = new WeakHashMap<>();

    /** 面の上げ下げ。0=顔 1=頭の横。ばねで行き過ぎてから収まる */
    private static final class Tilt {
        private static final Map<NkModelInstance, Tilt> ALL = new WeakHashMap<>();
        boolean side, fresh = true;
        float at, speed;
        private final Quaternionf q = new Quaternionf();

        static void set(NkModelInstance m, boolean side) {
            Tilt t = ALL.computeIfAbsent(m, k -> {
                Tilt n = new Tilt();
                m.animator.add((model, motion, time, dt) -> n.apply(model, dt));
                return n;
            });
            t.side = side;
            if (t.fresh) t.at = side ? 1F : 0F;
            t.fresh = false;
        }

        void apply(NkModelInstance m, float dt) {
            int bone = m.bone("men");
            float to = side ? 1F : 0F;
            for (float left = Math.min(dt, 4F); left > 0F; left -= 0.25F) {
                float h = Math.min(left, 0.25F);
                speed += (to - at) * 0.34F * h;
                speed *= (float) Math.pow(0.52, h);
                at += speed * h;
            }
            if (bone < 0) return;
            // 顔から少し浮かせ、額の上を回して、左の耳の上へ斜めに載せる
            float k = Mth.clamp(at, -0.08F, 1.08F), lift = Mth.sin(Mth.clamp(k, 0F, 1F) * Mth.PI);
            q.identity().rotateY(k * 1.53F).rotateZ(k * -0.30F).rotateX(k * 0.12F - lift * 0.45F);
            m.setRotation(bone, q);
            m.offset(bone, -0.35F * k, 1.7F * k + 1.6F * lift, 0.7F * k - 0.8F * lift);
        }
    }

    private KaburiClient() {}

    static void init() {
        NkWearables.provide((e, out) -> {
            ItemStack a = e instanceof Player p ? Kaburi.slot(p) : ItemStack.EMPTY, h = e.getItemBySlot(EquipmentSlot.HEAD);
            if (!a.isEmpty()) add(out, a);
            // 面を頭の枠に、笠を面の枠に、のように重ねて着けられる。同じ被り方どうしは枠の方だけ
            if (h.getItem() instanceof KaburiItem k && !(a.getItem() instanceof KaburiItem o && o.style == k.style)) add(out, h);
        });
        KaburiSlot.init();
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PlayerInteractEvent.RightClickEmpty.class, e -> {
            if (e.getEntity() instanceof LocalPlayer p && p.isSecondaryUseActive() && p.getMainHandItem().isEmpty() && p.getOffhandItem().isEmpty()) KaburiSlot.flip(p);
        });
        bus.addListener(RenderNameTagEvent.class, e -> {
            if (e.getEntity() instanceof Player p && Kaburi.wearing(p, SoubiItems.YAMAOKA_ZUKIN)) e.setCanRender(TriState.FALSE);
        });
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        FxRegistry.register("soubi/kitsunebi", KaburiClient::lamp);
        FxRegistry.register("soubi/oni", KaburiClient::breath);
        FxRegistry.register("soubi/okina", KaburiClient::motes);
        FxRegistry.register("soubi/hyottoko", KaburiClient::puff);
        FxRegistry.register("soubi/karasu", KaburiClient::feather);
        FxRegistry.register("soubi/hachigane", KaburiClient::clang);
    }

    private static void add(NkWearables.Collector out, ItemStack s) {
        KaburiItem k = (KaburiItem) s.getItem();
        out.add("wear/soubi/" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(k).getPath(), m -> {
            m.foil = s.hasFoil();
            if (k.style == KaburiItem.Style.MEN) Tilt.set(m, KaburiItem.side(s));
            m.glow = eyes(m.entity(), k);
        });
    }

    /** 面の目の光。鬼面は手負いで燃える */
    private static float eyes(Entity e, KaburiItem k) {
        if (k == SoubiItems.ONI_MEN.get()) return e instanceof LivingEntity l && l.getHealth() <= l.getMaxHealth() * 0.5F ? 0.85F + 0.15F * Mth.sin(e.tickCount * 0.35F) : 0.18F;
        if (k == SoubiItems.KITSUNE_MEN.get()) return dark(e) ? 0.8F : 0.2F;
        return 0.35F;
    }

    /** 兜を隠すか。笠は頭の上を占める */
    static boolean covers(LivingEntity e) {
        return e instanceof Player p && Kaburi.slot(p).getItem() instanceof KaburiItem k && k.style != KaburiItem.Style.MEN;
    }

    private static boolean dark(Entity e) {
        if (e == null) return false;
        // クライアントの Level.getSkyDarken() は昼のまま動かないので、日の高さから出す
        float day = Mth.clamp(Mth.cos(e.level().getTimeOfDay(1F) * Mth.TWO_PI) * 2F + 0.5F, 0F, 1F);
        return e.level().getMaxLocalRawBrightness(BlockPos.containing(e.getEyePosition()), (int) ((1F - day) * 11F)) <= 7;
    }

    private static void play(String id, Entity e, Vec3 at, Vec3 dir) {
        FxRegistry.handle(new FxPayload(NkId.of(id), at, dir, Vec3.ZERO, 1F, -1, e.getId(), -1, e.level().random.nextInt(), new float[0]));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p.isSpectator() || p.isInvisible() || p.distanceToSqr(mc.player) > 32 * 32) continue;
            ItemStack s = Kaburi.worn(p);
            if (s.isEmpty()) continue;
            if (s.is(SoubiItems.KITSUNE_MEN.get())) {
                FxNode lamp = LAMPS.get(p);
                if ((lamp == null || !lamp.alive()) && dark(p)) play("soubi/kitsunebi", p, p.getEyePosition(), p.getLookAngle());
            } else if (s.is(SoubiItems.ONI_MEN.get())) {
                if (p.getHealth() <= p.getMaxHealth() * 0.5F && p.tickCount % 26 == 0 && !FxAnchor.firstPerson(p)) play("soubi/oni", p, p.getEyePosition(), p.getLookAngle());
            } else if (s.is(SoubiItems.OKINA_MEN.get())) {
                boolean still = p.getX() == p.xo && p.getZ() == p.zo && p.onGround();
                if (still && p.tickCount % 22 == 0 && !p.swinging) play("soubi/okina", p, p.position(), new Vec3(0, 1, 0));
            }
        }
    }

    // ------------------------------------------------------------ 目印

    /** 狐火。青白い火がふたつ、肩の後ろを漂って足もとを照らす */
    private static void lamp(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxStyle fire = FxStyle.sprite("fire_onibi").ramp(KITSUNEBI).heat(0.95F).glow(1).bloom(0.6F), core = FxStyle.sprite("light_glow").ramp(KITSUNEBI).heat(0.7F).glow(1).bloom(0.4F);
        float[] life = {0F, 0F};
        FxNode[] self = new FxNode[1];
        self[0] = c.draw(-1, (d, t, age) -> {
            boolean on = e.isAlive() && !e.isInvisible() && Kaburi.wearing(e, SoubiItems.KITSUNE_MEN) && dark(e);
            float dt = Math.min(2F, age - life[1]);
            life[1] = age;
            life[0] = Mth.clamp(life[0] + (on ? 0.08F : -0.06F) * dt, 0F, 1F);
            if (life[0] <= 0F && age > 4F) {
                self[0].kill();
                return;
            }
            float yaw = Mth.rotLerp(d.partial(), e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD, k = CoreCurve.out(life[0]);
            Vec3 at = e.getPosition(d.partial());
            for (int i = 0; i < 2; i++) {
                float s = i == 0 ? 1F : -1F, a = yaw + s * 1.95F + 0.25F * Mth.sin(age * 0.05F + i * 2F), r = 0.85F + 0.10F * Mth.sin(age * 0.07F + i);
                Vec3 p = at.add(-Mth.sin(a) * r, 1.55 + 0.12 * Mth.sin(age * 0.09F + i * 2.6F) + (i == 0 ? 0.16 : 0), Mth.cos(a) * r);
                float z = (i == 0 ? 0.30F : 0.24F) * k;
                d.billboard(core.alpha(0.45F * k), p, z * 1.5F, 0);
                d.billboard(fire.frame((age * 0.9F + i * 7) % 24F).alpha(k), p.add(0, z * 0.35, 0), z, 8F * Mth.sin(age * 0.13F + i));
                d.light(p, 5.5F * k, 0x7FD0F0, 0.9F * k * (0.94F + 0.06F * Mth.sin(age * 0.6F + i)));
            }
        });
        LAMPS.put(e, self[0]);
    }

    /** 鬼面の息 */
    private static void breath(FxContext c) {
        Vec3 at = c.pos.add(c.dir.scale(0.42)).add(0, -0.22, 0);
        c.emit("smoke_poof").ramp(IBUKI).heat(0.75F).glow(0.5F).soft(0.2F).at(at).sphere(0.03F).dir(c.dir, 22).speed(0.04F, 0.09F).drag(0.88F).lift(0.002F).life(9, 16).size(0.05F, 0.12F)
            .sizeCurve(Curve.of(0, 0.4F, 0.5F, 1, 1, 1.4F)).erode(Curve.of(0, 0.1F, 0.4F, 0.35F, 1, 1)).burst(5);
    }

    /** 翁面。足もとから淡い金の粒がゆっくり昇る */
    private static void motes(FxContext c) {
        c.emit(FxStyle.sprite("light_glow").ramp(KIN).heat(0.9F).glow(1).bloom(0.4F)).at(c.pos.add(0, 0.1, 0)).ring(0.55F, 0.25F).upward(10).speed(0.012F, 0.03F).lift(0.0008F).drag(0.98F).turbulence(0.004F, 0.6F)
            .life(26, 44).size(0.02F, 0.045F).burst(3);
    }

    /** 火男面。口から灰まじりの息をひと吹き */
    private static void puff(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Vec3 look = e.getLookAngle(), at = e.getEyePosition().add(look.scale(0.5)).add(0, -0.18, 0);
        c.emit("smoke_poof").ramp(FxRamp.stops(0F, 0x2A2622, 0.5F, 0x8C847A, 1F, 0xE8E2D6)).matte().soft(0.3F).at(at).sphere(0.03F).dir(look, 16).speed(0.10F, 0.22F).drag(0.82F).life(12, 22).size(0.10F, 0.24F)
            .sizeCurve(Curve.of(0, 0.35F, 0.5F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.5F, 0.25F, 1, 1)).burst(9);
    }

    /** 烏面。敵のいる側に、黒い羽が三枚はらりと舞う */
    private static void feather(FxContext c) {
        c.emit(FxStyle.sprite("feather").ramp(HANE).heat(0.7F).glow(0).lit(0.6F)).at(c.pos).sphere(0.22F).dir(c.dir, 50).speed(0.02F, 0.05F).gravity(0.006F).drag(0.93F).turbulence(0.02F, 0.8F)
            .life(26, 40).size(0.07F, 0.12F).burst(4);
    }

    private static void clang(FxContext c) {
        c.emit(FxStyle.spark()).ramp(IRON).heat(1.1F).glow(1).at(c.pos).sphere(0.05F).dir(c.dir, 75).speed(0.10F, 0.30F).gravity(0.035F).drag(0.92F).bounce(0.4F).streak(2F).life(6, 13).size(0.02F, 0.04F).burst(10);
    }
}
