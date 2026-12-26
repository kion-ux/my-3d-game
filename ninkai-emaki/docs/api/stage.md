# 奥義の舞台装置とカット割り

空の塗り替え・光の溢れ・体の照り返し・影絵・無音・カット割り・帯・筆跡。`docs/MOTION.md` 四の「七つの場面」を組むための道具。
すべて**見た目のレシピ（クライアント）から**呼ぶ。`c` は `FxContext`。手本: S級 `client/jutsu/raiton/RaijinFx`（巨大な模型・一人称と三人称）、A級の長さ `client/jutsu/katon/GurenOhdamaFx.mankai`。

| 道具 | 一行で |
|---|---|
| `Stage.sky(中心, 届く距離, SkyTone, 入り, 保ち, 戻り)` | 近くの全員の空・霧・雲・地面の光を塗り替える。昼・夜・雨・地下・ネザーで働き、重なれば混ざる。`.glowAt(点)` 光と筋の集まる点、`.power` 毎フレームの強さ、`.end()`（保ちを負で始めた時） |
| `SkyTone.of(天頂, 中, 地平)` | `.glow(色,量)` `.streak(色,量)` 放射の筆筋 `.swirl(量)` 渦 `.cloud(量,影,縁)` 墨の雲 `.stars(量)` `.land(色,染め,夜の底上げ)` `.dim(量)` 地面を沈める `.haze(量)` 遠くを溶かす |
| `Stage.shine(点, 距離, 色, 強さ, 入り, 保ち, 戻り)` | 生き物と術の模型の、光の側の面と**輪郭**が光り、反対側が沈む。逆光は光を体の後ろに置くだけ。同時に4つまで |
| `Stage.bloom(c, 点, 距離, 色, 強さ, 入り, 保ち, 戻り)` | 画面の明るい所がにじむ。使えない環境では加算の板になる |
| `Stage.kage(Kage, 点)` | 影絵。`Kage.of(地, 影, 光, tick).flip(tick).then(…)`。**`if (c.mine())` で囲む** |
| `Stage.hush(4)` | 音が消える。爆発の直前に。`if (c.mine())` で囲む |
| `Stage.quiet(tick)` | 見せ場の間、本人の画面から**名札・術の札・目盛り・照準**が消える。A級・S級の `CutList` は自分で呼ぶので、カットより長く消したい時だけ。`if (c.mine())` で囲む |
| `Bakuen.suu(c, () -> 点, 届く距離, tick, 色)` | 溜め。まわりの光と塵が一点へ吸い込まれる |
| `Bakuen.saku(c, 地面の点, 半径, 色)` | 5段の爆発（白→明→主→暗→煙）と二重の衝撃波、煙の尾を引く破片。色は `Bakuen.KAEN` `RAI`、別の系統は `new Iro(火花の階段, 塊の階段, 余韻の煙の階段, 照り返し)`。形は裾の広い山と裂ける炎の舌で、煙は `c.dir` の左右へ低く千切れる（柱と傘は作らない）。余韻を自分で描く時は最後に `false`、余韻だけ使う時は `Bakuen.nagare(c, 点, 半径, 色, 本数)`。地面の焦げと破片のブロックは術の側で足す |
| `CutList` | カット割り（三人称）と視線（一人称）。本人だけに掛かるので囲まなくてよい |
| `CutGuard.offer(ctx, tick)` | **サーバー側**。カットが実際に流れている間だけ術者を守る。対人の攻めは通り、当たると守りもカットも終わる |
| `Ribbon` | 節を結んだ布の帯（吹き流し・天衣・尾）。`root(点, 出る向き).draw(d, 素材…)` |
| `BrushTrail` | 空に残る太い筆跡。`add(d.time(), 先, 幅の向き, 幅).draw(d)`、離す時は `lift()` |

## 例: S級の骨組み

```java
// サーバー: execute の先頭
CutGuard.offer(ctx, 96);                       // カットの合計 + 戻り
ctx.fxOn("call").target(at).send();

// クライアント: レシピ
static final SkyTone ARASHI = SkyTone.of(0x080A1C, 0x1D2550, 0x8093D8).cloud(0.95F, 0x12152E, 0x86A0F0).swirl(0.8F)
    .glow(0xBFD4FF, 0.7F).land(0x8FA6E8, 0.62F, 0.30F).dim(0.45F);
static final Kage AO = Kage.of(0x2A3FB0, 0x07060F, 0xE6F0FF, 2).flip(1);

static void call(FxContext c) {
    Vec3 top = c.target.add(0, 40, 0);
    Stage.sky(c.pos, 140, ARASHI, 8, 70, 60).glowAt(top);
    Stage.shine(() -> top, 90, 0x9CC0FF, 1.2F, 6, 60, 20);
    if (c.mine()) Stage.kage(AO, () -> top);
    if (!(c.entity() instanceof LivingEntity e)) return;
    CutList cuts = CutList.of(e, JutsuRank.S);
    cuts.cut(12).from(cuts.me(1.6, 0.5, 3.4)).to(cuts.me(1.1, 0.4, 2.7)).look(cuts.me(0, 1.5, 0)).roll(-6, -2);  // 正面・低い
    cuts.cut(26).from(cuts.me(-1.2, 0.5, -4.5)).to(cuts.me(-1.5, 0.4, -5.5)).look(() -> top).fov(0.10F, 0.25F);  // 後ろから見上げる
    cuts.cut(20).from(cuts.aim(c.target, 10, 4, 9)).look(CutList.at(c.target)).free();                          // 的
    cuts.gaze(2, 8, () -> top, 0.85F).gaze(38, 5, null, 0, 0, 1.2F).gaze(48, 14, null, 0);                       // 一人称: 見上げる → 爆風で押される → 戻る
    cuts.play();
}
```

## 作画 `Sakuga`（カットイン・場面転換・止め絵・版画と原画・大題字）

アニメの編集にあたる見せ方。術者本人の画面だけに掛かる。手本: `client/jutsu/raiton/RaijinFx`。どこまで使うかは `docs/MOTION.md` 4-5 の表。

| 道具 | 一行で |
|---|---|
| 自動 | **何も書かなくても出る**: S級は印の最後の26tickに開眼（術者本人の顔・装束・構えをその場で描く）と大題字、A級と手で結んだS級は放つ瞬間に帯。印のないS級は帯と大題字 |
| `Sakuga.cutin(e, Men.OBI か KAIGAN, School)` | もう一度見せたい時（二段目の技など）だけ自分で呼ぶ |
| `cuts.cut(n)….wipe(Wipe.KIRI, 6, 0xBFE0FF)` | そのカットへの入り方。`KIRI` 斬り割れ `SUMI` 墨 `YABURE` 紙を破る `HARAI` 太い刷毛（色が主役）`HIKARI` 焼き付き。5〜9 tick。1枚目には掛からない |
| `cuts.cut(n)….paint(Look.HANGA, 墨の色, 光の色)` | カットの間ずっと版画（`HANGA`）か原画（`GENGA`、ごく短く） |
| `Sakuga.hold(3, 0.07F)` | 止め絵。当たる直前の一枚を止めて寄る。世界は進むので、明けると爆発が開いている。2〜5 tick |
| `Sakuga.look(Look.HANGA, 入り, 保ち, 戻り, 墨, 光)` | カットと関係なく、数こまだけ画面を版画・原画にする。`if (c.mine())` の中で |
| `Sakuga.wipe(Wipe.SUMI, 9, 色)` | カットの切り替わり以外で転換を掛ける（一人称で瞬時に場所が変わる術など） |

- `hold` `wipe` は `CutList` が流れている間（一人称では `gaze` の間）だけ効く。外で使う時は、4 tick 以上前に `Sakuga.arm(tick)`。
- しゃがむ・傷を受けると、カットインはすぐ消える。設定は「目元のカットイン」「奥義のカット割り」。光過敏では閃きを弱め、`GENGA` と `HIKARI` を出さない。
- 撮影: `python3 tools/dev/jutsu_movie.py 出力先 系統/術 --draft`（印から余韻まで、実際のカットで撮る。`--draft` を外すと 720p60・音つき）。部品だけは `StageDebug#sakuga men kaigan raiton` / `wipe kiri 6` / `hold 4 0.06` / `look hanga 1A1030 F2B050 40` / `daiji 系統/術`（`arm` を先に）。

## 決まり

- **場所** `me(右, 高さ, 前)` は始めた瞬間の向きで固定、位置は術者に付く。`aim(的, 右, 高さ, 手前)`、`CutList.at(点)`、`() -> 動く物` も渡せる。術者から離して空中に置くカットには `.free()`（屋外では木を避けて開けた所を探す）。引きの構図は `side(的, 右, 高さ, 手前)` で、遮られにくい左右を選べる。
- 各カットの始めに、道すじの前を物（柱・灯籠・木）がふさがないかを調べ、ふさがるなら 上へ → 横へ → 左右を入れ替え の順に空いた置き場所を自動で選ぶ（呼ぶ側は何もしなくてよい）。
- カメラは壁の手前で止まる。`X`・スニーク・殴る で抜けられる。設定「奥義のカット割り」（すべて / S級だけ / 切）。一人称では `gaze` だけが掛かる。
- 見ている人には、空・光・模型だけが見える。影絵・無音・カットは本人だけ。
- 遠い大物が霧に沈まないよう、空を塗っている間は術の層だけ霧が4倍遠くなる。巨大な模型は `FxModel`（視錐台で消えない）で描き、奥行きを書く素材（`skin` `plain`）を使う。
- 光過敏の設定では影絵を出さず、光の溢れを弱める。影MODのシェーダーパック使用中は、空は全体の色寄せ、光の溢れは加算の板に代わる。
- 部品だけ確かめる: `call dev.kiso.ninkai.dev.stage.StageDebug#sky arashi|hi|kin 60` / `#light rgb 前 上 右 tick` / `#kage 地 影 光 tick` / `#cloth` / `#cuts`
- 巨大な模型は、天井と奥の壁までの距離を測って大きさを決める（手本 `RaijinFx.room`）。測らないと洞窟で体が岩に埋まる。
- 使い回せる模型: `jutsu/raijin` + `jutsu/raijin_kazari`（動き `raijin/call`）、`jutsu/guren_renge`（`open` `idle`）。作り方は `tools/nk/content/fx_ougi.py`。
