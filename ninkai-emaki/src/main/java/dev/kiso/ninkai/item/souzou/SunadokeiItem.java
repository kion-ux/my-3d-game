package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 刻転の砂時計。返すたびに朝→昼→夕→夜と空が二秒足らずで回る。しゃがんで返せば晴→雨→雷 */
public final class SunadokeiItem extends SouzouItem {
    /** 空が回り切るまで */
    public static final int TURN = 36;
    private static final int[] HOURS = {1000, 6000, 12600, 18000};
    private static final String[] NAMES = {"asa", "hiru", "yuu", "yoru"};
    private static long from, to;
    private static int age = -1;

    public SunadokeiItem(Properties p) {
        super(p);
    }

    @Override
    protected int wait(net.minecraft.world.entity.player.Player p) {
        return p.isShiftKeyDown() ? 16 : TURN + 4;
    }

    @Override
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {
        ServerLevel world = p.server.overworld();
        NkAnim.play(p, "sunadokei_kaesu");
        String said;
        if (sneak) {
            int next = world.isThundering() ? 0 : world.isRaining() ? 2 : 1;
            world.setWeatherParameters(next == 0 ? 12000 : 0, next == 0 ? 0 : 12000, next > 0, next == 2);
            NkSounds.play(p, "souzou.suna_tenki", 1F, 1F);
            Fx.on(p, "souzou/tenki").params(next).range(64).send();
            said = new String[] {"hare", "ame", "kaminari"}[next];
        } else {
            if (age >= 0) return;
            long now = world.getDayTime(), day = Math.floorDiv(now, 24000L) * 24000L;
            int h = (int) (now - day), next = 0;
            // いまの刻の、次の刻へ。必ず先へ進める
            while (next < HOURS.length && HOURS[next] <= h + 60) next++;
            from = now;
            to = next < HOURS.length ? day + HOURS[next] : day + 24000 + HOURS[0];
            age = 0;
            PacketDistributor.sendToAllPlayers(new SouzouNet.SkyTurn(from, to, TURN));
            NkSounds.play(p, "souzou.suna_kaesu", 1F, 1F);
            Fx.on(p, "souzou/kokuten").params(next % 4).range(64).send();
            said = NAMES[next % 4];
        }
        p.displayClientMessage(Component.translatable("message.ninkai.souzou.sora_" + said), true);
    }

    public static float ease(float t) {
        float k = Mth.clamp(t, 0, 1);
        return k * k * k * (k * (k * 6 - 15) + 10);
    }

    static void tick(MinecraftServer server) {
        if (age < 0) return;
        age++;
        server.overworld().setDayTime(from + (long) ((to - from) * (double) ease(age / (float) TURN)));
        if (age < TURN) return;
        age = -1;
        server.forceTimeSynchronization();
    }

    static void reset() {
        age = -1;
    }
}
