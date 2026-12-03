#!/usr/bin/env bash
# =============================================================================
#  run_full_corpus.sh — full-corpus VA run orchestration (Bash: job control only)
#
#  Topology (all financial work happens in compiled Scala steps invoked by run_pipeline.sh):
#
#    PREP lanes (parallel, any number)   per year:  ttl,2p,2m      -> $OUT_ROOT/FY<yy>
#    CHAIN     (pool of --chainWidth)    per year:  3,20,21        -> continues $OUT_ROOT/FY<yy>
#                                        years start in order; each waits for its own prep_<yy>.ok
#    VIEWS     (one pass)                5v over every year's merged file, k-way merged by engine key
#                                        -> $OUT_ROOT/VIEWS   (cross-year view; see CKBViews.scala)
#                                        starts when EVERY year's prep has committed, overlapping posting
#
#  Run-2 orchestration changes against the 2026-11-10 21:07 baseline (serial chain, 5v after chain):
#    1. chain is a pool (default width 2) instead of one serial loop;
#    2. 5v starts when all prep_<yy>.ok exist instead of after the chain;
#    3. caffeinate -i -s -w <this pid> inhibits idle sleep on macOS when available.
#  Run-3 orchestration change (2026-12-02): report-sort per year is dispatched from the chain worker
#    immediately after chain_$y.ok, overlapping with remaining chain years. expanded_views_pass
#    waits for report_sort_$y.ok markers instead of running a separate xargs sort pool.
#  5v reads only SortedJE* files, opens all of them once at start, and those files are hard links
#  with one inode in the prep and posting generations (checked for all 14 years), so the FY<yy>
#  symlink swap at posting commit cannot change what an open 5v reads.
#
#  Timing: per-year step rows stay in each year's cost_surface.csv (written by run_pipeline.sh).
#  Corpus wall-clock is a separate record, $LOGS/corpus_wallclock_<stamp>.csv, from start/end stamps
#  taken around the whole launch (plus phase stamps). With overlapping lanes and an overlapping 5v the
#  per-step elapsed_s values are NOT comparable with serial baselines; use the RESOURCE CPU seconds
#  and the wall-clock record.
#
#  Stop rule: the first failing step writes a *.fail marker; running steps finish, no new chain year
#  or 5v is started after that. A year whose prep failed is never chained. If 5v is already running
#  when a chain year fails, it finishes and the run is reported as failed.
#
#  USAGE:
#    bash scripts/run_full_corpus.sh [--root DIR] [--logs DIR] [--years 03,04,...,16] [--lanes N]
#                                    [--chainWidth N] [--periodGranularity monthly|annual]
#                                    [--reportWorkers N] [--reportSortWidth N]
#                                    [--ttlType E|R|B] [--vendorMaster FILE]
#                                    [--outRoot DIR] (default: ROOT/output_full)
#                                    [--noDashboard] (macOS opens a dashboard by default)
#    Defaults: root=$HOME/workspace/va_fresh_root  logs=$HOME/workspace/va_fresh_logs
#              years=03..16  lanes=4  chainWidth=2  periodGranularity=monthly
#    Prep, chain and 5v share machine-sized admission. VA_ADMISSION_JOB_MIB
#    (default 2048) and VA_ADMISSION_JOB_CPUS (1) size the per-job allowance.
#    VA_ADMISSION_RESERVE_MIB and VA_ADMISSION_RESERVE_CPUS both default to 0:
#    the full machine is used and the OS manages contention with other tasks.
#    --reportWorkers and --reportSortWidth both default to VA_ADMISSION_SLOTS
#    (computed at launch from available CPUs and memory). Override explicitly to fix.
#    Memory is a planning allowance, not an RSS limit. The JVM CPU setting is
#    injected via JAVA_TOOL_OPTIONS; conflicting explicit settings are rejected.
#    An inherited VA_ADMISSION_DIR and VA_ADMISSION_SLOTS join an existing budget.
#    --reportWorkers selects expanded reporting. A separate sort pool consumes
#    committed posting output; vendor ranges wait for all year sorts to commit.
#    The output root ($ROOT/output_full) must hold no FY* entries; move or delete the old output first.
#
#  Nothing here selects or computes financial data. Do not edit Scala while this runs (sbt would
#  recompile under the lanes).
# =============================================================================
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"

any_failure() {
  compgen -G "$MARKERS/*.fail" >/dev/null ||
    { [[ -n "${VA_ADMISSION_FAILURE_DIR:-}" ]] && compgen -G "$VA_ADMISSION_FAILURE_DIR/*.fail" >/dev/null; }
}

# ── worker entry points (re-invocations of this script by xargs) ──
if [[ "${1:-}" == "--worker" ]]; then
  kind="$2"; y="$3"
  say() { echo "[$(date '+%F %T')] $*"; }
  stamp() { printf '%s,%s,%s\n' "$1" "$(date +%s)" "$(date '+%F %T')" >> "$WALL"; }
  cd "$REPO" || exit 255
  case "$kind" in
    prep)
      # Only sbt launches need staggering for the shared project boot socket.
      if [[ -z "${VA_PIPELINE_CLASSPATH:-}" ]]; then sleep $(( (10#$y % LANES) * 20 )); fi
      if any_failure; then say "prep FY20$y: a lane failed; not started"; exit 255; fi
      say "=== FY20$y prep start (ttl,2p,2m) ==="
      master_args=()
      [[ -z "$VENDOR_MASTER" ]] || master_args=(--vendorMaster "$VENDOR_MASTER")
      bash "$SCRIPT_DIR/with_job_slot.sh" "prep_fy$y" bash scripts/run_pipeline.sh \
        --inPath "$ROOT/VARawFiles" --outPath "$OUT_ROOT/FY$y" \
        --years "$y" --steps ttl,2p,2m --curve CCP2 \
        --config "fullcorpus-prep-${TTL_TYPE}-fy$y" --periodGranularity "$GRANULARITY" \
        --ttlType "$TTL_TYPE" "${master_args[@]}" \
        > "$LOGS/run2_prep_fy$y.log" 2>&1
      rc=$?
      say "=== FY20$y prep exit $rc ==="
      if [[ $rc -eq 0 ]]; then : > "$MARKERS/prep_$y.ok"; else : > "$MARKERS/prep_$y.fail"; exit 255; fi
      exit 0
      ;;
    chain)
      while [[ ! -f "$MARKERS/prep_$y.ok" ]]; do
        if any_failure; then say "chain FY20$y: a lane failed; not started"; exit 255; fi
        sleep 10
      done
      if any_failure; then say "chain FY20$y: a lane failed; not started"; exit 255; fi
      stamp "chain_start_fy$y"
      say "=== FY20$y chain start (3,20,21) ==="
      bash "$SCRIPT_DIR/with_job_slot.sh" "chain_fy$y" bash scripts/run_pipeline.sh \
        --inPath "$ROOT/VARawFiles" --outPath "$OUT_ROOT/FY$y" --seedFromCommitted \
        --years "$y" --steps 3,20,21 --curve CCP1 \
        --config "fullcorpus-run2-chain-fy$y" --periodGranularity "$GRANULARITY" \
        > "$LOGS/run2_chain_fy$y.log" 2>&1
      rc=$?
      stamp "chain_end_fy$y"
      say "=== FY20$y chain exit $rc ==="
      if [[ $rc -ne 0 ]]; then : > "$MARKERS/chain_$y.fail"; exit 255; fi
      : > "$MARKERS/chain_$y.ok"
      # Dispatch report-sort for this year immediately (chain slot already released above).
      # Runs in the background so the chain pool xargs slot is freed without waiting for the sort.
      # The sort acquires its own admission slot independently; expanded_views_pass waits for
      # report_sort_$y.ok instead of running a separate xargs sort pool.
      if [[ -n "${REPORT_WORKERS:-}" ]]; then
        bash "$SCRIPT_DIR/run_full_corpus.sh" --worker report-sort "$y" &
      fi
      exit 0
      ;;
    report-sort)
      while [[ ! -f "$MARKERS/chain_$y.ok" ]]; do
        if any_failure; then exit 255; fi
        sleep 2
      done
      if any_failure; then exit 255; fi
      mkdir -p "$OUT_ROOT/report_order"
      input="$OUT_ROOT/FY$y"; output="$OUT_ROOT/report_order/FY$y"
      if command -v cygpath >/dev/null 2>&1; then
        input="$(cygpath -m "$input")"; output="$(cygpath -m "$output")"
      fi
      engine=(java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH")
      [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" != 1 ]] ||
        engine+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
      engine+=(org.universalledger.foundation.va.corpus.ReportingSort
        --inPaths "$input" --out "$output" --workerMode true)
      stamp "report_sort_start_fy$y"
      (cd 02-foundation/va_pipeline &&
        bash "$SCRIPT_DIR/with_job_slot.sh" "report_sort_fy$y" "${engine[@]}") \
        > "$LOGS/run2_report_sort_fy$y.log" 2>&1
      rc=$?
      stamp "report_sort_end_fy$y"
      if [[ $rc -ne 0 || ! -s "$output/SORT_COMPLETE" ]]; then
        : > "$MARKERS/report_sort_$y.fail"; exit 255
      fi
      : > "$MARKERS/report_sort_$y.ok"
      exit 0
      ;;
  esac
  exit 1
fi

ROOT="$HOME/workspace/va_fresh_root"
LOGS="$HOME/workspace/va_fresh_logs"
YEARS="03,04,05,06,07,08,09,10,11,12,13,14,15,16"
LANES=4
CHAIN_WIDTH=""          # auto-derived below after arg parsing: monthly→lanes, annual→2
GRANULARITY="monthly"
TTL_TYPE="E"
VENDOR_MASTER=""
OUT_ROOT=""
OPEN_DASHBOARD=1
REPORT_WORKERS=""
REPORT_SORT_WIDTH=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --root)  ROOT="$2";  shift 2 ;;
    --logs)  LOGS="$2";  shift 2 ;;
    --years) YEARS="$2"; shift 2 ;;
    --lanes) LANES="$2"; shift 2 ;;
    --chainWidth) CHAIN_WIDTH="$2"; shift 2 ;;
    --reportWorkers) REPORT_WORKERS="$2"; shift 2 ;;
    --reportSortWidth) REPORT_SORT_WIDTH="$2"; shift 2 ;;
    --periodGranularity) GRANULARITY="$2"; shift 2 ;;
    --ttlType) TTL_TYPE="$2"; shift 2 ;;
    --vendorMaster) VENDOR_MASTER="$2"; shift 2 ;;
    --outRoot) OUT_ROOT="$2"; shift 2 ;;
    --noDashboard) OPEN_DASHBOARD=0; shift ;;
    -h|--help) grep '^#' "$0" | sed 's/^# \{0,2\}//'; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

OUT_ROOT="${OUT_ROOT:-$ROOT/output_full}"

# ── chain width auto-derivation ───────────────────────────────────────────────
# monthly IL: each year's posting is fully independent (no cross-year ledger carry-forward).
#   All years can post simultaneously → chainWidth = lanes.
# annual IL: year N's closing balance seeds year N+1's opening balance via LDGR_OPENING.
#   Years must be posted in order → chainWidth = 2 (conservative default; explicit override allowed).
if [[ -z "$CHAIN_WIDTH" ]]; then
  if [[ "$GRANULARITY" == "monthly" ]]; then
    CHAIN_WIDTH=$LANES
  else
    CHAIN_WIDTH=2
  fi
fi

case "$TTL_TYPE" in E|R|B) ;; *) echo "--ttlType must be E, R, or B" >&2; exit 1 ;; esac
for limit in "$LANES" "$CHAIN_WIDTH" "${REPORT_SORT_WIDTH:-2}" "${REPORT_WORKERS:-1}"; do
  if [[ ! "$limit" =~ ^[1-9][0-9]{0,3}$ ]]; then
    echo "Lane, chain and report widths must be integers in 1..9999" >&2; exit 1
  fi
done
if [[ -n "$REPORT_WORKERS" && -z "${VA_PIPELINE_CLASSPATH:-}" ]]; then
  echo "--reportWorkers requires VA_PIPELINE_CLASSPATH" >&2; exit 1
fi
if [[ -n "$VENDOR_MASTER" && ! -f "$VENDOR_MASTER" ]]; then
  echo "Vendor master not found: $VENDOR_MASTER" >&2; exit 1
fi

STAMP="$(date '+%Y%m%d_%H%M%S')"
MARKERS="$LOGS/markers_$STAMP"
WALL="$LOGS/corpus_wallclock_$STAMP.csv"
export REPO ROOT LOGS OUT_ROOT MARKERS WALL LANES GRANULARITY TTL_TYPE VENDOR_MASTER REPORT_WORKERS
say() { echo "[$(date '+%F %T')] $*"; }

mkdir -p "$LOGS" "$OUT_ROOT" || exit 1
LOGS="$(cd "$LOGS" && pwd -P)" || exit 1
if [[ -n "$REPORT_WORKERS" ]]; then OUT_ROOT="$(cd "$OUT_ROOT" && pwd -P)" || exit 1; fi
MARKERS="$LOGS/markers_$STAMP"
WALL="$LOGS/corpus_wallclock_$STAMP.csv"
if compgen -G "$OUT_ROOT/FY*" >/dev/null; then
  echo "ERROR: $OUT_ROOT already holds FY* entries; move or delete them before a from-scratch run." >&2
  exit 1
fi
source "$SCRIPT_DIR/job_admission.sh"
initialize_job_admission "$LOGS/admission_$STAMP" || exit 1
# Auto-derive reporting parallelism from admission slots when not explicitly set.
# --reportWorkers: use all admitted slots (each worker is one JVM, same budget as other jobs).
# --reportSortWidth: also use all admitted slots (sort is I/O + CPU; OS manages contention).
# Both can be overridden by passing --reportWorkers N or --reportSortWidth N explicitly.
[[ -n "$REPORT_WORKERS"    ]] || REPORT_WORKERS="$VA_ADMISSION_SLOTS"
[[ -n "$REPORT_SORT_WIDTH" ]] || REPORT_SORT_WIDTH="$VA_ADMISSION_SLOTS"
if ! mkdir "$MARKERS"; then echo "marker directory already exists: $MARKERS" >&2; exit 1; fi
if [[ -n "${VA_ADMISSION_FAILURE_DIR+x}" ]]; then
  if [[ -z "$VA_ADMISSION_FAILURE_DIR" || ! -d "$VA_ADMISSION_FAILURE_DIR" ]]; then
    echo "invalid inherited admission failure directory" >&2; exit 1
  fi
  VA_ADMISSION_FAILURE_DIR="$(cd "$VA_ADMISSION_FAILURE_DIR" && pwd -P)" || exit 1
else
  VA_ADMISSION_FAILURE_DIR="$MARKERS"
fi
export VA_ADMISSION_DIR VA_ADMISSION_SLOTS VA_ADMISSION_FAILURE_DIR
# Stop scheduling on a signal, but let already admitted pipelines finish before
# the coordinator exits. Leases remain held for the lifetime of those commands.
INTERRUPTED=0
trap 'INTERRUPTED=1; : > "$MARKERS/interrupted.fail"; : > "$VA_ADMISSION_FAILURE_DIR/corpus_interrupted_$$.fail"' INT TERM HUP

# The dashboard and the evidence archive read run2_*.log by fixed name. A log left from an earlier run
# would be shown as this run's result, so move any stale ones aside (not deleted) before starting.
if compgen -G "$LOGS/run2_*.log" >/dev/null; then
  STALE="$LOGS/prev_run2_before_$STAMP"
  mkdir -p "$STALE" && mv "$LOGS"/run2_*.log "$STALE"/
  echo "Moved stale run2_*.log files to $STALE"
fi

stamp() {  # event
  printf '%s,%s,%s\n' "$1" "$(date +%s)" "$(date '+%F %T')" >> "$WALL"
}
echo "event,epoch_s,local_time" > "$WALL"
stamp corpus_start
# Inhibit idle sleep until this process exits when caffeinate is available (used on macOS).
CAFFEINATE=off
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & CAFFEINATE=on; fi
{
  echo "# years=$YEARS lanes=$LANES periodGranularity=$GRANULARITY"
  echo "# ttl_type=$TTL_TYPE vendor_master=${VENDOR_MASTER:-auto-discovery}"
  echo "# chain_width=$CHAIN_WIDTH views_early=Y caffeinate=$CAFFEINATE"
  [[ -z "$REPORT_WORKERS" ]] || echo "# expanded_report_workers=$REPORT_WORKERS report_sort_width=$REPORT_SORT_WIDTH"
  echo "# git=$(cd "$REPO" && git rev-parse --short HEAD 2>/dev/null) dirty_files=$(cd "$REPO" && git status --porcelain 2>/dev/null | wc -l | tr -d ' ')"
  echo "# host=$(uname -n) cpus=$VA_ADMISSION_CPU_COUNT total_kib=$VA_ADMISSION_TOTAL_KIB available_kib=$VA_ADMISSION_AVAILABLE_KIB available_source=$VA_ADMISSION_AVAILABLE_SOURCE usable_kib=$VA_ADMISSION_USABLE_KIB reserve_cpus=$VA_ADMISSION_RESERVE_CPUS job_cpus=$VA_ADMISSION_JOB_CPUS reserve_mib=$VA_ADMISSION_RESERVE_MIB job_allowance_mib=$VA_ADMISSION_JOB_MIB detected_slots=$VA_ADMISSION_DETECTED_SLOTS shared_slots=$VA_ADMISSION_SLOTS admission_dir=$VA_ADMISSION_DIR"
  echo "# admission_memory=planning_allowance_not_process_tree_rss_or_enforced_limit"
} >> "$WALL"

IFS=',' read -ra YEAR_LIST <<< "$YEARS"

# ── chain pool: 3,20,21 per year, years started in order, CHAIN_WIDTH at a time ──
# Each worker waits for its own year's prep marker; a failing worker exits 255 so xargs starts no more.
chain_pool() {
  printf '%s\n' "${YEAR_LIST[@]}" | xargs -n1 -P"$CHAIN_WIDTH" -I{} bash "$SCRIPT_DIR/run_full_corpus.sh" --worker chain {}
}

# ── cross-year 5v: starts when every year's prep has committed (reads SortedJE* only, see header) ──
expanded_views_pass() {
  local y inputs="" prepared="" rc
  mkdir -p "$OUT_ROOT/report_order" || return 1
  # Report-sorts are dispatched per year by each chain worker immediately after chain_$y.ok.
  # Wait here for all report_sort_$y.ok markers (sorts run concurrently using REPORT_SORT_WIDTH slots).
  for y in "${YEAR_LIST[@]}"; do
    while [[ ! -f "$MARKERS/report_sort_$y.ok" && ! -f "$MARKERS/report_sort_$y.fail" ]]; do
      if any_failure; then return 255; fi
      sleep 2
    done
    if [[ -f "$MARKERS/report_sort_$y.fail" ]]; then return 255; fi
  done
  if any_failure; then return 255; fi
  for y in "${YEAR_LIST[@]}"; do
    inputs+="${inputs:+,}$OUT_ROOT/FY$y"
    prepared+="${prepared:+,}$OUT_ROOT/report_order/FY$y"
  done
  stamp views_start
  bash "$SCRIPT_DIR/run_reporting.sh" --inPaths "$inputs" --outPath "$OUT_ROOT/REPORT" \
    --workers "$REPORT_WORKERS" --preparedSortPaths "$prepared" \
    --vendorMaster "${VENDOR_MASTER:-$REPO/data/VendorMaster.csv}" --refPath "$REPO/data" \
    > "$LOGS/run2_views.log" 2>&1
  rc=$?
  stamp views_end
  [[ $rc -eq 0 ]] || : > "$MARKERS/views.fail"
  return "$rc"
}
views_pass() {
  if [[ -n "$REPORT_WORKERS" ]]; then expanded_views_pass; return $?; fi
  local y
  for y in "${YEAR_LIST[@]}"; do
    while [[ ! -f "$MARKERS/prep_$y.ok" ]]; do
      if any_failure; then say "views: a lane failed; 5v not started"; return 255; fi
      sleep 10
    done
  done
  if any_failure; then say "views: a lane failed; 5v not started"; return 255; fi
  local view_paths="" last_year="${YEAR_LIST[${#YEAR_LIST[@]}-1]}" rc
  for y in "${YEAR_LIST[@]}"; do view_paths+="${view_paths:+,}$OUT_ROOT/FY$y"; done
  stamp views_start
  say "=== VIEWS (5v) over ${#YEAR_LIST[@]} years (all prep committed; posting may still be running) ==="
  ( cd "$REPO" && bash "$SCRIPT_DIR/with_job_slot.sh" views bash scripts/run_pipeline.sh \
      --inPath "$ROOT/VARawFiles" --outPath "$OUT_ROOT/VIEWS" --viewInPaths "$view_paths" \
      --years "$last_year" --steps 5v --curve CCP3 \
      --config "fullcorpus-run2-views" --periodGranularity "$GRANULARITY" \
      > "$LOGS/run2_views.log" 2>&1 )
  rc=$?
  stamp views_end
  say "=== VIEWS (5v) exit $rc ==="
  [[ $rc -eq 0 ]] || : > "$MARKERS/views.fail"
  return $rc
}

say "corpus start: years=$YEARS lanes=$LANES chainWidth=$CHAIN_WIDTH  wall-clock record: $WALL"
# UI startup is asynchronous and cannot fail or block a financial run. macOS may
# request Terminal automation permission; headless users can pass --noDashboard.
if [[ "$OPEN_DASHBOARD" == 1 && "$(uname -s)" == Darwin ]] && command -v osascript >/dev/null 2>&1; then
  (
    VA_LOGS="$LOGS" VA_OUT="$OUT_ROOT" bash "$SCRIPT_DIR/open_run_windows.sh" 30 \
      > "$LOGS/dashboard_startup.log" 2>&1 || say "Dashboard unavailable; see $LOGS/dashboard_startup.log"
  ) &
fi
chain_pool &
CHAIN_PID=$!
views_pass &
VIEWS_PID=$!

printf '%s\n' "${YEAR_LIST[@]}" | xargs -n1 -P"$LANES" -I{} bash "$SCRIPT_DIR/run_full_corpus.sh" --worker prep {} &
PREP_PID=$!
wait_pool() {
  local pid="$1" rc
  while true; do
    rc=0
    wait "$pid" || rc=$?
    if (( rc > 128 )) && kill -0 "$pid" 2>/dev/null; then continue; fi
    return "$rc"
  done
}
wait_pool "$PREP_PID"
PREP_RC=$?
stamp prep_all_done
say "prep lanes finished rc=$PREP_RC"

wait_pool "$CHAIN_PID"
CHAIN_RC=$?
stamp chain_all_done
say "chain finished rc=$CHAIN_RC"

wait_pool "$VIEWS_PID"
VIEWS_RC=$?
stamp views_all_done
say "views finished rc=$VIEWS_RC"

# ── Archive evidence to repository on exit ──
archive_evidence() {
  say "Archiving run evidence into repository..."
  bash "$SCRIPT_DIR/archive_corpus_run_evidence.sh" \
    --root "$OUT_ROOT" \
    --logs "$LOGS" \
    --tag "$STAMP" || say "WARNING: Evidence archiving encountered an error"
}

if [[ $PREP_RC -ne 0 || $CHAIN_RC -ne 0 || $VIEWS_RC -ne 0 || $INTERRUPTED -ne 0 ]]; then
  stamp corpus_end_FAILED
  say "STOPPED: prep rc=$PREP_RC chain rc=$CHAIN_RC views rc=$VIEWS_RC"
  archive_evidence
  exit 1
fi

stamp corpus_end
archive_evidence
say "ALL YEARS COMPLETE; wall-clock record: $WALL"
exit 0
