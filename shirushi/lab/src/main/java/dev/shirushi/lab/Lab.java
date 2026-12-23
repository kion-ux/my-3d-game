package dev.shirushi.lab;

/** エンジンを単体で描いて確かめる道具。使い方は tools/lab の冒頭を参照。 */
public final class Lab {
    private Lab() {}

    public static void main(String[] argv) throws Exception {
        System.setProperty("java.awt.headless", "true");
        Args a = new Args(argv, 1);
        try (GlWindow win = new GlWindow()) {
            switch (argv.length == 0 ? "" : argv[0]) {
                case "fx" -> new CmdFx(a).run();
                case "hands" -> new CmdHands(a).run();
                case "anim" -> new CmdAnim(a).run();
                case "model" -> new CmdModel(a).run();
                case "screen" -> new CmdScreen(a).run();
                default -> throw new IllegalArgumentException("fx | hands | anim | model | screen のいずれか");
            }
            GlWindow.check("最後");
        }
    }
}
