package dev.kiso.ninkai.dev;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

/**
 * 台本インタプリタ。1行1命令、# はコメント。命令一覧は docs/DEVTOOLS.md。
 */
final class DevDirector {
    private static boolean handOnly, guiHook;
    private enum Phase { BOOT, LOADING, RUNNING, DONE }

    private final Path out;
    private final List<String> lines;
    private final Deque<int[]> loops = new ArrayDeque<>();
    private final Deque<String> pendingShots = new ArrayDeque<>();
    private final Map<KeyMapping, Integer> held = new HashMap<>();
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private Phase phase = Phase.BOOT;
    private int pc;
    private int wait;
    private int ticks;
    private int bootTicks;
    private boolean blockOnShot;
    private String burstName;
    private int burstLeft, burstInterval, burstTimer, burstIndex;
    private FilmRecorder film;
    private int readyLeft, readyCalm;
    private int fastLeft;
    private int waitLimit = -1;
    private int turnTicks, turnStart;
    private float[] turnFrom, turnTo;
    private String recordName;
    private int recordFrame;
    private long recordLast;
    private long recordIntervalNanos;

    DevDirector(Path script, Path out) {
        this.out = out;
        try {
            Files.createDirectories(out);
            this.lines = Files.readAllLines(script);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // ---------------------------------------------------------------- tick

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        DevCamera.tick();
        try {
            switch (phase) {
                case BOOT -> boot(mc);
                case LOADING -> {
                    if (mc.level != null && mc.player != null && mc.getOverlay() == null && mc.screen == null && ++bootTicks > 20) {
                        NinkaiDev.log("world ready");
                        phase = Phase.RUNNING;
                    }
                }
                case RUNNING -> run(mc);
                case DONE -> { }
            }
        } catch (Throwable t) {
            NinkaiDev.LOG.error("[NKDEV] SCRIPT ERROR line {}: {}", pc, pc > 0 && pc <= lines.size() ? lines.get(pc - 1) : "", t);
            finish(mc, 3);
        }
    }

    private void boot(Minecraft mc) {
        if (mc.getOverlay() != null || !(mc.screen instanceof TitleScreen)) {
            if (mc.getOverlay() == null && mc.screen != null && ++bootTicks > 40) {
                NinkaiDev.log("skip startup screen {}", mc.screen.getClass().getSimpleName());
                bootTicks = 0;
                mc.setScreen(new TitleScreen());
            }
            return;
        }
        Map<String, String> opts = new HashMap<>();
        opts.put("type", "flat");
        for (String line : lines) {
            if (line.trim().startsWith("world")) {
                for (String tok : line.trim().split("\\s+")) {
                    int eq = tok.indexOf('=');
                    if (eq > 0) opts.put(tok.substring(0, eq), tok.substring(eq + 1));
                    else if (!tok.equals("world")) opts.put("type", tok);
                }
                break;
            }
            if (line.trim().equals("noworld")) {
                phase = Phase.RUNNING;
                return;
            }
        }
        if (opts.get("type").equals("server")) {
            phase = Phase.LOADING;
            bootTicks = 0;
            joinServer(mc);
            return;
        }
        if (opts.containsKey("load")) { // 前に作った世界の写しを開く
            load(mc, opts.get("load"), "nkdev");
            return;
        }
        boolean flat = opts.get("type").equals("flat");
        long seed = Long.parseLong(opts.getOrDefault("seed", "20250101"));
        boolean structures = Boolean.parseBoolean(opts.getOrDefault("structures", flat ? "false" : "true"));
        GameRules rules = new GameRules();
        if (!opts.getOrDefault("rules", "dev").equals("default")) {
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(Boolean.parseBoolean(opts.getOrDefault("mobs", "false")), null);
            rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, null);
            rules.getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(Boolean.parseBoolean(opts.getOrDefault("feedback", "false")), null);
            rules.getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(Boolean.parseBoolean(opts.getOrDefault("feedback", "false")), null);
        }
        GameType mode = GameType.byName(opts.getOrDefault("gamemode", "creative"));
        LevelSettings settings = new LevelSettings("nkdev", mode, false, Difficulty.byName(opts.getOrDefault("difficulty", "normal")), true, rules, WorldDataConfiguration.DEFAULT);
        phase = Phase.LOADING;
        bootTicks = 0;
        mc.createWorldOpenFlows().createFreshLevel("nkdev", settings, new WorldOptions(seed, structures, false),
            reg -> reg.registryOrThrow(Registries.WORLD_PRESET)
                .getHolderOrThrow(flat ? WorldPresets.FLAT : opts.get("type").equals("shinobi") ? dev.kiso.ninkai.world.chikei.ChikeiInit.PRESET : opts.get("type").equals("large") ? WorldPresets.LARGE_BIOMES : WorldPresets.NORMAL)
                .value().createWorldDimensions(),
            mc.screen);
    }

    /** 前に作った世界の写しを開く */
    private void load(Minecraft mc, String path, String name) {
        Path from = Path.of(path), to = mc.gameDirectory.toPath().resolve("saves/" + name);
        try (var all = Files.walk(from)) {
            for (Path q : (Iterable<Path>) all::iterator) {
                Path t = to.resolve(from.relativize(q));
                if (Files.isDirectory(q)) Files.createDirectories(t);
                else if (!q.endsWith("session.lock")) Files.copy(q, t, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        phase = Phase.LOADING;
        bootTicks = 0;
        mc.createWorldOpenFlows().openWorld(name, () -> NinkaiDev.log("world load: 開けなかった"));
    }

    /** run.sh --server が立てた専用サーバーへつなぐ */
    private static void joinServer(Minecraft mc) {
        String at = System.getProperty("ninkai.server");
        var data = new net.minecraft.client.multiplayer.ServerData("nkdev", at, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new TitleScreen(), mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(at), data, false, null);
    }

    private void run(Minecraft mc) throws IOException {
        ticks++;
        held.entrySet().removeIf(e -> {
            if (e.getValue() > 0) {
                e.setValue(e.getValue() - 1);
                if (e.getValue() == 0) {
                    e.getKey().setDown(false);
                    return true;
                }
            }
            return false;
        });
        if (burstLeft > 0 && --burstTimer <= 0) {
            burstTimer = burstInterval;
            burstLeft--;
            pendingShots.add(String.format(Locale.ROOT, "%s_%02d_t%03d", burstName, burstIndex, burstIndex * burstInterval));
            burstIndex++;
        }
        if (blockOnShot) {
            if (!pendingShots.isEmpty()) return;
            blockOnShot = false;
        }
        if (readyLeft > 0) {
            int cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z, r = Math.max(2, mc.options.getEffectiveRenderDistance() - 2);
            boolean all = mc.levelRenderer.hasRenderedAllSections();
            for (int i = -r; i <= r && all; i++) {
                for (int j = -r; j <= r && all; j++) all = i * i + j * j > r * r || mc.level.getChunkSource().hasChunk(cx + i, cz + j);
            }
            readyCalm = all ? readyCalm + 1 : 0;
            if (--readyLeft > 0 && readyCalm < 5) return;
            NinkaiDev.log("t={} ready calm={} left={} chunks={}", ticks, readyCalm, readyLeft, mc.level.getChunkSource().getLoadedChunksCount());
            readyLeft = 0;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        int guard = 0;
        while (wait == 0 && readyLeft == 0 && !blockOnShot && phase == Phase.RUNNING && guard++ < 10_000) {
            if (pc >= lines.size()) {
                finish(mc, 0);
                return;
            }
            String line = lines.get(pc++).trim();
            if (!line.isEmpty() && !line.startsWith("#")) {
                exec(mc, line);
            }
        }
    }

    // ---------------------------------------------------------------- commands

    private void exec(Minecraft mc, String line) throws IllegalStateException, IOException {
        String[] a = line.split("\\s+");
        String rest = line.substring(a[0].length()).trim();
        switch (a[0]) {
            case "world", "noworld" -> { }
            case "wait" -> wait = Integer.parseInt(a[1]);
            case "log" -> NinkaiDev.log("t={} {}", ticks, rest);
            case "cmd" -> server(mc, src -> mc.getSingleplayerServer().getCommands().performPrefixedCommand(src, rest));
            case "console" -> Files.writeString(Path.of(System.getProperty("ninkai.console")), rest + "\n", java.nio.file.StandardOpenOption.APPEND);
            case "send" -> mc.player.connection.sendCommand(rest); // 本人の権限で打つ
            case "await" -> { // await 最長tick: BetaCheck の続け撃ちが終わるまで待つ
                if (waitLimit < 0) waitLimit = Integer.parseInt(a[1]);
                if (BetaCheck.running() && --waitLimit > 0) {
                    pc--;
                    wait = 1;
                } else {
                    waitLimit = -1;
                }
            }
            case "rejoin" -> {
                mc.level.disconnect();
                mc.disconnect();
                joinServer(mc);
                bootTicks = 0;
                phase = Phase.LOADING;
                return;
            }
            case "open" -> { // open /絶対パス: いまの世界を閉じて、別の世界の写しを開く（1回の起動で何か所も撮る）
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                load(mc, a[1], "nkdev" + pc);
                return;
            }
            case "say" -> mc.player.connection.sendChat(rest);
            case "shot" -> {
                pendingShots.add(a[1]);
                blockOnShot = true; // 撮り終わるまで台本を進めない
            }
            case "burst" -> { // burst 名前 枚数 間隔tick（撮影は裏で進む。待つなら wait を足す）
                burstName = a[1];
                burstLeft = Integer.parseInt(a[2]);
                burstInterval = Integer.parseInt(a[3]);
                burstTimer = 1;
                burstIndex = 0;
            }
            case "record" -> { // record start 名前 [実時間fps] / record stop
                if (a[1].equals("start")) {
                    recordName = a[2];
                    recordFrame = 0;
                    recordLast = 0;
                    double fps = a.length > 3 ? Double.parseDouble(a[3]) : 0;
                    recordIntervalNanos = fps > 0 ? (long) (1e9 / fps) : 0;
                } else {
                    NinkaiDev.log("recorded {} frames", recordFrame);
                    recordName = null;
                }
            }
            case "ready" -> { // ready [最長tick]: まわりの地形が届いて描き終わるまで待つ
                readyLeft = a.length > 1 ? Integer.parseInt(a[1]) : 1200;
                readyCalm = 0;
            }
            case "film" -> { // film start 名前 [fps] [crf] [使うコマ 3,8,…] / film stop: コマ落ちのない等速の映像を撮る
                endFast(mc);
                if (a[1].equals("start")) {
                    BitSet picks = null;
                    if (a.length > 5) {
                        picks = new BitSet();
                        for (String s : a[5].split(",")) picks.set(Integer.parseInt(s));
                    }
                    film = new FilmRecorder(out, a[2], a.length > 3 ? Double.parseDouble(a[3]) : 60, a.length > 4 ? Integer.parseInt(a[4]) : 14, picks);
                } else {
                    film.stop();
                    film = null;
                }
            }
            case "fast" -> { // fast tick数: 描かずに早送りする
                wait = fastLeft = Integer.parseInt(a[1]);
                FilmRecorder.clock(20);
                mc.noRender = true;
            }
            case "turn" -> { // turn tick数 yaw pitch: 視線を滑らかに向ける
                turnTicks = Integer.parseInt(a[1]);
                turnStart = ticks;
                turnFrom = new float[] {mc.player.getYRot(), mc.player.getXRot()};
                turnTo = new float[] {Float.parseFloat(a[2]), Float.parseFloat(a[3])};
            }
            case "view" -> mc.options.setCameraType(switch (a[1]) {
                case "first" -> CameraType.FIRST_PERSON;
                case "back" -> CameraType.THIRD_PERSON_BACK;
                default -> CameraType.THIRD_PERSON_FRONT;
            });
            case "cam" -> camera(mc, a);
            case "hud" -> { // off=手も消える  hand=表示だけ消して、一人称の手と武器は残す
                mc.options.hideGui = a[1].equals("off");
                handOnly = a[1].equals("hand");
                if (handOnly && !guiHook) {
                    guiHook = true;
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, e -> {
                        if (handOnly) e.setCanceled(true);
                    });
                }
            }
            case "fov" -> mc.options.fov().set(Integer.parseInt(a[1]));
            case "look" -> {
                float yaw = Float.parseFloat(a[1]), pitch = Float.parseFloat(a[2]);
                mc.player.setYRot(yaw);
                mc.player.setXRot(pitch);
                mc.player.yRotO = yaw;
                mc.player.xRotO = pitch;
                mc.player.setYHeadRot(yaw);
                mc.player.yHeadRotO = yaw;
                mc.player.setYBodyRot(yaw);
                mc.player.yBodyRotO = yaw;
            }
            case "key" -> key(a);
            case "type" -> rest.chars().forEach(c -> { if (mc.screen != null) mc.screen.charTyped((char) c, 0); });
            case "raw" -> { // raw GLFWキーコード: 画面へのキー入力
                int code = Integer.parseInt(a[1]);
                if (mc.screen != null) mc.screen.keyPressed(code, 0, 0);
                else KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(code));
            }
            case "click" -> { // click GUI座標x y [button]
                double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]);
                int b = a.length > 3 ? Integer.parseInt(a[3]) : 0;
                if (mc.screen != null) {
                    mc.screen.mouseMoved(x, y);
                    mc.screen.mouseClicked(x, y, b);
                    mc.screen.mouseReleased(x, y, b);
                }
            }
            case "scroll" -> {
                if (mc.screen != null) mc.screen.mouseScrolled(Double.parseDouble(a[1]), Double.parseDouble(a[2]), 0, Double.parseDouble(a[3]));
            }
            case "screen" -> mc.setScreen(switch (a[1]) {
                case "inventory" -> new InventoryScreen(mc.player);
                case "chat" -> new ChatScreen("");
                case "pause" -> new PauseScreen(true);
                case "title" -> new TitleScreen();
                default -> null;
            });
            case "reload" -> {
                mc.reloadResourcePacks();
                wait = 5;
            }
            case "expect" -> { // expect screen クラス名 / expect noscreen
                String now = mc.screen == null ? "none" : mc.screen.getClass().getSimpleName();
                boolean ok = a[1].equals("noscreen") ? mc.screen == null : a[1].equals("screen") && now.equals(a[2]);
                NinkaiDev.log("{} expect {} (now: {})", ok ? "PASS" : "FAIL", rest, now);
            }
            case "loop" -> loops.push(new int[] {pc, Integer.parseInt(a[1])});
            case "endloop" -> {
                int[] top = loops.peek();
                if (top != null) {
                    if (--top[1] > 0) pc = top[0];
                    else loops.pop();
                }
            }
            case "call" -> { // call クラス名#staticメソッド [文字列引数...]: デバッグ用の静的メソッドをクライアント側で呼ぶ
                String[] t = a[1].split("#");
                String[] args = Arrays.copyOfRange(a, 2, a.length);
                try {
                    Class<?> c = Class.forName(t[0]);
                    try {
                        c.getMethod(t[1], String[].class).invoke(null, (Object) args);
                    } catch (NoSuchMethodException e) {
                        c.getMethod(t[1]).invoke(null);
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            case "fps" -> NinkaiDev.log("t={} fps={}", ticks, mc.getFps());
            case "pos" -> NinkaiDev.log("t={} pos={} motion={} ground={}", ticks, mc.player.position(), mc.player.getDeltaMovement(), mc.player.onGround());
            case "quit" -> finish(mc, 0);
            default -> throw new IllegalStateException("unknown command: " + a[0]);
        }
    }

    private interface ServerAction {
        void run(CommandSourceStack src);
    }

    private static void server(Minecraft mc, ServerAction action) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
            action.run((p != null ? p.createCommandSourceStack() : server.createCommandSourceStack()).withPermission(4));
        });
    }

    private static void camera(Minecraft mc, String[] a) {
        switch (a[1]) {
            case "off" -> DevCamera.off();
            case "glide" -> { // cam glide tick数 (look|orbit|track) …: いまの構図から滑らかに移る
                String[] b = new String[a.length - 2];
                System.arraycopy(a, 2, b, 0, b.length);
                camera(mc, b, Integer.parseInt(a[2]));
            }
            default -> camera(mc, a, 0);
        }
    }

    /** a[0] は読み飛ばす */
    private static void camera(Minecraft mc, String[] a, int ticks) {
        switch (a[1]) {
            case "at" -> { // cam at x y z yaw pitch
                DevCamera.fixed(vec(mc, a, 2), Float.parseFloat(a[5]), Float.parseFloat(a[6]));
            }
            case "look" -> DevCamera.lookAt(vec(mc, a, 2), vec(mc, a, 5), ticks); // cam look x y z  tx ty tz（~相対可）
            case "track" -> DevCamera.track(vec(mc, a, 2), a.length > 5 ? Double.parseDouble(a[5]) : 1.0, ticks); // cam track x y z [注視の高さ]
            case "orbit" -> // cam orbit 距離 方位(0=正面) 俯角 [高さ] [world]
                DevCamera.orbit(Double.parseDouble(a[2]), Float.parseFloat(a[3]), Float.parseFloat(a[4]),
                    a.length > 5 ? Double.parseDouble(a[5]) : 1.0, a.length <= 6 || !a[6].equals("world"), ticks);
            default -> throw new IllegalStateException("cam " + a[1]);
        }
    }

    private static Vec3 vec(Minecraft mc, String[] a, int i) {
        return new Vec3(coord(a[i], mc.player.getX()), coord(a[i + 1], mc.player.getY()), coord(a[i + 2], mc.player.getZ()));
    }

    private static double coord(String s, double base) {
        return s.startsWith("~") ? base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0) : Double.parseDouble(s);
    }

    /** key tap 名前 / key hold 名前 tick数 / key down 名前 / key up 名前。名前は KeyMapping の翻訳キー（部分一致可） */
    private void key(String[] a) {
        KeyMapping km = Arrays.stream(Minecraft.getInstance().options.keyMappings)
            .filter(k -> k.getName().equals(a[2])).findFirst()
            .or(() -> Arrays.stream(Minecraft.getInstance().options.keyMappings).filter(k -> k.getName().endsWith(a[2])).findFirst())
            .orElseThrow(() -> new IllegalStateException("no key mapping " + a[2]));
        switch (a[1]) {
            case "tap" -> {
                KeyMapping.click(km.getKey());
                km.setDown(true);
                held.put(km, 1);
            }
            case "hold" -> {
                KeyMapping.click(km.getKey());
                km.setDown(true);
                held.put(km, Integer.parseInt(a[3]));
            }
            case "down" -> {
                KeyMapping.click(km.getKey());
                km.setDown(true);
                held.put(km, -1);
            }
            case "up" -> {
                km.setDown(false);
                held.remove(km);
            }
            default -> throw new IllegalStateException("key " + a[1]);
        }
    }

    // ---------------------------------------------------------------- capture

    /** 何も描かなかった1周の終わり */
    void unseen() {
        if (film != null) film.skip();
        else if (fastLeft > 0) {
            FilmRecorder.advance();
            if (--fastLeft == 0) {
                fastLeft = 1;
                endFast(Minecraft.getInstance());
            }
        }
    }

    private void endFast(Minecraft mc) {
        if (fastLeft <= 0) return;
        fastLeft = 0;
        FilmRecorder.unclock();
        mc.noRender = false;
    }

    void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (phase != Phase.RUNNING) {
            return;
        }
        if (film != null) film.frame();
        if (turnTicks > 0 && mc.player != null) {
            float k = Math.min(1F, (ticks + mc.getTimer().getGameTimeDeltaPartialTick(true) - turnStart) / turnTicks), e = k * k * (3 - 2 * k);
            mc.player.setYRot(turnFrom[0] + net.minecraft.util.Mth.wrapDegrees(turnTo[0] - turnFrom[0]) * e);
            mc.player.setXRot(turnFrom[1] + (turnTo[1] - turnFrom[1]) * e);
            if (k >= 1F) turnTicks = 0;
        }
        List<String> names = new ArrayList<>();
        while (!pendingShots.isEmpty()) {
            names.add(pendingShots.poll());
        }
        if (recordName != null) {
            long now = System.nanoTime();
            if (now - recordLast >= recordIntervalNanos) {
                recordLast = now;
                names.add(String.format(Locale.ROOT, "%s/%05d", recordName, recordFrame++));
            }
        }
        if (names.isEmpty()) {
            return;
        }
        NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        io.submit(() -> {
            try (img) {
                for (String n : names) {
                    Path p = out.resolve(n + ".png");
                    Files.createDirectories(p.getParent());
                    img.writeToFile(p);
                }
            } catch (IOException e) {
                NinkaiDev.LOG.error("[NKDEV] write failed", e);
            }
        });
    }

    private void finish(Minecraft mc, int code) {
        phase = Phase.DONE;
        NinkaiDev.log("finish code={} ticks={}", code, ticks);
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(300);
                io.shutdown();
                io.awaitTermination(30, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            Runtime.getRuntime().halt(code);
        }, "nkdev-finish");
        t.start();
    }
}
