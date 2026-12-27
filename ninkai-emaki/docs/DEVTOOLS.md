# 開発ツール

## 作業場所
- 本体のチェックアウトは統合担当だけが触る。各担当は自分専用の **git worktree** で作業し、以下のコマンドは自分の worktree の `ninkai-emaki/` で実行する。
- Minecraft 本体の jar などは、本体側の `ninkai-emaki/build/moddev` を全員が共有する（場所は `tools/dev/env.sh` が自分で見つける）。消さない・書かない。
- 一時ファイルや撮影画像はリポジトリの外に置く。
- Minecraft と NeoForge のソースは検索用に読むだけ。リポジトリへは写さない。

## ビルド
```bash
tools/dev/build.sh                 # 全体（約7秒。常駐コンパイラを全員で使い回す。最初の1回だけ遅い）
tools/dev/build.sh --res           # リソースだけ更新（テクスチャ/JSON/音）
tools/dev/build.sh --check 源パス…  # 指定した .java だけ型検査（速い）
```
実機（`run.sh`・`jutsu_sheet.py`）は**起動を命じた時点のビルドを写し取って**使う。命じた後は、順番待ちや撮影の間でも `build.sh` を回してよい。

**撮影は4分で一度戻る。** 順番待ちや撮影が長引くと `[待ち] まだ終わらない` と出て終了コード75で戻る。**同じコマンドをもう一度実行すれば、並び直さずに続きを待てる。** 待つ間は手を止めず、次の術の設計・音・絵を進める（ビルドし直してから同じコマンドを実行すれば、新しい中身で撮る）。`sleep` で長く待たない。
常駐コンパイラ(`tools/dev/javacd`)は自動で起動し、30分使われなければ終わる。様子がおかしい時は `NK_JAVACD=0 tools/dev/build.sh` で普通の javac を使う。
Gradle は使わない（統合担当だけが使う）。CPUは4つを全員で分け合う。1分以上フルに回す Python 処理は `tools/dev/heavy.sh python3 …` で順番待ちさせる。

## 実機で動かして撮る
```bash
tools/dev/run.sh 台本.txt 出力先 [--size 1280x720] [--timeout 240] [--lang ja_jp] [--rd 6] [--fps 20]
tools/dev/sheet.py -o sheet.png --cols 4 --width 480 [--crop x,y,w,h] 出力先/*.png   # 1枚にまとめて Read で見る
```
仮想画面＋ソフトウェア描画で本物のクライアントを起動する（起動約20秒、全員で同時2つまで・自動で順番待ち）。画像は必ず **Read で開いて自分の目で確認** する。`run.sh` は最後に自MODのエラーと警告をまとめて出す。

台本は1行1命令、`#` はコメント。
```
world flat                      # flat|normal|large|shinobi(忍びの国)  seed= structures= mobs= gamemode= difficulty= feedback=
cmd time set 6000
cmd tick rate 5                 # 世界を遅くする。1tick に何枚も描けるので、速い動きの撮影と burst に必須
view back                       # first | back | front
cam orbit 4 30 10 1.0           # 距離 方位(0=正面,90=右手側,180=背後) 俯角 [注視点の高さ] [world]
cam at x y z yaw pitch | cam look x y z tx ty tz（~可） | cam off
hud off                         # HUDを消す（on で戻す）。一人称の手と武器も消えるので、一人称は hud hand
key tap key.ninkai.mode         # tap | down | up | hold <tick>  … KeyMapping の名前
raw 71                          # 画面(Screen)へ GLFW キーコード / type 文字列 / click x y [btn] / scroll x y d
look <yaw> <pitch>
wait 20                         # tick
world server                    # run.sh --server の専用サーバーへつなぐ（1行目に書く）。console 命令 / send 命令(本人の権限で) / rejoin
shot 名前                       # 1枚（撮り終わるまで台本は待つ）
burst 名前 12 2                 # 12枚を2tickおき（裏で進む。直後に wait 24 を足す）
record start 名前 [fps] / record stop
film start 名前 [fps] [crf] [3,8,20…] / film stop   # コマ落ちのない動画。最後に番号を並べると、そのコマだけを描いて時計を進める（8倍ほど速い。jutsu_sheet.py はこれを使う）
fast 40                         # 描かずに40tick早送り。撮影の合間の待ちは wait ではなくこれを使う
call dev.kiso.ninkai.xxx.Debug#method 引数…   # クライアント側の public static メソッドを呼ぶ
expect screen クラス名 / expect noscreen / log 文 / fps / pos / reload / screen inventory|chat|pause / loop n … endloop
quit
```
コツ: 1回の起動で何十枚も撮る（起動枠は全員で取り合う）。試行中は `--size 960x540`、仕上げの確認だけ 1280x720 にすると速い。描画は既定で20fpsに抑えてある（1秒20tickなので足りる。`record` で滑らかに撮る時だけ `--fps 60`）。昼(6000)と夜(18000)の両方を見る。暗い所では `cmd effect give @s night_vision` を使わない（実際の見え方を確かめる）。平地の地面は y=-60。

## 動きを実機なしで見る・調べる
```bash
python3 tools/nk/film.py out.mp4 idle_ninja@20 combo_1@9 combo_2@10 combo_3 idle_ninja@30   # 60fps の動画（3tick で溶け合う）
python3 tools/nk/film.py out.png combo_1@9 combo_2@10 --yaws 30,100                         # 1/12秒おきの一覧（手本の一覧と同じ間隔）
python3 tools/nk/smooth.py combo_1 'sword_*'            # 引っかかり・足の滑り・止まり・速すぎを挙げる（MOTION.md 2-2）
python3 tools/nk/smooth.py --chain combo_1@9 combo_2    # つなぎ目も調べる
```
書き方は `名前[@流すtick][*速さ][!左右反転]`。`--live tai` を付けると、書き出す前の `clips_tai.py` をそのまま使う。`--sword` で刀、`--slow 4` で 1/4 の速さ。
登録するクリップは `smooth.py` が「よし」になるまで直す。体の物理の層（骨盤のばね・被弾・足の接地）は実機だけで掛かる。
台本から本物のキー入力を tick 単位で並べる: `call dev.kiso.ninkai.dev.move.DashStage#play 0:w+ 10:q!1 40:w-`（`+` 押す、`-` 離す、`!n` を n tick だけ押す）。瞬身・跳躍・滑り込みのつなぎを毎回同じ間で撮れる。広場は `#field x z`、階段は `#steps x z`。

台本から体の物理を確かめる: `call dev.kiso.ninkai.client.anim.body.BodyDebug#hit 90 0.75 0.8`（右から・胸へ・強めに押す。角度 0=正面 90=右 180=背後、高さ 0=足 1=頭、強さ 0.3〜1）、`#bench`（1人1こまの時間を記録に書く）、`#launch 0 1.1 0.35`（一番近い敵を強く飛ばす。角度・横・上）。
体のクリップと物理を付けた敵の見本は `NK_JVM=-Dninkai.model.samples=true tools/dev/run.sh …` で、ハスクの代わりに出る（`sample/nobushi`）。
打撃や術の側から体を押したい時は、クライアントで `BodyState.hit(相手, 押す向き, 高さ, 強さ)` を呼ぶ。ふつうの傷は自動で届くので要らない。

- **二人ひと組の動き**（決め手・斬り結び）: `python3 tools/nk/pair.py out.png seoi`（`--yaws 90,30 --every 2`、`out.mp4 --slow 2`）。位置合わせと体のめり込みを、書き出す前に見る。

- **身のこなしの修行場**: `call dev.kiso.ninkai.dev.move.ParkourStage#build`（平らな世界に建てる）→ `#auto [log]` で大跳びから受け身まで約21秒を一筆書きで走る → `#stop`。移動・カメラ・布を直したら、これを1回撮って流れが止まらないかを見る。

## 配布前の点検
```bash
python3 tools/dev/check_assets.py    # 名前・モデル・画像・レシピ・戦利品の抜け（1秒）
```
台本からは `call dev.kiso.ninkai.dev.BetaCheck#registry|recipes|chests 300|drops 300|castAll 場面 50 none|leftovers|compare …`。

## コミット
自分のブランチへこまめにコミットする。push は統合担当だけが行う。メッセージは日本語。
