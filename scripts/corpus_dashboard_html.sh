#!/usr/bin/env bash
# corpus_dashboard_html.sh — write an HTML snapshot of the selected workflow stages.
#
# This is the PERMANENT repo dashboard. Do not create a new one — improve this one.
# See docs/CORPUS_DASHBOARD.md for run directory selection and receipt sources.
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
# The workflow overview uses the same receipt reader as the terminal.
# Corpus detail keeps the fiscal-year steps visible after they commit.
#
# corpus_dashboard.html is .gitignored (generated output).

set -euo pipefail
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
L="${VA_LOGS:-$HOME/workspace/va_fresh_logs}"
O="${VA_OUT:-$HOME/workspace/va_fresh_root/output_full}"
OUT="$REPO/corpus_dashboard.html"
WATCH=0
[[ "${1:-}" != "--watch" ]] || WATCH=1
source "$REPO/scripts/dashboard_full_corpus.sh"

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
    DONE|PASS|sorted|posted) c="st-done"   ;;
    Enriching|*JE*|Posting|RUN*|sorting) c="st-active" ;;
    "JEs done"|Enriched)       c="st-prep"   ;;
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

# ── section: per-year table ─────────────────────────────────────────────────
# Columns: Year | ttl | 2p | 2m | Post(3) | GL(20) | Perm(21) | State | Exp months
# Rows sub-row: row counts (same 7 step columns)
section_years() {
  local YEARS="$1" M="$2" W="$3"
  local rows=""
  local now; now=$(date +%s)

  for y in ${YEARS//,/ }; do
    local plog="$L/run2_prep_fy$y.log"
    local clog="$L/run2_chain_fy$y.log"

    # ── state ──
    local state="queued"
    [[ -f "$plog" ]] && state="JE gen"
    [[ -n "$M" && -f "$M/prep_$y.ok"  ]] && state="JEs done"
    [[ -f "$clog" ]] && state="Posting"
    [[ -n "$M" && -f "$M/chain_$y.ok" ]] && state="posted"
    [[ -n "$M" && -f "$M/il_controls_$y.fail" ]] && state="FAILED"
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


    rows+="<tr>
  <td class=\"yr\">FY20${y}</td>${cr}
  $(state_td "$state")
  $(pbar_td "$exp_done" 12 "${exp_done}/12${rev_txt}")
</tr>
<tr class=\"rr\"><td class=\"yrsub\">rows</td>${rr}<td colspan=\"2\"></td></tr>"
  done

  printf '%s' "$rows"
}

# ── sections for an unattended run (VA_RUN_ROOT) ─────────────────────────────
# Read-only. Sources: workRoot/stages/<id>/{STARTED,COMPLETE,FAILED}, logs/enrich-<yy>.log, logs/prep-<yy>.log,
# enriched/FY<yy>/enrich_controls_<yyyy>.csv and post/monthly/*.log (RESULT step=3 lines).
run_stage_secs() {
  local d="$VA_RUN_ROOT/stages/$1" t0 t1
  [[ -f "$d/STARTED" ]] || return 0
  t0=$(head -n 1 "$d/STARTED" | cut -d, -f1)
  if [[ -f "$d/COMPLETE" ]]; then t1=$(head -n 1 "$d/COMPLETE" | cut -d, -f1)
  elif [[ -f "$d/FAILED" ]]; then t1=$(head -n 1 "$d/FAILED" | cut -d, -f1)
  else t1=$(date +%s); fi
  printf '%s' $(( t1 - t0 ))
}
run_stage_td() {
  local d="$VA_RUN_ROOT/stages/$1" secs; secs=$(run_stage_secs "$1")
  if [[ -f "$d/FAILED" ]]; then cell_td fail "$(sed -n 's/^rc=//p' "$d/FAILED")"
  elif [[ -f "$d/COMPLETE" ]]; then cell_td ok "${secs:-0}"
  elif [[ -f "$d/STARTED" ]]; then cell_td run "${secs:-0}"
  else cell_td none 0; fi
}
run_enrich_field() {  # file key -> value of key on the enrich_generate RESULT line
  sed -nE "s/.*RESULT enrich_generate .*[ ]$2=([0-9]+).*/\1/p" "$1" 2>/dev/null | tail -n 1 || true
}
run_year_state() {  # yy -> state word for the SJE grid of an unattended run
  local r="$VA_RUN_ROOT" y="$1" st=queued
  [[ -f "$r/stages/prep-$y/STARTED"  ]] && st="JE gen"
  [[ -f "$r/stages/prep-$y/COMPLETE" ]] && st="JEs done"
  if [[ -f "$r/stages/prep-$y/COMPLETE" && -f "$r/stages/post/STARTED"  ]]; then st="Posting"; fi
  if [[ -f "$r/stages/prep-$y/COMPLETE" && -f "$r/stages/post/COMPLETE" ]]; then st="posted"; fi
  if [[ -f "$r/stages/prep-$y/FAILED" ]]; then st="FAILED"; fi
  if [[ -f "$r/stages/prep-$y/COMPLETE" && -f "$r/stages/post/FAILED" ]]; then st="FAILED"; fi
  printf '%s' "$st"
}

# Enrichment detail, one row per year: generate and verify time, controls, rows replaced and kept.
section_enrich_rows() {
  local y rows="" r="$VA_RUN_ROOT" st ctl_f cpass cfail ctl_td rep kept cnt_td
  for y in ${1//,/ }; do
    st=queued
    [[ -f "$r/stages/enrich-$y/STARTED"  ]] && st="Enriching"
    [[ -f "$r/stages/enrich-$y/COMPLETE" ]] && st="Enriched"
    [[ -f "$r/stages/enrich-$y/FAILED"   ]] && st="FAILED"
    ctl_f="$r/enriched/FY$y/enrich_controls_20$y.csv"
    cpass=$(grep -c ',"PASS",' "$ctl_f" 2>/dev/null || true); cfail=$(grep -c ',"FAIL",' "$ctl_f" 2>/dev/null || true)
    cpass="${cpass:-0}"; cfail="${cfail:-0}"
    if (( cfail > 0 )); then ctl_td="<td class=\"fail\">${cpass} pass · ${cfail} FAIL</td>"
    elif (( cpass > 0 )); then ctl_td="<td class=\"ok\">${cpass} pass</td>"
    else ctl_td='<td class="dash">—</td>'; fi
    rep=$(run_enrich_field "$r/logs/enrich-$y.log" replaced); kept=$(run_enrich_field "$r/logs/enrich-$y.log" kept)
    if [[ -n "$rep" && -n "$kept" ]]; then cnt_td="<td class=\"rows\">$(fmt_n "$rep") / $(fmt_n "$kept")</td>"
    else cnt_td='<td class="rows dash">—</td>'; fi
    rows+="<tr><td class=\"yr\">FY20${y}</td>$(run_stage_td "enrich-$y")${ctl_td}${cnt_td}$(state_td "$st")</tr>
"
  done
  printf '%s' "$rows"
}

# SJE generation and posting grid for an unattended run: same columns and layout as section_years.
# GL Balance (20), Permutation (21) and the exp-month bar are not written by the driver, so they show "—".
section_run_years() {
  local y rows="" r="$VA_RUN_ROOT" cr rr pn pr pw post_td post_rows
  for y in ${1//,/ }; do
    cr=""; rr=""
    for step in ttl 2p 2m; do
      stat_step "$r/logs/prep-$y.log" "$step"
      cr+="$(cell_td "$ST" "$SV")"
      rr+="$(rows_td "$ST" "$RI" "$RO")"
    done
    read -r pn pr pw < <(cat "$r"/post/monthly/*.log 2>/dev/null | awk -v y="20$y" '
      index($0, "RESULT step=3 year=" y " ") { n++
        for (i = 1; i <= NF; i++) { if ($i ~ /^records_read=/) { split($i, a, "="); rd += a[2] }
                                    if ($i ~ /^records_written=/) { split($i, a, "="); wr += a[2] } } }
      END { print n + 0, rd + 0, wr + 0 }' || true)
    pn="${pn:-0}"; pr="${pr:-0}"; pw="${pw:-0}"
    if (( pn == 0 )); then post_td='<td class="dash">—</td>'; post_rows='<td class="rows dash">—</td>'
    else
      if [[ -f "$r/stages/post/COMPLETE" ]]; then post_td="<td class=\"ok\">${pn} runs</td>"; else post_td="<td class=\"run\">${pn} runs</td>"; fi
      post_rows="$(rows_td ok "$pr" "$pw")"
    fi
    rows+="<tr>
  <td class=\"yr\">FY20${y}</td>${cr}${post_td}<td class=\"dash\">—</td><td class=\"dash\">—</td>
  $(state_td "$(run_year_state "$y")")
  <td class=\"prog dash\">—</td>
</tr>
<tr class=\"rr\"><td class=\"yrsub\">rows</td>${rr}${post_rows}<td class=\"rows dash\">—</td><td class=\"rows dash\">—</td><td colspan=\"2\"></td></tr>
"
  done
  printf '%s' "$rows"
}


# ── section: reporting detail (Phase 2) ───────────────────────────────────────
status_class() {
  case "$1" in
    Done) printf st-done ;;
    Running) printf st-active ;;
    Failed) printf st-fail ;;
    *) printf st-queued ;;
  esac
}

section_status_rows() {
  local label state detail
  while IFS=$'\t' read -r label state detail; do
    printf '<tr><th scope="row">%s</th><td class="%s">%s</td><td>%s</td></tr>\n' "$label" "$(status_class "$state")" "$state" "$detail"
  done
}

section_reporting_rows() {
  local label state sort elapsed detail
  while IFS=$'\t' read -r label state sort elapsed detail; do
    printf '<tr><th scope="row">%s</th><td class="%s">%s</td><td class="%s">%s</td><td>%s</td><td>%s</td></tr>\n' \
      "$label" "$(status_class "$state")" "$state" "$(status_class "$sort")" "$sort" "$elapsed" "$detail"
  done < <(dashboard_reporting_processes "$1")
}

# Reporting detail text per process, "label<TAB>partial sort<TAB>details", for the Extract and Reporting sections.
section_timeline_details() {
  local report="$1" root="$1" v f
  [[ ! -d "$report.attempt" ]] || root="$report.attempt"
  dashboard_reporting_processes "$report" | awk -F'\t' '{
    l = $1
    if (l ~ /^IPID partition /) sub(/IPID partition /, "Extract ", l)
    else if (l ~ /^Cross-partition reduce/) l = "Cross-vendor reduce (5r)"
    print l "\t" $3 "\t" $5 }'
  for v in A B C D E F G R; do
    f="$root/VIEW_${v}_COMPLETE"; [[ -f "$f" ]] || f="$report/VIEW_${v}_COMPLETE"
    if [[ -f "$f" ]]; then printf 'View %s (5w)\t—\t%s\n' "$v" "$(head -c 120 "$f" | tr '\n' ' ')"; fi
  done
}

# Timeline rows for one section (mode extract|reporting) on the time axis of ALL processes, so overlap between the two
# sections is visible. Same reader as the terminal view.
section_timeline_rows() {
  local tl="$1" mode="$2" details="$3" lo='' hi='' label st b e left width cls srt det d span=1
  while IFS=$'\t' read -r label st b e; do
    [[ "$b" =~ ^[0-9]+$ ]] || continue
    if [[ -z "$lo" ]] || (( b < lo )); then lo=$b; fi
    if [[ -z "$hi" ]] || (( e > hi )); then hi=$e; fi
  done <<<"$tl"
  if [[ -n "$lo" ]] && (( hi - lo >= 1 )); then span=$(( hi - lo )); fi
  while IFS=$'\t' read -r label st b e; do
    if [[ "$mode" == extract && "$label" != Extract* ]]; then continue; fi
    if [[ "$mode" != extract && "$label" == Extract* ]]; then continue; fi
    case "$st" in Done) cls=st-done ;; Running) cls=st-active ;; Failed) cls=st-fail ;; *) cls=st-queued ;; esac
    d=$(awk -F'\t' -v k="$label" '$1 == k { print $2 "\t" $3; exit }' <<<"$details")
    IFS=$'\t' read -r srt det <<<"$d"
    printf '<tr><th scope="row">%s</th><td class="%s">%s</td>' "$label" "$cls" "$st"
    if [[ "$mode" == extract ]]; then printf '<td class="%s">%s</td>' "$(status_class "${srt:-Queued}")" "${srt:-—}"; fi
    if [[ "$b" =~ ^[0-9]+$ ]]; then
      left=$(( (b - lo) * 1000 / span )); width=$(( (e - b) * 1000 / span )); (( width >= 5 )) || width=5
      printf '<td>+%s</td><td>%s</td><td>%s</td><td class="tl"><div class="tlbar"><div class="tlfill %s" style="left:%d.%d%%;width:%d.%d%%"></div></div></td></tr>\n' \
        "$(dashboard_hms "$((b - lo))")" "$(dashboard_hms "$((e - b))")" "${det:-—}" "$cls" "$((left / 10))" "$((left % 10))" "$((width / 10))" "$((width % 10))"
    else
      printf '<td>—</td><td>—</td><td>%s</td><td class="tl"></td></tr>\n' "${det:-—}"
    fi
  done <<<"$tl"
}

# One collapsible section: summary counts and peak concurrency (within the section), then its rows.
section_timeline_block() {
  local id="$1" title="$2" mode="$3" tl="$4" details="$5" note="$6" part win peak started total done_n head
  if [[ "$mode" == extract ]]; then part=$(grep -E '^Extract' <<<"$tl" || true); else part=$(grep -Ev '^Extract' <<<"$tl" || true); fi
  IFS=$'\t' read -r win peak started total < <(dashboard_timeline_summary <<<"$part")
  done_n=$(awk -F'\t' '$2 == "Done" { n++ } END { print n + 0 }' <<<"$part")
  printf '<details id="%s" open><summary>%s &mdash; %s/%s done, peak <b>%s</b> at once</summary><p class="projection">%s</p>\n' \
    "$id" "$title" "$done_n" "$total" "$peak" "$note"
  if [[ "$mode" == extract ]]; then head='<th>Process</th><th>State</th><th>Partial sort</th><th>Start</th><th>Elapsed</th><th>Details</th><th>Timeline (shared axis)</th>'
  else head='<th>Process</th><th>State</th><th>Start</th><th>Elapsed</th><th>Details</th><th>Timeline (shared axis)</th>'; fi
  printf '<table><thead><tr>%s</tr></thead><tbody>\n' "$head"
  section_timeline_rows "$tl" "$mode" "$details"
  printf '</tbody></table></details>\n'
}

stat_card() {
  printf '<div class="card"><div class="v">%s</div><div class="l">%s</div></div>\n' "$1" "$2"
}

section_clock_cards() {
  local label seconds
  while IFS=$'\t' read -r label seconds; do
    stat_card "$(dashboard_hms "$seconds")" "$label"
  done < <(dashboard_clocks "$@")
}

# ── main render ───────────────────────────────────────────────────────────────
render() {
  local W M STAMP YEARS LANES GIT VM NOW CW CLOCK_CARDS
  W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1 || true)
  M=''
  if [[ -n "$W" ]]; then M="$L/markers_${W##*corpus_wallclock_}"; M="${M%.csv}"; fi
  # An unattended run reads only its own receipts, never the legacy wall-clock and marker files.
  if [[ -n "${VA_RUN_ROOT:-}" ]]; then W=''; M=''; fi
  STAMP=$(basename "${W:-x}" .csv | sed 's/corpus_wallclock_//' || echo "unknown")
  if [[ -n "${VA_RUN_ROOT:-}" ]]; then STAMP="${VA_RUN_ROOT##*/}"; fi
  YEARS=$(sed -nE 's/^# years=([0-9,]+).*/\1/p'           "${W:-/dev/null}" 2>/dev/null || true); YEARS="${YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  LANES=$(sed -nE 's/^# years=.* lanes=([0-9]+).*/\1/p'   "${W:-/dev/null}" 2>/dev/null || true); LANES="${LANES:-4}"
  CW=$(sed -nE 's/^# chain_width=([0-9]+).*/\1/p'         "${W:-/dev/null}" 2>/dev/null || true); CW="${CW:-2}"
  GIT=$(sed -nE 's/^# git=([0-9a-f]+).*/\1/p'             "${W:-/dev/null}" 2>/dev/null || true); GIT="${GIT:-?}"
  VM=$(sed -nE 's|^# vendor_master=(.+)|\1|p'             "${W:-/dev/null}" 2>/dev/null | xargs basename 2>/dev/null || true); VM="${VM:-?}"
  NOW=$(date +%s)
  CLOCK_CARDS=$(section_clock_cards "$W" "$O" "$NOW")
  # An unattended run (VA_RUN_ROOT) always shows the header, cards and SJE grid, filled from its own receipts.
  local corpus_hidden='' RUN_MODE=0 RUN_YEARS='' RUN_FACTS=''
  if [[ -n "${VA_RUN_ROOT:-}" ]]; then
    RUN_MODE=1; RUN_YEARS=$(dashboard_run_years); RUN_FACTS=$(dashboard_run_facts)
  elif [[ "${VA_DASHBOARD_CORPUS:-1}" == 0 || -z "$W" ]]; then corpus_hidden=' hidden'; fi
  local synthetic_open=''
  if [[ -n "$corpus_hidden" ]]; then synthetic_open=open; fi

  local YEAR_ROWS ENRICH_ROWS=''
  if (( RUN_MODE )); then
    YEAR_ROWS=$(section_run_years "$RUN_YEARS")
    if grep -q '^enrich=true' "$VA_RUN_ROOT/launch_receipt.txt" 2>/dev/null; then ENRICH_ROWS=$(section_enrich_rows "$RUN_YEARS"); fi
  else YEAR_ROWS=$(section_years "$YEARS" "$M" "$W"); fi
  local NP=0 NC=0 NT=0 y
  for y in ${YEARS//,/ }; do
    NT=$((NT + 1))
    if [[ -n "$M" && -f "$M/prep_$y.ok" ]]; then NP=$((NP + 1)); fi
    if [[ -n "$M" && -f "$M/chain_$y.ok" ]]; then NC=$((NC + 1)); fi
  done

  local report_dir; report_dir=$(dashboard_report_root "$O")

  # 5v / simple views
  stat_step "$L/run2_views.log" 5v
  local vc; vc=$(cell_td "$ST" "$SV")
  local vstate="waiting" vsc="st-queued"
  [[ "$ST" == none ]] || { vstate=$([[ "$ST" == ok ]] && echo "DONE" || echo "$ST"); vsc=$([[ "$ST" == ok ]] && echo "st-done" || echo "st-active"); }

  local OUT_SIZE DISK_FREE LOAD RETRIES FAIL_MARKERS
  if [[ -n "${VA_RUN_ROOT:-}" ]]; then OUT_SIZE="—"; else OUT_SIZE=$(du -sh "$O" 2>/dev/null | cut -f1 || echo "?"); fi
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
<title>Corpus ${STAMP}</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:-apple-system,"Segoe UI",system-ui,sans-serif;font-size:11px;line-height:1.45;background:#fff;color:#1f2328;padding:10px 14px}
h1{font-size:15px;font-weight:650}
.overview-header{display:flex;align-items:baseline;justify-content:space-between;flex-wrap:wrap;column-gap:16px;margin-bottom:6px}
.meta{color:#57606a;font-size:10px;display:flex;flex-wrap:wrap;gap:8px;align-items:center}
.meta b{color:#1f2328}
.refresh{font:inherit;font-size:11px;padding:2px 10px;border:1px solid #3b82d4;border-radius:3px;background:#fff;color:#3b82d4;cursor:pointer}
.age{font-weight:600}
.age.stale{color:#b42318}
h2{font-size:10px;font-weight:600;text-transform:uppercase;letter-spacing:.05em;color:#57606a;border-bottom:1px solid #e5e7eb;padding-bottom:2px;margin:10px 0 4px}
.cards{display:grid;grid-template-columns:repeat(6,minmax(0,1fr));gap:5px;margin-bottom:6px}
@media(min-width:1500px){.cards{grid-template-columns:repeat(12,minmax(0,1fr))}}
@media(max-width:720px){.cards{grid-template-columns:repeat(3,minmax(0,1fr))}}
@media(max-width:390px){.cards{grid-template-columns:repeat(2,minmax(0,1fr))}}
.card{background:#f7f8fa;border:1px solid #e5e7eb;border-radius:4px;padding:4px 7px}
.card .v{font-size:14px;font-variant-numeric:tabular-nums;font-weight:700;color:#2563eb}
.card .l{font-size:9px;color:#57606a;line-height:1.2}
.projection{font-size:10px;color:#57606a;margin-bottom:5px}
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
td.tl{width:55%;padding:2px 4px}
.tlbar{position:relative;height:8px;background:#f3f4f6;border-radius:2px}
.tlfill{position:absolute;top:0;height:8px;border-radius:2px;background:#3b82d4}
.tlfill.st-done{background:#86efac}
.tlfill.st-fail{background:#fca5a5}
.tlfill.st-queued{background:#e5e7eb}
.phase-hdr td{background:#f0f4f8;font-weight:700;font-size:9px;color:#374151;text-transform:uppercase;letter-spacing:.04em;padding:3px 4px;border-top:2px solid #cbd5e1}
.cmd{background:#f7f8fa;border:1px solid #e5e7eb;border-radius:4px;padding:5px 7px;font-family:"SF Mono","Fira Code",monospace;font-size:10px;line-height:1.6;white-space:pre;overflow-x:auto;color:#1f2328}
footer{margin-top:14px;padding-top:7px;border-top:1px solid #e5e7eb;text-align:center;color:#57606a;font-size:9px}
</style>
</head>
<body>
<header class="overview-header">
  <h1>VA Corpus Workflow</h1>
  <div class="meta">
    <button type="button" class="refresh" id="refresh-btn" title="Reload this page. It shows the data written by the last render.">Refresh</button>
    <span>Rendered <b>$(date '+%H:%M:%S %Z')</b> <span class="age" id="age" data-epoch="$(date +%s)"></span></span>
    $(if (( RUN_MODE )); then
      while IFS=$'\t' read -r k v; do
        if [[ "$k" == meta:* && -n "$v" ]]; then printf '<span>%s <code>%s</code></span>\n' "${k#meta:}" "$v"; fi
      done <<<"$RUN_FACTS"
    elif [[ -z "$corpus_hidden" ]]; then
      printf '<span>Run <code>%s</code></span><span>Build <code>%s</code></span>\n' "$STAMP" "$GIT"
      printf '<span>SJE lanes <b>%s</b> · Posting lanes <b>%s</b></span>\n' "$LANES" "$CW"
      if [[ -n "$VM" && "$VM" != '?' ]]; then printf '<span>Vendor master <code>%s</code></span>\n' "$VM"; fi
    fi)
  </div>
</header>
$(if [[ -n "$CLOCK_CARDS" || -z "$corpus_hidden" ]]; then
  printf '<section class="cards" aria-label="Run statistics">\n'
  if [[ -n "$CLOCK_CARDS" ]]; then printf '%s\n' "$CLOCK_CARDS"; fi
  if (( RUN_MODE )); then
    while IFS=$'\t' read -r k v; do
      if [[ "$k" == card:* ]]; then stat_card "$v" "${k#card:}"; fi
    done <<<"$RUN_FACTS"
  elif [[ -z "$corpus_hidden" ]]; then
    stat_card "$NP/$NT" 'SJE generation'
    stat_card "$NC/$NT" 'Posting'
    stat_card "$OUT_SIZE" 'Corpus output'
    stat_card "$DISK_FREE" 'Disk free'
    stat_card "$LOAD" 'System load'
    stat_card "$RETRIES" 'Retries'
    stat_card "$FAIL_MARKERS" 'Failures'
    stat_card "$GROWS_FMT" 'Step rows read + written'
  fi
  printf '</section>\n'
fi)
$(if (( ! RUN_MODE )) && [[ -z "$corpus_hidden" && "$NC" -lt "$NT" ]]; then
  printf '<p class="projection"><b>%s:</b> %s</p>\n' "$PROJ_LABEL" "$PROJ_VAL"
fi)
<table>
<thead><tr><th scope="col">Stage</th><th scope="col">Status</th><th scope="col">Progress</th></tr></thead>
<tbody>
$(dashboard_lifecycle "$W" "$M" "$YEARS" "$O" | section_status_rows)
</tbody>
</table>

$(if [[ -n "${VA_SYNTHETIC_RUN:-}" ]]; then
  printf '<details %s><summary>Synthetic preparation detail</summary><table><tbody>\n' "${synthetic_open}"
  dashboard_synthetic | section_status_rows
  printf '</tbody></table></details>\n'
fi)

$(if [[ -n "$ENRICH_ROWS" ]]; then
  printf '<details id="enrich-detail" open><summary>Enrichment &mdash; <code>%s</code></summary>\n' "${VA_RUN_ROOT##*/}"
  printf '<table><thead><tr><th>Year</th><th>Generate + verify</th><th>Controls</th><th>Rows replaced / kept</th><th>State</th></tr></thead><tbody>\n'
  printf '%s' "$ENRICH_ROWS"
  printf '</tbody></table></details>\n'
fi)

<details id="sje-detail"${corpus_hidden}>
<summary>SJE generation and posting &mdash; <code>$( (( RUN_MODE )) && printf '%s' "${VA_RUN_ROOT##*/}" || printf '%s' "$STAMP" )</code></summary>
<table>
<thead>
<tr>
  <th>Year</th>
  <th colspan="3">— SJE GENERATION —</th>
  <th colspan="3">— POSTING —</th>
  <th>State</th><th>Exp months</th>
</tr>
<tr>
  <th></th>
  <th>Pay JEs (ttl)</th><th>PO JEs (2p)</th><th>Merge (2m)</th>
  <th>Post (3)</th><th>GL Bal (20)</th><th>Perm (21)</th>
  <th></th><th></th>
</tr>
</thead>
<tbody>

${YEAR_ROWS}

$(if (( ! RUN_MODE )); then cat <<VIEWS
<tr class="phase-hdr"><td colspan="10">▶ CROSS-YEAR SJE VIEWS — starts after all years finish preparation</td></tr>
<tr>
  <td class="yr">Views (5v)</td>
  ${vc}<td class="dash" colspan="5">—</td>
  <td class="${vsc}">${vstate}</td>
  <td class="prog">all years → 1 pass</td>
</tr>
VIEWS
fi)
</tbody>
</table>
</details>

$(if [[ -n "${VA_REPORT_RUN:-}" || -d "$report_dir" || -d "$report_dir.attempt" ]]; then
  tl=$(dashboard_reporting_timeline "$report_dir")
  if [[ -n "$tl" ]]; then
    tl_details=$(section_timeline_details "$report_dir")
    section_timeline_block extract-detail 'Extract' extract "$tl" "$tl_details" \
      'One process per IPID range, each reading that range&rsquo;s posted months for every fiscal year in the window. At most the lane count run at once. Rows are drawn from the launch receipt before they start. The bar is drawn on the same time axis as the Reporting section.'
    section_timeline_block reporting-detail 'Reporting (views and reduce)' reporting "$tl" "$tl_details" \
      'The views (5w: A, B, C, D, F and G in the day-one flow; E and R only in an earlier run) and the cross-vendor reduce (5r) are separate processes. They start together when all extracts commit and run under the shared job-slot admission, so a start time includes any wait for a slot.'
  else
    printf '<section aria-labelledby="reporting-heading"><h2 id="reporting-heading">Reporting</h2><table>\n'
    printf '<thead><tr><th scope="col">Process</th><th scope="col">Status</th><th scope="col">Partial sort</th><th scope="col">Elapsed</th><th scope="col">Details</th></tr></thead><tbody>\n'
    section_reporting_rows "$report_dir"
    printf '</tbody></table></section>\n'
  fi
fi)

<h2>Refresh / Monitor</h2>
<div class="cmd"># Re-generate this file (or use --watch for auto-loop). The page does not reload itself: use its Refresh button.
bash scripts/corpus_dashboard_html.sh           # write once
bash scripts/corpus_dashboard_html.sh --watch   # re-write every 20s (VA_DASHBOARD_INTERVAL=600 for every 10 min)

# Open both dashboards (HTML --watch + terminal) — same as auto-launch from run_full_corpus.sh
bash scripts/open_run_windows.sh 15

# Check process alive
kill -0 \$(pgrep -f run_full_corpus.sh) 2>/dev/null &amp;&amp; echo running || echo stopped</div>

<footer>Made with IBM Bob &mdash; <code>scripts/corpus_dashboard_html.sh</code> &rarr; <code>corpus_dashboard.html</code> &mdash; see <code>docs/CORPUS_DASHBOARD.md</code> to extend</footer>
<script>
document.getElementById("refresh-btn").addEventListener("click", () => location.reload());
(function () {
  const el = document.getElementById("age");
  const t0 = Number(el.dataset.epoch);
  function show() {
    const s = Math.max(0, Math.floor(Date.now() / 1000) - t0);
    const m = Math.floor(s / 60), h = Math.floor(m / 60);
    el.textContent = "(" + (h > 0 ? h + "h " + (m % 60) + "m" : m > 0 ? m + "m" : s + "s") + " ago)";
    el.classList.toggle("stale", s > 600);
  }
  show(); setInterval(show, 30000);
})();
const sjeDetail = document.getElementById("sje-detail");
try {
  const key = "ledger-lab-sje-detail-open";
  const stored = sessionStorage.getItem(key);
  if (stored !== null) sjeDetail.open = stored === "true";
  sjeDetail.addEventListener("toggle", () => sessionStorage.setItem(key, String(sjeDetail.open)));
} catch (_) {}
</script>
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
  interval="${VA_DASHBOARD_INTERVAL:-20}"
  [[ "$interval" =~ ^[1-9][0-9]{0,5}$ ]] || { printf 'VA_DASHBOARD_INTERVAL must be a positive number of seconds\n' >&2; exit 2; }
  printf 'Watching — writing %s every %ss. Ctrl-C to stop.\n' "$OUT" "$interval" >&2
  while true; do write_once || printf 'render error — will retry\n' >&2; sleep "$interval"; done
else
  write_once
fi
