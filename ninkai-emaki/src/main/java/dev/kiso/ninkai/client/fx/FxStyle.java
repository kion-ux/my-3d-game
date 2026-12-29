package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.jutsu.School;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * メッシュの素材。何の絵を・どの色階段で・どう光らせるか。使い回す書き換え可能な物なので、
 * レシピの外で1つ作っておき、毎フレーム {@code erode} などを変えながら描いてよい。
 *
 * <pre>{@code
 * FxStyle flame = FxStyle.tile("flow", "noise").uvA(2, 1).scrollA(0, -0.05F).ramp(FxRamp.FIRE).glow(0.8F).edge(0, 0.6F);
 * draw.at(pos).cylinder(flame.erode(t), 1F, 1.4F, 5F);
 * }</pre>
 */
public final class FxStyle {
    static final int SPRITE = 0, COLOR = 1, SHAPE = 2, TILE = 3, EXT = 4, GHOST = 5, STRIP = 6;
    static final int F_PIXEL = 16, F_REFRACT = 32, F_FRONT = 64, F_SOLID = 128;

    int mode = SPRITE;
    FxSprite sprite;
    int shape;
    float a0, a1, b0, b1;
    String tileA, tileB;
    float au = 1, av = 1, asu, asv, bu = 1.7F, bv = 1.7F, bsu, bsv;
    ResourceLocation texture;
    float ru0, rv0, ru1 = 1, rv1 = 1;
    FxRamp ramp = FxRamp.GREY;
    int tint = 0xFFFFFF;
    float alpha = 1, heat = 1, glow = 0.5F, erode, warp, calm, soft = 0.35F, bloom = 0.5F, fresPow = 0.3F, fresAmt, lit, edgeU, edgeV, edgeSoft = 0.35F, bias, frame = -1;
    boolean refract, front, solid, blend = true;

    private FxStyle() {}

    // ------------------------------------------------------------ 何を描くか

    /** 画像（フリップブック）。コマは {@link #frame} か {@link #frameAt} で進める */
    public static FxStyle sprite(String name) {
        FxStyle s = new FxStyle();
        s.sprite = FxTextures.sprite(name);
        return s;
    }

    /** 敷き詰め模様1枚 */
    public static FxStyle tile(String a) {
        FxStyle s = new FxStyle();
        s.mode = TILE;
        s.tileA = a;
        return s;
    }

    /** 敷き詰め模様2枚の掛け合わせ。別々の速さで流すと、くり返しの見えない炎や水になる */
    public static FxStyle tile(String a, String b) {
        FxStyle s = tile(a);
        s.tileB = b;
        return s;
    }

    /** やわらかな光の玉 */
    public static FxStyle glow() {
        return shape(0).glow(1F);
    }

    /** 縁のはっきりした円盤 */
    public static FxStyle disc() {
        return shape(1);
    }

    /** 輪。半径と太さは板の半分を1とした割合 */
    public static FxStyle ring(float radius, float width) {
        FxStyle s = shape(2).glow(1F);
        s.a0 = radius;
        s.a1 = width;
        return s;
    }

    /** {@link #ring} の半径と太さを変える */
    public FxStyle a(float radius, float width) {
        a0 = radius;
        a1 = width;
        return this;
    }

    /** 放射状の光条 */
    public static FxStyle spokes(int count, float inner, float uneven) {
        FxStyle s = shape(3).glow(1F);
        s.a0 = count;
        s.b0 = inner;
        s.b1 = uneven;
        return s;
    }

    /** {@link #spokes} を回す（1で1本ぶん） */
    public FxStyle turn(float v) {
        a1 = v;
        return this;
    }

    /** 火花の1本（先が明るく尾が細い）。{@link FxEmitter#streak} と組で使う */
    public static FxStyle spark() {
        return shape(4).glow(1F);
    }

    /** 十字のきらめき */
    public static FxStyle flare() {
        return shape(5).glow(1F);
    }

    /** 筆で描いた輪。{@link #brush} で描き進み(0..1)と開始角 */
    public static FxStyle brushRing(float radius, float width) {
        FxStyle s = shape(7).glow(0F).ramp(FxRamp.INK).bloom(0F);
        s.a0 = radius;
        s.a1 = width;
        s.b0 = 1;
        return s;
    }

    public FxStyle brush(float progress, float start) {
        b0 = progress;
        b1 = start;
        return this;
    }

    /** 帯の断面だけで光る線（稲妻・糸・光線・斬線の芯） */
    public static FxStyle strip() {
        FxStyle s = new FxStyle();
        s.mode = STRIP;
        s.glow = 1;
        return s;
    }

    /** 任意のテクスチャをそのままの色で（明るさは周囲の光） */
    public static FxStyle texture(ResourceLocation tex) {
        FxStyle s = new FxStyle();
        s.mode = EXT;
        s.texture = tex;
        s.lit = 1;
        s.glow = 0;
        s.bloom = 0;
        return s;
    }

    /** ブロックの見た目（草や葉は土地の色が掛かる） */
    public static FxStyle block(BlockState state, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite sp = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        FxStyle s = texture(TextureAtlas.LOCATION_BLOCKS);
        s.ru0 = sp.getU0();
        s.rv0 = sp.getV0();
        s.ru1 = sp.getU1();
        s.rv1 = sp.getV1();
        if (!state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) {
            int c = mc.getBlockColors().getColor(state, mc.level, pos, 0);
            if (c != -1) s.tint = c & 0xFFFFFF;
        }
        return s;
    }

    /** ブロックの上の面（草地は芝の面に土地の色）。上の面の無い形は {@link #block} */
    public static FxStyle top(BlockState state, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> q = mc.getBlockRenderer().getBlockModel(state).getQuads(state, net.minecraft.core.Direction.UP, net.minecraft.util.RandomSource.create(42));
        if (q.isEmpty()) return block(state, pos);
        TextureAtlasSprite sp = q.getFirst().getSprite();
        FxStyle s = texture(TextureAtlas.LOCATION_BLOCKS);
        s.ru0 = sp.getU0();
        s.rv0 = sp.getV0();
        s.ru1 = sp.getU1();
        s.rv1 = sp.getV1();
        int c = q.getFirst().isTinted() ? mc.getBlockColors().getColor(state, mc.level, pos, q.getFirst().getTintIndex()) : -1;
        if (c != -1) s.tint = c & 0xFFFFFF;
        return s;
    }

    /** 実体の皮（スキン等）の濃淡を色階段で染める。残像・氷像・影分身の出入り用 */
    public static FxStyle ghost(ResourceLocation tex) {
        FxStyle s = new FxStyle();
        s.mode = GHOST;
        s.texture = tex;
        s.tileA = "noise";
        s.ramp = FxRamp.WHITE;
        s.lit = 0;
        s.soft = 0;
        return s;
    }

    private static FxStyle shape(int id) {
        FxStyle s = new FxStyle();
        s.mode = SHAPE;
        s.shape = id;
        s.ramp = FxRamp.WHITE;
        return s;
    }

    /** {@link #texture} と {@link #ghost} で、絵のどこを貼るか。1 を超えれば（くり返す絵なら）敷き並ぶ */
    public FxStyle window(float u0, float v0, float u1, float v1) {
        ru0 = u0; rv0 = v0; ru1 = u1; rv1 = v1;
        return this;
    }

    /** 貼る絵だけを差し替える（{@link #texture} と {@link #ghost} 用） */
    public FxStyle paper(ResourceLocation tex) {
        texture = tex;
        return this;
    }

    public FxStyle copy() {
        FxStyle s = new FxStyle();
        s.mode = mode; s.sprite = sprite; s.shape = shape; s.a0 = a0; s.a1 = a1; s.b0 = b0; s.b1 = b1;
        s.tileA = tileA; s.tileB = tileB; s.au = au; s.av = av; s.asu = asu; s.asv = asv; s.bu = bu; s.bv = bv; s.bsu = bsu; s.bsv = bsv;
        s.texture = texture; s.ru0 = ru0; s.rv0 = rv0; s.ru1 = ru1; s.rv1 = rv1; s.ramp = ramp; s.tint = tint; s.alpha = alpha; s.heat = heat;
        s.glow = glow; s.erode = erode; s.warp = warp; s.calm = calm; s.soft = soft; s.bloom = bloom; s.fresPow = fresPow; s.fresAmt = fresAmt; s.lit = lit;
        s.edgeU = edgeU; s.edgeV = edgeV; s.edgeSoft = edgeSoft; s.bias = bias; s.frame = frame; s.refract = refract; s.front = front; s.solid = solid; s.blend = blend;
        return s;
    }

    // ------------------------------------------------------------ 模様の流し方

    /** 模様Aのくり返し数（u=長さ方向, v=幅方向） */
    public FxStyle uvA(float u, float v) { au = u; av = v; return this; }
    /** 模様Aの流れ（1tickあたり） */
    public FxStyle scrollA(float u, float v) { asu = u; asv = v; return this; }
    public FxStyle uvB(float u, float v) { bu = u; bv = v; return this; }
    public FxStyle scrollB(float u, float v) { bsu = u; bsv = v; return this; }
    /** 模様Bで模様Aを歪ませる量 0..1。{@link #strip} では縁の荒れ */
    public FxStyle warp(float v) { warp = v; return this; }
    /** 模様の濃淡を均す量 0..1。{@link #tile} で、花弁や鱗など形の陰影の方を見せたい時に */
    public FxStyle calm(float v) { calm = v; return this; }
    /** {@link #ghost} に流れる模様（{@code flame flow water noise …}）を掛ける。動きは uvB / scrollB、amount=濃淡の揺れ 0..1 */
    public FxStyle flow(String tile, float amount) { tileB = tile; calm = amount; return this; }
    /** コマ番号（小数で前後のコマを混ぜる） */
    public FxStyle frame(float f) { frame = f; return this; }
    /** 0..1 の進みでコマを決める */
    public FxStyle frameAt(float t) { frame = Math.min(0.9999F, Math.max(0, t)) * sprite.frames; return this; }

    // ------------------------------------------------------------ 色と光

    public FxStyle ramp(FxRamp r) { ramp = r; return this; }
    public FxStyle ramp(School s) { ramp = FxRamp.school(s); return this; }
    public FxStyle tint(int rgb) { tint = rgb; return this; }
    public FxStyle alpha(float v) { alpha = v; return this; }
    /** 熱の倍率 0..4。上げるほど芯が白く飛ぶ */
    public FxStyle heat(float v) { heat = v; return this; }
    /** 0=塗り（煙・墨） / 0.5=画像の指定どおり / 1=すべて光（加算） */
    public FxStyle glow(float v) { glow = v; return this; }
    /** 光のにじみ 0..2 */
    public FxStyle bloom(float v) { bloom = v; return this; }
    /** 消え具合 0..1。薄くなるのではなく端から欠けていく */
    public FxStyle erode(float v) { erode = v; return this; }
    /** 端の欠け幅（0..0.5）。u=長さ方向, v=幅方向 */
    public FxStyle edge(float u, float v) { edgeU = u; edgeV = v; return this; }
    /** 欠け際の柔らかさ 0=切り絵 1=霞 */
    public FxStyle edgeSoft(float v) { edgeSoft = v; return this; }
    /** 地形と交わる所をぼかす幅（ブロック）。0で切る */
    public FxStyle soft(float blocks) { soft = blocks; return this; }
    /** 縁光。amount=1 で縁だけが見える殻、sharp は縁の細さ 0..1 */
    public FxStyle fresnel(float amount, float sharp) { fresAmt = amount; fresPow = sharp; return this; }
    /** 周囲の明るさを受ける量 0..1（煙・塵・葉・紙は1） */
    public FxStyle lit(float v) { lit = v; return this; }
    /** 背景を曲げて映す（水・氷・硝子） */
    public FxStyle refract() { refract = true; return this; }
    /** 目の前でも消さない（手元の玉など） */
    public FxStyle front() { front = true; return this; }
    /** 自分の向こう側を隠す（奥行きを書く）。角や牙が頭に正しく重なる。{@link FxModel#skin} と {@link FxSerpent} の胴は初めから入っている */
    public FxStyle solid(boolean v) { solid = v; return this; }
    /** 重なり順の補正（ブロック）。正で手前 */
    public FxStyle bias(float v) { bias = v; return this; }

    /** 塗りの素材（煙・塵・紙）のまとめ設定 */
    public FxStyle matte() { glow = 0; bloom = 0; lit = 1; return this; }
}
