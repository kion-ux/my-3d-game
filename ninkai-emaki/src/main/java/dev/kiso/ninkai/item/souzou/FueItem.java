package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 敵寄せの笛。吹けば黒縄衆か鬼哭党の一組が墨の煙とともに現れる。しゃがんで使うと、呼ぶ相手と人数を替える */
public final class FueItem extends SouzouItem {
    /** 笛を口に当てて鳴り出すまで / 最初の一人が着くまで / 次の一人まで */
    private static final int BLOW = 6, FIRST = 26, NEXT = 4;
    /** まわりにこれだけ居れば、もう呼ばない */
    private static final int CROWD = 24;

    private static final List<List<Supplier<EntityType<Shinobi>>>> SQUADS = List.of(
        List.of(EntityInit.KOKUJOU_SHITAPPA, EntityInit.KOKUJOU_SHITAPPA),
        List.of(EntityInit.KOKUJOU_KUMIGASHIRA, EntityInit.KOKUJOU_JUTSUSHI, EntityInit.KOKUJOU_KAGE, EntityInit.KOKUJOU_SHITAPPA),
        List.of(EntityInit.KOKUJOU_KUMIGASHIRA, EntityInit.KOKUJOU_GOURIKI, EntityInit.KOKUJOU_JUTSUSHI, EntityInit.KOKUJOU_KAGE, EntityInit.KOKUJOU_SHITAPPA, EntityInit.KOKUJOU_SHITAPPA, EntityInit.KOKUJOU_JUTSUSHI, EntityInit.KOKUJOU_KAGE),
        List.of(EntityInit.KIKOKU_YATOU, EntityInit.KIKOKU_YATOU),
        List.of(EntityInit.KIKOKU_TAISHOU, EntityInit.KIKOKU_KANABOU, EntityInit.KIKOKU_YUMI, EntityInit.KIKOKU_YATOU),
        List.of(EntityInit.KIKOKU_TAISHOU, EntityInit.KIKOKU_KANABOU, EntityInit.KIKOKU_YUMI, EntityInit.KIKOKU_YATOU, EntityInit.KIKOKU_YATOU, EntityInit.KIKOKU_YUMI, EntityInit.KIKOKU_KANABOU, EntityInit.KIKOKU_YATOU));

    /** 近づいてくる一組 */
    private static final class Party {
        final UUID caller;
        final ServerLevel level;
        final Vec3 at;
        final float yaw;
        final List<Supplier<EntityType<Shinobi>>> who;
        final long from;
        int came;
        @Nullable Shinobi head;

        Party(ServerPlayer p, List<Supplier<EntityType<Shinobi>>> who) {
            caller = p.getUUID();
            level = p.serverLevel();
            at = p.position();
            yaw = p.getYRot();
            this.who = who;
            from = level.getGameTime() + FIRST;
        }
    }

    private static final List<Party> PARTIES = new ArrayList<>();

    public FueItem(Properties p) {
        super(p);
    }

    /** 0〜5: 前半が黒縄衆、後半が鬼哭党。それぞれ 小勢・一組・総勢 */
    public static int choice(ItemStack stack) {
        return Mth.clamp(stack.getOrDefault(NkComponents.CALL.get(), 0), 0, SQUADS.size() - 1);
    }

    private static Component label(int c) {
        return Component.translatable("message.ninkai.souzou.fue_" + (c < 3 ? "kokujou" : "kikoku"), Component.translatable("message.ninkai.souzou.fue_size_" + c % 3), SQUADS.get(c).size());
    }

    @Override
    protected int wait(net.minecraft.world.entity.player.Player p) {
        return p.isShiftKeyDown() ? 5 : 44;
    }

    @Override
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {
        int c = choice(stack);
        if (sneak) {
            c = (c + 1) % SQUADS.size();
            stack.set(NkComponents.CALL.get(), c);
            NkSounds.play(p, "souzou.fue_kaeru", 0.8F, 0.94F + 0.05F * (c % 3));
            p.displayClientMessage(Component.translatable("message.ninkai.souzou.fue_choose", label(c)), true);
            return;
        }
        ServerLevel level = p.serverLevel();
        String no = level.getDifficulty() == Difficulty.PEACEFUL ? "fue_peaceful"
            : level.getEntitiesOfClass(Shinobi.class, p.getBoundingBox().inflate(48)).size() + SQUADS.get(c).size() > CROWD ? "fue_crowd" : null;
        NkAnim.play(p, "fue_fuku");
        NkSounds.play(p, c < 3 ? "souzou.fue_kokujou" : "souzou.fue_kikoku", 1F, 1F);
        Fx.on(p, "souzou/fue").params(c / 3, BLOW).range(64).send();
        if (no == null) PARTIES.add(new Party(p, SQUADS.get(c)));
        p.displayClientMessage(no == null ? Component.translatable("message.ninkai.souzou.fue_call", label(c)) : Component.translatable("message.ninkai.souzou." + no), true);
    }

    static void tick(MinecraftServer server) {
        if (PARTIES.isEmpty()) return;
        PARTIES.removeIf(q -> {
            if (q.level.getGameTime() < q.from + (long) q.came * NEXT) return false;
            arrive(server, q, q.came++);
            return q.came >= q.who.size();
        });
    }

    private static void arrive(MinecraftServer server, Party q, int i) {
        Shinobi s = q.who.get(i).get().create(q.level);
        if (s == null) return;
        // 呼んだ者の前に扇形に。頭は真ん中の奥
        int n = q.who.size();
        for (int tries = 0; tries < 10; tries++) {
            double a = Math.toRadians(q.yaw + (i == 0 ? 0 : (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * (n > 5 ? 15 : 20)) + tries * 23 * (tries % 2 == 0 ? 1 : -1)), d = 13 + (i % 3) * 1.6 + (i == 0 ? 1.5 : 0) - tries * 0.7;
            double x = q.at.x - Math.sin(a) * d, z = q.at.z + Math.cos(a) * d;
            BlockPos floor = floor(q.level, BlockPos.containing(x, q.at.y, z));
            if (floor == null) continue;
            s.moveTo(x, floor.getY(), z, (float) Math.toDegrees(a) + 180, 0);
            if (!q.level.noCollision(s)) continue;
            s.yBodyRot = s.yHeadRot = s.getYRot();
            s.finalizeSpawn(q.level, q.level.getCurrentDifficultyAt(floor), MobSpawnType.EVENT, null);
            if (q.head == null) q.head = s;
            else s.follow(q.head);
            q.level.addFreshEntity(s);
            Fx.at(q.level, "souzou/keiko_kieru", s.position()).params(s.getBbWidth(), s.getBbHeight(), 0).range(64).send();
            NkSounds.play(s, "souzou.suzu_kieru", 0.6F, 1.05F);
            ServerPlayer p = server.getPlayerList().getPlayer(q.caller);
            if (p != null && !p.isCreative() && !p.isSpectator() && p.level() == q.level) s.alarm(p, false);
            return;
        }
    }

    /** 足場。上下 6 ブロックまで探す */
    @Nullable
    private static BlockPos floor(ServerLevel level, BlockPos at) {
        if (!level.isLoaded(at)) return null;
        for (int k = 0; k <= 12; k++) {
            BlockPos b = at.above(k % 2 == 0 ? -k / 2 : (k + 1) / 2);
            if (level.getBlockState(b.below()).isFaceSturdy(level, b.below(), Direction.UP) && level.getBlockState(b).getCollisionShape(level, b).isEmpty() && level.getFluidState(b).isEmpty()) return b;
        }
        return null;
    }

    static void reset() {
        PARTIES.clear();
    }
}
