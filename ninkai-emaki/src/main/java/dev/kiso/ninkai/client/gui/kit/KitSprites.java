package dev.kiso.ninkai.client.gui.kit;

/** よく使う絵への近道。資源の読み直しに追従する */
public final class KitSprites {
    private static int epoch = -1;
    public Sprite white, panelInk, panelSoft, smudge, washi, washiDark, slip, tag, rod;
    public Sprite bar, barBg, line, div, fat, fat2, tick;
    public Sprite enso, ringBrush, ringTrack, ringThin, glow, halo, disc;
    public Sprite splash1, splash2, splash3, splashWide, blot, seal, sealRound, shine;
    public final Sprite[] flake = new Sprite[3];
    public Sprite key, keyOn, mouseL, mouseR, mouseM, dot, bead, beadRing, bracket, chevron, tab, knob;
    public Sprite chakra, stamina, mon, skull, scroll, check, cross;
    private static final KitSprites I = new KitSprites();

    private KitSprites() {}

    /** 毎フレーム呼んでよい（番号を比べるだけ） */
    public static KitSprites get() {
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            I.load();
        }
        return I;
    }

    static Sprite white() {
        return get().white;
    }

    private void load() {
        white = Kit.sprite("white");
        panelInk = Kit.sprite("panel_ink");
        panelSoft = Kit.sprite("panel_soft");
        smudge = Kit.sprite("smudge");
        washi = Kit.sprite("washi");
        washiDark = Kit.sprite("washi_dark");
        slip = Kit.sprite("slip");
        tag = Kit.sprite("tag");
        rod = Kit.sprite("scroll_rod");
        bar = Kit.sprite("stroke_bar");
        barBg = Kit.sprite("stroke_bar_bg");
        line = Kit.sprite("stroke_line");
        div = Kit.sprite("stroke_div");
        fat = Kit.sprite("stroke_fat");
        fat2 = Kit.sprite("stroke_fat2");
        tick = Kit.sprite("stroke_tick");
        enso = Kit.sprite("enso");
        ringBrush = Kit.sprite("ring_brush");
        ringTrack = Kit.sprite("ring_track");
        ringThin = Kit.sprite("ring_thin");
        glow = Kit.sprite("glow");
        halo = Kit.sprite("halo");
        disc = Kit.sprite("disc");
        splash1 = Kit.sprite("splash_1");
        splash2 = Kit.sprite("splash_2");
        splash3 = Kit.sprite("splash_3");
        splashWide = Kit.sprite("splash_wide");
        blot = Kit.sprite("blot");
        seal = Kit.sprite("seal");
        sealRound = Kit.sprite("seal_round");
        shine = Kit.sprite("shine");
        for (int i = 0; i < 3; i++) flake[i] = Kit.sprite("flake_" + (i + 1));
        key = Kit.sprite("keycap");
        keyOn = Kit.sprite("keycap_on");
        mouseL = Kit.sprite("mouse_l");
        mouseR = Kit.sprite("mouse_r");
        mouseM = Kit.sprite("mouse_m");
        dot = Kit.sprite("dot");
        bead = Kit.sprite("bead");
        beadRing = Kit.sprite("bead_ring");
        bracket = Kit.sprite("bracket");
        chevron = Kit.sprite("chevron");
        tab = Kit.sprite("tab");
        knob = Kit.sprite("knob");
        chakra = Kit.sprite("chakra");
        stamina = Kit.sprite("stamina");
        mon = Kit.sprite("mon");
        skull = Kit.sprite("skull");
        scroll = Kit.sprite("scroll_icon");
        check = Kit.sprite("check");
        cross = Kit.sprite("cross");
    }
}
