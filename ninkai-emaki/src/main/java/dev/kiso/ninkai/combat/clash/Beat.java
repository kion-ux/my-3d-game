package dev.kiso.ninkai.combat.clash;

/**
 * 攻めの一打。
 *
 * @param anim  人型の動き {@code nk_anims/player/<anim>.json}（"hit" イベントを当たりに合わせる）
 * @param gap   前の当たりから、この打ちが当たるまでの tick（最初の一打は構えてからの長さ）
 * @param at    受ける側の体のどこへ来るか
 * @param kind  よけ方
 * @param power 1打の威力（攻撃力への倍率）
 */
public record Beat(String anim, int gap, Quarter at, Kind kind, float power) {
    public enum Kind {
        /** 弾ける・受けられる */
        NORMAL,
        /** 突き: 弾くだけ。受けは貫く */
        THRUST,
        /** 足払い: 跳んでよける */
        SWEEP,
        /** つかみ: 瞬身でよける */
        GRAB;

        private static final Kind[] ALL = values();

        public static Kind by(int i) {
            return i < 0 || i >= ALL.length ? NORMAL : ALL[i];
        }

        public boolean blockable() {
            return this == NORMAL;
        }

        public boolean deflectable() {
            return this == NORMAL || this == THRUST;
        }
    }

    public static Beat of(String anim, int gap, Quarter at, double power) {
        return new Beat(anim, gap, at, Kind.NORMAL, (float) power);
    }

    public static Beat of(String anim, int gap, Quarter at, double power, Kind kind) {
        return new Beat(anim, gap, at, kind, (float) power);
    }
}
