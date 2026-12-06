#!/usr/bin/env bash
# IL posting over a verified reporting recovery. Does not rebuild sources or sort SJEs.
# Usage: run_annual_from_partitions.sh --recovered DIR --outPath NEW_DIR --lanes N [--periodGranularity monthly|annual]
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
input=""; target=""; lanes=4; granularity=annual
while (( $# )); do
  (( $# >= 2 )) || exit 1
  case "$1" in
    --recovered) input="$2" ;;
    --outPath) target="$2" ;;
    --lanes) lanes="$2" ;;
    --periodGranularity) granularity="$2" ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
  shift 2
done
[[ "$granularity" == monthly || "$granularity" == annual ]] || exit 1
[[ "$input" == /* && "$target" == /* && "$lanes" =~ ^[1-9][0-9]{0,2}$ ]] ||
  { echo "Provide absolute recovery and output paths and a positive lane count." >&2; exit 1; }
[[ "$input" != *[,\"$'\t\r\n']* && "$target" != *[,\"$'\t\r\n']* ]] ||
  { echo "Recovery and output paths cannot contain CSV delimiters." >&2; exit 1; }
[[ -s "$input/reporting_plan.tsv" && -s "$input/partition_catalog.csv" && ! -e "$target" && ! -e "$target.attempt" ]] ||
  { echo "A committed recovery and fresh output directory are required." >&2; exit 1; }
: "${VA_PIPELINE_CLASSPATH:?Use the verified compiled Scala classpath}"
attempt="$target.attempt"
mkdir -p "$attempt/logs"
trap 'rc=$?; if (( rc )); then printf "FAILED rc=%s\n" "$rc" > "$attempt/FAILED"; fi' EXIT
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi

# Read the bounded catalog, not the financial files. Record every submitted journal.
awk -F, '
  NR==1 {for (i=1;i<=NF;i++) col[$i]=i; next}
  {
    path=$col["path"]; hash=$col["sha256"]
    gsub(/^"|"$/, "", path); gsub(/^"|"$/, "", hash)
    if (path ~ /\/SortedJEFY[0-9][0-9]merged\.csv$/) print path "\t" hash
  }
' "$input/partition_catalog.csv" > "$attempt/recovered_hashes.tsv"
jobs=0
while IFS=$'\t' read -r id years vendor contract remitter assignment; do
  [[ "$id" =~ ^(0|[1-9][0-9]*)$ ]] || exit 1
  IFS=, read -ra fiscal_dirs <<< "$years"
  posted_dirs=""
  for dir in "${fiscal_dirs[@]}"; do
    fy="${dir##*/}"
    [[ "$fy" =~ ^FY[0-9]{2}$ && "$dir" == "$input/$id/$fy" ]] || exit 1
    journal="$dir/SortedJE${fy}merged.csv"
    [[ -f "$journal" && -s "$dir/metrics/run_manifest.csv" ]] || exit 1
    checksum=$(awk -F '\t' -v path="$journal" '$1==path {n++; hash=$2} END {if(n!=1)exit 1; print hash}' "$attempt/recovered_hashes.tsv")
    [[ "$checksum" =~ ^[0-9a-f]{64}$ ]] || exit 1
    work="$attempt/$id/$fy"
    [[ ! -e "$work" ]] || exit 1
    mkdir -p "$work/metrics"
    ln -s "$journal" "$work/${journal##*/}"
    printf '%s\n' "$checksum" > "$work/${journal##*/}.sha256"
    if [[ "$granularity" == monthly ]]; then
      [[ -s "$dir/LDGR20${fy#FY}.csv.sha256" ]] || exit 1
      cp "$dir/LDGR20${fy#FY}.csv.sha256" "$work/metrics/expected_ledger.sha256"
    fi
    # NUL terminators preserve paths containing spaces.
    printf '%s\0%s\0' "$id" "$fy" >> "$attempt/jobs"
    jobs=$((jobs+1))
    posted_dirs+="${posted_dirs:+,}$target/$id/$fy"
  done
  printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$id" "$posted_dirs" "$vendor" "$contract" "$remitter" "$assignment"
done < "$input/reporting_plan.tsv" > "$attempt/reporting_plan.tsv"
(( jobs > 0 )) || exit 1

post_partition_year() {
  local id="$1" fy="$2" dir="$attempt/$1/$2"
  if bash "$script_dir/with_job_slot.sh" "${granularity}_${id}_$fy" \
    bash -c 'date +%s > "$1"; shift; exec "$@"' _ "$dir/metrics/posting_started" java -XX:ActiveProcessorCount=1 \
    -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.LedgerApp \
    --step 3 --outPath "$dir" --year "${fy#FY}" --ilLayout expanded --periodGranularity "$granularity" \
    > "$attempt/logs/${id}_$fy.log" 2>&1 &&
    [[ -s "$dir/LDGR20${fy#FY}.csv.sha256" ]] &&
    { [[ "$granularity" != monthly ]] || cmp -s "$dir/metrics/expected_ledger.sha256" "$dir/LDGR20${fy#FY}.csv.sha256"; }; then
    grep '^POSTING_CONTROL ' "$attempt/logs/${id}_$fy.log" > "$dir/metrics/posting_control.txt" || return 255
    printf 'status\ncomplete\n' > "$dir/metrics/run_manifest.csv"
    printf '%s\n' "$(date +%s)" > "$dir/metrics/posting_finished"
  else
    printf 'FAILED\n' > "$dir/metrics/FAILED"
    return 255
  fi
}
export -f post_partition_year
export attempt script_dir granularity VA_PIPELINE_CLASSPATH
printf 'event,epoch_s\nposting_start,%s\n' "$(date +%s)" > "$attempt/wallclock.csv"
xargs -0 -n 2 -P "$lanes" bash -c 'post_partition_year "$@"' _ < "$attempt/jobs"
printf 'posting_end,%s\n' "$(date +%s)" >> "$attempt/wallclock.csv"
if [[ "$granularity" == monthly ]]; then
  printf 'PASS\n' > "$attempt/MONTHLY_POSTING_COMPLETE"
else
  printf 'PASS\n' > "$attempt/ANNUAL_POSTING_COMPLETE"
fi
mv "$attempt" "$target"
trap - EXIT
printf '%s posting complete for %s IPID/year partitions\n' "$granularity" "$jobs"
