#!/usr/bin/env bash
# Phase 2 measured run driver. Ordered job control only; all financial work is compiled Scala
# (run_pipeline.sh -> LedgerApp, then run_phase2_validation.sh). No financial logic here.
# Usage: run_phase2_measured.sh --inputs DIR --frozen DIR --out NEWROOT --years 31,...,44 [--workers 4]
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
inputs=""; frozen=""; root=""; years=""; workers=4
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in
    --inputs) inputs="$2" ;; --frozen) frozen="$2" ;; --out) root="$2" ;;
    --years) years="$2" ;; --workers) workers="$2" ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
  shift 2
done
[[ -s "$inputs/GENERATION_COMPLETE" && -s "$frozen/classpath.txt" && -n "$root" && ! -e "$root" ]] ||
  { echo "Need generated inputs, frozen build and a NEW output root" >&2; exit 2; }
[[ "$years" =~ ^[0-9]{2}(,[0-9]{2})*$ && "$workers" =~ ^[1-9][0-9]*$ ]] || { echo "Invalid years/workers" >&2; exit 2; }
mkdir -p "$root/logs"
root="$(cd "$root" && pwd -P)"
fin="$root/financial"; mkdir "$fin"
[[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] || VA_PIPELINE_CLASSPATH="$(cat "$frozen/classpath.txt")"
export VA_PIPELINE_CLASSPATH
cp "$repo/scripts/run_phase2_measured.sh" "$root/executed_driver.sh"
printf 'git=%s\ninputs=%s\nfrozen=%s\nyears=%s\nreport_workers=%s\nworkload=fictional-phase2-v1\nrun=MEASURED replicate (see tracks/D-experiment/STATUS.md)\n' \
  "$(git -C "$repo" rev-parse HEAD)" "$inputs" "$frozen" "$years" "$workers" > "$root/run_config.txt"
{ date -u '+%FT%TZ'; uname -a; sysctl -n machdep.cpu.brand_string hw.ncpu hw.memsize 2>/dev/null; java -version 2>&1 | head -1
  pmset -g batt | head -1; uptime; vm_stat | head -6; df -Pk "$root" | tail -1; ps -Ao pcpu,pmem,comm | sort -rn | head -8; } > "$root/host_snapshot_start.txt" 2>&1
# Input identity: sizes + mtimes of the generated source files, checked again at the end (hash check is in the joint gate).
find "$inputs/VARawFiles" "$inputs/VAPOData" -type f -exec stat -f '%z %m %N' {} + | sort -k3 > "$root/input_stat_before.txt"
printf 'stage,utc,free_kib\n' > "$root/storage_gates.csv"
printf 'stage,started_epoch,ended_epoch,rc\n' > "$root/stages.csv"
printf 'utc,free_kib,load1\n' > "$root/host_samples.csv"
( while :; do
    f="$(df -Pk "$root" | awk 'NR==2 {print $4}')"
    l="$(sysctl -n vm.loadavg | awk '{print $2}')"
    printf '%s,%s,%s\n' "$(date -u '+%FT%TZ')" "$f" "$l" >> "$root/host_samples.csv"
    if [[ "$f" =~ ^[0-9]+$ ]] && (( f < 41943040 )); then : > "$root/LOW_DISK_STOP"; fi
    sleep 15
  done ) &
sampler=$!
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi
trap 'rc=$?; kill "$sampler" 2>/dev/null || true; if (( rc != 0 )); then printf "FAILED rc=%s\n" "$rc" > "$root/FAILED"; fi' EXIT
gate() {
  local f; f="$(df -Pk "$root" | awk 'NR==2 {print $4}')"
  printf '%s,%s,%s\n' "$1" "$(date -u '+%FT%TZ')" "$f" >> "$root/storage_gates.csv"
  [[ ! -e "$root/LOW_DISK_STOP" ]] && (( f >= 41943040 ))
}
IFS=, read -ra year_list <<< "$years"
for year in "${year_list[@]}"; do
  gate "financial_$year"
  printf 'financial_%s\n' "$year" > "$root/STATUS"
  start=$(date +%s); rc=0
  bash "$repo/scripts/run_pipeline.sh" --inPath "$inputs/VARawFiles" --poPath "$inputs/VAPOData" \
    --outPath "$fin/FY$year" --years "$year" --steps ttl,2p,2m,3,20,21 --ttlType B \
    --vendorMaster "$inputs/VendorMaster.csv" --periodGranularity monthly --curve CCP2 \
    --profile fictional-phase2-v1 --materialization persist-sjes --config fictional-phase2-v1 \
    > "$root/logs/financial_$year.log" 2>&1 || rc=$?
  printf 'financial_%s,%s,%s,%s\n' "$year" "$start" "$(date +%s)" "$rc" >> "$root/stages.csv"
  (( rc == 0 )) || exit "$rc"
done
gate joint_validation
printf 'joint_validation\n' > "$root/STATUS"
start=$(date +%s); rc=0
bash "$repo/scripts/run_phase2_validation.sh" --input "$inputs" --financial "$fin" --out "$root/validation" \
  --years "$years" --reportWorkers "$workers" --vendorMaster "$inputs/VendorMaster.csv" --refPath "$inputs" \
  --syntheticHistories "$inputs/synthetic_histories" --syntheticAssignments "$inputs/synthetic_assignments.csv" \
  > "$root/logs/joint_validation.log" 2>&1 || rc=$?
printf 'joint_validation,%s,%s,%s\n' "$start" "$(date +%s)" "$rc" >> "$root/stages.csv"
(( rc == 0 )) || exit "$rc"
find "$inputs/VARawFiles" "$inputs/VAPOData" -type f -exec stat -f '%z %m %N' {} + | sort -k3 > "$root/input_stat_after.txt"
cmp -s "$root/input_stat_before.txt" "$root/input_stat_after.txt" || { echo "Input files changed during run" >&2; exit 1; }
{ date -u '+%FT%TZ'; uptime; df -Pk "$root" | tail -1; } > "$root/host_snapshot_end.txt"
printf 'complete\n' > "$root/STATUS"
