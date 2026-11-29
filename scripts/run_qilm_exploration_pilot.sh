#!/bin/bash
# Scala fixture preparation followed by local, post-engine model training.
set -euo pipefail
repo=$(cd "$(dirname "$0")/.." && pwd)
[[ $# -eq 2 ]] || { echo "Usage: $0 NEW_RUN_ROOT MODEL_CACHE" >&2; exit 2; }
root=$1
cache=$2
[[ ! -e "$root" ]] || { echo "Run root already exists: $root" >&2; exit 2; }
mkdir -p "$root"
root=$(cd "$root" && pwd)
mkdir -p "$cache"
cache=$(cd "$cache" && pwd)
fixture="$root/fixture"
if command -v cygpath >/dev/null 2>&1; then
    fixture=$(cygpath -m "$fixture")
fi
cd "$repo/02-foundation/va_pipeline"
sbt "testOnly org.universalledger.foundation.va.ledger.QilmFixtureSpec org.universalledger.foundation.va.ledger.FinancialTupleExplorerSpec" \
    "Test / runMain org.universalledger.foundation.va.ledger.QilmFixture \"$fixture\""
cd "$repo"
"${QILM_PYTHON:-python}" -m unittest discover -s scripts -p test_qilm_exploration_pilot.py
"${QILM_PYTHON:-python}" -m pip freeze > "$root/dependency-freeze.txt"
exec "${QILM_PYTHON:-python}" scripts/qilm_exploration_pilot.py \
    --fixture "$root/fixture" --out "$root/model-run" --cache "$cache"
