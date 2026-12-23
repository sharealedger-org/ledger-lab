#!/usr/bin/env bash
# Stage 1, CPU only, small model only. For the owner's Intel Mac while no GPU is available.
# Orchestration only. Measures whether each arm learns (validation only; test split NOT scored).
# Resumable: a run whose result.json exists is skipped. Sequential: each run uses all cores.
# Not the experiment. Batch, steps and eval rows are measurement settings, not frozen protocol values.
#
# Usage: caffeinate -i bash stage1_cpu.sh DATA_DIR OUT_DIR [PYTHON]
#   STEPS=300 BATCH=8 EVALROWS=1000 SMALL=Qwen/Qwen3-0.6B-Base
set -uo pipefail
DATA="${1:?data dir with q1.csv q2.csv manifest.json}"
OUT="${2:?output dir}"
PY="${3:-python}"
STEPS="${STEPS:-300}"
BATCH="${BATCH:-8}"
EVALROWS="${EVALROWS:-1000}"
SMALL="${SMALL:-Qwen/Qwen3-0.6B-Base}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
rc=0

# q2 first: it has 77,529 training rows; q1 has 821 and is expected to be noisy.
for q in q2 q1; do
  for arm in T N P; do
    name="small_${q}_${arm}"
    if [ -f "$OUT/$name/result.json" ]; then
      echo "skip $name (result exists)"; continue
    fi
    echo "== $name $(date -u +%FT%TZ)"
    "$PY" "$HERE/train.py" --data "$DATA" --out "$OUT/$name" --q "$q" --arm "$arm" --model "$SMALL" \
        --maxSteps "$STEPS" --batch "$BATCH" --evalRows "$EVALROWS" --skipTest > "$OUT/$name.log" 2>&1
    r=$?
    echo "$name rc=$r $(date -u +%FT%TZ)" | tee -a "$OUT/stage1_status.txt"
    [ $r -eq 0 ] || rc=1
  done
done
echo "STAGE1_CPU_DONE rc=$rc $(date -u +%FT%TZ)" | tee -a "$OUT/stage1_status.txt"
exit $rc
