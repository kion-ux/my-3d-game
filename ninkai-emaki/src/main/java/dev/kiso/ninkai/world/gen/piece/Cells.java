package dev.kiso.ninkai.world.gen.piece;

/** 地面ピースの1マス分の情報を int に詰める。順に 段(12) 材料(6) 重み(4) 印(6) 添え物(3) */
final class Cells {
    private Cells() {}

    static int pack(int top, int mat, int weight, int flag, int dec) {
        return top + 1024 & 0xFFF | (mat & 63) << 12 | (weight & 15) << 18 | (flag & 63) << 22 | (dec & 7) << 28;
    }

    static int top(int c) { return (c & 0xFFF) - 1024; }

    static int mat(int c) { return c >> 12 & 63; }

    static int weight(int c) { return c >> 18 & 15; }

    static int flag(int c) { return c >> 22 & 63; }

    static int dec(int c) { return c >> 28 & 7; }
}
