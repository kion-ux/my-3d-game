package dev.kiso.ninkai.client.item;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/** 忍術の巻物の絵: 等級×系統の90枚から選ぶ。手に持てば3D、画面では絵 */
final class MakimonoLook {
    private MakimonoLook() {}

    static void register(IEventBus modBus) {
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(() ->
            ItemProperties.register(NkItems.JUTSU_MAKIMONO.get(), NkId.of("makimono"), (stack, level, holder, seed) -> value(stack))));
    }

    /** tools/items/data.py の models() と同じ番号付け */
    private static float value(ItemStack stack) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        return j == null ? 0F : (float) ((j.rank().ordinal() * School.values().length + j.school().ordinal() + 1) / 100.0);
    }

    static void wrap(ModelEvent.ModifyBakingResult e) {
        ModelResourceLocation key = ModelResourceLocation.inventory(NkItems.JUTSU_MAKIMONO.getId());
        BakedModel base = e.getModels().get(key);
        if (base != null && base.isCustomRenderer()) e.getModels().put(key, new Switch(base));
    }

    /** 上書きで選ばれた絵は3Dの包みを失うので、もう一度包み直す */
    private static final class Switch extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity holder, int seed) {
                BakedModel flat = originalModel.getOverrides().resolve(originalModel, stack, level, holder, seed);
                return flat == null || flat == originalModel ? originalModel : new Face(originalModel, flat);
            }
        };

        Switch(BakedModel wrapped) {
            super(wrapped);
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private static final class Face extends BakedModelWrapper<BakedModel> {
        private final BakedModel flat;

        Face(BakedModel wrapped, BakedModel flat) {
            super(wrapped);
            this.flat = flat;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext ctx, PoseStack pose, boolean left) {
            return ctx == ItemDisplayContext.GUI ? flat.applyTransform(ctx, pose, left) : originalModel.applyTransform(ctx, pose, left);
        }
    }
}
