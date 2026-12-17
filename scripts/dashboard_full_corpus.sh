#!/usr/bin/env bash
# Read-only per-year dashboard for scripts/run_full_corpus.sh. Usage: bash scripts/dashboard_full_corpus.sh [seconds]  (default 30; Ctrl-C to stop)
# Parses START/RESULT lines in $HOME/workspace/va_fresh_logs/run2_prep_fy*.log and run2_chain_fy*.log. Changes nothing, runs no engine step.
# The "rows" line under each year shows records read>written for each finished step (written only when the step reports no input
# count, e.g. 2m). Row counts drive step time. Note: 3, 20 and 21 report the SJE rows they read and the ledger/GL/permutation rows they wrote.
# Under Total, the rows line shows all rows read plus written across the year's finished steps (a row passed through several steps is
# counted once per step, so this is volume handled, not distinct records). The footer gives the same sum over all years.
# One pass costs well under one CPU-second; the 30 s default keeps it out of the way of the run.
#
# Total column: sum of the year's finished step times plus the running step's elapsed time (step time, not wall clock).
# Projection (rough): for each of the six steps, the mean of the last 3 completed years; remaining work is the sum over unfinished
# steps (a running step counts only what is left). JE generation is divided across the lanes, posting across the chain width
# (chain_width= in the wall-clock header; 1 if absent, as in the serial baseline). Posting work per year is the observed chain wall
# time (chain_end - chain_start in the wall-clock record, mean of the last 3 years) when available, so it includes non-engine
# overhead; otherwise the sum of step times. 5v starts when every prep has committed and may overlap posting; it is shown but not
# projected. Ignores contention changes as lanes drain, and later fiscal years are larger, so treat it as an estimate.

# Shared by the HTML and terminal dashboards. Use only the selected run's receipts.
dashboard_clocks() {
  local wall="${1:-/dev/null}" corpus="${2%/}" now="$3"
  local synthetic="${VA_SYNTHETIC_RUN:-}" stamp start='' ready='' corpus_start='' corpus_end='' workflow_end="$3"
  local status="${corpus%/*}/RUN_STATUS"
  local stage='' duration
  if [[ -n "${VA_RUN_ROOT:-}" && -f "$VA_RUN_ROOT/stages/preflight/STARTED" ]]; then
    local run_start run_end
    run_start=$(head -1 "$VA_RUN_ROOT/stages/preflight/STARTED" | cut -d, -f1)
    run_end="$now"
    if [[ -f "$VA_RUN_ROOT/RUN_COMPLETE" ]]; then run_end=$(head -1 "$VA_RUN_ROOT/RUN_COMPLETE" | cut -d, -f1)
    elif compgen -G "$VA_RUN_ROOT/stages/*/FAILED" >/dev/null; then
      run_end=$(cat "$VA_RUN_ROOT"/stages/*/FAILED | grep -E '^[0-9]+,' | cut -d, -f1 | sort -n | tail -1)
    fi
    [[ "$run_start" =~ ^[0-9]+$ && "$run_end" =~ ^[0-9]+$ ]] && printf 'Unattended run elapsed\t%s\n' "$((run_end - run_start))"
  fi
  if [[ -n "$synthetic" && -f "$synthetic/storage_gates.csv" ]]; then
    stamp=$(awk -F, '$1=="generate" {print $2; exit}' "$synthetic/storage_gates.csv")
    if [[ -n "$stamp" ]]; then
      start=$(date -j -u -f '%Y-%m-%dT%H:%M:%SZ' "$stamp" +%s 2>/dev/null ||
        date -u -d "$stamp" +%s 2>/dev/null || true)
    fi
    if [[ -s "$synthetic/generated_input_sha256.txt" ]]; then
      ready=$(command stat -f %m "$synthetic/generated_input_sha256.txt" 2>/dev/null ||
        command stat -c %Y "$synthetic/generated_input_sha256.txt" 2>/dev/null || true)
    fi
  fi
  if [[ "${VA_DASHBOARD_CORPUS:-1}" != 0 && -r "$wall" ]]; then
    corpus_start=$(awk -F, '$1=="corpus_start" {print $2; exit}' "$wall")
    corpus_end=$(awk -F, '$1=="corpus_end" || $1=="corpus_end_FAILED" {print $2; exit}' "$wall")
  fi
  if [[ "${VA_DASHBOARD_CORPUS:-1}" != 0 && "${corpus##*/}" == corpus && -f "$status" ]]; then
    stage=$(cat "$status")
    case "$stage" in
      complete|failed*) workflow_end=$(command stat -f %m "$status" 2>/dev/null ||
        command stat -c %Y "$status" 2>/dev/null || printf '%s\n' "$now") ;;
    esac
    local workflow_start="${start:-$corpus_start}"
    if [[ -n "$workflow_start" ]]; then
      printf 'Workflow elapsed\t%s\n' "$((workflow_end - workflow_start))"
    fi
  fi
  if [[ -n "$start" ]]; then
    duration=$(( ${ready:-$now} - start ))
    printf 'Synthetic preparation and inspection\t%s\n' "$duration"
  fi
  if [[ -n "$ready" && -n "$corpus_start" ]] && (( corpus_start >= ready )); then
    printf 'Corpus launch handoff\t%s\n' "$((corpus_start - ready))"
  fi
  if [[ -n "$corpus_start" ]]; then
    printf 'SJE generation and posting elapsed\t%s\n' "$(( ${corpus_end:-$now} - corpus_start ))"
  fi
}

dashboard_hms() {
  local seconds="$1"
  printf '%d:%02d:%02d' "$((seconds/3600))" "$((seconds/60%60))" "$((seconds%60))"
}

dashboard_synthetic() {
  local root="${VA_SYNTHETIC_RUN:-}" step id label receipt state
  [[ -n "$root" ]] || return 0
  step=$(cat "$root/STATUS" 2>/dev/null || true)
  while IFS='|' read -r id label receipt; do
    state=Queued
    if [[ "$step" == "$id" ]]; then state=Running; fi
    if [[ -s "$root/$receipt" ]]; then state=Done; fi
    if [[ -f "$root/FAILED" && "$step" == "$id" ]]; then state=Failed; fi
    printf '%s\t%s\n' "$label" "$state"
  done <<'STAGES'
generate|Generate source inputs|inputs/GENERATION_COMPLETE
early_inspection|Early source inspection|early/SOURCE_INSPECTION_COMPLETE
later_inspection|Later source inspection|later/SOURCE_INSPECTION_COMPLETE
source_assessment|Source assessment|source_assessment/SOURCE_ASSESSMENT_COMPLETE
generated|Publish input receipt|generated_input_sha256.txt
STAGES
}

# Overview for scripts/run_unattended.sh: ONE row per phase, read from workRoot/stages/<id>/{STARTED,COMPLETE,FAILED}.
# A phase made of one stage per fiscal year (enrichment, SJE generation) shows n/N and the wall time from the first start to the last end.
# A new process adds one row here and one collapsible detail section in the HTML page. Prints label<TAB>state<TAB>detail. Read-only.

# Years of an unattended run: from launch_receipt.txt, else from the prep-<yy> stage directories seen so far.
dashboard_run_years() {
  local root="${VA_RUN_ROOT:-}" y='' d
  [[ -n "$root" ]] || return 0
  y=$(sed -n 's/^years=//p' "$root/launch_receipt.txt" 2>/dev/null | head -n 1 || true)
  if [[ -z "$y" ]]; then
    for d in "$root"/stages/prep-*; do
      if [[ -d "$d" ]]; then y+="${y:+,}${d##*/prep-}"; fi
    done
  fi
  printf '%s' "$y"
}

# dashboard_phase_row <label> <stage-id>...   (PHASE_EXTRA, when set, is appended to the detail)
dashboard_phase_row() {
  local root="${VA_RUN_ROOT:-}" label="$1" id dir n=0 done_n=0 started=0 failed='' fail_id='' t0 t1 first=0 last=0 now state detail='' rc
  shift
  now=$(date +%s)
  for id in "$@"; do
    dir="$root/stages/$id"; n=$((n + 1))
    if [[ -f "$dir/FAILED" ]]; then
      rc=$(sed -n 's/^rc=//p' "$dir/FAILED" | head -n 1 || true)
      failed+="${failed:+, }$id rc=${rc:-?}"; fail_id="${fail_id:-$id}"
      t1=$(head -n 1 "$dir/FAILED" | cut -d, -f1)
    elif [[ -f "$dir/COMPLETE" ]]; then
      done_n=$((done_n + 1)); t1=$(head -n 1 "$dir/COMPLETE" | cut -d, -f1)
    else t1=''; fi
    if [[ -f "$dir/STARTED" ]]; then
      started=$((started + 1)); t0=$(head -n 1 "$dir/STARTED" | cut -d, -f1)
      if [[ "$t0" =~ ^[0-9]+$ ]] && { (( first == 0 )) || (( t0 < first )); }; then first=$t0; fi
    fi
    if [[ "$t1" =~ ^[0-9]+$ ]] && (( t1 > last )); then last=$t1; fi
  done
  state=Queued
  if [[ -n "$failed" ]]; then state=Failed
  elif (( done_n == n )); then state=Done
  elif (( started > 0 || done_n > 0 )); then state=Running
  elif compgen -G "$root/stages/*/FAILED" >/dev/null; then state=Stopped
  fi
  if (( n > 1 )); then detail="$done_n/$n"; fi
  if (( first > 0 )); then
    t1=$now; if [[ "$state" == Done || "$state" == Failed ]] && (( last >= first )); then t1=$last; fi
    detail+="${detail:+ · }$(dashboard_hms "$((t1 - first))")"
  fi
  if [[ -n "$failed" ]]; then detail+="${detail:+ · }$failed · $root/logs/$fail_id.log"; fi
  if [[ -n "${PHASE_EXTRA:-}" ]]; then detail+="${detail:+ · }$PHASE_EXTRA"; fi
  printf '%s\t%s\t%s\n' "$label" "$state" "${detail:-—}"
}

dashboard_run_stages() {
  local root="${VA_RUN_ROOT:-}" years y ids_e='' ids_p='' rep nv=0 v red extra
  [[ -n "$root" ]] || return 0
  years=$(dashboard_run_years)
  for y in ${years//,/ }; do ids_e+=" enrich-$y"; ids_p+=" prep-$y"; done
  dashboard_phase_row 'Preflight and build' preflight compile
  if compgen -G "$root/stages/enrich-*" >/dev/null || grep -q '^enrich=true' "$root/launch_receipt.txt" 2>/dev/null; then
    # shellcheck disable=SC2086
    [[ -z "$ids_e" ]] || dashboard_phase_row 'Enrichment' $ids_e
  fi
  # shellcheck disable=SC2086
  [[ -z "$ids_p" ]] || dashboard_phase_row 'SJE generation' $ids_p
  dashboard_phase_row 'Posting' post
  rep="$root/report/run"; extra=''
  if [[ -d "$rep" ]]; then
    # Day-one flow: six views (A B C D F G). E and R are retired and counted only when an earlier run's files exist.
    nview=6
    for v in E R; do if [[ -f "$rep/VIEW_${v}_COMPLETE" || -f "$root/view-$v.log" ]]; then nview=8; fi; done
    for v in A B C D E F G R; do if [[ -f "$rep/VIEW_${v}_COMPLETE" ]]; then nv=$((nv + 1)); fi; done
    red=Queued
    if [[ -f "$rep/REPORT_COMPLETE" ]]; then red=Done; elif [[ -f "$rep/reduce.log" ]]; then red=Running; fi
    extra="views $nv/$nview · reduce $red"
  fi
  PHASE_EXTRA="$extra" dashboard_phase_row 'Reporting and views' extract report
  dashboard_phase_row 'Controls' controls
  dashboard_phase_row 'Evidence' evidence
  if [[ -f "$root/RUN_COMPLETE" ]]; then printf 'Run\tDone\tRUN_COMPLETE\n'
  elif compgen -G "$root/stages/*/FAILED" >/dev/null; then printf 'Run\tFailed\t%s\n' "$(cat "$root/RUN_STATUS" 2>/dev/null)"
  else printf 'Run\tRunning\t%s\n' "$(cat "$root/RUN_STATUS" 2>/dev/null)"
  fi
}

# Header and card values for an unattended run, from launch_receipt.txt and the stage receipts. Prints key<TAB>value. Read-only.
# Keys: meta:* go in the header line, card:* are summary cards. Used by both dashboards so the header and cards always show.
dashboard_run_facts() {
  local root="${VA_RUN_ROOT:-}" rc="${VA_RUN_ROOT:-}/launch_receipt.txt" years y ne=0 np=0 nt=0 nf=0 post=0
  [[ -n "$root" ]] || return 0
  years=$(dashboard_run_years)
  for y in ${years//,/ }; do
    nt=$((nt + 1))
    if [[ -f "$root/stages/enrich-$y/COMPLETE" ]]; then ne=$((ne + 1)); fi
    if [[ -f "$root/stages/prep-$y/COMPLETE" ]]; then np=$((np + 1)); fi
  done
  nf=$(find "$root/stages" -name FAILED 2>/dev/null | wc -l | tr -d ' ')
  if [[ -f "$root/stages/post/COMPLETE" ]]; then post=$nt; fi
  printf 'meta:Run\t%s\n' "${root##*/}"
  printf 'meta:Profile\t%s\n' "$(sed -n 's/^profile=//p' "$rc" 2>/dev/null | head -n 1)"
  printf 'meta:Build\t%s\n' "$(sed -n 's/^commit=//p' "$rc" 2>/dev/null | head -n 1 | cut -c1-7)"
  printf 'meta:SJE lanes\t%s\n' "$(sed -n 's/^lanes=//p' "$rc" 2>/dev/null | head -n 1)"
  printf 'meta:Posting ranges\t%s\n' "$(sed -n 's/^ranges=//p' "$rc" 2>/dev/null | head -n 1)"
  printf 'meta:Vendor master\t%s\n' "$(sed -n 's/^vendor_master_sha256=//p' "$rc" 2>/dev/null | head -n 1 | cut -c1-12)"
  if grep -q '^enrich=true' "$rc" 2>/dev/null; then printf 'card:Enrichment\t%s/%s\n' "$ne" "$nt"; fi
  printf 'card:SJE generation\t%s/%s\n' "$np" "$nt"
  printf 'card:Posting\t%s/%s\n' "$post" "$nt"
  printf 'card:Failures\t%s\n' "$nf"
  printf 'card:Disk free\t%s\n' "$(df -h "$root" | awk 'NR==2{print $4}')"
  printf 'card:System load\t%s\n' "$(uptime | sed 's/.*load averages*: //' | awk '{print $1}')"
}


dashboard_report_root() {
  local corpus="${1%/}"
  if [[ -n "${VA_REPORT_RUN:-}" ]]; then
    printf '%s\n' "$VA_REPORT_RUN"
  elif [[ -n "${VA_CCP_RUN:-}" ]]; then
    local configuration replicate cutoff stage
    IFS=/ read -r configuration replicate cutoff stage < "$VA_CCP_RUN/STATUS" || return 0
    case "$configuration" in
      annual|monthly|left_wall|right_wall)
        [[ "$replicate" =~ ^[0-9]+$ && "$cutoff" =~ ^[0-9]{4}-[0-9]{2}$ ]] || return 0
        printf '%s/replicate-%s/%s/%s-report\n' "$VA_CCP_RUN" "$replicate" "$cutoff" "${configuration//_/-}"
        ;;
    esac
  elif [[ "${corpus##*/}" == corpus && -f "${corpus%/*}/RUN_STATUS" ]]; then
    printf '%s/report\n' "${corpus%/*}"
  else
    printf '%s/REPORT\n' "$corpus"
  fi
}

dashboard_ccp_status() {
  local run="${VA_CCP_RUN:-}" state detail done
  [[ -n "$run" && -r "$run/STATUS" ]] || return 0
  detail=$(cat "$run/STATUS")
  case "$detail" in
    failed*) state=Failed ;;
    *_complete|builds_complete_request_evaluation_pending) state=Done ;;
    *) state=Running ;;
  esac
  detail=$(printf '%s' "$detail" | tr -cd '[:alnum:]_./ =-')
  done=0
  if [[ -r "$run/times.csv" ]]; then
    done=$(awk -F, '$4 ~ /^month_end_/ {n++} END{print n+0}' "$run/times.csv")
  fi
  printf 'CCP month-end comparison\t%s\t%s · %s close packages\n' "$state" "$detail" "$done"
}

dashboard_reporting_partitions() {
  local report="$1" root dir id state detail sort elapsed path started ended rows bytes sort_rows sort_runs
  root="$report"
  [[ ! -d "$report.attempt" ]] || root="$report.attempt"
  [[ -f "$root/reporting_partitions.tsv" ]] || return 0
  while IFS=$'\t' read -r id dir; do
    [[ "$id" =~ ^[0-9]+$ && "$dir" == "partitions/$id" ]] || continue
    path="$root/$dir"
    state=Queued; detail='—'; sort=Queued; elapsed='—'
    if [[ -f "$path/FAILED" ]]; then
      state=Failed
    elif [[ -f "$path/EXTRACT_COMPLETE" ]]; then
      state=Done
      rows=$(sed -nE 's/^RESULT step=5v .* records_read=([0-9]+).*/\1/p' "$root/extract-$id.log" 2>/dev/null | tail -1 || true)
      if [[ -n "$rows" ]]; then detail="$rows input rows"; fi
    elif [[ -f "$root/FAILED" ]]; then
      state=Stopped
    elif [[ -f "$path/STARTED" ]]; then
      state=Running
    fi
    if [[ -f "$path/STARTED" ]]; then
      started=$(dashboard_mtime "$path/STARTED")
      case "$state" in
        Done) ended=$(dashboard_mtime "$path/EXTRACT_COMPLETE") ;;
        Failed) ended=$(dashboard_mtime "$path/FAILED") ;;
        Stopped) ended=$(dashboard_mtime "$root/FAILED") ;;
        *) ended=$(date +%s) ;;
      esac
      if [[ "$started" =~ ^[0-9]+$ && "$ended" =~ ^[0-9]+$ && "$ended" -ge "$started" ]]; then
        elapsed=$(dashboard_hms "$((ended - started))")
      fi
    fi
    if [[ -f "$root/sort-$id.complete" ]]; then
      sort=Done
      if IFS=, read -r sort_rows bytes sort_runs < "$root/sort-$id.complete" &&
        [[ "$sort_rows" =~ ^[0-9]+$ && "$sort_runs" =~ ^[0-9]+$ ]]; then
        [[ "$detail" == '—' ]] && detail='' || detail+=" · "
        detail+="$sort_rows partial rows · $sort_runs sort runs"
      fi
    elif [[ -f "$root/sort-$id.failed" ]]; then sort=Failed
    elif [[ -f "$root/sort-$id.started" ]]; then
      sort=Running
      [[ ! -f "$root/FAILED" ]] || sort=Stopped
    elif [[ "$state" == Done && ! -s "$path/spill_all.csv" ]]; then sort='No partials'
    elif [[ -f "$report/REPORT_COMPLETE" ]]; then sort=Done
    elif [[ -f "$root/FAILED" ]]; then sort=Stopped
    elif [[ -f "$root/reduce.log" && ! -f "$root/PARTITION_SORTS_READY" ]]; then sort='Unreported'
    fi
    if [[ -s "$path/spill_all.csv" ]]; then
      bytes=$(du -h "$path/spill_all.csv" | awk '{print $1}')
      if [[ "$detail" == '—' ]]; then detail="$bytes of partials"; else detail="$detail · $bytes of partials"; fi
    fi
    if [[ "$state" == Running && -s "$path/vendor_temporal_cuts.csv" ]]; then
      bytes=$(du -h "$path/vendor_temporal_cuts.csv" | awk '{print $1}')
      [[ "$detail" == '—' ]] && detail='' || detail+=" · "
      detail+="Temporal cuts written: $bytes"
    fi
    printf 'IPID partition %s\t%s\t%s\t%s\t%s\n' "$id" "$state" "$sort" "$elapsed" "$detail"
  done < "$root/reporting_partitions.tsv"
}

dashboard_mtime() {
  local seconds
  if seconds=$(command stat -f %m "$1" 2>/dev/null); then printf '%s\n' "$seconds"
  else command stat -c %Y "$1" 2>/dev/null || true
  fi
}

dashboard_reporting_processes() {
  local report="$1" root="$1" state elapsed='—' detail='Merges sorted partition partials' started ended rows planned i has_plan=0
  [[ ! -d "$report.attempt" ]] || root="$report.attempt"
  if [[ -f "$root/reporting_partitions.tsv" ]]; then
    dashboard_reporting_partitions "$report"
  else
    state=Queued
    if [[ -f "$root/EXTRACT_COMPLETE" ]]; then state=Done
    elif [[ -f "$root/FAILED" ]]; then state=Failed
    elif [[ -f "$root/extract.log" ]]; then state=Running
    fi
    planned=$(dashboard_planned_ranges)
    if [[ "$state" == Queued && -n "$planned" ]]; then
      for ((i = 0; i < planned; i++)); do printf 'IPID partition %s\tQueued\tQueued\t—\tPlanned from the launch receipt\n' "$i"; done
      has_plan=1
    else printf 'Extract\t%s\t—\t—\t—\n' "$state"; fi
    detail='Sorts and reduces extract partials'
  fi
  state=Queued
  if [[ -f "$report/REPORT_COMPLETE" ]]; then state=Done
  elif [[ -f "$root/reduce.log" ]]; then
    state=Running
    [[ ! -f "$root/FAILED" ]] || state=Failed
    if [[ -f "$root/reporting_partitions.tsv" && ! -f "$root/REDUCE_MERGE_STARTED" ]]; then
      if [[ "$state" == Failed && -f "$root/PARTITION_SORTS_READY" ]]; then state=Stopped
      elif [[ -f "$root/PARTITION_SORTS_READY" ]]; then state=Queued
      elif [[ "$state" == Running ]]; then state='Unreported'; detail='This run has no merge-start receipt'
      fi
    fi
  elif [[ -f "$root/FAILED" ]]; then state=Stopped
  fi
  if [[ -f "$root/REDUCE_MERGE_STARTED" ]]; then
    started=$(dashboard_mtime "$root/REDUCE_MERGE_STARTED")
    case "$state" in
      Done) ended=$(dashboard_mtime "$report/REPORT_COMPLETE") ;;
      Failed) ended=$(dashboard_mtime "$root/FAILED") ;;
      *) ended=$(date +%s) ;;
    esac
    if [[ "$started" =~ ^[0-9]+$ && "$ended" =~ ^[0-9]+$ && "$ended" -ge "$started" ]]; then
      elapsed=$(dashboard_hms "$((ended - started))")
    fi
  fi
  if [[ "$state" == Done ]]; then
    rows=$(awk -F, '$1=="output_rows"{print $2}' "$root/reduce_metrics.csv" 2>/dev/null || true)
    if [[ "$rows" =~ ^[0-9]+$ ]]; then detail="$rows reduced output rows"; fi
  fi
  if [[ -f "$root/reporting_partitions.tsv" ]] || (( has_plan )); then
    printf 'Cross-partition reduce\t%s\t—\t%s\t%s\n' "$state" "$elapsed" "$detail"
  else
    printf 'Reduce\t%s\t—\t%s\t%s\n' "$state" "$elapsed" "$detail"
  fi
}

# Number of IPID ranges (extract processes) planned for an unattended run, from launch_receipt.txt; blank if unknown.
dashboard_planned_ranges() {
  local n
  n=$(sed -n 's/^ranges=//p' "${VA_RUN_ROOT:-/dev/null}/launch_receipt.txt" 2>/dev/null | head -n 1 || true)
  [[ "$n" =~ ^[1-9][0-9]*$ ]] && printf '%s' "$n"
  return 0
}

dashboard_btime() {   # file creation time (epoch seconds); a log is created when its process is launched
  local seconds
  if seconds=$(command stat -f %B "$1" 2>/dev/null) && [[ "$seconds" =~ ^[1-9][0-9]*$ ]]; then printf '%s\n' "$seconds"
  else command stat -c %W "$1" 2>/dev/null || true
  fi
}

# Reporting timeline: one line per process, label<TAB>state<TAB>start<TAB>end (epoch seconds; blank while queued).
# Extracts are one process per IPID range (all fiscal years in the window); the views (5w A-G, R) and the cross-vendor
# reduce (5r) are separate processes that all start when the extracts commit. Start times: extract = its STARTED receipt
# (written after job-slot admission); view and reduce = log creation (launch, so it includes any slot wait). End = its
# commit receipt, or now while running. Read-only.
dashboard_reporting_timeline() {
  local report="$1" root="$1" now id dir path s e st v log done_f
  [[ ! -d "$report.attempt" ]] || root="$report.attempt"
  now=$(date +%s)
  if [[ -f "$root/reporting_partitions.tsv" ]]; then
    while IFS=$'\t' read -r id dir; do
      [[ "$id" =~ ^[0-9]+$ ]] || continue
      path="$root/$dir"; s=''; e=''; st=Queued
      if [[ -f "$path/STARTED" ]]; then
        s=$(dashboard_mtime "$path/STARTED"); e="$now"; st=Running
        if [[ -f "$path/EXTRACT_COMPLETE" ]]; then e=$(dashboard_mtime "$path/EXTRACT_COMPLETE"); st=Done
        elif [[ -f "$path/FAILED" ]]; then e=$(dashboard_mtime "$path/FAILED"); st=Failed; fi
      fi
      printf 'Extract %s\t%s\t%s\t%s\n' "$id" "$st" "$s" "$e"
    done < "$root/reporting_partitions.tsv"
  else
    local planned i; planned=$(dashboard_planned_ranges)
    for ((i = 0; i < ${planned:-0}; i++)); do printf 'Extract %s\tQueued\t\t\n' "$i"; done
  fi
  # Without partitions (planned or started) there are no partitioned views to draw.
  [[ -f "$root/reporting_partitions.tsv" || -n "$(dashboard_planned_ranges)" ]] || return 0
  for v in A B C D E F G R; do
    log="$root/view-$v.log"; s=''; e=''; st=Queued
    # E and R are retired in the day-one flow: draw them only when an earlier run left their files.
    if [[ "$v" == E || "$v" == R ]] && [[ ! -f "$log" && ! -f "$root/VIEW_${v}_COMPLETE" && ! -f "$report/VIEW_${v}_COMPLETE" ]]; then continue; fi
    if [[ -f "$log" ]]; then
      s=$(dashboard_btime "$log"); e="$now"; st=Running
      done_f="$root/VIEW_${v}_COMPLETE"; [[ -f "$done_f" ]] || done_f="$report/VIEW_${v}_COMPLETE"
      if [[ -f "$done_f" ]]; then e=$(dashboard_mtime "$done_f"); st=Done
      elif [[ -f "$root/FAILED" ]]; then e=$(dashboard_mtime "$root/FAILED"); st=Failed; fi
    fi
    printf 'View %s (5w)\t%s\t%s\t%s\n' "$v" "$st" "$s" "$e"
  done
  log="$root/reduce.log"; s=''; e=''; st=Queued
  if [[ -f "$log" && -f "$root/reporting_partitions.tsv" ]]; then
    s=$(dashboard_btime "$log"); e="$now"; st=Running
    done_f="$root/REPORT_COMPLETE"; [[ -f "$done_f" ]] || done_f="$report/REPORT_COMPLETE"
    if [[ -f "$done_f" ]]; then e=$(dashboard_mtime "$done_f"); st=Done
    elif [[ -f "$root/FAILED" ]]; then e=$(dashboard_mtime "$root/FAILED"); st=Failed; fi
  fi
  printf 'Cross-vendor reduce (5r)\t%s\t%s\t%s\n' "$st" "$s" "$e"
}

# Reads the timeline on stdin, prints "window_seconds<TAB>peak_concurrent<TAB>started<TAB>total" (the peak counts processes
# that were running at the same moment, from their start and end times).
dashboard_timeline_summary() {
  awk -F'\t' '
    { n++ }
    $3 ~ /^[0-9]+$/ && $4 ~ /^[0-9]+$/ {
      k++; ev[k * 2 - 1] = $3 * 2 + 1; ev[k * 2] = $4 * 2   # at equal times an end sorts before a start
      if (lo == "" || $3 < lo) lo = $3
      if ($4 > hi) hi = $4
    }
    END {
      m = k * 2
      for (i = 1; i <= m; i++) for (j = i + 1; j <= m; j++) if (ev[j] < ev[i]) { t = ev[i]; ev[i] = ev[j]; ev[j] = t }
      cur = 0; peak = 0
      for (i = 1; i <= m; i++) { if (ev[i] % 2 == 1) { cur++; if (cur > peak) peak = cur } else cur-- }
      printf "%d\t%d\t%d\t%d\n", (k ? hi - lo : 0), peak, k, n
    }'
}

dashboard_terminal_reporting() {
  local root label state sort elapsed detail
  root=$(dashboard_report_root "$1")
  [[ -n "${VA_REPORT_RUN:-}" || -d "$root" || -d "$root.attempt" ]] || return 0
  printf '\nReporting\n'
  printf '  %-25s %-19s %-14s %-9s %s\n' Process Status 'Partial sort' Elapsed Details
  while IFS=$'\t' read -r label state sort elapsed detail; do
    printf '  %-25s %-19s %-14s %-9s %s\n' "$label" "$state" "$sort" "$elapsed" "$detail"
  done < <(dashboard_reporting_processes "$root")
  local tl win peak started total
  tl=$(dashboard_reporting_timeline "$root")
  IFS=$'\t' read -r win peak started total < <(dashboard_timeline_summary <<<"$tl")
  if (( started > 0 )); then
    printf '\n  Timeline (%s window, peak %s processes at once, %s of %s started)\n' "$(dashboard_hms "$win")" "$peak" "$started" "$total"
    awk -F'\t' -v w=40 '
      { L[NR] = $1; S[NR] = $2; B[NR] = $3; E[NR] = $4
        if ($3 ~ /^[0-9]+$/) { if (lo == "" || $3 < lo) lo = $3; if ($4 > hi) hi = $4 } }
      END { span = hi - lo; if (span < 1) span = 1
        for (i = 1; i <= NR; i++) {
          bar = ""; for (c = 0; c < w; c++) bar = bar " "
          if (B[i] ~ /^[0-9]+$/) {
            a = int((B[i] - lo) * w / span); z = int((E[i] - lo) * w / span); if (z <= a) z = a + 1; if (z > w) z = w
            bar = ""; for (c = 0; c < w; c++) bar = bar ((c >= a && c < z) ? "#" : ".")
            off = sprintf("+%d:%02d", (B[i] - lo) / 60, (B[i] - lo) % 60)
          } else off = "-"
          printf "  %-25s %-8s %-7s |%s|\n", L[i], S[i], off, bar
        } }' <<<"$tl"
  fi
}

dashboard_lifecycle() {
  local wall="${1:-/dev/null}" markers="$2" years="$3" output="$4"
  local synthetic="${VA_SYNTHETIC_RUN:-}" aim="${VA_AIM_RUN:-}" cleanup="${VA_CLEANUP_RUN:-}"
  local state detail step events='' year report count=0 total=0
  dashboard_run_stages
  dashboard_ccp_status
  if [[ -n "$synthetic" ]]; then
    state=Queued; detail=''
    step=$(cat "$synthetic/STATUS" 2>/dev/null || true)
    case "$step" in
      generate) state=Running; detail='Generating source records' ;;
      early_inspection|later_inspection|source_assessment) state=Running; detail='Checking generated inputs' ;;
    esac
    if [[ -s "$synthetic/generated_input_sha256.txt" || -s "$synthetic/CORPUS_EVALUATED" ]]; then
      state=Done; detail=''
    fi
    if [[ -f "$synthetic/FAILED" && "$state" != Done ]]; then state=Failed; fi
    printf 'Synthetic generation\t%s\t%s\n' "$state" "$detail"
  fi

  if [[ "${VA_DASHBOARD_CORPUS:-1}" != 0 ]]; then
    [[ -r "$wall" ]] && events=$(awk -F, 'NF >= 3 && $1 ~ /^[a-z_0-9]+$/ { print $1 }' "$wall")
    state=Queued
    if [[ "$events" == *corpus_start* ]]; then state=Running; fi
    if [[ "$events" == *$'\n'corpus_end || "$events" == corpus_end ]]; then state=Done; fi
    if [[ -n "$markers" ]] && compgen -G "$markers/*.fail" >/dev/null; then state=Failed; fi
    if [[ "$events" == *corpus_end_FAILED* ]]; then state=Failed; fi
    printf 'SJE generation and posting\t%s\t%s\n' "$state" 'Includes financial controls'

    state=Queued
    if [[ "$events" == *views_start* ]]; then state=Running; fi
    if [[ "$events" == *views_end* ]]; then state=Done; fi
    if [[ -n "$markers" && -f "$markers/views.fail" ]]; then state=Failed; fi
    printf 'Cross-year reporting\t%s\t%s\n' "$state" 'SJE views'

    if [[ -r "$wall" ]] && grep -q ' il_layout=expanded' "$wall"; then
      state=Queued
      for year in ${years//,/ }; do
        total=$((total + 1))
        if [[ -s "$output/IL_CONTROLS/FY$year/REPORT_COMPLETE" ]]; then count=$((count + 1)); fi
      done
      if [[ "$events" == *il_controls_start* ]]; then state=Running; fi
      if (( total > 0 && count == total )); then state=Done; fi
      if [[ -n "$markers" ]] && compgen -G "$markers/il_controls_*.fail" >/dev/null; then state=Failed; fi
      printf 'Expanded ledger checksums\t%s\t%d of %d years verified\n' "$state" "$count" "$total"
    fi
    if [[ "$events" == *synthetic_financial_checks_start* ]]; then
      state=Running
      if [[ "$events" == *synthetic_financial_checks_end* ]]; then
        state=Done
      elif [[ "$events" == *corpus_end_FAILED* ]]; then
        state=Failed
      fi
      printf 'Source financial controls\t%s\t%s\n' "$state" 'Reconciliation to generated inputs'
    fi
    report=$(dashboard_report_root "$output")
    if [[ -n "${VA_REPORT_RUN:-}" || -d "$report" || -d "$report.attempt" ||
          -f "${output%/*}/RUN_STATUS" ]]; then
      state=Queued
      if [[ -f "${report%/*}/admission.txt" && -f "${report%/*}/STATUS" ]]; then
        case "$(cat "${report%/*}/STATUS")" in
          recovery) state=Running ;;
          "failed recovery "*) state=Failed ;;
        esac
      fi
      if [[ -f "$report.attempt/extract.log" || -f "$report.attempt/reporting_partitions.tsv" ||
            -f "$report.attempt/reduce.log" ]]; then state=Running; fi
      if [[ -f "$report.attempt/FAILED" ]]; then state=Failed; fi
      if [[ -s "$report/REPORT_COMPLETE" ]]; then state=Done; fi
      printf 'General reporting\t%s\t\n' "$state"
    fi
  fi

  if [[ -n "$aim" ]]; then
    state=Queued; detail=''
    step=$(cat "$aim/STATUS" 2>/dev/null || true)
    case "$step" in
      financial_[0-9][0-9]) state=Running; detail="FY20${step#financial_}" ;;
      sorts_finishing) state=Running; detail='Finishing preparation' ;;
      aim_validation) state=Running; detail='Validating AIM outputs' ;;
      complete) state=Done ;;
    esac
    if [[ -f "$aim/FAILED" ]]; then state=Failed; fi
    printf 'AIM\t%s\t%s\n' "$state" "$detail"
  fi

  if [[ -n "$cleanup" ]]; then
    state=Queued
    if [[ -f "$cleanup/cleanup_inputs.tsv" ]]; then state=Running; fi
    if [[ -s "$cleanup/CLEANUP_COMPLETE" ]]; then state=Done; fi
    if [[ -f "$cleanup/FAILED" ]]; then state=Failed; fi
    printf 'Post-AIM cleanup\t%s\t%s\n' "$state" 'Superseded generations'
  fi
}

# VA_RUN_ROOT (exported by run_unattended.sh) selects an unattended run: monitor its stages and report, not the legacy corpus logs.
if [[ -n "${VA_RUN_ROOT:-}" ]]; then
  : "${VA_REPORT_RUN:=$VA_RUN_ROOT/report/run}"; export VA_REPORT_RUN
  : "${VA_DASHBOARD_CORPUS:=0}"; export VA_DASHBOARD_CORPUS
fi

[[ "${BASH_SOURCE[0]}" == "$0" ]] || return 0

L="${VA_LOGS:-$HOME/workspace/va_fresh_logs}"; O="${VA_OUT:-$HOME/workspace/va_fresh_root/output_full}"   # VA_LOGS / VA_OUT override for a test root
N="${1:-30}"

# stat <logfile> <step>  ->  sets ST (none|run|ok|fail), SV (seconds, or rc for fail), RI/RO (records_read / records_written)
stat() {
  local f="$1" s="$2" res st t0 now
  ST=none; SV=0; RI=0; RO=0
  [[ -f "$f" ]] || return
  res=$(grep -E "RESULT step=$s year=[0-9]+ quarter" "$f" | tail -n 1)
  if [[ -n "$res" ]]; then
    local rc; rc=$(sed -nE 's/.*[ ]rc=([0-9]+).*/\1/p' <<<"$res")
    if [[ "$rc" == "0" ]]; then
      ST=ok; SV=$(sed -nE 's/.*elapsed_s=([0-9]+).*/\1/p' <<<"$res")
      RI=$(sed -nE 's/.*records_read=([0-9]+).*/\1/p' <<<"$res"); RI="${RI:-0}"
      RO=$(sed -nE 's/.*records_written=([0-9]+).*/\1/p' <<<"$res"); RO="${RO:-0}"
    else ST=fail; SV=$rc; fi
    return
  fi
  st=$(grep -E "START +step=$s +year=" "$f" | tail -n 1)
  if [[ -n "$st" ]]; then
    t0=$(date -j -f '%Y-%m-%d %H:%M:%S' "$(sed -nE 's/^\[([0-9-]+ [0-9:]+)\].*/\1/p' <<<"$st")" +%s 2>/dev/null)
    now=$(date +%s); ST=run; SV=$(( now - ${t0:-$now} ))
  fi
}
fmt_ms() { printf '%d:%02d' $(( $1 / 60 )) $(( $1 % 60 )); }
fmt_hm() { printf '%dh%02dm' $(( $1 / 3600 )) $(( ($1 % 3600) / 60 )); }
fmt_n() {  # compact row count: 364142 -> 364k, 9307494 -> 9.3M
  if (( $1 >= 1000000 )); then awk -v n="$1" 'BEGIN{printf "%.1fM", n/1000000}'
  elif (( $1 >= 1000 )); then printf '%dk' $(( $1 / 1000 ))
  else printf '%d' "$1"; fi
}
rcell() {  # rows cell for the current ST/RI/RO: "in>out", or just "out" when the step reports no input count
  [[ "$ST" == ok ]] || { printf '-'; return; }
  if (( RI > 0 )); then printf '%s>%s' "$(fmt_n "$RI")" "$(fmt_n "$RO")"; else fmt_n "$RO"; fi
}
cell() {  # prints the cell text for the current ST/SV
  case "$ST" in
    ok) printf '%ds ok' "$SV" ;;
    run) printf 'RUN %s' "$(fmt_ms "$SV")" ;;
    fail) printf 'FAIL rc=%s' "$SV" ;;
    *) printf '-' ;;
  esac
}

STEPS=(ttl 2p 2m 3 20 21)
while true; do
  W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1)
  M=''
  if [[ -n "$W" ]]; then M="$L/markers_${W##*corpus_wallclock_}"; M="${M%.csv}"; fi
  YEARS=$(sed -nE 's/^# years=([0-9,]+).*/\1/p' "$W" 2>/dev/null)
  YEARS="${YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  LANES=$(sed -nE 's/^# years=.* lanes=([0-9]+).*/\1/p' "$W" 2>/dev/null); LANES="${LANES:-4}"
  CW=$(sed -nE 's/^# chain_width=([0-9]+).*/\1/p' "$W" 2>/dev/null); CW="${CW:-1}"
  now=$(date +%s)

  # ── collect every year's six steps first (ST/SV per step), so the table and the projection use one snapshot ──
  yl=(); i=0
  for y in ${YEARS//,/ }; do
    yl[i]="$y"
    for k in 0 1 2 3 4 5; do
      if (( k < 3 )); then stat "$L/run2_prep_fy$y.log" "${STEPS[k]}"; else stat "$L/run2_chain_fy$y.log" "${STEPS[k]}"; fi
      SS[i*6+k]="$ST"; SSV[i*6+k]="$SV"; SRI[i*6+k]="$RI"; SRO[i*6+k]="$RO"
    done
    i=$((i+1))
  done
  ntot=$i

  # ── per-step reference time: mean of the last 3 completed years ──
  for k in 0 1 2 3 4 5; do
    sum=0; cnt=0
    for (( j=ntot-1; j>=0 && cnt<3; j-- )); do
      if [[ "${SS[j*6+k]}" == ok ]]; then sum=$(( sum + SSV[j*6+k] )); cnt=$((cnt+1)); fi
    done
    (( cnt > 0 )) && REF[k]=$(( sum / cnt )) || REF[k]=0
    NREF[k]=$cnt
  done

  # ── remaining work ──
  je_rem=0; post_rem=0; known=1
  for (( j=0; j<ntot; j++ )); do
    for k in 0 1 2 3 4 5; do
      case "${SS[j*6+k]}" in
        ok) rem=0 ;;
        run) rem=$(( REF[k] - SSV[j*6+k] )); (( rem < 0 )) && rem=0 ;;
        *) rem=${REF[k]} ;;
      esac
      (( NREF[k] == 0 )) && [[ "${SS[j*6+k]}" != ok ]] && known=0
      if (( k < 3 )); then je_rem=$(( je_rem + rem )); else post_rem=$(( post_rem + rem )); fi
    done
  done
  post_year=$(( REF[3] + REF[4] + REF[5] ))
  # observed chain wall per finished year (non-engine overhead included); mean of the last 3
  cw_sum=0; cw_cnt=0
  for (( j=ntot-1; j>=0 && cw_cnt<3; j-- )); do
    cs=$(awk -F, -v k="chain_start_fy${yl[j]}" '$1==k{print $2}' "$W" 2>/dev/null)
    ce=$(awk -F, -v k="chain_end_fy${yl[j]}" '$1==k{print $2}' "$W" 2>/dev/null)
    if [[ -n "$cs" && -n "$ce" ]]; then cw_sum=$(( cw_sum + ce - cs )); cw_cnt=$((cw_cnt+1)); fi
  done
  (( cw_cnt > 0 )) && post_year=$(( cw_sum / cw_cnt ))
  chain_left=0
  for (( j=0; j<ntot; j++ )); do [[ "${SS[j*6+5]}" == ok ]] || chain_left=$((chain_left+1)); done
  post_rem=$(( chain_left * post_year / CW ))
  je_fin=$(( je_rem / LANES + post_year ))
  eta=$post_rem; (( je_fin > eta )) && eta=$je_fin

  clear
  while IFS=$'\t' read -r label seconds; do
    printf '%-36s %s\n' "$label" "$(dashboard_hms "$seconds")"
  done < <(dashboard_clocks "$W" "$O" "$now")
  if [[ -n "${VA_SYNTHETIC_RUN:-}" ]]; then
    printf 'Synthetic preparation\n'
    while IFS=$'\t' read -r label state; do
      printf '  %-27s %s\n' "$label" "$state"
    done < <(dashboard_synthetic)
    printf '\n'
  fi
  if [[ -n "${VA_RUN_ROOT:-}" ]]; then
    dashboard_run_facts | awk -F'\t' '
      $1 ~ /^meta:/ && $2 != "" { m = m (m ? "  " : "") substr($1, 6) "=" $2 }
      $1 ~ /^card:/ { c = c (c ? "  " : "") substr($1, 6) "=" $2 }
      END { print m; print c }'
  fi
  printf 'Run stages\n'
  while IFS=$'\t' read -r label state detail; do
    printf '  %-27s %-8s %s\n' "$label" "$state" "$detail"
  done < <(dashboard_lifecycle "$W" "$M" "$YEARS" "$O")
  printf '\n'
  if [[ "${VA_DASHBOARD_CORPUS:-1}" == 0 || -z "$W" ]]; then
    dashboard_terminal_reporting "$O"
    [[ "$N" == 0 ]] && break
    sleep "$N"
    continue
  fi
  # read parallelism config from wallclock header
  printf '=== VA full corpus   %s   corpus process: %s ===\n' "$(date '+%H:%M:%S')" \
    "$(pgrep -f run_full_corpus.sh >/dev/null && echo ALIVE || echo STOPPED)"
  printf '    parallelism: JE gen lanes=%s  chain width=%s  cpus=%s slots=%s\n\n' \
    "$LANES" "$CW" \
    "$(sed -nE 's/^# .* cpus=([0-9]+) .*/\1/p' "$W" 2>/dev/null || echo '?')" \
    "$(sed -nE 's/^# .* shared_slots=([0-9]+).*/\1/p' "$W" 2>/dev/null || echo '?')"

  printf '%-6s | %-11s %-11s %-11s | %-11s %-11s %-11s | %s\n' YEAR 'APA ttl' 'PO 2p' 'Merge 2m' 'Post 3' 'GL 20' 'Perm 21' STATE
  nprep=0; nchain=0; grows=0
  for (( j=0; j<ntot; j++ )); do
    y="${yl[j]}"; rtot=0
    for k in 0 1 2 3 4 5; do
      ST="${SS[j*6+k]}"; SV="${SSV[j*6+k]}"; RI="${SRI[j*6+k]}"; RO="${SRO[j*6+k]}"
      [[ "$ST" == ok ]] && rtot=$(( rtot + RI + RO ))
    done

    # state
    state="waiting"
    [[ -f "$L/run2_prep_fy$y.log" ]] && state="SJE gen"
    [[ -f "$M/prep_$y.ok" ]] && { state="SJEs done"; nprep=$((nprep+1)); }
    [[ -f "$L/run2_chain_fy$y.log" ]] && state="Posting"
    [[ -f "$M/chain_$y.ok" ]] && { state="posted"; nchain=$((nchain+1)); }
    [[ -f "$M/prep_$y.fail" || -f "$M/chain_$y.fail" || -f "$M/il_controls_$y.fail" ]] && state="FAILED"


    printf 'FY20%s | ' "$y"
    for k in 0 1 2 3 4 5; do
      [[ "$k" != 3 ]] || printf '| '
      ST="${SS[j*6+k]}"; SV="${SSV[j*6+k]}"
      printf '%-12s' "$(cell)"
    done
    printf '| %s\n' "$state"
    grows=$(( grows + rtot ))
  done

  printf '\n'

  # ── 5v cross-year views (non-expanded runs) ──
  stat "$L/run2_views.log" 5v; vst="$ST"
  vcell="$(cell)"; vtot=0
  if [[ "$ST" == ok ]]; then
    vtot=$(( RI + RO )); grows=$(( grows + vtot ))
    vres=$(grep -E "RESULT step=5v year=[0-9]+ rc=" "$L/run2_views.log" 2>/dev/null | tail -n 1)
    vdet=""
    for key in view_monthly view_vendor view_agency_commodity view_agency_payment; do
      n=$(sed -nE "s/.*[ ]${key}=([0-9]+).*/\1/p" <<<"$vres"); [[ -n "$n" ]] && vdet="$vdet ${key#view_}=$(fmt_n "$n")"
    done
  fi
  printf 'VIEWS  | %-10s (5v, all %s years: one cross-year pass)%s\n' "$vcell" "$ntot" "$( [[ "$vst" == none ]] && echo '  - waiting for every prep.ok' )"
  (( vtot > 0 )) && printf '       | %s%s\n' "$vdet" "   (total $(fmt_n "$vtot"))"
  echo
  case "$vst" in none) vword=waiting ;; run) vword=running ;; ok) vword=done ;; fail) vword=FAILED ;; esac
  echo "JE gen: $nprep/$ntot   posting: $nchain/$ntot   5v: $vword"
  dashboard_terminal_reporting "$O"
  echo "rows handled (read+written, all finished steps): $(printf '%s' "$grows" | awk '{s=$1; o=""; while (length(s)>3) {o="," substr(s,length(s)-2) o; s=substr(s,1,length(s)-3)} print s o}')"
  if (( nchain == ntot )) && [[ "$vst" != none ]]; then
    case "$vst" in
      run) echo "projection: all years posted; cross-year SJE views running" ;;
      ok)  echo "projection: all years posted; cross-year SJE views done" ;;
      *)   echo "projection: all years posted; 5v $vst" ;;
    esac
  elif (( known == 0 )); then
    echo "projection: not enough completed steps yet"
  else
    echo "projection (rough): JE gen ~$(date -r $(( now + je_rem / LANES )) +%H:%M)   posting ~$(date -r $(( now + eta )) +%H:%M)   (about $(fmt_hm "$eta") from now)"
  fi
  echo "launch retries: $(cat "$L"/run2_*.log 2>/dev/null | grep -c 'RETRY ')    fail markers: $(find "$M" -name '*.fail' 2>/dev/null | wc -l | tr -d ' ')"
  echo "output: $(du -sh "$O" 2>/dev/null | cut -f1)    free: $(df -h "$HOME" | awk 'NR==2{print $4}')    $(uptime | sed 's/.*load/load/')    java: $(pgrep -f 'java.*sbt' | wc -l | tr -d ' ')"
  [[ "$N" == "0" ]] && break
  sleep "$N"
done
