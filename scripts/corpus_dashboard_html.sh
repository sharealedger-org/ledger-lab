#!/usr/bin/env bash
# corpus_dashboard_html.sh — write an HTML snapshot of the current full-corpus run.
#
# This is the PERMANENT repo dashboard. Do not create a new one — improve this one.
# See docs/CORPUS_DASHBOARD.md for the design contract and extension guide.
#
# Usage:
#   bash scripts/corpus_dashboard_html.sh           # writes corpus_dashboard.html
#   bash scripts/corpus_dashboard_html.sh --watch   # re-writes every 20s until Ctrl-C
#
# Open in VS Code:  right-click corpus_dashboard.html → Open with Live Preview
#                   or Cmd+Shift+P → "Simple Browser: Show" → paste the file path
# Terminal live dashboard (separate window):
#   bash scripts/dashboard_full_corpus.sh
#
# Layout (two phases — same file, CSS controls which section is visible):
#
#   PHASE 1 — while years are still running (NC < NT):
#     One table: Year | ttl | 2p | 2m | Post | GL | Perm | Sort | State | Progress
#     All seven step columns use the same cell anatomy (Ns ok / RUN M:SS / —).
#     Sort column shows timing from report_sort_start/end wallclock stamps.
#
#   PHASE 2 — once all chains complete (NC == NT):
#     Year grid collapses to a 3-line summary card (totals only).
#     Full real estate: Reporting detail (per-worker extract + reduce + combine)
#     + MILM output file checklist (the five new aim_*.csv files).
#
# To add a new phase (e.g. synthetic prep, download, eVA crosswalk):
#   1. Add a section function below following the pattern of section_chain().
#   2. Call it from render() in the right position.
#   3. Document the new log file / marker paths in docs/CORPUS_DASHBOARD.md.
#
# corpus_dashboard.html is .gitignored (generated output).

set -euo pipefail
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
L="${VA_LOGS:-$HOME/workspace/va_fresh_logs}"
O="${VA_OUT:-$HOME/workspace/va_fresh_root/output_full}"
OUT="$REPO/corpus_dashboard.html"
WATCH=0
[[ "${1:-}" != "--watch" ]] || WATCH=1

# ── numeric helpers ───────────────────────────────────────────────────────────
fmt_n() {
  if   (( $1 >= 1000000 )); then awk -v n="$1" 'BEGIN{printf "%.1fM",n/1000000}'
  elif (( $1 >= 1000    )); then printf '%dk' $(( $1/1000 ))
  else printf '%d' "$1"; fi
}
fmt_ms() { printf '%dm%02ds' $(( $1/60 )) $(( $1%60 )); }

# stat_step <logfile> <step>  → sets ST(none|run|ok|fail)  SV(secs or rc)  RI  RO
stat_step() {
  local f="$1" s="$2" res st t0 now
  ST=none; SV=0; RI=0; RO=0
  [[ -f "$f" ]] || return
  res=$(grep -E "RESULT step=$s year=[0-9]+" "$f" 2>/dev/null | tail -n 1)
  if [[ -n "$res" ]]; then
    local rc; rc=$(sed -nE 's/.*[ ]rc=([0-9]+).*/\1/p' <<<"$res")
    if [[ "$rc" == "0" ]]; then
      ST=ok
      SV=$(sed -nE 's/.*elapsed_s=([0-9]+).*/\1/p'      <<<"$res"); SV="${SV:-0}"
      RI=$(sed -nE 's/.*records_read=([0-9]+).*/\1/p'    <<<"$res"); RI="${RI:-0}"
      RO=$(sed -nE 's/.*records_written=([0-9]+).*/\1/p' <<<"$res"); RO="${RO:-0}"
    else ST=fail; SV=$rc; fi
    return
  fi
  st=$(grep -E "START +step=$s +year=" "$f" 2>/dev/null | tail -n 1)
  if [[ -n "$st" ]]; then
    t0=$(date -j -f '%Y-%m-%d %H:%M:%S' \
         "$(sed -nE 's/^\[([0-9-]+ [0-9:]+)\].*/\1/p' <<<"$st")" +%s 2>/dev/null || true)
    now=$(date +%s); ST=run; SV=$(( now - ${t0:-$now} ))
  fi
}

# ── HTML cell builders ────────────────────────────────────────────────────────
cell_td() {
  case "$1" in
    ok)   printf '<td class="ok">%ds</td>'           "$2" ;;
    run)  printf '<td class="run">%s</td>'           "$(fmt_ms "$2")" ;;
    fail) printf '<td class="fail">rc=%s</td>'       "$2" ;;
    *)    printf '<td class="dash">—</td>' ;;
  esac
}
rows_td() {   # ST RI RO
  if [[ "$1" == ok && $(( $2 + $3 )) -gt 0 ]]; then
    if (( $2 > 0 )); then printf '<td class="rows">%s→%s</td>' "$(fmt_n "$2")" "$(fmt_n "$3")"
    else printf '<td class="rows">%s</td>' "$(fmt_n "$3")"; fi
  else printf '<td class="rows dash">—</td>'; fi
}
state_td() {
  local s="$1" c
  case "$s" in
    DONE|PASS|sorted) c="st-done"   ;;
    *JE*|Posting|RUN*|sorting) c="st-active" ;;
    "JEs done")       c="st-prep"   ;;
    FAILED)           c="st-fail"   ;;
    *)                c="st-queued" ;;
  esac
  printf '<td class="%s">%s</td>' "$c" "$s"
}
pbar_td() {   # done total label
  local pct=$(( $1 * 100 / (${2:-1}) ))
  printf '<td class="prog"><div class="pbar"><div class="pfill" style="width:%d%%"></div></div>%s</td>' \
    "$pct" "$3"
}
check_td() {  # path label
  if [[ -f "$1" ]]; then printf '<td class="ok">✓ %s</td>' "$2"
  else printf '<td class="dash">— %s</td>' "$2"; fi
}

# ── section: per-year table (Phase 1) ────────────────────────────────────────
# Columns: Year | ttl | 2p | 2m | Post(3) | GL(20) | Perm(21) | Sort | State | Exp months
# Rows sub-row: row counts (same 7 step columns)
section_years() {
  local YEARS="$1" M="$2" W="$3"
  local NPREP=0 NCHAIN=0 NSORTED=0 NTOT=0 rows=""
  local now; now=$(date +%s)

  for y in ${YEARS//,/ }; do
    NTOT=$(( NTOT + 1 ))
    local plog="$L/run2_prep_fy$y.log"
    local clog="$L/run2_chain_fy$y.log"
    local rlog="$L/run2_report_sort_fy$y.log"

    # ── state ──
    local state="queued"
    [[ -f "$plog" ]] && state="JE gen"
    [[ -n "$M" && -f "$M/prep_$y.ok"  ]] && { state="JEs done"; NPREP=$(( NPREP+1 )); }
    [[ -f "$clog" ]] && state="Posting"
    [[ -n "$M" && -f "$M/chain_$y.ok" ]] && { state="posted";   NCHAIN=$(( NCHAIN+1 )); }
    [[ -n "$M" ]] && { [[ ! -f "$M/prep_$y.fail"  ]] || state="FAILED"; }
    [[ -n "$M" ]] && { [[ ! -f "$M/chain_$y.fail" ]] || state="FAILED"; }

    # ── exp month progress bar ──
    local gen_dir; gen_dir=$(ls -d "$O/FY${y}.generations/"* 2>/dev/null | head -1 || true)
    local exp_done=0 rev_done=0
    if [[ -n "$gen_dir" ]]; then
      exp_done=$(ls "$gen_dir"/SortedJEFY${y}_*_exp.csv 2>/dev/null | wc -l | tr -d ' ')
      rev_done=$(ls "$gen_dir"/SortedJEFY${y}rev.csv    2>/dev/null | wc -l | tr -d ' ')
    fi
    local rev_txt=""; (( rev_done > 0 )) && rev_txt="+rev"

    # ── prep step cells (ttl, 2p, 2m) ──
    local cr="" rr=""
    for step in ttl 2p 2m; do
      stat_step "$plog" "$step"
      cr+="$(cell_td "$ST" "$SV")"
      rr+="$(rows_td "$ST" "$RI" "$RO")"
    done

    # ── chain step cells (3, 20, 21) ──
    for step in 3 20 21; do
      stat_step "$clog" "$step"
      cr+="$(cell_td "$ST" "$SV")"
      rr+="$(rows_td "$ST" "$RI" "$RO")"
    done

    # ── sort cell — same anatomy as step cells ──
    local sort_st="none" sort_sv=0
    local sort_dir="$O/report_order/FY${y}"
    if [[ -f "$sort_dir/SORT_COMPLETE" ]]; then
      NSORTED=$(( NSORTED+1 ))
      [[ "$state" == posted ]] && state="sorted"
      local rs re
      rs=$(awk -F, -v k="report_sort_start_fy$y" '$1==k{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
      re=$(awk -F, -v k="report_sort_end_fy$y"   '$1==k{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
      if [[ -n "$rs" && -n "$re" ]]; then sort_st="ok"; sort_sv=$(( re - rs )); fi
    elif [[ -n "$M" && -f "$M/report_sort_$y.fail" ]]; then
      sort_st="fail"; sort_sv=1
      state="FAILED"
    elif [[ -f "$rlog" ]]; then
      sort_st="run"
      local rs; rs=$(awk -F, -v k="report_sort_start_fy$y" '$1==k{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
      sort_sv=$(( now - ${rs:-$now} ))
      state="sorting"
    fi
    cr+="$(cell_td "$sort_st" "$sort_sv")"
    rr+='<td class="rows dash">—</td>'   # sort has no row-count output

    rows+="<tr>
  <td class=\"yr\">FY20${y}</td>${cr}
  $(state_td "$state")
  $(pbar_td "$exp_done" 12 "${exp_done}/12${rev_txt}")
</tr>
<tr class=\"rr\"><td class=\"yrsub\">rows</td>${rr}<td colspan=\"2\"></td></tr>"
  done

  _NPREP=$NPREP; _NCHAIN=$NCHAIN; _NSORTED=$NSORTED; _NTOT=$NTOT
  printf '%s' "$rows"
}

# ── section: reporting detail (Phase 2) ───────────────────────────────────────
section_reporting_detail() {
  local W="$1"
  local now; now=$(date +%s)
  local report_dir="$O/REPORT"
  local attempt="$O/REPORT.attempt"
  local vlog="$L/run2_views.log"

  # elapsed from views_start
  local vs; vs=$(awk -F, '$1=="views_start"{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
  local elapsed_str="—"
  if [[ -n "$vs" ]]; then elapsed_str="$(fmt_ms $(( now - vs )))"; fi

  # overall reporting state
  local rstate="waiting" rsc="st-queued"
  [[ -f "$vlog"                       ]] && { rstate="running";      rsc="st-active"; }
  [[ -f "$report_dir/EXTRACT_COMPLETE" ]] && { rstate="extract done"; rsc="st-prep"; }
  [[ -f "$report_dir/REPORT_COMPLETE"  ]] && { rstate="DONE";         rsc="st-done"; }

  # number of workers from wallclock header
  local nworkers; nworkers=$(sed -nE 's/^# expanded_report_workers=([0-9]+).*/\1/p' "${W:-/dev/null}" 2>/dev/null || true)
  nworkers="${nworkers:-0}"

  # pre-worker stage cell (sort → manifest → ranges)
  stage_cell() {
    local log="$attempt/$1.log" label="$2"
    if [[ ! -f "$log" ]]; then printf '<td class="dash">—</td>'; return; fi
    local secs; secs=$(awk '/real/{printf "%.0f",$1}' "$log" 2>/dev/null || true)
    if [[ -z "$secs" ]]; then
      local mt; mt=$(stat -f '%m' "$log" 2>/dev/null || echo "$now")
      printf '<td class="run">%s</td>' "$(fmt_ms $(( now - mt )))"
    else
      printf '<td class="ok">%ds</td>' "$secs"
    fi
  }

  # worker row cell  <wi> <phase>
  worker_cell() {
    local wi="$1" phase="$2"
    local wdir="$attempt/workers/$wi"
    local log="$attempt/${phase}_${wi}.log"
    local done_marker; [[ "$phase" == extract ]] && done_marker="$wdir/EXTRACT_COMPLETE" || done_marker="$wdir/REPORT_COMPLETE"
    if [[ -f "${done_marker:-/dev/null}" ]]; then
      local secs; secs=$(awk '/real/{printf "%.0f",$1}' "$log" 2>/dev/null || true)
      printf '<td class="ok">%s</td>' "${secs:+${secs}s}${secs:-✓}"
    elif [[ -f "$log" ]]; then
      local mt; mt=$(stat -f '%m' "$log" 2>/dev/null || echo "$now")
      local spills; spills=$(grep -c 'spill' "$log" 2>/dev/null || true)
      local detail=""; (( spills > 0 )) && detail=" +${spills}sp"
      printf '<td class="run">%s%s</td>' "$(fmt_ms $(( now - mt )))" "$detail"
    else
      printf '<td class="dash">—</td>'
    fi
  }

  # MILM output file checklist
  milm_check() {
    local f="$1" label="$2"
    if [[ -f "$report_dir/$f" ]]; then printf '<td class="ok" style="text-align:left">✓ %s</td>' "$label"
    else printf '<td class="dash" style="text-align:left">— %s</td>' "$label"; fi
  }

  # ── build HTML ──
  local html=""

  # Header row
  html+='<tr class="phase-hdr"><td colspan="10">▶ REPORTING — global (all years sorted → extract workers → combine → REPORT_COMPLETE)</td></tr>'

  # State + elapsed
  html+="<tr>
  <td class=\"yr\" colspan=\"2\">Status</td>
  <td class=\"${rsc}\" colspan=\"4\">${rstate}</td>
  <td colspan=\"2\">elapsed: ${elapsed_str}</td>
  <td colspan=\"2\"></td>
</tr>"

  # Pre-worker stages
  html+="<tr>
  <td class=\"yrsub\" colspan=\"2\">sort → manifest → ranges</td>
  $(stage_cell sort sort)$(stage_cell manifest manifest)$(stage_cell ranges ranges)
  <td colspan=\"5\"></td>
</tr>"

  # Per-worker rows — one <tr> per worker: worker-N | extract | reduce | combine-status
  # combine is global; only the last worker row shows its cell, others get a dash.
  if (( nworkers > 0 )); then
    for (( wi=0; wi<nworkers; wi++ )); do
      local comb_cell
      if (( wi == nworkers - 1 )); then
        comb_cell="$(stage_cell combine combine)"
      else
        comb_cell='<td class="dash">—</td>'
      fi
      html+="<tr>
  <td class=\"yrsub\" colspan=\"2\">worker-${wi}</td>
  $(worker_cell "$wi" extract)$(worker_cell "$wi" reduce)${comb_cell}
  <td colspan=\"6\"></td>
</tr>"
    done
  fi

  # MILM output checklist — 5 files, 2 per row
  html+='<tr class="phase-hdr"><td colspan="10">▶ MILM OUTPUTS — new files produced this run (aim_*.csv)</td></tr>'
  html+="<tr>
  $(milm_check aim_summary.csv   'aim_summary.csv — corpus totals')
  $(milm_check aim_by_agency.csv 'aim_by_agency.csv — per-agency')
  $(milm_check aim_by_vendor.csv 'aim_by_vendor.csv — per-vendor')
  $(milm_check aim_tuples.csv    'aim_tuples.csv — cell index')
  $(milm_check aim_residuals.csv 'aim_residuals.csv — posting gaps')
  <td colspan=\"5\"></td>
</tr>"

  printf '%s' "$html"
}

# ── main render ───────────────────────────────────────────────────────────────
render() {
  local W M STAMP YEARS LANES GIT VM T0 NOW ELAPSED EF ALIVE AC CW RW
  W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1 || true)
  M=$(ls -dt "$L"/markers_* 2>/dev/null | head -n 1 || true)
  STAMP=$(basename "${W:-x}" .csv | sed 's/corpus_wallclock_//' || echo "unknown")
  YEARS=$(sed -nE 's/^# years=([0-9,]+).*/\1/p'           "${W:-/dev/null}" 2>/dev/null || true); YEARS="${YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  LANES=$(sed -nE 's/^# years=.* lanes=([0-9]+).*/\1/p'   "${W:-/dev/null}" 2>/dev/null || true); LANES="${LANES:-4}"
  CW=$(sed -nE 's/^# chain_width=([0-9]+).*/\1/p'         "${W:-/dev/null}" 2>/dev/null || true); CW="${CW:-2}"
  RW=$(sed -nE 's/^# expanded_report_workers=([0-9]+).*/\1/p' "${W:-/dev/null}" 2>/dev/null || true); RW="${RW:-?}"
  GIT=$(sed -nE 's/^# git=([0-9a-f]+).*/\1/p'             "${W:-/dev/null}" 2>/dev/null || true); GIT="${GIT:-?}"
  VM=$(sed -nE 's|^# vendor_master=(.+)|\1|p'             "${W:-/dev/null}" 2>/dev/null | xargs basename 2>/dev/null || true); VM="${VM:-?}"
  T0=$(awk -F, '$1=="corpus_start"{print $2}'              "${W:-/dev/null}" 2>/dev/null || true)
  NOW=$(date +%s)
  ELAPSED=$(( NOW - ${T0:-$NOW} ))
  EF=$(printf '%d:%02d:%02d' $(( ELAPSED/3600 )) $(( (ELAPSED%3600)/60 )) $(( ELAPSED%60 )))
  local pid; pid=$(pgrep -f run_full_corpus.sh 2>/dev/null | head -1 || true)
  ALIVE=$( [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null && echo "RUNNING" || echo "STOPPED" )
  AC=$([[ "$ALIVE" == RUNNING ]] && echo "run" || echo "stopped")

  # Build year rows (also sets _NPREP _NCHAIN _NSORTED _NTOT)
  local YEAR_ROWS; YEAR_ROWS=$(section_years "$YEARS" "$M" "$W")
  local NP=${_NPREP:-0} NC=${_NCHAIN:-0} NS=${_NSORTED:-0} NT=${_NTOT:-0}

  # Phase flip: collapse year grid once all chains are done
  local phase2=0; (( NC >= NT && NT > 0 )) && phase2=1

  # Year summary card for phase 2
  local year_summary=""
  if (( phase2 )); then
    year_summary="All ${NT} years: JE gen ✓  Posting ✓  Rpt sort ${NS}/${NT}"
  fi

  # Reporting detail
  local RPT_DETAIL; RPT_DETAIL=$(section_reporting_detail "$W")

  # 5v / simple views
  stat_step "$L/run2_views.log" 5v
  local vc; vc=$(cell_td "$ST" "$SV")
  local vstate="waiting" vsc="st-queued"
  [[ "$ST" == none ]] || { vstate=$([[ "$ST" == ok ]] && echo "DONE" || echo "$ST"); vsc=$([[ "$ST" == ok ]] && echo "st-done" || echo "st-active"); }

  local OUT_SIZE DISK_FREE LOAD RETRIES FAIL_MARKERS
  OUT_SIZE=$(du -sh "$O" 2>/dev/null | cut -f1 || echo "?")
  DISK_FREE=$(df -h "$HOME" | awk 'NR==2{print $4}')
  LOAD=$(uptime | sed 's/.*load averages*: //' | awk '{print $1}')
  RETRIES=$(cat "$L"/run2_*.log 2>/dev/null | grep -c 'RETRY ' || true)
  FAIL_MARKERS=$(find "${M:-/dev/null}" -name '*.fail' 2>/dev/null | wc -l | tr -d ' ')

  # ── projection ETA (same logic as terminal dashboard) ──────────────────────
  # Collect per-step state arrays across all years (6 steps: ttl 2p 2m 3 20 21)
  local -a YL SS SSV SRI SRO REF NREF
  local ntot=0
  for y in ${YEARS//,/ }; do
    YL[$ntot]="$y"
    for k in 0 1 2 3 4 5; do
      local _log; (( k < 3 )) && _log="$L/run2_prep_fy$y.log" || _log="$L/run2_chain_fy$y.log"
      local _step; _step=$(printf '%s' "ttl 2p 2m 3 20 21" | awk -v k=$k '{print $(k+1)}')
      stat_step "$_log" "$_step"
      SS[$((ntot*6+k))]="$ST"; SSV[$((ntot*6+k))]="$SV"
      SRI[$((ntot*6+k))]="$RI"; SRO[$((ntot*6+k))]="$RO"
    done
    ntot=$(( ntot + 1 ))
  done
  # mean of last 3 completed years per step
  for k in 0 1 2 3 4 5; do
    local _sum=0 _cnt=0
    for (( j=ntot-1; j>=0 && _cnt<3; j-- )); do
      [[ "${SS[$((j*6+k))]}" == ok ]] && { _sum=$(( _sum + SSV[$((j*6+k))] )); _cnt=$(( _cnt+1 )); }
    done
    (( _cnt > 0 )) && REF[$k]=$(( _sum / _cnt )) || REF[$k]=0
    NREF[$k]=$_cnt
  done
  # remaining work
  local je_rem=0 known=1
  for (( j=0; j<ntot; j++ )); do
    for k in 0 1 2; do
      local _st="${SS[$((j*6+k))]}" _sv="${SSV[$((j*6+k))]}" _rem
      case "$_st" in
        ok)   _rem=0 ;;
        run)  _rem=$(( REF[$k] - _sv )); (( _rem < 0 )) && _rem=0 ;;
        *)    _rem=${REF[$k]} ;;
      esac
      (( NREF[$k] == 0 )) && [[ "$_st" != ok ]] && known=0
      je_rem=$(( je_rem + _rem ))
    done
  done
  # observed chain wall time per year — mean of last 3
  local cw_sum=0 cw_cnt=0
  for (( j=ntot-1; j>=0 && cw_cnt<3; j-- )); do
    local cs ce
    cs=$(awk -F, -v k="chain_start_fy${YL[$j]}" '$1==k{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
    ce=$(awk -F, -v k="chain_end_fy${YL[$j]}"   '$1==k{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
    [[ -n "$cs" && -n "$ce" ]] && { cw_sum=$(( cw_sum + ce - cs )); cw_cnt=$(( cw_cnt+1 )); }
  done
  local post_year=$(( REF[3] + REF[4] + REF[5] ))
  (( cw_cnt > 0 )) && post_year=$(( cw_sum / cw_cnt ))
  local chain_left=0
  for (( j=0; j<ntot; j++ )); do [[ "${SS[$((j*6+5))]}" == ok ]] || chain_left=$(( chain_left+1 )); done
  local post_rem=$(( chain_left * post_year / (CW > 0 ? CW : 1) ))
  local je_fin=$(( je_rem / (LANES > 0 ? LANES : 1) + post_year ))
  local eta=$post_rem; (( je_fin > eta )) && eta=$je_fin

  # ETA strings
  local ETA_JE ETA_POST PROJ_LABEL PROJ_VAL
  if (( NC >= NT && NT > 0 )); then
    PROJ_LABEL="projection"; PROJ_VAL="all posted"
  elif (( known == 0 )); then
    PROJ_LABEL="projection"; PROJ_VAL="not enough data yet"
  else
    ETA_JE=$(date -r $(( NOW + je_rem / (LANES > 0 ? LANES : 1) )) '+%H:%M' 2>/dev/null || echo "?")
    ETA_POST=$(date -r $(( NOW + eta )) '+%H:%M' 2>/dev/null || echo "?")
    PROJ_LABEL="projection (rough)"
    PROJ_VAL="JE gen ~${ETA_JE} · posting ~${ETA_POST} · (~$(( eta/3600 ))h$(( (eta%3600)/60 ))m from now)"
  fi

  # rows handled across all finished steps
  local grows=0
  for (( j=0; j<ntot; j++ )); do
    for k in 0 1 2 3 4 5; do
      [[ "${SS[$((j*6+k))]}" == ok ]] && grows=$(( grows + SRI[$((j*6+k))] + SRO[$((j*6+k))] ))
    done
  done
  local GROWS_FMT; GROWS_FMT=$(printf '%s' "$grows" | awk '{
    s=$1; o=""
    while (length(s)>3) { o="," substr(s,length(s)-2) o; s=substr(s,1,length(s)-3) }
    print s o
  }')

  cat <<HTML
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta http-equiv="refresh" content="30">
<title>Corpus ${STAMP}</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:-apple-system,"Segoe UI",system-ui,sans-serif;font-size:11px;line-height:1.45;background:#fff;color:#1f2328;padding:10px 14px}
h1{font-size:12px;font-weight:600;margin-bottom:2px}
.meta{color:#57606a;font-size:10px;margin-bottom:8px;display:flex;flex-wrap:wrap;gap:8px;align-items:center}
.meta b{color:#1f2328}
.run{color:#2563eb;font-weight:700}
.stopped{color:#b91c1c;font-weight:700}
h2{font-size:10px;font-weight:600;text-transform:uppercase;letter-spacing:.05em;color:#57606a;border-bottom:1px solid #e5e7eb;padding-bottom:2px;margin:10px 0 4px}
.cards{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:8px}
.card{background:#f7f8fa;border:1px solid #e5e7eb;border-radius:4px;padding:4px 8px;min-width:70px}
.card .v{font-size:13px;font-weight:700;color:#3b82d4}
.card .l{font-size:9px;color:#57606a}
.year-summary{background:#f0fdf4;border:1px solid #bbf7d0;border-radius:4px;padding:6px 10px;font-size:10px;color:#15803d;font-weight:600;margin-bottom:8px}
table{border-collapse:collapse;width:100%;font-size:10px}
th{text-align:center;font-weight:600;padding:2px 4px;background:#f7f8fa;border:1px solid #e5e7eb;color:#57606a;font-size:9px;white-space:nowrap}
td{padding:2px 4px;border:1px solid #e5e7eb;text-align:center;white-space:nowrap}
td.yr{text-align:left;font-weight:600;font-size:10px}
td.yrsub{text-align:left;color:#9ca3af;font-size:9px;font-style:italic}
tr.rr td{background:#fafafa}
td.ok{background:#f0fdf4;color:#15803d;font-weight:600}
td.run{background:#eff6ff;color:#1d4ed8;font-weight:600}
td.fail{background:#fef2f2;color:#b91c1c;font-weight:600}
td.dash{color:#d1d5db}
td.rows{color:#6b7280;font-size:9px}
td.rows.dash{color:#e5e7eb}
.st-done{background:#f0fdf4;color:#15803d;font-weight:600}
.st-active{background:#eff6ff;color:#1d4ed8;font-weight:600}
.st-prep{background:#fefce8;color:#854d0e}
.st-queued{color:#9ca3af}
.st-fail{background:#fef2f2;color:#b91c1c;font-weight:600}
td.prog{text-align:left;font-size:9px;color:#57606a;min-width:70px}
.pbar{background:#e5e7eb;border-radius:2px;height:3px;margin-bottom:1px;overflow:hidden}
.pfill{height:3px;border-radius:2px;background:#3b82d4}
.phase-hdr td{background:#f0f4f8;font-weight:700;font-size:9px;color:#374151;text-transform:uppercase;letter-spacing:.04em;padding:3px 4px;border-top:2px solid #cbd5e1}
.cmd{background:#f7f8fa;border:1px solid #e5e7eb;border-radius:4px;padding:5px 7px;font-family:"SF Mono","Fira Code",monospace;font-size:10px;line-height:1.6;white-space:pre;overflow-x:auto;color:#1f2328}
footer{margin-top:14px;padding-top:7px;border-top:1px solid #e5e7eb;text-align:center;color:#57606a;font-size:9px}
</style>
</head>
<body>
<h1>VA Full Corpus Run &mdash; <code>${STAMP}</code></h1>
<div class="meta">
  <span>Snapped <b>$(date '+%H:%M:%S %Z')</b></span>
  <span>Elapsed <b>${EF}</b></span>
  <span>Process <b class="${AC}">${ALIVE}</b></span>
  <span>Build <code>${GIT}</code></span>
  <span>VendorMaster <code>${VM}</code></span>
  <span>Lanes <b>${LANES}</b> · Chain <b>${CW}</b> · RptWorkers <b>${RW}</b></span>
  <span style="color:#9ca3af;font-size:9px">auto-refresh 30s</span>
</div>

<div class="cards">
  <div class="card"><div class="v">${NP}/${NT}</div><div class="l">JE gen</div></div>
  <div class="card"><div class="v">${NC}/${NT}</div><div class="l">Chain</div></div>
  <div class="card"><div class="v">${NS}/${NT}</div><div class="l">Rpt sort</div></div>
  <div class="card"><div class="v">${OUT_SIZE}</div><div class="l">Output</div></div>
  <div class="card"><div class="v">${DISK_FREE}</div><div class="l">Disk free</div></div>
  <div class="card"><div class="v">${LOAD}</div><div class="l">Load</div></div>
  <div class="card"><div class="v">${RETRIES}</div><div class="l">Retries</div></div>
  <div class="card"><div class="v">${FAIL_MARKERS}</div><div class="l">Fails</div></div>
</div>
<div style="font-size:10px;color:#57606a;margin-bottom:6px">
  <b>${PROJ_LABEL}:</b> ${PROJ_VAL} &nbsp;·&nbsp;
  rows handled (read+written, finished steps): <b>${GROWS_FMT}</b>
</div>

$(if (( phase2 )); then
  printf '<div class="year-summary">%s</div>\n' "$year_summary"
fi)

<table>
<thead>
$(if (( ! phase2 )); then
cat <<'HDR'
<tr>
  <th>Year</th>
  <th colspan="3">— JE GENERATION —</th>
  <th colspan="3">— POSTING —</th>
  <th>— SORT —</th>
  <th>State</th><th>Exp months</th>
</tr>
<tr>
  <th></th>
  <th>Pay JEs (ttl)</th><th>PO JEs (2p)</th><th>Merge (2m)</th>
  <th>Post (3)</th><th>GL Bal (20)</th><th>Perm (21)</th>
  <th>Rpt sort</th>
  <th></th><th></th>
</tr>
HDR
fi)
</thead>
<tbody>

$(if (( ! phase2 )); then
  printf '%s\n' "$YEAR_ROWS"
fi)

${RPT_DETAIL}

<tr class="phase-hdr"><td colspan="10">▶ VIEWS 5v — cross-year CKB pass (non-expanded runs; starts when all prep.ok)</td></tr>
<tr>
  <td class="yr">Views (5v)</td>
  ${vc}<td class="dash" colspan="5">—</td>
  <td class="${vsc}">${vstate}</td>
  <td class="prog">all years → 1 pass</td>
</tr>
</tbody>
</table>

<h2>Refresh / Monitor</h2>
<div class="cmd"># Re-generate this file (or use --watch for auto-loop)
bash scripts/corpus_dashboard_html.sh           # write once
bash scripts/corpus_dashboard_html.sh --watch   # re-write every 20s

# Open both dashboards (HTML --watch + terminal) — same as auto-launch from run_full_corpus.sh
bash scripts/open_run_windows.sh 15

# Check process alive
kill -0 \$(pgrep -f run_full_corpus.sh) 2>/dev/null &amp;&amp; echo running || echo stopped</div>

<footer>Made with IBM Bob &mdash; <code>scripts/corpus_dashboard_html.sh</code> &rarr; <code>corpus_dashboard.html</code> &mdash; see <code>docs/CORPUS_DASHBOARD.md</code> to extend</footer>
</body>
</html>
HTML
}

write_once() {
  local html
  html=$(render) || { printf 'Dashboard render failed\n' >&2; return 1; }
  printf '%s\n' "$html" > "$OUT"
  printf 'Dashboard written → %s\n' "$OUT" >&2
}

if (( WATCH )); then
  printf 'Watching — writing %s every 20s. Ctrl-C to stop.\n' "$OUT" >&2
  while true; do write_once || printf 'render error — will retry\n' >&2; sleep 20; done
else
  write_once
fi
