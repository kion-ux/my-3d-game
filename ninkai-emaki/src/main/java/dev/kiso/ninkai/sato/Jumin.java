package dev.kiso.ninkai.sato;

/** 里に暮らす者。{@link Satobito}（里人・師匠・里長…）と {@link SatoShinobi}（門番・里の忍）が名乗る。勢力はどちらも {@code sato} */
public interface Jumin {
    String FACTION = "sato";

    /** 煙に消えて、いまここには居ない */
    boolean away();

    Yaku yaku();

    /** 住んでいる隠れ里（{@code homura} …）。里の外の者は空 */
    String village();
}
