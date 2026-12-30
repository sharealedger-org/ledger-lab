#!/usr/bin/env bash
# Orchestration only: wait for see_spot_run_cpu.sh to finish, run the existing analyze.py on the
# Pretrained and Blank-slate subsets separately, then start stage2_cpu.sh (P/T/N number encodings).
# analyze.py keys cells on the model name, which is identical for both kinds, so each kind is
# analyzed from its own directory of symlinks. The Pretrained-vs-Blank-slate contrast itself
# is not computed here (analyze.py does not support it).
#
# Usage: caffeinate -i bash after_see_spot.sh SPOT_DIR STAGE2_DIR DATA_DIR [PYTHON]
set -uo pipefail
SPOT="${1:?see-spot output dir}"
S2="${2:?stage2 output dir}"
DATA="${3:?data dir}"
PY="${4:-python}"
HERE="$(cd "$(dirname "$0")" && pwd)"
LOG="$SPOT/after_see_spot.log"
log() { echo "$(date -u +%FT%TZ) $*" | tee -a "$LOG"; }

log "waiting for SEE_SPOT_RUN_DONE in $SPOT/status.txt"
while ! grep -q SEE_SPOT_RUN_DONE "$SPOT/status.txt" 2>/dev/null; do
  pgrep -f see_spot_run_cpu.sh >/dev/null || { log "see_spot_run_cpu.sh not running and no DONE marker; stopping"; exit 1; }
  sleep 60
done
log "$(grep SEE_SPOT_RUN_DONE "$SPOT/status.txt")"

for kind in pretrained scratch; do
  sub="$SPOT/analysis/runs_$kind"
  rm -rf "$sub"; mkdir -p "$sub"
  for d in "$SPOT/${kind}_"*/; do
    [ -f "${d}result.json" ] && ln -s "${d%/}" "$sub/$(basename "$d")"
  done
  log "analyze $kind: $(ls "$sub" | wc -l) runs"
  "$PY" "$HERE/analyze.py" gate --runs "$sub" --out "$SPOT/analysis/gate_$kind" >> "$LOG" 2>&1 \
    || log "gate $kind FAILED"
  "$PY" "$HERE/analyze.py" contrast --runs "$sub" --out "$SPOT/analysis/contrast_$kind" --pairs T-P >> "$LOG" 2>&1 \
    || log "contrast $kind FAILED"
done
log "analysis done; starting stage2_cpu.sh"
bash "$HERE/stage2_cpu.sh" "$DATA" "$S2" "$PY" >> "$LOG" 2>&1
log "stage2_cpu.sh exited rc=$?"
