# Day-one flow specification: build once, extract from the IL only

**2026-12-16 12:05 AZT (clock read 12:02:51, written shortly after) — Bob, mode 3 (Scope), with the owner.** The specification for the second full-corpus run, written for [PHASE2_CONCLUDING_PLAN_20261216.md](PHASE2_CONCLUDING_PLAN_20261216.md) step 3. It is written for mode 1 to build. Mechanism-free: no generator, enrichment or truth file was opened. Statements are `observed` (path and line given), `owner` or `inferred`. **Nothing was built, run or edited in code.**

## 1. Owner decisions made for this spec (2026-12-16, 12:00 AZT)

1. **`owner`:** the IL is proved as written. The measure set is not to be changed for this run.
2. **`owner`:** views A, B, C, D, F and G take their fiscal month from the ledger period, not the transaction date. Values may differ from the earlier SJE-fed views for back-dated rows. The results must say so.
3. **`owner`:** the SJE-to-IL tie moves into posting.
4. **`owner`:** View E, the event records and "IL plus event sequence" are retired (see the plan, section 3).

## 2. The intended flow

| Stage | Reads | Writes | Notes |
|---|---|---|---|
| prep | enriched source | sorted monthly SJE partitions | unchanged |
| post (once, per range) | each month's SJE, once | `LDGR<yyyy>.csv` at monthly period grain, plus the SJE-to-IL tie | no persisted monthly closes |
| extract (per range) | `LDGR` files and reference files only | views A, B, C, D, F, G and the AIM tables | no SJE input |
| reduce | extract partials | cross-partition views | unchanged |

`inferred`: the SJE detail is read once in posting. The failed run read it in posting and again in extract.

## 3. What extract produces today, and where each output would come from

`observed` from `ReportingPass.scala` and `PartitionViews.scala`; the source column is `inferred` from the IL layout (`ExpandedInstrumentLedger.scala:13-23`: the 14 dimensions, contract, commitment and event in the key, and direct and offset N, NPos, NNeg, NZero, Sum, SumPos, SumNeg, Min, Max, SumSq, FirstDate, LastDate).

| Output | Reads today | From the IL? | Note |
|---|---|---|---|
| Views A, B, C, D, F, G | SJE movement rows (`PartitionViews.add`) | Yes | Month from the ledger period (owner decision 2). Columns unchanged. |
| View E, event records | SJE movement rows | Retired | |
| `balance_history.csv` | `LDGR` | Already | |
| `movement_history.csv` | SJE movement rows | Yes | the IL carries the period movement |
| `relationships.csv`, `aggregate_nodes.csv`, `aggregate_links.csv` | debit movement rows by key | Yes | the direct side's Sum, N and SumPos minus SumNeg give signed amount, rows and absolute amount |
| `aim_movements.csv`, `aim_balances.csv`, `aim_combined.csv`, `aim_summary.csv`, `aim_by_agency.csv`, `aim_by_vendor.csv`, `aim_tuples.csv`, `aim_residuals.csv`, `vendor_activity.csv` | movement rows and `LDGR` | Yes | counts from NPos and NZero, amounts from SumPos |
| `reconciliation.csv` | SJE movement against `LDGR` | Moves to posting | owner decision 3 |
| `movement_source_detail.csv` | one row per SJE row | No | **Drop for the full run.** `run_monthly_cutoff_reporting.sh:95` passes `--movementSourceView true`, so the old flow would have written a row-level copy of every movement row. `run_ccp_request.sh:27` reads it from retained CCP directories, so CCP keeps it. |
| `analysis_packets.csv` | SJE rows for named vendors | No | empty unless `--packetVendors` is set; the driver sets none. Drop. |
| `synthetic_*` | only if range references name assignments | n/a | the enrichment path writes none (`run_unattended.sh:230`) |
| `dimension_attributes.csv`, `reference_attributes.csv`, `coverage.csv` | reference files | n/a | not movement-dependent |

## 4. Two findings that change the plan

1. **The monthly closes were not needed by the day-one ledger.** `observed`: expanded posting requires a fresh ledger (`ExpandedInstrumentLedger.scala:94`, "until opening input is wired"), and extract requires the opening amount to be zero (`ReportingPass.scala:24`). `monthly_close.csv` is written by `MonthlyClosingState` in `MonthlySegmentPosting.scala:78-85` and read only by the next month's posting and by `MonthEndReconstruction`. That is 129.0 of 184 GiB for the four committed ranges. `inferred`: it is day-two machinery. **Not verified:** whether `postFresh` can post a month with no closing-state observer at monthly grain. Annual posting passes `None` (`MonthlySegmentPosting.scala:68-69`); the monthly path always passes one.
2. **A row-level copy of the movement was switched on.** See `movement_source_detail.csv` above. It never ran in the failed run, because the run stopped in posting, so its size is unmeasured.

## 5. Risks to settle in the bounded fixture (`inferred`)

- **Negative lines.** Views C and F use the nonnegative commitment lines only (`PartitionViews.scala:153`). The IL's Min, Max and SumSq cover all direct lines in a cell, and NNeg counts the negative ones. Where a cell has negative lines, C's min and max and F's standard deviation cannot be recovered exactly. The enrichment adds negative-amount rows, so this is not rare by assumption. Measure how many cells have `NNeg > 0` on the fixture, then decide whether the value differences are acceptable.
- **Month source.** Back-dated rows moved into July (flagged `BACKDATE_PRE_FY_MOVED`) change the A, F and G months. Quantify on the fixture.
- **The tie.** Posting must emit the SJE-to-IL tie with a case that must fail.
- **Opening-amount assumption.** Everything above holds only for a fresh, day-one ledger.

## 6. Pass plan to declare before launch (AGENTS.md Corpus Launch Gate)

For each transaction or ledger-detail pass, record producer, consumer, key order, reads, sorts, spills, receipt and the commit it waits for. The new flow's claim is: **SJE detail read once (posting); extract reads `LDGR` only; no persisted closes; no row-level movement copy.** The failed run's reads are the comparison. The bounded fixture must show the observed reads against this plan, and an unexplained extra pass blocks launch. Any new physical pass needs the owner's approval.

## 7. Before a relaunch

1. Mode 1 builds the change against this spec on a bounded fixture, with the must-fail cases, and compares the new views with the old on the fixture.
2. The owner decides the start gate. The profile has `minStartGiB=400` (`profiles/enriched_full.profile:36`). Free space is now about 221 GiB. The new flow writes no closes, so it needs `prep/` (215 GiB), `enriched/` (32 GiB), the ledgers (about 1.2 to 1.5 GiB per range-year set; `inferred` about 10 GiB in all) and report spill. The gate needs an owner decision, not a quiet change.
3. **Whether a new launch can reuse the kept `prep/` and `enriched/` was not checked.** `run_unattended.sh` has no resume option that I found, and it runs `prep_all` on every launch (lines 212-215). Reusing them needs a driver change or a new launch that skips those stages.
4. The 12:02 AZT check showed the SJE copy verify still running (`DONE` absent).

## 8. What this does not claim

- Nothing about extract-from-IL time. It is unmeasured.
- Nothing about MILM benefit from the IL.
- The classification in section 3 is from reading code, not from running the fixture.
