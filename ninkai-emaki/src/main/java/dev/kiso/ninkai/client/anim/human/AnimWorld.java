package dev.kiso.ninkai.client.anim.human;

/** いまワールドの中を描いているか（インベントリの試着人形と区別する） */
public final class AnimWorld {
    private static boolean world;

    private AnimWorld() {}

    public static boolean inWorld() {
        return world;
    }

    public static void set(boolean inWorld) {
        world = inWorld;
    }
}
