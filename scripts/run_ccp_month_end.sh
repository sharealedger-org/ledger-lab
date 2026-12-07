#!/usr/bin/env bash
# Build or publish a range-local monthly close package. Publication uses only checksum receipts.
set -euo pipefail
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
mode=${1:?mode}
out=${2:?output}
from=${3:?first month}
until=${4:?exclusive month}
ranges=${5:?ranges}
lanes=${6:?lanes}
shift 6
[[ "$out" == /* && "$from" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ &&
   "$until" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ && "$from" < "$until" &&
   "$ranges" =~ ^[1-9][0-9]?$ && "$lanes" =~ ^[1-9][0-9]?$ && $# -ge 1 ]]
case "$mode" in
  reconstruct) [[ $# -eq 1 ]]; catalogs="$1" ;;
  publish) batches=("$@") ;;
  *) exit 2 ;;
esac
[[ ! -e "$out" ]]
pending="$out.attempt"
mkdir "$pending"
if [[ "$mode" == reconstruct ]]; then
  run_range() {
    local id="$1"
    bash "$script_dir/with_job_slot.sh" "month_end_$id" java -Xms256m -Xmx1024m \
      -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.MonthEndReconstruction \
      --catalogRoots "$catalogs" --fromMonth "$from" --untilMonth "$until" \
      --ipidPartition "$id" --rangeCount "$ranges" --outPath "$pending/$id" > "$pending/$id.log" 2>&1 || return 255
  }
  export script_dir catalogs from until ranges pending VA_PIPELINE_CLASSPATH
  export -f run_range
  for ((id=0;id<ranges;id++)); do printf '%s\0' "$id"; done |
    xargs -0 -n 1 -P "$lanes" bash -c 'run_range "$1"' _
else
  for batch in "${batches[@]}"; do
    [[ "$(cat "$batch/STATUS")" == complete ]]
  done
fi
printf 'ipid_partition,month,sha256\n' > "$pending/close_receipts.csv"
for ((id=0;id<ranges;id++)); do
  mkdir -p "$pending/$id"
  year=$((10#${from%-*}))
  month=$((10#${from#*-}))
  while :; do
    calendar=$(printf '%04d-%02d' "$year" "$month")
    [[ "$calendar" != "$until" ]] || break
    target="$pending/$id/$calendar/monthly_close.csv"
    if [[ "$mode" == publish ]]; then
      source_file=""
      for batch in "${batches[@]}"; do
        candidate="$batch/$id/$calendar/monthly_close.csv"
        if [[ -f "$candidate" ]]; then
          [[ -z "$source_file" ]]
          source_file="$candidate"
        fi
      done
      [[ -n "$source_file" ]] || { echo "Missing close for range $id month $calendar" >&2; exit 1; }
      mkdir "$pending/$id/$calendar"
      ln "$source_file" "$target"
      ln "$source_file.sha256" "$target.sha256"
    fi
    [[ -s "$target" ]]
    digest=$(cat "$target.sha256")
    [[ "$digest" =~ ^[0-9a-f]{64}$ ]]
    printf '%s,%s,%s\n' "$id" "$calendar" "$digest" >> "$pending/close_receipts.csv"
    month=$((month+1))
    if ((month==13)); then month=1; year=$((year+1)); fi
  done
done
printf 'PASS\n' > "$pending/MONTH_END_COMPLETE"
mv "$pending" "$out"
