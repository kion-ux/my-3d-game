package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.body.BodyMoves;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * エンジンの動作確認。起動引数 {@code -Dninkai.model.samples=true} の時だけ、バニラの狐・行商人・鐘・棒などの見た目を見本モデルに差し替え、
 * 実体・ブロック・手持ち・重ね着の経路を本物のゲーム内で試せるようにする。製品の動作には関わらない。
 */
final class NkModelSamples {
    private NkModelSamples() {}

    static void init(IEventBus bus) {
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(EntityType.FOX, c -> new NkEntityRenderer<>(c, "sample/kitsune", 0.45F) {
                @Override
                protected void setup(net.minecraft.world.entity.animal.Fox fox, NkModelInstance m) {
                    m.animator.locomotion().idle("kitsune/idle").walk("kitsune/walk", 1.5F, 0.12F).run("kitsune/run", 3.4F, 0.32F);
                }
            });
            // 得物を持つ並の兵: 体のクリップと物理・髪・首巻き・草摺（tools/nk/content/heishi.py）
            e.registerEntityRenderer(EntityType.HUSK, c -> new NkHumanoidRenderer<>(c, "sample/nobushi") {
                @Override
                protected BodyMoves.Look look(net.minecraft.world.entity.monster.Husk husk) {
                    return BodyMoves.Look.HEI;
                }
            });
            e.registerBlockEntityRenderer(BlockEntityType.BELL, c -> new NkBlockEntityRenderer<>(c, "sample/chouchin"));
        });
        NkItemRenderer.register(() -> Items.STICK, "sample/makimono");
        NkItemRenderer.register(() -> Items.IRON_SWORD, "sample/kunai");
        NkWearables.item(() -> Items.LEATHER_HELMET, EquipmentSlot.HEAD, "sample/hachigane");
        NkWearables.item(() -> Items.LEATHER_CHESTPLATE, EquipmentSlot.CHEST, "sample/kote");
    }
}
