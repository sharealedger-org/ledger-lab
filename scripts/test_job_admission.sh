#!/usr/bin/env bash
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
helper="$repo/scripts/with_job_slot.sh"
driver="$repo/scripts/run_full_corpus.sh"
work="$repo/.admission-test-$$"
mkdir "$work"
trap 'rm -rf "$work"' EXIT

# The shared initializer records the available snapshot and CPU allowance;
# a second coordinator joins the original budget without double-counting
# already-running jobs against a new free-memory snapshot.
(
  unset VA_ADMISSION_DIR VA_ADMISSION_SLOTS VA_ADMISSION_JOB_MIB VA_ADMISSION_RESERVE_MIB VA_ADMISSION_RESERVE_CPUS VA_ADMISSION_JOB_CPUS
  unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JAVA_OPTS SBT_OPTS
  source "$repo/scripts/job_admission.sh"
  export VA_ADMISSION_JOB_MIB=1 VA_ADMISSION_RESERVE_MIB=0 VA_ADMISSION_RESERVE_CPUS=0 VA_ADMISSION_JOB_CPUS=1
  initialize_job_admission "$work/initialized"
  [[ -f "$VA_ADMISSION_DIR/resources" && -d "$VA_ADMISSION_DIR/events" ]]
  [[ "$VA_ADMISSION_SLOTS" == "$(cat "$VA_ADMISSION_DIR/slots")" ]]
  [[ "$VA_ADMISSION_TOTAL_KIB" -ge "$VA_ADMISSION_AVAILABLE_KIB" && "$VA_ADMISSION_AVAILABLE_KIB" -ge "$VA_ADMISSION_USABLE_KIB" ]]
  [[ "$JAVA_TOOL_OPTIONS" == *-XX:ActiveProcessorCount=1* ]]
  if command -v java >/dev/null 2>&1; then
    java -XX:+PrintFlagsFinal -version 2>&1 | grep -Eq 'ActiveProcessorCount[[:space:]]*=[[:space:]]*1([[:space:]]|$)'
  fi
  original="$VA_ADMISSION_DIR"
  initialize_job_admission "$work/unused"
  [[ "$VA_ADMISSION_DIR" == "$original" && ! -e "$work/unused" ]]
  if (export VA_ADMISSION_JOB_CPUS=2; initialize_job_admission "$work/unused"); then exit 1; fi
  if (export JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2; initialize_job_admission "$work/unused"); then exit 1; fi
  if (export VA_ADMISSION_SLOTS=9999; initialize_job_admission "$work/unused"); then exit 1; fi
)
if (( $(awk -F= '$1=="cpu_count" {print $2}' "$work/initialized/resources") >= 2 )); then (
  unset VA_ADMISSION_DIR VA_ADMISSION_SLOTS VA_ADMISSION_JOB_MIB VA_ADMISSION_RESERVE_MIB VA_ADMISSION_RESERVE_CPUS VA_ADMISSION_JOB_CPUS
  unset JDK_JAVA_OPTIONS _JAVA_OPTIONS JAVA_OPTS SBT_OPTS
  source "$repo/scripts/job_admission.sh"
  export VA_ADMISSION_JOB_MIB=1 VA_ADMISSION_RESERVE_MIB=0 VA_ADMISSION_RESERVE_CPUS=0 VA_ADMISSION_JOB_CPUS=2
  export JAVA_TOOL_OPTIONS="-Dexample=yes -XX:ActiveProcessorCount=2"
  initialize_job_admission "$work/two_cpus"
  [[ "$JAVA_TOOL_OPTIONS" == "-Dexample=yes -XX:ActiveProcessorCount=2" ]]
  (( VA_ADMISSION_SLOTS <= VA_ADMISSION_CPU_COUNT / 2 ))
  if command -v java >/dev/null 2>&1; then
    java -XX:+PrintFlagsFinal -version 2>&1 | grep -Eq 'ActiveProcessorCount[[:space:]]*=[[:space:]]*2([[:space:]]|$)'
  fi
); fi
mkdir -p "$work/budget/events" "$work/active" "$work/failures"
printf '2\n' > "$work/budget/slots"
export VA_ADMISSION_DIR="$work/budget" VA_ADMISSION_SLOTS=2

# Independent prep, posting and view callers compete for the same two slots.
pids=()
for label in prep1 chain1 prep2 chain2 views prep3; do
  bash "$helper" "$label" bash -c '
    mkdir "$1/active/$2"
    count=0
    for path in "$1"/active/*; do [[ -d "$path" ]] && count=$((count+1)); done
    (( count <= 2 )) || : > "$1/violation"
    (( count == 2 )) && : > "$1/overlap"
    sleep 0.5
    rmdir "$1/active/$2"
  ' _ "$work" "$label" &
  pids+=("$!")
done
for pid in "${pids[@]}"; do wait "$pid"; done
[[ ! -e "$work/violation" && -e "$work/overlap" ]]
[[ "$(find "$work/budget/events" -name '*.start' | wc -l | tr -d ' ')" == 6 ]]
[[ "$(find "$work/budget/events" -name '*.end' | wc -l | tr -d ' ')" == 6 ]]
! compgen -G "$work/budget/slot_*" >/dev/null

# A failed command keeps its exact status and releases its slot.
rc=0
bash "$helper" failure bash -c 'exit 37' || rc=$?
[[ "$rc" == 37 ]]
bash "$helper" after_failure bash -c 'exit 0'
! compgen -G "$work/budget/slot_*" >/dev/null

# A pre-existing failure must stop admitted work, including a queued caller.
export VA_ADMISSION_FAILURE_DIR="$work/failures"
: > "$work/failures/previous.fail"
rc=0
bash "$helper" blocked bash -c 'touch "$1/launched"' _ "$work" || rc=$?
[[ "$rc" == 125 && ! -e "$work/launched" ]]
rm "$work/failures/previous.fail"
rc=0
bash "$helper" failing bash -c 'exit 41' || rc=$?
[[ "$rc" == 41 ]]
compgen -G "$work/failures/*.fail" >/dev/null
rc=0
bash "$helper" blocked_again bash -c 'touch "$1/launched"' _ "$work" || rc=$?
[[ "$rc" == 125 && ! -e "$work/launched" ]]
rm "$work"/failures/*.fail

# Failure while a caller is queued must prevent that caller from starting.
mkdir -p "$work/single/events"
printf '1\n' > "$work/single/slots"
export VA_ADMISSION_DIR="$work/single" VA_ADMISSION_SLOTS=1
bash "$helper" held bash -c '
  : > "$1/ready"
  while [[ ! -e "$1/release" ]]; do sleep 0.1; done
  exit 42
' _ "$work" &
held=$!
while [[ ! -e "$work/ready" ]]; do sleep 0.1; done
bash "$helper" queued bash -c 'touch "$1/launched"' _ "$work" &
queued=$!
sleep 0.3
: > "$work/release"
rc=0; wait "$held" || rc=$?; [[ "$rc" == 42 ]]
rc=0; wait "$queued" || rc=$?; [[ "$rc" == 125 && ! -e "$work/launched" ]]
! compgen -G "$work/single/slot_*" >/dev/null
unset VA_ADMISSION_FAILURE_DIR

# Termination of the wrapper does not free the slot while its command runs.
bash "$helper" signal bash -c '
  : > "$1/signal_ready"
  while [[ ! -e "$1/signal_release" ]]; do sleep 0.1; done
' _ "$work" &
held=$!
while [[ ! -e "$work/signal_ready" ]]; do sleep 0.1; done
kill -TERM "$held"
bash "$helper" next bash -c 'touch "$1/next_started"' _ "$work" &
queued=$!
sleep 0.3
[[ ! -e "$work/next_started" && -d "$work/single/slot_1" ]]
: > "$work/signal_release"
rc=0; wait "$held" || rc=$?; [[ "$rc" == 143 ]]
wait "$queued"
[[ -e "$work/next_started" && ! -d "$work/single/slot_1" ]]
# A dead owner's lease is never silently stolen.
mkdir "$work/single/slot_1"
printf 'pid=99999999\n' > "$work/single/slot_1/owner"
rc=0
bash "$helper" stale true || rc=$?
[[ "$rc" == 2 && -d "$work/single/slot_1" ]]
rm "$work/single/slot_1/owner"
rmdir "$work/single/slot_1"
export VA_ADMISSION_DIR="$work/budget" VA_ADMISSION_SLOTS=2

for invalid in 0 -1 01 1x 10000; do
  if VA_ADMISSION_SLOTS="$invalid" bash "$helper" invalid true; then
    echo "accepted invalid slot count: $invalid" >&2; exit 1
  fi
done
if VA_ADMISSION_SLOTS=1 bash "$helper" mismatch true; then exit 1; fi
if env -u VA_ADMISSION_SLOTS bash "$helper" partial true; then exit 1; fi
if env -u VA_ADMISSION_DIR bash "$helper" partial true; then exit 1; fi
env -u VA_ADMISSION_DIR -u VA_ADMISSION_SLOTS bash "$helper" standalone true

# Worker preflight must preserve the existing failure propagation.
mkdir "$work/markers"
: > "$work/markers/existing.fail"
rc=0
MARKERS="$work/markers" WALL="$work/wall" LANES=1 VA_PIPELINE_CLASSPATH=dummy \
  bash "$driver" --worker prep 03 || rc=$?
[[ "$rc" == 255 && ! -e "$work/markers/prep_03.ok" ]]
rc=0
MARKERS="$work/markers" WALL="$work/wall" \
  bash "$driver" --worker chain 03 || rc=$?
[[ "$rc" == 255 ]]
rm "$work/markers/existing.fail"
: > "$work/failures/joint.fail"
rc=0
MARKERS="$work/markers" WALL="$work/wall" LANES=1 VA_PIPELINE_CLASSPATH=dummy VA_ADMISSION_FAILURE_DIR="$work/failures" \
  bash "$driver" --worker prep 03 || rc=$?
[[ "$rc" == 255 && ! -e "$work/markers/prep_03.ok" ]]
args=(--root "$work/root" --logs "$work/logs" --outRoot "$work/output" --noDashboard)
if bash "$driver" "${args[@]}" --lanes 0; then exit 1; fi
if bash "$driver" "${args[@]}" --chainWidth 0; then exit 1; fi
if env -u VA_ADMISSION_DIR -u VA_ADMISSION_SLOTS VA_ADMISSION_JOB_MIB=0 bash "$driver" "${args[@]}"; then exit 1; fi
if env -u VA_ADMISSION_DIR -u VA_ADMISSION_SLOTS VA_ADMISSION_JOB_MIB= bash "$driver" "${args[@]}"; then exit 1; fi
if env -u VA_ADMISSION_SLOTS bash "$driver" "${args[@]}"; then exit 1; fi
echo "JOB_ADMISSION: PASS"
