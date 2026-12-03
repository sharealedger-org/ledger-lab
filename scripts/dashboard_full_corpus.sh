#!/usr/bin/env bash
# Unified entry point: automatically displays the prepared derived baseline when
# present. --derived [root] [seconds] selects it explicitly; --legacy [seconds]
# selects the original full-corpus display. VA_LOGS/VA_OUT also select legacy.
# The default refresh interval remains 30 seconds; derived interval 0 renders once.
dashboard_repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
derived_root="$dashboard_repo/session-run.tmp/phase2_derived_baseline_v1"
if [[ -d "$dashboard_repo/session-run.tmp/phase2_derived_baseline.current" ]]; then
  derived_root="$(cd "$dashboard_repo/session-run.tmp/phase2_derived_baseline.current" && pwd -P)"
fi
case "${1:-}" in
  --derived)
    shift
    if [[ "${1:-}" == /* ]]; then derived_root="$1"; shift; fi
    exec bash "$dashboard_repo/scripts/dashboard_phase2_derived.sh" "$derived_root" "${1:-30}"
    ;;
  --legacy) shift ;;
  *)
    if [[ -z "${VA_LOGS:-}" && -z "${VA_OUT:-}" && -f "$derived_root/STATUS" ]]; then
      exec bash "$dashboard_repo/scripts/dashboard_phase2_derived.sh" "$derived_root" "${1:-30}"
    fi
    ;;
esac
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
  M=$(ls -dt "$L"/markers_* 2>/dev/null | head -n 1)
  W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1)
  YEARS=$(sed -nE 's/^# years=([0-9,]+).*/\1/p' "$W" 2>/dev/null)
  YEARS="${YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  LANES=$(sed -nE 's/^# years=.* lanes=([0-9]+).*/\1/p' "$W" 2>/dev/null); LANES="${LANES:-4}"
  CW=$(sed -nE 's/^# chain_width=([0-9]+).*/\1/p' "$W" 2>/dev/null); CW="${CW:-1}"
  T0=$(awk -F, '$1=="corpus_start"{print $2}' "$W" 2>/dev/null); now=$(date +%s)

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
  # read parallelism config from wallclock header
  rtsw=$(sed -nE 's/^# .* report_sort_width=([0-9]+).*/\1/p' "$W" 2>/dev/null || true); rtsw="${rtsw:-1}"
  printf '=== VA full corpus   %s   elapsed %s   corpus process: %s ===\n' "$(date '+%H:%M:%S')" \
    "$(awk -v e=$(( now - ${T0:-$now} )) 'BEGIN{printf "%d:%02d:%02d", e/3600, (e%3600)/60, e%60}')" \
    "$(pgrep -f run_full_corpus.sh >/dev/null && echo ALIVE || echo STOPPED)"
  printf '    parallelism: JE gen lanes=%s  chain width=%s  rpt sort width=%s  rpt workers=%s  cpus=%s slots=%s\n\n' \
    "$LANES" "$CW" "$rtsw" \
    "$(sed -nE 's/^# expanded_report_workers=([0-9]+).*/\1/p' "$W" 2>/dev/null || echo '-')" \
    "$(sed -nE 's/^# .* cpus=([0-9]+) .*/\1/p' "$W" 2>/dev/null || echo '?')" \
    "$(sed -nE 's/^# .* shared_slots=([0-9]+).*/\1/p' "$W" 2>/dev/null || echo '?')"

  # compound timing helpers: sum seconds across a range of step indices
  # Vocabulary matches individual step cells and sort cell:
  #   done    → "Ns ok"   (total elapsed seconds across all sub-steps)
  #   running → "RUN M:SS"
  #   failed  → "FAILED"
  #   waiting → "-"
  compound_cell() {   # j start end
    local j=$1 k_start=$2 k_end=$3
    local tot=0 any_run=0 any_ok=0 any_fail=0 any_none=0
    for (( k=k_start; k<=k_end; k++ )); do
      local st="${SS[j*6+k]}" sv="${SSV[j*6+k]}"
      case "$st" in
        ok)   tot=$(( tot + sv )); any_ok=1 ;;
        run)  tot=$(( tot + sv )); any_run=1 ;;
        fail) any_fail=1 ;;
        none) any_none=1 ;;
      esac
    done
    if   (( any_fail )); then printf '%-12s' 'FAILED'
    elif (( any_run  )); then printf '%-12s' "RUN $(fmt_ms $tot)"
    elif (( any_ok && !any_none )); then printf '%-12s' "${tot}s ok"
    else printf '%-12s' '-'
    fi
  }

  # ── Phase 1: year grid (while chains still running) ──────────────────────────
  # ── Phase 2: collapsed summary (once all chains done) ────────────────────────
  printf '%-6s | %-12s | %-12s | %-12s | %s\n' YEAR 'SJE gen' 'Post' 'Sort' 'STATE'
  printf -- '-------+--------------+--------------+--------------+---------------\n'
  nprep=0; nchain=0; nsorted=0; grows=0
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
    [[ "${SS[j*6+5]}" == ok ]] && { state="posted"; nchain=$((nchain+1)); }
    [[ -f "$M/prep_$y.fail" || -f "$M/chain_$y.fail" ]] && state="FAILED"

    # sort cell — same anatomy as SJE gen / Post cells: "Ns ok" / "RUN M:SS" / "FAIL" / "waiting"
    if [[ -f "$O/report_order/FY$y/SORT_COMPLETE" ]]; then
      rs=$(awk -F, -v k="report_sort_start_fy$y" '$1==k{print $2}' "$W" 2>/dev/null || true)
      re2=$(awk -F, -v k="report_sort_end_fy$y"   '$1==k{print $2}' "$W" 2>/dev/null || true)
      if [[ -n "$rs" && -n "$re2" ]]; then sort_cell="$(fmt_ms $(( re2 - rs ))) ok"
      else sort_cell="done"; fi
      nsorted=$((nsorted+1)); [[ "$state" == posted ]] && state="sorted"
    elif [[ -f "$M/report_sort_$y.fail" ]]; then
      sort_cell="FAIL"
    elif [[ -f "$L/run2_report_sort_fy$y.log" ]]; then
      rs=$(awk -F, -v k="report_sort_start_fy$y" '$1==k{print $2}' "$W" 2>/dev/null || true)
      sort_cell="RUN $(fmt_ms $(( now - ${rs:-$now} )))"; state="sorting"
    else
      sort_cell="-"
    fi

    # In phase 2 (all chains done), suppress year rows — just track counters
    if (( nchain == ntot && ntot > 0 )); then
      grows=$(( grows + rtot ))
      continue
    fi

    printf 'FY20%s | ' "$y"
    compound_cell $j 0 2   # SJE gen: ttl+2p+2m
    printf '| '
    compound_cell $j 3 5   # Post: 3+20+21
    printf '| %-12s | %s\n' "$sort_cell" "$state"
    grows=$(( grows + rtot ))
  done

  # Phase 2: replace year grid with one-line summary
  if (( nchain == ntot && ntot > 0 )); then
    printf 'ALL %d | SJE gen %-4s | Posting %-4s | Rpt sort %d/%d | all years posted\n' \
      "$ntot" "✓" "✓" "$nsorted" "$ntot"
  fi
  printf -- '-------+--------------+--------------+--------------+---------------\n'

  # ── reporting phase — same column frame as year rows ─────────────────────────
  # LABEL  | col-A (12)   | col-B (12)   | col-C (12)   | STATE
  # Each reporting sub-step occupies one row in that frame.
  # col-A = sort/extract  col-B = manifest/reduce  col-C = ranges/combine
  attempt="$O/REPORT.attempt"
  vs=$(awk -F, '$1=="views_start"{print $2}' "$W" 2>/dev/null || true)
  rpt_elapsed=""; [[ -n "$vs" ]] && { re=$(( now - vs )); rpt_elapsed="$(fmt_ms "$re")"; }

  # overall state
  rpt_state="-"
  [[ -f "$attempt/sort.log"          ]] && rpt_state="sort"
  [[ -f "$attempt/manifest.log"      ]] && rpt_state="manifest"
  [[ -f "$attempt/ranges.log"        ]] && rpt_state="ranges"
  [[ -d "$attempt/workers"           ]] && rpt_state="workers"
  [[ -f "$O/REPORT/EXTRACT_COMPLETE" ]] && rpt_state="extract done"
  [[ -f "$O/REPORT/REPORT_COMPLETE"  ]] && rpt_state="DONE"
  [[ -f "$M/views.fail"              ]] && rpt_state="FAILED"

  # scell <log-basename>  →  prints a 12-char fixed-width timing cell
  # "-" not started  |  "RUN M:SS" running  |  "Ns ok" done
  scell() {
    local log="$attempt/$1.log"
    if [[ ! -f "$log" ]]; then printf '%-12s' '-'; return; fi
    local secs; secs=$(awk '/real/{printf "%.0f",$1}' "$log" 2>/dev/null || true)
    if [[ -z "$secs" ]]; then
      local mt; mt=$(stat -f '%m' "$log" 2>/dev/null || date +%s)
      printf '%-12s' "RUN $(fmt_ms $(( now - mt )))"
    else printf '%-12s' "${secs}s ok"; fi
  }

  # wcell <worker-index> <phase>  →  prints a 12-char fixed-width timing cell
  wcell() {
    local wi="$1" phase="$2" wdir="$attempt/workers/$wi"
    local log="$attempt/${phase}_${wi}.log"
    local done_marker; [[ "$phase" == extract ]] && done_marker="$wdir/EXTRACT_COMPLETE" \
                                                 || done_marker="$wdir/REPORT_COMPLETE"
    if [[ -f "${done_marker:-/dev/null}" ]]; then
      local secs; secs=$(awk '/real/{printf "%.0f",$1}' "$log" 2>/dev/null || true)
      printf '%-12s' "${secs:+${secs}s ok}${secs:-done}"
    elif [[ -f "$log" ]]; then
      local mt; mt=$(stat -f '%m' "$log" 2>/dev/null || echo "$now")
      local sp; sp=$(grep -c 'spill' "$log" 2>/dev/null || true)
      local d=""; (( sp > 0 )) && d="+${sp}sp"
      printf '%-12s' "RUN $(fmt_ms $(( now - mt )))${d}"
    else printf '%-12s' '-'; fi
  }

  # fcell <filename>  →  prints a 12-char fixed-width file-present cell
  fcell() {
    local short="${1%.csv}"; short="${short#aim_}"
    [[ -f "$O/REPORT/$1" ]] && printf '%-12s' "✓ $short" || printf '%-12s' "- $short"
  }

  # worker count
  nworkers=$(sed -nE 's/^# expanded_report_workers=([0-9]+).*/\1/p' "$W" 2>/dev/null || true)
  nworkers="${nworkers:-0}"

  # Row 1: pre-worker pipeline  sort | manifest | ranges
  printf 'RPTING | '; scell sort; printf '| '; scell manifest; printf '| '; scell ranges
  printf '| %s\n' "$rpt_state${rpt_elapsed:+  $rpt_elapsed}"

  # Worker rows — same 3-cell frame as year rows.
  # 1-3 workers: each fills one cell; remainder padded with -.
  # 4 workers: two rows per phase: w0|w1|- then w2|w3|-
  if (( nworkers > 0 )); then
    for phase in extract reduce; do
      if (( nworkers <= 3 )); then
        printf '       | '
        for (( wi=0; wi<3; wi++ )); do
          (( wi < nworkers )) && wcell $wi $phase || printf '%-12s' '-'
          printf '| '
        done
        printf '%s\n' "$phase"
      else
        # row a: w0 | w1 | - | phase-a
        printf '       | '; wcell 0 $phase; printf '| '; wcell 1 $phase; printf '| %-12s | %s w0-w1\n' '-' "$phase"
        # row b: w2 | w3 | - | phase-b
        printf '       | '; wcell 2 $phase; printf '| '; wcell 3 $phase; printf '| %-12s | %s w2-w3\n' '-' "$phase"
      fi
    done
    printf '       | '; scell combine; printf '| %-12s | %-12s | combine\n' '-' '-'
  fi

  # Row: MILM output checklist  (5 files across 3+state columns, two rows of ~2-3 each)
  printf '       | '; fcell aim_summary.csv; printf '| '; fcell aim_by_agency.csv
  printf '| '; fcell aim_by_vendor.csv; printf '| MILM (1/2)\n'
  printf '       | '; fcell aim_tuples.csv; printf '| '; fcell aim_residuals.csv
  printf '| %-12s | MILM (2/2)\n' '-'

  printf -- '-------+--------------+--------------+--------------+---------------\n'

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
  echo "JE gen: $nprep/$ntot   posting: $nchain/$ntot   rpt sort: $nsorted/$ntot   reporting: $rpt_state   5v: $vword"
  echo "rows handled (read+written, all finished steps): $(printf '%s' "$grows" | awk '{s=$1; o=""; while (length(s)>3) {o="," substr(s,length(s)-2) o; s=substr(s,1,length(s)-3)} print s o}')"
  if (( nchain == ntot )) && [[ "$vst" != none ]]; then
    case "$vst" in
      run) echo "projection: all years posted; reporting running" ;;
      ok)  echo "projection: all years posted; reporting done" ;;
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
