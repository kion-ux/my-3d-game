package dev.kiso.ninkai.client.jutsu.mokuton;

/** 木の型紙 */
final class KiGata {
    private KiGata() {}

    /** 千年の大桜: 太く低い幹から大枝が傘のように広がる。高さも幅も四十余ブロック */
    static Ki.Shape nushi() {
        Ki.Shape s = new Ki.Shape();
        s.depth = 4;
        s.kids = new int[] {7, 4, 3, 3};
        s.length = new float[] {11, 17, 9.5F, 5.2F, 2.6F};
        s.radius = new float[] {2.5F, 1.25F, 0.52F, 0.20F, 0.07F};
        s.angle = new float[] {0, 50, 44, 46, 48};
        s.up = 0.055F;
        s.wiggle = 0.20F;
        s.puff = 3.0F;
        s.fill = 34;
        s.clusters = 3;
        s.leafSize = 0.92F;
        return s;
    }

    /** まわりの木 */
    static Ki.Shape wakagi() {
        Ki.Shape s = new Ki.Shape();
        s.depth = 3;
        s.rings = new int[] {10, 7, 4, 3};
        s.sides = new int[] {11, 7, 5, 3};
        s.kids = new int[] {5, 3, 3};
        s.length = new float[] {8.0F, 7.0F, 4.0F, 2.2F};
        s.radius = new float[] {0.78F, 0.36F, 0.15F, 0.055F};
        s.angle = new float[] {0, 46, 46, 50};
        s.roots = 6;
        s.rootLength = 4.2F;
        s.puff = 2.3F;
        s.fill = 26;
        s.clusters = 2.5F;
        s.leafSize = 0.86F;
        s.spread = 0.85F;
        return s;
    }
}
