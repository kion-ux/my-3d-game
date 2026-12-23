#!/bin/bash
# 重い計算を順番待ちさせて実行する（全員で同時2本まで、優先度低め）。例: tools/dev/heavy.sh python3 tools/fxart/build.py fire
source "$(dirname "$0")/env.sh"
nk_slot heavy 2
export OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 NUMBA_NUM_THREADS=2
exec nice -n 10 "$@"
