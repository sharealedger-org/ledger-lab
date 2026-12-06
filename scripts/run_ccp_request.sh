#!/usr/bin/env bash
# Evaluate one declared request across IPID ranges, then combine the bounded receipts.
# Usage: run_ccp_request.sh OUT REQUEST_DIR RANGES LANES RETAINED_REPORT FROM UNTIL [FRESH_REPLAY_CATALOGS]
set -euo pipefail
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
out=${1:?new output directory}
request=${2:?request directory containing measure.txt and filters.csv}
ranges=${3:?IPID ranges}
lanes=${4:?concurrent lanes}
retained=${5:?retained report or -}
from=${6:?first month}
until=${7:?exclusive month}
replay=${8:-}
replay_route=${9:-source_replay}
: "${VA_PIPELINE_CLASSPATH:?Pinned compiled Scala classpath required}"
[[ "$out" == /* && "$request" == /* && "$ranges" =~ ^[1-9][0-9]?$ && "$ranges" -le 64 &&
   "$lanes" =~ ^[1-9][0-9]?$ && "$lanes" -le 16 ]]
measure=$(cat "$request/measure.txt")
[[ -s "$request/filters.csv" ]]
if [[ "$retained" != - ]]; then [[ "$(cat "$retained/REPORT_COMPLETE")" == PASS ]]; fi
mkdir "$out"
run_range() {
  local id="$1"
  local inputs=()
  mkdir "$out/$id"
  if [[ "$retained" != - ]]; then
    inputs+=(--retained "$retained/partitions/$id/movement_source_detail.csv")
  fi
  if [[ -n "$replay" ]]; then
    inputs+=(--replayCatalogs "$replay" --fromMonth "$from" --untilMonth "$until" --replayRoute "$replay_route")
  fi
  bash "$script_dir/with_job_slot.sh" "ccp_request_$id" java -Xmx512m -cp "$VA_PIPELINE_CLASSPATH" \
    org.universalledger.foundation.va.ledger.CcpRequest --outPath "$out/$id" \
    --filters "$request/filters.csv" --measure "$measure" --ipidPartition "$id" --rangeCount "$ranges" \
    "${inputs[@]+"${inputs[@]}"}" \
    > "$out/$id.log" 2>&1 || return 255
}
export out request measure retained from until replay replay_route ranges script_dir VA_PIPELINE_CLASSPATH
export -f run_range
for ((id=0;id<ranges;id++)); do printf '%s\0' "$id"; done |
  xargs -0 -n1 -P "$lanes" bash -c 'run_range "$1"' _
java -Xmx256m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.CcpRequest \
  --outPath "$out" --combineRanges "$ranges"
