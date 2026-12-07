#!/usr/bin/env bash
# Pilot financial orchestration for an already admitted synthetic snapshot.
# Usage: run_ccp_pilot.sh INPUTS RECEIPT IDENTITY_MAP RANGE_REFS OUT FIRST_FY LAST_FY CUTOFFS REPEATS RANGES LANES
# CUTOFFS is the ordered CSV schedule whose second column is an exclusive date.
set -euo pipefail
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
inputs=${1:?generated input root}
receipt=${2:?snapshot sha256 receipt}
identity=${3:?opaque identity registry}
range_refs=${4:?committed range-local reference plan}
out=${5:?new absolute output root}
first=${6:?first fiscal year}
last=${7:?last fiscal year}
schedule=${8:?cutoff schedule CSV}
repeats=${9:?number of timing replicates}
ranges=${10:?number of IPID ranges}
lanes=${11:?concurrent lanes}
known_requests=${12:-}
held_back_requests=${13:-}
capacity_forecast=${CCP_PILOT_FORECAST_KIB:-0}
month_end=${CCP_PILOT_MONTH_END:-0}
reuse_preparation=${CCP_COMMITTED_PREPARATION_RUN:-}
: "${VA_PIPELINE_CLASSPATH:?Pinned compiled Scala classpath required}"
[[ "$inputs" == /* && "$out" == /* && -s "$inputs/GENERATION_COMPLETE" && -s "$identity" &&
   "$first" =~ ^20[0-9]{2}$ && "$last" =~ ^20[0-9]{2}$ && "$first" -le "$last" &&
   "$repeats" =~ ^[1-9][0-9]?$ && "$lanes" =~ ^[1-9][0-9]?$ && "$lanes" -le 16 &&
   "$ranges" =~ ^[1-9][0-9]?$ && "$ranges" -le 64 &&
   "$capacity_forecast" =~ ^[0-9]+$ && "$month_end" =~ ^[01]$ ]]
available=$(df -Pk "$(dirname "$out")" | awk 'NR==2{print $4}')
(( available >= 41943040 + capacity_forecast )) ||
  { echo "Disk forecast plus the 40 GiB reserve exceeds free space" >&2; exit 1; }
[[ "$(awk 'END {print NR}' "$range_refs")" == "$ranges" ]]
for file in manifest.csv synthetic_assignments.csv; do
  expected=$(awk -v name="$file" '$2==name {print $1}' "$receipt")
  actual=$(shasum -a 256 "$inputs/$file" | awk '{print $1}')
  [[ "$expected" =~ ^[0-9a-f]{64}$ && "$actual" == "$expected" ]]
done
first_month="$((first-1))-07"
last_month="$last-07"
cutoffs=()
previous="$first_month"
while IFS=, read -r months day; do
  [[ "$months" =~ ^[1-9][0-9]*$ && "$day" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])-01$ ]]
  month=${day%-01}
  [[ "$month" > "$previous" && ( "$month" < "$last_month" || "$month" == "$last_month" ) ]]
  [[ "$months" -eq $(( (10#${month%-*} - (first-1))*12 + 10#${month#*-} - 7 )) ]]
  cutoffs+=("$month")
  previous="$month"
done < <(tail -n +2 "$schedule")
(( ${#cutoffs[@]} > 0 ))
mkdir "$out"
cp "$receipt" "$out/snapshot.sha256"
cp "$schedule" "$out/cutoffs.csv"
printf '%s\n' "$capacity_forecast" > "$out/projected_storage_kib.txt"
awk -F '\t' -v root="$inputs" '
  BEGIN {OFS=FS}
  NF!=6 || $1!=NR-1 {exit 1}
  {
    for (i=3; i<=NF; i++) {
      if ($i=="-") continue
      if ($i !~ /^\//) {
        if ($i !~ /^range_references\/[0-9]+\/[A-Za-z_]+[.]csv$/) exit 1
        $i=root "/" $i
      }
    }
    print
  }
' "$range_refs" > "$out/range_references.tsv"
range_refs="$out/range_references.tsv"
for request_root in "$known_requests" "$held_back_requests"; do
  [[ -z "$request_root" || ( "$request_root" == /* && -d "$request_root" ) ]]
done
printf 'configuration,replicate,cutoff,stage,start_epoch,end_epoch\n' > "$out/times.csv"
stage=admission
trap 'rc=$?; if ((rc)); then printf "failed %s rc=%s\n" "$stage" "$rc" > "$out/STATUS"; fi' EXIT
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi

prepare_year() {
  local fy="$1" short=${1#20}
  local cutoff_args=()
  [[ -z "$source_cutoff" ]] || cutoff_args=(--sourceUntilMonth "$source_cutoff")
  bash "$script_dir/with_job_slot.sh" "ccp_prep_$fy" bash "$script_dir/run_pipeline.sh" \
    --inPath "$inputs/VARawFiles" --outPath "$prep/FY$short" --years "$short" \
    --steps ttl,2p,2m --ttlType B --vendorMaster "$inputs/VendorMaster.csv" \
    --identityMode opaque --agencyUnattributed --identityMap "$identity" --ilLayout expanded \
    --periodGranularity monthly --monthlyJournalPartitions "$ranges" \
    "${cutoff_args[@]+"${cutoff_args[@]}"}" > "$prep/FY$short.log" 2>&1 || return 255
}
export -f prepare_year
export script_dir inputs identity ranges VA_PIPELINE_CLASSPATH
prepare() {
  local maximum="$last" fy
  prep="$1"
  source_cutoff="$2"
  if [[ -n "$source_cutoff" ]]; then
    maximum=${source_cutoff%-*}
    if [[ "${source_cutoff#*-}" > 07 ]]; then maximum=$((maximum+1)); fi
  fi
  mkdir "$prep"
  export prep source_cutoff
  catalogs=""
  for ((fy=first;fy<=maximum;fy++)); do
    catalogs+="${catalogs:+,}$prep/FY${fy#20}/monthly_journal"
  done
  for ((fy=first;fy<=maximum;fy++)); do printf '%s\0' "$fy"; done |
    xargs -0 -n 1 -P "$lanes" bash -c 'prepare_year "$1"' _
}

timed() {
  local section="$1" start
  shift
  stage="$configuration/$replicate/$cutoff/$section"
  local available
  available=$(df -Pk "$out" | awk 'NR==2{print $4}')
  (( available >= 41943040 )) || { echo "Storage reserve reached before $stage" >&2; return 1; }
  printf '%s\n' "$stage" > "$out/STATUS"
  start=$(date +%s)
  "$@"
  printf '%s,%s,%s,%s,%s,%s\n' "$configuration" "$replicate" "$cutoff" "$section" "$start" "$(date +%s)" >> "$out/times.csv"
}
post_window() {
  bash "$script_dir/run_monthly_segment_posting.sh" "$1" "$catalogs" "$2" "$cutoff" "$ranges" "$lanes" \
    "$3" "${4:-false}" "${5:-}"
}
report_window() {
  local output="$1"
  shift
  bash "$script_dir/run_monthly_cutoff_reporting.sh" "$output" "$inputs" "$first_month" "$cutoff" \
    "$lanes" "$range_refs" "$@"
}
month_end_window() {
  local mode="$1" output="$2"
  shift 2
  bash "$script_dir/run_ccp_month_end.sh" "$mode" "$output" "$first_month" "$cutoff" "$ranges" "$lanes" "$@"
}
request_window() {
  bash "$script_dir/run_ccp_request.sh" "$1" "$2" "$ranges" "$lanes" "$3" \
    "$first_month" "$cutoff" "${4:-}" "${5:-source_replay}"
}
request_value() {
  awk -F, 'NR==2 && $1!="requires_replay" {print $2 "," $3 "," $7; found=1}
    END {if(!found) exit 1}' "$1/request_result.csv"
}

configuration=shared
replicate=0
cutoff="$last_month"
if [[ -n "$reuse_preparation" ]]; then
  [[ "$(cat "$reuse_preparation/STATUS")" == builds_and_requests_complete ]]
  cmp "$reuse_preparation/snapshot.sha256" "$receipt"
  catalogs=""
  for ((fy=first;fy<=last;fy++)); do
    catalog="$reuse_preparation/prepared/FY${fy#20}/monthly_journal"
    [[ -s "$catalog/partitions.csv" ]]
    catalogs+="${catalogs:+,}$catalog"
  done
  printf '%s\n' "$catalogs" > "$out/REUSED_PREPARATION"
else
  timed journal_preparation prepare "$out/prepared" ""
fi
shared_catalogs="$catalogs"
for ((replicate=1;replicate<=repeats;replicate++)); do
  previous="$first_month"
  previous_batch=""
  batches=()
  for cutoff in "${cutoffs[@]}"; do
    available=$(df -Pk "$out" | awk 'NR==2{print $4}')
    (( available >= 41943040 )) || { echo "Storage reserve reached before cutoff $cutoff" >&2; exit 1; }
    point="$out/replicate-$replicate/$cutoff"
    mkdir -p "$point"
    configuration=monthly
    catalogs="$shared_catalogs"
    timed posting post_window "$point/monthly" "$previous" monthly false "$previous_batch"
    batches+=("$point/monthly")
    previous_batch="$point/monthly"
    timed reporting report_window "$point/monthly-report" "${batches[@]}"
    if (( month_end )); then
      timed month_end_delivery month_end_window publish "$point/monthly-month-end" "${batches[@]}"
    fi

    configuration=left_wall
    timed source_replay prepare "$point/replay-prepared" "$cutoff"
    left_catalogs="$catalogs"
    timed posting post_window "$point/left-wall" "$first_month" monthly
    for ((range=0;range<ranges;range++)); do
      cmp "$point/monthly/$range/latest_close.csv.sha256" "$point/left-wall/$range/latest_close.csv.sha256"
    done
    printf 'PASS\n' > "$point/CLOSE_PARITY_COMPLETE"
    timed reporting report_window "$point/left-wall-report" "$point/left-wall"
    if (( month_end )); then
      timed month_end_delivery month_end_window publish "$point/left-wall-month-end" "$point/left-wall"
    fi

    configuration=annual
    catalogs="$shared_catalogs"
    timed posting post_window "$point/annual" "$first_month" annual
    timed reporting report_window "$point/annual-report" --annual "$point/annual"
    if (( month_end )); then
      timed month_end_reconstruction_and_delivery month_end_window reconstruct "$point/annual-month-end" "$shared_catalogs"
    fi

    configuration=right_wall
    timed build post_window "$point/right-wall" "$first_month" annual true
    if (( month_end )); then
      timed month_end_prebuild month_end_window reconstruct "$point/right-wall-month-end" "$shared_catalogs"
    fi
    timed reporting_build report_window "$point/right-wall-report" --annual "$point/right-wall"
    if (( month_end )); then
      for product in left-wall annual right-wall; do
        cmp "$point/monthly-month-end/close_receipts.csv" "$point/$product-month-end/close_receipts.csv"
      done
      printf 'PASS\n' > "$point/MONTH_END_PARITY_COMPLETE"
    fi
    for request_root in "$known_requests" "$held_back_requests"; do
      [[ -n "$request_root" ]] || continue
      set_name=known
      if [[ "$request_root" == "$held_back_requests" ]]; then set_name=held_back; fi
      for request in "$request_root"/*; do
        [[ -d "$request" ]] || continue
        request_out="$point/requests/$set_name/${request##*/}"
        mkdir -p "$request_out"
        configuration=monthly
        timed request request_window "$request_out/monthly" "$request" "$point/monthly-report" "$shared_catalogs" retained_journal
        configuration=left_wall
        timed request request_window "$request_out/left-wall" "$request" "$point/left-wall-report" "$left_catalogs"
        configuration=annual
        timed request request_window "$request_out/annual" "$request" "$point/annual-report" "$shared_catalogs" retained_journal
        configuration=right_wall
        timed request request_window "$request_out/right-wall" "$request" "$point/right-wall-report"
        right_result="$request_out/right-wall"
        if awk -F, 'NR==2 {exit $1!="requires_replay"}' "$right_result/request_result.csv"; then
          timed request_fallback_source prepare "$request_out/fallback-prepared" "$cutoff"
          timed request_fallback request_window "$request_out/right-wall-fallback" "$request" - "$catalogs"
          right_result="$request_out/right-wall-fallback"
        fi
        expected=$(request_value "$request_out/monthly")
        for result in "$request_out/left-wall" "$request_out/annual" "$right_result"; do
          [[ "$(request_value "$result")" == "$expected" ]]
        done
        printf 'PASS\n' > "$request_out/PARITY_COMPLETE"
      done
    done
    previous="$cutoff"
  done
done
if [[ -n "$known_requests" || -n "$held_back_requests" ]]; then
  printf 'builds_and_requests_complete\n' > "$out/STATUS"
else
  printf 'builds_complete_request_evaluation_pending\n' > "$out/STATUS"
fi
