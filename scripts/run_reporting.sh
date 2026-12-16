#!/usr/bin/env bash
# Expanded analytical reporting only: distinct JVMs for 5v extract and 5r spill reduction.
# No source transformation, accounting logic, posting, or cost-curve mutation in this wrapper.
# Usage: run_reporting.sh --inPaths DIR[,DIR] --outPath NEW_DIR [--vendorMaster CSV]
# Optional: --contractDimensions CSV --remitterDimensions CSV --refPath DIR --packetVendors ID[,ID]
# --spillRows N --aggregateKeys N --mergeFanIn N --maxFeatureKeys N
# --maxIndexedBlocks N --maxRecordBytes N --maxReferenceBytes N --maxInputs N
# --balanceBasis period_movements|opening_plus_movements --openingFiles FILE[,FILE]
# --inputOrder indexed|presorted|expanded-il
# --partitionPlan FILE --lanes N (instead of --inPaths)
# TSV without a header: range ID, yearly input directories (comma separated),
# vendor master, contracts, remitters, assignments. Use - for an absent reference.
set -euo pipefail
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
out=""; inputs=""; options=""; fan_in=16; direct_options=(); vendor_views=0
partition_plan=""; lanes=4; allow_serial=0; input_order=""; partition_inputs=(); vendors=(); contracts=(); remitters=(); assignments=()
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
    --allowSerial) [[ "$value" == true ]] || exit 1; allow_serial=1 ;;
    --partitionPlan) partition_plan="$value" ;;
    --lanes) lanes="$value" ;;
    --mergeFanIn) fan_in="$value" ;;
    --inputOrder|--periodGranularity|--vendorMaster|--contractDimensions|--remitterDimensions|--refPath|--packetVendors|--spillRows|--aggregateKeys|--maxFeatureKeys|--maxIndexedBlocks|--maxRecordBytes|--maxReferenceBytes|--maxInputs|--balanceBasis|--openingFiles|--syntheticHistories|--syntheticAsOf|--syntheticCutoffExclusive|--syntheticRunDate|--syntheticAssignments|--syntheticAggregateKeys|--movementSourceView|--vendorViews|--viewPartialKeys)
      case "$key" in
        --vendorViews) [[ "$value" == true ]] || { echo "--vendorViews accepts only true" >&2; exit 1; }; vendor_views=1 ;;
        --viewPartialKeys) [[ "$value" =~ ^[1-9][0-9]{0,8}$ ]] || { echo "--viewPartialKeys must be a positive integer" >&2; exit 1; } ;;
        --vendorMaster|--contractDimensions|--remitterDimensions|--refPath|--syntheticHistories|--syntheticAssignments) value="$(to_jvm_path "$value")" ;;
        --openingFiles) value="$(to_jvm_paths "$value")" ;;
      esac
      if [[ "$key" == --inputOrder ]]; then input_order="$value"; fi
      direct_options+=("$key" "$value")
      options+=" $key $(quote "$value")" ;;
    *) echo "Unknown option: $key" >&2; exit 1 ;;
  esac
done
[[ -n "$out" ]] && absolute "$out" || { echo "Absolute new outPath required" >&2; exit 1; }
[[ "$lanes" =~ ^[1-9][0-9]{0,2}$ ]] || exit 1
if (( vendor_views )); then
  [[ -n "$partition_plan" && "$options" == *" --viewPartialKeys "* ]] ||
    { echo "--vendorViews true requires --partitionPlan and --viewPartialKeys" >&2; exit 1; }
fi
if [[ -n "$partition_plan" ]]; then
  [[ -z "$inputs" && -f "$partition_plan" ]] || { echo "Use either --partitionPlan or --inPaths" >&2; exit 1; }
  for option in "${direct_options[@]+"${direct_options[@]}"}"; do
    case "$option" in
      --inputOrder|--vendorMaster|--contractDimensions|--remitterDimensions|--syntheticAssignments|--openingFiles)
        echo "Partition input options come from --partitionPlan" >&2; exit 1 ;;
    esac
  done
  while IFS=$'\t' read -r id paths vendor contract remitter assignment extra; do
    [[ "$id" == "${#partition_inputs[@]}" && -n "$paths" && -n "$assignment" && -z "$extra" ]] ||
      { echo "Expected contiguous zero-based partition IDs and six TSV columns" >&2; exit 1; }
    for path in "$vendor" "$contract" "$remitter" "$assignment"; do
      [[ "$path" == - ]] || { absolute "$path" && [[ -f "$path" ]]; } ||
        { echo "Missing partition reference $path" >&2; exit 1; }
    done
    partition_inputs+=("$paths"); vendors+=("$vendor"); contracts+=("$contract")
    remitters+=("$remitter"); assignments+=("$assignment")
    inputs+="${inputs:+,}$paths"
  done < "$partition_plan"
fi
[[ -n "$inputs" ]] || { echo "Committed reporting inputs are required" >&2; exit 1; }
[[ "$fan_in" =~ ^[0-9]+$ ]] && (( fan_in >= 2 && fan_in <= 128 )) || exit 1
case "${VA_WINDOWS_RESOURCE_METRICS:-0}" in 0|1) ;; *) echo "Invalid VA_WINDOWS_RESOURCE_METRICS" >&2; exit 1 ;; esac
if [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" == 1 ]]; then
  case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) ;; *) echo "Windows metrics require Windows" >&2; exit 1 ;; esac
  [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] || { echo "Windows metrics require VA_PIPELINE_CLASSPATH" >&2; exit 1; }
fi
[[ ! -e "$out" && ! -e "$out.attempt" ]] || { echo "Output/attempt exists; choose a new path" >&2; exit 1; }
IFS=, read -ra input_dirs <<< "$inputs"
if [[ -z "$partition_plan" && "$input_order" == expanded-il ]] && (( ${#input_dirs[@]} > 1 && ! allow_serial )); then
  echo "Multi-year expanded reporting requires a committed --partitionPlan. Use --allowSerial true only with explicit owner approval." >&2
  exit 1
fi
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
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/SyntheticReporting.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/PartitionViews.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/PartitionViewReduce.scala" \
  "$repo/02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/CKBViews.scala" > "$attempt/reporting_source_sha256.txt"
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
  local rc=0
  local -a engine=(sbt -batch "$command")
  if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
    engine=(java -Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m -cp "$VA_PIPELINE_CLASSPATH")
    [[ "${VA_WINDOWS_RESOURCE_METRICS:-0}" != 1 ]] || engine+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
    engine+=(org.universalledger.foundation.va.ledger.LedgerApp "$@")
  fi
  local start=$SECONDS
  if [[ "$stage" == extract-* ]]; then
    engine=(bash -c ': > "$1"; shift; exec "$@"' _ "$attempt/partitions/${stage#extract-}/STARTED" "${engine[@]}")
  fi
  engine=(bash "$repo/scripts/with_job_slot.sh" "reporting_$stage" "${engine[@]}")
  if [[ "$(uname -s)" == Darwin ]] && /usr/bin/time -l /usr/bin/true >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -l "${engine[@]}") > "$attempt/$stage.log" 2>&1 || rc=$?
  elif /usr/bin/time --version >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -v "${engine[@]}") > "$attempt/$stage.log" 2>&1 || rc=$?
  elif /usr/bin/time -p /usr/bin/true >/dev/null 2>&1; then
    (cd "$repo/02-foundation/va_pipeline" && /usr/bin/time -p "${engine[@]}") > "$attempt/$stage.log" 2>&1 || rc=$?
  else
    (cd "$repo/02-foundation/va_pipeline" && "${engine[@]}") > "$attempt/$stage.log" 2>&1 || rc=$?
  fi
  record_stage "$stage" "$((SECONDS-start))" || return 1
  return "$rc"
}
jvm_inputs="$(to_jvm_paths "$inputs")"; jvm_attempt="$(to_jvm_path "$attempt")"
if [[ -n "$partition_plan" ]]; then
  count="${#partition_inputs[@]}"
  mkdir "$attempt/partitions"
  for ((i=0; i<count; i++)); do
    mkdir "$attempt/partitions/$i"
    printf '%s\tpartitions/%s\n' "$i" "$i"
  done > "$attempt/reporting_partitions.tsv.tmp"
  mv "$attempt/reporting_partitions.tsv.tmp" "$attempt/reporting_partitions.tsv"
  cp "$partition_plan" "$attempt/ipid_input_plan.tsv"
  printf 'lanes=%s\npartitions=%s\n' "$lanes" "$count" >> "$attempt/run_config.txt"
  extract_partition() {
    local id="$1" dir="$attempt/partitions/$1" paths dest arg value
    local -a refs=()
    local ref_options=""
    paths="$(to_jvm_paths "${partition_inputs[$id]}")"
    dest="$(to_jvm_path "$dir")"
    for arg in vendorMaster contractDimensions remitterDimensions syntheticAssignments; do
      case "$arg" in
        vendorMaster) value="${vendors[$id]}" ;;
        contractDimensions) value="${contracts[$id]}" ;;
        remitterDimensions) value="${remitters[$id]}" ;;
        syntheticAssignments) value="${assignments[$id]}" ;;
      esac
      [[ "$value" != - ]] || continue
      value="$(to_jvm_path "$value")"
      refs+=("--$arg" "$value")
      ref_options+=" --$arg $(quote "$value")"
    done
    if run_stage "extract-$id" "run --step 5v --reportProfile expanded --inputOrder expanded-il --ipidPartition $id --ipidPartitionCount $count --inPaths $(quote "$paths") --outPath $(quote "$dest") --mergeFanIn $fan_in$options$ref_options" \
      --step 5v --reportProfile expanded --inputOrder expanded-il --ipidPartition "$id" --ipidPartitionCount "$count" \
      --inPaths "$paths" --outPath "$dest" --mergeFanIn "$fan_in" \
      "${direct_options[@]+"${direct_options[@]}"}" "${refs[@]+"${refs[@]}"}" && [[ -s "$dir/EXTRACT_COMPLETE" ]]; then
      return 0
    fi
    : > "$dir/FAILED"
    return 1
  }
  next=0; rc=0; extracts=""
  while (( next<count || ${#active[@]}>0 )); do
    still_running=()
    for pid in "${active[@]+"${active[@]}"}"; do
      if kill -0 "$pid" 2>/dev/null; then
        still_running+=("$pid")
      else
        wait "$pid" || rc=1
      fi
    done
    active=("${still_running[@]+"${still_running[@]}"}")
    while (( rc==0 && next<count && ${#active[@]}<lanes )); do
      extract_partition "$next" &
      active+=("$!")
      extracts+="${extracts:+,}$attempt/partitions/$next"
      next=$((next+1))
    done
    (( ${#active[@]}>0 )) || break
    sleep 0.2
  done
  (( rc==0 )) || exit "$rc"
  extracts="$(to_jvm_paths "$extracts")"
  # Stage 7c: one 5w process per view (A, C, D, F, G reduce partials; B, E, R concatenate range files). They are
  # independent of each other and of 5r, so all start when the extracts commit, under the shared job-slot admission.
  view_pids=()
  if (( vendor_views )); then
    for view in A B C D E F G R; do
      run_stage "view-$view" "run --step 5w --view $view --outPath $(quote "$jvm_attempt") --extractPaths $(quote "$extracts")" \
        --step 5w --view "$view" --outPath "$jvm_attempt" --extractPaths "$extracts" &
      view_pids+=("$!"); active+=("$!")
    done
  fi
  view_rc=0
  run_stage reduce "run --step 5r --outPath $(quote "$jvm_attempt") --extractPaths $(quote "$extracts") --sortLanes $lanes --mergeFanIn $fan_in" \
    --step 5r --outPath "$jvm_attempt" --extractPaths "$extracts" --sortLanes "$lanes" --mergeFanIn "$fan_in" || view_rc=$?
  for pid in ${view_pids[@]+"${view_pids[@]}"}; do wait "$pid" || view_rc=1; done
  (( view_rc == 0 )) || exit "$view_rc"
  if (( vendor_views )); then
    for view in A B C D E F G R; do [[ -s "$attempt/VIEW_${view}_COMPLETE" ]] || { echo "View $view did not commit" >&2; exit 1; }; done
  fi
else
run_stage extract "run --step 5v --reportProfile expanded --inPaths $(quote "$jvm_inputs") --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in$options" \
  --step 5v --reportProfile expanded --inPaths "$jvm_inputs" --outPath "$jvm_attempt" --mergeFanIn "$fan_in" "${direct_options[@]}"
[[ -s "$attempt/EXTRACT_COMPLETE" ]] || exit 1
run_stage reduce "run --step 5r --outPath $(quote "$jvm_attempt") --mergeFanIn $fan_in" \
  --step 5r --outPath "$jvm_attempt" --mergeFanIn "$fan_in"
fi
[[ -s "$attempt/REPORT_COMPLETE" ]] || exit 1
printf 'process_name,pid,wall_seconds,cpu_user_seconds,cpu_system_seconds,peak_working_set_bytes\n' > "$attempt/process_metrics.csv"
for path in "$attempt"/metric-*.csv; do [[ -f "$path" ]] || continue; cat "$path" >> "$attempt/process_metrics.csv"; rm "$path"; done
mv "$attempt" "$out"
trap - EXIT
echo "Reporting complete (separate from cost curve): $out"
