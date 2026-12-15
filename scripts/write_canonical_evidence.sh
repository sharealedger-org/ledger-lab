#!/usr/bin/env bash
# Write the first canonical evidence bundle for a completed VA fixture run.

set -euo pipefail

RUN_ID=""
RUN_TIMESTAMP=""
IN_PATH=""
OUT_PATH=""
YEARS=""
STEPS=""
CURVE=""
CONFIG_DESC=""
START_EPOCH=""
END_EPOCH=""
TOTAL_COMPUTE_S=""
LOG_FILE=""
WORKLOAD_PROFILE="legacy"
MATERIALIZATION_PROFILE="unspecified"
PERIOD_GRANULARITY="annual"
IL_LAYOUT="legacy"
STATUS="complete"
LDGR_ROW_COUNT="0"
LDGR_FILE_BYTES="0"
VIEW_FILE_BYTES="0"
PERMUTATION_ROWS="0"
PERMUTATION_CAPACITY="0"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --run-id) RUN_ID="$2"; shift 2 ;;
    --run-timestamp) RUN_TIMESTAMP="$2"; shift 2 ;;
    --in-path) IN_PATH="$2"; shift 2 ;;
    --out-path) OUT_PATH="$2"; shift 2 ;;
    --years) YEARS="$2"; shift 2 ;;
    --steps) STEPS="$2"; shift 2 ;;
    --curve) CURVE="$2"; shift 2 ;;
    --config) CONFIG_DESC="$2"; shift 2 ;;
    --start-epoch) START_EPOCH="$2"; shift 2 ;;
    --end-epoch) END_EPOCH="$2"; shift 2 ;;
    --compute-seconds) TOTAL_COMPUTE_S="$2"; shift 2 ;;
    --log-file) LOG_FILE="$2"; shift 2 ;;
    --workload-profile) WORKLOAD_PROFILE="$2"; shift 2 ;;
    --materialization-profile) MATERIALIZATION_PROFILE="$2"; shift 2 ;;
    --period-granularity) PERIOD_GRANULARITY="$2"; shift 2 ;;
    --il-layout) IL_LAYOUT="$2"; shift 2 ;;
    --ldgr-row-count) LDGR_ROW_COUNT="$2"; shift 2 ;;
    --ldgr-file-bytes) LDGR_FILE_BYTES="$2"; shift 2 ;;
    --view-file-bytes) VIEW_FILE_BYTES="$2"; shift 2 ;;
    --permutation-rows) PERMUTATION_ROWS="$2"; shift 2 ;;
    --permutation-capacity) PERMUTATION_CAPACITY="$2"; shift 2 ;;
    --status) STATUS="$2"; shift 2 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

JOURNAL_SORT_KEY="instrument,ledger,journal,book,agency,fund,object,product,nominal,alt,currency-source,currency-type-source,currency-target,currency-type-target,fiscal-period"
JOURNAL_SORT_SPEC="SortedJE"
if [[ "$IL_LAYOUT" == expanded ]]; then
  JOURNAL_SORT_KEY="instrument,contract,commitment,event-type,${JOURNAL_SORT_KEY#instrument,}"
  JOURNAL_SORT_SPEC="SortedJEExpanded"
fi

for required_value in RUN_ID RUN_TIMESTAMP IN_PATH OUT_PATH YEARS STEPS START_EPOCH END_EPOCH TOTAL_COMPUTE_S LOG_FILE; do
  if [[ -z "${!required_value}" ]]; then
    echo "Missing required option for $required_value" >&2
    exit 1
  fi
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
METRICS_ROOT="${OUT_PATH%/}/metrics"
mkdir -p "$METRICS_ROOT"

csv_quote() {
  local value="${1//\"/\"\"}"
  printf '"%s"' "$value"
}

append_csv_row() {
  local output_file="$1"
  shift
  local row=""
  local value
  for value in "$@"; do
    [[ -z "$row" ]] || row+=","
    row+="$(csv_quote "$value")"
  done
  printf '%s\n' "$row" >> "$output_file"
}

init_file() {
  local file="$1"
  local header="$2"
  [[ -f "$file" ]] || printf '%s\n' "$header" > "$file"
}

file_rows() {
  local file="$1"
  [[ -f "$file" ]] && { wc -l < "$file" | tr -d ' '; } || printf '0\n'
}

file_data_rows() {
  local file="$1" n
  if [[ -f "$file" ]]; then
    n=$(wc -l < "$file" | tr -d ' '); printf '%s\n' "$(( ${n:-0} > 0 ? ${n:-0} - 1 : 0 ))"
  else
    printf '0\n'
  fi
}

file_bytes() {
  local file="$1"
  [[ -f "$file" ]] && wc -c < "$file" | tr -d ' ' || printf '0\n'
}

file_checksum() {
  local file="$1"
  if [[ "$IL_LAYOUT" == expanded && "$(basename "$file")" =~ ^LDGR[0-9]{4}\.csv$ ]] ||
      [[ "$(basename "$file")" =~ ^SortedJEFY[0-9]{2}merged\.csv$ && -f "$file.sha256" ]]; then
    local digest
    digest="$(cat "$file.sha256")"
    [[ "$digest" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid expanded ledger checksum: $file.sha256" >&2; return 1; }
    printf '%s\n' "$digest"
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$file" | awk '{print $1}'
  elif command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file" | awk '{print $1}'
  else
    printf 'unavailable\n'
  fi
}

RUN_END_TIMESTAMP="$(date '+%Y-%m-%d %H:%M:%S')"
WALL_SECONDS=$((END_EPOCH - START_EPOCH))
GIT_REVISION="$(git -C "$REPO_ROOT" rev-parse HEAD 2>/dev/null || printf 'unknown')"
HOST_ID="$(hostname 2>/dev/null || printf 'unknown')"
OS_VERSION="$(uname -srm 2>/dev/null || printf 'unknown')"

RUN_MANIFEST="$METRICS_ROOT/run_manifest.csv"
PROCESS_METRICS="$METRICS_ROOT/process_metrics.csv"
PARTITION_CATALOG="$METRICS_ROOT/partition_catalog.csv"
RECONCILIATIONS="$METRICS_ROOT/reconciliation_results.csv"
SORT_EVENTS="$METRICS_ROOT/sort_events.csv"
SJE_ENGINE_METRICS="$METRICS_ROOT/sje_engine_metrics.csv"

init_file "$RUN_MANIFEST" 'run_id,experiment_id,experiment_version,point_id,workload_profile,materialization_profile,period_granularity,curve,configuration_hash,rules_hash,viewspec_hash,input_snapshot_id,git_revision,engine_version,host_id,os_version,java_version,scala_version,start_time,end_time,wall_seconds,status,replicate_number,ldgr_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity'
init_file "$PROCESS_METRICS" 'run_id,process_id,parent_process_id,layer,process_name,engine_name,input_partition_ids,output_partition_ids,ckb_process_id,pass_id,start_time,end_time,wall_seconds,cpu_user_seconds,cpu_system_seconds,cpu_total_seconds,peak_rss_bytes,peak_jvm_heap_bytes,pageins,context_switches,input_rows,input_bytes,output_rows,output_bytes,spill_bytes,status,peak_memory_footprint_bytes'
init_file "$PARTITION_CATALOG" 'run_id,partition_id,partition_type,logical_layer,producer_process_id,parent_partition_ids,path,row_count,byte_count,checksum,sorted,sort_spec_id,first_key,last_key,min_period,max_period,created_at'
init_file "$RECONCILIATIONS" 'run_id,check_id,scope,partition_id,expected_value,actual_value,delta,rows_checked,status,failure_reason'
if [[ ",$STEPS," == *,12,* ]]; then
  init_file "$SJE_ENGINE_METRICS" 'run_id,engine_id,engine_version,process_id,input_partition_id,output_partition_id,engine_class,requires_history,source_sje_rows,generated_sje_rows,generated_journal_groups,balanced_groups,unbalanced_groups,amount_delta,lineage_coverage,rule_set_id,rule_version,elapsed_seconds,status'
fi
init_file "$SORT_EVENTS" 'run_id,sort_id,process_id,pass_id,input_partition_id,output_partition_id,sort_spec_id,sort_spec_hash,sort_key,input_rows,output_rows,input_bytes,output_bytes,chunk_size,spill_file_count,spill_bytes,peak_memory_bytes,elapsed_seconds,status'

append_csv_row "$RUN_MANIFEST" \
  "$RUN_ID" "legacy-va" "1" "$CURVE-$CONFIG_DESC" "$WORKLOAD_PROFILE" "$MATERIALIZATION_PROFILE" \
  "$PERIOD_GRANULARITY" "$CURVE" "" "" "" "" \
  "$GIT_REVISION" "" "$HOST_ID" "$OS_VERSION" "" "2.12.20" "$RUN_TIMESTAMP" \
  "$RUN_END_TIMESTAMP" "$WALL_SECONDS" "$STATUS" "1" \
  "$LDGR_ROW_COUNT" "$LDGR_FILE_BYTES" "$VIEW_FILE_BYTES" "$PERMUTATION_ROWS" "$PERMUTATION_CAPACITY"

append_partition() {
  local partition_id="$1" partition_type="$2" logical_layer="$3"
  local producer="$4" parents="$5" path="$6" rows="$7" sorted="$8" sort_spec="$9"
  local first_key="${10:-}" last_key="${11:-}"
  [[ -f "$path" ]] || return 0
  local digest
  digest="$(file_checksum "$path")" || return 1
  append_csv_row "$PARTITION_CATALOG" "$RUN_ID" "$partition_id" "$partition_type" \
    "$logical_layer" "$producer" "$parents" "$path" "$rows" "$(file_bytes "$path")" \
    "$digest" "$sorted" "$sort_spec" "$first_key" "$last_key" "" "" "$RUN_END_TIMESTAMP"
}

result_value() {
  local step_result="$1" field="$2"
  printf '%s\n' "$step_result" | awk -v key="$field" '{
    for (i = 1; i <= NF; i++) {
      if (index($i, key "=") == 1) {
        sub(/^[^=]*=/, "", $i)
        print $i
        exit
      }
    }
  }'
}

append_process() {
  local step="$1" year="$2" short_year="${year: -2}"
  local process_id="${RUN_ID}-step${step}-fy${short_year}"
  local input_file="" output_file="" input_partition="" output_partition=""
  local input_rows="" output_rows="" input_bytes="" output_bytes=""
  local divisor_file="" divisor_partition=""
  case "$step" in
    ttl)
      # TTL writes multiple monthly SortedJE files; no single input/output file
      input_partition="raw_apa_fy${short_year}"
      output_partition="sje_apa_fy${short_year}"
      # Sum rows and bytes across all monthly output files
      output_rows=0
      output_bytes=0
      for sje_f in "$OUT_PATH/SortedJEFY${short_year}_"*"_exp.csv" \
                   "$OUT_PATH/SortedJEFY${short_year}q"*"exp.csv"; do
        [[ -f "$sje_f" ]] || continue
        output_rows=$(( output_rows + $(file_data_rows "$sje_f") ))
        output_bytes=$(( output_bytes + $(file_bytes "$sje_f") ))
      done
      ;;
    2)
      input_file="$IN_PATH/FY${short_year}q1exp.txt"
      output_file="$OUT_PATH/SortedJEFY${short_year}q1exp.csv"
      input_partition="raw_fy${short_year}q1exp"
      output_partition="sje_fy${short_year}q1exp"
      input_rows="$(file_data_rows "$input_file")"
      output_rows="$(file_rows "$output_file")"
      ;;
    2p)
      input_file="$IN_PATH/poData/VA_opendata_FY20${short_year}.txt"
      output_file="$OUT_PATH/SortedJEFY${short_year}q1PO.csv"
      input_partition="raw_po_fy${short_year}"
      output_partition="sje_po_fy${short_year}q1"
      input_rows="$(file_data_rows "$input_file")"
      output_rows="$(file_rows "$output_file")"
      ;;
    2m)
      output_file="$OUT_PATH/SortedJEFY${short_year}merged.csv"
      input_partition="sje_fy${short_year}q1exp;sje_po_fy${short_year}q1"
      output_partition="sje_merged_fy${short_year}"
      input_rows="0"
      ;;
    3)
      input_file="$OUT_PATH/SortedJEFY${short_year}q1exp.csv"
      output_file="$OUT_PATH/LDGR20${short_year}.csv"
      input_partition="sje_fy${short_year}q1exp"
      if [[ -f "$OUT_PATH/SortedJEFY${short_year}merged.csv" && ",$STEPS," != *,12,* ]]; then
        input_file="$OUT_PATH/SortedJEFY${short_year}merged.csv"
        input_partition="sje_merged_fy${short_year}"
      elif [[ ",$STEPS," == *,12,* ]]; then
        input_file="$OUT_PATH/SortedJEFY${short_year}_FXR.csv"
        input_partition="generated_sje_currency_reval_fy${short_year}"
      fi
      output_partition="ledger_fy20${short_year}"
      ;;
    5v)
      # Step 5v reads SortedJE stream; produces four analytical view files
      if [[ ",$STEPS," == *,2m,* ]]; then
        input_file="$OUT_PATH/SortedJEFY${short_year}merged.csv"
        input_partition="sje_merged_fy${short_year}"
      else
        input_file="$OUT_PATH/SortedJEFY${short_year}q1exp.csv"
        input_partition="sje_fy${short_year}q1exp"
      fi
      output_file="$OUT_PATH/view_monthly_order_volume.csv"
      output_partition="views_fy${short_year}"
      input_rows="$(file_rows "$input_file")"
      output_rows="$(( $(file_data_rows "$OUT_PATH/view_monthly_order_volume.csv") \
                      + $(file_data_rows "$OUT_PATH/view_vendor_year_survival.csv") \
                      + $(file_data_rows "$OUT_PATH/view_agency_year_commodity_mix.csv") \
                      + $(file_data_rows "$OUT_PATH/view_agency_year_payment_totals.csv") \
                      + $(file_data_rows "$OUT_PATH/view_vendor_year_events.csv") ))"
      ;;
    6)
      input_file="$OUT_PATH/LDGR20${short_year}.csv"
      output_file="$OUT_PATH/ALLOC_SJE20${short_year}.csv"
      input_partition="ledger_fy20${short_year}"
      output_partition="generated_sje_alloc_fy${short_year}"
      divisor_file="$IN_PATH/AllocationDivisors_FY02_fixture.csv"
      divisor_partition="allocation_divisor_fy02"
      input_rows="$(file_data_rows "$input_file")"
      output_rows="$(file_data_rows "$output_file")"
      ;;
    12)
      input_file="$OUT_PATH/LDGR20${short_year}_OPENING.csv"
      output_file="$OUT_PATH/SortedJEFY${short_year}_FXR.csv"
      input_partition="ledger_opening_fx_fy${short_year}"
      output_partition="generated_sje_currency_reval_fy${short_year}"
      input_rows="$(file_data_rows "$input_file")"
      output_rows="$(file_rows "$output_file")"
      ;;
    20)
      # GLPost: input is all SortedJEFY{shortYr}*.csv; use RESULT line totals
      output_file="$OUT_PATH/GL20${short_year}.csv"
      input_partition="sje_fy${short_year}"
      output_partition="gl_balance_fy20${short_year}"
      output_rows="$(file_data_rows "$output_file")"
      ;;
    21)
      # PermutationGenerator: same input glob as step 20; use RESULT line totals
      output_file="$OUT_PATH/PERM_TBL20${short_year}.csv"
      input_partition="sje_fy${short_year}"
      output_partition="perm_tbl_fy20${short_year}"
      output_rows="$(file_data_rows "$output_file")"
      ;;
    *) return 0 ;;
  esac
  # Only overwrite bytes from files when they are set; ttl pre-computes its own totals.
  [[ -n "$input_file" ]]  && input_bytes="$(file_bytes "$input_file")"
  [[ -n "$output_file" ]] && output_bytes="$(file_bytes "$output_file")"
  step_result="$(grep -E "RESULT step=${step} year=${year} " "$LOG_FILE" | tail -1 || true)"
  step_elapsed="$(result_value "$step_result" elapsed_s)"
  reported_input_rows="$(result_value "$step_result" records_read)"
  reported_output_rows="$(result_value "$step_result" records_written)"
  reported_input_bytes="$(result_value "$step_result" input_bytes)"
  reported_output_bytes="$(result_value "$step_result" output_bytes)"
  [[ "$reported_input_rows" =~ ^[0-9]+$ ]] && input_rows="$reported_input_rows"
  [[ "$reported_output_rows" =~ ^[0-9]+$ ]] && output_rows="$reported_output_rows"
  [[ "$reported_input_bytes" =~ ^[0-9]+$ ]] && input_bytes="$reported_input_bytes"
  [[ "$reported_output_bytes" =~ ^[0-9]+$ ]] && output_bytes="$reported_output_bytes"
  [[ "$step_elapsed" =~ ^[0-9]+$ ]] || step_elapsed=""
  # Three separate measures from the orchestrator's RESOURCE line (see docs/MEASUREMENT_AND_LOGGING.md).
  # A field that is empty in the line stays empty here; nothing is substituted for another measure.
  resource_line="$(grep -E "RESOURCE step=${step} year=${year} " "$LOG_FILE" | tail -1 || true)"
  peak_rss_bytes="$(printf '%s\n' "$resource_line" | sed -nE 's/.*peak_rss_bytes=([0-9]+).*/\1/p')"
  [[ "$peak_rss_bytes" =~ ^[0-9]+$ ]] || peak_rss_bytes=""
  peak_jvm_heap_bytes="$(printf '%s\n' "$resource_line" | sed -nE 's/.*jvm_heap_bytes=([0-9]+).*/\1/p')"
  [[ "$peak_jvm_heap_bytes" =~ ^[0-9]+$ ]] || peak_jvm_heap_bytes=""
  peak_memory_footprint_bytes="$(printf '%s\n' "$resource_line" | sed -nE 's/.*peak_memory_footprint_bytes=([0-9]+).*/\1/p')"
  [[ "$peak_memory_footprint_bytes" =~ ^[0-9]+$ ]] || peak_memory_footprint_bytes=""
  cpu_user_seconds="$(printf '%s\n' "$resource_line" | sed -nE 's/.*cpu_user_seconds=([0-9.]+).*/\1/p')"
  cpu_system_seconds="$(printf '%s\n' "$resource_line" | sed -nE 's/.*cpu_system_seconds=([0-9.]+).*/\1/p')"
  cpu_total_seconds="$(printf '%s\n' "$resource_line" | sed -nE 's/.*cpu_total_seconds=([0-9.]+).*/\1/p')"
  process_layer="02-foundation"
  process_name="step-${step}"
  engine_name="legacy-va"
  if [[ "$step" == "2p" ]]; then
    process_name="po-standardize"
    engine_name="legacy-va-po"
  elif [[ "$step" == "2m" ]]; then
    process_name="merge-payment-po"
    engine_name="legacy-va-merge"
  elif [[ "$step" == "5v" ]]; then
    process_layer="05-perspectives"
    process_name="ckb-views"
    engine_name="ccp3-ckb-views"
  elif [[ "$step" == "6" ]]; then
    process_layer="04-engines"
    process_name="allocation"
    engine_name="legacy-va-allocation"
  elif [[ "$step" == "12" ]]; then
    process_layer="04-engines"
    process_name="currency-revaluation"
    engine_name="booked-currency-revaluation"
  elif [[ "$step" == "20" ]]; then
    process_layer="02-foundation"
    process_name="gl-post"
    engine_name="ccp1-gl-post"
  elif [[ "$step" == "21" ]]; then
    process_layer="02-foundation"
    process_name="permutation-generator"
    engine_name="ccp1-permutation-generator"
  fi
  append_csv_row "$PROCESS_METRICS" "$RUN_ID" "$process_id" "" "$process_layer" \
    "$process_name" "$engine_name" "$input_partition" "$output_partition" "" "$step" \
    "$RUN_TIMESTAMP" "$RUN_END_TIMESTAMP" "$step_elapsed" "$cpu_user_seconds" "$cpu_system_seconds" "$cpu_total_seconds" "$peak_rss_bytes" "$peak_jvm_heap_bytes" "" "" \
    "$input_rows" "$input_bytes" "$output_rows" "$output_bytes" "" "complete" "$peak_memory_footprint_bytes"
  if [[ "$step" == "ttl" ]]; then
    for sje_f in "$OUT_PATH/SortedJEFY${short_year}_"*"_exp.csv" \
                 "$OUT_PATH/SortedJEFY${short_year}q"*"exp.csv"; do
      [[ -f "$sje_f" ]] || continue
      local sje_name
      sje_name="sje_apa_fy${short_year}_$(basename "${sje_f%.csv}")"
      append_partition "$sje_name" "sje" "01-transformation" "$process_id" \
        "$input_partition" "$sje_f" "$(file_data_rows "$sje_f")" "Y" "$JOURNAL_SORT_SPEC"
    done
  elif [[ "$step" == "2" ]]; then
    append_partition "$input_partition" "raw_source" "01-transformation" "$process_id" "" \
      "$input_file" "$input_rows" "" ""
    append_partition "$output_partition" "sje" "02-foundation" "$process_id" "$input_partition" \
      "$output_file" "$output_rows" "Y" "SortedJE"
    append_csv_row "$SORT_EVENTS" "$RUN_ID" "${RUN_ID}-sort-fy${short_year}q1exp" \
      "$process_id" "1" "$input_partition" "$output_partition" "SortedJE" "" \
      "instrument,ledger,journal,book,agency,fund,object,product,nominal,alt,currency-source,currency-type-source,currency-target,currency-type-target,fiscal-period" \
      "$input_rows" "$output_rows" "$input_bytes" "$output_bytes" "200000" "" "" "" \
      "$step_elapsed" "complete"
  elif [[ "$step" == "2p" ]]; then
    append_partition "$input_partition" "raw_source" "01-transformation" "$process_id" "" \
      "$input_file" "$input_rows" "" ""
    append_partition "$output_partition" "sje" "02-foundation" "$process_id" "$input_partition" \
      "$output_file" "$output_rows" "Y" "$JOURNAL_SORT_SPEC"
    append_csv_row "$SORT_EVENTS" "$RUN_ID" "${RUN_ID}-sort-po-fy${short_year}q1" \
      "$process_id" "1" "$input_partition" "$output_partition" "$JOURNAL_SORT_SPEC" "" \
      "$JOURNAL_SORT_KEY" \
      "$input_rows" "$output_rows" "$input_bytes" "$output_bytes" "200000" "" "" "" \
      "$step_elapsed" "complete"
  elif [[ "$step" == "2m" ]]; then
    append_partition "$output_partition" "sje" "02-foundation" "$process_id" "$input_partition" \
      "$output_file" "$output_rows" "Y" "$JOURNAL_SORT_SPEC"
    append_csv_row "$SORT_EVENTS" "$RUN_ID" "${RUN_ID}-sort-merged-fy${short_year}" \
      "$process_id" "1" "$input_partition" "$output_partition" "$JOURNAL_SORT_SPEC" "" \
      "$JOURNAL_SORT_KEY" \
      "0" "$output_rows" "0" "$output_bytes" "200000" "" "" "" \
      "$step_elapsed" "complete"
  elif [[ "$step" == "5v" ]]; then
    for view_file in \
        view_monthly_order_volume.csv \
        view_vendor_year_survival.csv \
        view_agency_year_commodity_mix.csv \
        view_agency_year_payment_totals.csv \
        view_vendor_year_events.csv; do
      local vpath="$OUT_PATH/$view_file"
      local vname="${view_file%.csv}_fy${short_year}"
      [[ -f "$vpath" ]] && append_partition "$vname" "analytical_view" "05-perspectives" \
        "$process_id" "$input_partition" "$vpath" "$(file_data_rows "$vpath")" "" ""
    done
  elif [[ "$step" == "3" ]]; then
    if [[ "$IL_LAYOUT" == expanded ]]; then
      append_partition "$output_partition" "ledger_master" "03-instrument-ledger" "$process_id" \
        "$input_partition" "$output_file" "$output_rows" "Y" "ExpandedIL" \
        "$(result_value "$step_result" first_ipid)" "$(result_value "$step_result" last_ipid)"
    else
      append_partition "$output_partition" "ledger_master" "03-instrument-ledger" "$process_id" \
        "$input_partition" "$output_file" "$output_rows" "" ""
    fi
    if [[ -s "$OUT_PATH/fused_posting_controls.csv" ]]; then
      local aux kind file prefix count
      for aux in gl permutation; do
        case "$aux" in
          gl) kind=gl_balance; file=GL20; prefix=gl_balance ;;
          permutation) kind=permutation_table; file=PERM_TBL20; prefix=perm_tbl ;;
        esac
        count=$(awk -F, -v key="${aux}_rows_emitted" '{gsub(/"/, "", $1); if ($1==key) {gsub(/"/,"",$3); print $3; exit}}' "$OUT_PATH/fused_posting_controls.csv")
        [[ "$count" =~ ^[0-9]+$ ]] || continue
        append_partition "${prefix}_fy20$short_year" "$kind" "02-foundation" "$process_id" \
          "$input_partition" "$OUT_PATH/$file$short_year.csv" "$count" "" ""
      done
    fi
  elif [[ "$step" == "20" ]]; then
    append_partition "$output_partition" "gl_balance" "02-foundation" "$process_id" \
      "$input_partition" "$output_file" "$output_rows" "" ""
  elif [[ "$step" == "21" ]]; then
    append_partition "$output_partition" "permutation_table" "02-foundation" "$process_id" \
      "$input_partition" "$output_file" "$output_rows" "" ""
  elif [[ "$step" == "12" ]]; then
    append_partition "$input_partition" "ledger_master" "03-instrument-ledger" "" "" \
      "$input_file" "$input_rows" "" ""
    append_partition "$output_partition" "generated_sje" "04-engines" "$process_id" \
      "$input_partition" "$output_file" "$output_rows" "Y" "SortedJE"
    engine_result="$(grep -E "RESULT step=12 year=${year} " "$LOG_FILE" | tail -1 || true)"
    append_csv_row "$SJE_ENGINE_METRICS" "$RUN_ID" "currency-revaluation" "1" \
      "$process_id" "$input_partition" "$output_partition" "CURRENCY_REVALUATION" "Y" \
      "0" "$output_rows" "$(result_value "$engine_result" generated_groups)" \
      "$(result_value "$engine_result" balanced_groups)" \
      "$(result_value "$engine_result" unbalanced_groups)" \
      "$(result_value "$engine_result" amount_delta)" "1.0" \
      "$(result_value "$engine_result" rule_set_id)" \
      "$(result_value "$engine_result" rule_version)" "$step_elapsed" "complete"
    append_csv_row "$SORT_EVENTS" "$RUN_ID" "${RUN_ID}-sort-fxr-fy${short_year}" \
      "$process_id" "1" "${output_partition}_unsorted_stream" "$output_partition" \
      "SortedJE" "" \
      "instrument,ledger,journal,book,agency,fund,object,product,nominal,alt,currency-source,currency-type-source,currency-target,currency-type-target,fiscal-period" \
      "$output_rows" "$output_rows" "$output_bytes" "$output_bytes" "200000" \
      "$(result_value "$engine_result" spills)" "" "" "$step_elapsed" "complete" \
      "engine-generated-sje-order" "generated_sje"
  else
    append_partition "$divisor_partition" "allocation_divisor" "04-engines" "$process_id" "" \
      "$divisor_file" "$(($(file_rows "$divisor_file") - 1))" "" ""
    append_partition "$output_partition" "generated_sje" "04-engines" "$process_id" \
      "$input_partition;$divisor_partition" "$output_file" "$output_rows" "" ""
    sorted_output="$OUT_PATH/SortedJEFY${short_year}_ALLOC.csv"
    append_partition "sorted_sje_alloc_fy${short_year}" "generated_sje" "04-engines" "$process_id" \
      "$output_partition" "$sorted_output" "$(file_data_rows "$sorted_output")" "Y" "SortedJE"
    append_partition "ledger_fy20${short_year}_after_allocation" "ledger_master" "03-instrument-ledger" \
      "$process_id" "$output_partition" "$OUT_PATH/LDGR20${short_year}.csv" \
      "$(($(file_rows "$OUT_PATH/LDGR20${short_year}.csv") - 1))" "" ""
    if [[ -f "$sorted_output" ]]; then
      append_csv_row "$SORT_EVENTS" "$RUN_ID" "${RUN_ID}-sort-fy${short_year}-alloc" \
        "$process_id" "1" "$output_partition" "sorted_sje_alloc_fy${short_year}" "SortedJE" "" \
        "instrument,ledger,journal,book,agency,fund,object,product,nominal,alt,currency-source,currency-type-source,currency-target,currency-type-target,fiscal-period" \
        "$output_rows" "$(file_data_rows "$sorted_output")" "$(file_bytes "$output_file")" "$(file_bytes "$sorted_output")" \
        "200000" "" "" "" "$step_elapsed" "complete"
    fi
  fi
}

append_control() {
  local check_id="$1" partition_id="$2" expected="$3" actual="$4" rows="$5"
  local delta status
  delta=$(awk -v expected="$expected" -v actual="$actual" 'BEGIN { printf "%.2f", actual - expected }')
  status=$(awk -v delta="$delta" 'BEGIN { print (delta < -0.01 || delta > 0.01) ? "FAIL" : "PASS" }')
  append_csv_row "$RECONCILIATIONS" "$RUN_ID" "$check_id" "fixture" "$partition_id" \
    "$expected" "$actual" "$delta" "$rows" "$status" ""
}

IFS=',' read -ra YEAR_LIST <<< "$YEARS"
IFS=',' read -ra STEP_LIST <<< "$STEPS"
for year in "${YEAR_LIST[@]}"; do
  for step in "${STEP_LIST[@]}"; do
    append_process "$step" "$year"
  done
  short_year="${year: -2}"
  sorted_file="$OUT_PATH/SortedJEFY${short_year}q1exp.csv"
  [[ -f "$sorted_file" ]] || sorted_file="$OUT_PATH/SortedJEFY${short_year}merged.csv"
  ledger_file="$OUT_PATH/LDGR20${short_year}.csv"
  if [[ -f "$sorted_file" ]]; then
    append_control "sje_balance" "$(basename "$sorted_file" .csv)" "0" \
      "$(awk -F',' '{ total += $26 } END { printf "%.2f", total }' "$sorted_file")" \
      "$(file_rows "$sorted_file")"
  fi
  if [[ -f "$ledger_file" ]]; then
    opening_ledger="$OUT_PATH/LDGR20${short_year}_OPENING.csv"
    if [[ ",$STEPS," == *,12,* && -f "$opening_ledger" ]]; then
      append_control "currency_revaluation_posting_conservation" "ledger_fy20${short_year}" \
        "$(awk -F',' 'NR > 1 { total += $20 } END { printf "%.2f", total }' "$opening_ledger")" \
        "$(awk -F',' 'NR > 1 { total += $20 } END { printf "%.2f", total }' "$ledger_file")" \
        "$(($(file_rows "$ledger_file") - 1))"
    else
      append_control "ledger_balance" "ledger_fy20${short_year}" "0" \
        "$(awk -F',' 'NR > 1 { total += $20 } END { printf "%.2f", total }' "$ledger_file")" \
        "$(($(file_rows "$ledger_file") - 1))"
    fi
  fi
  allocation_file="$OUT_PATH/ALLOC_SJE20${short_year}.csv"
  if [[ -f "$allocation_file" ]]; then
    append_control "allocation_sje_balance" "generated_sje_alloc_fy${short_year}" "0" \
      "$(awk -F',' 'NR > 1 { total += $26 } END { printf "%.2f", total }' "$allocation_file")" \
      "$(($(file_rows "$allocation_file") - 1))"
  fi
  revaluation_file="$OUT_PATH/SortedJEFY${short_year}_FXR.csv"
  if [[ -f "$revaluation_file" ]]; then
    append_control "currency_revaluation_sje_balance" "generated_sje_currency_reval_fy${short_year}" "0" \
      "$(awk -F',' '{ total += $26 } END { printf "%.2f", total }' "$revaluation_file")" \
      "$(file_rows "$revaluation_file")"
  fi
  next_divisor_file="$OUT_PATH/AllocationDivisors_FY03_after_allocation.csv"
  if [[ -f "$next_divisor_file" ]]; then
    append_partition "allocation_divisor_fy03_after_allocation" "allocation_divisor" "04-engines" \
      "${RUN_ID}-step6-fy${short_year}" "generated_sje_alloc_fy${short_year}" "$next_divisor_file" \
      "$(($(file_rows "$next_divisor_file") - 1))" "" ""
  fi
done

summary_resource="$(grep -E 'RESOURCE step=21s years=' "$LOG_FILE" | tail -1 || true)"
if [[ -n "$summary_resource" ]]; then
  append_csv_row "$PROCESS_METRICS" "$RUN_ID" "${RUN_ID}-step21s" "" "02-foundation" \
    "permutation-summary" "legacy-va" "" "" "" "" "" "" \
    "$(result_value "$summary_resource" elapsed_s)" \
    "$(result_value "$summary_resource" cpu_user_seconds)" \
    "$(result_value "$summary_resource" cpu_system_seconds)" \
    "$(result_value "$summary_resource" cpu_total_seconds)" \
    "$(result_value "$summary_resource" peak_rss_bytes)" "" "" "" "" "" "" "" "" "complete" ""
fi

printf 'Canonical evidence written to %s\n' "$METRICS_ROOT"
