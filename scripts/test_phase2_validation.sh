#!/usr/bin/env bash
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d "$repo/.validation-test.XXXXXX")"
cleanup() {
  [[ "$work" == "$repo"/.validation-test.* && -d "$work" ]] || return 2
  find "$work" -type f -delete
  find "$work" -depth -type d -empty -delete
}
trap cleanup EXIT
export REAL_BASH="$(command -v bash)"
export SLOT_HELPER="$repo/scripts/with_job_slot.sh"
mkdir "$work/bin"
export FAKE_JAVA="$work/bin/java"
cat > "$FAKE_JAVA" <<'MOCK'
#!/bin/bash
set -euo pipefail
mode=""; out=""
while (( $# )); do
  case "$1" in
    --mode) mode="$2"; shift ;;
    --mock-report) mode=reporting ;;
    *ConnectedViewsCheck) mode=connected ;;
    --out|--outPath|--report) out="$2"; shift ;;
  esac
  shift
done
[[ -n "$mode" && -n "$out" ]]
if command -v cygpath >/dev/null 2>&1; then out="$(cygpath -u "$out")"; fi
mkdir "$CASE_ROOT/active-$mode"
count="$(find "$CASE_ROOT" -maxdepth 1 -type d -name 'active-*' | wc -l)"
(( count <= VA_ADMISSION_SLOTS )) || : > "$CASE_ROOT/oversubscribed"
sleep 0.15
rmdir "$CASE_ROOT/active-$mode"
[[ "$TEST_CASE" != "$mode-failure" ]] || exit 42
mkdir -p "$out"
case "$mode" in
  financial)
    [[ "$TEST_CASE" == missing-financial-marker ]] ||
      printf 'PASS\n' > "$out/FINANCIAL_CHECK_COMPLETE"
    [[ "$TEST_CASE" != changed-input ]] ||
      printf 'changed\n' >> "$CASE_ROOT/input/source_lineage.csv"
    [[ "$TEST_CASE" != changed-runtime ]] ||
      printf 'changed\n' >> "$CASE_ROOT/runtime.jar" ;;
  reporting)
    [[ "$TEST_CASE" == missing-report-marker ]] ||
      printf 'PASS\n' > "$out/REPORT_COMPLETE" ;;
  connected) : > "$CASE_ROOT/connected-ran" ;;
esac
[[ "$TEST_CASE" == missing-process-receipt ]] ||
  printf 'WINDOWS_PROCESS_RESOURCE mock=1\n'
MOCK
cat > "$work/bin/bash" <<'MOCK'
#!/bin/bash
set -euo pipefail
if [[ "${1:-}" == */scripts/run_reporting.sh ]]; then
  shift
  exec "$REAL_BASH" "$SLOT_HELPER" report_mock "$REAL_BASH" "$FAKE_JAVA" --mock-report "$@"
fi
exec "$REAL_BASH" "$@"
MOCK
chmod +x "$work/bin/java" "$work/bin/bash"
export PATH="$work/bin:$PATH" VA_WINDOWS_RESOURCE_METRICS=1
unset VA_ADMISSION_FAILURE_DIR JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JAVA_OPTS SBT_OPTS
export VA_ADMISSION_SLOTS=1
for test_case in success financial-failure reporting-failure connected-failure \
    missing-financial-marker missing-report-marker changed-input changed-runtime \
    missing-process-receipt mismatched-config-years empty-runtime-entry; do
  export TEST_CASE="$test_case" CASE_ROOT="$work/$test_case"
  mkdir -p "$CASE_ROOT/input" "$CASE_ROOT/financial/FY31/metrics" "$CASE_ROOT/budget/events"
  for file in source_lineage.csv config.csv cardinality_manifest.csv; do
    printf 'fixture\n' > "$CASE_ROOT/input/$file"
  done
  last_year=2031
  [[ "$test_case" != mismatched-config-years ]] || last_year=2032
  printf 'key,value\nfirstYear,2031\nlastYear,%s\n' "$last_year" > "$CASE_ROOT/input/config.csv"
  printf 'status\n"complete"\n' > "$CASE_ROOT/financial/FY31/metrics/run_manifest.csv"
  printf '1\n' > "$CASE_ROOT/budget/slots"
  printf 'host=%s\ncpu_count=2\ntotal_kib=8388608\navailable_kib=8388608\navailable_source=test\nusable_kib=8388608\nusable_source=test\njob_mib=2048\nreserve_mib=4096\njob_cpus=1\nreserve_cpus=1\ndetected_slots=1\n' \
    "$(uname -n)" > "$CASE_ROOT/budget/resources"
  export VA_ADMISSION_DIR="$CASE_ROOT/budget"
  printf 'mock runtime\n' > "$CASE_ROOT/runtime.jar"
  export VA_PIPELINE_CLASSPATH="$CASE_ROOT/runtime.jar"
  if [[ "$test_case" == empty-runtime-entry ]]; then
    case "$(uname -s)" in
      MINGW*|MSYS*|CYGWIN*) VA_PIPELINE_CLASSPATH+=';' ;;
      *) VA_PIPELINE_CLASSPATH+=: ;;
    esac
  fi
  rc=0
  "$REAL_BASH" "$repo/scripts/run_phase2_validation.sh" --input "$CASE_ROOT/input" \
    --financial "$CASE_ROOT/financial" --out "$CASE_ROOT/result" --years 31 \
    > "$CASE_ROOT/driver.log" 2>&1 || rc=$?
  [[ ! -e "$CASE_ROOT/oversubscribed" ]]
  ! compgen -G "$CASE_ROOT/budget/slot_*" >/dev/null
  if [[ "$test_case" == success ]]; then
    [[ "$rc" == 0 && -s "$CASE_ROOT/result/VALIDATION_COMPLETE" && -e "$CASE_ROOT/connected-ran" ]]
    [[ ! -e "$CASE_ROOT/result.attempt" ]]
    [[ "$(find "$CASE_ROOT/budget/events" -name '*.start' | wc -l | tr -d ' ')" == 3 ]]
    [[ "$(find "$CASE_ROOT/budget/events" -name '*.end' | wc -l | tr -d ' ')" == 3 ]]
  else
    [[ "$rc" != 0 && ! -e "$CASE_ROOT/result" && -s "$CASE_ROOT/result.attempt/FAILED" ]]
    [[ ! -e "$CASE_ROOT/result.attempt/VALIDATION_COMPLETE" ]]
    if [[ "$test_case" != connected-failure && "$test_case" != changed-input && "$test_case" != changed-runtime ]]; then
      [[ ! -e "$CASE_ROOT/connected-ran" ]]
    fi
  fi
  printf 'PASS joint gate %s\n' "$test_case"
done
