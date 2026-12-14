# MILM Feasibility Study: Structural-Loss Signal, Substrate test and Encoding test

*(Owner-proposed name, 2026-12-11. File name unchanged so links stay stable. "Structural loss" is the earlier term for what §3.1 names Insight Score.)*

**Written:** 2026-12-10 15:19 AZT (UTC−07:00), clock read at writing. **Author:** Bob (agent session), recording a design
discussion with the owner on 2026-12-10. **Status:** design record only. Nothing here is implemented or run. No code changed.
Items marked **OWNER** need a decision. Observations are marked with their source; ideas are marked as ideas.
**Blindness:** this document names no generator mechanism or truth sidecar. It is readable by a development session
(see the AIM Blindness Rule in [`AGENTS.md`](../AGENTS.md)).
**Continues:** [`AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](AIM_TWO_TESTS_AND_CCP_SEPARATION.md) §0 (AIM1–5 closed),
[`MILM_DESIGN.md`](MILM_DESIGN.md), and the top entry of [`../SESSION_HANDOFF.md`](../SESSION_HANDOFF.md).

## 1. Names and order (owner decisions, 2026-12-10)

**2026-12-14 interpretive proposal.** Read [the Phase 2 research question](PHASE_2_RESEARCH_QUESTION.md) for why these two comparisons matter together and how to distinguish retained information, demonstrated use, measured gain and decision value. The proposal leaves the gates below unchanged.

| New name | Old name | What varies | Held fixed |
|---|---|---|---|
| **Substrate test** (formerly PostLoss) | Loss | The **substrate**: GL, IL balances, IL plus SJE event sequence | The MILM scorer, the questions it may answer, rows, split |
| **Encoding test** (formerly SpotTest) | Prior | The **encoding** (language-prior text model against typed numbers) | The substrate (the best MILM output), task, rows, split |

- Both tests are needed.
- **PostLoss goes first.** SpotTest consumes its best substrate. To avoid tuning on the test data, SpotTest uses held-out years
  or entities, or the substrate is frozen before SpotTest sees them.
- PostLoss is expected to show that the GL cannot do what is needed. That still has to be shown, not assumed. "Prove which
  substrate is best" is worded here as **measure and report against a criterion frozen before looking**, to match how the audit
  register treats evidence.
- The goal behind PostLoss is a **systematic, question-free** pointer to places worth investigating, derived from the structure
  of the data. It is not dependent on someone formulating the question. The owner's wider aim is a theorem: what the data should
  be able to show structurally when a posting process hides evidence.

## 2. Framing: posting is an encoder with a known map

JPEG analogy (owner). Having established that JPEG discards information, nobody tests for shadows or other specific problems.
What the encoder discards is known from its design. Comparing raw with decoded shows what JPEG can never do.

- **Posting is the encoder.** It groups events by the GL key and keeps the sum. The key is the quantisation table.
- **Three levels, nested:** GL loses the most. The IL (a finer key, less lossy) is a compromise. The SJE stream is the raw
  signal and loses nothing. Written as keys, the claim is that each finer key refines the coarser one.
- **Premise not yet verified:** that every IL cell rolls up to exactly one GL cell. GL and IL expenditure debits agreed to the
  cent in the Dec 9 pilot (4,580 common keys, max difference 0.0), which supports it but does not prove the key relation.
- **No detection of the mechanism is needed.** We wrote the posting rule. What is needed is the **degree** of loss per cell,
  as a pointer. JPEG separates **distortion** (computed from the data alone, say per block) from **task failure** (needs a use).
  Significance lives with the use. Distortion says where significance is possible. A cell that came through unchanged cannot hide
  anything.
- **The GL arm needs no trained failure.** For anything that depends only on what the GL key discards, no method can recover it.
  That follows from the key. A constructed collision shows it. Data only measures how much it matters (AIM1 did this for
  collision counts).

## 3. A third MILM input

| Input | Question it answers | Needs an expectation? |
|---|---|---|
| Label rank | Which labels relate to what the user typed? | No |
| Residual prediction-failure (`\|delta\| + \|residual\|`; the first Kepler-type score, §3.6) | Where does what arrived differ from what the accounting path expected? | Yes (the residual) |
| **Structural loss** (new; named Insight Score in §3.1) | Where did posting collapse the most distinguishable events into one number? | No |

A fully reconciled cell has a residual-failure score driven by magnitude alone, with no residual, and can still score high on structural loss. It covers a case the residual form
cannot see. It is a pointer that says "look here", not a diagnosis.

**Integration caution:** the residual-failure score adds dollars to dollars. Any structural term must be commensurable or kept as a separate input,
and must degrade gracefully (zero structural loss reproduces today's ranking), as `rankWithResidual` does.

**Two readings of "model training"** (owner: both are useful):
1. **Feature.** The structural-loss profile is an input the scorer sees next to the typed values.
2. **Target.** The scorer is trained to predict where the structure is high, or where the IL and SJE gain appears, so the posting
   structure becomes the supervision signal. Care: the target is computed from the same events the scorer reads.

### 3.1 Names for the third input (owner decisions, 2026-12-10, later in the same session)

"Loss" was rejected as a name because it reads as financial loss. The owner's book uses the phrase "business event based insight
system" once, in [Chapter 25](https://ledgerlearning.com/books/balancing-act-financial-systems-textbook/on-line-balancing-act-text-book/chapter-25-find-the-event-file/).
It is a description there, not a defined term. The names below take its positive framing. The owner said the "Insight Viewer"
term is no longer used, so there is no collision with it.

| Name | Meaning |
|---|---|
| **Insight Score** | A per-cell measure computed from the cell's structure alone, before any interaction. It estimates how much more the event sequence or the pivot attributes would show than the posted cell does. It points ("look here") and does not diagnose. Replaces "structural loss" in §3 and "Loss Pointer" in earlier drafts. |
| **Event Insight** | The component from restoring the event sequence (for example gross against net, largest-event share, instrument count per cell). |
| **Pivot Insight** | The component from restoring the pivot attributes of the CAR (how many attributes describe the cell, and how spread out they are). |
| **Insight Seeding** | The behavior. The Insight Score sets the first ranking. As the user interacts, live scores count toward it. |

**Insight Seeding rules (proposal; freeze before any ranking is seen):**
1. **Cold start.** With no interaction, the ranking is driven by Insight Score.
2. **Counted, not overwritten.** Live scores (residual-failure score, selection context) add to the ranking. The seed value stays in the log, so
   its contribution can be measured.
3. **Fixed schedule.** Any weight that changes with interaction is fixed first and not tuned afterwards
   ([`AIM_VIEW_CONTRACT.md`](AIM_VIEW_CONTRACT.md) §3 and §5).

**The residual-failure score is a complementary input, not a component of Insight Score.** They answer different questions and use different units.

| | Residual-failure score | Insight Score |
|---|---|---|
| Question | Where is the books' account of this cell unsettled? | Where would more detail show the most that the posted view hides? |
| Needs | A residual, or a deviation from the cell median | Only the cell's structure |
| Units | Dollars | Dimensionless (shares and counts) |
| At cold start | Magnitude only (equals the anomaly score; no residual yet) | Fully available |
| Fires on | Gaps and magnitude, boosted by the rarity penalty on sparse cells | Dense cells that collapsed many events |

- High residual-failure score with high Insight: the gap can probably be explained from the events.
- High residual-failure score with zero Insight (a one-event cell): more detail cannot explain it, so it is likelier a data or rule problem.
- Zero residual-failure score with high Insight: nothing is flagged, but the cell hides a lot. This is the cold-start case. **The multiplier below cannot serve it** (see "Level 1 result"): `0 × (1 + w·I) = 0`.

**Proposed combination (tested on the Level 1 fixture only; found insufficient for cold start):** `rank = residualFailure × (1 + w · insight_seed)`, the same shape as the existing rarity penalty
in [`MilmTupleIndex.scala`](../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmTupleIndex.scala).
A multiplier avoids converting units (open question 5, §10), and with no Insight data the factor is 1, which reproduces today's
residual-failure ranking. **Open:** the weight `w` and the scale of `insight_seed` must be frozen before any ranking is seen.

**Limit to state in the definition:** Insight Score measures what is recoverable inside a cell. The physician case (§4) is a
large amount in a sparse cell and scores zero on it. `MilmTupleIndex` already surfaces that case through magnitude and
rarity. Insight Score is not a general anomaly score.

**PostLoss measures the contribution:** the residual-failure score alone against residualFailure × Insight on the same data.

### 3.2 Level 1 result (2026-12-10 16:27 AZT; constructed data written by the author, mechanism check only)

Code: [`MilmInsight.scala`](../02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/corpus/MilmInsight.scala)
and [`MilmInsightSpec.scala`](../02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/corpus/MilmInsightSpec.scala).
`sbt "testOnly *MilmInsightSpec"`: 9 tests, all pass. The author knows where the structure is, so this is **not** a blind test and
says nothing about real Virginia data.

**Definition frozen before the first run:** `spread = 1 − Σ share²`, `offset = 1 − |net|/gross`,
`eventInsight = 1 − (1 − spread)(1 − offset)`. Dimensionless, 0 to 1. A one-event cell scores 0.

| Cell | What it is | GL net | Event Insight | Notes |
|---|---|---|---|---|
| C | one event | 10,000 | 0 | |
| B | 200 offsetting events, 40 instruments | 10,000 | 0.99994 | GL cannot tell B from C |
| F | 100 offsetting events, **one** instrument | 10,000 | 0.99995 | IL balances cannot tell F from C either; only the event sequence can |
| D | 50 equal +100 events, 5 instruments | 5,000 | 0.98 | `offset = 0` |
| A | one +5,000,000 event, never-seen cell | 5,000,000 | 0 | the residual-failure score and the rarity penalty surface it; Insight does not |

**What the fixture supports:**
- The three substrates separate as designed: GL fails on B, C, F; IL balances separate B from C but not F from C; the event
  sequence separates all three.
- The residual-failure score alone scores B, C and F identically (same posted amount, same cell median). Seeding at `w = 1` ranks B and F above C.
  With `w = 0` it reproduces the residual-failure score exactly. A stays first.

**Two problems the fixture exposed (both need an owner decision before the real-data scan):**
1. **The multiplier cannot lift a cell with zero residual-failure score.** `residualFailure × (1 + w·I)` is 0 when the score is 0. The cold-start case
   (no residual, amount at the cell median) is exactly where the seed should act, and the multiplier fails there. The seed needs
   a form that is not purely multiplicative, for example Insight as the primary key at cold start with the residual-failure score as the tie-break,
   or a normalised sum. That brings back the commensurability question (§10, item 5). §3.1's earlier claim that the multiplier
   serves the cold-start case is withdrawn.
2. **Cell D scores 0.98 although nothing cancels.** `spread` measures how many comparably sized events were summed, not whether
   anything was hidden by cancellation. Whether D deserves a high score is a definition question: instrument identity is still lost
   (5 instruments in one cell), so there may be something to recover. If the owner decides that only cancellation or
   instrument-level difference counts, `spread` should be weighted by the instrument count or replaced. I have not changed the
   definition.

### 3.3 Split into Cancelled Activity and instrument structure: v2 (2026-12-11 01:19 AZT clock read)

**Why:** v1 Event Insight blended two properties that the substrates recover differently. **Cancelled Activity** (the share of gross that cancelled inside the net) is
recovered only by the event sequence. **Instrument structure** (how unevenly the net spreads over instruments) is recovered by IL
balances and carries the pivot join into the CAR. v1 scored F (100 offsetting events on one instrument) at 0.99995 although IL
balances add nothing for it, and D (50 equal events over 5 instruments) at 0.98 mostly on activity.

**v2 definition (v1 code and results are unchanged):** `cancelledActivity = 1 − |net|/gross`;
`instrumentStructure = 1 − Σ tᵢ²`, `tᵢ = |instrument net i| / Σ|instrument net|`. Both dimensionless, 0 to 1.

**Predictions written before the run (arithmetic on the fixture), and results:**

| Cell | Cancelled Activity predicted / observed | Instrument structure predicted / observed |
|---|---|---|
| C, A | 0 / 0 | 0 / 0 |
| B | 0.98741 / 0.98741 | 0.975 / 0.975 |
| F | 0.995 / 0.995 | 0 / 0 |
| D | 0 / 0 | 0.8 / 0.8 |

`sbt "testOnly *MilmInsightSpec"`: 12 tests pass (tests 10 to 12 are v2). Constructed data, so the predictions confirm the
arithmetic and the separation. They are not evidence about Virginia data. The cold-start combination problem (§3.2, item 1) is
**not** addressed by v2. It stays open, and the split suggests two separate pointers may serve better than one blended seed.

### 3.4 Gate on exit from the MILM Feasibility Study (proposal)

**What the gate decides:** whether to ask for approval of the next scan (new views, so a new physical pass under the AGENTS.md
launch gate). It does not decide whether the idea is true. The gate is a go, revise or stop decision, and it is the owner's.

| Outcome | Condition (all written before any real-data ranking) |
|---|---|
| **Go** | (on the stand-alone claim, §3.5) Controls tie, and distinctness holds, and non-trivial coverage holds, and (if a held-out outcome is available) pointer value holds |
| **Revise** | Controls tie but one criterion fails. Define v3, record why, rerun the slice once |
| **Stop** | Controls do not tie, or the pointers add nothing beyond magnitude and the residual-failure score on the slice. Record as a negative result |

**No guessed numbers are needed.** Criteria are one of three kinds, none requiring a number someone does not know:
1. **Upper bounds from existing counts (predicted now).** In the FY2012 permutation table, 199,994 of 551,061 GL keys (36.3%) hold
   one event, so Cancelled Activity must be 0 for at least 36.3% of keys. 109,725 keys (19.9%) hold more than one instrument, so instrument
   structure can be non-zero for at most about 19.9%. A slice that exceeds either bound has a bug. These come from counts already
   read (§4), and the same bounds can be read for the other years at no cost.
2. **Comparison to a null built from the same data.** For distinctness, report rank agreement between each pointer and magnitude,
   and with the residual-failure score, against the agreement obtained when instrument labels are shuffled within cells. The pointer is distinct if it
   lies outside the shuffled range. The shuffle needs no prior number.
3. **Held-out gain against its own noise.** Pointer value is the difference in survival gain between high-score and low-score cells
   on held-out years, against the spread of that difference over bootstrap resamples of the low-score half. Written as a rule,
   not a number.

**What I cannot predict now:** the distribution of real scores, and how many cells exceed any cut. Those are read from the
counts-only profile (stage 3) before the slice, and thresholds are set as quantiles of that profile, before looking at which
cells rank highest.

### 3.5 MILM is scoring on the metric; two claims (owner, 2026-12-11)

**Definition.** MILM is the method: typed metrics are scored, the user follows the ranking, and each ranked item links down to
bounded detail. It does not fix which scores are used. The data available decides which scores apply. Residual prediction-failure, instrument
structure and Cancelled Activity are the **demonstration set** this data supports, chosen to test feasibility. Others can be added
when the data supports them. No claim of exhaustiveness is made.

**Admission rule for a demonstration score (proposal, so that "any score" stays falsifiable):** a constructed pair of cells that
the existing scores rate the same and the new score separates, and a definition frozen before any ranking is seen. The result
is negative if no score beats magnitude on held-out data.

**Name (owner, 2026-12-11):** **Cancelled Activity** replaces "churn" (v1 "offset"): the share of gross activity that cancelled
inside the net, `1 − |net|/gross`. "Activity" alone would be wrong because cell D (50 equal events) is very active and scores 0.
An event-count or timing measure would be a separate score and does not exist yet.

**Two claims, reported separately:**
1. **Stand-alone claim (primary).** MILM scoring on the IL and SJE stream finds signal with no legacy ledger present. A company
   that adopts an IL does not need to keep the old GL running to show the GL's weakness. The gate's Go condition (§3.4) depends on this
   claim.
2. **Transition claim (secondary).** What is lost by keeping only the posted view. The GL arm of the Substrate test is a
   coarse view of the IL: taken from the Virginia GL where it ties to the IL (as in the Dec 9 pilot for expenditure debits), or
   derived by summing the IL. It is a comparison arm, not a rival system.

**Cold start in this reading** is a day-one test of the method: no question, no interaction history and no legacy comparison. It is
distinct from the other sense, a cell with no peer history, which the rarity penalty already handles.

**Open:** whether the structural scores should be defined over any coarse and fine key pair, so they run at IL against SJE with no GL
present (the owner did not answer this on 2026-12-11).
Abstract title reworded 2026-12-11 to "Scoring Metrics in a Business-Event Repository" so it no longer ties MILM to the legacy ledger.

### 3.6 Score classes and the Kepler-type family (owner decisions, 2026-12-11)

**Kepler's case (owner).** A model, a circular orbit, was confounded by observation. A Kepler-type score is a **prediction
failure**: how far a metric lies from a stated expectation, judged against how well that expectation usually holds. Kepler's 8
arc-minutes mattered because the model was tight, not because the miss was large.

**Naming (owner: "be bolder"):**

| Level | Name | Meaning |
|---|---|---|
| Family | **Kepler-type scoring** (formal: **prediction-failure scoring**) | Any score defined by a stated expectation and an error scale |
| First member | **Residual prediction-failure** | The form already coded: commitment against posted debit, `|delta| + |residual|`. It was the first example, and its expectation is hard-wired |

A family member must **name its expectation and its error scale**. The residual form's expectation is "commitments settle as
postings within the year" and its error scale is 1 (dollars). The code does not state either, and the family name does not
change that.

**Code rename done 2026-12-11 (behaviour unchanged; 83 MILM tests pass, 7 canceled for want of saved corpus data):**

| Old | New |
|---|---|
| `keplerScore` (field of `TupleAnomalyScore`) | `residualFailureScore` |
| `rankWithResidual` | `rankByResidualFailure` |
| `rankedCandidatesKepler` | `rankedCandidatesResidualFailure` |
| `useKepler` | `useResidualFailure` |

User-facing strings in `MilmLocal`, `MilmLanguage` and the `99-interpretation/milm` page were changed to "residual-failure".
`app.js` was edited and not run (the local `node` fails to load a library), so the page is **unchecked**; the edit is limited to
labels, one function name and CSS class names. **Old names remain in earlier records on purpose** (the audit register,
the Dec 2 evidence and earlier handoff entries). They refer to the same objects: `keplerScore` is `residualFailureScore`.
"Kepler Scoring" in `MILM_DESIGN.md` is now the family name, with the residual form as its first member.

**Classes of MILM score (working classification, not a taxonomy).** A class is defined by what its scores ask and what they need.

| Class | Asks | Needs | Existing members |
|---|---|---|---|
| **Prediction-failure** (Kepler-type) | Does the metric miss a stated expectation? | An expectation and an error scale | Residual prediction-failure |
| **Resolution** (structure) | What does a coarser view hide? | A coarse and a fine grouping of the same data | Cancelled Activity, instrument structure; attribute structure from the CAR when the data has one |
| **Peer** | Is this cell unusual among comparable cells? | A peer definition | `MilmTupleIndex` magnitude and rarity |
| **Trajectory** | Is its movement over time unusual? | A history | `MilmRanker` year-over-year delta |

- **Cancelled Activity and instrument structure are not Kepler-type.** They need no expectation. `1 − |net|/gross` is a fact about
  the cell. Forcing an expectation onto it ("a cell like this should net to about its gross") would add one it does not need.
- **Resolution scoring** names the class that §3.1 calls the Insight Score. "Insight Score" stays the user-facing name.
  Each member compares a coarse view with a finer one of the same data. The coarse view need not be the GL: it can be the IL against
  the SJE, so the class runs with no legacy ledger (§3.5). **Not yet built:** the code defines the structural scores against a cell
  of events and does not take a coarse and fine key pair.
- **A resolution score can only fall when the grouping coarsens** (for non-negative weights), so an attribute score is at most
  the instrument score. The claim is arithmetic, and I have not run the check.
- The physician case is a **peer** score, which is why the resolution class scores it zero.
- **Peer and trajectory scores exist in the code under other names.** The table reorganises what we have more than it adds.
- **Caveat on the classification.** There are four classes because there are four existing examples. Nothing shows they are the
  only classes. A taxonomy is only useful if a new score can fail to fit it, and nothing here tests that. The §3.5 admission rule
  (constructed pair, definition frozen first) decides what enters.

**Time and descriptor axes** have no score yet. A time-axis resolution score (when events fell inside the period) and an attribute
structure score over a richer CAR are the candidates the classification points to.

**The explanation check (idea, not tested, owner: not needed now).** The purpose behind prediction-failure scoring is to
prevent unsupported explanations: an LLM that asserts what the data do not support, or an analyst who reads inventory loss where
the data show a transfer. A check could test a stated explanation against instrument and event structure. It is recorded as the
motivation for the family and has no test attached.

## 4. What the existing outputs show (read-only, 2026-12-10)

All figures are direct queries of the Gold copy (`LedgerLabOutputs-Gold`, OneDrive; manifest
`data/test_evidence/gold_copy_20261114/MANIFEST.csv`). Nothing was written. They are observations on one case and one year, not
results.

**The physician case (vendor `809173805`, FY2014).**
- The $341,120,000 event is **one** PO line (`EP2081702`, 2014/06) under Dillwyn Correctional Center, object 94874. The vendor's
  other FY2014 commitment events are small ($745 to $102,752) and spread across Department of Corrections facilities. Its
  FY2014 COMMIT debit rows in the LDGR are 9 and sum to $341,287,357.40, equal to the offsets.
- At GL grain that cell (Dillwyn, COMMIT, object 94874, 2014/06, D) ranks **4th of 276,640** commitment debit cells by amount in
  `GL2014.csv`. Its `PERM_TBL2014.csv` row has `row_count = 1`.
- **Correction of an earlier statement** (made in the Dec 10 discussion and in the Level 2 plan wording): the case does **not**
  show that the GL hides a large movement. A GL-grain size ranker also surfaces the cell. What the GL key lacks is who the
  counterparty is. The case is a **magnitude-in-a-sparse-cell** signal, not a within-cell loss signal. A within-cell loss measure
  scores it zero, because one event was collapsed into nothing.
- The existing tuple index already scores this cell through magnitude and cell rarity. It stays a separate signal.

**Collapse structure, FY2012 permutation table** (`PERM_TBL2012.csv`, 551,061 GL keys, 19,384,662 events):
- 199,994 keys hold one event. 351,067 hold more than one. 109,725 of those hold more than one distinct instrument (`d_transIPID`).
- Event-count buckets: 1: 199,994; 2–10: 262,365; 11–100: 73,009; 101–1,000: 13,298; over 1,000: 2,395. Maximum 140,618.
- Counts only. Dollar-weighted loss (gross against net) needs the events.

## 5. Generalising beyond one case: the description profile

The point (owner): a cell that can be described by 1,000 attributes differs structurally from one described by 2, and the signal
should be about **data structure, not about vendor**. So the signal should name no attribute.

**Idea (not tested):** for each cell, a profile built from counts and ratios, comparable across cells and corpora:
- event count; distinct instruments in the cell;
- for each pivot attribute, the distinct values carried by the cell's instruments and their concentration;
- how many attributes are active, meaning more than one value within the cell;
- how the active attributes relate (independent or determined by one another);
- observed combinations against possible combinations.

A cell is unusual if its profile is unusual among its peers. No analyst names an attribute.

**What the permutation counts are, and are not (owner correction, checked):**
- `PermutationGenerator` counts distinct values of **SJE columns** per GL key, excluding the key, event identity and measures
  (`transJrnlID`, amount, unit price, statistic amount). In FY2012 the varying columns in the output are `transIPID`,
  `transCommitmentID`, `transJrnlDescript`, `transTransDate` and `transUnitOfMeasure`.
- Those are **not** the pivot-capable attributes. The pivot attributes are the **CAR** (the vendor master, joined on the
  instrument ID). They are not SJE columns and are absent from the permutation table. `car_dims` in the step-21 RESULT only
  reports which SJE columns the vendor determines. In the FY2012 log line it is not printed, so I could not read it.
- **IPID is a different kind of field.** It is the join key into the CAR, not one more attribute. Counting it as a dimension
  misdescribes the structure.
- So the earlier statement "only five attributes vary, so Virginia cannot test richness" was about SJE columns. It does not
  describe the pivot space. Withdrawn.

**What the real CAR holds** (headers and row counts only; populated and distinct counts not yet checked):
- `data/VendorMaster_full.csv`: 77,153 rows, 10 columns (`instID`, effective dates, `instHolderName`, `instTypeID`, address,
  city, state, postal code, `instAuditTrail`).
- `data/VendorMaster.csv`: 1,249 rows, 23 columns, adding `instNIGPClass`, `instGeoRegion`, `instSizeTier`, `instContractType`,
  `instExposureType`, `instFederalCFDA` and others. Whether this is real data or a fixture is **not confirmed**.
- `data/ViewSpec.csv` defines IL pivot views by CAR attribute (Round 0 `instTypeID`, Round 1 `instNIGPClass` active).
- Virginia's real CAR therefore looks thin (mostly name and address). That makes the "1,000 attributes" case one for the
  synthetic supplement or a richer master. Whether to build it is **OWNER**.

## 6. The IL pivot has not been tested in MILM

- The Milm scorers read `aim_movements.csv`, `aim_balances.csv`, `relationships.csv`, and similar reporting outputs. A search of
  `Milm*.scala` for vendor-master and CAR attribute names (`VendorMaster`, `instNIGP`, `instTypeID`, `instGeo`, `instSize`,
  `dimension_attributes`, `reference_attributes`) finds no use. The NIGP class MILM uses comes from the PO relationships, not
  from a CAR join.
- `ReportingPass` writes `dimension_attributes.csv` and `reference_attributes.csv`. In the retained `expanded-20261113`
  `reporting_failed` copy, `dimension_attributes.csv` holds a header only, and `reference_attributes.csv` holds the agency, fund,
  object, program and source reference tables. I did not check the Dec 2 `REPORT/` copy.
- IL pivots were exercised in CCP cost work (CCP3 views), not in MILM. So the structural claim "the IL can answer pivots the GL
  cannot" has not been exercised in the tool whose purpose is discovery.

## 7. View requirements for the next scan

The next scan needs views that produce pivot cuts. Declared as requirements here and in
[`AIM_VIEW_CONTRACT.md`](AIM_VIEW_CONTRACT.md) §9 (draft). The existing four views and the three AIM views carry no CAR
attribute and no cell-structure columns.

1. **Cell-structure view** per GL cell: event count, gross absolute amount, net amount, largest-event share, distinct
   instruments, active months. Whether step 20 or step 21 (which already read the SJE once per year) can emit these as a
   by-product, with no new physical pass, is **to be checked**.
2. **Instrument-to-cell link:** which instruments sit in each cell (bounded), to carry the IL level. Depends on the unverified key
   refinement (§2).
3. **CAR cuts:** per cell, per pivot attribute, the amounts and counts by value. Attributes are taken as a task-agnostic set, not
   chosen after seeing results. Cardinality is checked first. Name and address fields are not cuts.
4. **Profile table** per cell, derived from 3 (a function of bounded view rows, so Python or Scala downstream, not a new pass).

## 8. Plan for PostLoss, in order (proposal)

1. **Constructed (Level 1):** two entities with identical posted totals and different event histories. A fixture and a unit
   test. This shows the mechanism and costs no corpus run.
2. **Existing outputs, counts only:** read the collapse structure from `PERM_TBL<yyyy>.csv` for all years and profile the real
   CAR (populated and distinct counts per column). No new pass.
3. **Pointer value:** test whether the Dec 9 survival gain (C 0.806 balance features, 0.819 plus event sequence) concentrates in
   vendor-years in high-collapse cells. The criterion is written before looking.
4. **Level 2 labelling:** top-N MILM items labelled as visible at GL grain, visible only with instrument identity, or visible
   only with event sequence. N and the labelling rule are written first. Add a fourth label for magnitude-in-a-sparse-cell, since
   the physician case belongs there.
5. **Views and the next scan** (§7), after the owner approves the view list and any new physical pass.
6. **Level 3 (planted known cases)** only with owner approval. Generation and scoring are separate sessions and the scorer stays
   blind to where the cases are.

### 8.1 Cycle for the two tests (proposal, 2026-12-10; last clean clock read 16:27:20 AZT)

**Names (owner, 2026-12-10):** the plain names replace PostLoss and SpotTest: **Substrate test** and **Encoding test**. The old
names remain in earlier records. The programme is not called "Phase 2 Revised AIM": AIM1–5 are closed, and reusing "AIM" would
suggest their locked protocols still apply. Use "MILM test cycle" until the owner picks a label.

Each test runs the same six stages, in order. A stage does not start until the one before it has a written exit criterion.

| Stage | Substrate test | Encoding test | Exit criterion (written first) |
|---|---|---|---|
| 1. Construct | Author-known fixture (§3.2 is done) | Fixture where wording carries a false signal and the numbers a true one | Control totals tie; the case that must fail fails |
| 2. Freeze | Insight definition, `w`, seeding form, thresholds, labelling rule, held-out split | Substrate (the Substrate test's best), encodings to compare, split | Recorded with a timestamp before any ranking is seen |
| 3. Profile, counts only | `PERM_TBL<yyyy>.csv` (all years), real CAR column counts | Same rows, no new pass | No new physical pass; numbers match the control totals |
| 4. Bounded scan | Whole-cell slice of about 40,000 events (Event Insight only) | Not before the Substrate test closes | Rank agreement against the residual-failure score and magnitude reported against the frozen thresholds |
| 5. Held-out and blind | Pointer value on held-out years; Level 3 planted cases with separate generation and scoring sessions | Held-out years or entities; planted wording trap | Recall or gain reported against the frozen criterion |
| 6. Gate | Owner decides: freeze the substrate and the scorer configuration | Owner decides: record the result | Nothing from the Encoding test may change the Substrate test's frozen items |

**Order and dependency**
- The Encoding test consumes the frozen output of the Substrate test (one direction only).
- Stage 1 of the Encoding test can be written while the Substrate test is at stages 3 to 5. It is only a fixture, and it must not
  use any Substrate-test result.
- Inside the Substrate test there are two factors: the substrate (GL, IL balances, IL plus SJE) and the scorer inputs (residual-failure score
  alone against the residual-failure score seeded by Insight). The Insight ablation lives inside it and is not a third test.
- CCP stays separate and last (owner, 2026-12-10).

**Critical path (AGENTS.md elapsed-time review):** stage 3 (counts only, no pass) and stage 1 for the Encoding test do not wait
for each other. Stage 4 waits on the owner's approval of the slice method and, for Pivot Insight, on a real or synthetic CAR.
Stage 5's Level 3 data needs a separate generation session before scoring can start. No stage here adds a physical pass.

### 8.2 MILM Feasibility Study: next steps (owner-approved plan, 2026-12-11 02:14:54 AZT clock read)

**Peer and trajectory scores are included as frozen baselines, not new ideas.** A feasibility claim that a resolution score adds
something needs a baseline to be measured against, and the pair test in §3.6 needs the other classes to separate from.

| Class | Existing scorer, frozen as coded | Parameters to record |
|---|---|---|
| Peer | `MilmTupleIndex` (`\|amount − cell median\| × (1 + rarity penalty)`) | Peer cell = (NIGP class, event, agency); rarity cut-off 5 observations; median as the reference |
| Trajectory | `MilmRanker.rank` (absolute year-over-year delta) | One-year delta; no scale |

**Owner decision (2026-12-11):** freeze both as coded. Do not redesign them first.

**Observation to check, not settled:** a trajectory score with a scale, meaning the entity's own history as the expectation, would
be a prediction-failure score (Kepler-type) whose expectation is the entity's own past. That is a design point for later, not part
of this study.

**Evidence that the classes cover something real (observation):** the Dec 2 rank-10 physician result came from the trajectory
scorer. At GL grain the same cell ranks 4th of 276,640 commitment cells by amount, which is a peer-type view (§4). Neither
scorer was built for it.

| Step | What | Physical pass? | Exit criterion (written first) | Status (2026-12-11) |
|---|---|---|---|---|
| 0 | Commit the current work on `milm-reporting-views` | No | Clean tree | **Done** |
| 1 | Define the structural scores over a **coarse and fine key pair**, with a fixture test and predictions written before the run | No | Predicted values match; no GL needed to compute the score | **Done** (`MilmInsight.resolutionStructure`, Test 13) |
| 2 | Freeze the baselines (peer, trajectory) as coded, record parameters | No | Parameters listed; existing tests unchanged | **Done** (§8.3) |
| 3 | A constructed pair for each of the four classes, where the other classes rate the two cells the same | No | Each pair separates as predicted | **Done** (`MilmInsightSpec` Test 14) |
| 4 | Counts-only profile of `PERM_TBL<yyyy>.csv` for all years, and of the real CAR columns (populated, distinct) | No | The §3.4 bounds recorded for every year; score quantiles read | **Done** (`MilmCorpusProfile`, §8.4) |
| 5 | Freeze thresholds, comparison rules and the held-out split | No | Written and timestamped before any ranking is seen | **Done** (§8.5) |
| 6 | Bounded whole-cell slice (about 40,000 events), the four classes scored side by side | **Owner approves the extraction method first** | Controls tie; rank agreement and top-N overlap reported against step 5 | Slice built 2026-12-11 (§8.6, option 3a: posting filter, payments only). **Instrument-structure bound failed; scoring not run; owner decision needed** |
| 7 | Held-out pointer value on the Dec 9 survival data (existing outputs) | No | Gain reported against its own noise | Next |
| 8 | Gate on the stand-alone claim: go, revise or stop | No | Owner decision | Final |

### 8.3 Frozen baseline scorers and parameters (Step 2, 2026-12-11 02:36:24 AZT)

| Class | Scorer implementation | Exact formula | Key / Scope | Parameters |
|---|---|---|---|---|
| **Peer** | `MilmTupleIndex.Index.score` | `\|amount − cellMedian\| × (1 + rarityPenalty)` | `(nigpClass, event, agencyName)` | Reference: median; threshold: 5 observations; `rarityPenalty = max(0, 5 - count)` |
| **Trajectory** | `MilmRanker.rank` | `\|current − prior\|` | `(programId, objectCode, period)` | Window: 1 prior year YoY step; scale: unscaled dollar delta |
| **Prediction-Failure** (Kepler-type) | `TupleAnomalyScore.residualFailureScore` / `MilmRanker.rankByResidualFailure` | `\|delta\| + \|residual\|` (or `(\|amount − median\| + \|residual\|) × (1 + rarity)`) | Cross-hierarchy cell or metric | Expectation: commitment settles within year; error scale: $1 |
| **Resolution** (Structure) | `MilmInsight.resolutionStructure` | `cancelledActivity = 1 − \|net\|/gross`<br>`fineStructure = 1 − Σ tᵢ²` | Coarse key `C`, Fine key `F` | Dimensionless [0, 1]; `tᵢ = \|fineNet_i\| / Σ\|fineNet\|` |

### 8.4 Counts-only profile of PERM_TBL and CAR across all 14 years (Step 4, 2026-12-11 02:36:24 AZT)

Run via pure Scala `MilmCorpusProfile.scala` over Gold outputs (`PERM_TBL2003.csv`–`PERM_TBL2016.csv`) and `data/VendorMaster_full.csv`. No new physical pass.

**1. PERM_TBL collapse structure across all 14 years (FY2003–FY2016):**

| FY | Total GL Keys | Single Event (`row_count=1`, Bound CA=0) | Multi Inst (`d_transIPID>1`, Max non-zero IS) | Max Events in 1 Cell | Max Inst in 1 Cell |
|---|---|---|---|---|---|
| 2003 | 292,669 | 86,310 (29.49%) | 58,125 (19.86%) | 216,963 | 214 |
| 2004 | 276,850 | 77,346 (27.94%) | 56,780 (20.51%) | 149,825 | 125 |
| 2005 | 278,266 | 79,760 (28.66%) | 54,173 (19.47%) | 57,662 | 109 |
| 2006 | 489,394 | 172,773 (35.30%) | 104,760 (21.41%) | 113,940 | 1,039 |
| 2007 | 498,964 | 174,570 (34.99%) | 107,148 (21.47%) | 131,066 | 989 |
| 2008 | 502,740 | 173,987 (34.61%) | 101,218 (20.13%) | 110,566 | 1,237 |
| 2009 | 280,064 | 78,905 (28.17%) | 42,716 (15.25%) | 115,266 | 116 |
| 2010 | 495,350 | 175,413 (35.41%) | 107,470 (21.70%) | 185,594 | 1,146 |
| 2011 | 540,280 | 189,531 (35.08%) | 107,444 (19.89%) | 161,410 | 1,029 |
| 2012 | 551,061 | 199,994 (36.29%) | 109,725 (19.91%) | 140,618 | 975 |
| 2013 | 558,663 | 207,639 (37.17%) | 109,641 (19.63%) | 163,918 | 1,481 |
| 2014 | 564,242 | 213,723 (37.88%) | 106,545 (18.88%) | 130,432 | 1,506 |
| 2015 | 553,438 | 207,855 (37.56%) | 103,371 (18.68%) | 131,902 | 1,695 |
| 2016 | 551,733 | 209,092 (37.90%) | 96,718 (17.53%) | 146,113 | 2,006 |

**2. CAR column richness (`VendorMaster_full.csv`, 77,153 rows):**
- `instID`: 77,153 populated (100%), 59,939 distinct.
- `instHolderName`: 77,153 populated (100%), 76,800 distinct.
- `instTypeID`: 77,153 populated (100%), 903 distinct.
- `instVendorAddress`: 77,153 populated (100%), 57,349 distinct.
- `instVendorCity`: 77,143 populated (100%), 22,857 distinct.
- `instVendorState`: 76,555 populated (99.2%), 4,462 distinct.
- `instVendorPostalCode`: 77,095 populated (99.9%), 21,680 distinct.
- `instAuditTrail`: 17,304 populated (22.4%), 5,289 distinct.
- `instEffectDate`, `instEffectEndDate`: 1 distinct value each.

### 8.5 Frozen thresholds, comparison rules, and held-out split (Step 5, 2026-12-11 02:36:24 AZT)

**1. Structural bounds (falsifiers):**
- Cancelled Activity MUST be 0.0 for ≥ 27.9% of GL cells in every year.
- Instrument Structure can be non-zero for at most ≤ 21.7% of GL cells in every year.
- Any slice or extraction exceeding these bounds fails immediately as a data/pipeline bug.

**2. Comparison rules (pre-registered evaluation protocol):**
- **Distinctness null test:** Compare rank agreement (Spearman $\rho$ and top-100 overlap) between Resolution pointers and magnitude/residual-failure score against a null distribution generated by shuffling instrument labels within cells ($N=1,000$ permutations). Distinctness is confirmed if real $\rho$ lies strictly outside the empirical 95% null envelope.
- **Non-trivial coverage:** At least 1.0% of evaluated cells must exhibit non-zero Resolution score.
- **Held-out gain:** Evaluation on survival data compares 1-year survival predictive gain between top-quartile vs bottom-quartile Resolution score cells against bootstrap noise ($B=1,000$ resamples) on held-out years.

**3. Held-out time split:**
- **Calibration / Discovery window:** FY2003–FY2012 (10 years).
- **Held-out Evaluation window:** FY2013–FY2016 (4 years).

**How the classes are compared (frozen at step 5, not set now):** rank correlation and top-N overlap compare orderings. Held-out gain
compares usefulness. The study uses both. Real score quantiles come from step 4. No numbers are guessed here.

**What the study does not claim:** a time-axis resolution score and an attribute-structure score over a richer CAR have no
members yet. They are added only if the step 4 profile shows the data supports one and a constructed pair (§3.5) exists. A fifth
class is not sought now.

**Open owner items:** the extraction method for step 6; whether the real `VendorMaster.csv` (1,249 rows, 23 columns) is real or a
fixture; the cold-start combination form (the multiplier cannot lift a zero score; two separate pointers may serve better).


### 8.5.1 Version 2 of the instrument bound (written 2026-12-14 00:26 AZT; **FROZEN 2026-12-14 00:27:38 AZT by owner sign-off**)

**Author: Bob (agent session). Written before any score was run or read.** §8.5 above is kept unedited as version 1.

**Why a new version.** The version 1 bound (instrument structure non-zero in at most 21.7% of GL cells) was measured on Gold output from
run `20261111_014229`. That run predates `VendorMaster_full.csv` and had about 2,210 distinct instruments in FY2003. Current engine output
has about 21,669. More distinct vendors means more cells with more than one vendor, so the old figure does not describe current output.
This is a stale yardstick, not a data shortage; no extra years or volume are needed.

**What was measured (current engine output, whole year, payments and revenue, vendor master loaded; direct counts of `PERM_TBL<yyyy>.csv`):**

| Year | Cells | Single-event share | Multi-instrument share |
|---|---|---|---|
| FY2003 | 364,157 | 29.50% | 32.51% |
| FY2004 | 351,678 | 28.05% | 33.53% |

The legacy and opaque identity arms agree to within 0.01 percentage points, so the bound does not depend on the identity mode.

**Version 2 rule (proposed):**
- Instrument Structure non-zero for at most **40%** of GL cells in a year, for output made with `VendorMaster_full.csv` loaded.
  The 40% is a judgment: the observed 32.5% to 33.5% plus about 6.5 points of room. It exists to catch a pipeline fault, not to test the hypothesis.
- Cancelled Activity zero for at least 27.9% of cells: **unchanged**. Current output passes (single-event share 28.05% to 29.50%).
- A run made without the vendor master is outside this rule and is not scored.

**Limits (stated, not hidden):**
- Only FY2003 and FY2004 exist in current output. FY2005 to FY2016 were deleted (2026-12-12) and have not been re-profiled. The 40% is
  therefore provisional for those years. Each year is checked against it when it is generated, and a breach is reported, not silently re-set.
- The profile of FY2003 and FY2004 was seen before this bound was set, so it is not a prediction. Its purpose is only to stop a faulty run being scored.

**Owner decision (2026-12-14 00:27:38 AZT clock read): "40% is fine."** This section is now frozen version 2. Any further change is a new version.
The heading time was first written as 00:30 from an estimate; the clock read 00:25:57 when the section was started, so it is corrected to 00:26.



### 8.6 Step 6 slice: built, one frozen bound failed, scoring not run (2026-12-11 09:32 AZT clock read)

**Author: Bob (agent session). Session type: IMPLEMENTATION and VERIFICATION. No generator, truth sidecar or closed AIM file was read.**

**Method (owner chose option 3a, 2026-12-11):** no separate extractor. The filter sits in the posting process
(`ExpandedInstrumentLedger.postFresh`, new optional params `agencyFilter` and `sliceJournalOut`). It keeps the SJE rows whose agency key
(field 12; both legs of every pair carry it) equals the filter, and writes them to a slice file. Without `agencyFilter` the code path is
unchanged. Fixture test: `ExpandedInstrumentLedgerSpec` "agency slice ..." (predictions written first: 8 read, 6 kept, 2 skipped,
2 ledger rows, net 0; filter `ZZ` fails with "kept no rows"). 2 of 2 tests in that spec pass.

**Run (FY2003, agency key 249, payments only; PO rows excluded, so commitments are out of scope for this slice):**
- Prep `--steps ttl,2p,2m`, `--ttlType E`, opaque identity (`phase1_identity_upgrade_v1/identity_map.csv`), `VendorMaster_full.csv` by absolute
  path (77,153 entries loaded). One full-year pass: 5,817,037 source rows, 11,738,914 merged SJE rows, ttl 278 s, 2m 79 s.
- Post `--step 3 --agencyFilter 249`: read 11,738,914, kept 71,080 (35,540 pairs), skipped 11,667,834, 11,858 IL rows, net 0, 41 s.
  One read of the merged journal; checksum receipt verified; no sort, no spill, no extra pass beyond the prep the owner accepted.
- Location (git-ignored): `session-run.tmp/milm_step6_fy03_a249/slice_a249/` (`SliceSJE_FY03_A249.csv`, `LDGR2003.csv`).
- Output left in place: the full FY03 prep (about 17 GB under `FY03.generations`). Delete when the owner agrees.

**Controls (direct observations):**

| Control | Result |
|---|---|
| Pairs balance | PASS: direct 116,128,283.35, offset −116,128,283.35, net 0 |
| Events match the earlier run for the same agency | PASS: 35,540 `EXP` events, equal to `PERM_TBL2003` (run `20261204_082918`) |
| GL-key cells match | PASS: 4,331 cells in both |
| Single-event cells | PASS: 1,138 (26.28%) in both |
| §8.5 Cancelled Activity zero for at least 27.9% of cells | **Not comparable as run**: my check measured 76.91% zero, which satisfies the floor, but see the note below on how I measured it |
| §8.5 instrument structure non-zero for at most 21.7% of cells | **FAIL: 40.27% of cells have more than one instrument** (1,744 of 4,331). The earlier run gave 1.04% for the same cells |

**Why the bound failed (observation first, then reading):**
- The earlier run used `--ttlType B` and legacy vendor identity. This run used opaque identities. The slice has 596 distinct instrument IDs, all
  `v`-prefixed. One instrument carries 11,652 of the 35,540 payment events (33%), and the next two carry 1,909 and 1,633.
- The cell keys and event counts are identical. Only the instrument split differs. **Most likely cause (observation plus reading):** the
  Dec 4 run that produced the `PERM_TBL2003.csv` I compared against is recorded in `SESSION_HANDOFF.md` (2026-12-04 09:19 entry) as having
  never loaded the VendorMaster (0 entries; 67% of FY05 events under `0000000000`). A `va_fresh_logs` prep log also shows
  `VendorMaster: data/VendorMaster_full.csv (0 entries)`. I did not confirm that this exact log belongs to run `20261204_082918`, and I did
  not check which run produced the Gold `PERM_TBL` files. If they share the fault, the §8.4 bound of at most 21.7% non-zero instrument
  structure was measured on vendor-collapsed data. Resolved vendors would then raise it, as seen here (40.27%).
- Other candidates, not tested: (a) `--agencyUnattributed` assigns one opaque ID per agency to unresolved payments; (b) the identity map
  separates names that legacy IDs merged; (c) §8.4 used `d_transIPID` per GL key, which may differ from my per-cell count of field 0.
- Consequence if the likely cause holds: the §8.5 instrument bound and the §8.4 profile need re-measuring on vendor-resolved output before any
  slice can be judged against them. That is a design decision, not a data bug in the slice.
- My cancelled-activity and instrument counts were computed with a one-off `awk` over the slice file for inspection only. They are not the
  scorer's output and must not be used as results. Scoring uses the Scala scorers.

**What was not done:** none of the four scorers ran on the slice. Thresholds were not touched. §8.5 says a bound breach fails the slice
immediately, so I stopped here rather than score a slice that fails the frozen rule.

**Decisions for the owner:**
1. The frozen instrument bound probably rests on `PERM_TBL` files from a run with no VendorMaster. Choose: (a) confirm that by reading the
   Gold manifest or run logs for the `PERM_TBL` source, then re-profile on vendor-resolved output and re-freeze the bound before scoring
   (rule: any change is recorded as a new version); or (b) keep the bound as frozen, treat this slice as failed, and trace the cause first.
   I recommend (a), but the bound is frozen text, so I did not change it.
2. Keep the opaque-identity slice as a second, separately reported slice, or discard it?
3. Delete the 17 GB FY03 prep once the slice is accepted or replaced?

#### 8.6.1 Correction to the "likely cause" above (2026-12-11 12:51:52 AZT clock read; direct observations from Gold)

**Author: Bob (agent session).** The §8.6 "most likely cause" named the wrong source. The §8.4 profile read the Gold copy
(`MilmCorpusProfile` uses `LedgerLabOutputs-Gold`), whose README gives source run `20261111_014229` (commit `d500af4`, run-2 layout). It
is **not** the Dec 4 run `20261204_082918` that §8.6 compared against, and it predates `VendorMaster_full.csv` (built 2026-12-01). Gold's
`PERM_TBL2003.csv` differs from the Dec 4 file (`cmp` differs at char 112) and has an older column set (no `d_transSourceSystemID` etc.).
The §8.6 sentence tying the bound to a run with no vendor master is withdrawn. The earlier entry is kept, not edited.

Gold FY2003, agency 249, `EXP` cells (counted by a one-off `awk` for inspection, not scorer output):

| Source | Cells | Events | Single-event cells | Cells with more than one instrument |
|---|---|---|---|---|
| Gold, run `20261111_014229` | 3,709 | 35,540 | 972 | 1,049 (28.28%) |
| Dec 4 run `20261204_082918` | 4,331 | 35,540 | 1,138 | 45 (1.04%) |
| This session's slice (opaque IDs, full vendor master) | 4,331 | 35,540 | 1,138 | 1,744 (40.27%) |

**What this shows (observation):**
- Gold already exceeds 21.7% for this agency (28.28%). Its whole-year share is 19.07% of D cells. So the §8.5 bound, set from whole-year
  corpus counts, **does not hold for a single-agency slice even on the reference data.** A slice with 40.27% is not shown to be a bug by
  that bound. §8.5 text says "any slice"; the bound was profiled per year, not per agency, so its scope is wrong for this use. That is a
  design error in the frozen text, not evidence about the slice.
- Three runs give three cell counts and three instrument shares for the same 35,540 events (3,709, 4,331, 4,331 cells; 28.28%, 1.04%, 40.27%
  multi-instrument). The cell definition and the identity treatment both changed between them. I have not traced which factor causes which
  difference. The Dec 4 figure (1.04%) is the one that looks wrong: it came from a run recorded as having no vendor master.

**Not established:** whether 40.27% is the right figure for vendor-resolved FY2003 payments, and whether an agency-level bound exists at all.
The year-wide bound would need a whole-year slice (11.7 M events) to apply as frozen.

**Decision for the owner (replaces item 1 above):** (a) re-scope the bound as a year-wide check and apply it to the whole-year post (the
unfiltered FY2003 posting) while the agency slice is judged by Gold and by its own controls; or (b) profile agency-level shares from
Gold for all agencies and freeze an agency-level range as a new version before any ranking is seen. I recommend (a) for the bound and (b)
only if the study needs per-agency falsifiers. Either way the change is recorded as a new version, because §8.5 is frozen text.


### 8.7 Corpus-wide scoring plan, version 1 (written 2026-12-14 00:37 AZT, clock read 00:36:25 at the start of writing; **before any score is computed or read**)

**Author: Bob (agent session). Session type: DEVELOPMENT of a Scala scorer on committed engine output. No generator source, truth sidecar or restricted file opened.**
Scope set by the owner on 2026-12-14: all three source groups, **PO commitments, payments and revenue**. Inputs: the FY2003 and FY2004 exploration
runs (§ handoff 2026-12-12), legacy arm, `LDGR<yyyy>.csv` (the IL; one signed net row per instrument and GL cell) and `GL<yyyy>.csv`. No new run, no new pass
over the merged SJE.

**Cell and groups.** A cell is (agency, nominal account, fund, object, period), taken from the `D` rows of the ledger (agency = field 9, fund = field 10,
object = field 11, nominal account = field 13, period = field 19). The same five fields appear in `PERM_TBL`, so cell counts can be tied to it.
Group by source system (field 5): `Payment Sys`, `PO Sys`, `Revenue Sys`. Every result is reported per group and for all groups together.

**Scores (all computed per cell):**
- **Resolution (the study's pointer):** `MilmInsight.resolutionStructure` with coarse key = cell, fine key = instrument (`ldgrIPID`), amount = the ledger's
  signed net. Report `cancelledActivity` and `fineStructure`.
- **Magnitude baseline:** `|net|` of the cell (the posted amount a GL view shows). Stands in for the §8.3 magnitude / prediction-failure class on this input.
- **Trajectory (FY2004 only):** `|net(FY2004) − net(FY2003)|` for the same agency, nominal account, fund, object and calendar month position.
- **Not scored in this version:** Peer (needs NIGP class and event, not in the ledger) and event-grain cancelled activity (needs the SJE detail, which is an
  additional physical pass and needs separate owner approval). Both are named as gaps, not hidden.

**Grain caveat (stated first, not discovered later):** the ledger nets events inside an instrument, so `cancelledActivity` here measures cancellation
**between instruments**, not between events. It can only be lower than or equal to the event-grain figure's information. The §8.5 floor (≥ 27.9% zero) is
checked on this grain and reported as such.

**Checks run before any rank is read (a failure stops the run):**
1. Cell count per group equals the count of `D` rows in the matching `PERM_TBL` for the same year. 2. The sum of cell nets equals the sum of `GL<yyyy>.csv`
`D` totals. 3. §8.5.1: share of cells with more than one instrument at most 40%; §8.5: cancelled activity zero for at least 27.9% of cells.

**Statistics (frozen in §8.5; not changed here):** Spearman ρ (average ranks for ties) and top-100 overlap between Resolution (`fineStructure`) and the magnitude
baseline; a null from 1,000 permutations that shuffle instrument labels across the rows of each source group (cell membership and amounts fixed; a PO instrument label never lands in a payment cell; amended 00:41 before any run); distinctness holds if
the real ρ lies outside the empirical 95% null envelope; coverage is the share of cells with non-zero Resolution score (floor 1.0%). The null uses a fast replica of
the formula, checked equal to `MilmInsight.resolutionStructure` on the real labels before the permutations run.

**Predictions (written now, before the run):** (a) coverage far above 1.0% in every group, because about a third of cells have several instruments;
(b) payments and revenue show a Resolution–magnitude ρ near zero or negative, since Resolution is dimensionless and magnitude is not; (c) PO cells show the
lowest coverage (9.1% multi-instrument in FY03, from the Gold and current `PERM_TBL`); (d) the real ρ lies outside the null envelope. Any miss is reported as a miss.

**Held-out window:** FY2013–FY2016 are not on disk. This version uses calibration years only and makes no held-out claim.


### 8.7.1 Results of the plan above (run 2026-12-14 00:45 AZT; clock read 00:46:41 when this section was started)

**Author: Bob (agent session).** Code: `MilmCorpusScore` and `MilmCorpusScoreSpec` (6 of 6 tests pass; predictions for the fixture were written before its first run).
Input: legacy-arm FY2003 and FY2004 exploration output (`session-run.tmp/explore/fy0304_legacy`). Full tables: `session-run.tmp/explore/score_fy0304_legacy/MILM_CORPUS_SCORE.md`
(git-ignored). Exploration, not evidence. No Python. No new pass over the merged SJE.

**Controls (all PASS, both years):** cell counts per group equal `PERM_TBL` `D` rows; every cell net ties to the `GL` `D` total within 0.01; multi-instrument cells 31.88% (FY03)
and 33.01% (FY04), under the 40% bound of §8.5.1; cancelled activity zero for 95.90% and 95.59% of cells (floor 27.9%). The fast replica of the formula matches
`MilmInsight.resolutionStructure` to 4e-15; quantised and exact Spearman agree to six places.

**Results (1,000 permutations, seed 20261214):**

| Year | Group | Cells | Coverage (Resolution above 0) | Spearman ρ vs \|net\| | Null ρ, 2.5% to 97.5% | Top-100 overlap |
|---|---|---|---|---|---|---|
| FY03 | Payments | 310,349 | 36.36% | 0.3813 | 0.3797 to 0.3805 | 1 |
| FY03 | PO commitments | 17,737 | 8.92% | 0.2536 | 0.2430 to 0.2497 | 16 |
| FY03 | Revenue | 32,362 | **0.00%** (below 1.0% floor) | 0 (constant score) | 0 to 0 | 0 |
| FY04 | Payments | 315,132 | 36.35% | 0.3823 | 0.3805 to 0.3813 | 0 |
| FY04 | PO commitments | 142 | **0.70%** (below 1.0% floor) | 0.1462 | 0 to 0.1462 | 74 of 100 (only 142 cells; the null gives 74 too) |
| FY04 | Revenue | 33,370 | **0.00%** (below 1.0% floor) | 0 (constant score) | 0 to 0 | 0 |

Trajectory (FY04 against FY03, Resolution vs year-over-year change): payments ρ 0.2888, PO 0.1389, revenue 0, all groups 0.2255.

**Predictions against outcome (written in §8.7 before the run):**
- (a) coverage far above 1.0% in every group: **missed.** Revenue is 0.00% in both years and FY04 PO is 0.70%.
- (b) payments and revenue ρ near zero or negative: **missed for payments** (ρ about +0.38). Revenue has no variation to correlate.
- (c) PO has the lowest coverage: **missed.** Revenue is lower (0%). PO is lowest of the groups that score above zero in FY03.
- (d) real ρ outside the null envelope: **held for payments, FY03 PO and all groups; failed for revenue and FY04 PO** (constant or tiny sets).

**Two findings that limit what these numbers mean (read these before the table):**
1. **The label-shuffle null does not test distinctness on ledger input.** In the ledger, each instrument has one row per cell, so a cell's rows are already distinct instruments.
   Shuffling labels across rows keeps them distinct almost everywhere, and the shuffled score stays almost equal to the real one. The real ρ sits only about 0.0008 above the null,
   so it is "outside the envelope" under the frozen §8.5 rule while being practically identical to the null. The rule is satisfied but carries no information here.
   The shuffle is informative only on event-grain input (several events per instrument inside a cell). That needs the SJE detail, which is a new physical pass and needs owner approval.
2. **Revenue scores zero by construction.** In FY03 the 3,373 revenue instruments each appear under one nominal account only, and every revenue cell holds one instrument.
   Revenue instrument IDs come from the typed fallback keyed on agency and source (STATUS 2026-12-01), which matches this reading. The instrument is not finer than the cell, so
   instrument-level Resolution cannot see anything in revenue. Revenue needs a finer key (for example event or document) before it can be scored this way.

**Other observations:**
- FY04 PO has 224 accepted records because the raw `VA_opendata_FY2004.txt` is 75 KB, against 16 MB for FY2003. This is a source-data fact, not an engine fault.
  PO results for FY04 should not be read as a finding.
- Positive ρ with magnitude (about 0.38 for payments) means larger cells tend to have more, and more evenly split, instruments. It is not evidence that Resolution finds something magnitude misses.
- Top-100 overlap is 0 or 1 for payments. Ties among high scores were not examined.
- Peer and event-grain cancelled activity were not scored (named as gaps in §8.7). No held-out claim; FY2013 to FY2016 are not on disk.


### 8.7.2 Second scoring run: FY2010 to FY2012 (plan written after the clock read 00:53:50 and before the run started at 00:54:15; the heading time first said 00:55, an estimate, corrected here; **before the runs start**)

**Author: Bob (agent session). Owner direction 2026-12-14: revenue data is of little value; rerun on a different year selection, 3 or 4 years.**
**Years: FY2010, FY2011, FY2012**, legacy arm, `--ttlType B`, monthly, `VendorMaster_full.csv`, steps prep + 3,20,21, through `scripts/explore_run.sh` (exploration, not evidence).
**Why these:** the PO source files for FY2005 (349 KB) and FY2009 (empty) are too small to score, and FY2004 was already seen to be tiny. FY2006 to FY2008 also qualify. FY2010 to FY2012 are
consecutive (the trajectory step needs one-year gaps) and sit inside the calibration window FY2003 to FY2012. FY2013 to FY2016 are the held-out window and are **not used**, so the
held-out evaluation stays unseen. A fourth year was not added: FY2013 would spend held-out data, and FY2009 has no PO data.
Same scorer, same frozen bounds (§8.5, §8.5.1), same 1,000 permutations and seed. No code change. Revenue stays in the run, and its result is reported either way.

**Predictions (written before the run):**
(a) Payments coverage near 36%, as in FY03 and FY04 (the cells and vendor mix should be similar); (b) PO coverage is larger than in FY03 and the group is large (these files are 30 times the FY03 size);
(c) revenue coverage 0.00% again, since the instrument ID rule is unchanged; (d) the permutation null stays within a few thousandths of the real ρ for payments (same ledger-grain reason as §8.7.1);
(e) the 40% instrument bound may fail in later years if vendor counts grow; a breach stops that year and is reported, not re-set.


### 8.7.3 Results of the FY2010 to FY2012 run (run finished 2026-12-14 04:13 AZT; clock read 04:13:51 when this section was started)

**Author: Bob (agent session).** Same code, bounds, seed and 1,000 permutations as §8.7.1; no code change since commit `9bdfbfe`. Prep and posting for the three years ran in parallel
(37 minutes, rc=0, vendor master loaded, 1.5 to 1.7 million PO records accepted per year); scoring took 5 minutes. Tables: `session-run.tmp/explore/score_fy1012_legacy/MILM_CORPUS_SCORE.md` (git-ignored). Exploration, not evidence.

**Controls (all PASS, all three years):** cell counts tie to `PERM_TBL`; every cell net ties to `GL` within 0.01; multi-instrument cells 29.16%, 28.38%, 28.00% (limit 40%);
cancelled activity zero for 97.1% to 97.4% (floor 27.9%); the fast replica matches `MilmInsight` to 1e-14.

| Year | Group | Cells | Coverage | Spearman ρ vs \|net\| | Null ρ, 2.5% to 97.5% | Top-100 overlap (null range) |
|---|---|---|---|---|---|---|
| FY10 | Payments | 319,182 | 34.19% | 0.4015 | 0.3999 to 0.4006 | 0 (0 to 0) |
| FY10 | PO commitments | 210,180 | 25.63% | 0.3416 | 0.3402 to 0.3410 | 2 (1 to 3) |
| FY10 | Revenue | 37,323 | **0.00%** | 0 | 0 to 0 | 0 |
| FY11 | Payments | 341,258 | 33.27% | 0.3980 | 0.3965 to 0.3972 | 0 (0 to 0) |
| FY11 | PO commitments | 234,778 | 24.96% | 0.3413 | 0.3397 to 0.3405 | 1 (0 to 3) |
| FY11 | Revenue | 39,362 | **0.00%** | 0 | 0 to 0 | 0 |
| FY12 | Payments | 331,270 | 33.16% | 0.3931 | 0.3916 to 0.3923 | 0 (0 to 0) |
| FY12 | PO commitments | 255,579 | 24.31% | 0.3383 | 0.3368 to 0.3375 | 2 (0 to 2) |
| FY12 | Revenue | 37,127 | **0.00%** | 0 | 0 to 0 | 0 |

Trajectory against Resolution (ρ): FY11 vs FY10: payments 0.3197, PO 0.2862, all groups 0.2723. FY12 vs FY11: payments 0.2860, PO 0.2900, all groups 0.2589. Revenue is 0 in both.

**Predictions against outcome (written in §8.7.2 before the run):**
- (a) payments coverage near 36%: **held roughly.** 33.2% to 34.2%, a little lower and drifting down each year.
- (b) PO coverage larger than in FY03 and the group large: **held.** Coverage 24% to 26% (FY03: 8.9%), 210,000 to 256,000 cells (FY03: 17,737).
- (c) revenue coverage 0.00%: **held**, in all three years.
- (d) null within a few thousandths of the real ρ for payments: **held.** The gap is 0.0009 to 0.0016.
- (e) the 40% bound may fail in later years: **did not happen.** The share falls from 29.2% to 28.0%.

**What the three years show.**
- The picture from FY03 and FY04 repeats in a different era, with a bigger PO group. Resolution gives a non-zero score to about a third of payment cells and a quarter of PO cells, and it agrees only moderately with
  size (ρ about 0.40 payments, 0.34 PO). It is neither a copy of size nor unrelated to it.
- PO has no cancelled activity at all (100% zero) at ledger grain. Commitments hold no offsetting instruments here; PO Resolution is all vendor spread.
- Top-100 overlap with the size ranking is 0 to 2 in every year and group. The ranked list at the top is not the same list size produces. This is a count, not yet a judgment about which list is more useful.
- Revenue is constant zero, consistent with the owner's view that the synthetic revenue data is not worth much. It cannot be scored at instrument level with this key.
- **Limit unchanged from §8.7.1:** the shuffle null cannot test distinctness at ledger grain. Real ρ is 0.0009 to 0.0016 above the null envelope, which is "outside" by the frozen rule but carries no information.
  Nothing here supports or refutes the distinctness claim. Event-grain input (extra physical pass, owner approval needed) is still the way to test it.
- Held-out window FY2013 to FY2016 was not touched. No held-out claim is made.

**Not examined:** which cells or agencies sit at the top of the Resolution ranking, and whether they are meaningful. That is a ranking read and belongs to a separate, planned step so thresholds are not tuned on it.


### 8.8 Event-grain pass: pass plan, owner approval and scoring plan (written 2026-12-14 04:33 AZT (an estimate; clock read 04:29:03 at the start of writing, code first run 04:37); **before any event-grain code or run**)

**Author: Bob (agent session). Session type: DEVELOPMENT of a Scala scorer on committed engine output; no generator source, truth sidecar or restricted file opened.**

**Owner approval (2026-12-14, message at 04:17 AZT, "Yes on the pass"):** one new physical read of each year's merged SJE, for FY2010 to FY2012, for exploration only.
Same message: "drop revenue" (revenue is removed from scoring; the scorer was changed and its 6 tests pass) and "delete the 03-04" (done; FY10 to FY12 outputs are kept).

**Why the existing outputs cannot answer the question.** `LDGR`, `GL` and `PERM_TBL` hold one net per instrument and cell. The §8.5 shuffle ("instrument labels within cells") needs several events per instrument inside a cell,
and event-grain cancelled activity needs the individual amounts. At ledger grain the shuffle changes nothing (§8.7.1). A bounded summary cannot do it either, because the null is a function of the event-by-instrument assignment.

**Pass plan (one row per year, three years in parallel; one JVM each, so parallelism is kept).**

| Item | Value |
|---|---|
| Producer | Step 2m merged journal `SortedJEFY<yy>merged.csv`, committed (about 7.5 GB, about 22 million rows per year). Its `.sha256` receipt is read, not recomputed |
| Consumer | `MilmEventScore` (new, Scala, analysis layer 99; no CKB placement claim, not part of the measured engine path) |
| Input order | Instrument-sorted, not cell-sorted. The process groups by cell **in memory** |
| Full reads | 1 sequential read, `D` rows of Payment Sys and PO Sys kept (revenue and `O` rows skipped) |
| Sort / spill | None. No external sort, no spill file, no rewrite of the journal |
| Materialization | One year of kept events in memory: about 20 million events as int, int, double arrays (about 0.4 GB), one JVM per year, heap capped at 4 GB. A streaming version would need cell-sorted input, which is an external sort, a larger pass, so it is not used |
| Output | A markdown report and a per-year summary; no new journal and no ledger |
| Commit it waits for | Posting commit of that year (already done for FY10 to FY12) |
| Global barrier | None. Years are independent |
| Expected cost | About 5 to 10 minutes read per year; the null (1,000 within-cell shuffles over active cells, 4 cores shared by three jobs) about 10 to 20 minutes. **Unmeasured; these are hypotheses** |

Bash only starts the three JVMs and waits. No financial logic in Bash.

**Cells and scores.** Cell = (agency, nominal account, fund, object, period) from the `D` rows: journal fields 12, 16, 13, 14, 22; instrument = field 0; amount = field 25; source system = field 6.
Per cell: **instrument structure** (the Resolution score; the same 1 − Σ tᵢ² as §8.7, now built from event amounts) and **event-grain cancelled activity** (`MilmInsight.resolutionStructure` with coarse key = cell, fine key = event).
Magnitude baseline = |net|. Revenue is not read.

**Controls (any failure stops the run before a ranking is computed):**
1. Per group, cell count equals the `PERM_TBL` `D` row count (revenue excluded), and for **every cell** the event count equals `row_count` and the distinct instrument count equals `d_transIPID`.
2. Every cell net ties to the `GL` `D` total within 0.01 (BigDecimal sums).
3. §8.5.1: at most 40% of cells with more than one instrument. 4. §8.5: cancelled activity zero for at least 27.9% of cells, now **at its proper (event) grain**.
5. A sample of every 100th cell is rescored through `MilmInsight.resolutionStructure` and must match the fast replica to 1e-9.

**Statistics (frozen in §8.5, applied as written; the §8.7 amendment is reversed for this run):** the null shuffles instrument labels **within each cell** (N = 1,000, seed 20261214), so each cell keeps its events, amounts and its set of instruments, and only the event-to-instrument
assignment changes. Distinctness holds if the real Spearman ρ (instrument structure against |net|) lies outside the empirical 95% null envelope. Also reported: top-100 overlap against magnitude, coverage (floor 1.0%),
and event-grain cancelled activity against magnitude (no null needed; it does not depend on labels).

**Predictions (written before the run):**
(a) Control 1 ties for every cell, since `PERM_TBL` was built from the same journal. (b) Event-grain cancelled activity is zero for at least 27.9% of cells (the single-event cells alone are about 29%);
I expect 60% to 90% zero for payments and above 95% for PO. (c) Real ρ lies **outside** the within-cell null envelope, by a gap of at least 0.01 (the ledger-grain gap was 0.001), because the same instrument tends to carry similar amounts;
this is a real chance of being wrong. (d) Top-100 overlap of cancelled activity with magnitude is below 10. No direction is predicted for real against shuffled instrument structure; it is reported as observed.
Trajectory is not run in this version (single-year jobs).

**Fixture gate.** Before the full run, a named bounded fixture (a small SJE file written in the test) exercises the reader, controls and shuffle, including a case that must fail (a cell whose event count differs from `PERM_TBL`).


### 8.8.1 Results of the event-grain run, FY2010 to FY2012 (run 04:37 to 04:47 AZT; section written 2026-12-14 05:57 AZT, clock read 05:56:23)

**Author: Bob (agent session).** Code: `MilmEventScore` and `MilmEventScoreSpec` (6 tests; the fixture gate included a case that must fail). Plan, pass plan, approval and predictions are in §8.8, written before the code.
Three JVMs in parallel, 4 GB heap each, rc=0. Tables: `session-run.tmp/explore/event_fy1012_legacy/` (git-ignored). Exploration, not evidence. No Python.

**Pass accounting, observed against the plan.** One sequential read of each merged journal (20.4, 21.5 and 22.3 million lines), no sort, no spill, no rewrite. Read plus controls took about 2 minutes per year (plan: 5 to 10), whole run 593, 629 and 644 seconds
(plan: 15 to 30 minutes). Kept events were 8.7, 9.4 and 9.8 million; 1.4 to 1.5 million revenue rows were read and dropped. Ran concurrently, so these times are not a clean per-year measurement.

**Controls: all five PASS in all three years.** Per cell, event count equals `row_count` and distinct instruments equal `d_transIPID` for every one of 529,362 / 576,036 / 586,849 cells (no mismatches, none missing).
Cell nets tie to `GL`. Multi-instrument cells 31.2%, 30.3%, 29.8% (limit 40%). Event-grain cancelled activity zero for 87.6%, 87.7%, 88.2% (floor 27.9%). The replica matches `MilmInsight` to 5e-15 on every 100th cell.

**Within-cell shuffle null (the frozen §8.5 form), instrument structure against |net|:**

| Year | Group | Real ρ | Null ρ, 2.5% to 97.5% | Outside | Real minus null mean |
|---|---|---|---|---|---|
| FY10 | Payments | 0.4015 | 0.4056 to 0.4063 | yes, **below** | −0.0044 |
| FY10 | PO | 0.3416 | 0.3431 to 0.3439 | yes, **below** | −0.0019 |
| FY11 | Payments | 0.3979 | 0.3998 to 0.4004 | yes, **below** | −0.0022 |
| FY11 | PO | 0.3413 | 0.3430 to 0.3437 | yes, **below** | −0.0020 |
| FY12 | Payments | 0.3931 | 0.3957 to 0.3963 | yes, **below** | −0.0029 |
| FY12 | PO | 0.3383 | 0.3396 to 0.3403 | yes, **below** | −0.0017 |

All six sets fall outside the envelope, and **on the low side**. Top-100 overlap with the magnitude ranking is 0 to 2 against nulls of 0 to 4.

**Event-grain cancelled activity against |net|:** payments are zero for 79.1% to 79.5% of cells, ρ 0.20 to 0.23, top-100 overlap 0. **PO has no cancelled activity in any of the 700,000 PO cells** (100% zero). The PO ρ is not defined, since the score is constant. The earlier NaN print came from a negative rounding residue in a variance; fixed in
`MilmCorpusScore.RankSet` (a constant score now gives 0), with a regression test. No result above was affected: the quantised statistics for non-constant scores are unchanged.

**Predictions against outcome (written in §8.8 before the run):**
- (a) every cell ties to `PERM_TBL`: **held**, with no exceptions.
- (b) cancelled activity zero for at least 27.9%, 60% to 90% for payments, above 95% for PO: **held**. Payments 79%, PO 100%.
- (c) real ρ outside the envelope by a gap of at least 0.01: **half held.** All six are outside, but the gaps are 0.0017 to 0.0044, not 0.01, and the real value is **below** the null. The wording "a real chance of being wrong" applied.
- (d) top-100 overlap of cancelled activity with magnitude below 10: **held** (0).

**What this means.**
- **On the frozen rule, distinctness holds** in every year and group, at event grain, where the test has force. Real ρ is not inside the shuffled envelope.
- **The direction is the opposite of my reasoning.** I expected real instruments to carry similar-sized events, which would put the real ρ above the null. It is slightly below. Real vendors' events are somewhat more uneven within a cell than random assignment gives, so the structure score is slightly less tied to cell size than chance would make it. I have not tested why.
- **The effect is small.** The gap is under 0.005 on a ρ of about 0.4. The frozen rule asks only whether the real value is outside the envelope. It does not ask for a minimum size, so "distinct" is met but is a weak result. The rule has no effect-size floor; adding one now would be a new version of §8.5.
- **Resolution still moves with cell size** (ρ about 0.34 to 0.40) and still differs from the size ranking at the top (overlap 0 to 2 of 100).
- **Event-grain cancelled activity exists only in payments,** about one cell in five. In PO commitments it is absent entirely, so PO structure is entirely vendor spread.
- Not examined: which cells rank highest, and whether they are meaningful. That is a ranking read, kept separate so thresholds are not tuned on it. Peer baseline is not scored. Held-out FY2013 to FY2016 untouched; no held-out claim.

### 8.9 Ranking read: plan and predictions (written 2026-12-14 06:20:28 AZT clock read, before any ranking is built or read)

**Author: Bob (agent session).** Owner approved this step on 2026-12-14 (message "go ahead", after the plain-language explanation). It is an owner-added checkpoint inside Step 6. It does not replace any frozen step and does not change §8.5 version 1.

**Why.** §8.7.3 and §8.8.1 show Resolution differs from size (ρ about 0.4; top-100 overlap 0 to 2). They do not show that the cells Resolution ranks highly are more worth investigating than the cells size ranks highly. Only a human read of concrete cells can say. The shuffle gap (0.002 to 0.004) is not used for this decision.

**Scope (kept small on purpose).**
- Year **FY2011** (the middle of the three explored years; inside the calibration window; FY2013 to FY2016 stay untouched).
- Group **Payment Sys** only, at first. PO commitments are read in a second round only if the first round shows Resolution adds something. Revenue stays dropped.
- Ledger grain. For one instrument per row per cell the ledger score equals the event-grain score (§8.7), so no read of the merged SJE is needed.

**Pass plan (AGENTS.md launch gate).** One sequential read of `LDGR2011.csv`, `GL2011.csv` and `PERM_TBL2011.csv` from the existing FY11 exploration output. No read of the merged SJE, no sort or spill, no new journal. The same three files were already read by `MilmCorpusScore`; this adds one bounded re-read of committed outputs, in one JVM, expected well under 2 minutes (**unmeasured, a hypothesis**). The existing controls run first (cell count to `PERM_TBL`, cell net to `GL`, the two bounds); a failure stops the run before any ranking is written. No Python.

**The two lists, rules fixed now.**
- **List R (Resolution):** the 10 Payment Sys cells with the highest instrument-structure score `1 − Σ tᵢ²`. Ties are broken by larger `|net|`, then by cell key (ascending).
- **List S (size):** the 10 Payment Sys cells with the largest `|net|`. Ties by cell key.
- **Fallback list R2, declared now so it is not chosen after looking:** the 10 cells with the highest Resolution among cells whose `|net|` is at or above the Payment Sys median `|net|`. It is shown only as a second round, and only if the owner asks. It does not replace R.

**What each cell shows (plain terms).** Agency name (from `aRefAgencyCSV.txt`), the raw fund, object and nominal codes, the month, the net amount, the number of vendors, the largest vendor's share of the cell, and the largest vendor's name from `VendorMaster_full.csv` where the id matches. Where an id does not match, the raw id is shown and marked unmatched. Nothing else is looked up.

**How the owner judges.** The 20 cells (overlap removed) are shown in one **unlabelled, shuffled list**. The owner marks each as one of: **worth a look**, **routine**, or **can't tell**. The key that says which list each cell came from is written to a separate file and revealed only after the marks are given. Shuffle seed 20261214.

**Decision rule (fixed now).**
- Resolution **adds something** if at least 3 of the 10 R cells are marked worth a look.
- Resolution is **more useful than size** if R has more worth-a-look marks than S.
- If R has fewer than 3, Resolution is reported as not adding anything at this grain and the study does not proceed to Step 7 on this score without a new owner decision.
- Marks are a judgement by one reader, not a measurement. They are reported as such and are not evidence for the synthetic or AIM claims.

**Predictions (written before the build; any miss is reported as a miss).**
(a) R and S share at most 2 cells (matching the top-100 overlap of 0 to 2).
(b) Every R cell has at least 20 vendors and its largest vendor holds under 10% of the cell: the score is near 1 only when many vendors are of similar size.
(c) I expect most R cells to be routine many-payee cells (for example reimbursements or grants spread over many payees), so I expect the owner to mark fewer than half of R as worth a look. This is a real chance that Resolution fails the rule.
(d) S cells are dominated by a few agencies and by cells where one vendor holds most of the amount.
(e) Many vendor ids in R will be unmatched in the vendor master (the ledger holds ids that are not nine-digit master ids). I have not checked how many.

**Step 7 scope (a finding from the check made before this plan, not resolved).** §8.2 describes Step 7 as using "the Dec 9 survival data (existing outputs)". Those outputs exist (`view_vendor_year_survival.csv` in Gold, and `AIM3_survival_*.csv`), but they are **per vendor per year**, while the Resolution score is **per GL cell**. Linking them needs a stated vendor-year transform of the cell score (for example, a vendor's share of its payments sitting in high-Resolution cells), and the Dec 9 fits were done in Python approved for AIM only. Neither is decided. The handoff's statement that Step 7 needs FY2013 to FY2016 prep runs is also not certain: Gold already holds `LDGR`, `GL` and `PERM_TBL` for FY13 to FY16, although they predate `VendorMaster_full` (§8.5.1). Both points are open for the owner and are not part of this ranking read.


### 8.9.1 Ranking read built for FY2011 Payment Sys (run 2026-12-14 09:23 AZT; section written 09:24:40 AZT, clock read). Owner marks pending

**Author: Bob (agent session).** Code: `MilmRankingRead` and `MilmRankingReadSpec` (4 tests, predictions for the fixture written first in the spec; the parser shared with `MilmCorpusScore` was split out as `parseRows`, 31 Milm tests pass). Run on the existing FY11 exploration output (`LDGR`, `GL`, `PERM_TBL` only), one JVM, well under a minute. All four controls passed before any list was written (cell count tie to `PERM_TBL`, cell net tie to `GL` for all 576,036 cells, bound v2 at 30.32%, cancelled activity zero for 97.08%).
Output (git-ignored): `session-run.tmp/explore/ranking_read_fy11/`: `RANKING_READ_FY2011_BLIND.md` (20 cards, shuffled, seed 20261214) and `RANKING_READ_FY2011_KEY.csv` (**not opened by the author**; revealed only after the owner's marks).

**Predictions against the aggregates (no cell-level membership used):**
- (a) R and S share at most 2 cells: **held** (0 shared).
- (b) every R cell has at least 20 vendors and its largest vendor under 10%: **half held.** The fewest vendors in any R cell is 59, but the largest single-vendor share is 11.2%, so the "under 10%" part **missed**.
- (d) S cells dominated by few agencies and one-vendor cells: **held.** All 10 S cells have one vendor above 50% of the cell, and the 10 come from 3 agencies.
- (e) many R vendor ids missing from the vendor master: **missed.** The largest vendor of all 10 R cells is in the master. The largest vendor of **0 of 10** S cells is: those ids are 38-character opaque ids (prefixes such as `IT`), which this session did not trace to a source.
- (c) fewer than half of R marked worth a look: **pending the owner's marks.**
- R2 shares all 10 cells with R, so the median filter removes nothing and R2 is not a separate list.

**Observations, not conclusions.**
- The blinding is weak. The size list cells have net amounts of 387 to 510 million, the Resolution list cells under 2 million, and the cards show the amount. The owner can tell the two lists apart from the amount alone, so the marks cannot be treated as blind. The key file stays closed, but this is a limitation to state with the marks.
- The two lists differ in kind, not only in rank. R cells are many-vendor routine-looking purchasing cells (one agency, one object, 59 to 176 vendors, every month). S cells are very large cells dominated by one opaque id.
- Agency 225 has no name in `aRefAgencyCSV.txt`; this was not looked up elsewhere.

**2026-12-14 correction by Codex.** The reference has a name for **key** 225. The card reader used the code column. Eight of ten cards with named leaders share agency 238 and object 310. The other two show 238/180 and 241/300. All ten displayed `IT` leaders occur on class 14 objects and may represent grouped transfers. See the [card audit](VERIFICATION_AUDIT_REGISTER.md#fy2011-card-review). These are observations from the displayed deck. The shuffle key remains closed and the original predictions and decision rule stand unscored.

<a id="phase-2-finish"></a>

**2026-12-14 10:46 AZT — Substrate exploration closed on existing evidence (Bob).** See [`MILM_SUBSTRATE_CLOSEOUT.md`](MILM_SUBSTRATE_CLOSEOUT.md). §8.9 is recorded there as unscored and inconclusive. Step 7 and the Peer baseline are not run. No frozen section in this record was edited.


### 8.9.2 Second opinion on finishing Phase 2 (2026-12-14, proposal)

**Codex.** Keep the two comparisons in §8.1. The question for interpretation is whether a change in the information retained or the way AI receives it changes what an analyst can establish, distinguish or substantiate for a decision. The owner need not know whether a Virginia transaction is routine to assess a documented difference in available evidence. Domain expertise is still needed to interpret causes and recommend action.

| Test, in order | Leg 1 | Leg 2 | Leg 3 | Hold fixed |
|---|---|---|---|---|
| Substrate | Posted GL balances | IL balances | IL plus SJE event sequence | Scorer, task, comparable cases and split |
| Encoding | Prose | Labelled tuples with numbers as text | Native typed quantities | Frozen substrate, economic facts, task, rows and split |

**Substrate.** First inventory the evidence for each leg. A GL tie is a control. An IL versus event-grain ranking comparison alone leaves the GL leg unanswered. Distinguish the constructed separation in §3.2, exploratory corpus observations and any held-out result. Report where each additional level of detail changes the conclusion and where it adds nothing. Preserve question-free discovery. The management interpretation comes after scoring.

**Decision between tests.** Apply the existing gates to the claims they cover. The reader checkpoint concerns Resolution versus size. Step 7 asks whether predictive gain concentrates where Resolution is high. Neither by itself selects among all three substrates. Record the owner's disposition of §8.9, unresolved evidence and the basis for freezing a substrate and scorer before Encoding. If no winner is established, report that explicitly and obtain an owner choice before using a substrate provisionally.

**Encoding.** Use the same evidence across the three forms described in [the two-test record](AIM_TWO_TESTS_AND_CCP_SEPARATION.md#2-two-tests-not-one). Check that facts and precision survive conversion. Retain §8.1's wording control and independent evaluation. Record any change of learner or language prior alongside encoding. If they change together, the result applies to the combination. Do not use Encoding results to reselect the substrate.

**Finish with examples drawn from the tests.** For a small number of existing comparisons, state what each leg recognized, which records confirm or contradict it, what alternative explanation remains, and what question a manager could now ask. Include ties or contrary findings. For example, distinguishing one payee from a grouped transfer could change whether management asks about supplier dependence or transfer classification. The FY2011 deck illustrates the ambiguity only. It does not establish which leg resolves it.

These are reporting prompts, not new success thresholds. Report predictive accuracy where measured. Leave creativity, better management decisions and Virginia-specific judgments unclaimed without independent evidence. Close with a result or explicit limitation for each comparison and the remaining research question. No third study, reopening AIM1–5 or change to frozen criteria is proposed.




## 9. Constraints

- Scala for mainline work. **Python needs prior owner approval for each new use.** The Dec 9 scripts were approved for AIM
  post-engine work, and AIM is now closed, so reuse for MILM is not assumed. Ask first whether Scala can do it.
- Any new physical pass needs explicit owner approval (AGENTS.md launch gate).
- Freeze every threshold and labelling rule before looking at which cells rank highest.
- Do not tune views after seeing model results ([`AIM_VIEW_CONTRACT.md`](AIM_VIEW_CONTRACT.md) §3 and §5).

## 10. Open questions for the next session

1. **OWNER:** the Loss reframe: replace, keep both, or rename. This record follows the owner's later direction (PostLoss and
   SpotTest both kept, PostLoss first).
2. Does the real CAR carry enough populated, varying attributes to test the profile, or must the synthetic supplement supply
   them?
3. Is the IL key a refinement of the GL key? Check before stating the nested-kernel theorem.
4. Can steps 20 or 21 emit gross, net and largest-event share as a by-product?
5. Which commensurable form should a structural term take next to the residual form's `|delta| + |residual|`?
6. Which reading of "model training" comes first, feature or target?
7. N and labeller for the Level 2 labelling.
8. The Dec 2 run `run_20261202_082648` (views pass about 2 hours, no `corpus_end`) is still uninvestigated.
