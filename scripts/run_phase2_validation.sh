#!/usr/bin/env bash
# Concurrent independent controls/reporting on committed immutable financial output.
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
input=""; financial=""; out=""; years=""; workers=1; chunk=100000; granularity=monthly
report_options=()
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in
    --input) input="$2" ;;
    --financial) financial="$2" ;;
    --out) out="$2" ;;
    --years) years="$2" ;;
    --reportWorkers) workers="$2" ;;
    --chunk) chunk="$2" ;;
    --periodGranularity) granularity="$2" ;;
    --vendorMaster|--contractDimensions|--refPath|--packetVendors|--spillRows|--aggregateKeys|--mergeFanIn|--maxFeatureKeys|--maxIndexedBlocks|--maxRecordBytes|--maxReferenceBytes|--maxInputs|--balanceBasis|--openingFiles|--syntheticHistories|--syntheticAssignments|--syntheticAsOf|--syntheticRunDate|--syntheticAggregateKeys|--preparedSortPaths)
      report_options+=("$1" "$2") ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
  shift 2
done
[[ -d "$input" && -d "$financial" && -n "$out" && ! -e "$out" && ! -e "$out.attempt" ]] ||
  { echo "Existing input/financial roots and a new output root are required" >&2; exit 2; }
[[ "$years" =~ ^[0-9]{2}(,[0-9]{2})*$ && "$workers" =~ ^[1-9][0-9]*$ &&
   "$chunk" =~ ^[1-9][0-9]*$ ]] && (( chunk <= 100000 )) ||
  { echo "Invalid years, reportWorkers or chunk" >&2; exit 2; }
[[ "$granularity" == monthly || "$granularity" == annual ]] ||
  { echo "periodGranularity must be monthly or annual" >&2; exit 2; }
[[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] ||
  { echo "Freeze/export VA_PIPELINE_CLASSPATH before validation" >&2; exit 2; }
source "$script_dir/job_admission.sh"
if command -v shasum >/dev/null 2>&1; then hash=(shasum -a 256)
elif command -v sha256sum >/dev/null 2>&1; then hash=(sha256sum)
else echo "No SHA-256 command available" >&2; exit 2; fi
mkdir -p "$(dirname "$out")"
parent="$(cd "$(dirname "$out")" && pwd -P)"
out="$parent/$(basename "$out")"
attempt="$out.attempt"
mkdir "$attempt"
mkdir "$attempt/logs" "$attempt/failures"
interrupted=0
trap 'rc=$?; if (( rc != 0 )); then printf "FAILED rc=%s\n" "$rc" > "$attempt/FAILED"; echo "Validation attempt retained: $attempt" >&2; fi' EXIT
trap 'interrupted=1; : > "$attempt/failures/interrupted.fail"' INT TERM HUP
initialize_job_admission "$attempt/admission"
export VA_ADMISSION_FAILURE_DIR="$attempt/failures"
input="$(cd "$input" && pwd -P)"
financial="$(cd "$financial" && pwd -P)"
paths=""; immutable=()
for name in source_lineage.csv config.csv cardinality_manifest.csv; do
  [[ -s "$input/$name" ]] || { echo "Missing control input: $input/$name" >&2; exit 2; }
  immutable+=("$input/$name")
done
IFS=, read -ra year_list <<< "$years"
first_year=""; last_year=""
if ! read -r first_year last_year < <(awk -F, '
  $1=="firstYear" {first=$2; nfirst++}
  $1=="lastYear" {last=$2; nlast++}
  END {gsub(/\r/, "", first); gsub(/\r/, "", last);
       if(nfirst==1 && nlast==1) print first, last}
' "$input/config.csv"); then
  echo "Missing/duplicate financial control year range in config.csv" >&2; exit 2
fi
[[ "$first_year" =~ ^[1-9][0-9]{3}$ && "$last_year" =~ ^[1-9][0-9]{3}$ ]] &&
  (( last_year >= first_year && last_year - first_year < 100 )) ||
  { echo "Invalid financial control year range in config.csv" >&2; exit 2; }
expected_years=""
for ((fy=first_year; fy<=last_year; fy++)); do
  printf -v year '%02d' "$(( fy % 100 ))"
  expected_years+="${expected_years:+,}$year"
done
[[ "$years" == "$expected_years" ]] ||
  { echo "--years must cover the financial check's configured range: $expected_years" >&2; exit 2; }
seen=","
for year in "${year_list[@]}"; do
  [[ "$seen" != *",$year,"* ]] || { echo "Duplicate year $year" >&2; exit 2; }
  seen+="$year,"
  dir="$(cd "$financial/FY$year" && pwd -P)"
  [[ -s "$dir/metrics/run_manifest.csv" ]] || { echo "Missing committed manifest: $dir" >&2; exit 2; }
  awk -F, '
    NR==1 {for(i=1;i<=NF;i++) if($i=="status") status=i; next}
    {value=$status; gsub(/^"|"$/, "", value); rows++; if(!status || value!="complete") bad=1}
    END {if(!rows || bad || !status) exit 1}
  ' "$dir/metrics/run_manifest.csv" || { echo "Incomplete financial input: $dir" >&2; exit 2; }
  paths+="${paths:+,}$dir"
  while IFS= read -r -d '' file; do immutable+=("$file"); done < <(find "$dir" -type f -print0)
done
for ((i=0; i<${#report_options[@]}; i+=2)); do
  key="${report_options[i]}"; value="${report_options[i+1]}"
  case "$key" in
    --vendorMaster|--contractDimensions|--refPath|--syntheticHistories|--syntheticAssignments)
      [[ -e "$value" ]] || { echo "Missing reporting reference: $value" >&2; exit 2; }
      if [[ -d "$value" ]]; then
        while IFS= read -r -d '' file; do immutable+=("$file"); done < <(find "$value" -type f -print0)
      else immutable+=("$value"); fi ;;
    --openingFiles)
      IFS=, read -ra opening_files <<< "$value"
      for file in "${opening_files[@]}"; do
        [[ -f "$file" ]] || { echo "Missing opening input: $file" >&2; exit 2; }
        immutable+=("$file")
      done ;;
  esac
done
"${hash[@]}" "${immutable[@]}" > "$attempt/input_sha256.txt"
"${hash[@]}" "$script_dir/run_phase2_validation.sh" "$script_dir/with_job_slot.sh" \
  "$script_dir/job_admission.sh" "$script_dir/run_reporting.sh" > "$attempt/driver_sha256.txt"
runtime=()
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) separator=';' ;;
  *) separator=: ;;
esac
[[ "$VA_PIPELINE_CLASSPATH" != "$separator"* && "$VA_PIPELINE_CLASSPATH" != *"$separator" ]] ||
  { echo "Empty runtime classpath entry" >&2; exit 2; }
IFS="$separator" read -ra classpath <<< "$VA_PIPELINE_CLASSPATH"
for entry in "${classpath[@]}"; do
  [[ -n "$entry" ]] || { echo "Empty runtime classpath entry" >&2; exit 2; }
  if command -v cygpath >/dev/null 2>&1; then entry="$(cygpath -u "$entry")"; fi
  [[ -e "$entry" ]] || { echo "Missing frozen runtime entry: $entry" >&2; exit 2; }
  if [[ -d "$entry" ]]; then
    while IFS= read -r -d '' file; do runtime+=("$file"); done < <(find "$entry" -type f -print0)
  else runtime+=("$entry"); fi
done
(( ${#runtime[@]} > 0 )) || { echo "Empty runtime" >&2; exit 2; }
"${hash[@]}" "${runtime[@]}" > "$attempt/runtime_sha256.txt"
printf 'input=%s\nfinancial=%s\nyears=%s\nreport_workers=%s\nsort_delivery=stream\nperiod_granularity=%s\n' \
  "$input" "$financial" "$years" "$workers" "$granularity" > "$attempt/run_config.txt"
printf 'stage,started_epoch,ended_epoch,rc\n' > "$attempt/stages.csv"
jvm_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s\n' "$1"; fi
}
run_scala() {
  local stage="$1" main="$2"; shift 2
  local -a engine=(java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH")
  if [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" == 1 ]]; then
    engine+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
  fi
  engine+=("$main" "$@")
  if [[ "$(uname -s)" == Darwin ]]; then
    engine=(/usr/bin/time -l "${engine[@]}")
  elif /usr/bin/time --version >/dev/null 2>&1; then
    engine=(/usr/bin/time -v "${engine[@]}")
  fi
  local start end rc=0
  start="$(date +%s)"
  bash "$script_dir/with_job_slot.sh" "$stage" "${engine[@]}" > "$attempt/logs/$stage.log" 2>&1 || rc=$?
  end="$(date +%s)"
  if (( rc == 0 )) && [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" == 1 ]]; then
    if [[ "$(grep -c '^WINDOWS_PROCESS_RESOURCE ' "$attempt/logs/$stage.log")" != 1 ]]; then
      echo "Missing/duplicate Windows process receipt: $stage" >&2
      rc=2
    fi
  fi
  printf '%s,%s,%s,%s\n' "$stage" "$start" "$end" "$rc" >> "$attempt/stages.csv"
  (( rc == 0 )) || : > "$attempt/failures/$stage.fail"
  return "$rc"
}
report_stage() {
  local start end rc=0
  start="$(date +%s)"
  local -a args=(--inPaths "$paths" --outPath "$attempt/report")
  (( workers == 1 )) || args+=(--workers "$workers")
  bash "$script_dir/run_reporting.sh" "${args[@]}" "${report_options[@]}" > "$attempt/logs/reporting.log" 2>&1 || rc=$?
  end="$(date +%s)"
  printf 'reporting,%s,%s,%s\n' "$start" "$end" "$rc" >> "$attempt/stages.csv"
  (( rc == 0 )) || : > "$attempt/failures/reporting.fail"
  return "$rc"
}
run_scala financial_checks org.universalledger.foundation.va.corpus.PhaseTwoCheck \
  --mode financial --input "$(jvm_path "$input")" --output "$(jvm_path "$financial")" \
  --out "$(jvm_path "$attempt/financial_checks")" --chunk "$chunk" \
  --periodGranularity "$granularity" --sortDelivery stream &
control_pid=$!
report_stage &
report_pid=$!
wait_child() {
  local pid="$1" rc
  while :; do
    rc=0; wait "$pid" || rc=$?
    kill -0 "$pid" 2>/dev/null || return "$rc"
  done
}
control_rc=0; wait_child "$control_pid" || control_rc=$?
report_rc=0; wait_child "$report_pid" || report_rc=$?
(( interrupted == 0 && control_rc == 0 && report_rc == 0 )) ||
  { echo "Joint gate rejected: interrupted=$interrupted financial=$control_rc reporting=$report_rc" >&2; exit 1; }
[[ -s "$attempt/financial_checks/FINANCIAL_CHECK_COMPLETE" && -s "$attempt/report/REPORT_COMPLETE" ]] ||
  { echo "Missing financial/report completion marker" >&2; exit 1; }
run_scala connected_checks org.universalledger.foundation.va.corpus.ConnectedViewsCheck \
  --report "$(jvm_path "$attempt/report")"
"${hash[@]}" -c "$attempt/input_sha256.txt" > "$attempt/logs/input_hash_verification.log"
"${hash[@]}" -c "$attempt/runtime_sha256.txt" > "$attempt/logs/runtime_hash_verification.log"
"${hash[@]}" -c "$attempt/driver_sha256.txt" > "$attempt/logs/driver_hash_verification.log"
printf 'PASS independent financial checks, reporting and connected controls; immutable inputs verified\n' > "$attempt/VALIDATION_COMPLETE"
mv "$attempt" "$out"
trap - EXIT
echo "Joint financial/report validation complete: $out"
