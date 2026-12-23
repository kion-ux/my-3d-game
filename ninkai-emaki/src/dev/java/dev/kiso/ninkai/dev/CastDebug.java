package dev.kiso.ninkai.dev;

import com.mojang.serialization.JsonOps;
import dev.kiso.ninkai.client.core.CastControl;
import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuAi;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.JutsuTasks;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.SignIndex;
import dev.kiso.ninkai.net.CastInputPayload;
import dev.kiso.ninkai.net.CastStartPayload;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.ninja.NinjaTitle;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 詠唱まわりの開発用の操作と検査。台本から {@code call dev.kiso.ninkai.dev.CastDebug#名前 引数…} で呼ぶ。
 * <pre>
 * press &lt;id&gt; / release / cancel / follow / weave tora tora cast / slot 1 / primary / secondary / special / ninja on
 * state                               両サイドの状態を1行で出す
 * expect c.phase=CHARGE s.chakra&lt;90   値を調べて PASS/FAIL を出す（変数は {@link #read}）
 * overlay on                          画面に両サイドの状態を重ねる
 * lag 200                             往復遅延を作る（0で戻す）
 * relog / logic / attack              再ログイン / 純粋な論理検査 / 不正パケット
 * </pre>
 */
public final class CastDebug {
    private static boolean overlay;
    private static boolean hooked;
    private static int lagHalfMs;
    private static int events;
    private static String lastEvent = "-";

    private CastDebug() {}

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    private static MinecraftServer server() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    private static ServerPlayer sme() {
        return server() == null || me() == null ? null : server().getPlayerList().getPlayer(me().getUUID());
    }

    private static void onServer(Consumer<ServerPlayer> c) {
        server().execute(() -> c.accept(sme()));
    }

    static ResourceLocation id(String s) {
        return s.indexOf(':') >= 0 ? NkId.of(s) : NkJutsu.REGISTRY.containsKey(NkId.of(s)) ? NkId.of(s) : ResourceLocation.fromNamespaceAndPath("ninkai_dev", "test/" + s);
    }

    // ------------------------------------------------------------ 操作

    public static void press(String[] a) { CastControl.press(id(a[0])); }
    public static void release() { CastControl.release(); }
    public static void cancel() { CastControl.cancel(); }
    public static void follow() { CastControl.followUp(); }
    public static void slot(String[] a) { CastControl.modeSlot(Integer.parseInt(a[0])); }
    public static void primary() { CastControl.modePrimary(true); CastControl.modePrimary(false); }
    public static void secondary() { CastControl.modeSecondary(true); CastControl.modeSecondary(false); }
    public static void special() { CastControl.modeSpecial(true); CastControl.modeSpecial(false); }
    public static void ninja(String[] a) { CastControl.setNinjaMode(a[0].equals("on")); }
    public static void manualBegin() { CastControl.manualBegin(); }
    public static void sign(String[] a) { CastControl.manualSign(HandSign.valueOf(a[0].toUpperCase(Locale.ROOT))); }
    public static void manualEnd() { CastControl.manualEnd(true); }
    public static void allocate(String[] a) { CastControl.allocate(NinjaStat.valueOf(a[0].toUpperCase(Locale.ROOT)), Integer.parseInt(a[1])); }

    /** 一息に手動結印する: weave tora tora cast */
    public static void weave(String[] a) {
        CastControl.manualBegin();
        for (String s : a) {
            if (s.equals("cast")) CastControl.manualEnd(true);
            else CastControl.manualSign(HandSign.valueOf(s.toUpperCase(Locale.ROOT)));
        }
    }

    // ------------------------------------------------------------ 状態

    private static String cast(CastState s) {
        StringBuilder signs = new StringBuilder();
        s.signs.forEach(x -> signs.append(x.kanji));
        return String.format(Locale.ROOT, "%s t=%d #%d %s [%s] i=%d tps=%.2f%s", s.phase, s.ticks, s.serial, s.jutsu == null ? "-" : s.jutsu.id().getPath(), signs, s.signIndex(), s.ticksPerSign, s.manual ? " manual" : "");
    }

    private static String status(NinjaStatus s) {
        return "ninja=" + s.ninjaMode + " toggles=" + s.toggles + " mode=" + s.mode + " slot=" + s.modeSlot + " ammo=" + s.modeAmmo;
    }

    private static String data(NinjaData d) {
        return String.format(Locale.ROOT, "lv=%d exp=%d pt=%d ck=%.1f/%.0f st=%.1f/%.0f learned=%d mon=%d cd=%s", d.level, d.exp, d.points, d.chakra, d.maxChakra(), d.stamina, d.maxStamina(), d.learned.size(), d.mon, d.cooldownUntil.keySet());
    }

    public static void state() {
        LocalPlayer p = me();
        ServerPlayer s = sme();
        NinkaiDev.log("C {} | {} | {} | {}", cast(CastState.of(p)), status(NinjaStatus.of(p)), data(NinjaData.of(p)), CastControl.debug());
        if (s != null) NinkaiDev.log("S {} | {} | {}", cast(CastState.of(s)), status(NinjaStatus.of(s)), data(NinjaData.of(s)));
        CastFeedback.Failure f = CastFeedback.failure();
        CastFeedback.LastCast l = CastFeedback.lastCast();
        NinkaiDev.log("fail={} last={} follow={}", f == null ? "-" : f.text().getString(), l == null ? "-" : l.title().getString(), CastFeedback.followPrompt());
    }

    /** いちばん近い、プレイヤーでない生き物 */
    private static LivingEntity npc(boolean client) {
        Entity center = client ? me() : sme();
        return center.level().getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(64), e -> e instanceof Mob && e.isAlive()).stream()
            .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(center))).orElse(null);
    }

    private static Object read(String key) {
        String[] k = key.split("\\.", 2);
        if (k.length == 1) {
            CastFeedback.Failure f = CastFeedback.failure();
            return switch (key) {
                case "fail" -> f == null ? "-" : f.reason().name();
                case "failtext" -> f == null ? "-" : f.text().getString();
                case "last" -> CastFeedback.lastCast() == null ? "-" : CastFeedback.lastCast().jutsu().id().getPath();
                case "lasttitle" -> CastFeedback.lastCast() == null ? "-" : CastFeedback.lastCast().title().getString();
                case "follow" -> CastControl.followUpReady() ? "ready" : CastFeedback.followPrompt() != null ? "soon" : "-";
                case "events" -> events;
                case "tasks" -> JutsuTasks.pending(sme().serverLevel());
                case "manual" -> CastControl.manualActive();
                case "candidates" -> CastControl.manualCandidates().size();
                default -> throw new IllegalArgumentException(key);
            };
        }
        boolean client = k[0].equals("c") || k[0].equals("cn");
        LivingEntity who = switch (k[0]) {
            case "c" -> me();
            case "s" -> sme();
            case "cn", "sn" -> npc(client);
            default -> throw new IllegalArgumentException(key);
        };
        if (who == null) return "none";
        CastState st = CastState.of(who);
        NinjaStatus ns = NinjaStatus.of(who);
        String[] sub = k[1].split(":", 2);
        switch (sub[0]) {
            case "phase": return st.phase.name();
            case "ticks": return st.ticks;
            case "sign": return st.signIndex();
            case "signs": return st.signs.size();
            case "jutsu": return st.jutsu == null ? "-" : st.jutsu.id().getPath();
            case "serial": return st.serial;
            case "tps": return st.ticksPerSign;
            case "toggles": return ns.toggles.size();
            case "mode": return ns.mode == null ? "-" : ns.mode.getPath();
            case "slot": return ns.modeSlot;
            case "ammo": return ns.modeAmmo;
            case "ninja": return ns.ninjaMode;
            case "hp": return who.getHealth();
            case "maxhp": return who.getMaxHealth();
            case "speed": return who.getDeltaMovement().horizontalDistance();
            default: break;
        }
        NinjaData d = NinjaData.of((net.minecraft.world.entity.player.Player) who);
        return switch (sub[0]) {
            case "chakra" -> d.chakra;
            case "stamina" -> d.stamina;
            case "level" -> d.level;
            case "exp" -> d.exp;
            case "points" -> d.points;
            case "learned" -> d.learned.size();
            case "mon" -> d.mon;
            case "cd" -> d.cooldownLeft(id(sub[1]), who.level().getGameTime());
            case "mastery" -> d.mastery(id(sub[1]));
            case "rep" -> d.reputation.getOrDefault(sub[1], 0);
            case "stat" -> d.stat(NinjaStat.valueOf(sub[1].toUpperCase(Locale.ROOT)));
            case "affinity" -> d.affinity == null ? "-" : d.affinity.getSerializedName();
            default -> throw new IllegalArgumentException(key);
        };
    }

    public static void expect(String[] a) {
        for (String cond : a) {
            int i = 0;
            while (i < cond.length() && "=<>!".indexOf(cond.charAt(i)) < 0) i++;
            char op = cond.charAt(i);
            String key = cond.substring(0, i), want = cond.substring(i + 1);
            Object got = read(key);
            boolean ok;
            if (got instanceof Number n && op != '~') {
                double g = n.doubleValue(), w = Double.parseDouble(want);
                ok = op == '=' ? Math.abs(g - w) < 0.011 : op == '<' ? g < w : op == '>' ? g > w : g != w;
            } else {
                ok = op == '=' ? String.valueOf(got).equals(want) : !String.valueOf(got).equals(want);
            }
            NinkaiDev.log("{} {} (now {})", ok ? "PASS" : "FAIL", cond, got);
        }
    }

    /** 両サイドのチャクラのずれ */
    public static void drift(String[] a) {
        float d = Math.abs(NinjaData.of(me()).chakra - NinjaData.of(sme()).chakra);
        NinkaiDev.log("{} chakra drift {} < {}", d < Float.parseFloat(a[0]) ? "PASS" : "FAIL", d, a[0]);
    }

    /** 撮影台を元に戻す: 術で変えた地形・残っている演出 */
    public static void restore() {
        onServer(p -> dev.kiso.ninkai.combat.terrain.TempBlocks.restoreNow(p.serverLevel(), null));
        dev.kiso.ninkai.client.fx.FxEngine.clear();
    }

    /** 術を選ぶだけ（画面の表示をそろえる） */
    public static void select(String[] a) {
        dev.kiso.ninkai.client.input.JutsuSelection.select(NkJutsu.REGISTRY.get(id(a[0])));
    }

    // ------------------------------------------------------------ サーバー側の準備

    /** 自分に固定ダメージ（無敵時間なし） */
    public static void hurt(String[] a) {
        onServer(p -> {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), Float.parseFloat(a[0]));
        });
    }

    public static void hurtNpc(String[] a) {
        onServer(p -> {
            LivingEntity n = npc(false);
            n.invulnerableTime = 0;
            n.hurt(n.damageSources().playerAttack(p), Float.parseFloat(a[0]));
        });
    }

    /** 近くのモブが、自分を標的に術を自動で選んで使い続ける */
    public static void npcBrain(String[] a) {
        List<Jutsu> known = Arrays.stream(a).map(s -> NkJutsu.REGISTRY.get(id(s))).toList();
        onServer(p -> {
            Mob n = (Mob) npc(false);
            n.setTarget(p);
            JutsuAi.Brain brain = new JutsuAi.Brain(known, 10, 20);
            JutsuTasks.schedule(p.serverLevel(), n, 0, 1, 400, i -> brain.tick(n));
        });
    }

    public static void countEvents() {
        if (hooked) return;
        hooked = true;
        NeoForge.EVENT_BUS.addListener(JutsuCastEvent.Post.class, e -> {
            events++;
            lastEvent = e.caster().getName().getString() + ":" + e.jutsu().id().getPath() + " first=" + e.firstUse() + " power=" + e.run().power;
            NinkaiDev.log("EVENT cast {}", lastEvent);
        });
    }

    // ------------------------------------------------------------ 遅延

    /** 受信側の両端で半分ずつ待たせる。サーバーの遅延計測も同じ値にする */
    public static void lag(String[] a) throws ReflectiveOperationException {
        int rtt = Integer.parseInt(a[0]);
        lagHalfMs = rtt / 2;
        install(Minecraft.getInstance().getConnection().getConnection());
        Connection sc = sme().connection.getConnection();
        install(sc);
        for (Field f : ServerCommonPacketListenerImpl.class.getDeclaredFields()) {
            if (f.getName().equals("latency")) {
                f.setAccessible(true);
                f.setInt(sme().connection, rtt);
            }
        }
        NinkaiDev.log("lag rtt={}ms", rtt);
    }

    private static void install(Connection c) {
        Channel ch = c.channel();
        if (ch.pipeline().get("nk_lag") != null) return;
        ch.pipeline().addBefore("packet_handler", "nk_lag", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) {
                if (lagHalfMs <= 0) ctx.fireChannelRead(msg);
                else ctx.executor().schedule(() -> ctx.fireChannelRead(msg), lagHalfMs, TimeUnit.MILLISECONDS);
            }
        });
    }

    // ------------------------------------------------------------ 再ログイン

    public static void respawn() { me().respawn(); }

    public static void relog() {
        Minecraft mc = Minecraft.getInstance();
        mc.level.disconnect();
        mc.disconnect();
        mc.setScreen(new TitleScreen());
        mc.createWorldOpenFlows().openWorld("nkdev", () -> NinkaiDev.log("FAIL relog"));
    }

    // ------------------------------------------------------------ 不正な入力

    /** 改造クライアントを想定した送信。何も起きず、切断もされないこと */
    public static void attack() {
        PacketDistributor.sendToServer(new CastStartPayload(ResourceLocation.fromNamespaceAndPath("evil", "no_such_jutsu"), 5));
        PacketDistributor.sendToServer(new CastStartPayload(id("instant"), -123456));
        for (int v : new int[] {-1, 13, 9999, Integer.MIN_VALUE}) {
            PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.MANUAL_SIGN, v));
            PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.MODE_SLOT, v));
            PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.ALLOCATE, v));
        }
        PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.ALLOCATE, -5 << 8));
        PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.MODE_PRIMARY, 1));
        PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.FOLLOW_UP, 0));
        PacketDistributor.sendToServer(new CastInputPayload(CastInputPayload.Action.MANUAL_END, 1));
    }

    public static void spam(String[] a) {
        for (int i = 0; i < Integer.parseInt(a[0]); i++) PacketDistributor.sendToServer(new CastStartPayload(id("instant"), i));
    }

    /** 検証を飛ばして開始だけ送る（未習得・クールダウン中・チャクラ不足をサーバーが弾くか） */
    public static void rawStart(String[] a) {
        PacketDistributor.sendToServer(new CastStartPayload(id(a[0]), 777));
    }

    // ------------------------------------------------------------ 論理検査

    private static void check(String name, boolean ok) {
        NinkaiDev.log("{} logic: {}", ok ? "PASS" : "FAIL", name);
    }

    public static void logic() {
        NinjaData d = new NinjaData();
        d.level = 37;
        d.exp = 12;
        d.points = 4;
        d.stats[NinjaStat.KI.ordinal()] = 9;
        d.chakra = 55.5F;
        d.learned.put(NkId.of("katon/hibana"), 812);
        d.learned.put(ResourceLocation.fromNamespaceAndPath("gone", "removed_mod"), 3);
        d.cooldownUntil.put(NkId.of("katon/hibana"), 9999L);
        d.cooldownTotal.put(NkId.of("katon/hibana"), 80);
        d.reputation.put("homura", -20);
        d.mon = 777;
        d.affinity = School.HYOTON;
        var json = NinjaData.CODEC.encodeStart(JsonOps.INSTANCE, d).getOrThrow();
        NinjaData r = NinjaData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        check("保存→読込で同じ", NinjaData.CODEC.encodeStart(JsonOps.INSTANCE, r).getOrThrow().equals(json) && r.stat(NinjaStat.KI) == 9 && r.learned.size() == 2);
        check("空の保存データでも読める", NinjaData.CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow().level == 1);
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        NinjaData.STREAM_CODEC.encode(b, d);
        NinjaData n = NinjaData.STREAM_CODEC.decode(b);
        check("同期の往復", n.level == 37 && n.mastery(NkId.of("katon/hibana")) == 812 && n.affinity == School.HYOTON && b.readableBytes() == 0);
        check("最大チャクラの式", Math.abs(d.maxChakra() - (100 + 37 * 4 + 9 * 12)) < 0.01F);

        check("熟練度の段階", Mastery.of(0) == Mastery.SHODEN && Mastery.of(149) == Mastery.SHODEN && Mastery.of(150) == Mastery.CHUUDEN
            && Mastery.of(400) == Mastery.OKUDEN && Mastery.of(800) == Mastery.KAIDEN && Mastery.of(1000) == Mastery.KAIDEN);
        check("称号", NinjaTitle.of(1) == NinjaTitle.MINARAI && NinjaTitle.of(5) == NinjaTitle.GENIN && NinjaTitle.of(17) == NinjaTitle.GENIN
            && NinjaTitle.of(18) == NinjaTitle.CHUUNIN && NinjaTitle.of(90) == NinjaTitle.NINSEI);
        boolean rising = true;
        long sum = 0;
        for (int l = 1; l < 100; l++) {
            rising &= NinjaLogic.expToNext(l + 1) > NinjaLogic.expToNext(l);
            sum += NinjaLogic.expToNext(l);
        }
        check("経験値の曲線は単調（合計 " + sum + "）", rising && sum > 100_000 && sum < 500_000);

        List<List<HandSign>> seen = new ArrayList<>();
        List<String> dup = new ArrayList<>();
        for (Jutsu j : NkJutsu.REGISTRY) {
            if (j.signs().isEmpty()) continue;
            if (seen.contains(j.signs())) dup.add(j.id().toString());
            seen.add(j.signs());
            if (SignIndex.find(j.signs()) == null) dup.add("lost " + j.id());
        }
        check("印の列は重複しない " + dup, dup.isEmpty());
        List<ResourceLocation> all = NkJutsu.REGISTRY.stream().map(Jutsu::id).toList();
        check("候補の絞り込み", SignIndex.candidates(all, List.of()).size() >= SignIndex.candidates(all, List.of(HandSign.TORA)).size()
            && SignIndex.candidates(all, List.of(HandSign.TORA)).stream().allMatch(j -> j.signs().getFirst() == HandSign.TORA)
            && SignIndex.find(List.of(), List.of(HandSign.TORA, HandSign.TORA)) == null);

        Jutsu j = NkJutsu.REGISTRY.get(id("instant"));
        var auto = JutsuMath.compute(me(), j, false);
        var manual = JutsuMath.compute(me(), j, true);
        check("手動結印は威力1.25倍・消費0.8倍", Math.abs(manual.power / auto.power - 1.25F) < 0.001F && Math.abs(manual.cost / auto.cost - 0.8F) < 0.001F);
        check("印は2.2tickより速くならない", auto.ticksPerSign >= JutsuMath.MIN_SIGN_TICKS);
        CoreRules rules = CoreRules.of(me().level());
        check("設定がクライアントに届いている " + rules, rules.maxLevel() == CoreRules.server().maxLevel());

        CastState s = new CastState();
        s.phase = CastState.Phase.SIGNS;
        s.signs = List.of(HandSign.TORA, HandSign.MI, HandSign.NE);
        int[] at = new int[3];
        for (int t = 0; t < s.signTicksTotal(); t++) {
            at[s.signIndex()]++;
            s.tick();
        }
        check("印は均等に進む " + Arrays.toString(at), at[0] == 5 && at[1] == 5 && at[2] == 5 && s.signIndex() == 2);
        s.phase = CastState.Phase.RELEASE;
        s.ticks = 0;
        for (int t = 0; t < CastState.RELEASE_TICKS; t++) s.tick();
        check("余韻は自分で終わる", s.phase == CastState.Phase.NONE);
    }

    // ------------------------------------------------------------ 画面表示

    public static void overlay(String[] a) {
        if (!overlay) NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, e -> draw(e.getGuiGraphics()));
        overlay = true;
    }

    private static void draw(GuiGraphics g) {
        if (me() == null || sme() == null) return;
        List<String> lines = new ArrayList<>();
        lines.add("C " + cast(CastState.of(me())));
        lines.add("S " + cast(CastState.of(sme())));
        lines.add(status(NinjaStatus.of(me())));
        lines.add(data(NinjaData.of(me())));
        CastFeedback.Failure f = CastFeedback.failure();
        if (f != null) lines.add("✕ " + f.text().getString() + "  " + f.age() + "ms");
        CastFeedback.LastCast l = CastFeedback.lastCast();
        if (l != null) lines.add("◎ " + l.title().getString() + "  " + l.age() + "ms");
        CastFeedback.FollowPrompt w = CastFeedback.followPrompt();
        if (w != null) lines.add("左クリック — " + net.minecraft.network.chat.Component.translatable(w.langKey()).getString() + (w.ready() ? "" : " (まだ)") + " " + w.left());
        LivingEntity n = npc(true);
        if (n != null) lines.add("NPC " + cast(CastState.of(n)) + " hp=" + n.getHealth());
        int y = 4;
        for (String s : lines) {
            g.fill(2, y - 1, 6 + Minecraft.getInstance().font.width(s), y + 9, 0xA0101014);
            g.drawString(Minecraft.getInstance().font, s, 4, y, 0xF2E8D0);
            y += 11;
        }
    }
}
