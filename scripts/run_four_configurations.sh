#!/usr/bin/env bash
# ==============================================================================
# run_four_configurations.sh — Phase 2 Four-Configuration Orchestration Driver
# ==============================================================================
# Measures four distinct cost/capability configurations over the Virginia corpus:
#   1. monthly_il  — High-grain monthly Instrument Ledger (CKB architecture)
#   2. annual_il   — Annual Instrument Ledger (using FY period override from monthly SJEs)
#   3. left_wall   — Zero-IL source replay (answering views directly from SJE stream)
#   4. right_wall  — Posted GL balances (Step 20) + anticipatory permutation stores (Step 21)
#
# Shared SJE preparation (ttl, 2p, 2m) executes ONCE. Per-configuration costs
# (engine compute, storage, sorting, and reconciliation) are tracked separably.
#
# Usage:
#   bash scripts/run_four_configurations.sh [options]
# Options:
#   --root DIR            Working output directory (default: $HOME/workspace/va_fresh_root)
#   --logs DIR            Log output directory (default: $HOME/workspace/va_fresh_logs)
#   --years LIST          Comma-separated 2-digit fiscal years (default: 03,04,05,06,07,08,09,10,11,12,13,14,15,16)
#   --lanes N             Parallel prep worker lanes (default: 4)
#   --reportWorkers N     Reporting view extraction workers (default: 4)
#   --vendorMaster FILE   Path to VendorMaster CSV (default: data/VendorMaster_full.csv)
#   --configs LIST        Configurations to run (default: monthly_il,annual_il,left_wall,right_wall)
#   --slots N             Admission slot limit (default: 4)
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"

ROOT="${HOME}/workspace/va_fresh_root"
LOGS="${HOME}/workspace/va_fresh_logs"
YEARS="03,04,05,06,07,08,09,10,11,12,13,14,15,16"
LANES=4
REPORT_WORKERS=4
VENDOR_MASTER="$REPO/data/VendorMaster_full.csv"
CONFIGS="monthly_il,annual_il,left_wall,right_wall"
SLOTS=4

while [[ $# -gt 0 ]]; do
  case "$1" in
    --root) ROOT="$2"; shift 2 ;;
    --logs) LOGS="$2"; shift 2 ;;
    --years) YEARS="$2"; shift 2 ;;
    --lanes) LANES="$2"; shift 2 ;;
    --reportWorkers) REPORT_WORKERS="$2"; shift 2 ;;
    --vendorMaster) VENDOR_MASTER="$2"; shift 2 ;;
    --configs) CONFIGS="$2"; shift 2 ;;
    --slots) SLOTS="$2"; shift 2 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

export VA_JOB_SLOTS="$SLOTS"
export VA_JOB_SPINS=0
export VA_JOB_SLEEP=0

mkdir -p "$ROOT" "$LOGS"

RUN_ID="$(date +%Y%m%d_%H%M%S)"
METRICS_FILE="$LOGS/four_configs_metrics_${RUN_ID}.csv"
printf 'configuration,stage,year,started_epoch,ended_epoch,wall_seconds,status\n' > "$METRICS_FILE"

say() {
  printf '[%s] %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*"
}

record_metric() {
  local cfg="$1" stage="$2" yr="$3" start="$4" end="$5" status="$6"
  local wall=$(( end - start ))
  printf '%s,%s,%s,%s,%s,%s,%s\n' "$cfg" "$stage" "$yr" "$start" "$end" "$wall" "$status" >> "$METRICS_FILE"
}

# ── Build Pipeline Classpath ──────────────────────────────────────────────────
say "Building / verifying classpath..."
( cd "$REPO/02-foundation/va_pipeline" && sbt -batch compile package )
VA_PIPELINE_CLASSPATH="$(cd "$REPO/02-foundation/va_pipeline" && sbt --error "export runtime:fullClasspath" | tail -1)"
export VA_PIPELINE_CLASSPATH

IFS=, read -ra YEAR_LIST <<< "$YEARS"

# ==============================================================================
# STAGE 0: Shared SJE Preparation (Monthly granularity, executed ONCE)
# ==============================================================================
PREP_DIR="$ROOT/shared_prep"
mkdir -p "$PREP_DIR"

say "=== STAGE 0: Shared SJE Preparation (ttl, 2p, 2m) across ${#YEAR_LIST[@]} years ==="
prep_year() {
  local y="$1"
  local start; start=$(date +%s)
  local yr_out="$PREP_DIR/FY$y"
  mkdir -p "$yr_out"
  
  local rc=0
  say "Starting prep for FY20$y"
  bash "$SCRIPT_DIR/with_job_slot.sh" "prep_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
    org.universalledger.foundation.va.ledger.LedgerApp --step ttl \
    --inPath "$ROOT/VARawFiles" --outPath "$yr_out" --year "$y" --type B \
    --vendorMaster "$VENDOR_MASTER" --refPath "$REPO/data" --periodGranularity monthly \
    > "$LOGS/shared_prep_ttl_fy$y.log" 2>&1 || rc=$?

  if [[ $rc -eq 0 ]]; then
    bash "$SCRIPT_DIR/with_job_slot.sh" "prep_po_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.ledger.LedgerApp --step 2p \
      --inPath "$ROOT/VAPOData" --outPath "$yr_out" --year "$y" \
      --vendorMaster "$VENDOR_MASTER" --refPath "$REPO/data" --periodGranularity monthly \
      > "$LOGS/shared_prep_po_fy$y.log" 2>&1 || rc=$?
  fi

  if [[ $rc -eq 0 ]]; then
    bash "$SCRIPT_DIR/with_job_slot.sh" "prep_merge_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.ledger.LedgerApp --step 2m \
      --outPath "$yr_out" --year "$y" \
      > "$LOGS/shared_prep_merge_fy$y.log" 2>&1 || rc=$?
  fi

  local end; end=$(date +%s)
  if [[ $rc -eq 0 ]]; then
    record_metric "shared_prep" "ttl_2p_2m" "$y" "$start" "$end" "success"
    say "Prep FY20$y completed successfully in $(( end - start ))s"
  else
    record_metric "shared_prep" "ttl_2p_2m" "$y" "$start" "$end" "failed"
    say "ERROR: Prep FY20$y failed with exit code $rc"
    return "$rc"
  fi
}

export -f prep_year say record_metric
printf '%s\n' "${YEAR_LIST[@]}" | xargs -n1 -P"$LANES" -I{} bash -c 'prep_year "$@"' _ {}
say "Shared SJE preparation complete."

# ==============================================================================
# CONFIGURATION 1: Monthly IL
# ==============================================================================
if [[ "$CONFIGS" == *"monthly_il"* ]]; then
  say "=== CONFIGURATION 1: Monthly Instrument Ledger ==="
  CFG_ROOT="$ROOT/config_monthly_il"
  mkdir -p "$CFG_ROOT"
  
  # Step 3 Posting (Monthly)
  for y in "${YEAR_LIST[@]}"; do
    mkdir -p "$CFG_ROOT/FY$y"
    # Link or copy merged SJE inputs
    ln -sf "$PREP_DIR/FY$y"/SortedJEFY* "$CFG_ROOT/FY$y/"
    start=$(date +%s); rc=0
    bash "$SCRIPT_DIR/with_job_slot.sh" "post_monthly_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.ledger.LedgerApp --step 3 \
      --outPath "$CFG_ROOT/FY$y" --year "$y" --periodGranularity monthly \
      > "$LOGS/post_monthly_fy$y.log" 2>&1 || rc=$?
    end=$(date +%s)
    record_metric "monthly_il" "post" "$y" "$start" "$end" "$([[ $rc -eq 0 ]] && echo success || echo failed)"
  done

  # Step 5v Views Reporting (reads presorted posting outputs directly)
  view_inputs=""
  for y in "${YEAR_LIST[@]}"; do view_inputs+="${view_inputs:+,}$CFG_ROOT/FY$y"; done
  start=$(date +%s); rc=0
  bash "$SCRIPT_DIR/run_reporting.sh" --inPaths "$view_inputs" --outPath "$CFG_ROOT/REPORT" \
    --workers "$REPORT_WORKERS" --vendorMaster "$VENDOR_MASTER" --refPath "$REPO/data" \
    > "$LOGS/reporting_monthly_il.log" 2>&1 || rc=$?
  end=$(date +%s)
  record_metric "monthly_il" "reporting_views" "all" "$start" "$end" "$([[ $rc -eq 0 ]] && echo success || echo failed)"
  say "Configuration 1 (Monthly IL) complete."
fi

# ==============================================================================
# CONFIGURATION 2: Annual IL (with FY Period Override from Monthly SJEs)
# ==============================================================================
if [[ "$CONFIGS" == *"annual_il"* ]]; then
  say "=== CONFIGURATION 2: Annual Instrument Ledger (FY Period Override) ==="
  CFG_ROOT="$ROOT/config_annual_il"
  mkdir -p "$CFG_ROOT"
  
  # Step 3 Posting with FY Period Override
  for y in "${YEAR_LIST[@]}"; do
    mkdir -p "$CFG_ROOT/FY$y"
    ln -sf "$PREP_DIR/FY$y"/SortedJEFY* "$CFG_ROOT/FY$y/"
    start=$(date +%s); rc=0
    bash "$SCRIPT_DIR/with_job_slot.sh" "post_annual_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.ledger.LedgerApp --step 3 \
      --outPath "$CFG_ROOT/FY$y" --year "$y" --periodGranularity annual \
      > "$LOGS/post_annual_fy$y.log" 2>&1 || rc=$?
    end=$(date +%s)
    record_metric "annual_il" "post_annual_override" "$y" "$start" "$end" "$([[ $rc -eq 0 ]] && echo success || echo failed)"
  done

  say "Configuration 2 (Annual IL) complete."
fi

# ==============================================================================
# CONFIGURATION 3: Left Wall (Source Replay / Zero-IL)
# ==============================================================================
if [[ "$CONFIGS" == *"left_wall"* ]]; then
  say "=== CONFIGURATION 3: Left Wall (Source Replay / Zero-IL) ==="
  CFG_ROOT="$ROOT/config_left_wall"
  mkdir -p "$CFG_ROOT"

  # Direct streaming aggregation from monthly SJEs without derived ledgers
  view_inputs=""
  for y in "${YEAR_LIST[@]}"; do view_inputs+="${view_inputs:+,}$PREP_DIR/FY$y"; done
  start=$(date +%s); rc=0
  bash "$SCRIPT_DIR/with_job_slot.sh" "left_wall_views" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
    org.universalledger.foundation.va.ledger.LedgerApp --step 5v \
    --inPaths "$view_inputs" --outPath "$CFG_ROOT/VIEWS" --year "${YEAR_LIST[${#YEAR_LIST[@]}-1]}" \
    --reportProfile standard \
    > "$LOGS/left_wall_views.log" 2>&1 || rc=$?
  end=$(date +%s)
  record_metric "left_wall" "source_replay_views" "all" "$start" "$end" "$([[ $rc -eq 0 ]] && echo success || echo failed)"
  say "Configuration 3 (Left Wall) complete."
fi

# ==============================================================================
# CONFIGURATION 4: Right Wall (GL Balances + Permutations)
# ==============================================================================
if [[ "$CONFIGS" == *"right_wall"* ]]; then
  say "=== CONFIGURATION 4: Right Wall (GL Step 20 + Permutations Step 21) ==="
  CFG_ROOT="$ROOT/config_right_wall"
  mkdir -p "$CFG_ROOT"

  for y in "${YEAR_LIST[@]}"; do
    mkdir -p "$CFG_ROOT/FY$y"
    start=$(date +%s); rc=0
    bash "$SCRIPT_DIR/with_job_slot.sh" "gl_post_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.ledger.LedgerApp --step 20 \
      --inPath "$PREP_DIR/FY$y" --outPath "$CFG_ROOT/FY$y" --year "$y" \
      > "$LOGS/gl_post_fy$y.log" 2>&1 || rc=$?
    
    if [[ $rc -eq 0 ]]; then
      bash "$SCRIPT_DIR/with_job_slot.sh" "permutations_fy$y" java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" \
        org.universalledger.foundation.va.ledger.LedgerApp --step 21 \
        --inPath "$PREP_DIR/FY$y" --outPath "$CFG_ROOT/FY$y" --year "$y" \
        > "$LOGS/permutations_fy$y.log" 2>&1 || rc=$?
    fi
    end=$(date +%s)
    record_metric "right_wall" "gl_and_permutations" "$y" "$start" "$end" "$([[ $rc -eq 0 ]] && echo success || echo failed)"
  done
  say "Configuration 4 (Right Wall) complete."
fi

say "=============================================================================="
say "All requested configurations complete. Metrics written to: $METRICS_FILE"
say "=============================================================================="
