#!/bin/bash
# 統合: 各担当の枝を wt/integ へ合流→ビルド→点検
S=/tmp/claude-0/s/128759034667/scratchpad; cd $S/wt/integ || exit 1
MSG_TAIL=$'\n\nCo-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>\nClaude-Session: https://claude.ai/code/session_014taNjg1rh55N4eyQR5x6ih'
[ -n "$(git status --porcelain)" ] && { git add -A; git commit -qm "統合: 手直し$MSG_TAIL"; }
# 使い方: merge.sh <行数> <列...>  仕上がった列だけを名指しで合流させる
N=${1:-15}; shift; [ $# = 0 ] && { echo 'merge.sh <行数> <列...>'; exit 1; }
for l in "$@"; do b=wt/p-$l
  [ "$(git rev-list --count wt/integ..$b)" = 0 ] && continue
  if ! git merge --no-edit -q $b >/dev/null 2>$S/t/merge.err; then
    F=$(git diff --name-only --diff-filter=U)
    # 自動生成物は担当側を採る。それ以外は手で直す
    BAD=$(echo "$F" | grep -v -E 'src/main/sounds/|sounds_[a-z0-9]+\.json$')
    if [ -n "$BAD" ]; then echo "CONFLICT $b: $BAD"; git merge --abort; continue; fi
    echo "$F" | while read f; do git checkout --theirs -- "$f"; git add -- "$f"; done
    git commit -qm "Merge branch '$b' into wt/integ$MSG_TAIL"; echo "generated files resolved: $b"
  fi
  echo "merged $b"
done
cd ninkai-emaki && tools/dev/build.sh | tail -8; git add -A . ; git diff --cached --quiet || git commit -qm "術の一覧を作り直す$MSG_TAIL"; python3 tools/dev/lint.py | cut -c1-170 | tail -$N
git log --oneline -1
