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
#    IL CONTROLS (expanded layout)     per year: 5v over the committed expanded IL
#                                        -> $OUT_ROOT/IL_CONTROLS/FY<yy> via shared admission
#
#  Run-2 orchestration changes against the 2026-11-10 21:07 baseline (serial chain, 5v after chain):
#    1. chain is a pool (default width 2) instead of one serial loop;
#    2. 5v starts when all prep_<yy>.ok exist instead of after the chain;
#    3. caffeinate -i -s -w <this pid> inhibits idle sleep on macOS when available.
#  2026-12-04: the origin-preserving report-sort/ranges path (--reportWorkers, report-sort worker,
#    vendor_ranges) was deleted by owner decision; reporting is the single 5v pass below until the
#    partitioned per-worker extract (plan S7/S8) replaces it.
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
#                                    [--ttlType E|R|B] [--vendorMaster FILE]
#                                    [--identityMap FILE --generatedInputReceipt SHA256_FILE]
#                                    [--ilLayout legacy|expanded] [--evidenceOut DIR]
#                                    [--outRoot DIR] (default: ROOT/output_full)
#                                    [--noDashboard] (macOS opens a dashboard by default)
#    Defaults: root=$HOME/workspace/va_fresh_root  logs=$HOME/workspace/va_fresh_logs
#              years=03..16  lanes=4  chainWidth=2  periodGranularity=monthly
#    Prep, chain and 5v share machine-sized admission. VA_ADMISSION_JOB_MIB
#    (default 2048) and VA_ADMISSION_JOB_CPUS (1) size the per-job allowance.
#    VA_ADMISSION_RESERVE_MIB and VA_ADMISSION_RESERVE_CPUS both default to 0:
#    the full machine is used and the OS manages contention with other tasks.
#    Memory is a planning allowance, not an RSS limit. The JVM CPU setting is
#    injected via JAVA_TOOL_OPTIONS; conflicting explicit settings are rejected.
#    An inherited VA_ADMISSION_DIR and VA_ADMISSION_SLOTS join an existing budget.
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
      if [[ -n "${IDENTITY_MAP:-}" ]]; then
        master_args+=(--identityMode opaque --identityMap "$IDENTITY_MAP" --agencyUnattributed)
      fi
      bash "$SCRIPT_DIR/with_job_slot.sh" "prep_fy$y" bash scripts/run_pipeline.sh \
        --inPath "$ROOT/VARawFiles" --outPath "$OUT_ROOT/FY$y" \
        --years "$y" --steps ttl,2p,2m --curve CCP2 \
        --config "fullcorpus-prep-${TTL_TYPE}-fy$y" --periodGranularity "$GRANULARITY" \
        --ttlType "$TTL_TYPE" --ilLayout "$IL_LAYOUT" "${master_args[@]}" \
        > "$LOGS/run2_prep_fy$y.log" 2>&1
      rc=$?
      say "=== FY20$y prep exit $rc ==="
      if [[ $rc -eq 0 ]]; then : > "$MARKERS/prep_$y.ok"; else : > "$MARKERS/prep_$y.fail"; exit 255; fi
      exit 0
      ;;
    il_controls)
      controls="$OUT_ROOT/IL_CONTROLS/FY$y"
      ledger="$OUT_ROOT/FY$y"
      cd "$REPO/02-foundation/va_pipeline" || exit 1
      if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
        exec java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.LedgerApp \
          --step 5v --reportProfile expanded-il-controls --inPaths "$ledger" --outPath "$controls"
      fi
      exec sbt -batch "run --step 5v --reportProfile expanded-il-controls --inPaths \"$ledger\" --outPath \"$controls\""
      ;;
    chain)
      while [[ ! -f "$MARKERS/prep_$y.ok" ]]; do
        if any_failure; then say "chain FY20$y: a lane failed; not started"; exit 255; fi
        sleep 10
      done
      if any_failure; then say "chain FY20$y: a lane failed; not started"; exit 255; fi
      stamp "chain_start_fy$y"
      chain_steps=3,20,21
      chain_options=()
      if [[ "$IL_LAYOUT" == expanded ]]; then
        chain_steps=3
        chain_options=(--fusedPosting --syntheticControlInput "$ROOT")
      fi
      say "=== FY20$y chain start ($chain_steps) ==="
      bash "$SCRIPT_DIR/with_job_slot.sh" "chain_fy$y" bash scripts/run_pipeline.sh \
        --inPath "$ROOT/VARawFiles" --outPath "$OUT_ROOT/FY$y" --seedFromCommitted \
        --years "$y" --steps "$chain_steps" --curve CCP1 \
        --config "fullcorpus-run2-chain-fy$y" --periodGranularity "$GRANULARITY" --ilLayout "$IL_LAYOUT" "${chain_options[@]+"${chain_options[@]}"}" \
        > "$LOGS/run2_chain_fy$y.log" 2>&1
      rc=$?
      stamp "chain_end_fy$y"
      say "=== FY20$y chain exit $rc ==="
      if [[ $rc -ne 0 ]]; then : > "$MARKERS/chain_$y.fail"; exit 255; fi
      if [[ "$IL_LAYOUT" == expanded ]]; then
        stamp "il_controls_start_fy$y"
        bash "$SCRIPT_DIR/with_job_slot.sh" "il_controls_fy$y" bash "$SCRIPT_DIR/run_full_corpus.sh" --worker il_controls "$y" \
          > "$LOGS/run2_il_controls_fy$y.log" 2>&1
        rc=$?
        stamp "il_controls_end_fy$y"
        if [[ $rc -ne 0 ]]; then : > "$MARKERS/il_controls_$y.fail"; exit 255; fi
      fi
      : > "$MARKERS/chain_$y.ok"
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
IL_LAYOUT="legacy"
TTL_TYPE="E"
VENDOR_MASTER=""
IDENTITY_MAP=""
GENERATED_INPUT_RECEIPT=""
ALLOW_LEGACY_RECONCILIATION=0
EVIDENCE_OUT=""
OUT_ROOT=""
OPEN_DASHBOARD=1
while [[ $# -gt 0 ]]; do
  case "$1" in
    --root)  ROOT="$2";  shift 2 ;;
    --logs)  LOGS="$2";  shift 2 ;;
    --years) YEARS="$2"; shift 2 ;;
    --lanes) LANES="$2"; shift 2 ;;
    --chainWidth) CHAIN_WIDTH="$2"; shift 2 ;;
    --periodGranularity) GRANULARITY="$2"; shift 2 ;;
    --ilLayout) IL_LAYOUT="$2"; shift 2 ;;
    --ttlType) TTL_TYPE="$2"; shift 2 ;;
    --vendorMaster) VENDOR_MASTER="$2"; shift 2 ;;
    --identityMap) IDENTITY_MAP="$2"; shift 2 ;;
    --generatedInputReceipt) GENERATED_INPUT_RECEIPT="$2"; shift 2 ;;
    --allowLegacyReconciliation) ALLOW_LEGACY_RECONCILIATION=1; shift ;;
    --evidenceOut) EVIDENCE_OUT="$2"; shift 2 ;;
    --outRoot) OUT_ROOT="$2"; shift 2 ;;
    --noDashboard) OPEN_DASHBOARD=0; shift ;;
    -h|--help) grep '^#' "$0" | sed 's/^# \{0,2\}//'; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

OUT_ROOT="${OUT_ROOT:-$ROOT/output_full}"
case "$IL_LAYOUT" in
  legacy) ;;
  expanded)
    [[ -n "$IDENTITY_MAP" && -n "$GENERATED_INPUT_RECEIPT" ]] ||
      { echo "Expanded IL requires verified synthetic identity inputs." >&2; exit 1; }
    [[ -f "$ROOT/SOURCE_PAIR_CONTROL_READY" || "$ALLOW_LEGACY_RECONCILIATION" == 1 ]] ||
      { echo "Expanded inputs lack inline source controls. The standalone reconciliation requires explicit owner approval and --allowLegacyReconciliation." >&2; exit 1; }
    ;;
  *) echo "--ilLayout must be legacy or expanded" >&2; exit 1 ;;
esac

# ── chain width auto-derivation ───────────────────────────────────────────────
# monthly IL: each year's posting is fully independent (no cross-year ledger carry-forward).
#   All years can post simultaneously → chainWidth = lanes.
# annual IL: year N's closing balance seeds year N+1's opening balance via LDGR_OPENING.
#   Years must be posted in order → chainWidth = 2 (conservative default; explicit override allowed).
if [[ -z "$CHAIN_WIDTH" ]]; then
  if [[ "$GRANULARITY" == "monthly" || "$IL_LAYOUT" == expanded ]]; then
    CHAIN_WIDTH=$LANES
  else
    CHAIN_WIDTH=2
  fi
fi

case "$TTL_TYPE" in E|R|B) ;; *) echo "--ttlType must be E, R, or B" >&2; exit 1 ;; esac
for limit in "$LANES" "$CHAIN_WIDTH"; do
  if [[ ! "$limit" =~ ^[1-9][0-9]{0,3}$ ]]; then
    echo "Lane and chain widths must be integers in 1..9999" >&2; exit 1
  fi
done
if [[ -n "$VENDOR_MASTER" && ! -f "$VENDOR_MASTER" ]]; then
  echo "Vendor master not found: $VENDOR_MASTER" >&2; exit 1
fi
# S1 launch safety: the Scala steps run from 02-foundation/va_pipeline, so a relative path silently
# resolved to nothing in run 20261204_072521 (0 entries). Pass an absolute path and require data rows.
if [[ -n "$VENDOR_MASTER" ]]; then
  VENDOR_MASTER="$(cd "$(dirname "$VENDOR_MASTER")" && pwd -P)/$(basename "$VENDOR_MASTER")" || exit 1
  VENDOR_MASTER_ROWS=$(( $(grep -vc '^#' "$VENDOR_MASTER") - 1 ))
  if [[ "$VENDOR_MASTER_ROWS" -lt 1 ]]; then
    echo "Vendor master has no data rows: $VENDOR_MASTER" >&2; exit 1
  fi
fi

STAMP="$(date '+%Y%m%d_%H%M%S')"
MARKERS="$LOGS/markers_$STAMP"
WALL="$LOGS/corpus_wallclock_$STAMP.csv"
export REPO ROOT LOGS OUT_ROOT MARKERS WALL LANES GRANULARITY TTL_TYPE VENDOR_MASTER
export IDENTITY_MAP IL_LAYOUT
export VA_DEFER_GENERATION_CLEANUP=1
say() { echo "[$(date '+%F %T')] $*"; }

mkdir -p "$LOGS" "$OUT_ROOT" || exit 1
OUT_ROOT="$(cd "$OUT_ROOT" && pwd -P)" || exit 1
LOGS="$(cd "$LOGS" && pwd -P)" || exit 1
MARKERS="$LOGS/markers_$STAMP"
WALL="$LOGS/corpus_wallclock_$STAMP.csv"
if compgen -G "$OUT_ROOT/FY*" >/dev/null; then
  echo "ERROR: $OUT_ROOT already holds FY* entries; move or delete them before a from-scratch run." >&2
  exit 1
fi
if [[ -n "$IDENTITY_MAP" || -n "$GENERATED_INPUT_RECEIPT" ]]; then
  [[ -s "$IDENTITY_MAP" && -s "$GENERATED_INPUT_RECEIPT" && -f "$ROOT/VendorMaster.csv" ]] ||
    { echo "Opaque synthetic corpus requires an identity map, the generation hash receipt, and its vendor master." >&2; exit 1; }
  [[ "$TTL_TYPE" == B ]] ||
    { echo "The generated corpus includes expenditure and revenue. Use --ttlType B." >&2; exit 1; }
  IDENTITY_MAP="$(cd "$(dirname "$IDENTITY_MAP")" && pwd -P)/$(basename "$IDENTITY_MAP")" || exit 1
  GENERATED_INPUT_RECEIPT="$(cd "$(dirname "$GENERATED_INPUT_RECEIPT")" && pwd -P)/$(basename "$GENERATED_INPUT_RECEIPT")" || exit 1
  ROOT="$(cd "$ROOT" && pwd -P)" || exit 1
  if [[ -n "$VENDOR_MASTER" && "$VENDOR_MASTER" != "$ROOT/VendorMaster.csv" ]]; then
    echo "Opaque synthetic corpus must use the verified generated vendor master." >&2
    exit 1
  fi
  VENDOR_MASTER="$ROOT/VendorMaster.csv"
  (
    cd "$ROOT" || exit 1
    awk '
      $2 == "manifest.csv" { manifest++ }
      $2 == "synthetic_assignments.csv" { assignments++ }
      END { if (NR != 2 || manifest != 1 || assignments != 1) exit 1 }
    ' "$GENERATED_INPUT_RECEIPT" || { echo "Expected generation and assignment hashes in the receipt." >&2; exit 1; }
    shasum -a 256 -c "$GENERATED_INPUT_RECEIPT" || exit 1
    cat "$GENERATED_INPUT_RECEIPT" || exit 1
    shasum -a 256 "$IDENTITY_MAP" || exit 1
    cd "$REPO/02-foundation/va_pipeline" || exit 1
    if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
      java -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.corpus.PhaseTwoCheck \
        --mode verify-inputs --input "$ROOT" --years "$YEARS"
    else
      sbt -batch "runMain org.universalledger.foundation.va.corpus.PhaseTwoCheck --mode verify-inputs --input \"$ROOT\" --years $YEARS"
    fi
  ) > "$LOGS/synthetic_inputs_$STAMP.log" 2>&1 || { cat "$LOGS/synthetic_inputs_$STAMP.log" >&2; exit 1; }
fi
if [[ "$IL_LAYOUT" == expanded ]]; then
  mkdir "$OUT_ROOT/IL_CONTROLS" || exit 1
fi
source "$SCRIPT_DIR/job_admission.sh"
initialize_job_admission "$LOGS/admission_$STAMP" || exit 1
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
printf '# generation_retention=deferred_until_after_aim\n' >> "$WALL"
stamp corpus_start
# Inhibit idle sleep until this process exits when caffeinate is available (used on macOS).
CAFFEINATE=off
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & CAFFEINATE=on; fi
{
  echo "# years=$YEARS lanes=$LANES periodGranularity=$GRANULARITY il_layout=$IL_LAYOUT"
  echo "# ttl_type=$TTL_TYPE vendor_master=${VENDOR_MASTER:-auto-discovery} vendor_master_rows=${VENDOR_MASTER_ROWS:-n/a}"
  echo "# chain_width=$CHAIN_WIDTH views_early=Y caffeinate=$CAFFEINATE"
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
views_pass() {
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
      --config "fullcorpus-run2-views" --periodGranularity "$GRANULARITY" --ilLayout "$IL_LAYOUT" \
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
  say "Archiving run evidence..."
  local evidence_args=()
  [[ -z "$EVIDENCE_OUT" ]] || evidence_args=(--out "$EVIDENCE_OUT")
  bash "$SCRIPT_DIR/archive_corpus_run_evidence.sh" \
    --root "$OUT_ROOT" \
    --logs "$LOGS" \
    --tag "$STAMP" "${evidence_args[@]}" || say "WARNING: Evidence archiving encountered an error"
}

if [[ $PREP_RC -ne 0 || $CHAIN_RC -ne 0 || $VIEWS_RC -ne 0 || $INTERRUPTED -ne 0 ]]; then
  stamp corpus_end_FAILED
  say "STOPPED: prep rc=$PREP_RC chain rc=$CHAIN_RC views rc=$VIEWS_RC"
  archive_evidence
  exit 1
fi

if [[ -n "$IDENTITY_MAP" ]]; then
  stamp synthetic_financial_checks_start
  if ! (
    cd "$REPO/02-foundation/va_pipeline" || exit 1
    check_mode=financial
    if [[ "$IL_LAYOUT" == expanded && -f "$ROOT/SOURCE_PAIR_CONTROL_READY" ]]; then check_mode=inline-financial; fi
    args=(--mode "$check_mode" --input "$ROOT" --output "$OUT_ROOT" --out "$OUT_ROOT/financial_checks" \
      --periodGranularity "$GRANULARITY" --sortDelivery stream --agencyUnattributed true)
    if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
      java -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.corpus.PhaseTwoCheck "${args[@]}"
    else
      sbt -batch "runMain org.universalledger.foundation.va.corpus.PhaseTwoCheck --mode $check_mode --input \"$ROOT\" --output \"$OUT_ROOT\" --out \"$OUT_ROOT/financial_checks\" --periodGranularity $GRANULARITY --sortDelivery stream --agencyUnattributed true"
    fi
  ) > "$LOGS/synthetic_financial_checks.log" 2>&1; then
    stamp corpus_end_FAILED
    say "STOPPED: synthetic financial control failed. See $LOGS/synthetic_financial_checks.log"
    archive_evidence
    exit 1
  fi
  stamp synthetic_financial_checks_end
fi

stamp corpus_end
archive_evidence
say "ALL YEARS COMPLETE; wall-clock record: $WALL"
exit 0
