package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** くじ巻物。紙で固く包んであり、破るまで何の術か分からない。たいていは低い等級、百に四つほどで A級 */
final class KujiItem extends Item {
    private static final float[] ODDS = {0.34F, 0.32F, 0.22F, 0.085F, 0.035F};

    KujiItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player who, InteractionHand hand) {
        ItemStack stack = who.getItemInHand(hand);
        if (!(who instanceof ServerPlayer p) || !(level instanceof ServerLevel w)) return InteractionResultHolder.success(stack);
        float r = p.getRandom().nextFloat();
        int k = 0;
        while (k < ODDS.length - 1 && (r -= ODDS[k]) > 0F) k++;
        Jutsu j = null;
        for (; k >= 0 && j == null; k--) {
            List<Jutsu> pool = JutsuScrolls.pool(null, JutsuRank.values()[k], JutsuRank.values()[k]);
            pool.removeIf(o -> o.id().getPath().contains("test/"));
            if (!pool.isEmpty()) j = pool.get(p.getRandom().nextInt(pool.size()));
        }
        if (j == null) return InteractionResultHolder.fail(stack);
        stack.consume(1, p);
        ItemStack out = JutsuScrolls.of(j);
        if (!p.getInventory().add(out)) p.drop(out, false);
        var at = p.getEyePosition().add(p.getLookAngle().scale(0.6)).add(0, -0.25, 0);
        w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BIRCH_PLANKS.defaultBlockState()), at.x, at.y, at.z, 14, 0.12, 0.1, 0.12, 0.02);
        boolean good = j.rank().ordinal() >= JutsuRank.B.ordinal();
        NkSounds.play(p, "mise.kuji_yaburu", 0.9F, 1F);
        if (good) NkSounds.play(p, "mise.kuji_atari", 0.9F, 1F);
        p.displayClientMessage(Component.translatable(good ? "message.ninkai.kuji.atari" : "message.ninkai.kuji", j.displayName().copy().withColor(j.rank().color)), true);
        p.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.consume(p.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.ninkai.kuji_makimono.desc").withStyle(ChatFormatting.GRAY));
    }
}
