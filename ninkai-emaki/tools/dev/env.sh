# 開発スクリプト共通設定。source して使う。
NK_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
# Minecraft本体jar等は、メインのチェックアウトで一度だけ `gradle prepareClientRun createClientLaunchScript downloadAssets` して作る
NK_MAIN="$(git -C "$NK_ROOT" worktree list --porcelain 2>/dev/null | sed -n '1s/^worktree //p')"
NK_MODDEV="${NK_MODDEV:-${NK_MAIN:-$NK_ROOT/..}/ninkai-emaki/build/moddev}"
NK_OUT="$NK_ROOT/build/dev"
NK_LOCKS="${NK_LOCKS:-${TMPDIR:-/tmp}/ninkai-locks}"
mkdir -p "$NK_LOCKS" "$NK_OUT"
NK_CP="$(sed -n '2p' "$NK_MODDEV/clientRunClasspath.txt" 2>/dev/null)"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS

# nk_slot <種類> <同時実行数>: 空いている枠を1つ確保（flock）。並んだ順に入る。NK_PRIO（既定5）が1小さいごとに2分半だけ先へ出られる。長く待った組は必ず先になる。
# 確保した番号を NK_SLOT に入れる。スクリプト終了で自動解放。
nk_slot() {
  local kind=$1 n=$2 i p first q="$NK_LOCKS/queue.$1" t
  mkdir -p "$q"; t="6.$(($(date +%s%N) + ${NK_PRIO:-5} * 150000000000)).$$"; : > "$q/$t"
  while true; do
    first=
    for p in $(ls "$q"); do kill -0 "${p##*.}" 2>/dev/null && { first=$p; break; }; rm -f "$q/$p"; done # 持ち主の消えた札は捨てる
    if [ "$first" = "$t" ]; then
      for ((i = 0; i < n; i++)); do
        exec {NK_FD}>"$NK_LOCKS/$kind.$i.lock"
        if flock -n "$NK_FD"; then NK_SLOT=$i; rm -f "$q/$t"; return 0; fi
        exec {NK_FD}>&-
      done
    fi
    sleep 1
  done
}
