#!/bin/bash
# 長い撮影を裏で走らせ、終わるまで待つ。ただし4分たっても終わらなければ一度戻る（終了コード75）。
# 同じコマンドをもう一度実行すれば、列に並び直さずに続きを待てる。run.sh と jutsu_sheet.py が自動で使うので、直接呼ぶことはない。
#   tools/dev/patient.sh <出力先> <コマンド…>
D="$(cd "$(dirname "$0")" && pwd)"; source "$D/env.sh"
mkdir -p "$1"; J="$(realpath "$1").job"; shift; A="$*"
alive() { [ -f "$J.pid" ] && kill -0 "$(cat "$J.pid" 2>/dev/null)" 2>/dev/null; }
end() {
  cat "$J.log"; r=$(cat "$J.rc")
  [ -f "$J.started" ] && [ "$NK_OUT/main/classes" -nt "$J.started" ] && echo "[待ち] この結果は、今のビルドより前（$(date -r "$J.started" +%H:%M)）に撮り始めたもの。新しい中身を見るにはもう一度実行"
  rm -f "$J".*; exit "$r"
}
N=${NK_PATIENCE:-230}
if alive && [ "$(cat "$J.args" 2>/dev/null)" = "$A" ]; then
  [ -f "$J.started" ] || touch "$J.refresh"   # 並んでいる間にビルドし直したなら、撮る直前に新しい中身へ替える
elif [ -f "$J.rc" ] && [ "$(cat "$J.args" 2>/dev/null)" = "$A" ] && [ -f "$J.missed" ]; then
  end                                          # 離れている間に終わっていた
else
  if alive; then
    if [ -f "$J.started" ]; then echo "[待ち] この出力先では前の撮影がまだ動いている。終わってから始める"; while alive && [ $N -gt 0 ]; do sleep 1; N=$((N - 1)); done
      alive && { echo "[待ち] 前の撮影がまだ終わらない。もう一度実行してください"; exit 75; }
    else kill -- "-$(cat "$J.pid")" 2>/dev/null; sleep 0.3; fi
  fi
  rm -f "$J".*; printf '%s' "$A" > "$J.args"
  NK_CHILD=1 NK_JOB="$J" setsid bash -c '"$@" > "$NK_JOB.log" 2>&1; echo $? > "$NK_JOB.rc"' _ "$@" < /dev/null > /dev/null 2>&1 &
  echo $! > "$J.pid"
fi
while [ $N -gt 0 ]; do
  [ -f "$J.rc" ] && end
  alive || { sleep 0.5; [ -f "$J.rc" ] && end; cat "$J.log"; echo "[待ち] 撮影が途中で消えた"; rm -f "$J".*; exit 1; }
  sleep 1; N=$((N - 1))
done
touch "$J.missed"
if [ -f "$J.started" ]; then W="いま撮影中"; else W="順番待ち（自分も入れて $(ls "$NK_LOCKS/queue.client" 2>/dev/null | wc -l) 組が並んでいる）"; fi
echo "[待ち] まだ終わらない: $W。**同じコマンドをもう一度実行すると、並び直さずに続きを待てる。** 先に次の術の設計や音・絵の手直しを進めてもよい（ビルドし直したあとに同じコマンドを実行すれば、新しい中身で撮る）。"
exit 75
