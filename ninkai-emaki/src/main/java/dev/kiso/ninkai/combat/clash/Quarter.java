package dev.kiso.ninkai.combat.clash;

/** 刃がぶつかる場所。**受ける側の体**から見た四つの方角 */
public enum Quarter {
    RIGHT_UP("ru", 1, 1), LEFT_UP("lu", -1, 1), RIGHT_DOWN("rd", 1, -1), LEFT_DOWN("ld", -1, -1);

    /** クリップ名の末尾 */
    public final String key;
    /** +1=右 / +1=上 */
    public final int side, height;

    Quarter(String key, int side, int height) {
        this.key = key;
        this.side = side;
        this.height = height;
    }

    public Quarter flip() {
        return of(-side, height);
    }

    public static Quarter of(int side, int height) {
        return height > 0 ? side > 0 ? RIGHT_UP : LEFT_UP : side > 0 ? RIGHT_DOWN : LEFT_DOWN;
    }

    public static Quarter by(int ordinal) {
        return values()[ordinal & 3];
    }
}
