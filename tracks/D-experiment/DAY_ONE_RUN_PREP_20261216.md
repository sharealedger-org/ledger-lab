# Day-one run: preparation for a new session (2026-12-16)

Mode 1 (Build). Author: the building session. **Nothing here has been launched on Virginia data.** A new session launches it.
Spec: [`DAY_ONE_FLOW_SPEC_20261216.md`](DAY_ONE_FLOW_SPEC_20261216.md). Plan: [`PHASE2_CONCLUDING_PLAN_20261216.md`](PHASE2_CONCLUDING_PLAN_20261216.md).
Labels: `observed` (seen in code or a run this session), `owner` (owner's decision), `inferred`.

## 1. What the day-one flow is

SJE → posting once → `LDGR` files. Extract and all reporting read **`LDGR` plus reference files only**. No SJE is opened after posting.

| Stage | Reads | Writes | Changed from the failed run |
|---|---|---|---|
| prep, enrich | (unchanged) | SJE | none |
| post | merged SJE, once | `LDGR<yyyy>.csv` per range and month, `posted_months.csv`, hard-linked SJE | `VA_CLOSING_STATE=false`: **no `monthly_close.csv`, no `latest_close.csv`**. `SJE_IL_TIE` per range-month, fails before publish. |
| extract | `LDGR` + references | per-partition view partials, `view_vendor_year_survival.csv`, `spill_all.csv`, `view_control.csv`, `aim_*`, `movement_history`, `balance_history`, `relationships`, `vendor_*` | `VA_LEDGER_ONLY=true`: no SJE input, no `movement_source_detail`, no `analysis_packets`, no synthetic histories |
| report | extracts' partials | views **A B C D F G**, cross-vendor reduce | E and R are not produced. |

`owner` (2026-12-16): the IL is proved as written; the month of A, F and G is the ledger period; the SJE-to-IL tie lives in posting; View E, the event records and "IL plus event sequence" are retired; SJE-analysis views are eliminated; `monthly_close.csv` was a CCP-era deliverable carried into the corpus flow by mistake.

## 2. Pass plan (declared against the actual flow)

| Pass | Producer → consumer | Order | Full read | Spill or sort | Receipt | Waits for | New pass? |
|---|---|---|---|---|---|---|---|
| SJE read for posting | merged SJE → `postFresh` | SJE key order | once per month file | none | `posted_months.csv`, `SJE_IL_TIE` | prep commit | no (was already one) |
| LDGR read for extract | `LDGR` → `ReportingPass` | IPID range | once per range | view partial runs, `spill_all.csv` | `EXTRACT_COMPLETE`, `view_control.csv` | that range's post commit | no (replaces the SJE+LDGR double read) |
| partial merge | partial runs → `5w` | view key | partial runs only | none | `VIEW_<v>_COMPLETE` | all extracts | no |
| `5r` | `spill_all.csv` → `cross_vendor_totals.csv` | report key | spill only | bounded sort | `REPORT_COMPLETE` | all extracts | no |

Removed against the failed run: the extract's second read of SJE detail, the row-level `movement_source_detail` copy, and the monthly close file writes (129 GiB for ranges 0 to 3 in the failed run, `observed` in `FAILED_RUN_EVIDENCE_20261216.md`). **No physical pass is added.** The SJE-to-IL tie reuses the totals posting already computes while it reads the SJE once (`inferred` from the code: counts and sums are accumulated in the same loop).

Critical path (`inferred`): posting per range, then that range's extract; the views wait on all extracts (a declared barrier: views span IPID ranges, see `docs/CKB_LAYER_EXECUTION_MODEL.md#views-across-ipid-partitions`). Parallelism is unchanged: ranges post and extract concurrently under the driver's admission.

## 3. What was built and tested (observed this session)

| Item | Evidence |
|---|---|
| `closingState=false` in `MonthlySegmentPosting` and `VA_CLOSING_STATE` in `run_monthly_segment_posting.sh`; the driver sets it for the corpus flow; CCP default is `true` | `PostingTieSpec` posts monthly with no observer; fixture run has no close files |
| `SJE_IL_TIE` in `ExpandedInstrumentLedger.postFresh` | `PostingTieSpec` passes and a four-case must-fail (rows, offset rows, direct amount, offset amount) |
| `LedgerViews` plus `ReportingPass` `ledgerOnly` | `LedgerViewsSpec`: byte equal to the SJE-fed views when no cell has a negative line; the negative-line case and the refusal must-fail |
| Scripts: `run_reporting.sh --ledgerOnly`, `VA_LEDGER_ONLY` | `test_unattended_parallel.sh` on the fixture |
| Test and dashboards updated to six views | `test_unattended_relaunch.sh`, `dashboard_full_corpus.sh`, `corpus_dashboard_html.sh` |

Fixture result (`/tmp/parallel_test_20261216d`, the 4-year unattended-parallel fixture, `observed`): all six ledger-fed views equal the SJE-fed single-JVM views byte for byte; `ledger_inexact_sides=0`; 40,620 ledger rows read; the posting tie PASS on every range-month.

## 4. Known differences from the SJE-fed views (stated, not hidden)

1. **Inexact cells.** For a ledger key whose side has both negative and nonnegative lines, View C `min_order_amount` and View F `stddev_line_amount` cannot be recovered exactly from the IL measures. Policy in code: min contributes 0 (lower bound), sum of squares contributes the all-lines value (upper bound). Every such side is counted in `view_control.csv` as `ledger_inexact_sides` and `ledger_inexact_lines`. `observed` on the unit fixture with an added negative line: C min 10 → 0, F stddev 31.78 → 56.66; every other column and view equal. `unknown`: how many Virginia cells are affected. **First action of the run review: read the totals of `ledger_inexact_sides` and `ledger_inexact_lines` across the extracts.** If non-zero and the owner wants exact values, that is an owner decision (it changes the IL's measure set, which `owner` said stays as written).
2. **Month.** The month of A, F and G is the ledger period. Where the ledger period and the transaction date fall in different months, rows land in a different month than the SJE-fed view. `owner` decision. Not measured on Virginia. The fixture has none.
3. **Movement-derived outputs** (`aim_*`, `movement_history`, `relationships`, `reconciliation`, `vendor_activity`) are now fed from ledger measures (counts N, NPos, NNeg; sums). `reconciliation.csv` no longer compares SJE to IL here, because posting does; its row set is empty in this flow. `inferred`: the AIM outputs match the earlier ones where lines are not netted within a key. **Not compared on Virginia.** Anyone who consumes them must check first.
4. **`relationships`** for the direct leg uses the key's absolute amount `SumPos - SumNeg`, which equals the old per-line sum of absolute amounts. `inferred`, covered only by the fixture's lack of differences.

## 5. Open items the new session must settle before launch

- **Start gate** (`owner`): `profiles/enriched_full.profile` has `minStartGiB=400`; free disk was 220 GiB at 14:44 AZT. The run's own estimate is 30 to 40 GiB (`inferred`, from about 1,700 bytes per ledger row, not a measurement). The `prep/` (215 GiB) and `enriched/` (32 GiB) outputs are kept, so a relaunch uses `minFreeGiB=50`. The new session needs the owner's yes to relaunch from `--relaunch post` and which gate applies.
- **Launch receipt.** The script hashes changed, so the receipt is new. Build identity is dirty until the commit that follows this document.
- **Python.** No Python was written for the engine. Python was used only to edit scripts (document and code editing, `owner` exception).
- **Not run on Virginia data:** the ledger-only extract, the posting without closes, the tie. Run the fixture tests first in the new session: `scripts/test_unattended_parallel.sh` and `scripts/test_unattended_relaunch.sh`.
- **Pivot-theorem test:** separate effort; fixture, GL arm and CAR choice are still open (`SESSION_HANDOFF.md`, 14:45 AZT).
- **Stale CCP scripts** (six) are not fixed yet.
- **Retired View E code and evidence** (`data/test_evidence/view_e_launch_20261215/`, `PartitionViews` E and R paths, view-contract §6.1/§6.4) are untouched; CCP and the old flow still call them.

## 6. Relaunch command (for the new session, after the owner's yes)

```bash
cd ~/workspace/sharealedger/ledger-lab
bash scripts/run_unattended.sh --relaunch post \
  --profile profiles/enriched_full.profile \
  --dataRoot ~/workspace/va_fresh_root \
  --workRoot ~/workspace/va_fresh_root/enriched_full_20261216_r2 \
  --identityMap "$PWD/data/test_evidence/phase1_identity_upgrade_20261116/identity_map.csv"
```

`observed`: `run_unattended.sh` requires `--identityMap` as an absolute path when the profile has `enrich=true`. `inferred`: the rest of the argument set mirrors `launch_receipt.txt` (`data_root`, `identity_sha256`) and contract §9. Verify against the receipt before running. The earlier `post/` was removed, so `--relaunch post` starts posting from the kept SJE catalogs; confirm `prep/FY<yy>/monthly_journal` is present for all fourteen years.
