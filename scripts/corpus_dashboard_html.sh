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
# Pipeline phases rendered (extend here as new phases are added):
#   PREP       per year, parallel lanes:  ttl (APA→SJE) · 2p (PO→SJE) · 2m (merge)
#   CHAIN      per year, chain pool:      3 (Post) · 20 (GL Bal) · 21 (Permute)
#   RPT SORT   per year, parallel:        ReportingSort  (starts per year after chain.ok)
#   REPORTING  global:                    extract workers · combine · REPORT_COMPLETE
#   VIEWS (5v) global:                    cross-year CKB view pass (non-expanded runs only)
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
    run)  printf '<td class="run">%dm%02ds</td>'     $(( $2/60 )) $(( $2%60 )) ;;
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
state_td() {  # state_string
  local s="$1" c
  case "$s" in
    DONE|PASS)      c="st-done"   ;;
    *JE*|Posting|RUN*) c="st-active" ;;
    "JEs done"|sorted) c="st-prep"  ;;
    FAILED)         c="st-fail"   ;;
    *)              c="st-queued" ;;
  esac
  printf '<td class="%s">%s</td>' "$c" "$s"
}
pbar_td() {   # done total label
  local pct=$(( $1 * 100 / (${2:-1}) ))
  printf '<td class="prog"><div class="pbar"><div class="pfill" style="width:%d%%"></div></div>%s</td>' \
    "$pct" "$3"
}
# single-row global stage: label | — | state | — | state_badge
global_tr() {  # label state
  printf '<tr><td class="yr" colspan="4">%s</td>%s<td colspan="4"></td></tr>\n' \
    "$1" "$(state_td "$2")"
}

# ── section builders ──────────────────────────────────────────────────────────

section_prep_chain() {
  # Combined per-year table: PREP (ttl/2p/2m) + CHAIN (3/20/21) side by side
  # Returns HTML into stdout; callers capture with $()
  local YEARS="$1" M="$2"
  local NPREP=0 NCHAIN=0 NTOT=0 rows=""
  for y in ${YEARS//,/ }; do
    NTOT=$(( NTOT + 1 ))
    local plog="$L/run2_prep_fy$y.log"
    local clog="$L/run2_chain_fy$y.log"

    # state
    local state="queued"
    [[ -f "$plog" ]] && state="JE gen"
    [[ -n "$M" && -f "$M/prep_$y.ok"  ]] && { state="JEs done"; NPREP=$(( NPREP+1 )); }
    [[ -f "$clog" ]] && state="Posting"
    [[ -n "$M" && -f "$M/chain_$y.ok" ]] && { state="DONE";     NCHAIN=$(( NCHAIN+1 )); }
    [[ -n "$M" ]] && { [[ ! -f "$M/prep_$y.fail"  ]] || state="FAILED"; }
    [[ -n "$M" ]] && { [[ ! -f "$M/chain_$y.fail" ]] || state="FAILED"; }

    # exp/rev file count → progress
    local gen_dir; gen_dir=$(ls -d "$O/FY${y}.generations/"* 2>/dev/null | head -1 || true)
    local exp_done=0 rev_done=0
    if [[ -n "$gen_dir" ]]; then
      exp_done=$(ls "$gen_dir"/SortedJEFY${y}_*_exp.csv 2>/dev/null | wc -l | tr -d ' ')
      rev_done=$(ls "$gen_dir"/SortedJEFY${y}rev.csv    2>/dev/null | wc -l | tr -d ' ')
    fi
    local rev_txt=""; (( rev_done > 0 )) && rev_txt="+rev"

    # prep cells
    local cr="" rr=""
    for step in ttl 2p 2m; do
      stat_step "$plog" "$step"
      cr+="$(cell_td "$ST" "$SV")"
      rr+="$(rows_td "$ST" "$RI" "$RO")"
    done
    # chain cells
    for k in 0 1 2; do
      local step; case $k in 0) step=3;; 1) step=20;; 2) step=21;; esac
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

  # export counters via global-ish names (bash can't return values easily)
  _NPREP=$NPREP; _NCHAIN=$NCHAIN; _NTOT=$NTOT
  printf '%s' "$rows"
}

section_report_sort() {
  # Per-year report-sort rows (run2_report_sort_fyYY.log, marker report_sort_YY.ok/.fail)
  local YEARS="$1" M="$2"
  local NSORTED=0 rows=""
  for y in ${YEARS//,/ }; do
    local rlog="$L/run2_report_sort_fy$y.log"
    local state="queued" sc="st-queued"
    [[ -f "$rlog" ]] && { state="sorting"; sc="st-active"; }
    [[ -n "$M" && -f "$M/report_sort_$y.ok"   ]] && { state="sorted"; sc="st-prep"; NSORTED=$(( NSORTED+1 )); }
    [[ -n "$M" && -f "$M/report_sort_$y.fail" ]] && { state="FAILED"; sc="st-fail"; }
    local sort_dir="$O/report_order/FY${y}"
    local sort_ok=""; [[ -f "$sort_dir/SORT_COMPLETE" ]] && sort_ok="✓"
    rows+="<tr>
  <td class=\"yr\">FY20${y}</td>
  <td class=\"${sc}\" colspan=\"6\">${state}${sort_ok}</td>
  <td colspan=\"2\"></td>
</tr>"
  done
  _NSORTED=$NSORTED
  printf '%s' "$rows"
}

section_reporting() {
  # Global reporting phase: workers, combine, REPORT_COMPLETE
  # run2_views.log is the reporting driver log (whether expanded or 5v)
  local vlog="$L/run2_views.log"
  local report_dir="$O/REPORT"

  # check for REPORT_COMPLETE marker
  local state="waiting" sc="st-queued"
  local extract_done=0 combine_done=0 report_done=0

  if [[ -f "$vlog" ]]; then
    state="running"; sc="st-active"
    # count extract worker logs
    extract_done=$(ls "$L"/run2_extract_*.log 2>/dev/null | wc -l | tr -d ' ')
  fi
  [[ ! -f "$report_dir/EXTRACT_COMPLETE" ]] || { extract_done=1; }
  [[ ! -f "$L/views.fail"                ]] || { state="FAILED"; sc="st-fail"; }
  [[ ! -f "$report_dir/REPORT_COMPLETE"  ]] || { state="DONE"; sc="st-done"; report_done=1; }

  # elapsed from views_start in wallclock
  local W; W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1 || true)
  local vs; vs=$(awk -F, '$1=="views_start"{print $2}' "${W:-/dev/null}" 2>/dev/null || true)
  local elapsed_str=""
  if [[ -n "$vs" ]]; then
    local e=$(( $(date +%s) - vs ))
    elapsed_str="  $(printf '%dm%02ds elapsed' $(( e/60 )) $(( e%60 )))"
  fi

  printf '<tr><td class="yr" colspan="4">Reporting (extract + combine)</td>
  <td class="%s">%s%s</td><td colspan="4"></td></tr>\n' \
    "$sc" "$state" "$elapsed_str"
}

# ── main render ───────────────────────────────────────────────────────────────
render() {
  # run config
  local W M STAMP YEARS LANES GIT VM T0 NOW ELAPSED EF ALIVE AC
  W=$(ls -t "$L"/corpus_wallclock_*.csv 2>/dev/null | head -n 1 || true)
  M=$(ls -dt "$L"/markers_* 2>/dev/null | head -n 1 || true)
  STAMP=$(basename "${W:-x}" .csv | sed 's/corpus_wallclock_//' || echo "unknown")
  YEARS=$(sed -nE 's/^# years=([0-9,]+).*/\1/p'           "${W:-/dev/null}" 2>/dev/null || true); YEARS="${YEARS:-03,04,05,06,07,08,09,10,11,12,13,14,15,16}"
  LANES=$(sed -nE 's/^# years=.* lanes=([0-9]+).*/\1/p'   "${W:-/dev/null}" 2>/dev/null || true); LANES="${LANES:-4}"
  GIT=$(sed -nE 's/^# git=([0-9a-f]+).*/\1/p'             "${W:-/dev/null}" 2>/dev/null || true); GIT="${GIT:-?}"
  VM=$(sed -nE 's|^# vendor_master=(.+)|\1|p'             "${W:-/dev/null}" 2>/dev/null | xargs basename 2>/dev/null || true); VM="${VM:-?}"
  T0=$(awk -F, '$1=="corpus_start"{print $2}'              "${W:-/dev/null}" 2>/dev/null || true)
  NOW=$(date +%s)
  ELAPSED=$(( NOW - ${T0:-$NOW} ))
  EF=$(printf '%d:%02d:%02d' $(( ELAPSED/3600 )) $(( (ELAPSED%3600)/60 )) $(( ELAPSED%60 )))
  local pid; pid=$(pgrep -f run_full_corpus.sh 2>/dev/null | head -1 || true)
  ALIVE=$( [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null && echo "RUNNING" || echo "STOPPED" )
  AC=$([[ "$ALIVE" == RUNNING ]] && echo "run" || echo "stopped")

  # section rows
  local PREP_CHAIN_ROWS; PREP_CHAIN_ROWS=$(section_prep_chain "$YEARS" "$M")
  local NP=${_NPREP:-0} NC=${_NCHAIN:-0} NT=${_NTOT:-0}

  local RPT_SORT_ROWS; RPT_SORT_ROWS=$(section_report_sort "$YEARS" "$M")
  local NS=${_NSORTED:-0}

  local RPT_ROW; RPT_ROW=$(section_reporting)

  # 5v / simple views (non-expanded path)
  stat_step "$L/run2_views.log" 5v
  local vc; vc=$(cell_td "$ST" "$SV")
  local vstate="waiting" vsc="st-queued"
  [[ "$ST" == none ]] || { vstate=$([[ "$ST" == ok ]] && echo "DONE" || echo "$ST"); vsc=$([[ "$ST" == ok ]] && echo "st-done" || echo "st-active"); }

  local OUT_SIZE DISK_FREE LOAD
  OUT_SIZE=$(du -sh "$O" 2>/dev/null | cut -f1 || echo "?")
  DISK_FREE=$(df -h "$HOME" | awk 'NR==2{print $4}')
  LOAD=$(uptime | sed 's/.*load averages*: //' | awk '{print $1}')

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
  <span>Lanes <b>${LANES}</b></span>
  <span style="color:#9ca3af;font-size:9px">auto-refresh 30s</span>
</div>

<div class="cards">
  <div class="card"><div class="v">${NP}/${NT}</div><div class="l">JE gen done</div></div>
  <div class="card"><div class="v">${NC}/${NT}</div><div class="l">Chain done</div></div>
  <div class="card"><div class="v">${NS}/${NT}</div><div class="l">Rpt sort done</div></div>
  <div class="card"><div class="v">${OUT_SIZE}</div><div class="l">Output size</div></div>
  <div class="card"><div class="v">${DISK_FREE}</div><div class="l">Disk free</div></div>
  <div class="card"><div class="v">${LOAD}</div><div class="l">Load (1m)</div></div>
</div>

<table>
<thead>
<tr>
  <th>Year</th>
  <th colspan="3">— JE GENERATION (prep lanes) —</th>
  <th colspan="3">— POSTING (chain pool) —</th>
  <th>State</th><th>Exp months</th>
</tr>
<tr>
  <th></th>
  <th>Pay JEs (ttl)</th><th>PO JEs (2p)</th><th>Merge (2m)</th>
  <th>Post (3)</th><th>GL Bal (20)</th><th>Permute (21)</th>
  <th></th><th></th>
</tr>
</thead>
<tbody>
${PREP_CHAIN_ROWS}

<tr class="phase-hdr"><td colspan="9">▶ REPORT SORT — per year, parallel pool (starts after each year's chain.ok)</td></tr>
<tr><th>Year</th><th colspan="6">Status</th><th colspan="2"></th></tr>
${RPT_SORT_ROWS}

<tr class="phase-hdr"><td colspan="9">▶ REPORTING — global (extract workers → combine → REPORT_COMPLETE)</td></tr>
${RPT_ROW}

<tr class="phase-hdr"><td colspan="9">▶ VIEWS 5v — cross-year CKB pass (non-expanded runs; starts when all prep.ok)</td></tr>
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
bash scripts/corpus_dashboard_html.sh

# Terminal live dashboard (open in a separate Terminal window)
bash scripts/dashboard_full_corpus.sh

# Check process alive
kill -0 \$(pgrep -f run_full_corpus.sh) 2>/dev/null &amp;&amp; echo running || echo stopped</div>

<footer>Made with IBM Bob &mdash; <code>scripts/corpus_dashboard_html.sh</code> &rarr; <code>corpus_dashboard.html</code> &mdash; see <code>docs/CORPUS_DASHBOARD.md</code> to extend</footer>
</body>
</html>
HTML
}

write_once() {
  # Capture render output first; only write the file if render succeeds
  local html
  html=$(render) || { printf 'Dashboard render failed\n' >&2; return 1; }
  printf '%s\n' "$html" > "$OUT"
  printf 'Dashboard written → %s\n' "$OUT" >&2
}

if (( WATCH )); then
  printf 'Watching — writing %s every 20s. Ctrl-C to stop.\n' "$OUT" >&2
  while true; do write_once; sleep 20; done
else
  write_once
fi
