# Corpus Dashboard

## Principles

There is one dashboard, in two permanent files. It is committed to the repository so every user and every session starts from the same page. Do not create another dashboard, script or one-off HTML artifact.

1. **One dashboard, shaped by the process.** All runs are "unattended" runs of the same pipeline. A new process is added to this page. It does not get a new page.
2. **The header and the cards always show.** They show the run, profile, build, lanes, elapsed clock and the headline counts. A run that does not write the legacy wall-clock files fills them from its own receipts (`dashboard_run_facts`). Never hide them to avoid a missing source.
3. **The overview has one row per phase**, in process order: preflight and build, enrichment, SJE generation, posting, reporting and views, controls, evidence. A phase that runs once per fiscal year shows `n/N` and the wall time from its first start to its last end. Do not list every stage.
4. **Detail lives in collapsible sections, in process order.** A new process adds one overview row and one collapsible section placed where the process sits in the flow. Existing sections keep their layout. Enrichment is just before "SJE generation and posting".
5. **Read-only.** The dashboard reads receipts and logs. It runs no engine step, changes no run file, and is safe to edit while a run is in flight. The driver and the scripts it hashes are not.
6. **Show "—" for anything the run does not measure.** Do not estimate or back-fill. A missing value is information.
7. **A change names the process it adds, and is checked on a finished run and a live run.** Record the check in this file. Keep the old `run_full_corpus.sh` view unchanged unless the owner asks.
8. **Draw the structure before the process runs.** The shape of a later stage is usually known from the launch receipt or the code (for example `ranges=8` gives eight extracts, and there are always eight views and one reduce). Show those rows as Queued in their collapsible section from the start. They fill in as receipts appear. Do not wait for the first receipt to create the section.
9. **One section per process, in the process's own unit.** Extracts are one process per IPID range, not per fiscal year. The views are one process per view. Read the launching script and name the unit it really uses before labelling a row. Extract and Reporting are separate sections because they are separate processes with a barrier between them. A tool-first table plus a second table or chart of the same processes is duplication: replace the old one.
10. **Show parallelism, not only elapsed time.** Elapsed time hides overlap. Give each process a start and an end on one time axis shared by the related sections, and show the peak number running at once. Say what each start time means. An extract starts when its `STARTED` receipt is written, which is after job-slot admission. A view starts when its log is created, so it includes any wait for a slot.
11. **Both dashboards use one reader.** The terminal and HTML views call the same shared functions in `scripts/dashboard_full_corpus.sh` (`dashboard_run_stages`, `dashboard_run_facts`, `dashboard_reporting_timeline`). Change the reader once and render it in both. Do not give the HTML page its own parsing.
12. **An unattended run reads only its own receipts.** When `VA_RUN_ROOT` is set, ignore the legacy wall-clock and marker files, and build the run name, years, lanes and ranges from `launch_receipt.txt`.

### Working practices

- **Test the empty state.** Render a run before the process starts (all Queued, nothing to measure), a finished run, and the legacy path. The scripts run under `set -u`, and a variable that is only set once something has started stops the render with no output. Check the live page after each change, not only the finished fixture.
- **Edit the repository files in place.** Do not splice code through scratch files in `/tmp`. The dashboard is committed so that every new user gets it.
- **A running watcher holds the old script.** After editing, stop the `--watch` process and start it again, using the tool's background option so it survives. Run a one-off render in the foreground with a timeout.
- **The page does not reload itself.** It has a Refresh button and a "Rendered HH:MM:SS (N ago)" stamp that turns red after 10 minutes. The button only reloads the file, so it shows the last render. `--watch` writes a fresh render every 20 s, or every `VA_DASHBOARD_INTERVAL` seconds. Each render costs a few CPU-seconds on a loaded machine, so use a long interval (for example 600) while a run needs the CPU, or render once with no `--watch`.
- **The driver is off limits while a run is in flight.** Dashboard scripts are safe to edit. `run_unattended.sh` and the scripts its launch receipt hashes are not.
- **Report what you saw.** In this file, record which run each change was checked on and what was not yet seen (for example a section that has only been seen Queued on a live run).

## Files

Use the two permanent dashboard scripts. Both are read-only and share the same workflow status reader.

| File | Purpose |
|---|---|
| [HTML dashboard](../scripts/corpus_dashboard_html.sh) | Renders `corpus_dashboard.html` for browser or VS Code preview. The generated file is ignored by Git. |
| [Terminal dashboard](../scripts/dashboard_full_corpus.sh) | Shows the same workflow stages plus corpus details in a terminal. |

The full-corpus launcher opens the dashboard on macOS unless `--noDashboard` is passed. [Dashboard launcher](../scripts/open_run_windows.sh)

## Select the stages to monitor

Set the directories to the outputs of the selected jobs before opening the dashboard. A path can be specified before its job creates it. Leave an optional path unset to omit its stage.

```bash
export VA_SYNTHETIC_RUN=/path/to/generation-run
export VA_LOGS=/path/to/corpus-logs
export VA_OUT=/path/to/corpus-output
export VA_REPORT_RUN=/path/to/report-output
export VA_AIM_RUN=/path/to/aim-output
export VA_CLEANUP_RUN=/path/to/cleanup-evidence

bash scripts/open_run_windows.sh 15         # macOS
bash scripts/corpus_dashboard_html.sh --watch
bash scripts/dashboard_full_corpus.sh 15    # or 0 for one snapshot
```

For a generation-only, AIM-only or cleanup-only dashboard, also set `VA_DASHBOARD_CORPUS=0`. For a corpus-only dashboard, set `VA_LOGS` and `VA_OUT`. Their default values match the full-corpus launcher.

## Unattended run (`run_unattended.sh`)

`scripts/run_unattended.sh` exports `VA_RUN_ROOT=<workRoot>`. Set the same variable before opening either dashboard:

```bash
VA_RUN_ROOT=/path/to/workRoot bash scripts/open_run_windows.sh 15
VA_RUN_ROOT=/path/to/workRoot bash scripts/dashboard_full_corpus.sh 0
```

The shared reader (`dashboard_run_stages` in `scripts/dashboard_full_corpus.sh`) prints one overview row per phase from `workRoot/stages/<id>/{STARTED,COMPLETE,FAILED}`:

| Row | Stages read | Detail shown |
|---|---|---|
| Preflight and build | `preflight`, `compile` | `n/2` and wall time |
| Enrichment | `enrich-<yy>` per year | `n/N` and wall time |
| SJE generation | `prep-<yy>` per year | `n/N` and wall time |
| Posting | `post` | state and wall time |
| Reporting and views | `extract` | wall time, `VIEW_<v>_COMPLETE` count out of 8, reduce state |
| Controls, Evidence | `controls`, `evidence` | state and wall time |
| Run | `RUN_COMPLETE`, `RUN_STATUS` | final state or current stage |

A failed phase shows the stage, its return code and its log path. A phase after a failure shows Stopped. The header and cards come from `dashboard_run_facts`, which reads `launch_receipt.txt` and the stage files (profile, build, lanes, posting ranges, vendor master hash, enrichment, SJE generation and posting counts, failures, disk free, load). The unattended-run elapsed clock runs from the `preflight` start to `RUN_COMPLETE` or the first failure. When `VA_RUN_ROOT` is set, `VA_REPORT_RUN` defaults to `workRoot/report/run`, the legacy `run2_*` logs and wall-clock file are not read, and the per-partition reporting rows come from the same report directory.

The HTML page for an unattended run has two collapsible detail sections, both in `scripts/corpus_dashboard_html.sh`:

- **Enrichment**, just before the SJE section: per fiscal year, the generate-and-verify time from the stage receipts, controls PASS/FAIL (`enriched/FY<yy>/enrich_controls_<yyyy>.csv`), rows replaced and kept (`logs/enrich-<yy>.log`), and a state. It appears only when the launch receipt has `enrich=true`.
- **SJE generation and posting**, the existing grid with its existing layout: `ttl`, `2p` and `2m` time and rows from `logs/prep-<yy>.log` (same `RESULT` lines as the legacy grid), posting runs and rows from the `RESULT step=3` lines in `post/monthly/*.log`, and a state.

**Reporting timeline.** Reporting is not one process. The extracts are one process per IPID range (`partitions/<n>`, `ranges=` in the launch receipt), and each reads that range's posted months for every fiscal year in the window. They run up to `lanes` at a time. When all extracts commit, the eight view reduces (`5w`, A to G and R) and the cross-vendor reduce (`5r`) start together as separate processes. In the HTML page, reporting is two collapsible sections, **Extract** and **Reporting (views and reduce)**, in process order after the SJE section. Each has one row per process with its state, start offset, elapsed time, details and a bar on one time axis shared by both sections, so overlap is visible. Each header shows how many processes are done and the peak number running at once within that section. The Extract section also shows each partition's partial-sort state. The terminal view keeps its reporting table and adds the same timeline as `#` bars (`dashboard_reporting_timeline` and `dashboard_timeline_summary` in `scripts/dashboard_full_corpus.sh`). Extract start is its `STARTED` receipt, which is written after job-slot admission. View and reduce start is the creation time of its log, so it includes any wait for a slot. End is the commit receipt. The sections are drawn before extract starts: the extract rows come from `ranges=` in `launch_receipt.txt` (`dashboard_planned_ranges`), the views and reduce are fixed, and every row shows Queued with no bar until its receipt appears. When a run has no plan and no partitions, the page falls back to the older single Reporting table. Checked 2026-12-16 on the finished bounded fixture (4 extracts overlapped, then 9 processes at once) and on the live full-scale run before extract (17 Queued rows). Not yet seen filling in on a live run.

**Shown as "—" for an unattended run** because the driver does not write the data: GL Balance (20) and Permutation (21) timings, the exp-month bar, the projection, retries, the corpus output size and the cross-year `5v` row. See TODO.md for the owner's choice on whether to map them or have the driver write the legacy files between runs. Checked 2026-12-16 on the finished bounded fixture (`session-run.tmp/backdate_fixture_20261216/run`, all phases Done) and on the live full-corpus run during enrichment and SJE generation. Posting and extract have not yet been seen at full scale. The legacy path (`VA_RUN_ROOT` unset) was rendered again and is unchanged.

For a CCP-only terminal dashboard, point the permanent terminal script
at the CCP run directory. Its `STATUS` selects the active reporting
attempt and `times.csv` supplies the completed close-package count.

```bash
VA_CCP_RUN=/path/to/ccp-run VA_DASHBOARD_CORPUS=0 bash scripts/dashboard_full_corpus.sh 15
```

## Stage receipts

The browser shows elapsed times and corpus statistics together in the top
summary cards. The SJE detail contains the fiscal-year grid.
Elapsed times use wall-clock timestamps. Synthetic preparation runs
from generation start to the verified-input receipt. The corpus launch handoff
runs from that receipt to `corpus_start` and includes any waiting or machine
sleep. The measured corpus clock uses the corpus start and end events. For a
combined run, workflow elapsed spans generation through the final run status.

| Stage | Evidence |
|---|---|
| Synthetic generation | A separate panel shows source generation, early and late inspections, source assessment, and the verified input receipt. |
| Measured corpus | `corpus_wallclock_<stamp>.csv` and its matching `markers_<stamp>` record run status. The fiscal-year grid keeps each APA, PO, merge, posting, GL, and permutation cell visible after completion. |
| Cross-year reporting | The corpus wall-clock record tracks the SJE view pass. It can start after all years finish preparation, while posting is still in progress. |
| General reporting | `VA_REPORT_RUN` selects the published report and its attempt directory. The overview shows the overall state. The section below the collapsible SJE detail shows one row per IPID extract, with elapsed time and its partial-sort state. Cross-partition reduction has its own row and starts after the partial sorts finish. Combined launches can infer the sibling `report` directory from their corpus output path. |
| Expanded ledger checksums | Expanded monthly runs display the number of fiscal years with a committed `IL_CONTROLS/FY<yy>/REPORT_COMPLETE`. Each check follows its own year's posting commit. |
| Source financial controls | Corpus wall-clock events record final reconciliation to the generated inputs when that check runs. |
| AIM | `STATUS` shows progress for the selected AIM driver. Report files named `aim_*.csv` are listed as artifacts when present. |
| Post-AIM cleanup | The selected cleanup evidence directory records active application and `CLEANUP_COMPLETE`. A preview has no completion receipt. |

The status reader checks stage failure receipts where the producer emits them. Runtime projections apply to corpus SJE generation and posting. Synthetic generation, AIM and cleanup keep their own timing.

The browser dashboard keeps the SJE generation and posting grid in a
collapsible section. The reporting rows stay visible when that grid is closed.
