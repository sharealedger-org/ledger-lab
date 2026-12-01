#!/usr/bin/env bash
# run_aim_measured_v1.sh — AIM-v1 engine admission driver.
#
# Runs the financial pipeline (ttl,2p,2m,3,20,21) on the EvaSourcePrep AIM corpus
# (data/aim_source_prep_v1/eva_prep_sources/) for FY31–44.  One financial year per
# iteration; yearly reporting sorts overlap in the background.
#
# Usage:
#   bash scripts/run_aim_measured_v1.sh \
#     --inputs DIR   \   # data/aim_source_prep_v1
#     --frozen  DIR   \   # frozen build dir with classpath.txt
#     --out     DIR   \   # new output root (must not exist)
#     --years   LIST  \   # e.g. 31,32,33,34,35,36,37,38,39,40,41,42,43,44
#    [--workers N]    \   # reporting workers (default: 4)
#    [--sortWidth N]      # concurrent yearly sort lanes (default: 2; 0 = serial)
#
# Differences from run_phase2_measured_v2.sh:
#   - poPath points at inputs/eva_prep_sources/ (AIM PO files, no AIM_ prefix)
#   - inPath still points at inputs/ so the TTL step finds no expenditure files and
#     produces zero expenditure SJEs; all SJEs come from the PO standardize step
#   - profile label is aim-v1
#   - no Phase 2 synthetic validation gate (no synthetic_histories, no syntheticAsOf)
#   - joint gate runs run_phase2_validation.sh with --aimRun flag to skip
#     Phase 2 synthetic-corpus checks (archetype-retention check runs instead)
#
# Gate document: tracks/D-experiment/aim/AIM_V1_ADMISSION_GATE.md
# Source preparation: tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
inputs=""; frozen=""; root=""; years=""; workers=4; sort_width=2
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in
    --inputs)    inputs="$2"     ;;
    --frozen)    frozen="$2"     ;;
    --out)       root="$2"       ;;
    --years)     years="$2"      ;;
    --workers)   workers="$2"    ;;
    --sortWidth) sort_width="$2" ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
  shift 2
done

# ── admission checks ─────────────────────────────────────────────────────────
[[ -s "$inputs/PREP_COMPLETE" ]] || {
  echo "inputs/PREP_COMPLETE missing — run EvaSourcePrep first" >&2; exit 2; }
[[ -s "$frozen/classpath.txt" ]] || {
  echo "frozen/classpath.txt missing — freeze the build first" >&2; exit 2; }
[[ -n "$root" && ! -e "$root" ]] || {
  echo "Need a NEW output root (--out); '$root' already exists or is empty" >&2; exit 2; }
[[ "$years" =~ ^[0-9]{2}(,[0-9]{2})*$ ]] || {
  echo "Invalid --years; expected comma-separated two-digit numbers e.g. 31,32,...,44" >&2; exit 2; }
[[ "$workers" =~ ^[1-9][0-9]*$ ]] || { echo "Invalid --workers" >&2; exit 2; }
[[ "$sort_width" =~ ^[0-9]+$ ]]   || { echo "Invalid --sortWidth" >&2; exit 2; }

po_path="$inputs/eva_prep_sources"
[[ -d "$po_path" ]] || { echo "PO source dir not found: $po_path" >&2; exit 2; }

# ── setup ────────────────────────────────────────────────────────────────────
mkdir -p "$root/logs"
root="$(cd "$root" && pwd -P)"
fin="$root/financial"; mkdir "$fin"
sorted="$root/report_order"
(( sort_width == 0 )) || mkdir "$sorted"
export VA_PIPELINE_CLASSPATH
VA_PIPELINE_CLASSPATH="$(cat "$frozen/classpath.txt")"
cp "$repo/scripts/run_aim_measured_v1.sh" "$root/executed_driver.sh"
printf 'git=%s\ninputs=%s\nfrozen=%s\nyears=%s\nreport_workers=%s\nyearly_sort_width=%s\nworkload=aim-v1\n' \
  "$(git -C "$repo" rev-parse HEAD)" "$inputs" "$frozen" "$years" "$workers" "$sort_width" \
  > "$root/run_config.txt"
{ date -u '+%FT%TZ'; uname -a
  sysctl -n machdep.cpu.brand_string hw.ncpu hw.memsize 2>/dev/null || true
  java -version 2>&1 | head -1
  pmset -g batt 2>/dev/null | head -1 || true; uptime
  vm_stat | head -6 2>/dev/null || true
  df -Pk "$root" | tail -1; } > "$root/host_snapshot_start.txt" 2>&1

find "$po_path" -type f -exec stat -f '%z %m %N' {} + | sort -k3 \
  > "$root/input_stat_before.txt" 2>/dev/null || true

printf 'stage,utc,free_kib\n'          > "$root/storage_gates.csv"
printf 'stage,started_epoch,ended_epoch,rc\n' > "$root/stages.csv"
printf 'utc,free_kib,load1\n'          > "$root/host_samples.csv"

# ── background sampler ───────────────────────────────────────────────────────
( while :; do
    f="$(df -Pk "$root" | awk 'NR==2 {print $4}')"
    l="$(sysctl -n vm.loadavg 2>/dev/null | awk '{print $2}' || echo 0)"
    printf '%s,%s,%s\n' "$(date -u '+%FT%TZ')" "$f" "$l" >> "$root/host_samples.csv"
    if [[ "$f" =~ ^[0-9]+$ ]] && (( f < 41943040 )); then : > "$root/LOW_DISK_STOP"; fi
    sleep 15
  done ) &
sampler=$!
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi
sort_pids=()
trap 'rc=$?; kill "$sampler" ${sort_pids[@]+"${sort_pids[@]}"} 2>/dev/null || true
      if (( rc != 0 )); then printf "FAILED rc=%s\n" "$rc" > "$root/FAILED"; fi' EXIT

# ── helpers ──────────────────────────────────────────────────────────────────
gate() {
  local f; f="$(df -Pk "$root" | awk 'NR==2 {print $4}')"
  printf '%s,%s,%s\n' "$1" "$(date -u '+%FT%TZ')" "$f" >> "$root/storage_gates.csv"
  [[ ! -e "$root/LOW_DISK_STOP" ]] && (( f >= 41943040 ))
}

sort_year() {
  local y="$1" start rc=0
  start=$(date +%s)
  (cd "$repo/02-foundation/va_pipeline" &&
    /usr/bin/time -l java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.corpus.ReportingSort \
      --inPaths "$fin/FY$y" --out "$sorted/FY$y" --workerMode true) \
    > "$root/logs/report_sort_$y.log" 2>&1 || rc=$?
  [[ -s "$sorted/FY$y/SORT_COMPLETE" ]] || (( rc != 0 )) || rc=1
  printf 'report_sort_%s,%s,%s,%s\n' "$y" "$start" "$(date +%s)" "$rc" \
    >> "$root/stages.csv"
  (( rc == 0 )) || : > "$root/report_sort_$y.fail"
  return "$rc"
}

sort_running() {
  local n=0 p
  for p in ${sort_pids[@]+"${sort_pids[@]}"}; do
    kill -0 "$p" 2>/dev/null && n=$((n+1)) || true
  done
  echo "$n"
}

# ── financial loop ────────────────────────────────────────────────────────────
IFS=, read -ra year_list <<< "$years"
prepared=""
for year in "${year_list[@]}"; do
  gate "financial_$year"
  printf 'financial_%s\n' "$year" > "$root/STATUS"
  start=$(date +%s); rc=0
  bash "$repo/scripts/run_pipeline.sh" \
    --inPath  "$inputs" \
    --poPath  "$po_path" \
    --outPath "$fin/FY$year" \
    --years   "$year" \
    --steps   2p,3,20,21 \
    --periodGranularity monthly \
    --curve   CCP2 \
    --profile aim-v1 \
    --materialization persist-sjes \
    --config  aim-v1 \
    > "$root/logs/financial_$year.log" 2>&1 || rc=$?
  printf 'financial_%s,%s,%s,%s\n' "$year" "$start" "$(date +%s)" "$rc" \
    >> "$root/stages.csv"
  (( rc == 0 )) || exit "$rc"

  if (( sort_width > 0 )); then
    compgen -G "$root/report_sort_*.fail" >/dev/null 2>&1 \
      && { echo "A yearly reporting sort failed" >&2; exit 1; }
    while (( $(sort_running) >= sort_width )); do sleep 1; done
    sort_year "$year" &
    sort_pids+=("$!")
  fi
  prepared+="${prepared:+,}$sorted/FY$year"
done

# ── wait for sorts ────────────────────────────────────────────────────────────
if (( sort_width > 0 )); then
  printf 'sorts_finishing\n' > "$root/STATUS"
  for p in ${sort_pids[@]+"${sort_pids[@]}"}; do
    wait "$p" || { echo "A yearly reporting sort failed" >&2; exit 1; }
  done
  compgen -G "$root/report_sort_*.fail" >/dev/null 2>&1 \
    && { echo "A yearly reporting sort failed" >&2; exit 1; }
fi

# ── archetype-retention gate ──────────────────────────────────────────────────
# Collect all SortedJE*.csv files from all committed financial year directories.
gate aim_validation
printf 'aim_validation\n' > "$root/STATUS"
sje_dirs=""
for year in "${year_list[@]}"; do
  sje_dirs+="${sje_dirs:+,}$fin/FY$year"
done
start=$(date +%s); rc=0
java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
  org.universalledger.foundation.va.corpus.AimRetentionCheck \
  --sjeDir   "$sje_dirs" \
  --truth    "$inputs/eva_source_truth.csv" \
  --out      "$root/validation" \
  > "$root/logs/aim_validation.log" 2>&1 || rc=$?
printf 'aim_validation,%s,%s,%s\n' "$start" "$(date +%s)" "$rc" >> "$root/stages.csv"
(( rc == 0 )) || exit "$rc"
printf 'PASS archetype-retention check complete\n' > "$root/VALIDATION_COMPLETE"

find "$po_path" -type f -exec stat -f '%z %m %N' {} + | sort -k3 \
  > "$root/input_stat_after.txt" 2>/dev/null || true
cmp -s "$root/input_stat_before.txt" "$root/input_stat_after.txt" \
  || { echo "Input files changed during run" >&2; exit 1; }

{ date -u '+%FT%TZ'; uptime; df -Pk "$root" | tail -1; } > "$root/host_snapshot_end.txt"
printf 'complete\n' > "$root/STATUS"
