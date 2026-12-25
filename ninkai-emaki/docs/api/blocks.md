# 建材の id と置き方

一族ごとに、担当が追記する。すべて `ninkai:<id>`。元は `tools/blocks/<一族>.py`（作り直しは `python3 tools/blocks/build.py [一族]`）。
**自動** と書いた状態は、置けば隣を見て決まる（`/fill`・構造物の設置でも `updateShape` で決まる。`tools/art/scene.py` で下見する時は `render(settle(blocks), …)`）。
`facing` は正面の向く側。左右は正面から見た側。丈が2以上の物は `part=0`（下）から順に、全部のマスを書く。

## 灯り (akari)
すべて `lit`（既定 true）。素手でしゃがんで触ると消え、火打石・火の玉・松明で点く。水に浸すと消える。

| 役 | id | 丈 | 明るさの出る置き方・状態 |
|---|---|---|---|
| 提灯・中 | `chouchin_{aka,shiro,ki,ao,midori,murasaki}` 里の紋 `chouchin_{homura,hayate,ikazuchi,iwao,mio}` | 1 | `face=ceiling` 上に吊る所 / `wall` 後ろの壁から腕木で / `floor` 竿立て。`facing` |
| 提灯・大 | `chouchin_dai_{上の11種}` | 1 | 同じ。店先・門の両脇 |
| 小提灯の列 | `chouchin_ko_{6色}` | 1 | 1ブロックに2つ。`facing` に直角の向きへ並べると紐が一本につながる（祭りの通り・舟宿）。`face` も使える |
| 置き行灯 | `andon`（角） `andon_maru`（丸） | 1 | `facing`。座敷・床 |
| 露地行灯 | `roji_andon` | 1 | `facing`。庭・道の脇 |
| 辻行灯 | `tsuji_andon` | **3** | `facing` `part=0..2`。町の角 |
| 燭台・手燭 | `shokudai` `teshoku` | 1 | 仏間・机の上 |
| 篝火 | `kagaribi` | **2** | `part=0..1`。門・陣。上に立つと熱い |
| 釣灯籠 | `tsuridourou` | 1 | `face=ceiling/wall/floor`。社寺の軒 |
| 春日灯籠 | `kasuga_dourou` | **2** | `facing` `part=0..1`。参道の両脇 |
| 雪見灯籠・置き灯籠 | `yukimi_dourou` `oki_dourou` | 1 | `facing`。池の端・坪庭 |

- バニラとの差し替え: `lantern[hanging=true]` → `chouchin_*[face=ceiling]`、`lantern[hanging=false]` → `andon` / `andon_maru`、`white_candle` → `shokudai`、石塀を積んだ灯籠 → `kasuga_dourou` か `yukimi_dourou`。
- タグ: アイテム `ninkai:akari` `ninkai:chouchin` `ninkai:chouchin_dai` `ninkai:chouchin_ko`、ブロック `ninkai:ishidourou`（石灯籠3種）。

## 社と鳴り物 (yashiro)
### 鳥居
大きさは 小 `torii_ko_*`・中 `torii_*`・大 `torii_dai_*`。同じ大きさどうしだけがつながる。

| 部材 | id の末尾 | 置き方 |
|---|---|---|
| 柱 | `hashira` | 縦に積む。`base`（一番下。根巻と台石）と `north…west`（貫が来た側。反対側へ木鼻が出る）は自動 |
| 貫 | `nuki` | 柱と柱の間に渡す。`facing` は鳥居の正面 |
| 笠木 | `kasagi` | 柱の真上に渡す。`left/right`（端までの距離 0..2。端の2つが反る）と `post`（下が柱。台輪）は自動。柱より1つ外まで伸ばす |
| 額 | `gaku`（中・大だけ） | 中央の貫の上、笠木の下 |

組み方（正面図。間口3、中）: `K`笠木 `H`柱 `N`貫 `G`額 `S`注連縄
```
KKKKKKK
 H G H
 HNNNH
 HSSSH
 H   H
```
小は額の段を省く（貫のすぐ上に笠木）。大は間口5・貫の下4以上が釣り合う。千本鳥居は小を2マスおきに。

### そのほか
| id | 丈 | 置き方・はたらき |
|---|---|---|
| `shimenawa` `shimenawa_dai` | 1 | 横へつなぐと中ほどがたるむ。`left/right` 自動。隣・上・後ろのどれかに支えが要る。当たり判定なし |
| `emakake` | 1（見た目は1.6。上のマスを空ける） | 横へつなぐ。絵馬の並びは場所で変わる。両面 |
| `saisenbako` | 1 | タグ `ninkai:saisen`（文・金粒・鉄粒・エメラルド）を手に触ると投げ入れ、3分の幸運 |
| `komainu_a` `komainu_un` | 1 | 向かって右が阿(口を開く)、左が吽(角)。`daiza` に載せる |
| `kitsune_zou_kagi` `kitsune_zou_tama` | 1 | 稲荷の社。向かって右が鍵、左が宝珠。`daiza` に載せる |
| `daiza` | 1 | 石の台座。前後に「奉納」 |
| `taiko` | 1 | 打てる。横を打つと縁の音 |
| `oodaiko` | **2** | 打てる。左右へ約4pxはみ出す。64ブロック届く |
| `bonshou` | **2** | 上から吊る（`part=1` の上に支え）。144ブロック届く |
| `hanshou` | 1 | 上から吊る。80ブロック届く。火の見櫓・門 |
| `suzuo` | **2** | 上から吊る。賽銭箱の真上か奥。当たり判定なし |

打てる物は、触る・殴る・矢や手裏剣を当てる・レッドストーンの立ち上がりで鳴る。鐘と鈴は打たれた側から揺れる。

## 組物と看板 (kumiki)
`docs/api/build.md` を見る。`ishidourou`・`oochouchin` は灯りの一族と並べて使える。

## 新しい一族を作る人へ
- `kind`（`BlockKinds.java`）: `lamp` `hang_lamp` `tall_lamp`（灯り）、`tall`（丈2..3の1つの物。`height` `hang` `boxes_1/2`）、`span`（横へつながる物。`body` が同じ相手とつながり、`string` は宙に渡す物）、`torii_post`、`strike`（鳴り物。`strike` 音、`rim` 縁の音、`reach` 音量、`moving` = `bell`/`rope` で `block/yashiro/<id>/body` が揺れる）、`offering`、`crest`（7×7枚で1つの絵になる敷石。`u` `v` = 左から・上から、隣へ続けて置くと絵がつながる）。
- 立体は `tools/art/form.py`（`lathe` ろくろ、`tube` 管と縄、`blob` 塊、`beam` 反る梁、`kasa` 笠、`curl` 巻き、`sheet` 紙と布、`obox` 傾けた箱、`tall` 丈のある物を1ブロックずつに切る、`place` 写して置く）。
- 動く絵は `Tex` を並べて `film()`（`tools/art/tex.py`）。
