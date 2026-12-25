# 墨染流の道具箱（大筆・墨・虎）

秘伝・墨染流の術と、墨の絵を使いたい時のための早見。

## 大筆の動き
- 型は `sumizome/fude`（`jutsu/hiden/sumi/FudeStyle`）。地上は五打 `fude_ten/yoko/tate/hane/harai` で**永**の一字、空中 `fude_air_1/2` と急降下 `fude_air_3`、走り込み `fude_dash`、溜め `fude_tame`（構え `fude_tame_hold`）。見得は `fude_draw/fude_rest`
- 墨があると一打ごとに点画が宙に残り（`client/…/FudeMoji`）、払いで朱印を捺して字ごと前へ飛ぶ（`FudeStyle.tobu`）。墨が涸れると、ただの筆の打撃になる
- 術の印は `fude_in`（大筆を一回し）。術の構えは `tools/nk/content/clips_fude.py` に足す（`fude_tora` が手本）。`"hit"` は**穂が届いた 1 tick 後**に置く（止めの絵が、届いた形で止まる）
- 一人称は `c.eye([...])`。筆は画面の縁を通し、真ん中の的を隠さない
- 流派の術（`Jutsu.props(...).style(HidenStyle.SUMIZOME)`）では、構えが明けるまで得物を持ったまま見せる
- 墨の量: `OofudeItem.ink(stack)` / 使う `OofudeItem.spend(caster, 量)` → 足りた割合 0..1

## 墨の画材 `client/jutsu/hiden/sumi/SumiInk`
| | |
|---|---|
| `KOI` `USU` `KAMI` | 濃墨・薄墨・紙の白の色階段。光らせない（glow・bloom は 0） |
| `brush(ramp, heat, side)` | 毛の筋が通った筆の面。帯・花弁・布に |
| `trail(wet, life)` | 大筆が空に残す筆跡（縁に紙の白が残り、夜でも沈まない） |
| `drops` `mist` `stain` `crown` `paw` | 飛沫・霧・地の染み・王冠・肉球の跡 |

穂先の場所は `OofudeFx.tip(entity)`、首は `OofudeFx.spot(entity, "kubi")`。一人称でも世界の位置が返る。

## 墨の虎
- 模型 `jutsu/sumi_tora`（紙の地＋縞）と `jutsu/sumi_tora_sen`（**線だけ**。骨と動きは同じ）。`FxModel#plain()` で描く
- 動き `sumi_tora/{matsu,tobidasu,run,leap,kamu}`。線だけの方では `play("sumi_tora/run")` と全部書く
- 描かれていく順: `suji0..3`（背すじ）→ `shima<0..6><a|b>_…`（縞）→ `o1..5`（尾）→ `paw_*`（爪）。骨を順に見せる
- `plain()` の `erode` は**黒い所から先に**欠ける。墨から先に見せたい時は、線だけの模型を先に出し、紙の地をあとから満たす
- 作り直し: `python3 tools/nk/content/fx_sumi.py`（下見 `--view 出力先 [--quick] [--sen]`）

## 宙に残る筆跡 `FudeMoji`
- `FudeMoji.paint(d, Shape, seed, at, right, facing, 大きさ, 進み0..1, 乾き0..1, 列)` … 任意の一筆を宙に描く。`Shape.at(t, o)` に中心・向き・半幅を返す（円相の輪も同じ筆）
- 走り抜ける技の画は `along`（体に付いて進む）。置き去りにすると後ろのカメラを塞ぐ
- 画の両端は、筆が左上から 45 度で入る向きに斜めへ切れる（`slant`）。終わりの半幅が 0.07 より細い画は「払い」として先が割れ、太い画は途中だけ掠れて濡れて止まる
- 点画を足す時は `kaku(始点, 制御点, 終点, 幅の節…)`

## 墨すべり・墨染み
- 墨のある大筆を持って滑ると（しゃがみ走り）線が引かれる。`SumiSuberi`: 味方は速く、敵は鈍り墨染み。8 秒で乾く
- `SumiShimi.soak(誰が, 相手, tick)` で濡らし、`SumiShimi.burst(誰が, 相手, 威力)` で弾けさせる（濡れていなければ何もしない）。効果は `NkEffects.SUMIZOMI`
- 濡れた体には、頭と肩から墨の筋が 5 段（1.5 秒）で足もとまで伝う。`client.combat.SumiLayer`（バニラの体・プレイヤー）と `NkDraw.coat`（自作モデル）。絵は `tools/combat/art.py` の `sumi`

## 円相・墨龍 `EnsouBokuryuu`
- 時間割は `player/fude_ensou` と同じ定数（`DRAW`・`CLOSED`・`THRUST`）。龍の段階は `fxParam`（`SWIM/ROAR/COIL/DIVE`）
- カットは輪を引く所・昇る所の二枚。獲物を捕えた時だけ、巻き上げと叩きつけを地から見上げる三枚目が続く（`coil`。守りも延びる）
- 模型 `jutsu/bokuryuu`（頭: `fly/roar/bite`、印 `mouth throat eye_r/l whisker_r/l`）・`jutsu/bokuryuu_o`（穂先の尾）。作り直し `python3 tools/nk/content/fx_bokuryuu.py`

## 墨の雨 `SumiNoAme`
- 術者のまわり半径 12、10 秒。敵は墨染み、術者は雨の中で筆の墨が満ちる。屋根の下の敵は濡れない
- 遠くを紙の色の霞で埋める。日輪は四角の布を丸く寄せて塗る（放射の布は芯が黒く抜けるので使わない）
