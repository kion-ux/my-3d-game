package dev.kiso.ninkai.dev.soubi;

import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.item.soubi.Haori;
import dev.kiso.ninkai.item.soubi.HaoriItem;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** 装備の見た目を、台本から呼び出す */
public final class SoubiDebug {
    private SoubiDebug() {}

    /** 着ている羽織に、術を放った時の返事をさせる */
    public static void answer() {
        LocalPlayer p = Minecraft.getInstance().player;
        HaoriItem h = p == null ? null : Haori.worn(p);
        if (h != null) FxRegistry.handle(new FxPayload(NkId.of("soubi/haori"), p.position(), new Vec3(0, 1, 0), Vec3.ZERO, 1F, -1, p.getId(), -1, p.getRandom().nextInt(), new float[] {Haori.ordinal(h), 2}));
    }
}
