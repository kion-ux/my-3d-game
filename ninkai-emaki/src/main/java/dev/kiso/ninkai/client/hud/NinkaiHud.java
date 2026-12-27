package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/**
 * HUD への窓口（クライアントのメインスレッドから呼ぶ）。詳しい例は docs/api/hud.md。
 * 術・印・失敗・習得の表示は自動なので、呼ぶ必要はない。
 */
public final class NinkaiHud {
    /** 知らせの札の種類。左の印章の字と色が変わる */
    public enum Seal {
        LEARNED("習", 0xFFC23A2C), LEVEL("昇", 0xFFB8862E), TITLE("称", 0xFFB8862E), MASTERY("伝", 0xFF7E4FA8), FIRST("初", 0xFF3E7D5A),
        FAME("評", 0xFF3B5E9E), MISSION("任", 0xFFC23A2C), DONE("了", 0xFF3E7D5A), FAILED("失", 0xFF55505C), MONEY("銭", 0xFFB8862E), INFO("報", 0xFF55505C);

        final String kanji;
        final int argb;

        Seal(String kanji, int argb) {
            this.kanji = kanji;
            this.argb = argb;
        }
    }

    /**
     * 追跡中の任務1件。
     *
     * @param progress 進み（goal が 1 以下なら数字は出さない）
     * @param target   行き先。null なら方角を出さない
     */
    public record Mission(Component title, Component objective, int progress, int goal, @Nullable BlockPos target) {}

    /** 毎tick呼ばれる。同じ内容の間は同じ List を返すと軽い */
    @FunctionalInterface
    public interface MissionSource {
        List<Mission> missions();
    }

    /** @param level 0以下なら出さない @param title 名の上の小さな肩書き（「黒縄衆・頭目」など） */
    public record Nameplate(Component name, int level, @Nullable School school, @Nullable Component title) {}

    /** 知らない相手なら null を返す */
    @FunctionalInterface
    public interface NameplateSource {
        @Nullable Nameplate of(LivingEntity e);
    }

    record NoticeCard(Seal seal, Component title, Component detail, @Nullable Jutsu jutsu, boolean grand) {}

    record Area(Component name, @Nullable Component subtitle, @Nullable String crest, int argb) {}

    static final Deque<NoticeCard> NOTICES = new ArrayDeque<>();
    static final Deque<Area> AREAS = new ArrayDeque<>();
    static MissionSource missions = List::of;
    static final List<NameplateSource> NAMEPLATES = new ArrayList<>();
    static final List<Predicate<Component>> BOSSES = new ArrayList<>();

    private NinkaiHud() {}

    /** 右から滑り込む札。続けて呼ぶと順に出る */
    public static void notice(Seal seal, Component title, Component detail) {
        if (NOTICES.size() < 24) NOTICES.add(new NoticeCard(seal, title, detail, null, false));
    }

    /**
     * 里や陣地に入った時の題字。同じ名前が続けて来ても1度しか出さない。
     *
     * @param subtitle 名の下の小さな一行。null 可
     * @param crest    里の紋 {@code homura / hayate / ikazuchi / iwao / mio}。null なら円相
     * @param argb     飛沫と区切りの色。例 {@code 0xFFC23A2C}
     */
    public static void areaTitle(Component name, @Nullable Component subtitle, @Nullable String crest, int argb) {
        Area last = AREAS.peekLast();
        if (last != null && last.name.equals(name)) return;
        if (AREAS.size() < 3) AREAS.add(new Area(name, subtitle, crest, argb));
    }

    /** 他者（ボスなど）の大技の名を画面中央上に出す。自分の術は自動で出る */
    public static void callout(Jutsu jutsu, @Nullable Component user) {
        TitlePart.call(jutsu, jutsu.displayName().getString(), user);
    }

    public static void missions(MissionSource source) {
        missions = source;
    }

    /** 名札の中身を教える。先に登録したものが優先 */
    public static void nameplate(NameplateSource source) {
        NAMEPLATES.add(source);
    }

    /** 筆の体力帯で描くボスを増やす。{@code entity.ninkai.*} の名を持つものは登録しなくてよい */
    public static void boss(Predicate<Component> name) {
        BOSSES.add(name);
    }

    /** 左上の情報の下端と右端（GUI単位）。別の表示を足す時に避ける */
    public static float headerBottom() {
        return Hud.headerBottom;
    }

    /** 画面上の中央に自前の帯を出す時、その下端を毎フレーム知らせる（0=無し）。題字や崩しの札がその下へよける */
    public static void reserveTop(float bottom) {
        reserved = bottom;
    }

    static float reserved;
    static final List<Predicate<LivingEntity>> OWN = new ArrayList<>();

    /** 自前の帯を持つ相手。頭の上の名札は出さない */
    public static void unlabelled(Predicate<LivingEntity> who) {
        OWN.add(who);
    }

    /** 左上の並びの一段目の下端 */
    public static float headerRow() {
        return Hud.headerRowBottom;
    }

    public static float headerRight() {
        return Hud.headerRight;
    }
}
