// 天昇大竜巻の形。柱の芯のうねりは、雲の幕・巻かれる瓦礫・稲妻が同じ式を使う（Java 側は TenshouTatsumakiFx.sway）
uniform float T;        // 回りの時計（tick）。止め絵では進まない
uniform vec4 Katachi;   // 高さ, 垂れ下がった先の高さ, 根元の半径, 天井での半径
uniform vec4 Kumo;      // 雲の天井の半径, 太さ 0..1, 下から崩れる 0..1.4, うねり

vec2 sway(float h) {
    float k = smoothstep(0.0, 0.30, h) * (1.0 - 0.75 * smoothstep(0.72, 1.0, h)) * Kumo.w * Katachi.x;
    return k * vec2(0.105 * sin(h * 4.3 - T * 0.052) + 0.035 * sin(h * 9.1 - T * 0.09), 0.090 * cos(h * 3.7 - T * 0.044) + 0.030 * sin(h * 8.3 - T * 0.08 + 1.0));
}
