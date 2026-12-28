package dev.kiso.ninkai.client.fx.stage;

import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;

/**
 * 作画。アニメの編集にあたる見せ方を、術者本人の画面にだけ掛ける（{@code if (c.mine())} で囲む）。
 *
 * <pre>
 * Sakuga.cutin(e, Sakuga.Men.OBI, School.KATON);              // 目元のカットイン。術者本人の姿・装束・構えをその場で描く
 * cuts.cut(20)….wipe(Sakuga.Wipe.KIRI, 6);                    // 前のカットを切り裂いて、このカットへ入る
 * cuts.cut(20)….paint(Sakuga.Look.HANGA, 0x1A1030, 0xF2B050); // このカットの間、画面が版画になる
 * Sakuga.hold(4, 0.05F);                                      // 止め絵。当たった一枚を止めて、じりっと寄る
 * </pre>
 * {@link dev.kiso.ninkai.client.camera.CutList} の A級・S級は、カットイン（S級は大題字も）を自分で出す。
 * どれも時間はワールドの tick で進み、サーバーの術の進みとはずれない。光過敏の設定では、白い閃きと原画調を出さない。
 */
public final class Sakuga {
    /** 場面転換 */
    public enum Wipe {
        /** 斜めに一太刀。前の絵が二つに割れて滑り落ちる */
        KIRI,
        /** 墨がにじんで覆い、また引いて次の絵になる */
        SUMI,
        /** 紙を破る */
        YABURE,
        /** 太い筆がひと刷毛で次の絵を塗る */
        HARAI,
        /** 白く焼けて次の絵が出る */
        HIKARI
    }

    /** 画面の描き方 */
    public enum Look {
        /** 原画: 紙に鉛筆の線と斜線。ごく短く（2〜4 tick） */
        GENGA,
        /** 版画: 太い墨の輪郭と、4色に刷り分けた平らな色 */
        HANGA
    }

    /** 目元のカットイン */
    public enum Men {
        /** 斜めの帯（18 tick）。A級 */
        OBI(18),
        /** 細い切れ目が開き、目元がせり上がり、画面いっぱいに広がって割れる（26 tick）。S級 */
        KAIGAN(26);

        public final int ticks;

        Men(int ticks) {
            this.ticks = ticks;
        }
    }

    @Nullable static Wipe wipe;
    static int wipeAge, wipeTicks = 1, wipeRgb = 0xFFFFFF;
    static float seed;
    static int holdAge, holdTicks;
    /** 控えが、前に使った時の古い絵のまま */
    static boolean stale;
    static float holdZoom;
    /** 前の絵を取り込む合図。描画側が下ろす */
    static boolean grab;
    @Nullable static Look look;
    static int lookAge, lookIn, lookHold, lookOut, lookInk, lookLight;
    /** 印の小窓。中心は右端から KOMA_X、下から KOMA_Y（画面の高さ=1） */
    static final float KOMA_X = 0.27F, KOMA_Y = 0.60F;
    static float koma;
    static int komaIndex = -1, komaAge, komaSerial;
    static boolean komaOut;
    static Iro komaIro = Iro.of(School.NINPO);
    @Nullable private static dev.kiso.ninkai.jutsu.HandSign komaSign;
    @Nullable static LivingEntity who;
    static Men men = Men.OBI;
    static School school = School.NINPO;
    static Iro iro = Iro.of(School.NINPO);

    /** 画面を染める三色。秘伝は流派の色を使う */
    public record Iro(int main, int bright, int dark) {
        public static Iro of(School s) {
            return new Iro(s.main, s.bright, s.dark);
        }

        public static Iro of(dev.kiso.ninkai.jutsu.Jutsu j) {
            var s = j.style();
            return s == null ? of(j.school()) : new Iro(s.main, s.bright, s.dark);
        }
    }
    static int menAge;
    private static int armed;

    private Sakuga() {}

    // ------------------------------------------------------------ 使う側

    /** 目元のカットイン。どの向きを見ていても、頭の骨の正面から写す */
    public static void cutin(LivingEntity e, Men kind, School s) {
        if (FxShared.shaderPack() && !FxShared.ready()) return;
        who = e;
        men = kind;
        school = s;
        iro = Iro.of(s);
        menAge = 0;
        Stage.quiet(kind.ticks);
        sound(kind == Men.KAIGAN ? "sakuga.kaigan" : "sakuga.obi", 1);
    }

    /** 系統を持たない者（夜叉など）の目元。色を自分で決める */
    public static void cutin(LivingEntity e, Men kind, Iro color) {
        cutin(e, kind, School.NINPO);
        if (who == e) iro = color;
    }

    /** 画面の上で鳴る音 */
    public static void sound(String id, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(dev.kiso.ninkai.util.NkId.of(id)), pitch, 1F));
    }

    /** いま画面にある絵を残し、それを wipe で片づけて新しい絵を見せる */
    public static void wipe(Wipe w, int ticks, int rgb) {
        if (armed <= 0) return;
        wipe = w == Wipe.HIKARI && FxShared.photosensitive() ? Wipe.SUMI : w;
        wipeTicks = Math.max(2, ticks);
        wipeAge = 0;
        wipeRgb = rgb;
        seed = (seed * 7.31F + 0.37F) % 1F;
        holdTicks = 0;
        grab = true;
        sound("sakuga." + wipe.name().toLowerCase(java.util.Locale.ROOT), 1);
    }

    /** 止め絵。ticks の間、画面を一枚の絵として止め、zoom の割合だけ寄る。世界は後ろで進み続ける。2〜5 tick */
    public static void hold(int ticks, float zoom) {
        if (armed <= 0 || wipe != null) return;
        holdTicks = ticks;
        holdAge = 0;
        holdZoom = zoom;
        seed = (seed * 7.31F + 0.37F) % 1F;
        grab = true;
        sound("sakuga.tome", 1);
    }

    /** 画面の描き方を変える。ink=墨・影の色 light=光の色。間の色は自動で作る */
    public static void look(Look l, int in, int hold, int out, int ink, int light) {
        if (l == Look.GENGA && FxShared.photosensitive()) return;
        look = l;
        lookAge = 0;
        lookIn = Math.max(1, in);
        lookHold = hold;
        lookOut = Math.max(1, out);
        lookInk = ink;
        lookLight = light;
    }

    /** 前の絵を毎フレーム控えておく間（tick）。{@link #wipe} と {@link #hold} は、控えがある間だけ効く */
    public static void arm(int ticks) {
        if (armed <= 0) stale = true;
        armed = Math.max(armed, ticks);
    }

    /** 全部やめる（カットを抜けた時） */
    public static void clear() {
        wipe = null;
        look = null;
        who = null;
        koma = 0;
        holdTicks = armed = 0;
        grab = false;
    }

    // ------------------------------------------------------------ 内部

    /** S級: 印の終わりの1秒あまりに目を見開き、大題字を重ねる。A級と手で結んだS級: 放つ瞬間に帯 */
    private static void cast() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        CastState st = CastState.of(p);
        boolean fresh = st.serial != serial;
        if (fresh) {
            serial = st.serial;
            opened = named = titled = false;
        }
        if (st.jutsu == null || st.jutsu.rank().ordinal() < JutsuRank.A.ordinal() || !MoveClientConfig.CUTS.get().allows(st.jutsu.rank())) return;
        boolean s = st.jutsu.rank() == JutsuRank.S;
        if (st.phase == CastState.Phase.SIGNS) {
            if (s && !st.manual && !opened && MoveClientConfig.CUTIN.get() && st.signTicksTotal() - st.ticks <= Men.KAIGAN.ticks) {
                opened = true;
                cutin(p, Men.KAIGAN, st.jutsu.school());
                iro = Iro.of(st.jutsu);
            }
            if (s && opened && !titled && who == p && menAge >= 9) {
                titled = true;
                Daiji.show(st.jutsu);
            }
        } else if (!named && (st.phase == CastState.Phase.RELEASE || st.phase == CastState.Phase.CHANNEL)) {
            named = true;
            if (!opened && MoveClientConfig.CUTIN.get()) {
                cutin(p, Men.OBI, st.jutsu.school());
                iro = Iro.of(st.jutsu);
            }
            if (s && !titled) Daiji.show(st.jutsu);
        }
    }

    /** 印を結ぶ間、手元を写す小窓。印が進むたびに向きが変わる */
    private static void weave() {
        LocalPlayer p = Minecraft.getInstance().player;
        CastState st = p == null ? null : CastState.of(p);
        boolean on = st != null && st.phase == CastState.Phase.SIGNS && !st.manual && st.jutsu != null && !st.signs.isEmpty() && who == null && st.jutsu.rank().ordinal() >= JutsuRank.A.ordinal()
            && MoveClientConfig.CUTIN.get() && MoveClientConfig.CUTS.get().allows(st.jutsu.rank()) && p.hurtTime == 0;
        komaOut = !on;
        koma = Math.max(0, Math.min(1, koma + (on ? 0.34F : -0.34F)));
        komaAge++;
        if (!on) return;
        komaIro = Iro.of(st.jutsu);
        int i = st.signIndex();
        if (i != komaIndex || st.serial != komaSerial) {
            komaIndex = i;
            komaSerial = st.serial;
            komaAge = 0;
            komaSign = st.signs.get(i);
        }
    }

    /** 小窓に添える印の字。出ていなければ null */
    @Nullable
    public static String komaKanji() {
        return koma > 0.3F && !komaOut && komaSign != null ? komaSign.kanji : null;
    }

    /** 字が捺されてからの tick と、小窓の中心（右端から・上から。画面の高さ=1） */
    public static float komaAge(float partial) {
        return komaAge + partial;
    }

    public static float komaX() {
        return KOMA_X;
    }

    public static float komaY() {
        return 1 - KOMA_Y;
    }

    private static int serial = -1;
    private static boolean opened, named, titled;

    /** 目元が画面に出ている間。ほかの表示を消す */
    public static boolean closeUp() {
        return who != null;
    }

    static void tick() {
        cast();
        weave();
        LocalPlayer me = Minecraft.getInstance().player;
        // 襲われている時と、しゃがんだ時は、すぐ視界を返す
        if (who != null && who == me && (me.hurtTime > 0 && me.hurtTime == me.hurtDuration || Minecraft.getInstance().options.keyShift.isDown())) {
            who = null;
            Stage.loud();
        }
        if (armed > 0) armed--;
        if (wipe != null && ++wipeAge >= wipeTicks) wipe = null;
        if (holdTicks > 0 && ++holdAge >= holdTicks) holdTicks = 0;
        if (look != null && ++lookAge >= lookIn + lookHold + lookOut) look = null;
        if (who != null && (++menAge >= men.ticks || who.isRemoved() || !who.isAlive() || who.level() != Minecraft.getInstance().level)) who = null;
    }

    static boolean armed() {
        return armed > 0;
    }

    static boolean active() {
        return armed > 0 || wipe != null || holdTicks > 0 || look != null || who != null || koma > 0;
    }

    static float lookWeight(float partial) {
        float a = lookAge + partial;
        return Math.max(0, Math.min(1, Math.min(a / lookIn, (lookIn + lookHold + lookOut - a) / lookOut)));
    }
}
