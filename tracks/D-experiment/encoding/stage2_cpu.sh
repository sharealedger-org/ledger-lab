#!/usr/bin/env bash
# Stage 2, CPU only, small model only (18 runs: 2 questions x 3 arms x 3 seeds).
# Orchestration only: no model or financial logic. Resumable (skips runs with result.json).
# Sequential on CPU (each run uses all cores). Target: ~2.5 days with EVAL_ROWS=5000.
#
# Usage:
#   DRY_RUN=1 bash stage2_cpu.sh DATA_DIR OUT_DIR [PYTHON]
#   caffeinate -i bash stage2_cpu.sh ~/enc-data ~/enc-stage2 ~/enc-venv/bin/python
set -uo pipefail
DATA="${1:?data dir with q1.csv q2.csv manifest.json}"
OUT="${2:?output dir}"
PY="${3:-python}"
SMALL="${SMALL:-Qwen/Qwen3-0.6B-Base}"
STEPS_Q1="${STEPS_Q1:-300}"
STEPS_Q2="${STEPS_Q2:-500}"
BATCH="${BATCH:-8}"
LR="${LR:-2e-4}"
EVAL_ROWS="${EVAL_ROWS:-5000}"
SEEDS="${SEEDS:-1 2 3}"
HERE="$(cd "$(dirname "$0")" && pwd)"

jobs=()
for q in q1 q2; do
  for arm in P T N; do
    for seed in $SEEDS; do
      jobs+=("$q|$arm|$seed")
    done
  done
done

if [ -n "${DRY_RUN:-}" ]; then
  i=0
  for j in "${jobs[@]}"; do
    IFS='|' read -r q arm seed <<<"$j"
    [ "$q" = q1 ] && steps="$STEPS_Q1" || steps="$STEPS_Q2"
    echo "job=$i small_${q}_${arm}_s${seed} model=$SMALL steps=$steps batch=$BATCH lr=$LR evalRows=$EVAL_ROWS"
    i=$((i + 1))
  done
  echo "total=${#jobs[@]}"
  exit 0
fi

mkdir -p "$OUT"
rc=0
for j in "${jobs[@]}"; do
  IFS='|' read -r q arm seed <<<"$j"
  [ "$q" = q1 ] && steps="$STEPS_Q1" || steps="$STEPS_Q2"
  name="small_${q}_${arm}_s${seed}"
  if [ -f "$OUT/$name/result.json" ]; then
    echo "skip $name (result exists)"
    continue
  fi
  rm -rf "$OUT/$name"
  echo "== $name $(date -u +%FT%TZ)" | tee -a "$OUT/stage2_status.txt"
  "$PY" "$HERE/train.py" --data "$DATA" --out "$OUT/$name" \
      --q "$q" --arm "$arm" --model "$SMALL" --seed "$seed" \
      --maxSteps "$steps" --batch "$BATCH" --lr "$LR" \
      --evalRows "$EVAL_ROWS" > "$OUT/$name.log" 2>&1
  r=$?
  echo "$name rc=$r $(date -u +%FT%TZ)" | tee -a "$OUT/stage2_status.txt"
  [ $r -eq 0 ] || rc=1
done
echo "STAGE2_CPU_DONE rc=$rc $(date -u +%FT%TZ)" | tee -a "$OUT/stage2_status.txt"
exit $rc
