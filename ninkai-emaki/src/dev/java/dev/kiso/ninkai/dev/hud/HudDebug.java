package dev.kiso.ninkai.dev.hud;

import dev.kiso.ninkai.client.core.CastControl;
import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.client.hud.HudConfig;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.net.NoticePayload;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.glfw.GLFW;

/**
 * HUD のどの状態でも台本から作れるようにする道具。{@code call dev.kiso.ninkai.dev.hud.HudDebug#名前 引数…}
 * <pre>
 * scale 3 / size 854 480          GUIの大きさ・窓の大きさ（窓は --size の範囲内で縮められる）
 * select saton/suna_tsunami       選ぶ      press / release / cancel
 * weave TORA MI … / weaveEnd      手動結印
 * fail NO_CHAKRA 40 31            失敗の文   notice LEARNED katon/guren_ohdama
 * area homura / missions 2 / plates / ammo 4 / slot 1 / callout katon/x 名
 * set header.scale 1.5            設定をその場で変える
 * </pre>
 */
public final class HudDebug {
    private HudDebug() {}

    private static Jutsu jutsu(String id) {
        Jutsu j = NkJutsu.REGISTRY.get(NkId.of(id));
        if (j == null) throw new IllegalArgumentException("術がない: " + id);
        return j;
    }

    public static void scale(String[] a) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.guiScale().set(Integer.parseInt(a[0]));
        mc.resizeDisplay();
    }

    public static void size(String[] a) {
        GLFW.glfwSetWindowSize(Minecraft.getInstance().getWindow().getWindow(), Integer.parseInt(a[0]), Integer.parseInt(a[1]));
    }

    public static void select(String[] a) {
        JutsuSelection.select(jutsu(a[0]));
    }

    /** 一覧の n 番目の術を選ぶ */
    public static void pick(String[] a) {
        List<Jutsu> r = JutsuSelection.ring(School.valueOf(a[0].toUpperCase(Locale.ROOT)));
        JutsuSelection.select(r.get(Integer.parseInt(a[1])));
    }

    public static void press() {
        CastControl.press(JutsuSelection.selected().id());
    }

    public static void release() {
        CastControl.release();
    }

    public static void cancel() {
        CastControl.cancel();
    }

    public static void follow() {
        CastControl.followUp();
    }

    private static void weaveCall(String name, Class<?> type, Object arg) {
        try {
            Method m = type == null ? ManualWeave.class.getDeclaredMethod(name) : ManualWeave.class.getDeclaredMethod(name, type);
            m.setAccessible(true);
            if (type == null) m.invoke(null);
            else m.invoke(null, arg);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void weave(String[] a) {
        weaveCall("begin", null, null);
        for (String s : a) weaveCall("type", int.class, HandSign.valueOf(s).ordinal());
    }

    public static void weaveEnd(String[] a) {
        weaveCall("end", boolean.class, a.length > 0);
    }

    public static void fail(String[] a) {
        CastFail.Reason r = CastFail.Reason.valueOf(a[0]);
        float need = a.length > 1 ? Float.parseFloat(a[1]) : 0F, have = a.length > 2 ? Float.parseFloat(a[2]) : 0F;
        Jutsu j = JutsuSelection.selected();
        CastFeedback.fail(new CastFail(r, j == null ? null : j.id(), need, have, null));
    }

    public static void notice(String[] a) {
        CastFeedback.notice(new NoticePayload(NoticePayload.Kind.valueOf(a[0]), a[1].contains("/") ? "ninkai:" + a[1] : a[1],
            a.length > 2 ? Integer.parseInt(a[2]) : 0, a.length > 3 ? Integer.parseInt(a[3]) : 0));
    }

    public static void area(String[] a) {
        int c = switch (a[0]) {
            case "homura" -> 0xFFC8412C;
            case "hayate" -> 0xFF3E9C8C;
            case "ikazuchi" -> 0xFF5B78C8;
            case "iwao" -> 0xFFB07A3C;
            default -> 0xFF3F7FB8;
        };
        NinkaiHud.areaTitle(Component.translatable("faction.ninkai." + a[0]), Component.translatable("ninkai_dev.area.sub"), a[0], c);
    }

    public static void missions(String[] a) {
        int n = Integer.parseInt(a[0]);
        BlockPos me = Minecraft.getInstance().player.blockPosition();
        List<NinkaiHud.Mission> all = List.of(
            new NinkaiHud.Mission(Component.translatable("ninkai_dev.mission1"), Component.translatable("ninkai_dev.mission1.goal"), a.length > 1 ? Integer.parseInt(a[1]) : 3, 8, me.offset(120, 0, 60)),
            new NinkaiHud.Mission(Component.translatable("ninkai_dev.mission2"), Component.translatable("ninkai_dev.mission2.goal"), 0, 1, me.offset(-400, 0, 233)),
            new NinkaiHud.Mission(Component.translatable("ninkai_dev.mission3"), Component.translatable("ninkai_dev.mission3.goal"), 5, 5, null));
        List<NinkaiHud.Mission> some = all.subList(0, n);
        NinkaiHud.missions(() -> some);
    }

    /** 敵に仮の名札（肩書き・レベル・系統）を付ける */
    public static void plates() {
        NinkaiHud.nameplate((LivingEntity e) -> e instanceof Monster
            ? new NinkaiHud.Nameplate(Component.translatable("ninkai_dev.enemy"), 24, School.KATON, Component.translatable("faction.ninkai.kokujoushuu")) : null);
    }

    public static void ammo(String[] a) {
        NinjaStatus.of(Minecraft.getInstance().player).modeAmmo = Integer.parseInt(a[0]);
    }

    /** 術装の代役。サーバーを通さず見た目だけ切り替える。引数なしで解除 */
    public static void mode(String[] a) {
        NinjaStatus s = NinjaStatus.of(Minecraft.getInstance().player);
        s.mode = a.length == 0 ? null : NkId.of(a[0]);
        s.modeSlot = a.length > 1 ? Integer.parseInt(a[1]) : 0;
        s.modeAmmo = a.length > 2 ? Integer.parseInt(a[2]) : 6;
    }

    /** オンになっている術を見た目だけ差し替える */
    public static void toggles(String[] a) {
        var set = NinjaStatus.of(Minecraft.getInstance().player).toggles;
        set.clear();
        for (String s : a) set.add(NkId.of(s));
    }

    public static void callout(String[] a) {
        NinkaiHud.callout(jutsu(a[0]), a.length > 1 ? Component.translatable(a[1]) : null);
    }

    @SuppressWarnings("unchecked")
    public static void set(String[] a) {
        ModConfigSpec.ConfigValue<Object> v = (ModConfigSpec.ConfigValue<Object>) HudConfig.SPEC.getValues().get(a[0]);
        Object now = v.get();
        v.set(now instanceof Boolean ? Boolean.valueOf(a[1]) : now instanceof Integer ? Integer.valueOf(a[1]) : (Object) Double.valueOf(a[1]));
    }

    public static void lock() {
        dev.kiso.ninkai.client.camera.LockOn.toggle();
    }
}
