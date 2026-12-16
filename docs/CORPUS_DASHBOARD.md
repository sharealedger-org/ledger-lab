# Corpus Dashboard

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

The shared reader (`dashboard_run_stages`) lists every stage under `workRoot/stages/<id>/` (`preflight`, `compile`, one `prep-<yy>` per year, `prep`, `post`, `extract`, `controls`, `evidence`) as Queued, Running, Done, Failed or Stopped with its elapsed time, then the eight `VIEW_<v>_COMPLETE` receipts (A to G and R from `5w`), `5r`, and `RUN_COMPLETE`. A failed stage shows its return code and log path. The unattended-run elapsed clock runs from the `preflight` start to `RUN_COMPLETE` or the first failure. When `VA_RUN_ROOT` is set, `VA_REPORT_RUN` defaults to `workRoot/report/run` and `VA_DASHBOARD_CORPUS` defaults to `0`, so the legacy `run2_*` logs are not read. The per-partition reporting rows come from the same report directory. The stage list now also shows one `enrich-<yy>` row per year. The HTML page has a **Per-year detail** section for an unattended run (`section_run_years` in `scripts/corpus_dashboard_html.sh`, no new dashboard): per fiscal year, the enrichment time (from the stage receipts), enrichment controls PASS/FAIL (`enriched/FY<yy>/enrich_controls_<yyyy>.csv`), rows replaced and kept (`logs/enrich-<yy>.log`), the `ttl`, `2p` and `2m` time and row counts (`logs/prep-<yy>.log`, same `RESULT` lines as the old grid), posting runs and rows (the `RESULT step=3` lines in `post/monthly/*.log`), and a state. The old per-year grid for `run_full_corpus.sh` is unchanged and is hidden when `VA_RUN_ROOT` is set. **Not shown for an unattended run:** GL Balance (20) and Permutation (21) timings, the projection, retries and the exp-month progress bar; the driver does not write the wall-clock and marker files they read. Checked 2026-12-16 on a finished bounded fixture and on the live full-corpus enrichment and prep stages (not yet on posting or extract at full scale).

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
