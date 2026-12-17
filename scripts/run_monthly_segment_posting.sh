#!/usr/bin/env bash
# Post a committed month window independently in each IPID range.
# Usage: [VA_POSTING_RESUME=1] run_monthly_segment_posting.sh OUT CATALOGS FROM_MONTH UNTIL_MONTH RANGES LANES
# VA_POSTING_RESUME=1 continues an existing OUT whose window.csv matches and whose STATUS is not complete: a range with
# posted_months.csv is committed and is kept as is; any other range's directory and .attempt are removed and the range is
# posted again. The caller guarantees the catalogs are the ones the committed ranges were posted from (the driver deletes
# OUT whenever it reruns an upstream stage). Not used with a prior batch.
# VA_CLOSING_STATE=false (corpus day-one flow) posts the IL only: no monthly_close.csv or latest_close.csv is written.
# Default true keeps the CCP carry-forward behaviour. Not used with a prior batch.
set -euo pipefail
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
out=${1:?absolute output directory}
catalogs=${2:?comma separated committed monthly_journal roots}
from=${3:?first calendar month}
until=${4:?exclusive calendar month}
ranges=${5:?configured IPID ranges}
lanes=${6:?lane count}
granularity=${7:-monthly}
right_wall=${8:-false}
prior_batch=${9:-}
: "${VA_PIPELINE_CLASSPATH:?Pinned compiled Scala classpath required}"
[[ "$out" == /* && "$ranges" =~ ^[1-9][0-9]?$ && "$ranges" -le 64 &&
   "$lanes" =~ ^[1-9][0-9]?$ && "$lanes" -le 16 &&
   ( "$granularity" == monthly || "$granularity" == annual ) &&
   ( "$right_wall" == false || ( "$right_wall" == true && "$granularity" == annual ) ) ]]
closing_state=${VA_CLOSING_STATE:-true}
[[ "$closing_state" == true || ( "$closing_state" == false && -z "$prior_batch" ) ]]
resume=${VA_POSTING_RESUME:-0}
[[ "$resume" == 0 || ( "$resume" == 1 && -z "$prior_batch" ) ]]
if [[ "$resume" == 1 ]]; then
  [[ -d "$out" && "$(cat "$out/STATUS")" != complete && "$(cat "$out/window.csv")" == "$granularity,$from,$until,$ranges" ]] ||
    { echo "Cannot resume $out: missing, complete, or a different window" >&2; exit 1; }
  for ((id=0;id<ranges;id++)); do
    [[ -s "$out/$id/posted_months.csv" ]] && continue
    rm -rf "$out/$id" "$out/$id.attempt"
    [[ ! -e "$out/$id.log" ]] || mv "$out/$id.log" "$out/$id.log.prior_$(date +%s)"
  done
else
  mkdir "$out"
fi
if [[ -n "$prior_batch" ]]; then
  [[ "$granularity" == monthly && "$(cat "$prior_batch/STATUS")" == complete ]]
  IFS=, read -r prior_grain prior_from prior_until prior_ranges < "$prior_batch/window.csv"
  [[ "$prior_grain" == monthly && "$prior_until" == "$from" && "$prior_ranges" == "$ranges" ]]
fi
printf '%s,%s,%s,%s\n' "$granularity" "$from" "$until" "$ranges" > "$out/window.csv"
printf 'posting\n' > "$out/STATUS"
trap 'rc=$?; if ((rc)); then printf "failed rc=%s\n" "$rc" > "$out/STATUS"; fi' EXIT
post_range() {
  local id="$1"
  local prior_args=()
  [[ ! -s "$out/$id/posted_months.csv" ]] || { echo "range $id already committed; kept" >&2; return 0; }
  if [[ -n "$prior_batch" ]]; then
    prior_args=(--priorClose "$prior_batch/$id/latest_close.csv")
  fi
  bash "$script_dir/with_job_slot.sh" "monthly_ipid_$id" java -Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m \
    -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.MonthlySegmentPosting \
    --catalogRoots "$catalogs" --fromMonth "$from" --untilMonth "$until" \
    --ipidPartition "$id" --outPath "$out/$id" --periodGranularity "$granularity" \
    --rightWallProducts "$right_wall" --closingState "$closing_state" "${prior_args[@]+"${prior_args[@]}"}" > "$out/$id.log" 2>&1 || return 255
}
export out catalogs from until granularity right_wall prior_batch script_dir closing_state VA_PIPELINE_CLASSPATH
export -f post_range
for ((id=0;id<ranges;id++)); do printf '%s\0' "$id"; done |
  xargs -0 -n 1 -P "$lanes" bash -c 'post_range "$1"' _
printf 'complete\n' > "$out/STATUS"
