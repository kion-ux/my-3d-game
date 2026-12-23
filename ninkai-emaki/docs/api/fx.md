# 術の見た目の作り方（VFX）

担当: `client.fx`（エンジン） / `client.jutsu`（術ごとのレシピ）

**手本は4つ。書く前に必ず読む。** 新しい術はこの水準に並ぶこと。

| 手本 | 学べること |
|---|---|
| `client/jutsu/katon/GurenOhdamaFx` | 溜め（蕾）→ 弾（蕾の流星）→ 炸裂（蓮が開く）。モチーフを最初から最後まで通す |
| `client/jutsu/futon/SenpuujinFx` | 動き続ける大きな実体。幾重もの帯・胴・裾・口で量感を作る |
| `client/jutsu/doton/IwayariFx` | 固体。突き出て行き過ぎ、沈んで止まり、最後は崩れる |
| `client/jutsu/raiton/TenraiKannariFx` | 溜めの見せ場（連太鼓）、一人称と三人称で配置を変える、画面演出 |

---

## 1. 必ず守ること（実機で確かめた決まり）

1. **一目で何か分かる「形」を主役にする。** 蓮・太鼓・龍・波・梵鐘・花・獣の爪。光の玉と粒子だけの術は作らない。モチーフは和の物から選び、溜めから名残まで同じ物で通す。
2. **胴は塗り、芯だけ光らせる。** 主な面は `glow(0〜0.35)`・`lit(0)`。`glow(1)`（加算）は芯・火花・稲妻・縁だけ。加算を重ねると昼の屋外で真っ白に飛ぶ。
3. **色は3段以上。** 術ごとに専用の `FxRamp.stops(...)` を作る。暗い縁 → 鮮やかな中間 → 白に近い芯。`FxRamp.school` のままで済ませない。
4. **模様に負けない陰影。** 流れるタイルをそのまま貼ると大理石の縞に見える。`calm(0.4〜0.75)` で模様を抑え、頂点の `heat`（根元を熱く、先を暗く など）で形を見せる。
5. **消える時は透明にしない。** `erode(0→1)` で縁から千切れさせる。煙は冷えて暗くなりながら崩れる。
6. **時間の山を作る。** 予兆 2〜8tick → 1〜3tickで一気に開く（`CoreCurve.out` / `back`）→ 変化しながら保つ → 崩れる → 名残 20〜100tick。等速で大きくなるだけの物は作らない。
7. **地面とつなげる。** 触れたら `groundRing`・`decal`（焦げ・ひび・濡れ）・`debris`・土煙 `c.dustRamp(pos)` を必ず出す。大技は `d.light` で周囲を照らす。
8. **煙・雲・土埃は塊の絵（`smoke_poof` `smoke_billow` `smoke_loop`）を大きめに重ねる。** 小さく並べるとじゃがいもに、明暗が強いと岩に見える。雲はランプの暗部を圧縮して柔らかくする。
9. **一人称を別に考える。** 溜めは手元に小さく（倍率 0.3〜0.4、`.front()`）、大きな物は視界の縁に並べて中央を空ける。`FxAnchor.firstPerson(c.entity())` で分ける。
10. **画面演出は等級に合わせる。** D/E: なし〜小さな揺れ。C/B: 揺れ・`warpRing`。A/S: `impact` `flash` `radialBlur` `chroma` `mode(...)`。必ず `FxScreen.near(pos, reach)` を掛け、遠くの他人の術で画面を壊さない。
11. **重さの目安。** 1つの術の同時表示は、面の数 6,000 以下・粒子 250 以下・光源 4 以下。`FxQuality` が低い時は粒子が自動で減るので、形（メッシュ）だけでも術と分かるようにする。
12. **魔法に見せない。** 西洋の魔法陣・ルーン・水晶は使わない。円を出すなら 印章・家紋・巴・曼荼羅・太鼓の皮・墨の円相。

---

## 2. 置き場所と登録

- サーバー側の術: `jutsu/pack/<系統>/<術名>.java`。見た目: `client/jutsu/<系統>/<術名>Fx.java`（`static void register()` を持ち、`client/jutsu/<系統>/<系統>PackFx` から呼ぶ）。
- レシピ名は `系統/術id/部品`。サーバーで `ctx.fx("burst", pos).dir(v).scale(s).params(a, b).send()`、`ctx.fxOn("call")`（術者に付く）→ クライアントで `FxRegistry.register("katon/xxx/burst", c -> { … })`。
- 弾・領域・竜などの実体は `BodyFx<T>` を継承し、`EntityFx.register("katon/xxx", (JutsuProjectile e) -> new Ball(e))`。
- 溜めの演出: `ChargeFx.register("katon/xxx", (c, nodes, level) -> nodes.add(c.draw(-1, (d, t, age) -> … level.at(d.partial()) …)))`。登録すると共通の光の玉は出ない。
- 続く音: `LoopSound.follow(e, "futon.xxx.loop", 1.4F, () -> !e.ending()).fade(8, 12)`。

---

## 3. 絵筆 `FxStyle`

作る: `sprite(名)` `tile(A[, B])` `glow()` `disc()` `ring(半径, 幅)` `spokes(本数, 内, むら)` `spark()` `flare()` `brushRing(半径, 幅)` `strip()`（稲妻・線） `block(状態, 位置)`（本物のブロックの絵） `ghost(テクスチャ)`（残像） `texture(rl)`

タイル: `flame`（縦に伸びる炎。花びら・柱） `flow`（汎用の流れ） `wind`（横に走る筋。旋風・裾） `water` `foam` `noise` `crack`（ひび・放電・地脈） `smoke` `slash` `scales`（鱗）

| 設定 | 意味 |
|---|---|
| `uvA/uvB(u, v)` `scrollA/scrollB(u, v)` `warp(0〜.4)` | 繰り返しと流れ（毎tick）。A と B の速さを変えると生き物のように動く |
| `calm(0〜1)` | 模様の濃淡を抑え、頂点の `heat` による陰影を前に出す（tile だけ） |
| `ramp` `heat(0〜4)` | 色。`heat` を時間で下げると冷めていく |
| `glow(0〜1)` | 0=絵の具のように塗る … 1=光として足す |
| `bloom(0〜2)` | にじみ |
| `erode(0〜1)` | 0=そのまま … 1=完全に崩れて消える |
| `edge(u, v)` `edgeSoft` | 端をほつれさせる幅（最大 .5） |
| `fresnel(量, 鋭さ)` | 正=縁だけ残す（泡・結界） 負=中央だけ |
| `lit(0〜1)` `matte()` | 周囲の明るさを受ける。土・煙・岩は `matte()` |
| `soft(ブロック)` | 地形と交わる所をぼかす |
| `front()` `bias(前へ)` | 手前に出す |

ランプ: `SMOKE DARK_SMOKE GREY INK FIRE BLUE_FIRE BLACK_FIRE WATER LAVA GOLD SPARK WHITE WIND FROST VERMILION`、`stops(位置, 0xRRGGBB, …)` `of(暗, 中, 明)` `from(rgb)`

---

## 4. 形 `FxDraw`

位置を決めてから描く: `d.at(p).standOn(法線).rotY(角).move(…).push()/.pop()`、`d.face(向き)`、`d.anchor(pose)`（骨に付く）

| 形 | 使い所 |
|---|---|
| `lathe(s, 周, 段, (u, v, o) -> { o.set(半径, 高さ, 濃さ, 熱); o.dx/dz（芯の曲がり） o.du（ねじれ） o.erode })` | 回転体すべて。竜巻・壺・太鼓・水柱・渦・鐘・傘 |
| `cloth(s, 列, 行, (u, v, o) -> { o.set(x, y, z); o.alpha/heat/erode })` | 自由な布。風の帯・龍の髭・旗・波・翼 |
| `petals(s, 枚数, 根元, 長さ, 幅, 開き°, 反り°, 丸み, 熱, 燃え)` / `petal` | 花・炎の舌・爪・羽 |
| `crag(s, 半径, 長さ, 面数, 傾きX, 傾きZ, seed)` | 岩の槍・牙・氷柱 |
| `tube(s, 経路, 面数)` / `ribbon(s, 経路)` | 龍の胴・蔓・鎖の影・軌跡 |
| `slash(s, 内, 外, 始°, 終°)` | 斬撃・三日月（終わり側が太い） |
| `bolt(s, a, b, 太さ, ぎざ, 枝, seed)` | 稲妻。seed を 2tick ごとに変える |
| `groundRing(s, 中心, 内, 外, 高さ, c.ground(r))` | 起伏に沿う衝撃波・土煙の輪 |
| `sphere dome cylinder cone wave ring discFlat` | 芯・結界・衝撃の輪 |
| `box orbitShards crystal spike` | 欠片・封印札・氷 |
| `chain(s, 経路, 環)` | 鎖 |
| `surface(s, 泡, 面)` | 水面・溶岩・沼 |
| `captured(s, 写し)` | 相手や自分の姿を写した残像・石化・墨絵化 |
| `FxModel`（下の節） | 龍頭・鯱・狼・手・巨人など、術でできた生き物や物 |
| `warpRing warpHeat warpLens` | 空気の歪み |
| `decal(s, 位置, 大きさ, 向き, 深さ)` `light(位置, 半径, rgb, 強さ)` | 投影と灯り |

### 生き物・器物は模型で作る `FxModel`

`nk_models` の模型（Python の `tools/nk` で作る。`docs/api/model.md` `docs/api/rig.md`）を、骨・クリップ・揺れ骨ごと炎や水の素材で描く。粒子や布を寄せ集めて動物に見せようとしない。
```java
FxModel ryuu = new FxModel("jutsu/enryu");        // 1体につき1つ。レシピの先頭で作り、使い回す
FxStyle fire = ryuu.skin(RAMP).flow("flame", 0.6F).uvB(1.2F, 0.8F).scrollB(0.01F, 0.05F).bloom(0.6F);
ryuu.play("bite");                                 // nk_anims/enryu/bite.json
nodes.add(c.draw(-1, (d, t, age) -> ryuu.draw(d.at(pos).face(dir), 1.4F, fire.erode(gone(t)))));
Vec3 mouth = ryuu.at("mouth");                     // 骨・locator の今の場所（描いた後に使える）
```
- 原点と縮尺: 模型の (0,0,0) が `d.at` の点、正面(-Z)が `d.face` の向き。`size` は 16px を何ブロックにするか。
- 術用の模型の絵は **灰色** で描く。色は色階段が決める。明るさ 0.2=影 / 0.45=胴 / 0.65=照り。0.9 以上は「芯」として光るので、目・口の奥・背筋の線だけに使う（白く塗ると真っ白に飛ぶ）。
- `flow(タイル, 量)` で流れる模様を重ねる（量 0.4〜0.7）。`erode` で欠けて消える。岩・木・陶器のように固有の色を持つ物は `plain()`。
- 模型だけで終わらせない。輪郭から出る炎の舌・飛沫・火花・尾を引く帯を重ねて、初めて術に見える。長い胴（龍・大蛇）は頭と尾だけ模型にし、胴は通った跡に沿わせる。

### 長い体は `FxSerpent`（龍・大蛇・百足・巻きつく蔓）

頭の場所を毎フレーム渡すと、胴が通った跡をなめらかにたどり、うねる。背が裏返ったり捻れが跳んだりしない（曲がる時は内へ傾き、宙返りの後はゆっくり起き直る）。すぐ使える組み立て見本が `FxBeasts` にある。
```java
FxModel head = new FxModel("jutsu/enja").play("slither");                // 頭は模型。口や目の場所は head.at("mouth")
FxSerpent hebi = new FxSerpent(9F, 0.45F).girth(FxSerpent.SNAKE)         // 全長と一番太い所の半径。形は DRAGON / SNAKE / EVEN / 自作 Curve
    .back(FxSerpent.skin("jutsu/enja_se", RAMP).flow("flame", 0.5F).uvB(1.3F, 0.55F).scrollB(0, 0.045F).bloom(0.6F)) // 背。scrollB の v は尾へ流れる向き
    .belly(FxSerpent.skin("jutsu/enja_hara", RAMP))                      // 腹板
    .fin(new FxSerpent.Fin(FLAME).height(0.7F).range(0, 0.97F).fray(1F)) // 背の炎。何本でも。angle(±90) で脇、angle(180) で腹
    .head(head, head.skin(RAMP).flow("flame", 0.5F))                     // 大きさは首の太さに自動で合う
    .slither(0.7F, 3.8F);                                                // 地を這う（前の胴の跡を通る）。空や水中は swim(振れ幅, 波長, 速さ)
nodes.add(c.draw(-1, (d, t, age) -> hebi.follow(pos(age), d.time()).dying(gone).draw(d)));
// JutsuSerpent に付ける時（BodyFx の render）: hebi.follow(e, partial).draw(d);   途中から見えても正しい形で現れる
```
- `tail(模型, 倍率, 素材…)` 尾びれ、`attach(模型, 0..1の場所, 角度, 倍率, 素材…)` 脚・翼（龍の前脚 `jutsu/enryuu_ashi` `jutsu/suiryuu_ashi` は左右一対、clip `drift` / `grab`）。模型は原点を胴の芯に置き、胴の半径=6px の約束で作る。
- `start(場所, 向き)` で最初の向きを決める（地面から真上へ出す時など）。何もしなければ **進んだ分だけ伸びて出てくる**。`visible(長さ)` で自分で決めてもよい。
- `rear(0..1, 首の長さ)` 鎌首をもたげる（首の長さは太さの9倍ほど）。頭は渡した場所の**真上**へ上がる。顔を前へ向けるのは頭のクリップ（炎蛇なら `kamakubi` 口を閉じて睨む / `ikaku` 大口で脅す）。頭巾の内側の眼の紋が正面に見える。
- `dying(0→1)` は尾から欠けて消える。`shift(x, y, z)` は体ごと動かす（巻きついた相手が動いた時）。`at(距離)` `radiusAt(距離)` で胴の途中の場所が分かるので、火の粉・泡・灯りをそこから出す。
- 重さの目安（面の数）: 胴は 24〜88 段×12、ひれ1本は段×3。頭つきで炎蛇 約 2,600、四本脚の水龍 約 6,200。同時に何頭も出す術では脚を外す・頭だけにするなどで減らす。
- 組み立て済み: `FxBeasts.enja` / `enryuu` / `suiryuu`（頭, 全長, 太さ, 色階段）
- 確かめる: `call dev.kiso.ninkai.client.fx.FxDebug#serpent enja|enryuu|suiryuu x y z 全長 太さ tick ground|rear|sky|hold own [頭のクリップ]`

`FxModel#skin` と `FxSerpent.skin` の素材は **奥行きを書く**（`solid(true)`）。角や牙や翼が、並べ替えの乱れなしに正しく重なる。向こう側を透かしたい時（幽霊・薄い影）は `solid(false)`。

---

## 5. 粒子 `c.emit(絵の名 または FxStyle)`

```java
c.emit("smoke_billow").ramp(dust).matte().soft(1).at(p).ring(1.6F, 0.7F).upward(38).speed(0.14F, 0.42F).drag(0.88F)
 .life(34, 60).size(0.9F, 1.7F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.6F, 0.1F, 1, 1)).rotation(-50, 50).burst(16);
```
- 出す場所: `at(点|骨)` `sphere ring box cone line body(実体) points(写し)`、`local()`（付いて動く）
- 向き: `outward inward tangent upward(広がり°) dir(v, 広がり°)`、`orbit(軸, 度/tick)`（渦） `attract(目標, 強さ, 消える距離)`（吸い込み） `lift gravity drag turbulence`
- 当たり: `bounce(残る勢い) stick slide dieOnHit`、`onHit(次, 数)` `onDeath(次, 数)`
- 向きと絵: `streak(伸び)`（火花） `flat()`（地面） `tumble()`（葉・札・羽） `core()`（白い芯） `trail(絵筆, 幅, tick)`
- 量: `burst(数)` / `rate(毎tick, 長さ)`、`after(tick)`

瓦礫は本物のブロックの絵で: `c.debris(位置, 向き, 広がり, 勢い, 数, 大きさ)`、`FxDebris.burst(…)`。

使える絵: `textures/fx/*.png`（炎 `fire_*`、煙 `smoke_*`、水 `water_*`、氷 `ice_*`、岩 `rock_*`、墨 `ink_*`、雷 `bolt_*`、風 `wind_*`、葉 `leaf_1〜4`、花びら `petal_1〜4`、封印 `seal_* talisman*`、影 `shadow_*`、溶岩 `lava_*`、砂 `sand_*`、光 `light_*` ほか）。足りない絵は `tools/fx/*.py` で描いて足す（`drum_tomoe` が例。R=熱 G=加算 B=侵食順 A=濃さ、同名の .json が要る）。

---

## 6. 仕上げの確認（全部やってから完了とする）

1. `tools/dev/build.sh`
2. 実機で撮って**自分の目で見る**: `python3 tools/dev/jutsu_sheet.py 出力先 katon/xxx …`（印から名残まで、術者の寄り・三人称・一人称を1枚に並べる）。部品だけ見る時は台本で:
   ```
   call dev.kiso.ninkai.client.fx.FxDebug#playDir katon/xxx/burst x y z dx dy dz 1   # 見た目だけ
   call dev.kiso.ninkai.client.fx.FxDebug#model jutsu/xxx x y z 大きさ tick KATON クリップ flame   # 模型を術の素材で
   call dev.kiso.ninkai.dev.CastDebug#press katon/xxx                                 # 印から通しで
   ```
3. 次のどれかに当てはまったら直す: 白く飛んでいる／縞や大理石に見える／四角い板の縁が見える／形が何か分からない／いきなり消える／地面から浮いている／一人称で前が見えない。
4. 同じ系統の他の術と並べて、**輪郭と色と動きがどれも違う**こと。
