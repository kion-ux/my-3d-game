# コア API（忍データ・詠唱・通信・コマンド）

担当パッケージ: `jutsu`（`jutsu.pack` 以外） / `ninja`（`Aim` 以外） / `core` / `net` / `client.core`

| やりたいこと | 使うもの |
|---|---|
| 術を1つ作る | `Jutsu` を継承し、`JutsuContext` の道具で書く |
| NPC・ボスに術を使わせる | `CastManager.begin` / `JutsuAi.Brain` |
| キー入力から術を出す | `client.core.CastControl` |
| HUD に出す情報を読む | `NinjaData` `NinjaStatus` `CastState` `client.core.CastFeedback` |
| 印の音・漢字・アニメを出す | `client.core.CastWatch` |
| 経験値・お金・評判・習得を変える | `NinjaLogic`（サーバー） |
| 装備・効果で術を強くする | `NkAttributes` の属性 / `JutsuStatsEvent` |

---

## 1. 術を作る

```java
public final class GurenOhdama extends Jutsu {
    public GurenOhdama(Properties p) { super(p); }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 from = ctx.mouth();
        Vec3 dir = ctx.aimFrom(from, 32);              // 口から出て照準へ収束する
        ctx.sound("katon.breath", 1F, 1F);
        ctx.every(10, 2, i -> flame(ctx, from, dir, i)); // 2tickおきに10回。術者が死ねば自動で止まる
        ctx.later(20, () -> {
            Vec3 at = ctx.aimGround(32);
            for (LivingEntity e : ctx.enemies(at, 4)) e.hurt(source, ctx.damage(0.5F));
        });
    }
}
// 登録（各 pack）
Jutsu.props(School.KATON, JutsuRank.B, MI, TORA).chakra(40).cooldown(160).charge(30).pose("cast_breath_big").ai(6, 24)
```

**必ず守ること**

1. **`Jutsu` と `JutsuMode` は全員で1個。** 術のフィールドに術者ごとの状態を書かない。詠唱ごとの状態は `ctx.data(Foo.class, Foo::new)`。
   同じ詠唱の execute → channelTick → toggleOff → 追撃 まで同じ物が返る。術装モードでは `CastManager.modeContext(player).data(...)`。
2. `followUp()` と `mode()` はクライアントからも呼ばれる。中でサーバーの物に触らない（触ってよいのは渡したラムダの中だけ）。
3. `channelEnd` / `toggleOff` / `mode.exit` は**どんな終わり方でも必ず1回**呼ばれる（死亡・離脱・次元移動・気絶を含む）。
   締めの一撃を出すなら `if (!ctx.aborted())` で囲む。`exit` では `modeContext(p).aborted()`。
4. ダメージは `ctx.damage()`（等級の基準 × 威力倍率）から作る。多段は `damage(0.2F)` のように割る。
5. 術の中で例外が出ても、その詠唱だけが片付いて記録に残る。サーバーは落ちない。

| 方式 | 呼ばれる順 | クールダウン開始 |
|---|---|---|
| INSTANT / CHARGE | `execute`（`ctx.charge` 0..1） | 発動時 |
| CHANNEL | `channelStart` → 毎tick `channelTick` → `channelEnd` | 終わった時 |
| TOGGLE | `toggleOn` → 毎tick `toggleTick` → `toggleOff` | 切った時 |
| MODE | `execute` → `mode.enter` → 毎tick `mode.tick` → `mode.exit` | 解除した時 |

チャクラは**発動の瞬間**に払う。印の途中で崩されても減らない。

### JutsuContext の道具

- 値: `power` `charge` `tick` `random` `run.manual` `mastery()` `mastered()`（皆伝） `sneaking()` `player()`（NPCなら null）
- 位置: `eye mouth rightHand leftHand hands center forward right look`
- 照準: `aim(距離)` 点 / `aimFrom(起点, 距離)` 向き / `target(距離)` 相手（ロックオン優先、壁越しは選ばない） / `aimGround(距離)` 地面
- 地形: `ground(pos, 上, 下)`（無ければ null） `groundOr` `surface`（水面で止まる）
- 敵味方: `enemies(中心, 半径)` `enemiesInCone(起点, 向き, 距離, 角度)` `allies` `isEnemy`
- 予約: `later(tick, …)` `every(回数, 間隔, i -> …)` … 術者の死亡・離脱で止まる。`detached(遅れ, 間隔, 回数, …)` … 術者が消えても続く（設置した罠など）。どれもワールドを閉じれば消える
- 演出: `sound("katon.breath", 音量, 高さ)` `soundAt` `fx("部品", 位置)` `fxOn("部品")` `anim("名前")`
- 制御:
  - `canCast` の中で `return ctx.fail(Component.translatable("…"))` … 理由つきで断る
  - `ctx.fizzle(理由)` … 出したが成立しなかった。チャクラとクールダウンを戻す
  - `ctx.cooldown(tick)` … 今回だけクールダウンを変える
  - `ctx.endChannel()` `ctx.endToggle()` … 術の側から終える

### 追撃（左クリックで派生）

```java
@Override public FollowUp followUp() {
    return new FollowUp("jutsu.ninkai.doton.suna_tsunami.follow", 10, 60, ctx -> bury(ctx.data(Wave.class).at));
}
```
発動の10tick後から60tick受け付ける。当たった時だけ開きたい時は `ctx.closeFollowUp()` してから `ctx.openFollowUp(0, 60)`。

### 術装モード

```java
@Override public void primary(ServerPlayer p, int slot, boolean pressed) {
    if (!pressed || !CastManager.useAmmo(p)) return;     // 弾が無ければ false
    JutsuContext ctx = CastManager.modeContext(p);
    …
}
```
`CastManager.setAmmo(p, n)` / `CastManager.exitMode(p)`。スロットは範囲外を受け付けないので `slot` はそのまま添字に使える。

---

## 2. NPC・ボス

```java
CastManager.begin(mob, KATON_HIBANA.get());                                           // 印から普通に
CastManager.begin(boss, j, CastOptions.npc().signTicks(3).power(1.5F).charge(0.8F));  // 速く・強く・8割溜め
CastManager.begin(boss, j, CastOptions.npc().noSigns());                              // 印を省く
CastManager.isBusy(mob); CastManager.cancel(mob); CastManager.interrupt(mob);

// 自動で選ばせる（間合い・射線・クールダウン・敵の数を見て、重みつきで選ぶ）
private final JutsuAi.Brain brain = new JutsuAi.Brain(List.of(HIBANA.get(), GOUKA.get()), 40, 90); // 休み 40〜90tick
@Override protected void customServerAiStep() { super.customServerAiStep(); brain.tick(this); }
```

- NPC はチャクラを使わない。クールダウンはある。`ai(min, max)` の間合いを術に書いておくこと（`noAi()` なら選ばれない）。
- 印の姿・漢字・粒子は `CastState` が周囲へ配られるので、何もしなくても見える。後から近づいたプレイヤーにも届く。
- 最大体力の15%以上を一撃で受けると、印・溜めが崩れる。気絶系の効果はどの段階でも止める。

---

## 3. クライアント（入力・HUD・アニメ・音）

```java
// 入力担当
CastControl.setNinjaMode(true);
CastControl.press(id);  CastControl.release();  CastControl.cancel();   // X: 詠唱 → 術装 → 切替 の順に解く
CastControl.manualBegin(); CastControl.manualSign(HandSign.TORA); CastControl.manualEnd(true); // true=発動
CastControl.modeSlot(2); CastControl.modePrimary(true); CastControl.modePrimary(false);
if (CastControl.followUpReady()) CastControl.followUp();
CastControl.allocate(NinjaStat.KI, 1);
```
押した瞬間に自分の `CastState` が動く（予測）。サーバーが断れば自動で戻り、理由が `CastFeedback` に入る。

```java
// HUD担当（毎フレーム読んでよい）
NinjaData d = NinjaData.of(player);        // chakra maxChakra() stamina level exp points learned cooldownLeft(id, gameTime) mon affinity
CastState c = CastState.of(entity);        // phase jutsu signs signIndex() signProgress(partial) charge() manual
NinjaStatus s = NinjaStatus.of(entity);    // ninjaMode toggles mode modeSlot modeAmmo → JutsuModes.byId(s.mode).slots()

CastFeedback.Failure f = CastFeedback.failure();      // 直近の失敗1つだけ。f.text() = 「チャクラが足りない（30 必要 / 10）」 f.age() ミリ秒
CastFeedback.LastCast l = CastFeedback.lastCast();    // 術名の表示。l.title() l.manual() l.age()
CastFeedback.FollowPrompt w = CastFeedback.followPrompt(); // 追撃の受付。w.ready() w.fraction(partial)
CastFeedback.Notice n = CastFeedback.pollNotice();    // 習得・昇格・熟練の知らせ（順番待ちの列）
List<Jutsu> list = CastControl.manualCandidates();    // 手動結印の候補
float cost = JutsuMath.compute(player, jutsu, false).cost; // 補正後の消費。基準値 chakraCost() ではなくこちらを表示する
```

```java
// 音・アニメ・粒子担当（見えている全員ぶん呼ばれる。NPC も）
CastWatch.register(new CastWatch() {
    public void sign(LivingEntity who, CastState st, HandSign sign, int index) { … }
    public void phase(LivingEntity who, CastState st, Phase before, Phase now, Jutsu j, boolean broken) { … }
});
CastFeedback.onFailure(f -> …);  CastFeedback.onCast(l -> …);  CastFeedback.onNotice(n -> …);
```
**コアは音を鳴らさない。** 印の音・失敗音・昇格の音は、音と演出の担当がこの窓口につなぐ。

---

## 4. 忍データ（サーバー）

```java
NinjaLogic.addExp(player, 50);
NinjaLogic.learn(player, jutsu);            // LearnResult: レベル不足・習得済みも返る。巻物はこれを使う
NinjaLogic.grant(player, jutsu, true);      // 条件を見ずに与える
NinjaLogic.addMon(player, 120); if (NinjaLogic.spendMon(player, 300)) …
NinjaLogic.addReputation(player, "homura", 15);
NinjaLogic.firstTime(player, "visit.homura", 100); // 初回だけ経験値100、true を返す
NinjaLogic.spendChakra(who, 10); NinjaLogic.spendStamina(who, 15);   // 移動・体術も必ずこれで払う
```
- フィールドを直接書いたら `NinjaLogic.sync(player)`、`NinjaStatus` なら `syncStatus(entity)`。同じtickの変更は1回にまとまる。
- 勢力id: `homura hayate ikazuchi iwao mio kokujoushuu kikokutou gaichuu gyoushouza`
- 本人の `NinjaStatus.move` は移動エンジンが正本。サーバーからの同期では上書きしない。

### 強化・弱体

```java
// 装備・薬・効果: 普通の属性と同じ（両サイドの表示も自動で合う）
NkAttributes.JUTSU_POWER  SIGN_SPEED  CHAKRA_COST(1=等倍)  MAX_CHAKRA(加算)  CHAKRA_REGEN
// 条件つき: 両サイドで呼ばれる。両サイドで同じ答えになる条件だけを書く
NeoForge.EVENT_BUS.addListener((JutsuStatsEvent e) -> { if (e.jutsu.school() == School.KATON && inNether(e.caster)) e.power *= 1.2F; });
```

### イベント（`core.event`、サーバー）

`JutsuCastEvent.Pre`（取消可・`fail(理由)`） / `Post`（`firstUse()`） / `Interrupt`（取消可＝ひるまない） / `NinjaLevelUpEvent` / `JutsuLearnedEvent` / `NinjaExpEvent`

---

## 5. コマンド（権限2）

`/ninkai` … `learn <id|系統|all>` `forget` `level` `exp` `stat <能力> <値>` `stat reset` `mastery <id> <値>` `chakra <量>` `cooldown reset`
`affinity <系統>` `cast <id> [溜め]` `npc-cast <対象> <id> [溜め]` `interrupt <対象>` `mode exit|ninja_on|ninja_off` `toggles off` `money` `reputation <勢力> <値>` `info`

設定: `config/ninkai/core-common.toml`（威力・消費・回復・クールダウン・印の速さ・中断・手動ボーナス・経験値・上限）

## 6. 開発ハーネスでの確かめ方

`dev.kiso.ninkai.dev.CastDebug`（製品には入らない）

```
cmd ninkai learn all
call dev.kiso.ninkai.dev.CastDebug#overlay on          # 両サイドの状態を画面に重ねる
call dev.kiso.ninkai.dev.CastDebug#lag 200             # 往復200msの遅延を作る
call dev.kiso.ninkai.dev.CastDebug#press katon/hibana  # 名前だけなら ninkai_dev:test/<名前>
wait 20
call dev.kiso.ninkai.dev.CastDebug#expect s.phase=RELEASE last=katon/hibana s.chakra<95   # PASS / FAIL を記録
call dev.kiso.ninkai.dev.CastDebug#logic               # 計算・保存・印の重複などの検査
```
試し撃ち用の術: `ninkai_dev:test/{instant,charge,channel,toggle,mode,follow,signless,fizzle,broken}`
