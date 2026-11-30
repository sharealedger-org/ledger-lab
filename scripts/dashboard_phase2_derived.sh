#!/usr/bin/env bash
# Read-only operational display; classes occupy rows, processing steps columns.
# Set VA_DASHBOARD_VIEW_RUN to a separate reporting run directory when the
# positional root is a Windows full-corpus baseline.
set -eu
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
default_root="$repo/session-run.tmp/phase2_derived_baseline_v1"
[[ ! -d "$repo/session-run.tmp/phase2_derived_baseline.current" ]] || default_root="$(cd "$repo/session-run.tmp/phase2_derived_baseline.current" && pwd -P)"
root="${1:-$default_root}"
interval="${2:-30}"
[[ -d "$root" && "$interval" =~ ^[0-9]+$ ]] || exit 2
compact() {
  awk -v n="${1:-0}" 'BEGIN{if(n>=1000000)printf "%.1fM",n/1000000;else if(n>=1000)printf "%.0fk",n/1000;else printf "%.0f",n}'
}
engine_cell() {
  local file="$1" step="$2" stage="$3" kind value rin rout stamp elapsed
  CELL=-; ROWS=-
  [[ -f "$file" ]] || return 0
  read -r kind value rin rout <<< "$(awk -v step="$step" '
    function field(key,i,a){for(i=1;i<=NF;i++){split($i,a,"=");if(a[1]==key)return a[2]}return 0}
    $0 ~ "START +step=" step " +year=" {started=substr($0,2,19)}
    $0 ~ "RESULT step=" step " year=" {found=1;rc=field("rc");seconds=field("elapsed_s");ri=field("records_read");ro=field("records_written")}
    END{if(found)print (rc==0?"ok":"fail"),seconds,ri,ro;else if(started!=""){gsub(/ /,"T",started);print "run",started,0,0}else print "none",0,0,0}
  ' "$file")"
  case "$kind" in
    ok) CELL="${value}s"; ROWS="$(compact "$rin")>$(compact "$rout")" ;;
    fail) CELL=FAILED ;;
    run)
      if [[ -f "$root/STOPPED_BY_OWNER_REORG" && "$current" == "$stage" ]]; then CELL=STOPPED
      elif [[ -f "$root/FAILED" && "$current" == "$stage" ]]; then CELL=FAILED
      else
        stamp="$(TZ=America/Phoenix date -j -f '%Y-%m-%dT%H:%M:%S' "$value" +%s 2>/dev/null || date +%s)"
        elapsed=$(( $(date +%s) - stamp )); CELL="RUN $((elapsed/60)):$((elapsed%60))"
      fi ;;
  esac
}
operation_cell() {
  local stage="$1" marker="$2" seconds
  CELL=-; ROWS=-
  [[ -f "$root/logs/$stage.log" ]] || return 0
  if [[ -f "$marker" ]] || awk -F, -v s="$stage" '$1==s{seen=1;next}seen{done=1}END{exit !done}' "$root/storage_gates.csv"; then
    seconds="$(awk '$2=="real"{printf "%.0f",$1}' "$root/logs/$stage.log")"
    CELL="${seconds:-?}s"
  elif [[ -f "$root/STOPPED_BY_OWNER_REORG" && "$current" == "$stage" ]]; then CELL=STOPPED
  elif [[ -f "$root/FAILED" && "$current" == "$stage" ]]; then CELL=FAILED
  elif [[ "$current" == "$stage" ]]; then CELL=RUN
  else CELL=started; fi
}
class_row() {
  local label="$1" stage="$2" normalization="$3" combined="$4" file="$root/logs/$2.log" step state idx=0 cells=() counts=()
  for step in ttl 2p 2m normalize 3 20 21; do
    CELL=-; ROWS=-
    if [[ "$step" == normalize && -n "$normalization" ]]; then
      operation_cell "$normalization" "$root/normalized/FY$new/NORMALIZATION_COMPLETE"
      if [[ -f "$root/normalized/FY$new/normalization_controls.csv" ]]; then
        ROWS="$(compact "$(awk -F, '$1=="journal_rows_preserved"{print $2}' "$root/normalized/FY$new/normalization_controls.csv")")"
      fi
    elif [[ "$step" == 2m && "$combined" == yes ]]; then
      operation_cell "merge_$new" "$root/output/FY$new/SortedJEFY${new}merged.csv"
      if [[ -f "$root/logs/merge_$new.log" ]]; then
        ROWS="$(awk '/RESULT step=2m /{for(i=1;i<=NF;i++)if($i~/^records_written=/){split($i,a,"=");n=a[2]}}END{if(n!="")print n}' "$root/logs/merge_$new.log")"
        [[ -z "$ROWS" ]] && ROWS=- || ROWS="$(compact "$ROWS")"
      fi
    elif [[ "$step" != normalize ]]; then engine_cell "$file" "$step" "$stage"; fi
    cells[idx]="$CELL"; counts[idx]="$ROWS"; idx=$((idx+1))
  done
  state=queued
  [[ ! -f "$file" ]] || state=prepared
  [[ "$combined" != yes || "${cells[6]}" == - ]] || state=posted
  [[ "$current" != "$stage" && "$current" != "$normalization" ]] || state=ACTIVE
  if [[ "$state" == ACTIVE && -f "$root/STOPPED_BY_OWNER_REORG" ]]; then state=STOPPED
  elif [[ "$state" == ACTIVE && -f "$root/FAILED" ]]; then state=FAILED; fi
  printf '%-18s |' "$label"
  for CELL in "${cells[@]}"; do printf ' %-11s' "$CELL"; done
  printf ' | %s\n' "$state"
  if [[ "$state" != queued && ( "$show_counts" == yes || "${DASHBOARD_COUNTS:-active}" == all ) ]]; then
    printf '%-18s |' '  rows in>out'
    for ROWS in "${counts[@]}"; do printf ' %-11s' "$ROWS"; done
    printf ' |\n'
  fi
}
fused_count() {
  local file="$1" kind="$2" adapter="$3" pair accepted journals
  [[ -s "$file" ]] || { printf '-'; return; }
  pair="$(awk -F, -v k="$kind" -v a="$adapter" '$1==k&&$2==a{print $3,$4}' "$file")"
  [[ -n "$pair" ]] || { printf '-'; return; }
  read -r accepted journals <<< "$pair"
  printf '%s>%s' "$(compact "$accepted")" "$(compact "$journals")"
}
global_stage_row() {
  local label="$1" stage="$2" marker="$3" value=pending report="$root/report" state partial_count partial audit_pid
  local partials=()
  [[ -d "$report" ]] || report="$report.attempt"
  if [[ -f "$marker" || -f "$root/stages/$stage.complete" ]]; then value=done
  elif [[ "$current" == "$stage" ]]; then value=RUN
  elif [[ "$current" == reporting ]]; then
    case "$stage" in
      report_extract) [[ -f "$report/EXTRACT_COMPLETE" ]] && value=done || value=RUN ;;
      report_reduce) [[ ! -f "$report/EXTRACT_COMPLETE" ]] || value=RUN ;;
    esac
  fi
  if [[ "$value" == RUN && -f "$root/FAILED" ]]; then value=FAILED; fi
  if [[ "$stage" == exact_output_audit && ! -f "$marker" ]]; then
    [[ ! -d "$root/exact_output_audit" ]] || value=RUN
    if [[ -f "$root/EXACT_OUTPUT_AUDIT_RUNNING" ]]; then
      read -r audit_pid < "$root/EXACT_OUTPUT_AUDIT_RUNNING"
      [[ ! "$audit_pid" =~ ^[0-9]+$ ]] || ! kill -0 "$audit_pid" 2>/dev/null || value=RUN
    fi
    [[ ! -f "$root/EXACT_OUTPUT_AUDIT_FAILED" ]] || value=FAILED
  fi
  state="$value"
  # Current temporary files show activity; consolidation can reduce this count.
  if [[ ( "$stage" == report_extract || "$stage" == report_reduce ) && "$value" == RUN && -d "$report" ]]; then
    partials=("$report"/*_partials/*.csv "$report"/spill_*.csv)
    partial_count=0
    for partial in "${partials[@]}"; do
      [[ ! -f "$partial" ]] || partial_count=$((partial_count+1))
    done
    value="RUN $partial_count spills"
  fi
  printf '%-23s | %-17s %-19s %-12s | %s\n' "$label" - "$value" - "$state"
}
render_fused() {
  local current old new sy base source phase source_state post_state checks state worker report latest stopped=no
  current="$(cat "$root/STATUS")"
  if [[ "$(cat "$root/PROFILE")" == ckb-reporting-* ]]; then
    printf 'PHASE 2 CKB REPORTING COMPARISON   %s\n' "$(TZ=America/Phoenix date '+%Y-%m-%d %H:%M:%S AZT')"
  else
    printf 'PHASE 2 FUSED GENERATION PROOF   %s\n' "$(TZ=America/Phoenix date '+%Y-%m-%d %H:%M:%S AZT')"
  fi
  printf 'Workflow: %s\n' "$current"
  [[ ! -f "$root/SCOPE" ]] || cat "$root/SCOPE"
  if [[ -f "$root/STOPPED_FOR_DATE_HOTPATH" ]]; then
    stopped=yes;cat "$root/STOPPED_FOR_DATE_HOTPATH"
    [[ ! -f "$repo/session-run.tmp/phase2_fused_preparation_v1/STATUS" ]] || cat "$repo/session-run.tmp/phase2_fused_preparation_v1/STATUS"
  elif [[ -f "$root/FAILED" ]]; then cat "$root/FAILED";fi
  printf '\n%-23s | %-17s %-19s %-12s | STATE\n' 'YEAR / WORK' 'Source + sort' 'Post / GL / Perm' 'Controls'
  for old in 03 04 05 06 07 08 09 10 11 12 13 14 15 16; do
    new="$(printf '%02d' "$((10#$old+28))")";sy="$(printf '%02d' "$((10#$old-2))")"
    worker="$root/workers/FY$new.status"
    source_state=-;post_state=-;checks=-;state=pending
    if [[ -f "$worker" ]]; then
      phase="$(cat "$worker")";base="$root/years/FY$new"
      [[ -d "$base" ]] || base="$base.attempt"
      source="$base/source";[[ -d "$source" ]] || source="$source.attempt"
      source_state=RUN;state=source
      [[ ! -f "$source/SOURCE_PREPARATION_COMPLETE" ]] || { source_state=done;state=prepared; }
      case "$phase" in fused_post_*|financial_controls_*) post_state=RUN;state=posting ;; esac
      if [[ -f "$base/output/FY$new/fused_posting_controls.csv" ]]; then post_state=done;checks=RUN;state=controls;fi
      if [[ -f "$base/FINANCIAL_YEAR_COMPLETE" ]]; then checks=PASS;state=PASS;fi
      if [[ "$stopped" == yes && "$state" != PASS ]]; then
        state=STOPPED
        [[ "$source_state" != RUN ]] || source_state=STOPPED
        [[ "$post_state" != RUN ]] || post_state=STOPPED
        [[ "$checks" != RUN ]] || checks=STOPPED
      elif [[ -f "$root/FAILED" && "$state" != PASS ]]; then state=FAILED;fi
    fi
    printf '%-23s | %-17s %-19s %-12s | %s\n' "FY$old / SY$sy" "$source_state" "$post_state" "$checks" "$state"
  done
  printf -- '------------------------+------------------------------------------------------\n'
  report="$root/report";[[ -d "$report" ]] || report="$report.attempt"
  global_stage_row 'Corpus controls' financial_controls "$root/financial_controls/BASELINE_FINANCIAL_CONTROLS_COMPLETE"
  global_stage_row 'Dimensions / metadata' dimensions "$root/dimensions/DIMENSIONS_COMPLETE"
  global_stage_row 'Reporting sort' report_order "$root/report_order/SORT_COMPLETE"
  if [[ "$(cat "$root/PROFILE")" == ckb-reporting-three-way ]]; then
    global_stage_row 'Vendor range preparation' vendor_range_prepare "$root/stages/vendor_range_prepare.complete"
    for worker in 0 1 2; do
      printf '%-23s | %-17s %-19s %-12s | %s\n' "Reporting worker $worker" - "$(cat "$root/workers/$worker/STATUS" 2>/dev/null || echo queued)" - "$(cat "$root/workers/$worker/STATUS" 2>/dev/null || echo queued)"
    done
    global_stage_row 'Report combination' report_combine "$root/stages/report_combine.complete"
  fi
  global_stage_row 'Reporting extract' report_extract "$report/EXTRACT_COMPLETE"
  global_stage_row 'Reporting reduction' report_reduce "$report/REPORT_COMPLETE"
  global_stage_row 'Reporting checks' report_checks "$root/REPORT_CHECKS_COMPLETE"
  global_stage_row 'Output census' census "$root/CENSUS_COMPLETE"
  if [[ "$(cat "$root/PROFILE")" == ckb-reporting-* ]]; then
    if [[ -d "$root/relationship_precision_candidate" ]]; then global_stage_row 'Precision correction' precision_review "$root/RELATIONSHIP_PRECISION_CORRECTION_COMPLETE";fi
    global_stage_row 'Exact output comparison' exact_output_audit "$root/EXACT_OUTPUT_EQUIVALENCE_COMPLETE"
    printf '\nFinancial preparation/sorting reused; reporting alone is timed again.\n'
    printf 'Temporal output bytes: '
    if [[ -f "$report/vendor_temporal_cuts.csv" ]]; then
      if [[ "$(uname -s)" == Darwin ]]; then stat -f '%z' "$report/vendor_temporal_cuts.csv"; else stat -c '%s' "$report/vendor_temporal_cuts.csv"; fi
    else printf '0\n'; fi
  fi
  global_stage_row 'Result validation' result_review "$root/RESULT_REVIEW_COMPLETE"
  global_stage_row 'Zenodo script ready' zenodo_script "$root/ZENODO_SCRIPT_READY"
  printf '\nEach year combines historical and generated inputs. ID/date runs in ARE; GL/Perm share posting.\n'
  [[ ! -f "$root/ADMISSION_COMPLETE" ]] || { printf 'Admission: ';cat "$root/ADMISSION_COMPLETE"; }
  printf 'Disk: ';df -h "$root" | awk 'NR==2{printf "%s free\n",$4}'
  printf 'Latest sample (UTC, free KiB, allocated KiB): ';tail -n 1 "$root/monitor_storage.csv" 2>/dev/null || true
  latest="$(ls -t "$root/logs"/FY*.log 2>/dev/null | head -n 1 || true)"
  [[ ! -f "$root/logs/$current.log" ]] || latest="$root/logs/$current.log"
  if [[ -n "$latest" ]]; then printf 'Latest log:\n';tail -n 3 "$latest" | tr '\r' '\n';fi
  printf 'Run: %s\nRefresh: %ss; Ctrl-C closes display only.\n' "$root" "$interval"
}
render_windows_baseline() {
  local views="$VA_DASHBOARD_VIEW_RUN" markers wall year source post checks state
  local extract=pending reduction=pending validation=pending result rc elapsed spills
  local attempt="$views/report.attempt" order=pending combine=pending label='Reporting extract (5v)'
  local published="$views/report" years="${VA_DASHBOARD_YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  local title='WINDOWS FULL-CORPUS BASELINE'
  if [[ -n "${VA_DASHBOARD_YEARS:-}" ]]; then
    title='WINDOWS SYNTHETIC CORPUS'
    attempt="$views/validation.attempt/report.attempt"
    published="$views/validation/report"
  fi
  markers="$(ls -dt "$root"/logs/markers_* 2>/dev/null | head -n 1 || true)"
  wall="$(ls -t "$root"/logs/corpus_wallclock_*.csv 2>/dev/null | head -n 1 || true)"
  printf '%s   %s\n' "$title" "$(date '+%Y-%m-%d %H:%M:%S %Z')"
  printf '\n%-23s | %-17s %-19s %-12s | STATE\n' 'YEAR / WORK' 'Source + sort' 'Post / GL / Perm' 'Controls'
  for year in ${years//,/ }; do
    source=-; post=-; checks=-; state=pending
    if [[ -s "$root/financial_checks/FINANCIAL_CHECK_COMPLETE" &&
          -s "$root/output/FY$year/metrics/run_manifest.csv" ]]; then
      source=done; post=done; checks=PASS; state=PASS
    elif [[ -f "$root/logs/run2_prep_fy$year.log" ]]; then source=RUN; state=source; fi
    if [[ -f "$markers/prep_$year.ok" ]]; then source=done; state=prepared; fi
    if [[ -f "$root/logs/run2_chain_fy$year.log" ]]; then post=RUN; state=posting; fi
    if [[ -f "$markers/prep_$year.fail" ]]; then
      source=FAILED; state=FAILED
    elif [[ -f "$markers/chain_$year.fail" ]]; then
      post=FAILED; state=FAILED
    elif [[ -n "$wall" ]] && grep -q "^chain_end_fy$year," "$wall"; then
      post=done
      if awk -F, '
        NR > 1 { if ($9 != "\"PASS\"") failed=1; if ($2=="\"ledger_balance\"") ledger=1 }
        END { exit !(ledger && !failed) }
      ' "$root/output/FY$year/metrics/reconciliation_results.csv" 2>/dev/null; then
        checks=PASS; state=PASS
      else
        checks=CHECK; state=review
      fi
    fi
    printf '%-23s | %-17s %-19s %-12s | %s\n' "FY20$year" "$source" "$post" "$checks" "$state"
  done
  printf -- '------------------------+------------------------------------------------------\n'
  if grep -q '^workers=' "$views/logs/run_config.txt" 2>/dev/null; then
    label='Reporting extract'
    if [[ -d "$views/prepared" ]]; then
      order="RUN $(find "$views/prepared" -mindepth 2 -maxdepth 2 -name SORT_COMPLETE | wc -l) years done"
    fi
    if [[ -f "$attempt/sort.log" ]]; then
      order="RUN $(grep -c '^RESULT reporting_sort ' "$attempt/sort.log" || true) files done"
    fi
    if [[ -f "$attempt/report_order/SORT_COMPLETE" || -f "$published/REPORT_COMPLETE" ]]; then order=done; fi
    if compgen -G "$attempt/extract_*.log" >/dev/null; then extract=RUN; fi
    if compgen -G "$attempt/reduce_*.log" >/dev/null; then extract=done; reduction=RUN; fi
    if [[ -f "$attempt/combine.log" ]]; then reduction=done; combine=RUN; fi
    if [[ -f "$published/REPORT_COMPLETE" ]]; then extract=done; reduction=done; combine=done; fi
    if [[ -f "$views/logs/launcher.exit" ]]; then
      rc="$(cat "$views/logs/launcher.exit")"
      if [[ "$rc" == 0 ]]; then
        validation=PASS
      else
        validation="exit $rc"
        [[ "$order" != RUN* ]] || order=FAILED
      fi
    fi
    printf '%-23s | %-17s %-19s %-12s | %s\n' 'Reporting sort' - "$order" - "$order"
  elif [[ -f "$views/logs/start.epoch" ]]; then
    elapsed=$(( $(date +%s) - $(cat "$views/logs/start.epoch") ))
    spills=$(find "$views/output" -maxdepth 1 -name 'viewD_spill_*.tmp' | wc -l)
    extract="RUN $(printf '%d:%02d' "$((elapsed/60))" "$((elapsed%60))")"
    reduction="$spills spill files"
  fi
  if [[ "$label" == 'Reporting extract (5v)' && -f "$views/logs/launcher.exit" ]]; then
    rc="$(cat "$views/logs/launcher.exit")"
    result="$(grep '^RESULT step=5v ' "$views/logs/launcher.log" | tail -n 1 || true)"
    if [[ "$rc" == 0 ]]; then extract=done; reduction=done; validation=PASS
    else
      extract=FAILED; reduction=-; validation="exit $rc"
      [[ -z "$result" ]] || { extract=done; reduction=done; }
    fi
  fi
  printf '%-23s | %-17s %-19s %-12s | %s\n' \
    "$label" - "$extract" - "$extract" \
    'Reporting reduction' - "$reduction" - "$reduction"
  if [[ "$label" == 'Reporting extract' ]]; then
    printf '%-23s | %-17s %-19s %-12s | %s\n' 'Report combination' - "$combine" - "$combine"
  fi
  printf '%-23s | %-17s %-19s %-12s | %s\n' 'Reporting checks' - - "$validation" "$validation"
  if [[ -f "$views/logs/expected_rows.txt" ]]; then
    printf '\nExpected journal rows: '; cat "$views/logs/expected_rows.txt"
  fi
  printf 'Disk: '; df -h "$root" | awk 'NR==2{printf "%s free\n",$4}'
  printf 'Latest reporting log:\n'; tail -n 3 "$views/logs/launcher.log" 2>/dev/null || true
  printf 'Run: %s\nRefresh: %ss; Ctrl-C closes display only.\n' "$root" "$interval"
}
render() {
  if [[ "${VA_DASHBOARD_PREP_RUN:-0}" == 1 ]]; then
    local references=pending wholly=pending receipt=pending source=pending post=pending checks=pending stage='input verification'
    local engineering="${VA_DASHBOARD_ENGINEERING_ROOT:-}" year sort_count=0 report_sort=pending
    [[ ! -f "$root/references.log" ]] || references=RUN
    [[ ! -f "$root/wholly.log" ]] || wholly=RUN
    [[ ! -s "$root/reference-candidate/SYNTHETIC_REFERENCE_BUNDLE" ]] || references=done
    [[ ! -s "$root/wholly-candidate/WHOLLY_SOURCE_SUBSET_COMPLETE" ]] || wholly=done
    [[ ! -s "$root/reference-candidate/receipt_policy/SOURCE_POLICY_COMPLETE" ]] || receipt=PASS
    if [[ -s "$root/launcher.exit" && "$(cat "$root/launcher.exit")" != 0 ]]; then
      [[ "$references" != RUN ]] || references=FAILED
      [[ "$wholly" != RUN ]] || wholly=FAILED
    fi
    if [[ -s "$root/fy31-exploratory.status" ]]; then
      stage="$(cat "$root/fy31-exploratory.status")"
      case "$stage" in
        fused_source_*) source=RUN ;;
        native_gl_controls_*) source=done; checks=RUN ;;
        fused_post_*) source=done; post=RUN ;;
        financial_controls_*) source=done; post=done; checks=RUN ;;
        financial_year_*_complete) source=done; post=done; checks=PASS ;;
      esac
    fi
    if [[ -s "$root/fy31-exploratory.exit" && "$(cat "$root/fy31-exploratory.exit")" != 0 ]]; then stage=FAILED; fi
    printf 'ASSIGNED CORPUS REBUILD   %s\n' "$(date '+%Y-%m-%d %H:%M:%S %Z')"
    printf '\n%-23s | %-17s %-19s %-12s | STATE\n' 'YEAR / WORK' 'Source + sort' 'Post / GL / Perm' 'Controls'
    printf '%-23s | %-17s %-19s %-12s | %s\n' \
      'Historical references' "$references" - "$receipt" "$references" \
      'Wholly generated inputs' "$wholly" - pending "$wholly" \
      'FY2031 engineering' "$source" "$post" "$checks" "$stage"
    if [[ -n "$engineering" ]]; then
      for year in {32..44}; do
        source=pending; post=pending; checks=pending; stage=pending
        if [[ -s "$engineering/workers/FY$year.status" ]]; then
          stage="$(cat "$engineering/workers/FY$year.status")"
          case "$stage" in
            fused_source_*) source=RUN ;;
            native_gl_controls_*) source=done; checks=RUN ;;
            fused_post_*) source=done; post=RUN ;;
            financial_controls_*) source=done; post=done; checks=RUN ;;
            financial_year_*_complete) source=done; post=done; checks=PASS; stage=PASS ;;
          esac
        fi
        [[ ! -f "$engineering/failures/fy$year.fail" ]] || stage=FAILED
        printf '%-23s | %-17s %-19s %-12s | %s\n' "FY20$year engineering" "$source" "$post" "$checks" "$stage"
      done
      sort_count="$(find "$engineering/prepared" -mindepth 2 -maxdepth 2 -name SORT_COMPLETE | wc -l)"
      report_sort="$sort_count/14 done"
    fi
    printf -- '------------------------+------------------------------------------------------\n'
    printf '%-23s | %-17s %-19s %-12s | %s\n' \
      'Reporting sort' - "$report_sort" - "$report_sort" 'Reporting extract' - - - pending \
      'Reporting reduction' - - - pending 'Reporting checks' - - - pending
    printf '\nLatest preparation log:\n'; tail -n 5 "$root/launcher.log" 2>/dev/null || true
    if [[ -f "$root/fy31-exploratory.log" ]]; then
      printf '\nLatest engineering log:\n'; tail -n 3 "$root/fy31-exploratory.log"
    fi
    printf 'Run: %s\nRefresh: %ss; Ctrl-C closes display only.\n' "$root" "$interval"
    return
  fi
  if [[ -n "${VA_DASHBOARD_VIEW_RUN:-}" ]]; then render_windows_baseline; return; fi
  if [[ -f "$root/PROFILE" ]]; then
    case "$(cat "$root/PROFILE")" in phase2-fused-v1|ckb-reporting-v1-matched-presorted|ckb-reporting-three-way) render_fused;return;; esac
  fi
  local current old new sy stage show_counts
  current="$(cat "$root/STATUS" 2>/dev/null || echo admission)"
  printf 'PHASE 2 — HISTORICAL + GENERATED BASELINE   %s\n' "$(TZ=America/Phoenix date '+%Y-%m-%d %H:%M:%S AZT')"
  printf 'Current stage: %s\n' "$current"
  if [[ -f "$root/STOPPED_BY_OWNER_REORG" ]]; then cat "$root/STOPPED_BY_OWNER_REORG"
  elif [[ -f "$root/FAILED" ]]; then cat "$root/FAILED"; fi
  if [[ -f "$root/STOPPED_BY_OWNER_REORG" && -f "$repo/session-run.tmp/phase2_fused_preparation_v1/STATUS" ]]; then
    printf 'Reorganization: '; cat "$repo/session-run.tmp/phase2_fused_preparation_v1/STATUS"
  fi
  [[ ! -f "$root/WORKFLOW_COMPLETE" ]] || cat "$root/WORKFLOW_COMPLETE"
  printf '\n%-18s | %-11s %-11s %-11s %-11s %-11s %-11s %-11s | STATE\n' 'YEAR / CLASS' 'Pay JEs' 'PO JEs' 'Merge' 'ID/Date' 'Post' 'GL Bal' 'Permute'
  for old in 03 04 05 06 07 08 09 10 11 12 13 14 15 16; do
    new="$(printf '%02d' "$((10#$old+28))")"; sy="$(printf '%02d' "$((10#$old-2))")"
    if [[ ! -f "$root/logs/historical_$old.log" && ! -f "$root/logs/wholly_$new.log" && ! -f "$root/logs/post_$new.log" ]]; then
      printf '%-18s | %-11s %-11s %-11s %-11s %-11s %-11s %-11s | queued\n' "FY$old/SY$sy" - - - - - - -
      continue
    fi
    show_counts=no
    case "$current" in historical_$old|normalize_$old|wholly_$new|merge_$new|post_$new) show_counts=yes ;; esac
    class_row "FY$old historical" "historical_$old" "normalize_$old" no
    class_row "SY$sy generated" "wholly_$new" '' no
    class_row "SY$sy combined" "post_$new" '' yes
  done
  printf 'CORPUS STAGES (shared across all years)\n'
  for stage in financial_controls dimensions report_order reporting report_checks census; do
    operation_cell "$stage" "$root/WORKFLOW_COMPLETE"
    printf '  %-20s %s\n' "$stage" "$CELL"
  done
  printf '\nTimes: seconds; active-year rows: input>output. DASHBOARD_COUNTS=all shows every count row.\n'
  printf 'Historical/generated rows prepare inputs; combined rows merge and post them. Completion requires controls.\n'
  printf 'Latest disk sample (UTC, free KiB, allocated KiB): '
  tail -n 1 "$root/monitor_storage.csv" 2>/dev/null || true
  printf 'Run: %s\nRefresh: %ss; Ctrl-C closes this display only.\n' "$root" "$interval"
}
while true; do
  [[ ! -t 1 ]] || printf '\033[H\033[2J'
  render
  [[ "$interval" != 0 ]] || break
  sleep "$interval"
done
