#!/usr/bin/env bash
# Stage 2 grid runner: 3 arms x 3 seeds x 2 questions x 2 model sizes = 36 runs.
# Orchestration only: no model or financial logic. NOT APPROVED TO RUN; Stage 2 waits for
# Stage 1 measurements and a frozen protocol. Use DRY_RUN=1 to list the grid.
#
# One GPU per run. WORKERS independent workers each take every WORKERS-th job from the
# ordered list, so the same script runs on one 8-GPU node (WORKERS=8, GPU ids 0..7) or on
# eight single-GPU instances (run it on each with WORKER_INDEX=i, WORKERS=8, GPU=0).
# A finished run (result.json present) is skipped, so a stopped job resumes safely.
#
# Usage:
#   DRY_RUN=1 bash grid.sh DATA OUT
#   WORKERS=8 bash grid.sh DATA OUT                       # one node, GPUs 0..7
#   WORKERS=8 WORKER_INDEX=3 GPU=0 bash grid.sh DATA OUT  # one of eight instances
#   STEPS=... LR=... must come from the frozen protocol; they have no defaults here.
set -uo pipefail
DATA="${1:?data dir}"
OUT="${2:?output dir}"
SMALL="${SMALL:?model id for the small size (from the frozen protocol)}"
LARGE="${LARGE:?model id for the large size (from the frozen protocol)}"
SEEDS="${SEEDS:-1 2 3}"
WORKERS="${WORKERS:-1}"
HERE="$(cd "$(dirname "$0")" && pwd)"

if [ -z "${DRY_RUN:-}" ]; then
  : "${STEPS:?STEPS from the frozen protocol}"
  : "${LR:?LR from the frozen protocol}"
  : "${EXTRA_SMALL:=}"     # e.g. "--batch 16"
  : "${EXTRA_LARGE:=--batch 8 --gradCheckpoint}"
fi

jobs=()
for size in small large; do
  [ "$size" = small ] && model="$SMALL" || model="$LARGE"
  for q in q1 q2; do
    for arm in P T N; do
      for seed in $SEEDS; do
        jobs+=("$size|$model|$q|$arm|$seed")
      done
    done
  done
done

if [ -n "${DRY_RUN:-}" ]; then
  i=0
  for j in "${jobs[@]}"; do
    IFS='|' read -r size model q arm seed <<<"$j"
    echo "job=$i worker=$((i % WORKERS)) ${size}_${q}_${arm}_s${seed} model=$model"
    i=$((i + 1))
  done
  echo "total=${#jobs[@]}"
  exit 0
fi

mkdir -p "$OUT"
rc=0
run_one() {  # index, gpu
  local idx="$1" gpu="$2"
  IFS='|' read -r size model q arm seed <<<"${jobs[$idx]}"
  local name="${size}_${q}_${arm}_s${seed}"
  if [ -f "$OUT/$name/result.json" ]; then echo "skip $name (done)"; return 0; fi
  local extra="$EXTRA_SMALL"; [ "$size" = large ] && extra="$EXTRA_LARGE"
  rm -rf "$OUT/$name"
  echo "start $name gpu=$gpu $(date -u +%FT%TZ)" | tee -a "$OUT/grid_status.txt"
  # shellcheck disable=SC2086
  CUDA_VISIBLE_DEVICES="$gpu" python "$HERE/train.py" --data "$DATA" --out "$OUT/$name" \
      --q "$q" --arm "$arm" --model "$model" --seed "$seed" --maxSteps "$STEPS" --lr "$LR" \
      --evalRows "${EVAL_ROWS:-0}" $extra > "$OUT/$name.log" 2>&1
  local r=$?
  echo "end $name rc=$r $(date -u +%FT%TZ)" | tee -a "$OUT/grid_status.txt"
  [ $r -eq 0 ] || rc=1
}

if [ -n "${WORKER_INDEX:-}" ]; then   # one worker of many instances
  for ((i = WORKER_INDEX; i < ${#jobs[@]}; i += WORKERS)); do run_one "$i" "${GPU:-0}"; done
  exit $rc
fi
for ((w = 0; w < WORKERS; w++)); do   # one node, one process per GPU
  ( for ((i = w; i < ${#jobs[@]}; i += WORKERS)); do run_one "$i" "$w"; done ) &
done
wait
exit $rc
