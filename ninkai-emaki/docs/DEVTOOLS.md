# 開発ツール

## 作業場所
- 本体: `/home/user/my-3d-game/ninkai-emaki`（統合担当だけが触る）。各担当は自分専用の **git worktree** で作業する。以下のコマンドは自分の worktree の `ninkai-emaki/` で実行する。
- `/home/user/my-3d-game/ninkai-emaki/build/moddev` は全員が共有する Minecraft 本体。消さない・書かない。
- 一時ファイルは `/tmp/claude-0/s/128759034667/scratchpad/work/<担当名>/`。リポジトリに途中生成物や撮影画像を入れない。
- Minecraft と NeoForge の逆コンパイル済みソース（検索用・コピー禁止）: `/tmp/claude-0/s/128759034667/scratchpad/src`

## ビルド
```bash
tools/dev/build.sh                 # 全体（約15〜30秒）
tools/dev/build.sh --res           # リソースだけ更新（テクスチャ/JSON/音）
tools/dev/build.sh --check 源パス…  # 指定した .java だけ型検査（速い）
```
Gradle は使わない（統合担当だけが使う）。CPUは4つを全員で分け合う。1分以上フルに回す Python 処理は `tools/dev/heavy.sh python3 …` で順番待ちさせる。

## 実機で動かして撮る
```bash
tools/dev/run.sh 台本.txt 出力先 [--size 1280x720] [--timeout 240] [--lang ja_jp] [--rd 6] [--fps 20]
tools/dev/sheet.py -o sheet.png --cols 4 --width 480 [--crop x,y,w,h] 出力先/*.png   # 1枚にまとめて Read で見る
```
仮想画面＋ソフトウェア描画で本物のクライアントを起動する（起動約20秒、全員で同時2つまで・自動で順番待ち）。画像は必ず **Read で開いて自分の目で確認** する。`run.sh` は最後に自MODのエラーと警告をまとめて出す。

台本は1行1命令、`#` はコメント。
```
world flat                      # flat|normal|large  seed= structures= mobs= gamemode= difficulty= feedback=
cmd time set 6000
cmd tick rate 5                 # 世界を遅くする。1tick に何枚も描けるので、速い動きの撮影と burst に必須
view back                       # first | back | front
cam orbit 4 30 10 1.0           # 距離 方位(0=正面,90=右手側,180=背後) 俯角 [注視点の高さ] [world]
cam at x y z yaw pitch | cam look x y z tx ty tz（~可） | cam off
hud off                         # HUDを消す（on で戻す）
key tap key.ninkai.mode         # tap | down | up | hold <tick>  … KeyMapping の名前
raw 71                          # 画面(Screen)へ GLFW キーコード / type 文字列 / click x y [btn] / scroll x y d
look <yaw> <pitch>
wait 20                         # tick
shot 名前                       # 1枚（撮り終わるまで台本は待つ）
burst 名前 12 2                 # 12枚を2tickおき（裏で進む。直後に wait 24 を足す）
record start 名前 [fps] / record stop
call dev.kiso.ninkai.xxx.Debug#method 引数…   # クライアント側の public static メソッドを呼ぶ
expect screen クラス名 / expect noscreen / log 文 / fps / pos / reload / screen inventory|chat|pause / loop n … endloop
quit
```
コツ: 1回の起動で何十枚も撮る（起動枠は全員で取り合う）。試行中は `--size 960x540`、仕上げの確認だけ 1280x720 にすると速い。描画は既定で20fpsに抑えてある（1秒20tickなので足りる。`record` で滑らかに撮る時だけ `--fps 60`）。昼(6000)と夜(18000)の両方を見る。暗い所では `cmd effect give @s night_vision` を使わない（実際の見え方を確かめる）。平地の地面は y=-60。

## コミット
自分のブランチ（`wt/<担当名>`）へこまめにコミットする。push はしない。メッセージは日本語で、末尾に次の2行を付ける。モデル名など他の識別子は書かない。
```
Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_014taNjg1rh55N4eyQR5x6ih
```
