package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.core.event.JutsuStatsEvent;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 属性の羽織。背の枠（外套と同じ枠）に入り、防具の上から着る。同じ系統の術が一割強くなり、放つと織り柄が光って応える */
public final class Haori {
    private static final float POWER = 1.1F;
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    /** 背の枠の中身は本人にしか配られないので、どの羽織を着ているか（1 から。0=無し）だけを周りにも配る */
    private static final Supplier<AttachmentType<Integer>> LOOK = TYPES.register("haori_look", () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());

    private Haori() {}

    static void init(IEventBus modBus) {
        TYPES.register(modBus);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PlayerTickEvent.Post.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || (p.tickCount + p.getId()) % 4 != 0) return;
            int now = p.isSpectator() ? 0 : 1 + index(Gaitou.stack(p));
            if (p.getData(LOOK) != now) p.setData(LOOK, now);
        });
        bus.addListener(JutsuStatsEvent.class, e -> {
            HaoriItem h = worn(e.caster);
            if (h != null && h.school == e.jutsu.school()) e.power *= POWER;
        });
        bus.addListener(JutsuCastEvent.Post.class, e -> {
            LivingEntity who = e.caster();
            HaoriItem h = worn(who);
            if (h == null || h.school != e.jutsu().school() || !(who.level() instanceof ServerLevel level)) return;
            Fx.on(who, "soubi/haori").params(ordinal(h), e.jutsu().rank().ordinal()).range(48).send();
            NkSounds.play(level, who.position().add(0, 1, 0), voice(h.element), 0.55F, 1F, 0.05F);
        });
    }

    /** 着ている羽織。枠が先、無ければ胴の防具の枠。どちらの側からも、誰に対しても聞ける */
    @Nullable
    public static HaoriItem worn(LivingEntity e) {
        List<HaoriItem> all = SoubiItems.haori();
        if (e instanceof Player p) {
            int i = p.level().isClientSide ? p.getData(LOOK) : 1 + index(Gaitou.stack(p));
            if (i > 0 && i <= all.size()) return all.get(i - 1);
        }
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof HaoriItem h ? h : null;
    }

    public static int ordinal(HaoriItem h) {
        return SoubiItems.haori().indexOf(h);
    }

    private static int index(ItemStack s) {
        return s.getItem() instanceof HaoriItem h ? ordinal(h) : -1;
    }

    /** 模型の名の終わり（homura mio hayate ikazuchi iwao）と、強める系統 */
    static School school(String element) {
        return switch (element) {
            case "homura" -> School.KATON;
            case "mio" -> School.SUITON;
            case "hayate" -> School.FUTON;
            case "ikazuchi" -> School.RAITON;
            default -> School.DOTON;
        };
    }

    private static String voice(String element) {
        return switch (element) {
            case "homura" -> "soubi.haori_homura";
            case "mio" -> "soubi.haori_mio";
            case "hayate" -> "soubi.haori_hayate";
            case "ikazuchi" -> "soubi.haori_ikazuchi";
            default -> "soubi.haori_iwao";
        };
    }
}
