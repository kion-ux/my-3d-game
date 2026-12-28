package dev.kiso.ninkai.client.item.buki;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModel;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.item.buki.Buki;
import dev.kiso.ninkai.item.buki.BukiItems;
import dev.kiso.ninkai.item.buki.BukiStyles;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Matrix4f;

/** 武器10種の見た目: 手の中の模型、構え、腰と背の鞘、開く扇、両腕の爪 */
public final class BukiClient {
    /** 手の中に描いている模型。穂先や鎖の付け根の場所を尋ねる */
    static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();
    /** 扇の開き 0..1 */
    private static final Map<NkModelInstance, float[]> OPEN = new WeakHashMap<>();
    private static final Map<LivingEntity, Float> FAN = new WeakHashMap<>();
    private static final Map<String, NkModelInstance> ARMS = new java.util.HashMap<>();
    /** 手に持たず、両腕に着ける得物 */
    private static final java.util.Set<String> TEKKOU = java.util.Set.of("tekkoukagi", "jusshi");

    private BukiClient() {}

    public static void register() {
        for (DeferredItem<Buki> i : BukiItems.ALL) {
            String id = i.getId().getPath();
            NkItemRenderer.register(i, "item/" + id, (stack, holder, ctx, m) -> look(id, holder, ctx, m));
        }
        wield(BukiItems.NINJATOU, "sword", 4.4F).swell(1.12F).overhead();
        wield(BukiItems.KODACHI, "tanto", 0F);
        wield(BukiItems.KATANA, "sword", 4.4F).swell(1.12F).overhead().rest("sword_osame", "sword_run_osame");
        wield(BukiItems.OODACHI, "oomono", 6F);
        wield(BukiItems.KANASAIBOU, "oomono", 5F);
        wield(BukiItems.NAGINATA, "yari", 8F);
        wield(BukiItems.ROKUSHAKU, "yari", 7F);
        wield(BukiItems.KUSARIGAMA, "kusari", 0F);
        wield(BukiItems.TESSEN, "ougi", 0F);
        // 軌跡の白い筋は重い物ほど太い
        MeleeTrails.blade(BukiItems.NINJATOU, 3F, 15F, 0.11F);
        MeleeTrails.blade(BukiItems.KODACHI, 2.5F, 11.5F, 0.13F);
        MeleeTrails.blade(BukiItems.KATANA, 3F, 18F, 0.17F);
        MeleeTrails.blade(BukiItems.OODACHI, 5F, 27F, 0.30F);
        MeleeTrails.blade(BukiItems.NAGINATA, 18F, 33F, 0.30F);
        MeleeTrails.blade(BukiItems.ROKUSHAKU, 7F, 17F, 0.26F);
        MeleeTrails.blade(BukiItems.KANASAIBOU, 8F, 23F, 0.32F);
        // 爪は手に持つ物ではないので、忍モードの外でも構えて着けたまま見せる
        Wield.register(new Wield(s -> s.is(BukiItems.TEKKOUKAGI.get())).stance("kagi_kamae").run("kagi_run").grip(0F));
        NkWearables.provide(BukiClient::wear);
        FirstPerson.LAYERS.add(BukiClient::claws);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ClientTickEvent.Post.class, e -> Kusari.tick());
        MeleeTrails.register(BukiStyles.TEKKOUKAGI.id, ClawTrail::play);
        // 分銅の手は、鎖そのものが筋を引く
        MeleeTrails.register(BukiStyles.KUSARIGAMA.id, cut -> {
            if (cut.move.edge == null) MeleeTrails.common().play(cut);
        });
        BukiFx.register();
    }

    private static Wield wield(DeferredItem<Buki> item, String clips, float grip) {
        Wield w = new Wield(s -> s.is(item.get())).stance(clips + "_kamae").run(clips + "_run").grip(grip).ninja();
        Wield.register(w);
        return w;
    }

    static boolean inHand(ItemDisplayContext ctx) {
        return ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    private static void look(String id, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        boolean hand = holder != null && inHand(ctx);
        if (hand) HELD.put(holder, m);
        switch (id) {
            case "kusarigama" -> m.visible("taba", !hand || !Kusari.live(holder));
            case "tekkoukagi" -> m.visible("root", !hand);
            case "tessen" -> fan(holder, ctx, hand, m);
            default -> { }
        }
    }

    // ------------------------------------------------------------ 鉄扇

    private static void fan(@Nullable LivingEntity holder, ItemDisplayContext ctx, boolean hand, NkModelInstance m) {
        float[] k = OPEN.computeIfAbsent(m, x -> {
            float[] v = {0, 0};
            x.animator.add((mm, motion, time, dt) -> {
                float to = v[1];
                // 開きは速く、行き過ぎてから止まる
                v[0] = Mth.clamp(v[0] + (to - v[0]) * (1 - (float) Math.exp(-dt * (to > v[0] ? 1.5F : 1.1F))), 0, 1);
                float open = v[0] + 0.07F * Mth.sin(v[0] * Mth.PI);
                for (int i = 0; i <= 10; i++) mm.rotate(mm.bone("hone_" + i), -(i - 5) * 14F * open, 0F, 0F);
                for (int i = 0; i < 10; i++) mm.scale(mm.bone("men_" + i), 1F, 0.10F + 0.90F * v[0], 1F);
            });
            return v;
        });
        if (hand) {
            float to = spread(holder);
            Float was = FAN.put(holder, to);
            if (was != null && was != to && !hidden(holder)) NkSounds.play(holder.level(), holder.position(), to > 0 ? "buki.ougi_open" : "buki.ougi_close", 0.7F, 1F);
            k[1] = to;
        } else k[1] = ctx == ItemDisplayContext.FIXED || ctx == ItemDisplayContext.GROUND ? 1F : 0F;
        if (!hand) k[0] = k[1];
    }

    /** いまの所作で扇を開いているか */
    private static float spread(LivingEntity e) {
        HumanAnimator a = HumanAnimator.peek(e);
        if (a == null) return 0F;
        float t = Kusari.time(a, "ougi_hiraki");
        if (!Float.isNaN(t)) return t > 3 && t < 18.5F ? 1F : 0F;
        t = Kusari.time(a, "ougi_2");
        if (!Float.isNaN(t)) return t > 1.2F ? 1F : 0F;
        for (String s : FANNED) if (a.playing(s)) return 1F;
        return 0F;
    }

    private static final String[] FANNED = {"ougi_3", "ougi_4", "ougi_air1", "ougi_air2", "ougi_slam", "ougi_age", "ougi_dash", "ougi_tame_hold", "ougi_tame"};

    // ------------------------------------------------------------ 体に帯びる物

    /** 背や腰に帯びた物の見え方を、毎回直す品（笈の七つ道具: 手にしている一つが、笈から抜けている） */
    private static final Map<String, java.util.function.BiConsumer<LivingEntity, NkModelInstance>> OBIRU = new java.util.HashMap<>();

    public static void obiru(String id, java.util.function.BiConsumer<LivingEntity, NkModelInstance> sugata) {
        OBIRU.put(id, sugata);
    }

    private static void wear(LivingEntity e, NkWearables.Collector out) {
        NinjaStatus s = NinjaStatus.of(e);
        ItemStack hand = e.getMainHandItem();
        Buki held = hand.getItem() instanceof Buki b ? b : null;
        boolean back = s.back != null, hip = false;
        if (held != null) {
            String id = name(held);
            if (TEKKOU.contains(id)) {
                // 夜叉の手甲は、体の部品として着ている
                if (!(e instanceof dev.kiso.ninkai.entity.yasha.Yasha)) out.add("wear/" + id);
            }
            else if (held.scabbard) {
                boolean iai = id.equals("katana") && e instanceof Player && s.ninjaMode;
                var sugata = OBIRU.get(id);
                if (sugata != null) {
                    if (!(e instanceof dev.kiso.ninkai.entity.yasha.Yasha)) out.add("wear/" + id + "_saya", m -> sugata.accept(e, m));
                } else out.add(iai ? e.getMainArm() == HumanoidArm.LEFT ? "wear/katana_iai_l" : "wear/katana_iai" : "wear/" + id + "_saya");
                back |= held.place == Buki.Place.BACK;
                hip = held.place == Buki.Place.HIP;
            }
        }
        for (ResourceLocation r : s.carry) {
            if (!(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(r) instanceof Buki b) || b == held) continue;
            if (b.place == Buki.Place.BACK && back || b.place == Buki.Place.HIP && hip || held != null && held.scabbard && held.place == b.place) continue;
            out.add("wear/" + r.getPath() + "_osame");
        }
    }

    private static String name(Buki b) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(b).getPath();
    }

    // ------------------------------------------------------------ 一人称の爪

    private static void claws(LocalPlayer p, int hand, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
        if (!(p.getMainHandItem().getItem() instanceof Buki b0) || !TEKKOU.contains(name(b0))) return;
        NkModelInstance m = ARMS.computeIfAbsent(name(b0) + hand, k -> new NkModelInstance("wear/" + name(b0)));
        NkModel model = m.model();
        if (model == null) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        String own = hand == 0 ? "_r_" : "_l_";
        // 腕の骨は手首が原点。前腕の骨の原点（肘）まで戻す
        Matrix4f fore = new Matrix4f().translation(0F, dev.kiso.ninkai.client.anim.rig.Rig.LOWER, 0F);
        for (NkModel.Bone b : model.bones) {
            if (b.name.startsWith("forearm_")) m.external(b.index, fore);
            if (b.name.endsWith("_slim") || b.name.endsWith("_wide")) m.visible(b.name, b.name.contains(own) && b.name.endsWith("_slim") == slim);
        }
        m.springsEnabled = false;
        m.updateFrom(NkClock.now(), new Matrix4f(pose.last().pose()), 0F);
        NkDraw.model(m, pose, buffers, light, OverlayTexture.NO_OVERLAY);
    }

    /** 術の間などで手の物をしまっているか */
    static boolean hidden(LivingEntity e) {
        return e.isInvisible() || Bosom.hides(e, e.getMainHandItem());
    }

    static boolean firstPerson(LivingEntity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }
}
