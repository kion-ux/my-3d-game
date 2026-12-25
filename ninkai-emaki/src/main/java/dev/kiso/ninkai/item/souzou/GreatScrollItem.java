package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** 万術の大絵巻。押し頂いて {@link #HOLD} tick、手を離れて広がり、在る限りの術を授ける。儀そのものは {@link GreatRite} */
public final class GreatScrollItem extends SouzouItem {
    /** 押し続ける長さ */
    public static final int HOLD = 16;
    /** 手元で選んでいる系統。クライアントが差し替える */
    public static Supplier<School> selected = () -> School.KATON;

    public GreatScrollItem(Properties p) {
        super(p);
    }

    @Override
    public boolean inHand() {
        return false;
    }

    @Override
    protected boolean holds() {
        return true;
    }

    @Override
    protected boolean begin(Level level, Player p, ItemStack stack, InteractionHand hand) {
        if (GreatRite.busy(p)) return false;
        // 使う知らせより先に着くので、サーバーは儀の始まりでこれを読める
        if (level.isClientSide) PacketDistributor.sendToServer(new SouzouNet.Pick(selected.get()));
        return true;
    }

    @Override
    protected void held(ServerPlayer p, ItemStack stack, int t) {
        if (t == 1) {
            NkAnim.play(p, "banjutsu_kamae");
            NkSounds.play(p, "souzou.emaki_kamae", 1F, 1F);
            Fx.on(p, "souzou/kamae").params(HOLD).send();
        }
        if (t < HOLD) return;
        p.stopUsingItem();
        GreatRite.start(p, p.isShiftKeyDown() ? SouzouNet.picked(p) : null);
    }

    @Override
    protected void released(ServerPlayer p, ItemStack stack, int t) {
        if (t >= HOLD) return;
        NkAnim.stop(p, "banjutsu_kamae");
        NkSounds.play(p, "item.scroll_close", 0.9F, 0.8F);
    }
}
