#!/usr/bin/env bash
# Non-measured source generation and the existing one-time input admission.
# Usage: prepare_ccp_pilot_inputs.sh NEW_ROOT PROFILE CALIBRATION
set -euo pipefail
repo=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
out=${1:?new absolute root}
profile=${2:?synthetic configuration CSV}
calibration=${3:?declared annual calibration CSV}
: "${VA_PIPELINE_CLASSPATH:?Pinned compiled Scala classpath required}"
[[ "$out" == /* && "$profile" == /* && "$calibration" == /* && -s "$profile" && -s "$calibration" ]]
mkdir "$out"
stage=generation
trap 'rc=$?; if ((rc)); then printf "failed %s rc=%s\n" "$stage" "$rc" > "$out/STATUS"; fi' EXIT
if command -v caffeinate >/dev/null 2>&1; then caffeinate -i -s -w $$ & fi
printf '%s\n' "$stage" > "$out/STATUS"
java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.corpus.PhaseTwoCorpus \
  --config "$profile" --calibration "$calibration" --base "$repo/data/synthetic/connected_reporting_v1" \
  --histories "$repo/data/synthetic/reclass_history_v1" --out "$out/inputs" > "$out/generation.log" 2>&1
stage=admission
printf '%s\n' "$stage" > "$out/STATUS"
java -Xms256m -Xmx1024m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.corpus.PhaseTwoCheck \
  --mode verify-inputs --input "$out/inputs" > "$out/admission.log" 2>&1
(cd "$out/inputs" && shasum -a 256 manifest.csv synthetic_assignments.csv range_references.tsv) > "$out/snapshot.sha256"
shasum -a 256 "$profile" "$calibration" > "$out/source_config.sha256"
printf 'complete\n' > "$out/STATUS"
