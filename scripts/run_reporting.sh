#!/usr/bin/env bash
# Expanded analytical reporting only: distinct JVMs for 5v extract and 5r spill reduction.
# No source transformation, accounting logic, posting, or cost-curve mutation in this wrapper.
# Usage: run_reporting.sh --inPaths DIR[,DIR] --outPath NEW_DIR [--vendorMaster CSV]
# Optional: --contractDimensions CSV --refPath DIR --packetVendors ID[,ID]
# --spillRows N --aggregateKeys N --mergeFanIn N --maxFeatureKeys N
# --maxIndexedBlocks N --maxRecordBytes N --maxReferenceBytes N --maxInputs N
# --balanceBasis period_movements|opening_plus_movements --openingFiles FILE[,FILE]
# --workers N opts into origin-preserving parallel vendor ranges.
# --preparedSortPaths DIR[,DIR] supplies one completed worker sort per input directory.
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
out=""; inputs=""; options=""; fan_in=16; workers=""; max_record=1048576; direct_options=()
vendor=""; contract=""; ref=""; histories=""; assignments=""; opening=""; prepared=""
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
    --workers) workers="$value" ;;
    --preparedSortPaths) prepared="$value" ;;
    --inputOrder|--vendorMaster|--contractDimensions|--refPath|--packetVendors|--spillRows|--aggregateKeys|--maxFeatureKeys|--maxIndexedBlocks|--maxRecordBytes|--maxReferenceBytes|--maxInputs|--balanceBasis|--openingFiles|--syntheticHistories|--syntheticAsOf|--syntheticRunDate|--syntheticAssignments|--syntheticAggregateKeys)
      case "$key" in
        --vendorMaster) vendor="$value" ;;
        --contractDimensions) contract="$value" ;;
        --refPath) ref="$value" ;;
        --syntheticHistories) histories="$value" ;;
        --syntheticAssignments) assignments="$value" ;;
        --openingFiles) opening="$value" ;;
        --maxRecordBytes) max_record="$value" ;;
      esac
      case "$key" in
        --vendorMaster|--contractDimensions|--refPath|--syntheticHistories|--syntheticAssignments) value="$(to_jvm_path "$value")" ;;
        --openingFiles) value="$(to_jvm_paths "$value")" ;;
      esac
      direct_options+=("$key" "$value")
      options+=" $key $(quote "$value")" ;;
    *) echo "Unknown option: $key" >&2; exit 1 ;;
  esac
done
[[ -n "$out" && -n "$inputs" ]] && absolute "$out" || { echo "Absolute new outPath and committed inPaths required" >&2; exit 1; }
[[ "$fan_in" =~ ^[0-9]+$ ]] && (( fan_in >= 2 && fan_in <= 128 )) || exit 1
if [[ -n "$workers" ]]; then
  [[ "$workers" =~ ^[1-9][0-9]*$ ]] || { echo "workers must be a positive integer" >&2; exit 1; }
  (( ${#workers} < 10 )) || { [[ ${#workers} == 10 ]] && (( workers <= 2147483647 )); } || { echo "workers exceeds JVM integer capacity" >&2; exit 1; }
  [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] || { echo "Parallel reporting requires VA_PIPELINE_CLASSPATH" >&2; exit 1; }
fi
if [[ -n "$prepared" ]]; then
  [[ -n "$workers" ]] || { echo "Prepared reporting sorts require --workers" >&2; exit 1; }
  IFS=, read -ra prepared_dirs <<< "$prepared"
  for path in "${prepared_dirs[@]}"; do
    absolute "$path" && [[ -s "$path/SORT_COMPLETE" ]] ||
      { echo "Incomplete prepared reporting sort: $path" >&2; exit 1; }
  done
fi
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
printf 'git=%s\ninputs=%s\noptions=%s\nengine_launch=%s\nworkers=%s\n' "$(git -C "$repo" rev-parse HEAD)" "$inputs" "$options" "$launch" "${workers:-serial}" > "$attempt/run_config.txt"
[[ -z "$prepared" ]] || printf 'prepared_sort_paths=%s\n' "$prepared" >> "$attempt/run_config.txt"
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
if [[ -n "$workers" ]]; then
  "${hash_command[@]}" \
    "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/ReportingSort.scala" \
    "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingOrigins.scala" \
    "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingRanges.scala" \
    "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingParentManifest.scala" \
    "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/ReportingPartitionCombine.scala" >> "$attempt/reporting_source_sha256.txt"
fi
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
  if [[ "$(uname -s)" == Darwin ]]; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -l "${engine[@]}") > "$attempt/$stage.log" 2>&1
  elif /usr/bin/time --version >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -v "${engine[@]}") > "$attempt/$stage.log" 2>&1
  else
    (cd "$repo/02-foundation/va_pipeline" && "${engine[@]}") > "$attempt/$stage.log" 2>&1
  fi
  record_stage "$stage" "$((SECONDS-start))"
}
run_main() {
  local stage="$1" main="$2"; shift 2
  local -a engine=(java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH")
  [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" != 1 ]] || engine+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
  engine+=("$main" "$@")
  engine=(bash "$repo/scripts/with_job_slot.sh" "reporting_$stage" "${engine[@]}")
  local start=$SECONDS
  if [[ "$(uname -s)" == Darwin ]]; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -l "${engine[@]}") > "$attempt/$stage.log" 2>&1
  elif /usr/bin/time --version >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -v "${engine[@]}") > "$attempt/$stage.log" 2>&1
  else
    (cd "$repo/02-foundation/va_pipeline" && "${engine[@]}") > "$attempt/$stage.log" 2>&1
  fi
  record_stage "$stage" "$((SECONDS-start))"
}
jvm_inputs="$(to_jvm_paths "$inputs")"; jvm_attempt="$(to_jvm_path "$attempt")"
if [[ -z "$workers" ]]; then
  run_stage extract "run --step 5v --reportProfile expanded --inPaths $(quote "$jvm_inputs") --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in$options" \
    --step 5v --reportProfile expanded --inPaths "$jvm_inputs" --outPath "$jvm_attempt" --mergeFanIn "$fan_in" "${direct_options[@]}"
  [[ -s "$attempt/EXTRACT_COMPLETE" ]] || exit 1
  run_stage reduce "run --step 5r --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in" \
    --step 5r --outPath "$jvm_attempt" --mergeFanIn "$fan_in"
  [[ -s "$attempt/REPORT_COMPLETE" ]] || exit 1
else
  sort_fan="$fan_in"; (( sort_fan <= 16 )) || sort_fan=16
  sorted="$attempt/report_order"; jvm_sorted="$(to_jvm_path "$sorted")"
  sort_args=(--inPaths "$jvm_inputs" --out "$jvm_sorted" --chunk 100000 --fanIn "$sort_fan" --workerMode true --maxRecordBytes "$max_record")
  [[ -z "$prepared" ]] || sort_args+=(--preparedPaths "$(to_jvm_paths "$prepared")")
  [[ -z "$opening" ]] || sort_args+=(--openingFiles "$(to_jvm_paths "$opening")")
  [[ -z "$vendor" ]] || sort_args+=(--vendorMaster "$(to_jvm_path "$vendor")")
  [[ -z "$contract" ]] || sort_args+=(--contractDimensions "$(to_jvm_path "$contract")")
  [[ -z "$assignments" ]] || sort_args+=(--syntheticAssignments "$(to_jvm_path "$assignments")")
  run_main sort org.universalledger.foundation.va.corpus.ReportingSort "${sort_args[@]}"
  [[ -f "$sorted/SORT_COMPLETE" ]] || exit 1
  manifest_args=(--sorted "$jvm_sorted" --out "$(to_jvm_path "$attempt/parent_manifest.csv")" --maxRecordBytes "$max_record")
  [[ -z "$vendor" ]] || manifest_args+=(--vendor "$(to_jvm_path "$sorted/DIMENSIONS/vendor.csv")")
  [[ -z "$contract" ]] || manifest_args+=(--contract "$(to_jvm_path "$sorted/DIMENSIONS/contract.csv")")
  [[ -z "$ref" ]] || manifest_args+=(--references "$(to_jvm_path "$ref")")
  [[ -z "$histories" ]] || manifest_args+=(--histories "$(to_jvm_path "$histories")")
  [[ -z "$assignments" ]] || manifest_args+=(--assignments "$(to_jvm_path "$sorted/DIMENSIONS/synthetic_assignment.csv")")
  run_main manifest org.universalledger.foundation.va.ledger.ReportingParentManifest "${manifest_args[@]}"
  run_main ranges org.universalledger.foundation.va.ledger.ReportingRanges \
    --parentManifest "$(to_jvm_path "$attempt/parent_manifest.csv")" --out "$(to_jvm_path "$attempt/vendor_ranges.csv")" \
    --sorted "$jvm_sorted" --workers "$workers" --maxRecordBytes "$max_record"
  sorted_inputs=""
  for path in "$sorted"/INPUT*; do
    [[ -d "$path" ]] || continue
    sorted_inputs+="${sorted_inputs:+,}$(to_jvm_path "$path")"
  done
  [[ -n "$sorted_inputs" ]] || { echo "No sorted reporting inputs" >&2; exit 1; }
  worker_options=()
  for ((i=0;i<${#direct_options[@]};i+=2)); do
    case "${direct_options[i]}" in --inputOrder|--openingFiles|--vendorMaster|--contractDimensions|--syntheticAssignments) ;; *) worker_options+=("${direct_options[i]}" "${direct_options[i+1]}") ;; esac
  done
  [[ -z "$vendor" ]] || worker_options+=(--vendorMaster "$(to_jvm_path "$sorted/DIMENSIONS/vendor.csv")")
  [[ -z "$contract" ]] || worker_options+=(--contractDimensions "$(to_jvm_path "$sorted/DIMENSIONS/contract.csv")")
  [[ -z "$assignments" ]] || worker_options+=(--syntheticAssignments "$(to_jvm_path "$sorted/DIMENSIONS/synthetic_assignment.csv")")
  if [[ -n "$opening" ]]; then
    sorted_opening=""
    for path in "$sorted"/OPENING/*.csv; do
      [[ -f "$path" ]] || continue
      sorted_opening+="${sorted_opening:+,}$(to_jvm_path "$path")"
    done
    [[ -n "$sorted_opening" ]] || exit 1
    worker_options+=(--openingFiles "$sorted_opening")
  fi
  mkdir "$attempt/workers"
  wave() {
    local phase="$1" i dir pid rc=0
    active=()
    for ((i=0;i<workers;i++)); do
      dir="$attempt/workers/$i"; mkdir -p "$dir"
      if [[ "$phase" == extract ]]; then
        run_main "extract_$i" org.universalledger.foundation.va.ledger.LedgerApp \
          --step 5v --reportProfile expanded --inPaths "$sorted_inputs" --outPath "$(to_jvm_path "$dir")" \
          --inputOrder presorted --reportFlow ckb --vendorRangeIndex "$(to_jvm_path "$attempt/vendor_ranges.csv")" \
          --vendorRangeWorker "$i" --compressWorkerViews true --mergeFanIn "$fan_in" "${worker_options[@]}" &
      else
        run_main "reduce_$i" org.universalledger.foundation.va.ledger.LedgerApp \
          --step 5r --outPath "$(to_jvm_path "$dir")" --mergeFanIn "$fan_in" &
      fi
      active+=("$!")
    done
    for pid in "${active[@]}"; do wait "$pid" || rc=1; done
    active=()
    (( rc == 0 )) || return "$rc"
    for ((i=0;i<workers;i++)); do
      if [[ "$phase" == extract ]]; then [[ -f "$attempt/workers/$i/EXTRACT_COMPLETE" ]] || return 1
      else [[ -f "$attempt/workers/$i/REPORT_COMPLETE" ]] || return 1; fi
    done
  }
  wave extract
  wave reduce
  worker_paths=""
  for ((i=0;i<workers;i++)); do worker_paths+="${worker_paths:+,}$(to_jvm_path "$attempt/workers/$i")"; done
  run_main combine org.universalledger.foundation.va.ledger.ReportingPartitionCombine \
    --workers "$worker_paths" --rangeIndex "$(to_jvm_path "$attempt/vendor_ranges.csv")" \
    --parentManifest "$(to_jvm_path "$attempt/parent_manifest.csv")" --outPath "$(to_jvm_path "$attempt/combined")" --mergeFanIn "$fan_in" --maxRecordBytes "$max_record"
  [[ -f "$attempt/combined/REPORT_COMPLETE" ]] || exit 1
  cp "$sorted/sort_manifest.csv" "$attempt/report_order_manifest.csv"
  mv "$attempt/combined/"* "$attempt/"
  rmdir "$attempt/combined"
  rm -rf "$attempt/workers" "$sorted"
fi
printf 'process_name,pid,wall_seconds,cpu_user_seconds,cpu_system_seconds,peak_working_set_bytes\n' > "$attempt/process_metrics.csv"
for path in "$attempt"/metric-*.csv; do [[ -f "$path" ]] || continue; cat "$path" >> "$attempt/process_metrics.csv"; rm "$path"; done
mv "$attempt" "$out"
trap - EXIT
echo "Reporting complete (separate from cost curve): $out"
