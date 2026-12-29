package dev.kiso.ninkai.dev;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastOptions;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.CastType;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 配布前の通し点検。台本から {@code call dev.kiso.ninkai.dev.BetaCheck#…} で呼ぶ。
 * 製品には入らない。結果は [NKDEV] の行に出る。
 */
public final class BetaCheck {
    private static volatile Runner runner;
    private static volatile boolean starting;
    private static Map<BlockPos, BlockState> before = new HashMap<>();
    private static List<String> attributes = List.of();

    private BetaCheck() {}

    private static void log(String s, Object... a) {
        NinkaiDev.log("BETA " + s, a);
    }

    private static void server(Consumer<ServerPlayer> f) {
        var s = Minecraft.getInstance().getSingleplayerServer();
        s.execute(() -> f.accept(s.getPlayerList().getPlayers().get(0)));
    }

    // ------------------------------------------------------------ 登録・表示

    /** 全アイテム・全ブロック・全実体に、名前・見た目・タブ・落とし物があるか */
    public static void registry() {
        Minecraft mc = Minecraft.getInstance();
        CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
        Set<Item> inTab = new HashSet<>();
        for (CreativeModeTab t : BuiltInRegistries.CREATIVE_MODE_TAB) {
            if (BuiltInRegistries.CREATIVE_MODE_TAB.getKey(t).getNamespace().equals(Ninkai.MOD_ID)) {
                log("tab {} = {}", t.getDisplayName().getString(), t.getDisplayItems().size());
                t.getDisplayItems().forEach(s -> inTab.add(s.getItem()));
            }
        }
        var missing = mc.getModelManager().getMissingModel();
        Set<String> noTab = new TreeSet<>(), noModel = new TreeSet<>(), noName = new TreeSet<>(), noLoot = new TreeSet<>();
        int items = 0, blocks = 0;
        for (Item i : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(i);
            if (!id.getNamespace().equals(Ninkai.MOD_ID)) continue;
            items++;
            ItemStack s = new ItemStack(i);
            if (!inTab.contains(i)) noTab.add(id.getPath());
            var m = mc.getItemRenderer().getModel(s, mc.level, mc.player, 0);
            if (m == missing || m.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation())) noModel.add(id.getPath());
            if (!net.minecraft.locale.Language.getInstance().has(i.getDescriptionId())) noName.add(i.getDescriptionId());
        }
        var loot = mc.getSingleplayerServer().reloadableRegistries();
        for (Block b : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
            if (!id.getNamespace().equals(Ninkai.MOD_ID)) continue;
            blocks++;
            for (BlockState st : b.getStateDefinition().getPossibleStates()) {
                var m = mc.getBlockRenderer().getBlockModel(st);
                if (st.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL
                    && (m == missing || m.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation()))) noModel.add(id.getPath() + "[block]");
            }
            if (!net.minecraft.locale.Language.getInstance().has(b.getDescriptionId())) noName.add(b.getDescriptionId());
            if (b.getLootTable() != BuiltInLootTables.EMPTY && loot.getLootTable(b.getLootTable()) == LootTable.EMPTY) noLoot.add(id.getPath());
        }
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            if (EntityType.getKey(t).getNamespace().equals(Ninkai.MOD_ID) && !net.minecraft.locale.Language.getInstance().has(t.getDescriptionId())) noName.add(t.getDescriptionId());
        }
        for (var e : BuiltInRegistries.MOB_EFFECT) {
            if (BuiltInRegistries.MOB_EFFECT.getKey(e).getNamespace().equals(Ninkai.MOD_ID) && !net.minecraft.locale.Language.getInstance().has(e.getDescriptionId())) noName.add(e.getDescriptionId());
        }
        log("registry items={} blocks={} noTab={} noModel={} noName={} noLoot={}", items, blocks, noTab, noModel, noName, noLoot);
    }

    /** レシピが全部読めて、材料と結果が空でなく、レシピ本に載るか */
    public static void recipes() {
        server(p -> {
            var server = p.getServer();
            Set<ResourceLocation> files = new TreeSet<>();
            server.getResourceManager().listResources("recipe", r -> r.getNamespace().equals(Ninkai.MOD_ID) && r.getPath().endsWith(".json"))
                .keySet().forEach(r -> files.add(r.withPath(x -> x.substring(7, x.length() - 5))));
            Set<ResourceLocation> unlocked = new HashSet<>();
            server.getAdvancements().getAllAdvancements().forEach(a -> unlocked.addAll(a.value().rewards().recipes()));
            List<String> bad = new ArrayList<>();
            Set<Item> made = new HashSet<>();
            int ok = 0;
            for (ResourceLocation id : files) {
                var h = server.getRecipeManager().byKey(id).orElse(null);
                if (h == null) {
                    bad.add(id.getPath() + ":読めない");
                    continue;
                }
                ItemStack out = h.value().getResultItem(server.registryAccess());
                made.add(out.getItem());
                if (out.isEmpty()) bad.add(id.getPath() + ":結果が空");
                if (h.value().isIncomplete()) bad.add(id.getPath() + ":材料が空");
                if (!unlocked.contains(id)) bad.add(id.getPath() + ":レシピ本に出ない");
                ok++;
            }
            Set<String> none = new TreeSet<>();
            for (Item i : BuiltInRegistries.ITEM) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(i);
                if (id.getNamespace().equals(Ninkai.MOD_ID) && !made.contains(i)) none.add(id.getPath());
            }
            log("recipes files={} ok={} bad={} 作れない物={}", files.size(), ok, bad, none);
        });
    }

    // ------------------------------------------------------------ 戦利品

    /** 全部の宝箱を a[0] 回ずつ開け、巻物・破れ巻物・銭の出る割合と、出てきた術を数える。a[1]=忍レベル */
    public static void chests(String[] a) {
        int n = a.length > 0 ? Integer.parseInt(a[0]) : 300;
        server(p -> {
            int was = NinjaData.of(p).level;
            if (a.length > 1) NinjaData.of(p).level = Integer.parseInt(a[1]);
            Map<String, String> rows = new TreeMap<>();
            Map<String, Integer> got = new TreeMap<>();
            Set<String> foreign = new TreeSet<>();
            for (ResourceKey<LootTable> k : BuiltInLootTables.all()) {
                String path = k.location().getPath();
                if (!path.startsWith("chests/")) continue;
                int scroll = 0, torn = 0, blank = 0, mon = 0, monHit = 0;
                for (int i = 0; i < n; i++) {
                    LootParams lp = new LootParams.Builder(p.serverLevel()).withParameter(LootContextParams.ORIGIN, p.position())
                        .withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.CHEST);
                    int s0 = 0, t0 = 0, m0 = 0, b0 = 0;
                    for (ItemStack s : p.getServer().reloadableRegistries().getLootTable(k).getRandomItems(lp)) {
                        if (s.is(NkItems.JUTSU_MAKIMONO.get())) {
                            Jutsu j = JutsuScrolls.jutsu(s);
                            if (j == null) foreign.add(String.valueOf(s.getComponents()));
                            else got.merge(j.id().toString(), 1, Integer::sum);
                            s0 = 1;
                        } else if (s.is(NkItems.YABURE_MAKIMONO.get())) t0 = 1;
                        else if (s.is(NkItems.HAKUSHI_MAKIMONO.get())) b0 = 1;
                        else if (s.is(NkItems.MON.get())) m0 += s.getCount();
                        else if (s.is(NkItems.ZENISASHI.get())) m0 += s.getCount() * 100;
                    }
                    scroll += s0;
                    torn += t0;
                    blank += b0;
                    mon += m0;
                    if (m0 > 0) monHit++;
                }
                if (scroll + torn + blank + monHit > 0) {
                    rows.put(path, String.format(Locale.ROOT, "巻物%d%% 破れ%d%% 白紙%d%% 銭%d%%(平均%.0f)", scroll * 100 / n, torn * 100 / n, blank * 100 / n, monHit * 100 / n, monHit == 0 ? 0F : mon / (float) monHit));
                } else {
                    rows.put(path, "なし");
                }
            }
            rows.forEach((k, v) -> log("chest {} {}", k, v));
            Set<String> never = new TreeSet<>();
            for (Jutsu j : NkJutsu.REGISTRY) if (!got.containsKey(j.id().toString())) never.add(j.id().toString());
            log("chest scrolls={} 出ない術={} 読めない巻物={}", got, never, foreign);
            NinjaData.of(p).level = was;
        });
    }

    /** 主な生き物を a[0] 回ずつ倒した時の、このMODの落とし物 */
    public static void drops(String[] a) {
        int n = Integer.parseInt(a[0]);
        server(p -> {
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                Entity e = t.create(p.serverLevel());
                if (!(e instanceof LivingEntity l) || e instanceof Player) continue;
                e.setPos(p.position());
                LootTable table = p.getServer().reloadableRegistries().getLootTable(l.getLootTable());
                Map<String, Integer> got = new TreeMap<>();
                for (int i = 0; i < n; i++) {
                    LootParams lp = new LootParams.Builder(p.serverLevel()).withParameter(LootContextParams.ORIGIN, p.position())
                        .withParameter(LootContextParams.THIS_ENTITY, e).withParameter(LootContextParams.DAMAGE_SOURCE, p.damageSources().playerAttack(p))
                        .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, p).withOptionalParameter(LootContextParams.ATTACKING_ENTITY, p).create(LootContextParamSets.ENTITY);
                    for (ItemStack s : table.getRandomItems(lp)) {
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
                        if (id.getNamespace().equals(Ninkai.MOD_ID)) got.merge(id.getPath(), s.getCount(), Integer::sum);
                    }
                }
                if (!got.isEmpty()) log("drop {} /{} {}", EntityType.getKey(t).getPath(), n, got);
            }
        });
    }

    // ------------------------------------------------------------ 全術を続けて使う

    /**
     * 登録済みの術をひとつずつ使う。a[0]=場面名 a[1]=1術あたりのtick a[2]=途中で起こすこと
     * (none | kill | nether | overworld | interrupt | sleep | hurt | spectator) a[3]=試す術だけ（, で並べる。無ければ全部）
     */
    public static void castAll(String[] a) {
        starting = true;
        server(p -> {
            starting = false;
            runner = new Runner(a[0], Integer.parseInt(a[1]), a.length > 2 ? a[2] : "none");
            if (a.length > 3) runner.list.removeIf(j -> !List.of(a[3].split(",")).contains(j.id().getPath()));
            attributes = attributes(p);
        });
    }

    /** サーバー側の重い点検が終わるまで await させる */
    public static void sync() {
        starting = true;
        server(p -> starting = false);
    }

    static boolean running() {
        return starting || runner != null;
    }

    /** 今試している術。何も試していなければ null */
    static String current() {
        Runner r = runner;
        return r == null || r.at < 0 || r.at >= r.list.size() ? null : r.list.get(r.at).id().getPath();
    }

    private static final class Runner {
        final String label, act;
        final int per;
        final List<Jutsu> list = new ArrayList<>();
        final List<String> failed = new ArrayList<>();
        int at = -1, t;
        long worst, total, ticks, tickStart;
        String slowest = "";

        Runner(String label, int per, String act) {
            this.label = label;
            this.per = per;
            this.act = act;
            for (Jutsu j : NkJutsu.REGISTRY) if (j.id().getNamespace().equals(Ninkai.MOD_ID)) list.add(j);
        }

        void tick(ServerPlayer p) {
            if (at < 0 || ++t >= per) {
                if (at >= 0) finish(p);
                if (++at >= list.size()) {
                    log("cast[{}] {}術 使えず={} 遅いtick={}ms({}) 平均={}ms", label, list.size(), failed, worst / 1_000_000, slowest, String.format(Locale.ROOT, "%.2f", total / 1e6 / Math.max(1, ticks)));
                    runner = null;
                    return;
                }
                t = 0;
                Jutsu j = list.get(at);
                log("cast[{}] {}", label, j.id().getPath());
                NinjaData d = NinjaData.of(p);
                NinjaLogic.grant(p, j, true);
                d.level = Math.max(d.level, 60);
                d.cooldownUntil.clear();
                NinjaLogic.addChakra(p, d.maxChakra());
                CastFail f = CastManager.tryBegin(p, j, CastOptions.free().charge(1F).signTicks(1F));
                if (f != null) failed.add(j.id().getPath() + "(" + f.message().getString() + ")");
            }
            Jutsu j = list.get(at);
            if (t == per / 2) CastManager.release(p);
            if (t == per / 2 && j.castType() == CastType.MODE) press(p);
            if (t == per / 3) act(p);
        }

        void press(ServerPlayer p) {
            for (int i = 0; i < 3; i++) for (var b : CastManager.ModeButton.values()) {
                CastManager.modeButton(p, b, true);
                CastManager.modeButton(p, b, false);
            }
        }

        void act(ServerPlayer p) {
            var s = p.getServer();
            switch (act) {
                case "kill" -> p.kill();
                case "nether" -> p.teleportTo(s.getLevel(net.minecraft.world.level.Level.NETHER), 8, 100, 8, 0, 0);
                case "interrupt" -> CastManager.interrupt(p);
                case "sleep" -> p.startSleeping(p.blockPosition());
                case "hurt" -> p.hurt(p.damageSources().generic(), 4);
                case "spectator" -> p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                default -> { }
            }
        }

        void finish(ServerPlayer p) {
            Jutsu j = list.get(at);
            CastManager.cancel(p);
            CastManager.allTogglesOff(p);
            CastManager.exitMode(p);
            switch (act) {
                case "nether" -> p.teleportTo(p.getServer().overworld(), 0.5, p.getServer().overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 0), 0.5, 0, 0);
                case "sleep" -> p.stopSleepInBed(true, true);
                case "spectator" -> p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                default -> { }
            }
            CastState st = CastState.of(p);
            if (st.busy()) log("!! {} [{}] 術が終わっていない: {}", j.id().getPath(), label, st.phase);
        }
    }

    static {
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> {
            Runner r = runner;
            if (r != null) r.tickStart = System.nanoTime();
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            Runner r = runner;
            if (r == null || e.getServer().getPlayerList().getPlayers().isEmpty()) return;
            long d = System.nanoTime() - r.tickStart;
            if (r.at >= 0 && r.tickStart != 0) {
                r.total += d;
                r.ticks++;
                if (d > r.worst) {
                    r.worst = d;
                    r.slowest = r.list.get(r.at).id().getPath();
                }
            }
            ServerPlayer p = e.getServer().getPlayerList().getPlayers().get(0);
            if (p.isAlive()) r.tick(p);
        });
    }

    private static List<String> attributes(ServerPlayer p) {
        List<String> out = new ArrayList<>();
        p.getAttributes().getSyncableAttributes().forEach(i -> {
            for (AttributeModifier m : i.getModifiers()) out.add(m.id().toString());
        });
        out.sort(null);
        return out;
    }

    /** 術のあとに残った物（属性・効果・切替・実体・一時ブロック） */
    public static void leftovers() {
        server(p -> {
            NinjaStatus s = NinjaStatus.of(p);
            Map<String, Integer> ents = new TreeMap<>();
            for (var level : p.getServer().getAllLevels()) for (Entity e : level.getAllEntities()) {
                if (e != p && EntityType.getKey(e.getType()).getNamespace().equals(Ninkai.MOD_ID)) ents.merge(EntityType.getKey(e.getType()).getPath(), 1, Integer::sum);
            }
            List<String> extra = new ArrayList<>(attributes(p));
            attributes.forEach(extra::remove);
            int temp = 0;
            for (var level : p.getServer().getAllLevels()) temp += TempBlocks.count(level);
            log("left toggles={} mode={} 増えた属性={} 効果={} 実体={} 一時ブロック={} 透明={} 重力無し={} 無敵={} 体力={}", s.toggles, s.mode, extra, p.getActiveEffects(), ents, temp,
                p.isInvisible(), p.isNoGravity(), p.isInvulnerable(), p.getHealth());
        });
    }

    // ------------------------------------------------------------ 地形

    /** 足元のまわりに、壊れては困る物（箱・扉・看板・作物・松明・寝台・線路）を並べ、箱に中身を入れる */
    public static void village() {
        server(p -> {
            var s = p.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            for (String c : new String[] {
                "setblock ~3 ~ ~5 chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:7}]}", "setblock ~5 ~ ~5 oak_door[half=lower]", "setblock ~5 ~1 ~5 oak_door[half=upper]",
                "setblock ~7 ~ ~5 oak_sign{front_text:{messages:['\"忍\"','\"\"','\"\"','\"\"']}}", "fill ~-6 ~-1 ~5 ~-3 ~-1 ~8 farmland[moisture=7]", "fill ~-6 ~ ~5 ~-3 ~ ~8 wheat[age=5]",
                "setblock ~-1 ~ ~6 torch", "setblock ~1 ~ ~7 red_bed[part=foot,facing=south]", "setblock ~1 ~ ~8 red_bed[part=head,facing=south]", "fill ~-8 ~ ~10 ~8 ~ ~10 rail",
                "fill ~-4 ~ ~13 ~4 ~3 ~13 oak_planks", "setblock ~ ~1 ~12 wall_torch[facing=north]", "setblock ~2 ~2 ~12 ladder[facing=north]", "setblock ~9 ~ ~6 oak_sapling", "setblock ~9 ~ ~8 sugar_cane",
                "setblock ~-9 ~ ~7 furnace", "setblock ~-9 ~1 ~7 flower_pot", "fill ~-3 ~ ~16 ~3 ~ ~18 sand", "setblock ~0 ~1 ~17 cactus"}) {
                p.getServer().getCommands().performPrefixedCommand(s, c);
            }
        });
    }

    public static void snapshot() {
        server(p -> {
            before = new HashMap<>();
            BlockPos c = p.blockPosition();
            for (BlockPos b : BlockPos.betweenClosed(c.offset(-48, -20, -48), c.offset(48, 24, 48))) before.put(b.immutable(), p.level().getBlockState(b));
            log("snapshot {}", before.size());
        });
    }

    public static void compare() {
        server(p -> {
            Map<String, Integer> diff = new TreeMap<>();
            before.forEach((b, was) -> {
                BlockState now = p.level().getBlockState(b);
                if (now != was) diff.merge(BuiltInRegistries.BLOCK.getKey(was.getBlock()).getPath() + "->" + BuiltInRegistries.BLOCK.getKey(now.getBlock()).getPath(), 1, Integer::sum);
            });
            int items = 0;
            for (Entity e : p.serverLevel().getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity) items++;
            log("compare 違い={} 落ちている物={} 一時ブロック={}", diff, items, TempBlocks.count(p.serverLevel()));
        });
    }

    // ------------------------------------------------------------ 味方・遅さ

    /** 名前付きの生き物の体力 */
    public static void health() {
        server(p -> {
            StringBuilder b = new StringBuilder();
            for (Entity e : p.serverLevel().getAllEntities()) if (e instanceof LivingEntity l && (e.hasCustomName() || e == p)) b.append(e.getName().getString()).append('=').append(l.getHealth()).append(' ');
            log("health {}", b);
        });
    }

    public static void info() {
        server(p -> {
            NinjaData d = NinjaData.of(p);
            log("info level={} exp={} chakra={}/{} affinity={} learned={} mon={} hp={} mode={} pos={} dim={}", d.level, d.exp, d.chakra, d.maxChakra(), d.affinity, d.learned, d.mon, p.getHealth(),
                p.gameMode.getGameModeForPlayer(), p.blockPosition().toShortString(), p.level().dimension().location());
            StringBuilder inv = new StringBuilder();
            for (ItemStack s : p.getInventory().items) if (!s.isEmpty()) inv.append(s).append(", ");
            log("inv {}", inv);
        });
    }

    public static void tame() {
        server(p -> {
            for (Entity e : p.serverLevel().getAllEntities()) if (e instanceof net.minecraft.world.entity.TamableAnimal t) t.tame(p);
        });
    }

    public static void mspt() {
        server(p -> log("mspt {} entities={}", String.format(Locale.ROOT, "%.1f", p.getServer().getAverageTickTimeNanos() / 1e6), p.serverLevel().getEntities((Entity) null, p.getBoundingBox().inflate(80)).size()));
    }

    public static void ride(String[] a) {
        server(p -> {
            Entity e = EntityType.byString(a[0]).orElseThrow().create(p.level());
            e.moveTo(p.getX(), p.getY(), p.getZ());
            if (e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h) {
                h.setTamed(true);
                h.equipSaddle(new ItemStack(Items.SADDLE), null);
            }
            p.level().addFreshEntity(e);
            p.startRiding(e, true);
        });
    }
}
