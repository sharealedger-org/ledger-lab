# Phase 3 design note: back-dated transactions (draft)

**2026-12-16 02:30 AZT (UTC−07:00) — Bob, mode 1 (Build).** Draft from the owner's description in session. Not built. Nothing here is a measured result. Open questions are marked **OPEN**.

## 1. Why this note exists

The first full-corpus enriched Virginia run (work root `va_fresh_root/enriched_full_20261216`, launched 2026-12-16 00:00 AZT) failed in every prep stage with `Posting period 2002/03 is outside FY2003`. The check is `MonthlyJournalSegments.month` (added in `b0508c0`, 2026-12-06). The rows it rejects are PO rows whose `ORDEREDDATE` falls before the fiscal year of the file that holds them. They are back-dated transactions, which Phase 3 is meant to handle. See [`STATUS.md`](../STATUS.md) and [`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md).

Size of the problem (measured on one file, read-only): in `VA_opendata_FY2003.txt` 52,440 records, of which 52,304 are dated inside FY2003 (2002/07 to 2003/02) and 136 are dated before 2002/07 (2001/12 to 2002/06). The audit register records 43,318 PO rows with `ORDEREDDATE` outside the file's FY across the corpus, 592 of 1,037 rows in FY2005. Other years are not counted yet.

## 2. The rule (owner description, 2026-12-16)

Every transaction has an **arrival month** and a **source date**.

- **Arrival month:** the date of the file being processed (original Universal Ledger design). For payment files, the month in the file name.
- **Source date:** the date the originating system gave the transaction. It is always kept, unchanged, in `transTransDate` (col 24).
- **Posting period** (`transFiscalPeriod`, col 22) is the source date's month **if it is inside the open window for the arrival month**. Otherwise it is the arrival month.
- **Open window** (fiscal year July to June, Virginia; assumption, confirm): every month of the arrival's fiscal year, plus every month of the prior fiscal year when the arrival month is one of the first three months of the fiscal year (July, August, September).
- **Future-dated transactions** (source date after the arrival month) are held in TTL and recycled until their month arrives.
- **Flag:** every transaction whose posting period differs from its source month carries a flag naming the rule (for example `BACKDATE_WINDOW_MOVED`), and the receipt counts them. This follows AGENTS.md: a non-observed field is flagged.

| Source date relative to arrival | Posting period | Original date | Flag |
|---|---|---|---|
| Same month | that month | col 24 | none |
| Earlier month, inside the window | the source month (a back-dated post) | col 24 | back-dated |
| Earlier month, outside the window | the arrival month | col 24 | moved |
| Later month | held, recycled until that month arrives | col 24 | held |

## 3. Cost of back-dating (owner)

A transaction posted into an earlier open month changes that month's movement and every later month's opening balance. The ledger handles this by **generating new movement transactions that carry the effect to each affected period**, not by rewriting closed months. That is balanced SJE, produced by an engine step (Scala), with lineage to the back-dated row. It belongs in the engine layer ([`04-engines`](../04-engines/)), not in orchestration.

Today `MonthlyClosingState` carries `opening, movement, closing` forward one month at a time within an IPID lane. A back-dated post breaks the one-way assumption. **OPEN:** whether the carry transactions are emitted in the month of arrival (so closes are never reopened) or in each affected month (so each month's close is final once written). The first keeps the close chain append-only and is cheaper in passes. The second matches the owner's "carry things to affected periods". Decide before building.

## 4. OPEN: arrival month for PO rows

The PO files (`VA_opendata_FY20YY.txt`) are annual and carry only `ORDEREDDATE`. There is no arrival month. Without one, the window cannot be evaluated. Options:

1. **Arrival = first month of the file's fiscal year for rows dated before that year; arrival = `ORDEREDDATE` month otherwise.** A PO in a FY file first appeared by that file's year. Dated-in-year rows have no evidence of lag, so they post as dated. Pre-year rows enter in July. Under the window rule July is a grace month, so a prior-FY date would post back into the prior FY. For FY2003 the prior FY (2002) is not in the corpus and has no opening state, so those rows would need the corpus-start rule below.
2. **Same arrival, with the prior fiscal year treated as closed for POs.** Pre-year rows post in July of the file's year with the original date in col 24 and the moved flag. No carry transactions are needed. This is a subset of the Phase 3 rule and keeps the Phase 1–2 run unchanged in structure.
3. **Treat PO order date as the arrival** (no back-dating for POs). Posting period is always the order month. Rows before the corpus start are the only exception. This accepts the PO source's own date as the arrival and is the weakest test of back-dating.

**Recommendation:** option 2 now, option 1 once carry transactions exist. Reason: option 2 needs no engine step beyond a flagged period assignment, so the Phase 1–2 run can proceed on Virginia without a Phase 3 build. It also does not discard any rows. The cost is that PO commitments dated in a prior year post in July, so July PO totals include them. The moved flag lets any view remove or separate them.

**Corpus-start rule (OPEN, needed by every option):** FY2003 is the first corpus year and has no opening state for FY2002. Dates before the first corpus month must post in the arrival month. State this in the receipt.

## 5. Payment rows

Payment files are monthly and name their month, so arrival is known. For FY2014 to FY2016 the file has a DATE column that the SJE already stores in col 24. Whether any payment row is dated outside its file's month or window is **not measured**. The current code takes the period from the file name and never sees the problem. Count it before relying on the rule.

## 6. Interim rule in place (2026-12-16 02:45 AZT) and what is not built

**Built (owner: "just put them in place for now and we'll deal with it in phase 3"; option 2 of section 4, no counts taken first):**
- `MonthlyJournalSegments.poPostingPeriod`: a PO source month before the fiscal year starts (July of FY-1) posts in that July. Anything else is returned unchanged.
- `applyPO` (monthly granularity only) uses it. The source date stays in `transTransDate` (col 24). The row carries `BACKDATE_PRE_FY_MOVED` in `transExtensionIDDates` (col 37), on both legs. The 2p stage log and `RESULT` line report `backdated_moved=<n>`; `run_pipeline.sh` passes the field through.
- `MonthlyJournalSegments.month` is unchanged. It still rejects a source month after the fiscal year (a future-dated row), which Phase 3 will hold and recycle. The corpus findings show no PO order date after its file's fiscal year end, so this is not expected to trigger on Virginia (not re-counted).
- Tests: three new in `StandardizeAndSortPOSpec` (moved row posts in July with source date and flag kept, legs balance, passes `month`; after-year date is not moved and still fails the check; boundary months). Full `sbt test`: 468 passed, 0 failed, 10 canceled (the same environment gates as before).
- Bounded run: a copy of the enrichment fixture with one extra PO row dated 03/15/2002, through `scripts/run_unattended.sh`, reached `RUN_COMPLETE`. Both legs posted in `2002/07` with the flag and source date intact. Not a Virginia-scale result.

**Not built and not measured:**
- Counts of back-dated PO rows by year (FY2003 to FY2016) and of out-of-window payment rows.
- Behavior of held and recycled future-dated rows in TTL.
- The carry-transaction engine step, its controls (sum of carries balances to zero per period) and a must-fail fixture.
- A bounded fixture with back-dated rows inside and outside the window, and across the fiscal-year boundary.

## 7. Next steps, in order

1. Owner decides section 4 (arrival month for POs) and the section 3 question (where the carry lands).
2. Count back-dated PO rows per year and payment rows outside their month (read-only; Scala if it is computed as part of the process, awk is acceptable for one-off counts of raw files).
3. Build the minimal change for the decided option, with a flag, a receipt count, a Scala control and a must-fail fixture.
4. Relaunch the enriched Virginia run only after a bounded fixture exercises the changed branch. Record the pass-plan comparison.
