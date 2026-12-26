# データ書式と座標の約束

Python の制作ツール（`tools/`）と Java のエンジンは、この文書だけを共通言語にする。食い違ったらこの文書が正しい。書式に項目を足す時は **既存の意味を変えず**、ここにも追記する。

## 1. 座標（モデルとアニメ共通）
- 右手系。**+X = 本人の右手側、+Y = 上、-Z = 正面**。単位は px（1/16ブロック）。足元中央が原点。
- 角度は度。回転は `R = Rz·Ry·Rx`（X→Y→Z の順に掛かる）。`+X` 回転で腕は前へ上がり、頭は上を向く。前かがみは胴の `-X`。`+Y` 回転で左を向く。
- 骨の最終角度 = 束縛姿勢の角度 + アニメの角度。位置は束縛姿勢からの差分、拡大は倍率。
- バニラ `ModelPart` への変換: 位置 `(x, y, z) → (-x, 24 - y, z)`、オイラー角 `(rx, ry, rz) → (-rx, -ry, rz)`、四元数 `(x,y,z,w) → (-x,-y,z,w)`。

## 2. 人型の骨格（プレイヤー・NPC共通）
| 骨 | 親 | 支点 (px) | 備考 |
|---|---|---|---|
| `root` | — | (0,0,0) | 全体の移動・宙返り。回転中心は足元なので宙返りは `hips` で行う |
| `hips` | root | (0,12,0) | 腰。上半身も脚もこれに付く |
| `torso` | hips | (0,12,0) | 腹。腰から曲がる |
| `chest` | torso | (0,18,0) | 胸。背中を丸める/反らす。プレイヤーの胴体は y=18 で曲がる |
| `head` | chest | (0,24,0) | |
| `arm_r` / `arm_l` | chest | (±5,22,0) | 腕の中心線は x=±6（スリムは ±5.5） |
| `forearm_r` / `_l` | arm | (±6,18,0) | 肘。**曲げは +X だけ**（0〜150） |
| `hand_r` / `_l` | forearm | (±6,15,0) | 手首。腕の先はここから -Y へ3px |
| `item_r` / `_l` | hand | (±6,13.2,0) | 握った物の位置。刃は -Z 方向へ伸びる |
| `leg_r` / `leg_l` | hips | (±1.9,12,0) | |
| `shin_r` / `_l` | leg | (±1.9,6,0) | 膝。**曲げは -X だけ**（-150〜0） |

自作モデルは骨を自由に足してよい（`hair_1` `sleeve_r` `tail_3` `foot_r` `jaw` …）。人型アニメを流用するモデルは上の名前と支点を守る。

### 腕
腕はバニラの箱（長さ12px、手首は先から3px）。指・掌の立体は作らない。**手首は曲がらず、手は前腕の延長**。三人称では肘で折れ、一人称ではまっすぐな1本に見える（プレイヤー自身のスキンと袖で描く）。

### 印 `nk_anims/signs.json`
13種とも **2本の腕の組み方** で見分ける。`{"tora": {"both": {"tip":[x,y,z], "dir":[x,y,z], "roll":度}}, "inu": {"r": {…}, "l": {…}}, …}`（キーは `HandSign` のID: ne ushi tora u tatsu mi uma hitsuji saru tori inu i gassho）
- `tip` = 腕の先の面の中心、`dir` = 肘から先への向き。`both` は右腕として書き、左腕は鏡写し。幅3pxの腕は内へ0.5px寄せて隙間を閉じる。
- 座標は **印アンカー**: 両腕の先が合わさる点が原点、軸は §1 と同じ。三人称は胸の前、一人称は視点座標で (0, -5, -12.5) px。
- 組み方: 子=上下に重ねる / 丑=⊣ / 寅=高く合わせて前へ / 卯=†（左が後ろを横切る）/ 辰=X / 巳=先を水平に突き合わせる / 午=Λ / 未=段違い / 申=平たい十字 / 酉=V の翼 / 戌=立てた左腕に右腕の蓋 / 亥=二本そろえて前へ突き出す / 合=合掌。
- 動き（開く → ひねる → 打ち合わせる → 弾んで止まる、残像、チャクラの光）は `SignLayer` `FirstPerson` `ChakraArms` が付ける。

## 3. アニメ `assets/ninkai/nk_anims/<場所>/<名前>.json`
```json
{
  "length": 20,                       // tick（小数可）
  "loop": "once",                     // once=終わったら外れる / loop / hold=最後の姿勢で止まる
  "mask": "auto",                     // auto=移動中は上半身だけ / full / upper / arms / add=加算
  "fade": [2, 4],                     // 入り・抜けのブレンドtick
  "sign": 17,                         // 省略可。直前に結んだ印をこのtickまで両腕に残す（cast_seal_hold）
  "bones": {
    "chest": {"rot": [[0,0,0,0], [3,-12,20,0,"out_cubic"], [20,0,0,0,"inout_sine"]], "pos": [...], "scl": [...]}
  },
  "ik":    {"r": {"pos":[[t,x,y,z,ease]…], "rot":[…], "w":[[t,重み,ease]…]}, "l": {…}},  // 手首の目標(印アンカー座標)。w省略=1
  "fp":    {"r": {"pos":…,"rot":…,"w":…}, "l": {…},                                          // 一人称だけの上書き(視点座標px)
            "cam": {"rot":…, "pos":…}, "hidden": false},
  "events": [[6,"sound:taijutsu.whoosh"], [8,"fx:core/step_dust"], [8,"shake:0.4"], [8,"hit"]]
}
```
- キーは `[t, x, y, z, 補間]`。補間は **直前のキーからそのキーへ向かう** 曲線。省略は `linear`。名前は `Ease` 列挙の小文字（`smooth` は前後も使う滑らかな曲線）。
- 一人称の腕: `fp` があればそれ → 無ければ `ik` を一人称アンカーで → それも無ければ三人称の腕の動きを写す。
- 置き場所: 人型は `player/`（NPCも共用）、自作モデルは `<モデル名>/`。
- 人型の必須名（移動）: `idle_ninja` `ninja_run` `water_run` `wall_run_left` `wall_run_right` `wall_climb` `wall_cling` `shikku` `dash_f` `dash_fl` `dash_fr` `dash_l` `dash_r` `dash_bl` `dash_br` `dash_b` `dash_air_f` `dash_air_b` `dash_air_l` `dash_air_r` `dash_tome` `dash_tome_l` `dash_tome_r` `air_jump` `glide` `chakra_charge` `land_hard` `fall` `guard` `parry` `hurt_heavy` `stagger` `down` `getup` `substitute`。
- 人型の必須名（術）: `jutsu_master.json` の `pose` 全種。溜め/持続の術で使う物には `<名前>_hold`（loop）も作る。
- 人型の必須名（体術）: `combo_1`〜`combo_4`、`air_combo_1`〜`3`、`kick_launch`、`sword_*` `tanto_*` `oomono_*` `yari_*`（得物の四つの型。docs/api/combat.md）、`throw_kunai` `throw_shuriken` `throw_big`。

## 4. モデル `assets/ninkai/nk_models/<場所>/<名前>.json`
```json
{
  "texture": "textures/nk/<場所>/<名前>.png",      // 省略時はこの既定
  "glow": "textures/nk/<場所>/<名前>_glow.png",    // 任意。発光部分だけ描いた同寸法の絵
  "size": [256, 256],                              // 画像の寸法(テクセル)
  "bones": [
    {"name":"chest","parent":"torso","pivot":[0,18,0],"rot":[0,0,0],
     "cubes":[{"from":[-4,18,-2],"to":[4,24,2],"inflate":0.0,"pivot":[0,0,0],"rot":[0,0,0],"tint":"cloth",
               "uv":{"n":[u0,v0,u1,v1],"s":[…],"e":[…],"w":[…],"u":[…],"d":[…]}}],
     "mesh":[{"v":[[x,y,z],…],"f":[[i0,i1,i2,i3,u0,v0,u1,v1,u2,v2,u3,v3],…],"smooth":false,"two_sided":true,"tint":"cloth"}],
     "dyn":{"stiff":0.25,"damp":0.80,"grav":0.4,"drag":0.5,"limit":[60,40,40]}}
  ],
  "locators": {"mouth":{"bone":"head","pos":[0,26,-5],"rot":[0,0,0]}}
}
```
- 支点・箱・頂点はすべて **束縛姿勢でのモデル座標**（親からの相対ではない）。骨の `rot` は束縛姿勢の角度で、子にも掛かる。箱の `rot` は箱の `pivot` まわり。
- UV はテクセル。`[u0,v0]`=絵の左上、`[u1,v1]`=右下。u0>u1 なら左右反転。省略した面は描かない。
- 面の名前と向き（**外から見た絵**）: `n`=-Z 正面（絵の左が +X）、`s`=+Z 背面（左が -X）、`e`=+X 右側面（左が +Z）、`w`=-X 左側面（左が -Z）、`u`=上面（絵の下辺が正面側、左が +X）、`d`=下面（絵の上辺が正面側、左が +X）。
- `mesh.f` は四角形（三角形は i3=i2）。表は反時計回り。`smooth` は頂点法線を平均する。
- `tint` は実行時に色を掛ける枠の名前（`skin` `cloth` `cloth2` `hair` `eye` …）。その部分の絵は灰階調で描く。
- `dyn` は揺れ骨。`stiff`=戻る強さ、`damp`=速度の残り、`grav`=垂れる強さ、`drag`=体の動きに引かれる強さ、`limit`=角度の上限。薄い布には `air`(0〜0.95、空気に止められる強さ。0.4 で走ると後ろへ流れ、横へ暴れない) を足す。

追記（どれも省略できる。詳しくは docs/api/model.md）
- モデル: `"glow_mode":"alpha"|"add"`（発光を重ねるか足すか。既定 alpha）、`"anims":"beast/fox"`（クリップの置き場 `nk_anims/<ここ>/`。既定はモデル名の最後の部分）、`"colliders":[{"bone","a":[x,y,z],"b":[x,y,z],"r":半径}]`（揺れ骨が潜り込まないカプセル。座標は束縛姿勢のモデル座標）。
- 箱: `"translucent":true`（半透明の層へ）、`"two_sided":true`。`rot` だけ書いて `pivot` を省くと箱の中心で回る。
- メッシュ: `"translucent":true`、`"rot"`・`"pivot"`（箱と同じ意味）。
- `dyn`: `"wind"`（風の受けやすさ。既定1）、`"collide":false`（カプセルを無視）、`"tail":[x,y,z]`（骨の先端。省略時は子の支点か形の中心から決める）。

人（里人・忍・敵）は1体ずつのモデルを作らない。部品を人ごとに貼り合わせる → docs/api/people.md（部品 `assets/ninkai/nk_people/`、役の装い `data/ninkai/ninkai/npc_look/`）。

## 5. エフェクト画像 `assets/ninkai/textures/fx/<名前>.png` ＋ `<名前>.json`
```json
{"cols":8,"rows":4,"frames":32,"fps":30,"loop":false,"mode":"ramp","filter":"nearest"}
```
- コマは左上から右へ、行ごとに下へ。`fps` は等倍再生の速さ。
- `mode:"ramp"`（標準）: 色を持たない絵。**R=熱/明るさ(0..1。色階段を引く位置)、G=加算の量(0=普通の重ね、1=完全な光)、B=侵食の順番(消える時に小さい値の画素から欠ける)、A=濃さ**。粒子ごとの色階段（暗→基調→明→白）で着色するので、1枚で赤い炎にも黒い炎にもなる。
- `mode:"color"`: そのままの色の絵（RGBは乗算済みアルファ、A=0 で RGB>0 なら純粋な加算）。墨の飛沫・花びら・札など固有色のもの。
- `filter`: `nearest`=画素の粒を見せる / `linear`=なめらかな光。
- 1コマの一辺は 32/48/64/96/128。背景は完全な透明(0,0,0,0)。端で切れないこと。
- 敷き詰め用の雑音・流れ・縞は `textures/fx/tile/<名前>.png`（JSONに `"tile":true`）。

## 6. 音 `assets/ninkai/sounds/<分類>/<名前>.ogg` ＋ `src/main/sounds/<分野>.json`
44.1kHz モノラル（BGM/環境音はステレオ可）、Vorbis q4 前後、頭に無音を入れない、最大 -1dBFS。変化が欲しい音は `_1` `_2` `_3` を同じIDにまとめる。IDは `<分類>.<名前>`。字幕キー `subtitles.ninkai.<ID>` を付ける。
