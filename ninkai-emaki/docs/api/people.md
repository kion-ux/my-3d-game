# 人の姿（NpcLook）

里人から敵の大将まで、人はすべて **「見た目のデータ1つ」** で決まる。体つき・肌・顔・髪・衣・道具の部品を、人ごとに貼り合わせて1体のモデルにする。
モデルもテクスチャも、人ごとに作らない。新しい役は JSON を1枚書けば足りる。

| 物 | 場所 |
|---|---|
| 見た目のデータ・役からの組み立て（共通コード） | `entity/look/` … `NpcLook` `NpcLooks` `Slot` `Dressed` |
| 描画 | `client/entity/NpcRenderer`、貼り合わせは `client/entity/look/PeopleModels` |
| 役の決まり | `data/ninkai/ninkai/npc_look/<役>.json` |
| 部品（形と、色を入れる前の絵） | `assets/ninkai/nk_people/`（書き出し物。手で直さない） |
| 部品の元 | `tools/nk/content/people*.py` |

## 1. 新しい人の実体を作る

```java
public final class Satobito extends PathfinderMob implements Dressed {
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Satobito.class, NpcLook.SERIALIZER);

    protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(LOOK, NpcLook.EMPTY); }
    public NpcLook npcLook() { return entityData.get(LOOK); }

    public SpawnGroupData finalizeSpawn(…) {
        entityData.set(LOOK, NpcLooks.compose("satobito", "mio", random.nextLong()));   // 役・里（null 可）・種。サーバーだけで呼ぶ
        return super.finalizeSpawn(…);
    }
    // 背丈と体つきに合う当たり判定
    public void onSyncedDataUpdated(EntityDataAccessor<?> k) { super.onSyncedDataUpdated(k); if (LOOK.equals(k)) refreshDimensions(); }
    protected EntityDimensions getDefaultDimensions(Pose p) { return p == Pose.STANDING ? npcLook().dimensions() : super.getDefaultDimensions(p); }
    // 保存は NpcLook.CODEC（見本は entity/look/LookSample.java）
}
// クライアント
e.registerEntityRenderer(NkEntities.SATOBITO.get(), NpcRenderer::new);
```

- 同じ役・里・種なら必ず同じ人になる。保存するのは種ではなく **出来た `NpcLook`**（後で決まりを直しても、名前を覚えた里人の顔が変わらない）。
- `npcLook().who`（man woman old_man old_woman boy girl）で名前・声・口調を選ぶ。
- 役ごとの違いは `NpcRenderer` を継いで上書きする: `look`（戦いの構え SHINOBI / HEI / SHIKABANE）、`mood`（顔）、`guarding`（構えるか。既定は `Mob.isAggressive()`）、`guardClip`（構え。持ち物で変わる）、`idleClip`（ふだんの立ち姿）、`runClip`。
- ふだんの立ち姿は、年・性別・服・荷物を見て人ごとに1つ決まる（`NpcRenderer.rest`、クリップは `clips_hito.py`）。息もずれる。
  `hito_tatsu`（腕を下ろす）`hito_kasane`（帯の前で手を重ねる・会釈）`hito_tamoto`（両手を袖へ入れて合わせる。長い袖だけ）`hito_futokoro`（懐手。長い袖だけ）`hito_obite`（帯に手を掛ける）`hito_ushirode`（後ろで手を組む）`hito_kakae`（背へ回した手で腕をつかむ。子どもと若い人）`hito_koshite`（腰に手）`idle_ninja_yasumi`。
  新しい姿は `_te('r', 腕の先, 肘の向き, 肩の寄せ, 手を引き込む長さ)` で手の置き場所を書けば、角度は勝手に決まる。
- 足元の影は体つきと背丈に合わせた幅で、濃さはバニラの半分ほど（`getShadowRadius` / `shadowStrength`）。
- 顔は自動で変わる。まばたき、`Mob.isAggressive()` の間は怒り、被弾で痛み、眠りと死で閉眼。
- 剣（`#minecraft:swords`）を手に持つ間、腰や背の刀の柄（骨 `sword_hilt`）は消え、鞘だけ残る。
- 骨の目印: `mouth` `eye_r` `eye_l`（術の吐き口・目の光）。ほかの骨は FORMATS §2。
- 得物は普通に手に持たせる（`item_r` / `item_l`）。

### 名のある人を手で決める
```java
NpcLook osa = NpcLook.builder().build(Build.SLIM).who(Who.WOMAN).height(1.02F)
    .color(Slot.CLOTH, 0xA8321F).pattern(Slot.HAORI, "uroko", 0xB23A28)
    .eye("glam").brow("arch").mouth("smirk").mark("paint_lid")
    .part("hair/halfup", "top/robe", "bottom/hakama", "obi/sash", "outer/haori", "feet/shiro").make();
NpcLook wounded = osa.toBuilder().remove("outer/").part("mask/bandage").make();
```
JSON でも書ける: 候補を1つずつにするだけ（`satoosa_homura.json`）。

## 2. 役の決まり（npc_look）

```json
{
  "include": ["_adult"],
  "height": [1.0, 1.06],
  "colors": { "cloth": ["$v_cloth"], "cord": ["@accent"], "plate": ["6A7280", "7A8490*2"] },
  "patterns": { "cloth": ["none*3", "kikko", "uroko:C23A2C", "seigaiha:@accent"] },
  "parts": [
    ["top/shinobi*3", "under/mesh+top/sleeveless"],
    ["none*2", "neck/scarf"]
  ],
  "face": { "eye": ["keen", "cool"], "place": ["0,0*3", "1,0", "0,-1"], "marks": [["none*5", "scar_cheek"], ["none", "stubble"]] }
}
```
- 配列は **候補**。`*数` は出やすさ、`none` は「無し」、`$束` は `_sets.json` の束、`a+b` は一緒に着ける組。
- `parts` は行ごとに1つ選ぶ。`head/` と `mask/` は最後に選ばれた1つだけが残る。`include` した物の行の **後ろに足される**（`"replace": true` で入れ替え）。colors・patterns・face は同じ名前だけ上書き。
- 色は 16進か `@ほかの枠`。柄は `名前`（共柄）か `名前:色`。
- `variants`: `[{"w": 3, "include": ["_man", "wear_farmer"]}, …]` から重みで1つ選んで重ねる。`"under": true` ならその下に敷く。
- `build` は slim normal burly giant child。`height` は背丈の幅（giant は 1.3 前後、child は 0.62〜0.76）。`stoop` は腰の曲がり(度)。
- **里の色**は `_sets.json` の `villages.<里>` にある `v_cloth v_cloth2 v_kimono v_haori v_accent v_trim v_obi v_pat v_pat_in v_hitaiate v_head`。役の側は `$v_…` と書けば、里ごとに色も柄も被り物も変わる。
- `<役>_<里>.json` があれば、その里ではそちらを使う（里長 5 人がこれ）。
- 下敷き: `_man _woman _oldman _oldwoman _boy _girl _adult`（体つき・髪・顔）、`wear_farmer wear_craft wear_town_m wear_town_w wear_kid`（服）、`_kokujou _kikoku _gaichu`（勢力の色と人相）。

今ある役: `satobito sato_no_shinobi shishou satoosa(_里) shounin tabi_no_shinobi` / `kokujou_{shitappa,jutsushi,kage,gouriki,kumigashira}` / `kikoku_{yatou,kanabou,yumi,taishou}` / `gaichu_{shinja,shikabane,saishi}`。

ゲームを起動せずに見る:
```bash
python3 tools/nk/content/people.py --sheet out.png satobito 24        # 全身を24人（種は最後の引数でずらす）
python3 tools/nk/content/people.py --close out.png kokujou_kage 12    # 顔の寄り
```
（道具とゲームでは乱数が違うので、同じ種でも別人になる。決まりの意味は同じ）

## 3. 部品の一覧

| 種 | 名前 |
|---|---|
| hair | crop spiky wild swept topknot long braids braid bob mohawk elder afro ponytail lowtail twintail bun shaved chonmage mussy sougami halfup hime shimada lowbun undercut tuft okappa tied_long |
| beard | long goatee full mustache |
| under | mesh（網の肌着） cloth juban sarashi |
| top | shinobi kosode sleeveless noragi kimono kinagashi jinbei happi miko robe kesa hadanugi（片肌脱ぎ） |
| bottom | hakama kukuri（裁付） momohiki half skirt |
| obi | cloth front kaku wide bunko rope leather sash |
| outer | haori kamishimo vest vest_light cape cape_ragged kappa mino apron apron_waist tasuki |
| neck | scarf scarf_ragged wrap tenugui fur |
| head | hachimaki hitaiate_〈里〉 hachigane nejiri hokkamuri anesan zukin cowl sohei kasa kasa_deep sando jingasa tengai eboshi kabuto |
| mask | cloth fukumen half kitsune oni mushi kitsune_side eyepatch blind bandage |
| armor | dou dou_iron plate_half kusari sode oosode shell |
| arm / leg | tekkou kote wrap gloves fur ring / kyahan bandage suneate fur |
| feet | tabi shiro waraji geta kegutsu |
| gear | kurowana pouch pouch_back holster scroll scroll_big scroll_belt sword_back sword_waist sword_pair kodachi_back swords_cross oodachi beads backpack basket firewood furoshiki gourd quiver umbrella ofuda kiseru tools chain insect_cage ropes |

目・眉・口・印の名前は `nk_people/faces.json`、柄は `patterns.json`、色の枠は `Slot`。`place` は「目の離れ 0/1, 高さ -1(上)..1(下)」で、眉も一緒に動く（同じ目でも別人に見える）。
黒縄衆の印は `gear/kurowana`（左肩から右腰への朱の太縄）。黒縄衆の新しい役には必ず着せる。

重ねる順（外へ行くほど厚い）: 肌 → under → top → bottom → obi → armor/vest → haori → cape。覆った肌は自動で外れ、笠や頭巾の下の髪も自動で消える。

### 部品を足す
`tools/nk/content/people_{hair,top,armor,gear}.py` に関数を1つ書く。右側だけ作れば左は写る（写さない物は `@solo`）。
```python
@part('outer/dotera', covers=['torso', 'arms'])          # covers: 隠れる肌（torso arms hands legs feet） drop=['hair_*']: 消す骨
def x_dotera(k):
    k.m['chest'].box((-4, 18, -2), (4, 24, 2), cloth('c.haori', fold=.6), inflate=.85, name='dotera')
```
- 色は必ず `c.枠名`（`c.cloth` など）。ほかの色は人が変わっても同じ固定色になる。柄が入るのは cloth cloth2 obi inner accent haori。
- 揺れ物は `m.bone(名, 親, 支点, dyn='cloth')` / `m.chain(…)`。体の当たりは自動で付く。
- 書き出し: `python3 tools/nk/content/people.py outer/dotera`、続けて `tools/dev/build.sh`。

## 4. プレイヤーの防具として着せる

体を描かない見た目（`WEAR`）を作り、`NkWearables` へ渡す。NPC と同じ部品・同じ色の仕組みがそのまま使える。
```java
private static final NpcLook[] SHINOBI = new NpcLook[2];   // 毎フレーム作らず、覚えておく
NkWearables.provide((e, out) -> {
    if (!e.getItemBySlot(EquipmentSlot.CHEST).is(NkItems.SHINOBI_TOP.get())) return;
    boolean slim = PeopleModels.slim(e);
    int i = slim ? 1 : 0;
    if (SHINOBI[i] == null) SHINOBI[i] = PeopleModels.garment(slim).color(Slot.CLOTH, 0x24386A).part("top/shinobi", "obi/cloth", "arm/tekkou").make();
    out.add(PeopleModels.wear(SHINOBI[i]));
});
```
- 染色は `color(…)` を変えた別の `NpcLook` になる（姿は 45 秒使われないと捨てられるので、色が何通りあってもよい）。
- **一人称の腕には、まだ袖も籠手も出ない**（`PlayerPoser` が一人称で描くのは素の腕とバニラの防具だけ）。三人称では出る。
- 部位ごとに分ける時は、頭・胴・脚・足で別々の `NpcLook` にする。
- NPC に防具を着せる時は、実体の `NpcLook` に部品を足すほうが軽い（描く回数が増えない）。

## 5. 仕組みと重さ

- 部品の絵は「明るさ・色の番号・柄の座標・織り目」で描いてあり、人を組む時に色が入る。1色から影と明を作る計算は `tools/nk/paint.py` の `shades` と同じ（`Shades.java`）。
- 初めて見る姿は裏のスレッドで組む（数ミリ秒。その間の数フレームは映らない）。32人で 1024×1536 の絵を1枚分け合う。
- 同期は見た目が変わった時だけ、1人 100〜130 バイト。
- 遠くでは小さな部品と揺れ骨が自動で省かれる（`docs/api/model.md`）。

確かめ: `NK_JVM=-Dninkai.look.samples=true tools/dev/run.sh …` で見本の人が使える。
```
cmd summon ninkai:look_sample ~ ~ ~ {NoAI:1b,Role:"satobito",Village:"mio",Seed:12L}
call dev.kiso.ninkai.client.entity.look.LookDebug#mood angry     # normal blink angry hurt off
call dev.kiso.ninkai.client.entity.look.LookDebug#start          # …wait… のあと #bench で 1人あたりの時間を記録へ
```
