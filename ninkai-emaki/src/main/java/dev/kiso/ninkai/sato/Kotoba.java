package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.ninja.NinjaData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** 何を言うか。相手の評判・時分・空模様から、台詞の束の名を選ぶ */
final class Kotoba {
    /** 冷たくされる評判と、身内のように迎えられる評判 */
    static final int COLD = -60, WARM = 200;

    private Kotoba() {}

    static int fame(ServerPlayer p, String village) {
        return village.isEmpty() ? 0 : NinjaData.of(p).reputation.getOrDefault(village, 0);
    }

    static String greet(Mob me, ServerPlayer p) {
        int f = fame(p, ((Jumin) me).village());
        if (f <= COLD) return "cold";
        if (f >= WARM && me.getRandom().nextInt(3) != 0) return "warm";
        long t = me.level().getDayTime() % 24000;
        if (me.level().isRaining() && t < 13400) return "greet_rain";
        if (t < 2600 || t > 23200) return "greet_morning";
        return t > 13400 ? "greet_night" : t > 11200 ? "greet_evening" : "greet";
    }

    static String talk(Satobito me, ServerPlayer p) {
        if (me.shigusa() == Shigusa.NEMURU) return "sleepy";
        if (fame(p, me.village()) <= COLD) return "cold";
        int r = me.getRandom().nextInt(100);
        if (me.level().isRaining() && r < 25) return "rain";
        return "talk";
    }

    static String gesture(Satobito me) {
        int r = me.getRandom().nextInt(6);
        if (me.child()) return r < 2 ? "sato_hane" : r < 4 ? "sato_te_furu" : "mise_warau";
        return switch (me.yaku()) {
            case OKAMI -> r < 3 ? "mise_ojigi" : "mise_susumeru";
            case SHISHOU -> r < 2 ? "sato_mitori" : r < 5 ? "sato_unazuku" : "mise_warau";
            case DESHI -> r < 4 ? "sato_rei" : "sato_unazuku";
            default -> new String[] {"sato_unazuku", "sato_unazuku", "mise_warau", "mise_mimiuchi", "sato_yubisasu", "mise_kubifuri"}[r];
        };
    }
}
