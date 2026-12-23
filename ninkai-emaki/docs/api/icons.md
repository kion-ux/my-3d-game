# 術アイコン — 描き方の手引き

150 枚の術アイコンと 15 枚の系統紋は、すべて `tools/icons/` の Python が描く（外部画像は使わない）。
出力は 64×64 の PNG：`src/main/resources/assets/ninkai/textures/jutsu/<系統>/<術>.png`。
名前は `tools/data/jutsu_master.json` の id と同じ。ゲームでは**半径 31 の丸に切り抜かれて 40〜60px**、一覧では四角で表示される。

## 画風

| 守る | 避ける |
|---|---|
| **1 枚に主役は 1 つ**。その術が「何をするか」を描く | 光る玉・ただの渦など、どの術にも使える絵 |
| 外形だけで分かる。40px の丸でも読める | 細い線や小物の説明に頼る |
| 斜めの構図、手前・奥の大小差 | 中央に正面向きで置くだけ |
| 暗い墨の地（系統の暗色）に、明るい主役 | 地と主役が同じ明るさ。地に模様を描き込む |
| 5〜7 段の色の階段。暗部は冷たく、明部は暖かく色相をずらす | 黒と白を混ぜただけの陰影、なめらかなぼかし |
| 光は左上から。左上の縁に光、外周に色つきの暗い縁 | 真っ黒な輪郭線、四方からの光 |
| 力の芯だけ白熱させる | 主役全体が白飛び（氷・風・雷で起きやすい） |
| 差し色は 1 色（赤い鳥居、金の三日月など）で見分けを作る | 系統色だけで塗りつぶし、隣の術と似る |
| 大事な物は中心から 29px 以内 | 四隅に顔・手・切っ先を置く（丸で欠ける） |

- 文字は、術そのものが文字のとき以外は入れない。既存作品の意匠は写さない。
- 人は術の効き目を見せるために使う。敵は赤紫、味方は紺（`P.CLOTH`）で描き分けている。
- 印を結ぶ手は最後の手段。術が**生み出す物**を先に考える。

## 進め方

1. 10 枚の案を並べ、外形・傾き・色・大きさが散っているか見る。
2. `tools/icons/schools/<系統>.py` に描く。1 系統 1 ファイル。
3. `--dry --sheet` で確認シートを出し、拡大と 56・40・28px の丸と白黒で批評する。3 巡以上。
4. 全部を通しで描いて `--check`。0.18 未満の組は描き直す。
5. `git status` で**他の人の PNG が変わっていない**ことを確かめてコミットする。

```bash
cd tools/icons
python3 build.py hyoton --dry -j 3 --sheet /tmp/a.png              # 1系統(20〜40秒)
python3 build.py hyoton/hyoushin --dry --sheet /tmp/a.png --zoom 8 # 1枚を大きく
nice -n 10 ../dev/heavy.sh python3 $PWD/build.py --check -j 3 --sheet /tmp/all.png --cols 11 --zoom 2   # 全部(3〜5分)
```

`--zoom` 4 以下は一覧向けの詰めた並び。`--hud` は暗い地に丸だけを並べる。`--dry` を外すと assets に書く。

## 書き方

```python
"""砂遁。"""
from nkicon import *
from nkicon.more_1 import *

SC = 'saton'                 # 地の色が決まる
INKC = '#120a06'             # 縁の暗色(系統ごとに1つ)

@icon('saton/<術の名前>')
def example():
    ic = Icon(ink(SC, 4, (40, 24), 'slash', -45, power=1.2))   # 地: 種, 明るい所, 型, 向き
    l = Layer()                                                 # 透明な板に主役を組む
    m = blob([(20, 50), (24, 20), (40, 8, 1), (46, 48)])        # 3つ目の 1 = 角
    l.fill(m, CLAY, inflate(m, 8), line=1.1, ink=INKC)          # 形, 色の階段, 明るさ 0..1
    spike(l, (30, 66), (44, 6), 16, seed=3, rmp=CLAY, ink=INKC)
    l.rim('#fff2d0', .5)                                        # 左上の縁の光
    l.outline(INKC, 1.2)                                        # 外周の縁
    ic.glow(l.hi, '#d8903c', 10, .5)                            # 主役の後ろの光(put より前)
    ic.put(l, shadow=.3)                                        # 地へ置く
    ic.sparks([(50, 10, 2), (12, 40, 1)], '#ffffff', '#ffd070') # きらめき(x, y, 大きさ)
    return ic
```

- 座標は 64×64、左上が原点。角度は度、0=右、時計回り。`hand`・`ninja` の `rot` だけ 0=上。
- 形（`disc` `blob` `poly` `Ribbon` …）は 0〜1 の面で、**内部は 8 倍の 512×512**。`XX` `YY` も同じ大きさの座標なので、明るさの式にそのまま使える。`fill` が最後に 64 の画素へまとめ、孤立した画素を掃除する。
- 明るさ（tone）は色の階段の位置。0=最暗、1=最明。`inflate(m, r)` が丸みの陰影、`grad` `radial` が傾き、`noise` `streak` が筆むら。
- `Ribbon(点, 太さ)` は帯。`.u`=長さ方向 0〜1、`.v`=幅方向 −1〜1、`.s`=長さ(px)、`.at(u)`=位置・向き・幅。龍の胴も刀も風もこれで描く。
- 地の型：`wash slash burst swirl sky ground calm`。

### 道具

| ファイル | 中身 |
|---|---|
| `core.py` | 形・陰影・`Layer`・`Icon` |
| `palette.py` | 色の階段 `P.*` と系統の地色 |
| `energy.py` | 炎 `flame`、雷 `bolt forks`、水 `stream crest drops`、煙 `smoke`、筆 `brush swoosh gust`、`flare burst`、岩氷 `rock ice crystal`、葉花 `leaf petal`、火の粉 `embers` |
| `body.py` | 手 `hand`、合掌 `gassho`、全身 `ninja`（`POSES`） |
| `beasts.py` | 龍・蛇・狼・鷹・蝦蟇・鯱の頭、翼、鱗の胴、目、牙 |
| `props.py` | 刀、苦無、手裏剣、鎖、札、巻物、鳥居、月 |
| `more_1.py` | 下の表 |

`more_1.py`（風・土・木・氷で追加。使うには `from nkicon.more_1 import *`）

| 種類 | 関数 |
|---|---|
| 風 | `wind` 白い帯、`windblade` 三日月の刃、`funnel` 竜巻、`curl` 渦巻き |
| 岩 | `chunk` 小石、`spike` 岩の槍、`slab` 面取りした石板（`quad` で傾いた四角）、`oni_face` 石の鬼面、`dust` 小さな土煙 |
| 木・花 | `branch` 枝、`spear` 尖らせた木、`rope` よじれた根や胴、`vine` 蔓、`leafy` 葉つき枝、`foliage` 茂み、`bamboo` 竹、`bloom` 八重の花 |
| 氷・雪 | `shard` 氷片、`facet_poly` 手で割った多面体の獣、`snowflake` 六花、`snowcap` 積雪 |
| 人 | `portrait` 正面の胸像（`grain` で木目、`clip` で半面だけ） |

色の階段：`GALE STORM CLAY ROCKY MUD BARK YOUNG BAMBOO BLOSSOM FROST GLACIER`。

### つまずきやすい所

- **小さい `smoke` は石に見える**。半径 6 以下は `dust` を使う。
- 白い帯に `rim` を足すと縁が灰色に濁る。`wind` の板には掛けない。
- 半径 4 以下の `snowflake` は `arms=0, w=1.05`。それ以外では白い塊になる。
- 尖る形の太さを式で書くときは `max(…, 0) ** .8` と 0 で止める。負の累乗は NaN になり形が消える。
- `Layer.rgb` と `.a` は 64×64、`.hi` は 512×512。合わせるときは `.repeat(S, 0).repeat(S, 1)`。
- `ic.glow` は主役より**先**に。後から掛けると主役の色が濁る（芯を光らせたい時だけ後）。

## 道具を増やすとき

**既存の関数の絵を変えない。** 先に出来たアイコンが 1 画素でも変わると、全部見直しになる。
新しい部品は自分のファイル（`nkicon/more_2.py`、`more_3.py` …）に足し、`more_1.py` までは読むだけにする。
系統ファイルの中だけで使う小道具は、そのファイルの上に置く（例：`doton.py` の `rockify`＝描いた形を岩肌に変える、`hyoton.py` の `needle` `frost_burst`）。
