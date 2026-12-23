package dev.kiso.ninkai.client.input;

import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;

/** キーが有効な場面。忍モードのキーは、画面を開いている間・死亡中・観戦中は一切反応しない。 */
public enum NinjaKeyContext implements IKeyConflictContext {
    /** ワールドを操作している間 */
    WORLD {
        @Override
        public boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            return p != null && mc.screen == null && mc.getOverlay() == null && !p.isSpectator() && p.isAlive() && !p.isSleeping();
        }
    },
    /** 忍モードの間 */
    NINJA {
        @Override
        public boolean isActive() {
            return WORLD.isActive() && NinjaStatus.of(Minecraft.getInstance().player).ninjaMode;
        }
    };

    /** バニラと同じキーでも場面が違うので、設定画面で衝突（赤字）扱いにしない */
    @Override
    public boolean conflicts(IKeyConflictContext other) {
        return other instanceof NinjaKeyContext;
    }
}
