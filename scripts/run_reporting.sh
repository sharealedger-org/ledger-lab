#!/usr/bin/env bash
# Expanded analytical reporting only: distinct JVMs for 5v extract and 5r spill reduction.
# No source transformation, accounting logic, posting, or cost-curve mutation in this wrapper.
# Usage: run_reporting.sh --inPaths DIR[,DIR] --outPath NEW_DIR [--vendorMaster CSV]
# Optional: --contractDimensions CSV --remitterDimensions CSV --refPath DIR --packetVendors ID[,ID]
# --spillRows N --aggregateKeys N --mergeFanIn N --maxFeatureKeys N
# --maxIndexedBlocks N --maxRecordBytes N --maxReferenceBytes N --maxInputs N
# --balanceBasis period_movements|opening_plus_movements --openingFiles FILE[,FILE]
# --inputOrder indexed|presorted|expanded-il
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
out=""; inputs=""; options=""; fan_in=16; direct_options=()
quote() { local value="$1"; value="${value//\\/\\\\}"; value="${value//\"/\\\"}"; printf '"%s"' "$value"; }
absolute() { [[ "$1" == /* || "$1" =~ ^[A-Za-z]:[\\/] ]]; }
to_jvm_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s\n' "$1"; fi
}
to_jvm_paths() {
  local value="$1" path result="" parts=()
  IFS=, read -ra parts <<< "$value"
  for path in "${parts[@]}"; do result+="${result:+,}$(to_jvm_path "$path")"; done
  printf '%s\n' "$result"
}
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 1; }
  key="$1"; value="$2"; shift 2
  case "$key" in
    --outPath) out="$value" ;;
    --inPaths) inputs="$value" ;;
    --mergeFanIn) fan_in="$value" ;;
    --inputOrder|--vendorMaster|--contractDimensions|--remitterDimensions|--refPath|--packetVendors|--spillRows|--aggregateKeys|--maxFeatureKeys|--maxIndexedBlocks|--maxRecordBytes|--maxReferenceBytes|--maxInputs|--balanceBasis|--openingFiles|--syntheticHistories|--syntheticAsOf|--syntheticRunDate|--syntheticAssignments|--syntheticAggregateKeys)
      case "$key" in
        --vendorMaster|--contractDimensions|--remitterDimensions|--refPath|--syntheticHistories|--syntheticAssignments) value="$(to_jvm_path "$value")" ;;
        --openingFiles) value="$(to_jvm_paths "$value")" ;;
      esac
      direct_options+=("$key" "$value")
      options+=" $key $(quote "$value")" ;;
    *) echo "Unknown option: $key" >&2; exit 1 ;;
  esac
done
[[ -n "$out" && -n "$inputs" ]] && absolute "$out" || { echo "Absolute new outPath and committed inPaths required" >&2; exit 1; }
[[ "$fan_in" =~ ^[0-9]+$ ]] && (( fan_in >= 2 && fan_in <= 128 )) || exit 1
case "${VA_WINDOWS_RESOURCE_METRICS:-0}" in 0|1) ;; *) echo "Invalid VA_WINDOWS_RESOURCE_METRICS" >&2; exit 1 ;; esac
if [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" == 1 ]]; then
  case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) ;; *) echo "Windows metrics require Windows" >&2; exit 1 ;; esac
  [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] || { echo "Windows metrics require VA_PIPELINE_CLASSPATH" >&2; exit 1; }
fi
[[ ! -e "$out" && ! -e "$out.attempt" ]] || { echo "Output/attempt exists; choose a new path" >&2; exit 1; }
IFS=, read -ra input_dirs <<< "$inputs"
for path in "${input_dirs[@]}"; do
  absolute "$path" && [[ -d "$path" ]] || { echo "Missing absolute input directory: $path" >&2; exit 1; }
  [[ -s "$path/metrics/run_manifest.csv" ]] || { echo "Input is not a committed pipeline output: $path" >&2; exit 1; }
  awk -F, '
    NR==1 { for(i=1;i<=NF;i++) if($i=="status") status=i; next }
    { value=$status; gsub(/^"|"$/, "", value); rows++; if(!status || value!="complete") bad=1 }
    END { if(!rows || bad || !status) exit 1 }
  ' "$path/metrics/run_manifest.csv" || { echo "Upstream run is not complete: $path" >&2; exit 1; }
done
mkdir -p "$(dirname "$out")"
mkdir "$out.attempt"
attempt="$out.attempt"
active=()
trap 'rc=$?; if [[ $rc -ne 0 ]]; then for pid in ${active[@]+"${active[@]}"}; do kill "$pid" 2>/dev/null || :; done; for pid in ${active[@]+"${active[@]}"}; do wait "$pid" 2>/dev/null || :; done; printf "FAILED rc=%s\n" "$rc" > "$attempt/FAILED"; echo "Failed reporting attempt retained: $attempt" >&2; fi' EXIT
launch=sbt; [[ -z "${VA_PIPELINE_CLASSPATH:-}" ]] || launch=compiled-java
printf 'git=%s\ninputs=%s\noptions=%s\nengine_launch=%s\n' "$(git -C "$repo" rev-parse HEAD)" "$inputs" "$options" "$launch" > "$attempt/run_config.txt"
git -C "$repo" diff -- scripts/run_reporting.sh 02-foundation/va_pipeline > "$attempt/source_changes.patch"
if command -v shasum >/dev/null 2>&1; then hash_command=(shasum -a 256)
elif command -v sha256sum >/dev/null 2>&1; then hash_command=(sha256sum)
else echo "No SHA-256 command available" >&2; exit 1; fi
"${hash_command[@]}" "$repo/scripts/run_reporting.sh" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingPass.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingSupport.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingSums.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingOrder.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/DatedSyntheticInputs.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/SyntheticReporting.scala" > "$attempt/reporting_source_sha256.txt"
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi
record_stage() {
  local stage="$1" elapsed="$2" log="$attempt/$1.log" line pid="" user="" system="" peak=""
  if [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" == 1 ]]; then
    [[ "$(grep -c '^WINDOWS_PROCESS_RESOURCE ' "$log" || true)" == 1 ]] || { echo "Missing Windows resource receipt: $stage" >&2; return 1; }
    line="$(grep '^WINDOWS_PROCESS_RESOURCE ' "$log")"
    pid="$(sed -nE 's/.* pid=([0-9]+).*/\1/p' <<< "$line")"
    peak="$(sed -nE 's/.* peak_working_set_bytes=([0-9]+).*/\1/p' <<< "$line")"
    user="$(sed -nE 's/.* cpu_user_seconds=([0-9.]+).*/\1/p' <<< "$line")"
    system="$(sed -nE 's/.* cpu_system_seconds=([0-9.]+).*/\1/p' <<< "$line")"
    [[ "$pid" =~ ^[0-9]+$ && "$peak" =~ ^[0-9]+$ && "$peak" -gt 0 &&
       "$user" =~ ^[0-9]+([.][0-9]+)?$ && "$system" =~ ^[0-9]+([.][0-9]+)?$ ]] || return 1
  elif /usr/bin/time --version >/dev/null 2>&1; then
    user="$(sed -n 's/^[[:space:]]*User time (seconds): //p' "$log")"
    system="$(sed -n 's/^[[:space:]]*System time (seconds): //p' "$log")"
    peak="$(sed -n 's/^[[:space:]]*Maximum resident set size (kbytes): //p' "$log")"
    [[ ! "$peak" =~ ^[0-9]+$ ]] || peak="$((peak*1024))"
  elif [[ "$(uname -s)" == Darwin ]]; then
    user="$(awk '$2=="real" && $4=="user" {print $3} $1=="user" {print $2}' "$log")"
    system="$(awk '$4=="user" && $6=="sys" {print $5} $1=="sys" {print $2}' "$log")"
    peak="$(awk '/maximum resident set size/ {print $1}' "$log")"
  fi
  printf '%s,%s,%s,%s,%s,%s\n' "$stage" "$pid" "$elapsed" "$user" "$system" "$peak" > "$attempt/metric-$stage.csv"
}
run_stage() {
  local stage="$1" command="$2"; shift 2
  local -a engine=(sbt -batch "$command")
  if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
    engine=(java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH")
    [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" != 1 ]] || engine+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
    engine+=(org.universalledger.foundation.va.ledger.LedgerApp "$@")
  fi
  local start=$SECONDS
  engine=(bash "$repo/scripts/with_job_slot.sh" "reporting_$stage" "${engine[@]}")
  if [[ "$(uname -s)" == Darwin ]] && /usr/bin/time -l /usr/bin/true >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -l "${engine[@]}") > "$attempt/$stage.log" 2>&1
  elif /usr/bin/time --version >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -v "${engine[@]}") > "$attempt/$stage.log" 2>&1
  elif /usr/bin/time -p /usr/bin/true >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -p "${engine[@]}") > "$attempt/$stage.log" 2>&1
  else
    (cd "$repo/02-foundation/va_pipeline" && "${engine[@]}") > "$attempt/$stage.log" 2>&1
  fi
  record_stage "$stage" "$((SECONDS-start))"
}
jvm_inputs="$(to_jvm_paths "$inputs")"; jvm_attempt="$(to_jvm_path "$attempt")"
run_stage extract "run --step 5v --reportProfile expanded --inPaths $(quote "$jvm_inputs") --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in$options" \
  --step 5v --reportProfile expanded --inPaths "$jvm_inputs" --outPath "$jvm_attempt" --mergeFanIn "$fan_in" "${direct_options[@]}"
[[ -s "$attempt/EXTRACT_COMPLETE" ]] || exit 1
run_stage reduce "run --step 5r --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in" \
  --step 5r --outPath "$jvm_attempt" --mergeFanIn "$fan_in"
[[ -s "$attempt/REPORT_COMPLETE" ]] || exit 1
printf 'process_name,pid,wall_seconds,cpu_user_seconds,cpu_system_seconds,peak_working_set_bytes\n' > "$attempt/process_metrics.csv"
for path in "$attempt"/metric-*.csv; do [[ -f "$path" ]] || continue; cat "$path" >> "$attempt/process_metrics.csv"; rm "$path"; done
mv "$attempt" "$out"
trap - EXIT
echo "Reporting complete (separate from cost curve): $out"
