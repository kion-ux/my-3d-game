package dev.kiso.ninkai.block;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import dev.kiso.ninkai.util.NkId;

/** 賽銭箱。銭や小さな金を手に触ると投げ入れ、しばらく運が向く（タグ {@code ninkai:saisen}） */
public class OfferingBlock extends SpanBlock {
    private static final TagKey<Item> COINS = TagKey.create(Registries.ITEM, NkId.of("saisen"));

    public OfferingBlock(BlockSpec spec, BlockBehaviour.Properties p) { super(spec, p); }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(COINS)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (l instanceof ServerLevel sl) {
            stack.consume(1, player);
            Vec3 at = Vec3.atBottomCenterOf(p).add(0, 0.85, 0);
            NkSounds.play(l, at, "block.saisen", 1F, 1F, 0.06F);
            boolean fresh = !player.hasEffect(MobEffects.LUCK);
            player.addEffect(new MobEffectInstance(MobEffects.LUCK, 20 * 180, 0, true, false, true));
            sl.sendParticles(ParticleTypes.WAX_ON, at.x, at.y + 0.1, at.z, 5, 0.25, 0.1, 0.2, 0.2);
            if (fresh) {
                player.displayClientMessage(Component.translatable("message.ninkai.saisenbako"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }
}
