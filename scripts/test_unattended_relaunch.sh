#!/usr/bin/env bash
# Relaunch test for scripts/run_unattended.sh (contract docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md §9).
# Bash orchestration of the test only: every financial step is a compiled Scala process started by the driver.
# Fixture: data/test_fixtures/enrich_virginia_v1 (2 fiscal years, 4 ranges, enrich=true), the same stages as the full run.
#
# Usage: bash scripts/test_unattended_relaunch.sh --work NEW_DIR
#
# One run is built, then relaunched stage by stage. After every relaunch that completes, the eight view files must equal
# the original run's byte for byte (the data is deterministic: same fixture, same seed, same code).
#   1  baseline reaches RUN_COMPLETE; its eight view files are saved
#   2  must-fail: --relaunch report on a COMPLETE report is refused (needs --fresh true); RUN_COMPLETE is untouched
#   3  --relaunch report --fresh true: RUN_COMPLETE, views equal, report receipt is new, the old one is set aside, extracts untouched
#   4  post resume: one range's commit removed and post marked failed; --relaunch post keeps the committed ranges, reposts the
#      missing one, restarts extract and report, views equal
#   5  extract resume: one partition's commit removed; --relaunch extract keeps the committed partitions, reruns the missing
#      one, views equal
#   6  --relaunch sje --only 04 (prep only) and --only 04 --fresh true (enrich and prep): views equal, later stages restarted
#   7  must-fail: --relaunch post while prep-04 is not COMPLETE is refused
#   8  must-fail: a view reduce is made to fail on --relaunch report --fresh true: stage report FAILED, no RUN_COMPLETE; then
#      --relaunch report (no --fresh) recovers: RUN_COMPLETE, views equal, the failed attempt's fail marker is set aside
#   9  must-fail: a live RUN_PID refuses a relaunch
set -u
script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$script_dir/.." && pwd)"
fixture="$repo/data/test_fixtures/enrich_virginia_v1"
identity="$repo/data/test_evidence/phase1_identity_upgrade_20261116/identity_map.csv"
work=""
while [[ $# -gt 0 ]]; do
  [[ $# -ge 2 ]] || { echo "Missing value for $1" >&2; exit 2; }
  case "$1" in --work) work="$2" ;; *) echo "Unknown option $1" >&2; exit 2 ;; esac
  shift 2
done
[[ "$work" == /* && ! -e "$work" ]] || { echo "--work must be a new absolute path" >&2; exit 2; }
mkdir -p "$work"; work="$(cd "$work" && pwd -P)"
fail=0
check() { if [[ "$1" == 0 ]]; then echo "PASS $2"; else echo "FAIL $2"; fail=1; fi; }
log() { echo "$(date '+%F %T') $*"; }
run="$work/run"
drive() { bash "${DRIVER:-$script_dir/run_unattended.sh}" --profile "$fixture/fixture.profile" --dataRoot "$fixture" --workRoot "$run" --identityMap "$identity" "$@"; }
views_equal() {  # 8 view files equal the saved baseline
  local n=0 same=0 f
  for f in "$work"/base_views/view_*.csv; do n=$((n + 1)); cmp -s "$f" "$run/report/run/$(basename "$f")" && same=$((same + 1)); done
  [[ "$n" == 8 && "$same" == 8 ]]
}
has_prior() { compgen -G "$1.prior_*" >/dev/null; }

# 1. Baseline.
log "baseline run"
drive > "$work/base.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "1 baseline reached RUN_COMPLETE (rc=$rc)"
mkdir "$work/base_views"; cp "$run"/report/run/view_*.csv "$work/base_views/"
[[ "$(ls "$work/base_views" | wc -l | tr -d ' ')" == 8 ]]; check $? "1 eight view files saved"
ext_before="$(cd "$run/report/run/partitions" && find . -name EXTRACT_COMPLETE -exec cksum {} + | sort | cksum)"

# 2. Refusal: report is COMPLETE and --fresh was not given.
log "relaunch report without --fresh (expect refusal)"
drive --relaunch report > "$work/r2.log" 2>&1; rc=$?
[[ $rc != 0 && -f "$run/RUN_COMPLETE" && -f "$run/stages/report/COMPLETE" ]]; check $? "2 refused with rc=$rc, RUN_COMPLETE and report receipt untouched"
grep -q "use --fresh true" "$work/r2.log"; check $? "2 the refusal says how to proceed"

# 3. Relaunch report --fresh true.
log "relaunch report --fresh true"
drive --relaunch report --fresh true > "$work/r3.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "3 relaunch report reached RUN_COMPLETE (rc=$rc)"
views_equal; check $? "3 eight view files equal the baseline"
has_prior "$run/stages/report/COMPLETE" && has_prior "$run/launch_receipt.txt" && has_prior "$run/RUN_COMPLETE"; check $? "3 old report receipt, launch receipt and RUN_COMPLETE set aside, not deleted"
grep -q '^relaunch=report$' "$run/launch_receipt.txt"; check $? "3 the new launch receipt records relaunch=report"
[[ "$(cd "$run/report/run/partitions" && find . -name EXTRACT_COMPLETE -exec cksum {} + | sort | cksum)" == "$ext_before" ]]; check $? "3 committed extracts were not touched"
ls "$run"/report/run/reduce_prior_* >/dev/null 2>&1; check $? "3 the earlier reduce outputs were moved aside"
grep -q "stages/extract\|extract" "$run/stages/extract/COMPLETE" 2>/dev/null; [[ -f "$run/stages/extract/COMPLETE" ]]; check $? "3 extract stage receipt kept (report only reran the reduces)"

# 4. Post resume: committed ranges are kept.
log "post resume (range 2 uncommitted)"
rm -rf "$run/post/monthly/2"; printf 'failed rc=1\n' > "$run/post/monthly/STATUS"; rm -f "$run/stages/post/COMPLETE" "$run/RUN_COMPLETE"
drive --relaunch post > "$work/r4.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "4 relaunch post reached RUN_COMPLETE (rc=$rc)"
grep -q "range 0 already committed; kept" "$run/logs/post.log" && ! grep -q "range 2 already committed" "$run/logs/post.log"; check $? "4 committed ranges kept, range 2 reposted"
views_equal; check $? "4 eight view files equal the baseline"
[[ -f "$run/stages/extract/COMPLETE" && -f "$run/stages/report/COMPLETE" ]] && has_prior "$run/stages/extract/COMPLETE"; check $? "4 extract and report ran again (new receipts, old ones set aside)"

# 5. Extract resume: committed partitions are kept.
log "extract resume (partition 1 uncommitted)"
mv "$run/report/run" "$run/report/run.attempt"; rm -f "$run/report/run.attempt/EXTRACTS_COMPLETE" "$run/report/run.attempt/partitions/1/EXTRACT_COMPLETE" "$run/stages/extract/COMPLETE" "$run/RUN_COMPLETE"
printf 'FAILED rc=1\n' > "$run/report/run.attempt/FAILED"
drive --relaunch extract > "$work/r5.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "5 relaunch extract reached RUN_COMPLETE (rc=$rc)"
grep -q "kept committed extract 0" "$run/logs/extract.log" && ! grep -q "kept committed extract 1" "$run/logs/extract.log"; check $? "5 committed partitions kept, partition 1 rerun"
views_equal; check $? "5 eight view files equal the baseline"

# 6. SJE relaunch for one year: prep only, then enrich and prep.
log "relaunch sje --only 04"
drive --relaunch sje --only 04 > "$work/r6a.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "6 relaunch sje --only 04 reached RUN_COMPLETE (rc=$rc)"
views_equal; check $? "6 views equal after redoing prep-04"
has_prior "$run/stages/prep-04/COMPLETE" && ! has_prior "$run/stages/prep-03/COMPLETE" && ! has_prior "$run/stages/enrich-04/COMPLETE"; check $? "6 only prep-04 was redone (prep-03 and enrich-04 receipts untouched)"
log "relaunch sje --only 04 --fresh true"
drive --relaunch sje --only 04 --fresh true > "$work/r6b.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "6 relaunch sje --only 04 --fresh true reached RUN_COMPLETE (rc=$rc)"
views_equal; check $? "6 views equal after regenerating enrichment and prep for 04"
has_prior "$run/stages/enrich-04/COMPLETE"; check $? "6 enrich-04 was redone"

# 7. Must-fail: an upstream stage is not COMPLETE.
mv "$run/stages/prep-04/COMPLETE" "$work/prep-04.COMPLETE.saved"
drive --relaunch post > "$work/r7.log" 2>&1; rc=$?
[[ $rc != 0 ]] && grep -q "prep-04 is not COMPLETE" "$work/r7.log"; check $? "7 must-fail: relaunch post refused while prep-04 is not COMPLETE (rc=$rc)"
mv "$work/prep-04.COMPLETE.saved" "$run/stages/prep-04/COMPLETE"

# 8. Must-fail then recovery: a copy of scripts/ makes view A fail on the relaunch.
log "relaunch report with an injected view failure"
fake="$work/fault_repo"; mkdir -p "$fake"
cp -R "$repo/scripts" "$fake/scripts"
for d in 01-transformation 02-foundation 03-instrument-ledger 04-engines 05-perspectives data docs; do [[ -e "$repo/$d" ]] && ln -s "$repo/$d" "$fake/$d"; done
ln -s "$repo/.git" "$fake/.git"
mv "$fake/scripts/with_job_slot.sh" "$fake/scripts/with_job_slot.real.sh"
cat > "$fake/scripts/with_job_slot.sh" <<'WRAPPER'
#!/usr/bin/env bash
# Test wrapper: the 5w process for view A fails.
if [[ "$1" == reporting_view-A ]]; then echo "injected failure" >&2; exit 1; fi
exec bash "$(dirname "${BASH_SOURCE[0]}")/with_job_slot.real.sh" "$@"
WRAPPER
DRIVER="$fake/scripts/run_unattended.sh" drive --relaunch report --fresh true > "$work/r8a.log" 2>&1; rc=$?
[[ $rc != 0 && ! -e "$run/RUN_COMPLETE" && -f "$run/stages/report/FAILED" ]]; check $? "8 must-fail: report FAILED, no RUN_COMPLETE (rc=$rc)"
[[ ! -d "$run/report/run" && -d "$run/report/run.attempt" ]]; check $? "8 must-fail: nothing committed, attempt retained"
log "recover with --relaunch report"
drive --relaunch report > "$work/r8b.log" 2>&1; rc=$?
[[ $rc == 0 && -f "$run/RUN_COMPLETE" ]]; check $? "8 recovery reached RUN_COMPLETE (rc=$rc)"
views_equal; check $? "8 recovery: eight view files equal the baseline"
compgen -G "$run/fail/*.fail.prior_*" >/dev/null && ! compgen -G "$run/fail/*.fail" >/dev/null; check $? "8 recovery: the failed attempt's fail markers are set aside"
has_prior "$run/stages/report/FAILED"; check $? "8 recovery: the FAILED receipt is kept as evidence"

# 9. Must-fail: a live run refuses a relaunch.
sleep 300 & live=$!
printf '%s\n' "$live" > "$run/RUN_PID"
drive --relaunch report --fresh true > "$work/r9.log" 2>&1; rc=$?
kill "$live" 2>/dev/null; rm -f "$run/RUN_PID"
[[ $rc != 0 ]] && grep -q "the run is live" "$work/r9.log"; check $? "9 must-fail: relaunch refused while RUN_PID is live (rc=$rc)"

{ echo "result=$([[ $fail == 0 ]] && echo PASS || echo FAIL)"; echo "work=$work"; echo "commit=$(git -C "$repo" rev-parse HEAD)"; echo "dirty_files=$(git -C "$repo" status --porcelain | wc -l | tr -d ' ')"; } > "$work/TEST_RESULT"
log "done: $(head -1 "$work/TEST_RESULT")"
exit "$fail"
