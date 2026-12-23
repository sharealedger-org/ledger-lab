#!/usr/bin/env bash
# "See Spot Run" test, CPU only (24 runs: 2 models x 2 questions x 2 arms x 3 seeds).
# Compares Pretrained Qwen3-0.6B (internet language prior) vs Blank-slate Qwen3 (zero
# language prior, --noPretrain) on q1 and q3 (both have real agency names + numbers).
# Resumable (skips runs with result.json). Target: ~1.8 days with EVAL_ROWS=4000.
#
# Usage:
#   DRY_RUN=1 bash see_spot_run_cpu.sh DATA_DIR OUT_DIR [PYTHON]
#   caffeinate -i bash see_spot_run_cpu.sh ~/enc-data ~/enc-seespot ~/enc-venv/bin/python
set -uo pipefail
DATA="${1:?data dir with q1.csv q3.csv manifest.json}"
OUT="${2:?output dir}"
PY="${3:-python}"
MODEL="${MODEL:-Qwen/Qwen3-0.6B-Base}"
STEPS_Q1="${STEPS_Q1:-300}"
STEPS_Q3="${STEPS_Q3:-500}"
BATCH="${BATCH:-8}"
LR_PRE="${LR_PRE:-2e-4}"
LR_SCRATCH="${LR_SCRATCH:-5e-4}"
EVAL_ROWS="${EVAL_ROWS:-4000}"
SEEDS="${SEEDS:-1 2 3}"
HERE="$(cd "$(dirname "$0")" && pwd)"

jobs=()
for kind in pretrained scratch; do
  for q in q1 q3; do
    for arm in T P; do
      for seed in $SEEDS; do
        jobs+=("$kind|$q|$arm|$seed")
      done
    done
  done
done

if [ -n "${DRY_RUN:-}" ]; then
  i=0
  for j in "${jobs[@]}"; do
    IFS='|' read -r kind q arm seed <<<"$j"
    [ "$q" = q1 ] && steps="$STEPS_Q1" || steps="$STEPS_Q3"
    [ "$kind" = scratch ] && lr="$LR_SCRATCH" || lr="$LR_PRE"
    echo "job=$i ${kind}_${q}_${arm}_s${seed} steps=$steps lr=$lr evalRows=$EVAL_ROWS"
    i=$((i + 1))
  done
  echo "total=${#jobs[@]}"
  exit 0
fi

mkdir -p "$OUT"
rc=0
for j in "${jobs[@]}"; do
  IFS='|' read -r kind q arm seed <<<"$j"
  [ "$q" = q1 ] && steps="$STEPS_Q1" || steps="$STEPS_Q3"
  if [ "$kind" = scratch ]; then
    lr="$LR_SCRATCH"
    extra="--noPretrain --scratchLayers 4 --scratchHidden 512"
  else
    lr="$LR_PRE"
    extra=""
  fi
  name="${kind}_${q}_${arm}_s${seed}"
  if [ -f "$OUT/$name/result.json" ]; then
    echo "skip $name (result exists)"
    continue
  fi
  rm -rf "$OUT/$name"
  echo "== $name $(date -u +%FT%TZ)" | tee -a "$OUT/status.txt"
  # shellcheck disable=SC2086
  "$PY" "$HERE/train.py" --data "$DATA" --out "$OUT/$name" \
      --q "$q" --arm "$arm" --model "$MODEL" --seed "$seed" \
      --maxSteps "$steps" --batch "$BATCH" --lr "$lr" \
      --evalRows "$EVAL_ROWS" $extra > "$OUT/$name.log" 2>&1
  r=$?
  echo "$name rc=$r $(date -u +%FT%TZ)" | tee -a "$OUT/status.txt"
  [ $r -eq 0 ] || rc=1
done
echo "SEE_SPOT_RUN_DONE rc=$rc $(date -u +%FT%TZ)" | tee -a "$OUT/status.txt"
exit $rc
