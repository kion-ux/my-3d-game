# 当たり・弾・領域・地形（サーバー側）

細かい引数は `python3 tools/dev/api.py Hit JutsuProjectile JutsuZone Terrain …` で一覧できる。手本は `jutsu/pack/` の4術。

## どれを使うか

| やりたいこと | 使うもの | 手本 |
|---|---|---|
| 目の前・指定地点に一瞬だけ当てる | `for (t : ctx.enemies(at, r)) Hit.of(ctx)….apply(t)` / `ctx.enemiesInCone` | `Iwayari` |
| 飛んで行って着弾する | `JutsuProjectile` | `GurenOhdama` |
| その場に居続ける・進む範囲（旋風・結界・霧・水牢） | `JutsuZone` | `Senpuujin` |
| 地面を這って押し寄せる（津波・砂波・霜走り・地割れ） | `JutsuWave` | — |
| 長い体が泳ぐ（炎龍・水龍・蛇・百足） | `JutsuSerpent` | — |
| 手や口から伸び続ける（熱線・放水・息） | `JutsuBeam`（CHANNEL の術で） | — |
| 置いておく仕掛け・標（起爆札・飛雷の印） | `JutsuAnchor` | — |
| 時間差・連発 | `ctx.later(t, …)` `ctx.every(n, 間隔, i -> …)` | 全部 |

どの実体も**見た目を持たない**。`make(ctx, "系統/術/部品")` の名前で、クライアントの `FxRegistry.bind` が描く（→ `fx.md`）。

### 水浸し `Flood`（水遁 → 雷遁・氷遁の連携）

水遁の大技は `Flood.soak(ctx, 中心, 半径, 深さ, tick)` で水浸しを残す（水のブロックは置かない。中の者は濡れる。見た目は `suiton/flood`）。
雷遁は当たった点で `Flood.conduct(ctx, 点, 2, 10)` を呼び、返ってきた相手にも `share` を割って当てる。水浸しの範囲を光らせる時は `Flood.connected(level, 点, 2)` の位置と半径を使う。

## 必ず守ること

1. **ダメージは必ず `Hit` を通す。** `hurt()` を直接呼ばない。相性・連携・受け・ひるみ・ヒットストップ・ボスの上限がすべてここで決まる。
2. **威力は等級の基準の割合で書く**: `Hit.of(ctx).share(1F)`。多段は合計が 1〜1.3 になるよう割る（範囲が広い・当てやすいほど低く）。
3. **地形は必ず `Terrain.by(ctx)` を通す。** 直接 `setBlock` しない（保護区・設定・自動で戻る仕組みが効かなくなる）。
4. 多段の範囲は `every(ticks)` を付ける。1体に1回だけなら `every(0)`（既定）か `HashSet<Integer>`（`ctx.data` に置く）。
5. 位置は `ctx.ground(...)` で地面に合わせる。`null`（地面が無い）を必ず扱う。
6. 見た目の瞬間と当たりの瞬間を **2tick以内** にそろえる。予兆のある大技は `delay` で「見えてから当たる」。
7. 術者が動いても向きが変わっては困るものは、最初に `forward()` や位置を取って持っておく。

## 手触りの決まり

| 強さ | ノックバック | 打ち上げ | ヒットストップ | 画面の揺れ |
|---|---|---|---|---|
| 軽い連発（E・D） | 0.2–0.4 | 0–0.15 | 省略（1tick） | なし |
| 普通（C） | 0.6–0.9 | 0.2–0.45 | 2 | 小 |
| 大技（B・A） | 1.2–1.8 | 0.5–0.8 | `heavy()` 4 | 中 |
| 奥義（S） | 2 以上、または叩き伏せる `push(0,-1,0)` | 0.8–1.1 | 5–6 | 大＋一瞬の色かぶせ |

- 吸い込んでから吹き飛ばす、凍らせてから砕く、のように**2段**にすると術の性格が出る。
- 相手が見えなくなるほど飛ばさない。追撃（左クリック）へつなげられる距離に残す。

## よく使う形

```java
// 弾
JutsuProjectile.make(ctx, "suiton/suidan/ball").speed(1.4F).radius(0.5F).life(50)
    .onHitEntity((p, t) -> p.hit().share(0.8F).knockback(0.8).apply(t))
    .onImpact(p -> { ctx.fx("splash", p.position()).scale(1.2F).send(); ctx.soundAt(p.position(), "suiton.splash", 1F, 1F); })
    .shoot();

// 居座る範囲。0.5秒ごとに当てる
JutsuZone.make(ctx, "hyoton/fubuki/storm").cylinder(5, 4).grow(0.2F, 8).life(100).fade(14).every(10)
    .onHit((z, t) -> z.hit().share(0.12F).chill(1).silent().apply(t)).place(ctx.aimGround(16));

// 地形: すり鉢の穴を焼けた面で。破片を飛ばし、残り火をまく。すべて元に戻る
Terrain.by(ctx).lining(Terrain.SCORCHED).debris(24, 0.7F).crater(at, 4, 2);
Terrain.by(ctx).ignite(at, 5, 0.25F);
```

味方を助ける術は `ctx.allies(at, r)` と `Allies.canHelp`。敵味方の区別は自分で書かない。

---

## 得物の型 `MeleeStyle`（通常攻撃）

左クリックの連撃は、手に持った物の**型**が決める。型は `combat.melee.MeleeStyle` を組み立てて `MeleeStyles.register` で登録する。どのパッケージからでも足せる（登録は両サイドで通る初期化で。クライアント専用クラスに書かない）。
組み込みの型: `MeleeStyles.GOU`（素手）`SWORD`（`#ninkai:combat/sword`）`KUNAI`（`…/kunai`）`HEAVY`（`…/heavy`）`SPEAR`（`…/yari`）。タグにアイテムを足すだけなら登録は要らない（下の「得物の四つの型」）。

```java
public static final MeleeStyle FUDE = MeleeStyles.register(MeleeStyle.of("sumizome/fude")
    .item(MyItems.OOFUDE)                              // または .tag(TAG) / .when(stack -> …)。priority(既定10)が大きいほど先
    .timing(MeleeStyle.Timing.HEAVY)                   // 入力→当たり / 当たりの間隔 / 締めまで / 残心（MOTION.md 2-1）
    .ground(                                           // その場の連撃。最後は finish
        MeleeMove.strike("fude_yoko", Hit.Style.SLASH).power(1.4).reach(3.9).arc(90).step(0.3).track(6).crowd(0.9),
        MeleeMove.strike("fude_tate", Hit.Style.SLASH).power(1.4).reach(3.9).arc(90),
        MeleeMove.finish("fude_harai", Hit.Style.HEAVY).power(2.8).reach(4.2).arc(100).knockback(1.4).quake(3))
    .ground(MeleeDir.FORWARD, …).ground(MeleeDir.BACK, …)   // 任意。前/後ろへ動きながらの枝。何手目かは枝を移っても続く
    .air(MeleeMove.air("fude_air_1", …), …).slam(MeleeMove.slam("fude_air_3"))   // 空中の連撃と叩き落とし
    .launcher(MeleeMove.launcher("kick_launch"))       // しゃがみ攻撃
    .sprint(MeleeMove.sprint("fude_dash", …).step(1.2).track(8))
    .charged(MeleeMove.charged("fude_tame", …))        // 任意。長押しで溜める。溜めの間は "fude_tame_hold"（loop）を繰り返す
    .edge("item_r:6,34")                               // 軌跡を描く骨と、骨の先の範囲(px)
    .color(0x26242C)
    .dust(0x3A3742)                                    // 任意。叩きつけの煙の色（墨・灰など、土でない物を撒く型だけ）
    .flourish("fude_draw", "fude_rest")                // 任意。手に取った時 / 戦い終えた時の見得
    .hooks(new MeleeHooks() {                          // 必要な物だけ書く
        public void prepare(MeleeSwing s, LivingEntity target, Hit hit) { hit.effect(NkEffects.BLEED, 60); }
        public void afterStrike(MeleeSwing s, List<LivingEntity> struck) { if (s.move.isFinisher()) s.fx("sumizome/fude/splash").send(); }
    }).build());
```

- 呼ばれる順: `onStart`（動き出し）→ `onStrike`（当たる瞬間。空振りでも）→ 相手ごとに `prepare` → `onHit` → `afterStrike` → `onEnd`（次の手へ移った・解けた・打ち切り `cut`）。`MeleeSwing` に、相手 `focus`・向き `aim`・何手目 `step`・溜め `charge`・自由な控え `data` が入っている。
- **クリップの約束**: `nk_anims/player/<名前>.json` に `hit` イベントを書く。サーバーがそれを読み、間の表の時刻に当たるよう再生の速さ（0.6〜2.0倍）を決める。連撃の途中の手は「間隔 − 4」tick 目、最初の手は `first` tick 目に当たる。`hit` を「間隔 − 4」に置いて作れば、流れの中では等倍になる。
- **中立に戻さない**: 当たりの 2tick 後（止めを除く）に次の手が始まり、`fade=(3, 4)` で溶け合う。クリップの 0 tick の姿勢は構えではなく、もう溜めに入った姿勢にする。
- 当たりの止めは自動（並 2・重い 3・締め 4 tick）。その間、全身の動きも止まる。
- 地に足を据えた手の間は、本人の歩みが 3 割になる。残心は 6 tick 過ぎれば、歩き・術・次の一撃で抜けられる。
- `Melee.press(who, sneak[, dir])` は NPC からも呼べる（枝は気まぐれに選ぶ）。`Melee.swing(who)` でいまの1手、`Melee.cancel(who)` で打ち切り。

### 軌跡の絵 `client.combat.melee.MeleeTrails`（クライアント）

登録の無い型は共通の軌跡（`BladeTrail`: クリップそのものから刃の通り道を読む白い三日月。突きは風の槍と輪）になる。描く範囲は `edge` の `骨:もと,先`(px)。型ごとに替えるには:
```java
MeleeTrails.register("sumizome/fude", cut -> {
    MeleeTrails.common().play(cut);                    // 共通の軌跡に重ねるなら
    cut.draw(12, (d, age) -> { … });                   // 当たりの 12tick 後まで毎フレーム。age は動き出しからの tick、当たりは cut.hit。止めの間は進まない
});
```
`cut.fx` は普通の `FxContext`（`emit` `light` `decal` など）。`cut.move` `cut.step` `cut.color` `cut.chi`（気を纏うか）`cut.charge` `cut.own()`（自分の一人称か）で描き分ける。

### 気拳と地割れ

気（チャクラ）が残っている素手の一打は `MeleeSwing.chi` が立つ。サーバーは当たった相手を `Hit.plain()`（共通の当たりの絵だけを止める。音・止め・ダメージはそのまま）で打ち、絵は次の物に替わる。

| FX | 何の絵か | params |
|---|---|---|
| `melee/kiken` | 不揃いな星・破れた殻・綿の煙・折れ線の気の筋。色は得意の系統 | 手の番号, 当たったか, 締めか, 溜め |
| `melee/jiware` | 地を割る締め。`scale`＝割れの長さ。黒い溝は 8 秒ほど残る（絵だけで、地形は変えない） | 気を纏うか, 締めの叩きつけか |
| `melee/breath` | 残心で吐く白い息。クリップから `fx:melee/breath@mouth` で呼ぶ | — |
| `core/melee_charge` | 溜め。気が拳へ巻き込まれ、満ちると弾ける。`<名前>_hold` のクリップが終わると消える | 型, 満ちる tick, 気を纏うか |

- `MeleeMove.quake(r)` を付けた手は、当たる瞬間に足もとの地面が割れ、半径 r の地に立つ敵が浅く浮く。武器の型でも使える（気が無ければ土の色で割れる）。
- `LimbTrail`（型 `gou`）: 拳は細い帯、蹴りは足先と脛が掃いた面。素手の型を足す時は `MeleeTrails.register("…", LimbTrail::play)` で借りられる。
- **懐にしまう** `client.combat.melee.Bosom`: 忍モードで戦う間（最後の一打か受けから 5 秒）、型が武器でない手持ち（忍の書・感応紙・巻物など）は三人称でも一人称でも描かない。使っている最中の物と盾は描く。武器として見せたい物は `MeleeStyle` を登録する（`.bare()` を付けない）。
- **溜め技**: 攻撃ボタンを押し続けると、いまの手が終わってから `<名前>_hold` に入り、離すと打つ（26 tick で満ちる）。
- **止めは当たりの姿で**: 止めが届いた時、クリップが `hit` の寸前（1.6 tick 以内）なら `hit` の姿まで進めてから止まる。`hit` の時刻には拳や足が伸びきった姿を置くこと。
- **間合い**: 踏み込みは、相手と体の中心どうしで 1.75 ブロック空く所で止まる（近すぎれば半歩さがる）。打っている間は、それより近い相手へ歩いて寄れない（`MeleeTrails.crowding`）。
- 気拳の星と光は一打目が小さく、重ねるほど大きく、締めで弾ける。
- **斬り口**（`core/hit_slash`、`Hit.slash()` なら自動）: 振った向きに沿う細い弧、飛沫、遅れて開く紙の裂け目。傾きは斬った者のクリップの、当たる瞬間の刃の走る向き（`BladeTrail.way`）から取り、術の斬りなど手が無い時は斜めに引く。

### 武器10種（`item/buki`）
`BukiItems` の忍者刀・小太刀・刀・大太刀・薙刀・六尺棒・鎖鎌・手甲鉤・金砕棒・鉄扇。型は `BukiStyles`、見た目は `client/item/buki`。

- **型を借りる**: `MeleeStyle.of("id").like(MeleeStyles.SWORD)` で組み込みの型を写し、変えたい所だけ後から書く（`.timing` `.ground` `.charged` `.whoosh` `.edge` `.hooks`）。`.bareBlade()` は居合と納刀の見得を外す。手まで自前の型は `.family(MeleeStyles.KUNAI)` で、決め手（`Kimete`）がどの得物として扱うかだけを決める。
- **固有の一手は忍モードの外でも出る**: 右長押しが `Melee.hold(who, true/false)`、忍モードでは左長押し。溜めている間は `MeleeHooks.onCharge(who, ticks)` が毎tick呼ばれる（受け・風車のような「構えている間」の働き）。`Melee.charging(who)` で溜めの長さ、`Melee.release(who, 0..1)` で今すぐ放つ（受け流しの斬り返し）。
- **帯びる**: 手元の欄にあって手にしていない武器は `NinjaStatus.carry` で全員へ届き、`wear/<id>_osame` が腰・背・帯に出る。抜くと `wear/<id>_saya`（空の鞘）が残る。持ち替えの音と所作は `BukiCarry`。NPC に持たせる時は、描く側で `wear/<id>_osame` / `wear/<id>_saya` を足し、手に `NkItems` の実物を持たせればよい。
- **新しい武器を足す**: `BukiItems.weapon(…)` に1行、`BukiStyles` に型、`tools/items/buki_models.py` に模型（手に持つ物・`_osame`・`_saya`）、`BukiClient.register` に構え、`tools/items/buki_art.py` に絵。名前の下の一文は `item.ninkai.<id>.lore`、一手の名は `.waza`。
- 生きた鎖は `client/item/buki/Kusari`。分銅の行き先を、いま流れているクリップの時刻 `HumanAnimator.clipTime` から決めている。鎖で繋がった物を作る時の手本に。

### 得物の四つの型（刀・逆手・大物・長柄）

忍モードで持つと、バニラの剣は刀（`SWORD`）、斧とメイスは大物（`HEAVY`）、三叉は長柄（`SPEAR`）、クナイは逆手（`KUNAI`）で戦う。新しい刀や槍は `data/ninkai/tags/item/combat/{sword,kunai,heavy,yari}.json` に足すだけで、構え・連撃・軌跡・一人称がすべて付く。

| 型 | クリップの頭 | その場 / 前へ / 後ろへ | 見せ場 |
|---|---|---|---|
| 刀 `katana` | `sword_` | 袈裟→逆袈裟→回り胴→唐竹 / 突き→抜き胴→返し→諸手突き / 引き面→脛払い→逆風→大車 | 3 秒振らなければ納刀（`sword_noutou`）し、次の一打は抜き打ち（`sword_iai`）。溜めは居合一閃 |
| 逆手 `kunai` | `tanto_` | 薙ぎ→返し→二連→旋風 / 刺し込み→抜け薙ぎ→飛び突き / 引き斬り→草刈り→天返し | 溜めは三連の乱れ斬り。締めは出血 |
| 大物 `oomono` | `oomono_` | 引きずり上げ→一回り→地割り / 担ぎ当て→薙ぎ払い→跳び割り / 柄打ち→振り戻し→大風車 | 先が地を掻いて火花と砂を上げる。締めは地割れ |
| 長柄 `nagae` | `yari_` | 突き→薙ぎ→風車→跳び突き / 送り突き→三段突き→片手の跳び込み / 石突き→足払い→頭上旋回 | 間合い 4.5〜6 ブロック |

どの型にも `_air1` `_air2` `_slam` `_dash` `_age`（打ち上げ）`_tame`（溜め）`_kamae`（構え）`_run` がある。

- `MeleeStyle.iai(手, 納刀のクリップ)`: 納めて間を置いた後の、地上の一打目を差し替える。
- `MeleeMove.again(3, 6)`: 当たりの 3・6 tick 後にもう一度当てる（二連・三段突き）。威力は一太刀ぶんを書く。
- `MeleeMove.through(2.2)`: 走り込みで相手の横をすり抜け、2.2 ブロック先まで滑る。
- 構えは `client.combat.melee.Emono` で `Wield` に登録する。`.ninja()`＝忍モードの時だけ。`.rest(立ち, 走り)`＝納めた姿。`.slide(品, px)`＝真ん中を握る造りの品を先へ送る。反対の手に物を持っていれば片手で振る。
- `Wield.swell(1.2F)`: 振っている間だけ得物を握り中心に大きく見せる（大物）。型の刃より長い・短い品は `MeleeTrails.blade(品, 刃もと, 刃先)`（握りからの px）で軌跡の長さを合わせる（大太刀・小太刀など、品を足す時に必ず）。 4つ目の値は白い筋の太さ（刃渡りに対する割合。忍者刀 0.11 〜 金砕棒 0.32。省くと型の重さから決まる）。クライアントの組み立て中に呼ぶ時は `DeferredItem` をそのまま渡す（`.get()` すると起動時に落ちる）。筋は藍墨で縁取られ、昼の空の上でも読める。
- 軌跡は**当たりを通る一筆だけ**を描く。振りかぶりの返しなど、刃先の道が 50 度より鋭く折れる所から先は自動で捨てる。弧が短すぎる時は、当たりの前 2.7 tick の刃先が一方向へ走るよう、クリップに途中の置き場（`mid`）を足す（例: `oodachi_tame`）。
- `Hit.flare(k)`: 重い当たりの星の大きさ。連撃の途中は 0.6 前後、締めと叩き落としは 1.1（`Melee` が自動で入れる）。書いた当たりは芯が 2 tick で退き、輪と煙が残る。
- 溜めから放つ手は `s0=溜めの置き場` を書く。体は W の姿から始まるので、沈めた腰のまま放てる（別の姿からなら `body0=`）。武器を持たせた三人称と一人称の下見は `python3 tools/dev/pose_preview.py out.png oodachi_tame:0,5,7,16 --item oodachi`。
- **クリップの作り方** `tools/nk/ken.py`: `cut('名前', 当たり, 長さ, 溜め, 当たり, 行き過ぎ, 終い, …)` に刃の「置き場」（拳と先の向き。三人称と一人称を一緒に書く）と体の向きを並べると、足・腰・腕・刃の遅れ、行き過ぎと揺れ戻し、一人称まで作る。例は `tools/nk/content/clips_{ken,tanto,oomono,yari}.py`。
- 腰の鞘は `wear/saya`（`tools/items/saya_models.py`）。`sword_osame` の手の刀がちょうど入る向きに計算して置く。構えを変えたら作り直す。

## 弾き合い `combat.clash`（docs/MOTION.md 2-6）

構えの乱れ・弾き・受け・攻守の入れ替わり・決め手。**`Hit` で当てれば自動で掛かる**ので、普通の術や打撃は何もしなくてよい。

| やりたいこと | 書き方 |
|---|---|
| 乱れを読む（両サイド） | `Midare.ratio(e)` 0..1、`Midare.broken(e)`、`Midare.warning(e)`（受けられない攻めの予告） |
| 乱れを足す / 静める（サーバー） | `Midare.add(who, 20F, by)`（満ちれば構え崩れ、true）/ `Midare.clear(who)` |
| NPC に構えさせる | `Guard.set(npc, true)`。押した直後の 4tick（対人 3）は弾き、その後は受け |
| 受けさせない・弾かせない | `Hit.unblockable()`。受けだけを貫くなら `guardBreak(-1F)` |
| 弾かれない術 | B級以上の術は自動で「受けて減らす」だけになる |

### 決め手 `Kimete`

崩れた相手（`Midare.broken`、胸に朱の円相）へ攻撃を押すと、踏み込んで**二人ひと組の動き**が始まる。攻め手は終わるまで傷つかない。

- 選び方: 宙から（受け手より高い・落ちている）→ 背後から → 得物の種類（刀 `nuki` `tsuki` / 短刀 `futokoro` `kakeagari` / 重い得物 `nagitate` `oomawashi` / 素手 `souda` `seoi`）で二つを交互。背後 `kage` `uranage`、宙 `amaotoshi` `kakato`。人型でない・小さすぎる・大きすぎる相手は `tobi` `tobigeri`（跳んで打つ）。
- **人型の敵を足したら**、種を entity_type タグ `ninkai:kimete_humanoid` へ入れる（身の丈 0.8〜2.2 の間で、骨が人と同じで、`NkAnim.play` のクリップが掛かる物）。入れなければ「跳んで打つ」になる。
- **ボスは** `Boss.Phased` を実装すると、決め手で `breakPhase(by)` が呼ばれる（段が進んだら true。false と、実装していないボス・大物は最大体力の 40 % まで）。人へは 14、その他は倒し切る。
- `Kimete.running(who)`（攻めている）、`Kimete.inside(e)`（どちらかで参加中。AI・術・移動を止める所で見る）、`Kimete.start(level, who, foe, KimePair.get("seoi"))`（演出で名指しして始める）。
- 動きは `tools/nk/content/kimete.py` の `Pair`（位置・姿勢・構図・当たりの印・視線を一つに書く）。`python3 tools/nk/pair.py out.png nuki` で二人並べて見て、`python3 tools/nk/build_clips.py kimete` で書き出す。

### 斬り結び `Kiri` と鍔迫り合い `Tsuba`

- **同じ瞬間（3 tick 以内。人どうしは双方の通信の遅れに応じて 2〜4）に互いの一打が届く**と、どちらも傷つかず滑って離れる。`Melee` の打撃と `ExchangeBrain` の `NORMAL` の一打に自動で掛かる。自前の一撃に掛けるなら、当てる直前に `if (Kiri.meet(who, foe)) return;`。
- 続けて三合目は大きく離れて数え直し。二合目に二人とも打ち続けていれば鍔迫り合い（敵は中忍以上、4 回に 3 回）: 円相がすぼまりきる拍（14・24・32 tick）に攻撃を押す。ずれ 2 tick まで 2 点、4 まで 1 点、一拍に一押しだけ。36 tick で必ず終わり、10 秒は起きない。傷つく・離れると勝ち負けなしで解ける。
- `Tsuba.locked(e)` の間は動けない。拍の判定はサーバーで、サーバーが測った往復の遅れを差し引く。

### 受けられない攻めへの返し

突きを弾く=得物を踏みつける（`mikiri`）、払いを跳ぶ=肩を踏んで離れる（`fumidai`）、掴みを瞬身で抜ける=墨の影を抱かせる（`utsusemi`）。どれも乱れ 34 と、1 秒あまりの隙。

### 間で打ち、弾いてくる敵 `ExchangeBrain`

AI に足すだけなら `goalSelector.addGoal(1, new ExchangeGoal(mob, Rank.CHUUNIN, () -> 打ち合ってよいか))`。得物を持ち、相手が 3.6 ブロック以内に来たら打ち合い、離れたら元の AI に返す（素手の敵にも使うなら `ExchangeGoal` を継ぐ）。
自前の AI から使うなら:

```java
ExchangeBrain brain = ExchangeBrain.of(this, Rank.JOUNIN);
brain.tick(target);                       // 間合いにいる間、毎tick。向き・踏み込み・打ち・弾きを全部やる
if (brain.phase() == Phase.WATCH) { … }   // 息を計っている間だけ、術や間合い取りを挟む
brain.leave();                            // 離れた・術を使う・逃げる
brain.begin(MY_PATTERN, 0);               // 見せ場で型を指定して打たせる
```

- **腕前 `Rank`**: `GENIN`（弾く割合 28 %）`CHUUNIN`（58 %）`JOUNIN`（82 %）`BOSS`（88 %）。2〜4 回弾いた後は必ず強い弾きで攻めに転じる。続けて `endure()` 発（5 / 3 / 2）まともに食らうと、のけぞりから立て直して弾く。`Rank.BOSS.with(型…)` で攻めの型、`.pace(0.85F)` で速さを替える。
- **型 `Pattern`**: 当たりの間隔（tick）で書く。最後の一打は溜める。`Pattern.of("名", Beat.of("uchi_kesa", 10, Quarter.LEFT_UP, .4), …)`。`Quarter` は**受ける人から見て**どこへ来るか。一打の動きは `nk_anims/player/uchi_*`（`tools/nk/content/clips_hajiki.py`。`hit` イベントを当たりに合わせて速さが変わる）: kesa gyaku nagi ura tame tsuki ashi tsukami。
- **受けられない攻め** `Beat.Kind`: `THRUST` 弾くだけ / `SWEEP` 跳ぶ / `GRAB` 瞬身。朱の輪・太鼓・頭上の一字は自動。間隔は 14tick 以上あけること。
- **人型でない体**は `ExchangeBrain.Body` を実装して姿勢を自分で作る（手本: `Mokujin` と `client.combat.clash.MokujinRenderer`）。
- バニラの人型の敵にも `NkAnim.play` のクリップが掛かる（`VanillaMobs`）。得物を持つヴィンディケーター・ウィザースケルトン・ピグリンブルート・ゾンビは、忍モードの相手とだけ弾き合う（`combat-common.toml` の `clash.vanillaExchange`）。
- 撮影と確認: `call dev.kiso.ninkai.dev.clash.ClashDebug#auto on|deflect|attack|kiri|off`（自動で弾き、打つ。`kiri` は相手と同時に打って斬り結び、競り合いの拍を押す）、`#kimete seoi`（近くの相手へ決め手）、`#kime nuki 12`（相手が崩れて 12 tick 後に決め手。映像の通し撮り用）、`#pattern samidare`、`#midare foe 90`、`#grade 0..2`。

## 刀の構え・受け流し・居合（`combat/melee/Kamae` `Iai`、`combat/clash/Nagashi`）

| やりたいこと | 書き方 |
|---|---|
| 今の構え | `CombatState.kamae(e)`（両サイド）。効いている構え（納刀中の中段は居合腰）は `Kamae.now(e, MeleeStyles.of(e))` |
| 構えを替える（サーバー、NPCも） | `Kamae.set(e, Kamae.JOUDAN)`。得物が構えを持たなければ `false` |
| 得物に構えを持たせる | `MeleeStyle.of(…).form(Kamae.WAKI, Form.of(連撃…).with(返し, 待てるtick).charged(溜め).moves(ほかの技))`。`like` で写した型は構えも継ぐ。納められない刃は `bareBlade()` |
| 受けの姿 | 構えごとの `guard_ken_c/j/w/i`、受けた瞬間は来た側ごとの `uke_ken_ru/lu/rd/ld`（`Clash.block`） |
| 受け流し | 受けている間に横へ動いていれば `Guard` が自動で `Nagashi.turn`。NPCが見せる時は `Nagashi.flow(level, who, foe, 相手への向き, +1/-1)` |
| 返し | 受け・弾き・受け流しの直後 `Nagashi.ready(who, 0)` が窓を開き、次の一太刀が `Form.riposte` になる |
| 居合 | 居合腰の溜めは `Iai`。24 tick で輪が閉じ、以後 20 tick ごと。鯉口の音の −2〜+4 tick で離すと澄んだ一太刀（`MeleeSwing.data == Iai.CLEAR`、傷と止めが増す） |

撮影の道具（開発時）: `call dev.kiso.ninkai.dev.move.DashStage#play 0:z!2 20:m0!2`（キーとマウスを tick どおり）、`#kamae 0..3`、`#blow 12 26`（近い相手に打たせる）。
