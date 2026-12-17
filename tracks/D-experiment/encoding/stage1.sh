#!/usr/bin/env bash
# Stage 1 on one GPU: smoke test, then one short run per arm per model, sequentially.
# Orchestration only. Measures fit, peak memory, seconds per step and whether training
# loss falls. The test split is NOT scored (--skipTest): the protocol is not frozen. It is NOT the experiment: row caps and step counts here are for measurement.
#
# Usage: bash stage1.sh DATA_DIR OUT_DIR
#   STEPS=300 SMALL=Qwen/Qwen3-0.6B-Base LARGE=Qwen/Qwen3-8B-Base bash stage1.sh data out
set -uo pipefail
DATA="${1:?data dir with q1.csv q2.csv manifest.json}"
OUT="${2:?output dir}"
STEPS="${STEPS:-300}"
SMALL="${SMALL:-Qwen/Qwen3-0.6B-Base}"
LARGE="${LARGE:-Qwen/Qwen3-8B-Base}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
rc=0

run() {  # name, then train.py args
  local name="$1"; shift
  echo "== $name $(date -u +%FT%TZ)"
  python "$HERE/train.py" --data "$DATA" --out "$OUT/$name" "$@" > "$OUT/$name.log" 2>&1
  local r=$?
  echo "$name rc=$r" | tee -a "$OUT/stage1_status.txt"
  [ $r -eq 0 ] || rc=1
  nvidia-smi --query-gpu=memory.used,memory.total --format=csv,noheader >> "$OUT/$name.log" 2>&1
}

# 0. smoke: 5 steps, tiny eval, all three arms on the small model
for arm in P T N; do
  run "smoke_${arm}" --q q1 --arm "$arm" --model "$SMALL" --maxSteps 5 --trainRows 64 --evalRows 64 --batch 8 --skipTest
done
[ $rc -eq 0 ] || { echo "smoke failed; stopping" >&2; exit $rc; }

# 1. small model, both questions, all arms
for q in q1 q2; do
  for arm in P T N; do
    run "small_${q}_${arm}" --q "$q" --arm "$arm" --model "$SMALL" --maxSteps "$STEPS" --evalRows 2000 --skipTest
  done
done

# 2. large model, bf16 LoRA first; QLoRA only if it did not fit
for q in q1 q2; do
  for arm in P T N; do
    run "large_${q}_${arm}" --q "$q" --arm "$arm" --model "$LARGE" --maxSteps "$STEPS" --evalRows 2000 --skipTest \
        --batch 8 --gradCheckpoint
    if grep -qi "out of memory" "$OUT/large_${q}_${arm}.log"; then
      run "large4bit_${q}_${arm}" --q "$q" --arm "$arm" --model "$LARGE" --maxSteps "$STEPS" --evalRows 2000 --skipTest \
          --batch 8 --gradCheckpoint --load4bit
    fi
  done
done
exit $rc
