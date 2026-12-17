#!/usr/bin/env bash
# Assemble a range-local reporting plan from already committed monthly posting batches.
# Usage: [VA_REPORTING_PHASE=all|extract|reduce] run_monthly_cutoff_reporting.sh OUT REFS FROM UNTIL LANES RANGE_REFS BATCH [...]
# VA_LEDGER_ONLY=true selects the ledger-only extract (see below). VA_REPORTING_PHASE is passed to run_reporting.sh --phase. extract (resume) and reduce reuse OUT.monthly_plan.tsv from the
# first extract phase: reduce does not read the posting batches again; an extract resume rebuilds the plan from them and
# requires it to equal the earlier plan.
# RANGE_REFS is an existing reporting plan used only for its four range-local reference columns.
set -euo pipefail
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
out=${1:?new absolute report path}
refs=${2:?absolute snapshot reference directory}
from=${3:?first calendar month}
until=${4:?exclusive calendar month}
lanes=${5:?lane count}
range_refs=${6:?range reference plan}
shift 6
granularity=monthly
if [[ "${1:-}" == --annual ]]; then
  granularity=annual
  shift
  [[ $# -eq 1 ]]
fi
[[ "$out" == /* && "$refs" == /* && "$from" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ &&
   "$until" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ && "$from" < "$until" && $# -ge 1 ]]
# Per-range commit gate (work item A3). A range's directory is moved into place only after that range has posted
# every month, so `$batch/$id/posted_months.csv` is the range's commit. The batch-level `STATUS == complete` is no
# longer required: a batch still `posting` is accepted, a failed batch is refused, and each range waits (up to
# VA_RANGE_COMMIT_WAIT_SECONDS, default 0 = no wait) for its own commit.
wait_limit=${VA_RANGE_COMMIT_WAIT_SECONDS:-0}
[[ "$wait_limit" =~ ^[0-9]{1,6}$ ]]
wait_range() {
  local batch="$1" id="$2" waited=0 status
  until [[ -s "$batch/$id/posted_months.csv" ]]; do
    status=$(cat "$batch/STATUS" 2>/dev/null || true)
    [[ "$status" == posting ]] || { echo "Range $id is not committed and batch $batch is '${status:-missing}'" >&2; exit 1; }
    (( waited < wait_limit )) || { echo "Range $id did not commit within ${wait_limit}s in $batch" >&2; exit 1; }
    sleep 1; waited=$((waited+1))
  done
}
expected_ranges=""
for batch in "$@"; do
  [[ "$batch" == /* && ( "$(cat "$batch/STATUS")" == complete || "$(cat "$batch/STATUS")" == posting ) ]]
  IFS=, read -r batch_grain batch_from batch_until range_count < "$batch/window.csv"
  [[ "$batch_grain" == "$granularity" && "$range_count" =~ ^[1-9][0-9]?$ ]]
  [[ -z "$expected_ranges" || "$range_count" == "$expected_ranges" ]]
  expected_ranges="$range_count"
  if [[ "$granularity" == annual ]]; then
    [[ "$batch_from" == "$from" && "$batch_until" == "$until" ]]
  fi
done
phase=${VA_REPORTING_PHASE:-all}
[[ "$phase" == all || "$phase" == extract || "$phase" == reduce ]]
plan="$out.monthly_plan.tsv"
build_plan="$plan"
if [[ "$phase" == reduce ]]; then
  [[ -s "$plan" ]] || { echo "reduce needs the earlier plan $plan" >&2; exit 1; }
  build_plan=/dev/null
elif [[ -e "$plan" ]]; then
  [[ "$phase" == extract ]] || { echo "plan exists; choose a new path: $plan" >&2; exit 1; }
  build_plan="$plan.resume.$$"
  ( set -o noclobber; : > "$build_plan" )
else
  ( set -o noclobber; : > "$plan" )
fi
id=0
synthetic=0
while [[ "$phase" != reduce ]] && IFS=$'\t' read -r range ignored vendor contract remitter assignment trailing; do
  [[ "$range" == "$id" && -z "$trailing" && -n "$assignment" ]]
  selected=""
  months=""
  for batch in "$@"; do
    wait_range "$batch" "$id"
    while IFS=, read -r row_range month hash; do
      [[ "$row_range" == "$id" && "$hash" =~ ^[0-9a-f]{64}$ &&
         "$month" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ ]]
      if [[ "$month" < "$from" || "$month" > "$until" || "$month" == "$until" ]]; then
        [[ "$granularity" == monthly ]] || { echo "Annual build contains a month outside the report window" >&2; exit 1; }
        continue
      fi
      [[ " $months " != *" $month "* ]]
      commit="$batch/$id/$month"
      [[ -s "$commit/metrics/run_manifest.csv" ]]
      selected+="${selected:+,}$commit"
      months+=" $month"
    done < <(tail -n +2 "$batch/$id/posted_months.csv")
  done
  [[ -n "$selected" ]] || { echo "No financial inputs in selected window for range $id" >&2; exit 1; }
  if [[ "$granularity" == annual ]]; then
    [[ -s "$1/$id/annual/metrics/run_manifest.csv" ]]
    selected+=",$1/$id/annual"
  fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$id" "$selected" "$vendor" "$contract" "$remitter" "$assignment" >> "$build_plan"
  if [[ "$assignment" != - && -d "$refs/synthetic_histories" ]]; then synthetic=$((synthetic+1)); fi
  id=$((id+1))
done < "$range_refs"
if [[ "$phase" != reduce ]]; then
  (( id == range_count ))
  if [[ "$build_plan" != "$plan" ]]; then
    cmp -s "$build_plan" "$plan" || { echo "Rebuilt plan differs from the earlier plan; refusing to resume" >&2; rm -f "$build_plan"; exit 1; }
    rm -f "$build_plan"
  fi
fi
# Stage 7c views (plan 6b): VA_VENDOR_VIEWS_PARTIAL_KEYS=N turns on --vendorViews true --viewPartialKeys N.
view_args=()
if [[ -n "${VA_VENDOR_VIEWS_PARTIAL_KEYS:-}" ]]; then
  [[ "$VA_VENDOR_VIEWS_PARTIAL_KEYS" =~ ^[1-9][0-9]{0,8}$ ]]
  view_args=(--vendorViews true --viewPartialKeys "$VA_VENDOR_VIEWS_PARTIAL_KEYS")
fi
synthetic_args=()
if (( synthetic != 0 )); then
  (( synthetic == id ))
  synthetic_args=(--syntheticHistories "$refs/synthetic_histories" --syntheticCutoffExclusive "$until-01"
    --syntheticRunDate "$until-01")
fi
# VA_LEDGER_ONLY=true (corpus day-one flow): extract reads LDGR and reference files only; no row-level movement copy
# (--movementSourceView), no SJE input. Default keeps the CCP flow.
source_args=(--movementSourceView true)
if [[ "${VA_LEDGER_ONLY:-false}" == true ]]; then
  [[ -n "${VA_VENDOR_VIEWS_PARTIAL_KEYS:-}" ]] || { echo "VA_LEDGER_ONLY needs VA_VENDOR_VIEWS_PARTIAL_KEYS" >&2; exit 1; }
  # Synthetic reclass histories are an SJE-derived CCP output; the day-one flow does not read them.
  synthetic_args=()
  # One LDGR per month per range (168 for 14 fiscal years) exceeds ReportingPass's default 128-handle bound. Size the bound
  # from the plan (largest input list plus 8 reference files); it stays a bound and fails loudly if the plan outgrows it.
  max_inputs=$(awk -F'\t' '{n = split($2, a, ","); if (n > m) m = n} END {print m + 8}' "$plan")
  [[ "$max_inputs" =~ ^[1-9][0-9]*$ ]] || { echo "Cannot size --maxInputs from $plan" >&2; exit 1; }
  source_args=(--ledgerOnly true --maxInputs "$max_inputs")
fi
exec bash "$script_dir/run_reporting.sh" --partitionPlan "$plan" --lanes "$lanes" --phase "$phase" \
  --outPath "$out" --refPath "$refs" --maxFeatureKeys 600000 "${source_args[@]}" \
  --periodGranularity "$granularity" "${synthetic_args[@]+"${synthetic_args[@]}"}" "${view_args[@]+"${view_args[@]}"}"
