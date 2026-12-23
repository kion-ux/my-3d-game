package dev.kiso.ninkai.dev.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * まだ実装の無い術と状態異常を、一覧(jutsu_master.json)どおりの中身の無い代役で埋める。HUD の撮影用。
 * 環境変数 {@code NK_DUMMY=1} の時だけ働き、本物が登録されていればそちらを残す。
 */
@EventBusSubscriber(modid = "ninkai_dev", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DummyContent {
    private DummyContent() {}

    static boolean on() {
        return "1".equals(System.getenv("NK_DUMMY"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void register(RegisterEvent e) {
        if (!on()) return;
        e.register(NkJutsu.REGISTRY_KEY, h -> {
            for (JsonElement el : master()) {
                JsonObject o = el.getAsJsonObject();
                ResourceLocation id = NkId.of(o.get("id").getAsString());
                if (!NkJutsu.REGISTRY.containsKey(id)) h.register(id, new Dummy(o));
            }
        });
        e.register(Registries.MOB_EFFECT, h -> {
            String[] ids = {"wet", "paralysis", "chill", "frozen", "bound", "bleed", "scorch", "sealed", "confusion", "terror", "slumber", "stagger", "exhaust"};
            int[] colors = {0x4F9BD8, 0xE8D24A, 0x9FD3E8, 0xCFEFFF, 0xA88A5C, 0xC0302A, 0xE8702A, 0x8A5BC0, 0xC77AB8, 0x5A4A78, 0x6A7AC8, 0xB0A08A, 0x8A8A7A};
            for (int i = 0; i < ids.length; i++) {
                ResourceLocation id = NkId.of(ids[i]);
                if (!net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.containsKey(id)) h.register(id, new MobEffect(MobEffectCategory.HARMFUL, colors[i]) {});
            }
        });
    }

    private static JsonArray master() {
        for (Path p : List.of(Path.of("../../tools/data/jutsu_master.json"), Path.of("tools/data/jutsu_master.json"))) {
            if (!Files.exists(p)) continue;
            try (Reader r = Files.newBufferedReader(p)) {
                return JsonParser.parseReader(r).getAsJsonArray();
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
        }
        return new JsonArray();
    }

    private static final class Dummy extends Jutsu {
        private final String type, name;

        Dummy(JsonObject o) {
            super(props(o));
            type = o.get("type").getAsString();
            name = o.get("name").getAsString();
        }

        private static Properties props(JsonObject o) {
            List<HandSign> s = new ArrayList<>();
            o.getAsJsonArray("signs").forEach(x -> s.add(HandSign.valueOf(x.getAsString())));
            Properties p = Jutsu.props(School.valueOf(o.get("school").getAsString().toUpperCase(Locale.ROOT)), JutsuRank.valueOf(o.get("rank").getAsString()), s.toArray(HandSign[]::new))
                .chakra(o.get("chakra").getAsInt()).cooldown(o.get("cooldown").getAsInt()).pose(o.get("pose").getAsString());
            return switch (o.get("type").getAsString()) {
                case "CHARGE" -> p.charge(40);
                case "CHANNEL" -> p.channel(100, 8F);
                case "TOGGLE" -> p.toggle(2F);
                case "MODE" -> p.mode(2F);
                default -> p;
            };
        }

        @Nullable
        @Override
        public JutsuMode mode() {
            return type.equals("MODE") ? new DummyMode(id(), name) : null;
        }

        @Nullable
        @Override
        public FollowUp followUp() {
            return school() == School.SATON ? new FollowUp("jutsu.ninkai.saton.sabaku_sou", 6, 40, c -> {}) : null;
        }
    }

    private static final class DummyMode extends JutsuMode {
        private final ResourceLocation id;
        private final String name;

        DummyMode(ResourceLocation id, String name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public List<Slot> slots() {
            List<Slot> l = new ArrayList<>();
            for (int i = 1; i <= 3; i++) l.add(new Slot("mode.ninkai_dev.slot" + i, NkId.of("textures/jutsu/mode/" + name + "_" + i + ".png")));
            return l;
        }

        @Override
        public int maxAmmo() {
            return 6;
        }
    }
}
