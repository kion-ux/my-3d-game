package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.cloth.Cloths;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.item.soubi.Haori;
import dev.kiso.ninkai.item.soubi.HaoriItem;
import dev.kiso.ninkai.item.soubi.Kaburi;
import dev.kiso.ninkai.item.soubi.SoubiItem;
import dev.kiso.ninkai.item.soubi.SoubiItems;
import dev.kiso.ninkai.item.soubi.SoubiSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 装備の見た目の結び付け。立体の模型は tools/nk/content/soubi*.py が作る {@code nk_models/wear/soubi/<品の名>} */
public final class SoubiClient {
    /** 染めていない時の色。藍の忍装束と、萌葱の威糸 */
    private static final int AI = 0xFF303B58, MOEGI = 0xFF30674C;
    /** 灰の絵の基調の明るさ。染料の色が、この明るさの所にそのまま出る（tools/nk/content/soubi_kit.py の PALETTE） */
    private static final float CLOTH = 0.56F, CORD = 0.76F;
    private static final int NAME = 0xE8C46E, ON = 0xD9CDB0, OFF = 0x83838E;

    private SoubiClient() {}

    public static void init(IEventBus modBus) {
        NkWearables.inView("wear/soubi/");
        NkWearables.snugInView("wear/soubi/haori_", 0.74F);
        MeiFx.register();
        for (SoubiItems.Piece p : SoubiItems.ARMOR) {
            EquipmentSlot slot = p.type().getSlot();
            NkWearables.provide((e, out) -> {
                ItemStack s = e.getItemBySlot(slot);
                if (!s.is(p.item().get()) || slot == EquipmentSlot.HEAD && KaburiClient.covers(e)) return;
                boolean under = slot == EquipmentSlot.CHEST && Haori.worn(e) != null;
                // 羽織の下では、陣羽織は脱いで具足だけになり、大きな袖の板は外す
                out.add("wear/soubi/" + (under && p.set() == SoubiSet.JOUNIN ? "jounin_dou" : p.id()), m -> {
                    style(p.set(), s, m);
                    if (p.set() == SoubiSet.KUROGANE) m.visible("sode_r", !under).visible("sode_l", !under);
                });
            });
        }
        NkWearables.provide((e, out) -> {
            HaoriItem h = Haori.worn(e);
            if (h != null) out.add("wear/soubi/haori_" + h.element, HaoriSuso.of(h)::style);
        });
        Cloths.provide((e, out) -> {
            HaoriItem h = Haori.worn(e);
            if (h != null) out.accept(HaoriSuso.of(h).outfit);
            else if (e.getItemBySlot(EquipmentSlot.CHEST).is(SoubiItems.JOUNIN_JINBAORI.get())) out.accept(JinbaoriSuso.OUTFIT);
            if (Kaburi.worn(e).is(SoubiItems.SANDOGASA.get())) out.accept(KasaTare.OUTFIT);
        });
        SoubiFx.register();
        KaburiClient.init();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ItemTooltipEvent.class, SoubiClient::tooltip);
        // 染める布は絵の0枚目に置く
        modBus.addListener(RegisterColorHandlersEvent.Item.class, e -> {
            for (SoubiItems.Piece p : SoubiItems.ARMOR) {
                if (p.set() == SoubiSet.SHINOBI || p.set() == SoubiSet.KUROGANE) e.register((stack, layer) -> layer == 0 ? 0xFF000000 | tint(p.set(), stack) : -1, p.item());
            }
        });
    }

    private static void style(SoubiSet set, ItemStack stack, NkModelInstance m) {
        m.foil = stack.hasFoil();
        switch (set) {
            case SHINOBI -> m.tint("cloth", tint(set, stack));
            case KUROGANE -> {
                m.tint("ito", tint(set, stack));
                m.glow = SoubiFx.flash(m.entity(), SoubiFx.DOUMARU);
            }
            case JOUNIN -> m.glow = SoubiFx.flash(m.entity(), SoubiFx.JINBAORI);
            default -> { }
        }
    }

    /** 灰の絵に掛ける色 */
    static int tint(SoubiSet set, ItemStack stack) {
        return set == SoubiSet.SHINOBI ? over(DyedItemColor.getOrDefault(stack, AI), CLOTH) : over(DyedItemColor.getOrDefault(stack, MOEGI), CORD);
    }

    private static int over(int dye, float base) {
        int r = FastColor.ARGB32.red(dye), g = FastColor.ARGB32.green(dye), b = FastColor.ARGB32.blue(dye);
        float k = Math.min(1F / base, 255F / Math.max(1, Math.max(r, Math.max(g, b))));
        return Mth.floor(r * k) << 16 | Mth.floor(g * k) << 8 | Mth.floor(b * k);
    }

    /** 一式の名と、いま着ている数、揃えた時の働き */
    private static void tooltip(ItemTooltipEvent e) {
        if (!(e.getItemStack().getItem() instanceof SoubiItem i)) return;
        int n = e.getEntity() == null ? 0 : i.set.worn(e.getEntity());
        String key = "tooltip.ninkai.soubi." + i.set.id;
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("tooltip.ninkai.soubi.set", Component.translatable(key), n, 4).withColor(n == 4 ? NAME : OFF));
        dev.kiso.ninkai.client.item.NkTooltips.wrap(Component.translatable(key + ".effect").withColor(n == 4 ? ON : OFF), out);
        List<Component> tip = e.getToolTip();
        tip.addAll(Math.min(1, tip.size()), out);
    }
}
