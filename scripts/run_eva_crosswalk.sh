#!/usr/bin/env bash
# run_eva_crosswalk.sh — build the eVA→VA vendor-ID crosswalk
#
# Usage:
#   bash scripts/run_eva_crosswalk.sh \
#     --evaDir   /path/to/eVA_opendata \
#     --master   data/VendorMaster.csv \
#     --out      data/eva_crosswalk_v1
#
# Requires:
#   - eVA procurement CSV files (eva_procurement_{2016..2027}.csv) in --evaDir
#   - VendorMaster.csv with instID and instHolderName columns at --master
#   - Scala project compiled (runs via sbt from 02-foundation/va_pipeline)
#
# Output (in --out directory):
#   eva_crosswalk.csv      — eva_id, va_vendor_id, eva_vendor_name, va_vendor_name, match_quality
#   CROSSWALK_COMPLETE     — gate marker with total/matched/unmatched counts
#
# After completion, check match rates:
#   grep -c 'EXACT_NORMALIZED' data/eva_crosswalk_v1/eva_crosswalk.csv
#   grep -c 'NO_MATCH'         data/eva_crosswalk_v1/eva_crosswalk.csv

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

EVA_DIR=""
MASTER_CSV=""
OUT_DIR=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --evaDir)   EVA_DIR="$2";   shift 2 ;;
    --master)   MASTER_CSV="$2"; shift 2 ;;
    --out)      OUT_DIR="$2";    shift 2 ;;
    *) echo "Unknown argument: $1"; exit 1 ;;
  esac
done

if [[ -z "$EVA_DIR" || -z "$MASTER_CSV" || -z "$OUT_DIR" ]]; then
  echo "Usage: $0 --evaDir <dir> --master <VendorMaster.csv> --out <outDir>"
  exit 1
fi

if [[ ! -d "$EVA_DIR" ]]; then
  echo "ERROR: evaDir does not exist: $EVA_DIR"; exit 1
fi
if [[ ! -f "$MASTER_CSV" ]]; then
  echo "ERROR: VendorMaster not found: $MASTER_CSV"; exit 1
fi
if [[ -d "$OUT_DIR" ]]; then
  echo "ERROR: Output directory already exists: $OUT_DIR"; exit 1
fi

START_S=$(date +%s)
echo "$(date '+%Y-%m-%dT%H:%M:%S') [eva-crosswalk] starting"
echo "  evaDir:    $EVA_DIR"
echo "  masterCsv: $MASTER_CSV"
echo "  out:       $OUT_DIR"

cd "$REPO_ROOT/02-foundation/va_pipeline"
sbt "runMain org.universalledger.foundation.va.corpus.EvaCrosswalk \
  --evaDir '$EVA_DIR' \
  --masterCsv '$MASTER_CSV' \
  --out '$OUT_DIR'"

END_S=$(date +%s)
ELAPSED=$(( END_S - START_S ))
echo "$(date '+%Y-%m-%dT%H:%M:%S') [eva-crosswalk] completed in ${ELAPSED}s"

if [[ -f "$OUT_DIR/CROSSWALK_COMPLETE" ]]; then
  echo "Gate: $(cat "$OUT_DIR/CROSSWALK_COMPLETE")"
  MATCHED=$(grep -c 'EXACT_NORMALIZED' "$OUT_DIR/eva_crosswalk.csv" || echo 0)
  NOMATCH=$(grep -c 'NO_MATCH'         "$OUT_DIR/eva_crosswalk.csv" || echo 0)
  echo "Match summary: $MATCHED matched, $NOMATCH unmatched"
else
  echo "ERROR: CROSSWALK_COMPLETE not found — run failed"
  exit 1
fi
