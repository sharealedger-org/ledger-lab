#!/usr/bin/env bash
# Multi-year parallelism test for scripts/run_unattended.sh (plan docs/UNATTENDED_FULL_RUN_PLAN_20261215.md §3b).
# Bash orchestration of the test only: every financial step is a compiled Scala process started by the driver.
#
# Usage: bash scripts/test_unattended_parallel.sh --work NEW_DIR [--inputs EXISTING_GENERATED_ROOT]
#   --work    new absolute directory (the test writes inputs/, run_ok/, fault/, single_ref/, TEST_RESULT here)
#   --inputs  a root already produced by scripts/prepare_ccp_pilot_inputs.sh for data/test_fixtures/unattended_parallel_v1
#             (skips generation; its inputs/ and snapshot.sha256 are used as is)
#
# Assertions (each prints PASS or FAIL; any FAIL exits non-zero):
#   1  the driver reaches RUN_COMPLETE with rc 0
#   2  from admission receipts: >=2 prep jobs, >=2 posting jobs and >=2 extracts ran at the same instant
#   3  day-one flow: the driver writes six view files (A B C D F G, none of E or R), the extract read no SJE and wrote no
#      movement_source_detail, posting wrote no monthly_close.csv or latest_close.csv and printed SJE_IL_TIE status=PASS.
#      The six files are then compared with a single-JVM SJE-fed 5v over the same inputs. The number that differ is REPORTED,
#      not asserted (owner decision 2026-12-16: the month comes from the ledger period; negative lines make C min and F stddev
#      inexact; see tracks/D-experiment/DAY_ONE_FLOW_SPEC_20261216.md section 5).
#   4  F has prior-year columns filled in for at least two fiscal years and a first-time count in the first year
#   5  pass_plan_observed.csv exists with a row for prep, monthly_ipid, extract, view and reduce
#   7  enrichment fixture through the driver: RUN_COMPLETE, all controls PASS, generated parties in the crosswalk
#   8  enrichment must-fail: a dropped audit row makes enrich-<yy> FAILED, posting never starts, no RUN_COMPLETE
#   6  must-fail: a posting batch with one committed range removed makes the driver write FAILED, never RUN_COMPLETE,
#      and exit non-zero (the production scripts are untouched; a copy of scripts/ drops one range's commit receipt)
# Measured limits, stated plainly: the fixture has one simulated agency, so F and G have four rows each (one per fiscal year).
set -u
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
fixture="$repo/data/test_fixtures/unattended_parallel_v1"
identity="$repo/data/test_evidence/phase1_identity_upgrade_20261116/identity_map.csv"
work=""; inputs_root=""
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in --work) work="$2" ;; --inputs) inputs_root="$2" ;; *) echo "Unknown option $1" >&2; exit 2 ;; esac
  shift 2
done
[[ "$work" == /* && ! -e "$work" ]] || { echo "--work must be a new absolute path" >&2; exit 2; }
mkdir -p "$work"; work="$(cd "$work" && pwd -P)"
fail=0
check() { if [[ "$1" == 0 ]]; then echo "PASS $2"; else echo "FAIL $2"; fail=1; fi; }
log() { echo "$(date '+%F %T') $*"; }

# Pinned classpath (one sbt call, as the driver does).
log "compiling"
cp_out="$(cd "$repo/02-foundation/va_pipeline" && sbt -batch package "export runtime:fullClasspath" 2>&1)" || { echo "$cp_out" | tail -20; exit 1; }
export VA_PIPELINE_CLASSPATH="$(printf '%s\n' "$cp_out" | tail -n 1)"
[[ "${VA_PIPELINE_CLASSPATH:0:1}" == / ]] || { echo "no classpath" >&2; exit 1; }

if [[ -z "$inputs_root" ]]; then
  log "generating fixture inputs"
  bash "$script_dir/prepare_ccp_pilot_inputs.sh" "$work/gen" "$fixture/config.csv" "$fixture/calibration.csv" > "$work/gen.log" 2>&1 || { tail -20 "$work/gen.log"; exit 1; }
  inputs_root="$work/gen"
fi
data="$inputs_root/inputs"; receipt="$inputs_root/snapshot.sha256"
[[ -s "$data/GENERATION_COMPLETE" && -s "$receipt" && -s "$data/range_references.tsv" ]] || { echo "inputs root incomplete: $inputs_root" >&2; exit 1; }

# 1. Successful driver run.
log "driver run (expect RUN_COMPLETE)"
bash "$script_dir/run_unattended.sh" --profile "$fixture/fixture.profile" --dataRoot "$data" --workRoot "$work/run_ok" \
  --identityMap "$identity" --receipt "$receipt" --rangeRefs "$data/range_references.tsv" > "$work/run_ok.driver.log" 2>&1
rc=$?
ok="$work/run_ok"
[[ $rc == 0 && -f "$ok/RUN_COMPLETE" ]]; check $? "1 driver reached RUN_COMPLETE (rc=$rc)"

# 2. Overlap from the pass plan built from admission receipts.
pp="$ok/pass_plan_observed.csv"
maxc() { awk -F, -v g="$1" '$1==g {print $3}' "$pp" 2>/dev/null; }
for g in prep monthly_ipid extract; do
  v="$(maxc "$g")"; [[ "${v:-0}" -ge 2 ]]; check $? "2 $g concurrency >= 2 (observed ${v:-none})"
done

# 3. Day-one flow structure, then comparison with the SJE-fed single-JVM reference.
rep="$ok/report/run"
nviews="$(ls "$rep"/view_*.csv 2>/dev/null | wc -l | tr -d ' ')"
[[ "$nviews" == 6 && ! -e "$rep/view_vendor_year_events.csv" && ! -e "$rep/view_vendor_event_records.csv" ]]; check $? "3 six view files, no View E or event records ($nviews)"
done_views=0; for v in A B C D F G; do [[ -s "$rep/VIEW_${v}_COMPLETE" ]] && done_views=$((done_views + 1)); done
[[ "$done_views" == 6 && ! -e "$rep/VIEW_E_COMPLETE" && ! -e "$rep/VIEW_R_COMPLETE" ]]; check $? "3 VIEW_A B C D F G _COMPLETE committed, not E or R ($done_views)"
[[ -z "$(find "$ok/post" \( -name monthly_close.csv -o -name latest_close.csv \) 2>/dev/null)" ]]; check $? "3 posting wrote no monthly_close.csv or latest_close.csv"
tie_pass="$(cat "$ok"/post/monthly/*.log 2>/dev/null | grep -c '^SJE_IL_TIE.*status=PASS$')"
tie_all="$(cat "$ok"/post/monthly/*.log 2>/dev/null | grep -c '^SJE_IL_TIE')"
[[ "$tie_pass" -ge 1 && "$tie_pass" == "$tie_all" ]]; check $? "3 posting SJE_IL_TIE: $tie_pass PASS of $tie_all"
[[ -z "$(find "$rep" -name movement_source_detail.csv* 2>/dev/null)" ]]; check $? "3 no row-level movement_source_detail.csv"
! cat "$rep"/partitions/*/input_manifest.csv 2>/dev/null | grep -q '^movement,'; check $? "3 no extract opened an SJE (movement) input"
all_inputs="$(awk -F'\t' '{print $2}' "$ok/report/run/ipid_input_plan.tsv" | paste -sd, -)"
log "single-JVM reference 5v (SJE-fed, for comparison only)"
(cd "$repo/02-foundation/va_pipeline" && java -Xms256m -Xmx2048m -cp "$VA_PIPELINE_CLASSPATH" org.universalledger.foundation.va.ledger.LedgerApp \
  --step 5v --inPaths "$all_inputs" --outPath "$work/single_ref" --ilLayout expanded --refPath "$data") > "$work/single_ref.log" 2>&1
[[ -s "$work/single_ref/view_agency_year_events.csv" ]]; check $? "3 single-JVM reference produced the views"
views="view_monthly_order_volume view_vendor_year_survival view_agency_year_commodity_mix view_agency_year_payment_totals view_agency_year_events view_agency_class_year_mix"
same=0; names=0
echo "view,sje_fed_rows,ledger_rows,rows_only_in_ledger_view" > "$work/view_comparison.csv"
for n in $views; do
  names=$((names + 1))
  cmp -s "$work/single_ref/$n.csv" "$rep/$n.csv" && same=$((same + 1))
  echo "$n,$(( $(wc -l < "$work/single_ref/$n.csv") - 1 )),$(( $(wc -l < "$rep/$n.csv") - 1 )),$(diff "$work/single_ref/$n.csv" "$rep/$n.csv" | grep -c '^>')" >> "$work/view_comparison.csv"
done
echo "INFO six views: $same of $names equal the SJE-fed single JVM byte for byte (reported, not asserted)"
cat "$work/view_comparison.csv"
cat "$rep"/partitions/*/view_control.csv 2>/dev/null | awk -F, '$1 ~ /^ledger_/ {a[$1]+=$2} END {for (k in a) print "INFO " k "=" a[k]}'

# 4. F carries prior-year and first-time columns across year boundaries.
f_file="$ok/report/run/view_agency_year_events.csv"
prior_filled="$(awk -F, 'NR>1 && $11!="" {n++} END {print n+0}' "$f_file")"
first_time_first_year="$(awk -F, 'NR==2 {print $8+0}' "$f_file")"
[[ "$prior_filled" -ge 2 && "$first_time_first_year" -gt 0 ]]; check $? "4 view F prior-year rows=$prior_filled, first-year first-time vendors=$first_time_first_year"

# 5. Pass-plan evidence.
miss=0; for g in prep monthly_ipid extract view reduce; do grep -q "^$g," "$pp" 2>/dev/null || { echo "  missing group $g"; miss=1; }; done
[[ $miss == 0 ]]; check $? "5 pass_plan_observed.csv has every stage group"

# 6. Must-fail: copy scripts/, make posting drop one committed range, require FAILED and no RUN_COMPLETE.
log "must-fail run (one committed range removed)"
fake="$work/fault_repo"; mkdir -p "$fake"
cp -R "$repo/scripts" "$fake/scripts"
for d in 01-transformation 02-foundation 03-instrument-ledger 04-engines 05-perspectives data docs; do [[ -e "$repo/$d" ]] && ln -s "$repo/$d" "$fake/$d"; done
ln -s "$repo/.git" "$fake/.git"
mv "$fake/scripts/run_monthly_segment_posting.sh" "$fake/scripts/run_monthly_segment_posting.real.sh"
cat > "$fake/scripts/run_monthly_segment_posting.sh" <<'EOF'
#!/usr/bin/env bash
# Test wrapper: run the real posting, then remove range 3's commit receipt so that range is no longer committed.
bash "$(dirname "${BASH_SOURCE[0]}")/run_monthly_segment_posting.real.sh" "$@" || exit $?
rm -f "$1/3/posted_months.csv"
EOF
bash "$fake/scripts/run_unattended.sh" --profile "$fixture/fixture.profile" --dataRoot "$data" --workRoot "$work/fault" \
  --identityMap "$identity" --receipt "$receipt" --rangeRefs "$data/range_references.tsv" > "$work/fault.driver.log" 2>&1
frc=$?
[[ $frc != 0 ]]; check $? "6 must-fail: driver exits non-zero (rc=$frc)"
[[ ! -e "$work/fault/RUN_COMPLETE" ]]; check $? "6 must-fail: no RUN_COMPLETE"
[[ -f "$work/fault/stages/extract/FAILED" ]]; check $? "6 must-fail: stages/extract/FAILED written"
grep -q "Range 3 is not committed" "$work/fault/logs/extract.log" 2>/dev/null; check $? "6 must-fail: extract log names range 3"

# 7. Enrichment fixture (contract section 8): enrich=true through the same driver. Every control passes, generated parties
#    reach the identity crosswalk, and the pass plan has an enrich group.
efix="$repo/data/test_fixtures/enrich_virginia_v1"
log "enrichment driver run (expect RUN_COMPLETE)"
bash "$script_dir/run_unattended.sh" --profile "$efix/fixture.profile" --dataRoot "$efix" --workRoot "$work/enrich_ok" \
  --identityMap "$identity" > "$work/enrich_ok.driver.log" 2>&1
erc=$?
[[ $erc == 0 && -f "$work/enrich_ok/RUN_COMPLETE" ]]; check $? "7 enrichment driver reached RUN_COMPLETE (rc=$erc)"
ctl_fail="$(cat "$work"/enrich_ok/enriched/FY*/enrich_controls_*.csv 2>/dev/null | grep -c ',"FAIL",')"
ctl_pass="$(cat "$work"/enrich_ok/enriched/FY*/enrich_controls_*.csv 2>/dev/null | grep -c ',"PASS",')"
[[ "$ctl_fail" == 0 && "$ctl_pass" -ge 8 ]]; check $? "7 enrichment controls: $ctl_pass PASS, $ctl_fail FAIL"
grep -q "generated_party" "$work"/enrich_ok/prep/FY*/IdentityCrosswalkFY*.csv 2>/dev/null; check $? "7 generated parties are in the identity crosswalk"
grep -q '^enrich,' "$work/enrich_ok/pass_plan_observed.csv" 2>/dev/null; check $? "7 pass_plan_observed.csv has the enrich group"

# 8. Must-fail: drop one audit row between generate and verify. A copy of scripts/ wraps with_job_slot.sh and edits the
#    audit file just before the Scala verify call. The run must stop at enrich-<yy> and never start posting.
log "enrichment must-fail run (one audit row dropped)"
efake="$work/enrich_fault_repo"; mkdir -p "$efake"
cp -R "$repo/scripts" "$efake/scripts"
for d in 01-transformation 02-foundation 03-instrument-ledger 04-engines 05-perspectives data docs; do [[ -e "$repo/$d" ]] && ln -s "$repo/$d" "$efake/$d"; done
ln -s "$repo/.git" "$efake/.git"
mv "$efake/scripts/with_job_slot.sh" "$efake/scripts/with_job_slot.real.sh"
cat > "$efake/scripts/with_job_slot.sh" <<'WRAPPER'
#!/usr/bin/env bash
# Test wrapper: before any "--mode verify" call, drop one audit row so the reproduction control fails.
if [[ " $* " == *" --mode verify "* ]]; then
  out=""; prev=""; for a in "$@"; do [[ "$prev" == --out ]] && out="$a"; prev="$a"; done
  f="$(ls "$out"/audit/*/*.audit.csv | head -1)"; { head -1 "$f"; tail -n +3 "$f"; } > "$f.tmp" && mv "$f.tmp" "$f"
fi
exec bash "$(dirname "${BASH_SOURCE[0]}")/with_job_slot.real.sh" "$@"
WRAPPER
bash "$efake/scripts/run_unattended.sh" --profile "$efix/fixture.profile" --dataRoot "$efix" --workRoot "$work/enrich_fault" \
  --identityMap "$identity" > "$work/enrich_fault.driver.log" 2>&1
efrc=$?
[[ $efrc != 0 ]]; check $? "8 enrichment must-fail: driver exits non-zero (rc=$efrc)"
[[ ! -e "$work/enrich_fault/RUN_COMPLETE" ]]; check $? "8 enrichment must-fail: no RUN_COMPLETE"
[[ ( -f "$work/enrich_fault/stages/enrich-03/FAILED" || -f "$work/enrich_fault/stages/enrich-04/FAILED" ) && ! -d "$work/enrich_fault/post/monthly/0" ]]
check $? "8 enrichment must-fail: an enrich stage FAILED and posting never started"


{ echo "result=$([[ $fail == 0 ]] && echo PASS || echo FAIL)"; echo "work=$work"; echo "commit=$(git -C "$repo" rev-parse HEAD)"; echo "dirty_files=$(git -C "$repo" status --porcelain | wc -l | tr -d ' ')"; } > "$work/TEST_RESULT"
log "done: $(head -1 "$work/TEST_RESULT")"
exit "$fail"
