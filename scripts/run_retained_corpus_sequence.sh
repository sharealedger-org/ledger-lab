#!/usr/bin/env bash
# Compare monthly and annual posting on the same previously admitted IPID journals.
# Usage: run_retained_corpus_sequence.sh --recovered DIR --afterReport DIR
#        --snapshotReceipt FILE --recoveryAdmission FILE --outPath NEW_DIR [--lanes N] [--rightWall]
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
recovered=""; prior_report=""; snapshot=""; admission=""; out=""; lanes=4; right_wall=0
while (( $# )); do
  if [[ "$1" == --rightWall ]]; then right_wall=1; shift; continue; fi
  (( $# >= 2 )) || exit 1
  case "$1" in
    --recovered) recovered="$2" ;;
    --afterReport) prior_report="$2" ;;
    --snapshotReceipt) snapshot="$2" ;;
    --recoveryAdmission) admission="$2" ;;
    --outPath) out="$2" ;;
    --lanes) lanes="$2" ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
  shift 2
done
for path in "$recovered" "$prior_report" "$snapshot" "$admission" "$out"; do
  [[ "$path" == /* ]] || { echo "Absolute paths are required." >&2; exit 1; }
done
[[ "$lanes" =~ ^[1-9][0-9]{0,2}$ && ! -e "$out" && ! -L "$out" ]] || exit 1
: "${VA_PIPELINE_CLASSPATH:?A pinned compiled Scala classpath is required}"
mkdir "$out"
stage=admission
trap 'rc=$?; if ((rc)); then printf "failed %s rc=%s\n" "$stage" "$rc" > "$out/STATUS"; fi' EXIT
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi
say() { printf '[%s] %s\n' "$(date '+%F %T %Z')" "$*"; }

snapshot_hash=$(awk '$2=="manifest.csv"{print $1}' "$snapshot")
admitted_hash=$(sed -n 's/^manifest.sha256=//p' "$admission")
[[ "$snapshot_hash" =~ ^[0-9a-f]{64}$ && "$snapshot_hash" == "$admitted_hash" ]] ||
  { say "Recovery and synthetic snapshot identities differ"; exit 1; }
catalog="$recovered/partition_catalog.csv"
plan="$recovered/reporting_plan.tsv"
[[ -s "$catalog" && -s "$plan" ]] || { say "The recovery input set must be committed"; exit 1; }
shasum -a 256 "$catalog" "$plan" > "$out/receipt.sha256"
printf 'snapshot_sha256=%s\nproducer_report=%s\nlanes=%s\n' "$snapshot_hash" "$prior_report" "$lanes" > "$out/admission.txt"
# This estimate uses only the committed catalog, in KiB rounded up.
ledger_kib=$(awk -F, '
  NR==1 {for (i=1;i<=NF;i++) col[$i]=i; next}
  {
    path=$col["path"]; size=$col["bytes"]; gsub(/"/,"",path); gsub(/"/,"",size)
    if(path ~ /\/LDGR[0-9]{4}[.]csv$/ && size ~ /^[0-9]+$/) {sum+=size; n++}
  }
  END { if(!n)exit 1; printf "%.0f\n", int((sum+1023)/1024) }
' "$catalog")

stage=waiting_reporting
printf '%s\n' "$stage" > "$out/STATUS"
say "Waiting for the existing report completion receipt"
while [[ ! -s "$prior_report/REPORT_COMPLETE" ]]; do
  if [[ -f "$prior_report.attempt/FAILED" ]]; then
    say "Prior reporting attempt failed"
    exit 1
  fi
  if [[ -f "${prior_report%/*}/STATUS" ]] && [[ "$(cat "${prior_report%/*}/STATUS")" == failed* ]]; then
    say "Prior workflow failed"
    exit 1
  fi
  sleep 10
done

printf 'configuration,start_epoch,end_epoch\n' > "$out/sequence_times.csv"
reserve_kib=41943040
remaining=2
for stage in monthly annual; do
  printf '%s\n' "$stage" > "$out/STATUS"
  available=$(df -Pk "$out" | awk 'NR==2{print $4}')
  [[ "$available" =~ ^[0-9]+$ ]] && (( available >= reserve_kib + remaining * ledger_kib )) ||
    { say "Insufficient capacity for retained posting outputs and reserve"; exit 1; }
  shasum -a 256 -c "$out/receipt.sha256" >/dev/null
  say "Starting $stage posting from committed journals"
  start=$(date +%s)
  bash "$script_dir/run_annual_from_partitions.sh" --recovered "$recovered" \
    --outPath "$out/$stage" --periodGranularity "$stage" --lanes "$lanes" > "$out/$stage.log" 2>&1
  printf '%s,%s,%s\n' "$stage" "$start" "$(date +%s)" >> "$out/sequence_times.csv"
  remaining=$((remaining-1))
done
for control in "$out"/monthly/[0-9]*/FY*/metrics/posting_control.txt; do
  relative="${control#"$out/monthly/"}"
  cmp "$control" "$out/annual/$relative"
done
printf 'posting_complete\n' > "$out/STATUS"
say "Monthly and annual posting complete"

if (( right_wall )); then
  stage=right_wall_build
  printf '%s\n' "$stage" > "$out/STATUS"
  shasum -a 256 -c "$out/receipt.sha256" >/dev/null
  available=$(df -Pk "$out" | awk 'NR==2{print $4}')
  [[ "$available" =~ ^[0-9]+$ ]] && (( available >= reserve_kib + ledger_kib )) ||
    { say "Insufficient capacity for the right-wall build and reserve"; exit 1; }
  right="$out/right-wall.attempt"
  mkdir "$right"
  # Order the small catalog by year and numeric IPID range. The journal files are already ordered.
  awk -F, '
    NR==1 {for(i=1;i<=NF;i++) col[$i]=i; next}
    {p=$col["path"]; id=$col["ipid_partition"]; hash=$col["sha256"]; gsub(/"/,"",p); gsub(/"/,"",id); gsub(/"/,"",hash)
     if(p ~ /\/SortedJEFY[0-9][0-9]merged[.]csv$/) printf "%s\t%s\t%s\t%s\n",
       substr(p,length(p)-11,2), id, p, hash}
  ' "$catalog" | LC_ALL=C sort -t $'\t' -k1,1 -k2,2n > "$right/catalog.tsv"
  partitions=$(awk 'END{print NR+0}' "$plan")
  awk -F '\t' -v out="$right" -v partitions="$partitions" '
    $1 !~ /^[0-9][0-9]$/ || $2 != seen[$1]++ {exit 1}
    {print $3 "\t" $4 > (out "/" $1 ".tsv")}
    END{if (!NR) exit 1; for (y in seen) if (seen[y]!=partitions) exit 1}
  ' "$right/catalog.tsv"
  right_year() {
    local year="$1"
    mkdir "$right/FY$year"
    bash "$script_dir/with_job_slot.sh" "right_wall_$year" java -XX:ActiveProcessorCount=1 \
      -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.RightWallPosting \
      --year "$year" --journals "$right/$year.tsv" --outPath "$right/FY$year" > "$right/FY$year.log" 2>&1 || return 255
  }
  export right script_dir VA_PIPELINE_CLASSPATH
  export -f right_year
  say "Starting right-wall GL build and separate permutation diagnostic"
  start=$(date +%s)
  for file in "$right"/[0-9][0-9].tsv; do
    year="${file##*/}"
    printf '%s\0' "${year%.tsv}"
  done | xargs -0 -n1 -P "$lanes" bash -c 'right_year "$1"' _
  printf '%s,%s,%s\n' "$stage" "$start" "$(date +%s)" >> "$out/sequence_times.csv"
  printf 'PASS\n' > "$right/RIGHT_WALL_BUILD_COMPLETE"
  mv "$right" "$out/right-wall"
  printf 'builds_complete_left_replay_pending\n' > "$out/STATUS"
fi
