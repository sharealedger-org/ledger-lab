#!/usr/bin/env bash
# =============================================================================
#  run_unattended.sh — one-command run driver (Bash: ordered job control, receipts, exit codes only)
#
#  Contract: docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md.  Plan: docs/UNATTENDED_FULL_RUN_PLAN_20261215.md.
#  No financial logic here.  Every financial step is a compiled Scala process started by the existing scripts:
#    prep     run_pipeline.sh --steps ttl,2p,2m --monthlyJournalPartitions N     (per fiscal year, `lanes` wide)
#    post     run_monthly_segment_posting.sh                                     (per IPID range, `lanes` wide)
#    extract  run_monthly_cutoff_reporting.sh (VA_REPORTING_PHASE=extract) -> run_reporting.sh --phase extract   (per IPID partition 5v extract)
#    report   run_monthly_cutoff_reporting.sh (VA_REPORTING_PHASE=reduce)  -> run_reporting.sh --phase reduce    (eight 5w view reduces alongside 5r)
#
#  Usage:
#    bash scripts/run_unattended.sh --profile FILE --dataRoot DIR --workRoot NEW_DIR
#                                   --identityMap FILE --receipt FILE --rangeRefs FILE
#  Profile (key=value, see the contract §4): name, years, ranges, lanes, viewPartialKeys, minFreeGiB, ttlType, heapMiB, minStartGiB.
#  Enrichment (contract §8): enrich=true, optional enrichSeed, vendorMaster.  Then dataRoot is the ORIGINAL Virginia root (VARawFiles,
#  aRef*.txt), --receipt and --rangeRefs are not used, and each year runs stage enrich-<yy> (generate then verify) before prep-<yy>.
#  Command-line values for dataRoot and workRoot override the profile.
#
#  Relaunch (contract §9): bash scripts/run_unattended.sh <same arguments> --workRoot EXISTING_DIR --relaunch sje|post|extract|report
#                                                          [--only 03,04 (sje only)] [--fresh true]
#    The named stage and every later stage run again; earlier stages must be COMPLETE.  Committed units are kept: a fiscal year with
#    COMPLETE receipts (sje), an IPID range with posted_months.csv (post), a partition with EXTRACT_COMPLETE (extract).  report always
#    reruns its reduces over the committed extracts.  --fresh true restarts the named stage's own units; --only limits sje to the
#    listed years and redoes them even when COMPLETE.  When any upstream unit is redone, every later stage restarts from empty.
#    Old receipts, logs and fail markers are renamed *.prior_<epoch>, never deleted.  A new launch_receipt.txt records the relaunch.
#    A relaunch adds no pass: it reads only committed outputs, and keeps the run's admission directory so its events stay on record.
#
#  Stage receipts: workRoot/stages/<id>/{STARTED,COMPLETE,FAILED}.  workRoot/RUN_STATUS is one line.
#  workRoot/RUN_COMPLETE is written last, only when every stage has COMPLETE and none has FAILED.
#  Exports VA_RUN_ROOT=workRoot for the dashboards (docs/CORPUS_DASHBOARD.md).
#  Stop rule: the first failing stage writes FAILED and fail/<id>.fail; no new stage starts; running jobs finish.
# =============================================================================
set -u
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"

profile=""; data_root=""; work_root=""; identity=""; receipt=""; range_refs=""; relaunch=""; only=""; fresh=false
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in
    --profile) profile="$2" ;;
    --dataRoot) data_root="$2" ;;
    --workRoot) work_root="$2" ;;
    --identityMap) identity="$2" ;;
    --receipt) receipt="$2" ;;
    --rangeRefs) range_refs="$2" ;;
    --relaunch) relaunch="$2" ;;
    --only) only="$2" ;;
    --fresh) fresh="$2" ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
  shift 2
done
die() { echo "run_unattended: $*" >&2; exit 2; }
[[ -n "$profile" && -f "$profile" ]] || die "--profile FILE is required"

# ── profile: key=value lines, no logic ───────────────────────────────────────
# bash 3.2 (macOS) has no associative arrays: keep the validated profile text and look keys up with awk.
prof_text=""
while IFS= read -r line || [[ -n "$line" ]]; do
  [[ -z "$line" || "$line" == \#* ]] && continue
  [[ "$line" =~ ^[A-Za-z][A-Za-z0-9]*=.*$ ]] || die "bad profile line: $line"
  prof_text+="$line"$'\n'
done < "$profile"
pget() { printf '%s' "$prof_text" | awk -F= -v k="$1" '$1==k {n++; v=substr($0, length(k)+2)} END {if (n==1) print v; else if (n>1) exit 3}'; }
for key in name years ranges lanes viewPartialKeys minFreeGiB; do
  [[ -n "$(pget "$key")" ]] || die "profile is missing '$key'"
done
data_root="${data_root:-$(pget dataRoot)}"; work_root="${work_root:-$(pget workRoot)}"
ranges="$(pget ranges)"; lanes="$(pget lanes)"; partial_keys="$(pget viewPartialKeys)"; min_free="$(pget minFreeGiB)"
heap_mib="$(pget heapMiB)"; heap_mib="${heap_mib:-1024}"
min_start="$(pget minStartGiB)"; min_start="${min_start:-$min_free}"
ttl_type="$(pget ttlType)"; ttl_type="${ttl_type:-B}"; profile_name="$(pget name)"; years="$(pget years)"
[[ "$ranges" =~ ^[1-9][0-9]?$ && "$ranges" -le 64 ]] || die "ranges must be 1..64"
[[ "$lanes" =~ ^[1-9][0-9]?$ && "$lanes" -le 16 ]] || die "lanes must be 1..16"
[[ "$partial_keys" =~ ^[1-9][0-9]{0,8}$ ]] || die "viewPartialKeys must be 1..999999999"
[[ "$heap_mib" =~ ^[1-9][0-9]{2,5}$ ]] || die "heapMiB must be an integer of at least 100"
export VA_JAVA_XMX_MIB="$heap_mib"
[[ "$min_free" =~ ^[0-9]{1,5}$ && "$min_start" =~ ^[0-9]{1,5}$ ]] || die "minFreeGiB and minStartGiB must be non-negative integers"
[[ "$ttl_type" =~ ^[ERB]$ ]] || die "ttlType must be E, R or B"
[[ "$data_root" == /* && -d "$data_root" ]] || die "dataRoot must be an existing absolute directory"
[[ "$work_root" == /* ]] || die "workRoot must be an absolute path"
[[ "$relaunch" == "" || "$relaunch" == sje || "$relaunch" == post || "$relaunch" == extract || "$relaunch" == report ]] || die "--relaunch must be sje, post, extract or report"
[[ "$fresh" == true || "$fresh" == false ]] || die "--fresh must be true or false"
[[ -z "$relaunch" && ( -n "$only" || "$fresh" == true ) ]] && die "--only and --fresh are relaunch options"
[[ -z "$only" || "$relaunch" == sje ]] || die "--only applies to --relaunch sje"
if [[ -n "$relaunch" ]]; then
  [[ -d "$work_root/stages" && -s "$work_root/launch_receipt.txt" ]] || die "--relaunch needs an existing run: $work_root"
else
  [[ ! -e "$work_root" ]] || die "workRoot exists; choose a new path: $work_root"
fi
enrich="$(pget enrich)"; enrich="${enrich:-false}"; enrich_seed="$(pget enrichSeed)"; enrich_seed="${enrich_seed:-enrich-virginia-v1}"
vendor_master="$(pget vendorMaster)"
[[ "$enrich" == true || "$enrich" == false ]] || die "enrich must be true or false"
[[ "$enrich_seed" =~ ^[A-Za-z0-9._-]{1,64}$ ]] || die "enrichSeed must be 1..64 of A-Za-z0-9._-"
if [[ "$enrich" == true ]]; then
  [[ "$identity" == /* && -s "$identity" ]] || die "absolute non-empty --identityMap is required"
  [[ -n "$vendor_master" ]] || vendor_master="$data_root/VendorMaster.csv"
  [[ "$vendor_master" == /* ]] || die "vendorMaster must be an absolute path"
else
  for f in "$identity" "$receipt" "$range_refs"; do [[ "$f" == /* && -s "$f" ]] || die "absolute non-empty --identityMap, --receipt and --rangeRefs are required"; done
  vendor_master="$data_root/VendorMaster.csv"
fi
IFS=, read -ra year_list <<< "$years"
(( ${#year_list[@]} >= 1 )) || die "years is empty"
prev=""
for y in "${year_list[@]}"; do
  [[ "$y" =~ ^[0-9]{2}$ ]] || die "years must be two-digit fiscal years"
  [[ -z "$prev" || $((10#$y)) -eq $((10#$prev + 1)) ]] || die "years must be contiguous and ascending"
  prev="$y"
done
first=$((2000 + 10#${year_list[0]})); last=$((2000 + 10#${year_list[${#year_list[@]}-1]}))
if [[ -n "$only" ]]; then
  IFS=, read -ra only_list <<< "$only"
  for y in "${only_list[@]}"; do [[ ",$years," == *",$y,"* ]] || die "--only year $y is not in the profile years"; done
fi

mkdir -p "$work_root"/{stages,fail,logs,prep,post,report,enriched} || die "cannot create workRoot"
work_root="$(cd "$work_root" && pwd -P)"
export VA_RUN_ROOT="$work_root"
if [[ -n "$relaunch" && -s "$work_root/RUN_PID" ]] && kill -0 "$(cat "$work_root/RUN_PID")" 2>/dev/null; then
  die "the run is live (RUN_PID $(cat "$work_root/RUN_PID")); stop it before a relaunch"
fi
if [[ -n "$relaunch" ]] && pgrep -f "java .*$work_root" >/dev/null 2>&1; then die "Java processes of this run are still alive; stop them first"; fi
printf '%s\n' "$$" > "$work_root/RUN_PID"
trap 'rm -f "$work_root/RUN_PID"' EXIT
status_line() { local t="$work_root/RUN_STATUS.tmp.$$"; printf '%s\n' "$1" > "$t" && mv "$t" "$work_root/RUN_STATUS"; }
now() { date +%s; }
stamp() { printf '%s,%s\n' "$(now)" "$(date '+%F %T')"; }
any_failure() { compgen -G "$work_root/fail/*.fail" >/dev/null; }

# ── stage helpers ────────────────────────────────────────────────────────────
stage_begin() { mkdir -p "$work_root/stages/$1"; stamp > "$work_root/stages/$1/STARTED"; status_line "$1 running"; }
stage_end() {  # id rc log
  local id="$1" rc="$2" log="$3"
  if (( rc == 0 )); then
    printf '%s\nrc=0\nlog=%s\ncommit=%s\nprofile=%s\n' "$(stamp)" "$log" "$commit" "$profile_hash" > "$work_root/stages/$id/COMPLETE"
  else
    printf '%s\nrc=%s\nlog=%s\n' "$(stamp)" "$rc" "$log" > "$work_root/stages/$id/FAILED"
    : > "$work_root/fail/$id.fail"; status_line "failed $id rc=$rc"
  fi
}
run_stage() {  # id command...   (runs in the foreground, logs to logs/<id>.log)
  local id="$1" log rc=0; shift
  any_failure && { echo "run_unattended: a stage failed; not starting $id" >&2; return 255; }
  log="$work_root/logs/$id.log"; stage_begin "$id"
  "$@" > "$log" 2>&1 || rc=$?
  stage_end "$id" "$rc" "$log"; return "$rc"
}
free_gib() { df -Pk "$1" | awk 'NR==2 {printf "%d", $4/1048576}'; }
check_disk() { local free; free="$(free_gib "$work_root")"; (( free >= min_free )) || { echo "free disk ${free} GiB is below minFreeGiB=$min_free ($1)" >&2; return 1; }; }

# ── stage: preflight ─────────────────────────────────────────────────────────
commit="$(git -C "$repo" rev-parse HEAD 2>/dev/null || echo unknown)"
dirty="$(git -C "$repo" status --porcelain 2>/dev/null | wc -l | tr -d ' ')"
if command -v shasum >/dev/null 2>&1; then sha=(shasum -a 256); else sha=(sha256sum); fi
profile_hash="$("${sha[@]}" "$profile" | awk '{print $1}')"
# ── relaunch (contract §9): decide what is kept, set old receipts aside, never delete evidence ──────
# run_from: 1 sje, 2 post, 3 extract, 4 report.  Stage X resumes its committed units (or restarts with --fresh true);
# every later stage restarts from empty (its inputs changed), except that report reuses the committed extracts.
epoch="$(now)"; run_from=0; redo_years=("${year_list[@]}"); redo_enrich_years=("${year_list[@]}")
post_mode=new; extract_mode=new; report_mode=new
safe_rm() { local p; for p in "$@"; do case "$p" in "$work_root"/?*) rm -rf -- "$p" ;; *) die "refusing to remove outside workRoot: $p" ;; esac; done; }
aside() { local f; for f in "$@"; do [[ ! -e "$f" ]] || mv "$f" "$f.prior_$epoch"; done; }
invalidate_stage() { local id="$1" f; for f in STARTED COMPLETE FAILED; do aside "$work_root/stages/$id/$f"; done; aside "$work_root/logs/$id.log"; }
stage_done() { [[ -f "$work_root/stages/$1/COMPLETE" ]]; }
has_dir() { [[ -d "$1" ]]; }
if [[ -n "$relaunch" ]]; then
  case "$relaunch" in sje) run_from=1 ;; post) run_from=2 ;; extract) run_from=3 ;; report) run_from=4 ;; esac
  prev_years="$(sed -n 's/^years=//p' "$work_root/launch_receipt.txt" | head -n 1)"; prev_ranges="$(sed -n 's/^ranges=//p' "$work_root/launch_receipt.txt" | head -n 1)"
  [[ "$prev_years" == "$years" && "$prev_ranges" == "$ranges" ]] || die "years and ranges must equal the original run (was years=$prev_years ranges=$prev_ranges)"
  [[ "$(sed -n 's/^profile_sha256=//p' "$work_root/launch_receipt.txt" | head -n 1)" == "$profile_hash" ]] ||
    echo "NOTE: the profile differs from the original run; the new receipt records its hash" >&2
  if (( run_from >= 2 )); then
    for y in "${year_list[@]}"; do stage_done "prep-$y" || die "prep-$y is not COMPLETE; relaunch sje first"; done
  fi
  if (( run_from >= 3 )); then stage_done post || die "post is not COMPLETE; relaunch post first"; fi
  if (( run_from >= 4 )); then stage_done extract || die "extract is not COMPLETE; relaunch extract first"; fi
  # Which units of the named stage run again.
  case "$relaunch" in
    sje)
      redo_years=(); redo_enrich_years=()
      for y in "${year_list[@]}"; do
        if [[ -n "$only" ]]; then [[ ",$only," == *",$y,"* ]] || continue
        elif [[ "$fresh" != true ]] && stage_done "prep-$y"; then continue; fi
        redo_years+=("$y")
        if [[ "$enrich" == true ]] && { [[ "$fresh" == true ]] || ! stage_done "enrich-$y"; }; then redo_enrich_years+=("$y"); fi
      done
      (( ${#redo_years[@]} > 0 )) || die "every fiscal year is COMPLETE; use --only YY[,YY] or --fresh true to redo years"
      ;;
    post)
      if stage_done post; then [[ "$fresh" == true ]] || die "post is COMPLETE; use --fresh true to post again"; fi
      if [[ "$fresh" != true ]] && has_dir "$work_root/post/monthly"; then post_mode=resume; fi
      ;;
    extract)
      if stage_done extract; then [[ "$fresh" == true ]] || die "extract is COMPLETE; use --fresh true to extract again"; fi
      if [[ "$fresh" != true ]] && has_dir "$work_root/report/run.attempt"; then extract_mode=resume; fi
      ;;
    report)
      if stage_done report; then [[ "$fresh" == true ]] || die "report is COMPLETE; use --fresh true to reduce again"; fi
      has_dir "$work_root/report/run.attempt" || has_dir "$work_root/report/run" || die "no committed extracts to reduce"
      ;;
  esac
  # Receipts: the named stage and every later stage get new receipts; old ones stay as *.prior_<epoch>.
  mkdir -p "$work_root/fail"
  for f in "$work_root"/fail/*.fail; do [[ ! -e "$f" ]] || mv "$f" "$f.prior_$epoch"; done
  aside "$work_root/RUN_COMPLETE" "$work_root/RUN_STOPPED"
  cp "$work_root/launch_receipt.txt" "$work_root/launch_receipt.txt.prior_$epoch"
  [[ ! -e "$work_root/script_sha256.txt" ]] || cp "$work_root/script_sha256.txt" "$work_root/script_sha256.txt.prior_$epoch"
  for id in preflight compile controls evidence report; do invalidate_stage "$id"; done
  (( run_from > 3 )) || invalidate_stage extract
  (( run_from > 2 )) || invalidate_stage post
  if (( run_from == 1 )); then
    invalidate_stage prep
    for y in ${redo_years[@]+"${redo_years[@]}"}; do invalidate_stage "prep-$y"; done
    for y in ${redo_enrich_years[@]+"${redo_enrich_years[@]}"}; do invalidate_stage "enrich-$y"; safe_rm "$work_root/enriched/FY$y"; done
  fi
  # Derived outputs of later stages are rebuilt from the changed input; remove them (their receipts stay set aside).
  (( run_from > 1 )) || safe_rm "$work_root/post/monthly"
  if (( run_from < 3 )) || [[ "$relaunch" == extract && "$extract_mode" == new ]]; then
    safe_rm "$work_root/report/run" "$work_root/report/run.attempt" "$work_root/report/run.monthly_plan.tsv"
  fi
  if [[ "$relaunch" == post && "$post_mode" == new ]]; then safe_rm "$work_root/post/monthly"; fi
  # Report on a committed report/run: reopen it as an attempt so the reduce can run again over the same extracts.
  if [[ "$relaunch" == report ]] && has_dir "$work_root/report/run" && ! has_dir "$work_root/report/run.attempt"; then
    mv "$work_root/report/run" "$work_root/report/run.attempt"
  fi
  # Admission: join the run's recorded budget; a killed run can leave lease directories, so clear them (liveness checked above).
  [[ -s "$work_root/admission/slots" && -d "$work_root/admission/events" ]] || die "the run's admission directory is missing"
  rm -rf "$work_root"/admission/slot_*
  export VA_ADMISSION_DIR="$work_root/admission" VA_ADMISSION_SLOTS="$(cat "$work_root/admission/slots")"
fi
redo_years_csv="$(IFS=,; echo ${redo_years[@]+"${redo_years[*]}"})"; redo_enrich_csv="$(IFS=,; echo ${redo_enrich_years[@]+"${redo_enrich_years[*]}"})"

preflight() {
  command -v java >/dev/null && command -v sbt >/dev/null || { echo "java and sbt are required"; return 1; }
  [[ -d "$data_root/VARawFiles" ]] || { echo "dataRoot lacks VARawFiles: $data_root"; return 1; }
  [[ -s "$vendor_master" ]] || { echo "vendor master missing: $vendor_master"; return 1; }
  if [[ "$enrich" == true ]]; then
    ls "$data_root"/aRef*CSV.txt >/dev/null 2>&1 || { echo "dataRoot lacks aRef*CSV.txt reference files"; return 1; }
  else
    [[ -s "$data_root/GENERATION_COMPLETE" ]] || { echo "dataRoot lacks GENERATION_COMPLETE"; return 1; }
    for f in manifest.csv synthetic_assignments.csv; do
      local expected actual
      expected="$(awk -v name="$f" '$2==name {print $1}' "$receipt")"; actual="$("${sha[@]}" "$data_root/$f" | awk '{print $1}')"
      [[ "$expected" =~ ^[0-9a-f]{64}$ && "$actual" == "$expected" ]] || { echo "input hash mismatch for $f"; return 1; }
    done
    [[ "$(awk 'END {print NR}' "$range_refs")" == "$ranges" ]] || { echo "rangeRefs has the wrong number of ranges"; return 1; }
  fi
  local free_now; free_now="$(free_gib "$work_root")"
  local gate="$min_start" gate_name=minStartGiB
  if [[ -n "$relaunch" ]]; then gate="$min_free"; gate_name=minFreeGiB; fi   # a relaunch keeps its earlier outputs: the floor, not the start gate
  (( free_now >= gate )) || { echo "free disk ${free_now} GiB is below $gate_name=$gate (preflight)" >&2; return 1; }
  {
    echo "profile=$profile_name"; echo "profile_sha256=$profile_hash"; echo "commit=$commit"; echo "dirty_files=$dirty"
    echo "years=$years"; echo "ranges=$ranges"; echo "lanes=$lanes"; echo "viewPartialKeys=$partial_keys"; echo "heapMiB=$heap_mib"; echo "minFreeGiB=$min_free"; echo "minStartGiB=$min_start"
    echo "free_gib=$(free_gib "$work_root")"; echo "data_root=$data_root"; echo "enrich=$enrich"; echo "enrichSeed=$enrich_seed"; echo "vendor_master_sha256=$("${sha[@]}" "$vendor_master" | awk '{print $1}')"
    [[ ! -s "$receipt" ]] || echo "receipt_sha256=$("${sha[@]}" "$receipt" | awk '{print $1}')"
    echo "identity_sha256=$("${sha[@]}" "$identity" | awk '{print $1}')"; echo "host=$(uname -n)"
    if [[ -n "$relaunch" ]]; then
      echo "relaunch=$relaunch"; echo "relaunch_epoch=$epoch"; echo "relaunch_only=$only"; echo "relaunch_fresh=$fresh"
      echo "relaunch_prior_receipt=launch_receipt.txt.prior_$epoch"
    fi
  } > "$work_root/launch_receipt.txt"
}
run_stage preflight preflight || { echo "preflight failed; see $work_root/logs/preflight.log" >&2; exit 1; }
(( dirty == 0 )) || echo "WARNING: $dirty uncommitted files; the run's build identity is not clean" | tee -a "$work_root/launch_receipt.txt" >&2

# ── stage: compile (once; later steps use the exported classpath, no sbt per job) ────────────────
compile_once() (
  cd "$repo/02-foundation/va_pipeline" || exit 1
  out="$(sbt -batch package "export runtime:fullClasspath" 2>&1)" || { printf '%s\n' "$out"; exit 1; }
  printf '%s\n' "$out" | tail -n 1 > "$work_root/classpath.txt"
  [[ -s "$work_root/classpath.txt" && "$(head -c 1 "$work_root/classpath.txt")" == / ]] || { printf '%s\n' "$out" | tail -n 5; exit 1; }
)
run_stage compile compile_once || exit 1
export VA_PIPELINE_CLASSPATH="$(cat "$work_root/classpath.txt")"
"${sha[@]}" "$repo"/scripts/run_unattended.sh "$repo"/scripts/run_pipeline.sh "$repo"/scripts/run_reporting.sh "$repo"/scripts/run_monthly_cutoff_reporting.sh \
  "$repo"/scripts/run_monthly_segment_posting.sh > "$work_root/script_sha256.txt"

# ── shared admission (the same budget the other drivers use) ──────────────────
source "$script_dir/job_admission.sh"
initialize_job_admission "$work_root/admission" || { echo "admission init failed" >&2; exit 1; }   # a relaunch joins the recorded budget (inherited mode)
export VA_ADMISSION_DIR VA_ADMISSION_SLOTS
export VA_ADMISSION_FAILURE_DIR="$work_root/fail"

# ── stage: prep, per fiscal year, `lanes` wide ────────────────────────────────
# enrich-<yy>: generate then verify for one fiscal year (contract §8). Each is a Scala JVM under the shared admission budget.
enrich_year() {
  local yy="$1" id="enrich-$1" log rc=0 out="$work_root/enriched/FY$1" year=$((2000 + 10#$1)) mode
  any_failure && return 255
  log="$work_root/logs/$id.log"; stage_begin "$id"
  # Real-party rows reach the engine unchanged: PO files, accounting rules and reference tables are linked, not copied.
  mkdir -p "$out" && for f in "$data_root"/aRef*CSV.txt "$data_root"/VAAccountingRules.csv "$data_root/VAPOData"; do
    [[ -e "$f" ]] && ln -s "$f" "$out/$(basename "$f")"
  done
  for mode in generate verify; do
    (( rc == 0 )) || break
    bash "$script_dir/with_job_slot.sh" "unattended_$id" java -Xms256m -Xmx${VA_JAVA_XMX_MIB:-1024}m -cp "$VA_PIPELINE_CLASSPATH" \
      org.universalledger.foundation.va.corpus.EnrichVirginiaRun --mode "$mode" --year "$year" --seed "$enrich_seed" \
      --source "$data_root/VARawFiles" --out "$out" >> "$log" 2>&1 || rc=$?
  done
  [[ $rc -ne 0 || -f "$out/ENRICH_VERIFIED_$year" ]] || rc=1
  stage_end "$id" "$rc" "$log"; return "$rc"
}
prep_year() {
  local yy="$1" id="prep-$1" log rc=0 in_path="$data_root/VARawFiles" extra=()
  any_failure && return 255
  if [[ "$enrich" == true ]]; then
    if [[ ",$redo_enrich_csv," == *",$yy,"* ]]; then enrich_year "$yy" || return $?; fi
    in_path="$work_root/enriched/FY$yy/VARawFiles"; extra=(--partyInputs "$work_root/enriched/FY$yy/party_inputs")
  fi
  log="$work_root/logs/$id.log"; stage_begin "$id"
  bash "$script_dir/with_job_slot.sh" "unattended_$id" bash "$script_dir/run_pipeline.sh" \
    --inPath "$in_path" --outPath "$work_root/prep/FY$yy" --years "$yy" \
    --steps ttl,2p,2m --ttlType "$ttl_type" --vendorMaster "$vendor_master" \
    --identityMode opaque --agencyUnattributed --identityMap "$identity" --ilLayout expanded \
    --periodGranularity monthly --monthlyJournalPartitions "$ranges" ${extra[@]+"${extra[@]}"} > "$log" 2>&1 || rc=$?
  [[ $rc -ne 0 || -s "$work_root/prep/FY$yy/monthly_journal/partitions.csv" ]] || rc=1
  stage_end "$id" "$rc" "$log"; return "$rc"
}
export -f prep_year enrich_year stage_begin stage_end stamp now status_line any_failure
export work_root script_dir data_root identity ranges ttl_type commit profile_hash enrich enrich_seed vendor_master redo_enrich_csv
prep_all() { printf '%s\0' ${redo_years[@]+"${redo_years[@]}"} | xargs -0 -n 1 -P "$lanes" bash -c 'prep_year "$1"' _; }
if (( run_from <= 1 )); then
  stage_begin prep; prep_rc=0; prep_all || prep_rc=$?
  stage_end prep "$prep_rc" "$work_root/logs"
  (( prep_rc == 0 )) || { echo "prep failed" >&2; exit 1; }
  check_disk "after prep" || { : > "$work_root/fail/disk.fail"; status_line "failed disk after prep"; exit 1; }
fi

# ── stage: post, per IPID range, `lanes` wide ─────────────────────────────────
first_month="$((first-1))-07"; cutoff="$last-07"
catalogs=""
for y in "${year_list[@]}"; do catalogs+="${catalogs:+,}$work_root/prep/FY$y/monthly_journal"; done
if (( run_from <= 2 )); then
  resume_post=0; [[ "$post_mode" != resume ]] || resume_post=1
  VA_CLOSING_STATE=false VA_POSTING_RESUME="$resume_post" run_stage post bash "$script_dir/run_monthly_segment_posting.sh" "$work_root/post/monthly" "$catalogs" "$first_month" "$cutoff" "$ranges" "$lanes" monthly false || exit 1
  [[ "$(cat "$work_root/post/monthly/STATUS")" == complete ]] || { echo "posting batch not complete" >&2; exit 1; }
  check_disk "after post" || { : > "$work_root/fail/disk.fail"; status_line "failed disk after post"; exit 1; }
fi

# ── stage: extract + views + reduce ───────────────────────────────────────────
# Range-local reference plan: relative paths resolve under dataRoot, as run_ccp_pilot.sh does.
if [[ "$enrich" == true ]]; then
  # Virginia has no range-local reference files: every range reads its journal inputs only (contract §8.8).
  awk -v n="$ranges" 'BEGIN {for (i = 0; i < n; i++) printf "%d\t-\t-\t-\t-\t-\n", i}' > "$work_root/range_references.tsv"
else
awk -F '\t' -v root="$data_root" 'BEGIN {OFS=FS} NF!=6 || $1!=NR-1 {exit 1}
  {for (i=3;i<=NF;i++) {if ($i=="-") continue; if ($i !~ /^\//) {if ($i !~ /^range_references\/[0-9]+\/[A-Za-z_]+[.]csv$/) exit 1; $i=root "/" $i}} print}' \
  "$range_refs" > "$work_root/range_references.tsv" || { echo "bad rangeRefs" >&2; exit 1; }
fi
# extract and report are two stages over one report directory: extract leaves report/run.attempt with every partition committed
# (EXTRACTS_COMPLETE); report reads those extracts, writes views A B C D F G and the cross-vendor reduce, and commits report/run.
# They are the same physical passes as the earlier single stage; only the receipt boundary moved (contract §9).
if (( run_from <= 3 )); then
  VA_LEDGER_ONLY=true VA_REPORTING_PHASE=extract VA_VENDOR_VIEWS_PARTIAL_KEYS="$partial_keys" run_stage extract bash "$script_dir/run_monthly_cutoff_reporting.sh" \
    "$work_root/report/run" "$data_root" "$first_month" "$cutoff" "$lanes" "$work_root/range_references.tsv" "$work_root/post/monthly" || exit 1
fi
VA_LEDGER_ONLY=true VA_REPORTING_PHASE=reduce VA_VENDOR_VIEWS_PARTIAL_KEYS="$partial_keys" run_stage report bash "$script_dir/run_monthly_cutoff_reporting.sh" \
  "$work_root/report/run" "$data_root" "$first_month" "$cutoff" "$lanes" "$work_root/range_references.tsv" "$work_root/post/monthly" || exit 1

# ── stage: controls (receipts only; financial controls ran inside the Scala steps) ─
controls() {
  local out="$work_root/report/run" view
  [[ -s "$out/REPORT_COMPLETE" ]] || { echo "REPORT_COMPLETE missing"; return 1; }
  for view in A B C D F G; do [[ -s "$out/VIEW_${view}_COMPLETE" ]] || { echo "VIEW_${view}_COMPLETE missing"; return 1; }; done
  local n; n="$(find "$out/partitions" -name EXTRACT_COMPLETE | wc -l | tr -d ' ')"
  [[ "$n" == "$ranges" ]] || { echo "expected $ranges committed extracts, found $n"; return 1; }
  echo "controls PASS: $n extracts, 6 views, REPORT_COMPLETE"
}
run_stage controls controls || exit 1

# ── stage: evidence ───────────────────────────────────────────────────────────
evidence() {
  ( cd "$work_root/report/run" && find . -type f \( -name 'view_*.csv' -o -name 'VIEW_*_COMPLETE' -o -name 'EXTRACT_COMPLETE' \
      -o -name 'view_control.csv' -o -name 'extract_metrics.csv' -o -name 'process_metrics.csv' \) -print0 | sort -z | xargs -0 "${sha[@]}" ) > "$work_root/output_sha256.txt"
  ( cd "$work_root/stages" && for d in */; do printf '%s,%s\n' "${d%/}" "$(head -n 1 "${d}STARTED" | cut -d, -f1)"; done ) > "$work_root/stage_starts.csv"
  pass_plan_observed
  [[ -s "$work_root/output_sha256.txt" && -s "$work_root/pass_plan_observed.csv" ]]
}
# Observed pass plan (receipts only, no financial logic): one row per job group from the admission events
# (start and end epochs, 1 s resolution), plus peak RSS, extract rows read and spill bytes where a receipt exists.
# max_concurrent counts jobs of the group running at the same instant.  Reads of transaction detail are not
# instrumented below the engine: `rows_read` is the extract's own RESULT line; other groups leave it blank.
pass_plan_observed() {
  local ev="$work_root/admission/events" out="$work_root/pass_plan_observed.csv" run="$work_root/report/run" f spill=0 rows=0 n
  for f in "$run"/partitions/*; do
    [[ -d "$f" ]] || continue
    n="$(du -sk "$f/partials" "$f/spill_all.csv" 2>/dev/null | awk '{s+=$1} END {print s+0}')"; spill=$((spill + n * 1024))
  done
  rows="$(cat "$run"/extract-*.log 2>/dev/null | sed -nE 's/^RESULT step=5v .*records_read=([0-9]+).*/\1/p' | awk '{s+=$1} END {print s+0}')"
  for f in "$ev"/*.start; do
    local base="${f%.start}"
    [[ -f "$base.end" ]] || continue
    printf '%s %s %s %s\n' "$(sed -n 's/^label=//p' "$f")" "$(sed -n 's/^started_epoch=//p' "$f")" \
      "$(sed -n 's/^ended_epoch=//p' "$base.end")" "$(sed -n 's/^rc=//p' "$base.end")"
  done | awk -v spill="$spill" -v rows="$rows" -v metrics="$run/process_metrics.csv" '
    BEGIN {
      while ((getline line < metrics) > 0) { split(line, m, ","); g = m[1]; sub(/-[0-9A-Z]+$/, "", g); if (m[6] + 0 > rss[g] + 0) rss[g] = m[6] + 0 }
      print "group,jobs,max_concurrent,first_start_epoch,last_end_epoch,wall_s,sum_job_s,nonzero_rc,peak_rss_bytes,rows_read,spill_bytes"
    }
    { g = $1; sub(/^(unattended|reporting)_/, "", g); sub(/-[0-9A-Z]+$/, "", g); sub(/_[0-9]+$/, "", g)
      i = ++n[g]; s[g, i] = $2; e[g, i] = $3; if ($4 != 0) bad[g]++
      if (!(g in first) || $2 < first[g]) first[g] = $2
      if (!(g in last) || $3 > last[g]) last[g] = $3
      sumj[g] += $3 - $2; if (!(g in seen)) { seen[g] = 1; order[++k] = g } }
    END {
      for (x = 1; x <= k; x++) {
        g = order[x]; mx = 0
        for (i = 1; i <= n[g]; i++) { c = 0; for (j = 1; j <= n[g]; j++) if (s[g, j] <= s[g, i] && (s[g, i] < e[g, j] || j == i)) c++; if (c > mx) mx = c }
        r = (g in rss) ? rss[g] : ""; rr = (g == "extract") ? rows : ""; sp = (g == "extract") ? spill : ""
        printf "%s,%d,%d,%d,%d,%d,%d,%d,%s,%s,%s\n", g, n[g], mx, first[g], last[g], last[g] - first[g], sumj[g], bad[g] + 0, r, rr, sp
      }
    }' > "$out"
}
run_stage evidence evidence || exit 1

# ── RUN_COMPLETE: only when every stage has COMPLETE and none FAILED ──────────
bad=0
for d in "$work_root"/stages/*/; do
  [[ -f "${d}COMPLETE" && ! -f "${d}FAILED" ]] || { bad=1; echo "stage not complete: ${d%/}" >&2; }
done
(( bad == 0 )) && ! any_failure || { status_line "failed final check"; exit 1; }
stamp > "$work_root/RUN_COMPLETE"; status_line complete
echo "RUN_COMPLETE: $work_root"
