# Corpus Dashboard

**When asked to show, build, or update a dashboard: use and improve these two permanent files. Do not create a new one.**

| File | Purpose |
|---|---|
| [`scripts/corpus_dashboard_html.sh`](../scripts/corpus_dashboard_html.sh) | **Primary.** HTML snapshot → `corpus_dashboard.html` (VS Code / browser). Contains projection ETA, rows-handled, full per-year + reporting + MILM view. Auto-refreshes every 30s. |
| [`scripts/dashboard_full_corpus.sh`](../scripts/dashboard_full_corpus.sh) | **Headless fallback.** Terminal live dashboard (refresh loop, `clear` + reprint). Used when no GUI desktop is available (SSH, CI). |

`corpus_dashboard.html` is `.gitignored` (generated output). The two scripts are versioned.

**The correct dashboard launches automatically** when `run_full_corpus.sh` starts on macOS (unless `--noDashboard` is passed). [`scripts/open_run_windows.sh`](../scripts/open_run_windows.sh) detects GUI vs headless:

- **GUI** (`loginwindow` present): starts `corpus_dashboard_html.sh --watch` as a background process (no Terminal window), then calls `open corpus_dashboard.html` to open it in VS Code or the default browser.
- **Headless / SSH** (no `loginwindow`): `exec`s `dashboard_full_corpus.sh` directly in the current shell.

---

## How to invoke manually

```bash
# Preferred: open both dashboards (GUI) or terminal only (headless) — same as auto-launch
bash scripts/open_run_windows.sh 15

# HTML only (open in VS Code — right-click corpus_dashboard.html → Open with Live Preview)
bash scripts/corpus_dashboard_html.sh           # write once
bash scripts/corpus_dashboard_html.sh --watch   # re-write every 20s

# Terminal only (headless / SSH)
bash scripts/dashboard_full_corpus.sh           # refresh every 30s
bash scripts/dashboard_full_corpus.sh 10        # refresh every 10s
```

---

## Data sources (read-only, no engine side effects)

Both scripts read from:

| Variable | Default | Contents |
|---|---|---|
| `$VA_LOGS` | `$HOME/workspace/va_fresh_logs` | Per-year prep/chain logs, wall-clock CSV, markers |
| `$VA_OUT`  | `$HOME/workspace/va_fresh_root/output_full` | Generation dirs, report output |

Key files read:

| File | Phase |
|---|---|
| `$VA_LOGS/corpus_wallclock_<stamp>.csv` | Run config: years, lanes, build SHA, vendor master |
| `$VA_LOGS/run2_prep_fy<yy>.log` | JE generation (ttl/2p/2m) per year |
| `$VA_LOGS/run2_chain_fy<yy>.log` | Posting (3/20/21) per year |
| `$VA_LOGS/run2_report_sort_fy<yy>.log` | Report sort per year |
| `$VA_LOGS/run2_views.log` | Reporting driver (extract + combine) or 5v |
| `$VA_LOGS/markers_<stamp>/prep_<yy>.ok` | Prep committed for year |
| `$VA_LOGS/markers_<stamp>/chain_<yy>.ok` | Chain committed for year |
| `$VA_LOGS/markers_<stamp>/report_sort_<yy>.ok` | Report sort committed for year |
| `$VA_OUT/FY<yy>.generations/<run>/SortedJEFY<yy>_*.csv` | Expenditure month files (count = progress) |
| `$VA_OUT/report_order/FY<yy>/SORT_COMPLETE` | Report sort complete marker |
| `$VA_OUT/REPORT/EXTRACT_COMPLETE` | Reporting extract complete |
| `$VA_OUT/REPORT/REPORT_COMPLETE` | Full reporting complete |

---

## Pipeline phases (end-to-end flow)

The HTML dashboard renders these phases as labelled sections in one table.
Add new phases by following the pattern below.

```
Phase 0 — PRE-RUN (not yet in dashboard — add when needed)
  Synthetic prep:   SyntheticPayrollPrep (step spp), SyntheticRevenuePrep (step srp)
  VendorMaster:     VendorMasterBuild (step vmb) → data/VendorMaster_full.csv
  eVA crosswalk:    EvaCrosswalk (step xwalk) → data/eva_crosswalk_v*/

Phase 1 — JE GENERATION (per year, parallel prep lanes)
  ttl   APA expenditure + revenue CSV → balanced SJE pairs  (run2_prep_fyYY.log)
  2p    PO purchase-order CSV → balanced SJE pairs           (run2_prep_fyYY.log)
  2m    merge ttl + 2p into one sorted partition              (run2_prep_fyYY.log)
  → commits prep_YY.ok

Phase 2 — POSTING / GL (per year, chain pool width=2 by default)
  3     Post SJEs to Universal Journal                       (run2_chain_fyYY.log)
  20    GL balance check                                     (run2_chain_fyYY.log)
  21    Permutation views                                    (run2_chain_fyYY.log)
  → commits chain_YY.ok
  5v    Cross-year CKB view pass (non-expanded runs)         (run2_views.log)
        starts when ALL prep_YY.ok exist, overlaps posting

Phase 3 — REPORT SORT (per year, parallel after each chain_YY.ok)
  ReportingSort  sort posting output for vendor range queries (run2_report_sort_fyYY.log)
  → writes report_order/FY<yy>/SORT_COMPLETE

Phase 4 — REPORTING (global, expanded runs with --reportWorkers N)
  extract workers   parallel vendor-range extract JVMs       (run2_views.log driver)
  combine           merge worker outputs                     (run2_views.log driver)
  → writes REPORT/EXTRACT_COMPLETE, REPORT/REPORT_COMPLETE

Phase 5 — POST-RUN (not yet in dashboard — add when needed)
  eVA crosswalk v2  re-run crosswalk with pipeline VendorMaster
  AIM / QILM        archetype signals, three-model experiment
  Zenodo upload     reference data publication
```

---

## How to extend the HTML dashboard

Each phase is a separate `section_*()` function in [`corpus_dashboard_html.sh`](../scripts/corpus_dashboard_html.sh).
To add a new phase (e.g. synthetic prep progress, download status):

1. **Add a section function** following this pattern:
   ```bash
   section_my_phase() {
     local state="queued" sc="st-queued"
     [[ -f "$L/my_phase.log" ]] && { state="running"; sc="st-active"; }
     [[ -f "$MY_MARKER"      ]] && { state="DONE";    sc="st-done";   }
     printf '<tr><td class="yr" colspan="4">My Phase</td>
       <td class="%s">%s</td><td colspan="4"></td></tr>\n' "$sc" "$state"
   }
   ```

2. **Insert a phase-header row and call it** from `render()` at the right position:
   ```html
   <tr class="phase-hdr"><td colspan="9">▶ MY PHASE — description</td></tr>
   ```

3. **Document the new log/marker paths** in this file under "Data sources".

4. **Add a summary card** to the `.cards` div if the phase has a useful aggregate count.

The terminal dashboard ([`dashboard_full_corpus.sh`](../scripts/dashboard_full_corpus.sh)) is a separate
implementation with its own display logic. Update it in parallel when adding a new phase that
the terminal view should also show.

---

## Design constraints

- Both scripts are **read-only** — they parse log files and marker files; they never invoke engine steps or modify run state.
- `corpus_dashboard.html` auto-refreshes every 30s via `<meta http-equiv="refresh" content="30">`.
- Font sizes are intentionally small (10–11px body, 9px table) to fit a small screen alongside VS Code.
- The terminal dashboard uses `clear` + reprint to simulate a live display; it is suitable for a dedicated Terminal window.
- The HTML dashboard is suitable for VS Code's Live Preview pane next to the editor.

---

## Planned extension: GERS-005 partition worker rows (do not implement before the engine change)

When GERS-005 (ARE IPID-partitioned output) is implemented, both dashboard scripts must be
updated **in the same commit** as the orchestration change. The design is recorded in full in
[`docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md`](GENEVAERS_CAPABILITY_GAP_REGISTER.md) under
"Dashboard contract". Summary:

**While partition workers are running (chain_{yr}.ok absent, run2_chain_fy{yr}_p*.log present):**
Each year row expands to N posting sub-rows:
```
FY2003     | 793s ok | —       | —    | JEs done
FY2003/p0  | —       | RUN 4:12| —    | posting p0
FY2003/p1  | —       | 241s ok | —    | posted p1
FY2003/p2  | —       | RUN 2:58| —    | posting p2
FY2003/p3  | —       | RUN 3:44| —    | posting p3
```

**Once complete (chain_{yr}.ok present — written after LDGR concat):**
Collapses back to single year row, state "posted", same as today.

**Fallback:** `post_partitions` absent or 1 in wallclock header → current behaviour,
no partition sub-rows. Zero regression on existing runs.

**New marker paths to add to "Data sources" table when implemented:**
| File | Phase |
|---|---|
| `$VA_LOGS/run2_chain_fy<yy>_p<k>.log` | Partition posting (step 3) |
| `$VA_LOGS/markers_<stamp>/chain_<yy>_p<k>.ok` | Partition k posting committed |
| `$VA_LOGS/markers_<stamp>/chain_<yy>_concat.ok` | LDGR concat committed |
