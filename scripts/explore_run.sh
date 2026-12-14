#!/usr/bin/env bash
# =============================================================================
#  explore_run.sh — lightweight launcher for EXPLORATION runs (Bash: job control only)
#
#  Purpose: run the same Scala engine (run_pipeline.sh -> LedgerApp) over a chosen set of
#  years and an identity arm, in parallel, with none of the evidence-grade ceremony:
#  no clean-tree check, no frozen build, no launch receipt, no admission queue,
#  no synthetic-input verification.
#
#  Results from this script are EXPLORATORY. They are not cost-curve evidence and must
#  not be reported as measured runs. Any finding worth keeping is re-run through
#  run_full_corpus.sh (the evidence path) before it is cited as a result.
#  Financial logic stays in Scala; this script only sequences processes.
#
#  USAGE:
#    bash scripts/explore_run.sh --name NAME --years 03,04 --arm legacy|opaque [options]
#
#  OPTIONS:
#    --name NAME        Run name; output goes to $EXPLORE_ROOT/NAME/FY<yy> (required)
#    --years LIST       Two-digit fiscal years, comma-separated (default 03,04)
#    --arm ARM          legacy : legacy identity, legacy IL layout, VendorMaster_full
#                       opaque : opaque identity (identity map), expanded IL layout
#    --postSteps LIST   Steps after prep (default 3,20,21 = post, GL, PERM_TBL). Prep is always ttl,2p,2m.
#    --withEvidence     Run the evidence tail (write_canonical_evidence.sh, interpret_run.sh, control check).
#                       Default: skipped (run_pipeline.sh --skipEvidence), which saves about 20 minutes per year.
#    --jobs N           Years run in parallel (default 4)
#    --ttlType E|R|B    Source type (default B = payments and revenue)
#    --identityMap FILE Opaque arm only (default: session-run.tmp/phase1_identity_upgrade_v1/identity_map.csv)
#    --vendorMaster FILE (default: data/VendorMaster_full.csv)
#    --raw DIR          Raw input root (default: $HOME/workspace/va_fresh_root/VARawFiles)
#    --classpath FILE   Classpath file (default: session-run.tmp/explore/classpath.txt; made by --buildClasspath)
#    --buildClasspath   Package the current working tree and refresh the classpath file, then continue
#    --clean            Delete $EXPLORE_ROOT/NAME first (default: refuse if it exists)
#
#  Defaults: EXPLORE_ROOT=<repo>/session-run.tmp/explore  (git-ignored)
#  Logs: $EXPLORE_ROOT/NAME/logs/<yy>.log ; one-line manifest: $EXPLORE_ROOT/NAME/EXPLORE_MANIFEST.txt
# =============================================================================
set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"

if [[ "${1:-}" == "--worker" ]]; then
  y="$2"
  cd "$REPO" || exit 255
  common=(--inPath "$RAW" --outPath "$RUN/FY$y" --years "$y" --curve CCP2
          --config "explore-$NAME-$ARM-fy$y" --periodGranularity monthly --ttlType "$TTL_TYPE"
          --ilLayout "$IL_LAYOUT" --vendorMaster "$VENDOR_MASTER")
  [[ "$WITH_EVIDENCE" == 1 ]] || common+=(--skipEvidence)
  echo "[$(date '+%F %T')] FY20$y start arm=$ARM"
  if [[ "$ARM" == opaque ]]; then
    # Expanded layout: prep and posting are separate calls (run_pipeline.sh step-list rule).
    bash scripts/run_pipeline.sh "${common[@]}" --steps ttl,2p,2m \
      --identityMode opaque --identityMap "$IDENTITY_MAP" --agencyUnattributed > "$RUN/logs/$y.log" 2>&1
    rc=$?
    if [[ $rc -eq 0 ]]; then
      bash scripts/run_pipeline.sh "${common[@]}" --steps "$POST_STEPS" --seedFromCommitted --fusedPosting \
        >> "$RUN/logs/$y.log" 2>&1
      rc=$?
    fi
  else
    bash scripts/run_pipeline.sh "${common[@]}" --steps "ttl,2p,2m,$POST_STEPS" > "$RUN/logs/$y.log" 2>&1
    rc=$?
  fi
  echo "[$(date '+%F %T')] FY20$y exit $rc"
  exit $rc
fi

EXPLORE_ROOT="${EXPLORE_ROOT:-$REPO/session-run.tmp/explore}"
NAME=""; YEARS="03,04"; ARM=""; POST_STEPS="3,20,21"; JOBS=4; TTL_TYPE="B"
IDENTITY_MAP="$REPO/session-run.tmp/phase1_identity_upgrade_v1/identity_map.csv"
VENDOR_MASTER="$REPO/data/VendorMaster_full.csv"
RAW="$HOME/workspace/va_fresh_root/VARawFiles"
CP_FILE="$EXPLORE_ROOT/classpath.txt"
BUILD_CP=0; CLEAN=0; WITH_EVIDENCE=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --name) NAME="$2"; shift 2 ;;
    --years) YEARS="$2"; shift 2 ;;
    --arm) ARM="$2"; shift 2 ;;
    --postSteps) POST_STEPS="$2"; shift 2 ;;
    --jobs) JOBS="$2"; shift 2 ;;
    --ttlType) TTL_TYPE="$2"; shift 2 ;;
    --identityMap) IDENTITY_MAP="$2"; shift 2 ;;
    --vendorMaster) VENDOR_MASTER="$2"; shift 2 ;;
    --raw) RAW="$2"; shift 2 ;;
    --classpath) CP_FILE="$2"; shift 2 ;;
    --buildClasspath) BUILD_CP=1; shift ;;
    --withEvidence) WITH_EVIDENCE=1; shift ;;
    --clean) CLEAN=1; shift ;;
    -h|--help) grep '^#' "$0" | sed 's/^# \{0,2\}//'; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

[[ -n "$NAME" ]] || { echo "--name is required" >&2; exit 1; }
case "$ARM" in
  legacy) IL_LAYOUT=legacy ;;
  opaque) IL_LAYOUT=expanded
          [[ -s "$IDENTITY_MAP" ]] || { echo "Identity map not found: $IDENTITY_MAP" >&2; exit 1; } ;;
  *) echo "--arm must be legacy or opaque" >&2; exit 1 ;;
esac
[[ -s "$VENDOR_MASTER" ]] || { echo "Vendor master not found: $VENDOR_MASTER" >&2; exit 1; }
[[ -d "$RAW" ]] || { echo "Raw input root not found: $RAW" >&2; exit 1; }
[[ "$JOBS" =~ ^[1-9][0-9]?$ ]] || { echo "--jobs must be 1..99" >&2; exit 1; }

if [[ "$BUILD_CP" == 1 ]]; then
  mkdir -p "$(dirname "$CP_FILE")"
  ( cd "$REPO/02-foundation/va_pipeline" &&
    sbt -batch package "export runtime:fullClasspath" 2>&1 | tail -1 > "$CP_FILE" ) || exit 1
fi
[[ -s "$CP_FILE" ]] || { echo "Classpath file missing: $CP_FILE (use --buildClasspath)" >&2; exit 1; }

RUN="$EXPLORE_ROOT/$NAME"
if [[ -e "$RUN" ]]; then
  if [[ "$CLEAN" == 1 ]]; then rm -rf "$RUN"; else echo "$RUN exists; use --clean or another --name" >&2; exit 1; fi
fi
mkdir -p "$RUN/logs" || exit 1

VENDOR_MASTER="$(cd "$(dirname "$VENDOR_MASTER")" && pwd -P)/$(basename "$VENDOR_MASTER")"
export REPO RUN NAME ARM POST_STEPS TTL_TYPE IL_LAYOUT VENDOR_MASTER IDENTITY_MAP RAW WITH_EVIDENCE
export VA_PIPELINE_CLASSPATH="$(cat "$CP_FILE")"

{
  echo "# EXPLORATORY run. Not evidence. Not a cost-curve measurement."
  echo "name=$NAME arm=$ARM years=$YEARS post_steps=$POST_STEPS ttl_type=$TTL_TYPE il_layout=$IL_LAYOUT jobs=$JOBS"
  echo "vendor_master=$VENDOR_MASTER"
  [[ "$ARM" != opaque ]] || echo "identity_map=$IDENTITY_MAP"
  echo "git=$(git -C "$REPO" rev-parse --short HEAD 2>/dev/null) dirty_files=$(git -C "$REPO" status --porcelain 2>/dev/null | wc -l | tr -d ' ')"
  echo "start=$(date '+%F %T')"
} > "$RUN/EXPLORE_MANIFEST.txt"

START=$(date +%s)
echo "$YEARS" | tr ',' '\n' | xargs -n1 -P"$JOBS" -I{} bash "$SCRIPT_DIR/explore_run.sh" --worker {}
rc=$?
echo "end=$(date '+%F %T') elapsed_s=$(( $(date +%s) - START )) rc=$rc" >> "$RUN/EXPLORE_MANIFEST.txt"
echo "explore run $NAME finished rc=$rc ($(( $(date +%s) - START )) s). Output: $RUN"
exit $rc
