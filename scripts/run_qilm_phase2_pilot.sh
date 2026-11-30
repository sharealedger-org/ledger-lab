#!/bin/bash
# Phase 2 QILM pilot: generate fixture from Phase 2 aggregate report, then
# train and score the branch-selector model on real financial populations.
# Owner-approved post-engine research; no financial engine work.
#
# Usage:
#   QILM_PYTHON=/path/to/python \
#     bash scripts/run_qilm_phase2_pilot.sh \
#       NEW_RUN_ROOT \
#       MODEL_CACHE \
#       RELATIONSHIPS_CSV
#
# Example (using the Phase 2 measured-run v2 output):
#   QILM_PYTHON=python3 \
#     bash scripts/run_qilm_phase2_pilot.sh \
#       session-run.tmp/qilm_phase2_pilot_v1 \
#       session-run.tmp/qilm-model-cache \
#       session-run.tmp/phase2_measured_v2_20261130/validation/report/relationships.csv
set -euo pipefail
repo=$(cd "$(dirname "$0")/.." && pwd)
[[ $# -eq 3 ]] || { echo "Usage: $0 NEW_RUN_ROOT MODEL_CACHE RELATIONSHIPS_CSV" >&2; exit 2; }
root=$1
cache=$2
csv=$3

[[ ! -e "$root" ]] || { echo "Run root already exists: $root" >&2; exit 2; }
[[ -f "$csv" ]]    || { echo "relationships.csv not found: $csv" >&2; exit 2; }
mkdir -p "$root"
root=$(cd "$root" && pwd)
mkdir -p "$cache"
cache=$(cd "$cache" && pwd)
fixture="$root/fixture"

# ------------------------------------------------------------------
# 1. Run the Phase 2 fixture spec and generate the Scala fixture.
# ------------------------------------------------------------------
cd "$repo/02-foundation/va_pipeline"
sbt "testOnly org.universalledger.foundation.va.ledger.QilmPhase2FixtureSpec" \
    "Test / runMain org.universalledger.foundation.va.ledger.QilmPhase2Fixture \"$csv\" \"$fixture\""
[[ -f "$fixture/FIXTURE_COMPLETE" ]] || { echo "Fixture generation failed" >&2; exit 1; }
echo "Fixture complete: $(cat "$fixture/FIXTURE_COMPLETE")"

cd "$repo"

# ------------------------------------------------------------------
# 2. Run Python contract tests (reuse the existing test suite which
#    validates the fixture schema independently of which fixture it is).
# ------------------------------------------------------------------
"${QILM_PYTHON:-python3}" -m unittest discover -s scripts -p test_qilm_exploration_pilot.py

# ------------------------------------------------------------------
# 3. Freeze Python dependencies.
# ------------------------------------------------------------------
"${QILM_PYTHON:-python3}" -m pip freeze > "$root/dependency-freeze.txt"

# ------------------------------------------------------------------
# 4. Run the Phase 2 model pilot.
#    Uses the same qilm_exploration_pilot.py unchanged — the fixture
#    schema is identical (same CSV headers, same branch names).
# ------------------------------------------------------------------
exec "${QILM_PYTHON:-python3}" scripts/qilm_exploration_pilot.py \
    --fixture "$fixture" --out "$root/model-run" --cache "$cache"
