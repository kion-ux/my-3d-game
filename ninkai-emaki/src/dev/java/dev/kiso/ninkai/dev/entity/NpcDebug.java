package dev.kiso.ninkai.dev.entity;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ai.Act;
import dev.kiso.ninkai.entity.ai.Acts;
import dev.kiso.ninkai.entity.ai.Patrols;
import dev.kiso.ninkai.jutsu.CastState;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 人型の敵の試し合い。{@code call dev.kiso.ninkai.dev.entity.NpcDebug#spawn kokujou_shitappa 前 右 レベル [向き: me|away] [持ち場]} */
public final class NpcDebug {
    private static boolean ready;
    private static int every;
    private static float dealt, taken;
    private static int hits, start;

    private NpcDebug() {}

    private static void run(java.util.function.Consumer<ServerPlayer> f) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> f.accept(s.getPlayerList().getPlayers().get(0)));
    }

    public static void spawn(String[] a) {
        run(p -> {
            Vec3 f = Vec3.directionFromRotation(0, p.getYRot());
            Vec3 at = p.position().add(f.scale(Double.parseDouble(a[1]))).add(new Vec3(-f.z, 0, f.x).scale(Double.parseDouble(a[2])));
            Shinobi s = EntityInit.byName(a[0]).create(p.serverLevel());
            boolean away = a.length > 4 && a[4].equals("away");
            s.moveTo(at.x, at.y, at.z, p.getYRot() + (away ? 0 : 180), 0);
            s.yBodyRot = s.getYRot();
            s.setYHeadRot(s.getYRot());
            s.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(p.blockPosition()), MobSpawnType.COMMAND, null);
            if (a.length > 3) s.setShinobiLevel(Integer.parseInt(a[3]));
            if (a.length > 5) s.station(BlockPos.containing(at), a[5]);
            p.serverLevel().addFreshEntity(s);
        });
    }

    /** 利き手を左に（right で戻す） */
    public static void hand(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.mainHand().set(a.length > 0 && a[0].equals("right") ? net.minecraft.world.entity.HumanoidArm.RIGHT : net.minecraft.world.entity.HumanoidArm.LEFT);
        mc.options.broadcastOptions();
    }

    /** 見回りを一組、近くに湧かせる */
    public static void patrol(String[] a) {
        run(p -> LogUtils.getLogger().info("[npc] patrol {}", Patrols.spawn(p.serverLevel(), p, p.getRandom())));
    }

    /** 見張りにあくびをさせる */
    public static void yawn(String[] a) {
        run(p -> all(p).stream().filter(s -> s.posture() == Shinobi.Posture.WATCH).findFirst().ifPresent(Shinobi::yawn));
    }

    private static String worn;

    /** 撮影用に、自分へ忍び装束を着せる（NPC と同じ部品） */
    public static void dress(String[] a) {
        if (worn != null) return;
        dev.kiso.ninkai.client.model.NkWearables.provide((e, out) -> {
            if (!(e instanceof net.minecraft.client.player.LocalPlayer)) return;
            if (worn == null) worn = dev.kiso.ninkai.client.entity.look.PeopleModels.wear(dev.kiso.ninkai.client.entity.look.PeopleModels.garment(dev.kiso.ninkai.client.entity.look.PeopleModels.slim(e))
                .color(dev.kiso.ninkai.entity.look.Slot.CLOTH, 0x2F4F86).color(dev.kiso.ninkai.entity.look.Slot.CLOTH2, 0x24406E).color(dev.kiso.ninkai.entity.look.Slot.ACCENT, 0xE9DFC8).color(dev.kiso.ninkai.entity.look.Slot.OBI, 0xE0D4B8)
                .part("top/shinobi", "bottom/kukuri", "obi/cloth", "arm/tekkou", "leg/kyahan", "feet/tabi", "neck/scarf", "gear/pouch_back").make());
            out.add(worn);
        });
    }

    /** 全員に気づかせる */
    public static void alarm(String[] a) {
        run(p -> all(p).forEach(s -> s.alarm(p, false)));
    }

    /** いちばん近い者に、職能の見せ技・跳び斬り・投げ・高み・煙・笛をさせる。 sig|drop|throw|perch|smoke|whistle */
    public static void act(String[] a) {
        run(p -> all(p).stream().findFirst().ifPresent(s -> {
            try {
                if (s.getTarget() == null) s.alarm(p, false);
                Act x = switch (a[0]) {
                    case "sig" -> {
                        var m = Class.forName("dev.kiso.ninkai.entity.ai.Signatures").getDeclaredMethod("make", Shinobi.class, LivingEntity.class);
                        m.setAccessible(true);
                        yield (Act) m.invoke(null, s, p);
                    }
                    case "drop" -> Acts.dropStrike(s, p);
                    case "throw" -> Acts.throwTool(s, p);
                    case "perch" -> Acts.perch(s, p);
                    case "smoke" -> Acts.smoke(s, p);
                    default -> Acts.whistle(s, p);
                };
                LogUtils.getLogger().info("[npc] act {} -> {}", a[0], x);
                if (x != null) s.act(x);
            } catch (ReflectiveOperationException e) {
                LogUtils.getLogger().error("[npc]", e);
            }
        }));
    }

    /** いちばん近い者に、決めた術の印を結ばせる。 系統/術 [印1つの tick] [溜め 0..1] */
    public static void cast(String[] a) {
        run(p -> all(p).stream().findFirst().ifPresent(s -> {
            if (s.getTarget() == null) s.alarm(p, false);
            s.act(null);
            var j = dev.kiso.ninkai.jutsu.NkJutsu.REGISTRY.get(dev.kiso.ninkai.util.NkId.of(a[0]));
            boolean ok = j != null && dev.kiso.ninkai.jutsu.CastManager.begin(s, j, dev.kiso.ninkai.jutsu.CastOptions.npc().signTicks(a.length > 1 ? Integer.parseInt(a[1]) : 5).power(1F).charge(a.length > 2 ? Float.parseFloat(a[2]) : 1F).channelTicks(40));
            LogUtils.getLogger().info("[npc] cast {} {}", a[0], ok);
        }));
    }

    private static List<Shinobi> all(ServerPlayer p) {
        return p.level().getEntitiesOfClass(Shinobi.class, p.getBoundingBox().inflate(90), LivingEntity::isAlive).stream().sorted(Comparator.comparingDouble(s -> s.distanceToSqr(p))).toList();
    }

    /** n tick ごとに様子を記録する。0 で止める。止める時に合計を書く */
    public static void log(String[] a) {
        every = a.length > 0 ? Integer.parseInt(a[0]) : 20;
        dealt = taken = 0;
        hits = 0;
        run(p -> start = p.tickCount);
        if (ready) return;
        ready = true;
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer) {
                taken += e.getNewDamage();
                hits++;
                LogUtils.getLogger().info("[npc] hit player {} by {} ({})", e.getNewDamage(), e.getSource().getEntity(), e.getSource().getMsgId());
            } else if (e.getEntity() instanceof Shinobi) dealt += e.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (every <= 0 || e.getServer().getTickCount() % every != 0 || e.getServer().getPlayerList().getPlayers().isEmpty()) return;
            ServerPlayer p = e.getServer().getPlayerList().getPlayers().get(0);
            StringBuilder b = new StringBuilder();
            for (Shinobi s : all(p)) {
                ExchangeBrain x = ExchangeBrain.get(s);
                b.append(String.format(" | %s%d L%d %s n%.2f d%.1f y%+.1f hp%.0f/%.0f %s%s%s%s", s.typeId().getPath().substring(8), s.getId(), s.shinobiLevel(), s.mood(), s.notice(), s.distanceTo(p), s.getY() - p.getY(), s.getHealth(), s.getMaxHealth(),
                    x != null && x.awake() ? x.phase() : "-", s.acting() ? " " + s.act().getClass().getSimpleName() : "", CastState.of(s).active() ? " cast" : "", s.posture() == Shinobi.Posture.STAND ? "" : " " + s.posture()));
            }
            LogUtils.getLogger().info("[npc] t{} me hp{} mid{} dealt{} taken{} hits{}{}", p.tickCount - start, p.getHealth(), (int) (Midare.ratio(p) * 100), dealt, taken, hits, b);
        });
    }

    /** 気づくまでと、最初に動くまでを測る。{@code #hayasa see|hit} 目の前へ湧かせた・後ろから斬った瞬間からの tick を書く */
    public static void hayasa(String[] a) {
        run(p -> {
            boolean hit = a[0].equals("hit");
            if (hit) for (Shinobi s : all(p)) s.hurt(p.damageSources().playerAttack(p), 2F);
            for (Shinobi s : all(p)) {
                int[] at = {-1, -1, -1};
                float before = p.getHealth();
                net.minecraft.world.phys.Vec3 from = s.position();
                for (int i = 0; i <= 60; i++) {
                    int n = i;
                    dev.kiso.ninkai.combat.Later.run(p.serverLevel(), i + 1, () -> {
                        ExchangeBrain x = ExchangeBrain.get(s);
                        if (at[0] < 0 && s.mood() == Shinobi.Mood.FIGHT) at[0] = n;
                        if (at[1] < 0 && (s.acting() || CastState.of(s).active() || x != null && x.awake() && x.phase() == ExchangeBrain.Phase.ATTACK || s.position().distanceTo(from) > 1.2)) at[1] = n;
                        if (at[2] < 0 && p.getHealth() < before) at[2] = n;
                        if (n == 60) LogUtils.getLogger().info("[npc] hayasa {} {} d{} fight={} move={} hurt={} (tick)", a[0], s.typeId().getPath(), String.format("%.1f", from.distanceTo(p.position())), at[0], at[1], at[2]);
                    });
                }
            }
        });
    }

    /** 屋根のある小さな試し場: 塀・高床・焚き火 */
    public static void yard(String[] a) {
        run(p -> {
            ServerLevel l = p.serverLevel();
            BlockPos o = p.blockPosition();
            var wood = net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState();
            var log = net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState();
            for (int s : new int[] {-1, 1}) {
                for (int x = 0; x < 6; x++) for (int z = 0; z < 7; z++) l.setBlock(o.offset(s * (8 + x), 3 + (x == 2 || x == 3 ? 1 : 0), z), wood, 2);
                for (int x : new int[] {0, 5}) for (int z : new int[] {0, 6}) for (int y = 0; y < 3; y++) l.setBlock(o.offset(s * (8 + x), y, z), log, 2);
            }
            for (int x = -6; x <= 6; x++) for (int y = 0; y < 3; y++) l.setBlock(o.offset(x, y, 12), wood, 2);
        });
    }
}
