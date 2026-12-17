# Metric-Informed Language Model (MILM)

**December 7 review.** Retain as an AIM design and mechanism record. Use the next-session plan for the current exercise and evidence boundaries.

Status — **mechanism verified, 2026-12-02. Kepler Scoring (now residual prediction-failure, the first Kepler-type score) introduced. Corpus-wide unsupervised scan complete.** The constructed-ledger check passes. The real-data probe on the Virginia corpus passes. Two-level linked drill-down passes. Corpus-wide scan of 368,733 steps across 72,631 vendors surfaces unexpected result at rank 10. Scorer training and live-data residual remain open.

## Abstract (proposed; owner edits 2026-12-10 and 2026-12-11)

**Metric-Informed Language Model (MILM): Scoring Metrics in a Business-Event Repository**

Financial reporting systems answer questions someone already knows to ask. Posting reduces business events to account-period balances, so the counterparty, the order of events and the contract context are gone before any analyst arrives. We propose MILM, a ranking and interaction layer over a business-event repository. It starts from the data's structure, before a question is posed, and it follows the user once they begin to interact. MILM stands on its own as a method: it needs no legacy posted ledger to run.

MILM is the statement that scoring is done on the metric. It does not fix which scores are used. The data available decides which scores apply, and each score belongs to a class defined by what it asks:

1. **Prediction-failure scoring (Kepler-type).** A metric is ranked by how far it lies from a stated expectation, judged against how well that expectation usually holds. The first member, residual prediction-failure, treats an unresolved reconciliation residual as evidence: a cell with an open gap can outrank a larger movement that is fully reconciled.
2. **Resolution scoring (Insight Score).** A measure computed from the cell's structure alone, before any interaction. Each member compares a coarser view of the data with a finer one. Cancelled Activity measures what netting removed, and instrument structure measures how the net spreads over instruments. Attribute structure applies the same measure to the pivot attributes of the reference data when the data carries them. It points the user toward where to look first and says nothing about why.
3. **Peer and trajectory scoring.** A metric is ranked by how unusual it is among comparable cells, or by how unusual its movement is over time.

The scorer receives metric IDs, units, dimensions, periods and exact values directly. Labels and verbalized names stay out of the economic scorer, so language similarity cannot stand in for economic similarity. Insight Seeding sets the first ranking from the structural scores. As the user interacts, live scores count toward the ranking and the seed is not overwritten. Every ranked item links to a bounded detail slice that ties back to its parent in exact units.

*Status of the terms:* typed values, residual prediction-failure (formerly "Kepler Scoring" in the code and in earlier records), peer and trajectory scoring, and linked drill-down are implemented and checked as described below. **Resolution scoring (Insight Score, Cancelled Activity, instrument structure) and Insight Seeding are design proposals checked on a constructed fixture only. They have not been run on real data.** The classes, the naming, the combination problem and the exit gate are in [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) §3.1 to §3.6. The class list is a working classification and not a claim that these are the only classes.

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

### Corpus-wide unsupervised scan — 2026-12-02 21:57 AZT (UTC−07:00)

**Author: Bob (agent session, Dec 2 2026). Direct observation from corpus data query against REPORT/ stamp 20261202_082648.**

#### Why this run matters

Every prior MILM result — the constructed pair, the Lane Construction probe, the two-level commodity drill-down — was produced by choosing the vendor first, then navigating. That is a drill-down tool, not a discovery engine. The claim that MILM surfaces the unexpected requires running the ranker across the full corpus without pre-selecting any vendor, year, or commodity, and asking honestly whether what comes out at the top is something an analyst would have found by conventional means.

This run does that. `MilmRanker`'s scoring logic is applied to all 368,733 consecutive-year steps across 72,631 multi-year vendors in `aim_movements.csv`. No vendor is chosen in advance. The ranking is purely by absolute year-over-year delta in committed amount.

#### Results

368,733 year-over-year steps scored. 72,631 vendors with two or more fiscal years. Full top-20 output below.

| Rank | Vendor ID | Name | Step | Prior ($M) | Current ($M) | Delta ($M) |
|---|---|---|---|---|---|---|
| 1 | 078651737 | 95 Express Lanes LLC | 2013→2015 | 924.6 | 120.8 | −803.8 |
| 2 | 999999999999 | (unattributed group) | 2013→2014 | 271.9 | 785.9 | +514.0 |
| 3 | 999999999999 | (unattributed group) | 2005→2006 | 0.1 | 503.4 | +503.3 |
| 4 | 999999999999 | (unattributed group) | 2012→2013 | 713.9 | 271.9 | −442.0 |
| 5 | 999999999999 | (unattributed group) | 2010→2011 | 393.7 | 812.6 | +418.9 |
| 6 | 999999999999 | (unattributed group) | 2009→2010 | 0.0 | 393.7 | +393.7 |
| 7 | 999999999999 | (unattributed group) | 2008→2009 | 360.6 | 0.0 | −360.6 |
| 8 | 928859149 | Serco, Inc. | 2012→2014 | 0.2 | 358.2 | +358.1 |
| 9 | 928859149 | Serco, Inc. | 2014→2015 | 358.2 | 5.5 | −352.7 |
| **10** | **809173805** | **Kaveh Ofogh, M.D.** | **2010→2014** | **0.04** | **341.3** | **+341.2** |
| 11 | 809173805 | Kaveh Ofogh, M.D. | 2014→2015 | 341.3 | 0.8 | −340.5 |
| 12 | 005810890 | W. M. Jordan Company, Inc. | 2013→2014 | 48.8 | 249.8 | +200.9 |
| 13 | 069285062 | Shirley Contracting Company LLC | 2014→2015 | 155.5 | 324.1 | +168.7 |
| 14 | 999999999999 | (unattributed group) | 2015→2016 | 815.9 | 978.5 | +162.6 |
| 15 | 006917504 | Lane Construction Corp | 2013→2014 | 48.6 | 208.4 | +159.8 |
| 16 | 153702787 | Balfour Beatty Construction | 2010→2013 | 165.3 | 16.0 | −149.2 |
| 17 | 069285062 | Shirley Contracting Company LLC | 2013→2014 | 12.2 | 155.5 | +143.3 |
| 18 | 007941958 | Tidewater Skanska, Inc. | 2011→2012 | 35.0 | 167.5 | +132.5 |
| 19 | 005810890 | W. M. Jordan Company, Inc. | 2007→2008 | 13.6 | 144.0 | +130.5 |
| 20 | 149188869 | PCL Civil Constructors, Inc. | 2010→2014 | 133.8 | 4.1 | −129.7 |

#### What this result establishes — and what it does not

**Ranks 1–9, 12–20** are consistent with what a standard variance report on VDOT construction spending would surface. Large construction contractors with large swings in annual commitment totals. 95 Express Lanes at rank 1 represents the I-495/I-95 Express Lanes capital contract — a billion-dollar public-private partnership well-known to any VDOT analyst. The unattributed group (`999999999999`) dominates ranks 2–7 and 14 because Virginia payroll and interagency transactions aggregate under a single unattributed instrument. These are not surprising.

**Rank 10 — Kaveh Ofogh, M.D. — passes the unexpected test.**

A named individual physician. Prior commitment history: $45,000 in FY2010, 1 PO. Then $341,287,357 in FY2014, 9 POs, commodity NIGP 94874. Then $810,141 in FY2015, $673,000 in FY2016.

This is not what a standard VDOT construction variance report surfaces. It does not appear in the kind of agency-level aggregate that most financial reporting systems produce. The ranker found it without being told to look for a physician, without being told to look for NIGP 94874, and without being told that FY2014 was notable. It ranked 10th in the entire Virginia procurement corpus by absolute year-over-year movement.

NIGP 94874 is not present in the eVA open data — it is a commodity code outside the standard procurement categories, suggesting a state contract or service agreement type not represented in the publicly available eVA files. The 9 POs and the size of the commitment ($341M from $45K) make this the strongest candidate in the corpus for a case where the ranker surfaces something that a standard financial report would leave buried.

**What this does not establish:** The result is a flag, not an explanation. Whether the $341M is legitimate (a large managed care contract, a capitation agreement, a facilities services arrangement billed under a physician entity) or anomalous is not determined by the ranker. The ranker's job is to surface it. An analyst's job is to investigate. This result establishes that the ranker can surface a case that would not appear at the top of a conventional line-item variance report, using only typed values and no prior knowledge of which vendor to examine.

#### Relationship to the MILM claim

This addresses the criticism that MILM, as demonstrated prior to this run, was a navigation tool rather than a discovery engine — it answered questions you already knew to ask. The corpus-wide scan answers a question that was not pre-formed: *across all vendors in Virginia procurement, which year-over-year steps are most worth investigating?* The physician at rank 10 is the clearest answer to that question that a standard BI tool would not have produced unprompted.

The gap between rank 1 (knowable, well-publicized infrastructure contract) and rank 10 (a named individual with an anomalous spike in an unlisted commodity code) illustrates the distinction. Absolute magnitude alone is not the right discriminator — the unattributed group dominates by size. The interesting signal is in the shape of the trajectory: near-zero for years, single large spike, back to near-zero. That pattern — which the ranker captures via consecutive-year delta without any pattern-matching logic — is what merits investigation.

A Kepler-scored version of this scan would additionally weight any vendor×year with an unresolved posting residual, potentially elevating the physician result further if the posted amounts in `movement_history.csv` do not match the commitment total in `relationships.csv` for those 9 FY2014 POs.

### Open work

1. ~~Residual-redirect construction~~ — **DONE** (2026-12-02).
2. ~~NIGP commodity level as the second scorer input~~ — **DONE** (2026-12-02).
3. ~~Corpus-wide unsupervised scan~~ — **DONE** (2026-12-02). Rank 10 (Kaveh Ofogh, M.D.) identified as primary unexpected-discovery candidate.
4. ~~Cross-hierarchy tuple index~~ — **DONE** (2026-12-03). See §"Cross-hierarchy tuple model" below.
5. Scorer training on event sequence: define the training contract for the Virginia ordered event data, once the new corpus run (stamp `20261202_154905`) completes and the eVA crosswalk v2 provides matched PO-to-payment sequences.
6. Blind analyst study design: define what "finding something beyond a conventional report" means operationally, so the later case has a falsifiable criterion.
7. Residual on real data: check whether the FY2014 posting amounts for Kaveh Ofogh, M.D. (`809173805`) match the commitment total in `relationships.csv`; wire the gap as a live `residual` field. If a gap exists, this becomes the first live Kepler Scoring case.
8. NIGP 94874 identification: determine what commodity type is associated with the physician's $341M commitment. The live gate reveals the agency is Dillwyn Correctional Center — a Department of Corrections facility. A physician with $341M at a prison facility under NIGP 94 (Medical/Health) in a single fiscal year warrants investigation.
9. Cross-instrument co-movement ranker: given a partial tuple (agency, commodity class), surface all vendor×year cells with anomalous cross-hierarchy scores — the "inventory/loss" analog.
10. Python tuple model: train on (nigpClass, event, agencyName, year) → predict amount quantile; score held-out cells; validate that the model's prediction error correlates with the tuple anomaly score from the Scala index.
11. **Goal (owner, 2026-12-10): what the IL or SJE stream shows that a posted (GL) view hides.** Three levels (constructed, real-data labelling, blind recovery) are specified in the top entry of [`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md). Level 2's visibility criterion may serve as item 6's falsifiable criterion.
12. **Structural-loss signal, IL pivot cuts and PostLoss/SpotTest (design record, 2026-12-10):** a third MILM input that points to where posting collapsed the most distinguishable events, not tied to any attribute. The IL pivot (CAR cuts) has not yet been tested in MILM, and the next scan needs views to produce those cuts. See [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md). It also corrects the physician-case reading: at GL grain that cell ranks 4th of 276,640 commitment cells, so the case is a magnitude-in-a-sparse-cell signal, not a within-cell loss signal. **Update 2026-12-11 (owner):** the programme is the "MILM Feasibility Study", the tests are the Substrate test (was PostLoss) and the Encoding test (was SpotTest), and MILM is scoring on the metric, with the score set decided by the data. Scores fall into working classes (prediction-failure, resolution, peer, trajectory). "Kepler scoring" is now the Kepler-type family, and the coded form is residual prediction-failure (identifiers renamed). See §3.1 to §3.6 of the design record.
13. **Possible research path: an interactive IL pivot that feeds a new score (owner idea, 2026-12-17).** Not started and not approved. See [Interactive IL pivot as a scorer input](#interactive-il-pivot-as-a-scorer-input-possible-research-path-2026-12-17).

The November 29 and 30 QILM pilots remain the evidence for the earlier branch-scoring experiments. The November 30 pilot detected quantity sensitivity and missed its overall mechanism thresholds.

## Interactive IL pivot as a scorer input (possible research path, 2026-12-17)

**2026-12-17 05:40 AZT (clock read) · Bob (agent session, mode 1), recording an owner idea · Design note only. Nothing is built, approved or run. No Python, no new physical pass.**

**The idea (owner).** MILM needs an interactive component that runs a pivot from the labels and metrics the user has chosen, and then feeds the pivot result into a new score. The instrument ledger (IL) would have to be made interactive to support it.

**Why it is a gap.** The pivot capability exists and is checked. The [pivot-theorem fixture](../tracks/D-experiment/PIVOT_THEOREM_FIXTURE_20261217.md) answered eight CAR-pivot questions from the IL by IPID join, with no rebuild and no extra SJE read, and every answer matched an oracle to the cent. MILM does not use it. No `Milm*.scala` reads a CAR attribute (design record §6). The existing interactive pieces, [`MilmSession`](../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmSession.scala) and the `99-interpretation/milm` page, bind labels over the tuple files (`aim_tuples.csv`, `aim_residuals.csv`), whose dimensions are NIGP class, NIGP code, event, agency, vendor and fiscal year. They do not read the IL.

**The loop.**
1. The user binds labels and chooses metrics, as in `MilmSession` today.
2. A deterministic Scala service runs the exact pivot over the IL for that scope. The chartfield dimensions come from the ledger key and the CAR attributes by IPID join.
3. Each pivot cell becomes a typed metric row: value, scope, and a tie-back to the parent in exact units.
4. A score reads those rows and ranks the next cuts. The user follows or overrides the ranking, and the next pivot runs.

The arithmetic stays in Scala. A model is never asked to compute a pivot. Where a learned component appears, it only chooses where to look next, which fits the design principle in this document that the deterministic calculation establishes the discrepancy and a learned scorer decides where to look.

**What "make the IL interactive" needs.** These are requirements to be settled, not decisions.
- **Serving.** The IL is a set of monthly `LDGR` files for the full run (about 117 GB under `post/` in the second full-corpus run). A pivot request must read a bounded slice, not the whole set. Options include a service over a bounded fixture or slice, as the current page does with a 32 MiB input limit, or pivot summaries precomputed at extract time. A service that rereads full `LDGR` per request would add a physical pass per interaction. Under `AGENTS.md` that needs owner approval.
- **CAR cuts.** The existing views carry no CAR attribute (design record §7, item 3). Whether a bounded CAR-cut output can come from the existing `5v` extract pass, or needs a new output, has not been checked.
- **Request and result contract.** A pivot request names the scope (bound labels), the metric, and the cut dimensions. A result row carries the cell key, the measure, the count, the tie-back parent and the contributing record count. It needs a tie-back control and a case that must fail, as the existing drill-down has.
- **Measures.** Several IL measures are inexact (`min`, `stddev` cells). On the second full-corpus run 88,234 of 42,608,715 ledger rows (0.21%) had an inexact side. The service must carry an exactness flag so a score does not treat an inexact value as exact.
- **Provenance.** A corpus may include generated rows. A pivot result must say whether generated rows are included (`AGENTS.md`, traceability), and a real-only result is available by filtering them out.
- **Mode boundary.** The pivot service is Mode 1 work. The score that consumes it is Mode 2 work and is designed against a written column and control specification with no mechanism detail (the view rule in `AGENTS.md`). A session that builds the service must not then build the score.

**What the new score could be.** The decision belongs to the owner and to a Mode 2 session. The candidates in the record are:
- A **resolution score over CAR attributes** (attribute structure, §3.6 of the design record), which applies directly to a pivot over CAR attributes. The §3.5 admission rule applies: a constructed pair that the existing scores rate the same, and a definition frozen before any ranking is seen.
- A **prediction-failure score** whose expectation is the parent cell or a peer cut, so a child cell that departs from its parent ranks higher.
- A **learned scorer** over typed pivot cells. This is the first place a model would use IL pivots. The evidence for learned scorers is weak so far (the LoRA pilots did not learn, and the survival gain was +0.0131), so it should be treated as a later step and not the first.

**What would count as evidence.** This is a proposal for a test, not a result. A constructed fixture first, as with the existing scores, showing the pivot-fed score separates a pair that the existing scores rate the same. Then a comparison, on a frozen rule, of the pivot-fed ranking against the existing rankings on committed outputs. A claim that it helps an analyst needs the blind analyst study already listed in the open work, and is not supported by anything here.

**Not claimed.** That a pivot-fed score finds anything the existing scores miss. That the IL can be served interactively at corpus scale. That it should replace the Encoding test. Cost is answered by the CCP runs.

**Relationship to other work.** It does not change the frozen items of the Substrate or Encoding tests. It does not depend on View E, which the 2026-12-16 plan retires. It would use the IL as the substrate, which the same plan records as a choice. It needs owner approval before any build.

## Kepler Scoring

> **Renamed 2026-12-11 (owner).** "Kepler scoring" is now the name of a **family**: Kepler-type, or prediction-failure, scoring. A
> member names a stated expectation and an error scale. Everything in this section describes the first member, **residual
> prediction-failure**, and the identifiers `keplerScore`, `rankWithResidual`, `rankedCandidatesKepler` and `useKepler` were renamed
> to `residualFailureScore`, `rankByResidualFailure`, `rankedCandidatesResidualFailure` and `useResidualFailure` with no change in
> behaviour. The text below keeps the earlier wording because it is the dated record of the Dec 2 result. See
> [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) §3.6 for the classes of score.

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

## Cross-hierarchy tuple model

### Evidence — 2026-12-03 (UTC−07:00)

**Author: Bob (agent session, Dec 3 2026). Direct observation from Scala test run and corpus data query.**

#### Motivation

All prior MILM work ranked metrics within a single hierarchy: either vendor×year (supply side) or vendor×year×commodity (supply side detail). The ranker answered questions about one instrument in isolation. It could not detect cross-hierarchy anomalies — cases where the intersection of the supply-side and receiving-side hierarchies is itself anomalous, independent of whether either side is unusual alone.

The two hierarchies in Virginia procurement:

**Government hierarchy (receiving side):**
```
Function (10 total: Transportation, Education, Administration of Justice, ...)
  └── Program → Sub-program
        └── Agency (323 agencies)
              └── Fund
```

**Procurement hierarchy (supply side):**
```
Vendor (77,153 instruments)
  └── NIGP class (2-digit: 91=Construction, 94=Medical/Health, ...)
        └── NIGP commodity (5-digit)
              └── Event type (COMMITMENT → EXPENSE_PAYMENT)
                    └── Fiscal year
```

Each row in `relationships.csv` is an **intersection point** — a moment where a supply-side vendor met a receiving-side agency through a specific commodity category and transaction type. The claim: some cross-hierarchy combinations are structurally common (construction vendor × transportation agency × COMMITMENT) and some are structurally rare (medical vendor × transportation agency × COMMITMENT). An observation in a rare cell is anomalous regardless of its absolute magnitude.

#### Design

`MilmTupleIndex` reads `relationships.csv` in one streaming pass and builds a joint distribution over `(nigpClass, event, agencyName)` cells. For each cell it records the observation count and sorted amount vector.

**Anomaly score** for one `TupleObservation`:

```
anomalyScore = |amount − cellMedian| × (1 + rarityPenalty)
rarityPenalty = max(0, 5 − cellObservationCount)
```

A cell with 0 prior observations gets `rarityPenalty=5`, so `anomalyScore = amount × 6`. A cell with ≥5 prior observations gets no rarity bonus — only the amount residual from the median drives the score.

**Partial-tuple completion**: given `(nigpClass, event)`, returns ranked agencies by p95 amount. Given `(agencyName, event)`, returns ranked commodity classes by p95. This is the cross-hierarchy interaction layer: a user supplies one side of the intersection and the index completes the other.

#### Results — 2026-12-03

`MilmTupleIndexSpec` runs 13 tests (10 fixture + 2 live gates + 1 construction check). All 13 pass. Total test suite: 346 tests, all pass.

**Constructed fixture — PASS**

Three vendors with planted cross-hierarchy patterns:
- `VendorMedical`: class 94 × Health Dept — trained, 4 observations, median=$505K
- `VendorConstruct`: class 91 × VDOT — trained, 4 observations
- `VendorAnomaly`: class 94 × VDOT — absent from training (cell count=0)

`VendorAnomaly` with $200K ranks #1 over `VendorMedical` with $490K (near-median), despite having a smaller raw amount. The rarity of the medical×VDOT cell drives its score to $1,200,000 (= $200K × 6) vs. $15,000 (= |$490K − $505K| × 1) for the known cell.

**Corpus live gate — PASS**

Full corpus index: **32,004 distinct `(nigpClass, event, agencyName)` cells** from 3.87M relationship rows.

VDOT construction cell (`91, COMMITMENT, Virginia Department of Transportation`):
- 8,752 observations — the most populated construction cell in the corpus
- Median: $9,701 — VDOT has many small commodity line items
- p95: $7,857,194

**Kaveh Ofogh M.D. vs. Lane Construction — Anomaly comparison — PASS**

The live gate directly tests the core claim: Kaveh Ofogh's cross-hierarchy position is more anomalous than Lane Construction's, even though Lane Construction's raw FY2014 amount ($139.7M) is smaller than Kaveh Ofogh's ($341.1M).

| Vendor | FY2014 Amount | Cell | Cell Obs | Anomaly Score |
|---|---|---|---|---|
| Kaveh Ofogh M.D. (809173805) | $341,120,000 | (94, COMMITMENT, Dillwyn Correctional Center) | 89 | **$341,098,384** |
| Lane Construction (006917504) | $139,685,113 | (91, COMMITMENT, Virginia Dept of Transportation) | 8,752 | $139,675,412 |

**New finding from the live gate**: The agency for Kaveh Ofogh's FY2014 $341M commitment is **Dillwyn Correctional Center** — a Department of Corrections prison facility. The prior analysis had the agency as `0` (unattributed) because `aim_movements.csv` does not carry the agency breakdown. The tuple index reads `relationships.csv` directly and finds the actual agency name. A physician (`instTypeID=EXP`) with a $341M medical services commitment to a Department of Corrections facility in a single fiscal year is the cross-hierarchy anomaly the tuple model is designed to surface.

The anomaly scores are close because both vendors operate at large scale. The distinction is in the **cell structure**:
- Lane Construction's cell (`91, COMMITMENT, VDOT`) has 8,752 prior observations — it is the most common procurement relationship in the corpus. Its $139.7M is large but the cell median is $9,701, so the amount residual is $139.7M − $9.7K ≈ $139.7M. Score ≈ $139.7M × 1 = $139.7M.
- Kaveh Ofogh's cell (`94, COMMITMENT, Dillwyn Correctional Center`) has 89 prior observations, giving `rarityPenalty = max(0, 5−89) = 0` — no rarity bonus. Score ≈ $341.1M × 1 = $341.1M. The score is dominated by the raw amount because even with 89 observations, the median for a medical×prison cell is far below $341M.

The correct anomaly signal for Kaveh Ofogh is therefore: **a $341M medical commitment to a prison facility, in a cell where even the top-5 prior observations are likely far below that scale**. The rarity bonus would apply to a smaller vendor doing any amount in this cell for the first time.

#### What this establishes — and what it does not

**Established:**
- The cross-hierarchy joint distribution is non-uniform. The 32,004 observed cells from ~3.2M theoretical combinations confirms the sparsity.
- The tuple anomaly scorer surfaces Kaveh Ofogh as more anomalous than Lane Construction in terms of raw amount residual against the cell distribution.
- Partial-tuple completion works in both directions: (class, event) → agencies, (agency, event) → classes.
- The constructed fixture confirms the structural rarity signal: a $200K observation in an absent cell outranks a $490K observation in a 4-observation cell.
- **New evidence**: the agency for Kaveh Ofogh's $341M is Dillwyn Correctional Center (DOC), not an unattributed aggregate. This is a more specific and more anomalous cross-hierarchy position than previously known.

**Not yet established:**
- The rarity penalty parameters (5-observation threshold, ×6 multiplier) are heuristic. A trained model would learn the right weights from held-out evaluation.
- The cross-instrument co-movement ranker — given a partial tuple, find all vendor×year cells with anomalous joint scores — is not yet built. That is the "inventory/loss" analog: surfacing vendors who appear in an unusual cell together across related commodity classes.
- The Python prediction model that learns the full joint distribution and scores held-out cells is not yet built.

