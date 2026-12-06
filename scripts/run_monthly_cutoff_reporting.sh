#!/usr/bin/env bash
# Assemble a range-local reporting plan from already committed monthly posting batches.
# Usage: run_monthly_cutoff_reporting.sh OUT REFS FROM UNTIL LANES RANGE_REFS BATCH [...]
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
expected_ranges=""
for batch in "$@"; do
  [[ "$batch" == /* && "$(cat "$batch/STATUS")" == complete ]]
  IFS=, read -r batch_grain batch_from batch_until range_count < "$batch/window.csv"
  [[ "$batch_grain" == "$granularity" && "$range_count" =~ ^[1-9][0-9]?$ ]]
  [[ -z "$expected_ranges" || "$range_count" == "$expected_ranges" ]]
  expected_ranges="$range_count"
  if [[ "$granularity" == annual ]]; then
    [[ "$batch_from" == "$from" && "$batch_until" == "$until" ]]
  fi
done
plan="$out.monthly_plan.tsv"
( set -o noclobber; : > "$plan" )
id=0
synthetic=0
while IFS=$'\t' read -r range ignored vendor contract remitter assignment trailing; do
  [[ "$range" == "$id" && -z "$trailing" && -n "$assignment" ]]
  selected=""
  months=""
  for batch in "$@"; do
    [[ -s "$batch/$id/posted_months.csv" ]]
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
  printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$id" "$selected" "$vendor" "$contract" "$remitter" "$assignment" >> "$plan"
  if [[ "$assignment" != - && -d "$refs/synthetic_histories" ]]; then synthetic=$((synthetic+1)); fi
  id=$((id+1))
done < "$range_refs"
(( id == range_count ))
synthetic_args=()
if (( synthetic != 0 )); then
  (( synthetic == id ))
  synthetic_args=(--syntheticHistories "$refs/synthetic_histories" --syntheticCutoffExclusive "$until-01"
    --syntheticRunDate "$until-01")
fi
exec bash "$script_dir/run_reporting.sh" --partitionPlan "$plan" --lanes "$lanes" \
  --outPath "$out" --refPath "$refs" --maxFeatureKeys 600000 --movementSourceView true \
  --periodGranularity "$granularity" "${synthetic_args[@]+"${synthetic_args[@]}"}"
