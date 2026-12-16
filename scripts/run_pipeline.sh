#!/usr/bin/env bash
# =============================================================================
#  run_pipeline.sh — Universal Ledger ARE/AL/ALE Pipeline Runner
#
#  Runs the full Financial System Patterns pipeline (or a subset) for one
#  or more fiscal years.  Each step is independently scriptable so a human
#  learner, a shell script, or an AI agent can drive it the same way.
#
#  USAGE:
#    bash run_pipeline.sh [OPTIONS]
#
#  OPTIONS:
#    -i, --inPath   DIR    Input data root  (default: /VAdata/data/)
#        --poPath   DIR    Directory holding VA_opendata_FY20YY.txt for step 2p.
#                          Default: first of IN_PATH/poData, IN_PATH/../VAPOData,
#                          IN_PATH/VAPOData, IN_PATH that contains the file.
#        --paymentPath DIR Directory holding FY<YY>q<Q>exp.txt for step 2.
#                          Default: IN_PATH, else IN_PATH/payment when it has the file.
#    -o, --outPath  DIR    Output data root (default: /VAdata/data/)
#    -y, --years    LIST   Comma-separated two-digit fiscal years (default: 03)
#                          e.g. --years 03,04,05
#        --ttlType  E|R|B APA expenditure, revenue, or both (default: E).
#        --vendorMaster FILE Explicit existing identity/name master for TTL and step 2.
#        --identityMode legacy|opaque  Opaque mode writes IdentityCrosswalkFY*.csv.
#                           Use --steps ttl, 2p, or ttl,2p,2m,3,20.
#        --identityMap FILE Phase 1 identity registry. Required for opaque PO.
#        --agencyUnattributed Assign agency-grain financial rows an opaque unattributed ID.
#        --ilLayout legacy|expanded  Expanded IL uses the 18-field key and embedded movement measures.
#        VA_PIPELINE_CLASSPATH  Optional exported sbt runtime classpath. When set,
#                          launch compiled LedgerApp directly instead of sbt.
#    -s, --steps    LIST   Comma-separated step numbers to run   (default: 2,3)
#                          e.g.  --steps 2,3,5,4
#                          Steps: ttl=APATechnicalTransformLayer,
#                                 1=poToPayMatch(Spark), 2=transStandardize,
#                                 2p=POStandardize, 2m=MergePaymentPO,
#                                 3=post, 4=contraCreation(LAST),
#                                 5=dataAggregation(ViewSpec-driven pivot),
#                                 5v=CKBViews(four analytical view tables),
#                                 6=financialAllocation, 7=consolidation,
#                                 8=forecastingBudgeting,
#                                 9=arrangementReclass(before 4 and 5),
#                                 10=initFiles, 11=DPBSpark(Spark),
#                                 12=booked currency revaluation engine,
#                                 20=GLPost, 21=PermutationGenerator
#                          Experiment curve configurations (Paper 1 cost curves):
#                            CCP1 (GL + permutation table):  --steps 2,2p,2m,3,20,21
#                            CCP2 (instrument ledger):       --steps 2,2p,2m,3
#                            CCP3 (CCP2 + views):            --steps 2,2p,2m,3,5v
#                          Legacy curve configurations:
#                            C1 (Post only):              --steps 2,3
#                            C2 (Post+Analysis):          --steps 2,3,5
#                            C3 (Post+Analysis+Reval):    --steps 2,3,5,8,9
#                            C4 (Full pipeline):          --steps 2,3,5,6,7,8,9,4
#    -c, --curve    LABEL  Experiment curve label: C1, C2, C3, C4 (default: C1)
#    -d, --config   DESC   Short config description written to cost_surface.csv
#                          (e.g. "minimal-materialization" or "full-views")
#        --profile  NAME   Named workload profile for evidence and interpretation
#        --materialization NAME  Materialization policy (derive-report, persist-sjes, etc.)
#    -l, --logFile  FILE   Append control-total output to this file
#                          (default: pipeline_results.log in outPath)
#        --skipEvidence    EXPLORATION ONLY. Skip write_canonical_evidence.sh, interpret_run.sh and the
#                          reconciliation-control check after the last step. Default: off (they run).
#                          The run is then not evidence and not a cost-curve point.
#    -h, --help            Print this help and exit
#
#  STEP GUIDE (no external data or Spark required):
#    Step 2 reads FY<YY>q<quarter>exp.txt plus VendorMaster.csv from --inPath
#    and writes SortedJE*.csv to --outPath. Step 3 reads those SortedJE files
#    from --outPath and writes LDGR<YYYY>.csv. For the checked-in fixture, run:
#      bash scripts/run_repo_fixture_smoke_test.sh
#
#  EXAMPLES:
#    # C1 baseline (fixture data):
#    bash run_pipeline.sh --inPath ./data --outPath ./data/output \
#                         --years 03 --steps 2,3 --curve C1 --config post-only
#
#    # C2 Post+Analysis — measures marginal cost of reporting materialization:
#    bash run_pipeline.sh --inPath ./data --outPath ./data/output \
#                         --years 03 --steps 2,3,5 --curve C2 --config full-views
#
#    # C4 full pipeline (fixture data — requires AllocationRules.csv etc.):
#    bash run_pipeline.sh --inPath ./data --outPath ./data/output \
#                         --years 03 --steps 2,3,5,6,7,8,9,4 --curve C4 --config full
#
#    # Run FY03–FY06 C2 (full VA data required):
#    bash run_pipeline.sh --inPath /VAdata/data --outPath /VAdata/data \
#                         --years 03,04,05,06 --steps 2,3,5 --curve C2
#
#    # Run just contra creation (step 4) to verify reconciliation:
#    bash run_pipeline.sh --steps 4 --years 05
#
#  OUTPUTS (in addition to pipeline_results.log):
#    cost_surface.csv — one row per run, accumulates across runs:
#      run_id, run_timestamp, curve, config_description, years, steps,
#      total_compute_s, total_storage_bytes, master_file_count, total_cost_proxy
#    The master_file_count (AHI metric) = count of enabled=Y rows in ViewSpec.csv.
#    The total_cost_proxy = total_compute_s + (total_storage_bytes / 1e6) +
#                           (master_file_count * 10).
#    An agent can drive successive rows by varying --curve, --config, and
#    ViewSpec.csv between runs.
#
#  AGENTIC / PROGRAMMATIC USE:
#    Each step writes its control totals to stdout AND appends a structured
#    summary line to the log file.  An agent can:
#      - Call this script with different --years, --steps, --curve, --config
#      - Read pipeline_results.log for per-step timing and storage
#      - Read cost_surface.csv for the full cross-run experiment record
#      - Edit ViewSpec.csv between runs to vary materialization level
#      - Vary reference data (AllocationRules.csv etc.) between runs
#
#  NOTES:
#    - Steps 1 and 11 require Apache Spark to be installed.
#    - Steps 2 and 3 are pure Scala — no Spark required.
#    - Run step 10 (initFiles) once before the first pipeline run on new data.
#    - Step 3 (post) reads from outPath (where step 2 writes SortedJE files).
#
#  *(c) Copyright IBM Corporation. 2018
#  * SPDX-License-Identifier: Apache-2.0
#  * By Kip Twitchell
#  2025 - Scriptable pipeline runner added (Bob AI)
# =============================================================================

set -euo pipefail

# ── defaults ──────────────────────────────────────────────────────────────────
IN_PATH="/VAdata/data/"
OUT_PATH="/VAdata/data/"
YEARS="03"
STEPS="2,3"
LOG_FILE=""
CURVE="C1"
CONFIG_DESC="default"
WORKLOAD_PROFILE="legacy"
MATERIALIZATION_PROFILE="unspecified"
PERIOD_GRANULARITY="monthly"
PO_PATH=""
PAYMENT_PATH=""
SEED_FROM_COMMITTED="N"
VIEW_IN_PATHS=""
TTL_TYPE="E"
VENDOR_MASTER=""
IDENTITY_MODE="legacy"
IL_LAYOUT="legacy"
MONTHLY_JOURNAL_PARTITIONS=""
SOURCE_UNTIL_MONTH=""
PARTY_INPUTS=""
FUSED_POSTING=false
SYNTHETIC_CONTROL_INPUT=""
AGENCY_UNATTRIBUTED="false"
IDENTITY_MAP=""
SKIP_EVIDENCE="N"

# ── arg parsing ───────────────────────────────────────────────────────────────
while [[ $# -gt 0 ]]; do
  case "$1" in
    -i|--inPath)   IN_PATH="$2";     shift 2 ;;
    -o|--outPath)  OUT_PATH="$2";    shift 2 ;;
    -y|--years)    YEARS="$2";       shift 2 ;;
    -s|--steps)    STEPS="$2";       shift 2 ;;
    -l|--logFile)  LOG_FILE="$2";    shift 2 ;;
    -c|--curve)    CURVE="$2";       shift 2 ;;
    -d|--config)   CONFIG_DESC="$2"; shift 2 ;;
    --profile)     WORKLOAD_PROFILE="$2"; shift 2 ;;
    --materialization) MATERIALIZATION_PROFILE="$2"; shift 2 ;;
    --periodGranularity) PERIOD_GRANULARITY="$2"; shift 2 ;;
    --poPath)      PO_PATH="$2";      shift 2 ;;
    --paymentPath) PAYMENT_PATH="$2"; shift 2 ;;
    --seedFromCommitted) SEED_FROM_COMMITTED="Y"; shift ;;
    --viewInPaths) VIEW_IN_PATHS="$2"; shift 2 ;;
    --ttlType)     TTL_TYPE="$2"; shift 2 ;;
    --vendorMaster) VENDOR_MASTER="$2"; shift 2 ;;
    --identityMode) IDENTITY_MODE="$2"; shift 2 ;;
    --ilLayout) IL_LAYOUT="$2"; shift 2 ;;
    --monthlyJournalPartitions) MONTHLY_JOURNAL_PARTITIONS="$2"; shift 2 ;;
    --sourceUntilMonth) SOURCE_UNTIL_MONTH="$2"; shift 2 ;;
    --partyInputs) PARTY_INPUTS="$2"; shift 2 ;;
    --fusedPosting) FUSED_POSTING=true; shift ;;
    --syntheticControlInput) SYNTHETIC_CONTROL_INPUT="$2"; shift 2 ;;
    --agencyUnattributed) AGENCY_UNATTRIBUTED="true"; shift ;;
    --identityMap) IDENTITY_MAP="$2"; shift 2 ;;
    --skipEvidence) SKIP_EVIDENCE="Y"; shift ;;
    -h|--help)     grep '^#' "$0" | sed 's/^# \{0,2\}//'; exit 0 ;;
    *) echo "Unknown option: $1"; exit 1 ;;
  esac
done

case "$TTL_TYPE" in E|R|B) ;; *) echo "--ttlType must be E, R, or B" >&2; exit 1 ;; esac
case "$IDENTITY_MODE" in legacy|opaque) ;; *) echo "--identityMode must be legacy or opaque" >&2; exit 1 ;; esac
case "$IL_LAYOUT" in legacy|expanded) ;; *) echo "--ilLayout must be legacy or expanded" >&2; exit 1 ;; esac
if [[ -n "$MONTHLY_JOURNAL_PARTITIONS" ]]; then
  [[ "$MONTHLY_JOURNAL_PARTITIONS" =~ ^[1-9][0-9]?$ &&
     "$MONTHLY_JOURNAL_PARTITIONS" -le 64 && "$IL_LAYOUT" == expanded &&
     "$IDENTITY_MODE" == opaque && "$PERIOD_GRANULARITY" == monthly && "$STEPS" == ttl,2p,2m ]] ||
    { echo "Monthly journal partitions require 1–64 ranges and opaque expanded monthly preparation." >&2; exit 1; }
fi
if [[ -n "$SOURCE_UNTIL_MONTH" ]]; then
  [[ -n "$MONTHLY_JOURNAL_PARTITIONS" && "$SOURCE_UNTIL_MONTH" =~ ^20[0-9]{2}-(0[1-9]|1[0-2])$ ]] ||
    { echo "Source replay cutoff requires monthly journal partitions and a YYYY-MM boundary." >&2; exit 1; }
fi
if [[ "$IL_LAYOUT" == expanded ]]; then
  [[ "$PERIOD_GRANULARITY" == monthly || "$PERIOD_GRANULARITY" == annual ]] ||
    { echo "Expanded IL requires monthly or annual periods" >&2; exit 1; }
  case "$STEPS" in
    ttl,2p,2m|ttl,2p,2m,3,20)
      [[ "$IDENTITY_MODE" == opaque ]] || { echo "Expanded preparation requires opaque identities" >&2; exit 1; }
      ;;
    3|3,20,21)
      [[ "$SEED_FROM_COMMITTED" == Y ]] || { echo "Expanded posting requires --seedFromCommitted" >&2; exit 1; }
      ;;
    5v) ;;
    *) echo "Unsupported steps for expanded IL: $STEPS" >&2; exit 1 ;;
  esac
fi
[[ "$AGENCY_UNATTRIBUTED" == false || "$IDENTITY_MODE" == opaque ]] ||
  { echo "--agencyUnattributed requires opaque identity mode" >&2; exit 1; }
if [[ "$IDENTITY_MODE" == opaque ]]; then
  case "$STEPS" in
    ttl) ;;
    2p|ttl,2p,2m|ttl,2p,2m,3,20)
      [[ -n "$IDENTITY_MAP" ]] || { echo "Opaque PO identity requires --identityMap" >&2; exit 1; }
      ;;
    *) echo "Opaque identity requires --steps ttl, 2p, ttl,2p,2m, or ttl,2p,2m,3,20" >&2; exit 1 ;;
  esac
fi
if [[ -n "$IDENTITY_MAP" ]]; then
  [[ -f "$IDENTITY_MAP" ]] || { echo "Identity map not found: $IDENTITY_MAP" >&2; exit 1; }
  IDENTITY_MAP="$(cd "$(dirname "$IDENTITY_MAP")" && pwd)/$(basename "$IDENTITY_MAP")"
fi
WINDOWS_RESOURCE_METRICS="${VA_WINDOWS_RESOURCE_METRICS:-0}"
case "$WINDOWS_RESOURCE_METRICS" in 0|1) ;; *) echo "VA_WINDOWS_RESOURCE_METRICS must be 0 or 1" >&2; exit 1 ;; esac
if [[ "$WINDOWS_RESOURCE_METRICS" == 1 ]]; then
  case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) ;; *) echo "Windows resource metrics require Windows Git Bash" >&2; exit 1 ;; esac
  [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]] || { echo "Windows resource metrics require direct Scala launch" >&2; exit 1; }
fi
if [[ -n "$VENDOR_MASTER" && ! -f "$VENDOR_MASTER" ]]; then
  echo "Vendor master not found: $VENDOR_MASTER" >&2; exit 1
fi
# S1: Scala steps run from a different directory; hand them an absolute path.
if [[ -n "$VENDOR_MASTER" ]]; then
  VENDOR_MASTER="$(cd "$(dirname "$VENDOR_MASTER")" && pwd -P)/$(basename "$VENDOR_MASTER")" || exit 1
fi

read_windows_resource() {
  local output="$1" lines line
  lines="$(printf '%s\n' "$output" | grep -c '^WINDOWS_PROCESS_RESOURCE ' || true)"
  [[ "$lines" == 1 ]] || { echo "Expected exactly one Windows process resource receipt; got $lines" >&2; return 1; }
  line="$(printf '%s\n' "$output" | grep '^WINDOWS_PROCESS_RESOURCE ')"
  WINDOWS_PID="$(printf '%s\n' "$line" | sed -nE 's/.* pid=([0-9]+).*/\1/p')"
  WINDOWS_PEAK_RSS="$(printf '%s\n' "$line" | sed -nE 's/.* peak_working_set_bytes=([0-9]+).*/\1/p')"
  WINDOWS_CPU_USER="$(printf '%s\n' "$line" | sed -nE 's/.* cpu_user_seconds=([0-9.]+).*/\1/p')"
  WINDOWS_CPU_SYSTEM="$(printf '%s\n' "$line" | sed -nE 's/.* cpu_system_seconds=([0-9.]+).*/\1/p')"
  [[ "$WINDOWS_PID" =~ ^[0-9]+$ && "$WINDOWS_PEAK_RSS" =~ ^[0-9]+$ && "$WINDOWS_PEAK_RSS" -gt 0 &&
     "$WINDOWS_CPU_USER" =~ ^[0-9]+(\.[0-9]+)?$ && "$WINDOWS_CPU_SYSTEM" =~ ^[0-9]+(\.[0-9]+)?$ ]] || {
    echo "Invalid Windows process resource receipt: $line" >&2; return 1;
  }
}

# ── derived values ────────────────────────────────────────────────────────────
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
SBT_PROJECT="$REPO_ROOT/02-foundation/va_pipeline"

COMMITTED_OUT_PATH="$OUT_PATH"
RUN_ID="run_$(date '+%Y%m%d_%H%M%S')_$$"
ATTEMPT_ROOT="${COMMITTED_OUT_PATH%/}.generations"
ATTEMPT_OUT_PATH="${ATTEMPT_ROOT%/}/${RUN_ID}"
OUT_PATH="$ATTEMPT_OUT_PATH"

cleanup_failed_attempt() {
  if [[ -n "${ATTEMPT_OUT_PATH:-}" && -d "$ATTEMPT_OUT_PATH" ]]; then
    if [[ -f "$LOG_FILE" ]]; then
      cp "$LOG_FILE" "$ATTEMPT_ROOT/${RUN_ID}.failed.log"
    fi
    rm -rf "$ATTEMPT_OUT_PATH"
    echo "Failed attempt cleaned: $ATTEMPT_OUT_PATH" >&2
  fi
}

# Git Bash (MSYS) makes `ln -s` silently COPY the target unless native symlinks
# are requested. When native symlinks are unavailable, Windows directory
# junctions provide the same generation-pointer behavior without elevation.
case "$(uname -s 2>/dev/null)" in
  MINGW*|MSYS*|CYGWIN*) export MSYS=winsymlinks:nativestrict ;;
esac

create_directory_link() {
  local target="$1"
  local link="$2"
  if ln -s "$target" "$link" 2>/dev/null; then
    [[ -L "$link" ]] && return 0
  fi

  case "$(uname -s 2>/dev/null)" in
    MINGW*|MSYS*|CYGWIN*)
      local junction_dir batch win_link win_target win_batch result
      junction_dir="$(mktemp -d "$ATTEMPT_ROOT/junction.XXXXXX")" || return 1
      batch="$junction_dir/create.cmd"
      win_link="$(cygpath -w "$link")" || { rmdir "$junction_dir"; return 1; }
      win_target="$(cygpath -w "$target")" || { rmdir "$junction_dir"; return 1; }
      printf '@echo off\r\nmklink /J "%s" "%s"\r\n' "$win_link" "$win_target" > "$batch"
      win_batch="$(cygpath -w "$batch")" || { rm -rf "$junction_dir"; return 1; }
      if cmd.exe //c call "$win_batch" > "$junction_dir/create.log" 2>&1; then
        result=0
      else
        cat "$junction_dir/create.log" >&2
        result=1
      fi
      rm -rf "$junction_dir"
      if [[ $result -eq 0 && -L "$link" ]]; then
        return 0
      fi
      echo "create_directory_link: could not create a symlink or junction at $link" >&2
      return 1
      ;;
    *)
      echo "create_directory_link: could not create a symlink at $link" >&2
      return 1
      ;;
  esac
}

commit_attempt() {
  local final_dir="$1"
  local attempt_dir="$2"
  if [[ -d "$final_dir" && ! -L "$final_dir" ]]; then
    local legacy_dir
    legacy_dir="$(mktemp -d "$ATTEMPT_ROOT/legacy.XXXXXX")"
    rmdir "$legacy_dir"
    mv "$final_dir" "$legacy_dir"
    create_directory_link "$legacy_dir" "$final_dir" || { mv "$legacy_dir" "$final_dir"; return 1; }
  fi
  local next_link="${final_dir}.next.$$"
  if ! create_directory_link "$attempt_dir" "$next_link"; then
    [[ ! -L "$next_link" ]] || rm -f "$next_link"
    return 1
  fi
  if [[ -L "$final_dir" ]]; then
    if [[ "$(uname -s)" == "Darwin" ]]; then
      mv -fh "$next_link" "$final_dir"
    else
      mv -fT "$next_link" "$final_dir"
    fi
  else
    mv "$next_link" "$final_dir"
  fi
  if [[ "${VA_DEFER_GENERATION_CLEANUP:-0}" == 1 ]]; then
    echo "[retention] Generations retained for AIM and post-run cleanup: $ATTEMPT_ROOT"
  else
    prune_old_generations "$ATTEMPT_ROOT" 2
  fi
}

# Prune old generations — keep the two most recent run_* directories plus the
# one currently symlinked from the committed path.  Legacy.* directories older
# than the retained run_* dirs are also removed.
# Called on commit for standalone runs that retain their existing policy.
prune_old_generations() {
  local attempt_root="$1"
  local keep="${2:-2}"        # number of run_* dirs to keep (default: 2)
  [[ -d "$attempt_root" ]] || return 0

  # Collect all run_* dirs sorted newest-first (by last-modification time).
  local dirs=()
  while IFS= read -r d; do
    dirs+=("$d")
  done < <(find "$attempt_root" -maxdepth 1 -type d -name 'run_*' \
             | xargs -d '\n' ls -dt 2>/dev/null)

  local n=${#dirs[@]}
  if [[ $n -le $keep ]]; then
    return 0
  fi

  # Remove all beyond the most-recent $keep entries.
  local removed=0
  for (( i=keep; i<n; i++ )); do
    local dir="${dirs[$i]}"
    # Safety check: never remove the directory currently pointed to by a symlink.
    local resolved
    resolved="$(readlink -f "${attempt_root%.generations}" 2>/dev/null || true)"
    [[ "$resolved" == "$dir" ]] && continue
    echo "[prune_generations] Removing old run dir: $dir"
    rm -rf "$dir"
    removed=$((removed + 1))
  done

  # Also prune legacy.* directories that are no longer referenced by any symlink.
  while IFS= read -r ldir; do
    # Check if any symlink in attempt_root points to this legacy dir.
    local referenced=0
    while IFS= read -r lnk; do
      if [[ "$(readlink -f "$lnk" 2>/dev/null)" == "$ldir" ]]; then
        referenced=1; break
      fi
    done < <(find "$attempt_root" -maxdepth 1 -type l 2>/dev/null)
    if [[ $referenced -eq 0 ]]; then
      echo "[prune_generations] Removing unreferenced legacy dir: $ldir"
      rm -rf "$ldir"
      removed=$((removed + 1))
    fi
  done < <(find "$attempt_root" -maxdepth 1 -type d -name 'legacy.*' 2>/dev/null)

  [[ $removed -gt 0 ]] && echo "[prune_generations] Pruned $removed old generation(s) from $attempt_root"
  return 0
}

# The engine now lives below the repository root. Normalize relative data paths
# before invoking sbt so callers can continue using --inPath data.
is_absolute_path() {
  [[ "$1" = /* || "$1" =~ ^[A-Za-z]:[\\/] || "$1" = //* ]]
}

is_absolute_path "$IN_PATH" || IN_PATH="$REPO_ROOT/$IN_PATH"
[[ -z "$PO_PATH" ]]      || is_absolute_path "$PO_PATH"      || PO_PATH="$REPO_ROOT/$PO_PATH"
[[ -z "$PAYMENT_PATH" ]] || is_absolute_path "$PAYMENT_PATH" || PAYMENT_PATH="$REPO_ROOT/$PAYMENT_PATH"
is_absolute_path "$COMMITTED_OUT_PATH" || COMMITTED_OUT_PATH="$REPO_ROOT/$COMMITTED_OUT_PATH"
is_absolute_path "$OUT_PATH" || OUT_PATH="$REPO_ROOT/$OUT_PATH"
ATTEMPT_ROOT="${COMMITTED_OUT_PATH%/}.generations"
ATTEMPT_OUT_PATH="${ATTEMPT_ROOT%/}/${RUN_ID}"
OUT_PATH="$ATTEMPT_OUT_PATH"
IN_PATH="${IN_PATH%/}/"
OUT_PATH="${OUT_PATH%/}/"
[[ -z "$LOG_FILE" ]] && LOG_FILE="${OUT_PATH%/}/pipeline_results.log"
COST_SURFACE="${OUT_PATH%/}/cost_surface.csv"
VIEWSPEC="${IN_PATH%/}/ViewSpec.csv"

# ── helpers ───────────────────────────────────────────────────────────────────

# Convert a POSIX path to a Windows drive-qualified path for the JVM when
# running under Git Bash / MINGW where cygpath is available.  No-op elsewhere.
to_jvm_path() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -m "$1"
  else
    echo "$1"
  fi
}

log() {
  local msg="[$(date '+%Y-%m-%d %H:%M:%S')] $*"
  echo "$msg"
  echo "$msg" >> "$LOG_FILE"
}

# Row counts use wc -l (newline count). Engine outputs are println-terminated, so this equals the
# former awk NR count; it is several times faster on the 10M+ row merged files.
count_file_rows() {
  local file="$1" n
  if [[ -f "$file" ]]; then n=$(wc -l < "$file" | tr -d ' '); printf '%s\n' "${n:-0}"; else printf '0\n'; fi
}

count_data_rows() {
  local file="$1" n
  if [[ -f "$file" ]]; then
    n=$(wc -l < "$file" | tr -d ' '); n=${n:-0}
    printf '%s\n' "$(( n > 0 ? n - 1 : 0 ))"
  else
    printf '0\n'
  fi
}

count_file_bytes() {
  local file="$1"
  [[ -f "$file" ]] && wc -c < "$file" | tr -d ' ' || printf '0\n'
}

# One-read rule (mirrors SortedJEInputs.scala): when SortedJEFY<YY>merged.csv exists, steps 3/20/21
# read it plus the derived files (_FXR/_ALLOC/_CONTRA/_RECLASS) and skip the 2m inputs, which hold
# the same rows. Prints one file per line. Orchestration of file selection only; no financial logic.
oneread_sje_files() {
  local year="$1" f merged="$OUT_PATH/SortedJEFY${1}merged.csv"
  for f in "$OUT_PATH/SortedJEFY${year}"*.csv; do
    [[ -f "$f" ]] || continue
    if [[ -f "$merged" && "$f" != "$merged" && "$f" != *_FXR* && "$f" != *_ALLOC* \
          && "$f" != *_CONTRA* && "$f" != *_RECLASS* ]]; then
      continue
    fi
    printf '%s\n' "$f"
  done
}

# Directory that holds the step-2 payment file FY<YY>q<Q>exp.txt (explicit --paymentPath wins).
resolve_payment_dir() {
  local year="$1" quarter_number="$2" d
  if [[ -n "$PAYMENT_PATH" ]]; then printf '%s\n' "${PAYMENT_PATH%/}"; return; fi
  for d in "${IN_PATH%/}" "${IN_PATH%/}/payment"; do
    [[ -f "$d/FY${year}q${quarter_number}exp.txt" ]] && { printf '%s\n' "$d"; return; }
  done
  printf '%s\n' "${IN_PATH%/}"
}

# Directory that holds the step-2p PO file VA_opendata_FY20<YY>.txt (explicit --poPath wins).
resolve_po_dir() {
  local year="$1" d
  if [[ -n "$PO_PATH" ]]; then printf '%s\n' "${PO_PATH%/}"; return; fi
  for d in "${IN_PATH%/}/poData" "$(dirname "${IN_PATH%/}")/VAPOData" \
           "${IN_PATH%/}/VAPOData" "${IN_PATH%/}"; do
    [[ -f "$d/VA_opendata_FY20${year}.txt" ]] && { printf '%s\n' "$d"; return; }
  done
  # Nothing has the file: keep the historic behaviour (an existing sibling VAPOData dir, else
  # IN_PATH) so the engine reports the missing file itself.
  d="$(dirname "${IN_PATH%/}")/VAPOData"
  if [[ -d "$d" ]]; then printf '%s\n' "$d"; else printf '%s\n' "${IN_PATH%/}"; fi
}

directory_bytes() {
  local directory="$1"
  [[ -d "$directory" ]] || { printf '0\n'; return; }
  find "$directory" -type f -exec wc -c {} \; | awk '{ total += $1 } END { printf "%.0f\n", total }'
}

run_step() {
  local step="$1" year="$2" quarter="${3:-01}"
  local quarter_number=$((10#$quarter))
  log "START  step=$step  year=$year  quarter=$quarter"

  local vm_arg=""
  if [[ "$step" == "2" || "$step" == "ttl" ||
        ( "$IDENTITY_MODE" == opaque && ( "$step" == "2p" || "$step" == "2m" ) ) ]]; then
    local vm_candidate
    for vm_candidate in \
      "$VENDOR_MASTER" \
      "$IN_PATH/VendorMaster_full.csv" \
      "$IN_PATH/VendorMaster_enriched.csv" \
      "$IN_PATH/VendorMaster.csv" \
      "$REPO_ROOT/data/VendorMaster_full.csv" \
      "$REPO_ROOT/data/VendorMaster.csv"; do
      if [[ -f "$vm_candidate" ]]; then
        vm_arg=" --vendormaster $vm_candidate"
        break
      fi
    done
  fi
  local ref_arg=""
  if [[ "$step" == "ttl" ]]; then
    # refPath: directory containing aRef*.txt — look beside IN_PATH first, then REPO_ROOT/data
    local ref_candidate
    for ref_candidate in \
      "$(dirname "$IN_PATH")" \
      "$REPO_ROOT/data"; do
      if [[ -f "$ref_candidate/aRefAgencyCSV.txt" ]]; then
        ref_arg=" --refPath $ref_candidate"
        break
      fi
    done
  fi
  local allocation_rules_arg=""
  if [[ "$step" == "6" && -f "$IN_PATH/AllocationRules.csv" ]]; then
    allocation_rules_arg=" --allocationRules $IN_PATH"
  fi
  local fx_args=""
  if [[ "$step" == "12" ]]; then
    fx_args=" --fxRates $IN_PATH/booked_fx_rates.csv --fxRules $IN_PATH/booked_fx_rules.csv"
  fi

  local input_file="" output_file="" input_bytes="0" output_file_bytes="0"
  local records_read="?" records_written="?"
  case "$step" in
    ttl)
      # TTL step: reads the FY subdirectory tree.
      # Output file reference: first SortedJEFY file found (monthly or quarterly naming).
      input_file="$IN_PATH"
      output_file=""
      for _ttl_f in "$OUT_PATH/SortedJEFY${year}_"*"_exp.csv" \
                    "$OUT_PATH/SortedJEFY${year}q1exp.csv"; do
        [[ -f "$_ttl_f" ]] && { output_file="$_ttl_f"; break; }
      done
      [[ -n "$output_file" ]] || output_file="$OUT_PATH/SortedJEFY${year}q1exp.csv"
      # Accumulate input bytes across all 12 monthly source files under the FY directory
      input_bytes=0
      for apa_file in "$IN_PATH/FY ${year:0:2}2${year:1:1}? Expenditure/"*.csv \
                       "$IN_PATH/All Expenditures for Fiscal Year 20${year}"*/*.csv; do
        [[ -f "$apa_file" ]] || continue
        input_bytes=$((input_bytes + $(count_file_bytes "$apa_file")))
      done
      ;;
    2)
      input_file="$(resolve_payment_dir "$year" "$quarter_number")/FY${year}q${quarter_number}exp.txt"
      output_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      records_read=$(count_data_rows "$input_file")
      ;;
    2p)
      input_file="$(resolve_po_dir "$year")/VA_opendata_FY20${year}.txt"
      output_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}PO.csv"
      if [[ -z "$MONTHLY_JOURNAL_PARTITIONS" ]]; then
        records_read=$(count_data_rows "$input_file")
      fi
      ;;
    2m)
      # Input: all payment SortedJE files (monthly or quarterly) + PO file
      output_file="$OUT_PATH/SortedJEFY${year}merged.csv"
      # Use first available payment file as representative input_file for logging
      input_file=""
      for _2m_f in "$OUT_PATH/SortedJEFY${year}_"*"_exp.csv" \
                   "$OUT_PATH/SortedJEFY${year}q"*"exp.csv"; do
        [[ -f "$_2m_f" ]] && { input_file="$_2m_f"; break; }
      done
      [[ -n "$input_file" ]] || input_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      records_read=0
      input_bytes=0
      for sje_file in "$OUT_PATH/SortedJEFY${year}_"*"_exp.csv" \
                      "$OUT_PATH/SortedJEFY${year}q"*"exp.csv" \
                      "$OUT_PATH/SortedJEFY${year}rev.csv" \
                      "$OUT_PATH/SortedJEFY${year}q"*"PO.csv" \
                      "$OUT_PATH/SortedJEFY${year}_"*"PO.csv"; do
        [[ -f "$sje_file" ]] || continue
        input_bytes=$((input_bytes + $(count_file_bytes "$sje_file")))
      done
      ;;
    3)
      input_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      output_file="$OUT_PATH/LDGR20${year}.csv"
      records_read=0
      input_bytes=0
      while IFS= read -r sje_file; do
        input_bytes=$((input_bytes + $(count_file_bytes "$sje_file")))
      done < <(oneread_sje_files "$year")
      ;;
    5v)
      # Step 5v produces four view files; use the merged SJE as reference input
      input_file="$OUT_PATH/SortedJEFY${year}merged.csv"
      [[ -f "$input_file" ]] || input_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      output_file="$OUT_PATH/view_monthly_order_volume.csv"
      ;;
    20)
      # GLPost: accumulates account-keyed balances from all SortedJEFY*.csv files
      input_file="$OUT_PATH/SortedJEFY${year}merged.csv"
      [[ -f "$input_file" ]] || input_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      output_file="$OUT_PATH/GL20${year}.csv"
      input_bytes=0
      records_read=0
      while IFS= read -r sje_file; do
        input_bytes=$((input_bytes + $(count_file_bytes "$sje_file")))
      done < <(oneread_sje_files "$year")
      ;;
    21)
      # PermutationGenerator: same input glob as step 20
      input_file="$OUT_PATH/SortedJEFY${year}merged.csv"
      [[ -f "$input_file" ]] || input_file="$OUT_PATH/SortedJEFY${year}q${quarter_number}exp.csv"
      output_file="$OUT_PATH/PERM_TBL20${year}.csv"
      input_bytes=0
      records_read=0
      while IFS= read -r sje_file; do
        input_bytes=$((input_bytes + $(count_file_bytes "$sje_file")))
      done < <(oneread_sje_files "$year")
      ;;
    6)
      input_file="$OUT_PATH/LDGR20${year}.csv"
      output_file="$OUT_PATH/ALLOC_SJE20${year}.csv"
      records_read=$(count_data_rows "$input_file")
      ;;
    12)
      input_file="$OUT_PATH/LDGR20${year}_OPENING.csv"
      output_file="$OUT_PATH/SortedJEFY${year}_FXR.csv"
      records_read=$(count_data_rows "$input_file")
      ;;
  esac
  if [[ "$step" != "3" && "$step" != "20" && "$step" != "21" && "$step" != "ttl" && "$step" != "2m" ]]; then
    input_bytes=$(count_file_bytes "$input_file")
  fi

  local start_epoch
  start_epoch=$(date +%s)

  # Capture engine output while relaying it through the inherited stderr descriptor.
  relay_engine_output() {
    local line
    while IFS= read -r line || [[ -n "$line" ]]; do
      printf '%s\n' "$line"
      printf '%s\n' "$line" >&2
    done
  }
  local out
  local time_mode="$PIPELINE_TIME_MODE"
  # Convert POSIX paths to Windows drive-qualified paths for the JVM (Git Bash on Windows)
  local jvm_in_path jvm_out_path
  jvm_in_path="$(to_jvm_path "$IN_PATH")"
  jvm_out_path="$(to_jvm_path "$OUT_PATH")"

  # Step 2 reads the payment file and step 2p the PO file from their own directories
  # (--paymentPath / --poPath, else resolved from the layout under IN_PATH).
  if [[ "$step" == "2" ]]; then
    jvm_in_path="$(to_jvm_path "$(resolve_payment_dir "$year" "$quarter_number")")"
  elif [[ "$step" == "2p" ]]; then
    jvm_in_path="$(to_jvm_path "$(resolve_po_dir "$year")")"
  fi

  # Steps 20 and 21 (GLPost / PermutationGenerator) read SortedJE files from outPath,
  # not from the raw inPath — override jvm_in_path to point at the output directory.
  if [[ "$step" == "20" || "$step" == "21" ]]; then
    jvm_in_path="$jvm_out_path"
  fi

  # Also convert any path arguments embedded in vm_arg and ref_arg
  local jvm_vm_arg="$vm_arg" jvm_ref_arg="$ref_arg"
  if command -v cygpath >/dev/null 2>&1; then
    [[ -n "$vm_arg" ]] && jvm_vm_arg=" --vendormaster $(cygpath -m "${vm_arg#* --vendormaster }")"
    [[ -n "$ref_arg" ]] && jvm_ref_arg=" --refPath $(cygpath -m "${ref_arg#* --refPath }")"
  fi

  local period_arg=" --periodGranularity $PERIOD_GRANULARITY --ilLayout $IL_LAYOUT --fusedPosting $FUSED_POSTING"
  if [[ "$step" == "2m" && -n "$MONTHLY_JOURNAL_PARTITIONS" ]]; then
    period_arg+=" --monthlyJournalPartitions $MONTHLY_JOURNAL_PARTITIONS"
  fi
  if [[ ( "$step" == "ttl" || "$step" == "2p" ) && -n "$SOURCE_UNTIL_MONTH" ]]; then
    period_arg+=" --sourceUntilMonth $SOURCE_UNTIL_MONTH"
  fi
  local jvm_identity_map=""
  local jvm_synthetic_control_input=""
  if [[ "$step" == 3 && -n "$SYNTHETIC_CONTROL_INPUT" ]]; then
    jvm_synthetic_control_input="$(to_jvm_path "$SYNTHETIC_CONTROL_INPUT")"
  fi
  local jvm_contract_inputs=""
  local jvm_remitter_inputs=""
  if [[ "$step" == "ttl" || "$step" == "2p" || "$step" == "2m" ]]; then
    period_arg+=" --identityMode $IDENTITY_MODE"
    period_arg+=" --agencyUnattributed $AGENCY_UNATTRIBUTED"
    if [[ -n "$IDENTITY_MAP" ]]; then
      jvm_identity_map="$(to_jvm_path "$IDENTITY_MAP")"
    fi
  fi
  if [[ "$IDENTITY_MODE" == opaque && ( "$step" == ttl || "$step" == 2p ) &&
        -d "$(dirname "${IN_PATH%/}")/contract_inputs" ]]; then
    jvm_contract_inputs="$(to_jvm_path "$(dirname "${IN_PATH%/}")/contract_inputs")"
  fi
  if [[ "$IDENTITY_MODE" == opaque && "$step" == ttl &&
        -f "$(dirname "${IN_PATH%/}")/REMITTER_POSTING_READY" ]]; then
    jvm_remitter_inputs="$(to_jvm_path "$(dirname "${IN_PATH%/}")/remitter_inputs")"
  fi
  if [[ "$step" == "ttl" && -n "$PARTY_INPUTS" ]]; then
    [[ "$IDENTITY_MODE" == opaque && -d "$PARTY_INPUTS" ]] || { echo "--partyInputs needs --identityMode opaque and an existing directory"; exit 1; }
    period_arg+=" --partyInputs $(to_jvm_path "$PARTY_INPUTS")"
  fi
  if [[ "$step" == "ttl" ]]; then
    period_arg+=" --type $TTL_TYPE"
    log "INPUT  step=ttl type=$TTL_TYPE vendorMaster=${vm_arg#* --vendormaster }"
  fi
  # Step 5v can merge several years' output directories in one ordered pass (CKBViews inPaths).
  local jvm_view_paths="" view_path jvm_view_path
  local -a view_paths
  if [[ "$step" == "5v" && -n "$VIEW_IN_PATHS" ]]; then
    IFS=, read -r -a view_paths <<< "$VIEW_IN_PATHS"
    for view_path in "${view_paths[@]}"; do
      if [[ ! -d "$view_path" ]]; then
        log "ERROR: missing 5v input directory: $view_path"
        exit 1
      fi
      jvm_view_path="$(to_jvm_path "$view_path")" || exit 1
      jvm_view_paths+="${jvm_view_paths:+,}$jvm_view_path"
    done
  fi

  # Launch retry (job control only): several parallel lanes share one sbt project directory, and
  # sbt's boot-server socket can be taken by another lane at the same instant. That failure happens
  # before any engine code runs, so relaunching is safe. Only that exact signature is retried; any
  # other non-zero exit (including engine rc 2) stops immediately, as before.
  local rc=0 launch_attempt=0 launch_max=6
  local run_args="--step $step --inPath $jvm_in_path --outPath $jvm_out_path --year $year --quarter $quarter$jvm_vm_arg$jvm_ref_arg$allocation_rules_arg$fx_args$period_arg"
  local -a engine_command engine_args
  if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
    read -r -a engine_args <<< "$run_args"
    [[ -z "$jvm_view_paths" ]] || engine_args+=(--inPaths "$jvm_view_paths")
    [[ -z "$jvm_identity_map" ]] || engine_args+=(--identityMap "$jvm_identity_map")
    [[ -z "$jvm_synthetic_control_input" ]] || engine_args+=(--syntheticControlInput "$jvm_synthetic_control_input")
    [[ -z "$jvm_contract_inputs" ]] || engine_args+=(--contractInputs "$jvm_contract_inputs")
    [[ -z "$jvm_remitter_inputs" ]] || engine_args+=(--remitterInputs "$jvm_remitter_inputs")
    engine_command=(java -Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m -cp "$VA_PIPELINE_CLASSPATH")
    [[ "$WINDOWS_RESOURCE_METRICS" != 1 ]] || engine_command+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
    engine_command+=(org.universalledger.foundation.va.ledger.LedgerApp "${engine_args[@]}")
  else
    [[ -z "$jvm_view_paths" ]] || run_args+=" --inPaths \"$jvm_view_paths\""
    [[ -z "$jvm_identity_map" ]] || run_args+=" --identityMap \"$jvm_identity_map\""
    [[ -z "$jvm_synthetic_control_input" ]] || run_args+=" --syntheticControlInput \"$jvm_synthetic_control_input\""
    [[ -z "$jvm_contract_inputs" ]] || run_args+=" --contractInputs \"$jvm_contract_inputs\""
    [[ -z "$jvm_remitter_inputs" ]] || run_args+=" --remitterInputs \"$jvm_remitter_inputs\""
    engine_command=(sbt -batch "run $run_args")
  fi
  while true; do
    launch_attempt=$((launch_attempt + 1))
    rc=0
    if [[ "$time_mode" == "macos" ]]; then
      out=$(cd "$SBT_PROJECT" && /usr/bin/time -l "${engine_command[@]}" \
        2>&1 | relay_engine_output) || rc=$?
    elif [[ "$time_mode" == "gnu" ]]; then
      out=$(cd "$SBT_PROJECT" && /usr/bin/time -v "${engine_command[@]}" \
        2>&1 | relay_engine_output) || rc=$?
    elif [[ "$time_mode" == "portable" ]]; then
      out=$(cd "$SBT_PROJECT" && /usr/bin/time -p "${engine_command[@]}" \
        2>&1 | relay_engine_output) || rc=$?
    else
      out=$(cd "$SBT_PROJECT" && "${engine_command[@]}" \
        2>&1 | relay_engine_output) || rc=$?
    fi
    if [[ $rc -ne 0 && $launch_attempt -lt $launch_max && "$out" == *"ServerAlreadyBootingException"* ]]; then
      log "RETRY  step=$step year=$year sbt boot-socket collision (rc=$rc); launch attempt $launch_attempt of $launch_max, retrying"
      sleep $(( 5 + RANDOM % 11 ))
      continue
    fi
    break
  done
  if [[ $rc -ne 0 ]]; then
    exit "$rc"
  fi
  # Clean up temp tee file if we used one (non-stderr path)
  local end_epoch
  end_epoch=$(date +%s)
  local elapsed=$(( end_epoch - start_epoch ))
  LAST_ELAPSED=$elapsed  # exported for TOTAL_COMPUTE_S accumulation in main loop
  # Three different measures, kept apart (see docs/MEASUREMENT_AND_LOGGING.md):
  #   LAST_PEAK_RSS_BYTES        OS maximum resident set size of the launched process tree under
  #                              /usr/bin/time. Includes sbt start-up when sbt is used.
  #   LAST_PEAK_FOOTPRINT_BYTES  macOS "peak memory footprint" from `time -l`. Empty elsewhere.
  #   LAST_JVM_HEAP_BYTES        JVM committed heap at the end of the step, as printed by the Scala
  #                              RESOURCE line (Runtime.totalMemory). Not a peak and not RSS.
  # No value is ever substituted for another: an empty field means "not measured".
  #   LAST_CPU_USER_S / LAST_CPU_SYSTEM_S / LAST_CPU_TOTAL_S
  #                              user and system CPU seconds of the launched process tree, from the same
  #                              `time` output. Unlike wall seconds they do not grow when lanes run in
  #                              parallel, so they are the comparable compute measure. Includes sbt/JVM
  #                              start-up when sbt is used. Empty when `time` gives none.
  LAST_PEAK_RSS_BYTES=""
  LAST_PEAK_FOOTPRINT_BYTES=""
  LAST_JVM_HEAP_BYTES=""
  LAST_CPU_USER_S=""
  LAST_CPU_SYSTEM_S=""
  LAST_CPU_TOTAL_S=""
  if [[ "$WINDOWS_RESOURCE_METRICS" == 1 ]]; then
    read_windows_resource "$out"
    LAST_PEAK_RSS_BYTES="$WINDOWS_PEAK_RSS"
    LAST_CPU_USER_S="$WINDOWS_CPU_USER"
    LAST_CPU_SYSTEM_S="$WINDOWS_CPU_SYSTEM"
    log "Windows process resource step=$step year=$year pid=$WINDOWS_PID"
  elif [[ "$time_mode" == "macos" ]]; then
    LAST_PEAK_RSS_BYTES=$(printf '%s\n' "$out" | awk '/maximum resident set size/ { print $1; exit }')
    LAST_PEAK_FOOTPRINT_BYTES=$(printf '%s\n' "$out" | awk '/peak memory footprint/ { print $1; exit }')
    # macOS: "   12.34 real        10.00 user         2.00 sys"
    LAST_CPU_USER_S=$(printf '%s\n' "$out" | awk '/ real .* user .* sys/ { for (i = 1; i < NF; i++) if ($(i+1) == "user") { print $i; exit } }')
    LAST_CPU_SYSTEM_S=$(printf '%s\n' "$out" | awk '/ real .* user .* sys/ { for (i = 1; i < NF; i++) if ($(i+1) == "sys") { print $i; exit } }')
  elif [[ "$time_mode" == "gnu" ]]; then
    local rss_kb
    rss_kb=$(printf '%s\n' "$out" | awk -F': ' '/Maximum resident set size/ { print $2; exit }' | awk '{print $1}')
    [[ "$rss_kb" =~ ^[0-9]+$ ]] && LAST_PEAK_RSS_BYTES=$((rss_kb * 1024))
    LAST_CPU_USER_S=$(printf '%s\n' "$out" | awk -F': ' '/User time \(seconds\)/ { print $2; exit }')
    LAST_CPU_SYSTEM_S=$(printf '%s\n' "$out" | awk -F': ' '/System time \(seconds\)/ { print $2; exit }')
  elif [[ "$time_mode" == "portable" ]]; then
    LAST_CPU_USER_S=$(printf '%s\n' "$out" | awk '$1 == "user" { print $2; exit }')
    LAST_CPU_SYSTEM_S=$(printf '%s\n' "$out" | awk '$1 == "sys" { print $2; exit }')
  fi
  [[ "$LAST_PEAK_RSS_BYTES" =~ ^[0-9]+$ ]] || LAST_PEAK_RSS_BYTES=""
  [[ "$LAST_PEAK_FOOTPRINT_BYTES" =~ ^[0-9]+$ ]] || LAST_PEAK_FOOTPRINT_BYTES=""
  [[ "$LAST_CPU_USER_S"   =~ ^[0-9]+(\.[0-9]+)?$ ]] || LAST_CPU_USER_S=""
  [[ "$LAST_CPU_SYSTEM_S" =~ ^[0-9]+(\.[0-9]+)?$ ]] || LAST_CPU_SYSTEM_S=""
  if [[ -n "$LAST_CPU_USER_S" && -n "$LAST_CPU_SYSTEM_S" ]]; then
    LAST_CPU_TOTAL_S=$(awk -v u="$LAST_CPU_USER_S" -v s="$LAST_CPU_SYSTEM_S" 'BEGIN { printf "%.6f", u + s }')
  fi
  # JVM heap: parse the Scala-emitted line (available on all platforms).
  LAST_JVM_HEAP_BYTES=$(printf '%s\n' "$out" | grep -E "RESOURCE step=${step} " | \
    sed -nE 's/.*jvm_heap_bytes=([0-9]+).*/\1/p' | tail -1)
  [[ "$LAST_JVM_HEAP_BYTES" =~ ^[0-9]+$ ]] || LAST_JVM_HEAP_BYTES=""

  local records_written
  case "$step" in
    ttl)
      # TTL: extract read/written from RESULT step=ttl structured log line; sum Q1-Q4 output files
      result_line_ttl=$(echo "$out" | grep -E "RESULT step=ttl " | tail -1 || true)
      records_read=$(printf '%s\n' "$result_line_ttl" | sed -nE 's/.*records_read=([0-9]+).*/\1/p' | tail -1)
      [[ -n "$records_read" ]] || records_read="?"
      records_written=0
      output_file_bytes=0
      input_bytes=$(printf '%s\n' "$out" | sed -nE '/RESULT step=ttl /s/.*input_bytes=([0-9]+).*/\1/p' | awk '{ n += $1 } END { printf "%.0f", n }')
      # Count rows across both monthly (SortedJEFY{yr}_{YYYY}_{MM}_exp.csv) and
      # quarterly (SortedJEFY{yr}q{n}exp.csv) output files produced by this run.
      for sje_f in "$OUT_PATH/SortedJEFY${year}_"*"_exp.csv" \
                   "$OUT_PATH/SortedJEFY${year}q"*"exp.csv" \
                   "$OUT_PATH/SortedJEFY${year}rev.csv"; do
        if [[ -f "$sje_f" ]]; then
          records_written=$((records_written + $(count_file_rows "$sje_f")))
          output_file_bytes=$((output_file_bytes + $(count_file_bytes "$sje_f")))
          output_file="$sje_f"
        fi
      done
      [[ "$records_written" == "0" ]] && records_written=$(printf '%s\n' "$result_line_ttl" | sed -nE 's/.*records_written=([0-9]+).*/\1/p' | tail -1)
      [[ -n "$records_written" ]] || records_written="?"
      ;;
    2)
      records_written=$(count_file_rows "$output_file")
      if [[ "$records_read" == "0" || "$records_read" == "?" ]]; then
        records_read=$(echo "$out" | grep -i "Records Read:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      fi
      if [[ "$records_written" == "0" || "$records_written" == "?" ]]; then
        records_written=$(echo "$out" | grep -i "Journal lines produced:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      fi
      ;;
    2p)
      if [[ -z "$MONTHLY_JOURNAL_PARTITIONS" ]]; then
        records_written=$(count_file_rows "$output_file")
      fi
      result_line_2p=$(echo "$out" | grep -E "RESULT step=2p " | tail -1 || true)
      # records_read is the engine's logical PO record count (physical lines can span several lines).
      engine_2p_read=$(printf '%s\n' "$result_line_2p" | sed -nE 's/.*records_read=([0-9]+).*/\1/p' | tail -1)
      [[ -z "$engine_2p_read" ]] || records_read="$engine_2p_read"
      [[ -n "$records_read" ]] || records_read="?"
      if [[ -z "$records_written" || "$records_written" == "?" || "$records_written" == "0" ]]; then
        records_written=$(printf '%s\n' "$result_line_2p" | sed -nE 's/.*records_written=([0-9]+).*/\1/p' | tail -1)
        [[ -n "$records_written" ]] || records_written="?"
      fi
      ;;
    2m)
      result_line_2m=$(echo "$out" | grep -E "RESULT step=2m " | tail -1 || true)
      records_read=$(printf '%s\n' "$result_line_2m" | sed -nE 's/.*records_read=([0-9]+).*/\1/p')
      records_written=$(printf '%s\n' "$result_line_2m" | sed -nE 's/.*records_written=([0-9]+).*/\1/p')
      records_read="${records_read:-?}"; records_written="${records_written:-?}"
      ;;
    3)
      result_line_3=$(printf '%s\n' "$out" | sed -n '/^RESULT step=3 /p' | tail -1)
      records_read=$(printf '%s\n' "$result_line_3" | sed -nE 's/.*records_read=([0-9]+).*/\1/p')
      records_written=$(printf '%s\n' "$result_line_3" | sed -nE 's/.*records_written=([0-9]+).*/\1/p')
      [[ -n "$records_read" ]] || records_read=$(echo "$out" | grep -i "Journal Records Read:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      [[ -n "$records_written" ]] || records_written=$(echo "$out" | grep -i "Ledger Records Written:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      ;;
    5v)
      # Step 5v writes five view files (A, B, C, D and the events view E); capture per-view row counts
      result_line_5v=$(echo "$out" | grep -E "RESULT step=5v " | tail -1 || true)
      records_read=$(printf '%s\n' "$result_line_5v" | sed -nE 's/.*records_read=([0-9]+).*/\1/p' | tail -1)
      [[ -n "$records_read" ]] || records_read="?"
      # Represent total view rows written as sum of all view file counts
      view_a=$(count_data_rows "$OUT_PATH/view_monthly_order_volume.csv")
      view_b=$(count_data_rows "$OUT_PATH/view_vendor_year_survival.csv")
      view_c=$(count_data_rows "$OUT_PATH/view_agency_year_commodity_mix.csv")
      view_d=$(count_data_rows "$OUT_PATH/view_agency_year_payment_totals.csv")
      view_e=$(count_data_rows "$OUT_PATH/view_vendor_year_events.csv")
      records_written=$(( view_a + view_b + view_c + view_d + view_e ))
      ;;
    20)
      # GLPost: extract records_read and records_written from RESULT line
      result_line_20=$(echo "$out" | grep -E "RESULT step=20 " | tail -1 || true)
      records_read=$(printf '%s\n' "$result_line_20" | sed -nE 's/.*records_read=([0-9]+).*/\1/p')
      records_written=$(printf '%s\n' "$result_line_20" | sed -nE 's/.*records_written=([0-9]+).*/\1/p')
      records_read="${records_read:-?}"; records_written="${records_written:-?}"
      ;;
    21)
      # PermutationGenerator: extract records_read and records_written from RESULT line
      result_line_21=$(echo "$out" | grep -E "RESULT step=21 " | tail -1 || true)
      records_read=$(printf '%s\n' "$result_line_21" | sed -nE 's/.*records_read=([0-9]+).*/\1/p')
      records_written=$(printf '%s\n' "$result_line_21" | sed -nE 's/.*records_written=([0-9]+).*/\1/p')
      records_read="${records_read:-?}"; records_written="${records_written:-?}"
      ;;
    6)
      records_written=$(count_data_rows "$output_file")
      if [[ "$records_written" == "0" || "$records_written" == "?" ]]; then
        records_written=$(echo "$out" | grep -i "Allocation SJEs written:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      fi
      ;;
    12)
      records_written=$(count_file_rows "$output_file")
      ;;
    *)
      records_read=$(echo "$out" | grep -i "Records Read:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      records_written=$(echo "$out" | grep -i "Records Written:" | tail -1 | grep -oE '[0-9]+' | tail -1 || echo "?")
      ;;
  esac
  if [[ "$step" == "2m" && -n "$MONTHLY_JOURNAL_PARTITIONS" ]]; then
    output_file_bytes=$(printf '%s\n' "$result_line_2m" | sed -nE 's/.*output_bytes=([0-9]+).*/\1/p')
  elif [[ "$step" != "ttl" ]]; then
    output_file_bytes=$(count_file_bytes "$output_file")
  fi

  local out_bytes
  out_bytes=$(directory_bytes "$OUT_PATH")

  # Structured result line — readable by agents and humans
  local result_line="RESULT step=$step year=$year quarter=$quarter elapsed_s=$elapsed rc=$rc records_read=$records_read records_written=$records_written input_bytes=$input_bytes output_bytes=$output_file_bytes outPath_bytes=$out_bytes"
  if [[ "$step" == 3 && "$IL_LAYOUT" == expanded ]]; then
    local ipid_bounds
    ipid_bounds=$(printf '%s\n' "$result_line_3" | sed -nE 's/.* (first_ipid=[^ ]* last_ipid=[^ ]*).*/\1/p')
    result_line+=" $ipid_bounds"
  fi
  if [[ "$step" == "2p" ]]; then
    for field in records_accepted skipped_quarantine reader_rejects backdated_moved physical_lines; do
      local value
      value=$(printf '%s\n' "$result_line_2p" | sed -nE "s/.*(^| )${field}=([^ ]+).*/\\2/p" | tail -1)
      [[ -z "$value" ]] || result_line+=" $field=$value"
    done
  fi
  if [[ "$step" == "12" ]]; then
    local engine_result
    engine_result=$(printf '%s\n' "$out" | grep -E 'RESULT step=12 ' | tail -1 || true)
    for field in generated_groups balanced_groups unbalanced_groups amount_delta adjustment_total spills rule_set_id rule_version; do
      local value
      value=$(printf '%s\n' "$engine_result" | sed -nE "s/.*(^| )${field}=([^ ]+).*/\\2/p" | tail -1)
      [[ -z "$value" ]] || result_line+=" $field=$value"
    done
  fi
  log "$result_line"
  log "RESOURCE step=$step year=$year peak_rss_bytes=${LAST_PEAK_RSS_BYTES:-} peak_memory_footprint_bytes=${LAST_PEAK_FOOTPRINT_BYTES:-} jvm_heap_bytes=${LAST_JVM_HEAP_BYTES:-} cpu_user_seconds=${LAST_CPU_USER_S:-} cpu_system_seconds=${LAST_CPU_SYSTEM_S:-} cpu_total_seconds=${LAST_CPU_TOTAL_S:-}"

  if [[ $rc -ne 0 ]]; then
    log "ERROR  step=$step year=$year exited with code $rc — pipeline halted"
    exit $rc
  fi
}

# ── cost surface helpers ──────────────────────────────────────────────────────

# Count enabled=Y rows in ViewSpec.csv (AHI metric — reconciliation obligation count).
# Skips comment lines and the header; counts only rows where the 'enabled' column = Y.
count_enabled_views() {
  local viewspec="$1"
  if [[ ! -f "$viewspec" ]]; then
    echo "0"
    return
  fi
  # Column index of 'enabled' (1-based) from the header row
  local col_idx
  col_idx=$(grep -v '^#' "$viewspec" | head -1 | tr ',' '\n' | grep -n '^enabled$' | cut -d: -f1)
  if [[ -z "$col_idx" ]]; then
    echo "0"
    return
  fi
  grep -v '^#' "$viewspec" | tail -n +2 | awk -F',' -v col="$col_idx" '$col == "Y"' | wc -l | tr -d ' '
}

# Initialise cost_surface.csv header if file does not exist.
init_cost_surface() {
  local f="$1"
  if [[ ! -f "$f" ]]; then
    echo "\"run_id\",\"run_timestamp\",\"curve\",\"config_description\",\"years\",\"steps\",total_compute_s,total_storage_bytes,master_file_count,total_cost_proxy,\"capability_layer\",\"period_granularity\",\"materialization_scope\",ledger_row_count,ldgr_file_bytes,view_file_bytes,permutation_rows,permutation_capacity" > "$f"
  fi
}

# Append one row to cost_surface.csv.
# Args: f run_id ts curve cfg years steps compute_s storage_bytes master_count
#       capability_layer period_granularity materialization_scope
#       ledger_row_count ldgr_file_bytes view_file_bytes permutation_rows permutation_capacity
record_cost_point() {
  local f="$1" run_id="$2" ts="$3" curve="$4" cfg="$5" years="$6" steps="$7"
  local compute_s="$8" storage_bytes="$9" master_count="${10}"
  local capability_layer="${11:-}" period_granularity="${12:-}" materialization_scope="${13:-}"
  local ledger_row_count="${14:-}" ldgr_file_bytes="${15:-}" view_file_bytes="${16:-}" permutation_rows="${17:-}"
  local permutation_capacity="${18:-}"
  # total_cost_proxy: compute(s) + storage(MB) + master_files × 10
  local proxy
  if [[ "$storage_bytes" =~ ^[0-9]+$ ]]; then
    proxy=$(awk -v c="$compute_s" -v s="$storage_bytes" -v m="$master_count" \
      'BEGIN { printf "%.2f", c + (s/1000000) + (m*10) }')
  else
    proxy="?"
  fi
  # Quote fields that may contain spaces or commas
  echo "\"${run_id}\",\"${ts}\",\"${curve}\",\"${cfg}\",\"${years}\",\"${steps}\",${compute_s},${storage_bytes},${master_count},${proxy},\"${capability_layer}\",\"${period_granularity}\",\"${materialization_scope}\",${ledger_row_count:-0},${ldgr_file_bytes:-0},${view_file_bytes:-0},${permutation_rows:-0},${permutation_capacity:-0}" >> "$f"
}

# ── main loop ─────────────────────────────────────────────────────────────────
trap 'rc=$?; if [[ $rc -eq 0 ]]; then commit_attempt "$COMMITTED_OUT_PATH" "$ATTEMPT_OUT_PATH" || { cleanup_failed_attempt; exit 1; }; else cleanup_failed_attempt; fi' EXIT
mkdir -p "$ATTEMPT_ROOT" "$OUT_PATH"
# --seedFromCommitted: continue a year whose earlier steps are already committed (e.g. 3,20,21 after
# ttl,2p,2m). Large data files are hard-linked (same filesystem, no copy, never modified in place);
# log, cost surface and evidence directories are copied so this run appends to them.
if [[ "$SEED_FROM_COMMITTED" == "Y" ]]; then
  if [[ ! -d "$COMMITTED_OUT_PATH" ]]; then
    echo "ERROR: --seedFromCommitted but nothing committed at $COMMITTED_OUT_PATH" >&2
    exit 1
  fi
  if [[ "$IL_LAYOUT" == expanded &&
        ( ! -f "$COMMITTED_OUT_PATH/journal_layout.txt" ||
          "$(cat "$COMMITTED_OUT_PATH/journal_layout.txt")" != expanded ) ]]; then
    echo "ERROR: expanded posting requires a committed expanded journal" >&2
    exit 1
  fi
  for seed_item in "${COMMITTED_OUT_PATH%/}"/*; do
    seed_name="$(basename "$seed_item")"
    if [[ -d "$seed_item" ]]; then
      cp -R "$seed_item" "$OUT_PATH/$seed_name"
    elif [[ "$seed_name" == "cost_surface.csv" || "$seed_name" == "pipeline_results.log" ]]; then
      cp "$seed_item" "$OUT_PATH/$seed_name"
    else
      ln "$seed_item" "$OUT_PATH/$seed_name" 2>/dev/null || cp "$seed_item" "$OUT_PATH/$seed_name"
    fi
  done
fi
for year in ${YEARS//,/ }; do
  if [[ -f "$COMMITTED_OUT_PATH/LDGR20${year}.csv" ]]; then
    cp "$COMMITTED_OUT_PATH/LDGR20${year}.csv" "$OUT_PATH/LDGR20${year}.csv"
  fi
  if [[ -f "$IN_PATH/LDGR20${year}_OPENING.csv" ]]; then
    cp "$IN_PATH/LDGR20${year}_OPENING.csv" "$OUT_PATH/LDGR20${year}_OPENING.csv"
    if [[ ! -f "$OUT_PATH/LDGR20${year}.csv" ]]; then
      cp "$OUT_PATH/LDGR20${year}_OPENING.csv" "$OUT_PATH/LDGR20${year}.csv"
    fi
  elif [[ ",$STEPS," == *,12,* && -f "$OUT_PATH/LDGR20${year}.csv" ]]; then
    cp "$OUT_PATH/LDGR20${year}.csv" "$OUT_PATH/LDGR20${year}_OPENING.csv"
  fi
done
if [[ "$IL_LAYOUT" == expanded && "$STEPS" == ttl,2p,2m ]]; then
  printf '%s\n' expanded > "$OUT_PATH/journal_layout.txt"
fi
init_cost_surface "$COST_SURFACE"
RUN_TS=$(date '+%Y-%m-%d %H:%M:%S')
PIPELINE_TIME_MODE=""
if [[ "$(uname -s 2>/dev/null)" == "Darwin" && -x /usr/bin/time ]]; then
  if /usr/bin/time -l /usr/bin/true >/dev/null 2>&1; then
    PIPELINE_TIME_MODE="macos"
  elif /usr/bin/time -p /usr/bin/true >/dev/null 2>&1; then
    PIPELINE_TIME_MODE="portable"
  fi
elif /usr/bin/time --version >/dev/null 2>&1; then
  PIPELINE_TIME_MODE="gnu"
fi
RUN_START_EPOCH=$(date +%s)
TOTAL_COMPUTE_S=0

log "======================================================================"
log "Universal Ledger Pipeline Run  [$RUN_ID]"
log "  curve              = $CURVE"
log "  config             = $CONFIG_DESC"
log "  profile            = $WORKLOAD_PROFILE"
log "  materialization    = $MATERIALIZATION_PROFILE"
log "  period_granularity = $PERIOD_GRANULARITY"
if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
  log "  engine_launch      = compiled-java (-Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m)"
else
  log "  engine_launch      = sbt"
fi
log "  inPath  = $IN_PATH"
log "  outPath = $OUT_PATH"
log "  years   = $YEARS"
log "  steps   = $STEPS"
log "  resource_timing = ${PIPELINE_TIME_MODE:-unavailable}"
log "  identity_mode   = $IDENTITY_MODE"
log "  il_layout       = $IL_LAYOUT"
log "  agency_unattributed = $AGENCY_UNATTRIBUTED"
[[ -z "$IDENTITY_MAP" ]] || log "  identity_map    = $IDENTITY_MAP"
log "  logFile = $LOG_FILE"
log "======================================================================"

IFS=',' read -ra YEAR_LIST <<< "$YEARS"
IFS=',' read -ra STEP_LIST <<< "$STEPS"

for year in "${YEAR_LIST[@]}"; do
  if [[ "$IDENTITY_MODE" == opaque && "$STEPS" == ttl,2p,2m* ]]; then
    short_year="${year: -2}"
    for existing in "$OUT_PATH/SortedJEFY${short_year}"*.csv \
                    "$OUT_PATH/IdentityCrosswalkFY20${short_year}"*.csv \
                    "$OUT_PATH/VendorMasterFY20${short_year}.csv" \
                    "$OUT_PATH/LDGR20${short_year}.csv" "$OUT_PATH/GL20${short_year}.csv"; do
      [[ ! -e "$existing" ]] || { log "ERROR: opaque chain requires fresh fiscal-year outputs ($existing exists)"; exit 1; }
    done
  fi
  log "------  Year $year  -------------------------------------------------------"
  for step in "${STEP_LIST[@]}"; do
    run_step "$step" "$year"
    # Accumulate compute time — run_step sets last elapsed in LAST_ELAPSED
    TOTAL_COMPUTE_S=$(( TOTAL_COMPUTE_S + ${LAST_ELAPSED:-0} ))
  done
done

# Allocation output becomes the next period's divisor side input before evidence is flushed.
if [[ ",$STEPS," == *,6,* ]]; then
  for year in "${YEAR_LIST[@]}"; do
    short_year="${year: -2}"
    next_year=$(printf "%02d" $((10#$short_year + 1)))
    ledger_after_allocation="$OUT_PATH/LDGR20${short_year}.csv"
    if [[ -f "$ledger_after_allocation" ]]; then
      bash "$SCRIPT_DIR/generate_allocation_divisors.sh" \
        --source-kind ledger \
        --input "$ledger_after_allocation" \
        --output "$OUT_PATH/AllocationDivisors_FY${short_year}_after_allocation.csv" \
        --divisor-period "FY${short_year}Q1" \
        --source-period "FY${next_year}Q1" \
        --source-partition-id "LDGR20${short_year}_after_allocation"
    fi
  done
fi

# ── post-run metrics ──────────────────────────────────────────────────────────
FINAL_STORAGE_BYTES="?"
if [[ -d "$OUT_PATH" ]]; then
  FINAL_STORAGE_BYTES=$(directory_bytes "$OUT_PATH")
fi

MASTER_FILE_COUNT=$(count_enabled_views "$VIEWSPEC")

# ── three-axis cost surface columns ──────────────────────────────────────────
# Axis 1 — capability_layer: map CURVE to CCP label; fall back to CURVE itself.
case "$CURVE" in
  CCP1) CAPABILITY_LAYER="CCP1" ;;
  CCP2) CAPABILITY_LAYER="CCP2" ;;
  CCP3) CAPABILITY_LAYER="CCP3" ;;
  CCP4) CAPABILITY_LAYER="CCP4" ;;
  CCP5) CAPABILITY_LAYER="CCP5" ;;
  *)    CAPABILITY_LAYER="$CURVE" ;;
esac

# Axis 2 — period_granularity: use the CLI value (default: annual).
COST_PERIOD_GRANULARITY="$PERIOD_GRANULARITY"

# Axis 3 — materialization_scope: derive from MATERIALIZATION_PROFILE or CONFIG_DESC.
COST_MATERIALIZATION="${MATERIALIZATION_PROFILE:-movement-only}"

# Per-output file metrics (0 if the step did not run or the file is absent).
LDGR_ROW_COUNT=0
LDGR_FILE_BYTES=0
VIEW_FILE_BYTES=0
PERMUTATION_ROWS=0       # sum over GL keys of distinct vendors (continuity with the pre-2026-11-11 row count)
PERMUTATION_CAPACITY=0   # sum over GL keys of the product of per-dimension distinct counts
for year in ${YEARS//,/ }; do
  ldgr_file="$OUT_PATH/LDGR20${year}.csv"
  if [[ -f "$ldgr_file" ]]; then
    LDGR_ROW_COUNT=$(( LDGR_ROW_COUNT + $(count_data_rows "$ldgr_file") ))
    LDGR_FILE_BYTES=$(( LDGR_FILE_BYTES + $(count_file_bytes "$ldgr_file") ))
  fi
done
# Permutation totals exceed 64-bit integers.  Step 21 writes one PERM_SUMMARY20YY.csv per year and
# Scala step 21s sums them (BigInt); this shell only forwards the RESULT line it prints.
if [[ ",$STEPS," == *",21,"* ]]; then
  # Same boot-socket retry as the engine launches (sbt start-up only, before any engine code runs).
  # Before 2026-11-11 this call had no retry and discarded its output on failure, which left FY03's
  # permutation_rows/capacity at 0 in the 2026-11-10 baseline cost surface. A failure is now logged
  # with its reason; it stays non-fatal, as before.
  perm_summary_attempt=0; perm_summary_max=6
  if [[ -n "${VA_PIPELINE_CLASSPATH:-}" ]]; then
    perm_summary_command=(java -Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m -cp "$VA_PIPELINE_CLASSPATH")
    [[ "$WINDOWS_RESOURCE_METRICS" != 1 ]] || perm_summary_command+=(org.universalledger.foundation.va.ledger.WindowsMeasuredProcess)
    perm_summary_command+=(org.universalledger.foundation.va.ledger.LedgerApp --step 21s --outPath "$(to_jvm_path "$OUT_PATH")" --years "$YEARS")
  else
    perm_summary_command=(sbt -batch "run --step 21s --outPath $(to_jvm_path "$OUT_PATH") --years $YEARS")
  fi
  perm_summary_start=$(date +%s)
  while true; do
    perm_summary_attempt=$((perm_summary_attempt + 1)); perm_summary_rc=0
    perm_summary_out=$(cd "$SBT_PROJECT" && "${perm_summary_command[@]}" 2>&1) || perm_summary_rc=$?
    if [[ $perm_summary_rc -ne 0 && $perm_summary_attempt -lt $perm_summary_max && "$perm_summary_out" == *"ServerAlreadyBootingException"* ]]; then
      log "RETRY  step=21s years=$YEARS sbt boot-socket collision (rc=$perm_summary_rc); launch attempt $perm_summary_attempt of $perm_summary_max, retrying"
      sleep $(( 5 + RANDOM % 11 ))
      continue
    fi
    break
  done
  if [[ "$WINDOWS_RESOURCE_METRICS" == 1 && "$perm_summary_rc" != 0 ]]; then
    log "ERROR step=21s years=$YEARS failed (rc=$perm_summary_rc): $perm_summary_out"
    exit "$perm_summary_rc"
  fi
  if [[ "$WINDOWS_RESOURCE_METRICS" == 1 && "$perm_summary_rc" == 0 ]]; then
    read_windows_resource "$perm_summary_out"
    perm_summary_cpu_total="$(awk -v u="$WINDOWS_CPU_USER" -v s="$WINDOWS_CPU_SYSTEM" 'BEGIN { printf "%.6f", u + s }')"
    log "RESOURCE step=21s years=$YEARS elapsed_s=$(( $(date +%s) - perm_summary_start )) pid=$WINDOWS_PID peak_rss_bytes=$WINDOWS_PEAK_RSS cpu_user_seconds=$WINDOWS_CPU_USER cpu_system_seconds=$WINDOWS_CPU_SYSTEM cpu_total_seconds=$perm_summary_cpu_total"
  fi
  perm_summary_line=$(printf '%s\n' "$perm_summary_out" | grep -E "RESULT step=21s " | tail -1 || true)
  if [[ -z "$perm_summary_line" ]]; then
    log "WARNING step=21s years=$YEARS produced no RESULT line (rc=$perm_summary_rc, attempts=$perm_summary_attempt); permutation_rows and permutation_capacity stay 0 in cost_surface. Last output:"
    printf '%s\n' "$perm_summary_out" | tail -8 | while IFS= read -r l; do log "  21s> $l"; done
    [[ "$WINDOWS_RESOURCE_METRICS" != 1 ]] || exit 1
  fi
  perm_rows=$(printf '%s\n' "$perm_summary_line" | sed -nE 's/.*vendor_rows=([0-9]+).*/\1/p')
  perm_cap=$(printf '%s\n' "$perm_summary_line" | sed -nE 's/.* capacity=([0-9]+).*/\1/p')
  [[ -n "$perm_rows" ]] && PERMUTATION_ROWS="$perm_rows"
  [[ -n "$perm_cap"  ]] && PERMUTATION_CAPACITY="$perm_cap"
  log "$perm_summary_line"
fi
for vf in "$OUT_PATH"/view_*.csv; do
  [[ -f "$vf" ]] && VIEW_FILE_BYTES=$(( VIEW_FILE_BYTES + $(count_file_bytes "$vf") ))
done

log "======================================================================"
log "Pipeline complete.  [$RUN_ID]"
log "  total_compute_s     = $TOTAL_COMPUTE_S"
log "  total_storage_bytes = $FINAL_STORAGE_BYTES"
log "  master_file_count   = $MASTER_FILE_COUNT  (enabled=Y rows in ViewSpec.csv)"
log "  capability_layer    = $CAPABILITY_LAYER"
log "  period_granularity  = $COST_PERIOD_GRANULARITY"
log "  materialization     = $COST_MATERIALIZATION"
log "  ldgr_row_count      = $LDGR_ROW_COUNT"
log "  ldgr_file_bytes     = $LDGR_FILE_BYTES"
log "  view_file_bytes     = $VIEW_FILE_BYTES"
log "  permutation_rows    = $PERMUTATION_ROWS"
log "  permutation_capacity = $PERMUTATION_CAPACITY"
log "  cost_surface        = $COST_SURFACE"
log "======================================================================"

record_cost_point "$COST_SURFACE" "$RUN_ID" "$RUN_TS" "$CURVE" "$CONFIG_DESC" \
  "$YEARS" "$STEPS" "$TOTAL_COMPUTE_S" "$FINAL_STORAGE_BYTES" "$MASTER_FILE_COUNT" \
  "$CAPABILITY_LAYER" "$COST_PERIOD_GRANULARITY" "$COST_MATERIALIZATION" \
  "$LDGR_ROW_COUNT" "$LDGR_FILE_BYTES" "$VIEW_FILE_BYTES" "$PERMUTATION_ROWS" "$PERMUTATION_CAPACITY"

log "Cost point recorded → $COST_SURFACE"

if [[ "$SKIP_EVIDENCE" == "Y" ]]; then
  # Exploration only (scripts/explore_run.sh). The run writes no metrics/ or interpretation/ and the
  # reconciliation-control check below is not made. The result is not evidence and not a cost-curve point.
  log "SKIP evidence tail (--skipEvidence): write_canonical_evidence.sh, interpret_run.sh and the reconciliation-control check were NOT run. EXPLORATORY output."
  exit 0
fi

RUN_END_EPOCH=$(date +%s)
bash "$SCRIPT_DIR/write_canonical_evidence.sh" \
  --run-id "$RUN_ID" \
  --run-timestamp "$RUN_TS" \
  --in-path "$IN_PATH" \
  --out-path "$OUT_PATH" \
  --years "$YEARS" \
  --steps "$STEPS" \
  --curve "$CURVE" \
  --config "$CONFIG_DESC" \
  --start-epoch "$RUN_START_EPOCH" \
  --end-epoch "$RUN_END_EPOCH" \
  --compute-seconds "$TOTAL_COMPUTE_S" \
  --log-file "$LOG_FILE" \
  --workload-profile "$WORKLOAD_PROFILE" \
  --materialization-profile "$MATERIALIZATION_PROFILE" \
  --period-granularity "$COST_PERIOD_GRANULARITY" \
  --il-layout "$IL_LAYOUT" \
  --ldgr-row-count "$LDGR_ROW_COUNT" \
  --ldgr-file-bytes "$LDGR_FILE_BYTES" \
  --view-file-bytes "$VIEW_FILE_BYTES" \
  --permutation-rows "$PERMUTATION_ROWS" \
  --permutation-capacity "$PERMUTATION_CAPACITY"

bash "$SCRIPT_DIR/interpret_run.sh" \
  "${OUT_PATH%/}/metrics" \
  "${OUT_PATH%/}/interpretation"

# Fail fast if any reconciliation control failed
if [[ -f "${OUT_PATH%/}/metrics/reconciliation_results.csv" ]]; then
  failed_controls=$(awk -F',' 'NR > 1 { gsub(/"/, "", $9); if ($9 == "FAIL") { printf "  check_id=%s partition=%s delta=%s (expected %s, actual %s)\n", $2, $4, $7, $5, $6 } }' "${OUT_PATH%/}/metrics/reconciliation_results.csv")
  if [[ -n "$failed_controls" ]]; then
    log "ERROR: One or more reconciliation controls failed:"
    printf "%s\n" "$failed_controls" >&2
    exit 1
  fi
fi
