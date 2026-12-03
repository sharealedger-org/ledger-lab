# Metric-Informed Language Model (MILM)

Status — **mechanism verified, 2026-12-02. Kepler Scoring introduced.** The constructed-ledger check passes. The real-data probe on the Virginia corpus passes. Two-level linked drill-down on real Virginia procurement data passes. Scorer training and live-data residual remain open.

## Evidence — 2026-12-02 16:51 AZT (UTC−07:00)

**Author: Bob (agent session, Dec 2 2026). Direct observation from Scala test run and corpus data query.**

### Constructed-ledger mechanism check — PASS

Three Scala objects implement the first constructed iteration: `MilmFixture`, `MilmRanker`, `MilmDrillDown` (package `org.universalledger.foundation.va.corpus`). `MilmFixtureSpec` runs 12 tests. All pass.

The two held-out versions use Virginia expenditure-object codes (EXP6 Salaries, EXP270 Overtime, EXP243 Employer Retirement Contributions). Both programs move from $1,000 to $1,100. Salaries go from $800 to $820 in both. The swap:

| Version | Overtime | Retirement | Top ranked metric |
|---|---|---|---|
| A | $100 → $170 (+$70) | $100 → $110 (+$10) | `EXP270` (Overtime) |
| B | $100 → $110 (+$10) | $100 → $170 (+$70) | `EXP243` (Retirement) |

The ranked metric ID switches. The labels are identical across both versions; only the values differ. The detail slice ties back exactly to the parent MetricRow's current amount (BigDecimal, no tolerance). Unknown metric IDs return `Left`. Tie-breaking is stable (input order preserved on equal delta).

Four training examples (varying contributions, scales, row order) all rank the declared dominant object at rank 1.

### Real-data probe — PASS

`MilmReportProbe` reads `aim_movements.csv` from the saved corpus REPORT/ (stamp `20261202_082648`). It converts a vendor's multi-year annual commitment totals into `MetricRow` year-over-year delta instances and runs `MilmRanker`. `MilmReportProbeSpec` runs 9 tests (8 fixture, 1 live gate). All pass.

**Live gate: Lane Construction Corp (`006917504`), Virginia Department of Transportation, FY2006–FY2016.**

| Rank | Fiscal year step | YoY delta | Current total | PO count |
|---|---|---|---|---|
| **1** | **FY2013 → FY2014** | **+$159,784,820** | **$208,368,312** | **575** |
| 2 | FY2014 → FY2015 | +$41,154,747 | $249,523,059 | 643 |
| 3 | FY2015 → FY2016 | −$35,145,536 | $214,377,523 | 530 |
| 4 | FY2012 → FY2013 | +$31,198,620 | $48,583,493 | 247 |
| 9 | FY2010 → FY2011 | −$815,949 | $3,533,836 | 77 |

Tie-back exact. The FY2014 spike is driven by a commodity-mix shift: NIGP 91327 (Highway Construction, $139.7M) appeared for the first time, alongside an increase in NIGP 91371 (Road and Highway Maintenance, $46.9M → $63.4M). Prior years show only maintenance and materials; FY2014 opens a new line of construction contracts.

The ranker identified this without seeing the commodity breakdown — it responded to the quantity alone. The drill-down then provides the bounded detail slice from which the commodity explanation can be read.

### How this differs from a financial cube

A multidimensional cube can compute year-over-year variance and rank dimensions by it. That is not the distinction. The distinction is in three places.

**Navigation versus pre-decided schema.** A cube answers the questions its designer anticipated. When FY2014 ranks first, the next question is which commodity type drove the change. A cube gives you the commodity dimension to pivot on if you know to look. MILM gives you a ranked list of candidate explanations ordered by measured contribution, with a logical reference to the supporting detail slice, without requiring the analyst to know which dimension to inspect. NIGP 91327 was absent in prior years; a cube user who did not think to filter by that code would not find it.

**Event sequence versus posted balance.** The cube stores `committed_amount = $208,368,312.30`. It does not store that this came from 575 POs that arrived mid-year, that the commodity mix shifted mid-year, or that this vendor had no Highway Construction POs in the prior seven years of the data. The instrument ledger and movement history preserve that sequence. Posting is lossy compression; aggregating 575 POs into one annual total discards the information about when they arrived, in what order, and what that order implies. The native model can learn from ordered event data where the task requires detail that a reporting aggregate has discarded.

**Reconciliation residuals as first-class inputs.** A cube balances by construction. An unresolved residual is a data-quality problem to fix before loading. MILM treats the exact residual — the gap between what the posting rules say should be there and what the event stream shows — as a typed model input in its own right. It can redirect the next suggested drill-down and stay unresolved until the records support an explanation. This is the Kepler's Mars case: a discrepancy can change which explanation is worth investigating. That case has not been run yet.

### What this evidence does not establish

The ranking and tie-back mechanism works. These claims are not yet supported:

- A trained scorer has been built. No model has been trained on the Virginia event sequence.
- The suggested drill-down helps an analyst find something a cube analyst would miss. That requires a blind analyst study.
- ~~The residual-redirect case~~ — **now demonstrated** in `MilmFixtureSpec` tests 11–15 (see below).
- Advantage at corpus scale. The probe ran on annual commitment aggregates, not the full 15.9M-row movement history. Scale and memory behavior under the full event stream are not measured.
- Residual on real data: the residual field is populated in the constructed fixture only. No live posting gap has been sourced from `movement_history.csv` yet.

### Residual-redirect construction — PASS (2026-12-02 17:07 AZT)

`MetricRow` gains a `residual: BigDecimal` field (default zero) and an `effectiveScore` method (`delta.abs + residual.abs`). `MilmRanker` gains `rankWithResidual` which sorts by effective score instead of raw delta. The original `rank` method is unchanged — zero residuals produce identical results.

**Version C fixture** (Kepler's Mars):

| Object | Raw delta | Residual | Effective score | Rank (delta only) | Rank (with residual) |
|---|---|---|---|---|---|
| Overtime (EXP270) | +$25 | $30 | **$55** | 2 | **1** |
| Retirement (EXP243) | +$50 | $0 | $50 | 1 | 2 |
| Salary (EXP6) | +$20 | $0 | $20 | 3 | 3 |

By raw delta alone, retirement ranks first. With the overtime residual included, overtime ranks first. The labels are identical across both scorers; only the unresolved accounting gap changes the outcome.

Five new tests in `MilmFixtureSpec` (tests 11–15). Key properties verified:
- `rank()` ignores residuals and correctly ranks retirement #1 in Version C
- `rankWithResidual()` correctly redirects to overtime #1 in Version C
- Effective scores are exact: overtime = $55.00, retirement = $50.00
- `rank()` and `rankWithResidual()` agree when all residuals are zero (versionA)
- Drill-down ties back to `MetricRow.current` ($125.00), not the residual-inflated amount — the residual is an investigative signal, not a posting correction

### Two-level linked drill-down (NIGP commodity) — PASS (2026-12-02 17:07 AZT)

`MilmCommodityRanker` reads `relationships.csv` and produces a second tier of `MetricRow` instances — one per NIGP commodity code — from the YoY absolute-amount delta between the selected year and its prior year. It uses the same `MilmRanker.rank` and `MilmDrillDown.select` as level 1.

**Live two-level gate: Lane Construction Corp (`006917504`), VDOT, FY2013→FY2014.**

| Level | Dimension | Top ranked | Delta |
|---|---|---|---|
| 1 | Fiscal year | FY2014 | +$159,784,820 |
| 2 | NIGP commodity | NIGP91327 (Highway Construction) | +$139,560,105 |

Full level-2 ranking (top 5 of 10 commodity codes):

| Rank | NIGP code | Description | Delta |
|---|---|---|---|
| **1** | 91327 | Highway and Road Construction | **+$139,560,105** |
| 2 | 91371 | Road and Highway Maintenance | +$16,506,407 |
| 3 | 74521 | Asphaltic Concrete, Hot Laid | +$3,297,537 |
| 4 | 96872 | — | +$361,247 |
| 5 | 90735 | — | +$40,000 |

NIGP 91327 was absent in FY2013 (prior = $0). Its appearance accounts for 87% of the FY2014 total commitment increase. This is a **new line of business** — not growth in existing work but a category the vendor had not done for VDOT in the prior 7 years of the corpus.

Both drill-down levels tie back exactly (BigDecimal). `MilmCommodityRankerSpec` runs 8 tests (7 fixture + 1 live gate). All pass.

### Open work

1. ~~Residual-redirect construction~~ — **DONE** (2026-12-02).
2. ~~NIGP commodity level as the second scorer input~~ — **DONE** (2026-12-02).
3. Scorer training on event sequence: define the training contract for the Virginia ordered event data, once the new corpus run (stamp `20261202_154905`) completes and the eVA crosswalk v2 provides matched PO-to-payment sequences.
4. Blind analyst study design: define what "finding something beyond a conventional report" means operationally, so the later case has a falsifiable criterion.
5. Residual on real data: identify a vendor×year where the posted amount in `movement_history.csv` differs from the commitment total in `relationships.csv` and wire that gap as a live `residual` field into level-1 MetricRows.

The November 29 and 30 QILM pilots remain the evidence for the earlier branch-scoring experiments. The November 30 pilot detected quantity sensitivity and missed its overall mechanism thresholds.

## Kepler Scoring

*Named after Kepler's refusal to dismiss the 8 arc-minute discrepancy in Mars's orbit — the gap that redirected his inquiry from circular to elliptical motion.*

### The idea

MILM's basic ranker sorts metrics by absolute year-over-year delta. The largest movement ranks first. That is useful but it answers only one question: what changed most?

Kepler Scoring answers a different question: **what requires investigation most urgently?** The answer is not always the largest movement. It is the metric whose current value is least settled — where a known gap between what the posting rules expected and what actually arrived has not yet been explained.

A metric's **effective score** is:

```
effectiveScore = |delta| + |residual|
```

where `residual` is the reconciliation residual: the gap between the amount the deterministic accounting path expected to post and the amount that actually arrived in the event stream. Zero means fully reconciled. Non-zero means the books have an open question about this metric.

A large residual raises a metric's investigation priority **independent of the direction or size of its gross movement**. A metric that barely moved but carries a large unresolved gap can outrank a metric with a larger but fully reconciled change.

### The Virginia constructed case

Three workers. Same labels in both scorers.

| Object | Raw delta | Residual | Effective score | `rank()` | `rankWithResidual()` |
|---|---|---|---|---|---|
| Overtime (EXP270) | +$25 | **$30** | **$55** | #2 | **#1** |
| Retirement (EXP243) | +$50 | $0 | $50 | #1 | #2 |
| Salary (EXP6) | +$20 | $0 | $20 | #3 | #3 |

By raw delta (standard ranking), retirement ranks first — it moved more. By Kepler scoring, overtime ranks first — it has an unresolved $30 gap that makes its current value unreliable. The labels are identical in both cases. Only the typed residual value changes the outcome.

The drill-down for overtime ties back to the **posted amount** ($125.00), not the residual-inflated figure ($155.00). The residual is an investigative signal that changes where you look next, not a correction to the posted balance.

### How this differs from a data quality flag

A standard financial system treats a residual as an error to fix before reporting. The ETL rejects the row, routes it to an exception queue, and the report runs clean. The gap is invisible to the analyst.

Kepler Scoring treats the gap as evidence. Something was expected that did not arrive. That gap is typed, measured, and given to the ranker. The analyst sees overtime surfaced as the top investigation target — not because it moved most, but because its accounting is unsettled. The residual stays open in the ranked result until the event stream provides an explanation.

This is the Kepler instinct applied to financial data: a discrepancy is not noise to discard. It is a signal that the current model of that account is incomplete.

### Relationship to the broader MILM design

Kepler Scoring is a component of MILM, not a replacement for it. The full MILM interaction layer also includes label completion (language component), metric ID resolution (the mapping from natural language to qualified IDs), and multi-level linked drill-down (the navigation chain). Kepler Scoring names the specific behavior that makes MILM's ranking sensitive to accounting residuals. When no residuals are available, `rankWithResidual` degrades gracefully to `rank` — the two are identical when all residual fields are zero.

The name is proposed here as a working term. Its placement in the eventual paper depends on whether the residual-redirect behavior turns out to be the central contribution or a supporting property. That is an open question for the research phase.

### Rick Roth's actuarial parallel

Rick's insurance framing separates two predictions: a supervised model scores a defined outcome (future claim cost) against a holdout, producing an actual-versus-expected result. That actual-versus-expected gap is structurally identical to a reconciliation residual — it is the difference between what a model said should be there and what the event stream delivered.

Kepler Scoring says: feed that gap back into the ranker. If the actual-versus-expected gap for a given claimant segment, development period, or coverage line is large, that segment should rank higher in the investigation queue — not because it had the largest absolute movement, but because the model's expectation and the observed data are furthest apart.

The constructed Virginia case establishes the mechanism. Defining what constitutes a meaningful gap in the insurance context — which claimant segments, what size residual, what development timing — is exactly the question Rick was asked in the collaborator handoff: what change in frequency, severity, or development timing would lead you to inspect a slice that a standard report would leave buried?

## Interaction and model input

As a user types, the language component predicts label completions and resolves them to qualified metric IDs. The interface previews exact observed values. After selection, PyTorch scores related metric IDs using their typed values and the selected metric's context. The interface resolves those IDs to display labels. Display names and verbalized records stay outside the native economic scorer, avoiding the monograph's “See Spot Run” failure mode.

The reporting CKB view supplies metric ID, unit, measure kind, dimension IDs, period or as-of date, snapshot, and exact value or missing status. Its schema gives operands their meaning. Deterministic accounting computes classifications, comparable changes, and reconciliation residuals. The model consumes those values directly and can use scaled numeric features for scoring. Exact arithmetic and display use the authoritative values. Rule IDs are unnecessary for this input contract.

## Linked drill-down

A ranked metric can carry a logical reference to a bounded detail slice and its next model. Bind the slice to the selected metric's scope and snapshot. A reconciling breakdown ties back to the parent in exact units. An investigative link, such as a payment's candidate purchase orders, retains candidate status. The model ranks routes and the view contract resolves their targets.

In GenevaERS XIF, a relative byte address and record count let the viewer seek directly to the next level. The same bounded-read principle applies here. The first iteration can use logical slice IDs. Storage-specific locators can follow when needed. See [Balancing Act, Chapter 46](https://ledgerlearning.com/books/balancing-act-financial-systems-textbook/on-line-balancing-act-text-book/chapter-46-format-phase/).

## First constructed iteration

Use Virginia's independent program and expenditure-object dimensions as the template. Hold metric IDs, labels, candidate set, and program totals fixed across two held-out versions. Both go from $1,000 to $1,100. Salaries go from $800 to $820 in both. Overtime and retirement both start at $100. They end at $170 and $110 in one version, and $110 and $170 in the other.

Train on other constructed examples with varying object contributions, scales, and row order. Use exact contribution ranking as the reference for the fixed question of which object contributed most. Check that the ranked ID switches between overtime and retirement and that selection reaches the correct bounded detail slice for a second scorer or model, with an exact tie-back. This checks the typed input and navigation mechanism. A follow-on case can vary an independently observed reconciliation residual and ask whether it redirects the inquiry.

See [Virginia accounting classification](VA_ACCOUNTING_CLASSIFICATION.md) and [vendor identity investigation](VENDOR_IDENTITY_INVESTIGATION.md).

## Why this design

The December 1 discussion started with label completion. A user should see quantities while choosing a label, then be able to use the selected metric as a measured starting point for the next prediction. Holding the wording fixed while changing the quantities distinguishes this behavior from label similarity alone.

Kepler's Mars example motivates a stronger behavior. A discrepancy can change which explanation is worth investigating. An exact reconciliation residual is therefore a model input in its own right. It can redirect the next suggestion and stay unresolved until the records support an explanation. A deterministic accounting calculation establishes the discrepancy. A learned scorer can help decide where to look next.

Paper 2's “See Spot Run” example explains why the economic scorer receives types and values directly. Place names can share linguistic fragments even when their transactions share no economic relationship. CKB should produce structured measures and linked slices. Language is used for labels and interaction. The native model can learn from ordered event data where the task requires detail that a reporting aggregate discards.

Rick Roth's actuarial example separates two predictions. A supervised model can score a defined outcome such as future claim cost against a holdout. Its actual-versus-expected result could become an input to MILM, which would suggest where to inspect the difference. The constructed ledger checks whether the mechanism works. A later case should establish whether the suggested path helps an analyst discover something beyond a conventional report or scoring baseline.
